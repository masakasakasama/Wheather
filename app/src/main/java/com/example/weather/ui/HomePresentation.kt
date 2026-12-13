package com.example.weather.ui

import com.example.weather.data.model.RadarNowcastStep
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Pure display rules for the home screen. Kept free of Android/Compose types so they
 * can be unit-tested; every value shown comes from real snapshot data.
 */
internal object HomePresentation {
    private val compass16 = listOf(
        "北", "北北東", "北東", "東北東", "東", "東南東", "南東", "南南東",
        "南", "南南西", "南西", "西南西", "西", "西北西", "北西", "北北西",
    )

    /** Meteorological direction the wind blows FROM, in 16 points. */
    fun windDirectionLabel(degrees: Int?): String? {
        if (degrees == null) return null
        val normalized = ((degrees % 360) + 360) % 360
        return compass16[((normalized + 11.25) / 22.5).toInt() % 16]
    }

    /** Position of [value] inside [min]..[max] as 0..1 (0.5 when the range is empty). */
    fun rangeFraction(value: Double, min: Double, max: Double): Float {
        if (max - min < 0.01) return 0.5f
        return ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)
    }

    data class NowcastBar(val step: RadarNowcastStep, val minutes: Long)

    fun nowcastBars(steps: List<RadarNowcastStep>, nowMillis: Long): List<NowcastBar> =
        steps.filter { it.validAtMillis > nowMillis }
            .sortedBy { it.validAtMillis }
            .take(12)
            .map { step ->
                val remaining = step.validAtMillis - nowMillis
                NowcastBar(step, 1 + (remaining - 1) / 60_000L)
            }

    // Wake when the first displayed label changes, including steps off the minute grid.
    fun nextNowcastTick(bars: List<NowcastBar>): Long? = bars.minOfOrNull {
        it.step.validAtMillis - (it.minutes - 1) * 60_000L
    }

    /**
     * Bar height for a nowcast step on a log scale (0.1 → small, 80 mm/h → full), so a
     * drizzle is visible without a downpour flattening everything else.
     */
    fun nowcastBarFraction(intensityMmPerHour: Double?): Float {
        if (intensityMmPerHour == null || intensityMmPerHour < 0.1) return 0f
        val fraction = (ln(intensityMmPerHour / 0.1) / ln(80.0 / 0.1)).toFloat()
        return (0.15f + 0.85f * fraction).coerceIn(0.15f, 1f)
    }

    /** "--" when missing, blank below 10% to keep the strip readable, otherwise "40%". */
    fun hourlyProbabilityLabel(probability: Int?): String = when {
        probability == null -> "--"
        probability < 10 -> ""
        else -> "$probability%"
    }

    fun weekdayLabel(date: String): String = runCatching {
        when (LocalDate.parse(date).dayOfWeek) {
            DayOfWeek.MONDAY -> "月"
            DayOfWeek.TUESDAY -> "火"
            DayOfWeek.WEDNESDAY -> "水"
            DayOfWeek.THURSDAY -> "木"
            DayOfWeek.FRIDAY -> "金"
            DayOfWeek.SATURDAY -> "土"
            DayOfWeek.SUNDAY -> "日"
        }
    }.getOrDefault("")

    /** 0 = weekday, 1 = Saturday, 2 = Sunday. */
    fun weekendKind(date: String): Int = runCatching {
        when (LocalDate.parse(date).dayOfWeek) {
            DayOfWeek.SATURDAY -> 1
            DayOfWeek.SUNDAY -> 2
            else -> 0
        }
    }.getOrDefault(0)

    /** "2026-12-09" → "12/9". */
    fun shortDate(date: String): String = runCatching {
        val parsed = LocalDate.parse(date)
        "${parsed.monthValue}/${parsed.dayOfMonth}"
    }.getOrDefault(date.takeLast(5))

    /**
     * Municipality for the header ("渋谷区", "横浜市"). Falls back to finer, then coarser
     * address parts; null when the geocoder returned nothing usable.
     */
    fun placeLabel(locality: String?, subLocality: String?, subAdminArea: String?, adminArea: String?): String? =
        listOf(locality, subLocality, subAdminArea, adminArea)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()

    fun temperatureLabel(value: Double?): String = value?.roundToInt()?.let { "$it°" } ?: "--°"
}
