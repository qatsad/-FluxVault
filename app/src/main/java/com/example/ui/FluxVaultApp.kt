package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.DownloadedMediaEntity
import com.example.domain.DownloadStatus
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MediaPlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FluxVaultTheme
import java.io.File

sealed class AppRoute(val route: String) {
    data object Dashboard : AppRoute("dashboard")
    data object History : AppRoute("history")
    data object Settings : AppRoute("settings")
    data object Player : AppRoute("player/{mediaId}") {
        fun createRoute(mediaId: String) = "player/$mediaId"
    }
}

private data class NavTabItem(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun FluxVaultApp(viewModel: FluxVaultViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isPlayerRoute = currentDestination?.route?.startsWith("player/") == true

    val activeRunningCount = uiState.activeTasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.RESOLVING ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.SAVING_TO_GALLERY
    }

    val tabs = remember {
        listOf(
            NavTabItem(
                route = AppRoute.Dashboard,
                label = "Dashboard",
                selectedIcon = Icons.Filled.Download,
                unselectedIcon = Icons.Outlined.Download,
                testTag = "nav_tab_dashboard"
            ),
            NavTabItem(
                route = AppRoute.History,
                label = "History",
                selectedIcon = Icons.Filled.Folder,
                unselectedIcon = Icons.Outlined.Folder,
                testTag = "nav_tab_history"
            ),
            NavTabItem(
                route = AppRoute.Settings,
                label = "Settings",
                selectedIcon = Icons.Filled.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_tab_settings"
            )
        )
    }

    val navigateTab: (AppRoute) -> Unit = { target ->
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    FluxVaultTheme(themeMode = uiState.settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp && !isPlayerRoute

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = if (isPlayerRoute) WindowInsets(0) else ScaffoldContentInsets(),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail && !isPlayerRoute) {
                        NavigationBar {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == tab.route.route
                                } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            activeCount = activeRunningCount,
                                            historyCount = uiState.allHistory.size
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == tab.route.route
                                } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            activeCount = activeRunningCount,
                                            historyCount = uiState.allHistory.size
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Dashboard.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(AppRoute.Dashboard.route) {
                            DashboardScreen(
                                uiState = uiState,
                                onUrlInputChange = viewModel::updateUrlInput,
                                onBatchInputChange = viewModel::updateBatchInput,
                                onToggleBatchMode = viewModel::toggleBatchMode,
                                onSelectQuality = viewModel::selectQuality,
                                onToggleWatermarkFree = viewModel::toggleWatermarkFree,
                                onStartSingleDownload = viewModel::startSingleDownload,
                                onStartBatchDownload = viewModel::startBatchDownload,
                                onRetryTask = viewModel::retryTask,
                                onCancelTask = viewModel::cancelTask,
                                onClearFinishedTasks = viewModel::clearFinishedTasks,
                                onOpenPlayer = { id ->
                                    navController.navigate(AppRoute.Player.createRoute(id))
                                },
                                onShareItem = { item -> shareMediaItem(context, item) },
                                onSaveItemToGallery = viewModel::exportItemToGallery,
                                onDeleteItem = { item -> viewModel.deleteHistoryItem(item, true) },
                                onNavigateToHistory = { navigateTab(AppRoute.History) },
                                onToggleThemeQuick = viewModel::setThemeMode
                            )
                        }

                        composable(AppRoute.History.route) {
                            HistoryScreen(
                                uiState = uiState,
                                onSearchChange = viewModel::updateHistorySearch,
                                onSelectMediaFilter = viewModel::setHistoryMediaFilter,
                                onSelectPlatformFilter = viewModel::setHistoryPlatformFilter,
                                onSelectSortOrder = viewModel::setHistorySortOrder,
                                onToggleSelectItem = viewModel::toggleHistorySelection,
                                onSelectAll = viewModel::selectAllFilteredHistory,
                                onClearSelection = viewModel::clearHistorySelection,
                                onDeleteSelected = viewModel::deleteSelectedHistory,
                                onOpenPlayer = { id ->
                                    navController.navigate(AppRoute.Player.createRoute(id))
                                },
                                onShareItem = { item -> shareMediaItem(context, item) },
                                onSaveItemToGallery = viewModel::exportItemToGallery,
                                onDeleteItem = viewModel::deleteHistoryItem
                            )
                        }

                        composable(AppRoute.Settings.route) {
                            SettingsScreen(
                                uiState = uiState,
                                onThemeModeChange = viewModel::setThemeMode,
                                onParallelThreadsChange = viewModel::setParallelThreads,
                                onConcurrentBatchChange = viewModel::setMaxConcurrentBatch,
                                onDefaultQualityChange = viewModel::setDefaultQuality,
                                onWatermarkFreeChange = viewModel::setWatermarkFreeDefault,
                                onAutoSaveGalleryChange = viewModel::setAutoSaveToGallery,
                                onWifiOnlyChange = viewModel::setWifiOnly,
                                onClearCache = viewModel::clearTempCache
                            )
                        }

                        composable(
                            route = AppRoute.Player.route,
                            arguments = listOf(navArgument("mediaId") { type = NavType.StringType })
                        ) { entry ->
                            val mediaId = entry.arguments?.getString("mediaId").orEmpty()
                            MediaPlayerScreen(
                                mediaId = mediaId,
                                loadMedia = viewModel::getMediaById,
                                onBack = { navController.popBackStack() },
                                onShare = { item -> shareMediaItem(context, item) },
                                onSaveToGallery = viewModel::exportItemToGallery
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScaffoldContentInsets(): WindowInsets {
    return androidx.compose.material3.ScaffoldDefaults.contentWindowInsets
}

@Composable
private fun TabIconWithBadge(
    tab: NavTabItem,
    selected: Boolean,
    activeCount: Int,
    historyCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    when {
        tab.route == AppRoute.Dashboard && activeCount > 0 -> {
            BadgedBox(badge = { Badge { Text("$activeCount") } }) {
                Icon(icon, contentDescription = tab.label)
            }
        }
        tab.route == AppRoute.History && historyCount > 0 -> {
            BadgedBox(badge = { Badge { Text("$historyCount") } }) {
                Icon(icon, contentDescription = tab.label)
            }
        }
        else -> Icon(icon, contentDescription = tab.label)
    }
}

private fun shareMediaItem(context: Context, item: DownloadedMediaEntity) {
    val shareUri = runCatching {
        val localPath = item.localFilePath
        if (!localPath.isNullOrBlank()) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(localPath)
            )
        } else {
            Uri.parse(item.playbackUri)
        }
    }.getOrNull() ?: return

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType
        putExtra(Intent.EXTRA_STREAM, shareUri)
        putExtra(Intent.EXTRA_TEXT, item.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share ${item.title}"))
}
