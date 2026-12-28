package __PACKAGE__

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State as Animado
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * 9.0 · Los mandos de los Ajustes: el recuadro con su borde de luz y, dentro, la tira con la opción que se desliza, las
 * fichas que se encienden, los interruptores, las barras, los colores y los dibujos. Lo que cambia al tocarlo se mueve
 * leyendo su animación al dibujar: mientras tanto, nada se vuelve a medir ni a componer.
 */

/** Lo redondas que son las esquinas ahora mismo: al cambiarlas en Aspecto, los recuadros van a las nuevas poco a poco. */
internal val LocalEsquina = staticCompositionLocalOf<() -> Float> { { UiState.look.round } }
/** Una pantalla estrecha (menos de 375): los márgenes, algo más justos. */
internal val LocalEstrecho = staticCompositionLocalOf { false }

// ================================================================ dónde está cada cosa
/** Dónde ha quedado cada recuadro y cada mando, para llevar hasta él lo que se busca (y para las pruebas). Se mira solo cuando hace falta. */
internal object Anclas {
    private val m = HashMap<String, LayoutCoordinates>()
    fun pon(id: String, c: LayoutCoordinates) { m[id] = c }
    fun de(id: String): LayoutCoordinates? = m[id]?.takeIf { it.isAttached }
    fun todas(): Map<String, LayoutCoordinates> = m.filterValues { it.isAttached }
    fun limpia() { m.clear() }
}
internal fun Modifier.ancla(id: String): Modifier = if (id.isEmpty()) this else onPlaced { Anclas.pon(id, it) }

/** Se sale [x] por cada lado de su recuadro (lo que se desliza de lado llega hasta el borde). */
internal fun Modifier.sangra(x: Dp): Modifier = layout { m, c ->
    val d = x.roundToPx(); val an = c.maxWidth + 2 * d; val q = m.measure(c.copy(minWidth = an, maxWidth = an)); layout(c.maxWidth, q.height) { q.place(-d, 0) }
}

// ================================================================ el recuadro
/** El recuadro de Órbita: su fondo, el velo de los dos colores y el borde de luz ([fuerte]: el de las tarjetas, más vivo). */
@Composable
internal fun Modifier.recuadro(sk: Skin, fuerte: Boolean = false, radio: Float = 22f): Modifier {
    val p = sk.pal; val ro = LocalEsquina.current; val gl = UiState.look.glowK
    return drawWithCache {
        val g = 1.5.dp.toPx(); val lin = Stroke(g); val den = Size(size.width - g, size.height - g); val esq = Offset(g / 2, g / 2)
        val borde: Brush; val fondo: Brush
        if (p.glass) { fondo = cssLinear(160f, size, 0f to ink(.16f), .4f to ink(.05f), 1f to ink(.05f)); borde = SolidColor(ink(.22f)) } else {
            val a = if (fuerte) p.accent else p.accent.copy(alpha = .62f); val b = if (fuerte) p.accent2 else p.accent2.copy(alpha = .62f); val m = if (fuerte) .34f else .3f
            borde = cssLinear(130f, size, 0f to a, m to ink(.12f), 1f - m to ink(.12f), 1f to b)
            fondo = if (fuerte) cssLinear(135f, size, 0f to p.accent.copy(alpha = .06f + .09f * gl), .52f to p.accent.copy(alpha = 0f), .53f to p.accent2.copy(alpha = 0f), 1f to p.accent2.copy(alpha = .05f + .07f * gl))
                else cssLinear(135f, size, 0f to p.accent.copy(alpha = .04f + .06f * gl), .45f to p.accent.copy(alpha = 0f), .46f to p.accent2.copy(alpha = 0f), 1f to p.accent2.copy(alpha = .03f + .05f * gl))
        }
        onDrawBehind {
            val r = radio * ro() * density; val c = CornerRadius(max(0f, r - g / 2))
            if (!p.glass) drawRoundRect(p.panelSolid, esq, den, c)
            drawRoundRect(fondo, esq, den, c); drawRoundRect(borde, esq, den, c, style = lin)
        }
    }
}

/** Un recuadro de un apartado, con su título. Lo de dentro se vuelve a leer cada vez que cambia un ajuste ([Ver]). */
@Composable
internal fun Recuadro(id: String, titulo: String, sk: Skin, modifier: Modifier = Modifier, derecha: (@Composable () -> Unit)? = null, contenido: @Composable ColumnScope.(Int) -> Unit) {
    val lado = if (LocalEstrecho.current) 15.5.dp else 19.5.dp
    Box(modifier.fillMaxWidth().ancla(id)) {
        if (Aj.mira == id) Mira(sk)
        Column(Modifier.fillMaxWidth().recuadro(sk).padding(start = lado, end = lado, top = 18.5.dp, bottom = 19.5.dp)) {
            if (titulo.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 13.dp).heightIn(min = 28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                T(titulo, 19f * sk.tk, sk.pal.fg, Modifier.weight(1f).semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f)
                // (lo de la derecha se toca con holgura, pero no hace más alto el renglón del título)
                if (derecha != null) Box(Modifier.layout { m, c -> val q = m.measure(c); val al = min(q.height, 28.dp.roundToPx()); layout(q.width, al) { q.place(0, (al - q.height) / 2) } }) { derecha() }
            }
            contenido(Ver.n)
        }
    }
}

