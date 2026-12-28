package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 9.0 beta 5 · «Ahora suena», el reproductor. Cabe todo sin deslizar ([Encaja]): la portada se queda con lo que sobra y, debajo, cómo se llama, por
 * dónde va, los mandos, cuatro botones y, asomando por abajo, la que viene después: tocándola (o subiéndola con el dedo) sale la cola entera.
 */

// ================================================================ cómo se abre y se cierra
/**
 * 6.2 · Cómo se mueve el reproductor (como en la web hasta la 5.3): sale de la barra de abajo y vuelve a ella, con la
 * portada volando entre la pequeña de la barra y la grande, y lo de dentro apareciendo detrás; se sube desde la barra y
 * se baja con el dedo, y al soltarlo termina más deprisa cuanto más rápido iba el dedo.
 */
internal object NpMove {
    /** Lo que baja cuando está cerrado (hasta el borde de arriba de la barra), en px. */
    var travel = 0f
    /** Abierto con el dedo desde la barra: no se anima solo hasta soltarlo. */
    var dragging = false
    /** Lo que dura el cierre que viene (tras un tirón), en ms. */
    var flingMs: Int? = null
    /** Dónde está la ventana del reproductor (px de la ventana) y la portada grande dentro de él (px, sin moverse). */
    var rootX = 0f; var rootY = 0f
    var art: android.graphics.RectF? = null
    var artOk by mutableStateOf(false)
    fun travelOr(h: Float = 0f): Float = if (travel > 1f) travel else if (Bar.topWin > 1f) Bar.topWin else if (h > 1f) h else 1600f
    /** Lo que tarda en ir de [from] a [to]: con un tirón (v en px/ms), entre 120 y 300 ms; si no, según lo que falta. */
    fun ms(to: Float, from: Float, v: Float?): Int =
        if (v != null && v != 0f) (abs(to - from) * travelOr() / max(0.9f, abs(v))).roundToInt().coerceIn(120, 300)
        else max(140, (320 * abs(to - from)).roundToInt())
    /** El dedo empieza a subir la barra: el reproductor se pone justo encima de ella, cerrado. */
    fun startDrag(): Boolean {
        if (!Player.has() || Nativo.lite()) return false
        if (Previa.manda()) { Ventanas.open("mezcladj"); return false }
        dragging = true
        Toque.tick()
        Ventanas.open("np")
        return true
    }
    fun dragBy(scope: CoroutineScope, dy: Float) {
        scope.launch { Ventanas.npP.snapTo((Ventanas.npP.value - dy / travelOr()).coerceIn(0f, 1f)) }
    }
    /** Al soltar la barra (v: lo rápido que iba el dedo, en dp/ms; hacia arriba es negativo): se abre o se vuelve. */
    fun release(scope: CoroutineScope, v: Float, dens: Float) {
        val p = Ventanas.npP.value
        if ((p > 0.3f && v < 0.3f) || v < -0.45f) scope.launch {
            try { Ventanas.npP.animateTo(1f, tween(ms(1f, p, v * dens), easing = SALIDA)) } finally { dragging = false }
        } else { dragging = false; flingMs = ms(0f, p, v * dens); Ventanas.close("np") }
    }
}

/**
 * El dedo dentro del reproductor. Lo que se desliza dentro se queda con él antes que nadie; con lo que sobra, hacia abajo baja el reproductor
 * entero (al soltarlo se cierra o vuelve, según dónde esté y lo rápido que iba) y hacia arriba asoma la cola, que a los 56 dp se abre.
 */
private class Tiron(private val cs: CoroutineScope, private val dens: Float, private val quieto: Boolean) : NestedScrollConnection {
    private var on = false; private var at = 1f; private var ya = false
    /** Lo que se ha subido la cola con el dedo, en px. */
    val sube = Animatable(0f); private var alto = 0f
    private fun mueve(dy: Float) {
        if (!on) { on = true; at = Ventanas.npP.value; Tapa.fuera() }
        at = (at - dy / NpMove.travelOr()).coerceIn(0f, 1f); val a = at; cs.launch { Ventanas.npP.snapTo(a) }
    }
    private fun tira(dy: Float) {
        if (ya) return
        alto = max(0f, alto - dy); if (alto > 56 * dens) { ya = true; abreCola() } else { val a = alto; cs.launch { sube.snapTo(a) } }
    }
    private fun abreCola() { alto = 0f; Toque.tick(); Ventanas.open("cola"); cs.launch { sube.animateTo(0f, tween(260, easing = CURVA)) } }
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (on) { mueve(available.y); return Offset(0f, available.y) }
        if (alto > 0f && available.y > 0f) { tira(available.y); return Offset(0f, available.y) }
        return Offset.Zero
    }
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y < -.5f) { tira(available.y); return Offset(0f, available.y) }
        if (quieto || available.y <= .5f || Nativo.lite() || Uso.abajo != "cerrar") return Offset.Zero
        mueve(available.y); return Offset(0f, available.y)
    }
    override suspend fun onPreFling(available: Velocity): Velocity {
        val v = available.y / dens / 1000f
        if (on) { on = false; suelta(cs, at, v, dens); return available }
        if (!ya && alto > 10 * dens && v < -.5f) abreCola() else if (alto > 0f) { alto = 0f; cs.launch { sube.animateTo(0f, spring(.7f, 420f)) } }
        ya = false; return Velocity.Zero
    }
}
/** Se suelta a medio bajar: se cierra o vuelve arriba. */
private fun suelta(cs: CoroutineScope, en: Float, v: Float, dens: Float) {
    if ((en < 0.7f && v > -0.3f) || v > 0.5f) { NpMove.flingMs = NpMove.ms(0f, en, v * dens); Ventanas.npOpen = false }
    else cs.launch { Ventanas.npP.animateTo(1f, tween(NpMove.ms(1f, en, v * dens), easing = SALIDA)) }
}

// ================================================================ dónde va cada cosa
/** El sitio de la portada: cuadrada; entero, para la letra o el visualizador; el de un vídeo; de lado a lado hasta arriba del todo; o ninguno (va al lado del título). */
private enum class Hueco9 { CUADRADA, ENTERO, VIDEO, SANGRE, NINGUNO }

/**
 * Una cosa debajo de otra: lo de [arriba], el sitio de la portada, que se queda con lo que sobra ([Encaje]), y lo de [abajo]. Si con la portada
 * pequeña aún no cabe (un móvil bajito, la letra grande), se desliza. Con [lista], lo último sigue hacia abajo: solo cuenta lo que asoma.
 * En [cuadro], lo segundo, si lo hay, es lo que va por detrás de lado a lado.
 */
