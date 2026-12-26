package com.lumen.video.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.lumen.video.R
import com.lumen.video.data.db.PlayerDao
import com.lumen.video.data.repository.LocalMediaRepository
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * WorkManager foreground worker powered by yt-dlp + FFmpeg muxing.
 * - Supports pause/resume via --continue keeping .part files in stagingDir.
 * - Auto-retries transient network failures up to 3 times.
 * - Automatically publishes finished files into Side 1's Offline Downloads folder (video)
 *   or Music/Lumen Downloads (audio filter, playable in background with screen off).
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val playerDao: PlayerDao,
    private val extractor: YtDlpExtractor
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return@withContext Result.failure()
        val task = playerDao.getDownloadById(taskId) ?: return@withContext Result.failure()

        ensureNotificationChannel()
        setForeground(createForegroundInfo(taskId, task.title, task.progressPercent.toInt()))

        playerDao.updateDownloadStatus(taskId, DownloadStatus.RUNNING.name, System.currentTimeMillis())

        val stagingDir = File(applicationContext.filesDir, "lumen_dl_staging/$taskId").apply { mkdirs() }
        val sanitizedTitle = sanitizeFilename(task.title)

        return@withContext try {
            extractor.ensureInitialized()

            val request = YoutubeDLRequest(task.sourceUrl).apply {
                addOption("--no-playlist")
                addOption("--continue") // Resume support using .part files
                addOption("--retries", 5)
                addOption("--fragment-retries", 5)
                addOption("-o", "${stagingDir.absolutePath}/$sanitizedTitle.%(ext)s")

                if (task.isAudioOnly) {
                    addOption("-f", task.formatId.ifBlank { "bestaudio/best" })
                    val audioExt = task.containerExt.lowercase().let {
                        if (it in setOf("mp3", "m4a", "opus", "flac")) it else "m4a"
                    }
                    addOption("-x")
                    addOption("--audio-format", audioExt)
                    addOption("--audio-quality", "0")
                } else {
                    addOption("-f", task.formatId.ifBlank { "bestvideo+bestaudio/best" })
                    val mergeExt = task.containerExt.lowercase().let {
                        if (it in setOf("mp4", "mkv", "webm")) it else "mp4"
                    }
                    addOption("--merge-output-format", mergeExt)
                }
            }

            var lastUpdateMs = 0L
            YoutubeDL.getInstance().execute(request, processId = taskId) { progress, etaInSeconds, _ ->
                val now = System.currentTimeMillis()
                if (now - lastUpdateMs >= 450L || progress >= 99f) {
                    lastUpdateMs = now
                    val clamped = progress.coerceIn(0f, 100f)
                    val estimatedBytes = if (task.totalBytes > 0L) {
                        ((clamped / 100f) * task.totalBytes).toLong()
                    } else 0L
                    // Update notification & Room progress asynchronously
                    runCatching {
                        val nm = applicationContext.getSystemService(NotificationManager::class.java)
                        nm?.notify(taskId.hashCode(), buildNotification(task.title, clamped.toInt()))
                    }
                    kotlinx.coroutines.runBlocking {
                        playerDao.updateDownloadProgress(
                            id = taskId,
                            status = DownloadStatus.RUNNING.name,
                            progress = clamped,
                            eta = etaInSeconds,
                            downloaded = estimatedBytes,
                            total = task.totalBytes,
                            updatedAt = now
                        )
                    }
                }
            }

            val outputFile = stagingDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.maxByOrNull { it.length() }
                ?: error("Download completed without producing a media file")

            val savedUri = publishToMediaStore(outputFile, sanitizedTitle, task.isAudioOnly)
            // Cleanup staging file once successfully copied into MediaStore
            stagingDir.deleteRecursively()

            playerDao.upsertDownload(
                task.copy(
                    status = DownloadStatus.COMPLETED.name,
                    progressPercent = 100f,
                    etaSeconds = 0L,
                    downloadedBytes = outputFile.length(),
                    totalBytes = outputFile.length(),
                    outputUri = savedUri,
                    outputPath = if (task.isAudioOnly) LocalMediaRepository.AUDIO_SUBFOLDER else LocalMediaRepository.VIDEO_SUBFOLDER,
                    errorMessage = null,
                    updatedEpochMs = System.currentTimeMillis()
                )
            )
            Result.success()
        } catch (e: YoutubeDL.CanceledException) {
            // Preserve .part files so Resume continues seamlessly from last byte
            val latest = playerDao.getDownloadById(taskId)
            if (latest?.status != DownloadStatus.CANCELED.name) {
                playerDao.updateDownloadStatus(taskId, DownloadStatus.PAUSED.name, System.currentTimeMillis())
            }
            Result.success()
        } catch (e: InterruptedException) {
            playerDao.updateDownloadStatus(taskId, DownloadStatus.PAUSED.name, System.currentTimeMillis())
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) {
                playerDao.updateDownloadStatus(taskId, DownloadStatus.QUEUED.name, System.currentTimeMillis())
                Result.retry()
            } else {
                playerDao.upsertDownload(
                    task.copy(
                        status = DownloadStatus.FAILED.name,
                        errorMessage = e.localizedMessage?.take(220) ?: "Download failed",
                        updatedEpochMs = System.currentTimeMillis()
                    )
                )
                Result.failure()
            }
        }
    }

    private fun publishToMediaStore(file: File, baseTitle: String, isAudio: Boolean): String {
        val ext = file.extension.lowercase().ifBlank { if (isAudio) "m4a" else "mp4" }
        val displayName = "$baseTitle.$ext"
        val mimeType = when (ext) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> if (isAudio) "audio/webm" else "video/webm"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            else -> if (isAudio) "audio/*" else "video/*"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (isAudio) {
                "${Environment.DIRECTORY_MUSIC}/Lumen Downloads"
            } else {
                "${Environment.DIRECTORY_MOVIES}/Lumen Downloads"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.TITLE, baseTitle)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = applicationContext.contentResolver
            val targetUri = resolver.insert(collection, values)
                ?: error("Failed to create MediaStore destination entry")
            resolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(file).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(targetUri, values, null, null)
            return targetUri.toString()
        } else {
            val rootDir = Environment.getExternalStoragePublicDirectory(
                if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            )
            val targetDir = File(rootDir, "Lumen Downloads").apply { mkdirs() }
            val destFile = File(targetDir, displayName)
            file.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(
                applicationContext,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            return destFile.toURI().toString()
        }
    }

    private fun createForegroundInfo(taskId: String, title: String, progress: Int): ForegroundInfo {
        val notification = buildNotification(title, progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                taskId.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(taskId.hashCode(), notification)
        }
    }

    private fun buildNotification(title: String, progress: Int) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (progress > 0) "Downloading $progress%" else "Preparing stream…")
            .setProgress(100, progress, progress == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.download_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = applicationContext.getString(R.string.download_channel_desc)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(80)
            .ifBlank { "lumen_media_${System.currentTimeMillis()}" }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val CHANNEL_ID = "lumen_downloads"
    }
}
