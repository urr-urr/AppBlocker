package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.FocusSession
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.ConfirmDialog
import io.github.urrurr.appblocker.ui.components.DurationDialog
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.heroContainerColor
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.StatTile
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.rememberGuard
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    val now = rememberNow(1_000)
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val open by g.focus.openSession.collectAsStateWithLifecycle()
    val sessions by remember { g.focus.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val running = open?.takeIf { it.isRunning(now) }

    var type by rememberSaveable { mutableStateOf(FocusType.of(settings.focusLastType)) }
    var stopwatch by rememberSaveable { mutableStateOf(false) }
    var durationMin by rememberSaveable { mutableIntStateOf(settings.focusLastDurationMin) }
    var strict by rememberSaveable { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    var customDuration by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    val hasDnd = rememberOnResume { Permissions.dnd(context) }

    val today = Time.dayOf(now)
    val finished = sessions.filter { it.endedAt != null || !it.isRunning(now) }
    val todayMs = sessions.filter { Time.dayOf(it.startedAt) == today }.sumOf { it.durationMs(now) }
    val weekMs = sessions.filter { Time.dayOf(it.startedAt) >= Time.mondayOf(today) }.sumOf { it.durationMs(now) }
    val totalMs = sessions.sumOf { it.durationMs(now) }

    ScreenScaffold(title = "Fokus") { padding ->
        LazyColumn(contentPadding = padding) {
            if (running != null) {
                item { RunningSession(running, now, settings.focusApps.size, onStop = { confirmStop = true }) }
            } else {
                item { SectionHeader("Art der Sitzung") }
                item {
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text("${t.emoji} ${t.label}") })
                        }
                    }
                }
                item { SectionHeader("Dauer") }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        SegmentedButton(!stopwatch, { stopwatch = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Timer") }
                        SegmentedButton(stopwatch, { stopwatch = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Stoppuhr") }
                    }
                }
                if (!stopwatch) {
                    item {
                        FlowRow(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val presets = listOf(15, 25, 45, 60, 90)
                            presets.forEach { m ->
                                FilterChip(selected = durationMin == m, onClick = { durationMin = m }, label = { Text("$m Min.") })
                            }
                            FilterChip(
                                selected = durationMin !in presets,
                                onClick = { customDuration = true },
                                label = { Text(if (durationMin in presets) "Eigene…" else Format.duration(durationMin * 60_000L)) },
                            )
                        }
                    }
                    item {
                        SwitchRow(
                            title = "Strikt",
                            subtitle = "Sitzung kann nicht vorzeitig beendet werden",
                            icon = Icons.Default.Lock,
                            checked = strict,
                            onCheckedChange = { strict = it },
                        )
                    }
                }
                item {
                    SettingsCard {
                        SettingRow(
                            title = "Gesperrte Apps",
                            subtitle = if (settings.focusApps.isEmpty()) "Keine ausgewählt" else "${settings.focusApps.size} Apps während Fokus gesperrt",
                            icon = Icons.Default.Apps,
                            onClick = { pickApps = true },
                        )
                        SwitchRow(
                            title = "„Nicht stören“ einschalten",
                            subtitle = if (hasDnd) null else "Erfordert Zugriff auf „Nicht stören“",
                            icon = Icons.Default.DoNotDisturbOn,
                            checked = settings.focusDnd && hasDnd,
                            onCheckedChange = { on ->
                                if (on && !hasDnd) Permissions.open(context, Permissions.dndIntent())
                                else g.settings.update { it.copy(focusDnd = on) }
                            },
                        )
                    }
                }
                item {
                    Button(
                        onClick = {
                            scope.launch {
                                g.focus.start(type, if (stopwatch) 0 else durationMin, strict && !stopwatch)
                                g.enforcer.reevaluate()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
                    ) { Text("Fokus starten", style = MaterialTheme.typography.titleMedium) }
                }
            }

            item { SectionHeader("Fokuszeit") }
            item {
                InfoCard {
                    Row {
                        StatTile("Heute", Format.duration(todayMs), Modifier.weight(1f))
                        StatTile("Diese Woche", Format.duration(weekMs), Modifier.weight(1f))
                        StatTile("Gesamt", Format.duration(totalMs), Modifier.weight(1f))
                    }
                }
            }
            if (finished.isNotEmpty()) {
                item { SectionHeader("Verlauf") }
                item { SettingsCard { finished.take(30).forEach { s -> SessionRow(s, now) } } }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (pickApps) {
        AppPickerDialog(
            title = "Während Fokus sperren",
            initial = settings.focusApps,
            onDismiss = { pickApps = false },
            onConfirm = { set -> pickApps = false; g.settings.update { it.copy(focusApps = set) } },
        )
    }
    if (customDuration) {
        DurationDialog(
            title = "Dauer",
            initialMs = durationMin * 60_000L,
            maxHours = 12,
            onDismiss = { customDuration = false },
            onConfirm = { ms -> customDuration = false; if (ms >= 60_000) durationMin = (ms / 60_000).toInt() },
        )
    }
    if (confirmStop && running != null) {
        ConfirmDialog(
            title = "Fokus beenden?",
            text = "Die Sitzung wird beendet und die Apps werden wieder freigegeben.",
            confirmLabel = "Beenden",
            onDismiss = { confirmStop = false },
            onConfirm = {
                confirmStop = false
                guard.run(running.isCountdown && !running.strict) {
                    scope.launch {
                        if (!g.focus.stop()) guard.message("Strikte Sitzung – sie endet um ${Format.time(running.plannedEnd ?: 0)}.")
                        g.enforcer.reevaluate()
                    }
                }
            },
        )
    }
}

@Composable
private fun RunningSession(session: FocusSession, now: Long, appCount: Int, onStop: () -> Unit) {
    val type = FocusType.of(session.type)
    val end = session.plannedEnd
    InfoCard(container = heroContainerColor(), contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${type.emoji} ${type.label}", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { if (end != null) ((now - session.startedAt).toFloat() / session.plannedMs).coerceIn(0f, 1f) else 1f },
                    modifier = Modifier.size(200.dp),
                    strokeWidth = 10.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (end != null) Format.clock(end - now) else Format.clock(now - session.startedAt),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Light,
                    )
                    Text(if (end != null) "verbleibend" else "vergangen", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("$appCount Apps gesperrt", style = MaterialTheme.typography.bodyMedium)
            if (end != null) Text("Ende um ${Format.time(end)}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(16.dp))
            if (session.strict) {
                Text("Strikte Sitzung – kein vorzeitiges Beenden", style = MaterialTheme.typography.labelLarge)
            } else {
                OutlinedButton(onClick = onStop) { Text(if (end != null) "Vorzeitig beenden" else "Beenden") }
            }
        }
    }
}

@Composable
private fun SessionRow(s: FocusSession, now: Long) {
    val type = FocusType.of(s.type)
    val status = when {
        !s.isCountdown -> "Stoppuhr"
        s.completed -> "Geschafft"
        else -> "Abgebrochen"
    }
    SettingRow(
        title = "${type.emoji} ${type.label} · ${Format.duration(s.durationMs(now))}",
        subtitle = "${Format.dayShort(Time.dayOf(s.startedAt))} ${Format.time(s.startedAt)} · $status",
    )
}
