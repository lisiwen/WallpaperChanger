package com.example.wallpaperchanger.engine

import android.content.Context
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.PlayHistoryEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperConfigEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import com.example.wallpaperchanger.data.preferences.AppPreferences
import com.example.wallpaperchanger.data.preferences.FavoritesStore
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
    private val rotationPrefs = appContext.getSharedPreferences("rotation_cursor_prefs", Context.MODE_PRIVATE)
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

            val favPaths = FavoritesStore.load(appContext)
            val favEnabled = FavoritesStore.enabledInRotation.value
            val favFolder = if (favPaths.isNotEmpty()) {
                WallpaperFolderEntity(
                    id = FAVORITES_VIRTUAL_FOLDER_ID,
                    groupId = -1L,
                    displayName = "我的收藏",
                    folderPath = "FAVORITES",
                    coverImagePath = favPaths.firstOrNull(),
                    imageCount = favPaths.size,
                    isEnabled = favEnabled
                )
            } else {
                null
            }

            val allEnabledFolders = dao.getAllFolders().filter { it.isEnabled && it.imageCount > 0 }
            val rawCandidates = when {
                !folderIdsOverride.isNullOrEmpty() -> {
                    val overrideSet = folderIdsOverride.toSet()
                    buildList {
                        if (FAVORITES_VIRTUAL_FOLDER_ID in overrideSet && favFolder != null) {
                            add(favFolder)
                        }
                        addAll(dao.getAllFolders().filter { it.id in overrideSet && it.imageCount > 0 })
                    }
                }
                groupIdOverride != null && groupIdOverride > 0L -> {
                    dao.getAllFolders().filter { it.groupId == groupIdOverride && it.imageCount > 0 }
                }
                config.activeFolderId == FAVORITES_VIRTUAL_FOLDER_ID -> {
                    listOfNotNull(favFolder)
                }
                config.activeFolderId > 0L -> {
                    dao.getAllFolders().filter { it.id == config.activeFolderId && it.imageCount > 0 }
                }
                else -> {
                    buildList {
                        if (favEnabled && favFolder != null) add(favFolder)
                        addAll(allEnabledFolders)
                    }
                }
            }

            val candidateFolders = if (rawCandidates.isNotEmpty()) {
                rawCandidates
            } else {
                val fallback = buildList {
                    if (favEnabled && favFolder != null) add(favFolder)
                    addAll(allEnabledFolders)
                }
                if (fallback.isEmpty()) {
                    return@withLock null
                }
                if (config.activeFolderId != -1L) {
                    dao.upsertConfig(config.copy(activeFolderId = -1L))
                }
                fallback
            }

            // Step 1: Select target folder based on folderMode
            val lastFolderId = rotationPrefs.getLong("last_folder_id", -1L)
            val selectedFolder = if (candidateFolders.size == 1) {
                candidateFolders.first()
            } else {
                when (folderMode) {
                    PlayMode.SEQUENTIAL -> {
                        val currentFolderIdx = candidateFolders.indexOfFirst { it.id == lastFolderId }
                            .takeIf { it >= 0 }
                            ?: candidateFolders.indexOfFirst {
                                config.currentWallpaperPath?.startsWith(it.folderPath + File.separator) == true
                            }
                        if (currentFolderIdx < 0) {
                            candidateFolders.first()
                        } else {
                            candidateFolders[(currentFolderIdx + 1).mod(candidateFolders.size)]
                        }
                    }

                    PlayMode.SHUFFLE_NO_REPEAT -> {
                        val validIds = candidateFolders.map { it.id }.toSet()
                        val rawQueue = rotationPrefs.getString("shuffled_folder_queue", "") ?: ""
                        var queue = rawQueue.split(",")
                            .mapNotNull { it.trim().toLongOrNull() }
                            .filter { it in validIds }
                            .toMutableList()
                        if (queue.isEmpty()) {
                            queue = candidateFolders.map { it.id }.shuffled().toMutableList()
                            if (queue.size > 1 && queue.first() == lastFolderId) {
                                queue.add(queue.removeAt(0))
                            }
                        }
                        val nextId = queue.removeAt(0)
                        rotationPrefs.edit()
                            .putString("shuffled_folder_queue", queue.joinToString(","))
                            .apply()
                        candidateFolders.firstOrNull { it.id == nextId } ?: candidateFolders.first()
                    }
                }
            }
            rotationPrefs.edit().putLong("last_folder_id", selectedFolder.id).apply()

            // Step 2: Select image inside selectedFolder based on imageMode (lazy File.isFile check)
            val availableImages = if (selectedFolder.id == FAVORITES_VIRTUAL_FOLDER_ID) {
                favPaths.mapIndexed { idx, p ->
                    val f = File(p)
                    WallpaperImageEntity(
                        id = -(idx + 1L),
                        folderId = FAVORITES_VIRTUAL_FOLDER_ID,
                        filePath = p,
                        fileName = f.name,
                        lastModified = f.lastModified(),
                        fileSize = f.length()
                    )
                }
            } else {
                dao.getImagesByFolder(selectedFolder.id)
            }
            if (availableImages.isEmpty()) {
                return@withLock null
            }

            val historyKey = selectedFolder.id
            var nextSequentialIndex = config.sequentialIndex
            val chosenPath = when (imageMode) {
                PlayMode.SEQUENTIAL -> {
                    val savedFolderIdx = rotationPrefs.getInt("folder_seq_idx_${selectedFolder.id}", -1)
                    val startIdx = if (savedFolderIdx >= 0) {
                        (savedFolderIdx + 1).mod(availableImages.size)
                    } else {
                        val curIdx = availableImages.indexOfFirst { it.filePath == config.currentWallpaperPath }
                        if (curIdx >= 0) (curIdx + 1).mod(availableImages.size) else 0
                    }
                    var pickedIdx = startIdx
                    var pickedPath: String? = null
                    val maxTries = minOf(12, availableImages.size)
                    for (offset in 0 until maxTries) {
                        val idx = (startIdx + offset).mod(availableImages.size)
                        val candidate = availableImages[idx].filePath
                        if (File(candidate).isFile) {
                            pickedIdx = idx
                            pickedPath = candidate
                            break
                        }
                    }
                    if (pickedPath == null) return@withLock null
                    nextSequentialIndex = pickedIdx
                    rotationPrefs.edit().putInt("folder_seq_idx_${selectedFolder.id}", pickedIdx).apply()
                    pickedPath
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
                    var pickedPath: String? = null
                    val pool = unplayed.toMutableList()
                    val maxTries = minOf(12, pool.size)
                    for (i in 0 until maxTries) {
                        val idx = Random.nextInt(pool.size)
                        val candidate = pool.removeAt(idx)
                        if (File(candidate.filePath).isFile) {
                            pickedPath = candidate.filePath
                            break
                        }
                    }
                    val finalPath = pickedPath ?: return@withLock null
                    dao.recordPlayed(
                        PlayHistoryEntity(
                            groupId = historyKey,
                            imagePath = finalPath,
                            playedAt = System.currentTimeMillis()
                        )
                    )
                    finalPath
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
        val fxOpts = prefs.readFxBehaviorOptionsMultiProcess()
        if (fxOpts.fxSequentialMode) {
            val fxCursor = rotationPrefs.getInt("fx_seq_cursor", 0)
            val easeCursor = rotationPrefs.getInt("ease_seq_cursor", 0)
            val result = WallpaperFxEngine.resolveSequentialSpec(
                selectedFxIdsCsv = config.selectedFxIdsCsv,
                selectedEaseIdsCsv = config.selectedEaseIdsCsv,
                durationMs = config.transitionDurationMs,
                elementScalePercent = config.fxElementScalePercent,
                fxIndex = fxCursor,
                easeIndex = easeCursor
            )
            rotationPrefs.edit()
                .putInt("fx_seq_cursor", result.nextFxIndex)
                .putInt("ease_seq_cursor", result.nextEaseIndex)
                .apply()
            return result.spec
        }
        return WallpaperFxEngine.resolveRandomSpec(
            selectedFxIdsCsv = config.selectedFxIdsCsv,
            selectedEaseIdsCsv = config.selectedEaseIdsCsv,
            durationMs = config.transitionDurationMs,
            elementScalePercent = config.fxElementScalePercent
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
        const val FAVORITES_VIRTUAL_FOLDER_ID = -2L

        @Volatile
        private var INSTANCE: WallpaperRepository? = null

        fun getInstance(context: Context): WallpaperRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WallpaperRepository(context).also { INSTANCE = it }
            }
        }
    }
}
