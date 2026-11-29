package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.FarmacieCompatte
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.Parsers
import it.liberafvg.emergenze.data.ProvinceFarmacie
import it.liberafvg.emergenze.data.Sconto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class FarmacieVelociTest {
    @Test
    fun preferitiCompattiSiLeggonoSenzaRianalizzareIlDatasetGrezzo() {
        val grezzo = File("src/test/resources/fixtures/farmacie_jbxd-m6xe.json").readText(Charsets.UTF_8)
        val t0 = System.nanoTime()
        val tutte = Parsers.parseFarmacie(grezzo)
        val parseGrezzoMs = (System.nanoTime() - t0) / 1e6
        assertTrue(tutte.size > 100)

        val preferiti = tutte.take(5)
        val json = FarmacieCompatte.toJson(preferiti, FarmacieCompatte.COPERTURA_PREFERITI, fetchedAt = 1L)
        val t1 = System.nanoTime()
        val (cop, fetched, letti) = FarmacieCompatte.fromJson(json)
        val snapMs = (System.nanoTime() - t1) / 1e6
        assertEquals(FarmacieCompatte.COPERTURA_PREFERITI, cop)
        assertEquals(1L, fetched)
        assertEquals(preferiti.map { it.id }, letti.map { it.id })
        assertEquals(preferiti.first().name, letti.first().name)
        assertEquals(preferiti.first().address, letti.first().address)
        assertEquals(preferiti.first().fasce, letti.first().fasce)
        assertTrue("I preferiti si devono leggere in ben meno di 300 ms (era ${snapMs} ms)", snapMs < 20.0)

        val coperture = "GO_PN_TS_UD"
        val filtrate = tutte.filter { it.comune in setOf("Trieste", "Pordenone", "Udine", "Gorizia") }
        val compatto = FarmacieCompatte.toJson(filtrate, coperture, 123L)
        val t2 = System.nanoTime()
        val riletto = FarmacieCompatte.fromJsonSeCopertura(compatto, coperture)
        val compactMs = (System.nanoTime() - t2) / 1e6
        assertEquals(filtrate.size, riletto!!.second.size)
        assertNull(FarmacieCompatte.fromJsonSeCopertura(compatto, "VE"))

        val allineati = FarmacieCompatte.allineaPreferiti(
            ids = setOf(preferiti[0].id, "manca"),
            tutte = filtrate,
            precedenti = preferiti,
        )
        assertEquals(listOf(preferiti[0].id), allineati.map { it.id })

        System.out.println(
            "TIMING farmacie (JVM, non telefono): parse grezzo FVG ${"%.1f".format(parseGrezzoMs)} ms " +
                "(${tutte.size} schede, ${grezzo.length} byte); " +
                "istantanea ${preferiti.size} preferiti ${"%.2f".format(snapMs)} ms; " +
                "cache compatta ${filtrate.size} schede ${"%.2f".format(compactMs)} ms.",
        )
    }

    @Test
    fun filtroProvinceFvgEVenezia() {
        val comuni = Sconto.parseComuni(File("src/main/assets/comuni_aree.json").readText(Charsets.UTF_8))
        val mappa = ProvinceFarmacie.mappaComuniFvg(comuni)
        assertEquals("PN", ProvinceFarmacie.siglaDi("Pordenone", mappa))
        assertEquals("PN", ProvinceFarmacie.siglaDi("pordenone", mappa))
        assertEquals("UD", ProvinceFarmacie.siglaDi("Buja", mappa))
        assertEquals("GO", ProvinceFarmacie.siglaDi("Doberdò del Lago", mappa))
        assertEquals("TS", ProvinceFarmacie.siglaDi("Trieste", mappa))
        assertEquals("UD", ProvinceFarmacie.siglaDi("Terzo di Aquileia", mappa))

        val grezzo = File("src/test/resources/fixtures/farmacie_jbxd-m6xe.json").readText(Charsets.UTF_8)
        val tutte = Parsers.parseFarmacie(grezzo).map { ProvinceFarmacie.assegna(it, mappa) }
        val pn = ProvinceFarmacie.filtra(tutte, setOf("PN"))
        assertTrue(pn.isNotEmpty())
        assertTrue(pn.all { it.provincia == "PN" })
        val nessunaTv = ProvinceFarmacie.filtra(tutte, setOf("TV"))
        assertTrue(nessunaTv.isEmpty())
        assertEquals("GO_PN_VE", ProvinceFarmacie.copertura(setOf("VE", "pn", "GO")))
        assertEquals(setOf("PN", "VE"), ProvinceFarmacie.parseScelte("pn, VE, TV"))
        assertNull(ProvinceFarmacie.parseScelte(""))
        assertEquals(OrariFarmacia.COMPLETI, tutte.first().orari)
    }
}
