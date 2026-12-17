package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadedMediaEntity
import com.example.data.network.MediaLinkResolver
import com.example.domain.DownloadQuality
import com.example.domain.SocialPlatform
import com.example.ui.FluxVaultUiState
import com.example.ui.components.ActiveDownloadCard
import com.example.ui.components.HistoryMediaCard
import com.example.ui.components.PlatformPill
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.EmeraldStatus
import com.example.ui.util.FormatUtils

@Composable
fun DashboardScreen(
    uiState: FluxVaultUiState,
    onUrlInputChange: (String) -> Unit,
    onBatchInputChange: (String) -> Unit,
    onToggleBatchMode: (Boolean) -> Unit,
    onSelectQuality: (DownloadQuality) -> Unit,
    onToggleWatermarkFree: (Boolean) -> Unit,
    onStartSingleDownload: () -> Unit,
    onStartBatchDownload: () -> Unit,
    onRetryTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onClearFinishedTasks: () -> Unit,
    onOpenPlayer: (String) -> Unit,
    onShareItem: (DownloadedMediaEntity) -> Unit,
    onSaveItemToGallery: (DownloadedMediaEntity) -> Unit,
    onDeleteItem: (DownloadedMediaEntity) -> Unit,
    onNavigateToHistory: () -> Unit,
    onToggleThemeQuick: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPlatformTip by remember { mutableStateOf<SocialPlatform?>(null) }

    val supportedPlatforms = remember {
        SocialPlatform.entries.filter { it != SocialPlatform.DIRECT }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "FluxVault",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Watermark-free multi-thread media engine",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val nextTheme = if (uiState.settings.themeMode == AppThemeMode.DARK) {
                        AppThemeMode.LIGHT
                    } else {
                        AppThemeMode.DARK
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = { onToggleThemeQuick(nextTheme) },
                            modifier = Modifier.testTag("quick_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.settings.themeMode == AppThemeMode.LIGHT) {
                                    Icons.Default.DarkMode
                                } else {
                                    Icons.Default.LightMode
                                },
                                contentDescription = "Toggle dark or light mode",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Metrics Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        title = "Vault Saved",
                        value = "${uiState.allHistory.size}",
                        subtitle = FormatUtils.formatBytes(uiState.totalSavedBytes),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Engine Speed",
                        value = if (uiState.aggregateSpeedBytesPerSec > 0L) {
                            FormatUtils.formatSpeed(uiState.aggregateSpeedBytesPerSec)
                        } else {
                            "${uiState.settings.parallelThreads}x Ready"
                        },
                        subtitle = "${uiState.settings.maxConcurrentBatch}x batch slots",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Gallery Sync",
                        value = if (uiState.settings.autoSaveToGallery) "On" else "Vault",
                        subtitle = if (uiState.settings.autoSaveToGallery) "Auto-export" else "In-app only",
                        accent = EmeraldStatus,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Main Link & Batch Input Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                            )
                        )
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Mode Switcher: Single vs Batch
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !uiState.isBatchMode,
                                onClick = { onToggleBatchMode(false) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                icon = {
                                    Icon(
                                        Icons.Default.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("mode_single_button")
                            ) {
                                Text("Single Link")
                            }
                            SegmentedButton(
                                selected = uiState.isBatchMode,
                                onClick = { onToggleBatchMode(true) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                icon = {
                                    Icon(
                                        Icons.Default.DynamicFeed,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("mode_batch_button")
                            ) {
                                Text("Batch Queue")
                            }
                        }

                        AnimatedContent(
                            targetState = uiState.isBatchMode,
                            label = "input_mode_anim"
                        ) { batchMode ->
                            if (!batchMode) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = uiState.urlInput,
                                        onValueChange = onUrlInputChange,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("single_url_input"),
                                        placeholder = {
                                            Text(
                                                "Paste IG, X, TikTok, Pinterest, FB, YT, Reddit, Snap link…",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        singleLine = true,
                                        shape = MaterialTheme.shapes.medium,
                                        leadingIcon = {
                                            val detected = uiState.detectedPlatform
                                            if (detected != null) {
                                                Box(modifier = Modifier.padding(start = 8.dp)) {
                                                    PlatformPill(platform = detected, compact = true)
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Link,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        trailingIcon = {
                                            if (uiState.urlInput.isNotEmpty()) {
                                                IconButton(
                                                    onClick = { onUrlInputChange("") },
                                                    modifier = Modifier.testTag("clear_single_url")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Clear,
                                                        contentDescription = "Clear URL"
                                                    )
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                readClipboardText(context)?.let { clip ->
                                                    onUrlInputChange(clip)
                                                }
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("paste_single_button"),
                                            shape = MaterialTheme.shapes.medium
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentPaste,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Paste")
                                        }

                                        Button(
                                            onClick = onStartSingleDownload,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("download_single_button"),
                                            shape = MaterialTheme.shapes.medium,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Bolt,
                                                contentDescription = null,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Download Clean Media")
                                        }
                                    }
                                }
                            } else {
                                val detectedUrls = remember(uiState.batchInput) {
                                    MediaLinkResolver.extractUrlsFromText(uiState.batchInput)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = uiState.batchInput,
                                        onValueChange = onBatchInputChange,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("batch_urls_input"),
                                        placeholder = {
                                            Text("Paste multiple links (one per line) for parallel high-speed download…")
                                        },
                                        minLines = 3,
                                        maxLines = 6,
                                        shape = MaterialTheme.shapes.medium,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                        )
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${detectedUrls.size} link${if (detectedUrls.size == 1) "" else "s"} ready",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (uiState.batchInput.isNotBlank()) {
                                            TextButton(
                                                onClick = { onBatchInputChange("") },
                                                modifier = Modifier.testTag("clear_batch_button")
                                            ) {
                                                Text("Clear")
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                readClipboardText(context)?.let { clip ->
                                                    val next = if (uiState.batchInput.isBlank()) {
                                                        clip
                                                    } else {
                                                        "${uiState.batchInput.trimEnd()}\n$clip"
                                                    }
                                                    onBatchInputChange(next)
                                                }
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("paste_batch_button"),
                                            shape = MaterialTheme.shapes.medium
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentPaste,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Append")
                                        }

                                        Button(
                                            onClick = onStartBatchDownload,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("download_batch_button"),
                                            shape = MaterialTheme.shapes.medium
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DynamicFeed,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Start Batch (${detectedUrls.size.coerceAtLeast(1)})")
                                        }
                                    }
                                }
                            }
                        }

                        // Quality + Watermark-Free Options
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                FilterChip(
                                    selected = uiState.watermarkFree,
                                    onClick = { onToggleWatermarkFree(!uiState.watermarkFree) },
                                    label = { Text("No Watermark") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldStatus.copy(alpha = 0.18f),
                                        selectedLabelColor = EmeraldStatus,
                                        selectedLeadingIconColor = EmeraldStatus
                                    ),
                                    modifier = Modifier.testTag("watermark_free_chip")
                                )
                            }
                            items(DownloadQuality.entries) { quality ->
                                FilterChip(
                                    selected = uiState.selectedQuality == quality,
                                    onClick = { onSelectQuality(quality) },
                                    label = { Text(quality.badge) },
                                    modifier = Modifier.testTag("quality_chip_${quality.name}")
                                )
                            }
                        }
                    }
                }
            }

            // Supported Platforms Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Supported Platforms",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(supportedPlatforms) { platform ->
                            val isSelected = selectedPlatformTip == platform
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    platform.accentColor.copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) platform.accentColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .clickable {
                                        selectedPlatformTip = if (isSelected) null else platform
                                    }
                                    .testTag("platform_chip_${platform.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(platform.accentColor)
                                    )
                                    Text(
                                        text = platform.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedPlatformTip != null) {
                        selectedPlatformTip?.let { platform ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = platform.accentColor.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, platform.accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = platformHintText(platform),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Active Queue Section
            if (uiState.activeTasks.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Active Queue (${uiState.activeTasks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = onClearFinishedTasks,
                            modifier = Modifier.testTag("clear_finished_tasks")
                        ) {
                            Text("Clear Finished")
                        }
                    }
                }

                items(uiState.activeTasks, key = { it.id }) { task ->
                    ActiveDownloadCard(
                        task = task,
                        onRetry = { onRetryTask(task.id) },
                        onCancel = { onCancelTask(task.id) }
                    )
                }
            }

            // Recent Downloads Preview
            if (uiState.allHistory.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Saves",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = onNavigateToHistory,
                            modifier = Modifier.testTag("view_all_history_button")
                        ) {
                            Text("Open History")
                        }
                    }
                }

                items(uiState.allHistory.take(3), key = { "recent_${it.id}" }) { item ->
                    HistoryMediaCard(
                        item = item,
                        isSelectionMode = false,
                        isSelected = false,
                        onClick = { onOpenPlayer(item.id) },
                        onToggleSelect = {},
                        onShare = { onShareItem(item) },
                        onSaveToGallery = { onSaveItemToGallery(item) },
                        onDelete = { onDeleteItem(item) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val item = cm.primaryClip?.getItemAt(0) ?: return null
    return item.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
}

private fun platformHintText(platform: SocialPlatform): String = when (platform) {
    SocialPlatform.INSTAGRAM -> "Instagram Reels, Stories, IGTV & Carousel Photos: Share or copy any public link to save HD without overlays."
    SocialPlatform.X -> "X (Twitter) Videos & High-Res Photos: Extracts highest-bitrate MP4 streams directly from any public post."
    SocialPlatform.TIKTOK -> "TikTok No-Watermark Engine: Automatically removes the TikTok watermark and saves crisp HD MP4 or photo slides."
    SocialPlatform.PINTEREST -> "Pinterest Video Pins & Original Images: Upgrades pin thumbnails to full original resolution."
    SocialPlatform.FACEBOOK -> "Facebook Reels, Watch & Public Posts: Resolves HD/SD native MP4 streams and saves straight to Movies/FluxVault."
    SocialPlatform.YOUTUBE -> "YouTube Shorts & Videos: Choose 1080p, 720p, or 480p muxed MP4 streams for offline ExoPlayer playback."
    SocialPlatform.REDDIT -> "Reddit Videos, GIFs & i.redd.it Photos: Extracts direct fallback MP4 and full-res images from any subreddit link."
    SocialPlatform.SNAPCHAT -> "Snapchat Spotlight & Public Stories: Extracts clean MP4 clips and snaps without UI frames."
    SocialPlatform.DIRECT -> "Supports direct .mp4, .mov, .webm, .jpg, .png, and .webp media links."
}
