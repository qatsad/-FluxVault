package com.example.data.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SavedMediaLocation(
    val playbackUri: String,
    val galleryUri: String?,
    val localFilePath: String?,
    val durationMs: Long
)

class GallerySaver(private val context: Context) {

    suspend fun saveMedia(
        sourceTempFile: File,
        displayTitle: String,
        mediaType: MediaType,
        mimeType: String,
        saveToGallery: Boolean
    ): SavedMediaLocation = withContext(Dispatchers.IO) {
        val cleanName = sanitizeFileName(displayTitle)
        val ext = extensionFor(mediaType, mimeType)
        val fileName = "${cleanName}_${System.currentTimeMillis() % 100000}.$ext"
        val durationMs = if (mediaType == MediaType.VIDEO) extractDurationMs(sourceTempFile) else 0L

        if (saveToGallery) {
            val galleryUri = insertIntoMediaStore(sourceTempFile, fileName, mediaType, mimeType)
            if (galleryUri != null) {
                sourceTempFile.delete()
                return@withContext SavedMediaLocation(
                    playbackUri = galleryUri.toString(),
                    galleryUri = galleryUri.toString(),
                    localFilePath = null,
                    durationMs = durationMs
                )
            }
        }

        // Store in app-private offline vault if gallery sync is off or MediaStore failed
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, fileName)
        sourceTempFile.copyTo(vaultFile, overwrite = true)
        sourceTempFile.delete()

        SavedMediaLocation(
            playbackUri = Uri.fromFile(vaultFile).toString(),
            galleryUri = null,
            localFilePath = vaultFile.absolutePath,
            durationMs = durationMs
        )
    }

    suspend fun exportExistingToGallery(
        localFilePath: String,
        displayTitle: String,
        mediaType: MediaType,
        mimeType: String
    ): String? = withContext(Dispatchers.IO) {
        val file = File(localFilePath)
        if (!file.exists()) return@withContext null
        val cleanName = sanitizeFileName(displayTitle)
        val ext = extensionFor(mediaType, mimeType)
        val fileName = "${cleanName}_${System.currentTimeMillis() % 100000}.$ext"
        insertIntoMediaStore(file, fileName, mediaType, mimeType)?.toString()
    }

    suspend fun deleteSavedMedia(galleryUri: String?, localFilePath: String?) = withContext(Dispatchers.IO) {
        if (!localFilePath.isNullOrBlank()) {
            runCatching { File(localFilePath).delete() }
        }
        if (!galleryUri.isNullOrBlank()) {
            runCatching {
                context.contentResolver.delete(Uri.parse(galleryUri), null, null)
            }
        }
    }

    private fun insertIntoMediaStore(
        sourceFile: File,
        fileName: String,
        mediaType: MediaType,
        mimeType: String
    ): Uri? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (mediaType == MediaType.VIDEO) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relativePath = if (mediaType == MediaType.VIDEO) {
                "${Environment.DIRECTORY_MOVIES}/FluxVault"
            } else {
                "${Environment.DIRECTORY_PICTURES}/FluxVault"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return null
            return try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Cannot open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (mediaType == MediaType.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            )
            val destDir = File(baseDir, "FluxVault").apply { mkdirs() }
            val destFile = File(destDir, fileName)
            return runCatching {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Uri.fromFile(destFile)
            }.getOrNull()
        }
    }

    private fun extractDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "FluxVault_Media" }
    }

    private fun extensionFor(mediaType: MediaType, mimeType: String): String {
        return when {
            mimeType.contains("webm") -> "webm"
            mimeType.contains("quicktime") -> "mov"
            mimeType.contains("png") -> "png"
            mimeType.contains("webp") -> "webp"
            mediaType == MediaType.VIDEO -> "mp4"
            else -> "jpg"
        }
    }
}
