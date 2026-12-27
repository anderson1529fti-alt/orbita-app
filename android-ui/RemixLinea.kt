package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * 9.0 beta 4 · Lo que comparten la hoja del remix y el Estudio: el color de cada canción, la línea del remix, las portadas que dan vueltas mientras
 * Nova trabaja y lo que entiende de cada una al escucharla.
 */

/** El color de cada canción: el de su portada, apartado del de las demás lo justo para distinguirlas. */
@Composable
internal fun tintes(sk: Skin, ts: List<Track?>): List<Color> {
    val h = ts.mapIndexed { i, t -> key(i) { coloresDe(t).first } }; val sep = remember(h) { Trozos.separa(h) }
    return sep.map { if (sk.pal.light) hsl(it, .75f, .47f) else hsl(it, .95f, .65f) }
}

/** De qué canción (su puesto en [ids]) es cada trozo de la línea; −1, de la banda. Los de antes de la 9.0 beta 4 solo traen el título. */
internal fun colores(l: List<Trozos.Trozo>, ids: List<String>, ts: List<Track?>): List<Int> =
    l.map { x -> if (x.de.isEmpty()) -1 else ids.indexOf(x.i).let { k -> if (k >= 0) k else ts.indexOfFirst { t -> t != null && x.c.isNotBlank() && t.title.trim().startsWith(x.c.trim().removeSuffix("…")) } } }

/** Las portadas dan vueltas alrededor de Nova, como planetas: por delante, grandes; por detrás, pequeñas. Las que aún no ha escuchado ([oida]), apagadas. */
@Composable
internal fun Girando(sk: Skin, ts: List<Track?>, ids: List<String>, sitio: String, oida: (String) -> Boolean) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp).height(184.dp).spot(sitio), contentAlignment = Alignment.Center) {
    val p = sk.pal; val n = min(6, ts.size); val s = pulso(true, 1); val rx = min(maxWidth.value / 2 - 34f, 150f); val ry = 44f
    val luz = (0 until n).map { i -> key(i) { animateFloatAsState(if (oida(ids[i])) 1f else .42f, tween(500), label = "luz") } }
    // (su órbita: el trozo de detrás, antes que Nova; el de delante, encima)
    fun Modifier.aro(delante: Boolean) = drawBehind { val w = 2 * rx * density; val h = 2 * ry * density; drawArc(cssLinear(90f, size, 0f to p.accent, 1f to p.accent2), if (delante) 0f else 180f, 180f, false, Offset(center.x - w / 2, center.y - h / 2 + 5 * density), Size(w, h), alpha = if (delante) .5f else .28f, style = Stroke(1.5f * density)) }
    @Composable fun BoxScope.vuelta(delante: Boolean) {
        Spacer(Modifier.matchParentSize().aro(delante))
        for (i in 0 until n) key(i) {
            val t = ts[i]
            HCover(remember(t?.id) { Inicio.cover(t) }, sk, Modifier.size(54.dp).graphicsLayer {
                val a = s() * .55f + 2 * PI.toFloat() * i / n + .6f; val z = sin(a); val ve = if (delante) z >= 0f else z < 0f; alpha = if (ve) luz[i].value * (.8f + .2f * z) else 0f
                translationX = cos(a) * rx * density; translationY = (z * ry + 5f) * density; val e = .86f + .2f * z; scaleX = e; scaleY = e; rotationZ = cos(a) * 5f
            }.clip(sk.r(14f)), 20f)
        }
    }
    vuelta(false)
    if (Mascota.on()) Box(Modifier.spot("remix-mascota")) { NovaMascota(176.dp, toque = true) } else Trabajando(p.accent, p.accent2, Modifier.fillMaxWidth(.5f).height(48.dp))
    vuelta(true)
}

/** «122 BPM · La menor · canta el 60 % · estribillo en 0:48», en un renglón: si es largo, sin lo que canta. */
private fun resumida(que: String): String = que.split(" · ").let { l -> if (l.size > 3) l.filter { !it.startsWith("canta") } else l }.joinToString(", ").replace(" en ", " en\u00A0")

