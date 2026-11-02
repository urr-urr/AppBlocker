package io.github.urrurr.appblocker.data

import android.content.Context
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.system.AlarmScheduler
import io.github.urrurr.appblocker.system.DndController
import io.github.urrurr.appblocker.system.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class FocusRepository(
    private val context: Context,
    db: AppDatabase,
    private val settings: SettingsStore,
    private val dnd: DndController,
    private val alarms: AlarmScheduler,
    scope: CoroutineScope,
) {
    private val dao = db.focus()

    /** The session that has not been closed yet (may already be past its planned end). */
    val openSession: StateFlow<FocusSession?> = dao.observeOpenSession()
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun observeSince(from: Long): Flow<List<FocusSession>> = dao.observeSessionsSince(from)
    fun observeAll(): Flow<List<FocusSession>> = dao.observeAll()

    /** Running session for the enforcement thread (fresh from the database). */
    fun runningSessionBlocking(now: Long = System.currentTimeMillis()): FocusSession? =
        runBlocking { dao.openSession() }?.takeIf { it.isRunning(now) }

    suspend fun start(type: FocusType, durationMin: Int, strict: Boolean): FocusSession = withContext(Dispatchers.IO) {
        dao.openSession()?.let { finish(it, completed = false) }
        val session = FocusSession(
            type = type.name,
            startedAt = System.currentTimeMillis(),
            plannedMs = durationMin * 60_000L,
            strict = strict && durationMin > 0,
        )
        val id = dao.insert(session)
        val saved = session.copy(id = id)
        settings.update { it.copy(focusLastType = type.name, focusLastDurationMin = if (durationMin > 0) durationMin else it.focusLastDurationMin) }
        if (settings.value.focusDnd) dnd.request(DndController.Reason.FOCUS)
        alarms.scheduleFocusEnd(saved.plannedEnd)
        Notifications.showFocus(context, saved)
        saved
    }

    /**
     * True if [session] may be ended now: strict sessions never before their end, countdown
     * sessions in invincible mode only inside the unlock window.
     */
    fun canStopEarly(session: FocusSession, now: Long = System.currentTimeMillis()): Boolean {
        if (!session.isRunning(now)) return true
        if (session.strict) return false
        return !session.isCountdown || Guard.canLoosen(settings.value, now)
    }

    /** Stops the running session. Returns false if it may not be ended early (see [canStopEarly]). */
    suspend fun stop(): Boolean = withContext(Dispatchers.IO) {
        val open = dao.openSession() ?: return@withContext true
        val now = System.currentTimeMillis()
        if (!canStopEarly(open, now)) return@withContext false
        finish(open, completed = !open.isRunning(now) || !open.isCountdown)
        true
    }

    /** Closes a countdown session whose planned end has passed. Safe to call any time. */
    suspend fun finalizeIfExpired() = withContext(Dispatchers.IO) {
        val open = dao.openSession() ?: return@withContext
        if (open.isCountdown && !open.isRunning(System.currentTimeMillis())) {
            finish(open, completed = true)
            Notifications.showFocusCompleted(context, open)
        } else if (open.isRunning(System.currentTimeMillis())) {
            // Re-arm alarm and notification, e.g. after a reboot
            alarms.scheduleFocusEnd(open.plannedEnd)
            Notifications.showFocus(context, open)
        }
    }

    private suspend fun finish(session: FocusSession, completed: Boolean) {
        val now = System.currentTimeMillis()
        val end = session.plannedEnd?.let { minOf(it, now) } ?: now
        dao.update(session.copy(endedAt = end, completed = completed))
        alarms.scheduleFocusEnd(null)
        dnd.release(DndController.Reason.FOCUS)
        Notifications.cancelFocus(context)
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }
}
