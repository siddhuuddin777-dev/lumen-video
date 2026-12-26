package com.lumen.video.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Supports user-added JSON / Stremio-style add-on manifest URLs
 * (e.g., https://your-self-hosted-addon/manifest.json).
 * Zero hardcoded third-party/pirated endpoints.
 */
class ManifestAddonProvider(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val config: SourceConfig
) : StreamSourceProvider {

    override val providerId: String = config.id
    override val providerName: String = config.name

    private val baseEndpoint: String
        get() = config.baseUrl.removeSuffix("/manifest.json").trimEnd('/')

    override suspend fun fetchCatalog(category: StreamCategory): List<StreamMediaItem> = withContext(Dispatchers.IO) {
        val manifest = fetchJson("$baseEndpoint/manifest.json")?.jsonObject ?: return@withContext emptyList()
        val catalogs = manifest["catalogs"]?.jsonArray ?: return@withContext emptyList()
        val targetTypes = when (category) {
            StreamCategory.MOVIES -> listOf("movie")
            StreamCategory.SERIES, StreamCategory.ANIME_KDRAMA -> listOf("series")
            StreamCategory.HOME -> listOf("movie", "series")
            StreamCategory.SEARCH -> return@withContext emptyList()
        }

        val items = mutableListOf<StreamMediaItem>()
        for (cat in catalogs) {
            val co = cat.jsonObject
            val type = co["type"]?.jsonPrimitive?.content ?: continue
            val id = co["id"]?.jsonPrimitive?.content ?: continue
            if (type !in targetTypes) continue
            val catalogRoot = fetchJson("$baseEndpoint/catalog/$type/$id.json")?.jsonObject ?: continue
            catalogRoot["metas"]?.jsonArray?.forEach { m ->
                parseMetaItem(m.jsonObject, type)?.let { items += it }
            }
            if (items.size >= 40) break
        }
        items.distinctBy { it.id }
    }

    override suspend fun search(query: String): List<StreamMediaItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val manifest = fetchJson("$baseEndpoint/manifest.json")?.jsonObject ?: return@withContext emptyList()
        val catalogs = manifest["catalogs"]?.jsonArray ?: return@withContext emptyList()
        val items = mutableListOf<StreamMediaItem>()
        for (cat in catalogs.take(2)) {
            val co = cat.jsonObject
            val type = co["type"]?.jsonPrimitive?.content ?: continue
            val id = co["id"]?.jsonPrimitive?.content ?: continue
            val root = fetchJson("$baseEndpoint/catalog/$type/$id/search=$encoded.json")?.jsonObject ?: continue
            root["metas"]?.jsonArray?.forEach { m ->
                parseMetaItem(m.jsonObject, type)?.let { items += it }
            }
        }
        items.distinctBy { it.id }
    }

    override suspend fun fetchDetails(item: StreamMediaItem): StreamMediaItem = withContext(Dispatchers.IO) {
        val lookupId = item.imdbId ?: item.id.removePrefix("addon_${config.id}_")
        val type = if (item.type == StreamMediaType.MOVIE) "movie" else "series"
        val meta = fetchJson("$baseEndpoint/meta/$type/$lookupId.json")
            ?.jsonObject?.get("meta")?.jsonObject ?: return@withContext item

        val videos = meta["videos"]?.jsonArray.orEmpty()
        val seasons = videos.mapNotNull { v ->
            val vo = v.jsonObject
            val s = vo["season"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val e = vo["episode"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (s <= 0) return@mapNotNull null
            StreamEpisode(
                id = vo["id"]?.jsonPrimitive?.content ?: "$lookupId:$s:$e",
                seasonNumber = s,
                episodeNumber = e,
                title = vo["title"]?.jsonPrimitive?.content ?: vo["name"]?.jsonPrimitive?.content ?: "Episode $e",
                overview = vo["overview"]?.jsonPrimitive?.content.orEmpty(),
                stillUrl = vo["thumbnail"]?.jsonPrimitive?.content
            )
        }.groupBy { it.seasonNumber }
            .toSortedMap()
            .map { (num, eps) ->
                StreamSeason(seasonNumber = num, name = "Season $num", episodes = eps.sortedBy { it.episodeNumber })
            }

        item.copy(
            overview = meta["description"]?.jsonPrimitive?.content ?: item.overview,
            backdropUrl = meta["background"]?.jsonPrimitive?.content ?: item.backdropUrl,
            posterUrl = meta["poster"]?.jsonPrimitive?.content ?: item.posterUrl,
            seasons = seasons.ifEmpty { item.seasons }
        )
    }

    override suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int?,
        episode: Int?
    ): List<StreamOption> = withContext(Dispatchers.IO) {
        val baseId = item.imdbId ?: item.id.removePrefix("addon_${config.id}_")
        val type = if (item.type == StreamMediaType.MOVIE) "movie" else "series"
        val targetId = if (type == "series" && season != null && episode != null) {
            "$baseId:$season:$episode"
        } else baseId

        val root = fetchJson("$baseEndpoint/stream/$type/$targetId.json")?.jsonObject ?: return@withContext emptyList()
        val streams = root["streams"]?.jsonArray ?: return@withContext emptyList()

        streams.mapIndexedNotNull { idx, el ->
            val so = el.jsonObject
            val url = so["url"]?.jsonPrimitive?.content ?: return@mapIndexedNotNull null
            val name = so["name"]?.jsonPrimitive?.content.orEmpty()
            val title = so["title"]?.jsonPrimitive?.content
                ?: so["description"]?.jsonPrimitive?.content
                ?: name
            val hints = so["behaviorHints"]?.jsonObject
            val headers = hints?.get("proxyHeaders")?.jsonObject?.get("request")?.jsonObject
                ?.entries?.associate { (k, v) -> k to v.jsonPrimitive.content }.orEmpty()
            val sizeBytes = hints?.get("videoSize")?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            val subs = so["subtitles"]?.jsonArray?.mapNotNull { subEl ->
                val sub = subEl.jsonObject
                val subUrl = sub["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val lang = sub["lang"]?.jsonPrimitive?.content ?: "und"
                StreamSubtitleOption(subUrl, lang, sub["label"]?.jsonPrimitive?.content ?: lang.uppercase())
            }.orEmpty()

            StreamFormatParser.inferStreamOptionFromTitle(
                id = "${config.id}_${idx}_${url.hashCode()}",
                providerName = name.ifBlank { config.name },
                title = title.replace('\n', ' ').trim(),
                url = url,
                sizeBytes = sizeBytes,
                headers = headers,
                subtitles = subs
            )
        }
    }

    private fun parseMetaItem(obj: JsonObject, typeStr: String): StreamMediaItem? {
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        val name = obj["name"]?.jsonPrimitive?.content ?: return null
        val mediaType = if (typeStr == "series") StreamMediaType.SERIES else StreamMediaType.MOVIE
        return StreamMediaItem(
            id = "addon_${config.id}_$id",
            title = name,
            type = mediaType,
            overview = obj["description"]?.jsonPrimitive?.content.orEmpty(),
            posterUrl = obj["poster"]?.jsonPrimitive?.content,
            backdropUrl = obj["background"]?.jsonPrimitive?.content,
            year = obj["year"]?.jsonPrimitive?.content?.take(4)?.toIntOrNull(),
            imdbId = if (id.startsWith("tt")) id else null,
            sourceId = config.id
        )
    }

    private fun fetchJson(url: String) = runCatching {
        val req = Request.Builder().url(url).build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            json.parseToJsonElement(resp.body.string())
        }
    }.getOrNull()
}
