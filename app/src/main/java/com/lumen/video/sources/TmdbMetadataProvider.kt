package com.lumen.video.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * TMDB v3 metadata provider powered by the user's own free API key in Settings.
 * Supplies rich AMOLED backdrops, ratings, synopses, seasons, and episode lists.
 */
class TmdbMetadataProvider(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val apiKeyProvider: suspend () -> String
) : StreamSourceProvider {

    override val providerId: String = "tmdb"
    override val providerName: String = "TMDB"

    override suspend fun fetchCatalog(category: StreamCategory): List<StreamMediaItem> = withContext(Dispatchers.IO) {
        val key = apiKeyProvider()
        if (key.isBlank()) return@withContext emptyList()

        val endpoints = when (category) {
            StreamCategory.HOME -> listOf(
                "$BASE_URL/trending/all/week?api_key=$key"
            )
            StreamCategory.MOVIES -> listOf(
                "$BASE_URL/movie/popular?api_key=$key",
                "$BASE_URL/discover/movie?api_key=$key&with_original_language=hi&sort_by=popularity.desc"
            )
            StreamCategory.SERIES -> listOf(
                "$BASE_URL/tv/popular?api_key=$key"
            )
            StreamCategory.ANIME_KDRAMA -> listOf(
                "$BASE_URL/discover/tv?api_key=$key&with_genres=16&with_original_language=ja&sort_by=popularity.desc",
                "$BASE_URL/discover/tv?api_key=$key&with_original_language=ko&sort_by=popularity.desc"
            )
            StreamCategory.SEARCH -> emptyList()
        }

        endpoints.flatMap { url ->
            fetchMediaList(url, fallbackType = if (category == StreamCategory.MOVIES) StreamMediaType.MOVIE else StreamMediaType.SERIES)
        }.distinctBy { it.id }
    }

    override suspend fun search(query: String): List<StreamMediaItem> = withContext(Dispatchers.IO) {
        val key = apiKeyProvider()
        if (key.isBlank() || query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        fetchMediaList(
            "$BASE_URL/search/multi?api_key=$key&query=$encoded&include_adult=false",
            fallbackType = StreamMediaType.MOVIE
        )
    }

    override suspend fun fetchDetails(item: StreamMediaItem): StreamMediaItem = withContext(Dispatchers.IO) {
        val key = apiKeyProvider()
        val tmdbId = item.tmdbId ?: return@withContext item
        if (key.isBlank()) return@withContext item

        val kind = if (item.type == StreamMediaType.MOVIE) "movie" else "tv"
        val body = getJson("$BASE_URL/$kind/$tmdbId?api_key=$key&append_to_response=external_ids")
            ?: return@withContext item

        val obj = body.jsonObject
        val genres = obj["genres"]?.jsonArray?.mapNotNull {
            it.jsonObject["name"]?.jsonPrimitive?.content
        }.orEmpty()
        val imdbId = obj["external_ids"]?.jsonObject?.get("imdb_id")?.jsonPrimitive?.content
            ?: obj["imdb_id"]?.jsonPrimitive?.content
        val runtime = obj["runtime"]?.jsonPrimitive?.intOrNull
            ?: obj["episode_run_time"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull

        val seasons = if (item.type == StreamMediaType.SERIES) {
            obj["seasons"]?.jsonArray
                ?.mapNotNull { s ->
                    val so = s.jsonObject
                    val seasonNum = so["season_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    if (seasonNum <= 0) return@mapNotNull null
                    val name = so["name"]?.jsonPrimitive?.content ?: "Season $seasonNum"
                    val episodes = if (seasonNum == 1) {
                        fetchEpisodes(tmdbId, seasonNum, key)
                    } else {
                        emptyList()
                    }
                    StreamSeason(seasonNumber = seasonNum, name = name, episodes = episodes)
                }.orEmpty()
        } else {
            emptyList()
        }

        item.copy(
            overview = obj["overview"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: item.overview,
            genres = genres.ifEmpty { item.genres },
            runtimeMinutes = runtime ?: item.runtimeMinutes,
            imdbId = imdbId ?: item.imdbId,
            rating = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: item.rating,
            backdropUrl = obj["backdrop_path"]?.jsonPrimitive?.content?.let { "$IMG_BACKDROP$it" } ?: item.backdropUrl,
            posterUrl = obj["poster_path"]?.jsonPrimitive?.content?.let { "$IMG_POSTER$it" } ?: item.posterUrl,
            seasons = seasons
        )
    }

    suspend fun fetchEpisodes(tmdbId: Int, seasonNumber: Int, apiKey: String? = null): List<StreamEpisode> =
        withContext(Dispatchers.IO) {
            val key = apiKey ?: apiKeyProvider()
            if (key.isBlank()) return@withContext emptyList()
            val body = getJson("$BASE_URL/tv/$tmdbId/season/$seasonNumber?api_key=$key")
                ?: return@withContext emptyList()
            body.jsonObject["episodes"]?.jsonArray?.mapNotNull { ep ->
                val eo = ep.jsonObject
                val num = eo["episode_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                StreamEpisode(
                    id = "tmdb_tv_${tmdbId}_s${seasonNumber}_e$num",
                    seasonNumber = seasonNumber,
                    episodeNumber = num,
                    title = eo["name"]?.jsonPrimitive?.content ?: "Episode $num",
                    overview = eo["overview"]?.jsonPrimitive?.content.orEmpty(),
                    stillUrl = eo["still_path"]?.jsonPrimitive?.content?.let { "$IMG_STILL$it" },
                    runtimeMinutes = eo["runtime"]?.jsonPrimitive?.intOrNull
                )
            }.orEmpty()
        }

    override suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int?,
        episode: Int?
    ): List<StreamOption> = emptyList() // TMDB provides metadata only; streams come from pluggable providers.

    private fun fetchMediaList(url: String, fallbackType: StreamMediaType): List<StreamMediaItem> {
        val root = getJson(url)?.jsonObject ?: return emptyList()
        val results = root["results"]?.jsonArray ?: return emptyList()
        return parseResults(results, fallbackType)
    }

    private fun parseResults(results: JsonArray, fallbackType: StreamMediaType): List<StreamMediaItem> {
        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.content
            if (mediaTypeStr == "person") return@mapNotNull null
            val type = when (mediaTypeStr) {
                "tv" -> StreamMediaType.SERIES
                "movie" -> StreamMediaType.MOVIE
                else -> if (obj.containsKey("first_air_date")) StreamMediaType.SERIES else fallbackType
            }
            val tmdbId = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.content
                ?: obj["name"]?.jsonPrimitive?.content
                ?: return@mapNotNull null
            val dateStr = obj["release_date"]?.jsonPrimitive?.content
                ?: obj["first_air_date"]?.jsonPrimitive?.content
            val year = dateStr?.take(4)?.toIntOrNull()
            val origLang = obj["original_language"]?.jsonPrimitive?.content

            StreamMediaItem(
                id = if (type == StreamMediaType.MOVIE) "tmdb_movie_$tmdbId" else "tmdb_tv_$tmdbId",
                title = title,
                type = type,
                overview = obj["overview"]?.jsonPrimitive?.content.orEmpty(),
                posterUrl = obj["poster_path"]?.jsonPrimitive?.content?.let { "$IMG_POSTER$it" },
                backdropUrl = obj["backdrop_path"]?.jsonPrimitive?.content?.let { "$IMG_BACKDROP$it" },
                year = year,
                rating = obj["vote_average"]?.jsonPrimitive?.doubleOrNull,
                languageHint = origLang,
                hasHindiHint = origLang == "hi",
                sourceId = "tmdb",
                tmdbId = tmdbId
            )
        }
    }

    private fun getJson(url: String) = runCatching {
        val req = Request.Builder().url(url).build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body.string()
            json.parseToJsonElement(body)
        }
    }.getOrNull()

    companion object {
        private const val BASE_URL = "https://api.themoviedb.org/3"
        private const val IMG_POSTER = "https://image.tmdb.org/t/p/w500"
        private const val IMG_BACKDROP = "https://image.tmdb.org/t/p/w1280"
        private const val IMG_STILL = "https://image.tmdb.org/t/p/w500"
    }
}
