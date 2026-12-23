package __PACKAGE__

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 · Líneas, curvas y rellenos hechos de triángulos (sin nada de Android, con su prueba en pruebas/muda).
 *
 * Un trazo que cambia en cada fotograma (una onda, un aro inclinado, una raya con las puntas redondas) lo dibuja el procesador punto a
 * punto, y hay que mandarle el dibujo a la tarjeta gráfica cada vez: con las 72 barras del disco y las ondas del fondo, eso era casi
 * todo lo que costaba Inicio con música. Hechos de triángulos los dibuja ella sola, todos de una vez, y se ven igual: el borde se apaga
 * en un punto de ancho, que es lo que hace el trazo.
 *
 * Se vacía, se le va poniendo todo en orden (lo último, encima) y se pinta de una vez con `Canvas.malla`.
 */
internal class Malla(v: Int = 512) {
    /** Las esquinas (x, y), el color de cada una y, de tres en tres, los triángulos. */
    var xy = FloatArray(v * 2); private set
    var col = IntArray(v * 2); private set
    var idx = ShortArray(v * 4); private set
    var nv = 0; private set
    var ni = 0; private set
    fun vacia() { nv = 0; ni = 0; n = 0 }

    private fun sitio(v: Int, i: Int) {
        if ((nv + v) * 2 > xy.size) { val q = max(xy.size * 2, (nv + v) * 2); xy = xy.copyOf(q); col = col.copyOf(q) }   // (Android pide tantos colores como números)
        if (ni + i > idx.size) idx = idx.copyOf(max(idx.size * 2, ni + i))
    }
    private fun v(x: Float, y: Float, c: Int) { xy[nv * 2] = x; xy[nv * 2 + 1] = y; col[nv++] = c }
    private fun t(a: Int, b: Int, c: Int) { idx[ni++] = a.toShort(); idx[ni++] = b.toShort(); idx[ni++] = c.toShort() }

    // ---------------------------------------------------------------- una raya
    /** Una raya recta con las puntas redondas (sin largo, un punto redondo). */
    fun raya(x0: Float, y0: Float, x1: Float, y1: Float, ancho: Float, color: Int) {
        val m = ancho / 2; val l = hypot(x1 - x0, y1 - y0); val ux = if (l > 1e-4f) (x1 - x0) / l else 1f; val uy = if (l > 1e-4f) (y1 - y0) / l else 0f
        // (más fina que un punto: del mismo ancho que uno, y más floja)
        val c = if (ancho < 1f) floja(color, ancho) else color; val fuera = max(m, .5f) + .5f; val dentro = max(m, .5f) - .5f; val nada = color and 0xFFFFFF
        val s = if (m < 3f) 6 else if (m < 9f) 8 else 12; val p = 2 * (s + 1); sitio(2 * p, (p - 2) * 3 + p * 6); val b = nv; val giro = SENOS[s]!!
        for (r in 0..1) { val q = if (r == 0) dentro else fuera; val k = if (r == 0) c else nada
            for (i in 0..s) { val co = giro[2 * i]; val se = giro[2 * i + 1]; v(x1 + q * (ux * co - uy * se), y1 + q * (uy * co + ux * se), k) }   // (la punta de delante, de un lado al otro)
            for (i in 0..s) { val co = -giro[2 * i]; val se = -giro[2 * i + 1]; v(x0 + q * (ux * co - uy * se), y0 + q * (uy * co + ux * se), k) } }
        for (i in 1 until p - 1) t(b, b + i, b + i + 1)
        for (i in 0 until p) { val j = (i + 1) % p; t(b + i, b + p + i, b + p + j); t(b + i, b + p + j, b + j) }
    }

    // ---------------------------------------------------------------- una curva
    private var n = 0; private var a = FloatArray(128 * 4); private var k = IntArray(128); private var sueltos = false
    private fun otro(x: Float, y: Float, z: Float, w: Float, c: Int) { if (n == k.size) { a = a.copyOf(n * 8); k = k.copyOf(n * 2) }; a[n * 4] = x; a[n * 4 + 1] = y; a[n * 4 + 2] = z; a[n * 4 + 3] = w; k[n++] = c }
    /** Empieza una curva: después, sus puntos ([sigue] o [entre], no los dos) y [acaba] (o [falda]). */
    fun empieza() { n = 0 }
    /** Pasa por ([x], [y]) con ese ancho. */
    fun sigue(x: Float, y: Float, ancho: Float, color: Int) { sueltos = false; otro(x, y, ancho, 0f, color) }
    /** Va de un borde al otro (para lo que está inclinado: cada borde, donde se ve). */
    fun entre(xa: Float, ya: Float, xb: Float, yb: Float, color: Int) { sueltos = true; otro(xa, ya, xb, yb, color) }

