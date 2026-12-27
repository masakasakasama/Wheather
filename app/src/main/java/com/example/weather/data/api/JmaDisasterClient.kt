package com.example.weather.data.api

import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.TyphoonSummary
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.forecastAreaKey
import com.example.weather.data.model.isInJapan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient

class JmaDisasterClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun fetchSummary(location: WeatherLocation): Result<DisasterSummary> = runCatching {
        withContext(Dispatchers.IO) {
            if (!location.isInJapan()) {
                return@withContext DisasterSummary(
                    locationKey = location.forecastAreaKey(),
                    officeName = null,
                    warningHeadline = null,
                    activeWarnings = emptyList(),
                    typhoons = emptyList(),
                    updatedAtMillis = System.currentTimeMillis(),
                )
            }
            val office = nearestJmaOffice(location)
            val warnings = fetchWarningSummary(office, location)
            val typhoons = fetchTyphoons()
            DisasterSummary(
                locationKey = location.forecastAreaKey(),
                officeName = warnings.areaName ?: office.name,
                warningHeadline = warnings.headline,
                activeWarnings = warnings.activeWarnings,
                typhoons = typhoons,
                updatedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    private fun fetchWarningSummary(office: JmaOffice, location: WeatherLocation): WarningSummary {
        val localArea = localWarningArea(office, location)
        val body = httpClient.getTextOrNull("$JMA_BOSAI_URL/warning/data/warning/${office.code}.json")
            ?: return WarningSummary(null, emptyList(), localArea?.name)
        return parseJmaWarnings(json.parseToJsonElement(body).jsonObject, localArea)
    }

    private fun fetchTyphoons(): List<TyphoonSummary> {
        val body = httpClient.getTextOrNull("$JMA_BOSAI_URL/typhoon/data/targetTc.json")
            ?: return emptyList()
        val root = json.parseToJsonElement(body)
        if (root !is JsonArray) return emptyList()
        return root.mapNotNull { element -> element.toTyphoonSummary() }
    }

    private fun JsonElement.toTyphoonSummary(): TyphoonSummary? {
        val item = (this as? JsonObject) ?: return null
        val category = typhoonCategoryLabel(
            item["category"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        ) ?: return null
        val number = normalizeTyphoonNumber(item["typhoonNumber"]?.jsonPrimitive?.contentOrNull)
        val issue = item["issue"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return TyphoonSummary(
            number = number,
            category = category,
            issueTime = issue,
        )
    }
}

internal fun normalizeTyphoonNumber(rawNumber: String?): String? {
    val digits = rawNumber?.trim()?.takeIf { value ->
        value.isNotEmpty() && value.all(Char::isDigit)
    } ?: return null
    return digits.takeLast(2).toIntOrNull()?.takeIf { it > 0 }?.toString()
}

internal fun typhoonCategoryLabel(category: String): String? = when (category) {
    "TD" -> "熱帯低気圧"
    "TS", "STS", "TY" -> "台風"
    else -> null
}