@Composable
private fun Encaja(como: Hueco9, lista: Boolean, docked: Boolean, corto: Boolean, techo: Float, suelo: Float, modifier: Modifier, arriba: @Composable () -> Unit, cuadro: @Composable () -> Unit, abajo: @Composable () -> Unit) =
    Layout(listOf(arriba, cuadro, abajo), modifier) { (a, c, b), k ->
        val lado = 20.dp.roundToPx(); val ancho = k.maxWidth; val w = ancho - 2 * lado; val ve = k.minHeight; val uno = Constraints.fixedWidth(w)
        val alto = a.map { it.measure(uno) }; val bajo = b.map { it.measure(uno) }; val t = techo.dp.roundToPx(); val arr = t + alto.sumOf { it.height }; val fin = if (lista) suelo.dp.roundToPx() else 0
        val sigue = if (lista) max(0, bajo.last().height - 128.dp.roundToPx()) else 0; val solapa = if (como == Hueco9.SANGRE) (ancho * .1f).roundToInt() else 0; val base = 10.dp.roundToPx()
        val (mn, mx) = when (como) {
            Hueco9.CUADRADA -> min(w, 180.dp.roundToPx()) to if (docked) min(w, (ve * .46f).roundToInt()) else w
            Hueco9.ENTERO -> min(w, (if (corto) 180 else 240).dp.roundToPx()) to if (docked) (w * 1.2f).roundToInt() else 1 shl 20
            Hueco9.VIDEO -> w * 9 / 16 to w * 9 / 16
            Hueco9.SANGRE -> 180.dp.roundToPx() to max(180.dp.roundToPx(), (ancho * 1.25f).roundToInt() - arr - base - solapa)
            Hueco9.NINGUNO -> 0 to 0
        }
        val hay = como != Hueco9.NINGUNO; val e = Encaje.reparte(ve, arr + fin + bajo.sumOf { it.height } - sigue, bajo.size + if (hay) 1 else 0, base, (if (lista) 16 else 24).dp.roundToPx(), mn, mx)
        // (con la lista debajo, lo que sobra es para ella: se ven más canciones)
        val aire = if (lista) 0 else e.aire
        val portada = c.getOrNull(0)?.takeIf { hay }?.measure(Constraints.fixed(w, e.arte)); val y0 = arr + aire + if (hay) e.hueco else 0
        val detras = c.getOrNull(1)?.measure(Constraints.fixed(ancho, y0 + e.arte + solapa)); val todo = y0 + e.arte + bajo.sumOf { it.height + e.hueco } + fin
        layout(ancho, max(ve, todo)) {
            detras?.place(0, 0, -1f); var y = t; for (q in alto) { q.place(lado, y); y += q.height }
            portada?.place(lado, y0); y = y0 + e.arte
            // (lo último, abajo del todo: si no es la lista, es lo que asoma de la cola)
            bajo.forEachIndexed { i, q -> y += e.hueco; if (i == bajo.lastIndex && !lista) y = max(y, ve - q.height); q.place(lado, y); y += q.height }
        }
    }

/** 6.2 beta 7 · El reproductor a la derecha, con dos columnas: el mismo, siempre abierto, sin «Cerrar» ni moverse. */
@Composable
internal fun NpDock(sk: Skin) = NpWindow(sk, docked = true)

