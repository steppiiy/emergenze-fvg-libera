package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.util.FarmaciaStatus
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.farmaciaStatus
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Farmacia.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

/** Ora corrente, aggiornata ogni minuto. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now().withSecond(0).withNano(0)) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = LocalDateTime.now().withSecond(0).withNano(0) } }
    return now
}

private fun statusColor(s: FarmaciaStatus) = when { s.turno -> 0xFF1565C0.toInt(); s.open -> 0xFF2E7D32.toInt(); else -> 0xFF757575.toInt() }

@Composable
fun FarmacieScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.farmacie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadFarmacie() }
    val now = rememberNow()

    var showMap by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable { mutableIntStateOf(1) } // 0 tutte, 1 aperte ora, 2 di turno ora
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var focusSerial by remember { mutableIntStateOf(0) }
    val favIds = favs[Favorites.Section.FARMACIE].orEmpty()

    val all = state.loaded?.data.orEmpty()
    val withStatus = remember(all, now) { all.map { it to farmaciaStatus(it, now) } }
    val visible = remember(withStatus, filter, query) {
        val q = query.trim().lowercase(Locale.ITALIAN)
        withStatus.filter { (f, s) ->
            (when (filter) { 1 -> s.open; 2 -> s.turno; else -> true }) &&
                (q.isEmpty() || listOfNotNull(f.name, f.comune, f.address).any { it.lowercase(Locale.ITALIAN).contains(q) })
        }
    }
    val points = remember(visible, favIds) {
        visible.filter { it.first.lat != null && it.first.lon != null }.map { (f, s) ->
            MapPoint(f.id, f.lat!!, f.lon!!, f.name, statusColor(s), f.id in favIds)
        }
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                val n = visible.filter { it.first.lat != null }.minByOrNull { it.first.dist(l)!! } ?: return@requestLocation
                selected = n.first.id; showMap = true; focusSerial++
            }
        }, onRefresh = { vm.loadFarmacie(force = true) }, loading = state.loading, locating = locating)
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Aperte ora", "Di turno ora", "Tutte").zip(listOf(1, 2, 0)).forEach { (t, v) ->
                FilterChip(selected = filter == v, onClick = { filter = v }, label = { Text(t) })
            }
        }
        if (showMap) OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Cerca comune o farmacia") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        )
        val l = state.loaded
        StatusLine(
            if (l != null) "${visible.size} di ${all.size} farmacie · open data Regione FVG (IODL 2.0) · scaricati ${formatTime(l.fetchedAt)}" +
                (if (l.stale) " · NON aggiornati" else "")
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, null,
        )
        if (showMap) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                OsmMap(points, loc?.latitude, loc?.longitude, selected,
                    onMarkerClick = { selected = it }, onMapTap = { selected = null },
                    modifier = Modifier.fillMaxSize(), focusSerial = focusSerial)
                val sel = withStatus.firstOrNull { it.first.id == selected }
                if (sel != null) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(8.dp).heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                        FarmaciaDetail(sel.first, sel.second, sel.first.dist(loc), sel.first.id in favIds,
                            { vm.favorites.toggle(Favorites.Section.FARMACIE, sel.first.id) }, { selected = null }, context)
                    }
                } else if (l != null && visible.isEmpty()) {
                    Text("Nessuna farmacia per questo filtro. Prova \"Tutte\".", Modifier.align(Alignment.TopCenter).padding(8.dp)
                        .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small).padding(8.dp))
                }
            }
        } else {
            val favList = withStatus.filter { it.first.id in favIds }
                .sortedWith(if (loc != null) compareBy { it.first.dist(loc) ?: Double.MAX_VALUE } else compareBy({ it.first.comune }, { it.first.name }))
            LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (favList.isEmpty()) item { FavoritesEmpty("le farmacie") }
                items(favList, key = { it.first.id }) { (f, s) ->
                    FarmaciaDetail(f, s, f.dist(loc), true, { vm.favorites.toggle(Favorites.Section.FARMACIE, f.id) }, null, context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

private val DF = DateTimeFormatter.ofPattern("EEE d/M", Locale.ITALIAN)
private val HM = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun FarmaciaDetail(f: Farmacia, s: FarmaciaStatus, dist: Double?, fav: Boolean, onFav: () -> Unit, onClose: (() -> Unit)?, context: android.content.Context) {
    DetailCard(f.name, listOfNotNull(f.address, f.comune).joinToString(", "), dist, fav, onFav, onClose) {
        Badge(s.label,
            when { s.turno -> Color(0xFF1565C0); s.open -> Color(0xFF2E7D32); else -> Color(0xFFE0E0E0) },
            if (s.open) Color.White else Color.Black)
        Spacer(Modifier.height(6.dp))
        Text("Orari (oggi e domani):", style = MaterialTheme.typography.labelMedium)
        f.fasce.groupBy { it.from.toLocalDate() }.forEach { (day, fs) ->
            Text("${day.format(DF)}: " + fs.joinToString("  ") { "${it.from.format(HM)}–${it.to.format(HM).replace("00:00", "24:00")}" + if (it.turno) " (turno)" else "" },
                style = MaterialTheme.typography.bodySmall)
        }
        if (f.fasce.isEmpty()) Text("Orari non disponibili nel dataset", style = MaterialTheme.typography.bodySmall)
        f.company?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        ActionRow(f.phone, f.lat, f.lon, f.name, context)
    }
}
