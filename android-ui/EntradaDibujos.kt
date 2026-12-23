package __PACKAGE__

import __PACKAGE__.Compas.VUELTA
import __PACKAGE__.Compas.azar
import __PACKAGE__.Compas.cl
import __PACKAGE__.Compas.mez
import __PACKAGE__.Compas.sale
import __PACKAGE__.Compas.sua
import __PACKAGE__.Compas.tr
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 9.0 · Lo que se dibuja en las ocho animaciones al abrir Órbita: la gota, los ojos, la funda, las letras, el planeta, la onda,
 * las barras y el sol. Dónde va cada cosa lo dice su [Obertura] (EntradaCuentas.kt); aquí solo se pinta, en dp desde la esquina de
 * arriba de la pantalla, en tres láminas: detrás del plato, encima del plato (y detrás de Nova) y por delante de todo.
 *
 * Las mismas láminas las pinta el hilo de la entrada mientras Órbita se prepara (con el procesador, y solo lo que se mueve) y
 * después la gráfica, encima de tu Inicio: por eso no se nota el cambio.
 */
private const val CO = .390731f
private const val SE = .920505f
private const val PI1 = 3.1415927f

/** El color [c], con la fuerza [al] (de 0 a 1). */
private fun con(c: Int, al: Float): Int = (c and 0xFFFFFF) or ((cl(al) * 255f + .5f).toInt() shl 24)
private fun entre(a: Int, b: Int, u: Float): Int {
    val k = cl(u); fun f(s: Int): Int { val x = a ushr s and 255; val y = b ushr s and 255; return (x + (y - x) * k + .5f).toInt() shl s }
    return f(24) or f(16) or f(8) or f(0)
}
private fun tinta(h: Float, s: Float, l: Float): Int = hsl(h, s, l).toArgb()

/** Con qué colores: los dos del momento, el de las letras, el tono del primero, lo que va de uno a otro y si es de noche. */
internal class Pintura(val a: Int, val b: Int, val fg: Int, val h: Float, val dh: Float, val luna: Boolean) {
    fun texto(): String = "$a $b $fg $h $dh"
    fun hacia(o: Pintura, u: Float): Pintura = if (u >= 1f || igual(o)) o else Pintura(entre(a, o.a, u), entre(b, o.b, u), entre(fg, o.fg, u), mez(h, o.h, u), mez(dh, o.dh, u), o.luna)
    fun igual(o: Pintura): Boolean = a == o.a && b == o.b && fg == o.fg && h == o.h && dh == o.dh && luna == o.luna
    companion object {
        fun de(p: Pal, luna: Boolean) = Pintura(p.accent.toArgb(), p.accent2.toArgb(), p.fg.toArgb(), p.h, p.d2, luna)
        fun lee(s: String, luna: Boolean): Pintura? { val l = s.split(' '); if (l.size != 5) return null; val h = l[3].toFloatOrNull() ?: return null; val dh = l[4].toFloatOrNull() ?: return null; if (!h.isFinite() || !dh.isFinite()) return null; return Pintura(l[0].toIntOrNull() ?: return null, l[1].toIntOrNull() ?: return null, l[2].toIntOrNull() ?: return null, h, dh, luna) }
    }
}

/** Un texto letra a letra: el contorno de cada una y dónde va (en tamaños de su letra). */
internal class Letrero(val texto: String, tf: Typeface?, ls: Float = -.045f) {
    val n = texto.length; val x = FloatArray(n); val ancho: Float
    /** Lo que baja su renglón de apoyo desde el centro del renglón. */
    val base: Float
    private val w = FloatArray(n); private val trazos: Array<Path>
    init {
        val pt = Paint(Paint.ANTI_ALIAS_FLAG); pt.typeface = tf; pt.textSize = T
        for (i in 0 until n) { x[i] = (if (i == 0) 0f else pt.measureText(texto, 0, i) / T) + i * ls; w[i] = pt.measureText(texto, i, i + 1) / T + ls }
        ancho = if (n == 0) 0f else x[n - 1] + w[n - 1]; base = -(pt.ascent() + pt.descent()) / 2 / T
        trazos = Array(n) { i -> Path().also { pt.getTextPath(texto, i, i + 1, x[i] * T, 0f, it) } }
    }
    fun centro(i: Int): Float = x[i] + w[i] / 2
    /** La letra [i], con su centro en ([px], [py]) y [f] de tamaño. Su color, el de [pt] (si es un degradado, el de [colores]). */
    fun pinta(c: Canvas, i: Int, px: Float, py: Float, f: Float, sx: Float, sy: Float, giro: Float, pt: Paint) {
        c.save(); c.translate(px, py); if (giro != 0f) c.rotate(giro); c.scale(f * sx / T, f * sy / T); c.translate(-centro(i) * T, base * T); c.drawPath(trazos[i], pt); c.restore()
    }
    /** El degradado del día (100 grados, del color de las letras a los dos del momento) a todo lo ancho del texto. */
    fun colores(fg: Int, a: Int, b: Int): Shader {
        val g = 100f / 57.29578f; val dx = sin(g); val dy = -cos(g); val an = ancho * T; val al = .98f * T; val l = (abs(an * dx) + abs(al * dy)) / 2; val cy = -base * T
        return LinearGradient(an / 2 - dx * l, cy - dy * l, an / 2 + dx * l, cy + dy * l, intArrayOf(fg, a, b), floatArrayOf(.06f, .52f, 1f), Shader.TileMode.CLAMP)
    }
    companion object { private const val T = 200f }
}