@Composable
internal fun NpWindow(sk: Skin, docked: Boolean = false) {
    val p = sk.pal; val dens = LocalDensity.current.density; val scope = rememberCoroutineScope()
    val open = Ventanas.npOpen; val prog = Ventanas.npP; val lite = Nativo.lite()
    // abrir (desde la barra) y cerrar (hacia la barra): con su curva, o lo que diga el tirón del dedo
    LaunchedEffect(open) {
        if (docked) return@LaunchedEffect
        if (open) { if (!NpMove.dragging) { if (lite) prog.snapTo(1f) else prog.animateTo(1f, tween(NpMove.ms(1f, prog.value, null), easing = SALIDA)) } }
        else {
            val ms = NpMove.flingMs ?: NpMove.ms(0f, prog.value, null); NpMove.flingMs = null
            if (lite) prog.snapTo(0f) else prog.animateTo(0f, tween(ms, easing = SALIDA))
            Ventanas.gone("np")
        }
    }
    val t = Bar.track; val cur = Player.current(); val g = Ventanas.gen; Ver.mira(); val scroll = rememberScrollState()
    val modo = when { cur?.kind == "yt" -> 1; Ventanas.lyOn -> 2; Ventanas.vizOn -> 3; else -> 0 }
    val tiron = remember { Tiron(scope, dens, docked) }; val atTop by remember { derivedStateOf { scroll.value <= 2 } }
    val cola = Player.queue; val va = Player.qi
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { c ->
        if (docked) return@onGloballyPositioned
        val o = c.positionInWindow(); NpMove.rootX = o.x; NpMove.rootY = o.y
        val h = c.size.height.toFloat()
        NpMove.travel = if (Bar.topWin > 1f) (Bar.topWin - o.y).coerceIn(60f * dens, max(60f * dens, h - 40f * dens)) else h
    }) {
        val wDp = maxWidth.value; val hDp = maxHeight.value; val wPx = constraints.maxWidth.toFloat(); val techo = max(12f, Nativo.topInset()); val abajo = Bar.inset.toFloat()
        // 6.2 · el visualizador pequeño hace de barra (se elige en «⋮» › «Visualizador»)
        val ondas = MiniVisual.on() && !lite && modo != 1 && modo != 3
        // (en un móvil bajito, o con la letra muy grande, la portada va pequeña al lado del título; con la letra o el vídeo, el título en una línea: lo demás tiene que caber)
        val corto = hDp - techo - abajo < 641f + 110f * (min(sk.tk, 1.25f) - 1f) + (if (Uso.big) 26f else 0f) - (if (ondas) 0f else 18f)
        val dsn = if (modo != 0) "clasico" else if (corto || (docked && hDp < 640f)) "compacto" else Diseno.np
        // con dos columnas, y con el reproductor «Compacto», lo que viene va debajo, en una lista
        val conLista = docked || (Diseno.np == "compacto" && !corto)
        val siguen = remember(cola, va, g, conLista) { if (conLista) (va + 1 until min(cola.size, va + 11)).mapNotNull { i -> Lib.byId(cola[i])?.let { i to Player.uiTrack(it) } } else emptyList() }
        val como = when { modo == 1 -> Hueco9.VIDEO; modo > 1 -> Hueco9.ENTERO; dsn == "compacto" -> Hueco9.NINGUNO; dsn == "sangre" -> Hueco9.SANGRE; else -> Hueco9.CUADRADA }
        // la portada vuela si se ve la portada (no la letra, el visualizador ni un vídeo) y todo está arriba; el disco no vuela
        val ghost = !docked && modo == 0 && dsn != "vinilo" && !lite && atTop && Bar.coverWin != null && NpMove.artOk
        val sitios = remember { arrayOfNulls<LayoutCoordinates>(2) }
        /** Dónde está la portada dentro de la columna (en un sitio que no es cuadrado, en medio). */
        fun mide() {
            if (docked) return
            val col = sitios[0]; val art = sitios[1]; if (col == null || art == null || !col.isAttached || !art.isAttached) return
            val rel = col.localPositionOf(art, Offset.Zero); var w = art.size.width.toFloat(); var h = art.size.height.toFloat(); var x = (wPx - col.size.width) / 2f + rel.x; var y = rel.y + scroll.value
            if (dsn != "sangre") { val l = min(w, h); x += (w - l) / 2; y += (h - l) / 2; w = l; h = l }
            NpMove.art = android.graphics.RectF(x, y, x + w, y + h); if (!NpMove.artOk) NpMove.artOk = true
        }
        Box(Modifier.fillMaxSize().graphicsLayer {
            if (docked) return@graphicsLayer
            val q = 1f - prog.value
            if (q > 0.0005f && Tapa.on) Tapa.fuera()
            translationY = q * NpMove.travelOr(size.height)
            if (q > 0.001f) { shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp); clip = true }
            // (al llegar abajo del todo se deja ver la barra: la portada que vuela es la que se queda)
            alpha = min(1f, prog.value / 0.08f)
        }) {
            NpBackdrop(sk, t, wDp, hDp, modo == 0)
            // 6.2 beta 6 · con «Animaciones: intensas», partículas y ondas también aquí
            Ambiente(p.accent, p.accent2)
            Box(Modifier.fillMaxSize().nestedScroll(tiron).pointerInput(Unit) {
                // (a los lados de la columna, en una pantalla ancha: hacia abajo se cierra igual, siguiendo al dedo)
                var baja = false; var v = 0f; var antes = 0L
                detectVerticalDragGestures(
                    onDragStart = { baja = !docked && scroll.value <= 2 && Uso.abajo == "cerrar"; v = 0f; antes = System.currentTimeMillis(); if (baja) Tapa.fuera() },
                    onDragEnd = { if (baja) { baja = false; suelta(scope, prog.value, v, dens) } },
                    onDragCancel = { if (baja) { baja = false; scope.launch { prog.animateTo(1f, tween(240, easing = SALIDA)) } } }
                ) { ch, dy ->
                    if (!baja) return@detectVerticalDragGestures
                    val now = System.currentTimeMillis(); val vv = dy / dens / max(1L, now - antes); v = if (v != 0f) v * .35f + vv * .65f else vv; antes = now
                    ch.consume(); scope.launch { prog.snapTo((prog.value - dy / NpMove.travelOr(size.height.toFloat())).coerceIn(0f, 1f)) }
                }
            }, contentAlignment = Alignment.TopCenter) {
                Encaja(como, siguen.isNotEmpty(), docked, corto, techo, max(20f, abajo), Modifier.widthIn(max = 460.dp).fillMaxWidth().fillMaxHeight()
                    .graphicsLayer { if (docked) return@graphicsLayer; val f = ((prog.value - 0.15f) / 0.85f).coerceIn(0f, 1f); if (f < 1f) { alpha = f; translationY = 26.dp.toPx() * (1f - f) } }
                    .onGloballyPositioned { sitios[0] = it; mide() }.verticalScroll(scroll),
                    arriba = { NpArriba(sk, t, docked, dsn == "sangre") },
                    cuadro = {
                        if (modo == 1) NpVideoSlot(sk, docked)
                        else if (como != Hueco9.NINGUNO) {
                            Box(Modifier.fillMaxSize().then(if (dsn == "sangre") Modifier else Modifier.onGloballyPositioned { sitios[1] = it; mide() }), contentAlignment = Alignment.Center) {
                                val lv = Mov.nivel(); val ms = Mov.ms(lv, 280)
                                AnimatedContent(modo, Modifier.fillMaxSize(), transitionSpec = { if (lv < 2) fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) else (fadeIn(tween(ms, ms / 4)) + scaleIn(tween(ms + ms / 4, easing = CURVA), .93f)) togetherWith (fadeOut(tween(ms / 2)) + scaleOut(tween(ms), .97f)) }, contentAlignment = Alignment.Center, label = "cuadro") { m ->
                                    when (m) {
                                        2 -> NpLyrics(sk, cur)
                                        3 -> NpViz(sk)
                                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (Diseno.np != "sangre") Box(Modifier.fillMaxHeight().aspectRatio(1f, true)) { NpArt(sk, t, ghost, if (Diseno.np == "vinilo") "vinilo" else "clasico") } }
                                    }
                                }
                            }
                            // de lado a lado y hasta arriba del todo, por detrás de lo demás; el título se pone encima de lo que se funde
                            if (dsn == "sangre") Box(Modifier.fillMaxSize().onGloballyPositioned { sitios[1] = it; mide() }) { NpArt(sk, t, ghost, "sangre") }
                        }
                    },
                    abajo = {
                        if (dsn == "compacto") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(Modifier.size(min(if (corto) 132f else 170f, (min(wDp, 460f) - 40f) * 0.4f).dp).onGloballyPositioned { sitios[1] = it; mide() }) { NpArt(sk, t, ghost, "compacto") }
                            NpNombres(sk, t, cur, true, Modifier.weight(1f))
                        } else NpNombres(sk, t, cur, false, justa = corto)
                        NpTiempo(sk, cur, ondas)
                        NpMandos(sk, cur)
                        NpLosetas(sk, cur)
                        if (siguen.isNotEmpty()) NpSigue(sk, siguen) else NpAsoma(sk, cur) { tiron.sube.value }
                    })
            }
        }
        // la portada que vuela (por encima de todo, fuera de lo que se mueve)
        if (ghost) NpGhost(sk, t, dsn)
    }
}

// ================================================================ arriba
/** Cerrar, Nova bailando con la canción y todo lo demás (⋮). */
@Composable
private fun NpArriba(sk: Skin, t: UiTrack?, docked: Boolean, encima: Boolean) {
    val p = sk.pal; val fondo = if (encima) Color(0x5C000000) else ink(.07f); val c = if (encima) Color.White else p.fg
    @Composable fun Bola(dib: Dibujo, dice: String, sitio: String, tam: Float, toca: () -> Unit) =
        Box(Modifier.size(44.dp).spot(sitio).semantics { contentDescription = dice; role = Role.Button }.press(.88f, feel = true, onClick = toca).padding(1.dp).background(fondo, CircleShape), contentAlignment = Alignment.Center) { Dibuja(dib, tam, c) }
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        // (6.2 beta 7 · a la derecha no se cierra: solo dice qué es)
        if (docked) Titular("Ahora suena", sk, Modifier.align(Alignment.CenterStart).padding(end = 100.dp), 20f)
        else Box(Modifier.align(Alignment.CenterStart)) { Bola(Dib.BAJA, "Cerrar", "np-close", 24f) { Ventanas.close("np") } }
        // (8.4 beta 11 · la mascota Nova, pequeña, en medio; con dos columnas, al lado del «⋮», que el título no la pise)
        if (Mascota.on()) Box((if (docked) Modifier.align(Alignment.CenterEnd).padding(end = 56.dp) else Modifier.align(Alignment.Center)).size(40.dp).spot("np-mascota"), contentAlignment = Alignment.Center) { NovaMascota(98.dp, Modifier.requiredSize(98.dp), toque = true) { Ventanas.npShown() } }
        if (t != null) Box(Modifier.align(Alignment.CenterEnd)) { Bola(Dib.MAS, "Más opciones", "np-more", 21f) { MenuCancion.open(t.id) } }
    }
}

/** El sitio del vídeo de YouTube en «Ahora suena» (16:9, con sus esquinas): el vídeo se pone ahí encima. */
@Composable
private fun NpVideoSlot(sk: Skin, docked: Boolean) {
    DisposableEffect(Unit) { onDispose { Tubo.slotAt(null) } }
    // (con una hoja encima, el vídeo va por debajo de todo y se ve por aquí: se cala lo que hay pintado)
    Box(Modifier.fillMaxSize().clip(sk.r(14f)).drawBehind { if (Tubo.debajo && !docked) drawRect(Color.Transparent, blendMode = BlendMode.Clear) else drawRect(Color.Black) }.onGloballyPositioned { c -> val q = c.localToWindow(Offset.Zero); Tubo.slotAt(android.graphics.RectF(q.x, q.y, q.x + c.size.width, q.y + c.size.height)) })
}

