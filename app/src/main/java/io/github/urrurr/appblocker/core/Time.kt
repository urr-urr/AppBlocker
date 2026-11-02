package io.github.urrurr.appblocker.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** A calendar day is identified by [LocalDate.toEpochDay]. */
typealias Day = Long

object Time {
    const val MINUTE_MS = 60_000L
    const val HOUR_MS = 60 * MINUTE_MS
    const val DAY_MINUTES = 24 * 60

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun today(now: Long = System.currentTimeMillis()): Day = dayOf(now)

    fun dayOf(ms: Long): Day = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate().toEpochDay()

    fun startOfDay(day: Day): Long = LocalDate.ofEpochDay(day).atStartOfDay(zone()).toInstant().toEpochMilli()

    fun endOfDay(day: Day): Long = startOfDay(day + 1)

    fun date(day: Day): LocalDate = LocalDate.ofEpochDay(day)

    fun minuteOfDay(now: Long = System.currentTimeMillis()): Int {
        val t = Instant.ofEpochMilli(now).atZone(zone()).toLocalTime()
        return t.hour * 60 + t.minute
    }

    /** 0 = Monday ... 6 = Sunday */
    fun dayOfWeekIndex(day: Day): Int = date(day).dayOfWeek.value - 1

    fun mondayOf(day: Day): Day = day - dayOfWeekIndex(day)

    /** Epoch millis of the given minute-of-day on the given day. */
    fun atMinute(day: Day, minuteOfDay: Int): Long =
        LocalDateTime.of(date(day), java.time.LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60))
            .atZone(zone()).toInstant().toEpochMilli()

    fun shortWeekday(index: Int, locale: Locale = Locale.getDefault()): String =
        DayOfWeek.of(index + 1).getDisplayName(TextStyle.SHORT, locale).trimEnd('.')

    fun fullWeekday(index: Int, locale: Locale = Locale.getDefault()): String =
        DayOfWeek.of(index + 1).getDisplayName(TextStyle.FULL, locale)
}

/**
 * A daily time window given as minutes of the day. Windows may wrap around midnight
 * (e.g. 22:00 - 07:00). A window with start == end covers the whole day.
 */
data class DailyWindow(val startMin: Int, val endMin: Int) {

    fun contains(minuteOfDay: Int): Boolean = when {
        startMin == endMin -> true
        startMin < endMin -> minuteOfDay in startMin until endMin
        else -> minuteOfDay >= startMin || minuteOfDay < endMin
    }

    /** Minutes from [minuteOfDay] until the next start or end boundary (always >= 1). */
    fun minutesUntilNextBoundary(minuteOfDay: Int): Int {
        if (startMin == endMin) return Time.DAY_MINUTES
        fun until(target: Int): Int {
            val d = (target - minuteOfDay + Time.DAY_MINUTES) % Time.DAY_MINUTES
            return if (d == 0) Time.DAY_MINUTES else d
        }
        return minOf(until(startMin), until(endMin))
    }

    /** Length of the window in minutes. */
    val lengthMin: Int
        get() = if (startMin == endMin) Time.DAY_MINUTES else (endMin - startMin + Time.DAY_MINUTES) % Time.DAY_MINUTES

    companion object {
        fun ofNullable(start: Int, end: Int): DailyWindow? = if (start < 0 || end < 0) null else DailyWindow(start, end)
    }
}
