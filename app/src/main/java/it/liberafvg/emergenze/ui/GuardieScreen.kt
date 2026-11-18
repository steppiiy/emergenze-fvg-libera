package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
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
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.formatKm
import it.liberafvg.emergenze.util.guardiaAttiva
import kotlinx.coroutines.launch
import java.util.Locale

private fun GuardiaMedica.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

@Composable
fun GuardieScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.guardie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadGuardie() }
    val now = rememberNow()

    var showMap by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val all = state.loaded?.data.orEmpty()
    val items = remember(all, loc, query) {
        val q = query.trim().lowercase(Locale.ITALIAN)
        all.filter { g ->
            q.isEmpty() || (listOfNotNull(g.comune, g.presso, g.via, g.distretto) + g.comuniCompresi)
                .any { it.lowercase(Locale.ITALIAN).contains(q) }
        }.sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy({ it.comune }, { it.presso }))
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                val sorted = items.sortedBy { it.dist(l) ?: Double.MAX_VALUE }
                val n = sorted.firstOrNull { it.lat != null } ?: return@requestLocation
                selected = n.id
                scope.launch { listState.animateScrollToItem(sorted.indexOf(n).coerceAtLeast(0) + 1) }
            }
        }, onRefresh = { vm.loadGuardie(force = true) }, loading = state.loading, locating = locating)
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text("Cerca il tuo comune") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        )
        val l = state.loaded
        StatusLine(
            if (l != null) "${items.size} sedi · open data Regione FVG (IODL 2.0) · scaricati ${formatTime(l.fetchedAt)}" + (if (l.stale) " · NON aggiornati" else "")
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, locMsg,
        )
        if (showMap) {
            OsmMap(
                points = items.filter { it.lat != null && it.lon != null }.map { g ->
                    MapPoint(g.id, g.lat!!, g.lon!!, "Guardia medica ${g.comune ?: ""}", (g.presso ?: "") + " · tel. 116117",
                        if (guardiaAttiva(g, now) == true) 0xFF6A1B9A.toInt() else 0xFF9E9E9E.toInt())
                },
                userLat = loc?.latitude, userLon = loc?.longitude, focusId = selected, modifier = Modifier.fillMaxWidth().weight(1f),
            )
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Continuità assistenziale (ex guardia medica)", fontWeight = FontWeight.Bold)
                                Text("Numero unico gratuito 116117: notti, weekend e festivi, per problemi non urgenti.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            FilledTonalButton(onClick = { dial(context, "116117") }) {
                                Icon(Icons.Filled.Call, null); Spacer(Modifier.width(4.dp)); Text("116117")
                            }
                        }
                    }
                }
                items(items, key = { it.id }) { g ->
                    GuardiaCard(g, g.dist(loc), selected == g.id, guardiaAttiva(g, now), { selected = if (selected == g.id) null else g.id }, context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

@Composable
private fun GuardiaCard(g: GuardiaMedica, dist: Double?, expanded: Boolean, attiva: Boolean?, onClick: () -> Unit, context: android.content.Context) {
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (expanded) CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.elevatedCardColors()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(g.comune ?: "-", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(g.presso, g.via).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                if (dist != null) Text(formatKm(dist), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(4.dp))
            when (attiva) {
                true -> Badge("Attiva ora (indicativo)", Color(0xFF6A1B9A), Color.White)
                false -> Badge("Non attiva ora (indicativo)", Color(0xFFE0E0E0), Color.Black)
                null -> {}
            }
            Spacer(Modifier.height(4.dp))
            g.feriale?.let { Text("Feriali: $it", style = MaterialTheme.typography.bodySmall) }
            g.prefestivo?.let { Text("Prefestivi: $it", style = MaterialTheme.typography.bodySmall) }
            g.festivo?.let { Text("Festivi: $it", style = MaterialTheme.typography.bodySmall) }
            if (expanded) {
                Text(listOfNotNull(g.distretto, g.azienda).joinToString(" · "), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                if (g.comuniCompresi.isNotEmpty())
                    Text("Comuni serviti: " + g.comuniCompresi.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                ActionRow(g.phone ?: "116117", g.lat, g.lon, "Guardia medica ${g.comune ?: ""}", context)
            }
        }
    }
}
