package com.example

import com.example.data.LogEntry
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryHistoryTest {
    private val zone = TimeZone.getTimeZone("Europe/Rome")

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun filtersUseCivilDayIncludingDstBoundaryAndKeepUnknownInAllEvents() {
        val before = LogEntry(id = 1, type = "FEED", timestamp = epoch(2026, 3, 28, 23, 59))
        val breakfast = LogEntry(id = 2, type = "FEED", timestamp = epoch(2026, 3, 29, 0, 0))
        val sleep = LogEntry(id = 3, type = "SLEEP", timestamp = epoch(2026, 3, 29, 23, 59))
        val after = LogEntry(id = 4, type = "FEED", timestamp = epoch(2026, 3, 30, 0, 0))
        val legacy = LogEntry(id = 5, type = "UNKNOWN", timestamp = breakfast.timestamp)
        val source = listOf(legacy, before, sleep, after, breakfast)

        assertEquals(listOf(sleep, legacy, breakfast), filterDiaryEntries(source, null, 20260329, zone))
        assertEquals(listOf(breakfast), filterDiaryEntries(source, "FEED", 20260329, zone))
        assertEquals(listOf(after, breakfast, before), filterDiaryEntries(source, "FEED", null, zone))
        assertEquals(source.toSet(), filterDiaryEntries(source, null, null, zone).toSet())
        assertTrue(filterDiaryEntries(source, "SOLID", 20260329, zone).isEmpty())
    }

    @Test
    fun sameInstantUsesSelectedTimeZone() {
        val instant = epoch(2026, 1, 2, 0, 30)
        assertEquals(20260102, diaryDayKey(instant, zone))
        assertEquals(20260101, diaryDayKey(instant, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun rowAndDetailTextDoesNotMislabelBreastfeedingOrSolids() {
        assertEquals("Pappe solide", diaryEntryLabel("SOLID"))
        assertEquals("Evento", diaryEntryLabel("UNKNOWN"))
        assertEquals("Al seno · 12 min", diaryEntryDescription(
            LogEntry(type = "FEED", timestamp = 0, feedType = "BREAST", durationMins = 12)))
        assertEquals("Biberon · 90 ml", diaryEntryDescription(
            LogEntry(type = "FEED", timestamp = 0, feedType = "BOTTLE", quantityMl = 90)))
        assertEquals("Purea · quantità stimata 40 (ml/g)", diaryEntryDescription(
            LogEntry(type = "SOLID", timestamp = 0, pappaType = "PUREE", quantityMl = 40)))
        assertEquals("Nanna in corso", diaryEntryDescription(
            LogEntry(type = "SLEEP", timestamp = 0, isSleepActive = true)))
        assertEquals("Durata non indicata", diaryEntryDescription(
            LogEntry(type = "SLEEP", timestamp = 0)))
        assertEquals("Tipo non riconosciuto", diaryEntryDescription(
            LogEntry(type = "UNKNOWN", timestamp = 0)))
    }
}
