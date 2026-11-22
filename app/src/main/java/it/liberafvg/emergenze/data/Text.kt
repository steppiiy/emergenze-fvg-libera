package it.liberafvg.emergenze.data

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Corregge il "mojibake" tipico degli open data FVG: testo UTF-8 letto come
 * Latin-1/Windows-1252 (es. "UnitÃ " -> "Unità", "ChiarsÃ²" -> "Chiarsò").
 * Se la correzione non è possibile restituisce il testo originale.
 */
fun fixMojibake(input: String?): String? {
    if (input == null) return null
    val s0 = input
    if (s0.none { it == 'Ã' || it == 'Â' || it == 'â' }) return s0
    // Nel dataset il byte 0xA0 di "à" (C3 A0) a volte è andato perso: "ComunitÃ" -> "ComunitÃ\u00A0"
    val src = buildString {
        for ((i, c) in s0.withIndex()) {
            append(c)
            if (c == 'Ã') {
                val next = s0.getOrNull(i + 1)
                if (next == null || next.code !in 0x80..0xBF && next.code <= 0xFF) append('\u00A0')
            }
        }
    }
    val s = src
    val cp1252 = runCatching { Charset.forName("windows-1252") }.getOrNull()
    val bytes = ByteArray(s.length * 2)
    var n = 0
    for (c in s) {
        val code = c.code
        if (code <= 0xFF) {
            bytes[n++] = code.toByte()
        } else {
            val enc = cp1252?.newEncoder() ?: return s0
            val bb = runCatching { enc.encode(CharBuffer.wrap(charArrayOf(c))) }.getOrNull() ?: return s0
            while (bb.hasRemaining()) bytes[n++] = bb.get()
        }
    }
    val dec = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    return runCatching { dec.decode(ByteBuffer.wrap(bytes, 0, n)).toString() }.getOrDefault(s0)
}

/** Pulisce stringhe vuote, "null" e spazi multipli. */
fun clean(s: String?): String? {
    val t = fixMojibake(s)?.replace(Regex("\\s+"), " ")?.trim()
    return if (t.isNullOrEmpty() || t.equals("null", true)) null else t
}

private val HTML_ENTS = mapOf(
    "nbsp" to " ", "amp" to "&", "quot" to "\"", "lt" to "<", "gt" to ">", "apos" to "'",
    "agrave" to "à", "aacute" to "á", "acirc" to "â", "auml" to "ä",
    "egrave" to "è", "eacute" to "é", "ecirc" to "ê", "euml" to "ë",
    "igrave" to "ì", "iacute" to "í", "iuml" to "ï",
    "ograve" to "ò", "oacute" to "ó", "ocirc" to "ô", "ouml" to "ö",
    "ugrave" to "ù", "uacute" to "ú", "uuml" to "ü",
    "Agrave" to "À", "Egrave" to "È", "Eacute" to "É", "Igrave" to "Ì",
    "Ograve" to "Ò", "Ugrave" to "Ù", "ccedil" to "ç", "Ccedil" to "Ç",
    "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "ndash" to "–", "mdash" to "—",
)

/** Decodifica entità HTML di uso comune (anche numeriche). */
fun unescapeHtml(s: String): String {
    if (s.indexOf('&') < 0) return s
    return Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""").replace(s) { m ->
        val e = m.groupValues[1]
        when {
            e.startsWith("#x") || e.startsWith("#X") ->
                e.substring(2).toIntOrNull(16)?.toChar()?.toString() ?: m.value
            e.startsWith("#") ->
                e.substring(1).toIntOrNull()?.toChar()?.toString() ?: m.value
            else -> HTML_ENTS[e] ?: m.value
        }
    }
}

/** Minuscolo, senza accenti né punteggiatura, per confronti e id stabili. */
fun normalizza(s: String): String {
    val plain = java.text.Normalizer.normalize(unescapeHtml(s), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(java.util.Locale.ITALIAN)
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
    var t = plain
    var changed = true
    while (changed) {
        val n = t.replace(Regex("^(farmacia|farmacie|dottore|dottoressa|dottssa|dott|dr|sas|srl|snc|spa)\\s+"), "")
        changed = n != t
        t = n
    }
    return t
}

fun slug(s: String): String =
    normalizza(s).replace(' ', '-').trim('-').ifEmpty { "sede" }
