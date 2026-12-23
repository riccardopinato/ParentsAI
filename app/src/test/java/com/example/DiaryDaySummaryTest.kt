package com.example

import com.example.data.LogEntry
import org.junit.Assert.*
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone

class DiaryDaySummaryTest {
    private val zone = TimeZone.getTimeZone("Europe/Rome")
    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        GregorianCalendar(zone).apply {
            clear()
            set(y, m - 1, d, h, min, 0)
        }.timeInMillis

    @Test fun emptyOrOnlyOtherDaysDoesNotInventFacts() {
        val now = at(2026, 12, 23, 12)
        val records = listOf(LogEntry(type = "FEED", timestamp = at(2026, 12, 22, 23, 59)))
        assertEquals(DiaryDaySummary(), diaryDaySummary(emptyList(), now, zone))
        assertEquals(DiaryDaySummary(), diaryDaySummary(records, now, zone))
        assertFalse(diaryDaySummary(records, now, zone).hasData)
    }

    @Test fun civilDayCountsOnlyCaregiverEventsUpToNow() {
        val now = at(2026, 12, 23, 12)
        val records = listOf(
            LogEntry(id = 1, type = "FEED", timestamp = at(2026, 12, 23), diaperNotes = "Nome privato"),
            LogEntry(id = 2, type = "DIAPER", timestamp = now),
            LogEntry(id = 3, type = "SOLID", timestamp = now),
            LogEntry(id = 4, type = "SLEEP", timestamp = now, isAiAnalyzed = true, durationMins = 999),
            LogEntry(id = 5, type = "DIAPER", timestamp = now, aiAnalysisText = "Archivio AI"),
            LogEntry(id = 6, type = "FEED", timestamp = now + 1),
            LogEntry(id = 7, type = "FEED", timestamp = at(2026, 12, 22, 23, 59)),
        )
        val result = diaryDaySummary(records, now, zone)
        assertEquals(DiaryDaySummary(feeds = 1, diapers = 1, solids = 1), result)
        assertTrue(result.hasData)
        assertFalse(result.shareText().contains("Nome privato"))
        assertFalse(result.shareText().contains("Archivio AI"))
        assertFalse(result.shareText().contains("%"))
        assertTrue(result.shareText().contains("Poppate: 1"))
    }

    @Test fun springClockChangeAndOverlappingLegacyTimersCountActualElapsedTimeOnce() {
        val a = LogEntry(id = 1, type = "SLEEP", timestamp = at(2026, 3, 28, 23, 30), sleepEndTime = at(2026, 3, 29, 5), durationMins = 999)
        val b = LogEntry(id = 2, type = "SLEEP", timestamp = at(2026, 3, 29, 4, 30), sleepEndTime = at(2026, 3, 29, 6), durationMins = 999)
        val now = at(2026, 3, 29, 12)
        val result = diaryDaySummary(listOf(b, a), now, zone)
        assertEquals(5L * 60 * 60_000, result.timerMillis)
        assertEquals(0, result.manualSleepRecords)
    }

    @Test fun autumnClockChangeUsesTwentyFiveHourCivilDay() {
        val stop = at(2026, 10, 25, 23, 59)
        val timer = LogEntry(type = "SLEEP", timestamp = at(2026, 10, 24, 22), sleepEndTime = stop, durationMins = 999)
        assertEquals(1499L * 60_000, diaryDaySummary(listOf(timer), stop, zone).timerMillis)
        assertEquals(0L, diaryDaySummary(listOf(timer), at(2026, 10, 26), zone).timerMillis)
    }

    @Test fun manualDurationsStayOnRecordedDayAndActiveTimerIsNotCountedAsCompleted() {
        val now = at(2026, 12, 23, 12)
        val oldManual = LogEntry(id = 1, type = "SLEEP", timestamp = at(2026, 12, 22, 23, 59), durationMins = 90)
        val manual = LogEntry(id = 2, type = "SLEEP", timestamp = at(2026, 12, 23, 0, 5), durationMins = 40)
        val active = LogEntry(id = 3, type = "SLEEP", timestamp = at(2026, 12, 22, 23, 50), isSleepActive = true, durationMins = 999)
        val unknown = LogEntry(id = 4, type = "SLEEP", timestamp = now, durationMins = -10)
        val result = diaryDaySummary(listOf(oldManual, manual, active, unknown), now, zone)
        assertEquals(40L, result.manualSleepMinutes)
        assertEquals(2, result.manualSleepRecords)
        assertEquals(0L, result.timerMillis)
        assertTrue(result.sleepActive)
        assertTrue(result.shareText().contains("giorno di registrazione"))
        assertTrue(result.shareText().contains("non compresa nei minuti conclusi"))
    }

    @Test fun malformedOrFutureTimerEndDoesNotInventDuration() {
        val now = at(2026, 12, 23, 12)
        val bad = LogEntry(id = 1, type = "SLEEP", timestamp = now - 60_000, sleepEndTime = now - 120_000, durationMins = 999)
        val future = LogEntry(id = 2, type = "SLEEP", timestamp = now - 60_000, sleepEndTime = now + 1, durationMins = 999)
        val short = LogEntry(id = 3, type = "SLEEP", timestamp = now - 30_000, sleepEndTime = now, durationMins = 1)
        assertFalse(diaryDaySummary(listOf(bad, future), now, zone).hasData)
        val summary = diaryDaySummary(listOf(bad, future, short), now, zone)
        assertEquals(30_000L, summary.timerMillis)
        assertTrue(summary.shareText().contains("meno di 1 min"))
    }
}
