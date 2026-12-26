package com.lumen.video.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumen.video.data.prefs.AppPreferences
import com.lumen.video.engine.PlaybackEngine
import com.lumen.video.engine.PlaybackRequest
import com.lumen.video.engine.PlaybackSide
import com.lumen.video.theme.LocalPowerSaveMode
import com.lumen.video.theme.LumenColors
import com.lumen.video.theme.MotionTokens
import com.lumen.video.ui.components.AppMode
import com.lumen.video.ui.components.LiquidGlassModePill
import com.lumen.video.ui.components.MiniPlayerBar
import com.lumen.video.ui.components.SettingsSheet
import com.lumen.video.ui.player.DownloaderSheet
import com.lumen.video.ui.player.DownloaderViewModel
import com.lumen.video.ui.player.PlayerLibraryScreen
import com.lumen.video.ui.player.PlayerLibraryViewModel
import com.lumen.video.ui.player.VideoPlayerScreen
import com.lumen.video.ui.stream.PickerIntent
import com.lumen.video.ui.stream.SourcesManagerSheet
import com.lumen.video.ui.stream.StreamDetailScreen
import com.lumen.video.ui.stream.StreamHubScreen
import com.lumen.video.ui.stream.StreamPickerSheet
import com.lumen.video.ui.stream.StreamViewModel
import kotlinx.coroutines.launch

