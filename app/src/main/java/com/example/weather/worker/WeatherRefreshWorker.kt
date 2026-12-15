package com.example.weather.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.workDataOf
import com.example.weather.AppServices
import java.util.concurrent.TimeUnit

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        AppServices.init(applicationContext)
        val result = AppServices.repository.refresh()
        // The repository updates both widget types after publication or failure.
        // Launcher requests should not send scheduled weather notifications.
        if (inputData.getBoolean(WIDGET_ONLY, false)) {
            return if (result.isSuccess) Result.success() else Result.failure()
        }
        val snapshot = result.getOrNull()
        val disasterSummary = snapshot?.let {
            AppServices.disasterClient.fetchSummary(it.location).getOrNull()
        }
        if (snapshot != null) {
            val settings = AppServices.cache.readNotificationSettingsOnce()
            AppServices.notificationCenter.notifyWeatherEvents(snapshot, disasterSummary, settings)
        }
        return if (result.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val UNIQUE_NAME = "weather_refresh"
        private const val WIDGET_ONLY = "weather_widget_once"

        fun onWidgetUpdate(context: Context) {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInputData(workDataOf(WIDGET_ONLY to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WIDGET_ONLY, ExistingWorkPolicy.KEEP, request)
        }

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