/** Lo que se ha buscado: su recuadro se enciende un momento. */
@Composable
private fun BoxScope.Mira(sk: Skin) {
    val p = sk.pal; val ro = LocalEsquina.current; val x = remember { Animatable(0f) }
    LaunchedEffect(Unit) { x.animateTo(1f, tween(220)); delay(800); x.animateTo(0f, tween(700)); Aj.mira = "" }
    Box(Modifier.matchParentSize().drawBehind {
        val v = x.value; if (v <= 0f) return@drawBehind
        val r = 22 * ro(); brilla(p.accent.copy(alpha = .55f * v), r.dp, 34.dp)
        val g = 2.5.dp.toPx(); drawRoundRect(p.accent, Offset(-g / 2, -g / 2), Size(size.width + g, size.height + g), CornerRadius(r * density + g / 2), Stroke(g), alpha = v)
    })
}

@Composable
internal fun Rotulo(texto: String, sk: Skin, primero: Boolean = false) =
    T(texto, 14.5f * sk.tk, sk.pal.muted, Modifier.padding(top = if (primero) 0.dp else 18.dp, bottom = 9.dp).semantics { heading() }, weight = FontWeight.SemiBold)
@Composable
internal fun Parrafo(texto: String, sk: Skin, modifier: Modifier = Modifier, color: Color = sk.pal.muted, centro: Boolean = false) =
    T(texto, 14.5f * sk.tk, color, modifier.then(if (centro) Modifier.fillMaxWidth() else Modifier), lh = 1.4f, align = if (centro) TextAlign.Center else TextAlign.Start)

/** Se abre y se recoge en alto (lo que solo hace falta con una de las opciones). */
@Composable
internal fun ColumnScope.Pliega(ve: Boolean, modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    val n = Mov.nivel(); val ms = Mov.ms(n, 350)
    AnimatedVisibility(ve, modifier, expandVertically(tween(ms, easing = CURVA), Alignment.Top) + fadeIn(tween(ms)), shrinkVertically(tween(ms * 4 / 5, easing = CURVA), Alignment.Top) + fadeOut(tween(ms * 3 / 5))) { contenido() }
}

/** El fondo de los mandos: un hueco del color del fondo de la app. */
internal fun DrawScope.hondo(p: Pal, r: Float, borde: Float, linea: Color) {
    drawRoundRect(p.bg.copy(alpha = .58f), cornerRadius = CornerRadius(r)); if (linea.alpha > 0f) drawRoundRect(linea, Offset(borde / 2, borde / 2), Size(size.width - borde, size.height - borde), CornerRadius(max(0f, r - borde / 2)), Stroke(borde))
}
private val BOTA = CubicBezierEasing(.3f, 1.5f, .5f, 1f)
/** Encendido (1) o apagado (0), llegando poco a poco. */
@Composable
internal fun enciende(on: Boolean, ms: Int = 220, bota: Boolean = false): Animado<Float> = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(Mov.nivel(), ms), easing = if (bota) BOTA else CURVA), label = "on")

// ================================================================ la tira: una opción, con la pastilla que se desliza
private class MemTira {
    var xs = IntArray(0); var ws = IntArray(0); val medido = mutableIntStateOf(0)
    var deX = 0f; var deW = 0f; val va = mutableIntStateOf(-1); val k = Animatable(1f)
    fun x(): Float { medido.intValue; val i = va.intValue; return if (i !in xs.indices) deX else deX + (xs[i] - deX) * VA.transform(k.value) }
    fun w(): Float { medido.intValue; val i = va.intValue; return if (i !in ws.indices) deW * (1 - k.value) else deW + (ws[i] - deW) * CURVA.transform(k.value) }
    /** Cuánto de la opción [j] tapa la pastilla (0 a 1). */
    fun tapa(j: Int): Float { if (j !in xs.indices) return 0f; val x = x(); val a = xs[j].toFloat(); val b = a + ws[j]; val v = ((min(x + w(), b) - max(x, a)) / max(1f, b - a)).coerceIn(0f, 1f); return v * v * (3 - 2 * v) }
    companion object { val VA = CubicBezierEasing(.3f, 1.25f, .5f, 1f) }
}

