package com.example.wallpaperchanger.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlayMode(val label: String) {
    SEQUENTIAL("顺序循环"),
    SHUFFLE_NO_REPEAT("随机不重复")
}

enum class TransitionEffect(val label: String) {
    RANDOM("随机动效"),
    CROSSFADE("淡入淡出"),
    ZOOM_FADE("微缩放淡入"),
    ZOOM_OUT_FADE("拉远淡入"),
    SLIDE_LEFT("平滑左滑"),
    SLIDE_RIGHT("平滑右滑"),
    SLIDE_UP("轻盈上浮"),
    CENTER_REVEAL("中心展开"),
    DIAGONAL_WIPE("对角擦除"),
    BLINDS_VERTICAL("百叶窗");

    companion object {
        fun concreteEffects(): List<TransitionEffect> = entries.filter { it != RANDOM }
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("自适应"),
    LIGHT("白天"),
    DARK("黑夜")
}

enum class WallpaperScaleMode(val label: String) {
    FILL("铺满 (Fill)"),
    FIT("适应 (Fit)"),
    STRETCH("拉伸 (Stretch)")
}

enum class LandscapeWallpaperMode(val label: String) {
    FILL_CENTER("居中铺满（裁剪左右）"),
    FIT_CONTAIN("完整居中显示（留黑边）"),
    SCROLL_WITH_LAUNCHER("随桌面翻页横向滚动"),
    AUTO_ROTATE("自动旋转为竖屏")
}

data class DisplayOptions(
    val landscapeWallpaperMode: LandscapeWallpaperMode = LandscapeWallpaperMode.FILL_CENTER,
    val autoRotateAngle: Int = 90,
    val autoRotateMirror: Boolean = false,
    val fitBlurBackgroundEnabled: Boolean = true,
    val fitBlurStrength: Int = 45
)

enum class FxDebugLevel(val label: String) {
    OFF("关闭"),
    BASIC("中档"),
    VERBOSE("高档")
}

data class FxBehaviorOptions(
    val fxSequentialMode: Boolean = false,
    val fxDebugLevel: FxDebugLevel = FxDebugLevel.OFF
)

data class WallpaperSettingsSnapshot(
    val currentWallpaperPath: String?,
    val activeGroupId: Long,
    val playMode: PlayMode,
    val transitionEffect: TransitionEffect,
    val intervalMinutes: Int,
    val changeOnUnlock: Boolean,
    val changeOnDoubleTap: Boolean,
    val sequentialIndex: Int,
    val lastChangedTimestamp: Long,
    val landscapeWallpaperMode: LandscapeWallpaperMode = LandscapeWallpaperMode.FILL_CENTER,
    val autoRotateAngle: Int = 90,
    val autoRotateMirror: Boolean = false,
    val fitBlurBackgroundEnabled: Boolean = true,
    val fitBlurStrength: Int = 45
)

class AppPreferences private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settingsFlow = MutableStateFlow(readSnapshot())
    val settingsFlow: StateFlow<WallpaperSettingsSnapshot> = _settingsFlow.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settingsFlow.value = readSnapshot()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun readSnapshot(): WallpaperSettingsSnapshot {
        val playModeName = prefs.getString(KEY_PLAY_MODE, PlayMode.SHUFFLE_NO_REPEAT.name)
        val effectName = prefs.getString(KEY_TRANSITION_EFFECT, TransitionEffect.CROSSFADE.name)
        val landscapeModeName = prefs.getString(KEY_LANDSCAPE_WALLPAPER_MODE, LandscapeWallpaperMode.FILL_CENTER.name)
        return WallpaperSettingsSnapshot(
            currentWallpaperPath = prefs.getString(KEY_CURRENT_WALLPAPER_PATH, null),
            activeGroupId = prefs.getLong(KEY_ACTIVE_GROUP_ID, ALL_GROUPS_ID),
            playMode = PlayMode.entries.firstOrNull { it.name == playModeName }
                ?: PlayMode.SHUFFLE_NO_REPEAT,
            transitionEffect = TransitionEffect.entries.firstOrNull { it.name == effectName }
                ?: TransitionEffect.CROSSFADE,
            intervalMinutes = prefs.getInt(KEY_INTERVAL_MINUTES, 0),
            changeOnUnlock = prefs.getBoolean(KEY_CHANGE_ON_UNLOCK, false),
            changeOnDoubleTap = prefs.getBoolean(KEY_CHANGE_ON_DOUBLE_TAP, true),
            sequentialIndex = prefs.getInt(KEY_SEQUENTIAL_INDEX, -1),
            lastChangedTimestamp = prefs.getLong(KEY_LAST_CHANGED_TS, 0L),
            landscapeWallpaperMode = LandscapeWallpaperMode.entries.firstOrNull { it.name == landscapeModeName }
                ?: LandscapeWallpaperMode.FILL_CENTER,
            autoRotateAngle = if (prefs.getInt(KEY_AUTO_ROTATE_ANGLE, 90) == 270) 270 else 90,
            autoRotateMirror = prefs.getBoolean(KEY_AUTO_ROTATE_MIRROR, false),
            fitBlurBackgroundEnabled = prefs.getBoolean(KEY_FIT_BLUR_BG, true),
            fitBlurStrength = prefs.getInt(KEY_FIT_BLUR_STRENGTH, 45).coerceIn(0, 100)
        )
    }

