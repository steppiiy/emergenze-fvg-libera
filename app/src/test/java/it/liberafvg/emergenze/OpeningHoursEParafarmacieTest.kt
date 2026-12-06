package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.CoppiaOrari
import it.liberafvg.emergenze.data.OrariManuali
import it.liberafvg.emergenze.data.OrariPn
import it.liberafvg.emergenze.data.Fascia
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.OsmOrariFarmacie
import it.liberafvg.emergenze.data.Parafarmacie
import it.liberafvg.emergenze.data.TipoEsercizio
import it.liberafvg.emergenze.util.FonteOrario
import it.liberafvg.emergenze.util.farmaciaStatus
import it.liberafvg.emergenze.util.OpeningHours
import it.liberafvg.emergenze.util.orariSettimanaFarmacia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class OpeningHoursEParafarmacieTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)

    @Test
    fun interpreteOrariOsmComuni() {
        val sab = LocalDate.of(2026, 12, 5)
        val lun = LocalDate.of(2026, 12, 7)
        val dom = LocalDate.of(2026, 12, 6)
        val moSa = OpeningHours.perGiorno("Mo-Sa 08:30-19:30", sab)!!
        assertEquals(listOf(t(8, 30) to t(19, 30)), moSa.map { it.from to it.to })
        assertTrue(OpeningHours.perGiorno("Mo-Sa 08:30-19:30", dom)!!.isEmpty())
        val split = OpeningHours.perGiorno("Mo-Fr 08:30-12:30,15:30-19:30; Sa 08:30-12:30", lun)!!
        assertEquals(2, split.size)
        assertEquals("08:30–12:30 · 15:30–19:30", OpeningHours.formatta(split))
        val sabato = OpeningHours.perGiorno("Mo-Fr 08:30-12:30,15:30-19:30; Sa 08:30-12:30", sab)!!
        assertEquals("08:30–12:30", OpeningHours.formatta(sabato))
        val due = OpeningHours.perGiorno("Mo-Sa 08:30-12:30, Mo-Fr 15:30-19:30", lun)!!
        assertEquals("08:30–12:30 · 15:30–19:30", OpeningHours.formatta(due))
        assertEquals("08:30–12:30", OpeningHours.formatta(OpeningHours.perGiorno("Mo-Sa 08:30-12:30, Mo-Fr 15:30-19:30", sab)!!))
        assertTrue(OpeningHours.perGiorno("Mo-Sa 08:30-13:00,16:00-19:30; Su,PH off", dom)!!.isEmpty())
        val sempre = OpeningHours.perGiorno("Mo-Su,PH 09:00-12:30,16:30-20:00", sab)!!
        assertEquals(2, sempre.size)
        assertEquals(1, OpeningHours.perGiorno("24/7", sab)!!.size)
    }

    @Test
    fun orariPubblicatiVincentiSugliAbituali() {
        val oggi = LocalDate.of(2026, 12, 5)
        val f = Farmacia(
            id = "1", name = "Test", company = null, comune = "Pordenone", address = null, phone = null,
            lat = 45.96, lon = 12.65,
            fasce = listOf(Fascia(LocalDateTime.of(2026, 12, 5, 8, 30), LocalDateTime.of(2026, 12, 5, 12, 30), false)),
            orari = OrariFarmacia.COMPLETI, provincia = "PN",
        )
        val extra = CoppiaOrari(
            abituali = mapOf(6 to "08:00-20:00"),
            osm = "Mo-Sa 09:00-13:00",
        )
        val righe = orariSettimanaFarmacia(f, oggi, extra)
        assertEquals("08:30–12:30", righe.first().testo)
        assertEquals(FonteOrario.PUBBLICATO, righe.first().fonte)
        val lun = righe.first { it.giorno == LocalDate.of(2026, 12, 7) }
        assertTrue(lun.testo.contains("abituale"))
        assertEquals(FonteOrario.ABITUALE, lun.fonte)
    }

    @Test
    fun orariPnCuratiVincentiSuOsmMaNonSuiPubblicati() {
        val oggi = LocalDate.of(2026, 12, 5)
        val f = Farmacia(
            id = "672", name = "Bariani", company = null, comune = "Cordovado", address = null, phone = null,
            lat = 45.95, lon = 12.72,
            fasce = listOf(Fascia(LocalDateTime.of(2026, 12, 5, 8, 30), LocalDateTime.of(2026, 12, 5, 13, 0), false)),
            orari = OrariFarmacia.COMPLETI, provincia = "PN",
        )
        val extra = CoppiaOrari(
            abituali = null,
            osm = "Mo-Sa 09:00-13:00",
            curati = "Mo,Tu,Th,Fr,Sa 08:30-13:00,14:30-20:00; We,Su off",
        )
        val righe = orariSettimanaFarmacia(f, oggi, extra)
        assertEquals("08:30–13:00", righe.first().testo)
        assertEquals(FonteOrario.PUBBLICATO, righe.first().fonte)
        val lun = righe.first { it.giorno == LocalDate.of(2026, 12, 7) }
        assertEquals("08:30–13:00 · 14:30–20:00 · abituale", lun.testo)
        val mer = righe.first { it.giorno == LocalDate.of(2026, 12, 9) }
        assertEquals("Chiusa · abituale", mer.testo)
        val asset = java.io.File("src/main/assets/" + OrariPn.ASSET).readText()
        val m = OrariPn.parse(asset)
        assertEquals(18, m.size)
        assertEquals("Mo-Sa 08:30-12:30,15:00-19:00; Su off", m["934"])
        assertFalse(m.containsKey("821"))
    }

    @Test
    fun orariManualiVincentiSuPnEOsmMaNonSuiPubblicati() {
        val oggi = LocalDate.of(2026, 12, 5) // sabato
        val f = Farmacia(
            id = "821", name = "San Rocco", company = null, comune = "San Vito", address = null, phone = null,
            lat = 45.91, lon = 12.86,
            fasce = listOf(Fascia(LocalDateTime.of(2026, 12, 5, 8, 30), LocalDateTime.of(2026, 12, 5, 12, 30), false)),
            orari = OrariFarmacia.COMPLETI, provincia = "PN",
        )
        val extra = CoppiaOrari(
            abituali = mapOf(6 to "08:00-20:00"),
            osm = "Mo-Sa 09:00-13:00",
            curati = "Mo-Sa 08:30-12:30,15:00-19:00; Su off",
            manuali = mapOf(
                1 to "08:30-12:30,15:00-19:00",
                2 to "08:30-12:30,15:00-19:00",
                3 to "08:30-12:30,15:00-19:00",
                4 to "08:30-12:30,15:00-19:00",
                5 to "08:30-12:30,15:00-19:00",
                6 to "08:30-12:30",
                7 to "",
            ),
        )
        val righe = orariSettimanaFarmacia(f, oggi, extra)
        assertEquals("08:30–12:30", righe.first().testo)
        assertEquals(FonteOrario.PUBBLICATO, righe.first().fonte)
        val lun = righe.first { it.giorno == LocalDate.of(2026, 12, 7) }
        assertEquals("08:30–12:30 · 15:00–19:00 · tuo orario", lun.testo)
        assertEquals(FonteOrario.MANUALE, lun.fonte)
        val dom = righe.first { it.giorno == LocalDate.of(2026, 12, 6) }
        assertEquals("Chiusa · tuo orario", dom.testo)
        // senza fascia ufficiale, lo stato usa l'orario inserito
        val chiusa = f.copy(fasce = emptyList(), orari = OrariFarmacia.NESSUNO)
        val sabMattina = farmaciaStatus(chiusa, LocalDateTime.of(2026, 12, 5, 10, 0), extra)
        assertTrue(sabMattina.open)
        assertTrue(sabMattina.label.contains("tuo orario"))
        val sabPomeriggio = farmaciaStatus(chiusa, LocalDateTime.of(2026, 12, 5, 16, 0), extra)
        assertFalse(sabPomeriggio.open)
        val lunMattina = farmaciaStatus(chiusa, LocalDateTime.of(2026, 12, 7, 10, 0), extra)
        assertTrue(lunMattina.open)
    }

    @Test
    fun orariManualiFileSiRileggeDopoAverScritto() {
        val dir = kotlin.io.path.createTempDirectory("orari-man").toFile()
        val file = File(dir, OrariManuali.FILE)
        val giorni = (1..7).associateWith { if (it == 7) "" else "08:30-12:30,15:00-19:00" }
        OrariManuali.scrivi(file, mapOf("821" to giorni))
        val letti = OrariManuali.leggi(file)
        assertEquals(giorni, letti["821"])
        assertEquals("", OrariManuali.formatGiorno(true, listOf("08:30" to "12:30")))
        assertEquals("08:30-12:30,15:00-19:00", OrariManuali.formatGiorno(false, listOf("8:30" to "12:30", "15:00" to "19:00")))
    }

    @Test
    fun parseParafarmacieSoloProvinceAttive() {
        val oggi = LocalDate.of(2026, 12, 5)
        val list = Parafarmacie.parseCsv(fixture("parafarmacie_sample.csv"), setOf("PN", "UD", "GO", "TS", "VE"), oggi)
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { it.tipo == TipoEsercizio.PARAFARMACIA })
        assertTrue(list.all { it.provincia in setOf("PN", "UD", "GO", "TS", "VE") })
        assertTrue(list.all { it.id.startsWith("pf:") })
        assertFalse(list.any { it.fasce.isNotEmpty() })
    }

    @Test
    fun scopriUrlParafarmacieDalCatalogo() {
        val html = """<a href="/sites/default/files/opendata/FRM_PFARMA_7_20261204.csv">CSV</a>
            <a href="/sites/default/files/opendata/FRM_PFARMA_7_20261101.csv">old</a>"""
        assertEquals(
            "https://www.dati.salute.gov.it/sites/default/files/opendata/FRM_PFARMA_7_20261204.csv",
            Parafarmacie.scopriUrlCsv(html),
        )
    }

    @Test
    fun abbinamentoOsmEntroOttantaMetri() {
        val archivio = OsmOrariFarmacie.Archivio(
            "2026-12-05",
            listOf(
                OsmOrariFarmacie.Punto(45.96, 12.65, "Mo-Fr 08:30-12:30", false, "Alla Salute"),
                OsmOrariFarmacie.Punto(45.97, 12.66, "Mo-Sa 09:00-19:00", true, "Erboristeria"),
            ),
        )
        val farm = OsmOrariFarmacie.abbinamento(45.9602, 12.6501, false, archivio)
        assertEquals("Mo-Fr 08:30-12:30", farm?.openingHours)
        val lontano = OsmOrariFarmacie.abbinamento(45.90, 12.90, false, archivio)
        assertEquals(null, lontano)
    }

    private fun t(h: Int, m: Int) = LocalTime.of(h, m)
}
