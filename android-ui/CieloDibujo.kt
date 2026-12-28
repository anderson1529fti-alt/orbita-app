package __PACKAGE__

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Lo que mide el cielo por arriba y por abajo de la curva, en dp: sitio para las portadas y para las horas. */
private const val SOBRA = 36f
private const val PISO = 30f
/** En cuántos puntos se dibuja la curva. */
private const val FINA = 132

// ================================================================ el cielo
private class Estrella9(val x: Float, val y: Float, val r: Float, val fase: Float, val va: Float)
private val ESTRELLAS9 = Random(11).let { r -> List(58) { Estrella9(r.nextFloat(), r.nextFloat().pow(1.35f) * .8f, .45f + r.nextFloat().pow(3) * 1.15f, r.nextFloat() * 6.28f, .5f + r.nextFloat() * 1.2f) } }

/** El cielo de unas horas, de la primera (a la izquierda) a la última: su color, muy pequeño para estirarlo, y cuánto se ven las estrellas en cada sitio. */
internal class CieloDe(desde: Long, seg: Double, tz: TimeZone) {
    private val fuerza = FloatArray(ANCHO)
    val foto: ImageBitmap = run {
        val px = IntArray(ANCHO * ALTO)
        for (i in 0 until ANCHO) {
            val ms = desde + (seg * 1000 * i / (ANCHO - 1)).toLong(); val (sale, pone) = Cielo.sol(ms, tz); val l = Cielo.de(Cielo.hora(ms, tz), sale, pone); fuerza[i] = l.estrellas
            for (j in 0 until ALTO) px[j * ANCHO + i] = Malla.entre(-0x1000000 or l.arriba, -0x1000000 or l.abajo, (j / (ALTO - 1f)).pow(1.25f))
        }
        Bitmap.createBitmap(px, ANCHO, ALTO, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    fun estrellas(x: Float): Float = fuerza[(x * (ANCHO - 1)).roundToInt().coerceIn(0, ANCHO - 1)]
    companion object { private const val ANCHO = 48; private const val ALTO = 24 }
}
internal fun DrawScope.fondo(c: CieloDe, alfa: Float = 1f) = drawImage(c.foto, dstSize = IntSize(size.width.roundToInt() + 1, size.height.roundToInt() + 1), alpha = alfa, filterQuality = FilterQuality.High)
/** Las estrellas, que titilan con [t]. */
internal fun DrawScope.titilan(c: CieloDe, t: Float, alfa: Float = 1f, cuantas: Int = ESTRELLAS9.size) {
    for (k in 0 until cuantas) { val e = ESTRELLAS9[k]; val f = c.estrellas(e.x) * alfa; if (f > .02f) drawCircle(Color.White, e.r * density, Offset(e.x * size.width, e.y * (size.height - PISO * density)), f * (.42f + .4f * sin(t * e.va + e.fase))) }
}

// ================================================================ la curva
private fun conAlfa(rgb: Int, a: Float): Int = ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or (rgb and 0xFFFFFF)
/**
 * La curva [c] (puntos de 0 a 1) en la malla: la cortina de luz que cuelga, que ondea con [t]; su brillo; y la línea, de [ancho] píxeles. Hasta [hasta]
 * (de 0 a 1), y con lo de antes de [ya], que ya ha sonado, apagado. Sobre un fondo [claro], la línea va con sus colores enteros.
 */
internal fun Malla.dibujada(c: FloatArray, w: Float, arriba: Float, suelo: Float, ancho: Float, t: Float, hasta: Float = 1f, ya: Float = 0f, cortina: Float = .5f, brillo: Boolean = true, claro: Boolean = false) {
    val n = c.size; if (hasta <= 0f) return
    fun x(i: Int) = i / (n - 1f)
    fun alto(u: Float): Float { val q = u.coerceIn(0f, 1f) * (n - 1); val i = min(q.toInt(), n - 2); return c[i] + (c[i + 1] - c[i]) * (q - i) }
    fun luz(u: Float) = if (u < ya) .3f else 1f
    // (en la punta, y donde se apaga lo que ya ha sonado, un punto justo ahí)
    val xs = ArrayList<Float>(n + 3); for (i in 0 until n) { val u = x(i); if (u < hasta) { if (ya > 0f && u >= ya && (xs.isEmpty() || xs.last() < ya)) { xs.add(ya - 1e-4f); xs.add(ya) }; xs.add(u) } }; xs.add(hasta)
    if (cortina > 0f) { empieza(); for (u in xs) { val y = alto(u); val r = .7f + .3f * sin(u * 12f + t * .5f) * sin(u * 29f - t * .8f); sigue(u * w, suelo - y * (suelo - arriba), 1f, conAlfa(Senda.tinta(y), cortina * r * luz(u))) }; cortina(suelo) }
    if (brillo) for ((a, f) in BRILLOS) { empieza(); for (u in xs) { val y = alto(u); sigue(u * w, suelo - y * (suelo - arriba), a * ancho, conAlfa(Senda.tinta(y), f * luz(u))) }; acaba() }
    empieza(); for (u in xs) { val y = alto(u); sigue(u * w, suelo - y * (suelo - arriba), ancho, conAlfa(if (claro) Senda.tinta(y) else Malla.entre(-0x1000000 or Senda.tinta(y), -1, .22f), if (u < ya) .42f else 1f)) }; acaba()
}
private val BRILLOS = listOf(7f to .10f, 3.6f to .20f)

/** La curva que se ve: con el dedo, la de verdad; si no, yendo de la que había a la nueva. */
private class Linea9 {
    private var de by mutableStateOf(Velada.curva); private var a by mutableStateOf(Velada.curva); private val k = Animatable(1f)
    /** Dónde está el dedo, de 0 a 1 (nada: no se está dibujando). */
    var dedo by mutableStateOf<Offset?>(null)
    fun ahora(): FloatArray { if (dedo != null) return Velada.curva; val q = k.value; return if (q >= 1f) a else FloatArray(a.size) { de[it] + (a[it] - de[it]) * q } }
    suspend fun ve(c: FloatArray, lv: Int) { if (c === a) return; val x = ahora(); if (lv == 0) { a = c; k.snapTo(1f) } else { k.snapTo(0f); de = x; a = c; k.animateTo(1f, tween(Mov.ms(lv, 440), easing = CURVA)) } }
    /** El dedo se va: de aquí sale hacia la que quede. */
    fun levanta() { a = Velada.curva; dedo = null }
}

// ================================================================ las chispas del dedo
/** Lo que suelta la punta al dibujar: puntos de luz que caen y se apagan. Todo, en píxeles y segundos. */
private class Chispas {
    private val n = 44; private val x = FloatArray(n); private val y = FloatArray(n); private val vx = FloatArray(n); private val vy = FloatArray(n); private val vida = FloatArray(n); private val dura = FloatArray(n); private val col = IntArray(n); private var sig = 0
    private val r = Random(3)
    fun nace(px: Float, py: Float, rgb: Int, d: Float) { val k = sig; sig = (sig + 1) % n; val g = r.nextFloat() * 6.28f; val v = (12f + 46f * r.nextFloat()) * d; x[k] = px; y[k] = py; vx[k] = cos(g) * v; vy[k] = sin(g) * v - 14f * d; dura[k] = .45f + .55f * r.nextFloat(); vida[k] = dura[k]; col[k] = rgb }
    /** Pasan [dt] segundos; si queda alguna. */
    fun pasa(dt: Float, d: Float): Boolean { var hay = false; for (k in 0 until n) if (vida[k] > 0f) { vida[k] -= dt; x[k] += vx[k] * dt; y[k] += vy[k] * dt; vy[k] += 60f * d * dt; vx[k] *= 1f - 1.6f * dt; if (vida[k] > 0f) hay = true }; return hay }
    fun pinta(m: Malla, d: Float) { for (k in 0 until n) if (vida[k] > 0f) { val u = vida[k] / dura[k]; m.raya(x[k], y[k], x[k], y[k], (1.2f + 2.2f * u) * d, conAlfa(Malla.entre(-0x1000000 or col[k], -1, .35f), u * .95f)) } }
}

// ================================================================ todo junto
/** En cuántos sitios de la curva se ve la portada de su canción. */
private fun sitios(anchoDp: Float) = if (anchoDp > 480) 10 else 7
/** Qué canción se ve en cada sitio (−1: ninguna): las que tienen portada y, si son pocas, cualquiera. */
private fun reparte(l: List<Senda.Puesta>, n: Int): IntArray {
    val q = IntArray(n) { -1 }; val fin = l.lastOrNull()?.b ?: return q
    val con = Senda.lucen(l, n) { id -> Lib.byId(id)?.let { Lib.coverFile(it) != null } == true }; val van = if (con.size * 2 >= min(n, l.size)) con else Senda.lucen(l, n) { true }
    for (i in van) q[((l[i].a + l[i].b) / 2 / fin * n).toInt().coerceIn(0, n - 1)] = i
    return q
}

/**
 * 9.0 beta 6 · El cielo donde se dibuja la noche: el de esas horas de verdad, con sus estrellas, y encima la curva, una luz azul donde va tranquila y naranja
 * donde va a tope, con tus canciones puestas en ella como planetas. Se traza con el dedo, y un toque dice qué canción cae ahí. Mientras suena, la de ahora
 * va avanzando por la curva, y lo que ya ha pasado se queda apagado y no se mueve. [estreno]: si aún tiene que dibujarse sola, la primera vez que sale.
 */
@Composable
internal fun CieloDibujo(sk: Skin, lv: Int, alto: Float, estreno: BooleanArray, modifier: Modifier = Modifier) {
    val v = Velada; val d = LocalDensity.current.density; val tz = Memoria.tz; val l = remember { Linea9() }; val sale = remember { Animatable(if (estreno[0]) 0f else 1f) }; val chispas = remember { Chispas() }
    val minuto = v.desde / 60_000; val cielo = remember(minuto / 4, v.largo) { CieloDe(v.desde, v.largo, tz) }; val horas = remember(minuto, v.largo) { Senda.horas(v.desde, v.largo, tz) }; val horasYa by rememberUpdatedState(horas)
    LaunchedEffect(Unit) { snapshotFlow { v.curva }.collectLatest { if (l.dedo == null) l.ve(it, lv) } }
    LaunchedEffect(Unit) { if (sale.value < 1f) { delay(200); sale.animateTo(1f, tween(Mov.ms(lv, 1000), easing = CURVA)); estreno[0] = false } }
    // por dónde va: despacio, y de un salto si se ha cambiado de canción
    val por by remember { derivedStateOf { if (v.viva) (v.va() * 1500).roundToInt() / 1500f else 0f } }; val ya = remember { Animatable(por) }
    LaunchedEffect(por) { if (lv == 0 || abs(por - ya.value) < .008f) ya.snapTo(por) else ya.animateTo(por, tween(Mov.ms(lv, 700), easing = CURVA)) }
    // lo que dice el globo: la hora por la que va el dedo o, al tocar, la canción que cae ahí
    var nombra by remember { mutableStateOf<Pair<Float, String>?>(null) }; LaunchedEffect(nombra) { if (nombra != null) { delay(2600); nombra = null } }
    val dice = remember(v.puestas) { Snapshot.withoutReadObservation { cuentaCurva(v.curva) } }
    BoxWithConstraints(modifier.fillMaxWidth().height(alto.dp).spot("noche-cielo").semantics { contentDescription = dice }.clip(RoundedCornerShape((24 * sk.round).dp)).systemGestureExclusion().pointerInput(Unit) {
        awaitEachGesture {
            val baja = awaitFirstDown(requireUnconsumed = false); baja.consume(); val tope = viewConfiguration.touchSlop; val w = size.width.toFloat(); val arriba = SOBRA * density; val suelo = size.height - PISO * density; var ant: Offset? = null; var hora = -1
            fun en(p: Offset) = Offset((p.x / w).coerceIn(0f, 1f), ((suelo - p.y) / (suelo - arriba)).coerceIn(0f, 1f))
            fun mueve(p: Offset) {
                val q = en(p); val o = ant ?: q; v.pinta(o.x, o.y, q.x, q.y); ant = q; l.dedo = q
                val h = horasYa.count { it.x <= q.x }; if (hora >= 0 && h != hora) Toque.tick(); hora = h
            }
            try {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == baja.id } ?: break
                    if (ant == null && (c.position - baja.position).getDistance() > tope) { nombra = null; Toque.tick(); mueve(baja.position) }
                    if (ant != null) mueve(c.position)
                    if (!c.pressed) { if (ant == null) { val x = en(c.position).x; v.puestas.getOrNull(Senda.cual(v.puestas, x.toDouble()))?.let { q -> Lib.byId(q.id)?.let { t -> Toque.tick(); nombra = x to "${v.cuando(q)}, ${t.title}" } } }; c.consume(); break }
                    c.consume()
                }
            } finally { if (ant != null) { l.levanta(); v.suelta() } }
        }
    }) {
        val w = maxWidth.value * d; val h = alto * d; val arriba = SOBRA * d; val suelo = h - PISO * d; val n = sitios(maxWidth.value)
        fun y(x: Float) = suelo - Senda.altura(l.ahora(), x.toDouble()).toFloat() * (suelo - arriba)
        // el cielo, y las horas
        EnCapas(cielo, { Mov.ms(lv, 500) }) { c, a -> Spacer(Modifier.fillMaxSize().drawBehind { fondo(c, a()) }) }
        val t = pulso(lv > 0, 0)
        Canvas(Modifier.fillMaxSize().graphicsLayer { }) { titilan(cielo, t()) }
        Spacer(Modifier.fillMaxSize().drawBehind { for (x in horas) drawLine(Color.White, Offset(x.x * w, arriba * .4f), Offset(x.x * w, suelo + 4 * d), d, alpha = .09f); drawLine(Color.White, Offset(0f, suelo), Offset(w, suelo), d, alpha = .10f) })
        for (x in horas) key(x.dice) { T(x.dice, 12.5f * min(sk.tk, 1.15f), Color.White.copy(alpha = .7f), Modifier.align(Alignment.BottomStart).padding(bottom = 6.dp).enMedio { x.x * w }, weight = FontWeight.Medium, num = true, maxLines = 1) }
        // hasta dónde llega: solo mientras se dibuja
        val guia = animateFloatAsState(if (l.dedo != null) 1f else 0f, tween(if (l.dedo != null) 160 else 420), label = "guia")
        Guia("A tope", sk, Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 9.dp)) { guia.value }; Guia("Tranquila", sk, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = (PISO + 6).dp)) { guia.value }
        // la curva
        val malla = remember { Malla(4096) }
        Canvas(Modifier.fillMaxSize().graphicsLayer { }) { malla.vacia(); malla.dibujada(Senda.fina(l.ahora(), FINA), w, arriba, suelo, 4.5f * d, t(), sale.value, if (v.viva) ya.value else 0f); drawIntoCanvas { it.nativeCanvas.malla(malla) } }
        // las portadas, en su sitio de la curva
        val cuales = remember(v.puestas, n) { reparte(v.puestas, n) }; val fin = v.puestas.lastOrNull()?.b ?: 1.0
        for (k in 0 until n) key(k) { val i = cuales[k]; val q = v.puestas.getOrNull(i); Planeta9(sk, lv, k, q?.id ?: "", if (q == null) (k + .5f) / n else ((q.a + q.b) / 2 / fin).toFloat(), w, ::y, { sale.value }, { l.dedo != null }, { if (v.viva) ya.value else -1f }) }
        if (v.viva) Ahora9(sk, lv, v.puestas.getOrNull(v.sonadas - 1)?.id ?: "", { ya.value * w }, { y(ya.value) }) { l.dedo != null }
        // la punta que dibuja (el dedo o, la primera vez, ella sola) y lo que suelta
        if (lv > 0) Punta9(chispas, d, { l.dedo?.x ?: sale.value.takeIf { it > 0f && it < 1f } }, { it * w }, ::y)
        Globo9(sk, lv, w, h) { l.dedo?.let { q -> Dicho9(q.x * w, y(q.x), horaDe(v.desde, v.largo, q.x, tz), false) } ?: nombra?.let { (x, s) -> Dicho9(x * w, y(x), s, true) } }
        // (de noche el cielo es casi del color de la hoja: un borde muy fino, para que se vea hasta dónde se dibuja)
        Spacer(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = .09f), RoundedCornerShape((24 * sk.round).dp)))
    }
}

