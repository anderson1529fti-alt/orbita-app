package __PACKAGE__

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 9.0 · «Ajustes»: siete tarjetas vivas que enseñan cómo está cada cosa. Al tocar una, crece desde su sitio hasta llenar la
 * pantalla con sus mandos, y al volver se recoge en ella. Arriba, una lupa para llegar a cualquier ajuste por su nombre.
 */
internal object Aj {
    /** El apartado que se ve (también mientras crece o se recoge). Vacío: las tarjetas. */
    var sec by mutableStateOf(""); private set
    /** Se está recogiendo en su tarjeta. */
    var recoge by mutableStateOf(false); private set
    /** Cambia cada vez que se abre uno (aunque sea el mismo). */
    var vez by mutableIntStateOf(0); private set
    /** Lo que se ve al abrirse ya está preparado. */
    var listo by mutableStateOf(false)
    /** Cuánto ha crecido: 0, su tarjeta; 1, toda la pantalla. */
    var crece by mutableFloatStateOf(0f)
    /** Abierto del todo: lo de detrás ni se ve ni se dibuja. */
    val lleno by derivedStateOf { sec.isNotEmpty() && listo && !recoge && crece >= 1f }
    /** El recuadro que se enciende un momento, porque se ha buscado. */
    var mira by mutableStateOf("")
    /** Lo que se ha buscado: hasta ahí hay que llegar al abrirse. */
    var sitio: AjustesBusca.Sitio? = null; private set
    /** Se ha abierto desde otra pantalla: «atrás» vuelve a ella. */
    private var directo = false

    var busca by mutableStateOf(false)
    var q by mutableStateOf("")

    // ---------------------------------------------------------------- de dónde sale y adónde vuelve
    val casa: ScrollState get() = UiState.pageScroll("ajustes")
    /** Por dónde va el apartado abierto. */
    var dentro: ScrollState? = null
    var raiz: LayoutCoordinates? = null
    val tarjetas = HashMap<String, LayoutCoordinates>()
    private var origen: LayoutCoordinates? = null
    var de = Rect.Zero; private set
    private fun caja(c: LayoutCoordinates?): Rect? { val r = raiz ?: return null; return if (c == null || !c.isAttached || !r.isAttached) null else r.localBoundingBoxOf(c, false) }

    fun abre(id: String, desde: LayoutCoordinates? = null, sitio: AjustesBusca.Sitio? = null) {
        if (sec.isNotEmpty() && !recoge) return
        origen = desde ?: tarjetas[id]; de = caja(origen) ?: Rect.Zero; this.sitio = sitio; directo = false; listo = false; crece = 0f; mira = ""; recoge = false; sec = id; vez++
    }
    /** Desde otra pantalla, directamente a un apartado. */
    fun entra(id: String, sitio: AjustesBusca.Sitio? = null) { cierra(); abre(id, null, sitio); de = Rect.Zero; directo = true }
    fun vuelve() { if (sec.isNotEmpty() && !recoge) { mira = ""; recoge = true } }
    /** Adónde se recoge: a donde se tocó, si sigue ahí (la lista se mueve lo justo para que se vea). */
    suspend fun mideVuelta(d: Density) {
        val c = origen?.takeIf { it.isAttached } ?: tarjetas[sec]; val r = caja(c); val alto = raiz?.size?.height ?: 0; if (r == null) { de = Rect.Zero; return }
        val arriba = with(d) { 62.dp.toPx() }; val abajo = alto - with(d) { 20.dp.toPx() }
        val mueve = if (r.top < arriba) r.top - arriba else if (r.top > abajo - min(r.height, alto * .4f)) r.top - (abajo - min(r.height, alto * .4f)) else 0f
        if (mueve != 0f) { casa.scrollTo(casa.value + mueve.roundToInt()); withFrameNanos { } }
        de = caja(c) ?: r
    }
    /** Las tarjetas, sin nada abierto. */
    fun cierra() { sec = ""; recoge = false; listo = false; crece = 0f; mira = ""; sitio = null; directo = false; origen = null; busca = false; q = ""; Anclas.limpia() }
    fun recogido() { sec = ""; recoge = false; listo = false; crece = 0f; Anclas.limpia() }
    /** «Atrás»: se recoge el apartado o se deja de buscar. Falso: no hay nada que cerrar aquí. */
    fun atras(): Boolean {
        if (directo) return false
        if (sec.isNotEmpty()) { vuelve(); return true }
        if (busca) { nobusca(); return true }
        return false
    }
    fun nobusca() { busca = false; q = "" }

