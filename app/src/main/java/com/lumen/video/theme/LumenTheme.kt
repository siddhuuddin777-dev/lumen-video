package com.lumen.video.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Exposes live PowerManager.isPowerSaveMode state so glass surfaces and springs
 * drop immediately to pure #000000 AMOLED with simplified transitions.
 */
val LocalPowerSaveMode = compositionLocalOf { false }

/**
 * Strict Haptics Rule:
 * LocalHapticFeedback is globally disabled (no-op) across the entire app.
 * ONLY video speed changes (speed menu selection or long-press 2x trigger/release)
 * invoke LocalSpeedChangeHaptics.
 */
val LocalSpeedChangeHaptics = compositionLocalOf<HapticFeedback> { NoOpHapticFeedback }

private object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

private val LumenDarkColorScheme = darkColorScheme(
    primary = LumenColors.TextPrimary,
    onPrimary = LumenColors.Black,
    secondary = LumenColors.AccentRed,
    onSecondary = LumenColors.TextPrimary,
    tertiary = LumenColors.AccentTeal,
    background = LumenColors.Black,
    onBackground = LumenColors.TextPrimary,
    surface = LumenColors.Black,
    onSurface = LumenColors.TextPrimary,
    surfaceVariant = LumenColors.Surface2,
    onSurfaceVariant = LumenColors.TextSecondary,
    surfaceContainerLowest = LumenColors.Black,
    surfaceContainerLow = LumenColors.Void,
    surfaceContainer = LumenColors.Surface1,
    surfaceContainerHigh = LumenColors.Surface2,
    surfaceContainerHighest = LumenColors.Surface3,
    outline = LumenColors.BorderSubtle,
    outlineVariant = LumenColors.BorderGlass,
    error = LumenColors.AccentRed,
    onError = LumenColors.TextPrimary
)

@Composable
fun LumenTheme(
    powerSaveMode: Boolean,
    content: @Composable () -> Unit
) {
    // Capture the real platform HapticFeedback ONLY for the speed-change channel.
    val platformHaptics = LocalHapticFeedback.current
    val noOpHaptics = remember { NoOpHapticFeedback }

    CompositionLocalProvider(
        LocalPowerSaveMode provides powerSaveMode,
        LocalSpeedChangeHaptics provides platformHaptics,
        LocalHapticFeedback provides noOpHaptics
    ) {
        MaterialTheme(
            colorScheme = LumenDarkColorScheme,
            typography = LumenTypography,
            content = content
        )
    }
}