    fun getCurrentWallpaperPath(): String? = prefs.getString(KEY_CURRENT_WALLPAPER_PATH, null)

    fun setCurrentWallpaperPath(path: String?) {
        prefs.edit()
            .putString(KEY_CURRENT_WALLPAPER_PATH, path)
            .putLong(KEY_LAST_CHANGED_TS, System.currentTimeMillis())
            .apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getActiveGroupId(): Long = prefs.getLong(KEY_ACTIVE_GROUP_ID, ALL_GROUPS_ID)

    fun setActiveGroupId(groupId: Long) {
        prefs.edit().putLong(KEY_ACTIVE_GROUP_ID, groupId).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getPlayMode(): PlayMode {
        val name = prefs.getString(KEY_PLAY_MODE, PlayMode.SHUFFLE_NO_REPEAT.name)
        return PlayMode.entries.firstOrNull { it.name == name } ?: PlayMode.SHUFFLE_NO_REPEAT
    }

    fun setPlayMode(mode: PlayMode) {
        prefs.edit().putString(KEY_PLAY_MODE, mode.name).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getTransitionEffect(): TransitionEffect {
        val name = prefs.getString(KEY_TRANSITION_EFFECT, TransitionEffect.CROSSFADE.name)
        return TransitionEffect.entries.firstOrNull { it.name == name } ?: TransitionEffect.CROSSFADE
    }

    fun setTransitionEffect(effect: TransitionEffect) {
        prefs.edit().putString(KEY_TRANSITION_EFFECT, effect.name).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getIntervalMinutes(): Int = prefs.getInt(KEY_INTERVAL_MINUTES, 0)

    fun setIntervalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_INTERVAL_MINUTES, minutes).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun isChangeOnUnlock(): Boolean = prefs.getBoolean(KEY_CHANGE_ON_UNLOCK, false)

    fun setChangeOnUnlock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHANGE_ON_UNLOCK, enabled).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun isChangeOnDoubleTap(): Boolean = prefs.getBoolean(KEY_CHANGE_ON_DOUBLE_TAP, true)

    fun setChangeOnDoubleTap(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CHANGE_ON_DOUBLE_TAP, enabled).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getSequentialIndex(): Int = prefs.getInt(KEY_SEQUENTIAL_INDEX, -1)

    fun setSequentialIndex(index: Int) {
        prefs.edit().putInt(KEY_SEQUENTIAL_INDEX, index).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun isConfirmDeleteImage(): Boolean = prefs.getBoolean(KEY_CONFIRM_DELETE_IMAGE, true)

    fun setConfirmDeleteImage(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_DELETE_IMAGE, enabled).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun isViewerInfoAtBottom(): Boolean = prefs.getBoolean(KEY_VIEWER_INFO_AT_BOTTOM, false)

    fun setViewerInfoAtBottom(atBottom: Boolean) {
        prefs.edit().putBoolean(KEY_VIEWER_INFO_AT_BOTTOM, atBottom).apply()
        _settingsFlow.value = readSnapshot()
    }

    fun getLandscapeWallpaperMode(): LandscapeWallpaperMode {
        val name = prefs.getString(KEY_LANDSCAPE_WALLPAPER_MODE, LandscapeWallpaperMode.FILL_CENTER.name)
        return LandscapeWallpaperMode.entries.firstOrNull { it.name == name }
            ?: LandscapeWallpaperMode.FILL_CENTER
    }

    fun setLandscapeWallpaperMode(mode: LandscapeWallpaperMode) {
        prefs.edit().putString(KEY_LANDSCAPE_WALLPAPER_MODE, mode.name).apply()
        val snap = readSnapshot()
        _settingsFlow.value = snap
        persistDisplayOptionsAtomic(snap)
    }

    fun getAutoRotateAngle(): Int = if (prefs.getInt(KEY_AUTO_ROTATE_ANGLE, 90) == 270) 270 else 90

    fun setAutoRotateAngle(angle: Int) {
        val safeAngle = if (angle == 270) 270 else 90
        prefs.edit().putInt(KEY_AUTO_ROTATE_ANGLE, safeAngle).apply()
        val snap = readSnapshot()
        _settingsFlow.value = snap
        persistDisplayOptionsAtomic(snap)
    }

    fun isAutoRotateMirror(): Boolean = prefs.getBoolean(KEY_AUTO_ROTATE_MIRROR, false)

    fun setAutoRotateMirror(mirror: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ROTATE_MIRROR, mirror).apply()
        val snap = readSnapshot()
        _settingsFlow.value = snap
        persistDisplayOptionsAtomic(snap)
    }

    fun isFitBlurBackgroundEnabled(): Boolean = prefs.getBoolean(KEY_FIT_BLUR_BG, true)

    fun setFitBlurBackgroundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FIT_BLUR_BG, enabled).apply()
        val snap = readSnapshot()
        _settingsFlow.value = snap
        persistDisplayOptionsAtomic(snap)
    }

