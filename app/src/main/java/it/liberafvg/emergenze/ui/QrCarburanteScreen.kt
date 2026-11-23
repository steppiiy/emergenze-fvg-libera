package it.liberafvg.emergenze.ui

import android.app.Activity
import android.graphics.BitmapFactory
import android.view.WindowManager
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrCarburanteScreen(vm: MainViewModel, onHome: () -> Unit, onSettings: () -> Unit) {
    val qrPresente by vm.qrPresente.collectAsStateWithLifecycle()
    val qrErrore by vm.qrErrore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var mostraQr by rememberSaveable { mutableStateOf(false) }
    var giaAperto by rememberSaveable { mutableStateOf(false) }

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

    // Come il vecchio pulsante «Mostra QR»: se il codice è già salvato, si apre a schermo intero.
    LaunchedEffect(qrPresente) {
        if (qrPresente && !giaAperto) {
            mostraQr = true
            giaAperto = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("QR Carburante", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onHome) { Icon(Icons.Filled.Home, "Torna alla schermata iniziale") } },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Impostazioni") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Buono sconto (QR)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (qrPresente) {
                Text(
                    "Il QR è salvato su questo telefono. L'app ufficiale della Regione resta il riferimento.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                ActionButton("Mostra il QR a schermo intero", { mostraQr = true })
            } else {
                Text(
                    "Non hai ancora un QR. Scegli lo screenshot di quello dell'app ufficiale: verrà salvato solo qui.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                ActionButton("Scegli lo screenshot del QR", { scegliQr() })
            }
            if (qrErrore != null) Text("⚠ $qrErrore", color = MaterialTheme.colorScheme.error)
        }
    }

    if (mostraQr) {
        val f = vm.qrStore.file()
        if (f != null) QrSchermoIntero(f.absolutePath) { mostraQr = false }
        else mostraQr = false
    }
}

@Composable
fun QrSchermoIntero(percorso: String, onClose: () -> Unit) {
    val view = LocalView.current
    val activity = view.context as? Activity
    DisposableEffect(Unit) {
        val w = activity?.window
        val old = w?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (w != null) w.attributes = w.attributes.apply { screenBrightness = 1f }
        onDispose { if (w != null) w.attributes = w.attributes.apply { screenBrightness = old } }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
            AndroidView(factory = { ctx ->
                ImageView(ctx).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(BitmapFactory.decodeFile(percorso))
                    contentDescription = "QR dello sconto regionale"
                }
            }, modifier = Modifier.fillMaxSize().padding(16.dp))
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Chiudi", tint = Color.Black)
            }
        }
    }
}
