package com.example.weather.ui.place

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.location.cachedPlaceName
import com.example.weather.location.nameKey
import com.example.weather.location.resolvePlaceName
import java.util.Locale

/**
 * The name to show for [location]. Saved places use their own name. For the device
 * location the tab already says "現在地", so the header shows where that actually is
 * (e.g. "渋谷区"), looked up with the platform geocoder. Falls back to "現在地" while
 * loading or when no geocoder/name is available.
 */
@Composable
internal fun rememberDisplayPlaceName(location: WeatherLocation): String {
    val fallback = location.displayCity()
    val device = location.isDeviceLocation()
    if (!device && (location.isInJapan() || fallback.none { it in 'ァ'..'ヿ' })) return fallback
    val locale = if (device) Locale.JAPAN else Locale.ENGLISH
    val context = LocalContext.current.applicationContext
    val cacheKey = location.nameKey(locale)
    // produceState alone retains the previous value until the next coroutine starts.
    return key(cacheKey) {
        val resolved by produceState(initialValue = cachedPlaceName(cacheKey)) {
            if (value == null) value = resolvePlaceName(context, location, locale)
        }
        resolved ?: fallback
    }
}
