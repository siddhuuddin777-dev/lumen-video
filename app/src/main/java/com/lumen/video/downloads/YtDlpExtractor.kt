package com.lumen.video.downloads

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lazy wrapper around youtubedl-android + FFmpeg binary extractor.
 * Never initializes on cold launch to Player mode — only initialized on first URL fetch/download.
 */
@Singleton
class YtDlpExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false

    suspend fun ensureInitialized() {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().init(context)
                runCatching { FFmpeg.getInstance().init(context) }
                initialized = true
            }
        }
    }

    suspend fun fetchFormats(url: String): ExtractedMediaInfo = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
            "Enter a valid http:// or https:// media URL"
        }

        // Fast path: raw direct video/audio file URLs still probe content length via HEAD
        val directExt = cleanUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
        val isDirectFile = directExt in setOf("mp4", "mkv", "webm", "mov", "avi", "flv", "ts", "m4a", "mp3", "opus", "flac")
        if (isDirectFile) {
            val contentLength = probeContentLength(cleanUrl)
            val isAudio = directExt in setOf("m4a", "mp3", "opus", "flac")
            val name = cleanUrl.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
                .replace('_', ' ').replace('-', ' ').ifBlank { "Media File" }
            val directFormat = MediaFormatOption(
                id = "direct_$directExt",
                formatSelector = "best",
                isAudioOnly = isAudio,
                resolutionLabel = if (isAudio) "Audio" else "Original",
                codecLabel = if (isAudio) directExt.uppercase() else "Direct",
                containerLabel = directExt.uppercase(),
                sizeBytes = contentLength
            )
            return@withContext ExtractedMediaInfo(
                sourceUrl = cleanUrl,
                title = name,
                uploader = null,
                durationSec = 0L,
                thumbnailUrl = null,
                videoFormats = if (isAudio) emptyList() else listOf(directFormat),
                audioFormats = if (isAudio) listOf(directFormat) else listOf(
                    directFormat.copy(
                        id = "direct_audio_m4a",
                        isAudioOnly = true,
                        resolutionLabel = "Audio",
                        codecLabel = "AAC",
                        containerLabel = "M4A",
                        extractAudioFormat = "m4a"
                    ),
                    directFormat.copy(
                        id = "direct_audio_mp3",
                        isAudioOnly = true,
                        resolutionLabel = "Audio",
                        codecLabel = "MP3",
                        containerLabel = "MP3",
                        extractAudioFormat = "mp3"
                    )
                ),
                isDirectFallback = true
            )
        }

        ensureInitialized()

        val request = YoutubeDLRequest(cleanUrl).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--socket-timeout", 20)
        }
        val info = YoutubeDL.getInstance().getInfo(request)
        val rawFormats = info.formats.orEmpty().map { f ->
            FormatClassifier.RawFormat(
                formatId = f.formatId.orEmpty(),
                ext = f.ext,
                vcodec = f.vcodec,
                acodec = f.acodec,
                width = f.width,
                height = f.height,
                fps = f.fps,
                abrKbps = f.abr,
                tbrKbps = f.tbr,
                fileSize = f.fileSize,
                fileSizeApproximate = f.fileSizeApproximate,
                note = f.formatNote
            )
        }.filter { it.formatId.isNotBlank() }

        val (videos, audios) = FormatClassifier.classify(rawFormats, info.duration.toLong())

        ExtractedMediaInfo(
            sourceUrl = cleanUrl,
            title = info.title?.takeIf { it.isNotBlank() } ?: info.fulltitle ?: "Downloaded Media",
            uploader = info.uploader,
            durationSec = info.duration.toLong().coerceAtLeast(0L),
            thumbnailUrl = info.thumbnail,
            videoFormats = videos,
            audioFormats = audios,
            isDirectFallback = false
        )
    }

    private fun probeContentLength(url: String): Long = runCatching {
        val req = Request.Builder().url(url).head().build()
        okHttpClient.newCall(req).execute().use { resp ->
            resp.header("Content-Length")?.toLongOrNull() ?: 0L
        }
    }.getOrDefault(0L)
}
