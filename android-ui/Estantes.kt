package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.onClick
import kotlinx.coroutines.flow.collectLatest

/**
 * 9.0 beta 5 · Lo que comparten las pestañas nuevas (Música, Buscar, Listas y Tú): el título con sus botones y su lupa, las fichas para
 * elegir qué se ve, la fila de una canción, las portadas que van juntas y la corredera del borde, para correr una lista larga con el dedo.
 */

// ================================================================ arriba
/** Lo que ocupa el título de una pestaña, en dp. */
internal const val DINTEL = 60f

/** La lupa de una pestaña: si está abierta y lo que se ha escrito en ella. */
internal class Lupa {
    var on by mutableStateOf(false); private set
    var q by mutableStateOf("")
    fun abre() { on = true }
    /** true si estaba abierta («atrás» la cierra antes de irse a otro sitio). */
    fun cierra(): Boolean { if (!on) return false; on = false; q = ""; return true }
}

/**
 * 9.0 beta 5 · Lo que tapa por arriba lo que se desliza: aparece al subirlo ([s], de 0 a 1), liso hasta [lleno] y fundiéndose hasta [fin], en dp. Empieza
 * por detrás de la hora ([UiState.techo]): si empezase donde la pantalla, se vería el corte.
 */
internal fun Modifier.tapaArriba(c: Color, lleno: Float, fin: Float, s: () -> Float): Modifier = drawBehind {
    val v = s().coerceIn(0f, 1f); if (v <= 0f) return@drawBehind
    val t = UiState.techo * density; val h = fin * density
    drawRect(Brush.verticalGradient(0f to c, (t + lleno * density) / (t + h) to c, 1f to c.copy(alpha = 0f), startY = -t, endY = h), Offset(0f, -t), Size(size.width, t + h), alpha = v)
}
/** Con lo de encima (la franja de la hora) dentro: al apagarse o moverse entera ([pasoDePantalla]), lo que [tapaArriba] pinta ahí va con ella. */
internal fun Modifier.masAlta(cambia: Modifier): Modifier = layout { m, c ->
    val t = (UiState.techo * density).roundToInt(); val q = m.measure(c.copy(minHeight = c.minHeight + t, maxHeight = c.maxHeight + t)); layout(q.width, q.height - t) { q.place(0, -t) }
} then cambia then Modifier.layout { m, c -> val t = (UiState.techo * density).roundToInt(); val q = m.measure(c.copy(minHeight = max(0, c.minHeight - t), maxHeight = max(0, c.maxHeight - t))); layout(q.width, q.height + t) { q.place(0, t) } }