@Composable
fun AppRoot(
    playbackEngine: PlaybackEngine,
    appPreferences: AppPreferences,
    isInPip: Boolean,
    incomingSharedUrl: String?,
    onSharedUrlConsumed: () -> Unit,
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val powerSave = LocalPowerSaveMode.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Default cold launch to Player mode (zero network load, instant!)
    var activeMode by remember { mutableStateOf(AppMode.PLAYER) }
    var showSettings by remember { mutableStateOf(false) }
    var showDownloader by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }

    val playerVm: PlayerLibraryViewModel = hiltViewModel()
    val downloaderVm: DownloaderViewModel = hiltViewModel()
    val streamVm: StreamViewModel = hiltViewModel()

    val playerState by playerVm.uiState.collectAsStateWithLifecycle()
    val settings by playerVm.settings.collectAsStateWithLifecycle()
    val downloaderState by downloaderVm.uiState.collectAsStateWithLifecycle()
    val downloads by downloaderVm.downloads.collectAsStateWithLifecycle()
    val streamState by streamVm.uiState.collectAsStateWithLifecycle()
    val streamSources by streamVm.sources.collectAsStateWithLifecycle()
    val streamContinue by streamVm.continueWatching.collectAsStateWithLifecycle()
    val playbackState by playbackEngine.state.collectAsStateWithLifecycle()

    // Runtime media permission handling (Android 13+ READ_MEDIA_VIDEO/AUDIO vs legacy)
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun hasMediaPermission(): Boolean = requiredPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        playerVm.onPermissionResult(results.values.any { it })
    }

    LaunchedEffect(Unit) {
        val granted = hasMediaPermission()
        playerVm.onPermissionResult(granted)
    }

    // Intercept shared URLs from Android's Share menu directly into Universal Downloader
    LaunchedEffect(incomingSharedUrl) {
        val url = incomingSharedUrl ?: return@LaunchedEffect
        activeMode = AppMode.PLAYER
        showDownloader = true
        downloaderVm.fetchFormats(url)
        onSharedUrlConsumed()
    }

    // Show toast messages from Stream Hub (e.g., Download handed off to Offline Downloads)
    LaunchedEffect(streamState.statusToast) {
        val msg = streamState.statusToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        streamVm.clearToast()
    }

    // Lazy load Stream mode strictly when user switches to Stream (zero idle network in Player mode!)
    LaunchedEffect(activeMode) {
        if (activeMode == AppMode.STREAM) {
            streamVm.onEnterStreamMode()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(LumenColors.Black)) {
        Scaffold(
            containerColor = LumenColors.Black,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Instant dual-mode switch with 120Hz spring feel — never touches PlaybackEngine!
                AnimatedContent(
                    targetState = activeMode,
                    transitionSpec = {
                        fadeIn(MotionTokens.modeFade(powerSave)) togetherWith fadeOut(MotionTokens.modeFade(powerSave))
                    },
                    label = "dual_mode_switch"
                ) { mode ->
                    when (mode) {
                        AppMode.PLAYER -> {
                            PlayerLibraryScreen(
                                state = playerState,
                                onRequestPermission = { permissionLauncher.launch(requiredPermissions) },
                                onRefresh = { playerVm.refreshLibrary() },
                                onSelectTab = { playerVm.selectTab(it) },
                                onOpenFolder = { playerVm.openFolder(it) },
                                onCloseFolder = { playerVm.closeFolder() },
                                onPlayItem = { item ->
                                    playbackEngine.play(
                                        PlaybackRequest(
                                            contentKey = item.contentKey,
                                            uri = item.uri.toString(),
                                            title = item.title,
                                            side = PlaybackSide.PLAYER,
                                            isAudioOnly = item.isAudio,
                                            preferredAudioLanguage = if (settings.hindiDubbedPriority) "hi" else null
                                        ),
                                        expandPlayer = !item.isAudio
                                    )
                                },
                                onOpenDownloader = { showDownloader = true },
                                onOpenSettings = { showSettings = true },
                                bottomPadding = innerPadding
                            )
                        }

                        AppMode.STREAM -> {
                            val selectedDetail = streamState.selectedItem
                            if (selectedDetail != null) {
                                StreamDetailScreen(
                                    item = selectedDetail,
                                    selectedSeasonNumber = streamState.selectedSeasonNumber,
                                    watchedKeys = streamState.watchedKeys,
                                    isLoadingDetails = streamState.isLoadingDetails,
                                    onBack = { streamVm.closeDetails() },
                                    onSelectSeason = { streamVm.selectSeason(it) },
                                    onPlay = { ep -> streamVm.openStreamPicker(PickerIntent.PLAY, ep) },
                                    onDownload = { ep -> streamVm.openStreamPicker(PickerIntent.DOWNLOAD, ep) },
                                    onToggleWatched = { s, e -> streamVm.toggleWatched(s, e) }
                                )
                            } else {
                                StreamHubScreen(
                                    state = streamState,
                                    continueWatching = streamContinue,
                                    hasTmdbOrSources = settings.tmdbApiKey.isNotBlank() || streamSources.any { it.enabled },
                                    onSelectCategory = { streamVm.selectCategory(it) },
                                    onSearchQueryChange = { streamVm.updateSearchQuery(it) },
                                    onSearchSubmit = { streamVm.performSearch() },
                                    onOpenItem = { streamVm.openDetails(it) },
                                    onResumeHero = { progress ->
                                        streamVm.resumeProgress(progress)?.let { playbackEngine.play(it, expandPlayer = true) }
                                    },
                                    onOpenSources = { showSources = true },
                                    onOpenSettings = { showSettings = true },
                                    onLoadOpenSamples = { streamVm.loadOpenMovieSamples() },
                                    bottomPadding = innerPadding
                                )
                            }
                        }
                    }
                }

                // Floating bottom dock: Active mini-player bar + Liquid Glass Player ↔ Stream pill
                if (!playbackState.isPlayerExpanded && !isInPip) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        AnimatedVisibility(
                            visible = playbackState.isActive,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 }
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onExpand = { playbackEngine.setPlayerExpanded(true) },
                                onTogglePlay = { playbackEngine.togglePlayPause() },
                                onDismiss = { playbackEngine.stopAndDismiss() }
                            )
                        }

                        LiquidGlassModePill(
                            activeMode = activeMode,
                            onModeSelected = { activeMode = it }
                        )
                    }
                }
            }
        }

        // Full-screen shared playback surface (renders above both personalities smoothly!)
        AnimatedVisibility(
            visible = playbackState.isActive && (playbackState.isPlayerExpanded || isInPip),
            enter = fadeIn(MotionTokens.controlsFade(powerSave)),
            exit = fadeOut(MotionTokens.controlsFade(powerSave)),
            modifier = Modifier.fillMaxSize()
        ) {
            VideoPlayerScreen(
                engine = playbackEngine,
                state = playbackState,
                isInPip = isInPip,
                onMinimize = { playbackEngine.setPlayerExpanded(false) },
                onEnterPip = onEnterPip
            )
        }
    }

    // Unified Stream & Quality Picker Sheet
    val pickerIntent = streamState.pickerIntent
    if (pickerIntent != null) {
        StreamPickerSheet(
            intent = pickerIntent,
            isLoading = streamState.isResolvingStreams,
            streams = streamState.resolvedStreams,
            isMobileDataFiltered = streamState.isOnMobileDataFiltered,
            onSelect = { option ->
                if (pickerIntent == PickerIntent.PLAY) {
                    streamVm.buildPlaybackRequest(option)?.let { req ->
                        streamVm.dismissPicker()
                        playbackEngine.play(req, expandPlayer = true)
                    }
                } else {
                    streamVm.downloadStream(option)
                }
            },
            onDismiss = { streamVm.dismissPicker() }
        )
    }

    // Universal Video & Audio Downloader Sheet
    if (showDownloader) {
        DownloaderSheet(
            uiState = downloaderState,
            downloads = downloads,
            onUrlChange = { downloaderVm.setUrlInput(it) },
            onFetch = { downloaderVm.fetchFormats() },
            onSelectTab = { downloaderVm.selectTab(it) },
            onDownloadFormat = { downloaderVm.enqueueFormat(it) },
            onPause = { downloaderVm.pause(it) },
            onResume = { downloaderVm.resume(it) },
            onDelete = { downloaderVm.delete(it) },
            onDismiss = { showDownloader = false }
        )
    }

    // Sources Manager Sheet
    if (showSources) {
        SourcesManagerSheet(
            sources = streamSources,
            onAddSource = { name, type, url, user, pass -> streamVm.addSource(name, type, url, user, pass) },
            onToggleSource = { id, enabled -> streamVm.toggleSource(id, enabled) },
            onDeleteSource = { id -> streamVm.deleteSource(id) },
            onDismiss = { showSources = false }
        )
    }

    // Global Settings Sheet
    if (showSettings) {
        SettingsSheet(
            settings = settings,
            onDismiss = { showSettings = false },
            onSaveTmdbKey = { key ->
                scope.launch {
                    appPreferences.setTmdbApiKey(key)
                    snackbarHostState.showSnackbar("TMDB API key saved")
                    if (activeMode == AppMode.STREAM) streamVm.loadCategory(streamState.activeCategory)
                }
            },
            onHindiPriorityChange = { scope.launch { appPreferences.setHindiPriority(it) } },
            onFilter4kChange = { scope.launch { appPreferences.setFilter4kOnMobileData(it) } },
            onNightDialogueChange = { scope.launch { appPreferences.setNightDialogueBoost(it) } },
            onAutoPauseBtChange = { scope.launch { appPreferences.setAutoPauseBluetoothDisconnect(it) } },
            onBackgroundAudioChange = { scope.launch { appPreferences.setBackgroundAudioEnabled(it) } },
            onAutoPlayNextChange = { scope.launch { appPreferences.setAutoPlayNextEpisode(it) } },
            onDefaultDecoderChange = { scope.launch { appPreferences.setDefaultDecoderMode(it) } },
            onSubtitleSizeChange = { scope.launch { appPreferences.setSubtitleFontSize(it) } },
            onSubtitleOffsetChange = { scope.launch { appPreferences.setSubtitleBottomOffset(it) } },
            onSubtitleOutlineChange = { scope.launch { appPreferences.setSubtitleEdgeOutline(it) } },
            onOpenSources = { showSources = true }
        )
    }
}
