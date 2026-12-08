package __PACKAGE__

import androidx.compose.foundation.basicMarquee
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fase 4, parte 2 · La barra de abajo de la Órbita nativa: la canción que suena, sus botones, la barra del tiempo y las
 * pestañas. Con las medidas exactas de la de siempre (las de su CSS en el móvil, medidas en la web).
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
    /** (para las pruebas) dónde está cada botón en la pantalla, en píxeles: x, y, ancho, alto. */
    val rects = java.util.concurrent.ConcurrentHashMap<String, FloatArray>()
    /** 6.2 · Dónde está, en píxeles de la ventana: el borde de arriba de la barra y la portada pequeña (x, y, ancho, alto),
     *  para que el reproductor salga de ahí y la portada vuele de una a otra. */
    @Volatile var topWin = 0f
    @Volatile var coverWin: FloatArray? = null
    /** El alto que ocupa (en «px» de CSS), sin lo de abajo del todo del móvil. */
    const val PLAYER = 152f
    const val NAV = 60.77f
}

private const val P_PLAY = "M7 4.5v15l13-7.5z"
private const val P_PAUSE = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"
private const val P_PREV = "M6 5h2v14H6zM20 5v14L9 12z"
private const val P_NEXT = "M16 5h2v14h-2zM4 5v14l11-7z"
private const val P_SHUFFLE = "M16 3h5v5M4 20L21 3M21 16v5h-5M15 15l6 6M4 4l5 5"
private const val P_REPEAT = "M17 2l4 4-4 4M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4M21 13v2a3 3 0 0 1-3 3H3"
private const val P_SLEEP = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"
private const val P_HEART = "M12 20s-7.5-4.6-9.2-9.3C1.7 7.5 3.8 4.5 7 4.5c2 0 3.4 1.1 5 3 1.6-1.9 3-3 5-3 3.2 0 5.3 3 4.2 6.2C19.5 15.4 12 20 12 20z"

internal val TABS = listOf(
    Triple("inicio", "Ahora", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"),
    Triple("buscar", "Buscar", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M20 20l-4-4"),
    Triple("biblioteca", "Música", "M9 18V5l12-2v13M3 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M15 16a3 3 0 1 0 6 0a3 3 0 1 0 -6 0"),
    Triple("listas", "Listas", "M3 6h13M3 12h13M3 18h8M18 14v7l4-2"),
    Triple("tu", "Tú", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4 21a8 8 0 0 1 16 0")
)

private val EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** (para las pruebas) apunta dónde se ha dibujado algo. */
internal fun Modifier.spot(name: String): Modifier = this.onGloballyPositioned { c ->
    try { val o = c.localToScreen(Offset.Zero); Bar.rects[name] = floatArrayOf(o.x, o.y, c.size.width.toFloat(), c.size.height.toFloat()) } catch (ignored: Throwable) { }
}

private fun fmtT(s: Double): String {
    if (s.isNaN() || s.isInfinite() || s <= 0) return "0:00"
    val r = Math.round(s)
    return (r / 60).toString() + ":" + (r % 60).toString().padStart(2, '0')
}

/** La barra entera, pegada abajo (con el hueco de los botones del móvil debajo de las pestañas). */
@Composable
internal fun NatBar(sk: Skin, bottomInset: Float, navOnly: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        // (6.2 beta 7 · con dos columnas, solo las pestañas: la canción y sus botones están en el reproductor, a la derecha)
        if (!navOnly) PlayerBlock(sk)
        NavBlock(sk, bottomInset, navOnly)
    }
}

@Composable
private fun PlayerBlock(sk: Skin) {
    val p = sk.pal
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(Bar.PLAYER.dp)
        .onGloballyPositioned { c -> Bar.topWin = c.positionInWindow().y }
        // 6.2 · subir la barra con el dedo abre el reproductor siguiéndolo (como en la web: soltarlo decide, según dónde y lo rápido)
        .pointerInput(Unit) {
            var on = false; var v = 0f; var lastT = 0L
            detectVerticalDragGestures(
                onDragStart = { on = false; v = 0f; lastT = android.os.SystemClock.uptimeMillis() },
                onDragEnd = { if (on) { on = false; NpMove.release(scope, v, density) } },
                onDragCancel = { if (on) { on = false; NpMove.release(scope, 0f, density) } }
            ) { ch, dy ->
                if (!on) { if (dy < 0f && Uso.arriba == "abrir" && Player.has() && !Ventanas.npOpen && NpMove.startDrag()) on = true else return@detectVerticalDragGestures }
                val now = android.os.SystemClock.uptimeMillis(); val dt = maxOf(1L, now - lastT); lastT = now
                val vv = dy / density / dt; v = if (v != 0f) v * 0.35f + vv * 0.65f else vv
                ch.consume()
                NpMove.dragBy(scope, dy)
            }
        }
        .glow(p.glow, 0.dp, 50.dp, (-20).dp, (-30).dp)
        .background(p.barBg)
        .drawBehind {
            // la raya de color de arriba (2 px), que se apaga hacia los lados
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, p.accent, p.accent2, Color.Transparent)), size = Size(size.width, 2.dp.toPx()))
        }
        .padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TrackRow(sk)
            Column(Modifier.fillMaxWidth().height(74.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Controls(sk)
                SeekRow(sk)
            }
        }
    }
}

