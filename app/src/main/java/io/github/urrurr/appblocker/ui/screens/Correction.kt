package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.urrurr.appblocker.Graph
import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.AppIcon
import io.github.urrurr.appblocker.ui.components.DurationDialog
import io.github.urrurr.appblocker.ui.components.SwitchRow
import io.github.urrurr.appblocker.ui.rememberGuard
import io.github.urrurr.appblocker.usage.AppDayUsage
import kotlinx.coroutines.launch

/** True if today's screen time of [pkg] feeds into a time limit (then lowering it loosens the limit). */
private fun Graph.countsTowardsLimit(pkg: String): Boolean =
    (limits.appLimits.value[pkg]?.dailyLimitMin ?: 0) > 0 ||
        limits.groups.value.any { it.enabled && it.dailyLimitMin > 0 && pkg in it.packages }

/** Dialog to set the screen time of an app on a day. */
@Composable
fun CorrectionDialog(day: Day, pkg: String, current: AppDayUsage?, onDone: () -> Unit) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    val label = remember(pkg) { g.apps.label(pkg) }
    val currentMs = current?.effectiveMs ?: 0L
    val measured = current?.rawMs ?: 0L
    val today = Time.today()
    DurationDialog(
        title = "Nutzung korrigieren",
        message = buildString {
            append("$label · ${Format.day(day)}\n")
            append("Gemessen: ${Format.duration(measured)}")
            if (current?.corrected == true) append(" · aktuell gezählt: ${Format.duration(currentMs)}")
            if (day == today) append("\n\nNutzung nach dem Speichern wird weiterhin dazugezählt.")
        },
        initialMs = currentMs,
        onDismiss = onDone,
        onConfirm = { ms ->
            val loosening = day == today && ms < currentMs && g.countsTowardsLimit(pkg)
            guard.run(loosening) {
                scope.launch {
                    g.usage.setCorrection(day, pkg, ms)
                    g.enforcer.reevaluate()
                    guard.message("$label: ${Format.day(day)} auf ${Format.duration(ms)} korrigiert")
                }
            }
            onDone()
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDaySheet(day: Day, pkg: String, usage: AppDayUsage?, onDismiss: () -> Unit, onOpenApp: () -> Unit) {
    val context = LocalContext.current
    val g = context.graph
    val guard = rememberGuard()
    val scope = rememberCoroutineScope()
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val label = remember(pkg) { g.apps.label(pkg) }
    var editing by remember { mutableStateOf(false) }
    val excluded = pkg in settings.excludedApps

    // surfaceContainer instead of the default (lowest container), which is near black in AMOLED mode.
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, size = 48.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(label, style = MaterialTheme.typography.titleLarge)
                    Text(Format.day(day), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text("Gemessen", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Format.duration(usage?.rawMs ?: 0), style = MaterialTheme.typography.titleMedium)
                }
                Column {
                    Text("Gezählt", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        Format.duration(usage?.effectiveMs ?: 0) + if (usage?.corrected == true) " (korrigiert)" else "",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (usage?.corrected == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column {
                    Text("Geöffnet", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${usage?.launches ?: 0}×", style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { editing = true }) {
                    Icon(Icons.Default.Edit, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Korrigieren")
                }
                if (usage?.corrected == true) {
                    OutlinedButton(onClick = {
                        val loosening = day == Time.today() && usage.rawMs < usage.effectiveMs &&
                            ((g.limits.appLimits.value[pkg]?.dailyLimitMin ?: 0) > 0 ||
                                g.limits.groups.value.any { it.enabled && it.dailyLimitMin > 0 && pkg in it.packages })
                        guard.run(loosening) {
                            scope.launch {
                                g.usage.removeCorrection(day, pkg)
                                g.enforcer.reevaluate()
                            }
                        }
                    }) {
                        Icon(Icons.Default.Restore, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Messwert")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SwitchRow(
                title = "In Gesamtzeit zählen",
                subtitle = if (excluded) "Ausgeschlossen – an allen Tagen nicht in der Gesamtzeit" else "Zählt zur täglichen Bildschirmzeit",
                checked = !excluded,
                onCheckedChange = { include ->
                    g.settings.update {
                        it.copy(excludedApps = if (include) it.excludedApps - pkg else it.excludedApps + pkg)
                    }
                },
            )
            TextButton(onClick = onOpenApp, modifier = Modifier.padding(horizontal = 12.dp)) { Text("App-Details & Limits") }
        }
    }
    if (editing) {
        CorrectionDialog(day = day, pkg = pkg, current = usage, onDone = { editing = false })
    }
}
