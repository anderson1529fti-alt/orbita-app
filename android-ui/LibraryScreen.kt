package __PACKAGE__

import android.graphics.BlurMaskFilter
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Popup
import com.getcapacitor.JSArray
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.floor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---------------------------------------------------------------- el aspecto de Órbita (los mismos valores que su CSS)
internal val Body = FontFamily(
    Font(R.font.figtree_400, FontWeight.Normal), Font(R.font.figtree_500, FontWeight.Medium), Font(R.font.figtree_600, FontWeight.SemiBold),
    Font(R.font.figtree_700, FontWeight.Bold), Font(R.font.figtree_800, FontWeight.ExtraBold)
)
internal val Display = FontFamily(Font(R.font.unbounded_500, FontWeight.Medium), Font(R.font.unbounded_700, FontWeight.Bold), Font(R.font.unbounded_900, FontWeight.Black))
internal val Mono = FontFamily(Font(R.font.plexmono_400, FontWeight.Normal), Font(R.font.plexmono_500, FontWeight.Medium), Font(R.font.plexmono_600, FontWeight.SemiBold))

internal fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Color = Color.hsl(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f), a.coerceIn(0f, 1f))

/**
 * Los colores de la app: los fijos y los que salen del color del momento (o de la portada). 6.2 · «Tu Órbita»: el segundo
 * color se aparta [d2] grados del principal (−45, el de siempre); con [nh] (de 0 a 360), los fondos y los textos grises se
 * tiñen de ese tono con fuerza [ns] (0: grises sin color); con −1, los violetas de siempre. [glass]: recuadros de cristal.
 */
internal class Pal(val h: Float, val s: Float, glowK: Float, black0: Boolean, val d2: Float = -45f, nh: Float = -1f, ns: Float = 1f, val glass: Boolean = false,
                   /** 6.2 beta 8 · el modo claro: el fondo y los recuadros claros, las letras oscuras. */
                   val light: Boolean = false) {
    private val black = black0 && !light
    /** 6.2 · un tema de «Tu Órbita» (fondos y textos teñidos): sus recuadros llevan además un velo de sus dos colores. */
    val tint = nh >= 0f
    // (el modo claro: los grises, del tono del tema si los tiñe; si no, de un violeta muy suave)
    private val lh = if (tint) nh else 262f
    private val lsn = if (tint) ns else 0.75f
    val fg = if (light) hsl(lh, 0.5f * lsn, 0.11f) else if (tint) hsl(nh, ns, 0.975f) else Color(0xFFF7F2FF)
    val muted = if (light) hsl(lh, 0.16f * lsn, 0.37f) else if (tint) hsl(nh, 0.36f * ns, 0.74f) else Color(0xFFACA2CB)
    val faint = if (light) hsl(lh, 0.1f * lsn, 0.55f) else if (tint) hsl(nh, 0.16f * ns, 0.484f) else Color(0xFF71688F)
    val line = if (light) Color(0xFF1C1530).copy(alpha = 0.09f) else Color.White.copy(alpha = 0.08f)
    val line2 = if (light) Color(0xFF1C1530).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.17f)
    val bg = if (light) hsl(lh, 0.5f * lsn, 0.955f) else if (black) Color.Black else if (tint) hsl(nh, 0.375f * ns, 0.031f) else Color(0xFF06050B)
    val panelSolid = if (light) hsl(lh, 0.6f * lsn, 0.99f) else if (tint) (if (black) hsl(nh, 0.31f * ns, 0.051f) else hsl(nh, 0.42f * ns, 0.094f)) else if (black) Color(0xFF0B0911) else Color(0xFF130E22)
    /** El fondo del recuadro normal (algo transparente; con cristal, mucho más). */
    val panelBg = if (light) (if (glass) Color.White.copy(alpha = 0.5f) else hsl(lh, 0.6f * lsn, 0.995f, 0.84f))
        else if (glass) hsl(if (tint) nh else 255f, (if (tint) 0.35f * ns else 0.35f), 0.16f, if (black) 0.5f else 0.36f)
        else if (tint) (if (black) hsl(nh, 0.29f * ns, 0.055f, 0.92f) else hsl(nh, 0.41f * ns, 0.1f, 0.8f)) else if (black) Color(0xEB0C0A12) else Color(0xCC140F24)
    /** El fondo de los recuadros «con luz» (con cristal, transparente también). */
    val panelLit = if (light) (if (glass) Color.White.copy(alpha = 0.62f) else panelSolid)
        else if (glass) hsl(if (tint) nh else 255f, (if (tint) 0.4f * ns else 0.4f), 0.15f, if (black) 0.62f else 0.48f) else panelSolid
    /** La barra de abajo: la canción y las pestañas. */
    val barBg = if (light) hsl(lh, 0.55f * lsn, 0.985f, if (glass) 0.8f else 0.95f)
        else if (black) Color.Black.copy(alpha = 0.96f) else if (glass) hsl(if (tint) nh else 254f, if (tint) 0.48f * ns else 0.48f, 0.06f, 0.8f)
        else if (tint) hsl(nh, 0.48f * ns, 0.053f, 0.94f) else Color(0xF00A0714)
    val navBg = if (light) hsl(lh, 0.5f * lsn, 0.975f, if (glass) 0.86f else 0.97f)
        else if (black) Color.Black else if (glass) hsl(if (tint) nh else 252f, if (tint) 0.45f * ns else 0.45f, 0.05f, 0.86f)
        else if (tint) hsl(nh, 0.45f * ns, 0.043f, 0.97f) else Color(0xF7080610)
    val onAccent = if (light) Color.White else if (tint) hsl(nh, 0.56f * ns, 0.07f) else Color(0xFF14081C)
    val bad = if (light) Color(0xFFD7263D) else Color(0xFFFF6B81)
    val good = if (light) Color(0xFF0E9A63) else Color(0xFF5EE6A8)
    // (sin color, como en «Monochrome», el principal es casi blanco: un gris medio se veía apagado; con el modo claro, casi negro)
    private val lift = 0.18f * (1f - s / 0.15f).coerceIn(0f, 1f)
    val accent = if (light) hsl(h, s * 0.92f, 0.47f - 0.5f * lift) else hsl(h, s * 0.96f, 0.64f + lift)
    val accent2 = if (light) hsl(h + d2, s * 0.88f, 0.5f - 0.5f * lift) else hsl(h + d2, s * 0.92f, 0.66f + lift)
    val wash = if (light) hsl(h, s * 0.96f, 0.55f, 0.13f) else hsl(h, s * 0.96f, 0.60f, 0.18f)
    val glow = if (light) hsl(h, s * 0.96f, 0.58f, 0.26f * glowK) else hsl(h, s * 0.96f, 0.60f + lift, 0.42f * glowK)
    /** 6.2 b4 · el velo de color de los recuadros de un tema (de una esquina, el principal; de la otra, el segundo) y su borde. */
    private val veil = (0.55f + 0.4f * glowK).coerceIn(0.55f, 1.15f)
    val washA = hsl(h, s * 0.95f, 0.56f, (if (light) 0.11f else 0.15f) * veil)
    val washB = hsl(h + d2, s * 0.92f, 0.56f, (if (light) 0.08f else 0.11f) * veil)
    val edgeA = if (light) hsl(h, s * 0.95f, 0.5f, 0.34f * veil) else hsl(h, s * 0.95f, 0.66f + lift, 0.34f * veil)
    val edgeB = if (light) hsl(h + d2, s * 0.92f, 0.52f, 0.26f * veil) else hsl(h + d2, s * 0.92f, 0.66f + lift, 0.26f * veil)
    /** El degradado de los botones principales (100 grados, casi horizontal). */
    val grad: Brush get() = Brush.horizontalGradient(listOf(accent, accent2))
    /** 6.2 beta 8 · el blanco del principio de los títulos con degradado (con el modo claro, el color de las letras). */
    val hi: Color get() = if (light) fg else Color.White
}

