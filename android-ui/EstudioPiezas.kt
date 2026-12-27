package __PACKAGE__

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 9.0 beta 4 · Lo que se abre al tocar en el Estudio: un trozo (de dónde a dónde va, qué parte es, qué suena de él y sus efectos) o cómo pasa al
 * siguiente. El hilo que une dos portadas se dibuja según cómo se unen y, tumbado, es el dibujo de cada manera de pasar.
 */

/** El color de si casan (0), casan a medias (1) o no (2). */
internal fun markColor(p: Pal, m: Int): Color = when (m) { 0 -> p.good; 1 -> if (p.light) Color(0xFF9A6410) else Color(0xFFFFC857); else -> p.bad }
/** Los nombres de las cuatro pistas de una canción. */
internal val PISTAS4 = listOf("Voz", "Batería", "Bajo", "Lo demás")
/** El margen de lo que se abre. */
internal val ladoPanel @Composable get() = if (LocalEstrecho.current) 14.dp else 18.dp

// ================================================================ cómo se unen, dibujado
/**
 * La unión [t] de dos trozos: un hilo que corre de 0 (el que se va, del color [a]) a 1 (el que entra, del color [b]). [en] dice dónde cae cada punto en
 * la pantalla: lo que avanza y a qué lado (de −1 a 1); así sirve de pie, entre dos portadas, y tumbado, en los botones. [g]: lo grueso que es.
 */
