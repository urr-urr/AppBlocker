package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.usage.RawEvent
import io.github.urrurr.appblocker.usage.UsageCalculator
import io.github.urrurr.appblocker.usage.UsageCalculator.ACTIVITY_PAUSED
import io.github.urrurr.appblocker.usage.UsageCalculator.ACTIVITY_RESUMED
import io.github.urrurr.appblocker.usage.UsageCalculator.ACTIVITY_STOPPED
import io.github.urrurr.appblocker.usage.UsageCalculator.DEVICE_STARTUP
import io.github.urrurr.appblocker.usage.UsageCalculator.SCREEN_NON_INTERACTIVE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageCalculatorTest {
    private val min = 60_000L

    private fun resumed(pkg: String, ts: Long, cls: String = "Main") = RawEvent(pkg, cls, ACTIVITY_RESUMED, ts)
    private fun paused(pkg: String, ts: Long, cls: String = "Main") = RawEvent(pkg, cls, ACTIVITY_PAUSED, ts)
    private fun stopped(pkg: String, ts: Long, cls: String = "Main") = RawEvent(pkg, cls, ACTIVITY_STOPPED, ts)
    private fun screenOff(ts: Long) = RawEvent("android", null, SCREEN_NON_INTERACTIVE, ts)

    @Test
    fun simpleSession() {
        val r = UsageCalculator.compute(listOf(resumed("a", 10 * min), paused("a", 25 * min)), 0, 60 * min)
        assertEquals(15 * min, r["a"]!!.screenMs)
        assertEquals(1, r["a"]!!.launches)
    }

    @Test
    fun activitySwitchInsideAppIsOneSessionAndOneLaunch() {
        val events = listOf(
            resumed("a", 0, "A1"),
            paused("a", 5 * min, "A1"),
            resumed("a", 5 * min + 100, "A2"),
            stopped("a", 5 * min + 200, "A1"),
            paused("a", 10 * min, "A2"),
        )
        val r = UsageCalculator.compute(events, 0, 60 * min)
        // The tiny gap between A1 paused and A2 resumed is not counted
        assertEquals(10 * min - 100, r["a"]!!.screenMs)
        assertEquals(1, r["a"]!!.launches)
    }

    @Test
    fun missingPauseIsClosedByScreenOff() {
        // App "a" never receives a PAUSED event (system bug); Mindful counted it until midnight.
        val events = listOf(resumed("a", 10 * min), screenOff(20 * min))
        val r = UsageCalculator.compute(events, 0, 24 * 60 * min)
        assertEquals(10 * min, r["a"]!!.screenMs)
    }

    @Test
    fun missingPauseIsClosedByNextApp() {
        val events = listOf(resumed("a", 0), resumed("b", 10 * min), paused("b", 15 * min))
        val r = UsageCalculator.compute(events, 0, 60 * min)
        assertEquals(10 * min, r["a"]!!.screenMs)
        assertEquals(5 * min, r["b"]!!.screenMs)
    }

    @Test
    fun sessionAcrossIntervalStartIsClipped() {
        val start = 60 * min
        val events = listOf(resumed("a", 50 * min), paused("a", 70 * min))
        val r = UsageCalculator.compute(events, start, 120 * min)
        assertEquals(10 * min, r["a"]!!.screenMs)
        // The launch happened before the interval
        assertEquals(0, r["a"]!!.launches)
    }

    @Test
    fun openSessionCountsUntilEnd() {
        val r = UsageCalculator.compute(listOf(resumed("a", 50 * min)), 0, 60 * min)
        assertEquals(10 * min, r["a"]!!.screenMs)
    }

    @Test
    fun returningToSameAppAfterScreenOffIsNoNewLaunch() {
        val events = listOf(
            resumed("a", 0), screenOff(5 * min), paused("a", 5 * min + 10),
            resumed("a", 10 * min), paused("a", 12 * min),
            resumed("launcher", 12 * min), paused("launcher", 13 * min),
            resumed("a", 13 * min), paused("a", 14 * min),
        )
        val r = UsageCalculator.compute(events, 0, 60 * min)
        assertEquals(8 * min, r["a"]!!.screenMs)
        assertEquals(2, r["a"]!!.launches)
    }

    @Test
    fun rebootDropsDanglingSession() {
        val events = listOf(resumed("a", 0), RawEvent("android", null, DEVICE_STARTUP, 30 * min))
        val r = UsageCalculator.compute(events, 0, 60 * min)
        assertNull(r["a"]?.takeIf { it.screenMs > 0 })
    }
}
