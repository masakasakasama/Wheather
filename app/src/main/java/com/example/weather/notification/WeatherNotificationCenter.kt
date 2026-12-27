package com.example.weather.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.weather.MainActivity
import com.example.weather.R
import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.HourlyWeather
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
import com.example.weather.data.model.parseForecastTime
import com.example.weather.data.model.radarProviderName
import com.example.weather.data.model.intensityLabel
import com.example.weather.data.model.isRaining
import com.example.weather.data.model.outlook
import com.example.weather.data.model.startOfHour
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class WeatherNotificationCenter(
    private val context: Context,
) {
    private val prefs = context.getSharedPreferences("weather_notifications", Context.MODE_PRIVATE)

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_WEATHER,
            "天気通知",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "雨の接近、警報・注意報、台風などを通知します。"
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyWeatherEvents(
        snapshot: WeatherSnapshot,
        disasterSummary: DisasterSummary?,
        settings: NotificationSettings,
    ) {
        if (!canNotify()) return
        ensureChannels()
        if (settings.rainNotificationsEnabled) notifyRainIfNeeded(snapshot, settings)
        if (settings.disasterNotificationsEnabled) notifyDisasterIfNeeded(disasterSummary)
    }

    internal fun canPostUmbrella(): Boolean = canNotify() &&
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_WEATHER)?.importance != NotificationManager.IMPORTANCE_NONE

    internal fun postUmbrella(message: String) {
        ensureChannels()
        if (canPostUmbrella()) show(NOTIFICATION_UMBRELLA, "傘のお知らせ", message)
    }

    private fun notifyRainIfNeeded(snapshot: WeatherSnapshot, settings: NotificationSettings) {
        val radar = snapshot.freshRadarPrecipitation()
        if (radar?.isRaining() == true) {
            val signature =
                "${snapshot.location.forecastAreaKey()}:radar:${radar.observedAtMillis}:${radar.intensityLowerBoundMmPerHour}"
            if (!shouldNotify("rain_signature", signature)) return
            show(
                id = NOTIFICATION_RAIN,
                title = radar.intensityLabel(),
                text = "${snapshot.location.name.substringBefore(" (")}周辺のレーダー雨量 ${"%.1f".format(radar.intensityLowerBoundMmPerHour)}mm/h以上",
            )
            return
        }

        val amountThreshold = settings.rainAmountThresholdMm.coerceAtLeast(0.1)

        // Radar nowcast: the most reliable "rain within the hour" signal in Japan.
        val nowcastRain = snapshot.freshRadarNowcast()?.outlook(System.currentTimeMillis())?.firstRain
        val nowcastIntensity = nowcastRain?.intensityLowerBoundMmPerHour
        if (nowcastRain != null && nowcastIntensity != null && nowcastIntensity >= amountThreshold) {
            // One alert per 30-minute window; the onset estimate shifts every 5-minute refresh.
            val signature = "${snapshot.location.forecastAreaKey()}:nowcast:${nowcastRain.validAtMillis / (30 * 60 * 1000L)}"
            if (!shouldNotify("rain_signature", signature)) return
            val time = Instant.ofEpochMilli(nowcastRain.validAtMillis)
                .atZone(snapshot.forecastZoneId())
                .format(DateTimeFormatter.ofPattern("H:mm"))
            show(
                id = NOTIFICATION_RAIN,
                title = "${time}ごろ雨が降り出す見込み",
                text = "${snapshot.location.name.substringBefore(" (")} ${RadarPrecipitation(nowcastIntensity, 0L).intensityLabel()}" +
                    "（${snapshot.location.radarProviderName().orEmpty()}ナウキャスト ${"%.1f".format(nowcastIntensity)}mm/h以上）",
            )
            return
        }

        val rainHour = snapshot.hourly.nextNotificationHours(settings.rainLookAheadHours, snapshot).firstOrNull { hour ->
            val assessment = PrecipitationPolicy.assess(
                probabilityPercent = hour.precipitationProbability,
                amountMm = hour.precipitationMm,
                weatherCode = hour.weatherCode,
            )
            val meetsAmountThreshold = PrecipitationPolicy.isMeasurable(hour.precipitationMm, amountThreshold)
            val meetsProbabilityThreshold =
                (assessment.probabilityPercent ?: 0) >= settings.rainProbabilityThreshold
            meetsAmountThreshold || meetsProbabilityThreshold
        } ?: return

        val assessment = PrecipitationPolicy.assess(
            probabilityPercent = rainHour.precipitationProbability,
            amountMm = rainHour.precipitationMm,
            weatherCode = rainHour.weatherCode,
        )
        val signature =
            "${snapshot.location.forecastAreaKey()}:${rainHour.time}:${assessment.state}:${assessment.probabilityPercent}:${assessment.amountMm}"
        if (!shouldNotify("rain_signature", signature)) return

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
        show(
            id = NOTIFICATION_RAIN,
            title = title,
            text = "${formatDateHourLabel(rainHour.time)} 降水確率 $probability / 予想雨量 $amountNote",
        )
    }

    private fun notifyDisasterIfNeeded(summary: DisasterSummary?) {
        if (summary?.hasImportantInfo != true) return
        val signature = listOf(
            summary.officeName.orEmpty(),
            summary.warningHeadline.orEmpty(),
            summary.activeWarnings.joinToString("|"),
            summary.typhoons.joinToString("|") { it.displayLabel() },
        ).joinToString("#")
        if (!shouldNotify("disaster_signature", signature)) return

        val warningText = summary.activeWarnings.take(3).joinToString(" / ")
        val typhoonText = summary.typhoons.take(2).joinToString(" / ") { it.displayLabel() }
        val text = listOf(warningText, typhoonText, summary.warningHeadline)
            .filterNot { it.isNullOrBlank() }
            .joinToString(" / ")
            .ifBlank { "気象庁の重要情報があります。" }
        show(
            id = NOTIFICATION_DISASTER,
            title = "重要な気象情報",
            text = "${summary.officeName ?: "現在地周辺"}: $text",
        )
    }

    private fun shouldNotify(key: String, signature: String): Boolean {
        if (prefs.getString(key, null) == signature) return false
        prefs.edit().putString(key, signature).apply()
        return true
    }

    private fun show(id: Int, title: String, text: String) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_WEATHER)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun canNotify(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun List<HourlyWeather>.nextNotificationHours(
        count: Int,
        snapshot: WeatherSnapshot,
    ): List<HourlyWeather> {
        val now = LocalDateTime.now(snapshot.forecastZoneId()).startOfHour()
        return filter { hour ->
            parseForecastTime(hour.time)?.let { !it.isBefore(now) } == true
        }.take(count)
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

    companion object {
        private const val CHANNEL_WEATHER = "weather_alerts"
        private const val NOTIFICATION_UMBRELLA = 1003
        private const val NOTIFICATION_RAIN = 1001
        private const val NOTIFICATION_DISASTER = 1002
    }
}