@Composable
internal fun Tira(ops: List<Pair<String, String>>, va: String, sk: Skin, dice: String, modifier: Modifier = Modifier, ancla: String = "", elige: (String) -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val i = ops.indexOfFirst { it.first == va }; val sel = if (p.light) Color.White else p.bg; val justo = LocalEstrecho.current
    val m = remember { MemTira().also { it.va.intValue = i } }
    LaunchedEffect(i) {
        if (i == m.va.intValue) return@LaunchedEffect
        val x = m.x(); val w = m.w(); val lv = Mov.nivel()
        m.k.snapTo(0f); if (w > 0f) { m.deX = x; m.deW = w } else if (i in m.xs.indices) { m.deX = m.xs[i] + m.ws[i] / 2f; m.deW = 0f }; m.va.intValue = i
        m.k.animateTo(1f, tween(Mov.ms(lv, 320), easing = LinearEasing))
    }
    Layout({
        ops.forEachIndexed { j, (id, n) ->
            Box(Modifier.semantics { role = Role.RadioButton; selected = j == i }.press(.94f, feel = true) { if (id != va) elige(id) }.padding(horizontal = if (justo) 5.dp else 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                val t = (if (justo) 13.5f else 14.5f) * sk.tk
                BasicText(n, Modifier.lines(t * 1.15f), style(t, p.muted, weight = if (j == i) FontWeight.Bold else FontWeight.SemiBold, lh = 1.15f, align = TextAlign.Center), color = { lerp(p.muted, sel, m.tapa(j)) })
            }
        }
    }, modifier.fillMaxWidth().ancla(ancla).semantics { contentDescription = dice }.drawBehind {
        val r = 24 * ro() * density; hondo(p, r, 1.dp.toPx(), ink(.13f)); val w = m.w(); val b = 5.dp.toPx()
        if (w > 0f) drawRoundRect(p.fg, Offset(m.x(), b), Size(w, size.height - 2 * b), CornerRadius(20 * ro() * density))
    }) { ms, c ->
        val b = 5.dp.roundToPx(); val libre = c.maxWidth - 2 * b; val n = ms.size
        val w = IntArray(n) { ms[it].maxIntrinsicWidth(Constraints.Infinity) }; val sobra = libre - w.sum()
        if (sobra >= 0) for (j in 0 until n) w[j] += sobra / n + (if (j < sobra % n) 1 else 0) else {
            // (no caben en un renglón: ceden las que pueden partirse en dos, según lo largas que son)
            val tope = IntArray(n) { ms[it].minIntrinsicWidth(Constraints.Infinity) }; var falta = -sobra
            for (v in 0 until 4) { val s = (0 until n).sumOf { if (w[it] > tope[it]) w[it] else 0 }; if (falta <= 0 || s == 0) break; val f0 = falta; for (j in 0 until n) if (w[j] > tope[j]) { val q = min(w[j] - tope[j], (f0.toFloat() * w[j] / s).roundToInt().coerceAtLeast(1)).coerceAtMost(falta); w[j] -= q; falta -= q } }
        }
        val alto = max(40.dp.roundToPx(), ms.indices.maxOfOrNull { ms[it].maxIntrinsicHeight(w[it]) } ?: 0); val q = ms.mapIndexed { j, x -> x.measure(Constraints.fixed(max(0, w[j]), alto)) }
        val x = IntArray(n); var va9 = b; for (j in 0 until n) { x[j] = va9; va9 += w[j] }
        if (!x.contentEquals(m.xs) || !w.contentEquals(m.ws)) { m.xs = x; m.ws = w; m.medido.intValue++ }
        layout(c.maxWidth, alto + 2 * b) { q.forEachIndexed { j, y -> y.place(x[j], b) } }
    }
}

// ================================================================ las fichas: se encienden con los dos colores
@Composable
internal fun Fichas(ops: List<Pair<String, String>>, va: String, sk: Skin, dice: String, modifier: Modifier = Modifier, ancla: String = "", lado: Boolean = false, elige: (String) -> Unit) {
    val m = modifier.fillMaxWidth().ancla(ancla).semantics { contentDescription = dice }
    if (!lado) { HFlow(8.dp, 8.dp, m) { for ((id, n) in ops) Ficha9(n, id == va, sk) { elige(id) } }; return }
    // (de lado: la elegida se ve sin tener que buscarla)
    val s = rememberScrollState(); val xs = remember { HashMap<String, IntArray>() }; val d = LocalDensity.current.density; val margen = if (LocalEstrecho.current) 14 else 18; val primera = remember { booleanArrayOf(true) }
    LaunchedEffect(va) {
        if (primera[0]) withFrameNanos { }; val q = xs[va] ?: return@LaunchedEffect; val a = q[0] - margen * d; val b = q[0] + q[1] + margen * d; val ve = s.viewportSize
        val y = if (b > s.value + ve) b - ve + 40 * d else if (a < s.value) a - 40 * d else { primera[0] = false; return@LaunchedEffect }
        if (primera[0]) s.scrollTo(y.roundToInt()) else s.animateScrollTo(y.roundToInt(), tween(320, easing = CURVA)); primera[0] = false
    }
    Row(m.sangra(margen.dp).horizontalScroll(s).padding(horizontal = margen.dp), Arrangement.spacedBy(8.dp)) { for ((id, n) in ops) Ficha9(n, id == va, sk, Modifier.onPlaced { val x = it.parentLayoutCoordinates?.localPositionOf(it, Offset.Zero)?.x ?: 0f; xs[id] = intArrayOf(x.roundToInt(), it.size.width) }) { elige(id) } }
}
@Composable
private fun Ficha9(n: String, on: Boolean, sk: Skin, modifier: Modifier = Modifier, toca: () -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val x = enciende(on); val gl = UiState.look.glowK; val t = 14.5f * sk.tk
    // (al encenderse, la letra es más gruesa: se le guarda el sitio para que las de al lado no salten)
    val tm = rememberTextMeasurer(2); val gorda = style(t, p.fg, weight = FontWeight.Bold); val an = remember(n, t) { tm.measure(n, gorda, softWrap = false, maxLines = 1).size.width }
    Box(modifier.semantics { role = Role.RadioButton; selected = on }.press(.95f, feel = true, onClick = toca).height(44.dp).drawBehind {
        val v = x.value; val r = 22 * ro() * density; val c = CornerRadius(r)
        if (v < 1f) hondo(p, r, 1.dp.toPx(), ink(.14f * (1 - v)))
        if (v > 0f) { if (gl > 0f) brilla(p.accent.copy(alpha = .42f * v), (22 * ro()).dp, (20 * gl).dp, 4.dp); drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = c, alpha = v) }
    }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        BasicText(n, Modifier.widthIn(min = (an / LocalDensity.current.density).dp), style(t, p.muted, weight = if (on) FontWeight.Bold else FontWeight.SemiBold, align = TextAlign.Center), softWrap = false, maxLines = 1, color = { lerp(p.muted, p.onAccent, x.value) })
    }
}

