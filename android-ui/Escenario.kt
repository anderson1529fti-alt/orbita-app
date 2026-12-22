package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.delay
import kotlin.math.PI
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

/**
 * 9.0 · El escenario del karaoke: una tarima redonda con bombillas que corren con la música, dos focos, polvo en la luz, el
 * micrófono y, cuando cantas, el público con sus luces y el confeti. Nova está encima (la dibuja [NovaMascota]) y la letra va
 * detrás del micrófono ([Muro]).
 *
 * Es el mismo al elegir canción y al cantarla: [m] va de 0 a 1 y todo pasa de un sitio a otro sin cortes. La tarima se dibuja
 * siempre igual, solo cambia de tamaño (así lo que no se mueve se pinta una vez en una imagen); el haz de los focos y los
 * brillos son blancos y se tiñen con el color de la canción. Todo en dp, con el 0 debajo de la barra de estado.
 */
private const val COS = .3907f
private const val SEN = .9205f
private const val LEJOS = 1100f
private const val PI2 = 6.2831855f

private fun tr(t: Float, a: Float, b: Float): Float = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun mez(a: Float, b: Float, v: Float): Float = a + (b - a) * v
private fun sale(v: Float): Float { val u = 1 - v.coerceIn(0f, 1f); return 1 - u * u * u }
private fun sua(v: Float): Float = v * v * (3 - 2 * v)
private fun azar(n: Int): Float { val s = sin(n * 127.1 + 11.7) * 43758.5453; return (s - floor(s)).toFloat() }
private val AZ = FloatArray(64) { azar(it) }
private fun tinte(c: Color) = PorterDuffColorFilter(c.toArgb(), PorterDuff.Mode.SRC_IN)
private val SUMA = PorterDuffXfermode(PorterDuff.Mode.ADD)

/** Un punto de la tarima desde su centro (dp, con la tarima pequeña): hacia dónde, a qué distancia y a qué altura. Devuelve x, y y cuánto lo agranda la cercanía. */
private fun punto(a: Float, r: Float, z: Float): FloatArray { val q = sin(a) * r; val w = LEJOS / (LEJOS - (q * SEN + z * COS)); return floatArrayOf(cos(a) * r * w, (q * COS - z * SEN) * w, w) }

/** Las luces, en blanco (se tiñen al dibujarlas): el haz de un foco y una mota de brillo. */
private object Luz {
    val haz: Bitmap by lazy {
        val w = 128; val h = 192; val px = IntArray(w * h)
        for (j in 0 until h) for (i in 0 until w) {
            val v = j / 191f; val u = (i - 63.5f) / 63.5f / (.07f + .93f * v)
            val a = if (abs(u) >= 1f) 0f else (1 - u * u).pow(1.7f) * (if (v < .7f) 1 - .5f * v / .7f else .5f * (1 - v) / .3f) * (.86f + .09f * sin(u * 17 + 1) + .05f * sin(u * 41))
            px[j * w + i] = ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or 0xFFFFFF
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
    }
    val mota: Bitmap by lazy { Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888).also { b -> android.graphics.Canvas(b).drawCircle(28f, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(28f, 28f, 28f, intArrayOf(-1, 0x5CFFFFFF, 0xFFFFFF), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) }) } }
    /** (de radio 100: se agranda y se aplasta con el lienzo) */
    val brillo: RadialGradient by lazy { RadialGradient(0f, 0f, 100f, intArrayOf(-1, 0x5CFFFFFF, 0xFFFFFF), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP) }
    val sala: RadialGradient by lazy { RadialGradient(0f, 0f, 100f, intArrayOf(-1, 0x80FFFFFF.toInt(), 0x30FFFFFF, 0xFFFFFF), floatArrayOf(0f, .5f, .8f, 1f), Shader.TileMode.CLAMP) }
    val gira: SweepGradient by lazy { SweepGradient(0f, 0f, intArrayOf(0xFFFFFF, -1, 0xFFFFFF, 0xFFFFFF, -1, 0xFFFFFF, 0xFFFFFF), floatArrayOf(0f, .09f, .18f, .5f, .59f, .68f, 1f)) }
}

