package com.example

import com.example.data.LogEntry
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/** Civil date in the caregiver's local timezone, not a rolling 24-hour window. */
internal fun diaryDayKey(timestamp: Long, zone: TimeZone): Int {
    val calendar = GregorianCalendar(zone).apply { timeInMillis = timestamp }
    return calendar.get(Calendar.YEAR) * 10000 +
        (calendar.get(Calendar.MONTH) + 1) * 100 +
        calendar.get(Calendar.DAY_OF_MONTH)
}

/** The returned list is a view of existing records; no persistence operation. */
internal fun filterDiaryEntries(
    logs: List<LogEntry>,
    type: String?,
    day: Int?,
    zone: TimeZone = TimeZone.getDefault(),
): List<LogEntry> = logs.asSequence()
    .filter { type == null || it.type == type }
    .filter { day == null || diaryDayKey(it.timestamp, zone) == day }
    .sortedWith(compareByDescending<LogEntry> { it.timestamp }.thenByDescending { it.id })
    .toList()

internal fun diaryEntryLabel(type: String): String = when (type) {
    "FEED" -> "Pappa"
    "SLEEP" -> "Nanna"
    "DIAPER" -> "Pannolino"
    "SOLID" -> "Pappe solide"
    else -> "Evento"
}

internal fun diaryEntryDescription(log: LogEntry): String = when (log.type) {
    "FEED" -> when (log.feedType) {
        "BREAST" -> if (log.durationMins > 0) "Al seno · ${log.durationMins} min" else "Al seno · durata non indicata"
        "BOTTLE" -> if (log.quantityMl > 0) "Biberon · ${log.quantityMl} ml" else "Biberon · quantità non indicata"
        else -> when {
            log.quantityMl > 0 -> "${log.quantityMl} ml"
            log.durationMins > 0 -> "${log.durationMins} min"
            else -> "Dettagli non indicati"
        }
    }
    "SLEEP" -> when {
        log.isSleepActive -> "Nanna in corso"
        log.durationMins > 0 -> "${log.durationMins} min"
        else -> "Durata non indicata"
    }
    "DIAPER" -> formatDiaperStatus(log.diaperStatus)
    "SOLID" -> {
        val category = when (log.pappaType) {
            "PUREE" -> "Purea"
            "PIECES" -> "Pezzi"
            "MERENDA" -> "Merenda"
            "OTHER" -> "Altro"
            else -> "Tipo non indicato"
        }
        // The legacy numeric field records ml/g without distinguishing the units.
        if (log.quantityMl > 0) "$category · quantità stimata ${log.quantityMl} (ml/g)"
        else "$category · quantità non indicata"
    }
    else -> "Tipo non riconosciuto"
}

internal fun formatDiaperStatus(status: String): String {
    return when (status) {
        "DRY" -> "Solo cambio asciutto"
        "WET" -> "Pipì"
        "DIRTY" -> "Feci"
        "BOTH" -> "Pipì + Feci"
        else -> "Cambio"
    }
}
