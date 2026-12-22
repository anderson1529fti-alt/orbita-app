package __PACKAGE__

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 · La letra gigante del karaoke, en la pared del escenario: el verso de ahora se llena de color palabra a palabra (cada
 * una da un saltito al empezar y suelta unas chispas al acabar), una bola bota de una a otra y el verso que viene espera
 * debajo. Al cambiar de verso, el cantado sube y se va y el nuevo crece hasta su sitio. También la cuenta 3-2-1, los puntos de
 * un rato sin voz y lo que se dice al acabar un verso.
 *
 * Se dibuja en el lienzo del escenario ([Escena]), en dp. Todo sale de la hora de la canción: da igual ir adelante o atrás.
 */
internal class Muro(tf: Typeface?) {
    /** Las palabras de un verso y cuándo empieza cada una y cuándo acaba el verso. */
    class Tiempos(val ini: DoubleArray, val fin: Double)

    private class Verso(val w: Array<String>) {
        val x = FloatArray(w.size); val y = FloatArray(w.size); val an = FloatArray(w.size); val sil = IntArray(w.size) { try { NovaLetra.silabas(w[it]) } catch (t: Throwable) { max(1, w[it].length / 3) } }
        val sx = FloatArray(w.size); val sy = FloatArray(w.size)
        var t = 0f; var alto = 0f; var medida = -1; var ancho = 0f
        // dónde está y hacia dónde va (alto, escala y cuánto se ve)
        var cl = LEJOS; var edad = 9f; var y0 = 46f; var s0 = .8f; var a0 = 0f; var y1 = 46f; var s1 = .8f; var a1 = 0f; var yy = 46f; var ss = .8f; var aa = 0f; var tapa = 0f
        val gr = arrayOfNulls<LinearGradient>(w.size); var grDe = -1; var de: Tiempos? = null; var fines = DoubleArray(0)
    }
    private var versos: Array<Verso> = emptyArray(); private var textos: List<String> = emptyList()
    private val vivos = ArrayList<Int>()
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = tf; letterSpacing = -.05f; strokeJoin = Paint.Join.ROUND }
    private val pf = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Lo ancho que puede ser y lo alto; la letra más grande y la más pequeña. */
    private var ancho = 0f; private var alto = 0f; private var tope = 40f; private var minimo = 18f; private var medida = 0
    /** Cantando (el verso que viene se ve debajo) o eligiendo canción. */
    var canta = false
    var viv = -1; private set
    private var luego = -1; private var hueco = 0f
    /** Lo que mide el verso de ahora. */
    val altoVivo: Float get() = versos.getOrNull(viv)?.alto ?: 0f
    val hay: Boolean get() = versos.isNotEmpty()

    fun cabe(an: Float, al: Float, tope: Float, minimo: Float) { if (an == ancho && al == alto && tope == this.tope && minimo == this.minimo) return; ancho = an; alto = al; this.tope = tope; this.minimo = minimo; medida++ }
    /** La letra, verso a verso (los vacíos no se ven). Si es la misma, sigue donde estaba. */
    fun pon(l: List<String>) { if (l == textos) return; textos = l; versos = Array(l.size) { i -> Verso(l[i].split(' ', '\t').filter { it.isNotEmpty() }.toTypedArray()) }; vivos.clear(); viv = -1; luego = -1; pal = -1; for (j in chT.indices) chT[j] = 9f }

    private fun mide(v: Verso) {
        if (v.medida == medida) return; v.medida = medida; v.grDe = -1; val n = v.w.size; if (n == 0) return
        pt.textSize = 100f; val h = pt.measureText(" ") / 100f; for (i in 0 until n) v.an[i] = pt.measureText(v.w[i]) / 100f
        v.t = Renglones.mejor(v.an, h, ancho, tope, alto, minimo); val r = Renglones.reparte(v.an, h, ancho / v.t); val m = pt.fontMetrics; val as1 = m.ascent / 100f; val de1 = m.descent / 100f; val lh = Renglones.LH
        for (i in 0 until n) v.an[i] *= v.t
        var i = 0; v.ancho = 0f
        while (i < n) { var j = i; var w = 0f; while (j < n && r[j] == r[i]) { w += v.an[j] + (if (j > i) h * v.t else 0f); j++ }; v.ancho = max(v.ancho, w); var x = -w / 2; for (k in i until j) { v.x[k] = x; v.y[k] = (r[k] * lh + (lh - (de1 - as1)) / 2 - as1) * v.t; v.sx[k] = x + v.an[k] / 2; v.sy[k] = (r[k] * lh + lh * .15f) * v.t; x += v.an[k] + h * v.t }; i = j }
        v.alto = (r[n - 1] + 1) * lh * v.t
    }

    /** Un fotograma: el verso que toca ([va], -1 si ninguno), el que espera debajo ([des], -1 si ninguno) y, sin verso, a qué altura espera ([libre]). */
    fun avanza(dt: Float, va: Int, des: Int, libre: Float) {
        val lv = Mov.nivel()
        if (va != viv || des != luego || (va < 0 && abs(libre - hueco) > .5f)) {
            for (i in vivos) if (i != va && i != des) pasa(versos[i], if (versos[i].cl == VA) ANTES else if (versos[i].cl == ANTES) ANTES else LEJOS, 0f)
            viv = if (va in versos.indices) va else -1; luego = if (des in versos.indices && des != viv) des else -1; hueco = libre; pal = -1
            versos.getOrNull(viv)?.let { mide(it) }; val h = if (viv >= 0) versos[viv].alto else libre
            if (viv >= 0) { val v = versos[viv]; if (viv !in vivos) { vivos.add(viv); sitio(v, LEJOS, h); v.yy = v.y1; v.ss = v.s1; v.aa = 0f }; pasa(v, VA, h) }
            if (luego >= 0) { val v = versos[luego]; mide(v); if (luego !in vivos) { vivos.add(luego); sitio(v, LEJOS, h); v.yy = v.y1; v.ss = v.s1; v.aa = 0f }; pasa(v, LUEGO, h) }
        }
        var k = 0
        while (k < vivos.size) {
            val v = versos[vivos[k]]; v.edad += dt; val u = if (lv == 0) 1f else CURVA.transform((v.edad / .55f).coerceIn(0f, 1f)); val q = if (lv == 0) 1f else FastOutSlowInEasing.transform((v.edad / .4f).coerceIn(0f, 1f))
            v.yy = v.y0 + (v.y1 - v.y0) * u; v.ss = v.s0 + (v.s1 - v.s0) * u; v.aa = v.a0 + (v.a1 - v.a0) * q; v.tapa += ((if (v.cl == LUEGO) min(1f, bravoA * 2) else 0f) - v.tapa) * min(1f, dt * 14)
            if (v.cl != VA && v.cl != LUEGO && v.edad > .55f) { v.cl = LEJOS; vivos.removeAt(k) } else k++
        }
        for (j in chT.indices) if (chT[j] < .8f) chT[j] += dt
        if (bravoT < BRAVO) { bravoT += dt; bravoU = CURVA.transform(min(1f, bravoT / BRAVO)); bravoA = if (bravoT >= BRAVO) 0f else if (bravoU < .3f) bravoU / .3f else if (bravoU < .75f) 1f else 1 - (bravoU - .75f) / .25f }; cuentaT += dt
    }
    private fun sitio(v: Verso, cl: Int, h: Float) {
        when (cl) {
            VA -> { v.y1 = 0f; v.s1 = 1f; v.a1 = 1f }
            ANTES -> { v.y1 = if (canta) -46f else -34f; v.s1 = if (canta) .86f else .8f; v.a1 = 0f }
            LUEGO -> { v.y1 = h + 14; v.s1 = .6f; v.a1 = if (canta) .8f else 0f }
            else -> { v.y1 = if (canta) h + 40 else 46f; v.s1 = if (canta) .5f else .8f; v.a1 = 0f }
        }
    }
    private fun pasa(v: Verso, cl: Int, h: Float) { val iy = v.y1; val c = v.cl; v.cl = cl; sitio(v, cl, h); if (c == cl && v.y1 == iy) return; v.y0 = v.yy; v.s0 = v.ss; v.a0 = v.aa; v.edad = 0f }

    // ---------------------------------------------------------------- los colores
    private var tDe = -1; private var tA = 0; private var tB = 0; private var apagada = 0; private var borde = 0
    fun tinta(a: Color, b: Color) {
        val x = a.toArgb(); val y = b.toArgb(); if (tDe >= 0 && casi(x, tA) && casi(y, tB)) return
        tA = x; tB = y; tDe++
        apagada = mz(CLARO, mz(x, 0xFF171022.toInt(), .2f), .21f); borde = mz(CLARO, x, .84f); bola = null; numero = null
    }
    private fun mz(p: Int, q: Int, u: Float): Int { fun c(s: Int): Int { return (((p shr s) and 255) * u + ((q shr s) and 255) * (1 - u)).roundToInt() }; return (255 shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0) }
    private fun casi(p: Int, q: Int): Boolean = abs(((p shr 16) and 255) - ((q shr 16) and 255)) + abs(((p shr 8) and 255) - ((q shr 8) and 255)) + abs((p and 255) - (q and 255)) < 5
    private fun lleno(v: Verso, k: Int): LinearGradient {
        if (v.grDe != tDe) { v.grDe = tDe; v.gr.fill(null) }
        v.gr[k]?.let { return it }
        return inclinado(v.x[k], v.y[k] - .84f * v.t, v.an[k], v.t * 1.16f, 100f, floatArrayOf(0f, .48f, 1f)).also { v.gr[k] = it }
    }
    /** El degradado de la canción (claro, su color y el segundo) en un recuadro, con la inclinación de los de la app. */
    private fun inclinado(x: Float, y: Float, w: Float, h: Float, grados: Float, st: FloatArray): LinearGradient {
        val a = grados / 180 * PI.toFloat(); val dx = sin(a); val dy = -cos(a); val l = (abs(w * dx) + abs(h * dy)) / 2; val cx = x + w / 2; val cy = y + h / 2
        return LinearGradient(cx - dx * l, cy - dy * l, cx + dx * l, cy + dy * l, intArrayOf(CLARO, tA, tB), st, Shader.TileMode.CLAMP)
    }

    // ---------------------------------------------------------------- dibujar
    /** (la palabra que suena, para avisar una vez) */
    private var pal = -1
    /** Al empezar una palabra: cuántas letras tiene y lo que dura. */
    var alCantar: ((Int, Double) -> Unit)? = null
    private var bx = 0f; private var by = 0f; private val ob = FloatArray(5); private var bola: RadialGradient? = null; private var halo: RadialGradient? = null
    private var acabadas = 0

    /** La letra, con su borde de arriba en ([x], [y]) y centrada; [t]: la hora de la canción; [tiempos]: los de cada verso; [conBola]: si bota. */
    fun pinta(c: android.graphics.Canvas, x: Float, y: Float, t: Double, al: Float, conBola: Boolean, tiempos: (Int) -> Tiempos?) {
        if (al <= .004f) return
        c.save(); c.translate(x, y)
        for (i in vivos) if (i != viv) verso(c, versos[i], if (versos[i].cl == ANTES) 1e9 else -1e9, al, null)
        val v = versos.getOrNull(viv); val q = if (v != null) tiempos(viv) else null
        if (v != null) {
            if (q != null && q.ini.size == v.w.size) {
                if (v.de !== q) { v.de = q; v.fines = Renglones.fines(q.ini, v.sil, q.fin); acabadas = v.fines.count { t >= it } }
                verso(c, v, t, al, q)
                var w = -1; for (k in q.ini.indices) if (t >= q.ini[k]) w = k
                if (w != pal) { if (w > pal && w >= 0 && t < q.ini[w] + .25) alCantar?.invoke(v.w[w].length, (if (w + 1 < q.ini.size) min(q.ini[w + 1], v.fines[w]) else v.fines[w]) - q.ini[w]); pal = w }
                val ya = v.fines.count { t >= it }; if (ya > acabadas && Mov.nivel() > 0) for (k in acabadas until ya) chispa(v.x[k] + v.an[k], v.y[k] - v.t * .35f, 5, 90f, -1, 2.4f); acabadas = ya
                if (conBola) { Bola.en(t, v.sx, v.sy, q.ini, q.fin, ob); if (v.cl == VA && v.ss > .97f || ob[4] > 0f) bota(c, v, al) }
            } else verso(c, v, -1e9, al, null)
        }
        for (j in chT.indices) if (chT[j] < .8f) { val a = chT[j]; val u = 1 - a / .8f; val co = when (chC[j]) { 0 -> tA; 1 -> tB; 2 -> -1; else -> ORO }; pf.color = ((255 * u * al).roundToInt() shl 24) or (co and 0xFFFFFF); c.drawCircle(chX[j] + chU[j] * a, chY[j] + chV[j] * a + 130 * a * a, chR[j] * (.5f + .5f * u), pf) }
        c.restore()
    }
    private fun verso(c: android.graphics.Canvas, v: Verso, t: Double, al: Float, q: Tiempos?) {
        val a = v.aa * al * (1 - v.tapa); if (a <= .004f || v.w.isEmpty()) return
        val capa = a < .995f; c.save(); c.translate(0f, v.yy); c.scale(v.ss, v.ss); pt.textSize = v.t
        if (capa) c.saveLayerAlpha(-v.ancho / 2 - 8, -10f, v.ancho / 2 + 8, v.alto + 10, (a * 255).roundToInt())
        for (k in v.w.indices) {
            val w = v.w[k]; val x = v.x[k]; val y = v.y[k]; val i = q?.ini?.getOrNull(k) ?: 0.0; val f = v.fines.getOrNull(k) ?: 0.0
            val u = if (q == null) (if (t > 0) 1f else 0f) else ((t - i) / (f - i)).toFloat().coerceIn(0f, 1f)
            // (al empezar a cantarse, la palabra se aplasta y salta)
            val h = if (q == null || Mov.nivel() == 0) 1f else ((t - i) / .3).toFloat(); val salta = h >= 0f && h < 1f
            if (salta) {
                val e = 1 - (1 - h) * (1 - h); val s = if (e < .45f) e / .45f else 1 - (e - .45f) / .55f; val primera = e < .45f; c.save()
                val ty = if (primera) 5 - 8 * s else -3 * s; val kx = if (primera) 1.07f - .09f * s else 1 - .02f * s; val ky = if (primera) .93f + .11f * s else 1 + .04f * s
                c.translate(0f, ty); c.scale(kx, ky, x + v.an[k] / 2, y - v.t * .35f)
            }
            val ya = if (q == null) (if (u >= 1f) 1f else 0f) else ((t - f) / .3).toFloat().coerceIn(0f, 1f)
            if (ya < 1f) { pt.style = Paint.Style.STROKE; pt.strokeWidth = 2.2f; pt.color = borde; if (ya > 0f) pt.alpha = ((1 - ya) * 255).roundToInt(); c.drawText(w, x, y, pt); pt.style = Paint.Style.FILL; if (u < 1f) { pt.color = apagada; c.drawText(w, x, y, pt) } }
            if (u > 0f) {
                pt.color = -1; pt.shader = lleno(v, k)
                if (u < 1f) { val m = .06f * v.t; c.save(); c.clipRect(x - m, y - v.t * 1.3f, x - m + (v.an[k] + 2 * m) * u, y + v.t * .5f); c.drawText(w, x, y, pt); c.restore() } else c.drawText(w, x, y, pt)
                pt.shader = null
            }
            if (salta) c.restore()
        }
        if (capa) c.restore(); c.restore()
    }
    private fun bota(c: android.graphics.Canvas, v: Verso, al: Float) {
        val a = ob[4] * al * v.aa; bx = ob[0]; by = ob[1] - 5; if (a <= .01f) return
        val b = bola ?: RadialGradient(-2f, -2.6f, 9.4f, intArrayOf(-1, -1, tA), floatArrayOf(0f, .34f, 1f), Shader.TileMode.CLAMP).also { bola = it; halo = RadialGradient(0f, 0f, 24f, intArrayOf((178 shl 24) or (tA and 0xFFFFFF), (120 shl 24) or (tA and 0xFFFFFF), tA and 0xFFFFFF), floatArrayOf(.2f, .42f, 1f), Shader.TileMode.CLAMP) }
        c.save(); c.translate(bx, by); c.scale(ob[2], ob[3]); pf.color = -1; pf.alpha = (a * 255).roundToInt(); pf.shader = halo; c.drawCircle(0f, 0f, 24f, pf); pf.shader = b; c.drawCircle(0f, 0f, 6.5f, pf); pf.shader = null; pf.alpha = 255; c.restore()
    }

    // las chispas: unas pocas al acabar cada palabra; con un «¡Perfecto!», un estallido dorado
    private val chX = FloatArray(56); private val chY = FloatArray(56); private val chU = FloatArray(56); private val chV = FloatArray(56); private val chR = FloatArray(56); private val chT = FloatArray(56) { 9f }; private val chC = IntArray(56); private var chN = 0
    private fun chispa(x: Float, y: Float, n: Int, f: Float, color: Int, r: Float) {
        repeat(n) { val j = chN; chN = (chN + 1) % chX.size; val g = Math.random() * 2 * PI; val v = f * (.45f + .55f * Math.random().toFloat()); chX[j] = x; chY[j] = y; chU[j] = (cos(g) * v).toFloat(); chV[j] = (sin(g) * v).toFloat() - f * .35f; chT[j] = 0f; chC[j] = if (color >= 0) color else (Math.random() * 3).toInt(); chR[j] = r * (.6f + .4f * Math.random().toFloat()) }
    }
    fun estalla() { if (viv >= 0 && Mov.nivel() > 0) chispa(bx, by, 16, 160f, 3, 3.2f) }

    // ---------------------------------------------------------------- la cuenta, los puntos y lo que se dice
    private var cuenta = 0; private var cuentaT = 9f; private var numero: LinearGradient? = null; private var numeroT = 0f
    /** El 3, el 2 y el 1 antes de entrar (0: nada). */
    fun cuenta(n: Int) { if (n != cuenta) { cuenta = n; cuentaT = 0f } }
    private var bravo = ""; private var bravoT = 9f; private var bravoU = 1f; private var bravoA = 0f
    /** Lo que se dice al acabar un verso, con nota: sale un momento donde espera el siguiente. */
    fun di(x: String) { bravo = x; bravoT = 0f }

    fun pintaCuenta(c: android.graphics.Canvas, x: Float, y: Float, tam: Float, al: Float) {
        if (cuenta !in 1..3 || cuentaT > .76f || al <= 0f) return; val u = cuentaT / .76f; val s: Float; val a: Float
        if (Mov.nivel() == 0) { s = 1f; a = 1f } else if (u < .28f) { val q = CURVA.transform(u / .28f); s = 1.9f - .9f * q; a = q } else if (u < .7f) { val q = 1 - (1 - (u - .28f) / .42f).let { it * it }; s = 1 - .04f * q; a = 1f } else { val q = (u - .7f) / .3f; s = .96f - .36f * q; a = 1 - q }
        val n = "$cuenta"; pt.textSize = tam; val w = pt.measureText(n); val m = pt.fontMetrics; val b = tam / 2 - (m.ascent + m.descent) / 2
        if (numero == null || numeroT != tam) { numeroT = tam; numero = inclinado(-tam * .4f, 0f, tam * .8f, tam, 160f, floatArrayOf(.2f, .6f, 1f)) }
        c.save(); c.translate(x, y); c.scale(s, s, 0f, tam / 2); pt.color = -1; pt.alpha = (a * al * 255).roundToInt(); pt.shader = numero; c.drawText(n, -w / 2, b, pt); pt.shader = null; pt.alpha = 255; c.restore()
    }
    /** Un rato sin voz: tres puntos que se llenan con lo que falta ([u], de 0 a 1) y laten con el golpe. */
    fun pintaEspera(c: android.graphics.Canvas, x: Float, y: Float, u: Float, golpe: Float, al: Float) {
        if (al <= .01f) return
        for (i in 0 until 3) {
            val q = (u * 3 - i).coerceIn(0f, 1f); val cx = x + (i - 1) * 34; val r = 7.5f + (if (q > 0f && q < 1f) 2.2f * golpe else 0f); pf.shader = null; pf.color = ((60 * al).roundToInt() shl 24) or (CLARO and 0xFFFFFF); c.drawCircle(cx, y, r, pf)
            if (q > 0f) { val co = if (i == 0) CLARO else if (i == 1) tA else tB; pf.color = ((60 * al * q).roundToInt() shl 24) or (co and 0xFFFFFF); c.drawCircle(cx, y, r * (1 + .9f * q), pf); pf.color = ((255 * al).roundToInt() shl 24) or (co and 0xFFFFFF); c.drawCircle(cx, y, r * q, pf) }
        }
    }
    fun pintaBravo(c: android.graphics.Canvas, x: Float, y: Float, al: Float) {
        val a = bravoA; val u = bravoU; if (a <= 0f || bravo.isEmpty() || al <= 0f) return; val ty: Float; val s: Float; val g: Float
        if (u < .3f) { val q = u / .3f; ty = 16 * (1 - q); s = .6f + .46f * q; g = -5 + 2 * q } else if (u < .75f) { val q = (u - .3f) / .45f; ty = -3 * q; s = 1.06f - .06f * q; g = -3f } else { val q = (u - .75f) / .25f; ty = -3 - 19 * q; s = 1 - .05f * q; g = -3f }
        pt.textSize = 27f; val w = pt.measureText(bravo); c.save(); c.translate(x, y + 16 + ty); c.rotate(g); c.scale(s, s); pt.color = ORO; pt.alpha = (a * al * 255).roundToInt(); pt.setShadowLayer(9f, 0f, 2f, (((150 * a * al).roundToInt()) shl 24)); c.drawText(bravo, -w / 2, 10f, pt); pt.clearShadowLayer(); pt.alpha = 255; c.restore()
    }

    private companion object { const val LEJOS = 0; const val LUEGO = 1; const val VA = 2; const val ANTES = 3; const val BRAVO = 1.25f; const val CLARO = 0xFFF7F2FF.toInt(); const val ORO = 0xFFFFE08A.toInt() }
}
