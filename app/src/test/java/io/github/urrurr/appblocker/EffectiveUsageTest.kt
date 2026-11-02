package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.data.DailyUsage
import io.github.urrurr.appblocker.data.UsageCorrection
import io.github.urrurr.appblocker.usage.EffectiveUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectiveUsageTest {
    private val min = 60_000L

    @Test
    fun noCorrectionUsesRaw() {
        assertEquals(30 * min, EffectiveUsage.apply(30 * min, null))
    }

    @Test
    fun pastDayCorrectionIsAbsolute() {
        val c = UsageCorrection(day = 1, packageName = "a", correctedMs = 20 * min, rawAtCorrectionMs = 180 * min)
        assertEquals(20 * min, EffectiveUsage.apply(180 * min, c))
    }

    @Test
    fun todayCorrectionKeepsCountingNewUsage() {
        // Corrected 2h phantom usage down to 10 min, then the app is used for 5 more minutes
        val c = UsageCorrection(day = 1, packageName = "a", correctedMs = 10 * min, rawAtCorrectionMs = 120 * min)
        assertEquals(15 * min, EffectiveUsage.apply(125 * min, c))
    }

    @Test
    fun correctionCanAddUsageForUntrackedApp() {
        val day = EffectiveUsage.buildDay(
            day = 5,
            raw = emptyList(),
            corrections = listOf(UsageCorrection(5, "a", 42 * min, 0)),
            excluded = emptySet(),
        )
        assertEquals(42 * min, day.totalMs)
        assertTrue(day.app("a")!!.corrected)
    }

    @Test
    fun excludedAppsNeverCountTowardsTotals() {
        val raw = listOf(
            DailyUsage(3, "a", 60 * min, 3, wifiBytes = 100),
            DailyUsage(3, "launcher", 90 * min, 30, wifiBytes = 50),
            DailyUsage(3, "b", 15 * min, 1),
        )
        val day = EffectiveUsage.buildDay(3, raw, emptyList(), excluded = setOf("launcher"))
        assertEquals(75 * min, day.totalMs)
        assertEquals(4, day.totalLaunches)
        assertEquals(100, day.totalWifi)
        assertEquals(listOf("launcher"), day.excluded.map { it.packageName })
        assertFalse(day.included.any { it.packageName == "launcher" })
        // ... but its own usage stays visible
        assertEquals(90 * min, day.app("launcher")!!.effectiveMs)
    }

    @Test
    fun excludedAndCorrectedApp() {
        val day = EffectiveUsage.buildDay(
            3,
            listOf(DailyUsage(3, "a", 60 * min)),
            listOf(UsageCorrection(3, "a", 5 * min, 60 * min)),
            excluded = setOf("a"),
        )
        assertEquals(0, day.totalMs)
        assertEquals(5 * min, day.app("a")!!.effectiveMs)
    }
}