/** La hora por la que va el dedo, de cinco en cinco minutos: «23:40». */
private fun horaDe(desde: Long, seg: Double, x: Float, tz: TimeZone): String { val c = java.util.Calendar.getInstance(tz); c.timeInMillis = ((desde + (seg * 1000 * x).toLong()) / 300_000.0).roundToInt() * 300_000L; return "${c.get(java.util.Calendar.HOUR_OF_DAY)}:${Momento.pad(c.get(java.util.Calendar.MINUTE))}" }
/** La curva, contada para quien no la ve. */
private fun cuentaCurva(c: FloatArray): String {
    fun nivel(y: Float) = if (y > .72f) "a tope" else if (y > .4f) "animada" else "tranquila"
    val i = c.indices.maxByOrNull { c[it] } ?: 0; val x = i / (c.size - 1f)
    return "La curva: empieza ${nivel(c.first())}, lo más alto ${if (x < .2f) "al principio" else if (x > .8f) "al final" else "hacia la mitad"}, y acaba ${nivel(c.last())}. Traza con el dedo para cambiarla."
}

/** Algo que se centra en [x] (en píxeles), mida lo que mida. */
private fun Modifier.enMedio(x: () -> Float): Modifier = layout { m, _ -> val q = m.measure(Constraints()); layout(0, q.height) { q.place((x() - q.width / 2f).roundToInt(), 0) } }
@Composable
private fun Guia(texto: String, sk: Skin, modifier: Modifier, ve: () -> Float) = T(texto, 13f * min(sk.tk, 1.2f), Color.White, modifier.graphicsLayer { alpha = ve() * .8f }, weight = FontWeight.SemiBold, maxLines = 1)

