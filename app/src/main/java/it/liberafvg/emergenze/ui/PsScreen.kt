package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.data.ProntoSoccorso
import it.liberafvg.emergenze.util.distanceKm

private fun ProntoSoccorso.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

fun parseRgb(rgb: String): Color = runCatching { Color(android.graphics.Color.parseColor("#" + rgb.trim().removePrefix("#"))) }.getOrDefault(Color.Gray)

private fun psMarkerColor(ps: ProntoSoccorso): Int = when {
    ps.waiting == 0 -> 0xFF2E7D32.toInt()
    ps.waiting < 10 -> 0xFFEF6C00.toInt()
    else -> 0xFFC62828.toInt()
}

@Composable
fun PsScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.ps.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadPs() }

    var showMap by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0 tutti, 1 adulti, 2 pediatrici
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var focusSerial by remember { mutableIntStateOf(0) }
    val favIds = favs[Favorites.Section.PS].orEmpty()

    val all = state.loaded?.data?.list.orEmpty()
    val visible = remember(all, filter) { all.filter { when (filter) { 1 -> !it.pediatric; 2 -> it.pediatric; else -> true } } }
    val points = remember(visible, favIds, selected) {
        visible.filter { it.lat != null && it.lon != null }.map {
            MapPoint(it.id.toString(), it.lat!!, it.lon!!, it.name, psMarkerColor(it), it.id.toString() in favIds)
        }
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                // a parità di distanza preferisce il PS generale a quello pediatrico
                val n = visible.filter { it.lat != null }.minWithOrNull(compareBy<ProntoSoccorso>({ it.dist(l)!! }, { it.pediatric }))
                    ?: return@requestLocation
                selected = n.id; showMap = true; focusSerial++
            }
        }, onRefresh = { vm.loadPs(force = true) }, loading = state.loading, locating = locating)
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Tutti", "Adulti", "Pediatrici").forEachIndexed { i, t ->
                FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(t) })
            }
        }
        val l = state.loaded
        StatusLine(
            if (l != null) "Dati Regione FVG del ${formatTime(l.data.updatedEpochMs)} · scaricati ${formatTime(l.fetchedAt)}" +
                (if (l.stale) " · NON aggiornati" else "") + " · aggiornamento max ogni 5 min"
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, null,
        )
        if (showMap) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                OsmMap(points, loc?.latitude, loc?.longitude, selected?.toString(),
                    onMarkerClick = { id -> selected = id.toLongOrNull() },
                    onMapTap = { selected = null },
                    modifier = Modifier.fillMaxSize(), focusSerial = focusSerial)
                val sel = all.firstOrNull { it.id == selected }
                if (sel != null) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(8.dp).heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                        PsDetail(sel, sel.dist(loc), sel.id.toString() in favIds,
                            { vm.favorites.toggle(Favorites.Section.PS, sel.id.toString()) }, { selected = null }, context)
                    }
                } else if (l != null) {
                    Text("Tocca un segnaposto per i dettagli", Modifier.align(Alignment.TopCenter).padding(6.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        } else {
            val favList = all.filter { it.id.toString() in favIds }
                .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.name })
            LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (favList.isEmpty()) item { FavoritesEmpty("i Pronto Soccorso") }
                items(favList, key = { it.id }) { ps ->
                    PsDetail(ps, ps.dist(loc), true, { vm.favorites.toggle(Favorites.Section.PS, ps.id.toString()) }, null, context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

@Composable
fun PsDetail(ps: ProntoSoccorso, dist: Double?, fav: Boolean, onFav: () -> Unit, onClose: (() -> Unit)?, context: android.content.Context) {
    DetailCard(ps.name, listOfNotNull(ps.comune, ps.azienda).joinToString(" · "), dist, fav, onFav, onClose) {
        Text("Totale pazienti: ${ps.totalPatients}  ·  in attesa: ${ps.waiting}  ·  in trattamento: ${ps.inVisit}",
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("Codice", Modifier.weight(1.3f), style = MaterialTheme.typography.labelSmall)
            Text("In attesa", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall)
            Text("In trattamento", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall)
            Text("Tempo medio attesa", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall)
        }
        for (c in ps.codes) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.3f), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).background(parseRgb(c.rgb), CircleShape).border(1.dp, Color.Gray, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(c.name, style = MaterialTheme.typography.bodySmall)
                }
                Text("${c.waiting}", Modifier.weight(0.9f), style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (c.waiting > 0) FontWeight.Bold else FontWeight.Normal)
                Text("${c.inVisit}", Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall)
                Text(c.avgWait, Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall)
            }
        }
        ps.info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 4.dp)) }
        Text(listOfNotNull(ps.address, ps.comune).joinToString(", "), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        ActionRow(ps.phone, ps.lat, ps.lon, ps.name, context)
    }
}

@Composable
fun DisclaimerSmall() {
    Text(
        "Dati a valenza puramente indicativa, possono non essere aggiornati. Il codice colore viene assegnato al triage, " +
            "non dalla distanza o dall'attesa. In caso di emergenza chiama il 112.",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(8.dp),
    )
}
