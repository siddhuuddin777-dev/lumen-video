package com.lumen.video.data.repository

import com.lumen.video.data.db.LocalPlaybackStateEntity
import com.lumen.video.data.db.PlayerDao
import com.lumen.video.data.db.StreamDao
import com.lumen.video.data.db.StreamProgressEntity
import com.lumen.video.data.db.WatchedEpisodeEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackRepository @Inject constructor(
    private val playerDao: PlayerDao,
    private val streamDao: StreamDao
) {
    fun observeLocalStates(): Flow<List<LocalPlaybackStateEntity>> =
        playerDao.observeAllPlaybackStates()

    fun observeRecentLocal(): Flow<List<LocalPlaybackStateEntity>> =
        playerDao.observeRecentPlayback(limit = 16)

    suspend fun getLocalState(contentKey: String): LocalPlaybackStateEntity? =
        playerDao.getPlaybackState(contentKey)

    suspend fun saveLocalProgress(
        contentKey: String,
        uri: String,
        title: String,
        positionMs: Long,
        durationMs: Long,
        isAudioOnly: Boolean,
        audioLanguage: String? = null,
        subtitleLanguage: String? = null,
        externalSubtitleUri: String? = null,
        subtitleDelayMs: Long = 0L,
        playbackSpeed: Float = 1.0f,
        preferredDecoder: String = "AUTO"
    ) {
        val completed = durationMs > 0 && positionMs >= (durationMs * 0.94f).toLong()
        playerDao.upsertPlaybackState(
            LocalPlaybackStateEntity(
                contentKey = contentKey,
                uri = uri,
                title = title,
                positionMs = if (completed) 0L else positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                lastPlayedEpochMs = System.currentTimeMillis(),
                completed = completed,
                audioTrackLanguage = audioLanguage,
                subtitleTrackLanguage = subtitleLanguage,
                externalSubtitleUri = externalSubtitleUri,
                subtitleDelayMs = subtitleDelayMs,
                playbackSpeed = playbackSpeed,
                preferredDecoder = preferredDecoder,
                isAudioOnly = isAudioOnly
            )
        )
    }

    fun observeStreamContinueWatching(): Flow<List<StreamProgressEntity>> =
        streamDao.observeContinueWatching(limit = 12)

    suspend fun getStreamProgress(mediaKey: String): StreamProgressEntity? =
        streamDao.getProgress(mediaKey)

    suspend fun saveStreamProgress(
        mediaKey: String,
        parentId: String,
        title: String,
        mediaType: String,
        backdropUrl: String?,
        posterUrl: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        episodeTitle: String?,
        positionMs: Long,
        durationMs: Long,
        streamUrl: String?,
        audioLanguage: String?
    ) {
        val watched = durationMs > 0 && positionMs >= (durationMs * 0.90f).toLong()
        val now = System.currentTimeMillis()
        streamDao.upsertProgress(
            StreamProgressEntity(
                mediaKey = mediaKey,
                parentId = parentId,
                title = title,
                mediaType = mediaType,
                backdropUrl = backdropUrl,
                posterUrl = posterUrl,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                positionMs = if (watched) 0L else positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                watched = watched,
                lastPlayedEpochMs = now,
                lastStreamUrl = streamUrl,
                lastAudioLanguage = audioLanguage
            )
        )
        if (watched && seasonNumber != null && episodeNumber != null) {
            streamDao.markEpisodeWatched(
                WatchedEpisodeEntity(
                    episodeKey = "$parentId:s$seasonNumber:e$episodeNumber",
                    parentId = parentId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    watchedAtEpochMs = now
                )
            )
        }
    }
}
