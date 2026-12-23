package com.example

import com.example.data.LogEntry
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/** Observed diary facts only; neither a target nor an assessment of the child. */
internal data class DiaryDaySummary(
    val feeds: Int = 0,
    val diapers: Int = 0,
    val solids: Int = 0,
    val timerMillis: Long = 0,
    val manualSleepRecords: Int = 0,
    val manualSleepMinutes: Long = 0,
    val sleepActive: Boolean = false,
) {
    val hasData: Boolean get() = feeds > 0 || diapers > 0 || solids > 0 ||
        timerMillis > 0 || manualSleepRecords > 0 || sleepActive

    fun lines(): List<String> = buildList {
        add("Poppate: $feeds")
        add("Cambi: $diapers")
        add("Pappe solide: $solids")
        val timerLabel = if (timerMillis in 1L..59_999L) "meno di 1 min" else "${timerMillis / 60_000L} min"
        add("Sonno da timer conclusi: $timerLabel")
        if (manualSleepRecords > 0) {
            val minutes = if (manualSleepMinutes == 0L) "durata non indicata" else "$manualSleepMinutes min indicati"
            add("Sonno registrato manualmente: $minutes (giorno di registrazione)")
        }
        if (sleepActive) add("Nanna in corso: non compresa nei minuti conclusi")
    }

    /** No name, date of birth, photos, notes or inferred wellbeing. */
    fun shareText(): String = "Riepilogo del diario\n\n" + lines().joinToString("\n")
}

/** Completed timer minutes are clipped to today's civil day, including 23/25-hour DST days.
 * Manual sleep records lack an end time: keep their declared minutes separately on their
 * recorded day, without inventing their actual interval. Overlapping legacy timers count once.
 */
internal fun diaryDaySummary(
    logs: List<LogEntry>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault(),
): DiaryDaySummary = diaryPeriodSummary(
    logs, diaryCivilDateStart(nowMs, zone, 0), diaryCivilDateStart(nowMs, zone, 1), nowMs,
)

internal fun diaryCivilDateStart(nowMs: Long, zone: TimeZone, daysOffset: Int): Long =
    GregorianCalendar(zone).apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_MONTH, daysOffset)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

/** Same observed-record rules for any half-open civil period through nowMs. */
internal fun diaryPeriodSummary(logs: List<LogEntry>, start: Long, end: Long, nowMs: Long): DiaryDaySummary {
    var feeds = 0
    var diapers = 0
    var solids = 0
    var manualRecords = 0
    var manualMinutes = 0L
    var active = false
    val intervals = mutableListOf<Pair<Long, Long>>()
    for (entry in logs) {
        // Legacy archived AI results were categorized as diary records but do
        // not attest a caregiver-recorded feeding, sleep or diaper event.
        if (entry.isAiAnalyzed || entry.aiAnalysisText.isNotBlank()) continue
        if (entry.timestamp > nowMs) continue
        val inPeriod = entry.timestamp >= start && entry.timestamp < end
        when (entry.type) {
            "FEED" -> if (inPeriod) feeds++
            "DIAPER" -> if (inPeriod) diapers++
            "SOLID" -> if (inPeriod) solids++
            "SLEEP" -> {
                val stop = entry.sleepEndTime
                if (entry.isSleepActive) {
                    active = true
                } else if (stop == null) {
                    if (inPeriod) {
                        manualRecords++
                        manualMinutes += entry.durationMins.coerceAtLeast(0).toLong()
                    }
                } else if (stop > entry.timestamp && stop <= nowMs) {
                    val from = maxOf(start, entry.timestamp)
                    val to = minOf(end, stop)
                    if (to > from) intervals.add(from to to)
                }
            }
        }
    }
    var timerMillis = 0L
    var mergedStart: Long? = null
    var mergedEnd = 0L
    for ((from, to) in intervals.sortedBy { it.first }) {
        val previous = mergedStart
        if (previous == null || from > mergedEnd) {
            if (previous != null) timerMillis += mergedEnd - previous
            mergedStart = from
            mergedEnd = to
        } else {
            mergedEnd = maxOf(mergedEnd, to)
        }
    }
    mergedStart?.let { timerMillis += mergedEnd - it }
    return DiaryDaySummary(feeds, diapers, solids, timerMillis, manualRecords, manualMinutes, active)
}
