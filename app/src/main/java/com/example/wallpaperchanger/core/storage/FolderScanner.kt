package com.example.wallpaperchanger.core.storage

import android.os.Environment
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import java.io.File
import java.util.Locale

object FolderScanner {

    val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun getExternalStorageRoot(): File = Environment.getExternalStorageDirectory()

    fun isSupportedImage(file: File): Boolean {
        if (!file.isFile || file.isHidden || file.name.startsWith(".")) return false
        val ext = file.extension.lowercase(Locale.ROOT)
        return ext in SUPPORTED_EXTENSIONS
    }

    fun scanFolder(folderId: Long, folderPath: String): List<WallpaperImageEntity> {
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            return emptyList()
        }
        val files = dir.listFiles() ?: return emptyList()
        return files
            .asSequence()
            .filter { isSupportedImage(it) }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .map { file ->
                WallpaperImageEntity(
                    folderId = folderId,
                    filePath = file.absolutePath,
                    fileName = file.name,
                    lastModified = file.lastModified(),
                    fileSize = file.length()
                )
            }
            .toList()
    }

    fun listSubdirectories(dirPath: String): List<File> {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            return emptyList()
        }
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isDirectory && !it.isHidden && !it.name.startsWith(".") }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun countImagesInFolder(dirPath: String): Int {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) {
            return 0
        }
        return (dir.listFiles() ?: emptyArray()).count { isSupportedImage(it) }
    }
}
