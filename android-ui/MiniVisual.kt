package __PACKAGE__

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 6.2 · El visualizador de «Ahora suena»: la barra de reproducción misma se mueve con lo que suena, con cuatro estilos
 * (barras que rebotan, barras que suben con su marca arriba, ondas que se cruzan y un flujo que corre). Se enciende o se
 * apaga y se elige el estilo en el menú «⋮» › «Visualizador» (con una muestra de cada uno); apagado, la línea de siempre.
 * (Hasta la beta 3 era una tira aparte, debajo del título.)
 */
internal object MiniVisual {
    val STYLES = listOf("barras" to "Barras", "sube" to "Subida", "ondas" to "Ondas", "flujo" to "Flujo")
    fun on(): Boolean = Prefs.bool("miniViz", true)
    fun style(): String = Prefs.str("miniVizStyle", "barras").let { s -> if (STYLES.any { it.first == s }) s else "barras" }
    fun set(on: Boolean) { Ajustes.set("miniViz", on) }
    fun pick(s: String) { Ajustes.set("miniVizStyle", s); if (!on()) Ajustes.set("miniViz", true) }
}

/** Lo que recuerda una tira entre fotogramas: lo alto de cada barra (suavizado) y su marca de arriba. */
private class MvState(n: Int) {
    val lv = FloatArray(n); val pk = FloatArray(n); val hold = FloatArray(n)
    var t = 0f; var last = 0L
}

private const val MV_N = 36

/** Los colores con que se pinta un estilo: el degradado de las barras y los tres de las ondas y el flujo. */
private class MvInk(val brush: Brush, val a: Color, val b: Color, val c: Color)

/** Pinta un estilo con unos colores (los del tema, o los apagados de lo que aún no ha sonado). */
private fun DrawScope.mvDraw(style: String, st: MvState, ink: MvInk) {
    when (style) {
        "sube" -> mvRise(st, ink.brush, ink.c)
        "ondas" -> mvWaves(st, ink.a, ink.b, ink.c)
        "flujo" -> mvFlow(st, ink.a, ink.b)
        else -> mvBars(st, ink.brush)
    }
}

/**
 * 6.2 · La barra de reproducción del reproductor hecha visualizador: se mueve con lo que suena, lo que ya ha sonado va
 * con los colores del tema y lo que falta, apagado; una raya de luz marca por dónde va (más gruesa al arrastrarla). La
 * barra se toca o se arrastra para ir a otro punto (eso lo pone quien la usa, con [modifier]). Con [demo], se mueve sola
 * (las muestras para elegir estilo).
 */
@Composable
internal fun VisualSeek(sk: Skin, style: String, frac: Float, held: Boolean, modifier: Modifier, demo: Boolean = false) {
    val p = sk.pal
    val st = remember { MvState(MV_N) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(style, demo) {
        while (true) {
            val go = withFrameMillis { ms -> val g = mvStep(st, ms, demo); frame = ms; g }
            if (!go) delay(200)
        }
    }
    Canvas(modifier.graphicsLayer { }) {
        @Suppress("UNUSED_VARIABLE") val f = frame
        val w = size.width; val h = size.height
        val x = (frac.coerceIn(0f, 1f) * w)
        val lit = MvInk(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, max(1f, x)), p.accent, p.accent2, p.fg)
        val off = p.fg.copy(alpha = 0.22f)
        val dim = MvInk(androidx.compose.ui.graphics.SolidColor(off), off, off, off)
        if (x > 0.5f) clipRect(0f, 0f, x, h) { mvDraw(style, st, lit) }
        if (x < w - 0.5f) clipRect(x, 0f, w, h) { mvDraw(style, st, dim) }
        // la raya de por dónde va, con su luz
        val lw = (if (held) 4f else 2.5f) * density
        drawRoundRect(p.accent.copy(alpha = 0.35f), Offset(x - lw * 2f, 0f), Size(lw * 4f, h), CornerRadius(lw * 2f, lw * 2f))
        drawRoundRect(if (p.light) p.fg else Color.White, Offset(x - lw / 2f, h * 0.06f), Size(lw, h * 0.88f), CornerRadius(lw / 2f, lw / 2f))
    }
}

/**
 * Una tira del visualizador pequeño. Con [demo], se mueve sola (las muestras para elegir estilo); si no, con lo que
 * suena (el espectro del motor) y, si el motor no lo da (una radio, un vídeo), con un movimiento suave de adorno.
 */
