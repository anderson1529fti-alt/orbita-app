package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 6.2 · Lo que flota en el fondo: partículas que suben despacio, con su brillo, y tres ondas suaves encima de [floor] (px desde
 * arriba; sin él, abajo del todo). Con música, las partículas van más deprisa y brillan con el bombo, y las ondas crecen con lo
 * fuerte que suena.
 *
 * Con «Animaciones: intensas» está siempre, en todas las pantallas. 9.0 · En la Inicio nueva ([conMusica]) sale también con las
 * normales, más ligero: aparece cuando empieza a sonar algo y se va al parar.
 */
@Composable
internal fun Ambiente(c1: Color, c2: Color, modifier: Modifier = Modifier, floor: (() -> Float)? = null, debajo: Boolean = false, conMusica: Boolean = false) {
    val todo = Uso.intense; val va = todo || (conMusica && Mov.nivel() == 2 && Luces.on() && Bar.playing)
    val ve = animateFloatAsState(if (va) 1f else 0f, tween(if (va) 1400 else 700), label = "ambiente")
    val hay by remember { derivedStateOf { ve.value > .004f } }
    if (!va && !hay) return
    val f = remember(todo) { Flota(if (todo) 44 else 26) }; val cuadro = remember { mutableLongStateOf(0L) }
    LaunchedEffect(f) {
        var last = 0L
        while (true) {
            // (8.4 beta 15 · [debajo]: las del fondo, quietas mientras una ventana lo tapa todo)
            if (debajo && Tapa.on) { last = 0L; kotlinx.coroutines.delay(300); continue }
            withFrameNanos { ns ->
                if (!Cuadros.toca(ns)) return@withFrameNanos
                val ms = ns / 1_000_000L; val dt = if (last == 0L) .016f else min(.05f, (ms - last) / 1000f); last = ms
                Luces.step(ms, Bar.playing && Player.mode == 0); f.avanza(dt, Luces.k, Luces.l, Luces.slow); cuadro.longValue = ms
            }
        }
    }
    // (en su capa: si no, en cada fotograma habría que repasar todo lo que tiene alrededor)
    Canvas(modifier.fillMaxSize().graphicsLayer { }) {
        cuadro.longValue; val h = size.height
        drawIntoCanvas { f.pinta(it.nativeCanvas, size.width, h, (floor?.invoke() ?: h).coerceIn(h * .3f, h), density, c1.toArgb(), c2.toArgb(), ve.value) }
    }
}

/** Las partículas y las ondas: dónde está cada una y cómo se pintan (con lo que se repite ya hecho: un brillo y tres degradados). */
private class Flota(n: Int) {
    private val az = java.util.Random(7)
    private val x = FloatArray(n) { az.nextFloat() }; private val y = FloatArray(n) { az.nextFloat() }; private val r = FloatArray(n) { .8f + az.nextFloat() * 2.2f }; private val v = FloatArray(n) { .010f + az.nextFloat() * .028f }
    private val fase = FloatArray(n) { az.nextFloat() * 6.28f }; private val titila = FloatArray(n) { .4f + az.nextFloat() * 1.4f }; private val dos = BooleanArray(n) { az.nextBoolean() }
    private var t = 0f; private var k = 0f; private var l = 0f; private var lenta = 0f

    fun avanza(dt: Float, k: Float, l: Float, lenta: Float) {
        this.k = k; this.l = l; this.lenta = lenta; t += dt * (.6f + .8f * lenta); val va = 1f + 1.6f * l + 2.2f * k
        for (i in x.indices) { y[i] -= v[i] * dt * va; x[i] += sin(fase[i] + t * .7f) * .054f * dt; if (y[i] < -.04f) { y[i] = 1.04f; x[i] = az.nextFloat() } }
    }

    private val pr = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG); private val pf = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ondas = Malla(2048); private val rf = RectF()
    private val brillo: Bitmap by lazy { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { b -> android.graphics.Canvas(b).drawCircle(32f, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(32f, 32f, 32f, -1, 0xFFFFFF, Shader.TileMode.CLAMP) }) } }
    private var yy = FloatArray(0); private var de1 = 0; private var de2 = 0; private var tinte1: PorterDuffColorFilter? = null; private var tinte2: PorterDuffColorFilter? = null

    fun pinta(c: android.graphics.Canvas, w: Float, h: Float, suelo: Float, d: Float, c1: Int, c2: Int, ve: Float) {
        if (c1 != de1 || c2 != de2 || tinte1 == null) { de1 = c1; de2 = c2; tinte1 = PorterDuffColorFilter(c1, PorterDuff.Mode.SRC_IN); tinte2 = PorterDuffColorFilter(c2, PorterDuff.Mode.SRC_IN) }
        // las ondas: tres, encima del suelo, cada una a su paso (9.0 · de triángulos: como trazos, las dibujaba el procesador en cada fotograma)
        val gordo = max(1f, 1.4f * d); val salto = 6f * d; val n = ceil(w / salto).toInt() + 1; if (yy.size <= n) yy = FloatArray(n + 1); ondas.vacia()
        for (i in 0 until 3) {
            val base = suelo - (34f + i * 30f) * d; val amp = (7f + i * 3f + 26f * lenta + 12f * k) * d; val largo = w * (.85f + i * .38f); val ph = t * (.9f - i * .22f) * (if (i % 2 == 0) 1f else -1f) + i * 1.7f
            val col = (if (i % 2 == 0) c1 else c2) and 0xFFFFFF; for (j in 0..n) yy[j] = base + amp * sin(ph + (j - .5f) * salto / largo * 2f * PI.toFloat())
            ondas.empieza(); for (j in 0..n) ondas.sigue((j - .5f) * salto, yy[j], gordo, col); ondas.falda(suelo, (56f + i * 30f) * d, col, ((.10f + .06f * l) * ve * 255).roundToInt())
            val raya = (((.22f + .2f * l) * ve * 255).roundToInt() shl 24) or col; ondas.empieza(); for (j in 0..n) ondas.sigue((j - .5f) * salto, yy[j], gordo, raya); ondas.acaba()
        }
        c.malla(ondas)
        // las partículas: su brillo, el color y un punto blanco
        for (i in x.indices) {
            val a = (.16f + .34f * (.5f + .5f * sin(fase[i] + t * titila[i] * 2f)) + .4f * k).coerceIn(0f, .9f) * ve; val q = r[i] * d * (1f + .5f * k); val px = x[i] * w; val py = y[i] * h; val g = q * 4.5f
            pr.colorFilter = if (dos[i]) tinte2 else tinte1; pr.alpha = (a * .45f * 255).roundToInt(); rf.set(px - g, py - g, px + g, py + g); c.drawBitmap(brillo, null, rf, pr)
            pf.color = -1; pf.alpha = (a * .85f * 255).roundToInt(); c.drawCircle(px, py, q * .6f, pf); pf.color = if (dos[i]) c2 else c1; pf.alpha = (a * 255).roundToInt(); c.drawCircle(px, py, q, pf)
        }
    }
}
