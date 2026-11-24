package it.liberafvg.emergenze

import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.VenetoFarmacie
import it.liberafvg.emergenze.data.VenetoGuardie
import it.liberafvg.emergenze.data.VenetoPs
import it.liberafvg.emergenze.util.farmaciaStatus
import it.liberafvg.emergenze.util.guardiaAttiva
import it.liberafvg.emergenze.util.psAttesaMediaMinuti
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class VenetoSanitaTest {
    private fun fixture(name: String) =
        javaClass.classLoader!!.getResource("fixtures/veneto/$name")!!.readText(Charsets.UTF_8)

    @Test fun psUlss4PagineEConteggi() {
        val p1 = VenetoPs.parsePagina(fixture("ps-ulss-504.html"), 504)
        assertEquals(Triple(6, 1, 5), VenetoPs.parsePaginazione(fixture("ps-ulss-504.html")))
        assertEquals(6, p1.totale)
        assertEquals(5, p1.elenco.size)
        assertEquals(2, VenetoPs.pagineNecessarie(p1))

        val p2 = VenetoPs.parsePagina(fixture("ps-ulss-504-p2.html"), 504)
        assertEquals(1, p2.elenco.size)
        assertEquals("Punto Primo Intervento Bibione", p2.elenco.single().name)

        val tutti = (p1.elenco + p2.elenco).distinctBy { it.id }
        assertEquals(6, tutti.size)
        assertTrue(tutti.all { it.regione == "VENETO" && !it.pubblicaMinuti })
        assertTrue(tutti.all { it.codes.map { c -> c.name } == listOf("Rosso", "Arancione", "Giallo", "Verde", "Bianco") })
        assertTrue(tutti.all { it.codes.all { c -> c.avgWait.isEmpty() } })
        assertTrue(tutti.all { it.lat != null && it.lon != null })
        assertTrue(tutti.all { psAttesaMediaMinuti(it) == null })

        val sandonà = tutti.single { it.name.contains("San Don") }
        assertEquals(listOf(0, 0, 0, 1, 1), sandonà.codes.map { it.waiting })
        assertEquals(listOf(0, 3, 0, 0, 3), sandonà.codes.map { it.inVisit })
        assertEquals("San Donà di Piave", sandonà.comune)
        assertEquals("ve:ps:504:pronto-soccorso-san-dona-di-piave", sandonà.id)
        assertFalse(sandonà.ppi)
        assertFalse(sandonà.stagionale)

        val caorle = tutti.single { it.name.contains("Caorle") }
        val cavallino = tutti.single { it.name.contains("Cavallino") }
        val bibione = tutti.single { it.name.contains("Bibione") }
        assertTrue(caorle.ppi && caorle.stagionale)
        assertTrue(cavallino.ppi && cavallino.stagionale)
        assertTrue(bibione.ppi && bibione.stagionale)
        assertEquals(45.6008748, caorle.lat!!, 1e-6)
        assertEquals(12.8814772, caorle.lon!!, 1e-6)
        assertNotNull(p1.aggiornatoMs)
    }

    @Test fun psUlss2EStagionali() {
        val p1 = VenetoPs.parsePagina(fixture("ps-ulss-502.html"), 502)
        assertEquals(6, p1.totale)
        assertEquals(5, p1.elenco.size)
        assertTrue(p1.elenco.any { it.name.contains("Treviso") })
        assertTrue(p1.elenco.any { it.name.contains("Oderzo") })
        assertTrue(p1.elenco.any { it.name.contains("Conegliano") })
        assertFalse(p1.elenco.any { it.name.contains("Montebelluna", true) }) // è in pagina 2, non nel campione
        assertTrue(VenetoPs.isStagionale("Punto Primo Intervento Malcesine"))
        assertTrue(VenetoPs.isStagionale("PPI Auronzo"))
        assertTrue(VenetoPs.isStagionale("Punto di primo intervento Lonigo"))
        assertFalse(VenetoPs.isStagionale("Pronto Soccorso Treviso"))
        assertEquals("Caorle", VenetoPs.comuneDaIndirizzo("Riva dei Bragozzi, 138, Caorle, 30021, VE"))
        assertEquals(
            "https://salute.regione.veneto.it/servizi/situazione-nei-pronto-soccorso?p_p_id=PRONTOSOCCORSO_WAR_portalprontosoccorso_INSTANCE_o0QZ&p_p_lifecycle=1&p_p_state=normal&p_p_mode=view&p_p_col_id=column-1&p_p_col_count=1&ulss=504&page=2",
            VenetoPs.urlPagina(504, 2),
        )
    }

    @Test fun farmacieCsvECatalogo() {
        val url = VenetoFarmacie.scopriUrlCsv(fixture("catalogo-farmacie.html"))
        assertEquals("https://www.dati.salute.gov.it/sites/default/files/opendata/FRM_FARMA_5_20261122.csv", url)
        val list = VenetoFarmacie.parseCsv(fixture("farmacie-ministero-sample.csv"), LocalDate.of(2026, 11, 22))
        assertEquals(setOf("ve:far:4748", "ve:far:4751", "ve:far:19512", "ve:far:8801"), list.map { it.id }.toSet())
        assertTrue(list.all { it.regione == "VENETO" && it.orari == OrariFarmacia.NESSUNO })
        assertTrue(list.all { it.provincia in setOf("VE", "TV") })
        assertTrue(list.none { it.provincia == "BL" || it.id.endsWith("4282") })
        val sandonà = list.single { it.id.endsWith("4748") }
        assertEquals("VE", sandonà.provincia)
        assertNotNull(sandonà.lat)
        val treviso = list.single { it.id.endsWith("8801") }
        assertEquals("TV", treviso.provincia)
        assertEquals("Treviso", treviso.comune)
        val noco = list.single { it.id.endsWith("19512") }
        assertNull(noco.lat)
        assertNull(noco.lon)
        val json = VenetoFarmacie.toCacheJson(list, "FRM_FARMA_5_20261122.csv")
        assertTrue(VenetoFarmacie.cacheAmmessa(json.take(256)))
        val back = VenetoFarmacie.fromCacheJson(json)
        assertEquals(list.map { it.id }.toSet(), back.map { it.id }.toSet())
    }

    @Test fun turniVeneziaAbbinamento() {
        val href = VenetoFarmacie.hrefExportJson(
            """<a href="/farmacie-di-turno.html?task=export&amp;date=2026-11-20&amp;type=json&amp;abc=1">JSON</a>""",
        )
        assertTrue(href!!, href.contains("task=export") && href.contains("type=json") && href.startsWith("https://"))

        val fasce24 = VenetoFarmacie.parseFasceTurno("24 ore su 24 (8.45-8.45)", LocalDate.of(2026, 11, 20))
        assertEquals(1, fasce24.size)
        assertEquals(LocalDateTime.of(2026, 11, 20, 8, 45), fasce24[0].from)
        assertEquals(LocalDateTime.of(2026, 11, 21, 8, 45), fasce24[0].to)
        assertTrue(fasce24[0].turno)
        val spezzato = VenetoFarmacie.parseFasceTurno(" 8.45-12.30/15.30-19.00 ", LocalDate.of(2026, 11, 20))
        assertEquals(2, spezzato.size)
        assertEquals(LocalDateTime.of(2026, 11, 20, 15, 30), spezzato[1].from)

        val anag = VenetoFarmacie.fromCacheJson(fixture("farmacie-ve.json"))
        assertEquals(276, anag.size)
        val turni = VenetoFarmacie.parseTurni(fixture("venezia-turni.json"))
        assertEquals(120, turni.shifts.size)
        assertEquals(LocalDate.of(2026, 11, 20), turni.from)
        val farmacie = VenetoFarmacie.applicaTurni(anag, turni)
        val conTurno = farmacie.filter { it.fasce.isNotEmpty() }
        val farmacieTurno = turni.shifts.map { it.name }.distinct()
        assertTrue("farmacie con turno abbinate: ${conTurno.size} su ${farmacieTurno.size}", conTurno.size >= 40)
        assertTrue(conTurno.all { it.orari == OrariFarmacia.SOLO_TURNI })
        val veSenzaFasce = farmacie.filter { it.provincia == "VE" && it.fasce.isEmpty() }
        assertTrue(veSenzaFasce.all { it.orari == OrariFarmacia.SOLO_TURNI })

        val dueMarchi = turni.shifts.first { it.name.contains("due San Marchi", true) }
        val match = VenetoFarmacie.abbina(dueMarchi, anag)
        assertNotNull(match)
        assertTrue(match!!.name, match.name.contains("Marchi", true))
        assertEquals("VE", match.provincia)
    }

    @Test fun farmaciaStatusNonInganna() {
        val senza = Farmacia("ve:far:1", "Farmacia X", null, "Treviso", "Via Roma 1", null, 45.7, 12.2, emptyList(), OrariFarmacia.NESSUNO, "TV", "VENETO")
        val s = farmaciaStatus(senza, LocalDateTime.of(2026, 11, 22, 11, 0))
        assertFalse(s.conosciuti)
        assertFalse(s.open)
        assertFalse(s.label.contains("Chiusa", true))
        assertFalse(s.label.contains("non di turno", true))

        val anag = VenetoFarmacie.fromCacheJson(fixture("farmacie-ve.json"))
        val turni = VenetoFarmacie.parseTurni(fixture("venezia-turni.json"))
        val f = VenetoFarmacie.applicaTurni(anag, turni).first { it.fasce.isNotEmpty() }
        val durante = f.fasce.first().from.plusMinutes(10)
        val aperto = farmaciaStatus(f, durante)
        assertTrue(aperto.open && aperto.turno)
        assertTrue(aperto.label, aperto.label.startsWith("Di turno"))
        val prima = f.fasce.minBy { it.from }.from.minusMinutes(30)
        if (prima.isAfter(f.fasce.minBy { it.from }.from.minusDays(2))) {
            val prossimo = farmaciaStatus(f, prima)
            if (prossimo.conosciuti && prossimo.label.isNotEmpty()) {
                assertTrue(prossimo.label, prossimo.label.startsWith("Prossimo turno") || prossimo.open)
                assertFalse(prossimo.label.contains("Chiusa", true))
            }
        }
    }

    @Test fun guardieVenetoCurate() {
        val json = File("src/main/assets/guardie_veneto.json").readText(Charsets.UTF_8)
        val list = VenetoGuardie.parse(json)
        assertEquals(19, list.size)
        assertEquals(13, list.count { it.azienda!!.contains("ULSS 2") })
        assertEquals(6, list.count { it.azienda!!.contains("ULSS 4") })
        assertEquals(list.size, list.map { it.id }.distinct().size)
        assertTrue(list.all { it.id.startsWith("ve:gm:") })
        assertTrue(list.filter { it.azienda!!.contains("ULSS 2") }.all { it.posizionePrecisa && it.via != null && it.lat != null })
        assertTrue(list.filter { it.azienda!!.contains("ULSS 4") }.all { !it.posizionePrecisa && it.via == null && it.lat != null })
        val tv = list.single { it.comune == "Treviso" }
        assertEquals("Via Sant'Ambrogio di Fiera, 30", tv.via)
        assertEquals(45.660768, tv.lat!!, 1e-5)
        assertEquals(true, guardiaAttiva(tv, LocalDateTime.of(2026, 11, 18, 21, 0)))
        assertEquals(false, guardiaAttiva(tv, LocalDateTime.of(2026, 11, 18, 12, 0)))
        assertEquals(true, guardiaAttiva(tv, LocalDateTime.of(2026, 11, 22, 10, 0))) // domenica
        val roncade = list.single { it.comune == "Roncade" }
        assertEquals(true, guardiaAttiva(roncade, LocalDateTime.of(2026, 11, 21, 11, 0))) // sabato 11 (dalle 10)
        assertEquals(false, guardiaAttiva(roncade, LocalDateTime.of(2026, 11, 21, 9, 0)))
        val porto = list.single { it.comune == "Portogruaro" }
        assertEquals("0421 484500", porto.phone)
        assertTrue(porto.nota!!.contains("civico", true))
        assertTrue(porto.fonte!!.url.contains("comune.jesolo"))
        assertTrue(list.all { it.fonte != null })
        val vv = list.single { it.comune == "Vittorio Veneto" }
        assertTrue(vv.via!!.contains("Foro Boario"))
    }
}
