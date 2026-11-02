package io.github.urrurr.appblocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.urrurr.appblocker.core.DailyWindow
import io.github.urrurr.appblocker.core.Day

/**
 * Restrictions of a single app. A value of 0 for a limit means "no limit".
 * The allowed window is stored as minutes of the day, -1 means "no window".
 */
@Entity(tableName = "app_limits")
data class AppLimit(
    @PrimaryKey val packageName: String,
    val dailyLimitMin: Int = 0,
    val launchLimit: Int = 0,
    val windowStartMin: Int = -1,
    val windowEndMin: Int = -1,
    val paused: Boolean = false,
    val blockInternet: Boolean = false,
) {
    val window: DailyWindow? get() = DailyWindow.ofNullable(windowStartMin, windowEndMin)

    /** True if this entry restricts app usage (internet blocking is handled separately). */
    val restrictsUsage: Boolean
        get() = dailyLimitMin > 0 || launchLimit > 0 || window != null || paused

    val isEmpty: Boolean get() = !restrictsUsage && !blockInternet
}

/** A group of apps sharing a daily time budget and/or an allowed window. */
@Entity(tableName = "limit_groups")
data class LimitGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dailyLimitMin: Int = 0,
    val windowStartMin: Int = -1,
    val windowEndMin: Int = -1,
    val packages: List<String> = emptyList(),
    val enabled: Boolean = true,
) {
    val window: DailyWindow? get() = DailyWindow.ofNullable(windowStartMin, windowEndMin)
}

/**
 * Raw usage of one app on one day as measured by the system (never modified by the user).
 * Corrections are stored separately in [UsageCorrection].
 */
@Entity(tableName = "daily_usage", primaryKeys = ["day", "packageName"])
data class DailyUsage(
    val day: Day,
    val packageName: String,
    val screenMs: Long,
    val launches: Int = 0,
    val wifiBytes: Long = 0,
    val mobileBytes: Long = 0,
)

/**
 * A user correction of an app's screen time on a given day.
 *
 * [correctedMs] is the value the user entered, [rawAtCorrectionMs] the measured value at that
 * moment. For past days the effective value is simply [correctedMs]; for the current day usage
 * that happens after the correction is added on top (see [io.github.urrurr.appblocker.usage.EffectiveUsage]).
 */
@Entity(tableName = "usage_corrections", primaryKeys = ["day", "packageName"])
data class UsageCorrection(
    val day: Day,
    val packageName: String,
    val correctedMs: Long,
    val rawAtCorrectionMs: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "focus_sessions")
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val startedAt: Long,
    /** Planned duration, 0 = open ended (stopwatch). */
    val plannedMs: Long,
    val strict: Boolean = false,
    val endedAt: Long? = null,
    val completed: Boolean = false,
) {
    val isCountdown: Boolean get() = plannedMs > 0
    val plannedEnd: Long? get() = if (plannedMs > 0) startedAt + plannedMs else null

    fun isRunning(now: Long): Boolean = endedAt == null && (plannedEnd == null || now < plannedEnd!!)

    fun durationMs(now: Long): Long {
        val end = endedAt ?: plannedEnd?.coerceAtMost(now) ?: now
        return (end - startedAt).coerceAtLeast(0)
    }
}

enum class FocusType(val label: String, val emoji: String) {
    STUDY("Lernen", "📚"),
    WORK("Arbeit", "💼"),
    CREATIVE("Kreativ", "🎨"),
    READING("Lesen", "📖"),
    SPORT("Sport", "🏃"),
    MEDITATION("Meditation", "🧘"),
    OTHER("Sonstiges", "⭐");

    companion object {
        fun of(name: String): FocusType = entries.firstOrNull { it.name == name } ?: OTHER
    }
}