    /** La curva, entera ([cierra]: el último punto se une con el primero). */
    fun acaba(cierra: Boolean = false) {
        val q = n; n = 0; if (q < 2) return
        sitio(q * 4, (if (cierra) q else q - 1) * 18); val b = nv
        for (i in 0 until q) {
            var xa: Float; var ya: Float; var xb: Float; var yb: Float; var c = k[i]
            if (sueltos) { xa = a[i * 4]; ya = a[i * 4 + 1]; xb = a[i * 4 + 2]; yb = a[i * 4 + 3] }
            else {
                // (hacia dónde va en ese punto: del de antes al de después)
                var u = i; var w = i; while (true) { val x = if (u > 0) u - 1 else if (cierra) q - 1 else u; if (x == u || x == i) break; u = x; if (a[u * 4] != a[i * 4] || a[u * 4 + 1] != a[i * 4 + 1]) break }
                while (true) { val x = if (w < q - 1) w + 1 else if (cierra) 0 else w; if (x == w || x == i) break; w = x; if (a[w * 4] != a[i * 4] || a[w * 4 + 1] != a[i * 4 + 1]) break }
                val dx = a[w * 4] - a[u * 4]; val dy = a[w * 4 + 1] - a[u * 4 + 1]; val l = hypot(dx, dy); val an = a[i * 4 + 2]; val m = max(an, 1f) / 2; if (an < 1f) c = floja(c, an)
                val nx = if (l > 1e-4f) -dy / l * m else 0f; val ny = if (l > 1e-4f) dx / l * m else m
                xa = a[i * 4] + nx; ya = a[i * 4 + 1] + ny; xb = a[i * 4] - nx; yb = a[i * 4 + 1] - ny
            }
            // de fuera a dentro: nada, el color, el color, nada (el borde se apaga en un punto)
            val dx = xb - xa; val dy = yb - ya; val l = hypot(dx, dy); if (sueltos && l < 1f) c = floja(c, 2 * l / (l + 1)); val f = if (l > 1e-4f) min(.5f, l / 2) / l else 0f; val g = if (l > 1e-4f) .5f / l else 0f; val nada = c and 0xFFFFFF
            v(xa - dx * g, ya - dy * g, nada); v(xa + dx * f, ya + dy * f, c); v(xb - dx * f, yb - dy * f, c); v(xb + dx * g, yb + dy * g, nada)
        }
        for (i in 0 until (if (cierra) q else q - 1)) { val p = b + i * 4; val s = b + (i + 1) % q * 4; for (j in 0..2) { t(p + j, p + j + 1, s + j + 1); t(p + j, s + j + 1, s + j) } }
    }

    /** Lo de debajo de la curva, hasta el [suelo]: con [alfa] a [alto] del suelo (y más arriba), y apagándose hasta nada en él. */
    fun falda(suelo: Float, alto: Float, rgb: Int, alfa: Int) {
        val q = n; n = 0; if (q < 2) return
        sitio(q * 4, (q - 1) * 18); val b = nv; val c = rgb and 0xFFFFFF; val techo = suelo - alto
        fun tinta(y: Float) = ((alfa * ((suelo - y) / alto).coerceIn(0f, 1f)).roundToInt() shl 24) or c
        for (i in 0 until q) { val x = a[i * 4]; val y = a[i * 4 + 1]; val z = min(suelo, max(y + .5f, techo)); v(x, y - .5f, c); v(x, y + .5f, tinta(y + .5f)); v(x, z, tinta(z)); v(x, suelo, c) }
        for (i in 0 until q - 1) { val p = b + i * 4; val s = p + 4; for (j in 0..2) { t(p + j, p + j + 1, s + j + 1); t(p + j, s + j + 1, s + j) } }
    }

    private fun floja(c: Int, x: Float): Int = (((c ushr 24) * x.coerceIn(0f, 1f)).roundToInt() shl 24) or (c and 0xFFFFFF)
    companion object {
        /** Del color [a] (con [u] a 0) al [b] (con 1). */
        fun entre(a: Int, b: Int, u: Float): Int { var c = 0; for (s in 0..24 step 8) { val x = a ushr s and 255; val y = b ushr s and 255; c = c or ((x + ((y - x) * u).roundToInt()) shl s) }; return c }
        /** Media vuelta en 6, 8 o 12 trozos, de -90° a 90° (coseno y seno). */
        private val SENOS = arrayOfNulls<FloatArray>(13).also { t -> for (s in intArrayOf(6, 8, 12)) t[s] = FloatArray(2 * s + 2) { i -> val g = -PI / 2 + PI * (i / 2) / s; (if (i % 2 == 0) cos(g) else sin(g)).toFloat() } }
    }
}
