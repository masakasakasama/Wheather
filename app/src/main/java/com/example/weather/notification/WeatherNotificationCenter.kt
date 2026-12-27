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
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.WeatherSnapshot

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
        if (settings.rainNotificationsEnabled) {
            announce("rain_signature", NOTIFICATION_RAIN, rainAlert(snapshot, settings, System.currentTimeMillis()))
        }
        if (settings.disasterNotificationsEnabled) {
            announce("disaster_signature", NOTIFICATION_DISASTER, disasterAlert(disasterSummary))
        }
    }

    internal fun canPostUmbrella(): Boolean = canNotify() &&
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_WEATHER)?.importance != NotificationManager.IMPORTANCE_NONE

    internal fun postUmbrella(message: String) {
        ensureChannels()
        if (canPostUmbrella()) show(NOTIFICATION_UMBRELLA, "傘のお知らせ", message)
    }

    private fun announce(key: String, id: Int, alert: WeatherAlert?) {
        if (alert != null && shouldNotify(key, alert.signature)) show(id, alert.title, alert.text)
    }

    private fun shouldNotify(key: String, signature: String): Boolean {
        if (prefs.getString(key, null) == signature) return false
        prefs.edit().putString(key, signature).apply()
        return true
    }

    private fun show(id: Int, title: String, text: String) {
        if (!canNotify()) return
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

    private fun canNotify(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    companion object {
        private const val CHANNEL_WEATHER = "weather_alerts"
        private const val NOTIFICATION_UMBRELLA = 1003
        private const val NOTIFICATION_RAIN = 1001
        private const val NOTIFICATION_DISASTER = 1002
    }
}
