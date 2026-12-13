package com.example.weather.data.model

/** An Open-Meteo model used for the temperature consensus. */
data class TemperatureModelDefinition(
    val apiId: String,
    val displayName: String,
)

/**
 * The three models to combine for [location]: the national weather service that runs
 * the high-resolution model for that region, plus strong global models.
 * JMA is only used in Japan; Europe uses DWD ICON (ICON-D2 2 km over Germany) and
 * Météo-France; North America uses NOAA GFS/HRRR and Canada's GEM.
 */
fun temperatureModelsFor(location: WeatherLocation): List<TemperatureModelDefinition> = when {
    location.isInJapan() -> listOf(Jma, Ecmwf, Gfs)
    location.isInEurope() -> listOf(DwdIcon, Ecmwf, MeteoFrance)
    location.isInNorthAmerica() -> listOf(Gfs, Ecmwf, Gem)
    else -> listOf(Ecmwf, DwdIcon, Gfs)
}

private val Jma = TemperatureModelDefinition("jma_seamless", "気象庁")
private val Ecmwf = TemperatureModelDefinition("ecmwf_ifs025", "ECMWF")
private val Gfs = TemperatureModelDefinition("gfs_seamless", "NOAA GFS")
private val DwdIcon = TemperatureModelDefinition("icon_seamless", "ドイツ気象局ICON")
private val MeteoFrance = TemperatureModelDefinition("meteofrance_seamless", "フランス気象局")
private val Gem = TemperatureModelDefinition("gem_seamless", "カナダ気象局GEM")

private fun WeatherLocation.isInEurope(): Boolean =
    latitude in 34.0..72.0 && longitude in -25.0..45.0

private fun WeatherLocation.isInNorthAmerica(): Boolean =
    latitude in 14.0..72.0 && longitude in -170.0..-50.0
