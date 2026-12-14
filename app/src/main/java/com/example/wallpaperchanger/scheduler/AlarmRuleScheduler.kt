package com.example.wallpaperchanger.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.ScheduledAlarmRuleEntity
import java.util.Calendar

object AlarmRuleScheduler {

    const val EXTRA_RULE_ID = "extra_rule_id"

    suspend fun rescheduleAllEnabled(context: Context) {
        val dao = WallpaperDatabase.getInstance(context.applicationContext).wallpaperDao()
        val rules = dao.getEnabledScheduledAlarmRules()
        for (rule in rules) {
            scheduleRule(context, rule)
        }
    }

    fun scheduleRule(context: Context, rule: ScheduledAlarmRuleEntity) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, rule.id)

        if (!rule.isEnabled || rule.daysOfWeekMask == 0) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val triggerAtMillis = computeNextTriggerMillis(rule.hour, rule.minute, rule.daysOfWeekMask)
            ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelRule(context: Context, ruleId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context, ruleId))
    }

    internal fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        daysOfWeekMask: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (daysOfWeekMask == 0) return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (dayOffset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            if (candidate.timeInMillis <= nowMillis) continue
            val bitIndex = calendarDayToBitIndex(candidate.get(Calendar.DAY_OF_WEEK))
            if ((daysOfWeekMask and (1 shl bitIndex)) != 0) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    private fun calendarDayToBitIndex(calendarDay: Int): Int = when (calendarDay) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> 0
    }

    private fun buildPendingIntent(context: Context, ruleId: Long): PendingIntent {
        val intent = Intent(context.applicationContext, ScheduledRuleReceiver::class.java).apply {
            putExtra(EXTRA_RULE_ID, ruleId)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            (40_000 + ruleId).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
