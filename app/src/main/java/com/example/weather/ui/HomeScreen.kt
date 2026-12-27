package com.example.weather.ui

import androidx.compose.runtime.Composable
import com.example.weather.WeatherUiState
import com.example.weather.data.model.ExpectedPrecipitation
import com.example.weather.data.model.HourlyWeather
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.TokyoZone
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.effectivePrecipitationSum
import com.example.weather.data.model.intensityLabel
import com.example.weather.data.model.maxPrecipitationProbabilityFromNow
import com.example.weather.data.model.nextExpectedPrecipitation
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.radarProviderName
import com.example.weather.data.model.PrecipitationSource
import com.example.weather.data.model.startOfHour
import com.example.weather.data.model.zoneOrTokyo
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    state: WeatherUiState,
    appVersionName: String,
    onRefresh: () -> Unit,
    onUseDeviceLocation: () -> Unit,
    onSelectLocation: (WeatherLocation) -> Unit,
    onSearchLocations: (String) -> Unit,
    onMoveLocation: (WeatherLocation, Int) -> Unit,
    onDeleteLocation: (WeatherLocation) -> Unit,
    onUpdateNotificationSettings: (NotificationSettings) -> Unit,
    onCheckUpdate: () -> Unit,
    onDismissUpdateCheckMessage: () -> Unit,
    onDismissError: () -> Unit,
) {
    RedesignedHomeScreen(
        state = state,
        appVersionName = appVersionName,
        onRefresh = onRefresh,
        onUseDeviceLocation = onUseDeviceLocation,
        onSelectLocation = onSelectLocation,
        onSearchLocations = onSearchLocations,
        onMoveLocation = onMoveLocation,
        onDeleteLocation = onDeleteLocation,
        onUpdateNotificationSettings = onUpdateNotificationSettings,
        onCheckUpdate = onCheckUpdate,
        onDismissUpdateCheckMessage = onDismissUpdateCheckMessage,
        onDismissError = onDismissError,
    )
}

fun List<HourlyWeather>.nextHours(count: Int, timezone: String = "Asia/Tokyo"): List<HourlyWeather> {
    val zone = zoneOrTokyo(timezone)
    val now = LocalDateTime.now(zone).startOfHour()
    return filter { hour -> parseForecastTime(hour.time)?.let { !it.isBefore(now) } == true }.take(count)
}

fun List<HourlyWeather>.forDate(date: String): List<HourlyWeather> = filter { hour ->
    parseForecastTime(hour.time)?.toLocalDate()?.toString() == date
}

fun expectedPrecipitationText(snapshot: WeatherSnapshot, expected: ExpectedPrecipitation): String {
    if (expected.isCurrent) {
        return expected.radarPrecipitation?.let { radar ->
            "現在、${radar.intensityLabel()}（レーダー ${radar.intensityLowerBoundMmPerHour.oneDecimal()}mm/h以上）"
        } ?: "現在、雨が降っています（直近${expected.periodMinutes}分 ${expected.amountMm.legacyMmText()}）"
    }
    if (expected.source == PrecipitationSource.NOWCAST) {
        return "${formatDateMinuteLabel(expected.time)}ごろから雨の見込み（${snapshot.location.radarProviderName().orEmpty()}ナウキャスト ${expected.amountMm.oneDecimal()}mm/h以上）"
    }
    val date = expected.time.take(10)
    val dailyTotal = snapshot.daily.firstOrNull { it.date == date }.effectivePrecipitationSum(snapshot.hourly.forDate(date))
    val period = if (expected.periodMinutes == 60) "その1時間" else "その${expected.periodMinutes}分"
    val dailyDetail = dailyTotal?.let { " / ${formatDateShort(date)}一日合計 ${it.legacyMmText()}" }.orEmpty()
    return "${formatDateMinuteLabel(expected.time)}ごろから雨予報（$period ${expected.amountMm.legacyMmText()}$dailyDetail）"
}

fun nextRainText(snapshot: WeatherSnapshot): String {
    snapshot.nextExpectedPrecipitation(maxHours = 48)?.let { return expectedPrecipitationText(snapshot, it) }
    val maxProbability = snapshot.maxPrecipitationProbabilityFromNow(maxHours = 48)
    val hasAmountData = snapshot.minutely15.any { it.precipitationMm != null } || snapshot.hourly.nextHours(48, snapshot.timezone).any { it.precipitationMm != null }
    return when {
        !hasAmountData -> "48時間の雨量データなし${maxProbability?.let { "（確率最大$it%）" }.orEmpty()}"
        maxProbability != null -> "48時間の予想雨量は0.0mm（確率最大$maxProbability%）"
        else -> "48時間の雨予報はありません"
    }
}

fun formatHourMinute(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis)
    .atZone(TokyoZone)
    .format(DateTimeFormatter.ofPattern("HH:mm"))

fun formatDateShort(date: String): String = runCatching {
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("M/d"))
}.getOrDefault(date)

fun formatDateMinuteLabel(time: String): String {
    val parsed = parseForecastTime(time) ?: return "--"
    val displayHour = when {
        parsed.hour == 0 -> 12
        parsed.hour > 12 -> parsed.hour - 12
        else -> parsed.hour
    }
    return "${parsed.format(DateTimeFormatter.ofPattern("M/d"))} ${if (parsed.hour < 12) "AM" else "PM"} $displayHour:${parsed.minute.toString().padStart(2, '0')}"
}

fun Double.oneDecimal(): String = "%.1f".format(this)
private fun Double?.legacyMmText(): String = this?.let { "${it.oneDecimal()}mm" } ?: "--mm"
