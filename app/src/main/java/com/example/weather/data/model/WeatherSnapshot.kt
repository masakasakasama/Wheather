package com.example.weather.data.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class WeatherSnapshot(
    val location: WeatherLocation,
    val current: CurrentWeather,
    val minutely15: List<MinutelyWeather> = emptyList(),
    val hourly: List<HourlyWeather>,
    val daily: List<DailyWeather>,
    val updatedAtMillis: Long,
    val usedFallbackModel: Boolean = false,
    val forecastSource: String = "Open-Meteo",
    val timezone: String = "Asia/Tokyo",
    val airQuality: AirQuality? = null,
    val radarPrecipitation: RadarPrecipitation? = null,
    val radarNowcast: RadarNowcast? = null,
    /** Model terrain height of the forecast grid point (Open-Meteo `elevation`), metres. */
    val locationElevationM: Double? = null,
    val currentTemperatureSource: CurrentTemperatureSource = CurrentTemperatureSource(),
    val temperatureForecast: TemperatureForecastMetadata = TemperatureForecastMetadata(),
)

@Serializable
data class CurrentWeather(
    val temperatureC: Double?,
    val apparentTemperatureC: Double? = null,
    val humidityPercent: Int? = null,
    val weatherCode: Int?,
    val precipitationMm: Double?,
    val windSpeedKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val pressureHpa: Double? = null,
    val time: String?,
    val modelTemperatureC: Double? = null,
    val windGustsKmh: Double? = null,
)

@Serializable
data class MinutelyWeather(
    val time: String,
    val temperatureC: Double?,
    val precipitationProbability: Int?,
    val weatherCode: Int?,
    val precipitationMm: Double?,
)

@Serializable
data class HourlyWeather(
    val time: String,
    val temperatureC: Double?,
    val precipitationProbability: Int?,
    val weatherCode: Int?,
    val precipitationMm: Double?,
    val humidityPercent: Int? = null,
    val windSpeedKmh: Double? = null,
    val windDirectionDeg: Int? = null,
    val temperatureLowC: Double? = null,
    val temperatureHighC: Double? = null,
    val temperatureModelCount: Int = 0,
    val windGustsKmh: Double? = null,
)

@Serializable
data class DailyWeather(
    val date: String,
    val weatherCode: Int?,
    val maxTemperatureC: Double?,
    val minTemperatureC: Double?,
    val maxPrecipitationProbability: Int?,
    val precipitationSumMm: Double? = null,
    val uvIndexMax: Double? = null,
    val sunrise: String? = null,
    val sunset: String? = null,
    val maxTemperatureLowC: Double? = null,
    val maxTemperatureHighC: Double? = null,
    val minTemperatureLowC: Double? = null,
    val minTemperatureHighC: Double? = null,
    val temperatureModelCount: Int = 0,
    val windSpeedMaxKmh: Double? = null,
    val windGustsMaxKmh: Double? = null,
)

@Serializable
data class AirQuality(
    val time: String? = null,
    val europeanAqi: Int? = null,
    val usAqi: Int? = null,
    val pm10: Double? = null,
    val pm25: Double? = null,
    val nitrogenDioxide: Double? = null,
    val ozone: Double? = null,
    val hourly: List<HourlyAirQuality> = emptyList(),
)

@Serializable
data class HourlyAirQuality(
    val time: String,
    val europeanAqi: Int? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val uvIndex: Double? = null,
)

fun WeatherSnapshot.forecastZoneId(): ZoneId = zoneOrTokyo(timezone)

fun WeatherSnapshot.forecastDays(
    today: LocalDate = LocalDate.now(forecastZoneId()),
): List<DailyWeather> = daily
    .mapNotNull { day ->
        runCatching { LocalDate.parse(day.date) }.getOrNull()?.let { it to day }
    }
    .filter { (date) -> !date.isBefore(today) }
    .distinctBy { (date) -> date }
    .sortedBy { (date) -> date }
    .map { (_, day) -> day }

fun WeatherSnapshot.today(
    today: LocalDate = LocalDate.now(forecastZoneId()),
): DailyWeather? = daily.firstOrNull { it.date == today.toString() }

fun DailyWeather?.effectiveMaxProbability(dayHours: List<HourlyWeather>): Int? {
    val hourlyMax = dayHours.mapNotNull { it.precipitationProbability }.maxOrNull()
    return listOfNotNull(this?.maxPrecipitationProbability, hourlyMax).maxOrNull()
}

fun DailyWeather?.effectivePrecipitationSum(dayHours: List<HourlyWeather>): Double? {
    val hourlyValues = dayHours.mapNotNull { it.precipitationMm }
    val hourlySum = hourlyValues.takeIf { it.isNotEmpty() }?.sum()
    return listOfNotNull(this?.precipitationSumMm, hourlySum).maxOrNull()
}
