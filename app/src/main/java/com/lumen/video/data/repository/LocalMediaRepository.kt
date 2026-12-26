package com.lumen.video.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.lumen.video.data.db.PlayerDao
import com.lumen.video.data.db.StreamDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class LocalMediaItem(
    val contentKey: String,
    val uri: Uri,
    val title: String,
    val fileName: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateModifiedSec: Long,
    val isAudio: Boolean = false,
    val isHdr: Boolean = false,
    val isOfflineDownload: Boolean = false,
    val lastPositionMs: Long = 0L,
    val lastPlayedEpochMs: Long = 0L
) {
    val qualityTag: String?
        get() = when {
            isAudio -> null
            maxOf(width, height) >= 3800 || minOf(width, height) >= 2100 -> "4K"
            maxOf(width, height) >= 1900 || minOf(width, height) >= 1060 -> "1080p"
            else -> null
        }

    val progressFraction: Float
        get() = if (durationMs > 0 && lastPositionMs > 0) {
            (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class MediaFolder(
    val name: String,
    val path: String,
    val items: List<LocalMediaItem>,
    val isOfflineDownloads: Boolean = false
) {
    val count: Int get() = items.size
    val coverUri: Uri? get() = items.firstOrNull()?.uri
    val totalDurationMs: Long get() = items.sumOf { it.durationMs }
}

@Singleton
class LocalMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerDao: PlayerDao
) {
    suspend fun loadLocalVideos(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalMediaItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndexOrThrow(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val fileName = cursor.getString(nameCol) ?: "Video $id"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: fileName.substringBeforeLast('.')
                    val rawPath = cursor.getString(pathCol).orEmpty()
                    val folderPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath.trimEnd('/')
                    } else {
                        File(rawPath).parent.orEmpty()
                    }
                    val folderName = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/').ifBlank { "Internal Storage" }
                    val isOfflineDownload = folderPath.contains("Lumen Downloads", ignoreCase = true) ||
                        folderName.contains("Lumen Downloads", ignoreCase = true)
                    val contentKey = uri.toString()
                    val cached = playerDao.getMediaCache(contentKey)
                    val hdrHint = cached?.isHdr == true ||
                        fileName.contains("HDR", ignoreCase = true) ||
                        fileName.contains("DV", ignoreCase = true) ||
                        fileName.contains("DoVi", ignoreCase = true) ||
                        fileName.contains("10bit", ignoreCase = true)

                    result += LocalMediaItem(
                        contentKey = contentKey,
                        uri = uri,
                        title = title,
                        fileName = fileName,
                        folderName = if (isOfflineDownload) OFFLINE_DOWNLOADS_FOLDER else folderName,
                        folderPath = folderPath,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                        width = cursor.getInt(widthCol).coerceAtLeast(cached?.width ?: 0),
                        height = cursor.getInt(heightCol).coerceAtLeast(cached?.height ?: 0),
                        mimeType = cursor.getString(mimeCol) ?: "video/*",
                        dateModifiedSec = cursor.getLong(dateCol),
                        isAudio = false,
                        isHdr = hdrHint,
                        isOfflineDownload = isOfflineDownload
                    )
                }
            }
        }
        result
    }

    suspend fun loadLocalAudio(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<LocalMediaItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} >= 15000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val fileName = cursor.getString(nameCol) ?: "Audio $id"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: fileName.substringBeforeLast('.')
                    val rawPath = cursor.getString(pathCol).orEmpty()
                    val folderPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath.trimEnd('/')
                    } else {
                        File(rawPath).parent.orEmpty()
                    }
                    val folderName = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() }
                        ?: folderPath.substringAfterLast('/').ifBlank { "Audio" }
                    val isOfflineDownload = folderPath.contains("Lumen Downloads", ignoreCase = true)

                    result += LocalMediaItem(
                        contentKey = uri.toString(),
                        uri = uri,
                        title = title,
                        fileName = fileName,
                        folderName = if (isOfflineDownload) OFFLINE_DOWNLOADS_FOLDER else folderName,
                        folderPath = folderPath,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                        width = 0,
                        height = 0,
                        mimeType = cursor.getString(mimeCol) ?: "audio/*",
                        dateModifiedSec = cursor.getLong(dateCol),
                        isAudio = true,
                        isHdr = false,
                        isOfflineDownload = isOfflineDownload
                    )
                }
            }
        }
        result
    }

    fun groupByFolder(videos: List<LocalMediaItem>): List<MediaFolder> {
        return videos.groupBy { it.folderName }
            .map { (name, items) ->
                MediaFolder(
                    name = name,
                    path = items.firstOrNull()?.folderPath.orEmpty(),
                    items = items.sortedByDescending { it.dateModifiedSec },
                    isOfflineDownloads = name == OFFLINE_DOWNLOADS_FOLDER
                )
            }
            .sortedWith(
                compareByDescending<MediaFolder> { it.isOfflineDownloads }
                    .thenByDescending { it.items.maxOfOrNull { item -> item.dateModifiedSec } ?: 0L }
            )
    }

    companion object {
        const val OFFLINE_DOWNLOADS_FOLDER = "Offline Downloads"
        const val VIDEO_SUBFOLDER = "Movies/Lumen Downloads"
        const val AUDIO_SUBFOLDER = "Music/Lumen Downloads"
    }
}
