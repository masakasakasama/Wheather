package com.example.weather.data.repository

import com.example.weather.data.model.ModelTemperatureSkill
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.PendingTemperaturePrediction
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureObservation
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

// The record of how well each model's temperature forecasts came true, per place and lead time.

internal const val HOUR_MILLIS = 60 * 60 * 1000L

private const val MIN_SKILL_SAMPLES = 3
private const val MIN_FORECAST_LEAD_MILLIS = HOUR_MILLIS
private const val OBSERVATION_MATCH_WINDOW_MILLIS = 12 * 60 * 1000L
private const val PENDING_RETENTION_PAST_MILLIS = 2 * HOUR_MILLIS
private const val PENDING_RETENTION_FUTURE_MILLIS = 14 * 24 * HOUR_MILLIS
private const val LONG_RANGE_SAMPLE_HOURS = 6
private const val MAX_PENDING_RECORDS = 700
private const val MAX_SKILL_RECORDS = 120

internal fun leadBucket(leadMillis: Long): String = when {
    leadMillis <= 24 * HOUR_MILLIS -> "0-24h"
    leadMillis <= 72 * HOUR_MILLIS -> "24-72h"
    else -> "72h+"
}

internal fun String.toEpochMillis(zone: ZoneId): Long? = runCatching {
    LocalDateTime.parse(this).atZone(zone).toInstant().toEpochMilli()
}.getOrNull()

/** Whether a skill record has enough samples to be acted on. */
internal val ModelTemperatureSkill.isTrusted: Boolean get() = sampleCount >= MIN_SKILL_SAMPLES

/** Null until enough predictions have been verified. */
internal fun TemperatureAccuracyState.trustedSkill(
    verificationKey: String,
    modelId: String,
    leadBucket: String,
): ModelTemperatureSkill? = skills.firstOrNull {
    it.verificationKey == verificationKey && it.modelId == modelId && it.leadBucket == leadBucket
}?.takeIf { it.isTrusted }

/** Scores the pending predictions that [observation] verifies and removes them. */
internal fun TemperatureAccuracyState.evaluatingPending(
    observation: TemperatureObservation?,
): TemperatureAccuracyState {
    if (observation == null) return this
    val matching = pendingPredictions.filter { prediction ->
        prediction.verificationKey == observation.stationId &&
            abs(prediction.validTimeMillis - observation.observedAtMillis) <= OBSERVATION_MATCH_WINDOW_MILLIS &&
            prediction.issuedAtMillis <= prediction.validTimeMillis - MIN_FORECAST_LEAD_MILLIS
    }
    if (matching.isEmpty()) return this

    val updatedSkills = skills.toMutableList()
    matching.forEach { prediction ->
        val error = prediction.temperatureC - observation.temperatureC
        val index = updatedSkills.indexOfFirst {
            it.verificationKey == prediction.verificationKey &&
                it.modelId == prediction.modelId &&
                it.leadBucket == prediction.leadBucket
        }
        val old = updatedSkills.getOrNull(index)
        val alpha = if (old == null || old.sampleCount < 30) {
            1.0 / ((old?.sampleCount ?: 0) + 1.0)
        } else {
            0.05
        }
        val updated = ModelTemperatureSkill(
            verificationKey = prediction.verificationKey,
            modelId = prediction.modelId,
            leadBucket = prediction.leadBucket,
            sampleCount = min((old?.sampleCount ?: 0) + 1, 200),
            meanAbsoluteErrorC = blend(old?.meanAbsoluteErrorC, abs(error), alpha),
            meanBiasC = blend(old?.meanBiasC, error, alpha),
            lastEvaluatedAtMillis = observation.observedAtMillis,
        )
        if (index >= 0) updatedSkills[index] = updated else updatedSkills += updated
    }
    val matchedKeys = matching.map { it.identityKey() }.toSet()
    return copy(
        skills = updatedSkills.sortedByDescending { it.lastEvaluatedAtMillis }.take(MAX_SKILL_RECORDS),
        pendingPredictions = pendingPredictions.filterNot { it.identityKey() in matchedKeys },
    )
}

/** Drops predictions outside the retention window and remembers the new ones of [forecast]. */
internal fun TemperatureAccuracyState.addingPending(
    forecast: MultiModelTemperatureForecast?,
    verificationKey: String,
    zone: ZoneId,
    nowMillis: Long,
): TemperatureAccuracyState {
    val retained = pendingPredictions.filter {
        it.validTimeMillis >= nowMillis - PENDING_RETENTION_PAST_MILLIS &&
            it.validTimeMillis <= nowMillis + PENDING_RETENTION_FUTURE_MILLIS
    }.toMutableList()
    if (forecast == null) return copy(pendingPredictions = retained)

    val existing = retained.map { it.identityKey() }.toMutableSet()
    forecast.models.forEach { model ->
        model.points.forEach pointLoop@{ point ->
            val validTime = point.time.toEpochMillis(zone) ?: return@pointLoop
            val temperature = point.temperatureC ?: return@pointLoop
            if (validTime !in (nowMillis + MIN_FORECAST_LEAD_MILLIS)..(nowMillis + PENDING_RETENTION_FUTURE_MILLIS)) {
                return@pointLoop
            }
            val leadMillis = validTime - nowMillis
            if (leadMillis > 72 * HOUR_MILLIS && LocalDateTime.parse(point.time).hour % LONG_RANGE_SAMPLE_HOURS != 0) {
                return@pointLoop
            }
            val prediction = PendingTemperaturePrediction(
                verificationKey = verificationKey,
                modelId = model.modelId,
                validTimeMillis = validTime,
                issuedAtMillis = nowMillis,
                leadBucket = leadBucket(leadMillis),
                temperatureC = temperature,
            )
            if (existing.add(prediction.identityKey())) retained += prediction
        }
    }
    return copy(pendingPredictions = retained.sortedBy { it.validTimeMillis }.take(MAX_PENDING_RECORDS))
}

private fun PendingTemperaturePrediction.identityKey(): String =
    "$verificationKey|$modelId|$validTimeMillis|$leadBucket"

private fun blend(old: Double?, value: Double, alpha: Double): Double =
    if (old == null) value else old * (1.0 - alpha) + value * alpha
