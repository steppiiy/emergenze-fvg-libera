package it.liberafvg.emergenze.data

import org.json.JSONObject
import java.util.Locale

/**
 * Correzioni locali agli open data (assets/corrections.json), applicate dopo il download.
 * - "modifica": cambia i campi di una sede esistente (match per id oppure comune + parte di "presso").
 *   Se la sede non si trova (ad es. la Regione ha già aggiornato il dataset) la correzione viene ignorata.
 * - "aggiungi": aggiunge una sede mancante (se non c'è già una sede con lo stesso id).
 * L'id originale resta invariato, così i preferiti non si perdono.
 */
object Corrections {
    fun applyGuardie(list: List<GuardiaMedica>, json: String?): List<GuardiaMedica> {
        if (json.isNullOrBlank()) return list
        val arr = runCatching { JSONObject(json).optJSONArray("guardie") }.getOrNull() ?: return list
        val out = list.toMutableList()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val fonte = c.optJSONObject("fonte")?.let {
                FonteCorrezione(it.optString("etichetta"), it.optString("url"), it.optString("data"))
            }
            when (c.optString("azione")) {
                "modifica" -> {
                    val m = c.optJSONObject("match") ?: continue
                    val set = c.optJSONObject("imposta") ?: continue
                    val idx = out.indexOfFirst { matches(it, m) }
                    if (idx < 0) continue
                    val g = out[idx]
                    out[idx] = g.copy(
                        via = set.s("via") ?: g.via,
                        presso = set.s("presso") ?: g.presso,
                        lat = set.d("latitudine") ?: g.lat,
                        lon = set.d("longitudine") ?: g.lon,
                        phone = set.s("telefono") ?: g.phone,
                        feriale = set.s("feriale") ?: g.feriale,
                        prefestivo = set.s("prefestivo") ?: g.prefestivo,
                        festivo = set.s("festivo") ?: g.festivo,
                        nota = set.s("nota") ?: g.nota,
                        correzione = fonte,
                    )
                }
                "aggiungi" -> {
                    val r = c.optJSONObject("record") ?: continue
                    val id = r.s("id") ?: continue
                    if (out.any { it.id == id }) continue
                    out += GuardiaMedica(
                        id = id,
                        azienda = r.s("azienda"),
                        distretto = r.s("distretto"),
                        via = r.s("via"),
                        presso = r.s("presso"),
                        comune = r.s("comune"),
                        phone = r.s("telefono"), // nessun numero inventato: solo se indicato dalla fonte
                        lat = r.d("latitudine"),
                        lon = r.d("longitudine"),
                        feriale = r.s("feriale"),
                        prefestivo = r.s("prefestivo"),
                        festivo = r.s("festivo"),
                        comuniCompresi = emptyList(),
                        tipo = if (r.s("tipo") == "ambulatorio") TipoSede.AMBULATORIO else TipoSede.CONTINUITA,
                        nota = r.s("nota"),
                        correzione = fonte,
                    )
                }
            }
        }
        return out
    }

    private fun norm(s: String?) = (s ?: "").lowercase(Locale.ITALIAN).trim()

    private fun matches(g: GuardiaMedica, m: JSONObject): Boolean {
        m.s("id")?.let { return g.id == it }
        val comune = m.s("comune") ?: return false
        if (norm(g.comune) != norm(comune)) return false
        val presso = m.s("presso_contiene")
        val via = m.s("via_contiene")
        return (presso == null || norm(g.presso).contains(norm(presso))) && (via == null || norm(g.via).contains(norm(via)))
    }

    private fun JSONObject.s(k: String): String? = if (!has(k) || isNull(k)) null else optString(k).takeIf { it.isNotBlank() }
    private fun JSONObject.d(k: String): Double? = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
}