@Composable
private fun TrackRow(sk: Skin) {
    val p = sk.pal
    val t = Bar.track
    // al cambiar de canción: la portada entra deslizándose y los textos detrás (hacia donde se ha ido)
    val slide = remember { Animatable(0f) }; val fade = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(t?.id) }
    LaunchedEffect(t?.id) {
        if (seen != null && t != null && seen != t.id) {
            slide.snapTo(Bar.dir.toFloat()); fade.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { slide.animateTo(0f, tween(300, easing = EASE)) }
                launch { delay(40); fade.animateTo(1f, tween(280, easing = EASE)) }
            }
        }
        seen = t?.id
    }
    // 6.2 · deslizar la canción a un lado cambia a la siguiente (o a la anterior): la portada y los textos siguen al dedo
    val swipe = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val dens = LocalDensity.current.density
    // (6.2 beta 6 · si en «Gestos» se ha elegido que no haga nada, no se desliza)
    val swipeOn = Uso.lados == "cambiar"
    Row(Modifier.fillMaxWidth().height(56.dp).pointerInput(t?.id, swipeOn) {
        if (!swipeOn) return@pointerInput
        detectHorizontalDragGestures(
            onDragEnd = {
                val d = swipe.value / dens
                if (kotlin.math.abs(d) > 64f && t != null) {
                    // (la nueva entra deslizándose desde ese lado, con su movimiento de siempre)
                    Toque.tick()
                    scope.launch { swipe.snapTo(0f) }
                    Nativo.onUi(if (d < 0) "next" else "prev", org.json.JSONObject())
                } else scope.launch { swipe.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f)) }
            },
            onDragCancel = { scope.launch { swipe.animateTo(0f, tween(200, easing = EASE)) } }
        ) { ch, dx -> if (t != null && !Nativo.lite()) { ch.consume(); scope.launch { swipe.snapTo(swipe.value + dx) } } }
    }.graphicsLayer { translationX = swipe.value * 0.6f; alpha = 1f - minOf(0.6f, kotlin.math.abs(swipe.value) / (300f * dens)) }, verticalAlignment = Alignment.CenterVertically) {
        val open = Modifier.pointerInput(Unit) { detectTapGestures { Nativo.onUi("np-open", org.json.JSONObject()) } }.spot("bar-track")
        Box(open.onGloballyPositioned { c -> val o = c.positionInWindow(); Bar.coverWin = floatArrayOf(o.x, o.y, c.size.width.toFloat(), c.size.height.toFloat()) }
            .graphicsLayer { translationX = slide.value * 26.dp.toPx(); alpha = 1f - kotlin.math.abs(slide.value) }) {
            if (t != null) Cover(t, sk, 56f, 12f)
            else Cover(UiTrack("", "", "", "", "", 0.0, 0.0, 0, 0.0, false, false, false, false, false, 280f), sk, 56f, 12f)
        }
        Spacer(Modifier.width(12.dp))
        Column(open.weight(1f, fill = false).graphicsLayer { translationX = (1f - fade.value) * Bar.dir * 10.dp.toPx(); alpha = fade.value }) {
            // 8.1 · un título largo ya no se corta con «…»: pasa despacio de lado a lado (no con «Animaciones: Ninguna»)
            T(t?.title ?: "Nada sonando", 15f * sk.tk, p.fg, if (t != null && !Nativo.lite()) Modifier.marquesina() else Modifier, weight = FontWeight.ExtraBold, maxLines = 1)
            T(t?.artist ?: "Gira la ruleta o pídele algo a la DJ", 13.44f * sk.tk, p.muted, maxLines = 1)
            // 6.2 beta 6 · la siguiente (si se ha pedido verla en «Información que se ve»)
            val nx = if (t != null && Uso.info("next")) Uso.nextTrack() else null
            if (nx != null) T("DESPUÉS · " + nx.title, 10.4f * Nativo.sysFont, p.faint, family = Mono, weight = FontWeight.SemiBold, ls = 0.06f, maxLines = 1)
        }
        if (t != null && !Bar.live) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(34.dp).semantics { contentDescription = if (t.liked) "Quitar de favoritas" else "Favorita" }.press(0.85f, feel = true) {
                Nativo.onUi("like", org.json.JSONObject().put("id", t.id))
            }, contentAlignment = Alignment.Center) {
                HeartIco(P_HEART, t.liked, t.id, 18f, p.accent, p.muted)
            }
        }
    }
}

