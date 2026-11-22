package it.liberafvg.emergenze.data

import org.json.JSONObject

object VenetoGuardie {
    fun parse(json: String): List<GuardiaMedica> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("sedi") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            fun s(k: String) = if (!o.has(k) || o.isNull(k)) null else clean(o.opt(k)?.toString())
            val comuni = o.optJSONArray("comuniCompresi")
            val lista = if (comuni == null) emptyList() else (0 until comuni.length()).mapNotNull { clean(comuni.optString(it)) }
            val fonte = o.optJSONObject("fonte")?.let {
                FonteCorrezione(it.optString("etichetta"), it.optString("url"), it.optString("data"))
            }
            val lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else Double.NaN
            val lon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else Double.NaN
            GuardiaMedica(
                id = s("id") ?: "ve:gm:$i",
                azienda = s("azienda"),
                distretto = s("distretto"),
                via = s("via"),
                presso = s("presso"),
                comune = s("comune"),
                phone = s("phone"),
                lat = lat.takeIf { !it.isNaN() },
                lon = lon.takeIf { !it.isNaN() },
                feriale = s("feriale"),
                prefestivo = s("prefestivo"),
                festivo = s("festivo"),
                comuniCompresi = lista,
                tipo = TipoSede.CONTINUITA,
                nota = s("nota"),
                fonte = fonte,
                posizionePrecisa = if (o.has("posizionePrecisa")) o.optBoolean("posizionePrecisa") else true,
            )
        }
    }
}
