package it.liberafvg.emergenze.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Barra con lo stato della ricerca posizione, errori e scelta manuale del comune. */
@Composable
fun LocationBar(
    locating: Boolean,
    progress: String?,
    message: String?,
    manualComune: String?,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPickComune: () -> Unit,
) {
    if (!locating && message == null && manualComune == null) return
    Surface(color = if (message != null && !locating) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            if (locating) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(progress ?: "Ricerca posizione…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancel) { Text("Annulla") }
                }
            }
            if (message != null) Text(message, style = MaterialTheme.typography.bodySmall)
            if (manualComune != null && !locating) {
                Text("Distanze calcolate dal centro di $manualComune (scelto a mano).", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!locating && message != null) TextButton(onClick = onRetry) { Text("Riprova GPS") }
                TextButton(onClick = onPickComune) { Text(if (manualComune != null) "Cambia comune" else "Scegli il comune") }
            }
        }
    }
}

@Composable
fun ComunePickerDialog(comuni: List<it.liberafvg.emergenze.ui.ComuneCoord>, loading: Boolean, onPick: (ComuneCoord) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val filtered = remember(q, comuni) {
        val s = q.trim().lowercase(Locale.ITALIAN)
        comuni.filter { s.isEmpty() || it.name.lowercase(Locale.ITALIAN).contains(s) }
            .sortedBy { !it.name.lowercase(Locale.ITALIAN).startsWith(s) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } },
        title = { Text("Scegli il tuo comune") },
        text = {
            Column {
                Text("Le distanze verranno calcolate dal centro del comune. Nessun dato viene inviato.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Es. Udine, Gorizia…") },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                if (comuni.isEmpty()) Text(if (loading) "Caricamento elenco comuni…" else "Elenco comuni non disponibile (serve scaricare prima i dati delle farmacie).")
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(filtered.take(80), key = { it.name }) { c ->
                        Text(c.name, Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 10.dp))
                        HorizontalDivider()
                    }
                }
            }
        },
    )
}
