package com.example.weather.data.api

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.example.weather.data.model.PlaceCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Forward search with the phone's own geocoder (Google on most devices), which
 * tolerates misspellings and katakana variants such as "ハイデルベルグ".
 * Returns nothing when the device has no geocoder.
 */
class PlatformPlaceSearch(private val context: Context) {
    suspend fun search(query: String): List<PlaceCandidate> {
        val normalized = query.trim()
        if (normalized.length < 2 || !Geocoder.isPresent()) return emptyList()
        val addresses = withTimeoutOrNull(8_000) { lookup(normalized) }.orEmpty()
        return addresses.mapNotNull { it.toCandidate() }
    }

    private suspend fun lookup(query: String): List<Address> {
        val geocoder = Geocoder(context, Locale.JAPAN)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocationName(
                    query,
                    5,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (continuation.isActive) continuation.resume(emptyList())
                        }
                    },
                )
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocationName(query, 5).orEmpty() }.getOrDefault(emptyList())
            }
        }
    }

    private fun Address.toCandidate(): PlaceCandidate? {
        if (!hasLatitude() || !hasLongitude()) return null
        // A street or building hit is not a forecast place; keep towns and areas.
        if (!thoroughfare.isNullOrBlank()) return null
        val name = listOf(locality, subAdminArea, adminArea, featureName, countryName)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            ?: return null
        return PlaceCandidate(
            searchName = name,
            displayName = name,
            latitude = latitude,
            longitude = longitude,
            countryCode = countryCode,
            adminArea = adminArea?.takeIf { it != name },
            countryName = countryName,
        )
    }
}
