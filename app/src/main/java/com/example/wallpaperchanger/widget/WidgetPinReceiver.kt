package com.example.wallpaperchanger.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class WidgetPinReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val pendingConfig = SingleWidgetConfigStore.consumePendingPinConfig(context)
            if (pendingConfig != null) {
                SingleWidgetConfigStore.saveConfig(context, appWidgetId, pendingConfig)
            }
            WallpaperSingleWidgetProvider.updateSingleWidget(
                context,
                AppWidgetManager.getInstance(context),
                appWidgetId
            )
        }
        Toast.makeText(context, "小部件已成功添加到桌面", Toast.LENGTH_SHORT).show()
        context.sendBroadcast(
            Intent(ACTION_WIDGET_PINNED).apply { setPackage(context.packageName) }
        )
    }

    companion object {
        const val ACTION_WIDGET_PINNED = "com.example.wallpaperchanger.ACTION_WIDGET_PINNED"
    }
}
