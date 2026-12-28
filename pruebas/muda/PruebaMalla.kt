// 9.0 · Prueba en el ordenador de las líneas y rellenos hechos de triángulos (Malla, en Cuentas.kt): que tapan lo mismo que taparía un trazo, con
// los bordes suaves, sin huecos ni trozos pintados dos veces. Se pintan aquí punto a punto, como haría la tarjeta gráfica.
// Uso: pruebas/muda/muda.sh
package prueba

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private var fallos = 0; private var van = 0
private fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

/** Lo que queda en cada punto de un cuadro de [w] por [h]: la suma de lo que ponen los triángulos (de 0 a 1), sin mezclar. */
private class Cuadro9(val w: Int, val h: Int, m: Malla) {
    val a = FloatArray(w * h); val veces = IntArray(w * h)
    init {
        for (k in 0 until m.ni step 3) {
            val p = IntArray(3) { m.idx[k + it].toInt() and 0xFFFF }; val x = FloatArray(3) { m.xy[p[it] * 2] }; val y = FloatArray(3) { m.xy[p[it] * 2 + 1] }; val q = FloatArray(3) { (m.col[p[it]] ushr 24) / 255f }
            val area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0]); if (abs(area) < 1e-9f) continue
            for (j in max(0, floor(y.min()).toInt())..min(h - 1, ceil(y.max()).toInt())) for (i in max(0, floor(x.min()).toInt())..min(w - 1, ceil(x.max()).toInt())) {
                val px = i + .5f; val py = j + .5f; val e = FloatArray(3); var dentro = true
                for (s in 0..2) {
                    val b = (s + 1) % 3; val c = (s + 2) % 3; var v = ((x[c] - x[b]) * (py - y[b]) - (y[c] - y[b]) * (px - x[b])) / area; e[s] = v
                    // (en un borde que comparten dos triángulos, solo lo pinta uno)
                    if (abs(v) < 1e-7f) { val dx = (x[c] - x[b]) * (if (area > 0) 1 else -1); val dy = (y[c] - y[b]) * (if (area > 0) 1 else -1); v = if (dy < 0 || dy == 0f && dx > 0) 1f else -1f }
                    if (v < 0f) dentro = false
                }
                if (dentro) { a[j * w + i] += e[0] * q[0] + e[1] * q[1] + e[2] * q[2]; veces[j * w + i]++ }
            }
        }
    }
    val suma: Float get() = a.sum(); val tope: Float get() = a.max(); fun en(x: Int, y: Int) = a[y * w + x]; val dobles: Int get() = veces.count { it > 1 }
}
private val BLANCO = 0xFFFFFFFF.toInt()
private fun Malla.sinRoto(): Boolean = (0 until ni).all { (idx[it].toInt() and 0xFFFF) < nv } && (0 until nv * 2).all { xy[it].isFinite() }
private fun cerca(a: Float, b: Float, p: Float) = abs(a - b) <= abs(b) * p

