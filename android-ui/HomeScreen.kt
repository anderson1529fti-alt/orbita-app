package __PACKAGE__

import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Popup
import androidx.core.content.res.ResourcesCompat
import com.getcapacitor.JSArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * 4.5 · Fase 2, paso 2: «Ahora» (la pantalla principal), dibujada por Android (Kotlin y Compose) con las medidas de la
 * pantalla de siempre. Lo que enseña se lo manda la app, parte a parte, leído de su propia pantalla (que sigue debajo,
 * invisible, haciendo todo el trabajo); lo que se toca aquí, la app lo «pulsa» allí.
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
/** Una lista de listas de textos (las filas de una tabla). */
internal fun JSONObject?.arr2(k: String): List<List<String>> {
    val a = this?.optJSONArray(k) ?: return emptyList()
    val out = ArrayList<List<String>>(a.length())
    for (i in 0 until a.length()) { val r = a.optJSONArray(i) ?: continue; val row = ArrayList<String>(r.length()); for (j in 0 until r.length()) row.add(r.optString(j)); out.add(row) }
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

// ---------------------------------------------------------------- iconos (los mismos trazados que la web)
internal const val H_PLAY = "M7 4.5v15l13-7.5z"
private const val H_YT_BOX = "M6.5 5.5h11a4 4 0 0 1 4 4v5a4 4 0 0 1 -4 4h-11a4 4 0 0 1 -4 -4v-5a4 4 0 0 1 4 -4z"
private const val H_YT_TRI = "M10 9.2l5 2.8-5 2.8z"

// ---------------------------------------------------------------- portadas
private val artPool = Executors.newFixedThreadPool(2)
private val artMain = Handler(Looper.getMainLooper())
private val artQueue = HashMap<Int, ArrayList<String>>()
private val artFlush = Runnable {
    for ((side, urls) in artQueue) {
        if (urls.isEmpty()) continue
        val a = JSArray()
        for (u in urls) a.put(u)
        UiState.send("needArt") { it.put("urls", a); it.put("side", side); if (side > 100) it.put("tag", "|L") }
    }
    artQueue.clear()
}

/** Una portada, reducida al tamaño al que se va a ver. */
internal fun decodeArt(b: ByteArray, side: Int): android.graphics.Bitmap? {
    val size = BitmapFactory.Options()
    size.inJustDecodeBounds = true
    BitmapFactory.decodeByteArray(b, 0, b.size, size)
    if (size.outWidth <= 0 || size.outHeight <= 0) return null
    var sample = 1
    while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
    val opt = BitmapFactory.Options()
    opt.inSampleSize = sample
    val bmp = BitmapFactory.decodeByteArray(b, 0, b.size, opt) ?: return null
    val m = minOf(bmp.width, bmp.height)
    if (m <= side * 1.15f) return bmp
    val k = side.toFloat() / m
    val out = android.graphics.Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * k).roundToInt()), maxOf(1, (bmp.height * k).roundToInt()), true)
    if (out !== bmp) bmp.recycle()
    return out
}

private fun putArt(key: String, bmp: ImageBitmap) {
    if (!UiState.covers.containsKey(key)) UiState.coverOrder.addLast(key)
    UiState.covers[key] = bmp
    while (UiState.coverOrder.size > UiState.COVERS_MAX) {
        val old = UiState.coverOrder.removeFirst()
        UiState.covers.remove(old); UiState.asked.remove(old)
    }
}

/** Pide una portada: las de internet las baja Android; las que guarda la app, se las pide a ella (varias de una vez). */
internal fun needArt(url: String, sideDp: Int, density: Float) {
    val key = if (sideDp > 100) "$url|L" else url
    if (url.isEmpty() || !UiState.asked.add(key)) return
    if (url.startsWith("http://") || url.startsWith("https://")) {
        val px = maxOf(32, (sideDp * density).roundToInt())
        artPool.execute {
            try {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 10000
                val bytes = c.inputStream.use { it.readBytes() }
                val bmp = decodeArt(bytes, px)
                if (bmp != null) artMain.post { putArt(key, bmp.asImageBitmap()) }
                else artMain.postDelayed({ UiState.asked.remove(key) }, 60000)
            } catch (t: Throwable) {
                artMain.postDelayed({ UiState.asked.remove(key) }, 60000)   // (sin conexión: se vuelve a intentar más tarde)
            }
        }
        return
    }
    artQueue.getOrPut(sideDp) { ArrayList() }.add(url)
    artMain.removeCallbacks(artFlush)
    artMain.postDelayed(artFlush, 40)
}