/**
 * 6.2 beta 8 · Lo que no sale de los colores del tema y cambia con el modo claro: los huecos y las pastillas (en oscuro, un
 * negro transparente; en claro, un blanco), las sombras (en claro, mucho más suaves) y los velos de luz sobre un recuadro
 * (en claro, de sombra). Lo de encima de una portada o de un fondo oscuro no cambia.
 */
internal val claro: Boolean get() = UiState.look.light
/** Lo que siempre va sobre fondo oscuro (el despertador, el resumen del año, la bienvenida, el visualizador a pantalla
 *  completa): con los colores del modo oscuro aunque esté puesto el claro. */
internal fun Skin.dark(): Skin {
    if (!pal.light) return this
    val l = UiState.look
    return Skin(Pal(pal.h, l.s, l.glowK, false, pal.d2, if (l.nh >= 0f) pal.h else -1f, l.ns, l.glass, false), round, tk, titles, b)
}
internal fun hole(a: Float): Color = if (claro) Color.White.copy(alpha = (0.3f + a * 1.6f).coerceAtMost(0.92f)) else Color.Black.copy(alpha = a)
internal fun shadow(a: Float): Color = if (claro) Color(0xFF2B2140).copy(alpha = a * 0.22f) else Color.Black.copy(alpha = a)
internal fun ink(a: Float): Color = if (claro) Color(0xFF1C1530).copy(alpha = a * 0.8f) else Color.White.copy(alpha = a)

/** Los colores de un aspecto (con el tono, la intensidad y el segundo color que se le digan: los que se están animando). */
internal fun palOf(look: UiLook, h: Float = look.h, s: Float = look.s, d2: Float = look.d2): Pal =
    // (el tinte de los fondos va con el color principal: mientras este cambia poco a poco, el tinte también)
    Pal(h, s, look.glowK, look.black, d2, if (look.nh >= 0f) ((h % 360f) + 360f) % 360f else look.nh, look.ns, look.glass, look.light)

internal class Skin(val pal: Pal, val round: Float, val tk: Float, val titles: String, val b: Dp) {
    // b: el grosor de un borde de «1 px» de la web (el navegador lo dibuja con píxeles enteros del móvil)
    val display: FontFamily get() = when (titles) { "limpia" -> Body; "retro" -> Mono; else -> Display }
    /** El peso «muy negro» de los títulos, según la letra elegida (como hace el navegador con lo que hay). */
    val displayWeight: FontWeight get() = when (titles) { "limpia" -> FontWeight.ExtraBold; "retro" -> FontWeight.SemiBold; else -> FontWeight.Black }
    fun r(px: Float): RoundedCornerShape = RoundedCornerShape((px * round).dp)
}

