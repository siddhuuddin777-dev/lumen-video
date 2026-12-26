package com.lumen.video.ui.stream

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lumen.video.sources.StreamEpisode
import com.lumen.video.sources.StreamMediaItem
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.HindiBadge
import com.lumen.video.ui.components.SpecBadge

@Composable
fun StreamDetailScreen(
    item: StreamMediaItem,
    selectedSeasonNumber: Int,
    watchedKeys: Set<String>,
    isLoadingDetails: Boolean,
    onBack: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onPlay: (StreamEpisode?) -> Unit,
    onDownload: (StreamEpisode?) -> Unit,
    onToggleWatched: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val activeSeason = item.seasons.firstOrNull { it.seasonNumber == selectedSeasonNumber }
        ?: item.seasons.firstOrNull()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LumenColors.Black)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 120.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Full-width backdrop fading cleanly into pure #000000
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    val heroImg = item.backdropUrl ?: item.posterUrl
                    if (!heroImg.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImg,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(LumenColors.Surface1))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x55000000),
                                        Color(0x22000000),
                                        Color(0xCC000000),
                                        Color(0xFF000000)
                                    )
                                )
                            )
                    )

                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = LumenColors.TextPrimary)
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.year?.let { SpecBadge(it.toString()) }
                            item.rating?.takeIf { it > 0.0 }?.let { SpecBadge("★ %.1f".format(it), contentColor = LumenColors.AccentAmber) }
                            item.runtimeMinutes?.takeIf { it > 0 }?.let { SpecBadge("${it}m") }
                            if (item.hasHindiHint) HindiBadge("HINDI")
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.displaySmall,
                            color = LumenColors.TextPrimary
                        )
                    }
                }
            }

            // Primary Play & Download buttons + synopsis
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (item.genres.isNotEmpty()) {
                        Text(
                            text = item.genres.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = LumenColors.TextSecondary
                        )
                    }

                    val defaultEpisode = activeSeason?.episodes?.firstOrNull()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onPlay(defaultEpisode) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LumenColors.TextPrimary,
                                contentColor = LumenColors.Black
                            ),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (defaultEpisode != null) "Play S${defaultEpisode.seasonNumber}E${defaultEpisode.episodeNumber}" else "Play")
                        }
                        OutlinedButton(
                            onClick = { onDownload(defaultEpisode) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = LumenColors.TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Download", color = LumenColors.TextPrimary)
                        }
                    }

                    if (item.overview.isNotBlank()) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LumenColors.TextSecondary
                        )
                    }
                }
            }

            // Season selector + episode picker with watched checkmarks
            if (item.seasons.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(18.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(item.seasons, key = { it.seasonNumber }) { season ->
                            val selected = season.seasonNumber == (activeSeason?.seasonNumber ?: 1)
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) LumenColors.AccentRed else LumenColors.Surface1)
                                    .clickable { onSelectSeason(season.seasonNumber) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = season.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) LumenColors.TextPrimary else LumenColors.TextSecondary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                if (isLoadingDetails) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = LumenColors.AccentRed, strokeWidth = 2.dp)
                        }
                    }
                } else {
                    items(activeSeason?.episodes.orEmpty(), key = { it.id }) { ep ->
                        val watched = "${item.id}:s${ep.seasonNumber}:e${ep.episodeNumber}" in watchedKeys
                        EpisodeRow(
                            episode = ep,
                            watched = watched,
                            onPlay = { onPlay(ep) },
                            onDownload = { onDownload(ep) },
                            onToggleWatched = { onToggleWatched(ep.seasonNumber, ep.episodeNumber) },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: StreamEpisode,
    watched: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onToggleWatched: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LumenColors.Surface1)
            .border(0.5.dp, LumenColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onPlay)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(108.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(LumenColors.Surface2)
        ) {
            if (!episode.stillUrl.isNullOrBlank()) {
                AsyncImage(
                    model = episode.stillUrl,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            SpecBadge(
                text = "E${episode.episodeNumber}",
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (watched) LumenColors.TextSecondary else LumenColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = LumenColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Download, contentDescription = "Download Episode", tint = LumenColors.TextSecondary, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onToggleWatched, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (watched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (watched) "Watched" else "Mark Watched",
                tint = if (watched) LumenColors.AccentGreen else LumenColors.TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