/** El título de una pestaña y, a la derecha, sus botones; el fondo aparece al subir lo de debajo ([s], de 0 a 1). Con [lupa], se escribe ahí mismo; con [atras], una flecha para volver. */
@Composable
internal fun Dintel(sk: Skin, titulo: String, s: () -> Float, lupa: Lupa? = null, pista: String = "", sitio: String = "", atras: (() -> Unit)? = null, derecha: @Composable RowScope.() -> Unit = {}) {
    val p = sk.pal; val abierta = lupa?.on == true; val x = animateFloatAsState(if (abierta) 1f else 0f, tween(Mov.ms(Mov.nivel(), 250), easing = CURVA), label = "lupa")
    Box(Modifier.fillMaxWidth().height(DINTEL.dp).tapaArriba(p.bg, 50f, DINTEL + 12f, s)) {
        Row(Modifier.fillMaxSize().padding(start = if (atras == null) 20.dp else 6.dp, end = if (lupa == null) 9.dp else 53.dp), verticalAlignment = Alignment.CenterVertically) {
            if (atras != null) Redondo(Dib.ATRAS, "Volver", p.fg, "dintel-atras", 24f, atras)
            T(titulo, 27f * min(sk.tk, 1.15f), p.fg, Modifier.weight(1f).graphicsLayer { alpha = 1f - x.value }.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.045f, maxLines = 1,
                brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .05f to p.fg, .5f to p.accent, 1f to p.accent2) })
            if (!abierta) Row(Modifier.graphicsLayer { alpha = 1f - x.value }, verticalAlignment = Alignment.CenterVertically, content = derecha)
        }
        if (lupa != null) {
            if (abierta) LupaCampo(lupa, pista, sitio, sk) { x.value }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 9.dp)) {
                Box(Modifier.graphicsLayer { val v = x.value; alpha = 1f - v; rotationZ = 90 * v; scaleX = 1f - .3f * v; scaleY = scaleX }) { Dibuja(Dib.BUSCAR, 22f, p.fg, Modifier.padding(11.dp)) }
                Box(Modifier.graphicsLayer { val v = x.value; alpha = v; rotationZ = -90 * (1f - v); scaleX = .7f + .3f * v; scaleY = scaleX }) { Dibuja(Dib.QUITA, 22f, p.fg, Modifier.padding(11.dp)) }
                Redondo(Dibujo(""), if (abierta) "Dejar de buscar" else pista, Color.Transparent, "$sitio-lupa") { if (!lupa.cierra()) lupa.abre() }
            }
        }
    }
}
@Composable
private fun BoxScope.LupaCampo(lupa: Lupa, pista: String, sitio: String, sk: Skin, x: () -> Float) {
    val p = sk.pal; val foco = remember { FocusRequester() }; val fm = LocalFocusManager.current
    LaunchedEffect(Unit) { withFrameNanos { }; try { foco.requestFocus() } catch (ignored: IllegalStateException) { } }
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; fm.clearFocus() } }
    Box(Modifier.align(Alignment.CenterStart).padding(start = 14.dp, end = 57.dp).fillMaxWidth().height(46.dp).graphicsLayer { val v = x(); alpha = v; translationX = 18 * (1f - v) * density }.spot("$sitio-campo").background(ink(.1f), CircleShape)) {
        BasicTextField(lupa.q, { lupa.q = it.take(60) }, Modifier.fillMaxSize().focusRequester(foco).semantics { contentDescription = pista }, singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fm.clearFocus() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (lupa.q.isEmpty()) T(pista, 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1); campo() } })
    }
}
/** Cuánto se ha subido ya la lista, de 0 a 1 (para el fondo del título). */
internal fun LazyListState.subida(d: Float): Float = if (firstVisibleItemIndex > 0) 1f else min(1f, firstVisibleItemScrollOffset / (36 * d))

