package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import io.github.urrurr.appblocker.data.BedtimeConfig
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.TimeOfDayDialog
import io.github.urrurr.appblocker.ui.rememberGuard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BedtimeScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val cfg = settings.bedtime
    val now = rememberNow(30_000)
    var editStart by remember { mutableStateOf(false) }
    var editEnd by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    val hasDnd = rememberOnResume { Permissions.dnd(context) }
    val hasAlarms = rememberOnResume { Permissions.exactAlarms(context) }

    fun save(new: BedtimeConfig) {
        guard.run(Guard.isLoosening(cfg, new)) {
            g.settings.update { it.copy(bedtime = new) }
            g.enforcer.reevaluate()
        }
    }

    ScreenScaffold(title = "Schlafenszeit", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                InfoCard {
                    Text(
                        if (cfg.isActive(now)) "Schlafenszeit ist gerade aktiv 🌙"
                        else if (cfg.enabled) "Nächster Beginn: ${cfg.nextStart(now)?.let { Format.dayShort(Time.dayOf(it)) + " " + Format.time(it) } ?: "–"}"
                        else "Sperrt ausgewählte Apps nachts und schaltet auf Wunsch „Nicht stören“ ein.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Schlafenszeit aktiv",
                        icon = Icons.Default.Bedtime,
                        checked = cfg.enabled,
                        onCheckedChange = { save(cfg.copy(enabled = it)) },
                    )
                    SettingRow(
                        title = "Beginn",
                        subtitle = Format.minuteOfDay(cfg.startMin) + " Uhr",
                        icon = Icons.Default.AlarmOn,
                        onClick = { editStart = true },
                    )
                    SettingRow(
                        title = "Ende",
                        subtitle = Format.minuteOfDay(cfg.endMin) + " Uhr" + if (cfg.endMin <= cfg.startMin) " (am Folgetag)" else "",
                        icon = Icons.Default.WbSunny,
                        onClick = { editEnd = true },
                    )
                }
            }
            item { SectionHeader("Tage (an denen die Schlafenszeit beginnt)") }
            item {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0..6).forEach { i ->
                        FilterChip(
                            selected = cfg.dayEnabled(i),
                            onClick = { save(cfg.copy(days = cfg.days xor (1 shl i))) },
                            label = { Text(Time.shortWeekday(i)) },
                        )
                    }
                }
            }
            item { SectionHeader("Während der Schlafenszeit") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Gesperrte Apps",
                        subtitle = if (cfg.apps.isEmpty()) "Keine ausgewählt" else "${cfg.apps.size} Apps",
                        icon = Icons.Default.Apps,
                        onClick = { pickApps = true },
                    )
                    SwitchRow(
                        title = "„Nicht stören“ einschalten",
                        subtitle = if (hasDnd) null else "Erfordert Zugriff auf „Nicht stören“",
                        icon = Icons.Default.DoNotDisturbOn,
                        checked = cfg.dnd && hasDnd,
                        onCheckedChange = { on ->
                            if (on && !hasDnd) Permissions.open(context, Permissions.dndIntent()) else save(cfg.copy(dnd = on))
                        },
                    )
                }
            }
            if (cfg.dnd && !hasAlarms) {
                item {
                    SettingRow(
                        title = "Exakte Alarme erlauben",
                        subtitle = "Damit „Nicht stören“ pünktlich startet und endet",
                        onClick = { Permissions.open(context, Permissions.exactAlarmIntent(context)) },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (editStart) {
        TimeOfDayDialog("Beginn", cfg.startMin, onDismiss = { editStart = false }) { editStart = false; save(cfg.copy(startMin = it)) }
    }
    if (editEnd) {
        TimeOfDayDialog("Ende", cfg.endMin, onDismiss = { editEnd = false }) { editEnd = false; save(cfg.copy(endMin = it)) }
    }
    if (pickApps) {
        AppPickerDialog(
            title = "Während Schlafenszeit sperren",
            initial = cfg.apps,
            onDismiss = { pickApps = false },
            onConfirm = { pickApps = false; save(cfg.copy(apps = it)) },
        )
    }
}