private class Hilo(private val t: Int, private val a: Color, private val b: Color, tinta: Color, private val g: Float, private val en: (Float, Float) -> Offset) {
    private class Raya(val q: Path, val c: Brush, val g: Float)   // (g 0: relleno)
    private class Punto(val o: Offset, val r: Float, val alfa: Float)
    private val rayas = ArrayList<Raya>(); private val puntos = ArrayList<Punto>()
    private fun s(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    /** Por qué lado va la que se va, y por cuál la que entra. */
    private fun suyo(u: Float): Float = when (t) { NovaRemix.BLEND -> -.62f * s(u / .34f); NovaRemix.FILTRO -> -.34f * s(u / .4f); NovaRemix.PERSONAL -> -.85f * sin(2 * PI.toFloat() * u); NovaRemix.SALTO -> rayo(u); else -> 0f }
    private fun nuevo(u: Float): Float = when (t) { NovaRemix.BLEND -> .62f * s((1 - u) / .34f); NovaRemix.FILTRO -> .34f * s((1 - u) / .4f); NovaRemix.PERSONAL -> .85f * sin(2 * PI.toFloat() * u); NovaRemix.SALTO -> rayo(u); NovaRemix.MASHUP -> -.8f * s((.84f - u) / .14f); else -> 0f }
    /** El salto: a un lado, al otro y a su sitio. */
    private fun rayo(u: Float): Float = when { u < .37f || u > .63f -> 0f; u < .45f -> (u - .37f) / .08f; u < .55f -> 1 - (u - .45f) / .05f; else -> (u - .63f) / .08f }
    private fun linea(c: Color, de: Float, hasta: Float, lado: (Float) -> Float, gr: Float = g, a0: Float = 1f, a1: Float = 1f) {
        val q = Path(); val n = if (t == NovaRemix.SALTO) 50 else 16
        for (i in 0..n) { val u = de + (hasta - de) * i / n; val o = en(u, lado(u)); if (i == 0) q.moveTo(o.x, o.y) else q.lineTo(o.x, o.y) }
        rayas.add(Raya(q, if (a0 == a1) SolidColor(c.copy(alpha = a0)) else Brush.linearGradient(listOf(c.copy(alpha = a0), c.copy(alpha = a1)), en(de, 0f), en(hasta, 0f)), gr))
    }
    /** Una cuña: gruesa por un lado ([g0]) y fina por el otro ([g1]). */
    private fun cuna(c: Color, de: Float, hasta: Float, lado: (Float) -> Float, g0: Float, g1: Float) {
        val mide = (en(0f, 1f) - en(0f, 0f)).getDistance(); val q = Path(); val n = 12
        for (i in 0..n) { val u = de + (hasta - de) * i / n; val o = en(u, lado(u) - (g0 + (g1 - g0) * i / n) / 2 / mide); if (i == 0) q.moveTo(o.x, o.y) else q.lineTo(o.x, o.y) }
        for (i in n downTo 0) { val u = de + (hasta - de) * i / n; val o = en(u, lado(u) + (g0 + (g1 - g0) * i / n) / 2 / mide); q.lineTo(o.x, o.y) }
        q.close(); rayas.add(Raya(q, SolidColor(c), 0f))
    }
    init {
        when (t) {
            NovaRemix.BLEND -> { linea(a, 0f, .74f, ::suyo, a1 = .1f); linea(b, .26f, 1f, ::nuevo, a0 = .1f) }
            NovaRemix.FILTRO -> { cuna(a, 0f, .82f, ::suyo, g * 1.5f, g * .2f); cuna(b, .18f, 1f, ::nuevo, g * .2f, g * 1.5f) }
            NovaRemix.ROLL -> {
                linea(a, 0f, .24f, ::suyo); var u = .33f; var l = .1f
                while (l > .012f) { linea(a, u, u + l * .45f, ::suyo); u += l * .45f + .034f + l * .5f; l *= .68f }
                linea(b, .8f, 1f, ::nuevo)
            }
            NovaRemix.ECO -> { linea(a, 0f, .27f, ::suyo); for (k in 0 until 4) puntos.add(Punto(en(.38f + .105f * k, 0f), g * (.72f - .09f * k), .95f - .24f * k)); linea(b, .8f, 1f, ::nuevo) }
            NovaRemix.CORTE -> { linea(a, 0f, .39f, ::suyo); linea(b, .61f, 1f, ::nuevo); val q = Path(); val o = en(.5f, -.85f); val z = en(.5f, .85f); q.moveTo(o.x, o.y); q.lineTo(z.x, z.y); rayas.add(Raya(q, SolidColor(tinta), g * .8f)) }
            NovaRemix.SALTO -> { linea(a, 0f, .5f, ::suyo); linea(b, .5f, 1f, ::nuevo) }
            NovaRemix.MASHUP -> { linea(a, 0f, .8f, ::suyo, g * 1.5f, a1 = .5f); linea(b, .2f, .84f, ::nuevo, g * .75f); linea(b, .86f, 1f, ::nuevo, g * 1.5f) }
            NovaRemix.PERSONAL -> { linea(a, 0f, 1f, ::suyo, a1 = .15f); linea(b, 0f, 1f, ::nuevo, a0 = .15f) }
            else -> { linea(a, 0f, .5f, ::suyo); linea(b, .5f, 1f, ::nuevo) }
        }
    }
    fun pinta(d: DrawScope) = with(d) {
        for (r in rayas) drawPath(r.q, r.c, style = if (r.g == 0f) Fill else Stroke(r.g, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (x in puntos) drawCircle(a, x.r, x.o, alpha = x.alfa)
    }
    /** Una luz que lo recorre, del que se va al que entra: va por [u] (de 0 a 1). */
    fun luz(d: DrawScope, u: Float, c: Color) {
        if (u !in 0f..1f) return
        val k = s((u - .34f) / .32f); val o = en(u, suyo(u) * (1 - k) + nuevo(u) * k); val v = s(u / .1f) * s((1 - u) / .1f)
        d.drawCircle(lerp(a, b, k), g * 2.3f, o, alpha = .4f * v); d.drawCircle(c, g * 1.05f, o, alpha = v)
    }
}

/** Entre dos trozos: el hilo que los une, cómo pasa del uno al otro y, si no casan del todo, dicho. Al tocarlo, se abre para cambiarlo. */
@Composable
internal fun Union(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, i: Int, ca: Color, cb: Color, deArriba: Boolean, ve: () -> Float, activa: Boolean, pos: () -> Double) {
    val p = sk.pal; val a = pl.order[i]; val b = pl.order[i + 1]; val t = pl.trans[i]; val x = pl.xBars[i]; val mio = (Cabina.pasos[ids[i] + ">" + ids[i + 1]]?.t ?: -1) >= 0; val m = Cabina.marca(a, b)
    val abierta = Cabina.sel == "t:$i"; val suena = Cabina.pvIdx == i && Cabina.pvState == "sonando"
    val ab = animateFloatAsState(if (abierta) 1f else 0f, tween(Mov.ms(lv, 240)), label = "abierta"); val sale = animateFloatAsState(if (deArriba) 0f else 1f, tween(Mov.ms(lv, 240)), label = "sale"); val s = pulso(abierta && !suena, 1)
    val quita = pl.stems && pl.vz.getOrElse(i) { 0 } == 1 && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO); val dice = Cabina.pasoName(t) + (if (quita) " sin voz" else "") + if (Cabina.deGolpe(t)) "" else ", " + Cabina.bars(t, x)
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = ve(); compositingStrategy = CompositingStrategy.ModulateAlpha }.drawBehind { val v = ab.value; if (v > 0f) drawRoundRect(ink(.06f), cornerRadius = CornerRadius(22 * sk.round * density), alpha = v) }) {
        Row(Modifier.fillMaxWidth().spot("cab-t-$i").semantics(mergeDescendants = true) { contentDescription = "De «${a.title}» a «${b.title}»: $dice" + (if (mio) ", lo has elegido tú" else "") + (if (m > 0) ". " + Cabina.markWord(m) else ""); stateDescription = if (abierta) "Abierto" else "Cerrado" }
            .press(.985f, activa, feel = true) { Cabina.select("t:$i") }.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(68.dp).fillMaxHeight().drawWithCache {
                val d = density; val y0 = -8 * d * sale.value; val y1 = size.height + 8 * d * (1 - ab.value); val h = Hilo(t, ca, cb, p.fg, 2.5f * d) { u, v -> Offset(32 * d + v * 7.5f * d, y0 + (y1 - y0) * u) }
                // (mientras se escucha, la luz va por donde suena; si solo está abierto, lo recorre una y otra vez)
                onDrawBehind { h.pinta(this); if (suena) h.luz(this, (pos() / max(.1, Cabina.pvDur)).toFloat().coerceIn(.02f, .98f), p.fg) else if (abierta) h.luz(this, (s() / 1.7f) % 1f, p.fg) }
            })
            T(dice, 15f * sk.tk, if (mio || abierta) p.fg else p.muted, Modifier.weight(1f), weight = if (mio) FontWeight.Bold else FontWeight.SemiBold, lh = 1.25f, maxLines = 1)
            if (m > 0) T(Cabina.markWord(m), 14f * sk.tk, markColor(p, m), Modifier.padding(start = 8.dp, end = 14.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1)
        }
        Abre(abierta) { PanelPaso(sk, lv, pl, ids, i, ca, cb, pos) }
    }
}