/** Una canción: su color, su nombre y lo que Nova entiende de ella en cuanto la escucha. */
@Composable
internal fun Entendida(sk: Skin, lv: Int, t: Track?, color: Color, que: String?, ahora: Boolean) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(vertical = 4.dp).then(if (que != null) Modifier.spot("remix-entiende") else Modifier).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.size(10.dp).background(color.copy(alpha = if (que == null && !ahora) .4f else 1f), CircleShape))
        Column(Modifier.weight(1f)) {
            T(t?.title ?: "", 16f * sk.tk, if (que == null && !ahora) p.muted else p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
            AnimatedContent(que?.let { resumida(it) } ?: if (ahora) "Escuchándola…" else "Aún no la he escuchado", transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else (fadeIn(tween(260, 60)) + slideInVertically(tween(300, easing = CURVA)) { it / 2 } togetherWith fadeOut(tween(110))) using SizeTransform(false) }, label = "entiende") { T(it, 14f * sk.tk, p.muted, lh = 1.3f, maxLines = 1) }
        }
        Box(Modifier.size(41.dp, 28.dp), contentAlignment = Alignment.CenterEnd) { if (que != null) Dibuja(Dib.BIEN, 20f, p.accent, Modifier.asoma(), sw = 2.6f) else if (ahora) EqBarras(sk) }
    }
}

// ================================================================ la línea
/** Lo que está elegido en la línea: de cuándo a cuándo (segundos), y su color. */
internal data class Marcado(val a: Double, val b: Double, val color: Color) {
    companion object {
        /** El trozo [k] entero (null: ninguno). */
        fun trozo(l: List<Trozos.Trozo>, k: Int, de: IntArray, cols: List<Color>, banda: Color): Marcado? = l.getOrNull(k)?.let { Marcado(it.t0, it.t1, cols.getOrNull(de.getOrElse(k) { -1 }) ?: banda) }
    }
}
/** Con qué se dibuja: los trozos, de qué canción es cada uno y los colores de las canciones. */
private class Rayado(val l: List<Trozos.Trozo>, val de: IntArray, val cols: List<Color>, val banda: Color) {
    fun color(k: Int): Color = if (de.getOrElse(k) { -1 } < 0) banda else cols.getOrElse(de[k]) { banda }
    /** El estribillo y el drop, con todo su color. */
    fun luz(k: Int): Float = if (l[k].k == "estribillo" || l[k].k == "drop") 1f else .74f
}

/**
 * La línea del remix: sus partes, en rayas del color de su canción ([de]: cuál de [cols], por trozo; −1, la banda), más altos el estribillo y el
 * drop. Al salir, crece de izquierda a derecha; si el remix cambia, cada raya pasa de como estaba a como queda. [marca]: lo elegido; [hecho]: hasta
 * dónde está hecha, de 0 a 1; [aguja]: por dónde suena (−1, no suena). Con [toca], cada parte se puede tocar.
 */
