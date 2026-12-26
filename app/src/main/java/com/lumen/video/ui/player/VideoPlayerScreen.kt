package com.lumen.video.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lumen.video.engine.ActiveGestureType
import com.lumen.video.engine.AspectRatioMode
import com.lumen.video.engine.GestureMath
import com.lumen.video.engine.GestureZone
import com.lumen.video.engine.PlaybackEngine
import com.lumen.video.engine.PlaybackUiState
import com.lumen.video.theme.LocalPowerSaveMode
import com.lumen.video.theme.LocalSpeedChangeHaptics
import com.lumen.video.theme.LumenColors
import com.lumen.video.theme.MotionTokens
import com.lumen.video.ui.components.HdrBadge
import com.lumen.video.ui.components.SpecBadge
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class PlayerSheet { NONE, AUDIO, SUBTITLES, SPEED }

@Composable
fun VideoPlayerScreen(
    engine: PlaybackEngine,
    state: PlaybackUiState,
    isInPip: Boolean,
    onMinimize: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val powerSave = LocalPowerSaveMode.current
    // Strict Haptics Rule: ONLY invoke speedChangeHaptics when changing video speed!
    val speedChangeHaptics = LocalSpeedChangeHaptics.current
    val scope = rememberCoroutineScope()

    var controlsVisible by remember { mutableStateOf(true) }
    var screenLocked by remember { mutableStateOf(false) }
    var rotationLocked by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Gesture state
    var brightness by remember { mutableFloatStateOf(0.55f) }
    var activeGesture by remember { mutableStateOf(ActiveGestureType.NONE) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var doubleTapFeedback by remember { mutableStateOf<String?>(null) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Scrubbing state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var hideControlsJob by remember { mutableStateOf<Job?>(null) }
    var doubleTapClearJob by remember { mutableStateOf<Job?>(null) }

    fun scheduleAutoHide() {
        hideControlsJob?.cancel()
        if (state.isPlaying && activeSheet == PlayerSheet.NONE && !isScrubbing) {
            hideControlsJob = scope.launch {
                delay(MotionTokens.CONTROLS_AUTO_HIDE_MS)
                controlsVisible = false
            }
        }
    }

    LaunchedEffect(controlsVisible, state.isPlaying, activeSheet, isScrubbing) {
        if (controlsVisible) scheduleAutoHide()
    }

    // Apply brightness to window + keep screen on while playing
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(brightness, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        val lp = window.attributes
        lp.screenBrightness = GestureMath.systemWindowBrightness(brightness)
        window.attributes = lp
    }

    // External subtitle file picker (.srt / .ass / .vtt)
    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            engine.loadExternalSubtitle(uri.toString())
        }
    }

    BackHandler {
        if (activeSheet != PlayerSheet.NONE) {
            activeSheet = PlayerSheet.NONE
        } else if (screenLocked) {
            // Keep locked; prompt subtle tap
            controlsVisible = true
        } else {
            onMinimize()
        }
    }

    // Track last tap for clean double-tap skip without interfering with drag/long-press
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }

    // Surface scale calculation for AspectRatioMode (Fit / Fill / Zoom / 16:9)
    val videoAspect = if (state.videoWidth > 0 && state.videoHeight > 0) {
        state.videoWidth.toFloat() / state.videoHeight.toFloat()
    } else 16f / 9f
    val containerAspect = if (containerSize.width > 0 && containerSize.height > 0) {
        containerSize.width.toFloat() / containerSize.height.toFloat()
    } else 16f / 9f

    val baseScale = when (state.aspectRatioMode) {
        AspectRatioMode.FIT -> Offset(1f, 1f)
        AspectRatioMode.FILL -> {
            if (videoAspect > containerAspect) {
                Offset(videoAspect / containerAspect, videoAspect / containerAspect)
            } else {
                Offset(containerAspect / videoAspect, containerAspect / videoAspect)
            }
        }
        AspectRatioMode.ZOOM -> Offset(1.28f, 1.28f)
        AspectRatioMode.RATIO_16_9 -> {
            val targetRatio = 16f / 9f
            val stretchX = (targetRatio / videoAspect).coerceIn(0.6f, 1.8f)
            Offset(stretchX, 1f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LumenColors.Black)
            .onSizeChanged { containerSize = it }
    ) {
        // Hardware-first SurfaceView (lowest power & zero frame drops at 120Hz)
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            engine.attachSurfaceView(this@apply)
                        }
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            engine.clearSurfaceView(this@apply)
                        }
                    })
                }
            },
            update = { surface -> engine.attachSurfaceView(surface) },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = baseScale.x * zoomScale
                    scaleY = baseScale.y * zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        )

        // Extra-dim night overlay below 0% brightness on AMOLED
        val dimAlpha = GestureMath.extraDimAlpha(brightness)
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        // Non-overlapping gesture overlay (disabled when Screen Locked or in PiP)
        if (!isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(screenLocked, containerSize, state.durationMs, state.positionMs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val startY = down.position.y
                            val widthPx = size.width.toFloat()
                            val heightPx = size.height.toFloat()
                            val downTime = System.currentTimeMillis()

                            var totalDragX = 0f
                            var totalDragY = 0f
                            var hasDragged = false
                            var longPressTriggered = false
                            var pinchUsed = false
                            val zone = GestureMath.resolveZone(startX, widthPx)
                            val initialPosMs = state.positionMs

                            // Long-press 2x speed boost coroutine
                            val longPressJob = if (!screenLocked) {
                                scope.launch {
                                    delay(420L)
                                    if (!hasDragged && !pinchUsed) {
                                        longPressTriggered = true
                                        speedChangeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        engine.beginTemp2xSpeed()
                                    }
                                }
                            } else null

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (screenLocked) continue

                                    if (pressed.size >= 2) {
                                        pinchUsed = true
                                        longPressJob?.cancel()
                                        activeGesture = ActiveGestureType.PINCH_ZOOM
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        if (zoomDelta != 1f || panDelta != Offset.Zero) {
                                            val newScale = GestureMath.clampZoom(zoomScale * zoomDelta)
                                            zoomScale = newScale
                                            panOffset = if (newScale <= 1.02f) {
                                                Offset.Zero
                                            } else {
                                                Offset(
                                                    x = GestureMath.clampPan(panOffset.x + panDelta.x, widthPx, newScale),
                                                    y = GestureMath.clampPan(panOffset.y + panDelta.y, heightPx, newScale)
                                                )
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                        continue
                                    }

                                    val change = pressed.first()
                                    val dx = change.position.x - change.previousPosition.x
                                    val dy = change.position.y - change.previousPosition.y
                                    totalDragX += dx
                                    totalDragY += dy

                                    if (!hasDragged && (abs(totalDragX) > 22f || abs(totalDragY) > 22f)) {
                                        hasDragged = true
                                        longPressJob?.cancel()
                                        if (!longPressTriggered) {
                                            activeGesture = when (zone) {
                                                GestureZone.LEFT_BRIGHTNESS -> if (abs(totalDragY) > abs(totalDragX)) ActiveGestureType.BRIGHTNESS else ActiveGestureType.NONE
                                                GestureZone.RIGHT_VOLUME -> if (abs(totalDragY) > abs(totalDragX)) ActiveGestureType.VOLUME else ActiveGestureType.NONE
                                                GestureZone.CENTER_SEEK -> if (abs(totalDragX) > abs(totalDragY)) ActiveGestureType.SEEK else ActiveGestureType.NONE
                                            }
                                        }
                                    }

                                    if (hasDragged && !longPressTriggered && !pinchUsed) {
                                        when (activeGesture) {
                                            ActiveGestureType.BRIGHTNESS -> {
                                                brightness = GestureMath.applyBrightnessDrag(brightness, dy, heightPx)
                                                change.consume()
                                            }
                                            ActiveGestureType.VOLUME -> {
                                                val nextVol = GestureMath.applyVolumeDrag(state.softwareVolume, dy, heightPx)
                                                engine.setSoftwareVolume(nextVol)
                                                change.consume()
                                            }
                                            ActiveGestureType.SEEK -> {
                                                val target = GestureMath.applySeekDrag(initialPosMs, totalDragX, widthPx, state.durationMs)
                                                seekPreviewMs = target
                                                seekDeltaMs = target - initialPosMs
                                                change.consume()
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            } finally {
                                longPressJob?.cancel()
                                if (longPressTriggered) {
                                    speedChangeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    engine.endTemp2xSpeed()
                                } else if (activeGesture == ActiveGestureType.SEEK) {
                                    engine.seekTo(seekPreviewMs)
                                } else if (!hasDragged && !pinchUsed && !screenLocked) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTimeMs < 270L && abs(startX - lastTapX) < widthPx * 0.25f) {
                                        when {
                                            GestureMath.isDoubleTapLeft(startX, widthPx) -> {
                                                engine.skipBy(-GestureMath.DOUBLE_TAP_SKIP_MS)
                                                doubleTapFeedback = "-10s"
                                            }
                                            GestureMath.isDoubleTapRight(startX, widthPx) -> {
                                                engine.skipBy(GestureMath.DOUBLE_TAP_SKIP_MS)
                                                doubleTapFeedback = "+10s"
                                            }
                                            else -> engine.togglePlayPause()
                                        }
                                        doubleTapClearJob?.cancel()
                                        doubleTapClearJob = scope.launch {
                                            delay(650L)
                                            doubleTapFeedback = null
                                        }
                                        lastTapTimeMs = 0L
                                    } else if (now - downTime < 400L) {
                                        lastTapTimeMs = now
                                        lastTapX = startX
                                        controlsVisible = !controlsVisible
                                    }
                                } else if (!hasDragged && screenLocked) {
                                    controlsVisible = !controlsVisible
                                }
                                activeGesture = ActiveGestureType.NONE
                            }
                        }
                    }
            )
        }

        // Crisp AMOLED edge-outlined subtitles
        val subtitleText = state.activeSubtitleText
        if (!subtitleText.isNullOrBlank() && !state.subtitlesDisabled && !isInPip) {
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = state.subtitleStyle.bottomOffsetDp.dp)
            ) {
                OutlinedSubtitleText(
                    text = subtitleText,
                    fontSizeSp = state.subtitleStyle.fontSizeSp,
                    edgeOutline = state.subtitleStyle.edgeOutlineEnabled
                )
            }
        }

        // Buffering indicator
        if (state.isBuffering && !isInPip) {
            CircularProgressIndicator(
                color = LumenColors.TextPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center).size(42.dp)
            )
        }

        // Active gesture HUD (minimal, centered)
        if (!isInPip && (activeGesture != ActiveGestureType.NONE && activeGesture != ActiveGestureType.PINCH_ZOOM || state.isTemp2xActive || doubleTapFeedback != null)) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0A0A0D))
                    .border(0.5.dp, LumenColors.BorderGlass, RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                when {
                    state.isTemp2xActive -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = LumenColors.AccentRed, modifier = Modifier.size(18.dp))
                        Text("2.0×", style = MaterialTheme.typography.titleMedium, color = LumenColors.TextPrimary)
                    }
                    doubleTapFeedback != null -> Text(
                        text = doubleTapFeedback.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = LumenColors.TextPrimary
                    )
                    activeGesture == ActiveGestureType.BRIGHTNESS -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BrightnessMedium, contentDescription = null, tint = LumenColors.TextPrimary, modifier = Modifier.size(18.dp))
                        val pct = ((brightness / GestureMath.MAX_BRIGHTNESS) * 100).toInt()
                        Text(if (pct < 0) "Dim ${abs(pct)}%" else "$pct%", style = MaterialTheme.typography.titleMedium)
                    }
                    activeGesture == ActiveGestureType.VOLUME -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = if (state.softwareVolume > 1f) LumenColors.AccentAmber else LumenColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Text("${(state.softwareVolume * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    }
                    activeGesture == ActiveGestureType.SEEK -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(GestureMath.formatDurationMs(seekPreviewMs), style = MaterialTheme.typography.titleLarge)
                        Text(GestureMath.formatSeekDelta(seekDeltaMs), style = MaterialTheme.typography.labelSmall, color = LumenColors.AccentRed)
                    }
                }
            }
        }

        // Transient status banner (SW fallback, BT disconnect pause, track change)
        state.statusBanner?.takeIf { !isInPip }?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 66.dp)
                    .clip(CircleShape)
                    .background(Color(0xDD101014))
                    .border(0.5.dp, LumenColors.BorderGlass, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(msg, style = MaterialTheme.typography.labelMedium, color = LumenColors.TextPrimary)
            }
        }

        // Error card
        state.errorMessage?.takeIf { !isInPip }?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LumenColors.Surface1)
                    .border(0.5.dp, LumenColors.AccentRed.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Playback Error", style = MaterialTheme.typography.titleMedium, color = LumenColors.AccentRed)
                Text(err, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { engine.toggleDecoder() }) {
                        Text("Try ${state.decoderMode.toggle().badge}", color = LumenColors.TextPrimary)
                    }
                    Button(
                        onClick = onMinimize,
                        colors = ButtonDefaults.buttonColors(containerColor = LumenColors.TextPrimary, contentColor = LumenColors.Black)
                    ) {
                        Text("Back")
                    }
                }
            }
        }

        // Auto-play Next Episode countdown chip
        val countdown = state.nextEpisodeCountdownSec
        if (countdown != null && !isInPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 98.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEE141418))
                    .border(0.75.dp, LumenColors.BorderGlass, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column {
                    Text("Next Episode in ${countdown}s", style = MaterialTheme.typography.labelMedium)
                    state.request?.nextEpisode?.title?.let { nextTitle ->
                        Text(nextTitle, style = MaterialTheme.typography.labelSmall, color = LumenColors.TextSecondary, maxLines = 1)
                    }
                }
                Button(
                    onClick = { engine.playNextEpisodeNow() },
                    colors = ButtonDefaults.buttonColors(containerColor = LumenColors.AccentRed, contentColor = LumenColors.TextPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Play", style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenColors.TextSecondary,
                    modifier = Modifier.clickable { engine.cancelNextEpisodeCountdown() }.padding(horizontal = 4.dp)
                )
            }
        }

        // Screen/Pocket Lock unlock pill when locked
        if (screenLocked && controlsVisible && !isInPip) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC121216))
                    .border(0.75.dp, LumenColors.BorderGlass, CircleShape)
                    .clickable {
                        screenLocked = false
                        scheduleAutoHide()
                    }
                    .padding(14.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock Screen", tint = LumenColors.TextPrimary)
            }
        }

        // Clean auto-hiding Top & Bottom Controls (Zero Overlap)
        AnimatedVisibility(
            visible = controlsVisible && !screenLocked && !isInPip,
            enter = fadeIn(MotionTokens.controlsFade(powerSave)),
            exit = fadeOut(MotionTokens.controlsFade(powerSave)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top bar: Back, Title, HW/SW pill, Audio, Subtitles, Lock
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    IconButton(onClick = onMinimize) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = LumenColors.TextPrimary)
                    }
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = state.request?.title.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = LumenColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            state.videoCodecLabel?.let { SpecBadge(it) }
                            if (state.isHdrVideo) HdrBadge()
                            if (state.autoSwFallbackTriggered) SpecBadge("AUTO SW", contentColor = LumenColors.AccentAmber)
                        }
                    }

                    // One-tap HW/SW decoder pill
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (state.decoderMode.badge == "SW") LumenColors.AccentAmber.copy(alpha = 0.2f) else Color(0x991A1A20))
                            .border(0.75.dp, if (state.decoderMode.badge == "SW") LumenColors.AccentAmber else LumenColors.BorderGlass, CircleShape)
                            .clickable { engine.toggleDecoder() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = state.decoderMode.badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.decoderMode.badge == "SW") LumenColors.AccentAmber else LumenColors.TextPrimary
                        )
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.AUDIO }) {
                        Icon(Icons.Rounded.Audiotrack, contentDescription = "Audio Tracks", tint = LumenColors.TextPrimary)
                    }
                    IconButton(onClick = { activeSheet = PlayerSheet.SUBTITLES }) {
                        Icon(
                            Icons.Rounded.Subtitles,
                            contentDescription = "Subtitles",
                            tint = if (state.subtitlesDisabled) LumenColors.TextTertiary else LumenColors.TextPrimary
                        )
                    }
                    IconButton(onClick = { screenLocked = true; controlsVisible = false }) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock Screen", tint = LumenColors.TextPrimary)
                    }
                }

                // Bottom bar: thin seek bar + timestamps + playback controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))))
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    val displayPos = if (isScrubbing) scrubPositionMs else state.positionMs
                    val dur = state.durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (displayPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isScrubbing = true
                            scrubPositionMs = (frac * dur).toLong()
                        },
                        onValueChangeFinished = {
                            engine.seekTo(scrubPositionMs)
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = LumenColors.TextPrimary,
                            activeTrackColor = LumenColors.AccentRed,
                            inactiveTrackColor = Color(0x44FFFFFF)
                        ),
                        modifier = Modifier.fillMaxWidth().height(26.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(GestureMath.formatDurationMs(displayPos), style = MaterialTheme.typography.labelSmall, color = LumenColors.TextPrimary)
                        Text(GestureMath.formatDurationMs(state.durationMs), style = MaterialTheme.typography.labelSmall, color = LumenColors.TextSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { engine.skipBy(-GestureMath.DOUBLE_TAP_SKIP_MS) }) {
                                Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = LumenColors.TextPrimary)
                            }
                            IconButton(
                                onClick = { engine.togglePlayPause() },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(LumenColors.TextPrimary)
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = LumenColors.Black,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            IconButton(onClick = { engine.skipBy(GestureMath.DOUBLE_TAP_SKIP_MS) }) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = LumenColors.TextPrimary)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Speed pill
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x991A1A20))
                                    .border(0.5.dp, LumenColors.BorderSubtle, CircleShape)
                                    .clickable { activeSheet = PlayerSheet.SPEED }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${if (state.playbackSpeed % 1f == 0f) state.playbackSpeed.toInt() else state.playbackSpeed}×",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LumenColors.TextPrimary
                                )
                            }

                            // Aspect Ratio cycle (Fit / Fill / Zoom / 16:9)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x991A1A20))
                                    .clickable { engine.cycleAspectRatio() }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect Ratio", tint = LumenColors.TextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(state.aspectRatioMode.label, style = MaterialTheme.typography.labelSmall, color = LumenColors.TextPrimary)
                            }

                            // Rotation lock toggle
                            IconButton(onClick = {
                                rotationLocked = !rotationLocked
                                activity?.requestedOrientation = if (rotationLocked) {
                                    ActivityInfo.SCREEN_ORIENTATION_LOCKED
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            }) {
                                Icon(
                                    Icons.Rounded.ScreenRotation,
                                    contentDescription = "Rotation Lock",
                                    tint = if (rotationLocked) LumenColors.AccentRed else LumenColors.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Picture-in-Picture
                            IconButton(onClick = onEnterPip) {
                                Icon(
                                    Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = "Picture in Picture",
                                    tint = LumenColors.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Track / Audio / Night Dialogue Boost Sheet
    if (activeSheet == PlayerSheet.AUDIO) {
        AudioTracksSheet(
            state = state,
            onSelectTrack = { engine.selectAudioTrack(it); activeSheet = PlayerSheet.NONE },
            onToggleDialogueBoost = { engine.toggleNightDialogueBoost() },
            onToggleBackgroundAudio = { engine.toggleBackgroundAudio() },
            onDismiss = { activeSheet = PlayerSheet.NONE }
        )
    }

    // Subtitles Sheet (embedded + external + live sync offset +/- ms + size + position + edge outline)
    if (activeSheet == PlayerSheet.SUBTITLES) {
        SubtitlesSheet(
            state = state,
            onSelectTrack = { engine.selectSubtitleTrack(it); activeSheet = PlayerSheet.NONE },
            onPickExternalFile = {
                subtitlePicker.launch(arrayOf("*/*"))
            },
            onAdjustDelay = { engine.adjustSubtitleDelay(it) },
            onFontSizeChange = { engine.setSubtitleStyle(fontSizeSp = it) },
            onOffsetChange = { engine.setSubtitleStyle(bottomOffsetDp = it) },
            onOutlineChange = { engine.setSubtitleStyle(outline = it) },
            onDismiss = { activeSheet = PlayerSheet.NONE }
        )
    }

    // Playback Speed Sheet — triggers strict Haptics ONLY here (and 2x long press)
    if (activeSheet == PlayerSheet.SPEED) {
        SpeedSheet(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = { speed ->
                speedChangeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                engine.setPlaybackSpeed(speed)
                activeSheet = PlayerSheet.NONE
            },
            onDismiss = { activeSheet = PlayerSheet.NONE }
        )
    }
}

@Composable
private fun OutlinedSubtitleText(
    text: String,
    fontSizeSp: Float,
    edgeOutline: Boolean
) {
    val baseStyle = TextStyle(
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.28f).sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
    Box(contentAlignment = Alignment.Center) {
        if (edgeOutline) {
            Text(
                text = text,
                style = baseStyle.copy(
                    color = LumenColors.Black,
                    drawStyle = Stroke(width = 6f, join = StrokeJoin.Round)
                )
            )
        }
        Text(
            text = text,
            style = baseStyle.copy(
                color = LumenColors.TextPrimary,
                shadow = if (edgeOutline) Shadow(Color.Black, blurRadius = 4f) else null
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioTracksSheet(
    state: PlaybackUiState,
    onSelectTrack: (com.lumen.video.engine.TrackOption) -> Unit,
    onToggleDialogueBoost: () -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Audio & Earbuds", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LumenColors.Surface2)
                    .clickable(onClick = onToggleDialogueBoost)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = LumenColors.AccentTeal)
                    Column {
                        Text("Night Dialogue Boost", style = MaterialTheme.typography.titleSmall)
                        Text("Soft compressor tuned for GOBOULT Z60", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Switch(checked = state.nightDialogueBoost, onCheckedChange = { onToggleDialogueBoost() })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LumenColors.Surface2)
                    .clickable(onClick = onToggleBackgroundAudio)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background Audio", style = MaterialTheme.typography.titleSmall)
                    Text("Continue playing with screen off", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = state.backgroundAudioEnabled, onCheckedChange = { onToggleBackgroundAudio() })
            }

            HorizontalDivider(color = LumenColors.BorderSubtle)
            Text("Tracks", style = MaterialTheme.typography.titleSmall, color = LumenColors.TextSecondary)
            if (state.audioTracks.isEmpty()) {
                Text("Default audio track active", style = MaterialTheme.typography.bodySmall)
            } else {
                state.audioTracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (track.selected) LumenColors.Surface3 else LumenColors.Void)
                            .clickable { onSelectTrack(track) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(track.label, style = MaterialTheme.typography.titleSmall)
                        if (track.selected) SpecBadge("ACTIVE", contentColor = LumenColors.AccentGreen)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitlesSheet(
    state: PlaybackUiState,
    onSelectTrack: (com.lumen.video.engine.TrackOption?) -> Unit,
    onPickExternalFile: () -> Unit,
    onAdjustDelay: (Long) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onOffsetChange: (Float) -> Unit,
    onOutlineChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Subtitles & Sync", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(
                onClick = onPickExternalFile,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load External .SRT / .ASS / .VTT", color = LumenColors.TextPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Sync: ${state.subtitleStyle.delayMs} ms", style = MaterialTheme.typography.titleSmall, modifier = Modifier.align(Alignment.CenterVertically))
                Spacer(Modifier.weight(1f))
                listOf(-500L to "-500", -100L to "-100", 100L to "+100", 500L to "+500").forEach { (delta, label) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(LumenColors.Surface2)
                            .clickable { onAdjustDelay(delta) }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = LumenColors.TextPrimary)
                    }
                }
            }

            Text("Font Size: ${state.subtitleStyle.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.bodySmall)
            Slider(value = state.subtitleStyle.fontSizeSp, onValueChange = onFontSizeChange, valueRange = 12f..32f)
            Text("Vertical Position: ${state.subtitleStyle.bottomOffsetDp.toInt()} dp", style = MaterialTheme.typography.bodySmall)
            Slider(value = state.subtitleStyle.bottomOffsetDp, onValueChange = onOffsetChange, valueRange = 16f..140f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Crisp AMOLED Edge Outline", style = MaterialTheme.typography.titleSmall)
                Switch(checked = state.subtitleStyle.edgeOutlineEnabled, onCheckedChange = onOutlineChange)
            }

            HorizontalDivider(color = LumenColors.BorderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (state.subtitlesDisabled) LumenColors.Surface3 else LumenColors.Void)
                    .clickable { onSelectTrack(null) }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Off", style = MaterialTheme.typography.titleSmall)
                if (state.subtitlesDisabled) SpecBadge("ACTIVE")
            }
            state.subtitleTracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (track.selected && !state.subtitlesDisabled && state.externalSubtitleCues.isEmpty()) LumenColors.Surface3 else LumenColors.Void)
                        .clickable { onSelectTrack(track) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(track.label, style = MaterialTheme.typography.titleSmall)
                    if (track.selected && !state.subtitlesDisabled && state.externalSubtitleCues.isEmpty()) {
                        SpecBadge("ACTIVE", contentColor = LumenColors.AccentGreen)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Playback Speed", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.take(5).forEach { spd ->
                    SpeedChip(spd, abs(spd - currentSpeed) < 0.01f, { onSelectSpeed(spd) }, Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.drop(5).forEach { spd ->
                    SpeedChip(spd, abs(spd - currentSpeed) < 0.01f, { onSelectSpeed(spd) }, Modifier.weight(1f))
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SpeedChip(speed: Float, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) LumenColors.AccentRed else LumenColors.Surface2)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = "${if (speed % 1f == 0f) speed.toInt() else speed}×",
            style = MaterialTheme.typography.labelMedium,
            color = LumenColors.TextPrimary
        )
    }
}
