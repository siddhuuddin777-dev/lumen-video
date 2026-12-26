package com.lumen.video.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_playback_state")
data class LocalPlaybackStateEntity(
    @PrimaryKey val contentKey: String,
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedEpochMs: Long,
    val completed: Boolean = false,
    val audioTrackLanguage: String? = null,
    val subtitleTrackLanguage: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val preferredDecoder: String = "AUTO",
    val isAudioOnly: Boolean = false
)

@Entity(tableName = "local_media_cache")
data class LocalMediaCacheEntity(
    @PrimaryKey val contentKey: String,
    val width: Int,
    val height: Int,
    val isHdr: Boolean,
    val videoCodec: String?,
    val audioCodec: String?,
    val lastModifiedSec: Long
)

@Entity(tableName = "download_tasks")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val title: String,
    val thumbnailUrl: String?,
    val formatId: String,
    val formatLabel: String,
    val containerExt: String,
    val isAudioOnly: Boolean,
    val targetSubFolder: String,
    val status: String, // QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED
    val progressPercent: Float,
    val etaSeconds: Long,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val outputUri: String?,
    val outputPath: String?,
    val errorMessage: String?,
    val workRequestId: String?,
    val createdEpochMs: Long,
    val updatedEpochMs: Long
)
