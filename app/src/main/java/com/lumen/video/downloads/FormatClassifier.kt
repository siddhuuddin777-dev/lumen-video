package com.lumen.video.downloads

/**
 * Pure Kotlin classifier converting raw yt-dlp format records into crisp,
 * deduplicated Video (resolution/FPS/codec/container/size) and Audio (M4A/Opus/MP3/bitrate/size) tabs.
 */
object FormatClassifier {

    data class RawFormat(
        val formatId: String,
        val ext: String?,
        val vcodec: String?,
        val acodec: String?,
        val width: Int,
        val height: Int,
        val fps: Int,
        val abrKbps: Int,
        val tbrKbps: Int,
        val fileSize: Long,
        val fileSizeApprox: Long,
        val note: String?
    )

    fun classify(rawFormats: List<RawFormat>, durationSec: Long = 0L): Pair<List<MediaFormatOption>, List<MediaFormatOption>> {
        val videoOptions = mutableListOf<MediaFormatOption>()
        val audioOptions = mutableListOf<MediaFormatOption>()

        for (fmt in rawFormats) {
            val hasVideo = !fmt.vcodec.isNullOrBlank() && fmt.vcodec != "none" && (fmt.height > 0 || fmt.width > 0)
            val hasAudio = !fmt.acodec.isNullOrBlank() && fmt.acodec != "none"
            val extLower = fmt.ext?.lowercase().orEmpty()
            val rawSize = when {
                fmt.fileSize > 0L -> fmt.fileSize
                fmt.fileSizeApprox > 0L -> fmt.fileSizeApprox
                fmt.tbrKbps > 0 && durationSec > 0L -> (fmt.tbrKbps.toLong() * 1000L / 8L) * durationSec
                fmt.abrKbps > 0 && durationSec > 0L -> (fmt.abrKbps.toLong() * 1000L / 8L) * durationSec
                else -> 0L
            }

            if (hasVideo) {
                val resLabel = when {
                    fmt.height >= 2100 -> "4K"
                    fmt.height >= 1400 -> "1440p"
                    fmt.height >= 1000 -> "1080p"
                    fmt.height >= 700 -> "720p"
                    fmt.height >= 460 -> "480p"
                    fmt.height >= 340 -> "360p"
                    fmt.height > 0 -> "${fmt.height}p"
                    else -> "Video"
                }
                val codec = cleanVideoCodec(fmt.vcodec)
                val container = if (extLower in setOf("mp4", "mkv", "webm", "mov")) extLower.uppercase() else "MP4"
                val needsMux = !hasAudio
                val selector = if (needsMux) "${fmt.formatId}+bestaudio/best" else fmt.formatId

                videoOptions += MediaFormatOption(
                    id = "v_${fmt.formatId}",
                    formatSelector = selector,
                    isAudioOnly = false,
                    resolutionLabel = resLabel,
                    heightPx = fmt.height,
                    fps = fmt.fps,
                    codecLabel = codec,
                    containerLabel = container,
                    sizeBytes = rawSize,
                    needsAudioMux = needsMux
                )
            } else if (hasAudio) {
                val codec = cleanAudioCodec(fmt.acodec, extLower)
                val container = when {
                    extLower == "m4a" -> "M4A"
                    extLower == "webm" || codec == "Opus" -> "Opus"
                    extLower == "mp3" -> "MP3"
                    else -> extLower.uppercase().ifBlank { "M4A" }
                }
                val bitrate = if (fmt.abrKbps > 0) fmt.abrKbps else fmt.tbrKbps
                audioOptions += MediaFormatOption(
                    id = "a_${fmt.formatId}",
                    formatSelector = fmt.formatId,
                    isAudioOnly = true,
                    resolutionLabel = "Audio",
                    codecLabel = codec,
                    containerLabel = container,
                    audioBitrateKbps = bitrate,
                    sizeBytes = rawSize,
                    extractAudioFormat = when (container) {
                        "M4A" -> "m4a"
                        "Opus" -> "opus"
                        "MP3" -> "mp3"
                        else -> "m4a"
                    }
                )
            }
        }

        // Ensure M4A, Opus, and MP3 quick targets are always present in the Audio tab
        val bestAudioRef = audioOptions.maxByOrNull { it.audioBitrateKbps }
        val existingContainers = audioOptions.map { it.containerLabel.uppercase() }.toSet()
        if ("M4A" !in existingContainers) {
            audioOptions += MediaFormatOption(
                id = "a_extract_m4a",
                formatSelector = "bestaudio/best",
                isAudioOnly = true,
                resolutionLabel = "Audio",
                codecLabel = "AAC",
                containerLabel = "M4A",
                audioBitrateKbps = bestAudioRef?.audioBitrateKbps ?: 192,
                sizeBytes = bestAudioRef?.sizeBytes ?: 0L,
                extractAudioFormat = "m4a"
            )
        }
        if ("OPUS" !in existingContainers) {
            audioOptions += MediaFormatOption(
                id = "a_extract_opus",
                formatSelector = "bestaudio/best",
                isAudioOnly = true,
                resolutionLabel = "Audio",
                codecLabel = "Opus",
                containerLabel = "Opus",
                audioBitrateKbps = bestAudioRef?.audioBitrateKbps ?: 160,
                sizeBytes = bestAudioRef?.sizeBytes ?: 0L,
                extractAudioFormat = "opus"
            )
        }
        if ("MP3" !in existingContainers) {
            audioOptions += MediaFormatOption(
                id = "a_extract_mp3",
                formatSelector = "bestaudio/best",
                isAudioOnly = true,
                resolutionLabel = "Audio",
                codecLabel = "MP3",
                containerLabel = "MP3",
                audioBitrateKbps = 320,
                sizeBytes = if (durationSec > 0L) (320_000L / 8L) * durationSec else 0L,
                extractAudioFormat = "mp3"
            )
        }

        val dedupedVideo = videoOptions
            .distinctBy { Triple(it.heightPx, it.fps, it.codecLabel) }
            .sortedWith(
                compareByDescending<MediaFormatOption> { it.heightPx }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.sizeBytes }
            )

