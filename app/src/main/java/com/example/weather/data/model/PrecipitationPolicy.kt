package com.example.weather.data.model

const val MEASURABLE_PRECIPITATION_MM = 0.1

enum class PrecipitationState {
    MEASURABLE,
    TRACE,
    PROBABILITY_ONLY,
    NO_PRECIPITATION,
    AMOUNT_UNKNOWN,
}

data class PrecipitationAssessment(
    val state: PrecipitationState,
    val probabilityPercent: Int?,
    val amountMm: Double?,
    val weatherCode: Int?,
) {
    val isMeasurable: Boolean
        get() = state == PrecipitationState.MEASURABLE
}

data class NormalizedPrecipitationSample(
    val weatherCode: Int?,
    val amountMm: Double?,
)

/**
 * Normalizes bad numeric input and decides when an amount overrules a condition code.
 *
 * Probability stays a separate signal. The condition code does not stay independent of
 * the amount for hours and days: a rain or snow code with 0.0 mm becomes cloudy, because
 * Open-Meteo returns such hours (ICON in Germany) and the app would otherwise show a rain
 * or snow icon above "0mm" and announce rain on a dry day. Thunder and freezing
 * drizzle/rain keep their code, as they are dangerous even without a measurable amount.
 * An unknown amount is not zero.
 */
object PrecipitationPolicy {
    fun normalizeAmount(value: Double?): Double? = when {
        value == null -> null
        !value.isFinite() -> null
        value < 0.0 -> null
        else -> value
    }

    fun normalizeSample(code: Int?, amountMm: Double?): NormalizedPrecipitationSample =
        NormalizedPrecipitationSample(
            weatherCode = code,
            amountMm = normalizeAmount(amountMm),
        )

    /** The code to show for an hour or a day: cloudy when it says rain or snow but nothing falls. */
    fun conditionCode(code: Int?, amountMm: Double?): Int? {
        val dry = normalizeAmount(amountMm) == 0.0
        val rainOrSnow = isRainCode(code) || isSnowCode(code)
        return if (dry && rainOrSnow && !isFreezingRainCode(code)) 3 else code
    }

    fun isMeasurable(amountMm: Double?, thresholdMm: Double = MEASURABLE_PRECIPITATION_MM): Boolean {
        val normalizedAmount = normalizeAmount(amountMm) ?: return false
        val effectiveThreshold = thresholdMm.coerceAtLeast(MEASURABLE_PRECIPITATION_MM)
        return normalizedAmount >= effectiveThreshold
    }

    fun assess(
        probabilityPercent: Int?,
        amountMm: Double?,
        weatherCode: Int?,
    ): PrecipitationAssessment {
        val sample = normalizeSample(weatherCode, amountMm)
        val probability = probabilityPercent?.coerceIn(0, 100)
        val state = when {
            sample.amountMm == null -> PrecipitationState.AMOUNT_UNKNOWN
            sample.amountMm >= MEASURABLE_PRECIPITATION_MM -> PrecipitationState.MEASURABLE
            sample.amountMm > 0.0 -> PrecipitationState.TRACE
            (probability ?: 0) > 0 -> PrecipitationState.PROBABILITY_ONLY
            else -> PrecipitationState.NO_PRECIPITATION
        }
        return PrecipitationAssessment(
            state = state,
            probabilityPercent = probability,
            amountMm = sample.amountMm,
            weatherCode = sample.weatherCode,
        )
    }
}

fun WeatherSnapshot.enforcePrecipitationConsistency(): WeatherSnapshot {
    val currentSample = PrecipitationPolicy.normalizeSample(current.weatherCode, current.precipitationMm)
    // conditionCode applies to hours and days only. A 15-minute amount rounds to 0.0 in genuine
    // light rain, and CurrentCondition already decides what the current code means.
    return copy(
        current = current.copy(
            weatherCode = currentSample.weatherCode,
            precipitationMm = currentSample.amountMm,
        ),
        minutely15 = minutely15.map { minute ->
            val sample = PrecipitationPolicy.normalizeSample(minute.weatherCode, minute.precipitationMm)
            minute.copy(weatherCode = sample.weatherCode, precipitationMm = sample.amountMm)
        },
        hourly = hourly.map { hour ->
            val sample = PrecipitationPolicy.normalizeSample(hour.weatherCode, hour.precipitationMm)
            hour.copy(
                weatherCode = PrecipitationPolicy.conditionCode(sample.weatherCode, sample.amountMm),
                precipitationMm = sample.amountMm,
            )
        },
        daily = daily.map { day ->
            val sample = PrecipitationPolicy.normalizeSample(day.weatherCode, day.precipitationSumMm)
            day.copy(
                weatherCode = PrecipitationPolicy.conditionCode(sample.weatherCode, sample.amountMm),
                precipitationSumMm = sample.amountMm,
            )
        },
    )
}
