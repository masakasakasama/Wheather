package com.example.weather.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class WeatherLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String? = null,
)

private const val DeviceLocationName = "現在地"

fun WeatherLocation.isDeviceLocation(): Boolean = name == DeviceLocationName

fun WeatherLocation.isInJapan(): Boolean {
    countryCode?.trim()?.takeIf { it.isNotEmpty() }?.let {
        return it.equals("JP", ignoreCase = true)
    }
    return isWithinJapanCoordinateFallback()
}

private fun WeatherLocation.isWithinJapanCoordinateFallback(): Boolean =
    (latitude in 30.0..34.9 && longitude in 129.0..132.6) || // Kyushu and nearby islands
        (latitude in 32.5..36.1 && longitude in 132.0..137.6) || // Shikoku and western Honshu
        (latitude in 34.0..41.8 && longitude in 135.0..142.6) || // Central and northern Honshu
        (latitude in 41.0..46.6 && longitude in 139.0..146.1) || // Hokkaido
        (latitude in 33.8..34.8 && longitude in 128.8..130.0) || // Tsushima
        (latitude in 35.5..37.0 && longitude in 132.5..134.6) || // Oki Islands
        (latitude in 24.0..30.9 && longitude in 122.5..132.6) || // Nansei Islands
        (latitude in 20.0..28.6 && longitude in 136.0..154.5) // Ogasawara and remote islands

fun WeatherLocation.identityKey(): String {
    if (isDeviceLocation()) return "device-location"
    return "${latitude.coordinateKey()},${longitude.coordinateKey()}"
}

fun WeatherLocation.forecastAreaKey(): String {
    return "${latitude.areaCoordinateKey()},${longitude.areaCoordinateKey()}"
}

fun WeatherLocation.sameSavedPlaceAs(other: WeatherLocation): Boolean = identityKey() == other.identityKey()

fun WeatherLocation.sameForecastPlaceAs(other: WeatherLocation): Boolean {
    return if (isDeviceLocation() && other.isDeviceLocation()) {
        forecastAreaKey() == other.forecastAreaKey()
    } else {
        sameSavedPlaceAs(other)
    }
}

fun List<WeatherLocation>.canonicalizedSavedLocations(): List<WeatherLocation> {
    val canonical = mutableListOf<WeatherLocation>()
    forEach { location ->
        val existingIndex = canonical.indexOfFirst { it.sameSavedPlaceAs(location) }
        if (existingIndex < 0) {
            canonical += location
        } else if (location.isDeviceLocation()) {
            // Keep the original list position, but use the newest GPS coordinates.
            canonical[existingIndex] = location
        }
    }
    return canonical
}

private fun Double.coordinateKey(): Long = kotlin.math.round(this * 10_000.0).toLong()

private fun Double.areaCoordinateKey(): Long = kotlin.math.round(this * 100.0).toLong()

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
)

