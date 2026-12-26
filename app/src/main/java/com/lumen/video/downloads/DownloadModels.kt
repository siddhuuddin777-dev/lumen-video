package com.lumen.video.downloads

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED
}

data class MediaFormatOption(
    val id: String,
    val formatSelector: String, // e.g., "137+bestaudio/best" or "bestaudio[ext=m4a]/bestaudio" or "251"
    val isAudioOnly: Boolean,
    val resolutionLabel: String, // "2160p", "1080p", "720p", "Audio"
    val heightPx: Int = 0,
    val fps: Int = 0,
    val codecLabel: String, // "AV1", "HEVC", "H.264", "VP9", "Opus", "AAC", "MP3"
    val containerLabel: String, // "MP4", "MKV", "WebM", "M4A", "Opus", "MP3"
    val audioBitrateKbps: Int = 0,
    val sizeBytes: Long = 0L,
    val needsAudioMux: Boolean = false,
    val extractAudioFormat: String? = null // null or "mp3" / "m4a" / "opus"
)

data class ExtractedMediaInfo(
    val sourceUrl: String,
    val title: String,
    val uploader: String?,
    val durationSec: Long,
    val thumbnailUrl: String?,
    val videoFormats: List<MediaFormatOption>,
    val audioFormats: List<MediaFormatOption>,
    val isDirectFallback: Boolean = false
)
