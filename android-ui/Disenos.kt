package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sign

/**
 * 6.2 beta 5 · Cómo se ve Inicio (9.0 · «Con todo», lo que viene puesto, o «Más limpia»), cómo se ve el reproductor (Clásico,
 * Portada a sangre, Vinilo o Compacto) y cómo entra la canción nueva (deslizándose, fundiéndose o con un zoom).
 */
internal object Diseno {
    class Op(val id: String, val name: String, val desc: String)
    val HOME = listOf(
        Op("nueva", "Con todo", "Nova y su tocadiscos, cuatro botones y «Para ti hoy»"),
        Op("limpia", "Más limpia", "Solo Nova, su disco y una barra para pedir"))
    val NP = listOf(
        Op("clasico", "Clásico", "El de siempre"),
        Op("sangre", "Portada a sangre", "La portada ocupa todo lo de arriba"),
        Op("vinilo", "Vinilo", "Un disco que gira, con la portada en el centro"),
        Op("compacto", "Compacto", "La portada pequeña y la cola más a mano"))
    val PASO = listOf("deslizar" to "Deslizar", "fundido" to "Fundido", "zoom" to "Zoom")

    // (se leen una vez de los ajustes; «ver» hace que se vuelva a dibujar lo que los usa al cambiarlos)
    private var ver by mutableIntStateOf(0)
    @Volatile private var cHome: String? = null
    @Volatile private var cNp: String? = null
    @Volatile private var cPaso: String? = null
    private fun read(k: String, ok: List<String>): String { val v = Prefs.str(k, ok[0]); return if (v in ok) v else ok[0] }
    val home: String get() { ver; return cHome ?: read("dsHome", HOME.map { it.id }).also { if (Store.ready) cHome = it } }
    /** 9.0 · «Ahora» con «Más limpia» (cambia también la barra de abajo). */
    val limpia: Boolean get() = home == "limpia"
    val np: String get() { ver; return cNp ?: read("dsNp", NP.map { it.id }).also { if (Store.ready) cNp = it } }
    val paso: String get() { ver; return cPaso ?: read("dsPaso", PASO.map { it.first }).also { if (Store.ready) cPaso = it } }
    fun pasoMs(): Int = when (paso) { "fundido" -> 560; "zoom" -> 480; else -> 450 }

    fun setHome(v: String) { if (HOME.none { it.id == v }) return; Prefs.set("dsHome", v); cHome = v; changed(); Nativo.ui?.relayout() }
    fun setNp(v: String) { if (NP.none { it.id == v }) return; Prefs.set("dsNp", v); cNp = v; changed() }
    fun setPaso(v: String) { if (PASO.none { it.first == v }) return; Prefs.set("dsPaso", v); cPaso = v; changed() }
    private fun changed() { ver++; Nativo.haptic(longArrayOf(0, 6)); Ver.bump() }

    /** (para las pruebas y el diagnóstico) */
    fun info(): JSONObject = JSONObject().put("home", home).put("np", np).put("paso", paso)
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "disenoInicio" -> setHome(o.optString("v"))
            "disenoNp" -> setNp(o.optString("v"))
            "disenoPaso" -> setPaso(o.optString("v"))
            else -> return false
        }
        return true
    }
}

internal val DS_EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
internal const val D_PREV = "M6 5h2v14H6zM20 5v14L9 12z"
internal const val D_NEXT = "M16 5h2v14h-2zM4 5v14l11-7z"
internal const val D_PLAY = "M7 4.5v15l13-7.5z"
internal const val D_PAUSE = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"

/**
 * Cómo entra lo de la canción nueva, según «Al cambiar de canción». [k] va de ±1 (recién cambiada, con el lado por el
 * que llega) a 0 (ya está); [dist] es lo que se desliza.
 */
internal fun GraphicsLayerScope.pasoIn(k: Float, dist: Float, paso: String = Diseno.paso) {
    val a = abs(k).coerceIn(0f, 1f)
    if (a <= 0f) return
    alpha *= (1f - a)
    when (paso) {
        "fundido" -> {}
        "zoom" -> { val s = 1f - 0.14f * a; scaleX *= s; scaleY *= s }
        else -> translationX += k * dist
    }
}

