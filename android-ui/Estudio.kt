package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * 9.0 beta 4 · El Estudio de DJ, por dentro nuevo. Arriba, la línea del remix; debajo, sus trozos en el orden en que suenan, unidos por un hilo que se
 * dibuja según cómo pasa de uno a otro (se corta, se funde, se queda en eco…). Tocar un trozo lo abre para recortarlo, quitarle la voz o ponerle
 * efectos; tocar un hilo cambia el paso; y un trozo se arrastra a donde quieras. Lo que hace cada cosa está en [Cabina].
 */

// ================================================================ añadir canciones
/** «Añadir canciones» en el Estudio: tu música con las que casan con la última del remix delante. Una que ya sale, saldrá otra vez. */
internal object Suma : Elector {
    override var busca by mutableStateOf("")
    override val mias = mutableStateListOf<String>()
    override var fichas by mutableStateOf<List<Elector.Ficha>>(emptyList()); private set
    override var casan by mutableStateOf<Pair<String, List<String>>>("" to emptyList()); private set
    @Volatile private var todas: List<Sesion.Cancion> = emptyList()
    override val sitio = "cab-anadir"
    override val titulo = "Añadir canciones"
    override val vuelta = "Volver al Estudio"
    override val pista = "Van al final, y luego las pones donde quieras. Si alguna ya sale, saldrá otra vez."
    override val minimo = 1
    override val maximo: Int get() = Remix.MAX
    override fun fila(id: String) = "cab-anadir-$id"
    /** Se abre: desde cero, con todo lo que se puede poner. */
    fun entra() {
        mias.clear(); busca = ""; casan = "" to emptyList(); val l = Biblio.visible().filter { Remix.usable(it) }; val ya = Piezas.canciones(Cabina.ids).toSet()
        Cabina.detras("elegir") {
            val c = MezclaDj.arma(l); val f = fichasDe(l, c.associate { it.id to it.gusto }).map { if (it.id in ya) Elector.Ficha(it.id, it.titulo, it.artista + ", ya sale", it.busca) else it }
            Cabina.delante { todas = c; fichas = f; buscaCasan() }
        }
    }
    override fun marca(id: String) {
        if (id in mias) mias.remove(id) else if (mias.size >= maximo) { Nativo.toast("Hasta $maximo de una vez"); return } else { mias.add(id); Lib.byId(id)?.let { Remix.mide(listOf(it)) } }
        Nativo.haptic(longArrayOf(0, 8)); buscaCasan()
    }
    private fun buscaCasan() {
        val u = mias.lastOrNull() ?: Cabina.ids.lastOrNull()?.let { Piezas.de(it) }; if (u == null || mias.size >= maximo) { casan = "" to emptyList(); return }
        val menos = mias.toSet() + u; val de = MezclaDj.cancion(u) ?: return; val m = mias.size
        Cabina.detras("casan") { val r = Parejas.busca(todas.filter { it.id != u } + de, false, 12 + menos.size, con = u).map { it.b.id }.filter { it !in menos }.take(12); Cabina.delante { if (Cabina.anadir && mias.size == m) casan = u to r } }
    }
    override fun listo() { val l = mias.toList(); if (l.size < minimo) return; Cabina.anadir = false; Cabina.suma(l) }
    override fun atras(): Boolean { val on = Cabina.anadir; Cabina.anadir = false; return on }
}

