package io.github.urrurr.appblocker.usage

import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.AppDatabase
import io.github.urrurr.appblocker.data.DailyUsage
import io.github.urrurr.appblocker.data.RuntimeStore
import io.github.urrurr.appblocker.data.SettingsStore
import io.github.urrurr.appblocker.data.UsageCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single source of truth for screen time.
 *
 * - Past days are snapshotted into the database once they are over ("finalized"), so history
 *   survives the system's limited event retention and can be corrected.
 * - The current day is computed live from the system events.
 * - Corrections and the exclusion list are applied on read, for every day, everywhere.
 */
class UsageRepository(
    private val db: AppDatabase,
    private val reader: UsageReader,
    private val settings: SettingsStore,
    private val runtime: RuntimeStore,
) {
    private val dao = db.usage()
    private val syncMutex = Mutex()

    data class TodaySnapshot(val day: Day, val computedAt: Long, val rows: Map<String, DailyUsage>)

    private val _today = MutableStateFlow(TodaySnapshot(Time.today(), 0L, emptyMap()))
    /** Live raw usage of the current day. */
    val today: StateFlow<TodaySnapshot> = _today.asStateFlow()

    fun hasPermission() = reader.hasPermission()

    /** Recomputes today's usage if the cached value is older than [maxAgeMs]. Thread safe, blocking. */
    fun refreshTodayBlocking(maxAgeMs: Long = 0L, includeNetwork: Boolean = true): TodaySnapshot {
        val now = System.currentTimeMillis()
        val day = Time.dayOf(now)
        val cached = _today.value
        if (cached.day == day && now - cached.computedAt <= maxAgeMs && cached.computedAt > 0) return cached
        val rows = reader.dayRows(day, now, includeNetwork).associateBy { it.packageName }
        val merged = if (!includeNetwork && cached.day == day) {
            // Keep the last known network numbers when only screen time was refreshed
            rows.mapValues { (pkg, r) ->
                val old = cached.rows[pkg]
                if (old != null) r.copy(wifiBytes = old.wifiBytes, mobileBytes = old.mobileBytes) else r
            }
        } else rows
        return TodaySnapshot(day, now, merged).also { _today.value = it }
    }

    suspend fun refreshToday(maxAgeMs: Long = 0L): TodaySnapshot =
        withContext(Dispatchers.IO) { refreshTodayBlocking(maxAgeMs) }

    /**
     * Stores the usage of all days that ended since the last sync (back-fills up to
     * [BACKFILL_DAYS] days on first run) and a snapshot of today.
     */
    suspend fun syncHistory() = withContext(Dispatchers.IO) {
        if (!reader.hasPermission()) return@withContext
        syncMutex.withLock {
            val today = Time.today()
            val last = runtime.lastFinalizedDay
            val from = if (last == Long.MIN_VALUE) today - BACKFILL_DAYS else maxOf(last + 1, today - BACKFILL_DAYS)
            for (d in from until today) {
                val rows = reader.dayRows(d)
                val existing = dao.usage(d, d)
                // Never wipe stored history with an empty result (events already expired).
                if (rows.isNotEmpty() || existing.isEmpty()) dao.replaceDay(d, rows)
                runtime.lastFinalizedDay = d
            }
            val snapshot = refreshTodayBlocking()
            dao.replaceDay(today, snapshot.rows.values.toList())
        }
    }

    // ---------------------------------------------------------------- reading

    /** Usage per day for [from, to] with corrections and exclusions applied. */
    fun observeDays(from: Day, to: Day): Flow<List<DayUsage>> =
        combine(
            dao.observeUsage(from, to),
            dao.observeCorrections(from, to),
            settings.state.map { it.excludedApps }.distinctUntilChanged(),
            _today,
        ) { rows, corrections, excluded, today ->
            val rowsByDay = rows.groupBy { it.day }
            val corrByDay = corrections.groupBy { it.day }
            (from..to).map { day ->
                val raw = if (day == today.day && today.computedAt > 0) today.rows.values else rowsByDay[day].orEmpty()
                EffectiveUsage.buildDay(day, raw, corrByDay[day].orEmpty(), excluded)
            }
        }

    fun observeDay(day: Day): Flow<DayUsage> = observeDays(day, day).map { it.first() }

    /** Effective (corrected) usage of today for all apps, used by the enforcement engine. */
    fun effectiveTodayBlocking(maxAgeMs: Long): Map<String, Long> {
        val snap = refreshTodayBlocking(maxAgeMs, includeNetwork = false)
        val corrections = runBlocking { dao.corrections(snap.day, snap.day) }.associateBy { it.packageName }
        val pkgs = snap.rows.keys + corrections.keys
        return pkgs.associateWith { EffectiveUsage.apply(snap.rows[it]?.screenMs ?: 0L, corrections[it]) }
    }

    fun launchesTodayBlocking(pkg: String): Int = _today.value.rows[pkg]?.launches ?: 0

    // ---------------------------------------------------------------- corrections

    /**
     * Sets the screen time of [pkg] on [day] to [correctedMs]. Works for today and any stored
     * past day, also for apps that have no measured usage on that day.
     */
    suspend fun setCorrection(day: Day, pkg: String, correctedMs: Long) = withContext(Dispatchers.IO) {
        val today = Time.today()
        require(day <= today) { "Cannot correct future days" }
        // Make sure a past day holds its final measured value before the correction is anchored to it.
        if (day < today && day > runtime.lastFinalizedDay) syncHistory()
        val raw = if (day == today) refreshTodayBlocking().rows[pkg]?.screenMs ?: 0L
        else dao.usage(day, day).firstOrNull { it.packageName == pkg }?.screenMs ?: 0L
        dao.upsertCorrection(UsageCorrection(day, pkg, correctedMs.coerceAtLeast(0), raw))
    }

    suspend fun removeCorrection(day: Day, pkg: String) = withContext(Dispatchers.IO) {
        dao.deleteCorrection(day, pkg)
    }

    suspend fun earliestStoredDay(): Day? = withContext(Dispatchers.IO) { dao.firstDay() }

    companion object {
        const val BACKFILL_DAYS = 10L
    }
}