    // ---------------------------------------------------------------- para las pruebas
    /** A qué altura del apartado abierto está cada recuadro y cada mando (en dp, desde arriba del todo). */
    fun alturas(dens: Float): Map<String, Double> {
        val r = raiz?.takeIf { it.isAttached } ?: return emptyMap(); val sc = dentro ?: return emptyMap(); val m = LinkedHashMap<String, Double>(); if (sec.isEmpty()) return m
        for ((id, c) in Anclas.todas()) m[id] = ((r.localPositionOf(c, Offset.Zero).y + sc.value) / dens).toDouble(); return m
    }
    /** Lo que se haría tocando. */
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "ajustesAbre" -> { if (UiState.screen != "ajustes") Nativo.go("ajustes") else cierra(); abre(o.optString("sec")) }
            "ajustesCierra" -> vuelve()
            "ajustesBusca" -> { busca = true; q = o.optString("q") }
            else -> return false
        }
        return true
    }

    // ---------------------------------------------------------------- cómo se ve mientras crece
    private fun suave(x: Float) = x * x * (3 - 2 * x)
    /** Lo que se ve del apartado. */
    fun fuerza(): Float { if (!listo) return 0f; val c = 1f - crece; return if (recoge) (if (c < .55f) 1f else 1f - (c - .55f) / .45f) else if (c > .7f) .2f + .8f * (1f - c) / .3f else 1f }
    /** El fondo de la tarjeta, que se va apagando hasta que se ve el de la app. */
    fun fondo(): Float = suave(min(1f, (1f - crece) / (if (recoge) .5f else .7f)))
    /** Las tarjetas ya no se dibujan donde está el apartado (si no, se verían a través de él). */
    fun corta(): Boolean = sec.isNotEmpty() && listo && (1f - crece).let { if (recoge) it < .55f else it <= .7f }
    fun ahora(s: Size, esquina: Float): RoundRect {
        val e = crece; val r = de; fun k(a: Float, b: Float) = a + (b - a) * e
        return RoundRect(k(r.left, 0f), k(r.top, 0f), k(r.right, s.width), k(r.bottom, s.height), CornerRadius(max(0f, k(esquina, 0f))))
    }
}
private class Recorte(private val r: RoundRect) : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(r) }
private val ABRE = CubicBezierEasing(.3f, .7f, .1f, 1f); private val RECOGE = CubicBezierEasing(.4f, 0f, .2f, 1f); private val BOTAN = CubicBezierEasing(.2f, 1.5f, .4f, 1f)

@Composable
fun AjustesScreen() {
    val sk = rememberSkin(); val ro = animateFloatAsState(UiState.look.round, tween(Mov.ms(Mov.nivel(), 500), easing = CURVA), label = "esquinas"); val esquina = remember { { ro.value } }
    // (sus botones, redondos del todo)
    BoxWithConstraints(Modifier.fillMaxSize().onPlaced { Aj.raiz = it }) {
        CompositionLocalProvider(LocalPildora provides true, LocalEsquina provides esquina, LocalEstrecho provides (maxWidth < 375.dp)) {
            Casa(sk)
            if (Aj.sec.isNotEmpty()) key(Aj.vez) { Abierto(sk, Aj.sec) }
        }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

// ================================================================ arriba
/** El título, con «atrás» a la izquierda y lo que toque a la derecha; el fondo aparece al subir lo de debajo. */
@Composable
private fun CabezaAj(titulo: String, sk: Skin, sc: ScrollState, dice: String, sitio: String, atras: () -> Unit, modifier: Modifier = Modifier, letras: () -> Float = { 1f }, derecha: @Composable BoxScope.() -> Unit = {}) {
    val p = sk.pal
    BoxWithConstraints(modifier.fillMaxWidth().height(62.dp).drawBehind {
        val x = min(1f, sc.value / (40 * density)); if (x > 0f) { val al = size.height + 14 * density; drawRect(Brush.verticalGradient(0f to p.bg, .68f to p.bg, 1f to p.bg.copy(alpha = 0f), endY = al), size = Size(size.width, al), alpha = x) }
    }) {
        val lado = 6f; val hueco = maxWidth.value - 2 * lado - 44f - 50f - 4f; val t = remember(titulo) { titulo.uppercase() }
        // (el título cabe siempre en un renglón: si es largo, algo más pequeño)
        val tm = rememberTextMeasurer(4); val base = style(29f, p.fg, sk.display, sk.displayWeight, 1.1f, -.045f); val an = remember(t, sk.titles) { tm.measure(t, base, softWrap = false, maxLines = 1).size.width }; val d = LocalDensity.current.density
        val tam = 29f * min(1f, hueco / max(1f, an / d + 2f))
        Row(Modifier.fillMaxSize().padding(horizontal = lado.dp), verticalAlignment = Alignment.CenterVertically) {
            Redondo(Dib.ATRAS, dice, p.fg, sitio, 24f, atras)
            // (ocupa todo el renglón: el degradado va de lado a lado de la pantalla, no de la palabra)
            T(t, tam, p.fg, Modifier.weight(1f).padding(start = 4.dp).graphicsLayer { alpha = letras() }.semantics { contentDescription = titulo; heading() }, family = sk.display, weight = sk.displayWeight, lh = 1.1f, ls = -.045f, maxLines = 1,
                brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .1f to p.fg, .7f to p.accent, 1f to p.accent2) })
        }
        derecha()
    }
}