/** Cómo se va, mientras tanto, lo de la canción de antes: por el otro lado (o solo se apaga, o crece un poco), y más deprisa. */
internal fun GraphicsLayerScope.pasoFuera(k: Float, dist: Float, paso: String = Diseno.paso) {
    val a = 1f - abs(k).coerceIn(0f, 1f)
    alpha = (1f - 1.7f * a).coerceIn(0f, 1f)
    when (paso) {
        "fundido" -> {}
        "zoom" -> { val s = 1f + 0.1f * a; scaleX = s; scaleY = s }
        else -> translationX = -sign(k) * a * dist
    }
}

/** La canción que se enseña cuando cambia: la nueva entra con [pasoIn] ([k], de ±1 a 0) y la de [antes] sale con [pasoFuera] mientras [anda]. */
internal class Entrante(internal var ahora: UiTrack?) {
    var antes: UiTrack? = null; internal set
    var k by mutableFloatStateOf(0f); internal set
    var anda by mutableStateOf(false); internal set
    internal var n = 0
}
@Composable
internal fun entrante(t: UiTrack?): Entrante {
    val e = remember { Entrante(t) }; val a = e.ahora
    // (se apunta al escribirse la pantalla: el primer fotograma con la canción nueva ya es el del principio)
    if (a?.id != t?.id) { if (a != null && t != null && !Nativo.lite()) { e.antes = a; e.k = if (Bar.dir < 0) -1f else 1f; e.anda = true; e.n++ } else { e.k = 0f; e.anda = false } }
    e.ahora = t
    LaunchedEffect(e.n) { if (e.anda) { animate(e.k, 0f, animationSpec = tween(Diseno.pasoMs(), easing = DS_EASE)) { v, _ -> e.k = v }; e.anda = false } }
    return e
}


/** La portada grande de lo que suena (o, sin ella, su degradado), lista para dibujar. */
@Composable
private fun bigArt(t: UiTrack?): ImageBitmap? {
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    return big
}

// ================================================================ el reproductor · Vinilo
/**
 * El disco: negro, con sus surcos y dos brillos que giran con él, la portada de etiqueta y el brazo, que se posa al sonar
 * y se levanta en pausa. Gira a 33⅓ vueltas por minuto (arranca y para poco a poco, como un tocadiscos).
 */
