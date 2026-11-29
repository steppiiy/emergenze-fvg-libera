package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.CrashLog
import it.liberafvg.emergenze.data.VenetoFarmacie
import it.liberafvg.emergenze.ui.MapPoint
import it.liberafvg.emergenze.ui.MarkerLimite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FarmacieLeggereTest {
    @Test
    fun cacheVecchiaSenzaCoperturaSiScarta() {
        assertFalse(VenetoFarmacie.cacheAmmessa("""{"fonte":"x","farmacie":[]}"""))
        assertFalse(VenetoFarmacie.cacheAmmessa("""{"copertura":"VENETO","farmacie":[]}"""))
        assertTrue(VenetoFarmacie.cacheAmmessa("""{"copertura":"VE","farmacie":[]}"""))
        assertFalse(VenetoFarmacie.cacheAmmessa("""{"copertura":"VE_TV","farmacie":[]}"""))
        assertFalse(VenetoFarmacie.cacheAmmessa(""))
    }

    @Test
    fun fromCacheJsonScartaLeAltreProvince() {
        val json = """{"copertura":"VE","farmacie":[
            {"id":"1","name":"A","comune":"Treviso","provincia":"TV","lat":45.6,"lon":12.2},
            {"id":"2","name":"B","comune":"Venezia","provincia":"VE","lat":45.4,"lon":12.3},
            {"id":"3","name":"C","comune":"Verona","provincia":"VR","lat":45.4,"lon":11.0}
        ]}"""
        val list = VenetoFarmacie.fromCacheJson(json)
        assertEquals(setOf("VE"), list.map { it.provincia }.toSet())
        assertEquals(1, list.size)
    }

    @Test
    fun mappaNonCreaTroppiSegnaposto() {
        val punti = (1..200).map { i ->
            MapPoint("id$i", 45.0, 12.0, "F$i", 0xFF000000.toInt(), star = i <= 3)
        }
        val scelti = MarkerLimite.scegli(punti, selezionato = "id50", max = 10)
        assertEquals(10, scelti.size)
        assertTrue(scelti.any { it.id == "id50" })
        assertEquals(3, scelti.count { it.star })
        assertEquals(10, MarkerLimite.scegli(punti.take(10), null).size)
    }

    @Test
    fun registroCrashRestaInChiaro() {
        val testo = CrashLog.formatta(
            "main",
            RuntimeException("prova"),
            ZonedDateTime.of(2026, 11, 24, 13, 45, 0, 0, ZoneId.of("Europe/Rome")),
            "0.4.1-debug",
        )
        assertTrue(testo.contains("Utilità FVG 0.4.1-debug"))
        assertTrue(testo.contains("24/11/2026 13:45:00"))
        assertTrue(testo.contains("thread: main"))
        assertTrue(testo.contains("RuntimeException: prova"))
    }
}
