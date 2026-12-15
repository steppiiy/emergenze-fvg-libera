package it.liberafvg.emergenze.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.data.ProvinceCarburanti

/** Scelta a schermo intero delle province dei distributori, raggruppate per regione. */
@Composable
fun ProvinceCarburantiScreen(
    iniziali: Set<String>?,
    onConferma: (Set<String>) -> Unit,
    conferma: String = "Salva",
    modifier: Modifier = Modifier,
) {
    var scelte by rememberSaveable { mutableStateOf((iniziali ?: ProvinceCarburanti.SIGLE).toList()) }
    var aperte by rememberSaveable { mutableStateOf(listOf<String>()) }
    val attive = scelte.toSet()
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Province dei distributori", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "Tocca una regione per vedere le sue province. Vengono mostrati solo i distributori delle province scelte.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(ProvinceCarburanti.REGIONI, key = { it.nome }) { regione ->
                val sigle = regione.province.map { it.sigla }
                val n = sigle.count { it in attive }
                val aperta = regione.nome in aperte
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            aperte = if (aperta) aperte - regione.nome else aperte + regione.nome
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (aperta) "▾" else "▸", modifier = Modifier.padding(end = 8.dp))
                        Text(regione.nome, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("$n/${sigle.size}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (aperta) {
                        val tutte = n == sigle.size
                        TextButton(onClick = {
                            scelte = ProvinceCarburanti.commutaRegione(attive, regione).toList()
                        }) { Text(if (tutte) "Deseleziona tutta la regione" else "Seleziona tutta la regione") }
                        regione.province.forEach { prov ->
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = prov.sigla in attive,
                                    onCheckedChange = { checked ->
                                        scelte = if (checked) (scelte + prov.sigla).distinct()
                                        else scelte.filter { it != prov.sigla }
                                    },
                                )
                                Text("${prov.nome} (${prov.sigla})")
                            }
                        }
                    }
                }
            }
            item("slovenia") {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = ProvinceCarburanti.SLOVENIA in attive,
                        onCheckedChange = { checked ->
                            scelte = if (checked) (scelte + ProvinceCarburanti.SLOVENIA).distinct()
                            else scelte.filter { it != ProvinceCarburanti.SLOVENIA }
                        },
                    )
                    Text("Slovenia", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Button(
            onClick = { onConferma(attive) },
            enabled = attive.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) { Text(if (attive.isEmpty()) "Scegli almeno una provincia" else conferma) }
    }
}
