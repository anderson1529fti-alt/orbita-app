package __PACKAGE__

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 · Lo que hay debajo del escenario en el apartado de Karaoke: el cancionero (con su buscador y sus filtros), tu podio,
 * hasta dónde llega tu voz, la fiesta por turnos y tus grabaciones. Va en una lista que solo tiene montado lo que se ve.
 */
internal fun LazyListScope.abajo(sk: Skin, l: Canta.Libro?, lista: LazyListState, foco: FocusRequester, llega: Modifier, vuela: (String, FloatArray?) -> Unit, sube: () -> Unit) {
    if (l == null) return
    val filas = Canta.filas(); val ve = if (Canta.enteras || Canta.busca.isNotBlank() || filas.size <= PRIMERAS + 2) filas else filas.take(PRIMERAS)
    item(key = "busca") { Column(llega.banda()) { Seccion("Cancionero", sk, 20.dp); Buscador(sk, foco, Canta.busca, { Canta.busca = it }, "¿Qué te apetece cantar?", "Buscar en el cancionero", "canta-busca", blanco(.085f)) } }
    if (l.filtros.size > 1) item(key = "filtros") { Filtros(sk, l, llega.widthIn(max = 640.dp)) } else item(key = "filtros") { Spacer(Modifier.height(10.dp)) }
    if (ve.isEmpty()) item(key = "nada") { T(if (Canta.busca.isNotBlank()) "No la encuentro entre tus canciones." else "Aquí no hay ninguna todavía.", 15.5f * sk.tk, sk.pal.muted, Modifier.banda().padding(vertical = 14.dp)) }
    itemsIndexed(ve, key = { _, f -> f.id }, contentType = { _, _ -> "fila" }) { i, f -> Fila(sk, f, i, Modifier.animateItem(), vuela) }
    if (ve.size < filas.size) item(key = "todas") { Box(Modifier.animateItem().banda().padding(top = 8.dp)) { Ancho("Ver las ${filas.size}", sk, Modifier.fillMaxWidth().spot("canta-todas"), alto = 50f) { Canta.enteras = true } } }
    item(key = "podio") { Column(Modifier.banda()) { Seccion("Tu podio", sk); Podio(sk, l.podio, lista, vuela) } }
    item(key = "voz") { Column(Modifier.banda()) { Seccion("Tu voz", sk); TuVozCanta(sk, l) } }
    item(key = "fiesta") { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { Seccion("Fiesta", sk, lados = 20.dp); LaFiesta(sk, sube) } }
    item(key = "tomas") { Column(Modifier.banda()) { Seccion("Tus grabaciones", sk); if (l.tomas.isEmpty()) T("Enciende «Grabarme» y, al acabar de cantar, tu versión se guarda aquí.", 15.5f * sk.tk, sk.pal.muted) } }
    itemsIndexed(l.tomas, key = { _, x -> "toma-" + x.id }, contentType = { _, _ -> "toma" }) { i, x -> LaToma(sk, x, i, l.tomas, Modifier.animateItem()) }
}
private const val PRIMERAS = 8
private fun Modifier.banda(): Modifier = widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp)
@Composable
private fun Seccion(texto: String, sk: Skin, arriba: Dp = 30.dp, lados: Dp = 0.dp) = Titular(texto, sk, Modifier.padding(start = lados, end = lados, top = arriba, bottom = 10.dp), 20f)
/** Dónde está, en píxeles de la ventana: x, y y lo que mide de lado. */
private fun LayoutCoordinates?.sitio(): FloatArray? { val c = this?.takeIf { it.isAttached } ?: return null; val o = c.positionInWindow(); return floatArrayOf(o.x, o.y, c.size.width.toFloat()) }
/** Apunta en [o] dónde empieza, en píxeles de la ventana. */
internal fun Modifier.dondeEmpieza(o: FloatArray): Modifier = onGloballyPositioned { val q = it.positionInWindow(); o[0] = q.x; o[1] = q.y }

