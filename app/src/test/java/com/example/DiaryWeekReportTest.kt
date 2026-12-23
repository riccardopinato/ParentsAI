package com.example

import com.example.data.GrowthRecord
import com.example.data.LogEntry
import com.example.data.Milestone
import org.junit.Assert.*
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

class DiaryWeekReportTest {
    private val zone = TimeZone.getTimeZone("Europe/Rome")
    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        GregorianCalendar(zone).apply { clear(); set(y, m - 1, d, h, min, 0) }.timeInMillis

    @Test fun sevenCivilDaysClipOvernightTimersAndMergeLegacyOverlapAcrossDst() {
        val now = at(2026, 3, 29, 12)
        val start = at(2026, 3, 23)
        val logs = listOf(
            LogEntry(id = 1, type = "SLEEP", timestamp = at(2026, 3, 22, 23, 30), sleepEndTime = at(2026, 3, 23, 1), durationMins = 999),
            LogEntry(id = 2, type = "SLEEP", timestamp = at(2026, 3, 23, 0, 30), sleepEndTime = at(2026, 3, 23, 2), durationMins = 999),
            LogEntry(id = 3, type = "SLEEP", timestamp = at(2026, 3, 28, 23, 30), sleepEndTime = at(2026, 3, 29, 6), durationMins = 999),
            LogEntry(id = 4, type = "FEED", timestamp = start - 1),
            LogEntry(id = 5, type = "FEED", timestamp = start),
            LogEntry(id = 6, type = "FEED", timestamp = now),
            LogEntry(id = 7, type = "FEED", timestamp = now + 1),
        )
        val report = diaryWeekReport(logs, emptyList(), emptyList(), now, zone)
        assertEquals("23/03/2026 - 29/03/2026", report.periodLabel)
        assertEquals(2, report.diary.feeds)
        assertEquals(450L * 60_000L, report.diary.timerMillis)
        assertEquals(0, report.diary.manualSleepRecords)
    }

    @Test fun manualDurationsAreSeparateAndAiAndActiveAreNotCompletedSleep() {
        val now = at(2026, 12, 23, 12)
        val start = at(2026, 12, 17)
        val logs = listOf(
            LogEntry(id = 1, type = "SLEEP", timestamp = start, durationMins = 40, diaperNotes = "private note"),
            LogEntry(id = 2, type = "SLEEP", timestamp = start - 1, durationMins = 800),
            LogEntry(id = 3, type = "SLEEP", timestamp = start - 1, isSleepActive = true, durationMins = 999),
            LogEntry(id = 4, type = "SLEEP", timestamp = now, isAiAnalyzed = true, durationMins = 999),
            LogEntry(id = 5, type = "DIAPER", timestamp = now, aiAnalysisText = "synthetic result"),
            LogEntry(id = 6, type = "DIAPER", timestamp = now),
            LogEntry(id = 7, type = "SOLID", timestamp = now),
        )
        val report = diaryWeekReport(logs, emptyList(), emptyList(), now, zone)
        assertEquals(DiaryDaySummary(diapers = 1, solids = 1, manualSleepRecords = 1, manualSleepMinutes = 40, sleepActive = true), report.diary)
        val text = report.diary.lines().joinToString("\n")
        assertTrue(text.contains("giorno di registrazione"))
        assertTrue(text.contains("non compresa nei minuti conclusi"))
        assertFalse(text.contains("private note"))
        assertFalse(text.contains("synthetic result"))
        assertFalse(text.contains("999"))
    }

    @Test fun growthAndMilestonesUseOnlyObservedInPeriodAndValidPerFieldValues() {
        val now = at(2026, 12, 23, 12)
        val start = at(2026, 12, 17)
        val records = listOf(
            GrowthRecord(id = 1, timestamp = start - 1, weightKg = 99.0, heightCm = 99.0, headCircumferenceCm = 0.0),
            GrowthRecord(id = 2, timestamp = start, weightKg = 6.4, heightCm = 0.0, headCircumferenceCm = 0.0, note = "private growth note"),
            GrowthRecord(id = 3, timestamp = now, weightKg = Double.NaN, heightCm = 62.0, headCircumferenceCm = 0.0),
            GrowthRecord(id = 4, timestamp = now + 1, weightKg = 99.0, heightCm = 99.0, headCircumferenceCm = 0.0),
        )
        fun milestone(id: Long, timestamp: Long, ai: Boolean = false) = Milestone(id = id, title = "private milestone title", description = "private description", category = "MOTORIO", timestamp = timestamp, isAiSuggested = ai)
        val milestones = listOf(milestone(1, start - 1), milestone(2, start), milestone(3, now, true), milestone(4, now + 1))
        val report = diaryWeekReport(emptyList(), records, milestones, now, zone)
        assertEquals(6.4, report.latestWeightKg!!, 0.0)
        assertEquals(62.0, report.latestHeightCm!!, 0.0)
        assertEquals(1, report.milestonesCount)
        assertFalse(report.toString().contains("private"))
        assertTrue(report.growthLines().all { it.contains("nel periodo") })
    }

    @Test fun emptyOrInvalidRecordsDoNotInventMeasuresOrDiaryEvents() {
        val now = at(2026, 12, 23, 12)
        val invalid = GrowthRecord(timestamp = now, weightKg = 0.0, heightCm = Double.POSITIVE_INFINITY, headCircumferenceCm = 0.0)
        val report = diaryWeekReport(emptyList(), listOf(invalid), emptyList(), now, zone)
        assertFalse(report.diary.hasData)
        assertNull(report.latestWeightKg)
        assertNull(report.latestHeightCm)
        assertEquals(0, report.milestonesCount)
    }

    @Test fun todayOnlyObservationsMatchDailySummaryExactly() {
        val now = at(2026, 12, 23, 12)
        val logs = listOf(LogEntry(type = "FEED", timestamp = now), LogEntry(type = "SLEEP", timestamp = now - 60_000, sleepEndTime = now, durationMins = 1))
        assertEquals(diaryDaySummary(logs, now, zone), diaryWeekReport(logs, emptyList(), emptyList(), now, zone).diary)
    }
}
