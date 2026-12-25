package com.example

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DiaryLogEdit
import com.example.data.LogEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun EditDiaryLogDialog(
    log: LogEntry,
    onSave: suspend (LogEntry, DiaryLogEdit) -> Boolean,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    var kind by remember(log.id) { mutableStateOf(when(log.type) {
        "FEED" -> log.feedType; "SOLID" -> log.pappaType; "DIAPER" -> log.diaperStatus; else -> ""
    }) }
    var quantity by remember(log.id) { mutableStateOf(log.quantityMl.takeIf { it != 0 }?.toString() ?: "") }
    var duration by remember(log.id) { mutableStateOf(log.durationMins.takeIf { it != 0 }?.toString() ?: "") }
    var color by remember(log.id) { mutableStateOf(log.diaperColor) }
    var notes by remember(log.id) { mutableStateOf(log.diaperNotes) }
    var saving by remember(log.id) { mutableStateOf(false) }
    var failed by remember(log.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val options = when(log.type) {
        "FEED" -> listOf("BREAST" to "Al seno", "BOTTLE" to "Biberon")
        "DIAPER" -> listOf("DRY" to "Asciutto", "WET" to "Pipì", "DIRTY" to "Feci", "BOTH" to "Entrambi")
        "SOLID" -> listOf("PUREE" to "Purea", "PIECES" to "Pezzi", "MERENDA" to "Merenda", "OTHER" to "Altro")
        else -> emptyList()
    }
    val edit = DiaryLogEdit(kind, quantity, duration, color, notes)
    val candidate = edit.applyTo(log)
    AlertDialog(
        onDismissRequest = { if (!saving) onCancel() },
        title = { Text("Modifica ${diaryEntryLabel(log.type)}") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Correggi i dati registrati. Data e ora originali restano invariate.")
                if (options.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { (value, label) ->
                            FilterChip(selected = kind == value, onClick = {
                                if (kind != value && log.type == "FEED" && log.feedType in setOf("BREAST", "BOTTLE")) {
                                    // Do not infer the newly selected mode's measurement from the other mode.
                                    if (value == "BREAST" && log.feedType != "BREAST") duration = ""
                                    if (value == "BOTTLE" && log.feedType != "BOTTLE") quantity = ""
                                }
                                kind = value
                            }, label = { Text(label) }, enabled = !saving)
                        }
                    }
                }
                if (log.type == "SOLID" || (log.type == "FEED" && kind == "BOTTLE")) {
                    OutlinedTextField(quantity, { quantity = it }, label = { Text(if (log.type == "SOLID") "Quantità stimata (ml/g)" else "Quantità (ml)") },
                        enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("diary_edit_quantity"))
                }
                if ((log.type == "FEED" && kind == "BREAST") || (log.type == "SLEEP" && log.sleepEndTime == null)) {
                    OutlinedTextField(duration, { duration = it }, label = { Text("Durata (minuti)") }, enabled = !saving, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("diary_edit_duration"))
                }
                if (log.type == "SLEEP" && log.sleepEndTime != null) Text("La durata misurata dal timer non viene modificata.")
                if (log.type == "DIAPER") OutlinedTextField(color, { color = it }, label = { Text("Colore osservato (facoltativo)") }, enabled = !saving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Note") }, enabled = !saving, modifier = Modifier.fillMaxWidth().testTag("diary_edit_notes"))
                if (candidate == null) Text("Seleziona un tipo valido e usa numeri interi non negativi.", color = MaterialTheme.colorScheme.error)
                if (failed) Text("Modifica non salvata. Chiudi e riapri la registrazione per verificare i dati.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = !saving && candidate != null && candidate != log, onClick = {
                if (saving) return@Button
                saving = true
                failed = false
                scope.launch {
                    try {
                        if (onSave(log, edit)) onSaved() else failed = true
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true }
                    finally { saving = false }
                }
            }, modifier = Modifier.testTag("diary_edit_save")) { Text(if (saving) "Salvataggio…" else "Salva") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !saving) { Text("Annulla") } },
    )
}
