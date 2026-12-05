package it.liberafvg.emergenze.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.StringReader
import java.time.LocalDate

/** Anagrafe delle parafarmacie (Ministero della Salute, IODL 2.0), filtrata alle province scelte. */
object Parafarmacie {
    const val CATALOGO = "https://www.dati.salute.gov.it/it/dataset/parafarmacie/"
    const val FILE_PREFIX = "FRM_PFARMA_7_"
    const val TTL_MS = 7 * 24 * 60 * 60 * 1000L
    const val ASSET = "parafarmacie.json"
    val PROVINCE = setOf("PN", "UD", "GO", "TS", "VE")
    private val DATA_FILE = Regex("""FRM_PFARMA_7_(\d{8})\.csv""")

    fun scopriUrlCsv(catalogoHtml: String): String? {
        val dates = DATA_FILE.findAll(catalogoHtml).map { it.groupValues[1] }.toList()
        val best = dates.maxOrNull() ?: return null
        return "https://www.dati.salute.gov.it/sites/default/files/opendata/$FILE_PREFIX$best.csv"
    }

    fun parseCsv(csv: String, province: Set<String>, oggi: LocalDate = LocalDate.now()): List<Farmacia> =
        parseCsv(BufferedReader(StringReader(csv.replace("\r\n", "\n").replace('\r', '\n'))), province, oggi)

    fun parseCsv(reader: BufferedReader, province: Set<String>, oggi: LocalDate = LocalDate.now()): List<Farmacia> {
        val ok = province.map { it.uppercase() }.filter { it in PROVINCE }.toSet()
        if (ok.isEmpty()) return emptyList()
        val first = reader.readLine() ?: return emptyList()
        val headerLine = first.removePrefix("\uFEFF")
        val sep = if (headerLine.count { it == ';' } >= headerLine.count { it == ',' }) ';' else ','
        val header = VenetoFarmacie.splitCsv(headerLine, sep).map { it.trim().lowercase() }
        fun idx(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } } ?: -1
        val iCod = idx("codice_identificativo_sito")
        val iNome = idx("sito_logistico", "denominazione_sito_logistico")
        val iInd = idx("indirizzo")
        val iComune = idx("comune")
        val iProv = idx("sigla_provincia")
        val iFine = idx("data_fine_validita")
        val iLat = idx("latitudine")
        val iLon = idx("longitudine")
        val iLoc = idx("localizzazione")
        val out = ArrayList<Farmacia>()
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) continue
            val c = VenetoFarmacie.splitCsv(line, sep)
            fun col(i: Int) = c.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
            val prov = col(iProv)?.uppercase() ?: continue
            if (prov !in ok) continue
            if (!attiva(col(iFine), oggi)) continue
            val loc = col(iLoc)
            var lat = if (loc == null || loc == "1") VenetoFarmacie.parseDec(col(iLat)) else null
            var lon = if (loc == null || loc == "1") VenetoFarmacie.parseDec(col(iLon)) else null
            if (lat != null && lon != null && (lat !in 44.0..47.5 || lon !in 10.0..14.0)) {
                lat = null; lon = null
            }
            val cod = col(iCod) ?: continue
            val nome = VenetoFarmacie.titoloIt(col(iNome) ?: "Parafarmacia") ?: "Parafarmacia"
            out += Farmacia(
                id = "pf:$cod",
                name = nome,
                company = nome,
                comune = VenetoFarmacie.titoloIt(col(iComune)),
                address = VenetoFarmacie.titoloIt(col(iInd)),
                phone = null,
                lat = lat,
                lon = lon,
                fasce = emptyList(),
                orari = OrariFarmacia.NESSUNO,
                provincia = prov,
                regione = if (prov == "VE") "VENETO" else "FVG",
                tipo = TipoEsercizio.PARAFARMACIA,
            )
        }
        return out.distinctBy { it.id }
    }

    fun fromAssetOrCache(json: String, province: Set<String>): List<Farmacia> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("elenco") ?: return emptyList()
        val ok = province.map { it.uppercase() }.toSet()
        val out = ArrayList<Farmacia>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val prov = o.optString("provincia").uppercase()
            if (prov !in ok) continue
            fun s(k: String) = o.optString(k).trim().takeIf { it.isNotEmpty() && it != "null" }
            val lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else Double.NaN
            val lon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else Double.NaN
            out += Farmacia(
                id = s("id") ?: continue,
                name = s("name") ?: "Parafarmacia",
                company = s("name"),
                comune = s("comune"),
                address = s("address"),
                phone = null,
                lat = lat.takeIf { !it.isNaN() },
                lon = lon.takeIf { !it.isNaN() },
                fasce = emptyList(),
                orari = OrariFarmacia.NESSUNO,
                provincia = prov,
                regione = s("regione") ?: if (prov == "VE") "VENETO" else "FVG",
                tipo = TipoEsercizio.PARAFARMACIA,
            )
        }
        return out
    }

    fun toCacheJson(list: List<Farmacia>, file: String? = null): String {
        val arr = JSONArray()
        for (f in list) {
            val o = JSONObject()
                .put("id", f.id)
                .put("name", f.name)
                .put("comune", f.comune)
                .put("address", f.address)
                .put("provincia", f.provincia)
                .put("regione", f.regione)
            if (f.lat != null) o.put("lat", f.lat)
            if (f.lon != null) o.put("lon", f.lon)
            arr.put(o)
        }
        return JSONObject()
            .put("copertura", "PN_UD_GO_TS_VE")
            .put("fonte", "Ministero della Salute — dataset Parafarmacie, licenza IODL 2.0")
            .put("file", file ?: JSONObject.NULL)
            .put("elenco", arr)
            .toString()
    }

    private fun attiva(fine: String?, oggi: LocalDate): Boolean {
        if (fine.isNullOrBlank() || fine == "-") return true
        val d = VenetoFarmacie.parseDataIt(fine) ?: return true
        return !d.isBefore(oggi)
    }
}
