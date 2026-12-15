package it.liberafvg.emergenze.data

import java.text.Normalizer
import java.util.Locale

/** Province di interesse (farmacie e distributori): le quattro del FVG, Venezia e, opzionale, la Slovenia. */
object ProvinceFarmacie {
    data class Voce(val sigla: String, val nome: String)

    val DISPONIBILI = listOf(
        Voce("PN", "Pordenone"),
        Voce("UD", "Udine"),
        Voce("GO", "Gorizia"),
        Voce("TS", "Trieste"),
        Voce("VE", "Venezia"),
        Voce("SI", "Slovenia"),
    )

    val SIGLE_IT: Set<String> = setOf("PN", "UD", "GO", "TS", "VE")
    val SIGLE: Set<String> = DISPONIBILI.map { it.sigla }.toSet()
    const val SCHEMA = 2

    /** Grafie ricorrenti negli open data che non coincidono col nome ISTAT. */
    private val ALIAS_EXTRA = mapOf(
        "buja" to "UD",
    )

    fun normalizza(s: String): String {
        val nfd = Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
        val senzaAccenti = nfd.replace("\\p{M}+".toRegex(), "")
        val bassa = senzaAccenti.lowercase(Locale.ITALIAN)
            .replace('\'', ' ')
            .replace('’', ' ')
            .replace('-', ' ')
        val senzaArticoli = bassa.replace("\\b(di|del|dello|della|dei|delle|d|da|al|allo)\\b".toRegex(), " ")
        return senzaArticoli.replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    fun mappaComuniFvg(comuni: List<ComuneResidenza>): Map<String, String> {
        val m = HashMap<String, String>()
        for (c in comuni) {
            val sigla = MimitParser.siglaDaIstat(c.istat)
            if (sigla !in setOf("PN", "UD", "GO", "TS")) continue
            m[normalizza(c.nome)] = sigla
            for (a in c.alias) m[normalizza(a)] = sigla
        }
        m.putAll(ALIAS_EXTRA)
        return m
    }

    fun siglaDi(comune: String?, mappa: Map<String, String>): String? {
        val n = normaleOVuoto(comune) ?: return null
        return mappa[n]
    }

    fun assegna(f: Farmacia, mappa: Map<String, String>): Farmacia {
        val già = f.provincia?.trim()?.uppercase(Locale.ITALIAN)
        if (già != null && già in SIGLE) return if (già == f.provincia) f else f.copy(provincia = già)
        val daComune = siglaDi(f.comune, mappa)
        return if (daComune != null) f.copy(provincia = daComune) else f
    }

    fun filtra(list: List<Farmacia>, scelte: Set<String>): List<Farmacia> {
        val ok = sigleItaliane(scelte)
        if (ok.isEmpty()) return emptyList()
        return list.filter { (it.provincia ?: "").uppercase(Locale.ITALIAN) in ok }
    }

    fun sigleItaliane(scelte: Set<String>): Set<String> =
        scelte.map { it.uppercase(Locale.ITALIAN) }.filter { it in SIGLE_IT }.toSet()

    fun vuoleSlovenia(scelte: Set<String>): Boolean =
        scelte.any { it.equals("SI", ignoreCase = true) }

    /** Nelle scelte salvate prima della 0.5.2 la Slovenia non c'era: resta selezionata di default. */
    fun applicaSchema(scelte: Set<String>, schema: Int): Set<String> =
        if (schema < SCHEMA) scelte + "SI" else scelte

    fun copertura(scelte: Set<String>): String =
        sigleItaliane(scelte).toSortedSet().joinToString("_")

    fun parseScelte(testo: String?): Set<String>? {
        if (testo.isNullOrBlank()) return null
        val s = testo.split(',', ';', ' ')
            .map { it.trim().uppercase(Locale.ITALIAN) }
            .filter { it in SIGLE }
            .toSet()
        return s.takeIf { it.isNotEmpty() }
    }

    private fun normaleOVuoto(s: String?): String? =
        s?.let { normalizza(it) }?.takeIf { it.isNotEmpty() }


    fun filtraImpianti(list: List<Impianto>, scelte: Set<String>, preferiti: Set<String> = emptySet()): List<Impianto> {
        val it = sigleItaliane(scelte)
        val si = vuoleSlovenia(scelte)
        return list.filter { imp ->
            imp.id in preferiti ||
                (imp.inSlovenia && si) ||
                (!imp.inSlovenia && MimitParser.siglaProvincia(imp.provincia) in it)
        }
    }

    /**
     * Colonnine OSM: non hanno la provincia nel dato, si usa un rettangolo indicativo.
     * I preferiti restano visibili anche fuori dalla selezione.
     */
    fun filtraOsm(list: List<OsmPunto>, scelte: Set<String>, preferiti: Set<String> = emptySet()): List<OsmPunto> {
        val tutte = scelte.map { it.uppercase(Locale.ITALIAN) }.filter { it != "SI" && it != "SLO" }.toSet()
        val it = sigleItaliane(scelte)
        // Province fuori da FVG e Venezia non hanno un rettangolo: si mostrano tutte le colonnine.
        if (tutte.any { sigla -> sigla !in BBOX }) return list
        if (it.size >= SIGLE_IT.size) return list
        return list.filter { p ->
            p.id in preferiti || it.any { sigla -> inBbox(p.lat, p.lon, sigla) }
        }
    }

    // Rettangoli ampi sulle province, solo per filtrare i punti OSM (le pompe MIMIT usano la sigla ufficiale).
    private val BBOX = mapOf(
        "TS" to doubleArrayOf(45.55, 45.85, 13.48, 13.92),
        "GO" to doubleArrayOf(45.68, 46.15, 13.20, 13.82),
        "PN" to doubleArrayOf(45.70, 46.42, 12.28, 13.15),
        "UD" to doubleArrayOf(45.88, 46.68, 12.70, 13.55),
        "VE" to doubleArrayOf(45.12, 45.85, 11.82, 12.95),
    )

    fun inBbox(lat: Double, lon: Double, sigla: String): Boolean {
        val b = BBOX[sigla.uppercase(Locale.ITALIAN)] ?: return false
        return lat >= b[0] && lat <= b[1] && lon >= b[2] && lon <= b[3]
    }
}
