package com.lumen.video.sources

/**
 * Clean pluggable contract for all streaming metadata and stream link providers.
 * No hardcoded pirated scrapers; users plug in TMDB keys, direct URLs, WebDAV/Open
 * Directory links, or Stremio-compatible JSON/add-on manifest URLs.
 */
interface StreamSourceProvider {
    val providerId: String
    val providerName: String

    suspend fun fetchCatalog(category: StreamCategory): List<StreamMediaItem>

    suspend fun search(query: String): List<StreamMediaItem>

    suspend fun fetchDetails(item: StreamMediaItem): StreamMediaItem

    suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int? = null,
        episode: Int? = null
    ): List<StreamOption>
}
