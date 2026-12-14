package com.example.wallpaperchanger.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import com.example.wallpaperchanger.R
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.shortcut.ShortcutHelper
import com.example.wallpaperchanger.shortcut.ShortcutOverlayService
import com.example.wallpaperchanger.shortcut.ShortcutPickerDialogActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WallpaperAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_wallpaper_control)
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                buildBroadcastPendingIntent(context, ACTION_WIDGET_NEXT, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_pick_wallpaper,
                buildBroadcastPendingIntent(context, ACTION_WIDGET_PICK_WALLPAPER, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_pick_folder,
                buildBroadcastPendingIntent(context, ACTION_WIDGET_PICK_FOLDER, 103)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_view_original,
                buildBroadcastPendingIntent(context, ACTION_WIDGET_VIEW_ORIGINAL, 104)
            )
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_NEXT -> {
                WallpaperControlBus.requestNextWallpaper(context)
            }

            ACTION_WIDGET_PICK_WALLPAPER -> {
                launchOverlayOrFallback(context, ShortcutOverlayService.MODE_WALLPAPER_PICKER)
            }

            ACTION_WIDGET_PICK_FOLDER -> {
                launchOverlayOrFallback(context, ShortcutOverlayService.MODE_FOLDER_PICKER)
            }

            ACTION_WIDGET_VIEW_ORIGINAL -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val path = WallpaperRepository.getInstance(appContext)
                            .getOrCreateConfig()
                            .currentWallpaperPath
                        val preferred = ExternalAppOpener.getPreferredPackage(appContext)
                        withContext(Dispatchers.Main) {
                            if (path.isNullOrBlank() || !File(path).exists()) {
                                Toast.makeText(appContext, "当前暂无壁纸", Toast.LENGTH_SHORT).show()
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
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun launchOverlayOrFallback(context: Context, mode: String) {
        if (StoragePermissionHelper.canDrawOverlays(context)) {
            context.startService(
                Intent(context, ShortcutOverlayService::class.java).apply {
                    putExtra(ShortcutOverlayService.EXTRA_MODE, mode)
                }
            )
        } else {
            val action = if (mode == ShortcutOverlayService.MODE_FOLDER_PICKER) {
                ShortcutHelper.ACTION_FOLDER_PICKER
            } else {
                ShortcutHelper.ACTION_PICK_WALLPAPER
            }
            context.startActivity(
                Intent(context, ShortcutPickerDialogActivity::class.java).apply {
                    this.action = action
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    private fun buildBroadcastPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, WallpaperAppWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val ACTION_WIDGET_NEXT = "com.example.wallpaperchanger.widget.NEXT"
        private const val ACTION_WIDGET_PICK_WALLPAPER = "com.example.wallpaperchanger.widget.PICK_WALLPAPER"
        private const val ACTION_WIDGET_PICK_FOLDER = "com.example.wallpaperchanger.widget.PICK_FOLDER"
        private const val ACTION_WIDGET_VIEW_ORIGINAL = "com.example.wallpaperchanger.widget.VIEW_ORIGINAL"
    }
}
