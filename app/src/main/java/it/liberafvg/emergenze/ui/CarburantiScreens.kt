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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.data.CachePolicy
import it.liberafvg.emergenze.data.ComuneResidenza
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.data.Impianto
import it.liberafvg.emergenze.data.Sconto
import it.liberafvg.emergenze.util.formatKm
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

const val AVVISO_ADERENTI =
    "Lo sconto regionale vale solo nei distributori aderenti: chiedi al gestore prima di fare rifornimento. " +
        "L'elenco aggiornato degli aderenti è nell'app ufficiale della Regione."

@Composable
fun CarburantiRoot(vm: MainViewModel, locReq: LocationRequestState, onHome: () -> Unit) {
    val comuneIstat by vm.settings.comuneIstat.collectAsStateWithLifecycle()
    val onboarded by vm.settings.carburantiOnboardingDone.collectAsStateWithLifecycle()
    var gestisci by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }

    when {
        comuneIstat.isNullOrBlank() -> ScegliComuneResidenzaScreen(vm, onHome)
        !onboarded || gestisci -> Surface(Modifier.fillMaxSize().systemBarsPadding()) {
            ChooseFavoritesScreen(
                vm, Favorites.Section.CARBURANTI,
                stepLabel = if (!onboarded) "Carburante: primo avvio" else null,
                doneText = if (!onboarded) "Fatto" else "Chiudi",
                onDone = {
                    vm.settings.setCarburantiOnboardingDone(true)
                    gestisci = false
                },
                onSkip = if (!onboarded) ({
                    vm.settings.setCarburantiOnboardingDone(true)
                    gestisci = false
                }) else null,
            )
        }
        info -> CarburantiInfoScreen(vm, onHome = onHome, onBack = { info = false })
        else -> CarburantiListaScreen(vm, locReq, onHome, onManage = { gestisci = true }, onInfo = { info = true })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScegliComuneResidenzaScreen(vm: MainViewModel, onHome: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val filtrati = remember(q, vm.comuniResidenza) {
        val s = q.trim().lowercase(Locale.ITALIAN)
        vm.comuniResidenza.filter { c ->
            s.isEmpty() || c.nome.lowercase(Locale.ITALIAN).contains(s) ||
                c.alias.any { it.lowercase(Locale.ITALIAN).contains(s) } || c.istat.contains(s)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Comune di residenza") },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            Text(
                "Per calcolare il prezzo indicativo con lo sconto regionale serve il comune di residenza " +
                    "(è l'area del comune che conta, non quella del distributore). La scelta resta solo su questo telefono.",
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp),
            )
            OutlinedTextField(
                q, { q = it }, singleLine = true,
                placeholder = { Text("Cerca il comune, es. Udine") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(filtrati, key = { it.istat }) { c ->
                    TextButton(
                        onClick = { vm.settings.setComuneResidenza(c.istat) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(c.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Area ${c.area}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarburantiListaScreen(
    vm: MainViewModel,
    locReq: LocationRequestState,
    onHome: () -> Unit,
    onManage: () -> Unit,
    onInfo: () -> Unit,
) {
    val requestLocation = locReq.request
    val state by vm.carburanti.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val ibrido by vm.settings.ibrido.collectAsStateWithLifecycle()
    val qrPresente by vm.qrPresente.collectAsStateWithLifecycle()
    val qrErrore by vm.qrErrore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadCarburanti() }

    val comune = vm.comuneResidenza()
    val oggi = remember { LocalDate.now() }
    val importi = comune?.let { Sconto.importiInVigore(oggi, it.area, ibrido) }

    val favIds = favs[Favorites.Section.CARBURANTI].orEmpty()
    val all = state.loaded?.data?.impianti.orEmpty()
    val favList = all.filter { it.id in favIds }
        .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.titolo })
    var nearestId by rememberSaveable { mutableStateOf<String?>(null) }
    val nearest = all.firstOrNull { it.id == nearestId }
    var mostraQr by rememberSaveable { mutableStateOf(false) }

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

    val l = state.loaded
    val dataEstrazione = l?.data?.estrazione
    val scaricatoIl = l?.fetchedAt?.let { SimpleDateFormat("dd/MM/yyyy", Locale.ITALY).format(Date(it)) }
    val stale = l != null && (l.stale || !CachePolicy.isFresh(l.fetchedAt, System.currentTimeMillis()))
    val statoTesto = when {
        l == null && state.loading -> "Caricamento dei prezzi…"
        dataEstrazione != null && scaricatoIl != null ->
            "Prezzi MIMIT «alle 8» del $dataEstrazione (scaricati il $scaricatoIl)" +
                (if (stale) " — NON aggiornati." else ".") + " Si aggiornano al massimo una volta al giorno."
        scaricatoIl != null ->
            "Dati scaricati il $scaricatoIl" + (if (stale) " — NON aggiornati." else ".")
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Carburante") },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
                actions = {
                    IconButton(onClick = onInfo) { Icon(Icons.Filled.Info, "Informazioni e impostazioni") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { pad ->
        val locatingBar by vm.locating.collectAsStateWithLifecycle()
        val progress by vm.locationProgress.collectAsStateWithLifecycle()
        val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
        val manual by vm.manualComune.collectAsStateWithLifecycle()
        Column(Modifier.fillMaxSize().padding(pad)) {
        LocationBar(locatingBar, progress, locMsg, manual,
            onCancel = { vm.cancelLocation() },
            onRetry = { requestLocation(locReq.lastNearest() ?: {}) },
            onPickComune = { locReq.setShowPicker(true) })
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(AVVISO_ADERENTI, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                QrCard(
                    presente = qrPresente,
                    errore = qrErrore,
                    onMostra = { mostraQr = true },
                    onScegli = { scegliQr() },
                    onElimina = { vm.eliminaQr() },
                )
            }
            item {
                ComuneScontoRiga(comune, importi, ibrido,
                    onIbrido = { vm.settings.setIbrido(it) },
                    onCambiaComune = {
                        vm.settings.setComuneResidenza(null)
                    },
                )
            }
            item {
                ActionButton(
                    if (locating) "Cerco la tua posizione…" else "Trova il distributore più vicino",
                    onClick = {
                        requestLocation { p ->
                            nearestId = all.filter { it.lat != 0.0 }.minByOrNull { it.dist(p) ?: Double.MAX_VALUE }?.id
                        }
                    },
                    icon = Icons.Filled.LocationOn,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (nearest != null) {
                item { Text("Il distributore più vicino a te", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item(key = "vicino") {
                    ImpiantoCard(nearest, nearest.dist(loc), nearest.id in favIds,
                        { vm.favorites.toggle(Favorites.Section.CARBURANTI, nearest.id) },
                        comune?.area, ibrido, oggi, context)
                }
            }
            item {
                Text("I tuoi preferiti", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            if (favList.isEmpty()) {
                item {
                    Text(
                        if (state.loading) "Caricamento…"
                        else "Non hai ancora scelto i distributori. Usa il pulsante qui sotto per aggiungerne dalla mappa.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(favList, key = { "f:" + it.id }) { imp ->
                ImpiantoCard(imp, imp.dist(loc), true,
                    { vm.favorites.toggle(Favorites.Section.CARBURANTI, imp.id) },
                    comune?.area, ibrido, oggi, context)
            }
            item { ActionButton("Aggiungi o togli dalla mappa", onManage, icon = Icons.Filled.Place, outlined = true) }
            item {
                Column {
                    if (state.error != null) Text("⚠ ${state.error}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    else if (l?.error != null) Text("⚠ ${l.error}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    if (statoTesto != null) Text(statoTesto, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Fonte prezzi: Ministero delle Imprese e del Made in Italy, open data «Prezzi praticati e anagrafica degli impianti», licenza IODL 2.0.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        }
    }

    if (mostraQr) {
        val f = vm.qrStore.file()
        if (f != null) QrSchermoIntero(percorso = f.absolutePath, onClose = { mostraQr = false })
        else mostraQr = false
    }
}

@Composable
private fun QrCard(presente: Boolean, errore: String?, onMostra: () -> Unit, onScegli: () -> Unit, onElimina: () -> Unit) {
    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Buono sconto (QR)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Puoi incollare lo screenshot del QR dell'app ufficiale della Regione. Resta solo su questo telefono. " +
                    "L'app ufficiale è il riferimento: il codice potrebbe cambiare.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (presente) {
                ActionButton("Mostra il QR a schermo intero", onMostra, icon = Icons.Filled.Star)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ActionButton("Sostituisci", onScegli, Modifier.weight(1f), outlined = true)
                    ActionButton("Elimina", onElimina, Modifier.weight(1f), outlined = true)
                }
            } else {
                ActionButton("Scegli lo screenshot del QR", onScegli, outlined = true)
            }
            if (errore != null) Text("⚠ $errore", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ComuneScontoRiga(
    comune: ComuneResidenza?,
    importi: it.liberafvg.emergenze.data.ImportiSconto?,
    ibrido: Boolean,
    onIbrido: (Boolean) -> Unit,
    onCambiaComune: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (comune != null) {
            Text("Residenza: ${comune.nome} (Area ${comune.area})", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        if (importi != null) {
            val ibr = if (importi.ibridoExtra > 0) " + 0,05 ibrido" else ""
            Text(
                "Sconto in vigore fino al ${importi.validiFinoAl.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}: " +
                    "benzina −${formatEuro(importi.benzina)}/l, gasolio −${formatEuro(importi.gasolio)}/l$ibr. " +
                    "I prezzi «con sconto» sono indicativi.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Text(
                "Importi da verificare: la validità della DGR 1400/2026 è scaduta il 31/12/2026. I prezzi sono mostrati senza sconto.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().semantics { role = Role.Checkbox }) {
            Checkbox(checked = ibrido, onCheckedChange = onIbrido)
            Text("Veicolo ibrido (+0,05 €/l, L.R. 14/2010)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        TextButton(onClick = onCambiaComune) { Text("Cambia comune di residenza") }
    }
}

@Composable
fun ImpiantoCard(
    imp: Impianto,
    dist: Double?,
    fav: Boolean,
    onFav: () -> Unit,
    area: Int?,
    ibrido: Boolean,
    oggi: LocalDate,
    context: android.content.Context,
) {
    var expanded by rememberSaveable(imp.id) { mutableStateOf(false) }
    val border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    androidx.compose.material3.OutlinedCard(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = border,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(imp.titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(imp.indirizzoCompleto, style = MaterialTheme.typography.bodyMedium)
            if (dist != null) Text("A ${formatKm(dist)} da te (in linea d'aria)", style = MaterialTheme.typography.bodyMedium)
            PrezziBlocco(imp, area, ibrido, oggi, dettagli = false)
            Text(if (expanded) "Chiudi dettagli ▲" else "Dettagli ▼",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            if (expanded) {
                PrezziBlocco(imp, area, ibrido, oggi, dettagli = true)
                imp.tipo?.let { Text("Tipo impianto: $it", style = MaterialTheme.typography.bodyMedium) }
                imp.gestore?.let { Text("Gestore: $it", style = MaterialTheme.typography.bodyMedium) }
                ActionRow(phone = null, lat = imp.lat, lon = imp.lon, label = imp.titolo, context = context)
                ActionButton(if (fav) "Togli dai preferiti" else "Aggiungi ai preferiti", onFav, icon = Icons.Filled.Star, outlined = true)
            }
        }
    }
}

@Composable
private fun PrezziBlocco(imp: Impianto, area: Int?, ibrido: Boolean, oggi: LocalDate, dettagli: Boolean) {
    if (imp.prezzi.isEmpty()) {
        if (dettagli) Text("Nessun prezzo dichiarato in questo aggiornamento.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    if (!dettagli) {
        // in elenco: benzina e gasolio self se c'è, altrimenti servito
        for (p in imp.prezzi.filter { Sconto.carburanteScontabile(it.descrizione) != null }.ifEmpty { imp.prezzi.take(2) }) {
            val vis = p.self ?: p.servito
            if (vis != null) {
                val modo = when {
                    p.self != null -> "self"
                    else -> "servito"
                }
                Text("${p.descrizione} $modo ${formatEuroLitro(vis)}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Indicativo(vis, p.descrizione, area, ibrido, oggi)
            }
        }
        return
    }
    for (p in imp.prezzi) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(p.descrizione, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (p.self != null) {
                Text("Self-service: ${formatEuroLitro(p.self)}", style = MaterialTheme.typography.bodyLarge)
                Indicativo(p.self, p.descrizione, area, ibrido, oggi)
            }
            if (p.servito != null) {
                Text("Servito: ${formatEuroLitro(p.servito)}", style = MaterialTheme.typography.bodyLarge)
                Indicativo(p.servito, p.descrizione, area, ibrido, oggi)
            }
            p.aggiornato?.let { Text("Aggiornato: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Indicativo(prezzo: Double, desc: String, area: Int?, ibrido: Boolean, oggi: LocalDate) {
    if (area == null) return
    if (Sconto.carburanteScontabile(desc) == null) return
    val v = Sconto.prezzoIndicativo(prezzo, desc, oggi, area, ibrido)
    if (v != null) {
        Text("Prezzo indicativo con sconto: ${formatEuroLitro(v)}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF1B5E20))
    }
}

@Composable
private fun QrSchermoIntero(percorso: String, onClose: () -> Unit) {
    val view = LocalView.current
    val activity = view.context as? Activity
    DisposableEffect(Unit) {
        val w = activity?.window
        val old = w?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (w != null) {
            w.attributes = w.attributes.apply { screenBrightness = 1f }
        }
        onDispose {
            if (w != null) {
                w.attributes = w.attributes.apply { screenBrightness = old }
            }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        val bmp = BitmapFactory.decodeFile(percorso)
                        setImageBitmap(bmp)
                        contentDescription = "QR dello sconto regionale"
                    }
                },
                modifier = Modifier.fillMaxSize().padding(16.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Chiudi", tint = Color.Black)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarburantiInfoScreen(vm: MainViewModel, onHome: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val ibrido by vm.settings.ibrido.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Carburante: informazioni") },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
                actions = { TextButton(onClick = onBack) { Text("Chiudi") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Avvertenze", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(AVVISO_ADERENTI, style = MaterialTheme.typography.bodyMedium)
            Text(
                "I prezzi «con sconto» sono puramente indicativi: lo sconto reale dipende dall'adesione del gestore, " +
                    "dal comune di residenza, dal tipo di veicolo e dalle regole in vigore al momento del rifornimento. " +
                    "Per il buono sconto l'app ufficiale della Regione resta il riferimento.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Impostazioni", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            val comune = vm.comuneResidenza()
            Text("Comune di residenza: ${comune?.nome ?: "non scelto"}" + (comune?.let { " (Area ${it.area})" } ?: ""), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { vm.settings.setComuneResidenza(null); onBack() }, modifier = Modifier.fillMaxWidth()) {
                Text("Cambia comune di residenza")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = ibrido, onCheckedChange = { vm.settings.setIbrido(it) })
                Text("Veicolo ibrido (+0,05 €/l)", style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = { vm.settings.setCarburantiOnboardingDone(false); onBack() }, modifier = Modifier.fillMaxWidth()) {
                Text("Rifai la scelta dei distributori preferiti")
            }
            Text("Privacy", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(
                "• Nessun tracker, nessuna libreria Google.\n" +
                    "• La posizione, se la chiedi, è usata solo sul telefono per le distanze in linea d'aria e non viene inviata.\n" +
                    "• L'elenco dei distributori si scarica intero (MIMIT o, se non raggiungibile, il cruscotto open data derivato dalla stessa fonte): nelle richieste non c'è la tua posizione.\n" +
                    "• Il comune di residenza, l'opzione ibrido, i preferiti e lo screenshot del QR restano solo su questo telefono.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Fonti", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(
                "• Prezzi e anagrafica: Ministero delle Imprese e del Made in Italy, dataset «Prezzi praticati e anagrafica degli impianti» (anagrafica_impianti_attivi.csv e prezzo_alle_8.csv), licenza IODL 2.0. Eventuale fallback: cruscotto-italia.dati.gov.it, stessa fonte e licenza.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { openUrl(context, "https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti") }) {
                Text("Open data MIMIT carburanti")
            }
            Text(
                "• Importi dello sconto: Delibera di Giunta regionale n. 1400 del 2/10/2026 (BUR n. 40 del 7/10/2026), in vigore dal 1/10/2026 al 31/12/2026. Extra ibrido: L.R. 14/2010, art. 3, comma 7. Aree per comune di residenza: portale carburanti.regione.fvg.it.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { openUrl(context, "https://carburanti.regione.fvg.it/riduzioni.asp") }) {
                Text("Portale regionale delle riduzioni")
            }
            Text("App non ufficiale, non affiliata a Regione FVG, Insiel o al MIMIT.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

fun formatEuro(v: Double): String = String.format(Locale.ITALY, "%.2f €", v)

fun formatEuroLitro(v: Double): String = String.format(Locale.ITALY, "%.3f €/l", v)

fun Impianto.dist(loc: android.location.Location?): Double? =
    if (loc != null) it.liberafvg.emergenze.util.distanceKm(loc.latitude, loc.longitude, lat, lon) else null