// ================================================================ los pinceles
/** Lo que usan todas (cada hilo, los suyos). [d]: los píxeles de cada dp. */
internal class Pinceles(val d: Float) {
    var g: Croquis = Croquis.de(393f, 851f, 40f, false)
    var col = Pintura(0xFFFF9A3D.toInt(), 0xFFFF4D8D.toInt(), 0xFFF7F2FF.toInt(), 24f, -45f, false)
    /** Lo redondas que son las fundas, y si Nova es la mascota. */
    var esquina = 5f; var conNova = true
    val lleno = Paint(Paint.ANTI_ALIAS_FLAG); val raya = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val luz = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); private val foto = Paint(Paint.FILTER_BITMAP_FLAG)
    val traza = Path(); val borde = Path(); val mt = Matrix(); val rf = RectF()

    // ---- los azules de Nova (los de su cuerpo), por lo claros que son
    private val azules = IntArray(101)
    fun az(l: Int): Int { if (azules[l] == 0) azules[l] = tinta(214f, 1f, l / 100f); return azules[l] }

    // ---- el suelo del plato: tumbado 67 grados, con su misma perspectiva
    var px = 0f; private set
    var py = 0f; private set
    var pw = 1f; private set
    fun punto(a: Float, r: Float, z: Float = 0f) { val q = sin(a) * r; val y = q * CO - z * SE; val k = min(1000f, q * SE + z * CO); pw = 1100f / (1100f - k); px = g.cx + cos(a) * r * pw; py = g.cy + y * pw }

    // ---- la luz
    private val focos = HashMap<Int, RadialGradient>()
    private fun foco(rgb: Int): RadialGradient = focos[rgb] ?: RadialGradient(0f, 0f, 1f, intArrayOf(0xFF000000.toInt() or rgb, (92 shl 24) or rgb, rgb), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP).also { if (focos.size > 12) focos.clear(); focos[rgb] = it }
    /** Una luz suave de radio [r]. */
    fun brillo(c: Canvas, x: Float, y: Float, r: Float, col: Int, al: Float, achata: Float = 1f) {
        if (al <= .004f || r <= .5f) return
        luz.shader = foco(col and 0xFFFFFF); luz.alpha = (255 * cl(al) + .5f).toInt(); c.save(); c.translate(x, y); c.scale(r, r * achata); c.drawRect(-1f, -1f, 1f, 1f, luz); c.restore()
    }
    /** Una luz grande que no cambia de tamaño ([c] nulo: solo la deja hecha). */
    fun brilloFijo(c: Canvas?, x: Float, y: Float, r: Float, col: Int, al: Float, achata: Float = 1f) {
        val luz = { k: Canvas, f: Float -> brillo(k, 0f, 0f, r, col, f, achata) }; val de = "$r $col $achata"
        if (c == null) guarda(de, x, y, r, r * achata, luz) else estampa(c, de, x, y, r, r * achata, al, 1f, luz)
    }

    // ---- lo que le cuesta al procesador (la gráfica, esto lo hace sin enterarse)
    /** Un dibujo ya hecho, y lo que se le corrió (menos de un píxel) para que caiga justo donde va. */
    class Estampa(val b: Bitmap, val x: Float, val y: Float)
    private val estampas = HashMap<String, Estampa?>()
    /**
     * Un [dibujo] que no cambia (con su centro en el (0, 0); le llega cuánto se ve), en ([x], [y]) y de [k] de tamaño. El procesador lo
     * hace una vez en una imagen, de [ax] × [ay] dp a cada lado del centro, y luego la pone en píxeles enteros: diez veces menos trabajo
     * que volver a calcular sus degradados. (La primera vez no la guarda: si lo que se pide cambia a cada paso, no vale la pena.)
     */
    fun estampa(c: Canvas, de: String, x: Float, y: Float, ax: Float, ay: Float, ve: Float, k: Float = 1f, dibujo: (Canvas, Float) -> Unit) {
        if (ve <= .004f || k <= 0f) return
        if (c.isHardwareAccelerated || !estampas.containsKey(de)) {
            if (!c.isHardwareAccelerated) { if (estampas.size > 8) estampas.clear(); estampas[de] = null }
            c.save(); c.translate(x, y); if (k != 1f) c.scale(k, k); dibujo(c, ve); c.restore(); return
        }
        val e = estampas[de] ?: guarda(de, x, y, ax, ay, dibujo)
        foto.alpha = (255 * cl(ve) + .5f).toInt(); c.save()
        if (abs(k - 1f) < .002f) { c.translate((x * d - e.x).roundToInt() / d, (y * d - e.y).roundToInt() / d); c.scale(1 / d, 1 / d) } else { c.translate(x, y); c.scale(k / d, k / d); c.translate(-e.x, -e.y) }
        c.drawBitmap(e.b, 0f, 0f, foto); c.restore()
    }
    /** Hace ya la imagen de una [estampa] (y así no la hace a mitad de la animación). */
    fun guarda(de: String, x: Float, y: Float, ax: Float, ay: Float, dibujo: (Canvas, Float) -> Unit): Estampa {
        val b = Bitmap.createBitmap(ceil(2 * ax * d).toInt() + 2, ceil(2 * ay * d).toInt() + 2, Bitmap.Config.ARGB_8888); val px = x * d - b.width / 2; val py = y * d - b.height / 2
        val e = Estampa(b, b.width / 2 + px - floor(px), b.height / 2 + py - floor(py)); val q = Canvas(b); q.translate(e.x, e.y); q.scale(d, d); dibujo(q, 1f); estampas[de] = e; return e
    }
    private val ida = FloatArray(9); private val vuelta = FloatArray(9); private val afin = FloatArray(9); private val mt2 = Matrix(); private val ex = FloatArray(4); private val ey = FloatArray(4)
    /**
     * Una imagen de [lado] × [lado] dp, con su centro en el (0, 0), vista con la perspectiva de [m]: a cuadros pequeños, cada uno como si no
     * tuviera perspectiva (ahí no se nota, y sin ella al procesador le cuesta mucho menos). La imagen lleva un borde
     * transparente: de él le salen suaves las orillas.
     */
    fun aCuadros(c: Canvas, b: Bitmap, m: Matrix, lado: Float, ve: Float) {
        if (ve <= .004f || !m.invert(mt2)) return
        m.getValues(ida); mt2.getValues(vuelta); val h = lado / 2; var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        for (i in 0..3) { val u = if (i % 2 == 0) -h else h; val v = if (i < 2) -h else h; val w = ida[6] * u + ida[7] * v + ida[8]; val x = (ida[0] * u + ida[1] * v + ida[2]) / w; val y = (ida[3] * u + ida[4] * v + ida[5]) / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        val t = CUADRO / d; foto.alpha = (255 * cl(ve) + .5f).toInt(); rf.set(-h, -h, h, h)
        for (j in floor(max(0f, y0) / t).toInt()..floor(min(g.H, y1) / t).toInt()) for (i in floor(max(0f, x0) / t).toInt()..floor(min(g.W, x1) / t).toInt()) {
            for (e in 0..3) { val x = (i + e % 2) * t; val y = (j + e / 2) * t; val w = vuelta[6] * x + vuelta[7] * y + vuelta[8]; ex[e] = (vuelta[0] * x + vuelta[1] * y + vuelta[2]) / w; ey[e] = (vuelta[3] * x + vuelta[4] * y + vuelta[5]) / w }
            if (fuera(ex, h) || fuera(ey, h)) continue
            // (cómo cambia la imagen justo en el centro del cuadro)
            val x = (i + .5f) * t; val y = (j + .5f) * t; val q = vuelta[6] * x + vuelta[7] * y + vuelta[8]; val u = (vuelta[0] * x + vuelta[1] * y + vuelta[2]) / q; val v = (vuelta[3] * x + vuelta[4] * y + vuelta[5]) / q; val w = ida[6] * u + ida[7] * v + ida[8]
            afin[0] = (ida[0] - ida[6] * x) / w; afin[1] = (ida[1] - ida[7] * x) / w; afin[3] = (ida[3] - ida[6] * y) / w; afin[4] = (ida[4] - ida[7] * y) / w
            afin[2] = x - afin[0] * u - afin[1] * v; afin[5] = y - afin[3] * u - afin[4] * v; afin[6] = 0f; afin[7] = 0f; afin[8] = 1f; mt2.setValues(afin)
            c.save(); c.clipRect(i * t, j * t, (i + 1) * t, (j + 1) * t); c.concat(mt2); c.drawBitmap(b, null, rf, foto); c.restore()
        }
    }
    private fun fuera(e: FloatArray, h: Float): Boolean = (e[0] < -h && e[1] < -h && e[2] < -h && e[3] < -h) || (e[0] > h && e[1] > h && e[2] > h && e[3] > h)
    fun bola(c: Canvas, x: Float, y: Float, r: Float, col: Int) { if (r <= 0f || (col ushr 24) == 0) return; lleno.shader = null; lleno.color = col; c.drawCircle(x, y, r, lleno) }
    /** Una raya que sale de un punto hacia el ángulo [a], de [r0] a [r1]. */
    fun rayo(c: Canvas, x: Float, y: Float, a: Float, r0: Float, r1: Float, col: Int, achata: Float = 1f) { raya.shader = null; raya.color = col; raya.strokeWidth = 2.6f; val ca = cos(a); val sa = sin(a) * achata; c.drawLine(x + ca * r0, y + sa * r0, x + ca * r1, y + sa * r1, raya) }

    // ---- el agua
    /** La onda pequeña que deja una gota en el suelo. */
    fun charco(c: Canvas, x: Float, y: Float, r: Float, an: Float, col: Int) { if ((col ushr 24) == 0) return; raya.shader = null; raya.color = col; raya.strokeWidth = an; c.drawOval(x - r, y - r * CO, x + r, y + r * CO, raya) }
    fun gotita(c: Canvas, x: Float, y: Float, r: Float, col: Int) { bola(c, x, y, r, col or 0xFF000000.toInt()); bola(c, x - r * .3f, y - r * .35f, r * .32f, 0xBFFFFFFF.toInt()) }
    /** Una gota que cae, con su cola. */
    fun gotaza(c: Canvas, x: Float, y: Float, r: Float, cola: Float, al: Float = 1f) {
        brillo(c, x, y, r * 5, az(62), .5f * al); val t = traza; t.rewind(); t.moveTo(x, y - cola); t.cubicTo(x + r * .16f, y - cola * .55f, x + r, y - r * .95f, x + r, y); rf.set(x - r, y - r, x + r, y + r); t.arcTo(rf, 0f, 180f); t.cubicTo(x - r, y - r * .95f, x - r * .16f, y - cola * .55f, x, y - cola); t.close()
        lleno.shader = LinearGradient(x - r, y - cola, x + r, y + r, intArrayOf(con(az(80), 0f), con(az(66), .9f), az(46)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); lleno.color = -1; lleno.alpha = (255 * cl(al)).toInt(); c.drawPath(t, lleno); lleno.shader = null
        c.save(); c.translate(x - r * .36f, y - r * .2f); c.rotate(20f); lleno.color = con(-1, .9f * al); c.drawOval(-r * .17f, -r * .34f, r * .17f, r * .34f, lleno); c.restore()
        if (r > 6f) { val q = r - 1.6f; rf.set(x - q, y - q, x + q, y + q); raya.shader = null; raya.color = con(az(84), .9f * al); raya.strokeWidth = 1.4f; c.drawArc(rf, 28.6f, 80.2f, false, raya) }
    }
    /** Lo que salpica algo al caer en el centro del plato, a los [s] segundos. */
    fun salpica(c: Canvas, s: Float, n: Int, semilla: Int, vz: Float, col: Int) {
        if (s < 0f || s > 1f) return
        for (i in 0 until n) {
            val k = semilla + i; val a = (i + azar(k) * .7f) / n * VUELTA; val v = vz * (.65f + .6f * azar(k + 9)); val z = v * s - 980f * s * s; val vr = 70f + 120f * azar(k + 5)
            if (z > 0f) { punto(a, 12f + vr * s, z); gotita(c, px, py, (1.4f + 2.8f * azar(k + 3)) * pw, col) }
            else if (i % 2 == 1) { val tf = v / 980f; val u = s - tf; if (u < .3f) { punto(a, 12f + vr * tf); charco(c, px, py, 3f + 52f * u, 1.2f, con(col, .34f * (1f - u / .3f))) } }
        }
    }

    // ---- una línea que brilla: una malla de tiras con los bordes suaves (para la gráfica es mucho menos que un trazo, y el brillo sale gratis)
    val xs = FloatArray(MAX + 1); val ys = FloatArray(MAX + 1); val cs = IntArray(MAX + 1)
    private val vt = FloatArray((MAX + 1) * 12); private val vc = IntArray((MAX + 1) * 12); private val of = FloatArray(6); private val mal = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ix = ShortArray(MAX * 30).also { q -> var j = 0; for (i in 0 until MAX) for (k in 0 until 5) { val a = i * 6 + k; q[j++] = a.toShort(); q[j++] = (a + 1).toShort(); q[j++] = (a + 6).toShort(); q[j++] = (a + 1).toShort(); q[j++] = (a + 7).toShort(); q[j++] = (a + 6).toShort() } }
    /** Por los [n] puntos de [xs] y [ys], cada uno de su color ([cs]), de [an] de ancho y con un brillo que llega a [halo] del centro y empieza con la fuerza [hf]. */
    fun cinta(c: Canvas, n: Int, cerrada: Boolean, an: Float, halo: Float = an * 2.5f, hf: Float = .22f) {
        if (n < 2) return
        if (c.isHardwareAccelerated && Build.VERSION.SDK_INT < 29) { trazo(c, n, cerrada, an, halo, hf); return }
        val m = if (cerrada) n + 1 else n; val s = .5f / d; val w = max(an / 2, s); val f = min(1f, an / 2 / s); val h = max(halo, w + 2 * s)
        of[0] = -h; of[1] = -w - s; of[2] = -w + s; of[3] = w - s; of[4] = w + s; of[5] = h; var j = 0; var q = 0
        for (i in 0 until m) {
            val k = if (i == n) 0 else i; val a = if (k > 0) k - 1 else if (cerrada) n - 1 else 0; val b = if (k < n - 1) k + 1 else if (cerrada) 0 else n - 1; val dx = xs[b] - xs[a]; val dy = ys[b] - ys[a]; val l = max(1e-4f, hypot(dx, dy)); val nx = -dy / l; val ny = dx / l
            val x = cs[k]; val rgb = x and 0xFFFFFF; val al = x ushr 24; val c1 = ((al * hf + .5f).toInt() shl 24) or rgb; val c2 = ((al * f + .5f).toInt() shl 24) or rgb
            for (e in 0..5) { vt[j++] = xs[k] + nx * of[e]; vt[j++] = ys[k] + ny * of[e]; vc[q++] = if (e == 0 || e == 5) rgb else if (e == 1 || e == 4) c1 else c2 }
        }
        mal.color = -1; c.drawVertices(Canvas.VertexMode.TRIANGLES, m * 12, vt, 0, null, 0, vc, 0, ix, 0, (m - 1) * 30, mal)
    }
    /** (en los Android en los que la gráfica no sabe pintar mallas) */
    private fun trazo(c: Canvas, n: Int, cerrada: Boolean, an: Float, halo: Float, hf: Float) {
        val t = borde; t.rewind(); t.moveTo(xs[0], ys[0]); for (i in 1 until n) t.lineTo(xs[i], ys[i]); if (cerrada) t.close()
        val x0 = xs[0]; var x1 = x0; var k0 = 0; var k1 = 0; for (i in 0 until n) { if (xs[i] < xs[k0]) k0 = i; if (xs[i] > xs[k1]) k1 = i }; x1 = xs[k1]
        raya.color = -1; raya.shader = if (x1 - xs[k0] > 1f && cs[k0] != cs[k1]) LinearGradient(xs[k0], 0f, x1, 0f, cs[k0], cs[k1], Shader.TileMode.CLAMP) else { raya.color = cs[k0]; null }
        val al = raya.alpha; raya.alpha = (al * hf * .5f).toInt(); raya.strokeWidth = halo + an / 2; c.drawPath(t, raya); raya.alpha = al; raya.strokeWidth = an; c.drawPath(t, raya); raya.shader = null
    }
    /** Una onda que se abre por el suelo del plato. */
    fun aro(c: Canvas, r: Float, an: Float, al: Float, col: Int) {
        if (al <= .004f || r <= 1f) return
        val k = con(col, al); val n = 96; for (i in 0 until n) { punto(i * VUELTA / n, r); xs[i] = px; ys[i] = py; cs[i] = k }; cinta(c, n, true, an)
    }
    companion object {
        const val MAX = 240
        /** Lo que mide cada cuadro de [aCuadros], en píxeles. */
        const val CUADRO = 64f
    }
}

// ================================================================ las láminas
/** El dibujo de una entrada: lo que va detrás del plato, lo que va encima de él (y detrás de Nova), y lo que va por delante de todo. */
internal abstract class Escenografia(protected val p: Pinceles) {
    open fun detras(c: Canvas) {}
    open fun medio(c: Canvas) {}
    open fun delante(c: Canvas) {}
    /** Lo que se hace una sola vez y tarda: justo después de que se vea su primer fotograma, antes de que nada se mueva. */
    open fun prepara() {}
    /** Lo que se mueve mientras se espera (dp): solo eso se vuelve a pintar. */
    open fun zona(r: RectF) { r.set(0f, 0f, p.g.W, p.g.H) }
    /** Las dos ondas del suelo cuando ella cae en su disco. */
    protected fun ondas(c: Canvas, q: Float) { if (q <= 0f || q >= .6f) return; val u = q / .6f; val r = p.g.D * .43f + 420f * sale(u); p.aro(c, r, 3f, .9f * (1f - u), p.col.a); p.aro(c, r - 46f, 3f, .4f * (1f - u), p.col.a) }
    companion object {
        fun de(o: Obertura, p: Pinceles, tf: Typeface?): Escenografia = when (o) {
            is EnGota -> DeGota(o, p); is EnLuz -> DeLuz(o, p); is EnFunda -> DeFunda(o, p, tf); is EnLetras -> DeLetras(o, p, Letrero("ÓRBITA", tf))
            is EnPlaneta -> DePlaneta(o, p, Letrero("ÓRBITA", tf)); is EnOnda -> DeOnda(o, p); is EnBarras -> DeBarras(o, p); is EnAmanecer -> DeAmanecer(o, p, Letrero("z", tf, 0f)); else -> object : Escenografia(p) {}
        }
    }
}

// ================================================================ 1 · la gota
private class DeGota(private val o: EnGota, p: Pinceles) : Escenografia(p) {
    private val rt = .4f; private val cada = .62f
    override fun zona(r: RectF) { val g = p.g; r.set(g.cx - .5f * g.D, g.cy - 320f, g.cx + .5f * g.D, g.cy + .26f * g.D) }
    /** Las gotas pequeñas que caen mientras se espera (las que ya caían al soltarla acaban de caer). */
    private fun gotas(c: Canvas) {
        var k = max(0, floor((o.v - 1.4f) / cada).toInt())
        while (true) {
            val e = o.v - .06f - k * cada; if (e < 0f || o.v - e >= o.vs) return
            p.punto(azar(k * 3 + 1) * VUELTA, (.05f + .23f * sqrt(azar(k * 3 + 2))) * p.g.D); val x = p.px; val y = p.py; val w = p.pw
            if (e < rt) { val u = e / rt; p.brillo(c, x, y, 34f * u, p.az(62), .3f * u * u, CO); p.gotaza(c, x, y - 300f * (1f - u * u), 3.8f * w, 10f + 24f * u, tr(u, 0f, .2f)) }
            else {
                val s = e - rt; p.brillo(c, x, y, 22f + 70f * sale(cl(s / .5f)), p.az(62), .42f * (1f - cl(s / .7f)), CO)
                for (j in 0..1) { val q = (s - j * .13f) / .85f; if (q > 0f && q < 1f) p.charco(c, x, y, (4f + 54f * sale(q)) * w, 1.7f - .9f * q, con(p.az(62), .7f * (1f - q).pow(1.4f))) }
                val z = 118f * s - 420f * s * s; if (z > 0f) p.gotita(c, x, y - z, 2.3f * w, p.az(62))
            }
            k++
        }
    }
    // ---- la corona de agua que levanta el golpe
    private var cu = 0f; private var ch = 0f; private var cr = 0f; private var cq = 0f
    private fun pared(s: Float) { cu = cl(s / .4f); ch = 54f * sin(PI1 * min(1f, .1f + cu * .92f)); cr = 12f + 26f * sale(cu); cq = 1f - cu * cu * cu }
    private val paredes = arrayOfNulls<LinearGradient>(2)
    private fun corona(c: Canvas, s: Float, atras: Boolean) {
        if (s >= .4f) return
        pared(s); val r1 = cr + 7f + 17f * cu; val m = if (atras) PI1 else 0f; val n = 40; val t = p.traza; val b = p.borde; t.rewind(); b.rewind()
        for (i in 0..n) { val a = m + i * PI1 / n; val k = .5f + .5f * cos(a * PICOS); p.punto(a, r1 - 5f * (1f - k), ch * (.4f + .6f * k.pow(1.7f))); if (i == 0) { t.moveTo(p.px, p.py); b.moveTo(p.px, p.py) } else { t.lineTo(p.px, p.py); b.lineTo(p.px, p.py) } }
        for (i in n downTo 0) { p.punto(m + i * PI1 / n, cr); t.lineTo(p.px, p.py) }; t.close()
        val j = if (atras) 1 else 0; val sh = paredes[j] ?: LinearGradient(0f, 0f, 0f, 1f, intArrayOf(con(p.az(if (atras) 62 else 78), .85f), con(p.az(if (atras) 48 else 58), .5f), con(p.az(50), .06f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP).also { paredes[j] = it }
        p.mt.setScale(1f, ch + 2 * cr * CO); p.mt.postTranslate(0f, p.g.cy - ch - cr * CO); sh.setLocalMatrix(p.mt)
        p.lleno.shader = sh; p.lleno.color = -1; p.lleno.alpha = (255 * cq).toInt(); c.drawPath(t, p.lleno); p.lleno.shader = null
        p.raya.shader = null; p.raya.color = con(0xE1F0FF, (if (atras) .25f else .55f) * cq); p.raya.strokeWidth = 1.3f; c.drawPath(b, p.raya)
    }
    /** En cada pico va una gota, que se suelta y vuela. */
    private fun picos(c: Canvas, s: Float) {
        val sD = .15f; pared(sD); val rD = cr + 7f + 17f * cu; val zD = ch * 1.06f; pared(sD - .01f); val vr = (rD - cr - 7f - 17f * cu) * 60f; val vz = (zD - ch * 1.06f) * 55f + 150f; pared(s)
        for (i in 0 until PICOS) {
            val a = i * VUELTA / PICOS; val m = azar(i + 5); val e = max(0f, s - sD); val v = vz * (.8f + .5f * m); val u = vr + 60f + 70f * m; val z = if (e > 0f) zD + v * e - 900f * e * e else ch * 1.06f
            if (z > 0f) { p.punto(a, if (e > 0f) rD + u * e else cr + 7f + 17f * cu, z); p.gotita(c, p.px, p.py, (2f + 2f * azar(i + 30)) * cl(s / .08f) * p.pw, p.az(62)) }
            else { val tf = (v + sqrt(v * v + 3600f * zD)) / 1800f; val q = e - tf; if (q in 0f..<.32f) { p.punto(a, rD + u * tf); p.charco(c, p.px, p.py, 3f + 54f * q, 1.2f, con(p.az(62), .34f * (1f - q / .32f))) } }
        }
    }
    // ---- el chorro: se estrecha por el medio, se parte, y cada mitad vuelve a lo suyo
    private val N = 20; private val jy = FloatArray(N + 1); private val ja = FloatArray(N + 1)
    private var agua: LinearGradient? = null; private var aguaDe: Croquis? = null; private var hc = 0f
    private fun trozo(c: Canvas, al: Float, br: Float = 1f) {
        val g = p.g; val cx = g.cx; val t = p.traza; t.rewind(); val u = 2 * N + 1
        fun qx(i: Int) = if (i <= N) cx - ja[i] else cx + ja[u - i]
        fun qy(i: Int) = if (i <= N) jy[i] else jy[u - i]
        t.moveTo(qx(0), qy(0)); for (i in 1 until u) t.quadTo(qx(i), qy(i), (qx(i) + qx(i + 1)) / 2, (qy(i) + qy(i + 1)) / 2); t.lineTo(qx(u), qy(u))
        if (jy[0] == g.cy) { val a = ja[0]; p.rf.set(cx - a, g.cy - a * CO, cx + a, g.cy + a * CO); t.arcTo(p.rf, 0f, 180f) }; t.close()
        p.lleno.shader = agua; p.lleno.color = -1; p.lleno.alpha = (255 * cl(al)).toInt(); c.drawPath(t, p.lleno); p.lleno.shader = null
        val a = (N * .3f).toInt(); val b = (N * .8f).toInt(); if (ja[a] <= 3f || al * br <= .01f) return
        val w = p.borde; w.rewind(); for (i in a..b) { val x = cx - ja[i] * .46f; if (i == a) w.moveTo(x, jy[i]) else w.lineTo(x, jy[i]) }; p.raya.shader = null; p.raya.color = con(-1, .45f * al * br); p.raya.strokeWidth = 1.8f; c.drawPath(w, p.raya)
    }
    private fun chorro(c: Canvas) {
        val g = p.g; val t = o.t; if (t <= o.tJ || t >= o.tL) return
        if (aguaDe !== g) { aguaDe = g; hc = g.cy - (g.ny + o.alto(o.tC) + g.r * o.tam(o.tC) * .84f); val l = hc + 22f; agua = LinearGradient(0f, g.cy - hc, 0f, g.cy + 22f, intArrayOf(con(p.az(66), .95f), con(p.az(56), .82f), con(p.az(52), .14f), con(p.az(50), 0f)), floatArrayOf(0f, cl((hc - 40f) / l), cl((hc - 5f) / l), 1f), Shader.TileMode.CLAMP) }
        val u = tr(t, o.tJ, o.tA); val k = o.tam(t); val pies = min(g.cy, g.ny + o.alto(t) + g.r * k * .84f)
        if (t < o.tC) {
            val h = g.cy - pies; if (h <= 3f) return
            val fino = tr(t, .74f, o.tC).pow(1.6f); val cue = mez(16f, 7f, u); val ba = mez(24f, 54f, u); val pu = mez(14f, 24f, u)
            for (i in 0..N) { val s = i / N.toFloat(); val q = (s - .52f) / .3f; val s2 = s * s; jy[i] = g.cy - s * (h + g.r * .22f * k); ja[i] = (cue + (ba * 1.15f - cue) * (1f - sqrt(s)).pow(1.7f) + (pu - cue) * s2 * s2) * (1f - .97f * fino * exp(-q * q)) }; trozo(c, 1f)
        } else {
            val q = tr(t, o.tC, o.tC + .24f); val hb = hc * .5f * (1f - q * q); val f = tr(t, o.tC, o.tC + .13f); val ht = hc * .46f * (1f - f).pow(1.5f); fun bo(a: Float): Float { return sqrt(max(0f, 1f - a * a)) }
            if (q < 1f) { val e = mez(1.7f, 1.2f, q); for (i in 0..N) { val s = i / N.toFloat(); jy[i] = g.cy - s * hb; ja[i] = 62f * (1f + .5f * q) * (1f - sqrt(s)).pow(e) + 5.5f * bo(s) * (1f - q) }; val q2 = q * q; trozo(c, 1f - q2 * q2, max(0f, 1f - 2.6f * q)) }
            if (f < 1f) { for (i in 0..N) { val s = i / N.toFloat(); jy[i] = pies - g.r * .22f + (1f - s) * (ht + g.r * .22f); ja[i] = mez(5f * bo(1f - s), 24f, s.pow(2.4f)) * (1f - .5f * f) }; trozo(c, 1f - f * f * f) }
            for (i in 0..2) { val e = t - o.tC; val y = g.cy - hc * (.52f + .06f * (i - 1)) + (if (i == 0) -40f else if (i == 1) 60f else -130f) * e + 800f * e * e; if (y < g.cy) p.gotita(c, g.cx + (i - 1) * 40f * e, y, if (i == 0) 4.6f else if (i == 1) 3.2f else 2.4f, p.az(62)) }
        }
    }
    override fun detras(c: Canvas) { val s = o.t - o.tI; if (s >= 0f) corona(c, s, true); chorro(c) }
    override fun delante(c: Canvas) {
        val g = p.g; val t = o.t; gotas(c)
        if (t < o.tI) {
            // la gota grande cae, y el agua a oscuras la refleja
            val u = t / o.tI; val y = o.gotaY; val co = 18f + 62f * u; p.brillo(c, g.cx, g.cy, 150f * u, p.az(62), .42f * u * u, CO); if (y < -11f) return
            c.save(); c.translate(0f, 2 * g.cy); c.scale(1f, -1f); p.gotaza(c, g.cx, y, 10f, co * .8f, .34f * u); c.restore(); p.gotaza(c, g.cx, y, 11f, co)
        } else {
            val s = t - o.tI; if (s < .75f) p.brillo(c, g.cx, g.cy, 60f + 260f * sale(cl(s / .5f)), p.az(62), .85f * (1f - cl(s / .75f)), CO)
            for (i in 0..2) { val k = if (i == 0) 0f else if (i == 1) .1f else .21f; val u = (s - k) / .85f; if (u > 0f && u < 1f) p.aro(c, 16f + 300f * sale(u), 2.6f - 1.6f * u, .85f * (1f - u).pow(1.4f), p.az(62)) }
            corona(c, s, false); if (s < 1.2f) picos(c, s)
        }
        // al caer ella, la onda grande: por donde pasa se enciende todo
        val q = t - o.tL; if (q <= 0f || q > 1f) return
        val r = q * o.vel * .8f; val f = 1f - cl(q / .85f); p.aro(c, r, 3.2f, .95f * f, p.col.a); p.aro(c, r - 70f, 2.2f, .55f * f, p.col.b); p.aro(c, r - 150f, 1.6f, .32f * f, p.col.a); p.salpica(c, q, 9, 40, 260f, p.col.a)
    }
    companion object { private const val PICOS = 9 }
}

// ================================================================ 2 · la luz
private class DeLuz(private val o: EnLuz, p: Pinceles) : Escenografia(p) {
    override fun zona(r: RectF) { val g = p.g; r.set(g.cx - 1.05f * g.r, g.ny - .95f * g.r, g.cx + 1.25f * g.r, g.ny + .4f * g.r) }
    /** Adónde mira mientras se espera: cuándo, y hacia dónde (de lado y de alto); da la vuelta a los 5,4 segundos. */
    private val miradas = floatArrayOf(0f, 0f, 0f, .62f, -1f, .1f, 1.3f, 1f, 0f, 2.05f, .1f, .9f, 2.75f, 0f, 0f, 3.5f, .9f, -.35f, 4.15f, -.95f, .3f, 4.8f, 0f, 0f)
    private val pestaneos = floatArrayOf(1.22f, 2.68f, 4.06f, 4.3f)
    private var mx = 0f; private var my = 0f
    private fun mira(v: Float) {
        val w = if (v < 5.4f) v else (v - 5.4f) % 5.4f; val n = miradas.size / 3; var i = n - 1; while (i > 0 && miradas[i * 3] > w) i--; val a = i * 3; val b = if (i > 0) a - 3 else (if (v < 5.4f) 0 else (n - 1) * 3)
        val u = sua(tr(w, miradas[a], miradas[a] + .13f)); mx = mez(miradas[b + 1], miradas[a + 1], u); my = mez(miradas[b + 2], miradas[a + 2], u)
    }
    private fun abiertos(v: Float): Float { val w = v % 5.4f; var x = sale(tr(v, .2f, .36f)); for (b in pestaneos) { val e = w - b; if (e in 0f..<.17f) x *= abs(1f - 2f * e / .17f) }; return x }
    private val halo = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF2650FF.toInt(), 0xF21C40FA.toInt(), 0x7A1430DC, 0x001028C8), floatArrayOf(0f, .56f, .78f, 1f), Shader.TileMode.CLAMP)
    private val globo = LinearGradient(0f, -1f, 0f, 1f, intArrayOf(0xFF6C8FB4.toInt(), 0xFFDDF2FC.toInt(), 0xFFFFFFFF.toInt()), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
    private val iris = LinearGradient(0f, -1f, 0f, 1f, intArrayOf(0xFF071048.toInt(), 0xFF0B2C96.toInt(), 0xFF129FE2.toInt(), 0xFF20DCFC.toInt(), 0xFF6BF8FF.toInt()), floatArrayOf(0f, .28f, .52f, .78f, 1f), Shader.TileMode.CLAMP)
    private val pupila = LinearGradient(0f, -1f, 0f, 1f, 0xFF040826.toInt(), 0xFF0A1B66.toInt(), Shader.TileMode.CLAMP)
    /** Un ojo como los suyos, visto a oscuras: su luz, tres pestañas, el globo, el iris (azul marino arriba, turquesa abajo), la pupila y sus brillos. [k]: lo estrecho que se ve; [ab]: lo abierto que está. */
    private fun ojo(c: Canvas, x: Float, y: Float, k: Float, ab: Float, derecho: Boolean) {
        val f = p.lleno; f.color = -1; c.save(); c.translate(x, y); c.scale(p.g.r, p.g.r); c.save(); c.translate(if (derecho) .02f else -.02f, .02f); c.scale(.33f * (.6f + .4f * k), .385f * (.5f + .5f * ab)); f.shader = halo; f.alpha = (235 * ab).toInt(); c.drawRect(-1f, -1f, 1f, 1f, f); c.restore(); f.alpha = 255
        c.rotate(-9f); val ey = .237f * ab; val ex = .2f * k; if (ey < .006f) { c.restore(); return }
        p.raya.shader = null; p.raya.color = con(0x050B28, .9f * ab); p.raya.strokeWidth = .014f; for (i in 0..2) { val a = (if (derecho) -72f + 17f * i else 190f + 14f * i) / 57.29578f; val u = cos(a); val v = sin(a); c.drawLine(u * ex * .96f, v * ey * .96f, u * (ex + .055f), v * (ey + .055f), p.raya) }
        val t = p.traza; t.rewind(); p.rf.set(-ex, -ey, ex, ey); t.addOval(p.rf, Path.Direction.CW); c.clipPath(t); c.save(); c.scale(.2f, .237f); f.shader = globo; c.drawRect(-1f, -1f, 1f, 1f, f); c.restore()
        c.save(); c.translate(mx * .06f * k, -my * .05f); c.scale(k, 1f); c.save(); c.scale(.168f, .168f); f.shader = iris; c.drawCircle(0f, 0f, 1f, f); c.scale(.63f, .63f); f.shader = pupila; c.drawCircle(0f, -.1f, 1f, f); c.restore(); f.shader = null
        p.raya.color = 0x8C081C5C.toInt(); p.raya.strokeWidth = .012f; c.drawCircle(0f, 0f, .163f, p.raya); f.color = -1; c.save(); c.translate(.056f, -.074f); c.rotate(-20f); c.drawOval(-.042f, -.05f, .042f, .05f, f); c.restore(); p.bola(c, -.056f, .074f, .022f, 0xF2FFFFFF.toInt()); p.bola(c, -.012f, .006f, .007f, 0xB3FFFFFF.toInt()); c.restore(); c.restore()
    }
    override fun delante(c: Canvas) {
        val g = p.g; val t = o.t; val r = g.r; val m = o.mano
        if (t < 1.03f) {
            mira(min(o.v, o.vs)); val k = 1f - tr(t, .95f, 1f); mx *= k; my *= k; val ab = abiertos(min(o.v, o.vs)) * (1f - tr(t, .95f, 1.03f)); val l = abs(mx)
            if (ab > .02f) { ojo(c, g.cx + (-.35f + mx * (if (mx < 0f) .17f else .3f)) * r, g.ny + (-.1f - .07f * l - .05f * my) * r, 1f - .2f * max(0f, -mx), ab, false); ojo(c, g.cx + (.49f + mx * (if (mx < 0f) .23f else .2f)) * r, g.ny + (-.29f - .08f * l - .05f * my) * r, 1f - .34f * max(0f, mx), ab, true) }
        }
        if (t > o.p1 && t < o.p2) p.brillo(c, g.cx, m, 90f, p.col.a, .7f * exp(-(t - o.p1) * 11f))
        // la segunda palmada: el fogonazo, y la luz se abre desde las manos hasta los bordes
        val q = t - o.p2; if (q < 0f || q > .5f) return
        p.brillo(c, g.cx, m, 70f + 560f * sale(cl(q / .4f)), p.col.a, .95f * (1f - cl(q / .42f)).pow(1.6f)); p.brillo(c, g.cx, m, 60f + 120f * cl(q / .2f), -1, 1f - cl(q / .2f)); val u = cl(q / .45f)
        if (u < 1f) for (i in 0..13) { val a = i * VUELTA / 14 + azar(i) * .4f; val r0 = 30f + 210f * sale(u) * (.6f + .6f * azar(i + 20)); p.rayo(c, g.cx, m, a, r0, r0 + 26f * (1f - u), con(if (i % 2 == 1) p.col.a else p.col.b, 1f - u)) }
    }
}

// ================================================================ 3 · la funda
/** Los dibujos que cuestan (la funda de Órbita y el disco), hechos una vez para todos. */
internal object FundaDibujo {
    private var arte: Bitmap? = null
    /** La portada de la primera funda de «Para ti hoy» (su revés, al darse la vuelta) y el disco con su etiqueta: los pone quien prepara Inicio. */
    @Volatile var cara: Bitmap? = null
    @Volatile var disco: Bitmap? = null
    /** El planeta de siempre, con su anillo y su nombre. */
    @Synchronized fun arte(px: Int, tf: Typeface?): Bitmap {
        arte?.let { if (it.width == px) return it }
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val k = px / 512f; c.scale(k, k); val f = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); val cl = Shader.TileMode.CLAMP
        f.shader = LinearGradient(0f, 0f, 512f, 512f, 0xFF2A1259.toInt(), 0xFF0B0718.toInt(), cl); c.drawRect(0f, 0f, 512f, 512f, f)
        val an = LinearGradient(-196f, 0f, 196f, 0f, intArrayOf(0xFFFFD76B.toInt(), 0xFFFF5C8A.toInt(), 0xFFA98BFF.toInt()), null, cl); val ov = RectF(-196f, -70f, 196f, 70f); val r = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 24f; shader = an }
        c.save(); c.translate(256f, 221f); c.save(); c.rotate(-24f); r.alpha = 153; c.drawOval(ov, r); r.alpha = 255; c.restore()
        f.shader = LinearGradient(-78.4f, -112f, 78.4f, 112f, intArrayOf(0xFFFFB35C.toInt(), 0xFFFF4D8D.toInt(), 0xFF7A4DFF.toInt()), floatArrayOf(0f, .45f, 1f), cl); c.drawCircle(0f, 0f, 112f, f)
        c.rotate(-24f); c.clipRect(-356f, 0f, 356f, 400f); r.shader = null; r.color = 0xFF1B0D3C.toInt(); r.strokeWidth = 50f; c.drawOval(ov, r); r.color = -1; r.shader = an; r.strokeWidth = 24f; c.drawOval(ov, r); c.restore()
        f.shader = null; f.color = -1; c.drawCircle(418f, 118f, 15f, f)
        val l = Letrero("ÓRBITA", tf, -2f / 66f); f.color = 0xFFF7F2FF.toInt(); for (i in 0 until l.n) l.pinta(c, i, 256f + (l.centro(i) - l.ancho / 2) * 66f, 446f - l.base * 66f, 66f, 1f, 1f, 0f, f)
        arte = b; return b
    }
    /** El disco entero, con sus surcos, sus brillos y la etiqueta [et] (un círculo del 46 % en el centro). */
    fun vinilo(px: Int, d: Float, a: Int, et: (Canvas, Float) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val v = px / 2f; c.translate(v, v); val f = Paint(Paint.ANTI_ALIAS_FLAG)
        f.shader = RadialGradient(0f, 0f, v * 1.4142f, intArrayOf(0xFF241D33.toInt(), 0xFF241D33.toInt(), 0xFF08060D.toInt(), 0xFF08060D.toInt()), floatArrayOf(0f, .2f, .71f, 1f), Shader.TileMode.CLAMP); c.drawCircle(0f, 0f, v, f); f.shader = null
        f.style = Paint.Style.STROKE; f.strokeWidth = d; f.color = 0x10FFFFFF; var q = .5f * d; while (q < v - d) { c.drawCircle(0f, 0f, q, f); q += 5 * d }; f.color = 0x1FFFFFFF; c.drawCircle(0f, 0f, v - .5f * d, f); f.style = Paint.Style.FILL
        val rgb = a and 0xFFFFFF; val x = (87 shl 24) or rgb; f.color = -1; f.shader = SweepGradient(0f, 0f, intArrayOf(rgb, x, rgb, rgb, x, rgb, rgb), floatArrayOf(0f, 22f / 360, 44f / 360, .5f, .5f + 22f / 360, .5f + 44f / 360, 1f)).apply { setLocalMatrix(Matrix().apply { setRotate(-30f) }) }; c.drawCircle(0f, 0f, v, f); f.shader = null
        f.color = 0x88000000.toInt(); c.drawCircle(0f, 0f, .46f * v + 3 * d, f); et(c, .46f * v); return b
    }
}

