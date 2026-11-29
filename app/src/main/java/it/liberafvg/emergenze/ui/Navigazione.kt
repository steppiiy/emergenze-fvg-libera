package it.liberafvg.emergenze.ui

/**
 * Cosa deve fare il tasto o il gesto Indietro, in base a ciò che è aperto.
 * Pura: si testa sulla JVM, senza Compose.
 */
enum class AzioneIndietro {
    /** Siamo già sulla schermata iniziale: l'app può chiudersi. */
    ESCI,
    CHIUDI_IMPOSTAZIONI_SOTTO,
    CHIUDI_IMPOSTAZIONI,
    CHIUDI_SELETTORE_LUOGO,
    CHIUDI_DETTAGLI,
    CHIUDI_QR_SCHERMO,
    CHIUDI_SCHEDA_MAPPA,
    CHIUDI_GESTIONE_PREFERITI,
    VAI_ALLA_LISTA_DISTRIBUTORI,
    VAI_AL_TAB_SANITA_PRINCIPALE,
    VAI_ALLA_HOME,
}

data class StatoNavigazione(
    val home: Boolean = false,
    val settings: Boolean = false,
    val settingsSotto: Boolean = false,
    val area: String = "sanita",
    val onboardingSanita: Boolean = false,
    val onboardingCarburanti: Boolean = false,
    val selettoreLuogo: Boolean = false,
    val dettagli: Boolean = false,
    val qrSchermoIntero: Boolean = false,
    val schedaMappa: Boolean = false,
    val gestionePreferiti: Boolean = false,
    val tabDistributoriMappa: Boolean = false,
    val tabSanitaNonPrincipale: Boolean = false,
)

object Navigazione {
    fun indietro(s: StatoNavigazione): AzioneIndietro {
        if (s.settings) {
            return if (s.settingsSotto) AzioneIndietro.CHIUDI_IMPOSTAZIONI_SOTTO
            else AzioneIndietro.CHIUDI_IMPOSTAZIONI
        }
        if (s.home) return AzioneIndietro.ESCI
        if (s.selettoreLuogo) return AzioneIndietro.CHIUDI_SELETTORE_LUOGO
        if (s.dettagli) return AzioneIndietro.CHIUDI_DETTAGLI
        if (s.qrSchermoIntero) return AzioneIndietro.CHIUDI_QR_SCHERMO
        if (s.schedaMappa) return AzioneIndietro.CHIUDI_SCHEDA_MAPPA
        if (s.gestionePreferiti) return AzioneIndietro.CHIUDI_GESTIONE_PREFERITI
        if (s.onboardingSanita || s.onboardingCarburanti) return AzioneIndietro.VAI_ALLA_HOME
        if (s.area == "distributori" && s.tabDistributoriMappa) return AzioneIndietro.VAI_ALLA_LISTA_DISTRIBUTORI
        if (s.area == "sanita" && s.tabSanitaNonPrincipale) return AzioneIndietro.VAI_AL_TAB_SANITA_PRINCIPALE
        return AzioneIndietro.VAI_ALLA_HOME
    }
}