// ================================================================ los interruptores
private fun DrawScope.palanca(x: Float, p: Pal, grande: Boolean) {
    val v = x.coerceIn(0f, 1f); val c = CornerRadius(size.height / 2); val r = (if (grande) 10.5f else 8f) * density; val m = (if (grande) 4 else 3) * density
    if (v < 1f) drawRoundRect(ink(.18f), cornerRadius = c, alpha = 1 - v)
    if (v > 0f) { if (grande) drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = c, alpha = v) else drawRoundRect(p.accent, cornerRadius = c, alpha = v) }
    drawCircle(lerp(Color.White, p.onAccent, v), r, Offset(m + r + (size.width - 2 * m - 2 * r) * x, size.height / 2))
}
/** El interruptor suelto (el de un renglón o el de un título). */
@Composable
internal fun Palanca(on: Boolean, sk: Skin, dice: String, modifier: Modifier = Modifier, ancla: String = "", activo: Boolean = true, toca: () -> Unit) {
    val x = enciende(on, 280, true); val p = sk.pal
    Box(modifier.ancla(ancla).semantics { contentDescription = dice; role = Role.Switch; stateDescription = if (on) "Encendido" else "Apagado" }.press(.92f, activo, feel = true, onClick = toca).padding(horizontal = 2.dp, vertical = 8.dp)) { Spacer(Modifier.size(48.dp, 29.dp).drawBehind { palanca(x.value, p, true) }) }
}
/** El interruptor con su nombre (y, si hace falta, qué hace): encendido, su borde y su letra toman color. [arriba]: el que va en un título. */
@Composable
internal fun Tecla(n: String, on: Boolean, sk: Skin, modifier: Modifier = Modifier, nota: String = "", ancla: String = "", arriba: Boolean = false, activo: Boolean = true, toca: () -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val x = enciende(on); val y = enciende(on, 280, true); val t = 14.5f * sk.tk
    val hay = enciende(activo, 250); Row(modifier.ancla(ancla).then(if (arriba) Modifier else Modifier.fillMaxWidth()).graphicsLayer { alpha = .45f + .55f * hay.value }.semantics(mergeDescendants = true) { role = Role.Switch; stateDescription = if (on) "Encendido" else "Apagado"; if (!activo) disabled() }
        .press(.97f, activo, feel = true, onClick = toca).drawBehind { hondo(p, (if (arriba) 20 else 18) * ro() * density, 1.5.dp.toPx(), lerp(ink(.13f), p.accent.copy(alpha = .62f), x.value)) }
        .heightIn(min = if (arriba) 40.dp else 56.dp).padding(start = if (arriba) 11.5.dp else 13.5.dp, end = if (arriba) 15.5.dp else 14.5.dp, top = if (arriba) 4.dp else 9.5.dp, bottom = if (arriba) 4.dp else 9.5.dp),
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Spacer(Modifier.size(36.dp, 22.dp).drawBehind { palanca(y.value, p, false) })
        Column(if (arriba) Modifier else Modifier.weight(1f)) {
            BasicText(n, Modifier.lines(t * 1.2f), style(t, p.muted, weight = FontWeight.SemiBold, lh = 1.2f), color = { lerp(p.muted, p.fg, x.value) })
            if (nota.isNotEmpty()) T(nota, 13f * sk.tk, p.muted, Modifier.padding(top = 2.dp), weight = FontWeight.Medium, lh = 1.3f)
        }
    }
}
/** De dos en dos, todos igual de altos que el de al lado (con [una], o si alguna palabra no cabe entera en su mitad, uno debajo de otro). */
@Composable
internal fun Pares(modifier: Modifier = Modifier, una: Boolean = false, contenido: @Composable () -> Unit) = Layout(contenido, modifier.fillMaxWidth()) { ms, c ->
    val g = 8.dp.roundToPx(); val dos = (c.maxWidth - g) / 2; val n = if (una || ms.any { it.minIntrinsicWidth(Constraints.Infinity) > dos }) 1 else 2; val w = if (n == 1) c.maxWidth else dos
    val filas = ms.chunked(n).map { f -> val h = f.maxOf { it.maxIntrinsicHeight(w) }; f.map { it.measure(Constraints(w, w, h, max(h, 0))) } }
    layout(c.maxWidth, filas.sumOf { it[0].height } + g * max(0, filas.size - 1)) { var y = 0; for (f in filas) { f.forEachIndexed { i, q -> q.place(i * (w + g), y) }; y += f[0].height + g } }
}