// ================================================================ cómo pasa de uno a otro
private val MANERAS = listOf(-1, NovaRemix.SALTO, NovaRemix.BLEND, NovaRemix.FILTRO, NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE, NovaRemix.MASHUP, NovaRemix.PERSONAL)

@Composable
private fun PanelPaso(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, i: Int, ca: Color, cb: Color, pos: () -> Double) = Column(Modifier.fillMaxWidth().padding(start = ladoPanel, end = ladoPanel, top = 4.dp, bottom = 18.dp).spot("cab-paso")) {
    val p = sk.pal; val a = pl.order[i]; val b = pl.order[i + 1]; val own = Cabina.pasos[ids[i] + ">" + ids[i + 1]]; val t = pl.trans[i]; val x = pl.xBars[i]; val pide = own?.t ?: -1; val m = Cabina.marca(a, b); val nova = Nova.name()
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) { Spacer(Modifier.padding(top = (5.5f * sk.tk).dp).size(9.dp).background(markColor(p, m), CircleShape)); T(Cabina.why(a, b), 15f * sk.tk, p.fg, Modifier.weight(1f), lh = 1.35f) }
    // las maneras de pasar, dibujadas
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in MANERAS.chunked(3)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (k in f) Manera(sk, lv, k, k == pide, pide < 0 && k == t || pide >= 0 && pide != t && k == t, ca, cb, Modifier.weight(1f)) { Cabina.setTrans(i, k) }
        }
    }
    val no = pide >= 0 && pide != t
    LineaViva(sk, if (no) "Aquí no se puede «${Cabina.pasoName(pide)}»: los ritmos no casan, o la que entra no tiene compases antes de su trozo. Va con «${Cabina.pasoName(t)}»." else (if (pide < 0) "$nova ha elegido «${Cabina.pasoName(t)}». " else "") + Cabina.pasoDesc(t), lv)
    if (!Cabina.deGolpe(t)) {
        val ops = (if (Cabina.over(t)) listOf(2, 4, 8, 16, 32) else listOf(1, 2, 4)).filter { NovaRemix.fitX(t, it, a, b) == it }
        if (ops.size > 1) { Rotulo("Cuántos compases dura", sk); Tira(ops.map { "$it" to "$it" }, "$x", sk, "Cuántos compases dura", Modifier.spot("cab-dura")) { Cabina.setX(i, it.toInt()) } }
    }
    // la voz de la que se va, si se puede separar
    if (Voces.canUi() && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO)) {
        val v = own?.v ?: -1; Rotulo("La voz de la que se va" + if (v < 0) (if (pl.vz.getOrElse(i) { 0 } == 1) ", ahora se quita" else ", ahora se queda") else "", sk)
        Tira(listOf("-1" to "Auto", "0" to "Se queda", "1" to "Se quita"), "$v", sk, "La voz de la que se va", Modifier.spot("cab-voz")) { Cabina.setVoz(i, it.toInt()) }
    }
    if (t == NovaRemix.PERSONAL) CurvasPaso(sk, pl, i, ca, cb)
    val suya = Cabina.pvIdx == i; val st = if (suya) Cabina.pvState else ""
    BotonOir(sk, lv, when (st) { "haciendo" -> if (Cabina.pvSep) "Separando voces…" else "Preparándolo…"; "sonando" -> "Parar"; else -> "Escuchar cómo pasa" }, st, { (pos() / max(.1, Cabina.pvDur)).toFloat() }, "cab-escuchar", Modifier.fillMaxWidth().padding(top = 18.dp)) { if (st.isNotEmpty()) Cabina.stopPv() else Cabina.listenPaso(i) }
}

