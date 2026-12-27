package com.example.weather.location

import android.content.Context
import android.location.Geocoder
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Device fixes use exact coordinates: even a short move can cross a municipal boundary. */
private val placeNameCache = ConcurrentHashMap<String, String>()

internal fun WeatherLocation.nameKey(locale: Locale): String =
    if (isDeviceLocation()) "${locale.language}:$latitude,$longitude"
    else locale.language + String.format(Locale.US, "%.3f,%.3f", latitude, longitude)

internal fun cachedPlaceName(nameKey: String): String? = placeNameCache[nameKey]

/** A display name is not the device-location identity. Cache real successes only. */
internal suspend fun resolvePlaceName(
    context: Context,
    location: WeatherLocation,
    locale: Locale = Locale.JAPAN,
): String? {
    val key = location.nameKey(locale)
    placeNameCache[key]?.let { return it }
    val name = try {
        withTimeoutOrNull(4_000L) {
            reverseGeocode(context, location.latitude, location.longitude, locale)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    return name?.takeUnless { it == "現在地" || it == "前回の地点" }
        ?.also { placeNameCache[key] = it }
}

/**
 * Municipality for the header ("渋谷区", "横浜市"). Falls back to finer, then coarser
 * address parts; null when the geocoder returned nothing usable.
 */
internal fun placeLabel(locality: String?, subLocality: String?, subAdminArea: String?, adminArea: String?): String? =
    listOf(locality, subLocality, subAdminArea, adminArea)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()

private suspend fun reverseGeocode(context: Context, latitude: Double, longitude: Double, locale: Locale): String? {
    if (!Geocoder.isPresent()) return null
    val address = Geocoder(context, locale).firstAddressAt(latitude, longitude)
    return address?.let {
        placeLabel(
            locality = it.locality,
            subLocality = it.subLocality,
            subAdminArea = it.subAdminArea,
            adminArea = it.adminArea,
        )
    }
}
