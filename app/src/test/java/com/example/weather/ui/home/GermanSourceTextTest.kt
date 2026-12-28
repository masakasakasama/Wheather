package com.example.weather.ui.home

import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.CurrentTemperatureSource
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class GermanSourceTextTest {
    private fun snapshot(source: CurrentTemperatureSource) = WeatherSnapshot(
        location = WeatherLocation("Heidelberg", 49.4, 8.67, "DE"),
        current = CurrentWeather(8.0, weatherCode = 3, precipitationMm = 0.0, time = null),
        hourly = emptyList(),
        daily = emptyList(),
        updatedAtMillis = 0,
        timezone = "Europe/Berlin",
        currentTemperatureSource = source,
    )

    @Test
    fun aMeasurementNamesDwdStationTimeAndDistance() {
        // hasFreshObservation reads the clock, so the report has to be a recent one.
        val observedAt = Instant.now().toEpochMilli()
        val snapshot = snapshot(
            CurrentTemperatureSource(
                kind = CurrentTemperatureKind.OBSERVATION,
                provider = "ドイツ気象局",
                stationName = "Mannheim",
                distanceKm = 9.4,
                dataTimeMillis = observedAt,
            ),
        )

        assertEquals(
            "ドイツ気象局 Mannheim ${zoneClockText(observedAt, snapshot)}観測 ・ 9.4km先",
            temperatureSourceDetail(snapshot),
        )
    }

    @Test
    fun anEstimateInGermanyNamesTheGermanConditions() {
        assertEquals(
            "予報モデル（15km以内・標高差100m以内・50分以内の観測値なし・推定値）",
            temperatureSourceDetail(snapshot(CurrentTemperatureSource())),
        )
    }
}
