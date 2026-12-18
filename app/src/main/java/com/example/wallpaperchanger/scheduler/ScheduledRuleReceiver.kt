package com.example.wallpaperchanger.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.engine.WallpaperControlBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class ScheduledRuleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val ruleId = intent.getLongExtra(AlarmRuleScheduler.EXTRA_RULE_ID, -1L)
        if (ruleId <= 0L) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = com.example.wallpaperchanger.engine.WallpaperRepository.getInstance(appContext)
                if (repo.getOrCreateConfig().isPaused) return@launch

                val dao = WallpaperDatabase.getInstance(appContext).wallpaperDao()
                val triggeredRule = dao.getScheduledAlarmRuleById(ruleId) ?: return@launch
                if (!triggeredRule.isEnabled) return@launch

                // Reschedule this rule for next occurrence first
                AlarmRuleScheduler.scheduleRule(appContext, triggeredRule)

                // Deduplicate simultaneous triggers within the same minute
                val cal = Calendar.getInstance()
                val minuteKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-${triggeredRule.hour}:${triggeredRule.minute}"
                val prefs = appContext.getSharedPreferences(DEDUP_PREFS, Context.MODE_PRIVATE)
                synchronized(DEDUP_LOCK) {
                    if (prefs.getString(KEY_LAST_MINUTE, null) == minuteKey) {
                        return@launch
                    }
                    prefs.edit().putString(KEY_LAST_MINUTE, minuteKey).apply()
                }

                // Merge folder IDs from all enabled rules matching this exact hour:minute & weekday
                val bitIndex = when (cal.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.MONDAY -> 0
                    Calendar.TUESDAY -> 1
                    Calendar.WEDNESDAY -> 2
                    Calendar.THURSDAY -> 3
                    Calendar.FRIDAY -> 4
                    Calendar.SATURDAY -> 5
                    Calendar.SUNDAY -> 6
                    else -> 0
                }
                val matchingRules = dao.getEnabledScheduledAlarmRules().filter { r ->
                    r.hour == triggeredRule.hour &&
                        r.minute == triggeredRule.minute &&
                        (r.daysOfWeekMask and (1 shl bitIndex)) != 0
                }

                val mergedFolderIds = matchingRules
                    .flatMap { it.getFolderIds() }
                    .distinct()

                if (mergedFolderIds.isNotEmpty()) {
                    WallpaperControlBus.requestSwitchFolders(appContext, mergedFolderIds)
                } else {
                    WallpaperControlBus.requestNextWallpaper(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val DEDUP_LOCK = Any()
        private const val DEDUP_PREFS = "scheduled_rule_dedup"
        private const val KEY_LAST_MINUTE = "last_triggered_minute_key"
    }
}
