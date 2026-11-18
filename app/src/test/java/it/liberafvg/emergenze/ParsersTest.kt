package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.GuardiaMedica
import it.liberafvg.emergenze.data.Parsers
import it.liberafvg.emergenze.data.fixMojibake
import it.liberafvg.emergenze.util.TipoGiorno
import it.liberafvg.emergenze.util.distanceKm
import it.liberafvg.emergenze.util.easter
import it.liberafvg.emergenze.util.farmaciaStatus
import it.liberafvg.emergenze.util.guardiaAttiva
import it.liberafvg.emergenze.util.tipoGiorno
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Test sui campioni reali salvati il 18/11/2026 in src/test/resources/fixtures. */
class ParsersTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)

    @Test fun prontoSoccorso() {
        val d = Parsers.parsePs(fixture("tempiAttesaPs.json"))
        assertEquals(1794956420000L, d.updatedEpochMs)
        assertEquals(17, d.list.size)
        assertTrue(d.list.all { it.codes.size == 5 })
        assertTrue(d.list.all { it.lat != null && it.lon != null })
        val udine = d.list.first { it.name == "Pronto Soccorso Udine" }
        assertEquals("Udine", udine.comune)
        assertEquals(64, udine.totalPatients)
        assertEquals(listOf("Rosso", "Arancione", "Azzurro", "Verde", "Bianco"), udine.codes.map { it.name })
        assertTrue(udine.codes.all { it.waiting + it.inVisit <= it.total })
        val burlo = d.list.first { it.name == "Pronto Soccorso Burlo" }
        assertTrue(burlo.pediatric)
        assertEquals(11, burlo.codes[1].avgWaitMinutes)
        assertNotNull(d.list.first { it.name == "Pronto Soccorso Maggiore" }.info)
    }

    @Test fun farmacie() {
        val list = Parsers.parseFarmacie(fixture("farmacie_jbxd-m6xe.json"))
        assertEquals(417, list.size)
        assertTrue(list.count { it.lat != null } > 400)
        assertTrue(list.sumOf { it.fasce.size } > 1500)
        assertTrue(list.any { f -> f.fasce.any { it.turno } })
        assertFalse(list.any { (it.name + it.comune + it.address).contains('Ã') })
        // a mezzogiorno di mercoledì molte farmacie sono aperte; di notte quasi solo quelle di turno
        val noon = LocalDateTime.of(2026, 11, 18, 11, 0)
        val night = LocalDateTime.of(2026, 11, 18, 2, 0)
        assertTrue(list.count { farmaciaStatus(it, noon).open } > 200)
        val nightOpen = list.filter { farmaciaStatus(it, night).open }
        assertTrue(nightOpen.isNotEmpty())
        assertTrue(nightOpen.all { farmaciaStatus(it, night).turno })
        // etichetta: il turno notturno finisce alle 08:00 anche se la farmacia resta poi aperta
        val h24 = list.first { f -> f.fasce.any { it.turno && it.from.hour == 0 } && f.fasce.any { !it.turno && it.from == LocalDateTime.of(2026, 11, 18, 8, 0) } }
        val lbl = farmaciaStatus(h24, night).label
        assertTrue(lbl, lbl.startsWith("Di turno fino alle 08:00 · poi aperta"))
    }

    @Test fun guardie() {
        val list = Parsers.parseGuardie(fixture("guardie_my2j-r3t4.json"))
        assertEquals(35, list.size)
        assertTrue(list.all { it.phone == "116117" })
        val all = list.joinToString { listOf(it.distretto, it.presso, it.via, it.comune).joinToString() + it.comuniCompresi }
        assertFalse("mojibake residuo", all.contains('Ã'))
        assertTrue(all.contains("Unità") || all.contains("Comunità"))
        assertTrue(list.sumOf { it.comuniCompresi.size } > 50)
        // id stabili e univoci (servono per i preferiti)
        assertEquals(list.size, list.map { it.id }.distinct().size)
        assertEquals(list.map { it.id }, Parsers.parseGuardie(fixture("guardie_my2j-r3t4.json")).map { it.id })
    }

    @Test fun mojibake() {
        assertEquals("Unità", fixMojibake("UnitÃ\u00a0"))
        assertEquals("Chiarsò", fixMojibake("ChiarsÃ²"))
        assertEquals("l’ospedale", fixMojibake("lâ€™ospedale"))
        assertEquals("Già corretto", fixMojibake("Già corretto"))
        assertEquals("Casa della Comunità", fixMojibake("Casa della ComunitÃ"))
    }

    @Test fun guardiaOrari() {
        val g = GuardiaMedica("g", null, null, null, null, "X", "116117", 46.0, 13.0,
            "dalle 20 alle 8 del giorno dopo", "dalle 10 alle 8 del giorno dopo", "dalle 8 alle 8 del giorno dopo", emptyList())
        // mercoledì 18/11/2026
        assertEquals(TipoGiorno.FERIALE, tipoGiorno(LocalDate.of(2026, 11, 18)))
        assertEquals(false, guardiaAttiva(g, LocalDateTime.of(2026, 11, 18, 12, 0)))
        assertEquals(true, guardiaAttiva(g, LocalDateTime.of(2026, 11, 18, 21, 0)))
        assertEquals(true, guardiaAttiva(g, LocalDateTime.of(2026, 11, 19, 7, 59)))
        // sabato 21/11 (prefestivo) dalle 10
        assertEquals(TipoGiorno.PREFESTIVO, tipoGiorno(LocalDate.of(2026, 11, 21)))
        assertEquals(true, guardiaAttiva(g, LocalDateTime.of(2026, 11, 21, 11, 0)))
        assertEquals(false, guardiaAttiva(g, LocalDateTime.of(2026, 11, 21, 9, 0)))
        // domenica tutto il giorno; 8 dicembre festivo
        assertEquals(true, guardiaAttiva(g, LocalDateTime.of(2026, 11, 22, 15, 0)))
        assertEquals(TipoGiorno.FESTIVO, tipoGiorno(LocalDate.of(2026, 12, 8)))
        assertEquals(LocalDate.of(2027, 3, 28), easter(2027))
    }

    @Test fun distanza() {
        // Udine – Trieste ~ 58-60 km in linea d'aria
        val d = distanceKm(46.0711, 13.2346, 45.6495, 13.7768)
        assertTrue(d in 55.0..65.0)
    }

    @Test fun comuniDaiDati() {
        val farm = Parsers.parseFarmacie(fixture("farmacie_jbxd-m6xe.json"))
        val gm = Parsers.parseGuardie(fixture("guardie_my2j-r3t4.json"))
        val comuni = it.liberafvg.emergenze.ui.buildComuni(
            farm.map { Triple(it.comune, it.lat, it.lon) } + gm.map { Triple(it.comune, it.lat, it.lon) })
        assertTrue("comuni: ${comuni.size}", comuni.size > 120)
        val udine = comuni.first { it.name == "Udine" }
        assertTrue(distanceKm(udine.lat, udine.lon, 46.0711, 13.2346) < 3.0)
        assertEquals(comuni.size, comuni.map { it.name.lowercase() }.distinct().size)
    }
}
