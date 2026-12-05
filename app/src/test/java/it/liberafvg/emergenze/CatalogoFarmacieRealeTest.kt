package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Caricamento
import it.liberafvg.emergenze.data.CoppiaOrari
import it.liberafvg.emergenze.data.FarmacieCompatte
import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.Loaded
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.OsmOrariFarmacie
import it.liberafvg.emergenze.data.Parafarmacie
import it.liberafvg.emergenze.data.Repository
import it.liberafvg.emergenze.data.TipoEsercizio
import it.liberafvg.emergenze.util.FonteOrario
import it.liberafvg.emergenze.util.orariSettimanaFarmacia
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Prove con i dati veri: istantanee incluse nell'app (assets) e un export reale del dataset
 * FVG «Farmacie» del 5 dicembre 2026. Nessuna rete: è ciò che il telefono ha alla prima apertura.
 */
class CatalogoFarmacieRealeTest {
    private val province = setOf("PN", "UD", "GO", "TS", "VE")
    private val farmacieDiEsempio = setOf("934", "597", "933")
    private lateinit var base: File

    @Before
    fun setUp() {
        base = java.nio.file.Files.createTempDirectory("repo").toFile()
    }

    private fun repo() = Repository(File(base, "files"), File(base, "cache")) { File("src/main/assets", it).inputStream() }
    private fun dati() = File(base, "files/dati").apply { mkdirs() }

    private fun fixtureFvg(): String =
        javaClass.classLoader!!.getResource("fixtures/fvg_farmacie_20261205.json")!!.readText(Charsets.UTF_8)

    @Test
    fun primaAperturaSenzaCacheNeRete_mostraGiaFarmacieVenetoEParafarmacie() {
        val loc = repo().farmacieLocale(province)
        assertNotNull(loc)
        val tutte = loc!!.data
        assertTrue("Veneto: ${tutte.size}", tutte.count { it.tipo == TipoEsercizio.FARMACIA && it.provincia == "VE" } > 250)
        val para = tutte.filter { it.tipo == TipoEsercizio.PARAFARMACIA }
        assertEquals(152, para.size)
        assertEquals(mapOf("VE" to 67, "UD" to 28, "PN" to 21, "GO" to 13, "TS" to 23), para.groupingBy { it.provincia }.eachCount())
        // l'aggiornamento in sottofondo deve partire comunque (mancano i dati FVG)
        assertTrue(Caricamento.serveAggiornare(false, loc))
    }

    @Test
    fun aggiornamentoDallaZeroPuntoSei_conPreferitiVecchi_mostraTuttoIlCatalogo() {
        // stato lasciato da 0.6.0: FVG grezzo in cache, preferiti schema 1, cache compatta senza «+PF»
        val d = dati()
        File(d, "farmacie.json").writeText(fixtureFvg())
        val fvgPreferiti = JSONArray()
        for (id in listOf(1004, 999217, 999207, 999191, 999264).map { it.toString() }) fvgPreferiti.put(JSONObject().put("id", id).put("name", "Fav $id").put("provincia", "PN").put("lat", 45.9).put("lon", 12.8).put("orari", "COMPLETI"))
        File(d, "preferiti_farmacie.json").writeText(
            JSONObject().put("schema", 1).put("copertura", "PREFERITI").put("fetchedAt", 0).put("elenco", fvgPreferiti).toString(),
        )
        File(d, "farmacie_filtrate.json").writeText(
            JSONObject().put("schema", 1).put("copertura", "GO_PN_TS_UD_VE").put("fetchedAt", 1L).put("elenco", fvgPreferiti).toString(),
        )
        val r = repo()
        val loc = r.farmacieLocale(province)!!
        val tutte = loc.data
        assertTrue("catalogo completo, non solo preferiti: ${tutte.size}", tutte.size > 800)
        assertTrue(tutte.map { it.id }.containsAll((0 until fvgPreferiti.length()).map { fvgPreferiti.getJSONObject(it).getString("id") }))
        assertEquals(152, tutte.count { it.tipo == TipoEsercizio.PARAFARMACIA })
        assertTrue(tutte.count { it.provincia == "PN" && it.tipo == TipoEsercizio.FARMACIA } > 40)
    }

