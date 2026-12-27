package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 · La barra de abajo: la canción que suena en una sola fila (con por dónde va en una raya fina arriba) y las pestañas.
 * Deslizar la canción a un lado la cambia, subirla abre el reproductor siguiendo al dedo, y dejar el dedo saca sus opciones;
 * lo demás (aleatorio, repetir, dormir, la barra del tiempo) está en el reproductor.
 */
internal object Bar {
    var track by mutableStateOf<UiTrack?>(null)
    var playing by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf("off")
    var sleep by mutableStateOf("")
    var live by mutableStateOf(false)
    /** Hacia dónde entró la canción nueva (1: siguiente, −1: anterior), para su movimiento. */
    var dir = 1
    var pos by mutableDoubleStateOf(0.0)
    var dur by mutableDoubleStateOf(0.0)
    /** Lo de abajo del todo del móvil (la raya de gestos o sus botones), en «px» de CSS. */
    var inset by mutableDoubleStateOf(0.0)
    /** (para las pruebas) dónde está ahora cada cosa con nombre ([spot]), en píxeles de la pantalla: x, y, ancho, alto. */
    val rects: Map<String, FloatArray> get() = EnSitio.todos()
    /** 6.2 · Dónde está, en píxeles de la ventana: el borde de arriba de la barra y la portada pequeña (x, y, ancho, alto),
     *  para que el reproductor salga de ahí y la portada vuele de una a otra. */
    @Volatile var topWin = 0f
    @Volatile var coverWin: FloatArray? = null
    /** El alto de la fila de la canción (en «px» de CSS). Con «Más limpia», en «Ahora» no sale: la canción la lleva la pantalla. */
    fun cancion(pantalla: String = UiState.screen): Float = if (Diseno.limpia && pantalla == "inicio") 0f else fila
    val fila: Float get() = if (Uso.big) 72f else 62f
    /** El de las pestañas, sin lo de abajo del todo del móvil. */
    val NAV: Float get() = if (Uso.big) 56f else if (Diseno.limpia) 52f else 54f
    /** Lo que ocupa la barra debajo de la pantalla [pantalla] (con dos columnas, solo las pestañas). */
    fun alto(pantalla: String = UiState.screen): Float = Dos.playerH(pantalla) + NAV
}

/** Una pestaña de la barra de abajo. */
internal class Pestana(val id: String, val nombre: String, val dib: Dibujo)
internal val TABS = listOf(Pestana("inicio", "Ahora", Dib.AHORA), Pestana("buscar", "Buscar", Dib.BUSCAR), Pestana("biblioteca", "Música", Dib.MUSICA),
    Pestana("karaoke", "Karaoke", Dib.CANTA), Pestana("listas", "Listas", Dib.LISTAS), Pestana("tu", "Tú", Dib.TU))

private val EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** (para las pruebas) le pone nombre a algo, para saber dónde está ([Bar.rects]). Solo se mira cuando se pregunta: que se mueva no cuesta nada. */
internal fun Modifier.spot(name: String): Modifier = this then Sitio(name)
private data class Sitio(val nombre: String) : ModifierNodeElement<EnSitio>() {
    override fun create() = EnSitio(nombre)
    override fun update(node: EnSitio) = node.llama(nombre)
    override fun InspectorInfo.inspectableProperties() { name = "spot"; value = nombre }
}
/**
 * Algo con nombre, mientras está en la pantalla (en una lista larga, lo que no se ve no está). Al salir de una lista y volver, Compose lo aprovecha tal cual, sin
 * colocar otra vez lo de dentro (onPlaced no llega): entonces se sabe dónde está cuando se dibuja.
 */
private class EnSitio(private var nombre: String) : Modifier.Node(), LayoutAwareModifierNode, DrawModifierNode {
    private var donde: LayoutCoordinates? = null
    override fun onAttach() = entra()
    override fun onDetach() { sale(); donde = null }
    override fun onPlaced(coordinates: LayoutCoordinates) { donde = coordinates }
    override fun ContentDrawScope.draw() { if (donde == null) donde = requireLayoutCoordinates(); drawContent() }
    fun llama(n: String) { if (n != nombre) { if (isAttached) sale(); nombre = n; if (isAttached) entra() } }
    private fun entra() { hay.getOrPut(nombre) { ArrayList(1) }.add(this) }
    private fun sale() { val l = hay[nombre] ?: return; l.remove(this); if (l.isEmpty()) hay.remove(nombre) }
    private fun mide(): FloatArray? = try { donde?.takeIf { it.isAttached }?.let { c -> val o = c.localToScreen(Offset.Zero); floatArrayOf(o.x, o.y, c.size.width.toFloat(), c.size.height.toFloat()) } } catch (ignored: Throwable) { null }
    companion object {
        private val hay = HashMap<String, ArrayList<EnSitio>>()
        /** Dónde está cada una. Si dos se llaman igual (una pantalla que se va y la que llega), la última en llegar. */
        fun todos(): Map<String, FloatArray> { val r = HashMap<String, FloatArray>(); for ((n, l) in hay) l.asReversed().firstNotNullOfOrNull { it.mide() }?.let { r[n] = it }; return r }
    }
}

