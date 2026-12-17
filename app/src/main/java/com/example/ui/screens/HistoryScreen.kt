package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DownloadedMediaEntity
import com.example.domain.MediaType
import com.example.domain.SocialPlatform
import com.example.ui.FluxVaultUiState
import com.example.ui.HistorySortOrder
import com.example.ui.components.HistoryMediaCard
import com.example.ui.util.FormatUtils

@Composable
fun HistoryScreen(
    uiState: FluxVaultUiState,
    onSearchChange: (String) -> Unit,
    onSelectMediaFilter: (MediaType?) -> Unit,
    onSelectPlatformFilter: (SocialPlatform?) -> Unit,
    onSelectSortOrder: (HistorySortOrder) -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: (Boolean) -> Unit,
    onOpenPlayer: (String) -> Unit,
    onShareItem: (DownloadedMediaEntity) -> Unit,
    onSaveItemToGallery: (DownloadedMediaEntity) -> Unit,
    onDeleteItem: (DownloadedMediaEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var itemPendingDelete by remember { mutableStateOf<DownloadedMediaEntity?>(null) }
    var batchDeleteDialogVisible by remember { mutableStateOf(false) }
    val isSelectionMode = uiState.selectedHistoryIds.isNotEmpty()

    val platforms = remember {
        SocialPlatform.entries.filter { it != SocialPlatform.DIRECT }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Header / Selection Contextual Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onClearSelection,
                            modifier = Modifier.testTag("clear_selection_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Exit selection")
                        }
                        Text(
                            text = "${uiState.selectedHistoryIds.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSelectAll,
                            modifier = Modifier.testTag("select_all_button")
                        ) {
                            Icon(Icons.Default.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(
                            onClick = { batchDeleteDialogVisible = true },
                            modifier = Modifier.testTag("delete_selected_button")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete selected",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                } else {
                    Column {
                        Text(
                            text = "Download History",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${uiState.allHistory.size} offline items • ${FormatUtils.formatBytes(uiState.totalSavedBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.filteredHistory.isNotEmpty()) {
                            IconButton(
                                onClick = { onToggleSelectItem(uiState.filteredHistory.first().id) },
                                modifier = Modifier.testTag("enter_selection_button")
                            ) {
                                Icon(
                                    Icons.Default.CheckBox,
                                    contentDescription = "Select items",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier.testTag("sort_history_button")
                            ) {
                                Icon(
                                    Icons.Default.Sort,
                                    contentDescription = "Sort downloads",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                HistorySortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (order == uiState.historySortOrder) {
                                                    "✓ ${order.label}"
                                                } else {
                                                    order.label
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSelectSortOrder(order)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search Input
            OutlinedTextField(
                value = uiState.historySearchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("history_search_input"),
                placeholder = { Text("Search saved videos & photos…") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (uiState.historySearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Type & Platform Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = uiState.historyMediaFilter == null,
                        onClick = { onSelectMediaFilter(null) },
                        label = { Text("All") },
                        modifier = Modifier.testTag("filter_type_all")
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.historyMediaFilter == MediaType.VIDEO,
                        onClick = {
                            onSelectMediaFilter(
                                if (uiState.historyMediaFilter == MediaType.VIDEO) null else MediaType.VIDEO
                            )
                        },
                        label = { Text("Videos") },
                        modifier = Modifier.testTag("filter_type_video")
                    )
                }
                item {
                    FilterChip(
                        selected = uiState.historyMediaFilter == MediaType.IMAGE,
                        onClick = {
                            onSelectMediaFilter(
                                if (uiState.historyMediaFilter == MediaType.IMAGE) null else MediaType.IMAGE
                            )
                        },
                        label = { Text("Photos") },
                        modifier = Modifier.testTag("filter_type_image")
                    )
                }
                items(platforms) { platform ->
                    val selected = uiState.historyPlatformFilter == platform
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onSelectPlatformFilter(if (selected) null else platform)
                        },
                        label = { Text(platform.displayName) },
                        modifier = Modifier.testTag("filter_platform_${platform.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.filteredHistory.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.size(width = 220.dp, height = 165.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_vault),
                                contentDescription = "Empty media vault illustration",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp))
                            )
                        }
                        Text(
                            text = if (uiState.allHistory.isEmpty()) {
                                stringResource(R.string.empty_history_title)
                            } else {
                                "No Matching Downloads"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (uiState.allHistory.isEmpty()) {
                                stringResource(R.string.empty_history_subtitle)
                            } else {
                                "Try clearing your search or platform filters."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.filteredHistory, key = { it.id }) { item ->
                        HistoryMediaCard(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = item.id in uiState.selectedHistoryIds,
                            onClick = { onOpenPlayer(item.id) },
                            onToggleSelect = { onToggleSelectItem(item.id) },
                            onShare = { onShareItem(item) },
                            onSaveToGallery = { onSaveItemToGallery(item) },
                            onDelete = { itemPendingDelete = item }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    itemPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            title = { Text("Remove Download?") },
            text = {
                Text("Delete \"${pending.title}\" from your offline history and device storage?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(pending, true)
                        itemPendingDelete = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (batchDeleteDialogVisible) {
        AlertDialog(
            onDismissRequest = { batchDeleteDialogVisible = false },
            title = { Text("Delete ${uiState.selectedHistoryIds.size} Items?") },
            text = { Text("These offline files will be removed from your history and device storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSelected(true)
                        batchDeleteDialogVisible = false
                    }
                ) {
                    Text("Delete All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { batchDeleteDialogVisible = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