fun main() {
    val m = Malla(8)
    // ---- una raya con las puntas redondas
    for ((x0, y0, x1, y1, w) in listOf(listOf(20f, 20f, 80f, 20f, 9f), listOf(20f, 20f, 70f, 63f, 9f), listOf(50.3f, 12.7f, 47.1f, 85.2f, 5f), listOf(30f, 70f, 80f, 25f, 3.85f), listOf(20f, 20f, 60f, 70f, 14f), listOf(30f, 40f, 31.5f, 41f, 9f))) {
        m.vacia(); m.raya(x0, y0, x1, y1, w, BLANCO); val c = Cuadro9(100, 100, m); val l = hypot(x1 - x0, y1 - y0); val toca = l * w + PI.toFloat() * w * w / 4
        mira("una raya de $w de ancho y ${l.toInt()} de largo tapa lo que debe", cerca(c.suma, toca, .025f), "${c.suma} $toca"); mira("sin pintar nada dos veces ni pasarse", c.dobles == 0 && c.tope <= 1.0001f && m.sinRoto(), "${c.dobles} ${c.tope}")
        val ix = ((x0 + x1) / 2).toInt(); val iy = ((y0 + y1) / 2).toInt(); mira("y por el medio, del todo", c.en(ix, iy) > .99f, c.en(ix, iy))
    }
    run { m.vacia(); m.raya(20f, 50.5f, 80f, 50.5f, 5f, BLANCO); val c = Cuadro9(100, 100, m); mira("el borde es suave: de lleno a nada en un punto", c.en(50, 48) > .45f && c.en(50, 47) < .55f && c.en(50, 46) < .01f, "${c.en(50, 48)} ${c.en(50, 47)} ${c.en(50, 46)}") }
    run { m.vacia(); m.raya(10f, 10f, 90f, 80f, .5f, BLANCO); val c = Cuadro9(100, 100, m); val l = hypot(80f, 70f); mira("una más fina que un punto se ve más floja, no más ancha", cerca(c.suma, l * .5f, .12f) && c.tope < .56f, "${c.suma} ${l * .5f} ${c.tope}") }
    run { m.vacia(); m.raya(40f, 40f, 40f, 40f, 10f, BLANCO); val c = Cuadro9(100, 100, m); mira("sin largo, un punto redondo", cerca(c.suma, PI.toFloat() * 25, .03f) && m.sinRoto(), "${c.suma}") }
    run { m.vacia(); m.raya(10f, 10f, 60f, 60f, 6f, 0x80FF2040.toInt()); val c = Cuadro9(100, 100, m); mira("con medio color, a la mitad", abs(c.tope - 128 / 255f) < .003f, c.tope); mira("y lo que se apaga en el borde es el mismo color, no negro", (0 until m.nv).all { m.col[it] and 0xFFFFFF == 0xFF2040 }) }

    // ---- una cinta que sigue una curva
    run {
        val n = 60; val w = 4f; m.vacia(); m.empieza(); for (i in 0 until n) { val x = 5f + i * 290f / (n - 1); m.sigue(x, 50f + 20f * sin(x / 40f), w, BLANCO) }; m.acaba(); val c = Cuadro9(300, 100, m)
        var l = 0f; for (i in 0 until 2000) { val a = 5f + 290f * i / 2000; val b = 5f + 290f * (i + 1) / 2000; l += hypot(b - a, 20f * (sin(b / 40f) - sin(a / 40f))) }
        mira("una onda tapa su largo por su ancho", cerca(c.suma, l * w, .015f), "${c.suma} ${l * w}"); mira("sin huecos ni trozos dobles", c.dobles <= 2 && c.tope <= 1.0001f && m.sinRoto(), "${c.dobles} ${c.tope}")
        mira("y va seguida, sin cortes", (10..290).all { x -> c.en(x, (50f + 20f * sin((x + .5f) / 40f)).toInt()) > .95f })
    }
    run {
        val n = 90; val r = 60f; m.vacia(); m.empieza(); for (i in 0 until n) { val a = 2 * PI.toFloat() * i / n; m.sigue(75f + r * cos(a), 75f + r * sin(a), 6f, BLANCO) }; m.acaba(cierra = true); val c = Cuadro9(150, 150, m)
        mira("un aro cerrado, entero", cerca(c.suma, 2 * PI.toFloat() * r * 6f, .012f) && c.dobles <= 4 && c.tope <= 1.0001f && m.sinRoto(), "${c.suma} ${2 * PI.toFloat() * r * 6f} ${c.dobles}")
    }
    run {   // un aro tumbado: se dan sus dos bordes
        val n = 100; m.vacia(); m.empieza(); for (i in 0 until n) { val a = 2 * PI.toFloat() * i / n; m.entre(100f + 80f * cos(a), 60f + 40f * sin(a), 100f + 90f * cos(a), 60f + 45f * sin(a), BLANCO) }; m.acaba(cierra = true); val c = Cuadro9(200, 120, m)
        mira("un aro tumbado, dado por sus dos bordes", cerca(c.suma, PI.toFloat() * (90 * 45 - 80 * 40), .012f) && c.dobles <= 4 && m.sinRoto(), "${c.suma} ${PI.toFloat() * (90 * 45 - 80 * 40)} ${c.dobles}")
    }
    run { m.vacia(); m.empieza(); m.sigue(5f, 5f, 4f, BLANCO); m.acaba(); mira("con un solo punto no pinta nada (ni falla)", m.ni == 0); m.empieza(); m.acaba(cierra = true); mira("ni con ninguno", m.ni == 0) }
    run { m.vacia(); m.empieza(); for (i in 0 until 5) m.sigue(10f, 10f, 4f, BLANCO); m.sigue(60f, 10f, 4f, BLANCO); m.acaba(); mira("con puntos repetidos no se rompe", m.sinRoto()) }

    // ---- lo de debajo de una onda, que se apaga hasta el suelo
    run {
        val n = 40; val w = 200; val suelo = 100f; val alto = 60f; m.vacia(); m.empieza(); for (i in 0 until n) { val x = -2f + i * 204f / (n - 1); m.sigue(x, 55f + 18f * sin(x / 25f), 1f, 0) }; m.falda(suelo, alto, 0x3366CC, 200); val c = Cuadro9(w, 110, m)
        var peor = 0f; for (x in 3 until w - 3 step 7) for (y in 0 until 110) { val borde = 55f + 18f * sin((x + .5f) / 25f); val py = y + .5f; if (abs(py - borde) < 2.2f || abs(py - suelo) < 1f) continue; val toca = if (py < borde || py > suelo) 0f else (200 / 255f) * min(1f, (suelo - py) / alto); peor = max(peor, abs(c.en(x, y) - toca)) }
        mira("lleno arriba y apagándose hasta el suelo, como el degradado", peor < .02f, peor); mira("sin trozos dobles", c.dobles <= 6 && m.sinRoto(), c.dobles)
        mira("todo del mismo color", (0 until m.nv).all { m.col[it] and 0xFFFFFF == 0x3366CC })
    }

    // ---- una cortina de luz que cuelga de la curva: cada punto con su color y su fuerza
    run {
        val n = 40; val suelo = 100f
        fun y(x: Float) = 40f + 18f * sin(x / 25f)
        fun f(x: Float) = 120f + 100f * sin(x / 18f)
        m.vacia(); m.empieza(); for (i in 0 until n) { val x = -2f + i * 204f / (n - 1); m.sigue(x, y(x), 1f, (f(x).toInt() shl 24) or 0x3366CC) }; m.cortina(suelo); val c = Cuadro9(200, 110, m)
        var peor = 0f; for (x in 3 until 197 step 7) for (py in 0 until 110) { val u = (py + .5f - y(x + .5f)) / (suelo - y(x + .5f)); if (abs(u) < .05f || abs(u - 1) < .05f || abs(u - .4f) < .05f) continue
            val toca = if (u < 0 || u > 1) 0f else f(x + .5f) / 255f * (if (u < .4f) 1 - u / .4f * .62f else .38f * (1 - (u - .4f) / .6f)); peor = max(peor, abs(c.en(x, py) - toca)) }
        mira("una cortina: donde cuelga, con su fuerza, y se apaga hasta el suelo (deprisa al principio)", peor < .03f, peor); mira("sin trozos dobles ni rotos", c.dobles <= 6 && m.sinRoto(), c.dobles)
        m.vacia(); m.empieza(); m.sigue(3f, 3f, 1f, BLANCO); m.cortina(suelo); mira("de un solo punto no cuelga nada", m.ni == 0)
    }

    // ---- de un color a otro
    run { val a = 0xFF104080.toInt(); val b = 0x80F0C000.toInt(); mira("de un color a otro: al principio uno, al final el otro y a la mitad, la mitad", Malla.entre(a, b, 0f) == a && Malla.entre(a, b, 1f) == b && Malla.entre(a, b, .5f) == 0xC0808040.toInt(), Integer.toHexString(Malla.entre(a, b, .5f))) }

    // ---- sitio
    run { m.vacia(); repeat(300) { m.raya(it % 90 + 3f, 5f, it % 90 + 3f, 90f, 3f, BLANCO) }; mira("crece lo que haga falta", m.nv > 5000 && m.sinRoto(), m.nv); val v = m.nv; m.vacia(); m.raya(3f, 5f, 3f, 90f, 3f, BLANCO); mira("y al vaciarla empieza de cero", m.nv * 300 == v, "${m.nv} $v") }
    println("$van pruebas, $fallos mal"); if (fallos > 0) kotlin.system.exitProcess(1)
}
