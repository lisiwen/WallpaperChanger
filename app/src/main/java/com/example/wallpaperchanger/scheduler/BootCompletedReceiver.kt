package com.example.wallpaperchanger.scheduler

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.widget.WallpaperSingleWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = WallpaperRepository.getInstance(appContext).getOrCreateConfig()
                if (config.intervalMinutes > 0) {
                    WallpaperScheduler.schedulePeriodicChange(appContext, config.intervalMinutes)
                }
                AlarmRuleScheduler.rescheduleAllEnabled(appContext)
                val mgr = AppWidgetManager.getInstance(appContext)
                val singleIds = mgr.getAppWidgetIds(
                    ComponentName(appContext, WallpaperSingleWidgetProvider::class.java)
                )
                for (id in singleIds) {
                    WallpaperSingleWidgetProvider.updateSingleWidget(appContext, mgr, id)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
