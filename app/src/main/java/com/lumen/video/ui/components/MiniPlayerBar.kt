package com.lumen.video.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumen.video.engine.GestureMath
import com.lumen.video.engine.PlaybackUiState
import com.lumen.video.theme.LumenColors

/**
 * Compact floating playback bar keeping active video/audio alive when toggling
 * between Player and Stream modes or playing downloaded audio in background.
 */
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val req = playbackState.request ?: return
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xEE141418))
            .clickable(onClick = onExpand)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(LumenColors.Surface3)
            ) {
                Icon(
                    imageVector = if (req.isAudioOnly) Icons.Rounded.Headphones else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (req.isAudioOnly) LumenColors.AccentTeal else LumenColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = req.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LumenColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${GestureMath.formatDurationMs(playbackState.positionMs)} / ${GestureMath.formatDurationMs(playbackState.durationMs)} · ${playbackState.decoderMode.badge}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenColors.TextSecondary,
                    maxLines = 1
                )
            }
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                    tint = LumenColors.TextPrimary
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = LumenColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        // Thin AMOLED progress rail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(LumenColors.Surface3)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(if (req.isAudioOnly) LumenColors.AccentTeal else LumenColors.AccentRed)
            )
        }
    }
}