private class DeFunda(private val o: EnFunda, p: Pinceles, private val tf: Typeface?) : Escenografia(p) {
    private val foto = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val lustre = LinearGradient(0f, 0f, 1f, 0f, intArrayOf(0x00FFFFFF, 0x33FFFFFF, 0x47FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .45f, .5f, 1f), Shader.TileMode.CLAMP); private val v9 = FloatArray(9)
    override fun zona(r: RectF) { val g = p.g; val s = o.S; val y = g.ny - g.r * .1f + s / 2; r.set(g.cx - .66f * s, y - .68f * s, g.cx + .66f * s, y + .98f * s) }
    /** El lienzo, con el centro de lo que vuela en el (0, 0) y vuelto como va: primero su giro, luego la cabezada, luego el ladeo, y con [lejos] de perspectiva. */
    private fun coloca(c: Canvas, x: Volante, lejos: Float) { postura(x, lejos); c.concat(p.mt) }
    private fun postura(x: Volante, lejos: Float) {
        val a = x.ladea / 57.29578f; val b = x.cabecea / 57.29578f; val e = x.giro / 57.29578f; val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b); val ce = cos(e); val se = sin(e)
        // (columnas: adónde van «derecha» y «abajo» de lo que vuela)
        val x1 = ca * ce + sa * sb * se; val y1 = cb * se; val z1 = -sa * ce + ca * sb * se; val x2 = -ca * se + sa * sb * ce; val y2 = cb * ce; val z2 = sa * se + ca * sb * ce; val k = -1f / lejos
        v9[0] = x1 + x.x * z1 * k; v9[1] = x2 + x.x * z2 * k; v9[2] = x.x; v9[3] = y1 + x.y * z1 * k; v9[4] = y2 + x.y * z2 * k; v9[5] = x.y; v9[6] = z1 * k; v9[7] = z2 * k; v9[8] = 1f; p.mt.setValues(v9)
    }
    private var lisa: Bitmap? = null; private var haz: Bitmap? = null; private var conHaz: Bitmap? = null; private val copia = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }; private val dentro = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    /** (para el procesador) La funda, de [n] píxeles, con sus esquinas redondas, una orla transparente y el brillo que la cruza. */
    private fun lamina(n: Int): Bitmap {
        val q = ceil(7f * p.d).toInt(); val m = ORLA; val l = .325f * n / 2; fun hoja(an: Int, al: Int, f: (Canvas) -> Unit) = Bitmap.createBitmap(an, al, Bitmap.Config.ARGB_8888).also { f(Canvas(it)) }
        val b = lisa ?: hoja(n + 2 * m, n + 2 * m) { it.translate(m + n / 2f, m + n / 2f); cartulina(it, FundaDibujo.arte(n, tf), n / 2f, 7f * p.d, 1f) }.also { lisa = it }
        val z = haz ?: hoja(ceil(.6f * n + 2 * l).toInt(), n) { p.mt.setScale(.6f * n, 1f); p.mt.postSkew(-.325f, 0f); p.mt.postTranslate(l, n / 2f); lustre.setLocalMatrix(p.mt); val f = p.lleno; f.shader = lustre; f.color = -1; it.drawPaint(f); f.shader = null }.also { haz = it }
        val r = conHaz ?: hoja(b.width, b.height) {}.also { conHaz = it }; if (o.lustre <= 0f || o.lustre >= 1f) return b
        val c = Canvas(r); c.drawBitmap(b, 0f, 0f, copia); val x = m + (n * mez(-.85f, 1.05f, o.lustre) - l).roundToInt().toFloat()
        fun franja(x0: Int, y0: Int, x1: Int, y1: Int, con: Paint? = null) { c.save(); c.clipRect(m + x0, m + y0, m + x1, m + y1); c.drawBitmap(z, x, m.toFloat(), con); c.restore() }
        // (en las esquinas, solo por donde hay funda: son redondas)
        franja(0, q, n, n - q); franja(q, 0, n - q, q); franja(q, n - q, n - q, n); for (i in 0..3) { val a = if (i % 2 == 0) 0 else n - q; val b0 = if (i < 2) 0 else n - q; franja(a, b0, a + q, b0 + q, dentro) }; return r
    }
    override fun prepara() { lamina((o.S * p.d).roundToInt()) }
    private fun tapa(c: Canvas) {
        val t = o.tapa; if (t.alfa <= 0f) return
        val s = t.lado; val h = s / 2; val dorso = t.ladea < -90f; p.brillo(c, t.x, t.y + 26f, s * .95f, 0xFF000000.toInt(), .5f * t.alfa * o.luz)
        if (!dorso && !c.isHardwareAccelerated) { val n = (o.S * p.d).roundToInt(); val b = lamina(n); postura(t, 900f); p.aCuadros(c, b, p.mt, s * b.width / n, t.alfa); return }
        c.save(); coloca(c, t, 900f); if (dorso) c.scale(-1f, 1f)
        val b = (if (dorso) FundaDibujo.cara else null) ?: FundaDibujo.arte((o.S * p.d).roundToInt(), tf); val q = mez(7f, p.esquina, tr(-t.ladea, 90f, 180f)); cartulina(c, b, h, q, t.alfa)
        if (o.lustre > 0f && o.lustre < 1f && !dorso) { val x = -h + s * mez(-.85f, 1.05f, o.lustre); p.mt.setScale(s * .6f, 1f); p.mt.postSkew(-.325f, 0f); p.mt.postTranslate(x, 0f); lustre.setLocalMatrix(p.mt); p.lleno.shader = lustre; p.lleno.color = -1; p.lleno.alpha = (255 * t.alfa).toInt(); c.drawRoundRect(p.rf, q, q, p.lleno); p.lleno.shader = null }
        c.restore()
    }
    /** Una portada con las esquinas redondas, con su centro en el (0, 0). */
    private fun cartulina(c: Canvas, b: Bitmap, h: Float, q: Float, al: Float) { p.rf.set(-h, -h, h, h); foto.color = -1; foto.alpha = (255 * al).toInt(); foto.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { val m = Matrix(); m.setScale(2 * h / b.width, 2 * h / b.height); m.postTranslate(-h, -h); setLocalMatrix(m) }; c.drawRoundRect(p.rf, q, q, foto); foto.shader = null }
    private fun vinilo(c: Canvas) {
        val t = o.disco; val b = FundaDibujo.disco; if (t.alfa <= 0f || b == null) return
        c.save(); val x = t.giro; t.giro += Plato.ang; coloca(c, t, 1100f); t.giro = x; val h = t.lado / 2; p.rf.set(-h, -h, h, h); foto.color = -1; foto.alpha = (255 * t.alfa).toInt(); c.drawBitmap(b, null, p.rf, foto); c.restore()
    }
    // (el disco pasa por delante de Nova al volar; se le mete debajo cuando ella está en lo alto del salto y no se tocan)
    override fun medio(c: Canvas) { if (o.t >= BAJO) vinilo(c) }
    override fun delante(c: Canvas) { if (o.t < BAJO) vinilo(c); tapa(c); ondas(c, o.caida0) }
    private companion object { const val BAJO = 1.42f; const val ORLA = 2 }
}

