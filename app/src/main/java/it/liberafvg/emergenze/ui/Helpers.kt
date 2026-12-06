package it.liberafvg.emergenze.ui

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.ProntoSoccorso
import it.liberafvg.emergenze.data.TipoSede
import it.liberafvg.emergenze.util.distanceKm
import kotlinx.coroutines.delay
import java.time.LocalDateTime

fun ProntoSoccorso.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null
fun Farmacia.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null
fun GuardiaMedica.dist(loc: Location?): Double? =
    if (loc != null && lat != null && lon != null) distanceKm(loc.latitude, loc.longitude, lat, lon) else null

/** Titolo leggibile: distingue la guardia medica dall'ambulatorio diurno. */
val GuardiaMedica.titolo: String
    get() = if (tipo == TipoSede.AMBULATORIO) "Ambulatorio diurno ${comune ?: ""}".trim() else "Guardia medica ${comune ?: ""}".trim()

fun parseRgb(rgb: String): Color = runCatching { Color(android.graphics.Color.parseColor("#" + rgb.trim().removePrefix("#"))) }.getOrDefault(Color.Gray)

/** Ora corrente, aggiornata ogni minuto. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now().withSecond(0).withNano(0)) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = LocalDateTime.now().withSecond(0).withNano(0) } }
    return now
}

fun accennoStale(stale: Boolean?): String? = if (stale == true) "Dati non aggiornati." else null

@Composable
fun OrariSettimanaTable(righe: List<it.liberafvg.emergenze.util.RigaOrario>) {
    if (righe.isEmpty()) return
    val mancanti = righe.any { !it.noto && it.testo == "—" }
    Column(Modifier.fillMaxWidth(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
        Text("Orari", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        for (r in righe) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    if (r.oggi) "${r.etichetta} · oggi" else r.etichetta,
                    modifier = Modifier.width(128.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (r.oggi) FontWeight.Bold else FontWeight.Normal,
                    color = if (r.oggi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    r.testo,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (r.oggi) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (r.fonte != it.liberafvg.emergenze.util.FonteOrario.PUBBLICATO)
                        MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (mancanti) {
            Text(
                "Dove c'è «—» l'orario non è ancora noto. Con «Modifica orari» puoi scriverli tu; restano sul telefono. In grigio gli orari abituali o quelli che hai inserito.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Tabella completa per codice colore (usata in entrambe le viste). */
@Composable
fun PsColorTable(ps: ProntoSoccorso, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
                 headerStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelSmall) {
    val minuti = ps.pubblicaMinuti
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text("Codice", Modifier.weight(1.3f), style = headerStyle)
            Text("In attesa", Modifier.weight(0.9f), style = headerStyle)
            Text("In trattamento", Modifier.weight(1.2f), style = headerStyle)
            if (minuti) Text("Tempo medio attesa", Modifier.weight(1.2f), style = headerStyle)
        }
        for (c in ps.codes) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.3f), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).background(parseRgb(c.rgb), CircleShape).border(1.dp, Color.Gray, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(c.name, style = style)
                }
                Text("${c.waiting}", Modifier.weight(0.9f), style = style,
                    fontWeight = if (c.waiting > 0) FontWeight.Bold else FontWeight.Normal)
                Text("${c.inVisit}", Modifier.weight(1.2f), style = style)
                if (minuti) Text(c.avgWait, Modifier.weight(1.2f), style = style)
            }
        }
    }
}
