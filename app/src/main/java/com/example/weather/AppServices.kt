package com.example.weather

import android.content.Context
import com.example.weather.data.api.AirQualityClient
import com.example.weather.data.api.AppUpdateClient
import com.example.weather.data.api.DwdRadarClient
import com.example.weather.data.api.DwdStationClient
import com.example.weather.data.api.JmaAmedasClient
import com.example.weather.data.api.JmaDisasterClient
import com.example.weather.data.api.JmaRadarClient
import com.example.weather.data.api.JmaRegionalForecastClient
import com.example.weather.data.api.OpenMeteoClient
import com.example.weather.data.api.OpenMeteoGeocodingClient
import com.example.weather.data.api.PhotonGeocodingClient
import com.example.weather.data.api.PlatformPlaceSearch
import com.example.weather.data.api.RainRadars
import com.example.weather.data.cache.WeatherCache
import com.example.weather.data.repository.ForecastFetcher
import com.example.weather.data.repository.PlaceSearch
import com.example.weather.data.repository.TemperatureConsensusEngine
import com.example.weather.data.repository.WeatherRepository
import com.example.weather.data.repository.WidgetForecasts
import com.example.weather.location.LocationProvider
import com.example.weather.location.resolvePlaceName
import com.example.weather.notification.WeatherNotificationCenter
import com.example.weather.update.AppUpdateInstaller
import com.example.weather.widget.GlanceWidgetHost
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object AppServices {
    lateinit var cache: WeatherCache
        private set
    lateinit var repository: WeatherRepository
        private set
    lateinit var airQualityClient: AirQualityClient
        private set
    lateinit var radarClient: JmaRadarClient
        private set
    lateinit var rainRadars: RainRadars
        private set
    lateinit var disasterClient: JmaDisasterClient
        private set
    internal lateinit var regionalForecastClient: JmaRegionalForecastClient
        private set
    lateinit var updateClient: AppUpdateClient
        private set
    lateinit var updateInstaller: AppUpdateInstaller
        private set
    lateinit var notificationCenter: WeatherNotificationCenter
        private set

    fun init(context: Context) {
        if (::repository.isInitialized) return
        val appContext = context.applicationContext
        val json = Json {
            ignoreUnknownKeys = true
        }
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
        cache = WeatherCache(appContext, json)
        airQualityClient = AirQualityClient(httpClient, json)
        radarClient = JmaRadarClient(httpClient, json)
        rainRadars = RainRadars(listOf(radarClient, DwdRadarClient(httpClient, json)))
        val forecasts = ForecastFetcher(
            openMeteoClient = OpenMeteoClient(httpClient, json),
            airQualityClient = airQualityClient,
            amedasClient = JmaAmedasClient(httpClient, json),
            rainRadars = rainRadars,
            temperatureConsensusEngine = TemperatureConsensusEngine(),
            accuracyState = cache::readTemperatureAccuracyOnce,
            dwdStations = DwdStationClient(httpClient, json),
        )
        val placeSearch = PlaceSearch(
            openMeteo = OpenMeteoGeocodingClient(httpClient, json),
            photon = PhotonGeocodingClient(httpClient, json),
            platform = PlatformPlaceSearch(appContext),
        )
        val widgetForecasts = WidgetForecasts(
            host = GlanceWidgetHost(appContext),
            store = cache.widgets,
            forecasts = forecasts,
            currentLocation = { LocationProvider(appContext).current()?.location },
            placeName = { resolvePlaceName(appContext, it) },
        )
        repository = WeatherRepository(cache, forecasts, placeSearch, widgetForecasts)
        disasterClient = JmaDisasterClient(httpClient, json)
        regionalForecastClient = JmaRegionalForecastClient(httpClient, json)
        updateClient = AppUpdateClient(httpClient, json)
        updateInstaller = AppUpdateInstaller(appContext, httpClient)
        notificationCenter = WeatherNotificationCenter(appContext)
        notificationCenter.ensureChannels()
    }
}