/** Una portada redonda en su sitio [x] de la curva. Al cambiar de canción, una se va y llega la otra; mientras se dibuja, se apartan. */
@Composable
private fun Planeta9(sk: Skin, lv: Int, k: Int, id: String, x: Float, w: Float, y: (Float) -> Float, sale: () -> Float, dibuja: () -> Boolean, ya: () -> Float) {
    val lado = 34f; val entera = lado + 2 * AURA; val r = entera / 2 * LocalDensity.current.density; val px = animateFloatAsState(x, tween(Mov.ms(lv, 440), easing = CURVA), label = "sitio")
    val llega by remember { derivedStateOf { sale() >= px.value } }; val aparta by remember { derivedStateOf { dibuja() } }; val tapa by remember { derivedStateOf { val q = ya(); q >= 0f && abs(px.value - q) * w < r * 1.4f } }; val pasada by remember { derivedStateOf { px.value < ya() } }
    val e = animateFloatAsState(if (!llega || tapa) 0f else 1f, if (lv == 0) tween(0) else spring(.62f, 420f), label = "llega"); val a = animateFloatAsState(if (aparta) .28f else if (pasada) .45f else 1f, tween(if (lv == 0) 0 else 200), label = "aparta")
    Box(Modifier.offset { IntOffset((px.value * w - r).roundToInt(), (y(px.value) - r).roundToInt()) }.size(entera.dp).graphicsLayer { val q = e.value.coerceAtLeast(0f) * (if (aparta) .86f + .14f * a.value else 1f); scaleX = q; scaleY = q; alpha = a.value * min(1f, e.value.coerceAtLeast(0f) * 2f) }) {
        AnimatedContent(id, transitionSpec = { if (lv == 0) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else (scaleIn(tween(Mov.ms(lv, 380), k * 40, easing = REBOTE), .2f) + fadeIn(tween(120, k * 40))) togetherWith (scaleOut(tween(180, k * 40), .5f) + fadeOut(tween(180, k * 40))) using SizeTransform(false) }, label = "planeta") { q ->
            if (q.isEmpty()) Spacer(Modifier.size(entera.dp)) else Portada9(sk, q, lado) { Color(-0x1000000 or Senda.tinta(Snapshot.withoutReadObservation { Senda.altura(Velada.curva, px.value.toDouble()).toFloat() })) }
        }
    }
}
/** Lo que ocupa el aro de luz alrededor de una portada, en dp. Va dentro de su capa: al transparentarla, lo de fuera se cortaría en cuadrado. */
private const val AURA = 8f
/** La portada redonda, con su aro de luz: mide [lado] y, por cada borde, [AURA]. */
@Composable
private fun Portada9(sk: Skin, id: String, lado: Float, aro: () -> Color) {
    val c = remember(id, UiState.tracks) { Inicio.cover(Lib.byId(id)) }
    Box(Modifier.size((lado + 2 * AURA).dp).drawBehind { val q = aro(); val r = lado / 2 * density; drawCircle(q, r + 7 * density, alpha = .16f); drawCircle(q, r + 2.2f * density) }.padding(AURA.dp).clip(CircleShape)) { HCover(c, sk, Modifier.fillMaxSize(), lado * .4f, lado.roundToInt()) }
}
/** La que suena, más grande, por donde va la noche; late mientras no esté en pausa. */
@Composable
private fun Ahora9(sk: Skin, lv: Int, id: String, x: () -> Float, y: () -> Float, dibuja: () -> Boolean) {
    val lado = 46f; val entera = lado + 2 * AURA; val r = entera / 2 * LocalDensity.current.density; val t = pulso(lv > 0 && Bar.playing, 1); val aparta by remember { derivedStateOf { dibuja() } }; val a = animateFloatAsState(if (aparta) .45f else 1f, tween(200), label = "aparta")
    Box(Modifier.offset { IntOffset((x() - r).roundToInt(), (y() - r).roundToInt()) }.size(entera.dp).spot("noche-va").drawBehind { val u = (t() / 2.4f) % 1f; if (lv > 0) drawCircle(Color.White, lado / 2 * density * (1f + .75f * u), alpha = .34f * (1 - u) * (1 - u) * a.value) }.graphicsLayer { alpha = a.value }) {
        AnimatedContent(id, transitionSpec = { (scaleIn(tween(Mov.ms(lv, 420), easing = REBOTE), .4f) + fadeIn(tween(160))) togetherWith (scaleOut(tween(220), .7f) + fadeOut(tween(220))) using SizeTransform(false) }, label = "ahora") { q -> if (q.isEmpty()) Spacer(Modifier.size(entera.dp)) else Portada9(sk, q, lado) { Color.White } }
    }
}