/** Una portada (o, si no tiene, su inicial sobre el degradado de la canción). */
@Composable
internal fun HCover(c: JSONObject?, sk: Skin, modifier: Modifier, letter: Float, side: Int = 76) {
    val u = c.str("u")
    val key = if (side > 100 && u.isNotEmpty()) "$u|L" else u
    val bmp = if (u.isNotEmpty()) UiState.covers[key] else null
    val dens = LocalDensity.current.density
    if (u.isNotEmpty() && bmp == null) LaunchedEffect(key) { needArt(u, side, dens) }
    Box(modifier.background(Color(0x802E2250)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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

/** El recuadro «con luz» de la app: fondo liso, borde que va del color del momento a nada y vuelve, y brillo alrededor. */
internal fun Modifier.glowPanel(sk: Skin, radius: Float = 20f, corta: Boolean = true): Modifier {
    val p = sk.pal
    val r = (radius * sk.round).dp
    // (6.2 · de cristal: sin la sombra negra de debajo, que se vería a través, y con un reflejo arriba)
    val m = (if (p.glass) this else this.glow(shadow(0.8f), r, 60.dp, 24.dp, (-30).dp)).glow(p.glow, r, 50.dp, 0.dp, (-18).dp)
    // (8.4 beta 16 · corta = false: lo de dentro puede asomar por el borde —el aro y el cometa de la mascota—, sin que se vea cortado)
    return (if (corta) m.clip(RoundedCornerShape(r)).background(p.panelLit) else m.background(p.panelLit, RoundedCornerShape(r)))
        .drawBehind {
            val w = sk.b.toPx(); val e = if (corta) CornerRadius.Zero else CornerRadius(r.toPx())
            if (p.glass) drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), 0f, size.height * 0.5f), cornerRadius = e)
            if (p.tint) drawRoundRect(cssLinear(135f, size, 0f to p.washA, 0.55f to Color.Transparent, 1f to p.washB), cornerRadius = e)
            drawRoundRect(cssLinear(130f, size, 0f to p.accent, 0.4f to Color.Transparent, 0.6f to Color.Transparent, 1f to p.accent2),
                Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r.toPx() - w / 2), style = Stroke(w))
        }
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

/**
 * Una columna de filas con la altura exacta de la web. En la web una fila puede medir «134,5 puntos de pantalla»; Android
 * solo sabe de puntos enteros, y en una lista larga el medio punto de cada fila se va sumando. Aquí cada fila se coloca
 * donde le toca según la cuenta exacta.
 */
@Composable
internal fun ExactColumn(gap: Float, heights: List<Float>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { ms, c ->
        val n = minOf(ms.size, heights.size)
        val ys = IntArray(n + 1)
        var y = 0f
        for (i in 0 until n) { ys[i] = (y * density).roundToInt(); y += heights[i] + (if (i < n - 1) gap else 0f) }
        ys[n] = (y * density).roundToInt()
        val ps = ArrayList<androidx.compose.ui.layout.Placeable>(n)
        for (i in 0 until n) {
            val h = maxOf(1, (if (i < n - 1) ys[i + 1] - (gap * density).roundToInt() else ys[n]) - ys[i])
            ps.add(ms[i].measure(Constraints(c.maxWidth, c.maxWidth, h, h)))
        }
        layout(c.maxWidth, ys[n]) { for (i in 0 until n) ps[i].place(0, ys[i]) }
    }
}

/**
 * 8.1 · Dentro de Ajustes, los botones van redondos del todo, como sus interruptores y sus opciones (antes eran los únicos
 * casi cuadrados), si en «Tu Órbita» las esquinas son las redondas de siempre.
 */