/** Una manera de pasar: su dibujo y su nombre. [on]: la que has elegido; [suena]: la que va de verdad (la de Nova, en «Auto»). */
@Composable
private fun Manera(sk: Skin, lv: Int, t: Int, on: Boolean, suena: Boolean, ca: Color, cb: Color, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal; val v = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(lv, 220)), label = "on"); val w = animateFloatAsState(if (suena) 1f else 0f, tween(Mov.ms(lv, 220)), label = "suena"); val s = pulso(on && t >= 0, 1); val nombre = Cabina.pasoName(t)
    BoxWithConstraints(modifier.spot("cab-tipo-" + if (t < 0) "auto" else NovaRemix.TNAME[t]).semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on; if (suena) stateDescription = "Es la que suena ahora" }.press(.95f, feel = true, onClick = toca).height((66 * min(1.15f, sk.tk)).dp).drawBehind {
        val r = CornerRadius(17 * sk.round * density); val g = 1.5f * density
        drawRoundRect(p.bg.copy(alpha = .5f), cornerRadius = r); drawRoundRect(lerp(ink(.12f), p.accent, w.value), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(max(0f, r.x - g / 2)), Stroke(g))
        if (v.value > 0f) drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = r, alpha = v.value)
    }) {
        val tam = tamQueCabe(nombre, style(40f, p.fg, weight = FontWeight.Bold), maxWidth.value - 12f, 14f * sk.tk)
        Column(Modifier.fillMaxWidth().fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
            // (sobre su color encendido, el dibujo va de un solo color)
            if (t < 0) Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) { Dibuja(Dib.CHISPA, 21f, lerp(p.accent, p.onAccent, v.value)) }
            else Spacer(Modifier.size(54.dp, 24.dp).drawWithCache {
                val d = density; val z = if (on) 1f else 0f; val h = Hilo(t, lerp(ca, p.onAccent.copy(alpha = .72f), z), lerp(cb, p.onAccent, z), lerp(p.fg, p.onAccent, z), 2.5f * d) { u, q -> Offset(2 * d + u * (size.width - 4 * d), size.height / 2 + q * 7 * d) }
                onDrawBehind { h.pinta(this); if (on) h.luz(this, (s() / 1.7f) % 1f, p.onAccent) }
            })
            T(nombre, tam, lerp(p.muted, p.onAccent, v.value), Modifier.padding(top = 3.dp), weight = if (on) FontWeight.Bold else FontWeight.SemiBold, lh = 1.2f, maxLines = 1)
        }
    }
}