// ================================================================ piezas de la app nueva
/** Un botón que ocupa lo que le dejen: el principal, con los dos colores; el otro, en gris. */
@Composable
internal fun Ancho(texto: String, sk: Skin, modifier: Modifier = Modifier, principal: Boolean = false, alto: Float = 54f, fondo: Color = blanco(.12f), toca: () -> Unit) {
    val p = sk.pal
    Box(modifier.height(alto.dp).semantics { role = Role.Button }.press(.97f, feel = true, onClick = toca).clip(CircleShape).then(if (principal) Modifier.aColor(p) else Modifier.background(fondo)).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        T(texto, 16f * min(sk.tk, 1.2f), if (principal) p.onAccent else p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1, align = TextAlign.Center)
    }
}
/** Encendido o apagado. */
@Composable
internal fun Interruptor(sk: Skin, on: Boolean, apagado: Color = blanco(.18f)) {
    val p = sk.pal; val x = animateFloatAsState(if (on) 1f else 0f, tween(if (Mov.nivel() == 0) 0 else 280, easing = REBOTE), label = "on")
    Spacer(Modifier.size(48.dp, 29.dp).drawBehind {
        val v = x.value; val c = CornerRadius(size.height / 2); val k = v.coerceIn(0f, 1f)
        if (k < 1f) drawRoundRect(apagado, cornerRadius = c, alpha = 1 - k)
        if (k > 0f) drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = c, alpha = k)
        drawCircle(Color.White, 11.5f * density, Offset((14.5f + 19 * v) * density, size.height / 2))
    })
}
internal val REBOTE = CubicBezierEasing(.2f, 1.3f, .4f, 1f)
private val NACE = CubicBezierEasing(.2f, 1.5f, .4f, 1f)
private val SUAVE = Easing { it * it * (3 - 2 * it) }

// ================================================================ el cancionero
@Composable
internal fun Buscador(sk: Skin, foco: FocusRequester, texto: String, cambia: (String) -> Unit, pista: String, dice: String, sitio: String, fondo: Color) {
    val p = sk.pal; val fm = LocalFocusManager.current; var dentro by remember { mutableStateOf(false) }; val luz = animateFloatAsState(if (dentro) 1f else 0f, tween(220), label = "foco"); val hay = texto.isNotEmpty()
    // (el teclado se ha ido con «atrás»: ya no se busca)
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; fm.clearFocus() } }
    Box(Modifier.fillMaxWidth().height(52.dp).spot(sitio).clip(CircleShape).background(fondo).drawBehind { val x = luz.value; if (x > 0f) { val w = 1.5f * density; drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), alpha = x, style = Stroke(w)) } }, contentAlignment = Alignment.CenterStart) {
        BasicTextField(texto, { cambia(it.take(60)) }, Modifier.fillMaxSize().focusRequester(foco).onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = dice },
            singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fm.clearFocus() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(start = 50.dp, end = 52.dp), contentAlignment = Alignment.CenterStart) { if (!hay) T(pista, 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1); campo() } })
        Dibuja(Dib.BUSCAR, 22f, p.muted, Modifier.padding(start = 17.dp))
        if (hay) Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) { Redondo(Dib.QUITA, "Borrar lo escrito", p.muted, "$sitio-borra", 19f) { cambia("") } }
    }
}