    fun setFitBlurStrength(strength: Int) {
        prefs.edit().putInt(KEY_FIT_BLUR_STRENGTH, strength.coerceIn(0, 100)).apply()
        val snap = readSnapshot()
        _settingsFlow.value = snap
        persistDisplayOptionsAtomic(snap)
    }

    private fun persistDisplayOptionsAtomic(snap: WallpaperSettingsSnapshot) {
        try {
            val json = org.json.JSONObject().apply {
                put("landscapeWallpaperMode", snap.landscapeWallpaperMode.name)
                put("autoRotateAngle", snap.autoRotateAngle)
                put("autoRotateMirror", snap.autoRotateMirror)
                put("fitBlurBackgroundEnabled", snap.fitBlurBackgroundEnabled)
                put("fitBlurStrength", snap.fitBlurStrength)
            }
            val target = java.io.File(appContext.filesDir, DISPLAY_OPTIONS_FILE)
            val tmp = java.io.File(appContext.filesDir, "$DISPLAY_OPTIONS_FILE.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString())
                tmp.delete()
            }
        } catch (_: Throwable) {
        }
    }

    fun readDisplayOptionsMultiProcess(): DisplayOptions {
        val file = java.io.File(appContext.filesDir, DISPLAY_OPTIONS_FILE)
        return try {
            if (file.exists()) {
                val json = org.json.JSONObject(file.readText())
                val modeName = json.optString("landscapeWallpaperMode", LandscapeWallpaperMode.FILL_CENTER.name)
                DisplayOptions(
                    landscapeWallpaperMode = LandscapeWallpaperMode.entries.firstOrNull { it.name == modeName }
                        ?: LandscapeWallpaperMode.FILL_CENTER,
                    autoRotateAngle = if (json.optInt("autoRotateAngle", 90) == 270) 270 else 90,
                    autoRotateMirror = json.optBoolean("autoRotateMirror", false),
                    fitBlurBackgroundEnabled = json.optBoolean("fitBlurBackgroundEnabled", true),
                    fitBlurStrength = json.optInt("fitBlurStrength", 45).coerceIn(0, 100)
                )
            } else {
                val snap = readSnapshot()
                DisplayOptions(
                    landscapeWallpaperMode = snap.landscapeWallpaperMode,
                    autoRotateAngle = snap.autoRotateAngle,
                    autoRotateMirror = snap.autoRotateMirror,
                    fitBlurBackgroundEnabled = snap.fitBlurBackgroundEnabled,
                    fitBlurStrength = snap.fitBlurStrength
                )
            }
        } catch (_: Throwable) {
            DisplayOptions()
        }
    }

