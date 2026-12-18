package com.example.wallpaperchanger.shortcut

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import com.example.wallpaperchanger.data.preferences.ThemeMode
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.ui.theme.WallpaperChangerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ThemedShortcutOverlayWrapper(
    onDismiss: () -> Unit,
    content: @Composable (requestClose: (() -> Unit) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        themeMode = withContext(Dispatchers.IO) {
            val name = WallpaperRepository.getInstance(context.applicationContext)
                .getOrCreateConfig()
                .themeModeName
            ThemeMode.entries.firstOrNull { it.name == name } ?: ThemeMode.SYSTEM
        }
        visible = true
    }

    fun closeWithAnimation(afterClose: () -> Unit = onDismiss) {
        scope.launch {
            visible = false
            delay(150L)
            afterClose()
        }
    }

    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    WallpaperChangerTheme(darkTheme = isDark) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { closeWithAnimation() }
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(180)) + slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = fadeOut(tween(140)) + slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(140)
                )
            ) {
                Box(
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                ) {
                    content { action -> closeWithAnimation(action) }
                }
            }
        }
        }
    }
}

@Composable
private fun rememberSheetDismissNestedScroll(
    sheetOffsetY: Float,
    onOffsetChange: (Float) -> Unit,
    onDismiss: () -> Unit
): NestedScrollConnection {
    val haptic = LocalHapticFeedback.current
    var armedHaptic by remember { mutableStateOf(false) }
    val curOffset by rememberUpdatedState(sheetOffsetY)
    val curOnOffsetChange by rememberUpdatedState(onOffsetChange)
    val curOnDismiss by rememberUpdatedState(onDismiss)
    return remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (curOffset > 0f && available.y < 0f && source == NestedScrollSource.UserInput) {
                    val next = (curOffset + available.y).coerceAtLeast(0f)
                    val consumed = next - curOffset
                    curOnOffsetChange(next)
                    if (next < 120f) armedHaptic = false
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    val next = (curOffset + available.y * 0.85f).coerceAtLeast(0f)
                    curOnOffsetChange(next)
                    if (next >= 120f && !armedHaptic) {
                        armedHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (next < 110f) {
                        armedHaptic = false
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (curOffset > 0f) {
                    if (curOffset >= 120f || available.y > 900f) {
                        curOnDismiss()
                    } else {
                        curOnOffsetChange(0f)
                    }
                    armedHaptic = false
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (curOffset > 0f) {
                    if (curOffset >= 120f) curOnDismiss() else curOnOffsetChange(0f)
                    armedHaptic = false
                }
                return Velocity.Zero
            }
        }
    }
}

@Composable
private fun SheetDragHandle(sheetOffsetY: Float = 0f) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 4.dp)
                .clip(CircleShape)
                .background(
                    if (sheetOffsetY >= 120f) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
        )
        Box(
            modifier = Modifier.height(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (sheetOffsetY >= 120f) "松手关闭弹窗" else "已到顶部，继续下滑关闭",
                style = MaterialTheme.typography.labelSmall,
                color = if (sheetOffsetY >= 120f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(if (sheetOffsetY > 18f) 1f else 0f)
            )
        }
    }
}

