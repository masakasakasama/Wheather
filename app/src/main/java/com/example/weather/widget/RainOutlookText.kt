package com.example.weather.widget

import com.example.weather.data.model.ExpectedPrecipitation
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.PrecipitationSource
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.intensityLabel
import com.example.weather.data.model.maxPrecipitationProbabilityFromNow
import com.example.weather.data.model.nextExpectedPrecipitation
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.radarProviderName
import com.example.weather.data.model.zoneOrTokyo
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val MonthDayFormat = DateTimeFormatter.ofPattern("M/d")

private fun List<HourlyWeather>.forDate(date: String): List<HourlyWeather> = filter { hour ->
    parseForecastTime(hour.time)?.toLocalDate()?.toString() == date
}

internal fun expectedPrecipitationText(snapshot: WeatherSnapshot, expected: ExpectedPrecipitation): String {
    if (expected.isCurrent) {
        return expected.radarPrecipitation?.let { radar ->
            "現在、${radar.intensityLabel()}（レーダー ${radar.intensityLowerBoundMmPerHour.oneDecimal()}mm/h以上）"
        } ?: "現在、雨が降っています（直近${expected.periodMinutes}分 ${expected.amountMm.mmText()}）"
    }
    if (expected.source == PrecipitationSource.NOWCAST) {
        val provider = snapshot.location.radarProviderName().orEmpty()
        val rate = expected.amountMm.oneDecimal()
        return "${formatDateMinuteLabel(expected.time)}ごろから雨の見込み（${provider}ナウキャスト ${rate}mm/h以上）"
    }
    val date = expected.time.take(10)
    val dailyTotal = snapshot.daily.firstOrNull { it.date == date }
        .effectivePrecipitationSum(snapshot.hourly.forDate(date))
    val period = if (expected.periodMinutes == 60) "その1時間" else "その${expected.periodMinutes}分"
    val dailyDetail = dailyTotal?.let { " / ${formatDateShort(date)}一日合計 ${it.mmText()}" }.orEmpty()
    return "${formatDateMinuteLabel(expected.time)}ごろから雨予報（$period ${expected.amountMm.mmText()}$dailyDetail）"
}

internal fun nextRainText(snapshot: WeatherSnapshot): String {
    snapshot.nextExpectedPrecipitation(maxHours = 48)?.let { return expectedPrecipitationText(snapshot, it) }
    val maxProbability = snapshot.maxPrecipitationProbabilityFromNow(maxHours = 48)
    val nextHours = snapshot.hourly.fromHourOf(LocalDateTime.now(zoneOrTokyo(snapshot.timezone))).take(48)
    val hasAmountData = snapshot.minutely15.any { it.precipitationMm != null } ||
        nextHours.any { it.precipitationMm != null }
    return when {
        !hasAmountData -> "48時間の雨量データなし${maxProbability?.let { "（確率最大$it%）" }.orEmpty()}"
        maxProbability != null -> "48時間の予想雨量は0.0mm（確率最大$maxProbability%）"
        else -> "48時間の雨予報はありません"
    }
}

private fun formatDateShort(date: String): String = runCatching {
    LocalDate.parse(date).format(MonthDayFormat)
}.getOrDefault(date)

private fun formatDateMinuteLabel(time: String): String {
    val parsed = parseForecastTime(time) ?: return "--"
    val displayHour = when {
        parsed.hour == 0 -> 12
        parsed.hour > 12 -> parsed.hour - 12
        else -> parsed.hour
    }
    val period = if (parsed.hour < 12) "AM" else "PM"
    val minute = parsed.minute.toString().padStart(2, '0')
    return "${parsed.format(MonthDayFormat)} $period $displayHour:$minute"
}
