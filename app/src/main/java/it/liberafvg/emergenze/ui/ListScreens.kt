package it.liberafvg.emergenze.ui

import android.content.Context
import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.Favorites.Section
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.ProntoSoccorso
import it.liberafvg.emergenze.data.TipoEsercizio
import it.liberafvg.emergenze.data.TipoSede
import it.liberafvg.emergenze.util.FarmaciaStatus
import it.liberafvg.emergenze.util.farmaciaStatus
import it.liberafvg.emergenze.util.formatAttesa
import it.liberafvg.emergenze.util.formatKm
import it.liberafvg.emergenze.util.guardiaAttiva
import it.liberafvg.emergenze.util.orariSettimanaFarmacia
import it.liberafvg.emergenze.util.orariSettimanaGuardia
import it.liberafvg.emergenze.util.psAttesaMediaMinuti
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Schermate principali: lista dei preferiti + "il più vicino"; dettagli al tocco sulla scheda.
// ---------------------------------------------------------------------------------------------

private val ActionButtonHeight = 60.dp
private val Green = Color(0xFF1B5E20)
private val Purple = Color(0xFF4A148C)
private val Teal = Color(0xFF006064)

@Composable
fun ActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
              container: Color = MaterialTheme.colorScheme.primary, content: Color = Color.White, outlined: Boolean = false) {
    val inner: @Composable RowScope.() -> Unit = {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
    if (outlined) OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = ActionButtonHeight),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface), content = inner)
    else Button(onClick, modifier.fillMaxWidth().heightIn(min = ActionButtonHeight),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content), content = inner)
}

