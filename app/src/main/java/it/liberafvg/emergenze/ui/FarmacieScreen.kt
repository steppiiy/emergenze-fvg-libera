package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.util.FarmaciaStatus
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.farmaciaStatus
import it.liberafvg.emergenze.util.formatKm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Farmacia.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

/** Ora corrente, aggiornata ogni minuto. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = LocalDateTime.now() } }
    return now
}

@Composable
fun FarmacieScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.farmacie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadFarmacie() }
    val now = rememberNow()

    var showMap by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableIntStateOf(1) } // 0 tutte, 1 aperte ora, 2 di turno ora
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val all = state.loaded?.data.orEmpty()
    val withStatus = remember(all, now) { all.map { it to farmaciaStatus(it, now) } }
    val items = remember(withStatus, loc, filter, query) {
        val q = query.trim().lowercase(Locale.ITALIAN)
        withStatus.filter { (f, s) ->
            (when (filter) { 1 -> s.open; 2 -> s.turno; else -> true }) &&
                (q.isEmpty() || listOfNotNull(f.name, f.comune, f.address).any { it.lowercase(Locale.ITALIAN).contains(q) })
        }.sortedWith(
            if (loc != null) compareBy { it.first.dist(loc) ?: Double.MAX_VALUE }
            else compareBy({ it.first.comune }, { it.first.name })
        )
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                val sorted = items.sortedBy { it.first.dist(l) ?: Double.MAX_VALUE }
                val n = sorted.firstOrNull { it.first.lat != null } ?: return@requestLocation
                selected = n.first.id
                scope.launch { listState.animateScrollToItem(sorted.indexOf(n).coerceAtLeast(0)) }
            }
        }, onRefresh = { vm.loadFarmacie(force = true) }, loading = state.loading, locating = locating)
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Aperte ora", "Di turno ora", "Tutte").zip(listOf(1, 2, 0)).forEach { (t, v) ->
                FilterChip(selected = filter == v, onClick = { filter = v }, label = { Text(t) })
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Cerca comune o farmacia") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        )
        val l = state.loaded
        StatusLine(
            if (l != null) "${items.size} di ${all.size} farmacie · open data Regione FVG (IODL 2.0) · scaricati ${formatTime(l.fetchedAt)}" +
                (if (l.stale) " · NON aggiornati" else "")
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, locMsg,
        )
        if (showMap) {
            OsmMap(
                points = items.filter { it.first.lat != null && it.first.lon != null }.map { (f, s) ->
                    MapPoint(f.id, f.lat!!, f.lon!!, f.name, s.label + (f.dist(loc)?.let { " · " + formatKm(it) } ?: ""),
                        when { s.turno -> 0xFF1565C0.toInt(); s.open -> 0xFF2E7D32.toInt(); else -> 0xFF757575.toInt() })
                },
                userLat = loc?.latitude, userLon = loc?.longitude, focusId = selected, modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.isEmpty() && l != null) item {
                    Text("Nessuna farmacia per questo filtro. Prova \"Tutte\".", Modifier.padding(12.dp))
                }
                items(items, key = { it.first.id }) { (f, s) ->
                    FarmaciaCard(f, s, f.dist(loc), selected == f.id, now, { selected = if (selected == f.id) null else f.id }, context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

private val DF = DateTimeFormatter.ofPattern("EEE d/M", Locale.ITALIAN)
private val HM = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun FarmaciaCard(f: Farmacia, s: FarmaciaStatus, dist: Double?, expanded: Boolean, now: LocalDateTime, onClick: () -> Unit, context: android.content.Context) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (expanded) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.elevatedCardColors()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(f.address, f.comune).joinToString(", "), style = MaterialTheme.typography.bodySmall)
                }
                if (dist != null) Text(formatKm(dist), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(4.dp))
            Badge(s.label,
                when { s.turno -> Color(0xFF1565C0); s.open -> Color(0xFF2E7D32); else -> Color(0xFFE0E0E0) },
                if (s.open) Color.White else Color.Black)
            if (expanded) {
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
    }
}
