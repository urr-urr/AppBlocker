package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.core.DailyWindow
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.enforce.BlockReason
import io.github.urrurr.appblocker.enforce.RestrictionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictionEvaluatorTest {
    private val min = 60_000L

    @Test
    fun underLimitAllowsAndReportsRemaining() {
        val v = RestrictionEvaluator.evaluate(
            "a", AppLimit("a", dailyLimitMin = 30), emptyList(), mapOf("a" to 20 * min), 1, minuteOfDay = 600,
        )
        assertFalse(v.blocked)
        assertEquals(10 * min, v.remainingMs)
        assertEquals(10 * min, v.nextCheckMs)
    }

    @Test
    fun limitReachedBlocks() {
        val v = RestrictionEvaluator.evaluate(
            "a", AppLimit("a", dailyLimitMin = 30), emptyList(), mapOf("a" to 30 * min), 1, minuteOfDay = 600,
        )
        assertEquals(BlockReason.APP_LIMIT, v.reason)
    }

    @Test
    fun correctedUsageIsWhatCounts() {
        // Raw usage was 2h but the user corrected it to 10 min: the 30 min limit is not reached.
        val v = RestrictionEvaluator.evaluate(
            "a", AppLimit("a", dailyLimitMin = 30), emptyList(), mapOf("a" to 10 * min), 1, minuteOfDay = 600,
        )
        assertFalse(v.blocked)
    }

    @Test
    fun groupBudgetIsShared() {
        val group = LimitGroup(id = 1, name = "Social", dailyLimitMin = 45, packages = listOf("a", "b"))
        val usage = mapOf("a" to 30 * min, "b" to 15 * min)
        val v = RestrictionEvaluator.evaluate("b", null, listOf(group), usage, 1, 600)
        assertEquals(BlockReason.GROUP_LIMIT, v.reason)
        assertEquals("Social", v.groupName)
    }

    @Test
    fun disabledGroupIsIgnored() {
        val group = LimitGroup(id = 1, name = "Social", dailyLimitMin = 1, packages = listOf("a"), enabled = false)
        val v = RestrictionEvaluator.evaluate("a", null, listOf(group), mapOf("a" to 60 * min), 1, 600)
        assertFalse(v.blocked)
    }

    @Test
    fun launchLimit() {
        val limit = AppLimit("a", launchLimit = 3)
        assertFalse(RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 3, 600).blocked)
        assertEquals(BlockReason.LAUNCH_LIMIT, RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 4, 600).reason)
    }

    @Test
    fun overnightWindow() {
        val limit = AppLimit("a", windowStartMin = 18 * 60, windowEndMin = 2 * 60)
        assertFalse(RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 1, 23 * 60).blocked)
        assertFalse(RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 1, 60).blocked)
        assertEquals(BlockReason.APP_WINDOW, RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 1, 12 * 60).reason)
    }

    @Test
    fun windowBoundarySchedulesRecheck() {
        val limit = AppLimit("a", windowStartMin = 8 * 60, windowEndMin = 20 * 60)
        val v = RestrictionEvaluator.evaluate("a", limit, emptyList(), emptyMap(), 1, minuteOfDay = 19 * 60 + 50, msIntoMinute = 30_000)
        assertEquals(10 * min - 30_000, v.nextCheckMs)
    }

    @Test
    fun pausedBlocksImmediately() {
        assertEquals(BlockReason.PAUSED, RestrictionEvaluator.evaluate("a", AppLimit("a", paused = true), emptyList(), emptyMap(), 0, 0).reason)
    }

    @Test
    fun noRestrictions() {
        val v = RestrictionEvaluator.evaluate("a", null, emptyList(), emptyMap(), 100, 0)
        assertFalse(v.blocked)
        assertNull(v.nextCheckMs)
    }

    @Test
    fun dailyWindowBoundaries() {
        val w = DailyWindow(22 * 60, 6 * 60)
        assertTrue(w.contains(23 * 60))
        assertTrue(w.contains(0))
        assertFalse(w.contains(6 * 60))
        assertEquals(8 * 60, w.lengthMin)
        assertEquals(60, w.minutesUntilNextBoundary(21 * 60))
    }
}
