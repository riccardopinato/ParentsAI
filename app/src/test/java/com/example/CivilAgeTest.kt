package com.example

import com.example.data.completedAgeMonths
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Test

class CivilAgeTest {
    @Test
    fun countsMonthsAtTheLastDayWhenTheBirthDayDoesNotExist() {
        val birth = GregorianCalendar(2024, 0, 31, 19, 0)
        assertEquals(0, completedAgeMonths(birth.timeInMillis, GregorianCalendar(2024, 1, 28)))
        assertEquals(1, completedAgeMonths(birth.timeInMillis, GregorianCalendar(2024, 1, 29)))
        assertEquals(1, completedAgeMonths(birth.timeInMillis, GregorianCalendar(2024, 2, 30)))
        assertEquals(2, completedAgeMonths(birth.timeInMillis, GregorianCalendar(2024, 2, 31)))
    }
}
