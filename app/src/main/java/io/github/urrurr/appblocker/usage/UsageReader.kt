package io.github.urrurr.appblocker.usage

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.DailyUsage

/** Reads screen time and data usage from the system services. */
class UsageReader(private val context: Context) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val nsm = context.getSystemService(NetworkStatsManager::class.java)
    private val uidPackages = HashMap<Int, String?>()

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

    /** Wi-Fi and mobile bytes per package for [start, end). */
    fun networkUsage(start: Long, end: Long): Map<String, Pair<Long, Long>> {
        val wifi = queryNetwork(ConnectivityManager.TYPE_WIFI, start, end)
        val mobile = queryNetwork(ConnectivityManager.TYPE_MOBILE, start, end)
        return (wifi.keys + mobile.keys).associateWith { (wifi[it] ?: 0L) to (mobile[it] ?: 0L) }
    }

    private fun queryNetwork(type: Int, start: Long, end: Long): Map<String, Long> {
        val result = HashMap<String, Long>()
        runCatching {
            @Suppress("DEPRECATION")
            val stats = nsm.querySummary(type, null, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val pkg = packageForUid(bucket.uid) ?: continue
                result[pkg] = (result[pkg] ?: 0L) + bucket.rxBytes + bucket.txBytes
            }
            stats.close()
        }
        return result
    }

    private fun packageForUid(uid: Int): String? = synchronized(uidPackages) {
        uidPackages.getOrPut(uid) {
            if (uid < Process.FIRST_APPLICATION_UID) null
            else context.packageManager.getPackagesForUid(uid)?.firstOrNull()
        }
    }

    /** Complete usage rows for a day. For the current day the interval ends now. */
    fun dayRows(day: Day, now: Long = System.currentTimeMillis(), includeNetwork: Boolean = true): List<DailyUsage> {
        val start = Time.startOfDay(day)
        val end = minOf(Time.endOfDay(day), now)
        if (end <= start) return emptyList()
        val screen = screenUsage(start, end)
        val net = if (includeNetwork) networkUsage(start, end) else emptyMap()
        return (screen.keys + net.keys).map { pkg ->
            val s = screen[pkg]
            val n = net[pkg]
            DailyUsage(
                day = day,
                packageName = pkg,
                screenMs = s?.screenMs ?: 0,
                launches = s?.launches ?: 0,
                wifiBytes = n?.first ?: 0,
                mobileBytes = n?.second ?: 0,
            )
        }
    }

    companion object {
        /** Events before the interval start are read to catch sessions that began earlier. */
        const val LOOKBACK_MS = 6 * Time.HOUR_MS
    }
}