/** La barra entera, pegada abajo (con el hueco de los botones del móvil debajo de las pestañas). */
@Composable
internal fun NatBar(sk: Skin, bottomInset: Float, navOnly: Boolean = false) {
    Column(Modifier.fillMaxWidth().onGloballyPositioned { c -> Bar.topWin = c.positionInWindow().y }.background(sk.pal.barBg)) {
        // (6.2 beta 7 · con dos columnas, solo las pestañas: la canción y sus botones están en el reproductor, a la derecha)
        if (!navOnly) {
            // (con «Más limpia», al ir a «Ahora» se recoge detrás de las pestañas, y al salir vuelve a subir)
            val hay = Bar.cancion() > 0f; val k = animateFloatAsState(if (hay) 1f else 0f, tween(Mov.ms(Mov.nivel(), 320), easing = CURVA), label = "cancion")
            val fuera by remember { derivedStateOf { k.value < .002f } }
            if (hay || !fuera) Box(Modifier.fillMaxWidth().clipToBounds().layout { m, c -> val q = m.measure(c); layout(q.width, (q.height * k.value).roundToInt()) { q.place(0, 0) } }) { Cancion(sk) }
        }
        Pestanas(sk, bottomInset, navOnly)
    }
}

// ================================================================ la canción
/** Lo que se ha llevado el dedo a un lado (para cambiar de canción). */
internal class Arrastre { val x = Animatable(0f) }

/** Sigue al dedo, un poco menos que él, y se apaga cuanto más lejos. */
internal fun Modifier.sigueDedo(a: Arrastre): Modifier = graphicsLayer { val x = a.x.value; if (x != 0f) { translationX = x * .6f; alpha = 1f - min(.6f, abs(x) / (300f * density)) } }

/** Deslizar a un lado cambia de canción (si en «Gestos» no se ha elegido que no haga nada). */
@Composable
internal fun Modifier.deslizaCancion(a: Arrastre, activo: Boolean = true): Modifier {
    val cs = rememberCoroutineScope(); val on = activo && Uso.lados == "cambiar" && Bar.track != null
    return pointerInput(on) {
        if (!on) return@pointerInput
        fun vuelve() { cs.launch { a.x.animateTo(0f, spring(dampingRatio = .6f, stiffness = 500f)) } }
        detectHorizontalDragGestures(onDragCancel = { vuelve() }, onDragEnd = {
            val d = a.x.value / density
            if (abs(d) > 50f) { Toque.tick(); cs.launch { a.x.snapTo(0f) }; Nativo.onUi(if (d < 0) "next" else "prev", JSONObject()) } else vuelve()   // (la nueva entra desde ese lado, con su movimiento de siempre)
        }) { ch, dx -> if (!Nativo.lite()) { ch.consume(); cs.launch { a.x.snapTo(a.x.value + dx) } } }
    }
}