// ================================================================ las tarjetas
/** Con un apartado abierto del todo, las tarjetas se quedan como estaban (al recogerse, se ponen al día antes de verse). */
private class MemCasa(var sk: Skin) { var n = 0 }
@Composable
private fun Casa(sk0: Skin) {
    val m = remember { MemCasa(sk0) }; if (!Aj.lleno) { m.sk = sk0; m.n = Ver.n + Alarma.ver }
    // (las tarjetas entran una detrás de otra solo al llegar a los Ajustes: no cada vez que se deja de buscar)
    val reloj = remember { mutableFloatStateOf(if (Mov.nivel() == 0) 9999f else 0f) }; val tiempo = remember { { reloj.floatValue } }
    LaunchedEffect(Unit) { if (reloj.floatValue < 900f) { animate(0f, 900f, animationSpec = tween(900, easing = LinearEasing)) { v, _ -> reloj.floatValue = v }; reloj.floatValue = 9999f } }
    val ro = LocalEsquina.current; val camino = remember { Path() }
    Box(Modifier.fillMaxSize().then(if (Aj.lleno) Modifier.clearAndSetSemantics { } else Modifier).drawWithContent {
        if (Aj.lleno) return@drawWithContent
        if (!Aj.corta()) drawContent() else { camino.rewind(); camino.addRoundRect(Aj.ahora(size, 22 * ro() * density)); clipPath(camino, ClipOp.Difference) { this@drawWithContent.drawContent() } }
    }) { LaCasa(m.sk, m.n, tiempo) }
}
@Composable
private fun LaCasa(sk: Skin, n: Int, reloj: () -> Float) {
    val sc = Aj.casa; val lado = if (LocalEstrecho.current) 12.dp else 16.dp; val con = Aj.busca && AjustesBusca.norma(Aj.q).length > 1
    Column(Modifier.fillMaxSize().verticalScroll(sc).padding(start = lado, end = lado, top = 66.dp, bottom = Tubo.viewBottom()), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { if (con) Encontrados(sk) else Tarjetas(sk, n, reloj) }
    }
    val x = animateFloatAsState(if (Aj.busca) 1f else 0f, tween(Mov.ms(Mov.nivel(), 250), easing = CURVA), label = "busca")
    CabezaAj("Ajustes", sk, sc, if (Aj.busca) "Dejar de buscar" else "Volver", "aj-vuelve", { if (!Aj.atras()) Nativo.goBack() }, letras = { 1f - x.value }) {
        if (Aj.busca) Campo(sk) { x.value }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
            Box(Modifier.graphicsLayer { val v = x.value; alpha = 1f - v; rotationZ = 90 * v; scaleX = 1f - .3f * v; scaleY = scaleX }) { Dibuja(Dib.BUSCAR, 22f, sk.pal.fg, Modifier.padding(11.dp)) }
            Box(Modifier.graphicsLayer { val v = x.value; alpha = v; rotationZ = -90 * (1f - v); scaleX = .7f + .3f * v; scaleY = scaleX }) { Dibuja(Dib.QUITA, 22f, sk.pal.fg, Modifier.padding(11.dp)) }
            Redondo(Dibujo(""), if (Aj.busca) "Dejar de buscar" else "Buscar un ajuste", Color.Transparent, "aj-lupa") { if (Aj.busca) Aj.nobusca() else Aj.busca = true }
        }
    }
}