@Composable
private fun InfoCard(onClick: (() -> Unit)?, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val border = BorderStroke(if (highlight) 2.dp else 1.dp, if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
    val colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    if (onClick != null) OutlinedCard(onClick = onClick, Modifier.fillMaxWidth(), colors = colors, border = border) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    } else OutlinedCard(Modifier.fillMaxWidth(), colors = colors, border = border) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun DistanceText(km: Double?) {
    if (km != null) Text("A ${formatKm(km)} da te (in linea d'aria)", style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun FavToggleButton(fav: Boolean, onToggle: () -> Unit) {
    ActionButton(if (fav) "Togli dai preferiti" else "Aggiungi ai preferiti", onToggle, icon = Icons.Filled.Star, outlined = true)
}

@Composable
private fun TapHint(expanded: Boolean) {
    Text(if (expanded) "Chiudi dettagli ▲" else "Dettagli ▼",
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

/** Struttura comune delle tre sezioni nella vista semplice. */
@Composable
private fun <T> SectionList(
    favList: List<T>,
    key: (T) -> String,
    nearest: T?,
    nearestIsFav: Boolean,
    nearestTitle: String,
    nearestButton: String,
    onNearest: () -> Unit,
    locating: Boolean,
    onManage: () -> Unit,
    emptyWhat: String,
    status: String?,
    error: String?,
    loading: Boolean,
    haDati: Boolean = false,
    top: (@Composable () -> Unit)? = null,
    moreNearest: List<T> = emptyList(),
    card: @Composable (T) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (top != null) item { top() }
        item {
            ActionButton(if (locating) "Cerco la tua posizione…" else nearestButton, onNearest, icon = Icons.Filled.LocationOn,
                container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        if (nearest != null) {
            item { Text(nearestTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            item(key = "vicino") { card(nearest) }
            if (moreNearest.isNotEmpty()) {
                item(key = "altre-vicine") { Text("Altre vicine a te", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(moreNearest, key = { "n:" + key(it) }) { card(it) }
            }
        }
        item {
            Column(Modifier.padding(top = 4.dp)) {
                Text("I tuoi preferiti", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (it.liberafvg.emergenze.data.Caricamento.inAggiornamento(loading, haDati)) {
                    Text("aggiornamento…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (favList.isEmpty()) item {
            Text(
                if (it.liberafvg.emergenze.data.Caricamento.attesaIniziale(loading, haDati)) "Caricamento…"
                else "Non hai ancora scelto $emptyWhat. Usa il pulsante qui sotto per aggiungerne dalla mappa.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        items(favList, key = { "f:" + key(it) }) { card(it) }
        item { ActionButton("Aggiungi o togli dalla mappa", onManage, icon = Icons.Filled.Place, outlined = true) }
        item {
            Column {
                if (error != null) Text("⚠ $error", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ----------------------------------------- Pronto Soccorso -----------------------------------------

@Composable
fun PsListScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit, onManage: () -> Unit) {
    val state by vm.ps.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadPs() }
    // aggiorna da solo ogni 5 minuti mentre la schermata è aperta (la cache impedisce richieste più frequenti)
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(5 * 60_000L); vm.loadPs() } }
    var nearestId by rememberSaveable { mutableStateOf<String?>(null) }
    val favIds = favs[Section.PS].orEmpty()
    val all = state.loaded?.data?.list.orEmpty()
    val favList = all.filter { it.id.toString() in favIds }
        .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.name })
    val nearest = all.firstOrNull { it.id == nearestId }
    val l = state.loaded
    SectionList(
        favList, { it.id.toString() }, nearest, nearest?.id?.toString() in favIds,
        "Il Pronto Soccorso più vicino a te", "Trova il Pronto Soccorso più vicino",
        onNearest = {
            requestLocation { p ->
                nearestId = all.filter { it.lat != null }.minWithOrNull(compareBy<ProntoSoccorso>({ it.dist(p)!! }, { it.pediatric }))?.id
            }
        },
        locating = locating, onManage = onManage, emptyWhat = "i Pronto Soccorso",
        status = accennoStale(l?.stale),
        error = state.error ?: l?.error, loading = state.loading, haDati = l != null,
    ) { ps ->
        PsCard(ps, ps.dist(loc), ps.id.toString() in favIds, { vm.favorites.toggle(Section.PS, ps.id.toString()) }, context)
    }
}

@Composable
private fun CountBox(label: String, n: Int, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$n", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun PsCard(ps: ProntoSoccorso, dist: Double?, fav: Boolean, onFav: () -> Unit, context: Context) {
    var expanded by rememberSaveable(ps.id) { mutableStateOf(false) }
    val attesa = psAttesaMediaMinuti(ps)
    InfoCard(onClick = { expanded = !expanded }) {
        Text(ps.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { if (fav) stateDescription = "Nei preferiti" })
        val sotto = listOfNotNull(
            ps.comune,
            "stagionale".takeIf { ps.stagionale },
            "Punto di primo intervento".takeIf { ps.ppi && !ps.name.contains("primo intervento", true) },
        ).joinToString(" · ")
        if (sotto.isNotBlank()) Text(sotto, style = MaterialTheme.typography.bodyMedium)
        DistanceText(dist)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CountBox("in attesa", ps.waiting, Modifier.weight(1f))
            CountBox("in trattamento", ps.inVisit, Modifier.weight(1f))
        }
        if (ps.pubblicaMinuti) {
            Text(
                if (attesa != null) "Attesa media: ${formatAttesa(attesa)}" else "Attesa media: non disponibile",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
        }
        TapHint(expanded)
        if (expanded) {
            Text("Dettaglio per codice colore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            PsColorTable(ps, MaterialTheme.typography.bodyMedium, MaterialTheme.typography.bodyMedium)
            if (ps.pubblicaMinuti) {
                Text("L'attesa media qui sopra è la media dei tempi dei vari codici colore, pesata per il numero di pazienti. " +
                    "Il codice colore lo decide il personale al triage in base alla gravità.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("Il Veneto pubblica solo quante persone sono in attesa e in trattamento, senza i minuti. " +
                    "Il codice colore lo decide il personale al triage in base alla gravità.", style = MaterialTheme.typography.bodyMedium)
            }
            ps.info?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.tertiary) }
            Text(listOfNotNull(ps.address, ps.comune).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            if (ps.lat != null && ps.lon != null) ActionButton("Indicazioni stradali", { navigate(context, ps.lat, ps.lon, ps.name) }, icon = Icons.Filled.Place)
            ps.phone?.let { ph -> ActionButton("Chiama il centralino", { dial(context, ph) }, icon = Icons.Filled.Call, outlined = true) }
            FavToggleButton(fav, onFav)
        }
    }
}

// ----------------------------------------- Guardia medica -----------------------------------------

@Composable
fun GuardieListScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit, onManage: () -> Unit) {
    val state by vm.guardie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadGuardie() }
    val now = rememberNow()
    var nearestId by rememberSaveable { mutableStateOf<String?>(null) }
    val favIds = favs[Section.GUARDIE].orEmpty()
    val all = state.loaded?.data.orEmpty()
    val favList = all.filter { it.id in favIds }
        .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.comune })
    val nearest = all.firstOrNull { it.id == nearestId }
    SectionList(
        favList, { it.id }, nearest, nearest?.id in favIds,
        "La sede attiva più vicina a te", "Trova la sede più vicina",
        onNearest = {
            requestLocation { p ->
                val withPos = all.filter { it.lat != null }
                val active = withPos.filter { guardiaAttiva(it, java.time.LocalDateTime.now()) == true }
                nearestId = (active.ifEmpty { withPos }).minByOrNull { it.dist(p)!! }?.id
            }
        },
        locating = locating, onManage = onManage, emptyWhat = "le sedi di guardia medica",
        status = accennoStale(state.loaded?.stale),
        error = state.error ?: state.loaded?.error, loading = state.loading, haDati = state.loaded != null,
        top = {
            InfoCard(null) {
                Text("Guardia medica: chiama il 116117", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Numero gratuito per problemi non urgenti la notte, nei weekend e nei festivi. " +
                    "Per accedere alla guardia medica bisogna prima telefonare.", style = MaterialTheme.typography.bodyMedium)
                ActionButton("Chiama 116117", { dial(context, "116117") }, icon = Icons.Filled.Call, container = Purple)
            }
        },
    ) { g -> GuardiaCard(g, g.dist(loc), g.id in favIds, guardiaAttiva(g, now), { vm.favorites.toggle(Section.GUARDIE, g.id) }, context) }
}

@Composable
fun GuardiaCard(g: GuardiaMedica, dist: Double?, fav: Boolean, attiva: Boolean?, onFav: () -> Unit, context: Context) {
    var expanded by rememberSaveable(g.id) { mutableStateOf(false) }
    val now = rememberNow()
    val amb = g.tipo == TipoSede.AMBULATORIO
    InfoCard(onClick = { expanded = !expanded }) {
        Text(g.titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (amb) Text("Diurno: tutti i giorni dalle 8 alle 20", style = MaterialTheme.typography.titleMedium,
            color = Teal, fontWeight = FontWeight.Bold)
        Text(listOfNotNull(g.presso, g.via).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        DistanceText(dist)
        when (attiva) {
            true -> Text("● Aperta adesso (indicativo)", style = MaterialTheme.typography.titleSmall, color = Green, fontWeight = FontWeight.Bold)
            false -> Text("○ Chiusa adesso (indicativo)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            null -> {}
        }
        g.nota?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }
        TapHint(expanded)
        if (expanded) {
            ActionButton("Chiama 116117", { dial(context, "116117") }, icon = Icons.Filled.Call, container = Purple)
            val altroTel = g.phone?.takeIf { it.isNotBlank() && it.filter { ch -> ch.isDigit() } != "116117" }
            altroTel?.let { ph -> ActionButton("Chiama $ph", { dial(context, ph) }, icon = Icons.Filled.Call, outlined = true) }
            val orariG = orariSettimanaGuardia(g, now.toLocalDate())
            if (orariG.isNotEmpty()) OrariSettimanaTable(orariG)
            else {
                g.feriale?.let { Text("Giorni feriali: $it", style = MaterialTheme.typography.bodyMedium) }
                g.prefestivo?.let { Text("Prefestivi (es. sabato): $it", style = MaterialTheme.typography.bodyMedium) }
                g.festivo?.let { Text("Domeniche e festivi: $it", style = MaterialTheme.typography.bodyMedium) }
            }
            if (g.comuniCompresi.isNotEmpty()) Text("Comuni serviti: " + g.comuniCompresi.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            if (g.lat != null && g.lon != null) {
                if (g.posizionePrecisa) ActionButton("Indicazioni stradali", { navigate(context, g.lat, g.lon, g.titolo) }, icon = Icons.Filled.Place, outlined = true)
                else Text("Punto sulla mappa: comune (l'indirizzo civico non è indicato dalle fonti ufficiali).", style = MaterialTheme.typography.bodyMedium)
            }
            g.fonte?.let { f ->
                Text("Fonte: ${f.etichetta} (verifica ${f.data})", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { openUrl(context, f.url) }) { Text("Apri la fonte ufficiale") }
            }
            g.correzione?.let { CorrectionNote(it, context) }
            FavToggleButton(fav, onFav)
        }
    }
}

// ----------------------------------------- Farmacie -----------------------------------------

@Composable
fun FarmacieListScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit, onManage: () -> Unit) {
    val provinceScelte = vm.settings.provinceFarmacie.collectAsStateWithLifecycle().value
    if (provinceScelte == null) {
        ProvinceFarmacieScreen(iniziali = null, onConferma = { vm.setProvinceFarmacie(it) })
        return
    }
    val state by vm.farmacie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(provinceScelte) { vm.loadFarmacie() }
    val now = rememberNow()
    val extra by vm.orariExtra.collectAsStateWithLifecycle()
    var mostraFarmacie by rememberSaveable { mutableStateOf(true) }
    var mostraParafarmacie by rememberSaveable { mutableStateOf(true) }
    var nearestId by rememberSaveable { mutableStateOf<String?>(null) }
    var altreVicine by rememberSaveable { mutableStateOf("") }
    var modificaId by rememberSaveable { mutableStateOf<String?>(null) }
    val favIds = favs[Section.FARMACIE].orEmpty()
    val allRaw = state.loaded?.data.orEmpty()
    val daModificare = modificaId?.let { id -> allRaw.firstOrNull { it.id == id } }
    if (daModificare != null) {
        ModificaOrariScreen(
            farmacia = daModificare,
            iniziale = extra.di(daModificare.id).manuali,
            onSalva = { giorni -> vm.salvaOrariManuali(daModificare.id, giorni); modificaId = null },
            onCancella = { vm.cancellaOrariManuali(daModificare.id); modificaId = null },
            onAnnulla = { modificaId = null },
        )
        return
    }
    val all = allRaw.filter {
        if (it.tipo == TipoEsercizio.PARAFARMACIA) mostraParafarmacie else mostraFarmacie
    }.ifEmpty {
        if (!mostraFarmacie && !mostraParafarmacie) allRaw.filter { it.tipo != TipoEsercizio.PARAFARMACIA } else emptyList()
    }
    val favList = all.filter { it.id in favIds }
        .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.name })
    val nearest = all.firstOrNull { it.id == nearestId }
    val altre = altreVicine.split(',').filter { it.isNotEmpty() }.mapNotNull { id -> all.firstOrNull { it.id == id } }
        .filter { it.id != nearest?.id }
    SectionList(
        favList, { it.id }, nearest, nearest?.id in favIds,
        "La farmacia aperta più vicina a te", "Trova la farmacia aperta più vicina",
        onNearest = {
            requestLocation { p ->
                val t = java.time.LocalDateTime.now()
                val withPos = all.filter { it.lat != null }
                val candidati = withPos.filter { s ->
                    val st = farmaciaStatus(s, t, vm.orariExtra.value.di(s.id))
                    st.open || !st.conosciuti
                }
                val ordinati = (candidati.ifEmpty { withPos }).sortedBy { it.dist(p) ?: Double.MAX_VALUE }
                nearestId = ordinati.firstOrNull()?.id
                altreVicine = ordinati.drop(1).take(4).joinToString(",") { it.id }
            }
        },
        locating = locating, onManage = onManage, emptyWhat = "le farmacie",
        status = accennoStale(state.loaded?.stale),
        error = state.error ?: state.loaded?.error, loading = state.loading, haDati = state.loaded != null,
        moreNearest = altre,
        top = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mostraFarmacie, onClick = {
                        mostraFarmacie = !mostraFarmacie
                        if (!mostraFarmacie && !mostraParafarmacie) mostraParafarmacie = true
                    }, label = { Text("Farmacie") })
                    FilterChip(selected = mostraParafarmacie, onClick = {
                        mostraParafarmacie = !mostraParafarmacie
                        if (!mostraFarmacie && !mostraParafarmacie) mostraFarmacie = true
                    }, label = { Text("Parafarmacie") })
                }
                if (mostraParafarmacie && allRaw.any { it.tipo == TipoEsercizio.PARAFARMACIA } &&
                    favList.none { it.tipo == TipoEsercizio.PARAFARMACIA }
                ) {
                    Text(
                        "Per vedere una parafarmacia qui, aggiungila ai preferiti con «Aggiungi o togli dalla mappa»; oppure usa «Trova la farmacia aperta più vicina».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) { f ->
        FarmaciaCard(
            f, farmaciaStatus(f, now, extra.di(f.id)), f.dist(loc), f.id in favIds,
            { vm.togglePreferitoFarmacia(f) }, context, extra.di(f.id),
            onModificaOrari = { modificaId = f.id },
        )
    }
}

@Composable
fun FarmaciaCard(
    f: Farmacia,
    s: FarmaciaStatus,
    dist: Double?,
    fav: Boolean,
    onFav: () -> Unit,
    context: Context,
    extra: it.liberafvg.emergenze.data.CoppiaOrari? = null,
    onModificaOrari: () -> Unit = {},
) {
    var expanded by rememberSaveable(f.id) { mutableStateOf(false) }
    val oggi = rememberNow().toLocalDate()
    val orariF = orariSettimanaFarmacia(f, oggi, extra)
    InfoCard(onClick = { expanded = !expanded }) {
        if (f.tipo == TipoEsercizio.PARAFARMACIA) {
            Text("Parafarmacia", style = MaterialTheme.typography.labelLarge, color = Color(0xFF00695C), fontWeight = FontWeight.SemiBold)
        }
        Text(f.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(listOfNotNull(f.address, f.comune).joinToString(", "), style = MaterialTheme.typography.bodyMedium)
        DistanceText(dist)
        if (s.conosciuti || s.label.isNotBlank()) {
            val prefix = when {
                s.open -> "● "
                s.label.startsWith("Prossimo turno") -> ""
                s.conosciuti -> "○ "
                else -> ""
            }
            if ((prefix + s.label).isNotBlank()) {
                Text(prefix + s.label, style = MaterialTheme.typography.titleSmall,
                    color = if (s.open) Green else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            }
        }
        TapHint(expanded)
        if (expanded) {
            if (orariF.isNotEmpty()) OrariSettimanaTable(orariF)
            OutlinedButton(onClick = onModificaOrari, modifier = Modifier.fillMaxWidth()) { Text("Modifica orari") }
            f.phone?.let { ph -> ActionButton(if (f.tipo == TipoEsercizio.PARAFARMACIA) "Chiama la parafarmacia" else "Chiama la farmacia", { dial(context, ph) }, icon = Icons.Filled.Call, container = Green) }
            if (f.lat != null && f.lon != null) ActionButton("Indicazioni stradali", { navigate(context, f.lat, f.lon, f.name) }, icon = Icons.Filled.Place, outlined = true)
            FavToggleButton(fav, onFav)
        }
    }
}

// --------------------------------- Scelta dei preferiti (mappa / elenco) ---------------------------------

data class PickItem(val id: String, val title: String, val subtitle: String, val lat: Double?, val lon: Double?, val searchText: String)

@Composable
fun pickItems(vm: MainViewModel, section: Section): Pair<List<PickItem>, Boolean> {
    when (section) {
        Section.PS -> {
            val st by vm.ps.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.loadPs() }
            val items = remember(st.loaded) {
                st.loaded?.data?.list.orEmpty().map { PickItem(it.id.toString(), it.name, it.comune ?: "", it.lat, it.lon, "${it.name} ${it.comune}") }
                    .sortedBy { it.title }
            }
            return items to st.loading
        }
        Section.GUARDIE -> {
            val st by vm.guardie.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.loadGuardie() }
            val items = remember(st.loaded) {
                st.loaded?.data.orEmpty().map {
                    PickItem(it.id, it.titolo, listOfNotNull(it.presso, it.via).joinToString(", "), it.lat, it.lon,
                        (listOfNotNull(it.comune, it.presso, it.via) + it.comuniCompresi).joinToString(" "))
                }.sortedBy { it.title }
            }
            return items to st.loading
        }
        Section.FARMACIE -> {
            val st by vm.farmacie.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.loadFarmacie() }
            val items = remember(st.loaded) {
                st.loaded?.data.orEmpty().map {
                    val titolo = if (it.tipo == TipoEsercizio.PARAFARMACIA) "Parafarmacia · ${it.name}" else it.name
                    val cerca = listOfNotNull(it.name, it.comune, it.address, "parafarmacia".takeIf { _ -> it.tipo == TipoEsercizio.PARAFARMACIA }).joinToString(" ")
                    PickItem(it.id, titolo, listOfNotNull(it.address, it.comune).joinToString(", "), it.lat, it.lon, cerca)
                }
                    .sortedWith(compareBy({ it.subtitle.substringAfterLast(", ") }, { it.title }))
            }
            return items to st.loading
        }
        Section.CARBURANTI -> {
            val st by vm.carburanti.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { vm.loadCarburanti() }
            val items = remember(st.loaded) {
                st.loaded?.data?.impianti.orEmpty().map {
                    PickItem(it.id, it.titolo, it.indirizzoCompleto, it.lat, it.lon,
                        "${it.titolo} ${it.bandiera} ${it.nome} ${it.comune} ${it.indirizzo} ${it.provincia}")
                }.sortedWith(compareBy({ it.subtitle.substringAfterLast(", ") }, { it.title }))
            }
            return items to st.loading
        }
    }
}

private val sectionNames = mapOf(
    Section.PS to Triple("Pronto Soccorso", "i Pronto Soccorso", "Pronto Soccorso"),
    Section.GUARDIE to Triple("Guardia medica", "le sedi di guardia medica", "sede"),
    Section.FARMACIE to Triple("Farmacie", "le farmacie", "farmacia"),
    Section.CARBURANTI to Triple("Distributori", "i distributori", "distributore"),
)

/**
 * Schermata per scegliere i preferiti di una sezione: mappa (tocca un segnaposto per aggiungerlo/toglierlo)
 * oppure elenco con ricerca per comune. Usata sia al primo avvio sia da "Aggiungi o togli dalla mappa".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChooseFavoritesScreen(
    vm: MainViewModel,
    section: Section,
    stepLabel: String?,
    doneText: String,
    onDone: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val (items, loading) = pickItems(vm, section)
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val favIds = favs[section].orEmpty()
    var showList by rememberSaveable(section) { mutableStateOf(false) }
    var query by rememberSaveable(section) { mutableStateOf("") }
    var lastAction by remember(section) { mutableStateOf<String?>(null) }
    val names = sectionNames.getValue(section)

    fun toggle(it: PickItem) {
        val adding = it.id !in favIds
        if (section == Section.FARMACIE) {
            val f = vm.farmacie.value.loaded?.data?.firstOrNull { p -> p.id == it.id }
            if (f != null) vm.togglePreferitoFarmacia(f)
            else vm.favorites.toggle(section, it.id)
        } else {
            vm.favorites.toggle(section, it.id)
        }
        lastAction = (if (adding) "★ Aggiunto ai preferiti: " else "Tolto dai preferiti: ") + it.title
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            stepLabel?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            Text("Scegli ${names.second} che ti interessano", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                if (showList) "Tocca un nome per aggiungerlo o toglierlo dai preferiti. Puoi cercare il tuo comune."
                else "Tocca un segnaposto sulla mappa per aggiungerlo ai preferiti (diventa giallo). Toccalo di nuovo per toglierlo.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    SegmentedButton(!showList, { showList = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Mappa") }
                    SegmentedButton(showList, { showList = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Elenco") }
                }
                Spacer(Modifier.width(12.dp))
                Text("★ Scelti: ${favIds.count { id -> items.any { it.id == id } }}", style = MaterialTheme.typography.labelLarge)
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (loading && items.isEmpty()) {
                Text("Caricamento…", Modifier.align(Alignment.Center), style = MaterialTheme.typography.titleMedium)
            } else if (!showList) {
                val points = remember(items, favIds) {
                    items.filter { it.lat != null && it.lon != null }.map {
                        MapPoint(
                            it.id, it.lat!!, it.lon!!, it.title,
                            when {
                                it.id in favIds -> 0xFFFFC107.toInt()
                                it.title.startsWith("Parafarmacia") -> 0xFF00695C.toInt()
                                else -> 0xFF37474F.toInt()
                            },
                            it.id in favIds,
                        )
                    }
                }
                OsmMap(points, loc?.latitude, loc?.longitude, null,
                    onMarkerClick = { id -> items.firstOrNull { it.id == id }?.let(::toggle) },
                    onMapTap = {}, modifier = Modifier.fillMaxSize(),
                    limitaSegnaposto = section != Section.CARBURANTI)
                if (loading && items.isNotEmpty()) {
                    Text("aggiornamento…", Modifier.align(Alignment.BottomCenter).padding(8.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
                lastAction?.let {
                    Text(it, Modifier.align(Alignment.TopCenter).padding(8.dp)
                        .background(MaterialTheme.colorScheme.inverseSurface, MaterialTheme.shapes.medium).padding(12.dp),
                        color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.titleMedium)
                }
            } else {
                val q = query.trim().lowercase(Locale.ITALIAN)
                val filtered = if (q.isEmpty()) items else items.filter { it.searchText.lowercase(Locale.ITALIAN).contains(q) }
                var elencoMax by rememberSaveable(section, query) { mutableIntStateOf(80) }
                Column {
                    OutlinedTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.titleMedium,
                        leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text("Cerca il comune") },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // prima quelli già scelti
                        val sorted = filtered.sortedByDescending { it.id in favIds }
                        val shown = if (section != Section.CARBURANTI && q.isEmpty() && sorted.size > elencoMax) sorted.take(elencoMax) else sorted
                        items(shown, key = { it.id }) { it ->
                            val on = it.id in favIds
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .background(if (on) Color(0xFFFFF3C4) else MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Checkbox, onClickLabel = if (on) "togli dai preferiti" else "aggiungi ai preferiti") { toggle(it) }
                                    .semantics { stateDescription = if (on) "Nei preferiti" else "Non nei preferiti" }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = on, onCheckedChange = null, modifier = Modifier)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(it.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (it.subtitle.isNotBlank()) Text(it.subtitle, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        if (section != Section.CARBURANTI && q.isEmpty() && filtered.size > elencoMax) {
                            item("mostra-altre") {
                                ActionButton("Mostra altre", { elencoMax += 80 }, outlined = true)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onSkip != null) ActionButton("Salta", onSkip, Modifier.weight(1f), outlined = true)
            ActionButton(doneText, onDone, Modifier.weight(if (onSkip != null) 1.4f else 1f))
        }
    }
}

/** Primo avvio: scelta guidata dei preferiti sulla mappa (Pronto Soccorso, poi facoltativi guardie mediche e farmacie). */
@Composable
fun OnboardingScreen(vm: MainViewModel, onFinish: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize().systemBarsPadding()) {
        val province = vm.settings.provinceFarmacie.collectAsStateWithLifecycle().value
        when (step) {
            0 -> ChooseFavoritesScreen(vm, Section.PS, "Benvenuto! Passo 1 di 3", "Avanti", { step = 1 }, onSkip = { step = 1 })
            1 -> ChooseFavoritesScreen(vm, Section.GUARDIE, "Passo 2 di 3", "Avanti", { step = 2 }, onSkip = { step = 2 })
            else -> if (province == null) {
                ProvinceFarmacieScreen(
                    iniziali = null,
                    onConferma = { vm.setProvinceFarmacie(it) },
                    titolo = "Passo 3 di 3 — quali province ti interessano?",
                )
            } else {
                ChooseFavoritesScreen(vm, Section.FARMACIE, "Passo 3 di 3", "Fatto", onFinish, onSkip = onFinish)
            }
        }
    }
}