/** Texto con las medidas de la web: tamaño en «px» de CSS (no cambia con el tamaño de letra del móvil), interlineado y espaciado. */
@Composable
internal fun T(
    text: String, size: Float, color: Color, modifier: Modifier = Modifier, family: FontFamily = Body, weight: FontWeight = FontWeight.Normal,
    lh: Float = 1.45f, ls: Float = 0f, maxLines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start, brush: Brush? = null, num: Boolean = false
) {
    BasicText(text, modifier.lines(size * lh), style = style(size, color, family, weight, lh, ls, align, brush, num), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/**
 * El alto que ocupa el texto en la web: cada renglón mide justo lo que dice su CSS (con decimales). Android solo sabe
 * hacer renglones de píxeles enteros, y en un texto de varios renglones (o en una pantalla larga) eso se va sumando.
 */
internal fun Modifier.lines(lineDp: Float): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val exact = lineDp * density
    val each = maxOf(1f, exact.roundToInt().toFloat())
    val n = maxOf(1, (p.height / each).roundToInt())
    val hgt = maxOf(1, (n * exact).roundToInt())
    layout(p.width, hgt) { p.place(0, (hgt - p.height) / 2) }
}

@Composable
internal fun style(size: Float, color: Color, family: FontFamily = Body, weight: FontWeight = FontWeight.Normal, lh: Float = 1.45f, ls: Float = 0f, align: TextAlign = TextAlign.Start, brush: Brush? = null, num: Boolean = false): TextStyle {
    val d = LocalDensity.current
    // el renglón, en píxeles enteros del móvil (el más cercano a lo que dice el CSS; Android, si no, redondea hacia arriba)
    val linePx = maxOf(1f, (size * lh * d.density).roundToInt().toFloat()) - 0.02f
    val base = TextStyle(
        fontSize = with(d) { size.dp.toSp() }, fontFamily = family, fontWeight = weight,
        lineHeight = with(d) { (linePx / d.density).dp.toSp() }, letterSpacing = if (ls == 0f) TextUnit.Unspecified else ls.em, textAlign = align,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        // las letras se colocan con fracciones de píxel, como hace el navegador (si no, los textos salen algo más estrechos o anchos)
        textMotion = TextMotion.Animated,
        // 7.0 · [num]: cifras de ancho fijo (lo que cambia mientras se mira: horas, tiempos, BPM, porcentajes, cuentas),
        // para que los números no bailen al cambiar (la letra de máquina ya las tiene así)
        fontFeatureSettings = if (num && family != Mono) "tnum" else null
    )
    return if (brush != null) base.copy(brush = brush) else base.copy(color = color)
}

/** Un icono de la app: el mismo dibujo (trazado SVG de 24 × 24) que usa la web. */
@Composable
internal fun Ico(path: String, size: Float, color: Color, modifier: Modifier = Modifier, fill: Boolean = false, sw: Float = 2f, round: Boolean = true) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size.dp)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = Offset.Zero) {
            if (fill) drawPath(p, color)
            else drawPath(p, color, style = Stroke(width = sw, cap = if (round) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round))
        }
    }
}

private const val I_HEART = "M12 20s-7.5-4.6-9.2-9.3C1.7 7.5 3.8 4.5 7 4.5c2 0 3.4 1.1 5 3 1.6-1.9 3-3 5-3 3.2 0 5.3 3 4.2 6.2C19.5 15.4 12 20 12 20z"
private const val I_EDIT = "M4 20h4L19 9l-4-4L4 16z"
private const val I_TRASH = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"
private const val I_PLUS = "M12 5v14M5 12h14"
private const val I_SEARCH = "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0M20 20l-4-4"
private const val I_DOWN = "M6 9l6 6 6-6"

/** El brillo de color de debajo de los botones principales (la sombra de CSS: desplazada, difuminada y encogida). */
internal fun Modifier.glow(color: Color, radius: Dp, blur: Dp, dy: Dp, spread: Dp): Modifier = drawBehind { brilla(color, radius, blur, dy, spread) }
/** (lo mismo, al dibujar: para el brillo de lo que se enciende poco a poco) */
internal fun DrawScope.brilla(color: Color, radius: Dp, blur: Dp, dy: Dp = 0.dp, spread: Dp = 0.dp) {
    if (color.alpha <= 0.01f) return
    // como una sombra de CSS: solo se ve por fuera de la caja (aunque la caja sea medio transparente)
    val own = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius.toPx()))) }
    clipPath(own, ClipOp.Difference) {
        drawIntoCanvas { c ->
            val br = maxOf(1f, blur.toPx() * 0.5f)
            val s = spread.toPx()
            val r = maxOf(0f, radius.toPx() + s)
            val l = -s; val t = dy.toPx() - s; val rr = size.width + s; val b = size.height + dy.toPx() + s
            // (en una caja grande, la sombra se dibuja en nueve trozos de una pequeña: el mismo difuminado, sin pedirle a la
            // tarjeta gráfica una imagen tan grande como la caja, que en un recuadro muy alto no cabe)
            if (!Sombras.draw(c.nativeCanvas, color.toArgb(), br, r, l, t, rr, b)) {
                val p = Paint()
                val fp = p.asFrameworkPaint()
                fp.isAntiAlias = true
                fp.color = color.toArgb()
                fp.maskFilter = BlurMaskFilter(br, BlurMaskFilter.Blur.NORMAL)
                c.drawRoundRect(l, t, rr, b, r, r, p)
            }
        }
    }
}

/** Las sombras difuminadas de las cajas grandes, en nueve trozos (como hace el propio Android con los rectángulos redondeados). */
internal object Sombras {
    private val cache = object : LinkedHashMap<String, android.graphics.Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, android.graphics.Bitmap>?): Boolean = size > 24
    }
    private val bp = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    /** false si la caja es pequeña (entonces se dibuja tal cual). */
    fun draw(c: android.graphics.Canvas, argb: Int, blurR: Float, r: Float, l: Float, t: Float, rr: Float, b: Float): Boolean {
        val m = kotlin.math.ceil(blurR * 2.2f + 2f).toInt()
        val ri = kotlin.math.ceil(r).toInt()
        val edge = ri + m
        val n = edge * 2 + 2
        if (rr - l < n * 1.5f || b - t < n * 1.5f || (rr - l) * (b - t) < 1_500_000f) return false
        val key = "$argb|$blurR|$r"
        val bmp = synchronized(cache) { cache[key] } ?: run {
            val bm = android.graphics.Bitmap.createBitmap(n + 2 * m, n + 2 * m, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bm)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.color = argb; p.maskFilter = BlurMaskFilter(blurR, BlurMaskFilter.Blur.NORMAL)
            cv.drawRoundRect(m.toFloat(), m.toFloat(), (n + m).toFloat(), (n + m).toFloat(), r, r, p)
            synchronized(cache) { cache[key] = bm }; bm
        }
        // la imagen pequeña: la caja de n × n con su sombra alrededor (m); se estira por su centro
        val W = bmp.width; val H = bmp.height
        val ce = edge + m          // (de la imagen: lo que ocupa cada esquina, sombra incluida)
        val L = l - m; val T = t - m; val R = rr + m; val B = b + m
        fun part(sx0: Int, sy0: Int, sx1: Int, sy1: Int, dx0: Float, dy0: Float, dx1: Float, dy1: Float) {
            if (dx1 <= dx0 || dy1 <= dy0) return
            c.drawBitmap(bmp, android.graphics.Rect(sx0, sy0, sx1, sy1), android.graphics.RectF(dx0, dy0, dx1, dy1), bp)
        }
        val cx0 = ce; val cx1 = W - ce; val cy0 = ce; val cy1 = H - ce
        part(0, 0, cx0, cy0, L, T, L + ce, T + ce)
        part(cx1, 0, W, cy0, R - ce, T, R, T + ce)
        part(0, cy1, cx0, H, L, B - ce, L + ce, B)
        part(cx1, cy1, W, H, R - ce, B - ce, R, B)
        part(cx0, 0, cx1, cy0, L + ce, T, R - ce, T + ce)
        part(cx0, cy1, cx1, H, L + ce, B - ce, R - ce, B)
        part(0, cy0, cx0, cy1, L, T + ce, L + ce, B - ce)
        part(cx1, cy0, W, cy1, R - ce, T + ce, R, B - ce)
        part(cx0, cy0, cx1, cy1, L + ce, T + ce, R - ce, B - ce)
        return true
    }
}