// ================================================================ la ventana
@Composable
internal fun EstudioVentana(sk: Skin) {
    val p = sk.pal; val lv = remember { Mov.nivel() }
    DisposableEffect(Unit) { onDispose { Cabina.stopPv() } }
    // (el separador de voces o el de pistas, recién bajado, encendido o apagado: el remix se monta otra vez con lo que hay)
    val sep = (if (Voces.canUi()) 1 else 0) + (if (Pistas.canUi()) 2 else 0); LaunchedEffect(sep) { val pl = Cabina.plan; if (!Cabina.busy && pl != null && (pl.stems != Voces.usable() || pl.pistas != Pistas.usable())) Cabina.replan() }
    // (lo que ya conoce lo tiene al momento: que está escuchando solo se dice si tarda; mientras tanto, sigue lo que había)
    val busy = Cabina.busy; var tarda by remember { mutableStateOf(false) }; LaunchedEffect(busy) { if (busy) { delay(240); tarda = true } else tarda = false }
    val ultima = remember { intArrayOf(NADA) }; val pag = if (busy && !tarda) ultima[0] else if (busy) ESCUCHA else if (Cabina.anadir) ELIGE else if (Cabina.montado()) MONTA else FALLA; ultima[0] = pag
    // (la luz de arriba, del color de lo que tienes abierto)
    val luz = Cabina.sel.let { s -> if (s.startsWith("s:")) s.drop(2) else if (s.startsWith("t:")) Cabina.ids.getOrNull((s.drop(2).toIntOrNull() ?: 0) + 1) else null } ?: Cabina.ids.firstOrNull()
    val tinte = coloresDe(luz?.let { Lib.byId(Piezas.de(it)) }).first; val color = animateColorAsState(if (p.light) hsl(tinte, .8f, .62f) else hsl(tinte, .85f, .55f), tween(Mov.ms(lv, 700)), label = "luz")
    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg).drawBehind { val r = min(size.width * .95f, size.height * .6f); drawRect(Brush.radialGradient(0f to color.value.copy(alpha = if (p.light) .2f else .24f), 1f to Color.Transparent, center = Offset(size.width * .5f, -r * .126f), radius = r)) }.pointerBlock().spot("ventana"), contentAlignment = Alignment.TopCenter) {
        val alto = maxHeight.value; val ancho = min(640f, maxWidth.value)
        CompositionLocalProvider(LocalEstrecho provides (maxWidth < 375.dp)) { AnimatedContent(pag, Modifier.widthIn(max = 640.dp).fillMaxSize().padding(top = (max(Nativo.topInset().toFloat(), 16f) + 6f).dp), transitionSpec = {
            val t = Mov.ms(lv, 340); val d = if (targetState > initialState) 1 else -1
            if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
            else if (initialState == NADA) fadeIn(tween(t)) togetherWith fadeOut(tween(1)) using SizeTransform(false)
            else (fadeIn(tween(t)) + slideInHorizontally(tween(t, easing = CURVA)) { it / 5 * d } togetherWith fadeOut(tween(t / 2)) + slideOutHorizontally(tween(t, easing = CURVA)) { -it / 5 * d }) using SizeTransform(false)
        }, label = "estudio") { q ->
            when (q) { ESCUCHA -> Oyendo(sk, lv); ELIGE -> Eligelas(sk, lv); MONTA -> Montaje(sk, lv, ancho, alto); FALLA -> Vacio(sk); else -> Spacer(Modifier.fillMaxSize()) }
        } }
    }
}
// (por su orden: a las de más a la derecha se va hacia delante)
private const val NADA = -1; private const val FALLA = 0; private const val ESCUCHA = 1; private const val MONTA = 2; private const val ELIGE = 3

/** El pie de una página: sus botones, encima de los del móvil. */
@Composable
private fun Abajo(contenido: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = (if (UiState.teclado) 12f else Bar.inset.toFloat() + 20f).dp)) { contenido() }

@Composable
private fun Eligelas(sk: Skin, lv: Int) {
    LaunchedEffect(Unit) { Suma.entra() }
    Column(Modifier.fillMaxSize()) { Box(Modifier.weight(1f)) { Eligiendo(sk, lv, Suma) }; Abajo { PieElige(sk, lv, Suma) } }
}

/** Mientras escucha las canciones: lo que va entendiendo de cada una. */
@Composable
private fun Oyendo(sk: Skin, lv: Int) {
    val ids = remember { Piezas.canciones(Cabina.ids.toList()) }; val ts = remember { ids.map { Lib.byId(it) } }; val tin = tintes(sk, ts); val va = ids.firstOrNull { it !in Cabina.oido }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).spot("cab-escuchando")) {
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { TitularCabe(if (ids.size == 1) "Escuchando tu canción" else "Escuchando tus canciones", sk) }
            T("Su ritmo, su tono y sus partes. Las que ya conoce van al momento.", 15f * sk.tk, sk.pal.muted, Modifier.padding(top = 4.dp), lh = 1.35f)
            Girando(sk, ts, ids, "cab-girando") { it in Cabina.oido }
            for ((i, id) in ids.withIndex()) key(id) { Entendida(sk, lv, ts[i], tin[i], Cabina.oido[id], id == va) }
        }
        Abajo { BotonPie(sk, "Parar", "cab-parar", Modifier.fillMaxWidth()) { Cabina.para() } }
    }
}

