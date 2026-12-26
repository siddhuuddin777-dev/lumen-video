package com.lumen.video.data.repository

import com.lumen.video.data.db.StreamDao
import com.lumen.video.data.db.StreamSourceEntity
import com.lumen.video.data.db.WatchedEpisodeEntity
import com.lumen.video.sources.SourceType
import com.lumen.video.sources.StreamCategory
import com.lumen.video.sources.StreamEpisode
import com.lumen.video.sources.StreamMediaItem
import com.lumen.video.sources.StreamOption
import com.lumen.video.sources.StreamSourceEngine
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StreamRepository @Inject constructor(
    private val streamDao: StreamDao,
    private val sourceEngine: StreamSourceEngine
) {
    fun observeSources(): Flow<List<StreamSourceEntity>> = streamDao.observeSources()

    fun observeWatchedEpisodes(parentId: String): Flow<List<WatchedEpisodeEntity>> =
        streamDao.observeWatchedEpisodes(parentId)

    suspend fun addSource(
        name: String,
        type: SourceType,
        baseUrl: String,
        username: String? = null,
        password: String? = null
    ) {
        streamDao.upsertSource(
            StreamSourceEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { type.label },
                type = type.name,
                baseUrl = baseUrl.trim(),
                username = username?.takeIf { it.isNotBlank() },
                password = password?.takeIf { it.isNotBlank() },
                enabled = true,
                addedEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleSource(id: String, enabled: Boolean) = streamDao.setSourceEnabled(id, enabled)

    suspend fun deleteSource(id: String) = streamDao.deleteSource(id)

    suspend fun toggleEpisodeWatched(parentId: String, seasonNumber: Int, episodeNumber: Int, watched: Boolean) {
        val key = "$parentId:s$seasonNumber:e$episodeNumber"
        if (watched) {
            streamDao.markEpisodeWatched(
                WatchedEpisodeEntity(
                    episodeKey = key,
                    parentId = parentId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    watchedAtEpochMs = System.currentTimeMillis()
                )
            )
        } else {
            streamDao.unmarkEpisodeWatched(key)
        }
    }

    suspend fun fetchCategory(category: StreamCategory): List<StreamMediaItem> =
        sourceEngine.loadCategory(category)

    suspend fun search(query: String): List<StreamMediaItem> = sourceEngine.search(query)

    suspend fun fetchDetails(item: StreamMediaItem): StreamMediaItem = sourceEngine.loadDetails(item)

    suspend fun fetchTmdbEpisodes(tmdbId: Int, seasonNumber: Int): List<StreamEpisode> =
        sourceEngine.loadTmdbEpisodes(tmdbId, seasonNumber)

    suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int? = null,
        episode: Int? = null
    ): List<StreamOption> = sourceEngine.resolveStreams(item, season, episode)

    fun isOnMobileData(): Boolean = sourceEngine.isOnMobileData()

    fun openMovieSamples(): List<StreamMediaItem> = sourceEngine.openMovieSamples()
}
