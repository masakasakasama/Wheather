package com.example.weather.data.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GermanForecastMergeTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.parse("2026-12-29")

    private fun millis(time: String) = LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli()

    private fun hour(h: Int, code: Int?, amount: Double?, temperature: Double? = 5.0, probability: Int? = 80) =
        HourlyWeather("2026-12-29T%02d:00".format(h), temperature, probability, code, amount)

    /** MOSMIX steps are stamped with the END of the hour they describe. */
    private fun stations(steps: Map<String, MosmixStep>) = GermanStationForecast(
        listOf(
            StationMosmix(
                GermanStation("A", 100.0, 1.0),
                MosmixForecast(0, steps.mapKeys { millis(it.key) }),
            ),
        ),
        elevationM = 100.0,
    )

    private fun snapshot(hours: List<HourlyWeather>) = WeatherSnapshot(
        location = WeatherLocation("Heidelberg", 49.4, 8.67, "DE"),
        current = CurrentWeather(5.0, weatherCode = 3, precipitationMm = 0.0, time = null),
        hourly = hours,
        daily = listOf(
            DailyWeather("2026-12-29", 61, 6.0, 1.0, maxPrecipitationProbability = 99, precipitationSumMm = 9.0),
        ),
        updatedAtMillis = 0,
        timezone = "Europe/Berlin",
    )

    private fun step(chance: Double, amount: Double? = 0.0, code: Int? = 3, cloud: Double? = 100.0) =
        MosmixStep(rainChancePercent = chance, rainMm = amount, weatherCode = code, cloudPercent = cloud)

    @Test
    fun anHourTakesTheStepThatEndsOneHourLater() {
        val merged = snapshot(listOf(hour(10, 3, 0.0))).mergeGermanRain(
            stations(
                mapOf(
                    "2026-12-29T10:00" to step(0.0),
                    "2026-12-29T11:00" to step(70.0, 0.4),
                ),
            ),
        )

        val hour = merged.hourly.single()
        assertEquals(70, hour.precipitationProbability)
        assertEquals(0.2, hour.precipitationMm!!, 1e-9)
    }

    @Test
    fun thirtyFivePercentDecidesWetAndDry() {
        val merged = snapshot(listOf(hour(0, 3, 0.0), hour(1, 61, 0.6), hour(2, 45, 0.0))).mergeGermanRain(
            stations(
                mapOf(
                    "2026-12-29T01:00" to step(35.0),
                    "2026-12-29T02:00" to step(34.0, 0.0, cloud = 30.0),
                    "2026-12-29T03:00" to step(5.0),
                ),
            ),
        )

        val (wet, dry, fog) = merged.hourly
        assertEquals(61, wet.weatherCode)
        assertEquals(1, dry.weatherCode)
        assertEquals(0.0, dry.precipitationMm)
        assertEquals(45, fog.weatherCode)
        // The dry hour's 0.3 mm goes to the wet one, but by half again at most.
        assertEquals(0.15, wet.precipitationMm!!, 1e-9)
    }

    @Test
    fun aWetHourWithoutAPrecipitationCodeTakesTheStationsOrGoesByTemperature() {
        val merged = snapshot(
            listOf(
                hour(0, 3, 0.0),
                hour(1, 3, 0.0, temperature = 0.5),
                hour(2, 3, 3.0),
                hour(3, 3, 16.0),
                hour(4, null, null),
            ),
        ).mergeGermanRain(
            stations(
                mapOf(
                    "2026-12-29T01:00" to step(50.0, code = 80),
                    "2026-12-29T02:00" to step(50.0),
                    "2026-12-29T03:00" to step(50.0, 2.0),
                    "2026-12-29T04:00" to step(50.0, 0.0),
                    "2026-12-29T05:00" to step(50.0, null),
                ),
            ),
        )

        assertEquals(listOf(80, 71, 63, 65, 61), merged.hourly.map { it.weatherCode })
        assertEquals(0.1, merged.hourly.last().precipitationMm)
    }

    @Test
    fun thunderAndFreezingRainStayEvenWhenUnlikely() {
        val original = listOf(hour(0, 95, 0.0), hour(1, 66, 0.2), hour(2, 56, 0.1))
        val merged = snapshot(original).mergeGermanRain(
            stations((1..3).associate { "2026-12-29T%02d:00".format(it) to step(10.0) }),
        )

        assertEquals(original, merged.hourly)
        assertEquals(80, merged.daily.single().maxPrecipitationProbability)
    }

    @Test
    fun dryHoursPassTheirAmountToTheWetOnesOfTheSameDay() {
        val merged = snapshot(listOf(hour(0, 61, 1.0), hour(1, 61, 0.4))).mergeGermanRain(
            stations(
                mapOf(
                    "2026-12-29T01:00" to step(90.0, 1.0),
                    "2026-12-29T02:00" to step(10.0, 0.0),
                ),
            ),
        )

        assertEquals(1.2, merged.hourly.first().precipitationMm!!, 1e-9)
        val daily = merged.daily.single()
        assertEquals(90, daily.maxPrecipitationProbability)
        assertEquals(1.2, daily.precipitationSumMm!!, 1e-9)
    }

    @Test
    fun hoursMosmixDoesNotCoverStayAndTheirDayIsUnchanged() {
        val base = snapshot(listOf(hour(0, 3, 0.0), hour(1, 61, 2.0)))
        val merged = base.mergeGermanRain(stations(mapOf("2026-12-29T01:00" to step(0.0))))

        assertEquals(base.hourly[1], merged.hourly[1])
        assertEquals(base.daily, merged.daily)
    }

    @Test
    fun aDayMadeDryShowsNoRain() {
        val merged = snapshot(listOf(hour(0, 61, 0.2))).mergeGermanRain(
            stations(mapOf("2026-12-29T01:00" to step(5.0))),
        )

        assertEquals(3, merged.daily.single().weatherCode)
        assertEquals(0.0, merged.daily.single().precipitationSumMm)
    }

    @Test
    fun aDaylightSavingDayMapsEveryHourByInstant() {
        val spring = LocalDate.parse("2027-03-28")
        val starts = generateSequence(spring.atStartOfDay(zone)) { it.plusHours(1) }
            .takeWhile { it.toLocalDate() == spring }
            .toList()
        assertEquals(23, starts.size)
        val forecast = GermanStationForecast(
            listOf(
                StationMosmix(
                    GermanStation("A", null, 1.0),
                    MosmixForecast(0, starts.associate { it.plusHours(1).millis() to step(40.0, 0.2) }),
                ),
            ),
            elevationM = null,
        )
        val base = snapshot(starts.map { HourlyWeather(it.toLocalDateTime().toString(), 5.0, 0, 3, 0.0) })
            .copy(daily = listOf(DailyWeather("2027-03-28", 3, 6.0, 1.0, 0, 0.0)))

        val merged = base.mergeGermanRain(forecast)

        assertEquals(List(23) { 40 }, merged.hourly.map { it.precipitationProbability })
        assertEquals(2.3, merged.daily.single().precipitationSumMm!!, 1e-9)
    }

    private fun ZonedDateTime.millis() = toInstant().toEpochMilli()

    private val now = LocalDateTime.parse("2026-12-29T10:00")

    private fun quarters(h: Int, amount: Double, probability: Int = 90) = (0..45 step 15).map {
        MinutelyWeather("2026-12-29T%02d:%02d".format(h, it), 5.0, probability, 61, amount)
    }

    private fun WeatherSnapshot.expectedRain() =
        nextExpectedPrecipitation(now = now, nowMillis = millis(now.toString()))

    @Test
    fun aDryStationHourAnnouncesNoRainFromItsQuarterSteps() {
        val merged = snapshot(listOf(hour(10, 61, 0.8))).copy(minutely15 = quarters(10, 0.2))
            .mergeGermanRain(stations(mapOf("2026-12-29T11:00" to step(5.0))))

        assertEquals(emptyList(), merged.minutely15)
        assertNull(merged.expectedRain())
        assertEquals(5, merged.maxPrecipitationProbabilityFromNow(now = now))
    }

    @Test
    fun aWetStationHourAnnouncesRainWithItsOwnProbability() {
        val merged = snapshot(listOf(hour(10, 3, 0.0))).copy(minutely15 = quarters(10, 0.0))
            .mergeGermanRain(stations(mapOf("2026-12-29T11:00" to step(60.0, 0.4))))

        val expected = merged.expectedRain()!!
        assertEquals("2026-12-29T10:00", expected.time)
        assertEquals(60, expected.probability)
        assertEquals(60, expected.periodMinutes)
    }

    @Test
    fun uncoveredAndKeptThunderHoursKeepTheirSteps() {
        val kept = quarters(11, 0.3) + quarters(12, 0.3)
        val merged = snapshot(listOf(hour(10, 3, 0.0), hour(11, 95, 0.0), hour(12, 61, 0.5)))
            .copy(minutely15 = quarters(10, 0.2) + kept)
            .mergeGermanRain(stations((11..12).associate { "2026-12-29T$it:00" to step(5.0) }))

        assertEquals(kept, merged.minutely15)
    }

    @Test
    fun aWetStationHourComesBeforeTheStepsKeptAfterIt() {
        fun merged(thunderAmount: Double) =
            snapshot(listOf(hour(10, 3, 0.0), hour(11, 95, thunderAmount)))
                .copy(minutely15 = quarters(10, 0.0) + quarters(11, thunderAmount))
                .mergeGermanRain(
                    stations(mapOf("2026-12-29T11:00" to step(60.0, 0.4), "2026-12-29T12:00" to step(5.0))),
                )

        assertEquals("2026-12-29T10:00", merged(0.0).expectedRain()?.time)
        assertEquals("2026-12-29T10:00", merged(0.3).expectedRain()?.time)
    }

    @Test
    fun nearerStationsWeighMoreAndMissingValuesAreLeftOut() {
        val time = millis("2026-12-29T01:00")
        fun station(km: Double, step: MosmixStep) =
            StationMosmix(GermanStation("S$km", 200.0, km), MosmixForecast(0, mapOf(time to step)))
        val forecast = GermanStationForecast(
            listOf(
                station(6.0, MosmixStep(temperatureC = 10.0, rainChancePercent = 80.0, weatherCode = 71)),
                station(2.0, MosmixStep(temperatureC = 4.0, rainChancePercent = 20.0)),
                station(1.0, MosmixStep()),
            ),
            elevationM = 100.0,
        )

        assertEquals(6.0 + 0.65, forecast.temperatureC(time)!!, 1e-9)
        assertEquals(40, forecast.rain(time)?.probabilityPercent)
        assertEquals(71, forecast.rain(time)?.weatherCode)
    }
}
