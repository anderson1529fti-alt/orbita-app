package __PACKAGE__

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 6.2 · Lo que se mueve (como en la web hasta la 5.3, y algo más): el espectro del motor mientras alguien lo mira, las
 * luces con la música (el bombo y lo fuerte que suena), el corazón que late al marcar una favorita, las filas que entran
 * en cascada y la vibración de los botones.
 */
internal val SALIDA: Easing = Easing { x -> 1f - (1f - x).pow(3) }   // («npEase» de la web: rápido al principio y suave al final)
internal val CURVA = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** El motor solo analiza lo que suena (el espectro) mientras lo mira algo: un visualizador, el disco, las luces… */
internal object Espectro {
    @Volatile private var used = 0L
    /** Lo llama quien lee [NovaCore.lastSpec] (en cada fotograma, mientras lo lee). */
    fun use() { used = SystemClock.uptimeMillis() }
    /** Cada cuarto de segundo (VizCtl.sync): encendido si hay un visualizador o alguien lo ha mirado hace poco. */
    fun sync(viz: Boolean) {
        val want = viz || SystemClock.uptimeMillis() - used < 1500
        try { NovaCore.engine?.setViz(want) } catch (ignored: Throwable) { }
    }
    /** El último espectro, si es de hace menos de medio segundo. */
    fun now(): ByteArray? { val s = NovaCore.lastSpec ?: return null; return if (SystemClock.uptimeMillis() - NovaCore.lastSpecAt < 500) s else null }
}

/** «Luces con la música»: el bombo (k, salta a 1 y se apaga), lo fuerte que suena (l) y lo mismo, lento (slow). */
internal object Luces {
    var k by mutableFloatStateOf(0f); private set
    var l by mutableFloatStateOf(0f); private set
    var slow by mutableFloatStateOf(0f); private set
    private var t = 0L; private var seen: ByteArray? = null; private var avg = 0.4f; private var kickAt = 0L
    // (6.2 beta 6 · con «Animaciones: suaves», nada late con la música)
    fun on(): Boolean = Prefs.bool("lights", true) && !Nativo.lite() && !Uso.soft()
    /** Una vez por fotograma (mientras se ve algo que late). Devuelve si aún se mueve. */
    fun step(now: Long, playing: Boolean): Boolean {
        val dt = min(0.06f, if (t > 0) (now - t) / 1000f else 0.016f); t = now
        var kk = 0f; var lv = 0f; var hit = false
        if (playing) {
            Espectro.use()
            val sp = Espectro.now()
            if (sp != null && sp.size >= 776) {
                kk = (sp[768].toInt() and 255) / 255f; lv = (sp[773].toInt() and 255) / 255f
                if (sp !== seen) { seen = sp; if ((sp[774].toInt() and 1) != 0) hit = true }
            } else if (sp != null && sp.size >= 256) {
                kk = max(sp[1].toInt() and 255, sp[2].toInt() and 255) / 255f
                var b = 0; for (i in 1 until 120) b += sp[i].toInt() and 255; lv = b / 119f / 255f
                avg += (kk - avg) * min(1f, dt * 3)
                if (kk > avg * 1.18f && kk > 0.45f && now - kickAt > 230) hit = true
            }
        }
        if (hit) { k = 1f; kickAt = now } else k *= exp(-dt * 6.5f)
        val L = if (playing) ((lv - 0.45f) / 0.45f).coerceIn(0f, 1f) else 0f
        l += (L - l) * min(1f, dt * (if (L > l) 12f else 4f))
        slow += (L - slow) * min(1f, dt * (if (playing) 0.9f else 2.5f))
        return playing || k > 0.004f || l > 0.004f || slow > 0.004f
    }
    fun rest() { k = 0f; l = 0f; slow = 0f; t = 0 }
}

/** La vibración corta de los botones (como la de la web), si está puesta «Vibración al tocar». */
internal object Toque {
    private var last = 0L
    fun tick() {
        if (!Prefs.bool("haptics", true)) return
        val now = SystemClock.uptimeMillis(); if (now - last < 40) return; last = now
        try {
            val v = Nativo.act?.getSystemService(android.os.Vibrator::class.java) ?: return
            if (android.os.Build.VERSION.SDK_INT >= 29) v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK))
            else v.vibrate(android.os.VibrationEffect.createOneShot(6, 60))
        } catch (ignored: Throwable) { }
    }
}

