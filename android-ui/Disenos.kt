package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

/**
 * 6.2 beta 5 · «Tu Órbita» › Diseño: cómo se ve Inicio (Clásico, Minimal o Portada), cómo se ve el reproductor (Clásico,
 * Portada a sangre, Vinilo o Compacto) y cómo entra la canción nueva (deslizándose, fundiéndose o con un zoom). Lo de
 * siempre («Clásico» y «Deslizar») es lo que viene puesto.
 */
internal object Diseno {
    class Op(val id: String, val name: String, val desc: String)
    val HOME = listOf(
        Op("clasico", "Clásico", "El de siempre: el día, el disco y todo lo de Nova"),
        Op("minimal", "Minimal", "Lo que suena, Nova y pocos botones"),
        Op("portada", "Portada", "La portada de lo que suena, grande y de fondo"))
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
    val np: String get() { ver; return cNp ?: read("dsNp", NP.map { it.id }).also { if (Store.ready) cNp = it } }
    val paso: String get() { ver; return cPaso ?: read("dsPaso", PASO.map { it.first }).also { if (Store.ready) cPaso = it } }
    fun pasoMs(): Int = when (paso) { "fundido" -> 560; "zoom" -> 480; else -> 450 }

    fun setHome(v: String) { if (HOME.none { it.id == v }) return; Prefs.set("dsHome", v); cHome = v; changed() }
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

/** El ±1 → 0 de [pasoIn] para lo que enseña [id] (cuando cambia, entra; la primera vez, ya está). */
@Composable
internal fun rememberSongIn(id: String?): () -> Float {
    val k = remember { Animatable(0f) }
    var seen by remember { mutableStateOf(id) }
    // (el primer fotograma con la canción nueva, antes de que empiece: ya como al principio)
    val pending = seen != null && id != null && seen != id && !Nativo.lite()
    LaunchedEffect(id) {
        if (seen != null && id != null && seen != id && !Nativo.lite()) { k.snapTo(Bar.dir.toFloat()); seen = id; k.animateTo(0f, tween(Diseno.pasoMs(), easing = DS_EASE)) }
        else { seen = id; k.snapTo(0f) }
    }
    return if (pending) { { Bar.dir.toFloat() } } else { { k.value } }
}

// ================================================================ «Tu Órbita» › Diseño (en Ajustes)
@Composable
internal fun DisenoSection(sk: Skin) {
    val h = Diseno.home; val n = Diseno.np
    Eyebrow("Diseño de Inicio", sk, Modifier.ajMark("diseno-inicio"))
    CardGrid(Diseno.HOME, "diseno-inicio-fila") { o, m -> DisenoCard("inicio", o, h == o.id, sk, m) { Diseno.setHome(o.id) } }
    Eyebrow("Diseño del reproductor", sk, Modifier.ajMark("diseno-np"))
    CardGrid(Diseno.NP, "diseno-np-fila") { o, m -> DisenoCard("np", o, n == o.id, sk, m) { Diseno.setNp(o.id) } }
    Column(Modifier.ajMark("diseno-paso"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Lbl("Al cambiar de canción", sk)
        Seg(Diseno.PASO, Diseno.paso, sk) { Diseno.setPaso(it) }
    }
    Note("Cómo entra la canción nueva en el reproductor y en Inicio: deslizándose desde un lado, fundiéndose con la de antes o con un pequeño zoom.", sk)
}

@Composable
private fun DisenoCard(where: String, o: Diseno.Op, on: Boolean, sk: Skin, modifier: Modifier, onClick: () -> Unit) {
    val p = sk.pal
    val shape = sk.r(16f)
    Column(modifier.then(if (on) Modifier.glow(p.glow, (16f * sk.round).dp, 26.dp, 0.dp, (-8).dp) else Modifier).press(feel = true) { onClick() }
        .clip(shape).background(hole(0.3f)).border(if (on) sk.b * 2 else sk.b, if (on) p.accent else p.line2, shape)
        .semantics { contentDescription = "Diseño ${o.name}" }.padding(10.dp + sk.b), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        DisenoMuestra(where, o.id, sk, Modifier.fillMaxWidth().height(138.dp))
        T(o.name, 14.4f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
        T(o.desc, 11.84f * sk.tk, p.muted, lh = 1.3f, maxLines = 2)
    }
}

/** Una pantalla de mentira con el diseño (un móvil pequeñito con los colores de ahora). */
@Composable
private fun DisenoMuestra(where: String, id: String, sk: Skin, modifier: Modifier) {
    val p = sk.pal
    val rd = sk.round
    Canvas(modifier) {
        val ph = size.height; val pw = min(size.width, ph * 0.56f)
        val x0 = (size.width - pw) / 2f
        val u = pw / 100f
        fun R(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 2f) = drawRoundRect(c, Offset(x0 + x * u, y * u), Size(w * u, h * u), CornerRadius(r * u * rd))
        fun RB(x: Float, y: Float, w: Float, h: Float, b: Brush, r: Float = 2f) = drawRoundRect(b, Offset(x0 + x * u, y * u), Size(w * u, h * u), CornerRadius(r * u * rd))
        fun C(x: Float, y: Float, r: Float, c: Color) = drawCircle(c, r * u, Offset(x0 + x * u, y * u))
        fun CB(x: Float, y: Float, r: Float, b: Brush) = drawCircle(b, r * u, Offset(x0 + x * u, y * u))
        fun grad(x: Float, y: Float, w: Float, h: Float) = Brush.linearGradient(listOf(p.accent, p.accent2), Offset(x0 + x * u, y * u), Offset(x0 + (x + w) * u, (y + h) * u))
        val H = ph / u
        // el móvil: su fondo con su luz
        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(x0, 0f, x0 + pw, ph), CornerRadius(9f * u))) }
        clipPath(shape) {
            drawRect(p.bg, Offset(x0, 0f), Size(pw, ph))
            drawRect(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.32f), Color.Transparent), Offset(x0 + 15f * u, 12f * u), 70f * u), Offset(x0, 0f), Size(pw, ph))
            drawRect(Brush.radialGradient(listOf(p.accent2.copy(alpha = 0.24f), Color.Transparent), Offset(x0 + 95f * u, 40f * u), 60f * u), Offset(x0, 0f), Size(pw, ph))
            val panel = p.panelBg; val line = ink(0.14f)
            fun title(y: Float) { R(8f, y, 58f, 7f, p.fg); R(8f, y + 10f, 34f, 4f, p.muted) }
            fun seek(y: Float) { R(8f, y, 84f, 2f, line, 1f); RB(8f, y, 44f, 2f, grad(8f, y, 44f, 2f), 1f) }
            fun play(y: Float) { C(30f, y, 3f, p.muted); CB(50f, y, 9f, grad(41f, y - 9f, 18f, 18f)); C(70f, y, 3f, p.muted) }
            when ("$where-$id") {
                "inicio-minimal" -> {
                    R(6f, 7f, 34f, 6f, ink(0.12f), 3f)
                    RB(6f, 19f, 60f, 8f, Brush.horizontalGradient(listOf(p.hi, p.accent), x0 + 6f * u, x0 + 66f * u))
                    R(6f, 34f, 88f, 40f, panel, 5f)
                    RB(11f, 39f, 22f, 22f, grad(11f, 39f, 22f, 22f), 3f)
                    R(37f, 43f, 36f, 5f, p.fg); R(37f, 52f, 24f, 4f, p.muted)
                    R(11f, 66f, 78f, 2f, line, 1f); RB(11f, 66f, 40f, 2f, grad(11f, 66f, 40f, 2f), 1f)
                    CB(84f, 49f, 7f, grad(77f, 42f, 14f, 14f))
                    R(6f, 80f, 88f, 44f, panel, 5f)
                    C(16f, 92f, 6f, p.accent.copy(alpha = 0.7f)); R(26f, 88f, 40f, 4f, p.fg); R(26f, 96f, 26f, 3f, p.muted)
                    R(11f, 106f, 78f, 12f, hole(0.3f), 3f)
                }
                "inicio-portada" -> {
                    RB(0f, 0f, 100f, 104f, Brush.linearGradient(listOf(p.accent, p.accent2, p.bg), Offset(x0, 0f), Offset(x0 + pw, 104f * u)), 0f)
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, p.bg), 60f * u, 104f * u), Offset(x0, 60f * u), Size(pw, 44f * u))
                    R(6f, 7f, 34f, 6f, hole(0.35f), 3f); C(91f, 10f, 4f, hole(0.35f))
                    R(6f, 62f, 30f, 3f, Color.White.copy(alpha = 0.7f)); R(6f, 68f, 66f, 9f, Color.White); R(6f, 81f, 36f, 4f, Color.White.copy(alpha = 0.7f))
                    RB(6f, 90f, 26f, 8f, grad(6f, 90f, 26f, 8f), 4f); R(35f, 90f, 22f, 8f, Color.White.copy(alpha = 0.16f), 4f)
                    R(6f, 108f, 88f, 34f, panel, 5f)
                    C(16f, 120f, 6f, p.accent.copy(alpha = 0.7f)); R(26f, 116f, 40f, 4f, p.fg); R(26f, 124f, 26f, 3f, p.muted)
                    R(6f, 148f, 88f, 24f, panel, 5f)
                }
                "inicio-clasico" -> {
                    R(6f, 7f, 34f, 6f, ink(0.12f), 3f); C(91f, 10f, 4f, ink(0.12f))
                    RB(6f, 19f, 46f, 10f, Brush.horizontalGradient(listOf(p.hi, p.accent, p.accent2), x0 + 6f * u, x0 + 52f * u))
                    R(6f, 32f, 32f, 4f, p.accent2.copy(alpha = 0.7f)); R(6f, 40f, 40f, 3f, p.muted)
                    C(76f, 30f, 17f, Color(0xFF0C0A12)); C(76f, 30f, 17f, p.accent.copy(alpha = 0.15f))
                    CB(76f, 30f, 6f, grad(70f, 24f, 12f, 12f))
                    R(0f, 53f, 100f, 6f, p.accent.copy(alpha = 0.22f), 0f)
                    R(6f, 64f, 88f, 42f, panel, 5f)
                    C(16f, 76f, 6f, p.accent.copy(alpha = 0.7f)); R(26f, 72f, 40f, 4f, p.fg); R(26f, 80f, 26f, 3f, p.muted)
                    R(11f, 90f, 78f, 11f, hole(0.3f), 3f)
                    R(6f, 112f, 88f, 30f, panel, 5f); R(6f, 148f, 88f, 26f, panel, 5f)
                }
                "np-sangre" -> {
                    drawRect(grad(0f, 0f, 100f, 100f), Offset(x0, 0f), Size(pw, 100f * u))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, p.bg), 62f * u, 100f * u), Offset(x0, 62f * u), Size(pw, 38f * u))
                    R(6f, 7f, 22f, 6f, hole(0.4f), 3f); C(91f, 10f, 4f, hole(0.4f))
                    title(104f); seek(128f); play(146f)
                }
                "np-vinilo" -> {
                    R(6f, 7f, 22f, 6f, hole(0.4f), 3f); C(91f, 10f, 4f, hole(0.4f))
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF1D1828), Color(0xFF050409)), Offset(x0 + 48f * u, 58f * u), 40f * u), 40f * u, Offset(x0 + 48f * u, 58f * u))
                    for (k in 0 until 6) drawCircle(Color.White.copy(alpha = 0.06f), (18f + k * 3.6f) * u, Offset(x0 + 48f * u, 58f * u), style = Stroke(0.6f * u))
                    CB(48f, 58f, 14f, grad(34f, 44f, 28f, 28f)); C(48f, 58f, 1.6f, Color(0xFF06050B))
                    drawLine(Color(0xFFC9C6D3), Offset(x0 + 92f * u, 18f * u), Offset(x0 + 74f * u, 52f * u), 2.4f * u, StrokeCap.Round)
                    C(92f, 18f, 4f, Color(0xFF8E8A99))
                    title(104f); seek(128f); play(146f)
                }
                "np-compacto" -> {
                    R(6f, 7f, 22f, 6f, hole(0.4f), 3f); C(91f, 10f, 4f, hole(0.4f))
                    RB(8f, 20f, 34f, 34f, grad(8f, 20f, 34f, 34f), 4f)
                    R(47f, 26f, 44f, 7f, p.fg); R(47f, 37f, 28f, 4f, p.muted)
                    seek(62f); play(78f)
                    for (k in 0 until 4) { R(8f, 94f + k * 17f, 84f, 13f, hole(0.3f), 3f); RB(10f, 96f + k * 17f, 9f, 9f, grad(10f, 96f, 9f, 9f), 2f); R(23f, 98f + k * 17f, 36f, 3f, p.fg.copy(alpha = 0.8f)) }
                }
                else -> {   // el reproductor de siempre
                    R(6f, 7f, 22f, 6f, hole(0.4f), 3f); C(91f, 10f, 4f, hole(0.4f))
                    RB(8f, 18f, 84f, 82f, grad(8f, 18f, 84f, 82f), 6f)
                    title(104f); seek(128f); play(146f)
                }
            }
            if (H > 168f) R(8f, 162f, 84f, 4f, ink(0.08f), 2f)
        }
        drawPath(shape, ink(0.16f), style = Stroke(max(1f, 0.8f * u)))
    }
}