// ================================================================ las barras de deslizar
/** Una barra con su nombre y su valor. [cambia]: mientras se mueve; [suelta]: al soltarla. [arco]: la de elegir un color. */
@Composable
internal fun Barra(n: String, valor: String, v: Float, de: Float, a: Float, paso: Float, sk: Skin, modifier: Modifier = Modifier, ancla: String = "", arco: Boolean = false, activo: Boolean = true, suelta: (Float) -> Unit = {}, cambia: (Float) -> Unit) {
    val p = sk.pal
    Column(modifier.fillMaxWidth().ancla(ancla).padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            T(n, 14.5f * sk.tk, p.muted, Modifier.weight(1f), weight = FontWeight.SemiBold)
            if (valor.isNotEmpty()) T(valor, 14f * sk.tk, p.fg, family = Mono, weight = FontWeight.SemiBold, ls = -.02f, maxLines = 1)
        }
        Carril(v, de, a, paso, sk, n, valor, arco, activo, suelta, cambia)
    }
}
@Composable
private fun Carril(v: Float, de: Float, a: Float, paso: Float, sk: Skin, dice: String, valor: String, arco: Boolean, activo: Boolean, suelta: (Float) -> Unit, cambia: (Float) -> Unit) {
    val p = sk.pal; val cur by rememberUpdatedState(v); val va by rememberUpdatedState(cambia); val fin by rememberUpdatedState(suelta); val d = LocalDensity.current.density
    var coge by remember { mutableStateOf(false) }; var toca by remember { mutableStateOf(false) }
    fun k(x: Float) = ((x - de) / max(.0001f, a - de)).coerceIn(0f, 1f)
    // (con el dedo, va con él; si cambia de otra manera —un toque, otra opción—, se desliza hasta su sitio)
    val pos = remember { Animatable(k(v)) }; LaunchedEffect(v, coge) { if (coge || Mov.nivel() == 0) pos.snapTo(k(v)) else pos.animateTo(k(v), tween(240, easing = CURVA)) }
    val bola = enciende(coge || toca, 180)
    fun en(x: Float, w: Float): Float { val r = 11 * d; var y = de + ((x - r) / max(1f, w - 2 * r)).coerceIn(0f, 1f) * (a - de); if (paso > 0) y = ((y - de) / paso).roundToInt() * paso + de; return y.coerceIn(de, a) }
    Spacer(Modifier.fillMaxWidth().layout { m, c -> val q = m.measure(c.copy(minHeight = 44.dp.roundToPx(), maxHeight = 44.dp.roundToPx())); layout(q.width, 32.dp.roundToPx()) { q.place(0, -3.dp.roundToPx()) } }
        .semantics { contentDescription = dice; if (valor.isNotEmpty()) stateDescription = valor; progressBarRangeInfo = ProgressBarRangeInfo(v.coerceIn(de, a), de..a); setProgress { x -> if (!activo) return@setProgress false; val y = x.coerceIn(de, a); va(y); fin(y); true } }
        .then(if (!activo) Modifier else Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); toca = true; waitForUpOrCancellation(); toca = false } }
            .pointerInput(de, a, paso) { detectTapGestures { o -> val y = en(o.x, size.width.toFloat()); if (y != cur) Toque.tick(); va(y); fin(y) } }
            .pointerInput(de, a, paso) {
                var ult = cur
                fun mueve(x: Float) { val y = en(x, size.width.toFloat()); if (y != ult) { ult = y; va(y); if (paso * 60 >= a - de) Toque.tick() } }
                detectHorizontalDragGestures(onDragStart = { o -> ult = cur; coge = true; mueve(o.x) }, onDragEnd = { coge = false; fin(ult) }, onDragCancel = { coge = false; fin(ult) }) { c, _ -> c.consume(); mueve(c.position.x) }
            })
        .drawBehind {
            val x = if (coge) k(cur) else pos.value; val r = 11 * density; val cy = size.height / 2; val cx = r + x * (size.width - 2 * r); val g = (if (arco) 6 else 5) * density; val c = CornerRadius(g / 2); val y = cy - g / 2; val b = bola.value
            if (arco) drawRoundRect(Brush.horizontalGradient(0f to Color(0xFFFF4040), .17f to Color(0xFFFFD83D), .33f to Color(0xFF4DFF5A), .5f to Color(0xFF3FE0FF), .67f to Color(0xFF4A5DFF), .83f to Color(0xFFFF4DEA), 1f to Color(0xFFFF4040)), Offset(0f, y), Size(size.width, g), c)
            else { drawRoundRect(ink(.15f), Offset(0f, y), Size(size.width, g), c); drawRoundRect(Brush.horizontalGradient(0f to p.accent, 1f to p.accent2, endX = max(1f, cx)), Offset(0f, y), Size(cx, g), c) }
            drawCircle(p.accent, r + (6 + 3 * b) * density, Offset(cx, cy), alpha = .22f + .12f * b); if (p.light) drawCircle(Color(0x22000000), r + density, Offset(cx, cy)); drawCircle(Color.White, r, Offset(cx, cy))
        })
}