/** No hay nada que montar (o no se ha podido). */
@Composable
private fun Vacio(sk: Skin) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { Titular("El Estudio", sk) }
        T(Cabina.err.ifEmpty { "Aquí montas el remix a tu manera. Elige con qué canciones." }, 15.5f * sk.tk, if (Cabina.err.isEmpty()) sk.pal.muted else sk.pal.fg, Modifier.padding(top = 8.dp), lh = 1.4f)
        if (Cabina.puede) BotonAj("Volver a como estaba", sk, Modifier.padding(top = 16.dp), ancla = "cab-deshacer", dib = Dib.DESHACE) { Cabina.deshaz() }
    }
    Abajo { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { BotonPie(sk, "Cerrar", "cab-cerrar", Modifier.weight(.8f)) { Cabina.close() }; BotonPie(sk, "Añadir canciones", "cab-anadir", Modifier.weight(1.2f), true) { Cabina.anadir = true } } }
}

// ================================================================ mover un trozo con el dedo
/**
 * Un trozo que se lleva con el dedo: una copia suya va con él por encima de la lista, y en la lista queda su hueco, que se corre según por dónde
 * pasas. Cerca de un borde, la lista avanza sola (si lo coges ya junto a uno, no hasta que vas hacia él: si no, se movería ella y no el trozo).
 * Al soltarlo, la copia baja a su hueco y entonces cambia el remix.
 */
