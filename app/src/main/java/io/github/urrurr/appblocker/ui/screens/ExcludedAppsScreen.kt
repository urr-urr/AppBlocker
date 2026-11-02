package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.AppRow
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.SettingsCard

/**
 * Apps excluded here are left out of every total: today, past days, weekly chart and averages.
 * Their own usage is still recorded and visible on their detail page.
 */
@Composable
fun ExcludedAppsScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val apps by g.apps.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (apps.isEmpty()) g.apps.refresh() }
    val today = Time.today()
    val recent by remember(today) { g.usage.observeDays(today - 9, today) }.collectAsStateWithLifecycle(emptyList())
    var query by remember { mutableStateOf("") }

    // Offer all launchable apps plus everything that showed up in recent usage (e.g. system apps).
    val candidates = remember(apps, recent, settings.excludedApps) {
        val pkgs = apps.map { it.packageName } + recent.flatMap { d -> d.apps.map { it.packageName } } + settings.excludedApps
        pkgs.distinct().filter { it != context.packageName }.map { it to g.apps.label(it) }
    }
    val filtered = candidates.filter { (pkg, label) ->
        query.isBlank() || label.contains(query, true) || pkg.contains(query, true)
    }
    val excluded = filtered.filter { it.first in settings.excludedApps }.sortedBy { it.second.lowercase() }
    val included = filtered.filter { it.first !in settings.excludedApps }.sortedBy { it.second.lowercase() }

    fun toggle(pkg: String, exclude: Boolean) = g.settings.update {
        it.copy(excludedApps = if (exclude) it.excludedApps + pkg else it.excludedApps - pkg)
    }

    ScreenScaffold(title = "Ausgeschlossene Apps", onBack = { nav.popBackStack() }) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Text(
                    "Ausgeschlossene Apps zählen an keinem Tag zur Gesamtbildschirmzeit – weder heute noch rückwirkend " +
                        "in Verlauf, Wochendiagramm und Durchschnitt. Ihre eigene Nutzung bleibt auf der App-Seite sichtbar, " +
                        "Limits gelten weiterhin.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                )
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("App suchen") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            item { SectionHeader("Ausgeschlossen (${excluded.size})") }
            item {
                SettingsCard {
                    if (excluded.isEmpty()) {
                        Text("Keine", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    excluded.forEach { (pkg, label) ->
                        AppRow(pkg, label, onClick = { toggle(pkg, false) }, trailing = {
                            Switch(checked = false, onCheckedChange = { toggle(pkg, !it) })
                        })
                    }
                }
            }
            item { SectionHeader("Werden gezählt") }
            item {
                SettingsCard {
                    included.forEach { (pkg, label) ->
                        AppRow(pkg, label, onClick = { toggle(pkg, true) }, trailing = {
                            Switch(checked = true, onCheckedChange = { toggle(pkg, !it) })
                        })
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
