package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Impianto
import it.liberafvg.emergenze.data.OsmPunto
import it.liberafvg.emergenze.data.PrezzoCarburante
import it.liberafvg.emergenze.data.ProvinceFarmacie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvinceInteresseTest {
    private fun impianto(id: String, provincia: String, nazione: String = "IT") = Impianto(
        id = id,
        gestore = null,
        bandiera = "X",
        tipo = null,
        nome = id,
        indirizzo = "",
        comune = "",
        provincia = provincia,
        lat = 0.0,
        lon = 0.0,
        prezzi = listOf(PrezzoCarburante("Benzina", 1.8, null, null)),
        nazione = nazione,
    )

    @Test
    fun sloveniaNellaSceltaEMigrazioneDalloSchema1() {
        assertTrue("SI" in ProvinceFarmacie.SIGLE)
        assertEquals(setOf("PN", "SI", "VE"), ProvinceFarmacie.parseScelte("pn, VE, SI, TV"))
        assertEquals(setOf("PN", "SI"), ProvinceFarmacie.applicaSchema(setOf("PN"), 1))
        assertEquals(setOf("PN"), ProvinceFarmacie.applicaSchema(setOf("PN"), 2))
        assertEquals("PN_VE", ProvinceFarmacie.copertura(setOf("VE", "PN", "SI")))
        assertTrue(ProvinceFarmacie.vuoleSlovenia(setOf("PN", "SI")))
        assertFalse(ProvinceFarmacie.vuoleSlovenia(setOf("PN", "VE")))
    }

    @Test
    fun filtroImpiantiMantienePreferitiFuoriDallaSelezioneELaSlovenia() {
        val pn = impianto("it:1", "PN")
        val ud = impianto("it:2", "UD")
        val ve = impianto("it:3", "VE")
        val si = impianto("si:goriva:1", "SI", "SI")
        val tutte = listOf(pn, ud, ve, si)

        val soloPnConSi = ProvinceFarmacie.filtraImpianti(tutte, setOf("PN", "SI"))
        assertEquals(setOf("it:1", "si:goriva:1"), soloPnConSi.map { it.id }.toSet())

        val conPreferitoVe = ProvinceFarmacie.filtraImpianti(tutte, setOf("PN"), preferiti = setOf("it:3"))
        assertEquals(setOf("it:1", "it:3"), conPreferitoVe.map { it.id }.toSet())
        assertTrue(conPreferitoVe.none { it.inSlovenia })

        val soloSi = ProvinceFarmacie.filtraImpianti(tutte, setOf("SI"), preferiti = setOf("it:2"))
        assertEquals(setOf("it:2", "si:goriva:1"), soloSi.map { it.id }.toSet())
    }

    @Test
    fun filtroOsmPerRettangoloEPreferiti() {
        fun p(id: String, lat: Double, lon: Double) = OsmPunto(
            id, "elettrica", id, null, null, lat, lon, null, emptyList(), null, null,
        )
        val esempio = p("osm:esempio", 45.956, 12.661) // Pordenone, PN
        val trieste = p("osm:ts", 45.65, 13.77)
        val verona = p("osm:vr", 45.44, 10.99)
        val list = listOf(esempio, trieste, verona)
        val pn = ProvinceFarmacie.filtraOsm(list, setOf("PN"))
        assertEquals(listOf("osm:esempio"), pn.map { it.id })
        val conFav = ProvinceFarmacie.filtraOsm(list, setOf("PN"), preferiti = setOf("osm:vr"))
        assertEquals(setOf("osm:esempio", "osm:vr"), conFav.map { it.id }.toSet())
        assertTrue(ProvinceFarmacie.inBbox(45.956, 12.661, "PN"))
        assertFalse(ProvinceFarmacie.inBbox(45.44, 10.99, "PN"))
    }
}