// ================================================================ Inicio · Minimal y Portada
/** «Minimal»: el saludo en una línea y lo que suena, con sus botones. */
@Composable
internal fun HeroMini(top: JSONObject, sk: Skin, lite: Boolean) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HeroTopRow(top, sk, lite)
        val day = top.str("day").lowercase().replaceFirstChar { it.uppercase() }
        T(listOf(day, top.str("frag")).filter { it.isNotEmpty() }.joinToString(" "), 27f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, lh = 1.15f, ls = -0.03f, maxLines = 2,
            brush = Brush.horizontalGradient(listOf(p.hi, p.accent, p.accent2)))
        NowCard(sk)
    }
}

/** Lo que suena, en un recuadro: la portada, el título, por dónde va y los botones (tocarlo abre el reproductor). */
@Composable
internal fun NowCard(sk: Skin) {
    val p = sk.pal
    val t = Bar.track
    val k = rememberSongIn(t?.id)
    val dens = LocalDensity.current.density
    Column(Modifier.fillMaxWidth().panel(sk).spot("inicio-ahora").press(0.98f) { if (t != null) Ventanas.open("np") else Nativo.onUi("playAny", JSONObject()) }
        .semantics { contentDescription = if (t != null) "Abrir Ahora suena" else "Poner música" }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(76.dp).graphicsLayer { pasoIn(k(), 28f * dens) }) {
                if (t != null) Cover(t, sk, 76f, 14f)
                else Box(Modifier.fillMaxSize().clip(sk.r(14f)).background(Brush.linearGradient(listOf(p.accent, p.accent2))), contentAlignment = Alignment.Center) { Ico(D_PLAY, 28f, p.onAccent, fill = true) }
            }
            Column(Modifier.weight(1f).graphicsLayer { pasoIn(k(), 14f * dens) }) {
                T(if (t == null) "NADA SONANDO" else if (Bar.playing) "SUENA AHORA" else "EN PAUSA", 11.2f * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = 0.14f, maxLines = 1)
                T(t?.title ?: "Pon algo de música", 19f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, lh = 1.15f, ls = -0.02f, maxLines = 2)
                T(t?.artist ?: "O pídeselo a DJ Nova aquí abajo", 13.6f * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        if (t != null) {
            val dur = Bar.dur
            val f = if (dur > 0) (Bar.pos / dur).toFloat().coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(ink(0.1f))) {
                Box(Modifier.fillMaxWidth(max(0.001f, f)).height(4.dp).clip(CircleShape).background(p.grad))
            }
            NowButtons(sk, 56f, Modifier.fillMaxWidth())
        }
    }
}

