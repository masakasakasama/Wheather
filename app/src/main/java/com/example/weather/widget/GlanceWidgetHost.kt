package com.example.weather.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.example.weather.data.repository.WidgetHost

internal class GlanceWidgetHost(private val context: Context) : WidgetHost {
    override fun installedIds(): Set<Int> = installedWeatherWidgets(context).keys

    override suspend fun redraw() {
        WeatherWidget().updateAll(context)
        WeatherSquareWidget().updateAll(context)
        SquareWidgetClock.schedule(context)
        redrawLockWidgets(context)
    }
}
