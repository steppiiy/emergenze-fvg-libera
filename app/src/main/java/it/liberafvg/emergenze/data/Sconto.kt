package it.liberafvg.emergenze.data

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** Comune di residenza (area di contribuzione regionale). */
data class ComuneResidenza(
    val istat: String,
    val nome: String,
    val area: Int,
    val alias: List<String> = emptyList(),
)

/** Importi dello sconto regionale (€/l) per un'area, più l'extra ibrido. */
data class ImportiSconto(
    val area: Int,
    val benzina: Double,
    val gasolio: Double,
    val ibridoExtra: Double,
    val validiFinoAl: LocalDate,
    val fonte: String,
)

/**
 * Tabella comuni → area e importi DGR 1400/2026, confermati per gennaio 2027
 * dalla delibera della Giunta regionale del 29/12/2026.
 * Tutta la logica è pura (niente Android) così si può testare sulla JVM.
 */
object Sconto {
    val VALIDI_DAL: LocalDate = LocalDate.of(2026, 10, 1)
    val VALIDI_FINO_AL: LocalDate = LocalDate.of(2027, 1, 31)
    const val IBRIDO_EXTRA = 0.05
    const val FONTE =
        "DGR 1400/2026 (BUR n. 40 del 7/10/2026), dal 1/10/2026. Stessi importi confermati dalla delibera della Giunta regionale del 29/12/2026 dal 1/01/2027 al 31/01/2027. " +
            "Contributo aggiuntivo di 0,05 €/l per i veicoli ibridi: L.R. 14/2010, art. 3, comma 7. " +
            "Aree per comune di residenza: portale carburanti.regione.fvg.it/riduzioni.asp."

    /** Benzina / gasolio (€/l) per Area 0, 1 e 2. GPL e metano non hanno contributo. */
    private val IMPORTI = mapOf(
        0 to (0.39 to 0.30),
        1 to (0.29 to 0.20),
        2 to (0.22 to 0.16),
    )

    /** Avviso da mostrare quando gli importi inclusi nell'app sono scaduti. */
    fun avvisoScadenza(data: LocalDate): String? {
        if (!data.isAfter(VALIDI_FINO_AL)) return null
        val fine = VALIDI_FINO_AL.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        return "Sconto carburante FVG: importi scaduti il $fine, verifica aggiornamenti. " +
            "L'app mostra i prezzi senza sconto."
    }

    fun importiInVigore(data: LocalDate, area: Int, ibrido: Boolean): ImportiSconto? {
        if (data.isAfter(VALIDI_FINO_AL)) return null
        val (b, g) = IMPORTI[area] ?: return null
        return ImportiSconto(area, b, g, if (ibrido) IBRIDO_EXTRA else 0.0, VALIDI_FINO_AL, FONTE)
    }

    /** true se la descrizione carburante è benzina o gasolio «base» (non speciali). */
    fun carburanteScontabile(descrizione: String): String? {
        val n = descrizione.trim().lowercase(Locale.ITALIAN)
        return when (n) {
            "benzina" -> "benzina"
            "gasolio", "gasolio auto", "diesel" -> "gasolio"
            else -> null
        }
    }

    fun sottraiEuro(prezzo: Double, sconto: Double): Double =
        ((prezzo * 1000).roundToInt() - (sconto * 1000).roundToInt()) / 1000.0

    /**
     * Prezzo indicativo con sconto, o null se gli importi non sono in vigore / il carburante non è scontabile.
     */
    fun prezzoIndicativo(prezzo: Double, descrizione: String, data: LocalDate, area: Int, ibrido: Boolean): Double? {
        val tipo = carburanteScontabile(descrizione) ?: return null
        val imp = importiInVigore(data, area, ibrido) ?: return null
        val base = if (tipo == "benzina") imp.benzina else imp.gasolio
        return sottraiEuro(prezzo, base + imp.ibridoExtra).coerceAtLeast(0.0)
    }

    fun parseComuni(json: String): List<ComuneResidenza> {
        val root = JSONObject(json)
        val arr = root.getJSONArray("comuni")
        val out = ArrayList<ComuneResidenza>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val alias = mutableListOf<String>()
            o.optJSONArray("alias")?.let { a ->
                for (j in 0 until a.length()) alias += a.getString(j)
            }
            out += ComuneResidenza(o.getString("istat"), o.getString("nome"), o.getInt("area"), alias)
        }
        return out
    }

    fun normalizzaNome(s: String): String {
        var t = s.trim().uppercase(Locale.ITALIAN)
        t = t.replace('’', '\'').replace('`', '\'')
        t = t.replace("S. ", "SAN ").replace(Regex("^S\\."), "SAN ")
        t = t.replace(Regex("\\s+"), " ")
        return t
    }

    fun trova(comuni: List<ComuneResidenza>, istatONome: String): ComuneResidenza? {
        val q = istatONome.trim()
        if (q.isEmpty()) return null
        comuni.firstOrNull { it.istat == q || it.istat == q.padStart(6, '0') }?.let { return it }
        val n = normalizzaNome(q)
        return comuni.firstOrNull { normalizzaNome(it.nome) == n }
            ?: comuni.firstOrNull { it.alias.any { a -> normalizzaNome(a) == n } }
    }
}

/** Freshness della cache giornaliera MIMIT: al massimo un download ogni 24 ore. */
object CachePolicy {
    const val GIORNO_MS = 24 * 60 * 60 * 1000L
    /** Schema della cache carburanti: va alzato se cambia l'area coperta o il formato. */
    const val CARBURANTI_SCHEMA = 2
    const val CARBURANTI_COPERTURA = "FVG_VENETO"

    fun isFresh(fetchedAt: Long, now: Long, ttlMs: Long = GIORNO_MS): Boolean =
        fetchedAt in 1..now && now - fetchedAt < ttlMs

    /**
     * Una cache è utilizzabile per 24 ore solo se è completa e copre l'area attuale
     * (FVG e Veneto, da CSV ufficiale). Le cache vecchie (FVG-only, senza schema)
     * e quelle parziali (fallback cruscotto) non sono valide: al prossimo avvio
     * si ritenta il file ufficiale, senza aspettare la scadenza delle 24 ore.
     */
    fun carburantiCacheCompleta(data: CarburantiData): Boolean {
        if (data.parziale) return false
        if (data.fonte.equals("cruscotto", ignoreCase = true)) return false
        if (data.cacheSchema < CARBURANTI_SCHEMA) return false
        if (data.copertura != CARBURANTI_COPERTURA) return false
        return data.impianti.any { it.inFvg } && data.impianti.any { it.inVeneto }
    }

    fun carburantiUsaCacheFresca(data: CarburantiData, fetchedAt: Long, now: Long): Boolean =
        carburantiCacheCompleta(data) && isFresh(fetchedAt, now)
}
