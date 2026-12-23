package __PACKAGE__

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 9.0 · El compás de todo lo que se mueve sin parar (sin nada de Android, con su prueba en pruebas/muda).
 *
 * En un móvil de 144 imágenes por segundo, si cada cosa va a su aire (el disco, las luces, el fondo, un punto que late), cada una
 * hace pintar la pantalla en fotogramas distintos y al final se pinta en casi todos, aunque ninguna lo necesite. Aquí todas
 * preguntan lo mismo en cada fotograma y reciben la misma respuesta:
 * - [toca]: lo que gira, baila o sigue la música. En las pantallas de 120 y 144, un fotograma sí y otro no; en las demás, todos.
 * - [medio]: lo pequeño que late o parpadea, a la mitad o la tercera parte (de 30 a 36 por segundo).
 * - [lento]: lo que casi no se ve moverse (la aurora del fondo), de 10 a 12 por segundo.
 * Y van unos dentro de otros: lo lento cae siempre en un fotograma en el que ya se iba a pintar.
 */
internal class Metronomo {
    private var visto = Long.MIN_VALUE; private var si = false; private var siM = false; private var siL = false; private var ultM = 0L; private var ultL = 0L
    /** El último fotograma que tocaba, y si va seguido del anterior (lo mira también Nova, desde su hilo). */
    @Volatile private var ult = 0L; @Volatile private var seguido = false

    private fun mira(ns: Long) {
        if (ns == visto) return; visto = ns
        // (10,4 y no 11: a 90 por segundo hay 11,1 ms entre fotogramas, y con un poco de temblor se perdería uno de cada tantos)
        si = ult == 0L || ns < ult || ns - ult >= 10_400_000L; if (si) { seguido = ns - ult in 1L..30_000_000L; ult = ns }
        // (los límites caen lejos de los múltiplos de 60, 90, 120 y 144: nada se queda a medias por medio milisegundo)
        siM = si && (ultM == 0L || ns < ultM || ns - ultM >= 23_600_000L); if (siM) ultM = ns
        siL = siM && (ultL == 0L || ns < ultL || ns - ultL >= 72_500_000L); if (siL) ultL = ns
    }
    /** Si en el fotograma [ns] toca moverse. */
    fun toca(ns: Long): Boolean { mira(ns); return si }
    fun medio(ns: Long): Boolean { mira(ns); return siM }
    fun lento(ns: Long): Boolean { mira(ns); return siL }

    /**
     * Para lo que se dibuja por su cuenta, en otro hilo (Nova): si, empezando en el fotograma [ns] y tardando [tarda] ms, acabaría
     * justo antes de que la pantalla vuelva a pintar lo demás. Si acabara en el hueco de en medio, la pantalla pintaría también ahí
     * solo por ella, y no descansaría nunca. [periodo]: cada cuántos ms hay un fotograma.
     */
    fun encaja(ns: Long, periodo: Float, tarda: Float): Boolean {
        val u = ult; val d = (ns - u) / 1e6f
        if (u == 0L || !seguido || periodo <= 1f || periodo >= 10.4f || d < 0f || d > 60f) return true   // (no hay nada más moviéndose sin parar, o se pinta en todos)
        val n = ceil(10.4f / periodo).toInt(); return ((d / periodo).roundToInt() + floor((tarda + .4f) / periodo).toInt()) % n == n - 1
    }
}

/** El de la pantalla: uno para todos. */
internal val Cuadros = Metronomo()
