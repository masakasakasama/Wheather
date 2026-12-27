package com.example.weather.data.api

import com.example.weather.data.model.RadarNowcast
import com.example.weather.data.model.RadarObservation
import com.example.weather.data.model.RadarPrecipitation
import com.example.weather.data.model.WeatherLocation

/** Rain radar of one weather service. */
interface RainRadar {
    fun covers(location: WeatherLocation): Boolean

    /** Latest observed frame only, for the 5-minute live reading. Null when unusable; may throw on network errors. */
    suspend fun latestObservation(location: WeatherLocation): RadarObservation?

    /**
     * Observation and nowcast stored with a forecast. Parts that fail are null; never throws except
     * cancellation, so a radar outage cannot fail the forecast.
     */
    suspend fun latestReading(location: WeatherLocation): RadarReading
}

data class RadarReading(val precipitation: RadarPrecipitation?, val nowcast: RadarNowcast?)

class RainRadars(private val radars: List<RainRadar>) {
    fun at(location: WeatherLocation): RainRadar? = radars.firstOrNull { it.covers(location) }
}
