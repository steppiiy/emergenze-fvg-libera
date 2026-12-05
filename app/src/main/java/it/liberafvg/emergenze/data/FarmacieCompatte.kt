package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/**
 * Formato compatto delle farmacie già filtrate (o dei preferiti).
 * Evita di rianalizzare il JSON regionale grezzo o il CSV nazionale a ogni apertura.
 */
object FarmacieCompatte {
    const val SCHEMA = 2
    const val COPERTURA_PREFERITI = "PREFERITI"

    fun toJson(list: List<Farmacia>, copertura: String, fetchedAt: Long = 0L): String {
        val root = JSONObject()
            .put("schema", SCHEMA)
            .put("copertura", copertura)
            .put("fetchedAt", fetchedAt)
        val arr = JSONArray()
        for (f in list) arr.put(farmaciaToJson(f))
        root.put("elenco", arr)
        return root.toString()
    }

    fun fromJson(json: String): Triple<String, Long, List<Farmacia>> {
        val root = JSONObject(json)
        if (root.optInt("schema", 0) !in 1..SCHEMA) return Triple("", 0L, emptyList())
        val copertura = root.optString("copertura")
        val fetchedAt = root.optLong("fetchedAt", 0L)
        val arr = root.optJSONArray("elenco") ?: return Triple(copertura, fetchedAt, emptyList())
        val list = ArrayList<Farmacia>(arr.length())
        for (i in 0 until arr.length()) list += farmaciaFromJson(arr.getJSONObject(i))
        return Triple(copertura, fetchedAt, list)
    }

    /** Leggi solo se schema e copertura coincidono. */
    fun fromJsonSeCopertura(json: String, coperturaAttesa: String): Pair<Long, List<Farmacia>>? {
        val (cop, fetched, list) = fromJson(json)
        if (cop != coperturaAttesa || list.isEmpty()) return null
        return fetched to list
    }

    fun farmaciaToJson(f: Farmacia): JSONObject {
        val o = JSONObject()
            .put("id", f.id)
            .put("name", f.name)
        if (!f.company.isNullOrBlank()) o.put("company", f.company)
        if (!f.comune.isNullOrBlank()) o.put("comune", f.comune)
        if (!f.address.isNullOrBlank()) o.put("address", f.address)
        if (!f.phone.isNullOrBlank()) o.put("phone", f.phone)
        if (f.lat != null) o.put("lat", f.lat)
        if (f.lon != null) o.put("lon", f.lon)
        o.put("orari", f.orari.name)
        if (!f.provincia.isNullOrBlank()) o.put("provincia", f.provincia)
        if (!f.regione.isNullOrBlank()) o.put("regione", f.regione)
        if (!f.frazione.isNullOrBlank()) o.put("frazione", f.frazione)
        if (f.tipo == TipoEsercizio.PARAFARMACIA) o.put("tipo", "PARAFARMACIA")
        if (f.fasce.isNotEmpty()) {
            val arr = JSONArray()
            for (fascia in f.fasce) {
                arr.put(
                    JSONObject()
                        .put("from", fascia.from.toString())
                        .put("to", fascia.to.toString())
                        .put("turno", fascia.turno),
                )
            }
            o.put("fasce", arr)
        }
        return o
    }

    fun farmaciaFromJson(o: JSONObject): Farmacia {
        fun s(k: String) = o.optString(k).trim().takeIf { it.isNotEmpty() && it != "null" }
        val lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else Double.NaN
        val lon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else Double.NaN
        val fasce = ArrayList<Fascia>()
        o.optJSONArray("fasce")?.let { arr ->
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                val from = runCatching { LocalDateTime.parse(f.getString("from")) }.getOrNull() ?: continue
                val to = runCatching { LocalDateTime.parse(f.getString("to")) }.getOrNull() ?: continue
                fasce += Fascia(from, to, f.optBoolean("turno"))
            }
        }
        val orari = runCatching { OrariFarmacia.valueOf(o.optString("orari", OrariFarmacia.NESSUNO.name)) }
            .getOrDefault(OrariFarmacia.NESSUNO)
        return Farmacia(
            id = s("id") ?: "",
            name = s("name") ?: "Farmacia",
            company = s("company"),
            comune = s("comune"),
            address = s("address"),
            phone = s("phone"),
            lat = lat.takeIf { !it.isNaN() },
            lon = lon.takeIf { !it.isNaN() },
            fasce = fasce,
            orari = orari,
            provincia = s("provincia"),
            regione = s("regione") ?: "FVG",
            frazione = s("frazione"),
            tipo = if (s("tipo") == "PARAFARMACIA") TipoEsercizio.PARAFARMACIA else TipoEsercizio.FARMACIA,
        )
    }

    /**
     * Allinea l'istantanea dei preferiti: tiene i record già salvati per gli id
     * ancora preferiti e non ancora presenti nell'elenco completo, e aggiorna
     * quelli che invece ci sono.
     */
    fun allineaPreferiti(ids: Set<String>, tutte: List<Farmacia>, precedenti: List<Farmacia>): List<Farmacia> {
        if (ids.isEmpty()) return emptyList()
        val nuove = tutte.associateBy { it.id }
        val vecchie = precedenti.associateBy { it.id }
        return ids.mapNotNull { nuove[it] ?: vecchie[it] }
    }
}
