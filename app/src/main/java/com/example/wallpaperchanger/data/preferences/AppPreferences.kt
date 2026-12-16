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

data class WallpaperSettingsSnapshot(
    val currentWallpaperPath: String?,
    val activeGroupId: Long,
    val playMode: PlayMode,
    val transitionEffect: TransitionEffect,
    val intervalMinutes: Int,
    val changeOnUnlock: Boolean,
    val changeOnDoubleTap: Boolean,
    val sequentialIndex: Int,
    val lastChangedTimestamp: Long
)

class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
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
            lastChangedTimestamp = prefs.getLong(KEY_LAST_CHANGED_TS, 0L)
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

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context).also { INSTANCE = it }
            }
        }
    }
}
