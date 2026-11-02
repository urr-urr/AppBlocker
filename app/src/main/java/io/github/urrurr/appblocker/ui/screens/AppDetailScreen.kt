package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppIcon
import io.github.urrurr.appblocker.ui.components.BarChart
import io.github.urrurr.appblocker.ui.components.DurationDialog
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.NumberDialog
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.StatTile
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.WindowDialog
import io.github.urrurr.appblocker.ui.rememberGuard
import io.github.urrurr.appblocker.usage.EffectiveUsage
import io.github.urrurr.appblocker.usage.EffectiveUsage.AVERAGE_DAYS
import kotlinx.coroutines.launch

private enum class EditField { LIMIT, LAUNCHES, WINDOW }

@Composable
fun AppDetailScreen(nav: NavController, pkg: String) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    LiveUsageRefresher()
    val label = remember(pkg) { g.apps.label(pkg) }
    val today = Time.today()
    val history by remember(pkg, today) { g.usage.observeDays(today - AVERAGE_DAYS, today) }
        .collectAsStateWithLifecycle(emptyList())
    val days = history.takeLast(7)
    val avg = EffectiveUsage.averagePerDay(history.dropLast(1)) { it.app(pkg)?.effectiveMs ?: 0L }
    val limits by g.limits.appLimits.collectAsStateWithLifecycle()
    val groups by g.limits.groups.collectAsStateWithLifecycle()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val limit = limits[pkg]
    val current = limit ?: AppLimit(pkg)
    val isProtected = remember(pkg) { g.apps.isProtected(pkg) }
    var selected by remember { mutableLongStateOf(today) }
    var editing by remember { mutableStateOf<EditField?>(null) }
    var correcting by remember { mutableStateOf(false) }

    fun save(new: AppLimit) {
        guard.run(Guard.isLoosening(limit, new)) {
            scope.launch {
                g.limits.saveAppLimit(new)
                g.enforcer.reevaluate()
            }
        }
    }

    val appDays = days.map { it.app(pkg) }
    val selectedUsage = days.firstOrNull { it.day == selected }?.app(pkg)
    val excluded = pkg in settings.excludedApps

    ScreenScaffold(title = label, onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(pkg, size = 56.dp)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(label, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Avg. last $AVERAGE_DAYS days: " + (avg?.let { Format.duration(it) } ?: "no data yet"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    BarChart(
                        values = appDays.map { it?.effectiveMs ?: 0L },
                        labels = days.map { Time.shortWeekday(Time.dayOfWeekIndex(it.day)) },
                        selected = days.indexOfFirst { it.day == selected }.takeIf { it >= 0 },
                        onSelect = { selected = days[it].day },
                        valueLabel = { Format.durationShort(it) },
                        height = 120.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(Format.day(selected), style = MaterialTheme.typography.labelLarge)
                    Row {
                        StatTile(
                            "Screen time",
                            Format.duration(selectedUsage?.effectiveMs ?: 0) + if (selectedUsage?.corrected == true) " *" else "",
                            Modifier.weight(1f),
                        )
                        StatTile("Opened", "${selectedUsage?.launches ?: 0}×", Modifier.weight(1f))
                    }
                    if (selectedUsage?.corrected == true) {
                        Text(
                            "* corrected, measured: ${Format.duration(selectedUsage.rawMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { correcting = true }) {
                        Icon(Icons.Default.Edit, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Correct usage on ${Format.dayShort(selected)}")
                    }
                }
            }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Count in total",
                        subtitle = if (excluded) "Excluded, never counted in screen time" else "Counted in total screen time",
                        icon = Icons.Default.PieChart,
                        checked = !excluded,
                        onCheckedChange = { include ->
                            g.settings.update { it.copy(excludedApps = if (include) it.excludedApps - pkg else it.excludedApps + pkg) }
                        },
                    )
                }
            }

            if (isProtected) {
                item {
                    Text(
                        "This is a system-critical app (e.g. launcher, phone, settings) and can't be blocked.",
                        Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item { SectionHeader("Restrictions") }
                item {
                    SettingsCard {
                        SettingRow(
                            title = "Daily limit",
                            subtitle = if (current.dailyLimitMin > 0) Format.duration(current.dailyLimitMin * 60_000L) else "No limit",
                            icon = Icons.Default.HourglassBottom,
                            onClick = { editing = EditField.LIMIT },
                        )
                        SettingRow(
                            title = "Max. opens per day",
                            subtitle = if (current.launchLimit > 0) "${current.launchLimit}×" else "Unlimited",
                            icon = Icons.Default.Repeat,
                            onClick = { editing = EditField.LAUNCHES },
                        )
                        SettingRow(
                            title = "Allowed time",
                            subtitle = current.window?.let { "${Format.minuteOfDay(it.startMin)} – ${Format.minuteOfDay(it.endMin)}" } ?: "All day",
                            icon = Icons.Default.AccessTime,
                            onClick = { editing = EditField.WINDOW },
                        )
                        SwitchRow(
                            title = "Block during focus",
                            icon = Icons.Default.CenterFocusStrong,
                            checked = pkg in settings.focusApps,
                            onCheckedChange = { on ->
                                val running = g.focus.openSession.value?.isRunning(System.currentTimeMillis()) == true
                                guard.run(!on && running) {
                                    g.settings.update { it.copy(focusApps = if (on) it.focusApps + pkg else it.focusApps - pkg) }
                                    g.enforcer.reevaluate()
                                }
                            },
                        )
                        SwitchRow(
                            title = "Block during bedtime",
                            icon = Icons.Default.Bedtime,
                            checked = pkg in settings.bedtime.apps,
                            onCheckedChange = { on ->
                                val new = settings.bedtime.copy(apps = if (on) settings.bedtime.apps + pkg else settings.bedtime.apps - pkg)
                                guard.run(Guard.isLoosening(settings.bedtime, new)) {
                                    g.settings.update { it.copy(bedtime = new) }
                                }
                            },
                        )
                    }
                }
                val memberOf = groups.filter { pkg in it.packages }
                if (memberOf.isNotEmpty()) {
                    item { SectionHeader("Groups") }
                    item {
                        SettingsCard {
                            memberOf.forEach { group ->
                                SettingRow(
                                    title = group.name,
                                    subtitle = groupSummary(group),
                                    icon = Icons.Default.Folder,
                                    onClick = { nav.navigate(Routes.group(group.id)) },
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    when (editing) {
        EditField.LIMIT -> DurationDialog(
            title = "Daily limit",
            initialMs = current.dailyLimitMin * 60_000L,
            presetsMin = listOf(15, 30, 45, 60, 90, 120),
            noneLabel = "No limit",
            onDismiss = { editing = null },
            onConfirm = { ms -> editing = null; save(current.copy(dailyLimitMin = (ms / 60_000).toInt())) },
        )
        EditField.LAUNCHES -> NumberDialog(
            title = "Max. opens per day",
            initial = current.launchLimit,
            label = "Count",
            noneLabel = "Unlimited",
            onDismiss = { editing = null },
            onConfirm = { n -> editing = null; save(current.copy(launchLimit = n)) },
        )
        EditField.WINDOW -> WindowDialog(
            title = "Allowed time",
            message = "Outside this period $label is blocked. Spanning midnight is possible (e.g. 18:00 – 02:00).",
            initialStart = current.windowStartMin,
            initialEnd = current.windowEndMin,
            onDismiss = { editing = null },
            onConfirm = { w ->
                editing = null
                save(current.copy(windowStartMin = w?.first ?: -1, windowEndMin = w?.second ?: -1))
            },
        )
        null -> Unit
    }
    if (correcting) {
        CorrectionDialog(day = selected, pkg = pkg, current = selectedUsage, onDone = { correcting = false })
    }
}
