package com.lumen.video.sources

import java.net.URLDecoder

/**
 * Pure Kotlin parsers for HLS master playlists, WebDAV/Open Directory HTML listings,
 * and quality/codec/language tag inference (100% JVM unit testable).
 */
object StreamFormatParser {

    private val streamInfRegex = Regex("""#EXT-X-STREAM-INF:([^\n]+)\n([^\n#]+)""")
    private val resolutionRegex = Regex("""RESOLUTION=(\d+)x(\d+)""")
    private val bandwidthRegex = Regex("""BANDWIDTH=(\d+)""")
    private val codecsRegex = Regex("""CODECS="([^"]+)"""")
    private val audioMediaRegex = Regex("""#EXT-X-MEDIA:TYPE=AUDIO,([^\n]+)""")
    private val attrRegex = Regex("""([A-Z-]+)=("[^"]*"|[^,]*)""")
    private val hrefRegex = Regex("""href\s*=\s*["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)
    private val propfindHrefRegex = Regex("""<[^:>]*:?href>([^<]+)</[^:>]*:?href>""", RegexOption.IGNORE_CASE)

    private val videoExtensions = setOf(".mp4", ".mkv", ".m3u8", ".webm", ".mov", ".avi", ".ts", ".flv")

    fun parseHlsMasterPlaylist(
        playlistContent: String,
        baseUrl: String,
        providerName: String
    ): List<StreamOption> {
        val audioLangs = mutableListOf<String>()
        var hasHindi = false

        audioMediaRegex.findAll(playlistContent).forEach { match ->
            val attrs = parseAttributes(match.groupValues[1])
            val lang = attrs["LANGUAGE"] ?: ""
            val name = attrs["NAME"] ?: lang
            if (name.isNotBlank()) audioLangs += name
            if (isHindiIndicator("$lang $name")) hasHindi = true
        }

        val options = mutableListOf<StreamOption>()
        streamInfRegex.findAll(playlistContent).forEachIndexed { idx, match ->
            val infoLine = match.groupValues[1]
            val rawUri = match.groupValues[2].trim()
            val resolvedUrl = resolveRelativeUrl(baseUrl, rawUri)
            val resMatch = resolutionRegex.find(infoLine)
            val height = resMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
            val bw = bandwidthRegex.find(infoLine)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val codecs = codecsRegex.find(infoLine)?.groupValues?.get(1)
            val quality = when {
                height >= 2000 -> "4K"
                height >= 1400 -> "1440p"
                height >= 1000 -> "1080p"
                height >= 700 -> "720p"
                height >= 450 -> "480p"
                bw > 0 -> "${bw / 1000} kbps"
                else -> "Auto"
            }
            val codecLabel = when {
                codecs?.contains("hev", ignoreCase = true) == true ||
                    codecs?.contains("hvc", ignoreCase = true) == true -> "HEVC"
                codecs?.contains("av01", ignoreCase = true) == true -> "AV1"
                codecs?.contains("avc", ignoreCase = true) == true -> "H.264"
                codecs?.contains("vp09", ignoreCase = true) == true -> "VP9"
                else -> null
            }
            // Rough 2-hour movie size estimate from bitrate if present
            val estimatedBytes = if (bw > 0) (bw / 8L) * 3600L else 0L
            options += StreamOption(
                id = "hls_${idx}_$height",
                providerName = providerName,
                title = if (audioLangs.isNotEmpty()) "$quality HLS · ${audioLangs.take(3).joinToString("/")}" else "$quality HLS",
                url = resolvedUrl,
                qualityLabel = quality,
                heightPx = height,
                codecLabel = codecLabel,
                containerLabel = "HLS",
                audioLanguage = audioLangs.distinct().take(3).joinToString(" / ").ifBlank { null },
                isHindiDubbed = hasHindi,
                estimatedSizeBytes = estimatedBytes
            )
        }

        if (options.isEmpty() && playlistContent.contains("#EXTM3U")) {
            options += StreamOption(
                id = "hls_direct",
                providerName = providerName,
                title = "Adaptive HLS Stream",
                url = baseUrl,
                qualityLabel = "Auto",
                containerLabel = "HLS",
                isHindiDubbed = isHindiIndicator(baseUrl)
            )
        }
        return options.sortedByDescending { it.heightPx }
    }

    fun parseDirectoryListing(content: String, baseUrl: String): List<StreamMediaItem> {
        val isXml = content.contains("multistatus", ignoreCase = true) || content.contains("<D:response", ignoreCase = true)
        val rawLinks = if (isXml) {
            propfindHrefRegex.findAll(content).map { it.groupValues[1].trim() }.toList()
        } else {
            hrefRegex.findAll(content).map { it.groupValues[1].trim() }.toList()
        }

        val normalizedBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return rawLinks
            .filter { link ->
                !link.startsWith("..") &&
                    !link.endsWith("/") &&
                    videoExtensions.any { ext -> link.lowercase().endsWith(ext) }
            }
            .distinct()
            .mapIndexed { idx, rawLink ->
                val fullUrl = resolveRelativeUrl(normalizedBase, rawLink)
                val fileName = runCatching {
                    URLDecoder.decode(rawLink.substringAfterLast('/'), "UTF-8")
                }.getOrDefault(rawLink.substringAfterLast('/'))
                val cleanTitle = fileName
                    .substringBeforeLast('.')
                    .replace('.', ' ')
                    .replace('_', ' ')
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                StreamMediaItem(
                    id = "dir_${baseUrl.hashCode()}_$idx",
                    title = cleanTitle.ifBlank { fileName },
                    type = StreamMediaType.MOVIE,
                    overview = "Direct stream from ${baseUrl.substringAfter("://").substringBefore('/')}",
                    hasHindiHint = isHindiIndicator(fileName),
                    sourceId = "webdav",
                    directUrl = fullUrl
                )
            }
    }

    fun inferStreamOptionFromTitle(
        id: String,
        providerName: String,
        title: String,
        url: String,
        sizeBytes: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<StreamSubtitleOption> = emptyList()
    ): StreamOption {
        val combined = "$title $url"
        val height = when {
            Regex("""(2160p|4k|uhd)""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> 2160
            Regex("""1440p|2k""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> 1440
            Regex("""1080p|fhd""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> 1080
            Regex("""720p|\bhd\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> 720
            Regex("""480p|\bsd\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> 480
            else -> 0
        }
        val quality = when (height) {
            2160 -> "4K"
            1440 -> "1440p"
            1080 -> "1080p"
            720 -> "720p"
            480 -> "480p"
            else -> "Stream"
        }
        val codec = when {
            Regex("""(hevc|x265|h\.?265)""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "HEVC"
            Regex("""av1|av01""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "AV1"
            Regex("""(x264|h\.?264|avc)""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "H.264"
            else -> null
        }
        val hdr = when {
            Regex("""(dolby[\s._-]?vision|\bdv\b|dovi)""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "DV"
            Regex("""hdr10\+""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "HDR10+"
            Regex("""hdr10|\bhdr\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "HDR10"
            else -> null
        }
        val container = when {
            url.contains(".m3u8", ignoreCase = true) -> "HLS"
            url.contains(".mkv", ignoreCase = true) -> "MKV"
            url.contains(".mp4", ignoreCase = true) -> "MP4"
            url.contains(".webm", ignoreCase = true) -> "WebM"
            else -> null
        }
        val hindi = isHindiIndicator(combined)
        val audioLang = when {
            hindi && Regex("""dual|multi""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Hindi / Dual"
            hindi -> "Hindi"
            Regex("""dual[\s._-]?audio""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Dual Audio"
            Regex("""korean|\bkor\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Korean"
            Regex("""japanese|\bjpn\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "Japanese"
            Regex("""english|\beng\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined) -> "English"
            else -> null
        }
        val parsedSize = if (sizeBytes > 0L) sizeBytes else parseSizeBytesFromText(title)

        return StreamOption(
            id = id,
            providerName = providerName,
            title = title.ifBlank { quality },
            url = url,
            qualityLabel = quality,
            heightPx = height,
            codecLabel = codec,
            hdrLabel = hdr,
            containerLabel = container,
            audioLanguage = audioLang,
            isHindiDubbed = hindi,
            estimatedSizeBytes = parsedSize,
            headers = headers,
            subtitles = subtitles
        )
    }

    fun isHindiIndicator(text: String): Boolean =
        Regex("""(\bhindi\b|\bhin\b|हिंदी|हिन्दी|\bhi-in\b|\[hi\])""", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

    fun parseSizeBytesFromText(text: String): Long {
        val match = Regex("""(\d+(?:\.\d+)?)\s*(GB|MB|GiB|MiB)""", RegexOption.IGNORE_CASE).find(text)
            ?: return 0L
        val value = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = match.groupValues[2].lowercase()
        val multiplier = when (unit) {
            "gb", "gib" -> 1024.0 * 1024.0 * 1024.0
            else -> 1024.0 * 1024.0
        }
        return (value * multiplier).toLong()
    }

    private fun parseAttributes(raw: String): Map<String, String> =
        attrRegex.findAll(raw).associate { m ->
            m.groupValues[1] to m.groupValues[2].trim('"')
        }

    fun resolveRelativeUrl(baseUrl: String, target: String): String {
        if (target.startsWith("http://") || target.startsWith("https://")) return target
        val origin = baseUrl.substringBefore("://") + "://" +
            baseUrl.substringAfter("://").substringBefore('/')
        return if (target.startsWith("/")) {
            "$origin$target"
        } else {
            val baseDir = baseUrl.substringBeforeLast('/') + "/"
            "$baseDir$target"
        }
    }
}
