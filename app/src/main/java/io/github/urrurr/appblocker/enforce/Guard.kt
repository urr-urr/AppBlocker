package io.github.urrurr.appblocker.enforce

import io.github.urrurr.appblocker.core.DailyWindow
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.AppSettings
import io.github.urrurr.appblocker.data.BedtimeConfig
import io.github.urrurr.appblocker.data.LimitGroup

/**
 * Invincible mode: restrictions can always be tightened, but loosening them is only possible
 * inside a short daily unlock window chosen by the user.
 */
object Guard {

    fun canLoosen(s: AppSettings, now: Long = System.currentTimeMillis()): Boolean =
        !s.invincibleMode || s.unlockWindow.contains(Time.minuteOfDay(now))

    /**
     * True while the system settings that could switch AppBlocker off are off-limits: invincible
     * mode outside the unlock window, or a strict focus session that may not be ended early.
     */
    fun systemSettingsLocked(s: AppSettings, strictFocusRunning: Boolean, now: Long = System.currentTimeMillis()): Boolean =
        strictFocusRunning || !canLoosen(s, now)

    fun lockedMessage(s: AppSettings): String =
        "Unbesiegbar-Modus: Lockern ist nur zwischen ${Format.minuteOfDay(s.unlockWindow.startMin)} " +
            "und ${Format.minuteOfDay(s.unlockWindow.endMin)} Uhr möglich."

    private fun limitLoosened(old: Int, new: Int) = old > 0 && (new <= 0 || new > old)

    /** True if every minute of [inner] is inside [outer]. A null window means "always allowed". */
    fun windowWithin(inner: DailyWindow?, outer: DailyWindow?): Boolean {
        if (outer == null) return true
        if (inner == null) return outer.lengthMin >= Time.DAY_MINUTES
        return (0 until Time.DAY_MINUTES).none { inner.contains(it) && !outer.contains(it) }
    }

    fun isLoosening(old: AppLimit?, new: AppLimit): Boolean {
        if (old == null) return false
        return limitLoosened(old.dailyLimitMin, new.dailyLimitMin) ||
            limitLoosened(old.launchLimit, new.launchLimit) ||
            !windowWithin(new.window, old.window) ||
            (old.paused && !new.paused)
    }

    /** [new] == null means the group gets deleted. */
    fun isLoosening(old: LimitGroup?, new: LimitGroup?): Boolean {
        if (old == null) return false
        if (new == null) return old.enabled && (old.dailyLimitMin > 0 || old.window != null)
        return (old.enabled && !new.enabled) ||
            limitLoosened(old.dailyLimitMin, new.dailyLimitMin) ||
            !windowWithin(new.window, old.window) ||
            (old.packages - new.packages.toSet()).isNotEmpty()
    }

    fun isLoosening(old: BedtimeConfig, new: BedtimeConfig): Boolean {
        if (!old.enabled) return false
        if (!new.enabled) return true
        val oldDays = (0 until 7).filter { old.dayEnabled(it) }
        return oldDays.any { !new.dayEnabled(it) } ||
            (old.apps - new.apps).isNotEmpty() ||
            (old.dnd && !new.dnd) ||
            !windowWithin(old.window, new.window)
    }

    /** Checks all settings that weaken protection. */
    fun isLoosening(old: AppSettings, new: AppSettings, focusRunning: Boolean): Boolean =
        (old.invincibleMode && !new.invincibleMode) ||
            old.unlockWindowStartMin != new.unlockWindowStartMin ||
            new.unlockWindowLengthMin > old.unlockWindowLengthMin ||
            (old.uninstallProtection && !new.uninstallProtection) ||
            (old.tamperProtection && !new.tamperProtection) ||
            (old.appLock && !new.appLock) ||
            new.emergencyPausesPerDay > old.emergencyPausesPerDay ||
            new.emergencyPauseMinutes > old.emergencyPauseMinutes ||
            (focusRunning && (old.focusApps - new.focusApps).isNotEmpty()) ||
            isLoosening(old.bedtime, new.bedtime) ||
            (old.blockedWebsites - new.blockedWebsites).isNotEmpty() ||
            (old.blockAdultSites && !new.blockAdultSites) ||
            (old.blockedShorts - new.blockedShorts).isNotEmpty() ||
            (old.blockedShorts.isNotEmpty() && new.shortsAllowanceMin > old.shortsAllowanceMin)
}
