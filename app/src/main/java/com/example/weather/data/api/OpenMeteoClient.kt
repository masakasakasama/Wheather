package com.example.weather.data.api

import com.example.weather.data.model.MultiModelTemperatureForecast
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.mergeJapanForecast
import com.example.weather.data.model.temperatureModelsFor
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
private const val FORECAST_FAILED = "Open-Meteo forecast request failed"

/** The two forecast requests. [detailed] adds the 15-minute steps, precipitation probability and UV. */
private enum class ForecastModel(val apiId: String?, val forecastDays: Int, val detailed: Boolean) {
    BEST_MATCH(apiId = null, forecastDays = 14, detailed = true),
    JMA_SEAMLESS(apiId = "jma_seamless", forecastDays = 11, detailed = false),
}

class OpenMeteoClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun fetchForecast(location: WeatherLocation): WeatherSnapshot = withContext(Dispatchers.IO) {
        if (!location.isInJapan()) {
            return@withContext request(location, ForecastModel.BEST_MATCH)?.copy(
                usedFallbackModel = false,
                forecastSource = "Open-Meteo Best Match",
            ) ?: throw IOException(FORECAST_FAILED)
        }
        val bestMatch = request(location, ForecastModel.BEST_MATCH)
        val jma = request(location, ForecastModel.JMA_SEAMLESS)
        when {
            jma != null -> mergeJapanForecast(jma, bestMatch).copy(
                usedFallbackModel = false,
                forecastSource = "JMA Seamless（MSM/GSM）主軸 + Best Match（15分・長期補完）",
            )
            bestMatch != null -> bestMatch.copy(
                usedFallbackModel = true,
                forecastSource = "Open-Meteo Best Match（JMA取得失敗時の予備）",
            )
            else -> throw IOException(FORECAST_FAILED)
        }
    }

    suspend fun fetchTemperatureModels(location: WeatherLocation): MultiModelTemperatureForecast =
        withContext(Dispatchers.IO) {
            val models = temperatureModelsFor(location)
            val url = FORECAST_URL.toHttpUrl().newBuilder()
                .addQueryParameter("latitude", location.latitude.toString())
                .addQueryParameter("longitude", location.longitude.toString())
                .addQueryParameter("hourly", "temperature_2m")
                .addQueryParameter("models", models.joinToString(",") { it.apiId })
                .addQueryParameter("forecast_days", "14")
                .addQueryParameter("past_days", "1")
                .addQueryParameter("timezone", "auto")
                .build()
                .toString()

            retryOnce {
                parseTemperatureModels(json, httpClient.getText(url, "Open-Meteo multi-model"), models)
            }
        }

    /** Null after two failed attempts. */
    private fun request(location: WeatherLocation, model: ForecastModel): WeatherSnapshot? {
        val hourlyVariables = buildList {
            add("temperature_2m")
            if (model.detailed) add("precipitation_probability")
            add("weather_code")
            add("precipitation")
            add("relative_humidity_2m")
            add("wind_speed_10m")
            add("wind_direction_10m")
            add("wind_gusts_10m")
        }.joinToString(",")
        val dailyVariables = buildList {
            add("weather_code")
            add("temperature_2m_max")
            add("temperature_2m_min")
            if (model.detailed) add("precipitation_probability_max")
            add("precipitation_sum")
            if (model.detailed) add("uv_index_max")
            add("sunrise")
            add("sunset")
            add("wind_speed_10m_max")
            add("wind_gusts_10m_max")
        }.joinToString(",")

        val builder = FORECAST_URL.toHttpUrl().newBuilder()
            .addQueryParameter("latitude", location.latitude.toString())
            .addQueryParameter("longitude", location.longitude.toString())
            .addQueryParameter(
                "current",
                "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,precipitation," +
                    "wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl",
            )
            .addQueryParameter("hourly", hourlyVariables)
            .addQueryParameter("daily", dailyVariables)
            .addQueryParameter("forecast_days", model.forecastDays.toString())
            .addQueryParameter("past_days", "1")
            .addQueryParameter("timezone", "auto")
        if (model.detailed) {
            builder
                .addQueryParameter("minutely_15", "temperature_2m,precipitation_probability,weather_code,precipitation")
                .addQueryParameter("forecast_minutely_15", "17")
        }
        model.apiId?.let { builder.addQueryParameter("models", it) }
        val url = builder.build().toString()

        return try {
            retryOnce {
                json.decodeFromString<OpenMeteoResponse>(httpClient.getText(url, "Open-Meteo forecast"))
                    .toSnapshot(location)
            }
        } catch (_: Exception) {
            null
        }
    }
}
