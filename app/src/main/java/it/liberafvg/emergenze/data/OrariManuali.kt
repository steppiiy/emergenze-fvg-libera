package it.liberafvg.emergenze.data

import org.json.JSONObject
import java.io.File

/**
 * Orari settimanali inseriti dall'utente, salvati sul telefono per id stabile della farmacia.
 * Restano dopo aggiornamenti e riavvii. Una voce presente copre tutti e 7 i giorni
 * (valore vuoto = chiusa quel giorno).
 */
object OrariManuali {
    const val FILE = "orari_manuali.json"

    fun leggi(file: File): Map<String, Map<Int, String>> {
        if (!file.exists() || file.length() == 0L) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText())
            val farm = root.optJSONObject("farmacie") ?: return emptyMap()
            val out = LinkedHashMap<String, Map<Int, String>>()
            for (key in farm.keys()) {
                val o = farm.optJSONObject(key) ?: continue
                val giorni = HashMap<Int, String>()
                for (g in 1..7) {
                    if (o.has(g.toString())) giorni[g] = o.optString(g.toString())
                }
                if (giorni.isNotEmpty()) out[key] = giorni
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun scrivi(file: File, dati: Map<String, Map<Int, String>>) {
        val farm = JSONObject()
        for ((id, giorni) in dati) {
            val o = JSONObject()
            for (g in 1..7) o.put(g.toString(), giorni[g] ?: "")
            farm.put(id, o)
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONObject().put("v", 1).put("farmacie", farm).toString())
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    /** Normalizza fino a due fasce «HH:MM-HH:MM», o stringa vuota se il giorno è chiuso. */
    fun formatGiorno(chiusa: Boolean, fasce: List<Pair<String, String>>): String {
        if (chiusa) return ""
        return fasce.mapNotNull { (a, b) ->
            val da = normalizzaOra(a) ?: return@mapNotNull null
            val aOra = normalizzaOra(b) ?: return@mapNotNull null
            if (da >= aOra) return@mapNotNull null
            "$da-$aOra"
        }.take(2).joinToString(",")
    }

    fun normalizzaOra(s: String): String? {
        val t = s.trim().replace('.', ':')
        val m = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(t) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return "%02d:%02d".format(h, min)
    }
}
