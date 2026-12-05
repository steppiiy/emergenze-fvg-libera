package it.liberafvg.emergenze.util

import it.liberafvg.emergenze.data.Farmacia
import it.liberafvg.emergenze.data.OrariFarmacia
import it.liberafvg.emergenze.data.GuardiaMedica
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.time.format.DateTimeFormatter

data class FarmaciaStatus(val open: Boolean, val turno: Boolean, val label: String, val conosciuti: Boolean = true)

private val HM = DateTimeFormatter.ofPattern("HH:mm")
private val DHM = DateTimeFormatter.ofPattern("EEE d/M HH:mm", java.util.Locale.ITALIAN)

fun farmaciaStatus(f: Farmacia, now: LocalDateTime): FarmaciaStatus {
    if (f.orari == OrariFarmacia.NESSUNO) {
        return FarmaciaStatus(false, false, "", conosciuti = false)
    }
    val cur = f.fasce.filter { !now.isBefore(it.from) && now.isBefore(it.to) }
    if (cur.isNotEmpty()) {
        val turno = cur.any { it.turno }
        // fine della catena di fasce contigue (solo turno, oppure qualsiasi apertura)
        fun chainEnd(start: LocalDateTime, onlyTurno: Boolean): LocalDateTime {
            var end = start
            var changed = true
            while (changed) {
                changed = false
                f.fasce.firstOrNull { (!onlyTurno || it.turno) && !it.from.isAfter(end) && it.to.isAfter(end) }
                    ?.let { end = it.to; changed = true }
            }
            return end
        }
        fun fmt(t: LocalDateTime): String = when {
            t.toLocalDate() == now.toLocalDate() -> "alle " + t.format(HM)
            t.toLocalTime() == java.time.LocalTime.MIDNIGHT && t.toLocalDate() == now.toLocalDate().plusDays(1) -> "a mezzanotte"
            else -> "a " + t.format(DHM)
        }
        val openEnd = chainEnd(cur.maxOf { it.to }, false)
        val label = if (turno) {
            val turnoEnd = chainEnd(cur.filter { it.turno }.maxOf { it.to }, true)
            "Di turno fino " + fmt(turnoEnd) + if (openEnd.isAfter(turnoEnd)) " · poi aperta fino " + fmt(openEnd) else ""
        } else "Aperta fino " + fmt(openEnd)
        return FarmaciaStatus(true, turno, label)
    }
    val next = f.fasce.filter { it.from.isAfter(now) }.minByOrNull { it.from }
    if (f.orari == OrariFarmacia.SOLO_TURNI) {
        if (next == null) return FarmaciaStatus(false, false, "", conosciuti = false)
        val whenTxt = if (next.from.toLocalDate() == now.toLocalDate()) "alle ${next.from.format(HM)}" else next.from.format(DHM)
        return FarmaciaStatus(false, false, "Prossimo turno $whenTxt")
    }
    val label = when {
        next == null -> "Chiusa (orari successivi non disponibili)"
        next.from.toLocalDate() == now.toLocalDate() -> "Chiusa · apre alle ${next.from.format(HM)}"
        else -> "Chiusa · apre ${next.from.format(DHM)}"
    }
    return FarmaciaStatus(false, false, label)
}

/** Festività nazionali italiane (non include i patroni locali). */
fun isFestivo(d: LocalDate): Boolean {
    if (d.dayOfWeek == DayOfWeek.SUNDAY) return true
    val md = d.monthValue * 100 + d.dayOfMonth
    if (md in setOf(101, 106, 425, 501, 602, 815, 1101, 1208, 1225, 1226)) return true
    return d == easter(d.year).plusDays(1) // Pasquetta
}

fun easter(y: Int): LocalDate {
    val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
    val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
    val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
    return LocalDate.of(y, month, day)
}

enum class TipoGiorno { FERIALE, PREFESTIVO, FESTIVO }

fun tipoGiorno(d: LocalDate): TipoGiorno = when {
    isFestivo(d) -> TipoGiorno.FESTIVO
    isFestivo(d.plusDays(1)) -> TipoGiorno.PREFESTIVO
    else -> TipoGiorno.FERIALE
}

private val FASCIA = Regex("""dalle\s+(\d{1,2})(?:[:.](\d{2}))?\s+alle\s+(\d{1,2})(?:[:.](\d{2}))?""", RegexOption.IGNORE_CASE)

/** (inizio, fine) relativi al giorno d; la fine può cadere il giorno dopo. */
internal fun turnoDelGiorno(g: GuardiaMedica, d: LocalDate): Pair<LocalDateTime, LocalDateTime>? {
    val txt = when (tipoGiorno(d)) {
        TipoGiorno.FERIALE -> g.feriale
        TipoGiorno.PREFESTIVO -> g.prefestivo
        TipoGiorno.FESTIVO -> g.festivo
    } ?: return null
    val m = FASCIA.find(txt) ?: return null
    val start = d.atTime(m.groupValues[1].toInt() % 24, m.groupValues[2].toIntOrNull() ?: 0)
    var end = d.atTime(m.groupValues[3].toInt() % 24, m.groupValues[4].toIntOrNull() ?: 0)
    if (!end.isAfter(start) || txt.contains("giorno dopo", true)) {
        if (!end.isAfter(start)) end = end.plusDays(1)
    }
    return start to end
}