// ================================================================ 4 · las letras
private class DeLetras(private val o: EnLetras, p: Pinceles, private val l: Letrero) : Escenografia(p) {
    private val q = Postura(); private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    init { o.centros = FloatArray(l.n) { l.centro(it) } }
    override fun zona(r: RectF) { val g = p.g; val x = o.R * 1.24f + 26f; r.set(g.cx - x, o.oy - .62f * o.R - 30f, g.cx + x, o.oy + .72f * o.R + 34f) }
    /** Por donde van: la mitad de atrás pasa por detrás de Nova; luego baja y es el borde del disco. */
    private fun via(c: Canvas, delante: Boolean, al: Float) {
        val a = con(p.col.a, al * o.viaVe); val an = mez(1.7f, 3.4f, o.tumba); val n = 96; var m = 0; val h = o.via * VUELTA / n; if (h <= 1e-4f || o.viaVe <= 0f) return
        fun pon(i: Int) { o.enVia(5.3f + i * h); p.xs[m] = o.px; p.ys[m] = o.py; p.cs[m] = a; m++ }
        // (por trozos: el que cruza de detrás a delante es de uno de los dos, y así no queda hueco)
        for (i in 0 until n) { val si = (sin(5.3f + (i + .5f) * h) >= 0f) == delante; if (si) { if (m == 0) pon(i); pon(i + 1) }; if (m > 1 && (!si || i == n - 1)) p.cinta(c, m, false, an, an * 2.4f, .16f); if (!si) m = 0 }
    }
    private fun letras(c: Canvas, atras: Boolean) {
        val fg = entre(0xFFF7F2FF.toInt(), p.col.fg, o.luz)
        for (i in 0 until l.n) { o.suNombre(i, q); if (q.alfa <= 0f || o.detras != atras) continue
            pt.color = con(if (i < 2) entre(p.col.a, fg, .9f - .45f * i) else entre(p.col.b, p.col.a, 1f - .3f * (i - 2)), q.alfa); l.pinta(c, i, q.dx, q.dy, p.g.df, q.sx, q.sy, q.giro, pt) }
    }
    /** (tumbada del todo, ya es el borde del disco) */
    private fun borde(c: Canvas) { via(c, false, mez(.34f, .7f, o.tumba)); if (o.tumba >= .5f) via(c, true, .75f) }
    override fun detras(c: Canvas) { if (o.t < o.tL) borde(c); letras(c, true) }
    override fun medio(c: Canvas) { if (o.t >= o.tL) borde(c) }
    override fun delante(c: Canvas) {
        val g = p.g; val u = cl((o.t - o.t0) / .5f); if (u < 1f) p.brillo(c, g.cx, g.ny, mez(46f + 5f * sin(o.v * 5f), 300f, sale(u)), p.az(62), (.5f + .3f * sin(PI1 * u)) * tr(o.v, .03f, .35f) * (1f - u))
        if (o.tumba < .5f) via(c, true, .75f); letras(c, false); val s = o.t - o.tL; if (s > 0f && s < .55f) p.aro(c, g.D * .43f + 300f * sale(s / .55f), 2.6f, .7f * (1f - s / .55f), p.col.a)
    }
}

