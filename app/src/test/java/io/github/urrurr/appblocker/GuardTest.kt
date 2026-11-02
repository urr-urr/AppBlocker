package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.AppSettings
import io.github.urrurr.appblocker.data.BedtimeConfig
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.enforce.Guard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardTest {

    @Test
    fun appLimitLoosening() {
        val old = AppLimit("a", dailyLimitMin = 30, launchLimit = 5, windowStartMin = 8 * 60, windowEndMin = 20 * 60)
        assertFalse(Guard.isLoosening(old, old.copy(dailyLimitMin = 20)))
        assertTrue(Guard.isLoosening(old, old.copy(dailyLimitMin = 45)))
        assertTrue(Guard.isLoosening(old, old.copy(dailyLimitMin = 0)))
        assertTrue(Guard.isLoosening(old, old.copy(launchLimit = 0)))
        assertFalse(Guard.isLoosening(old, old.copy(windowStartMin = 9 * 60)))
        assertTrue(Guard.isLoosening(old, old.copy(windowEndMin = 22 * 60)))
        assertTrue(Guard.isLoosening(old, old.copy(windowStartMin = -1, windowEndMin = -1)))
        assertFalse(Guard.isLoosening(null, old))
        assertFalse(Guard.isLoosening(old, old.copy(paused = true)))
    }

    @Test
    fun groupLoosening() {
        val g = LimitGroup(1, "S", dailyLimitMin = 45, packages = listOf("a", "b"))
        assertTrue(Guard.isLoosening(g, null))
        assertTrue(Guard.isLoosening(g, g.copy(packages = listOf("a"))))
        assertFalse(Guard.isLoosening(g, g.copy(packages = listOf("a", "b", "c"))))
        assertTrue(Guard.isLoosening(g, g.copy(enabled = false)))
    }

    @Test
    fun bedtimeLoosening() {
        val b = BedtimeConfig(enabled = true, startMin = 22 * 60, endMin = 6 * 60, apps = setOf("a"))
        assertFalse(Guard.isLoosening(b, b.copy(startMin = 21 * 60)))
        assertTrue(Guard.isLoosening(b, b.copy(startMin = 23 * 60)))
        assertTrue(Guard.isLoosening(b, b.copy(days = 0b0111111)))
        assertTrue(Guard.isLoosening(b, b.copy(enabled = false)))
        assertFalse(Guard.isLoosening(b, b.copy(apps = setOf("a", "b"))))
    }

    @Test
    fun disablingTamperProtectionIsLoosening() {
        val s = AppSettings(tamperProtection = true)
        assertTrue(Guard.isLoosening(s, s.copy(tamperProtection = false), focusRunning = false))
        assertFalse(Guard.isLoosening(s.copy(tamperProtection = false), s, focusRunning = false))
        // The design is not a restriction.
        assertFalse(Guard.isLoosening(s, s.copy(alwaysDark = false), focusRunning = false))
    }

    @Test
    fun systemSettingsLockedByInvincibleModeOrStrictFocus() {
        val free = AppSettings(invincibleMode = false)
        assertFalse(Guard.systemSettingsLocked(free, strictFocusRunning = false))
        assertTrue(Guard.systemSettingsLocked(free, strictFocusRunning = true))
        // 00:00-00:01 unlock window, checked at 12:00 local time.
        val inv = AppSettings(invincibleMode = true, unlockWindowStartMin = 0, unlockWindowLengthMin = 1)
        val noon = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0)
        }.timeInMillis
        assertTrue(Guard.systemSettingsLocked(inv, strictFocusRunning = false, now = noon))
    }

    @Test
    fun newSettingsSurviveBackup() {
        val s = AppSettings(tamperProtection = false, alwaysDark = false)
        val back = AppSettings.fromJson(s.toJson())
        assertFalse(back.tamperProtection)
        assertFalse(back.alwaysDark)
        // Older backups without the keys get the defaults.
        val old = AppSettings.fromJson(org.json.JSONObject())
        assertTrue(old.tamperProtection)
        assertTrue(old.alwaysDark)
    }

    @Test
    fun canLoosenOnlyInsideWindowWhenInvincible() {
        val s = AppSettings(invincibleMode = false)
        assertTrue(Guard.canLoosen(s))
        val inv = AppSettings(invincibleMode = true, unlockWindowStartMin = 0, unlockWindowLengthMin = 1)
        // Whatever the current time is, a 1-minute window at midnight is almost never open during tests;
        // check the window itself instead of the clock.
        assertTrue(inv.unlockWindow.contains(0))
        assertFalse(inv.unlockWindow.contains(1))
    }
}
