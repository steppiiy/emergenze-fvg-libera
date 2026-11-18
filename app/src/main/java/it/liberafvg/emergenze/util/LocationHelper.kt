package it.liberafvg.emergenze.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/**
 * Posizione tramite il LocationManager di sistema, SENZA Google Play Services.
 * Funziona anche su GrapheneOS / LineageOS senza microG:
 *  - GPS_PROVIDER (richiede la posizione "precisa");
 *  - FUSED_PROVIDER (Android 12+: implementazione del sistema operativo, su GrapheneOS è la loro);
 *  - NETWORK_PROVIDER solo se presente e attivo (su GrapheneOS è spento di default).
 * La posizione resta in memoria nell'app: non viene salvata né inviata.
 */
class LocationHelper(private val context: Context) {

    sealed interface Event {
        /** [final] = ricerca terminata; altrimenti è una prima stima che può essere migliorata. */
        data class Fix(val location: Location, val final: Boolean) : Event
        data class Progress(val text: String) : Event
        data class Failed(val message: String) : Event
    }

    fun interface Cancel { fun cancel(silent: Boolean) }

    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val main = Handler(Looper.getMainLooper())

    fun hasFine(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasCoarse(): Boolean = granted(Manifest.permission.ACCESS_COARSE_LOCATION)
    fun hasPermission(): Boolean = hasFine() || hasCoarse()
    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    private fun exists(p: String) = runCatching { lm.allProviders.contains(p) }.getOrDefault(false)
    private fun enabled(p: String) = exists(p) && runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)

    private val fused: String? = if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else "fused"

    /** Fornitori utilizzabili ora, in ordine di preferenza. */
    fun usableProviders(): List<String> = buildList {
        if (hasFine()) add(LocationManager.GPS_PROVIDER)
        fused?.let { add(it) }
        add(LocationManager.NETWORK_PROVIDER)
    }.distinct().filter { enabled(it) }

    private fun ageMs(l: Location): Long =
        if (Build.VERSION.SDK_INT >= 17 && l.elapsedRealtimeNanos > 0)
            (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000
        else System.currentTimeMillis() - l.time

    /** Descrive perché non si può cercare la posizione, oppure null se si può. */
    fun problem(): String? = when {
        !hasPermission() -> "Permesso di posizione non concesso all'app."
        !LocationManagerCompat.isLocationEnabled(lm) ->
            "La localizzazione del telefono è spenta: attivala dalle impostazioni rapide e riprova."
        usableProviders().isEmpty() && !hasFine() ->
            "Hai concesso solo la posizione approssimativa: il GPS non è utilizzabile e la localizzazione " +
                "da rete non è attiva. Concedi la posizione \"precisa\" all'app oppure scegli il comune."
        usableProviders().isEmpty() -> "Il GPS è spento e non c'è un'altra fonte di posizione attiva."
        else -> null
    }

    @SuppressLint("MissingPermission")
    fun start(timeoutMs: Long = 60_000, onEvent: (Event) -> Unit): Cancel {
        val providers = usableProviders()
        val lastKnown = (providers + listOfNotNull(LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, fused))
            .distinct().filter { exists(it) }
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { ageMs(it) < 10 * 60_000 }
            .minByOrNull { ageMs(it) }

        problem()?.let { msg ->
            if (lastKnown != null && hasPermission()) onEvent(Event.Fix(lastKnown, true)) else onEvent(Event.Failed(msg))
            return Cancel { }
        }
        if (lastKnown != null) onEvent(Event.Fix(lastKnown, false))

        val gps = LocationManager.GPS_PROVIDER in providers
        val label = if (gps) "Ricerca posizione GPS…" else "Ricerca posizione…"
        val startedAt = SystemClock.elapsedRealtime()
        var done = false
        var best: Location? = lastKnown
        val signals = mutableListOf<CancellationSignal>()
        lateinit var listener: LocationListener

        fun finish() {
            done = true
            runCatching { lm.removeUpdates(listener) }
            signals.forEach { runCatching { it.cancel() } }
            main.removeCallbacksAndMessages(TOKEN)
        }

        fun handle(loc: Location) {
            if (done) return
            val b = best
            if (b == null || !b.hasAccuracy() || (loc.hasAccuracy() && loc.accuracy <= b.accuracy) || ageMs(b) > 120_000) best = loc
            val goodEnough = loc.provider == LocationManager.GPS_PROVIDER || !gps || (loc.hasAccuracy() && loc.accuracy <= 100f)
            if (goodEnough) {
                finish()
                onEvent(Event.Fix(loc, true))
            } else {
                onEvent(Event.Fix(loc, false)) // stima approssimativa, continuo ad aspettare il GPS
            }
        }

        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = handle(location)
            @Deprecated("API < 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        var started = 0
        for (p in providers) {
            if (runCatching { lm.requestLocationUpdates(p, 1000L, 0f, listener, Looper.getMainLooper()) }.isSuccess) started++
            if (Build.VERSION.SDK_INT >= 30) {
                val cs = CancellationSignal()
                signals += cs
                runCatching {
                    lm.getCurrentLocation(p, cs, ContextCompat.getMainExecutor(context)) { l -> if (l != null) handle(l) }
                }
            }
        }
        if (started == 0 && signals.isEmpty()) {
            finish()
            if (best != null) onEvent(Event.Fix(best!!, true)) else onEvent(Event.Failed("Impossibile avviare la ricerca della posizione."))
            return Cancel { }
        }

        onEvent(Event.Progress(label))
        val ticker = object : Runnable {
            override fun run() {
                if (done) return
                val s = (SystemClock.elapsedRealtime() - startedAt) / 1000
                if (s * 1000 >= timeoutMs) {
                    finish()
                    val b = best
                    if (b != null) onEvent(Event.Fix(b, true))
                    else onEvent(Event.Failed(
                        if (gps) "Nessun segnale GPS in ${timeoutMs / 1000} secondi. Al chiuso il primo aggancio può richiedere di più: " +
                            "prova all'aperto o vicino a una finestra, oppure scegli il tuo comune."
                        else "Posizione non trovata in ${timeoutMs / 1000} secondi. " +
                            (if (!hasFine()) "Con la posizione approssimativa il GPS non è usato: concedi la posizione \"precisa\" " else "Prova ad attivare il GPS ") +
                            "oppure scegli il tuo comune."))
                    return
                }
                onEvent(Event.Progress("$label ${s} s"))
                main.postAtTime(this, TOKEN, SystemClock.uptimeMillis() + 1000)
            }
        }
        main.postAtTime(ticker, TOKEN, SystemClock.uptimeMillis() + 1000)

        return Cancel { silent ->
            if (!done) {
                finish()
                if (!silent) {
                    val b = best
                    if (b != null) onEvent(Event.Fix(b, true)) else onEvent(Event.Failed("Ricerca della posizione annullata."))
                }
            }
        }
    }

    private companion object { val TOKEN = Any() }
}
