package com.example.weather.data.api

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.MinutelyWeather
import com.example.weather.data.model.ModelTemperaturePoint
import com.example.weather.data.model.ModelTemperatureSeries
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.TemperatureModelDefinition
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.toPeriodStart
import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun OpenMeteoResponse.toSnapshot(location: WeatherLocation): WeatherSnapshot {
    val minutelyItems = minutely15?.time.orEmpty().mapIndexed { index, time ->
        MinutelyWeather(
            time = time,
            temperatureC = minutely15?.temperature?.getOrNull(index),
            precipitationProbability = minutely15?.precipitationProbability?.getOrNull(index),
            weatherCode = minutely15?.weatherCode?.getOrNull(index),
            precipitationMm = minutely15?.precipitation?.getOrNull(index),
        )
    }
    val hourlyItems = hourly?.time.orEmpty().mapIndexed { index, time ->
        HourlyWeather(
            time = time,
            temperatureC = hourly?.temperature?.getOrNull(index),
            precipitationProbability = hourly?.precipitationProbability?.getOrNull(index),
            weatherCode = hourly?.weatherCode?.getOrNull(index),
            precipitationMm = hourly?.precipitation?.getOrNull(index),
            humidityPercent = hourly?.humidity?.getOrNull(index),
            windSpeedKmh = hourly?.windSpeed?.getOrNull(index),
            windDirectionDeg = hourly?.windDirection?.getOrNull(index),
            windGustsKmh = hourly?.windGusts?.getOrNull(index),
        )
    }
    val dailyItems = daily?.time.orEmpty().mapIndexed { index, date ->
        DailyWeather(
            date = date,
            weatherCode = daily?.weatherCode?.getOrNull(index),
            maxTemperatureC = daily?.maxTemperature?.getOrNull(index),
            minTemperatureC = daily?.minTemperature?.getOrNull(index),
            maxPrecipitationProbability = daily?.maxPrecipitationProbability?.getOrNull(index),
            precipitationSumMm = daily?.precipitationSum?.getOrNull(index),
            uvIndexMax = daily?.uvIndexMax?.getOrNull(index),
            sunrise = daily?.sunrise?.getOrNull(index),
            sunset = daily?.sunset?.getOrNull(index),
            windSpeedMaxKmh = daily?.windSpeedMax?.getOrNull(index),
            windGustsMaxKmh = daily?.windGustsMax?.getOrNull(index),
        )
    }
    return WeatherSnapshot(
        location = location,
        locationElevationM = elevation,
        current = CurrentWeather(
            temperatureC = current?.temperature,
            apparentTemperatureC = current?.apparentTemperature,
            humidityPercent = current?.humidity,
            weatherCode = current?.weatherCode,
            precipitationMm = current?.precipitation,
            windSpeedKmh = current?.windSpeed,
            windDirectionDeg = current?.windDirection,
            pressureHpa = current?.pressure,
            time = current?.time,
            modelTemperatureC = current?.temperature,
            windGustsKmh = current?.windGusts,
        ),
        minutely15 = minutelyItems.toPeriodStart(),
        hourly = hourlyItems.toPeriodStart(),
        daily = dailyItems,
        updatedAtMillis = System.currentTimeMillis(),
        timezone = timezone ?: "Asia/Tokyo",
    ).enforcePrecipitationConsistency()
}

internal fun parseTemperatureModels(
    json: Json,
    body: String,
    definitions: List<TemperatureModelDefinition>,
): MultiModelTemperatureForecast {
    val hourly = json.parseToJsonElement(body).jsonObject["hourly"]?.jsonObject
        ?: throw IOException("Open-Meteo multi-model hourly data was missing")
    val times = hourly["time"]?.jsonArray?.map { it.jsonPrimitive.content }
        ?: throw IOException("Open-Meteo multi-model times were missing")
    val models = definitions.mapNotNull { model ->
        val values = hourly["temperature_2m_${model.apiId}"]
            ?.jsonArray
            ?.map { element -> element.jsonPrimitive.doubleOrNull }
            ?: return@mapNotNull null
        val points = times.mapIndexed { index, time ->
            ModelTemperaturePoint(time = time, temperatureC = values.getOrNull(index))
        }
        points.takeIf { items -> items.any { it.temperatureC != null } }?.let {
            ModelTemperatureSeries(model.apiId, model.displayName, it)
        }
    }
    if (models.isEmpty()) throw IOException("Open-Meteo returned no temperature models")
    return MultiModelTemperatureForecast(models, System.currentTimeMillis())
}
