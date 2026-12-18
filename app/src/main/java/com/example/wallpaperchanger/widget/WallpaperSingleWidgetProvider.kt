package com.example.wallpaperchanger.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.wallpaperchanger.R
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.core.storage.StoragePermissionHelper
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.shortcut.ShortcutActionType
import com.example.wallpaperchanger.shortcut.ShortcutHelper
import com.example.wallpaperchanger.shortcut.ShortcutOverlayService
import com.example.wallpaperchanger.shortcut.ShortcutPickerDialogActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WallpaperSingleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            if (!SingleWidgetConfigStore.hasConfig(context, appWidgetId)) {
                val pending = SingleWidgetConfigStore.consumePendingPinConfig(context)
                if (pending != null) {
                    SingleWidgetConfigStore.saveConfig(context, appWidgetId, pending)
                }
            }
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateSingleWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            SingleWidgetConfigStore.deleteConfig(context, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_SINGLE_WIDGET_CLICK) return

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        if (!SingleWidgetConfigStore.hasConfig(context, appWidgetId)) {
            context.startActivity(
                Intent(context, WallpaperWidgetConfigActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            return
        }

        val cfg = SingleWidgetConfigStore.loadConfig(context, appWidgetId)
        when (cfg.actionType) {
            ShortcutActionType.NEXT_WALLPAPER -> {
                WallpaperControlBus.requestNextWallpaper(context)
            }

            ShortcutActionType.PREVIOUS_WALLPAPER -> {
                WallpaperControlBus.requestPreviousWallpaper(context)
            }

            ShortcutActionType.PICK_WALLPAPER -> {
                launchOverlayOrFallback(context, ShortcutOverlayService.MODE_WALLPAPER_PICKER)
            }

            ShortcutActionType.NEXT_FOLDER -> {
                WallpaperControlBus.requestNextAlbum(context)
            }

            ShortcutActionType.SWITCH_FOLDER -> {
                if (cfg.targetFolderId > 0L) {
                    WallpaperControlBus.requestSwitchFolders(context, listOf(cfg.targetFolderId))
                } else {
                    WallpaperControlBus.requestNextWallpaper(context)
                }
            }

            ShortcutActionType.FOLDER_PICKER -> {
                launchOverlayOrFallback(context, ShortcutOverlayService.MODE_FOLDER_PICKER)
            }

            ShortcutActionType.OPEN_MENU -> {
                launchOverlayOrFallback(context, ShortcutOverlayService.MODE_WALLPAPER_MENU)
            }

            ShortcutActionType.VIEW_ORIGINAL -> {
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

            ShortcutActionType.TOGGLE_FAVORITE -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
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
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ShortcutActionType.TOGGLE_PAUSE -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = WallpaperRepository.getInstance(appContext)
                        val updated = repo.updateConfig { it.copy(isPaused = !it.isPaused) }
                        WallpaperControlBus.notifySettingsChanged(appContext)
                        withContext(Dispatchers.Main) {
                            val msg = if (updated.isPaused) "已暂停自动轮播" else "已恢复自动轮播"
                            Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ShortcutActionType.LOCATE_IN_APP -> {
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    try {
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
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ShortcutActionType.OPEN_SETTINGS -> {
                context.startActivity(
                    Intent(context, com.example.wallpaperchanger.MainActivity::class.java).apply {
                        putExtra(com.example.wallpaperchanger.MainActivity.EXTRA_INITIAL_TAB, 2)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }
                )
            }

            ShortcutActionType.OPEN_APP -> {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(context, com.example.wallpaperchanger.MainActivity::class.java)
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
                context.startActivity(launchIntent)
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
            val action = when (mode) {
                ShortcutOverlayService.MODE_FOLDER_PICKER -> ShortcutHelper.ACTION_FOLDER_PICKER
                ShortcutOverlayService.MODE_WALLPAPER_MENU -> ShortcutPickerDialogActivity.ACTION_WALLPAPER_MENU
                else -> ShortcutHelper.ACTION_PICK_WALLPAPER
            }
            context.startActivity(
                Intent(context, ShortcutPickerDialogActivity::class.java).apply {
                    this.action = action
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    companion object {
        private const val ACTION_SINGLE_WIDGET_CLICK =
            "com.example.wallpaperchanger.widget.SINGLE_CLICK"

        fun pinSingleWidget(context: Context, config: SingleWidgetConfig): Boolean {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            if (!appWidgetManager.isRequestPinAppWidgetSupported) {
                return false
            }
            SingleWidgetConfigStore.savePendingPinConfig(context, config)
            val provider = ComponentName(context, WallpaperSingleWidgetProvider::class.java)
            val callbackIntent = Intent(context, WidgetPinReceiver::class.java).apply {
                setPackage(context.packageName)
            }
            val successCallback = PendingIntent.getBroadcast(
                context,
                60_001,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
        }

        private fun createRoundedWidgetBitmap(
            context: Context,
            source: Bitmap,
            sizePx: Int,
            cornerRadiusPx: Float
        ): Bitmap {
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            out.density = context.resources.displayMetrics.densityDpi
            val canvas = Canvas(out)
            val path = Path().apply {
                addRoundRect(
                    RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                    cornerRadiusPx,
                    cornerRadiusPx,
                    Path.Direction.CW
                )
            }
            canvas.clipPath(path)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                source,
                Rect(0, 0, source.width, source.height),
                Rect(0, 0, sizePx, sizePx),
                paint
            )
            return out
        }

        private fun renderDrawableBitmap(
            context: Context,
            resId: Int,
            sizePx: Int
        ): Bitmap {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            bmp.density = context.resources.displayMetrics.densityDpi
            val canvas = Canvas(bmp)
            val drawable = ContextCompat.getDrawable(context, resId)
            drawable?.setBounds(0, 0, sizePx, sizePx)
            drawable?.draw(canvas)
            return bmp
        }

        private fun buildRemoteViews(context: Context, cfg: SingleWidgetConfig): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_single_custom)
            when (cfg.appearanceMode) {
                WidgetAppearanceMode.INVISIBLE -> {
                    views.setViewVisibility(R.id.single_widget_icon, View.INVISIBLE)
                    views.setViewVisibility(R.id.single_widget_label, View.GONE)
                    views.setViewVisibility(R.id.single_widget_label_plain, View.GONE)
                }

                WidgetAppearanceMode.DEFAULT_ICON, WidgetAppearanceMode.CUSTOM_ICON -> {
                    val density = context.resources.displayMetrics.density
                    val densityDpi = context.resources.displayMetrics.densityDpi
                    val sizeDp = cfg.iconSizeDp.coerceIn(28, 84)
                    val sizePx = (sizeDp * density).toInt().coerceAtLeast(48)
                    val cornerDp = cfg.iconCornerRadiusDp.coerceIn(0, sizeDp / 2)
                    val cornerPx = cornerDp * density

                    val rawBmp = if (cfg.appearanceMode == WidgetAppearanceMode.CUSTOM_ICON) {
                        cfg.iconFilePath?.let { BitmapDecoder.decodeSquareShortcutIcon(it, sizePx.coerceAtLeast(256)) }
                            ?: renderDrawableBitmap(context, R.mipmap.ic_launcher, sizePx)
                    } else {
                        renderDrawableBitmap(context, R.mipmap.ic_launcher, sizePx)
                    }
                    val finalBmp = createRoundedWidgetBitmap(context, rawBmp, sizePx, cornerPx).apply {
                        this.density = densityDpi
                    }

                    views.setViewVisibility(R.id.single_widget_icon, View.VISIBLE)
                    views.setImageViewBitmap(R.id.single_widget_icon, finalBmp)
                    if (cfg.label.isNotBlank()) {
                        if (cfg.showLabelShadow) {
                            views.setViewVisibility(R.id.single_widget_label, View.VISIBLE)
                            views.setViewVisibility(R.id.single_widget_label_plain, View.GONE)
                            views.setTextViewText(R.id.single_widget_label, cfg.label)
                        } else {
                            views.setViewVisibility(R.id.single_widget_label, View.GONE)
                            views.setViewVisibility(R.id.single_widget_label_plain, View.VISIBLE)
                            views.setTextViewText(R.id.single_widget_label_plain, cfg.label)
                        }
                    } else {
                        views.setViewVisibility(R.id.single_widget_label, View.GONE)
                        views.setViewVisibility(R.id.single_widget_label_plain, View.GONE)
                    }
                }
            }
            return views
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val cfg = SingleWidgetConfigStore.loadConfig(context, appWidgetId)
            val views = buildRemoteViews(context, cfg)

            val clickIntent = Intent(context, WallpaperSingleWidgetProvider::class.java).apply {
                action = ACTION_SINGLE_WIDGET_CLICK
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                50_000 + appWidgetId,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.single_widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
