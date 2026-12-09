package com.example.weather.ui

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.shortName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Reverse-geocoded names, keyed by ~100 m rounded coordinates, kept for the app session. */
private val placeNameCache = ConcurrentHashMap<String, String>()

/**
 * The name to show for [location]. Saved places use their own name. For the device
 * location the tab already says "現在地", so the header shows where that actually is
 * (e.g. "渋谷区"), looked up with the platform geocoder. Falls back to "現在地" while
 * loading or when no geocoder/name is available.
 */
@Composable
fun rememberDisplayPlaceName(location: WeatherLocation): String {
    val fallback = location.shortName()
    if (!location.isDeviceLocation()) return fallback
    val context = LocalContext.current.applicationContext
    val key = String.format(Locale.US, "%.3f,%.3f", location.latitude, location.longitude)
    val resolved by produceState(initialValue = placeNameCache[key], key) {
        if (value == null) {
            value = runCatching { reverseGeocode(context, location.latitude, location.longitude) }
                .getOrNull()
                ?.also { placeNameCache[key] = it }
        }
    }
    return resolved ?: fallback
}

private suspend fun reverseGeocode(context: Context, latitude: Double, longitude: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.JAPAN)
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
        withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull() }.getOrNull()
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