// ================================================================ 5 · el planeta
private class DePlaneta(private val o: EnPlaneta, p: Pinceles, private val l: Letrero) : Escenografia(p) {
    private val q = Postura(); private val pt = Paint(Paint.ANTI_ALIAS_FLAG); private val cl0 = Shader.TileMode.CLAMP; private var x = 0f; private var y = 0f
    init { o.centros = FloatArray(l.n) { l.centro(it) }; o.ancho = l.ancho }
    private val piel = LinearGradient(-.7f, -1f, .7f, 1f, intArrayOf(0xFFFFB35C.toInt(), 0xFFFF4D8D.toInt(), 0xFF7A4DFF.toInt()), floatArrayOf(0f, .45f, 1f), cl0)
    /** (la luz de arriba a la izquierda y la sombra del otro lado) */
    private val sombra = RadialGradient(-.28f, -.35f, 1.5f, intArrayOf(0x66FFFFFF, 0x00FFFFFF, 0x00140428, 0x1E140428, 0x3D140428, 0x73140428), floatArrayOf(0f, .37f, .38f, .6f, .8f, 1f), cl0)
    private fun estrellas(c: Canvas) {
        val e = o.estrellas; if (e <= 0f) return
        val g = p.g; val w = g.W * 1.2f; for (i in 0..79) { val z = .3f + .7f * azar(i + 7); var a = (azar(i) * w - o.v * 26f * z) % w; if (a < 0f) a += w; p.bola(c, a, azar(i + 90) * g.H, .5f + z, con(-1, e * z * (.45f + .4f * sin(o.v * 5f + i)))) }
    }
    private fun en(a: Float, r: Float, ac: Float, la: Float, cx: Float, cy: Float) { val u = cos(a) * r; val v = sin(a) * r * ac; x = cx + u * cos(la) - v * sin(la); y = cy + u * sin(la) + v * cos(la) }
    private fun tono(u: Float): Int = if (u < .5f) entre(0xFFFFD76B.toInt(), 0xFFFF5C8A.toInt(), u * 2) else entre(0xFFFF5C8A.toInt(), 0xFFA98BFF.toInt(), u * 2 - 1f)
    /** El anillo que va dejando Nova: la mitad de delante o la de detrás ([negro]: su sombra en el planeta). */
    private fun arco(c: Canvas, delante: Boolean, negro: Boolean = false) {
        val da = o.hasta - o.desde; if (o.anillo <= 0f || da <= 0f) return
        val r = o.Ro; val an = o.Rp / 112f * 24f * (if (negro) 1.9f else 1f); val n = 100; var m = 0; var c0 = 0
        fun punta(i: Int) { p.bola(c, p.xs[i], p.ys[i], an / 2, p.cs[i]) }
        for (i in 0..n) {
            val a = o.hasta - da * (1f - i / n.toFloat()); val f = sin(a); val si = if (delante) f >= -.03f else f <= .03f
            if (si) { en(a, r, o.ac, o.la, o.px, o.py); p.xs[m] = x; p.ys[m] = y; p.cs[m] = if (negro) 0xFF0A0614.toInt() else tono((x - o.px + r) / (2 * r)); m++; c0 = m }
            if (m > 0 && (!si || i == n)) { if (m > 1) p.cinta(c, m, false, an, an / 2 + 1f, .5f); punta(0); punta(m - 1) }; if (!si) m = 0
        }
    }
    private fun redondo(c: Canvas, s: Shader, al: Float) { val r = o.Rp; val f = p.lleno; c.save(); c.scale(r, r); f.shader = s; f.color = -1; f.alpha = (255 * al).toInt(); c.drawCircle(0f, 0f, 1f, f); f.shader = null; c.restore() }
    private val suPiel = { c: Canvas, al: Float -> redondo(c, piel, al) }; private val suSombra = { c: Canvas, al: Float -> redondo(c, sombra, al) }; private val suLuz = { c: Canvas, al: Float -> p.brillo(c, 0f, 0f, o.Rp * 2.6f, 0xFFFF5C8A.toInt(), al) }
    override fun prepara() { val r = o.Rp; p.guarda("luz", o.px, o.py, r * 2.6f, r * 2.6f, suLuz); p.guarda("piel", o.px, o.py, r + 1f, r + 1f, suPiel); p.guarda("sombra", o.px, o.py, r + 1f, r + 1f, suSombra) }
    private fun planeta(c: Canvas) {
        val k = o.planeta; if (k <= .01f || o.planetaVe <= 0f) return
        val r = o.Rp; val ve = o.planetaVe; p.estampa(c, "luz", o.px, o.py, r * 2.6f, r * 2.6f, .3f * ve * min(1f, k), 1f, suLuz); val f = p.lleno
        p.estampa(c, "piel", o.px, o.py, r + 1f, r + 1f, ve, k, suPiel)
        val t = p.traza; t.rewind(); t.addCircle(0f, 0f, 1f, Path.Direction.CW); c.save(); c.translate(o.px, o.py); c.scale(k * r, k * r); c.clipPath(t); c.rotate(-24f)
        for (i in 0..4) { val m = sin(o.v * 2.2f + i * 1.7f) * .12f; val h = .07f + .04f * azar(i); val b = -.72f + i * .36f; f.color = if (i % 2 == 1) con(-1, .13f * o.planetaVe) else con(0x500A5A, .16f * o.planetaVe); c.drawOval(m - 1.3f, b - h, m + 1.3f, b + h, f) }
        c.restore(); p.estampa(c, "sombra", o.px, o.py, r + 1f, r + 1f, ve, k, suSombra)
        if (o.anillo > 0f && o.hasta > o.desde) { c.save(); t.rewind(); t.addCircle(o.px, o.py, r * k, Path.Direction.CW); c.clipPath(t); arco(c, true, true); c.restore() }
    }
    override fun detras(c: Canvas) {
        estrellas(c); if (o.t < o.tP) { arco(c, false); if (!o.lejos) { planeta(c); arco(c, true) } }
        // su nombre, debajo
        if (o.v > .5f && o.t < o.tP + .3f) { val fg = entre(0xFFF7F2FF.toInt(), p.col.fg, o.luz * o.luz); for (i in 0 until l.n) { o.suNombre(i, q); if (q.alfa <= 0f) continue; val u = l.centro(i) / l.ancho; pt.color = con(if (u < .52f) entre(fg, p.col.a, (u - .06f) / .46f) else entre(p.col.a, p.col.b, (u - .52f) / .48f), q.alfa); l.pinta(c, i, q.dx, q.dy, p.g.df, q.sx, q.sy, 0f, pt) } }
        if (o.caida0 < -.08f) cae(c)
    }
    override fun medio(c: Canvas) { if (o.caida0 >= -.08f) cae(c) }
    /** El anillo cae, se tumba y es el borde del disco. */
    private fun cae(c: Canvas) {
        if (o.caida > 0f) {
            val t = o.tumba; val r = o.caeR; val ac = mez(o.ac, CO, t); val la = o.la * (1f - t); val an = mez(o.Rp / 112f * 24f, 4f, t); val n = 110
            for (i in 0 until n) { en(i * VUELTA / n, r, ac, la, p.g.cx, o.caeY); p.xs[i] = x; p.ys[i] = y; val u = (x - p.g.cx + r) / (2 * r); p.cs[i] = con(entre(tono(u), entre(p.col.a, p.col.b, u), t), o.caida) }; p.cinta(c, n, true, an, an / 2 + mez(1f, 6f, t), mez(.5f, .22f, t))
        }
    }
    override fun delante(c: Canvas) {
        if (o.lejos && o.t < o.tP) { planeta(c); arco(c, true) }
        // el planeta estalla en gotas de colores
        val s = o.t - o.tP; if (s > 0f && s < .8f) {
            val r = o.Rp
            for (i in 0..29) { val a = i * VUELTA / 30 + azar(i) * .4f; val e = r * .5f + (220f + 330f * azar(i + 4)) * s * (1f - s * .4f); p.bola(c, o.px + cos(a) * e, o.py + sin(a) * e + 420f * s * s, (3f + 7f * azar(i + 8)) * (1f - s / .8f), GOTAS[i % 4]) }
            p.brillo(c, o.px, o.py, r * (1.4f + 3.4f * sale(cl(s / .45f))), 0xFFFF548C.toInt(), .75f * (1f - cl(s / .45f))); p.brillo(c, o.px, o.py, r * (.8f + 1.1f * sale(cl(s / .2f))), -1, .95f * (1f - cl(s / .2f)))
        }
        ondas(c, o.caida0)
    }
    companion object { private val GOTAS = intArrayOf(0xFFFFB35C.toInt(), 0xFFFF4D8D.toInt(), 0xFF7A4DFF.toInt(), 0xFFFFD76B.toInt()) }
}