    @Test
    fun fonteRottaNonNascondeLeAltre() {
        val d = dati()
        File(d, "farmacie.json").writeText("{ non è json")
        File(d, "parafarmacie.json").writeText("[[[")
        File(d, "farmacie_veneto.json").writeText("rotto")
        File(d, "farmacie_filtrate.json").writeText("rotto")
        val loc = repo().farmacieLocale(province)
        assertNotNull(loc)
        assertEquals(152, loc!!.data.count { it.tipo == TipoEsercizio.PARAFARMACIA })
        assertTrue(loc.data.any { it.provincia == "VE" && it.tipo == TipoEsercizio.FARMACIA })
    }

    @Test
    fun oreDaOpenStreetMap_perFarmacieDiEsempio_unoSuTreHaLaSettimana() {
        File(dati(), "farmacie.json").writeText(fixtureFvg())
        val r = repo()
        val tutte = r.farmacieLocale(province)!!.data
        val extra = r.preparaOrariExtra(tutte)
        val conOsm = farmacieDiEsempio.filter { extra.osm.containsKey(it) }
        // OpenStreetMap ha l'orario settimanale solo per Mainardis (597); gli altri nodi non hanno opening_hours.
        assertEquals(listOf("597"), conOsm)
        val oggi = LocalDate.of(2026, 12, 5)
        val mainardis = tutte.first { it.id == "597" }
        val righe = orariSettimanaFarmacia(mainardis, oggi, extra.di("597"))
        assertEquals(7, righe.size)
        assertEquals("08:30–12:30", righe[0].testo) // sabato: orario ufficiale di oggi
        assertEquals(FonteOrario.PUBBLICATO, righe[0].fonte)
        assertEquals("Chiusa · abituale", righe[1].testo) // domenica
        // lunedì: l'orario invernale del sito ufficiale (08:30–19:00) vince sul tag OSM estivo (19:30)
        assertEquals("08:30–19:00 · abituale", righe[2].testo)
        assertTrue(righe.all { it.noto })
        // Beggiato: nessun dato ufficiale oggi, ma c'è l'orario settimanale curato dal sito ufficiale
        val beggiato = tutte.first { it.id == "934" }
        val riga = orariSettimanaFarmacia(beggiato, oggi, extra.di("934"))
        assertEquals("08:30–12:30 · 15:00–19:00 · abituale", riga[0].testo) // sabato
        assertEquals("Chiusa · abituale", riga[1].testo) // domenica
        assertTrue(riga.all { it.noto })
    }

    @Test
    fun orariPnCurati_conFonteUfficialeESenza() {
        File(dati(), "farmacie.json").writeText(fixtureFvg())
        val r = repo()
        val tutte = r.farmacieLocale(province)!!.data
        val extra = r.preparaOrariExtra(tutte)
        assertEquals(18, extra.pn.size)
        assertTrue(extra.pn.keys.containsAll(listOf("934", "889", "597", "672", "933")))
        assertFalse(extra.pn.containsKey("821")) // San Rocco: nessuna pagina ufficiale verificabile
        assertFalse(extra.pn.containsKey("389")) // Borin: sito irraggiungibile
        assertFalse(extra.pn.containsKey("382")) // Comunale San Vito: nessun orario ufficiale
        val oggi = LocalDate.of(2026, 12, 5)
        val bariani = orariSettimanaFarmacia(tutte.first { it.id == "672" }.copy(fasce = emptyList()), oggi, extra.di("672"))
        assertEquals("08:30–13:00 · 14:30–20:00 · abituale", bariani[0].testo) // sabato
        assertEquals("Chiusa · abituale", bariani[1].testo) // domenica
        val mer = bariani.first { it.giorno == LocalDate.of(2026, 12, 9) }
        assertEquals("Chiusa · abituale", mer.testo)
        val sr = extra.di("821")
        assertEquals(null, sr.curati)
        assertEquals(null, sr.osm)
        val sanRocco = orariSettimanaFarmacia(
            tutte.first { it.id == "821" }.copy(fasce = emptyList()),
            oggi,
            CoppiaOrari(null, sr.osm, sr.curati),
        )
        assertTrue(sanRocco.all { it.testo == "—" })
        val salute = orariSettimanaFarmacia(tutte.first { it.id == "933" }.copy(fasce = emptyList()), oggi, extra.di("933"))
        val ven = salute.first { it.giorno == LocalDate.of(2026, 12, 11) }
        assertEquals("15:30–19:30 · abituale", ven.testo) // venerdì mattina chiuso
    }

