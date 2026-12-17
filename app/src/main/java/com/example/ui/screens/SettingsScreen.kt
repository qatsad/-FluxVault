package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DownloadQuality
import com.example.ui.FluxVaultUiState
import com.example.ui.theme.AppThemeMode
import com.example.ui.util.FormatUtils

@Composable
fun SettingsScreen(
    uiState: FluxVaultUiState,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onParallelThreadsChange: (Int) -> Unit,
    onConcurrentBatchChange: (Int) -> Unit,
    onDefaultQualityChange: (DownloadQuality) -> Unit,
    onWatermarkFreeChange: (Boolean) -> Unit,
    onAutoSaveGalleryChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Engine & Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Customize dark mode, multi-thread speed, and gallery sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance Card
            item {
                SettingsSectionCard(title = "Appearance") {
                    Text(
                        text = "Theme Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = uiState.settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = AppThemeMode.entries.size
                                ),
                                modifier = Modifier.testTag("theme_mode_${mode.name}")
                            ) {
                                Text(mode.label)
                            }
                        }
                    }
                }
            }

            // High-Speed Download Engine
            item {
                SettingsSectionCard(title = "High-Speed Algorithm") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Parallel Segment Threads",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Splits files into parallel HTTP Range chunks for max bandwidth",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val threadOptions = listOf(1, 2, 4, 8)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        threadOptions.forEachIndexed { idx, count ->
                            SegmentedButton(
                                selected = uiState.settings.parallelThreads == count,
                                onClick = { onParallelThreadsChange(count) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = threadOptions.size
                                ),
                                modifier = Modifier.testTag("threads_$count")
                            ) {
                                Text("${count}x")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Concurrent Batch Slots",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Number of batch links downloaded simultaneously",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val batchOptions = listOf(1, 2, 3, 4)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        batchOptions.forEachIndexed { idx, count ->
                            SegmentedButton(
                                selected = uiState.settings.maxConcurrentBatch == count,
                                onClick = { onConcurrentBatchChange(count) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = batchOptions.size
                                ),
                                modifier = Modifier.testTag("batch_slots_$count")
                            ) {
                                Text("$count")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Default Stream Quality",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DownloadQuality.entries) { quality ->
                            FilterChip(
                                selected = uiState.settings.defaultQuality == quality,
                                onClick = { onDefaultQualityChange(quality) },
                                label = { Text(quality.label) },
                                modifier = Modifier.testTag("default_quality_${quality.name}")
                            )
                        }
                    }
                }
            }

            // Preferences Switches
            item {
                SettingsSectionCard(title = "Media & Gallery") {
                    SettingsSwitchRow(
                        icon = Icons.Default.Verified,
                        title = "Watermark-Free Mode",
                        subtitle = "Prefer clean source streams without platform overlays",
                        checked = uiState.settings.watermarkFreeDefault,
                        onCheckedChange = onWatermarkFreeChange,
                        testTag = "switch_watermark_free"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsSwitchRow(
                        icon = Icons.Default.PhotoLibrary,
                        title = "Auto-Save to Gallery",
                        subtitle = "Export videos to Movies/FluxVault & photos to Pictures/FluxVault",
                        checked = uiState.settings.autoSaveToGallery,
                        onCheckedChange = onAutoSaveGalleryChange,
                        testTag = "switch_auto_gallery"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    SettingsSwitchRow(
                        icon = Icons.Default.Wifi,
                        title = "Wi-Fi Only Downloads",
                        subtitle = "Pause new downloads when on metered cellular data",
                        checked = uiState.settings.wifiOnly,
                        onCheckedChange = onWifiOnlyChange,
                        testTag = "switch_wifi_only"
                    )
                }
            }

            // Storage & Cache
            item {
                SettingsSectionCard(title = "Offline Vault Storage") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved Media: ${FormatUtils.formatBytes(uiState.totalSavedBytes)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Temporary Segment Cache: ${FormatUtils.formatBytes(uiState.cacheBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onClearCache,
                            modifier = Modifier.testTag("clear_cache_button")
                        ) {
                            Icon(
                                Icons.Default.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text("Clean Cache")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