    fun writeFxBehaviorOptionsMultiProcess(opts: FxBehaviorOptions) {
        try {
            val json = org.json.JSONObject().apply {
                put("fxSequentialMode", opts.fxSequentialMode)
                put("fxDebugLevel", opts.fxDebugLevel.name)
            }
            java.io.File(appContext.filesDir, FX_BEHAVIOR_OPTIONS_FILE).writeText(json.toString())
        } catch (_: Throwable) {
        }
    }

    fun readFxBehaviorOptionsMultiProcess(): FxBehaviorOptions {
        val file = java.io.File(appContext.filesDir, FX_BEHAVIOR_OPTIONS_FILE)
        return try {
            if (file.exists()) {
                val json = org.json.JSONObject(file.readText())
                val levelName = json.optString("fxDebugLevel", "")
                val level = FxDebugLevel.entries.firstOrNull { it.name == levelName }
                    ?: if (json.optBoolean("fxDebugToastEnabled", false)) FxDebugLevel.VERBOSE else FxDebugLevel.OFF
                FxBehaviorOptions(
                    fxSequentialMode = json.optBoolean("fxSequentialMode", false),
                    fxDebugLevel = level
                )
            } else {
                FxBehaviorOptions()
            }
        } catch (_: Throwable) {
            FxBehaviorOptions()
        }
    }

    fun reload() {
        _settingsFlow.value = readSnapshot()
    }

    companion object {
        const val ALL_GROUPS_ID = -1L
        private const val PREFS_NAME = "instant_wallpaper_prefs"

        private const val KEY_CURRENT_WALLPAPER_PATH = "current_wallpaper_path"
        private const val KEY_ACTIVE_GROUP_ID = "active_group_id"
        private const val KEY_PLAY_MODE = "play_mode"
        private const val KEY_TRANSITION_EFFECT = "transition_effect"
        private const val KEY_INTERVAL_MINUTES = "interval_minutes"
        private const val KEY_CHANGE_ON_UNLOCK = "change_on_unlock"
        private const val KEY_CHANGE_ON_DOUBLE_TAP = "change_on_double_tap"
        private const val KEY_SEQUENTIAL_INDEX = "sequential_index"
        private const val KEY_LAST_CHANGED_TS = "last_changed_ts"
        private const val KEY_CONFIRM_DELETE_IMAGE = "confirm_delete_image"
        private const val KEY_VIEWER_INFO_AT_BOTTOM = "viewer_info_at_bottom"
        private const val KEY_LANDSCAPE_WALLPAPER_MODE = "landscape_wallpaper_mode"
        private const val KEY_AUTO_ROTATE_ANGLE = "auto_rotate_angle"
        private const val KEY_AUTO_ROTATE_MIRROR = "auto_rotate_mirror"
        private const val KEY_FIT_BLUR_BG = "fit_blur_bg"
        private const val KEY_FIT_BLUR_STRENGTH = "fit_blur_strength"
        private const val DISPLAY_OPTIONS_FILE = "display_options.json"
        private const val FX_BEHAVIOR_OPTIONS_FILE = "fx_behavior_options.json"

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context).also { INSTANCE = it }
            }
        }
    }
}
