package __PACKAGE__

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 8.4 beta 16 · El agua de Nova. Nadie anima sus olas: salen de tres cuentas pequeñas que se hacen en cada fotograma.
 *  - [Agua]: la piel es la de una gota. Lo que la empuja (el dedo, el bombo, frenar de golpe, un brazo que tira) se
 *    vuelve una ola que la recorre entera y se apaga.
 *  - [Corriente]: el agua de dentro. Cuando ella para, sigue moviéndose un rato y arrastra los pliegues de luz.
 *  - [Brazo]: un bracito de seis puntos con peso; se estira, se queda atrás, y su agua corre hacia la mano.
 */

/** El cuerpo en reposo: hasta dónde llega en cada dirección (la misma cuenta que `radio` en [MascotaShaders]). */
internal object Forma {
    private fun b(x: Float, y: Float, cx: Float, cy: Float, a: Float, k: Float) = a * exp(k * (x * cx + y * cy - 1f))
    fun radio(x: Float, y: Float, z: Float): Float {
        val h = x * x + y * y; val le = 1f / sqrt(h + z * z * .5184f); val lg = 1f / sqrt(h + z * z * .1764f); val ex = x * le; val ey = y * le
        val u = (sqrt(h) / .55f).coerceIn(0f, 1f); val s = u * u * (3f - 2f * u)
        return .920f + b(ex, ey, -.075f, .997f, .172f, 4.9f) + s * b(x * lg, y * lg, -.394f, .919f, -.205f, 24.4f) + b(ex, ey, -.878f, .478f, .130f, 18.7f) + b(ex, ey, -.988f, -.156f, .205f, 20.2f) +
            b(ex, ey, .829f, -.559f, .035f, 38.8f) + b(ex, ey, .931f, -.364f, .109f, 8.2f) + b(ex, ey, -.148f, -.989f, .104f, 5.5f)
    }
}

/**
 * La malla del cuerpo: una esfera de triángulos casi iguales (un icosaedro partido varias veces). Los puntos de cada nivel
 * son los primeros del siguiente, y cada punto nuevo nace en medio de otros dos ([pa] y [pb]): así las olas se calculan
 * con pocos puntos y se afinan para el dibujo.
 */
internal class Esfera(niveles: Int) {
    val n: Int; val v: FloatArray; val pa: IntArray; val pb: IntArray; val caras = ArrayList<ShortArray>()
    init {
        val total = 10 * (1 shl (2 * niveles)) + 2; v = FloatArray(total * 3); pa = IntArray(total); pb = IntArray(total); var k = 0
        fun pon(x: Float, y: Float, z: Float, a: Int, b: Int): Int { val l = sqrt(x * x + y * y + z * z); v[k * 3] = x / l; v[k * 3 + 1] = y / l; v[k * 3 + 2] = z / l; pa[k] = a; pb[k] = b; return k++ }
        val t = (1f + sqrt(5f)) / 2f; val q = floatArrayOf(-1f, t, 1f, t, -1f, -t, 1f, -t)
        for (i in 0..3) pon(q[i * 2], q[i * 2 + 1], 0f, 0, 0); for (i in 0..3) pon(0f, q[i * 2], q[i * 2 + 1], 0, 0); for (i in 0..3) pon(q[i * 2 + 1], 0f, q[i * 2], 0, 0)
        var f = intArrayOf(0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1)
        repeat(niveles) {
            val mitad = HashMap<Int, Int>(f.size); val g = IntArray(f.size * 4); var j = 0
            fun m(a: Int, b: Int): Int { val c = min(a, b) * 20000 + max(a, b); return mitad.getOrPut(c) { pon(v[a * 3] + v[b * 3], v[a * 3 + 1] + v[b * 3 + 1], v[a * 3 + 2] + v[b * 3 + 2], a, b) } }
            for (i in f.indices step 3) {
                val a = f[i]; val b = f[i + 1]; val c = f[i + 2]; val x = m(a, b); val y = m(b, c); val z = m(c, a)
                g[j++] = a; g[j++] = x; g[j++] = z; g[j++] = b; g[j++] = y; g[j++] = x; g[j++] = c; g[j++] = z; g[j++] = y; g[j++] = x; g[j++] = y; g[j++] = z
            }
            f = g; caras.add(ShortArray(f.size) { f[it].toShort() })
        }
        n = k
    }
    /** El radio en reposo de cada punto y hacia dónde crece (4 números por punto): la tarjeta gráfica no lo tiene que calcular. */
    fun forma(): FloatArray {
        val o = FloatArray(n * 4); val g = FloatArray(3)
        for (i in 0 until n) { val x = v[i * 3]; val y = v[i * 3 + 1]; val z = v[i * 3 + 2]; o[i * 4] = Forma.radio(x, y, z); pendiente(x, y, z, g) { a, b, c -> Forma.radio(a, b, c) }; for (j in 0..2) o[i * 4 + 1 + j] = g[j] }
        return o
    }
    companion object {
        /** Hacia dónde crece [f] sobre la esfera en ese punto (tanteando a los lados). */
        inline fun pendiente(x: Float, y: Float, z: Float, g: FloatArray, f: (Float, Float, Float) -> Float) {
            val arriba = abs(y) < .95f; var ax = if (arriba) z else 0f; var ay = if (arriba) 0f else -z; var az = if (arriba) -x else y
            val l = sqrt(ax * ax + ay * ay + az * az); ax /= l; ay /= l; az /= l; val bx = y * az - z * ay; val by = z * ax - x * az; val bz = x * ay - y * ax; val e = .03f; val m = 1f / sqrt(1f + e * e); val d = .5f / e
            val p = (f((x + e * ax) * m, (y + e * ay) * m, (z + e * az) * m) - f((x - e * ax) * m, (y - e * ay) * m, (z - e * az) * m)) * d
            val q = (f((x + e * bx) * m, (y + e * by) * m, (z + e * bz) * m) - f((x - e * bx) * m, (y - e * by) * m, (z - e * bz) * m)) * d
            g[0] = p * ax + q * bx; g[1] = p * ay + q * by; g[2] = p * az + q * bz
        }
    }
}

