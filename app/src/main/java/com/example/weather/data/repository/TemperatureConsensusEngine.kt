package com.example.weather.data.repository

import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.CurrentTemperatureSource
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DWD_PROVIDER
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureForecastMetadata
import com.example.weather.data.model.TemperatureObservation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastAreaKey
import com.example.weather.data.model.zoneOrTokyo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class TemperatureConsensusResult(
    val snapshot: WeatherSnapshot,
    val accuracyState: TemperatureAccuracyState,
)

class TemperatureConsensusEngine(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    /**
     * @param german DWD's station forecast, which switches to the German blend.
     * @param weatherSource the label's second half when rain is not Open-Meteo's alone.
     */
    internal fun apply(
        base: WeatherSnapshot,
        modelForecast: MultiModelTemperatureForecast?,
        observation: TemperatureObservation?,
        previousAccuracyState: TemperatureAccuracyState,
        german: GermanTemperature? = null,
        weatherSource: String? = null,
    ): TemperatureConsensusResult {
        val now = nowMillis()
        val zone = zoneOrTokyo(base.timezone)
        val inputs = BlendInputs(
            nowMillis = now,
            zone = zone,
            verificationKey = observation?.stationId ?: base.location.forecastAreaKey(),
            accuracyState = previousAccuracyState.evaluatingPending(observation),
            observation = observation,
            models = modelForecast?.models.orEmpty(),
        )
        val stationForecast = german?.takeIf { it.series.points.any { point -> point.temperatureC != null } }
        val germanBlend = stationForecast?.let {
            // Hours past MOSMIX get no live correction: it has faded out long before.
            val fallback = DefaultTemperatureBlend(
                BlendInputs(now, zone, inputs.verificationKey, inputs.accuracyState, null, inputs.models),
            )
            GermanTemperatureBlend(inputs, it.series, fallback)
        }
        val blend = germanBlend ?: DefaultTemperatureBlend(inputs)
        val context = ConsensusContext(inputs, blend)
        // MOSMIX is scored against the measurements like any other model.
        val recorded = if (stationForecast == null) {
            modelForecast
        } else {
            MultiModelTemperatureForecast(
                models = inputs.models + stationForecast.series,
                fetchedAtMillis = modelForecast?.fetchedAtMillis ?: now,
            )
        }
        val shown = if (germanBlend == null) recorded else recorded?.copy(models = germanBlend.usedModels)
        val hourly = consensusHourly(base.hourly, context)
        val daily = dailyWithExtremes(base.daily, hourly, context)
        val nearestHour = hourly.minByOrNull { hour ->
            val time = hour.time.toEpochMillis(context.zone) ?: Long.MAX_VALUE
            abs(time - context.nowMillis)
        }
        val current = currentWeather(base.current, nearestHour, observation)
        val source = currentSource(base, shown, observation, nearestHour)
        val accuracyState = context.accuracyState.addingPending(
            forecast = recorded,
            verificationKey = context.verificationKey,
            zone = context.zone,
            nowMillis = context.nowMillis,
        )
        val snapshot = base.copy(
            current = current,
            hourly = hourly,
            daily = daily,
            updatedAtMillis = context.nowMillis,
            forecastSource = if (germanBlend == null) {
                sourceLabel(base, modelForecast, context, weatherSource)
            } else {
                germanSourceLabel(base, germanBlend, stationForecast.stationCount, weatherSource)
            },
            currentTemperatureSource = source,
            temperatureForecast = metadata(shown, accuracyState, context),
        )
        return TemperatureConsensusResult(snapshot, accuracyState)
    }

    private fun consensusHourly(hours: List<HourlyWeather>, context: ConsensusContext): List<HourlyWeather> =
        hours.map { hour ->
            val validTimeMillis = hour.time.toEpochMillis(context.zone) ?: return@map hour
            val consensus = context.blend.temperatureAt(hour.time, validTimeMillis) ?: return@map hour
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
        val today = Instant.ofEpochMilli(context.nowMillis).atZone(context.zone).toLocalDate().toString()
        return days.map { day ->
            val dayHours = hours.filter { it.time.take(10) == day.date }
            if (dayHours.isEmpty()) return@map day
            val mergedTemperatures = dayHours.mapNotNull { it.temperatureC }
            if (mergedTemperatures.isEmpty()) return@map day
            var maxTemperature = mergedTemperatures.maxOrNull()
            var minTemperature = mergedTemperatures.minOrNull()
            val observation = context.observation
            if (day.date == today && observation != null) {
                maxTemperature = maxOfNullable(maxTemperature, observation.measuredC)
                minTemperature = minOfNullable(minTemperature, observation.measuredC)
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
        val resolvedTemperature = observation?.measuredC ?: nearestHour?.temperatureC ?: baseTemperature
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
            provider = observation.provider,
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
        weatherSource: String?,
    ): String {
        val modelNames = modelForecast?.models?.map { it.displayName }.orEmpty()
        if (modelNames.isEmpty()) {
            return if (weatherSource == null) base.forecastSource else "気温: ${base.forecastSource} / $weatherSource"
        }
        val adjustment = when {
            !context.blend.observationAnchored -> ""
            context.observation?.provider == DWD_PROVIDER -> "・実測補正"
            else -> "・アメダス実況補正"
        }
        return "気温: ${modelNames.joinToString("・")}統合$adjustment / " +
            (weatherSource ?: "天気・降水: ${base.forecastSource}")
    }

    private fun germanSourceLabel(
        base: WeatherSnapshot,
        blend: GermanTemperatureBlend,
        stationCount: Int,
        weatherSource: String?,
    ): String {
        val partner = blend.usedModels.getOrNull(1)?.let {
            if (it.modelId == "icon_seamless") "・ICON統合" else "・ECMWF統合"
        }.orEmpty()
        val adjustment = if (blend.observationAnchored) "・実測補正" else ""
        return "気温: ドイツ気象局 地点予報（MOSMIX ${stationCount}地点）$partner$adjustment / " +
            (weatherSource ?: "天気・降水: ${base.forecastSource}")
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
            observationAnchored = context.blend.observationAnchored,
        )
    }

    /** What every step of one [apply] call reads. */
    private class ConsensusContext(inputs: BlendInputs, val blend: TemperatureBlend) {
        val nowMillis: Long = inputs.nowMillis
        val zone: ZoneId = inputs.zone
        val verificationKey: String = inputs.verificationKey
        val accuracyState: TemperatureAccuracyState = inputs.accuracyState
        val observation: TemperatureObservation? = inputs.observation
    }
}

private fun maxOfNullable(first: Double?, second: Double): Double = first?.let { max(it, second) } ?: second

private fun minOfNullable(first: Double?, second: Double): Double = first?.let { min(it, second) } ?: second