@Composable
private fun Controls(sk: Skin) {
    val p = sk.pal
    Row(Modifier.height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Ctrl(sk, "Aleatorio", on = Bar.shuffle) { Ico(P_SHUFFLE, Uso.sz(18f), if (Bar.shuffle) p.accent else p.muted) }
        Ctrl(sk, "Anterior", act = "prev") { Ico(P_PREV, Uso.sz(20f), p.muted, fill = true) }
        PlayBtn(sk)
        Ctrl(sk, "Siguiente", act = "next") { Ico(P_NEXT, Uso.sz(20f), p.muted, fill = true) }
        Ctrl(sk, when (Bar.repeat) { "all" -> "Repetir: toda la lista"; "one" -> "Repetir: esta canción"; else -> "Repetir: no" }, act = "repeat", badge = if (Bar.repeat == "one") "1" else "") {
            Ico(P_REPEAT, Uso.sz(18f), if (Bar.repeat != "off") p.accent else p.muted)
        }
        Ctrl(sk, "Temporizador para dormir", act = "sleep-open", badge = Bar.sleep) { Ico(P_SLEEP, Uso.sz(18f), if (Bar.sleep.isNotEmpty()) p.accent else p.muted) }
    }
}

@Composable
private fun Ctrl(sk: Skin, label: String, act: String = "shuffle", on: Boolean = false, badge: String = "", icon: @Composable () -> Unit) {
    val p = sk.pal
    Box(Modifier.size(Uso.sz(40f, 1.15f).dp).spot("bar-" + act).clip(CircleShape).semantics { contentDescription = label }.press(feel = true) { Nativo.onUi(act, org.json.JSONObject()) }, contentAlignment = Alignment.Center) {
        icon()
        if (badge.isNotEmpty()) T(badge, 9.6f * Nativo.sysFont, if (on || act == "repeat" || act == "sleep-open") p.accent else p.muted, Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 3.dp), family = Mono, weight = FontWeight.ExtraBold, lh = 1f)
    }
}

@Composable
private fun PlayBtn(sk: Skin) {
    val p = sk.pal
    val playing = Bar.playing
    // el icono gira al cambiar de reproducir a pausa (y al revés)
    val turn = remember { Animatable(0f) }
    var was by remember { mutableStateOf(playing) }
    LaunchedEffect(playing) { if (was != playing) { turn.snapTo(1f); turn.animateTo(0f, tween(240)) }; was = playing }
    Box(Modifier.size(46.dp).spot("bar-toggle").glow(p.glow, 23.dp, 26.dp, 0.dp, (-4).dp).clip(CircleShape).background(p.grad)
        .semantics { contentDescription = if (playing) "Pausar" else "Reproducir" }.press(0.9f, feel = true) { Nativo.onUi("toggle", org.json.JSONObject()) },
        contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { rotationZ = turn.value * (if (playing) -90f else 90f); val s = 1f - 0.6f * turn.value; scaleX = s; scaleY = s; alpha = 1f - turn.value }) {
            Ico(if (playing) P_PAUSE else P_PLAY, Uso.sz(22f), p.onAccent, fill = true)
        }
    }
}

