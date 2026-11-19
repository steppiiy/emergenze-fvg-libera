package it.liberafvg.emergenze.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun dial(context: Context, number: String) {
    val clean = number.filter { it.isDigit() || it == '+' }
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Nessuna app telefono disponibile", Toast.LENGTH_SHORT).show()
    }
}

/** Apre l'app di navigazione scelta dall'utente (intent geo:), solo su sua richiesta. */
fun navigate(context: Context, lat: Double, lon: Double, label: String) {
    val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(label)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Nessuna app di mappe/navigazione installata", Toast.LENGTH_SHORT).show()
    }
}

fun formatTime(ms: Long?): String =
    if (ms == null) "-" else SimpleDateFormat("dd/MM HH:mm", Locale.ITALY).format(Date(ms))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionToolbar(
    showMap: Boolean,
    onShowMap: (Boolean) -> Unit,
    onNearest: () -> Unit,
    onRefresh: () -> Unit,
    loading: Boolean,
    locating: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            SegmentedButton(selected = showMap, onClick = { onShowMap(true) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                icon = { Icon(Icons.Filled.Place, null, Modifier.size(16.dp)) }) { Text("Mappa") }
            SegmentedButton(selected = !showMap, onClick = { onShowMap(false) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                icon = { Icon(Icons.Filled.Star, null, Modifier.size(16.dp)) }) { Text("Preferiti") }
        }
        Spacer(Modifier.width(6.dp))
        FilledTonalButton(onClick = onNearest, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)) {
            if (locating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.LocationOn, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Più vicino")
        }
        IconButton(onClick = onRefresh, enabled = !loading) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.Refresh, contentDescription = "Aggiorna")
        }
    }
}

@Composable
fun StatusLine(text: String, error: String?, locationMsg: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (error != null) Text(error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        if (locationMsg != null) Text(locationMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
    }
}

@Composable
fun ActionRow(phone: String?, lat: Double?, lon: Double?, label: String, context: Context, extraPhone: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        if (phone != null) OutlinedButton(onClick = { dial(context, phone) }) { Text("Chiama $phone") }
        if (extraPhone != null && extraPhone != phone) OutlinedButton(onClick = { dial(context, extraPhone) }) { Text("Chiama $extraPhone") }
        if (lat != null && lon != null) OutlinedButton(onClick = { navigate(context, lat, lon, label) }) { Text("Indicazioni") }
    }
}

@Composable
fun Badge(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.small) {
        Text(text, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** Scheda di dettaglio (aperta toccando un segnaposto, o nella lista dei preferiti). */
@Composable
fun DetailCard(
    title: String,
    subtitle: String?,
    distance: Double?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.material3.ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
                    if (distance != null) Text("${it.liberafvg.emergenze.util.formatKm(distance)} in linea d'aria",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(androidx.compose.material.icons.Icons.Filled.Star,
                        contentDescription = if (isFavorite) "Rimuovi dai preferiti" else "Aggiungi ai preferiti",
                        tint = if (isFavorite) androidx.compose.ui.graphics.Color(0xFFF9A825) else androidx.compose.ui.graphics.Color(0xFFBDBDBD))
                }
                if (onClose != null) IconButton(onClick = onClose) {
                    Icon(androidx.compose.material.icons.Icons.Filled.Close, contentDescription = "Chiudi")
                }
            }
            androidx.compose.material3.TextButton(onClick = onToggleFavorite, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(if (isFavorite) "★ Rimuovi dai preferiti" else "☆ Aggiungi ai preferiti")
            }
            content()
        }
    }
}

@Composable
fun FavoritesEmpty(what: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Nessun preferito", style = MaterialTheme.typography.titleMedium)
        Text("Qui compaiono solo $what che aggiungi ai preferiti.\n\nApri la Mappa, tocca un segnaposto e premi " +
            "\"☆ Aggiungi ai preferiti\". I preferiti restano salvati solo su questo telefono.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Nota "Dato corretto da avviso ... " con link alla fonte ufficiale. */
@Composable
fun CorrectionNote(c: it.liberafvg.emergenze.data.FonteCorrezione, context: Context) {
    TextButton(onClick = { openUrl(context, c.url) }, modifier = Modifier.semantics { contentDescription = "Dato corretto da ${c.etichetta}. Apri la fonte." }) {
        Text("ⓘ Dato corretto da ${c.etichetta} (apri fonte)", style = MaterialTheme.typography.bodySmall)
    }
}

fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
