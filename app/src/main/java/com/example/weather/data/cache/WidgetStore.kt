package com.example.weather.data.cache

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.identityKey
import com.example.weather.data.model.isDeviceLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class WidgetMode { CURRENT, BASE }

internal data class WidgetSettings(
    val places: List<WeatherLocation>,
    val base: WeatherLocation?,
    val baseIds: Set<Int>,
) {
    // Absence, including every pre-upgrade ID, means CURRENT.
    fun mode(id: Int) = if (id in baseIds) WidgetMode.BASE else WidgetMode.CURRENT

    fun needed(ids: Collection<Int>, refreshing: WeatherLocation?): Set<WidgetMode> =
        ids.mapTo(mutableSetOf(), ::mode).filterTo(mutableSetOf()) {
            when (it) {
                WidgetMode.BASE -> base != null && base != refreshing
                WidgetMode.CURRENT -> refreshing?.isDeviceLocation() != true
            }
        }
}

internal data class WidgetRequest(val mode: WidgetMode, val base: WeatherLocation?, val generation: Long)

/**
 * Both providers share two bounded forecast slots, not the app's selected_location.
 * Read settings and data together so a mode/base change can never relabel a stale city.
 */
internal class WidgetStore(
    private val store: DataStore<Preferences>,
    private val json: Json,
    private val savedPlaces: (Preferences) -> List<WeatherLocation>,
    private val decode: (String) -> WeatherSnapshot?,
) {
    private val baseKey = stringPreferencesKey("widget_base_identity")
    private val baseIds = stringSetPreferencesKey("widget_base_ids")
    private val app = stringPreferencesKey("weather_snapshot")
    private val nameLock = Mutex()
    private val nameCoordinates = stringPreferencesKey("widget_current_name_coordinates")
    private val deviceName = stringPreferencesKey("widget_current_name")
    private val oldDevice = stringPreferencesKey("widget_last_device")
    private val oldPinned = stringPreferencesKey("widget_last_pinned")
    private val slots = WidgetMode.entries.associateWith { mode ->
        val prefix = "widget_${mode.name.lowercase()}"
        Slot(stringPreferencesKey(prefix), booleanPreferencesKey("${prefix}_failed"), longPreferencesKey("${prefix}_epoch"))
    }

    private class Slot(
        val snapshot: Preferences.Key<String>,
        val failed: Preferences.Key<Boolean>,
        val epoch: Preferences.Key<Long>,
    ) {
        fun advance(p: MutablePreferences): Long = ((p[epoch] ?: 0L) + 1).also { p[epoch] = it }
    }

    private fun Preferences.settings(): WidgetSettings {
        val places = savedPlaces(this).filterNot { it.isDeviceLocation() }
        return WidgetSettings(
            places, places.firstOrNull { it.identityKey() == this[baseKey] },
            this[baseIds].orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
        )
    }

    suspend fun settings() = store.data.first().settings()

    /** Only change IDs actually edited. No implicit default city, even if the list is reordered. */
    suspend fun configure(modes: Map<Int, WidgetMode>, newBaseKey: String?): Boolean {
        var applied = false
        store.edit { p ->
            val before = p.settings()
            if (newBaseKey != null && before.places.none { it.identityKey() == newBaseKey }) return@edit
            if (newBaseKey == null && before.base == null && WidgetMode.BASE in modes.values) return@edit
            if (newBaseKey != null && newBaseKey != p[baseKey]) {
                clearBase(p)
                p[baseKey] = newBaseKey
            }
            val ids = p[baseIds].orEmpty().toMutableSet()
            modes.forEach { (id, mode) ->
                if (mode == WidgetMode.BASE) ids.add(id.toString()) else ids.remove(id.toString())
            }
            p[baseIds] = ids
            applied = true
        }
        return applied
    }

    fun removeMissingBase(p: MutablePreferences) {
        if (p[baseKey] != null && p.settings().base == null) clearBase(p)
    }

    private fun clearBase(p: MutablePreferences) {
        val slot = slots.getValue(WidgetMode.BASE)
        slot.advance(p)
        p.remove(slot.snapshot)
        p.remove(slot.failed)
        p.remove(baseKey)
    }

    private fun WidgetMode.matches(place: WeatherLocation, p: Preferences): Boolean =
        if (this == WidgetMode.CURRENT) place.isDeviceLocation() else p.settings().base == place

    private fun cached(p: Preferences, mode: WidgetMode): WeatherSnapshot? {
        val slot = slots.getValue(mode)
        p[slot.snapshot]?.let(decode)?.takeIf { mode.matches(it.location, p) }?.let { return it }
        // Before the first refresh reuse v1.0.85 data only if its actual source matches.
        val backup = if (mode == WidgetMode.CURRENT) oldDevice else oldPinned
        return listOfNotNull(p[app], p[backup]).mapNotNull(decode)
            .filter { mode.matches(it.location, p) }.maxByOrNull { it.updatedAtMillis }
    }

    // identityKey() intentionally collapses every device fix. A label must match the
    // actual forecast coordinates instead, including on upgrades and process restarts.
    private fun WeatherLocation.coordinates() = "$latitude,$longitude"

    private fun Preferences.nameFor(place: WeatherLocation): String? =
        this[deviceName]?.takeIf { place.isDeviceLocation() && this[nameCoordinates] == place.coordinates() }

    /** Resolve outside the DataStore transaction. Neither a late reply nor a failure
     * can replace a newer city's name, change the forecast timestamp or certify a fix. */
    suspend fun resolveCurrentName(resolve: suspend (WeatherLocation) -> String?): Boolean = nameLock.withLock {
        val before = store.data.first()
        val place = cached(before, WidgetMode.CURRENT)?.location ?: return@withLock false
        if (before.nameFor(place) != null) return@withLock false
        val name = resolve(place)?.trim()?.takeIf { it.isNotEmpty() && it != place.name && it != "前回の地点" }
            ?: return@withLock false
        var changed = false
        store.edit { p ->
            if (cached(p, WidgetMode.CURRENT)?.location != place) return@edit
            p[nameCoordinates] = place.coordinates()
            p[deviceName] = name
            changed = true
        }
        changed
    }

    fun state(id: Int) = store.data.map { p ->
        val settings = p.settings()
        val mode = settings.mode(id)
        val slot = slots.getValue(mode)
        val snapshot = cached(p, mode)
        val target = if (mode == WidgetMode.BASE) settings.base else snapshot?.location
        val failed = p[slot.failed] == true
        if (target == null) WidgetWeatherState(null, null, false, failed, mode)
        else {
            // v1.0.85 background forecasts could be made from an old GPS fix.
            // Reuse that reading immediately, but do not certify it as a fresh fix.
            val legacyDevice = mode == WidgetMode.CURRENT && p[slot.snapshot] == null
            widgetState(target, snapshot, null, failed, legacyDevice).copy(
                mode = mode,
                devicePlaceName = p.nameFor(target),
            )
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Preserve an old device reading as previous while the new fix's request is in flight. */
    fun deviceMoved(p: MutablePreferences, location: WeatherLocation) {
        val slot = slots.getValue(WidgetMode.CURRENT)
        slot.advance(p)
        val last = cached(p, WidgetMode.CURRENT) ?: return
        if (last.location != location) p[slot.failed] = true
    }

    fun onAppResult(p: MutablePreferences, location: WeatherLocation, snapshot: WeatherSnapshot?) {
        val mode = if (location.isDeviceLocation()) WidgetMode.CURRENT else WidgetMode.BASE
        if (!mode.matches(location, p)) return
        val slot = slots.getValue(mode)
        slot.advance(p)
        commit(p, mode, snapshot)
    }

    suspend fun begin(mode: WidgetMode): WidgetRequest? {
        var request: WidgetRequest? = null
        store.edit { p ->
            val base = if (mode == WidgetMode.BASE) p.settings().base ?: return@edit else null
            request = WidgetRequest(mode, base, slots.getValue(mode).advance(p))
        }
        return request
    }

    /** A worker can observe a move before the replacement forecast is ready. */
    suspend fun markPreviousIfMoved(request: WidgetRequest, fix: WeatherLocation): Boolean {
        val slot = slots.getValue(WidgetMode.CURRENT)
        var changed = false
        store.edit { p ->
            if (request.mode != WidgetMode.CURRENT || p[slot.epoch] != request.generation) return@edit
            val last = cached(p, WidgetMode.CURRENT) ?: return@edit
            if (last.location != fix && p[slot.failed] != true) {
                p[slot.failed] = true
                changed = true
            }
        }
        return changed
    }

    suspend fun finish(request: WidgetRequest, target: WeatherLocation?, snapshot: WeatherSnapshot?) {
        store.edit { p ->
            if (p[slots.getValue(request.mode).epoch] != request.generation) return@edit
            if (target != null && !request.mode.matches(target, p)) return@edit
            if (snapshot != null && snapshot.location != target) return@edit
            commit(p, request.mode, snapshot)
        }
    }

    private fun commit(p: MutablePreferences, mode: WidgetMode, snapshot: WeatherSnapshot?) {
        val slot = slots.getValue(mode)
        if (snapshot == null) {
            p[slot.failed] = true
            return
        }
        val last = p[slot.snapshot]?.let(decode)
        if (last != null && last.updatedAtMillis > snapshot.updatedAtMillis) return
        p[slot.snapshot] = json.encodeToString(snapshot)
        p.remove(slot.failed)
    }
}
