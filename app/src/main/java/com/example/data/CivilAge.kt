package com.example.data

import java.util.Calendar

internal fun completedAgeMonths(birthTimestamp: Long, now: Calendar = Calendar.getInstance()): Int {
    val birth = (now.clone() as Calendar).apply { timeInMillis = birthTimestamp }
    val today = now.clone() as Calendar
    for (date in listOf(birth, today)) {
        date.set(Calendar.HOUR_OF_DAY, 0)
        date.set(Calendar.MINUTE, 0)
        date.set(Calendar.SECOND, 0)
        date.set(Calendar.MILLISECOND, 0)
    }
    val months = (today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)) * 12 +
        today.get(Calendar.MONTH) - birth.get(Calendar.MONTH)
    if (months <= 0) return 0

    birth.add(Calendar.MONTH, months)
    return if (birth.after(today)) months - 1 else months
}
