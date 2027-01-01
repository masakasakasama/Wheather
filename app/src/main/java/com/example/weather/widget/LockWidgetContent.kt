package com.example.weather.widget

import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.MonoIcon
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.agedTo
import com.example.weather.data.model.effectiveCurrentWeatherCode
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.isSnowCode
import com.example.weather.data.model.isThunderCode
import com.example.weather.data.model.maxPrecipitationProbabilityFromNow
import com.example.weather.data.model.monoIcon
import com.example.weather.data.model.nextExpectedPrecipitation
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.startOfHour
import com.example.weather.data.model.today
import com.example.weather.data.model.weatherLabel
import com.example.weather.ui.home.fetchedForecastText
import com.example.weather.ui.home.freshnessText
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

private const val OldAfterMillis = 2 * 60 * 60_000L
private const val RainSearchHours = 24
private val fallbackSunrise = LocalTime.of(6, 0)
private val fallbackSunset = LocalTime.of(18, 0)

/** Every value a lock screen widget shows; the small one uses a part of them. */
internal data class LockWidgetContent(
    val icon: MonoIcon?,
    val temperature: String,
    /** The small widget's last line: rain chance for the rest of today, or the age of old data. */
    val tinyLine: String,
    val place: String,
    val highLow: String,
    /** The wide widget's last line: the next rain, or the age of old data. */
    val rainLine: String,
    val description: String,
)

internal fun lockWidgetContent(weather: WidgetWeatherState, now: Instant): LockWidgetContent {
    val place = weather.placeLabel()
    val stored = weather.snapshot ?: return LockWidgetContent(
        icon = null,
        temperature = "--",
        tinyLine = "アプリを開く",
        place = place,
        highLow = "アプリを開く",
        rainLine = "",
        description = "$place。天気をまだ取得していません。アプリを開いてください",
    )
    val nowMillis = now.toEpochMilli()
    val snapshot = stored.agedTo(nowMillis)
    val local = now.atZone(snapshot.forecastZoneId()).toLocalDateTime()
    val old = weather.previous || nowMillis - stored.updatedAtMillis >= OldAfterMillis

    val code = snapshot.effectiveCurrentWeatherCode(nowMillis)
    val temperature = snapshot.current.temperatureC?.roundText()
    val today = local.toLocalDate().toString()
    val chance = snapshot.hourly.fromHourOf(local)
        .filter { it.time.take(10) == today }
        .mapNotNull { it.precipitationProbability }
        .maxOrNull()

    val tomorrow = local.toLocalTime() >= eveningStart
    val day = snapshot.today(local.toLocalDate().plusDays(if (tomorrow) 1 else 0))
    val dayName = if (tomorrow) "明日" else "今日"
    val high = day?.maxTemperatureC?.roundText()
    val low = day?.minTemperatureC?.roundText()

    val rain = rainLine(snapshot, local, nowMillis, code)
    val age = freshnessText(stored.updatedAtMillis, nowMillis)
    val description = listOfNotNull(
        place,
        weatherLabel(code),
        temperature?.let { "現在${it}度" } ?: "現在の気温は不明",
        chance?.let { "今日このあとの降水確率${it}パーセント" },
        "${dayName}の最高${high?.let { "${it}度" } ?: "不明"}、最低${low?.let { "${it}度" } ?: "不明"}",
        if (rain == "雨 --") "雨の情報なし" else rain.replace("%", "パーセント"),
        if (old) fetchedForecastText(stored.updatedAtMillis, nowMillis) else null,
    ).joinToString("。")

    return LockWidgetContent(
        icon = monoIcon(code, isNight(snapshot, local)),
        temperature = temperature?.let { "$it°" } ?: "--",
        tinyLine = if (old) age else chance?.let { "$it%" } ?: "--%",
        place = place,
        highLow = "${if (tomorrow) "明日" else ""}最高${high ?: "--"}° 最低${low ?: "--"}°",
        rainLine = if (old) age else rain,
        description = description,
    )
}

private fun isNight(snapshot: WeatherSnapshot, local: LocalDateTime): Boolean {
    val day = snapshot.today(local.toLocalDate())
    val sunrise = day?.sunrise?.let(::parseForecastTime)?.toLocalTime() ?: fallbackSunrise
    val sunset = day?.sunset?.let(::parseForecastTime)?.toLocalTime() ?: fallbackSunset
    val time = local.toLocalTime()
    return time < sunrise || time >= sunset
}

private fun rainLine(snapshot: WeatherSnapshot, local: LocalDateTime, nowMillis: Long, currentCode: Int?): String {
    val expected = snapshot.nextExpectedPrecipitation(RainSearchHours, local, nowMillis)
    if (expected != null) {
        val at = parseForecastTime(expected.time)
        val code = if (expected.isCurrent) {
            currentCode
        } else {
            snapshot.hourly.firstOrNull { parseForecastTime(it.time) == at?.startOfHour() }?.weatherCode
        }
        val kind = when {
            isThunderCode(code) -> "雷雨"
            isSnowCode(code) -> "雪"
            else -> "雨"
        }
        return if (expected.isCurrent || at == null) "今は$kind" else "${at.hour}時ごろ$kind"
    }
    // No amounts at all is not the same as no rain.
    val hasAmounts = snapshot.minutely15.any { it.precipitationMm != null } ||
        snapshot.hourly.fromHourOf(local).take(RainSearchHours).any { it.precipitationMm != null }
    if (!hasAmounts) return "雨 --"
    val chance = snapshot.maxPrecipitationProbabilityFromNow(RainSearchHours, local)
    return chance?.let { "雨なし $it%" } ?: "雨なし"
}
