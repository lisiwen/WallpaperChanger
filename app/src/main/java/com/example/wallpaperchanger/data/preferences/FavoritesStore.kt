package com.example.wallpaperchanger.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Multi-process safe, atomic JSON store for favorited wallpaper file paths
 * and whether Favorites participates in wallpaper rotation.
 */
object FavoritesStore {
    private const val FILE_NAME = "favorite_wallpapers.json"
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val _favorites = MutableStateFlow<List<String>>(emptyList())
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    private val _enabledInRotation = MutableStateFlow(false)
    val enabledInRotation: StateFlow<Boolean> = _enabledInRotation.asStateFlow()

    @Volatile
    private var loadedOnce = false

    fun loadIfNeeded(context: Context): List<String> {
        return if (loadedOnce) _favorites.value else load(context)
    }

    @Synchronized
    fun load(context: Context): List<String> {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, FILE_NAME)
        var rotEnabled = false
        val list = try {
            if (file.exists()) {
                val raw = file.readText().trim()
                val arr: JSONArray? = when {
                    raw.startsWith("{") -> {
                        val obj = JSONObject(raw)
                        rotEnabled = obj.optBoolean("enabledInRotation", false)
                        obj.optJSONArray("paths")
                    }
                    raw.startsWith("[") -> JSONArray(raw)
                    else -> null
                }
                if (arr != null) {
                    buildList {
                        for (i in 0 until arr.length()) {
                            val path = arr.optString(i)
                            if (path.isNotBlank() && File(path).isFile) {
                                add(path)
                            }
                        }
                    }.distinct()
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }
        } catch (_: Throwable) {
            emptyList()
        }
        _favorites.value = list
        _enabledInRotation.value = rotEnabled
        loadedOnce = true
        return list
    }

    fun isFavorite(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return path in _favorites.value
    }

    fun isEnabledInRotation(context: Context): Boolean {
        load(context)
        return _enabledInRotation.value
    }

    @Synchronized
    fun setEnabledInRotation(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        if (!loadedOnce) load(appCtx)
        _enabledInRotation.value = enabled
        persistAtomic(appCtx, _favorites.value, enabled)
    }

    @Synchronized
    fun toggle(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        val appCtx = context.applicationContext
        if (!loadedOnce) load(appCtx)
        val current = _favorites.value.toMutableList()
        val nowFav = if (path in current) {
            current.removeAll { it == path }
            false
        } else {
            current.add(0, path)
            true
        }
        val snapshot = current.toList()
        _favorites.value = snapshot
        persistAtomic(appCtx, snapshot, _enabledInRotation.value)
        return nowFav
    }

    @Synchronized
    fun remove(context: Context, path: String) {
        val appCtx = context.applicationContext
        if (!loadedOnce) load(appCtx)
        val current = _favorites.value.filterNot { it == path }
        _favorites.value = current
        persistAtomic(appCtx, current, _enabledInRotation.value)
    }

    @Synchronized
    fun replacePath(context: Context, oldPath: String, newPath: String) {
        val appCtx = context.applicationContext
        if (!loadedOnce) load(appCtx)
        val current = _favorites.value
        if (oldPath !in current) return
        val updated = current.map { if (it == oldPath) newPath else it }.distinct()
        _favorites.value = updated
        persistAtomic(appCtx, updated, _enabledInRotation.value)
    }

    @Synchronized
    fun replaceAll(context: Context, paths: List<String>, enabledInRot: Boolean) {
        val appCtx = context.applicationContext
        val clean = paths.filter { it.isNotBlank() }.distinct()
        _favorites.value = clean
        _enabledInRotation.value = enabledInRot
        loadedOnce = true
        persistAtomic(appCtx, clean, enabledInRot)
    }

    private fun persistAtomic(appCtx: Context, list: List<String>, enabledInRot: Boolean) {
        ioExecutor.execute {
            try {
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                val root = JSONObject().apply {
                    put("enabledInRotation", enabledInRot)
                    put("paths", arr)
                }
                val target = File(appCtx.filesDir, FILE_NAME)
                val tmp = File(appCtx.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(root.toString())
                    tmp.delete()
                }
            } catch (_: Throwable) {
            }
        }
    }
}