// ================================================================ 6 · la onda
private class DeOnda(private val o: EnOnda, p: Pinceles) : Escenografia(p) {
    override fun zona(r: RectF) { val g = p.g; r.set(0f, g.cy - 100f, g.W, g.cy + 96f) }
    override fun prepara() = luz(null, 1f)
    private fun luz(c: Canvas?, al: Float) = p.brilloFijo(c, p.g.cx, p.g.cy - 2f, p.g.W * .6f, p.col.a, al, .4f)
    private fun linea(c: Canvas, u: Float, an: Float, halo: Float, hf: Float, al: Float) {
        if (al <= .004f) return
        // (mientras está recta, solo lo que cabe en la pantalla)
        val g = p.g; val recta = o.rosca <= 0f; val m = if (recta) min(o.largo / 2, g.W / 2 + 24f) else o.largo / 2; val n = if (recta) 120 else 220; val cerrada = o.rosca >= 1f && o.largo >= VUELTA * o.Rc * .999f; val x0 = g.cx - g.W / 2; val a = p.col.a; val b = p.col.b
        for (i in 0 until n) { o.en((i / (if (cerrada) n.toFloat() else n - 1f) * 2f - 1f) * m, u); p.xs[i] = o.px; p.ys[i] = o.py; val k = (o.px - x0) / g.W; p.cs[i] = con(if (k < .45f) entre(-1, a, k / .45f) else entre(a, b, (k - .45f) / .55f), al) }; p.cinta(c, n, cerrada, an, halo, hf)
    }
    override fun detras(c: Canvas) { if (o.t < o.tE) onda(c) }
    /** (cerrada y tumbada, ya es el borde del disco) */
    override fun medio(c: Canvas) { if (o.t >= o.tE) onda(c) }
    private fun onda(c: Canvas) {
        if (o.linea <= 0f) return
        val r = o.rosca; val ab = cl(o.largo / (VUELTA * o.Rc)); luz(c, .16f * (1f - r) * ab)
        for (k in 3 downTo 1) linea(c, o.t - k * .05f, 2f, 3f, .3f, .16f * (4 - k) / 3f * (1f - r) * o.linea); linea(c, o.t, 3.4f, 8f, .3f, o.linea)
    }
    override fun delante(c: Canvas) { val s = o.t - o.tE; if (s > 0f && s < .4f) { p.punto(PI1 / 2, o.Rc); p.brillo(c, p.px, p.py, 20f + 130f * sale(s / .4f), -1, .9f * (1f - s / .4f), .5f) }; ondas(c, o.caida0) }
}

