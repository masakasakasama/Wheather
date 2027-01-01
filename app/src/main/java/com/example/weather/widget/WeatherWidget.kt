package com.example.weather.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.example.weather.AppServices
import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetWeatherState
import com.example.weather.worker.WeatherRefreshWorker
import kotlinx.coroutines.flow.first
import java.time.Instant

internal fun installedWeatherWidgets(context: Context): Map<Int, String> = buildMap {
    val manager = AppWidgetManager.getInstance(context)
    for ((receiver, label) in listOf(
        WeatherWidgetReceiver::class.java to "横長",
        WeatherSquareWidgetReceiver::class.java to "2×2",
        LockWidgetTinyReceiver::class.java to "ロック画面（小）",
        LockWidgetWideReceiver::class.java to "ロック画面（横長）",
    )) {
        for (id in manager.getAppWidgetIds(ComponentName(context, receiver))) put(id, label)
    }
}

abstract class LocationWidget : GlanceAppWidget() {
    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        AppServices.cache.widgets.configure(mapOf(widgetId to WidgetMode.CURRENT), null)
    }

    /** Renders [content] for this widget's cached state and follows later commits. */
    internal suspend fun provideCachedContent(
        context: Context,
        id: GlanceId,
        content: @Composable (WidgetWeatherState) -> Unit,
    ) {
        AppServices.init(context)
        val updates = AppServices.cache.widgets.state(GlanceAppWidgetManager(context).getAppWidgetId(id))
        val first = updates.first()
        provideContent {
            // updateAll may reuse a live Glance composition. Follow commits instead of
            // capturing the first snapshot for the whole session.
            val weather by updates.collectAsState(initial = first)
            content(weather)
        }
    }
}

class WeatherWidget : LocationWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 72.dp),
            DpSize(220.dp, 110.dp),
            DpSize(320.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideCachedContent(context, id) { weather -> WeatherWidgetContent(weather) }
    }
}

abstract class CachedWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Host add/update only. Repository updateAll must not recursively request the network.
        WeatherRefreshWorker.onWidgetUpdate(context)
    }
}

class WeatherWidgetReceiver : CachedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

class WeatherSquareWidget : LocationWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideCachedContent(context, id) { weather ->
            // A clock rollover changes the render even when the forecast cache has not changed.
            val clockRevision = currentState(SquareWidgetClock.revision)
            val now = remember(weather, clockRevision) { Instant.now() }
            WeatherSquareWidgetContent(weather, now)
        }
    }
}

class WeatherSquareWidgetReceiver : CachedWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherSquareWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        SquareWidgetClockWorker.enqueue(context, redraw = false)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        SquareWidgetClockWorker.enqueue(context, redraw = false)
    }
}
