package io.github.urrurr.appblocker.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.github.urrurr.appblocker.backup.BackupManager
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.ConfirmDialog
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SettingRow
import io.github.urrurr.appblocker.ui.components.SettingsCard
import io.github.urrurr.appblocker.ui.rememberGuard
import kotlinx.coroutines.launch

@Composable
fun BackupScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    val manager = remember { BackupManager(context, g) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { manager.export(uri) }
                .onSuccess { guard.message("Sicherung gespeichert") }
                .onFailure { guard.message("Export fehlgeschlagen: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    ScreenScaffold(title = "Sicherung", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item { io.github.urrurr.appblocker.ui.components.SectionHeader("Von Mindful wechseln") }
            item { SettingsCard { MindfulImportRow() } }
            item { io.github.urrurr.appblocker.ui.components.SectionHeader("AppBlocker-Sicherung") }
            item {
                Text(
                    "Die Sicherung enthält Einstellungen, Limits, Gruppen, den gespeicherten Nutzungsverlauf, " +
                        "deine Korrekturen und Fokus-Sitzungen als JSON-Datei.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            item {
                SettingsCard {
                    SettingRow(
                        title = "Exportieren",
                        subtitle = "Sicherungsdatei erstellen",
                        icon = Icons.Default.Upload,
                        onClick = { exportLauncher.launch("appblocker-${Time.date(Time.today())}.json") },
                    )
                    SettingRow(
                        title = "Importieren",
                        subtitle = "Ersetzt Limits, Gruppen, Korrekturen und Einstellungen",
                        icon = Icons.Default.Download,
                        onClick = {
                            guard.run(g.settings.value.invincibleMode) { importLauncher.launch(arrayOf("application/json", "*/*")) }
                        },
                    )
                }
            }
        }
    }

    pendingImport?.let { uri ->
        ConfirmDialog(
            title = "Sicherung importieren?",
            text = "Aktuelle Limits, Gruppen, Korrekturen, Fokus-Verlauf und Einstellungen werden ersetzt. " +
                "Gespeicherte Nutzungstage werden ergänzt.",
            confirmLabel = "Importieren",
            onDismiss = { pendingImport = null },
            onConfirm = {
                pendingImport = null
                if (!Guard.canLoosen(g.settings.value)) {
                    guard.message(Guard.lockedMessage(g.settings.value))
                    return@ConfirmDialog
                }
                scope.launch {
                    runCatching { manager.import(uri) }
                        .onSuccess {
                            guard.message("Importiert: ${it.limits} Limits, ${it.groups} Gruppen, ${it.days} Tage, ${it.corrections} Korrekturen")
                            g.enforcer.reevaluate()
                        }
                        .onFailure { guard.message("Import fehlgeschlagen: ${it.message}") }
                }
            },
        )
    }
}
