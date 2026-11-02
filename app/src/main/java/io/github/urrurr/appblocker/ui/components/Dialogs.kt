package io.github.urrurr.appblocker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.urrurr.appblocker.core.Format

/**
 * Asks for a duration in hours and minutes.
 * @param noneLabel if set, an extra button returns 0 (e.g. "Kein Limit").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationDialog(
    title: String,
    initialMs: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    message: String? = null,
    noneLabel: String? = null,
    presetsMin: List<Int> = emptyList(),
    maxHours: Int = 24,
) {
    val initialMin = (initialMs / 60_000).toInt()
    var hours by remember { mutableStateOf((initialMin / 60).toString()) }
    var minutes by remember { mutableStateOf((initialMin % 60).toString()) }
    val h = hours.toIntOrNull()
    val m = minutes.toIntOrNull()
    val valid = h != null && m != null && h in 0..maxHours && m in 0..59 && (h * 60 + m) <= maxHours * 60
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hours,
                        onValueChange = { hours = it.filter(Char::isDigit).take(2) },
                        label = { Text("Stunden") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minuten") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (presetsMin.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presetsMin.forEach { p ->
                            AssistChip(
                                onClick = { hours = (p / 60).toString(); minutes = (p % 60).toString() },
                                label = { Text(Format.duration(p * 60_000L)) },
                            )
                        }
                    }
                }
                if (noneLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onConfirm(0) }, modifier = Modifier.fillMaxWidth()) { Text(noneLabel) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(((h ?: 0) * 60L + (m ?: 0)) * 60_000L) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun NumberDialog(
    title: String,
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    label: String,
    noneLabel: String? = null,
    message: String? = null,
) {
    var text by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val value = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(3) },
                    label = { Text(label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (noneLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { onConfirm(0) }, modifier = Modifier.fillMaxWidth()) { Text(noneLabel) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value != null && value > 0, onClick = { onConfirm(value ?: 0) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeOfDayDialog(title: String, initialMin: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMin / 60 % 24, initialMinute = initialMin % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Picks a daily window (start and end time). Returns null for "remove window". */
@Composable
fun WindowDialog(
    title: String,
    initialStart: Int,
    initialEnd: Int,
    onDismiss: () -> Unit,
    onConfirm: (Pair<Int, Int>?) -> Unit,
    message: String? = null,
    allowRemove: Boolean = true,
) {
    var start by remember { mutableIntStateOf(if (initialStart >= 0) initialStart else 8 * 60) }
    var end by remember { mutableIntStateOf(if (initialEnd >= 0) initialEnd else 20 * 60) }
    var editing by remember { mutableStateOf<Int?>(null) } // 0 = start, 1 = end
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { editing = 0 }, modifier = Modifier.weight(1f)) {
                        Text("Von ${Format.minuteOfDay(start)}")
                    }
                    OutlinedButton(onClick = { editing = 1 }, modifier = Modifier.weight(1f)) {
                        Text("Bis ${Format.minuteOfDay(end)}")
                    }
                }
                if (allowRemove) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { onConfirm(null) }, modifier = Modifier.fillMaxWidth()) { Text("Zeitfenster entfernen") }
                }
            }
        },
        confirmButton = { TextButton(enabled = start != end, onClick = { onConfirm(start to end) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    editing?.let { which ->
        TimeOfDayDialog(
            title = if (which == 0) "Beginn" else "Ende",
            initialMin = if (which == 0) start else end,
            onDismiss = { editing = null },
            onConfirm = { if (which == 0) start = it else end = it; editing = null },
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String = "OK",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    validate: (String) -> Boolean = { it.isNotBlank() },
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        },
        confirmButton = { TextButton(enabled = validate(text), onClick = { onConfirm(text.trim()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
