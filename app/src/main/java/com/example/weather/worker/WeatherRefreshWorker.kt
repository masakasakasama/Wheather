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
import com.example.weather.data.model.isDeviceLocation
import java.util.concurrent.TimeUnit

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        AppServices.init(applicationContext)
        // A host/configuration request updates widgets only, not app selection or alerts.
        if (inputData.getBoolean(WIDGET_ONLY, false)) {
            AppServices.repository.refreshWidgets()
            return Result.success()
        }
        val result = AppServices.repository.refresh()
        val snapshot = result.getOrNull()
        AppServices.repository.refreshWidgets(snapshot?.location?.takeUnless { it.isDeviceLocation() })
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

        fun onWidgetUpdate(context: Context, configurationChanged: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setInputData(workDataOf(WIDGET_ONLY to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            val policy = if (configurationChanged) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(WIDGET_ONLY, policy, request)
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
