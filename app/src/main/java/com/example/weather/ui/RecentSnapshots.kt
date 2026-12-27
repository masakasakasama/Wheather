package com.example.weather.ui

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.sameForecastPlaceAs

/** Last forecast of each recently shown place, newest last; memory only. */
internal class RecentSnapshots(private val limit: Int) {
    private val snapshots = ArrayDeque<WeatherSnapshot>()

    fun remember(snapshot: WeatherSnapshot) {
        snapshots.removeAll { it.location.sameForecastPlaceAs(snapshot.location) }
        snapshots.addLast(snapshot)
        while (snapshots.size > limit) snapshots.removeFirst()
    }

    fun latestFor(location: WeatherLocation): WeatherSnapshot? =
        snapshots.lastOrNull { it.location.sameForecastPlaceAs(location) }
}
