package io.github.urrurr.appblocker.core

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

object Format {

    /** "2 Std. 5 Min.", "45 Min.", "< 1 Min." */
    fun duration(ms: Long, showSeconds: Boolean = false): String {
        if (ms <= 0L) return if (showSeconds) "0 Sek." else "0 Min."
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return when {
            h > 0 && m > 0 -> "$h Std. $m Min."
            h > 0 -> "$h Std."
            m > 0 && showSeconds && s > 0 -> "$m Min. $s Sek."
            m > 0 -> "$m Min."
            showSeconds -> "$s Sek."
            else -> "< 1 Min."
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

    fun bytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.GERMANY, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.GERMANY, "%.1f MB", mb)
        return String.format(Locale.GERMANY, "%.2f GB", mb / 1024.0)
    }

    private val dayFormatter = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)
    private val shortDayFormatter = DateTimeFormatter.ofPattern("EE, d.M.", Locale.GERMANY)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY)

    fun day(day: Day): String {
        val today = Time.today()
        return when (day) {
            today -> "Heute"
            today - 1 -> "Gestern"
            else -> Time.date(day).format(dayFormatter)
        }
    }

    fun dayShort(day: Day): String = Time.date(day).format(shortDayFormatter)

    fun time(ms: Long): String =
        java.time.Instant.ofEpochMilli(ms).atZone(Time.zone()).toLocalTime().format(timeFormatter)
}
