package com.example.ui

import com.example.data.GrowthRecord

enum class ChartType { WEIGHT, HEIGHT, HEAD }

/** Zero is the existing missing-value sentinel; no clinical validity ranges are inferred. */
internal fun isRecordedGrowthValue(value: Double): Boolean =
    value.isFinite() && value > 0.0 && value.toFloat().isFinite() && value.toFloat() > 0f

internal fun growthSeries(records: List<GrowthRecord>, chart: ChartType): List<GrowthRecord> =
    records.filter { record ->
        isRecordedGrowthValue(
            when (chart) {
                ChartType.WEIGHT -> record.weightKg
                ChartType.HEIGHT -> record.heightCm
                ChartType.HEAD -> record.headCircumferenceCm
            }
        )
    }.sortedWith(compareBy<GrowthRecord> { it.timestamp }.thenBy { it.id })

internal fun growthMeasurementLabel(value: Double, unit: String): String =
    if (isRecordedGrowthValue(value)) "$value $unit" else "Non registrata"

internal data class GrowthMeasurements(val weight: Double, val height: Double, val head: Double)

private val growthDecimal = Regex("(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)")

private fun parseRecordedGrowthValue(raw: String): Double? {
    val value = raw.trim()
    if (!growthDecimal.matches(value)) return null
    return value.replace(',', '.').toDoubleOrNull()?.takeIf(::isRecordedGrowthValue)
}

/** A blank optional head is missing; invalid nonblank input must never become zero. */
internal fun parseGrowthMeasurements(weight: String, height: String, head: String): GrowthMeasurements? {
    return GrowthMeasurements(
        parseRecordedGrowthValue(weight) ?: return null,
        parseRecordedGrowthValue(height) ?: return null,
        if (head.isBlank()) 0.0 else parseRecordedGrowthValue(head) ?: return null,
    )
}
