package __PACKAGE__

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/*
 * 9.0 beta 3 · Los nombres con acentos que Android lee mal. Un nombre se guarda en números, y una letra con acento son dos (o tres). Android intenta
 * adivinar cómo está escrito cada archivo y, si el nombre lleva solo uno o dos acentos, a veces falla: saca una letra de cada número y «Lámpara de
 * escritorio» sale «LÃ¡mpara de escritorio». Se deshace volviendo a los números, solo si salen letras que tienen sentido. Sin nada de Android: pruebas/memoria.
 */
object Acentos {
    /** Las letras que Windows pone en los números del 0x80 al 0x9F (las demás son su propio número). */
    private const val DE_WINDOWS = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008dŽ\u008f\u0090‘’“”•–—˜™š›œ\u009džŸ"

    /** El nombre bien leído; el mismo si ya lo estaba. Hay que pasarlo ANTES de quitarle los espacios de los lados: el final de «allà», roto, es uno. */
    fun lee(s: String): String {
        var bien = s; var t = s
        for (k in 0 until 3) { t = deshaz(t) ?: break; if (t.all { it.code < 128 || normal(it.code) }) bien = t }   // (los hay rotos dos veces: el archivo ya venía mal)
        return bien
    }

    private fun deshaz(s: String): String? {
        if (s.none { it.code in 0xC2..0xF4 }) return null                   // (de aquí es siempre la primera letra de una rota: casi todos los nombres acaban aquí)
        val b = ByteArray(s.length)
        for (i in s.indices) { val c = s[i]; b[i] = (if (c.code < 256) c.code else DE_WINDOWS.indexOf(c).let { if (it < 0) return null else 0x80 + it }).toByte() }
        return try { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString() } catch (e: CharacterCodingException) { null }
    }
    /** Las letras y signos que lleva el nombre de una canción. «BEYONCÉ’S» está bien, y leído así daría una letra de fonética: esas, no. */
    private fun normal(c: Int): Boolean = c in 0xA0..0x17F || c in 0x218..0x21B || c in 0x386..0x3CE || c in 0x400..0x45F || c in 0x5D0..0x5EA || c in 0x621..0x652 ||
        c in 0x900..0x97F || c in 0xE00..0xE5B || c in 0x1E00..0x1EFF || c in 0x2010..0x203A || c == 0x20AC || c == 0x2122 || c in 0x2190..0x27BF || c in 0x2B00..0x2BFF ||
        c in 0x3000..0x30FF || c in 0x4E00..0x9FFF || c in 0xAC00..0xD7A3 || c in 0xD800..0xDFFF || c in 0xFE00..0xFE0F || c in 0xFF00..0xFFEF || c == 0x200D
}
