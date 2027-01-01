package com.example.weather.widget

import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.MonoIcon
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.monoIcon
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LockWidgetContentTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val place = WeatherLocation("京都", 35.0, 135.8)

    private fun at(time: String) = LocalDateTime.parse("2027-01-01T$time").atZone(zone).toInstant()

    /** Two days of hours; [wet] maps an hour of today to the code of 1 mm falling in it. */
    private fun snapshot(
        updated: String = "12:00",
        wet: Map<Int, Int> = emptyMap(),
        amounts: Boolean = true,
    ): WeatherSnapshot {
        val hours = (0 until 48).map { i ->
            val wetCode = wet[i]
            HourlyWeather(
                time = LocalDateTime.parse("2027-01-01T00:00").plusHours(i.toLong()).toString(),
                temperatureC = i.toDouble() / 2,
                precipitationProbability = when (i) {
                    3 -> 90
                    20 -> 20
                    else -> 9
                },
                weatherCode = wetCode ?: 0,
                precipitationMm = if (!amounts) null else if (wetCode != null) 1.0 else 0.0,
            )
        }
        val days = listOf(
            DailyWeather("2027-01-01", 0, 9.0, 7.0, 90, sunrise = "2027-01-01T07:00", sunset = "2027-01-01T16:50"),
            DailyWeather("2027-01-02", 0, 11.0, -2.0, 20),
        )
        return WeatherSnapshot(
            place, CurrentWeather(8.2, weatherCode = 0, precipitationMm = 0.0, time = null),
            hourly = hours, daily = days, updatedAtMillis = at(updated).toEpochMilli(),
        )
    }

    private fun content(time: String, snapshot: WeatherSnapshot? = snapshot(), previous: Boolean = false) =
        lockWidgetContent(WidgetWeatherState(place, snapshot, previous, previous), at(time))

    @Test fun freshDataShowsTodayAndTheChanceForTheRestOfTheDay() {
        val shown = content("12:30")
        assertEquals(MonoIcon.CLEAR_DAY, shown.icon)
        assertEquals("8°", shown.temperature)
        assertEquals("20%", shown.tinyLine)
        assertEquals("京都", shown.place)
        assertEquals("最高9° 最低7°", shown.highLow)
        assertEquals("雨なし 20%", shown.rainLine)
        listOf("京都", "快晴", "現在8度", "降水確率20パーセント", "今日の最高9度、最低7度", "雨なし 20パーセント")
            .forEach { assertContains(shown.description, it) }
    }

    @Test fun nextRainNamesItsHourAndKind() {
        assertEquals("15時ごろ雨", content("12:30", snapshot(wet = mapOf(15 to 61))).rainLine)
        assertEquals("15時ごろ雪", content("12:30", snapshot(wet = mapOf(15 to 73))).rainLine)
        assertEquals("15時ごろ雷雨", content("12:30", snapshot(wet = mapOf(15 to 95))).rainLine)
        assertEquals("雨 --", content("12:30", snapshot(amounts = false)).rainLine)
    }

    @Test fun fromSixPmTomorrowsHighAndLowAreShown() {
        assertEquals("最高9° 最低7°", content("17:59", snapshot("17:30")).highLow)
        val evening = content("18:00", snapshot("17:30"))
        assertEquals("明日最高11° 最低-2°", evening.highLow)
        assertContains(evening.description, "明日の最高11度")
    }

    @Test fun nightFollowsSunriseAndSunsetAndFallsBackToSixToSix() {
        assertEquals(MonoIcon.CLEAR_NIGHT, content("16:50", snapshot("16:30")).icon)
        assertEquals(MonoIcon.CLEAR_NIGHT, content("06:59", snapshot("06:30")).icon)
        val noSun = snapshot("17:30").let { s -> s.copy(daily = s.daily.map { it.copy(sunrise = null, sunset = null) }) }
        assertEquals(MonoIcon.CLEAR_DAY, content("17:59", noSun).icon)
        assertEquals(MonoIcon.CLEAR_NIGHT, content("18:00", noSun).icon)
    }

    @Test fun anAgedForecastTakesThisHoursValues() {
        val shown = content("13:30", snapshot("12:00"))
        assertEquals("7°", shown.temperature) // 6.5° forecast for 13:00, not the 8.2° observed at noon.
        assertEquals("20%", shown.tinyLine)
    }

    @Test fun oldOrPreviousDataShowsItsAge() {
        val old = content("15:10", snapshot("12:00"))
        assertEquals("3時間前", old.tinyLine)
        assertEquals("3時間前", old.rainLine)
        assertContains(old.description, "3時間前に取得した予報")
        val moved = content("12:05", previous = true)
        assertEquals("5分前", moved.rainLine)
        assertEquals("前回：京都", moved.place)
    }

    @Test fun noDataAsksToOpenTheApp() {
        val shown = content("12:00", null)
        assertNull(shown.icon)
        assertEquals("--", shown.temperature)
        assertEquals("アプリを開く", shown.tinyLine)
        assertEquals("アプリを開く", shown.highLow)
        assertContains(shown.description, "アプリを開いてください")
    }

    @Test fun everyWeatherCodeFamilyHasAnIcon() {
        val expected = mapOf(
            0 to MonoIcon.CLEAR_DAY, 1 to MonoIcon.PARTLY, 2 to MonoIcon.PARTLY, 3 to MonoIcon.CLOUDY,
            45 to MonoIcon.FOG, 51 to MonoIcon.RAIN, 66 to MonoIcon.RAIN, 81 to MonoIcon.RAIN,
            75 to MonoIcon.SNOW, 86 to MonoIcon.SNOW, 95 to MonoIcon.THUNDER, 99 to MonoIcon.THUNDER,
        )
        expected.forEach { (code, icon) -> assertEquals(icon, monoIcon(code, night = false), "code $code") }
        assertEquals(MonoIcon.CLEAR_NIGHT, monoIcon(0, night = true))
        assertNull(monoIcon(null, night = false))
        assertNull(monoIcon(42, night = true))
    }
}
