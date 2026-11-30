package it.liberafvg.emergenze.ui

import android.Manifest
import android.location.Location
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import it.liberafvg.emergenze.data.Favorites
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Light = lightColorScheme(
    primary = Color(0xFFB71C1C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5), secondaryContainer = Color(0xFFFFF0EE),
    tertiary = Color(0xFF6A1B9A), tertiaryContainer = Color(0xFFF3E5F5),
)
private val Dark = darkColorScheme(primary = Color(0xFFFFB4A8), tertiary = Color(0xFFE1BEE7))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Root() }
    }
}

@Composable
fun Root(vm: MainViewModel = viewModel()) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
        var home by rememberSaveable { mutableStateOf(true) }
        var area by rememberSaveable { mutableStateOf("sanita") }
        var settings by rememberSaveable { mutableStateOf(false) }
        val loc = rememberLocationRequest(vm)
        LaunchedEffect(Unit) { vm.precaricaAllAvvio() }
        BackHandler(enabled = settings || !home) {
            when {
                settings -> settings = false
                loc.showPicker -> loc.setShowPicker(false)
                else -> home = true
            }
        }
        when {
            settings -> SettingsScreen(vm, onClose = { settings = false }, onHome = { settings = false; home = true })
            home -> HomeScreen(
                onSanita = { area = "sanita"; home = false },
                onDistributori = { area = "distributori"; home = false },
                onQr = { area = "qr"; home = false },
                onSettings = { settings = true },
            )
            area == "distributori" -> {
                LocationPickerHost(vm, loc)
                CarburantiRoot(vm, loc, onHome = { home = true }, onSettings = { settings = true })
            }
            area == "qr" -> QrCarburanteScreen(vm, onHome = { home = true }, onSettings = { settings = true })
            else -> {
                val onboarded by vm.settings.onboardingDone.collectAsStateWithLifecycle()
                if (!onboarded) OnboardingScreen(vm) { vm.settings.setOnboardingDone(true) }
                else App(vm, loc, onHome = { home = true }, onSettings = { settings = true })
            }
        }
    }
}

class LocationRequestState(
    val request: ((Location) -> Unit) -> Unit,
    val lastNearest: () -> ((Location) -> Unit)?,
    val showPicker: Boolean,
    val setShowPicker: (Boolean) -> Unit,
)

@Composable
fun rememberLocationRequest(vm: MainViewModel): LocationRequestState {
    var pending by remember { mutableStateOf<((Location) -> Unit)?>(null) }
    var lastNearest by remember { mutableStateOf<((Location) -> Unit)?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    fun fetchAndDeliver(cb: (Location) -> Unit) {
        lastNearest = cb
        vm.refreshLocation { vm.location.value?.let(cb) }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val cb = pending
        pending = null
        if (res.values.any { it }) {
            if (cb != null) fetchAndDeliver(cb)
        } else {
            lastNearest = cb
            vm.locationMsg.value = "Permesso di posizione negato: puoi scegliere il tuo comune per vedere le distanze."
        }
    }

    val request: ((Location) -> Unit) -> Unit = { cb ->
        if (vm.locationHelper.hasPermission()) fetchAndDeliver(cb)
        else {
            pending = cb
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    return LocationRequestState(request, { lastNearest }, showPicker) { showPicker = it }
}

@Composable
fun LocationPickerHost(vm: MainViewModel, loc: LocationRequestState) {
    if (!loc.showPicker) return
    val farmState by vm.farmacie.collectAsStateWithLifecycle()
    val carbState by vm.carburanti.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadFarmacie(); vm.loadGuardie(); vm.loadCarburanti() }
    val comuni = remember(farmState.loaded, carbState.loaded) { vm.comuni() }
    ComunePickerDialog(
        comuni,
        (farmState.loading && farmState.loaded == null) || (carbState.loading && carbState.loaded == null),
        onPick = { c ->
            loc.setShowPicker(false)
            vm.setManualComune(c)
            vm.location.value?.let { l -> loc.lastNearest()?.invoke(l) }
        },
        onDismiss = { loc.setShowPicker(false) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: MainViewModel, loc: LocationRequestState, onHome: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val locating by vm.locating.collectAsStateWithLifecycle()
    val progress by vm.locationProgress.collectAsStateWithLifecycle()
    val locMsg by vm.locationMsg.collectAsStateWithLifecycle()
    val manual by vm.manualComune.collectAsStateWithLifecycle()

    LocationPickerHost(vm, loc)

    var manage by rememberSaveable { mutableStateOf<Favorites.Section?>(null) }
    val titles = listOf("Pronto Soccorso", "Guardia medica", "Farmacie", "Informazioni")
    BackHandler(enabled = loc.showPicker || manage != null || tab != 0) {
        when {
            loc.showPicker -> loc.setShowPicker(false)
            manage != null -> manage = null
            else -> tab = 0
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titles[tab], fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Impostazioni") }
                    Button(onClick = { dial(context, "112") },
                        modifier = Modifier.padding(end = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                        Text("Chiama 112", fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0; manage = null }, icon = { Icon(Icons.Filled.Warning, null) }, label = { Text("Pronto socc.") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1; manage = null }, icon = { Icon(Icons.Filled.Person, null) }, label = { Text("Guardia med.") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2; manage = null }, icon = { Icon(Icons.Filled.Add, null) }, label = { Text("Farmacie") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3; manage = null }, icon = { Icon(Icons.Filled.Info, null) }, label = { Text("Info") })
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            val m = manage
            if (m != null) {
                Box(Modifier.weight(1f)) { ChooseFavoritesScreen(vm, m, null, "Fatto", { manage = null }) }
                return@Column
            }
            if (tab != 3) LocationBar(locating, progress, locMsg, manual,
                onCancel = { vm.cancelLocation() },
                onRetry = { loc.request(loc.lastNearest() ?: {}) },
                onPickComune = { loc.setShowPicker(true) })
            Box(Modifier.weight(1f)) { when (tab) {
                0 -> PsListScreen(vm, loc.request) { manage = Favorites.Section.PS }
                1 -> GuardieListScreen(vm, loc.request) { manage = Favorites.Section.GUARDIE }
                2 -> FarmacieListScreen(vm, loc.request) { manage = Favorites.Section.FARMACIE }
                else -> InfoScreen(vm)
            } }
        }
    }
}
