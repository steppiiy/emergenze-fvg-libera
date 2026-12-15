package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.MimitParser
import it.liberafvg.emergenze.data.ProvinceCarburanti
import it.liberafvg.emergenze.data.ProvinceFarmacie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvinceCarburantiTest {
    @Test
    fun elencoCompletoPerRegione() {
        assertEquals(20, ProvinceCarburanti.REGIONI.size)
        assertEquals("Friuli Venezia Giulia", ProvinceCarburanti.REGIONI[0].nome)
        assertEquals("Veneto", ProvinceCarburanti.REGIONI[1].nome)
        assertEquals(107, ProvinceCarburanti.SIGLE_IT.size)
        assertTrue(ProvinceCarburanti.SIGLE_IT.containsAll(listOf("SU", "CA", "NU", "OR", "SS", "GO", "PN", "TS", "UD")))
        assertTrue("SI" in ProvinceCarburanti.SIGLE_IT) // Siena
        assertFalse(ProvinceCarburanti.SLOVENIA in ProvinceCarburanti.SIGLE_IT)
        // le farmacie restano FVG + Venezia
        assertEquals(setOf("PN", "UD", "GO", "TS", "VE"), ProvinceFarmacie.SIGLE_IT)
    }

    @Test
    fun selezionaTuttaLaRegione() {
        val veneto = ProvinceCarburanti.REGIONI[1]
        val dopo = ProvinceCarburanti.commutaRegione(setOf("PN", "SLO"), veneto)
        assertTrue(dopo.containsAll(listOf("PN", "SLO", "BL", "PD", "RO", "TV", "VE", "VI", "VR")))
        val tolta = ProvinceCarburanti.commutaRegione(dopo, veneto)
        assertEquals(setOf("PN", "SLO"), tolta)
    }

    @Test
    fun parseTieneSoloProvinceScelteERiallineaRigheConPipe() {
        val anag = """
            Estrazione del 2026-12-14
            idImpianto|Gestore|Bandiera|Tipo Impianto|Nome Impianto|Indirizzo|Comune|Provincia|Latitudine|Longitudine
            1|X|Agip|Stradale|PN1|Via A|Pordenone|PN|45.95|12.66
            2|X|Agip|Stradale|MI1|Via B|Milano|MI|45.46|9.19
            3|X|Q8|Stradale|NOME | sito|Via C|CAGLIARI|CA|39.22|9.11
            4|X|Q8|Stradale|SU1|Via D|Carbonia|SU|39.16|8.52
        """.trimIndent()
        val prezzi = """
            Estrazione del 2026-12-14
            idImpianto|descCarburante|prezzo|isSelf|dtComu
            1|Benzina|1.8|1|14/12/2026
            2|Benzina|1.7|1|14/12/2026
            3|Benzina|1.9|1|14/12/2026
        """.trimIndent()
        val soloMi = MimitParser.parseCsv(anag, prezzi, setOf("MI"))
        assertEquals(listOf("2"), soloMi.impianti.map { it.id })
        assertTrue(soloMi.impianti.single().prezzi.isNotEmpty())
        val sardegna = MimitParser.parseCsv(anag, prezzi, setOf("CA", "SU"))
        assertEquals(setOf("3", "4"), sardegna.impianti.map { it.id }.toSet())
        val nessuna = MimitParser.parseCsv(anag, prezzi, emptySet())
        assertTrue(nessuna.impianti.isEmpty())
    }

    @Test
    fun filtroMostraSoloProvinceScelte() {
        val anag = """
            idImpianto|Gestore|Bandiera|Tipo Impianto|Nome Impianto|Indirizzo|Comune|Provincia|Latitudine|Longitudine
            1|X|Agip|Stradale|PN1|Via A|Pordenone|PN|45.95|12.66
            2|X|Agip|Stradale|TV1|Via B|Treviso|TV|45.66|12.24
        """.trimIndent()
        val prezzi = """
            idImpianto|descCarburante|prezzo|isSelf|dtComu
            1|Benzina|1.8|1|14/12/2026
        """.trimIndent()
        val tutti = MimitParser.parseCsv(anag, prezzi, setOf("PN", "TV")).impianti
        val filtrati = ProvinceCarburanti.filtraImpianti(tutti, setOf("PN", "SLO"))
        assertEquals(listOf("1"), filtrati.map { it.id })
        assertEquals(setOf("TV", "SLO"), ProvinceCarburanti.parseScelte("tv,SLO,XX"))
    }
}
