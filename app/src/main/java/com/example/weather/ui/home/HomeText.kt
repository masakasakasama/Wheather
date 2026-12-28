package com.example.weather.ui.home

import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.parseForecastTime
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val ClockFormat = DateTimeFormatter.ofPattern("H:mm")
private val DateFormat = DateTimeFormatter.ofPattern("M/d")
internal val DateMinuteFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d H:mm")

/** "0:00" is ambiguous in a 24h strip; show the date there instead. */
internal fun hourLabel(value: String): String {
    val time = parseForecastTime(value) ?: return value.takeLast(5)
    return time.format(if (time.hour == 0) DateFormat else ClockFormat)
}

internal fun zoneClockText(millis: Long, snapshot: WeatherSnapshot): String =
    Instant.ofEpochMilli(millis).atZone(snapshot.forecastZoneId()).format(ClockFormat)

internal fun freshnessText(value: Long?): String {
    if (value == null) return "--"
    val minutes = ((System.currentTimeMillis() - value).coerceAtLeast(0L) / 60_000L)
    return when {
        minutes < 1 -> "たった今"
        minutes < 60 -> "${minutes}分前"
        else -> "${minutes / 60}時間前"
    }
}

internal fun formatNumber(value: Double): String = if (abs(value - value.roundToInt()) < 0.05) {
    value.roundToInt().toString()
} else {
    String.format(Locale.US, "%.1f", value)
}

internal fun Double?.mmText(): String = this?.let { "${formatNumber(it)}mm" } ?: "--mm"

/** [wetCondition]: the column shows a wet icon, so a zero amount reads as a trace. */
internal fun hourlyAmountLabel(mm: Double?, wetCondition: Boolean = false): String = when {
    mm == null || !mm.isFinite() || mm < 0 -> "--"
    mm == 0.0 && !wetCondition -> "0mm"
    mm < 0.1 -> "<0.1mm"
    mm >= 100 -> "${mm.roundToInt()}mm"
    else -> String.format(Locale.US, "%.1fmm", mm)
}

private fun temperatureSourceText(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    val time = source.dataTimeMillis?.let { zoneClockText(it, snapshot) }
    return when {
        source.hasFreshObservation() -> "アメダス${source.stationName.orEmpty()} ${time.orEmpty()}観測"
        source.kind == CurrentTemperatureKind.OBSERVATION -> "前回観測 ${time.orEmpty()}（最新観測なし）"
        else -> "予報モデル推定（${source.modelCount.coerceAtLeast(1)}モデル）"
    }.trim()
}

internal fun temperatureSourceDetail(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    val distance = source.distanceKm?.let { " ・ ${formatNumber(it)}km先" }.orEmpty()
    return when (source.kind) {
        CurrentTemperatureKind.OBSERVATION -> "${temperatureSourceText(snapshot)}$distance"
        CurrentTemperatureKind.MODEL_ESTIMATE -> if (snapshot.location.isInJapan()) {
            "${source.provider}（10km以内・標高差100m以内の観測所なし・推定値）"
        } else {
            "${source.provider}（予報モデルの推定値・観測値の補正は日本の地点のみ）"
        }
    }
}
