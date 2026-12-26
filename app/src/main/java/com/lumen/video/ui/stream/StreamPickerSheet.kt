package com.lumen.video.ui.stream

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumen.video.downloads.FormatClassifier
import com.lumen.video.sources.StreamOption
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.HdrBadge
import com.lumen.video.ui.components.HindiBadge
import com.lumen.video.ui.components.SpecBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamPickerSheet(
    intent: PickerIntent,
    isLoading: Boolean,
    streams: List<StreamOption>,
    isMobileDataFiltered: Boolean,
    onSelect: (StreamOption) -> Unit,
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
                .heightIn(max = 540.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (intent == PickerIntent.PLAY) "Choose Stream & Quality" else "Choose Download Quality",
                style = MaterialTheme.typography.titleLarge
            )
            if (isMobileDataFiltered) {
                Text(
                    text = "Smart filter active: hiding 4K streams on mobile data.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenColors.AccentAmber
                )
            }

            if (isLoading) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LumenColors.AccentRed, strokeWidth = 2.dp)
                }
            } else if (streams.isEmpty()) {
                Text(
                    text = "No matching streams from your enabled sources. Add a direct HLS/M3U8, WebDAV, or JSON add-on manifest in Sources.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumenColors.TextSecondary,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(streams, key = { it.id }) { option ->
                        StreamOptionRow(
                            option = option,
                            intent = intent,
                            onClick = { onSelect(option) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamOptionRow(
    option: StreamOption,
    intent: PickerIntent,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LumenColors.Surface2)
            .border(
                width = 0.5.dp,
                color = if (option.isHindiDubbed) LumenColors.AccentRed.copy(alpha = 0.45f) else LumenColors.BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                SpecBadge(option.qualityLabel)
                option.codecLabel?.let { SpecBadge(it) }
                option.hdrLabel?.let { HdrBadge(it) }
                option.containerLabel?.let { SpecBadge(it) }
                if (option.isHindiDubbed) HindiBadge("HINDI")
                else option.audioLanguage?.let { SpecBadge(it.uppercase()) }
            }
            Text(
                text = option.title,
                style = MaterialTheme.typography.titleSmall,
                color = LumenColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${option.providerName} · ${FormatClassifier.formatBytes(option.estimatedSizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = LumenColors.TextSecondary
            )
        }
        Icon(
            imageVector = if (intent == PickerIntent.PLAY) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
            contentDescription = null,
            tint = if (intent == PickerIntent.PLAY) LumenColors.TextPrimary else LumenColors.AccentRed,
            modifier = Modifier.size(22.dp)
        )
    }
}
