package it.liberafvg.emergenze.data

import org.json.JSONObject
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Punti OSM (farmacie e parafarmacie) con tag opening_hours. ODbL, senza posizione dell'utente. */
object OsmOrariFarmacie {
    const val ASSET = "osm_orari_farmacie.json"
    const val CACHE = "osm_orari_farmacie.json"
    const val TTL_MS = 7 * 24 * 60 * 60 * 1000L
    const val MAX_METRI = 80.0

    data class Punto(val lat: Double, val lon: Double, val openingHours: String, val chemist: Boolean, val nome: String?)

    data class Archivio(val aggiornato: String, val punti: List<Punto>)

    fun parse(json: String): Archivio {
        val root = JSONObject(json)
        val arr = root.optJSONArray("punti") ?: return Archivio(root.optString("aggiornato"), emptyList())
        val out = ArrayList<Punto>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val oh = o.optString("oh").trim()
            if (oh.isEmpty()) continue
            out += Punto(
                lat = o.getDouble("lat"),
                lon = o.getDouble("lon"),
                openingHours = oh,
                chemist = o.optString("k") == "c",
                nome = o.optString("n").trim().takeIf { it.isNotEmpty() },
            )
        }
        return Archivio(root.optString("aggiornato"), out)
    }

    /** Abbina un esercizio al punto OSM più vicino entro [MAX_METRI], preferendo il tipo coerente. */
    fun abbinamento(lat: Double?, lon: Double?, parafarmacia: Boolean, archivio: Archivio): Punto? {
        if (lat == null || lon == null) return null
        var best: Pair<Double, Punto>? = null
        for (p in archivio.punti) {
            val d = metri(lat, lon, p.lat, p.lon)
            if (d > MAX_METRI) continue
            val peso = d + if (p.chemist == parafarmacia) 0.0 else 30.0
            if (best == null || peso < best.first) best = peso to p
        }
        return best?.second
    }

    fun mappaPer(list: List<Farmacia>, archivio: Archivio): Map<String, String> {
        if (list.isEmpty() || archivio.punti.isEmpty()) return emptyMap()
        val out = HashMap<String, String>()
        for (f in list) {
            val p = abbinamento(f.lat, f.lon, f.tipo == TipoEsercizio.PARAFARMACIA, archivio) ?: continue
            out[f.id] = p.openingHours
        }
        return out
    }

    private fun metri(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dphi = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dphi / 2) * sin(dphi / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * asin(min(1.0, sqrt(a)))
    }
}
