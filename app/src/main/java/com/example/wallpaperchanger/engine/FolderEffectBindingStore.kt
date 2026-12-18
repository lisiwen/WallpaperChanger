package com.example.wallpaperchanger.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class FolderEffectBinding(
    val folderId: Long,
    val particlePreset: ParticlePreset? = null,
    val dockStyle: DockGlassStyle? = null
)

/**
 * Multi-process safe JSON store mapping folder IDs (including -2L for Favorites)
 * to optional per-folder particle preset and Dock glass style overrides.
 */
object FolderEffectBindingStore {
    private const val FILE_NAME = "folder_effect_bindings.json"
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val _bindings = MutableStateFlow<Map<Long, FolderEffectBinding>>(emptyMap())
    val bindings: StateFlow<Map<Long, FolderEffectBinding>> = _bindings.asStateFlow()

    @Volatile
    private var loadedOnce = false

    @Synchronized
    fun load(context: Context): Map<Long, FolderEffectBinding> {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, FILE_NAME)
        val map = try {
            if (file.exists()) {
                val arr = JSONArray(file.readText())
                buildMap {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val fid = obj.optLong("folderId", 0L)
                        if (fid == 0L) continue
                        val pPreset = obj.optString("particlePreset").takeIf { it.isNotBlank() }?.let { name ->
                            ParticlePreset.entries.firstOrNull { it.name == name }
                        }
                        val dStyle = obj.optString("dockStyle").takeIf { it.isNotBlank() }?.let { name ->
                            DockGlassStyle.entries.firstOrNull { it.name == name }
                        }
                        if (pPreset != null || dStyle != null) {
                            put(fid, FolderEffectBinding(fid, pPreset, dStyle))
                        }
                    }
                }
            } else {
                emptyMap()
            }
        } catch (_: Throwable) {
            emptyMap()
        }
        _bindings.value = map
        loadedOnce = true
        return map
    }

    fun getBinding(context: Context, folderId: Long): FolderEffectBinding? {
        if (!loadedOnce) load(context)
        return _bindings.value[folderId]
    }

    @Synchronized
    fun setBinding(
        context: Context,
        folderId: Long,
        particlePreset: ParticlePreset?,
        dockStyle: DockGlassStyle?,
        notifyService: Boolean = true
    ) {
        val appCtx = context.applicationContext
        if (!loadedOnce) load(appCtx)
        val next = _bindings.value.toMutableMap()
        if (particlePreset == null && dockStyle == null) {
            next.remove(folderId)
        } else {
            next[folderId] = FolderEffectBinding(folderId, particlePreset, dockStyle)
        }
        val snapshot = next.toMap()
        _bindings.value = snapshot
        persistAtomic(appCtx, snapshot, notifyService)
    }

    @Synchronized
    fun replaceAll(context: Context, list: List<FolderEffectBinding>) {
        val appCtx = context.applicationContext
        val snapshot = list.filter { it.particlePreset != null || it.dockStyle != null }
            .associateBy { it.folderId }
        _bindings.value = snapshot
        loadedOnce = true
        persistAtomic(appCtx, snapshot, notifyService = true)
    }

    private fun persistAtomic(
        appCtx: Context,
        map: Map<Long, FolderEffectBinding>,
        notifyService: Boolean
    ) {
        ioExecutor.execute {
            try {
                val arr = JSONArray()
                map.values.forEach { b ->
                    arr.put(JSONObject().apply {
                        put("folderId", b.folderId)
                        b.particlePreset?.let { put("particlePreset", it.name) }
                        b.dockStyle?.let { put("dockStyle", it.name) }
                    })
                }
                val target = File(appCtx.filesDir, FILE_NAME)
                val tmp = File(appCtx.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(arr.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(arr.toString())
                    tmp.delete()
                }
            } catch (_: Throwable) {
            }
            if (notifyService) {
                WallpaperControlBus.notifySettingsChanged(appCtx)
            }
        }
    }
}