// ================================================================ cómo se llama
/** De dónde viene lo que suena. */
internal fun npDe(t: Track?): String = when {
    t == null -> ""
    t.kind == "radio" -> "Radio por internet, en directo"
    t.kind == "yt" -> "YouTube"
    t.net -> "Avance de 30 segundos"
    Player.source == "radio" -> "Órbita FM, modo radio"
    (Player.mixEndless as? Map<*, *>)?.get("like") != null -> (Player.mixEndless as? Map<*, *>)?.get("like").toString().let { id -> if (id == t.id) "Lo que viene se le parece" else Lib.byId(id)?.let { "Parecidas a «${it.title}»" } ?: "Canciones parecidas" }
    Montones.deDonde().isNotEmpty() -> Montones.deDonde()
    Player.source == "daily" -> "Tu mezcla del día"
    Player.source == "mix" -> Nova.mixName.orEmpty().let { if (it.isBlank()) "Una mezcla de ${Nova.name()}" else "Mezcla, $it" }
    Player.source == "recuerdo" -> if (Libreta.nombre.isNotEmpty()) "De tu memoria, ${Libreta.nombre}" else "De tu memoria"
    else -> "De tu música"
}
/** Quién la canta, con todas sus canciones (si está en tu música). */
internal fun abreArtista(id: String) { Musica.artistas().firstOrNull { id in it.ids }?.let { Montones.abre(it) } }

/** Cómo se llama y de quién es: al cambiar de canción, los de antes salen por el otro lado mientras entran los nuevos. Ocupa siempre lo mismo, para que la portada no salte ([justa]: solo una línea). */
@Composable
private fun NpNombres(sk: Skin, t: UiTrack?, cur: Track?, chica: Boolean, modifier: Modifier = Modifier, justa: Boolean = false) {
    val p = sk.pal; val e = entrante(t); val paso = Diseno.paso; val tk = min(sk.tk, 1.25f); val tam = (if (chica) 21f else 27f) * tk; val de = if (Uso.info("src") && !justa) npDe(cur) else ""; val red = cur?.net == true
    @Composable fun Titulos(x: UiTrack?, m: Modifier) = Column(m) {
        val titulo = x?.title ?: "Nada sonando"
        BoxWithConstraints { val una = tamQueCabe(titulo, letraTitular(sk), maxWidth.value, tam); T(titulo, if (una >= tam * .78f) una else tam * .78f, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.14f, ls = -.035f, maxLines = if (una >= tam * .78f || justa) 1 else if (chica) 3 else 2) }
        val quien = x?.artist?.ifBlank { "Sin artista" } ?: "Gira la ruleta o pídele algo a ${Nova.name()}"
        Row(Modifier.padding(top = 3.dp).then(if (x != null && !red) Modifier.semantics { role = Role.Button; contentDescription = "Todo lo de $quien" }.press(.98f) { abreArtista(x.id) } else Modifier), verticalAlignment = Alignment.CenterVertically) {
            T(quien, (if (chica) 15f else 16.5f) * tk, p.muted, Modifier.weight(1f, false), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1); if (x != null && !red) Dibuja(Dib.SIGUE, 15f, p.muted, Modifier.padding(start = 2.dp, top = 1.dp))
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (de.isNotEmpty()) T(de, 13.5f * tk, p.muted, Modifier.padding(bottom = 3.dp), weight = FontWeight.Medium, lh = 1.3f, maxLines = 1)
        Row(Modifier.fillMaxWidth().heightIn(min = ((if (justa) 1.3f else 2f) * tam * .78f * 1.14f + 25f * tk).dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).spot("np-titulo")) {
                if (e.anda) e.antes?.let { a -> Titulos(a, Modifier.matchParentSize().wrapContentHeight(Alignment.CenterVertically, unbounded = true).graphicsLayer { pasoFuera(e.k, 24.dp.toPx(), paso) }) }
                Titulos(t, Modifier.fillMaxWidth().graphicsLayer { pasoIn(e.k, 18.dp.toPx(), paso) })
            }
            if (t != null && !red) Box(Modifier.size(44.dp).spot("np-like").semantics { contentDescription = if (t.liked) "Quitar de favoritas" else "Favorita"; role = Role.Button; selected = t.liked }.press(.85f, feel = true) { Biblio.like(t.id) }, contentAlignment = Alignment.Center) { HeartIco(Dib.CORAZON, t.liked, t.id, 26f, if (p.light) p.accent else lerp(p.accent, Color.White, .3f), p.muted, 44f) }
        }
    }
}

// ================================================================ por dónde va
/** Cómo suena («MP3 a 320 kbps») y si es poco. */
internal fun calidadDe(t: Track?): Pair<String, Boolean> = when {
    t == null || t.demo -> "" to false
    t.net -> (if (t.kind == "radio") "" else if (t.kind == "yt") "" else "Avance de 30 segundos") to false
    else -> Biblio.quality(t)?.let { (if (it.tier == "lossless") "${t.codec} sin pérdida" else "${t.codec} a ${it.kbps}\u00A0kbps") to (it.tier == "baja") } ?: ("" to false)
}

/** La barra (o el visualizador, que hace de barra), los tiempos a los lados y, entre ellos, cómo suena y si va más deprisa o más despacio. */
@Composable
private fun NpTiempo(sk: Skin, cur: Track?, viz: Boolean) {
    val p = sk.pal; var drag by remember { mutableStateOf<Double?>(null) }; val dur = Bar.dur; val pos = drag ?: Bar.pos; val live = Bar.live; val k = if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f; val hay by androidx.compose.runtime.rememberUpdatedState(dur)
    Column(Modifier.fillMaxWidth()) {
        if (live) Directo(sk) else Box(Modifier.fillMaxWidth().height(if (viz) 50.dp else 32.dp).spot("np-seek").semantics { contentDescription = "Posición" }.pointerInput(viz) {
            val th = if (viz) 0f else 8.dp.toPx(); fun at(x: Float): Double = ((x - th) / max(1f, size.width - 2 * th)).coerceIn(0f, 1f) * hay
            detectTapGestures { o -> if (hay > 0) Player.seek(at(o.x)) }
        }.pointerInput(viz) {
            val th = if (viz) 0f else 8.dp.toPx(); fun at(x: Float): Double = ((x - th) / max(1f, size.width - 2 * th)).coerceIn(0f, 1f) * hay
            detectHorizontalDragGestures(onDragStart = { o -> if (hay > 0) drag = at(o.x) }, onDragEnd = { drag?.let { Player.seek(it) }; drag = null }, onDragCancel = { drag = null }) { ch, _ -> if (hay > 0) { drag = at(ch.position.x); ch.consume() } }
        }, contentAlignment = Alignment.Center) { if (viz) VisualSeek(sk, MiniVisual.style(), k, drag != null, Modifier.fillMaxWidth().height(46.dp)) else Range(sk, k, drag != null) }
        val calidad = if (Uso.info("qual")) calidadDe(cur).first else ""; val v = MenuCancion.speed; val tiempos = Uso.info("time"); val tam = 13.5f * min(sk.tk, 1.2f)
        if (tiempos || calidad.isNotEmpty() || v != 1f) Box(Modifier.fillMaxWidth().heightIn(min = 20.dp), contentAlignment = Alignment.Center) {
            if (tiempos) { T(reloj(pos), tam, if (drag != null) p.fg else p.muted, Modifier.align(Alignment.CenterStart), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1, num = true); T(if (live) "En directo" else if (dur > 0) reloj(dur) else "", tam, p.muted, Modifier.align(Alignment.CenterEnd), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1, num = true) }
            Row(Modifier.padding(horizontal = 58.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (calidad.isNotEmpty()) T(calidad, tam - .5f, p.muted, Modifier.weight(1f, false), lh = 1.3f, maxLines = 1)
                if (v != 1f && cur?.net != true) T(Cola.veces(v), tam, p.accent, Modifier.spot("np-velocidad").semantics { contentDescription = "Velocidad: ${Cola.veces(v)}"; role = Role.Button }.press(.9f, feel = true) { Ventanas.open("speed") }.background(p.wash, CircleShape).padding(horizontal = 9.dp, vertical = 1.dp), weight = FontWeight.Bold, lh = 1.3f, maxLines = 1, num = true)
            }
        }
    }
}
/** Una emisora no tiene principio ni fin: la barra va llena, con la luz corriendo por ella. */
@Composable
private fun Directo(sk: Skin) {
    val p = sk.pal; val s = pulso(Bar.playing, 2)
    Canvas(Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = "En directo" }) {
        val h = 6.dp.toPx(); val r = CornerRadius(h / 2); val y = (size.height - h) / 2; val x = (s() / 2.6f % 1f) * 1.5f - .25f
        drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2)), Offset(0f, y), Size(size.width, h), r, alpha = .5f)
        if (Bar.playing) drawRoundRect(Brush.horizontalGradient(0f to Color.Transparent, .5f to Color.White.copy(alpha = .85f), 1f to Color.Transparent, startX = (x - .22f) * size.width, endX = (x + .22f) * size.width), Offset(0f, y), Size(size.width, h), r)
    }
}