// ================================================================ qué se ve
/** Las fichas: una elegida; si no caben, se deslizan de lado (y la elegida, siempre a la vista). */
@Composable
internal fun Fichitas(ops: List<Pair<String, String>>, va: String, sk: Skin, sitio: String, modifier: Modifier = Modifier, lados: Float = 20f, elige: (String) -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val sc = rememberScrollState(); val donde = remember { HashMap<String, IntArray>() }
    LaunchedEffect(va, ops.size) { withFrameNanos { }; val q = donde[va] ?: return@LaunchedEffect; val a = (q[0] + q[1] / 2 - sc.viewportSize / 2).coerceIn(0, max(0, sc.maxValue)); if (lv == 0) sc.scrollTo(a) else sc.animateScrollTo(a, tween(Mov.ms(lv, 280), easing = CURVA)) }
    Row(modifier.fillMaxWidth().horizontalScroll(sc).padding(horizontal = lados.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((k, n) in ops) key(k) {
            val on = k == va; val x = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else 200), label = k)
            Box(Modifier.height(44.dp).onPlaced { donde[k] = intArrayOf(it.positionInParent().x.roundToInt(), it.size.width) }.spot("$sitio-$k").semantics { contentDescription = n; role = Role.RadioButton; selected = on }.press(feel = true) { elige(k) }
                .clip(CircleShape).background(ink(.07f)).aColor(p) { x.value }.padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
                T(n, 14.5f * sk.tk, if (on) p.onAccent else p.fg, weight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** «Recientes ⌄»: en qué orden van. Al tocarlo se despliegan los demás. */
@Composable
internal fun Ordenar(ops: List<Pair<String, String>>, va: String, sk: Skin, sitio: String, que: String = "Orden", elige: (String) -> Unit) {
    val p = sk.pal; var abierto by remember { mutableStateOf(false) }; val d = LocalDensity.current; val quien = ops.firstOrNull { it.first == va } ?: ops[0]
    LaunchedEffect(UiState.hideN) { abierto = false }   // (si la pantalla se aparta con la lista desplegada, se recoge)
    val g = animateFloatAsState(if (abierto) 180f else 0f, tween(Mov.ms(Mov.nivel(), 240), easing = CURVA), label = "flecha")
    Box {
        Row(Modifier.height(44.dp).spot(sitio).semantics { contentDescription = "$que: ${quien.second}"; role = Role.DropdownList }.press(feel = true) { abierto = true }.padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            T(quien.second, 14.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1)
            Dibuja(Dib.BAJA, 18f, p.muted, Modifier.graphicsLayer { rotationX = g.value })
        }
        if (abierto) Popup(Alignment.TopEnd, IntOffset(0, with(d) { 42.dp.roundToPx() }), { abierto = false }) {
            val e = remember { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(e) { e.animateTo(1f, tween(Mov.ms(Mov.nivel(), 200), easing = CURVA)) }
            Column(Modifier.graphicsLayer { val x = e.value; alpha = x; scaleX = .86f + .14f * x; scaleY = scaleX; transformOrigin = TransformOrigin(1f, 0f) }.padding(12.dp).glow(shadow(.6f), (18f * sk.round).dp, 26.dp, 8.dp, 0.dp).clip(sk.r(18f)).background(p.panelSolid).border(sk.b, p.line2, sk.r(18f)).width(208.dp).heightIn(max = 396.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                for ((k, n) in ops) {
                    val on = k == va
                    Row(Modifier.fillMaxWidth().height(48.dp).semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on }.clickable(remember { MutableInteractionSource() }, null) { Toque.tick(); abierto = false; elige(k) }.padding(start = 18.dp, end = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        T(n, 15.5f * sk.tk, if (on) p.accent else p.fg, Modifier.weight(1f), weight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        if (on) Dibuja(Dib.BIEN, 18f, p.accent, sw = 2.6f)
                    }
                }
            }
        }
    }
}

/** Un botón con su dibujo, para poner música: el principal, con los dos colores; el otro, en gris. */
@Composable
internal fun BotonDib(texto: String, dib: Dibujo, sk: Skin, sitio: String, modifier: Modifier = Modifier, principal: Boolean = false, toca: () -> Unit) {
    val p = sk.pal; val c = if (principal) p.onAccent else p.fg; val letra = 15.5f * min(sk.tk, 1.15f)
    BoxWithConstraints(modifier.height(50.dp).spot(sitio).semantics { contentDescription = texto; role = Role.Button }.press(.97f, feel = true, onClick = toca).clip(CircleShape).then(if (principal) Modifier.aColor(p) else Modifier.background(ink(.09f))), Alignment.Center) {
        // (en un móvil estrecho o con la letra grande, lo que haga falta más pequeña: cortado no se entiende)
        val cabe = maxWidth.value >= 130; val lado = if (cabe) 14f else 9f; val tam = tamQueCabe(texto, style(40f, c, weight = FontWeight.Bold, lh = 1.25f), maxWidth.value - 2 * lado - 28f, letra)
        Row(Modifier.padding(horizontal = lado.dp), Arrangement.spacedBy(if (cabe) 8.dp else 6.dp), Alignment.CenterVertically) { Dibuja(dib, 20f, c, sw = 2.1f); T(texto, tam, c, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1) }
    }
}
/** «Reproducir» (en su orden) y «Aleatorio», a medias. */
@Composable
internal fun DosBotones(sk: Skin, sitio: String, modifier: Modifier = Modifier, pon: (Boolean) -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BotonDib("Reproducir", Dib.PLAY, sk, "$sitio-toca", Modifier.weight(1f), true) { pon(false) }
        BotonDib("Aleatorio", Dib.ALEATORIO, sk, "$sitio-azar", Modifier.weight(1f)) { pon(true) }
    }
/** Unas canciones, desde la primera o barajadas (y el botón de aleatorio del reproductor se queda como se ha pedido). */
internal fun suenan(ids: List<String>, azar: Boolean, desde: Int = -1, src: String = "library") {
    if (ids.isEmpty()) return
    if (Prefs.bool("shuffle", false) != azar && desde < 0) { Prefs.set("shuffle", azar); Player.barSync() }
    Player.playQueue(ids, if (desde >= 0) desde else if (azar) (Math.random() * ids.size).toInt() else 0, src)
}

// ================================================================ una canción
/** Lo que ocupa en alto la fila de una canción, en dp. */
internal const val FILA = 64f

/** Un renglón con lo que se busca ([q]) en el color del momento. */
@Composable
internal fun Resalta(texto: String, q: String, size: Float, color: Color, sk: Skin, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal, lh: Float = 1.3f, lineas: Int = 1) {
    if (q.isBlank()) return T(texto, size, color, modifier, weight = weight, lh = lh, maxLines = lineas)
    val m = remember(texto, q) { Hallar.marca(texto, q) }; val ac = sk.pal.accent
    BasicText(remember(texto, m, ac) { buildAnnotatedString { append(texto); for (r in m) addStyle(SpanStyle(color = ac, fontWeight = FontWeight.Bold), r.first, min(texto.length, r.last + 1)) } }, modifier.lines(size * lh), style = style(size, color, weight = weight, lh = lh), maxLines = lineas, overflow = TextOverflow.Ellipsis)
}

/**
 * Un renglón de una lista: su dibujo a la izquierda ([ancho] dp), sus textos y, a la derecha del todo, un solo botón. El que [suena] se
 * enciende poco a poco, con sus barras encima del dibujo ([velo]: la forma de lo que lo oscurece; sin ella, van en su color). Tocarlo lo pone.
 */
@Composable
internal fun Renglon9(sk: Skin, suena: Boolean, sitio: String, modifier: Modifier = Modifier, clave: Any? = sitio, ancho: Float = 50f, velo: Shape? = sk.r(10f), cara: @Composable BoxScope.(() -> Float) -> Unit, junto: (@Composable () -> Unit)? = null, fin: @Composable () -> Unit = {}, toca: () -> Unit, textos: @Composable ColumnScope.() -> Unit) {
    val p = sk.pal; val luz = remember(clave) { Animatable(if (suena) 1f else 0f) }; val viva by remember(clave) { derivedStateOf { luz.value > 0f } }
    if (suena || viva) LaunchedEffect(suena) { luz.animateTo(if (suena) 1f else 0f, tween(Mov.ms(Mov.nivel(), 380), easing = CURVA)) }
    Row(modifier.fillMaxWidth().heightIn(min = FILA.dp).then(if (viva) Modifier.drawBehind { drawRect(Brush.horizontalGradient(0f to p.wash, .85f to p.wash.copy(alpha = 0f)), alpha = luz.value) } else Modifier).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = FILA.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button; selected = suena }.press(.985f, feel = true, onClick = toca).padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(ancho.dp).heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
                cara { luz.value }
                if (viva) Box(Modifier.matchParentSize().graphicsLayer { alpha = luz.value }.then(if (velo != null) Modifier.clip(velo).background(Color(0x85000000)) else Modifier), contentAlignment = Alignment.Center) { Sonando(if (velo != null) Color.White else p.accent, Bar.playing, Modifier.size(20.dp, 17.dp)) }
            }
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp), content = textos)
            junto?.invoke()
        }
        fin()
    }
}

/**
 * Una canción: su portada (o su número, en un disco), cómo se llama, de quién es y [detras] (lo que dura, las veces que ha sonado…). Debajo, si hay
 * algo que contar de ella, [nota]. Tocarla la pone; los tres puntos, todo lo demás.
 */
@Composable
internal fun FilaMusica(sk: Skin, t: UiTrack, suena: Boolean, sitio: String, modifier: Modifier = Modifier, detras: String = reloj(t.dur), numero: String = "", q: String = "", quien: String = t.artist.ifBlank { "Sin artista" }, corazon: Boolean = true, nota: String = "", fin: (@Composable () -> Unit)? = null, toca: () -> Unit) {
    val p = sk.pal; val mala = remember(t.id, t.demo) { !t.demo && Lib.byId(t.id)?.let { Biblio.quality(it)?.tier } == "baja" }
    Renglon9(sk, suena, sitio, modifier, t.id, if (numero.isEmpty()) 50f else 34f, if (numero.isEmpty()) sk.r(10f) else null,
        { luz -> if (numero.isEmpty()) Cover(t, sk, 50f, 10f) else T(numero, 15.5f * min(sk.tk, 1.15f), p.muted, Modifier.graphicsLayer { alpha = 1f - luz() }, weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1, num = true) },
        if (t.liked && corazon && fin == null) ({ Box(Modifier.semantics { contentDescription = "Favorita" }) { HeartIco(Dib.CORAZON, true, t.id, 16f, p.accent, p.muted, 22f) } }) else null,
        fin ?: { Redondo(Dib.MAS, "Más opciones de ${t.title}", p.muted, "$sitio-mas", 20f) { MenuCancion.open(t.id) } }, toca) {
        Resalta(t.title, q, 16f * sk.tk, if (suena) p.accent else p.fg, sk, if (nota.isEmpty()) Modifier else Modifier.padding(top = 8.dp), weight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mala) Spacer(Modifier.padding(end = 6.dp).size(7.dp).semantics { contentDescription = "Poca calidad" }.background(p.bad, CircleShape))
            if (t.demo || t.mine) T(if (t.mine) "Tu voz" else "Prueba", 12f * min(sk.tk, 1.15f), if (t.mine) p.good else p.muted, Modifier.padding(end = 7.dp).background(if (t.mine) p.good.copy(alpha = .14f) else ink(.09f), CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            val de = if (t.demo) "" else quien
            if (de.isNotEmpty()) Resalta(de, q, 14f * sk.tk, p.muted, sk, Modifier.weight(1f, false), lh = 1.35f)
            if (detras.isNotEmpty()) T(if (de.isEmpty()) detras else " · $detras", 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
        }
        if (nota.isNotEmpty()) T(nota, 13.5f * sk.tk, p.faint, Modifier.padding(top = 1.dp, bottom = 8.dp), lh = 1.36f, maxLines = 3)
    }
}

/** El título de un trozo de la pantalla y, a la derecha, lo que lleva a todo lo demás («Ver las 12»). */
@Composable
internal fun Titulillo(texto: String, sk: Skin, modifier: Modifier = Modifier, ver: String = "", sitio: String = "", toca: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().heightIn(min = 46.dp).padding(start = 20.dp, end = if (ver.isEmpty()) 20.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Titular(texto, sk, tam = 20f) }
        if (ver.isNotEmpty()) Row(Modifier.height(44.dp).spot(sitio).semantics { role = Role.Button }.press(feel = true, onClick = toca).padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) { T(ver, 14.5f * sk.tk, sk.pal.muted, weight = FontWeight.SemiBold, maxLines = 1); Dibuja(Dib.SIGUE, 17f, sk.pal.muted) }
    }

// ================================================================ portadas
/** Las portadas de unas canciones, juntas: cuatro en cuadro o, si no hay tantas, la primera entera. Sin ninguna, la inicial de [nombre]. [lado]: lo que miden, en dp. */
@Composable
internal fun Caras(ids: List<String>, nombre: String, tono: Float, sk: Skin, modifier: Modifier, lado: Float) {
    val c = remember(ids) { ids.take(4).map { Inicio.cover(Lib.byId(it)) } }
    Box(modifier) {
        if (c.size >= 4) Column(Modifier.fillMaxSize()) { for (i in 0..1) Row(Modifier.weight(1f)) { for (j in 0..1) HCover(c[i * 2 + j], sk, Modifier.weight(1f).fillMaxHeight(), lado * .17f, (lado / 2).roundToInt()) } }
        else HCover(c.firstOrNull() ?: remember(nombre, tono) { JSONObject().put("i", nombre.trim().take(1).uppercase()).put("h", tono.toDouble()) }, sk, Modifier.fillMaxSize(), lado * .36f, lado.roundToInt())
    }
}
/** El color de un montón, por su primera canción. */
internal fun tonoDe(m: Monton): Float = (m.caras.firstOrNull() ?: m.ids.firstOrNull())?.let { Lib.byId(it) }?.let { Momento.phHue(it).toFloat() } ?: 280f

/** Un artista: su portada en redondo, con una órbita alrededor que llega hasta donde le has escuchado ([peso], de 0 a 1). */
@Composable
internal fun Artista9(m: Monton, peso: Float, sk: Skin, lado: Float, sitio: String, modifier: Modifier = Modifier, suena: Boolean = false, debajo: String = Discoteca.canciones(m.ids.size), toca: () -> Unit) {
    val p = sk.pal; val v = remember(m.clave) { Animatable(if (Mov.nivel() == 0) peso else 0f) }; LaunchedEffect(peso) { v.animateTo(peso, tween(Mov.ms(Mov.nivel(), 700), easing = CURVA)) }
    Column(modifier.width(lado.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.96f, feel = true, onClick = toca), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(lado.dp).drawBehind {
            val w = 2.5f * density; val r = size.width / 2 - 3 * density; val c = center
            drawCircle(ink(.1f), r, c, style = Stroke(w))
            val x = v.value; if (x > .004f) {
                rotate(-90f, c) { drawArc(Brush.sweepGradient(0f to p.accent, max(.02f, x) to p.accent2, 1f to p.accent2, center = c), 0f, 360 * x, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round)) }
                val a = (x * 2 - .5f) * Math.PI.toFloat(); drawCircle(p.accent2, 4.5f * density, Offset(c.x + r * kotlin.math.cos(a), c.y + r * kotlin.math.sin(a)))
            }
        }.padding(8.dp)) {
            Caras(m.caras.take(1), m.nombre, tonoDe(m), sk, Modifier.fillMaxSize().clip(CircleShape), lado - 16)
            if (suena) Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0x85000000)), contentAlignment = Alignment.Center) { Sonando(Color.White, Bar.playing, Modifier.size(24.dp, 20.dp)) }
        }
        T(m.nombre, 14.5f * sk.tk, if (suena) p.accent else p.fg, Modifier.padding(top = 7.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1, align = TextAlign.Center)
        T(debajo, 13f * sk.tk, p.muted, lh = 1.35f, maxLines = 1, align = TextAlign.Center)
    }
}

