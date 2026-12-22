package __PACKAGE__

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sign
import kotlin.random.Random

/**
 * 9.0 · La ruleta del tocadiscos, en cuentas (sin Android: la prueba pruebas/inicio en el ordenador). El disco sale a [grados
 * por segundo], se va frenando solo y, cuando ya casi no gira, cae: cada [PASO] grados pasa una canción por la etiqueta.
 */
internal object Giro {
    /** A lo que gira al tocar «Ruleta». */
    const val BOTON = -1300f
    /** Por debajo de esto, cae. */
    const val CAE = 95f
    /** Lo que gira solo mientras suena la música. */
    const val SUENA = 115f
    private const val FRENO = 1.15f
    private const val PASO = 50f

    /** Lo que tarda en caer (segundos). */
    fun dura(v0: Float): Float = max(0f, ln(abs(v0) / CAE) / FRENO)
    /** Lo que gira a los [t] segundos. */
    fun velocidad(v0: Float, t: Float): Float = v0 * exp(-FRENO * t)
    /** Lo que ha girado a los [t] segundos (grados). */
    fun angulo(v0: Float, t: Float): Float = v0 * (1f - exp(-FRENO * t)) / FRENO
    /** Las canciones que pasan hasta caer (la última es la que toca). */
    fun cuantas(v0: Float): Int = 1 + floor(abs(angulo(v0, dura(v0))) / PASO).toInt()
    /** Cuál se ve a los [t] segundos: de la 0 a la última. */
    fun cual(v0: Float, t: Float): Int = floor(abs(angulo(v0, t)) / PASO).toInt().coerceIn(0, cuantas(v0) - 1)
    /** Al soltar el dedo a [v]: un empujoncito no cuenta; si no, algo más rápido que el dedo, ni flojo ni una barbaridad. */
    fun lanza(v: Float): Float = if (abs(v) <= 120f) 0f else sign(v) * (abs(v) * 1.3f).coerceIn(800f, 1500f)

    /** Las [n] que pasan por la etiqueta: de [todas], barajadas y sin repetir dos seguidas, y al final [toca]. */
    fun pasan(todas: List<String>, toca: String, n: Int, azar: Random): List<String> {
        val otras = todas.filter { it != toca }.distinct(); val k = max(1, n)
        if (otras.isEmpty()) return List(k) { toca }
        if (otras.size == 1) return List(k) { i -> if ((k - 1 - i) % 2 == 0) toca else otras[0] }
        val l = ArrayList<String>(k)
        while (l.size < k - 1) { val b = otras.shuffled(azar).toMutableList(); if (l.isNotEmpty() && b[0] == l.last()) b.add(b.removeAt(0)); l.addAll(b.take(k - 1 - l.size)) }
        l.add(toca); return l
    }

    /** Por dónde va el dedo, para saber con qué fuerza lo suelta (solo lo de justo antes; si ya estaba parado, ninguna). */
    class Dedo {
        private val t = LongArray(64); private val x = FloatArray(64); private var i = 0
        var puntos = 0; private set
        fun apunta(cuando: Long, donde: Float) { t[i] = cuando; x[i] = donde; i = (i + 1) and 63; if (puntos < 64) puntos++ }
        fun borra() { puntos = 0; i = 0 }
        /** En puntos por segundo. */
        fun impulso(ahora: Long): Float {
            if (puntos < 2) return 0f
            val u = (i + 63) and 63; if (ahora - t[u] > 140) return 0f
            var p = u; for (k in 1 until puntos) { val j = (u + 64 - k) and 63; if (t[u] - t[j] > 130) break; p = j }
            return (x[u] - x[p]) / max(16L, t[u] - t[p]) * 1000f
        }
    }
}