/** Las olas de su piel: una membrana de agua sobre la esfera (642 puntos), con su tensión y su freno. */
internal class Agua(private val e: Esfera) {
    private val n = N3; private val vec = IntArray(n * 6) { -1 }; private val masa = FloatArray(n); private val inv = FloatArray(n)
    private val u = FloatArray(n); private val w = FloatArray(n); private val f = FloatArray(n); private val lu = FloatArray(n); private val lw = FloatArray(n)
    private val s = FloatArray(n); private val g = FloatArray(n * 3); private val gs = FloatArray(n * 3); private val r0 = FloatArray(n * 3)
    /** Por cada punto: altura, pendiente (x, y, z) y curva del agua; y altura y pendiente de las capas de dentro, que la siguen tarde. */
    val sale = FloatArray(e.n * PASO)
    /** Lo alta que va la ola más alta. */
    var alta = 0f; private set

    init {
        for (c in e.caras[2].indices step 3) for (j in 0..2) { une(e.caras[2][c + j].toInt(), e.caras[2][c + (j + 1) % 3].toInt()); une(e.caras[2][c + (j + 1) % 3].toInt(), e.caras[2][c + j].toInt()) }
        var tot = 0f; val v = e.v; val p = FloatArray(3)
        for (i in 0 until n) { var h = 0f; for (j in 0..5) { val k = vec[i * 6 + j]; if (k < 0) continue; val x = v[k * 3] - v[i * 3]; val y = v[k * 3 + 1] - v[i * 3 + 1]; val z = v[k * 3 + 2] - v[i * 3 + 2]; h += x * x + y * y + z * z }
            inv[i] = 4f / h; masa[i] = h; tot += h; Esfera.pendiente(v[i * 3], v[i * 3 + 1], v[i * 3 + 2], p) { a, b, c -> Forma.radio(a, b, c) }; for (j in 0..2) r0[i * 3 + j] = p[j] }
        for (i in 0 until n) masa[i] /= tot
    }
    private fun une(a: Int, b: Int) { for (j in 0..5) { val k = vec[a * 6 + j]; if (k == b) return; if (k < 0) { vec[a * 6 + j] = b; return } } }