// ================================================================ los mandos
@Composable
private fun NpMandos(sk: Skin, cur: Track?) {
    // (una emisora o un vídeo de internet ni se barajan ni se repiten: su sitio se queda vacío)
    val p = sk.pal; val suelta = cur?.kind == "radio" || cur?.kind == "yt"; val grande = Uso.sz(70f, 1.22f); val otro = Uso.sz(54f, 1.2f); val ico = Uso.sz(31f, 1.22f); val pl = Bar.playing
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (suelta) Spacer(Modifier.size(44.dp)) else NpOpcion(sk, Dib.ALEATORIO, Bar.shuffle, if (Bar.shuffle) "Aleatorio, puesto" else "Aleatorio", "np-aleatorio", 180f) { Player.setShuffle(!Bar.shuffle) }
        Salto(sk, Dib.ANT, "Anterior", "np-prev", -1f, otro, ico) { Player.prev() }
        Box(Modifier.size(grande.dp).spot("np-toggle").semantics { contentDescription = if (pl) "Pausar" else "Reproducir"; role = Role.Button }.glow(p.glow, (grande / 2f).dp, 26.dp, 0.dp, (-4).dp).press(.9f, feel = true) { Player.toggle() }.clip(CircleShape).aColor(p, 120f), contentAlignment = Alignment.Center) { PlayPausa(pl, grande * .44f, p.onAccent) }
        Salto(sk, Dib.SIG, "Siguiente", "np-next", 1f, otro, ico) { Player.next(false) }
        if (suelta) Spacer(Modifier.size(44.dp)) else NpOpcion(sk, Dib.REPITE, Bar.repeat != "off", when (Bar.repeat) { "all" -> "Repetir, toda la lista"; "one" -> "Repetir, esta canción"; else -> "Repetir" }, "np-repetir", 360f, Bar.repeat == "one") { Player.cycleRepeat() }
    }
}
/** La anterior o la siguiente: al tocarlo, la flecha da un empujón hacia su lado. */
@Composable
private fun Salto(sk: Skin, dib: Dibujo, dice: String, sitio: String, lado: Float, caja: Float, ico: Float, toca: () -> Unit) {
    val cs = rememberCoroutineScope(); val x = remember { Animatable(0f) }; val lv = Mov.nivel()
    Box(Modifier.size(caja.dp).spot(sitio).semantics { contentDescription = dice; role = Role.Button }.press(.88f, feel = true) { if (lv > 1) cs.launch { x.animateTo(1f, tween(90)); x.animateTo(0f, spring(.45f, 380f)) }; toca() }, contentAlignment = Alignment.Center) { Dibuja(dib, ico, sk.pal.fg, Modifier.graphicsLayer { translationX = lado * 7.dp.toPx() * x.value }) }
}

/** 9.0 · Aleatorio o repetir: encendido, en un redondel con el color de Órbita ([uno]: solo esta canción). Al tocarlo da una vuelta. */
@Composable
private fun NpOpcion(sk: Skin, dib: Dibujo, on: Boolean, dice: String, sitio: String, vuelta: Float, uno: Boolean = false, toca: () -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val x = enciende(on, 260); val gira = remember { Animatable(0f) }; var veces by remember { mutableStateOf(0) }
    LaunchedEffect(veces) { if (veces > 0 && lv > 0) { gira.snapTo(0f); gira.animateTo(vuelta, tween(460, easing = CURVA)); gira.snapTo(0f) } }
    Box(Modifier.size(44.dp).spot(sitio).press(.88f, feel = true) { veces++; toca() }.semantics { contentDescription = dice; role = Role.Button; selected = on }, contentAlignment = Alignment.Center) {
        // (encima de cualquier portada se tiene que ver: con los colores del momento, como los botones de debajo)
        Box(Modifier.size(38.dp).graphicsLayer { val v = x.value; alpha = v; val s = .6f + .4f * v; scaleX = s; scaleY = s }.clip(CircleShape).aColor(p, 120f))
        // (aleatorio se da la vuelta como una carta; repetir, como una rueda)
        Box(Modifier.graphicsLayer { if (vuelta < 360f) { rotationX = gira.value; cameraDistance = 12f * density } else rotationZ = gira.value }, contentAlignment = Alignment.Center) {
            Dibuja(dib, 22f, lerp(p.muted, p.onAccent, x.value))
            if (uno) T("1", 9f, p.onAccent, weight = FontWeight.Black, lh = 1f, maxLines = 1)
        }
    }
}