@Composable
private fun Cancion(sk: Skin) {
    val p = sk.pal; val cs = rememberCoroutineScope(); val t = Bar.track; val g = Uso.big; val dedo = remember { Arrastre() }; val entra = entrante(t)
    DisposableEffect(Unit) { onDispose { Bar.coverWin = null } }
    val abre = { Nativo.onUi("np-open", JSONObject()) }; val opciones = { if (t != null) { Nativo.haptic(longArrayOf(0, 12)); MenuCancion.open(t.id) } }
    Box(Modifier.fillMaxWidth().height(Bar.fila.dp).spot("bar-cancion")
        // 6.2 · subir la barra con el dedo abre el reproductor siguiéndolo (soltarlo decide, según dónde y lo rápido)
        .pointerInput(Unit) {
            var on = false; var v = 0f; var lastT = 0L
            detectVerticalDragGestures(
                onDragStart = { on = false; v = 0f; lastT = android.os.SystemClock.uptimeMillis() },
                onDragEnd = { if (on) { on = false; NpMove.release(cs, v, density) } },
                onDragCancel = { if (on) { on = false; NpMove.release(cs, 0f, density) } }
            ) { ch, dy ->
                if (!on) { if (dy < 0f && Uso.arriba == "abrir" && Player.has() && !Ventanas.npOpen && NpMove.startDrag()) on = true else return@detectVerticalDragGestures }
                val now = android.os.SystemClock.uptimeMillis(); val dt = maxOf(1L, now - lastT); lastT = now
                val vv = dy / density / dt; v = if (v != 0f) v * 0.35f + vv * 0.65f else vv
                ch.consume(); NpMove.dragBy(cs, dy)
            }
        }
        // por dónde va, en una raya arriba del todo (solo se vuelve a pintar ella)
        .drawBehind {
            val d = Bar.dur; val f = if (Bar.live) 1f else if (d > 0) (Bar.pos / d).toFloat().coerceIn(0f, 1f) else 0f; val w = size.width * f
            drawRect(p.line, size = Size(size.width, density))
            if (w > 0f) drawRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, w), size = Size(w, 2.5f * density))
        }) {
        Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 10.dp).deslizaCancion(dedo), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().spot("bar-track").sigueDedo(dedo).semantics(mergeDescendants = true) {
                contentDescription = if (t != null) "Abrir el reproductor" else "Nada sonando"; role = Role.Button; onClick { abre(); true }
                if (t != null) customActions = listOf(CustomAccessibilityAction("Opciones de la canción") { opciones(); true })
            }.pointerInput(t?.id) { detectTapGestures(onLongPress = { opciones() }) { abre() } }, contentAlignment = Alignment.CenterStart) {
                // (9.0 · la de antes sale por el otro lado mientras entra la nueva)
                if (entra.anda) entra.antes?.let { a -> LaCancion(a, a.artist, sk, g, Modifier.graphicsLayer { pasoFuera(entra.k, 30f * density) }, Modifier.graphicsLayer { pasoFuera(entra.k, 22f * density) }) }
                // 6.2 beta 6 · la siguiente (si se ha pedido verla en «Lo que se ve»)
                val sig = if (t != null && Uso.info("next")) Uso.nextTrack() else null
                LaCancion(t, if (sig != null) "Después, ${sig.title}" else t?.artist ?: "Gira el disco o pídele algo a ${Nova.name()}", sk, g,
                    Modifier.onGloballyPositioned { c -> val o = c.positionInWindow(); Bar.coverWin = floatArrayOf(o.x, o.y, c.size.width.toFloat(), c.size.height.toFloat()) }.graphicsLayer { pasoIn(entra.k, 26f * density) },
                    Modifier.graphicsLayer { pasoIn(entra.k, 16f * density) })
            }
            val lado = if (g) 50f else 44f; val ic = if (g) 27f else 23f
            if (t != null && !Bar.live) Box(Modifier.size(lado.dp).spot("bar-like").semantics { contentDescription = if (t.liked) "Quitar de favoritas" else "Me gusta"; role = Role.Button }
                .press(.86f, feel = true) { Nativo.onUi("like", JSONObject().put("id", t.id)) }, contentAlignment = Alignment.Center) { HeartIco(Dib.CORAZON, t.liked, t.id, ic, p.accent, p.fg, lado) }
            val pl = Bar.playing
            Box(Modifier.size(if (g) 54.dp else 44.dp).spot("bar-toggle").semantics { contentDescription = if (pl) "Pausar" else "Reproducir"; role = Role.Button }.press(.9f, feel = true) { Nativo.onUi("toggle", JSONObject()) }
                .clip(CircleShape).aColor(p, 120f), contentAlignment = Alignment.Center) { PlayPausa(pl, if (g) 25f else 20f, p.onAccent) }
            if (t != null) {
                // (al pasar a la siguiente, el dibujo sale hacia la derecha y vuelve a entrar por la izquierda)
                val paso = remember { Animatable(1f) }
                Box(Modifier.size(lado.dp).spot("bar-next").clipToBounds().semantics { contentDescription = "Siguiente"; role = Role.Button }
                    .press(.86f, feel = true) { if (Mov.nivel() > 0) cs.launch { paso.snapTo(0f); paso.animateTo(1f, tween(360, easing = EASE)) }; Nativo.onUi("next", JSONObject()) }, contentAlignment = Alignment.Center) {
                    Dibuja(Dib.SIG, ic, p.fg, Modifier.graphicsLayer { val x = paso.value; if (x < 1f) { translationX = (if (x < .5f) x * 2f else (x - 1f) * 2f) * 24 * density; alpha = abs(2f * x - 1f) } })
                }
            }
        }
    }
}

