package com.lumen.video.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerDao {
    @Query("SELECT * FROM local_playback_state WHERE contentKey = :key LIMIT 1")
    suspend fun getPlaybackState(key: String): LocalPlaybackStateEntity?

    @Query("SELECT * FROM local_playback_state ORDER BY lastPlayedEpochMs DESC LIMIT :limit")
    fun observeRecentPlayback(limit: Int = 16): Flow<List<LocalPlaybackStateEntity>>

    @Query("SELECT * FROM local_playback_state")
    fun observeAllPlaybackStates(): Flow<List<LocalPlaybackStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaybackState(state: LocalPlaybackStateEntity)

    @Query("DELETE FROM local_playback_state WHERE contentKey = :key")
    suspend fun deletePlaybackState(key: String)

    @Query("SELECT * FROM local_media_cache WHERE contentKey = :key LIMIT 1")
    suspend fun getMediaCache(key: String): LocalMediaCacheEntity?

    @Query("SELECT * FROM local_media_cache")
    fun observeAllMediaCache(): Flow<List<LocalMediaCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaCache(cache: LocalMediaCacheEntity)

    @Query("SELECT * FROM download_tasks ORDER BY createdEpochMs DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getDownloadById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("UPDATE download_tasks SET status = :status, updatedEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateDownloadStatus(id: String, status: String, updatedAt: Long)

    @Query(
        "UPDATE download_tasks SET status = :status, progressPercent = :progress, " +
            "etaSeconds = :eta, downloadedBytes = :downloaded, totalBytes = CASE WHEN :total > 0 THEN :total ELSE totalBytes END, " +
            "updatedEpochMs = :updatedAt WHERE id = :id"
    )
    suspend fun updateDownloadProgress(
        id: String,
        status: String,
        progress: Float,
        eta: Long,
        downloaded: Long,
        total: Long,
        updatedAt: Long
    )

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteDownload(id: String)
}
