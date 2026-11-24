package it.liberafvg.emergenze.ui

/** Evita di creare troppi segnaposto in un colpo solo (su telefoni con poca memoria la mappa andrebbe in crash). */
object MarkerLimite {
    const val MAX = 80

    fun scegli(visibili: List<MapPoint>, selezionato: String?, max: Int = MAX): List<MapPoint> {
        if (visibili.size <= max) return visibili
        val prima = visibili.filter { it.star || it.id == selezionato }
        val altri = visibili.filter { !it.star && it.id != selezionato }
        return (prima + altri).take(max)
    }
}