// ================================================================ los colores
/** Un color (o una luz) de la cuadrícula: cómo se pinta su redondel. */
internal class Redondel(val id: String, val nombre: String, val pinta: @Composable (Modifier) -> Unit)
@Composable
internal fun Redondeles(ops: List<Redondel>, va: String, sk: Skin, dice: String, modifier: Modifier = Modifier, ancla: String = "", elige: (String) -> Unit) {
    val p = sk.pal; val gl = UiState.look.glowK
    Column(modifier.fillMaxWidth().ancla(ancla).then(if (LocalEstrecho.current) Modifier.sangra(9.dp) else Modifier).semantics { contentDescription = dice }, Arrangement.spacedBy(12.dp)) {
        for (f in ops.chunked(5)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            for (o in f) {
                val on = o.id == va; val x = enciende(on, 300, true); val y = enciende(on)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on }.press(.9f, feel = true) { elige(o.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(48.dp).drawBehind {
                        val v = y.value; if (v <= 0f) return@drawBehind
                        if (gl > 0f) brilla(p.accent.copy(alpha = .6f * v), 24.dp, (22 * gl).dp); val r = (24 + 4.25f * x.value) * density; drawCircle(p.accent, r, style = Stroke(2.5f * density), alpha = v)
                    }) { o.pinta(Modifier.fillMaxSize()) }
                    // (una palabra larga no se parte: se sale un poco por los dos lados)
                    val una = ' ' !in o.nombre; val t = 12.5f * min(sk.tk, if (una && o.nombre.length > 9) 1.05f else 1.12f)
                    BasicText(o.nombre, Modifier.padding(top = 7.dp).then(if (una) Modifier.wrapContentWidth(unbounded = true) else Modifier).lines(t * 1.15f), softWrap = !una, style = style(t, p.muted, weight = FontWeight.SemiBold, lh = 1.15f, align = TextAlign.Center, ls = if (LocalEstrecho.current) -.02f else 0f), color = { lerp(p.muted, p.fg, y.value) })
                }
            }
            repeat(5 - f.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
/** Un redondel con su degradado y un filo de luz. */
internal fun Modifier.redondel(haz: (Size) -> Brush): Modifier = drawWithCache { val b = haz(size); onDrawBehind { drawCircle(b); drawCircle(Color.White, size.minDimension / 2 - .5f * density, style = Stroke(density), alpha = .18f) } }

// ================================================================ los dibujos para elegir
internal class Opcion9(val id: String, val nombre: String, val dibujo: @Composable () -> Unit)
@Composable
internal fun Dibujitos(ops: List<Opcion9>, va: String, sk: Skin, dice: String, modifier: Modifier = Modifier, ancla: String = "", elige: (String) -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val gl = UiState.look.glowK
    Row(modifier.fillMaxWidth().ancla(ancla).height(IntrinsicSize.Min).semantics { contentDescription = dice }, Arrangement.spacedBy(8.dp)) {
        for (o in ops) {
            val on = o.id == va; val x = enciende(on, 250)
            Column(Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on }.press(.96f, feel = true) { elige(o.id) }.drawBehind {
                val v = x.value; val r = 16 * ro(); if (v > 0f && gl > 0f) brilla(p.accent.copy(alpha = .34f * v), r.dp, (18 * gl).dp); hondo(p, r * density, 1.5.dp.toPx(), lerp(ink(.13f), p.accent, v))
            }.heightIn(min = 78.dp).padding(horizontal = 5.dp, vertical = 10.5.dp), Arrangement.spacedBy(7.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                o.dibujo(); val t = 13f * sk.tk
                val una = ' ' !in o.nombre
                BasicText(o.nombre, Modifier.then(if (una) Modifier.wrapContentWidth(unbounded = true) else Modifier).lines(t * 1.15f), softWrap = !una, style = style(t, p.muted, weight = FontWeight.SemiBold, lh = 1.15f, align = TextAlign.Center), color = { lerp(p.muted, p.fg, x.value) })
            }
        }
    }
}

// ================================================================ renglones, botones y campos
/** Un renglón: su dibujo, su nombre, qué es y, a la derecha, lo que toque. */
@Composable
internal fun RenglonAj(dib: Dibujo?, n: String, nota: String, sk: Skin, modifier: Modifier = Modifier, ancla: String = "", primero: Boolean = false, derecha: @Composable () -> Unit = {}) {
    val p = sk.pal
    Row(modifier.fillMaxWidth().ancla(ancla).drawBehind { if (!primero) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }.heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (dib != null) Dibuja(dib, 23f, p.accent)
        Column(Modifier.weight(1f)) {
            T(n, 15.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f)
            if (nota.isNotEmpty()) T(nota, 13.5f * sk.tk, p.muted, weight = FontWeight.Medium, lh = 1.3f)
        }
        derecha()
    }
}
/** Un renglón que se abre: al tocar su nombre salen debajo sus detalles (la flechita gira); lo de la derecha sigue a lo suyo. */
@Composable
internal fun RenglonAbre(dib: Dibujo?, n: String, nota: String, sk: Skin, abierto: Boolean, abre: () -> Unit, modifier: Modifier = Modifier, ancla: String = "", primero: Boolean = false, derecha: @Composable () -> Unit = {}, dentro: @Composable ColumnScope.() -> Unit) {
    val p = sk.pal; val gira = enciende(abierto, 260)
    Column(modifier.fillMaxWidth().ancla(ancla)) {
        Row(Modifier.fillMaxWidth().drawBehind { if (!primero) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) { stateDescription = if (abierto) "Abierto" else "Cerrado" }.press(.98f, feel = true, onClick = abre).heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (dib != null) Dibuja(dib, 23f, p.accent)
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(n, 15.5f * sk.tk, p.fg, Modifier.weight(1f, fill = false), weight = FontWeight.Bold, lh = 1.25f)
                        Dibuja(Dib.BAJA, 16f, p.muted, Modifier.graphicsLayer { rotationZ = 180 * gira.value }, sw = 2.6f)
                    }
                    if (nota.isNotEmpty()) T(nota, 13.5f * sk.tk, p.muted, weight = FontWeight.Medium, lh = 1.3f)
                }
            }
            derecha()
        }
        Pliega(abierto) { Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 16.dp), content = dentro) }
    }
}
/** Lo que se está bajando: cuánto lleva, con su raya, que avanza sin saltos. */
@Composable
internal fun Bajando(dice: String, hecho: Long, total: Long, sk: Skin, modifier: Modifier = Modifier) {
    val p = sk.pal; val q = if (total > 0) (hecho.toDouble() / total).coerceIn(0.0, 1.0).toFloat() else 0f; val x = animateFloatAsState(q, tween(Mov.ms(Mov.nivel(), 400), easing = LinearEasing), label = "baja")
    Column(modifier.fillMaxWidth().padding(bottom = 14.dp).semantics(mergeDescendants = true) { progressBarRangeInfo = ProgressBarRangeInfo(q, 0f..1f) }) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            T(dice, 13.5f * sk.tk, p.muted, Modifier.weight(1f), weight = FontWeight.Medium, lh = 1.3f)
            if (total > 0) T("${(q * 100).roundToInt()} %", 13.5f * sk.tk, p.fg, family = Mono, weight = FontWeight.SemiBold, ls = -.02f, maxLines = 1)
        }
        Spacer(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).drawBehind {
            val c = CornerRadius(size.height / 2); drawRoundRect(ink(.15f), cornerRadius = c); val w = max(size.height, size.width * x.value); if (x.value > 0f) drawRoundRect(Brush.horizontalGradient(0f to p.accent, 1f to p.accent2, endX = max(1f, w)), size = Size(w, size.height), cornerRadius = c)
        })
    }
}
/** Un botón que pide un segundo toque antes de borrar nada. */
@Composable
internal fun BotonSeguro(texto: String, sk: Skin, modifier: Modifier = Modifier, ancla: String = "", toca: () -> Unit) {
    var seguro by remember { mutableStateOf(false) }; LaunchedEffect(seguro) { if (seguro) { delay(3000); seguro = false } }
    BotonAj(if (seguro) "¿Seguro? Toca otra vez" else texto, sk, modifier, ancla = ancla) { if (seguro) { seguro = false; toca() } else seguro = true }
}
@Composable
internal fun BotonAj(texto: String, sk: Skin, modifier: Modifier = Modifier, principal: Boolean = false, activo: Boolean = true, ancla: String = "", dib: Dibujo? = null, justo: Boolean = false, toca: () -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val c = if (principal) p.onAccent else p.fg
    Row(modifier.ancla(ancla).semantics { role = Role.Button }.press(.95f, activo, feel = true, onClick = toca).height(44.dp).drawBehind {
        val r = CornerRadius(22 * ro() * density); val a = if (activo) 1f else .5f; if (principal) drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = r, alpha = a) else drawRoundRect(ink(.09f), cornerRadius = r, alpha = a)
    }.graphicsLayer { alpha = if (activo) 1f else .55f }.padding(horizontal = if (justo) 10.dp else 18.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (dib != null) Dibuja(dib, 18f, c)
        T(texto, 14.5f * min(sk.tk, 1.12f), c, Modifier.cabe(), weight = FontWeight.Bold, lh = 1.2f, maxLines = 1, align = TextAlign.Center)
    }
}
/** Dos botones, a partes iguales (si lo que pone uno no cabe en su mitad, uno debajo de otro). */
@Composable
internal fun ParDeBotones(modifier: Modifier = Modifier, contenido: @Composable (Modifier) -> Unit) = Layout({ contenido(Modifier) }, modifier.fillMaxWidth()) { ms, c ->
    val g = 9.dp.roundToPx(); val n = max(1, ms.size); val parte = (c.maxWidth - g * (n - 1)) / n; val baja = ms.any { it.maxIntrinsicWidth(Constraints.Infinity) > parte }; val w = if (baja) c.maxWidth else parte
    val q = ms.map { it.measure(Constraints(w, w, 0, Constraints.Infinity)) }
    layout(c.maxWidth, if (baja) q.sumOf { it.height } + g * (n - 1) else q.maxOfOrNull { it.height } ?: 0) { var y = 0; q.forEachIndexed { i, x -> if (baja) { x.place(0, y); y += x.height + g } else x.place(i * (w + g), 0) } }
}

