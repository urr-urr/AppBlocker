package io.github.urrurr.appblocker.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.urrurr.appblocker.backup.MindfulImporter
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.SettingRow
import kotlinx.coroutines.launch

/** "Aus Mindful übernehmen": picks a Mindful database export and imports it. */
@Composable
fun MindfulImportRow() {
    val context = LocalContext.current
    val g = context.graph
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<MindfulImporter.Result?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        running = true
        scope.launch {
            runCatching { MindfulImporter(context, g).import(uri) }
                .onSuccess { result = it; g.enforcer.reevaluate() }
                .onFailure { error = it.message ?: it.toString() }
            running = false
        }
    }

    SettingRow(
        title = "Aus Mindful übernehmen",
        subtitle = "Limits, Gruppen, ausgeschlossene Apps, Schlafenszeit, Fokus, Sperrlisten und Verlauf",
        icon = Icons.Default.SwapHoriz,
        onClick = {
            val s = g.settings.value
            if (!Guard.canLoosen(s)) error = Guard.lockedMessage(s) else showHelp = true
        },
        trailing = if (running) {
            { CircularProgressIndicator(Modifier.height(24.dp)) }
        } else null,
    )

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("Aus Mindful übernehmen") },
            text = {
                Text(
                    "1. In Mindful: Einstellungen → Datenbank → „Datenbank exportieren“ und die Datei speichern.\n\n" +
                        "2. Hier „Datei wählen“ und die exportierte Datei (Mindful…sqlite) auswählen.\n\n" +
                        "Vorhandene Einträge in AppBlocker bleiben erhalten, gleichnamige Gruppen werden aktualisiert. " +
                        "Vom Verlauf werden nur Tage übernommen, die AppBlocker nicht selbst gemessen hat."
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false; picker.launch(arrayOf("*/*")) }) { Text("Datei wählen") }
            },
            dismissButton = { TextButton(onClick = { showHelp = false }) { Text("Abbrechen") } },
        )
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("Mindful übernommen") },
            text = {
                Column {
                    Text(
                        "${r.limits} App-Limits, ${r.groups} Gruppen, ${r.excludedApps} ausgeschlossene Apps, " +
                            "${r.usageDays} Tage Verlauf und ${r.focusSessions} Fokus-Sitzungen übernommen. " +
                            "Schlafenszeit, Fokus-Apps, Website-/Shorts-Sperren und Schutz-Einstellungen wurden ebenfalls übernommen.",
                    )
                    r.notes.forEach {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Wichtig: Schalte jetzt in Mindful die Bedienungshilfe aus oder deinstalliere Mindful. " +
                            "Sonst sperren beide Apps gleichzeitig.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { result = null }) { Text("OK") } },
        )
    }
    error?.let { e ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Import nicht möglich") },
            text = { Text(e) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
