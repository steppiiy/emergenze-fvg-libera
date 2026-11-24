package it.liberafvg.emergenze.data

import android.app.Application
import it.liberafvg.emergenze.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Salva l'ultimo crash solo sul telefono (nessuna rete), per poterlo leggere
 * dalle Impostazioni se l'app si chiude in modo inatteso.
 */
object CrashLog {
    const val NOME_FILE = "crash-ultimo.txt"
    private const val MAX_CARATTERI = 24_000
    private val FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")

    @Volatile
    private var dir: File? = null

    fun install(app: Application) {
        dir = app.filesDir
        val precedente = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, errore ->
            runCatching { scrivi(thread, errore) }
            if (precedente != null) precedente.uncaughtException(thread, errore)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    fun scrivi(thread: Thread, errore: Throwable, now: ZonedDateTime = ZonedDateTime.now(ZoneId.of("Europe/Rome"))) {
        val cartella = dir ?: return
        val testo = formatta(thread.name, errore, now, BuildConfig.VERSION_NAME)
        File(cartella, NOME_FILE).writeText(testo)
    }

    /** Utilizzabile anche dai test, senza Android. */
    fun formatta(thread: String, errore: Throwable, now: ZonedDateTime, versione: String): String {
        val sw = StringWriter()
        errore.printStackTrace(PrintWriter(sw))
        val corpo = buildString {
            appendLine("Utilità FVG $versione")
            appendLine(now.format(FMT))
            appendLine("thread: $thread")
            append(sw.toString())
        }
        return if (corpo.length <= MAX_CARATTERI) corpo else corpo.take(MAX_CARATTERI) + "\n…"
    }

    fun leggi(): String? {
        val f = File(dir ?: return null, NOME_FILE)
        if (!f.exists() || f.length() <= 0L) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun cancella() {
        File(dir ?: return, NOME_FILE).delete()
    }
}
