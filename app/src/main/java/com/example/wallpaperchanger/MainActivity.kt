package com.example.wallpaperchanger

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import com.example.wallpaperchanger.data.preferences.ThemeMode
import com.example.wallpaperchanger.ui.screens.browser.LocalFolderBrowserScreen
import com.example.wallpaperchanger.ui.screens.groups.GroupManagerScreen
import com.example.wallpaperchanger.ui.screens.home.HomeScreen
import com.example.wallpaperchanger.ui.screens.preview.FolderPreviewScreen
import com.example.wallpaperchanger.ui.screens.settings.AutomationSettingsScreen
import com.example.wallpaperchanger.ui.screens.settings.ParallaxEffectSettingsScreen
import com.example.wallpaperchanger.ui.screens.shortcuts.ShortcutCreatorScreen
import com.example.wallpaperchanger.ui.theme.WallpaperChangerTheme
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel

private sealed class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Home : TopTab("tab_home", "首页", Icons.Default.Home)
    data object Groups : TopTab("tab_groups", "分组图库", Icons.Default.FolderCopy)
    data object Automation : TopTab("tab_automation", "设置规则", Icons.Default.Tune)
    data object Shortcuts : TopTab("tab_shortcuts", "快捷方式", Icons.AutoMirrored.Filled.AddToHomeScreen)
}

class MainActivity : ComponentActivity() {

    private val requestedTabIndex = mutableIntStateOf(-1)
    private val locateWallpaperPath = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNavigationIntent(intent)
        setContent {
            val viewModel: WallpaperViewModel = viewModel()
            val config by viewModel.configState.collectAsState()
            val themeMode = ThemeMode.entries.firstOrNull { it.name == config.themeModeName }
                ?: ThemeMode.SYSTEM
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            WallpaperChangerTheme(darkTheme = isDark) {
                WallpaperChangerApp(
                    viewModel = viewModel,
                    requestedTabIndex = requestedTabIndex.intValue,
                    locateWallpaperPath = locateWallpaperPath.value,
                    onConsumeRequestedTab = { requestedTabIndex.intValue = -1 },
                    onConsumeLocatePath = { locateWallpaperPath.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        if (intent == null) return
        val tab = intent.getIntExtra(EXTRA_INITIAL_TAB, -1)
        if (tab in 0..3) {
            requestedTabIndex.intValue = tab
            intent.removeExtra(EXTRA_INITIAL_TAB)
        }
        val locatePath = intent.getStringExtra(EXTRA_LOCATE_WALLPAPER_PATH)
        if (!locatePath.isNullOrBlank()) {
            locateWallpaperPath.value = locatePath
            intent.removeExtra(EXTRA_LOCATE_WALLPAPER_PATH)
        }
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_LOCATE_WALLPAPER_PATH = "extra_locate_wallpaper_path"
    }
}

@Composable
private fun WallpaperChangerApp(
    viewModel: WallpaperViewModel,
    requestedTabIndex: Int,
    locateWallpaperPath: String?,
    onConsumeRequestedTab: () -> Unit,
    onConsumeLocatePath: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage by viewModel.statusMessage.collectAsState()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val topTabs = remember {
        listOf(TopTab.Home, TopTab.Groups, TopTab.Automation, TopTab.Shortcuts)
    }
    val tabCount = topTabs.size
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { tabCount }
    )
    val currentTabIndex = pagerState.targetPage
    val coroutineScope = rememberCoroutineScope()
    val tabJobHolder = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }

    fun scrollToCircularTab(targetIndex: Int) {
        val safeTarget = ((targetIndex % tabCount) + tabCount) % tabCount
        tabJobHolder[0]?.cancel()
        tabJobHolder[0] = coroutineScope.launch {
            if (pagerState.isScrollInProgress) {
                pagerState.scrollToPage(safeTarget)
            } else if (safeTarget != pagerState.currentPage) {
                pagerState.animateScrollToPage(safeTarget)
            }
        }
    }

    fun navigateToLocateWallpaper(path: String) {
        coroutineScope.launch {
            val res = viewModel.locateWallpaper(path)
            if (res != null) {
                scrollToCircularTab(1)
                val encoded = Uri.encode(res.targetFilePath)
                navController.navigate("folder_preview/${res.folderId}?targetPath=$encoded&initialIndex=${res.estimatedIndex}") {
                    launchSingleTop = true
                }
            } else {
                viewModel.postMessage("未在已导入图库中找到该壁纸所在文件夹")
            }
        }
    }

    LaunchedEffect(locateWallpaperPath) {
        if (!locateWallpaperPath.isNullOrBlank()) {
            val path = locateWallpaperPath
            onConsumeLocatePath()
            navigateToLocateWallpaper(path)
        }
    }

    LaunchedEffect(requestedTabIndex) {
        if (requestedTabIndex in 0 until tabCount) {
            scrollToCircularTab(requestedTabIndex)
            onConsumeRequestedTab()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "main_tabs",
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable("main_tabs") {
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        PrimaryTabRow(selectedTabIndex = currentTabIndex) {
                            topTabs.forEachIndexed { index, tab ->
                                val selected = currentTabIndex == index
                                Tab(
                                    selected = selected,
                                    onClick = { scrollToCircularTab(index) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        key = { topTabs[it].route },
                        modifier = Modifier.weight(1f)
                    ) { page ->
                        when (topTabs[page]) {
                            TopTab.Home -> HomeScreen(
                                viewModel = viewModel,
                                onNavigateToGroups = { scrollToCircularTab(1) },
                                onLocateWallpaper = { path -> navigateToLocateWallpaper(path) }
                            )

                            TopTab.Groups -> GroupManagerScreen(
                                viewModel = viewModel,
                                onAddFolders = {
                                    navController.navigate("folder_browser")
                                },
                                onOpenFolderPreview = { folder ->
                                    navController.navigate("folder_preview/${folder.id}")
                                }
                            )

                            TopTab.Automation -> AutomationSettingsScreen(
                                viewModel = viewModel,
                                onOpenParallaxSettings = {
                                    navController.navigate("parallax_3d_settings/0")
                                },
                                onOpenDockSettings = {
                                    navController.navigate("parallax_3d_settings/1")
                                }
                            )

                            TopTab.Shortcuts -> ShortcutCreatorScreen(
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }

            composable(route = "folder_browser") {
                LocalFolderBrowserScreen(
                    targetGroupName = "壁纸相册",
                    onBack = { navController.popBackStack() },
                    onConfirmSelection = { selectedPaths ->
                        viewModel.importFoldersToDefault(selectedPaths)
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = "folder_preview/{folderId}?targetPath={targetPath}&initialIndex={initialIndex}",
                arguments = listOf(
                    navArgument("folderId") { type = NavType.LongType },
                    navArgument("targetPath") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("initialIndex") {
                        type = NavType.IntType
                        defaultValue = 0
                    }
                )
            ) { entry ->
                val folderId = entry.arguments?.getLong("folderId") ?: -1L
                val targetPath = entry.arguments?.getString("targetPath")
                val initialIndex = entry.arguments?.getInt("initialIndex") ?: 0
                FolderPreviewScreen(
                    folderId = folderId,
                    targetImagePath = targetPath,
                    initialIndex = initialIndex,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(route = "parallax_3d_settings/{tab}") { backStackEntry ->
                val tab = backStackEntry.arguments?.getString("tab")?.toIntOrNull() ?: 0
                ParallaxEffectSettingsScreen(
                    initialTab = tab,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
