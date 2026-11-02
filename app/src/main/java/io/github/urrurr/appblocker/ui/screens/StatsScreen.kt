package io.github.urrurr.appblocker.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Format
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.Routes
import io.github.urrurr.appblocker.ui.components.AppPickerDialog
import io.github.urrurr.appblocker.ui.components.AppRow
import io.github.urrurr.appblocker.ui.components.BarChart
import io.github.urrurr.appblocker.ui.components.InfoCard
import io.github.urrurr.appblocker.ui.components.ScreenScaffold
import io.github.urrurr.appblocker.ui.components.SectionHeader
import io.github.urrurr.appblocker.ui.components.StatTile
import io.github.urrurr.appblocker.usage.AppDayUsage
import io.github.urrurr.appblocker.usage.DayUsage
import java.time.temporal.IsoFields

enum class Metric(val label: String) { SCREEN("Bildschirmzeit"), WIFI("WLAN"), MOBILE("Mobil") }

fun AppDayUsage.metric(m: Metric): Long = when (m) {
    Metric.SCREEN -> effectiveMs
    Metric.WIFI -> wifiBytes
    Metric.MOBILE -> mobileBytes
}

fun DayUsage.metric(m: Metric): Long = when (m) {
    Metric.SCREEN -> totalMs
    Metric.WIFI -> totalWifi
    Metric.MOBILE -> totalMobile
}

fun formatMetric(m: Metric, v: Long): String = if (m == Metric.SCREEN) Format.duration(v) else Format.bytes(v)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(nav: NavController) {
    val context = LocalContext.current
    val g = context.graph
    LiveUsageRefresher()
    val today = Time.today()
    var weekStart by rememberSaveable { mutableLongStateOf(Time.mondayOf(today)) }
    var selectedDay by rememberSaveable { mutableLongStateOf(today) }
    var metric by rememberSaveable { mutableStateOf(Metric.SCREEN) }
    var showExcluded by rememberSaveable { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<Pair<Day, String>?>(null) }
    var addForDay by remember { mutableStateOf<Day?>(null) }
    var pendingAdd by remember { mutableStateOf<Pair<Day, String>?>(null) }

    val days by remember(weekStart) { g.usage.observeDays(weekStart, weekStart + 6) }
        .collectAsStateWithLifecycle(initialValue = (0..6).map { DayUsage.empty(weekStart + it) })
    val day = days.firstOrNull { it.day == selectedDay } ?: DayUsage.empty(selectedDay)
    val pastDays = days.filter { it.day <= today && it.metric(metric) > 0 }
    val weekTotal = days.sumOf { it.metric(metric) }
    val week = Time.date(weekStart).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

    ScreenScaffold(title = "Statistik") { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Metric.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = metric == m,
                            onClick = { metric = m },
                            shape = SegmentedButtonDefaults.itemShape(i, Metric.entries.size),
                        ) { Text(m.label) }
                    }
                }
            }
            item {
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { weekStart -= 7; selectedDay = weekStart + 6 }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorherige Woche")
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("KW $week", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${Format.dayShort(weekStart)} – ${Format.dayShort(weekStart + 6)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            enabled = weekStart + 7 <= today,
                            onClick = { weekStart += 7; selectedDay = minOf(weekStart, today) },
                        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächste Woche") }
                    }
                    Spacer(Modifier.height(8.dp))
                    BarChart(
                        values = days.map { it.metric(metric) },
                        labels = (0..6).map { Time.shortWeekday(it) },
                        selected = (selectedDay - weekStart).toInt().takeIf { it in 0..6 },
                        onSelect = { selectedDay = weekStart + it },
                        enabled = { weekStart + it <= today },
                        valueLabel = { if (metric == Metric.SCREEN) Format.durationShort(it) else Format.bytes(it) },
                    )
                    Spacer(Modifier.height(12.dp))
                    Row {
                        StatTile("Woche gesamt", formatMetric(metric, weekTotal), Modifier.weight(1f))
                        StatTile(
                            "Ø pro Tag",
                            if (pastDays.isEmpty()) "–" else formatMetric(metric, pastDays.sumOf { it.metric(metric) } / pastDays.size),
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                SectionHeader(Format.day(selectedDay)) {
                    Text(
                        formatMetric(metric, day.metric(metric)),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
            val corrected = day.apps.count { it.corrected }
            if (metric == Metric.SCREEN) {
                item {
                    Text(
                        "Tippe auf eine App, um ihre Nutzung an diesem Tag zu korrigieren" +
                            (if (corrected > 0) " · $corrected korrigiert" else "") + ".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            val list = day.included.filter { it.metric(metric) > 0 || it.corrected }.sortedByDescending { it.metric(metric) }
            if (list.isEmpty()) {
                item {
                    Text(
                        "Keine Daten für diesen Tag.",
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(list, key = { "i" + it.packageName }) { app ->
                UsageRow(app, metric, g.apps.label(app.packageName)) { sheetFor = selectedDay to app.packageName }
            }
            if (metric == Metric.SCREEN && selectedDay <= today) {
                item {
                    OutlinedButton(
                        onClick = { addForDay = selectedDay },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nutzung für eine App nachtragen")
                    }
                }
            }

            val excluded = day.excluded.filter { it.metric(metric) > 0 || it.corrected }
            if (excluded.isNotEmpty()) {
                item {
                    SectionHeader("Ausgeschlossen – zählt nicht zur Gesamtzeit (${excluded.size})") {
                        IconButton(onClick = { showExcluded = !showExcluded }) {
                            Icon(if (showExcluded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                    }
                }
                if (showExcluded) {
                    items(excluded, key = { "e" + it.packageName }) { app ->
                        UsageRow(app, metric, g.apps.label(app.packageName)) { sheetFor = selectedDay to app.packageName }
                    }
                }
                item {
                    TextButton(onClick = { nav.navigate(Routes.EXCLUDED) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text("Ausgeschlossene Apps verwalten")
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    sheetFor?.let { (d, pkg) ->
        val app = days.firstOrNull { it.day == d }?.app(pkg)
        AppDaySheet(
            day = d,
            pkg = pkg,
            usage = app,
            onDismiss = { sheetFor = null },
            onOpenApp = { sheetFor = null; nav.navigate(Routes.app(pkg)) },
        )
    }

    addForDay?.let { d ->
        AppPickerDialog(
            title = "App wählen – ${Format.dayShort(d)}",
            multi = false,
            hideProtected = false,
            onDismiss = { addForDay = null },
            onConfirm = { set -> addForDay = null; set.firstOrNull()?.let { pendingAdd = d to it } },
        )
    }
    pendingAdd?.let { (d, pkg) ->
        CorrectionDialog(day = d, pkg = pkg, current = days.firstOrNull { it.day == d }?.app(pkg), onDone = { pendingAdd = null })
    }
}

@Composable
private fun UsageRow(app: AppDayUsage, metric: Metric, label: String, onClick: () -> Unit) {
    AppRow(
        pkg = app.packageName,
        title = label,
        subtitle = null,
        onClick = onClick,
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(formatMetric(metric, app.metric(metric)), style = MaterialTheme.typography.bodyLarge)
                if (metric == Metric.SCREEN && app.corrected) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.EditNote, null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                        Text(
                            Format.duration(app.rawMs),
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = TextDecoration.LineThrough,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (metric == Metric.SCREEN && app.launches > 0) {
                    Text("${app.launches}× geöffnet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
    )
}
