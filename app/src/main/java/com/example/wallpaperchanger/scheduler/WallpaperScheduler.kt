package com.example.wallpaperchanger.scheduler

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.wallpaperchanger.engine.WallpaperControlBus
import java.util.concurrent.TimeUnit

object WallpaperScheduler {

    private const val UNIQUE_PERIODIC_WORK = "instant_wallpaper_periodic_change"

    fun schedulePeriodicChange(context: Context, intervalMinutes: Int) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (intervalMinutes <= 0) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }

        val safeInterval = intervalMinutes.coerceAtLeast(15).toLong()
        val request = PeriodicWorkRequestBuilder<WallpaperChangeWorker>(
            safeInterval,
            TimeUnit.MINUTES
        ).build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateNext(context: Context) {
        WallpaperControlBus.requestNextWallpaper(context.applicationContext)
    }
}
