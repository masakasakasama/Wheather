package com.example.weather.data.repository

import com.example.weather.data.model.ModelTemperaturePoint
import com.example.weather.data.model.ModelTemperatureSeries
import com.example.weather.data.model.ModelTemperatureSkill
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.PendingTemperaturePrediction
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureObservation
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TemperatureAccuracyLedgerTest {
    private val now = Instant.parse("2026-08-01T00:00:00Z").toEpochMilli()

    private fun skill(samples: Int, lastEvaluated: Long = 0L, modelId: String = "model") =
        ModelTemperatureSkill("station", modelId, "0-24h", samples, lastEvaluatedAtMillis = lastEvaluated)

    private fun pending(validTimeMillis: Long, modelId: String = "model") =
        PendingTemperaturePrediction(
            "station", modelId, validTimeMillis, validTimeMillis - 2 * HOUR_MILLIS, "0-24h", 20.0,
        )

    @Test
    fun aSkillIsTrustedOnlyFromThreeSamples() {
        assertNull(TemperatureAccuracyState(skills = listOf(skill(2))).trustedSkill("station", "model", "0-24h"))
        assertEquals(
            skill(3),
            TemperatureAccuracyState(skills = listOf(skill(3))).trustedSkill("station", "model", "0-24h"),
        )
    }

    @Test
    fun onlyTheMostRecentlyEvaluatedSkillsAreKept() {
        val state = TemperatureAccuracyState(
            skills = (1..120).map { skill(5, lastEvaluated = it.toLong(), modelId = "old$it") },
            pendingPredictions = listOf(pending(now)),
        )

        val evaluated = state.evaluatingPending(TemperatureObservation(21.0, "station", "東京", 1.0, now))

        assertEquals(120, evaluated.skills.size)
        assertEquals("model", evaluated.skills.first().modelId)
        assertNull(evaluated.skills.firstOrNull { it.modelId == "old1" })
    }

    @Test
    fun pendingPredictionsAreCappedAtTheSoonestOnes() {
        val times = (2..801).map {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(now + it * 60_000L * 5 + HOUR_MILLIS), ZoneOffset.UTC)
                .toString()
        }
        val forecast = MultiModelTemperatureForecast(
            listOf(ModelTemperatureSeries("model", "Model", times.map { ModelTemperaturePoint(it, 20.0) })),
            now,
        )

        val state = TemperatureAccuracyState().addingPending(forecast, "station", ZoneOffset.UTC, now)

        assertEquals(700, state.pendingPredictions.size)
        assertEquals(times.first().toEpochMillis(ZoneOffset.UTC), state.pendingPredictions.first().validTimeMillis)
    }

    @Test
    fun predictionsOutsideTheRetentionWindowAreDropped() {
        val kept = pending(now - 2 * HOUR_MILLIS)
        val state = TemperatureAccuracyState(
            pendingPredictions = listOf(pending(now - 2 * HOUR_MILLIS - 1), kept, pending(now + 15 * 24 * HOUR_MILLIS)),
        )

        assertEquals(listOf(kept), state.addingPending(null, "station", ZoneOffset.UTC, now).pendingPredictions)
    }
}
