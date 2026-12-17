package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.DownloadQuality
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fluxvault_settings")

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val parallelThreads: Int = 4,
    val maxConcurrentBatch: Int = 2,
    val defaultQuality: DownloadQuality = DownloadQuality.ORIGINAL,
    val watermarkFreeDefault: Boolean = true,
    val autoSaveToGallery: Boolean = true,
    val wifiOnly: Boolean = false
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PARALLEL_THREADS = intPreferencesKey("parallel_threads")
        val MAX_CONCURRENT_BATCH = intPreferencesKey("max_concurrent_batch")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val WATERMARK_FREE = booleanPreferencesKey("watermark_free")
        val AUTO_SAVE_GALLERY = booleanPreferencesKey("auto_save_gallery")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.DARK,
            parallelThreads = (prefs[Keys.PARALLEL_THREADS] ?: 4).coerceIn(1, 8),
            maxConcurrentBatch = (prefs[Keys.MAX_CONCURRENT_BATCH] ?: 2).coerceIn(1, 4),
            defaultQuality = prefs[Keys.DEFAULT_QUALITY]?.let {
                runCatching { DownloadQuality.valueOf(it) }.getOrNull()
            } ?: DownloadQuality.ORIGINAL,
            watermarkFreeDefault = prefs[Keys.WATERMARK_FREE] ?: true,
            autoSaveToGallery = prefs[Keys.AUTO_SAVE_GALLERY] ?: true,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setParallelThreads(threads: Int) {
        context.dataStore.edit { it[Keys.PARALLEL_THREADS] = threads.coerceIn(1, 8) }
    }

    suspend fun setMaxConcurrentBatch(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT_BATCH] = count.coerceIn(1, 4) }
    }

    suspend fun setDefaultQuality(quality: DownloadQuality) {
        context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.name }
    }

    suspend fun setWatermarkFreeDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WATERMARK_FREE] = enabled }
    }

    suspend fun setAutoSaveToGallery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_GALLERY] = enabled }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }
}
