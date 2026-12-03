package com.premraj.safeshake.core

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class EmergencyLocationManager(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(LocationManager::class.java)

    // Requests begin only during SOS (including opted-in live updates) or a visible preview.
    suspend fun getBestLocation(): EmergencyLocation? {
        if (!PermissionCoordinator.locationGranted(appContext)) return null
        val providers = buildList {
            if (PermissionCoordinator.fineLocationGranted(appContext)) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        val current = withTimeoutOrNull(12_000L) {
            coroutineScope {
                val results = Channel<Location?>(Channel.UNLIMITED)
                val jobs = providers.map { provider ->
                    launch { results.send(requestCurrentLocation(provider)) }
                }
                try {
                    var best: Location? = null
                    repeat(providers.size) {
                        val fix = results.receive()
                        if (fix != null && LocationFreshness.usable(ageMs(fix), 60_000L)) {
                            best = fix
                            return@coroutineScope best
                        }
                    }
                    best
                } finally {
                    jobs.forEach { it.cancel() }
                    results.close()
                }
            }
        }
        if (current != null) return convert(current, false)
        val fallback = providers.mapNotNull(::lastKnownLocation)
            .filter { LocationFreshness.usable(ageMs(it), 15 * 60_000L) }
            .maxByOrNull { it.elapsedRealtimeNanos }
        return fallback?.let { convert(it, true) }
    }

    @SuppressLint("MissingPermission") // permission checked above; revocation handled by catch.
    private suspend fun requestCurrentLocation(provider: String): Location? = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(appContext)) {
                if (continuation.isActive) continuation.resume(it)
            }
        } catch (_: SecurityException) {
            if (continuation.isActive) continuation.resume(null)
        } catch (_: IllegalArgumentException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(provider: String): Location? =
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()

    private fun ageMs(location: Location): Long =
        (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L

    private fun convert(location: Location, fallback: Boolean) = EmergencyLocation(
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = location.accuracy,
        timestampEpochMs = location.time,
        fromFallback = fallback,
    )
}
