package __PACKAGE__

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lo que comparten las pantallas y viene de cuando «Ahora» se dibujó por primera vez en Android: leer lo que manda [Inicio], una portada
 * ([HCover]), los degradados con ángulo, el recuadro, las cosas en fila que pasan al renglón siguiente ([HFlow]) y la cinta de titulares.
 * La pantalla principal está en InicioNueva.kt.
 */

// ---------------------------------------------------------------- lo que manda la app
internal fun JSONObject?.str(k: String): String = this?.optString(k, "") ?: ""
internal fun JSONObject?.on(k: String): Boolean = (this?.optInt(k, 0) ?: 0) == 1
internal fun JSONObject?.num(k: String, d: Float): Float = this?.optDouble(k, d.toDouble())?.toFloat() ?: d
internal fun JSONObject?.obj(k: String): JSONObject? = this?.optJSONObject(k)
internal fun JSONObject?.arr(k: String): List<JSONObject> {
    val a = this?.optJSONArray(k) ?: return emptyList()
    val out = ArrayList<JSONObject>(a.length())
    for (i in 0 until a.length()) { val o = a.optJSONObject(i); if (o != null) out.add(o) }
    return out
}
internal fun JSONObject?.strs(k: String): List<String> {
    val a = this?.optJSONArray(k) ?: return emptyList()
    val out = ArrayList<String>(a.length())
    for (i in 0 until a.length()) out.add(a.optString(i))
    return out
}

/** Tocar algo: la app pulsa su botón de siempre (por su nombre o por el número que le dio al leerlo). */
internal fun tap(sel: String) { UiState.send("hTap") { it.put("k", sel) } }
internal fun tap(o: JSONObject?) { val k = o?.optInt("k", 0) ?: 0; if (k > 0) UiState.send("hTap") { it.put("k", k) } }

