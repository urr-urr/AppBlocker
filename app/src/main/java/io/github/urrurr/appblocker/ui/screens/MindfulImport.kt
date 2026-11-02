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

/** "Import from Mindful": picks a Mindful database export and imports it. */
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
        title = "Import from Mindful",
        subtitle = "Limits, groups, excluded apps, bedtime, focus, block lists and history",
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
            title = { Text("Import from Mindful") },
            text = {
                Text(
                    "1. In Mindful: Settings → Database → \"Export database\" and save the file.\n\n" +
                        "2. Here, tap \"Choose file\" and select the exported file (Mindful…sqlite).\n\n" +
                        "Existing entries in AppBlocker are kept, groups with the same name are updated. " +
                        "Only history days that AppBlocker did not measure itself are imported."
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false; picker.launch(arrayOf("*/*")) }) { Text("Choose file") }
            },
            dismissButton = { TextButton(onClick = { showHelp = false }) { Text("Cancel") } },
        )
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("Mindful imported") },
            text = {
                Column {
                    Text(
                        "Imported ${r.limits} app limits, ${r.groups} groups, ${r.excludedApps} excluded apps, " +
                            "${r.usageDays} days of history and ${r.focusSessions} focus sessions. " +
                            "Bedtime, focus apps, website/shorts blocking and protection settings were imported as well.",
                    )
                    r.notes.forEach {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Important: now turn off Mindful's accessibility service or uninstall Mindful. " +
                            "Otherwise both apps block at the same time.",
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
            title = { Text("Import not possible") },
            text = { Text(e) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } },
        )
    }
}
