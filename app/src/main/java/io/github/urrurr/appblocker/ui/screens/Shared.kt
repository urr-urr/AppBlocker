package io.github.urrurr.appblocker.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.graph
import kotlinx.coroutines.delay

/** Keeps today's usage fresh while the screen is visible. */
@Composable
fun LiveUsageRefresher(intervalMs: Long = 30_000) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                runCatching { context.graph.usage.refreshToday(maxAgeMs = 5_000) }
                delay(intervalMs)
            }
        }
    }
}

/** A clock that ticks every [periodMs] while the screen is visible. */
@Composable
fun rememberNow(periodMs: Long = 1_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(periodMs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(periodMs)
            }
        }
    }
    return now
}

/** Re-runs [check] every time the screen resumes (e.g. after granting a permission). */
@Composable
fun <T> rememberOnResume(check: () -> T): T {
    var value by remember { mutableStateOf(check()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { value = check() }
    }
    return value
}

fun limitSummary(limit: AppLimit?): String {
    if (limit == null) return "Keine Einschränkungen"
    val parts = buildList {
        if (limit.paused) add("Pausiert")
        if (limit.dailyLimitMin > 0) add("Limit ${Format.duration(limit.dailyLimitMin * 60_000L)}")
        if (limit.launchLimit > 0) add("max. ${limit.launchLimit}× öffnen")
        limit.window?.let { add("${Format.minuteOfDay(it.startMin)}–${Format.minuteOfDay(it.endMin)}") }
        if (limit.blockInternet) add("Internet gesperrt")
    }
    return parts.joinToString(" · ").ifEmpty { "Keine Einschränkungen" }
}

fun groupSummary(group: LimitGroup): String {
    val parts = buildList {
        add("${group.packages.size} Apps")
        if (group.dailyLimitMin > 0) add("Limit ${Format.duration(group.dailyLimitMin * 60_000L)}")
        group.window?.let { add("${Format.minuteOfDay(it.startMin)}–${Format.minuteOfDay(it.endMin)}") }
        if (!group.enabled) add("deaktiviert")
    }
    return parts.joinToString(" · ")
}