// ---------------------------------------------------------------- portadas
/** Una portada (o, si no tiene, su inicial sobre el degradado de la canción). */
@Composable
internal fun HCover(c: JSONObject?, sk: Skin, modifier: Modifier, letter: Float, side: Int = 76) {
    val u = c.str("u"); val bmp = portadaDe(u, side)
    val luz = revela(u, bmp != null || u.isEmpty())
    Box(modifier.background(Color(0x802E2250)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize().revelado(luz), contentScale = ContentScale.Crop)
        else if (u.isEmpty()) {
            val h = c.num("h", 280f)
            Box(Modifier.fillMaxSize()
                .background(Brush.linearGradient(listOf(hsl(h, 0.75f, 0.50f), hsl(h + 60f, 0.70f, 0.26f))))
                .drawBehind {
                    val ctr = Offset(size.width * 0.30f, size.height * 0.25f)
                    drawRect(Brush.radialGradient(0f to hsl(h + 40f, 0.90f, 0.70f, 0.9f), 0.55f to Color.Transparent, center = ctr, radius = size.width * 1.03f))
                }, contentAlignment = Alignment.Center) {
                T(c.str("i").ifEmpty { "♪" }, letter * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, lh = 1f, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- piezas
/** El peso «negrita» de los títulos con la letra elegida. */
internal val Skin.displayBold: FontWeight get() = if (titles == "retro") FontWeight.SemiBold else FontWeight.Bold

/** Un degradado de CSS (ángulo en grados, 0 = hacia arriba) para una caja de este tamaño. */
internal fun cssLinear(deg: Float, size: Size, vararg stops: Pair<Float, Color>): Brush {
    val a = deg * PI.toFloat() / 180f
    val dx = sin(a); val dy = -cos(a)
    val len = abs(size.width * dx) + abs(size.height * dy)
    val c = Offset(size.width / 2, size.height / 2)
    return Brush.linearGradient(*stops, start = Offset(c.x - dx * len / 2, c.y - dy * len / 2), end = Offset(c.x + dx * len / 2, c.y + dy * len / 2))
}

/** El recuadro normal. */
internal fun Modifier.panel(sk: Skin): Modifier {
    val r = (20f * sk.round).dp
    val p = sk.pal
    // (6.2 · de cristal: más transparente, sin la sombra negra de debajo y con el borde de luz arriba, como un vidrio)
    if (p.glass) return this.clip(RoundedCornerShape(r)).background(p.panelBg)
        .drawBehind {
            if (p.tint) drawRect(cssLinear(135f, size, 0f to p.washA, 0.5f to Color.Transparent, 1f to p.washB))
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), 0f, size.height * 0.5f), size = Size(size.width, size.height * 0.5f))
        }
        .border(sk.b, Brush.verticalGradient(listOf(ink(0.26f), ink(0.06f))), RoundedCornerShape(r))
    // (6.2 b4 · en un tema de «Tu Órbita», con un velo de sus dos colores y el borde de sus colores: que no se vea plano)
    if (p.tint) return this.glow(shadow(0.8f), r, 60.dp, 24.dp, (-30).dp).clip(RoundedCornerShape(r))
        .background(p.panelBg)
        .drawBehind { drawRect(cssLinear(135f, size, 0f to p.washA, 0.5f to Color.Transparent, 1f to p.washB)) }
        .border(sk.b, Brush.linearGradient(listOf(p.edgeA, ink(0.06f), p.edgeB)), RoundedCornerShape(r))
    return this.glow(shadow(0.8f), r, 60.dp, 24.dp, (-30).dp).clip(RoundedCornerShape(r))
        .background(p.panelBg).border(sk.b, p.line, RoundedCornerShape(r))
}

/**
 * Cosas en fila que pasan al renglón siguiente cuando no caben (como «flex-wrap» en la web), centradas en su renglón.
 * «grow» es la que se estira para llenar su renglón (con «basis» como ancho mínimo para decidir si cabe).
 */
@Composable
internal fun HFlow(hGap: Dp, vGap: Dp, modifier: Modifier = Modifier, grow: Int = -1, basis: Dp = 0.dp, bottom: Boolean = false, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gx = hGap.roundToPx(); val gy = vGap.roundToPx()
        val maxW = constraints.maxWidth
        val base = basis.roundToPx()
        val loose = Constraints(0, maxW, 0, Constraints.Infinity)
        val ps = arrayOfNulls<androidx.compose.ui.layout.Placeable>(measurables.size)
        val ws = IntArray(measurables.size)
        for (i in measurables.indices) {
            if (i == grow) ws[i] = minOf(base, maxW)
            else { val pl = measurables[i].measure(loose); ps[i] = pl; ws[i] = pl.width }
        }
        // en qué renglón va cada una
        val row = IntArray(measurables.size)
        var x = 0; var r = 0
        for (i in measurables.indices) {
            if (x > 0 && x + ws[i] > maxW) { x = 0; r++ }
            row[i] = r
            x += ws[i] + gx
        }
        if (grow >= 0 && grow < measurables.size) {
            var used = 0; var n = 0
            for (i in measurables.indices) if (row[i] == row[grow] && i != grow) { used += ws[i]; n++ }
            val w = maxOf(0, maxW - used - n * gx)
            ps[grow] = measurables[grow].measure(Constraints(w, w, 0, Constraints.Infinity)); ws[grow] = w
        }
        val rows = r + 1
        val hs = IntArray(rows)
        for (i in measurables.indices) hs[row[i]] = maxOf(hs[row[i]], ps[i]!!.height)
        val ys = IntArray(rows)
        var y = 0
        for (k in 0 until rows) { ys[k] = y; y += hs[k] + (if (k < rows - 1) gy else 0) }
        layout(maxW, y) {
            var cx = 0; var cr = 0
            for (i in measurables.indices) {
                if (row[i] != cr) { cr = row[i]; cx = 0 }
                val pl = ps[i]!!
                pl.place(cx, ys[cr] + (if (bottom) hs[cr] - pl.height else (hs[cr] - pl.height) / 2))
                cx += ws[i] + gx
            }
        }
    }
}

// ---------------------------------------------------------------- la pantalla
/** «Ahora» (9.0 · la nueva, en InicioNueva.kt, con sus dos diseños: «Con todo» y «Más limpia»). */
@Composable
fun HomeScreen() = InicioNueva(rememberSkin())

// ---------------------------------------------------------------- la cinta
/** (8.1 · para las pruebas y el diagnóstico: por dónde va la cinta, en px, y lo que mide la mitad de su texto) */
internal object Cinta { @Volatile var x = 0f; @Volatile var w = 0 }

@Composable
internal fun Ticker(o: JSONObject, sk: Skin) {
    val p = sk.pal
    val items = remember(o) { o.strs("items") }
    var half by remember { mutableStateOf(0) }
    // 8.1 · Se mueve con su propio reloj: antes se paraba si el móvil tenía quitadas (o en «ahorro») sus animaciones, y
    // es una cinta de texto, no un adorno. Solo se queda quieta con «Animaciones: Ninguna» de Ajustes. Va a la misma
    // velocidad que la web (todo el texto en 38 s) y, mientras el reproductor la tapa entero en el móvil, espera.
    val still = Uso.anim() == "lite"
    val pos = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    if (!still) LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            if ((!Dos.on && Ventanas.npP.value >= 0.999f) || Tapa.on) { last = 0L; reposa(400); continue }
            // (y mientras la animación de entrada está encima: empieza a moverse cuando se ve)
            if (Intro.up) { last = 0L; reposa(120); continue }
            withFrameNanos { n ->
                if (!Cuadros.toca(n)) return@withFrameNanos
                val w = half
                if (last != 0L && w > 0) pos.floatValue = (pos.floatValue + ((n - last) / 1e9f).coerceAtMost(0.1f) * w / 38f) % w
                last = n; Cinta.x = pos.floatValue; Cinta.w = w
            }
        }
    }
    val look = UiState.look
    Box(Modifier.layout { m, c ->
        // 8.1 · de borde a borde de la pantalla (o de su columna, con dos): sobresale lo que Inicio deja a cada lado (16)
        // y 8 más, para que con el giro no se vea el hueco de las esquinas (en la web sobresalía 6 y no llegaba)
        val extra = (2 * (16 + 8)).dp.roundToPx()
        val pl = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
        layout(c.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
    }.graphicsLayer { rotationZ = -1.2f }
        .background(Brush.horizontalGradient(listOf(p.wash, hsl(look.h - 45f, look.s * 0.92f, 0.55f, 0.16f))))
        .drawBehind {
            val w = sk.b.toPx()
            drawRect(p.line2, Offset.Zero, Size(size.width, w)); drawRect(p.line2, Offset(0f, size.height - w), Size(size.width, w))
        }.clipToBounds().padding(vertical = 10.dp + sk.b)) {
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).onSizeChanged { half = it.width / 2 }.graphicsLayer { translationX = -pos.floatValue }) {
            for (k in 0..1) for (t in items) {
                T(t.uppercase(), 14.72f * sk.tk, p.fg, Modifier.padding(end = 28.dp), family = sk.display, weight = sk.displayBold, ls = 0.02f, maxLines = 1)
                T("✦", 14.72f * sk.tk, p.accent, Modifier.padding(end = 28.dp), family = sk.display, weight = sk.displayBold, ls = 0.02f, maxLines = 1)
            }
        }
    }
}

