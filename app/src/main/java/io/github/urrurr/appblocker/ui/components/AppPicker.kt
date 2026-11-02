package io.github.urrurr.appblocker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.urrurr.appblocker.graph

/**
 * Full screen app picker.
 * @param multi multi selection with checkboxes; otherwise a tap returns the single app.
 * @param extraPackages packages to offer in addition to launchable apps (e.g. apps with usage)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerDialog(
    title: String,
    initial: Set<String> = emptySet(),
    multi: Boolean = true,
    hideProtected: Boolean = true,
    extraPackages: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val g = context.graph
    val apps by g.apps.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (apps.isEmpty()) g.apps.refresh() }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(initial) }

    val all = remember(apps, extraPackages) {
        val known = apps.map { it.packageName }.toSet()
        apps.map { Triple(it.packageName, it.label, it.isSystem) } +
            (extraPackages - known).map { Triple(it, g.apps.label(it), true) }
    }
    val filtered = all.filter { (pkg, label, system) ->
        (!hideProtected || !g.apps.isProtected(pkg)) &&
            (showSystem || !system || pkg in selected || pkg in initial) &&
            (query.isBlank() || label.contains(query, ignoreCase = true) || pkg.contains(query, ignoreCase = true))
    }.sortedWith(compareByDescending<Triple<String, String, Boolean>> { it.first in initial }.thenBy { it.second.lowercase() })

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Schließen") } },
                    actions = {
                        if (multi) TextButton(onClick = { onConfirm(selected) }) { Text("Fertig (${selected.size})") }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("App suchen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                FilterChip(
                    selected = showSystem,
                    onClick = { showSystem = !showSystem },
                    label = { Text("System-Apps anzeigen") },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.first }) { (pkg, label, _) ->
                        val checked = pkg in selected
                        AppRow(
                            pkg = pkg,
                            title = label,
                            onClick = {
                                if (multi) selected = if (checked) selected - pkg else selected + pkg
                                else onConfirm(setOf(pkg))
                            },
                            trailing = if (multi) {
                                {
                                    Checkbox(checked = checked, onCheckedChange = {
                                        selected = if (checked) selected - pkg else selected + pkg
                                    })
                                }
                            } else null,
                        )
                    }
                }
            }
        }
    }
}
