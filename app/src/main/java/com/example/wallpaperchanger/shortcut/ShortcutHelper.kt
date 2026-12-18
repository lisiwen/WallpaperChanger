package com.example.wallpaperchanger.shortcut

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.wallpaperchanger.R
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

enum class ShortcutActionType(val defaultTitle: String) {
    NEXT_WALLPAPER("下一张壁纸"),
    PREVIOUS_WALLPAPER("上一张壁纸"),
    PICK_WALLPAPER("选择壁纸"),
    NEXT_FOLDER("切换相册"),
    SWITCH_FOLDER("直达相册"),
    FOLDER_PICKER("选择相册"),
    VIEW_ORIGINAL("查看原图"),
    LOCATE_IN_APP("应用内查看"),
    TOGGLE_FAVORITE("收藏当前壁纸"),
    TOGGLE_PAUSE("暂停/恢复轮播"),
    OPEN_MENU("壁纸菜单"),
    OPEN_SETTINGS("壁纸设置"),
    OPEN_APP("打开应用")
}

object ShortcutHelper {

    const val ACTION_NEXT_WALLPAPER = "com.example.wallpaperchanger.shortcut.NEXT_WALLPAPER"
    const val ACTION_PREVIOUS_WALLPAPER = "com.example.wallpaperchanger.shortcut.PREVIOUS_WALLPAPER"
    const val ACTION_PICK_WALLPAPER = "com.example.wallpaperchanger.shortcut.PICK_WALLPAPER"
    const val ACTION_NEXT_FOLDER = "com.example.wallpaperchanger.shortcut.NEXT_FOLDER"
    const val ACTION_SWITCH_FOLDER = "com.example.wallpaperchanger.shortcut.SWITCH_FOLDER"
    const val ACTION_FOLDER_PICKER = "com.example.wallpaperchanger.shortcut.FOLDER_PICKER"
    const val ACTION_VIEW_ORIGINAL = "com.example.wallpaperchanger.shortcut.VIEW_ORIGINAL"
    const val ACTION_LOCATE_IN_APP = "com.example.wallpaperchanger.shortcut.LOCATE_IN_APP"
    const val ACTION_TOGGLE_FAVORITE = "com.example.wallpaperchanger.shortcut.TOGGLE_FAVORITE"
    const val ACTION_TOGGLE_PAUSE = "com.example.wallpaperchanger.shortcut.TOGGLE_PAUSE"
    const val ACTION_OPEN_MENU = "com.example.wallpaperchanger.shortcut.OPEN_MENU"
    const val ACTION_OPEN_SETTINGS = "com.example.wallpaperchanger.shortcut.OPEN_SETTINGS"
    const val ACTION_OPEN_APP = "com.example.wallpaperchanger.shortcut.OPEN_APP"
    const val EXTRA_FOLDER_ID = "extra_folder_id"

    fun isPinSupported(context: Context): Boolean {
        return ShortcutManagerCompat.isRequestPinShortcutSupported(context)
    }

    suspend fun pinShortcut(
        context: Context,
        actionType: ShortcutActionType,
        customLabel: String,
        iconFilePath: String?,
        targetFolderId: Long = -1L,
        invisible: Boolean = false
    ): Boolean {
        if (!isPinSupported(context)) return false

        val label = if (invisible || customLabel.isBlank()) "\u200B" else customLabel.trim()
        val iconCompat = withContext(Dispatchers.IO) {
            if (invisible) {
                val transparentBmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
                IconCompat.createWithBitmap(transparentBmp)
            } else {
                val bitmap = iconFilePath?.let { BitmapDecoder.decodeSquareShortcutIcon(it, 256) }
                if (bitmap != null) {
                    if (actionType == ShortcutActionType.OPEN_APP) {
                        IconCompat.createWithBitmap(bitmap)
                    } else {
                        IconCompat.createWithAdaptiveBitmap(bitmap)
                    }
                } else {
                    val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    val d = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                    d?.setBounds(0, 0, 256, 256)
                    d?.draw(canvas)
                    if (actionType == ShortcutActionType.OPEN_APP) {
                        IconCompat.createWithBitmap(bmp)
                    } else {
                        IconCompat.createWithAdaptiveBitmap(bmp)
                    }
                }
            }
        }

        val intentAction = when (actionType) {
            ShortcutActionType.NEXT_WALLPAPER -> ACTION_NEXT_WALLPAPER
            ShortcutActionType.PREVIOUS_WALLPAPER -> ACTION_PREVIOUS_WALLPAPER
            ShortcutActionType.PICK_WALLPAPER -> ACTION_PICK_WALLPAPER
            ShortcutActionType.NEXT_FOLDER -> ACTION_NEXT_FOLDER
            ShortcutActionType.SWITCH_FOLDER -> ACTION_SWITCH_FOLDER
            ShortcutActionType.FOLDER_PICKER -> ACTION_FOLDER_PICKER
            ShortcutActionType.VIEW_ORIGINAL -> ACTION_VIEW_ORIGINAL
            ShortcutActionType.LOCATE_IN_APP -> ACTION_LOCATE_IN_APP
            ShortcutActionType.TOGGLE_FAVORITE -> ACTION_TOGGLE_FAVORITE
            ShortcutActionType.TOGGLE_PAUSE -> ACTION_TOGGLE_PAUSE
            ShortcutActionType.OPEN_MENU -> ACTION_OPEN_MENU
            ShortcutActionType.OPEN_SETTINGS -> ACTION_OPEN_SETTINGS
            ShortcutActionType.OPEN_APP -> ACTION_OPEN_APP
        }

        val shortcutIntent = Intent(context, ShortcutTrampolineActivity::class.java).apply {
            action = intentAction
            if (actionType == ShortcutActionType.SWITCH_FOLDER && targetFolderId > 0L) {
                putExtra(EXTRA_FOLDER_ID, targetFolderId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val shortcutId = "instant_sc_${actionType.name.lowercase()}_${UUID.randomUUID().toString().take(8)}"
        val info = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(iconCompat)
            .setIntent(shortcutIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }
}
