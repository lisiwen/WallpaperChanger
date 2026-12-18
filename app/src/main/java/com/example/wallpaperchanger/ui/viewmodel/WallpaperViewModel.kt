package com.example.wallpaperchanger.ui.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.GroupWithFolders
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleType
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import com.example.wallpaperchanger.data.local.entity.TodoItemEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperConfigEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperGroupEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperImageEntity
import com.example.wallpaperchanger.data.preferences.AppPreferences
import com.example.wallpaperchanger.data.preferences.PlayMode
import com.example.wallpaperchanger.data.preferences.ThemeMode
import com.example.wallpaperchanger.data.preferences.TransitionEffect
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.scheduler.AlarmRuleScheduler
import com.example.wallpaperchanger.scheduler.WallpaperScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = WallpaperDatabase.getInstance(appContext)
    private val dao = db.wallpaperDao()
    private val repository = WallpaperRepository.getInstance(appContext)

    val groupsWithFolders: StateFlow<List<GroupWithFolders>> = dao.observeGroupsWithFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val configState: StateFlow<WallpaperConfigEntity> = dao.observeConfig()
        .map { it ?: WallpaperConfigEntity() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            WallpaperConfigEntity()
        )

    val activeImageCount: StateFlow<Int> = dao.observeEnabledFolderImageCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val allFolders: StateFlow<List<WallpaperFolderEntity>> = dao.observeAllFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scheduledAlarmRules: StateFlow<List<ScheduledAlarmRuleEntity>> = dao.observeScheduledAlarmRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scheduleRules: StateFlow<List<ScheduleRuleEntity>> = dao.observeAllRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _fxBehaviorOptions = MutableStateFlow(
        com.example.wallpaperchanger.data.preferences.AppPreferences
            .getInstance(appContext)
            .readFxBehaviorOptionsMultiProcess()
    )
    val fxBehaviorOptions: StateFlow<com.example.wallpaperchanger.data.preferences.FxBehaviorOptions> =
        _fxBehaviorOptions.asStateFlow()

    private val _confirmDeleteImage = MutableStateFlow(AppPreferences.getInstance(appContext).isConfirmDeleteImage())
    val confirmDeleteImage: StateFlow<Boolean> = _confirmDeleteImage.asStateFlow()

    fun setConfirmDeleteImage(enabled: Boolean) {
        AppPreferences.getInstance(appContext).setConfirmDeleteImage(enabled)
        _confirmDeleteImage.value = enabled
    }

    private val _viewerInfoAtBottom = MutableStateFlow(AppPreferences.getInstance(appContext).isViewerInfoAtBottom())
    val viewerInfoAtBottom: StateFlow<Boolean> = _viewerInfoAtBottom.asStateFlow()

    fun setViewerInfoAtBottom(atBottom: Boolean) {
        AppPreferences.getInstance(appContext).setViewerInfoAtBottom(atBottom)
        _viewerInfoAtBottom.value = atBottom
    }

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == WallpaperControlBus.ACTION_WALLPAPER_STATE_CHANGED) {
                AppPreferences.getInstance(appContext).reload()
            }
        }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            db.ensureDefaultGroup()
            repository.getOrCreateConfig()
        }
        ContextCompat.registerReceiver(
            appContext,
            stateReceiver,
            IntentFilter(WallpaperControlBus.ACTION_WALLPAPER_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onCleared() {
        try {
            appContext.unregisterReceiver(stateReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onCleared()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun postMessage(message: String) {
        _statusMessage.value = message
    }

    // --- Group Operations ---

    fun createGroup(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.getAllGroups()
            val maxOrder = existing.maxOfOrNull { it.sortOrder } ?: 0
            dao.insertGroup(
                WallpaperGroupEntity(
                    name = trimmed,
                    isEnabled = true,
                    sortOrder = maxOrder + 1
                )
            )
            _statusMessage.value = "已创建分组「$trimmed」"
        }
    }

    fun renameGroup(group: WallpaperGroupEntity, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.updateGroup(group.copy(name = trimmed))
            _statusMessage.value = "已重命名为「$trimmed」"
        }
    }

    fun setGroupEnabled(groupId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.setGroupEnabled(groupId, enabled)
        }
    }

    fun deleteGroup(group: WallpaperGroupEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteGroup(group)
            val cfg = repository.getOrCreateConfig()
            if (cfg.activeGroupId == group.id) {
                repository.updateConfig { it.copy(activeGroupId = AppPreferences.ALL_GROUPS_ID) }
            }
            db.ensureDefaultGroup()
            _statusMessage.value = "已删除分组「${group.name}」"
        }
    }

    fun setActiveGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(activeGroupId = groupId) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    // --- Folder Operations ---

    fun importFoldersToGroup(groupId: Long, folderPaths: List<String>) {
        if (folderPaths.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            val importedCount = withContext(Dispatchers.IO) {
                var totalImages = 0
                for (path in folderPaths) {
                    val dir = File(path)
                    if (!dir.exists() || !dir.isDirectory) continue
                    val existing = dao.getFoldersByGroup(groupId).firstOrNull { it.folderPath == path }
                    val folderId = if (existing != null) {
                        existing.id
                    } else {
                        dao.insertFolder(
                            WallpaperFolderEntity(
                                groupId = groupId,
                                folderPath = path,
                                displayName = dir.name.ifBlank { path },
                                isEnabled = true
                            )
                        )
                    }
                    if (folderId > 0L) {
                        val images = FolderScanner.scanFolder(folderId, path)
                        dao.replaceImagesForFolder(folderId, images, System.currentTimeMillis())
                        totalImages += images.size
                    }
                }
                totalImages
            }
            _isScanning.value = false
            _statusMessage.value = "已导入 ${folderPaths.size} 个文件夹，共扫描 $importedCount 张图片"
        }
    }

    fun rescanFolder(folder: WallpaperFolderEntity) {
        viewModelScope.launch {
            _isScanning.value = true
            val count = withContext(Dispatchers.IO) {
                val images = FolderScanner.scanFolder(folder.id, folder.folderPath)
                dao.replaceImagesForFolder(folder.id, images, System.currentTimeMillis())
                images.size
            }
            _isScanning.value = false
            _statusMessage.value = "「${folder.displayName}」刷新完成，共 $count 张图片"
        }
    }

    fun setFolderEnabled(folderId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.setFolderEnabled(folderId, enabled)
        }
    }

    fun deleteFolder(folder: WallpaperFolderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteFolder(folder)
            _statusMessage.value = "已移除文件夹「${folder.displayName}」"
        }
    }

    fun observeFolderImages(folderId: Long): Flow<List<WallpaperImageEntity>> {
        return dao.observeImagesByFolder(folderId)
    }

    suspend fun getFolderById(folderId: Long): WallpaperFolderEntity? {
        return withContext(Dispatchers.IO) { dao.getFolderById(folderId) }
    }

    // --- Wallpaper Switching ---

    fun setWallpaperNow(filePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.recordDisplayedWallpaper(filePath)
            WallpaperControlBus.requestDisplayPath(appContext, filePath)
        }
        _statusMessage.value = "已发送切换指令到动态壁纸引擎"
    }

    fun switchToNextWallpaper() {
        WallpaperControlBus.requestNextWallpaper(appContext)
    }

    fun switchToGroupAndNext(groupId: Long) {
        WallpaperControlBus.requestSwitchGroup(appContext, groupId)
    }

    // --- Automation Settings ---

    fun updatePlayMode(mode: PlayMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(playModeName = mode.name) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateFolderPlayMode(mode: PlayMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(folderPlayModeName = mode.name) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateTransitionEffect(effect: TransitionEffect) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(transitionEffectName = effect.name) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateFxSelection(fxIds: List<Int>, easeIds: List<Int>, durationMs: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig {
                it.copy(
                    selectedFxIdsCsv = fxIds.sorted().joinToString(","),
                    selectedEaseIdsCsv = easeIds.sorted().joinToString(","),
                    transitionDurationMs = durationMs.coerceIn(100, 10_000)
                )
            }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateFxElementScale(scalePercent: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig {
                it.copy(fxElementScalePercent = scalePercent.coerceIn(25, 150))
            }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateFxBehaviorOptions(
        sequentialMode: Boolean = _fxBehaviorOptions.value.fxSequentialMode,
        debugLevel: com.example.wallpaperchanger.data.preferences.FxDebugLevel = _fxBehaviorOptions.value.fxDebugLevel
    ) {
        val next = com.example.wallpaperchanger.data.preferences.FxBehaviorOptions(
            fxSequentialMode = sequentialMode,
            fxDebugLevel = debugLevel
        )
        _fxBehaviorOptions.value = next
        viewModelScope.launch(Dispatchers.IO) {
            com.example.wallpaperchanger.data.preferences.AppPreferences
                .getInstance(appContext)
                .writeFxBehaviorOptionsMultiProcess(next)
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateIntervalMinutes(minutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(intervalMinutes = minutes) }
            WallpaperScheduler.schedulePeriodicChange(appContext, minutes)
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateChangeOnUnlock(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(changeOnUnlock = enabled) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateChangeOnDoubleTap(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(changeOnDoubleTap = enabled) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateScaleMode(mode: WallpaperScaleMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(scaleModeName = mode.name) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(themeModeName = mode.name) }
        }
    }

    fun updateForcePortrait(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(forcePortrait = enabled) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateGravityParallax(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(gravityParallaxEnabled = enabled) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateGravityParallaxIntensity(percent: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(gravityParallaxIntensity = percent.coerceIn(50, 250)) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateGravityOptions(
        is3dEnabled: Boolean? = null,
        rollEnabled: Boolean? = null,
        specularEnabled: Boolean? = null,
        specularIntensity: Int? = null,
        sensitivityPercent: Int? = null,
        autoCenterEnabled: Boolean? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { cfg ->
                cfg.copy(
                    gravity3dEnabled = is3dEnabled ?: cfg.gravity3dEnabled,
                    gravityRollEnabled = rollEnabled ?: cfg.gravityRollEnabled,
                    gravitySpecularEnabled = specularEnabled ?: cfg.gravitySpecularEnabled,
                    gravitySpecularIntensity = specularIntensity?.coerceIn(5, 80) ?: cfg.gravitySpecularIntensity,
                    gravitySensitivityPercent = sensitivityPercent?.coerceIn(50, 200) ?: cfg.gravitySensitivityPercent,
                    gravityAutoCenterEnabled = autoCenterEnabled ?: cfg.gravityAutoCenterEnabled
                )
            }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateAutoRescanHours(hours: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(autoRescanHours = hours.coerceAtLeast(0)) }
        }
    }

    fun updateDimPercent(percent: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(dimPercent = percent.coerceIn(0, 80)) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun updateWallpaperMaterial(materialName: String, alphaPercent: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { cfg ->
                cfg.copy(
                    wallpaperMaterialName = materialName,
                    wallpaperMaterialAlpha = alphaPercent?.coerceIn(0, 100) ?: cfg.wallpaperMaterialAlpha
                )
            }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun rescanAllFolders() {
        viewModelScope.launch {
            _isScanning.value = true
            val (folderCount, imageCount) = withContext(Dispatchers.IO) {
                val folders = dao.getAllFolders()
                var totalImages = 0
                val now = System.currentTimeMillis()
                for (folder in folders) {
                    val images = FolderScanner.scanFolder(folder.id, folder.folderPath)
                    dao.replaceImagesForFolder(folder.id, images, now)
                    totalImages += images.size
                }
                folders.size to totalImages
            }
            _isScanning.value = false
            _statusMessage.value = "已重新扫描 $folderCount 个文件夹，共 $imageCount 张图片"
        }
    }

    // --- Scenario Rules ---

    fun addScheduleRule(
        name: String,
        ruleType: ScheduleRuleType,
        conditionValue: String,
        targetGroupId: Long
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertRule(
                ScheduleRuleEntity(
                    name = name.trim().ifEmpty { "场景规则" },
                    ruleType = ruleType,
                    conditionValue = conditionValue.trim(),
                    targetGroupId = targetGroupId,
                    isEnabled = true
                )
            )
            _statusMessage.value = "已添加场景规则"
        }
    }

    fun setRuleEnabled(ruleId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.setRuleEnabled(ruleId, enabled)
        }
    }

    fun importFoldersToDefault(folderPaths: List<String>) {
        viewModelScope.launch {
            val defaultGroupId = withContext(Dispatchers.IO) { db.ensureDefaultGroup() }
            importFoldersToGroup(defaultGroupId, folderPaths)
        }
    }

    fun setActiveFolder(folderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateConfig { it.copy(activeFolderId = folderId) }
            WallpaperControlBus.notifySettingsChanged(appContext)
        }
    }

    fun switchToFolderAndNext(folderId: Long) {
        WallpaperControlBus.requestSwitchFolders(appContext, listOf(folderId))
    }

    fun addScheduledAlarmRule(
        name: String,
        hour: Int,
        minute: Int,
        daysOfWeekMask: Int,
        folderIds: List<Long>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val rule = ScheduledAlarmRuleEntity(
                name = name.trim().ifEmpty { String.format("%02d:%02d 定时壁纸", hour, minute) },
                hour = hour,
                minute = minute,
                daysOfWeekMask = daysOfWeekMask,
                folderIdsCsv = folderIds.joinToString(","),
                isEnabled = true
            )
            val id = dao.insertScheduledAlarmRule(rule)
            AlarmRuleScheduler.scheduleRule(appContext, rule.copy(id = id))
            _statusMessage.value = "已添加定时切换规则"
        }
    }

    fun setScheduledAlarmRuleEnabled(rule: ScheduledAlarmRuleEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = rule.copy(isEnabled = enabled)
            dao.updateScheduledAlarmRule(updated)
            if (enabled) {
                AlarmRuleScheduler.scheduleRule(appContext, updated)
            } else {
                AlarmRuleScheduler.cancelRule(appContext, rule.id)
            }
        }
    }

    fun deleteScheduledAlarmRule(rule: ScheduledAlarmRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            AlarmRuleScheduler.cancelRule(appContext, rule.id)
            dao.deleteScheduledAlarmRule(rule)
        }
    }

    fun deleteRule(rule: ScheduleRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteRule(rule)
        }
    }

    suspend fun locateWallpaper(filePath: String?): com.example.wallpaperchanger.core.storage.WallpaperLocateResult? {
        return com.example.wallpaperchanger.core.storage.WallpaperFileActions.locateWallpaper(appContext, filePath)
    }

    fun moveWallpaperImage(
        sourcePath: String,
        targetFolder: WallpaperFolderEntity,
        onComplete: (Result<String>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = com.example.wallpaperchanger.core.storage.WallpaperFileActions.moveWallpaper(
                appContext,
                sourcePath,
                targetFolder
            )
            result.onSuccess {
                _statusMessage.value = "已移动到「${targetFolder.displayName}」"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "移动失败"
            }
            onComplete(result)
        }
    }

    fun deleteWallpaperImage(
        filePath: String,
        onComplete: (Result<Boolean>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = com.example.wallpaperchanger.core.storage.WallpaperFileActions.deleteWallpaper(
                appContext,
                filePath
            )
            result.onSuccess {
                _statusMessage.value = "已删除壁纸文件"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "删除失败"
            }
            onComplete(result)
        }
    }
}
