package com.example.wallpaperchanger.ui.screens.preview

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.wallpaperchanger.core.storage.WallpaperFileActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import com.example.wallpaperchanger.data.preferences.FavoritesStore
import com.example.wallpaperchanger.ui.components.OpenWithAppDialog
import com.example.wallpaperchanger.ui.viewmodel.WallpaperViewModel
import java.io.File

const val FAVORITES_FOLDER_ID = -2L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FolderPreviewScreen(
    folderId: Long,
    targetImagePath: String? = null,
    initialIndex: Int = 0,
    viewModel: WallpaperViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var folder by remember { mutableStateOf<WallpaperFolderEntity?>(null) }
    val allFolders by viewModel.allFolders.collectAsState()
    val favoritePaths by FavoritesStore.favorites.collectAsState()
    val dbImages by remember(folderId) {
        if (folderId == FAVORITES_FOLDER_ID) kotlinx.coroutines.flow.flowOf(emptyList())
        else viewModel.observeFolderImages(folderId)
    }.collectAsState(initial = emptyList())
    val favoriteImages by androidx.compose.runtime.produceState<List<WallpaperImageEntity>>(
        initialValue = emptyList(),
        folderId,
        favoritePaths
    ) {
        value = if (folderId == FAVORITES_FOLDER_ID) {
            withContext(Dispatchers.IO) {
                favoritePaths.mapIndexedNotNull { idx, path ->
                    val f = File(path)
                    if (f.isFile) {
                        WallpaperImageEntity(
                            id = -(idx + 1L),
                            folderId = FAVORITES_FOLDER_ID,
                            filePath = path,
                            fileName = f.name,
                            lastModified = f.lastModified(),
                            fileSize = f.length()
                        )
                    } else null
                }
            }
        } else {
            emptyList()
        }
    }
    val images = if (folderId == FAVORITES_FOLDER_ID) favoriteImages else dbImages

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { FavoritesStore.loadIfNeeded(context) }
    }

    val gridState = rememberLazyGridState()
    var didAutoLocate by remember(folderId, targetImagePath) { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<WallpaperImageEntity?>(null) }
    var openWithTargetPath by remember { mutableStateOf<String?>(null) }
    var moveTargetImage by remember { mutableStateOf<WallpaperImageEntity?>(null) }
    var deleteConfirmImage by remember { mutableStateOf<WallpaperImageEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    val confirmDeleteEnabled by viewModel.confirmDeleteImage.collectAsState()
    val viewerInfoAtBottom by viewModel.viewerInfoAtBottom.collectAsState()

    fun deleteWithUndoSnackbar(img: WallpaperImageEntity) {
        val curIdx = images.indexOfFirst { it.id == img.id }
        val nextFallback = images.getOrNull(curIdx + 1) ?: images.getOrNull(curIdx - 1)
        scope.launch {
            val stagedRes = WallpaperFileActions.stageDeleteForUndo(context, img.filePath)
            stagedRes.onSuccess { staged ->
                selectedImage = nextFallback
                val snackResult = snackbarHostState.showSnackbar(
                    message = "已删除「${img.fileName}」",
                    actionLabel = "撤销",
                    duration = SnackbarDuration.Short
                )
                if (snackResult == SnackbarResult.ActionPerformed) {
                    WallpaperFileActions.restoreStagedDelete(context, staged)
                } else {
                    withContext(Dispatchers.IO) { staged.trashFile.delete() }
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "删除失败")
            }
        }
    }

    fun requestDeleteImage(img: WallpaperImageEntity) {
        if (confirmDeleteEnabled) {
            deleteConfirmImage = img
        } else {
            deleteWithUndoSnackbar(img)
        }
    }

    LaunchedEffect(folderId) {
        folder = if (folderId == FAVORITES_FOLDER_ID) {
            WallpaperFolderEntity(
                id = FAVORITES_FOLDER_ID,
                groupId = -1L,
                displayName = "我的收藏",
                folderPath = "已收藏的壁纸",
                isEnabled = true
            )
        } else {
            viewModel.getFolderById(folderId)
        }
    }

    LaunchedEffect(images, targetImagePath, didAutoLocate) {
        if (!didAutoLocate && !targetImagePath.isNullOrBlank() && images.isNotEmpty()) {
            val fastMatch = images.getOrNull(initialIndex)?.takeIf { it.filePath == targetImagePath }
            val idx = if (fastMatch != null) {
                initialIndex
            } else {
                images.indexOfFirst { it.filePath == targetImagePath }
            }
            if (idx >= 0) {
                didAutoLocate = true
                gridState.scrollToItem(idx)
                selectedImage = images[idx]
            }
        }
    }

    val isMultiSelecting = selectedIds.isNotEmpty()
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (isMultiSelecting) {
                TopAppBar(
                    title = { Text("已选 ${selectedIds.size} 张", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "取消多选")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            selectedIds = if (selectedIds.size == images.size) emptySet() else images.map { it.id }.toSet()
                        }) {
                            Icon(Icons.Default.SelectAll, contentDescription = "全选")
                        }
                        IconButton(onClick = { showBatchMoveDialog = true }) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "批量移动")
                        }
                        IconButton(onClick = {
                            if (confirmDeleteEnabled) {
                                showBatchDeleteConfirm = true
                            } else {
                                val targets = images.filter { it.id in selectedIds }
                                selectedIds = emptySet()
                                scope.launch {
                                    targets.forEach { WallpaperFileActions.deleteWallpaper(context, it.filePath) }
                                    snackbarHostState.showSnackbar("已删除 ${targets.size} 张图片")
                                }
                            }
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "批量删除", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = folder?.displayName ?: "文件夹预览",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${images.size} 张图片 · ${folder?.folderPath.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        folder?.let { f ->
                            IconButton(onClick = { viewModel.rescanFolder(f) }) {
                                Icon(Icons.Default.Refresh, contentDescription = "重新扫描")
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (images.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "该文件夹内暂无支持的图片文件",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(images, key = { it.id }) { image ->
                    val isChecked = image.id in selectedIds
                    Box(
                        modifier = Modifier
                            .aspectRatio(0.65f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isChecked) 2.5.dp else 0.dp,
                                color = if (isChecked) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (isMultiSelecting) {
                                        selectedIds = if (isChecked) selectedIds - image.id else selectedIds + image.id
                                    } else {
                                        selectedImage = image
                                    }
                                },
                                onLongClick = {
                                    selectedIds = if (isChecked) selectedIds - image.id else selectedIds + image.id
                                }
                            )
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(image.filePath))
                                .crossfade(true)
                                .size(360)
                                .build(),
                            contentDescription = image.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isMultiSelecting) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isChecked) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isChecked) Color.White else Color.Black.copy(alpha = 0.35f))
                            )
                        }
                    }
                }
            }
        }
    }

    selectedImage?.let { activeImg ->
        val startIndex = remember(activeImg.id, images.size) {
            images.indexOfFirst { it.id == activeImg.id }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(
            initialPage = startIndex,
            pageCount = { images.size.coerceAtLeast(1) }
        )
        val currentImage = images.getOrNull(pagerState.currentPage) ?: activeImg
        val haptic = LocalHapticFeedback.current
        var showHud by remember { mutableStateOf(true) }
        var isVerticalDragging by remember { mutableStateOf(false) }
        var currentScale by remember(currentImage.id) { mutableFloatStateOf(1f) }
        var currentDimensions by remember(currentImage.filePath) { mutableStateOf<String?>(null) }
        var backdropAlpha by remember { mutableFloatStateOf(1f) }

        LaunchedEffect(currentImage.filePath) {
            currentDimensions = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(currentImage.filePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth}×${opts.outHeight}" else null
                }.getOrNull()
            }
        }

        LaunchedEffect(pagerState.currentPage, images.size) {
            images.getOrNull(pagerState.currentPage)?.let { selectedImage = it }
        }

        val fileSizeText = remember(currentImage.filePath, currentImage.fileSize) {
            val bytes = if (currentImage.fileSize > 0L) currentImage.fileSize else File(currentImage.filePath).length()
            Formatter.formatShortFileSize(context, bytes)
        }
        val folderLabel = folder?.displayName ?: File(currentImage.filePath).parentFile?.name.orEmpty()
        val folderPath = folder?.folderPath ?: File(currentImage.filePath).parent.orEmpty()
        val metaParts = buildList {
            add("${pagerState.currentPage + 1}/${images.size}")
            currentDimensions?.let { add(it) }
            add(fileSizeText)
            if (folderLabel.isNotBlank()) add(folderLabel)
        }.joinToString(" · ")

        Dialog(
            onDismissRequest = { selectedImage = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = backdropAlpha))
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isVerticalDragging && currentScale <= 1.05f,
                    key = { idx -> images.getOrNull(idx)?.id ?: idx },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageImage = images.getOrNull(page) ?: return@HorizontalPager
                    val dragAnim = remember(pageImage.id) { Animatable(0f) }
                    val dragOffsetY = dragAnim.value
                    var hapticTriggered by remember(pageImage.id) { mutableStateOf(false) }
                    var scale by remember(pageImage.id) { mutableFloatStateOf(1f) }
                    var panOffset by remember(pageImage.id) { mutableStateOf(Offset.Zero) }
                    val dragScale = if (scale < 1f) scale else (1f - (abs(dragOffsetY) / 1400f)).coerceIn(0.84f, 1f)
                    val dragAlpha = (1f - (abs(dragOffsetY) / 620f)).coerceIn(0.45f, 1f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(pageImage.id) {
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
                            .pointerInput(pageImage.id) {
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
                                            // Damped resistance when pinching below 1.0x so user feels the exit threshold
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
                                                    x = (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                    y = (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                                )
                                            } else {
                                                panOffset = Offset.Zero
                                            }
                                            if (page == pagerState.currentPage) currentScale = scale
                                            event.changes.forEach { it.consume() }
                                        } else if (pinchActive) {
                                            // Wait for all fingers to lift after pinch
                                            event.changes.forEach { it.consume() }
                                        } else if (scale > 1.05f) {
                                            val change = event.changes.first()
                                            val delta = change.position - change.previousPosition
                                            val maxX = (size.width * (scale - 1f)) / 2f
                                            val maxY = (size.height * (scale - 1f)) / 2f
                                            panOffset = Offset(
                                                x = (panOffset.x + delta.x).coerceIn(-maxX, maxX),
                                                y = (panOffset.y + delta.y).coerceIn(-maxY, maxY)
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
                                                if (verticalActive) {
                                                    isVerticalDragging = true
                                                }
                                            }
                                            if (verticalActive) {
                                                change.consume()
                                                val next = dragAnim.value + delta.y
                                                scope.launch { dragAnim.snapTo(next) }
                                                backdropAlpha = (1f - (abs(next) / 700f)).coerceIn(0.5f, 1f)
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
                                            backdropAlpha = 1f
                                            selectedImage = null
                                        } else if (scale < 1f) {
                                            scale = 1f
                                            panOffset = Offset.Zero
                                            if (page == pagerState.currentPage) currentScale = 1f
                                        }
                                    } else if (verticalActive) {
                                        val curY = dragAnim.value
                                        when {
                                            curY < -180f -> {
                                                scope.launch {
                                                    dragAnim.snapTo(0f)
                                                    backdropAlpha = 1f
                                                }
                                                requestDeleteImage(pageImage)
                                            }
                                            curY > 160f -> {
                                                backdropAlpha = 1f
                                                selectedImage = null
                                            }
                                            else -> {
                                                scope.launch {
                                                    backdropAlpha = 1f
                                                    dragAnim.animateTo(
                                                        0f,
                                                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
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
                                    scaleX = scale * dragScale
                                    scaleY = scale * dragScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y + dragOffsetY
                                    alpha = dragAlpha
                                }
                        )

                        if (scale < 0.96f) {
                            val armed = scale < 0.72f
                            val pillColor by animateColorAsState(
                                targetValue = if (armed) Color(0xFF2563EB) else Color(0xCC18181B),
                                label = "pinchExitPillColor"
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pillColor,
                                tonalElevation = 6.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 96.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (armed) "松手退出浏览" else "继续捏合退出浏览",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else if (dragOffsetY < -30f) {
                            val armed = dragOffsetY < -180f
                            val pillColor by animateColorAsState(
                                targetValue = if (armed) Color(0xFFDC2626) else Color(0xCC18181B),
                                label = "deletePillColor"
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pillColor,
                                tonalElevation = 6.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 96.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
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
                                label = "exitPillColor"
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
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (armed) "松手退出浏览" else "继续下滑退出",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.76f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedImage = null }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "关闭",
                                tint = Color.White
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentImage.fileName,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!viewerInfoAtBottom) {
                                Text(
                                    text = metaParts,
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = folderPath,
                                    color = Color.White.copy(alpha = 0.62f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${images.size}",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (currentScale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(
                                    text = String.format("%.1f×", currentScale),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val isFav = currentImage.filePath in favoritePaths
                        IconButton(onClick = {
                            val nowFav = FavoritesStore.toggle(context, currentImage.filePath)
                            scope.launch {
                                snackbarHostState.showSnackbar(if (nowFav) "已添加到我的收藏" else "已取消收藏")
                            }
                        }) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFav) "取消收藏" else "收藏",
                                tint = if (isFav) Color(0xFFFF6B81) else Color.White.copy(alpha = 0.88f)
                            )
                        }
                        IconButton(onClick = { viewModel.setViewerInfoAtBottom(!viewerInfoAtBottom) }) {
                            Icon(
                                Icons.Default.SwapVert,
                                contentDescription = if (viewerInfoAtBottom) "信息移至顶部" else "信息移至底部",
                                tint = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        if (viewerInfoAtBottom) {
                            Text(
                                text = metaParts,
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = folderPath,
                                color = Color.White.copy(alpha = 0.65f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.setWallpaperNow(currentImage.filePath)
                                    selectedImage = null
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("壁纸", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = { moveTargetImage = currentImage },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("移动", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = { requestDeleteImage(currentImage) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("删除", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val preferred = ExternalAppOpener.getPreferredPackage(context)
                                    if (!preferred.isNullOrBlank()) {
                                        ExternalAppOpener.openWithRawFilePath(context, currentImage.filePath, preferred)
                                    } else {
                                        openWithTargetPath = currentImage.filePath
                                    }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("打开", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    moveTargetImage?.let { image ->
        val destinations = allFolders.filter { it.id != folderId }
        AlertDialog(
            onDismissRequest = { moveTargetImage = null },
            title = { Text("移动到其他文件夹") },
            text = {
                if (destinations.isEmpty()) {
                    Text("暂无其他已导入文件夹，请先在图库中添加目标文件夹。")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(destinations, key = { it.id }) { target ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.moveWallpaperImage(image.filePath, target) { res ->
                                            if (res.isSuccess) {
                                                selectedImage = null
                                            }
                                        }
                                        moveTargetImage = null
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(target.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        target.folderPath,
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
            },
            confirmButton = {
                TextButton(onClick = { moveTargetImage = null }) { Text("取消") }
            }
        )
    }

    deleteConfirmImage?.let { image ->
        AlertDialog(
            onDismissRequest = { deleteConfirmImage = null },
            title = { Text("确认删除图片") },
            text = { Text("将从磁盘永久删除「${image.fileName}」，此操作不可恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteWallpaperImage(image.filePath) { res ->
                            if (res.isSuccess) {
                                selectedImage = null
                            }
                        }
                        deleteConfirmImage = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmImage = null }) { Text("取消") }
            }
        )
    }

    if (showBatchMoveDialog) {
        val destinations = allFolders.filter { it.id != folderId }
        val targets = images.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("批量移动 ${targets.size} 张图片") },
            text = {
                if (destinations.isEmpty()) {
                    Text("暂无其他已导入文件夹，请先在图库中添加目标文件夹。")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(destinations, key = { it.id }) { target ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBatchMoveDialog = false
                                        selectedIds = emptySet()
                                        scope.launch {
                                            var okCount = 0
                                            targets.forEach { img ->
                                                if (WallpaperFileActions.moveWallpaper(context, img.filePath, target).isSuccess) {
                                                    okCount++
                                                }
                                            }
                                            snackbarHostState.showSnackbar("已移动 $okCount 张图片到「${target.displayName}」")
                                        }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(target.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        target.folderPath,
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
            },
            confirmButton = {
                TextButton(onClick = { showBatchMoveDialog = false }) { Text("取消") }
            }
        )
    }

    if (showBatchDeleteConfirm) {
        val targets = images.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("确认批量删除 ${targets.size} 张图片") },
            text = { Text("将从磁盘永久删除所选图片，此操作不可恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatchDeleteConfirm = false
                        selectedIds = emptySet()
                        scope.launch {
                            var okCount = 0
                            targets.forEach { img ->
                                if (WallpaperFileActions.deleteWallpaper(context, img.filePath).isSuccess) {
                                    okCount++
                                }
                            }
                            snackbarHostState.showSnackbar("已删除 $okCount 张图片")
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("取消") }
            }
        )
    }

    openWithTargetPath?.let { path ->
        OpenWithAppDialog(
            filePath = path,
            onDismiss = { openWithTargetPath = null }
        )
    }
}
