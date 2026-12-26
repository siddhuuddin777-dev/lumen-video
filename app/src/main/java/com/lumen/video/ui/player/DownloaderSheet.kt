package com.lumen.video.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumen.video.data.db.DownloadEntity
import com.lumen.video.downloads.DownloadStatus
import com.lumen.video.downloads.FormatClassifier
import com.lumen.video.downloads.MediaFormatOption
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.SpecBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloaderSheet(
    uiState: DownloaderUiState,
    downloads: List<DownloadEntity>,
    onUrlChange: (String) -> Unit,
    onFetch: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onDownloadFormat: (MediaFormatOption) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Universal Downloader", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Paste any web/social URL or share directly from your browser. Powered by yt-dlp + FFmpeg.",
                style = MaterialTheme.typography.bodySmall,
                color = LumenColors.TextSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = uiState.urlInput,
                    onValueChange = onUrlChange,
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LumenColors.TextPrimary,
                        unfocusedBorderColor = LumenColors.BorderSubtle,
                        focusedTextColor = LumenColors.TextPrimary,
                        unfocusedTextColor = LumenColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onFetch,
                    enabled = !uiState.isFetching,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LumenColors.TextPrimary,
                        contentColor = LumenColors.Black
                    ),
                    modifier = Modifier.height(52.dp)
                ) {
                    if (uiState.isFetching) {
                        CircularProgressIndicator(
                            color = LumenColors.Black,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Fetch")
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = LumenColors.AccentRed)
            }
            uiState.statusMessage?.let { ok ->
                Text(ok, style = MaterialTheme.typography.bodySmall, color = LumenColors.AccentGreen)
            }

            // Pre-download format picker (Video vs Audio tabs)
            uiState.extracted?.let { info ->
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Video (${info.videoFormats.size})", "Audio (${info.audioFormats.size})").forEachIndexed { idx, label ->
                        val selected = uiState.selectedTab == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) LumenColors.TextPrimary else LumenColors.Surface2)
                                .clickable { onSelectTab(idx) }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) LumenColors.Black else LumenColors.TextSecondary
                            )
                        }
                    }
                }

                val formats = if (uiState.selectedTab == 0) info.videoFormats else info.audioFormats
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(formats, key = { it.id }) { fmt ->
                        FormatRow(fmt = fmt, onClick = { onDownloadFormat(fmt) })
                    }
                }
            }

            if (downloads.isNotEmpty()) {
                HorizontalDivider(color = LumenColors.BorderSubtle)
                Text("Download Queue", style = MaterialTheme.typography.titleSmall, color = LumenColors.TextSecondary)
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        DownloadQueueRow(
                            item = item,
                            onPause = { onPause(item.id) },
                            onResume = { onResume(item.id) },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatRow(fmt: MediaFormatOption, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LumenColors.Surface2)
            .border(0.5.dp, LumenColors.BorderSubtle, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = if (fmt.isAudioOnly) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                contentDescription = null,
                tint = if (fmt.isAudioOnly) LumenColors.AccentTeal else LumenColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (fmt.isAudioOnly) fmt.containerLabel else fmt.resolutionLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = LumenColors.TextPrimary
                    )
                    if (!fmt.isAudioOnly && fmt.fps > 30) {
                        SpecBadge("${fmt.fps}fps")
                    }
                    SpecBadge(fmt.codecLabel)
                    if (!fmt.isAudioOnly) SpecBadge(fmt.containerLabel)
                    if (fmt.isAudioOnly && fmt.audioBitrateKbps > 0) {
                        SpecBadge("${fmt.audioBitrateKbps} kbps")
                    }
                }
                Text(
                    text = FormatClassifier.formatBytes(fmt.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenColors.TextSecondary
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = "Download",
            tint = LumenColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun DownloadQueueRow(
    item: DownloadEntity,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.QUEUED)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LumenColors.Void)
            .border(0.5.dp, LumenColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LumenColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.formatLabel} · ${status.name}${if (status == DownloadStatus.RUNNING) " ${item.progressPercent.toInt()}%" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (status) {
                        DownloadStatus.COMPLETED -> LumenColors.AccentGreen
                        DownloadStatus.FAILED -> LumenColors.AccentRed
                        else -> LumenColors.TextSecondary
                    }
                )
            }
            if (status == DownloadStatus.RUNNING || status == DownloadStatus.QUEUED) {
                IconButton(onClick = onPause, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = LumenColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
            } else if (status == DownloadStatus.PAUSED || status == DownloadStatus.FAILED) {
                IconButton(onClick = onResume, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = LumenColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = LumenColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (status == DownloadStatus.RUNNING || status == DownloadStatus.PAUSED) {
            LinearProgressIndicator(
                progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                color = if (item.isAudioOnly) LumenColors.AccentTeal else LumenColors.AccentRed,
                trackColor = LumenColors.Surface3,
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
            )
        }
    }
}