@Composable
internal fun LaLinea(sk: Skin, lv: Int, l: List<Trozos.Trozo>, de: IntArray, cols: List<Color>, marca: Marcado?, hecho: () -> Float, aguja: () -> Float, alto: Float = 96f, sitio: String = "remix-linea", toca: ((Int) -> Unit)? = null) {
    val p = sk.pal; val total = max(.1, l.lastOrNull()?.t1 ?: 0.0); val nace = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(nace) { nace.animateTo(1f, tween(Mov.ms(lv, 950), easing = LinearEasing)) }
    // (al cambiar el remix: de [0], la de antes, a [1], la de ahora)
    val van = remember { arrayOfNulls<Rayado>(2) }; if (van[1]?.l !== l) van[0] = van[1]; van[1] = Rayado(l, de, cols, p.muted)
    val pasa = remember(l) { Animatable(if (lv == 0 || van[0]?.l.isNullOrEmpty()) 1f else 0f) }; LaunchedEffect(pasa) { pasa.animateTo(1f, tween(Mov.ms(lv, 520), easing = LinearEasing)) }
    // (lo elegido: su fondo va de uno a otro)
    val x0 = remember { Animatable(0f) }; val x1 = remember { Animatable(0f) }; val ve = animateFloatAsState(if (marca != null) 1f else 0f, tween(Mov.ms(lv, 200)), label = "elegida")
    val m0 = marca?.let { (it.a / total).toFloat().coerceIn(0f, 1f) }; val m1 = marca?.let { (it.b / total).toFloat().coerceIn(0f, 1f) }
    LaunchedEffect(m0, m1) { if (m0 != null && m1 != null) { if (x1.value == 0f || lv == 0) { x0.snapTo(m0); x1.snapTo(m1) } else { val q = tween<Float>(Mov.ms(lv, 280), easing = CURVA); coroutineScope { launch { x0.animateTo(m0, q) }; launch { x1.animateTo(m1, q) } } } } }
    val q0 = remember { arrayOf(p.fg) }; if (marca != null) q0[0] = marca.color
    Spacer(Modifier.fillMaxWidth().height(alto.dp).spot(sitio).semantics { contentDescription = "La línea del remix: " + l.indices.joinToString { Trozos.que(l, it) } }
        .then(if (toca == null) Modifier else Modifier.pointerInput(l) { detectTapGestures { o -> toca(Trozos.en(l, (o.x / size.width).toDouble() * total).coerceAtLeast(0)) } })
        .drawWithCache {
            val ahora = van[1]!!; val antes = van[0]; val r = Trozos.rayas(l, size.width / density, 3.5f, 2f); val r0 = if (antes == null || antes.l.isEmpty()) null else Trozos.rayas(antes.l, size.width / density, 3.5f, 2f)
            // (a cada raya de ahora, la de antes que tenía más cerca)
            val era = if (r0 == null) null else IntArray(r.x.size).also { e -> var j = 0; for (i in r.x.indices) { while (j + 1 < r0.x.size && abs(r0.x[j + 1] - r.x[i]) <= abs(r0.x[j] - r.x[i])) j++; e[i] = j } }
            val y0 = size.height * .77f; val sube = y0 - 8 * density; val g = 2 * density; val c = CornerRadius(g / 2)
            onDrawBehind {
                val v = ve.value; if (v > 0f) drawRoundRect(q0[0], Offset(x0.value * size.width - 2 * density, 0f), Size(max(8 * density, (x1.value - x0.value) * size.width + 1.5f * density), size.height), CornerRadius(10 * density), alpha = .2f * v)
                val h = hecho(); val s = aguja(); val n = nace.value * 1.35f; val w = size.width / density; val z = pasa.value
                for (i in r.x.indices) {
                    val k = r.k[i]; val x = r.x[i]; val u = x / w; val sale = ((n - u) / .35f).coerceIn(0f, 1f); if (sale <= 0f) continue
                    var color = ahora.color(k); var luz = ahora.luz(k); var alta = r.h[i]
                    if (z < 1f && era != null && r0 != null && antes != null) { val j = era[i]; val e = CURVA.transform((z * 1.4f - u * .4f).coerceIn(0f, 1f)); val kj = r0.k[j]; alta = r0.h[j] + (alta - r0.h[j]) * e; luz = antes.luz(kj) + (luz - antes.luz(kj)) * e; color = lerp(antes.color(kj), color, e) }
                    // (lo último que ha hecho da un saltito)
                    val salto = if (h in .001f..(.999f)) 1f + .22f * exp(-(((u - h) * w / 9f).let { it * it })) else 1f; val a = min(1.06f, alta * salto) * sube * (1f - (1f - sale) * (1f - sale))
                    val q = luz * (if (u > h) .25f else if (s >= 0f && u > s) .5f else 1f)
                    drawRoundRect(color, Offset(x * density, y0 - a), Size(g, a), c, alpha = q); drawRoundRect(color, Offset(x * density, y0 + 3 * density), Size(g, a * .2f), c, alpha = q * .38f)
                }
                if (s >= 0f) { val x = (s * size.width).coerceIn(g / 2, size.width - g / 2); drawLine(p.fg, Offset(x, 5 * density), Offset(x, size.height), g, StrokeCap.Round); drawCircle(p.fg, 4.5f * density, Offset(x, 5 * density)) }
            }
        })
}

/** Los colores de la línea: cuál es cada canción. */
@Composable
internal fun Leyenda(sk: Skin, ts: List<Track?>, cols: List<Color>) = HFlow(16.dp, 6.dp, Modifier.fillMaxWidth().padding(top = 8.dp)) {
    ts.forEachIndexed { i, t -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Spacer(Modifier.size(9.dp).background(cols[i], CircleShape)); T(t?.title ?: "", 14f * sk.tk, sk.pal.fg, Modifier.widthIn(max = 200.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1) } }
}
