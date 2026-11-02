package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Folder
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppIcon
import io.github.urrurr.appblocker.ui.components.BarChart
import io.github.urrurr.appblocker.ui.components.IconBadge
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.heroContainerColor
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.UsageBarRow
import io.github.urrurr.appblocker.ui.navigateTab
import io.github.urrurr.appblocker.usage.DayUsage
import io.github.urrurr.appblocker.usage.EffectiveUsage
import io.github.urrurr.appblocker.usage.EffectiveUsage.AVERAGE_DAYS

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    LiveUsageRefresher()
    val now = rememberNow(1_000)
    val today = Time.dayOf(now)
    val days by remember(today) { g.usage.observeDays(today - AVERAGE_DAYS, today) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val day = days.lastOrNull() ?: DayUsage.empty(today)
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val limits by g.limits.appLimits.collectAsStateWithLifecycle()
    val groups by g.limits.groups.collectAsStateWithLifecycle()
    val session by g.focus.openSession.collectAsStateWithLifecycle()
    val emergency by g.runtime.emergency.collectAsStateWithLifecycle()
    val hasUsage = rememberOnResume { Permissions.usageAccess(context) }
    val hasAccessibility = rememberOnResume { Permissions.accessibility(context) }

    val avg = EffectiveUsage.averagePerDay(days.dropLast(1)) { it.totalMs }
    val lastWeek = days.takeLast(7)

    ScreenScaffold(title = "Today") { padding ->
        LazyColumn(contentPadding = padding) {
            if (!hasUsage || !hasAccessibility) {
                item {
                    InfoCard(
                        container = MaterialTheme.colorScheme.errorContainer,
                        onClick = { nav.navigate(Routes.PERMISSIONS) },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Permissions missing", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (!hasUsage) "Without usage access, screen time can't be measured."
                                    else "Without the accessibility service, no apps can be blocked.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            item {
                InfoCard(
                    container = heroContainerColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { nav.navigateTab(Routes.STATS) },
                ) {
                    val onContainer = MaterialTheme.colorScheme.onSurface
                    Text("Screen time today", style = MaterialTheme.typography.labelLarge, color = onContainer.copy(alpha = 0.8f))
                    Text(
                        Format.duration(day.totalMs),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = onContainer,
                    )
                    Text(
                        "Avg. last $AVERAGE_DAYS days: " + (avg?.let { Format.duration(it) } ?: "no data yet"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainer.copy(alpha = 0.8f),
                    )
                    if (lastWeek.size == 7) {
                        Spacer(Modifier.height(16.dp))
                        BarChart(
                            values = lastWeek.map { it.totalMs },
                            labels = lastWeek.map { Time.shortWeekday(Time.dayOfWeekIndex(it.day)) },
                            selected = 6,
                            height = 72.dp,
                        )
                    }
                }
            }

            // Status chips
            val running = session?.takeIf { it.isRunning(now) }
            val bedtimeActive = settings.bedtime.isActive(now)
            val emergencyActive = emergency.until > now
            if (running != null || bedtimeActive || emergencyActive) {
                item {
                    FlowRow(
                        Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (running != null) {
                            val text = running.plannedEnd?.let { "Focus: ${Format.clock(it - now)} left" }
                                ?: "Focus: ${Format.clock(now - running.startedAt)}"
                            AssistChip(
                                onClick = { nav.navigateTab(Routes.FOCUS) },
                                label = { Text("${FocusType.of(running.type).emoji} $text") },
                                leadingIcon = { Icon(Icons.Default.CenterFocusStrong, null) },
                            )
                        }
                        if (bedtimeActive) {
                            AssistChip(
                                onClick = { nav.navigate(Routes.BEDTIME) },
                                label = { Text("Bedtime active") },
                                leadingIcon = { Icon(Icons.Default.Bedtime, null) },
                            )
                        }
                        if (emergencyActive) {
                            AssistChip(
                                onClick = {},
                                label = { Text("Emergency pause until ${Format.time(emergency.until)}") },
                                leadingIcon = { Icon(Icons.Default.Timer, null) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            )
                        }
                    }
                }
            }

            // Limits progress
            val limited = limits.values.filter { it.dailyLimitMin > 0 }.sortedBy { g.apps.label(it.packageName).lowercase() }
            val limitedGroups = groups.filter { it.enabled && it.dailyLimitMin > 0 }
            if (limited.isNotEmpty() || limitedGroups.isNotEmpty()) {
                item { SectionHeader("Limits today") }
                item {
                    SettingsCard {
                        limitedGroups.forEach { group ->
                            LimitRow(
                                pkg = null,
                                title = group.name,
                                used = group.packages.sumOf { day.app(it)?.effectiveMs ?: 0L },
                                limitMs = group.dailyLimitMin * 60_000L,
                                onClick = { nav.navigate(Routes.group(group.id)) },
                            )
                        }
                        limited.forEach { limit ->
                            LimitRow(
                                pkg = limit.packageName,
                                title = g.apps.label(limit.packageName),
                                used = day.app(limit.packageName)?.effectiveMs ?: 0L,
                                limitMs = limit.dailyLimitMin * 60_000L,
                                onClick = { nav.navigate(Routes.app(limit.packageName)) },
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader("Most used") {
                    TextButton(onClick = { nav.navigateTab(Routes.STATS) }) { Text("All") }
                }
            }
            val top = day.included.take(6)
            item {
                SettingsCard {
                    if (top.isEmpty()) {
                        Text(
                            if (hasUsage) "No usage recorded today yet." else "No access to usage data.",
                            Modifier.padding(20.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val max = top.firstOrNull()?.effectiveMs?.coerceAtLeast(1L) ?: 1L
                    top.forEach { app ->
                        UsageBarRow(
                            pkg = app.packageName,
                            title = g.apps.label(app.packageName),
                            value = Format.duration(app.effectiveMs),
                            fraction = app.effectiveMs.toFloat() / max,
                            note = if (app.corrected) "corrected" else null,
                            onClick = { nav.navigate(Routes.app(app.packageName)) },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun LimitRow(pkg: String?, title: String, used: Long, limitMs: Long, onClick: () -> Unit) {
    val over = used >= limitMs
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pkg != null) AppIcon(pkg) else IconBadge(Icons.Default.Folder)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                Text(
                    if (over) "Used up" else "${Format.duration(limitMs - used)} left",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (used.toFloat() / limitMs).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${Format.duration(used)} of ${Format.duration(limitMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