// ================================================================ los botones de debajo
/** Un botón con su dibujo y, debajo, lo que hace. Encendido, con los colores del momento. */
@Composable
internal fun RowScope.Loseta(sk: Skin, sitio: String, nombre: String, dib: Dibujo, on: Boolean = false, dice: String = nombre, alto: Float = if (Uso.big) 68f else 60f, toca: () -> Unit) {
    val p = sk.pal; val x = enciende(on, 240); val c = lerp(p.fg, p.onAccent, x.value)
    Column(Modifier.weight(1f).height(alto.dp).spot(sitio).semantics { contentDescription = dice; role = Role.Button; selected = on }.press(.94f, feel = true, onClick = toca).clip(sk.r(18f)).background(ink(.075f)).aColor(p, 120f) { x.value },
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Dibuja(dib, if (Uso.big) 26f else 23f, c)
        BoxWithConstraints(Modifier.padding(horizontal = 4.dp)) { T(nombre, tamQueCabe(nombre, style(40f, c, weight = FontWeight.SemiBold, lh = 1.25f), maxWidth.value, 13f * min(sk.tk, 1.2f)), c, weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1) }
    }
}
@Composable
private fun NpLosetas(sk: Skin, cur: Track?) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val van = if (cur == null) listOf("dormir") else Cola.losetas(cur.kind.takeIf { cur.net } ?: "", cur.net, Karaoke.usable(cur)); val min = Bar.sleep
    for (k in van) key(k) {
        when (k) {
            "letra" -> Loseta(sk, "np-letra", "Letra", Dib.LETRA, Ventanas.lyOn, if (Ventanas.lyOn) "Quitar la letra" else "Ver la letra") { Letras.setOpen(!Ventanas.lyOn) }
            "karaoke" -> Loseta(sk, "np-karaoke", "Karaoke", Dib.CANTA) { Player.current()?.let { Karaoke.open(it) } }
            "parecidas" -> Loseta(sk, "np-parecidas", "Parecidas", Dib.CHISPA, (Player.mixEndless as? Map<*, *>)?.get("like") == cur?.id && cur != null, "Que siga con canciones parecidas a esta") { cur?.let { Nova.moreLike(it) } }
            "visual" -> Loseta(sk, "np-visual", "Visual", Dib.SONIDO, Ventanas.vizOn, if (Ventanas.vizOn) "Quitar el visualizador" else "Ver el visualizador") { VizCtl.setNP(!Ventanas.vizOn) }
            "apunta" -> { val ya = cur != null && Deseos.llave(cur.title, cur.artist) in remember(Ver.n) { Deseos.llaves() }; Loseta(sk, "np-apunta", if (ya) "Apuntada" else "Apuntar", Dib.APUNTA, ya, if (ya) "Ver lo que quieres conseguir" else "Apuntarla para conseguirla") { if (ya) Ventanas.open("conseguir") else if (cur != null) { Deseos.add(cur.title, cur.artist, "La escuchaste en Órbita"); Nativo.toast("Apuntada en lo que quieres conseguir") } } }
            "fuera" -> Loseta(sk, "np-fuera", "Abrir en YouTube", Dib.FUERA) { cur?.let { Nativo.openExternal(it.url) } }
            else -> Loseta(sk, "np-dormir", if (min.isEmpty()) "Dormir" else "$min min", Dib.LUNA, min.isNotEmpty(), if (min.isEmpty()) "Que se apague sola" else "Se apaga en $min minutos") { Ventanas.open("sleep") }
        }
    }
}

// ================================================================ lo que viene
/** Lo que asoma de la cola por abajo: la que viene después. Tocándolo, o subiéndolo con el dedo ([tira], en px), sale entera. */
@Composable
private fun NpAsoma(sk: Skin, cur: Track?, tira: () -> Float) {
    val p = sk.pal; val q = Player.queue; val otra = Bar.repeat == "one"; val i = if (otra) -1 else Cola.despues(q.size, Player.qi, Bar.repeat); val g = Ventanas.gen; val t = remember(q, i, g) { q.getOrNull(i)?.let { Lib.byId(it) }?.let { Player.uiTrack(it) } }
    val texto = if (t != null) t.id else if (cur?.kind == "radio") "No hay nada más en la cola" else Cola.fin(Bar.repeat, Radio.on || Player.mixEndless != null); val lv = Mov.nivel(); val fondo = if (p.light) Color.White.copy(alpha = .55f) else Color.White.copy(alpha = .085f)
    Column(Modifier.sangra(20.dp).fillMaxWidth().graphicsLayer { translationY = -.55f * tira() }.spot("np-cola").semantics { contentDescription = "La cola" + if (t != null) ", después ${t.title}" else ""; role = Role.Button }.press(.985f, feel = true) { Ventanas.open("cola") }
        .drawBehind { val r = CornerRadius(24 * sk.round * density); drawRoundRect(fondo, size = Size(size.width, size.height + 90 * density), cornerRadius = r) }.padding(start = 20.dp, end = 14.dp, bottom = (Bar.inset.toFloat() + 10f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 8.dp, bottom = 8.dp).size(34.dp, 4.dp).background(ink(.22f), CircleShape))
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
            // (al avanzar, la de antes sube y llega la siguiente)
            AnimatedContent(texto to t, Modifier.weight(1f), transitionSpec = { val ms = Mov.ms(lv, 320); if (lv < 2) fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) else (fadeIn(tween(ms)) + slideInVertically(tween(ms, easing = CURVA)) { it / 2 }) togetherWith (fadeOut(tween(ms / 2)) + slideOutVertically(tween(ms, easing = CURVA)) { -it / 2 }) }, contentKey = { it.first }, label = "despues") { (dice, x) ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (x == null) { Dibuja(Dib.LISTAS, 22f, p.muted, Modifier.padding(horizontal = 6.dp)); T(dice, 15f * sk.tk, p.muted, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1) }
                    else { Cover(x, sk, 42f, 9f); Column(Modifier.weight(1f)) {
                        T(x.title, 15.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1); T(if (x.artist.isBlank()) "Después" else "Después, de ${x.artist}", 13.5f * sk.tk, p.muted, lh = 1.3f, maxLines = 1)
                    } }
                }
            }
            Dibuja(Dib.BAJA, 22f, p.muted, Modifier.padding(start = 8.dp).graphicsLayer { rotationZ = 180f; translationY = -.12f * tira() })
        }
    }
}

/** Con dos columnas o con el reproductor «Compacto»: las que vienen, debajo. */
@Composable
private fun NpSigue(sk: Skin, l: List<Pair<Int, UiTrack>>) = Column(Modifier.sangra(20.dp).fillMaxWidth()) {
    Titulillo("A continuación", sk, ver = "La cola", sitio = "np-cola") { Ventanas.open("cola") }
    for ((i, t) in l) key(i, t.id) { FilaMusica(sk, t, false, "np-sigue-$i", fin = { Redondo(Dib.QUITA, "Quitar ${t.title} de la cola", sk.pal.muted, "np-quita-$i", 18f) { Player.queueDel(i) } }) { Player.jumpTo(i) } }
}

// ================================================================ la portada
/**
 * La portada que vuela entre la de la barra (cerrado) y la grande (abierto), siguiendo a [Ventanas.npP]. 6.2 beta 5 · con
 * «Portada a sangre» acaba sin esquinas y fundiéndose abajo, como la de dentro; con «Compacto», con sus esquinas.
 */
