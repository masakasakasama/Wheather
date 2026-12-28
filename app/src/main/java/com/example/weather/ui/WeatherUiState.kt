package com.example.weather.ui

import com.example.weather.data.api.JmaRegionalForecast
import com.example.weather.data.api.JmaRegionalReading
import com.example.weather.data.model.AppUpdateInfo
import com.example.weather.data.model.DisasterSummary
import com.example.weather.data.model.LiveRadar
import com.example.weather.data.model.NotificationSettings
import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.WeatherSnapshot
import com.example.weather.data.model.hasRainRadar
import com.example.weather.data.model.isDeviceLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.sameForecastPlaceAs

internal data class WeatherUiState(
    val snapshot: WeatherSnapshot? = null,
    val selectedLocation: WeatherLocation = PresetLocations.first(),
    val savedLocations: List<WeatherLocation> = PresetLocations,
    val searchResults: List<WeatherLocation> = emptyList(),
    val locationSearchMessage: String? = null,
    val updateInfo: AppUpdateInfo? = null,
    val disasterSummary: DisasterSummary? = null,
    val notificationSettings: NotificationSettings = NotificationSettings(),
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val verifiedLocation: WeatherLocation? = null,
    val approximate: Boolean = false,
    val isSearchingLocation: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val updateCheckMessage: String? = null,
    val errorMessage: String? = null,
    val selectionLoaded: Boolean = false,
    val liveRadar: LiveRadar? = null,
    val regionalForecast: JmaRegionalReading? = null,
) {
    /** The device location is selected, but the shown coordinates are not a fix from this visit. */
    val isDeviceLocationUnverified: Boolean
        get() = selectedLocation.isDeviceLocation() && selectedLocation != verifiedLocation

    /** The shown forecast is of where the device was, not of the selected position. */
    val showsPreviousPlace: Boolean
        get() = snapshot != null && !snapshot.location.sameForecastPlaceAs(selectedLocation)

    internal fun regionalForecastTarget(): WeatherLocation? =
        radarTarget()?.takeIf { it.isInJapan() }?.takeUnless { it.isDeviceLocation() && approximate }

    internal fun regionalForecastForSelected(nowMillis: Long): JmaRegionalForecast? =
        regionalForecast?.takeIf { it.location == regionalForecastTarget() && it.forecast.isFresh(nowMillis) }?.forecast

    /** Never show the previous GPS fix as this location's live reading. */
    internal fun radarTarget(): WeatherLocation? = selectedLocation.takeIf {
        selectionLoaded && it.hasRainRadar() && (!it.isDeviceLocation() || it == verifiedLocation)
    }

    /** Null while another place's forecast is shown, so the two are never mixed. */
    internal fun readingForSelectedLocation(): LiveRadar? =
        liveRadar?.takeIf { !showsPreviousPlace && it.location == radarTarget() }
}
