package com.example.wallpaperchanger.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.preferences.ThemeMode
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.shortcut.PresetIconStore
import com.example.wallpaperchanger.shortcut.ShortcutActionType
import com.example.wallpaperchanger.ui.theme.WallpaperChangerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WallpaperWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
            LaunchedEffect(Unit) {
                themeMode = withContext(Dispatchers.IO) {
                    val name = WallpaperRepository.getInstance(applicationContext)
                        .getOrCreateConfig()
                        .themeModeName
                    ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.SYSTEM
                }
            }
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            WallpaperChangerTheme(darkTheme = isDark) {
                WidgetConfigScreen(
                    onCancel = { finish() },
                    onSave = { config ->
                        SingleWidgetConfigStore.saveConfig(this, appWidgetId, config)
                        val manager = AppWidgetManager.getInstance(this)
                        WallpaperSingleWidgetProvider.updateSingleWidget(this, manager, appWidgetId)

                        val resultValue = Intent().putExtra(
                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                            appWidgetId
                        )
                        setResult(RESULT_OK, resultValue)
                        finish()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    onCancel: () -> Unit,
    onSave: (SingleWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var folders by remember { mutableStateOf<List<WallpaperFolderEntity>>(emptyList()) }
    val presets = remember { PresetIconStore.listPresetIcons(context) }

    var selectedAction by remember { mutableStateOf(ShortcutActionType.NEXT_WALLPAPER) }
    var selectedFolderId by remember { mutableStateOf(-1L) }
    var showFolderMenu by remember { mutableStateOf(false) }

    var appearanceMode by remember { mutableStateOf(WidgetAppearanceMode.INVISIBLE) }
    var label by remember { mutableStateOf("") }
    var selectedIconPath by remember { mutableStateOf(presets.firstOrNull()?.absolutePath) }
    var iconSizeDp by remember { mutableIntStateOf(56) }
    var iconCornerRadiusDp by remember { mutableIntStateOf(14) }

    LaunchedEffect(Unit) {
        folders = withContext(Dispatchers.IO) {
            WallpaperDatabase.getInstance(context.applicationContext)
                .wallpaperDao()
                .getAllFolders()
        }
        if (folders.isNotEmpty()) {
            selectedFolderId = folders.first().id
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("配置单格小部件 (1×1)", fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "取消")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Action Selection
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "1. 点击小部件执行的功能",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    ShortcutActionType.entries.forEachIndexed { idx, action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedAction = action }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedAction == action,
                                onClick = { selectedAction = action },
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = action.defaultTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (action == ShortcutActionType.SWITCH_FOLDER &&
                            selectedAction == ShortcutActionType.SWITCH_FOLDER &&
                            folders.isNotEmpty()
                        ) {
                            val chosenName = folders.firstOrNull { it.id == selectedFolderId }
                                ?.displayName ?: "选择相册"
                            Box(modifier = Modifier.padding(start = 48.dp, bottom = 6.dp)) {
                                OutlinedButton(
                                    onClick = { showFolderMenu = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(chosenName, style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                }
                                DropdownMenu(
                                    expanded = showFolderMenu,
                                    onDismissRequest = { showFolderMenu = false }
                                ) {
                                    folders.forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text("${folder.displayName} (${folder.imageCount}张)") },
                                            onClick = {
                                                selectedFolderId = folder.id
                                                showFolderMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (idx < ShortcutActionType.entries.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            // 2. Appearance Mode (Invisible / Custom Icon / Default Icon)
            ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "2. 小部件外观（支持完全隐形占位）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetAppearanceMode.entries.forEach { mode ->
                            FilterChip(
                                selected = appearanceMode == mode,
                                onClick = { appearanceMode = mode },
                                label = {
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (appearanceMode == WidgetAppearanceMode.INVISIBLE) {
                        Text(
                            text = "透明隐形占位：在桌面完全不可见，但点击该格子依然可触发对应功能。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("文字标签（留空则仅显示图标）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val maxCorner = iconSizeDp / 2
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("图标大小", style = MaterialTheme.typography.labelMedium)
                            Text("${iconSizeDp} dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = iconSizeDp.toFloat(),
                            onValueChange = {
                                iconSizeDp = it.toInt().coerceIn(28, 84)
                                if (iconCornerRadiusDp > iconSizeDp / 2) {
                                    iconCornerRadiusDp = iconSizeDp / 2
                                }
                            },
                            valueRange = 28f..84f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("图标圆角", style = MaterialTheme.typography.labelMedium)
                            Text(
                                if (iconCornerRadiusDp >= maxCorner) "圆形 (${iconCornerRadiusDp} dp)" else "${iconCornerRadiusDp} dp",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = iconCornerRadiusDp.coerceAtMost(maxCorner).toFloat(),
                            onValueChange = { iconCornerRadiusDp = it.toInt().coerceIn(0, maxCorner) },
                            valueRange = 0f..maxCorner.toFloat().coerceAtLeast(1f)
                        )

                        if (appearanceMode == WidgetAppearanceMode.CUSTOM_ICON && presets.isNotEmpty()) {
                            Text(
                                text = "从预置图标库选择：",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(5),
                                modifier = Modifier.height(140.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(presets, key = { it.absolutePath }) { file ->
                                    val isSelected = selectedIconPath == file.absolutePath
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedIconPath = file.absolutePath }
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(file)
                                                .size(160)
                                                .build(),
                                            contentDescription = file.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        SingleWidgetConfig(
                            actionType = selectedAction,
                            targetFolderId = selectedFolderId,
                            appearanceMode = appearanceMode,
                            label = label.trim(),
                            iconFilePath = selectedIconPath,
                            iconSizeDp = iconSizeDp,
                            iconCornerRadiusDp = iconCornerRadiusDp
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("保存并添加到桌面")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
