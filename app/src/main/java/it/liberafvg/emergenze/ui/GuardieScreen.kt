package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import it.liberafvg.emergenze.data.Favorites
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.guardiaAttiva
import java.util.Locale

private fun GuardiaMedica.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

@Composable
fun GuardieScreen(vm: MainViewModel, requestLocation: ((Location) -> Unit) -> Unit) {
    val state by vm.guardie.collectAsStateWithLifecycle()
    val loc by vm.location.collectAsStateWithLifecycle()
    val locating by vm.locating.collectAsStateWithLifecycle()
    val favs by vm.favorites.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadGuardie() }
    val now = rememberNow()

    var showMap by rememberSaveable { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var focusSerial by remember { mutableIntStateOf(0) }
    val favIds = favs[Favorites.Section.GUARDIE].orEmpty()

    val all = state.loaded?.data.orEmpty()
    val visible = remember(all, query) {
        val q = query.trim().lowercase(Locale.ITALIAN)
        all.filter { g ->
            q.isEmpty() || (listOfNotNull(g.comune, g.presso, g.via, g.distretto) + g.comuniCompresi)
                .any { it.lowercase(Locale.ITALIAN).contains(q) }
        }
    }
    val points = remember(visible, favIds, now) {
        visible.filter { it.lat != null && it.lon != null }.map { g ->
            MapPoint(g.id, g.lat!!, g.lon!!, "Guardia medica ${g.comune ?: ""}",
                if (guardiaAttiva(g, now) == true) 0xFF6A1B9A.toInt() else 0xFF9E9E9E.toInt(), g.id in favIds)
        }
    }

    Column(Modifier.fillMaxSize()) {
        SectionToolbar(showMap, { showMap = it }, onNearest = {
            requestLocation { l ->
                val n = visible.filter { it.lat != null }.minByOrNull { it.dist(l)!! } ?: return@requestLocation
                selected = n.id; showMap = true; focusSerial++
            }
        }, onRefresh = { vm.loadGuardie(force = true) }, loading = state.loading, locating = locating)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Cerca il tuo comune") },
                modifier = Modifier.weight(1f).padding(vertical = 2.dp),
            )
            Spacer(Modifier.width(6.dp))
            FilledTonalButton(onClick = { dial(context, "116117") }) {
                Icon(Icons.Filled.Call, null); Spacer(Modifier.width(4.dp)); Text("116117")
            }
        }
        val l = state.loaded
        StatusLine(
            if (l != null) "${visible.size} sedi · continuità assistenziale, numero unico gratuito 116117 · open data Regione FVG (IODL 2.0) · scaricati ${formatTime(l.fetchedAt)}" + (if (l.stale) " · NON aggiornati" else "")
            else if (state.loading) "Caricamento…" else "",
            state.error ?: l?.error, null,
        )
        if (showMap) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                OsmMap(points, loc?.latitude, loc?.longitude, selected,
                    onMarkerClick = { selected = it }, onMapTap = { selected = null },
                    modifier = Modifier.fillMaxSize(), focusSerial = focusSerial)
                val sel = all.firstOrNull { it.id == selected }
                if (sel != null) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(8.dp).heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                        GuardiaDetail(sel, sel.dist(loc), sel.id in favIds, guardiaAttiva(sel, now),
                            { vm.favorites.toggle(Favorites.Section.GUARDIE, sel.id) }, { selected = null }, context)
                    }
                }
            }
        } else {
            val favList = all.filter { it.id in favIds }
                .sortedWith(if (loc != null) compareBy { it.dist(loc) ?: Double.MAX_VALUE } else compareBy { it.comune })
            LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (favList.isEmpty()) item { FavoritesEmpty("le sedi di guardia medica") }
                items(favList, key = { it.id }) { g ->
                    GuardiaDetail(g, g.dist(loc), true, guardiaAttiva(g, now), { vm.favorites.toggle(Favorites.Section.GUARDIE, g.id) }, null, context)
                }
                item { DisclaimerSmall() }
            }
        }
    }
}

@Composable
private fun GuardiaDetail(g: GuardiaMedica, dist: Double?, fav: Boolean, attiva: Boolean?, onFav: () -> Unit, onClose: (() -> Unit)?, context: android.content.Context) {
    DetailCard("Guardia medica ${g.comune ?: ""}", listOfNotNull(g.presso, g.via).joinToString(" · "), dist, fav, onFav, onClose) {
        when (attiva) {
            true -> Badge("Attiva ora (indicativo)", Color(0xFF6A1B9A), Color.White)
            false -> Badge("Non attiva ora (indicativo)", Color(0xFFE0E0E0), Color.Black)
            null -> {}
        }
        Spacer(Modifier.height(4.dp))
        g.feriale?.let { Text("Feriali: $it", style = MaterialTheme.typography.bodySmall) }
        g.prefestivo?.let { Text("Prefestivi: $it", style = MaterialTheme.typography.bodySmall) }
        g.festivo?.let { Text("Festivi: $it", style = MaterialTheme.typography.bodySmall) }
        Text(listOfNotNull(g.distretto, g.azienda).joinToString(" · "), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        if (g.comuniCompresi.isNotEmpty())
            Text("Comuni serviti: " + g.comuniCompresi.joinToString(", "), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Normal)
        ActionRow(g.phone ?: "116117", g.lat, g.lon, "Guardia medica ${g.comune ?: ""}", context)
    }
}