@Serializable
data class NotificationSettings(
    val rainNotificationsEnabled: Boolean = true,
    val disasterNotificationsEnabled: Boolean = true,
    val rainLookAheadHours: Int = 3,
    val rainProbabilityThreshold: Int = 60,
    val rainAmountThresholdMm: Double = 0.2,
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

@Serializable
data class OpenMeteoResponse(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String? = null,
    val elevation: Double? = null,
    val current: OpenMeteoCurrent? = null,
    @SerialName("minutely_15") val minutely15: OpenMeteoMinutely15? = null,
    val hourly: OpenMeteoHourly? = null,
    val daily: OpenMeteoDaily? = null,
)

@Serializable
data class OpenMeteoCurrent(
    val time: String? = null,
    @SerialName("temperature_2m") val temperature: Double? = null,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    @SerialName("relative_humidity_2m") val humidity: Int? = null,
    @SerialName("weather_code") val weatherCode: Int? = null,
    val precipitation: Double? = null,
    @SerialName("wind_speed_10m") val windSpeed: Double? = null,
    @SerialName("wind_direction_10m") val windDirection: Int? = null,
    @SerialName("pressure_msl") val pressure: Double? = null,
)

@Serializable
data class OpenMeteoHourly(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperature: List<Double?> = emptyList(),
    @SerialName("precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    @SerialName("relative_humidity_2m") val humidity: List<Int?> = emptyList(),
    @SerialName("wind_speed_10m") val windSpeed: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m") val windDirection: List<Int?> = emptyList(),
)

@Serializable
data class OpenMeteoMinutely15(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temperature: List<Double?> = emptyList(),
    @SerialName("precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
)

@Serializable
data class OpenMeteoDaily(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val weatherCode: List<Int?> = emptyList(),
    @SerialName("temperature_2m_max") val maxTemperature: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min") val minTemperature: List<Double?> = emptyList(),
    @SerialName("precipitation_probability_max") val maxPrecipitationProbability: List<Int?> = emptyList(),
    @SerialName("precipitation_sum") val precipitationSum: List<Double?> = emptyList(),
    @SerialName("uv_index_max") val uvIndexMax: List<Double?> = emptyList(),
    val sunrise: List<String?> = emptyList(),
    val sunset: List<String?> = emptyList(),
)

@Serializable
data class OpenMeteoAirQualityResponse(
    val current: OpenMeteoAirQualityCurrent? = null,
    val hourly: OpenMeteoAirQualityHourly? = null,
)

@Serializable
data class OpenMeteoAirQualityCurrent(
    val time: String? = null,
    @SerialName("european_aqi") val europeanAqi: Int? = null,
    @SerialName("us_aqi") val usAqi: Int? = null,
    val pm10: Double? = null,
    @SerialName("pm2_5") val pm25: Double? = null,
    @SerialName("nitrogen_dioxide") val nitrogenDioxide: Double? = null,
    val ozone: Double? = null,
)

@Serializable
data class OpenMeteoAirQualityHourly(
    val time: List<String> = emptyList(),
    @SerialName("european_aqi") val europeanAqi: List<Int?> = emptyList(),
    @SerialName("pm2_5") val pm25: List<Double?> = emptyList(),
    val pm10: List<Double?> = emptyList(),
    @SerialName("uv_index") val uvIndex: List<Double?> = emptyList(),
)

@Serializable
data class GeocodingResponse(
    val results: List<GeocodingResult> = emptyList(),
)

@Serializable
data class GeocodingResult(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
    @SerialName("admin1") val admin1: String? = null,
    @SerialName("admin2") val admin2: String? = null,
)

@Serializable
data class RadarTargetTime(
    val basetime: String,
    val validtime: String,
    val elements: List<String> = emptyList(),
)

data class RadarFrame(
    val baseTime: String,
    val validTime: String,
    val tileTemplate: String,
)

@Serializable
data class RadarPrecipitation(
    val intensityLowerBoundMmPerHour: Double,
    val observedAtMillis: Long,
)

val PresetLocations = listOf(
    WeatherLocation("東京駅", 35.681236, 139.767125, countryCode = "JP"),
    WeatherLocation("東京", 35.6764, 139.6500, countryCode = "JP"),
    WeatherLocation("横浜", 35.4437, 139.6380, countryCode = "JP"),
    WeatherLocation("大阪", 34.6937, 135.5023, countryCode = "JP"),
    WeatherLocation("名古屋", 35.1815, 136.9066, countryCode = "JP"),
    WeatherLocation("福岡", 33.5902, 130.4017, countryCode = "JP"),
    WeatherLocation("札幌", 43.0618, 141.3545, countryCode = "JP"),
)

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

fun weatherIcon(code: Int?): String = when (code) {
    0 -> "☀️"
    1 -> "🌤️"
    2 -> "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    51, 53, 55, 56, 57 -> "🌦️"
    61, 63, 65, 66, 67 -> "🌧️"
    80, 81, 82 -> "🌦️"
    71, 73, 75, 77, 85, 86 -> "🌨️"
    95, 96, 99 -> "⛈️"
    else -> "🌡️"
}

fun weatherLabel(code: Int?): String = when (code) {
    0 -> "快晴"
    1, 2 -> "晴れ時々くもり"
    3 -> "くもり"
    45, 48 -> "霧"
    51, 53, 55, 56, 57 -> "霧雨"
    61, 63, 65, 66, 67 -> "雨"
    71, 73, 75, 77 -> "雪"
    80, 81, 82 -> "にわか雨"
    85, 86 -> "にわか雪"
    95, 96, 99 -> "雷雨"
    else -> "不明"
}

fun GeocodingResult.toWeatherLocation(): WeatherLocation {
    val area = listOfNotNull(admin1, country).distinct().joinToString(" / ")
    val label = if (area.isBlank()) name else "$name ($area)"
    return WeatherLocation(label, latitude, longitude, countryCode)
}
