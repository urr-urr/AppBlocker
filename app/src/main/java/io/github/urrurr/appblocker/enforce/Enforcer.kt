package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.urrurr.appblocker.Graph
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Decides whether the app in the foreground may be used and blocks it if not.
 *
 * Fed by [BlockerAccessibilityService] with foreground changes. Evaluation runs on a worker
 * thread (usage computation reads the system event log), blocking happens on the main thread.
 * While an app with a limit is open, a re-check is scheduled for the exact moment the limit
 * or an allowed window runs out.
 */
class Enforcer(private val context: Context, private val graph: Graph) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "enforcer").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var service: AccessibilityService? = null
    @Volatile var foreground: String? = null
        private set
    @Volatile private var generation = 0L
    private var lastDay: Long = Time.today()
    private val shownReminders = HashSet<String>()

    private val recheck = Runnable { evaluate(foreground ?: return@Runnable) }

    val isServiceRunning: Boolean get() = service != null

    fun attach(s: AccessibilityService) {
        service = s
    }

    fun detach(s: AccessibilityService) {
        if (service === s) service = null
        main.removeCallbacks(recheck)
        foreground = null
    }

    fun onForegroundChanged(pkg: String, force: Boolean = false) {
        if (pkg == foreground && !force) return
        foreground = pkg
        main.removeCallbacks(recheck)
        // Short delay so the system event log contains the launch we are reacting to.
        main.postDelayed(recheck, if (force) 0 else 350)
    }

    fun onScreenOff() {
        foreground = null
        main.removeCallbacks(recheck)
    }

    /** Re-evaluates the current foreground app, e.g. after a focus session or bedtime started. */
    fun reevaluate() {
        val pkg = foreground ?: return
        main.post { onForegroundChanged(pkg, force = true) }
    }

    private fun evaluate(pkg: String) {
        val gen = ++generation
        worker.execute {
            val now = System.currentTimeMillis()
            val outcome = runCatching { decide(pkg, now) }.getOrNull() ?: return@execute
            main.post { if (gen == generation && foreground == pkg) apply(pkg, outcome) }
        }
    }

    private data class Outcome(val verdict: Verdict, val recheckInMs: Long?)

    private fun decide(pkg: String, now: Long): Outcome {
        val today = Time.dayOf(now)
        if (today != lastDay) {
            lastDay = today
            synchronized(shownReminders) { shownReminders.clear() }
            graph.scope.launch { runCatching { graph.usage.syncHistory() } }
        }
        if (graph.apps.isProtected(pkg)) return Outcome(Verdict.ALLOW, null)

        val s = graph.settings.value
        if (graph.emergency.isActive(now)) {
            return Outcome(Verdict.ALLOW, graph.emergency.activeUntil() - now)
        }

        val inFocusList = pkg in s.focusApps
        if (inFocusList) {
            val session = graph.focus.runningSessionBlocking(now)
            if (session != null) return Outcome(Verdict(BlockReason.FOCUS), null)
        }
        val inBedtimeList = s.bedtime.enabled && pkg in s.bedtime.apps
        if (inBedtimeList && s.bedtime.isActive(now)) return Outcome(Verdict(BlockReason.BEDTIME), null)

        val (limits, groups) = graph.limits.snapshotBlocking()
        val limit = limits[pkg]
        val relevantGroups = groups.filter { it.enabled && pkg in it.packages }
        val bedtimeCheck = if (inBedtimeList) s.bedtime.nextStart(now)?.minus(now) else null

        if (limit?.restrictsUsage != true && relevantGroups.isEmpty()) return Outcome(Verdict.ALLOW, bedtimeCheck)

        val needsUsage = (limit?.dailyLimitMin ?: 0) > 0 || (limit?.launchLimit ?: 0) > 0 ||
            relevantGroups.any { it.dailyLimitMin > 0 }
        val usage = if (needsUsage) graph.usage.effectiveTodayBlocking(maxAgeMs = 500) else emptyMap()
        val launches = graph.usage.launchesTodayBlocking(pkg)
        val msIntoMinute = now % Time.MINUTE_MS
        val verdict = RestrictionEvaluator.evaluate(
            pkg, limit, relevantGroups, usage, launches, Time.minuteOfDay(now), msIntoMinute,
        )
        if (verdict.blocked) return Outcome(verdict, null)

        val candidates = mutableListOf<Long>()
        verdict.nextCheckMs?.let(candidates::add)
        bedtimeCheck?.let(candidates::add)
        verdict.remainingMs?.let { rem ->
            if (s.limitReminders) REMINDERS_MS.forEach { t -> if (rem > t) candidates += rem - t }
        }
        candidates += FALLBACK_RECHECK_MS
        return Outcome(verdict, candidates.min())
    }

    private fun apply(pkg: String, outcome: Outcome) {
        val v = outcome.verdict
        if (v.blocked) {
            block(pkg, v.reason!!, v.groupName)
            return
        }
        v.remainingMs?.let { maybeRemind(pkg, it) }
        outcome.recheckInMs?.let { main.postDelayed(recheck, it.coerceIn(1_000, 6 * Time.HOUR_MS)) }
    }

    private fun maybeRemind(pkg: String, remainingMs: Long) {
        if (!graph.settings.value.limitReminders) return
        val threshold = REMINDERS_MS.firstOrNull { remainingMs <= it + 3_000 && remainingMs > it - 30_000 } ?: return
        val key = "$pkg:$threshold"
        synchronized(shownReminders) { if (!shownReminders.add(key)) return }
        val label = graph.apps.label(pkg)
        Toast.makeText(context, "Noch ${Format.duration(remainingMs)} für $label", Toast.LENGTH_LONG).show()
    }

    fun block(pkg: String, reason: BlockReason, detail: String?) {
        val s = service
        s?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        val intent = BlockActivity.intent(context, pkg, reason, detail)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching { (s ?: context).startActivity(intent) }
    }

    companion object {
        private val REMINDERS_MS = listOf(5 * Time.MINUTE_MS, 1 * Time.MINUTE_MS)
        private const val FALLBACK_RECHECK_MS = 60_000L
    }
}
