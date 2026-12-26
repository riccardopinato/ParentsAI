package com.example.data

/** Room may return tied timestamps in a different order; compare every field by row identity. */
fun sameDiarySnapshot(first: List<LogEntry>, second: List<LogEntry>): Boolean =
    first.size == second.size && first.sortedBy { it.id } == second.sortedBy { it.id }

fun canEditDiaryLog(log: LogEntry): Boolean = log.id > 0L && !log.isSleepActive &&
    !log.isAiAnalyzed && log.aiAnalysisText.isBlank() && log.aiConfidence.isBlank() &&
    log.type in setOf("FEED", "SLEEP", "DIAPER", "SOLID")

enum class DiaryLogSaveResult { SAVED, STALE_OR_DELETED, INVALID }

data class DiaryLogEdit(val kind: String, val quantity: String, val duration: String, val color: String, val notes: String) {
    private fun measurement(value: String): Int? =
        if (value.isBlank()) 0 else value.trim().toIntOrNull()?.takeIf { it >= 0 }

    fun applyTo(original: LogEntry): LogEntry? {
        if (!canEditDiaryLog(original)) return null
        val withNotes = original.copy(diaperNotes = notes)
        val knownFeed = original.feedType in setOf("BREAST", "BOTTLE")
        return when (original.type) {
            "FEED" -> when (kind) {
                "BREAST" -> withNotes.copy(feedType = kind, durationMins = measurement(duration) ?: return null,
                    quantityMl = if (!knownFeed || original.feedType == kind) original.quantityMl else 0)
                "BOTTLE" -> withNotes.copy(feedType = kind, quantityMl = measurement(quantity) ?: return null,
                    durationMins = if (!knownFeed || original.feedType == kind) original.durationMins else 0)
                else -> null
            }
            "DIAPER" -> if (kind in setOf("DRY", "WET", "DIRTY", "BOTH"))
                withNotes.copy(diaperStatus = kind, diaperColor = color) else null
            "SOLID" -> if (kind in setOf("PUREE", "PIECES", "MERENDA", "OTHER"))
                withNotes.copy(pappaType = kind, quantityMl = measurement(quantity) ?: return null) else null
            "SLEEP" -> if (original.sleepEndTime != null) withNotes
                else withNotes.copy(durationMins = measurement(duration) ?: return null)
            else -> null
        }
    }
}
