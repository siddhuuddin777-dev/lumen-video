package com.lumen.video.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.lumen.video.data.repository.LocalMediaItem
import com.lumen.video.data.repository.MediaFolder
import com.lumen.video.downloads.FormatClassifier
import com.lumen.video.engine.GestureMath
import com.lumen.video.theme.LocalPowerSaveMode
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.HdrBadge
import com.lumen.video.ui.components.SpecBadge

@Composable
fun PlayerLibraryScreen(
    state: PlayerLibraryUiState,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenFolder: (MediaFolder) -> Unit,
    onCloseFolder: () -> Unit,
    onPlayItem: (LocalMediaItem) -> Unit,
    onOpenDownloader: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val powerSave = LocalPowerSaveMode.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LumenColors.Black)
            .statusBarsPadding()
    ) {
        // Clean header (zero clutter, pure AMOLED)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.selectedFolder != null) {
                    IconButton(onClick = onCloseFolder, modifier = Modifier.size(34.dp).padding(end = 4.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = LumenColors.TextPrimary
                        )
                    }
                    Text(
                        text = state.selectedFolder.name,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(LumenColors.AccentRed)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Lumen",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LumenColors.TextPrimary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onOpenDownloader) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Universal Downloader",
                        tint = LumenColors.TextPrimary
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Library",
                        tint = LumenColors.TextSecondary
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = LumenColors.TextSecondary
                    )
                }
            }
        }

        if (!state.hasPermission) {
            PermissionPromptCard(onRequestPermission = onRequestPermission)
            return
        }

        if (state.selectedFolder == null) {
            // Minimal segmented tabs: Folders | All Videos | Audio
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                LibraryTab.entries.forEach { tab ->
                    val selected = state.activeTab == tab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) LumenColors.TextPrimary else LumenColors.Surface1)
                            .border(
                                0.5.dp,
                                if (selected) LumenColors.TextPrimary else LumenColors.BorderSubtle,
                                CircleShape
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) LumenColors.Black else LumenColors.TextSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LumenColors.TextPrimary, strokeWidth = 2.dp)
            }
            return
        }

        val currentFolder = state.selectedFolder
        if (currentFolder != null) {
            VideoListContent(
                videos = currentFolder.items,
                onPlayItem = onPlayItem,
                bottomPadding = bottomPadding
            )
        } else {
            AnimatedContent(
                targetState = state.activeTab,
                transitionSpec = {
                    if (powerSave) fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                    else fadeIn() togetherWith fadeOut()
                },
                label = "player_tab_switch"
            ) { tab ->
                when (tab) {
                    LibraryTab.FOLDERS -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                top = 4.dp,
                                bottom = bottomPadding.calculateBottomPadding() + 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (state.continueWatching.isNotEmpty()) {
                                item(key = "continue_header") {
                                    Text(
                                        text = "Continue Watching",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = LumenColors.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                    )
                                }
                                item(key = "continue_strip") {
                                    ContinueWatchingStrip(
                                        items = state.continueWatching,
                                        onPlayItem = onPlayItem
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                            }

                            item(key = "folders_header") {
                                Text(
                                    text = "Folders",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LumenColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                )
                            }

                            if (state.folders.isEmpty()) {
                                item {
                                    EmptyLibraryNotice(
                                        icon = Icons.Rounded.FolderOpen,
                                        title = "No local videos found",
                                        subtitle = "Add videos to device storage or use the built-in Downloader."
                                    )
                                }
                            } else {
                                items(state.folders, key = { it.name }) { folder ->
                                    FolderRow(
                                        folder = folder,
                                        onClick = { onOpenFolder(folder) },
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                        }
                    }

                    LibraryTab.ALL_VIDEOS -> {
                        VideoListContent(
                            videos = state.allVideos,
                            onPlayItem = onPlayItem,
                            bottomPadding = bottomPadding
                        )
                    }

                    LibraryTab.AUDIO -> {
                        AudioListContent(
                            items = state.audioItems,
                            onPlayItem = onPlayItem,
                            bottomPadding = bottomPadding
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingStrip(
    items: List<LocalMediaItem>,
    onPlayItem: (LocalMediaItem) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.contentKey }) { item ->
            Column(
                modifier = Modifier
                    .width(210.dp)
                    .clickable { onPlayItem(item) }
            ) {
                VideoThumbnail(
                    item = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LumenColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${GestureMath.formatDurationMs(item.lastPositionMs)} left · ${GestureMath.formatDurationMs((item.durationMs - item.lastPositionMs).coerceAtLeast(0L))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LumenColors.TextTertiary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FolderRow(
    folder: MediaFolder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (folder.isOfflineDownloads) LumenColors.Surface1 else LumenColors.Void)
            .border(
                width = 0.5.dp,
                color = if (folder.isOfflineDownloads) LumenColors.BorderGlass else LumenColors.BorderSubtle,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LumenColors.Surface2)
        ) {
            Icon(
                imageVector = if (folder.isOfflineDownloads) Icons.Rounded.Download else Icons.Rounded.Folder,
                contentDescription = null,
                tint = if (folder.isOfflineDownloads) LumenColors.AccentRed else LumenColors.TextPrimary,
                modifier = Modifier.size(26.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                color = LumenColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${folder.count} ${if (folder.count == 1) "video" else "videos"} · ${GestureMath.formatDurationMs(folder.totalDurationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = LumenColors.TextSecondary
            )
        }
    }
}

@Composable
private fun VideoListContent(
    videos: List<LocalMediaItem>,
    onPlayItem: (LocalMediaItem) -> Unit,
    bottomPadding: PaddingValues
) {
    if (videos.isEmpty()) {
        EmptyLibraryNotice(
            icon = Icons.Rounded.VideoLibrary,
            title = "No videos here",
            subtitle = "Download any URL or copy video files into your phone storage."
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
            horizontal = 20.dp,
            vertical = 4.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(videos, key = { it.contentKey }) { video ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlayItem(video) }
            ) {
                VideoThumbnail(
                    item = video,
                    modifier = Modifier
                        .width(136.dp)
                        .aspectRatio(16f / 9f)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = LumenColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        video.qualityTag?.let { SpecBadge(text = it) }
                        if (video.isHdr) HdrBadge()
                        Text(
                            text = FormatClassifier.formatBytes(video.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = LumenColors.TextTertiary
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(bottomPadding.calculateBottomPadding() + 96.dp)) }
    }
}

@Composable
private fun AudioListContent(
    items: List<LocalMediaItem>,
    onPlayItem: (LocalMediaItem) -> Unit,
    bottomPadding: PaddingValues
) {
    if (items.isEmpty()) {
        EmptyLibraryNotice(
            icon = Icons.Rounded.Headphones,
            title = "No offline audio yet",
            subtitle = "Use the Universal Downloader's Audio tab (M4A / Opus / MP3) for background screen-off listening."
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(items, key = { it.contentKey }) { audio ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(LumenColors.Surface1)
                    .clickable { onPlayItem(audio) }
                    .padding(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LumenColors.Surface3)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = if (audio.isOfflineDownload) LumenColors.AccentTeal else LumenColors.TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = LumenColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${GestureMath.formatDurationMs(audio.durationMs)} · ${FormatClassifier.formatBytes(audio.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenColors.TextTertiary
                    )
                }
                if (audio.isOfflineDownload) {
                    SpecBadge(
                        text = "OFFLINE",
                        contentColor = LumenColors.AccentTeal
                    )
                }
            }
        }
        item { Spacer(Modifier.height(bottomPadding.calculateBottomPadding() + 96.dp)) }
    }
}

@Composable
private fun VideoThumbnail(
    item: LocalMediaItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LumenColors.Surface2)
    ) {
        if (!item.isAudio) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.uri)
                    .videoFrameMillis(2_000L)
                    .size(480, 270) // Downsample off main thread for zero scroll jank at 120Hz
                    .crossfade(false)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = LumenColors.AccentTeal,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        // Subtle bottom scrim for crisp duration badge contrast
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB000000)))
                )
        )

        // Minimal resolution / HDR tag top-left only where relevant
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
        ) {
            item.qualityTag?.let { SpecBadge(text = it) }
            if (item.isHdr) HdrBadge()
        }

        // Duration badge bottom-right
        if (item.durationMs > 0L) {
            Text(
                text = GestureMath.formatDurationMs(item.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = LumenColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        // Resume progress bar along bottom edge
        if (item.progressFraction > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color(0x66FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(item.progressFraction)
                        .height(3.dp)
                        .background(LumenColors.AccentRed)
                )
            }
        }
    }
}

@Composable
private fun PermissionPromptCard(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = LumenColors.TextPrimary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("Allow Local Media Access", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Lumen runs 100% offline in Player mode to browse your device videos, folders, and downloaded audio.",
            style = MaterialTheme.typography.bodyMedium,
            color = LumenColors.TextSecondary
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LumenColors.TextPrimary,
                contentColor = LumenColors.Black
            )
        ) {
            Text("Grant Permission")
        }
    }
}

@Composable
private fun EmptyLibraryNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LumenColors.TextTertiary, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = LumenColors.TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LumenColors.TextSecondary)
    }
}
