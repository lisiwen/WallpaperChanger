package com.example.wallpaperchanger.core.storage

import android.content.Context
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import com.example.wallpaperchanger.data.preferences.FavoritesStore
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class WallpaperLocateResult(
    val folderId: Long,
    val targetFilePath: String,
    val estimatedIndex: Int
)

object WallpaperFileActions {

    suspend fun locateWallpaper(context: Context, filePath: String?): WallpaperLocateResult? =
        withContext(Dispatchers.IO) {
            if (filePath.isNullOrBlank()) return@withContext null
            val dao = WallpaperDatabase.getInstance(context.applicationContext).wallpaperDao()
            val img = dao.getImageByPath(filePath)
            if (img != null) {
                val pos = dao.getImagePositionInFolder(img.folderId, img.fileName)
                return@withContext WallpaperLocateResult(
                    folderId = img.folderId,
                    targetFilePath = img.filePath,
                    estimatedIndex = pos.coerceAtLeast(0)
                )
            }
            val parentPath = File(filePath).parent
            if (!parentPath.isNullOrBlank()) {
                val folder = dao.getFolderByPath(parentPath)
                if (folder != null) {
                    return@withContext WallpaperLocateResult(
                        folderId = folder.id,
                        targetFilePath = filePath,
                        estimatedIndex = 0
                    )
                }
            }
            null
        }