/**
 * El corazón de «me gusta»: al marcarla, late (crece, se encoge un poco y vuelve) y sale de él un aro de luz que se
 * abre y se apaga (el «heartPop» de la web). Solo cuando la marcas tú, no al cambiar de canción.
 */
@Composable
internal fun HeartIco(path: String, liked: Boolean, id: String?, size: Float, on: Color, off: Color, box: Float = 34f) {
    val beat = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }
    val was = remember { arrayOf<Any?>(liked, id) }
    LaunchedEffect(liked, id) {
        val wl = was[0] as Boolean; val wid = was[1] as String?
        was[0] = liked; was[1] = id
        if (liked && !wl && id != null && wid == id && !Nativo.lite()) {
            launch { beat.snapTo(1f); beat.animateTo(1f, keyframes { durationMillis = 480; 1.4f at 168; 0.9f at 336 }) }
            launch { ring.snapTo(0f); ring.animateTo(1f, tween(520, easing = SALIDA)) }
        }
    }
    Box(Modifier.size(box.dp).drawBehind {
        val r = ring.value
        if (r < 1f) {
            val sc = 0.3f + 1.4f * r
            val rad = (this.size.minDimension / 2 + 2.dp.toPx()) * sc - 1.dp.toPx()
            drawCircle(on, radius = max(1f, rad), style = Stroke(2.dp.toPx()), alpha = 0.9f * (1f - r))
        }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value }) { Ico(path, size, if (liked) on else off, fill = liked, round = false) }
    }
}

/** Cuándo se ha entrado en la pantalla de ahora (las filas que se ven al entrar llegan en cascada). */
internal object Cascada {
    @Volatile var at = 0L
    fun enter() { at = SystemClock.uptimeMillis() }
}

/** Una fila que entra en cascada: un poco más abajo y transparente, y sube a su sitio (cada una un poco después). */
internal fun Modifier.cascade(index: Int): Modifier = composed {
    val fresh = remember { !Nativo.lite() && index < 14 && SystemClock.uptimeMillis() - Cascada.at < 700 }
    val v = remember { Animatable(if (fresh) 0f else 1f) }
    if (fresh) LaunchedEffect(Unit) { delay(28L * index); v.animateTo(1f, tween(320, easing = CURVA)) }
    this.graphicsLayer { val x = v.value; if (x < 1f) { alpha = x; translationY = (1f - x) * 14.dp.toPx() } }
}

/**
 * El halo de la portada (como el de la web: los dos colores de la portada, muy difuminados, saliendo por los lados).
 * Una imagen pequeñita con el degradado que, agrandada con suavizado, queda difuminada (sirve en todos los Android).
 */
internal object Halo {
    private val cache = HashMap<Long, ImageBitmap>()
    fun of(c1: Color, c2: Color): ImageBitmap {
        val key = (c1.value.toLong() * 31) xor c2.value.toLong()
        cache[key]?.let { return it }
        val n = 24; val m = 5
        val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b)
        val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        pt.shader = android.graphics.LinearGradient(m.toFloat(), m.toFloat(), (n - m).toFloat(), (n - m).toFloat(), c1.toArgbInt(), c2.toArgbInt(), android.graphics.Shader.TileMode.CLAMP)
        cv.drawRoundRect(android.graphics.RectF(m.toFloat(), m.toFloat(), (n - m).toFloat(), (n - m).toFloat()), 3.5f, 3.5f, pt)
        // dos pasadas de difuminado de 3 × 3 (en pequeño): al agrandarla queda como el «blur(30px)» de la web
        val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n)
        repeat(2) {
            val o = IntArray(n * n)
            for (y in 0 until n) for (x in 0 until n) {
                // (los colores, pesados por lo que se ven: lo transparente no oscurece los bordes)
                var a = 0; var r = 0; var g = 0; var bl = 0; var c = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = x + dx; val yy = y + dy; if (xx < 0 || yy < 0 || xx >= n || yy >= n) continue
                    val v = px[yy * n + xx]; val va = v ushr 24
                    a += va; r += ((v shr 16) and 255) * va; g += ((v shr 8) and 255) * va; bl += (v and 255) * va; c++
                }
                val w = max(1, a)
                o[y * n + x] = ((a / c) shl 24) or ((r / w) shl 16) or ((g / w) shl 8) or (bl / w)
            }
            System.arraycopy(o, 0, px, 0, n * n)
        }
        b.setPixels(px, 0, n, 0, 0, n, n)
        val img = b.asImageBitmap()
        if (cache.size > 24) cache.clear()
        cache[key] = img
        return img
    }
    private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
}