/** Stima (indicativa) se la guardia medica è attiva ora, in base agli orari testuali del dataset. */
fun guardiaAttiva(g: GuardiaMedica, now: LocalDateTime): Boolean? {
    val today = turnoDelGiorno(g, now.toLocalDate())
    val yesterday = turnoDelGiorno(g, now.toLocalDate().minusDays(1))
    if (today == null && yesterday == null) return null
    fun inside(p: Pair<LocalDateTime, LocalDateTime>?) = p != null && !now.isBefore(p.first) && now.isBefore(p.second)
    return inside(today) || inside(yesterday)
}

data class RigaOrario(
    val giorno: LocalDate,
    val etichetta: String,
    val oggi: Boolean,
    val testo: String,
    val noto: Boolean,
)

private val GIORNI_IT = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")

fun etichettaGiorno(d: LocalDate): String =
    "${GIORNI_IT[d.dayOfWeek.value - 1]} ${d.dayOfMonth}/${d.monthValue}"

internal fun formatOreNelGiorno(from: LocalDateTime, to: LocalDateTime, giorno: LocalDate): String {
    val start = if (from.toLocalDate() == giorno) from.toLocalTime() else LocalTime.MIDNIGHT
    val end = when {
        to.toLocalDate() == giorno -> to.toLocalTime()
        to.toLocalDate().isAfter(giorno) -> LocalTime.MIDNIGHT
        else -> to.toLocalTime()
    }
    val endTxt = if (end == LocalTime.MIDNIGHT && (to.toLocalDate().isAfter(giorno) || to.toLocalTime() == LocalTime.MIDNIGHT)) "24:00"
    else end.format(HM)
    return "${start.format(HM)}–$endTxt"
}

/** Orari della settimana (lunedì–domenica, e eventuali giorni successivi presenti nei dati), per i dettagli. */
fun orariSettimanaFarmacia(f: Farmacia, oggi: LocalDate = LocalDate.now()): List<RigaOrario> {
    if (f.orari == OrariFarmacia.NESSUNO) return emptyList()
    val lun = oggi.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val ultima = f.fasce.maxOfOrNull { fascia ->
        val fine = fascia.to
        if (fine.toLocalTime() == LocalTime.MIDNIGHT) fine.toLocalDate().minusDays(1) else fine.toLocalDate()
    }
    val fineSettimana = lun.plusDays(6)
    val fine = listOfNotNull(fineSettimana, ultima).maxOrNull()!!.let { d ->
        if (d.isAfter(lun.plusDays(13))) lun.plusDays(13) else d
    }
    val giorni = generateSequence(lun) { it.plusDays(1) }.takeWhile { !it.isAfter(fine) }.toList()
    return giorni.map { d ->
        val inizio = d.atStartOfDay()
        val domani = d.plusDays(1).atStartOfDay()
        val pezzi = f.fasce.filter { it.to.isAfter(inizio) && it.from.isBefore(domani) }
            .sortedBy { it.from }
            .map { fx ->
                val ore = formatOreNelGiorno(fx.from, fx.to, d)
                if (fx.turno) "$ore turno" else ore
            }
        val testo = when {
            pezzi.isNotEmpty() -> pezzi.joinToString(" · ")
            f.orari == OrariFarmacia.SOLO_TURNI -> "Nessun turno"
            else -> "—"
        }
        RigaOrario(d, etichettaGiorno(d), d == oggi, testo, pezzi.isNotEmpty())
    }
}

/** Turno che inizia in quel giorno, in forma compatta («20:00–08:00»), altrimenti il testo originale. */
fun orarioGuardiaPerGiorno(g: GuardiaMedica, d: LocalDate): String? {
    val raw = when (tipoGiorno(d)) {
        TipoGiorno.FERIALE -> g.feriale
        TipoGiorno.PREFESTIVO -> g.prefestivo
        TipoGiorno.FESTIVO -> g.festivo
    }?.trim()?.takeIf { it.isNotEmpty() }
    val parsed = turnoDelGiorno(g, d)
    return if (parsed != null) "${parsed.first.format(HM)}–${parsed.second.format(HM)}" else raw
}

fun orariSettimanaGuardia(g: GuardiaMedica, oggi: LocalDate = LocalDate.now()): List<RigaOrario> {
    if (listOf(g.feriale, g.prefestivo, g.festivo).all { it.isNullOrBlank() }) return emptyList()
    val lun = oggi.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (0..6).map { i ->
        val d = lun.plusDays(i.toLong())
        val testo = orarioGuardiaPerGiorno(g, d) ?: "—"
        RigaOrario(d, etichettaGiorno(d), d == oggi, testo, testo != "—")
    }
}