@Composable
internal fun MiniVisualStrip(sk: Skin, style: String, modifier: Modifier, demo: Boolean = false) {
    val p = sk.pal
    val st = remember { MvState(MV_N) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(style, demo) {
        while (true) {
            val go = withFrameMillis { ms -> val g = mvStep(st, ms, demo); frame = ms; g }
            if (!go) delay(200)
        }
    }
    // (en su propia capa: así, en cada fotograma, solo se vuelve a pintar la tira y no todo lo que la rodea)
    Canvas(modifier.graphicsLayer { }) {
        @Suppress("UNUSED_VARIABLE") val f = frame   // (se vuelve a pintar en cada fotograma, sin rehacer nada más)
        val brush = Brush.horizontalGradient(listOf(p.accent, p.accent2, p.accent), 0f, size.width)
        when (style) {
            "sube" -> mvRise(st, brush, p.fg)
            "ondas" -> mvWaves(st, p.accent, p.accent2, p.fg)
            "flujo" -> mvFlow(st, p.accent, p.accent2)
            else -> mvBars(st, brush)
        }
    }
}

/** Un paso: lee el espectro (o lo inventa, suave) y mueve cada barra hacia él. Devuelve si aún se mueve algo. */
private fun mvStep(st: MvState, ms: Long, demo: Boolean): Boolean {
    val dt = min(0.05f, if (st.last > 0) (ms - st.last) / 1000f else 0.016f); st.last = ms; st.t += dt
    val n = st.lv.size
    val playing = demo || Bar.playing
    var sp: ByteArray? = null
    if (playing && !demo) { Espectro.use(); sp = Espectro.now() }
    val t = st.t
    // (el bombo, para el movimiento de adorno: un golpe cada medio segundo)
    val beat = (t * 2f) % 1f; val kick = if (beat < 0.12f) 1f - beat / 0.12f else 0f
    var moving = false
    for (i in 0 until n) {
        val fx = i / n.toFloat()
        val x: Float = when {
            sp != null && sp.size >= 256 -> {
                val kk = min(255, floor(fx.toDouble().pow(1.7) * 256 * 0.72).toInt() + 1)
                val raw = (sp[kk].toInt() and 255) / 255f
                // (lo más bajo es casi silencio: se quita, y los agudos, que suenan menos, se levantan un poco para que la
                // tira se mueva entera)
                ((raw - 0.25f) / 0.7f * (0.85f + 0.55f * fx)).coerceIn(0f, 1f)
            }
            playing -> (0.30f + 0.18f * sin(t * 2.6f + i * 0.55f) + 0.12f * sin(t * 4.3f - i * 1.27f) + 0.28f * kick * (1f - fx)).coerceIn(0.04f, 1f)
            else -> 0f
        }
        val a = st.lv[i]
        st.lv[i] = a + (x - a) * min(1f, dt * (if (x > a) 22f else 7f))
        // la marca de arriba: se queda un momento y cae
        if (st.lv[i] >= st.pk[i]) { st.pk[i] = st.lv[i]; st.hold[i] = 0.25f }
        else if (st.hold[i] > 0f) st.hold[i] -= dt
        else st.pk[i] = max(0f, st.pk[i] - dt * 0.9f)
        if (st.lv[i] > 0.004f || st.pk[i] > 0.004f) moving = true
    }
    return playing || moving
}

/** Barras que rebotan: crecen hacia arriba y hacia abajo desde el centro, con las puntas redondas. */
private fun DrawScope.mvBars(st: MvState, brush: Brush) {
    val n = st.lv.size; val w = size.width; val h = size.height
    val step = w / n; val bw = max(2f, step * 0.52f); val r = bw / 2
    for (i in 0 until n) {
        val v = st.lv[i]
        val bh = max(bw, v * h * 0.96f)
        val x = i * step + (step - bw) / 2
        drawRoundRect(brush, Offset(x, (h - bh) / 2), Size(bw, bh), CornerRadius(r, r), alpha = 0.55f + 0.45f * v)
    }
}

/** Barras que suben desde abajo, con una marca que se queda arriba un momento y cae despacio. */
private fun DrawScope.mvRise(st: MvState, brush: Brush, cap: Color) {
    val n = st.lv.size; val w = size.width; val h = size.height
    val step = w / n; val bw = max(2f, step * 0.62f); val capH = max(2f, h * 0.06f)
    for (i in 0 until n) {
        val v = st.lv[i]
        val bh = max(capH, v * (h - capH * 2.2f))
        val x = i * step + (step - bw) / 2
        drawRoundRect(brush, Offset(x, h - bh), Size(bw, bh), CornerRadius(bw * 0.25f, bw * 0.25f), alpha = 0.6f + 0.4f * v)
        val py = h - max(bh, st.pk[i] * (h - capH * 2.2f)) - capH * 1.6f
        drawRoundRect(cap, Offset(x, max(0f, py)), Size(bw, capH), CornerRadius(capH / 2, capH / 2), alpha = 0.85f)
    }
}

/** Ondas: tres líneas suaves (graves, medios y agudos) que se cruzan; cada una se abre con lo fuerte que suena lo suyo. */
private fun DrawScope.mvWaves(st: MvState, c1: Color, c2: Color, c3: Color) {
    val n = st.lv.size; val w = size.width; val h = size.height
    fun band(a: Int, b: Int): Float { var s = 0f; for (i in a until b) s += st.lv[i]; return s / (b - a) }
    val bands = floatArrayOf(band(0, n / 6), band(n / 6, n / 2), band(n / 2, n))
    val cols = arrayOf(c1, c2, c3)
    val freq = floatArrayOf(1.6f, 2.7f, 4.1f); val speed = floatArrayOf(1.4f, -2.1f, 2.9f); val ph = floatArrayOf(0f, 1.9f, 3.7f)
    val sw = max(1.5f, h * 0.06f)
    for (j in 0 until 3) {
        val amp = (0.12f + 0.88f * bands[j]) * h * 0.44f
        val path = Path()
        val segs = 64
        for (k in 0..segs) {
            val fx = k / segs.toFloat()
            val env = sin(PI.toFloat() * fx)   // (las puntas, quietas: la onda nace y muere en los lados)
            val y = h / 2 + amp * env * sin(fx * freq[j] * 2f * PI.toFloat() + st.t * speed[j] + ph[j])
            if (k == 0) path.moveTo(0f, y) else path.lineTo(fx * w, y)
        }
        drawPath(path, cols[j], alpha = if (j == 2) 0.55f else 0.9f, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

/** Flujo: una forma blanda (como un río) que se ensancha con lo que suena y corre de lado a lado. */
private fun DrawScope.mvFlow(st: MvState, c1: Color, c2: Color) {
    val n = st.lv.size; val w = size.width; val h = size.height
    val pts = 24
    val ys = FloatArray(pts + 1)
    for (k in 0..pts) {
        val fx = k / pts.toFloat()
        // (lo que suena, recorrido despacio de lado a lado: así la forma «corre»)
        val src = ((fx + st.t * 0.06f) % 1f) * (n - 1)
        val i0 = src.toInt(); val i1 = min(n - 1, i0 + 1); val fr = src - i0
        val v = st.lv[i0] * (1 - fr) + st.lv[i1] * fr
        val env = 0.25f + 0.75f * sin(PI.toFloat() * fx)
        ys[k] = (0.08f + 0.92f * v) * env * (0.85f + 0.15f * sin(st.t * 2.2f + k * 0.7f)) * h * 0.48f
    }
    fun shape(scale: Float): Path {
        val path = Path(); val step = w / pts
        path.moveTo(0f, h / 2)
        for (k in 0 until pts) {
            val x0 = k * step; val x1 = (k + 1) * step
            path.cubicTo(x0 + step / 2, h / 2 - ys[k] * scale, x1 - step / 2, h / 2 - ys[k + 1] * scale, x1, h / 2 - ys[k + 1] * scale)
        }
        for (k in pts downTo 1) {
            val x0 = k * step; val x1 = (k - 1) * step
            path.cubicTo(x0 - step / 2, h / 2 + ys[k] * scale, x1 + step / 2, h / 2 + ys[k - 1] * scale, x1, h / 2 + ys[k - 1] * scale)
        }
        path.close(); return path
    }
    drawPath(shape(1f), Brush.horizontalGradient(listOf(c1, c2, c1), 0f, w), alpha = 0.38f)
    drawPath(shape(0.55f), Brush.horizontalGradient(listOf(c2, c1, c2), 0f, w), alpha = 0.75f)
}
