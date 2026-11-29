package it.liberafvg.emergenze.data

import java.text.Normalizer
import java.util.Locale

/** Province tra cui l'utente può scegliere per le farmacie: le quattro del FVG e Venezia. */
object ProvinceFarmacie {
    data class Voce(val sigla: String, val nome: String)

    val DISPONIBILI = listOf(
        Voce("PN", "Pordenone"),
        Voce("UD", "Udine"),
        Voce("GO", "Gorizia"),
        Voce("TS", "Trieste"),
        Voce("VE", "Venezia"),
    )

    val SIGLE: Set<String> = DISPONIBILI.map { it.sigla }.toSet()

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
        val ok = scelte.map { it.uppercase(Locale.ITALIAN) }.filter { it in SIGLE }.toSet()
        if (ok.isEmpty()) return emptyList()
        return list.filter { (it.provincia ?: "").uppercase(Locale.ITALIAN) in ok }
    }

    fun copertura(scelte: Set<String>): String =
        scelte.map { it.uppercase(Locale.ITALIAN) }.filter { it in SIGLE }.toSortedSet().joinToString("_")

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
}
