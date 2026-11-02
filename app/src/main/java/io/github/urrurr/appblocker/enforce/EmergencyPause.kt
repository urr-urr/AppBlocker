package io.github.urrurr.appblocker.enforce

import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.RuntimeStore
import io.github.urrurr.appblocker.data.SettingsStore

/** Temporarily lifts all restrictions for a few minutes, a limited number of times per day. */
class EmergencyPause(private val runtime: RuntimeStore, private val settings: SettingsStore) {

    fun isActive(now: Long = System.currentTimeMillis()) = runtime.emergency.value.until > now

    fun activeUntil(): Long = runtime.emergency.value.until

    fun remainingToday(now: Long = System.currentTimeMillis()): Int {
        val state = runtime.emergency.value
        val used = if (state.day == Time.dayOf(now)) state.used else 0
        return (settings.value.emergencyPausesPerDay - used).coerceAtLeast(0)
    }

    /** Starts a pause. Returns the end time or null if no pauses are left today. */
    fun start(now: Long = System.currentTimeMillis()): Long? {
        if (isActive(now)) return activeUntil()
        if (remainingToday(now) <= 0) return null
        val state = runtime.emergency.value
        val today = Time.dayOf(now)
        val used = if (state.day == today) state.used else 0
        val until = now + settings.value.emergencyPauseMinutes * Time.MINUTE_MS
        runtime.setEmergency(RuntimeStore.EmergencyState(until, today, used + 1))
        return until
    }

    fun end() {
        val s = runtime.emergency.value
        runtime.setEmergency(s.copy(until = 0))
    }
}
