package com.example.weather.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.weather.AppServices
import com.example.weather.data.model.forecastZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

internal object SquareWidgetClock {
    val revision = longPreferencesKey("square_rollover_revision")
    const val ROLLOVER_ACTION = "com.example.weather.widget.ROLLOVER"
    private val mutex = Mutex()
    private var scheduled: Instant? = null

    fun widgetIds(context: Context): IntArray = AppWidgetManager.getInstance(context).getAppWidgetIds(
        ComponentName(context, WeatherSquareWidgetReceiver::class.java),
    )

    private fun alarmIntent(context: Context, flag: Int) = PendingIntent.getBroadcast(
        context, 0, Intent(context, SquareWidgetClockReceiver::class.java).setAction(ROLLOVER_ACTION),
        PendingIntent.FLAG_IMMUTABLE or flag,
    )

    suspend fun schedule(context: Context, redraw: Boolean = false) {
        try {
            mutex.withLock {
                val manager = context.getSystemService(AlarmManager::class.java) ?: return
                val zones = widgetIds(context).asList().mapNotNull {
                    AppServices.cache.widgets.state(it).first().snapshot?.forecastZoneId()
                }.distinct()
                val now = Instant.now()
                val boundary = nextSquareWidgetBoundary(now, zones)
                if (boundary == null) {
                    alarmIntent(context, PendingIntent.FLAG_NO_CREATE)?.let { manager.cancel(it) }
                    scheduled = null
                    return
                }
                // Do not replace an already-due, still-batched alarm before it can request an offline redraw.
                if (!redraw && scheduled?.let { !it.isAfter(now) } == true) return
                if (!redraw && boundary == scheduled) return
                // The widget doesn't wake a sleeping phone and needs no exact-alarm permission.
                val pending = checkNotNull(alarmIntent(context, PendingIntent.FLAG_UPDATE_CURRENT))
                manager.setAndAllowWhileIdle(AlarmManager.RTC, boundary.toEpochMilli(), pending)
                scheduled = boundary
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SquareWidgetClock", "Cannot schedule best-effort widget redraw", e)
        }
    }
}

class SquareWidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            SquareWidgetClock.ROLLOVER_ACTION, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            -> SquareWidgetClockWorker.enqueue(context, redraw = true)
        }
    }
}

/** No location, notification, or network work: read the existing widget cache and render it. */
class SquareWidgetClockWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        AppServices.init(context)
        val redraw = inputData.getBoolean(REDRAW, false)
        try {
            if (redraw) {
                val widget = WeatherSquareWidget()
                val glanceManager = GlanceAppWidgetManager(context)
                for (widgetId in SquareWidgetClock.widgetIds(context)) {
                    val id = try {
                        glanceManager.getGlanceIdBy(widgetId)
                    } catch (_: IllegalArgumentException) {
                        continue // Removed between querying the host and updating its view.
                    }
                    updateAppWidgetState(context, id) { prefs ->
                        prefs[SquareWidgetClock.revision] = (prefs[SquareWidgetClock.revision] ?: 0L) + 1L
                    }
                    widget.update(context, id)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SquareWidgetClock", "Cannot redraw cached square widget", e)
            return Result.retry()
        } finally {
            SquareWidgetClock.schedule(context, redraw)
        }
        return Result.success()
    }

    companion object {
        private const val REDRAW = "redraw"
        internal fun enqueue(context: Context, redraw: Boolean) {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<SquareWidgetClockWorker>()
                    .setInputData(workDataOf(REDRAW to redraw)).build(),
            )
        }
    }
}
