package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppRow
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.StatTile
import io.github.urrurr.appblocker.ui.navigateTab
import io.github.urrurr.appblocker.usage.DayUsage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    LiveUsageRefresher()
    val now = rememberNow(1_000)
    val today = Time.dayOf(now)
    val weekFrom = today - 6
    val days by remember(today) { g.usage.observeDays(weekFrom, today) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val day = days.lastOrNull() ?: DayUsage.empty(today)
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val limits by g.limits.appLimits.collectAsStateWithLifecycle()
    val groups by g.limits.groups.collectAsStateWithLifecycle()
    val session by g.focus.openSession.collectAsStateWithLifecycle()
    val emergency by g.runtime.emergency.collectAsStateWithLifecycle()
    val hasUsage = rememberOnResume { Permissions.usageAccess(context) }
    val hasAccessibility = rememberOnResume { Permissions.accessibility(context) }

    val previous = days.dropLast(1).filter { it.totalMs > 0 }
    val avg = if (previous.isEmpty()) null else previous.sumOf { it.totalMs } / previous.size

    ScreenScaffold(title = "Heute") { padding ->
        LazyColumn(contentPadding = padding) {
            if (!hasUsage || !hasAccessibility) {
                item {
                    InfoCard(
                        container = MaterialTheme.colorScheme.errorContainer,
                        onClick = { nav.navigate(Routes.PERMISSIONS) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.padding(6.dp))
                            Column {
                                Text("Berechtigungen fehlen", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (!hasUsage) "Ohne Nutzungsdatenzugriff kann keine Bildschirmzeit gemessen werden."
                                    else "Ohne Bedienungshilfe können keine Apps gesperrt werden.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            item {
                InfoCard(onClick = { nav.navigateTab(Routes.STATS) }) {
                    Text("Bildschirmzeit heute", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Format.duration(day.totalMs), style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        StatTile("Geöffnet", "${day.totalLaunches}×", Modifier.weight(1f))
                        StatTile("Ø letzte 6 Tage", avg?.let { Format.duration(it) } ?: "–", Modifier.weight(1f))
                        StatTile("Daten", Format.bytes(day.totalWifi + day.totalMobile), Modifier.weight(1f))
                    }
                    if (day.excluded.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Ohne ${day.excluded.size} ausgeschlossene App(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Status chips
            item {
                val running = session?.takeIf { it.isRunning(now) }
                val bedtimeActive = settings.bedtime.isActive(now)
                val emergencyActive = emergency.until > now
                if (running != null || bedtimeActive || emergencyActive || settings.invincibleMode) {
                    FlowRow(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (running != null) {
                            val text = running.plannedEnd?.let { "Fokus: noch ${Format.clock(it - now)}" }
                                ?: "Fokus: ${Format.clock(now - running.startedAt)}"
                            AssistChip(
                                onClick = { nav.navigateTab(Routes.FOCUS) },
                                label = { Text("${FocusType.of(running.type).emoji} $text") },
                                leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null, Modifier.padding(0.dp)) },
                            )
                        }
                        if (bedtimeActive) {
                            AssistChip(
                                onClick = { nav.navigate(Routes.BEDTIME) },
                                label = { Text("Schlafenszeit aktiv") },
                                leadingIcon = { Icon(Icons.Default.Bedtime, null) },
                            )
                        }
                        if (emergencyActive) {
                            AssistChip(
                                onClick = {},
                                label = { Text("Notfallpause bis ${Format.time(emergency.until)}") },
                                leadingIcon = { Icon(Icons.Default.Timer, null) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            )
                        }
                        if (settings.invincibleMode) {
                            AssistChip(
                                onClick = { nav.navigate(Routes.PROTECTION) },
                                label = { Text("Unbesiegbar") },
                                leadingIcon = { Icon(Icons.Default.Shield, null) },
                            )
                        }
                    }
                }
            }

            // Limits progress
            val limited = limits.values.filter { it.dailyLimitMin > 0 }
            val limitedGroups = groups.filter { it.enabled && it.dailyLimitMin > 0 }
            if (limited.isNotEmpty() || limitedGroups.isNotEmpty()) {
                item { SectionHeader("Limits heute") }
                items(limitedGroups, key = { "g" + it.id }) { group ->
                    val used = group.packages.sumOf { day.app(it)?.effectiveMs ?: 0L }
                    LimitProgress(
                        title = group.name,
                        used = used,
                        limitMs = group.dailyLimitMin * 60_000L,
                        onClick = { nav.navigate(Routes.group(group.id)) },
                    )
                }
                items(limited.sortedBy { g.apps.label(it.packageName) }, key = { "a" + it.packageName }) { limit ->
                    val used = day.app(limit.packageName)?.effectiveMs ?: 0L
                    LimitProgress(
                        title = g.apps.label(limit.packageName),
                        used = used,
                        limitMs = limit.dailyLimitMin * 60_000L,
                        onClick = { nav.navigate(Routes.app(limit.packageName)) },
                    )
                }
            }

            item {
                SectionHeader("Meistgenutzt") {
                    TextButton(onClick = { nav.navigateTab(Routes.STATS) }) { Text("Alle") }
                }
            }
            val top = day.included.take(6)
            if (top.isEmpty()) {
                item {
                    Text(
                        if (hasUsage) "Heute noch keine Nutzung erfasst." else "Kein Zugriff auf Nutzungsdaten.",
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(top, key = { it.packageName }) { app ->
                AppRow(
                    pkg = app.packageName,
                    title = g.apps.label(app.packageName),
                    subtitle = buildString {
                        append(Format.duration(app.effectiveMs))
                        if (app.corrected) append(" (korrigiert)")
                        append(" · ${app.launches}× geöffnet")
                    },
                    onClick = { nav.navigate(Routes.app(app.packageName)) },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun LimitProgress(title: String, used: Long, limitMs: Long, onClick: () -> Unit) {
    val fraction = (used.toFloat() / limitMs).coerceIn(0f, 1f)
    val over = used >= limitMs
    InfoCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                if (over) "Aufgebraucht" else "noch ${Format.duration(limitMs - used)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${Format.duration(used)} von ${Format.duration(limitMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