/** Al tocar, los botones se hunden un poco y, al soltarlos, rebotan (un poco más grandes y a su tamaño, como en la web);
 *  con [feel], además vibran un poco (los de la música, las pestañas y el corazón). */
@Composable
internal fun Modifier.press(scale: Float = 0.94f, enabled: Boolean = true, feel: Boolean = false, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val k = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(src) {
        src.interactions.collect { i ->
            when (i) {
                // 7.0 · según «Tu forma de usarla»: con «suaves» se hunde menos y vuelve sin rebote; con «intensas», más
                is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                    if (feel) Toque.tick()
                    val lv = Mov.nivel()
                    if (lv > 0) launch { k.animateTo(1f - (1f - scale) * (if (lv == 1) 0.5f else if (lv == 3) 1.4f else 1f), tween(90)) }
                }
                is androidx.compose.foundation.interaction.PressInteraction.Release, is androidx.compose.foundation.interaction.PressInteraction.Cancel -> {
                    val lv = Mov.nivel(); val from = k.value
                    if (lv == 0) k.snapTo(1f)
                    else if (lv == 1) launch { k.animateTo(1f, tween(160, easing = CURVA)) }
                    else { val up = if (lv == 3) 1.07f else 1.04f; val ms = if (lv == 3) 360 else 300
                        launch { k.animateTo(1f, androidx.compose.animation.core.keyframes { durationMillis = ms; from at 0; up at ms * 55 / 100; 1f at ms }) } }
                }
            }
        }
    }
    return this.graphicsLayer { val v = if (enabled) k.value else 1f; scaleX = v; scaleY = v }.clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

@Composable
internal fun Btn(text: String, sk: Skin, modifier: Modifier = Modifier, primary: Boolean = false, small: Boolean = false, enabled: Boolean = true, icon: String? = null, onClick: () -> Unit) {
    val p = sk.pal
    val shape = sk.r(if (small) 11f else 14f)
    var m = modifier
    if (primary) m = m.glow(p.glow, ((if (small) 11f else 14f) * sk.round).dp, 30.dp, 10.dp, (-10).dp)
    m = m.press(enabled = enabled, onClick = onClick).clip(shape)
    m = if (primary) m.background(p.grad) else m.background(ink(0.04f)).border(sk.b, p.line2, shape)
    Row(m.graphicsLayer { alpha = if (enabled) 1f else 0.5f }.padding(horizontal = (if (small) 13.dp else 18.dp) + sk.b, vertical = (if (small) 8.dp else 12.dp) + sk.b),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (icon != null) Ico(icon, 18f, if (primary) p.onAccent else p.fg, sw = 2.4f)
        T(text, (if (small) 13.6f else 15f) * sk.tk, if (primary) p.onAccent else p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
    }
}

// ---------------------------------------------------------------- portadas
private val needQueue = ArrayList<String>()
private val needHandler = Handler(Looper.getMainLooper())
private val needFlush = Runnable {
    if (needQueue.isEmpty()) return@Runnable
    val a = JSArray()
    for (id in needQueue) a.put(id)
    needQueue.clear()
    UiState.send("needCovers") { it.put("ids", a) }
}

/** La portada de una canción la guarda la app: se pide una vez, junto con las de las filas vecinas. */
private fun needCover(id: String) {
    if (!UiState.asked.add(id)) return
    needQueue.add(id)
    needHandler.removeCallbacks(needFlush)
    needHandler.postDelayed(needFlush, 40)
}

@Composable
internal fun Cover(t: UiTrack, sk: Skin, side: Float = 46f, rad: Float = 10f) {
    val shape = sk.r(rad)
    val bmp = if (t.cover) UiState.covers[t.id] else null
    if (t.cover && bmp == null) LaunchedEffect(t.id) { needCover(t.id) }
    val luz = revela(t.id, bmp != null)
    Box(Modifier.size(side.dp).clip(shape), contentAlignment = Alignment.Center) {
        if (bmp == null || luz.falta) {
            // sin portada: la inicial sobre un degradado con el color de la canción
            val h = t.hue
            Box(Modifier.fillMaxSize()
                .background(Brush.linearGradient(listOf(hsl(h, 0.75f, 0.50f), hsl(h + 60f, 0.70f, 0.26f))))
                .drawBehind {
                    val c = Offset(size.width * 0.30f, size.height * 0.25f)
                    drawRect(Brush.radialGradient(0f to hsl(h + 40f, 0.90f, 0.70f, 0.9f), 0.55f to Color.Transparent, center = c, radius = size.width * 1.03f))
                }, contentAlignment = Alignment.Center) {
                T((t.title.trim().take(1).ifEmpty { "♪" }).uppercase(), 16.8f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, lh = 1f)
            }
        }
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize().revelado(luz), contentScale = ContentScale.Crop)
    }
}

