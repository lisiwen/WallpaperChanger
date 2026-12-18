package com.example.wallpaperchanger.scheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.core.storage.WallpaperFileActions
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository

class WallpaperChangeWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        WallpaperFileActions.cleanupOldTrash(applicationContext)

        val config = WallpaperRepository.getInstance(applicationContext).getOrCreateConfig()
        if (config.isPaused) {
            return Result.success()
        }

        autoRescanFoldersIfNeeded()

        val matchedGroupId = ScenarioRuleEvaluator.evaluateTargetGroup(applicationContext)
        if (matchedGroupId != null) {
            WallpaperControlBus.requestSwitchGroup(applicationContext, matchedGroupId)
        } else {
            WallpaperControlBus.requestNextWallpaper(applicationContext)
        }
        return Result.success()
    }

    private suspend fun autoRescanFoldersIfNeeded() {
        WallpaperFileActions.cleanupOldTrash(applicationContext)

        val config = WallpaperRepository.getInstance(applicationContext).getOrCreateConfig()
        if (config.autoRescanHours <= 0) return

        val thresholdMs = config.autoRescanHours * 3_600_000L
        val now = System.currentTimeMillis()
        val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
        val folders = dao.getAllFolders()
        for (folder in folders) {
            if (folder.isEnabled && (now - folder.lastScannedAt) >= thresholdMs) {
                val images = FolderScanner.scanFolder(folder.id, folder.folderPath)
                dao.replaceImagesForFolder(folder.id, images, now)
            }
        }
    }
}
