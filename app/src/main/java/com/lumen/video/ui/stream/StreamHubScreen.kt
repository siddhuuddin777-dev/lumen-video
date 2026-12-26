package com.lumen.video.ui.stream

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lumen.video.data.db.StreamProgressEntity
import com.lumen.video.sources.StreamCategory
import com.lumen.video.sources.StreamMediaItem
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.HindiBadge
import com.lumen.video.ui.components.SpecBadge

@Composable
fun StreamHubScreen(
    state: StreamUiState,
    continueWatching: List<StreamProgressEntity>,
    hasTmdbOrSources: Boolean,
    onSelectCategory: (StreamCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onOpenItem: (StreamMediaItem) -> Unit,
    onResumeHero: (StreamProgressEntity) -> Unit,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit,
    onLoadOpenSamples: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LumenColors.Black)
    ) {
        val hero = continueWatching.firstOrNull()

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = bottomPadding.calculateBottomPadding() + 104.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Top Continue Watching hero (Infuse / Apple TV style fading to #000000)
            if (hero != null && state.activeCategory == StreamCategory.HOME) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ContinueWatchingHero(
                        progress = hero,
                        onResume = { onResumeHero(hero) },
                        onOpenSources = onOpenSources,
                        onOpenSettings = onOpenSettings
                    )
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(LumenColors.AccentRed)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Stream", style = MaterialTheme.typography.headlineMedium)
                        }
                        Row {
                            IconButton(onClick = onOpenSources) {
                                Icon(Icons.Rounded.Extension, contentDescription = "Sources", tint = LumenColors.TextPrimary)
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = LumenColors.TextSecondary)
                            }
                        }
                    }
                }
            }

            // Category Tabs: Home | Movies | Series | Anime / K-Drama | Search
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    StreamCategory.entries.forEach { cat ->
                        item(key = cat.name) {
                            val selected = state.activeCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) LumenColors.AccentRed else LumenColors.Surface1)
                                    .border(
                                        0.5.dp,
                                        if (selected) LumenColors.AccentRed else LumenColors.BorderSubtle,
                                        CircleShape
                                    )
                                    .clickable { onSelectCategory(cat) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) LumenColors.TextPrimary else LumenColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Search input when on Search tab
            if (state.activeCategory == StreamCategory.SEARCH) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search movies, series, anime…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LumenColors.AccentRed,
                            unfocusedBorderColor = LumenColors.BorderSubtle,
                            focusedTextColor = LumenColors.TextPrimary,
                            unfocusedTextColor = LumenColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (state.isLoading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().height(200.dp)
                    ) {
                        CircularProgressIndicator(color = LumenColors.AccentRed, strokeWidth = 2.dp)
                    }
                }
            } else {
                val items = if (state.activeCategory == StreamCategory.SEARCH) state.searchResults else state.catalog
                if (items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        StreamOnboardingCard(
                            hasConfiguredSources = hasTmdbOrSources,
                            onOpenSources = onOpenSources,
                            onOpenSettings = onOpenSettings,
                            onLoadOpenSamples = onLoadOpenSamples
                        )
                    }
                } else {
                    items(items, key = { it.id }) { media ->
                        PosterCard(item = media, onClick = { onOpenItem(media) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingHero(
    progress: StreamProgressEntity,
    onResume: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val pct = if (progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LumenColors.Surface1)
    ) {
        if (!progress.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = progress.backdropUrl,
                contentDescription = progress.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Fade smoothly into #000000
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x66000000),
                            Color(0x22000000),
                            Color(0xE8000000),
                            Color(0xFF000000)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onOpenSources) {
                Icon(Icons.Rounded.Extension, contentDescription = "Sources", tint = LumenColors.TextPrimary)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = LumenColors.TextPrimary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpecBadge("CONTINUE", contentColor = LumenColors.TextPrimary, containerColor = Color(0xCC000000))
                if (progress.seasonNumber != null && progress.episodeNumber != null) {
                    SpecBadge("S${progress.seasonNumber} · E${progress.episodeNumber}", contentColor = LumenColors.AccentAmber)
                }
            }
            Text(
                text = progress.title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            // Thin progress rail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color(0x44FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(pct)
                        .height(3.dp)
                        .background(LumenColors.AccentRed)
                )
            }
            Button(
                onClick = onResume,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LumenColors.TextPrimary,
                    contentColor = LumenColors.Black
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Resume")
            }
        }
    }
}

@Composable
private fun PosterCard(
    item: StreamMediaItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(LumenColors.Surface2)
        ) {
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = LumenColors.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            ) {
                if (item.hasHindiHint) HindiBadge("HI")
            }
            item.rating?.takeIf { it > 0.0 }?.let { r ->
                SpecBadge(
                    text = "%.1f".format(r),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                )
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = LumenColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        item.year?.let {
            Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = LumenColors.TextTertiary)
        }
    }
}

@Composable
private fun StreamOnboardingCard(
    hasConfiguredSources: Boolean,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit,
    onLoadOpenSamples: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LumenColors.Surface1)
            .border(0.5.dp, LumenColors.BorderSubtle, RoundedCornerShape(18.dp))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (hasConfiguredSources) "No titles in this tab yet" else "Bring Your Own Sources",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Lumen ships zero ads, trackers, or hardcoded scrapers. Plug in a free TMDB API key for artwork & episode guides, plus direct HLS/M3U8, WebDAV / Open Directory links, or JSON add-on manifest URLs.",
            style = MaterialTheme.typography.bodyMedium,
            color = LumenColors.TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onOpenSources,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LumenColors.AccentRed,
                    contentColor = LumenColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Add Sources")
            }
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("TMDB Key", color = LumenColors.TextPrimary)
            }
        }
        OutlinedButton(
            onClick = onLoadOpenSamples,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Load Open Movies Sample (Blender)", color = LumenColors.TextSecondary)
        }
    }
}
