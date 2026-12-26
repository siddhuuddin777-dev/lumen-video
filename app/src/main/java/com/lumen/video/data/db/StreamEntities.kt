package com.lumen.video.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stream_progress")
data class StreamProgressEntity(
    @PrimaryKey val mediaKey: String, // movie:<id> or tv:<id>:s<S>:e<E>
    val parentId: String,
    val title: String,
    val mediaType: String, // MOVIE, SERIES
    val backdropUrl: String?,
    val posterUrl: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val positionMs: Long,
    val durationMs: Long,
    val watched: Boolean,
    val lastPlayedEpochMs: Long,
    val lastStreamUrl: String?,
    val lastAudioLanguage: String?
)

@Entity(tableName = "stream_sources")
data class StreamSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // DIRECT_M3U8, WEBDAV, MANIFEST_ADDON, OPEN_MOVIES_DEMO
    val baseUrl: String,
    val username: String? = null,
    val password: String? = null,
    val enabled: Boolean = true,
    val addedEpochMs: Long
)

@Entity(tableName = "stream_watched_episodes")
data class WatchedEpisodeEntity(
    @PrimaryKey val episodeKey: String, // <parentId>:s<S>:e<E>
    val parentId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val watchedAtEpochMs: Long
)

@Entity(tableName = "stream_cached_media")
data class CachedStreamMediaEntity(
    @PrimaryKey val id: String,
    val category: String,
    val jsonPayload: String,
    val updatedEpochMs: Long
)
