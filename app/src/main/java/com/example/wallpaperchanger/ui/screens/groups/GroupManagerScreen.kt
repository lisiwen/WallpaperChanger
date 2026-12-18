package com.example.wallpaperchanger.ui.screens.groups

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupManagerScreen(
    viewModel: WallpaperViewModel,
    onAddFolders: () -> Unit,
    onOpenFolderPreview: (WallpaperFolderEntity) -> Unit
) {
    val folders by viewModel.allFolders.collectAsState()
    val config by viewModel.configState.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val context = LocalContext.current
    val favoritePaths by com.example.wallpaperchanger.data.preferences.FavoritesStore.favorites.collectAsState()
    val favoritesEnabled by com.example.wallpaperchanger.data.preferences.FavoritesStore.enabledInRotation.collectAsState()
    val effectBindings by com.example.wallpaperchanger.engine.FolderEffectBindingStore.bindings.collectAsState()
    var bindingTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.example.wallpaperchanger.data.preferences.FavoritesStore.loadIfNeeded(context)
            com.example.wallpaperchanger.engine.FolderEffectBindingStore.load(context)
        }
    }
    val enabledImageTotal = folders.filter { it.isEnabled }.sumOf { it.imageCount }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = "壁纸相册",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${folders.size} 个文件夹 · 已启用 $enabledImageTotal 张",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (config.activeFolderId > 0L) {
                        TextButton(onClick = { viewModel.setActiveFolder(-1L) }) {
                            Text("切回全部")
                        }
                    }
                    IconButton(onClick = { viewModel.rescanAllFolders() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "全部刷新")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddFolders) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "添加壁纸文件夹")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isScanning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (folders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "暂无壁纸文件夹，点击右下角 + 添加本地目录",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "favorites_card") {
                        ElevatedCard(
                            onClick = {
                                onOpenFolderPreview(
                                    WallpaperFolderEntity(
                                        id = com.example.wallpaperchanger.ui.screens.preview.FAVORITES_FOLDER_ID,
                                        groupId = -1L,
                                        displayName = "我的收藏",
                                        folderPath = "已收藏的壁纸",
                                        coverImagePath = favoritePaths.firstOrNull(),
                                        imageCount = favoritePaths.size,
                                        isEnabled = true
                                    )
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = Color(0xFFFF5A79),
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "我的收藏",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${favoritePaths.size} 张已收藏壁纸${if (favoritesEnabled) " · 已加入轮播" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val favBinding = effectBindings[com.example.wallpaperchanger.engine.WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID]
                                IconButton(onClick = {
                                    bindingTarget = com.example.wallpaperchanger.engine.WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID to "我的收藏"
                                }) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = "专属粒子/玻璃效果",
                                        tint = if (favBinding != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = favoritesEnabled,
                                    onCheckedChange = { checked ->
                                        com.example.wallpaperchanger.data.preferences.FavoritesStore
                                            .setEnabledInRotation(context, checked)
                                    }
                                )
                            }
                        }
                    }
                    items(folders, key = { it.id }) { folder ->
                        AlbumCoverCard(
                            folder = folder,
                            isActiveSingle = config.activeFolderId == folder.id,
                            hasEffectBinding = effectBindings.containsKey(folder.id),
                            onClick = { onOpenFolderPreview(folder) },
                            onToggle = { viewModel.setFolderEnabled(folder.id, it) },
                            onSwitchNow = { viewModel.switchToFolderAndNext(folder.id) },
                            onBindEffects = { bindingTarget = folder.id to folder.displayName },
                            onRescan = { viewModel.rescanFolder(folder) },
                            onDelete = { viewModel.deleteFolder(folder) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    bindingTarget?.let { (targetId, targetName) ->
        val existing = effectBindings[targetId]
        var pickedParticle by remember(targetId) { mutableStateOf(existing?.particlePreset) }
        var pickedDock by remember(targetId) { mutableStateOf(existing?.dockStyle) }
        AlertDialog(
            onDismissRequest = { bindingTarget = null },
            title = { Text("「$targetName」专属效果") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "切到此相册壁纸时自动应用（留空则跟随全局默认）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("粒子样式", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = pickedParticle == null,
                            onClick = { pickedParticle = null },
                            label = { Text("跟随全局") }
                        )
                        com.example.wallpaperchanger.engine.ParticlePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = pickedParticle == preset,
                                onClick = { pickedParticle = preset },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    Text("Dock 玻璃风格", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = pickedDock == null,
                            onClick = { pickedDock = null },
                            label = { Text("跟随全局") }
                        )
                        com.example.wallpaperchanger.engine.DockGlassStyle.entries.forEach { st ->
                            FilterChip(
                                selected = pickedDock == st,
                                onClick = { pickedDock = st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    com.example.wallpaperchanger.engine.FolderEffectBindingStore.setBinding(
                        context = context,
                        folderId = targetId,
                        particlePreset = pickedParticle,
                        dockStyle = pickedDock
                    )
                    bindingTarget = null
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { bindingTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AlbumCoverCard(
    folder: WallpaperFolderEntity,
    isActiveSingle: Boolean,
    hasEffectBinding: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSwitchNow: () -> Unit,
    onBindEffects: () -> Unit,
    onRescan: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val coverFile = folder.coverImagePath?.let { File(it) }?.takeIf { it.exists() }
    val disabledColorFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (folder.isEnabled) 1f else 0.62f)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (coverFile != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(coverFile)
                        .crossfade(true)
                        .size(720)
                        .build(),
                    contentDescription = folder.displayName,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (folder.isEnabled) null else disabledColorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .size(52.dp)
                        .align(Alignment.Center)
                )
            }

            if (isActiveSingle) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "当前锁定轮播",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else if (!folder.isEnabled) {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "已停用（不参与轮播）",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(
                        Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                IconButton(onClick = onBindEffects, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = "专属粒子/玻璃效果",
                        tint = if (hasEffectBinding) Color(0xFFFFE082) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onSwitchNow, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "立即切到此相册",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onRescan, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "重新扫描",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "移除文件夹",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.80f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = folder.isEnabled,
                    onCheckedChange = onToggle,
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        uncheckedColor = Color.White.copy(alpha = 0.85f)
                    )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = folder.displayName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${folder.imageCount} 张",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = folder.folderPath,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