// ================================================================ 7 · las barras
private class DeBarras(private val o: EnBarras, p: Pinceles) : Escenografia(p) {
    override fun zona(r: RectF) { val g = p.g; r.set(0f, g.H * .4f, g.W, g.H) }
    private var cuerpo: LinearGradient? = null; private var de: Pintura? = null; private val blanco = LinearGradient(0f, 0f, 0f, 1f, 0xB3FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
    override fun detras(c: Canvas) {
        if (o.t >= 2.1f) return
        val g = p.g; val w = g.W / o.n - 7f; if (de !== p.col) { de = p.col; cuerpo = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(p.col.a, con(p.col.b, .62f), con(p.col.b, .12f)), null, Shader.TileMode.CLAMP) }; val f = p.lleno
        for (i in 0 until o.n) {
            val h = o.alto(i); if (h < 1f) continue
            val x = i * g.W / o.n + 3.5f; val y = g.H - h; val l = o.pisada(i); p.mt.setScale(1f, max(h, g.H * .3f)); p.mt.postTranslate(0f, y); cuerpo!!.setLocalMatrix(p.mt); f.shader = cuerpo; f.color = -1; if (c.isHardwareAccelerated) c.drawRoundRect(x, y, x + w, g.H + 26f, 13f, 13f, f) else aTiras(c, x, y, w, max(h, g.H * .3f))
            if (l > .02f) { p.mt.setScale(1f, 150f); p.mt.postTranslate(0f, y); blanco.setLocalMatrix(p.mt); f.shader = blanco; f.alpha = (255 * l).toInt(); c.drawRoundRect(x, y, x + w, g.H + 26f, 13f, 13f, f) }; f.shader = null
            if (l > .02f) p.brillo(c, x + w / 2, y, 90f, p.col.a, .6f * l); val m = g.H - o.tope(i) - 12f; f.color = con(-1, .85f * cl(h / 60f)); c.drawRoundRect(x, m, x + w, m + 5f, 2.5f, 2.5f, f)
        }
    }
    /** La barra, para el procesador: la punta redonda con su degradado y lo demás a tiras de un color (ya mezclado con el fondo: detrás no hay nada más), que le cuesta diez veces menos. */
    private fun aTiras(c: Canvas, x: Float, y: Float, w: Float, alto: Float) {
        val d = p.d; val f = p.lleno; val g = p.g; var q = ceil((y + 13f) * d).toInt(); val fin = ceil(g.H * d).toInt()
        c.save(); c.clipRect(x - 1f, y - 1f, x + w + 1f, q / d); c.drawRoundRect(x, y, x + w, g.H + 26f, 13f, 13f, f); c.restore(); f.shader = null
        while (q < fin) { f.color = tono(((q + 2) / d - y) / alto); c.drawRect(x, q / d, x + w, (q + 4) / d, f); q += 4 }
    }
    /** Su color a la altura [u] (de 0, arriba, a 1). */
    private fun tono(u: Float): Int { val b = p.col.b; if (u >= .5f) return entre(Estreno.FONDO, b, mez(.62f, .12f, cl(u * 2 - 1f))); val k = cl(u * 2); val al = mez(1f, .62f, k); return entre(Estreno.FONDO, entre(p.col.a, b, .62f * k / al), al) }
    override fun delante(c: Canvas) {
        for (j in 0..2) { val e = o.t - o.cuando[j]; if (e <= 0f || e >= .45f) continue; val i = o.salta[j]; val y = p.g.H - o.alto(i, o.cuando[j]); val u = e / .45f; val r = 24f + 92f * sale(u); for (m in 0..8) p.rayo(c, o.x(i), y, -PI1 * (m + .5f) / 9f, r, r + 16f * (1f - u), con(if (m % 2 == 1) p.col.a else p.col.b, 1f - u), .8f) }
        ondas(c, o.caida0)
    }
}

