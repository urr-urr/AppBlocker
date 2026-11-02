package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.AppRow
import io.github.urrurr.appblocker.ui.components.ConfirmDialog
import io.github.urrurr.appblocker.ui.components.DurationDialog
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.components.WindowDialog
import io.github.urrurr.appblocker.ui.rememberGuard
import kotlinx.coroutines.launch

@Composable
fun GroupEditScreen(nav: NavController, id: Long) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    val groups by g.limits.groups.collectAsStateWithLifecycle()
    val original = groups.firstOrNull { it.id == id }
    var draft by remember { mutableStateOf(original ?: LimitGroup(name = "", dailyLimitMin = 60)) }
    var loaded by remember { mutableStateOf(original != null || id == 0L) }
    LaunchedEffect(original) {
        if (!loaded && original != null) { draft = original; loaded = true }
    }
    var editLimit by remember { mutableStateOf(false) }
    var editWindow by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isNew = id == 0L

    fun save() {
        if (draft.name.isBlank()) { guard.message("Bitte einen Namen eingeben."); return }
        guard.run(Guard.isLoosening(original, draft)) {
            scope.launch {
                g.limits.saveGroup(draft.copy(name = draft.name.trim()))
                g.enforcer.reevaluate()
                nav.popBackStack()
            }
        }
    }

    ScreenScaffold(
        title = if (isNew) "Neue Gruppe" else draft.name.ifBlank { "Gruppe" },
        onBack = { nav.popBackStack() },
        actions = {
            if (!isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Löschen") }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { draft = draft.copy(name = it.take(40)) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
            item {
                SettingsCard {
                    SwitchRow(
                        title = "Aktiv",
                        icon = Icons.Default.PowerSettingsNew,
                        checked = draft.enabled,
                        onCheckedChange = { draft = draft.copy(enabled = it) },
                    )
                    SettingRow(
                        title = "Gemeinsames Tageslimit",
                        subtitle = if (draft.dailyLimitMin > 0) Format.duration(draft.dailyLimitMin * 60_000L) else "Kein Limit",
                        icon = Icons.Default.HourglassBottom,
                        onClick = { editLimit = true },
                    )
                    SettingRow(
                        title = "Erlaubte Zeit",
                        subtitle = draft.window?.let { "${Format.minuteOfDay(it.startMin)} – ${Format.minuteOfDay(it.endMin)} Uhr" } ?: "Ganztägig",
                        icon = Icons.Default.AccessTime,
                        onClick = { editWindow = true },
                    )
                }
            }
            item {
                SectionHeader("Apps (${draft.packages.size})") {
                    IconButton(onClick = { pickApps = true }) { Icon(Icons.Default.Edit, "Apps wählen") }
                }
            }
            items(draft.packages.sortedBy { g.apps.label(it).lowercase() }, key = { it }) { pkg ->
                AppRow(pkg = pkg, title = g.apps.label(pkg))
            }
            if (draft.packages.isEmpty()) {
                item {
                    Text(
                        "Noch keine Apps in dieser Gruppe.",
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Button(onClick = ::save, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Speichern") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (editLimit) {
        DurationDialog(
            title = "Gemeinsames Tageslimit",
            initialMs = draft.dailyLimitMin * 60_000L,
            presetsMin = listOf(30, 45, 60, 90, 120),
            noneLabel = "Kein Limit",
            onDismiss = { editLimit = false },
            onConfirm = { draft = draft.copy(dailyLimitMin = (it / 60_000).toInt()); editLimit = false },
        )
    }
    if (editWindow) {
        WindowDialog(
            title = "Erlaubte Zeit",
            message = "Außerhalb dieses Zeitraums sind alle Apps der Gruppe gesperrt.",
            initialStart = draft.windowStartMin,
            initialEnd = draft.windowEndMin,
            onDismiss = { editWindow = false },
            onConfirm = { w ->
                draft = draft.copy(windowStartMin = w?.first ?: -1, windowEndMin = w?.second ?: -1)
                editWindow = false
            },
        )
    }
    if (pickApps) {
        AppPickerDialog(
            title = "Apps der Gruppe",
            initial = draft.packages.toSet(),
            onDismiss = { pickApps = false },
            onConfirm = { draft = draft.copy(packages = it.toList()); pickApps = false },
        )
    }
    if (confirmDelete && original != null) {
        ConfirmDialog(
            title = "Gruppe löschen?",
            text = "„${original.name}“ wird gelöscht. Die Apps bleiben installiert.",
            confirmLabel = "Löschen",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                guard.run(Guard.isLoosening(original, null)) {
                    scope.launch {
                        g.limits.deleteGroup(original)
                        g.enforcer.reevaluate()
                        nav.popBackStack()
                    }
                }
            },
        )
    }
}
