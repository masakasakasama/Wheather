package com.example.weather.data.api

import com.example.weather.data.model.RadarObservation
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isCoveredByDwdRadar
import com.example.weather.data.model.isInJapan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RainRadarsTest {
    private class FakeRadar(private val coverage: (WeatherLocation) -> Boolean) : RainRadar {
        override fun covers(location: WeatherLocation) = coverage(location)
        override suspend fun latestObservation(location: WeatherLocation): RadarObservation? = null
        override suspend fun latestReading(location: WeatherLocation) = RadarReading(null, null)
    }

    private val jma = FakeRadar { it.isInJapan() }
    private val dwd = FakeRadar { it.isCoveredByDwdRadar() }
    private val radars = RainRadars(listOf(jma, dwd))

    @Test
    fun picksTheServiceThatCoversThePlace() {
        assertEquals(jma, radars.at(WeatherLocation("東京", 35.68, 139.69, "JP")))
        assertEquals(dwd, radars.at(WeatherLocation("Heidelberg", 49.40, 8.69, "DE")))
        assertNull(radars.at(WeatherLocation("Sydney", -33.87, 151.21, "AU")))
    }
}
