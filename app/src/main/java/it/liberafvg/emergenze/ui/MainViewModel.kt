package it.liberafvg.emergenze.ui

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import it.liberafvg.emergenze.data.CarburantiData
import it.liberafvg.emergenze.data.ComuneResidenza
import it.liberafvg.emergenze.data.OsmRicarica
import it.liberafvg.emergenze.data.OsmRicaricaData
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.Loaded
import it.liberafvg.emergenze.data.PsData
import it.liberafvg.emergenze.data.QrStore
import it.liberafvg.emergenze.data.Repository
import it.liberafvg.emergenze.data.Sconto
import it.liberafvg.emergenze.util.LocationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class UiState<T>(val loading: Boolean = false, val loaded: Loaded<T>? = null, val error: String? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    val locationHelper = LocationHelper(app)
    val favorites = it.liberafvg.emergenze.data.Favorites(app)
    val settings = it.liberafvg.emergenze.data.Settings(app)

    val ps = MutableStateFlow(UiState<PsData>())
    val farmacie = MutableStateFlow(UiState<List<Farmacia>>())
    val guardie = MutableStateFlow(UiState<List<GuardiaMedica>>())
    val carburanti = MutableStateFlow(UiState<CarburantiData>())
    val osm = MutableStateFlow(UiState<OsmRicaricaData>())

    val comuniResidenza: List<ComuneResidenza> by lazy {
        Sconto.parseComuni(app.assets.open("comuni_aree.json").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    val qrStore = QrStore(app)
    private val _qrPresente = MutableStateFlow(qrStore.exists())
    val qrPresente = _qrPresente
    val qrErrore = MutableStateFlow<String?>(null)

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location
    val locating = MutableStateFlow(false)
    /** Testo di avanzamento ("Ricerca posizione GPS… 12 s"). */
    val locationProgress = MutableStateFlow<String?>(null)
    /** Messaggio di errore/avviso sulla posizione. */
    val locationMsg = MutableStateFlow<String?>(null)
    /** Comune scelto a mano (se la posizione viene da lì). */
    val manualComune = MutableStateFlow<String?>(null)
    private var cancelSearch: LocationHelper.Cancel? = null

    fun loadPs(force: Boolean = false) = load(ps) { repo.ps(force) }
    fun loadFarmacie(force: Boolean = false) = load(farmacie) { repo.farmacie(force) }
    fun loadGuardie(force: Boolean = false) = load(guardie) { repo.guardie(force) }
    fun loadCarburanti(force: Boolean = false) = load(carburanti) { repo.carburanti(force) }

    /** Carica l'istantanea OSM (cache o file incluso) e, se è il primo avvio del giorno, prova un aggiornamento. */
    fun aggiornaOsmSeNuovoGiorno() {
        if (osm.value.loading) return
        osm.value = osm.value.copy(loading = true)
        viewModelScope.launch {
            try {
                val locale = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.osmDaAssetOCache() }
                osm.value = UiState(false, Loaded(locale, System.currentTimeMillis(), false, null), null)
                val oggi = OsmRicarica.oggiRoma()
                val last = settings.osmUltimoTentativo()
                val (data, tent) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    repo.osmPerAvvio(oggi, last)
                }
                if (tent != last) settings.setOsmUltimoTentativo(tent)
                osm.value = UiState(false, Loaded(data, System.currentTimeMillis(), false, null), null)
            } catch (e: Exception) {
                osm.value = osm.value.copy(loading = false, error = e.message)
            }
        }
    }

    fun comuneResidenza(): ComuneResidenza? =
        settings.comuneIstat.value?.let { Sconto.trova(comuniResidenza, it) }

    fun importQr(uri: Uri) {
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    qrStore.importFrom(uri)
                }
                qrErrore.value = null
                _qrPresente.value = qrStore.exists()
            } catch (e: Exception) {
                qrErrore.value = e.message ?: "Impossibile salvare l'immagine"
            }
        }
    }

    fun eliminaQr() {
        qrStore.delete()
        _qrPresente.value = false
        qrErrore.value = null
    }

    private fun <T> load(flow: MutableStateFlow<UiState<T>>, block: suspend () -> Loaded<T>) {
        if (flow.value.loading) return
        flow.value = flow.value.copy(loading = true)
        viewModelScope.launch {
            flow.value = try {
                UiState(false, block(), null)
            } catch (e: Exception) {
                flow.value.copy(loading = false, error = e.message ?: "Errore di rete")
            }
        }
    }

    /** Da chiamare solo dopo che l'utente ha concesso il permesso. [onFix] viene chiamato alla prima posizione e a quella definitiva. */
    fun refreshLocation(onFix: (() -> Unit)? = null) {
        cancelSearch?.cancel(silent = true)
        locationMsg.value = null
        locating.value = true
        locationProgress.value = "Ricerca posizione…"
        var firstDelivered = false
        cancelSearch = locationHelper.start { ev ->
            when (ev) {
                is LocationHelper.Event.Progress -> locationProgress.value = ev.text
                is LocationHelper.Event.Fix -> {
                    _location.value = ev.location
                    manualComune.value = null
                    if (!firstDelivered || ev.final) { firstDelivered = true; onFix?.invoke() }
                    if (ev.final) stopSearchUi()
                    else locationMsg.value = "Posizione approssimativa (±${ev.location.accuracy.toInt()} m), sto cercando il GPS…"
                }
                is LocationHelper.Event.Failed -> {
                    stopSearchUi()
                    locationMsg.value = ev.message
                }
            }
        }
    }

    private fun stopSearchUi() {
        locating.value = false
        locationProgress.value = null
        if (locationMsg.value?.startsWith("Posizione approssimativa") == true) locationMsg.value = null
        cancelSearch = null
    }

    fun cancelLocation() { cancelSearch?.cancel(silent = false) }

    fun setManualComune(c: ComuneCoord) {
        cancelSearch?.cancel(silent = true)
        stopSearchUi()
        _location.value = Location("manual").apply { latitude = c.lat; longitude = c.lon; time = System.currentTimeMillis() }
        manualComune.value = c.name
        locationMsg.value = null
    }

    /** Comuni con coordinate medie ricavate dai dati già scaricati (farmacie, guardie, pronto soccorso). */
    fun comuni(): List<ComuneCoord> = buildComuni(
        farmacie.value.loaded?.data.orEmpty().map { Triple(it.comune, it.lat, it.lon) } +
            guardie.value.loaded?.data.orEmpty().map { Triple(it.comune, it.lat, it.lon) } +
            ps.value.loaded?.data?.list.orEmpty().map { Triple(it.comune, it.lat, it.lon) } +
            carburanti.value.loaded?.data?.impianti.orEmpty().map { Triple(it.comune, it.lat, it.lon) }
    )

    override fun onCleared() { cancelSearch?.cancel(silent = true) }
}

data class ComuneCoord(val name: String, val lat: Double, val lon: Double)

/** Raggruppa per nome di comune (senza distinzione di maiuscole) e fa la media delle coordinate. */
fun buildComuni(points: List<Triple<String?, Double?, Double?>>): List<ComuneCoord> =
    points.filter { it.first != null && it.second != null && it.third != null && it.second!! in 44.7..47.5 && it.third!! in 10.5..14.5 }
        .groupBy { it.first!!.trim().lowercase(java.util.Locale.ITALIAN) }
        .map { (_, list) ->
            val name = list.groupingBy { it.first!!.trim() }.eachCount().maxBy { it.value }.key
            ComuneCoord(name, list.map { it.second!! }.average(), list.map { it.third!! }.average())
        }
        .sortedBy { it.name.lowercase(java.util.Locale.ITALIAN) }
