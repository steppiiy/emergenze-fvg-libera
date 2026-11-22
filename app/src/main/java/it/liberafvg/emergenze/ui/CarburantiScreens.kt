package it.liberafvg.emergenze.ui

import android.app.Activity
import android.graphics.BitmapFactory
import android.view.WindowManager
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.data.CarburanteVeicolo
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.data.FiltriCarburante
import it.liberafvg.emergenze.data.Impianto
import it.liberafvg.emergenze.data.OsmPunto
import it.liberafvg.emergenze.data.PrezzoVisibile
import it.liberafvg.emergenze.data.Sconto
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.formatKm
import java.time.LocalDate
import java.util.Locale

const val AVVISO_ADERENTI_BREVE = "Sconto solo nei distributori aderenti."
const val AVVISO_ADERENTI_LUNGO =
    "Lo sconto regionale del Friuli Venezia Giulia vale solo nei distributori del FVG che aderiscono: chiedi al gestore prima di fare rifornimento. " +
        "Nei distributori del Veneto lo sconto regionale non si applica. " +
        "L'elenco aggiornato degli aderenti è nell'app ufficiale della Regione. " +
        "Il prezzo in evidenza, se scontato, è indicativo e dipende dal comune di residenza, dal tipo di veicolo e dalle regole in vigore. " +
        "Fonte importi: DGR 1400/2026 (BUR n. 40 del 7/10/2026), fino al 31/12/2026. Extra ibrido: L.R. 14/2010, art. 3, comma 7."

