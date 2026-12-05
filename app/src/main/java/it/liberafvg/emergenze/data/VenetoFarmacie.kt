package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Anagrafe farmacie del Veneto (Ministero, IODL 2.0) e turni della sola provincia di Venezia. */
object VenetoFarmacie {
    const val CATALOGO = "https://www.dati.salute.gov.it/it/dataset/farmacie/"
    const val FILE_PREFIX = "FRM_FARMA_5_"
    const val TTL_ANAGRAFE_MS = 30 * 24 * 60 * 60 * 1000L
    const val TTL_TURNI_MS = 12 * 60 * 60 * 1000L
    /** Solo queste province del Veneto (elenco più leggero, utile sul confine FVG). */
    val PROVINCE = setOf("VE")
    const val COPERTURA = "VE"
    const val PAGINA_TURNI = "https://www.ordinefarmacistivenezia.it/farmacie-di-turno.html"
    const val BASE_TURNI = "https://www.ordinefarmacistivenezia.it"

    private val DATA_FILE = Regex("""FRM_FARMA_5_(\d{8})\.csv""")
    private val HM = Regex("""(\d{1,2})[.:](\d{2})\s*-\s*(\d{1,2})[.:](\d{2})""")
    private val ISO = DateTimeFormatter.ISO_LOCAL_DATE

    data class TurniSettimana(
        val from: LocalDate?,
        val to: LocalDate?,
        val title: String?,
        val shifts: List<TurnoVe>,
    )

    data class TurnoVe(
        val date: LocalDate,
        val name: String,
        val address: String?,
        val city: String?,
        val phone: String?,
        val shift: String,
        val fasce: List<Fascia>,
    )

    fun scopriUrlCsv(catalogoHtml: String): String? {
        val dates = DATA_FILE.findAll(catalogoHtml).map { it.groupValues[1] }.toList()
        val best = dates.maxOrNull() ?: return null
        return "https://www.dati.salute.gov.it/sites/default/files/opendata/$FILE_PREFIX$best.csv"
    }

    fun hrefExportJson(paginaHtml: String): String? {
        val m = Regex(
            """href=["']([^"']*task=export[^"']*type=json[^"']*)["']""",
            RegexOption.IGNORE_CASE,
        ).find(paginaHtml) ?: return null
        val href = unescapeHtml(m.groupValues[1].replace("&amp;", "&"))
        return when {
            href.startsWith("http") -> href
            href.startsWith("/") -> BASE_TURNI + href
            else -> "$BASE_TURNI/$href"
        }
    }

    fun parseCsv(csv: String, oggi: LocalDate = LocalDate.now()): List<Farmacia> =
        parseCsv(BufferedReader(StringReader(csv.replace("\r\n", "\n").replace('\r', '\n'))), oggi)