private val FILTROS = mapOf("voz" to "Para tu voz", "facil" to "Fáciles", "nuevas" to "Sin cantar", "todas" to "Todas")
@Composable
private fun Filtros(sk: Skin, l: Canta.Libro, modifier: Modifier) {
    val p = sk.pal; val va = if (Canta.busca.isNotBlank()) "" else Canta.filtroVa()
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (k in l.filtros) {
            val on = k == va; val x = animateFloatAsState(if (on) 1f else 0f, tween(200), label = k); val n = FILTROS[k] ?: k
            Box(Modifier.height(44.dp).spot("canta-filtro-$k").semantics { contentDescription = n; role = Role.RadioButton; selected = on }.press(feel = true) { Canta.filtra(k) }.clip(CircleShape).background(blanco(.07f)).aColor(p) { x.value }.padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
                T(n, 14.5f * sk.tk, if (on) p.onAccent else p.fg, weight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Fila(sk: Skin, f: Ficha, i: Int, modifier: Modifier, vuela: (String, FloatArray?) -> Unit) {
    val p = sk.pal; val c = remember(f.id) { Inicio.cover(Lib.byId(f.id)) }; val donde = remember { arrayOfNulls<LayoutCoordinates>(1) }; val esta = Canta.id == f.id
    // (las primeras entran una detrás de otra la primera vez que se ven y al cambiar de filtro)
    val e = remember(f.id, Canta.tanda) { Animatable(if (Mov.nivel() > 0 && i < 10 && Canta.nueva(f.id)) 0f else 1f) }; LaunchedEffect(e) { if (e.value < 1f) { delay(i * 40L); e.animateTo(1f, tween(400, easing = CURVA)) } }
    Row(modifier.graphicsLayer { val x = e.value; alpha = x; translationY = (1 - x) * 26 * density }.banda().height(66.dp).spot("canta-fila-$i").semantics(mergeDescendants = true) { contentDescription = "${f.titulo}, ${f.artista}, " + (if (f.nota >= 0) "tu récord, ${f.nota}" else "sin cantar"); role = Role.Button; selected = esta }
        .press(.98f, feel = true) { vuela(f.id, donde[0].sitio()) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        HCover(c, sk, Modifier.size(52.dp).onGloballyPositioned { donde[0] = it }.clip(sk.r(11f)), 20f)
        Column(Modifier.weight(1f)) {
            T(f.titulo, 16f * sk.tk, if (esta) p.accent else p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            T(f.artista, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
        }
        if (f.nota >= 0) Aro(sk, f.nota) else Box(Modifier.height(28.dp).background(p.accent.copy(alpha = .16f), CircleShape).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) { T("Nueva", 13.5f * min(sk.tk, 1.15f), p.accent, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1) }
    }
}

/** Tu mejor nota, con un aro que se llena hasta ella. */
@Composable
private fun Aro(sk: Skin, n: Int) {
    val p = sk.pal; val v = remember(n) { Animatable(if (Mov.nivel() == 0) n / 100f else 0f) }; LaunchedEffect(v) { v.animateTo(n / 100f, tween(700, 120, easing = CURVA)) }
    Box(Modifier.size(44.dp).drawBehind {
        val w = 3.7f * density; val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w)
        drawArc(blanco(.13f), 0f, 360f, false, o, s, style = Stroke(w))
        val x = v.value; if (x > 0f) rotate(-90f) { drawArc(Brush.sweepGradient(0f to p.accent, max(.02f, x) to p.accent2, 1f to p.accent2, center = center), 0f, 360 * x, false, o, s, style = Stroke(w)) }
    }, contentAlignment = Alignment.Center) { T("$n", 14f, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.04f, maxLines = 1) }
}

// ================================================================ tu podio
@Composable
private fun Podio(sk: Skin, l: List<Ficha>, lista: LazyListState, vuela: (String, FloatArray?) -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val sale = remember { Animatable(if (lv == 0) 9f else 0f) }
    // (sube cuando ya se ve un buen trozo de él)
    LaunchedEffect(Unit) { if (lv > 0) { snapshotFlow { val q = lista.layoutInfo; q.visibleItemsInfo.firstOrNull { it.key == "podio" }?.let { it.offset + it.size * .4f < q.viewportEndOffset - q.afterContentPadding } == true }.first { it }; sale.animateTo(1.2f, tween(1200, easing = LinearEasing)) } }
    if (l.isEmpty()) T("Canta «Con nota»: tus tres mejores suben aquí.", 15.5f * sk.tk, p.muted, Modifier.padding(bottom = 4.dp))
    Row(Modifier.fillMaxWidth().height(if (l.isEmpty()) 150.dp else 236.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Bottom) {
        for (k in 0..2) {
            val f = l.getOrNull(SITIO[k]); val primero = k == 1; val cara = if (primero) 82.dp else 64.dp; val donde = remember { arrayOfNulls<LayoutCoordinates>(1) }; val c = remember(f?.id) { f?.let { Inicio.cover(Lib.byId(it.id)) } }
            val toca = if (f == null) Modifier else Modifier.semantics(mergeDescendants = true) { contentDescription = "${f.titulo}, ${f.nota} puntos"; role = Role.Button }.press(.97f, feel = true) { vuela(f.id, donde[0].sitio()) }
            Column(Modifier.weight(if (primero) 1.14f else 1f).spot("canta-podio-${SITIO[k]}").then(toca), horizontalAlignment = Alignment.CenterHorizontally) {
                if (f != null) Box(Modifier.padding(bottom = 8.dp).graphicsLayer { val u = CURVA.transform(((sale.value - .25f - TURNO[k] * .13f) / .5f).coerceIn(0f, 1f)); alpha = u; translationY = (1 - u) * 26 * density }.size(cara).glow(Color(0x88000000), (14f * sk.round).dp, 20.dp, 8.dp, 0.dp).onGloballyPositioned { donde[0] = it }.clip(sk.r(14f))) { HCover(c, sk, Modifier.fillMaxSize(), 26f, 90) }
                Column(Modifier.fillMaxWidth().height(ALTO[k].dp).graphicsLayer { val u = ((sale.value - TURNO[k] * .13f) / .7f).coerceIn(0f, 1f); scaleY = .04f + .96f * CRECE.transform(u); transformOrigin = TransformOrigin(.5f, 1f); alpha = if (sale.value <= 0f) 0f else 1f }.clip(RoundedCornerShape(16.dp, 16.dp, 6.dp, 6.dp))
                    .background(if (primero) Brush.verticalGradient(listOf(p.accent, p.accent2.copy(alpha = .3f))) else Brush.verticalGradient(listOf(blanco(.16f), blanco(.03f)))).padding(top = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(f?.nota?.toString() ?: "${SITIO[k] + 1}", if (primero) 33f else 25f, if (primero) p.onAccent else if (f == null) blanco(.4f) else p.fg, family = sk.display, weight = sk.displayWeight, lh = 1f, ls = -.05f, maxLines = 1)
                    if (f != null) T(f.titulo, 14f * min(sk.tk, 1.15f), if (primero) p.onAccent else p.fg, Modifier.padding(start = 5.dp, end = 5.dp, top = 7.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 2, align = TextAlign.Center)
                }
            }
        }
    }
}
// (de izquierda a derecha: el segundo, el primero y el tercero; sube primero el tercero)
private val SITIO = intArrayOf(1, 0, 2); private val TURNO = intArrayOf(1, 2, 0); private val ALTO = floatArrayOf(108f, 136f, 88f)
private val CRECE = CubicBezierEasing(.2f, 1.25f, .4f, 1f)

// ================================================================ tu voz
@Composable
private fun TuVozCanta(sk: Skin, l: Canta.Libro) {
    val p = sk.pal; val t = remember(Canta.id) { Lib.byId(Canta.id) }; val can = l.porId[Canta.id]?.tes; val voz = l.tes; val mio = Canta.enMiTono
    val pinta = if (can == null || voz == null) can else can.en(voz, if (mio) Tesitura.cambio(can, voz, NovaKaraoke.TONO_MAX) else 0)
    Piano(sk, voz, pinta, t?.title ?: "")
    val (a, b) = Cancionero.deTuVoz(voz, can, t?.title ?: "", mio)
    BasicText(buildAnnotatedString { withStyle(SpanStyle(color = p.fg, fontWeight = FontWeight.Bold)) { append(a) }; if (a.isNotEmpty() && b.isNotEmpty()) append(" "); append(b) }, Modifier.padding(top = 10.dp, bottom = 4.dp), style = style(15.5f * sk.tk, p.muted))
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).spot("canta-tono").semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = if (mio) ToggleableState.On else ToggleableState.Off }.press(.985f, feel = true) { Canta.ponTono(!mio) }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("Poner cada canción en mi tono", 16f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.3f); Interruptor(sk, mio)
    }
}

/** Hasta dónde llegas ([voz], las teclas de color) y hasta dónde pide la canción ([can], la raya con su título). */
@Composable
private fun Piano(sk: Skin, voz: Tesitura?, can: Tesitura?, titulo: String) {
    val p = sk.pal; val lv = Mov.nivel()
    // (las teclas que hay: tu voz, con sitio a los lados)
    val ts = remember(voz) { val c = if (voz == null) 56f else (voz.lo + voz.hi) / 2; var a = min(c - 16f, (voz?.lo ?: 60f) - 2).roundToInt(); var b = max(c + 16f, (voz?.hi ?: 50f) + 2).roundToInt(); while (a.negra) a--; while (b.negra) b++; Teclas(a, b) }
    val pon = tween<Float>(if (lv == 0) 0 else 420, easing = SUAVE)
    val lo = animateFloatAsState(can?.lo ?: 52f, pon, label = "lo"); val hi = animateFloatAsState(can?.hi ?: 60f, pon, label = "hi"); val ve = animateFloatAsState(if (can == null) 0f else 1f, pon, label = "ve")
    // (y al verse, se encienden una a una)
    val luz = remember(voz != null) { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(luz) { delay(200); luz.animateTo(1f, tween(900, easing = LinearEasing)) }
    Box(Modifier.fillMaxWidth().height(112.dp).spot("canta-piano").semantics { contentDescription = if (voz == null) "Un piano" else "Tu voz va de ${Tesitura.nombre(voz.lo.roundToInt())} a ${Tesitura.nombre(voz.hi.roundToInt())}" }.drawWithCache {
        val an = size.width / ts.blancas.size; val d = density
        fun tecla(x: Float, w: Float, y: Float, h: Float, r0: Float, r1: Float) = Path().apply { addRoundRect(RoundRect(Rect(x, y * d, x + w, (y + h) * d), CornerRadius(r0 * d), CornerRadius(r0 * d), CornerRadius(r1 * d), CornerRadius(r1 * d))) }
        val bl = ts.blancas.mapIndexed { i, _ -> tecla(i * an + .8f * d, an - 1.6f * d, 34f, 76f, 3f, 6f) }; val ne = ts.negras.map { tecla(ts.x(it.toFloat()) * an, .64f * an, 34f, 46f, 2f, 4f) }
        val a = voz?.lo?.roundToInt() ?: 0; val b = voz?.hi?.roundToInt() ?: -1; val g = if (voz == null) null else Brush.horizontalGradient(listOf(p.accent, p.accent2), ts.x(a.toFloat()) * an, (ts.x(b.toFloat()) + 1) * an); val mias = ts.blancas.count { it in a..b }
        onDrawBehind {
            var k = 0
            for ((i, n) in ts.blancas.withIndex()) { drawPath(bl[i], blanco(.16f)); if (g != null && n in a..b) { val u = (luz.value * (mias + 3) - k++).div(3f).coerceIn(0f, 1f); if (u > 0f) drawPath(bl[i], g, alpha = u) } }
            for (q in ne) drawPath(q, Color(0xFF0D0917))
            val v = ve.value; if (v > 0f) { val x0 = ts.x(lo.value) * an + 4 * d; val x1 = (ts.x(hi.value) + 1) * an - 4 * d; drawLine(Color.White, Offset(x0, 22 * d), Offset(max(x0, x1), 22 * d), 5 * d, StrokeCap.Round, alpha = v) }
        }
    }) {
        if (can != null || ve.value > 0f) T("«$titulo»", 13.5f, Color.White, Modifier.layout { m, c ->
            val q = m.measure(c.copy(minWidth = 0)); layout(c.maxWidth, q.height) { val an = c.maxWidth / ts.blancas.size.toFloat(); val me = (ts.x(lo.value) + ts.x(hi.value) + 1) / 2 * an; q.placeWithLayer((me - q.width / 2).coerceIn(0f, max(0f, (c.maxWidth - q.width).toFloat())).roundToInt(), 0) { alpha = ve.value } }
        }, weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1)
    }
}
private val Int.negra: Boolean get() = Math.floorMod(this, 12) in NEGRAS
private val NEGRAS = setOf(1, 3, 6, 8, 10)
/** Un trozo de piano, de la nota [n0] a la [n1] (las dos, blancas). */
private class Teclas(val n0: Int, val n1: Int) {
    val blancas = (n0..n1).filter { !it.negra }; val negras = (n0..n1).filter { it.negra }
    private fun en(n: Int): Float { val m = n.coerceIn(n0, n1); return if (m.negra) blancas.indexOf(m - 1) + 1 - .32f else blancas.indexOf(m).toFloat() }
    /** Por dónde empieza una nota, en teclas blancas (entre una y otra, a medio camino). */
    fun x(v: Float): Float { val a = kotlin.math.floor(v).toInt(); return en(a) + (en(a + 1) - en(a)) * (v - a) }
}

// ================================================================ la fiesta
private const val GOTA = "M30 4c6 0 9 5 14 10 6 6 12 12 12 22 0 13-11 20-26 20S4 49 4 36c0-10 6-16 12-22C21 9 24 4 30 4z"
/** Una gota de su color ([c]), con ojos y boca si es grande. */
@Composable
internal fun Gota(c: Int, tam: Float, modifier: Modifier = Modifier) {
    val cuerpo = remember { PathParser().parsePathString(GOTA).toPath() }; val brillo = remember { PathParser().parsePathString("M16 22c2-4 5-7 9-9").toPath() }; val boca = remember { PathParser().parsePathString("M26 43c2.5 2.6 5.5 2.6 8 0").toPath() }; val h = c.toFloat()
    val g = remember(c) { Brush.radialGradient(0f to hsl(h, 1f, .82f), .4f to hsl(h, .92f, .58f), 1f to hsl(h + 18, .9f, .32f), center = Offset(22.2f, 18.6f), radius = 46.8f) }
    Canvas(modifier.size(tam.dp)) {
        val k = size.width / 60; scale(k, k, Offset.Zero) {
            drawPath(cuerpo, g); drawPath(brillo, Color.White, .8f, Stroke(3.2f, cap = StrokeCap.Round)); if (tam < 30f) return@scale
            for (x in OJOS) { drawCircle(Color.White, 5.6f, Offset(x, 34f)); drawCircle(hsl(h, .8f, .2f), 3.2f, Offset(x + 1, 34.5f)) }
            drawPath(boca, hsl(h, .8f, .18f), style = Stroke(2.4f, cap = StrokeCap.Round))
        }
    }
}
private val OJOS = floatArrayOf(21.5f, 38.5f)

@Composable
private fun LaFiesta(sk: Skin, sube: () -> Unit) {
    val p = sk.pal; val f = Canta.fiesta; val lv = remember { Mov.nivel() }; val desliza = rememberScrollState(); val cs = rememberCoroutineScope(); val fm = LocalFocusManager.current
    var pone by remember { mutableStateOf(false) }; var elige by remember { mutableIntStateOf(-1) }; var nace by remember { mutableIntStateOf(-1) }; if (elige >= f.gente.size) elige = -1
    T("Por turnos: cada uno canta una y ${Nova.name()} lleva el marcador.", 15.5f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp))
    val bota: State<Float> = if (lv > 1) rememberInfiniteTransition(label = "gotas").animateFloat(0f, 1f, infiniteRepeatable(tween(2280, easing = LinearEasing), RepeatMode.Restart), label = "bota") else remember { mutableFloatStateOf(.25f) }
    Row(Modifier.padding(top = 6.dp, bottom = 12.dp).fillMaxWidth().horizontalScroll(desliza).padding(start = 20.dp, end = 20.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((i, q) in f.gente.withIndex()) Persona(sk, q, i, f, nace == i, elige == i, bota) { elige = if (elige == i || i == 0) -1 else i }
        if (f.gente.size < 12) Column(Modifier.width(76.dp).spot("canta-anade").semantics { contentDescription = "Añadir a alguien"; role = Role.Button }.press(feel = true) { pone = !pone; elige = -1 }.graphicsLayer { alpha = .8f }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val gira = animateFloatAsState(if (pone) 45f else 0f, tween(260, easing = CURVA), label = "mas")
            Box(Modifier.size(58.dp).drawBehind { val w = 2 * density; drawCircle(blanco(.35f), size.width / 2 - w / 2, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.6f * density, 4.6f * density)))) }, contentAlignment = Alignment.Center) { Dibuja(Dib.SUMA, 24f, p.fg, Modifier.graphicsLayer { rotationZ = gira.value }) }
            T(if (pone) "Cerrar" else "Añadir", 14.5f * min(sk.tk, 1.15f), p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
        }
    }
    // escribir su nombre (y seguir con otro: el teclado no se va)
    AnimatedVisibility(pone, enter = expandVertically(tween(240, easing = CURVA)) + fadeIn(tween(240)), exit = shrinkVertically(tween(200, easing = CURVA)) + fadeOut(tween(140))) {
        ElNombre(sk) { n -> val antes = f.gente.size; Canta.cambia(Canta.fiesta.suma(n)); if (Canta.fiesta.gente.size > antes) { nace = antes; cs.launch { delay(40); desliza.animateScrollTo(desliza.maxValue) } } }
    }
    val sel = f.gente.getOrNull(elige)
    AnimatedVisibility(sel != null, enter = expandVertically(tween(240, easing = CURVA)) + fadeIn(tween(240)), exit = shrinkVertically(tween(200, easing = CURVA)) + fadeOut(tween(140))) {
        var ult by remember { mutableStateOf("") }; if (sel != null) ult = sel.n
        Ancho("Quitar a $ult", sk, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp).fillMaxWidth().spot("canta-quita")) { Canta.cambia(Canta.fiesta.quita(elige)); elige = -1 }
    }
    Ancho(if (f.en) "Terminar la fiesta" else "Empezar la fiesta", sk, Modifier.padding(horizontal = 20.dp).fillMaxWidth().spot("canta-fiesta")) {
        if (!f.en && f.gente.size < 2) { pone = true; Nativo.toast("Añade a quien vaya a cantar contigo") } else { pone = false; fm.clearFocus(); Canta.fiestaSiNo(); sube() }
    }
}

@Composable
private fun Persona(sk: Skin, q: Fiesta.Persona, i: Int, f: Fiesta, recien: Boolean, elegida: Boolean, bota: State<Float>, toca: () -> Unit) {
    val p = sk.pal; val cs = rememberCoroutineScope(); val nace = remember { Animatable(if (recien && Mov.nivel() > 0) 0f else 1f) }; LaunchedEffect(Unit) { if (nace.value < 1f) nace.animateTo(1f, tween(550, easing = LinearEasing)) }
    val le = animateFloatAsState(if (!f.en) 1f else if (f.turno == i) 1.1f else .82f, tween(320, easing = CURVA), label = "toca"); val marca = animateFloatAsState(if (elegida) 1f else 0f, tween(200), label = "elegida")
    Column(Modifier.width(76.dp).spot("canta-persona-$i").semantics(mergeDescendants = true) { contentDescription = q.n + (if (q.veces > 0) ", ${q.p} puntos" else "") + (if (f.turno == i) ", le toca" else ""); role = Role.Button }.press(.96f, feel = true) { if (Mov.nivel() > 0) cs.launch { nace.snapTo(0f); nace.animateTo(1f, tween(550, easing = LinearEasing)) }; toca() }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Gota(q.c, 58f, Modifier.drawBehind { val v = marca.value; if (v > 0f) drawCircle(blanco(.12f * v), size.width * .62f) }.graphicsLayer {
            // (bota en su sitio, cada una a su tiempo; al nacer, crece desde abajo)
            var x = (bota.value + i * .136f) % 1f; x = if (x < .5f) x * 2 else 2 - x * 2; x = x * x * (3 - 2 * x); val n = if (nace.value >= 1f) 1f else NACE.transform(nace.value); val e = le.value * n
            scaleX = (1.05f - .1f * x) * e; scaleY = (.93f + .13f * x) * e; translationY = (-4 * x + 30 * (1 - n)) * density; transformOrigin = TransformOrigin(.5f, .9f); alpha = if (f.en && f.turno != i) .85f else 1f
        })
        BasicText(buildAnnotatedString { append(q.n); if (q.veces > 0) withStyle(SpanStyle(color = p.accent)) { append(" ${q.p}") } }, style = style(14.5f * min(sk.tk, 1.15f), p.fg, weight = FontWeight.Bold, lh = 1.3f, align = TextAlign.Center), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun ElNombre(sk: Skin, pon: (String) -> Unit) {
    val p = sk.pal; var n by remember { mutableStateOf("") }; val foco = remember { FocusRequester() }; LaunchedEffect(Unit) { delay(60); try { foco.requestFocus() } catch (ignored: Throwable) { } }
    fun ya() { if (n.isBlank()) return; Toque.tick(); pon(n); n = "" }
    Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicTextField(n, { n = it.take(14) }, Modifier.weight(1f).height(52.dp).focusRequester(foco).spot("canta-nombre").semantics { contentDescription = "Su nombre" }.background(blanco(.085f), CircleShape), singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { ya() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (n.isEmpty()) T("¿Quién más canta?", 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1); campo() } })
        Ancho("Añadir", sk, Modifier.spot("canta-nombre-ya"), principal = n.isNotBlank(), alto = 52f) { ya() }
    }
}

// ================================================================ tus grabaciones
@Composable
private fun LaToma(sk: Skin, x: Canta.Toma, i: Int, todas: List<Canta.Toma>, modifier: Modifier) {
    val p = sk.pal; val es = Bar.track?.id == x.id; val suena = es && Bar.playing
    fun oye() { if (es) Player.toggle() else Player.playQueue(todas.map { it.id }, i, "todo") }
    fun menu() { Nativo.haptic(longArrayOf(0, 12)); MenuCancion.open(x.id) }
    Row(modifier.banda().height(66.dp).spot("canta-toma-$i").semantics(mergeDescendants = true) { customActions = listOf(CustomAccessibilityAction("Opciones") { menu(); true }); onClick("Escuchar") { oye(); true } }.pointerInput(x.id, es) { detectTapGestures(onLongPress = { menu() }) { Toque.tick(); oye() } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(48.dp).semantics { contentDescription = (if (suena) "Parar " else "Oír ") + x.titulo; role = Role.Button }.press(.88f, feel = true) { oye() }.background(blanco(.09f), CircleShape), contentAlignment = Alignment.Center) { PlayPausa(suena, 20f, p.accent) }
        Column(Modifier.weight(1f)) {
            T(x.titulo, 16f * sk.tk, if (es) p.accent else p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            T((if (x.puntos >= 0) "${x.puntos} puntos, " else "Cantada ") + Cancionero.cuando(x.ms, System.currentTimeMillis()), 14f * sk.tk, p.muted, lh = 1.4f, maxLines = 1)
        }
        // lo fuerte que suena, y por dónde va
        Spacer(Modifier.size(96.dp, 40.dp).drawBehind {
            val d = density; val va = if (es && Bar.dur > 0) (Bar.pos / Bar.dur).toFloat() else -1f
            for (k in 0 until Canta.ONDA) { val h = (5 + 29 * (x.onda?.get(k) ?: 0f)) * d; val on = k / Canta.ONDA.toFloat() < va; drawRoundRect(if (on) (if (k % 2 == 1) p.accent else p.accent2) else blanco(.24f), Offset(k * 4 * d, size.height / 2 - h / 2), Size(2.6f * d, h), CornerRadius(1.3f * d)) }
        })
    }
}
