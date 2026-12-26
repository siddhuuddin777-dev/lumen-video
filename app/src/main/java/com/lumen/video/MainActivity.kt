package com.lumen.video

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.media3.common.util.UnstableApi
import com.lumen.video.data.prefs.AppPreferences
import com.lumen.video.engine.ExternalSubtitle
import com.lumen.video.engine.PlaybackEngine
import com.lumen.video.engine.PlaybackRequest
import com.lumen.video.engine.PlaybackService
import com.lumen.video.engine.PlaybackSide
import com.lumen.video.navigation.AppRoot
import com.lumen.video.theme.LumenTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playbackEngine: PlaybackEngine

    @Inject
    lateinit var appPreferences: AppPreferences

    private var isPowerSaveMode by mutableStateOf(false)
    private var isInPip by mutableStateOf(false)
    private var incomingSharedUrl by mutableStateOf<String?>(null)

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                updatePowerSaveState()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Zero splash animation for instant cold launch to Player mode
        val splash = installSplashScreen()
        splash.setOnExitAnimationListener { it.remove() }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        configureHighRefreshRateAndCutout()
        updatePowerSaveState()

        ContextCompat.registerReceiver(
            this,
            powerSaveReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        handleIncomingIntent(intent)

        setContent {
            LumenTheme(powerSaveMode = isPowerSaveMode) {
                AppRoot(
                    playbackEngine = playbackEngine,
                    appPreferences = appPreferences,
                    isInPip = isInPip,
                    incomingSharedUrl = incomingSharedUrl,
                    onSharedUrlConsumed = { incomingSharedUrl = null },
                    onEnterPip = { enterVideoPip() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        if (!isInPip) {
            playbackEngine.onAppBackgrounded()
            // Start MediaSessionService when background audio or audio-only playback continues
            val state = playbackEngine.state.value
            if (state.isActive && state.isPlaying && (state.backgroundAudioEnabled || state.request?.isAudioOnly == true)) {
                runCatching {
                    ContextCompat.startForegroundService(this, Intent(this, PlaybackService::class.java))
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playbackEngine.state.value
        if (state.isActive && state.isPlayerExpanded && state.isPlaying && !(state.request?.isAudioOnly ?: false)) {
            enterVideoPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(powerSaveReceiver) }
        super.onDestroy()
    }

    private fun updatePowerSaveState() {
        val pm = getSystemService(PowerManager::class.java)
        isPowerSaveMode = pm?.isPowerSaveMode == true
    }

    private fun configureHighRefreshRateAndCutout() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        // Prefer 120Hz display mode at native resolution (Nothing Phone 4a)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val disp = display ?: return
            val current = disp.mode
            val best120 = disp.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (best120 != null && best120.refreshRate > current.refreshRate) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best120.modeId
                }
            }
        }
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val s = playbackEngine.state.value
        val w = s.videoWidth.takeIf { it > 0 } ?: 16
        val h = s.videoHeight.takeIf { it > 0 } ?: 9
        val ratio = (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.35f)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational((ratio * 100).toInt(), 100))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    /**
     * External Player Ready (Stremio, browsers, file managers) + Android Share menu downloader.
     */
    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return
                val title = intent.getStringExtra("title")
                    ?: intent.getStringExtra(Intent.EXTRA_TITLE)
                    ?: dataUri.lastPathSegment?.substringBeforeLast('.')
                    ?: "External Stream"

                val startPosMs = intent.getIntExtra("position", 0).takeIf { it > 0 }?.toLong()
                    ?: intent.getLongExtra("position", 0L).coerceAtLeast(0L)

                val subtitles = extractSubtitleExtras(intent)
                val isAudio = intent.type?.startsWith("audio/") == true

                playbackEngine.play(
                    PlaybackRequest(
                        contentKey = "ext:${dataUri}",
                        uri = dataUri.toString(),
                        title = title,
                        externalSubtitles = subtitles,
                        startPositionMs = startPosMs,
                        side = PlaybackSide.EXTERNAL,
                        isAudioOnly = isAudio
                    ),
                    expandPlayer = !isAudio
                )
            }

            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    val urlMatch = Regex("""https?://\S+""").find(sharedText)?.value
                    if (!urlMatch.isNullOrBlank()) {
                        incomingSharedUrl = urlMatch
                    }
                }
            }
        }
    }

    private fun extractSubtitleExtras(intent: Intent): List<ExternalSubtitle> {
        val list = mutableListOf<ExternalSubtitle>()
        intent.getStringExtra("subtitles_location")?.takeIf { it.isNotBlank() }?.let {
            list += ExternalSubtitle(uri = it, label = "External")
        }
        @Suppress("DEPRECATION")
        val subsArray = intent.getParcelableArrayExtra("subs")
        subsArray?.forEachIndexed { idx, p ->
            val subUri = p as? Uri ?: return@forEachIndexed
            list += ExternalSubtitle(uri = subUri.toString(), label = "Subtitle ${idx + 1}")
        }
        intent.getStringArrayExtra("subs.name")?.let { names ->
            return list.mapIndexed { idx, sub ->
                names.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let { sub.copy(label = it) } ?: sub
            }
        }
        return list.distinctBy { it.uri }
    }
}
