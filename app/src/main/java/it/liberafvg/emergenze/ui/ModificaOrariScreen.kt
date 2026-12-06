package it.liberafvg.emergenze.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.OrariManuali
import it.liberafvg.emergenze.data.TipoEsercizio
import it.liberafvg.emergenze.util.OpeningHours
import java.time.LocalTime

private val NOMI_GIORNO = listOf("Lunedì", "Martedì", "Mercoledì", "Giovedì", "Venerdì", "Sabato", "Domenica")

private data class GiornoEdit(
    var chiusa: Boolean,
    var da1: LocalTime?,
    var a1: LocalTime?,
    var da2: LocalTime?,
    var a2: LocalTime?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModificaOrariScreen(
    farmacia: Farmacia,
    iniziale: Map<Int, String>?,
    onSalva: (Map<Int, String>) -> Unit,
    onCancella: () -> Unit,
    onAnnulla: () -> Unit,
) {
    BackHandler(onBack = onAnnulla)
    val giorni = remember(farmacia.id) { MutableList(7) { i -> giornoDaTesto(iniziale?.get(i + 1)) } }
    var tick by remember { mutableStateOf(0) }
    var errore by remember { mutableStateOf<String?>(null) }
    var picker by remember { mutableStateOf<Pair<Int, Int>?>(null) } // giorno 0-6, campo 0-3
    val giaSalvati = iniziale != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Modifica orari", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onAnnulla) { Icon(Icons.Filled.Close, "Annulla") }
                },
                actions = {
                    TextButton(onClick = {
                        val out = HashMap<Int, String>()
                        for (i in 0 until 7) {
                            val g = giorni[i]
                            if (g.chiusa) {
                                out[i + 1] = ""
                                continue
                            }
                            val fasce = listOfNotNull(
                                (g.da1 to g.a1).takeIf { it.first != null && it.second != null }
                                    ?.let { it.first!!.fmt() to it.second!!.fmt() },
                                (g.da2 to g.a2).takeIf { it.first != null && it.second != null }
                                    ?.let { it.first!!.fmt() to it.second!!.fmt() },
                            )
                            val s = OrariManuali.formatGiorno(false, fasce)
                            if (s.isEmpty()) {
                                errore = "Controlla gli orari di ${NOMI_GIORNO[i].lowercase()}."
                                return@TextButton
                            }
                            out[i + 1] = s
                        }
                        onSalva(out)
                    }) { Text("Salva") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val tipo = if (farmacia.tipo == TipoEsercizio.PARAFARMACIA) "Parafarmacia" else "Farmacia"
            Text("$tipo · ${farmacia.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Gli orari restano sul telefono e hanno la precedenza, tranne il turno o l'orario ufficiale del giorno.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                val lun = giorni[0].copy()
                for (i in 0..4) giorni[i] = lun.copy()
                tick++
            }) { Text("Copia su lun–ven") }
            errore?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            // tick forza il ricalcolo dopo le copie
            @Suppress("UNUSED_EXPRESSION")
            tick
            for (i in 0 until 7) {
                val g = giorni[i]
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(NOMI_GIORNO[i], modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text("Chiusa", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
                        Switch(checked = g.chiusa, onCheckedChange = {
                            giorni[i] = if (it) g.copy(chiusa = true) else g.copy(
                                chiusa = false,
                                da1 = g.da1 ?: LocalTime.of(8, 30),
                                a1 = g.a1 ?: LocalTime.of(12, 30),
                            )
                            tick++
                        })
                    }
                    if (!g.chiusa) {
                        FasciaRow("1", g.da1, g.a1, onDa = { picker = i to 0 }, onA = { picker = i to 1 })
                        FasciaRow(
                            "2",
                            g.da2,
                            g.a2,
                            onDa = { picker = i to 2 },
                            onA = { picker = i to 3 },
                            onTogli = if (g.da2 != null || g.a2 != null) {
                                {
                                    giorni[i] = g.copy(da2 = null, a2 = null)
                                    tick++
                                }
                            } else null,
                        )
                    }
                }
            }
            if (giaSalvati) {
                OutlinedButton(onClick = onCancella, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
                    Text("Cancella orari")
                }
            }
        }
    }

    val p = picker
    if (p != null) {
        val (di, campo) = p
        val attuale = when (campo) {
            0 -> giorni[di].da1
            1 -> giorni[di].a1
            2 -> giorni[di].da2
            else -> giorni[di].a2
        } ?: defaultPerCampo(campo)
        OrarioPickerDialog(
            iniziale = attuale,
            onConferma = { ora ->
                val g = giorni[di]
                giorni[di] = when (campo) {
                    0 -> g.copy(da1 = ora, chiusa = false)
                    1 -> g.copy(a1 = ora, chiusa = false)
                    2 -> g.copy(da2 = ora, chiusa = false)
                    else -> g.copy(a2 = ora, chiusa = false)
                }
                tick++
                picker = null
            },
            onAnnulla = { picker = null },
        )
    }
}

@Composable
private fun FasciaRow(
    n: String,
    da: LocalTime?,
    a: LocalTime?,
    onDa: () -> Unit,
    onA: () -> Unit,
    onTogli: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Fascia $n", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onDa) { Text(da?.fmt() ?: "Dalle") }
        Text("–")
        OutlinedButton(onClick = onA) { Text(a?.fmt() ?: "Alle") }
        if (onTogli != null) {
            TextButton(onClick = onTogli) { Text("Togli") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrarioPickerDialog(
    iniziale: LocalTime,
    onConferma: (LocalTime) -> Unit,
    onAnnulla: () -> Unit,
) {
    val state = rememberTimePickerState(iniziale.hour, iniziale.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onAnnulla,
        confirmButton = {
            TextButton(onClick = { onConferma(LocalTime.of(state.hour, state.minute)) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
        text = { TimePicker(state = state) },
    )
}

private fun LocalTime.fmt(): String = "%02d:%02d".format(hour, minute)

private fun defaultPerCampo(campo: Int): LocalTime = when (campo) {
    0 -> LocalTime.of(8, 30)
    1 -> LocalTime.of(12, 30)
    2 -> LocalTime.of(15, 0)
    else -> LocalTime.of(19, 0)
}

private fun giornoDaTesto(raw: String?): GiornoEdit {
    if (raw == null) return GiornoEdit(chiusa = true, null, null, null, null)
    if (raw.isBlank() || raw.equals("off", true)) return GiornoEdit(chiusa = true, null, null, null, null)
    val fasce = OpeningHours.parseElenco(raw.replace('–', '-')).orEmpty()
    if (fasce.isEmpty()) return GiornoEdit(chiusa = true, null, null, null, null)
    return GiornoEdit(
        chiusa = false,
        da1 = fasce.getOrNull(0)?.from,
        a1 = fasce.getOrNull(0)?.to,
        da2 = fasce.getOrNull(1)?.from,
        a2 = fasce.getOrNull(1)?.to,
    )
}