    /**
     * Legge il CSV del Ministero riga per riga, senza tenere tutto il file in memoria.
     * Tiene solo le farmacie attive della provincia di Venezia.
     */
    fun parseCsv(reader: BufferedReader, oggi: LocalDate = LocalDate.now()): List<Farmacia> {
        val first = reader.readLine() ?: return emptyList()
        val headerLine = first.removePrefix("\uFEFF")
        val sep = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val header = splitCsv(headerLine, sep).map { it.trim().lowercase() }
        fun idx(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } } ?: -1
        val iCod = idx("cod_farmacia")
        val iNome = idx("descrizione_farmacia")
        val iInd = idx("indirizzo")
        val iComune = idx("comune")
        val iFraz = idx("frazione")
        val iProv = idx("sigla_provincia")
        val iReg = idx("regione")
        val iCodReg = idx("codice_regione", "cod_regione")
        val iFine = idx("data_fine_validita")
        val iLat = idx("latitudine")
        val iLon = idx("longitudine")
        val iLoc = idx("localizzazione")
        val out = ArrayList<Farmacia>()
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) continue
            val c = splitCsv(line, sep)
            fun col(i: Int) = c.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
            val prov = col(iProv)?.uppercase()
            if (!provinciaAmmessa(prov)) continue
            val regione = col(iReg)?.uppercase()
            val codReg = col(iCodReg)
            if (regione != null && regione != "VENETO" && codReg != "050" && codReg != "50") continue
            if (!attiva(col(iFine), oggi)) continue
            val loc = col(iLoc)
            var lat = if (loc == "1") parseDec(col(iLat)) else null
            var lon = if (loc == "1") parseDec(col(iLon)) else null
            if (lat != null && lon != null && (lat !in 44.0..47.5 || lon !in 10.0..14.0)) {
                lat = null; lon = null
            }
            val cod = col(iCod) ?: continue
            val nome = titoloIt(col(iNome) ?: "Farmacia") ?: "Farmacia"
            out += Farmacia(
                id = "ve:far:$cod",
                name = nome,
                company = nome,
                comune = titoloIt(col(iComune)),
                address = titoloIt(col(iInd)),
                phone = null,
                lat = lat,
                lon = lon,
                fasce = emptyList(),
                orari = OrariFarmacia.NESSUNO,
                provincia = prov,
                regione = "VENETO",
                frazione = titoloIt(col(iFraz)),
            )
        }
        return out.distinctBy { it.id }
    }

    fun provinciaAmmessa(sigla: String?): Boolean =
        sigla != null && sigla.uppercase() in PROVINCE

    /** La cache è utilizzabile solo se è già limitata alla provincia di Venezia. */
    fun cacheAmmessa(testata: String): Boolean {
        val m = Regex("\"copertura\"\\s*:\\s*\"([^\"]+)\"").find(testata) ?: return false
        return m.groupValues[1] == COPERTURA
    }

    fun toCacheJson(list: List<Farmacia>, file: String? = null): String {
        val root = JSONObject()
            .put("copertura", COPERTURA)
            .put("fonte", "Ministero della Salute — dataset Farmacie, licenza IODL 2.0")
            .put("file", file ?: JSONObject.NULL)
            .put("farmacie", JSONArray().also { arr ->
                for (f in list) {
                    arr.put(
                        JSONObject()
                            .put("id", f.id.removePrefix("ve:far:"))
                            .put("name", f.name)
                            .put("address", f.address)
                            .put("comune", f.comune)
                            .put("frazione", f.frazione)
                            .put("provincia", f.provincia)
                            .put("lat", f.lat ?: JSONObject.NULL)
                            .put("lon", f.lon ?: JSONObject.NULL),
                    )
                }
            })
        val raw = root.toString()
        return if (raw.startsWith("{")) {
            val senza = raw.removePrefix("{").replace("\"copertura\":\"$COPERTURA\",", "")
            "{\"copertura\":\"$COPERTURA\"," + senza
        } else raw
    }

    fun fromCacheJson(json: String): List<Farmacia> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("farmacie") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            fun s(k: String) = o.optString(k).trim().takeIf { it.isNotEmpty() && it != "null" }
            val lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else Double.NaN
            val lon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else Double.NaN
            val prov = s("provincia")
            if (!provinciaAmmessa(prov)) return@mapNotNull null
            Farmacia(
                id = "ve:far:" + (s("id") ?: "$i"),
                name = s("name") ?: "Farmacia",
                company = s("name"),
                comune = s("comune"),
                address = s("address"),
                phone = s("phone"),
                lat = lat.takeIf { !it.isNaN() },
                lon = lon.takeIf { !it.isNaN() },
                fasce = emptyList(),
                orari = OrariFarmacia.NESSUNO,
                provincia = s("provincia"),
                regione = "VENETO",
                frazione = s("frazione"),
            )
        }
    }

    fun parseTurni(json: String): TurniSettimana {
        val root = JSONObject(json)
        fun data(key: String) = root.optString(key).takeIf { it.isNotBlank() }?.let {
            runCatching { LocalDate.parse(it.take(10), ISO) }.getOrNull()
        }
        val arr = root.optJSONArray("shifts") ?: JSONArray()
        val shifts = ArrayList<TurnoVe>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val day = runCatching { LocalDate.parse(o.optString("date").take(10), ISO) }.getOrNull() ?: continue
            val shift = unescapeHtml(o.optString("shift"))
            val name = unescapeHtml(o.optString("pharmacy_name"))
            if (name.isBlank() || shift.isBlank()) continue
            shifts += TurnoVe(
                date = day,
                name = name,
                address = unescapeHtml(o.optString("pharmacy_address")).ifBlank { null },
                city = unescapeHtml(o.optString("pharmacy_city")).ifBlank { null },
                phone = clean(o.optString("pharmacy_phone")),
                shift = shift,
                fasce = parseFasceTurno(shift, day),
            )
        }
        return TurniSettimana(data("from"), data("to"), root.optString("title").ifBlank { null }, shifts)
    }

    fun applicaTurni(farmacie: List<Farmacia>, turni: TurniSettimana): List<Farmacia> {
        if (turni.shifts.isEmpty()) return farmacie
        val ve = farmacie.filter { it.provincia.equals("VE", true) }
        val byId = HashMap<String, MutableList<Fascia>>()
        val phone = HashMap<String, String>()
        for (t in turni.shifts) {
            val match = abbina(t, ve) ?: continue
            byId.getOrPut(match.id) { ArrayList() }.addAll(t.fasce)
            if (!t.phone.isNullOrBlank()) phone.putIfAbsent(match.id, t.phone)
        }
        return farmacie.map { f ->
            val fasce = byId[f.id]?.sortedBy { it.from }.orEmpty()
            when {
                fasce.isNotEmpty() -> f.copy(
                    fasce = fasce,
                    orari = OrariFarmacia.SOLO_TURNI,
                    phone = f.phone ?: phone[f.id],
                )
                f.provincia.equals("VE", true) -> f.copy(orari = OrariFarmacia.SOLO_TURNI, fasce = emptyList())
                else -> f
            }
        }
    }

    /** Abbina un turno (senza codice ministeriale) a una farmacia dell'anagrafe. */
    internal fun abbina(t: TurnoVe, candidati: List<Farmacia>): Farmacia? {
        val pool = candidati.filter { stessoLuogo(it, t.city, t.address) }
        val lista = pool.ifEmpty { candidati.filter { it.provincia.equals("VE", true) } }
        return lista.maxByOrNull { punteggio(t, it) }?.takeIf { punteggio(t, it) >= 50 }
    }

    internal fun parseFasceTurno(shift: String, day: LocalDate): List<Fascia> {
        val found = HM.findAll(shift).toList()
        if (found.isEmpty()) return emptyList()
        return found.map { m ->
            val start = day.atTime(m.groupValues[1].toInt() % 24, m.groupValues[2].toInt().coerceIn(0, 59))
            var end = day.atTime(m.groupValues[3].toInt() % 24, m.groupValues[4].toInt().coerceIn(0, 59))
            if (!end.isAfter(start)) end = end.plusDays(1)
            Fascia(start, end, true)
        }
    }

    internal fun stessoLuogo(f: Farmacia, city: String?, address: String?): Boolean {
        val c = normalizza(city ?: "")
        if (c.isEmpty()) return true
        val comune = normalizza(f.comune ?: "")
        val fraz = normalizza(f.frazione ?: "")
        val addr = normalizza(listOfNotNull(f.address, address).joinToString(" "))
        return c == comune || c == fraz || (comune.isNotEmpty() && (c.contains(comune) || comune.contains(c))) ||
            (fraz.isNotEmpty() && (c.contains(fraz) || fraz.contains(c))) ||
            (c.length >= 4 && addr.contains(c))
    }

    internal fun punteggio(t: TurnoVe, f: Farmacia): Int {
        val nome = similarita(t.name, f.name)
        val via = similarita(t.address ?: "", f.address ?: "")
        val luogo = if (stessoLuogo(f, t.city, t.address)) 20 else 0
        return nome + via / 2 + luogo
    }

    private fun similarita(a: String, b: String): Int {
        val na = normalizza(a)
        val nb = normalizza(b)
        if (na.isEmpty() || nb.isEmpty()) return 0
        if (na == nb) return 80
        if (na.contains(nb) || nb.contains(na)) return 70
        val ta = na.split(' ').filter { it.length >= 2 }.toSet()
        val tb = nb.split(' ').filter { it.length >= 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0
        val inter = ta.intersect(tb).size
        return (60 * inter) / maxOf(ta.size, tb.size)
    }

    private fun attiva(fine: String?, oggi: LocalDate): Boolean {
        if (fine.isNullOrBlank() || fine == "-") return true
        val d = parseDataIt(fine) ?: return true
        return d.isAfter(oggi)
    }

    internal fun parseDataIt(s: String): LocalDate? {
        val t = s.trim()
        return runCatching {
            when {
                Regex("""\d{2}/\d{2}/\d{4}""").matches(t) ->
                    LocalDate.parse(t, DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                t.length == 8 && t.all { it.isDigit() } ->
                    LocalDate.parse(t, DateTimeFormatter.BASIC_ISO_DATE)
                t.length >= 10 && t[4] == '-' -> LocalDate.parse(t.take(10), ISO)
                else -> null
            }
        }.getOrNull()
    }

    internal fun parseDec(s: String?): Double? = s?.replace(',', '.')?.toDoubleOrNull()

    internal fun titoloIt(s: String?): String? {
        if (s.isNullOrBlank()) return null
        val small = setOf(
            "di", "del", "della", "dello", "dei", "delle", "degli", "e", "ed", "in", "su", "da",
            "dal", "dalla", "al", "alla", "la", "lo", "il", "un", "una", "a", "d", "san", "sant",
            "santa", "santo", "de",
        )
        val parts = Regex("""(\s+|-|'|’)""").split(s.lowercase(java.util.Locale.ITALIAN)).toTypedArray()
        // simpler char walk
        val out = StringBuilder()
        var iWord = 0
        var i = 0
        val low = s.lowercase(java.util.Locale.ITALIAN)
        while (i < low.length) {
            val c = low[i]
            if (c.isLetterOrDigit()) {
                var j = i
                while (j < low.length && low[j].isLetterOrDigit()) j++
                val word = low.substring(i, j)
                val sepBefore = if (iWord == 0) true else !low[i - 1].isLetterOrDigit()
                val titled = if (iWord > 0 && word in small) word
                else word.replaceFirstChar { it.titlecase(java.util.Locale.ITALIAN) }
                if (sepBefore && iWord > 0 && out.isNotEmpty()) { /* separator already appended */ }
                out.append(titled)
                iWord++
                i = j
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString().ifBlank { s }
    }

    /** Split CSV che rispetta i campi tra virgolette. */
    internal fun splitCsv(line: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        var quoted = false
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (quoted && i + 1 < line.length && line[i + 1] == '"') { sb.append('"'); i++ }
                    else quoted = !quoted
                }
                c == sep && !quoted -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString()
        return out
    }
}
