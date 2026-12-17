package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.download.HighSpeedDownloader
import com.example.data.local.DownloadedMediaDao
import com.example.data.local.DownloadedMediaEntity
import com.example.data.network.MediaLinkResolver
import com.example.data.preferences.UserSettings
import com.example.data.storage.GallerySaver
import com.example.domain.ActiveDownloadTask
import com.example.domain.DownloadQuality
import com.example.domain.DownloadStatus
import com.example.domain.MediaType
import com.example.domain.SocialPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadedMediaDao,
    private val resolver: MediaLinkResolver,
    private val downloader: HighSpeedDownloader,
    private val gallerySaver: GallerySaver,
    private val settingsFlow: Flow<UserSettings>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private var currentSemaphorePermits = 2
    private var batchSemaphore = Semaphore(2)

    private val _activeTasks = MutableStateFlow<List<ActiveDownloadTask>>(emptyList())
    val activeTasks: StateFlow<List<ActiveDownloadTask>> = _activeTasks.asStateFlow()

    val historyItems: Flow<List<DownloadedMediaEntity>> = dao.observeAll()

    suspend fun getHistoryItem(id: String): DownloadedMediaEntity? = dao.getById(id)

    fun enqueueUrls(
        urls: List<String>,
        quality: DownloadQuality,
        watermarkFree: Boolean
    ) {
        val cleaned = urls.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) return

        scope.launch {
            val settings = settingsFlow.first()
            if (settings.maxConcurrentBatch != currentSemaphorePermits) {
                currentSemaphorePermits = settings.maxConcurrentBatch
                batchSemaphore = Semaphore(currentSemaphorePermits)
            }

            cleaned.forEach { rawUrl ->
                val taskId = UUID.randomUUID().toString()
                val platform = SocialPlatform.detectFromUrl(rawUrl)
                val initialTask = ActiveDownloadTask(
                    id = taskId,
                    sourceUrl = rawUrl,
                    title = "${platform.displayName} Media",
                    platform = platform,
                    mediaType = MediaType.VIDEO,
                    quality = quality,
                    watermarkFree = watermarkFree,
                    status = DownloadStatus.QUEUED
                )
                _activeTasks.update { listOf(initialTask) + it }
                launchTaskJob(taskId, initialTask)
            }
        }
    }

    private fun launchTaskJob(taskId: String, task: ActiveDownloadTask) {
        val job = scope.launch {
            try {
                batchSemaphore.withPermit {
                    val settings = settingsFlow.first()
                    if (settings.wifiOnly && !isOnWifi()) {
                        updateTask(taskId) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                errorMessage = "Wi-Fi Only mode is enabled in Settings."
                            )
                        }
                        return@withPermit
                    }

                    updateTask(taskId) {
                        it.copy(status = DownloadStatus.RESOLVING, errorMessage = null)
                    }

                    val resolved = resolver.resolve(
                        rawUrl = task.sourceUrl,
                        preferredQuality = task.quality,
                        watermarkFree = task.watermarkFree
                    ).getOrElse { err ->
                        updateTask(taskId) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                errorMessage = err.message ?: "Unable to extract stream."
                            )
                        }
                        return@withPermit
                    }

                    updateTask(taskId) {
                        it.copy(
                            title = resolved.title,
                            platform = resolved.platform,
                            mediaType = resolved.mediaType,
                            thumbnailUrl = resolved.thumbnailUrl,
                            directMediaUrl = resolved.directMediaUrl,
                            totalBytes = resolved.estimatedBytes,
                            status = DownloadStatus.DOWNLOADING
                        )
                    }

                    val tempDir = File(context.cacheDir, "downloads_tmp").apply { mkdirs() }
                    val tempFile = File(tempDir, "tmp_$taskId")

                    val downloadResult = downloader.downloadFile(
                        url = resolved.directMediaUrl,
                        targetFile = tempFile,
                        maxThreads = settings.parallelThreads
                    ) { progressUpdate ->
                        updateTask(taskId) {
                            it.copy(
                                status = DownloadStatus.DOWNLOADING,
                                downloadedBytes = progressUpdate.downloadedBytes,
                                totalBytes = progressUpdate.totalBytes,
                                progress = progressUpdate.progress,
                                speedBytesPerSec = progressUpdate.speedBytesPerSec,
                                activeThreads = progressUpdate.activeThreads
                            )
                        }
                    }

                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.SAVING_TO_GALLERY,
                            progress = 1f,
                            speedBytesPerSec = 0L
                        )
                    }

                    val effectiveMime = downloadResult.mimeType.ifBlank { resolved.mimeType }
                    val savedLocation = gallerySaver.saveMedia(
                        sourceTempFile = downloadResult.file,
                        displayTitle = resolved.title,
                        mediaType = resolved.mediaType,
                        mimeType = effectiveMime,
                        saveToGallery = settings.autoSaveToGallery
                    )

                    val entity = DownloadedMediaEntity(
                        id = taskId,
                        title = resolved.title,
                        author = resolved.author,
                        sourceUrl = task.sourceUrl,
                        platformName = resolved.platform.name,
                        mediaTypeName = resolved.mediaType.name,
                        mimeType = effectiveMime,
                        playbackUri = savedLocation.playbackUri,
                        galleryUri = savedLocation.galleryUri,
                        localFilePath = savedLocation.localFilePath,
                        thumbnailUrl = resolved.thumbnailUrl,
                        fileSizeBytes = downloadResult.totalBytes,
                        durationMs = savedLocation.durationMs.takeIf { it > 0L }
                            ?: (resolved.durationSeconds * 1000L),
                        qualityLabel = task.quality.badge,
                        watermarkFree = resolved.watermarkFree,
                        savedToGallery = savedLocation.galleryUri != null,
                        createdAt = System.currentTimeMillis()
                    )
                    dao.insert(entity)

                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.COMPLETED,
                            progress = 1f,
                            downloadedBytes = downloadResult.totalBytes,
                            totalBytes = downloadResult.totalBytes,
                            speedBytesPerSec = 0L
                        )
                    }
                }
            } catch (_: CancellationException) {
                updateTask(taskId) {
                    it.copy(status = DownloadStatus.CANCELLED, speedBytesPerSec = 0L)
                }
            } catch (e: Exception) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "Download interrupted."
                    )
                }
            } finally {
                activeJobs.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    fun retryTask(taskId: String) {
        val existing = _activeTasks.value.firstOrNull { it.id == taskId } ?: return
        activeJobs[taskId]?.cancel()
        val reset = existing.copy(
            status = DownloadStatus.QUEUED,
            progress = 0f,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            errorMessage = null
        )
        updateTask(taskId) { reset }
        launchTaskJob(taskId, reset)
    }

    fun cancelTask(taskId: String) {
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        _activeTasks.update { list -> list.filterNot { it.id == taskId } }
    }

    fun clearFinishedTasks() {
        _activeTasks.update { list ->
            list.filter {
                it.status != DownloadStatus.COMPLETED &&
                    it.status != DownloadStatus.CANCELLED &&
                    it.status != DownloadStatus.FAILED
            }
        }
    }

    suspend fun exportToGallery(item: DownloadedMediaEntity): Boolean {
        val localPath = item.localFilePath ?: return false
        val uri = gallerySaver.exportExistingToGallery(
            localFilePath = localPath,
            displayTitle = item.title,
            mediaType = item.mediaType,
            mimeType = item.mimeType
        ) ?: return false
        dao.markSavedToGallery(item.id, uri)
        return true
    }

    suspend fun deleteHistoryItems(items: List<DownloadedMediaEntity>, deleteDeviceFiles: Boolean) {
        items.forEach { item ->
            if (deleteDeviceFiles) {
                gallerySaver.deleteSavedMedia(item.galleryUri, item.localFilePath)
            }
            dao.deleteById(item.id)
        }
    }

    fun clearTempCache(): Long {
        val tmpDir = File(context.cacheDir, "downloads_tmp")
        var freed = 0L
        tmpDir.listFiles()?.forEach { f ->
            freed += f.length()
            f.delete()
        }
        return freed
    }

    fun getTempCacheBytes(): Long {
        val tmpDir = File(context.cacheDir, "downloads_tmp")
        return tmpDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    private fun updateTask(taskId: String, transform: (ActiveDownloadTask) -> ActiveDownloadTask) {
        _activeTasks.update { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
