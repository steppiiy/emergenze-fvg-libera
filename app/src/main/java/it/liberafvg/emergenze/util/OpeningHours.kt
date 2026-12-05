package it.liberafvg.emergenze.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Interprete pragmatico dei tag OSM [opening_hours] più comuni nelle farmacie italiane.
 * Non copre l'intera specifica; se la regola non è leggibile torna null.
 */
object OpeningHours {
    private val DAY = mapOf(
        "mo" to DayOfWeek.MONDAY, "tu" to DayOfWeek.TUESDAY, "we" to DayOfWeek.WEDNESDAY,
        "th" to DayOfWeek.THURSDAY, "fr" to DayOfWeek.FRIDAY, "sa" to DayOfWeek.SATURDAY,
        "su" to DayOfWeek.SUNDAY,
    )
    private val TIME = Regex("""(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})""")

    data class FasciaOre(val from: LocalTime, val to: LocalTime)

    /**
     * Orari di quel giorno. `null` se la stringa non è interpretabile;
     * lista vuota se quel giorno risulta chiuso (`off`).
     */
    fun perGiorno(regola: String, giorno: LocalDate): List<FasciaOre>? {
        val raw = regola.trim()
        if (raw.isEmpty()) return null
        if (raw.equals("24/7", true)) return listOf(FasciaOre(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT))
        val festivo = isFestivo(giorno)
        val dow = giorno.dayOfWeek
        // regole successive sovrascrivono le precedenti (specifica OSM)
        var applicato = false
        var risultato: List<FasciaOre>? = null
        for (pezzo in raw.split(';')) {
            val regole = suddividiClausole(pezzo.trim())
            if (regole == null) return null
            val diOggi = ArrayList<FasciaOre>()
            var corrisponde = false
            for (cl in regole) {
                if (!giornoCoincide(cl.giorni, cl.ph, dow, festivo)) continue
                corrisponde = true
                diOggi += cl.fasce
            }
            if (corrisponde) {
                applicato = true
                risultato = diOggi
            }
        }
        return if (applicato) risultato.orEmpty() else emptyList()
    }

    fun formatta(fasce: List<FasciaOre>): String =
        fasce.joinToString(" · ") {
            val a = it.from.format(HM)
            val b = if (it.to == LocalTime.MIDNIGHT && it.from != LocalTime.MIDNIGHT) "24:00" else it.to.format(HM)
            "$a–$b"
        }

    fun parseElenco(testo: String): List<FasciaOre>? {
        val found = TIME.findAll(testo).toList()
        if (found.isEmpty()) return null
        return found.map { m ->
            FasciaOre(ora(m.groupValues[1], m.groupValues[2]), ora(m.groupValues[3], m.groupValues[4]))
        }
    }

    private val HM = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

    private data class Clausola(val giorni: Set<DayOfWeek>, val ph: Boolean, val fasce: List<FasciaOre>)

    /** Spezza «Mo-Sa 08:30-12:30, Mo-Fr 15:30-19:30» in più clausole. */
    private fun suddividiClausole(s: String): List<Clausola>? {
        if (s.isEmpty()) return emptyList()
        val tokens = tokenizza(s)
        if (tokens.isEmpty()) return null
        val out = ArrayList<Clausola>()
        var i = 0
        while (i < tokens.size) {
            val giorni = HashSet<DayOfWeek>()
            var ph = false
            var sawDay = false
            while (i < tokens.size && (tokens[i] == "ph" || tokens[i] in DAY || tokens[i] == "-")) {
                if (tokens[i] == "-") return null
                if (tokens[i] == "ph") { ph = true; sawDay = true; i++; continue }
                val start = DAY[tokens[i]]!!
                i++
                if (i < tokens.size && tokens[i] == "-" && i + 1 < tokens.size && tokens[i + 1] in DAY) {
                    val end = DAY[tokens[i + 1]]!!
                    giorni += giorniTra(start, end)
                    i += 2
                } else {
                    giorni += start
                }
                sawDay = true
            }
            if (!sawDay) {
                // senza giorni: tutti i giorni
                giorni += DayOfWeek.entries
            }
            if (i < tokens.size && tokens[i] == "off") {
                out += Clausola(giorni, ph, emptyList())
                i++
                continue
            }
            val fasce = ArrayList<FasciaOre>()
            while (i < tokens.size && tokens[i].contains("-") && tokens[i][0].isDigit()) {
                val m = TIME.matchEntire(tokens[i].replace(" ", "")) ?: return null
                fasce += FasciaOre(ora(m.groupValues[1], m.groupValues[2]), ora(m.groupValues[3], m.groupValues[4]))
                i++
            }
            if (fasce.isEmpty()) return null
            out += Clausola(giorni, ph, fasce)
        }
        return out
    }

    private fun tokenizza(s: String): List<String> {
        // virgole tra giorni e orari diventano spazi; i range di ore restano un token
        val buf = StringBuilder()
        val out = ArrayList<String>()
        fun flush() { if (buf.isNotEmpty()) { out += buf.toString().lowercase(); buf.clear() } }
        var i = 0
        val t = s.trim()
        while (i < t.length) {
            val c = t[i]
            when {
                c == ',' -> flush()
                c.isWhitespace() -> flush()
                else -> buf.append(c)
            }
            i++
        }
        flush()
        val giorni = DAY.keys.joinToString("|")
        val rangeGiorni = Regex("^($giorni)-($giorni)$")
        val espansi = ArrayList<String>()
        for (tok in out) {
            val m = rangeGiorni.matchEntire(tok)
            if (m != null) {
                espansi += m.groupValues[1]
                espansi += "-"
                espansi += m.groupValues[2]
            } else espansi += tok
        }
        return espansi
    }

    private fun giorniTra(a: DayOfWeek, b: DayOfWeek): Set<DayOfWeek> {
        val out = LinkedHashSet<DayOfWeek>()
        var d = a
        while (true) {
            out += d
            if (d == b) break
            d = d.plus(1)
            if (out.size > 7) break
        }
        return out
    }

    private fun giornoCoincide(giorni: Set<DayOfWeek>, ph: Boolean, dow: DayOfWeek, festivo: Boolean): Boolean {
        if (festivo && ph) return true
        if (giorni.isEmpty() && ph) return festivo
        return dow in giorni
    }

    private fun ora(h: String, m: String): LocalTime {
        val hh = h.toInt() % 24
        val mm = m.toInt().coerceIn(0, 59)
        return if (hh == 24 && mm == 0) LocalTime.MIDNIGHT else LocalTime.of(hh, mm)
    }
}
