package __PACKAGE__

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * El aspecto elegido: el color principal ([h] y [s]); 6.2 · «Tu Órbita»: [d2] es lo que se aparta de él el segundo (−45 de
 * siempre); [nh] y [ns], el tono y la fuerza con que se tiñen los fondos y los textos grises (−1: los violetas de siempre);
 * [glass], los recuadros de cristal; [amoled], el modo «Negro puro». (9.0 · dos iguales son el mismo: así no se vuelve a
 * pintar nada cuando se pregunta por él y no ha cambiado.)
 */
data class UiLook(val h: Float = 276f, val s: Float = 1f, val glowK: Float = 1f, val round: Float = 1f, val tk: Float = 1f, val titles: String = "", val black: Boolean = false,
             val d2: Float = -45f, val nh: Float = -1f, val ns: Float = 1f, val glass: Boolean = false, val amoled: Boolean = false,
             /** 6.2 beta 8 · el modo claro: fondo claro y letras oscuras. */
             val light: Boolean = false)

/** Cómo se pasa de un aspecto a otro: no hay nada que cambiar, de golpe, fundido, o con la ola de luz. */
internal enum class Cambio { NADA, YA, SUAVE, OLA }

/**
 * 9.0 · Las cuentas del cambio de colores (sin nada de Android, con su prueba en pruebas/muda): qué ha cambiado de un aspecto a
 * otro, cómo se pasa y cómo crece la ola de luz que va dejando los colores nuevos. Quien la pone en la pantalla es [Muda].
 */
internal object Ola {
    /** Lo que separa dos tonos, en grados (de 0 a 180). */
    fun aparte(a: Float, b: Float): Float { val x = abs(a - b) % 360f; return if (x > 180f) 360f - x else x }

    /** Qué cambia de [a] a [b]: nada, algo que no se nota, la forma o la letra ([Cambio.SUAVE]) o los colores ([Cambio.OLA]). */
    fun clase(a: UiLook, b: UiLook): Cambio {
        if (a == b) return Cambio.NADA
        val s = max(a.s, b.s)   // (sin color, el tono da igual)
        if (a.light != b.light || a.black != b.black || a.amoled != b.amoled || (a.nh >= 0f) != (b.nh >= 0f) || (a.nh >= 0f && abs(a.ns - b.ns) > .1f)
            || abs(a.s - b.s) > .06f || aparte(a.h, b.h) * s > 5f || aparte(a.d2, b.d2) * s > 9f) return Cambio.OLA
        return if (a.round != b.round || a.tk != b.tk || a.titles != b.titles || a.glass != b.glass || abs(a.glowK - b.glowK) > .3f) Cambio.SUAVE else Cambio.YA
    }

    /** Cómo se hace, según lo que se anima Órbita ([nivel], de [Mov]): con el dedo puesto ([dedo]: una barra de color) va con él, y lo que no se ve no gasta. */
    fun como(c: Cambio, nivel: Int, dedo: Boolean, seVe: Boolean): Cambio =
        if (c == Cambio.NADA) c else if (c == Cambio.YA || nivel == 0 || dedo || !seVe) Cambio.YA else if (nivel == 1) Cambio.SUAVE else c

    /** Lo que dura, en ms: tocando un color, deprisa; al cambiar de canción ([cancion]), más tranquila. */
    fun dura(c: Cambio, nivel: Int, cancion: Boolean): Int = if (c == Cambio.SUAVE) (if (nivel == 1) 220 else 280) else ((if (cancion) 820 else 640) * (if (nivel == 3) 1.15f else 1f)).roundToInt()

    /** Hasta dónde tiene que llegar desde [x], [y]: la esquina más lejana de una pantalla de [w] × [h]. */
    fun alcance(x: Float, y: Float, w: Float, h: Float): Float = hypot(max(x, w - x), max(y, h - y))

    /** Cuánto ha crecido (de 0 a 1) cuando ha pasado [t] de su tiempo: sale despacio de donde tocas, corre y se posa. */
    fun avance(t: Float): Float {
        if (t <= 0f) return 0f; if (t >= 1f) return 1f
        // (la curva .42, 0, .3, 1 de CSS: se busca su punto de tiempo y se lee su altura)
        var lo = 0f; var hi = 1f; var u = t
        repeat(22) { val v = 1f - u; val x = 3f * v * v * u * .42f + 3f * v * u * u * .3f + u * u * u; if (x < t) lo = u else hi = u; u = (lo + hi) / 2f }
        val v = 1f - u; return 3f * v * u * u + u * u * u
    }

    /** La luz del borde cuando la ola ha crecido [k]: entera al salir, y se apaga antes de llegar a las esquinas. */
    fun luz(k: Float): Float { val x = (1f - k / .96f).coerceIn(0f, 1f); return x.toDouble().pow(.55).toFloat() }

    // ---- el borde: por dentro, una estela y una onda pequeña que la sigue; en la orilla, una línea viva; por fuera, su resplandor
    const val PARADAS = 9
    /** Dónde va cada color, en dp desde la orilla (hacia dentro, negativos). */
    private val DONDE = floatArrayOf(-120f, -58f, -46f, -30f, -3f, -.6f, .6f, 9f, 34f)
    private val FUERZA = floatArrayOf(0f, .10f, .20f, .09f, .34f, .95f, .60f, .20f, 0f)
    /** Lo que ocupa el borde por fuera y por dentro (negativo), en dp. */
    val FUERA = DONDE.last(); val DENTRO = DONDE.first()
    /** Las paradas del degradado redondo de una ola de radio [r] (en [q], de 0 el centro a 1 la orilla de fuera) y ese radio de fuera; [d]: píxeles por dp. */
    fun borde(r: Float, d: Float, q: FloatArray): Float {
        val fuera = r + FUERA * d
        for (i in 0 until PARADAS) q[i] = ((r + DONDE[i] * d) / fuera).coerceIn(0f, 1f)
        q[PARADAS - 1] = 1f; return fuera
    }
    /** Sus colores: del principal ([c1]) por fuera al segundo ([c2]) por dentro; la línea de la orilla, casi blanca (con el modo claro, del color). */
    fun colores(c1: Int, c2: Int, luz: Float, claro: Boolean): IntArray = IntArray(PARADAS) { i ->
        val c = when (i) { 0, 1, 2, 3 -> c2; 5 -> if (claro) c1 else mezcla(c1, -1, .72f); else -> c1 }
        ((FUERZA[i] * luz * 255f).roundToInt().coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)
    }
    private fun mezcla(a: Int, b: Int, k: Float): Int { var o = 0; for (m in intArrayOf(16, 8, 0)) { val x = (a shr m) and 255; val y = (b shr m) and 255; o = o or ((x + (y - x) * k).roundToInt() shl m) }; return o }
}