internal class Escena(private val d: Float) {
    var pl = Planta(393f, 790f); private set
    /** Lo que hay por encima (la barra de estado) y por debajo (los gestos o los botones del móvil) de lo que se usa. */
    private var arriba = 0f; private var abajo = 0f
    /** Lo que se sale el dibujo por los lados (con el móvil tumbado, lo que tapan la cámara y los botones). */
    private var lados = 0f
    /** 0, eligiendo canción; 1, cantándola. */
    var m = 0f
    /** Segundos desde que se entra (los focos, Nova que cae, el micro) y desde que se acaba de cantar. */
    var tE = 0f; var tF = 0f; var fin = false
    /** Los golpes de la música que van, lo que ha girado el disco, el golpe (de 0 a 1), la emoción del público y cuánto se le ve. */
    var paso = 0.0; var giro = 0f; var golpe = 0f; var emo = 0f; var pub = 0f
    /** Lo que se te oye por el micrófono (de 0 a 1): el del escenario se enciende contigo. */
    var voz = 0f; private var onda = 0f
    /** El color de la canción (el tono, que va hasta [aTono] por el camino corto) y lo que se aparta el segundo. */
    var kh = Float.NaN; var kd = -45f; var aTono = 28f; var aSegundo = -45f
    var id = ""; private var antId = ""; private var cambio = 1f
    /** El fotograma: lo que se dibuja lo lee, y se rehace solo eso. */
    val cuadro = mutableLongStateOf(0L); var ant = 0L
    private var t = 0.0; private var luz = 0f; private var l1 = 0f; private var l2 = 0f

    fun mide(p: Planta, arr: Float, aba: Float, lad: Float) { arriba = arr; abajo = aba; lados = lad; if (p.W == pl.W && p.H == pl.H && p.ancha == pl.ancha && tapas != null) return; pl = p; prepara() }
    val cy: Float get() = mez(pl.y0, pl.y1, m)
    val radio: Float get() = mez(pl.ra0, pl.ra1, m)
    /** Lo grande que está la tarima, si pequeña es 1. */
    val s: Float get() = radio / pl.ra0
    fun a(l: Float = .64f, al: Float = 1f): Color = hsl(kh, .96f, l, al)
    fun b(l: Float = .66f, al: Float = 1f): Color = hsl(kh + kd, .92f, l, al)

    // ---------------------------------------------------------------- el tiempo
    /**
     * Un fotograma de [dt] segundos. [actua]: cantando (o a punto); [corre]: la música suena; [real]: el golpe de lo que suena,
     * de 0 a 1 (-1: no se sabe); [porMinuto]: su ritmo (0: no se sabe); [oscura]: lo que se atenúan los focos.
     */
    fun avanza(dt: Float, actua: Boolean, corre: Boolean, real: Float, porMinuto: Float, oscura: Float = 1f, emocion: Float = 0f) {
        val lv = Mov.nivel(); t += dt; tE += dt; onda = (onda + dt * .85f) % 1f; if (fin) tF += dt else tF = 0f; if (lv == 0) tE = max(tE, 9f)
        val am = if (actua) 1f else 0f; m += (am - m) * min(1f, dt * 6.5f); if (abs(am - m) < .002f || lv == 0) m = am
        if (kh.isNaN() || lv == 0) { kh = aTono; kd = aSegundo } else { kh += (((aTono - kh + 540f) % 360f + 360f) % 360f - 180f) * min(1f, dt * 5); kd += (aSegundo - kd) * min(1f, dt * 5) }
        if (cambio < 1f) cambio = min(1f, cambio + dt / .42f)
        if (corre && lv > 0) {
            var q = if (porMinuto in 40f..240f) porMinuto / 60f else 1.75f; while (q > 2.6f) q /= 2; while (q < 1.15f) q *= 2
            val antes = golpe; paso += dt * q; giro = (giro + dt * 60) % 360f
            // (con el golpe de verdad, las bombillas y el público se van poniendo a su compás)
            if (real >= 0f) { if (real > .9f && antes <= .9f) paso += (Math.round(paso) - paso) * .25; golpe = real } else golpe = late(paso)
        } else golpe += (0f - golpe) * min(1f, dt * 6)
        pub += (am - pub) * min(1f, dt * 5); if (!actua && pub < .01f) pub = 0f
        emo += ((if (actua) emocion else 0f) - emo) * min(1f, dt * 2.2f)
        // los focos: se encienden uno detrás de otro, con su parpadeo
        fun enc(q: Float): Float { val u = tE - q; return if (u < 0f) 0f else if (u < .06f) u / .06f else if (u < .14f) .4f else min(1f, .4f + (u - .14f) * 6) }
        l1 = enc(.12f) * oscura; l2 = enc(.42f) * oscura; luz = (l1 + l2) / 2
        for (c in confeti) c.mueve(dt); if (confeti.isNotEmpty()) confeti.removeAll { it.y > pl.H + abajo + 20 }
    }
    private fun late(p: Double): Float { val f = (p - floor(p)).toFloat(); return if (f < .1f) f * 10 else exp(-(f - .1f) * 5) }
    /** Otra canción al disco del escenario. */
    fun pon(id: String, tono: Float, segundo: Float) { if (id != this.id) { antId = this.id; this.id = id; cambio = if (antId.isEmpty() || Mov.nivel() == 0) 1f else 0f }; aTono = tono; aSegundo = segundo; if (kh.isNaN()) { kh = tono; kd = segundo } }
    /** Si algo se mueve aunque no suene nada. */
    val viva: Boolean get() = Mov.nivel() > 0

