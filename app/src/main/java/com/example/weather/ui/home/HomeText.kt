package com.example.weather.ui.home

import com.example.weather.data.model.CurrentTemperatureKind
import com.example.weather.data.model.DWD_PROVIDER
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.hasFreshObservation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInGermanForecastArea
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.isStale
import com.example.weather.data.model.parseForecastTime
import com.example.weather.ui.WeatherUiState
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

internal fun freshnessText(value: Long?, nowMillis: Long = System.currentTimeMillis()): String {
    if (value == null) return "--"
    val minutes = ((nowMillis - value).coerceAtLeast(0L) / 60_000L)
    return when {
        minutes < 1 -> "たった今"
        minutes < 60 -> "${minutes}分前"
        minutes < 48 * 60 -> "${minutes / 60}時間前"
        else -> "${minutes / (24 * 60)}日前"
    }
}

/** "3時間前に取得した予報", for places that must not read as a current forecast. */
internal fun fetchedForecastText(updatedAtMillis: Long, nowMillis: Long): String {
    val age = freshnessText(updatedAtMillis, nowMillis)
    return if (age == "たった今") "${age}取得した予報" else "${age}に取得した予報"
}

/** The header's one status line; [old] highlights a forecast that is not current. */
internal data class HeaderStatus(val text: String, val old: Boolean = false)

internal fun headerStatus(state: WeatherUiState, nowMillis: Long): HeaderStatus {
    val snapshot = state.snapshot
    val age = freshnessText(snapshot?.updatedAtMillis, nowMillis)
    val current = if (state.selectedLocation.isDeviceLocation() && state.approximate) {
        "おおよその位置・天気 $age"
    } else {
        "天気更新 $age"
    }
    if (snapshot == null) {
        return HeaderStatus(
            when {
                state.isLocating -> "現在地を確認中…"
                state.isDeviceLocationUnverified -> "現在地を取得できません"
                state.isRefreshing -> "更新中…"
                else -> current
            },
        )
    }
    val stale = snapshot.isStale(nowMillis)
    val lead = when {
        stale -> "古い予報 $age"
        // The place title already says 前回の地点.
        state.showsPreviousPlace -> "前回の予報 $age"
        else -> current
    }
    val activity = when {
        state.isLocating -> "測位中…"
        state.isDeviceLocationUnverified -> "現在地不明"
        state.isRefreshing -> "更新中…"
        else -> null
    }
    return HeaderStatus(listOfNotNull(lead, activity).joinToString("・"), state.showsPreviousPlace || stale)
}

internal fun formatNumber(value: Double): String = if (abs(value - value.roundToInt()) < 0.05) {
    value.roundToInt().toString()
} else {
    String.format(Locale.US, "%.1f", value)
}

/** The data is in km/h; wind is shown in whole m/s. */
internal fun windLabel(kmh: Double?): String =
    kmh?.takeIf { it.isFinite() && it >= 0 }?.let { "${(it / 3.6).roundToInt()}m/s" } ?: "--"

/** 10 m/s and up is highlighted: umbrellas become hard to hold. */
internal fun isStrongWind(kmh: Double?): Boolean = kmh != null && (kmh / 3.6).roundToInt() >= 10

/** "最大6m/s・突風14m/s"; the gust part is left out when unknown. */
internal fun dayWindLabel(speedKmh: Double?, gustKmh: Double?): String = listOfNotNull(
    "最大${windLabel(speedKmh)}",
    gustKmh?.let { "突風${windLabel(it)}" },
).joinToString("・")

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
        source.hasFreshObservation() -> {
            val station = if (source.provider == DWD_PROVIDER) "$DWD_PROVIDER " else "アメダス"
            "$station${source.stationName.orEmpty()} ${time.orEmpty()}観測"
        }
        source.kind == CurrentTemperatureKind.OBSERVATION -> "前回観測 ${time.orEmpty()}（最新観測なし）"
        else -> "予報モデル推定（${source.modelCount.coerceAtLeast(1)}モデル）"
    }.trim()
}

internal fun temperatureSourceDetail(snapshot: WeatherSnapshot): String {
    val source = snapshot.currentTemperatureSource
    val distance = source.distanceKm?.let { " ・ ${formatNumber(it)}km先" }.orEmpty()
    return when (source.kind) {
        CurrentTemperatureKind.OBSERVATION -> "${temperatureSourceText(snapshot)}$distance"
        CurrentTemperatureKind.MODEL_ESTIMATE -> when {
            snapshot.location.isInJapan() -> "${source.provider}（10km以内・標高差100m以内の観測所なし・推定値）"
            snapshot.location.isInGermanForecastArea() ->
                "${source.provider}（15km以内・標高差100m以内・50分以内の観測値なし・推定値）"
            else -> "${source.provider}（予報モデルの推定値・観測値の補正は日本の地点のみ）"
        }
    }
}