    // ---------------------------------------------------------------------------------------------- lo que la empuja
    /** Un golpe ahí ([x], [y], [z]: hacia dónde desde su centro): [v] a qué velocidad sale (o entra, si es menos que 0) y [ancho] en radianes. */
    fun golpe(x: Float, y: Float, z: Float, ancho: Float, v: Float) = brocha(w, x, y, z, ancho, v)
    /** Lo mismo, pero apretando mientras dura el fotograma. */
    fun aprieta(x: Float, y: Float, z: Float, ancho: Float, fuerza: Float) = brocha(f, x, y, z, ancho, fuerza)
    private fun brocha(a: FloatArray, x: Float, y: Float, z: Float, ancho: Float, k: Float) {
        val l = 1f / max(sqrt(x * x + y * y + z * z), 1e-4f); val px = x * l; val py = y * l; val pz = z * l; val q = 1f / (ancho * ancho); val v = e.v
        // (una campana: (1 + c/8)⁸ es casi exp(c), y esto se hace miles de veces por fotograma)
        for (i in 0 until n) { val c = (v[i * 3] * px + v[i * 3 + 1] * py + v[i * 3 + 2] * pz - 1f) * q; if (c > -8f) { var b = 1f + c * .125f; b *= b; b *= b; a[i] += k * b * b } }
    }
    /** Lo que se nota al moverse el cuerpo: al arrancar se aplasta y el agua se queda atrás; al girar deprisa, se ensancha; y sus bultos llegan tarde. */
    fun inercia(ax: Float, ay: Float, az: Float, gx: Float, gy: Float, gz: Float, wx: Float, wy: Float, wz: Float) {
        val m = sqrt(ax * ax + ay * ay + az * az); val im = 1f / max(m, 1e-3f); val w2 = wx * wx + wy * wy + wz * wz; val v = e.v
        for (i in 0 until n) {
            val x = v[i * 3]; val y = v[i * 3 + 1]; val z = v[i * 3 + 2]; val c = (x * ax + y * ay + z * az) * im; val wd = x * wx + y * wy + z * wz; val rx = r0[i * 3]; val ry = r0[i * 3 + 1]; val rz = r0[i * 3 + 2]
            f[i] += -m * (K2 * (1.5f * c * c - .5f) + K3 * (2.5f * c * c - 1.5f) * c) + KG * (w2 / 3f - wd * wd) +
                KL * (ax * rx + ay * ry + az * rz) + KA * ((gy * z - gz * y) * rx + (gz * x - gx * z) * ry + (gx * y - gy * x) * rz)
        }
    }

    // ---------------------------------------------------------------------------------------------- un fotograma
    private fun lap(a: FloatArray, o: FloatArray) { for (i in 0 until n) { val b = a[i]; var t = 0f; var j = i * 6; val h = j + 6; while (j < h) { val k = vec[j]; if (k >= 0) t += a[k] - b; j++ }; o[i] = t * inv[i] } }
    /** Sin hincharse ni irse de sitio: el agua es la que es. */
    private fun quieta(a: FloatArray) {
        var m = 0f; var x = 0f; var y = 0f; var z = 0f; val v = e.v
        for (i in 0 until n) { val q = a[i] * masa[i]; m += q; x += q * v[i * 3]; y += q * v[i * 3 + 1]; z += q * v[i * 3 + 2] }
        x *= 3f; y *= 3f; z *= 3f; for (i in 0 until n) a[i] -= m + x * v[i * 3] + y * v[i * 3 + 1] + z * v[i * 3 + 2]
    }
    fun avanza(dt: Float) {
        val m = max(1, ceil(dt / .0105f).toInt()); val h = dt / m
        for (k in 0 until m) { lap(u, lu); lap(w, lw); for (i in 0 until n) { val y = w[i] + h * (C2 * lu[i] + NU * lw[i] - GA * w[i] + f[i]); w[i] = y; u[i] += h * y } }
        quieta(u); quieta(w); val q = 1f - exp(-dt / .11f); alta = 0f; var mal = false
        for (i in 0 until n) { f[i] = 0f; s[i] += (u[i] - s[i]) * q; val a = abs(u[i]); if (a > alta) alta = a; if (a.isNaN() || a > 3f) mal = true }
        if (mal) { u.fill(0f); w.fill(0f); s.fill(0f); alta = 0f }
    }
    /** La altura del agua en el punto de la malla [i] (ya con su tope). */
    fun altura(i: Int): Float = tope(u[i])
    private fun tope(x: Float): Float = x / sqrt(1f + x * x * TOPE)
    /** El punto de la malla más cercano a esa dirección. */
    fun cerca(x: Float, y: Float, z: Float): Int { var b = 0; var m = -9f; val v = e.v; for (i in 0 until n) { val c = v[i * 3] * x + v[i * 3 + 1] * y + v[i * 3 + 2] * z; if (c > m) { m = c; b = i } }; return b }