/** Para escribir: al cambiar lo escrito sale el botón de guardarlo (también con «Listo» del teclado). [escribe]: sale ya con el teclado puesto. */
@Composable
internal fun CampoAj(valor: String, pista: String, sk: Skin, modifier: Modifier = Modifier, ancla: String = "", max: Int = 30, clave: Boolean = false, vacioVale: Boolean = true, escribe: Boolean = false, guarda: (String) -> Unit) {
    val p = sk.pal; val ro = LocalEsquina.current; val fm = LocalFocusManager.current; var x by remember(valor) { mutableStateOf(valor) }; var dentro by remember { mutableStateOf(false) }; val luz = enciende(dentro)
    // (el teclado se ha ido con «atrás»: ya no se escribe)
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; fm.clearFocus() } }
    val nuevo = x.trim() != valor.trim() && (vacioVale || x.isNotBlank()); val ya by rememberUpdatedState { if (nuevo) guarda(x.trim()); fm.clearFocus() }
    val aqui = remember { FocusRequester() }; if (escribe) LaunchedEffect(Unit) { withFrameNanos { }; aqui.requestFocus() }
    Box(modifier.fillMaxWidth().ancla(ancla).height(50.dp).drawBehind { hondo(p, 25 * ro() * density, 1.dp.toPx(), lerp(ink(.14f), p.accent, luz.value)) }) {
        BasicTextField(x, { x = it.take(max) }, Modifier.fillMaxSize().focusRequester(aqui).onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = pista }, singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            visualTransformation = if (clave && !dentro) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = if (clave) KeyboardType.Password else KeyboardType.Text, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { ya() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(start = 19.dp, end = 52.dp), contentAlignment = Alignment.CenterStart) { if (x.isEmpty()) T(pista, 16f * sk.tk, p.muted, maxLines = 1); campo() } })
        val s = enciende(nuevo, 260, true)
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).graphicsLayer { val v = s.value; alpha = v.coerceIn(0f, 1f); scaleX = v; scaleY = v }) {
            if (nuevo) Box(Modifier.size(38.dp).semantics { contentDescription = "Guardar"; role = Role.Button }.press(.88f, feel = true) { ya() }.drawBehind { drawCircle(cssLinear(120f, size, 0f to p.accent, 1f to p.accent2)) }, contentAlignment = Alignment.Center) { Dibuja(Dib.BIEN, 20f, p.onAccent, sw = 2.6f) }
        }
    }
}

/** Una pastilla con cómo está algo: bien (verde) o por hacer. */
@Composable
internal fun Pastillita(texto: String, sk: Skin, bien: Boolean = true) {
    val p = sk.pal; val c = if (bien) p.good else p.muted
    Row(Modifier.height(28.dp).drawBehind { val g = 1.5.dp.toPx(); drawRoundRect(c.copy(alpha = .6f), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(size.height / 2), Stroke(g)) }.padding(start = if (bien) 10.5.dp else 12.5.dp, end = 12.5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (bien) Dibuja(Dib.BIEN, 14f, c, sw = 3f)
        T(texto, 13f * sk.tk, c, weight = FontWeight.Bold, maxLines = 1)
    }
}