internal val LocalPildora = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Un botón de la app con las medidas de la web (normal, pequeño o grande), con su icono si lo lleva. */
@Composable
internal fun HBtn(text: String, sk: Skin, modifier: Modifier = Modifier, primary: Boolean = false, kind: Int = 0, enabled: Boolean = true, on: Boolean = false,
                 icon: String? = null, iconFill: Boolean = false, iconSize: Float = 18f, iconSw: Float = 2f, dots: String? = null, danger: Boolean = false, ghost: Boolean = false, onClick: () -> Unit) {
    // kind: 0 normal, 1 pequeño, 2 grande, 3 grande con más aire (el «Posponer» del despertador)
    val p = sk.pal
    val rad = when (kind) { 1 -> 11f; 2, 3 -> 16f; else -> 14f }
    val pill = LocalPildora.current && sk.round >= 0.99f
    val shape = if (pill) RoundedCornerShape(999.dp) else sk.r(rad)
    val gr = if (pill) 999.dp else (rad * sk.round).dp
    val fs = when (kind) { 1 -> 13.6f; 2 -> 16.32f; 3 -> 17.92f; else -> 15f } * sk.tk
    // (redondo del todo, con algo más de aire a los lados, como las opciones de al lado)
    val ph = when (kind) { 1 -> 13.dp; 2 -> 22.dp; 3 -> 20.dp; else -> 18.dp } + (if (pill) 3.dp else 0.dp)
    val pv = when (kind) { 1 -> 8.dp; 2 -> 15.dp; 3 -> 20.dp; else -> 12.dp }
    val fg = if (primary) p.onAccent else if (danger) p.bad else if (on) p.accent else if (ghost) p.muted else p.fg
    var m = modifier
    if (primary) m = m.glow(p.glow, gr, 30.dp, 10.dp, (-10).dp)
    else if (on) m = m.glow(p.glow, gr, 22.dp, 0.dp, (-8).dp)
    m = m.press(enabled = enabled, onClick = onClick).clip(shape)
    m = if (primary) m.background(p.grad) else if (ghost) m else m.background(ink(0.04f)).border(sk.b, if (danger) p.bad else if (on) p.accent else p.line2, shape)
    if (ghost) m = m.padding(sk.b)
    Row(m.graphicsLayer { alpha = if (enabled) 1f else 0.5f }.padding(horizontal = ph + sk.b, vertical = pv + sk.b),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (icon != null) Box {
            Ico(icon, iconSize, fg, fill = iconFill, sw = iconSw)
            // (los puntos del dado: rellenos y con su contorno, como en la web)
            if (dots != null) { Ico(dots, iconSize, fg, fill = true); Ico(dots, iconSize, fg, sw = iconSw) }
        }
        if (text.isNotEmpty()) T(text, fs, fg, weight = FontWeight.ExtraBold, maxLines = 1)
        else Box(Modifier.height((fs * 1.45f).dp))
    }
}

/** Un botón tal como lo manda la app (texto, si es el principal, si lleva el triángulo de «reproducir»…). */
@Composable
internal fun JBtn(b: JSONObject, sk: Skin, kind: Int, iconSize: Float = 16f) {
    HBtn(b.str("t"), sk, primary = b.on("p"), kind = kind, enabled = !b.on("d"), on = b.on("on"), icon = if (b.on("i")) H_PLAY else null, iconFill = true, iconSize = iconSize) { tap(b) }
}

