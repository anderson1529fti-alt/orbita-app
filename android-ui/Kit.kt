package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

/** Las piezas que usan todas las pantallas: lo que hace que se vuelvan a leer los ajustes ([Ver]), las notas, las opciones y los dibujos ([Dib]). */

/** Lo que cambia en estas pantallas (cada vez que se toca algo, se vuelven a leer los ajustes). */
object Ver {
    var n by androidx.compose.runtime.mutableIntStateOf(0); private set
    fun bump() { android.os.Handler(android.os.Looper.getMainLooper()).post { n++ } }
    /** 9.0 · Quien lo llama se vuelve a pintar con cada cambio de los ajustes o del despertador (recibir el número sin usarlo no vale: Compose se lo salta). */
    fun mira(): Int = n + Alarma.ver
}

/** (que lo que está debajo no se toque) */
internal fun Modifier.pointerBlock(): Modifier = this.clickable(MutableInteractionSource(), null) { }

@Composable internal fun Note(t: String, sk: Skin, modifier: Modifier = Modifier, color: Color? = null) = T(t, 13.44f * sk.tk, color ?: sk.pal.muted, modifier)

/** Varias opciones pegadas, una marcada («seg»). Con «stretch», a todo lo ancho y repartidas. [fondo]: el del recuadro (en lo que va siempre a oscuras, el suyo). */
@Composable
internal fun Seg(opts: List<Pair<String, String>>, cur: String, sk: Skin, modifier: Modifier = Modifier, stretch: Boolean = false, padH: Dp = 14.dp, fondo: Color = hole(0.3f), onPick: (String) -> Unit) =
    SegPill(opts.size, opts.indexOfFirst { it.first == cur }, sk, modifier, stretch, padH, fondo, { opts[it].second }) { onPick(opts[it].first) }

/**
 * 8.1 · Las opciones pegadas de toda la app (las de Ajustes, las duraciones de la mezcla, los filtros de «Mi música»…):
 * redondeadas como los interruptores y las opciones de al lado (antes, un recuadro con rayas entre ellas y la marcada
 * cuadrada). La marcada es una píldora que se desliza hasta la que tocas, y al tocarlas se hunden y rebotan como los
 * botones. Con las esquinas «suaves» o «rectas» de «Tu Órbita», menos redondeadas, como lo demás.
 */