@Composable
private fun NpGhost(sk: Skin, t: UiTrack?, ds: String) {
    val a = NpMove.art ?: return; val c = Bar.coverWin ?: return; val dens = LocalDensity.current.density; val prog = Ventanas.npP
    val x1 = a.left; val y1 = a.top; val w1 = max(1f, a.width()); val h1 = max(1f, a.height())
    val x0 = c[0] - NpMove.rootX; val y0 = c[1] - NpMove.rootY; val sx = c[2] / w1; val sy = c[2] / h1
    val big = when (ds) { "sangre" -> 0f; "compacto" -> 16f * sk.round; else -> 22f * sk.round }; val small = (12f * sk.round); val fade = ds == "sangre"
    Box(Modifier.offset { IntOffset(x1.roundToInt(), y1.roundToInt()) }.size((w1 / dens).dp, (h1 / dens).dp)
        .graphicsLayer {
            val pv = prog.value; val q = 1f - pv
            alpha = if (pv >= 0.999f) 0f else 1f
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = (x0 - x1) * q; translationY = (y0 - y1) * q
            val scx = sx + (1f - sx) * pv; val scy = sy + (1f - sy) * pv; scaleX = scx; scaleY = scy
            // (las esquinas, de las de la barra a las de la grande, a su tamaño de verdad)
            shape = RoundedCornerShape(((small + (big - small) * pv) / max(0.05f, scx)).dp); clip = true
            if (fade) compositingStrategy = CompositingStrategy.Offscreen
        }
        .then(if (fade) Modifier.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Black.copy(alpha = 1f - prog.value)), blendMode = BlendMode.DstIn)
        } else Modifier)) { NpArtFace(sk, t) }
}

/** Lo que se ve de la portada grande: la imagen o, sin ella, el degradado con la inicial. */
@Composable
private fun NpArtFace(sk: Skin, t: UiTrack?) {
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    if (big != null) Image(big, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else {
        val h = t?.hue ?: 280f
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(hsl(h, .75f, .5f), hsl(h + 60f, .7f, .22f)))).drawBehind {
            drawRect(Brush.radialGradient(0f to hsl(h + 40f, .9f, .7f, .9f), .55f to Color.Transparent, center = Offset(size.width * .3f, size.height * .25f), radius = size.width * 1.03f))
        }, contentAlignment = Alignment.Center) {
            T(t?.title?.trim()?.take(1)?.uppercase()?.ifEmpty { "♪" } ?: "♪", 112f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, lh = 1f, maxLines = 1)
        }
    }
}

/**
 * El fondo del reproductor: la portada muy desenfocada, con más color y menos luz (o la luz del color de la app, sin
 * portada). 6.2 · al cambiar de canción, la de antes se va fundiéndose (0,7 s, como en la web) y, con «Luces con la
 * música», respira un poco con lo que suena.
 */
@Composable
private fun NpBackdrop(sk: Skin, t: UiTrack?, wDp: Float, hDp: Float, art: Boolean) {
    val p = sk.pal
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    val soft = if (big != null) remember(big, wDp, hDp) { blurredCover(t!!.id, big, (wDp + 120) * dens, (hDp + 120) * dens, 50f * dens) } else null
    // (9.0 · mientras llega la imagen de la canción nueva se queda el fondo de antes: va de una portada a la otra, sin un hueco en medio)
    val llega = t != null && t.cover && big == null; var harto by remember(t?.id) { mutableStateOf(false) }; val antes = remember { arrayOf(soft) }
    if (!llega || harto) antes[0] = soft; val shown = antes[0]
    LaunchedEffect(t?.id, llega) { if (llega) { delay(1500); harto = true } }
    // (6.2 beta 8 · con el modo claro, la portada de fondo aclarada en vez de oscurecida; 6.2 · en «Negro puro», más tenue: el negro
    // de verdad se ve más)
    val dim = if (UiState.look.amoled) .55f else 1f
    val cm = remember(p.light, dim) {
        val m = ColorMatrix(); m.setToSaturation(if (p.light) 1.25f else 1.4f); val b = if (p.light) .4f else .45f * dim; val o = if (p.light) 255f * .58f else 0f
        m.timesAssign(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, o, 0f, b, 0f, 0f, o, 0f, 0f, b, 0f, o, 0f, 0f, 0f, 1f, 0f))); m
    }
    val breathe = art && Luces.on()
    EnCapas(shown, { if (Nativo.lite() || !Ventanas.npFull()) 0 else 700 }) { img, a -> NpBgLayer(sk, img, cm, dim, breathe, wDp, hDp, a) }
}

@Composable
private fun NpBgLayer(sk: Skin, img: ImageBitmap?, cm: ColorMatrix, dim: Float, breathe: Boolean, wDp: Float, hDp: Float, a: () -> Float) {
    val p = sk.pal
    if (img != null) Image(img, null, Modifier.fillMaxSize().graphicsLayer {
        alpha = a()
        val k = if (breathe) 1f + 0.04f * Luces.slow + 0.012f * Luces.k else 1f
        scaleX = 1.1f * k * (wDp + 120) / wDp; scaleY = 1.1f * k * (hDp + 120) / hDp
    }, contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.colorMatrix(cm))
    else Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = a() }) {
        val w = size.width; val h = size.height
        drawRect(p.bg)
        drawRect(Brush.radialGradient(0f to p.glow, 0.7f to Color.Transparent, center = Offset(w * .3f, h * .2f), radius = maxOf(w, h) * .6f), alpha = dim)
        // (la segunda luz, del segundo color del tema: el de siempre es el principal menos 45)
        drawRect(Brush.radialGradient(0f to hsl(UiState.look.h + UiState.look.d2, .9f * UiState.look.s, .5f, .3f), 0.7f to Color.Transparent, center = Offset(w * .8f, h * .9f), radius = maxOf(w, h) * .6f), alpha = dim)
    }
}

private val EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * La portada grande: se arrastra a los lados para cambiar de canción (y vuelve a su sitio con un rebote si no llegas),
 * entra deslizándose al cambiar, aparece con un pequeño zoom cuando llega su imagen, se encoge un poco en pausa, late con
 * su halo («Luces con la música»), con dos toques la marcas como favorita y, dejando el dedo, sale el visualizador.
 * 6.2 beta 5 · [ds] es el diseño del reproductor: «sangre» (de lado a lado, sin marco, fundiéndose abajo), «vinilo» (el
 * disco que gira) o «compacto» (pequeña); y la canción nueva entra como diga «Al cambiar de canción» ([Diseno.paso]):
 * deslizándose (lo de siempre), fundiéndose con la de antes o con un zoom. Llena el sitio que se le dé.
 */
