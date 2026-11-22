package it.liberafvg.emergenze.data

import org.json.JSONArray
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Parser del portale «Situazione nei Pronto Soccorso» della Regione del Veneto (HTML). */
object VenetoPs {
    const val PORTAL = "https://salute.regione.veneto.it/servizi/situazione-nei-pronto-soccorso"
    const val INSTANCE = "PRONTOSOCCORSO_WAR_portalprontosoccorso_INSTANCE_o0QZ"
    const val TTL_MS = 15 * 60 * 1000L
    const val PAUSA_MS = 250L

    /** Codici ULSS del portale (952 è stato omesso: risposta vuota). */
    val ULSS = listOf(501, 502, 503, 504, 505, 506, 507, 508, 509, 901, 912)

    val NOMI_ULSS = mapOf(
        501 to "ULSS 1 Dolomiti",
        502 to "ULSS 2 Marca Trevigiana",
        503 to "ULSS 3 Serenissima",
        504 to "ULSS 4 Veneto Orientale",
        505 to "ULSS 5 Polesana",
        506 to "ULSS 6 Euganea",
        507 to "ULSS 7 Pedemontana",
        508 to "ULSS 8 Berica",
        509 to "ULSS 9 Scaligera",
        901 to "Istituto Oncologico Veneto",
        912 to "ULSS 12 Veneziana / altro presidio regionale",
    )

    private val STAGIONALI = listOf("caorle", "bibione", "cavallino", "malcesine", "auronzo", "lonigo")

    private val COLORI = listOf(
        Colore("Rosso", "C62828", 1, "psRosso"),
        Colore("Arancione", "FB8C00", 2, "psArancione"),
        Colore("Giallo", "FDD835", 3, "psGiallo"),
        Colore("Verde", "43A047", 4, "psVerde"),
        Colore("Bianco", "FAFAFA", 5, "psBianco"),
    )

    private data class Colore(val nome: String, val rgb: String, val priorita: Int, val css: String)

    private val ROME = ZoneId.of("Europe/Rome")
    private val AGG = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val PAGINAZIONE = Regex(
        """(\d+)\s+elementi trovati,\s*visualizzo da\s+(\d+)\s+a\s+(\d+)""",
        RegexOption.IGNORE_CASE,
    )

    data class Pagina(
        val elenco: List<ProntoSoccorso>,
        val totale: Int,
        val da: Int,
        val a: Int,
        val aggiornatoMs: Long?,
    )

    fun urlPagina(ulss: Int, page: Int): String =
        "$PORTAL?p_p_id=$INSTANCE&p_p_lifecycle=1&p_p_state=normal&p_p_mode=view" +
            "&p_p_col_id=column-1&p_p_col_count=1&ulss=$ulss&page=$page"

    fun pagineNecessarie(pagina: Pagina): Int =
        if (pagina.totale <= 0) 1 else (pagina.totale + 4) / 5

    fun parsePagina(html: String, ulssRichiesto: Int = 0): Pagina {
        val pag = parsePaginazione(html)
        val coords = parseCoordinate(html)
        val chunks = html.split(Regex("""<div id="psItem_\d+">""")).drop(1)
        val out = ArrayList<ProntoSoccorso>(chunks.size)
        var maxAgg: Long? = null
        for (raw in chunks) {
            val nome = span(raw, "psNomePs") ?: continue
            val ulssTxt = span(raw, "psUlss")
            val ulss = ulssDa(ulssTxt) ?: ulssRichiesto
            val indirizzo = span(raw, "psIndirizzo")
            val aggTxt = span(raw, "psUltimoAggiornamento")
            val agg = aggTxt?.let { parseAggiornamento(it) }
            if (agg != null && (maxAgg == null || agg > maxAgg!!)) maxAgg = agg
            val attesa = contaRiga(raw, "in-attesa.png")
            val visita = contaRiga(raw, "in-visita.png")
            val ppi = raw.contains("primo-intervento-on.png")
            val pediatrico = raw.contains("pediatrico-on.png")
            val ginecologico = raw.contains("ginecologico-on.png")
            val stagionale = isStagionale(nome)
            val azienda = NOMI_ULSS[ulss] ?: (ulssTxt ?: "ULSS $ulss")
            val struttura = buildString {
                if (ppi) append("Punto di primo intervento")
                if (pediatrico) { if (isNotEmpty()) append(", "); append("Pediatrico") }
                if (ginecologico) { if (isNotEmpty()) append(", "); append("Ginecologico") }
            }
            val info = buildList {
                if (stagionale) add("stagionale")
                if (ppi) add("Punto di primo intervento")
                if (pediatrico) add("Pronto soccorso pediatrico")
                if (ginecologico) add("Pronto soccorso ginecologico")
            }.joinToString(" · ").ifBlank { null }
            val key = coords.keys.firstOrNull { titoliVicini(it, nome) }
            val coord = key?.let { coords[it] }
            val codes = COLORI.map { c ->
                val w = attesa[c.css] ?: 0
                val v = visita[c.css] ?: 0
                ColorCode(c.nome, c.rgb, c.priorita, w + v, v, w, "")
            }
            out += ProntoSoccorso(
                id = "ve:ps:$ulss:${slug(nome)}",
                name = nome,
                azienda = azienda,
                struttura = struttura,
                address = indirizzo,
                comune = comuneDaIndirizzo(indirizzo),
                phone = null,
                info = info,
                lat = coord?.first,
                lon = coord?.second,
                totalPatients = codes.sumOf { it.total },
                codes = codes,
                regione = "VENETO",
                stagionale = stagionale,
                ppi = ppi,
                pubblicaMinuti = false,
            )
        }
        val totale = pag?.first ?: out.size
        val da = pag?.second ?: if (out.isEmpty()) 0 else 1
        val a = pag?.third ?: out.size
        return Pagina(out, totale, da, a, maxAgg)
    }

