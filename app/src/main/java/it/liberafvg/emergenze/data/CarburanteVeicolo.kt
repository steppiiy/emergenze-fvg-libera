package it.liberafvg.emergenze.data

import java.time.LocalDate
import java.util.Locale

/** Carburante (o energia) del veicolo, scelto dall'utente e salvato solo sul telefono. */
enum class CarburanteVeicolo(val etichetta: String) {
    BENZINA("Benzina"),
    DIESEL("Diesel"),
    GPL("GPL"),
    ELETTRICA("Elettrica"),
    METANO("Metano"),
    IDROGENO("Idrogeno");

    val haScontoRegionale: Boolean get() = this == BENZINA || this == DIESEL
    val daMimit: Boolean get() = this == BENZINA || this == DIESEL || this == GPL || this == METANO
    val daOsm: Boolean get() = this == ELETTRICA || this == IDROGENO

    companion object {
        fun fromPref(s: String?): CarburanteVeicolo? = entries.firstOrNull { it.name == s }
    }
}

data class PrezzoVisibile(
    val descrizione: String,
    val valore: Double,
    /** "self" oppure "servito"; null se non c'è distinzione. */
    val modo: String?,
    val aggiornato: String? = null,
)

object FiltriCarburante {
    fun tipoDi(descrizione: String): CarburanteVeicolo? {
        val n = descrizione.trim().lowercase(Locale.ITALIAN)
        return when {
            n == "benzina" || n.startsWith("benzina ") -> CarburanteVeicolo.BENZINA
            n == "gasolio" || n == "gasolio auto" || n == "diesel" || n == "dizel"
                || n.startsWith("gasolio ") || n.startsWith("diesel ") || n.startsWith("dizel") ->
                CarburanteVeicolo.DIESEL
            n == "gpl" || n == "gpl auto" || n.contains("lpg") -> CarburanteVeicolo.GPL
            n == "metano" || n == "cng" || n == "metano auto" -> CarburanteVeicolo.METANO
            else -> null
        }
    }

    /** Solo i prezzi realmente presenti (niente "non disponibile"). */
    fun prezziPresenti(prezzi: List<PrezzoCarburante>): List<PrezzoCarburante> =
        prezzi.filter { it.self != null || it.servito != null }

    fun vende(impianto: Impianto, veicolo: CarburanteVeicolo): Boolean =
        veicolo.daMimit && prezziPresenti(impianto.prezzi).any { tipoDi(it.descrizione) == veicolo }

    /**
     * Prezzo del carburante dell'utente: preferisce il self, altrimenti il servito
     * (in quel caso [PrezzoVisibile.modo] è "servito").
     */
    fun prezzoDelVeicolo(impianto: Impianto, veicolo: CarburanteVeicolo): PrezzoVisibile? {
        val p = prezziPresenti(impianto.prezzi).firstOrNull { tipoDi(it.descrizione) == veicolo } ?: return null
        return when {
            p.self != null -> PrezzoVisibile(p.descrizione, p.self, if (p.servito != null) "self" else "self", p.aggiornato)
            p.servito != null -> PrezzoVisibile(p.descrizione, p.servito, "servito", p.aggiornato)
            else -> null
        }
    }

    fun prezzoIndicativoVeicolo(
        visibile: PrezzoVisibile,
        veicolo: CarburanteVeicolo,
        data: LocalDate,
        area: Int?,
        ibrido: Boolean,
        stazioneInFvg: Boolean = true,
        residenteFvg: Boolean = true,
    ): Double? {
        if (!stazioneInFvg || !residenteFvg) return null
        if (!veicolo.haScontoRegionale || area == null) return null
        return Sconto.prezzoIndicativo(visibile.valore, visibile.descrizione, data, area, ibrido)
    }

    /**
     * Prezzo da mostrare come riferimento: se lo sconto regionale si applica
     * (residente in FVG, impianto in FVG, benzina/diesel, importi in vigore)
     * è quello scontato; altrimenti il prezzo MIMIT.
     */
    fun prezzoRiferimento(
        impianto: Impianto,
        veicolo: CarburanteVeicolo,
        data: LocalDate,
        area: Int?,
        ibrido: Boolean,
        residenteFvg: Boolean,
    ): PrezzoRiferimento? {
        val vis = prezzoDelVeicolo(impianto, veicolo) ?: return null
        val scontato = prezzoIndicativoVeicolo(
            vis, veicolo, data, area, ibrido,
            stazioneInFvg = impianto.inFvg,
            residenteFvg = residenteFvg,
        )
        return if (scontato != null) PrezzoRiferimento(scontato, vis.valore, vis.modo, true)
        else PrezzoRiferimento(vis.valore, null, vis.modo, false)
    }
}

/** Prezzo da mettere in evidenza (lista, mappa, dettaglio). */
data class PrezzoRiferimento(
    val principale: Double,
    /** Prezzo MIMIT senza sconto, presente solo se [principale] è quello scontato. */
    val senzaSconto: Double?,
    val modo: String?,
    val indicativo: Boolean,
)
