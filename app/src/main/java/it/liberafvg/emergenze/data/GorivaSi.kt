package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Prezzi dei distributori sloveni vicino al confine, dal portale ufficiale goriva.si.
 * Le interrogazioni usano centri fissi (non la posizione dell'utente).
 */
object GorivaSi {
    const val FONTE = "goriva.si"
    const val URL_PORTALE = "https://goriva.si/"
    const val URL_TERMINI = "https://goriva.si/goriva/terms-of-use/"
    const val ATTRIBUZIONE =
        "Fonte: goriva.si, portale ufficiale dei prezzi dei carburanti della Repubblica di Slovenia"
    const val COPERTURA = "SI_CONFINE_30KM"
    const val CACHE_SCHEMA = 1
    const val TTL_MS = 12 * 60 * 60 * 1000L
    const val RAGGIO_METRI = 30_000

    data class Centro(val nome: String, val lat: Double, val lng: Double)

    /** Fascia di circa 30 km dal confine, da Bovec a Capodistria. */
    val CENTRI = listOf(
        Centro("Bovec", 46.3378, 13.5522),
        Centro("Tolmin", 46.1830, 13.7330),
        Centro("Nova Gorica", 45.9550, 13.6490),
        Centro("Sežana", 45.7090, 13.8730),
        Centro("Koper", 45.5480, 13.7300),
    )

    fun urlRicerca(c: Centro, page: Int = 1): String =
        "https://goriva.si/api/v1/search/?position=${c.lat},${c.lng}&radius=$RAGGIO_METRI&page=$page"

    data class Pagina(val impianti: List<Impianto>, val next: String?)

    fun parsePagina(json: String): Pagina {
        val root = JSONObject(json)
        val arr = root.optJSONArray("results") ?: JSONArray()
        val list = ArrayList<Impianto>(arr.length())
        for (i in 0 until arr.length()) {
            daRisultato(arr.getJSONObject(i))?.let { list += it }
        }
        val next = root.optString("next").trim().takeIf { it.isNotEmpty() && it != "null" }
        return Pagina(list, next)
    }

    fun daRisultato(o: JSONObject): Impianto? {
        val pk = o.optInt("pk", 0)
        if (pk <= 0) return null
        val name = o.optString("name").trim()
        val address = o.optString("address").trim()
        val zip = o.optString("zip_code").trim()
        if (!o.has("lat") || !o.has("lng") || o.isNull("lat") || o.isNull("lng")) return null
        val lat = o.getDouble("lat")
        val lon = o.getDouble("lng")
        val prices = o.optJSONObject("prices") ?: JSONObject()
        val prezzi = mutableListOf<PrezzoCarburante>()
        fun add(key: String, desc: String) {
            if (prices.has(key) && !prices.isNull(key)) {
                prezzi += PrezzoCarburante(desc, prices.getDouble(key), null, null)
            }
        }
        add("95", "Benzina")
        add("98", "Benzina 98")
        add("100", "Benzina 100")
        add("dizel", "Gasolio")
        add("dizel-premium", "Gasolio premium")
        add("avtoplin-lpg", "GPL")
        add("cng", "Metano")
        return Impianto(
            id = "si:goriva:$pk",
            gestore = null,
            bandiera = bandieraDi(name),
            tipo = null,
            nome = name.ifBlank { "Distributore $pk" },
            indirizzo = address,
            comune = zip,
            provincia = "SI",
            lat = lat,
            lon = lon,
            prezzi = prezzi,
            nazione = "SI",
        )
    }

    fun bandieraDi(name: String): String {
        val n = name.uppercase(Locale.ROOT)
        return when {
            n.startsWith("PETROL") -> "Petrol"
            n.startsWith("OMV") -> "OMV"
            n.startsWith("MOL") || n.contains(" MOL") -> "MOL"
            n.contains("SHELL") -> "Shell"
            n.contains("Q8") || n.contains("KUWAIT") -> "Q8"
            else -> name.substringBefore(" - ").trim().ifBlank { "Slovenia" }
        }
    }

    fun unisci(parti: List<Impianto>): List<Impianto> {
        val visti = LinkedHashMap<String, Impianto>()
        for (i in parti) visti.putIfAbsent(i.id, i)
        return visti.values.toList()
    }

    fun toCache(impianti: List<Impianto>): CarburantiData = CarburantiData(
        estrazione = null,
        fonte = FONTE,
        impianti = impianti,
        cacheSchema = CACHE_SCHEMA,
        copertura = COPERTURA,
        parziale = false,
    )

    fun fromCache(data: CarburantiData): List<Impianto>? {
        if (data.copertura != COPERTURA && data.fonte != FONTE) return null
        return data.impianti.filter { it.inSlovenia }
    }

    fun cacheFresca(fetchedAt: Long, now: Long = System.currentTimeMillis()): Boolean =
        now - fetchedAt < TTL_MS
}