/** La punta de luz que va dibujando, y las chispas que suelta. Sin nadie dibujando, ni se mira. */
@Composable
private fun Punta9(chispas: Chispas, d: Float, donde: () -> Float?, px: (Float) -> Float, y: (Float) -> Float) {
    val anda by remember { derivedStateOf { donde() != null } }; var queda by remember { mutableStateOf(false) }; val tic = remember { mutableIntStateOf(0) }; val luz = remember { mutableFloatStateOf(0f) }; val sitio = remember { FloatArray(2) }; val m = remember { Malla(1024) }
    if (anda || queda) LaunchedEffect(Unit) {
        queda = true; var antes = 0L; var ax = Float.NaN; var ay = 0f; var debe = 0f
        while (true) withFrameNanos { ns ->
            val dt = if (antes == 0L) .016f else ((ns - antes) / 1e9f).coerceIn(0f, .05f); antes = ns; val x = donde()
            if (x != null) {
                val cx = px(x); val cy = y(x); if (!ax.isNaN()) { debe += hypot(cx - ax, cy - ay) / (7 * d); var c = 0; while (debe >= 1f && c < 5) { debe -= 1f; c++; chispas.nace(cx, cy, Senda.tinta(Senda.altura(Velada.curva, x.toDouble()).toFloat()), d) }; debe = min(debe, 1f) }
                ax = cx; ay = cy; sitio[0] = cx; sitio[1] = cy; luz.floatValue = min(1f, luz.floatValue + dt * 9)
            } else { ax = Float.NaN; luz.floatValue = max(0f, luz.floatValue - dt * 5) }
            val hay = chispas.pasa(dt, d); tic.intValue++; if (x == null && !hay && luz.floatValue <= 0f) queda = false
        }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) {
        if (tic.intValue < 0 || !queda && !anda) return@Canvas
        m.vacia(); chispas.pinta(m, d); val f = luz.floatValue
        if (f > 0f) for ((a, q) in PUNTA) m.raya(sitio[0], sitio[1], sitio[0], sitio[1], a * d * (.6f + .4f * f), conAlfa(0xFFFFFF, q * f))
        drawIntoCanvas { it.nativeCanvas.malla(m) }
    }
}
private val PUNTA = listOf(46f to .07f, 28f to .12f, 16f to .26f, 8f to 1f)

