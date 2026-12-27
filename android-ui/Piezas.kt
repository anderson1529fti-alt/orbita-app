package __PACKAGE__

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 beta 4 · Las piezas del Estudio. Una canción puede salir varias veces en un remix, cada vez con su trozo, sus efectos y su manera de entrar: cada
 * vez es una pieza. La primera se llama como su canción (así los proyectos de antes valen tal cual) y las demás llevan detrás su número: «c12», «c12~2».
 * Nada de Android: pruebas/mezcla/trozos.sh.
 */
internal object Piezas {
    private const val Y = '~'
    /** Las que caben en un remix (canciones distintas, las de siempre: Remix.MAX). El más largo que monta Nova sola lleva 42. */
    const val MAX = 60

    /** De qué canción es una pieza. */
    fun de(p: String): String { val i = p.lastIndexOf(Y); return if (i > 0 && i < p.length - 1 && (i + 1 until p.length).all { p[it] in '0'..'9' }) p.substring(0, i) else p }
    /** Un nombre para que esa canción salga otra vez: el primero que no esté. */
    fun otra(ids: Collection<String>, p: String): String { val c = de(p); if (c !in ids) return c; var k = 2; while ("$c$Y$k" in ids) k++; return "$c$Y$k" }
    /** Las piezas de un remix, de sus canciones en el orden en que suenan. */
    fun nombra(canciones: List<String>): List<String> { val o = LinkedHashSet<String>(); for (c in canciones) o.add(otra(o, c)); return o.toList() }
    /** Sus canciones, una vez cada una. */
    fun canciones(ids: List<String>): List<String> = ids.map { de(it) }.distinct()
    /** Qué vez es esa, de las que sale su canción, y cuántas son. */
    fun vez(ids: List<String>, i: Int): Pair<Int, Int> { val c = de(ids[i]); return ids.take(i + 1).count { de(it) == c } to ids.count { de(it) == c } }
    /** De una lista de piezas, las que se pueden abrir: las que siguen en la biblioteca ([hay]), de [canciones] canciones distintas como mucho. */
    fun caben(l: List<String>, canciones: Int, hay: (String) -> Boolean): List<String> {
        val ve = LinkedHashSet<String>()
        return l.distinct().filter { q -> val c = de(q); hay(c) && (c in ve || ve.size < canciones && ve.add(c)) }.take(MAX)
    }
    /** La misma pieza, con la canción [id] (la de otro móvil, al recuperar una copia). */
    fun como(p: String, id: String): String = id + p.substring(de(p).length)

