package it.liberafvg.emergenze.data

import java.util.Locale

/**
 * Province del solo carburante: tutte le province italiane (sigle come nel campo
 * «Provincia» del file MIMIT, 107 sigle) raggruppate per regione, più la Slovenia.
 * Le farmacie continuano a usare [ProvinceFarmacie].
 */
object ProvinceCarburanti {
    data class Provincia(val sigla: String, val nome: String)
    data class Regione(val nome: String, val province: List<Provincia>)

    private fun p(sigla: String, nome: String) = Provincia(sigla, nome)

    val REGIONI: List<Regione> = listOf(
        Regione("Friuli Venezia Giulia", listOf(p("GO", "Gorizia"), p("PN", "Pordenone"), p("TS", "Trieste"), p("UD", "Udine"))),
        Regione("Veneto", listOf(p("BL", "Belluno"), p("PD", "Padova"), p("RO", "Rovigo"), p("TV", "Treviso"), p("VE", "Venezia"), p("VR", "Verona"), p("VI", "Vicenza"))),
        Regione("Abruzzo", listOf(p("AQ", "L'Aquila"), p("CH", "Chieti"), p("PE", "Pescara"), p("TE", "Teramo"))),
        Regione("Basilicata", listOf(p("MT", "Matera"), p("PZ", "Potenza"))),
        Regione("Calabria", listOf(p("CZ", "Catanzaro"), p("CS", "Cosenza"), p("KR", "Crotone"), p("RC", "Reggio Calabria"), p("VV", "Vibo Valentia"))),
        Regione("Campania", listOf(p("AV", "Avellino"), p("BN", "Benevento"), p("CE", "Caserta"), p("NA", "Napoli"), p("SA", "Salerno"))),
        Regione("Emilia-Romagna", listOf(p("BO", "Bologna"), p("FC", "Forlì-Cesena"), p("FE", "Ferrara"), p("MO", "Modena"), p("PC", "Piacenza"), p("PR", "Parma"), p("RA", "Ravenna"), p("RE", "Reggio Emilia"), p("RN", "Rimini"))),
        Regione("Lazio", listOf(p("FR", "Frosinone"), p("LT", "Latina"), p("RI", "Rieti"), p("RM", "Roma"), p("VT", "Viterbo"))),
        Regione("Liguria", listOf(p("GE", "Genova"), p("IM", "Imperia"), p("SP", "La Spezia"), p("SV", "Savona"))),
        Regione("Lombardia", listOf(p("BG", "Bergamo"), p("BS", "Brescia"), p("CO", "Como"), p("CR", "Cremona"), p("LC", "Lecco"), p("LO", "Lodi"), p("MN", "Mantova"), p("MB", "Monza e Brianza"), p("MI", "Milano"), p("PV", "Pavia"), p("SO", "Sondrio"), p("VA", "Varese"))),
        Regione("Marche", listOf(p("AN", "Ancona"), p("AP", "Ascoli Piceno"), p("FM", "Fermo"), p("MC", "Macerata"), p("PU", "Pesaro e Urbino"))),
        Regione("Molise", listOf(p("CB", "Campobasso"), p("IS", "Isernia"))),
        Regione("Piemonte", listOf(p("AL", "Alessandria"), p("AT", "Asti"), p("BI", "Biella"), p("CN", "Cuneo"), p("NO", "Novara"), p("TO", "Torino"), p("VB", "Verbano-Cusio-Ossola"), p("VC", "Vercelli"))),
        Regione("Puglia", listOf(p("BA", "Bari"), p("BT", "Barletta-Andria-Trani"), p("BR", "Brindisi"), p("FG", "Foggia"), p("LE", "Lecce"), p("TA", "Taranto"))),
        Regione("Sardegna", listOf(p("CA", "Cagliari"), p("NU", "Nuoro"), p("OR", "Oristano"), p("SS", "Sassari"), p("SU", "Sud Sardegna"))),
        Regione("Sicilia", listOf(p("AG", "Agrigento"), p("CL", "Caltanissetta"), p("CT", "Catania"), p("EN", "Enna"), p("ME", "Messina"), p("PA", "Palermo"), p("RG", "Ragusa"), p("SR", "Siracusa"), p("TP", "Trapani"))),
        Regione("Toscana", listOf(p("AR", "Arezzo"), p("FI", "Firenze"), p("GR", "Grosseto"), p("LI", "Livorno"), p("LU", "Lucca"), p("MS", "Massa-Carrara"), p("PI", "Pisa"), p("PO", "Prato"), p("PT", "Pistoia"), p("SI", "Siena"))),
        Regione("Trentino-Alto Adige", listOf(p("BZ", "Bolzano"), p("TN", "Trento"))),
        Regione("Umbria", listOf(p("PG", "Perugia"), p("TR", "Terni"))),
        Regione("Valle d'Aosta", listOf(p("AO", "Aosta"))),
    )

    /**
     * Chiave interna della Slovenia. Non è «SI», perché «SI» è la sigla MIMIT di Siena.
     * Nelle scelte salvate delle farmacie la Slovenia resta «SI».
     */
    const val SLOVENIA = "SLO"

    val SIGLE_IT: Set<String> = REGIONI.flatMap { r -> r.province.map { it.sigla } }.toSet()
    val SIGLE: Set<String> = SIGLE_IT + SLOVENIA

    private val NOME_REGIONE: Map<String, String> =
        REGIONI.flatMap { r -> r.province.map { it.sigla to r.nome } }.toMap()

    fun regioneDi(sigla: String): String? = NOME_REGIONE[sigla.trim().uppercase(Locale.ITALIAN)]

    fun sigleItaliane(scelte: Set<String>): Set<String> =
        scelte.map { it.uppercase(Locale.ITALIAN) }.filter { it in SIGLE_IT }.toSet()

    fun vuoleSlovenia(scelte: Set<String>): Boolean = scelte.any { it.equals(SLOVENIA, true) }

    fun parseScelte(testo: String?): Set<String>? {
        if (testo.isNullOrBlank()) return null
        val s = testo.split(',', ';', ' ')
            .map { it.trim().uppercase(Locale.ITALIAN) }
            .filter { it in SIGLE }
            .toSet()
        return s.takeIf { it.isNotEmpty() }
    }

    /**
     * Tiene solo le pompe delle province scelte. I preferiti restano visibili come prima,
     * anche se fuori dalle province scelte.
     */
    fun filtraImpianti(list: List<Impianto>, scelte: Set<String>, preferiti: Set<String> = emptySet()): List<Impianto> {
        val it = sigleItaliane(scelte)
        val si = vuoleSlovenia(scelte)
        return list.filter { imp ->
            imp.id in preferiti ||
                (imp.inSlovenia && si) ||
                (!imp.inSlovenia && MimitParser.siglaProvincia(imp.provincia) in it)
        }
    }

    /** «Seleziona tutta la regione»: se tutte sono già scelte le toglie, altrimenti le aggiunge. */
    fun commutaRegione(scelte: Set<String>, regione: Regione): Set<String> {
        val sigle = regione.province.map { it.sigla }.toSet()
        return if (sigle.all { it in scelte }) scelte - sigle else scelte + sigle
    }
}
