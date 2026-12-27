package com.example.weather.notification

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.RadarNowcast
import com.example.weather.data.model.RadarNowcastStep
import com.example.weather.data.model.RadarPrecipitation
import com.example.weather.data.model.TyphoonSummary
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastAreaKey
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherAlertsTest {
    private val location = WeatherLocation("東京 (日本)", 35.69, 139.69, "JP")
    private val area = location.forecastAreaKey()
    private val now = epoch("2026-12-20T09:10")
    private val settings = NotificationSettings(
        rainLookAheadHours = 3,
        rainProbabilityThreshold = 60,
        rainAmountThresholdMm = 1.0,
    )

    @Test
    fun radarRainComesBeforeEverythingElse() {
        val snapshot = snapshot(
            hours = listOf(hour(amount = 3.0)),
            radar = RadarPrecipitation(5.0, now),
            nowcast = nowcast(epoch("2026-12-20T09:20"), 8.0),
        )

        assertEquals(
            WeatherAlert("$area:radar:$now:5.0", "雨", "東京周辺のレーダー雨量 5.0mm/h以上"),
            rainAlert(snapshot, settings, now),
        )
    }

    @Test
    fun nowcastAboveTheThresholdIsAnnouncedOncePerHalfHour() {
        val onset = epoch("2026-12-20T09:20")
        val alert = rainAlert(snapshot(nowcast = nowcast(onset, 2.0)), settings, now)

        assertEquals(
            WeatherAlert(
                "$area:nowcast:${onset / (30 * 60 * 1000L)}",
                "9:20ごろ雨が降り出す見込み",
                "東京 弱い雨（気象庁ナウキャスト 2.0mm/h以上）",
            ),
            alert,
        )
        val shifted = rainAlert(snapshot(nowcast = nowcast(epoch("2026-12-20T09:25"), 2.0)), settings, now)
        assertEquals(alert?.signature, shifted?.signature)
    }

    @Test
    fun nowcastBelowTheThresholdLeavesItToTheHourlyForecast() {
        val weak = nowcast(epoch("2026-12-20T09:20"), 0.5)

        assertNull(rainAlert(snapshot(nowcast = weak), settings, now))
        assertEquals(
            "雨の予報があります",
            rainAlert(snapshot(hours = listOf(hour(amount = 1.5)), nowcast = weak), settings, now)?.title,
        )
    }

    @Test
    fun hourlyRainByAmount() {
        assertEquals(
            WeatherAlert(
                "$area:2026-12-20T10:00:MEASURABLE:30:1.5",
                "雨の予報があります",
                "12/20 AM 10時 降水確率 30% / 予想雨量 1.5mm",
            ),
            rainAlert(snapshot(listOf(hour(probability = 30, amount = 1.5))), settings, now),
        )
    }

    @Test
    fun hourlyRainByProbability() {
        val alert = rainAlert(snapshot(listOf(hour(probability = 70, amount = 0.0))), settings, now)

        assertEquals("降水確率が上がります", alert?.title)
        assertEquals("12/20 AM 10時 降水確率 70% / 予想雨量 0.0mm（確率のみ）", alert?.text)
    }

    @Test
    fun hourlyTrace() {
        val alert = rainAlert(snapshot(listOf(hour(probability = 70, amount = 0.05))), settings, now)

        assertEquals("ごく弱い降水の可能性", alert?.title)
        assertEquals("12/20 AM 10時 降水確率 70% / 予想雨量 0.1mm未満（微量）", alert?.text)
    }

    @Test
    fun hourlyAmountMissing() {
        val alert = rainAlert(snapshot(listOf(hour(probability = 70, amount = null))), settings, now)

        assertEquals("降水確率が上がります（雨量未取得）", alert?.title)
        assertEquals("12/20 AM 10時 降水確率 70% / 予想雨量 雨量未取得", alert?.text)
    }

    @Test
    fun nothingWithoutRainWithinTheLookAhead() {
        val dry = hour(probability = 20, amount = 0.0)
        val tooLate = hour("2026-12-20T12:00", probability = 90, amount = 5.0)
        val past = hour("2026-12-20T08:00", probability = 90, amount = 5.0)

        assertNull(rainAlert(snapshot(listOf(past, hour("2026-12-20T09:00", 0, 0.0), dry, dry, tooLate)), settings, now))
        assertNull(rainAlert(snapshot(), settings, now))
    }

    @Test
    fun warningsAndTyphoonsAreListed() {
        val summary = disaster(
            headline = "大雨に注意",
            warnings = listOf("大雨注意報", "雷注意報"),
            typhoons = listOf(TyphoonSummary("5", "台風", "2026-12-20T09:00")),
        )

        assertEquals(
            WeatherAlert(
                "東京管区#大雨に注意#大雨注意報|雷注意報#台風第5号",
                "重要な気象情報",
                "東京管区: 大雨注意報 / 雷注意報 / 台風第5号 / 大雨に注意",
            ),
            disasterAlert(summary),
        )
    }

    @Test
    fun nothingWithoutImportantInformation() {
        assertNull(disasterAlert(null))
        assertNull(disasterAlert(disaster()))
    }

    private fun epoch(time: String) =
        LocalDateTime.parse(time).atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()

    private fun nowcast(validAt: Long, intensity: Double) =
        RadarNowcast(baseTimeMillis = now, steps = listOf(RadarNowcastStep(validAt, intensity)))

    private fun hour(time: String = "2026-12-20T10:00", probability: Int? = 0, amount: Double? = 0.0) =
        HourlyWeather(time, 5.0, probability, 3, amount)

    private fun snapshot(
        hours: List<HourlyWeather> = emptyList(),
        radar: RadarPrecipitation? = null,
        nowcast: RadarNowcast? = null,
    ) = WeatherSnapshot(
        location = location,
        current = CurrentWeather(null, weatherCode = 3, precipitationMm = 0.0, time = null),
        hourly = hours,
        daily = emptyList(),
        updatedAtMillis = now,
        radarPrecipitation = radar,
        radarNowcast = nowcast,
    )

    private fun disaster(
        headline: String? = null,
        warnings: List<String> = emptyList(),
        typhoons: List<TyphoonSummary> = emptyList(),
    ) = DisasterSummary(
        locationKey = area,
        officeName = "東京管区",
        warningHeadline = headline,
        activeWarnings = warnings,
        typhoons = typhoons,
        updatedAtMillis = now,
    )
}
