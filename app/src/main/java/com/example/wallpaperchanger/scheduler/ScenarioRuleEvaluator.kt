package com.example.wallpaperchanger.scheduler

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleType
import java.util.Calendar

/**
 * Extensible rule engine for contextual wallpaper switching
 * (time-of-day ranges and connected Wi-Fi SSIDs).
 */
object ScenarioRuleEvaluator {

    suspend fun evaluateTargetGroup(context: Context): Long? {
        val dao = WallpaperDatabase.getInstance(context.applicationContext).wallpaperDao()
        val rules = dao.getEnabledRules()
        if (rules.isEmpty()) return null

        val currentMinutes = getCurrentMinutesOfDay()
        val currentSsid = getConnectedWifiSsid(context)

        for (rule in rules) {
            if (matchesRule(rule, currentMinutes, currentSsid)) {
                return rule.targetGroupId
            }
        }
        return null
    }

    internal fun matchesRule(
        rule: ScheduleRuleEntity,
        currentMinutesOfDay: Int,
        currentSsid: String?
    ): Boolean {
        return when (rule.ruleType) {
            ScheduleRuleType.TIME_RANGE -> matchesTimeRange(rule.conditionValue, currentMinutesOfDay)
            ScheduleRuleType.WIFI_SSID -> {
                !currentSsid.isNullOrBlank() &&
                    currentSsid.equals(rule.conditionValue.trim(), ignoreCase = true)
            }
        }
    }

    internal fun matchesTimeRange(rangeStr: String, currentMinutes: Int): Boolean {
        val parts = rangeStr.trim().split("-")
        if (parts.size != 2) return false
        val start = parseTimeToMinutes(parts[0]) ?: return false
        val end = parseTimeToMinutes(parts[1]) ?: return false

        return if (start <= end) {
            currentMinutes in start..end
        } else {
            // Overnight range, e.g. 22:00-07:00
            currentMinutes >= start || currentMinutes <= end
        }
    }

    private fun parseTimeToMinutes(hhmm: String): Int? {
        val tokens = hhmm.trim().split(":")
        if (tokens.size != 2) return null
        val h = tokens[0].toIntOrNull() ?: return null
        val m = tokens[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun getCurrentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    @Suppress("DEPRECATION")
    private fun getConnectedWifiSsid(context: Context): String? {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val network = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(network) ?: return null
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

            val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (caps.transportInfo as? WifiInfo)?.ssid
            } else {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                wm?.connectionInfo?.ssid
            }

            rawSsid?.removePrefix("\"")?.removeSuffix("\"")
                ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        } catch (_: Exception) {
            null
        }
    }
}
