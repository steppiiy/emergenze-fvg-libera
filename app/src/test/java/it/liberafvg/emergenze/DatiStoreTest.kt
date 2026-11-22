package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Caricamento
import it.liberafvg.emergenze.data.DatiStore
import it.liberafvg.emergenze.data.Loaded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DatiStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun migraCopiaIFileEPreservaLaData() {
        val da = tmp.newFolder("cache", "dati")
        val a = tmp.newFolder("files", "dati")
        val src = File(da, "ps.json").apply { writeText("{\"ok\":true}") }
        val mtime = System.currentTimeMillis() - 3_600_000L
        assertTrue(src.setLastModified(mtime))
        DatiStore.migra(da, a)
        val dest = File(a, "ps.json")
        assertTrue(dest.exists())
        assertEquals("{\"ok\":true}", dest.readText())
        assertEquals(mtime, dest.lastModified())
        assertFalse(src.exists())
        assertFalse(da.exists())
    }

    @Test
    fun migraNonSovrascriveUnFileGiaPresente() {
        val da = tmp.newFolder("cache2", "dati")
        val a = tmp.newFolder("files2", "dati")
        File(da, "ps.json").writeText("vecchio")
        File(a, "ps.json").writeText("nuovo")
        DatiStore.migra(da, a)
        assertEquals("nuovo", File(a, "ps.json").readText())
        assertFalse(File(da, "ps.json").exists())
    }

    @Test
    fun apriMigraDaCacheDirAFilesDir() {
        val files = tmp.newFolder("files3")
        val cache = tmp.newFolder("cache3")
        File(cache, "dati").apply { mkdirs(); File(this, "farmacie.json").writeText("[]") }
        val dir = DatiStore.apri(files, cache)
        assertEquals(File(files, "dati").canonicalPath, dir.canonicalPath)
        assertTrue(File(dir, "farmacie.json").exists())
        assertEquals("[]", File(dir, "farmacie.json").readText())
        assertFalse(File(cache, "dati").exists())
    }

    @Test
    fun leggiRiconosceCacheScadutaEAssente() {
        val f = tmp.newFile("ps.json")
        f.writeText("ciao")
        val now = 1_000_000L
        f.setLastModified(now - 100)
        val fresca = DatiStore.leggi(f, ttlMs = 1_000, now = now) { it }
        assertNotNull(fresca)
        assertEquals("ciao", fresca!!.data)
        assertFalse(fresca.stale)
        val scaduta = DatiStore.leggi(f, ttlMs = 50, now = now) { it }
        assertNotNull(scaduta)
        assertTrue(scaduta!!.stale)
        assertNull(DatiStore.leggi(File(tmp.root, "manca.json"), 1_000, now) { it })
        f.writeText("non json")
        assertNull(DatiStore.leggi(f, 1_000, now) { throw IllegalStateException("boom") })
    }

    @Test
    fun farmacieVenetoUsaAssetSeMancaLaCache() {
        val cache = File(tmp.root, "farmacie_veneto.json")
        val asset = "{\"farmacie\":[]}"
        val daAsset = DatiStore.jsonFarmacieVenetoLocale(cache, asset)
        assertNotNull(daAsset)
        assertEquals(asset, daAsset!!.first)
        assertTrue(daAsset.second)
        cache.writeText("{\"farmacie\":[1]}")
        val daCache = DatiStore.jsonFarmacieVenetoLocale(cache, asset)
        assertEquals("{\"farmacie\":[1]}", daCache!!.first)
        assertFalse(daCache.second)
        assertNull(DatiStore.jsonFarmacieVenetoLocale(File(tmp.root, "no.json"), null))
    }

    @Test
    fun testiCaricamentoLista() {
        assertTrue(Caricamento.attesaIniziale(loading = true, haDati = false))
        assertFalse(Caricamento.attesaIniziale(loading = true, haDati = true))
        assertFalse(Caricamento.attesaIniziale(loading = false, haDati = false))
        assertTrue(Caricamento.inAggiornamento(loading = true, haDati = true))
        assertFalse(Caricamento.inAggiornamento(loading = true, haDati = false))
        assertTrue(Caricamento.serveAggiornare(false, null))
        assertTrue(Caricamento.serveAggiornare(false, Loaded("x", 1L, stale = true, error = null)))
        assertFalse(Caricamento.serveAggiornare(false, Loaded("x", 1L, stale = false, error = null)))
        assertTrue(Caricamento.serveAggiornare(true, Loaded("x", 1L, stale = false, error = null)))
    }
}
