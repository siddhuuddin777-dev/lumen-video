package com.lumen.video.downloads

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.lumen.video.data.db.DownloadEntity
import com.lumen.video.data.db.PlayerDao
import com.lumen.video.data.repository.LocalMediaRepository
import com.lumen.video.sources.StreamOption
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerDao: PlayerDao
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    fun observeDownloads(): Flow<List<DownloadEntity>> = playerDao.observeDownloads()

    suspend fun enqueue(info: ExtractedMediaInfo, format: MediaFormatOption): String {
        val taskId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val label = if (format.isAudioOnly) {
            "${format.containerLabel} · ${if (format.audioBitrateKbps > 0) "${format.audioBitrateKbps} kbps" else format.codecLabel}"
        } else {
            buildString {
                append(format.resolutionLabel)
                if (format.fps > 30) append(" ${format.fps}fps")
                append(" · ${format.codecLabel}")
                append(" · ${format.containerLabel}")
            }
        }

        val entity = DownloadEntity(
            id = taskId,
            sourceUrl = info.sourceUrl,
            title = info.title,
            thumbnailUrl = info.thumbnailUrl,
            formatId = format.formatSelector,
            formatLabel = label,
            containerExt = format.extractAudioFormat ?: format.containerLabel.lowercase(),
            isAudioOnly = format.isAudioOnly,
            targetSubFolder = if (format.isAudioOnly) {
                LocalMediaRepository.AUDIO_SUBFOLDER
            } else {
                LocalMediaRepository.VIDEO_SUBFOLDER
            },
            status = DownloadStatus.QUEUED.name,
            progressPercent = 0f,
            etaSeconds = 0L,
            totalBytes = format.sizeBytes,
            downloadedBytes = 0L,
            outputUri = null,
            outputPath = null,
            errorMessage = null,
            workRequestId = null,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        playerDao.upsertDownload(entity)
        launchWork(taskId)
        return taskId
    }

    suspend fun enqueueFromStream(title: String, option: StreamOption, posterUrl: String?): String {
        val info = ExtractedMediaInfo(
            sourceUrl = option.url,
            title = title,
            uploader = option.providerName,
            durationSec = 0L,
            thumbnailUrl = posterUrl,
            videoFormats = emptyList(),
            audioFormats = emptyList()
        )
        val ext = when (option.containerLabel?.uppercase()) {
            "MKV" -> "MKV"
            "WEBM" -> "WebM"
            else -> "MP4"
        }
        val format = MediaFormatOption(
            id = option.id,
            formatSelector = "best",
            isAudioOnly = false,
            resolutionLabel = option.qualityLabel,
            heightPx = option.heightPx,
            codecLabel = option.codecLabel ?: "Stream",
            containerLabel = ext,
            sizeBytes = option.estimatedSizeBytes
        )
        return enqueue(info, format)
    }

    suspend fun pause(taskId: String) {
        playerDao.updateDownloadStatus(taskId, DownloadStatus.PAUSED.name, System.currentTimeMillis())
        runCatching { YoutubeDL.getInstance().destroyProcessById(taskId) }
        workManager.cancelUniqueWork(uniqueWorkName(taskId))
    }

    suspend fun resume(taskId: String) {
        val task = playerDao.getDownloadById(taskId) ?: return
        if (task.status == DownloadStatus.COMPLETED.name) return
        playerDao.updateDownloadStatus(taskId, DownloadStatus.QUEUED.name, System.currentTimeMillis())
        launchWork(taskId)
    }

    suspend fun cancelAndDelete(taskId: String) {
        playerDao.updateDownloadStatus(taskId, DownloadStatus.CANCELED.name, System.currentTimeMillis())
        runCatching { YoutubeDL.getInstance().destroyProcessById(taskId) }
        workManager.cancelUniqueWork(uniqueWorkName(taskId))
        File(context.filesDir, "lumen_dl_staging/$taskId").deleteRecursively()
        playerDao.deleteDownload(taskId)
    }

    private suspend fun launchWork(taskId: String) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DownloadWorker.KEY_TASK_ID to taskId))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(taskId)
            .build()

        val existing = playerDao.getDownloadById(taskId)
        if (existing != null) {
            playerDao.upsertDownload(existing.copy(workRequestId = request.id.toString()))
        }
        workManager.enqueueUniqueWork(
            uniqueWorkName(taskId),
            androidx.work.ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun uniqueWorkName(taskId: String) = "lumen_download_$taskId"
}
