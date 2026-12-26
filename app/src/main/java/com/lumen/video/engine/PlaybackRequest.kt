package com.lumen.video.engine

enum class PlaybackSide {
    PLAYER,
    STREAM,
    EXTERNAL
}

data class ExternalSubtitle(
    val uri: String,
    val label: String? = null,
    val language: String? = null,
    val mimeType: String? = null
)

data class PlaybackRequest(
    val contentKey: String,
    val uri: String,
    val title: String,
    val subtitleText: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val externalSubtitles: List<ExternalSubtitle> = emptyList(),
    val startPositionMs: Long = 0L,
    val side: PlaybackSide = PlaybackSide.PLAYER,
    val isAudioOnly: Boolean = false,
    val artworkUrl: String? = null,
    val backdropUrl: String? = null,
    val parentId: String? = null,
    val mediaType: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val preferredAudioLanguage: String? = null,
    val nextEpisode: PlaybackRequest? = null
)
