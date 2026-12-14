package com.example.wallpaperchanger

import com.example.wallpaperchanger.data.local.entity.ScheduleRuleEntity
import com.example.wallpaperchanger.data.local.entity.ScheduleRuleType
import com.example.wallpaperchanger.scheduler.ScenarioRuleEvaluator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioRuleEvaluatorTest {

    @Test
    fun daytimeTimeRangeMatchesWithinBounds() {
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("08:00-18:00", 8 * 60))
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("08:00-18:00", 12 * 60 + 30))
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("08:00-18:00", 18 * 60))
        assertFalse(ScenarioRuleEvaluator.matchesTimeRange("08:00-18:00", 7 * 60 + 59))
        assertFalse(ScenarioRuleEvaluator.matchesTimeRange("08:00-18:00", 18 * 60 + 1))
    }

    @Test
    fun overnightTimeRangeMatchesAcrossMidnight() {
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("22:00-07:00", 23 * 60))
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("22:00-07:00", 2 * 60 + 15))
        assertTrue(ScenarioRuleEvaluator.matchesTimeRange("22:00-07:00", 7 * 60))
        assertFalse(ScenarioRuleEvaluator.matchesTimeRange("22:00-07:00", 12 * 60))
        assertFalse(ScenarioRuleEvaluator.matchesTimeRange("22:00-07:00", 21 * 60 + 59))
    }

    @Test
    fun wifiSsidRuleMatchesCaseInsensitively() {
        val rule = ScheduleRuleEntity(
            id = 1L,
            name = "Home",
            ruleType = ScheduleRuleType.WIFI_SSID,
            conditionValue = "Home_5G",
            targetGroupId = 10L
        )
        assertTrue(ScenarioRuleEvaluator.matchesRule(rule, 0, "home_5g"))
        assertFalse(ScenarioRuleEvaluator.matchesRule(rule, 0, "Office_WiFi"))
        assertFalse(ScenarioRuleEvaluator.matchesRule(rule, 0, null))
    }
}
