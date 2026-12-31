package it.liberafvg.emergenze.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.BuildConfig

@Composable
fun InformazioniContenuto() {
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Text("Preferiti e impostazioni", fontWeight = FontWeight.Bold)
        Text("I preferiti sono salvati solo su questo telefono. Il comune di residenza, il carburante del veicolo, il QR e i preferiti della Sanità si cambiano qui nelle Impostazioni.")
        Text("Avvertenze", fontWeight = FontWeight.Bold)
        Text("I dati mostrati hanno valenza puramente indicativa e possono non essere aggiornati o completi. " +
            "Non sostituiscono le indicazioni del personale sanitario. Il codice colore viene assegnato al triage " +
            "in base alla gravità; i tempi di attesa possono cambiare rapidamente.")
        Text("App non ufficiale", fontWeight = FontWeight.Bold)
        Text("Utilità FVG è un'app open source indipendente, non affiliata né approvata da Regione Friuli Venezia Giulia, " +
            "Insiel S.p.A. o dalle Aziende sanitarie.")
        Text("Privacy", fontWeight = FontWeight.Bold)
        Text("• Nessun tracker, nessuna pubblicità, nessuna statistica d'uso, nessun crash reporting, nessun account.\n" +
            "• Nessuna libreria Google (niente Play Services, niente Google Maps).\n" +
            "• La posizione è chiesta solo se premi \"Trova il più vicino\", viene letta dal GPS/rete del telefono e usata " +
            "solo sul telefono per calcolare le distanze: non viene salvata né inviata a nessuno.\n" +
            "• L'app scarica sempre le liste complete: nelle richieste non c'è alcun dato personale.\n" +
            "• Le mappe sono di OpenStreetMap: per disegnarle il telefono scarica le \"tile\" da tile.openstreetmap.org " +
            "(il server vede il tuo indirizzo IP e la zona di mappa visualizzata, come qualsiasi sito web).\n" +
            "• I preferiti, il comune di residenza e lo screenshot del QR dello sconto sono salvati solo su questo telefono.\n" +
            "• Le distanze sono calcolate sul telefono, in linea d'aria: nessun servizio di percorsi esterno.\n" +
            "• Backup automatico disattivato.")
        Text("Fonti dei dati", fontWeight = FontWeight.Bold)
        Text("• Pronto soccorso FVG: servizio pubblico \"Tempi di attesa nei Pronto Soccorso\" della Regione FVG " +
            "(servizionline.sanita.fvg.it). Richiesto al massimo ogni 5 minuti.")
        TextButton(onClick = { open("https://servizionline.sanita.fvg.it/psonline/") }) { Text("servizionline.sanita.fvg.it/psonline") }
        Text("• Pronto soccorso Veneto: portale pubblico \"Situazione nei Pronto Soccorso\" della Regione del Veneto. " +
            "Mostra quante persone sono in attesa e in trattamento per cinque colori (incluso il giallo), senza i minuti di attesa. " +
            "Consultazione con attribuzione; non è un'API ufficiale. Aggiornato al massimo ogni 15 minuti. " +
            "I punti di primo intervento stagionali (Caorle, Bibione, Cavallino e altri, se presenti nel portale) sono indicati come \"stagionale\". " +
            "Alcuni ospedali possono mancare se il portale non li elenca.")
        TextButton(onClick = { open("https://salute.regione.veneto.it/servizi/situazione-nei-pronto-soccorso") }) { Text("salute.regione.veneto.it — Situazione nei Pronto Soccorso") }
        Text("• Farmacie e Guardie mediche FVG: open data Regione Autonoma Friuli Venezia Giulia " +
            "(dati.friuliveneziagiulia.it), licenza IODL 2.0 – Italian Open Data License v2.0.")
        TextButton(onClick = { open("https://www.dati.friuliveneziagiulia.it/") }) { Text("dati.friuliveneziagiulia.it") }
        Text("• Farmacie Veneto: open data del Ministero della Salute (dataset Farmacie, solo quelle attive della provincia di Venezia, e solo se hai scelto quella provincia), licenza IODL 2.0. " +
            "Un'istantanea è inclusa nell'app e può essere aggiornata al massimo una volta al giorno (il file nazionale viene letto a pezzi, senza tenerlo tutto in memoria). " +
            "Le coordinate, quando presenti, sono indicate dal Ministero come provenienti da OpenStreetMap (ODbL). " +
            "I turni (farmacie di turno) sono disponibili solo per la provincia di Venezia, dall'elenco settimanale " +
            "dell'Ordine dei Farmacisti della provincia di Venezia (licenza ODC-BY 1.0, attribuzione obbligatoria). " +
            "Nelle altre province del Veneto le farmacie compaiono in mappa senza orari né turni: l'app non indica \"chiusa\" o \"non di turno\".")
        TextButton(onClick = { open("https://www.dati.salute.gov.it/it/dataset/farmacie/") }) { Text("Open data Ministero — Farmacie") }
        TextButton(onClick = { open("https://www.ordinefarmacistivenezia.it/farmacie-di-turno.html") }) { Text("Ordine dei Farmacisti di Venezia — turni") }
        Text("• Orari della settimana: la Regione FVG pubblica di solito solo gli orari di oggi e domani (dataset Farmacie, aggiornato ogni notte). Puoi inserire tu gli orari nella scheda della farmacia («Modifica orari»): restano sul telefono e hanno la precedenza (indicati come «tuo orario»), tranne il turno o l'orario ufficiale del giorno. Poi, in quest'ordine: gli orari della provincia di Pordenone raccolti il 5 dicembre 2026 dai siti ufficiali (indicati come «abituale»; dove non c'era una fonte affidabile resta «—»); gli orari imparati dalle aperture già viste sul telefono; i tag opening_hours di OpenStreetMap (licenza ODbL). Non è un orario ufficiale.")
        Text("• Orari della provincia di Pordenone: 18 farmacie su 100 hanno un orario settimanale verificato il 5 dicembre 2026 (orario invernale quando il sito distingue estate e inverno). Le 21 parafarmacie della provincia e le altre farmacie restano con «—» se manca una pagina ufficiale. Fonti: siti di Beggiato, Godeas, Mainardis, Bariani, Alla Salute (giancarlo-stival.it), Sant'Antonio di Porcia, Santorini, Naonis, Kössler, Rimondi e Libertà; Farmacie comunali di Pordenone; Farmacie Comunali FVG. Consultati anche l'Ordine dei Farmacisti di Pordenone e l'ASFO, che pubblicano turni e ferie ma non l'orario ordinario settimanale di tutte le sedi.")
        TextButton(onClick = { open("https://farmacie.comune.pordenone.it/orari-e-turni") }) { Text("Farmacie comunali di Pordenone — orari e turni") }
        TextButton(onClick = { open("https://www.farmaciecomunalifvg.it/orari/") }) { Text("Farmacie Comunali FVG — orari") }
        TextButton(onClick = { open("https://www.farmacistipn.it/it/per_il_cittadino/turni_farmacie") }) { Text("Ordine dei Farmacisti di Pordenone — turni") }
        Text("• Parafarmacie: open data del Ministero della Salute (dataset Parafarmacie), licenza IODL 2.0, solo delle province che hai scelto. Non sono farmacie di turno. Gli orari, quando ci sono, arrivano da OpenStreetMap (ODbL). Alcune coordinate del Ministero sono indicate come provenienti da OSM.")
        TextButton(onClick = { open("https://www.dati.salute.gov.it/it/dataset/parafarmacie/") }) { Text("Open data Ministero — Parafarmacie") }
        Text("• Guardie mediche Veneto: non esiste un elenco regionale aperto. L'app include un elenco curato " +
            "delle sedi di ULSS 2 Marca Trevigiana e ULSS 4 Veneto Orientale (verifica 22/11/2026), con il 116117 in evidenza. " +
            "Per l'ULSS 4 il Comune di Jesolo indica anche il 0421 484500 (pagina aggiornata il 30/10/2024); " +
            "gli indirizzi civici delle sedi ULSS 4 non sono pubblicati dalle fonti ufficiali consultate, quindi in mappa compare il comune.")
        TextButton(onClick = { open("https://www.aulss2.veneto.it/Continuit-assistenziale") }) { Text("AULSS 2 — Continuità assistenziale") }
        TextButton(onClick = { open("https://www.comune.jesolo.ve.it/articolo_tematico/sociale/servizio-di-continuita-assistenziale-ex-guardia-medica/") }) { Text("Comune di Jesolo — continuità assistenziale") }
        Text("• Correzioni locali: quando un avviso ufficiale delle Aziende sanitarie indica un trasferimento non ancora " +
            "presente negli open data, l'app applica una correzione inclusa nell'app (con la fonte indicata nella scheda). " +
            "Attualmente: guardie mediche e nuovi ambulatori diurni di San Vito al Tagliamento e Spilimbergo (avviso ASFO del 29/04/2026).")
        TextButton(onClick = { open("https://asfo.sanita.fvg.it/it/avvisi/2026_04_29-00.html") }) { Text("Avviso ASFO del 29/04/2026") }
        Text("• Distributori e prezzi carburanti: open data del Ministero delle Imprese e del Made in Italy " +
            "(dataset «Prezzi praticati e anagrafica degli impianti», file anagrafica_impianti_attivi.csv e prezzo_alle_8.csv), " +
            "licenza IODL 2.0. Impianti di Friuli Venezia Giulia e Veneto. Scaricati al massimo una volta al giorno. Eventuale fallback: cruscotto-italia.dati.gov.it (stessa fonte, solo comuni FVG: il Veneto ha troppi comuni per una richiesta ciascuno).")
        TextButton(onClick = { open("https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti") }) {
            Text("Open data MIMIT carburanti")
        }
        Text("• Prezzi dei distributori in Slovenia, vicino al confine (circa 30 km): portale ufficiale goriva.si della Repubblica di Slovenia. " +
            "Riuso libero dei dati pubblicati, con attribuzione obbligatoria («Fonte: goriva.si, portale ufficiale dei prezzi dei carburanti della Repubblica di Slovenia»). " +
            "L'app interroga il portale su centri fissi, senza inviare la tua posizione, e tiene una copia sul telefono (aggiornamento al massimo ogni 12 ore). " +
            "I prezzi di benzina 95, diesel e gasolio da riscaldamento fuori autostrada e superstrada sono soggetti a un tetto massimo periodicamente aggiornato " +
            "(Uredba o oblikovanju cen določenih naftnih derivatov); sulle autostrade i prezzi sono di mercato. " +
            "Lo sconto regionale FVG non si applica in Slovenia. Un'istantanea è inclusa nell'app per il primo avvio.")
        TextButton(onClick = { open("https://goriva.si/") }) { Text("goriva.si — portale ufficiale sloveno dei prezzi") }
        TextButton(onClick = { open("https://goriva.si/goriva/terms-of-use/") }) { Text("Termini di riuso di goriva.si") }
        Text("• Sconto regionale indicativo: DGR 1400/2026 (BUR n. 40 del 7/10/2026), dal 1/10/2026; stessi importi confermati dalla delibera della Giunta regionale del 29/12/2026 dal 1/01/2027 al 31/01/2027; " +
            "extra ibrido L.R. 14/2010, art. 3, comma 7. Aree per comune di residenza: portale carburanti.regione.fvg.it. " +
            "Vale solo nei distributori del FVG che aderiscono: chiedi al gestore prima di fare rifornimento (elenco aggiornato nell'app ufficiale della Regione). Nei distributori del Veneto e in Slovenia non si applica. Il prezzo in evidenza, se scontato, è indicativo e dipende dal comune di residenza, dal tipo di veicolo e dalle regole in vigore.")
        TextButton(onClick = { open("https://carburanti.regione.fvg.it/riduzioni.asp") }) { Text("Portale regionale delle riduzioni") }
        Text("• Colonnine di ricarica e punti idrogeno: OpenStreetMap (licenza ODbL). Un'istantanea è inclusa nell'app; al primo avvio di ogni giorno l'elenco di FVG e Veneto può essere aggiornato (intera area delle due regioni, senza inviare la posizione). Se l'aggiornamento non riesce, restano i dati già presenti.")
        Text("• Mappe: © OpenStreetMap contributors, dati ODbL.")
        TextButton(onClick = { open("https://www.openstreetmap.org/copyright") }) { Text("openstreetmap.org/copyright") }
        Text("Licenza", fontWeight = FontWeight.Bold)
        Text("Software libero, GNU GPL v3 o successiva. Versione ${BuildConfig.VERSION_NAME}.")
    }
}
