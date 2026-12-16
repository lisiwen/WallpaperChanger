package com.example.wallpaperchanger.ui.screens.home

import android.app.Activity
import android.content.Intent
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.engine.InstantWallpaperService
import com.example.wallpaperchanger.ui.components.OpenWithAppDialog
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: WallpaperViewModel,
    onNavigateToGroups: () -> Unit,
    onLocateWallpaper: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val config by viewModel.configState.collectAsState()
    val activeImageCount by viewModel.activeImageCount.collectAsState()

    val serviceClassName = InstantWallpaperService::class.java.name
    var hasStoragePerm by remember { mutableStateOf(true) }
    var isWallpaperActive by remember { mutableStateOf(true) }
    var isIgnoringBattery by remember { mutableStateOf(true) }
    var hasChangeWallpaperPerm by remember { mutableStateOf(true) }
    var hasPinShortcutPerm by remember { mutableStateOf(true) }
    var hasOverlayPerm by remember { mutableStateOf(true) }
    val isXiaomi = remember { StoragePermissionHelper.isXiaomiDevice() }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val s = StoragePermissionHelper.hasAllFilesAccess()
            val w = StoragePermissionHelper.isWallpaperServiceActive(context, serviceClassName)
            val b = StoragePermissionHelper.isIgnoringBatteryOptimizations(context)
            val c = StoragePermissionHelper.hasChangeWallpaperPermission(context)
            val p = StoragePermissionHelper.hasPinShortcutPermission(context)
            val o = StoragePermissionHelper.canDrawOverlays(context)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                hasStoragePerm = s
                isWallpaperActive = w
                isIgnoringBattery = b
                hasChangeWallpaperPerm = c
                hasPinShortcutPerm = p
                hasOverlayPerm = o
            }
        }
    }
    var showChangeWallpaperPermDialog by remember { mutableStateOf(false) }
    var liveWallpaperLaunchStartMs by remember { mutableLongStateOf(0L) }
    val liveWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val activeNow = StoragePermissionHelper.isWallpaperServiceActive(context, serviceClassName)
        isWallpaperActive = activeNow
        hasChangeWallpaperPerm = StoragePermissionHelper.hasChangeWallpaperPermission(context)
        if (result.resultCode != Activity.RESULT_OK &&
            !activeNow &&
            isXiaomi &&
            System.currentTimeMillis() - liveWallpaperLaunchStartMs < 600L
        ) {
            showChangeWallpaperPermDialog = true
        }
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var openWithTargetPath by remember { mutableStateOf<String?>(null) }

    var timerEnabled by remember(config.intervalMinutes) { mutableStateOf(config.intervalMinutes > 0) }
    var isHoursUnit by remember(config.intervalMinutes) {
        mutableStateOf(config.intervalMinutes >= 60 && config.intervalMinutes % 60 == 0)
    }
    var intervalInput by remember(config.intervalMinutes) {
        val initial = when {
            config.intervalMinutes <= 0 -> "30"
            config.intervalMinutes >= 60 && config.intervalMinutes % 60 == 0 ->
                (config.intervalMinutes / 60).toString()
            else -> config.intervalMinutes.toString()
        }
        mutableStateOf(initial)
    }
    var showUnitMenu by remember { mutableStateOf(false) }

    LaunchedEffect(config.intervalMinutes) {
        timerEnabled = config.intervalMinutes > 0
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasStoragePerm = StoragePermissionHelper.hasAllFilesAccess()
                isWallpaperActive = StoragePermissionHelper.isWallpaperServiceActive(
                    context,
                    serviceClassName
                )
                isIgnoringBattery = StoragePermissionHelper.isIgnoringBatteryOptimizations(context)
                hasChangeWallpaperPerm = StoragePermissionHelper.hasChangeWallpaperPermission(context)
                hasPinShortcutPerm = StoragePermissionHelper.hasPinShortcutPermission(context)
                hasOverlayPerm = StoragePermissionHelper.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun applyTimerSettings(enabled: Boolean, rawValue: String, hoursUnit: Boolean) {
        if (!enabled) {
            viewModel.updateIntervalMinutes(0)
            return
        }
        val num = rawValue.toIntOrNull()?.coerceAtLeast(1) ?: 30
        val mins = if (hoursUnit) num * 60 else num.coerceAtLeast(15)
        viewModel.updateIntervalMinutes(mins)
    }

    fun openWallpaperFile(path: String) {
        val preferred = ExternalAppOpener.getPreferredPackage(context)
        if (!preferred.isNullOrBlank()) {
            ExternalAppOpener.openWithRawFilePath(context, path, preferred)
        } else {
            openWithTargetPath = path
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = "瞬幕",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (config.isPaused) "自动轮播已暂停" else "零功耗事件驱动壁纸引擎",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (config.isPaused) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多选项")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("扫描全部文件夹") },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.rescanAllFolders()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("系统动态壁纸列表") },
                                onClick = {
                                    showOverflowMenu = false
                                    context.startActivity(
                                        StoragePermissionHelper.createLiveWallpaperChooserIntent()
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("所有文件访问权限") },
                                onClick = {
                                    showOverflowMenu = false
                                    context.startActivity(
                                        StoragePermissionHelper.createAllFilesAccessIntent(context)
                                    )
                                }
                            )
                            if (isXiaomi) {
                                DropdownMenuItem(
                                    text = { Text("澎湃 OS 自启动管理") },
                                    onClick = {
                                        showOverflowMenu = false
                                        val intent = StoragePermissionHelper.createMiuiAutoStartIntent(context)
                                            ?: StoragePermissionHelper.createAppDetailsSettingsIntent(context)
                                        context.startActivity(intent)
                                    }
                                )
                            }
                            if (!isIgnoringBattery) {
                                DropdownMenuItem(
                                    text = { Text("加入省电白名单") },
                                    onClick = {
                                        showOverflowMenu = false
                                        context.startActivity(
                                            StoragePermissionHelper.createIgnoreBatteryOptimizationsIntent(context)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (activeImageCount > 0) {
                        viewModel.switchToNextWallpaper()
                        Toast.makeText(context, "正在切换下一张壁纸", Toast.LENGTH_SHORT).show()
                    } else {
                        onNavigateToGroups()
                    }
                }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "立即切换下一张壁纸")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Hero Wallpaper Card
            val currentPath = config.currentWallpaperPath
            val hasCurrentImage = !currentPath.isNullOrBlank() && File(currentPath).exists()

            ElevatedCard(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = hasCurrentImage) {
                        if (currentPath != null) openWallpaperFile(currentPath)
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (hasCurrentImage) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(currentPath))
                                .crossfade(true)
                                .size(900)
                                .build(),
                            contentDescription = "当前壁纸",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top-right buttons: locate in gallery + choose another app
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { if (currentPath != null) onLocateWallpaper(currentPath) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = "在图库中定位当前壁纸",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { openWithTargetPath = currentPath },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "选择应用打开",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.78f)
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            val relTime = if (config.lastChangedTimestamp > 0L) {
                                DateUtils.getRelativeTimeSpanString(
                                    config.lastChangedTimestamp,
                                    System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS
                                ).toString()
                            } else {
                                "刚刚"
                            }
                            Column {
                                Surface(
                                    color = Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "最后设置 · $relTime",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = File(currentPath).name,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = currentPath,
                                    color = Color.White.copy(alpha = 0.76f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Wallpaper,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (activeImageCount == 0) {
                                    "尚未添加壁纸文件夹"
                                } else {
                                    "已就绪 $activeImageCount 张壁纸，点击右下角换图"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (activeImageCount == 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(onClick = onNavigateToGroups) {
                                    Text("去「壁纸相册」添加文件夹")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Strong Engine Alert & Prominent Missing Permissions Card
            if (!isWallpaperActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "动态壁纸引擎未运行 · 当前不会生效",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "必须将「瞬幕」设为系统动态壁纸，自动轮播、解锁换图和双击换图才会工作",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (!hasChangeWallpaperPerm) {
                                        showChangeWallpaperPermDialog = true
                                    } else {
                                        val pickerIntent = StoragePermissionHelper.createLiveWallpaperPickerIntent(
                                            context,
                                            serviceClassName
                                        )
                                        liveWallpaperLaunchStartMs = System.currentTimeMillis()
                                        runCatching {
                                            liveWallpaperLauncher.launch(pickerIntent)
                                        }.onFailure {
                                            context.startActivity(
                                                StoragePermissionHelper.createLiveWallpaperChooserIntent()
                                            )
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Wallpaper,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("一键启用动态壁纸", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        StoragePermissionHelper.createLiveWallpaperChooserIntent()
                                    )
                                }
                            ) {
                                Text("列表选择")
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "引擎运行中 · 静止 0fps · 共 $activeImageCount 张壁纸",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            val missingPermissions = buildList {
                if (!hasStoragePerm) {
                    add(
                        Triple(
                            "所有文件访问权限（必需）",
                            "未授权将无法扫描本地文件夹和读取原图",
                            { context.startActivity(StoragePermissionHelper.createAllFilesAccessIntent(context)) }
                        )
                    )
                }
                if (isXiaomi && !hasChangeWallpaperPerm) {
                    add(
                        Triple(
                            "更改壁纸权限（澎湃 OS）",
                            "未开启会导致「一键启用」被系统拦截无法直达",
                            { context.startActivity(StoragePermissionHelper.createMiuiPermissionEditorIntent(context)) }
                        )
                    )
                }
                if (isXiaomi && !hasPinShortcutPerm) {
                    add(
                        Triple(
                            "桌面快捷方式权限（澎湃 OS）",
                            "未开启会导致自定义应用图标和桌面快捷方式添加失败",
                            { context.startActivity(StoragePermissionHelper.createMiuiPermissionEditorIntent(context)) }
                        )
                    )
                }
                if (!hasOverlayPerm) {
                    add(
                        Triple(
                            "悬浮窗权限（显示在其他应用上层）",
                            "开启后桌面快捷方式弹窗可零闪屏顺滑弹出",
                            { context.startActivity(StoragePermissionHelper.createOverlayPermissionIntent(context)) }
                        )
                    )
                }
                if (!isIgnoringBattery) {
                    add(
                        Triple(
                            "忽略电池优化（后台保活）",
                            "防止系统后台杀进程导致定时轮播中断",
                            { context.startActivity(StoragePermissionHelper.createIgnoreBatteryOptimizationsIntent(context)) }
                        )
                    )
                }
            }

            if (missingPermissions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "有 ${missingPermissions.size} 项关键权限未开启",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        missingPermissions.forEachIndexed { index, (title, desc, action) ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = action,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("去开启", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Unified Compact Trigger Settings Card
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    TriggerSwitchRow(
                        icon = Icons.Default.Schedule,
                        title = "自动轮播壁纸",
                        subtitle = if (timerEnabled) {
                            "每 ${intervalInput.ifEmpty { "30" }} ${if (isHoursUnit) "小时" else "分钟"}自动切换"
                        } else {
                            "按固定间隔在后台自动轮播"
                        },
                        checked = timerEnabled,
                        onCheckedChange = { checked ->
                            timerEnabled = checked
                            applyTimerSettings(checked, intervalInput, isHoursUnit)
                        }
                    )

                    AnimatedVisibility(visible = timerEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 58.dp, end = 16.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "间隔",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BasicTextField(
                                value = intervalInput,
                                onValueChange = { value ->
                                    val filtered = value.filter { it.isDigit() }.take(4)
                                    intervalInput = filtered
                                    if (filtered.isNotEmpty()) {
                                        applyTimerSettings(true, filtered, isHoursUnit)
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(34.dp)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box {
                                OutlinedButton(
                                    onClick = { showUnitMenu = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        if (isHoursUnit) "小时" else "分钟",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showUnitMenu,
                                    onDismissRequest = { showUnitMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("分钟（最低15）") },
                                        onClick = {
                                            showUnitMenu = false
                                            isHoursUnit = false
                                            applyTimerSettings(true, intervalInput, false)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("小时") },
                                        onClick = {
                                            showUnitMenu = false
                                            isHoursUnit = true
                                            applyTimerSettings(true, intervalInput, true)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    TriggerSwitchRow(
                        icon = Icons.Default.LockOpen,
                        title = "解锁屏幕更改壁纸",
                        subtitle = "每次解锁进入桌面时切换下一张",
                        checked = config.changeOnUnlock,
                        onCheckedChange = { viewModel.updateChangeOnUnlock(it) }
                    )

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                    TriggerSwitchRow(
                        icon = Icons.Default.TouchApp,
                        title = "桌面双击空白处换图",
                        subtitle = "防误触检测，滑动桌面不触发",
                        checked = config.changeOnDoubleTap,
                        onCheckedChange = { viewModel.updateChangeOnDoubleTap(it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(64.dp))
        }
    }

    openWithTargetPath?.let { path ->
        OpenWithAppDialog(
            filePath = path,
            onDismiss = { openWithTargetPath = null }
        )
    }

    if (showChangeWallpaperPermDialog) {
        AlertDialog(
            onDismissRequest = { showChangeWallpaperPermDialog = false },
            title = { Text("需要开启「更改壁纸」权限") },
            text = {
                Text(
                    "小米澎湃 OS 默认拦截第三方应用直接拉起动态壁纸预览页。\n\n" +
                        "请点击「前往开启权限」，在应用权限中找到「更改壁纸」（或「设置壁纸」）并设为允许，即可一键直达；也可以先点击「从列表选择」手动启用。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showChangeWallpaperPermDialog = false
                        context.startActivity(
                            StoragePermissionHelper.createMiuiPermissionEditorIntent(context)
                        )
                    }
                ) {
                    Text("前往开启权限")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showChangeWallpaperPermDialog = false
                        context.startActivity(
                            StoragePermissionHelper.createLiveWallpaperChooserIntent()
                        )
                    }
                ) {
                    Text("从列表选择")
                }
            }
        )
    }
}

@Composable
private fun TriggerSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
