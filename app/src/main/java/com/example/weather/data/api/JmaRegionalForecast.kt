package com.example.weather.data.api

import com.example.weather.data.model.TokyoZone
import com.example.weather.data.model.WeatherLocation
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val IssuedMaxAge = 13 * 60 * 60_000L // The regular overnight gap is 17:00 to 05:00.

data class JmaRegionalForecast(
    val areaCode: String,
    val areaName: String,
    val issuedAtMillis: Long,
    val weatherByDate: Map<LocalDate, String>,
) {
    fun isFresh(now: Long): Boolean = now - issuedAtMillis in 0..IssuedMaxAge

    val sourceUrl: String get() = "$JMA_BOSAI_URL/forecast/#area_type=class10s&area_code=$areaCode"
}

data class JmaRegionalReading(val location: WeatherLocation, val forecast: JmaRegionalForecast)

/** The newest bulletin that is still current and has weather wording for the area. */
internal fun parseJmaForecast(documents: JsonArray, areaCode: String, now: Long): JmaRegionalForecast? =
    documents.mapNotNull { document -> (document as? JsonObject)?.let { parseBulletin(it, areaCode, now) } }
        .maxByOrNull { it.issuedAtMillis }

private fun parseBulletin(bulletin: JsonObject, areaCode: String, now: Long): JmaRegionalForecast? {
    val issued = bulletin.string("reportDatetime")?.let {
        runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
    } ?: return null
    if (now - issued !in 0..IssuedMaxAge) return null
    return bulletin.array("timeSeries").orEmpty().firstNotNullOfOrNull { series ->
        val times = series.obj()?.array("timeDefines").orEmpty()
        val area = series.obj()?.array("areas")?.mapNotNull(JsonElement::obj)?.firstOrNull {
            it["area"]?.obj()?.string("code") == areaCode && !it.array("weathers").isNullOrEmpty()
        } ?: return@firstNotNullOfOrNull null
        val name = area["area"]?.obj()?.string("name")?.takeIf(String::isNotBlank)
            ?: return@firstNotNullOfOrNull null
        val daily = weatherByDate(times, area.array("weathers").orEmpty())
        if (daily.isEmpty()) null else JmaRegionalForecast(areaCode, name, issued, daily)
    }
}

/** The published wording, including uncertainty and qualifiers, is unchanged. */
private fun weatherByDate(times: List<JsonElement>, weathers: List<JsonElement>): Map<LocalDate, String> =
    times.zip(weathers).mapNotNull dayText@{ (time, weather) ->
        val date = time.text()?.let { text ->
            runCatching { OffsetDateTime.parse(text).atZoneSameInstant(TokyoZone).toLocalDate() }.getOrNull()
        } ?: return@dayText null
        val text = weather.text()?.trim()?.takeIf(String::isNotEmpty) ?: return@dayText null
        date to text
    }.toMap()
