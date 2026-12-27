package com.example.weather.data.repository

import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetStore
import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The widgets on the home screen. */
internal interface WidgetHost {
    fun installedIds(): Set<Int>

    suspend fun redraw()
}

/** Keeps the forecasts that the home screen widgets show up to date. */
internal class WidgetForecasts(
    private val host: WidgetHost,
    private val store: WidgetStore,
    private val forecasts: ForecastFetcher,
    private val currentLocation: suspend () -> WeatherLocation?,
    private val placeName: suspend (WeatherLocation) -> String?,
) {
    /** Refresh each requested source once, independently, never changing the app or notifications. */
    suspend fun refreshWidgets(refreshing: WeatherLocation?) = coroutineScope {
        val ids = host.installedIds()
        if (ids.isEmpty()) return@coroutineScope
        val settings = store.settings()
        // Resolve a cached/legacy reading in parallel with the fix. In particular,
        // a background location denial must not block names or a same-point retry.
        if (ids.any { settings.mode(it) == WidgetMode.CURRENT }) launch { refreshWidgetName() }
        for (mode in settings.needed(ids, refreshing)) launch {
            val request = store.begin(mode) ?: return@launch
            var target = request.base
            val snapshot = try {
                if (mode == WidgetMode.CURRENT) {
                    target = currentLocation()
                    if (target != null && store.markPreviousIfMoved(request, target)) updateWidgets()
                }
                target?.let { forecasts.fetch(it).snapshot }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            store.finish(request, target, snapshot)
            updateWidgets()
            if (mode == WidgetMode.CURRENT && snapshot != null) refreshWidgetName()
        }
    }

    // The first render never waits for Geocoder. Republish only a successfully
    // matched name, including when Glance has already ended its live composition.
    suspend fun refreshWidgetName() {
        if (store.resolveCurrentName(placeName)) updateWidgets()
    }

    suspend fun updateWidgets() = host.redraw()
}
