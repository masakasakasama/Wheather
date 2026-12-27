package com.example.weather.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.weather.AppServices
import com.example.weather.data.model.sameForecastPlaceAs
import kotlinx.coroutines.CancellationException

class UmbrellaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Recheck the stored target instead of trusting an obsolete broadcast.
        UmbrellaScheduler.sync(context.applicationContext, force = true)
    }
}

class AlarmCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        UmbrellaScheduler.sync(applicationContext)
        return Result.success()
    }
}

class UmbrellaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val wake = inputData.getLong(UmbrellaScheduler.WAKE, 0L)
        if (wake <= 0L) return Result.success()
        val sent = try {
            deliver(wake)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Never fall back to a stale snapshot or retry a failed morning forecast.
            false
        }
        UmbrellaScheduler.finish(applicationContext, wake, sent)
        return Result.success()
    }

    private suspend fun deliver(wake: Long): Boolean {
        val center = AppServices.notificationCenter
        if (!UmbrellaScheduler.eligible(applicationContext, wake) || !center.canPostUmbrella()) return false
        if (!AppServices.cache.readNotificationSettingsOnce().rainNotificationsEnabled) return false
        val repository = AppServices.repository
        suspend fun currentPlace() = UmbrellaPolicy.place(
            AppServices.cache.readSavedLocationsOnce(),
            repository.selectedLocationOnce(),
        )
        val place = currentPlace()
        val forecast = repository.umbrellaForecast(place)
        if (!place.sameForecastPlaceAs(currentPlace())) return false
        val message = UmbrellaPolicy.message(forecast, System.currentTimeMillis()) ?: return false
        if (!UmbrellaScheduler.eligible(applicationContext, wake) ||
            !AppServices.cache.readNotificationSettingsOnce().rainNotificationsEnabled) return false
        center.postUmbrella(message)
        return true
    }
}
