package com.example.weather.data.repository

import com.example.weather.data.model.ModelTemperatureSeries
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureObservation
import java.time.ZoneId
import kotlin.math.abs

/** How one hour's temperature is made from the models. */
internal interface TemperatureBlend {
    /** Whether a measurement shifted the result. */
    val observationAnchored: Boolean

    fun temperatureAt(time: String, validTimeMillis: Long): BlendedTemperature?
}

/** What every blend of one refresh reads. */
internal class BlendInputs(
    val nowMillis: Long,
    val zone: ZoneId,
    val verificationKey: String,
    val accuracyState: TemperatureAccuracyState,
    val observation: TemperatureObservation?,
    val models: List<ModelTemperatureSeries>,
)

internal data class BlendedTemperature(
    val valueC: Double,
    val lowC: Double,
    val highC: Double,
    val modelCount: Int,
)

internal fun ModelTemperatureSeries.byTime(): Map<String, Double?> = points.associate { it.time to it.temperatureC }

private const val OUTLIER_THRESHOLD_C = 5.0
private const val LIVE_ANCHOR_MATCH_WINDOW_MILLIS = 45 * 60 * 1000L
private const val LIVE_ANCHOR_DECAY_MILLIS = 18 * HOUR_MILLIS
private const val MAX_LIVE_CORRECTION_C = 4.0

/** All models: bias-corrected, outliers dropped, better models weighted up. */
internal class DefaultTemperatureBlend(private val inputs: BlendInputs) : TemperatureBlend {
    private val modelPoints = inputs.models.associateWith { it.byTime() }

    /** Per model, how far it is off from the observation right now. */
    private val liveCorrections: Map<String, Double> = liveCorrections()

    override val observationAnchored: Boolean get() = liveCorrections.isNotEmpty()

    override fun temperatureAt(time: String, validTimeMillis: Long): BlendedTemperature? {
        val bucket = leadBucket(validTimeMillis - inputs.nowMillis)
        val values = modelPoints.mapNotNull { (model, points) ->
            val raw = points[time] ?: return@mapNotNull null
            val skill = inputs.accuracyState.trustedSkill(inputs.verificationKey, model.modelId, bucket)
            val historicallyCorrected = if (skill != null) raw - skill.meanBiasC else raw
            val liveFactor = inputs.observation?.observedAtMillis?.let {
                (1.0 - abs(validTimeMillis - it).toDouble() / LIVE_ANCHOR_DECAY_MILLIS).coerceIn(0.0, 1.0)
            } ?: 0.0
            val corrected = historicallyCorrected + (liveCorrections[model.modelId] ?: 0.0) * liveFactor
            val weight = if (skill != null) {
                (1.0 / (skill.meanAbsoluteErrorC * skill.meanAbsoluteErrorC + 0.25)).coerceIn(0.25, 4.0)
            } else {
                1.0
            }
            WeightedTemperature(corrected, weight)
        }
        if (values.isEmpty()) return null

        val ordinaryMedian = values.map { it.temperatureC }.sorted().let { sorted ->
            sorted[sorted.size / 2]
        }
        val inliers = values.filter { abs(it.temperatureC - ordinaryMedian) <= OUTLIER_THRESHOLD_C }
            .ifEmpty { values }
        val resolved = when {
            inliers.size == 1 -> inliers.first().temperatureC
            inliers.size == 2 -> inliers.sumOf { it.temperatureC * it.weight } / inliers.sumOf { it.weight }
            else -> weightedMedian(inliers)
        }
        return BlendedTemperature(
            valueC = resolved,
            lowC = inliers.minOf { it.temperatureC },
            highC = inliers.maxOf { it.temperatureC },
            modelCount = inliers.size,
        )
    }

    private fun liveCorrections(): Map<String, Double> {
        val observation = inputs.observation ?: return emptyMap()
        return inputs.models.mapNotNull { model ->
            val nearest = model.points.mapNotNull { point ->
                val timeMillis = point.time.toEpochMillis(inputs.zone) ?: return@mapNotNull null
                val temperature = point.temperatureC ?: return@mapNotNull null
                Triple(timeMillis, temperature, abs(timeMillis - observation.observedAtMillis))
            }.minByOrNull { it.third } ?: return@mapNotNull null
            if (nearest.third > LIVE_ANCHOR_MATCH_WINDOW_MILLIS) return@mapNotNull null
            val skill = inputs.accuracyState.trustedSkill(inputs.verificationKey, model.modelId, leadBucket(0))
            val correctedAtObservation = if (skill != null) nearest.second - skill.meanBiasC else nearest.second
            val correction = observation.temperatureC - correctedAtObservation
            model.modelId to correction.coerceIn(-MAX_LIVE_CORRECTION_C, MAX_LIVE_CORRECTION_C)
        }.toMap()
    }

    private fun weightedMedian(values: List<WeightedTemperature>): Double {
        val sorted = values.sortedBy { it.temperatureC }
        val threshold = sorted.sumOf { it.weight } / 2.0
        var accumulated = 0.0
        sorted.forEach { value ->
            accumulated += value.weight
            if (accumulated >= threshold) return value.temperatureC
        }
        return sorted.last().temperatureC
    }

    private data class WeightedTemperature(val temperatureC: Double, val weight: Double)
}
