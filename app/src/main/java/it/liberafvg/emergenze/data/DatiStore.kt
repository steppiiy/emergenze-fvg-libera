package it.liberafvg.emergenze.data

import java.io.File

/**
 * Cache dei dataset pubblici: sta in filesDir (Android non la svuota per fare spazio),
 * non in cacheDir insieme alle tile della mappa.
 */
object DatiStore {
    const val CARTELLA = "dati"

    /** Apre (e crea) filesDir/dati, migrando eventuali file dalla vecchia cartella in cacheDir. */
    fun apri(filesDir: File, cacheDir: File): File {
        val dest = File(filesDir, CARTELLA).apply { mkdirs() }
        val old = File(cacheDir, CARTELLA)
        if (old.canonicalPath != dest.canonicalPath && old.isDirectory) {
            migra(old, dest)
        }
        return dest
    }

    /**
     * Copia in [a] i file di [da] che lì non ci sono ancora, preservando la data di modifica
     * (così i tempi di validità della cache restano validi). Poi rimuove la cartella vecchia
     * se è vuota o se tutti i file sono stati copiati o erano già presenti.
     */
    fun migra(da: File, a: File) {
        if (!da.isDirectory) return
        a.mkdirs()
        da.listFiles()?.forEach { src ->
            if (!src.isFile) return@forEach
            val dst = File(a, src.name)
            if (!dst.exists() || dst.length() == 0L) {
                src.copyTo(dst, overwrite = true)
                dst.setLastModified(src.lastModified())
            }
            if (dst.exists() && dst.length() > 0L) src.delete()
        }
        val restano = da.listFiles()
        if (restano == null || restano.isEmpty()) da.delete()
    }

    /** Legge un file di cache, se c'è. [stale] è vero se è più vecchio di [ttlMs]. */
    fun <T> leggi(f: File, ttlMs: Long, now: Long = System.currentTimeMillis(), parse: (String) -> T): Loaded<T>? {
        if (!f.exists() || f.length() <= 0L) return null
        return runCatching {
            Loaded(parse(f.readText()), f.lastModified(), now - f.lastModified() >= ttlMs, null)
        }.getOrNull()
    }

    /**
     * Per le farmacie venete: si usa subito la cache locale se c'è, altrimenti
     * l'istantanea inclusa nell'app (considerata da aggiornare).
     * Non si aspetta il file nazionale di 11 MB.
     */
    fun jsonFarmacieVenetoLocale(cache: File?, asset: String?): Pair<String, Boolean>? {
        if (cache != null && cache.exists() && cache.length() > 0L) {
            return cache.readText() to false // la "freschezza" la decide il chiamante col TTL
        }
        if (!asset.isNullOrBlank()) return asset to true
        return null
    }
}