private class Mudanza(val ls: LazyListState, private val cs: CoroutineScope, private val lv: Int, private val d: Float) {
    /** El orden mientras se mueve (null: el del remix), y el trozo que llevas («»: ninguno). */
    var orden by mutableStateOf<List<String>?>(null); private set
    var lleva by mutableStateOf(""); private set
    /** Dónde va la copia (su borde de arriba, en la lista) y cuánto se ha levantado (de 0 a 1). */
    val y = mutableFloatStateOf(0f); val alza = Animatable(0f)
    private var mira: Job? = null; private var posa: Job? = null; private val alto = 64 * d
    /** Cuánto ha ido el dedo desde que lo cogió, y si ya ha pasado lejos de los bordes. */
    private var ido = 0f; private var lejos = false
    private val techo: Float get() = -ls.layoutInfo.viewportStartOffset.toFloat()
    private fun sitioDe(q: String) = ls.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "p:$q" }

    /** Falso si no se puede (o si ya lo lleva otro gesto: solo lo suelta quien lo ha cogido). */
    fun coge(q: String): Boolean {
        if (lleva.isNotEmpty() || Cabina.busy || Cabina.montando || Cabina.ids.size < 2) return false
        val h = sitioDe(q) ?: return false
        y.floatValue = h.offset + techo; ido = 0f; lejos = false; orden = Cabina.ids.toList(); lleva = q; Cabina.sel = ""; Nativo.haptic(longArrayOf(0, 12))
        cs.launch { if (lv == 0) alza.snapTo(1f) else alza.animateTo(1f, spring(.68f, 520f)) }
        mira = cs.launch { var antes = 0L; while (true) { val t = androidx.compose.runtime.withFrameNanos { it }; if (antes != 0L) desliza(min(.05f, (t - antes) / 1e9f)); antes = t; revisa() } }
        return true
    }
    fun mueve(dy: Float) { if (lleva.isNotEmpty() && posa == null) { ido += dy; y.floatValue = (y.floatValue + dy).coerceIn(-alto / 2, ls.layoutInfo.viewportSize.height - alto / 2) } }
    /** Cerca de un borde, la lista avanza: más deprisa cuanto más cerca. */
    private fun desliza(s: Float) {
        val ve = ls.layoutInfo.viewportSize.height.toFloat(); val c = y.floatValue + alto / 2; val borde = min(88 * d, ve * .24f)
        if (c >= borde && c <= ve - borde) { lejos = true; return }
        val v = if (c < borde) -(1 - c / borde) else 1 - (ve - c) / borde
        if (lejos || ido * v > 8 * d * abs(v)) ls.dispatchRawDelta(v.coerceIn(-1f, 1f) * 900 * d * s)
    }
    /** El hueco, donde está el dedo. Si se corre, dice a qué altura de la lista queda. */
    private fun revisa(): Int? {
        val o = orden ?: return null; val c = y.floatValue + alto / 2 - techo; val l = ls.layoutInfo.visibleItemsInfo.filter { (it.key as? String)?.startsWith("p:") == true }; if (l.isEmpty()) return null
        val en = l.firstOrNull { c < it.offset + it.size } ?: l.last(); val q = (en.key as String).drop(2); val mio = sitioDe(lleva)
        // (los que se están cerrando aún miden más: hasta que no miden lo mismo, no se cambian)
        if (q == lleva || mio != null && abs(mio.size - en.size) > 2 * d) return null
        val a = o.indexOf(lleva); val b = o.indexOf(q); if (a < 0 || b < 0) return null
        // (la lista se queda donde está aunque el que se mueve sea el primero que se ve)
        ls.requestScrollToItem(ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
        orden = o.toMutableList().also { it.add(b, it.removeAt(a)) }; Nativo.haptic(longArrayOf(0, 6))
        return if (b > a) en.offset + en.size - (mio?.size ?: en.size) else en.offset
    }
    /** Lo deja donde esté el dedo (también si lo último que se ha movido aún no se ha dibujado). */
    fun suelta() {
        val q = lleva; if (q.isEmpty() || posa != null) return; mira?.cancel(); val va = revisa()
        posa = cs.launch {
            val h = va ?: sitioDe(q)?.offset
            if (h != null && lv > 0) coroutineScope { launch { alza.animateTo(0f, tween(Mov.ms(lv, 220), easing = CURVA)) }; launch { Animatable(y.floatValue).animateTo(h + techo, tween(Mov.ms(lv, 220), easing = CURVA)) { y.floatValue = value } } }
            alza.snapTo(0f); val o = orden; val a = Cabina.ids.indexOf(q); val b = o?.indexOf(q) ?: -1
            lleva = ""; orden = null; posa = null; if (a >= 0 && b >= 0 && a != b) Cabina.lleva(a, b)
        }
    }
}

// ================================================================ el remix
/** Lo que se ve: mientras se va la pantalla, lo último que había. */
private class Visto(val plan: NovaRemix.Plan, val ids: List<String>)

