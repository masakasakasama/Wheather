package com.example.weather.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal object UmbrellaScheduler {
    private const val ARMED = "armed"
    private const val LAST_DAY = "last_day"
    private const val ALARM_REQUEST_CODE = 7085
    const val WAKE = "wake"
    private fun prefs(context: Context) =
        context.getSharedPreferences("wake_umbrella", Context.MODE_PRIVATE)

    fun start(context: Context) {
        // NEXT_ALARM_CLOCK_CHANGED is registered-receiver-only. The periodic check
        // also covers a clock edited while this process was not running.
        ContextCompat.registerReceiver(
            context, UmbrellaReceiver(), IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "umbrella-alarm-check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AlarmCheckWorker>(15, TimeUnit.MINUTES).build(),
        )
        sync(context)
    }

    @Synchronized
    fun sync(context: Context, force: Boolean = false) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val prefs = prefs(context)
        val armed = prefs.getLong(ARMED, 0L)
        val next = try { alarms.nextAlarmClock?.triggerTime } catch (_: SecurityException) { null }
        val now = System.currentTimeMillis()
        val target = UmbrellaPolicy.target(armed, next, now)
        if (target > 0 && now >= target + UmbrellaPolicy.DELAY) {
            enqueue(context, target)
            return
        }
        if (!force && armed == target) return
        val operation = PendingIntent.getBroadcast(
            context, ALARM_REQUEST_CODE, Intent(context, UmbrellaReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(operation)
        prefs.edit().putLong(ARMED, target).apply()
        if (target == 0L) return
        val at = target + UmbrellaPolicy.DELAY
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
                return
            } catch (_: SecurityException) {
                // Special access can be revoked between the check and the call.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
    }

    private fun enqueue(context: Context, wake: Long) {
        val request = OneTimeWorkRequestBuilder<UmbrellaWorker>()
            .setInputData(workDataOf(WAKE to wake))
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }
            }.build()
        WorkManager.getInstance(context).enqueueUniqueWork("umbrella-$wake", ExistingWorkPolicy.KEEP, request)
    }

    fun eligible(context: Context, wake: Long): Boolean {
        val state = prefs(context)
        return state.getLong(ARMED, 0L) == wake && UmbrellaPolicy.due(
            wake, System.currentTimeMillis(), state.getString(LAST_DAY, null), ZoneId.systemDefault()
        )
    }

    @Synchronized
    fun finish(context: Context, wake: Long, sent: Boolean) {
        val state = prefs(context)
        if (state.getLong(ARMED, 0L) != wake) return
        val edit = state.edit().remove(ARMED)
        if (sent) {
            edit.putString(LAST_DAY, UmbrellaPolicy.day(System.currentTimeMillis(), ZoneId.systemDefault()).toString())
        }
        edit.apply()
        sync(context)
    }
}
