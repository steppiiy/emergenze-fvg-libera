package it.liberafvg.emergenze.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Posizione tramite il LocationManager di sistema (GPS / rete del telefono), senza Google Play Services.
 * La posizione resta in memoria nell'app: non viene salvata né inviata.
 */
class LocationHelper(private val context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun anyProviderEnabled(): Boolean =
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).any { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    /** Restituisce subito l'ultima posizione nota (se recente) e poi una posizione fresca; timeout 25 s. */
    @SuppressLint("MissingPermission")
    fun requestOnce(onResult: (Location?, Boolean) -> Unit) {
        if (!hasPermission()) { onResult(null, true); return }
        val providers = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null) onResult(last, false)
        if (providers.isEmpty()) { onResult(last, true); return }

        val handler = Handler(Looper.getMainLooper())
        var done = false
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (done) return
                done = true
                lm.removeUpdates(this)
                onResult(location, true)
            }
            @Deprecated("API < 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        for (p in providers) {
            runCatching { lm.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper()) }
        }
        handler.postDelayed({
            if (!done) {
                done = true
                lm.removeUpdates(listener)
                onResult(last, true)
            }
        }, 25_000)
    }
}
