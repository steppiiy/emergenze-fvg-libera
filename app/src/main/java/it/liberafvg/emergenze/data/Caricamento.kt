package it.liberafvg.emergenze.data

/** Quando mostrare «Caricamento…» o «aggiornamento…», senza aspettare il download. */
object Caricamento {
    fun attesaIniziale(loading: Boolean, haDati: Boolean): Boolean = loading && !haDati
    fun inAggiornamento(loading: Boolean, haDati: Boolean): Boolean = loading && haDati
    fun serveAggiornare(force: Boolean, locale: Loaded<*>?): Boolean =
        force || locale == null || locale.stale || locale.richiedeAggiornamento
}
