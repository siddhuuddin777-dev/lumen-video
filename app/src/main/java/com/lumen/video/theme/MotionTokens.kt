package com.lumen.video.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * 120Hz spring physics tuned for the Nothing Phone (4a) LTPS/LTPO AMOLED panel.
 * Automatically degrades to crisp, low-overhead transitions when Power Save Mode is active.
 */
object MotionTokens {

    const val MODE_SWITCH_FADE_MS = 180
    const val CONTROLS_AUTO_HIDE_MS = 3500L
    const val CONTROLS_FADE_MS = 190
    const val NEXT_EPISODE_COUNTDOWN_SECONDS = 8

    fun <T> pillSpring(powerSaveMode: Boolean): FiniteAnimationSpec<T> =
        if (powerSaveMode) snap()
        else spring(
            dampingRatio = 0.78f,
            stiffness = 520f
        )

    fun dpSpring(powerSaveMode: Boolean): FiniteAnimationSpec<Dp> =
        if (powerSaveMode) tween(durationMillis = 80)
        else spring(
            dampingRatio = 0.80f,
            stiffness = 480f
        )

    fun floatSpring(powerSaveMode: Boolean): FiniteAnimationSpec<Float> =
        if (powerSaveMode) tween(durationMillis = 90)
        else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 460f
        )

    fun offsetSpring(powerSaveMode: Boolean): FiniteAnimationSpec<IntOffset> =
        if (powerSaveMode) tween(durationMillis = 120)
        else spring(
            dampingRatio = 0.84f,
            stiffness = 440f
        )

    fun modeFade(powerSaveMode: Boolean): FiniteAnimationSpec<Float> =
        if (powerSaveMode) snap()
        else tween(durationMillis = MODE_SWITCH_FADE_MS)

    fun controlsFade(powerSaveMode: Boolean): FiniteAnimationSpec<Float> =
        if (powerSaveMode) snap()
        else tween(durationMillis = CONTROLS_FADE_MS)
}
