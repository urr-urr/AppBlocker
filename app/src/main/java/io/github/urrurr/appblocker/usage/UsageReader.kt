package io.github.urrurr.appblocker.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.DailyUsage

/** Reads screen time from the system usage events. */
class UsageReader(private val context: Context) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)

    fun hasPermission(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun readEvents(from: Long, to: Long): List<RawEvent> {
        val list = ArrayList<RawEvent>(2048)
        runCatching {
            val events = usm.queryEvents(from, to) ?: return list
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType in UsageCalculator.RELEVANT_TYPES) {
                    list += RawEvent(e.packageName, e.className, e.eventType, e.timeStamp)
                }
            }
        }
        list.sortBy { it.ts }
        return list
    }

    /** Screen time and launches per app for [start, end). */
    fun screenUsage(start: Long, end: Long): Map<String, AppStat> {
        val events = readEvents(start - LOOKBACK_MS, end)
        return UsageCalculator.compute(events, start, end)
    }

    /** Usage rows for a day. For the current day the interval ends now. */
    fun dayRows(day: Day, now: Long = System.currentTimeMillis()): List<DailyUsage> {
        val start = Time.startOfDay(day)
        val end = minOf(Time.endOfDay(day), now)
        if (end <= start) return emptyList()
        return screenUsage(start, end).map { (pkg, stat) ->
            DailyUsage(day = day, packageName = pkg, screenMs = stat.screenMs, launches = stat.launches)
        }
    }

    companion object {
        /** Events before the interval start are read to catch sessions that began earlier. */
        const val LOOKBACK_MS = 6 * Time.HOUR_MS
    }
}