/** Anterior, reproducir o pausar, y siguiente. */
@Composable
private fun NowButtons(sk: Skin, big0: Float, modifier: Modifier, onDark: Boolean = false) {
    val p = sk.pal
    val pl = Bar.playing
    val side = if (onDark) Color.White.copy(alpha = 0.85f) else p.muted
    // (6.2 beta 6 · con «Tamaño de los controles: grande», más grandes)
    val big = Uso.sz(big0, 1.18f); val sb = Uso.sz(40f, 1.3f); val si = Uso.sz(22f, 1.3f)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp, if (onDark) Alignment.Start else Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(sb.dp).clip(CircleShape).press(feel = true) { Player.prev() }.semantics { contentDescription = "Anterior" }, contentAlignment = Alignment.Center) { Ico(D_PREV, si, side, fill = true) }
        Box(Modifier.size(big.dp).spot("inicio-play").glow(p.glow, (big / 2f).dp, 22.dp, 0.dp, (-4).dp).clip(CircleShape).background(p.grad).press(0.9f, feel = true) { Player.toggle() }
            .semantics { contentDescription = if (pl) "Pausar" else "Reproducir" }, contentAlignment = Alignment.Center) { Ico(if (pl) D_PAUSE else D_PLAY, big * 0.36f, p.onAccent, fill = true) }
        Box(Modifier.size(sb.dp).clip(CircleShape).press(feel = true) { Player.next(false) }.semantics { contentDescription = "Siguiente" }, contentAlignment = Alignment.Center) { Ico(D_NEXT, si, side, fill = true) }
    }
}