// ---------------------------------------------------------------- una fila
@Composable
private fun TrackRow(t: UiTrack, playing: Boolean, sk: Skin, onPlay: () -> Unit) {
    val p = sk.pal
    val shape = sk.r(12f)
    var armed by remember(t.id) { mutableStateOf(false) }; val pregunto = remember(t.id) { booleanArrayOf(false) }
    if (armed) { pregunto[0] = true; LaunchedEffect(t.id) { delay(3000); armed = false } }
    // (9.0 · la que suena se enciende poco a poco, y al pasar a otra se apaga)
    val luz = remember(t.id) { Animatable(if (playing) 1f else 0f) }; val viva by remember(t.id) { derivedStateOf { luz.value > 0f } }
    if (playing || viva) LaunchedEffect(playing) { luz.animateTo(if (playing) 1f else 0f, tween(Mov.ms(Mov.nivel(), 380), easing = CURVA)) }
    var m = Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(shape)
    if (viva) m = m.drawBehind {
        val k = luz.value; val w = sk.b.toPx()
        drawRect(Brush.horizontalGradient(0f to p.wash, 0.7f to Color.Transparent), alpha = k)
        drawRoundRect(p.accent.copy(alpha = 0.25f * k), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius((12f * sk.round).dp.toPx() - w / 2), style = Stroke(w))
    }
    Row(m.padding(horizontal = 6.dp + sk.b, vertical = 5.dp + sk.b), verticalAlignment = Alignment.CenterVertically) {
        // la canción (tocar = ponerla)
        Row(Modifier.weight(1f).press(0.98f, onClick = onPlay).padding(horizontal = 2.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Cover(t, sk)
                if (viva) Box(Modifier.matchParentSize().graphicsLayer { alpha = luz.value }.clip(sk.r(10f)).background(Color(0x80000000)), contentAlignment = Alignment.Center) { Sonando(Color.White, Bar.playing, Modifier.size(21.dp, 18.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                TitleLine({ T(t.title, 15f * sk.tk, if (playing) p.accent else p.fg, weight = FontWeight.ExtraBold, maxLines = 1) }) {
                    if (t.demo) Pill("Demo", p.muted, p.line2, sk)
                    if (t.mine) Pill("Mi voz", p.good, p.good, sk)
                }
                T(t.sub, 13.44f * sk.tk, p.muted, maxLines = 1)
            }
        }
        Spacer(Modifier.width(10.dp))
        T(fmt(t.dur), 12.8f * sk.tk, p.muted, Modifier.width(46.dp), family = Mono, align = TextAlign.End, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        if (armed && !t.demo) {
            // segundo toque para confirmar (como en la app). Ocupa el sitio del corazón y los dos botones: nada se mueve
            Box(Modifier.width(84.dp).height(34.dp).asoma(1f), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.height(34.dp).press { armed = false; UiState.send("del") { it.put("id", t.id) } }.clip(sk.r(10f)).border(sk.b, p.bad, sk.r(10f)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    T("¿Borrar?", 12.8f * sk.tk, p.bad, weight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
        } else {
            Box(Modifier.size(34.dp).asoma(nuevo = pregunto[0]).semantics { contentDescription = if (t.liked) "Quitar de favoritas" else "Favorita" }.press(0.85f, feel = true) { UiState.send("like") { it.put("id", t.id) } }, contentAlignment = Alignment.Center) {
                HeartIco(I_HEART, t.liked, t.id, 18f, p.accent, p.muted)
            }
            Spacer(Modifier.width(10.dp))
            if (t.demo) Spacer(Modifier.width(40.dp))
            else Row(Modifier.width(40.dp).asoma(nuevo = pregunto[0])) {
                Box(Modifier.width(20.dp).height(34.dp).semantics { contentDescription = "Editar canción y portada" }.press(0.85f) { UiState.send("edit") { it.put("id", t.id) } }, contentAlignment = Alignment.Center) { Ico(I_EDIT, 16f, p.muted) }
                Box(Modifier.width(20.dp).height(34.dp).semantics { contentDescription = if (t.dev) "Quitar de Órbita (no borra el archivo)" else "Borrar" }.press(0.85f) { armed = true }, contentAlignment = Alignment.Center) { Ico(I_TRASH, 16f, p.muted) }
            }
        }
    }
}

/**
 * El título y sus etiquetas («Demo», «Mi voz»), como en la web: primero cabe el título; las etiquetas se quedan con
 * lo que sobre (y si no sobra sitio para que se lean, no salen).
 */
@Composable
private fun TitleLine(title: @Composable () -> Unit, tags: @Composable () -> Unit) {
    Layout(content = {
        Box { title() }
        Row(verticalAlignment = Alignment.CenterVertically) { tags() }
    }) { measurables, constraints ->
        val max = constraints.maxWidth
        val t = measurables[0].measure(Constraints(0, max, 0, constraints.maxHeight))
        val rest = if (max == Constraints.Infinity) Constraints.Infinity else max - t.width
        val g = if (rest >= 36.dp.roundToPx()) measurables[1].measure(Constraints(0, rest, 0, constraints.maxHeight)) else null
        val h = maxOf(t.height, g?.height ?: 0)
        layout(t.width + (g?.width ?: 0), h) {
            t.place(0, (h - t.height) / 2)
            g?.place(t.width, (h - g.height) / 2)
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, border: Color, sk: Skin) {
    Box(Modifier.padding(start = 7.dp).border(sk.b, border, RoundedCornerShape(999.dp)).padding(horizontal = 7.dp + sk.b, vertical = 2.dp + sk.b)) {
        T(text.uppercase(), 9.92f * sk.tk, color, family = Mono, weight = FontWeight.SemiBold, ls = 0.1f, lh = 1.3f, maxLines = 1)
    }
}

private fun fmt(s: Double): String {
    if (s.isNaN() || s.isInfinite() || s <= 0) return "0:00"
    val r = Math.round(s)
    return (r / 60).toString() + ":" + (r % 60).toString().padStart(2, '0')
}

// ---------------------------------------------------------------- la pantalla
/** El aspecto del momento (color, esquinas, tamaño de letra…), para cualquier pantalla. */
@Composable
internal fun rememberSkin(): Skin {
    // (9.0 · la misma para todas las pantallas, y de una vez: el paso de unos colores a otros lo hace la ola de [Muda])
    val look = UiState.look; val dens = LocalDensity.current.density
    return remember(look, dens) { Pieles.de(look, dens) }
}
private object Pieles {
    private var look: UiLook? = null; private var dens = 0f; private var sk: Skin? = null
    fun de(l: UiLook, d: Float): Skin {
        sk?.let { if (look == l && dens == d) return it }
        return Skin(palOf(l), l.round, l.tk, l.titles, (maxOf(1f, floor(d)) / d).dp).also { sk = it; look = l; dens = d }
    }
}

/** La pantalla nativa que toca. */
@Composable
fun OrbitaScreens() {
    val scr = UiState.screen
    // (8.1 · para las pruebas: que las animaciones de las pantallas miran la escala de Órbita, [Escala])
    LaunchedEffect(Unit) { Escala.visto = coroutineContext[androidx.compose.ui.MotionDurationScale] === Escala }
    // 7.0 · la pantalla que llega entra del lado de su pestaña, según «Tu forma de usarla». 9.0 · y la de antes no desaparece de golpe:
    // se aparta hacia el otro lado y se apaga mientras llega la nueva (ver [Pila])
    val q = remember { Traslado() }; remember(scr) { q.pasa(scr); 0 }
    @Suppress("UNUSED_VARIABLE") val v = q.ver
    val t = q.t; val lv = q.lv; val r = q.rumbo; val sola = q.son.size == 1
    LaunchedEffect(t) { if (t.value < 1f) t.animateTo(1f, tween(Mov.ms(lv, 300), easing = LinearEasing)); q.llega(t) }
    // (el teclado de la que se va, abajo en cuanto se cambia)
    val foco = LocalFocusManager.current; DisposableEffect(scr) { if (q.son.size > 1) foco.clearFocus(true); onDispose { } }
    for (h in q.son) key(h.n) {
        remember { if (!Intro.up) Cascada.enter(); 0 }
        Box(Modifier.fillMaxSize().pasoDePantalla({ t.value }, lv, r, h.va, sola).then(if (h.va) Modifier.yaNo() else Modifier)) { OrbitaScreen(h.id) }
    }
}

/** 9.0 · Las pantallas que se ven (la de ahora y, un momento, debajo, la que se va) y cómo va el paso de una a otra. */
private class Traslado {
    var ver by mutableIntStateOf(0); private set
    var son = listOf<Puesta>(); private set
    var rumbo = Rumbo(0f, 1f); private set
    var lv = 0; private set
    var t = Animatable(1f); private set
    private var n = 0
    fun pasa(scr: String) {
        val de = son.lastOrNull()?.id ?: ""; if (de == scr) return
        lv = Mov.nivel(); rumbo = Pila.rumbo(Uso.tabs().map { it.id }, de, scr)
        t = Animatable(if (lv == 0 || Intro.up) 1f else 0f)   // (al abrir Órbita, llega con su animación: [Estreno])
        son = Pila.pasa(son, scr, ++n, Pila.juntas(de, scr, lv, Intro.up))
    }
    /** Ha llegado la nueva (la de este paso, no la de otro que ya empezó): la de antes, fuera. */
    fun llega(de: Animatable<Float, *>) { if (de === t && son.size > 1) { son = Pila.quedan(son); ver++ } }
}
@Composable
private fun OrbitaScreen(scr: String) {
    when { scr == "chat" -> ChatScreen(); scr == "inicio" -> HomeScreen(); scr == "karaoke" -> CantaScreen(); scr in UiState.PAGES -> PageScreen(scr); scr == "ajustes" && Nativo.on -> AjustesScreen(); scr == "buscar" && Nativo.on -> BuscarScreen(); scr == "voz" && Nativo.on -> VozScreen(); scr == "buscar" || scr == "ajustes" || scr == "voz" -> Box(Modifier.fillMaxSize()); else -> LibraryScreen() }
}

private val SORTS = listOf("recent" to "Recientes", "title" to "Título", "artist" to "Artista", "plays" to "Más escuchadas")

@Composable
fun LibraryScreen() {
    val sk = rememberSkin(); val pal = sk.pal
    val all = UiState.tracks
    val filter = UiState.filter
    val sort = UiState.sort
    val search = UiState.search
    val rows = remember(all, filter, sort, search) { UiState.filtered(all, filter, sort, search) }
    val now = UiState.nowId; val lv = Mov.nivel()
    val focus = LocalFocusManager.current
    val listState = UiState.list
    val toolsIndex = 1 + (if (UiState.warn.isNotEmpty()) 1 else 0) + (if (UiState.dev != null) 1 else 0) + (if (UiState.drop.isNotEmpty()) 1 else 0)

    // al buscar, la caja sube arriba del todo para que se vean los resultados con el teclado abierto (se repite cuando
    // el teclado termina de abrirse y la pantalla encoge)
    var searching by remember { mutableStateOf(false) }
    val toolsUp = with(LocalDensity.current) { 18.dp.roundToPx() }
    LaunchedEffect(searching, toolsIndex) {
        if (!searching) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.viewportSize.height }.collectLatest {
            delay(140)
            listState.animateScrollToItem(toolsIndex, toolsUp)
        }
    }

    fun play(index: Int) {
        focus.clearFocus()
        val ids = JSArray()
        for (t in rows) ids.put(t.id)
        UiState.send("play") { it.put("ids", ids); it.put("index", index) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 26.dp, bottom = Tubo.viewBottom())) {
            // ---- título, cuántas hay y «Añadir canciones»
            item(key = "#head") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // (la caja mide lo que en la web: el interlineado de 0,95 es menor que la letra)
                    Box(Modifier.height((33.6f * 0.95f * sk.tk).dp), contentAlignment = Alignment.CenterStart) {
                        T("BIBLIOTECA", 33.6f * sk.tk, pal.fg, Modifier.wrapContentHeight(unbounded = true), family = sk.display, weight = sk.displayWeight, lh = 1.2f, ls = -0.045f, maxLines = 1,
                            brush = Brush.horizontalGradient(0.2f to pal.hi, 0.8f to pal.accent))
                    }
                    T(UiState.meta, 14.4f * sk.tk, pal.muted, family = Mono, maxLines = 1)
                    Btn("Añadir canciones", sk, primary = true, icon = I_PLUS) { UiState.send("add") }
                }
                Spacer(Modifier.height(26.dp))
            }
            // ---- aviso de canciones con poca calidad
            if (UiState.warn.isNotEmpty()) item(key = "#warn") {
                val shape = sk.r(14f)
                Box(Modifier.fillMaxWidth().clip(shape).background(hsl(350f, 1f, 0.60f, 0.08f)).border(sk.b, hsl(350f, 1f, 0.70f, 0.35f), shape).padding(horizontal = 16.dp + sk.b, vertical = 14.dp + sk.b)) {
                    BasicText(buildAnnotatedString {
                        withStyle(SpanStyle(color = pal.bad, fontWeight = FontWeight.Bold)) { append(UiState.warn) }
                        append(" " + UiState.warnText)
                    }, Modifier.lines(14.08f * sk.tk * 1.45f), style = style(14.08f * sk.tk, pal.fg))
                }
                Spacer(Modifier.height(26.dp))
            }
            // ---- la música del móvil
            UiState.dev?.let { b ->
                item(key = "#dev") {
                    val shape = sk.r(16f)
                    Row(Modifier.fillMaxWidth().glow(pal.glow, (16f * sk.round).dp, 30.dp, 0.dp, (-12).dp).clip(shape)
                        .background(Brush.horizontalGradient(listOf(pal.wash, hole(0.35f)))).border(sk.b, pal.accent, shape).padding(horizontal = 16.dp + sk.b, vertical = 14.dp + sk.b),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T(b.title, 15f * sk.tk, pal.fg, family = sk.display, weight = sk.displayWeight, ls = -0.01f)
                            T(b.text, 13.12f * sk.tk, pal.muted)
                        }
                        Btn(b.button, sk, small = true, primary = b.primary, enabled = b.enabled) { UiState.send("dev") { it.put("act", b.act) } }
                    }
                    Spacer(Modifier.height(26.dp))
                }
            }
            // ---- cómo añadir música (bibliotecas pequeñas)
            if (UiState.drop.isNotEmpty()) item(key = "#drop") {
                val r = (20f * sk.round)
                Box(Modifier.fillMaxWidth().background(hole(0.25f), RoundedCornerShape(r.dp)).dashed(pal.line2, r.dp, 1.5.dp).padding(22.dp)) {
                    BasicText(dropText(UiState.drop, pal.fg), Modifier.lines(15f * sk.tk * 1.45f), style = style(15f * sk.tk, pal.muted))
                }
                Spacer(Modifier.height(26.dp))
            }
            // ---- buscar, filtrar, ordenar
            item(key = "#tools") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SearchBox(sk) { searching = it }
                    Seg(sk)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        SortSelect(sk)
                        Btn("Reproducir todo", sk, small = true) { if (rows.isNotEmpty()) play(0) }
                    }
                }
                Spacer(Modifier.height(26.dp))
                // la cabecera de la tabla
                Row(Modifier.fillMaxWidth().drawBehind { drawLine(pal.line, Offset(0f, size.height - sk.b.toPx() / 2), Offset(size.width, size.height - sk.b.toPx() / 2), sk.b.toPx()) }.padding(start = 6.dp, end = 6.dp, bottom = 8.dp + sk.b)) {
                    T("CANCIÓN", 10.88f * sk.tk, pal.faint, Modifier.weight(1f), family = Mono, ls = 0.12f, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    T("DUR.", 10.88f * sk.tk, pal.faint, Modifier.width(46.dp), family = Mono, ls = 0.12f, align = TextAlign.End, maxLines = 1)
                    Spacer(Modifier.width(94.dp))
                }
            }
            // ---- las canciones
            if (rows.isEmpty()) item(key = "#empty") {
                val r = 20f * sk.round
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().background(hole(0.2f), RoundedCornerShape(r.dp)).dashed(pal.line2, r.dp, 1.dp).padding(26.dp)) {
                    T(if (search.isNotBlank()) "Nada coincide con tu búsqueda." else when (filter) {
                        "liked" -> "Aún no tienes favoritas. Pulsa el corazón en cualquier canción."
                        "mine" -> "Aún no has subido canciones cantadas por ti. Hazlo en «Tu voz»."
                        else -> "Tu biblioteca está vacía."
                    }, 15f * sk.tk, pal.muted)
                }
            }
            items(rows.size, key = { "t:" + rows[it].id }) { i ->
                val t = rows[i]
                // (6.2 · las que se ven al entrar llegan en cascada; 9.0 · y al ordenar, filtrar o borrar, cada una va a su nuevo sitio)
                val mueve = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 220)), if (lv == 1) null else tween(Mov.ms(lv, 320), easing = CURVA), tween(Mov.ms(lv, 160)))
                Box(mueve.cascade(i)) { TrackRow(t, t.id == now, sk) { play(i) } }
            }
            // ---- las pistas de demostración
            UiState.demos?.let { b ->
                item(key = "#demos") {
                    Spacer(Modifier.height(26.dp))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        T(b.text, 13.44f * sk.tk, pal.muted)
                        Btn(b.button, sk, small = true) { UiState.send("demos") }
                    }
                }
            }
        }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

