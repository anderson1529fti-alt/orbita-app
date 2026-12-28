package __PACKAGE__

import android.content.Context
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 9.0 · El apartado de Karaoke: Nova en su escenario, con un trozo de la letra en la pared; debajo, la canción que toca (se
 * cambia deslizando), cómo la quieres cantar y «Cantar». Más abajo, el cancionero, tu podio, tu voz, la fiesta por turnos y
 * tus grabaciones ([ParteDeAbajo]).
 *
 * Al cantar no se abre ninguna ventana: la barra se va, el escenario crece en su sitio y la letra se hace gigante ([Actuando]).
 * Por eso esta pantalla ocupa la ventana entera y se dibuja solo hasta donde empieza la barra ([Canta.baja]).
 */
internal val NOCHE = Color(0xFF06050B)
internal fun blanco(a: Float): Color = Color.White.copy(alpha = a)
/** Con la que se va y vuelve la barra (y todo lo de debajo) al cantar. */
internal val TELON = CubicBezierEasing(.3f, 0f, .1f, 1f)

/** La piel del Karaoke: siempre de noche (también con el modo claro) y con los colores de la canción del escenario. */
@Composable
internal fun pielCanta(sk: Skin, tono: Float = Canta.tono, segundo: Float = Canta.segundo): Skin {
    val h by animateFloatAsState(tono, tween(500), label = "kh"); val d2 by animateFloatAsState(segundo, tween(500), label = "kd")
    return remember(h, d2, sk.round, sk.tk, sk.titles, sk.b) { pielDe(sk, h, d2) }
}
internal fun pielDe(sk: Skin, h: Float, d2: Float): Skin = Skin(Pal(((h % 360f) + 360f) % 360f, 1f, 1f, false, d2), sk.round, sk.tk, sk.titles, sk.b)

/** La letra de lo que se dibuja en el escenario: la gigante, con la misma que los títulos; «texto», la de leer. */
internal fun letraDe(ctx: Context, titulos: String): Typeface? = try { ResourcesCompat.getFont(ctx, when (titulos) { "limpia" -> R.font.figtree_800; "retro" -> R.font.plexmono_600; "texto" -> R.font.figtree_600; else -> R.font.unbounded_900 }) } catch (t: Throwable) { null }

/** Los colores de una canción: los de su portada (si aún no se saben, su tono y, en cuanto llegan, los de verdad). */
@Composable
internal fun coloresDe(t: Track?): Pair<Float, Float> {
    val v = VizCtl.ver
    return remember(t?.id, v) { coloresYa(t) }
}
internal fun coloresYa(t: Track?): Pair<Float, Float> {
    if (t == null) return 285f to -45f
    val h0 = t.coverHue ?: Momento.phHue(t).toDouble(); val q = Estilos.coverHD(t, h0); return (q?.first ?: h0).toFloat() to (q?.second ?: -45.0).toFloat()
}

@Composable
fun CantaScreen() {
    val base = rememberSkin()
    remember { Canta.entra(); 0 }
    DisposableEffect(Unit) { onDispose { Canta.fuera() } }
    // (con dos columnas, el escenario va en la suya, como un cuadro a oscuras, y se canta en la ventana)
    if (Dos.on) Box(Modifier.fillMaxSize().padding(10.dp).clip(base.r(26f)).background(NOCHE)) { BoxWithConstraints(Modifier.fillMaxSize()) { Apartado(base, maxWidth.value, maxHeight.value, 0f, 0f, true) } }
    else BoxWithConstraints(Modifier.fillMaxSize()) { Apartado(base, maxWidth.value, UiState.hostLleno + Bar.alto("karaoke"), Nativo.topInset().toFloat(), Bar.inset.toFloat(), false) }
}

