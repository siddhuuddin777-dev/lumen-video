package com.lumen.video.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Handles Direct HTTP/HTTPS URLs, HLS/M3U8 master playlists, and WebDAV / Open Directory links.
 */
class DirectAndWebDavProvider(
    private val okHttpClient: OkHttpClient,
    private val config: SourceConfig
) : StreamSourceProvider {

    override val providerId: String = config.id
    override val providerName: String = config.name

    private fun authHeaders(): Map<String, String> =
        if (!config.username.isNullOrBlank()) {
            mapOf("Authorization" to Credentials.basic(config.username, config.password.orEmpty()))
        } else emptyMap()

    override suspend fun fetchCatalog(category: StreamCategory): List<StreamMediaItem> = withContext(Dispatchers.IO) {
        if (category != StreamCategory.HOME && category != StreamCategory.MOVIES) return@withContext emptyList()
        when (config.type) {
            SourceType.DIRECT_M3U8 -> {
                listOf(
                    StreamMediaItem(
                        id = "direct_${config.id}",
                        title = config.name,
                        type = StreamMediaType.MOVIE,
                        overview = config.baseUrl,
                        hasHindiHint = StreamFormatParser.isHindiIndicator(config.name + " " + config.baseUrl),
                        sourceId = config.id,
                        directUrl = config.baseUrl
                    )
                )
            }
            SourceType.WEBDAV -> {
                val listing = fetchDirectoryBody() ?: return@withContext emptyList()
                StreamFormatParser.parseDirectoryListing(listing, config.baseUrl)
                    .map { it.copy(sourceId = config.id) }
            }
            SourceType.MANIFEST_ADDON -> emptyList()
        }
    }

    override suspend fun search(query: String): List<StreamMediaItem> {
        val all = fetchCatalog(StreamCategory.HOME)
        return all.filter { it.title.contains(query, ignoreCase = true) }
    }

    override suspend fun fetchDetails(item: StreamMediaItem): StreamMediaItem = item

    override suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int?,
        episode: Int?
    ): List<StreamOption> = withContext(Dispatchers.IO) {
        val url = item.directUrl ?: if (config.type == SourceType.DIRECT_M3U8) config.baseUrl else return@withContext emptyList()
        val headers = authHeaders()
        if (url.contains(".m3u8", ignoreCase = true)) {
            val playlist = runCatching {
                val reqBuilder = Request.Builder().url(url)
                headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isSuccessful) resp.body.string() else null
                }
            }.getOrNull()
            if (!playlist.isNullOrBlank()) {
                return@withContext StreamFormatParser.parseHlsMasterPlaylist(playlist, url, config.name)
                    .map { it.copy(headers = headers) }
            }
        }
        listOf(
            StreamFormatParser.inferStreamOptionFromTitle(
                id = "direct_${item.id}",
                providerName = config.name,
                title = item.title,
                url = url,
                headers = headers
            )
        )
    }

    private fun fetchDirectoryBody(): String? {
        val headers = authHeaders()
        // Try standard WebDAV PROPFIND first, then fall back to HTTP GET autoindex HTML
        val propfind = runCatching {
            val xml = """<?xml version="1.0" encoding="utf-8"?><propfind xmlns="DAV:"><prop><displayname/></prop></propfind>"""
            val reqBuilder = Request.Builder()
                .url(config.baseUrl)
                .method("PROPFIND", xml.toRequestBody("application/xml".toMediaType()))
                .header("Depth", "1")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body.string() else null
            }
        }.getOrNull()
        if (!propfind.isNullOrBlank()) return propfind

        return runCatching {
            val reqBuilder = Request.Builder().url(config.baseUrl)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body.string() else null
            }
        }.getOrNull()
    }
}
