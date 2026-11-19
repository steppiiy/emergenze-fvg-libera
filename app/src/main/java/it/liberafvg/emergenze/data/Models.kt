package it.liberafvg.emergenze.data

import java.time.LocalDateTime

/** Un codice colore di triage con la situazione dei pazienti. */
data class ColorCode(
    val name: String,
    val rgb: String,
    val priority: Int,
    val total: Int,
    val inVisit: Int,
    val waiting: Int,
    /** Attesa media "HH:mm" come fornita dalla fonte. */
    val avgWait: String,
) {
    val avgWaitMinutes: Int
        get() = avgWait.split(":").let { p ->
            if (p.size == 2) (p[0].toIntOrNull() ?: 0) * 60 + (p[1].toIntOrNull() ?: 0) else 0
        }
}

data class ProntoSoccorso(
    val id: Long,
    val name: String,
    val azienda: String,
    val struttura: String,
    val address: String?,
    val comune: String?,
    val phone: String?,
    val info: String?,
    val lat: Double?,
    val lon: Double?,
    val totalPatients: Int,
    val codes: List<ColorCode>,
) {
    val waiting: Int get() = codes.sumOf { it.waiting }
    val inVisit: Int get() = codes.sumOf { it.inVisit }
    val pediatric: Boolean
        get() = name.contains("pediatric", true) || struttura.contains("pediatri", true) ||
            name.contains("Burlo", true)
}

data class PsData(val updatedEpochMs: Long?, val list: List<ProntoSoccorso>)

data class Fascia(val from: LocalDateTime, val to: LocalDateTime, val turno: Boolean)

data class Farmacia(
    val id: String,
    val name: String,
    val company: String?,
    val comune: String?,
    val address: String?,
    val phone: String?,
    val lat: Double?,
    val lon: Double?,
    val fasce: List<Fascia>,
)

data class GuardiaMedica(
    val id: String,
    val azienda: String?,
    val distretto: String?,
    val via: String?,
    val presso: String?,
    val comune: String?,
    val phone: String?,
    val lat: Double?,
    val lon: Double?,
    val feriale: String?,
    val prefestivo: String?,
    val festivo: String?,
    val comuniCompresi: List<String>,
    /** CONTINUITA = guardia medica notturna/festiva; AMBULATORIO = ambulatorio diurno per patologie non differibili. */
    val tipo: TipoSede = TipoSede.CONTINUITA,
    /** Nota pratica (es. "accesso solo chiamando il 116117"). */
    val nota: String? = null,
    /** Presente se il dato è stato corretto/aggiunto localmente rispetto all'open data. */
    val correzione: FonteCorrezione? = null,
)

enum class TipoSede { CONTINUITA, AMBULATORIO }

data class FonteCorrezione(val etichetta: String, val url: String, val data: String)
