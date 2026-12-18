package com.example.wallpaperchanger.engine

import android.content.Context
import android.content.Intent

/**
 * Explicit cross-process command bus between UI / WorkManager / Shortcuts (main process)
 * and [InstantWallpaperService] (:wallpaper process).
 */
object WallpaperControlBus {

    const val ACTION_COMMAND_NEXT = "com.example.wallpaperchanger.ACTION_COMMAND_NEXT"
    const val ACTION_COMMAND_PREVIOUS = "com.example.wallpaperchanger.ACTION_COMMAND_PREVIOUS"
    const val ACTION_COMMAND_SET_PATH = "com.example.wallpaperchanger.ACTION_COMMAND_SET_PATH"
    const val ACTION_COMMAND_SWITCH_GROUP = "com.example.wallpaperchanger.ACTION_COMMAND_SWITCH_GROUP"
    const val ACTION_COMMAND_SWITCH_FOLDERS = "com.example.wallpaperchanger.ACTION_COMMAND_SWITCH_FOLDERS"
    const val ACTION_COMMAND_NEXT_ALBUM = "com.example.wallpaperchanger.ACTION_COMMAND_NEXT_ALBUM"
    const val ACTION_COMMAND_RELOAD_SETTINGS = "com.example.wallpaperchanger.ACTION_COMMAND_RELOAD_SETTINGS"
    const val ACTION_COMMAND_SHAKE_PARTICLES = "com.example.wallpaperchanger.ACTION_COMMAND_SHAKE_PARTICLES"
    const val ACTION_COMMAND_SCENE_GUIDE_PREVIEW = "com.example.wallpaperchanger.ACTION_COMMAND_SCENE_GUIDE_PREVIEW"

    const val ACTION_WALLPAPER_STATE_CHANGED = "com.example.wallpaperchanger.ACTION_WALLPAPER_STATE_CHANGED"

    const val EXTRA_FILE_PATH = "extra_file_path"
    const val EXTRA_GROUP_ID = "extra_group_id"
    const val EXTRA_FOLDER_IDS = "extra_folder_ids"
    const val EXTRA_ACTIVE = "extra_active"

    fun requestNextWallpaper(context: Context) {
        val intent = Intent(ACTION_COMMAND_NEXT).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        context.sendBroadcast(intent)
    }

    fun requestPreviousWallpaper(context: Context) {
        val intent = Intent(ACTION_COMMAND_PREVIOUS).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        context.sendBroadcast(intent)
    }

    fun requestDisplayPath(context: Context, filePath: String) {
        val intent = Intent(ACTION_COMMAND_SET_PATH).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_FILE_PATH, filePath)
        }
        context.sendBroadcast(intent)
    }

    fun requestSwitchGroup(context: Context, groupId: Long) {
        val intent = Intent(ACTION_COMMAND_SWITCH_GROUP).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_GROUP_ID, groupId)
        }
        context.sendBroadcast(intent)
    }

    fun requestSwitchFolders(context: Context, folderIds: List<Long>) {
        val intent = Intent(ACTION_COMMAND_SWITCH_FOLDERS).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_FOLDER_IDS, folderIds.toLongArray())
        }
        context.sendBroadcast(intent)
    }

    fun requestNextAlbum(context: Context) {
        val intent = Intent(ACTION_COMMAND_NEXT_ALBUM).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        context.sendBroadcast(intent)
    }

    fun notifySettingsChanged(context: Context) {
        val intent = Intent(ACTION_COMMAND_RELOAD_SETTINGS).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        context.sendBroadcast(intent)
    }

    fun requestShakeParticles(context: Context) {
        val intent = Intent(ACTION_COMMAND_SHAKE_PARTICLES).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        context.sendBroadcast(intent)
    }

    fun setSceneGuidePreview(context: Context, active: Boolean) {
        val intent = Intent(ACTION_COMMAND_SCENE_GUIDE_PREVIEW).apply {
            setPackage(context.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_ACTIVE, active)
        }
        context.sendBroadcast(intent)
    }

    fun notifyWallpaperStateChanged(context: Context, currentPath: String?) {
        val intent = Intent(ACTION_WALLPAPER_STATE_CHANGED).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_FILE_PATH, currentPath)
        }
        context.sendBroadcast(intent)
    }
}
