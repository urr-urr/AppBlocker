package io.github.urrurr.appblocker.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ViewAgenda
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
import io.github.urrurr.appblocker.data.AppSettings
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.components.ConfirmDialog
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.NumberDialog
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.TimeOfDayDialog
import io.github.urrurr.appblocker.ui.rememberGuard

private enum class ProtectionEdit { WINDOW_START, WINDOW_LENGTH, PAUSES, PAUSE_MINUTES }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProtectionScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    var confirmInvincible by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ProtectionEdit?>(null) }
    var adminCheck by remember { mutableStateOf(0) }
    val adminActiveOnResume = rememberOnResume { Permissions.deviceAdmin(context) }
    val adminActive = remember(adminActiveOnResume, adminCheck) { Permissions.deviceAdmin(context) }

    // The "activate device admin" screen refuses to open as a new task, so it has to be
    // started for a result from this activity.
    val adminLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        adminCheck++
        if (result.resultCode == Activity.RESULT_OK && Permissions.deviceAdmin(context)) {
            g.settings.update { it.copy(uninstallProtection = true) }
        } else {
            guard.message("Geräteadministrator wurde nicht aktiviert.")
        }
    }
    val now = rememberNow(10_000)

    fun save(transform: (AppSettings) -> AppSettings) {
        val new = transform(settings)
        val running = g.focus.openSession.value?.isRunning(System.currentTimeMillis()) == true
        guard.run(Guard.isLoosening(settings, new, running)) { g.settings.update(transform) }
    }

    ScreenScaffold(title = "Unbesiegbar-Modus & Schutz", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                InfoCard {
                    Text(
                        "Im Unbesiegbar-Modus kannst du Einschränkungen jederzeit verschärfen, aber nur in einem kurzen " +
                            "täglichen Zeitfenster lockern (Limits erhöhen/entfernen, Apps entsperren, Schlafenszeit verkürzen, " +
                            "heutige Nutzung nach unten korrigieren …).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.invincibleMode) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (Guard.canLoosen(settings, now)) "Das Zeitfenster ist gerade offen."
                            else Guard.lockedMessage(settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item { SectionHeader("Unbesiegbar-Modus") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Unbesiegbar-Modus",
                        icon = Icons.Default.Shield,
                        checked = settings.invincibleMode,
                        onCheckedChange = { on -> if (on) confirmInvincible = true else save { it.copy(invincibleMode = false) } },
                    )
                    SettingRow(
                        title = "Zeitfenster zum Lockern",
                        subtitle = "${Format.minuteOfDay(settings.unlockWindow.startMin)} – ${Format.minuteOfDay(settings.unlockWindow.endMin)} Uhr",
                        icon = Icons.Default.AccessTime,
                        onClick = { edit = ProtectionEdit.WINDOW_START },
                    )
                    SettingRow(
                        title = "Länge des Zeitfensters",
                        subtitle = "${settings.unlockWindowLengthMin} Min.",
                        icon = Icons.Default.Timer,
                        onClick = { edit = ProtectionEdit.WINDOW_LENGTH },
                    )
                }
            }
            item { SectionHeader("Schutz") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Manipulationsschutz",
                        subtitle = "Schließt im gesperrten Unbesiegbar-Modus und während strikter Fokus-Sitzungen die " +
                            "App-Info von AppBlocker („Beenden erzwingen“, „Speicher löschen“) sowie seine Seiten für " +
                            "Bedienungshilfe und Nutzungsdatenzugriff. Sonst ließe sich AppBlocker damit abschalten.",
                        icon = Icons.Default.AdminPanelSettings,
                        checked = settings.tamperProtection,
                        onCheckedChange = { on -> save { it.copy(tamperProtection = on) } },
                    )
                    SwitchRow(
                        title = "Deinstallationsschutz",
                        subtitle = if (adminActive) "Geräteadministrator aktiv: Deinstallieren und „Beenden erzwingen“ sind gesperrt. " +
                            "Im Unbesiegbar-Modus wird die Deaktivierungsseite blockiert."
                        else "Aktiviert AppBlocker als Geräteadministrator. Android sperrt dann auch „Beenden erzwingen“.",
                        icon = Icons.Default.DeleteForever,
                        checked = settings.uninstallProtection && adminActive,
                        onCheckedChange = { on ->
                            if (on) {
                                if (adminActive) g.settings.update { it.copy(uninstallProtection = true) }
                                else adminLauncher.launch(Permissions.deviceAdminIntent(context))
                            } else {
                                guard.run(loosening = true) {
                                    g.settings.update { it.copy(uninstallProtection = false) }
                                    Permissions.removeDeviceAdmin(context)
                                    adminCheck++
                                }
                            }
                        },
                    )
                    SwitchRow(
                        title = "App-Sperre",
                        subtitle = "AppBlocker nur mit Fingerabdruck/PIN öffnen",
                        icon = Icons.Default.Fingerprint,
                        checked = settings.appLock,
                        onCheckedChange = { on -> save { it.copy(appLock = on) } },
                    )
                }
            }
            item { SectionHeader("Notfallpause") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Pausen pro Tag",
                        subtitle = "${settings.emergencyPausesPerDay}",
                        icon = Icons.Default.Numbers,
                        onClick = { edit = ProtectionEdit.PAUSES },
                    )
                    SettingRow(
                        title = "Dauer einer Pause",
                        subtitle = "${settings.emergencyPauseMinutes} Min.",
                        icon = Icons.Default.Timer,
                        onClick = { edit = ProtectionEdit.PAUSE_MINUTES },
                    )
                }
            }
            item { SectionHeader("Erinnerungen") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Nutzungs-Banner",
                        subtitle = if (settings.usageBannerIntervalMin > 0)
                            "Kurzer Banner oben alle ${settings.usageBannerIntervalMin} Min. Nutzung einer App mit Zeitlimit"
                        else "Aus",
                        icon = Icons.Default.ViewAgenda,
                    )
                    FlowRow(
                        Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0, 5, 10, 15, 30).forEach { m ->
                            FilterChip(
                                selected = settings.usageBannerIntervalMin == m,
                                onClick = { g.settings.update { it.copy(usageBannerIntervalMin = m) } },
                                label = { Text(if (m == 0) "Aus" else "$m Min.") },
                            )
                        }
                    }
                    SwitchRow(
                        title = "Vor Ablauf eines Limits warnen",
                        subtitle = "Banner 5 und 1 Minute vor dem Sperren",
                        icon = Icons.Default.NotificationsActive,
                        checked = settings.limitReminders,
                        onCheckedChange = { on -> g.settings.update { it.copy(limitReminders = on) } },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmInvincible) {
        ConfirmDialog(
            title = "Unbesiegbar-Modus einschalten?",
            text = "Ausschalten und Lockern ist danach nur noch täglich zwischen " +
                "${Format.minuteOfDay(settings.unlockWindow.startMin)} und ${Format.minuteOfDay(settings.unlockWindow.endMin)} Uhr möglich.",
            confirmLabel = "Einschalten",
            onDismiss = { confirmInvincible = false },
            onConfirm = { confirmInvincible = false; g.settings.update { it.copy(invincibleMode = true) } },
        )
    }
    when (edit) {
        ProtectionEdit.WINDOW_START -> TimeOfDayDialog("Zeitfenster beginnt um", settings.unlockWindowStartMin, onDismiss = { edit = null }) { m ->
            edit = null
            save { it.copy(unlockWindowStartMin = m) }
        }
        ProtectionEdit.WINDOW_LENGTH -> NumberDialog(
            title = "Länge in Minuten", initial = settings.unlockWindowLengthMin, label = "Minuten (1–60)",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(unlockWindowLengthMin = n.coerceIn(1, 60)) } },
        )
        ProtectionEdit.PAUSES -> NumberDialog(
            title = "Notfallpausen pro Tag", initial = settings.emergencyPausesPerDay, label = "Anzahl (0–10)",
            noneLabel = "Keine Notfallpausen",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(emergencyPausesPerDay = n.coerceIn(0, 10)) } },
        )
        ProtectionEdit.PAUSE_MINUTES -> NumberDialog(
            title = "Dauer einer Notfallpause", initial = settings.emergencyPauseMinutes, label = "Minuten (1–30)",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(emergencyPauseMinutes = n.coerceIn(1, 30)) } },
        )
        null -> Unit
    }
}