@Composable
private fun Montaje(sk: Skin, lv: Int, ancho: Float, alto: Float) {
    val p = sk.pal; val queda = remember { arrayOfNulls<Visto>(1) }; val pl0 = Cabina.plan
    if (pl0 != null && Cabina.montado() && (queda[0].let { it == null || it.plan !== pl0 })) queda[0] = Visto(pl0, Cabina.ids.toList())
    val o = queda[0] ?: return; val pl = o.plan; val ids = o.ids
    val cans = remember(ids) { Piezas.canciones(ids) }; val ts = remember(cans) { cans.map { Lib.byId(it) } }; val tin = tintes(sk, ts); val color = { q: String -> tin.getOrElse(cans.indexOf(Piezas.de(q))) { p.accent } }
    val ls = rememberLazyListState(); val cs = rememberCoroutineScope(); val d = LocalDensity.current.density; val mu = remember { Mudanza(ls, cs, lv, d) }
    // (por dónde va lo que se está escuchando, en segundos)
    val va = remember { mutableDoubleStateOf(0.0) }; val pos = remember { { va.doubleValue } }; val suena = Cabina.pvState == "sonando"; LaunchedEffect(suena) { va.doubleValue = 0.0; while (suena) { va.doubleValue = Cabina.pvPos(); reposa(30) } }
    Sigue(ls, ids, lv, d)
    val baja = alto < 560f
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Redondo(Dib.ATRAS, "Cerrar el Estudio", p.fg, "cab-cerrar") { Cabina.close() }
            val nombre = Cabina.name.ifEmpty { "Tu remix, a tu manera" }
            BoxWithConstraints(Modifier.weight(1f).padding(horizontal = 4.dp).spot("cab-titulo")) { T(nombre, max(15f * sk.tk, tamQueCabe(nombre, letraTitular(sk), maxWidth.value, 23f * sk.tk)), p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1) }
            val puede = Cabina.puede; Redondo(Dib.DESHACE, if (puede) "Deshacer el último cambio" else "Deshacer: no hay nada que deshacer", if (puede) p.fg else ink(.26f), "cab-deshacer") { Cabina.deshaz() }
        }
        if (!baja) Linea(sk, lv, pl, ids, cans, ts, tin, color, pos, if (alto < 700f) 64f else 84f)
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            LosTrozos(sk, lv, pl, ids, color, mu, pos, ancho, if (baja) ({ Linea(sk, lv, pl, ids, cans, ts, tin, color, pos, 64f) }) else null)
            // (el que llevas, por encima de la lista)
            val q = mu.lleva; val i = ids.indexOf(q)
            if (i >= 0) FilaTrozo(sk, lv, q, pl.order[i].title, loQueDice(sk, pl, i, ancho), false, Modifier.padding(horizontal = 12.dp).graphicsLayer {
                val a = mu.alza.value; translationY = mu.y.floatValue; scaleX = 1f + .03f * a; scaleY = scaleX; shadowElevation = 20 * a * density; shape = androidx.compose.foundation.shape.RoundedCornerShape((20 * sk.round).dp); clip = false
            }.background(p.panelSolid, sk.r(20f)).border(1.5.dp, color(q).copy(alpha = .7f), sk.r(20f)))
            // (lo que se desliza se apaga antes de llegar a los botones)
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp).background(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg))))
        }
        Abajo { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { BotonPie(sk, "Guardar", "cab-guardar", Modifier.weight(.75f)) { Cabina.save() }; BotonPie(sk, "Hacer el remix", "cab-hacer", Modifier.weight(1.25f), true, enabled = !Remix.busy) { Cabina.make() } } }
    }
}

/** Lo que se abre se ve entero: mientras crece, la lista sube lo que haga falta (si no la estás moviendo tú). */
@Composable
private fun Sigue(ls: LazyListState, ids: List<String>, lv: Int, d: Float) {
    val sel = Cabina.sel
    LaunchedEffect(sel) {
        val paso = sel.startsWith("t:"); val i = if (paso) sel.drop(2).toIntOrNull() ?: return@LaunchedEffect else if (sel.startsWith("s:")) ids.indexOf(sel.drop(2)) else return@LaunchedEffect
        val q = ids.getOrNull(i) ?: return@LaunchedEffect; val clave = "p:$q"
        if (ls.layoutInfo.visibleItemsInfo.none { it.key == clave }) { if (lv == 0) ls.scrollToItem(i + 1) else ls.animateScrollToItem(i + 1); return@LaunchedEffect }
        var t0 = 0L; val dura = (Mov.ms(lv, 280) + 90) * 1_000_000L; val margen = 10 * d
        while (true) {
            val t = androidx.compose.runtime.withFrameNanos { it }; if (t0 == 0L) t0 = t; if (t - t0 > dura || ls.isScrollInProgress) break
            val x = ls.layoutInfo.visibleItemsInfo.firstOrNull { it.key == clave } ?: break; val fin = ls.layoutInfo.viewportEndOffset
            val arriba = x.offset + (if (paso) 64 * d else 0f); val falta = x.offset + x.size + margen - fin
            if (arriba < margen) ls.dispatchRawDelta(arriba - margen) else if (falta > 0) ls.dispatchRawDelta(min(falta, arriba - margen))
        }
    }
}

