package it.liberafvg.emergenze.data

import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Memorizza, per ogni farmacia e giorno della settimana, le fasce «normali»
 * già viste negli open data quotidiani della Regione, così la tabella si completa nel tempo.
 */
object OrariAbituali {
    const val FILE = "orari_abituali.json"

    fun leggi(file: File): Map<String, Map<Int, String>> {
        if (!file.exists() || file.length() == 0L) return emptyMap()
        return runCatching {
            val root = JSONObject(file.readText())
            val farm = root.optJSONObject("farmacie") ?: return emptyMap()
            val out = HashMap<String, Map<Int, String>>()
            for (key in farm.keys()) {
                val o = farm.optJSONObject(key) ?: continue
                val giorni = HashMap<Int, String>()
                for (g in o.keys()) {
                    val v = o.optString(g).trim()
                    val n = g.toIntOrNull() ?: continue
                    if (v.isNotEmpty()) giorni[n] = v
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
            for ((g, v) in giorni) o.put(g.toString(), v)
            farm.put(id, o)
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONObject().put("v", 1).put("farmacie", farm).toString())
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    /**
     * Integra le fasce ufficiali «normale» (non di turno) nel profilo settimanale già salvato.
     */
    fun aggiornaCon(ufficiali: List<Farmacia>, precedenti: Map<String, Map<Int, String>>): Map<String, Map<Int, String>> {
        val out = precedenti.mapValues { it.value.toMutableMap() }.toMutableMap()
        for (f in ufficiali) {
            if (f.tipo == TipoEsercizio.PARAFARMACIA) continue
            val perGiorno = LinkedHashMap<Int, MutableList<Pair<LocalTime, LocalTime>>>()
            for (fascia in f.fasce) {
                if (fascia.turno) continue
                var d = fascia.from.toLocalDate()
                val fineGiorno = if (fascia.to.toLocalTime() == LocalTime.MIDNIGHT && fascia.to.toLocalDate() != d)
                    fascia.to.toLocalDate().minusDays(1) else fascia.to.toLocalDate()
                while (!d.isAfter(fineGiorno)) {
                    val start = if (fascia.from.toLocalDate() == d) fascia.from.toLocalTime() else LocalTime.MIDNIGHT
                    val end = when {
                        fascia.to.toLocalDate() == d -> fascia.to.toLocalTime()
                        fascia.to.toLocalDate().isAfter(d) -> LocalTime.MIDNIGHT
                        else -> fascia.to.toLocalTime()
                    }
                    if (start != end || end == LocalTime.MIDNIGHT) {
                        perGiorno.getOrPut(d.dayOfWeek.value) { ArrayList() }.add(start to end)
                    }
                    d = d.plusDays(1)
                }
            }
            if (perGiorno.isEmpty()) continue
            val m = out.getOrPut(f.id) { HashMap() }.toMutableMap()
            for ((g, fasce) in perGiorno) {
                val uniq = fasce.distinct().sortedBy { it.first }
                m[g] = uniq.joinToString(",") { (a, b) ->
                    val bs = if (b == LocalTime.MIDNIGHT && a != LocalTime.MIDNIGHT) "24:00" else
                        "%02d:%02d".format(b.hour, b.minute)
                    "%02d:%02d-%s".format(a.hour, a.minute, bs)
                }
            }
            out[f.id] = m
        }
        return out
    }
}

data class OrariExtra(
    val abituali: Map<String, Map<Int, String>> = emptyMap(),
    val osm: Map<String, String> = emptyMap(),
    val pn: Map<String, String> = emptyMap(),
    val manuali: Map<String, Map<Int, String>> = emptyMap(),
) {
    fun di(id: String): CoppiaOrari = CoppiaOrari(abituali[id], osm[id], pn[id], manuali[id])
}

data class CoppiaOrari(
    val abituali: Map<Int, String>?,
    val osm: String?,
    val curati: String? = null,
    val manuali: Map<Int, String>? = null,
)
