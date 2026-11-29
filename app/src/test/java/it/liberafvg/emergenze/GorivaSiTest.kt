package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.CarburanteVeicolo
import it.liberafvg.emergenze.data.FiltriCarburante
import it.liberafvg.emergenze.data.GorivaSi
import it.liberafvg.emergenze.data.MimitParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class GorivaSiTest {
    @Test
    fun parsePaginaEPrezzi() {
        val json = javaClass.classLoader!!.getResource("fixtures/goriva-search-sample.json")!!
            .readText(Charsets.UTF_8)
        val pag = GorivaSi.parsePagina(json)
        assertEquals(3, pag.impianti.size)
        assertNull(pag.next)
        val bovec = pag.impianti.first { it.nome.contains("BOVEC") }
        assertEquals("si:goriva:1986", bovec.id)
        assertTrue(bovec.inSlovenia)
        assertFalse(bovec.inFvg)
        assertFalse(bovec.inVeneto)
        assertEquals("Petrol", bovec.bandiera)
        assertEquals("SI", bovec.provincia)
        assertEquals("Slovenia", bovec.etichettaRegione)
        assertTrue(bovec.etichettaProvincia.startsWith("Slovenia"))
        assertNotNull(FiltriCarburante.prezzoDelVeicolo(bovec, CarburanteVeicolo.BENZINA))
        assertNotNull(FiltriCarburante.prezzoDelVeicolo(bovec, CarburanteVeicolo.DIESEL))
        assertTrue(FiltriCarburante.vende(bovec, CarburanteVeicolo.BENZINA))
        val rif = FiltriCarburante.prezzoRiferimento(
            bovec, CarburanteVeicolo.BENZINA, LocalDate.of(2026, 11, 29),
            area = 2, ibrido = false, residenteFvg = true,
        )
        assertNotNull(rif)
        assertFalse("Lo sconto FVG non si applica in Slovenia", rif!!.indicativo)
        assertEquals(rif.principale, FiltriCarburante.prezzoDelVeicolo(bovec, CarburanteVeicolo.BENZINA)!!.valore, 1e-6)
    }

    @Test
    fun istantaneaInclusaECache() {
        val json = File("src/main/assets/carburanti_slovenia.json").readText(Charsets.UTF_8)
        val data = MimitParser.fromJson(json)
        assertEquals(GorivaSi.FONTE, data.fonte)
        assertEquals(GorivaSi.COPERTURA, data.copertura)
        val list = GorivaSi.fromCache(data)!!
        assertEquals(111, list.size)
        assertTrue(list.all { it.inSlovenia && it.id.startsWith("si:goriva:") })
        assertEquals(list.size, list.map { it.id }.distinct().size)
        val unici = GorivaSi.unisci(list + list.take(3))
        assertEquals(111, unici.size)
        val cache = MimitParser.fromJson(MimitParser.toJson(GorivaSi.toCache(list)))
        assertEquals(111, cache.impianti.size)
        assertTrue(cache.impianti.first().inSlovenia)
    }
}
