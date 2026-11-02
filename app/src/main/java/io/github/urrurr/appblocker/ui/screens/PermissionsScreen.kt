package io.github.urrurr.appblocker.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.urrurr.appblocker.system.Permissions
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SettingRow

private data class PermissionItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val granted: Boolean,
    val onRequest: () -> Unit,
)

@Composable
private fun permissionItems(): Pair<List<PermissionItem>, List<PermissionItem>> {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val state = rememberOnResume {
        listOf(
            Permissions.usageAccess(context), Permissions.accessibility(context), Permissions.notifications(context),
            Permissions.dnd(context), Permissions.exactAlarms(context), Permissions.batteryUnrestricted(context),
        )
    }
    val notificationsNow = remember(refresh, state) { Permissions.notifications(context) }
    val required = listOf(
        PermissionItem(
            "Usage access",
            "Measures screen time per app. Without this permission there are no stats and no time limits.",
            Icons.Default.QueryStats, state[0],
        ) { Permissions.open(context, Permissions.usageAccessIntent(context)) },
        PermissionItem(
            "Accessibility service",
            "Detects which app is opened and blocks it if needed. Also required for blocking websites and short videos. " +
                "No content is stored or transmitted.\n\nIf the entry is greyed out: App info → ⋮ → " +
                "\"Allow restricted settings\" (affects APKs installed from a browser or file).",
            Icons.Default.AccessibilityNew, state[1],
        ) { Permissions.open(context, Permissions.accessibilityIntent()) },
    )
    val optional = listOf(
        PermissionItem(
            "Notifications",
            "Shows the timer of a running focus session.",
            Icons.Default.Notifications, notificationsNow,
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        PermissionItem(
            "Do Not Disturb access",
            "So that focus and bedtime can turn Do Not Disturb on and off.",
            Icons.Default.DoNotDisturbOn, state[3],
        ) { Permissions.open(context, Permissions.dndIntent()) },
        PermissionItem(
            "Exact alarms",
            "Bedtime and focus sessions start and end on time.",
            Icons.Default.Alarm, state[4],
        ) { Permissions.open(context, Permissions.exactAlarmIntent(context)) },
        PermissionItem(
            "Exempt from battery optimization",
            "Prevents the system from stopping AppBlocker in the background.",
            Icons.Default.BatteryChargingFull, state[5],
        ) { Permissions.open(context, Permissions.batteryIntent(context)) },
    )
    return required to optional
}

private fun LazyListScope.permissionList(items: List<PermissionItem>) {
    item {
        SettingsCard {
            items.forEach { p ->
                SettingRow(
                    title = p.title,
                    subtitle = p.description,
                    icon = p.icon,
                    onClick = if (p.granted) null else p.onRequest,
                    trailing = {
                        Icon(
                            if (p.granted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            if (p.granted) "Granted" else "Missing",
                            tint = if (p.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val (required, optional) = permissionItems()
    ScreenScaffold(title = "Permissions", onBack = onBack) { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionHeader("Required") }
            permissionList(required)
            item { SectionHeader("Optional") }
            permissionList(optional)
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val (required, optional) = permissionItems()
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(Modifier.weight(1f)) {
                item {
                    Column(Modifier.padding(24.dp)) {
                        Text("Welcome to AppBlocker", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Understand your screen time, set limits, stay focused. Everything stays on your device: " +
                                "no accounts, no tracking, no Google services.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { SectionHeader("Switching from Mindful?") }
                item { SettingsCard { MindfulImportRow() } }
                item {
                    InfoCard {
                        Text(
                            "First grant the two required permissions. Everything else can be done later under \"More → Permissions\".",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                item { SectionHeader("Required") }
                permissionList(required)
                item { SectionHeader("Optional") }
                permissionList(optional)
            }
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
            ) { Text(if (required.all { it.granted }) "Let's go" else "Set up later") }
        }
    }
}
