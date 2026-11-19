package it.liberafvg.emergenze.util

import it.liberafvg.emergenze.data.ProntoSoccorso
import kotlin.math.roundToInt

/**
 * Attesa media riassuntiva di un Pronto Soccorso, per la vista semplice.
 * Regola: media dei "tempi medi di attesa" dei vari codici colore, PESATA per il numero di pazienti
 * (in attesa + in trattamento) di ciascun codice. I codici senza pazienti non contano.
 * Restituisce null se non ci sono pazienti o la fonte non dà tempi (tutti 00:00).
 */
fun psAttesaMediaMinuti(ps: ProntoSoccorso): Int? {
    val withPatients = ps.codes.filter { it.waiting + it.inVisit > 0 }
    val weight = withPatients.sumOf { it.waiting + it.inVisit }
    if (weight == 0) return null
    val sum = withPatients.sumOf { (it.waiting + it.inVisit) * it.avgWaitMinutes }
    if (sum == 0) return null
    return (sum.toDouble() / weight).roundToInt()
}

/** "circa 25 minuti", "circa 1 ora e 10 minuti" (arrotondato a 5 minuti, minimo 5). */
fun formatAttesa(min: Int): String {
    val r = maxOf(5, ((min + 2) / 5) * 5)
    val h = r / 60
    val m = r % 60
    return "circa " + when {
        h == 0 -> "$m minuti"
        m == 0 -> if (h == 1) "1 ora" else "$h ore"
        else -> (if (h == 1) "1 ora" else "$h ore") + " e $m minuti"
    }
}