    fun parsePaginazione(html: String): Triple<Int, Int, Int>? {
        val t = html.replace("&nbsp;", " ").replace(Regex("\\s+"), " ")
        val m = PAGINAZIONE.find(t) ?: return null
        return Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }

    internal fun parseCoordinate(html: String): Map<String, Pair<Double, Double>> {
        val raw = estraiJsonMarker(html) ?: return emptyMap()
        val out = LinkedHashMap<String, Pair<Double, Double>>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = unescapeHtml(o.optString("title"))
                val lat = o.optDouble("lat", Double.NaN)
                val lng = o.optDouble("lng", Double.NaN)
                if (title.isNotBlank() && !lat.isNaN() && !lng.isNaN()) out[title] = lat to lng
            }
        }
        return out
    }

    internal fun isStagionale(nome: String): Boolean {
        val n = normalizza(nome)
        return STAGIONALI.any { " $n ".contains(" $it ") || n.endsWith(" $it") || n.startsWith("$it ") || n == it }
    }

    internal fun comuneDaIndirizzo(address: String?): String? {
        if (address.isNullOrBlank()) return null
        // «Via X, 2, San Donà di Piave, 30027, VE»
        val m = Regex(""",\s*([^,]+),\s*(\d{5}),\s*([A-Z]{2})\s*$""").find(address.trim())
        if (m != null) return clean(m.groupValues[1])
        val parts = address.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return parts.getOrNull(parts.size - 3)?.let { clean(it) }
    }

    internal fun parseAggiornamento(s: String): Long? = runCatching {
        val t = s.trim().replace('T', ' ')
        val cut = if (t.length >= 19) t.substring(0, 19) else t
        LocalDateTime.parse(cut, AGG).atZone(ROME).toInstant().toEpochMilli()
    }.getOrNull()

    private fun ulssDa(s: String?): Int? =
        s?.let { Regex("""(\d{3,4})""").find(it)?.groupValues?.get(1)?.toIntOrNull() }

    private fun span(html: String, cls: String): String? {
        val m = Regex(
            """<span class="$cls">(.*?)</span>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        ).find(html) ?: return null
        return clean(unescapeHtml(m.groupValues[1].replace(Regex("<[^>]+>"), " ")))
    }

    /** Conta i pazienti di una riga: si usa il *filename* dell'icona, non l'alt (quello della visita è fuorviante). */
    private fun contaRiga(html: String, filename: String): Map<String, Int> {
        val i = html.indexOf(filename)
        if (i < 0) return emptyMap()
        val trEnd = html.indexOf("</tr>", i)
        val row = if (trEnd > i) html.substring(i, trEnd) else html.substring(i)
        val out = HashMap<String, Int>()
        for (c in COLORI) {
            val m = Regex("""class="${c.css}"[^>]*>\s*([^<]*)""", RegexOption.IGNORE_CASE).find(row)
            out[c.css] = parseConteggio(m?.groupValues?.get(1))
        }
        return out
    }

    private fun parseConteggio(raw: String?): Int {
        val s = raw?.replace("&nbsp;", " ")?.trim().orEmpty()
        if (s.isEmpty() || s.equals("ND", true) || s.equals("NO", true) || s == "-" || s == "–") return 0
        return s.toIntOrNull() ?: 0
    }

    private fun estraiJsonMarker(html: String): String? {
        val key = ".parseJSON("
        val i = html.indexOf(key, ignoreCase = true)
        if (i < 0) return null
        var p = i + key.length
        while (p < html.length && html[p].isWhitespace()) p++
        if (p >= html.length) return null
        val q = html[p]
        if (q != '\'' && q != '"') return null
        p++
        val sb = StringBuilder()
        var esc = false
        while (p < html.length) {
            val c = html[p]
            when {
                esc -> { sb.append(c); esc = false }
                c == '\\' -> { sb.append(c); esc = true }
                c == q -> break
                else -> sb.append(c)
            }
            p++
        }
        return sb.toString().replace("\\'", "'")
    }

    private fun titoliVicini(a: String, b: String): Boolean {
        val na = normalizza(a)
        val nb = normalizza(b)
        return na == nb || na.contains(nb) || nb.contains(na)
    }
}