/** La portada grande de lo que suena (o, sin ella, su degradado), lista para dibujar. */
@Composable
private fun bigArt(t: UiTrack?): ImageBitmap? {
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    return big
}

/** «Portada»: el fondo de Inicio, la portada de lo que suena muy desenfocada. */
@Composable
internal fun HomeCoverBg(sk: Skin) {
    val p = sk.pal
    val t = Bar.track
    val big = bigArt(t)
    val dens = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value * dens; val h = maxHeight.value * dens
        val soft = if (big != null && t != null) remember(big, w, h) { blurredCover(t.id + "|inicio", big, w, h, 46f * dens) } else null
        if (soft != null) Image(soft, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (UiState.look.amoled) 0.3f else 0.55f }, contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.22f), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(if (p.light) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.15f), p.bg.copy(alpha = 0.75f)))))
    }
}

/** «Portada»: arriba, la portada de lo que suena de lado a lado, que se funde con el fondo, y encima lo que suena. */
@Composable
internal fun HeroCover(top: JSONObject, sk: Skin, lite: Boolean) {
    val p = sk.pal
    val t = Bar.track
    val big = bigArt(t)
    val k = rememberSongIn(t?.id)
    val dens = LocalDensity.current.density
    // (de lado a lado y hasta arriba del todo: por encima de los márgenes de la lista)
    Box(Modifier.fillMaxWidth().layout { m, c ->
        val ex = 16.dp.roundToPx(); val up = 26.dp.roundToPx()
        val w = c.maxWidth + 2 * ex
        val h = (w * 1.12f).roundToInt()
        val pl = m.measure(Constraints.fixed(w, h))
        layout(c.maxWidth, max(0, h - up)) { pl.place(-ex, -up) }
    }) {
        Box(Modifier.fillMaxSize().spot("inicio-portada")
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black, 0.58f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }
            .press(0.99f) { if (t != null) Ventanas.open("np") else Nativo.onUi("playAny", JSONObject()) }
            .semantics { contentDescription = if (t != null) "Abrir Ahora suena" else "Poner música" }) {
            Box(Modifier.fillMaxSize().graphicsLayer { pasoIn(k(), 40f * dens) }) {
                if (big != null) Image(big, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else {
                    val h = t?.hue ?: UiState.look.h
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(hsl(h, .78f, .52f), hsl(h + 60f, .7f, .24f), p.bg))))
                }
            }
            // (para que se lea lo de encima)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.4f), 0.22f to Color.Transparent, 0.42f to Color.Transparent, 0.75f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.75f))))
        }
        HeroTopRow(top, sk, lite, Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 30.dp).graphicsLayer { pasoIn(k(), 16f * dens) },
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val when0 = listOf(top.str("day"), top.str("frag")).filter { it.isNotEmpty() }.joinToString(" · ").uppercase()
            T(if (t == null) when0 else if (Bar.playing) "SUENA AHORA · $when0" else "EN PAUSA · $when0", 11.2f * sk.tk, Color.White.copy(alpha = 0.8f), family = Mono, weight = FontWeight.SemiBold, ls = 0.14f, maxLines = 1)
            T(t?.title ?: top.str("day").lowercase().replaceFirstChar { it.uppercase() }, 34f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, lh = 1.05f, ls = -0.035f, maxLines = 2)
            T(t?.artist ?: top.str("hint"), 15f * sk.tk, Color.White.copy(alpha = 0.8f), weight = FontWeight.SemiBold, maxLines = 2)
            if (t != null) NowButtons(sk, 52f, Modifier.padding(top = 6.dp), onDark = true)
            else Box(Modifier.padding(top = 6.dp)) { HBtn("Poner música", sk, primary = true) { Nativo.onUi("playAny", JSONObject()) } }
        }
    }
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
            withFrameNanos { n -> if (last != 0L) ang.floatValue = (ang.floatValue + (n - last) / 1e9f * 200f * spin.value) % 360f; last = n }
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