/** Lo que es y su línea: tocar una parte abre su trozo. */
@Composable
private fun Linea(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, cans: List<String>, ts: List<Track?>, tin: List<Color>, color: (String) -> Color, pos: () -> Double, alto: Float) {
    val l = Cabina.linea; val total = Cabina.total; val n = ids.size; val c = cans.size
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Box(Modifier.fillMaxWidth().spot("cab-resumen")) {
            LineaViva(sk, listOfNotNull(if (c == 1) "1\u00A0canción" else "$c\u00A0canciones", if (n > c) "$n\u00A0trozos" else null, if (total > 0) reloj(total) else null, "${pl.T.roundToInt()}\u00A0BPM").joinToString(", "), lv)
        }
        val de = remember(l, cans) { colores(l, cans, ts).toIntArray() }; val sel = Cabina.sel; val bar = 240 / pl.T
        val marca = if (l.isEmpty()) null else if (sel.startsWith("s:")) ids.indexOf(sel.drop(2)).let { i -> Trozos.dePieza(l, i).takeIf { !it.isEmpty() }?.let { Marcado(l[it.first].t0, l[it.last].t1, color(ids[i])) } }
            else if (sel.startsWith("t:")) (sel.drop(2).toIntOrNull() ?: -1).let { i -> val j = l.indexOfFirst { it.p == i + 1 }; if (j < 0 || i !in pl.trans.indices) null else { val x = if (Cabina.over(pl.trans[i])) pl.xBars[i] else 1; Marcado(l[j].t0 - x * bar, l[j].t0 + bar, p9(ids, i, color)) } } else null
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).height(alto.dp)) {
            if (l.isNotEmpty()) LaLinea(sk, lv, l, de, tin, marca, { 1f }, { val s = if (Cabina.pvState == "sonando") Cabina.pvEn() else -1.0; if (s < 0) -1f else ((s + pos()) / max(.1, total)).toFloat().coerceIn(0f, 1f) }, alto, "cab-linea") { k -> val q = Cabina.ids.getOrNull(Trozos.pieza(l, k)); if (q != null) Cabina.select("s:$q") }
        }
    }
}
private fun p9(ids: List<String>, i: Int, color: (String) -> Color): Color = color(ids[min(i + 1, ids.size - 1)])

/** Los trozos, uno debajo de otro, y al final lo demás. */
@Composable
private fun LosTrozos(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, color: (String) -> Color, mu: Mudanza, pos: () -> Double, ancho: Float, antes: (@Composable () -> Unit)?) {
    val orden = mu.orden ?: ids; val nova = Nova.name(); val p = sk.pal
    val era = remember { arrayOf(orden) }; val cambio = remember(orden) { QueCambia(era[0], orden).also { era[0] = orden } }; LaunchedEffect(cambio) { delay(500); cambio.pasa() }
    // (los que se quitan se van deprisa y los demás se deslizan a su sitio; si no ha cambiado el orden, van con lo que se abre, sin pisarlo)
    fun LazyItemScope.va(nace: Boolean = false) = if (lv == 0) Modifier else Modifier.animateItem(if (nace) null else tween(Mov.ms(lv, 220)), if (cambio.desliza) spring(1f, 420f, IntOffset.VisibilityThreshold) else null, tween(Mov.ms(lv, 110)))
    LazyColumn(Modifier.fillMaxSize().spot("cab-lista"), mu.ls, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp)) {
        item("cabeza") {
            Column(Modifier.fillMaxWidth()) {
                if (antes != null) Box(Modifier.sangra(12.dp)) { antes() }
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    if (Cabina.err.isNotEmpty()) T(Cabina.err, 15f * sk.tk, p.bad, Modifier.padding(bottom = 10.dp), weight = FontWeight.SemiBold, lh = 1.35f)
                    Abre(!Cabina.puede) { T(if (ids.size == 1) "Tócala para elegir su trozo y sus efectos, o añade otra canción." else "Toca un trozo para cambiarlo, o lo que hay entre dos. Arrástralo para moverlo.", 15f * sk.tk, p.muted, Modifier.padding(bottom = 10.dp), lh = 1.35f) }
                    HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        val va = Cabina.montando; Pildora(sk, if (va) "Montándolo…" else "Que lo monte $nova", "Que $nova monte un remix entero con estas canciones, para retocarlo", Dib.CHISPA, "cab-monta") { Cabina.monta() }
                        if (ids.size >= 2 && ids.size == Piezas.canciones(ids).size) Pildora(sk, "$nova las ordena", "Que $nova ponga las canciones en el orden que mejor casa", Dib.OTRAS, "cab-ordena") { Cabina.autoOrder() }
                    }
                }
            }
        }
        itemsIndexed(orden, key = { _, q -> "p:$q" }) { j, q ->
            val nueva = remember { q in cambio.nacen }; val nace = remember { nueva && Cabina.sel != "s:$q" }; val i = ids.indexOf(q); if (i >= 0) Box(va(nueva)) { Naciendo(nace) { Trozo(sk, lv, pl, ids, i, j == orden.lastIndex, color, mu, pos, ancho) } }
        }
        item("mas") {
            Row(va().fillMaxWidth().spot("cab-anadir").semantics { contentDescription = "Añadir canciones"; role = Role.Button }.press(.98f, feel = true) { Cabina.anadir = true }.heightIn(min = 64.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).drawBehind { drawRoundRect(ink(.34f), Offset(density, density), Size(size.width - 2 * density, size.height - 2 * density), CornerRadius(12 * sk.round * density), Stroke(1.6f * density, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * density, 5 * density)))) }, contentAlignment = Alignment.Center) { Dibuja(Dib.SUMA, 22f, p.fg) }
                T("Añadir canciones", 16f * sk.tk, p.fg, Modifier.padding(horizontal = 12.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
            }
        }
        item("resto") { Column(va().fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 18.dp)) { DelRemix(sk, lv, pl, ids, color) } }
    }
}

