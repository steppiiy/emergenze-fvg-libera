package it.liberafvg.emergenze.data

import android.content.Context
import it.liberafvg.emergenze.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId

/**
 * [stale]: i dati dinamici sono vecchi (si mostra «Dati non aggiornati»).
 * [richiedeAggiornamento]: qualche fonte secondaria (anagrafiche, parafarmacie) va ricontrollata
 * in sottofondo, senza segnalare nulla all'utente.
 */
data class Loaded<T>(
    val data: T,
    val fetchedAt: Long,
    val stale: Boolean,
    val error: String?,
    val richiedeAggiornamento: Boolean = false,
)

/**
 * Scarica i dati dalle fonti pubbliche con cache su file.
 * Nessun parametro personale (né posizione) viene mai inviato: le liste si scaricano intere.
 */
class Repository(
    filesDir: File,
    cacheDir: File,
    private val openAsset: (String) -> java.io.InputStream,
) {
    constructor(context: Context) : this(context.filesDir, context.cacheDir, { context.assets.open(it) })

    private val corrections: String? by lazy {
        runCatching { openAsset("corrections.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val dir = DatiStore.apri(filesDir, cacheDir)

    companion object {
        const val URL_PS = "https://servizionline.sanita.fvg.it/tempiAttesaService/tempiAttesaPs"
        const val URL_FARMACIE = "https://www.dati.friuliveneziagiulia.it/resource/jbxd-m6xe.json?\$limit=5000"
        const val URL_GUARDIE = "https://www.dati.friuliveneziagiulia.it/resource/my2j-r3t4.json?\$limit=1000"

        /** Pronto soccorso: mai più di una richiesta ogni 5 minuti (anche con "aggiorna"). */
        const val TTL_PS = 5 * 60 * 1000L
        /** Open data aggiornati una volta al giorno (01:00): cache 6 ore, aggiornamento manuale dopo 1 min. */
        const val TTL_OPEN = 6 * 60 * 60 * 1000L
        const val MIN_OPEN = 60 * 1000L
        const val USER_AGENT = "UtilitaFVG/${BuildConfig.VERSION_NAME} (Android; app open source non ufficiale)"

        const val URL_ANAGRAFICA = "https://www.mimit.gov.it/images/exportCSV/anagrafica_impianti_attivi.csv"
        const val URL_PREZZI = "https://www.mimit.gov.it/images/exportCSV/prezzo_alle_8.csv"
        const val URL_CRUSCOTTO = "https://cruscotto-italia.dati.gov.it/data/carburanti/"
        /** Prezzi MIMIT: al massimo un download al giorno. */
        const val TTL_CARB = CachePolicy.GIORNO_MS

        const val URL_PS_VENETO = VenetoPs.PORTAL
        const val URL_CATALOGO_FARMACIE = VenetoFarmacie.CATALOGO
        const val URL_TURNI_VE = VenetoFarmacie.PAGINA_TURNI
        private val VENETO_TUTTO = setOf("BL", "PD", "RO", "TV", "VE", "VI", "VR")
    }

    private val farmacieVenetoAsset: String? by lazy {
        runCatching { openAsset("farmacie_veneto.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val guardieVenetoAsset: String? by lazy {
        runCatching { openAsset("guardie_veneto.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val sloveniaAsset: String? by lazy {
        runCatching { openAsset("carburanti_slovenia.json").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val parafarmacieAsset: String? by lazy {
        runCatching { openAsset(Parafarmacie.ASSET).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val osmOrariAsset: String? by lazy {
        runCatching { openAsset(OsmOrariFarmacie.ASSET).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val orariPnAsset: String? by lazy {
        runCatching { openAsset(OrariPn.ASSET).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
    private val mappaProvinceFvg: Map<String, String> by lazy {
        val json = openAsset("comuni_aree.json").use { it.readBytes().toString(Charsets.UTF_8) }
        ProvinceFarmacie.mappaComuniFvg(Sconto.parseComuni(json))
    }

    fun psLocale(): Loaded<PsData>? {
        val fvg = DatiStore.leggi(File(dir, "ps.json"), TTL_PS, parse = Parsers::parsePs)
        val veneto = DatiStore.leggi(File(dir, "ps_veneto.json"), VenetoPs.TTL_MS, parse = ::psDaCacheVeneto)
        return fondePs(fvg, veneto).takeIf { it.data.list.isNotEmpty() }
    }

    /**
     * Aggiorna FVG e Veneto in parallelo. [onParziale] è chiamato quando una delle due fonti
     * ha un risultato, così l'interfaccia può mostrare i dati già arrivati.
     */
    suspend fun psAggiorna(force: Boolean = false, onParziale: (Loaded<PsData>) -> Unit = {}): Loaded<PsData> =
        withContext(Dispatchers.IO) {
            val lock = Mutex()
            var fvg = runCatching { DatiStore.leggi(File(dir, "ps.json"), TTL_PS, parse = Parsers::parsePs) }.getOrNull()
            var veneto = runCatching { DatiStore.leggi(File(dir, "ps_veneto.json"), VenetoPs.TTL_MS, parse = ::psDaCacheVeneto) }.getOrNull()
            suspend fun pubblica() {
                val m = fondePs(fvg, veneto)
                if (m.data.list.isNotEmpty()) onParziale(m)
            }
            coroutineScope {
                launch {
                    val r = runCatching { load("ps.json", URL_PS, TTL_PS, TTL_PS, Parsers::parsePs) }
                    lock.withLock { fvg = r.getOrNull() ?: fvg }
                    pubblica()
                }
                launch {
                    val r = runCatching { caricaPsVeneto(force) }
                    lock.withLock { veneto = r.getOrNull() ?: veneto }
                    pubblica()
                }
            }
            val out = fondePs(fvg, veneto)
            if (out.data.list.isEmpty() && out.error != null) throw RuntimeException(out.error)
            if (out.data.list.isEmpty()) throw RuntimeException("Impossibile aggiornare i Pronto Soccorso")
            out
        }

    fun farmacieLocale(province: Set<String>): Loaded<List<Farmacia>>? {
        leggiCompatte(province)?.let { return it }
        // Ogni fonte è indipendente: se una è rotta le altre (e i dati inclusi nell'app) si vedono lo stesso.
        val fvgRaw = runCatching { DatiStore.leggi(File(dir, "farmacie.json"), TTL_OPEN, parse = Parsers::parseFarmacie) }.getOrNull()
        val fvg = fvgRaw?.let { runCatching { it.copy(data = arricchisciFvg(it.data)) }.getOrNull() }
        val veneto = if ("VE" in province) runCatching { farmacieVenetoLocale() }.getOrNull() else null
        val para = runCatching { parafarmacieLocale(province) }.getOrNull()
        val fuso = fondeFarmacie(fvg, veneto, para, province)
        val filtrato = ProvinceFarmacie.filtra(fuso.data, province)
        if (filtrato.isEmpty()) return null
        // Non salvo come cache «compatta» finché mancano dati FVG freschi: servirebbe a poco e nasconderebbe l'aggiornamento.
        if (!fuso.richiedeAggiornamento) scriviCompatte(province, filtrato, fuso.fetchedAt)
        return fuso.copy(data = filtrato)
    }

    suspend fun farmacieAggiorna(
        force: Boolean = false,
        province: Set<String>,
        onParziale: (Loaded<List<Farmacia>>) -> Unit = {},
    ): Loaded<List<Farmacia>> =
        withContext(Dispatchers.IO) {
            val lock = Mutex()
            var fvg = runCatching { DatiStore.leggi(File(dir, "farmacie.json"), TTL_OPEN, parse = Parsers::parseFarmacie) }.getOrNull()
                ?.let { runCatching { it.copy(data = arricchisciFvg(it.data)) }.getOrNull() }
            var veneto = if ("VE" in province) runCatching { farmacieVenetoLocale() }.getOrNull() else null
            var para = runCatching { parafarmacieLocale(province) }.getOrNull()
            var erroreFvg: String? = null
            suspend fun pubblica() {
                val m = filtraFarmacie(fondeFarmacie(fvg, veneto, para, province, erroreFvg), province, scrivi = false)
                if (m.data.isNotEmpty()) onParziale(m)
            }
            // Mostra subito i dati già presenti (cache + istantanee incluse nell'app), poi aggiorna.
            pubblica()
            coroutineScope {
                launch {
                    val r = runCatching {
                        load("farmacie.json", URL_FARMACIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, Parsers::parseFarmacie)
                            .let { it.copy(data = arricchisciFvg(it.data)) }
                    }
                    lock.withLock {
                        fvg = r.getOrNull() ?: fvg
                        erroreFvg = r.exceptionOrNull()?.message ?: r.exceptionOrNull()?.javaClass?.simpleName
                    }
                    pubblica()
                }
                if ("VE" in province) {
                    launch {
                        val r = runCatching { caricaFarmacieVeneto(force) }
                        lock.withLock { veneto = r.getOrNull() ?: veneto }
                        pubblica()
                    }
                }
                launch {
                    val r = runCatching { caricaParafarmacie(force, province) }
                    lock.withLock { para = r.getOrNull() ?: para }
                    pubblica()
                }
            }
            val out = filtraFarmacie(fondeFarmacie(fvg, veneto, para, province, erroreFvg), province)
            if (out.data.isEmpty() && out.error != null) throw RuntimeException(out.error)
            if (out.data.isEmpty()) throw RuntimeException("Impossibile aggiornare le farmacie")
            out
        }

    fun guardieLocale(): Loaded<List<GuardiaMedica>>? {
        val fvg = DatiStore.leggi(File(dir, "guardie.json"), TTL_OPEN) {
            Corrections.applyGuardie(Parsers.parseGuardie(it), corrections)
        }
        val veneto = Loaded(parseGuardieVenetoAsset(), System.currentTimeMillis(), false, null)
            .takeIf { it.data.isNotEmpty() }
        return fondeListe(fvg, veneto).takeIf { it.data.isNotEmpty() }
    }

    suspend fun guardieAggiorna(force: Boolean = false, onParziale: (Loaded<List<GuardiaMedica>>) -> Unit = {}): Loaded<List<GuardiaMedica>> =
        withContext(Dispatchers.IO) {
            val veneto = Loaded(parseGuardieVenetoAsset(), System.currentTimeMillis(), false, null)
                .takeIf { it.data.isNotEmpty() }
            if (veneto != null) onParziale(fondeListe(null, veneto))
            val fvg = runCatching {
                load("guardie.json", URL_GUARDIE, TTL_OPEN, if (force) MIN_OPEN else TTL_OPEN, {
                    Corrections.applyGuardie(Parsers.parseGuardie(it), corrections)
                })
            }
            val out = fondeListe(fvg.getOrNull(), veneto, fvg.exceptionOrNull()?.message)
            if (out.data.isEmpty() && out.error != null) throw RuntimeException(out.error)
            if (out.data.isEmpty()) throw RuntimeException("Impossibile aggiornare le guardie mediche")
            out
        }

    /** Province italiane scelte per il carburante (vuoto = solo Slovenia). */
    private fun provinceItalianeCarburanti(province: Set<String>?): Set<String> =
        ProvinceCarburanti.sigleItaliane(province ?: ProvinceFarmacie.SIGLE)

    private fun chiaveCopertura(sigle: Set<String>): String = sigle.toSortedSet().joinToString("_")

    private val rawAnag get() = File(dir, "mimit_anagrafica.csv")
    private val rawPrezzi get() = File(dir, "mimit_prezzi.csv")

    private fun rawFreschi(now: Long): Boolean {
        val a = rawAnag
        val p = rawPrezzi
        if (!a.exists() || a.length() == 0L || !p.exists() || p.length() == 0L) return false
        return now - minOf(a.lastModified(), p.lastModified()) < TTL_CARB
    }

    /** Legge i CSV grezzi salvati e tiene solo le province scelte. */
    private fun daRaw(sigle: Set<String>): CarburantiData? {
        if (sigle.isEmpty()) return CarburantiData(null, "mimit", emptyList(), CachePolicy.CARBURANTI_SCHEMA, "", false)
        if (!rawAnag.exists() || !rawPrezzi.exists()) return null
        return runCatching {
            val a = rawAnag.bufferedReader(charsetDaFile(rawAnag)).use { it.readText() }
            val p = rawPrezzi.bufferedReader(charsetDaFile(rawPrezzi)).use { it.readText() }
            MimitParser.parseCsv(a, p, sigle)
        }.getOrNull()
    }

    private fun italiaLocale(province: Set<String>?): Loaded<CarburantiData>? {
        val sigle = provinceItalianeCarburanti(province)
        if (sigle.isEmpty()) return null
        val now = System.currentTimeMillis()
        if (rawAnag.exists() && rawPrezzi.exists()) {
            val data = daRaw(sigle) ?: return null
            val at = minOf(rawAnag.lastModified(), rawPrezzi.lastModified())
            return Loaded(data, at, !rawFreschi(now), null)
        }
        // Aggiornamento dalla 0.7.4: c'è solo la cache già filtrata (FVG e Veneto).
        val f = File(dir, "carburanti.json")
        val cached = DatiStore.leggi(f, TTL_CARB, now, MimitParser::fromJson) ?: return null
        val vecchia = cached.data
        val copre = CachePolicy.carburantiCacheCompleta(vecchia) &&
            sigle.all { it in ProvinceFarmacie.SIGLE_IT || it in VENETO_TUTTO }
        val impianti = if (copre) vecchia.impianti.filter { MimitParser.siglaProvincia(it.provincia) in sigle } else emptyList()
        val fresca = copre && CachePolicy.carburantiUsaCacheFresca(vecchia, cached.fetchedAt, now)
        return Loaded(vecchia.copy(impianti = impianti), cached.fetchedAt, !fresca, null)
    }

    fun carburantiLocale(province: Set<String>?, preferiti: Set<String> = emptySet()): Loaded<CarburantiData>? {
        val scelte = province ?: ProvinceFarmacie.SIGLE
        val it = italiaLocale(scelte)
        val si = if (ProvinceCarburanti.vuoleSlovenia(scelte)) sloveniaLocale() else null
        return applicaFiltroCarburanti(fondeCarburanti(it, si), scelte, preferiti)
    }

    fun carburantiVaAggiornato(force: Boolean, locale: Loaded<CarburantiData>?, province: Set<String>? = null): Boolean {
        if (force || locale == null) return true
        val scelte = province ?: ProvinceFarmacie.SIGLE
        val now = System.currentTimeMillis()
        val sigle = provinceItalianeCarburanti(scelte)
        val itOk = if (sigle.isEmpty()) true else {
            if (rawAnag.exists()) rawFreschi(now) else italiaLocale(scelte)?.stale == false
        }
        val siOk = if (!ProvinceCarburanti.vuoleSlovenia(scelte)) true else {
            val siFile = File(dir, "carburanti_slovenia.json")
            siFile.exists() && siFile.length() > 0L && GorivaSi.cacheFresca(siFile.lastModified(), now)
        }
        return !itOk || !siOk
    }

    suspend fun carburantiAggiorna(force: Boolean = false, province: Set<String>? = null): Loaded<CarburantiData> = withContext(Dispatchers.IO) {
        val scelte = province ?: ProvinceFarmacie.SIGLE
        val sigle = provinceItalianeCarburanti(scelte)
        val it = if (sigle.isEmpty()) null else aggiornaCarburantiItalia(force, sigle)
        val si = if (!ProvinceCarburanti.vuoleSlovenia(scelte)) null else runCatching { aggiornaSlovenia(force) }.getOrElse { err ->
            sloveniaLocale()?.copy(stale = true, error = err.message) ?: throw err
        }
        fondeCarburanti(it, si)
            ?: throw RuntimeException("Impossibile aggiornare i distributori")
    }

    private fun aggiornaCarburantiItalia(force: Boolean, sigle: Set<String>): Loaded<CarburantiData>? {
        val now = System.currentTimeMillis()
        if (!force && rawFreschi(now)) {
            daRaw(sigle)?.let { return Loaded(it, minOf(rawAnag.lastModified(), rawPrezzi.lastModified()), false, null) }
        }
        if (!force && !rawAnag.exists()) {
            val locale = italiaLocale(sigle)
            if (locale != null && !locale.stale) return locale
        }
        return try {
            val anag = download(URL_ANAGRAFICA, accept = "text/csv,text/plain,*/*", readTimeout = 60_000)
            val prezzi = download(URL_PREZZI, accept = "text/csv,text/plain,*/*", readTimeout = 60_000)
            val data = MimitParser.parseCsv(decodeCsv(anag), decodeCsv(prezzi), sigle)
            if (data.impianti.isEmpty() && !decodeCsv(anag).contains("|")) {
                throw RuntimeException("File MIMIT non riconosciuto")
            }
            scriviRaw(rawAnag, anag)
            scriviRaw(rawPrezzi, prezzi)
            Loaded(data, System.currentTimeMillis(), false, null)
        } catch (e: Exception) {
            val msg = "Impossibile aggiornare (${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""})"
            val locale = italiaLocale(sigle)
            if (locale != null && locale.data.impianti.isNotEmpty()) {
                locale.copy(stale = true, error = msg)
            } else {
                try {
                    val parziale = scaricaCruscotto()
                    scriviCacheCarburanti(File(dir, "carburanti.json"), parziale)
                    Loaded(parziale.copy(impianti = parziale.impianti.filter { MimitParser.siglaProvincia(it.provincia) in sigle }),
                        System.currentTimeMillis(), true,
                        "Dati parziali (solo FVG, fonte alternativa). Al prossimo avvio si ritenta il file ufficiale. $msg")
                } catch (e2: Exception) {
                    throw RuntimeException(e.message ?: e2.message, e)
                }
            }
        }
    }

    private fun scriviRaw(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (f.exists()) f.delete()
        tmp.renameTo(f)
    }

    private fun scriviCacheCarburanti(f: File, data: CarburantiData) {
        val tmp = File(f.parentFile, "carburanti.json.tmp")
        tmp.writeText(MimitParser.toJson(data))
        if (f.exists()) f.delete()
        tmp.renameTo(f)
    }

    private fun scaricaCruscotto(): CarburantiData {
        // Solo comuni FVG: una richiesta HTTP ciascuno sarebbe troppo lenta per tutto il Veneto.
        val json = openAsset("comuni_aree.json").use { it.readBytes().toString(Charsets.UTF_8) }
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
            runCatching {
                val data = OsmRicarica.parse(f.readText())
                if (OsmRicarica.copreAreaAttuale(data)) return data
            }
        }
        return OsmRicarica.parse(openAsset("osm_ricarica_fvg.json").use { it.readBytes().toString(Charsets.UTF_8) })
    }

    /**
     * Al primo avvio del giorno (calendario Europe/Rome) prova a scaricare l'elenco OSM di FVG e Veneto.
     * Se la cache in memoria non copre ancora le due regioni (es. restata dalla 0.2.1), si ritenta
     * anche nello stesso giorno e, se lo scaricamento fallisce, si usa l'istantanea inclusa nell'app.
     * Un solo tentativo al giorno quando la cache è già completa.
     */
    suspend fun osmPerAvvio(oggi: java.time.LocalDate, ultimoTentativo: java.time.LocalDate?): Pair<OsmRicaricaData, java.time.LocalDate?> =
        withContext(Dispatchers.IO) {
            val fileCache = File(dir, "osm_ricarica.json").takeIf { it.exists() && it.length() > 0L }
                ?.let { runCatching { OsmRicarica.parse(it.readText()) }.getOrNull() }
            val fileCompleta = fileCache != null && OsmRicarica.copreAreaAttuale(fileCache)
            val locale = if (fileCompleta) fileCache!! else osmDaAssetOCache()
            if (!OsmRicarica.deveAggiornare(ultimoTentativo, oggi, cacheCopreArea = fileCompleta)) {
                return@withContext locale to ultimoTentativo
            }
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


    private fun parseGuardieVenetoAsset(): List<GuardiaMedica> {
        val json = guardieVenetoAsset ?: return emptyList()
        return VenetoGuardie.parse(json)
    }

    private fun caricaPsVeneto(force: Boolean): Loaded<PsData> {
        val f = File(dir, "ps_veneto.json")
        val now = System.currentTimeMillis()
        val cached = DatiStore.leggi(f, VenetoPs.TTL_MS, now, ::psDaCacheVeneto)
        if (!force && cached != null && !cached.stale) return cached
        try {
            val (list, aggiornato) = scaricaPsVeneto()
            if (list.isEmpty()) throw RuntimeException("Nessun Pronto Soccorso nel portale del Veneto")
            val payload = psACacheVeneto(list, aggiornato)
            val tmp = File(dir, "ps_veneto.json.tmp")
            tmp.writeText(payload)
            if (f.exists()) f.delete()
            tmp.renameTo(f)
            return Loaded(PsData(null, list, aggiornato), System.currentTimeMillis(), false, null)
        } catch (e: Exception) {
            val msg = "Pronto Soccorso Veneto: ${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""}"
            if (cached != null) return cached.copy(stale = true, error = msg)
            throw RuntimeException(msg, e)
        }
    }

    private fun testataCache(f: File, max: Int = 512): String? {
        if (!f.exists() || f.length() <= 0L) return null
        return runCatching {
            f.bufferedReader().use { r ->
                val buf = CharArray(max)
                val n = r.read(buf)
                if (n <= 0) "" else String(buf, 0, n)
            }
        }.getOrNull()
    }

    private fun farmacieVenetoLocale(): Loaded<List<Farmacia>>? {
        val cache = File(dir, "farmacie_veneto.json")
        val now = System.currentTimeMillis()
        val cacheUsabile = cache.exists() && VenetoFarmacie.cacheAmmessa(testataCache(cache) ?: "")
        val anagCache = if (cacheUsabile)
            DatiStore.leggi(cache, VenetoFarmacie.TTL_ANAGRAFE_MS, now, VenetoFarmacie::fromCacheJson)
        else null
        val anag = when {
            anagCache != null -> anagCache
            else -> {
                val asset = farmacieVenetoAsset ?: return null
                Loaded(VenetoFarmacie.fromCacheJson(asset), 0L, false, null)
            }
        }
        val turniFile = File(dir, "turni_venezia.json")
        val turni = DatiStore.leggi(turniFile, VenetoFarmacie.TTL_TURNI_MS, now, VenetoFarmacie::parseTurni)
        val list = if (turni != null) VenetoFarmacie.applicaTurni(anag.data, turni.data) else anag.data
        if (list.isEmpty()) return null
        val stale = anag.stale || (turni?.stale == true)
        return Loaded(list, maxOf(anag.fetchedAt, turni?.fetchedAt ?: 0L), stale, anag.error)
    }

    private fun scaricaPsVeneto(): Pair<List<ProntoSoccorso>, Long?> {
        val tutti = ArrayList<ProntoSoccorso>()
        var maxAgg: Long? = null
        var primo = true
        for (ulss in VenetoPs.ULSS) {
            var page = 1
            var pagine = 1
            while (page <= pagine) {
                if (!primo) Thread.sleep(VenetoPs.PAUSA_MS)
                primo = false
                val html = download(VenetoPs.urlPagina(ulss, page), accept = "text/html,application/xhtml+xml,*/*", readTimeout = 30_000)
                    .toString(Charsets.UTF_8)
                val parsed = VenetoPs.parsePagina(html, ulss)
                tutti += parsed.elenco
                if (parsed.aggiornatoMs != null && (maxAgg == null || parsed.aggiornatoMs > maxAgg!!)) {
                    maxAgg = parsed.aggiornatoMs
                }
                pagine = VenetoPs.pagineNecessarie(parsed)
                page++
            }
        }
        val visti = HashSet<String>()
        val unici = tutti.filter { visti.add(it.id) }
        return unici to maxAgg
    }

    private fun psACacheVeneto(list: List<ProntoSoccorso>, aggiornato: Long?): String {
        // Cache minimale: si rigenera dal portale; qui basta per rileggere in attesa del prossimo giro.
        val arr = org.json.JSONArray()
        for (ps in list) {
            val codes = org.json.JSONArray()
            for (c in ps.codes) {
                codes.put(org.json.JSONObject()
                    .put("name", c.name).put("rgb", c.rgb).put("priority", c.priority)
                    .put("waiting", c.waiting).put("inVisit", c.inVisit))
            }
            arr.put(org.json.JSONObject()
                .put("id", ps.id).put("name", ps.name).put("azienda", ps.azienda)
                .put("struttura", ps.struttura).put("address", ps.address).put("comune", ps.comune)
                .put("info", ps.info).put("lat", ps.lat ?: org.json.JSONObject.NULL)
                .put("lon", ps.lon ?: org.json.JSONObject.NULL)
                .put("stagionale", ps.stagionale).put("ppi", ps.ppi)
                .put("codes", codes))
        }
        return org.json.JSONObject().put("aggiornato", aggiornato ?: org.json.JSONObject.NULL).put("elenco", arr).toString()
    }

    private fun psDaCacheVeneto(json: String): PsData {
        val root = org.json.JSONObject(json)
        val aggiornato = if (root.isNull("aggiornato")) null else root.optLong("aggiornato").takeIf { it > 0 }
        val arr = root.optJSONArray("elenco") ?: org.json.JSONArray()
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            fun s(k: String) = if (!o.has(k) || o.isNull(k)) null else clean(o.opt(k)?.toString())
            val codesArr = o.optJSONArray("codes") ?: org.json.JSONArray()
            val codes = (0 until codesArr.length()).map { c ->
                val cc = codesArr.getJSONObject(c)
                val w = cc.optInt("waiting"); val v = cc.optInt("inVisit")
                ColorCode(cc.optString("name"), cc.optString("rgb"), cc.optInt("priority"), w + v, v, w, "")
            }
            val lat = if (o.has("lat") && !o.isNull("lat")) o.optDouble("lat") else Double.NaN
            val lon = if (o.has("lon") && !o.isNull("lon")) o.optDouble("lon") else Double.NaN
            ProntoSoccorso(
                id = s("id") ?: "ve:ps:$i",
                name = s("name") ?: "Pronto Soccorso",
                azienda = s("azienda") ?: "",
                struttura = s("struttura") ?: "",
                address = s("address"),
                comune = s("comune"),
                phone = null,
                info = s("info"),
                lat = lat.takeIf { !it.isNaN() },
                lon = lon.takeIf { !it.isNaN() },
                totalPatients = codes.sumOf { it.total },
                codes = codes,
                regione = "VENETO",
                stagionale = o.optBoolean("stagionale"),
                ppi = o.optBoolean("ppi"),
                pubblicaMinuti = false,
            )
        }
        return PsData(null, list, aggiornato)
    }

    private fun caricaFarmacieVeneto(force: Boolean): Loaded<List<Farmacia>> {
        val anag = anagrafeVeneto(force)
        val turni = runCatching { turniVenezia(force) }.getOrNull()
        val list = if (turni != null) VenetoFarmacie.applicaTurni(anag.data, turni) else anag.data
        val err = listOfNotNull(anag.error, if (turni == null && anag.error == null) null else null)
        return Loaded(list, anag.fetchedAt, anag.stale, anag.error)
    }

    private fun anagrafeVeneto(force: Boolean): Loaded<List<Farmacia>> {
        val f = File(dir, "farmacie_veneto.json")
        val now = System.currentTimeMillis()
        val cacheUsabile = f.exists() && VenetoFarmacie.cacheAmmessa(testataCache(f) ?: "")
        val cached = if (cacheUsabile)
            DatiStore.leggi(f, VenetoFarmacie.TTL_ANAGRAFE_MS, now, VenetoFarmacie::fromCacheJson)
        else null
        if (!force && cached != null && !cached.stale) return cached
        // Il CSV nazionale del Ministero pesa circa 11 MB: si scarica solo se manca
        // un'anagrafe utilizzabile (cache scaduta o, in assenza di cache, l'istantanea nell'app).
        if (!force && cached == null) {
            val asset = farmacieVenetoAsset
            if (asset != null) {
                val list = VenetoFarmacie.fromCacheJson(asset)
                if (list.isNotEmpty()) return Loaded(list, 0L, false, null)
            }
        }
        try {
            val cat = download(VenetoFarmacie.CATALOGO, accept = "text/html,application/xhtml+xml,*/*", readTimeout = 30_000)
                .toString(Charsets.UTF_8)
            val url = VenetoFarmacie.scopriUrlCsv(cat) ?: throw RuntimeException("Catalogo Ministero senza file FRM_FARMA_5")
            val tmpCsv = File(dir, "farmacie_ministero.csv.tmp")
            try {
                downloadToFile(url, tmpCsv, accept = "text/csv,text/plain,*/*", readTimeout = 90_000)
                val list = tmpCsv.bufferedReader(charsetDaFile(tmpCsv)).use {
                    VenetoFarmacie.parseCsv(it, LocalDate.now(ZoneId.of("Europe/Rome")))
                }
                if (list.isEmpty()) throw RuntimeException("Nessuna farmacia della provincia di Venezia nel file del Ministero")
                val fileName = url.substringAfterLast('/')
                val payload = VenetoFarmacie.toCacheJson(list, fileName)
                val tmp = File(dir, "farmacie_veneto.json.tmp")
                tmp.writeText(payload)
                if (f.exists()) f.delete()
                tmp.renameTo(f)
                return Loaded(list, System.currentTimeMillis(), false, null)
            } finally {
                if (tmpCsv.exists()) tmpCsv.delete()
            }
        } catch (e: Exception) {
            val msg = "Anagrafe farmacie Veneto: ${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""}"
            if (cached != null) return cached.copy(stale = true, error = msg)
            val asset = farmacieVenetoAsset
            if (asset != null) return Loaded(VenetoFarmacie.fromCacheJson(asset), 0L, true, msg)
            throw RuntimeException(msg, e)
        }
    }

    private fun turniVenezia(force: Boolean): VenetoFarmacie.TurniSettimana? {
        val f = File(dir, "turni_venezia.json")
        val now = System.currentTimeMillis()
        val cached = f.takeIf { it.exists() && it.length() > 0L }
        val parsedCache = cached?.let { runCatching { VenetoFarmacie.parseTurni(it.readText()) }.getOrNull() }
        val cacheOk = parsedCache != null &&
            now - (cached?.lastModified() ?: 0L) < VenetoFarmacie.TTL_TURNI_MS &&
            (parsedCache.to == null || !LocalDate.now(ZoneId.of("Europe/Rome")).isAfter(parsedCache.to))
        if (!force && cacheOk) return parsedCache
        try {
            val sess = sessioneGet(VenetoFarmacie.PAGINA_TURNI, "text/html,application/xhtml+xml,*/*")
            val href = VenetoFarmacie.hrefExportJson(sess.body) ?: throw RuntimeException("Pagina turni Venezia senza export JSON")
            val exp = sessioneGet(href, "application/json,text/plain,*/*", sess.cookies)
            val parsed = VenetoFarmacie.parseTurni(exp.body)
            val tmp = File(dir, "turni_venezia.json.tmp")
            tmp.writeText(exp.body)
            if (f.exists()) f.delete()
            tmp.renameTo(f)
            return parsed
        } catch (_: Exception) {
            return parsedCache
        }
    }

    private data class Sessione(val body: String, val cookies: List<String>)

    /** GET con cookie di sessione solo in memoria (non persistiti). Gestisce i redirect a mano. */
    private fun sessioneGet(url0: String, accept: String, cookiesIn: List<String> = emptyList()): Sessione {
        var url = url0
        val cookies = cookiesIn.toMutableList()
        repeat(6) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", USER_AGENT)
                c.setRequestProperty("Accept", accept)
                if (cookies.isNotEmpty()) c.setRequestProperty("Cookie", cookies.joinToString("; "))
                c.useCaches = false
                val code = c.responseCode
                raccogliCookie(c, cookies)
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw RuntimeException("HTTP $code senza Location")
                    url = assolutizza(url, loc)
                    return@repeat
                }
                if (code !in 200..299) throw RuntimeException("HTTP $code")
                val body = c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
                return Sessione(body, cookies)
            } finally {
                c.disconnect()
            }
        }
        throw RuntimeException("Troppi redirect")
    }

    private fun raccogliCookie(c: HttpURLConnection, jar: MutableList<String>) {
        var i = 0
        while (i < 64) {
            val value = c.getHeaderField(i) ?: break
            val key = c.getHeaderFieldKey(i)
            if (key != null && key.equals("Set-Cookie", true)) {
                val nv = value.substringBefore(';').trim()
                if ('=' in nv) {
                    val name = nv.substringBefore('=')
                    jar.removeAll { it.substringBefore('=') == name }
                    jar += nv
                }
            }
            i++
        }
    }

    private fun assolutizza(base: String, loc: String): String {
        return when {
            loc.startsWith("http") -> loc
            loc.startsWith("/") -> {
                val u = URL(base)
                "${u.protocol}://${u.host}${if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""}$loc"
            }
            else -> URL(URL(base), loc).toString()
        }
    }

    private fun fondePs(a: Loaded<PsData>?, b: Loaded<PsData>?, extraError: String? = null): Loaded<PsData> {
        val list = (a?.data?.list.orEmpty()) + (b?.data?.list.orEmpty())
        val err = listOfNotNull(a?.error, b?.error, extraError).joinToString(" · ").ifBlank { null }
        val fetched = listOfNotNull(a?.fetchedAt, b?.fetchedAt).maxOrNull() ?: System.currentTimeMillis()
        val stale = (a?.stale == true) || (b?.stale == true) || a == null || b == null
        return Loaded(PsData(a?.data?.updatedEpochMs, list, b?.data?.venetoUpdatedEpochMs ?: b?.fetchedAt), fetched, stale, err)
    }

    /**
     * Unisce FVG, Veneto e parafarmacie.
     * «Dati non aggiornati» riguarda solo i dati che cambiano ogni giorno (FVG, o i turni di Venezia se
     * sono le uniche province scelte). Anagrafiche e parafarmacie si ricontrollano in sottofondo
     * ([Loaded.richiedeAggiornamento]) ma non fanno comparire avvisi.
     */
    internal fun fondeFarmacie(
        fvg: Loaded<List<Farmacia>>?,
        veneto: Loaded<List<Farmacia>>?,
        para: Loaded<List<Farmacia>>?,
        province: Set<String>,
        erroreFvg: String? = null,
    ): Loaded<List<Farmacia>> {
        val vuoleFvg = ProvinceFarmacie.sigleItaliane(province).any { it != "VE" }
        val dati = fvg?.data.orEmpty() + veneto?.data.orEmpty() + para?.data.orEmpty()
        val fetched = when {
            vuoleFvg -> fvg?.fetchedAt ?: 0L
            veneto != null -> veneto.fetchedAt
            else -> para?.fetchedAt ?: 0L
        }
        val stale = if (vuoleFvg) (fvg == null || fvg.stale) else (veneto == null || veneto.stale)
        val richiede = stale || (veneto?.stale == true) || para == null || para.stale
        val errore = if (vuoleFvg) (erroreFvg ?: fvg?.error) else veneto?.error
        val msg = errore?.let { if (it.startsWith("Impossibile")) it else "Impossibile aggiornare ($it)" }
        return Loaded(dati, fetched, stale, msg, richiede)
    }

    fun preparaOrariExtra(list: List<Farmacia>): OrariExtra {
        val file = File(dir, OrariAbituali.FILE)
        val precedenti = OrariAbituali.leggi(file)
        val aggiornati = OrariAbituali.aggiornaCon(list, precedenti)
        if (aggiornati != precedenti) OrariAbituali.scrivi(file, aggiornati)
        val osm = OsmOrariFarmacie.mappaPer(list, osmOrariArchivio())
        val pn = orariPnAsset?.let { runCatching { OrariPn.parse(it) }.getOrDefault(emptyMap()) } ?: emptyMap()
        val manuali = OrariManuali.leggi(File(dir, OrariManuali.FILE))
        return OrariExtra(aggiornati, osm, pn, manuali)
    }

    fun salvaOrariManuali(id: String, giorni: Map<Int, String>): Map<String, Map<Int, String>> {
        val file = File(dir, OrariManuali.FILE)
        val next = OrariManuali.leggi(file).toMutableMap()
        next[id] = (1..7).associateWith { giorni[it] ?: "" }
        OrariManuali.scrivi(file, next)
        return next
    }

    fun cancellaOrariManuali(id: String): Map<String, Map<Int, String>> {
        val file = File(dir, OrariManuali.FILE)
        val next = OrariManuali.leggi(file).toMutableMap()
        next.remove(id)
        OrariManuali.scrivi(file, next)
        return next
    }

    private fun osmOrariArchivio(): OsmOrariFarmacie.Archivio {
        val f = File(dir, OsmOrariFarmacie.CACHE)
        if (f.exists() && f.length() > 0L) {
            runCatching { return OsmOrariFarmacie.parse(f.readText()) }
        }
        val asset = osmOrariAsset ?: return OsmOrariFarmacie.Archivio("", emptyList())
        return runCatching { OsmOrariFarmacie.parse(asset) }.getOrDefault(OsmOrariFarmacie.Archivio("", emptyList()))
    }

    private fun parafarmacieLocale(province: Set<String>): Loaded<List<Farmacia>>? {
        val f = File(dir, "parafarmacie.json")
        val now = System.currentTimeMillis()
        if (f.exists() && f.length() > 0L) {
            val cached = runCatching {
                Parafarmacie.fromAssetOrCache(f.readText(), province)
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                val stale = now - f.lastModified() >= Parafarmacie.TTL_MS
                return Loaded(cached, f.lastModified(), stale, null)
            }
        }
        val asset = parafarmacieAsset ?: return null
        val list = runCatching { Parafarmacie.fromAssetOrCache(asset, province) }.getOrDefault(emptyList())
        if (list.isEmpty()) return null
        return Loaded(list, 0L, false, null)
    }

    private fun caricaParafarmacie(force: Boolean, province: Set<String>): Loaded<List<Farmacia>> {
        val f = File(dir, "parafarmacie.json")
        val now = System.currentTimeMillis()
        val locale = parafarmacieLocale(province)
        // Istantanea o cache ancora valida: niente download del CSV nazionale.
        if (!force && locale != null && !locale.stale) return locale
        try {
            val cat = download(Parafarmacie.CATALOGO, accept = "text/html,application/xhtml+xml,*/*", readTimeout = 30_000)
                .toString(Charsets.UTF_8)
            val url = Parafarmacie.scopriUrlCsv(cat) ?: throw RuntimeException("Catalogo Ministero senza file FRM_PFARMA_7")
            val tmpCsv = File(dir, "parafarmacie_ministero.csv.tmp")
            try {
                downloadToFile(url, tmpCsv, accept = "text/csv,text/plain,*/*", readTimeout = 90_000)
                val scelte = province.map { it.uppercase() }.filter { it in Parafarmacie.PROVINCE }.toSet()
                    .ifEmpty { Parafarmacie.PROVINCE }
                val tutte = tmpCsv.bufferedReader(charsetDaFile(tmpCsv)).use {
                    Parafarmacie.parseCsv(it, scelte, java.time.LocalDate.now(java.time.ZoneId.of("Europe/Rome")))
                }
                if (tutte.isEmpty()) throw RuntimeException("Nessuna parafarmacia nelle province coperte nel file del Ministero")
                val payload = Parafarmacie.toCacheJson(tutte, url.substringAfterLast('/'))
                val tmp = File(dir, "parafarmacie.json.tmp")
                tmp.writeText(payload)
                if (f.exists()) f.delete()
                tmp.renameTo(f)
                return Loaded(tutte, now, false, null)
            } finally {
                if (tmpCsv.exists()) tmpCsv.delete()
            }
        } catch (e: Exception) {
            val msg = "Parafarmacie: ${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""}"
            if (locale != null) return locale.copy(stale = true, error = msg)
            throw RuntimeException(msg, e)
        }
    }

        private fun <T> fondeListe(a: Loaded<List<T>>?, b: Loaded<List<T>>?, extraError: String? = null): Loaded<List<T>> {
        val err = listOfNotNull(a?.error, b?.error, extraError).joinToString(" · ").ifBlank { null }
        val fetched = listOfNotNull(a?.fetchedAt, b?.fetchedAt).maxOrNull() ?: System.currentTimeMillis()
        val stale = (a?.stale == true) || (b?.stale == true) || a == null || b == null
        return Loaded((a?.data.orEmpty()) + (b?.data.orEmpty()), fetched, stale, err)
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

    /** Riconosce UTF-8 (con o senza BOM) oppure ISO-8859-1, guardando solo l'inizio del file. */
    private fun charsetDaFile(f: File): Charset {
        val buf = ByteArray(minOf(8192L, f.length()).toInt().coerceAtLeast(0))
        f.inputStream().use { input ->
            var off = 0
            while (off < buf.size) {
                val n = input.read(buf, off, buf.size - off)
                if (n <= 0) break
                off += n
            }
        }
        if (buf.size >= 3 && buf[0] == 0xEF.toByte() && buf[1] == 0xBB.toByte() && buf[2] == 0xBF.toByte()) {
            return Charsets.UTF_8
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(buf))
            Charsets.UTF_8
        } catch (_: Exception) {
            Charsets.ISO_8859_1
        }
    }

    private fun downloadToFile(url: String, dest: File, accept: String, readTimeout: Int) {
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
            val tmp = File(dest.parentFile, dest.name + ".part")
            c.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            c.disconnect()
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

    private fun arricchisciFvg(list: List<Farmacia>): List<Farmacia> =
        list.map { ProvinceFarmacie.assegna(it, mappaProvinceFvg) }

    private fun filtraFarmacie(fuso: Loaded<List<Farmacia>>, province: Set<String>, scrivi: Boolean = true): Loaded<List<Farmacia>> {
        val filtrato = ProvinceFarmacie.filtra(fuso.data, province)
        // Cache compatta solo con dati FVG freschi (non con la sola istantanea).
        if (scrivi && filtrato.isNotEmpty() && !fuso.stale && !fuso.richiedeAggiornamento && fuso.fetchedAt > 0L) scriviCompatte(province, filtrato, fuso.fetchedAt)
        return fuso.copy(data = filtrato)
    }

    fun leggiPreferitiFarmacie(): List<Farmacia> {
        val f = File(dir, "preferiti_farmacie.json")
        if (!f.exists() || f.length() == 0L) return emptyList()
        return runCatching { FarmacieCompatte.fromJson(f.readText()).third }.getOrDefault(emptyList())
    }

    fun allineaPreferitiFarmacie(ids: Set<String>, tutte: List<Farmacia>) {
        val next = FarmacieCompatte.allineaPreferiti(ids, tutte, leggiPreferitiFarmacie())
        scriviPreferitiFarmacie(next)
    }

    fun aggiornaUnPreferito(f: Farmacia, aggiunto: Boolean) {
        val prev = leggiPreferitiFarmacie()
        val next = if (aggiunto) prev.filter { it.id != f.id } + f else prev.filter { it.id != f.id }
        scriviPreferitiFarmacie(next)
    }

    fun invalidaFarmacieFiltrate() {
        File(dir, "farmacie_filtrate.json").delete()
    }

    private fun scriviPreferitiFarmacie(list: List<Farmacia>) {
        val f = File(dir, "preferiti_farmacie.json")
        val tmp = File(dir, "preferiti_farmacie.json.tmp")
        tmp.writeText(FarmacieCompatte.toJson(list, FarmacieCompatte.COPERTURA_PREFERITI))
        if (f.exists()) f.delete()
        tmp.renameTo(f)
    }

    private fun leggiCompatte(province: Set<String>): Loaded<List<Farmacia>>? {
        val f = File(dir, "farmacie_filtrate.json")
        if (!f.exists() || f.length() == 0L) return null
        return runCatching {
            val attesa = ProvinceFarmacie.copertura(province) + "+PF"
            val (fetched, list) = FarmacieCompatte.fromJsonSeCopertura(f.readText(), attesa) ?: return null
            val at = if (fetched > 0L) fetched else f.lastModified()
            val stale = System.currentTimeMillis() - at >= TTL_OPEN
            Loaded(list, at, stale, null)
        }.getOrNull()
    }

    private fun scriviCompatte(province: Set<String>, list: List<Farmacia>, fetchedAt: Long) {
        val f = File(dir, "farmacie_filtrate.json")
        val tmp = File(dir, "farmacie_filtrate.json.tmp")
        tmp.writeText(FarmacieCompatte.toJson(list, ProvinceFarmacie.copertura(province) + "+PF", fetchedAt))
        if (f.exists()) f.delete()
        tmp.renameTo(f)
    }

    private fun sloveniaLocale(): Loaded<List<Impianto>>? {
        val f = File(dir, "carburanti_slovenia.json")
        val now = System.currentTimeMillis()
        val cached = DatiStore.leggi(f, GorivaSi.TTL_MS, now, MimitParser::fromJson)
        if (cached != null) {
            val list = GorivaSi.fromCache(cached.data) ?: cached.data.impianti.filter { it.inSlovenia }
            if (list.isEmpty()) return null
            return Loaded(list, cached.fetchedAt, !GorivaSi.cacheFresca(cached.fetchedAt, now), cached.error)
        }
        val asset = sloveniaAsset ?: return null
        val data = runCatching { MimitParser.fromJson(asset) }.getOrNull() ?: return null
        val list = GorivaSi.fromCache(data) ?: data.impianti.filter { it.inSlovenia }
        if (list.isEmpty()) return null
        return Loaded(list, 0L, true, null)
    }

    private fun aggiornaSlovenia(force: Boolean): Loaded<List<Impianto>> {
        val locale = sloveniaLocale()
        if (!force && locale != null && !locale.stale && locale.fetchedAt > 0L) return locale
        return try {
            val tutti = ArrayList<Impianto>()
            for (c in GorivaSi.CENTRI) {
                var page = 1
                var guardia = 0
                while (guardia++ < 8) {
                    val body = download(GorivaSi.urlRicerca(c, page), accept = "application/json", readTimeout = 20_000)
                        .toString(Charsets.UTF_8)
                    val pag = GorivaSi.parsePagina(body)
                    tutti += pag.impianti
                    if (pag.next == null) break
                    page++
                    Thread.sleep(150)
                }
            }
            val unici = GorivaSi.unisci(tutti)
            if (unici.isEmpty()) throw RuntimeException("Nessun distributore sloveno vicino al confine")
            val f = File(dir, "carburanti_slovenia.json")
            val tmp = File(dir, "carburanti_slovenia.json.tmp")
            tmp.writeText(MimitParser.toJson(GorivaSi.toCache(unici)))
            if (f.exists()) f.delete()
            tmp.renameTo(f)
            Loaded(unici, System.currentTimeMillis(), false, null)
        } catch (e: Exception) {
            val msg = "Prezzi Slovenia: ${e.javaClass.simpleName}${e.message?.let { ": $it" } ?: ""}"
            if (locale != null) locale.copy(stale = true, error = msg) else throw RuntimeException(msg, e)
        }
    }

    fun applicaFiltroCarburanti(
        merged: Loaded<CarburantiData>?,
        province: Set<String>?,
        preferiti: Set<String>,
    ): Loaded<CarburantiData>? {
        if (merged == null) return null
        val scelte = province ?: ProvinceFarmacie.SIGLE
        val filtrati = ProvinceCarburanti.filtraImpianti(merged.data.impianti, scelte, preferiti)
        return merged.copy(data = merged.data.copy(impianti = filtrati))
    }

    private fun fondeCarburanti(it: Loaded<CarburantiData>?, si: Loaded<List<Impianto>>?): Loaded<CarburantiData>? {
        if (it == null && si == null) return null
        if (si == null) return it
        if (it == null) {
            return Loaded(
                GorivaSi.toCache(si.data).copy(parziale = true),
                si.fetchedAt,
                si.stale,
                si.error,
            )
        }
        val italiani = it.data.impianti.filter { p -> !p.inSlovenia }
        val merged = it.data.copy(impianti = italiani + si.data)
        val fetched = maxOf(it.fetchedAt, si.fetchedAt)
        val err = listOfNotNull(it.error, si.error).joinToString(" — ").ifBlank { null }
        return Loaded(merged, fetched, it.stale || si.stale, err)
    }


}
