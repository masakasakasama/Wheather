package com.example.weather.data.repository

import com.example.weather.data.model.CurrentWeather
import com.example.weather.data.model.DailyWeather
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.ModelTemperaturePoint
import com.example.weather.data.model.ModelTemperatureSeries
import com.example.weather.data.model.ModelTemperatureSkill
import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.TemperatureAccuracyState
import com.example.weather.data.model.TemperatureObservation
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GermanTemperatureBlendTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val start = LocalDateTime.parse("2026-12-28T12:00")
    private val now = start.atZone(zone).toInstant().toEpochMilli()
    private val engine = TemperatureConsensusEngine { now }
    private val location = WeatherLocation("Heidelberg", 49.4, 8.67, "DE")

    /** Hours ahead of now. */
    private fun time(lead: Int) = start.plusHours(lead.toLong()).toString()

    private fun series(id: String, values: Map<Int, Double?>) = ModelTemperatureSeries(
        id,
        id,
        values.map { (lead, value) -> ModelTemperaturePoint(time(lead), value) },
    )

    private fun run(
        leads: List<Int>,
        mosmix: Map<Int, Double?>,
        icon: Map<Int, Double?> = emptyMap(),
        ecmwf: Map<Int, Double?> = emptyMap(),
        observation: TemperatureObservation? = null,
        state: TemperatureAccuracyState = TemperatureAccuracyState(),
        german: Boolean = true,
    ) = engine.apply(
        base = WeatherSnapshot(
            location = location,
            current = CurrentWeather(0.0, weatherCode = 3, precipitationMm = 0.0, time = null),
            hourly = leads.map { HourlyWeather(time(it), 0.0, 0, 3, 0.0) },
            daily = listOf(DailyWeather("2026-12-28", 3, null, null, 0)),
            updatedAtMillis = now,
            forecastSource = "Open-Meteo Best Match",
            timezone = "Europe/Berlin",
        ),
        modelForecast = MultiModelTemperatureForecast(
            listOf(series("icon_seamless", icon), series("ecmwf_ifs025", ecmwf)),
            now,
        ),
        observation = observation,
        previousAccuracyState = state,
        german = GermanTemperature(series("dwd_mosmix", mosmix), 3).takeIf { german },
    )

    private fun observation(temperature: Double, measured: Double = temperature) = TemperatureObservation(
        temperature, "dwd:05906", "Mannheim", 9.0, now, "ドイツ気象局", measured,
    )

    private fun temperatures(result: TemperatureConsensusResult) = result.snapshot.hourly.map { it.temperatureC!! }

    @Test
    fun mosmixWeighsMoreTheFurtherAhead() {
        val leads = listOf(1, 30, 60)
        val result = run(leads, mosmix = leads.associateWith { 2.0 }, icon = leads.associateWith { 0.0 })

        assertEquals(listOf(1.0, 1.2, 1.3), temperatures(result).map { Math.round(it * 1000) / 1000.0 })
        val hour = result.snapshot.hourly.first()
        assertEquals(0.0, hour.temperatureLowC)
        assertEquals(2.0, hour.temperatureHighC)
        assertEquals(
            "気温: ドイツ気象局 地点予報（MOSMIX 3地点）・ICON統合 / 天気・降水: Open-Meteo Best Match",
            result.snapshot.forecastSource,
        )
    }

    @Test
    fun ecmwfStandsInWhereIconHasNothingAndABigDisagreementLeavesMosmixAlone() {
        val result = run(
            listOf(1, 2, 3),
            mosmix = mapOf(1 to 2.0, 2 to 2.0, 3 to null),
            icon = mapOf(2 to 7.5, 3 to 4.0),
            ecmwf = mapOf(1 to 4.0, 3 to 4.0),
        )

        // The last hour has no MOSMIX: the ordinary consensus of the two models.
        assertEquals(listOf(3.0, 2.0, 4.0), temperatures(result))
        assertEquals(1, result.snapshot.hourly[1].temperatureModelCount)
    }

    @Test
    fun aFewSamplesChangeLittleAndManyDecide() {
        fun skill(model: String, samples: Int, error: Double, bias: Double) =
            ModelTemperatureSkill("dwd:05906", model, "0-24h", samples, error, bias)
        fun valueWith(samples: Int) = temperatures(
            run(
                listOf(8),
                mosmix = mapOf(8 to 2.0),
                icon = mapOf(8 to 4.0),
                observation = observation(0.0),
                state = TemperatureAccuracyState(listOf(skill("icon_seamless", samples, 2.0, 1.0))),
            ),
        ).single()

        val unlearned = valueWith(0)
        val few = valueWith(3)
        val many = valueWith(200)

        // ICON reads high and misses more, so it loses weight and is corrected downwards.
        assertTrue(unlearned - few in 0.0..0.35)
        assertTrue(few > many)
        val error = (24 * 0.55 + 200 * 2.0) / 224
        val weight = 0.5 * ((0.55 / error) * (0.55 / error)).coerceIn(0.5, 2.0)
        val corrected = 4.0 - 1.0 * 200 / 224
        assertEquals((2.0 * 0.5 + corrected * weight) / (0.5 + weight), many, 1e-9)
    }

    @Test
    fun theBiasCorrectionIsLimited() {
        val state = TemperatureAccuracyState(
            listOf(ModelTemperatureSkill("dwd:x", "dwd_mosmix", "0-24h", 200, 0.55, 9.0)),
        )
        val result = run(
            listOf(1),
            mosmix = mapOf(1 to 10.0),
            state = state,
            observation = observation(0.0).copy(stationId = "dwd:x", observedAtMillis = now - 10 * 3_600_000L),
        )

        assertEquals(8.5, temperatures(result).single(), 1e-9)
    }

    @Test
    fun theMeasurementShiftsNearHoursAndFadesOut() {
        val leads = listOf(0, 4, 24)
        val result = run(
            leads,
            mosmix = leads.associateWith { 2.0 },
            icon = leads.associateWith { 2.0 },
            observation = observation(temperature = 4.0, measured = 4.3),
        )

        val expected = listOf(3.0, 2.0 + exp(-1.0), 2.0 + exp(-6.0))
        temperatures(result).zip(expected).forEach { (actual, wanted) -> assertEquals(wanted, actual, 1e-9) }
        assertEquals(4.3, result.snapshot.current.temperatureC)
        assertEquals("ドイツ気象局", result.snapshot.currentTemperatureSource.provider)
        assertEquals(4.3, result.snapshot.daily.single().maxTemperatureC)
        assertTrue(result.snapshot.forecastSource.contains("・ICON統合・実測補正"))
        assertTrue(result.snapshot.temperatureForecast.observationAnchored)
    }

    @Test
    fun theLiveCorrectionIsLimited() {
        val result = run(listOf(0), mosmix = mapOf(0 to 0.0), observation = observation(20.0))

        assertEquals(3.0, temperatures(result).single(), 1e-9)
    }

    @Test
    fun predictionsAreRecordedForTheDwdStation() {
        val result = run(listOf(2), mosmix = mapOf(2 to 2.0), icon = mapOf(2 to 3.0), observation = observation(1.0))

        val pending = result.accuracyState.pendingPredictions
        assertEquals(setOf("dwd_mosmix", "icon_seamless"), pending.map { it.modelId }.toSet())
        assertEquals(setOf("dwd:05906"), pending.map { it.verificationKey }.toSet())
    }

    @Test
    fun withoutMosmixTheOrdinaryConsensusAppliesAndNamesNoAmedas() {
        val result = run(
            listOf(1),
            mosmix = mapOf(1 to null),
            icon = mapOf(1 to 4.0),
            ecmwf = mapOf(1 to 4.0),
        )
        val withObservation = run(
            listOf(0),
            mosmix = emptyMap(),
            icon = mapOf(0 to 4.0),
            ecmwf = mapOf(0 to 4.0),
            observation = observation(5.0),
            german = false,
        )

        assertEquals(4.0, temperatures(result).single())
        assertEquals(
            "気温: icon_seamless・ecmwf_ifs025統合・実測補正 / 天気・降水: Open-Meteo Best Match",
            withObservation.snapshot.forecastSource,
        )
    }
}
