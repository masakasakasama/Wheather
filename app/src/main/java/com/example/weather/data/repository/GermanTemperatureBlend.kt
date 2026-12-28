package com.example.weather.data.repository

import com.example.weather.data.model.ModelTemperatureSeries
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** DWD's station forecast at the place, and from how many stations it was made. */
internal data class GermanTemperature(val series: ModelTemperatureSeries, val stationCount: Int)

private const val ICON_ID = "icon_seamless"
private const val ECMWF_ID = "ecmwf_ifs025"
private const val DISAGREEMENT_C = 5.0
/** What a model is assumed to be off by until measurements say otherwise. */
private const val PRIOR_ERROR_C = 0.55
/** How many samples the assumption counts for. */
private const val PRIOR_SAMPLES = 24.0
private const val MAX_BIAS_CORRECTION_C = 1.5
private const val LIVE_SHARE = 0.5
private const val MAX_LIVE_CORRECTION_C = 3.0
private const val LIVE_FADE_MILLIS = 4.0 * HOUR_MILLIS
private const val NEAREST_HOUR_WINDOW_MILLIS = 45 * 60 * 1000L

/**
 * MOSMIX and ICON (ECMWF where ICON has nothing) in a weighted mean, learned from the DWD
 * measurements and anchored to the latest one. Hours without MOSMIX go to [fallback].
 */
internal class GermanTemperatureBlend(
    private val inputs: BlendInputs,
    private val mosmix: ModelTemperatureSeries,
    private val fallback: TemperatureBlend,
) : TemperatureBlend {
    private val mosmixPoints = mosmix.byTime()
    private val icon = inputs.models.firstOrNull { it.modelId == ICON_ID }
    private val ecmwf = inputs.models.firstOrNull { it.modelId == ECMWF_ID }
    private val iconPoints = icon?.byTime().orEmpty()
    private val ecmwfPoints = ecmwf?.byTime().orEmpty()

    private val liveCorrectionC: Double? = liveCorrection()

    override val observationAnchored: Boolean get() = liveCorrectionC != null

    /** The series that the blend draws on. */
    val usedModels: List<ModelTemperatureSeries> = listOfNotNull(
        mosmix,
        icon?.takeIf { series -> series.points.any { it.temperatureC != null } }
            ?: ecmwf?.takeIf { series -> series.points.any { it.temperatureC != null } },
    )

    override fun temperatureAt(time: String, validTimeMillis: Long): BlendedTemperature? {
        val blended = blendAt(time, validTimeMillis) ?: return fallback.temperatureAt(time, validTimeMillis)
        val fade = exp(-abs(validTimeMillis - inputs.nowMillis) / LIVE_FADE_MILLIS)
        val shift = (liveCorrectionC ?: 0.0) * fade
        return blended.copy(
            valueC = blended.valueC + shift,
            lowC = blended.lowC + shift,
            highC = blended.highC + shift,
        )
    }

    /** Without the live correction. */
    private fun blendAt(time: String, validTimeMillis: Long): BlendedTemperature? {
        val station = mosmixPoints[time] ?: return null
        val leadMillis = validTimeMillis - inputs.nowMillis
        val bucket = leadBucket(leadMillis)
        val stationShare = when {
            leadMillis <= 24 * HOUR_MILLIS -> 0.5
            leadMillis <= 48 * HOUR_MILLIS -> 0.6
            else -> 0.65
        }
        val first = learned(mosmix.modelId, bucket, station, stationShare)
        val second = iconPoints[time]?.let { learned(ICON_ID, bucket, it, 1.0 - stationShare) }
            ?: ecmwfPoints[time]?.let { learned(ECMWF_ID, bucket, it, 1.0 - stationShare) }
        if (second == null || abs(first.temperatureC - second.temperatureC) > DISAGREEMENT_C) {
            return BlendedTemperature(first.temperatureC, first.temperatureC, first.temperatureC, modelCount = 1)
        }
        val value = (first.temperatureC * first.weight + second.temperatureC * second.weight) /
            (first.weight + second.weight)
        return BlendedTemperature(
            valueC = value,
            lowC = min(first.temperatureC, second.temperatureC),
            highC = max(first.temperatureC, second.temperatureC),
            modelCount = 2,
        )
    }

    /** Bias and weight from the record. A few samples change little, many samples decide. */
    private fun learned(modelId: String, bucket: String, rawC: Double, share: Double): Learned {
        val skill = inputs.accuracyState.skills.firstOrNull {
            it.verificationKey == inputs.verificationKey && it.modelId == modelId && it.leadBucket == bucket
        }
        val samples = skill?.sampleCount?.toDouble() ?: 0.0
        val error = (PRIOR_SAMPLES * PRIOR_ERROR_C + samples * (skill?.meanAbsoluteErrorC ?: 0.0)) /
            (PRIOR_SAMPLES + samples)
        val factor = ((PRIOR_ERROR_C / error) * (PRIOR_ERROR_C / error)).coerceIn(0.5, 2.0)
        val bias = ((skill?.meanBiasC ?: 0.0) * samples / (samples + PRIOR_SAMPLES))
            .coerceIn(-MAX_BIAS_CORRECTION_C, MAX_BIAS_CORRECTION_C)
        return Learned(rawC - bias, share * factor)
    }

    private fun liveCorrection(): Double? {
        val observation = inputs.observation ?: return null
        val blended = blendedNear(observation.observedAtMillis) ?: return null
        return (LIVE_SHARE * (observation.temperatureC - blended))
            .coerceIn(-MAX_LIVE_CORRECTION_C, MAX_LIVE_CORRECTION_C)
    }

    /** The blend at the measurement's time, between the hours around it. */
    private fun blendedNear(millis: Long): Double? {
        val hours = mosmix.points.mapNotNull { point ->
            val time = point.time.toEpochMillis(inputs.zone) ?: return@mapNotNull null
            val value = blendAt(point.time, time)?.valueC ?: return@mapNotNull null
            time to value
        }
        val before = hours.filter { it.first <= millis && millis - it.first < HOUR_MILLIS }.maxByOrNull { it.first }
        val after = hours.filter { it.first >= millis && it.first - millis < HOUR_MILLIS }.minByOrNull { it.first }
        if (before != null && after != null && after.first > before.first) {
            val position = (millis - before.first).toDouble() / (after.first - before.first)
            return before.second + (after.second - before.second) * position
        }
        val nearest = listOfNotNull(before, after).minByOrNull { abs(it.first - millis) }
        return nearest?.takeIf { abs(it.first - millis) <= NEAREST_HOUR_WINDOW_MILLIS }?.second
    }

    private data class Learned(val temperatureC: Double, val weight: Double)
}
