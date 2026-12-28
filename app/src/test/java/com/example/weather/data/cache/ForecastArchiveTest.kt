package com.example.weather.data.cache

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class ForecastArchiveTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val now = LocalDateTime.parse("2026-12-20T09:24").atZone(zone).toInstant().toEpochMilli()
    private val minute = 60_000L
    private val day = 24 * 60 * minute
    private val tokyo = WeatherLocation("東京", 35.69, 139.69, "JP")
    private val osaka = WeatherLocation("大阪", 34.69, 135.50, "JP")
    private val device = WeatherLocation("現在地", 35.00, 139.00, "JP")
    private val directory: File = Files.createTempDirectory("forecasts").toFile()
    private val archive = ForecastArchive(directory, Json)

    @AfterTest
    fun cleanUp() {
        directory.deleteRecursively()
    }

    private suspend fun ForecastArchive.at(location: WeatherLocation) = latestFor(location, now)

    @Test
    fun survivesANewInstanceOnTheSameDirectory() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now - minute))

        assertEquals(snapshot(tokyo, now - minute), ForecastArchive(directory, Json).at(tokyo))
    }

    @Test
    fun aNewerForecastIsNeverReplacedByAnOlderOne() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now - 3 * minute))
        archive.remember(snapshot(osaka, now - 2 * minute))
        archive.remember(snapshot(tokyo, now - minute))
        archive.remember(snapshot(tokyo, now - 5 * minute))

        assertEquals(now - minute, archive.at(tokyo)?.updatedAtMillis)
        assertEquals(now - minute, ForecastArchive(directory, Json).at(tokyo)?.updatedAtMillis)
        assertEquals(now - 2 * minute, archive.at(osaka)?.updatedAtMillis)
    }

    @Test
    fun theThirteenthPlaceDropsTheOldestOne() = runBlocking<Unit> {
        val places = (0 until 13).map { WeatherLocation("地点$it", 30.0 + it, 139.0) }
        // Saved newest first, so it is the age that counts and not the order of saving.
        places.reversed().forEachIndexed { index, place -> archive.remember(snapshot(place, now - index * minute)) }

        val restored = ForecastArchive(directory, Json)
        assertNull(archive.at(places.first()))
        assertNull(restored.at(places.first()))
        places.drop(1).forEach { assertNotNull(restored.at(it), it.name) }
    }

    @Test
    fun aPinnedPlaceIsNeverServedForAnotherOne() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now))

        assertNull(archive.at(osaka))
        // Even a few hundred metres away is another saved place.
        assertNull(archive.at(tokyo.copy(latitude = 35.693)))
    }

    @Test
    fun theDeviceForecastIsServedWithin20KmOnly() = runBlocking<Unit> {
        archive.remember(snapshot(device, now))

        assertEquals(device, archive.at(device.copy(latitude = 35.17))?.location) // about 19 km
        assertNull(archive.at(device.copy(latitude = 35.19))) // about 21 km
        assertNull(archive.at(WeatherLocation("同じ座標の固定地点", 35.00, 139.00)))
    }

    @Test
    fun aForecastOlderThanThreeDaysIsNotShown() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now - 3 * day))
        archive.remember(snapshot(osaka, now - 3 * day - minute))

        assertNotNull(archive.at(tokyo))
        assertNull(archive.at(osaka))
    }

    @Test
    fun aForecastEndingBeforeTheCurrentHourIsNotShown() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now - minute, hours = listOf("2026-12-20T08:00")))
        archive.remember(snapshot(osaka, now - minute, hours = listOf("2026-12-20T09:00")))

        assertNull(archive.at(tokyo))
        assertNotNull(archive.at(osaka))
    }

    @Test
    fun aBrokenFileGivesNothingAndIsDeleted() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now))
        val file = directory.listFiles()!!.single()
        file.writeText("{broken")

        assertNull(ForecastArchive(directory, Json).at(tokyo))
        assertFalse(file.exists())
    }

    @Test
    fun anUnusableDirectoryIsNotAnError() = runBlocking<Unit> {
        val occupied = File(directory, "file").apply { writeText("") }
        val unusable = ForecastArchive(occupied, Json)

        unusable.remember(snapshot(tokyo, now))
        unusable.retainOnly(emptyList())
        assertNull(unusable.at(osaka))
    }

    @Test
    fun deletedPlacesAreForgotten() = runBlocking<Unit> {
        archive.remember(snapshot(tokyo, now))
        archive.remember(snapshot(osaka, now))
        archive.remember(snapshot(device, now))

        archive.retainOnly(listOf(osaka, device.copy(latitude = 36.0)))

        assertNull(archive.at(tokyo))
        assertNull(ForecastArchive(directory, Json).at(tokyo))
        assertNotNull(archive.at(osaka))
        assertNotNull(archive.at(device))
    }

    private fun snapshot(
        location: WeatherLocation,
        updatedAt: Long,
        hours: List<String> = listOf("2026-12-20T09:00", "2026-12-20T10:00"),
    ) = WeatherSnapshot(
        location = location,
        current = CurrentWeather(1.0, weatherCode = 0, precipitationMm = 0.0, time = Instant.EPOCH.toString()),
        hourly = hours.map { HourlyWeather(it, 1.0, 10, 0, 0.0) },
        daily = emptyList(),
        updatedAtMillis = updatedAt,
    )
}