/** «Personalizado»: una curva de cada canción (volumen, graves, filtro o voz), con cinco puntos que se suben y se bajan. Las demás, detrás. */
@Composable
private fun CurvasPaso(sk: Skin, pl: NovaRemix.Plan, i: Int, ca: Color, cb: Color) {
    val p = sk.pal; val vo = Voces.canUi(); val n = NovaRemix.NPT; val kind = if (!vo && Cabina.curveKind == 3) 0 else Cabina.curveKind
    val nombres = listOf("Volumen", "Graves", "Filtro") + if (vo) listOf("Voz") else emptyList(); fun fila(k: Int, lane: Int): Int = if (k == 3) NovaRemix.NCURVE0 + lane else lane * 3 + k
    Rotulo("Qué se mueve mientras pasa", sk); Tira(nombres.mapIndexed { k, nm -> "$k" to nm }, "$kind", sk, "Qué se mueve mientras pasa", Modifier.spot("cab-curva-tipo")) { Cabina.curveKind = it.toInt() }
    val c = Cabina.curvesOf(i)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        for (lane in 0..1) Column(Modifier.weight(1f)) {
            val color = if (lane == 0) ca else cb; var coge by remember(i, lane) { mutableIntStateOf(-1) }
            T(if (lane == 0) "La que se va" else "La que entra", 14f * sk.tk, p.muted, Modifier.padding(bottom = 6.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1)
            Canvas(Modifier.fillMaxWidth().height(118.dp).spot("cab-curvas-$lane").semantics { contentDescription = nombres[kind] + (if (lane == 0) " de la que se va" else " de la que entra") + ": " + (0 until n).joinToString { "${(c[fila(kind, lane) * n + it] * 100).roundToInt()} %" } }
                .pointerInput(i, lane, kind) {
                    val m = 13.dp.toPx()
                    fun en(x: Float): Int = ((x - m) / max(1f, size.width - 2 * m) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                    fun alto(y: Float): Float = (1f - (y - m) / max(1f, size.height - 2 * m)).coerceIn(0f, 1f)
                    fun suelta() { coge = -1; Cabina.replan() }
                    detectDragGestures(onDragStart = { o -> coge = en(o.x); Cabina.setCurve(i, fila(kind, lane), coge, alto(o.y)) }, onDragEnd = { suelta() }, onDragCancel = { suelta() }) { q, _ -> q.consume(); if (coge >= 0) Cabina.setCurve(i, fila(kind, lane), coge, alto(q.position.y)) }
                }.pointerInput(i, lane, kind, 1) {
                    val m = 13.dp.toPx(); detectTapGestures { o -> Toque.tick(); Cabina.setCurve(i, fila(kind, lane), ((o.x - m) / max(1f, size.width - 2 * m) * (n - 1)).roundToInt().coerceIn(0, n - 1), (1f - (o.y - m) / max(1f, size.height - 2 * m)).coerceIn(0f, 1f)); Cabina.replan() }
                }) {
                val d = density; val m = 13 * d; val w = size.width - 2 * m; val h = size.height - 2 * m
                drawRoundRect(p.bg.copy(alpha = .5f), cornerRadius = CornerRadius(15 * sk.round * d))
                for (j in 0 until n) { val x = m + w * j / (n - 1); drawLine(ink(.1f), Offset(x, m * .6f), Offset(x, size.height - m * .6f), d) }
                fun curva(k: Int): Path { val q = Path(); for (j in 0 until n) { val x = m + w * j / (n - 1); val y = m + h * (1f - c[fila(k, lane) * n + j]); if (j == 0) q.moveTo(x, y) else q.lineTo(x, y) }; return q }
                for (k in nombres.indices) if (k != kind) drawPath(curva(k), ink(.24f), style = Stroke(1.6f * d, join = StrokeJoin.Round))
                drawPath(curva(kind), color, style = Stroke(3 * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (j in 0 until n) { val o = Offset(m + w * j / (n - 1), m + h * (1f - c[fila(kind, lane) * n + j])); drawCircle(color, (if (coge == j) 10 else 7) * d, o); drawCircle(p.bg, 2.6f * d, o) }
            }
        }
    }
    Parrafo(if (kind == 3) "Arriba suena su voz; abajo, solo su música." else "De izquierda a derecha, lo que dura el paso. Arriba, todo; abajo, nada.", sk, Modifier.padding(top = 10.dp))
}

/** El botón de escuchar algo aparte: mientras suena, se llena según avanza, y tocarlo lo para. */
@Composable
internal fun BotonOir(sk: Skin, lv: Int, texto: String, estado: String, van: () -> Float, sitio: String, modifier: Modifier = Modifier, toca: () -> Unit) {
    val p = sk.pal; val s = pulso(estado == "haciendo", 1)
    Row(modifier.spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.97f, feel = true, onClick = toca).height(50.dp).clip(CircleShape).background(ink(.09f)).drawBehind { if (estado == "sonando") drawRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), size = Size(size.width * van().coerceIn(0f, 1f), size.height), alpha = .42f) }
        .padding(horizontal = 18.dp), Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Dibuja(if (estado.isEmpty()) Dib.PLAY else Dib.PARA, 20f, p.fg, Modifier.graphicsLayer { alpha = if (estado == "haciendo" && lv > 0) .55f + .45f * sin(s() * 5f) else 1f })
        T(texto, 15.5f * min(sk.tk, 1.2f), p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
    }
}

// ================================================================ un trozo
@Composable
internal fun PanelTrozo(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, i: Int, color: Color, pos: () -> Double) = Column(Modifier.fillMaxWidth().padding(start = ladoPanel, end = ladoPanel, top = 6.dp, bottom = 18.dp).spot("cab-trozo")) {
    val p = sk.pal; val q = ids[i]; val s = pl.order[i]; val nb = s.bars(); val nova = Nova.name(); val suya = Cabina.trozoPv == q; val st = if (suya) Cabina.pvState else ""
    var vivo by remember(q, s.body, s.len) { mutableStateOf<IntArray?>(null) }; val va = vivo ?: intArrayOf(s.body, s.body + s.len); fun seg(k: Int): Double = s.barT.getOrElse(min(k, s.barT.size - 1)) { 0.0 }
    // de dónde a dónde, y escucharlo
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        OirSolo(sk, lv, st, color, { (pos() / max(.1, Cabina.pvDur)).toFloat() }, "Escuchar este trozo", "cab-oir") { Cabina.listenTrozo(i) }
        Column(Modifier.weight(1f)) {
            T("De ${reloj(seg(va[0]))} a ${reloj(seg(va[1]))}", 17f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.02f, maxLines = 1, num = true)
            T(if (st == "haciendo") (if (Cabina.pvSep) "Separando sus voces…" else "Preparándolo…") else Cabina.bars(-1, va[1] - va[0]) + ", ${(seg(va[1]) - seg(va[0])).roundToInt()}\u00A0s", 14.5f * sk.tk, p.muted, lh = 1.3f, maxLines = 1, num = true)
        }
    }
    val partes = remember(s) { s.secBars() }
    if (nb < 6) Parrafo("Esta canción es muy corta para elegir su trozo.", sk, Modifier.padding(top = 12.dp)) else {
        val bar = 240 / pl.T; Recorta(sk, s, partes, i == ids.lastIndex, color, va, { vivo = it }, { if (st == "sonando") va[0] + (pos() / bar).toFloat() else -1f }, Modifier.padding(top = 14.dp), { j -> if (partes.size >= 2) Cabina.setPart(i, j) }) { a, n -> Cabina.setSegBars(i, a, n) }
        // sus partes
        if (partes.size >= 2) {
            val nombres = remember(s) { Cabina.partNames(s) }; val tuyo = q in Cabina.seg; val j = partes.indices.firstOrNull { partes[it] == va[0] && (partes.getOrNull(it + 1) ?: nb) == va[1] }
            Fichas(listOf("nova" to "La elige $nova") + nombres.mapIndexed { k, nm -> "$k" to nm }, if (!tuyo) "nova" else j?.toString() ?: "", sk, "Qué parte de la canción suena", Modifier.padding(top = 14.dp).spot("cab-partes"), lado = true) { if (it == "nova") Cabina.resetSeg(q) else Cabina.setPart(i, it.toInt()) }
        } else if (q in Cabina.seg) BotonAj("Que lo elija $nova", sk, Modifier.padding(top = 14.dp).spot("cab-trozo-nova"), dib = Dib.CHISPA) { Cabina.resetSeg(q) }
    }
    // lo que suena de él
    Spacer(Modifier.height(16.dp))
    if (Pistas.canUi()) Mesa(sk, lv, q, i, color) else if (Voces.canUi()) Tecla("Con su voz", Cabina.noVoz[q] != true, sk, Modifier.spot("cab-voz-cancion"), if (Cabina.noVoz[q] == true) "Ahora suena solo su música" else "Quítala y sonará solo su música") { Cabina.setNoVoz(q, Cabina.noVoz[q] != true) }
    else SeparaVoz(sk, "cab-pieza")
    val fx = Cabina.fxOf("s:$q"); val suyos = pl.fxDe(i).filter { it.quien == "nova" }; val ab = Cabina.abierto["fx"] == true
    RenglonAbre(Dib.CHISPA, "Efectos", if (fx.isNotEmpty()) fx.mapNotNull { NovaFx.tipo(it.t)?.nombre }.joinToString(", ") else if (suyos.isNotEmpty()) "Los que pone $nova" else "Ninguno", sk, ab, { Cabina.abierto["fx"] = !ab }, Modifier.padding(top = 10.dp).spot("cab-fx-abre")) { Efectos(sk, lv, "s:$q", suyos) }
    ParDeBotones(Modifier.padding(top = 8.dp)) { m ->
        BotonAj("Que salga otra vez", sk, m.spot("cab-otra-vez"), justo = true) { Cabina.otraVez(i) }; BotonAj("Quitar trozo", sk, m.spot("cab-quitar"), activo = ids.size > Cabina.MIN, justo = true) { Cabina.remove(i) }
    }
}