    @Test
    fun orariAbitualiImparatiRiempionoLaSettimanaConIlTempo() {
        val r = repo()
        val tutte = run {
            File(dati(), "farmacie.json").writeText(fixtureFvg())
            r.farmacieLocale(province)!!.data
        }
        r.preparaOrariExtra(tutte) // impara il sabato di Borin (389)
        val extra = r.preparaOrariExtra(tutte)
        assertEquals("08:30-12:30", extra.abituali["389"]?.get(6))
        val borin = tutte.first { it.id == "389" }
        // lo stesso sabato la settimana dopo, senza dato ufficiale: arriva dall'apprendimento
        val settimanaDopo = LocalDate.of(2026, 12, 12)
        val righe = orariSettimanaFarmacia(borin.copy(fasce = emptyList()), settimanaDopo, extra.di("389"))
        assertEquals("08:30–12:30 · abituale", righe[0].testo)
    }

    @Test
    fun avvisoDatiNonAggiornati_soloPerIDatiGiornalieri_nonPerLeSecondarie() {
        val r = repo()
        val fvgFresco = Loaded(listOf(farm("1", "PN", TipoEsercizio.FARMACIA)), System.currentTimeMillis(), false, null)
        val venetoAsset = Loaded(listOf(farm("2", "VE", TipoEsercizio.FARMACIA)), 0L, true, null)
        val paraAsset = Loaded(listOf(farm("pf:3", "PN", TipoEsercizio.PARAFARMACIA)), 0L, true, null)
        val m = r.fondeFarmacie(fvgFresco, venetoAsset, paraAsset, province)
        assertFalse("FVG fresco: niente avviso", m.stale)
        assertTrue("ma le fonti secondarie vanno ricontrollate", m.richiedeAggiornamento)
        assertTrue(Caricamento.serveAggiornare(false, m))
        assertEquals(3, m.data.size)
        // senza dati FVG: avviso, e l'errore dell'aggiornamento è raccontato
        val senza = r.fondeFarmacie(null, venetoAsset, paraAsset, province, "SocketTimeoutException")
        assertTrue(senza.stale)
        assertTrue(senza.error!!.contains("SocketTimeoutException"))
        // solo Venezia scelta: i dati FVG non contano
        val soloVe = r.fondeFarmacie(null, Loaded(listOf(farm("2", "VE", TipoEsercizio.FARMACIA)), 5L, false, null), null, setOf("VE"))
        assertFalse(soloVe.stale)
    }

    @Test
    fun asset_parafarmacieEOsm_sonoNellApkEleggibili() {
        val para = File("src/main/assets/${Parafarmacie.ASSET}")
        assertTrue(para.length() > 20_000)
        assertEquals(152, Parafarmacie.fromAssetOrCache(para.readText(), province).size)
        val osm = OsmOrariFarmacie.parse(File("src/main/assets/${OsmOrariFarmacie.ASSET}").readText())
        assertTrue(osm.punti.size > 300)
    }

    @Test
    fun senzaVenezia_nonCaricaAnagrafeNeTurniDelVeneto_soloProvinceScelte() {
        File(dati(), "farmacie.json").writeText(fixtureFvg())
        val r = repo()
        val loc = r.farmacieLocale(setOf("PN"))
        assertNotNull(loc)
        val tutte = loc!!.data
        assertTrue(tutte.isNotEmpty())
        assertTrue(tutte.all { it.provincia == "PN" })
        assertFalse(tutte.any { it.id.startsWith("ve:far:") })
        assertTrue(tutte.any { it.tipo == TipoEsercizio.FARMACIA })
        assertEquals(21, tutte.count { it.tipo == TipoEsercizio.PARAFARMACIA })
        val extra = r.preparaOrariExtra(tutte)
        // gli orari OSM si calcolano solo sul catalogo già filtrato
        assertTrue(extra.osm.keys.all { id -> tutte.any { it.id == id } })
    }

    @Test
    fun cacheCompattaVecchiaSchema1_conPreferitiRestaLeggibile() {
        val json = JSONObject().put("schema", 1).put("copertura", "PREFERITI").put("fetchedAt", 0).put(
            "elenco",
            JSONArray().put(JSONObject().put("id", "9").put("name", "X").put("provincia", "PN").put("orari", "NESSUNO")),
        ).toString()
        assertEquals(1, FarmacieCompatte.fromJson(json).third.size)
    }

    private fun farm(id: String, prov: String, tipo: TipoEsercizio) = Farmacia(
        id = id, name = "F$id", company = null, comune = "X", address = null, phone = null, lat = 45.9, lon = 12.8,
        fasce = emptyList(), orari = OrariFarmacia.NESSUNO, provincia = prov, tipo = tipo,
    )
}