/** Una sugerencia (borde de rayas): al tocarla, la app pulsa la suya. */
@Composable
internal fun Idea(o: JSONObject, sk: Skin) {
    Box(Modifier.press { tap(o) }.dashed(sk.pal.line2, 999.dp, sk.b).padding(horizontal = 11.dp + sk.b, vertical = 6.dp + sk.b)) {
        T(o.str("t"), 12.8f * sk.tk, sk.pal.muted, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** Las letras pequeñas de encima de los títulos. */
@Composable
internal fun Eyebrow(text: String, sk: Skin, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    T(text.uppercase(), 11.2f * sk.tk, sk.pal.muted, modifier, family = Mono, weight = FontWeight.SemiBold, ls = 0.16f, maxLines = maxLines)
}

/** Un interruptor de los de arriba («Voz», «Presenta cada canción») o un botón con icono del mismo aspecto. */
@Composable
internal fun Toggle(text: String, on: Boolean, sk: Skin, icon: String? = null, onClick: () -> Unit) {
    val p = sk.pal
    val shape = RoundedCornerShape(999.dp)
    val kx by animateFloatAsState(if (on) 12f else 0f, tween(280), label = "sw")
    Row(Modifier.press(onClick = onClick).clip(shape).background(hole(0.25f)).border(sk.b, if (on) p.accent.copy(alpha = 0.5f) else p.line2, shape)
        .padding(start = 8.dp + sk.b, end = 12.dp + sk.b, top = 7.dp + sk.b, bottom = 7.dp + sk.b), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Ico(icon, 14f, if (on) p.fg else p.muted, sw = 2f)
        else Box(Modifier.size(28.dp, 16.dp).background(if (on) p.accent else p.line2, shape)) {
            Box(Modifier.padding(start = (2f + kx).dp, top = 2.dp).size(12.dp).background(if (on) p.onAccent else p.fg, CircleShape))
        }
        T(text, 13.12f * sk.tk, if (on) p.fg else p.muted, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** Varias opciones pegadas, una marcada (las duraciones de la mezcla). 8.1 · Como las demás: [SegPill]. */
@Composable
internal fun SegRow(items: List<JSONObject>, sk: Skin) {
    SegPill(items.size, items.indexOfFirst { it.on("on") }, sk, label = { items[it].str("t") }) { tap(items[it]) }
}

// ---------------------------------------------------------------- la pantalla
/** «Ahora» (9.0 · la nueva, en InicioNueva.kt, con sus dos diseños: «Con todo» y «Más limpia»). */
@Composable
fun HomeScreen() = InicioNueva(rememberSkin())

/** Un aviso de arriba (versión nueva, dar acceso a la música, el resumen del año). */
@Composable
internal fun Banner(o: JSONObject, sk: Skin) {
    val p = sk.pal
    val shape = sk.r(16f)
    val btns = o.arr("btns")
    HFlow(12.dp, 12.dp, Modifier.fillMaxWidth().glow(p.glow, (16f * sk.round).dp, 30.dp, 0.dp, (-12).dp).clip(shape)
        .background(Brush.horizontalGradient(listOf(p.wash, hole(0.35f)))).border(sk.b, p.accent, shape).padding(horizontal = 16.dp + sk.b, vertical = 14.dp + sk.b), grow = 0, basis = 240.dp) {
        Column {
            if (o.str("b").isNotEmpty()) T(o.str("b"), 15f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, ls = -0.01f)
            if (o.str("t").isNotEmpty()) T(o.str("t"), 13.12f * sk.tk, p.muted)
        }
        for (b in btns) JBtn(b, sk, 1)
    }
}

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
            if ((!Dos.on && Ventanas.npP.value >= 0.999f) || Tapa.on) { last = 0L; delay(400); continue }
            // (y mientras la animación de entrada está encima: empieza a moverse cuando se ve)
            if (Intro.up) { last = 0L; delay(120); continue }
            withFrameNanos { n ->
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

// ---------------------------------------------------------------- «Para ti hoy»
@Composable
internal fun FyCard(card: JSONObject, sk: Skin) {
    val p = sk.pal
    val shape = sk.r(16f)
    val daily = card.on("daily")
    var m = Modifier.fillMaxWidth().clip(shape)
    m = if (daily) m.drawBehind { drawRect(cssLinear(110f, size, 0f to p.wash, 0.6f to hole(0.3f), 1f to hole(0.3f))) }.border(sk.b, p.accent.copy(alpha = 0.35f), shape)
    else m.background(hole(0.28f)).border(sk.b, p.line, shape)
    val grid = card.arr("grid")
    val xl = card.obj("xl")
    if (daily && grid.isNotEmpty()) {
        Column(m.padding(14.dp + sk.b), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val gs = sk.r(14f)
            Layout(content = { for (c in grid.take(4)) HCover(c, sk, Modifier, 16.8f) }, modifier = Modifier.glow(p.glow, (14f * sk.round).dp, 40.dp, 18.dp, (-18).dp).clip(gs)) { ms, c ->
                // cuatro portadas en fila, hasta 220 de ancho, con 4 de separación
                val w = minOf(c.maxWidth, 220.dp.roundToPx()); val g = 4.dp.roundToPx()
                val each = (w - 3 * g) / 4
                val ps = ms.map { it.measure(Constraints.fixed(each, each)) }
                layout(each * 4 + g * 3, each) { ps.forEachIndexed { i, pl -> pl.place(i * (each + g), 0) } }
            }
            FyBody(card, sk, Modifier.fillMaxWidth())
        }
    } else {
        Row(m.padding(14.dp + sk.b), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            if (xl != null) HCover(xl, sk, Modifier.size(72.dp).clip(sk.r(14f)), 25.6f)
            FyBody(card, sk, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FyBody(card: JSONObject, sk: Skin, modifier: Modifier) {
    val p = sk.pal
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (el in card.arr("body")) {
            when (el.str("e")) {
                "eye" -> Eyebrow(el.str("t"), sk)
                "h3" -> T(el.str("t"), 16.8f * sk.tk, p.fg, Modifier.padding(top = 2.dp), family = sk.display, weight = sk.displayWeight, lh = 1.15f, ls = -0.02f)
                "sub" -> T(el.str("t"), 13.44f * sk.tk, p.muted, Modifier.padding(top = 2.dp), maxLines = 1)
                "btns" -> HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 10.dp)) { for (b in el.arr("b")) JBtn(b, sk, 1) }
                "mini" -> {
                    val rows = el.arr("rows")
                    // (cada fila: 4 + la portada o los dos renglones con sus 2 de separación + 4)
                    val rowH = 8f + maxOf(38f, 2f + (15f + 13.44f) * 1.45f * sk.tk)
                    ExactColumn(4f, rows.map { rowH }, Modifier.fillMaxWidth().padding(top = 6.dp)) { for (r in rows) MiniRow(r, sk) }
                }
                else -> T(el.str("t"), 13.44f * sk.tk, p.muted, Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Una canción de una lista corta (y, en las recomendaciones, sus tres botones: me gusta, no es para mí, YouTube). */
@Composable
private fun MiniRow(r: JSONObject, sk: Skin) {
    val p = sk.pal
    val acts = r.arr("acts")
    val hot = r.on("play") || r.on("liked")
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.weight(1f).press(0.98f) { tap(r) }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HCover(r.obj("c"), sk, Modifier.size(38.dp).clip(sk.r(8f)), 16.8f)
            Column(Modifier.weight(1f, fill = false)) {
                T(r.str("t"), 15f * sk.tk, if (hot) p.accent else p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                T(r.str("s"), 13.44f * sk.tk, p.muted, Modifier.padding(top = 2.dp), maxLines = 1)
            }
        }
        if (acts.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (a in acts) {
                val on = a.on("on")
                val col = if (on) p.accent else p.muted
                Box(Modifier.size(36.dp).semantics { contentDescription = a.str("l") }.press(0.85f) { tap(a) }.background(if (on) Color(0x802E2250) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    if (a.str("t") == "yt") { Ico(H_YT_BOX, 18f, col, sw = 1.8f); Ico(H_YT_TRI, 18f, col, fill = true) }
                    else T(a.str("t"), 16f * sk.tk, col, lh = 1f, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- la mezcla
/** La mezcla hecha: su nombre, sus botones y sus canciones (tocar una empieza por ella). */
@Composable
internal fun MixPanel(mx: JSONObject, sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().glowPanel(sk).padding(18.dp + sk.b), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wpx = constraints.maxWidth.toFloat()
                Column {
                    Eyebrow(mx.str("eye"), sk)
                    Spacer(Modifier.height(8.dp))
                    T(mx.str("name"), 25.6f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, lh = 1f, ls = -0.04f,
                        brush = Brush.horizontalGradient(0f to p.hi, 0.7f to p.accent, 1f to p.accent2, startX = 0f, endX = wpx))
                    for (ps in mx.arr("ps")) {
                        if (ps.on("n")) T(ps.str("t"), 13.44f * sk.tk, p.muted) else { Spacer(Modifier.height(6.dp)); T(ps.str("t"), 15f * sk.tk, p.muted) }
                    }
                }
            }
            HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) { for (b in mx.arr("acts")) JBtn(b, sk, 0, iconSize = 22f) }
        }
        val songs = mx.arr("items")
        // (cada fila: 8 + la portada o sus renglones + 8, más el borde)
        ExactColumn(6f, songs.map { 16f + 2f * sk.b.value + maxOf(46f, (15f + 13.44f) * 1.45f * sk.tk + (if (it.str("w").isNotEmpty()) 2f + 12.8f * 1.45f * sk.tk else 0f)) }, Modifier.fillMaxWidth()) { for (song in songs) MixItem(song, sk) }
        val disc = mx.obj("disc")
        if (disc != null) {
            val r = (16f * sk.round).dp
            Column(Modifier.fillMaxWidth().background(hole(0.25f), RoundedCornerShape(r)).dashed(p.line2, r, sk.b).padding(horizontal = 18.dp + sk.b, vertical = 16.dp + sk.b), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Eyebrow(disc.str("eye"), sk)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in disc.arr("rows")) HFlow(8.dp, 8.dp, Modifier.fillMaxWidth(), grow = 0, basis = 240.dp) {
                        Column {
                            BasicText(buildAnnotatedString { withStyle(SpanStyle(fontFamily = sk.display, fontWeight = sk.displayWeight)) { append(row.str("b")) }; append(" " + row.str("r")) }, Modifier.lines(15f * sk.tk * 1.45f), style = style(15f * sk.tk, p.fg))
                            if (row.str("w").isNotEmpty()) T(row.str("w"), 13.12f * sk.tk, p.muted)
                        }
                        for (l in row.arr("links")) {
                            val ls = sk.r(9f)
                            Box(Modifier.press { tap(l) }.border(sk.b, p.line2, ls).padding(horizontal = 11.dp + sk.b, vertical = 6.dp + sk.b)) { T(l.str("t"), 12.8f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1) }
                        }
                    }
                }
            }
        }
        if (mx.str("note").isNotEmpty()) T(mx.str("note"), 13.44f * sk.tk, p.muted)
    }
}

@Composable
private fun MixItem(o: JSONObject, sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    val play = o.on("play")
    var m = Modifier.fillMaxSize().clip(shape)
    if (play) m = m.background(Brush.horizontalGradient(listOf(p.wash, Color.Transparent))).border(sk.b, p.accent.copy(alpha = 0.3f), shape)
    Row(m.press(0.98f) { tap(o) }.padding(start = 6.dp + sk.b, end = 12.dp + sk.b), verticalAlignment = Alignment.CenterVertically) {
        // el número: solo el contorno (o relleno con el color del momento si es la que suena)
        val sw = with(LocalDensity.current) { 1.dp.toPx() }
        val ns = style(19.2f * sk.tk, if (play) p.accent else p.faint, sk.display, sk.displayWeight, 1f, 0f, TextAlign.End)
        BasicText(o.str("n"), Modifier.width(30.dp), style = if (play) ns else ns.copy(drawStyle = Stroke(width = sw)), maxLines = 1, softWrap = false)
        Spacer(Modifier.width(10.dp))
        HCover(o.obj("c"), sk, Modifier.size(46.dp).clip(sk.r(10f)), 16.8f)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            T(o.str("t"), 15f * sk.tk, if (play) p.accent else p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
            T(o.str("s"), 13.44f * sk.tk, p.muted, maxLines = 1)
            if (o.str("w").isNotEmpty()) T(o.str("w"), 12.8f * sk.tk, p.accent, Modifier.padding(top = 2.dp), maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        T(o.str("d"), 13.44f * sk.tk, p.muted, family = Mono, maxLines = 1)
    }
}
