package it.liberafvg.emergenze.ui

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import it.liberafvg.emergenze.data.Caricamento
import it.liberafvg.emergenze.data.CarburantiData
import it.liberafvg.emergenze.data.ComuneResidenza
import it.liberafvg.emergenze.data.OsmRicarica
import it.liberafvg.emergenze.data.OsmRicaricaData
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.data.ProvinceFarmacie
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
    val orariExtra = MutableStateFlow(it.liberafvg.emergenze.data.OrariExtra())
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
    private val caricamentiAttivi = HashMap<Any, kotlinx.coroutines.Job>()

    init {
        val province = settings.provinceFarmacie.value
        if (province != null) {
            val snap = repo.leggiPreferitiFarmacie().let { ProvinceFarmacie.filtra(it, province) }
            if (snap.isNotEmpty()) {
                farmacie.value = UiState(false, Loaded(snap, 0L, true, null), null)
            }
        }
        precaricaAllAvvio()
    }

    /**
     * All'apertura dell'app legge le cache e, se sono scadute, aggiorna in sottofondo
     * Pronto Soccorso, guardie, farmacie e distributori. Non tocca le tile OSM.
     */
    fun precaricaAllAvvio() {
        loadPs()
        loadGuardie()
        loadFarmacie()
        loadCarburanti()
    }

    fun loadPs(force: Boolean = false) = loadSWR(ps, { repo.psLocale() }, { repo.psAggiorna(force, it) }, force)

    fun loadFarmacie(force: Boolean = false) {
        val province = settings.provinceFarmacie.value ?: return
        if (farmacie.value.loaded == null) {
            val snap = ProvinceFarmacie.filtra(repo.leggiPreferitiFarmacie(), province)
            if (snap.isNotEmpty()) {
                farmacie.value = UiState(false, Loaded(snap, 0L, true, null), null)
            }
        }
        loadSWR(
            farmacie,
            {
                val loc = repo.farmacieLocale(province)
                if (loc != null) {
                    repo.allineaPreferitiFarmacie(favorites.state.value[Favorites.Section.FARMACIE].orEmpty(), loc.data)
                    aggiornaOrariExtra(loc.data)
                }
                loc
            },
            { parziale ->
                val out = repo.farmacieAggiorna(force, province, parziale)
                repo.allineaPreferitiFarmacie(favorites.state.value[Favorites.Section.FARMACIE].orEmpty(), out.data)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { aggiornaOrariExtra(out.data) }
                out
            },
            force,
            ritenta = true,
        )
    }


    fun setProvinceCarburanti(scelte: Set<String>) {
        settings.setProvinceCarburanti(scelte)
        viewModelScope.launch {
            val loc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repo.carburantiLocale(
                    scelte,
                    favorites.state.value[Favorites.Section.CARBURANTI].orEmpty(),
                )
            }
            if (loc != null) carburanti.value = carburanti.value.copy(loaded = loc)
            loadCarburanti()
        }
    }

    fun setProvinceFarmacie(scelte: Set<String>) {
        settings.setProvinceFarmacie(scelte)
        repo.invalidaFarmacieFiltrate()
        caricamentiAttivi[farmacie]?.cancel()
        farmacie.value = UiState()
        val snap = ProvinceFarmacie.filtra(repo.leggiPreferitiFarmacie(), scelte)
        if (snap.isNotEmpty()) {
            farmacie.value = UiState(false, Loaded(snap, 0L, true, null), null)
        }
        loadFarmacie()
        viewModelScope.launch {
            val loc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repo.carburantiLocale(
                    settings.provinceCarburanti.value,
                    favorites.state.value[Favorites.Section.CARBURANTI].orEmpty(),
                )
            }
            if (loc != null) {
                carburanti.value = carburanti.value.copy(loaded = loc)
            }
            if (!carburanti.value.loading) loadCarburanti()
        }
    }

    /** Orari abituali e OpenStreetMap sono un di più: se qualcosa va storto la lista resta com'è. */
    private fun aggiornaOrariExtra(list: List<Farmacia>) {
        runCatching { repo.preparaOrariExtra(list) }.getOrNull()?.let { orariExtra.value = it }
    }

    fun salvaOrariManuali(id: String, giorni: Map<Int, String>) {
        runCatching {
            val m = repo.salvaOrariManuali(id, giorni)
            orariExtra.value = orariExtra.value.copy(manuali = m)
        }
    }

    fun cancellaOrariManuali(id: String) {
        runCatching {
            val m = repo.cancellaOrariManuali(id)
            orariExtra.value = orariExtra.value.copy(manuali = m)
        }
    }

    fun togglePreferitoFarmacia(f: Farmacia) {
        val ids = favorites.state.value[Favorites.Section.FARMACIE].orEmpty()
        val aggiunto = f.id !in ids
        favorites.toggle(Favorites.Section.FARMACIE, f.id)
        repo.aggiornaUnPreferito(f, aggiunto)
    }
    fun loadGuardie(force: Boolean = false) = loadSWR(guardie, { repo.guardieLocale() }, { repo.guardieAggiorna(force, it) }, force)
    fun loadCarburanti(force: Boolean = false) = loadSWR(
        carburanti,
        {
            repo.carburantiLocale(
                settings.provinceCarburanti.value,
                favorites.state.value[Favorites.Section.CARBURANTI].orEmpty(),
            )
        },
        {
            val grezzi = repo.carburantiAggiorna(force, settings.provinceCarburanti.value)
            repo.applicaFiltroCarburanti(
                grezzi,
                settings.provinceCarburanti.value,
                favorites.state.value[Favorites.Section.CARBURANTI].orEmpty(),
            ) ?: grezzi
        },
        force,
        serve = { loc -> repo.carburantiVaAggiornato(force, loc, settings.provinceCarburanti.value) },
    )

    /** Solo i punti OSM già in memoria (cache o file incluso), senza chiamare Overpass. */
    fun caricaOsmLocale() {
        if (osm.value.loaded != null || osm.value.loading) return
        viewModelScope.launch {
            try {
                val locale = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.osmDaAssetOCache() }
                if (osm.value.loaded == null) {
                    osm.value = UiState(false, Loaded(locale, System.currentTimeMillis(), false, null), null)
                }
            } catch (e: Exception) {
                osm.value = osm.value.copy(loading = false, error = e.message)
            }
        }
    }

    /**
     * Al primo avvio del giorno aggiorna Overpass in sottofondo.
     * Se i punti sono già visibili non mostra «Caricamento…».
     */
    fun aggiornaOsmSeNuovoGiorno() {
        viewModelScope.launch {
            try {
                val locale = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.osmDaAssetOCache() }
                if (osm.value.loaded == null) {
                    osm.value = UiState(false, Loaded(locale, System.currentTimeMillis(), false, null), null)
                }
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

    /**
     * Mostra subito i dati già in memoria, poi aggiorna in sottofondo se sono scaduti
     * o se manca una fonte. [loading] è vero solo mentre un aggiornamento è in corso;
     * se [loaded] è già valorizzato l'interfaccia mostra «aggiornamento…» e non nasconde la lista.
     */
    private fun <T> loadSWR(
        flow: MutableStateFlow<UiState<T>>,
        locale: () -> Loaded<T>?,
        aggiorna: suspend ((Loaded<T>) -> Unit) -> Loaded<T>,
        force: Boolean,
        serve: (Loaded<T>?) -> Boolean = { Caricamento.serveAggiornare(force, it) },
        ritenta: Boolean = false,
    ) {
        // Una sola operazione per volta per ogni sezione (le schermate richiamano il caricamento più volte).
        val precedente = caricamentiAttivi[flow]
        if (precedente?.isActive == true) {
            if (!force) return
            precedente.cancel()
        }
        val job = viewModelScope.launch {
            val subito = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { locale() }
            } catch (_: Exception) { null }
            val need = serve(subito)
            if (subito != null) {
                flow.value = UiState(loading = need, loaded = subito, error = subito.error)
            } else {
                flow.value = UiState(loading = true, loaded = flow.value.loaded, error = null)
            }
            if (!need) return@launch
            // Se l'aggiornamento fallisce si ritenta (dopo 20 s e dopo 90 s) senza bloccare l'app:
            // intanto restano visibili i dati già presenti.
            var tentativo = 0
            while (true) {
                val esito = try {
                    val nuovo = aggiorna { parziale ->
                        flow.value = UiState(loading = true, loaded = parziale, error = parziale.error)
                    }
                    UiState(false, nuovo, nuovo.error)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    flow.value.copy(loading = false, error = e.message ?: "Errore di rete")
                }
                flow.value = esito
                if (!ritenta || esito.error == null || tentativo >= RITENTATIVI_MS.size) break
                kotlinx.coroutines.delay(RITENTATIVI_MS[tentativo])
                tentativo++
                flow.value = flow.value.copy(loading = true)
            }
        }
        caricamentiAttivi[flow] = job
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

private val RITENTATIVI_MS = longArrayOf(20_000L, 90_000L)