/** El botón redondo de escuchar algo solo: mientras suena, su aro se cierra según avanza. */
@Composable
internal fun OirSolo(sk: Skin, lv: Int, estado: String, color: Color, van: () -> Float, dice: String, sitio: String, tam: Float = 48f, toca: () -> Unit) {
    val p = sk.pal; val s = pulso(estado == "haciendo", 1)
    Box(Modifier.size(tam.dp).spot(sitio).semantics { contentDescription = if (estado.isEmpty()) dice else "Parar"; role = Role.Button }.press(.9f, feel = true, onClick = toca).drawBehind {
        val g = 2.6f * density; val r = Size(size.width - g, size.height - g); drawCircle(color, size.width / 2, alpha = .2f)
        if (estado == "sonando") drawArc(color, -90f, 360 * van().coerceIn(0f, 1f), false, Offset(g / 2, g / 2), r, style = Stroke(g, cap = StrokeCap.Round)) else if (estado == "haciendo" && lv > 0) drawArc(color, (s() * 300) % 360, 90f, false, Offset(g / 2, g / 2), r, style = Stroke(g, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) { Dibuja(if (estado.isEmpty()) Dib.PLAY else Dib.PARA, tam * .46f, p.fg) }
}

/**
 * La canción entera, en rayas: lo que entra en el remix ([va], en compases), de su color y entre dos asas. Se arrastra un asa, o todo él por el medio, y
 * se pega a donde empiezan sus partes (la franja de abajo); tocar una parte la pone entera. Lo suave de delante es por donde entra al pasar de una a otra.
 */
@Composable
private fun Recorta(sk: Skin, s: NovaRemix.Song, partes: IntArray, ultimo: Boolean, color: Color, va: IntArray, vivo: (IntArray?) -> Unit, aguja: () -> Float, modifier: Modifier, toca: (Int) -> Unit, pon: (Int, Int) -> Unit) {
    val p = sk.pal; val nb = s.bars(); val tope = nb - if (ultimo) 2 else 1; val esta by rememberUpdatedState(va); val poner by rememberUpdatedState(pon); val tocar by rememberUpdatedState(toca)
    // (lo fuerte que suena cada compás, de 0 a 1, sin contar el silencio)
    val alto = remember(s) { val v = s.barE.filter { it > -80f }.sorted(); val lo = v.getOrElse(v.size / 20) { -60f }; val hi = v.lastOrNull() ?: 0f; FloatArray(nb) { if (hi - lo < .5f) .6f else ((s.barE[it] - lo) / (hi - lo)).coerceIn(0f, 1f) } }
    fun muda(cual: Int, d: Int): Boolean { val q = Piezas.mueve(cual, esta[cual] + d, esta[0], esta[1], Cabina.MINIMO, tope); if (q.contentEquals(esta)) return false; poner(q[0], q[1] - q[0]); return true }
    Spacer(modifier.fillMaxWidth().height(96.dp).spot("cab-onda").semantics {
        contentDescription = "El trozo que suena: del compás ${va[0] + 1} al ${va[1]}, de $nb"
        customActions = listOf(CustomAccessibilityAction("Empezar un compás antes") { muda(0, -1) }, CustomAccessibilityAction("Empezar un compás después") { muda(0, 1) }, CustomAccessibilityAction("Acabar un compás antes") { muda(1, -1) }, CustomAccessibilityAction("Acabar un compás después") { muda(1, 1) })
    }.pointerInput(s, tope) {
        val m = 15.dp.toPx(); val bordes = partes + tope
        awaitEachGesture {
            val baja = awaitFirstDown(requireUnconsumed = false); val bw = (size.width - 2 * m) / nb; val ini = esta; val x0 = baja.position.x; val cual = Piezas.coge(x0, m + ini[0] * bw, m + ini[1] * bw, 28.dp.toPx())
            val c0 = awaitHorizontalTouchSlopOrCancellation(baja.id) { c, _ -> c.consume() }
            if (c0 == null) { val c = currentEvent.changes.firstOrNull { it.id == baja.id }; if (c != null && c.changedToUp()) { c.consume(); val k = ((x0 - m) / bw).toInt().coerceIn(0, nb - 1); val j = partes.indexOfLast { it <= k }; if (j >= 0) tocar(j) }; return@awaitEachGesture }
            // (el borde no salta al cogerlo: se mueve lo que se mueve el dedo)
            var ult = ini; val x1 = c0.position.x; val cerca = max(1, (4.dp.toPx() / bw).toInt())
            horizontalDrag(baja.id) { c ->
                c.consume(); val k = Piezas.iman(((if (cual == 1) ini[1] else ini[0]) + (c.position.x - x1) / bw).roundToInt(), bordes, cerca); val q = Piezas.mueve(cual, k, ini[0], ini[1], Cabina.MINIMO, tope)
                if (!q.contentEquals(ult)) { ult = q; vivo(q); if (k in bordes) Nativo.haptic(longArrayOf(0, 6)) }
            }
            if (!ult.contentEquals(ini)) poner(ult[0], ult[1] - ult[0]); vivo(null)
        }
    }.drawBehind {
        val d = density; val m = 15 * d; val w = size.width - 2 * m; val bw = w / nb; val h = size.height - 13 * d; val a = va[0]; val b = va[1]; val xa = m + a * bw; val xb = m + b * bw; val pre = min(s.pre, a); val n = (w / (3.6f * d)).toInt(); val g = 2.1f * d
        drawRect(color, Offset(xa, 0f), Size(xb - xa, h), alpha = .15f)
        for (k in 0 until n) {
            val u = (k + .5f) / n; val j = (u * nb).toInt().coerceIn(0, nb - 1); val al = max(3 * d, (h - 14 * d) * (.12f + .88f * alto[j])); val dentro = j in a until b
            drawRoundRect(if (dentro || j in a - pre until a) color else ink(.24f), Offset(m + u * w - g / 2, (h - al) / 2), Size(g, al), CornerRadius(g / 2), alpha = if (dentro) 1f else if (j in a - pre until a) .42f else 1f)
        }
        // (las asas, por fuera: no tapan nada de lo que suena)
        val z = 13 * d; val r = CornerRadius(5 * d)
        drawRect(color, Offset(xa, 0f), Size(xb - xa, 2 * d)); drawRect(color, Offset(xa, h - 2 * d), Size(xb - xa, 2 * d))
        for ((x, izq) in listOf(xa - z to true, xb to false)) {
            drawRoundRect(color, Offset(x, 0f), Size(z, h), r); drawRect(color, Offset(if (izq) x + z / 2 else x, 0f), Size(z / 2, h)); drawLine(p.bg, Offset(x + z / 2, h * .38f), Offset(x + z / 2, h * .62f), 2 * d, StrokeCap.Round)
        }
        for (j in partes.indices) {
            val de = partes[j]; val hasta = partes.getOrNull(j + 1) ?: nb; if (hasta <= de) continue
            val k = s.secK[j].toInt(); val on = min(hasta, b) > max(de, a); val luz = if (k == NovaRemix.Frases.ESTRIBILLO || k == NovaRemix.Frases.DROP) 1f else if (k == NovaRemix.Frases.INTRO || k == NovaRemix.Frases.FINAL) .3f else .55f
            drawRoundRect(if (on) color else ink(.5f), Offset(m + de * bw + d, h + 7 * d), Size(max(2 * d, (hasta - de) * bw - 2 * d), 5 * d), CornerRadius(2.5f * d), alpha = luz)
        }
        val x = aguja(); if (x >= 0f) { val q = (m + x * bw).coerceIn(xa, xb); drawLine(p.fg, Offset(q, 0f), Offset(q, h), 2 * d, StrokeCap.Round) }
    })
}

/** Sus cuatro pistas, como los mandos de una mesa: cada toque baja una (entera, floja, fuera y otra vez entera), y su botón la pone sola. */
@Composable
private fun Mesa(sk: Skin, lv: Int, q: String, i: Int, color: Color) = Pares {
    val p = sk.pal
    for (k in 0 until 4) {
        val v = Cabina.nivelDe(q, k); val x = animateFloatAsState(v, tween(Mov.ms(lv, 260), easing = CURVA), label = "nivel"); val sola = Cabina.pistaPv == "$q|$k"; val el = k > 1; val dice = if (v > .99f) (if (el) "Entero" else "Entera") else if (v > .01f) (if (el) "Flojo" else "Floja") else "Fuera"
        Row(Modifier.spot("cab-nivel-$k").semantics(mergeDescendants = true) { contentDescription = PISTAS4[k]; stateDescription = dice; role = Role.Button }.press(.97f, feel = true) { Cabina.nextNivel(q, k) }.clip(sk.r(17f)).background(p.bg.copy(alpha = .5f))
            .drawBehind { drawRect(color, size = Size(size.width * x.value, size.height), alpha = .26f) }.heightIn(min = 58.dp).padding(start = 13.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(PISTAS4[k], 14.5f * sk.tk, if (v > .01f) p.fg else p.muted, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1); T(dice, 13.5f * sk.tk, p.muted, lh = 1.25f, maxLines = 1) }
            OirSolo(sk, lv, if (sola) Cabina.pvState else "", color, { 0f }, "Escuchar solo ${PISTAS4[k].lowercase()}", "cab-pista-$k", 40f) { Cabina.listenPista(i, k) }
        }
    }
}
