package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class PrezzoCarburante(
    val descrizione: String,
    val self: Double?,
    val servito: Double?,
    /** Data/ora dell'ultimo aggiornamento dichiarato dal gestore, se presente. */
    val aggiornato: String?,
)

data class Impianto(
    val id: String,
    val gestore: String?,
    val bandiera: String,
    val tipo: String?,
    val nome: String,
    val indirizzo: String,
    val comune: String,
    val provincia: String,
    val lat: Double,
    val lon: Double,
    val prezzi: List<PrezzoCarburante>,
    /** "IT" (MIMIT) oppure "SI" (goriva.si). */
    val nazione: String = "IT",
) {
    val titolo: String
        get() {
            val b = bandiera.trim()
            val n = nome.trim()
            return when {
                b.isEmpty() -> n.ifBlank { "Distributore $id" }
                n.isEmpty() -> b
                n.contains(b, ignoreCase = true) -> n
                else -> "$b – $n"
            }
        }

    val indirizzoCompleto: String
        get() = listOf(indirizzo, comune, provincia).filter { it.isNotBlank() }.joinToString(", ")

    val inFvg: Boolean get() = !inSlovenia && MimitParser.isProvinciaFvg(provincia)
    val inVeneto: Boolean get() = !inSlovenia && MimitParser.isProvinciaVeneto(provincia)
    val inSlovenia: Boolean get() = nazione.equals("SI", true) || provincia.trim().equals("SI", true)
    val etichettaRegione: String get() = when {
        inSlovenia -> "Slovenia"
        inFvg -> "Friuli Venezia Giulia"
        inVeneto -> "Veneto"
        else -> ProvinceCarburanti.regioneDi(provincia) ?: ""
    }
    val etichettaProvincia: String
        get() {
            if (inSlovenia) {
                val cap = comune.trim()
                return if (cap.isNotBlank()) "Slovenia ($cap)" else "Slovenia"
            }
            val sigla = provincia.trim()
            val reg = etichettaRegione
            return when {
                sigla.isNotBlank() && reg.isNotBlank() -> "Provincia $sigla ($reg)"
                sigla.isNotBlank() -> "Provincia $sigla"
                reg.isNotBlank() -> reg
                else -> ""
            }
        }
}

data class CarburantiData(
    /** Data "Estrazione del …" del file MIMIT, formato AAAA-MM-GG, se disponibile. */
    val estrazione: String?,
    val fonte: String,
    val impianti: List<Impianto>,
    /** Versione dello schema della cache. I file vecchi (senza campo) valgono 0. */
    val cacheSchema: Int = 0,
    /** Area coperta, es. "FVG_VENETO". Assente nelle cache antecedenti alla 0.2.2. */
    val copertura: String? = null,
    /** true se i dati sono incompleti (es. fallback cruscotto, solo FVG). */
    val parziale: Boolean = false,
)

object MimitParser {
    val PROVINCE_FVG = setOf("GO", "PN", "TS", "UD", "GORIZIA", "PORDENONE", "TRIESTE", "UDINE")
    val PROVINCE_VENETO = setOf(
        "BL", "PD", "RO", "TV", "VE", "VI", "VR",
        "BELLUNO", "PADOVA", "ROVIGO", "TREVISO", "VENEZIA", "VICENZA", "VERONA",
    )
    val PROVINCE_CARBURANTI = PROVINCE_FVG + PROVINCE_VENETO

    private val SIGLA = mapOf(
        "GORIZIA" to "GO", "PORDENONE" to "PN", "TRIESTE" to "TS", "UDINE" to "UD",
        "GO" to "GO", "PN" to "PN", "TS" to "TS", "UD" to "UD",
        "BELLUNO" to "BL", "PADOVA" to "PD", "ROVIGO" to "RO", "TREVISO" to "TV",
        "VENEZIA" to "VE", "VICENZA" to "VI", "VERONA" to "VR",
        "BL" to "BL", "PD" to "PD", "RO" to "RO", "TV" to "TV",
        "VE" to "VE", "VI" to "VI", "VR" to "VR",
    )

    fun isProvinciaFvg(provincia: String): Boolean =
        PROVINCE_FVG.contains(provincia.trim().uppercase(Locale.ITALIAN))