    /** Lo que necesita el dibujo, para los primeros [hasta] puntos de la malla. */
    fun prepara(hasta: Int) {
        lap(u, lu); val v = e.v; val o = sale
        for (i in 0 until n) {
            var x = 0f; var y = 0f; var z = 0f; var sx = 0f; var sy = 0f; var sz = 0f; val q = inv[i] * .5f; val a = u[i]; val b = s[i]; var j = i * 6; val h = j + 6
            while (j < h) { val k = vec[j]; if (k >= 0) { val d = u[k] - a; val d2 = s[k] - b; val ex = v[k * 3] - v[i * 3]; val ey = v[k * 3 + 1] - v[i * 3 + 1]; val ez = v[k * 3 + 2] - v[i * 3 + 2]; x += ex * d; y += ey * d; z += ez * d; sx += ex * d2; sy += ey * d2; sz += ez * d2 }; j++ }
            val t1 = 1f / sqrt(1f + a * a * TOPE); val k1 = q * t1 * t1 * t1; val t2 = 1f / sqrt(1f + b * b * TOPE); val k2 = q * t2 * t2 * t2; val p = i * PASO
            o[p] = a * t1; o[p + 1] = x * k1; o[p + 2] = y * k1; o[p + 3] = z * k1; o[p + 4] = lu[i]; o[p + 5] = b * t2; o[p + 6] = sx * k2; o[p + 7] = sy * k2; o[p + 8] = sz * k2
        }
        for (i in n until min(hasta, e.n)) { medio(i, 0, true); medio(i, 5, false) }
    }
    /** En medio de dos puntos: la curva que pasa por los dos con sus pendientes (sin esquinas). */
    private fun medio(i: Int, d: Int, curva: Boolean) {
        val o = sale; val v = e.v; val a = e.pa[i]; val b = e.pb[i]; val p = a * PASO + d; val q = b * PASO + d; val r = i * PASO + d
        val x = v[b * 3] - v[a * 3]; val y = v[b * 3 + 1] - v[a * 3 + 1]; val z = v[b * 3 + 2] - v[a * 3 + 2]; val l2 = x * x + y * y + z * z
        val ga = o[p + 1] * x + o[p + 2] * y + o[p + 3] * z; val gb = o[q + 1] * x + o[q + 2] * y + o[q + 3] * z; val k = (1.5f * (o[q] - o[p]) - .75f * (ga + gb)) / l2
        var gx = .5f * (o[p + 1] + o[q + 1]) + k * x; var gy = .5f * (o[p + 2] + o[q + 2]) + k * y; var gz = .5f * (o[p + 3] + o[q + 3]) + k * z
        val c = gx * v[i * 3] + gy * v[i * 3 + 1] + gz * v[i * 3 + 2]; gx -= c * v[i * 3]; gy -= c * v[i * 3 + 1]; gz -= c * v[i * 3 + 2]
        o[r] = .5f * (o[p] + o[q]) + (ga - gb) * .125f; o[r + 1] = gx; o[r + 2] = gy; o[r + 3] = gz; if (curva) o[r + 4] = .5f * (o[p + 4] + o[q + 4])
    }

    companion object {
        const val N3 = 642; const val N4 = 2562; const val PASO = 9
        /** Cómo de deprisa corren las olas (al cuadrado: 3,4 radios por segundo), lo que se frenan todas y lo que se frenan las finas. */
        private const val C2 = 11.6f; private const val GA = 1.7f; private const val NU = .085f; private const val TOPE = 1f / (.17f * .17f)
        private const val K2 = .10f; private const val K3 = .055f; private const val KG = .16f; private const val KL = .16f; private const val KA = .22f
    }
}

/**
 * El agua de dentro, vista de frente: un remolino de 32×32 que no se puede comprimir. No se dibuja: dice cuánto se ha
 * movido lo que hay en cada sitio ([D]), y los pliegues de luz van con ello.
 */
