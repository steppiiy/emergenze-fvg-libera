package it.liberafvg.emergenze.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(onSanita: () -> Unit, onDistributori: () -> Unit, onQr: () -> Unit, onSettings: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Utilità FVG", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(end = 8.dp))
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Impostazioni") }
            }
            Text(
                "Scegli la sezione. Puoi tornare qui in qualsiasi momento con il pulsante Home.",
                style = MaterialTheme.typography.bodyLarge,
            )
            SezioneCard(
                titolo = "Sanità",
                descrizione = "Pronto Soccorso, guardia medica e farmacie.",
                onClick = onSanita,
                container = MaterialTheme.colorScheme.primary,
                content = MaterialTheme.colorScheme.onPrimary,
            )
            SezioneCard(
                titolo = "Distributori",
                descrizione = "Prezzi dei distributori in FVG e in Veneto, e lo sconto regionale indicativo.",
                onClick = onDistributori,
                container = Color(0xFF0D47A1),
                content = Color.White,
            )
            SezioneCard(
                titolo = "QR Carburante",
                descrizione = "Mostra il QR dello sconto regionale salvato su questo telefono.",
                onClick = onQr,
                container = Color(0xFF2B69A9),
                content = Color.White,
            )
        }
    }
}

@Composable
private fun SezioneCard(
    titolo: String,
    descrizione: String,
    onClick: () -> Unit,
    container: Color,
    content: Color,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).semantics { role = Role.Button },
        colors = CardDefaults.elevatedCardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titolo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(descrizione, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
