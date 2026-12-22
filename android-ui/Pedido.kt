package __PACKAGE__

import java.text.Normalizer
import kotlin.math.min

/**
 * 9.0 · Cuánta música se pide al pedírsela a Nova con palabras: «una hora de fiesta», «20 canciones tranquilas», «veinte
 * temas», «hora y media», «un par de canciones»… (con números o con letras, que es como lo escribe el micrófono).
 */
internal object Pedido {
    class Cuanto(val canciones: Int?, val minutos: Int?)

    private val N: Map<String, Int> = HashMap<String, Int>().apply {
        ("un una:1 dos:2 tres:3 cuatro:4 cinco:5 seis:6 siete:7 ocho:8 nueve:9 diez:10 once:11 doce:12 trece:13 catorce:14 quince:15 dieciseis:16 diecisiete:17 dieciocho:18 diecinueve:19 " +
            "veinte:20 veintiuna veintiun:21 veintidos:22 veintitres:23 veinticuatro:24 veinticinco:25 veintiseis:26 veintisiete:27 veintiocho:28 veintinueve:29 treinta:30 cuarenta:40 cincuenta:50 " +
            "sesenta:60 setenta:70 ochenta:80 noventa:90 cien:100").split(' ').fold(ArrayList<String>()) { l, p -> val k = p.substringBefore(':'); l.add(k); if (':' in p) { l.forEach { put(it, p.substringAfter(':').toInt()) }; l.clear() }; l }
    }
    private const val ANTES = " (?:([a-z]+) y )?(\\d{1,4}|un par de|[a-z]+) "
    private val CANCIONES = Regex(ANTES + "(?:canciones|temas) ")
    private val HORAS = Regex(ANTES + "(?:horas?|h)(?: y (media|cuarto|(\\d{1,2}|[a-z]+) min(?:utos)?))? ")
    private val MINUTOS = Regex(ANTES + "min(?:utos)? ")

    private fun num(decena: String, x: String): Int? {
        val n = if (x == "un par de") 2 else x.toIntOrNull() ?: N[x] ?: return null
        val d = N[decena] ?: 0; return if (d in 30..90 && n in 1..9) d + n else n
    }

    fun cuanto(texto: String): Cuanto {
        val q = " " + Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim() + " "
        // (cada vez, la primera que de verdad lleva un número delante: «una canción» no es una mezcla de una)
        val canciones = CANCIONES.findAll(q).firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }?.takeIf { it > 1 }
        var min: Int? = null
        for (h in HORAS.findAll(q)) {
            val y = when { h.groupValues[3].isEmpty() -> 0; h.groupValues[3] == "media" -> 30; h.groupValues[3] == "cuarto" -> 15; else -> h.groupValues[4].toIntOrNull() ?: N[h.groupValues[4]] ?: 0 }
            min = if (h.groupValues[2] == "media") 30 else (num(h.groupValues[1], h.groupValues[2]) ?: if (y > 0) 1 else continue) * 60 + y; break
        }
        if (" hora y media " in q && min == null) min = 90
        if (" hora y cuarto " in q && min == null) min = 75
        if (" cuartos de hora " in q) min = 45 else if (" cuarto de hora " in q) min = 15
        if (min == null) min = MINUTOS.findAll(q).firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }
        return Cuanto(canciones?.let { min(60, it) }, min?.takeIf { it > 0 }?.let { min(300, it) })
    }
}
