package com.example.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.example.weather.AppServices
import com.example.weather.MainActivity
import com.example.weather.R
import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.data.model.MonoIcon
import com.example.weather.data.model.isStale
import com.example.weather.worker.WeatherRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.Instant

internal enum class LockWidgetSize { TINY, WIDE }

/** Plain RemoteViews: the lock screen and always-on display get one fixed, one-colour view. */
internal fun lockWidgetViews(
    context: Context,
    size: LockWidgetSize,
    weather: WidgetWeatherState,
    now: Instant,
): RemoteViews {
    val content = lockWidgetContent(weather, now)
    val layout = if (size == LockWidgetSize.TINY) R.layout.lock_widget_tiny else R.layout.lock_widget_wide
    val views = RemoteViews(context.packageName, layout)
    val icon = content.icon
    views.setViewVisibility(R.id.lock_icon, if (icon == null) View.GONE else View.VISIBLE)
    icon?.let { views.setImageViewResource(R.id.lock_icon, it.drawable) }
    views.setTextViewText(R.id.lock_temperature, content.temperature)
    if (size == LockWidgetSize.TINY) {
        views.setTextViewText(R.id.lock_line, content.tinyLine)
    } else {
        views.setTextViewText(R.id.lock_place, content.place)
        views.setTextViewText(R.id.lock_high_low, content.highLow)
        views.setTextViewText(R.id.lock_line, content.rainLine)
    }
    views.setContentDescription(R.id.lock_root, content.description)
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
    views.setOnClickPendingIntent(R.id.lock_root, open)
    return views
}

private val MonoIcon.drawable: Int
    get() = when (this) {
        MonoIcon.CLEAR_DAY -> R.drawable.ic_lock_clear_day
        MonoIcon.CLEAR_NIGHT -> R.drawable.ic_lock_clear_night
        MonoIcon.PARTLY -> R.drawable.ic_lock_partly
        MonoIcon.CLOUDY -> R.drawable.ic_lock_cloudy
        MonoIcon.FOG -> R.drawable.ic_lock_fog
        MonoIcon.RAIN -> R.drawable.ic_lock_rain
        MonoIcon.SNOW -> R.drawable.ic_lock_snow
        MonoIcon.THUNDER -> R.drawable.ic_lock_thunder
    }

/** Draws both lock screen widgets from the cache, without touching the network. */
internal suspend fun redrawLockWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    for ((receiver, size) in listOf(
        LockWidgetTinyReceiver::class.java to LockWidgetSize.TINY,
        LockWidgetWideReceiver::class.java to LockWidgetSize.WIDE,
    )) {
        for (id in manager.getAppWidgetIds(ComponentName(context, receiver))) {
            val weather = AppServices.cache.widgets.state(id).first()
            manager.updateAppWidget(id, lockWidgetViews(context, size, weather, Instant.now()))
        }
    }
}

abstract class LockWidgetReceiver : AppWidgetProvider() {
    /** Also the 30-minute updatePeriodMillis tick, which moves the hour and the evening on. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        inBackground(context) {
            redrawLockWidgets(context)
            // Only for missing or old data: the redraw after a refresh must not request another.
            val now = System.currentTimeMillis()
            val outdated = appWidgetIds.any {
                AppServices.cache.widgets.state(it).first().snapshot?.isStale(now) != false
            }
            if (outdated) WeatherRefreshWorker.onWidgetUpdate(context)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        inBackground(context) {
            AppServices.cache.widgets.configure(appWidgetIds.associateWith { WidgetMode.CURRENT }, null)
        }
    }

    private fun inBackground(context: Context, block: suspend () -> Unit) {
        AppServices.init(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // A broadcast has about 10 seconds to finish.
                withTimeout(8_000) { block() }
            } catch (e: Exception) {
                Log.w("LockWidget", "Cannot update lock screen widget", e)
            } finally {
                pending.finish()
            }
        }
    }
}

class LockWidgetTinyReceiver : LockWidgetReceiver()

class LockWidgetWideReceiver : LockWidgetReceiver()
