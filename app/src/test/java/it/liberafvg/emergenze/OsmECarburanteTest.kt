package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.CarburanteVeicolo
import it.liberafvg.emergenze.data.FiltriCarburante
import it.liberafvg.emergenze.data.Impianto
import it.liberafvg.emergenze.data.MimitParser
import it.liberafvg.emergenze.data.OsmRicarica
import it.liberafvg.emergenze.data.PrezzoCarburante
import it.liberafvg.emergenze.data.Sconto
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class OsmECarburanteTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)

    private fun impianto(prezzi: List<PrezzoCarburante>) = Impianto(
        id = "1", gestore = null, bandiera = "ENI", tipo = "Stradale", nome = "Test",
        indirizzo = "Via 1", comune = "Pordenone", provincia = "PN",
        lat = 45.96, lon = 12.65, prezzi = prezzi,
    )

    @Test fun filtraSoloIlCarburanteDellUtente() {
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val esempio = data.impianti.first { it.id == "45712" }
        val sanVito = data.impianti.first { it.id == "47864" }
        assertTrue(FiltriCarburante.vende(esempio, CarburanteVeicolo.BENZINA))
        assertTrue(FiltriCarburante.vende(esempio, CarburanteVeicolo.DIESEL))
        assertFalse(FiltriCarburante.vende(esempio, CarburanteVeicolo.GPL))
        assertTrue(FiltriCarburante.vende(sanVito, CarburanteVeicolo.GPL))
        assertTrue(FiltriCarburante.vende(sanVito, CarburanteVeicolo.BENZINA))
        assertFalse(FiltriCarburante.vende(sanVito, CarburanteVeicolo.DIESEL))
        assertFalse(FiltriCarburante.vende(esempio, CarburanteVeicolo.ELETTRICA))
        assertFalse(FiltriCarburante.vende(esempio, CarburanteVeicolo.IDROGENO))
        val benzina = FiltriCarburante.prezzoDelVeicolo(esempio, CarburanteVeicolo.BENZINA)!!
        assertEquals(1.940, benzina.valore, 0.0001)
        assertEquals("self", benzina.modo)
        // solo servito: etichetta servito
        val soloServito = impianto(listOf(PrezzoCarburante("Benzina", null, 2.14, null)))
        val vis = FiltriCarburante.prezzoDelVeicolo(soloServito, CarburanteVeicolo.BENZINA)!!
        assertEquals(2.14, vis.valore, 0.0001)
        assertEquals("servito", vis.modo)
    }

    @Test fun ometteICarburantiMancanti() {
        val imp = impianto(listOf(
            PrezzoCarburante("Benzina", 1.9, 2.1, "oggi"),
            PrezzoCarburante("GPL", null, null, null),
            PrezzoCarburante("Metano", null, null, "x"),
        ))
        val presenti = FiltriCarburante.prezziPresenti(imp.prezzi)
        assertEquals(listOf("Benzina"), presenti.map { it.descrizione })
        assertNull(FiltriCarburante.prezzoDelVeicolo(imp, CarburanteVeicolo.GPL))
        assertNull(FiltriCarburante.prezzoDelVeicolo(imp, CarburanteVeicolo.METANO))
        assertFalse(presenti.any { it.descrizione.contains("non", true) })
    }

    @Test fun scontoSoloBenzinaEDiesel() {
        val d = LocalDate.of(2026, 11, 21)
        val visB = it.liberafvg.emergenze.data.PrezzoVisibile("Benzina", 1.94, "self")
        val visG = it.liberafvg.emergenze.data.PrezzoVisibile("Gasolio", 1.94, "self")
        val visGpl = it.liberafvg.emergenze.data.PrezzoVisibile("GPL", 0.85, "self")
        assertNotNull(FiltriCarburante.prezzoIndicativoVeicolo(visB, CarburanteVeicolo.BENZINA, d, 2, false))
        assertNotNull(FiltriCarburante.prezzoIndicativoVeicolo(visG, CarburanteVeicolo.DIESEL, d, 2, false))
        assertNull(FiltriCarburante.prezzoIndicativoVeicolo(visGpl, CarburanteVeicolo.GPL, d, 2, false))
        assertNull(FiltriCarburante.prezzoIndicativoVeicolo(visB, CarburanteVeicolo.ELETTRICA, d, 2, false))
        assertFalse(CarburanteVeicolo.GPL.haScontoRegionale)
        assertFalse(CarburanteVeicolo.METANO.haScontoRegionale)
        assertFalse(CarburanteVeicolo.IDROGENO.haScontoRegionale)
        assertTrue(CarburanteVeicolo.BENZINA.haScontoRegionale)
        assertNull(Sconto.prezzoIndicativo(0.85, "GPL", d, 2, false))
    }

    @Test fun parseOverpassEIstantanea() {
        val data = OsmRicarica.parse(fixture("overpass_sample.json"))
        assertEquals("2026-11-21", data.aggiornato)
        assertEquals(3, data.punti.size)
        val enel = data.punti.first { it.id == "node/111" }
        assertEquals("elettrica", enel.tipo)
        assertEquals("Enel X Pordenone", enel.nome)
        assertEquals("Enel X", enel.operatore)
        assertEquals("Via Roma 10, Pordenone", enel.indirizzo)
        assertTrue(enel.spine.any { it.contains("Type 2") && it.contains("22 kW") })
        assertEquals("22 kW", enel.potenza)
        assertTrue(enel.serve(CarburanteVeicolo.ELETTRICA))
        assertFalse(enel.serve(CarburanteVeicolo.IDROGENO))
        val way = data.punti.first { it.id == "way/222" }
        assertEquals(45.650, way.lat, 0.0001)
        assertTrue(way.spine.any { it.contains("CCS") })
        val h2 = data.punti.first { it.id == "node/333" }
        assertEquals("idrogeno", h2.tipo)
        assertTrue(h2.serve(CarburanteVeicolo.IDROGENO))
        val back = OsmRicarica.parse(OsmRicarica.toJson(data))
        assertEquals(data.aggiornato, back.aggiornato)
        assertEquals(data.punti.map { it.id }, back.punti.map { it.id })
        assertEquals(enel.spine, back.punti.first { it.id == "node/111" }.spine)
    }

    @Test fun parseIstantaneaInclusa() {
        val json = java.io.File("src/main/assets/osm_ricarica_fvg.json").takeIf { it.exists() }?.readText()
            ?: fixture("osm_ricarica_fvg.json")
        val data = OsmRicarica.parse(json)
        assertEquals("2026-11-22", data.aggiornato)
        assertEquals(1476, data.punti.size)
        assertTrue(data.punti.isNotEmpty())
        assertTrue(data.punti.all { it.tipo in setOf("elettrica", "idrogeno", "entrambi") })
        assertTrue(data.attribuzione.contains("OpenStreetMap"))
        // in questa istantanea non ci sono punti idrogeno, e va bene così
        assertEquals(0, data.punti.count { it.serve(CarburanteVeicolo.IDROGENO) })
        assertTrue(OsmRicarica.copreAreaAttuale(data))
    }

    @Test fun aggiornamentoUnaVoltaAlGiorno() {
        val d1 = LocalDate.of(2026, 12, 1)
        val d2 = LocalDate.of(2026, 12, 2)
        val d3 = LocalDate.of(2026, 12, 3)
        // prima apertura in assoluto
        assertTrue(OsmRicarica.deveAggiornare(null, d1))
        // stessa giornata (anche più tardi): niente
        assertFalse(OsmRicarica.deveAggiornare(d1, d1))
        // giorno saltato: una sola richiesta all'apertura successiva
        assertTrue(OsmRicarica.deveAggiornare(d1, d3))
        assertFalse(OsmRicarica.deveAggiornare(d3, d3))
        // il giorno dopo
        assertTrue(OsmRicarica.deveAggiornare(d1, d2))
        // cache vecchia solo FVG: si ritenta anche nello stesso giorno
        assertTrue(OsmRicarica.deveAggiornare(d1, d1, cacheCopreArea = false))
        assertFalse(OsmRicarica.deveAggiornare(d1, d1, cacheCopreArea = true))
    }

    @Test fun queryOverpassCopreFvgEVenetoSenzaPosizione() {
        val q = OsmRicarica.QUERY_OVERPASS
        assertTrue(q.contains("IT-36"))
        assertTrue(q.contains("IT-34"))
        assertTrue(q.contains("area.fvg"))
        assertTrue(q.contains("area.veneto"))
        assertFalse(q.contains("user"))
        assertFalse(q.contains("around:"))
    }
}
