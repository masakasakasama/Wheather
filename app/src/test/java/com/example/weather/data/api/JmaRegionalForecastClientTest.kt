package com.example.weather.data.api

import com.example.weather.data.model.WeatherLocation
import com.example.weather.ui.WeatherUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDate
import java.util.Collections

class JmaRegionalForecastClientTest {
    private val json = Json
    private val now = Instant.parse("2026-12-20T00:24:00Z").toEpochMilli()
    private val today = LocalDate.parse("2026-12-20")
    private val taito = WeatherLocation("台東区", 35.7126, 139.7804, "JP")

    @Test fun `official polygons and office crosswalk map Taito without guessing from location name`() {
        val index = assertNotNull(JmaAreaIndex.build(
            json.parseToJsonElement(fixture("tokyo-area.json")).jsonObject,
            json.parseToJsonElement(fixture("tokyo-offices.json")).jsonObject,
        ))
        assertEquals(JmaAreaKey("130010", "130000"), index.resolve(taito.copy(name = "現在地")))
        assertNull(index.resolve(WeatherLocation("東京", 35.17, 139.62, "JP")))
    }

    @Test fun `real Tokyo bulletin keeps rain or snow and the next-day wording`() = runBlocking {
        val paths = Collections.synchronizedList(mutableListOf<String>())
        val client = JmaRegionalForecastClient(json, { url -> paths.add(url); mock(url) }, { now })
        val reading = assertNotNull(client.fetch(taito))
        assertEquals("東京地方", reading.forecast.areaName)
        assertEquals("雨か雪", reading.forecast.weatherByDate[today])
        assertEquals("雪か雨　昼前　から　くもり　後　晴れ", reading.forecast.weatherByDate[today.plusDays(1)])
        assertEquals(Instant.parse("2026-12-19T23:00:00Z").toEpochMilli(), reading.forecast.issuedAtMillis)
        assertEquals(1, paths.count { it.endsWith("/forecast/data/forecast/130000.json") })
        assertTrue(paths.none { '?' in it || "35.7126" in it || "139.7804" in it })
        assertEquals(reading, client.fetch(taito))
        assertEquals(3, paths.size) // Reuse index and office forecasts within their memory TTLs.
    }

    @Test fun `a rain-only bulletin stays rain and a different forecast area is not borrowed`() {
        val rain = fixture("tokyo-20261220-0800.json").replace("雨か雪", "雨")
        val parsed = json.parseToJsonElement(rain).jsonArray
        assertEquals("雨", parseJmaForecast(parsed, "130010", now)?.weatherByDate?.get(today))
        assertNull(parseJmaForecast(parsed, "130020", now))
    }

    @Test fun `stale future and malformed bulletins do not become regional advice`() {
        val raw = fixture("tokyo-20261220-0800.json")
        assertNull(parseJmaForecast(json.parseToJsonElement(raw).jsonArray, "130010", now + 14 * 60 * 60_000))
        assertNull(parseJmaForecast(json.parseToJsonElement(raw).jsonArray, "130010", now - 3 * 60 * 60_000))
        assertNull(parseJmaForecast(json.parseToJsonElement("[{}]").jsonArray, "130010", now))
    }

    @Test fun `overseas unmapped and outage yield no forecast without substituting another office`() = runBlocking {
        var calls = 0
        val unavailable = JmaRegionalForecastClient(json, { url ->
            if (url.contains("/forecast/data/forecast/")) { calls += 1; null } else mock(url)
        }, { now })
        assertNull(unavailable.fetch(WeatherLocation("Heidelberg", 49.4, 8.67, "DE")))
        assertNull(unavailable.fetch(WeatherLocation("unmapped", 35.17, 139.62, "JP")))
        assertEquals(0, calls)
        assertNull(unavailable.fetch(taito))
        assertEquals(1, calls)
    }

    @Test fun `old city gps fixes and expired readings are not shown in foreground`() {
        val forecast = assertNotNull(parseJmaForecast(json.parseToJsonElement(fixture("tokyo-20261220-0800.json")).jsonArray, "130010", now))
        val device = taito.copy(name = "現在地")
        val state = WeatherUiState(selectedLocation = device, selectionLoaded = true,
            regionalForecast = JmaRegionalReading(device, forecast))
        assertNull(state.regionalForecastForSelected(now))
        val verified = state.copy(verifiedLocation = device)
        assertEquals(forecast, verified.regionalForecastForSelected(now))
        assertNull(verified.copy(approximate = true).regionalForecastForSelected(now))
        assertNull(verified.copy(selectedLocation = taito).regionalForecastForSelected(now))
        assertNull(verified.regionalForecastForSelected(now + 14 * 60 * 60_000))
    }

    private fun mock(url: String): String? = when {
        url.endsWith("/class10s.json") -> fixture("tokyo-area.json")
        url.endsWith("/forecast_area.json") -> fixture("tokyo-offices.json")
        url.endsWith("/130000.json") -> fixture("tokyo-20261220-0800.json")
        else -> null
    }

    private fun fixture(name: String): String = checkNotNull(javaClass.getResource("/jma-regional/$name")).readText()
}
