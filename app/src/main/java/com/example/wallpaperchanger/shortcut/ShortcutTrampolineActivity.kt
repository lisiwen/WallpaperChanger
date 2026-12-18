package com.example.wallpaperchanger.shortcut

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pure `Theme.NoDisplay` trampoline activity.
 * Never creates a window, never calls `setContent()`, and always calls `finish()` synchronously
 * in `onCreate()`, eliminating any app-icon flash on desktop shortcut launch.
 */
class ShortcutTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (intent?.action) {
            ShortcutHelper.ACTION_NEXT_WALLPAPER -> {
                WallpaperControlBus.requestNextWallpaper(this)
            }

            ShortcutHelper.ACTION_PREVIOUS_WALLPAPER -> {
                WallpaperControlBus.requestPreviousWallpaper(this)
            }

            ShortcutHelper.ACTION_OPEN_MENU -> {
                if (StoragePermissionHelper.canDrawOverlays(this)) {
                    startService(
                        Intent(this, ShortcutOverlayService::class.java).apply {
                            putExtra(
                                ShortcutOverlayService.EXTRA_MODE,
                                ShortcutOverlayService.MODE_WALLPAPER_MENU
                            )
                        }
                    )
                } else {
                    startActivity(
                        Intent(this, ShortcutPickerDialogActivity::class.java).apply {
                            action = ShortcutPickerDialogActivity.ACTION_WALLPAPER_MENU
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }

            ShortcutHelper.ACTION_PICK_WALLPAPER -> {
                if (StoragePermissionHelper.canDrawOverlays(this)) {
                    startService(
                        Intent(this, ShortcutOverlayService::class.java).apply {
                            putExtra(
                                ShortcutOverlayService.EXTRA_MODE,
                                ShortcutOverlayService.MODE_WALLPAPER_PICKER
                            )
                        }
                    )
                } else {
                    startActivity(
                        Intent(this, ShortcutPickerDialogActivity::class.java).apply {
                            action = ShortcutHelper.ACTION_PICK_WALLPAPER
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }

            ShortcutHelper.ACTION_NEXT_FOLDER -> {
                WallpaperControlBus.requestNextAlbum(this)
                Toast.makeText(this, "已切换到下一个相册", Toast.LENGTH_SHORT).show()
            }

            ShortcutHelper.ACTION_SWITCH_FOLDER -> {
                val folderId = intent.getLongExtra(ShortcutHelper.EXTRA_FOLDER_ID, -1L)
                if (folderId > 0L) {
                    WallpaperControlBus.requestSwitchFolders(this, listOf(folderId))
                    Toast.makeText(this, "已切换相册壁纸", Toast.LENGTH_SHORT).show()
                } else {
                    WallpaperControlBus.requestNextWallpaper(this)
                }
            }

            ShortcutHelper.ACTION_FOLDER_PICKER -> {
                if (StoragePermissionHelper.canDrawOverlays(this)) {
                    startService(
                        Intent(this, ShortcutOverlayService::class.java).apply {
                            putExtra(
                                ShortcutOverlayService.EXTRA_MODE,
                                ShortcutOverlayService.MODE_FOLDER_PICKER
                            )
                        }
                    )
                } else {
                    startActivity(
                        Intent(this, ShortcutPickerDialogActivity::class.java).apply {
                            action = ShortcutHelper.ACTION_FOLDER_PICKER
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }

            ShortcutHelper.ACTION_VIEW_ORIGINAL -> {
                val appContext = applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    val path = WallpaperRepository.getInstance(appContext)
                        .getOrCreateConfig()
                        .currentWallpaperPath
                    val preferred = ExternalAppOpener.getPreferredPackage(appContext)
                    withContext(Dispatchers.Main) {
                        if (path.isNullOrBlank() || !File(path).exists()) {
                            Toast.makeText(appContext, "当前暂无壁纸或原图不存在", Toast.LENGTH_SHORT).show()
                        } else if (!preferred.isNullOrBlank()) {
                            ExternalAppOpener.openWithRawFilePath(appContext, path, preferred)
                        } else {
                            appContext.startActivity(
                                Intent(appContext, ShortcutPickerDialogActivity::class.java).apply {
                                    action = ShortcutHelper.ACTION_VIEW_ORIGINAL
                                    putExtra(ShortcutPickerDialogActivity.EXTRA_FILE_PATH, path)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }
                }
            }

            ShortcutHelper.ACTION_LOCATE_IN_APP -> {
                val appContext = applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    val path = WallpaperRepository.getInstance(appContext)
                        .getOrCreateConfig()
                        .currentWallpaperPath
                    withContext(Dispatchers.Main) {
                        appContext.startActivity(
                            Intent(appContext, com.example.wallpaperchanger.MainActivity::class.java).apply {
                                if (!path.isNullOrBlank()) {
                                    putExtra(com.example.wallpaperchanger.MainActivity.EXTRA_LOCATE_WALLPAPER_PATH, path)
                                }
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                            }
                        )
                    }
                }
            }

            ShortcutHelper.ACTION_OPEN_SETTINGS -> {
                startActivity(
                    Intent(this, com.example.wallpaperchanger.MainActivity::class.java).apply {
                        putExtra(com.example.wallpaperchanger.MainActivity.EXTRA_INITIAL_TAB, 2)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }
                )
            }

            ShortcutHelper.ACTION_TOGGLE_FAVORITE -> {
                val appContext = applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    val path = WallpaperRepository.getInstance(appContext)
                        .getOrCreateConfig()
                        .currentWallpaperPath
                    val msg = if (path.isNullOrBlank() || !File(path).isFile) {
                        "当前暂无壁纸"
                    } else {
                        val nowFav = com.example.wallpaperchanger.data.preferences.FavoritesStore
                            .toggle(appContext, path)
                        if (nowFav) "已添加到我的收藏" else "已取消收藏"
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            ShortcutHelper.ACTION_TOGGLE_PAUSE -> {
                val appContext = applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    val repo = WallpaperRepository.getInstance(appContext)
                    val updated = repo.updateConfig { it.copy(isPaused = !it.isPaused) }
                    WallpaperControlBus.notifySettingsChanged(appContext)
                    withContext(Dispatchers.Main) {
                        val msg = if (updated.isPaused) "已暂停自动轮播" else "已恢复自动轮播"
                        Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }

            ShortcutHelper.ACTION_OPEN_APP -> {
                val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                    ?: Intent(this, com.example.wallpaperchanger.MainActivity::class.java)
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
                startActivity(launchIntent)
            }

            else -> {
                WallpaperControlBus.requestNextWallpaper(this)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