/** Lo que ha cambiado en la lista: si solo entran trozos, nacen creciendo y empujan a los de debajo (si uno nace ya abierto, entero); si se van o cambian de orden, los demás se deslizan. */
private class QueCambia(antes: List<String>, ahora: List<String>) {
    private val entran = ahora.size > antes.size && ahora.filter { it in antes } == antes
    var nacen: Set<String> = if (entran) ahora.toSet() - antes.toSet() else emptySet(); private set
    var desliza by mutableStateOf(antes != ahora && !entran); private set
    /** Ya ha pasado: al volver a verlos, están y ya. */
    fun pasa() { nacen = emptySet(); desliza = false }
}
/** Uno recién puesto crece desde nada; los demás, como están. */
@Composable
private fun Naciendo(nace: Boolean, contenido: @Composable () -> Unit) {
    if (nace) { val ya = remember { mutableStateOf(false) }; LaunchedEffect(Unit) { ya.value = true }; Abre(ya.value, contenido) } else contenido()
}

/** Un trozo (abierto, con todo lo suyo) y, debajo, cómo pasa al siguiente. */
@Composable
private fun Trozo(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, i: Int, ultimo: Boolean, color: (String) -> Color, mu: Mudanza, pos: () -> Double, ancho: Float) {
    val p = sk.pal; val q = ids[i]; val s = pl.order[i]; val abierta = Cabina.sel == "s:$q"; val x = animateFloatAsState(if (abierta) 1f else 0f, tween(Mov.ms(lv, 240)), label = "abierta"); val moviendo = mu.lleva.isNotEmpty(); val hueco = mu.lleva == q
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().drawBehind {
            val r = CornerRadius(22 * sk.round * density); val a = x.value; if (a > 0f) drawRoundRect(ink(.06f), cornerRadius = r, alpha = a)
            if (hueco) drawRoundRect(ink(.3f), Offset(2 * density, 2 * density), Size(size.width - 4 * density, size.height - 4 * density), CornerRadius(20 * sk.round * density), Stroke(1.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * density, 6 * density))))
        }) {
            val n = ids.size; val vez = remember(ids, i) { Piezas.vez(ids, i) }; val dice = remember(pl, i) { Cabina.dice(i) }
            FilaTrozo(sk, lv, q, s.title, loQueDice(sk, pl, i, ancho), Cabina.trozoPv == q && Cabina.pvState == "sonando", Modifier.graphicsLayer { alpha = if (hueco) 0f else 1f }.spot("cab-c-$i")
                .semantics(mergeDescendants = true) {
                    contentDescription = "Trozo ${i + 1} de $n: ${s.title}" + (if (vez.second > 1) ", la vez ${vez.first} de ${vez.second}" else "") + ". $dice"; stateDescription = if (abierta) "Abierto" else "Cerrado"
                    customActions = listOfNotNull(if (i > 0) CustomAccessibilityAction("Subir") { Cabina.move(i, -1); true } else null, if (i < n - 1) CustomAccessibilityAction("Bajar") { Cabina.move(i, 1); true } else null,
                        CustomAccessibilityAction("Que salga otra vez") { Cabina.otraVez(i); true }, if (n > Cabina.MIN) CustomAccessibilityAction("Quitar") { Cabina.remove(i); true } else null)
                }.press(.985f, feel = true) { Cabina.select("s:$q") }.pointerInput(q) {
                    // (con el dedo quieto en el asa, este también cree que empieza y, al moverse, que se cancela: sin [mio] lo soltaba)
                    var mio = false; val deja = { if (mio) { mio = false; mu.suelta() } }
                    detectDragGesturesAfterLongPress(onDragStart = { mio = mu.coge(q) }, onDragEnd = deja, onDragCancel = deja) { c, v -> c.consume(); if (mio) mu.mueve(v.y) }
                },
                Modifier.spot("cab-asa-$i").pointerInput(q) { awaitEachGesture { val a = awaitFirstDown(); a.consume(); if (mu.coge(q)) { drag(a.id) { c -> mu.mueve(c.positionChange().y); c.consume() }; mu.suelta() } } })
            Abre(abierta) { PanelTrozo(sk, lv, pl, ids, i, color(q), pos) }
        }
        // (mientras se mueve uno, los pasos no se ven: serán otros)
        val va = animateFloatAsState(if (moviendo) 0f else 1f, tween(Mov.ms(lv, 180)), label = "pasos")
        if (ultimo) Spacer(Modifier.fillMaxWidth().height(44.dp).drawBehind { val c = 32 * density; drawLine(color(q), Offset(c, if (abierta) 0f else -8 * density), Offset(c, size.height + 8 * density), 2.4f * density, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(1f, 7 * density)), alpha = .6f * va.value) })
        else if (i < pl.trans.size) Union(sk, lv, pl, ids, i, color(q), color(ids[i + 1]), abierta, { va.value }, !moviendo, pos)
        else Spacer(Modifier.height(44.dp))
    }
}

