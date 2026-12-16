package com.example.wallpaperchanger.core.storage

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.example.wallpaperchanger.R

enum class AppLauncherIcon(
    val aliasClassName: String,
    val label: String,
    @DrawableRes val previewRes: Int
) {
    DEFAULT(
        "com.example.wallpaperchanger.MainActivityDefault",
        "默认图标",
        R.drawable.ic_launcher_default_preview
    ),
    AURORA(
        "com.example.wallpaperchanger.MainActivityAurora",
        "极光紫",
        R.drawable.ic_launcher_aurora
    ),
    SUNSET(
        "com.example.wallpaperchanger.MainActivitySunset",
        "落日橙",
        R.drawable.ic_launcher_sunset
    ),
    EMERALD(
        "com.example.wallpaperchanger.MainActivityEmerald",
        "翡翠绿",
        R.drawable.ic_launcher_emerald
    ),
    MIDNIGHT(
        "com.example.wallpaperchanger.MainActivityMidnight",
        "暗夜靛",
        R.drawable.ic_launcher_midnight
    )
}

object AppIconManager {

    fun getCurrentIcon(context: Context): AppLauncherIcon {
        val pm = context.packageManager
        for (icon in AppLauncherIcon.entries) {
            if (icon == AppLauncherIcon.DEFAULT) continue
            val state = pm.getComponentEnabledSetting(ComponentName(context, icon.aliasClassName))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return icon
            }
        }
        return AppLauncherIcon.DEFAULT
    }

    fun switchIcon(context: Context, target: AppLauncherIcon) {
        val pm = context.packageManager
        // Always keep MainActivity enabled so Android Studio / direct launches never break
        pm.setComponentEnabledSetting(
            ComponentName(context, "com.example.wallpaperchanger.MainActivity"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        // Enable target alias first so Android never temporarily has 0 launcher entries
        pm.setComponentEnabledSetting(
            ComponentName(context, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        for (icon in AppLauncherIcon.entries) {
            if (icon != target) {
                pm.setComponentEnabledSetting(
                    ComponentName(context, icon.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
