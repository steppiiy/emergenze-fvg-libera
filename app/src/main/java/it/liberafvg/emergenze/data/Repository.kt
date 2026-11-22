package it.liberafvg.emergenze.data

import android.content.Context
import it.liberafvg.emergenze.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Loaded<T>(val data: T, val fetchedAt: Long, val stale: Boolean, val error: String?)

/**
 * Scarica i dati dalle fonti pubbliche con cache su file.
 * Nessun parametro personale (né posizione) viene mai inviato: le liste si scaricano intere.
 */
class Repository(private val context: Context) {
    private val corrections: String? by lazy {
        runCatching { context.assets.open("corrections.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val dir = File(context.cacheDir, "dati").apply { mkdirs() }

    companion object {
        const val URL_PS = "https://servizionline.sanita.fvg.it/tempiAttesaService/tempiAttesaPs"
        const val URL_FARMACIE = "https://www.dati.friuliveneziagiulia.it/resource/jbxd-m6xe.json?\$limit=5000"
        const val URL_GUARDIE = "https://www.dati.friuliveneziagiulia.it/resource/my2j-r3t4.json?\$limit=1000"

        /** Pronto soccorso: mai più di una richiesta ogni 5 minuti (anche con "aggiorna"). */
        const val TTL_PS = 5 * 60 * 1000L
        /** Open data aggiornati una volta al giorno (01:00): cache 6 ore, aggiornamento manuale dopo 1 min. */
        const val TTL_OPEN = 6 * 60 * 60 * 1000L
        const val MIN_OPEN = 60 * 1000L
        const val USER_AGENT = "EmergenzeFVGLibera/${BuildConfig.VERSION_NAME} (Android; app open source non ufficiale)"

        const val URL_ANAGRAFICA = "https://www.mimit.gov.it/images/exportCSV/anagrafica_impianti_attivi.csv"
        const val URL_PREZZI = "https://www.mimit.gov.it/images/exportCSV/prezzo_alle_8.csv"
        const val URL_CRUSCOTTO = "https://cruscotto-italia.dati.gov.it/data/carburanti/"
        /** Prezzi MIMIT: al massimo un download al giorno. */
        const val TTL_CARB = CachePolicy.GIORNO_MS
    }

    suspend fun ps(force: Boolean) = load("ps.json", URL_PS, TTL_PS, TTL_PS, Parsers::parsePs) // "force" non scavalca il limite di 5 min
    suspend fun farmacie(force: Boolean) = load("farmacie.json", URL_FARMACIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, Parsers::parseFarmacie)
    suspend fun guardie(force: Boolean) = load("guardie.json", URL_GUARDIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, { Corrections.applyGuardie(Parsers.parseGuardie(it), corrections) })

    suspend fun carburanti(force: Boolean): Loaded<CarburantiData> = withContext(Dispatchers.IO) {
        val f = File(dir, "carburanti.json")
        val now = System.currentTimeMillis()
        val cached = f.takeIf { it.exists() }
        if (cached != null && CachePolicy.isFresh(cached.lastModified(), now, if (force) TTL_CARB else TTL_CARB)) {
            runCatching { return@withContext Loaded(MimitParser.fromJson(cached.readText()), cached.lastModified(), false, null) }
        }
        try {
            val data = scaricaCarburanti()
            val tmp = File(dir, "carburanti.json.tmp")
            tmp.writeText(MimitParser.toJson(data))
            tmp.renameTo(f)
            Loaded(data, System.currentTimeMillis(), false, null)
        } catch (e: Exception) {
            val msg = "Impossibile aggiornare (${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""})"
            if (cached != null && cached.exists()) {
                runCatching { Loaded(MimitParser.fromJson(cached.readText()), cached.lastModified(), true, msg) }
                    .getOrElse { throw RuntimeException(msg, e) }
            } else throw RuntimeException(msg, e)
        }
    }

    private fun scaricaCarburanti(): CarburantiData {
        return try {
            val anag = download(URL_ANAGRAFICA, accept = "text/csv,text/plain,*/*", readTimeout = 60_000)
            val prezzi = download(URL_PREZZI, accept = "text/csv,text/plain,*/*", readTimeout = 60_000)
            val data = MimitParser.parseCsv(decodeCsv(anag), decodeCsv(prezzi))
            if (data.impianti.isEmpty()) throw RuntimeException("Nessun distributore FVG o Veneto nel file MIMIT")
            data
        } catch (e: Exception) {
            // fallback: cruscotto-italia (stessa fonte MIMIT, IODL 2.0), un file per comune.
            // Resta limitato ai comuni FVG (tabella inclusa): il Veneto ha troppi comuni
            // per una richiesta ciascuno. I CSV ufficiali MIMIT coprono già entrambe le regioni.
            try {
                scaricaCruscotto()
            } catch (e2: Exception) {
                throw RuntimeException(e.message ?: e2.message, e)
            }
        }
    }

    private fun scaricaCruscotto(): CarburantiData {
        // Solo comuni FVG: una richiesta HTTP ciascuno sarebbe troppo lenta per tutto il Veneto.
        val json = context.assets.open("comuni_aree.json").use { it.readBytes().toString(Charsets.UTF_8) }
        val comuni = Sconto.parseComuni(json)
        // un codice ISTAT per comune (saltiamo i pre-fusione duplicati se il corrente è già in lista)
        val visti = comuni.distinctBy { it.istat }
        val parti = mutableListOf<Pair<String?, List<Impianto>>>()
        var errori = 0
        for (c in visti) {
            val url = "$URL_CRUSCOTTO${c.istat}.json"
            try {
                val body = download(url, accept = "application/json", readTimeout = 15_000).toString(Charsets.UTF_8)
                parti += MimitParser.parseCruscotto(body, c.nome, MimitParser.siglaDaIstat(c.istat))
            } catch (_: Exception) {
                errori++
            }
        }
        val data = MimitParser.mergeCruscotto(parti)
        if (data.impianti.isEmpty()) throw RuntimeException("Nessun distributore dal cruscotto open data ($errori comuni senza dati)")
        return data
    }

    fun osmDaAssetOCache(): OsmRicaricaData {
        val f = File(dir, "osm_ricarica.json")
        if (f.exists() && f.length() > 0L) {
            runCatching { return OsmRicarica.parse(f.readText()) }
        }
        return OsmRicarica.parse(context.assets.open("osm_ricarica_fvg.json").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    /**
     * Al primo avvio del giorno (calendario Europe/Rome) prova a scaricare l'elenco OSM dell'intero FVG.
     * Se fallisce, resta l'istantanea in cache o quella inclusa nell'app. Un solo tentativo al giorno.
     */
    suspend fun osmPerAvvio(oggi: java.time.LocalDate, ultimoTentativo: java.time.LocalDate?): Pair<OsmRicaricaData, java.time.LocalDate?> =
        withContext(Dispatchers.IO) {
            val locale = osmDaAssetOCache()
            if (!OsmRicarica.deveAggiornare(ultimoTentativo, oggi)) return@withContext locale to ultimoTentativo
            try {
                val nuovo = scaricaOverpass()
                val tmp = File(dir, "osm_ricarica.json.tmp")
                tmp.writeText(OsmRicarica.toJson(nuovo))
                val dest = File(dir, "osm_ricarica.json")
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
                nuovo to oggi
            } catch (_: Exception) {
                locale to oggi
            }
        }

    private fun scaricaOverpass(): OsmRicaricaData {
        var ultimo: Exception? = null
        for (url in OsmRicarica.URL_OVERPASS) {
            try {
                val body = post(url, OsmRicarica.QUERY_OVERPASS, accept = "application/json,text/plain,*/*", readTimeout = 180_000)
                val text = body.toString(Charsets.UTF_8)
                val data = OsmRicarica.parse(text)
                if (data.punti.isEmpty() && !text.contains("elements")) throw RuntimeException("Risposta Overpass vuota")
                return data
            } catch (e: Exception) {
                ultimo = e
            }
        }
        throw ultimo ?: RuntimeException("Overpass non raggiungibile")
    }

    private fun post(url: String, body: String, accept: String, readTimeout: Int): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = readTimeout
            c.requestMethod = "POST"
            c.doOutput = true
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", accept)
            c.setRequestProperty("Content-Type", "text/plain; charset=UTF-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    /** Decodifica i CSV MIMIT: UTF-8 se valido, altrimenti ISO-8859-1. */
    private fun decodeCsv(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf = String(bytes, Charsets.UTF_8)
        return if ('�' in utf) String(bytes, Charsets.ISO_8859_1) else utf
    }

    private suspend fun <T> load(name: String, url: String, ttl: Long, maxAge: Long, parse: (String) -> T): Loaded<T> =
        withContext(Dispatchers.IO) {
            val f = File(dir, name)
            val now = System.currentTimeMillis()
            val cached = f.takeIf { it.exists() }
            if (cached != null && now - cached.lastModified() < maxAge) {
                runCatching { return@withContext Loaded(parse(cached.readText()), cached.lastModified(), false, null) }
            }
            try {
                val body = download(url)
                val parsed = parse(body) // valida prima di salvare
                val tmp = File(dir, "$name.tmp")
                tmp.writeText(body)
                tmp.renameTo(f)
                Loaded(parsed, System.currentTimeMillis(), false, null)
            } catch (e: Exception) {
                val msg = "Impossibile aggiornare (${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""})"
                if (cached != null && cached.exists()) {
                    runCatching { Loaded(parse(cached.readText()), cached.lastModified(), now - cached.lastModified() > ttl, msg) }
                        .getOrElse { throw RuntimeException(msg, e) }
                } else throw RuntimeException(msg, e)
            }
        }

    private fun download(url: String, accept: String = "application/json", readTimeout: Int = 20_000): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = readTimeout
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", accept)
            c.useCaches = false
            val code = c.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    private fun download(url: String): String = download(url, "application/json", 20_000).toString(Charsets.UTF_8)
}
