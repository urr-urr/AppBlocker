package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppIcon
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.IconBadge
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.rememberGuard
import io.github.urrurr.appblocker.usage.DayUsage

@Composable
fun LimitsScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    LiveUsageRefresher()
    val now = rememberNow(1_000)
    val today = Time.dayOf(now)
    val limits by g.limits.appLimits.collectAsStateWithLifecycle()
    val groups by g.limits.groups.collectAsStateWithLifecycle()
    val emergency by g.runtime.emergency.collectAsStateWithLifecycle()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val day by remember(today) { g.usage.observeDay(today) }.collectAsStateWithLifecycle(DayUsage.empty(today))
    var picking by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Limits",
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picking = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("App") },
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionHeader("Apps") }
            val sorted = limits.values.sortedBy { g.apps.label(it.packageName).lowercase() }
            item {
                SettingsCard {
                    if (sorted.isEmpty()) {
                        Text(
                            "Noch keine App eingeschränkt. Tippe auf „App“, um ein Tageslimit, ein Zeitfenster oder eine Startbegrenzung festzulegen.",
                            Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    sorted.forEach { limit ->
                        val used = day.app(limit.packageName)?.effectiveMs ?: 0L
                        RestrictionRow(
                            leading = { AppIcon(limit.packageName) },
                            title = g.apps.label(limit.packageName),
                            summary = limitSummary(limit),
                            used = used,
                            limitMs = limit.dailyLimitMin * 60_000L,
                            onClick = { nav.navigate(Routes.app(limit.packageName)) },
                        )
                    }
                }
            }

            item {
                SectionHeader("Gruppen") {
                    TextButton(onClick = { nav.navigate(Routes.group(0)) }) {
                        Icon(Icons.Default.CreateNewFolder, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Neu")
                    }
                }
            }
            item {
                SettingsCard {
                    if (groups.isEmpty()) {
                        Text(
                            "Gruppen teilen sich ein gemeinsames Zeitbudget, z. B. „Social Media“: 45 Min. für Instagram, TikTok und Reddit zusammen.",
                            Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    groups.forEach { group ->
                        RestrictionRow(
                            leading = { IconBadge(Icons.Default.Folder) },
                            title = group.name,
                            summary = groupSummary(group),
                            used = group.packages.sumOf { day.app(it)?.effectiveMs ?: 0L },
                            limitMs = if (group.enabled) group.dailyLimitMin * 60_000L else 0L,
                            onClick = { nav.navigate(Routes.group(group.id)) },
                        )
                    }
                }
            }

            item { SectionHeader("Notfallpause") }
            item {
                InfoCard {
                    val active = emergency.until > now
                    val left = g.emergency.remainingToday(now)
                    Text(
                        if (active) "Alle Sperren sind noch ${Format.clock(emergency.until - now)} aufgehoben."
                        else "Hebt alle Sperren für ${settings.emergencyPauseMinutes} Min. auf. Heute noch $left von ${settings.emergencyPausesPerDay}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (active) {
                        OutlinedButton(onClick = { g.emergency.end(); g.enforcer.reevaluate() }) { Text("Pause vorzeitig beenden") }
                    } else {
                        FilledTonalButton(enabled = left > 0, onClick = {
                            if (g.emergency.start() == null) guard.message("Keine Notfallpausen mehr für heute.")
                        }) {
                            Icon(Icons.Default.Timer, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Notfallpause starten")
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }

    if (picking) {
        AppPickerDialog(
            title = "App einschränken",
            multi = false,
            onDismiss = { picking = false },
            onConfirm = { set -> picking = false; set.firstOrNull()?.let { nav.navigate(Routes.app(it)) } },
        )
    }
}

/** Row with a summary and, if there is a time limit, today's progress towards it. */
@Composable
private fun RestrictionRow(
    leading: @Composable () -> Unit,
    title: String,
    summary: String,
    used: Long,
    limitMs: Long,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (limitMs > 0) {
                val over = used >= limitMs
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
                    if (over) "Heute aufgebraucht" else "Heute ${Format.duration(used)} · noch ${Format.duration(limitMs - used)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
