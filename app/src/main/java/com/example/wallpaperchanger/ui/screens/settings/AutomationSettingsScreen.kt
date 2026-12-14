package com.example.wallpaperchanger.ui.screens.settings

import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.core.storage.AppIconManager
import com.example.wallpaperchanger.core.storage.AppLauncherIcon
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.preferences.PlayMode
import com.example.wallpaperchanger.data.preferences.ThemeMode
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
import com.example.wallpaperchanger.engine.WallpaperFxEngine
import com.example.wallpaperchanger.shortcut.ShortcutActionType
import com.example.wallpaperchanger.shortcut.ShortcutHelper
import com.example.wallpaperchanger.ui.components.OpenWithAppDialog
import com.example.wallpaperchanger.ui.components.SquareImageCropDialog
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationSettingsScreen(
    viewModel: WallpaperViewModel
) {
    val context = LocalContext.current
    val config by viewModel.configState.collectAsState()
    val alarmRules by viewModel.scheduledAlarmRules.collectAsState()
    val folders by viewModel.allFolders.collectAsState()

    var showAddAlarmDialog by remember { mutableStateOf(false) }
    var showPickDefaultAppDialog by remember { mutableStateOf(false) }
    var showFxMatrixDialog by remember { mutableStateOf(false) }
    var preferredPkg by remember { mutableStateOf(ExternalAppOpener.getPreferredPackage(context)) }
    var currentLauncherIcon by remember { mutableStateOf(AppIconManager.getCurrentIcon(context)) }
    val scope = rememberCoroutineScope()
    val customAppIconPrefs = remember {
        context.getSharedPreferences("custom_app_icon_prefs", android.content.Context.MODE_PRIVATE)
    }
    var customAppIconPath by remember {
        mutableStateOf(customAppIconPrefs.getString("custom_app_icon_path", null))
    }
    var showCustomIconFilePicker by remember { mutableStateOf(false) }
    var customIconCropSource by remember { mutableStateOf<String?>(null) }
    var showShortcutPermDialog by remember { mutableStateOf(false) }

    val preferredAppLabel = remember(preferredPkg) {
        val pkg = preferredPkg ?: return@remember "未指定（点击选择）"
        try {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            "${context.packageManager.getApplicationLabel(info)}"
        } catch (_: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    val currentFolderPlayMode = PlayMode.entries.firstOrNull { it.name == config.folderPlayModeName }
        ?: PlayMode.SHUFFLE_NO_REPEAT
    val currentPlayMode = PlayMode.entries.firstOrNull { it.name == config.playModeName }
        ?: PlayMode.SHUFFLE_NO_REPEAT
    val currentScaleMode = WallpaperScaleMode.entries.firstOrNull { it.name == config.scaleModeName }
        ?: WallpaperScaleMode.FILL
    val currentThemeMode = ThemeMode.entries.firstOrNull { it.name == config.themeModeName }
        ?: ThemeMode.SYSTEM

    val metrics = context.resources.displayMetrics
    val displaySizeText = "${metrics.widthPixels} × ${metrics.heightPixels} px"

    var rescanEnabled by remember(config.autoRescanHours) {
        mutableStateOf(config.autoRescanHours > 0)
    }
    var rescanHoursInput by remember(config.autoRescanHours) {
        mutableStateOf((if (config.autoRescanHours > 0) config.autoRescanHours else 12).toString())
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = "设置与定时规则",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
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
            // 1. Scheduled Time & Weekday Multi-Folder Rules
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "定时切换壁纸（指定时间与相册）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "支持每天或自定义周几、固定时间点、多选壁纸文件夹",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddAlarmDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("添加", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (alarmRules.isEmpty()) {
                        Text(
                            text = "暂无定时切换规则，点击右上角添加",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        HorizontalDivider()
                        alarmRules.forEach { rule ->
                            val folderNames = rule.getFolderIds()
                                .mapNotNull { id -> folders.firstOrNull { it.id == id }?.displayName }
                                .joinToString("、")
                                .ifEmpty { "全部已启用相册" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${String.format("%02d:%02d", rule.hour, rule.minute)} · ${rule.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${formatDaysMask(rule.daysOfWeekMask)} · $folderNames",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteScheduledAlarmRule(rule) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "删除规则",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Switch(
                                    checked = rule.isEnabled,
                                    onCheckedChange = { viewModel.setScheduledAlarmRuleEnabled(rule, it) }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Theme Mode & Default External Viewer App
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "外观与默认看图应用",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = currentThemeMode == mode,
                                onClick = { viewModel.updateThemeMode(mode) },
                                label = {
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPickDefaultAppDialog = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "默认看图应用（传递原始路径）",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = preferredAppLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showPickDefaultAppDialog = true }) {
                            Text("选择", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "自定义应用图标",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppLauncherIcon.entries.forEach { icon ->
                                val isSelected = currentLauncherIcon == icon
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            AppIconManager.switchIcon(context, icon)
                                            currentLauncherIcon = icon
                                            viewModel.postMessage("已切换应用图标为「${icon.label}」")
                                        }
                                        .padding(4.dp)
                                ) {
                                    Image(
                                        painter = painterResource(icon.previewRes),
                                        contentDescription = icon.label,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = icon.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // 6th slot: Custom cropped photo icon
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (StoragePermissionHelper.hasAllFilesAccess()) {
                                            showCustomIconFilePicker = true
                                        } else {
                                            viewModel.postMessage("请先授予所有文件访问权限")
                                        }
                                    }
                                    .padding(4.dp)
                            ) {
                                val hasCustom = !customAppIconPath.isNullOrBlank() && File(customAppIconPath!!).exists()
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            width = if (hasCustom) 2.dp else 1.dp,
                                            color = if (hasCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (hasCustom) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(File(customAppIconPath!!))
                                                .size(140)
                                                .build(),
                                            contentDescription = "自定义图标",
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.AddPhotoAlternate,
                                            contentDescription = "自定义图标",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "自定义",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!customAppIconPath.isNullOrBlank() && File(customAppIconPath!!).exists()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (!StoragePermissionHelper.hasPinShortcutPermission(context)) {
                                            showShortcutPermDialog = true
                                        } else {
                                            scope.launch {
                                                val ok = ShortcutHelper.pinShortcut(
                                                    context = context,
                                                    actionType = ShortcutActionType.OPEN_APP,
                                                    customLabel = "瞬幕",
                                                    iconFilePath = customAppIconPath
                                                )
                                                viewModel.postMessage(
                                                    if (ok) "已请求添加自定义图标「瞬幕」到桌面" else "当前桌面不支持固定快捷方式"
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("生成自定义桌面图标", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                StoragePermissionHelper.createMiuiPermissionEditorIntent(context)
                                            )
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("快捷方式权限", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Transition Effects (40x5 = 200 combinations) & Two-Level Shuffle Strategy
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val selectedFxIds = remember(config.selectedFxIdsCsv) {
                        config.selectedFxIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
                    }
                    val selectedEaseIds = remember(config.selectedEaseIdsCsv) {
                        config.selectedEaseIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
                    }
                    val fxCount = if (selectedFxIds.isEmpty()) WallpaperFxEngine.PRESETS.size else selectedFxIds.size
                    val easeCount = if (selectedEaseIds.isEmpty()) WallpaperFxEngine.EASES.size else selectedEaseIds.size

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "动效组合库 (40×5 = 200种)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "当前池：${if (selectedFxIds.isEmpty()) "全部40种" else "${fxCount}种"}动效 × ${if (selectedEaseIds.isEmpty()) "全部5种" else "${easeCount}种"}缓动 = ${fxCount * easeCount}种随机",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showFxMatrixDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("多选搭配", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "过渡动画时长",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${String.format("%.1f", config.transitionDurationMs / 1000f)} 秒",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = config.transitionDurationMs.toFloat(),
                            onValueChange = { value ->
                                val rounded = (((value + 50f) / 100f).toInt() * 100).coerceIn(100, 10_000)
                                viewModel.updateFxSelection(selectedFxIds, selectedEaseIds, rounded)
                            },
                            valueRange = 100f..10_000f
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (currentFolderPlayMode == PlayMode.SHUFFLE_NO_REPEAT) {
                                    PlayMode.SEQUENTIAL
                                } else {
                                    PlayMode.SHUFFLE_NO_REPEAT
                                }
                                viewModel.updateFolderPlayMode(next)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. 文件夹切换顺序：${currentFolderPlayMode.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "开启为随机抽取文件夹；关闭则按列表顺序播完再切下一文件夹",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentFolderPlayMode == PlayMode.SHUFFLE_NO_REPEAT,
                            onCheckedChange = { checked ->
                                viewModel.updateFolderPlayMode(
                                    if (checked) PlayMode.SHUFFLE_NO_REPEAT else PlayMode.SEQUENTIAL
                                )
                            }
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (currentPlayMode == PlayMode.SHUFFLE_NO_REPEAT) {
                                    PlayMode.SEQUENTIAL
                                } else {
                                    PlayMode.SHUFFLE_NO_REPEAT
                                }
                                viewModel.updatePlayMode(next)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "2. 文件夹内图片顺序：${currentPlayMode.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "开启为文件夹内随机不重复；关闭则按文件名顺序切换",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = currentPlayMode == PlayMode.SHUFFLE_NO_REPEAT,
                            onCheckedChange = { checked ->
                                viewModel.updatePlayMode(
                                    if (checked) PlayMode.SHUFFLE_NO_REPEAT else PlayMode.SEQUENTIAL
                                )
                            }
                        )
                    }
                }
            }

            // 4. Image Position, Display, Dimming & Auto Rescan
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "画面适配、变暗与扫描",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = displaySizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ScaleModeOption(
                            label = "fill 铺满",
                            mode = WallpaperScaleMode.FILL,
                            selected = currentScaleMode == WallpaperScaleMode.FILL,
                            onClick = { viewModel.updateScaleMode(WallpaperScaleMode.FILL) }
                        )
                        ScaleModeOption(
                            label = "fit 适应",
                            mode = WallpaperScaleMode.FIT,
                            selected = currentScaleMode == WallpaperScaleMode.FIT,
                            onClick = { viewModel.updateScaleMode(WallpaperScaleMode.FIT) }
                        )
                        ScaleModeOption(
                            label = "stretch 拉伸",
                            mode = WallpaperScaleMode.STRETCH,
                            selected = currentScaleMode == WallpaperScaleMode.STRETCH,
                            onClick = { viewModel.updateScaleMode(WallpaperScaleMode.STRETCH) }
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateForcePortrait(!config.forcePortrait) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "强制竖屏模式",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = config.forcePortrait,
                            onCheckedChange = { viewModel.updateForcePortrait(it) }
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateGravityParallax(!config.gravityParallaxEnabled) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "重力感应视差（倾斜位移）",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "随手机倾斜平滑微移与倾角反馈，离开桌面自动休眠",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.gravityParallaxEnabled,
                            onCheckedChange = { viewModel.updateGravityParallax(it) }
                        )
                    }

                    HorizontalDivider()

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "变暗壁纸遮罩",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${config.dimPercent}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = config.dimPercent.toFloat(),
                            onValueChange = { viewModel.updateDimPercent(it.toInt()) },
                            valueRange = 0f..80f
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rescanEnabled,
                            onCheckedChange = { checked ->
                                rescanEnabled = checked
                                val h = rescanHoursInput.toIntOrNull()?.coerceAtLeast(1) ?: 12
                                viewModel.updateAutoRescanHours(if (checked) h else 0)
                            },
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("每隔", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.width(6.dp))
                        BasicTextField(
                            value = rescanHoursInput,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() }.take(3)
                                rescanHoursInput = filtered
                                if (rescanEnabled && filtered.isNotEmpty()) {
                                    viewModel.updateAutoRescanHours(filtered.toInt().coerceAtLeast(1))
                                }
                            },
                            enabled = rescanEnabled,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .width(50.dp)
                                .height(30.dp)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("小时自动重扫相册", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showPickDefaultAppDialog) {
        OpenWithAppDialog(
            filePath = null,
            saveOnly = true,
            onAppPicked = { app ->
                preferredPkg = app.packageName
                viewModel.postMessage("已将「${app.label}」设为默认看图应用")
            },
            onDismiss = { showPickDefaultAppDialog = false }
        )
    }

    if (showAddAlarmDialog) {
        AddScheduledAlarmRuleDialog(
            folders = folders,
            onDismiss = { showAddAlarmDialog = false },
            onConfirm = { name, hour, minute, mask, selectedFolderIds ->
                viewModel.addScheduledAlarmRule(name, hour, minute, mask, selectedFolderIds)
                showAddAlarmDialog = false
            }
        )
    }

    if (showFxMatrixDialog) {
        FxMatrixPickerDialog(
            initialFxIdsCsv = config.selectedFxIdsCsv,
            initialEaseIdsCsv = config.selectedEaseIdsCsv,
            durationMs = config.transitionDurationMs,
            onDismiss = { showFxMatrixDialog = false },
            onSave = { fxIds, easeIds ->
                viewModel.updateFxSelection(fxIds, easeIds, config.transitionDurationMs)
                showFxMatrixDialog = false
            }
        )
    }

    if (showCustomIconFilePicker) {
        SettingsLocalImagePickerDialog(
            onDismiss = { showCustomIconFilePicker = false },
            onSelectFile = { filePath ->
                showCustomIconFilePicker = false
                customIconCropSource = filePath
            }
        )
    }

    customIconCropSource?.let { srcPath ->
        SquareImageCropDialog(
            sourceFilePath = srcPath,
            onDismiss = { customIconCropSource = null },
            onCropped = { croppedPath ->
                customAppIconPath = croppedPath
                customAppIconPrefs.edit().putString("custom_app_icon_path", croppedPath).apply()
                customIconCropSource = null
                if (!StoragePermissionHelper.hasPinShortcutPermission(context)) {
                    showShortcutPermDialog = true
                } else {
                    scope.launch {
                        val ok = ShortcutHelper.pinShortcut(
                            context = context,
                            actionType = ShortcutActionType.OPEN_APP,
                            customLabel = "瞬幕",
                            iconFilePath = croppedPath
                        )
                        viewModel.postMessage(
                            if (ok) "已更新自定义图标并请求生成「瞬幕」桌面图标" else "已保存自定义图标预览"
                        )
                    }
                }
            }
        )
    }

    if (showShortcutPermDialog) {
        AlertDialog(
            onDismissRequest = { showShortcutPermDialog = false },
            title = { Text("需要开启「桌面快捷方式」权限") },
            text = {
                Text(
                    "自定义图片已保存。由于 Android 系统限制，自定义照片无法直接替换原应用图标，需通过生成自定义图标的「瞬幕」桌面快捷方式实现。\n\n" +
                        "当前小米澎湃 OS 拦截了桌面快捷方式创建，请点击「前往开启权限」，开启「桌面快捷方式」后即可生成。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showShortcutPermDialog = false
                        context.startActivity(
                            StoragePermissionHelper.createMiuiPermissionEditorIntent(context)
                        )
                    }
                ) {
                    Text("前往开启权限")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShortcutPermDialog = false }) {
                    Text("暂不开启")
                }
            }
        )
    }
}

@Composable
private fun SettingsLocalImagePickerDialog(
    onDismiss: () -> Unit,
    onSelectFile: (String) -> Unit
) {
    val context = LocalContext.current
    val rootPath = remember { FolderScanner.getExternalStorageRoot().absolutePath }
    var currentPath by remember { mutableStateOf("$rootPath/Pictures".takeIf { File(it).exists() } ?: rootPath) }
    var subDirs by remember { mutableStateOf<List<File>>(emptyList()) }
    var images by remember { mutableStateOf<List<File>>(emptyList()) }

    androidx.compose.runtime.LaunchedEffect(currentPath) {
        val (dirs, imgs) = withContext(Dispatchers.IO) {
            val d = FolderScanner.listSubdirectories(currentPath)
            val i = (File(currentPath).listFiles() ?: emptyArray())
                .filter { FolderScanner.isSupportedImage(it) }
                .sortedBy { it.name.lowercase() }
            d to i
        }
        subDirs = dirs
        images = imgs
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.80f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val parent = File(currentPath).parentFile
                    val canUp = currentPath != rootPath && parent != null && parent.canRead()
                    IconButton(
                        enabled = canUp,
                        onClick = { if (parent != null) currentPath = parent.absolutePath }
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "上级")
                    }
                    Text(
                        text = File(currentPath).name.ifEmpty { "选择自定义图标图片" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (subDirs.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.weight(0.35f)) {
                            items(subDirs, key = { it.absolutePath }) { dir ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { currentPath = dir.absolutePath }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                    if (images.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.weight(0.65f),
                            contentPadding = PaddingValues(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(images, key = { it.absolutePath }) { file ->
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(file).size(280).build(),
                                    contentDescription = file.name,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectFile(file.absolutePath) }
                                )
                            }
                        }
                    } else if (subDirs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("此目录无图片", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("取消")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FxMatrixPickerDialog(
    initialFxIdsCsv: String,
    initialEaseIdsCsv: String,
    durationMs: Int,
    onDismiss: () -> Unit,
    onSave: (List<Int>, List<Int>) -> Unit
) {
    val selectedFx = remember {
        mutableStateMapOf<Int, Boolean>().apply {
            initialFxIdsCsv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .forEach { put(it, true) }
        }
    }
    val selectedEases = remember {
        mutableStateMapOf<Int, Boolean>().apply {
            initialEaseIdsCsv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .forEach { put(it, true) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.84f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(
                        text = "自定义动效组合 (40×5 = 200种)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "未勾选表示全随机；勾选多个则从已选组合中随机播放（时长 ${durationMs}ms）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Easing curves multi-select
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "缓动曲线（${selectedEases.count { it.value }}/${WallpaperFxEngine.EASES.size}）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = {
                            WallpaperFxEngine.EASES.forEach { selectedEases[it.id] = true }
                        }) {
                            Text("全选", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { selectedEases.clear() }) {
                            Text("全部随机", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WallpaperFxEngine.EASES.forEach { ease ->
                        val isChecked = selectedEases[ease.id] == true
                        FilterChip(
                            selected = isChecked,
                            onClick = { selectedEases[ease.id] = !isChecked },
                            label = {
                                Text(
                                    ease.name.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                HorizontalDivider()

                // 40 Presets 2-column grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "遮罩动效（${selectedFx.count { it.value }}/${WallpaperFxEngine.PRESETS.size}）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        TextButton(onClick = {
                            WallpaperFxEngine.PRESETS.forEach { selectedFx[it.id] = true }
                        }) {
                            Text("全选", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { selectedFx.clear() }) {
                            Text("取消全选(全随机)", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(WallpaperFxEngine.PRESETS, key = { it.id }) { preset ->
                        val isChecked = selectedFx[preset.id] == true
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = if (isChecked) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedFx[preset.id] = !isChecked }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { selectedFx[preset.id] = it },
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${preset.id + 1}. ${preset.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("取消")
                    }
                    androidx.compose.material3.Button(
                        onClick = {
                            val fxList = selectedFx.filterValues { it }.keys.toList()
                            val easeList = selectedEases.filterValues { it }.keys.toList()
                            onSave(fxList, easeList)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("保存组合")
                    }
                }
            }
        }
    }
}

private fun formatDaysMask(mask: Int): String {
    if (mask == ScheduledAlarmRuleEntity.ALL_DAYS_MASK) return "每天"
    val labels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val selected = labels.filterIndexed { index, _ -> (mask and (1 shl index)) != 0 }
    return if (selected.isEmpty()) "未选日期" else selected.joinToString(" ")
}

@Composable
private fun ScaleModeOption(
    label: String,
    mode: WallpaperScaleMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 34.dp, height = 52.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            when (mode) {
                WallpaperScaleMode.FILL -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.55f else 0.25f),
                            RoundedCornerShape(3.dp)
                        )
                )

                WallpaperScaleMode.FIT -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.55f else 0.25f),
                            RoundedCornerShape(2.dp)
                        )
                )

                WallpaperScaleMode.STRETCH -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = if (selected) 0.55f else 0.25f),
                            RoundedCornerShape(3.dp)
                        )
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        RadioButton(selected = selected, onClick = onClick, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun AddScheduledAlarmRuleDialog(
    folders: List<WallpaperFolderEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Int, Int, List<Long>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var hourText by remember { mutableStateOf("08") }
    var minuteText by remember { mutableStateOf("00") }
    var daysMask by remember { mutableIntStateOf(ScheduledAlarmRuleEntity.ALL_DAYS_MASK) }
    val selectedFolders = remember { mutableStateMapOf<Long, Boolean>() }

    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "新建定时切换规则",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称（如：白天办公）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("触发时间：", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.width(6.dp))
                    BasicTextField(
                        value = hourText,
                        onValueChange = { raw ->
                            hourText = raw.filter { it.isDigit() }.take(2)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .width(48.dp)
                            .height(34.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .padding(vertical = 7.dp)
                    )
                    Text(" : ", fontWeight = FontWeight.Bold)
                    BasicTextField(
                        value = minuteText,
                        onValueChange = { raw ->
                            minuteText = raw.filter { it.isDigit() }.take(2)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .width(48.dp)
                            .height(34.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .padding(vertical = 7.dp)
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("重复周期：", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = {
                            daysMask = ScheduledAlarmRuleEntity.ALL_DAYS_MASK
                        }) {
                            Text("每天", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dayLabels.forEachIndexed { idx, label ->
                            val isSelected = (daysMask and (1 shl idx)) != 0
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    daysMask = daysMask xor (1 shl idx)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Text("选择壁纸文件夹（可多选，不选则用全部）：", style = MaterialTheme.typography.labelMedium)
                LazyColumn(modifier = Modifier.height(140.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        val checked = selectedFolders[folder.id] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFolders[folder.id] = !checked }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedFolders[folder.id] = it },
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${folder.displayName} (${folder.imageCount}张)",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = daysMask != 0,
                onClick = {
                    val h = (hourText.toIntOrNull() ?: 8).coerceIn(0, 23)
                    val m = (minuteText.toIntOrNull() ?: 0).coerceIn(0, 59)
                    val chosenIds = selectedFolders.filterValues { it }.keys.toList()
                    onConfirm(name, h, m, daysMask, chosenIds)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
