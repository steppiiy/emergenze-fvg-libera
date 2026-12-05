package it.liberafvg.emergenze.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.data.ProvinceFarmacie

@Composable
fun ProvinceFarmacieScreen(
    iniziali: Set<String>?,
    onConferma: (Set<String>) -> Unit,
    titolo: String = "Quali province ti interessano?",
    conferma: String = "Continua",
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var scelte by rememberSaveable { mutableStateOf((iniziali ?: ProvinceFarmacie.SIGLE).toList()) }
    val attive = scelte.toSet()
    // Se compact è vero il genitore è già scrollabile: un secondo verticalScroll
    // dentro una colonna a altezza infinita fa crashare l'app (IllegalStateException).
    Column(
        modifier
            .then(if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            .then(if (compact) Modifier else Modifier.verticalScroll(rememberScrollState()))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(titolo, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "Ti mostrerò solo le farmacie e i distributori delle province che scegli: le quattro del Friuli Venezia Giulia e quella di Venezia. La Slovenia (distributori vicino al confine) è selezionata di default. Potrai cambiare questa scelta dopo, nelle Impostazioni.",
            style = MaterialTheme.typography.bodyMedium,
        )
        ProvinceFarmacie.DISPONIBILI.forEach { voce ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = voce.sigla in attive,
                    onCheckedChange = { checked ->
                        scelte = if (checked) (scelte + voce.sigla).distinct()
                        else scelte.filter { it != voce.sigla }
                    },
                )
                Text("${voce.nome} (${voce.sigla})", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Button(
            onClick = { onConferma(attive) },
            enabled = attive.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (attive.isEmpty()) "Scegli almeno una provincia" else conferma) }
    }
}