internal class Corriente {
    private val m = N + 2; private var vx = FloatArray(m * m); private var vy = FloatArray(m * m); private var ox = FloatArray(m * m); private var oy = FloatArray(m * m)
    private var dx = FloatArray(m * m); private var dy = FloatArray(m * m); private var ex = FloatArray(m * m); private var ey = FloatArray(m * m)
    private val p = FloatArray(m * m); private val di = FloatArray(m * m); private val den = BooleanArray(m * m); private val cx = FloatArray(m)
    /** Lo que se ha movido lo que hay en cada sitio: de dónde viene (dos números por punto). */
    val D = FloatArray(N * N * 2)
    private var falta = 0f; private var fgx = 0f; private var fgy = 0f; private var fgr = 0f
    init { for (i in 0 until m) cx[i] = (i - .5f) / N * 2f * LADO - LADO; for (j in 1..N) for (i in 1..N) den[j * m + i] = cx[i] * cx[i] + cx[j] * cx[j] < 1.06f * 1.06f }

    /** Ella gira en el plano (cuánto cambia su velocidad de giro) o arranca hacia un lado (cuánto cambia su velocidad): el agua se queda. */
    fun frena(giro: Float, x: Float, y: Float) { fgr += giro; fgx += x; fgy += y }
    /** Un chorro en ([x], [y]) del disco, de ancho [r]. */
    fun chorro(x: Float, y: Float, r: Float, fx: Float, fy: Float) {
        val q = 1f / (r * r); for (j in 1..N) for (i in 1..N) { val k = j * m + i; if (!den[k]) continue; val a = cx[i] - x; val b = cx[j] - y; val d = (a * a + b * b) * q; if (d < 5f) { val g = exp(-d); vx[k] += fx * g; vy[k] += fy * g } }
    }
    /** Devuelve si ha cambiado (se calcula unas 40 veces por segundo, aunque se dibuje más). */
    fun avanza(dt: Float): Boolean {
        falta += dt; if (falta < .0235f) return false; val h = min(falta, .06f); falta = 0f
        if (abs(fgr) + abs(fgx) + abs(fgy) > 1e-5f) {
            for (j in 1..N) for (i in 1..N) { val k = j * m + i; if (!den[k]) continue; val x = cx[i]; val y = cx[j]; val c = max(1f - (x * x + y * y), 0f); vx[k] += fgr * y - fgx * c; vy[k] += -fgr * x - fgy * c }
            fgr = 0f; fgx = 0f; fgy = 0f
        }
        proyecta(); mueve(h); return true
    }
    /** Que no se amontone en ningún sitio: se le quita lo que sobra con la presión. */
    private fun proyecta() {
        for (j in 1..N) for (i in 1..N) { val k = j * m + i; if (!den[k]) { vx[k] = 0f; vy[k] = 0f } }
        for (j in 1..N) for (i in 1..N) { val k = j * m + i; di[k] = if (den[k]) .5f * (vx[k + 1] - vx[k - 1] + vy[k + m] - vy[k - m]) else 0f }
        for (v in 0 until 12) for (c in 0..1) for (j in 1..N) { var i = 1 + (j + c) % 2; while (i <= N) { val k = j * m + i; if (den[k]) { val o = p[k]
            val a = if (den[k - 1]) p[k - 1] else o; val b = if (den[k + 1]) p[k + 1] else o; val d = if (den[k - m]) p[k - m] else o; val e = if (den[k + m]) p[k + m] else o; p[k] = o + 1.5f * ((a + b + d + e - di[k]) * .25f - o) }; i += 2 } }
        for (j in 1..N) for (i in 1..N) { val k = j * m + i; if (!den[k]) continue; val o = p[k]
            vx[k] -= .5f * ((if (den[k + 1]) p[k + 1] else o) - (if (den[k - 1]) p[k - 1] else o)); vy[k] -= .5f * ((if (den[k + m]) p[k + m] else o) - (if (den[k - m]) p[k - m] else o)) }
    }
    private fun mueve(h: Float) {
        val esc = N / (2f * LADO); val fr = exp(-h * 1.05f); val vu = exp(-h / 2.6f); var q = 0; var mal = false
        for (j in 1..N) for (i in 1..N) {
            val k = j * m + i; val a = vx[k]; val b = vy[k]; val x = (i - a * h * esc).coerceIn(1f, N.toFloat()); val y = (j - b * h * esc).coerceIn(1f, N.toFloat())
            val x0 = min(x.toInt(), N - 1); val y0 = min(y.toInt(), N - 1); val s = x - x0; val t = y - y0; val z = y0 * m + x0; val w0 = (1 - s) * (1 - t); val w1 = s * (1 - t); val w2 = (1 - s) * t; val w3 = s * t
            ox[k] = (vx[z] * w0 + vx[z + 1] * w1 + vx[z + m] * w2 + vx[z + m + 1] * w3) * fr; oy[k] = (vy[z] * w0 + vy[z + 1] * w1 + vy[z + m] * w2 + vy[z + m + 1] * w3) * fr
            var u = (dx[z] * w0 + dx[z + 1] * w1 + dx[z + m] * w2 + dx[z + m + 1] * w3 - a * h) * vu; var v = (dy[z] * w0 + dy[z + 1] * w1 + dy[z + m] * w2 + dy[z + m + 1] * w3 - b * h) * vu
            val l = 1f / sqrt(1f + (u * u + v * v) * 5f); D[q++] = u * l; D[q++] = v * l; val l2 = 1f / sqrt(1f + max(u * u + v * v - .16f, 0f)); u *= l2; v *= l2; ex[k] = u; ey[k] = v; if (u.isNaN() || v.isNaN()) mal = true
        }
        var t = vx; vx = ox; ox = t; t = vy; vy = oy; oy = t; t = dx; dx = ex; ex = t; t = dy; dy = ey; ey = t
        if (mal) { vx.fill(0f); vy.fill(0f); dx.fill(0f); dy.fill(0f); p.fill(0f); D.fill(0f) }
    }
    companion object { const val N = 32; const val LADO = 1.12f }
}

