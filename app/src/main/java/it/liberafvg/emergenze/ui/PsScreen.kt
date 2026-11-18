package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import it.liberafvg.emergenze.data.ProntoSoccorso
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.formatKm
import kotlinx.coroutines.launch

private fun ProntoSoccorso.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

fun parseRgb(rgb: String): Color = runCatching { Color(android.graphics.Color.parseColor("#" + rgb.trim().removePrefix("#"))) }.getOrDefault(Color.Gray)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PsScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.ps.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadPs() }

    var showMap by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) } // 0 distanza, 1 meno attesa, 2 nome
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0 tutti, 1 adulti, 2 pediatrici
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val all = state.loaded?.data?.list.orEmpty()
    val items = remember(all, loc, sort, filter) {
        all.filter { when (filter) { 1 -> !it.pediatric; 2 -> it.pediatric; else -> true } }
            .sortedWith(
                when {
                    sort == 0 && loc != null -> compareBy<ProntoSoccorso>({ it.dist(loc) ?: Double.MAX_VALUE }, { it.pediatric })
                    sort == 1 -> compareBy<ProntoSoccorso> { it.waiting }.thenBy { it.name }
                    else -> compareBy { it.comune + it.name }
                }
            )
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                // a parità di distanza preferisce il PS generale a quello pediatrico
                val n = items.filter { it.lat != null }.minWithOrNull(compareBy<ProntoSoccorso>({ it.dist(l)!! }, { it.pediatric })) ?: return@requestLocation
                sort = 0
                selected = n.id
                scope.launch {
                    val idx = items.sortedWith(compareBy<ProntoSoccorso>({ it.dist(l) ?: Double.MAX_VALUE }, { it.pediatric })).indexOfFirst { it.id == n.id }
                    if (idx >= 0) listState.animateScrollToItem(idx)
                }
            }
        }, onRefresh = { vm.loadPs(force = true) }, loading = state.loading, locating = locating)
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Distanza", "Meno attesa", "Nome").forEachIndexed { i, t ->
                FilterChip(selected = sort == i, onClick = { sort = i }, label = { Text(t) })
            }
            Spacer(Modifier.width(4.dp))
            FilterChip(selected = filter != 0, onClick = { filter = (filter + 1) % 3 },
                label = { Text(when (filter) { 1 -> "Adulti"; 2 -> "Pediatrici"; else -> "Tutti" }) })
        }
        val l = state.loaded
        StatusLine(
            if (l != null) "Dati Regione FVG del ${formatTime(l.data.updatedEpochMs)} · scaricati ${formatTime(l.fetchedAt)}" +
                (if (l.stale) " · NON aggiornati" else "") + " · aggiornamento max ogni 5 min"
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, locMsg,
        )
        if (sort == 0 && loc == null && !showMap) {
            Text("Premi \"Più vicino\" per ordinare per distanza (la posizione resta sul telefono).",
                Modifier.padding(horizontal = 12.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
        }
        if (showMap) {
            OsmMap(
                points = items.filter { it.lat != null && it.lon != null }.map {
                    MapPoint(it.id.toString(), it.lat!!, it.lon!!, it.name,
                        "In attesa: ${it.waiting} · in visita: ${it.inVisit}" + (it.dist(loc)?.let { d -> " · " + formatKm(d) } ?: ""),
                        when { it.waiting < 5 -> 0xFF2E7D32.toInt(); it.waiting < 15 -> 0xFFEF6C00.toInt(); else -> 0xFFC62828.toInt() })
                },
                userLat = loc?.latitude, userLon = loc?.longitude, focusId = selected?.toString(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(items, key = { _, it -> it.id }) { _, ps ->
                    PsCard(ps, ps.dist(loc), selected == ps.id, onClick = { selected = if (selected == ps.id) null else ps.id }, context = context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

@Composable
private fun PsCard(ps: ProntoSoccorso, dist: Double?, expanded: Boolean, onClick: () -> Unit, context: android.content.Context) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (expanded) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.elevatedCardColors()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ps.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(ps.comune, ps.azienda).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                if (dist != null) Text(formatKm(dist), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text("Pazienti presenti: ${ps.totalPatients} · in attesa: ${ps.waiting} · in visita: ${ps.inVisit}",
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Codice", Modifier.weight(1.4f), style = MaterialTheme.typography.labelSmall)
                Text("Attesa", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("Visita", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("Media att.", Modifier.weight(1.1f), style = MaterialTheme.typography.labelSmall)
            }
            for (c in ps.codes) {
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1.4f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(parseRgb(c.rgb), CircleShape).border(1.dp, Color.Gray, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(c.name, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("${c.waiting}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (c.waiting > 0) FontWeight.Bold else FontWeight.Normal)
                    Text("${c.inVisit}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(if (c.total == 0) "-" else c.avgWait, Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall)
                }
            }
            ps.info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(top = 4.dp)) }
            if (expanded) {
                Text(listOfNotNull(ps.address, ps.comune).joinToString(", "), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                Text(ps.struttura, style = MaterialTheme.typography.bodySmall)
                ActionRow(ps.phone, ps.lat, ps.lon, ps.name, context)
            }
        }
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
