package com.example.weather.data.api

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.weather.data.model.RadarFrame
import com.example.weather.data.model.RadarNowcast
import com.example.weather.data.model.RadarNowcastStep
import com.example.weather.data.model.RadarPixelSample
import com.example.weather.data.model.RadarPrecipitation
import com.example.weather.data.model.RadarTargetTime
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isInJapan
import com.example.weather.data.model.radarIntensityLowerBound
import com.example.weather.data.model.radarTilePosition
import com.example.weather.data.model.representativeRadarIntensity
import com.example.weather.data.model.toRadarEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class JmaRadarClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun latestFrame(): RadarFrame = withContext(Dispatchers.IO) {
        val latest = targetTimes(OBSERVATION_TARGET_TIMES_URL)
            .preferHighResolution()
            .maxByOrNull { it.validtime }
            ?: throw IOException("JMA radar target time is empty")
        frameOf(latest.basetime, latest.validtime)
    }

    /**
     * Forecast frames (5-minute steps up to +60 min) issued from the latest observation.
     * Returns null rather than guessing when the forecast list cannot be read.
     */
    suspend fun latestNowcast(location: WeatherLocation): RadarNowcast? = withContext(Dispatchers.IO) {
        if (!location.isInJapan()) return@withContext null
        val forecastTimes = targetTimes(FORECAST_TARGET_TIMES_URL).preferHighResolution()
        val baseTime = forecastTimes.maxOfOrNull { it.basetime } ?: return@withContext null
        val frames = forecastTimes
            .filter { it.basetime == baseTime && it.validtime > baseTime }
            .distinctBy { it.validtime }
            .sortedBy { it.validtime }
            .take(MAX_NOWCAST_STEPS)
        if (frames.isEmpty()) return@withContext null
        val steps = coroutineScope {
            frames.map { target ->
                async {
                    val frame = frameOf(target.basetime, target.validtime)
                    RadarNowcastStep(
                        validAtMillis = target.validtime.toRadarEpochMillis(),
                        intensityLowerBoundMmPerHour = runCatching {
                            NOWCAST_ZOOMS.firstNotNullOfOrNull { zoom ->
                                representativeIntensityAtZoom(frame, location, zoom)
                            }
                        }.getOrNull(),
                    )
                }
            }.awaitAll()
        }
        RadarNowcast(baseTimeMillis = baseTime.toRadarEpochMillis(), steps = steps)
    }

    private fun targetTimes(url: String): List<RadarTargetTime> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PersonalWeather/1.0")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("JMA radar target time request failed")
            val body = response.body?.string().orEmpty()
            return json.decodeFromString(ListSerializer(RadarTargetTime.serializer()), body)
        }
    }

    private fun frameOf(baseTime: String, validTime: String) = RadarFrame(
        baseTime = baseTime,
        validTime = validTime,
        tileTemplate = "https://www.jma.go.jp/bosai/jmatile/data/nowc/$baseTime/none/$validTime/surf/hrpns/{z}/{x}/{y}.png",
    )

    /** Bitmap for on-screen display (premultiplied, drawable on a Canvas). */
    suspend fun fetchBitmap(url: String): Bitmap? = fetchDecoded(url, DisplayDecodeOptions())

    /**
     * Bitmap for colour analysis. Android decodes PNGs premultiplied by default, which
     * turns JMA's "transparent white = observed, no rain" pixels into transparent black
     * (0x00000000) and made every dry location look like an observation failure.
     * Decoding unpremultiplied keeps the original palette RGB. Never draw this bitmap:
     * Canvas rejects non-premultiplied bitmaps.
     */
    private suspend fun fetchAnalysisBitmap(url: String): Bitmap? = fetchDecoded(url, AnalysisDecodeOptions())

    private suspend fun fetchDecoded(url: String, options: BitmapFactory.Options): Bitmap? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PersonalWeather/1.0")
            .build()
        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.byteStream()?.use { BitmapFactory.decodeStream(it, null, options) }
            }
        }.getOrNull()
    }

    suspend fun latestPrecipitation(location: WeatherLocation): RadarPrecipitation? = withContext(Dispatchers.IO) {
        if (!location.isInJapan()) return@withContext null
        val frame = latestFrame()
        var representativeIntensity: Double? = null
        for (zoom in listOf(10, 8, 6)) {
            val candidate = representativeIntensityAtZoom(frame, location, zoom)
            if (candidate != null) {
                representativeIntensity = candidate
                break
            }
        }
        val intensity = representativeIntensity
            ?: throw IOException("JMA radar tile coverage was insufficient")
        RadarPrecipitation(
            intensityLowerBoundMmPerHour = intensity,
            observedAtMillis = frame.validTime.toRadarEpochMillis(),
        )
    }

    private suspend fun representativeIntensityAtZoom(
        frame: RadarFrame,
        location: WeatherLocation,
        zoom: Int,
    ): Double? {
        val position = location.radarTilePosition(zoom)
        val radarUrl = frame.tileTemplate
            .replace("{z}", zoom.toString())
            .replace("{x}", position.tileX.toString())
            .replace("{y}", position.tileY.toString())
        val bitmap = fetchAnalysisBitmap(radarUrl) ?: return null
        val pixelX = position.pixelX(bitmap.width)
        val pixelY = position.pixelY(bitmap.height)

        return try {
            val samples = mutableListOf<RadarPixelSample>()
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val x = pixelX + dx
                    val y = pixelY + dy
                    if (x !in 0 until bitmap.width || y !in 0 until bitmap.height) continue
                    val color = bitmap.getPixel(x, y)
                    samples += RadarPixelSample(
                        dx = dx,
                        dy = dy,
                        intensityLowerBoundMmPerHour = radarIntensityLowerBound(
                            alpha = color ushr 24 and 0xFF,
                            red = color ushr 16 and 0xFF,
                            green = color ushr 8 and 0xFF,
                            blue = color and 0xFF,
                        ),
                    )
                }
            }
            representativeRadarIntensity(samples)
        } finally {
            bitmap.recycle()
        }
    }
}

private const val OBSERVATION_TARGET_TIMES_URL = "https://www.jma.go.jp/bosai/jmatile/data/nowc/targetTimes_N1.json"
private const val FORECAST_TARGET_TIMES_URL = "https://www.jma.go.jp/bosai/jmatile/data/nowc/targetTimes_N2.json"
private const val HRPNS = "hrpns"
private val NOWCAST_ZOOMS = listOf(10, 8)
private const val MAX_NOWCAST_STEPS = 12

/** Entries tagged with the high-resolution nowcast element; all entries if none are tagged. */
private fun List<RadarTargetTime>.preferHighResolution(): List<RadarTargetTime> =
    filter { HRPNS in it.elements }.ifEmpty { this }

@Suppress("FunctionName")
private fun DisplayDecodeOptions() = BitmapFactory.Options().apply {
    inPreferredConfig = Bitmap.Config.ARGB_8888
}

@Suppress("FunctionName")
private fun AnalysisDecodeOptions() = BitmapFactory.Options().apply {
    inPreferredConfig = Bitmap.Config.ARGB_8888
    inPremultiplied = false
    inScaled = false
}