    fun isProvinciaVeneto(provincia: String): Boolean =
        PROVINCE_VENETO.contains(provincia.trim().uppercase(Locale.ITALIAN))

    fun isProvinciaCarburanti(provincia: String): Boolean =
        isProvinciaFvg(provincia) || isProvinciaVeneto(provincia)

    fun siglaProvincia(provincia: String): String =
        SIGLA[provincia.trim().uppercase(Locale.ITALIAN)] ?: provincia.trim().uppercase(Locale.ITALIAN)

    fun siglaDaIstat(istat: String): String = when (istat.padStart(6, '0').take(3)) {
        "030" -> "UD"
        "031" -> "GO"
        "032" -> "TS"
        "093" -> "PN"
        // Veneto (usato solo se servisse; il fallback cruscotto resta sui comuni FVG)
        "023" -> "VR"
        "024" -> "VI"
        "025" -> "BL"
        "026" -> "TV"
        "027" -> "VE"
        "028" -> "PD"
        "029" -> "RO"
        else -> ""
    }

    /**
     * Analizza i due CSV ufficiali MIMIT (separatore `|` dal 10/02/2026)
     * e tiene le province del FVG e del Veneto.
     */
    fun parseCsv(anagrafica: String, prezzi: String, province: Set<String>? = null): CarburantiData {
        val (estrA, rowsA) = parseAnagrafica(anagrafica, province)
        val (estrP, rowsP) = parsePrezzi(prezzi)
        val idsTenuti = if (province == null) null else rowsA.mapTo(HashSet()) { it.id }
        val byId = (if (idsTenuti == null) rowsP else rowsP.filter { it.id in idsTenuti }).groupBy { it.id }
        val impianti = rowsA.map { a ->
            a.copy(prezzi = raggruppaPrezzi(byId[a.id].orEmpty()))
        }
        val copertura = if (province == null) CachePolicy.CARBURANTI_COPERTURA
        else province.map { it.uppercase(Locale.ITALIAN) }.filter { it != "SI" }.toSortedSet().joinToString("_")
        return CarburantiData(estrA ?: estrP, "mimit", impianti, CachePolicy.CARBURANTI_SCHEMA, copertura, false)
    }

    private data class PrezzoGrezzo(
        val id: String,
        val desc: String,
        val prezzo: Double,
        val self: Boolean,
        val dt: String?,
    )

    private data class CsvTable(val estrazione: String?, val header: List<String>, val rows: List<List<String>>)

    private fun splitCsv(text: String): CsvTable {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
        if (lines.isEmpty()) throw IllegalArgumentException("CSV vuoto")
        var i = 0
        var estrazione: String? = null
        val first = lines[0]
        val estr = Regex("Estrazione\\s+del\\s+(\\d{4}-\\d{2}-\\d{2})", RegexOption.IGNORE_CASE).find(first)
        if (estr != null) {
            estrazione = estr.groupValues[1]
            i = 1
        }
        if (i >= lines.size) throw IllegalArgumentException("CSV senza intestazione")
        val sep = when {
            lines[i].contains('|') -> "|"
            lines[i].contains(';') -> ";"
            else -> throw IllegalArgumentException("Separatore CSV non riconosciuto")
        }
        val header = lines[i].split(sep).map { it.trim() }
        i++
        val rows = mutableListOf<List<String>>()
        while (i < lines.size) {
            rows += lines[i].split(sep).map { it.trim() }
            i++
        }
        return CsvTable(estrazione, header, rows)
    }

    private fun idx(header: List<String>, vararg names: String): Int {
        val lower = header.map { it.lowercase(Locale.ITALIAN).replace(" ", "") }
        for (n in names) {
            val i = lower.indexOf(n.lowercase(Locale.ITALIAN).replace(" ", ""))
            if (i >= 0) return i
        }
        throw IllegalArgumentException("Colonna mancante (${names.joinToString("/")}) in ${header.joinToString()}")
    }

