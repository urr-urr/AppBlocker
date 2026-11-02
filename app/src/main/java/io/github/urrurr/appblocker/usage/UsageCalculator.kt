package io.github.urrurr.appblocker.usage

/** Minimal copy of a system usage event, so the calculation can be unit tested. */
data class RawEvent(val pkg: String, val cls: String?, val type: Int, val ts: Long)

data class AppStat(val screenMs: Long, val launches: Int)

/**
 * Turns a chronologically sorted list of usage events into per-app screen time and launch counts.
 *
 * Differences to a naive RESUMED/PAUSED pairing (which Mindful uses):
 *  - Activities are tracked per package, so switching activities inside one app is one session
 *    and does not create a new "launch".
 *  - Screen-off and shutdown events close every open session. A missing PAUSED event therefore
 *    can no longer let an app accumulate hours of phantom usage until the end of the day.
 *  - Only one app is in the foreground at a time, so sessions never overlap.
 *  - At the end of the interval the still open session is counted up to [end].
 */
object UsageCalculator {
    // Values of android.app.usage.UsageEvents.Event
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val SCREEN_NON_INTERACTIVE = 16
    const val ACTIVITY_STOPPED = 23
    const val DEVICE_SHUTDOWN = 26
    const val DEVICE_STARTUP = 27

    val RELEVANT_TYPES = setOf(
        ACTIVITY_RESUMED, ACTIVITY_PAUSED, ACTIVITY_STOPPED,
        SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN, DEVICE_STARTUP,
    )

    /**
     * @param events events sorted by timestamp, may start before [start] (look-back).
     * @param start  inclusive interval start (epoch ms)
     * @param end    exclusive interval end (epoch ms); for "today" pass the current time
     */
    fun compute(events: List<RawEvent>, start: Long, end: Long): Map<String, AppStat> {
        val screen = HashMap<String, Long>()
        val launches = HashMap<String, Int>()
        val openActivities = HashMap<String, MutableSet<String>>()
        val sessionStart = HashMap<String, Long>()
        var lastForeground: String? = null

        fun addTime(pkg: String, from: Long, to: Long) {
            val a = maxOf(from, start)
            val b = minOf(to, end)
            if (b > a) screen[pkg] = (screen[pkg] ?: 0L) + (b - a)
        }

        fun close(pkg: String, ts: Long) {
            sessionStart.remove(pkg)?.let { addTime(pkg, it, ts) }
            openActivities.remove(pkg)
        }

        fun closeAll(ts: Long) {
            for (pkg in sessionStart.keys.toList()) close(pkg, ts)
            openActivities.clear()
        }

        for (e in events) {
            if (e.ts >= end) break
            when (e.type) {
                ACTIVITY_RESUMED -> {
                    // Only one app is counted at a time: a newly resumed app ends every other
                    // session. This keeps the total below wall-clock time even if a PAUSED event
                    // went missing.
                    for (other in sessionStart.keys.toList()) if (other != e.pkg) close(other, e.ts)
                    val acts = openActivities.getOrPut(e.pkg) { HashSet() }
                    if (acts.isEmpty() && e.pkg !in sessionStart) {
                        sessionStart[e.pkg] = e.ts
                    }
                    acts += e.cls ?: ""
                    if (lastForeground != e.pkg && e.ts >= start) {
                        launches[e.pkg] = (launches[e.pkg] ?: 0) + 1
                    }
                    lastForeground = e.pkg
                }

                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> {
                    val acts = openActivities[e.pkg] ?: continue
                    acts.remove(e.cls ?: "")
                    if (acts.isEmpty()) close(e.pkg, e.ts)
                }

                SCREEN_NON_INTERACTIVE, DEVICE_SHUTDOWN -> closeAll(e.ts)
                DEVICE_STARTUP -> {
                    // Sessions open before a reboot were never closed properly; drop them.
                    sessionStart.clear()
                    openActivities.clear()
                    lastForeground = null
                }
            }
        }

        // Only the most recently started session is assumed to be still in the foreground.
        sessionStart.maxByOrNull { it.value }?.let { (pkg, from) -> addTime(pkg, from, end) }

        val pkgs = screen.keys + launches.keys
        return pkgs.associateWith { AppStat(screen[it] ?: 0L, launches[it] ?: 0) }
            .filterValues { it.screenMs > 0 || it.launches > 0 }
    }
}
