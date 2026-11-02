package io.github.urrurr.appblocker.usage

import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.data.DailyUsage
import io.github.urrurr.appblocker.data.UsageCorrection

/** One app's usage on one day after applying corrections and exclusions. */
data class AppDayUsage(
    val packageName: String,
    val rawMs: Long,
    val effectiveMs: Long,
    val launches: Int,
    val corrected: Boolean,
    val excluded: Boolean,
)

data class DayUsage(
    val day: Day,
    /** All apps (including excluded ones), sorted by effective usage descending. */
    val apps: List<AppDayUsage>,
) {
    private val counted get() = apps.asSequence().filterNot { it.excluded }

    /** Total screen time of all *included* apps. Excluded apps never count, on any day. */
    val totalMs: Long get() = counted.sumOf { it.effectiveMs }
    val totalLaunches: Int get() = counted.sumOf { it.launches }

    val included: List<AppDayUsage> get() = apps.filterNot { it.excluded }
    val excluded: List<AppDayUsage> get() = apps.filter { it.excluded }

    fun app(pkg: String): AppDayUsage? = apps.firstOrNull { it.packageName == pkg }

    companion object {
        fun empty(day: Day) = DayUsage(day, emptyList())
    }
}

object EffectiveUsage {

    /** Number of past days (today not included) the averages are taken over. */
    const val AVERAGE_DAYS = 14

    /**
     * Average per day of [value] over [days]. Only days with any recorded usage count (before
     * AppBlocker was installed there is none); on such a day an app that was not used counts as 0.
     */
    fun averagePerDay(days: List<DayUsage>, value: (DayUsage) -> Long): Long? {
        val withData = days.filter { d -> d.apps.any { it.effectiveMs > 0 } }
        if (withData.isEmpty()) return null
        return withData.sumOf(value) / withData.size
    }

    /**
     * Effective screen time for an app with a correction.
     *
     * The user sets an absolute value. Usage measured *after* the correction was saved (only
     * possible for the current day) is added on top, so correcting today's value in the morning
     * does not freeze the counter. For past days raw == rawAtCorrection, so the result is exactly
     * the entered value.
     */
    fun apply(rawMs: Long, correction: UsageCorrection?): Long {
        if (correction == null) return rawMs
        val growthSinceCorrection = (rawMs - correction.rawAtCorrectionMs).coerceAtLeast(0)
        return (correction.correctedMs + growthSinceCorrection).coerceAtLeast(0)
    }

    /** Merges raw rows, corrections and the exclusion list into a [DayUsage]. */
    fun buildDay(
        day: Day,
        raw: Collection<DailyUsage>,
        corrections: Collection<UsageCorrection>,
        excluded: Set<String>,
    ): DayUsage {
        val rawByPkg = raw.associateBy { it.packageName }
        val corrByPkg = corrections.associateBy { it.packageName }
        val pkgs = rawByPkg.keys + corrByPkg.keys
        val apps = pkgs.map { pkg ->
            val r = rawByPkg[pkg]
            val c = corrByPkg[pkg]
            val rawMs = r?.screenMs ?: 0L
            AppDayUsage(
                packageName = pkg,
                rawMs = rawMs,
                effectiveMs = apply(rawMs, c),
                launches = r?.launches ?: 0,
                corrected = c != null,
                excluded = pkg in excluded,
            )
        }.filter { it.effectiveMs > 0 || it.launches > 0 || it.corrected }
            .sortedByDescending { it.effectiveMs }
        return DayUsage(day, apps)
    }
}
