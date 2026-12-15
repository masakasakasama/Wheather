package com.example.weather.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.weather.data.model.WeatherLocation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class LocationProvider(private val context: Context) {
    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Request one fix per available source. Never pass an old fix or a preset off as current. */
    internal suspend fun current(): DeviceFix? {
        if (!hasLocationPermission()) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val fine = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val providers = try {
            buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
                if (fine) add(LocationManager.GPS_PROVIDER)
            }.filter { manager.isProviderEnabled(it) }
        } catch (_: SecurityException) {
            return null
        }

        return coroutineScope {
            val replies = Channel<Location?>(providers.size)
            val requests = providers.map { provider ->
                launch { replies.send(requestFix(manager, provider)) }
            }
            var best: Location? = null
            try {
                withTimeoutOrNull(15_000L) {
                    for (i in providers.indices) {
                        val fix = replies.receive() ?: continue
                        if (!usableFix(SystemClock.elapsedRealtimeNanos(), fix.elapsedRealtimeNanos, fix.accuracy)) continue
                        if (fix.accuracy < (best?.accuracy ?: Float.MAX_VALUE)) best = fix
                        if (!fine || fix.accuracy <= 100f) break
                    }
                }
            } finally {
                requests.forEach { it.cancel() }
            }
            best?.takeIf { hasLocationPermission() }?.let {
                DeviceFix(WeatherLocation("現在地", it.latitude, it.longitude), !fine || it.accuracy > 250f)
            }
        }
    }

    @SuppressLint("MissingPermission") // Checked above. Permissions/providers may change while requesting.
    private suspend fun requestFix(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, signal, ContextCompat.getMainExecutor(context),
                ) { if (continuation.isActive) continuation.resume(it) }
            } catch (_: SecurityException) {
                continuation.resume(null)
            } catch (_: IllegalArgumentException) {
                continuation.resume(null)
            }
        }
}