/** [w] × [h]: lo que se usa (sin la barra de estado, [arriba], ni la de gestos, [abajo]); [panel]: en su columna, sin barra debajo. */
@Composable
private fun Apartado(base: Skin, w: Float, h: Float, arriba: Float, abajo: Float, panel: Boolean) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val cs = rememberCoroutineScope(); val fm = LocalFocusManager.current; val lv = remember { Mov.nivel() }
    val sk = pielCanta(base); val fija = remember(Canta.tono, Canta.segundo, base.round, base.tk, base.titles, base.b) { pielDe(base, Canta.tono, Canta.segundo) }
    val f = remember(d, base.titles) { Funcion(d, letraDe(ctx, base.titles), letraDe(ctx, "texto")) }; f.tk = min(1.25f, base.tk)
    val pl = remember(w, h) { Planta(w, h, false) }; val lista = rememberLazyListState()
    // la canción del escenario, con sus colores
    val id = Canta.id; val t = remember(id) { Lib.byId(id) }; val col = coloresDe(t)
    remember(f, id, col) { f.cancion(t, col.first, col.second, Canta.lado); Canta.pinta(col.first, col.second); 0 }
    LaunchedEffect(id) { Canta.soloTitulo(id); delay(260); Canta.buscaLetra(id) }
    LaunchedEffect(Bar.track?.id) { Canta.suena(Bar.track?.id ?: "") }
    // cantando aquí mismo: primero Nova le quita la voz (se sigue eligiendo, con el botón llenándose) y en cuanto puede empieza;
    // una vez en escena (sonando, o porque falta algo por bajar) ya no se vuelve atrás
    val k = Karaoke; val abierta = !panel && Canta.aqui(); val enEscena = remember(abierta) { booleanArrayOf(false) }
    val prepara = abierta && !enEscena[0] && (k.estado.isEmpty() || k.estado == "separando") && !k.sonando && !k.acabado && k.maxPos <= 0.0; val actua = abierta && !prepara; if (actua) enEscena[0] = true
    if (abierta) EnEscena()
    val canta by rememberUpdatedState(actua)
    LaunchedEffect(prepara) { if (prepara) Mascota.pide { it.pon(Cara.CONCENTRADA, 2.4f); it.haz(Gesto.ESCUCHA) } }
    LaunchedEffect(actua) {
        if (actua) launch { lista.animateScrollToItem(0) }
        if (!panel) animate(Canta.baja, if (actua) 1f else 0f, animationSpec = tween(if (lv == 0) 0 else 500, easing = TELON)) { v, _ -> Canta.baja = v }
    }
    val otra = remember { intArrayOf(Canta.otraVez) }
    LaunchedEffect(Canta.otraVez) { if (Canta.otraVez != otra[0]) { otra[0] = Canta.otraVez; if (!abierta) lista.animateScrollToItem(0) } }
    val marca = remember { intArrayOf(Canta.alMarcador) }
    LaunchedEffect(Canta.alMarcador) { if (Canta.alMarcador != marca[0]) { marca[0] = Canta.alMarcador; delay(420); val n = lista.layoutInfo.totalItemsCount - 2 - (Canta.libro?.tomas?.size ?: 0); if (n > 0) lista.animateScrollToItem(n, -((arriba + 60) * d).roundToInt()) } }
    // lo que se ha subido la lista (el escenario sube con ella)
    val alto1 = (52 + pl.S) * d
    fun subida(): Float = if (lista.firstVisibleItemIndex > 0) 1e6f else lista.firstVisibleItemScrollOffset.toFloat()
    fun seVe(): Boolean = canta || subida() < alto1 + arriba * d
    // de una en una, por los lados
    fun cambia(de: Int, i: String = "") { fm.clearFocus(); f.tocado = SystemClock.uptimeMillis(); if (abierta) Ventanas.close("karaoke"); if (i.isEmpty()) Canta.mueve(de) else Canta.pon(i, de) }
    fun pulsa() { if (abierta) return; fm.clearFocus(); f.tocado = SystemClock.uptimeMillis(); Canta.canta() }
    val vuelo = remember { mutableStateOf<VueloPortada?>(null) }
    fun trae(i: String, r: FloatArray?) { // (la portada tocada vuela hasta el disco del escenario)
        fm.clearFocus(); f.tocado = SystemClock.uptimeMillis(); cs.launch { lista.animateScrollToItem(0) }
        if (i == Canta.id) return
        if (lv == 0 || r == null) { cambia(1, i); return }
        vuelo.value = VueloPortada(i, r[0] + r[2] / 2, r[1] + r[2] / 2, r[2], w / 2 * d, (arriba + pl.y0) * d)
    }
    val llega = remember { Animatable(if (lv == 0) 9f else 0f) }; LaunchedEffect(Unit) { if (lv > 0) llega.animateTo(1.5f, tween(1500, easing = LinearEasing)) }
    fun Modifier.llega(at: Float) = graphicsLayer { val u = CURVA.transform(((llega.value - at) / .6f).coerceIn(0f, 1f)); alpha = u; translationY = (1 - u) * 26 * density }
    val ida = animateFloatAsState(if (actua) 1f else 0f, tween(if (lv == 0) 0 else 450, easing = TELON), label = "ida"); val apaga = animateFloatAsState(if (actua) 0f else 1f, tween(if (lv == 0) 0 else 320), label = "apaga")

    val barra = if (panel) 0f else Bar.alto("karaoke"); val foco = remember { FocusRequester() }; val teclado = UiState.teclado
    Box(Modifier.fillMaxSize().drawWithContent { val y = if (panel || teclado) size.height else min(size.height, (arriba + h - barra + Canta.baja * 1.1f * (barra + abajo)) * density); clipRect(bottom = y) { this@drawWithContent.drawContent() } }) {
        Spacer(Modifier.fillMaxSize().background(NOCHE))
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).graphicsLayer { translationY = -min(subida(), size.height) }) {
            Tablado(f.e, sk, pl, arriba, abajo, visible = { !Tapa.on && seVe() && f.viva() }, novaViva = { !Tapa.on && seVe() }, cadaCuadro = { dt -> f.cuadro(dt, canta) }) { f.pinta(it) }
        }
        val l = Canta.libro
        if (l != null && l.fichas.isEmpty()) Vacio(sk, (arriba + 52 + pl.S).dp)
        else LazyColumn(Modifier.fillMaxSize().padding(bottom = if (panel || teclado) 0.dp else (barra + abajo).dp).graphicsLayer { alpha = apaga.value; translationY = ida.value * 40 * density }.spot("canta-lista"), lista, PaddingValues(bottom = 28.dp), userScrollEnabled = !actua, horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "arriba") {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().pointerInput(Unit) {
                        var x = 0f; detectHorizontalDragGestures(onDragStart = { x = 0f; f.tocado = SystemClock.uptimeMillis() }, onDragEnd = { if (abs(x) > 44 * density) { Toque.tick(); cambia(if (x < 0) 1 else -1) } }) { c, dx -> c.consume(); x += dx }
                    }) {
                        Spacer(Modifier.fillMaxWidth().height((arriba + 52 + pl.S).dp).spot("canta-escenario").pointerInput(pl) {
                            detectTapGestures { o -> f.tocado = SystemClock.uptimeMillis(); fm.clearFocus(); val r = pl.r; val x = (o.x / density - w / 2) / r; val y = (arriba + pl.y0 - pl.nn * .1967f - o.y / density) / r; if (hypot(x, y) < 1.3f) Mascota.toque(x, y) }
                        })
                        Cartel(sk, id, t, Modifier.llega(.55f)) { cambia(it) }
                    }
                    Como(sk, h, Modifier.llega(.63f)); Cantar(sk, prepara, Modifier.llega(.71f)) { pulsa() }
                }
            }
            abajo(fija, l, lista, foco, Modifier.llega(.8f), { a, b -> trae(a, b) }) { cs.launch { lista.animateScrollToItem(0) } }
        }
        Cabeza(sk, if (actua) t?.title ?: "Karaoke" else "Karaoke", arriba, { if (canta) 0f else min(1f, subida() / (40 * d)) }) {
            if (!actua) {
                Canta.fiesta.quien?.let { Turno(sk, it) }
                Redondo(Dib.BUSCAR, "Buscar una canción para cantar", Color(0xFFF7F2FF), "canta-buscar") { cs.launch { lista.animateScrollToItem(1, -((arriba + 60) * d).roundToInt()); try { foco.requestFocus() } catch (ignored: Throwable) { } } }
            } else DeCantar(f)
        }
        if (!panel) { Actuando(f, sk, pl, arriba, abajo, actua); HojaOpciones(sk); HojaDetalles(sk) }
        vuelo.value?.let { v -> PortadaVolando(v, sk, { cambia(1, v.id) }) { if (vuelo.value === v) vuelo.value = null } }
        if (Ventanas.stack.all { it == "imp" }) ToastHost(sk, Modifier.align(Alignment.BottomCenter).padding(bottom = (barra + abajo + 12).dp))
    }
}

