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
