package com.example.weather.data.api

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal data class WarningSummary(
    val headline: String?,
    val activeWarnings: List<String>,
    val areaName: String?,
)

private val WarningNames = mapOf(
    "02" to "暴風雪警報",
    "03" to "大雨警報",
    "04" to "洪水警報",
    "05" to "暴風警報",
    "06" to "大雪警報",
    "07" to "波浪警報",
    "08" to "高潮警報",
    "10" to "大雨注意報",
    "12" to "大雪注意報",
    "13" to "風雪注意報",
    "14" to "雷注意報",
    "15" to "強風注意報",
    "16" to "波浪注意報",
    "17" to "融雪注意報",
    "18" to "洪水注意報",
    "19" to "高潮注意報",
    "20" to "濃霧注意報",
    "21" to "乾燥注意報",
    "22" to "なだれ注意報",
    "23" to "低温注意報",
    "24" to "霜注意報",
    "25" to "着氷注意報",
    "26" to "着雪注意報",
    "32" to "暴風雪特別警報",
    "33" to "大雨特別警報",
    "35" to "暴風特別警報",
    "36" to "大雪特別警報",
    "37" to "波浪特別警報",
    "38" to "高潮特別警報",
)

/** 特別警報, then 警報, then 注意報. */
private val WarningSeverityOrder = compareBy<String> {
    when {
        it.contains("特別警報") -> 0
        it.contains("警報") -> 1
        else -> 2
    }
}.thenBy { it }

/** The warnings in force in an office's document, limited to [localArea] when there is one. */
internal fun parseJmaWarnings(root: JsonObject, localArea: LocalWarningArea?): WarningSummary {
    val headline = root["headlineText"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    val warningNames = mutableSetOf<String>()
    root["areaTypes"]?.jsonArray.orEmpty().forEach { areaType ->
        areaType.jsonObject["areas"]?.jsonArray.orEmpty().forEach { area ->
            val areaCode = area.jsonObject["code"]?.jsonPrimitive?.contentOrNull
            if (localArea != null && !localArea.matches(areaCode)) return@forEach
            area.jsonObject["warnings"]?.jsonArray.orEmpty().forEach { warning ->
                val item = warning.jsonObject
                val status = item["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val code = item["code"]?.jsonPrimitive?.contentOrNull
                if (code != null && status != "解除") {
                    warningNames += WarningNames[code] ?: "警報・注意報$code"
                }
            }
        }
    }
    val activeWarnings = warningNames.sortedWith(WarningSeverityOrder)
    return WarningSummary(
        headline = headline.takeIf { activeWarnings.isNotEmpty() },
        activeWarnings = activeWarnings,
        areaName = localArea?.name,
    )
}