// ================================================================ arriba
/** El título y, a la derecha, lo que toque; el fondo aparece al subir la lista ([s], de 0 a 1). */
@Composable
internal fun Cabeza(sk: Skin, titulo: String, arriba: Float, s: () -> Float, derecha: @Composable RowScope.() -> Unit) {
    val p = sk.pal
    Box(Modifier.fillMaxWidth().height((arriba + 66).dp).drawBehind { val x = s(); if (x > 0f) drawRect(Brush.verticalGradient(0f to NOCHE, .7f to NOCHE, 1f to Color.Transparent), alpha = x) }) {
        Row(Modifier.padding(top = arriba.dp).fillMaxWidth().height(52.dp).padding(start = 20.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            // (el que había se apaga y entra el nuevo)
            var ve by remember { mutableStateOf(titulo) }; val al = remember { Animatable(1f) }
            LaunchedEffect(titulo) { if (titulo != ve) { if (Mov.nivel() > 0) al.animateTo(0f, tween(150)); ve = titulo; al.animateTo(1f, tween(if (Mov.nivel() == 0) 0 else 260)) } }
            T(ve, 25f * sk.tk, p.fg, Modifier.weight(1f).graphicsLayer { alpha = al.value }.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.1f, ls = -.045f, maxLines = 1, brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .1f to p.fg, .6f to p.accent, 1f to p.accent2) })
            derecha()
        }
    }
}
/** Cantando, a la derecha del título: cómo se canta (menos al acabar, o si aún falta algo) y dejarlo. */
@Composable
internal fun DeCantar(f: Funcion) {
    val k = Karaoke
    if ((!k.acabado || k.practica) && k.estado != "modelo" && k.estado != "error") Redondo(Dib.AJUSTES, "Cómo se canta", Color(0xFFF7F2FF), "kar-opciones") { k.opciones = true }
    Redondo(Dib.QUITA, "Dejar de cantar", Color(0xFFF7F2FF), "kar-cerrar") { Canta.cierra() }
}
@Composable
internal fun Redondo(dib: Dibujo, dice: String, color: Color, sitio: String, tam: Float = 22f, toca: () -> Unit) =
    Box(Modifier.size(44.dp).spot(sitio).semantics { contentDescription = dice; role = Role.Button }.press(.86f, feel = true, onClick = toca), contentAlignment = Alignment.Center) { Dibuja(dib, tam, color) }

