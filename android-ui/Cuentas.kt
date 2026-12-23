package __PACKAGE__

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

/**
 * 9.0 · Los números y las barras que se mueven (sin nada de Android, con su prueba en pruebas/muda): un número que cuenta hasta su
 * valor, una barra que crece hasta su altura, los puntos de «está pensando» y los nombres sin repetir de los mensajes. [t] va de 0 a 1:
 * al empezar, justo lo que había; al acabar, justo lo que toca. Quien los dibuja: Brotes.kt.
 */
internal object Cuentas {
    /** Un número que pasa de [a] a [b]: corre al principio y llega despacio. */
    fun entre(a: Double, b: Double, t: Float): Double = if (t <= 0f) a else if (t >= 1f) b else a + (b - a) * (1.0 - (1.0 - t).pow(4))
    /** La altura de la barra [i] de [n]: salen de izquierda a derecha; con [rebote], se pasan una pizca antes de quedarse. */
    fun barra(a: Float, b: Float, i: Int, n: Int, t: Float, rebote: Boolean): Float {
        if (t <= 0f) return a; if (t >= 1f) return b
        val u = ((t - (if (n > 1) .45f * i / (n - 1) else 0f)) / .55f).coerceIn(0f, 1f) - 1f
        val k = if (rebote) 1f + 2.1f * u * u * u + 1.1f * u * u else 1f + u * u * u
        return maxOf(0f, a + (b - a) * k)
    }
    /** Una fila que se va o que llega, cuando está puesta en [k] (de 0, fuera, a 1): cuánto de su hueco ocupa… */
    fun hueco(k: Float): Float { val x = (k / .72f).coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
    /** …y cuánto se ve: la que se va se apaga antes de que suban las de debajo, y la que llega se enciende cuando ya tiene sitio. */
    fun luz(k: Float): Float = ((k - .55f) / .45f).coerceIn(0f, 1f)
    /** Los tres puntos de «está pensando», en el segundo [s]: cuánto sube (0 a 1) el [i]. Suben uno detrás de otro y descansan juntos. */
    fun punto(i: Int, s: Float): Float { val u = (s % 1.3f - .14f * i) / .5f; return if (u <= 0f || u >= 1f) 0f else .5f - .5f * cos(2 * PI.toFloat() * u) }
    /** Cada cosa con un nombre distinto, aunque se repitan: «7», «7#1», «7#2»… */
    fun sinRepetir(l: List<String>): List<String> {
        val hay = HashSet(l); val van = HashSet<String>()
        return l.map { x -> if (van.add(x)) x else { var k = 1; while ("$x#$k" in hay || !van.add("$x#$k")) k++; "$x#$k" } }
    }
}
