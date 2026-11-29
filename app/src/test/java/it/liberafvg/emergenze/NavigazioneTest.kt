package it.liberafvg.emergenze

import it.liberafvg.emergenze.ui.AzioneIndietro
import it.liberafvg.emergenze.ui.Navigazione
import it.liberafvg.emergenze.ui.StatoNavigazione
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigazioneTest {
    @Test
    fun dallaHomeSiEsce() {
        assertEquals(AzioneIndietro.ESCI, Navigazione.indietro(StatoNavigazione(home = true)))
    }

    @Test
    fun impostazioniPrimaDelSottoSchermoPoiChiude() {
        assertEquals(
            AzioneIndietro.CHIUDI_IMPOSTAZIONI_SOTTO,
            Navigazione.indietro(StatoNavigazione(settings = true, settingsSotto = true, home = false, area = "distributori")),
        )
        assertEquals(
            AzioneIndietro.CHIUDI_IMPOSTAZIONI,
            Navigazione.indietro(StatoNavigazione(settings = true, home = false, area = "distributori")),
        )
        assertEquals(
            AzioneIndietro.CHIUDI_IMPOSTAZIONI,
            Navigazione.indietro(StatoNavigazione(settings = true, home = true)),
        )
    }

    @Test
    fun overlayPrimaDellaSchermata() {
        val base = StatoNavigazione(area = "distributori", tabDistributoriMappa = true)
        assertEquals(AzioneIndietro.CHIUDI_SELETTORE_LUOGO, Navigazione.indietro(base.copy(selettoreLuogo = true)))
        assertEquals(AzioneIndietro.CHIUDI_DETTAGLI, Navigazione.indietro(base.copy(dettagli = true)))
        assertEquals(AzioneIndietro.CHIUDI_SCHEDA_MAPPA, Navigazione.indietro(base.copy(schedaMappa = true)))
        assertEquals(AzioneIndietro.VAI_ALLA_LISTA_DISTRIBUTORI, Navigazione.indietro(base))
    }

    @Test
    fun distributoriListaEQrTornanoAllaHome() {
        assertEquals(AzioneIndietro.VAI_ALLA_HOME, Navigazione.indietro(StatoNavigazione(area = "distributori")))
        assertEquals(AzioneIndietro.VAI_ALLA_HOME, Navigazione.indietro(StatoNavigazione(area = "qr")))
        assertEquals(
            AzioneIndietro.CHIUDI_QR_SCHERMO,
            Navigazione.indietro(StatoNavigazione(area = "qr", qrSchermoIntero = true)),
        )
    }

    @Test
    fun sanitaSottoSezionePoiHome() {
        val farm = StatoNavigazione(area = "sanita", tabSanitaNonPrincipale = true)
        assertEquals(AzioneIndietro.CHIUDI_GESTIONE_PREFERITI, Navigazione.indietro(farm.copy(gestionePreferiti = true)))
        assertEquals(AzioneIndietro.VAI_AL_TAB_SANITA_PRINCIPALE, Navigazione.indietro(farm))
        assertEquals(AzioneIndietro.VAI_ALLA_HOME, Navigazione.indietro(StatoNavigazione(area = "sanita")))
    }

    @Test
    fun onboardingTornaAllaHomeSenzaCompletare() {
        assertEquals(
            AzioneIndietro.VAI_ALLA_HOME,
            Navigazione.indietro(StatoNavigazione(area = "sanita", onboardingSanita = true)),
        )
        assertEquals(
            AzioneIndietro.VAI_ALLA_HOME,
            Navigazione.indietro(StatoNavigazione(area = "distributori", onboardingCarburanti = true)),
        )
    }
}
