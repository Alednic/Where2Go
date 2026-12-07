package org.umn.where2go.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Ambil lokasi perangkat tanpa Google Play Services.
 * Urutan: lokasi terakhir yang masih baru → minta sekaligus ke jaringan (Wi-Fi/seluler, cepat & jalan di dalam ruangan)
 * dan GPS → hasil pertama yang datang dipakai. Kalau dalam 15 detik tidak ada, pakai lokasi terakhir apa pun.
 */
object DeviceLocationProvider {
    private const val FRESH_MS = 10 * 60 * 1000L
    private const val TIMEOUT_MS = 15_000L

    fun requestCurrentLocation(context: Context, onResult: (Location?) -> Unit) {
        val appContext = context.applicationContext
        val hasFine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) { onResult(null); return }

        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val candidates = buildList {
            add(LocationManager.NETWORK_PROVIDER)
            if (hasFine) add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        }
        val enabled = candidates.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

        val lastKnown = lastKnownLocation(manager, candidates + LocationManager.PASSIVE_PROVIDER)
        if (lastKnown != null && System.currentTimeMillis() - lastKnown.time < FRESH_MS) {
            onResult(lastKnown); return
        }
        if (enabled.isEmpty()) { onResult(lastKnown); return }

        val main = Handler(Looper.getMainLooper())
        var finished = false
        val listeners = mutableListOf<LocationListener>()
        fun finish(location: Location?) {
            if (finished) return
            finished = true
            listeners.forEach { runCatching { manager.removeUpdates(it) } }
            onResult(location ?: lastKnown)
        }

        enabled.forEach { provider ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    manager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(appContext)) { location ->
                        if (location != null) finish(location)
                    }
                } else {
                    val listener = LocationListener { location -> finish(location) }
                    listeners.add(listener)
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        main.postDelayed({ finish(null) }, TIMEOUT_MS)
    }

    private fun lastKnownLocation(manager: LocationManager, providers: List<String>): Location? =
        providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
}