/** A quién le toca en la fiesta. */
@Composable
private fun Turno(sk: Skin, q: Fiesta.Persona) {
    val e = remember(q.n, q.c) { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(e) { e.animateTo(1f, tween(320, easing = CURVA)) }
    Row(Modifier.padding(end = 4.dp).graphicsLayer { val x = e.value; alpha = x; scaleX = .7f + .3f * x; scaleY = scaleX }.spot("canta-turno").height(32.dp).background(blanco(.1f), CircleShape).padding(start = 9.dp, end = 13.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Gota(q.c, 18f); T(q.n, 14f * sk.tk, sk.pal.fg, weight = FontWeight.Bold, maxLines = 1)
    }
}

// ================================================================ la canción del escenario
@Composable
private fun Cartel(sk: Skin, id: String, t: Track?, modifier: Modifier, mueve: (Int) -> Unit) {
    val p = sk.pal; val lado = Canta.lado; val lv = Mov.nivel()
    val x = remember(id) { Animatable(if (lado != 0 && lv > 0) 1f else 0f) }; LaunchedEffect(x) { if (x.value > 0f) x.animateTo(0f, tween(Mov.ms(lv, 340), easing = CURVA)) }
    val desliza = Modifier.graphicsLayer { val v = x.value; translationX = lado * 26 * v * density; alpha = 1f - v }
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp).height(64.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Vecina(sk, -1, desliza) { mueve(-1) }
        Column(Modifier.weight(1f).then(desliza).spot("canta-cartel"), horizontalAlignment = Alignment.CenterHorizontally) {
            T(t?.title ?: "", 20f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.045f, maxLines = 1, align = TextAlign.Center)
            T(Canta.cartel(), 14.5f * sk.tk, p.accent, weight = FontWeight.SemiBold, lh = 1.35f, maxLines = 1, align = TextAlign.Center)
        }
        Vecina(sk, 1, desliza) { mueve(1) }
    }
}
@Composable
private fun Vecina(sk: Skin, d: Int, desliza: Modifier, toca: () -> Unit) {
    val i = Canta.vecina(d); val t = remember(i) { Lib.byId(i) }; val c = remember(i) { Inicio.cover(t) }
    if (t == null) { Spacer(Modifier.size(46.dp)); return }
    Box(Modifier.size(46.dp).spot(if (d < 0) "canta-antes" else "canta-despues").semantics { contentDescription = (if (d < 0) "La canción anterior: " else "La canción siguiente: ") + t.title; role = Role.Button }.press(.88f, feel = true, onClick = toca)) {
        HCover(c, sk, Modifier.fillMaxSize().then(desliza).graphicsLayer { alpha = .72f }.clip(sk.r(11f)), 18f)
    }
}

// ================================================================ cómo se canta
@Composable
private fun Como(sk: Skin, h: Float, modifier: Modifier) {
    val k = Karaoke; val alto = if (Uso.big) 74f else (h * .086f).coerceIn(58f, 68f)
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Opcion(sk, "canta-nota", "Con nota", Dib.ESTRELLA, alto, k.nota) { k.pickNota(!k.nota) }
        Opcion(sk, "canta-nivel", k.nivelNombre(k.nivel), Dib.NIVEL, alto, null, k.nivel) { k.pickNivel((k.nivel + 1) % 3) }
        Opcion(sk, "canta-graba", "Grabarme", Dib.GRABA, alto, k.grabar) { val on = !k.grabar; k.pickGrabar(on); if (on) Nativo.toast("Al acabar te guardo la canción con tu voz") }
        Opcion(sk, "canta-guia", "Voz guía", Dib.CASCOS, alto, k.guia != "no") { val on = k.guia == "no"; k.pickGuia(if (on) "poco" else "no"); Nativo.toast(if (on) "Se oye bajito al cantante" else "Voz guía apagada") }
    }
}
private val BARRAS = arrayOf("M6 18v-4", "M12 18V10", "M18 18V5")
@Composable
internal fun RowScope.Opcion(sk: Skin, sitio: String, nombre: String, dib: Dibujo, alto: Float, puesta: Boolean?, nivel: Int = -1, toca: () -> Unit) {
    val p = sk.pal; val on = puesta == true; val cs = rememberCoroutineScope(); val g = remember { Animatable(1f) }
    val x = animateFloatAsState(if (on) 1f else 0f, tween(if (Mov.nivel() == 0) 0 else 250), label = "puesta"); val color = if (on) p.accent else p.fg
    Column(Modifier.weight(1f).height(alto.dp).spot(sitio).semantics { contentDescription = nombre + (if (puesta == null) "" else if (on) ", encendido" else ", apagado"); role = Role.Button; if (puesta != null) selected = on }
        .press(feel = true) { toca(); if (Mov.nivel() > 0) cs.launch { g.snapTo(0f); g.animateTo(1f, tween(380)) } }
        .clip(sk.r(18f)).drawBehind { drawRect(blanco(.06f * (1 - x.value))); if (x.value > 0f) drawRect(p.accent, alpha = .2f * x.value) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
        // (el dibujo da un saltito al tocarlo)
        Box(Modifier.size(24.dp).graphicsLayer { val u = g.value; if (u < 1f) { val a = min(1f, u / .5f); val b = ((u - .5f) / .5f).coerceIn(0f, 1f); val e = if (u < .5f) .7f + .48f * a else 1.18f - .18f * b; scaleX = e; scaleY = e; rotationZ = if (u < .5f) -14 + 20 * a else 6 * (1 - b) } }) {
            if (nivel < 0) Dibuja(dib, 24f, color) else for (i in 0..2) { val a = animateFloatAsState(if (i <= nivel) 1f else .3f, tween(250), label = "barra"); Ico(BARRAS[i], 24f, p.fg, Modifier.graphicsLayer { alpha = a.value }) }
        }
        T(nombre, 13.5f * min(sk.tk, 1.15f), color, weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1, align = TextAlign.Center)
    }
}

// ================================================================ «Cantar»
@Composable
private fun Cantar(sk: Skin, prepara: Boolean, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val k = animateFloatAsState(if (prepara) 1f else 0f, tween(if (lv == 0) 0 else 260), label = "prepara")
    val lleno = animateFloatAsState(if (prepara) Karaoke.paraEmpezar else 0f, if (prepara) tween(700, easing = LinearEasing) else tween(0), label = "lleno")
    // (de vez en cuando le cruza un brillo; entre uno y otro, nada se vuelve a dibujar)
    val brillo = remember { Animatable(0f) }; LaunchedEffect(prepara, lv) { brillo.snapTo(0f); if (!prepara && lv > 1) while (true) { delay(3000); brillo.animateTo(1f, tween(1150, easing = CubicBezierEasing(.42f, 0f, .58f, 1f))); brillo.snapTo(0f); delay(500) } }
    val pc = (Karaoke.paraEmpezar * 100).roundToInt().coerceIn(0, 100); val dice = if (prepara) "${Nova.name()} le quita la voz, $pc %" else "Cantar"
    Box(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp).height(60.dp).spot("canta-cantar").semantics { contentDescription = dice; role = Role.Button }.press(.97f, enabled = !prepara, feel = true, onClick = toca).clip(CircleShape).drawBehind {
        val x = k.value; val g = cssLinear(100f, size, 0f to p.accent, 1f to p.accent2)
        if (x < 1f) drawRect(g, alpha = 1f - x)
        if (x > 0f) { drawRect(blanco(.12f), alpha = x); val w = size.width * lleno.value; if (w > 1f) clipRect(right = w) { drawRoundRect(g, cornerRadius = CornerRadius(size.height / 2), alpha = .55f * x) } }
        val b = brillo.value; if (b > 0f && b < 1f) { val an = size.width * .4f; val x0 = an * (-1.2f + 4.5f * b); drawRect(Brush.linearGradient(0f to Color.Transparent, .5f to blanco(.5f), 1f to Color.Transparent, start = Offset(x0, 0f), end = Offset(x0 + an, size.height * .35f)), Offset(x0, 0f), Size(an, size.height)) }
    }, contentAlignment = Alignment.Center) {
        Row(Modifier.graphicsLayer { alpha = 1f - k.value; translationY = -k.value * 14 * density }, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Dibuja(Dib.CANTA, 25f, p.onAccent); T("Cantar", 20f * sk.tk, p.onAccent, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1)
        }
        if (prepara) T(dice, 17f * min(sk.tk, 1.15f), p.fg, Modifier.graphicsLayer { alpha = k.value; translationY = (1 - k.value) * 14 * density }.padding(horizontal = 14.dp), family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1, num = true)
    }
}

