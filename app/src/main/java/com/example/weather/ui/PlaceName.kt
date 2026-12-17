package com.example.weather.ui

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Device fixes use exact coordinates: even a short move can cross a municipal boundary. */
private val placeNameCache = ConcurrentHashMap<String, String>()

private fun WeatherLocation.nameKey(locale: Locale): String =
    if (isDeviceLocation()) "${locale.language}:$latitude,$longitude"
    else locale.language + String.format(Locale.US, "%.3f,%.3f", latitude, longitude)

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
 * The name to show for [location]. Saved places use their own name. For the device
 * location the tab already says "現在地", so the header shows where that actually is
 * (e.g. "渋谷区"), looked up with the platform geocoder. Falls back to "現在地" while
 * loading or when no geocoder/name is available.
 */
@Composable
fun rememberDisplayPlaceName(location: WeatherLocation): String {
    val fallback = location.displayCity()
    val device = location.isDeviceLocation()
    if (!device && (location.isInJapan() || fallback.none { it in 'ァ'..'ヿ' })) return fallback
    val locale = if (device) Locale.JAPAN else Locale.ENGLISH
    val context = LocalContext.current.applicationContext
    val cacheKey = location.nameKey(locale)
    // produceState alone retains the previous value until the next coroutine starts.
    return key(cacheKey) {
        val resolved by produceState(initialValue = placeNameCache[cacheKey]) {
            if (value == null) value = resolvePlaceName(context, location, locale)
        }
        resolved ?: fallback
    }
}

private suspend fun reverseGeocode(context: Context, latitude: Double, longitude: Double, locale: Locale): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, locale)
    val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        suspendCancellableCoroutine { continuation ->
            geocoder.getFromLocation(
                latitude,
                longitude,
                1,
                object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                },
            )
        }
    } else {
        runInterruptible(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }
    }
    return address?.let {
        HomePresentation.placeLabel(
            locality = it.locality,
            subLocality = it.subLocality,
            subAdminArea = it.subAdminArea,
            adminArea = it.adminArea,
        )
    }
}
