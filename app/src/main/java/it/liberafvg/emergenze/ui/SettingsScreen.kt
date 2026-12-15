package it.liberafvg.emergenze.ui

import androidx.activity.compose.BackHandler

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.liberafvg.emergenze.BuildConfig
import it.liberafvg.emergenze.data.CarburanteVeicolo
import it.liberafvg.emergenze.data.ProvinceFarmacie
import it.liberafvg.emergenze.data.Settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onClose: () -> Unit, onHome: () -> Unit) {
    var scegliComune by rememberSaveable { mutableStateOf(false) }
    var scegliProvince by rememberSaveable { mutableStateOf(false) }
    var scegliProvinceCarb by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = scegliComune || scegliProvince || scegliProvinceCarb) {
        scegliComune = false
        scegliProvince = false
        scegliProvinceCarb = false
    }
    if (scegliComune) {
        ScegliComuneResidenzaScreen(
            vm,
            onHome = onHome,
            onScelto = { scegliComune = false },
            onAnnulla = { scegliComune = false },
            obbligatorio = false,
        )
        return
    }
    if (scegliProvinceCarb) {
        val attuali = vm.settings.provinceCarburanti.collectAsStateWithLifecycle().value
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Province dei distributori", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { scegliProvinceCarb = false }) { Icon(Icons.Filled.Close, "Annulla") }
                    },
                )
            },
        ) { pad ->
            ProvinceCarburantiScreen(
                iniziali = attuali,
                onConferma = { vm.setProvinceCarburanti(it); scegliProvinceCarb = false },
                conferma = "Salva",
                modifier = Modifier.padding(pad),
            )
        }
        return
    }
    if (scegliProvince) {
        val provinceAttuali = vm.settings.provinceFarmacie.collectAsStateWithLifecycle().value
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Province di interesse", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { scegliProvince = false }) { Icon(Icons.Filled.Close, "Annulla") }
                    },
                )
            },
        ) { pad ->
            ProvinceFarmacieScreen(
                iniziali = provinceAttuali,
                onConferma = { vm.setProvinceFarmacie(it); scegliProvince = false },
                conferma = "Salva",
                modifier = Modifier.padding(pad),
            )
        }
        return
    }
    val comuneIstat by vm.settings.comuneIstat.collectAsStateWithLifecycle()
    val veicolo by vm.settings.veicolo.collectAsStateWithLifecycle()
    val ibrido by vm.settings.ibrido.collectAsStateWithLifecycle()
    val qrPresente by vm.qrPresente.collectAsStateWithLifecycle()
    val qrErrore by vm.qrErrore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importQr(uri)
    }
    val getContent = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importQr(uri)
    }
    fun scegliQr() {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else getContent.launch("image/*")
    }
    val comune = comuneIstat?.let { vm.comuneResidenza() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Chiudi") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Queste scelte restano solo su questo telefono.", style = MaterialTheme.typography.bodyMedium)

            Text("Comune di residenza", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Serve per calcolare lo sconto regionale sul carburante (dipende dal comune in cui vivi, non da dove fai il pieno).",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                when {
                    comuneIstat == Settings.ISTAT_NON_FVG -> "Non risiedo in Friuli Venezia Giulia"
                    comune != null -> "${comune.nome} (Area ${comune.area})"
                    else -> "Non ancora scelto"
                },
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            )
            OutlinedButton(onClick = { scegliComune = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    when {
                        comuneIstat == Settings.ISTAT_NON_FVG -> "Cambia residenza"
                        comune != null -> "Cambia comune"
                        else -> "Scegli il comune"
                    }
                )
            }

            Text("Carburante del veicolo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            CarburanteVeicolo.entries.forEach { v ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = veicolo == v, onClick = { vm.settings.setVeicolo(v) }, role = Role.RadioButton)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = veicolo == v, onClick = { vm.settings.setVeicolo(v) })
                    Text(v.etichetta, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (veicolo?.haScontoRegionale == true && comuneIstat != Settings.ISTAT_NON_FVG) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Checkbox(checked = ibrido, onCheckedChange = { vm.settings.setIbrido(it) })
                    Text("Veicolo ibrido (+0,05 €/l)", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Text("Buono sconto (QR)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Puoi salvare lo screenshot del QR dell'app ufficiale della Regione. Resta solo su questo telefono. L'app ufficiale è il riferimento: il codice potrebbe cambiare.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (qrPresente) {
                OutlinedButton(onClick = { scegliQr() }, modifier = Modifier.fillMaxWidth()) { Text("Sostituisci il QR") }
                OutlinedButton(onClick = { vm.eliminaQr() }, modifier = Modifier.fillMaxWidth()) { Text("Elimina il QR") }
            } else {
                OutlinedButton(onClick = { scegliQr() }, modifier = Modifier.fillMaxWidth()) { Text("Scegli lo screenshot del QR") }
            }
            if (qrErrore != null) Text("⚠ $qrErrore", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)

            Text("Province di interesse", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "L'elenco e la mappa delle farmacie e dei distributori mostrano solo le province che scegli (Friuli Venezia Giulia e Venezia). I distributori sloveni vicino al confine compaiono se è selezionata la Slovenia.",
                style = MaterialTheme.typography.bodyMedium,
            )
            val province by vm.settings.provinceFarmacie.collectAsStateWithLifecycle()
            Text(
                if (province.isNullOrEmpty()) "Non ancora scelte"
                else ProvinceFarmacie.DISPONIBILI.filter { it.sigla in province!! }.joinToString(", ") { it.nome },
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            )
            OutlinedButton(onClick = { scegliProvince = true }, modifier = Modifier.fillMaxWidth()) {
                Text(if (province.isNullOrEmpty()) "Scegli le province" else "Cambia le province")
            }

            Text("Province dei distributori", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val provinceCarb by vm.settings.provinceCarburanti.collectAsStateWithLifecycle()
            Text(
                if (provinceCarb.isNullOrEmpty()) "Non ancora scelte"
                else provinceCarb!!.filter { it != "SLO" }.sorted().joinToString(", ") +
                    if ("SLO" in provinceCarb!!) (if (provinceCarb!!.size > 1) ", Slovenia" else "Slovenia") else "",
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            )
            OutlinedButton(onClick = { scegliProvinceCarb = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Cambia le province dei distributori")
            }

            Text("Sanità", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Puoi rifare la scelta guidata dei Pronto Soccorso, delle guardie mediche e delle farmacie preferite.", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = { vm.settings.setOnboardingDone(false); onClose() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Rifai la scelta iniziale dei preferiti") }

            Text("Informazioni", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Versione ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            InformazioniContenuto()
        }
    }
}

/** Elenco cercabile dei comuni FVG. Usato al primo ingresso e dalle Impostazioni. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScegliComuneResidenzaScreen(
    vm: MainViewModel,
    onHome: () -> Unit,
    onScelto: () -> Unit = {},
    onAnnulla: (() -> Unit)? = null,
    obbligatorio: Boolean = true,
) {
    var q by rememberSaveable { mutableStateOf("") }
    val lista = androidx.compose.runtime.remember(q, vm.comuniResidenza) {
        val s = q.trim().lowercase(java.util.Locale.ITALIAN)
        vm.comuniResidenza.filter { c ->
            s.isEmpty() || c.nome.lowercase(java.util.Locale.ITALIAN).contains(s) ||
                c.alias.any { it.lowercase(java.util.Locale.ITALIAN).contains(s) } || c.istat.contains(s)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Comune di residenza") },
                navigationIcon = {
                    if (onAnnulla != null) IconButton(onClick = onAnnulla) { Icon(Icons.Filled.Close, "Annulla") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            Text(
                if (obbligatorio)
                    "Scegli il comune in cui vivi in Friuli Venezia Giulia. Serve solo per calcolare lo sconto regionale e resta su questo telefono. Se non vivi in FVG, lo sconto non si applica."
                else
                    "Scegli il comune in cui vivi in Friuli Venezia Giulia. Lo sconto dipende dalla residenza, non da dove fai il pieno.",
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp),
            )
            OutlinedButton(
                onClick = { vm.settings.setComuneResidenza(Settings.ISTAT_NON_FVG); onScelto() },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) { Text("Non risiedo in Friuli Venezia Giulia") }
            OutlinedTextField(
                q, { q = it }, singleLine = true,
                placeholder = { Text("Cerca, es. Udine") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            LazyColumn {
                items(lista, key = { it.istat }) { c ->
                    TextButton(
                        onClick = { vm.settings.setComuneResidenza(c.istat); onScelto() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(c.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Area ${c.area}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
