package __PACKAGE__

import androidx.compose.ui.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val I_X = "M6 6l12 12M18 6L6 18"
/** Un aviso de arriba. Los que pueden esperar (el resumen del año, una versión nueva), en una sola línea, para que Inicio se quede como estaba: su botón y una equis, que lo recoge. */
@Composable
private fun AvisoDeArriba(o: JSONObject, sk: Skin, arriba: Dp) {
    if (!o.on("fino")) { Box(Modifier.padding(top = arriba, bottom = 14.dp)) { Banner(o, sk) }; return }
    val p = sk.pal; val forma = sk.r(16f); val btns = o.arr("btns"); val cs = rememberCoroutineScope(); var va by remember { mutableStateOf(true) }
    Abre(va) {
        Row(Modifier.padding(top = arriba, bottom = 12.dp).fillMaxWidth().clip(forma).background(Brush.horizontalGradient(listOf(p.wash, hole(.35f)))).border(sk.b, p.line2, forma).padding(start = 15.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            T(o.str("b"), 14.5f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.ExtraBold, lh = 1.25f, maxLines = 2)
            btns.getOrNull(0)?.let { JBtn(it, sk, 1) }
            btns.getOrNull(1)?.let { b -> Box(Modifier.size(38.dp).press { if (va) { va = false; cs.launch { delay(Mov.ms(Mov.nivel(), 280).toLong()); tap(b) } } }.semantics { contentDescription = b.str("t"); role = Role.Button }, contentAlignment = Alignment.Center) { Ico(I_X, 16f, p.muted, sw = 2.4f) } }
        }
    }
}

/**
 * 9.0 · «Ahora», la pantalla principal nueva. De arriba abajo: el día; Nova sobre su tocadiscos ([Tocadiscos]) y lo que dice; una
 * barra para pedirle cualquier cosa; cuatro botones, y «Para ti hoy», como fundas de disco. La canción va en la barra de abajo.
 *
 * Con «Más limpia» ([Diseno.limpia], en Ajustes › Inicio): solo el día, Nova con un disco más grande, la canción y la barra para
 * pedir; lo demás, bajando o detrás del «+».
 *
 * Todo lo que sigue al dedo o se mueve seguido (al bajar, al escribir, al llegar) se lee al colocar o al dibujar: la pantalla no se
 * rehace en cada fotograma.
 */
@Composable
internal fun InicioNueva(sk: Skin) {
    val top = UiState.hTop ?: return
    val d = LocalDensity.current.density; val foco = LocalFocusManager.current; val cs = rememberCoroutineScope()
    val limpia = Diseno.limpia; val lv = Mov.nivel(); val rollo = UiState.homeScroll
    // cuánto se ha bajado: la cabecera (a los 92) y el tocadiscos (a los 320)
    val s = remember(d) { { (rollo.value / (92f * d)).coerceIn(0f, 1f) } }
    val baja = remember(d) { { (rollo.value / (320f * d)).coerceIn(0f, 1f) } }
    // pedirle algo: con el teclado fuera, lo demás se recoge y la barra sube
    var pide by remember { mutableStateOf(false) }; val recoge = remember { Animatable(0f) }; val pid = remember { { recoge.value } }
    LaunchedEffect(pide) {
        val a = if (pide) 1f else 0f
        if (recoge.value == a) return@LaunchedEffect
        if (pide && rollo.value > 0) launch { rollo.animateScrollTo(0, tween(Mov.ms(lv, 320), easing = CURVA)) }
        if (lv == 0) recoge.snapTo(a) else recoge.animateTo(a, tween(Mov.ms(lv, 320), easing = CURVA))
    }
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }
    LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; foco.clearFocus() } }   // (se ha ido con «atrás»: ya no se está pidiendo)
    // elegir lo que hay debajo de Nova (se va solo a los 6 segundos sin tocarlo)
    var elige by remember { mutableStateOf(false) }; var eligeN by remember { mutableIntStateOf(0) }
    if (elige) LaunchedEffect(eligeN) { delay(6000); elige = false }
    // (lo que puede esperar, cuando la animación al abrir ya ha acabado)
    LaunchedEffect(Unit) { Estreno.espera(6000); if (!elige && !pide) Consejos.disco() }
    LaunchedEffect(Unit) { Estreno.espera(2500); MezclaDj.prepara() }
    LaunchedEffect(sk.pal) { Estreno.colores(sk.pal) }
    // el disco de una funda, volando hasta el plato
    var vuelo by remember { mutableStateOf<Vuelo?>(null) }; val aire = remember { Animatable(0f) }; val raiz = remember { FloatArray(2) }
    val pon: (Funda, FloatArray?) -> Unit = { f, desde ->
        foco.clearFocus(); val a = Plato.sitio
        if (vuelo == null) {
            if (!f.vuela || f.suena || lv == 0 || a == null || desde == null || a[1] < raiz[1] + 70 * d) f.toca()
            else {
                vuelo = Vuelo(f, desde[0] - raiz[0], desde[1] - raiz[1], desde[2], a[0] - raiz[0], a[1] - raiz[1], a[2])
                cs.launch {
                    // (suena un poco antes de caer: entre que se pide y se oye, el disco ya está en el plato)
                    var ya = false
                    try { aire.snapTo(0f); aire.animateTo(1f, tween(760, easing = LinearEasing)) { if (!ya && value >= .78f) { ya = true; f.toca() } } }
                    finally { if (!ya) f.toca(); vuelo = null; Plato.botaAt.longValue = SystemClock.uptimeMillis() }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { c -> val o = c.positionInWindow(); raiz[0] = o.x; raiz[1] = o.y }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val ancho = maxWidth.value; val cabe = maxHeight.value; val lleno = max(UiState.hostLleno, cabe); val alto = lleno + Bar.alto("inicio")
            val e0 = if (limpia) (alto - 366f).coerceIn(196f, 430f) else (alto * .275f).coerceIn(150f, 300f)
            val e1 by animateFloatAsState((cabe - 236f).coerceIn(96f, 190f), tween(240, easing = CURVA), label = "escena")
            val escena = { e0 + (min(e0, e1) - e0) * recoge.value }
            val hasta = (if (limpia) 80f else 138f) + e0
            Column(Modifier.fillMaxSize().holgada().verticalScroll(rollo).holgura().pointerInput(Unit) { detectTapGestures { foco.clearFocus(); elige = false } }) {
                Spacer(Modifier.height(if (limpia) 14.dp else 52.dp))   // (la cabecera va encima, quieta)
                val avisos = top.arr("ban")
                if (avisos.isNotEmpty()) Column(Modifier.pieza().fillMaxWidth().padding(horizontal = 20.dp)) { for ((i, b) in avisos.withIndex()) key(b.str("b")) { AvisoDeArriba(b, sk, if (i > 0) 0.dp else if (limpia) 46.dp else 4.dp) } }
                Titulo(sk, top, ancho, alto, limpia, s, pid)
                Tocadiscos(sk, ancho, e0, limpia, Modifier.padding(top = if (limpia) 0.dp else 10.dp), escena, baja, { rollo.value < hasta * d }) { elige = !elige; eligeN++ }
                if (limpia) PlayGrande(sk, pid, baja)
                Spacer(Modifier.pliega { (if (limpia) 0f else 3f) + 14f * recoge.value })
                LoQueDice(sk, top, ancho, limpia, elige, pid) { eligeN++ }
                Pedir(sk, limpia, pid) { pide = it; if (it) elige = false }
                if (limpia) Box(Modifier.padding(top = 23.dp).pieza().fillMaxWidth().graphicsLayer { alpha = (1f - s()) * (1f - recoge.value) }, contentAlignment = Alignment.TopCenter) { Box(Modifier.size(40.dp, 5.dp).background(ink(.2f), CircleShape)) }
                else Botones(sk, alto, pid)
                val cinta = UiState.hTick
                if (cinta != null && !cinta.on("off")) Box(Modifier.padding(top = 22.dp, bottom = 6.dp).pieza()) { Ticker(cinta, sk) }
                ParaTiHoy(sk, alto, limpia, s, vuelo?.funda?.id, pon)
                Spacer(Modifier.height(if (Tubo.docked) 300.dp else if (limpia) 34.dp else 22.dp))
            }
            Cabecera(sk, top, limpia, s)
        }
        vuelo?.let { DiscoVolando(it, { aire.value }, sk) }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

// ================================================================ consejos
/** Lo que Nova enseña sola de vez en cuando, pocas veces y nunca si ya se sabe. */
internal object Consejos {
    fun disco() {
        if (Prefs.str("plato", "").isNotEmpty() || Nova.spinning || Voz.speaking || Mezclas.busy || !Nativo.awake || Ventanas.stack.isNotEmpty()) return
        val n = Prefs.num("consejoDisco", 0.0).toInt(); if (n >= 3) return
        Prefs.set("consejoDisco", n + 1); Nova.setBubble("Deja el dedo en mi disco y elige qué pongo debajo.")
    }
}

// ================================================================ piezas
/** Un degradado de CSS que se ajusta a lo que mide lo que pinta (para los textos, que no lo saben hasta que se colocan). */
internal class Degradado(private val grados: Float, private vararg val tramos: Pair<Float, Color>) : ShaderBrush() {
    override fun createShader(size: Size): Shader = (cssLinear(grados, size, *tramos) as ShaderBrush).createShader(size)
    override fun equals(other: Any?): Boolean = other is Degradado && other.grados == grados && other.tramos.contentEquals(tramos)
    override fun hashCode(): Int = 31 * grados.hashCode() + tramos.contentHashCode()
}
/** El fondo de los dos colores del momento, en diagonal (el botón principal y lo elegido). */
internal fun Modifier.aColor(p: Pal, grados: Float = 100f, fuerza: () -> Float = { 1f }): Modifier = drawBehind { val k = fuerza(); if (k > 0f) drawRect(cssLinear(grados, size, 0f to p.accent, 1f to p.accent2), alpha = k) }

/** Se recoge en alto (y se apaga) según [k] (0: entero; 1: nada). Lo de dentro no se vuelve a medir. */
private fun Modifier.pliega(k: () -> Float, sinNada: Boolean): Modifier = layout { m, c ->
    val q = m.measure(c); val x = 1f - k(); layout(q.width, (q.height * x).roundToInt()) { if (x > .01f || !sinNada) q.placeWithLayer(0, 0) { alpha = (x * 1.4f - .4f).coerceIn(0f, 1f) } }
}
private fun Modifier.pliega(alto: () -> Float): Modifier = layout { m, c -> val q = m.measure(c.copy(minHeight = 0)); layout(q.width, (alto() * density).roundToInt()) { q.place(0, 0) } }

// ================================================================ arriba
@Composable
private fun Cabecera(sk: Skin, top: JSONObject, limpia: Boolean, s: () -> Float) {
    val p = sk.pal; val alto = if (limpia) 60 else 52; val fondo = p.bg
    Box(Modifier.fillMaxWidth().height((alto + 14).dp).drawBehind { val x = s(); if (x > 0f && !limpia) drawRect(Brush.verticalGradient(0f to fondo, .62f to fondo, 1f to fondo.copy(alpha = 0f)), alpha = x) }) {
        // el día, pequeño, cuando el grande ya ha pasado
        val dia = Cerebro.cap(top.str("day"))
        if (!limpia) Box(Modifier.fillMaxWidth().height(alto.dp).graphicsLayer { val x = ((s() - .5f) / .5f).coerceIn(0f, 1f); alpha = x; translationY = (1f - x) * 12 * density }, contentAlignment = Alignment.Center) {
            T(dia, 17f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f, maxLines = 1, brush = remember(p.fg, p.accent) { Degradado(100f, 0f to p.fg, 1f to p.accent) })
        }
        Row(Modifier.fillMaxWidth().height(alto.dp).padding(start = 20.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!limpia) Row(Modifier.pieza(), verticalAlignment = Alignment.CenterVertically) {
                // (el punto late con lo que suena; va con el reloj del tocadiscos: no gasta uno suyo. En su capa: si no, cada latido repasaba Inicio entera)
                Spacer(Modifier.size(8.dp).graphicsLayer { }.drawBehind {
                    if (Bar.playing) { val x = (Plato.cuadro.longValue / 1_000_000L % 1900) / 1900f; val k = .5f - .5f * cos(2f * PI.toFloat() * x); drawCircle(p.accent, size.width / 2 + 6 * density * k, alpha = .22f) }
                    drawCircle(p.accent)
                })
                Spacer(Modifier.width(9.dp))
                T("Órbita FM", 14f * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            val hora = top.str("alarm")
            if (hora.isNotEmpty()) Row(Modifier.pieza().spot("inicio-alarma").semantics { contentDescription = "Despertador a las $hora. Cambiarlo" }.press(feel = true) { tap("#alarmPill") }.height(44.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dibuja(Dib.RELOJ, 18f, p.accent); T(hora, 14f * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1, num = true)
            }
            Box(Modifier.pieza().size(44.dp).spot("inicio-ajustes").semantics { contentDescription = "Ajustes"; role = Role.Button }.press(.86f, feel = true) { tap(".hero-top .gear") }, contentAlignment = Alignment.Center) { Dibuja(Dib.AJUSTES, 22f, p.fg) }
        }
    }
}

@Composable
private fun Titulo(sk: Skin, top: JSONObject, ancho: Float, alto: Float, limpia: Boolean, s: () -> Float, pid: () -> Float) {
    val p = sk.pal; val dia = top.str("day").uppercase(Locale("es"))
    val tope = if (limpia) min(64f, .083f * alto) else min(50f, .064f * alto); val sitio = ancho - (if (limpia) 92f else 40f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).graphicsLayer {
        val x = s(); if (x > 0f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1f - 1.1f * x).coerceIn(0f, 1f); translationY = 26 * x * density; val k = 1f - .12f * x; scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }
    }) {
        DiaGrande(dia, tope, sitio, sk)
        if (!limpia) Box(Modifier.pieza().pliega(pid, true).padding(top = 4.dp)) { Contorno(top.str("frag"), 20f * sk.tk, sk, p.accent2) }
    }
}

/** Un texto solo con su contorno: una raya fina por fuera de cada letra (sin las de dentro, donde se cruzan sus trazos). */
@Composable
private fun Contorno(texto: String, tam: Float, sk: Skin, color: Color) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val fr = LocalFontFamilyResolver.current
    val tf = remember(sk.display) { (try { fr.resolve(sk.display, FontWeight.Medium).value as? Typeface } catch (t: Throwable) { null }) ?: try { ResourcesCompat.getFont(ctx, if (sk.titles == "limpia") R.font.figtree_500 else if (sk.titles == "retro") R.font.plexmono_500 else R.font.unbounded_500) } catch (t: Throwable) { null } }
    class Trazo(val p: android.graphics.Path, val ancho: Float, val base: Float)
    val pt = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val alto = tam * 1.15f
    val tr = remember(texto, tam, tf, d) {
        pt.typeface = tf; pt.textSize = tam * d; pt.style = android.graphics.Paint.Style.FILL
        val todo = android.graphics.Path(); val una = android.graphics.Path(); var x = 0f
        for (i in texto.indices) { val c = texto[i].toString(); una.reset(); pt.getTextPath(c, 0, 1, 0f, 0f, una); una.op(una, android.graphics.Path.Op.UNION); una.offset(x, 0f); todo.addPath(una); x += pt.measureText(c) - .01f * tam * d }
        Trazo(todo, x, alto * d / 2 - (pt.ascent() + pt.descent()) / 2)
    }
    Spacer(Modifier.size((tr.ancho / d).dp, alto.dp).semantics { contentDescription = texto }.drawBehind {
        drawIntoCanvas { c -> pt.style = android.graphics.Paint.Style.STROKE; pt.strokeWidth = density; pt.strokeJoin = android.graphics.Paint.Join.ROUND; pt.color = color.toArgb(); val k = c.nativeCanvas; k.save(); k.translate(0f, tr.base); k.drawPath(tr.p, pt); k.restore() }
    })
}

// ================================================================ lo que dice Nova
/** Un texto ya repartido en renglones centrados y parejos, palabra a palabra. */
private class Frase(val palabras: List<TextLayoutResult>, val x: FloatArray, val y: FloatArray, val ini: IntArray, val renglon: IntArray, val renglones: Int)

private fun reparte(tm: TextMeasurer, texto: String, st: TextStyle, ancho: Float, renglonAlto: Float): Frase {
    val ini = ArrayList<Int>(); val l = ArrayList<TextLayoutResult>(); var i = 0
    while (i < texto.length) { while (i < texto.length && texto[i].isWhitespace()) i++; val a = i; while (i < texto.length && !texto[i].isWhitespace()) i++; if (i > a) { ini.add(a); l.add(tm.measure(texto.substring(a, i), st, softWrap = false, maxLines = 1)) } }
    val n = l.size; if (n == 0) return Frase(l, FloatArray(0), FloatArray(0), IntArray(0), IntArray(0), 1)
    val hueco = tm.measure("a a", st, softWrap = false, maxLines = 1).size.width - 2f * tm.measure("a", st, softWrap = false, maxLines = 1).size.width
    val w = FloatArray(n) { l[it].size.width.toFloat() }; val en = IntArray(n)
    fun prueba(tope: Float): Int { var r = 0; var x = 0f; for (k in 0 until n) { if (x > 0f && x + w[k] > tope) { r++; x = 0f }; en[k] = r; x += w[k] + hueco }; return r + 1 }
    // (los mismos renglones que a todo lo ancho, pero lo más parejos que se pueda)
    val r = prueba(ancho); var a = max(w.max(), (w.sum() + hueco * (n - 1)) / r * .96f); var b = ancho
    if (a < b) repeat(9) { val m = (a + b) / 2; if (prueba(m) == r) b = m else a = m }
    prueba(b)
    val x = FloatArray(n); val y = FloatArray(n); var k = 0
    while (k < n) { var f = k; var sum = 0f; while (f < n && en[f] == en[k]) { sum += w[f] + hueco; f++ }; var q = (ancho - (sum - hueco)) / 2; val fila = en[k]; while (k < f) { x[k] = q; y[k] = fila * renglonAlto + (renglonAlto - l[k].size.height) / 2; q += w[k] + hueco; k++ } }
    return Frase(l, x, y, ini.toIntArray(), en, r)
}

private const val RENGLONES = 5
/**
 * Lo que dice Nova: cada palabra aparece subiendo un poco cuando le toca ([hasta]: por qué letra va). Si es muy largo, mientras lo dice va
 * como los subtítulos (se ven los últimos renglones) y, ya dicho, vuelve al principio para leerlo desde ahí; el renglón por el que sigue,
 * arriba o abajo, medio apagado (entero está en la conversación: basta con tocarlo). [entra]: también la primera, palabra a palabra.
 */
@Composable
internal fun Palabras(texto: String, hasta: () -> Int, sk: Skin, ancho: Float, entra: Boolean = false) {
    val d = LocalDensity.current.density; val p = sk.pal; val tm = rememberTextMeasurer(0); val tam = 17f * sk.tk; val renglon = tam * 1.35f * d
    val st = style(tam, p.fg, weight = FontWeight.SemiBold, lh = 1.35f)
    val f = remember(texto, st, ancho) { reparte(tm, texto, st, ancho * d, renglon) }
    val nace = remember(f) { LongArray(f.palabras.size) }; val ahora = remember(f) { mutableLongStateOf(0L) }; val primera = remember { booleanArrayOf(!entra) }
    val sube = remember(f) { Animatable(0f) }; val dicha = remember(f) { Animatable(0f) }; val va by rememberUpdatedState(hasta)
    LaunchedEffect(f) {
        val n = nace.size; var i = 0; val quieta = Mov.nivel() == 0
        if (primera[0] || quieta) { while (i < n && (quieta || f.ini[i] < va())) { nace[i] = 1L; i++ }; primera[0] = false; ahora.longValue = 2L }   // (al volver a la pantalla, lo ya dicho está)
        var ult = if (i > 0) nace[i - 1] else 0L
        while (i < n || (ult > 1L && ahora.longValue - ult < 300_000_000L)) {
            var nuevas = false
            withFrameNanos { t -> if (!Cuadros.toca(t)) return@withFrameNanos; val v = va(); while (i < n && f.ini[i] < v) { nace[i] = max(t, ult + 38_000_000L); ult = nace[i]; i++; nuevas = true }; ahora.longValue = t }
            if (nuevas && f.renglones > RENGLONES) { val r = (f.renglon[i - 1] - RENGLONES + 1).coerceAtLeast(0).toFloat(); if (r != sube.targetValue) launch { sube.animateTo(r, tween(320, easing = CURVA)) } }
            if (i < n && !nuevas && ahora.longValue - ult > 300_000_000L) delay(30)
        }
        if (f.renglones <= RENGLONES) return@LaunchedEffect
        if (sube.targetValue <= 0f) { dicha.snapTo(1f); return@LaunchedEffect }
        delay(2600); while (Voz.speaking) delay(300)
        if (quieta) { sube.snapTo(0f); dicha.snapTo(1f) } else { launch { dicha.animateTo(1f, tween(900)) }; sube.animateTo(0f, tween(900, easing = CURVA)) }
    }
    val ve = min(f.renglones, RENGLONES); val alto by animateFloatAsState(ve * renglon, tween(300, easing = CURVA), label = "alto")
    Spacer(Modifier.fillMaxWidth().layout { m, c -> val h = alto.roundToInt(); val q = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(q.width, h) { q.place(0, 0) } }
        .then(if (f.renglones > RENGLONES) Modifier.clipToBounds() else Modifier).semantics { contentDescription = texto }.graphicsLayer { }.drawBehind {
            val t = ahora.longValue; val dy = sube.value * renglon; val arriba = (size.height - ve * renglon) / 2
            // (cuánto se apagan el primer renglón y el último, si hay más por encima o por debajo)
            val antes = min(1f, sube.value) * .62f; val luego = min(1f, f.renglones - RENGLONES - sube.value).coerceAtLeast(0f) * dicha.value * .62f
            for (i in f.palabras.indices) {
                val q = nace[i]; if (q == 0L) continue
                val x = if (q == 1L) 1f else ((t - q) / 280e6f).coerceIn(0f, 1f); if (x <= 0f) continue
                val q0 = (f.y[i] - dy) / renglon; val luz = 1f - antes * (1f - q0).coerceIn(0f, 1f) - luego * (q0 - RENGLONES + 2).coerceIn(0f, 1f)
                val u = 1f - x; drawText(f.palabras[i], p.fg, Offset(f.x[i], arriba + f.y[i] - dy + u * u * 5 * d), alpha = x * luz)
            }
        })
}

@Composable
private fun LoQueDice(sk: Skin, top: JSONObject, ancho: Float, limpia: Boolean, elige: Boolean, pid: () -> Float, sigue: () -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val abre = animateFloatAsState(if (elige) 1f else 0f, tween(Mov.ms(lv, 250)), label = "elige"); val hay by remember { derivedStateOf { abre.value > .01f } }
    val dicho = Nova.bubText; val texto = dicho.ifEmpty { top.str("hint") }; val gira = Nova.spinning; val t = Bar.track
    // «Más limpia»: la frase, un rato; después, la canción
    var habla by remember { mutableStateOf(dicho.isNotEmpty()) }
    if (limpia) LaunchedEffect(dicho, gira) { if (dicho.isEmpty()) { habla = false; return@LaunchedEffect }; habla = true; if (gira) return@LaunchedEffect; delay(2400L + 270L * dicho.count { it == ' ' }); while (Voz.speaking) delay(300); habla = false }
    val frase = !limpia || habla || gira || t == null
    val cual = animateFloatAsState(if (frase) 1f else 0f, tween(Mov.ms(lv, 450), easing = CURVA), label = "habla"); val dedo = remember { Arrastre() }
    Box(Modifier.pieza().fillMaxWidth().pliega(pid, true).padding(top = if (limpia) 8.dp else 0.dp), contentAlignment = Alignment.Center) {
        val caja = if (limpia) Modifier.height(56.dp) else Modifier.heightIn(min = 54.dp)
        if (limpia && t != null) Column(caja.fillMaxWidth().padding(horizontal = 20.dp).graphicsLayer { val x = cual.value; alpha = (1f - x) * (1f - abre.value); translationY = x * 12 * density }.sigueDedo(dedo).deslizaCancion(dedo, !frase && !elige).semantics { contentDescription = "${t.title}, de ${t.artist}. Abrir el reproductor" }.press(.98f, enabled = !frase && !elige) { Nativo.onUi("np-open", JSONObject()) },
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            T(t.title, 19f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.04f, maxLines = 1, align = TextAlign.Center)
            T(t.artist, 15f * sk.tk, p.muted, Modifier.padding(top = 2.dp), maxLines = 1, align = TextAlign.Center)
        }
        Box(caja.fillMaxWidth().padding(horizontal = 20.dp).graphicsLayer { val x = if (limpia) cual.value else 1f; alpha = x * (1f - abre.value); translationY = -(1f - x) * 12 * density }.spot("inicio-frase").press(.98f, enabled = frase && !elige) { Nativo.go("chat") }.padding(horizontal = 8.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
            if (gira) T(Nova.slotText, 18f * sk.tk, p.accent, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.03f, maxLines = 2, align = TextAlign.Center)
            else { val llega = remember { Estreno.esperando }; val hasta = remember(dicho.isEmpty()) { { if (Estreno.callada) 0 else if (dicho.isEmpty()) Int.MAX_VALUE else Nova.bubShown } }; Palabras(texto, hasta, sk, min(ancho, 640f) - 56f, entra = llega) }
        }
        if (elige || hay) Elige(sk, elige, { abre.value }, Modifier.height(56.dp), sigue)
    }
}

/** Lo que hay debajo de Nova: cinco pastillas con su muestra, que llegan una detrás de otra. */
@Composable
private fun Elige(sk: Skin, abierta: Boolean, abre: () -> Float, modifier: Modifier, sigue: () -> Unit) {
    val p = sk.pal; val modo = Plato.modo(); val rollo = rememberScrollState(); val sale = remember { Animatable(if (Mov.nivel() == 0) 600f else 0f) }; val sig by rememberUpdatedState(sigue)
    LaunchedEffect(Unit) { sale.animateTo(600f, tween(600, easing = LinearEasing)) }
    LaunchedEffect(rollo.isScrollInProgress) { if (rollo.isScrollInProgress) sig() }
    val t = Bar.track?.let { Lib.byId(it.id) }
    Row(modifier.fillMaxWidth().graphicsLayer { alpha = abre() }.horizontalScroll(rollo, enabled = abierta).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Plato.MODOS.forEachIndexed { i, (id, nombre) ->
            val on = id == modo; val k = animateFloatAsState(if (on) 1f else 0f, tween(220), label = id)
            Row(Modifier.graphicsLayer { val x = ((sale.value - i * 35f) / 350f).coerceIn(0f, 1f); alpha = (x * 1.4f).coerceAtMost(1f); translationY = (1f - CURVA.transform(x)) * 10 * density }
                .spot("plato-$id").semantics { contentDescription = nombre; selected = on; role = Role.RadioButton }.press(enabled = abierta, feel = true) { Plato.pon(id); sig() }
                .clip(CircleShape).background(ink(.085f)).aColor(p) { k.value }.height(46.dp).padding(start = 9.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (id == "portada") HCover(Inicio.cover(t), sk, Modifier.size(30.dp).clip(CircleShape), 13f) else MuestraPlato(id, p)
                T(nombre, 15f * sk.tk, if (on) p.onAccent else p.fg, weight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MuestraPlato(id: String, p: Pal, lado: Float = 30f) {
    Canvas(Modifier.size(lado.dp).clip(CircleShape)) {
        val r = size.width / 2; val c = Offset(r, r); val u = size.width / 30f
        when (id) {
            "vinilo" -> { drawCircle(Color(0xFF0B0912), r); drawCircle(p.accent, r * .44f); var q = 1.5f * u; while (q < r) { drawCircle(Color(0x33FFFFFF), q, style = Stroke(u)); q += 3 * u } }
            "galaxia" -> {
                drawCircle(Color(0xFF0B0716), r); val nada = Color.Transparent
                rotate(-70f) { drawCircle(Brush.sweepGradient(0f to p.accent, .22f to nada, .33f to nada, .4f to p.accent2, .6f to nada, .68f to nada, .76f to p.accent, .95f to nada, 1f to p.accent, center = c), r) }
                drawCircle(Brush.radialGradient(0f to Color.White, .13f to Color.White, .34f to p.accent2, .74f to nada, center = c, radius = r), r)
            }
            "orbita" -> { drawCircle(Color(0xFF0B0716), r); drawCircle(Color(0xFF3B8BFF), r * .38f); drawCircle(p.accent, r * .7f, style = Stroke(r * .12f)); drawCircle(p.accent2, r * .97f, style = Stroke(r * .1f)) }
            else -> { drawCircle(Color(0xFF0B0716), r); var y = 0f; while (y < size.height) { var x = 0f; while (x < size.width) { drawCircle(Color(0xFFFFD84A), 1.6f * u, Offset(x + 3.5f * u, y + 3.5f * u)); drawCircle(Color(0xFFFF4FA0), 1.6f * u, Offset(x + 7 * u, y + 7 * u)); x += 7 * u }; y += 7 * u } }
        }
    }
}

// ================================================================ pedirle algo
private val IDEAS = listOf("Una hora de fiesta", "20 canciones tranquilas", "Algo para el gimnasio", "Para cantar a gritos", "Como si fuera viernes")

@Composable
private fun Pedir(sk: Skin, limpia: Boolean, pid: () -> Float, foco: (Boolean) -> Unit) {
    val p = sk.pal; val fm = LocalFocusManager.current; var dentro by remember { mutableStateOf(false) }; val dj = UiState.hDj
    val hay = UiState.homeDraft.isNotBlank(); val para = dj.on("busy") && !hay; val mic = dj.on("mic")
    fun manda(t: String) { val v = t.trim(); if (v.isEmpty()) return; fm.clearFocus(); UiState.homeDraft = ""; UiState.send("hAsk") { it.put("text", v) } }
    val luz = animateFloatAsState(if (dentro) 1f else 0f, tween(220), label = "foco"); val k = animateFloatAsState(if (hay || para) 1f else 0f, spring(dampingRatio = .7f, stiffness = 600f), label = "manda")
    Box(Modifier.pieza().fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp).fillMaxWidth().height(54.dp).spot("inicio-pide").clip(RoundedCornerShape(27.dp)).background(ink(.085f))
                .drawBehind { val x = luz.value; if (x > 0f) { val w = 1.5f * density; drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), alpha = x, style = Stroke(w)) } }, contentAlignment = Alignment.CenterStart) {
                BasicTextField(UiState.homeDraft, { UiState.homeDraft = it.take(200); Mascota.tecla() },
                    Modifier.fillMaxWidth().fillMaxHeight().spot("inicio-texto").semantics { contentDescription = "Pídele algo a ${Nova.name()}" }.onFocusChanged { val si = it.isFocused; if (si != dentro) { dentro = si; foco(si); Mascota.leyendo = si; if (si) UiState.send("hFocus") } },
                    singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { manda(UiState.homeDraft) }),
                    decorationBox = { campo ->
                        Box(Modifier.fillMaxSize().padding(start = if (limpia) 58.dp else 22.dp, end = 60.dp), contentAlignment = Alignment.CenterStart) {
                            if (UiState.homeDraft.isEmpty()) T("Pídele algo a ${Nova.name()}", 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1)
                            campo()
                        }
                    })
                if (limpia) Box(Modifier.padding(start = 5.dp).size(44.dp).spot("inicio-mas").semantics { contentDescription = "Más cosas que hace ${Nova.name()}"; role = Role.Button }.press(.86f, feel = true) { fm.clearFocus(); Ventanas.open("mas") }, contentAlignment = Alignment.Center) { Dibuja(Dib.SUMA, 23f, p.fg) }
                val que = if (hay) "Pedir" else if (para) "Parar" else if (mic) "Háblale a ${Nova.name()}" else "Escribe lo que quieres oír"
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp).size(44.dp).spot("inicio-mic").semantics { contentDescription = que; role = Role.Button }
                    .press(.86f, feel = true) { if (hay) manda(UiState.homeDraft) else if (para) Mezclas.cancel() else if (mic) { fm.clearFocus(); tap("#djMic") } }.clip(CircleShape).aColor(p) { k.value.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
                    Dibuja(if (mic) Dib.MIC else Dib.MANDA, 21f, p.fg, Modifier.graphicsLayer { val x = k.value; alpha = (1f - 1.6f * x).coerceIn(0f, 1f); val e = 1f - .4f * x; scaleX = e; scaleY = e })
                    Dibuja(if (para) Dib.PARA else Dib.MANDA, 21f, p.onAccent, Modifier.graphicsLayer { val x = k.value; alpha = (1.6f * x - .6f).coerceIn(0f, 1f); scaleX = .6f + .4f * x; scaleY = scaleX; translationY = (1f - x) * 9 * density })
                }
            }
            // mientras se escribe, unas ideas (tocarlas las pide)
            Row(Modifier.pliega { 52f * pid() }.graphicsLayer { alpha = pid() }.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ideas = remember(dentro, Libreta.ver) { Libreta.ideas(6, IDEAS) }
                for ((i, x) in ideas.withIndex()) Box(Modifier.spot("idea-$i").press(feel = true, enabled = dentro) { manda(x) }.height(42.dp).background(ink(.06f), CircleShape).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T(x, 14.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }
}

// ================================================================ los cuatro botones
@Composable
private fun Botones(sk: Skin, alto: Float, pid: () -> Float) {
    val radio = UiState.hDj.on("radio"); val h = if (Uso.big) 78f else (alto * .086f).coerceIn(58f, 70f)
    Box(Modifier.fillMaxWidth().pliega(pid, true), contentAlignment = Alignment.TopCenter) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton(sk, "ruleta", "Ruleta", Dib.RULETA, h, principal = true) { Nova.spinRoulette() }
            Boton(sk, "radio", "Radio", Dib.RADIO, h, puesto = radio) { Nova.radioButton() }
            Boton(sk, "mezcla", "Mezcla DJ", Dib.MEZCLA, h, van = { if (Remix.busy && Remix.mezcla) Remix.prog.coerceIn(.02f, 1f) else 0f }) { Ventanas.open("mezcladj") }
            Boton(sk, "remix", "Remix", Dib.REMIX, h, van = { if (Remix.busy && !Remix.mezcla) Remix.prog.coerceIn(.02f, 1f) else 0f }) { Remix.open(Player.current()?.takeIf { Remix.usable(it) }?.id) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Boton(sk: Skin, id: String, nombre: String, dib: Dibujo, alto: Float, principal: Boolean = false, puesto: Boolean = false, van: () -> Float = { 0f }, hace: () -> Unit) {
    val p = sk.pal; val cs = rememberCoroutineScope(); val vuelta = remember { Animatable(0f) }; val on = animateFloatAsState(if (puesto) 1f else 0f, tween(250), label = id)
    val col = if (principal) p.onAccent else if (puesto) p.accent else p.fg; val g = if (Uso.big) 28f else 24f
    Column(Modifier.weight(1f).height(alto.dp).pieza().spot("inicio-$id").semantics { contentDescription = if (id == "radio") (if (puesto) "Apagar la radio" else "Modo radio") else if (id == "mezcla") "Mezcla de DJ" else nombre; role = Role.Button; if (id == "radio") selected = puesto }
        .press(feel = true) { if (Mov.nivel() > 0) cs.launch { vuelta.snapTo(0f); vuelta.animateTo(360f, tween(700, easing = CURVA)); vuelta.snapTo(0f) }; hace() }
        .clip(sk.r(18f)).then(if (principal) Modifier.aColor(p, 120f) else Modifier.background(ink(.06f)).drawBehind { val x = on.value; if (x > 0f) drawRect(p.accent, alpha = .2f * x); val v = van(); if (v > 0f) drawRect(cssLinear(90f, size, 0f to p.accent, 1f to p.accent2), Offset(0f, size.height - 3 * density), Size(size.width * v, 3 * density)) }),
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Dibuja(dib, g, col, Modifier.graphicsLayer { rotationZ = vuelta.value })
        T(nombre, 14f * sk.tk, col, weight = if (principal) FontWeight.Bold else FontWeight.SemiBold, lh = 1.3f, maxLines = 1)
    }
}

/** «Más limpia»: reproducir y pausa, en el borde del disco. */
@Composable
private fun PlayGrande(sk: Skin, pid: () -> Float, baja: () -> Float) {
    val p = sk.pal; val fondo = p.bg
    Box(Modifier.pieza().fillMaxWidth().pliega(pid, true).layout { m, c -> val q = m.measure(c); val sube = (26 * density).roundToInt(); layout(q.width, q.height - sube) { q.place(0, -sube) } }, contentAlignment = Alignment.TopCenter) {
        val suena = Bar.playing
        Box(Modifier.size(60.dp).spot("inicio-play").semantics { contentDescription = if (suena) "Pausar" else "Reproducir"; role = Role.Button }.press(.9f, feel = true) { if (Player.has()) Nativo.onUi("toggle", JSONObject()) else Nova.spinRoulette() }
            // (al bajar, el plato se le acerca: un hueco alrededor lo separa)
            .drawBehind { val x = (baja() * 5f).coerceAtMost(1f); if (x > 0f) drawCircle(fondo, size.width / 2 + 6 * density * x, alpha = x) }.clip(CircleShape).aColor(p, 120f), contentAlignment = Alignment.Center) { PlayPausa(suena, 26f, p.onAccent) }
    }
}

/** El triángulo y las dos barras: uno gira y se va mientras llega el otro. */
@Composable
internal fun PlayPausa(suena: Boolean, tam: Float, color: Color) {
    val k = animateFloatAsState(if (suena) 1f else 0f, tween(Mov.ms(Mov.nivel(), 260), easing = CURVA), label = "pausa")
    Box(contentAlignment = Alignment.Center) {
        Dibuja(Dib.PLAY, tam, color, Modifier.graphicsLayer { val x = k.value; alpha = (1f - 1.5f * x).coerceIn(0f, 1f); rotationZ = 90f * x; val e = 1f - .4f * x; scaleX = e; scaleY = e })
        Dibuja(Dib.PAUSA, tam, color, Modifier.graphicsLayer { val x = k.value; alpha = (1.5f * x - .5f).coerceIn(0f, 1f); rotationZ = -90f * (1f - x); val e = .6f + .4f * x; scaleX = e; scaleY = e })
    }
}

// ================================================================ «Para ti hoy»
@Composable
private fun ParaTiHoy(sk: Skin, alto: Float, limpia: Boolean, s: () -> Float, fuera: String?, pon: (Funda, FloatArray?) -> Unit) {
    val l = UiState.fundas; if (l.isEmpty()) return
    val p = sk.pal; val st = UiState.fundasList
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.pieza().fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = if (limpia) 6.dp else ((alto * .028f).coerceIn(16f, 26f) - 8f).dp).graphicsLayer { if (limpia) alpha = (s() * 1.4f - .4f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
            T("Para ti hoy", (if (limpia) 18f else 20f) * sk.tk, p.fg, Modifier.weight(1f).semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1)
            Box(Modifier.height(40.dp).spot("inicio-todo").semantics { contentDescription = "Ver todo lo de hoy"; role = Role.Button }.press(feel = true) { Ventanas.open("parati") }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { T("Ver todo", 14f * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1) }
        }
        LazyRow(Modifier.fillMaxWidth().spot("inicio-fundas"), st, PaddingValues(start = 20.dp, end = 34.dp, top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(28.dp), flingBehavior = rememberSnapFlingBehavior(st, SnapPosition.Start)) {
            items(l, key = { it.id }) { f -> FundaVista(f, sk, fuera == f.id, Modifier.animateItem().pieza(f === l.firstOrNull()), pon, f === l.firstOrNull()) }
        }
    }
}

/** El vinilo que asoma de una funda (sin su etiqueta): se pinta una vez y sirve para todas. */
private object ViniloChico {
    private var px = 0; private var b: ImageBitmap? = null
    fun de(lado: Int, d: Float): ImageBitmap {
        b?.let { if (px == lado) return it }
        val m = android.graphics.Bitmap.createBitmap(lado, lado, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(m); val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); val r = lado / 2f
        pt.color = 0xFF1B1726.toInt(); c.drawCircle(r, r, r, pt); pt.style = android.graphics.Paint.Style.STROKE; pt.strokeWidth = d; pt.color = 0x1AFFFFFF
        var q = .5f * d; while (q < r) { c.drawCircle(r, r, q, pt); q += 4 * d }
        pt.style = android.graphics.Paint.Style.FILL
        val nada = 0x00FFFFFF; val luz = 0x4DFFFFFF
        pt.shader = android.graphics.SweepGradient(r, r, intArrayOf(nada, luz, nada, nada, luz, nada, nada), floatArrayOf(0f, 26f / 360, 58f / 360, .5f, 206f / 360, 238f / 360, 1f)).apply { setLocalMatrix(android.graphics.Matrix().apply { setRotate(-30f, r, r) }) }
        c.drawCircle(r, r, r, pt); pt.shader = null
        pt.style = android.graphics.Paint.Style.STROKE; pt.strokeWidth = 1.5f * d; pt.color = 0x29FFFFFF; c.drawCircle(r, r, r - .75f * d, pt)
        return m.asImageBitmap().also { b = it; px = lado }
    }
}

@Composable
private fun FundaVista(f: Funda, sk: Skin, fuera: Boolean, modifier: Modifier, pon: (Funda, FloatArray?) -> Unit, primera: Boolean) {
    val p = sk.pal; val d = LocalDensity.current.density; val asoma = remember { Animatable(0f) }; val cs = rememberCoroutineScope(); val lv = Mov.nivel()
    val va by rememberUpdatedState(f); val toca by rememberUpdatedState(pon); val donde = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val vinilo = remember(d) { ViniloChico.de((128 * d).roundToInt(), d) }; val et = hsl(f.tono, .75f, .55f)
    fun toque() { Mascota.pide { it.mira(0f, -1.4f, 1.2f) }; toca(va, donde[0]?.takeIf { it.isAttached }?.let { val o = it.positionInWindow(); floatArrayOf(o.x + it.size.width / 2f, o.y + it.size.height / 2f, it.size.width / 2f) }) }
    fun todo() { Nativo.haptic(longArrayOf(0, 12)); Ventanas.open("parati") }
    Column(modifier.width(136.dp).spot("funda-${f.id}").semantics(mergeDescendants = true) { contentDescription = f.titulo + ". " + f.linea; role = Role.Button; onClick { toque(); true }; customActions = listOf(CustomAccessibilityAction("Ver todo lo de hoy") { todo(); true }) }
        .pointerInput(Unit) {
            detectTapGestures(onPress = { if (lv > 0) cs.launch { asoma.animateTo(1f, tween(450, easing = CURVA)) }; tryAwaitRelease(); cs.launch { asoma.animateTo(0f, tween(450, easing = CURVA)) } }, onLongPress = { todo() }, onTap = { Toque.tick(); toque() })
        }) {
        Box(Modifier.size(136.dp)) {
            // el disco: asoma por la derecha, y al tocarla sale un poco más y gira
            Box(Modifier.offset(27.dp, 4.dp).size(128.dp).onGloballyPositioned { donde[0] = it }.graphicsLayer { val x = asoma.value; translationX = 12 * x * density; rotationZ = 30f * x; alpha = if (fuera) 0f else 1f; if (primera && Estreno.viva) { Estreno.tic.longValue; translationX += (Estreno.obra?.vinilo ?: 0f) * density } }
                .drawBehind { drawImage(vinilo); drawCircle(et, size.width * .19f * .7071f) })
            Box(Modifier.fillMaxSize().glow(Color(0x77000000), 5.dp, 10.dp, 1.dp, 0.dp).clip(RoundedCornerShape((5f * sk.round).dp))) {
                if (f.caras.size >= 4) Column { for (i in 0..1) Row { for (j in 0..1) HCover(f.caras[i * 2 + j], sk, Modifier.size(68.dp), 22f, 76) } }
                else HCover(f.caras.firstOrNull(), sk, Modifier.fillMaxSize(), 50f, 136)
                if (f.suena) Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) { EqBarras(sk) }
            }
        }
        val escrito = if (primera) Modifier.graphicsLayer { if (Estreno.viva) { Estreno.tic.longValue; (Estreno.obra as? EnFunda)?.let { alpha = it.rotulo } } } else Modifier
        T(f.titulo, 15f * sk.tk, if (f.suena) p.accent else p.fg, escrito.padding(top = 9.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 2)
        T(f.linea, 13.5f * sk.tk, p.muted, escrito.padding(top = 2.dp), lh = 1.3f, maxLines = 2)
        if (f.van >= 0f) { val v by animateFloatAsState(f.van, tween(600, easing = CURVA), label = "van"); Spacer(Modifier.padding(top = 7.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(ink(.14f)).drawBehind { drawRoundRect(p.accent, size = Size(size.width * v, size.height), cornerRadius = CornerRadius(size.height / 2)) }) }
    }
}

// ================================================================ el disco que vuela
private class Vuelo(val funda: Funda, val x0: Float, val y0: Float, val r0: Float, val x1: Float, val y1: Float, val r1: Float)

/** Sale de su funda, sube girando y se tumba en el plato. */
@Composable
private fun DiscoVolando(v: Vuelo, t: () -> Float, sk: Skin) {
    val d = LocalDensity.current.density; val c0 = v.funda.caras.firstOrNull(); val u = c0.str("u"); val foto = (UiState.covers["$u|L"] ?: UiState.covers[u])?.asAndroidBitmap()
    val cae = remember { CubicBezierEasing(.45f, 0f, .2f, 1f) }; val m = remember { android.graphics.Matrix() }; val pt = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }
    val h = c0.num("h", v.funda.tono); val sh = remember(foto, h) { val r = v.r1 * .42f
        if (foto != null) android.graphics.BitmapShader(foto, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { val q = min(foto.width, foto.height); val k = 2 * r / q; setLocalMatrix(android.graphics.Matrix().apply { setScale(k, k); postTranslate(-foto.width * k / 2, -foto.height * k / 2) }) }
        else android.graphics.LinearGradient(-r, -r, r, r, hsl(h, .75f, .5f).toArgb(), hsl(h + 60f, .7f, .26f).toArgb(), android.graphics.Shader.TileMode.CLAMP) }
    Spacer(Modifier.fillMaxSize().drawBehind {
        val x = cae.transform(t()); val y = 1f - x
        // (una curva suave que pasa por un punto alto, a medio camino)
        val mx = v.x0 + (v.x1 - v.x0) * .45f + 30 * d; val my = v.y0 + (v.y1 - v.y0) * .5f - 60 * d; val cx = 2 * mx - (v.x0 + v.x1) / 2; val cy = 2 * my - (v.y0 + v.y1) / 2
        val px = y * y * v.x0 + 2 * x * y * cx + x * x * v.x1; val py = y * y * v.y0 + 2 * x * y * cy + x * x * v.y1
        val k = v.r0 / v.r1 + (1f - v.r0 / v.r1) * x; val a = 67f * x.pow(2.1f) * PI.toFloat() / 180f; val w = sin(a) / (1100 * d)
        m.setValues(floatArrayOf(1f, -px * w, px, 0f, cos(a) - py * w, py, 0f, -w, 1f)); m.preScale(k, k); m.preRotate(320f * x)
        drawIntoCanvas { l -> val c = l.nativeCanvas; c.save(); c.concat(m); val r = v.r1
            pt.shader = null; pt.style = android.graphics.Paint.Style.FILL; pt.color = 0xFF0C0A13.toInt(); c.drawCircle(0f, 0f, r, pt)
            pt.style = android.graphics.Paint.Style.STROKE; pt.strokeWidth = d; pt.color = 0x14FFFFFF; var q = r * .46f; while (q < r) { c.drawCircle(0f, 0f, q, pt); q += 5 * d }
            pt.style = android.graphics.Paint.Style.FILL; pt.color = -1; pt.shader = sh; c.drawCircle(0f, 0f, r * .42f, pt); pt.shader = null; c.restore() }
    })
}
