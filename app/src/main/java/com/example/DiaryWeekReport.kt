package com.example

import com.example.data.GrowthRecord
import com.example.data.LogEntry
import com.example.data.Milestone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Seven civil days including today, through the moment of generation. */
internal data class DiaryWeekReport(
    val periodLabel: String,
    val diary: DiaryDaySummary,
    val latestWeightKg: Double?,
    val latestHeightCm: Double?,
    val milestonesCount: Int,
) {
    fun growthLines(): List<String> = listOf(
        "Ultimo peso nel periodo: ${latestWeightKg?.let { "$it kg" } ?: "non registrato"}",
        "Ultima altezza nel periodo: ${latestHeightCm?.let { "$it cm" } ?: "non registrata"}",
    )
}

internal fun diaryWeekReport(
    logs: List<LogEntry>,
    growthRecords: List<GrowthRecord>,
    milestones: List<Milestone>,
    nowMs: Long,
    zone: TimeZone = TimeZone.getDefault(),
): DiaryWeekReport {
    val start = diaryCivilDateStart(nowMs, zone, -6)
    val end = diaryCivilDateStart(nowMs, zone, 1)
    val date = SimpleDateFormat("dd/MM/yyyy", Locale.ITALY).apply { timeZone = zone }
    val recent = growthRecords.filter { it.timestamp >= start && it.timestamp <= nowMs }
    val byTime = compareBy<GrowthRecord> { it.timestamp }.thenBy { it.id }
    val weight = recent.filter { it.weightKg.isFinite() && it.weightKg > 0.0 }.maxWithOrNull(byTime)?.weightKg
    val height = recent.filter { it.heightCm.isFinite() && it.heightCm > 0.0 }.maxWithOrNull(byTime)?.heightCm
    return DiaryWeekReport(
        periodLabel = "${date.format(Date(start))} - ${date.format(Date(nowMs))}",
        diary = diaryPeriodSummary(logs, start, end, nowMs),
        latestWeightKg = weight,
        latestHeightCm = height,
        milestonesCount = milestones.count { !it.isAiSuggested && it.timestamp >= start && it.timestamp <= nowMs },
    )
}