/** Lo que se lee debajo de su nombre; si no cabe entero, sin los compases. */
@Composable
private fun loQueDice(sk: Skin, pl: NovaRemix.Plan, i: Int, ancho: Float): String {
    val todo = remember(pl, i) { Cabina.dice(i) }; val cabe = tamQueCabe(todo, style(40f, sk.pal.muted, lh = 1.3f), ancho - 146f, 14f * sk.tk) > 14f * sk.tk - .01f
    return if (cabe) todo else remember(pl, i) { Cabina.dice(i, true) }
}

/** El renglón de un trozo: su portada (con sus barritas, si es el que suena), su canción, qué parte es y el asa para moverlo. */
@Composable
private fun FilaTrozo(sk: Skin, lv: Int, q: String, titulo: String, dice: String, suena: Boolean, modifier: Modifier, asa: Modifier = Modifier) = Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    val p = sk.pal; val v = animateFloatAsState(if (suena) 1f else 0f, tween(Mov.ms(lv, 260)), label = "suena")
    Box(Modifier.size(48.dp).clip(sk.r(12f)), contentAlignment = Alignment.Center) {
        HCover(remember(q) { Inicio.cover(Lib.byId(Piezas.de(q))) }, sk, Modifier.fillMaxSize(), 18f)
        if (suena || v.value > 0f) { Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = v.value }.background(Color.Black.copy(alpha = .5f))); Sonando(Color.White, suena, Modifier.size(20.dp, 18.dp).graphicsLayer { alpha = v.value }) }
    }
    Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
        T(titulo.trim(), 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
        T(dice, 14f * sk.tk, p.muted, lh = 1.3f, maxLines = 1)
    }
    Box(asa.size(44.dp, 64.dp), contentAlignment = Alignment.Center) { Dibuja(Dib.ASIDERO, 22f, p.muted) }
}
