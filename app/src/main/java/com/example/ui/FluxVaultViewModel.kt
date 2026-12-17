package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.HighSpeedDownloader
import com.example.data.local.DownloadedMediaEntity
import com.example.data.local.FluxVaultDatabase
import com.example.data.network.MediaLinkResolver
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserSettings
import com.example.data.repository.DownloadRepository
import com.example.data.storage.GallerySaver
import com.example.domain.ActiveDownloadTask
import com.example.domain.DownloadQuality
import com.example.domain.DownloadStatus
import com.example.domain.MediaType
import com.example.domain.SocialPlatform
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistorySortOrder(val label: String) {
    NEWEST("Newest"),
    LARGEST("Largest"),
    NAME("Name")
}

data class FluxVaultUiState(
    val urlInput: String = "",
    val batchInput: String = "",
    val isBatchMode: Boolean = false,
    val selectedQuality: DownloadQuality = DownloadQuality.ORIGINAL,
    val watermarkFree: Boolean = true,
    val detectedPlatform: SocialPlatform? = null,
    val activeTasks: List<ActiveDownloadTask> = emptyList(),
    val allHistory: List<DownloadedMediaEntity> = emptyList(),
    val filteredHistory: List<DownloadedMediaEntity> = emptyList(),
    val historySearchQuery: String = "",
    val historyMediaFilter: MediaType? = null,
    val historyPlatformFilter: SocialPlatform? = null,
    val historySortOrder: HistorySortOrder = HistorySortOrder.NEWEST,
    val selectedHistoryIds: Set<String> = emptySet(),
    val settings: UserSettings = UserSettings(),
    val cacheBytes: Long = 0L,
    val totalSavedBytes: Long = 0L,
    val aggregateSpeedBytesPerSec: Long = 0L,
    val snackbarMessage: String? = null
)

private data class InputState(
    val urlInput: String = "",
    val batchInput: String = "",
    val isBatchMode: Boolean = false,
    val selectedQuality: DownloadQuality? = null,
    val watermarkFree: Boolean? = null,
    val historySearchQuery: String = "",
    val historyMediaFilter: MediaType? = null,
    val historyPlatformFilter: SocialPlatform? = null,
    val historySortOrder: HistorySortOrder = HistorySortOrder.NEWEST,
    val selectedHistoryIds: Set<String> = emptySet(),
    val cacheBytes: Long = 0L,
    val snackbarMessage: String? = null
)

class FluxVaultViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val db = FluxVaultDatabase.getInstance(application)
    private val repository = DownloadRepository(
        context = application,
        dao = db.downloadedMediaDao(),
        resolver = MediaLinkResolver(),
        downloader = HighSpeedDownloader(),
        gallerySaver = GallerySaver(application),
        settingsFlow = settingsRepo.settingsFlow
    )

    private val inputState = MutableStateFlow(InputState(cacheBytes = repository.getTempCacheBytes()))

    val uiState: StateFlow<FluxVaultUiState> = combine(
        inputState,
        repository.activeTasks,
        repository.historyItems,
        settingsRepo.settingsFlow
    ) { input, tasks, history, settings ->
        val quality = input.selectedQuality ?: settings.defaultQuality
        val wmFree = input.watermarkFree ?: settings.watermarkFreeDefault
        val detected = input.urlInput.trim().takeIf { it.isNotBlank() }?.let {
            SocialPlatform.detectFromUrl(it)
        }

        val query = input.historySearchQuery.trim().lowercase()
        val filtered = history
            .filter { item ->
                val matchesQuery = query.isBlank() ||
                    item.title.lowercase().contains(query) ||
                    (item.author?.lowercase()?.contains(query) == true) ||
                    item.platform.displayName.lowercase().contains(query)
                val matchesType = input.historyMediaFilter == null || item.mediaType == input.historyMediaFilter
                val matchesPlatform = input.historyPlatformFilter == null || item.platform == input.historyPlatformFilter
                matchesQuery && matchesType && matchesPlatform
            }
            .let { list ->
                when (input.historySortOrder) {
                    HistorySortOrder.NEWEST -> list.sortedByDescending { it.createdAt }
                    HistorySortOrder.LARGEST -> list.sortedByDescending { it.fileSizeBytes }
                    HistorySortOrder.NAME -> list.sortedBy { it.title.lowercase() }
                }
            }

        val activeSpeed = tasks
            .filter { it.status == DownloadStatus.DOWNLOADING }
            .sumOf { it.speedBytesPerSec }

        FluxVaultUiState(
            urlInput = input.urlInput,
            batchInput = input.batchInput,
            isBatchMode = input.isBatchMode,
            selectedQuality = quality,
            watermarkFree = wmFree,
            detectedPlatform = detected,
            activeTasks = tasks,
            allHistory = history,
            filteredHistory = filtered,
            historySearchQuery = input.historySearchQuery,
            historyMediaFilter = input.historyMediaFilter,
            historyPlatformFilter = input.historyPlatformFilter,
            historySortOrder = input.historySortOrder,
            selectedHistoryIds = input.selectedHistoryIds,
            settings = settings,
            cacheBytes = input.cacheBytes,
            totalSavedBytes = history.sumOf { it.fileSizeBytes },
            aggregateSpeedBytesPerSec = activeSpeed,
            snackbarMessage = input.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FluxVaultUiState()
    )

    fun updateUrlInput(value: String) {
        inputState.update { it.copy(urlInput = value) }
    }

    fun updateBatchInput(value: String) {
        inputState.update { it.copy(batchInput = value) }
    }

    fun toggleBatchMode(enabled: Boolean) {
        inputState.update { it.copy(isBatchMode = enabled) }
    }

    fun selectQuality(quality: DownloadQuality) {
        inputState.update { it.copy(selectedQuality = quality) }
    }

    fun toggleWatermarkFree(enabled: Boolean) {
        inputState.update { it.copy(watermarkFree = enabled) }
    }

    fun startSingleDownload() {
        val state = uiState.value
        val urls = MediaLinkResolver.extractUrlsFromText(state.urlInput)
        val targets = if (urls.isNotEmpty()) urls else listOf(state.urlInput.trim()).filter { it.isNotBlank() }
        if (targets.isEmpty()) {
            showMessage("Paste a video or photo link to download.")
            return
        }
        repository.enqueueUrls(
            urls = targets,
            quality = state.selectedQuality,
            watermarkFree = state.watermarkFree
        )
        inputState.update { it.copy(urlInput = "") }
        showMessage("Queued ${targets.size} download${if (targets.size > 1) "s" else ""}")
    }

    fun startBatchDownload() {
        val state = uiState.value
        val extracted = MediaLinkResolver.extractUrlsFromText(state.batchInput)
        val fallbackLines = state.batchInput.lines().map { it.trim() }.filter { it.contains(".") }
        val targets = (if (extracted.isNotEmpty()) extracted else fallbackLines).distinct()
        if (targets.isEmpty()) {
            showMessage("Paste one or more links (one per line) for batch download.")
            return
        }
        repository.enqueueUrls(
            urls = targets,
            quality = state.selectedQuality,
            watermarkFree = state.watermarkFree
        )
        inputState.update { it.copy(batchInput = "") }
        showMessage("Batch started: ${targets.size} links queued")
    }

    fun handleIncomingSharedText(sharedText: String) {
        val urls = MediaLinkResolver.extractUrlsFromText(sharedText)
        if (urls.size > 1) {
            inputState.update {
                it.copy(
                    isBatchMode = true,
                    batchInput = urls.joinToString("\n")
                )
            }
            showMessage("${urls.size} shared links ready in Batch Queue.")
        } else if (urls.size == 1) {
            inputState.update {
                it.copy(
                    isBatchMode = false,
                    urlInput = urls.first()
                )
            }
            viewModelScope.launch {
                val settings = settingsRepo.settingsFlow.first()
                repository.enqueueUrls(
                    urls = urls,
                    quality = settings.defaultQuality,
                    watermarkFree = settings.watermarkFreeDefault
                )
                inputState.update { it.copy(urlInput = "") }
                showMessage("Shared link added to high-speed queue.")
            }
        }
    }

    fun retryTask(taskId: String) = repository.retryTask(taskId)

    fun cancelTask(taskId: String) = repository.cancelTask(taskId)

    fun clearFinishedTasks() = repository.clearFinishedTasks()

    fun updateHistorySearch(query: String) {
        inputState.update { it.copy(historySearchQuery = query) }
    }

    fun setHistoryMediaFilter(type: MediaType?) {
        inputState.update { it.copy(historyMediaFilter = type) }
    }

    fun setHistoryPlatformFilter(platform: SocialPlatform?) {
        inputState.update { it.copy(historyPlatformFilter = platform) }
    }

    fun setHistorySortOrder(order: HistorySortOrder) {
        inputState.update { it.copy(historySortOrder = order) }
    }

    fun toggleHistorySelection(id: String) {
        inputState.update { state ->
            val updated = state.selectedHistoryIds.toMutableSet()
            if (!updated.add(id)) updated.remove(id)
            state.copy(selectedHistoryIds = updated)
        }
    }

    fun clearHistorySelection() {
        inputState.update { it.copy(selectedHistoryIds = emptySet()) }
    }

    fun selectAllFilteredHistory() {
        val ids = uiState.value.filteredHistory.map { it.id }.toSet()
        inputState.update { it.copy(selectedHistoryIds = ids) }
    }

    fun deleteHistoryItem(item: DownloadedMediaEntity, deleteFile: Boolean = true) {
        viewModelScope.launch {
            repository.deleteHistoryItems(listOf(item), deleteFile)
            inputState.update { state ->
                state.copy(selectedHistoryIds = state.selectedHistoryIds - item.id)
            }
            showMessage("Removed from vault")
        }
    }

    fun deleteSelectedHistory(deleteFiles: Boolean = true) {
        val selected = uiState.value.selectedHistoryIds
        if (selected.isEmpty()) return
        val items = uiState.value.allHistory.filter { it.id in selected }
        viewModelScope.launch {
            repository.deleteHistoryItems(items, deleteFiles)
            inputState.update { it.copy(selectedHistoryIds = emptySet()) }
            showMessage("Deleted ${items.size} item${if (items.size > 1) "s" else ""}")
        }
    }

    fun exportItemToGallery(item: DownloadedMediaEntity) {
        viewModelScope.launch {
            val ok = repository.exportToGallery(item)
            showMessage(if (ok) "Saved to device Gallery" else "Already in Gallery or file unavailable")
        }
    }

    suspend fun getMediaById(id: String): DownloadedMediaEntity? = repository.getHistoryItem(id)

    // Settings mutations
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setParallelThreads(threads: Int) {
        viewModelScope.launch { settingsRepo.setParallelThreads(threads) }
    }

    fun setMaxConcurrentBatch(count: Int) {
        viewModelScope.launch { settingsRepo.setMaxConcurrentBatch(count) }
    }

    fun setDefaultQuality(quality: DownloadQuality) {
        viewModelScope.launch { settingsRepo.setDefaultQuality(quality) }
    }

    fun setWatermarkFreeDefault(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setWatermarkFreeDefault(enabled) }
    }

    fun setAutoSaveToGallery(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoSaveToGallery(enabled) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setWifiOnly(enabled) }
    }

    fun clearTempCache() {
        val freed = repository.clearTempCache()
        inputState.update { it.copy(cacheBytes = repository.getTempCacheBytes()) }
        showMessage("Cleared ${com.example.ui.util.FormatUtils.formatBytes(freed)} temp cache")
    }

    fun consumeSnackbar() {
        inputState.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(msg: String) {
        inputState.update { it.copy(snackbarMessage = msg) }
    }
}
