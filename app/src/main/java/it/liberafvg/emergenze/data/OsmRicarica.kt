package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

data class OsmPunto(
    val id: String,
    val tipo: String, // elettrica, idrogeno, entrambi
    val nome: String,
    val operatore: String?,
    val brand: String?,
    val lat: Double,
    val lon: Double,
    val indirizzo: String?,
    val spine: List<String>,
    val potenza: String?,
    val accesso: String?,
) {
    val titolo: String
        get() {
            val b = brand?.trim().orEmpty()
            return if (b.isNotEmpty() && !nome.contains(b, ignoreCase = true)) "$b – $nome" else nome
        }

    fun serve(veicolo: CarburanteVeicolo): Boolean = when (veicolo) {
        CarburanteVeicolo.ELETTRICA -> tipo == "elettrica" || tipo == "entrambi"
        CarburanteVeicolo.IDROGENO -> tipo == "idrogeno" || tipo == "entrambi"
        else -> false
    }
}

data class OsmRicaricaData(
    val aggiornato: String,
    val fonte: String,
    val attribuzione: String,
    val punti: List<OsmPunto>,
    val aree: List<String> = emptyList(),
    val copertura: String? = null,
    val cacheSchema: Int = 0,
)

object OsmRicarica {
    val ZONA_FVG: ZoneId = ZoneId.of("Europe/Rome")
    // Rettangolo che copre FVG + Veneto (documentazione / eventuali filtri).
    // L'interrogazione Overpass usa i confini amministrativi ISO3166-2, non questo rettangolo,
    // per non includere Trentino, Lombardia od Emilia.
    const val BBOX_SUD = 44.75
    const val BBOX_OVEST = 10.53
    const val BBOX_NORD = 46.70
    const val BBOX_EST = 13.92

    /** Intera area FVG (IT-36) e Veneto (IT-34): mai la posizione o la zona visibile dell'utente. */
    val QUERY_OVERPASS = """
        [out:json][timeout:180];
        area["ISO3166-2"="IT-36"]->.fvg;
        area["ISO3166-2"="IT-34"]->.veneto;
        (
          node["amenity"="charging_station"](area.fvg);
          way["amenity"="charging_station"](area.fvg);
          relation["amenity"="charging_station"](area.fvg);
          node["fuel:h2"="yes"](area.fvg);
          way["fuel:h2"="yes"](area.fvg);
          node["amenity"="fuel"]["hydrogen"="yes"](area.fvg);
          way["amenity"="fuel"]["hydrogen"="yes"](area.fvg);
          node["amenity"="fuel"]["fuel:hydrogen"="yes"](area.fvg);
          way["amenity"="fuel"]["fuel:hydrogen"="yes"](area.fvg);
          node["amenity"="hydrogen_station"](area.fvg);
          way["amenity"="hydrogen_station"](area.fvg);
          node["amenity"="charging_station"](area.veneto);
          way["amenity"="charging_station"](area.veneto);
          relation["amenity"="charging_station"](area.veneto);
          node["fuel:h2"="yes"](area.veneto);
          way["fuel:h2"="yes"](area.veneto);
          node["amenity"="fuel"]["hydrogen"="yes"](area.veneto);
          way["amenity"="fuel"]["hydrogen"="yes"](area.veneto);
          node["amenity"="fuel"]["fuel:hydrogen"="yes"](area.veneto);
          way["amenity"="fuel"]["fuel:hydrogen"="yes"](area.veneto);
          node["amenity"="hydrogen_station"](area.veneto);
          way["amenity"="hydrogen_station"](area.veneto);
        );
        out center tags;
    """.trimIndent()

    val URL_OVERPASS = listOf(
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass.osm.ch/api/interpreter",
        "https://overpass-api.de/api/interpreter",
    )

    const val COPERTURA = "FVG_VENETO"
    const val CACHE_SCHEMA = 2

    /** True se l'istantanea copre già FVG e Veneto (non una cache vecchia solo FVG). */
    fun copreAreaAttuale(data: OsmRicaricaData): Boolean {
        if (data.copertura == COPERTURA && data.cacheSchema >= CACHE_SCHEMA) return true
        val a = data.aree.map { it.uppercase() }
        return "IT-36" in a && "IT-34" in a
    }

    /**
     * Si interroga Overpass solo al primo avvio dell'app in un giorno (calendario Europe/Rome).
     * Se un giorno viene saltato, al prossimo avvio si fa una sola richiesta.
     * Se la cache non copre ancora FVG e Veneto, si ritenta anche nello stesso giorno.
     */
    fun deveAggiornare(ultimoTentativo: LocalDate?, oggi: LocalDate, cacheCopreArea: Boolean = true): Boolean {
        if (!cacheCopreArea) return true
        return ultimoTentativo == null || ultimoTentativo.isBefore(oggi)
    }