// ================================================================ buscar un ajuste por su nombre
@Composable
private fun BoxScope.Campo(sk: Skin, x: () -> Float) {
    val p = sk.pal; val ro = LocalEsquina.current; val foco = remember { FocusRequester() }; val fm = LocalFocusManager.current
    LaunchedEffect(Unit) { withFrameNanos { }; try { foco.requestFocus() } catch (ignored: IllegalStateException) { } }
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; fm.clearFocus() } }
    Box(Modifier.align(Alignment.CenterStart).padding(start = 52.dp, end = 56.dp).fillMaxWidth().height(46.dp).graphicsLayer { val v = x(); alpha = v; translationX = 18 * (1f - v) * density }.spot("aj-campo").drawBehind { drawRoundRect(ink(.1f), cornerRadius = CornerRadius(23 * ro() * density)) }) {
        BasicTextField(Aj.q, { Aj.q = it.take(40) }, Modifier.fillMaxSize().focusRequester(foco).semantics { contentDescription = "Buscar un ajuste" }, singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fm.clearFocus() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (Aj.q.isEmpty()) T("Buscar un ajuste", 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1); campo() } })
    }
}
@Composable
private fun Encontrados(sk: Skin) {
    val p = sk.pal; val fm = LocalFocusManager.current; val todos = remember(Ver.n) { AjustesMapa.sitios() }; val l = remember(Aj.q, todos) { AjustesBusca.busca(Aj.q, todos) }
    LaunchedEffect(Aj.q) { Aj.casa.scrollTo(0) }
    if (l.isEmpty()) { T("No hay ningún ajuste con ese nombre. Prueba con «volumen», «tema» o «voz».", 15f * sk.tk, p.muted, Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 26.dp), lh = 1.4f, align = TextAlign.Center); return }
    Column(Modifier.fillMaxWidth()) {
        l.forEachIndexed { i, s ->
            key(s.sec, s.pan, s.nombre) {
                val c = remember { arrayOfNulls<LayoutCoordinates>(1) }; val e = remember { mutableFloatStateOf(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { if (e.floatValue < 1f) animate(0f, 1f, animationSpec = tween(220, 22 * i, CURVA)) { v, _ -> e.floatValue = v } }
                Row(Modifier.fillMaxWidth().graphicsLayer { alpha = e.floatValue; translationY = 10 * (1 - e.floatValue) * density }.onPlaced { c[0] = it }.spot("aj-halla-$i").semantics(mergeDescendants = true) { }.press(.98f, feel = true) { fm.clearFocus(); Aj.abre(s.sec, c[0], s) }
                    .drawBehind { drawRect(ink(.09f), Offset(0f, size.height - density), Size(size.width, density)) }.heightIn(min = 60.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Dibuja(AjustesMapa.dibujo(s.sec), 22f, p.accent)
                    Column(Modifier.weight(1f)) { T(s.nombre, 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f); T(s.donde, 13.5f * sk.tk, p.muted, lh = 1.35f) }
                }
            }
        }
    }
}

// ================================================================ un apartado
/** Un trozo de un apartado (casi siempre, un recuadro). */
internal class PanAj(val id: String, val pinta: @Composable (Skin) -> Unit)
private fun panesDe(sec: String): List<PanAj> = when (sec) { "asp" -> PANES_ASPECTO; "nov" -> PANES_NOVA; "son" -> PANES_SONIDO; "des" -> PANES_DESPERTADOR; "ini" -> PANES_INICIO; "cop" -> PANES_COPIA; else -> PANES_PERMISOS }

/** Los recuadros vuelven a entrar uno detrás de otro (para ver cuánto se mueve todo, al cambiarlo). */
internal val EntranOtraVez = mutableIntStateOf(0)

@Composable
private fun Abierto(sk: Skin, sec: String) {
    val p = sk.pal; val ro = LocalEsquina.current; val panes = remember { panesDe(sec) }; val sc = remember { ScrollState(0) }; SideEffect { Aj.dentro = sc }
    val sitio = remember { Aj.sitio }; val hay = remember { mutableIntStateOf(1) }; val reloj = remember { mutableFloatStateOf(if (sitio == null) 0f else 9999f) }; val dentro = remember { arrayOfNulls<LayoutCoordinates>(1) }; val d = LocalDensity.current
    val gl = UiState.look.glowK; val lado = if (LocalEstrecho.current) 12.dp else 16.dp; val quieto = remember { Mov.nivel() == 0 || Aj.de == Rect.Zero }
    suspend fun entran() { val lv = Mov.nivel(); if (lv == 0) { reloj.floatValue = 9999f; return }; animate(0f, 800f, animationSpec = tween(800, easing = LinearEasing)) { v, _ -> reloj.floatValue = v }; reloj.floatValue = 9999f }
    LaunchedEffect(Unit) {
        // lo que se ve al abrirse, preparado antes (uno en cada fotograma, para que no se pare nada); el resto, cuando ya está abierto
        while (hay.intValue < panes.size) { withFrameNanos { }; if (sitio == null && sc.maxValue in 1 until Int.MAX_VALUE) break; hay.intValue++ }
        withFrameNanos { }
        if (sitio != null) {
            withFrameNanos { }; val c = dentro[0]; val pan = Anclas.de(sitio.pan)
            if (c != null && c.isAttached && pan != null) {
                val yp = c.localPositionOf(pan, Offset.Zero).y; val ye = Anclas.de(sitio.ancla)?.let { c.localPositionOf(it, Offset.Zero).y } ?: yp; val u = d.density
                sc.scrollTo((if (ye - yp < 330 * u) yp - 4 * u else ye - 134 * u).roundToInt()); withFrameNanos { }
            }
            Aj.mira = sitio.pan
        }
        Aj.listo = true; launch { if (sitio == null) entran() }
        if (quieto) Aj.crece = 1f else animate(0f, 1f, animationSpec = tween(Mov.ms(Mov.nivel(), 430), easing = ABRE)) { v, _ -> if (!Aj.recoge) Aj.crece = v }
        while (hay.intValue < panes.size) { withFrameNanos { }; hay.intValue++ }
    }
    val otra = EntranOtraVez.intValue; val primera = remember { otra }; LaunchedEffect(otra) { if (otra != primera) entran() }
    LaunchedEffect(Aj.recoge) {
        if (!Aj.recoge) return@LaunchedEffect
        // (las tarjetas se ponen al día en el primer fotograma, detrás; en el siguiente empieza a recogerse)
        withFrameNanos { }; Aj.mideVuelta(d); withFrameNanos { }
        if (Mov.nivel() > 0 && Aj.de != Rect.Zero && Aj.listo) animate(Aj.crece, 0f, animationSpec = tween(Mov.ms(Mov.nivel(), 330), easing = RECOGE)) { v, _ -> Aj.crece = v }
        Aj.recogido()
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        alpha = Aj.fuerza(); val e = Aj.crece; if (e < 1f) { clip = true; shape = Recorte(Aj.ahora(size, 22 * ro() * density)) } else { clip = false }
    }.pointerBlock().drawBehind {
        // el fondo de la tarjeta de la que sale: se apaga mientras crece, y queda el de la app
        val e = Aj.crece; if (e >= 1f) return@drawBehind
        val a = Aj.fondo(); val r = Aj.ahora(size, 22 * ro() * density); val s = Size(r.width, r.height); val c = r.topLeftCornerRadius; val g = 1.5.dp.toPx()
        translate(r.left, r.top) {
            if (!p.glass) drawRoundRect(p.panelSolid, size = s, cornerRadius = c, alpha = a)
            drawRoundRect(cssLinear(135f, s, 0f to p.accent.copy(alpha = .06f + .09f * gl), .52f to p.accent.copy(alpha = 0f), .53f to p.accent2.copy(alpha = 0f), 1f to p.accent2.copy(alpha = .05f + .07f * gl)), size = s, cornerRadius = c, alpha = a)
            drawRoundRect(cssLinear(130f, s, 0f to p.accent, .34f to ink(.12f), .66f to ink(.12f), 1f to p.accent2), Offset(g / 2, g / 2), Size(s.width - g, s.height - g), CornerRadius(max(0f, c.x - g / 2)), a, Stroke(g))
        }
    }) {
        val lv = Mov.nivel()
        Column(Modifier.fillMaxSize().verticalScroll(sc).padding(start = lado, end = lado, top = 66.dp, bottom = Tubo.viewBottom()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().onPlaced { dentro[0] = it }) {
                for (i in 0 until min(hay.intValue, panes.size)) key(panes[i].id) {
                    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).graphicsLayer {
                        if (i > 5 || lv == 0) return@graphicsLayer; val x = ((reloj.floatValue - 70 - i * 55) / 420f).coerceIn(0f, 1f); if (x >= 1f) return@graphicsLayer
                        val v = (if (lv == 3) BOTAN else CURVA).transform(x); compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = CURVA.transform(x); translationY = (1f - v) * (when (lv) { 1 -> 10; 3 -> 70; else -> 26 }) * density
                        if (lv == 3) { scaleX = .94f + .06f * v; scaleY = scaleX }
                    }) { panes[i].pinta(sk) }
                }
            }
        }
        CabezaAj(if (sec == "nov") Nova.name() else AjustesMapa.nombre(sec), sk, sc, "Volver a los Ajustes", "aj-atras", { if (!Aj.atras()) Nativo.goBack() })
    }
}