/** Un disco: su funda con el vinilo asomando por la derecha (al tocarla, sale un poco más y gira). */
@Composable
internal fun Disco9(m: Monton, sk: Skin, lado: Float, sitio: String, modifier: Modifier = Modifier, suena: Boolean = false, toca: () -> Unit) {
    val p = sk.pal; val d = LocalDensity.current.density; val funda = lado * .87f; val disco = funda * .94f; val vinilo = remember(d, lado) { ViniloChico.de((disco * d).roundToInt(), d) }
    val x = remember { Animatable(0f) }; val cs = rememberCoroutineScope(); val ya by rememberUpdatedState(toca); val lv = Mov.nivel(); val et = remember(m.clave) { hsl(tonoDe(m), .75f, .55f) }
    Column(modifier.width(lado.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button; onClick { ya(); true } }.pointerInput(Unit) {
        detectTapGestures(onPress = { if (lv > 0) cs.launch { x.animateTo(1f, tween(420, easing = CURVA)) }; tryAwaitRelease(); cs.launch { x.animateTo(0f, tween(420, easing = CURVA)) } }, onTap = { Toque.tick(); ya() })
    }) {
        Box(Modifier.size(lado.dp, funda.dp)) {
            Box(Modifier.offset((lado - disco - lado * .015f).dp, (funda * .03f).dp).size(disco.dp).graphicsLayer { val k = x.value; translationX = 8 * k * density; rotationZ = 34f * k }.drawBehind { drawImage(vinilo); drawCircle(et, size.width * .135f) })
            Box(Modifier.size(funda.dp).glow(Color(0x66000000), 5.dp, 9.dp, 1.dp, 0.dp).clip(RoundedCornerShape((6f * sk.round).dp))) {
                Caras(m.caras.take(1), m.nombre, tonoDe(m), sk, Modifier.fillMaxSize(), funda)
                if (suena) Box(Modifier.fillMaxSize().background(Color(0x85000000)), contentAlignment = Alignment.Center) { Sonando(Color.White, Bar.playing, Modifier.size(28.dp, 24.dp)) }
            }
        }
        T(m.nombre, 15f * sk.tk, if (suena) p.accent else p.fg, Modifier.padding(top = 9.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
        T(m.sub, 13.5f * sk.tk, p.muted, Modifier.padding(top = 1.dp), lh = 1.35f, maxLines = 1)
    }
}

// ================================================================ cuando no hay nada
/** Aquí no hay nada todavía: qué es y qué se puede hacer. */
@Composable
internal fun Vacio9(titulo: String, texto: String, sk: Skin, modifier: Modifier = Modifier, dib: Dibujo? = null, botones: @Composable ColumnScope.() -> Unit = {}) {
    val p = sk.pal
    Column(modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (dib != null) Box(Modifier.padding(bottom = 16.dp).size(76.dp).asoma().background(p.wash, CircleShape), contentAlignment = Alignment.Center) { Dibuja(dib, 34f, p.accent, sw = 1.8f) }
        T(titulo, 19f * sk.tk, p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.03f, align = TextAlign.Center)
        if (texto.isNotEmpty()) T(texto, 15f * sk.tk, p.muted, Modifier.padding(top = 7.dp).widthIn(max = 420.dp), lh = 1.42f, align = TextAlign.Center)
        botones()
    }
}

// ================================================================ la corredera
/**
 * La corredera del borde: sale al mover una lista larga y, cogida con el dedo, la corre entera y dice por dónde va ([dice]). Las filas son las
 * [total] que hay desde [desde]; [arriba] y [abajo]: lo que tapan el título y el final de la pantalla, en dp.
 */
@Composable
internal fun BoxScope.Corredera(sk: Skin, l: LazyListState, desde: Int, total: Int, arriba: Float, abajo: Float, sitio: String, dice: (Int) -> String) {
    if (total < 40) return
    val p = sk.pal; val d = LocalDensity.current.density; val sale = remember { Animatable(0f) }; var cogida by remember { mutableStateOf(false) }; var dedo by remember { mutableFloatStateOf(0f) }; val alto = remember { intArrayOf(1) }
    val de by rememberUpdatedState(desde); val n by rememberUpdatedState(total); val di by rememberUpdatedState(dice); val lv = Mov.nivel()
    LaunchedEffect(l) { snapshotFlow { l.isScrollInProgress && l.firstVisibleItemIndex >= de || cogida }.collectLatest { if (it) sale.animateTo(1f, tween(if (lv == 0) 0 else 160)) else { delay(1400); sale.animateTo(0f, tween(if (lv == 0) 0 else 320)) } } }
    val viva by remember { derivedStateOf { sale.value > .02f } }; if (!viva) return
    /** Por dónde va la lista, de 0 a 1. */
    fun va(): Float {
        val i = l.layoutInfo; val v = i.visibleItemsInfo; val a = v.firstOrNull { it.index >= de } ?: return 0f; if (a.size <= 0) return 0f
        val caben = (i.viewportEndOffset - i.viewportStartOffset - i.beforeContentPadding - i.afterContentPadding).toFloat() / a.size
        return ((a.index - de - a.offset.toFloat() / a.size) / max(1f, n - caben)).coerceIn(0f, 1f)
    }
    val texto by remember { derivedStateOf { if (cogida) di((dedo * (n - 1)).roundToInt().coerceIn(0, max(0, n - 1))) else "" } }
    LaunchedEffect(texto) { if (texto.isNotEmpty()) Toque.tick() }
    val k = animateFloatAsState(if (cogida) 1f else 0f, tween(if (lv == 0) 0 else 200, easing = CURVA), label = "cogida")
    Box(Modifier.matchParentSize().padding(top = arriba.dp, bottom = abajo.dp).onSizeChanged { alto[0] = it.height }) {
        Box(Modifier.align(Alignment.TopEnd).size(34.dp, PULGAR.dp).offset { IntOffset(0, ((alto[0] - PULGAR * d) * if (cogida) dedo else va()).roundToInt()) }.graphicsLayer { alpha = sale.value; translationX = (1f - sale.value) * 12 * density }.spot(sitio).semantics { contentDescription = "Correr la lista" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val a = awaitFirstDown(); val hueco = max(1f, alto[0] - PULGAR * d); val en = va(); a.consume(); dedo = en; cogida = true; var y = en * hueco
                    try { drag(a.id) { c -> y += c.positionChange().y; c.consume(); dedo = (y / hueco).coerceIn(0f, 1f); if (dedo <= 0f) l.requestScrollToItem(0) else l.requestScrollToItem(de + (dedo * (n - 1)).toInt(), ((dedo * (n - 1)) % 1f * FILA * d).toInt()) } } finally { cogida = false }
                }
            }.drawBehind { val w = (5 + 2 * k.value) * density; drawRoundRect(cssLinear(180f, size, 0f to p.accent, 1f to p.accent2), Offset(size.width - w - 4 * density, 4 * density), Size(w, size.height - 8 * density), CornerRadius(w / 2)) })
        if (k.value > 0f && texto.isNotEmpty() || cogida) Box(Modifier.align(Alignment.TopEnd).padding(end = 46.dp).offset { IntOffset(0, ((alto[0] - PULGAR * d) * dedo).roundToInt()) }.height(PULGAR.dp).graphicsLayer { alpha = k.value; scaleX = .8f + .2f * k.value; scaleY = scaleX; transformOrigin = TransformOrigin(1f, .5f) }
            .glow(shadow(.5f), 22.dp, 18.dp, 6.dp, 0.dp).background(p.panelSolid, CircleShape).border(1.5.dp, p.accent.copy(alpha = .6f), CircleShape).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { T(texto, 19f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, maxLines = 1) }
    }
}
private const val PULGAR = 52f