// ================================================================ 8 · el amanecer
private class DeAmanecer(private val o: EnAmanecer, p: Pinceles, private val z: Letrero) : Escenografia(p) {
    private val S: Int get() = if (p.col.luna) tinta(p.col.h, .7f, .84f) else tinta(p.col.h + 12f, 1f, .66f)
    override fun zona(r: RectF) { val g = p.g; val a = max(g.W * .36f, 1.7f * g.r); r.set(max(0f, g.cx - 1.62f * a), if (p.col.luna) 0f else g.ny - 2.1f * g.r, min(g.W, g.cx + 1.62f * a), g.ny + 1.5f * g.r); if (p.col.luna) { r.left = 0f; r.right = g.W } }
    private val cielo = Path(); private val suelo = Path(); private var de: Croquis? = null
    /** Por dónde se ve el sol (por encima del horizonte y por detrás del disco) y por dónde su reflejo (de ahí para abajo y por delante). */
    private fun recorta() {
        val g = p.g; if (de === g) return; de = g; cielo.rewind(); suelo.rewind(); cielo.moveTo(0f, 0f); cielo.lineTo(g.W, 0f); cielo.lineTo(g.W, g.cy); suelo.moveTo(0f, g.H); suelo.lineTo(g.W, g.H); suelo.lineTo(g.W, g.cy)
        for (i in 0..48) { val a = i * PI1 / 48; p.punto(-a, g.D * .41f); cielo.lineTo(p.px, min(g.cy, p.py)); p.punto(a, g.D * .41f, -8f); suelo.lineTo(p.px, max(g.cy, p.py)) }; cielo.lineTo(0f, g.cy); cielo.close(); suelo.lineTo(0f, g.cy); suelo.close()
    }
    private val vt = FloatArray(14 * 8); private val vc = IntArray(14 * 8); private val ix = ShortArray(14 * 6).also { q -> for (i in 0 until 14) { val a = i * 4; val j = i * 6; q[j] = a.toShort(); q[j + 1] = (a + 1).toShort(); q[j + 2] = (a + 2).toShort(); q[j + 3] = (a + 1).toShort(); q[j + 4] = (a + 3).toShort(); q[j + 5] = (a + 2).toShort() } }; private val mal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    private var disco: LinearGradient? = null; private var discoDe: Pintura? = null
    override fun detras(c: Canvas) {
        val g = p.g; val cx = g.cx; val y = o.solY; val r = o.solR; val ve = o.sol; val s = S; val f = p.lleno; if (ve > .004f) {
            recorta(); c.save(); c.clipPath(cielo); val respira = 1f - .2f * (1f - o.subida) * (.5f - .5f * sin(o.v * 3.4f)); p.brillo(c, cx, y, r * (1.6f + 1.3f * o.subida), s, .55f * ve * tr(o.v, .1f, .7f) * respira)
            if (p.col.luna) for (i in 0..45) p.bola(c, azar(i + 3) * g.W, azar(i + 60) * g.cy * .92f, .6f + 1.1f * azar(i + 9), con(-1, ve * tr(o.v, .02f + azar(i) * .5f, .3f + azar(i) * .5f) * (.35f + .4f * sin(o.v * 4f + i))))
            // los rayos
            if (o.subida > 0f) {
                val c0 = con(s, .26f * ve * o.subida); val c1 = con(s, 0f); val l = r * 1.12f; var j = 0
                for (i in 0 until 14) { val a = i * VUELTA / 14 + o.v * .22f; val m = r * (1.5f + 1.5f * o.subida + .3f * (i % 2)); for (k in 0..3) { val b = a + (if (k == 0) -.05f else if (k == 1) .05f else if (k == 2) -.1f else .1f); val q = if (k < 2) l else m; vt[j * 2] = cx + cos(b) * q; vt[j * 2 + 1] = y + sin(b) * q; vc[j] = if (k < 2) c0 else c1; j++ } }
                if (!c.isHardwareAccelerated || Build.VERSION.SDK_INT >= 29) c.drawVertices(Canvas.VertexMode.TRIANGLES, j * 2, vt, 0, null, 0, vc, 0, ix, 0, ix.size, mal)
                if (discoDe !== p.col) { discoDe = p.col; val h = p.col.h; disco = if (p.col.luna) LinearGradient(0f, -1f, 0f, 1f, tinta(h, .8f, .95f), tinta(h + p.col.dh, .7f, .7f), Shader.TileMode.CLAMP) else LinearGradient(0f, -1f, 0f, 1f, intArrayOf(tinta(h + 22f, 1f, .7f), p.col.a, p.col.b), null, Shader.TileMode.CLAMP) }
                val al = (255 * ve.pow(2.4f)).toInt(); c.save(); c.translate(cx, y); c.scale(r, r); f.shader = disco; f.color = -1; f.alpha = al
                if (p.col.luna) {
                    c.drawCircle(0f, 0f, 1f, f); f.shader = null; val h = p.col.h; val u = ve.pow(2.4f)
                    for (i in 0..5) { val a = CRATER[i * 3]; val b = CRATER[i * 3 + 1]; val q = CRATER[i * 3 + 2]; p.bola(c, a, b, q, con(tinta(h + p.col.dh * .5f, .45f, .62f), .42f * u)); p.bola(c, a + q * .16f, b + q * .16f, q * .82f, con(tinta(h, .8f, .92f), .5f * u)) }
                } else {
                    // (a rayas, como los de antes: cuanto más abajo, más separadas)
                    val t = p.traza; t.rewind(); t.addCircle(0f, 0f, 1f, Path.Direction.CW); c.clipPath(t); var b = -1f; while (b < 1f) { val h = if (b < -.05f) .95f else .135f; c.drawRect(-1f, b, 1f, b + h, f); b += h + (if (b < -.05f) 0f else (1.5f + 7f * (b + .05f)) / r) }
                }
                f.shader = null; c.restore()
            }
            c.restore()
            if (o.subida > 0f) {
                c.save(); c.clipPath(suelo); val h = g.H * .26f; f.shader = LinearGradient(0f, g.cy, 0f, g.cy + h, con(s, .2f * ve * o.subida), con(s, 0f), Shader.TileMode.CLAMP); f.color = -1; c.drawRect(0f, g.cy, g.W, g.cy + h, f); f.shader = null
                for (i in 0..33) { val k = ve * o.subida * .6f * max(0f, sin(o.v * 5f + i * 2.1f)); val v = azar(i + 31); val l = (10f + 46f * azar(i + 12)) * (.5f + v); val x = cx + (azar(i + 70) - .5f) * g.W * (.55f + .6f * v) + sin(o.v * 2.4f + i) * 5f; val b = g.cy + 5f + v * v * g.H * .22f; f.color = con(s, k * (1f - v)); c.drawRoundRect(x - l / 2, b, x + l / 2, b + 1.6f + v, 1f, 1f, f) }
                c.restore()
            }
        }
        // Nova dormida, a oscuras, mientras llega ella
        val b = o.bulto; val n = dormida; if (b > 0f && n != null && p.conNova) { val m = 2.05f * g.r; val y0 = g.ny + 5f + o.respira; p.rf.set(cx - m, y0 - m, cx + m, y0 + m); foto.alpha = (255 * b).toInt(); c.drawBitmap(n, null, p.rf, foto) }
    }
    private val foto = Paint(Paint.FILTER_BITMAP_FLAG)
    override fun delante(c: Canvas) {
        // las zetas
        val g = p.g; val s = 1f - tr(o.t, .95f, 1.12f); if (s <= 0f || o.v <= .05f) return
        for (i in 0..2) { val u = ((o.v - .05f) / .95f + i / 3f) % 1f; val f = p.lleno; f.shader = null; f.color = con(0xBECDFF, s * .85f * sin(PI1 * u) * tr(o.v, .05f, .4f)); val t = 12f + 13f * u; z.pinta(c, 0, g.cx + g.r * (.75f + .55f * u) + sin(u * 7f) * 5f + t * .35f, g.ny - g.r * (.75f + .95f * u) - t * .3f, t, 1f, 1f, 9.2f, f) }
    }
    companion object {
        private val CRATER = floatArrayOf(-.42f, -.36f, .2f, .3f, -.52f, .12f, .5f, .1f, .17f, -.12f, .3f, .13f, -.62f, .2f, .1f, .12f, -.1f, .07f)
        /** Ella dormida, a oscuras (4,1 veces su radio de lado). */
        @Volatile var dormida: Bitmap? = null
    }
}
/** La imagen de Nova dormida que se ve mientras llega ella (la carga la entrada). */
internal fun ponDormida(b: Bitmap?) { DeAmanecer.dormida = b }
