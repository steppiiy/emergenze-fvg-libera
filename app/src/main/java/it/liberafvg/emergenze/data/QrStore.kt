package it.liberafvg.emergenze.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException

/**
 * Copia privata dell'immagine del QR dello sconto regionale.
 * Nessun permesso di storage: l'utente sceglie il file con il selettore di sistema
 * e il contenuto viene copiato nella memoria privata dell'app.
 */
class QrStore(private val context: Context) {
    private val dest get() = File(context.filesDir, "qr_sconto.jpg")

    fun exists(): Boolean = dest.exists() && dest.length() > 0L

    fun file(): File? = dest.takeIf { exists() }

    fun importFrom(uri: Uri) {
        val tmp = File(context.filesDir, "qr_sconto.tmp")
        (context.contentResolver.openInputStream(uri) ?: throw IOException("Impossibile aprire l'immagine"))
            .use { ins -> tmp.outputStream().use { ins.copyTo(it) } }
        if (tmp.length() == 0L) {
            tmp.delete()
            throw IOException("Il file scelto è vuoto")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            tmp.delete()
            throw IOException("Il file scelto non è un'immagine")
        }
        if (dest.exists() && !dest.delete()) {
            tmp.delete()
            throw IOException("Impossibile sostituire il QR salvato")
        }
        if (!tmp.renameTo(dest)) {
            tmp.delete()
            throw IOException("Impossibile salvare il QR")
        }
    }

    fun delete() {
        dest.delete()
    }
}
