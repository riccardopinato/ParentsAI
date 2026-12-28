package com.example

import com.example.data.GrowthRecord
import com.example.ui.ChartType
import com.example.ui.growthSeries
import com.example.ui.growthMeasurementLabel
import com.example.ui.parseGrowthMeasurements
import org.junit.Assert.*
import org.junit.Test

class GrowthMeasurementsTest {
    private fun record(id: Long, timestamp: Long, head: Double, weight: Double = 5.0) =
        GrowthRecord(id, timestamp, weight, 60.0, head)

    @Test fun missingOrCorruptHeadNeverBecomesMeasuredAndOtherSeriesKeepTheirRows() {
        val records = listOf(
            record(4, 20, 38.0), record(2, 10, 36.0), record(3, 10, 37.0),
            record(5, 30, 0.0), record(6, 40, -1.0), record(7, 50, Double.NaN),
            record(8, 60, Double.POSITIVE_INFINITY), record(9, 70, Double.MAX_VALUE),
        )
        assertEquals(listOf(2L, 3L, 4L), growthSeries(records, ChartType.HEAD).map { it.id })
        assertEquals(38.0, growthSeries(records, ChartType.HEAD).last().headCircumferenceCm, 0.0)
        assertEquals(8, growthSeries(records, ChartType.WEIGHT).size)
        assertEquals(8, growthSeries(records, ChartType.HEIGHT).size)
        assertEquals("Non registrata", growthMeasurementLabel(0.0, "cm"))
        assertEquals("Non registrata", growthMeasurementLabel(Double.NaN, "cm"))
        assertEquals("38.0 cm", growthMeasurementLabel(38.0, "cm"))
        assertTrue(growthSeries(listOf(record(1, 0, 0.0)), ChartType.HEAD).isEmpty())
    }

    @Test fun acceptsItalianDecimalAndKeepsBlankOptionalValueDistinctFromInvalidInput() {
        val measured = requireNotNull(parseGrowthMeasurements(" 5,25 ", "61.5", "39,2"))
        assertEquals(5.25, measured.weight, 0.0)
        assertEquals(61.5, measured.height, 0.0)
        assertEquals(39.2, measured.head, 0.0)
        assertEquals(0.0, requireNotNull(parseGrowthMeasurements("5", "60", "")).head, 0.0)
        for (invalid in listOf("0", "-2", "NaN", "Infinity", "1e2", "3,4.5", "abc", "9".repeat(400))) {
            assertNull(parseGrowthMeasurements(invalid, "60", ""))
            assertNull(parseGrowthMeasurements("5", invalid, ""))
            assertNull(parseGrowthMeasurements("5", "60", invalid))
        }
    }
}