private fun dropText(s: String, strong: Color): AnnotatedString = buildAnnotatedString {
    // «**negrita** resto»: la app manda el texto con la parte fuerte entre dos asteriscos
    val a = s.indexOf("**")
    val b = if (a >= 0) s.indexOf("**", a + 2) else -1
    if (a < 0 || b < 0) { append(s); return@buildAnnotatedString }
    append(s.substring(0, a))
    withStyle(SpanStyle(color = strong, fontWeight = FontWeight.Bold)) { append(s.substring(a + 2, b)) }
    append(s.substring(b + 2))
}

/** Borde de rayas (los recuadros «vacíos» de la app). */
internal fun Modifier.dashed(color: Color, radius: Dp, width: Dp): Modifier = drawBehind {
    val w = width.toPx()
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 3))))
}

@Composable
private fun SearchBox(sk: Skin, onFocus: (Boolean) -> Unit) {
    val p = sk.pal; var foco by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(20.dp + sk.b * 2 + (23.75f * sk.tk).dp).caja(foco, sk, 13f, hole(0.35f)).padding(horizontal = 14.dp + sk.b),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Ico(I_SEARCH, 16f, p.muted, sw = 2.2f)
        BasicTextField(
            value = UiState.search, onValueChange = { UiState.search = it.take(80) }, modifier = Modifier.weight(1f).onFocusChanged { foco = it.isFocused; onFocus(it.isFocused) }, singleLine = true,
            textStyle = style(15f * sk.tk, p.fg), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { inner ->
                Box(Modifier.padding(horizontal = 2.dp), contentAlignment = Alignment.CenterStart) {
                    if (UiState.search.isEmpty()) T("Filtrar por título, artista o álbum", 15f * sk.tk, Color(0xFF757575), maxLines = 1)
                    inner()
                }
            }
        )
        if (UiState.search.isNotEmpty()) Box(Modifier.size(22.dp).asoma().semantics { contentDescription = "Borrar la búsqueda" }.press { UiState.search = "" }, contentAlignment = Alignment.Center) { Ico("M6 6l12 12M18 6L6 18", 14f, p.muted, sw = 2.4f) }
    }
}

