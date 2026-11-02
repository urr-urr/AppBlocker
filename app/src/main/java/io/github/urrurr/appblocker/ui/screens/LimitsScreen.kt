package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.AppRow
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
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
            item {
                InfoCard {
                    val active = emergency.until > now
                    val left = g.emergency.remainingToday(now)
                    Text("Notfallpause", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (active) "Alle Sperren sind noch ${Format.clock(emergency.until - now)} aufgehoben."
                        else "Hebt alle Sperren für ${settings.emergencyPauseMinutes} Min. auf. Heute noch $left von ${settings.emergencyPausesPerDay}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (active) {
                        OutlinedButton(onClick = { g.emergency.end(); g.enforcer.reevaluate() }) { Text("Pause vorzeitig beenden") }
                    } else {
                        Button(enabled = left > 0, onClick = {
                            if (g.emergency.start() == null) guard.message("Keine Notfallpausen mehr für heute.")
                        }) {
                            Icon(Icons.Default.Timer, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Notfallpause starten")
                        }
                    }
                }
            }

            item {
                SectionHeader("Gruppen") {
                    androidx.compose.material3.TextButton(onClick = { nav.navigate(Routes.group(0)) }) {
                        Icon(Icons.Default.CreateNewFolder, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Neu")
                    }
                }
            }
            if (groups.isEmpty()) {
                item {
                    Text(
                        "Gruppen teilen sich ein gemeinsames Zeitbudget, z. B. „Social Media“: 45 Min. für Instagram, TikTok und Reddit zusammen.",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(groups, key = { "g" + it.id }) { group ->
                val used = group.packages.sumOf { day.app(it)?.effectiveMs ?: 0L }
                SettingRow(
                    title = group.name,
                    subtitle = groupSummary(group) + if (group.dailyLimitMin > 0) " · heute ${Format.duration(used)}" else "",
                    icon = Icons.Default.Folder,
                    onClick = { nav.navigate(Routes.group(group.id)) },
                )
                if (group.enabled && group.dailyLimitMin > 0) {
                    LinearProgressIndicator(
                        progress = { (used.toFloat() / (group.dailyLimitMin * 60_000L)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp),
                    )
                }
            }

            item { SectionHeader("Apps") }
            val sorted = limits.values.sortedBy { g.apps.label(it.packageName).lowercase() }
            if (sorted.isEmpty()) {
                item {
                    Text(
                        "Noch keine App eingeschränkt. Tippe auf „App“, um ein Tageslimit, ein Zeitfenster, eine Startbegrenzung oder eine Internetsperre festzulegen.",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(sorted, key = { "a" + it.packageName }) { limit ->
                val used = day.app(limit.packageName)?.effectiveMs ?: 0L
                AppRow(
                    pkg = limit.packageName,
                    title = g.apps.label(limit.packageName),
                    subtitle = limitSummary(limit) + " · heute ${Format.duration(used)}",
                    onClick = { nav.navigate(Routes.app(limit.packageName)) },
                )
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