/** Lo que dice el globito, y dónde: encima del dedo o, al tocar, abajo ([pie]), donde las horas. */
private class Dicho9(val x: Float, val y: Float, val texto: String, val pie: Boolean)
/**
 * El globito: la hora por la que va el dedo, siempre por encima de él (y si ya no hay sitio, a su lado); o la canción que se ha tocado, abajo, con un hilo
 * hasta su sitio de la curva: ahí no tapa ninguna portada. [que]: nada, no se ve.
 */
@Composable
private fun BoxScope.Globo9(sk: Skin, lv: Int, w: Float, h: Float, que: () -> Dicho9?) {
    val hay by remember { derivedStateOf { que() != null } }; val texto by remember { derivedStateOf { que()?.texto } }; val ult = remember { arrayOf("") }; texto?.let { ult[0] = it }; val donde = remember { FloatArray(2) }; val pie = remember { booleanArrayOf(false) }
    val a = animateFloatAsState(if (hay) 1f else 0f, if (lv == 0) tween(0) else if (hay) spring(.7f, 520f) else tween(160, easing = LinearEasing), label = "globo")
    val se by remember { derivedStateOf { a.value > .01f } }; if (!se && !hay) return
    val m = 8 * LocalDensity.current.density
    fun mira() { que()?.let { donde[0] = it.x; donde[1] = it.y; pie[0] = it.pie } }
    Canvas(Modifier.fillMaxSize().graphicsLayer { }) { mira(); if (pie[0]) { val e = a.value.coerceIn(0f, 1f); val x = donde[0].coerceIn(m * .5f, w - m * .5f); drawLine(Color.White, Offset(x, donde[1]), Offset(x, donde[1] + (h - 2 * m - donde[1]) * e), 1.5f * density, alpha = .7f * e); drawCircle(Color.White, 4.5f * density * e, Offset(x, donde[1])) } }
    Box(Modifier.align(Alignment.TopStart).layout { q, _ ->
        val g = q.measure(Constraints(maxWidth = (w - 2 * m).roundToInt())); layout(0, 0) {
            mira(); val sube = donde[1] - g.height - 3.6f * m; val falta = if (pie[0]) 0f else ((m * .6f - sube) / g.height).coerceIn(0f, 1f)
            val x = (donde[0] - g.width / 2f + (if (donde[0] > w / 2) -1 else 1) * falta * (g.width / 2f + 3.6f * m)).coerceIn(m, max(m, w - m - g.width)); val y = if (pie[0]) h - g.height - m * .25f else max(m * .6f, sube)
            g.placeWithLayer(x.roundToInt(), y.roundToInt()) { val e = a.value; alpha = min(1f, e * 1.4f); scaleX = .7f + .3f * e; scaleY = scaleX }
        }
    }.background(Color(0xF01B1536), CircleShape).padding(horizontal = 13.dp, vertical = 7.dp)) { T(ult[0], 14f * min(sk.tk, 1.2f), Color.White, weight = FontWeight.SemiBold, lh = 1.3f, num = true, maxLines = 1) }
}

