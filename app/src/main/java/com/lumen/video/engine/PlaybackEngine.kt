package com.lumen.video.engine

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.view.SurfaceView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.lumen.video.data.prefs.AppPreferences
import com.lumen.video.data.repository.PlaybackRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val id: String,
    val label: String,
    val language: String?,
    val codec: String?,
    val channels: Int = 0,
    val selected: Boolean = false
)

data class PlaybackUiState(
    val request: PlaybackRequest? = null,
    val isActive: Boolean = false,
    val isPlayerExpanded: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isTemp2xActive: Boolean = false,
    val decoderMode: DecoderMode = DecoderMode.HARDWARE,
    val autoSwFallbackTriggered: Boolean = false,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val nightDialogueBoost: Boolean = false,
    val softwareVolume: Float = 1.0f,
    val backgroundAudioEnabled: Boolean = false,
    val autoPlayNextEnabled: Boolean = true,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodecLabel: String? = null,
    val isHdrVideo: Boolean = false,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val activeSubtitleText: String? = null,
    val externalSubtitleUri: String? = null,
    val externalSubtitleCues: List<SubtitleCue> = emptyList(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val nextEpisodeCountdownSec: Int? = null,
    val errorMessage: String? = null,
    val statusBanner: String? = null
)

/**
 * Single shared Media3 ExoPlayer engine backing both Player and Stream modes.
 * Switching Player ↔ Stream never interrupts or resets active playback.
 */
@UnstableApi
@Singleton
class PlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val playbackRepository: PlaybackRepository,
    private val appPreferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dialogueBoostProcessor = DialogueBoostAudioProcessor()

    @Volatile
    private var activeDecoderMode: DecoderMode = DecoderMode.HARDWARE
    private var currentHeaders: Map<String, String> = emptyMap()
    private var preBoostSpeed: Float = 1.0f
    private var hasAutoFallenBack = false
    private var lastStutterWindowMs = 0L
    private var droppedFramesCounter = 0

    private var positionTickerJob: Job? = null
    private var countdownJob: Job? = null
    private var statusBannerJob: Job? = null
    private var savedProgressCounter = 0

    private val trackSelector = DefaultTrackSelector(context)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val bluetoothMonitor = BluetoothAudioMonitor(context) {
        scope.launch {
            val autoPause = appPreferences.settingsFlow.first().autoPauseBluetoothDisconnect
            if (autoPause && _exoPlayer?.isPlaying == true) {
                pause()
                showStatusBanner("Paused — Bluetooth audio disconnected")
            }
        }
    }

    private var _exoPlayer: ExoPlayer? = null

    val player: ExoPlayer
        get() = _exoPlayer ?: createPlayer().also { _exoPlayer = it }

    private fun createPlayer(): ExoPlayer {
        val renderersFactory = LumenRenderersFactory(
            context = context,
            dialogueBoostProcessor = dialogueBoostProcessor,
            modeProvider = { activeDecoderMode }
        )

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500
            )
            .build()

        val httpFactory = OkHttpDataSource.Factory(okHttpClient).apply {
            setUserAgent("LumenVideo/1.0 (Android)")
            if (currentHeaders.isNotEmpty()) {
                setDefaultRequestProperties(currentHeaders)
            }
        }

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLooper(Looper.getMainLooper())
            .build().apply {
                addListener(playerListener)
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startTicker() else stopTickerAndSave()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true, isEnded = false) }
                Player.STATE_READY -> {
                    val p = _exoPlayer
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isEnded = false,
                            durationMs = p?.duration?.coerceAtLeast(0L) ?: it.durationMs,
                            errorMessage = null
                        )
                    }
                    detectAudioLossAndFallback()
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isBuffering = false, isPlaying = false, isEnded = true) }
                    saveProgressNow()
                    maybeStartNextEpisodeCountdown()
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update {
                it.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height
                )
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateTrackLists(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            // Use external custom-synced cues when loaded; otherwise use Media3 embedded cues.
            if (_state.value.externalSubtitleCues.isNotEmpty()) return
            val combined = cueGroup.cues
                .mapNotNull { it.text?.toString()?.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .ifBlank { null }
            _state.update { it.copy(activeSubtitleText = combined) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = _state.value
            if (!hasAutoFallenBack && activeDecoderMode == DecoderMode.HARDWARE && current.request != null) {
                hasAutoFallenBack = true
                showStatusBanner("Switching to software decoder (SW)…")
                switchDecoderInternal(DecoderMode.SOFTWARE, autoTriggered = true)
            } else {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = error.localizedMessage ?: "Unable to play this media stream"
                    )
                }
            }
        }
    }

    init {
        scope.launch {
            appPreferences.settingsFlow.collect { prefs ->
                dialogueBoostProcessor.dialogueBoostEnabled = prefs.nightDialogueBoost
                _state.update {
                    it.copy(
                        nightDialogueBoost = prefs.nightDialogueBoost,
                        backgroundAudioEnabled = prefs.backgroundAudioEnabled,
                        autoPlayNextEnabled = prefs.autoPlayNextEpisode,
                        subtitleStyle = it.subtitleStyle.copy(
                            fontSizeSp = prefs.subtitleFontSizeSp,
                            bottomOffsetDp = prefs.subtitleBottomOffsetDp,
                            edgeOutlineEnabled = prefs.subtitleEdgeOutline
                        )
                    )
                }
            }
        }
    }

    fun play(request: PlaybackRequest, expandPlayer: Boolean = true) {
        scope.launch {
            cancelNextEpisodeCountdown()
            hasAutoFallenBack = false
            droppedFramesCounter = 0
            lastStutterWindowMs = 0L

            val settings = appPreferences.settingsFlow.first()
            val savedLocal = if (request.side == PlaybackSide.PLAYER) {
                playbackRepository.getLocalState(request.contentKey)
            } else null
            val savedStream = if (request.side == PlaybackSide.STREAM) {
                playbackRepository.getStreamProgress(request.contentKey)
            } else null

            val resumePos = when {
                request.startPositionMs > 0L -> request.startPositionMs
                savedLocal != null && !savedLocal.completed -> savedLocal.positionMs
                savedStream != null && !savedStream.watched -> savedStream.positionMs
                else -> 0L
            }

            val preferredDecoder = when {
                savedLocal?.preferredDecoder == "SW" -> DecoderMode.SOFTWARE
                settings.defaultDecoderMode == "SW" -> DecoderMode.SOFTWARE
                else -> DecoderMode.HARDWARE
            }

            val savedSpeed = savedLocal?.playbackSpeed ?: 1.0f
            val savedDelay = savedLocal?.subtitleDelayMs ?: 0L
            val savedExtSub = savedLocal?.externalSubtitleUri
                ?: request.externalSubtitles.firstOrNull()?.uri

            currentHeaders = request.headers
            activeDecoderMode = preferredDecoder
            dialogueBoostProcessor.dialogueBoostEnabled = settings.nightDialogueBoost
            dialogueBoostProcessor.softwareGain = _state.value.softwareVolume

            // Rebuild player if custom request headers changed or decoder changed
            recreatePlayerIfNeeded(request.headers)

            bluetoothMonitor.start()

            val mediaItem = buildMediaItem(request)
            _state.update {
                it.copy(
                    request = request,
                    isActive = true,
                    isPlayerExpanded = expandPlayer && !request.isAudioOnly,
                    isBuffering = true,
                    isEnded = false,
                    positionMs = resumePos,
                    durationMs = 0L,
                    playbackSpeed = savedSpeed,
                    isTemp2xActive = false,
                    decoderMode = preferredDecoder,
                    autoSwFallbackTriggered = false,
                    nightDialogueBoost = settings.nightDialogueBoost,
                    errorMessage = null,
                    activeSubtitleText = null,
                    externalSubtitleUri = savedExtSub,
                    externalSubtitleCues = emptyList(),
                    subtitleStyle = it.subtitleStyle.copy(
                        fontSizeSp = settings.subtitleFontSizeSp,
                        bottomOffsetDp = settings.subtitleBottomOffsetDp,
                        delayMs = savedDelay,
                        edgeOutlineEnabled = settings.subtitleEdgeOutline
                    )
                )
            }

            // Apply preferred audio language (e.g., Hindi priority when passed)
            val langPref = request.preferredAudioLanguage ?: savedLocal?.audioTrackLanguage
            if (!langPref.isNullOrBlank()) {
                trackSelector.setParameters(
                    trackSelector.buildUponParameters()
                        .setPreferredAudioLanguage(langPref)
                )
            }

            val exo = player
            exo.setMediaItem(mediaItem, resumePos)
            exo.playbackParameters = PlaybackParameters(savedSpeed)
            exo.prepare()
            exo.playWhenReady = true

            if (!savedExtSub.isNullOrBlank()) {
                loadExternalSubtitle(savedExtSub)
            }

            startTicker()
        }
    }

    private fun recreatePlayerIfNeeded(headers: Map<String, String>) {
        if (headers.isNotEmpty()) {
            _exoPlayer?.release()
            _exoPlayer = null
        }
    }

    private fun buildMediaItem(request: PlaybackRequest): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(request.title)
            .setSubtitle(request.subtitleText ?: request.episodeTitle)
            .apply {
                request.artworkUrl?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        val subtitleConfigs = request.externalSubtitles.mapNotNull { sub ->
            runCatching {
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                    .setMimeType(sub.mimeType ?: inferSubtitleMime(sub.uri))
                    .setLanguage(sub.language)
                    .setLabel(sub.label ?: "External")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            }.getOrNull()
        }

        return MediaItem.Builder()
            .setMediaId(request.contentKey)
            .setUri(Uri.parse(request.uri))
            .setMediaMetadata(metadata)
            .apply {
                if (request.uri.contains(".m3u8", ignoreCase = true)) {
                    setMimeType(MimeTypes.APPLICATION_M3U8)
                } else if (request.uri.contains(".mpd", ignoreCase = true)) {
                    setMimeType(MimeTypes.APPLICATION_MPD)
                }
                if (subtitleConfigs.isNotEmpty()) {
                    setSubtitleConfigurations(subtitleConfigs)
                }
            }
            .build()
    }

    private fun inferSubtitleMime(uri: String): String = when {
        uri.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
        uri.endsWith(".ass", ignoreCase = true) || uri.endsWith(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }

    fun attachSurfaceView(surfaceView: SurfaceView?) {
        _exoPlayer?.setVideoSurfaceView(surfaceView)
    }

    fun clearSurfaceView(surfaceView: SurfaceView) {
        _exoPlayer?.clearVideoSurfaceView(surfaceView)
    }

    fun setPlayerExpanded(expanded: Boolean) {
        _state.update { it.copy(isPlayerExpanded = expanded) }
    }

    fun togglePlayPause() {
        val exo = _exoPlayer ?: return
        if (exo.isPlaying) pause() else resume()
    }

    fun pause() {
        _exoPlayer?.pause()
        saveProgressNow()
    }

    fun resume() {
        cancelNextEpisodeCountdown()
        _exoPlayer?.play()
    }

    fun seekTo(positionMs: Long) {
        val exo = _exoPlayer ?: return
        val clamped = positionMs.coerceIn(0L, exo.duration.coerceAtLeast(0L))
        exo.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        updateExternalSubtitleCue(clamped)
    }

    fun skipBy(deltaMs: Long) {
        val current = _exoPlayer?.currentPosition ?: _state.value.positionMs
        seekTo(current + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        preBoostSpeed = clamped
        _exoPlayer?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped, isTemp2xActive = false) }
        saveProgressNow()
    }

    fun beginTemp2xSpeed() {
        if (_state.value.isTemp2xActive) return
        preBoostSpeed = _state.value.playbackSpeed
        _exoPlayer?.playbackParameters = PlaybackParameters(2.0f)
        _state.update { it.copy(playbackSpeed = 2.0f, isTemp2xActive = true) }
    }

    fun endTemp2xSpeed() {
        if (!_state.value.isTemp2xActive) return
        _exoPlayer?.playbackParameters = PlaybackParameters(preBoostSpeed)
        _state.update { it.copy(playbackSpeed = preBoostSpeed, isTemp2xActive = false) }
    }

    fun toggleDecoder() {
        val next = activeDecoderMode.toggle()
        switchDecoderInternal(next, autoTriggered = false)
        showStatusBanner("Decoder: ${next.badge}")
    }

    private fun switchDecoderInternal(target: DecoderMode, autoTriggered: Boolean) {
        val request = _state.value.request ?: return
        val pos = _exoPlayer?.currentPosition ?: _state.value.positionMs
        val wasPlaying = _exoPlayer?.isPlaying ?: true
        val speed = _state.value.playbackSpeed

        activeDecoderMode = target
        _exoPlayer?.release()
        _exoPlayer = null

        val exo = player
        exo.setMediaItem(buildMediaItem(request), pos)
        exo.playbackParameters = PlaybackParameters(speed)
        exo.prepare()
        exo.playWhenReady = wasPlaying

        _state.update {
            it.copy(
                decoderMode = target,
                autoSwFallbackTriggered = autoTriggered,
                errorMessage = null
            )
        }
    }

    fun cycleAspectRatio() {
        _state.update { it.copy(aspectRatioMode = it.aspectRatioMode.next()) }
    }

    fun setSoftwareVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, GestureMath.MAX_VOLUME)
        dialogueBoostProcessor.softwareGain = clamped
        _exoPlayer?.volume = clamped.coerceIn(0f, 1.0f)
        _state.update { it.copy(softwareVolume = clamped) }
    }

    fun toggleNightDialogueBoost() {
        val next = !_state.value.nightDialogueBoost
        dialogueBoostProcessor.dialogueBoostEnabled = next
        _state.update { it.copy(nightDialogueBoost = next) }
        scope.launch { appPreferences.setNightDialogueBoost(next) }
        showStatusBanner(if (next) "Night Dialogue Boost ON (Z60)" else "Night Dialogue Boost OFF")
    }

    fun toggleBackgroundAudio() {
        val next = !_state.value.backgroundAudioEnabled
        _state.update { it.copy(backgroundAudioEnabled = next) }
        scope.launch { appPreferences.setBackgroundAudioEnabled(next) }
        showStatusBanner(if (next) "Background audio enabled" else "Background audio disabled")
    }

    fun selectAudioTrack(option: TrackOption) {
        val groups = _exoPlayer?.currentTracks?.groups ?: return
        val group = groups.getOrNull(option.groupIndex) ?: return
        trackSelector.setParameters(
            trackSelector.buildUponParameters()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        )
        showStatusBanner("Audio: ${option.label}")
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val params = trackSelector.buildUponParameters().clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option == null) {
            trackSelector.setParameters(params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true))
            _state.update {
                it.copy(
                    subtitlesDisabled = true,
                    activeSubtitleText = null,
                    externalSubtitleCues = emptyList()
                )
            }
        } else {
            val group = _exoPlayer?.currentTracks?.groups?.getOrNull(option.groupIndex) ?: return
            trackSelector.setParameters(
                params
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            )
            _state.update {
                it.copy(
                    subtitlesDisabled = false,
                    externalSubtitleCues = emptyList()
                )
            }
        }
    }

    fun loadExternalSubtitle(uriString: String) {
        scope.launch {
            val cues = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(uriString)
                    val content = if (uri.scheme == "file") {
                        File(uri.path.orEmpty()).readText(Charsets.UTF_8)
                    } else {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            .orEmpty()
                    }
                    SubtitleParser.parse(content, uriString)
                }.getOrDefault(emptyList())
            }
            if (cues.isNotEmpty()) {
                trackSelector.setParameters(
                    trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                )
                _state.update {
                    it.copy(
                        externalSubtitleUri = uriString,
                        externalSubtitleCues = cues,
                        subtitlesDisabled = false
                    )
                }
                updateExternalSubtitleCue(_state.value.positionMs)
                showStatusBanner("Loaded ${cues.size} subtitle cues")
            } else {
                showStatusBanner("Could not parse subtitle file")
            }
        }
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        val nextDelay = (_state.value.subtitleStyle.delayMs + deltaMs).coerceIn(-15_000L, 15_000L)
        _state.update { it.copy(subtitleStyle = it.subtitleStyle.copy(delayMs = nextDelay)) }
        updateExternalSubtitleCue(_state.value.positionMs)
        saveProgressNow()
    }

    fun setSubtitleStyle(fontSizeSp: Float? = null, bottomOffsetDp: Float? = null, outline: Boolean? = null) {
        _state.update { s ->
            s.copy(
                subtitleStyle = s.subtitleStyle.copy(
                    fontSizeSp = fontSizeSp ?: s.subtitleStyle.fontSizeSp,
                    bottomOffsetDp = bottomOffsetDp ?: s.subtitleStyle.bottomOffsetDp,
                    edgeOutlineEnabled = outline ?: s.subtitleStyle.edgeOutlineEnabled
                )
            )
        }
        scope.launch {
            fontSizeSp?.let { appPreferences.setSubtitleFontSize(it) }
            bottomOffsetDp?.let { appPreferences.setSubtitleBottomOffset(it) }
            outline?.let { appPreferences.setSubtitleEdgeOutline(it) }
        }
    }

    fun playNextEpisodeNow() {
        val next = _state.value.request?.nextEpisode ?: return
        cancelNextEpisodeCountdown()
        play(next, expandPlayer = true)
    }

    fun cancelNextEpisodeCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _state.update { it.copy(nextEpisodeCountdownSec = null) }
    }

    fun onAppBackgrounded() {
        saveProgressNow()
        val s = _state.value
        if (s.isActive && s.isPlaying && !s.backgroundAudioEnabled && !(s.request?.isAudioOnly ?: false)) {
            pause()
        }
    }

    fun stopAndDismiss() {
        cancelNextEpisodeCountdown()
        saveProgressNow()
        stopTicker()
        bluetoothMonitor.stop()
        _exoPlayer?.stop()
        _exoPlayer?.clearMediaItems()
        _state.update {
            PlaybackUiState(
                nightDialogueBoost = it.nightDialogueBoost,
                backgroundAudioEnabled = it.backgroundAudioEnabled,
                autoPlayNextEnabled = it.autoPlayNextEnabled,
                subtitleStyle = it.subtitleStyle
            )
        }
    }

    fun release() {
        stopTicker()
        cancelNextEpisodeCountdown()
        bluetoothMonitor.stop()
        _exoPlayer?.release()
        _exoPlayer = null
    }

    private fun startTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (true) {
                val exo = _exoPlayer
                if (exo != null) {
                    val pos = exo.currentPosition.coerceAtLeast(0L)
                    val dur = exo.duration.coerceAtLeast(0L)
                    val buf = exo.bufferedPosition.coerceAtLeast(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0) dur else it.durationMs,
                            bufferedPositionMs = buf
                        )
                    }
                    updateExternalSubtitleCue(pos)
                    checkDroppedFramesFallback()
                    savedProgressCounter++
                    if (savedProgressCounter >= 12) { // Save to Room ~every 3s
                        savedProgressCounter = 0
                        saveProgressNow()
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    private fun stopTickerAndSave() {
        stopTicker()
        saveProgressNow()
    }

    private fun updateExternalSubtitleCue(positionMs: Long) {
        val current = _state.value
        if (current.externalSubtitleCues.isEmpty() || current.subtitlesDisabled) return
        val text = SubtitleParser.activeCueAt(
            current.externalSubtitleCues,
            positionMs,
            current.subtitleStyle.delayMs
        )
        if (text != current.activeSubtitleText) {
            _state.update { it.copy(activeSubtitleText = text) }
        }
    }

    private fun detectAudioLossAndFallback() {
        val exo = _exoPlayer ?: return
        val hasAudioGroup = exo.currentTracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }
        val hasSelectedAudio = exo.currentTracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
        if (hasAudioGroup && !hasSelectedAudio && !hasAutoFallenBack && activeDecoderMode == DecoderMode.HARDWARE) {
            hasAutoFallenBack = true
            showStatusBanner("Audio track unsupported by HW — switching to SW FFmpeg")
            switchDecoderInternal(DecoderMode.SOFTWARE, autoTriggered = true)
        }
    }

    private fun checkDroppedFramesFallback() {
        val exo = _exoPlayer ?: return
        val counters = exo.videoDecoderCounters ?: return
        val now = System.currentTimeMillis()
        if (lastStutterWindowMs == 0L) {
            lastStutterWindowMs = now
            droppedFramesCounter = counters.droppedBufferCount
            return
        }
        if (now - lastStutterWindowMs >= 4_000L) {
            val delta = counters.droppedBufferCount - droppedFramesCounter
            lastStutterWindowMs = now
            droppedFramesCounter = counters.droppedBufferCount
            if (delta >= 28 && !hasAutoFallenBack && activeDecoderMode == DecoderMode.HARDWARE && !_state.value.isBuffering) {
                hasAutoFallenBack = true
                showStatusBanner("Heavy frame drops detected — falling back to SW")
                switchDecoderInternal(DecoderMode.SOFTWARE, autoTriggered = true)
            }
        }
    }

    private fun maybeStartNextEpisodeCountdown() {
        val current = _state.value
        if (!current.autoPlayNextEnabled || current.request?.nextEpisode == null) return
        countdownJob?.cancel()
        countdownJob = scope.launch {
            for (sec in 8 downTo 1) {
                _state.update { it.copy(nextEpisodeCountdownSec = sec) }
                delay(1000L)
            }
            playNextEpisodeNow()
        }
    }

    private fun updateTrackLists(tracks: Tracks) {
        val audio = mutableListOf<TrackOption>()
        val subs = mutableListOf<TrackOption>()
        var videoCodec: String? = null
        var isHdr = false

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        if (group.isTrackSelected(i)) {
                            videoCodec = shortCodecLabel(fmt.sampleMimeType)
                            isHdr = fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 ||
                                fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG
                        }
                    }
                }
                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        audio += TrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            id = "${groupIdx}_$i",
                            label = buildTrackLabel(fmt, "Audio ${audio.size + 1}"),
                            language = fmt.language,
                            codec = shortCodecLabel(fmt.sampleMimeType),
                            channels = fmt.channelCount.coerceAtLeast(0),
                            selected = group.isTrackSelected(i)
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        subs += TrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            id = "${groupIdx}_$i",
                            label = buildTrackLabel(fmt, "Subtitle ${subs.size + 1}"),
                            language = fmt.language,
                            codec = shortCodecLabel(fmt.sampleMimeType),
                            selected = group.isTrackSelected(i)
                        )
                    }
                }
            }
        }

        _state.update {
            it.copy(
                audioTracks = audio,
                subtitleTracks = subs,
                videoCodecLabel = videoCodec ?: it.videoCodecLabel,
                isHdrVideo = isHdr || it.isHdrVideo
            )
        }
    }

    private fun buildTrackLabel(fmt: Format, fallback: String): String {
        val parts = mutableListOf<String>()
        fmt.label?.takeIf { it.isNotBlank() }?.let { parts += it }
        fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.uppercase()?.let { lang ->
            if (parts.none { it.contains(lang, ignoreCase = true) }) parts += lang
        }
        shortCodecLabel(fmt.sampleMimeType)?.let { parts += it }
        if (fmt.channelCount >= 6) parts += "5.1"
        return parts.joinToString(" · ").ifBlank { fallback }
    }

    private fun shortCodecLabel(mime: String?): String? = when (mime) {
        MimeTypes.VIDEO_H265 -> "HEVC"
        MimeTypes.VIDEO_AV1 -> "AV1"
        MimeTypes.VIDEO_H264 -> "H.264"
        MimeTypes.VIDEO_VP9 -> "VP9"
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_AC3 -> "AC3"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "EAC3"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "DTS"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_MPEG -> "MP3"
        MimeTypes.TEXT_SSA -> "ASS"
        MimeTypes.TEXT_VTT -> "VTT"
        MimeTypes.APPLICATION_SUBRIP -> "SRT"
        else -> null
    }

    private fun saveProgressNow() {
        val s = _state.value
        val req = s.request ?: return
        val pos = _exoPlayer?.currentPosition ?: s.positionMs
        val dur = _exoPlayer?.duration?.takeIf { it > 0 } ?: s.durationMs
        if (dur <= 0L && pos <= 0L) return

        val selectedAudioLang = s.audioTracks.firstOrNull { it.selected }?.language
        val selectedSubLang = s.subtitleTracks.firstOrNull { it.selected }?.language

        scope.launch(Dispatchers.IO) {
            if (req.side == PlaybackSide.STREAM) {
                playbackRepository.saveStreamProgress(
                    mediaKey = req.contentKey,
                    parentId = req.parentId ?: req.contentKey,
                    title = req.title,
                    mediaType = req.mediaType ?: if (req.episodeNumber != null) "SERIES" else "MOVIE",
                    backdropUrl = req.backdropUrl,
                    posterUrl = req.artworkUrl,
                    seasonNumber = req.seasonNumber,
                    episodeNumber = req.episodeNumber,
                    episodeTitle = req.episodeTitle,
                    positionMs = pos,
                    durationMs = dur,
                    streamUrl = req.uri,
                    audioLanguage = selectedAudioLang
                )
            } else if (req.side == PlaybackSide.PLAYER) {
                playbackRepository.saveLocalProgress(
                    contentKey = req.contentKey,
                    uri = req.uri,
                    title = req.title,
                    positionMs = pos,
                    durationMs = dur,
                    isAudioOnly = req.isAudioOnly,
                    audioLanguage = selectedAudioLang,
                    subtitleLanguage = selectedSubLang,
                    externalSubtitleUri = s.externalSubtitleUri,
                    subtitleDelayMs = s.subtitleStyle.delayMs,
                    playbackSpeed = if (s.isTemp2xActive) preBoostSpeed else s.playbackSpeed,
                    preferredDecoder = if (s.decoderMode == DecoderMode.SOFTWARE) "SW" else "HW"
                )
            }
        }
    }

    private fun showStatusBanner(message: String) {
        statusBannerJob?.cancel()
        _state.update { it.copy(statusBanner = message) }
        statusBannerJob = scope.launch {
            delay(2_200L)
            _state.update { it.copy(statusBanner = null) }
        }
    }
}
