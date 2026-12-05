package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Fascia
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.TipoSede
import it.liberafvg.emergenze.util.etichettaGiorno
import it.liberafvg.emergenze.util.orariSettimanaFarmacia
import it.liberafvg.emergenze.util.orariSettimanaGuardia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class OrariSettimanaTest {
    private fun farm(fasce: List<Fascia>, orari: OrariFarmacia = OrariFarmacia.COMPLETI) = Farmacia(
        id = "f1", name = "Test", company = null, comune = "Pordenone",
        address = "Via 1", phone = null, lat = 45.96, lon = 12.65, fasce = fasce, orari = orari,
    )

    @Test
    fun settimanaFarmaciaLunDomConTurnoEOggi() {
        val oggi = LocalDate.of(2026, 12, 5) // sabato
        val fasce = listOf(
            Fascia(LocalDateTime.of(2026, 12, 5, 8, 30), LocalDateTime.of(2026, 12, 5, 12, 30), false),
            Fascia(LocalDateTime.of(2026, 12, 5, 15, 0), LocalDateTime.of(2026, 12, 5, 19, 30), false),
            Fascia(LocalDateTime.of(2026, 12, 6, 8, 0), LocalDateTime.of(2026, 12, 6, 20, 0), true),
        )
        val righe = orariSettimanaFarmacia(farm(fasce), oggi)
        assertEquals(7, righe.size)
        assertEquals("Sab 5/12", righe.first().etichetta)
        assertTrue(righe.first().oggi)
        assertEquals("08:30–12:30 · 15:00–19:30", righe.first().testo)
        val dom = righe[1]
        assertEquals("Domani · Dom 6/12", dom.etichetta)
        assertFalse(dom.oggi)
        assertEquals("08:00–20:00 turno", dom.testo)
        assertEquals("—", righe.first { it.etichetta.startsWith("Ven") }.testo)
        assertEquals("Ven 11/12", righe.last().etichetta)
    }

    @Test
    fun farmaciaSoloTurniNonDiceChiusa() {
        val oggi = LocalDate.of(2026, 12, 7) // lunedì
        val fasce = listOf(
            Fascia(LocalDateTime.of(2026, 12, 9, 20, 0), LocalDateTime.of(2026, 12, 10, 8, 0), true),
        )
        val righe = orariSettimanaFarmacia(farm(fasce, OrariFarmacia.SOLO_TURNI), oggi)
        assertEquals("Nessun turno", righe.first { it.giorno == oggi }.testo)
        val mer = righe.first { it.giorno == LocalDate.of(2026, 12, 9) }
        assertTrue(mer.testo.contains("turno"))
        assertTrue(mer.testo.startsWith("20:00"))
        val gio = righe.first { it.giorno == LocalDate.of(2026, 12, 10) }
        assertTrue(gio.testo.contains("00:00–08:00") || gio.testo.contains("08:00"))
        assertTrue(gio.testo.contains("turno"))
    }

    @Test
    fun farmaciaSenzaOrariNessunaTabella() {
        assertTrue(orariSettimanaFarmacia(farm(emptyList(), OrariFarmacia.NESSUNO), LocalDate.of(2026, 12, 5)).isEmpty())
    }

    @Test
    fun settimanaGuardiaFerialePrefestivoFestivo() {
        val g = GuardiaMedica(
            id = "g1", azienda = null, distretto = null, via = "Via 1", presso = null,
            comune = "Pordenone", phone = "116117", lat = 45.96, lon = 12.65,
            feriale = "dalle 20 alle 8 del giorno dopo",
            prefestivo = "dalle 10 alle 8 del giorno dopo",
            festivo = "dalle 8 alle 8 del giorno dopo",
            comuniCompresi = emptyList(), tipo = TipoSede.CONTINUITA,
        )
        val oggi = LocalDate.of(2026, 12, 5) // sabato, prefestivo (domenica dopo)
        val righe = orariSettimanaGuardia(g, oggi)
        assertEquals(7, righe.size)
        val sab = righe.first { it.oggi }
        assertEquals("Sab 5/12", sab.etichetta)
        assertEquals("10:00–08:00", sab.testo)
        val dom = righe[1]
        assertEquals("Domani · Dom 6/12", dom.etichetta)
        assertEquals("08:00–08:00", dom.testo)
        val ven = righe.first { it.etichetta.startsWith("Ven") }
        assertEquals("20:00–08:00", ven.testo)
        assertEquals("Lun 30/11", etichettaGiorno(LocalDate.of(2026, 11, 30)))
    }
}
