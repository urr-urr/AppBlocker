package io.github.urrurr.appblocker.enforce

import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.LimitGroup

enum class BlockReason(val title: String) {
    FOCUS("Fokus-Sitzung läuft"),
    BEDTIME("Schlafenszeit"),
    PAUSED("App pausiert"),
    APP_WINDOW("Außerhalb der erlaubten Zeit"),
    GROUP_WINDOW("Außerhalb der erlaubten Zeit der Gruppe"),
    APP_LIMIT("Tageslimit erreicht"),
    GROUP_LIMIT("Gruppenlimit erreicht"),
    LAUNCH_LIMIT("Maximale Starts erreicht"),
    WEBSITE("Website blockiert"),
}

data class Verdict(
    val reason: BlockReason?,
    val groupName: String? = null,
    /** Remaining time until the tightest time limit is hit. */
    val remainingMs: Long? = null,
    /** When the verdict might change (window boundary or limit), relative to now. */
    val nextCheckMs: Long? = null,
) {
    val blocked get() = reason != null

    companion object {
        val ALLOW = Verdict(null)
    }
}

/** Pure decision logic for app limits and groups. */
object RestrictionEvaluator {

    /**
     * @param usage effective (corrected) screen time today per package
     * @param launches launches of [pkg] today, including the current one
     * @param minuteOfDay current local minute of the day
     * @param msIntoMinute milliseconds elapsed in the current minute
     */
    fun evaluate(
        pkg: String,
        limit: AppLimit?,
        groups: List<LimitGroup>,
        usage: Map<String, Long>,
        launches: Int,
        minuteOfDay: Int,
        msIntoMinute: Long = 0,
    ): Verdict {
        val activeGroups = groups.filter { it.enabled && pkg in it.packages }

        if (limit?.paused == true) return Verdict(BlockReason.PAUSED)
        limit?.window?.let { if (!it.contains(minuteOfDay)) return Verdict(BlockReason.APP_WINDOW) }
        for (g in activeGroups) {
            g.window?.let { if (!it.contains(minuteOfDay)) return Verdict(BlockReason.GROUP_WINDOW, g.name) }
        }

        var remaining: Long? = null
        if (limit != null && limit.dailyLimitMin > 0) {
            val left = limit.dailyLimitMin * Time.MINUTE_MS - (usage[pkg] ?: 0L)
            if (left <= 0) return Verdict(BlockReason.APP_LIMIT)
            remaining = left
        }
        for (g in activeGroups) {
            if (g.dailyLimitMin <= 0) continue
            val used = g.packages.sumOf { usage[it] ?: 0L }
            val left = g.dailyLimitMin * Time.MINUTE_MS - used
            if (left <= 0) return Verdict(BlockReason.GROUP_LIMIT, g.name)
            remaining = minOf(remaining ?: left, left)
        }
        if (limit != null && limit.launchLimit > 0 && launches > limit.launchLimit) {
            return Verdict(BlockReason.LAUNCH_LIMIT)
        }

        val windows = listOfNotNull(limit?.window) + activeGroups.mapNotNull { it.window }
        val windowCheck = windows.minOfOrNull { it.minutesUntilNextBoundary(minuteOfDay) * Time.MINUTE_MS - msIntoMinute }
        val next = listOfNotNull(remaining, windowCheck).minOrNull()
        return Verdict(null, remainingMs = remaining, nextCheckMs = next)
    }
}
