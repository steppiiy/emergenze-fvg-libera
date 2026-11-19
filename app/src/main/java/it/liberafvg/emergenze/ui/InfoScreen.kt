package it.liberafvg.emergenze.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.BuildConfig

@Composable
fun InfoScreen(vm: MainViewModel) {
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(12.dp)) {
                Text("In caso di emergenza chiama il 112", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Numero unico di emergenza europeo, gratuito, attivo 24 ore su 24.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Button(onClick = { dial(context, "112") }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Chiama 112") }
                    OutlinedButton(onClick = { dial(context, "116117") }) { Text("Guardia medica 116117") }
                }
            }
        }
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preferiti", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("I preferiti sono salvati solo su questo telefono. Puoi rifare la scelta guidata del primo avvio.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { vm.settings.setOnboardingDone(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Rifai la scelta iniziale dei preferiti")
                }
            }
        }
        Text("Avvertenze", fontWeight = FontWeight.Bold)
        Text("I dati mostrati hanno valenza puramente indicativa e possono non essere aggiornati o completi. " +
            "Non sostituiscono le indicazioni del personale sanitario. Il codice colore viene assegnato al triage " +
            "in base alla gravità; i tempi di attesa possono cambiare rapidamente.")
        Text("App non ufficiale", fontWeight = FontWeight.Bold)
        Text("Questa è un'app open source indipendente, non affiliata né approvata da Regione Friuli Venezia Giulia, " +
            "Insiel S.p.A. o dalle Aziende sanitarie.")
        Text("Privacy", fontWeight = FontWeight.Bold)
        Text("• Nessun tracker, nessuna pubblicità, nessuna statistica d'uso, nessun crash reporting, nessun account.\n" +
            "• Nessuna libreria Google (niente Play Services, niente Google Maps).\n" +
            "• La posizione è chiesta solo se premi \"Trova il più vicino\", viene letta dal GPS/rete del telefono e usata " +
            "solo sul telefono per calcolare le distanze: non viene salvata né inviata a nessuno.\n" +
            "• L'app scarica sempre le liste complete: nelle richieste non c'è alcun dato personale.\n" +
            "• Le mappe sono di OpenStreetMap: per disegnarle il telefono scarica le \"tile\" da tile.openstreetmap.org " +
            "(il server vede il tuo indirizzo IP e la zona di mappa visualizzata, come qualsiasi sito web).\n" +
            "• I preferiti sono salvati solo su questo telefono.\n" +
            "• Le distanze sono calcolate sul telefono, in linea d'aria: nessun servizio di percorsi esterno.\n" +
            "• Backup automatico disattivato.")
        Text("Fonti dei dati", fontWeight = FontWeight.Bold)
        Text("• Pronto soccorso: servizio pubblico \"Tempi di attesa nei Pronto Soccorso\" della Regione FVG " +
            "(servizionline.sanita.fvg.it). Richiesto al massimo ogni 5 minuti.")
        TextButton(onClick = { open("https://servizionline.sanita.fvg.it/psonline/") }) { Text("servizionline.sanita.fvg.it/psonline") }
        Text("• Farmacie e Guardie mediche: open data Regione Autonoma Friuli Venezia Giulia " +
            "(dati.friuliveneziagiulia.it), licenza IODL 2.0 – Italian Open Data License v2.0.")
        TextButton(onClick = { open("https://www.dati.friuliveneziagiulia.it/") }) { Text("dati.friuliveneziagiulia.it") }
        Text("• Correzioni locali: quando un avviso ufficiale delle Aziende sanitarie indica un trasferimento non ancora " +
            "presente negli open data, l'app applica una correzione inclusa nell'app (con la fonte indicata nella scheda). " +
            "Attualmente: guardie mediche e nuovi ambulatori diurni di San Vito al Tagliamento e Spilimbergo (avviso ASFO del 29/04/2026).")
        TextButton(onClick = { open("https://asfo.sanita.fvg.it/it/avvisi/2026_04_29-00.html") }) { Text("Avviso ASFO del 29/04/2026") }
        Text("• Mappe: © OpenStreetMap contributors, dati ODbL.")
        TextButton(onClick = { open("https://www.openstreetmap.org/copyright") }) { Text("openstreetmap.org/copyright") }
        Text("Licenza", fontWeight = FontWeight.Bold)
        Text("Software libero, GNU GPL v3 o successiva. Versione ${BuildConfig.VERSION_NAME}.")
    }
}
