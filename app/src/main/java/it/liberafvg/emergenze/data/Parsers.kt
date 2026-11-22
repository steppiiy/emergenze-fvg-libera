package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

object Parsers {

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else clean(opt(key)?.toString())

    private fun JSONObject.dbl(key: String): Double? = str(key)?.replace(',', '.')?.toDoubleOrNull()

    private fun JSONObject.int(key: String): Int = str(key)?.toDoubleOrNull()?.toInt() ?: 0

    /** tempiAttesaPs: aziende[] -> prontoSoccorsi[] -> dipartimenti[] -> codiciColore[] */
    fun parsePs(json: String): PsData {
        val root = JSONObject(json)
        val updated = if (root.isNull("dataAggiornamento")) null else root.optLong("dataAggiornamento").takeIf { it > 0 }
        val out = ArrayList<ProntoSoccorso>()
        val aziende = root.optJSONArray("aziende") ?: JSONArray()
        for (i in 0 until aziende.length()) {
            val az = aziende.getJSONObject(i)
            val azName = az.str("descrizione") ?: ""
            val pss = az.optJSONArray("prontoSoccorsi") ?: continue
            for (j in 0 until pss.length()) {
                val ps = pss.getJSONObject(j)
                val strutt = ps.str("descrizione") ?: ""
                val deps = ps.optJSONArray("dipartimenti") ?: continue
                for (k in 0 until deps.length()) {
                    val d = deps.getJSONObject(k)
                    val codesArr = d.optJSONArray("codiciColore") ?: JSONArray()
                    val codes = (0 until codesArr.length()).map { c ->
                        val cc = codesArr.getJSONObject(c)
                        val sp = cc.optJSONObject("situazionePazienti") ?: JSONObject()
                        ColorCode(
                            name = cc.str("descrizione") ?: "?",
                            rgb = cc.str("rgb") ?: "888888",
                            priority = cc.int("priorita"),
                            total = sp.int("numeroPazienti"),
                            inVisit = sp.int("numeroPazientiInVisita"),
                            waiting = sp.int("numeroPazientiInAttesa"),
                            avgWait = sp.str("mediaAttesa") ?: "00:00",
                        )
                    }.sortedBy { it.priority }
                    out += ProntoSoccorso(
                        id = d.optLong("id").toString(),
                        name = d.str("descrizione") ?: strutt,
                        azienda = azName,
                        struttura = strutt,
                        address = d.str("indirizzo"),
                        comune = d.str("comune") ?: d.str("localita"),
                        phone = d.str("telefono"),
                        info = d.str("info"),
                        lat = d.dbl("latitudine"),
                        lon = d.dbl("longitudine"),
                        totalPatients = if (d.has("numeroPazienti")) d.int("numeroPazienti") else codes.sumOf { it.total },
                        codes = codes,
                    )
                }
            }
        }
        return PsData(updated, out)
    }

    /** Dataset Socrata jbxd-m6xe: orari_N_da / orari_N_a / orari_N_tipo (ora locale, senza fuso). */
    fun parseFarmacie(json: String): List<Farmacia> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val fasce = ArrayList<Fascia>()
            var n = 0
            while (n < 50) {
                val da = o.str("orari_${n}_da")
                val a = o.str("orari_${n}_a")
                if (da == null && a == null && !o.has("orari_${n + 1}_da")) break
                if (da != null && a != null) {
                    val f = parseLocal(da)
                    val t = parseLocal(a)
                    if (f != null && t != null) {
                        // 23:59 nel dataset significa "fino a mezzanotte"
                        val to = if (t.hour == 23 && t.minute == 59) t.plusMinutes(1) else t
                        fasce += Fascia(f, to, o.str("orari_${n}_tipo").equals("turno", true))
                    }
                }
                n++
            }
            Farmacia(
                id = o.str("id") ?: "f$i",
                name = o.str("insegna") ?: o.str("ragionesociale") ?: "Farmacia",
                company = o.str("ragionesociale"),
                comune = o.str("comune"),
                address = o.str("indirizzo"),
                phone = o.str("telefono"),
                lat = o.dbl("latitudine"),
                lon = o.dbl("longitudine"),
                fasce = fasce.sortedBy { it.from },
            )
        }
    }

    /** Dataset Socrata my2j-r3t4 (Guardie mediche). */
    fun parseGuardie(json: String): List<GuardiaMedica> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val comuni = ArrayList<String>()
            for (n in 0 until 40) {
                // nel dataset c'è anche un refuso "comunicomoresi_10_id": leggiamo solo i nomi
                o.str("comunicompresi_${n}_comune")?.let { comuni += it }
            }
            // id stabile (il dataset non ne ha uno): comune + indirizzo
            val stableId = "gm:" + listOf(o.str("comune_id") ?: o.str("comune_comune"), o.str("via"), o.str("presso"))
                .joinToString("|") { (it ?: "").lowercase().filter { c -> c.isLetterOrDigit() } }
            GuardiaMedica(
                id = stableId,
                azienda = o.str("azienda"),
                distretto = o.str("distretto"),
                via = o.str("via"),
                presso = o.str("presso"),
                comune = o.str("comune_comune"),
                phone = o.str("telefono"),
                lat = o.dbl("latitudine"),
                lon = o.dbl("longitudine"),
                feriale = o.str("feriale"),
                prefestivo = o.str("prefestivo"),
                festivo = o.str("festivo"),
                comuniCompresi = comuni.distinct(),
            )
        }
    }

    internal fun parseLocal(s: String): LocalDateTime? = runCatching {
        LocalDateTime.parse(s.trim().removeSuffix("Z").let { if (it.length > 19) it.substring(0, 19) else it })
    }.getOrNull()
}