@Composable
private fun Seg(sk: Skin) {
    val opts = ArrayList<Pair<String, String>>()
    opts.add("all" to "Todas"); opts.add("liked" to "Favoritas"); opts.add("mine" to "Mi voz")
    if (UiState.showDev) opts.add("dev" to "Del móvil")
    // 8.1 · como las demás opciones pegadas de la app ([SegPill]): redondeada y con la marcada que se desliza
    SegPill(opts.size, opts.indexOfFirst { it.first == UiState.filter }, sk, label = { opts[it].second }) {
        val id = opts[it].first
        UiState.filter = id
        UiState.send("pref") { o -> o.put("filter", id) }
    }
}

@Composable
private fun SortSelect(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(10f)
    var open by remember { mutableStateOf(false) }
    val hidden = UiState.hideN
    LaunchedEffect(hidden) { open = false }   // (si la pantalla se aparta con la lista desplegada, se cierra)
    val label = SORTS.firstOrNull { it.first == UiState.sort }?.second ?: SORTS[0].second
    Box {
        Row(Modifier.width(138.1.dp).press(0.96f) { open = true }.clip(shape).background(p.panelSolid).border(sk.b, p.line2, shape).padding(start = 14.7.dp, end = 1.3.dp, top = 7.dp + sk.b, bottom = 7.dp + sk.b),
            verticalAlignment = Alignment.CenterVertically) {
            T(label, 13.12f * sk.tk, p.fg, Modifier.weight(1f), lh = 1.335f, maxLines = 1)
            Ico(I_DOWN, 14f, p.fg, sw = 2f)
        }
        if (open) Popup(alignment = Alignment.TopStart, offset = IntOffset(0, with(LocalDensity.current) { 36.dp.roundToPx() }), onDismissRequest = { open = false }) {
            val ps = sk.r(12f)
            Column(Modifier.width(200.dp).glow(shadow(0.6f), 12.dp, 30.dp, 10.dp, 0.dp).clip(ps).background(p.panelSolid).border(sk.b, p.line2, ps).padding(vertical = 6.dp)) {
                for ((id, name) in SORTS) {
                    val on = id == UiState.sort
                    Box(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {
                        UiState.sort = id; open = false
                        UiState.send("pref") { it.put("sort", id) }
                    }.padding(horizontal = 16.dp, vertical = 11.dp)) {
                        T(name, 15f * sk.tk, if (on) p.accent else p.fg, weight = if (on) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Los avisos cortos de la app, encima de la lista (los de la web quedarían tapados). [arriba]: bajan del borde de arriba en vez de subir. */
@Composable
internal fun ToastHost(sk: Skin, modifier: Modifier, arriba: Boolean = false) {
    val n = UiState.toastN
    var dice by remember { mutableStateOf("") }; val sale = remember { Animatable(0f) }; val bote = remember { Animatable(1f) }
    // (6.2 · al abrir una pantalla o una ventana ya no vuelve a salir el último aviso entero, aunque fuera de hace rato:
    //  solo lo que le quede de su tiempo. 9.0 · sube desde abajo y se va por donde vino; si llega otro encima, da un botecito)
    LaunchedEffect(n) {
        val left = UiState.toastMs - (android.os.SystemClock.uptimeMillis() - UiState.toastAt); val lv = Mov.nivel()
        if (n <= 0 || UiState.toast.isEmpty() || left <= 250) { sale.snapTo(0f); dice = ""; return@LaunchedEffect }
        val otro = dice.isNotEmpty() && sale.value > .5f; dice = UiState.toast
        if (otro && lv > 1) launch { bote.animateTo(1f, androidx.compose.animation.core.keyframes { durationMillis = 260; 1.045f at 100 }) }
        launch { if (lv == 0) sale.snapTo(1f) else if (lv == 1) sale.animateTo(1f, tween(180)) else sale.animateTo(1f, androidx.compose.animation.core.spring(if (lv == 3) .55f else .74f, 460f)) }
        delay(left)
        sale.animateTo(0f, tween(Mov.ms(lv, 200), easing = CURVA)); dice = ""
    }
    if (dice.isEmpty()) return
    val shape = sk.r(12f)
    Box(modifier.graphicsLayer {
        val k = sale.value; if (k < 1f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (k * 1.4f).coerceIn(0f, 1f) }
        translationY = (1f - k) * Mov.dist(Mov.nivel(), 26f).dp.toPx() * (if (arriba) -1f else 1f); scaleX = bote.value; scaleY = bote.value
    }.padding(start = 16.dp, end = 16.dp, bottom = 10.dp).glow(sk.pal.glow, (12f * sk.round).dp, 40.dp, 14.dp, (-10).dp).clip(shape).background(sk.pal.grad).padding(horizontal = 18.dp, vertical = 11.dp)) {
        T(dice, 14.08f * sk.tk, sk.pal.onAccent, weight = FontWeight.ExtraBold, align = TextAlign.Center)
    }
}