    /**
     * Qué parte de su canción es el trozo que va del compás [a] al [b], con los [nombres] de sus partes y dónde empieza cada una ([desde]; acaba en
     * [total]): si casi todo es de una, esa; si coge dos, las dos; si más, de cuál a cuál. «», si de la canción no se saben.
     */
    fun parte(nombres: List<String>, desde: IntArray, total: Int, a: Int, b: Int): String {
        if (nombres.size < 2 || desde.size != nombres.size || b <= a) return ""
        val coge = nombres.indices.map { j -> max(0, min(b, if (j + 1 < desde.size) desde[j + 1] else total) - max(a, desde[j])) }; val mas = coge.indices.maxByOrNull { coge[it] } ?: return ""
        if (coge[mas] >= (b - a) * .75f) return nombres[mas]
        val van = coge.indices.filter { coge[it] >= max(1f, (b - a) * .1f) }; fun baja(j: Int) = nombres[j].replaceFirstChar { it.lowercaseChar() }
        return when (van.size) { 0, 1 -> nombres[mas]; 2 -> nombres[van[0]] + " y " + baja(van[1]); else -> "De " + baja(van.first()) + " a " + baja(van.last()) }
    }
    private val PISTAS = listOf("voz", "batería", "bajo", "lo\u00A0demás")
    /** «Estribillo 2, 16 compases, sin voz, 2 efectos»: su parte, lo que dura, lo que se le ha quitado ([suena]: voz, batería, bajo y lo demás) y sus efectos. Si no cabe ([corto]), sin lo que dura. */
    fun dice(parte: String, compases: Int, suena: FloatArray?, efectos: Int, corto: Boolean = false): String {
        val l = ArrayList<String>(); if (parte.isNotEmpty()) l.add(parte); if (parte.isEmpty() || !corto) l.add(if (compases == 1) "1\u00A0compás" else "$compases\u00A0compases")
        val no = PISTAS.indices.filter { suena != null && suena[it] < .01f }
        when (no.size) { 0 -> { }; 1 -> l.add("sin\u00A0" + PISTAS[no[0]]); 2 -> l.add("sin\u00A0${PISTAS[no[0]]} ni\u00A0${PISTAS[no[1]]}"); 3 -> l.add("solo\u00A0" + PISTAS[PISTAS.indices.first { it !in no }]); else -> l.add("en\u00A0silencio") }
        if (efectos > 0) l.add(if (efectos == 1) "1\u00A0efecto" else "$efectos\u00A0efectos"); return l.joinToString(", ")
    }
    /** Lo que se oye de la pista [k] (0, su voz) de una pieza, de 0 a 1: [sinVoz], si va sin ella; [lv], lo puesto en cada una. */
    fun nivel(sinVoz: Boolean, lv: FloatArray?, k: Int): Float = if (sinVoz && k == 0) 0f else lv?.getOrNull(k) ?: 1f
    /** Lo siguiente al tocar una pista: entera, floja, fuera y otra vez entera. */
    fun sigue(v: Float): Float = if (v >= .99f) .5f else if (v > .01f) 0f else 1f

    /** El trozo ([a] a [b], en compases) al llevar al compás [k] su principio ([cual] 0), su final (1) o todo él (2): nunca menos de [minimo], ni más allá de [tope]. */
    fun mueve(cual: Int, k: Int, a: Int, b: Int, minimo: Int, tope: Int): IntArray = when (cual) {
        0 -> intArrayOf(k.coerceIn(0, max(0, b - minimo)), b)
        1 -> intArrayOf(a, k.coerceIn(min(tope, a + minimo), tope))
        else -> { val n = b - a; val q = k.coerceIn(0, max(0, tope - n)); intArrayOf(q, q + n) }
    }
    /** El compás [k], pegado a donde empieza una de sus partes ([bordes]) si la tiene a [cerca] compases o menos: a la que más. */
    fun iman(k: Int, bordes: IntArray, cerca: Int): Int = bordes.minByOrNull { abs(it - k) }?.takeIf { abs(it - k) <= cerca } ?: k
    /** Qué coge el dedo en [x], con el trozo dibujado de [a] a [b]: su principio (0), su final (1) o todo él (2). [cerca]: hasta dónde llega cada borde. */
    fun coge(x: Float, a: Float, b: Float, cerca: Float): Int {
        val borde = min(cerca, (b - a) * .25f); if (x > a + borde && x < b - borde) return 2
        return if (abs(x - a) <= abs(x - b)) 0 else 1
    }
}

/** 9.0 beta 4 · Cómo estaba todo antes de cada cambio, para deshacerlo: se le enseña cómo queda cada vez y guarda las [max] últimas. */
internal class Deshace<T>(private val max: Int = 40) {
    private val antes = ArrayList<T>(); private var ahora: T? = null
    /** Así ha quedado: si es distinto, se puede volver a lo de antes. */
    fun mira(e: T) { val a = ahora; ahora = e; if (a == null || a == e) return; antes.add(a); if (antes.size > max) antes.removeAt(0) }
    /** Lo de antes (null: no queda nada). */
    fun vuelve(): T? { if (antes.isEmpty()) return null; val a = antes.removeAt(antes.size - 1); ahora = a; return a }
    fun hay(): Boolean = antes.isNotEmpty()
    /** Cómo está ahora (lo último que se le enseñó). */
    fun esta(): T? = ahora
    fun olvida() { antes.clear(); ahora = null }
}