@Composable
fun CarburantiRoot(
    vm: MainViewModel,
    locReq: LocationRequestState,
    onHome: () -> Unit,
    onSettings: () -> Unit,
) {
    val comuneIstat by vm.settings.comuneIstat.collectAsStateWithLifecycle()
    val veicolo by vm.settings.veicolo.collectAsStateWithLifecycle()
    when {
        comuneIstat.isNullOrBlank() -> ScegliComuneResidenzaScreen(vm, onHome = onHome, obbligatorio = true)
        veicolo == null -> ScegliCarburanteScreen(vm, onHome)
        else -> CarburantiMain(vm, locReq, onHome, onSettings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScegliCarburanteScreen(vm: MainViewModel, onHome: () -> Unit) {
    var scelto by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Il tuo veicolo") },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Quale carburante usa il tuo veicolo? Lo useremo per mostrarti i prezzi giusti. Puoi cambiarlo dopo nelle Impostazioni.",
                style = MaterialTheme.typography.bodyLarge)
            CarburanteVeicolo.entries.forEach { v ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = scelto == v.name, onClick = { scelto = v.name }, role = Role.RadioButton)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = scelto == v.name, onClick = { scelto = v.name })
                    Text(v.etichetta, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            val s = scelto
            ActionButton("Continua", onClick = {
                if (s != null) vm.settings.setVeicolo(CarburanteVeicolo.valueOf(s))
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarburantiMain(
    vm: MainViewModel,
    locReq: LocationRequestState,
    onHome: () -> Unit,
    onSettings: () -> Unit,
) {
    val requestLocation = locReq.request
    val state by vm.carburanti.collectAsStateWithLifecycle()
    val osmState by vm.osm.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val veicolo by vm.settings.veicolo.collectAsStateWithLifecycle()
    val ibrido by vm.settings.ibrido.collectAsStateWithLifecycle()
    val qrPresente by vm.qrPresente.collectAsStateWithLifecycle()
    val qrErrore by vm.qrErrore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.caricaOsmLocale(); vm.loadCarburanti(); vm.aggiornaOsmSeNuovoGiorno() }

    val fuel = veicolo ?: return
    val comune = vm.comuneResidenza()
    val oggi = LocalDate.now()
    val favIds = favs[Favorites.Section.CARBURANTI].orEmpty()
    val osmData = osmState.loaded?.data
    val osmPunti = osmData?.punti.orEmpty().filter { it.serve(fuel) }
    val impianti = state.loaded?.data?.impianti.orEmpty().filter { FiltriCarburante.vende(it, fuel) }

    var tab by rememberSaveable { mutableStateOf(0) } // 0 lista, 1 mappa, 2 qr
    var nearestId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var dettagliId by rememberSaveable { mutableStateOf<String?>(null) }
    var mostraQr by rememberSaveable { mutableStateOf(false) }
    var mostraPerche by rememberSaveable { mutableStateOf(false) }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importQr(uri)
    }
    val getContent = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importQr(uri)
    }
    fun scegliQr() {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else getContent.launch("image/*")
    }

    fun distOf(id: String): Double? {
        val p = loc ?: return null
        impianti.firstOrNull { it.id == id }?.let { return it.dist(p) }
        osmPunti.firstOrNull { it.id == id }?.let {
            return distanceKm(p.latitude, p.longitude, it.lat, it.lon)
        }
        return null
    }

    val favImpianti = impianti.filter { it.id in favIds }
        .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.titolo })
    val favOsm = osmPunti.filter { it.id in favIds }
        .sortedWith(if (loc != null) compareBy { distOf(it.id) ?: Double.MAX_VALUE } else compareBy { it.titolo })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Carburante", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Impostazioni") } },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0; mostraQr = false },
                    icon = { Icon(Icons.Filled.List, null) }, label = { Text("Lista") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1; mostraQr = false },
                    icon = { Icon(Icons.Filled.Place, null) }, label = { Text("Mappa") })
                NavigationBarItem(selected = tab == 2, onClick = {
                    tab = 2
                    if (qrPresente) mostraQr = true
                }, icon = { Icon(Icons.Filled.Star, null) }, label = { Text("Mostra QR") })
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (fuel.haScontoRegionale && comune != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(AVVISO_ADERENTI_BREVE, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { mostraPerche = true }) { Text("Perché?") }
                }
            }
            if (tab == 0) {
                val locatingBar by vm.locating.collectAsStateWithLifecycle()
                val progress by vm.locationProgress.collectAsStateWithLifecycle()
                val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
                val manual by vm.manualComune.collectAsStateWithLifecycle()
                LocationBar(locatingBar, progress, locMsg, manual,
                    onCancel = { vm.cancelLocation() },
                    onRetry = { requestLocation(locReq.lastNearest() ?: {}) },
                    onPickComune = { locReq.setShowPicker(true) })
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (fuel.daOsm && osmPunti.isEmpty() && !osmState.loading) {
                        item {
                            Text(
                                if (fuel == CarburanteVeicolo.IDROGENO)
                                    "Al momento non risultano distributori a idrogeno in Friuli Venezia Giulia e in Veneto."
                                else
                                    "Al momento non risultano colonnine di ricarica in Friuli Venezia Giulia e in Veneto.",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                    item {
                        ActionButton(
                            if (locating) "Cerco la tua posizione…" else "Trova il più vicino",
                            onClick = {
                                requestLocation { p ->
                                    nearestId = when {
                                        fuel.daOsm -> osmPunti.minByOrNull {
                                            distanceKm(p.latitude, p.longitude, it.lat, it.lon)
                                        }?.id
                                        else -> impianti.minByOrNull { it.dist(p) ?: Double.MAX_VALUE }?.id
                                    }
                                }
                            },
                            icon = Icons.Filled.LocationOn,
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    val nid = nearestId
                    if (nid != null) {
                        item { Text("Il più vicino a te", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                        item(key = "vicino") {
                            PuntoCard(nid, impianti, osmPunti, loc, nid in favIds, fuel, comune?.area, ibrido, oggi, osmData?.aggiornato,
                                onFav = { vm.favorites.toggle(Favorites.Section.CARBURANTI, nid) },
                                onDettagli = { dettagliId = nid }, context = context, compatta = true)
                        }
                    }
                    item {
                        Column {
                            Text("I tuoi preferiti", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (it.liberafvg.emergenze.data.Caricamento.inAggiornamento(state.loading, state.loaded != null) ||
                                it.liberafvg.emergenze.data.Caricamento.inAggiornamento(osmState.loading, osmState.loaded != null)
                            ) {
                                Text("aggiornamento…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (favImpianti.isEmpty() && favOsm.isEmpty()) {
                        item {
                            val haDati = state.loaded != null || osmState.loaded != null
                            val attesa = it.liberafvg.emergenze.data.Caricamento.attesaIniziale(
                                state.loading || osmState.loading,
                                haDati,
                            )
                            Text(
                                if (attesa) "Caricamento…"
                                else "Non hai ancora preferiti. Apri la Mappa, tocca un punto e aggiungilo.",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                    items(favImpianti, key = { "fi:" + it.id }) { imp ->
                        PuntoCard(imp.id, impianti, osmPunti, loc, true, fuel, comune?.area, ibrido, oggi, osmData?.aggiornato,
                            onFav = { vm.favorites.toggle(Favorites.Section.CARBURANTI, imp.id) },
                            onDettagli = { dettagliId = imp.id }, context = context, compatta = true)
                    }
                    items(favOsm, key = { "fo:" + it.id }) { p ->
                        PuntoCard(p.id, impianti, osmPunti, loc, true, fuel, comune?.area, ibrido, oggi, osmData?.aggiornato,
                            onFav = { vm.favorites.toggle(Favorites.Section.CARBURANTI, p.id) },
                            onDettagli = { dettagliId = p.id }, context = context, compatta = true)
                    }
                    item {
                        val err = state.error ?: state.loaded?.error
                        if (err != null) Text("⚠ $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        val estr = state.loaded?.data?.estrazione
                        if (estr != null && fuel.daMimit) {
                            Text("Prezzi MIMIT «alle 8» del $estr. Si aggiornano al massimo una volta al giorno.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (fuel.daOsm && osmData != null) {
                            Text("Dati OSM aggiornati al ${formatDataIt(osmData.aggiornato)}. ${osmData.attribuzione}, licenza ODbL.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else if (tab == 1) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (fuel.daOsm && osmPunti.isEmpty() && !osmState.loading) {
                        Text(
                            if (fuel == CarburanteVeicolo.IDROGENO)
                                "Al momento non risultano distributori a idrogeno in Friuli Venezia Giulia e in Veneto."
                            else
                                "Al momento non risultano colonnine di ricarica in Friuli Venezia Giulia e in Veneto.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    } else {
                        val points = if (fuel.daOsm) {
                            osmPunti.map {
                                MapPoint(it.id, it.lat, it.lon, it.titolo,
                                    if (it.id in favIds) 0xFFFFC107.toInt() else 0xFF1565C0.toInt(),
                                    it.id in favIds, label = null)
                            }
                        } else {
                            impianti.map {
                                val rif = FiltriCarburante.prezzoRiferimento(it, fuel, oggi, comune?.area, ibrido, comune != null)
                                val label = rif?.let { r ->
                                    val n = formatEuroLitro(r.principale).replace(" €/l", "")
                                    if (r.indicativo) "$n ind." else n
                                }
                                MapPoint(it.id, it.lat, it.lon, it.titolo,
                                    if (it.id in favIds) 0xFFFFC107.toInt() else 0xFF0D47A1.toInt(),
                                    it.id in favIds, label = label)
                            }
                        }
                        OsmMap(points, loc?.latitude, loc?.longitude, selectedId,
                            onMarkerClick = { selectedId = it }, onMapTap = { selectedId = null },
                            modifier = Modifier.fillMaxSize())
                    }
                    val sid = selectedId
                    if (sid != null) {
                        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp), tonalElevation = 4.dp, shadowElevation = 4.dp, shape = MaterialTheme.shapes.medium) {
                            PuntoCard(sid, impianti, osmPunti, loc, sid in favIds, fuel, comune?.area, ibrido, oggi, osmData?.aggiornato,
                                onFav = { vm.favorites.toggle(Favorites.Section.CARBURANTI, sid) },
                                onDettagli = { dettagliId = sid }, context = context, compatta = true,
                                onChiudi = { selectedId = null })
                        }
                    }
                }
            } else {
                Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Buono sconto (QR)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (qrPresente) {
                        Text("Il QR è salvato su questo telefono. L'app ufficiale della Regione resta il riferimento.", style = MaterialTheme.typography.bodyLarge)
                        ActionButton("Mostra il QR a schermo intero", { mostraQr = true })
                    } else {
                        Text("Non hai ancora un QR. Scegli lo screenshot di quello dell'app ufficiale: verrà salvato solo qui.", style = MaterialTheme.typography.bodyLarge)
                        ActionButton("Scegli lo screenshot del QR", { scegliQr() })
                    }
                    if (qrErrore != null) Text("⚠ $qrErrore", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    val did = dettagliId
    if (did != null) {
        AlertDialog(
            onDismissRequest = { dettagliId = null },
            confirmButton = { TextButton(onClick = { dettagliId = null }) { Text("Chiudi") } },
            title = null,
            text = {
                PuntoCard(did, impianti, osmPunti, loc, did in favIds, fuel, comune?.area, ibrido, oggi, osmData?.aggiornato,
                    onFav = { vm.favorites.toggle(Favorites.Section.CARBURANTI, did) },
                    onDettagli = {}, context = context, compatta = false)
            },
        )
    }
    if (mostraPerche) {
        AlertDialog(
            onDismissRequest = { mostraPerche = false },
            confirmButton = { TextButton(onClick = { mostraPerche = false }) { Text("Ho capito") } },
            title = { Text("Sconto regionale") },
            text = { Text(AVVISO_ADERENTI_LUNGO, style = MaterialTheme.typography.bodyLarge) },
        )
    }
    if (mostraQr) {
        val f = vm.qrStore.file()
        if (f != null) QrSchermoIntero(f.absolutePath) { mostraQr = false; if (tab == 2) { /* resta sulla scheda QR */ } }
        else mostraQr = false
    }
}

@Composable
private fun PuntoCard(
    id: String,
    impianti: List<Impianto>,
    osm: List<OsmPunto>,
    loc: android.location.Location?,
    fav: Boolean,
    fuel: CarburanteVeicolo,
    area: Int?,
    ibrido: Boolean,
    oggi: LocalDate,
    osmAggiornato: String?,
    onFav: () -> Unit,
    onDettagli: () -> Unit,
    context: android.content.Context,
    compatta: Boolean,
    onChiudi: (() -> Unit)? = null,
) {
    val imp = impianti.firstOrNull { it.id == id }
    val os = osm.firstOrNull { it.id == id }
    val titolo = imp?.titolo ?: os?.titolo ?: id
    val indirizzo = imp?.indirizzoCompleto ?: listOfNotNull(os?.indirizzo, os?.operatore).joinToString(" · ")
    val dist = when {
        loc != null && imp != null -> imp.dist(loc)
        loc != null && os != null -> distanceKm(loc.latitude, loc.longitude, os.lat, os.lon)
        else -> null
    }
    val residenteFvg = area != null
    val rif = imp?.let { FiltriCarburante.prezzoRiferimento(it, fuel, oggi, area, ibrido, residenteFvg) }

    androidx.compose.material3.OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { if (compatta) onDettagli() },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (indirizzo.isNotBlank()) Text(indirizzo, style = MaterialTheme.typography.bodyMedium)
                    if (dist != null) Text("A ${formatKm(dist)} da te (in linea d'aria)", style = MaterialTheme.typography.bodyMedium)
                }
                if (onChiudi != null) IconButton(onClick = onChiudi) { Icon(Icons.Filled.Close, "Chiudi") }
            }
            if (rif != null) {
                val modo = if (rif.modo == "servito") " servito" else ""
                Text(
                    formatEuroLitro(rif.principale) + modo,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp),
                    fontWeight = FontWeight.Bold,
                    color = if (rif.indicativo) Color(0xFF1B5E20) else Color.Unspecified,
                )
                if (rif.indicativo && rif.senzaSconto != null) {
                    Text("indicativo", style = MaterialTheme.typography.labelMedium, color = Color(0xFF1B5E20))
                    Text("senza sconto ${formatEuroLitro(rif.senzaSconto)}", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (os != null) {
                os.potenza?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                if (os.spine.isNotEmpty()) Text(os.spine.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
            if (compatta) {
                Text("Dettagli ▼", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                ActionButton(if (fav) "Togli dai preferiti" else "Aggiungi ai preferiti", onFav, icon = Icons.Filled.Star, outlined = true)
            } else {
                if (imp != null) {
                    if (imp.etichettaProvincia.isNotBlank()) {
                        Text(imp.etichettaProvincia, style = MaterialTheme.typography.bodyMedium)
                    }
                    val presenti = FiltriCarburante.prezziPresenti(imp.prezzi)
                    for (p in presenti) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(p.descrizione, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (p.self != null) {
                                val ind = FiltriCarburante.prezzoIndicativoVeicolo(
                                    PrezzoVisibile(p.descrizione, p.self, "self"), fuel, oggi, area, ibrido,
                                    stazioneInFvg = imp.inFvg, residenteFvg = residenteFvg,
                                )
                                if (ind != null && FiltriCarburante.tipoDi(p.descrizione)?.haScontoRegionale == true) {
                                    Text("Self-service: ${formatEuroLitro(ind)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color(0xFF1B5E20))
                                    Text("indicativo · senza sconto ${formatEuroLitro(p.self)}", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    Text("Self-service: ${formatEuroLitro(p.self)}", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            if (p.servito != null) {
                                val ind = FiltriCarburante.prezzoIndicativoVeicolo(
                                    PrezzoVisibile(p.descrizione, p.servito, "servito"), fuel, oggi, area, ibrido,
                                    stazioneInFvg = imp.inFvg, residenteFvg = residenteFvg,
                                )
                                if (ind != null && FiltriCarburante.tipoDi(p.descrizione)?.haScontoRegionale == true) {
                                    Text("Servito: ${formatEuroLitro(ind)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color(0xFF1B5E20))
                                    Text("indicativo · senza sconto ${formatEuroLitro(p.servito)}", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    Text("Servito: ${formatEuroLitro(p.servito)}", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            p.aggiornato?.let { Text("Aggiornato: $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    imp.tipo?.let { Text("Tipo impianto: $it", style = MaterialTheme.typography.bodyMedium) }
                    ActionRow(phone = null, lat = imp.lat, lon = imp.lon, label = imp.titolo, context = context)
                }
                if (os != null) {
                    os.operatore?.let { Text("Gestore: $it", style = MaterialTheme.typography.bodyMedium) }
                    os.accesso?.let { Text("Accesso: $it", style = MaterialTheme.typography.bodyMedium) }
                    if (osmAggiornato != null) Text("Dati OSM aggiornati al ${formatDataIt(osmAggiornato)}. © OpenStreetMap contributors (ODbL).", style = MaterialTheme.typography.bodySmall)
                    ActionRow(phone = null, lat = os.lat, lon = os.lon, label = os.titolo, context = context)
                }
                ActionButton(if (fav) "Togli dai preferiti" else "Aggiungi ai preferiti", onFav, icon = Icons.Filled.Star, outlined = true)
            }
        }
    }
}

@Composable
private fun QrSchermoIntero(percorso: String, onClose: () -> Unit) {
    val view = LocalView.current
    val activity = view.context as? Activity
    DisposableEffect(Unit) {
        val w = activity?.window
        val old = w?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (w != null) w.attributes = w.attributes.apply { screenBrightness = 1f }
        onDispose { if (w != null) w.attributes = w.attributes.apply { screenBrightness = old } }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
            AndroidView(factory = { ctx ->
                ImageView(ctx).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(BitmapFactory.decodeFile(percorso))
                    contentDescription = "QR dello sconto regionale"
                }
            }, modifier = Modifier.fillMaxSize().padding(16.dp))
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Chiudi", tint = Color.Black)
            }
        }
    }
}

fun formatEuroLitro(v: Double): String = String.format(Locale.ITALY, "%.3f €/l", v)

fun formatDataIt(iso: String): String {
    val p = iso.split("-")
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}

fun Impianto.dist(loc: android.location.Location?): Double? =
    if (loc != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null