@Composable
private fun NpArt(sk: Skin, t: UiTrack?, hide: Boolean, ds: String) {
    val p = sk.pal
    val dens = LocalDensity.current.density
    val rad = if (ds == "compacto") 16f else 22f
    val shape = sk.r(rad)
    val scope = rememberCoroutineScope()
    val lite = Nativo.lite()
    val dx = remember { Animatable(0f) }
    // al cambiar de canción: la portada nueva entra (y, al fundirse o con zoom, la de antes se queda debajo mientras tanto)
    val paso = Diseno.paso
    // (9.0 · y al deslizarse, la de antes sale por el otro lado desde donde la dejó el dedo)
    val cambio = entrante(t); val kNow: () -> Float = { cambio.k }; val deja = remember { floatArrayOf(0f, 0f) }
    if (deja[0] != cambio.n.toFloat()) { deja[0] = cambio.n.toFloat(); deja[1] = Snapshot.withoutReadObservation { dx.value } }
    LaunchedEffect(cambio.n) { if (cambio.n > 0) dx.snapTo(0f) }
    // cuando llega la imagen (con el reproductor ya abierto): aparece con un pequeño zoom («artIn» de la web)
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] != null else false
    val appear = remember { Animatable(1f) }
    var hadBig by remember { mutableStateOf(big to t?.id) }
    LaunchedEffect(big, t?.id) {
        if (big && !hadBig.first && hadBig.second == t?.id && !lite && !cambio.anda && Ventanas.npFull()) { appear.snapTo(0f); appear.animateTo(1f, tween(450, easing = EASE)) }
        hadBig = big to t?.id
    }
    // en pausa, un poco más pequeña; al sonar, a su tamaño (con un pequeño rebote). (Ni la de lado a lado ni el disco.)
    val still = ds == "sangre" || ds == "vinilo"
    val pl = Bar.playing
    val shrink = remember { Animatable(if (pl || lite || still) 1f else 0.93f) }
    LaunchedEffect(pl, still) { if (lite || still) shrink.snapTo(1f) else shrink.animateTo(if (pl) 1f else 0.93f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
    // dos toques: favorita, con un corazón grande que late en el centro
    val burst = remember { Animatable(1f) }
    // el halo con los colores de la portada (si «Luces con la música»)
    val lights = Luces.on() && t != null && !still
    @Suppress("UNUSED_VARIABLE") val pv = VizCtl.ver
    val pal = if (lights && t != null) VizCtl.coverPal(t.id) else null
    val halo = if (lights) remember(pal, UiState.look.h) {
        val c1 = pal?.getOrNull(0)?.let { Color(it[0], it[1], it[2]) } ?: p.accent
        val c2 = pal?.getOrNull(1)?.let { Color(it[0], it[1], it[2]) } ?: p.accent2
        Halo.of(c1, c2)
    } else null
    if (lights) LaunchedEffect(Unit) {
        while (true) { val go = withFrameNanos { n -> !Cuadros.toca(n) || Luces.step(n / 1_000_000L, Bar.playing && Player.mode == 0) }; if (!go) delay(250) }
    }
    // 6.2 beta 6 · lo que hacen los gestos («Tu forma de usarla»)
    val swipeOn = Uso.lados == "cambiar"; val dbl = Uso.doble
    val boost = if (Uso.intense) 1.45f else 1f
    val frame = when (ds) {
        "sangre" -> Modifier.fadeBottom(0.55f)
        "vinilo" -> Modifier
        "compacto" -> Modifier.glow(shadow(.9f), (rad * sk.round).dp, 40.dp, 18.dp, (-14).dp).clip(shape).border(sk.b, p.line, shape)
        else -> Modifier.glow(shadow(.9f), (22f * sk.round).dp, 80.dp, 40.dp, (-30).dp).clip(shape).border(sk.b, p.line, shape)
    }
    @Composable fun Face(x: UiTrack?) { if (ds == "vinilo") VinylDisc(sk, x, Modifier.fillMaxSize()) else NpArtFace(sk, x) }
    Box(Modifier.fillMaxSize().spot("np-portada").graphicsLayer { alpha = if (hide && Ventanas.npP.value < 0.999f) 0f else 1f }) {
        if (halo != null) Canvas(Modifier.matchParentSize().graphicsLayer {
            val l = Luces.l; val k = Luces.k
            alpha = min(.95f, .22f + (.45f * l + .35f * k) * boost)
            val sc = (1f + (.03f * l + .07f * k) * boost) * shrink.value
            scaleX = sc; scaleY = sc
        }) {
            // (como «inset: -4%» con «blur(30px)»: la imagen pequeñita, agrandada, ya sale difuminada)
            val grow = this.size.width * 0.04f + 30.dp.toPx() * 1.6f
            drawImage(halo, dstOffset = IntOffset((-grow).roundToInt(), (-grow).roundToInt()),
                dstSize = IntSize((this.size.width + 2 * grow).roundToInt(), (this.size.height + 2 * grow).roundToInt()), filterQuality = FilterQuality.High)
        }
        val va = if (cambio.anda) cambio.antes else null
        if (paso == "deslizar" && va != null) Box(Modifier.fillMaxSize().graphicsLayer {
            val s = kNow(); val a = 1f - abs(s); val sc = shrink.value * (1f - .05f * a)
            translationX = deja[1] * .35f - sign(s) * a * 96f * dens; rotationZ = deja[1] / dens * .02f * (1f - a); alpha = (1f - 1.6f * a).coerceIn(0f, 1f); scaleX = sc; scaleY = sc
        }.then(frame)) { Face(va) }
        Box(Modifier.fillMaxSize()
            .graphicsLayer {
                val s = if (paso == "deslizar") kNow() else 0f
                translationX = dx.value * .35f + s * 72f * dens; rotationZ = dx.value / dens * .02f
                alpha = (1f - abs(s)) * (if (appear.value < 1f) appear.value else 1f)
                val sc = (if (appear.value < 1f) .96f + .04f * appear.value else 1f) * shrink.value
                scaleX = sc; scaleY = sc
            }
            .pointerInput(t?.id, swipeOn) {
                if (!swipeOn) return@pointerInput
                detectHorizontalDragGestures(onDragEnd = {
                    val d = dx.value / dens
                    // (si no hay otra canción, vuelve a su sitio; si la hay, al cambiar sale desde aquí)
                    if (abs(d) > 70) { Toque.tick(); if (d < 0) Player.next(false) else Player.prev() }
                    scope.launch { dx.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 500f)) }
                }, onDragCancel = { scope.launch { dx.animateTo(0f, tween(200)) } }) { ch, a -> ch.consume(); scope.launch { dx.snapTo(dx.value + a) } }
            }
            .pointerInput(t?.id, dbl) {
                detectTapGestures(onLongPress = { if (t != null && !Nativo.lite()) { Nativo.haptic(longArrayOf(0, 12)); VizCtl.setNP(true) } }, onDoubleTap = if (dbl == "nada") null else ({
                    if (t != null && dbl == "pausa") { Toque.tick(); Player.toggle() }
                    else if (t != null && Player.current()?.net != true) {
                        Toque.tick()
                        if (!t.liked) Biblio.like(t.id)
                        if (!lite) scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(900)) }
                    }
                }))
            }
            .then(frame)) {
            // «Fundido» y «Zoom»: la de antes, debajo (con zoom, además, crece un poco mientras se va)
            if (paso != "deslizar" && va != null) Box(Modifier.fillMaxSize().graphicsLayer {
                val a = abs(kNow()).coerceIn(0f, 1f)
                if (paso == "zoom") { alpha = a; val s = 1f + 0.08f * (1f - a); scaleX = s; scaleY = s }
                else alpha = if (a > 0.001f) 1f else 0f
            }) { Face(va) }
            Box(Modifier.fillMaxSize().graphicsLayer { if (paso != "deslizar") pasoIn(kNow(), 0f, paso) }.then(if (paso == "zoom" && cambio.anda && !still) Modifier.clip(shape) else Modifier)) { Face(t) }
            // el corazón grande de los dos toques: crece con un rebote y se va
            if (burst.value < 1f) Box(Modifier.align(Alignment.Center).graphicsLayer {
                val x = burst.value
                val sc = if (x < .25f) .4f + .85f * (x / .25f) else if (x < .4f) 1.25f - .25f * ((x - .25f) / .15f) else 1f
                scaleX = sc; scaleY = sc
                alpha = if (x < .7f) 1f else 1f - (x - .7f) / .3f
            }) { Ico(Dib.CORAZON, 96f, Color.White, fill = true, round = false) }
        }
    }
}
