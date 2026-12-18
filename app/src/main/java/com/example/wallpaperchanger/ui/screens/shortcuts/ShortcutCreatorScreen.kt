package com.example.wallpaperchanger.ui.screens.shortcuts

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.shortcut.PresetIconStore
import com.example.wallpaperchanger.shortcut.ShortcutActionType
import com.example.wallpaperchanger.shortcut.ShortcutHelper
import com.example.wallpaperchanger.ui.components.SquareImageCropDialog
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel
import com.example.wallpaperchanger.widget.SingleWidgetConfig
import com.example.wallpaperchanger.widget.SingleWidgetConfigStore
import com.example.wallpaperchanger.widget.WallpaperSingleWidgetProvider
import com.example.wallpaperchanger.widget.WidgetAppearanceMode
import com.example.wallpaperchanger.widget.WidgetPinReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class CreatorTargetMode(val label: String) {
    SHORTCUT("桌面快捷方式"),
    SINGLE_WIDGET("单格小部件 1×1")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShortcutCreatorScreen(
    viewModel: WallpaperViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folders by viewModel.allFolders.collectAsState()

    var selectedType by remember { mutableStateOf(ShortcutActionType.NEXT_WALLPAPER) }
    var customLabel by remember { mutableStateOf(ShortcutActionType.NEXT_WALLPAPER.defaultTitle) }
    var selectedFolderId by remember { mutableStateOf(-1L) }
    var showFolderDropdown by remember { mutableStateOf(false) }

    var selectedIconPath by remember { mutableStateOf<String?>(null) }
    var targetMode by remember { mutableStateOf(CreatorTargetMode.SHORTCUT) }
    val isWidgetMode = targetMode == CreatorTargetMode.SINGLE_WIDGET
    var invisibleWidget by remember { mutableStateOf(false) }
    var widgetIconSizeDp by remember { mutableIntStateOf(56) }
    var widgetCornerRadiusDp by remember { mutableIntStateOf(14) }
    var showWidgetLabelShadow by remember { mutableStateOf(false) }
    var awaitingWidgetPinIds by remember { mutableStateOf<Set<Int>?>(null) }
    var showIconPresetDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var showLocalImagePicker by remember { mutableStateOf(false) }
    var cropSourcePath by remember { mutableStateOf<String?>(null) }
    var presetRefreshToken by remember { mutableIntStateOf(0) }

    val previewBitmap = remember(selectedIconPath) {
        selectedIconPath?.let { BitmapDecoder.decodeSquareShortcutIcon(it, 192) }
    }

    LaunchedEffect(folders) {
        if (selectedFolderId <= 0L && folders.isNotEmpty()) {
            selectedFolderId = folders.first().id
        }
    }

    DisposableEffect(context, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == WidgetPinReceiver.ACTION_WIDGET_PINNED) {
                    awaitingWidgetPinIds = null
                    viewModel.postMessage("1×1 小部件已成功添加到桌面")
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WidgetPinReceiver.ACTION_WIDGET_PINNED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val beforeIds = awaitingWidgetPinIds
                if (beforeIds != null) {
                    val mgr = AppWidgetManager.getInstance(context)
                    val provider = ComponentName(context, WallpaperSingleWidgetProvider::class.java)
                    val currentIds = mgr.getAppWidgetIds(provider).toList()
                    val newlyAdded = currentIds.filter { it !in beforeIds }
                    if (newlyAdded.isNotEmpty()) {
                        val pending = SingleWidgetConfigStore.consumePendingPinConfig(context)
                        for (newId in newlyAdded) {
                            if (pending != null && !SingleWidgetConfigStore.hasConfig(context, newId)) {
                                SingleWidgetConfigStore.saveConfig(context, newId, pending)
                            }
                            WallpaperSingleWidgetProvider.updateSingleWidget(context, mgr, newId)
                        }
                        awaitingWidgetPinIds = null
                        viewModel.postMessage("1×1 小部件已成功添加到桌面")
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = "快捷方式与小部件",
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Pin target type selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CreatorTargetMode.entries.forEach { mode ->
                        FilterChip(
                            selected = targetMode == mode,
                            onClick = { targetMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!StoragePermissionHelper.canDrawOverlays(context)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "建议开启「悬浮窗权限」以使用无闪烁桌面直出弹窗",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    StoragePermissionHelper.createAppDetailsSettingsIntent(context)
                                )
                            }) {
                                Text("应用权限", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = {
                                context.startActivity(
                                    StoragePermissionHelper.createOverlayPermissionIntent(context)
                                )
                            }) {
                                Text("去开启", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (targetMode == CreatorTargetMode.SHORTCUT || targetMode == CreatorTargetMode.SINGLE_WIDGET) {
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "选择快捷方式动作",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    val options = listOf(
                        ShortcutActionType.NEXT_WALLPAPER to "静默切换下一张壁纸",
                        ShortcutActionType.PREVIOUS_WALLPAPER to "返回上一张看过的壁纸",
                        ShortcutActionType.PICK_WALLPAPER to "弹出缩略图浮窗任选壁纸",
                        ShortcutActionType.NEXT_FOLDER to "切换到下一个相册文件夹",
                        ShortcutActionType.SWITCH_FOLDER to "直达指定相册并换图",
                        ShortcutActionType.FOLDER_PICKER to "弹出相册选择浮窗",
                        ShortcutActionType.VIEW_ORIGINAL to "用默认应用打开当前壁纸",
                        ShortcutActionType.LOCATE_IN_APP to "跳转到应用内图库并定位当前壁纸",
                        ShortcutActionType.TOGGLE_PAUSE to "暂停或恢复自动轮播",
                        ShortcutActionType.OPEN_MENU to "弹出壁纸控制菜单（切图/选图/管理/打开应用）",
                        ShortcutActionType.OPEN_SETTINGS to "直达应用内壁纸与自动化设置",
                        ShortcutActionType.OPEN_APP to "打开瞬幕主应用（支持自定义图标）"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { (type, _) ->
                                    val selected = selectedType == type
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        },
                                        border = if (selected) {
                                            androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedType = type
                                                customLabel = type.defaultTitle
                                            }
                                    ) {
                                        Text(
                                            text = type.defaultTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        val activeDesc = options.firstOrNull { it.first == selectedType }?.second.orEmpty()
                        if (activeDesc.isNotEmpty()) {
                            Text(
                                text = activeDesc,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }

                        if (selectedType == ShortcutActionType.SWITCH_FOLDER && folders.isNotEmpty()) {
                            val selectedName = folders
                                .firstOrNull { it.id == selectedFolderId }
                                ?.displayName ?: "选择相册"
                            Box(modifier = Modifier.padding(top = 2.dp)) {
                                OutlinedButton(
                                    onClick = { showFolderDropdown = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("目标相册：$selectedName", style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = showFolderDropdown,
                                    onDismissRequest = { showFolderDropdown = false }
                                ) {
                                    folders.forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text("${folder.displayName} (${folder.imageCount}张)") },
                                            onClick = {
                                                selectedFolderId = folder.id
                                                customLabel = folder.displayName
                                                showFolderDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Left-Right Name & Icon Picker Card (vertically aligned)
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "名称与桌面图标",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customLabel,
                            onValueChange = { customLabel = it },
                            placeholder = { Text("留空则不显示桌面名称") },
                            singleLine = true,
                            trailingIcon = {
                                if (customLabel.isNotEmpty()) {
                                    IconButton(onClick = { customLabel = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "清空名称",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            textStyle = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        val previewShape = RoundedCornerShape(
                            if (isWidgetMode) widgetCornerRadiusDp.coerceAtMost(28).dp else 14.dp
                        )
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(previewShape)
                                .alpha(if (invisibleWidget) 0.35f else 1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = 1.5.dp,
                                    color = if (invisibleWidget) {
                                        MaterialTheme.colorScheme.outline
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    },
                                    shape = previewShape
                                )
                                .clickable { showIconPresetDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            if (invisibleWidget) {
                                Text(
                                    text = "隐形",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap.asImageBitmap(),
                                    contentDescription = "图标预览",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = "选择图标",
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { invisibleWidget = !invisibleWidget },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = invisibleWidget,
                            onCheckedChange = { invisibleWidget = it },
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "完全隐形透明占位（桌面不可见但可点击触发）",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (isWidgetMode && !invisibleWidget) {
                        val maxCorner = widgetIconSizeDp / 2
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("小部件图标大小", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "${widgetIconSizeDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Slider(
                                value = widgetIconSizeDp.toFloat(),
                                onValueChange = {
                                    widgetIconSizeDp = it.toInt().coerceIn(28, 84)
                                    if (widgetCornerRadiusDp > widgetIconSizeDp / 2) {
                                        widgetCornerRadiusDp = widgetIconSizeDp / 2
                                    }
                                },
                                valueRange = 28f..84f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("小部件图标圆角", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    if (widgetCornerRadiusDp >= maxCorner) "圆形 (${widgetCornerRadiusDp} dp)" else "${widgetCornerRadiusDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Slider(
                                value = widgetCornerRadiusDp.coerceAtMost(maxCorner).toFloat(),
                                onValueChange = { widgetCornerRadiusDp = it.toInt().coerceIn(0, maxCorner) },
                                valueRange = 0f..maxCorner.toFloat().coerceAtLeast(1f)
                            )
                            if (customLabel.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("文字下方阴影", style = MaterialTheme.typography.labelSmall)
                                    Switch(
                                        checked = showWidgetLabelShadow,
                                        onCheckedChange = { showWidgetLabelShadow = it }
                                    )
                                }
                            }
                        }
                    } else if (!isWidgetMode && (invisibleWidget || customLabel.isBlank())) {
                        Text(
                            text = "提示：澎湃 OS 对空名称的系统快捷方式会默认保留底部文字浅影；如需完全无字无影，建议改用上方「单格小部件 1×1」。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = if (selectedIconPath == null) {
                            "点击右侧图标可选预置图标或自由裁剪本地图片"
                        } else {
                            "已选自定义方形图标（点击右侧图标可更换）"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        if (isWidgetMode) {
                            val mode = when {
                                invisibleWidget -> WidgetAppearanceMode.INVISIBLE
                                selectedIconPath != null -> WidgetAppearanceMode.CUSTOM_ICON
                                else -> WidgetAppearanceMode.DEFAULT_ICON
                            }
                            val mgr = AppWidgetManager.getInstance(context)
                            val provider = ComponentName(context, WallpaperSingleWidgetProvider::class.java)
                            awaitingWidgetPinIds = mgr.getAppWidgetIds(provider).toSet()
                            val ok = WallpaperSingleWidgetProvider.pinSingleWidget(
                                context = context,
                                config = SingleWidgetConfig(
                                    actionType = selectedType,
                                    targetFolderId = selectedFolderId,
                                    appearanceMode = mode,
                                    label = if (invisibleWidget) "" else customLabel.trim(),
                                    iconFilePath = selectedIconPath,
                                    iconSizeDp = widgetIconSizeDp,
                                    iconCornerRadiusDp = widgetCornerRadiusDp,
                                    showLabelShadow = showWidgetLabelShadow
                                )
                            )
                            if (!ok) {
                                awaitingWidgetPinIds = null
                            }
                            val msg = if (ok) {
                                "已请求添加 1×1 小部件到桌面"
                            } else {
                                "当前桌面不支持应用内直添小部件，请在桌面长按 → 添加小部件 → 瞬幕自定义/隐形格"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        } else {
                            val ok = ShortcutHelper.pinShortcut(
                                context = context,
                                actionType = selectedType,
                                customLabel = customLabel,
                                iconFilePath = selectedIconPath,
                                targetFolderId = selectedFolderId,
                                invisible = invisibleWidget
                            )
                            val msg = if (ok) {
                                "已请求固定到桌面（若澎湃 OS 未弹窗，请在应用信息中开启「桌面快捷方式」权限）"
                            } else {
                                "当前桌面不支持固定快捷方式"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isWidgetMode) "添加 1×1 小部件到桌面" else "创建快捷方式并固定到桌面")
            }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
        }
    }

    if (showIconPresetDialog) {
        IconPresetPickerDialog(
            refreshToken = presetRefreshToken,
            onDismiss = { showIconPresetDialog = false },
            onSelectDefault = {
                selectedIconPath = null
                showIconPresetDialog = false
            },
            onSelectPresetPath = { path ->
                selectedIconPath = path
                showIconPresetDialog = false
            },
            onDeletePreset = { file ->
                PresetIconStore.deletePresetIcon(file)
                if (selectedIconPath == file.absolutePath) selectedIconPath = null
                presetRefreshToken++
            },
            onPickFromStorage = {
                showIconPresetDialog = false
                if (StoragePermissionHelper.hasAllFilesAccess()) {
                    showLocalImagePicker = true
                } else {
                    Toast.makeText(context, "请先授予所有文件访问权限", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showLocalImagePicker) {
        LocalImageFilePickerDialog(
            onDismiss = { showLocalImagePicker = false },
            onSelectFile = { filePath ->
                showLocalImagePicker = false
                cropSourcePath = filePath
            }
        )
    }

    cropSourcePath?.let { srcPath ->
        SquareImageCropDialog(
            sourceFilePath = srcPath,
            onDismiss = { cropSourcePath = null },
            onCropped = { croppedPath ->
                selectedIconPath = croppedPath
                cropSourcePath = null
                presetRefreshToken++
            }
        )
    }
}

@Composable
private fun IconPresetPickerDialog(
    refreshToken: Int,
    onDismiss: () -> Unit,
    onSelectDefault: () -> Unit,
    onSelectPresetPath: (String) -> Unit,
    onDeletePreset: (File) -> Unit,
    onPickFromStorage: () -> Unit
) {
    val context = LocalContext.current
    val presets = remember(refreshToken) { PresetIconStore.listPresetIcons(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.72f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "预置图标与裁剪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                OutlinedButton(
                    onClick = onPickFromStorage,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("从本地选图并自由裁剪方形")
                }

                Text(
                    text = "预置图标库（点击直接选用）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(onClick = onSelectDefault),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("默认", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    items(presets, key = { it.absolutePath }) { file ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPresetPath(file.absolutePath) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(file)
                                    .size(200)
                                    .build(),
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!file.name.startsWith("preset_")) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable { onDeletePreset(file) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "删除",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("关闭")
                }
            }
        }
    }
}

@Composable
private fun LocalImageFilePickerDialog(
    onDismiss: () -> Unit,
    onSelectFile: (String) -> Unit
) {
    val context = LocalContext.current
    val rootPath = remember { FolderScanner.getExternalStorageRoot().absolutePath }
    var currentPath by remember { mutableStateOf("$rootPath/Pictures".takeIf { File(it).exists() } ?: rootPath) }
    var subDirs by remember { mutableStateOf<List<File>>(emptyList()) }
    var images by remember { mutableStateOf<List<File>>(emptyList()) }

    LaunchedEffect(currentPath) {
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
        androidx.compose.material3.Surface(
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = File(currentPath).name.ifEmpty { "选择图标图片" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                                    Icon(
                                        Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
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
                                    model = ImageRequest.Builder(context)
                                        .data(file)
                                        .size(280)
                                        .build(),
                                    contentDescription = file.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .aspectRatio(1f)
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

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("取消")
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedColorHex: Int,
    onSelectColor: (Int) -> Unit
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val presets = remember {
        listOf(
            0xFFFFFFFF.toInt(),
            0xFFE2E8F0.toInt(),
            0xFFFDE047.toInt(),
            0xFF38BDF8.toInt(),
            0xFF4ADE80.toInt(),
            0xFFF472B6.toInt(),
            0xFFFB923C.toInt(),
            0xFF1E293B.toInt()
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(
                text = String.format("#%06X", selectedColorHex and 0xFFFFFF),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { hex ->
                val isSelected = selectedColorHex == hex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(hex) }
                )
            }
            OutlinedButton(
                onClick = { showCustomDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 34.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(selectedColorHex))
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("自定义色盘", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }

    if (showCustomDialog) {
        val initHsv = remember(selectedColorHex) {
            FloatArray(3).also { android.graphics.Color.colorToHSV(selectedColorHex, it) }
        }
        var hue by remember { mutableStateOf(initHsv[0]) }
        var sat by remember { mutableStateOf(initHsv[1]) }
        var valBri by remember { mutableStateOf(initHsv[2]) }
        val previewInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, valBri))

        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("自定义$label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(previewInt))
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                        Text(
                            text = String.format("#%06X", previewInt and 0xFFFFFF),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text("色相 (${hue.toInt()}°)", style = MaterialTheme.typography.labelSmall)
                    Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                    Text("饱和度 (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                    Slider(value = sat, onValueChange = { sat = it }, valueRange = 0f..1f)
                    Text("亮度 (${(valBri * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                    Slider(value = valBri, onValueChange = { valBri = it }, valueRange = 0.08f..1f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSelectColor(previewInt)
                    showCustomDialog = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("取消") }
            }
        )
    }
}

