package com.example.weather.data.repository

import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.CurrentTemperatureSource
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.ModelTemperatureSeries
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureForecastMetadata
import com.example.weather.data.model.TemperatureObservation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastAreaKey
import com.example.weather.data.model.zoneOrTokyo
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class TemperatureConsensusResult(
    val snapshot: WeatherSnapshot,
    val accuracyState: TemperatureAccuracyState,
)

private const val OUTLIER_THRESHOLD_C = 5.0
private const val LIVE_ANCHOR_MATCH_WINDOW_MILLIS = 45 * 60 * 1000L
private const val LIVE_ANCHOR_DECAY_MILLIS = 18 * HOUR_MILLIS
private const val MAX_LIVE_CORRECTION_C = 4.0

class TemperatureConsensusEngine(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    fun apply(
        base: WeatherSnapshot,
        modelForecast: MultiModelTemperatureForecast?,
        observation: TemperatureObservation?,
        previousAccuracyState: TemperatureAccuracyState,
    ): TemperatureConsensusResult {
        val context = ConsensusContext(
            nowMillis = nowMillis(),
            zone = zoneOrTokyo(base.timezone),
            verificationKey = observation?.stationId ?: base.location.forecastAreaKey(),
            accuracyState = previousAccuracyState.evaluatingPending(observation),
            observation = observation,
            models = modelForecast?.models.orEmpty(),
        )
        val hourly = consensusHourly(base.hourly, context)
        val daily = dailyWithExtremes(base.daily, hourly, context)
        val nearestHour = hourly.minByOrNull { hour ->
            val time = hour.time.toEpochMillis(context.zone) ?: Long.MAX_VALUE
            abs(time - context.nowMillis)
        }
        val current = currentWeather(base.current, nearestHour, observation)
        val source = currentSource(base, modelForecast, observation, nearestHour)
        val accuracyState = context.accuracyState.addingPending(
            forecast = modelForecast,
            verificationKey = context.verificationKey,
            zone = context.zone,
            nowMillis = context.nowMillis,
        )
        val snapshot = base.copy(
            current = current,
            hourly = hourly,
            daily = daily,
            updatedAtMillis = context.nowMillis,
            forecastSource = sourceLabel(base, modelForecast, context),
            currentTemperatureSource = source,
            temperatureForecast = metadata(modelForecast, accuracyState, context),
        )
        return TemperatureConsensusResult(snapshot, accuracyState)
    }

    private fun consensusHourly(hours: List<HourlyWeather>, context: ConsensusContext): List<HourlyWeather> =
        hours.map { hour ->
            val validTimeMillis = hour.time.toEpochMillis(context.zone) ?: return@map hour
            val consensus = consensusFor(hour.time, validTimeMillis, context) ?: return@map hour
            hour.copy(
                temperatureC = consensus.valueC,
                temperatureLowC = consensus.lowC,
                temperatureHighC = consensus.highC,
                temperatureModelCount = consensus.modelCount,
            )
        }

    /** Daily highs and lows follow the merged hours; today's also include the observed temperature. */
    private fun dailyWithExtremes(
        days: List<DailyWeather>,
        hours: List<HourlyWeather>,
        context: ConsensusContext,
    ): List<DailyWeather> {
        val today = LocalDate.now(context.zone).toString()
        return days.map { day ->
            val dayHours = hours.filter { it.time.take(10) == day.date }
            if (dayHours.isEmpty()) return@map day
            val mergedTemperatures = dayHours.mapNotNull { it.temperatureC }
            if (mergedTemperatures.isEmpty()) return@map day
            var maxTemperature = mergedTemperatures.maxOrNull()
            var minTemperature = mergedTemperatures.minOrNull()
            val observation = context.observation
            if (day.date == today && observation != null) {
                maxTemperature = maxOfNullable(maxTemperature, observation.temperatureC)
                minTemperature = minOfNullable(minTemperature, observation.temperatureC)
            }
            day.copy(
                maxTemperatureC = maxTemperature,
                minTemperatureC = minTemperature,
                maxTemperatureLowC = dayHours.mapNotNull { it.temperatureLowC }.maxOrNull(),
                maxTemperatureHighC = dayHours.mapNotNull { it.temperatureHighC }.maxOrNull(),
                minTemperatureLowC = dayHours.mapNotNull { it.temperatureLowC }.minOrNull(),
                minTemperatureHighC = dayHours.mapNotNull { it.temperatureHighC }.minOrNull(),
                temperatureModelCount = dayHours.maxOfOrNull { it.temperatureModelCount } ?: 0,
            )
        }
    }

    /** The observation if there is one, else the nearest hour. "Feels like" moves by the same amount. */
    private fun currentWeather(
        base: CurrentWeather,
        nearestHour: HourlyWeather?,
        observation: TemperatureObservation?,
    ): CurrentWeather {
        val baseTemperature = base.temperatureC
        val resolvedTemperature = observation?.temperatureC ?: nearestHour?.temperatureC ?: baseTemperature
        val apparentOffset = if (resolvedTemperature != null && baseTemperature != null) {
            resolvedTemperature - baseTemperature
        } else {
            0.0
        }
        return base.copy(
            temperatureC = resolvedTemperature,
            apparentTemperatureC = base.apparentTemperatureC?.plus(apparentOffset),
            modelTemperatureC = baseTemperature,
        )
    }

    private fun currentSource(
        base: WeatherSnapshot,
        modelForecast: MultiModelTemperatureForecast?,
        observation: TemperatureObservation?,
        nearestHour: HourlyWeather?,
    ): CurrentTemperatureSource = if (observation != null) {
        CurrentTemperatureSource(
            kind = CurrentTemperatureKind.OBSERVATION,
            provider = "気象庁アメダス",
            stationId = observation.stationId,
            stationName = observation.stationName,
            distanceKm = observation.distanceKm,
            dataTimeMillis = observation.observedAtMillis,
        )
    } else {
        CurrentTemperatureSource(
            kind = CurrentTemperatureKind.MODEL_ESTIMATE,
            provider = modelForecast?.models?.joinToString("・") { it.displayName }
                ?.takeIf { it.isNotBlank() }
                ?: "Open-Meteo",
            dataTimeMillis = modelForecast?.fetchedAtMillis ?: base.updatedAtMillis,
            modelCount = nearestHour?.temperatureModelCount?.takeIf { it > 0 }
                ?: modelForecast?.models?.size
                ?: 1,
            rangeLowC = nearestHour?.temperatureLowC,
            rangeHighC = nearestHour?.temperatureHighC,
        )
    }

    private fun sourceLabel(
        base: WeatherSnapshot,
        modelForecast: MultiModelTemperatureForecast?,
        context: ConsensusContext,
    ): String {
        val modelNames = modelForecast?.models?.map { it.displayName }.orEmpty()
        if (modelNames.isEmpty()) return base.forecastSource
        val adjustment = if (context.liveCorrections.isNotEmpty()) "・アメダス実況補正" else ""
        return "気温: ${modelNames.joinToString("・")}統合$adjustment / 天気・降水: ${base.forecastSource}"
    }

    private fun metadata(
        modelForecast: MultiModelTemperatureForecast?,
        accuracyState: TemperatureAccuracyState,
        context: ConsensusContext,
    ): TemperatureForecastMetadata {
        val relevantSkills = accuracyState.skills.filter { it.verificationKey == context.verificationKey }
        return TemperatureForecastMetadata(
            modelNames = modelForecast?.models?.map { it.displayName }.orEmpty(),
            generatedAtMillis = modelForecast?.fetchedAtMillis,
            hasAdaptiveWeights = relevantSkills.any { it.isTrusted },
            verificationSampleCount = relevantSkills.sumOf { it.sampleCount },
            observationAnchored = context.liveCorrections.isNotEmpty(),
        )
    }

    /** One hour's temperature from all models: bias-corrected, outliers dropped, better models weighted up. */
    private fun consensusFor(time: String, validTimeMillis: Long, context: ConsensusContext): ConsensusTemperature? {
        val bucket = leadBucket(validTimeMillis - context.nowMillis)
        val values = context.modelPoints.mapNotNull { (model, points) ->
            val raw = points[time] ?: return@mapNotNull null
            val skill = context.accuracyState.trustedSkill(context.verificationKey, model.modelId, bucket)
            val historicallyCorrected = if (skill != null) raw - skill.meanBiasC else raw
            val liveFactor = context.observation?.observedAtMillis?.let {
                (1.0 - abs(validTimeMillis - it).toDouble() / LIVE_ANCHOR_DECAY_MILLIS).coerceIn(0.0, 1.0)
            } ?: 0.0
            val corrected = historicallyCorrected + (context.liveCorrections[model.modelId] ?: 0.0) * liveFactor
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
        return ConsensusTemperature(
            valueC = resolved,
            lowC = inliers.minOf { it.temperatureC },
            highC = inliers.maxOf { it.temperatureC },
            modelCount = inliers.size,
        )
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

    /** What every step of one [apply] call reads. */
    private class ConsensusContext(
        val nowMillis: Long,
        val zone: ZoneId,
        val verificationKey: String,
        val accuracyState: TemperatureAccuracyState,
        val observation: TemperatureObservation?,
        models: List<ModelTemperatureSeries>,
    ) {
        val modelPoints: Map<ModelTemperatureSeries, Map<String, Double?>> = models.associateWith { series ->
            series.points.associate { it.time to it.temperatureC }
        }

        /** Per model, how far it is off from the observation right now. */
        val liveCorrections: Map<String, Double> = liveCorrections(models)

        private fun liveCorrections(models: List<ModelTemperatureSeries>): Map<String, Double> {
            if (observation == null) return emptyMap()
            return models.mapNotNull { model ->
                val nearest = model.points.mapNotNull { point ->
                    val timeMillis = point.time.toEpochMillis(zone) ?: return@mapNotNull null
                    val temperature = point.temperatureC ?: return@mapNotNull null
                    Triple(timeMillis, temperature, abs(timeMillis - observation.observedAtMillis))
                }.minByOrNull { it.third } ?: return@mapNotNull null
                if (nearest.third > LIVE_ANCHOR_MATCH_WINDOW_MILLIS) return@mapNotNull null
                val skill = accuracyState.trustedSkill(verificationKey, model.modelId, leadBucket(0))
                val correctedAtObservation = if (skill != null) nearest.second - skill.meanBiasC else nearest.second
                val correction = observation.temperatureC - correctedAtObservation
                model.modelId to correction.coerceIn(-MAX_LIVE_CORRECTION_C, MAX_LIVE_CORRECTION_C)
            }.toMap()
        }
    }

    private data class WeightedTemperature(val temperatureC: Double, val weight: Double)

    private data class ConsensusTemperature(
        val valueC: Double,
        val lowC: Double,
        val highC: Double,
        val modelCount: Int,
    )
}

private fun maxOfNullable(first: Double?, second: Double): Double = first?.let { max(it, second) } ?: second

private fun minOfNullable(first: Double?, second: Double): Double = first?.let { min(it, second) } ?: second
