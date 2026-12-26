package com.lumen.video.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.video.theme.LocalPowerSaveMode
import com.lumen.video.theme.LumenColors
import com.lumen.video.theme.MotionTokens

enum class AppMode {
    PLAYER,
    STREAM
}

/**
 * Floating Liquid Glass dual-personality toggle pill (Player ↔ Stream).
 * Uses 120Hz spring physics in normal mode and drops to pure flat AMOLED in Power Save Mode.
 */
@Composable
fun LiquidGlassModePill(
    activeMode: AppMode,
    onModeSelected: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val powerSave = LocalPowerSaveMode.current
    val pillWidth = 196.dp
    val innerPadding = 4.dp
    val segmentWidth = (pillWidth - innerPadding * 2) / 2

    val thumbOffset by animateDpAsState(
        targetValue = if (activeMode == AppMode.PLAYER) 0.dp else segmentWidth,
        animationSpec = MotionTokens.dpSpring(powerSave),
        label = "mode_pill_offset"
    )

    val thumbColor by animateColorAsState(
        targetValue = if (activeMode == AppMode.PLAYER) LumenColors.GlassThumb else LumenColors.GlassThumbStream,
        animationSpec = MotionTokens.pillSpring(powerSave),
        label = "mode_pill_color"
    )

    val bgBrush = if (powerSave) {
        Brush.horizontalGradient(listOf(LumenColors.GlassFillPowerSave, LumenColors.GlassFillPowerSave))
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xCC1E1E24),
                Color(0xBB0E0E12)
            )
        )
    }

    val borderBrush = if (powerSave) {
        Brush.horizontalGradient(listOf(LumenColors.BorderSubtle, LumenColors.BorderSubtle))
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0x4DFFFFFF),
                Color(0x18FFFFFF),
                Color(0x33FFFFFF)
            )
        )
    }

    Box(
        modifier = modifier
            .width(pillWidth)
            .height(48.dp)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(width = 0.85.dp, brush = borderBrush, shape = CircleShape)
            .padding(innerPadding)
    ) {
        // Sliding spring thumb
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbColor, CircleShape)
        )

        Row(modifier = Modifier.fillMaxHeight()) {
            ModeSegment(
                label = "Player",
                selected = activeMode == AppMode.PLAYER,
                icon = { tint ->
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                },
                selectedContentColor = LumenColors.Black,
                onClick = { onModeSelected(AppMode.PLAYER) },
                modifier = Modifier.width(segmentWidth).fillMaxHeight()
            )
            ModeSegment(
                label = "Stream",
                selected = activeMode == AppMode.STREAM,
                icon = { tint ->
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(15.dp)
                    )
                },
                selectedContentColor = LumenColors.TextPrimary,
                onClick = { onModeSelected(AppMode.STREAM) },
                modifier = Modifier.width(segmentWidth).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    icon: @Composable (Color) -> Unit,
    selectedContentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) selectedContentColor else LumenColors.TextSecondary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon(contentColor)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}
