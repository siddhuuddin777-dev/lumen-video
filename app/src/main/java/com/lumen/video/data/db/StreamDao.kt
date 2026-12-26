package com.lumen.video.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamDao {
    @Query("SELECT * FROM stream_progress ORDER BY lastPlayedEpochMs DESC LIMIT :limit")
    fun observeContinueWatching(limit: Int = 12): Flow<List<StreamProgressEntity>>

    @Query("SELECT * FROM stream_progress WHERE mediaKey = :key LIMIT 1")
    suspend fun getProgress(key: String): StreamProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: StreamProgressEntity)

    @Query("SELECT * FROM stream_watched_episodes WHERE parentId = :parentId")
    fun observeWatchedEpisodes(parentId: String): Flow<List<WatchedEpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markEpisodeWatched(entity: WatchedEpisodeEntity)

    @Query("DELETE FROM stream_watched_episodes WHERE episodeKey = :key")
    suspend fun unmarkEpisodeWatched(key: String)

    @Query("SELECT * FROM stream_sources ORDER BY addedEpochMs ASC")
    fun observeSources(): Flow<List<StreamSourceEntity>>

    @Query("SELECT * FROM stream_sources WHERE enabled = 1 ORDER BY addedEpochMs ASC")
    suspend fun getEnabledSources(): List<StreamSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: StreamSourceEntity)

    @Query("UPDATE stream_sources SET enabled = :enabled WHERE id = :id")
    suspend fun setSourceEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM stream_sources WHERE id = :id")
    suspend fun deleteSource(id: String)

    @Query("SELECT * FROM stream_cached_media WHERE category = :category")
    suspend fun getCachedCategory(category: String): List<CachedStreamMediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedMedia(items: List<CachedStreamMediaEntity>)

    @Query("DELETE FROM stream_cached_media")
    suspend fun clearStreamCache()
}
