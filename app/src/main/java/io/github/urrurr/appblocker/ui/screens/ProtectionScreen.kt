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
            guard.message("Device admin was not activated.")
        }
    }
    val now = rememberNow(10_000)

    fun save(transform: (AppSettings) -> AppSettings) {
        val new = transform(settings)
        val running = g.focus.openSession.value?.isRunning(System.currentTimeMillis()) == true
        guard.run(Guard.isLoosening(settings, new, running)) { g.settings.update(transform) }
    }

    ScreenScaffold(title = "Invincible mode & protection", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                InfoCard {
                    Text(
                        "In invincible mode you can tighten restrictions at any time, but loosen them only in a short " +
                            "daily time window (raising or removing limits, unblocking apps, shortening bedtime, " +
                            "correcting today's usage downwards …).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.invincibleMode) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (Guard.canLoosen(settings, now)) "The time window is open right now."
                            else Guard.lockedMessage(settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            item { SectionHeader("Invincible mode") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Invincible mode",
                        icon = Icons.Default.Shield,
                        checked = settings.invincibleMode,
                        onCheckedChange = { on -> if (on) confirmInvincible = true else save { it.copy(invincibleMode = false) } },
                    )
                    SettingRow(
                        title = "Time window for loosening",
                        subtitle = "${Format.minuteOfDay(settings.unlockWindow.startMin)} – ${Format.minuteOfDay(settings.unlockWindow.endMin)}",
                        icon = Icons.Default.AccessTime,
                        onClick = { edit = ProtectionEdit.WINDOW_START },
                    )
                    SettingRow(
                        title = "Length of the time window",
                        subtitle = "${settings.unlockWindowLengthMin} min",
                        icon = Icons.Default.Timer,
                        onClick = { edit = ProtectionEdit.WINDOW_LENGTH },
                    )
                }
            }
            item { SectionHeader("Protection") }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Tamper protection",
                        subtitle = "While invincible mode is locked and during strict focus sessions, closes AppBlocker's " +
                            "app info (\"Force stop\", \"Clear storage\") and its accessibility and usage access pages. " +
                            "Otherwise AppBlocker could be switched off there.",
                        icon = Icons.Default.AdminPanelSettings,
                        checked = settings.tamperProtection,
                        onCheckedChange = { on -> save { it.copy(tamperProtection = on) } },
                    )
                    SwitchRow(
                        title = "Uninstall protection",
                        subtitle = if (adminActive) "Device admin active: uninstalling and \"Force stop\" are blocked. " +
                            "In invincible mode the deactivation page is blocked."
                        else "Makes AppBlocker a device admin. Android then also blocks \"Force stop\".",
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
                        title = "App lock",
                        subtitle = "Open AppBlocker only with fingerprint/PIN",
                        icon = Icons.Default.Fingerprint,
                        checked = settings.appLock,
                        onCheckedChange = { on -> save { it.copy(appLock = on) } },
                    )
                }
            }
            item { SectionHeader("Emergency pause") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Pauses per day",
                        subtitle = "${settings.emergencyPausesPerDay}",
                        icon = Icons.Default.Numbers,
                        onClick = { edit = ProtectionEdit.PAUSES },
                    )
                    SettingRow(
                        title = "Length of a pause",
                        subtitle = "${settings.emergencyPauseMinutes} min",
                        icon = Icons.Default.Timer,
                        onClick = { edit = ProtectionEdit.PAUSE_MINUTES },
                    )
                }
            }
            item { SectionHeader("Reminders") }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Usage banner",
                        subtitle = if (settings.usageBannerIntervalMin > 0)
                            "Small banner at the top every ${settings.usageBannerIntervalMin} min of using an app with a time limit"
                        else "Off",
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
                                label = { Text(if (m == 0) "Off" else "$m min") },
                            )
                        }
                    }
                    SwitchRow(
                        title = "Warn before a limit runs out",
                        subtitle = "Banner 5 and 1 minute before blocking",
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
            title = "Turn on invincible mode?",
            text = "After that, turning it off and loosening is only possible daily between " +
                "${Format.minuteOfDay(settings.unlockWindow.startMin)} and ${Format.minuteOfDay(settings.unlockWindow.endMin)}.",
            confirmLabel = "Turn on",
            onDismiss = { confirmInvincible = false },
            onConfirm = { confirmInvincible = false; g.settings.update { it.copy(invincibleMode = true) } },
        )
    }
    when (edit) {
        ProtectionEdit.WINDOW_START -> TimeOfDayDialog("Time window starts at", settings.unlockWindowStartMin, onDismiss = { edit = null }) { m ->
            edit = null
            save { it.copy(unlockWindowStartMin = m) }
        }
        ProtectionEdit.WINDOW_LENGTH -> NumberDialog(
            title = "Length in minutes", initial = settings.unlockWindowLengthMin, label = "Minutes (1–60)",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(unlockWindowLengthMin = n.coerceIn(1, 60)) } },
        )
        ProtectionEdit.PAUSES -> NumberDialog(
            title = "Emergency pauses per day", initial = settings.emergencyPausesPerDay, label = "Count (0–10)",
            noneLabel = "No emergency pauses",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(emergencyPausesPerDay = n.coerceIn(0, 10)) } },
        )
        ProtectionEdit.PAUSE_MINUTES -> NumberDialog(
            title = "Length of an emergency pause", initial = settings.emergencyPauseMinutes, label = "Minutes (1–30)",
            onDismiss = { edit = null },
            onConfirm = { n -> edit = null; save { it.copy(emergencyPauseMinutes = n.coerceIn(1, 30)) } },
        )
        null -> Unit
    }
}