/** Sin canciones que cantar: cómo se empieza. */
@Composable
private fun Vacio(sk: Skin, arriba: androidx.compose.ui.unit.Dp) = Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = arriba), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    T("Trae tu música y a cantar", 21f * sk.tk, sk.pal.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.04f, align = TextAlign.Center)
    T("${Nova.name()} le quita la voz a cualquier canción de tu móvil y tú pones la tuya.", 15.5f * sk.tk, sk.pal.muted, align = TextAlign.Center)
    BotonDib("Ir a Música", Dib.MUSICA, sk, "canta-musica", Modifier.padding(top = 6.dp).widthIn(min = 210.dp), true) { Nativo.go("biblioteca") }
}

// ================================================================ la portada que vuela al escenario
/** Una portada tocada en la lista: de dónde sale (el centro, en píxeles de la ventana), lo que mide y a dónde va (en los del apartado). */
internal class VueloPortada(val id: String, val x0: Float, val y0: Float, val lado: Float, val x1: Float, val y1: Float)

@Composable
private fun PortadaVolando(v: VueloPortada, sk: Skin, llega: () -> Unit, fin: () -> Unit) {
    val d = LocalDensity.current.density; val aire = remember(v) { Animatable(0f) }; val curva = remember { CubicBezierEasing(.4f, 0f, .3f, 1f) }
    LaunchedEffect(v) { var ya = false; aire.animateTo(1f, tween(760, easing = LinearEasing)) { if (!ya && value > .737f) { ya = true; llega() } }; if (!ya) llega(); fin() }
    val t = remember(v) { Lib.byId(v.id) }; val foto = (UiState.covers["${v.id}|L"] ?: UiState.covers[v.id])?.asAndroidBitmap(); val h = t?.let { Momento.phHue(it).toFloat() } ?: 285f
    val m = remember { android.graphics.Matrix() }; val pt = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }; val rc = remember { android.graphics.RectF() }
    val sh = remember(foto, h, v) { val r = v.lado / 2
        if (foto != null) android.graphics.BitmapShader(foto, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { val k = 2 * r / min(foto.width, foto.height); setLocalMatrix(android.graphics.Matrix().apply { setScale(k, k); postTranslate(-foto.width * k / 2, -foto.height * k / 2) }) }
        else android.graphics.LinearGradient(-r, -r, r, r, hsl(h, .75f, .5f).toArgb(), hsl(h + 60f, .7f, .26f).toArgb(), android.graphics.Shader.TileMode.CLAMP) }
    val o = remember { floatArrayOf(0f, 0f) }
    Spacer(Modifier.fillMaxSize().dondeEmpieza(o).drawBehind {
        val u = curva.transform(aire.value); val r = v.lado / 2; val ix = v.x0 - o[0]; val iy = v.y0 - o[1]; val dx = v.x1 - ix; val dy = v.y1 - iy; val e: Float; val x: Float; val y: Float; val g: Float; val a: Float; val al: Float
        if (u < .6f) { val q = u / .6f; x = dx * .6f * q; y = (dy * .7f - 60 * d) * q; g = 200 * q; e = 1 + .25f * q; a = 0f; al = 1f }
        else { val q = min(1f, (u - .6f) / .36f); x = dx * (.6f + .4f * q); val y6 = dy * .7f - 60 * d; y = y6 + (dy - y6) * q; g = 200 + 160 * q; e = 1.25f + .25f * q; a = 67f * q * PI.toFloat() / 180f; al = if (u <= .96f) 1f else 1f - (u - .96f) / .04f }
        val px = ix + x; val py = iy + y; val w = sin(a) / (1100 * d)
        m.setValues(floatArrayOf(1f, -px * w, px, 0f, cos(a) - py * w, py, 0f, -w, 1f)); m.preScale(e, e); m.preRotate(g)
        // (sale con sus esquinas de siempre y llega redonda, como el disco)
        val esq = r * (.4f * sk.round + (1 - .4f * sk.round) * u)
        drawIntoCanvas { l -> val c = l.nativeCanvas; c.save(); c.concat(m); pt.shader = sh; pt.alpha = (al * 255).roundToInt().coerceIn(0, 255); rc.set(-r, -r, r, r); c.drawRoundRect(rc, esq, esq, pt); pt.shader = null; c.restore() }
    })
}