/** La portada, el título y, debajo, [linea]. */
@Composable
private fun LaCancion(t: UiTrack?, linea: String, sk: Skin, g: Boolean, mTapa: Modifier, mTexto: Modifier) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(mTapa) { Cover(t ?: UiTrack("", "", "", "", "", 0.0, 0.0, 0, 0.0, false, false, false, false, false, 280f), sk, if (g) 50f else 44f, 10f) }
    Column(mTexto.weight(1f)) {
        // 8.1 · un título largo no se corta con «…»: pasa despacio de lado a lado (no con «Animaciones: Ninguna»)
        T(t?.title ?: "Nada sonando", 15.5f * sk.tk, sk.pal.fg, if (t != null && !Nativo.lite()) Modifier.marquesina() else Modifier, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
        T(linea, 13.5f * sk.tk, sk.pal.muted, lh = 1.3f, maxLines = 1)
    }
}

// ================================================================ las pestañas
@Composable
private fun Pestanas(sk: Skin, bottomInset: Float, navOnly: Boolean) {
    val p = sk.pal; val limpia = Diseno.limpia; val padL = if (navOnly) Dos.padL else 0f
    // 6.2 beta 6 · en el orden que se haya elegido, y solo las que se ven
    val l = Uso.tabs(); val cada = ((if (navOnly) Dos.leftW - padL else LocalConfiguration.current.screenWidthDp.toFloat()) / l.size)
    // (el nombre más largo cabe siempre: con muchas pestañas, un móvil estrecho y la letra grande, encoge)
    val letra = min(12.5f * sk.tk, (cada - 4f) / (l.maxOf { it.nombre.length } * .56f))
    Row(Modifier.fillMaxWidth().padding(start = padL.dp).height((Bar.NAV + bottomInset).dp).padding(bottom = (bottomInset + if (limpia) 0f else 4f).dp)) {
        for (t in l) {
            val cur = UiState.screen == t.id
            // 6.2 · al elegirla, su icono da un saltito
            val salto = remember { Animatable(0f) }; var antes by remember { mutableStateOf(cur) }
            LaunchedEffect(cur) { if (cur && !antes && !Nativo.lite()) { salto.snapTo(0f); salto.animateTo(1f, tween(380, easing = EASE)) }; antes = cur }
            // (se anima cuánto está elegida, no el color: así va a la par si a la vez cambian los colores de la app)
            val puesta by animateFloatAsState(if (cur) 1f else 0f, tween(220), label = "puesta"); val tinta = lerp(p.muted, p.accent, puesta); val letras = lerp(p.muted, p.fg, puesta)
            Column(Modifier.weight(1f).fillMaxHeight().spot("tab-${t.id}").semantics { contentDescription = t.nombre; role = Role.Tab; selected = cur }.press(.94f, feel = true) { Nativo.onUi("tab", JSONObject().put("view", t.id)) },
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                Dibuja(t.dib, if (limpia) Uso.sz(24f, 1.15f) else Uso.sz(21f, 1.2f), tinta, Modifier.graphicsLayer {
                    val x = salto.value; if (x in .001f..(.999f)) { val b = sin(x * PI).toFloat(); translationY = -5 * density * b; scaleX = 1f + .18f * b; scaleY = scaleX }
                })
                if (!limpia) T(t.nombre, letra, letras, weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1)
            }
        }
    }
}

// ================================================================ piezas
/** Una barra como la «range» de la web: carril de 6, relleno de color hasta donde va y la bolita blanca con su halo.
 *  6.2 · mientras la arrastras, la bolita crece un poco. */
@Composable
internal fun Range(sk: Skin, frac: Float, held: Boolean = false) {
    val p = sk.pal
    val grow by animateFloatAsState(if (held && !Nativo.lite()) 1f else 0f, tween(160), label = "g")
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val h = 6.dp.toPx(); val y = (size.height - h) / 2; val th = 8.dp.toPx()
        val cx = th + frac * (size.width - 2 * th)
        drawRoundRect(if (p.light) ink(0.13f) else Color.White.copy(alpha = .13f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        if (cx > 0f) drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, size.width), Offset(0f, y), Size(cx, h), CornerRadius(h / 2))
        val c = Offset(cx, size.height / 2)
        val k = 1f + 0.25f * grow
        drawCircle(p.accent.copy(alpha = 0.55f), (8.dp.toPx() + 6.dp.toPx()) * k, c, alpha = 0.35f + 0.2f * grow)
        drawCircle(p.wash, (8.dp.toPx() + 4.dp.toPx()) * k, c)
        drawCircle(Color.White, 8.dp.toPx() * k, c)
    }
}

/** 8.1 · Un texto de una línea que no cabe pasa de lado a lado, despacio y sin parar (si cabe, se queda quieto). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun Modifier.marquesina(): Modifier = this.basicMarquee(iterations = Int.MAX_VALUE)
