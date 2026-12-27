package com.example.weather.notification

import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PrecipitationPolicy
import com.example.weather.data.model.PrecipitationState
import com.example.weather.data.model.RadarPrecipitation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.displayLabel
import com.example.weather.data.model.forecastAreaKey
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.freshRadarNowcast
import com.example.weather.data.model.freshRadarPrecipitation
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.intensityLabel
import com.example.weather.data.model.isRaining
import com.example.weather.data.model.outlook
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.radarProviderName
import java.time.Instant
import java.time.format.DateTimeFormatter

/** One thing worth announcing. An alert with the [signature] of the last announced one is not shown again. */
internal data class WeatherAlert(val signature: String, val title: String, val text: String)

/**
 * The rain to announce: what the radar sees now, else what the nowcast expects, else the hourly forecast. The first
 * source that applies is the answer, even when it has already been announced.
 */
internal fun rainAlert(snapshot: WeatherSnapshot, settings: NotificationSettings, nowMillis: Long): WeatherAlert? {
    val amountThreshold = settings.rainAmountThresholdMm.coerceAtLeast(0.1)
    return radarRainAlert(snapshot, nowMillis)
        ?: nowcastRainAlert(snapshot, amountThreshold, nowMillis)
        ?: hourlyRainAlert(snapshot, settings, amountThreshold, nowMillis)
}

private fun radarRainAlert(snapshot: WeatherSnapshot, nowMillis: Long): WeatherAlert? {
    val radar = snapshot.freshRadarPrecipitation(nowMillis)?.takeIf { it.isRaining() } ?: return null
    return WeatherAlert(
        signature = "${snapshot.location.forecastAreaKey()}:radar:${radar.observedAtMillis}:" +
            "${radar.intensityLowerBoundMmPerHour}",
        title = radar.intensityLabel(),
        text = "${snapshot.location.name.substringBefore(" (")}周辺のレーダー雨量 " +
            "${"%.1f".format(radar.intensityLowerBoundMmPerHour)}mm/h以上",
    )
}

/** Radar nowcast: the most reliable "rain within the hour" signal in Japan. */
private fun nowcastRainAlert(snapshot: WeatherSnapshot, amountThreshold: Double, nowMillis: Long): WeatherAlert? {
    val rain = snapshot.freshRadarNowcast(nowMillis)?.outlook(nowMillis)?.firstRain ?: return null
    val intensity = rain.intensityLowerBoundMmPerHour?.takeIf { it >= amountThreshold } ?: return null
    val time = Instant.ofEpochMilli(rain.validAtMillis)
        .atZone(snapshot.forecastZoneId())
        .format(DateTimeFormatter.ofPattern("H:mm"))
    return WeatherAlert(
        // One alert per 30-minute window; the onset estimate shifts every 5-minute refresh.
        signature = "${snapshot.location.forecastAreaKey()}:nowcast:${rain.validAtMillis / (30 * 60 * 1000L)}",
        title = "${time}ごろ雨が降り出す見込み",
        text = "${snapshot.location.name.substringBefore(" (")} ${RadarPrecipitation(intensity, 0L).intensityLabel()}" +
            "（${snapshot.location.radarProviderName().orEmpty()}ナウキャスト ${"%.1f".format(intensity)}mm/h以上）",
    )
}

private fun hourlyRainAlert(
    snapshot: WeatherSnapshot,
    settings: NotificationSettings,
    amountThreshold: Double,
    nowMillis: Long,
): WeatherAlert? {
    val now = Instant.ofEpochMilli(nowMillis).atZone(snapshot.forecastZoneId()).toLocalDateTime()
    val upcoming = snapshot.hourly.fromHourOf(now).take(settings.rainLookAheadHours)
    val rainHour = upcoming.firstOrNull { hour ->
        val assessment = PrecipitationPolicy.assess(
            probabilityPercent = hour.precipitationProbability,
            amountMm = hour.precipitationMm,
            weatherCode = hour.weatherCode,
        )
        val meetsAmountThreshold = PrecipitationPolicy.isMeasurable(hour.precipitationMm, amountThreshold)
        val meetsProbabilityThreshold =
            (assessment.probabilityPercent ?: 0) >= settings.rainProbabilityThreshold
        meetsAmountThreshold || meetsProbabilityThreshold
    } ?: return null

    val assessment = PrecipitationPolicy.assess(
        probabilityPercent = rainHour.precipitationProbability,
        amountMm = rainHour.precipitationMm,
        weatherCode = rainHour.weatherCode,
    )
    val probability = assessment.probabilityPercent?.let { "$it%" } ?: "--%"
    val precipitation = assessment.amountMm?.let { "%.1fmm".format(it) } ?: "--mm"
    val meetsAmountThreshold = PrecipitationPolicy.isMeasurable(assessment.amountMm, amountThreshold)
    val title = when {
        meetsAmountThreshold -> "雨の予報があります"
        assessment.state == PrecipitationState.TRACE -> "ごく弱い降水の可能性"
        assessment.state == PrecipitationState.AMOUNT_UNKNOWN -> "降水確率が上がります（雨量未取得）"
        else -> "降水確率が上がります"
    }
    val amountNote = when (assessment.state) {
        PrecipitationState.TRACE -> "0.1mm未満（微量）"
        PrecipitationState.PROBABILITY_ONLY -> "$precipitation（確率のみ）"
        PrecipitationState.AMOUNT_UNKNOWN -> "雨量未取得"
        else -> precipitation
    }
    return WeatherAlert(
        signature = "${snapshot.location.forecastAreaKey()}:${rainHour.time}:${assessment.state}:" +
            "${assessment.probabilityPercent}:${assessment.amountMm}",
        title = title,
        text = "${formatDateHourLabel(rainHour.time)} 降水確率 $probability / 予想雨量 $amountNote",
    )
}

internal fun disasterAlert(summary: DisasterSummary?): WeatherAlert? {
    if (summary?.hasImportantInfo != true) return null
    val signature = listOf(
        summary.officeName.orEmpty(),
        summary.warningHeadline.orEmpty(),
        summary.activeWarnings.joinToString("|"),
        summary.typhoons.joinToString("|") { it.displayLabel() },
    ).joinToString("#")
    val warningText = summary.activeWarnings.take(3).joinToString(" / ")
    val typhoonText = summary.typhoons.take(2).joinToString(" / ") { it.displayLabel() }
    val text = listOf(warningText, typhoonText, summary.warningHeadline)
        .filterNot { it.isNullOrBlank() }
        .joinToString(" / ")
        .ifBlank { "気象庁の重要情報があります。" }
    return WeatherAlert(
        signature = signature,
        title = "重要な気象情報",
        text = "${summary.officeName ?: "現在地周辺"}: $text",
    )
}

private fun formatDateHourLabel(time: String): String {
    val parsed = parseForecastTime(time) ?: return "--"
    val hour = parsed.hour
    val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    val period = if (hour < 12) "AM" else "PM"
    return "${parsed.format(DateTimeFormatter.ofPattern("M/d"))} $period ${displayHour}時"
}
