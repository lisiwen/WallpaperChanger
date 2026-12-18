package com.example.wallpaperchanger.widget

import android.content.Context
import com.example.wallpaperchanger.shortcut.ShortcutActionType

enum class WidgetAppearanceMode(val label: String) {
    INVISIBLE("完全隐形透明"),
    CUSTOM_ICON("自定义图标"),
    DEFAULT_ICON("默认应用图标")
}

data class SingleWidgetConfig(
    val actionType: ShortcutActionType = ShortcutActionType.NEXT_WALLPAPER,
    val targetFolderId: Long = -1L,
    val appearanceMode: WidgetAppearanceMode = WidgetAppearanceMode.DEFAULT_ICON,
    val label: String = "",
    val iconFilePath: String? = null,
    val iconSizeDp: Int = 56,
    val iconCornerRadiusDp: Int = 14,
    val showLabelShadow: Boolean = false
)

object SingleWidgetConfigStore {

    private const val PREFS_NAME = "single_widget_configs"

    fun saveConfig(context: Context, appWidgetId: Int, config: SingleWidgetConfig) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("action_$appWidgetId", config.actionType.name)
            .putLong("folder_$appWidgetId", config.targetFolderId)
            .putString("mode_$appWidgetId", config.appearanceMode.name)
            .putString("label_$appWidgetId", config.label)
            .putString("icon_$appWidgetId", config.iconFilePath)
            .putInt("size_$appWidgetId", config.iconSizeDp.coerceIn(28, 84))
            .putInt("corner_$appWidgetId", config.iconCornerRadiusDp.coerceIn(0, 42))
            .putBoolean("shadow_$appWidgetId", config.showLabelShadow)
            .apply()
    }

    fun hasConfig(context: Context, appWidgetId: Int): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains("action_$appWidgetId")
    }

    fun loadConfig(context: Context, appWidgetId: Int): SingleWidgetConfig {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val actionName = prefs.getString("action_$appWidgetId", ShortcutActionType.NEXT_WALLPAPER.name)
        val modeName = prefs.getString("mode_$appWidgetId", WidgetAppearanceMode.DEFAULT_ICON.name)
        val label = prefs.getString("label_$appWidgetId", "") ?: ""
        val defaultSize = if (label.isBlank()) 56 else 42
        return SingleWidgetConfig(
            actionType = ShortcutActionType.entries.firstOrNull { it.name == actionName }
                ?: ShortcutActionType.NEXT_WALLPAPER,
            targetFolderId = prefs.getLong("folder_$appWidgetId", -1L),
            appearanceMode = WidgetAppearanceMode.entries.firstOrNull { it.name == modeName }
                ?: WidgetAppearanceMode.DEFAULT_ICON,
            label = label,
            iconFilePath = prefs.getString("icon_$appWidgetId", null),
            iconSizeDp = prefs.getInt("size_$appWidgetId", defaultSize).coerceIn(28, 84),
            iconCornerRadiusDp = prefs.getInt("corner_$appWidgetId", 14).coerceIn(0, 42),
            showLabelShadow = prefs.getBoolean("shadow_$appWidgetId", false)
        )
    }

    fun deleteConfig(context: Context, appWidgetId: Int) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("action_$appWidgetId")
            .remove("folder_$appWidgetId")
            .remove("mode_$appWidgetId")
            .remove("label_$appWidgetId")
            .remove("icon_$appWidgetId")
            .remove("size_$appWidgetId")
            .remove("corner_$appWidgetId")
            .remove("shadow_$appWidgetId")
            .apply()
    }

    fun savePendingPinConfig(context: Context, config: SingleWidgetConfig) {
        saveConfig(context, PENDING_PIN_ID, config)
    }

    fun consumePendingPinConfig(context: Context): SingleWidgetConfig? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains("action_$PENDING_PIN_ID")) return null
        val cfg = loadConfig(context, PENDING_PIN_ID)
        deleteConfig(context, PENDING_PIN_ID)
        return cfg
    }

    private const val PENDING_PIN_ID = -9999
}
