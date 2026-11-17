package it.liberafvg.emergenze.ui

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.Loaded
import it.liberafvg.emergenze.data.PsData
import it.liberafvg.emergenze.data.Repository
import it.liberafvg.emergenze.util.LocationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class UiState<T>(val loading: Boolean = false, val loaded: Loaded<T>? = null, val error: String? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    val locationHelper = LocationHelper(app)

    val ps = MutableStateFlow(UiState<PsData>())
    val farmacie = MutableStateFlow(UiState<List<Farmacia>>())
    val guardie = MutableStateFlow(UiState<List<GuardiaMedica>>())

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location
    val locating = MutableStateFlow(false)
    val locationMsg = MutableStateFlow<String?>(null)

    fun loadPs(force: Boolean = false) = load(ps) { repo.ps(force) }
    fun loadFarmacie(force: Boolean = false) = load(farmacie) { repo.farmacie(force) }
    fun loadGuardie(force: Boolean = false) = load(guardie) { repo.guardie(force) }

    private fun <T> load(flow: MutableStateFlow<UiState<T>>, block: suspend () -> Loaded<T>) {
        if (flow.value.loading) return
        flow.value = flow.value.copy(loading = true)
        viewModelScope.launch {
            flow.value = try {
                UiState(false, block(), null)
            } catch (e: Exception) {
                flow.value.copy(loading = false, error = e.message ?: "Errore di rete")
            }
        }
    }

    /** Da chiamare solo dopo che l'utente ha concesso il permesso. */
    fun refreshLocation(onFix: (() -> Unit)? = null) {
        if (!locationHelper.hasPermission()) return
        if (!locationHelper.anyProviderEnabled()) {
            locationMsg.value = "Localizzazione disattivata sul telefono: attivala per vedere le distanze."
        }
        locating.value = true
        var notified = false
        locationHelper.requestOnce { loc, final ->
            if (loc != null) {
                _location.value = loc
                locationMsg.value = null
                if (!notified) { notified = true; onFix?.invoke() }
            }
            if (final) {
                locating.value = false
                if (_location.value == null) locationMsg.value = "Posizione non disponibile al momento."
            }
        }
    }
}
