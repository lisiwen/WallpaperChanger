package com.example.wallpaperchanger.ui.screens.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class FolderItemUi(
    val file: File,
    val imageCount: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalFolderBrowserScreen(
    targetGroupName: String,
    onBack: () -> Unit,
    onConfirmSelection: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val rootPath = remember { FolderScanner.getExternalStorageRoot().absolutePath }
    var currentPath by remember { mutableStateOf(rootPath) }
    var hasPermission by remember { mutableStateOf(StoragePermissionHelper.hasAllFilesAccess()) }

    var isLoading by remember { mutableStateOf(false) }
    val folderItems = remember { mutableStateListOf<FolderItemUi>() }
    var currentDirImageCount by remember { mutableStateOf(0) }
    val selectedPaths = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(currentPath, hasPermission) {
        if (!hasPermission) return@LaunchedEffect
        isLoading = true
        val (items, selfCount) = withContext(Dispatchers.IO) {
            val dirs = FolderScanner.listSubdirectories(currentPath)
            val uiList = dirs.map { dir ->
                FolderItemUi(dir, FolderScanner.countImagesInFolder(dir.absolutePath))
            }
            val countHere = FolderScanner.countImagesInFolder(currentPath)
            uiList to countHere
        }
        folderItems.clear()
        folderItems.addAll(items)
        currentDirImageCount = selfCount
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "选择壁纸文件夹",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "导入到：$targetGroupName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        bottomBar = {
            if (hasPermission) {
                Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已选 ${selectedPaths.size} 个文件夹",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "当前目录含 $currentDirImageCount 张图片",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (selectedPaths.containsKey(currentPath)) {
                                    selectedPaths.remove(currentPath)
                                } else {
                                    selectedPaths[currentPath] = true
                                }
                            }
                        ) {
                            Text(
                                if (selectedPaths.containsKey(currentPath)) "取消当前" else "选当前目录"
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = selectedPaths.isNotEmpty(),
                            onClick = { onConfirmSelection(selectedPaths.keys.toList()) }
                        ) {
                            Text("导入")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "需要「所有文件访问权限」",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "瞬幕需要直接读取设备真实路径下的本地图片文件夹，请授予所有文件访问权限后点击刷新。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = {
                            context.startActivity(
                                StoragePermissionHelper.createAllFilesAccessIntent(context)
                            )
                        }) {
                            Text("前往授权")
                        }
                        OutlinedButton(onClick = {
                            hasPermission = StoragePermissionHelper.hasAllFilesAccess()
                        }) {
                            Text("已授权，刷新")
                        }
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Quick jump chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickDirs = listOf(
                    "根目录" to rootPath,
                    "Pictures" to "$rootPath/Pictures",
                    "DCIM" to "$rootPath/DCIM",
                    "Download" to "$rootPath/Download"
                )
                quickDirs.forEach { (label, path) ->
                    if (File(path).exists()) {
                        AssistChip(
                            onClick = { currentPath = path },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Current path + Up button
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val parent = File(currentPath).parentFile
                    val canGoUp = currentPath != rootPath && parent != null && parent.canRead()
                    IconButton(
                        enabled = canGoUp,
                        onClick = {
                            if (parent != null) currentPath = parent.absolutePath
                        }
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "上级目录")
                    }
                    Text(
                        text = currentPath,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedPaths.containsKey(currentPath)) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "已选当前目录",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider()

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (folderItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "当前目录下没有子文件夹\n可直接点击底部「选当前目录」导入此文件夹内的 $currentDirImageCount 张图片",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(folderItems, key = { it.file.absolutePath }) { item ->
                        val path = item.file.absolutePath
                        val isChecked = selectedPaths.containsKey(path)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentPath = path }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.file.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (item.imageCount > 0) {
                                        "${item.imageCount} 张图片"
                                    } else {
                                        "无直接图片（可点入查看子目录）"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        selectedPaths[path] = true
                                    } else {
                                        selectedPaths.remove(path)
                                    }
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 56.dp))
                    }
                }
            }
        }
    }
}
