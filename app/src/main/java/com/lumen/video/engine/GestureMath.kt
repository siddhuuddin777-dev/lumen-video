package com.lumen.video.engine

import kotlin.math.abs

enum class GestureZone {
    LEFT_BRIGHTNESS,
    CENTER_SEEK,
    RIGHT_VOLUME
}

enum class ActiveGestureType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    PINCH_ZOOM
}

/**
 * Pure Kotlin non-overlapping gesture geometry and math.
 * - Left 30% vertical drag: Brightness (-0.50 extra-dim night overlay .. 1.00 max)
 * - Center 40% horizontal drag: Smooth seek preview
 * - Right 30% vertical drag: Volume (0.00 .. 2.00 = 200% software boost)
 */
object GestureMath {
    const val LEFT_ZONE_RATIO = 0.30f
    const val RIGHT_ZONE_START_RATIO = 0.70f

    const val MIN_BRIGHTNESS = -0.60f // Negative values activate AMOLED extra-dim overlay
    const val MAX_BRIGHTNESS = 1.00f
    const val MIN_VOLUME = 0.00f
    const val MAX_VOLUME = 2.00f // 200% software gain boost
    const val MIN_ZOOM = 1.00f
    const val MAX_ZOOM = 3.50f

    const val DOUBLE_TAP_SKIP_MS = 10_000L

    fun resolveZone(startX: Float, widthPx: Float): GestureZone {
        if (widthPx <= 0f) return GestureZone.CENTER_SEEK
        val fraction = (startX / widthPx).coerceIn(0f, 1f)
        return when {
            fraction < LEFT_ZONE_RATIO -> GestureZone.LEFT_BRIGHTNESS
            fraction > RIGHT_ZONE_START_RATIO -> GestureZone.RIGHT_VOLUME
            else -> GestureZone.CENTER_SEEK
        }
    }

    fun isDoubleTapLeft(tapX: Float, widthPx: Float): Boolean =
        widthPx > 0f && tapX < widthPx * 0.45f

    fun isDoubleTapRight(tapX: Float, widthPx: Float): Boolean =
        widthPx > 0f && tapX > widthPx * 0.55f

    fun applyBrightnessDrag(current: Float, deltaY: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return current
        val delta = (-deltaY / (heightPx * 0.70f)) * (MAX_BRIGHTNESS - MIN_BRIGHTNESS)
        return (current + delta).coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
    }

    fun extraDimAlpha(brightness: Float): Float {
        if (brightness >= 0f) return 0f
        return (abs(brightness) / abs(MIN_BRIGHTNESS) * 0.78f).coerceIn(0f, 0.78f)
    }

    fun systemWindowBrightness(brightness: Float): Float =
        brightness.coerceIn(0.01f, 1.0f)

    fun applyVolumeDrag(current: Float, deltaY: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return current
        val delta = (-deltaY / (heightPx * 0.65f)) * MAX_VOLUME
        return (current + delta).coerceIn(MIN_VOLUME, MAX_VOLUME)
    }

    fun applySeekDrag(
        initialPositionMs: Long,
        totalDragX: Float,
        widthPx: Float,
        durationMs: Long
    ): Long {
        if (widthPx <= 0f || durationMs <= 0L) return initialPositionMs.coerceAtLeast(0L)
        // Full horizontal drag maps cleanly to 90 seconds (or full duration if shorter)
        val spanMs = minOf(90_000L, durationMs)
        val deltaMs = ((totalDragX / widthPx) * spanMs).toLong()
        return (initialPositionMs + deltaMs).coerceIn(0L, durationMs)
    }

    fun clampZoom(scale: Float): Float = scale.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun clampPan(offset: Float, containerSize: Float, scale: Float): Float {
        if (scale <= 1f || containerSize <= 0f) return 0f
        val maxOffset = (containerSize * (scale - 1f)) / 2f
        return offset.coerceIn(-maxOffset, maxOffset)
    }

    fun formatDurationMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun formatSeekDelta(deltaMs: Long): String {
        val sign = if (deltaMs >= 0L) "+" else "-"
        val secs = abs(deltaMs) / 1000L
        return "$sign${secs}s"
    }
}
