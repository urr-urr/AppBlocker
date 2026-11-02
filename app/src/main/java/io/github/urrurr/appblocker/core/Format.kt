package io.github.urrurr.appblocker.core

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

object Format {

    /** "2 h 5 min", "45 min", "< 1 min" */
    fun duration(ms: Long, showSeconds: Boolean = false): String {
        if (ms <= 0L) return if (showSeconds) "0 s" else "0 min"
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 && m > 0 -> "$h h $m min"
            h > 0 -> "$h h"
            m > 0 && showSeconds && s > 0 -> "$m min $s s"
            m > 0 -> "$m min"
            showSeconds -> "$s s"
            else -> "< 1 min"
        }
    }

    /** Compact form for chart labels: "2h 5m", "45m". */
    fun durationShort(ms: Long): String {
        val totalMin = (ms / 60_000.0).roundToLong()
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    /** Clock style "01:23:45" / "23:45" for timers. */
    fun clock(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0) + 999) / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%02d:%02d", m, s)
    }

    fun minuteOfDay(min: Int): String = String.format(Locale.ROOT, "%02d:%02d", (min / 60) % 24, min % 60)

    // English words, German number formats: day before month ("Monday, 2.11.") and 24-hour times.
    private val dayFormatter = DateTimeFormatter.ofPattern("EEEE, d.M.", Locale.ENGLISH)
    private val shortDayFormatter = DateTimeFormatter.ofPattern("EEE, d.M.", Locale.ENGLISH)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    fun day(day: Day): String {
        val today = Time.today()
        return when (day) {
            today -> "Today"
            today - 1 -> "Yesterday"
            else -> Time.date(day).format(dayFormatter)
        }
    }

    fun dayShort(day: Day): String = Time.date(day).format(shortDayFormatter)

    fun time(ms: Long): String =
        java.time.Instant.ofEpochMilli(ms).atZone(Time.zone()).toLocalTime().format(timeFormatter)
}
