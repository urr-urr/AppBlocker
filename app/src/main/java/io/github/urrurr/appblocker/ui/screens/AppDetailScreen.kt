package io.github.urrurr.appblocker.ui.screens

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.WifiOff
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
import io.github.urrurr.appblocker.ui.components.StatTile
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.WindowDialog
import io.github.urrurr.appblocker.ui.rememberGuard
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
    val days by remember(pkg, today) { g.usage.observeDays(today - 6, today) }.collectAsStateWithLifecycle(emptyList())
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

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) save(current.copy(blockInternet = true))
        else guard.message("Ohne VPN-Erlaubnis kann das Internet nicht gesperrt werden.")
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
                            "Bildschirmzeit",
                            Format.duration(selectedUsage?.effectiveMs ?: 0) + if (selectedUsage?.corrected == true) " *" else "",
                            Modifier.weight(1f),
                        )
                        StatTile("Geöffnet", "${selectedUsage?.launches ?: 0}×", Modifier.weight(1f))
                        StatTile(
                            "Daten",
                            Format.bytes((selectedUsage?.wifiBytes ?: 0) + (selectedUsage?.mobileBytes ?: 0)),
                            Modifier.weight(1f),
                        )
                    }
                    if (selectedUsage?.corrected == true) {
                        Text(
                            "* korrigiert, gemessen: ${Format.duration(selectedUsage.rawMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { correcting = true }) {
                        Icon(Icons.Default.Edit, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nutzung am ${Format.dayShort(selected)} korrigieren")
                    }
                }
            }
            item {
                SwitchRow(
                    title = "In Gesamtzeit zählen",
                    subtitle = if (excluded) "Ausgeschlossen – zählt an keinem Tag zur Bildschirmzeit" else "Zählt zur Gesamtbildschirmzeit",
                    icon = Icons.Default.PieChart,
                    checked = !excluded,
                    onCheckedChange = { include ->
                        g.settings.update { it.copy(excludedApps = if (include) it.excludedApps - pkg else it.excludedApps + pkg) }
                    },
                )
            }

            if (isProtected) {
                item {
                    Text(
                        "Diese App ist systemrelevant (z. B. Launcher, Telefon, Einstellungen) und kann nicht gesperrt werden.",
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item { SectionHeader("Einschränkungen") }
                item {
                    SettingRow(
                        title = "Tageslimit",
                        subtitle = if (current.dailyLimitMin > 0) Format.duration(current.dailyLimitMin * 60_000L) else "Kein Limit",
                        icon = Icons.Default.HourglassBottom,
                        onClick = { editing = EditField.LIMIT },
                    )
                }
                item {
                    SettingRow(
                        title = "Maximal öffnen pro Tag",
                        subtitle = if (current.launchLimit > 0) "${current.launchLimit}×" else "Unbegrenzt",
                        icon = Icons.Default.Repeat,
                        onClick = { editing = EditField.LAUNCHES },
                    )
                }
                item {
                    SettingRow(
                        title = "Erlaubte Zeit",
                        subtitle = current.window?.let { "${Format.minuteOfDay(it.startMin)} – ${Format.minuteOfDay(it.endMin)} Uhr" } ?: "Ganztägig",
                        icon = Icons.Default.AccessTime,
                        onClick = { editing = EditField.WINDOW },
                    )
                }
                item {
                    SwitchRow(
                        title = "App pausieren",
                        subtitle = "Sofort komplett sperren",
                        icon = Icons.Default.PauseCircle,
                        checked = current.paused,
                        onCheckedChange = { save(current.copy(paused = it)) },
                    )
                }
                item {
                    SwitchRow(
                        title = "Internet sperren",
                        subtitle = "Über ein lokales VPN – es werden keine Daten weitergeleitet",
                        icon = Icons.Default.WifiOff,
                        checked = current.blockInternet,
                        onCheckedChange = { on ->
                            if (on) {
                                val prepare = VpnService.prepare(context)
                                if (prepare != null) vpnLauncher.launch(prepare) else save(current.copy(blockInternet = true))
                            } else save(current.copy(blockInternet = false))
                        },
                    )
                }
                item {
                    SwitchRow(
                        title = "Während Fokus sperren",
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
                }
                item {
                    SwitchRow(
                        title = "Während Schlafenszeit sperren",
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
                val memberOf = groups.filter { pkg in it.packages }
                if (memberOf.isNotEmpty()) {
                    item { SectionHeader("Gruppen") }
                    memberOf.forEach { group ->
                        item(key = "group" + group.id) {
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
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    when (editing) {
        EditField.LIMIT -> DurationDialog(
            title = "Tageslimit",
            initialMs = current.dailyLimitMin * 60_000L,
            presetsMin = listOf(15, 30, 45, 60, 90, 120),
            noneLabel = "Kein Limit",
            onDismiss = { editing = null },
            onConfirm = { ms -> editing = null; save(current.copy(dailyLimitMin = (ms / 60_000).toInt())) },
        )
        EditField.LAUNCHES -> NumberDialog(
            title = "Maximal öffnen pro Tag",
            initial = current.launchLimit,
            label = "Anzahl",
            noneLabel = "Unbegrenzt",
            onDismiss = { editing = null },
            onConfirm = { n -> editing = null; save(current.copy(launchLimit = n)) },
        )
        EditField.WINDOW -> WindowDialog(
            title = "Erlaubte Zeit",
            message = "Außerhalb dieses Zeitraums ist $label gesperrt. Über Mitternacht ist möglich (z. B. 18:00 – 02:00).",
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