    /** [province]: sigle da tenere; null = solo FVG e Veneto (comportamento precedente). */
    private fun parseAnagrafica(text: String, province: Set<String>? = null): Pair<String?, List<Impianto>> {
        val scelte = province?.map { it.trim().uppercase(Locale.ITALIAN) }?.toSet()
        val t = splitCsv(text)
        val id = idx(t.header, "idImpianto")
        val gestore = t.header.indexOfFirst { it.equals("Gestore", true) }
        val bandiera = idx(t.header, "Bandiera")
        val tipo = t.header.indexOfFirst { it.equals("Tipo Impianto", true) || it.equals("TipoImpianto", true) }
        val nome = t.header.indexOfFirst { it.equals("Nome Impianto", true) || it.equals("NomeImpianto", true) }
        val indirizzo = idx(t.header, "Indirizzo")
        val comune = idx(t.header, "Comune")
        val provincia = idx(t.header, "Provincia")
        val lat = idx(t.header, "Latitudine")
        val lon = idx(t.header, "Longitudine")
        val out = mutableListOf<Impianto>()
        val larghezza = t.header.size
        for (r0 in t.rows) {
            // Alcune righe hanno un «|» dentro il nome: le colonne si riallineano dalla fine.
            val r = if (r0.size > larghezza && larghezza >= 10) {
                // id, gestore, bandiera, tipo restano a sinistra; indirizzo…longitudine a destra; il resto è il nome.
                r0.take(4) + listOf(r0.subList(4, r0.size - 5).joinToString("|")) + r0.takeLast(5)
            } else r0
            if (r.size <= maxOf(id, provincia, lat, lon)) continue
            val sigla = siglaProvincia(r[provincia])
            if (scelte == null) {
                if (!isProvinciaCarburanti(r[provincia])) continue
            } else if (sigla !in scelte) continue
            val la = parseDouble(r[lat]) ?: continue
            val lo = parseDouble(r[lon]) ?: continue
            // scarta coordinate palesemente fuori dall'Italia (o da FVG+Veneto nel comportamento precedente)
            if (scelte == null) {
                if (la !in 44.7..47.2 || lo !in 10.5..14.2) continue
            } else {
                if (la !in 35.0..47.6 || lo !in 6.0..19.0) continue
            }
            val pid = r[id].trim()
            if (pid.isEmpty()) continue
            out += Impianto(
                id = pid,
                gestore = gestore.takeIf { it >= 0 && it < r.size }?.let { r[it].ifBlank { null } },
                bandiera = r.getOrElse(bandiera) { "" },
                tipo = tipo.takeIf { it >= 0 && it < r.size }?.let { r[it].ifBlank { null } },
                nome = r.getOrElse(nome) { "" },
                indirizzo = r.getOrElse(indirizzo) { "" },
                comune = r.getOrElse(comune) { "" }.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ITALIAN) else it.toString() },
                provincia = siglaProvincia(r[provincia]),
                lat = la,
                lon = lo,
                prezzi = emptyList(),
            )
        }
        return t.estrazione to out
    }

    private fun parsePrezzi(text: String): Pair<String?, List<PrezzoGrezzo>> {
        val t = splitCsv(text)
        val id = idx(t.header, "idImpianto")
        val desc = idx(t.header, "descCarburante")
        val prezzo = idx(t.header, "prezzo")
        val self = idx(t.header, "isSelf")
        val dt = t.header.indexOfFirst { it.equals("dtComu", true) }
        val out = mutableListOf<PrezzoGrezzo>()
        for (r in t.rows) {
            if (r.size <= maxOf(id, desc, prezzo, self)) continue
            val p = parseDouble(r[prezzo]) ?: continue
            val isSelf = r[self].trim() == "1" || r[self].equals("true", true)
            out += PrezzoGrezzo(
                id = r[id].trim(),
                desc = r[desc].trim(),
                prezzo = p,
                self = isSelf,
                dt = dt.takeIf { it >= 0 && it < r.size }?.let { r[it].ifBlank { null } },
            )
        }
        return t.estrazione to out
    }

    private fun raggruppaPrezzi(rows: List<PrezzoGrezzo>): List<PrezzoCarburante> {
        // a parità di (descrizione, self/servito) tiene l'aggiornamento più recente (testo confrontato lessicograficamente se è ISO, altrimenti l'ultimo visto)
        data class Cell(var prezzo: Double, var dt: String?)
        val map = linkedMapOf<String, Pair<Cell?, Cell?>>() // desc -> (self, servito)
        for (r in rows) {
            if (r.desc.isBlank()) continue
            val cur = map.getOrPut(r.desc) { null to null }
            val cell = Cell(r.prezzo, r.dt)
            val existing = if (r.self) cur.first else cur.second
            val keep = existing == null || confrontaData(r.dt, existing.dt) > 0
            if (keep) {
                map[r.desc] = if (r.self) cell to cur.second else cur.first to cell
            }
        }
        val ordine = listOf("Benzina", "Gasolio", "GPL", "Metano")
        return map.entries
            .sortedWith(compareBy({ ordine.indexOfFirst { k -> it.key.equals(k, true) }.let { if (it < 0) 100 else it } }, { it.key }))
            .map { (desc, pair) ->
                PrezzoCarburante(desc, pair.first?.prezzo, pair.second?.prezzo, listOfNotNull(pair.first?.dt, pair.second?.dt).maxOrNull())
            }
    }


    /** Confronta date MIMIT (dd/MM/yyyy[ HH:mm[:ss]]) o ISO (yyyy-MM-dd). >0 se a è più recente. */
    internal fun confrontaData(a: String?, b: String?): Int {
        val ra = rankData(a)
        val rb = rankData(b)
        return when {
            ra == null && rb == null -> 0
            ra == null -> -1
            rb == null -> 1
            else -> ra.compareTo(rb)
        }
    }

    private fun rankData(s: String?): String? {
        val t = s?.trim().orEmpty()
        if (t.isEmpty()) return null
        Regex("""(\d{2})/(\d{2})/(\d{4})(?:\s+(\d{2}):(\d{2})(?::(\d{2}))?)?""").matchEntire(t)?.let { m ->
            val g = m.groupValues
            return "${g[3]}-${g[2]}-${g[1]}T${g[4].ifBlank { "00" }}:${g[5].ifBlank { "00" }}:${g[6].ifBlank { "00" }}"
        }
        Regex("""(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2}))?)?""").matchEntire(t)?.let { m ->
            val g = m.groupValues
            return "${g[1]}-${g[2]}-${g[3]}T${g[4].ifBlank { "00" }}:${g[5].ifBlank { "00" }}:${g[6].ifBlank { "00" }}"
        }
        return t
    }

    fun parseDouble(s: String): Double? {
        val t = s.trim().replace(" ", "")
        if (t.isEmpty()) return null
        return t.replace(',', '.').toDoubleOrNull()
    }

    /** Un file cruscotto-italia (un comune). */
    fun parseCruscotto(json: String, comune: String = "", provincia: String = ""): Pair<String?, List<Impianto>> {
        val root = JSONObject(json)
        val estrazione = root.optString("_data_last_modified").ifBlank { null }
        val punti = root.optJSONArray("punti") ?: JSONArray()
        val out = mutableListOf<Impianto>()
        for (i in 0 until punti.length()) {
            val o = punti.getJSONObject(i)
            val lat = o.optDouble("lat", Double.NaN)
            val lon = o.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val prezziObj = o.optJSONObject("prezzi") ?: JSONObject()
            val aggiornato = o.optString("ultimo_aggiornamento").ifBlank { null }
            val acc = linkedMapOf<String, Pair<Double?, Double?>>()
            val keys = prezziObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = prezziObj.optDouble(k, Double.NaN)
                if (v.isNaN()) continue
                val (desc, self) = decodeChiavePrezzo(k)
                val cur = acc[desc] ?: (null to null)
                acc[desc] = if (self) v to cur.second else cur.first to v
            }
            val prezzi = acc.entries
                .sortedWith(compareBy({ listOf("Benzina", "Gasolio", "GPL", "Metano").indexOf(it.key).let { i -> if (i < 0) 100 else i } }, { it.key }))
                .map { (d, p) -> PrezzoCarburante(d, p.first, p.second, aggiornato) }
            out += Impianto(
                id = o.get("id").toString(),
                gestore = null,
                bandiera = o.optString("brand"),
                tipo = o.optString("tipo").ifBlank { null },
                nome = o.optString("name"),
                indirizzo = o.optString("indirizzo"),
                comune = comune,
                provincia = provincia,
                lat = lat,
                lon = lon,
                prezzi = prezzi,
            )
        }
        return estrazione to out
    }

    fun mergeCruscotto(parti: List<Pair<String?, List<Impianto>>>): CarburantiData {
        val estr = parti.mapNotNull { it.first }.maxOrNull()
        val byId = linkedMapOf<String, Impianto>()
        for ((_, list) in parti) {
            for (imp in list) byId.putIfAbsent(imp.id, imp)
        }
        return CarburantiData(estr, "cruscotto", byId.values.toList(), CachePolicy.CARBURANTI_SCHEMA, "FVG", true)
    }

    internal fun decodeChiavePrezzo(k: String): Pair<String, Boolean> {
        val n = k.lowercase(Locale.ITALIAN)
        val self = n.endsWith("_self") || n.contains("_self")
        val serv = n.endsWith("_serv") || n.contains("_serv")
        val base = n.removeSuffix("_self").removeSuffix("_serv").removeSuffix("_servito")
        val desc = when (base) {
            "benzina" -> "Benzina"
            "gasolio", "diesel" -> "Gasolio"
            "gpl" -> "GPL"
            "metano" -> "Metano"
            else -> k
        }
        // gpl/metano senza suffisso: trattati come self (prezzo unico)
        return desc to (self || (!serv && base in setOf("gpl", "metano")))
    }

    fun toJson(data: CarburantiData): String {
        val root = JSONObject()
        root.put("estrazione", data.estrazione ?: JSONObject.NULL)
        root.put("fonte", data.fonte)
        root.put("cacheSchema", data.cacheSchema)
        if (data.copertura != null) root.put("copertura", data.copertura)
        root.put("parziale", data.parziale)
        val arr = JSONArray()
        for (imp in data.impianti) {
            val o = JSONObject()
            o.put("id", imp.id)
            o.put("gestore", imp.gestore ?: JSONObject.NULL)
            o.put("bandiera", imp.bandiera)
            o.put("tipo", imp.tipo ?: JSONObject.NULL)
            o.put("nome", imp.nome)
            o.put("indirizzo", imp.indirizzo)
            o.put("comune", imp.comune)
            o.put("provincia", imp.provincia)
            o.put("lat", imp.lat)
            o.put("lon", imp.lon)
            if (imp.nazione != "IT") o.put("nazione", imp.nazione)
            val pr = JSONArray()
            for (p in imp.prezzi) {
                val po = JSONObject()
                po.put("d", p.descrizione)
                if (p.self != null) po.put("self", p.self)
                if (p.servito != null) po.put("servito", p.servito)
                if (p.aggiornato != null) po.put("agg", p.aggiornato)
                pr.put(po)
            }
            o.put("prezzi", pr)
            arr.put(o)
        }
        root.put("impianti", arr)
        return root.toString()
    }

    fun fromJson(text: String): CarburantiData {
        val root = JSONObject(text)
        val arr = root.getJSONArray("impianti")
        val list = ArrayList<Impianto>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val pr = o.optJSONArray("prezzi") ?: JSONArray()
            val prezzi = (0 until pr.length()).map { j ->
                val p = pr.getJSONObject(j)
                PrezzoCarburante(
                    p.getString("d"),
                    if (p.has("self") && !p.isNull("self")) p.getDouble("self") else null,
                    if (p.has("servito") && !p.isNull("servito")) p.getDouble("servito") else null,
                    p.optString("agg").ifBlank { null },
                )
            }
            list += Impianto(
                id = o.getString("id"),
                gestore = o.optString("gestore").ifBlank { null },
                bandiera = o.optString("bandiera"),
                tipo = o.optString("tipo").ifBlank { null },
                nome = o.optString("nome"),
                indirizzo = o.optString("indirizzo"),
                comune = o.optString("comune"),
                provincia = o.optString("provincia"),
                lat = o.getDouble("lat"),
                lon = o.getDouble("lon"),
                prezzi = prezzi,
                nazione = o.optString("nazione").ifBlank { "IT" },
            )
        }
        val fonte = root.optString("fonte", "mimit")
        val parziale = if (root.has("parziale")) root.optBoolean("parziale") else fonte.equals("cruscotto", true)
        return CarburantiData(
            root.optString("estrazione").ifBlank { null },
            fonte,
            list,
            root.optInt("cacheSchema", 0),
            root.optString("copertura").ifBlank { null },
            parziale,
        )
    }
}