@Composable
fun LargeWallpaperPickerCard(
    onSelectPath: (String) -> Unit,
    onDismiss: () -> Unit,
    requestClose: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf<List<WallpaperImageEntity>>(emptyList()) }
    var sheetOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        images = withContext(Dispatchers.IO) {
            WallpaperDatabase.getInstance(context.applicationContext)
                .wallpaperDao()
                .getAllEnabledFolderImages()
                .take(180)
        }
    }

    fun closePicker(after: () -> Unit = onDismiss) {
        if (requestClose != null) requestClose(after) else after()
    }

    val nestedDismiss = rememberSheetDismissNestedScroll(
        sheetOffsetY = sheetOffsetY,
        onOffsetChange = { sheetOffsetY = it },
        onDismiss = { closePicker() }
    )

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.78f)
            .offset { IntOffset(0, sheetOffsetY.roundToInt().coerceAtLeast(0)) }
            .nestedScroll(nestedDismiss)
    ) {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            sheetOffsetY = (sheetOffsetY + delta).coerceAtLeast(0f)
                        },
                        onDragStopped = {
                            if (sheetOffsetY > 120f) {
                                closePicker()
                            } else {
                                scope.launch { sheetOffsetY = 0f }
                            }
                        }
                    )
            ) {
                SheetDragHandle(sheetOffsetY)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "选择壁纸",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "点击任意一张壁纸立即应用（共 ${images.size} 张）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (images.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无已启用的壁纸图片",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(images, key = { it.id }) { img ->
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(img.filePath))
                                .size(340)
                                .crossfade(true)
                                .build(),
                            contentDescription = img.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(0.65f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (requestClose != null) {
                                        requestClose { onSelectPath(img.filePath) }
                                    } else {
                                        onSelectPath(img.filePath)
                                    }
                                }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                FilledTonalButton(
                    onClick = {
                        if (requestClose != null) requestClose(onDismiss) else onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text("关闭", fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun LargeFolderPickerCard(
    onSelectAll: () -> Unit,
    onSelectFolder: (WallpaperFolderEntity) -> Unit,
    onDismiss: () -> Unit,
    requestClose: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    var folders by remember { mutableStateOf<List<WallpaperFolderEntity>>(emptyList()) }
    val favoritePaths by com.example.wallpaperchanger.data.preferences.FavoritesStore.favorites.collectAsState()
    var selectedFolderIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var initialActiveIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var hasModifiedMultiSelect by remember { mutableStateOf(false) }
    var sheetOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        com.example.wallpaperchanger.engine.ParallaxConfigStore.load(context)
        com.example.wallpaperchanger.engine.LiquidGlassConfigStore.load(context)
        withContext(Dispatchers.IO) {
            val favs = com.example.wallpaperchanger.data.preferences.FavoritesStore.load(context.applicationContext)
            val favEnabled = com.example.wallpaperchanger.data.preferences.FavoritesStore.enabledInRotation.value
            val loaded = WallpaperDatabase.getInstance(context.applicationContext)
                .wallpaperDao()
                .getAllFolders()
            val cfg = WallpaperRepository.getInstance(context.applicationContext).getOrCreateConfig()
            val active = if (cfg.activeFolderId == WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID) {
                setOf(WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID)
            } else if (cfg.activeFolderId > 0L) {
                setOf(cfg.activeFolderId)
            } else {
                buildSet {
                    if (favEnabled && favs.isNotEmpty()) add(WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID)
                    addAll(loaded.filter { it.isEnabled }.map { it.id })
                }
            }
            folders = loaded
            initialActiveIds = active
            selectedFolderIds = active
        }
    }

    fun closePicker(after: () -> Unit = onDismiss) {
        if (requestClose != null) requestClose(after) else after()
    }

    val nestedDismiss = rememberSheetDismissNestedScroll(
        sheetOffsetY = sheetOffsetY,
        onOffsetChange = { sheetOffsetY = it },
        onDismiss = { closePicker() }
    )

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.68f)
            .offset { IntOffset(0, sheetOffsetY.roundToInt().coerceAtLeast(0)) }
            .nestedScroll(nestedDismiss)
    ) {
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            sheetOffsetY = (sheetOffsetY + delta).coerceAtLeast(0f)
                        },
                        onDragStopped = {
                            if (sheetOffsetY > 120f) {
                                closePicker()
                            } else {
                                sheetOffsetY = 0f
                            }
                        }
                    )
            ) {
                SheetDragHandle(sheetOffsetY)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "快速切换相册",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hasModifiedMultiSelect) {
                            "点击左侧相册名立即单选，右侧复选框多选（已选 ${selectedFolderIds.size} 个）"
                        } else {
                            "点击左侧相册名立即单选切换，勾选右侧复选框可多选"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { closePicker(onSelectAll) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.FolderSpecial,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("全部已启用相册", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (favoritePaths.isNotEmpty()) {
                    item(key = "favorites_picker_item") {
                        val favId = WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID
                        val isFavSelected = favId in selectedFolderIds
                        val favEntity = WallpaperFolderEntity(
                            id = favId,
                            groupId = -1L,
                            displayName = "我的收藏",
                            folderPath = "FAVORITES",
                            coverImagePath = favoritePaths.firstOrNull(),
                            imageCount = favoritePaths.size,
                            isEnabled = isFavSelected
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isFavSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = if (isFavSelected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { closePicker { onSelectFolder(favEntity) } }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFFF5A79).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = Color(0xFFFF5A79)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "我的收藏",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${favoritePaths.size} 张已收藏壁纸",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            hasModifiedMultiSelect = true
                                            selectedFolderIds = if (!isFavSelected) {
                                                selectedFolderIds + favId
                                            } else {
                                                selectedFolderIds - favId
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Checkbox(
                                        checked = isFavSelected,
                                        onCheckedChange = null
                                    )
                                }
                            }
                        }
                    }
                }
                items(folders, key = { it.id }) { folder ->
                    val coverFile = folder.coverImagePath?.let { File(it) }?.takeIf { it.exists() }
                    val isSelected = folder.id in selectedFolderIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { closePicker { onSelectFolder(folder) } }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (coverFile != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(coverFile)
                                            .size(140)
                                            .build(),
                                        contentDescription = folder.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.displayName,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${folder.imageCount} 张图片",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        hasModifiedMultiSelect = true
                                        selectedFolderIds = if (!isSelected) {
                                            selectedFolderIds + folder.id
                                        } else {
                                            selectedFolderIds - folder.id
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = null
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (hasModifiedMultiSelect && selectedFolderIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            selectedFolderIds = initialActiveIds
                            hasModifiedMultiSelect = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) { Text("还原") }
                    FilledTonalButton(
                        onClick = {
                            val ids = selectedFolderIds.toList()
                            closePicker {
                                com.example.wallpaperchanger.engine.WallpaperControlBus
                                    .requestSwitchFolders(context, ids)
                                onDismiss()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.6f).height(42.dp)
                    ) { Text("切换选中 (${selectedFolderIds.size})", fontWeight = FontWeight.Bold) }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FilledTonalButton(
                        onClick = { closePicker() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                    ) {
                        Text("关闭", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

private data class QuickMenuTile(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun WallpaperQuickMenuCard(
    onNextWallpaper: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    onViewOriginal: () -> Unit,
    onOpenWallpaperSettings: () -> Unit,
    onDismiss: () -> Unit,
    autoCloseMenu: Boolean = true,
    requestClose: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentWallpaperPath by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf<List<WallpaperFolderEntity>>(emptyList()) }
    var showMovePicker by remember { mutableStateOf(false) }
    var showQuickPinPicker by remember { mutableStateOf(false) }
    var showBigViewer by remember { mutableStateOf(false) }
    var viewerFavoritesOnly by remember { mutableStateOf(false) }
    var showParallaxDebug by remember { mutableStateOf(false) }
    var parallaxDebugTab by remember { mutableStateOf(0) }
    var showQuickPresetStrip by remember { mutableStateOf<String?>(null) } // "particle" | "dock" | null
    var confirmDelete by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var currentWallpaperMeta by remember { mutableStateOf<String?>(null) }
    var currentWallpaperFolder by remember { mutableStateOf<String?>(null) }
    var currentWallpaperName by remember { mutableStateOf<String?>(null) }
    var sheetOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        com.example.wallpaperchanger.engine.ParallaxConfigStore.load(context)
        com.example.wallpaperchanger.engine.LiquidGlassConfigStore.load(context)
        withContext(Dispatchers.IO) {
            val cfg = WallpaperRepository.getInstance(context.applicationContext).getOrCreateConfig()
            val allFolders = WallpaperDatabase.getInstance(context.applicationContext)
                .wallpaperDao().getAllFolders()
            val wpPath = cfg.currentWallpaperPath
            currentWallpaperPath = wpPath
            isPaused = cfg.isPaused
            folders = allFolders
            if (!wpPath.isNullOrBlank()) {
                val f = File(wpPath)
                if (f.exists()) {
                    currentWallpaperName = f.name
                    currentWallpaperFolder = f.parentFile?.name
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(wpPath, opts)
                    val sizeText = android.text.format.Formatter.formatShortFileSize(context, f.length())
                    val dimText = if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth}×${opts.outHeight}" else ""
                    currentWallpaperMeta = listOfNotNull(
                        dimText.takeIf { it.isNotEmpty() },
                        sizeText
                    ).joinToString(" · ")
                }
            }
        }
    }

    fun closeMenu() {
        if (requestClose != null) requestClose(onDismiss) else onDismiss()
    }

    if (showBigViewer) {
        WallpaperPopupViewer(
            initialPath = currentWallpaperPath,
            folders = folders,
            favoritesOnly = viewerFavoritesOnly,
            onDismiss = { showBigViewer = false }
        )
        return
    }

    if (showParallaxDebug) {
        ParallaxDebugOverlayCard(
            initialTab = parallaxDebugTab,
            onBack = { showParallaxDebug = false },
            onDismiss = { closeMenu() }
        )
        return
    }

    val menuNestedDismiss = rememberSheetDismissNestedScroll(
        sheetOffsetY = sheetOffsetY,
        onOffsetChange = { sheetOffsetY = it },
        onDismiss = { closeMenu() }
    )

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, sheetOffsetY.roundToInt().coerceAtLeast(0)) }
            .nestedScroll(menuNestedDismiss)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    sheetOffsetY = (sheetOffsetY + delta).coerceAtLeast(0f)
                },
                onDragStopped = {
                    if (sheetOffsetY > 120f) {
                        closeMenu()
                    } else {
                        sheetOffsetY = 0f
                    }
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val orderPrefs = remember {
            context.applicationContext.getSharedPreferences("quick_menu_prefs", android.content.Context.MODE_PRIVATE)
        }
        var savedOrderCsv by remember {
            mutableStateOf(orderPrefs.getString("order_wallpaper_menu", "") ?: "")
        }
        var editOrderMode by remember { mutableStateOf(false) }

        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp).navigationBarsPadding()) {
            Column(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                SheetDragHandle(sheetOffsetY)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "瞬幕快捷菜单",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (!showQuickPinPicker && !showMovePicker && !confirmDelete) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (editOrderMode) {
                                TextButton(onClick = {
                                    savedOrderCsv = ""
                                    orderPrefs.edit().remove("order_wallpaper_menu").apply()
                                }) {
                                    Text("重置", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            TextButton(onClick = { editOrderMode = !editOrderMode }) {
                                Text(if (editOrderMode) "完成" else "长按可排序", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (!currentWallpaperName.isNullOrBlank() && !showQuickPinPicker && !showMovePicker && !confirmDelete) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentWallpaperName ?: "",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = listOfNotNull(
                                    currentWallpaperFolder?.let { "相册：$it" },
                                    currentWallpaperMeta
                                ).joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            when {
                showQuickPinPicker -> {
                    var pinIsWidget by remember { mutableStateOf(false) }
                    var pinAction by remember { mutableStateOf(ShortcutActionType.NEXT_WALLPAPER) }
                    var pinFolderId by remember { mutableStateOf(folders.firstOrNull()?.id ?: -1L) }
                    var pinLabel by remember { mutableStateOf(ShortcutActionType.NEXT_WALLPAPER.defaultTitle) }
                    var pinInvisible by remember { mutableStateOf(false) }
                    var pinIconPath by remember { mutableStateOf<String?>(null) }
                    var pinWidgetSizeDp by remember { mutableIntStateOf(56) }
                    var pinWidgetCornerDp by remember { mutableIntStateOf(14) }
                    val presetIcons = remember { PresetIconStore.listPresetIcons(context) }

                    Text(
                        text = "添加桌面快捷方式 / 1×1 小部件",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !pinIsWidget,
                                onClick = { pinIsWidget = false },
                                label = {
                                    Text(
                                        "桌面快捷方式",
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = pinIsWidget,
                                onClick = { pinIsWidget = true },
                                label = {
                                    Text(
                                        "1×1 小部件",
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("功能动作", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        ShortcutActionType.entries.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { act ->
                                    val selected = pinAction == act
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        border = if (selected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                pinAction = act
                                                pinLabel = act.defaultTitle
                                            }
                                    ) {
                                        Text(
                                            text = act.defaultTitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }

                        if (pinAction == ShortcutActionType.SWITCH_FOLDER && folders.isNotEmpty()) {
                            Text("目标相册", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                folders.forEach { f ->
                                    FilterChip(
                                        selected = pinFolderId == f.id,
                                        onClick = {
                                            pinFolderId = f.id
                                            pinLabel = f.displayName
                                        },
                                        label = { Text(f.displayName, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = pinLabel,
                            onValueChange = { pinLabel = it },
                            placeholder = { Text("留空则不显示名称") },
                            singleLine = true,
                            trailingIcon = {
                                if (pinLabel.isNotEmpty()) {
                                    IconButton(onClick = { pinLabel = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "清空名称",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("完全隐形透明占位", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = pinInvisible, onCheckedChange = { pinInvisible = it })
                        }

                        if (!pinInvisible) {
                            Text("图标选择", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = pinIconPath == null,
                                    onClick = { pinIconPath = null },
                                    label = { Text("默认图标", style = MaterialTheme.typography.labelSmall) }
                                )
                                presetIcons.forEach { file ->
                                    val selected = pinIconPath == file.absolutePath
                                    AsyncImage(
                                        model = file,
                                        contentDescription = file.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                                else Modifier
                                            )
                                            .clickable { pinIconPath = file.absolutePath }
                                    )
                                }
                            }

                            if (pinIsWidget) {
                                val maxCorner = pinWidgetSizeDp / 2
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("小部件图标大小", style = MaterialTheme.typography.labelSmall)
                                    Text("${pinWidgetSizeDp} dp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Slider(
                                    value = pinWidgetSizeDp.toFloat(),
                                    onValueChange = {
                                        pinWidgetSizeDp = it.toInt().coerceIn(28, 84)
                                        if (pinWidgetCornerDp > pinWidgetSizeDp / 2) {
                                            pinWidgetCornerDp = pinWidgetSizeDp / 2
                                        }
                                    },
                                    valueRange = 28f..84f
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("小部件圆角", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        if (pinWidgetCornerDp >= maxCorner) "圆形 (${pinWidgetCornerDp} dp)" else "${pinWidgetCornerDp} dp",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = pinWidgetCornerDp.coerceAtMost(maxCorner).toFloat(),
                                    onValueChange = { pinWidgetCornerDp = it.toInt().coerceIn(0, maxCorner) },
                                    valueRange = 0f..maxCorner.toFloat().coerceAtLeast(1f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { showQuickPinPicker = false },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) { Text("返回", fontWeight = FontWeight.Medium) }
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val ok = if (pinIsWidget) {
                                        val mode = when {
                                            pinInvisible -> com.example.wallpaperchanger.widget.WidgetAppearanceMode.INVISIBLE
                                            pinIconPath != null -> com.example.wallpaperchanger.widget.WidgetAppearanceMode.CUSTOM_ICON
                                            else -> com.example.wallpaperchanger.widget.WidgetAppearanceMode.DEFAULT_ICON
                                        }
                                        com.example.wallpaperchanger.widget.WallpaperSingleWidgetProvider.pinSingleWidget(
                                            context = context,
                                            config = com.example.wallpaperchanger.widget.SingleWidgetConfig(
                                                actionType = pinAction,
                                                targetFolderId = pinFolderId,
                                                appearanceMode = mode,
                                                label = if (pinInvisible) "" else pinLabel.trim(),
                                                iconFilePath = pinIconPath,
                                                iconSizeDp = pinWidgetSizeDp,
                                                iconCornerRadiusDp = pinWidgetCornerDp
                                            )
                                        )
                                    } else {
                                        ShortcutHelper.pinShortcut(
                                            context = context,
                                            actionType = pinAction,
                                            customLabel = pinLabel,
                                            iconFilePath = pinIconPath,
                                            targetFolderId = pinFolderId,
                                            invisible = pinInvisible
                                        )
                                    }
                                    Toast.makeText(
                                        context,
                                        if (ok) "已请求添加到桌面" else "当前桌面不支持直接添加",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    if (ok) {
                                        showQuickPinPicker = false
                                        closeMenu()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.5f).height(44.dp)
                        ) { Text("添加到桌面", fontWeight = FontWeight.Bold) }
                    }
                }

                showMovePicker -> {
                    Text(
                        text = "移动到其他相册文件夹",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(folders, key = { it.id }) { folder ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val wpPath = currentWallpaperPath
                                        if (!wpPath.isNullOrBlank()) {
                                            scope.launch {
                                                val res = com.example.wallpaperchanger.core.storage.WallpaperFileActions
                                                    .moveWallpaper(context, wpPath, folder)
                                                res.onSuccess {
                                                    Toast.makeText(context, "已移动到「${folder.displayName}」", Toast.LENGTH_SHORT).show()
                                                    showMovePicker = false
                                                    closeMenu()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "移动失败", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(folder.displayName, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { showMovePicker = false },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("返回") }
                }

                confirmDelete -> {
                    val wpPath = currentWallpaperPath
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "确认从磁盘永久删除当前壁纸？",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            if (!wpPath.isNullOrBlank()) {
                                Text(
                                    text = wpPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = { confirmDelete = false },
                                    modifier = Modifier.weight(1f)
                                ) { Text("取消") }
                                FilledTonalButton(
                                    onClick = {
                                        if (!wpPath.isNullOrBlank()) {
                                            scope.launch {
                                                val res = com.example.wallpaperchanger.core.storage.WallpaperFileActions
                                                    .deleteWallpaper(context, wpPath)
                                                res.onSuccess {
                                                    Toast.makeText(context, "已删除并切换下一张", Toast.LENGTH_SHORT).show()
                                                    confirmDelete = false
                                                    closeMenu()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "删除失败", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) { Text("确认删除") }
                            }
                        }
                    }
                }

                else -> {
                    val wallpaperTiles = buildList {
                        add(QuickMenuTile("wp_next", "下一张壁纸", Icons.Default.SkipNext) {
                            onNextWallpaper()
                            if (autoCloseMenu) closeMenu()
                        })
                        add(QuickMenuTile("wp_prev", "上一张壁纸", Icons.Default.SkipPrevious) {
                            com.example.wallpaperchanger.engine.WallpaperControlBus.requestPreviousWallpaper(context)
                            if (autoCloseMenu) closeMenu()
                        })
                        add(QuickMenuTile("wp_album", "切换相册", Icons.Default.Collections) {
                            com.example.wallpaperchanger.engine.WallpaperControlBus.requestNextAlbum(context)
                            if (autoCloseMenu) closeMenu()
                        })
                        add(QuickMenuTile("wp_folder", "选文件夹", Icons.Default.Folder, onClick = onOpenFolderPicker))
                        add(QuickMenuTile("wp_pick", "选壁纸", Icons.Default.Image, onClick = onOpenWallpaperPicker))
                        add(QuickMenuTile("wp_favorites", "我的收藏", Icons.Default.Favorite) {
                            viewerFavoritesOnly = true
                            showBigViewer = true
                        })
                        if (!currentWallpaperPath.isNullOrBlank()) {
                            val curPath = currentWallpaperPath!!
                            add(QuickMenuTile("wp_toggle_fav", "收藏当前", Icons.Default.FavoriteBorder) {
                                scope.launch(Dispatchers.IO) {
                                    val nowFav = com.example.wallpaperchanger.data.preferences.FavoritesStore
                                        .toggle(context.applicationContext, curPath)
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            context,
                                            if (nowFav) "已添加到我的收藏" else "已取消收藏",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                if (autoCloseMenu) closeMenu()
                            })
                        }
                        if (!currentWallpaperPath.isNullOrBlank()) {
                            add(QuickMenuTile("wp_big_viewer", "大图查看", Icons.Default.Fullscreen) {
                                viewerFavoritesOnly = false
                                showBigViewer = true
                            })
                            add(QuickMenuTile("wp_locate", "应用内查看", Icons.Default.ImageSearch) {
                                val path = currentWallpaperPath
                                context.startActivity(
                                    android.content.Intent(context, com.example.wallpaperchanger.MainActivity::class.java).apply {
                                        putExtra(com.example.wallpaperchanger.MainActivity.EXTRA_LOCATE_WALLPAPER_PATH, path)
                                        addFlags(
                                            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                                android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        )
                                    }
                                )
                                closeMenu()
                            })
                            add(QuickMenuTile("wp_move", "移动壁纸", Icons.AutoMirrored.Filled.DriveFileMove) {
                                showMovePicker = true
                            })
                            add(QuickMenuTile("wp_delete", "删除壁纸", Icons.Default.Delete, isDestructive = true) {
                                val needConfirm = com.example.wallpaperchanger.data.preferences.AppPreferences
                                    .getInstance(context.applicationContext).isConfirmDeleteImage()
                                if (needConfirm) {
                                    confirmDelete = true
                                } else {
                                    val wpPath = currentWallpaperPath
                                    if (!wpPath.isNullOrBlank()) {
                                        scope.launch {
                                            val res = com.example.wallpaperchanger.core.storage.WallpaperFileActions
                                                .deleteWallpaper(context, wpPath)
                                            res.onSuccess {
                                                Toast.makeText(context, "已删除并切换下一张", Toast.LENGTH_SHORT).show()
                                                closeMenu()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "删除失败", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            })
                        }
                        add(QuickMenuTile("wp_original", "查看原图", Icons.AutoMirrored.Filled.OpenInNew) {
                            onViewOriginal()
                            if (autoCloseMenu) closeMenu()
                        })
                        add(QuickMenuTile("wp_quick_pin", "添加快捷/组件", Icons.AutoMirrored.Filled.AddToHomeScreen) {
                            showQuickPinPicker = true
                        })
                        add(QuickMenuTile("wp_open_app", "打开应用", Icons.Default.Home) {
                            context.startActivity(
                                android.content.Intent(context, com.example.wallpaperchanger.MainActivity::class.java).apply {
                                    addFlags(
                                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                            android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                                }
                            )
                            closeMenu()
                        })
                        add(QuickMenuTile("wp_settings", "壁纸设置", Icons.Default.Settings) {
                            onOpenWallpaperSettings()
                            closeMenu()
                        })
                        add(QuickMenuTile("wp_particle_preset", "粒子预设", Icons.Default.AutoAwesome) {
                            showQuickPresetStrip = if (showQuickPresetStrip == "particle") null else "particle"
                        })
                        add(QuickMenuTile("wp_dock_preset", "Dock 预设", Icons.Default.Tune) {
                            showQuickPresetStrip = if (showQuickPresetStrip == "dock") null else "dock"
                        })
                        add(QuickMenuTile("wp_3d_debug", "粒子调试", Icons.Default.Tune) {
                            parallaxDebugTab = 0
                            showParallaxDebug = true
                        })
                        add(QuickMenuTile("wp_dock_debug", "玻璃 Dock", Icons.Default.Tune) {
                            parallaxDebugTab = 1
                            showParallaxDebug = true
                        })
                        add(QuickMenuTile(
                            id = "wp_pause",
                            title = if (isPaused) "恢复轮播" else "暂停轮播",
                            icon = if (isPaused) Icons.Default.PlayCircle else Icons.Default.PauseCircle
                        ) {
                            val nextPaused = !isPaused
                            isPaused = nextPaused
                            scope.launch(Dispatchers.IO) {
                                WallpaperRepository.getInstance(context.applicationContext)
                                    .updateConfig { it.copy(isPaused = nextPaused) }
                                com.example.wallpaperchanger.engine.WallpaperControlBus.notifySettingsChanged(context)
                            }
                            Toast.makeText(context, if (nextPaused) "已暂停自动轮播" else "已恢复自动轮播", Toast.LENGTH_SHORT).show()
                            if (autoCloseMenu) closeMenu()
                        })
                    }

                    val orderedTiles = remember(wallpaperTiles, savedOrderCsv) {
                        val orderList = savedOrderCsv.split(",").filter { it.isNotBlank() }
                        if (orderList.isEmpty()) wallpaperTiles
                        else {
                            val byId = wallpaperTiles.associateBy { it.id }
                            val result = orderList.mapNotNull { byId[it] }.toMutableList()
                            wallpaperTiles.forEach { t -> if (result.none { it.id == t.id }) result.add(t) }
                            result
                        }
                    }

                    var selectedSwapIndex by remember { mutableStateOf<Int?>(null) }

                    fun swapTiles(i: Int, j: Int) {
                        if (i !in orderedTiles.indices || j !in orderedTiles.indices || i == j) return
                        val mutable = orderedTiles.toMutableList()
                        val tmp = mutable[i]
                        mutable[i] = mutable[j]
                        mutable[j] = tmp
                        val csv = mutable.joinToString(",") { it.id }
                        savedOrderCsv = csv
                        orderPrefs.edit().putString("order_wallpaper_menu", csv).apply()
                    }

                    if (editOrderMode) {
                        Text(
                            text = if (selectedSwapIndex == null) "排序模式：点击两个宫格即可交换位置" else "已选第 ${selectedSwapIndex!! + 1} 格，再点另一个宫格交换",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (showQuickPresetStrip == "particle") {
                        val pCfg by com.example.wallpaperchanger.engine.ParallaxConfigStore.state.collectAsState()
                        LaunchedEffect(Unit) {
                            com.example.wallpaperchanger.engine.ParallaxConfigStore.load(context)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = "粒子预设（点击切换）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.example.wallpaperchanger.engine.ParticlePreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = pCfg.particlePreset == preset,
                                            onClick = {
                                                com.example.wallpaperchanger.engine.ParallaxConfigStore.save(
                                                    context, pCfg.copy(particlePreset = preset), notifyService = true
                                                )
                                            },
                                            label = { Text(preset.label) }
                                        )
                                    }
                                    pCfg.customSlots.forEach { slot ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                com.example.wallpaperchanger.engine.ParallaxConfigStore.save(
                                                    context, pCfg.applyCustomSlot(slot), notifyService = true
                                                )
                                            },
                                            label = { Text("★ ${slot.name}") }
                                        )
                                    }
                                }
                            }
                        }
                    } else if (showQuickPresetStrip == "dock") {
                        val gCfg by com.example.wallpaperchanger.engine.LiquidGlassConfigStore.state.collectAsState()
                        LaunchedEffect(Unit) {
                            com.example.wallpaperchanger.engine.LiquidGlassConfigStore.load(context)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = "Dock 预设（点击切换）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = !gCfg.enabled,
                                        onClick = {
                                            com.example.wallpaperchanger.engine.LiquidGlassConfigStore.save(
                                                context, gCfg.copy(enabled = false), notifyService = true
                                            )
                                        },
                                        label = { Text("关闭 Dock") }
                                    )
                                    com.example.wallpaperchanger.engine.DockThemePreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = gCfg.enabled && gCfg.style == preset.style,
                                            onClick = {
                                                com.example.wallpaperchanger.engine.LiquidGlassConfigStore.save(
                                                    context, gCfg.applyThemePreset(preset), notifyService = true
                                                )
                                            },
                                            label = { Text(preset.label) }
                                        )
                                    }
                                    gCfg.customSlots.forEach { slot ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                com.example.wallpaperchanger.engine.LiquidGlassConfigStore.save(
                                                    context, gCfg.applyCustomSlot(slot), notifyService = true
                                                )
                                            },
                                            label = { Text("★ ${slot.name}") }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    @OptIn(ExperimentalFoundationApi::class)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    ) {
                        items(orderedTiles.size, key = { orderedTiles[it].id }) { index ->
                            val tile = orderedTiles[index]
                            val isSwapPicked = editOrderMode && selectedSwapIndex == index
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    isSwapPicked -> MaterialTheme.colorScheme.primaryContainer
                                    tile.isDestructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                contentColor = when {
                                    isSwapPicked -> MaterialTheme.colorScheme.onPrimaryContainer
                                    tile.isDestructive -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                border = when {
                                    isSwapPicked -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                    editOrderMode -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    else -> null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (!editOrderMode) {
                                                tile.onClick()
                                            } else {
                                                val first = selectedSwapIndex
                                                if (first == null) {
                                                    selectedSwapIndex = index
                                                } else if (first == index) {
                                                    selectedSwapIndex = null
                                                } else {
                                                    swapTiles(first, index)
                                                    selectedSwapIndex = null
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            editOrderMode = !editOrderMode
                                            selectedSwapIndex = if (editOrderMode) index else null
                                        }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.title,
                                        tint = if (tile.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = if (isSwapPicked) "待交换" else tile.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (tile.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { closeMenu() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text("关闭", fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun WallpaperPopupViewer(
    initialPath: String?,
    folders: List<WallpaperFolderEntity>,
    favoritesOnly: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val favoritePaths by com.example.wallpaperchanger.data.preferences.FavoritesStore.favorites.collectAsState()
    var images by remember { mutableStateOf<List<WallpaperImageEntity>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var currentScale by remember { mutableFloatStateOf(1f) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var backdropAlpha by remember { mutableFloatStateOf(1f) }
    var showHud by remember { mutableStateOf(true) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var resolutionText by remember { mutableStateOf("") }

    LaunchedEffect(initialPath, favoritesOnly) {
        val loaded = withContext(Dispatchers.IO) {
            val favs = com.example.wallpaperchanger.data.preferences.FavoritesStore.load(context.applicationContext)
            if (favoritesOnly) {
                favs.mapIndexedNotNull { idx, path ->
                    val f = File(path)
                    if (f.isFile) {
                        WallpaperImageEntity(
                            id = -(idx + 1L),
                            folderId = -2L,
                            filePath = path,
                            fileName = f.name,
                            lastModified = f.lastModified(),
                            fileSize = f.length()
                        )
                    } else null
                }
            } else {
                WallpaperDatabase.getInstance(context.applicationContext)
                    .wallpaperDao()
                    .getAllEnabledFolderImages()
            }
        }
        images = loaded
        val idx = initialPath?.let { p -> loaded.indexOfFirst { it.filePath == p } } ?: -1
        currentIndex = if (idx >= 0) idx else 0
    }

    val pagerState = rememberPagerState(
        initialPage = currentIndex.coerceAtLeast(0),
        pageCount = { images.size.coerceAtLeast(1) }
    )
    LaunchedEffect(images.size, currentIndex) {
        if (images.isNotEmpty() && pagerState.currentPage != currentIndex.coerceIn(0, images.lastIndex)) {
            pagerState.scrollToPage(currentIndex.coerceIn(0, images.lastIndex))
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        if (images.isNotEmpty()) {
            currentIndex = pagerState.currentPage
            currentScale = 1f
        }
    }

    val currentImage = images.getOrNull(currentIndex)
    val currentPath = currentImage?.filePath ?: initialPath

    LaunchedEffect(currentPath) {
        resolutionText = if (!currentPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(currentPath)
                if (!f.exists()) ""
                else {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(currentPath, opts)
                    val sz = android.text.format.Formatter.formatShortFileSize(context, f.length())
                    if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth}×${opts.outHeight} · $sz" else sz
                }
            }
        } else ""
    }

    fun performDelete(path: String) {
        scope.launch {
            val res = com.example.wallpaperchanger.core.storage.WallpaperFileActions
                .deleteWallpaper(context, path)
            res.onSuccess {
                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                val nextList = images.filterNot { it.filePath == path }
                images = nextList
                if (nextList.isEmpty()) {
                    onDismiss()
                } else {
                    currentIndex = currentIndex.coerceIn(0, nextList.lastIndex)
                }
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "删除失败", Toast.LENGTH_SHORT).show()
            }
            confirmDelete = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
    ) {
        if (images.isNotEmpty()) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.05f && !isVerticalDragging,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageImage = images[page]
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var panOffset by remember(page) { mutableStateOf(Offset.Zero) }
                var size by remember { mutableStateOf(IntSize.Zero) }
                val dragAnim = remember(page) { Animatable(0f) }
                var hapticTriggered by remember(page) { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { size = it }
                        .pointerInput(page, images.size) {
                            detectTapGestures(
                                onTap = { showHud = !showHud },
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                    if (page == pagerState.currentPage) currentScale = scale
                                }
                            )
                        }
                        .pointerInput(page, images.size) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var totalDx = 0f
                                var totalDy = 0f
                                var axisDecided = false
                                var verticalActive = false
                                var pinchActive = false
                                hapticTriggered = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount == 0) break

                                    if (pressedCount >= 2) {
                                        pinchActive = true
                                        isVerticalDragging = true
                                        val rawZoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val effectiveZoom = if (scale < 1f && rawZoom < 1f) {
                                            1f - (1f - rawZoom) * 0.65f
                                        } else {
                                            rawZoom
                                        }
                                        val nextScale = (scale * effectiveZoom).coerceIn(0.55f, 4f)
                                        scale = nextScale
                                        val pinchArmed = nextScale < 0.72f
                                        if (pinchArmed && !hapticTriggered) {
                                            hapticTriggered = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } else if (!pinchArmed && nextScale >= 0.75f) {
                                            hapticTriggered = false
                                        }
                                        if (nextScale > 1.02f) {
                                            val maxX = (size.width * (nextScale - 1f)) / 2f
                                            val maxY = (size.height * (nextScale - 1f)) / 2f
                                            panOffset = Offset(
                                                (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                            )
                                        } else {
                                            panOffset = Offset.Zero
                                        }
                                        if (page == pagerState.currentPage) currentScale = scale
                                        event.changes.forEach { it.consume() }
                                    } else if (pinchActive) {
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1.05f) {
                                        val change = event.changes.first()
                                        val delta = change.position - change.previousPosition
                                        val maxX = (size.width * (scale - 1f)) / 2f
                                        val maxY = (size.height * (scale - 1f)) / 2f
                                        panOffset = Offset(
                                            (panOffset.x + delta.x).coerceIn(-maxX, maxX),
                                            (panOffset.y + delta.y).coerceIn(-maxY, maxY)
                                        )
                                        change.consume()
                                    } else {
                                        val change = event.changes.first()
                                        val delta = change.position - change.previousPosition
                                        totalDx += delta.x
                                        totalDy += delta.y
                                        if (!axisDecided && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                            axisDecided = true
                                            verticalActive = abs(totalDy) > abs(totalDx) * 1.15f
                                            if (verticalActive) isVerticalDragging = true
                                        }
                                        if (verticalActive) {
                                            change.consume()
                                            val next = dragAnim.value + delta.y
                                            scope.launch { dragAnim.snapTo(next) }
                                            if (page == pagerState.currentPage) {
                                                dragOffsetY = next
                                                backdropAlpha = (1f - (abs(next) / 700f)).coerceIn(0.5f, 1f)
                                            }
                                            val armed = next < -180f || next > 160f
                                            if (armed && !hapticTriggered) {
                                                hapticTriggered = true
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else if (!armed) {
                                                hapticTriggered = false
                                            }
                                        }
                                    }
                                }

                                isVerticalDragging = false
                                if (pinchActive) {
                                    if (scale < 0.72f) {
                                        onDismiss()
                                    } else if (scale < 1f) {
                                        scale = 1f
                                        panOffset = Offset.Zero
                                        if (page == pagerState.currentPage) currentScale = 1f
                                    }
                                } else if (verticalActive) {
                                    val curY = dragAnim.value
                                    when {
                                        curY < -180f -> {
                                            val needConfirm = com.example.wallpaperchanger.data.preferences.AppPreferences
                                                .getInstance(context.applicationContext).isConfirmDeleteImage()
                                            if (needConfirm) {
                                                confirmDelete = true
                                            } else {
                                                performDelete(pageImage.filePath)
                                            }
                                            scope.launch {
                                                dragAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                                dragOffsetY = 0f
                                                backdropAlpha = 1f
                                            }
                                        }
                                        curY > 160f -> {
                                            onDismiss()
                                        }
                                        else -> {
                                            scope.launch {
                                                dragAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                                dragOffsetY = 0f
                                                backdropAlpha = 1f
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val vScale = (1f - (abs(dragAnim.value) / 2200f)).coerceIn(0.85f, 1f)
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(pageImage.filePath))
                            .crossfade(true)
                            .build(),
                        contentDescription = pageImage.fileName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale * vScale
                                scaleY = scale * vScale
                                translationX = panOffset.x
                                translationY = panOffset.y + dragAnim.value
                            }
                    )
                }
            }
        }

        // Swipe up / down animated indicator pills
        if (dragOffsetY < -30f) {
            val armed = dragOffsetY < -180f
            val pillColor by animateColorAsState(
                targetValue = if (armed) Color(0xFFDC2626) else Color(0xCC18181B),
                label = "delPill"
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillColor,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (armed) "松手删除壁纸" else "继续上滑删除",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else if (dragOffsetY > 30f) {
            val armed = dragOffsetY > 160f
            val pillColor by animateColorAsState(
                targetValue = if (armed) Color(0xFF2563EB) else Color(0xCC18181B),
                label = "exitPill"
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillColor,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (armed) "松手退出浏览" else "继续下滑退出",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Top HUD: floating glass info pill + frosted close circle
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xCC111827),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (images.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    contentColor = Color.White
                                ) {
                                    Text(
                                        text = "${currentIndex + 1}/${images.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = currentImage?.fileName ?: File(currentPath ?: "").name,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (currentScale > 1.05f) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color(0xFF93C5FD)
                                ) {
                                    Text(
                                        text = "${"%.1f".format(currentScale)}×",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        val folderName = currentPath?.let { File(it).parentFile?.name }.orEmpty()
                        val sub = listOfNotNull(
                            folderName.takeIf { it.isNotEmpty() },
                            resolutionText.takeIf { it.isNotEmpty() }
                        ).joinToString(" · ")
                        if (sub.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = sub,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC111827),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(42.dp).clickable { onDismiss() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Bottom HUD: floating frosted glass dock with icon + label items
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xD9111827),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    @Composable
                    fun DockAction(
                        icon: ImageVector,
                        label: String,
                        tint: Color = Color.White,
                        onClick: () -> Unit
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onClick)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }

                    val isFav = currentPath != null && currentPath in favoritePaths
                    DockAction(
                        icon = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        label = if (isFav) "已收藏" else "收藏",
                        tint = if (isFav) Color(0xFFFF6B81) else Color.White
                    ) {
                        val p = currentPath ?: return@DockAction
                        val nowFav = com.example.wallpaperchanger.data.preferences.FavoritesStore.toggle(context, p)
                        Toast.makeText(context, if (nowFav) "已添加到我的收藏" else "已取消收藏", Toast.LENGTH_SHORT).show()
                        if (favoritesOnly && !nowFav) {
                            images = images.filterNot { it.filePath == p }
                            if (images.isEmpty()) onDismiss()
                        }
                    }

                    DockAction(
                        icon = Icons.AutoMirrored.Filled.DriveFileMove,
                        label = "移动"
                    ) { showMoveSheet = true }

                    DockAction(
                        icon = Icons.Default.Delete,
                        label = "删除",
                        tint = Color(0xFFFCA5A5)
                    ) {
                        val p = currentPath ?: return@DockAction
                        val needConfirm = com.example.wallpaperchanger.data.preferences.AppPreferences
                            .getInstance(context.applicationContext).isConfirmDeleteImage()
                        if (needConfirm) confirmDelete = true else performDelete(p)
                    }

                    DockAction(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        label = "外部打开"
                    ) {
                        val p = currentPath ?: return@DockAction
                        val preferred = com.example.wallpaperchanger.core.storage.ExternalAppOpener.getPreferredPackage(context)
                        if (!preferred.isNullOrBlank()) {
                            com.example.wallpaperchanger.core.storage.ExternalAppOpener.openWithRawFilePath(context, p, preferred)
                        } else {
                            context.startActivity(
                                android.content.Intent(context, ShortcutPickerDialogActivity::class.java).apply {
                                    action = ShortcutHelper.ACTION_VIEW_ORIGINAL
                                    putExtra(ShortcutPickerDialogActivity.EXTRA_FILE_PATH, p)
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }

                    DockAction(
                        icon = Icons.Default.Wallpaper,
                        label = "设为壁纸",
                        tint = Color(0xFF93C5FD)
                    ) {
                        val p = currentPath ?: return@DockAction
                        com.example.wallpaperchanger.engine.WallpaperControlBus.requestDisplayPath(context, p)
                        Toast.makeText(context, "已设为当前壁纸", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        if (showMoveSheet && !currentPath.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(modifier = Modifier.padding(16.dp).navigationBarsPadding()) {
                    Text("移动到相册文件夹", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(folders, key = { it.id }) { folder ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            val res = com.example.wallpaperchanger.core.storage.WallpaperFileActions
                                                .moveWallpaper(context, currentPath, folder)
                                            res.onSuccess {
                                                Toast.makeText(context, "已移动到「${folder.displayName}」", Toast.LENGTH_SHORT).show()
                                                showMoveSheet = false
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "移动失败", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                            ) {
                                Text(folder.displayName, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FilledTonalButton(onClick = { showMoveSheet = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("取消")
                    }
                }
            }
        }

        if (confirmDelete && !currentPath.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .align(Alignment.Center)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("确认永久删除这张壁纸？", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { confirmDelete = false }, modifier = Modifier.weight(1f)) { Text("取消") }
                        FilledTonalButton(
                            onClick = { performDelete(currentPath) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.weight(1f)
                        ) { Text("确认删除") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParallaxDebugOverlayCard(
    initialTab: Int = 0,
    onBack: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val savedConfig by com.example.wallpaperchanger.engine.ParallaxConfigStore.state.collectAsState()
    val savedGlassConfig by com.example.wallpaperchanger.engine.LiquidGlassConfigStore.state.collectAsState()
    var config by remember(savedConfig) { mutableStateOf(savedConfig) }
    var glassConfig by remember(savedGlassConfig) { mutableStateOf(savedGlassConfig) }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 1)) }
    var alignTop by remember(activeTab) { mutableStateOf(activeTab == 1) }
    var activeSliderKey by remember { mutableStateOf<String?>(null) }
    var editingDockSlot by remember { mutableStateOf<com.example.wallpaperchanger.engine.CustomDockSlot?>(null) }

    LaunchedEffect(Unit) {
        config = com.example.wallpaperchanger.engine.ParallaxConfigStore.load(context)
        glassConfig = com.example.wallpaperchanger.engine.LiquidGlassConfigStore.load(context)
    }

    var lastNotifyMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }

    fun applyAndSave(next: com.example.wallpaperchanger.engine.ParallaxEffectConfig) {
        config = next
        val now = android.os.SystemClock.elapsedRealtime()
        val shouldNotify = activeSliderKey == null || (now - lastNotifyMs) >= 50L
        if (shouldNotify) lastNotifyMs = now
        com.example.wallpaperchanger.engine.ParallaxConfigStore.save(context, next, notifyService = shouldNotify)
    }

    fun applyAndSaveGlass(next: com.example.wallpaperchanger.engine.LiquidGlassBoxConfig) {
        glassConfig = next
        val now = android.os.SystemClock.elapsedRealtime()
        val shouldNotify = activeSliderKey == null || (now - lastNotifyMs) >= 50L
        if (shouldNotify) lastNotifyMs = now
        com.example.wallpaperchanger.engine.LiquidGlassConfigStore.save(context, next, notifyService = shouldNotify)
    }

    LaunchedEffect(activeSliderKey) {
        val showGuide = activeSliderKey == "pSceneOrigin" || activeSliderKey == "pSceneSpread"
        com.example.wallpaperchanger.engine.WallpaperControlBus.setSceneGuidePreview(context, showGuide)
        if (activeSliderKey == null) {
            if (activeTab == 0) {
                com.example.wallpaperchanger.engine.ParallaxConfigStore.save(context, config, notifyService = true)
            } else {
                com.example.wallpaperchanger.engine.LiquidGlassConfigStore.save(context, glassConfig, notifyService = true)
            }
        }
    }

    val isGhostDragging = activeSliderKey != null
    val chromeAlpha by animateFloatAsState(
        targetValue = if (isGhostDragging) 0f else 1f,
        label = "overlayGhostAlpha"
    )
    val cardBgAlpha by animateFloatAsState(
        targetValue = if (isGhostDragging) 0f else 0.88f,
        label = "overlayCardBgAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF141821).copy(alpha = cardBgAlpha),
        contentColor = Color.White,
        modifier = Modifier
            .align(if (alignTop) Alignment.TopCenter else Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = if (alignTop) 36.dp else 16.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(chromeAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (activeTab == 0) "重力粒子桌面调试" else "桌面玻璃 Dock 调试",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "拖动滑块自动隐藏弹窗，方便直观看效果",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (alignTop) "置底" else "置顶",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { alignTop = !alignTop }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "返回",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBack)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "关闭",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(chromeAlpha),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    label = { Text("粒子飘落") }
                )
                FilterChip(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    label = { Text("玻璃 Dock") }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(chromeAlpha),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeTab == 0) {
                    FilledTonalButton(
                        onClick = {
                            com.example.wallpaperchanger.engine.WallpaperControlBus.requestShakeParticles(context)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("模拟阵风", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            applyAndSave(com.example.wallpaperchanger.engine.ParallaxEffectConfig())
                            Toast.makeText(context, "已恢复默认粒子参数", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("恢复默认", maxLines = 1)
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            applyAndSaveGlass(
                                com.example.wallpaperchanger.engine.LiquidGlassBoxConfig(
                                    enabled = glassConfig.enabled,
                                    showBox = true,
                                    customSlots = glassConfig.customSlots
                                )
                            )
                            Toast.makeText(context, "已恢复默认玻璃 Dock 参数", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("恢复默认玻璃 Dock 参数", maxLines = 1)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState(), enabled = activeSliderKey == null),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (activeTab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .alpha(chromeAlpha),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.wallpaperchanger.engine.ParticlePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = config.particlePreset == preset,
                            onClick = { applyAndSave(config.copy(particlePreset = preset)) },
                            label = { Text(preset.label) }
                        )
                    }
                    config.customSlots.forEach { slot ->
                        FilterChip(
                            selected = false,
                            onClick = { applyAndSave(config.applyCustomSlot(slot)) },
                            label = { Text("★ ${slot.name}") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "删除${slot.name}",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            applyAndSave(config.deleteCustomSlot(slot.slotIndex))
                                            Toast.makeText(context, "已删除${slot.name}", Toast.LENGTH_SHORT).show()
                                        }
                                )
                            }
                        )
                    }
                    for (idx in 1..2) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                applyAndSave(config.saveToCustomSlot(idx))
                                Toast.makeText(context, "已保存预设 $idx", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text("+ 存预设$idx") }
                        )
                    }
                }

                if (config.particlePreset != com.example.wallpaperchanger.engine.ParticlePreset.OFF) {
                    OverlayGhostSliderRow(
                        key = "pSize",
                        activeKey = activeSliderKey,
                        label = "粒子大小",
                        valueText = "${(config.particleSizeScale * 100).roundToInt()}%",
                        value = config.particleSizeScale,
                        range = 0.5f..2.2f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSave(config.copy(particleSizeScale = (it * 100f).roundToInt() / 100f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "pCount",
                        activeKey = activeSliderKey,
                        label = "粒子数量",
                        valueText = "${config.particleCount}",
                        value = config.particleCount.toFloat(),
                        range = 10f..300f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSave(config.copy(particleCount = it.roundToInt().coerceIn(0, 300))) }
                    )
                    OverlayGhostSliderRow(
                        key = "pSpeed",
                        activeKey = activeSliderKey,
                        label = "下落速度",
                        valueText = "${(config.fallSpeedScale * 100).roundToInt()}%",
                        value = config.fallSpeedScale,
                        range = 0.3f..2.5f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSave(config.copy(fallSpeedScale = (it * 100f).roundToInt() / 100f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "pStack",
                        activeKey = activeSliderKey,
                        label = "堆积高度",
                        valueText = "${(config.maxStackHeightRatio * 100).roundToInt()}%",
                        value = config.maxStackHeightRatio,
                        range = 0.01f..0.12f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSave(config.copy(maxStackHeightRatio = (it * 100f).roundToInt() / 100f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "pCorner",
                        activeKey = activeSliderKey,
                        label = "底部圆角",
                        valueText = "${config.stackCornerRadiusDp.roundToInt()}dp",
                        value = config.stackCornerRadiusDp,
                        range = 0f..48f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSave(config.copy(stackCornerRadiusDp = it.roundToInt().toFloat())) }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = config.stackCornerConvex,
                            onClick = { applyAndSave(config.copy(stackCornerConvex = true)) },
                            label = { Text("正圆角（外凸）") }
                        )
                        FilterChip(
                            selected = !config.stackCornerConvex,
                            onClick = { applyAndSave(config.copy(stackCornerConvex = false)) },
                            label = { Text("反圆角（内凹）") }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.wallpaperchanger.engine.ParticleStackStyle.entries.forEach { style ->
                            FilterChip(
                                selected = config.stackStyle == style,
                                onClick = { applyAndSave(config.copy(stackStyle = style)) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.wallpaperchanger.engine.ParticleContainerMode.entries.forEach { cMode ->
                            FilterChip(
                                selected = config.containerMode == cMode,
                                onClick = { applyAndSave(config.copy(containerMode = cMode)) },
                                label = { Text(cMode.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("重力倾斜风吹效果", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = config.gravityWindEnabled,
                            onCheckedChange = { applyAndSave(config.copy(gravityWindEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("手部触摸粒子反馈", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = config.touchFeedbackEnabled,
                            onCheckedChange = { applyAndSave(config.copy(touchFeedbackEnabled = it)) }
                        )
                    }
                    if (config.touchFeedbackEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.wallpaperchanger.engine.ParticleTouchMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = config.touchFeedbackMode == mode,
                                    onClick = { applyAndSave(config.copy(touchFeedbackMode = mode)) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        OverlayGhostSliderRow(
                            key = "pTouchStrength",
                            activeKey = activeSliderKey,
                            label = "触摸反馈力度",
                            valueText = "${(config.touchFeedbackStrength * 100f).roundToInt()}%",
                            value = config.touchFeedbackStrength,
                            range = 0.3f..2.0f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(touchFeedbackStrength = (it * 100f).roundToInt() / 100f)) }
                        )
                        OverlayGhostSliderRow(
                            key = "pTouchRadius",
                            activeKey = activeSliderKey,
                            label = "触摸感应半径",
                            valueText = "${config.touchRadiusDp.roundToInt()}dp",
                            value = config.touchRadiusDp,
                            range = 60f..220f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(touchRadiusDp = it.roundToInt().toFloat())) }
                        )
                    }
                    if (config.containerMode == com.example.wallpaperchanger.engine.ParticleContainerMode.FULLSCREEN &&
                        (config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.FIREFLY ||
                        config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.KOI_POND ||
                        config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.BUBBLE ||
                        config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.AURORA_STAR ||
                        config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.BUTTERFLY ||
                        config.particlePreset == com.example.wallpaperchanger.engine.ParticlePreset.JELLYFISH)
                    ) {
                        OverlayGhostSliderRow(
                            key = "pSceneOrigin",
                            activeKey = activeSliderKey,
                            label = "底部出现位置",
                            valueText = "${(config.sceneOriginBottomRatio * 100f).roundToInt()}%",
                            value = config.sceneOriginBottomRatio,
                            range = 0f..0.80f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(sceneOriginBottomRatio = (it * 100f).roundToInt() / 100f)) }
                        )
                        OverlayGhostSliderRow(
                            key = "pSceneSpread",
                            activeKey = activeSliderKey,
                            label = "扩散最远距离",
                            valueText = "${(config.sceneSpreadRatio * 100f).roundToInt()}%",
                            value = config.sceneSpreadRatio,
                            range = 0.05f..1.0f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(sceneSpreadRatio = (it * 100f).roundToInt() / 100f)) }
                        )
                    }
                }
                } else {

                // Liquid Glass Box works standalone even when particles are OFF
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(chromeAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("桌面玻璃 Dock 栏", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Switch(
                        checked = glassConfig.enabled,
                        onCheckedChange = { applyAndSaveGlass(glassConfig.copy(enabled = it)) }
                    )
                }
                if (glassConfig.enabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.wallpaperchanger.engine.DockGlassStyle.entries.forEach { st ->
                            FilterChip(
                                selected = glassConfig.style == st,
                                onClick = { applyAndSaveGlass(glassConfig.copy(style = st)) },
                                label = { Text(st.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("显示玻璃框体", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.showBox,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(showBox = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("解锁渐显动效", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.unlockFadeInEnabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(unlockFadeInEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("自适应亮度护眼", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.adaptiveBrightnessEnabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(adaptiveBrightnessEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("自动提取壁纸色", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.autoWallpaperTintEnabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(autoWallpaperTintEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("自定义玻璃颜色", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.customTintEnabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(customTintEnabled = it)) }
                        )
                    }
                    if (glassConfig.customTintEnabled) {
                        val presetColors = listOf(
                            0xFFEAF4FFL to "冰晶白",
                            0xFF93C5FDL to "晴空蓝",
                            0xFFC4B5FDL to "极光紫",
                            0xFFFDA4AFL to "樱花粉",
                            0xFFFCD34DL to "香槟金",
                            0xFF6EE7B7L to "翡翠青",
                            0xFF1E293BL to "深曜黑"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            presetColors.forEach { (hex, label) ->
                                FilterChip(
                                    selected = glassConfig.customTintColorHex == hex,
                                    onClick = { applyAndSaveGlass(glassConfig.copy(customTintColorHex = hex)) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                        )
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("夜间自动切换暗夜曜石", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                        Switch(
                            checked = glassConfig.autoDarkDockEnabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(autoDarkDockEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.wallpaperchanger.engine.DockThemePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = { applyAndSaveGlass(glassConfig.applyThemePreset(preset)) },
                                label = { Text(preset.label) }
                            )
                        }
                        glassConfig.customSlots.forEach { slot ->
                            FilterChip(
                                selected = false,
                                onClick = { applyAndSaveGlass(glassConfig.applyCustomSlot(slot)) },
                                label = { Text("★ ${slot.name}") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "编辑${slot.name}",
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { editingDockSlot = slot }
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "删除${slot.name}",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable {
                                                applyAndSaveGlass(glassConfig.deleteCustomSlot(slot.slotIndex))
                                                Toast.makeText(context, "已删除${slot.name}", Toast.LENGTH_SHORT).show()
                                            }
                                    )
                                }
                            )
                        }
                        for (idx in 1..2) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    applyAndSaveGlass(glassConfig.saveToCustomSlot(idx))
                                    Toast.makeText(context, "已保存方案 $idx", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text("+ 存方案$idx") }
                            )
                        }
                    }
                    OverlayGhostSliderRow(
                        key = "sWidth",
                        activeKey = activeSliderKey,
                        label = "框体宽度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.widthRatio * 100f),
                        value = glassConfig.widthRatio,
                        range = 0.70f..1f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSaveGlass(glassConfig.copy(widthRatio = (it * 1000f).roundToInt() / 1000f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "sHeight",
                        activeKey = activeSliderKey,
                        label = "框体高度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.heightRatio * 100f),
                        value = glassConfig.heightRatio,
                        range = 0.06f..0.20f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSaveGlass(glassConfig.copy(heightRatio = (it * 1000f).roundToInt() / 1000f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "sX",
                        activeKey = activeSliderKey,
                        label = "框体左右位置",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.centerXRatio * 100f),
                        value = glassConfig.centerXRatio,
                        range = 0.35f..0.65f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = {
                            val pct = (it * 1000f).roundToInt() / 1000f
                            val snapped = if (kotlin.math.abs(pct - 0.50f) < 0.008f) 0.50f else pct
                            applyAndSaveGlass(glassConfig.copy(centerXRatio = snapped))
                        }
                    )
                    OverlayGhostSliderRow(
                        key = "sY",
                        activeKey = activeSliderKey,
                        label = "框体距底高度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.bottomMarginRatio * 100f),
                        value = glassConfig.bottomMarginRatio,
                        range = 0.01f..0.25f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSaveGlass(glassConfig.copy(bottomMarginRatio = (it * 1000f).roundToInt() / 1000f)) }
                    )
                    OverlayGhostSliderRow(
                        key = "sCorner",
                        activeKey = activeSliderKey,
                        label = "框体圆角",
                        valueText = String.format(java.util.Locale.US, "%.1fdp", glassConfig.cornerRadiusDp),
                        value = glassConfig.cornerRadiusDp,
                        range = 0f..120f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { applyAndSaveGlass(glassConfig.copy(cornerRadiusDp = (it * 10f).roundToInt() / 10f)) }
                    )
                    val mat = glassConfig.currentParams()
                    OverlayGhostSliderRow(
                        key = "sTint",
                        activeKey = activeSliderKey,
                        label = "${glassConfig.style.label} · 底色浓度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", mat.tintOpacity * 100f),
                        value = mat.tintOpacity,
                        range = 0f..0.60f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { v ->
                            applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(tintOpacity = (v * 1000f).roundToInt() / 1000f) })
                        }
                    )
                    OverlayGhostSliderRow(
                        key = "sBlur",
                        activeKey = activeSliderKey,
                        label = "${glassConfig.style.label} · 磨砂模糊",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", mat.blurIntensity * 100f),
                        value = mat.blurIntensity,
                        range = 0f..1.5f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { v ->
                            applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(blurIntensity = (v * 1000f).roundToInt() / 1000f) })
                        }
                    )
                    OverlayGhostSliderRow(
                        key = "sRefract",
                        activeKey = activeSliderKey,
                        label = "${glassConfig.style.label} · 边缘折射",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", mat.refractionStrength * 100f),
                        value = mat.refractionStrength,
                        range = 0f..2.5f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { v ->
                            applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(refractionStrength = (v * 1000f).roundToInt() / 1000f) })
                        }
                    )
                    if (glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.LIQUID_GLASS ||
                        glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.PRISMATIC_EDGE ||
                        glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.CRYSTAL_WATER ||
                        glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.AURORA_IRIDESCENT ||
                        glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.WARM_AMBER_GLASS
                    ) {
                        OverlayGhostSliderRow(
                            key = "sDisp",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 光谱色散",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.dispersionStrength * 100f),
                            value = mat.dispersionStrength,
                            range = 0f..2.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(dispersionStrength = (v * 1000f).roundToInt() / 1000f) })
                            }
                        )
                    }
                    if (glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.FROSTED_MATTE) {
                        OverlayGhostSliderRow(
                            key = "sGrain",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 噪点颗粒感",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.grainStrength * 100f),
                            value = mat.grainStrength,
                            range = 0f..1.0f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(grainStrength = (v * 1000f).roundToInt() / 1000f) })
                            }
                        )
                    }
                    OverlayGhostSliderRow(
                        key = "sRim",
                        activeKey = activeSliderKey,
                        label = "${glassConfig.style.label} · 高光边强度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", mat.rimIntensity * 100f),
                        value = mat.rimIntensity,
                        range = 0f..2.0f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { v ->
                            applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(rimIntensity = (v * 1000f).roundToInt() / 1000f) })
                        }
                    )
                    if (glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.HYPEROS_SOFT_LIGHT ||
                        glassConfig.style == com.example.wallpaperchanger.engine.DockGlassStyle.AURORA_IRIDESCENT
                    ) {
                        OverlayGhostSliderRow(
                            key = "sAmb",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 环境色融合",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.ambientTintStrength * 100f),
                            value = mat.ambientTintStrength,
                            range = 0f..0.45f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(ambientTintStrength = (v * 1000f).roundToInt() / 1000f) })
                            }
                        )
                    }
                    OverlayGhostSliderRow(
                        key = "sShadow",
                        activeKey = activeSliderKey,
                        label = "${glassConfig.style.label} · 投影深度",
                        valueText = String.format(java.util.Locale.US, "%.1f%%", mat.shadowOpacity * 100f),
                        value = mat.shadowOpacity,
                        range = 0f..0.60f,
                        onActiveChange = { activeSliderKey = it },
                        onValueChange = { v ->
                            applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(shadowOpacity = (v * 1000f).roundToInt() / 1000f) })
                        }
                    )
                }
                }
            }
        }
    }
    }

    editingDockSlot?.let { slot ->
        var nameInput by remember(slot.slotIndex) { mutableStateOf(slot.name) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { editingDockSlot = null }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1F2B),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "编辑 Dock 方案",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("方案名称") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "保存后将使用当前 Dock 位置与材质参数覆盖该方案",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.TextButton(
                            onClick = { editingDockSlot = null }
                        ) { Text("取消") }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                val saved = glassConfig.saveToCustomSlot(
                                    slot.slotIndex,
                                    nameInput.trim().ifEmpty { slot.name }
                                )
                                applyAndSaveGlass(saved)
                                editingDockSlot = null
                                Toast.makeText(context, "已更新 Dock 方案", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text("保存") }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayGhostSliderRow(
    key: String,
    activeKey: String?,
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onActiveChange: (String?) -> Unit,
    onValueChange: (Float) -> Unit
) {
    val visibleAlpha = if (activeKey == null || activeKey == key) 1f else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(visibleAlpha)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = Color.White, style = MaterialTheme.typography.labelMedium)
            Text(text = valueText, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
        }
        com.example.wallpaperchanger.ui.components.PrecisionSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            range = range,
            onDragStart = { onActiveChange(key) },
            onValueChange = {
                onActiveChange(key)
                onValueChange(it)
            },
            onValueChangeFinished = {
                onActiveChange(null)
            }
        )
    }
}