@Composable
private fun SeekRow(sk: Skin) {
    val p = sk.pal
    var drag by remember { mutableStateOf<Double?>(null) }
    val dur = Bar.dur
    val pos = drag ?: Bar.pos
    // (6.2 beta 6 · sin los tiempos si se ha quitado «El tiempo» de lo que se ve)
    val times = Uso.info("time")
    Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (times) {
            T(fmtT(pos), 12f * Nativo.sysFont, p.muted, Modifier.widthIn(min = 28.81.dp), family = Mono, maxLines = 1)
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.weight(1f).height(20.dp)
            .semantics { contentDescription = "Posición" }
            .pointerInput(dur) {
                fun at(x: Float): Double { val th = 8.dp.toPx(); return ((x - th) / maxOf(1f, size.width - 2 * th)).coerceIn(0f, 1f) * dur }
                detectTapGestures { o -> if (dur > 0) Nativo.onUi("seek", org.json.JSONObject().put("pos", at(o.x))) }
            }
            .pointerInput(dur) {
                fun at(x: Float): Double { val th = 8.dp.toPx(); return ((x - th) / maxOf(1f, size.width - 2 * th)).coerceIn(0f, 1f) * dur }
                detectHorizontalDragGestures(
                    onDragStart = { o -> if (dur > 0) drag = at(o.x) },
                    onDragEnd = { drag?.let { Nativo.onUi("seek", org.json.JSONObject().put("pos", it)) }; drag = null },
                    onDragCancel = { drag = null }
                ) { ch, _ -> if (dur > 0) { drag = at(ch.position.x); ch.consume() } }
            }) {
            Range(sk, if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f, drag != null)
        }
        if (times) {
            Spacer(Modifier.width(12.dp))
            T(if (Bar.live) "EN VIVO" else fmtT(dur), 12f * Nativo.sysFont, p.muted, Modifier.widthIn(min = 28.81.dp), family = Mono, maxLines = 1)
        }
    }
}

/** Una barra como la «range» de la web: carril de 6, relleno de color hasta donde va y la bolita blanca con su halo.
 *  6.2 · mientras la arrastras, la bolita crece un poco. */
@Composable
internal fun Range(sk: Skin, frac: Float, held: Boolean = false) {
    val p = sk.pal
    val grow by androidx.compose.animation.core.animateFloatAsState(if (held && !Nativo.lite()) 1f else 0f, tween(160), label = "g")
    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
        val h = 6.dp.toPx(); val y = (size.height - h) / 2; val th = 8.dp.toPx()
        val cx = th + frac * (size.width - 2 * th)
        drawRoundRect(ink(0.13f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        if (cx > 0f) drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, size.width), Offset(0f, y), Size(cx, h), CornerRadius(h / 2))
        val c = Offset(cx, size.height / 2)
        val k = 1f + 0.25f * grow
        drawCircle(p.accent.copy(alpha = 0.55f), (8.dp.toPx() + 6.dp.toPx()) * k, c, alpha = 0.35f + 0.2f * grow)
        drawCircle(p.wash, (8.dp.toPx() + 4.dp.toPx()) * k, c)
        drawCircle(Color.White, 8.dp.toPx() * k, c)
    }
}

@Composable
private fun NavBlock(sk: Skin, bottomInset: Float, navOnly: Boolean = false) {
    val p = sk.pal
    // (6.2 beta 7 · con dos columnas, lo de arriba de la barra es esto: hasta donde llegan las ondas de «Intensas»; y se
    //  aparta de la cámara si está a la izquierda)
    Column(Modifier.fillMaxWidth().then(if (navOnly) Modifier.onGloballyPositioned { c -> Bar.topWin = c.positionInWindow().y } else Modifier)
        .background(p.navBg)
        .drawBehind { drawRect(p.line, size = Size(size.width, 1.dp.toPx())) }
        .padding(top = 5.dp, bottom = (4f + bottomInset).dp, start = (16f + if (navOnly) Dos.padL else 0f).dp, end = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(51.77.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // 6.2 beta 6 · en el orden que se haya elegido, y solo las que se ven («Tu forma de usarla»)
            for ((id, label, icon) in Uso.tabs()) {
                val cur = UiState.screen == id
                // 6.2 · al elegirla, su icono da un saltito
                val hop = remember { Animatable(0f) }
                var was by remember { mutableStateOf(cur) }
                LaunchedEffect(cur) { if (cur && !was && !Nativo.lite()) { hop.snapTo(0f); hop.animateTo(1f, tween(380, easing = EASE)) }; was = cur }
                Column(Modifier.weight(1f).height(51.77.dp).spot("tab-" + id).semantics { contentDescription = label }.press(0.96f, feel = true) { Nativo.onUi("tab", org.json.JSONObject().put("view", id)) }
                    .padding(top = 7.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Ico(icon, Uso.sz(20f, 1.2f), if (cur) p.accent else p.muted, Modifier.graphicsLayer {
                        val x = hop.value; if (x in 0.001f..0.999f) { val b = kotlin.math.sin(x * Math.PI).toFloat(); translationY = -4.dp.toPx() * b; scaleX = 1f + 0.16f * b; scaleY = 1f + 0.16f * b }
                    })
                    T(label, 10.88f * Nativo.sysFont, if (cur) p.fg else p.muted, weight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/** 8.1 · Un texto de una línea que no cabe pasa de lado a lado, despacio y sin parar (si cabe, se queda quieto). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun Modifier.marquesina(): Modifier = this.basicMarquee(iterations = Int.MAX_VALUE)