/**
 * Un bracito de agua: seis puntos, del hombro a la mano. Cada uno quiere ir a su sitio de la postura, pero tira de él el
 * de antes y pesa: la mano llega la última, se pasa y vuelve. Si se estira, adelgaza; y el agua de dentro corre hacia la
 * punta cuando lo sacude o cuelga.
 */
internal class Brazo {
    /** Los puntos (en el mundo) y lo grueso que está en cada uno. */
    val x = FloatArray(18); val grueso = FloatArray(6); private val v = FloatArray(18); private val ta = FloatArray(18)
    private val lleno = FloatArray(L); private val corre = FloatArray(L + 1); private var hecho = false

    private val t = FloatArray(18); private val re = FloatArray(18)

    /** Pone el brazo en su sitio de golpe (al empezar). */
    private fun coloca(o: FloatArray) { for (i in 0 until 18) { t[i] = o[i]; re[i] = o[i] - o[i % 3]; x[i] = t[i]; v[i] = 0f; ta[i] = t[i] }; for (i in 0 until L) { lleno[i] = 0f; corre[i] = 0f }; corre[L] = 0f; hecho = true }

    /** Un brazo no encoge ni se pliega sobre sí mismo: cada trozo de [p] mide al menos lo suyo, y gira lo que da de sí lo gordo que es (si no, el tubo se corta a sí mismo). [q]: hacia dónde iría, y lo que mediría, cada uno. */
    private fun doma(p: FloatArray, q: FloatArray?) {
        var ex = 0f; var ey = 0f; var ez = 0f; var ma = 0f
        for (i in 1..5) {
            val j = i * 3; val a = j - 3; var lx = p[j] - p[a]; var ly = p[j + 1] - p[a + 1]; var lz = p[j + 2] - p[a + 2]; val l = sqrt(lx * lx + ly * ly + lz * lz); var n = 0f
            if (q != null) { val qx = q[j] - q[a]; val qy = q[j + 1] - q[a + 1]; val qz = q[j + 2] - q[a + 2]; n = max(sqrt(qx * qx + qy * qy + qz * qz), .02f); if (l <= 1e-4f) { lx = qx / n; ly = qy / n; lz = qz / n } }
            if (l > 1e-4f) { lx /= l; ly /= l; lz /= l } else if (q == null) { lx = ex; ly = ey; lz = ez }
            val m = max(l, if (q == null) TROZO else max(.66f * n, TROZO * .85f)); var pl = m > l
            if (i > 1) { val c = lx * ex + ly * ey + lz * ez; val g = min(.90f, (ma + m) * .5f / (DOBLA * (if (q == null) 1f else grueso[i - 1]))); val cg = cos(g)
                if (c < cg) { val ox = lx - ex * c; val oy = ly - ey * c; val oz = lz - ez * c; val o1 = sin(g) / max(sqrt(ox * ox + oy * oy + oz * oz), 1e-3f); lx = ex * cg + ox * o1; ly = ey * cg + oy * o1; lz = ez * cg + oz * o1; pl = true } }
            if (pl) { p[j] = p[a] + lx * m; p[j + 1] = p[a + 1] + ly * m; p[j + 2] = p[a + 2] + lz * m; if (q != null) for (k in 0..2) v[j + k] *= .85f }
            ex = lx; ey = ly; ez = lz; ma = m
        }
    }

