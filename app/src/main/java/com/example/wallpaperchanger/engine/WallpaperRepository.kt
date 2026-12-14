package com.example.wallpaperchanger.engine

import android.content.Context
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.PlayHistoryEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperConfigEntity
import com.example.wallpaperchanger.data.preferences.AppPreferences
import com.example.wallpaperchanger.data.preferences.PlayMode
import com.example.wallpaperchanger.data.preferences.TransitionEffect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.random.Random

class WallpaperRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val db = WallpaperDatabase.getInstance(appContext)
    private val dao = db.wallpaperDao()
    private val prefs = AppPreferences.getInstance(appContext)
    private val selectionMutex = Mutex()

    suspend fun getOrCreateConfig(): WallpaperConfigEntity {
        val existing = dao.getConfig()
        if (existing != null) return existing
        val snap = prefs.readSnapshot()
        val initial = WallpaperConfigEntity(
            id = 1,
            currentWallpaperPath = snap.currentWallpaperPath,
            activeGroupId = snap.activeGroupId,
            activeFolderId = -1L,
            folderPlayModeName = PlayMode.SHUFFLE_NO_REPEAT.name,
            playModeName = snap.playMode.name,
            transitionEffectName = snap.transitionEffect.name,
            intervalMinutes = snap.intervalMinutes,
            changeOnUnlock = snap.changeOnUnlock,
            changeOnDoubleTap = snap.changeOnDoubleTap,
            sequentialIndex = snap.sequentialIndex,
            lastChangedTimestamp = snap.lastChangedTimestamp
        )
        dao.upsertConfig(initial)
        return initial
    }

    suspend fun updateConfig(transform: (WallpaperConfigEntity) -> WallpaperConfigEntity): WallpaperConfigEntity {
        return selectionMutex.withLock {
            val current = getOrCreateConfig()
            val updated = transform(current)
            dao.upsertConfig(updated)
            syncToPrefs(updated)
            updated
        }
    }

    /**
     * Two-level wallpaper selection:
     * 1. Folder level: [folderPlayModeName] (SEQUENTIAL across folders vs SHUFFLE_NO_REPEAT)
     * 2. Image level: [playModeName] (SEQUENTIAL inside folder vs SHUFFLE_NO_REPEAT)
     */
    suspend fun pickNextWallpaper(
        groupIdOverride: Long? = null,
        folderIdsOverride: List<Long>? = null
    ): String? {
        return selectionMutex.withLock {
            db.ensureDefaultGroup()
            val config = getOrCreateConfig()

            val folderMode = PlayMode.entries.firstOrNull { it.name == config.folderPlayModeName }
                ?: PlayMode.SHUFFLE_NO_REPEAT
            val imageMode = PlayMode.entries.firstOrNull { it.name == config.playModeName }
                ?: PlayMode.SHUFFLE_NO_REPEAT

            val allEnabledFolders = dao.getAllFolders().filter { it.isEnabled && it.imageCount > 0 }
            val candidateFolders = when {
                !folderIdsOverride.isNullOrEmpty() -> {
                    val overrideSet = folderIdsOverride.toSet()
                    dao.getAllFolders().filter { it.id in overrideSet && it.imageCount > 0 }
                }
                config.activeFolderId > 0L -> {
                    dao.getAllFolders().filter { it.id == config.activeFolderId && it.imageCount > 0 }
                }
                else -> allEnabledFolders
            }

            if (candidateFolders.isEmpty()) {
                return@withLock null
            }

            // Step 1: Select target folder based on folderMode
            val selectedFolder = if (candidateFolders.size == 1) {
                candidateFolders.first()
            } else {
                when (folderMode) {
                    PlayMode.SEQUENTIAL -> {
                        val currentFolderIdx = candidateFolders.indexOfFirst {
                            config.currentWallpaperPath?.startsWith(it.folderPath + File.separator) == true
                        }
                        if (currentFolderIdx < 0) {
                            candidateFolders.first()
                        } else {
                            // Stay in current folder if it still has unplayed images, else advance
                            val curFolder = candidateFolders[currentFolderIdx]
                            val curImages = dao.getImagesByFolder(curFolder.id).filter { File(it.filePath).isFile }
                            val playedInCur = dao.getPlayedPaths(curFolder.id).toHashSet()
                            val hasMoreInCur = when (imageMode) {
                                PlayMode.SHUFFLE_NO_REPEAT -> curImages.any { it.filePath !in playedInCur }
                                PlayMode.SEQUENTIAL -> {
                                    val imgIdx = curImages.indexOfFirst { it.filePath == config.currentWallpaperPath }
                                    imgIdx in 0 until (curImages.size - 1)
                                }
                            }
                            if (hasMoreInCur) {
                                curFolder
                            } else {
                                dao.clearHistoryForGroup(curFolder.id)
                                candidateFolders[(currentFolderIdx + 1).mod(candidateFolders.size)]
                            }
                        }
                    }

                    PlayMode.SHUFFLE_NO_REPEAT -> {
                        candidateFolders[Random.nextInt(candidateFolders.size)]
                    }
                }
            }

            // Step 2: Select image inside selectedFolder based on imageMode
            val availableImages = dao.getImagesByFolder(selectedFolder.id)
                .filter { File(it.filePath).isFile }
            if (availableImages.isEmpty()) {
                return@withLock null
            }

            val historyKey = selectedFolder.id
            var nextSequentialIndex = config.sequentialIndex
            val chosenPath = when (imageMode) {
                PlayMode.SEQUENTIAL -> {
                    val curIdx = availableImages.indexOfFirst { it.filePath == config.currentWallpaperPath }
                    nextSequentialIndex = if (curIdx >= 0) {
                        (curIdx + 1).mod(availableImages.size)
                    } else {
                        0
                    }
                    availableImages[nextSequentialIndex].filePath
                }

                PlayMode.SHUFFLE_NO_REPEAT -> {
                    val playedSet = dao.getPlayedPaths(historyKey).toHashSet()
                    var unplayed = availableImages.filter { it.filePath !in playedSet }
                    if (unplayed.isEmpty()) {
                        dao.clearHistoryForGroup(historyKey)
                        unplayed = if (availableImages.size > 1 && config.currentWallpaperPath != null) {
                            availableImages.filter { it.filePath != config.currentWallpaperPath }
                                .ifEmpty { availableImages }
                        } else {
                            availableImages
                        }
                    }
                    val picked = unplayed[Random.nextInt(unplayed.size)]
                    dao.recordPlayed(
                        PlayHistoryEntity(
                            groupId = historyKey,
                            imagePath = picked.filePath,
                            playedAt = System.currentTimeMillis()
                        )
                    )
                    picked.filePath
                }
            }

            val updated = config.copy(
                currentWallpaperPath = chosenPath,
                sequentialIndex = nextSequentialIndex,
                lastChangedTimestamp = System.currentTimeMillis()
            )
            dao.upsertConfig(updated)
            syncToPrefs(updated)
            WallpaperControlBus.notifyWallpaperStateChanged(appContext, chosenPath)
            chosenPath
        }
    }

    suspend fun recordDisplayedWallpaper(filePath: String) {
        selectionMutex.withLock {
            val config = getOrCreateConfig()
            val updated = config.copy(
                currentWallpaperPath = filePath,
                lastChangedTimestamp = System.currentTimeMillis()
            )
            dao.upsertConfig(updated)
            syncToPrefs(updated)
            WallpaperControlBus.notifyWallpaperStateChanged(appContext, filePath)
        }
    }

    suspend fun getTransitionEffect(): TransitionEffect {
        val config = getOrCreateConfig()
        val configured = TransitionEffect.entries.firstOrNull { it.name == config.transitionEffectName }
            ?: TransitionEffect.CROSSFADE
        return if (configured == TransitionEffect.RANDOM) {
            val pool = TransitionEffect.concreteEffects()
            pool[Random.nextInt(pool.size)]
        } else {
            configured
        }
    }

    suspend fun resolveNextFxSpec(): ResolvedFxSpec {
        val config = getOrCreateConfig()
        return WallpaperFxEngine.resolveRandomSpec(
            selectedFxIdsCsv = config.selectedFxIdsCsv,
            selectedEaseIdsCsv = config.selectedEaseIdsCsv,
            durationMs = config.transitionDurationMs
        )
    }

    private fun syncToPrefs(config: WallpaperConfigEntity) {
        prefs.setCurrentWallpaperPath(config.currentWallpaperPath)
        prefs.setActiveGroupId(config.activeGroupId)
        PlayMode.entries.firstOrNull { it.name == config.playModeName }?.let { prefs.setPlayMode(it) }
        TransitionEffect.entries.firstOrNull { it.name == config.transitionEffectName }?.let {
            prefs.setTransitionEffect(it)
        }
        prefs.setIntervalMinutes(config.intervalMinutes)
        prefs.setChangeOnUnlock(config.changeOnUnlock)
        prefs.setChangeOnDoubleTap(config.changeOnDoubleTap)
        prefs.setSequentialIndex(config.sequentialIndex)
    }

    companion object {
        @Volatile
        private var INSTANCE: WallpaperRepository? = null

        fun getInstance(context: Context): WallpaperRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WallpaperRepository(context).also { INSTANCE = it }
            }
        }
    }
}
