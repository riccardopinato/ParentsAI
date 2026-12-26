package com.example

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.DiaryLogSaveResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.GregorianCalendar
import java.util.TimeZone
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DiaryLogEdit
import com.example.data.LogEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditDiaryLogDialog(
    log: LogEntry,
    onSave: suspend (LogEntry, DiaryLogEdit) -> DiaryLogSaveResult,
    onCancel: () -> Unit,
    onCloseDetails: () -> Unit,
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
    var stale by remember(log.id) { mutableStateOf(false) }
    var confirmMeasurementRemoval by remember(log.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val options = when(log.type) {
        "FEED" -> listOf("BREAST" to "Al seno", "BOTTLE" to "Biberon")
        "DIAPER" -> listOf("DRY" to "Asciutto", "WET" to "Pipì", "DIRTY" to "Feci", "BOTH" to "Entrambi")
        "SOLID" -> listOf("PUREE" to "Purea", "PIECES" to "Pezzi", "MERENDA" to "Merenda", "OTHER" to "Altro")
        else -> emptyList()
    }
    val edit = DiaryLogEdit(kind, quantity, duration, color, notes)
    val candidate = edit.applyTo(log)
    val removesMeasurement = candidate != null && (
        (log.quantityMl > 0 && candidate.quantityMl == 0) ||
        (log.durationMins > 0 && candidate.durationMins == 0)
    )
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val zone = TimeZone.getDefault()
    val originalDate = remember(log.timestamp, locale, zone.id) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
            .apply { calendar = GregorianCalendar(zone, locale) }.format(Date(log.timestamp))
    }
    fun save() {
        if (saving || stale || candidate == null || candidate == log) return
        saving = true
        failed = false
        confirmMeasurementRemoval = false
        scope.launch {
            try {
                when (onSave(log, edit)) {
                    DiaryLogSaveResult.SAVED -> onCloseDetails()
                    DiaryLogSaveResult.STALE_OR_DELETED -> stale = true
                    DiaryLogSaveResult.INVALID -> failed = true
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            finally { saving = false }
        }
    }
    fun invalidMeasurement(value: String): Boolean =
        value.isNotBlank() && (value.trim().toIntOrNull()?.let { it < 0 } ?: true)
    AlertDialog(
        onDismissRequest = { if (!saving) { if (stale) onCloseDetails() else onCancel() } },
        title = { Text("Modifica ${diaryEntryLabel(log.type)}") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stale) Text("La registrazione è cambiata o è stata eliminata. Torna al Registro e riapri l’evento aggiornato.", color = MaterialTheme.colorScheme.error)
                Text("Registrato: $originalDate", modifier = Modifier.testTag("diary_edit_original_date"))
                Text(diaryEntryDescription(log), modifier = Modifier.testTag("diary_edit_original_description"))
                Text("Correggi i dati registrati. Data e ora originali restano invariate.")
                if (options.isNotEmpty()) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { (value, label) ->
                            FilterChip(selected = kind == value, onClick = {
                                if (kind != value && log.type == "FEED" && log.feedType in setOf("BREAST", "BOTTLE")) {
                                    // Do not infer the newly selected mode's measurement from the other mode.
                                    if (value == "BREAST" && log.feedType != "BREAST") duration = ""
                                    if (value == "BOTTLE" && log.feedType != "BOTTLE") quantity = ""
                                }
                                kind = value
                            }, label = { Text(label) }, enabled = !saving && !stale)
                        }
                    }
                }
                if (log.type == "SOLID" || (log.type == "FEED" && kind == "BOTTLE")) {
                    OutlinedTextField(quantity, { quantity = it }, label = { Text(if (log.type == "SOLID") "Quantità stimata (ml/g)" else "Quantità (ml)") },
                        enabled = !saving && !stale, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = invalidMeasurement(quantity),
                        supportingText = { Text(if (invalidMeasurement(quantity)) "Usa un numero intero non negativo." else "Vuoto = quantità non indicata.") },
                        modifier = Modifier.fillMaxWidth().testTag("diary_edit_quantity"))
                }
                if ((log.type == "FEED" && kind == "BREAST") || (log.type == "SLEEP" && log.sleepEndTime == null)) {
                    OutlinedTextField(duration, { duration = it }, label = { Text("Durata (minuti)") }, enabled = !saving && !stale, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = invalidMeasurement(duration),
                        supportingText = { Text(if (invalidMeasurement(duration)) "Usa un numero intero non negativo." else "Vuoto = durata non indicata.") },
                        modifier = Modifier.fillMaxWidth().testTag("diary_edit_duration"))
                }
                if (log.type == "SLEEP" && log.sleepEndTime != null) Text("La durata misurata dal timer non viene modificata.")
                if (log.type == "DIAPER") OutlinedTextField(
                    color, { color = it },
                    label = { Text("Colore registrato (facoltativo)") },
                    supportingText = { Text("Il valore precedente resta invariato; svuota il campo solo per rimuoverlo.") },
                    enabled = !saving && !stale,
                    modifier = Modifier.fillMaxWidth().testTag("diary_edit_color")
                )
                OutlinedTextField(notes, { notes = it }, label = { Text("Note") }, enabled = !saving && !stale, modifier = Modifier.fillMaxWidth().testTag("diary_edit_notes"))
                if (candidate == null) Text("Seleziona un tipo valido e usa numeri interi non negativi.", color = MaterialTheme.colorScheme.error)
                if (failed) Text("Modifica non salvata. Riprova senza perdere le correzioni.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            if (stale) {
                Button(onClick = onCloseDetails, modifier = Modifier.testTag("diary_edit_close_stale")) { Text("Torna al Registro") }
            } else {
                Button(enabled = !saving && candidate != null && candidate != log, onClick = {
                    if (removesMeasurement) confirmMeasurementRemoval = true else save()
                }, modifier = Modifier.testTag("diary_edit_save")) { Text(if (saving) "Salvataggio…" else "Salva") }
            }
        },
        dismissButton = { if (!stale) TextButton(onClick = onCancel, enabled = !saving) { Text("Annulla") } },
    )
    if (confirmMeasurementRemoval) {
        AlertDialog(
            onDismissRequest = { confirmMeasurementRemoval = false },
            title = { Text("Rimuovere la misura?") },
            text = { Text("La quantità o durata registrata verrà rimossa. Puoi tornare alla modifica senza salvare.") },
            confirmButton = {
                Button(onClick = { save() }, modifier = Modifier.testTag("diary_edit_confirm_removal")) { Text("Rimuovi e salva") }
            },
            dismissButton = {
                TextButton(onClick = { confirmMeasurementRemoval = false }, modifier = Modifier.testTag("diary_edit_cancel_removal")) { Text("Torna alla modifica") }
            },
        )
    }
}
