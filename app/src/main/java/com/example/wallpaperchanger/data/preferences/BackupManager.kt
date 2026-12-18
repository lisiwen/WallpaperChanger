package com.example.wallpaperchanger.data.preferences

import android.content.Context
import android.net.Uri
import com.example.wallpaperchanger.core.storage.FolderScanner
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperFolderEntity
import com.example.wallpaperchanger.data.local.entity.WallpaperGroupEntity
import com.example.wallpaperchanger.engine.DockGlassStyle
import com.example.wallpaperchanger.engine.FolderEffectBinding
import com.example.wallpaperchanger.engine.FolderEffectBindingStore
import com.example.wallpaperchanger.engine.LiquidGlassConfigStore
import com.example.wallpaperchanger.engine.ParallaxConfigStore
import com.example.wallpaperchanger.engine.ParticlePreset
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.scheduler.AlarmRuleScheduler
import com.example.wallpaperchanger.scheduler.WallpaperScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Exports and imports all WallpaperChanger settings, groups/folders, alarm rules,
 * favorites, 3D particle config, and Liquid Glass Dock config as a single JSON file.
 */
object BackupManager {

    private const val BACKUP_VERSION = 1

    suspend fun exportToUri(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val db = WallpaperDatabase.getInstance(appCtx)
            val dao = db.wallpaperDao()
            val config = WallpaperRepository.getInstance(appCtx).getOrCreateConfig()
            val groups = dao.getAllGroups()
            val folders = dao.getAllFolders()
            val alarms = dao.observeScheduledAlarmRules().first()
            val disp = AppPreferences.getInstance(appCtx).readDisplayOptionsMultiProcess()
            val favs = FavoritesStore.load(appCtx)
            val favEnabled = FavoritesStore.enabledInRotation.value

            val folderIdToPath = folders.associate { it.id to it.folderPath }
            val groupIdToName = groups.associate { it.id to it.name }

            val configJson = JSONObject().apply {
                put("folderPlayModeName", config.folderPlayModeName)
                put("playModeName", config.playModeName)
                put("transitionEffectName", config.transitionEffectName)
                put("selectedFxIdsCsv", config.selectedFxIdsCsv)
                put("selectedEaseIdsCsv", config.selectedEaseIdsCsv)
                put("transitionDurationMs", config.transitionDurationMs)
                put("fxElementScalePercent", config.fxElementScalePercent)
                put("scaleModeName", config.scaleModeName)
                put("themeModeName", config.themeModeName)
                put("forcePortrait", config.forcePortrait)
                put("gravityParallaxEnabled", config.gravityParallaxEnabled)
                put("gravityParallaxIntensity", config.gravityParallaxIntensity)
                put("gravity3dEnabled", config.gravity3dEnabled)
                put("gravityRollEnabled", config.gravityRollEnabled)
                put("gravitySpecularEnabled", config.gravitySpecularEnabled)
                put("gravitySpecularIntensity", config.gravitySpecularIntensity)
                put("gravitySensitivityPercent", config.gravitySensitivityPercent)
                put("gravityAutoCenterEnabled", config.gravityAutoCenterEnabled)
                put("autoRescanHours", config.autoRescanHours)
                put("dimPercent", config.dimPercent)
                put("wallpaperMaterialName", config.wallpaperMaterialName)
                put("wallpaperMaterialAlpha", config.wallpaperMaterialAlpha)
                put("intervalMinutes", config.intervalMinutes)
                put("changeOnUnlock", config.changeOnUnlock)
                put("changeOnDoubleTap", config.changeOnDoubleTap)
                put("isPaused", config.isPaused)
            }

            val groupsArr = JSONArray().apply {
                groups.forEach { g ->
                    put(JSONObject().apply {
                        put("name", g.name)
                        put("isEnabled", g.isEnabled)
                        put("sortOrder", g.sortOrder)
                    })
                }
            }

            val foldersArr = JSONArray().apply {
                folders.forEach { f ->
                    put(JSONObject().apply {
                        put("groupName", groupIdToName[f.groupId] ?: "默认壁纸库")
                        put("folderPath", f.folderPath)
                        put("displayName", f.displayName)
                        put("isEnabled", f.isEnabled)
                    })
                }
            }

            val alarmsArr = JSONArray().apply {
                alarms.forEach { a ->
                    val folderPathsArr = JSONArray().apply {
                        a.getFolderIds().mapNotNull { folderIdToPath[it] }.forEach { put(it) }
                    }
                    put(JSONObject().apply {
                        put("name", a.name)
                        put("hour", a.hour)
                        put("minute", a.minute)
                        put("daysOfWeekMask", a.daysOfWeekMask)
                        put("isEnabled", a.isEnabled)
                        put("folderPaths", folderPathsArr)
                    })
                }
            }

            val dispJson = JSONObject().apply {
                put("landscapeWallpaperMode", disp.landscapeWallpaperMode.name)
                put("autoRotateAngle", disp.autoRotateAngle)
                put("autoRotateMirror", disp.autoRotateMirror)
                put("fitBlurBackgroundEnabled", disp.fitBlurBackgroundEnabled)
                put("fitBlurStrength", disp.fitBlurStrength)
            }

            val glassFile = File(appCtx.filesDir, "liquid_glass_box_config.json")
            val glassJson = if (glassFile.exists()) {
                runCatching { JSONObject(glassFile.readText()) }.getOrNull()
            } else null

            val parallaxFile = File(appCtx.filesDir, "parallax_3d_config.json")
            val parallaxJson = if (parallaxFile.exists()) {
                runCatching { JSONObject(parallaxFile.readText()) }.getOrNull()
            } else null

            val favJson = JSONObject().apply {
                put("enabledInRotation", favEnabled)
                put("paths", JSONArray().apply { favs.forEach { put(it) } })
            }

            val bindings = FolderEffectBindingStore.load(appCtx)
            val bindingsArr = JSONArray().apply {
                bindings.values.forEach { b ->
                    put(JSONObject().apply {
                        put("folderId", b.folderId)
                        folderIdToPath[b.folderId]?.let { put("folderPath", it) }
                        b.particlePreset?.let { put("particlePreset", it.name) }
                        b.dockStyle?.let { put("dockStyle", it.name) }
                    })
                }
            }

            val root = JSONObject().apply {
                put("version", BACKUP_VERSION)
                put("exportedAt", System.currentTimeMillis())
                put("config", configJson)
                put("groups", groupsArr)
                put("folders", foldersArr)
                put("alarms", alarmsArr)
                put("displayOptions", dispJson)
                if (glassJson != null) put("liquidGlass", glassJson)
                if (parallaxJson != null) put("parallax3d", parallaxJson)
                put("favorites", favJson)
                put("folderEffectBindings", bindingsArr)
            }

            val out = appCtx.contentResolver.openOutputStream(uri)
                ?: error("无法写入目标文件")
            out.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
            Unit
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val raw = appCtx.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("无法读取备份文件")

            val root = JSONObject(raw)
            val db = WallpaperDatabase.getInstance(appCtx)
            val dao = db.wallpaperDao()
            val repo = WallpaperRepository.getInstance(appCtx)

            // 1. Groups & Folders
            val existingGroups = dao.getAllGroups().associateBy { it.name }.toMutableMap()
            root.optJSONArray("groups")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val gObj = arr.optJSONObject(i) ?: continue
                    val name = gObj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    if (name !in existingGroups) {
                        val id = dao.insertGroup(
                            WallpaperGroupEntity(
                                name = name,
                                isEnabled = gObj.optBoolean("isEnabled", true),
                                sortOrder = gObj.optInt("sortOrder", i)
                            )
                        )
                        existingGroups[name] = WallpaperGroupEntity(id = id, name = name)
                    }
                }
            }
            val defaultGroupId = db.ensureDefaultGroup()

            var restoredFolders = 0
            val folderPathToId = dao.getAllFolders().associate { it.folderPath to it.id }.toMutableMap()
            root.optJSONArray("folders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val fObj = arr.optJSONObject(i) ?: continue
                    val path = fObj.optString("folderPath").takeIf { it.isNotBlank() } ?: continue
                    if (!File(path).isDirectory) continue
                    val groupName = fObj.optString("groupName")
                    val groupId = existingGroups[groupName]?.id ?: defaultGroupId
                    val existing = dao.getFolderByPath(path)
                    val folderId = if (existing != null) {
                        dao.setFolderEnabled(existing.id, fObj.optBoolean("isEnabled", true))
                        existing.id
                    } else {
                        dao.insertFolder(
                            WallpaperFolderEntity(
                                groupId = groupId,
                                folderPath = path,
                                displayName = fObj.optString("displayName", File(path).name),
                                isEnabled = fObj.optBoolean("isEnabled", true)
                            )
                        )
                    }
                    if (folderId > 0L) {
                        val images = FolderScanner.scanFolder(folderId, path)
                        dao.replaceImagesForFolder(folderId, images, System.currentTimeMillis())
                        folderPathToId[path] = folderId
                        restoredFolders++
                    }
                }
            }

            // 2. Config
            root.optJSONObject("config")?.let { cObj ->
                val updated = repo.updateConfig { cur ->
                    cur.copy(
                        folderPlayModeName = cObj.optString("folderPlayModeName", cur.folderPlayModeName),
                        playModeName = cObj.optString("playModeName", cur.playModeName),
                        transitionEffectName = cObj.optString("transitionEffectName", cur.transitionEffectName),
                        selectedFxIdsCsv = cObj.optString("selectedFxIdsCsv", cur.selectedFxIdsCsv),
                        selectedEaseIdsCsv = cObj.optString("selectedEaseIdsCsv", cur.selectedEaseIdsCsv),
                        transitionDurationMs = cObj.optInt("transitionDurationMs", cur.transitionDurationMs),
                        fxElementScalePercent = cObj.optInt("fxElementScalePercent", cur.fxElementScalePercent),
                        scaleModeName = cObj.optString("scaleModeName", cur.scaleModeName),
                        themeModeName = cObj.optString("themeModeName", cur.themeModeName),
                        forcePortrait = cObj.optBoolean("forcePortrait", cur.forcePortrait),
                        gravityParallaxEnabled = cObj.optBoolean("gravityParallaxEnabled", cur.gravityParallaxEnabled),
                        gravityParallaxIntensity = cObj.optInt("gravityParallaxIntensity", cur.gravityParallaxIntensity),
                        gravity3dEnabled = cObj.optBoolean("gravity3dEnabled", cur.gravity3dEnabled),
                        gravityRollEnabled = cObj.optBoolean("gravityRollEnabled", cur.gravityRollEnabled),
                        gravitySpecularEnabled = cObj.optBoolean("gravitySpecularEnabled", cur.gravitySpecularEnabled),
                        gravitySpecularIntensity = cObj.optInt("gravitySpecularIntensity", cur.gravitySpecularIntensity),
                        gravitySensitivityPercent = cObj.optInt("gravitySensitivityPercent", cur.gravitySensitivityPercent),
                        gravityAutoCenterEnabled = cObj.optBoolean("gravityAutoCenterEnabled", cur.gravityAutoCenterEnabled),
                        autoRescanHours = cObj.optInt("autoRescanHours", cur.autoRescanHours),
                        dimPercent = cObj.optInt("dimPercent", cur.dimPercent),
                        wallpaperMaterialName = cObj.optString("wallpaperMaterialName", cur.wallpaperMaterialName),
                        wallpaperMaterialAlpha = cObj.optInt("wallpaperMaterialAlpha", cur.wallpaperMaterialAlpha),
                        intervalMinutes = cObj.optInt("intervalMinutes", cur.intervalMinutes),
                        changeOnUnlock = cObj.optBoolean("changeOnUnlock", cur.changeOnUnlock),
                        changeOnDoubleTap = cObj.optBoolean("changeOnDoubleTap", cur.changeOnDoubleTap),
                        isPaused = cObj.optBoolean("isPaused", cur.isPaused)
                    )
                }
                WallpaperScheduler.schedulePeriodicChange(appCtx, updated.intervalMinutes)
            }

            // 3. Alarms
            root.optJSONArray("alarms")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val aObj = arr.optJSONObject(i) ?: continue
                    val pathsArr = aObj.optJSONArray("folderPaths")
                    val ids = buildList {
                        if (pathsArr != null) {
                            for (j in 0 until pathsArr.length()) {
                                val p = pathsArr.optString(j)
                                folderPathToId[p]?.let { add(it) }
                            }
                        }
                    }
                    dao.insertScheduledAlarmRule(
                        ScheduledAlarmRuleEntity(
                            name = aObj.optString("name", "定时切换"),
                            hour = aObj.optInt("hour", 8).coerceIn(0, 23),
                            minute = aObj.optInt("minute", 0).coerceIn(0, 59),
                            daysOfWeekMask = aObj.optInt("daysOfWeekMask", ScheduledAlarmRuleEntity.ALL_DAYS_MASK),
                            folderIdsCsv = ids.joinToString(","),
                            isEnabled = aObj.optBoolean("isEnabled", true)
                        )
                    )
                }
                AlarmRuleScheduler.rescheduleAllEnabled(appCtx)
            }

            // 4. Display Options
            root.optJSONObject("displayOptions")?.let { dObj ->
                val prefs = AppPreferences.getInstance(appCtx)
                val modeName = dObj.optString("landscapeWallpaperMode", LandscapeWallpaperMode.FILL_CENTER.name)
                val mode = LandscapeWallpaperMode.entries.firstOrNull { it.name == modeName }
                    ?: LandscapeWallpaperMode.FILL_CENTER
                prefs.setLandscapeWallpaperMode(mode)
                prefs.setAutoRotateAngle(dObj.optInt("autoRotateAngle", 90))
                prefs.setAutoRotateMirror(dObj.optBoolean("autoRotateMirror", false))
                prefs.setFitBlurBackgroundEnabled(dObj.optBoolean("fitBlurBackgroundEnabled", true))
                prefs.setFitBlurStrength(dObj.optInt("fitBlurStrength", 45))
            }

            // 5. Liquid Glass & Parallax 3D
            root.optJSONObject("liquidGlass")?.let { gObj ->
                File(appCtx.filesDir, "liquid_glass_box_config.json").writeText(gObj.toString())
                LiquidGlassConfigStore.load(appCtx)
            }
            root.optJSONObject("parallax3d")?.let { pObj ->
                File(appCtx.filesDir, "parallax_3d_config.json").writeText(pObj.toString())
                ParallaxConfigStore.load(appCtx)
            }

            // 6. Favorites
            root.optJSONObject("favorites")?.let { fObj ->
                val enabled = fObj.optBoolean("enabledInRotation", false)
                val pArr = fObj.optJSONArray("paths")
                val paths = buildList {
                    if (pArr != null) {
                        for (i in 0 until pArr.length()) {
                            val p = pArr.optString(i)
                            if (p.isNotBlank() && File(p).isFile) add(p)
                        }
                    }
                }
                FavoritesStore.replaceAll(appCtx, paths, enabled)
            }

            // 7. Folder Effect Bindings
            root.optJSONArray("folderEffectBindings")?.let { arr ->
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val bObj = arr.optJSONObject(i) ?: continue
                        val origId = bObj.optLong("folderId", 0L)
                        val fPath = bObj.optString("folderPath")
                        val targetId = if (origId == WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID) {
                            WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID
                        } else {
                            folderPathToId[fPath] ?: continue
                        }
                        val pPreset = bObj.optString("particlePreset").takeIf { it.isNotBlank() }?.let { n ->
                            ParticlePreset.entries.firstOrNull { it.name == n }
                        }
                        val dStyle = bObj.optString("dockStyle").takeIf { it.isNotBlank() }?.let { n ->
                            DockGlassStyle.entries.firstOrNull { it.name == n }
                        }
                        if (pPreset != null || dStyle != null) {
                            add(FolderEffectBinding(targetId, pPreset, dStyle))
                        }
                    }
                }
                FolderEffectBindingStore.replaceAll(appCtx, list)
            }

            WallpaperControlBus.notifySettingsChanged(appCtx)
            "恢复成功（已同步 $restoredFolders 个本地相册与全部效果参数）"
        }
    }
}