    suspend fun moveWallpaper(
        context: Context,
        sourcePath: String,
        targetFolder: WallpaperFolderEntity
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val srcFile = File(sourcePath)
            require(srcFile.exists() && srcFile.isFile) { "源文件不存在" }
            val dstDir = File(targetFolder.folderPath)
            require(dstDir.exists() || dstDir.mkdirs()) { "目标文件夹不可访问" }
            if (srcFile.parentFile?.absolutePath == dstDir.absolutePath) {
                return@runCatching sourcePath
            }

            var dstFile = File(dstDir, srcFile.name)
            if (dstFile.exists()) {
                val base = srcFile.nameWithoutExtension
                val ext = srcFile.extension
                var idx = 1
                while (dstFile.exists()) {
                    val candidateName = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
                    dstFile = File(dstDir, candidateName)
                    idx++
                }
            }

            val moved = srcFile.renameTo(dstFile) || run {
                srcFile.inputStream().use { input ->
                    dstFile.outputStream().use { output -> input.copyTo(output) }
                }
                srcFile.delete()
            }
            check(moved && dstFile.exists()) { "移动文件失败，请检查存储权限" }

            val dao = WallpaperDatabase.getInstance(appContext).wallpaperDao()
            val oldEntity = dao.getImageByPath(sourcePath)
            val now = System.currentTimeMillis()
            if (oldEntity != null) {
                val oldFolderId = oldEntity.folderId
                dao.deleteImageById(oldEntity.id)
                dao.insertImage(
                    WallpaperImageEntity(
                        folderId = targetFolder.id,
                        filePath = dstFile.absolutePath,
                        fileName = dstFile.name,
                        lastModified = dstFile.lastModified(),
                        fileSize = dstFile.length()
                    )
                )
                refreshFolderCount(dao, oldFolderId, now)
                refreshFolderCount(dao, targetFolder.id, now)
            } else {
                dao.insertImage(
                    WallpaperImageEntity(
                        folderId = targetFolder.id,
                        filePath = dstFile.absolutePath,
                        fileName = dstFile.name,
                        lastModified = dstFile.lastModified(),
                        fileSize = dstFile.length()
                    )
                )
                refreshFolderCount(dao, targetFolder.id, now)
            }

            FavoritesStore.replacePath(appContext, sourcePath, dstFile.absolutePath)

            val repo = WallpaperRepository.getInstance(appContext)
            val cfg = repo.getOrCreateConfig()
            if (cfg.currentWallpaperPath == sourcePath) {
                repo.updateConfig { it.copy(currentWallpaperPath = dstFile.absolutePath) }
                WallpaperControlBus.notifyWallpaperStateChanged(appContext, dstFile.absolutePath)
                WallpaperControlBus.notifySettingsChanged(appContext)
            }
            dstFile.absolutePath
        }
    }

    suspend fun deleteWallpaper(
        context: Context,
        filePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val file = File(filePath)
            val deletedOnDisk = if (file.exists()) file.delete() else true
            check(deletedOnDisk) { "删除文件失败，请检查存储权限" }

            val dao = WallpaperDatabase.getInstance(appContext).wallpaperDao()
            val existing = dao.getImageByPath(filePath)
            if (existing != null) {
                val folderId = existing.folderId
                dao.deleteImageById(existing.id)
                refreshFolderCount(dao, folderId, System.currentTimeMillis())
            } else {
                dao.deleteImageByPath(filePath)
            }

            FavoritesStore.remove(appContext, filePath)

            val repo = WallpaperRepository.getInstance(appContext)
            val cfg = repo.getOrCreateConfig()
            val wasCurrent = cfg.currentWallpaperPath == filePath
            if (wasCurrent) {
                WallpaperControlBus.requestNextWallpaper(appContext)
            }
            wasCurrent
        }
    }

    data class StagedUndoDelete(
        val originalEntity: WallpaperImageEntity?,
        val originalPath: String,
        val trashFile: File
    )

    suspend fun stageDeleteForUndo(context: Context, filePath: String): Result<StagedUndoDelete> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val src = File(filePath)
                require(src.exists() && src.isFile) { "文件不存在" }
                val trashDir = File(appContext.cacheDir, "trash_undo").apply { mkdirs() }
                val trashFile = File(trashDir, "${System.currentTimeMillis()}_${src.name}")
                val moved = src.renameTo(trashFile) || run {
                    src.inputStream().use { inp -> trashFile.outputStream().use { out -> inp.copyTo(out) } }
                    src.delete()
                }
                check(moved && trashFile.exists()) { "删除失败，请检查存储权限" }

                val dao = WallpaperDatabase.getInstance(appContext).wallpaperDao()
                val existing = dao.getImageByPath(filePath)
                if (existing != null) {
                    dao.deleteImageById(existing.id)
                    refreshFolderCount(dao, existing.folderId, System.currentTimeMillis())
                } else {
                    dao.deleteImageByPath(filePath)
                }
                val repo = WallpaperRepository.getInstance(appContext)
                if (repo.getOrCreateConfig().currentWallpaperPath == filePath) {
                    WallpaperControlBus.requestNextWallpaper(appContext)
                }
                StagedUndoDelete(existing, filePath, trashFile)
            }
        }

    suspend fun restoreStagedDelete(context: Context, staged: StagedUndoDelete): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val dst = File(staged.originalPath)
                dst.parentFile?.mkdirs()
                val restored = staged.trashFile.renameTo(dst) || run {
                    staged.trashFile.inputStream().use { inp -> dst.outputStream().use { out -> inp.copyTo(out) } }
                    staged.trashFile.delete()
                }
                check(restored && dst.exists()) { "恢复失败" }
                val dao = WallpaperDatabase.getInstance(appContext).wallpaperDao()
                staged.originalEntity?.let { ent ->
                    dao.insertImage(ent.copy(id = 0L))
                    refreshFolderCount(dao, ent.folderId, System.currentTimeMillis())
                }
                Unit
            }
        }

    private suspend fun refreshFolderCount(
        dao: com.example.wallpaperchanger.data.local.dao.WallpaperDao,
        folderId: Long,
        now: Long
    ) {
        val count = dao.getImageCountInFolder(folderId)
        val cover = dao.getFirstImagePathInFolder(folderId)
        dao.updateFolderScanInfo(folderId, count, now, cover)
    }

    fun cleanupOldTrash(context: Context, maxAgeMs: Long = 24 * 60 * 60 * 1000L) {
        try {
            val trashDir = File(context.applicationContext.cacheDir, "trash_undo")
            if (!trashDir.exists() || !trashDir.isDirectory) return
            val cutoff = System.currentTimeMillis() - maxAgeMs
            trashDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) {
                    f.delete()
                }
            }
        } catch (_: Throwable) {
        }
    }
}
