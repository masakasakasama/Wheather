package com.example.weather.data.cache

import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.distanceKm
import com.example.weather.data.model.enforcePrecipitationConsistency
import com.example.weather.data.model.forecastZoneId
import com.example.weather.data.model.fromHourOf
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.isDeviceLocation
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val MaxPlaces = 12
private const val MaxAgeMillis = 3 * 24 * 60 * 60_000L
private const val MaxDeviceMoveKm = 20.0
private const val Extension = "json"

/**
 * The last forecast of each place, one JSON file per place, so a place can be shown at once while it refreshes.
 *
 * Not DataStore: every preferences edit rewrites the whole file, and snapshots are large.
 * A failed read or write only loses the cached copy and is never reported to the caller.
 */
internal class ForecastArchive(private val directory: File, private val json: Json) {
    private val mutex = Mutex()
    private val memory = mutableMapOf<String, WeatherSnapshot>()

    /** Keeps [snapshot] unless one at least as new is already stored for its place. */
    suspend fun remember(snapshot: WeatherSnapshot) = guarded(Unit) {
        val key = snapshot.location.identityKey()
        val stored = read(key)
        if (stored == null || stored.updatedAtMillis < snapshot.updatedAtMillis) {
            memory[key] = snapshot
            write(key, snapshot)
            trim()
        }
    }

    /**
     * A forecast still worth showing for [location]: at most three days old and reaching the current hour.
     * The device location also accepts one made within 20 km; it then has to be labelled as the previous place.
     */
    suspend fun latestFor(location: WeatherLocation, nowMillis: Long = System.currentTimeMillis()): WeatherSnapshot? =
        guarded(null) {
            read(location.identityKey())?.enforcePrecipitationConsistency()?.takeIf { stored ->
                val now = Instant.ofEpochMilli(nowMillis).atZone(stored.forecastZoneId()).toLocalDateTime()
                nowMillis - stored.updatedAtMillis <= MaxAgeMillis &&
                    stored.hourly.fromHourOf(now).isNotEmpty() &&
                    (!location.isDeviceLocation() || stored.location.isNear(location))
            }
        }

    /** Drops the forecasts of places that are no longer saved. */
    suspend fun retainOnly(places: List<WeatherLocation>) = guarded(Unit) {
        val keys = places.map { it.identityKey() }.toSet()
        memory.keys.retainAll(keys)
        directory.listFiles().orEmpty()
            .filterNot { it.nameWithoutExtension in keys }
            .forEach { it.delete() }
    }

    private suspend fun <T> guarded(fallback: T, block: () -> T): T = withContext(Dispatchers.IO) {
        // The block cannot suspend, so this never swallows a CancellationException.
        mutex.withLock { runCatching(block).getOrDefault(fallback) }
    }

    private fun file(key: String) = File(directory, "$key.$Extension")

    private fun read(key: String): WeatherSnapshot? {
        memory[key]?.let { return it }
        val file = file(key).takeIf { it.isFile } ?: return null
        return runCatching { json.decodeFromString<WeatherSnapshot>(file.readText()) }
            .onSuccess { memory[key] = it }
            .onFailure { file.delete() }
            .getOrNull()
    }

    private fun write(key: String, snapshot: WeatherSnapshot) {
        directory.mkdirs()
        // Renamed into place so that a killed process never leaves half a forecast behind.
        val temporary = File(directory, "$key.tmp")
        temporary.writeText(json.encodeToString(snapshot))
        if (!temporary.renameTo(file(key))) temporary.delete()
    }

    private fun trim() {
        val keys = directory.listFiles().orEmpty().filter { it.extension == Extension }.map { it.nameWithoutExtension }
        if (keys.size <= MaxPlaces) return
        keys.sortedByDescending { read(it)?.updatedAtMillis ?: Long.MIN_VALUE }
            .drop(MaxPlaces)
            .forEach {
                memory.remove(it)
                file(it).delete()
            }
    }

    private fun WeatherLocation.isNear(other: WeatherLocation): Boolean =
        distanceKm(latitude, longitude, other.latitude, other.longitude) <= MaxDeviceMoveKm
}
