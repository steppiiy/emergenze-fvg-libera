package it.liberafvg.emergenze.data

import org.json.JSONObject

/**
 * Orari settimanali ordinari delle farmacie della provincia di Pordenone,
 * raccolti da pagine ufficiali e inclusi nell'app. Non si aggiornano da soli.
 */
object OrariPn {
    const val ASSET = "orari_pn.json"

    fun parse(json: String): Map<String, String> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("farmacie") ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val oh = o.optString("oh").trim()
            if (id.isNotEmpty() && oh.isNotEmpty()) out[id] = oh
        }
        return out
    }
}