/** La noche en pequeño, para su funda en Inicio: el cielo de ahora con su curva y, si está sonando, por dónde va. */
@Composable
internal fun NocheCara(modifier: Modifier) {
    val v = Velada; val lv = Mov.nivel(); val viva = v.viva; val minuto = if (viva) v.desde / 240_000 else System.currentTimeMillis() / 240_000
    val cielo = remember(minuto, viva, v.largo) { CieloDe(if (viva) v.desde else System.currentTimeMillis(), if (viva) v.largo else 10800.0, Memoria.tz) }
    val c = remember(v.curva, viva) { Senda.fina(if (viva || v.forma == Velada.MIA) v.curva else Senda.FORMAS.first { it.id == Senda.deSerie(java.util.Calendar.getInstance(Memoria.tz).get(java.util.Calendar.HOUR_OF_DAY)).first }.curva, 64) }
    val t = pulso(lv > 0, 0); val m = remember { Malla(1024) }; val por by remember { derivedStateOf { (Velada.va() * 200).roundToInt() / 200f } }
    Canvas(modifier) {
        val d = density; val w = size.width; val arriba = size.height * .22f; val suelo = size.height * .94f
        fondo(cielo); titilan(cielo, t(), .9f, 26); m.vacia(); m.dibujada(c, w, arriba, suelo, 3.2f * d, t(), 1f, if (viva) por else 0f, .55f); drawIntoCanvas { it.nativeCanvas.malla(m) }
        if (viva) { val x = por.coerceIn(.04f, .96f); val y = suelo - c[(x * (c.size - 1)).roundToInt()] * (suelo - arriba); drawCircle(Color.White, 9 * d, Offset(x * w, y), alpha = .22f); drawCircle(Color.White, 4.5f * d, Offset(x * w, y)) }
    }
}
/** Una forma, en pequeño: solo su línea, con sus colores (sobre un fondo [claro] o uno oscuro). */
@Composable
internal fun Garabato(curva: FloatArray, modifier: Modifier, claro: Boolean, ancho: Float = 3f) {
    val lv = Mov.nivel(); val era = remember { arrayOf(curva) }; val k = remember { Animatable(1f) }; val m = remember { Malla(512) }
    LaunchedEffect(curva) { if (era[0] !== curva && lv > 0) { k.snapTo(0f); k.animateTo(1f, tween(Mov.ms(lv, 420), easing = CURVA)) }; era[0] = curva }
    Canvas(modifier) { val q = k.value; val o = era[0]; val c = if (q >= 1f) curva else FloatArray(curva.size) { o[it] + (curva[it] - o[it]) * q }; val a = ancho * density; m.vacia(); m.dibujada(Senda.fina(c, 40), size.width - a, a, size.height - a, a, 0f, cortina = 0f, brillo = false, claro = claro); drawIntoCanvas { x -> x.nativeCanvas.save(); x.nativeCanvas.translate(a / 2, 0f); x.nativeCanvas.malla(m); x.nativeCanvas.restore() } }
}