    /** [o]: dónde le toca estar a cada punto. */
    fun avanza(dt: Float, o: FloatArray) {
        doma(o, null)
        if (!hecho || abs(x[0] - o[0]) + abs(x[1] - o[1]) > 1.6f) coloca(o)
        if (dt < 1e-5f) return
        // (la postura puede cambiar de golpe; un brazo que pesa, no: la mano hace como mucho doce radios por segundo)
        for (i in 0..5) { val j = i * 3; val a = o[j] - o[0] - re[j]; val b = o[j + 1] - o[1] - re[j + 1]; val c = o[j + 2] - o[2] - re[j + 2]; val l = sqrt(a * a + b * b + c * c); val k = min(1f, (2.5f + 1.9f * i) * dt / max(l, 1e-5f))
            re[j] += a * k; re[j + 1] += b * k; re[j + 2] += c * k; for (q in 0..2) t[j + q] = o[q] + re[j + q] }
        val m = max(1, ceil(dt / .0075f).toInt()); val h = dt / m; val id = 1f / dt; val qa = 1f - exp(-dt / .020f)
        for (i in 1..5) { val j = i * 3; val vx = v[j]; val vy = v[j + 1]; val vz = v[j + 2]
            // (cuánto acelera a lo largo del brazo: hacia dónde empuja al agua de dentro)
            val k = if (i < 5) j + 3 else j; val a = j - 3; val lx = x[k] - x[a]; val ly = x[k + 1] - x[a + 1]; val lz = x[k + 2] - x[a + 2]; val l = 1f / max(sqrt(lx * lx + ly * ly + lz * lz), .02f); ax[i] = lx * l; ay[i] = ly * l; az[i] = lz * l; px[i] = vx; py[i] = vy; pz[i] = vz }
        for (u in 1..m) {
            val g = u / m.toFloat()
            for (c in 0..2) x[c] = ta[c] + (t[c] - ta[c]) * g
            for (i in 1..5) {
                val fa = FA[i]; val fr = FR[i]; val c = 2f * ZE[i] * sqrt(fa + fr)
                for (q in 0..2) { val j = i * 3 + q; val me = ta[j] + (t[j] - ta[j]) * g; val an = ta[j - 3] + (t[j - 3] - ta[j - 3]) * g; val vt = ((t[j] - ta[j]) * id).coerceIn(-9f, 9f)
                    v[j] += (fa * (me - x[j]) + fr * (x[j - 3] + (me - an) - x[j]) - c * (v[j] - vt * .55f) - (if (q == 1) PESO * i else 0f)) * h; x[j] += v[j] * h }
            }
        }
        // (el agua se estira, pero no es un hilo: a partir de un cuarto más de largo, cada trozo tira de vuelta)
        for (i in 1..5) { val j = i * 3; val a = j - 3; val lx = x[j] - x[a]; val ly = x[j + 1] - x[a + 1]; val lz = x[j + 2] - x[a + 2]; val l = sqrt(lx * lx + ly * ly + lz * lz); val qx = t[j] - t[a]; val qy = t[j + 1] - t[a + 1]; val qz = t[j + 2] - t[a + 2]; val m1 = 1.22f * sqrt(qx * qx + qy * qy + qz * qz)
            if (l > m1 && l > .02f) { val q = (l - m1) * .7f / l; x[j] -= lx * q; x[j + 1] -= ly * q; x[j + 2] -= lz * q; val e = (v[j] * lx + v[j + 1] * ly + v[j + 2] * lz) / (l * l); if (e > 0f) { v[j] -= lx * e * .5f; v[j + 1] -= ly * e * .5f; v[j + 2] -= lz * e * .5f } } }
        doma(x, t)
        for (i in 0 until 18) ta[i] = t[i]
        // el agua de dentro: corre a lo largo del brazo y se junta donde la empujan
        for (i in 1..5) { val j = i * 3; val a = -((v[j] - px[i]) * ax[i] + (v[j + 1] - py[i] + CAE * dt) * ay[i] + (v[j + 2] - pz[i]) * az[i]) * id; val b = a.coerceIn(-70f, 70f); an[i] += (b - an[i]) * qa }
        an[0] = an[1] * .4f
        for (u in 1..m) {
            for (i in 1 until L) { val s = i * 5f / L; val k = min(s.toInt(), 4); val a = an[k] + (an[k + 1] - an[k]) * (s - k); corre[i] += (a * EMPUJE - CB * (lleno[i] - lleno[i - 1]) * L - 5.5f * corre[i]) * h }
            corre[0] += (-CB * lleno[0] * L - 9f * corre[0]) * h; corre[L] = 0f
            for (i in 0 until L) lleno[i] = (lleno[i] - (corre[i + 1] - corre[i]) * L * h).coerceIn(-.45f, 1.1f)
        }
        var mal = false
        for (i in 0..5) {
            val a = max(i - 1, 0) * 3; val b = min(i + 1, 5) * 3; val rx = x[b] - x[a]; val ry = x[b + 1] - x[a + 1]; val rz = x[b + 2] - x[a + 2]; val qx = t[b] - t[a]; val qy = t[b + 1] - t[a + 1]; val qz = t[b + 2] - t[a + 2]
            val est = sqrt((rx * rx + ry * ry + rz * rz) / max(qx * qx + qy * qy + qz * qz, .002f)).coerceIn(.55f, 2.2f); val s = (i * L / 5f - .5f).coerceIn(0f, L - 1f); val k = min(s.toInt(), L - 2); val ll = lleno[k] + (lleno[k + 1] - lleno[k]) * (s - k)
            grueso[i] = (sqrt((1f + ll) / est)).coerceIn(.70f, 1.42f); if (x[i * 3].isNaN() || grueso[i].isNaN()) mal = true
        }
        if (mal) coloca(o)
    }
    /** Lo que no puede atravesar: lo saca y le quita la velocidad de entrar. */
    fun saca(i: Int, dx: Float, dy: Float, dz: Float, d: Float) { val j = i * 3; x[j] += dx * d; x[j + 1] += dy * d; x[j + 2] += dz * d; val e = v[j] * dx + v[j + 1] * dy + v[j + 2] * dz; if (e < 0f) { v[j] -= dx * e; v[j + 1] -= dy * e; v[j + 2] -= dz * e } }
    /** Le da un empujón en la mano. */
    fun empuja(vx: Float, vy: Float, vz: Float) { for (i in 1..5) { val k = i / 5f; v[i * 3] += vx * k; v[i * 3 + 1] += vy * k; v[i * 3 + 2] += vz * k } }

    private val ax = FloatArray(6); private val ay = FloatArray(6); private val az = FloatArray(6); private val px = FloatArray(6); private val py = FloatArray(6); private val pz = FloatArray(6); private val an = FloatArray(6)
    companion object {
        /** Lo que mide, como poco, cada trozo del brazo; y lo cerrada que puede ser su curva (su radio, algo más que lo gordo que es). */
        private const val TROZO = .108f; private const val DOBLA = .23f; private const val L = 8
        private fun w2(f: Float): Float { val w = 2f * PI.toFloat() * f; return w * w }
        /** Con qué fuerza va cada punto a su sitio, con cuál tira de él el de antes, y su freno: firme en el hombro, suelto en la mano. */
        private val FA = floatArrayOf(0f, w2(6.6f), w2(4.6f), w2(3.6f), w2(2.9f), w2(2.5f)); private val FR = floatArrayOf(0f, w2(5f), w2(5f), w2(4.6f), w2(4.1f), w2(3.6f)); private val ZE = floatArrayOf(0f, .62f, .48f, .40f, .35f, .32f)
        private const val PESO = 1.1f; private const val CAE = 16f; private const val CB = 46f; private const val EMPUJE = .62f
    }
}
