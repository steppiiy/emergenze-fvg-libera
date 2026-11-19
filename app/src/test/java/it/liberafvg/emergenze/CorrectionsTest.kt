package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.ColorCode
import it.liberafvg.emergenze.data.Corrections
import it.liberafvg.emergenze.data.Parsers
import it.liberafvg.emergenze.data.ProntoSoccorso
import it.liberafvg.emergenze.data.TipoSede
import it.liberafvg.emergenze.util.formatAttesa
import it.liberafvg.emergenze.util.guardiaAttiva
import it.liberafvg.emergenze.util.psAttesaMediaMinuti
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

class CorrectionsTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)
    private val corrections = File("src/main/assets/corrections.json").readText(Charsets.UTF_8)

    @Test fun correzioniGuardieAsfo() {
        val raw = Parsers.parseGuardie(fixture("guardie_my2j-r3t4.json"))
        val sv0 = raw.single { it.comune == "San Vito al Tagliamento" }
        assertTrue(sv0.presso!!.contains("Hospice"))
        val out = Corrections.applyGuardie(raw, corrections)
        assertEquals(raw.size + 2, out.size)

        val sv = out.single { it.id == sv0.id } // stesso id: i preferiti restano
        assertEquals("Via della Bontà 2", sv.via)
        assertTrue(sv.presso!!.startsWith("Casa della Comunità"))
        assertEquals(45.910915, sv.lat!!, 1e-6)
        assertEquals(TipoSede.CONTINUITA, sv.tipo)
        assertTrue(sv.nota!!.contains("116117"))
        assertEquals("https://asfo.sanita.fvg.it/it/avvisi/2026_04_29-00.html", sv.correzione!!.url)
        assertEquals(sv0.feriale, sv.feriale) // orari non toccati

        val sp = out.single { it.comune == "Spilimbergo" && it.tipo == TipoSede.CONTINUITA }
        assertEquals("Via R. Sanzio 1", sp.via)

        val amb = out.filter { it.tipo == TipoSede.AMBULATORIO }
        assertEquals(setOf("San Vito al Tagliamento", "Spilimbergo"), amb.map { it.comune }.toSet())
        assertTrue(amb.all { it.phone == null && it.lat != null && it.correzione != null })
        // ambulatorio diurno: attivo alle 10 di un martedì, non alle 22
        assertEquals(true, guardiaAttiva(amb[0], LocalDateTime.of(2026, 11, 17, 10, 0)))
        assertEquals(false, guardiaAttiva(amb[0], LocalDateTime.of(2026, 11, 17, 22, 0)))
        // ids unici
        assertEquals(out.size, out.map { it.id }.toSet().size)
        // applicare due volte non duplica
        assertEquals(out.size, Corrections.applyGuardie(out, corrections).size)
    }

    @Test fun correzioneIgnorataSeSedeGiaAggiornata() {
        val raw = Parsers.parseGuardie(fixture("guardie_my2j-r3t4.json"))
            .map { if (it.comune == "San Vito al Tagliamento") it.copy(presso = "Casa della Comunità") else it }
        val out = Corrections.applyGuardie(raw, corrections)
        assertEquals("Casa della Comunità", out.first { it.comune == "San Vito al Tagliamento" && it.tipo == TipoSede.CONTINUITA }.presso)
        assertEquals(raw, Corrections.applyGuardie(raw, null))
        assertEquals(raw, Corrections.applyGuardie(raw, "non json"))
    }

    @Test fun attesaMediaPs() {
        fun cc(w: Int, v: Int, avg: String) = ColorCode("x", "fff", 1, w + v, v, w, avg)
        fun ps(vararg c: ColorCode) = ProntoSoccorso(1, "PS", "", "", null, null, null, null, null, null, c.sumOf { it.total }, c.toList())
        assertNull(psAttesaMediaMinuti(ps(cc(0, 0, "00:00"), cc(0, 0, "01:00"))))
        // (3*40 + 1*60) / 4 = 45; il codice senza pazienti è ignorato
        assertEquals(45, psAttesaMediaMinuti(ps(cc(2, 1, "00:40"), cc(1, 0, "01:00"), cc(0, 0, "05:00"))))
        assertEquals("circa 45 minuti", formatAttesa(45))
        assertEquals("circa 1 ora e 5 minuti", formatAttesa(63))
        assertEquals("circa 2 ore", formatAttesa(119))
        assertEquals("circa 5 minuti", formatAttesa(1))
        // dati reali: San Vito 18/11 01:10
        val sv = Parsers.parsePs(fixture("tempiAttesaPs_20261118_0110.json")).list.single { it.id == 68693L }
        assertNotNull(psAttesaMediaMinuti(sv))
    }
}