    fun oggiRoma(clock: java.time.Clock = java.time.Clock.system(ZONA_FVG)): LocalDate =
        LocalDate.now(clock)

    fun parse(json: String): OsmRicaricaData {
        val root = JSONObject(json)
        return if (root.has("punti")) parseIstantanea(root) else parseOverpass(root)
    }

    fun parseIstantanea(root: JSONObject): OsmRicaricaData {
        val arr = root.optJSONArray("punti") ?: JSONArray()
        val punti = ArrayList<OsmPunto>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val spine = mutableListOf<String>()
            o.optJSONArray("spine")?.let { a -> for (j in 0 until a.length()) spine += a.getString(j) }
            punti += OsmPunto(
                id = o.getString("id"),
                tipo = o.optString("tipo", "elettrica"),
                nome = o.optString("nome").ifBlank { "Punto di ricarica" },
                operatore = o.optString("operatore").ifBlank { null },
                brand = o.optString("brand").ifBlank { null },
                lat = o.getDouble("lat"),
                lon = o.getDouble("lon"),
                indirizzo = o.optString("indirizzo").ifBlank { null },
                spine = spine,
                potenza = o.optString("potenza").ifBlank { null },
                accesso = o.optString("accesso").ifBlank { null },
            )
        }
        val aree = mutableListOf<String>()
        root.optJSONArray("aree")?.let { arrA ->
            for (i in 0 until arrA.length()) aree += arrA.optString(i)
        }
        return OsmRicaricaData(
            aggiornato = root.optString("aggiornato").ifBlank { "" },
            fonte = root.optString("fonte", "OpenStreetMap"),
            attribuzione = root.optString("attribuzione", "© OpenStreetMap contributors"),
            punti = punti,
            aree = aree,
            copertura = root.optString("copertura").ifBlank { null },
            cacheSchema = root.optInt("cacheSchema", 0),
        )
    }

    fun parseOverpass(root: JSONObject, aggiornato: String? = null): OsmRicaricaData {
        val ts = root.optJSONObject("osm3s")?.optString("timestamp_osm_base").orEmpty()
        val data = aggiornato ?: dataDaTimestampOsm(ts) ?: oggiRoma().toString()
        val arr = root.optJSONArray("elements") ?: JSONArray()
        val punti = ArrayList<OsmPunto>()
        val visti = HashSet<String>()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val tags = e.optJSONObject("tags") ?: JSONObject()
            val (lat, lon) = coord(e) ?: continue
            val typ = e.optString("type", "node")
            val id = typ + "/" + e.opt("id").toString()
            if (!visti.add(id)) continue
            val h2 = isH2(tags)
            val ch = tags.optString("amenity") == "charging_station"
            if (!h2 && !ch) continue
            val tipo = when {
                h2 && !ch -> "idrogeno"
                ch && !h2 -> "elettrica"
                else -> "entrambi"
            }
            val nome = seq(tags, "name", "operator", "brand").ifBlank {
                if (ch) "Colonnina di ricarica" else "Distributore a idrogeno"
            }
            punti += OsmPunto(
                id = id,
                tipo = tipo,
                nome = nome,
                operatore = tags.optString("operator").ifBlank { null },
                brand = tags.optString("brand").ifBlank { null },
                lat = lat,
                lon = lon,
                indirizzo = indirizzo(tags),
                spine = spine(tags),
                potenza = potenza(tags),
                accesso = tags.optString("access").ifBlank { null },
            )
        }
        return OsmRicaricaData(
            data, "OpenStreetMap", "© OpenStreetMap contributors", punti,
            aree = listOf("IT-36", "IT-34"),
            copertura = COPERTURA,
            cacheSchema = CACHE_SCHEMA,
        )
    }

    fun toJson(data: OsmRicaricaData): String {
        val root = JSONObject()
        root.put("aggiornato", data.aggiornato)
        root.put("fonte", data.fonte)
        root.put("licenza", "ODbL 1.0")
        root.put("attribuzione", data.attribuzione)
        root.put("url", "https://www.openstreetmap.org/copyright")
        root.put("cacheSchema", if (data.cacheSchema > 0) data.cacheSchema else CACHE_SCHEMA)
        root.put("copertura", data.copertura ?: COPERTURA)
        val aree = if (data.aree.isNotEmpty()) data.aree else listOf("IT-36", "IT-34")
        val areeArr = JSONArray()
        for (a in aree) areeArr.put(a)
        root.put("aree", areeArr)
        val arr = JSONArray()
        for (p in data.punti) {
            val o = JSONObject()
            o.put("id", p.id)
            o.put("tipo", p.tipo)
            o.put("nome", p.nome)
            if (p.operatore != null) o.put("operatore", p.operatore)
            if (p.brand != null) o.put("brand", p.brand)
            o.put("lat", p.lat)
            o.put("lon", p.lon)
            if (p.indirizzo != null) o.put("indirizzo", p.indirizzo)
            if (p.spine.isNotEmpty()) o.put("spine", JSONArray(p.spine))
            if (p.potenza != null) o.put("potenza", p.potenza)
            if (p.accesso != null) o.put("accesso", p.accesso)
            arr.put(o)
        }
        root.put("punti", arr)
        return root.toString()
    }

    internal fun dataDaTimestampOsm(ts: String): String? {
        val t = ts.trim()
        if (t.length < 10) return null
        return try {
            val instant = java.time.Instant.parse(if (t.endsWith("Z")) t else t + "Z")
            instant.atZone(ZONA_FVG).toLocalDate().toString()
        } catch (_: Exception) {
            t.take(10).takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
        }
    }

    private fun coord(e: JSONObject): Pair<Double, Double>? {
        if (e.has("lat") && e.has("lon")) return e.getDouble("lat") to e.getDouble("lon")
        val c = e.optJSONObject("center") ?: return null
        if (c.has("lat") && c.has("lon")) return c.getDouble("lat") to c.getDouble("lon")
        return null
    }

    private fun isH2(tags: JSONObject): Boolean {
        fun yes(k: String) = tags.optString(k) == "yes"
        return yes("fuel:h2") || yes("hydrogen") || yes("fuel:hydrogen") ||
            tags.optString("amenity") in setOf("hydrogen_station", "hydrogen") ||
            tags.optString("substance") == "hydrogen"
    }

    private fun seq(tags: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = tags.optString(k)
            if (v.isNotBlank()) return v
        }
        return ""
    }

    private fun indirizzo(tags: JSONObject): String? {
        val street = tags.optString("addr:street")
        val hn = tags.optString("addr:housenumber")
        val city = tags.optString("addr:city").ifBlank { tags.optString("addr:place") }
        val line = when {
            street.isNotBlank() && hn.isNotBlank() -> "$street $hn"
            street.isNotBlank() -> street
            hn.isNotBlank() -> hn
            else -> ""
        }
        val s = listOf(line, city).filter { it.isNotBlank() }.joinToString(", ")
        return s.ifBlank { null }
    }

    private val SOCKET_NAMES = listOf(
        "type2_combo" to "CCS",
        "type2_cable" to "Type 2 cavo",
        "type2" to "Type 2",
        "ccs" to "CCS",
        "chademo" to "CHAdeMO",
        "tesla_supercharger" to "Tesla Supercharger",
        "tesla_destination" to "Tesla Destination",
        "tesla" to "Tesla",
        "type1" to "Type 1",
        "type3" to "Type 3",
        "type3a" to "Type 3a",
        "type3c" to "Type 3c",
        "schuko" to "Schuko",
        "cee_blue" to "CEE blu",
        "cee_red" to "CEE rosso",
    )

    private fun spine(tags: JSONObject): List<String> {
        val out = mutableListOf<String>()
        val used = mutableSetOf<String>()
        for ((key, label) in SOCKET_NAMES) {
            val k = "socket:$key"
            if (!tags.has(k)) continue
            used += k
            val val_ = tags.optString(k)
            val power = tags.optString("$k:output").ifBlank { tags.optString("$k:current") }
            val bits = mutableListOf(label)
            if (val_ !in setOf("yes", "1", "true")) {
                val n = val_.toIntOrNull()
                if (n != null && n > 1) bits += "×$n"
                else if (val_.isNotBlank() && val_ != "yes") bits += val_
            }
            if (power.isNotBlank()) bits += power
            out += bits.joinToString(" ")
        }
        val keys = tags.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (!k.startsWith("socket:")) continue
            if (k.endsWith(":output") || k.endsWith(":current") || k.endsWith(":voltage") || k.endsWith(":currentType")) continue
            if (k in used) continue
            used += k
            val name = k.removePrefix("socket:").replace('_', ' ')
            val bits = mutableListOf(name)
            val v = tags.optString(k)
            if (v !in setOf("yes", "true", "1")) bits += v
            val power = tags.optString("$k:output")
            if (power.isNotBlank()) bits += power
            out += bits.joinToString(" ")
        }
        return out
    }

    private fun potenza(tags: JSONObject): String? {
        for (k in listOf("charging_station:output", "maxpower", "output")) {
            val v = tags.optString(k)
            if (v.isNotBlank()) return v
        }
        val keys = tags.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.startsWith("socket:") && k.endsWith(":output")) {
                val v = tags.optString(k)
                if (v.isNotBlank()) return v
            }
        }
        return null
    }
}