    // ---------------------------------------------------------------- lo que se pinta una vez
    private var tapas: Bitmap? = null; private var tapasX = 0f; private var tapasY = 0f; private var tapasE = 1f
    private var canto1 = Path(); private var canto2 = Path()
    private var bomb1 = Array(0) { FloatArray(3) }; private var bomb2 = Array(0) { FloatArray(3) }
    private var micro: Bitmap? = null
    private val gotas = arrayOfNulls<Bitmap>(4)
    private fun prepara() {
        val R = pl.ra0; val R2 = R * 1.17f
        tapasE = d * max(1f, pl.k); tapasX = R2 * 1.04f; tapasY = -punto(-PI.toFloat() / 2, R2, -13f)[1] + 3
        val alto = max(punto(PI.toFloat() / 2, R2, -13f)[1], 1f) + 3 + tapasY
        val b = Bitmap.createBitmap(ceil(tapasX * 2 * tapasE).toInt(), ceil(alto * tapasE).toInt(), Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); c.scale(tapasE, tapasE); c.translate(tapasX, tapasY)
        fun tapa(r: Float, z: Float) { val q = Path(); for (i in 0 until 96) { val v = punto(i / 96f * PI2, r, z); if (i == 0) q.moveTo(v[0], v[1]) else q.lineTo(v[0], v[1]) }; q.close(); c.drawPath(q, p) }
        p.color = 0xFF171127.toInt(); tapa(R2, -13f)
        p.shader = RadialGradient(0f, 0f, R, 0xFF2A2140.toInt(), 0xFF0C0915.toInt(), Shader.TileMode.CLAMP); tapa(R, 0f); p.shader = null
        c.save(); c.scale(1f, COS); p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; p.color = 0x14FFFFFF; for (i in 0 until 6) c.drawCircle(0f, 0f, R * (.5f + i * .078f), p); c.restore()
        tapas = b
        fun tira(r: Float, z0: Float, z1: Float): Path { val q = Path(); for (i in 0..40) { val v = punto(i / 40f * PI.toFloat(), r, z0); if (i == 0) q.moveTo(v[0], v[1]) else q.lineTo(v[0], v[1]) }; for (i in 40 downTo 0) { val v = punto(i / 40f * PI.toFloat(), r, z1); q.lineTo(v[0], v[1]) }; q.close(); return q }
        canto1 = tira(R2, -13f, -27f); canto2 = tira(R, 0f, -14f); cantoDe = ""
        bomb1 = Array(19) { punto((it + .5f) / 19 * PI.toFloat(), R, -7f) }; bomb2 = Array(23) { punto((it + .5f) / 23 * PI.toFloat(), R2, -20f) }
        micro = pintaMicro(ceil(pl.r1 * 1.02f * d * max(1f, 1 / pl.k)).toInt().coerceIn(24, 512))
        for (f in 0..1) for (q in 0..1) gotas[f * 2 + q] = pintaGota(if (f == 1) 25f else 32f, f == 1, q == 1)
    }
    /** Alguien del público, de espaldas: su cuerpo o ([borde]) la luz del escenario en su contorno, en blanco. */
    private fun pintaGota(r: Float, detras: Boolean, borde: Boolean): Bitmap {
        val an = r * 1.12f; val b = Bitmap.createBitmap(ceil(an * 2 * d).toInt(), ceil(r * 2.26f * d).toInt(), Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.scale(d, d); c.translate(an, r * 1.23f)
        val q = Path().apply { moveTo(0f, -r * 1.2f); cubicTo(r * .7f, -r * 1.16f, r * 1.06f, -r * .35f, r * 1.02f, r); lineTo(-r * 1.02f, r); cubicTo(-r * 1.06f, -r * .35f, -r * .7f, -r * 1.16f, 0f, -r * 1.2f); close() }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (borde) { p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.shader = LinearGradient(0f, -r * 1.2f, 0f, r * .4f, ((if (detras) 191 else 128) shl 24) or 0xFFFFFF, 0xFFFFFF, Shader.TileMode.CLAMP) } else p.color = if (detras) 0xFF120C20.toInt() else 0xFF0A0613.toInt()
        c.drawPath(q, p); return b
    }
    /** El micrófono de los de antes (de 70 × 130), con su pie. */
    private fun pintaMicro(px: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px * 130 / 70, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val k = px / 70f; c.scale(k, k); val p = Paint(Paint.ANTI_ALIAS_FLAG); val f = RectF()
        fun plata(a: Float, z: Float) { p.shader = LinearGradient(a, 0f, z, 0f, intArrayOf(0xFF6F6A86.toInt(), 0xFFF4F2FF.toInt(), 0xFFA7A2BD.toInt(), 0xFFE9E6F6.toInt(), 0xFF5A5570.toInt()), floatArrayOf(0f, .22f, .48f, .78f, 1f), Shader.TileMode.CLAMP) }
        fun oro(a: Float, z: Float) { p.shader = LinearGradient(a, 0f, z, 0f, intArrayOf(0xFF8A5B16.toInt(), 0xFFFFE29A.toInt(), 0xFFD79A3A.toInt(), 0xFF7A4D10.toInt()), floatArrayOf(0f, .3f, .6f, 1f), Shader.TileMode.CLAMP) }
        plata(32.5f, 37.5f); c.drawRect(32.5f, 76f, 37.5f, 116f, p); p.shader = null; p.color = 0xFF35304A.toInt(); f.set(15f, 113.5f, 55f, 127.5f); c.drawOval(f, p); p.color = -1
        plata(15f, 55f); f.set(15f, 111f, 55f, 125f); c.drawOval(f, p)
        oro(27f, 43f); c.drawPath(Path().apply { moveTo(27f, 66f); lineTo(43f, 66f); lineTo(40f, 80f); lineTo(30f, 80f); close() }, p)
        plata(13f, 57f); f.set(13f, 6f, 57f, 68f); c.drawRoundRect(f, 21f, 21f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 3.2f; p.color = 0xFF2A2540.toInt()
        for (l in arrayOf(floatArrayOf(20.5f, 20f, 54f), floatArrayOf(27.5f, 12f, 60f), floatArrayOf(35f, 10f, 62f), floatArrayOf(42.5f, 12f, 60f), floatArrayOf(49.5f, 20f, 54f))) c.drawLine(l[0], l[1], l[0], l[2], p)
        p.style = Paint.Style.FILL; p.color = -1; oro(11.5f, 58.5f); f.set(11.5f, 32f, 58.5f, 41f); c.drawRoundRect(f, 4.5f, 4.5f, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.4f; p.color = 0xE6FFFFFF.toInt(); c.drawPath(Path().apply { moveTo(19f, 15f); cubicTo(22f, 11f, 26f, 9f, 30f, 8.5f) }, p)
        return b
    }

    // ---------------------------------------------------------------- los colores de la canción
    private var tintaDe = 999f; private var tintaD = 999f
    private var fa76 = tinte(Color.White); private var fb76 = fa76; private var fa = fa76; private var fb = fa76
    private var pa = -1; private var pb = -1
    private val bombi = IntArray(25)
    private var cantoDe = ""; private var cg1: LinearGradient? = null; private var cg2: LinearGradient? = null
    private var reflejoDe = 0; private var fn = fa76
    private fun tine() {
        if (abs(tintaDe - kh) < .7f && abs(tintaD - kd) < .7f) return
        tintaDe = kh; tintaD = kd; fa76 = tinte(a(.76f)); fb76 = tinte(b(.76f)); fa = tinte(a()); fb = tinte(b()); pa = a(.8f).toArgb(); pb = b(.8f).toArgb()
        for (i in bombi.indices) { val v = i / (bombi.size - 1f); bombi[i] = hsl(kh + 8, .3f + .6f * (1 - v), .22f + .74f * v).toArgb() }
    }

    // ---------------------------------------------------------------- detrás de Nova
    private val pf = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); private val pi = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val pl2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rf = RectF(); private var et: Etiquetas? = null
    private fun brillo(c: android.graphics.Canvas, x: Float, y: Float, rx: Float, ry: Float, f: PorterDuffColorFilter, al: Float, sala: Boolean = false) {
        if (al <= .004f || rx <= 0f) return
        c.save(); c.translate(x, y); c.scale(rx / 100, ry / 100); pf.shader = if (sala) Luz.sala else Luz.brillo; pf.colorFilter = f; pf.alpha = (al * 255).roundToInt().coerceIn(0, 255); c.drawCircle(0f, 0f, 100f, pf); c.restore()
        pf.shader = null; pf.colorFilter = null; pf.alpha = 255
    }
    private fun mota(c: android.graphics.Canvas, x: Float, y: Float, r: Float, f: PorterDuffColorFilter, al: Float) { if (al <= .004f) return; pi.colorFilter = f; pi.alpha = (al * 255).roundToInt().coerceIn(0, 255); rf.set(x - r, y - r, x + r, y + r); c.drawBitmap(Luz.mota, null, rf, pi) }
    /** Un brillo del color de la canción (para lo que se dibuja en la pared). */
    fun destello(c: android.graphics.Canvas, x: Float, y: Float, r: Float, al: Float) { mota(c, x, y, r, fa76, al); pi.colorFilter = null; pi.alpha = 255 }
    private fun cono(c: android.graphics.Canvas, x0: Float, y0: Float, x1: Float, y1: Float, an: Float, f: PorterDuffColorFilter, al: Float) {
        if (al <= .005f) return
        val l = hypot(x1 - x0, y1 - y0); c.save(); c.translate(x0, y0); c.rotate((kotlin.math.atan2(y1 - y0, x1 - x0) * 57.29578f) - 90f)
        pi.colorFilter = f; pi.alpha = (min(1f, al) * 255).roundToInt(); rf.set(-an, 0f, an, l); c.drawBitmap(Luz.haz, null, rf, pi); c.restore()
    }

    /** La sala, los focos y la tarima. */
    fun fondo(c: android.graphics.Canvas, etiquetas: Etiquetas) {
        et = etiquetas; tine(); val W = pl.W; val H = pl.H; val cx = pl.cx; val es = pl.esc; val y = cy; val R = radio
        // la luz de la sala, del color de la canción, en las esquinas de arriba; al cantar se apaga casi del todo
        val mov = if (viva) sin(t * .121).toFloat() else 0f; val sala = 1 - .62f * m; val al = if (pl.ancha) 1.7f else 1f
        brillo(c, W * (.10f + .05f * mov), H * (-.01f + .03f * mov), W * .885f, H * .4f * al, fa, .36f * sala, true); brillo(c, W * (1.055f - .05f * mov), H * (.217f + .02f * mov), W * .708f, H * .472f * al, fb, .24f * sala, true)
        if (m > 0f) { pf.color = ((.45f * m * 255).roundToInt() shl 24) or 0x040209; c.drawRect(-lados, -arriba, W + lados, H + abajo, pf); pf.color = -1 }
        // los focos: se balancean despacio y dan un latido; si cantas muy bien, salen otros dos del suelo
        pi.xfermode = SUMA
        val bal = sin(t / 1.7).toFloat() * es * .05f; val f = .6f + .22f * golpe
        cono(c, cx - es * .48f, -30f, cx + bal, y + 14, R * 1.02f, fa76, f * l1); cono(c, cx + es * .48f, -30f, cx - bal, y + 14, R * 1.02f, fb76, f * l2)
        val fi = sua(if (fin) (tF * 2).coerceIn(0f, 1f) else ((emo - .5f) * 2).coerceIn(0f, 1f))
        if (fi > 0f) for (q in -1..1 step 2) { val an = sin(t / .62 + q).toFloat() * .5f; val x = cx + q * es * .3f; cono(c, x, mez(y, H * .98f, m), x + sin(an) * H * .8f, -40f, 60f, if (q < 0) fb76 else fa76, .45f * fi) }
        // el polvo que se ve en la luz
        if (luz > .01f) for (i in 0 until 26) {
            val u = ((AZ[i] + t / 9 * (.4 + AZ[i + 4])) % 1.0).toFloat(); val x = cx + (AZ[i + 9] - .5f) * es * .8f + sin(t / 1.4 + i).toFloat() * 9; val q = 3 + AZ[i + 2] * 4
            mota(c, x, mez(y + 10, y - pl.S * .78f, u), q, if (i % 2 == 0) fa else fb, .75f * sin(PI * u).toFloat() * luz * (.5f + .5f * sin(t / .42 + i * 2).toFloat()))
        }
        pi.xfermode = null
        c.save(); c.translate(cx, y); c.scale(s, s); tarima(c); c.restore(); pi.colorFilter = null; pi.alpha = 255
    }
    private fun tarima(c: android.graphics.Canvas) {
        val R = pl.ra0; val R2 = R * 1.17f
        brillo(c, 0f, 24f, R * 1.6f, R * 1.6f * .42f, fa, .2f * luz)
        tapas?.let { rf.set(-tapasX, -tapasY, it.width / tapasE - tapasX, it.height / tapasE - tapasY); pi.colorFilter = null; pi.alpha = 255; c.drawBitmap(it, null, rf, pi) }
        val lz = (luz * 10).roundToInt(); val de = "${tintaDe.toInt()} $lz"
        if (cantoDe != de) { cantoDe = de; val o = 0xFF130E20.toInt(); val v = hsl(tintaDe - 40, .26f, .18f + .01f * lz).toArgb(); cg1 = LinearGradient(-R2, 0f, R2, 0f, intArrayOf(o, v, o), null, Shader.TileMode.CLAMP); cg2 = LinearGradient(-R, 0f, R, 0f, intArrayOf(o, v, o), null, Shader.TileMode.CLAMP) }
        pf.shader = cg1; c.drawPath(canto1, pf); pf.shader = cg2; c.drawPath(canto2, pf); pf.shader = null
        // el disco: su brillo que gira y la portada (la nueva se abre desde el centro)
        c.save(); c.scale(1f, COS); c.rotate(giro)
        pf.shader = Luz.gira; pf.colorFilter = fa; pf.alpha = (.3f * luz * 255).roundToInt(); c.drawCircle(0f, 0f, R * .95f, pf); pf.colorFilter = null
        val e = et; if (e != null) {
            val r = R * .4f; val tope = r * d * max(1f, pl.k); val al = ((.35f + .5f * luz) * 255).roundToInt()
            if (cambio < 1f) { pf.shader = e.de(antId, r, tope, false); pf.alpha = al; c.drawCircle(0f, 0f, r, pf) }
            pf.shader = e.de(id, r, tope, false); pf.alpha = al; c.drawCircle(0f, 0f, r * sale(cambio), pf)
        }
        pf.shader = null; pf.alpha = 255; c.restore()
        // la luz de Nova en el suelo y la de los focos
        val n1 = Mascota.reflejo(0xFF3D8CFF.toInt(), 0).first; if (n1 != reflejoDe) { reflejoDe = n1; fn = PorterDuffColorFilter(n1, PorterDuff.Mode.SRC_IN) }
        brillo(c, 0f, 0f, R * .74f, R * .74f * COS, fn, .55f * luz); pf.xfermode = SUMA; brillo(c, 0f, 0f, R * 1.02f, R * 1.02f * COS, fa76, .42f * luz); pf.xfermode = null
        // las bombillas de los bordes, que corren con la música (primero su halo, luego ellas)
        for (v in 0..1) for (q in 0..1) {
            val l = if (q == 0) bomb1 else bomb2; val n = l.size
            for (i in l.indices) {
                val ve = ((tE - 1.02f - abs(i - n / 2f) * .028f - q * .12f) / .08f).coerceIn(0f, 1f); val fa3 = (((i + (if (q == 1) -1 else 1) * paso * 2) % 3 + 3) % 3).toFloat(); val fm = min(fa3, 3 - fa3)
                val corre = .3f + .7f * exp(-fm * fm * 5); val x = ve * mez(corre, 1f, (golpe * .8f + (if (fin) .6f else 0f)).coerceIn(0f, 1f)) * (.35f + .65f * luz); val p = l[i]
                if (v == 0) mota(c, p[0], p[1], 14f, if (q == 1) fb else fa, .8f * x) else { pf.color = bombi[(x * (bombi.size - 1)).roundToInt().coerceIn(0, bombi.size - 1)]; c.drawCircle(p[0], p[1], 2.5f * p[2], pf) }
            }
        }
        pf.color = -1
    }

    // ---------------------------------------------------------------- delante de Nova
    /** Cómo está Nova: cuánto baja (dp, desde su sitio al elegir), cuánto se estira a lo ancho y a lo alto, y si se la ve. */
    fun nova(q: FloatArray) {
        val ent = if (tE < 1.2f) tr(tE, .5f, .86f) else 1f; val g = tE - .86f
        val cae = if (ent < 1f) -(1 - ent * ent) * (cy + pl.nn * .3f + arriba) else 0f
        val ap = if (g > 0f && g < 1.4f) exp(-7 * g) * (.1f * cos(16 * g) - .4f * sin(16 * g)) else if (ent > 0f && ent < 1f) .1f * ent else 0f
        q[0] = cy - pl.y0 + cae; q[1] = s * (1 - ap * .5f); q[2] = s * (1 + ap); q[3] = if (tE < .5f) 0f else 1f
    }
    /** Cuánto se ve lo que va en la pared (la letra). */
    val pared: Float get() = tr(tE, .95f, 1.25f)
    /** El micrófono, el público y el confeti. */
    fun delante(c: android.graphics.Canvas, conMicro: Boolean) {
        tine(); val cx = pl.cx
        val b = micro; val mi = tr(tE, .8f, .95f)
        if (b != null && conMicro && mi > 0f) {
            val aM = pl.r * 1.02f; val al = aM * 130 / 70; c.save()
            c.translate(cx - pl.r * 1.18f * s, cy + (pl.ra0 * .1f - aM * 1.686f + al * .95f) * s + (1 - sale(tr(tE, .8f, 1.15f))) * 90)
            c.rotate(7 + 1.6f * sin(paso * PI).toFloat()); c.scale(s, s)
            if (voz > .01f) { val yc = -al * .665f; mota(c, 0f, yc, al * (.38f + .22f * voz), fa76, .9f * voz); for (i in 0 until 2) { val u = (onda + i * .5f) % 1f; pl2.color = pa; pl2.alpha = (min(1f, u * 5) * (1 - u) * (1 - u) * .55f * voz * 255).roundToInt(); pl2.strokeWidth = 2.6f - 1.6f * u; c.drawCircle(0f, yc, al * (.2f + .2f * u), pl2) }; pl2.alpha = 255 }
            pi.colorFilter = null; pi.alpha = (mi * 255).roundToInt(); rf.set(-aM / 2, -al * .95f, aM / 2, al * .05f); c.drawBitmap(b, null, rf, pi); c.restore(); pi.alpha = 255
        }
        if (pub > 0f) publico(c, pl.W + 2 * lados, pl.H + abajo - max(0f, abajo - 24f) + (if (pl.ancha) 16 else 0))
        for (q in confeti) q.pinta(c, pf); pf.color = -1
    }
    /** El público: gotas de espaldas que botan y mueven sus luces; cuanto mejor cantas, más saltan. */
    private fun publico(c: android.graphics.Canvas, W: Float, base: Float) {
        for (fila in 1 downTo 0) {
            val n = ((if (fila == 1) 8 else 7) * max(1f, W / 430)).roundToInt().coerceAtMost(20); val r = if (fila == 1) 25f else 32f; val y0 = if (fila == 1) 74f else 42f
            for (i in 0 until n) {
                val k = i + fila * 20; val x = (i + .5f + (if (fila == 1) 0f else .02f)) / n * (W + 30) - 15 - lados + (AZ[k] - .5f) * 10; val v = sin((paso + AZ[k + 3] * .5) * PI).toFloat(); val on = v * v
                val y = base - y0 + 34 + (1 - sale(pub)) * 150 - (3 + 17 * emo) * on; val q = r * (.9f + .2f * AZ[k + 6]); val sq = 1 + .1f * on * (1 + emo) - .06f
                if (AZ[k + 11] > .42f) { // (con una luz en la mano)
                    val la = sin(paso * PI + k).toFloat() * .34f; val bx = x + (if (AZ[k] > .5f) 1 else -1) * q * .7f; val by = y - q * .5f; val ex = bx + sin(la) * 34; val ey = by - cos(la) * (26 + 20 * emo); val fx = ex + sin(la) * 17; val fy = ey - cos(la) * 17
                    pl2.color = 0xFF0B0716.toInt(); pl2.strokeWidth = 7f; c.drawLine(bx, by + 8, ex, ey, pl2)
                    val co = if (k % 2 == 1) pb else pa; pl2.color = (71 shl 24) or (co and 0xFFFFFF); pl2.strokeWidth = 9f; c.drawLine(ex, ey, fx, fy, pl2); pl2.color = co; pl2.strokeWidth = 3.4f; c.drawLine(ex, ey, fx, fy, pl2)
                }
                val e = q / r; rf.set(x - r * 1.12f * e, y + q - q * 2.23f * (1.2f * sq + 1) / 2.2f, x + r * 1.12f * e, y + q + q * .03f)
                pi.alpha = 255; pi.colorFilter = null; c.drawBitmap(gotas[fila * 2]!!, null, rf, pi); pi.colorFilter = if (k % 2 == 1) fa else fb; c.drawBitmap(gotas[fila * 2 + 1]!!, null, rf, pi)
            }
        }
        pi.colorFilter = null
    }

    // ---------------------------------------------------------------- el confeti
    private class Papel(var x: Float, var y: Float, var u: Float, var v: Float, var g: Float, val w: Float, val l: Float, val c: Int) {
        fun mueve(dt: Float) { v += 520 * dt; x += u * dt; y += v * dt; u *= 1 - dt * .9f; v *= 1 - dt * 1.5f; g += w * dt }
        fun pinta(c: android.graphics.Canvas, p: Paint) { c.save(); c.translate(x, y); c.rotate(g * 57.29578f); c.scale(1f, cos(g * 2.3f)); p.color = this.c; c.drawRect(-l / 2, -l * .3f, l / 2, l * .3f, p); c.restore() }
    }
    private val confeti = ArrayList<Papel>()
    val conConfeti: Boolean get() = confeti.isNotEmpty()
    fun lanza(n: Int, y: Float = pl.y1 - 60) {
        if (Mov.nivel() == 0) return
        fun q() = Math.random().toFloat()
        val cs = intArrayOf(0xFFFFD45E.toInt(), -1, a().toArgb(), b().toArgb(), 0xFF58C8FF.toInt())
        for (i in 0 until n) confeti.add(Papel(pl.W / 2 + (q() - .5f) * pl.W * .3f, y + q() * 20, (q() - .5f) * pl.W * 1.9f, -340 - q() * 520, q() * 6, (q() - .5f) * 13, 7 + q() * 7, cs[i % 5]))
    }
    fun recoge() { confeti.clear() }
}

// ================================================================ en la pantalla
/**
 * El escenario con Nova, del tamaño de lo que ocupa ([pl], más lo de la barra de estado, lo de abajo del móvil y los [lados]).
 * [cadaCuadro]: lo que se hace en cada fotograma antes de dibujar (como mucho, 72 por segundo; si no se ve, ninguno);
 * [novaViva]: si se la ve a ella (el escenario puede estar quieto y ella, dormida); [muro]: lo que se dibuja en la pared, detrás
 * del micrófono.
 */
@Composable
internal fun Tablado(e: Escena, sk: Skin, pl: Planta, arriba: Float, abajo: Float, modifier: Modifier = Modifier, lados: Float = 0f, visible: () -> Boolean = { true }, novaViva: () -> Boolean = visible, cadaCuadro: (Float) -> Unit, muro: (android.graphics.Canvas) -> Unit = {}) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val conNova = Mascota.on()
    remember(e, pl, arriba, abajo, lados) { e.mide(pl, arriba, abajo, lados); 0 }
    val ve by rememberUpdatedState(visible); val veNova by rememberUpdatedState(novaViva); val hace by rememberUpdatedState(cadaCuadro); val pared by rememberUpdatedState(muro)
    val et = remember(d) { Etiquetas(d, try { ResourcesCompat.getFont(ctx, R.font.unbounded_900) } catch (t: Throwable) { null }, sk.pal.accent.toArgb(), sk.pal.accent2.toArgb()) }
    LaunchedEffect(e) {
        while (true) {
            if (!Nativo.awake || !ve()) { e.ant = 0L; delay(200); continue }
            withFrameNanos { n -> if (e.ant == 0L || n - e.ant >= 11_000_000L) { val dt = if (e.ant == 0L) .016f else min(.05f, (n - e.ant) / 1e9f); e.ant = n; hace(dt); e.cuadro.longValue = n } }
            if (Mov.nivel() == 0) delay(300)
        }
    }
    val q = remember { FloatArray(4) }; val lado = max(pl.nn, pl.n1)
    fun Modifier.pinta(f: (android.graphics.Canvas) -> Unit) = graphicsLayer { }.drawBehind { e.cuadro.longValue; drawIntoCanvas { val c = it.nativeCanvas; c.save(); c.scale(d, d); c.translate(0f, arriba); f(c); c.restore() } }
    Box(modifier.requiredSize(pl.W.dp, (arriba + pl.H + abajo).dp)) {
        Spacer(Modifier.fillMaxSize().pinta { e.fondo(it, et) })
        val sitio = Modifier.offset((pl.cx - lado / 2).dp, (arriba + pl.y0 - lado * .6967f).dp).graphicsLayer {
            e.cuadro.longValue; e.nova(q); val k = pl.nn / lado; transformOrigin = TransformOrigin(.5f, .6967f); translationY = q[0] * d; scaleX = q[1] * k; scaleY = q[2] * k; alpha = q[3]
        }
        if (conNova) NovaMascota(lado.dp, sitio.spot("escenario-nova"), claro = false, activa = { veNova() })
        else Box(sitio.requiredSize(lado.dp), contentAlignment = Alignment.Center) { BigAvatar(sk, lado * .44f) }
        Spacer(Modifier.fillMaxSize().pinta { pared(it); e.delante(it, true) })
    }
}