// ================================================================ en su ventana
/**
 * 9.0 · El Karaoke en su ventana: cuando se canta desde otro sitio de la app (el reproductor, el menú de una canción), con dos
 * columnas o con el móvil tumbado, que ahí el escenario va a la izquierda y la letra, a la derecha. La función es la misma que
 * en su apartado ([CantaScreen]); los colores, los de la canción que se canta.
 */
@Composable
internal fun CantaVentana(base: Skin) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val k = Karaoke; val lv = remember { Mov.nivel() }
    val t = remember(k.id) { Lib.byId(k.id) }; val col = coloresDe(t); val sk = pielCanta(base, col.first, col.second)
    val f = remember(d, base.titles) { Funcion(d, letraDe(ctx, base.titles), letraDe(ctx, "texto")).also { it.e.m = 1f } }; f.tk = min(1.25f, base.tk)
    remember(f, t, col) { f.cancion(t, col.first, col.second, 0); 0 }
    val ve = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(Unit) { ve.animateTo(1f, tween(Mov.ms(lv, 300), easing = CURVA)) }
    EnEscena()
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = ve.value }.background(NOCHE).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Karaoke" }) {
        val arriba = Nativo.topInset().toFloat(); val abajo = Bar.inset.toFloat(); val l = Dos.cutL; val r = Dos.cutR
        val w = maxWidth.value - l - r; val h = maxHeight.value - arriba - abajo; val pl = remember(w, h) { Planta(w, h) }
        Box(Modifier.offset(x = l.dp).width(w.dp).fillMaxHeight()) {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) { Tablado(f.e, sk, pl, arriba, abajo, lados = max(l, r), cadaCuadro = { f.cuadro(it, true) }) { f.pinta(it) } }
            Cabeza(sk, t?.title ?: "Karaoke", arriba, { 0f }) { DeCantar(f) }
            Actuando(f, sk, pl, arriba, abajo, true)
        }
        HojaOpciones(sk); HojaDetalles(sk)
    }
}