@Composable
internal fun VinylDisc(sk: Skin, t: UiTrack?, modifier: Modifier) {
    val p = sk.pal
    val big = bigArt(t)
    val playing = Bar.playing
    val lite = Nativo.lite()
    val spin = remember { Animatable(if (playing) 1f else 0f) }
    LaunchedEffect(playing) { if (lite) spin.snapTo(0f) else spin.animateTo(if (playing) 1f else 0f, tween(if (playing) 900 else 1400)) }
    val arm by animateFloatAsState(if (playing) 1f else 0f, tween(if (lite) 0 else 700, easing = DS_EASE), label = "brazo")
    // (8.3 · en capas: el plato y sus surcos, quietos, se pintan una vez; la etiqueta y su brillo giran en su capa —el
    //  móvil solo la gira, sin volver a pintarla—; y encima, el eje y el brazo, que solo se pintan si el brazo se mueve)
    val ang = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { n -> if (Cuadros.toca(n)) { if (last != 0L) ang.floatValue = (ang.floatValue + (n - last) / 1e9f * 200f * spin.value) % 360f; last = n } }
            if (spin.value <= 0.001f) { delay(200); last = 0L }
        }
    }
    val hue = UiState.look.h
    Box(modifier.semantics { contentDescription = "Disco" }) {
    Canvas(Modifier.matchParentSize()) {
        val s = min(size.width, size.height)
        val ctr = Offset(size.width * 0.47f, size.height / 2f)
        val R = s * 0.44f
        // la sombra y el plato
        drawCircle(Brush.radialGradient(listOf(shadow(0.55f), Color.Transparent), ctr + Offset(0f, s * 0.03f), R * 1.16f), R * 1.16f, ctr + Offset(0f, s * 0.03f))
        drawCircle(Brush.radialGradient(0f to Color(0xFF221D2E), 0.35f to Color(0xFF141019), 1f to Color(0xFF050409), center = ctr, radius = R), R, ctr)
        val gw = max(1f, s / 420f)
        for (k in 0 until 30) drawCircle(Color.White.copy(alpha = if (k % 5 == 0) 0.075f else 0.032f), R * (0.44f + k * 0.0185f), ctr, style = Stroke(gw))
        drawCircle(Color.White.copy(alpha = 0.1f), R, ctr, style = Stroke(max(2f, s / 160f)))
    }
    Canvas(Modifier.matchParentSize().graphicsLayer { transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.47f, 0.5f); rotationZ = ang.floatValue }) {
        val s = min(size.width, size.height)
        val ctr = Offset(size.width * 0.47f, size.height / 2f)
        val R = s * 0.44f
        val lR = R * 0.4f
        run {
            for (off in 0..1) {
                drawArc(Brush.sweepGradient(listOf(Color.Transparent, hsl(hue, 0.6f, 0.82f, 0.16f), Color.Transparent), ctr), (if (off == 0) -25f else 155f), 50f, true,
                    Offset(ctr.x - R * 0.98f, ctr.y - R * 0.98f), Size(R * 1.96f, R * 1.96f))
            }
            val circle = Path().apply { addOval(Rect(ctr.x - lR, ctr.y - lR, ctr.x + lR, ctr.y + lR)) }
            clipPath(circle) {
                if (big != null) drawImage(big, srcOffset = IntOffset.Zero, srcSize = IntSize(big.width, big.height),
                    dstOffset = IntOffset((ctr.x - lR).roundToInt(), (ctr.y - lR).roundToInt()), dstSize = IntSize((lR * 2).roundToInt(), (lR * 2).roundToInt()))
                else {
                    val h = t?.hue ?: hue
                    drawCircle(Brush.linearGradient(listOf(hsl(h, 0.8f, 0.55f), hsl(h + 60f, 0.75f, 0.3f)), Offset(ctr.x - lR, ctr.y - lR), Offset(ctr.x + lR, ctr.y + lR)), lR, ctr)
                }
            }
            drawCircle(Color.Black.copy(alpha = 0.25f), lR, ctr, style = Stroke(max(1.5f, s / 200f)))
        }
    }
    Canvas(Modifier.matchParentSize()) {
        val s = min(size.width, size.height)
        val ctr = Offset(size.width * 0.47f, size.height / 2f)
        val R = s * 0.44f
        drawCircle(Color(0xFFD9D6E0), s * 0.016f, ctr)
        drawCircle(Color(0xFF06050B), s * 0.008f, ctr)
        // el brazo: gira sobre su eje, arriba a la derecha (de fuera del disco a la zona de la música)
        val piv = Offset(ctr.x + R * 1.02f, ctr.y - R * 0.86f)
        val a = (lerpF(-14f, 10f, arm)) * (PI.toFloat() / 180f)
        val len = R * 1.24f
        val dir = Offset(-sin(a), cos(a))
        val tip = piv + dir * len
        drawCircle(Color(0xFF2A2633), s * 0.05f, piv)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE6E3EC), Color(0xFF8E8A99)), piv, s * 0.034f), s * 0.034f, piv)
        drawLine(Color.Black.copy(alpha = 0.35f), piv + Offset(s * 0.008f, s * 0.012f), tip + Offset(s * 0.008f, s * 0.012f), s * 0.02f, StrokeCap.Round)
        drawLine(Brush.linearGradient(listOf(Color(0xFFF1EFF5), Color(0xFF9C98A8)), piv, tip), piv, tip, s * 0.016f, StrokeCap.Round)
        // la cápsula, con la aguja del color de la app
        rotate(a * 180f / PI.toFloat(), tip) {
            drawRoundRect(Color(0xFF2A2633), Offset(tip.x - s * 0.024f, tip.y - s * 0.01f), Size(s * 0.048f, s * 0.07f), CornerRadius(s * 0.008f))
            drawRoundRect(p.accent, Offset(tip.x - s * 0.006f, tip.y + s * 0.055f), Size(s * 0.012f, s * 0.016f), CornerRadius(s * 0.004f))
        }
    }
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** «Portada a sangre»: lo de abajo de la portada se funde con el fondo. */
internal fun Modifier.fadeBottom(from: Float = 0.62f): Modifier = this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black, from to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }

/** (para que el de «Portada a sangre» llegue de lado a lado y hasta arriba, por encima de los márgenes) */
internal fun Modifier.bleed(sideDp: Float, upPx: () -> Int, aspect: Float, under: Float = 0f): Modifier = this.layout { m, c ->
    val ex = sideDp.dp.roundToPx(); val up = upPx()
    val w = c.maxWidth + 2 * ex
    val h = (w * aspect).roundToInt()
    val pl = m.measure(Constraints.fixed(w, h))
    // ([under]: lo de abajo que se deja para que lo siguiente se ponga encima)
    layout(c.maxWidth, max(0, h - up - (h * under).roundToInt())) { pl.place(-ex, -up) }
}

// (8.3 · antes en MirrorScreen.kt, la copia de las pantallas de la web, que ya no se usa)
/**
 * Una imagen desenfocada como la de CSS (blur): se hace muy pequeña, se suaviza un poco más y se estira. Para un
 * desenfoque así de grande (el fondo del reproductor) se ve igual y cuesta casi nada.
 */
private val blurCache = object : java.util.LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 6
}
internal fun blurredCover(key: String, src: ImageBitmap, wPx: Float, hPx: Float, blurPx: Float): ImageBitmap? {
    if (wPx < 2f || hPx < 2f || src.width < 2 || src.height < 2) return null
    val f = max(2f, blurPx * 0.75f)
    val tw = (wPx / f).roundToInt().coerceIn(4, 256); val th = (hPx / f).roundToInt().coerceIn(4, 256)
    val ck = "$key|$tw|$th"
    blurCache[ck]?.let { return it }
    return try {
        // la parte de la imagen que cubre la caja (como «background-size: cover», centrada)
        val sb = src.asAndroidBitmap()
        val k = max(wPx / sb.width, hPx / sb.height)
        val cw = (wPx / k).coerceAtMost(sb.width.toFloat()); val ch = (hPx / k).coerceAtMost(sb.height.toFloat())
        val sx = ((sb.width - cw) / 2f).roundToInt().coerceAtLeast(0); val sy = ((sb.height - ch) / 2f).roundToInt().coerceAtLeast(0)
        val crop = android.graphics.Bitmap.createBitmap(sb, sx, sy, cw.roundToInt().coerceIn(1, sb.width - sx), ch.roundToInt().coerceIn(1, sb.height - sy))
        val small = android.graphics.Bitmap.createScaledBitmap(crop, tw, th, true)
        // un par de pasadas de media de 3 × 3, para que al estirarla no se vean los cuadros
        val px = IntArray(tw * th); small.getPixels(px, 0, tw, 0, 0, tw, th)
        val tmp = IntArray(px.size)
        repeat(2) {
            for (y in 0 until th) for (x in 0 until tw) {
                var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = (x + dx).coerceIn(0, tw - 1); val yy = (y + dy).coerceIn(0, th - 1); val v = px[yy * tw + xx]
                    a += (v ushr 24) and 255; r += (v shr 16) and 255; g += (v shr 8) and 255; b += v and 255; n++
                }
                tmp[y * tw + x] = ((a / n) shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
            System.arraycopy(tmp, 0, px, 0, px.size)
        }
        val out = android.graphics.Bitmap.createBitmap(tw, th, android.graphics.Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, tw, 0, 0, tw, th)
        val ib = out.asImageBitmap()
        blurCache[ck] = ib
        ib
    } catch (t: Throwable) { null }
}
