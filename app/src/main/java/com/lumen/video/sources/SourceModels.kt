package com.lumen.video.sources

import kotlinx.serialization.Serializable

@Serializable
enum class StreamCategory(val label: String) {
    HOME("Home"),
    MOVIES("Movies"),
    SERIES("Series"),
    ANIME_KDRAMA("Anime / K-Drama"),
    SEARCH("Search")
}

@Serializable
enum class StreamMediaType {
    MOVIE,
    SERIES
}

@Serializable
enum class SourceType(val label: String) {
    DIRECT_M3U8("Direct / HLS / M3U8"),
    WEBDAV("WebDAV / Open Directory"),
    MANIFEST_ADDON("JSON / Add-on Manifest")
}

@Serializable
data class StreamMediaItem(
    val id: String,
    val title: String,
    val type: StreamMediaType,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val runtimeMinutes: Int? = null,
    val genres: List<String> = emptyList(),
    val languageHint: String? = null,
    val hasHindiHint: Boolean = false,
    val sourceId: String = "tmdb",
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val directUrl: String? = null,
    val seasons: List<StreamSeason> = emptyList()
)

@Serializable
data class StreamSeason(
    val seasonNumber: Int,
    val name: String,
    val episodes: List<StreamEpisode> = emptyList()
)

@Serializable
data class StreamEpisode(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val stillUrl: String? = null,
    val runtimeMinutes: Int? = null,
    val directUrl: String? = null
)

@Serializable
data class StreamSubtitleOption(
    val url: String,
    val language: String,
    val label: String
)

@Serializable
data class StreamOption(
    val id: String,
    val providerName: String,
    val title: String,
    val url: String,
    val qualityLabel: String, // 4K, 1080p, 720p, etc.
    val heightPx: Int = 0,
    val codecLabel: String? = null, // HEVC, AV1, H.264
    val hdrLabel: String? = null, // HDR10, DV
    val containerLabel: String? = null, // HLS, MKV, MP4
    val audioLanguage: String? = null, // Hindi, Dual Audio, English, Japanese, Korean
    val isHindiDubbed: Boolean = false,
    val estimatedSizeBytes: Long = 0L,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<StreamSubtitleOption> = emptyList()
) {
    val is4kOrLarger: Boolean
        get() = heightPx >= 2000 ||
            qualityLabel.contains("4K", ignoreCase = true) ||
            qualityLabel.contains("2160", ignoreCase = true)
}

@Serializable
data class SourceConfig(
    val id: String,
    val name: String,
    val type: SourceType,
    val baseUrl: String,
    val username: String? = null,
    val password: String? = null,
    val enabled: Boolean = true
)
