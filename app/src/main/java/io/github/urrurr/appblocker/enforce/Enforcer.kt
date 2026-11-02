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
    private var banner: UsageBanner? = null
    @Volatile var foreground: String? = null
        private set
    @Volatile private var generation = 0L
    private var lastDay: Long = Time.today()
    private val shownReminders = HashSet<String>()

    private val recheck = Runnable { evaluate(foreground ?: return@Runnable) }

    val isServiceRunning: Boolean get() = service != null

    fun attach(s: AccessibilityService) {
        service = s
        banner = UsageBanner(s)
    }

    fun detach(s: AccessibilityService) {
        if (service === s) {
            service = null
            banner?.dismiss(animated = false)
            banner = null
        }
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

    /** [usedMs] is the app's own usage today, set for apps with a time limit (for the banner). */
    private data class Outcome(val verdict: Verdict, val recheckInMs: Long?, val usedMs: Long? = null)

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
        val hasTimeLimit = (limit?.dailyLimitMin ?: 0) > 0 || relevantGroups.any { it.dailyLimitMin > 0 }
        val used = if (hasTimeLimit) usage[pkg] ?: 0L else null
        val interval = s.usageBannerIntervalMin * Time.MINUTE_MS
        if (used != null && interval > 0) candidates += interval - (used % interval)
        candidates += FALLBACK_RECHECK_MS
        return Outcome(verdict, candidates.min(), used)
    }

    private fun apply(pkg: String, outcome: Outcome) {
        val v = outcome.verdict
        if (v.blocked) {
            block(pkg, v.reason!!, v.groupName)
            return
        }
        val warned = v.remainingMs?.let { maybeWarn(pkg, it) } ?: false
        if (!warned) outcome.usedMs?.let { maybeStepBanner(pkg, it, v.remainingMs) }
        outcome.recheckInMs?.let { main.postDelayed(recheck, it.coerceIn(1_000, 6 * Time.HOUR_MS)) }
    }

    private fun once(key: String): Boolean = synchronized(shownReminders) { shownReminders.add(key) }

    /** Banner shortly before a time limit runs out (5 and 1 minute). */
    private fun maybeWarn(pkg: String, remainingMs: Long): Boolean {
        if (!graph.settings.value.limitReminders) return false
        val threshold = REMINDERS_MS.firstOrNull { remainingMs <= it + 3_000 && remainingMs > it - 30_000 } ?: return false
        if (!once("$pkg:warn:$threshold")) return false
        val label = graph.apps.label(pkg)
        showBanner(pkg, "Noch ${Format.duration(roundUpToMinute(remainingMs))} für $label", "Danach ist für heute Schluss.")
        return true
    }

    /** Banner at every full interval (default 10 minutes) of today's usage, like Mindful. */
    private fun maybeStepBanner(pkg: String, usedMs: Long, remainingMs: Long?) {
        val interval = graph.settings.value.usageBannerIntervalMin * Time.MINUTE_MS
        if (interval <= 0) return
        val step = usedMs / interval
        if (step < 1 || usedMs % interval > STEP_TOLERANCE_MS) return
        if (!once("$pkg:step:$step")) return
        val label = graph.apps.label(pkg)
        val subtitle = remainingMs?.let { "Noch ${Format.duration(roundUpToMinute(it))} bis zum Limit" } ?: "Heute genutzt"
        showBanner(pkg, "$label · ${Format.duration(step * interval)} heute", subtitle)
    }

    private fun showBanner(pkg: String, title: String, subtitle: String) {
        val b = banner
        if (b != null) b.show(pkg, title, subtitle)
        else Toast.makeText(context, "$title\n$subtitle", Toast.LENGTH_LONG).show()
    }

    private fun roundUpToMinute(ms: Long) = (ms + Time.MINUTE_MS - 1) / Time.MINUTE_MS * Time.MINUTE_MS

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
        /** A step banner is shown if the step was crossed at most this long ago. */
        private const val STEP_TOLERANCE_MS = 45_000L
    }
}
