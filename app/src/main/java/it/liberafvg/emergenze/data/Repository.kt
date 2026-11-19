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
    }

    suspend fun ps(force: Boolean) = load("ps.json", URL_PS, TTL_PS, TTL_PS, Parsers::parsePs) // "force" non scavalca il limite di 5 min
    suspend fun farmacie(force: Boolean) = load("farmacie.json", URL_FARMACIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, Parsers::parseFarmacie)
    suspend fun guardie(force: Boolean) = load("guardie.json", URL_GUARDIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, { Corrections.applyGuardie(Parsers.parseGuardie(it), corrections) })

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

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            c.useCaches = false
            val code = c.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }
}