@Composable
internal fun SegPill(n: Int, sel: Int, sk: Skin, modifier: Modifier = Modifier, stretch: Boolean = false, padH: Dp = 14.dp, fondo: Color = hole(0.3f), label: (Int) -> String, onPick: (Int) -> Unit) {
    val p = sk.pal
    val gap = 3.dp
    val outer = RoundedCornerShape((21f * sk.round).dp)
    val rIn = (18f * sk.round).dp
    // dónde está cada opción (para llevar la píldora), y la píldora: dónde está y su tamaño
    val boxes = remember(n) { arrayOfNulls<androidx.compose.ui.geometry.Rect>(n) }
    var laid by remember { mutableIntStateOf(0) }
    val px = remember { Animatable(0f) }; val py = remember { Animatable(0f) }
    val pw = remember { Animatable(0f) }; val ph = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    var was by remember { mutableIntStateOf(-1) }
    LaunchedEffect(sel, laid) {
        val r = if (sel in 0 until n) boxes[sel] else null
        if (r == null) { shown = false; return@LaunchedEffect }
        val lv = Mov.nivel()
        if (!shown || was == sel || lv == 0) { px.snapTo(r.left); py.snapTo(r.top); pw.snapTo(r.width); ph.snapTo(r.height) }
        else {
            val spec: AnimationSpec<Float> = when (lv) { 1 -> tween(Mov.ms(lv, 260), easing = CURVA); 3 -> spring(0.62f, 420f); else -> spring(0.8f, 520f) }
            launch { px.animateTo(r.left, spec) }; launch { py.animateTo(r.top, spec) }
            launch { pw.animateTo(r.width, spec) }; launch { ph.animateTo(r.height, spec) }
        }
        shown = true; was = sel
    }
    val box = Modifier.clip(outer).background(fondo).border(sk.b, p.line2, outer).padding(sk.b + gap).drawBehind {
        if (shown) { val rr = min(rIn.toPx(), ph.value / 2f); drawRoundRect(p.fg, Offset(px.value, py.value), Size(pw.value, ph.value), CornerRadius(rr, rr)) }
    }
    @Composable fun item(i: Int, m: Modifier) {
        val k by animateFloatAsState(if (i == sel) 1f else 0f, tween(Mov.ms(Mov.nivel(), 200)), label = "seg")
        Box(m.onPlaced { c ->
            val o = c.positionInParent()
            val r = androidx.compose.ui.geometry.Rect(o.x, o.y, o.x + c.size.width, o.y + c.size.height)
            if (boxes.getOrNull(i) != r && i < boxes.size) { boxes[i] = r; laid++ }
        }.press(scale = 0.92f) { onPick(i) }.padding(horizontal = padH, vertical = 7.dp), contentAlignment = Alignment.Center) {
            T(label(i), 13.76f * sk.tk, androidx.compose.ui.graphics.lerp(p.muted, p.bg, k), weight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
    if (stretch) Row(modifier.fillMaxWidth().then(box)) { for (i in 0 until n) item(i, Modifier.weight(1f)) }
    else HFlowTight(modifier.then(box)) { for (i in 0 until n) item(i, Modifier) }
}
/** (en fila, y si no caben, al renglón siguiente; sin huecos) */
@Composable internal fun HFlowTight(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { ms, c ->
        val loose = androidx.compose.ui.unit.Constraints(0, c.maxWidth, 0, androidx.compose.ui.unit.Constraints.Infinity)
        val ps = ms.map { it.measure(loose) }
        var x = 0; var y = 0; var rowH = 0; var w = 0
        val pos = ArrayList<Pair<Int, Int>>()
        for (pl in ps) { if (x > 0 && x + pl.width > c.maxWidth) { x = 0; y += rowH; rowH = 0 }; pos.add(x to y); x += pl.width; w = max(w, x); rowH = max(rowH, pl.height) }
        layout(w, y + rowH) { ps.forEachIndexed { i, pl -> pl.place(pos[i].first, pos[i].second) } }
    }
}

/**
 * El círculo de Nova en grande (la bienvenida, el despertador): su aro de colores que gira y las barras que suben y bajan.
 * (8.3 · en capas: el halo difuminado y el aro se pintan una vez y lo que gira es su capa —el móvil solo la gira, sin
 * volver a difuminar en cada fotograma—; encima, el centro y las barras. Con «menos movimiento», quieto y sin gastar.)
 */
@Composable
internal fun BigAvatar(sk: Skin, side: Float) {
    // (8.4 beta 11) la mascota Nova, si está encendida
    if (Mascota.on()) { Box(Modifier.size(side.dp).spot("nova-grande"), contentAlignment = androidx.compose.ui.Alignment.Center) { NovaMascota((side * 1.75f).dp, Modifier.requiredSize((side * 1.75f).dp), toque = true, claro = sk.pal.light) }; return }
    val p = sk.pal
    val quieto = Nativo.lite() || Nativo.reduceMotion()
    val s = pulso(!quieto, 2)
    fun barra(i: Int): Float { if (quieto) return 14f; val x = (s() - .15f * i) / 1.1f; if (x <= 0f) return 6f; val n = x.toInt(); return 6f + 20f * FastOutSlowInEasing.transform(if (n % 2 == 0) x - n else 1f - (x - n)) }
    val lime = Color(0xFFA3E635); val teal = Color(0xFF21D4A8)
    val halo = remember { Paint() }
    Box(Modifier.size(side.dp)) {
        Canvas(Modifier.matchParentSize().graphicsLayer { rotationZ = s() / 7f % 1f * 360f - 50f }) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val ring = Brush.sweepGradient(listOf(lime, p.accent, p.accent2, teal, lime), ctr)
            drawIntoCanvas { cv ->
                ring.applyTo(size, halo, 0.7f)
                if (halo.asFrameworkPaint().maskFilter == null) halo.asFrameworkPaint().maskFilter = android.graphics.BlurMaskFilter(10.dp.toPx() * 1.7f, android.graphics.BlurMaskFilter.Blur.NORMAL)
                cv.drawCircle(ctr, size.width / 2 + 8.dp.toPx(), halo)
            }
            drawCircle(ring, size.width / 2, ctr)
        }
        Canvas(Modifier.matchParentSize().graphicsLayer { }) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val inner = size.width / 2 - 4.dp.toPx()
            drawCircle(Brush.radialGradient(0f to Color(0xFF2A1F45), 0.7f to Color(0xFF0B0814), 1f to Color(0xFF0B0814), center = Offset(ctr.x - inner + 2 * inner * 0.35f, ctr.y - inner + 2 * inner * 0.30f), radius = 2 * inner * 0.72f), inner, ctr)
            val w = 6.dp.toPx(); val g = 3.dp.toPx()
            var x = ctr.x - (5 * w + 4 * g) / 2
            for (i in 0 until 5) {
                val hp = barra(i).dp.toPx()
                drawRoundRect(p.fg, Offset(x, ctr.y - hp / 2), Size(w, hp), CornerRadius(2.dp.toPx() * sk.round))
                x += w + g
            }
        }
    }
}

/**
 * 8.3 · Las cinco barritas que suben y bajan mientras se busca o se piensa (eran cinco copias iguales). Lo que se mueve
 * se lee al pintar: solo se vuelven a pintar ellas, no lo que las rodea. Con «menos movimiento», quietas y sin gastar.
 */
@Composable
internal fun EqBarras(sk: Skin, modifier: Modifier = Modifier.size(41.dp, 28.dp)) {
    val p = sk.pal
    // (8.4 beta 15 · y tapadas del todo por una ventana, también: no se ven)
    val encima = LocalEncima.current; val quieto = Mov.nivel() == 0 || Tapa.on && !encima; val s = pulso(!quieto)
    Canvas(modifier) {
        val f = if (quieto) null else s()
        val dl = floatArrayOf(0f, 0.3f, 0.6f, 0.15f, 0.45f)
        for (i in 0 until 5) {
            val h = (if (f == null) 14f else { val k = (f + dl[i]) % 1f; 6f + 22f * (0.5f - 0.5f * kotlin.math.cos(k * 2f * Math.PI.toFloat())) }).dp.toPx()
            drawRoundRect(p.grad, Offset(i * 9.dp.toPx(), size.height - h), Size(5.dp.toPx(), h), CornerRadius(3.dp.toPx() * sk.round))
        }
    }
}

// ================================================================ los dibujos
/** 9.0 · Un dibujo de la app nueva, en un cuadro de 24: lo que va en línea y lo que va relleno. */
internal class Dibujo(val linea: String, val lleno: String = "")

/** Los dibujos de Inicio, la barra de abajo, los Ajustes y el Karaoke (todos de la misma mano: línea de 2, puntas redondas). */
internal object Dib {
    /** Un círculo, como trazo. */
    private fun o(x: Float, y: Float, r: Float): String = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val AJUSTES = Dibujo("M4 7h9M18 7h2M4 17h2M11 17h9" + o(15.5f, 7f, 2.4f) + o(8.5f, 17f, 2.4f))
    val MIC = Dibujo("M12 3.5a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
    val MANDA = Dibujo("M12 19V5.5M6 11l6-6 6 6")
    val PARA = Dibujo("", "M8.6 6.6h6.8a2 2 0 0 1 2 2v6.8a2 2 0 0 1-2 2H8.6a2 2 0 0 1-2-2V8.6a2 2 0 0 1 2-2z")
    val BAJA = Dibujo("M6 9.5l6 6 6-6")
    val ATRAS = Dibujo("M15 5l-7 7 7 7")
    val SIGUE = Dibujo("M9 5l7 7-7 7")
    val SUMA = Dibujo("M12 5v14M5 12h14")
    val OTRAS = Dibujo("M19.5 12a7.5 7.5 0 1 1-2.3-5.4M19.5 3.5v4h-4")
    val MAS = Dibujo("", o(12f, 5f, 1.9f) + o(12f, 12f, 1.9f) + o(12f, 19f, 1.9f))
    val PLAY = Dibujo("", "M8 5.2v13.6a.8.8 0 0 0 1.22.68l11-6.8a.8.8 0 0 0 0-1.36l-11-6.8A.8.8 0 0 0 8 5.2z")
    val PAUSA = Dibujo("", "M7.8 5h1.4a1.3 1.3 0 0 1 1.3 1.3v11.4a1.3 1.3 0 0 1-1.3 1.3H7.8a1.3 1.3 0 0 1-1.3-1.3V6.3A1.3 1.3 0 0 1 7.8 5zM14.8 5h1.4a1.3 1.3 0 0 1 1.3 1.3v11.4a1.3 1.3 0 0 1-1.3 1.3h-1.4a1.3 1.3 0 0 1-1.3-1.3V6.3A1.3 1.3 0 0 1 14.8 5z")
    val SIG = Dibujo("M18.5 5.5v13", "M5.5 6.2v11.6a.8.8 0 0 0 1.25.66l8.4-5.8a.8.8 0 0 0 0-1.32l-8.4-5.8a.8.8 0 0 0-1.25.66z")
    val ANT = Dibujo("M5.5 5.5v13", "M18.5 6.2v11.6a.8.8 0 0 1-1.25.66l-8.4-5.8a.8.8 0 0 1 0-1.32l8.4-5.8a.8.8 0 0 1 1.25.66z")
    val ALEATORIO = Dibujo("M3.5 7h2.9c2 0 3.4 1 4.4 2.6l2.4 4.8c1 1.6 2.4 2.6 4.4 2.6h2.9M3.5 17h2.9c1.5 0 2.7-.6 3.6-1.6M14 8.6c.9-1 2.1-1.6 3.6-1.6h2.9M18 4.5L20.5 7 18 9.5M18 14.5l2.5 2.5-2.5 2.5")
    val REPITE = Dibujo("M17 3.2l3 3-3 3M20 6.2H8.2A4.2 4.2 0 0 0 4 10.4v.9M7 20.8l-3-3 3-3M4 17.8h11.8a4.2 4.2 0 0 0 4.2-4.2v-.9")
    val CORAZON = "M12 20s-7.5-4.6-7.5-10.2A4.2 4.2 0 0 1 12 7.4a4.2 4.2 0 0 1 7.5 2.4C19.5 15.4 12 20 12 20z"
    val CHARLA = Dibujo("M4.5 6.5a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2H11l-4.5 4v-4a2 2 0 0 1-2-2zM8.5 9h7M8.5 12h4")
    val RULETA = Dibujo("M12 3.5a8.5 8.5 0 1 1-7.8 5.1M4 3.8v5h5" + o(12f, 12f, 2.6f))
    val RADIO = Dibujo("M7.8 7.8a6 6 0 0 0 0 8.4M16.2 7.8a6 6 0 0 1 0 8.4M4.9 4.9a10 10 0 0 0 0 14.2M19.1 4.9a10 10 0 0 1 0 14.2", o(12f, 12f, 2.2f))
    val MEZCLA = Dibujo("M6 4v6M6 15v5M12 4v2M12 11v9M18 4v9M18 18v2M3.5 12.5h5M9.5 8.5h5M15.5 15.5h5")
    val REMIX = Dibujo("M20.5 12A8.5 8.5 0 1 1 12 3.5M17 3v7.5" + o(12f, 12f, 2.5f), o(15.3f, 10.5f, 1.9f))
    val RELOJ = Dibujo("M12 8.5V13l3 2M5 4.5L3 6.5M19 4.5l2 2" + o(12f, 13f, 7.5f))
    /** Vuelta atrás: lo que hace tiempo que no suena. */
    val VUELVE = Dibujo("M4.4 4.6v4.6H9M4.8 9.2A8.1 8.1 0 1 1 3.9 12.6M12 7.8v4.6l3 1.9")
    // las listas de Nova
    val SOL = Dibujo("M12 2.8v2.4M12 18.8v2.4M2.8 12h2.4M18.8 12h2.4M5.5 5.5l1.7 1.7M16.8 16.8l1.7 1.7M18.5 5.5l-1.7 1.7M7.2 16.8l-1.7 1.7" + o(12f, 12f, 4.1f))
    val LUNA = Dibujo("M20 14.3A8.4 8.4 0 0 1 9.7 4a8.4 8.4 0 1 0 10.3 10.3z")
    val RAYO = Dibujo("M13.2 3L5.4 13.4h5.4L10 21l8.4-10.6h-5.8z")
    val OLA = Dibujo("M3 9.2c2-2.5 4-2.5 6 0s4 2.5 6 0 4-2.5 6 0M3 15.4c2-2.5 4-2.5 6 0s4 2.5 6 0 4-2.5 6 0")
    val COCHE = Dibujo("M3.8 16v-3.1l1.9-4.8a2 2 0 0 1 1.9-1.3h8.8a2 2 0 0 1 1.9 1.3l1.9 4.8V16a1 1 0 0 1-1 1H4.8a1 1 0 0 1-1-1zM4.2 12.6h15.6M6.6 17.2v1.6M17.4 17.2v1.6M7.4 14.9h.2M16.4 14.9h.2")
    val COPA = Dibujo("M4.4 5h15.2L12 13.2zM12 13.2v6.3M8.2 19.5h7.6M7.5 8.3h9")
    val ANTES = Dibujo("M12 7.5V12l3 2" + o(12f, 12f, 8.2f))
    // las pestañas
    val AHORA = Dibujo(o(12f, 12f, 8.5f) + o(12f, 12f, 3f))
    val BUSCAR = Dibujo("M20 20l-4.5-4.5" + o(11f, 11f, 6.5f))
    val MUSICA = Dibujo("M9.5 17.5V6l10-2v11.5" + o(7f, 17.5f, 2.5f) + o(17f, 15.5f, 2.5f))
    val CANTA = Dibujo("M14.6 4.2a4.2 4.2 0 1 1 5.2 5.2M13.4 6.1l4.5 4.5M13 8.2L4.6 17.3a1.5 1.5 0 0 0 .1 2a1.5 1.5 0 0 0 2 .1L15.8 11")
    val LISTAS = Dibujo("M4 6h16M4 12h10M4 18h7M17 11v7" + o(15.2f, 18f, 1.8f))
    val TU = Dibujo("M5 20c.6-3.8 3.4-5.5 7-5.5s6.4 1.7 7 5.5" + o(12f, 8f, 4f))
    // los Ajustes
    val SONIDO = Dibujo("M4 12v2M8 9v8M12 5v14M16 8v9M20 11v3")
    val ASPECTO = Dibujo("M12 3.5c4 4.3 6 7.4 6 10a6 6 0 0 1-12 0c0-2.6 2-5.7 6-10z")
    val CASA = Dibujo("M4 11l8-7 8 7v8.5h-5.5V14h-5v5.5H4z")
    val COPIA = Dibujo("M12 4v10M8 10.5l4 4 4-4M4.5 15v4.5h15V15")
    val APP = Dibujo("M12 8v.1M12 11.5V16.5" + o(12f, 12f, 8.5f))
    val BIEN = Dibujo("M5 12.5l4.5 4.5L19 7.5")
    val CRUZA = Dibujo("M4 8.5h13M13.5 4.5l4 4-4 4M20 15.5H7M10.5 11.5l-4 4 4 4")
    val ESTUDIO = Dibujo(I_CABINA); val CHISPA = Dibujo(I_PRODUCTOR)
    val SUBE = Dibujo("M12 18.5V6M6.5 11.5L12 6l5.5 5.5")
    val BAJAR = Dibujo("M12 5.5V18M6.5 12.5L12 18l5.5-5.5")
    val QUITA = Dibujo("M6 6l12 12M18 6L6 18")
    // el Estudio
    val DESHACE = Dibujo("M8 5.5L4.5 9 8 12.5M4.5 9h9a5.5 5.5 0 0 1 0 11H9")
    val ASIDERO = Dibujo("M5 9.5h14M5 14.5h14")
    val TONOS = Dibujo(o(12f, 12f, 8.5f) + o(12f, 12f, 4f), o(18f, 6f, 2.1f) + o(8.9f, 14.5f, 1.7f))
    val LAPIZ = Dibujo("M4.5 19.5l1-4.4L16 4.7a1.7 1.7 0 0 1 2.5 0l.8.8a1.7 1.7 0 0 1 0 2.5L8.9 18.5zM13.9 6.8l3.3 3.3")
    val ESCUDO = Dibujo("M12 3.5l7 2.7v5.3c0 4.3-2.9 7.3-7 9-4.1-1.7-7-4.7-7-9V6.2zM8.8 12l2.3 2.3 4.2-4.4")
    val LLAVE = Dibujo("M11 13l8.5-8.5M16 8l2.5 2.5" + o(8f, 16f, 4f))
    val CEREBRO = Dibujo("M12 5.5c-2-2-6-1.3-6.3 1.8-2.5 1-2.7 4.6-.7 6-.4 3 2.5 4.9 4.7 3.7.9 1.3 2.3 1.3 2.3 0zM12 5.5c2-2 6-1.3 6.3 1.8 2.5 1 2.7 4.6.7 6 .4 3-2.5 4.9-4.7 3.7-.9 1.3-2.3 1.3-2.3 0")
    // el reproductor y el menú de una canción
    val LETRA = Dibujo("M4.5 6h15M7 10.5h10M4.5 15h15M8.5 19.5h7")
    val VIDEO = Dibujo("M4.5 6.5H14A1.8 1.8 0 0 1 15.8 8.3v7.4A1.8 1.8 0 0 1 14 17.5H4.5a1.8 1.8 0 0 1-1.8-1.8V8.3a1.8 1.8 0 0 1 1.8-1.8zM15.8 11l5.5-3v8l-5.5-3")
    val LUEGO = Dibujo("M4 6h15M4 11.5h8M4 17h6", "M14.5 12.6v7.8a.6.6 0 0 0 .92.5l6.1-3.9a.6.6 0 0 0 0-1l-6.1-3.9a.6.6 0 0 0-.92.5z")
    val ALFINAL = Dibujo("M4 6h16M4 11.5h16M4 17h7M17.5 14.2v6M14.5 17.2h6")
    val ALISTA = Dibujo("M4 6h12M4 12h12M4 18h7M18 13v7M14.5 16.5h7")
    val FUERA = Dibujo("M13.5 4.5h6V10.5M19.5 4.5L11 13M17.5 14v4a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 18V8A1.5 1.5 0 0 1 6 6.5h4")
    val APUNTA = Dibujo("M7.5 4h9a1 1 0 0 1 1 1v15l-5.5-4-5.5 4V5a1 1 0 0 1 1-1z")
    val COMPARTE = Dibujo("M4.5 13v5A1.5 1.5 0 0 0 6 19.5h12a1.5 1.5 0 0 0 1.5-1.5v-5M12 3.8V15M7.5 8L12 3.5 16.5 8")
    val VELOZ = Dibujo("M12 14l4.5-4.5M4.6 18.5a9 9 0 1 1 14.8 0")
    val CAMPANA = Dibujo("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 20.5a2 2 0 0 0 4 0")
    val OCULTA = Dibujo("M4 4l16 16M10.6 6.6A9 9 0 0 1 12 6.5c5 0 8.5 5.5 8.5 5.5a15 15 0 0 1-2.4 2.9M7 8.2A15 15 0 0 0 3.5 12s3.5 5.5 8.5 5.5c1.4 0 2.7-.4 3.8-1")
    val BORRA = Dibujo("M4.5 7h15M9 7V4.5h6V7M6.5 7l.9 12.5h9.2L17.5 7M10.3 10.8v5.2M13.7 10.8v5.2")
    val NUNCA = Dibujo("M6 6l12 12" + o(12f, 12f, 8.5f))
    val VINILO = Dibujo(o(12f, 12f, 8.5f) + o(12f, 12f, 3f), o(12f, 12f, 1.1f))
    val QUIEN = Dibujo("M5 20c.6-3.8 3.4-5.5 7-5.5s6.4 1.7 7 5.5" + o(12f, 8f, 4f))
    // el Karaoke
    val ESTRELLA = Dibujo("M12 3.8l2.5 5.2 5.7.7-4.2 3.9 1.1 5.6L12 16.5l-5.1 2.7L8 13.6 3.8 9.7l5.7-.7z")
    val NIVEL = Dibujo("M6 18v-4M12 18V10M18 18V5")
    val GRABA = Dibujo(o(12f, 12f, 8f), o(12f, 12f, 3.6f))
    val CASCOS = Dibujo("M5 13a7 7 0 0 1 14 0M5 13v3.5a1.5 1.5 0 0 0 3 0V14.5a1.5 1.5 0 0 0-3 0M19 13v3.5a1.5 1.5 0 0 1-3 0V14.5a1.5 1.5 0 0 1 3 0")
}

@Composable
internal fun Dibuja(d: Dibujo, size: Float, color: Color, modifier: Modifier = Modifier, sw: Float = 2f) {
    if (d.lleno.isEmpty()) Ico(d.linea, size, color, modifier, sw = sw)
    else if (d.linea.isEmpty()) Ico(d.lleno, size, color, modifier, fill = true)
    else Box(modifier) { Ico(d.linea, size, color, sw = sw); Ico(d.lleno, size, color, fill = true) }
}
