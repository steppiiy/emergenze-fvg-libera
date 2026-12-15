package it.liberafvg.emergenze.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Impostazioni salvate solo sul telefono. */
class Settings(context: Context) {
    companion object {
        /** Valore sentinella: l'utente non risiede in FVG, nessuno sconto regionale. */
        const val ISTAT_NON_FVG = "NON_FVG"
    }

    private val prefs = context.getSharedPreferences("impostazioni", Context.MODE_PRIVATE)
    private val _onboardingDone = MutableStateFlow(prefs.getBoolean("onboarding_fatto", false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone

    private val _carburantiOnboardingDone = MutableStateFlow(prefs.getBoolean("onboarding_carburanti", false))
    val carburantiOnboardingDone: StateFlow<Boolean> = _carburantiOnboardingDone

    private val _comuneIstat = MutableStateFlow(prefs.getString("comune_residenza_istat", null))
    val comuneIstat: StateFlow<String?> = _comuneIstat

    private val _ibrido = MutableStateFlow(prefs.getBoolean("veicolo_ibrido", false))
    val ibrido: StateFlow<Boolean> = _ibrido

    private val _veicolo = MutableStateFlow(CarburanteVeicolo.fromPref(prefs.getString("carburante_veicolo", null)))
    val veicolo: StateFlow<CarburanteVeicolo?> = _veicolo

    /** Giorno (Europe/Rome, ISO) dell'ultimo tentativo di aggiornare i dati OSM, anche se è fallito. */
    fun osmUltimoTentativo(): LocalDate? =
        prefs.getString("osm_ultimo_tentativo", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun setOsmUltimoTentativo(d: LocalDate?) {
        prefs.edit().putString("osm_ultimo_tentativo", d?.toString()).apply()
    }

    fun setOnboardingDone(v: Boolean) { prefs.edit().putBoolean("onboarding_fatto", v).apply(); _onboardingDone.value = v }

    fun setCarburantiOnboardingDone(v: Boolean) {
        prefs.edit().putBoolean("onboarding_carburanti", v).apply()
        _carburantiOnboardingDone.value = v
    }

    fun setComuneResidenza(istat: String?) {
        prefs.edit().putString("comune_residenza_istat", istat).apply()
        _comuneIstat.value = istat
    }

    fun setIbrido(v: Boolean) { prefs.edit().putBoolean("veicolo_ibrido", v).apply(); _ibrido.value = v }

    fun setVeicolo(v: CarburanteVeicolo?) {
        prefs.edit().putString("carburante_veicolo", v?.name).apply()
        _veicolo.value = v
        if (v != null && !v.haScontoRegionale) setIbrido(false)
    }

    private val _provinceFarmacie = MutableStateFlow(leggiProvinceFarmacie())
    /** null se l'utente non ha ancora scelto. Mai un insieme vuoto. */
    val provinceFarmacie: StateFlow<Set<String>?> = _provinceFarmacie

    private fun leggiProvinceFarmacie(): Set<String>? {
        val s = ProvinceFarmacie.parseScelte(prefs.getString("province_farmacie", null)) ?: return null
        val schema = prefs.getInt("province_schema", 1)
        val n = ProvinceFarmacie.applicaSchema(s, schema)
        if (schema < ProvinceFarmacie.SCHEMA) {
            prefs.edit()
                .putString("province_farmacie", n.sorted().joinToString(","))
                .putInt("province_schema", ProvinceFarmacie.SCHEMA)
                .apply()
        }
        return n
    }

    private val _provinceCarburanti = MutableStateFlow(leggiProvinceCarburanti())
    /** Province del carburante. Se non ancora salvate, sono quelle già scelte per le farmacie. */
    val provinceCarburanti: StateFlow<Set<String>?> = _provinceCarburanti

    private fun leggiProvinceCarburanti(): Set<String>? {
        val salvate = ProvinceCarburanti.parseScelte(prefs.getString("province_carburanti", null))
        if (salvate != null) return salvate
        return _provinceFarmacie.value?.let { daFarmacie(it) }
    }

    /** Nelle scelte delle farmacie la Slovenia è «SI»; per il carburante è «SLO» (SI = Siena). */
    private fun daFarmacie(s: Set<String>): Set<String> =
        s.map { if (it.equals("SI", true)) ProvinceCarburanti.SLOVENIA else it }.toSet()


    fun setProvinceCarburanti(v: Set<String>) {
        val n = ProvinceCarburanti.parseScelte(v.joinToString(","))
            ?: throw IllegalArgumentException("Scegli almeno una provincia")
        prefs.edit().putString("province_carburanti", n.sorted().joinToString(",")).apply()
        _provinceCarburanti.value = n
    }

    fun setProvinceFarmacie(v: Set<String>) {
        val n = ProvinceFarmacie.parseScelte(v.joinToString(","))
            ?: throw IllegalArgumentException("Scegli almeno una provincia")
        prefs.edit()
            .putString("province_farmacie", n.sorted().joinToString(","))
            .putInt("province_schema", ProvinceFarmacie.SCHEMA)
            .apply()
        _provinceFarmacie.value = n
        if (prefs.getString("province_carburanti", null).isNullOrBlank()) {
            _provinceCarburanti.value = daFarmacie(n)
        }
    }

    fun residenteInFvg(): Boolean {
        val v = _comuneIstat.value
        return !v.isNullOrBlank() && v != ISTAT_NON_FVG
    }

    fun nonRisiedeInFvg(): Boolean = _comuneIstat.value == ISTAT_NON_FVG
}
