package com.example.weather.data.model

/** JMA values first; Best Match fills the gaps and supplies the 15-minute steps and the days beyond JMA's. */
internal fun mergeJapanForecast(jma: WeatherSnapshot, bestMatch: WeatherSnapshot?): WeatherSnapshot {
    val fallback = bestMatch ?: return jma
    return jma.copy(
        current = jma.current.filledFrom(fallback.current),
        minutely15 = fallback.minutely15.ifEmpty { jma.minutely15 },
        hourly = mergeByKey(jma.hourly, fallback.hourly, { it.time }) { filledFrom(it) },
        daily = mergeByKey(jma.daily, fallback.daily, { it.date }) { filledFrom(it) },
        updatedAtMillis = maxOf(jma.updatedAtMillis, fallback.updatedAtMillis),
        timezone = jma.timezone.ifBlank { fallback.timezone },
    ).enforcePrecipitationConsistency()
}

/** Every key of either list, sorted. A [primary] item wins and takes its missing values from [secondary]. */
private fun <T> mergeByKey(
    primary: List<T>,
    secondary: List<T>,
    key: (T) -> String,
    fill: T.(T) -> T,
): List<T> {
    val primaryByKey = primary.associateBy(key)
    val secondaryByKey = secondary.associateBy(key)
    return (primaryByKey.keys + secondaryByKey.keys).sorted().map { itemKey ->
        val first = primaryByKey[itemKey]
        val second = secondaryByKey[itemKey]
        if (first == null) {
            secondaryByKey.getValue(itemKey)
        } else {
            second?.let { first.fill(it) } ?: first
        }
    }
}

private fun CurrentWeather.filledFrom(other: CurrentWeather) = copy(
    temperatureC = temperatureC ?: other.temperatureC,
    apparentTemperatureC = apparentTemperatureC ?: other.apparentTemperatureC,
    humidityPercent = humidityPercent ?: other.humidityPercent,
    weatherCode = weatherCode ?: other.weatherCode,
    precipitationMm = precipitationMm ?: other.precipitationMm,
    windSpeedKmh = windSpeedKmh ?: other.windSpeedKmh,
    windDirectionDeg = windDirectionDeg ?: other.windDirectionDeg,
    pressureHpa = pressureHpa ?: other.pressureHpa,
    time = time ?: other.time,
    modelTemperatureC = modelTemperatureC ?: other.modelTemperatureC,
    windGustsKmh = windGustsKmh ?: other.windGustsKmh,
)

private fun HourlyWeather.filledFrom(other: HourlyWeather) = copy(
    temperatureC = temperatureC ?: other.temperatureC,
    precipitationProbability = precipitationProbability ?: other.precipitationProbability,
    weatherCode = weatherCode ?: other.weatherCode,
    precipitationMm = precipitationMm ?: other.precipitationMm,
    humidityPercent = humidityPercent ?: other.humidityPercent,
    windSpeedKmh = windSpeedKmh ?: other.windSpeedKmh,
    windDirectionDeg = windDirectionDeg ?: other.windDirectionDeg,
    windGustsKmh = windGustsKmh ?: other.windGustsKmh,
)

private fun DailyWeather.filledFrom(other: DailyWeather) = copy(
    weatherCode = weatherCode ?: other.weatherCode,
    maxTemperatureC = maxTemperatureC ?: other.maxTemperatureC,
    minTemperatureC = minTemperatureC ?: other.minTemperatureC,
    maxPrecipitationProbability = maxPrecipitationProbability ?: other.maxPrecipitationProbability,
    precipitationSumMm = precipitationSumMm ?: other.precipitationSumMm,
    uvIndexMax = uvIndexMax ?: other.uvIndexMax,
    sunrise = sunrise ?: other.sunrise,
    sunset = sunset ?: other.sunset,
    windSpeedMaxKmh = windSpeedMaxKmh ?: other.windSpeedMaxKmh,
    windGustsMaxKmh = windGustsMaxKmh ?: other.windGustsMaxKmh,
)