        val dedupedAudio = audioOptions
            .distinctBy { Triple(it.containerLabel, it.codecLabel, it.audioBitrateKbps) }
            .sortedWith(
                compareByDescending<MediaFormatOption> { it.audioBitrateKbps }
                    .thenBy { it.containerLabel }
            )

        return dedupedVideo to dedupedAudio
    }

    private fun cleanVideoCodec(raw: String?): String {
        val c = raw?.lowercase().orEmpty()
        return when {
            c.startsWith("av01") || c.contains("av1") -> "AV1"
            c.startsWith("hev") || c.startsWith("hvc") || c.contains("hevc") || c.contains("h265") -> "HEVC"
            c.startsWith("vp09") || c.startsWith("vp9") -> "VP9"
            c.startsWith("avc") || c.contains("h264") -> "H.264"
            else -> raw?.substringBefore('.')?.uppercase() ?: "H.264"
        }
    }

    private fun cleanAudioCodec(raw: String?, ext: String): String {
        val c = raw?.lowercase().orEmpty()
        return when {
            c.contains("opus") || ext == "opus" -> "Opus"
            c.contains("mp4a") || c.contains("aac") || ext == "m4a" -> "AAC"
            c.contains("mp3") || c.contains("mp4a.69") || ext == "mp3" -> "MP3"
            c.contains("flac") -> "FLAC"
            c.contains("vorbis") -> "Vorbis"
            else -> raw?.substringBefore('.')?.uppercase() ?: "AAC"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Est. auto"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            "%.2f GB".format(mb / 1024.0)
        } else {
            "%.1f MB".format(mb)
        }
    }
}
