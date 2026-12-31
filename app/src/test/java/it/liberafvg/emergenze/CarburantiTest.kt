package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.CachePolicy
import it.liberafvg.emergenze.data.CarburanteVeicolo
import it.liberafvg.emergenze.data.FiltriCarburante
import it.liberafvg.emergenze.data.MimitParser
import it.liberafvg.emergenze.data.Sconto
import it.liberafvg.emergenze.data.Settings
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CarburantiTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/$name")!!.readText(Charsets.UTF_8)

    @Test fun parseCsvFiltraFvgEVeneto() {
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        assertEquals("2026-11-21", data.estrazione)
        assertEquals("mimit", data.fonte)
        assertEquals(listOf("45712", "47864", "88888", "77777", "66666"), data.impianti.map { it.id })
        assertTrue(data.impianti.none { it.provincia == "MI" || it.comune.contains("MILANO", true) })
        assertEquals(5, data.impianti.size)
        val esempio = data.impianti.first { it.id == "45712" }
        val porto = data.impianti.first { it.id == "88888" }
        val verona = data.impianti.first { it.id == "77777" }
        val tolle = data.impianti.first { it.id == "66666" }
        assertTrue(esempio.inFvg)
        assertFalse(esempio.inVeneto)
        assertTrue(porto.inVeneto)
        assertFalse(porto.inFvg)
        assertEquals("VE", porto.provincia)
        assertEquals("VR", verona.provincia)
        assertEquals("RO", tolle.provincia)
        assertTrue(tolle.lat < 45.0) // sarebbe stato scartato dal vecchio filtro FVG
        assertTrue(verona.lon < 12.0)
        assertEquals("Provincia VE (Veneto)", porto.etichettaProvincia)
        assertEquals("Provincia PN (Friuli Venezia Giulia)", esempio.etichettaProvincia)
        assertTrue(MimitParser.isProvinciaCarburanti("TV"))
        assertTrue(MimitParser.isProvinciaVeneto("Venezia"))
        assertFalse(MimitParser.isProvinciaFvg("VE"))
        assertEquals("VE", MimitParser.siglaDaIstat("027042"))
        assertEquals("VR", MimitParser.siglaDaIstat("023091"))
    }

    @Test fun parseCsvPrezziSelfServitoEDataPiuRecente() {
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val esempio = data.impianti.first { it.id == "45712" }
        assertEquals("ENI", esempio.bandiera)
        assertEquals("PN", esempio.provincia)
        assertTrue(esempio.titolo.contains("ENI"))
        val benzina = esempio.prezzi.first { it.descrizione.equals("Benzina", true) }
        assertEquals(1.940, benzina.self!!, 0.0001)
        assertEquals(2.140, benzina.servito!!, 0.0001)
        val gasolio = esempio.prezzi.first { it.descrizione.equals("Gasolio", true) }
        assertEquals(2.200, gasolio.self!!, 0.0001)
        // il servito più recente è quello del 21/11 (2.390), non quello del 19/11 (2.400)
        assertEquals(2.390, gasolio.servito!!, 0.0001)
        val sanVito = data.impianti.first { it.id == "47864" }
        assertEquals(0.850, sanVito.prezzi.first { it.descrizione == "GPL" }.self!!, 0.0001)
        assertNull(sanVito.prezzi.first { it.descrizione == "GPL" }.servito)
    }

    @Test fun parseCsvJsonRoundtrip() {
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val back = MimitParser.fromJson(MimitParser.toJson(data))
        assertEquals(data.estrazione, back.estrazione)
        assertEquals(data.impianti.size, back.impianti.size)
        assertEquals(data.impianti[0].id, back.impianti[0].id)
        assertEquals(data.impianti[0].prezzi, back.impianti[0].prezzi)
        assertEquals(CachePolicy.CARBURANTI_SCHEMA, back.cacheSchema)
        assertEquals(CachePolicy.CARBURANTI_COPERTURA, back.copertura)
        assertFalse(back.parziale)
        assertTrue(CachePolicy.carburantiCacheCompleta(back))
    }

    @Test fun parseCruscotto() {
        val (estr, list) = MimitParser.parseCruscotto(fixture("cruscotto_pordenone.json"), "Pordenone", "PN")
        assertEquals("2026-11-21", estr)
        assertEquals(1, list.size)
        val i = list[0]
        assertEquals("45712", i.id)
        assertEquals("Pordenone", i.comune)
        val b = i.prezzi.first { it.descrizione == "Benzina" }
        assertEquals(1.94, b.self!!, 0.0001)
        assertEquals(2.14, b.servito!!, 0.0001)
    }

    @Test fun confrontaDateItaliane() {
        assertTrue(MimitParser.confrontaData("21/11/2026 08:00:00", "19/11/2026 08:00:00") > 0)
        assertTrue(MimitParser.confrontaData("01/12/2026 00:00:00", "21/11/2026 23:00:00") > 0)
        assertEquals(0, MimitParser.confrontaData("2026-11-21", "21/11/2026"))
        assertTrue(MimitParser.confrontaData(null, "21/11/2026") < 0)
    }

    @Test fun comuniVersoArea() {
        val comuni = Sconto.parseComuni(fixture("comuni_aree.json"))
        assertTrue(comuni.size >= 215)
        assertEquals(2, Sconto.trova(comuni, "Pordenone")!!.area)
        assertEquals(2, Sconto.trova(comuni, "093033")!!.area)
        assertEquals(2, Sconto.trova(comuni, "San Vito al Tagliamento")!!.area)
        assertEquals(0, Sconto.trova(comuni, "Trieste")!!.area)
        assertEquals(0, Sconto.trova(comuni, "Duino-Aurisina")!!.area)
        assertEquals(0, Sconto.trova(comuni, "Duino Aurisina")!!.area) // alias
        assertEquals(1, Sconto.trova(comuni, "Tolmezzo")!!.area)
        assertEquals(1, Sconto.trova(comuni, "Aviano")!!.area)
        assertEquals(2, Sconto.trova(comuni, "Udine")!!.area)
        assertEquals(2, Sconto.trova(comuni, "Santa Maria la Longa")!!.area)
        assertEquals(2, Sconto.trova(comuni, "San Maria La Longa")!!.area) // alias portale
        assertNull(Sconto.trova(comuni, "Milano"))
    }

    @Test fun importiDgr1400() {
        val data = LocalDate.of(2026, 11, 21)
        val z2 = Sconto.importiInVigore(data, 2, false)!!
        assertEquals(0.22, z2.benzina, 0.0)
        assertEquals(0.16, z2.gasolio, 0.0)
        assertEquals(0.0, z2.ibridoExtra, 0.0)
        val z2h = Sconto.importiInVigore(data, 2, true)!!
        assertEquals(0.05, z2h.ibridoExtra, 0.0)
        val z1 = Sconto.importiInVigore(data, 1, false)!!
        assertEquals(0.29, z1.benzina, 0.0)
        assertEquals(0.20, z1.gasolio, 0.0)
        val z0 = Sconto.importiInVigore(data, 0, false)!!
        assertEquals(0.39, z0.benzina, 0.0)
        assertEquals(0.30, z0.gasolio, 0.0)
        assertNotNull(Sconto.importiInVigore(LocalDate.of(2026, 12, 31), 2, false))
        // ultimo giorno ancora valido
        assertNotNull(Sconto.importiInVigore(LocalDate.of(2027, 1, 31), 2, false))
        // dopo la scadenza non si applicano più le vecchie cifre
        assertNull(Sconto.importiInVigore(LocalDate.of(2027, 2, 1), 2, false))
        assertNull(Sconto.prezzoIndicativo(1.94, "Benzina", LocalDate.of(2027, 2, 1), 2, false))
    }

    @Test fun importiConfermatiGennaio2027() {
        val attesi = mapOf(
            0 to (0.39 to 0.30),
            1 to (0.29 to 0.20),
            2 to (0.22 to 0.16),
        )
        for (giorno in 1..31) {
            val d = LocalDate.of(2027, 1, giorno)
            assertNull(Sconto.avvisoScadenza(d))
            for ((area, valori) in attesi) {
                for (ibrido in listOf(false, true)) {
                    val imp = Sconto.importiInVigore(d, area, ibrido)!!
                    val extra = if (ibrido) 0.05 else 0.0
                    assertEquals(valori.first, imp.benzina, 0.0)
                    assertEquals(valori.second, imp.gasolio, 0.0)
                    assertEquals(extra, imp.ibridoExtra, 0.0)
                    assertEquals(LocalDate.of(2027, 1, 31), imp.validiFinoAl)
                    assertTrue(imp.fonte.contains("29/12/2026"))
                    assertTrue(imp.fonte.contains("31/01/2027"))
                    assertEquals(2.0 - valori.first - extra, Sconto.prezzoIndicativo(2.0, "Benzina", d, area, ibrido)!!, 0.0001)
                    assertEquals(2.0 - valori.second - extra, Sconto.prezzoIndicativo(2.0, "Gasolio", d, area, ibrido)!!, 0.0001)
                }
            }
        }
        assertNull(Sconto.avvisoScadenza(LocalDate.of(2026, 12, 31)))
        val scaduto = LocalDate.of(2027, 2, 1)
        val avviso = Sconto.avvisoScadenza(scaduto)!!
        assertTrue(avviso.contains("importi scaduti il 31/01/2027, verifica aggiornamenti"))
        for (area in 0..2) {
            assertNull(Sconto.importiInVigore(scaduto, area, true))
            assertNull(Sconto.prezzoIndicativo(2.0, "Gasolio", scaduto, area, true))
        }
    }

    @Test fun prezzoIndicativoConSconto() {
        val d = LocalDate.of(2026, 11, 21)
        assertEquals(1.720, Sconto.prezzoIndicativo(1.940, "Benzina", d, 2, false)!!, 0.0001)
        assertEquals(1.780, Sconto.prezzoIndicativo(1.940, "Gasolio", d, 2, false)!!, 0.0001)
        assertEquals(1.670, Sconto.prezzoIndicativo(1.940, "Benzina", d, 2, true)!!, 0.0001)
        assertEquals(1.550, Sconto.prezzoIndicativo(1.940, "Benzina", d, 0, false)!!, 0.0001)
        assertNull(Sconto.prezzoIndicativo(0.850, "GPL", d, 2, false))
        assertNull(Sconto.prezzoIndicativo(1.100, "Metano", d, 2, true))
        assertNull(Sconto.prezzoIndicativo(1.940, "Blue Super", d, 2, false))
    }

    @Test fun cacheFreschezzaGiornaliera() {
        val now = 1_700_000_000_000L
        assertTrue(CachePolicy.isFresh(now - 1000, now))
        assertTrue(CachePolicy.isFresh(now - (CachePolicy.GIORNO_MS - 1), now))
        assertFalse(CachePolicy.isFresh(now - CachePolicy.GIORNO_MS, now))
        assertFalse(CachePolicy.isFresh(now - CachePolicy.GIORNO_MS - 1, now))
        assertFalse(CachePolicy.isFresh(0, now))
        assertFalse(CachePolicy.isFresh(now + 10_000, now)) // nel futuro
        assertFalse(CachePolicy.isFresh(now - 1000, now, ttlMs = 500))
    }

    @Test fun cacheInvalidaSeSchemaOCoperturaNonCorrispondono() {
        val now = 1_700_000_000_000L
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        assertTrue(data.impianti.any { it.inFvg } && data.impianti.any { it.inVeneto })
        assertTrue(CachePolicy.carburantiCacheCompleta(data))
        assertTrue(CachePolicy.carburantiUsaCacheFresca(data, now - 3_600_000L, now))

        // cache 0.2.1: JSON senza schema, solo FVG, scaricata da poche ore
        val soloFvg = data.copy(
            impianti = data.impianti.filter { it.inFvg },
            cacheSchema = 0,
            copertura = null,
            parziale = false,
        )
        val jsonVecchio = org.json.JSONObject(MimitParser.toJson(soloFvg)).apply {
            remove("cacheSchema")
            remove("copertura")
            remove("parziale")
        }.toString()
        val letto = MimitParser.fromJson(jsonVecchio)
        assertEquals(0, letto.cacheSchema)
        assertNull(letto.copertura)
        assertFalse(letto.parziale)
        assertTrue(letto.impianti.all { it.inFvg })
        assertFalse(CachePolicy.carburantiCacheCompleta(letto))
        assertFalse(CachePolicy.carburantiUsaCacheFresca(letto, now - 3_600_000L, now))

        // schema o copertura precedenti
        assertFalse(CachePolicy.carburantiCacheCompleta(data.copy(cacheSchema = 1)))
        assertFalse(CachePolicy.carburantiCacheCompleta(data.copy(copertura = "FVG")))
        assertFalse(CachePolicy.carburantiUsaCacheFresca(data.copy(cacheSchema = 1), now - 1000, now))
    }

    @Test fun cacheParzialeCruscottoSiRitentaSenzaAspettare24Ore() {
        val now = 1_700_000_000_000L
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val parziale = data.copy(
            fonte = "cruscotto",
            impianti = data.impianti.filter { it.inFvg },
            copertura = "FVG",
            parziale = true,
        )
        assertTrue(parziale.parziale)
        assertFalse(CachePolicy.carburantiCacheCompleta(parziale))
        assertFalse(CachePolicy.carburantiUsaCacheFresca(parziale, now - 1000, now))
        // anche se il JSON vecchio aveva solo fonte=cruscotto, senza flag parziale
        val json = org.json.JSONObject(MimitParser.toJson(data)).apply {
            put("fonte", "cruscotto")
            remove("parziale")
        }.toString()
        val letto = MimitParser.fromJson(json)
        assertTrue(letto.parziale)
        assertFalse(CachePolicy.carburantiCacheCompleta(letto))
    }

    @Test fun nienteScontoSuImpiantiVeneti() {
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val d = LocalDate.of(2026, 11, 21)
        val esempio = data.impianti.first { it.id == "45712" }
        val porto = data.impianti.first { it.id == "88888" }
        val visEsempio = FiltriCarburante.prezzoDelVeicolo(esempio, CarburanteVeicolo.BENZINA)!!
        val visPorto = FiltriCarburante.prezzoDelVeicolo(porto, CarburanteVeicolo.BENZINA)!!
        assertNotNull(
            FiltriCarburante.prezzoIndicativoVeicolo(visEsempio, CarburanteVeicolo.BENZINA, d, 2, false, stazioneInFvg = true, residenteFvg = true),
        )
        assertNull(
            FiltriCarburante.prezzoIndicativoVeicolo(visPorto, CarburanteVeicolo.BENZINA, d, 2, false, stazioneInFvg = porto.inFvg, residenteFvg = true),
        )
        val rifVeneto = FiltriCarburante.prezzoRiferimento(porto, CarburanteVeicolo.BENZINA, d, 2, false, residenteFvg = true)!!
        assertEquals(1.899, rifVeneto.principale, 0.0001)
        assertNull(rifVeneto.senzaSconto)
        assertFalse(rifVeneto.indicativo)
    }

    @Test fun nienteScontoSeNonRisiedeInFvg() {
        assertEquals("NON_FVG", Settings.ISTAT_NON_FVG)
        val data = MimitParser.parseCsv(fixture("mimit_anagrafica.csv"), fixture("mimit_prezzi.csv"))
        val d = LocalDate.of(2026, 11, 21)
        val esempio = data.impianti.first { it.id == "45712" }
        val vis = FiltriCarburante.prezzoDelVeicolo(esempio, CarburanteVeicolo.BENZINA)!!
        assertNull(
            FiltriCarburante.prezzoIndicativoVeicolo(vis, CarburanteVeicolo.BENZINA, d, 2, false, stazioneInFvg = true, residenteFvg = false),
        )
        val rif = FiltriCarburante.prezzoRiferimento(esempio, CarburanteVeicolo.BENZINA, d, 2, false, residenteFvg = false)!!
        assertEquals(1.940, rif.principale, 0.0001)
        assertNull(rif.senzaSconto)
        assertFalse(rif.indicativo)
        val rifFvg = FiltriCarburante.prezzoRiferimento(esempio, CarburanteVeicolo.BENZINA, d, 2, false, residenteFvg = true)!!
        assertEquals(1.720, rifFvg.principale, 0.0001)
        assertEquals(1.940, rifFvg.senzaSconto!!, 0.0001)
        assertTrue(rifFvg.indicativo)
    }
}
