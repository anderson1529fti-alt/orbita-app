package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 · Las dos hojas de la función del Karaoke: «Cómo se canta» (con la nota y su nivel, grabarte, la voz guía, el tono, la
 * velocidad, cuadrar la letra, practicar y poner el móvil tumbado) y, al acabar, todo lo de tu actuación.
 */
private val VELOCIDADES = listOf("100" to "Normal", "90" to "90 %", "80" to "80 %", "70" to "70 %")

@Composable
internal fun HojaOpciones(sk: Skin) = HojaCanta(Karaoke.opciones, sk, "Cómo se canta", { Karaoke.opciones = false }) {
    val k = Karaoke; @Suppress("UNUSED_VARIABLE") val v = k.ver
    Titular("Cómo se canta", sk, Modifier.spot("kar-opciones-panel"))
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).cascade(0), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Opcion(sk, "kar-nota", "Con nota", Dib.ESTRELLA, 68f, k.nota) { k.pickNota(!k.nota) }
        Opcion(sk, "kar-nivel", k.nivelNombre(k.nivel), Dib.NIVEL, 68f, null, k.nivel) { k.pickNivel((k.nivel + 1) % 3) }
        Opcion(sk, "kar-grabar", "Grabarme", Dib.GRABA, 68f, k.grabar) { val on = !k.grabar; k.pickGrabar(on); if (on) Nativo.toast("Al acabar te guardo la canción con tu voz") }
    }
    if (k.micErr.isNotEmpty()) T(k.micErr, 14f * sk.tk, sk.pal.bad, Modifier.padding(top = 10.dp), lh = 1.35f)
    Bloque(1, sk, "Voz guía", when (k.guia) { "poco" -> "Bajita, para seguirla"; "toda" -> "Como en la canción"; else -> "Solo la tuya" }) {
        Seg(listOf("no" to "Sin voz", "poco" to "Un poco", "toda" to "Toda"), k.guia, sk, Modifier.spot("kar-guia"), stretch = true, padH = 10.dp, fondo = blanco(.08f)) { k.pickGuia(it) }
    }
    Bloque(2, sk, "Tono", when { k.tono == 0 -> "El de la canción"; k.tono > 0 -> "${semis(k.tono)} más agudo"; else -> "${semis(-k.tono)} más grave" }) { Tono(sk) }
    Bloque(3, sk, "Velocidad", if (k.velocidad >= .995f) "La de la canción" else "Más lenta, en el mismo tono") {
        Seg(VELOCIDADES, "${(k.velocidad * 10).roundToInt() * 10}", sk, Modifier.spot("kar-velocidad"), stretch = true, padH = 8.dp, fondo = blanco(.08f)) { k.pickVelocidad(it.toInt() / 100f) }
    }
    if (k.letra == "sync") Bloque(4, sk, "Letra", when {
        k.letraMano != 0.0 -> "Movida ${"%.1f".format(abs(k.letraMano)).replace('.', ',')} s ${if (k.letraMano < 0) "antes" else "después"}"
        k.versosMovidos > 0 -> "Cuadrada verso a verso con su voz"; k.letraAjuste != 0.0 -> "Cuadrada con la canción"; else -> "Al tiempo de la canción" }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ancho("Antes", sk, Modifier.weight(1f).spot("kar-letra-antes"), alto = 46f, fondo = blanco(.08f)) { k.moverLetra(-.5) }
            Ancho("Después", sk, Modifier.weight(1f).spot("kar-letra-despues"), alto = 46f, fondo = blanco(.08f)) { k.moverLetra(.5) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp).cascade(5), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (k.letra == "sync") Opcion(sk, "kar-practicar-op", if (k.practica) "Practicando" else "Practicar verso", Dib.OTRAS, 68f, k.practica) { k.opciones = false; if (k.practica) k.salirPractica() else k.practicar() }
        if (k.fuenteLetra == "nova" || k.fuenteLetra == "manual") Opcion(sk, "kar-corregir", "Corregir letra", LAPIZ, 68f, false) { k.opciones = false; k.corrigeLetra() }
        Opcion(sk, "kar-girar", "Móvil tumbado", TUMBADO, 68f, k.girada) { k.opciones = false; k.girar(!k.girada) }
    }
}
private val LAPIZ = Dibujo("M4.5 19.5l1-4.4L16 4.7a1.7 1.7 0 0 1 2.5 0l.8.8a1.7 1.7 0 0 1 0 2.5L8.9 18.5zM13.9 6.8l3.3 3.3")
private val TUMBADO = Dibujo("M5 7.5h14a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2zM18 10.8v2.4")
private fun semis(n: Int): String = if (n == 1) "1 semitono" else "$n semitonos"

/** Un mando con su nombre y, a la derecha, cómo está. */
@Composable
private fun Bloque(i: Int, sk: Skin, nombre: String, como: String, mando: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 20.dp).cascade(i)) {
    Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
        T(nombre, 16f * sk.tk, sk.pal.fg, Modifier.semantics { heading() }, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T(como, 14f * sk.tk, sk.pal.muted, Modifier.weight(1f), lh = 1.35f, maxLines = 1, align = TextAlign.End, num = true)
    }
    mando()
}

/** El tono: siete marcas (el de la canción, en medio) y una bola que va a la que se toca o se arrastra. */
@Composable
private fun Tono(sk: Skin) {
    val k = Karaoke; val p = sk.pal; val tope = NovaKaraoke.TONO_MAX; val x = animateFloatAsState(k.tono.toFloat(), if (Mov.nivel() == 0) tween(0) else spring(.62f, 520f), label = "tono")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonRedondo(MENOS, "Más grave", "kar-tono-menos", p.fg, 46f, blanco(.08f), 20f, k.tono > -tope) { k.pickTono(k.tono - 1) }
        Spacer(Modifier.weight(1f).height(46.dp).spot("kar-tono").clearAndSetSemantics { contentDescription = "Tono"; stateDescription = if (k.tono == 0) "El de la canción" else if (k.tono > 0) "${semis(k.tono)} más agudo" else "${semis(-k.tono)} más grave" }.pointerInput(Unit) {
            awaitEachGesture {
                val a = awaitFirstDown(); a.consume(); fun ve(px: Float) { val m = 16 * density; val n = ((px - m) / (size.width - 2 * m) * 2 * tope).roundToInt().coerceIn(0, 2 * tope) - tope; if (n != k.tono) { Toque.tick(); k.pickTono(n) } }
                ve(a.position.x); while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == a.id } ?: break; if (!c.pressed) break; c.consume(); ve(c.position.x) }
            }
        }.drawBehind {
            val m = 16 * density; val y = size.height / 2; val paso = (size.width - 2 * m) / (2 * tope); val cx = size.width / 2; val bx = cx + x.value * paso
            drawLine(blanco(.14f), Offset(m, y), Offset(size.width - m, y), 4 * density, androidx.compose.ui.graphics.StrokeCap.Round); if (abs(bx - cx) > 1f) drawLine(p.accent, Offset(cx, y), Offset(bx, y), 4 * density, androidx.compose.ui.graphics.StrokeCap.Round)
            for (i in -tope..tope) { val u = i.toFloat(); val on = if (x.value >= 0) u in 0f..x.value + .01f else u in x.value - .01f..0f; drawCircle(if (on && abs(x.value) > .02f) p.accent else blanco(if (i == 0) .6f else .34f), (if (i == 0) 5f else 3.5f) * density, Offset(cx + i * paso, y)) }
            drawCircle(cssLinear(120f, Size(26 * density, 26 * density), 0f to p.accent, 1f to p.accent2).let { _ -> androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.accent, p.accent2), Offset(bx - 13 * density, y - 13 * density), Offset(bx + 13 * density, y + 13 * density)) }, 13 * density, Offset(bx, y)); drawCircle(Color.White, 5 * density, Offset(bx, y))
        })
        BotonRedondo(Dib.SUMA, "Más agudo", "kar-tono-mas", p.fg, 46f, blanco(.08f), 20f, k.tono < tope) { k.pickTono(k.tono + 1) }
    }
}

// ================================================================ «Ver todo»
@Composable
internal fun HojaDetalles(sk: Skin) = HojaCanta(Karaoke.detalles, sk, "Tu actuación", { Karaoke.detalles = false }) {
    val k = Karaoke; val p = sk.pal; val a = Actuacion; @Suppress("UNUSED_VARIABLE") val v = k.ver + a.ver; val r = k.resultado ?: return@HojaCanta
    Titular("Así has cantado", sk, Modifier.spot("kar-detalles")); T(k.dice(r), 16f * sk.tk, p.muted, Modifier.padding(top = 6.dp), lh = 1.4f)
    val n = intArrayOf(r.perfectas, r.buenas, r.casi, r.falladas); val total = n.sum()
    if (total > 0) {
        // nota a nota: cuántas has clavado y cuántas se te han ido
        val col = listOf(p.accent, Color(0xFF7CE38B), Color(0xFFFFD166), Color(0xFFFF8A65)); val crece = remember { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { delay(180); crece.animateTo(1f, tween(900, easing = CURVA)) }
        Spacer(Modifier.fillMaxWidth().padding(top = 20.dp).height(16.dp).cascade(1).drawBehind {
            val hueco = 3 * density; val hay = n.count { it > 0 }; val an = (size.width - hueco * (hay - 1)) * crece.value; var x = 0f; drawRoundRect(blanco(.08f), cornerRadius = CornerRadius(size.height / 2))
            for (i in 0..3) if (n[i] > 0) { val w = max(size.height, an * n[i] / total); drawRoundRect(col[i], Offset(min(x, size.width - w), 0f), Size(w, size.height), CornerRadius(size.height / 2)); x += w + hueco }
        })
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).cascade(2).spot("kar-nota-notas")) { Cuantas(sk, n[0], "Clavadas", col[0]); Cuantas(sk, n[1], "Bien", col[1]); Cuantas(sk, n[2], "Casi", col[2]); Cuantas(sk, n[3], "Falladas", col[3]) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp).cascade(3)) {
        if (r.racha >= 2) Renglon(sk, "La racha más larga", "${r.racha} notas"); if (r.largas > 0) Renglon(sk, "Notas largas aguantadas", "${r.sostenidas} de ${r.largas}"); if (r.vibratos > 0) Renglon(sk, "Vibratos", "${r.vibratos}")
        if (r.extra > 0) Renglon(sk, "Puntos extra por todo eso", "+${r.extra}", p.accent); if (k.mejor >= 0) Renglon(sk, if (k.record) "Tu mejor nota en ${k.nivelNombre(r.nivel)}, la de hoy" else "Tu mejor nota en ${k.nivelNombre(k.nivel)}", "${k.mejor}", if (k.record) p.accent else p.fg)
    }
    if (k.hist.size >= 2) Ultimas(sk, k.hist.take(10).reversed())
    if (k.conGuia && r.nota >= 0) T("Con la voz guía entera, el micrófono la oye a ella: esta vez no cuenta para tu mejor nota.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 14.dp), lh = 1.4f)
    val peor = k.peorMomento
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).cascade(5), Arrangement.spacedBy(10.dp)) {
        if (a.estado == "guardada") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Ancho(if (a.oyendo) "Parar" else "Escuchar mi versión", sk, Modifier.weight(1f).spot("kar-toma-escuchar"), fondo = blanco(.1f)) { a.escucha() }
            // (borrar, con dos toques)
            var seguro by remember(a.guardadaId) { mutableStateOf(false) }; LaunchedEffect(seguro) { if (seguro) { delay(3000); seguro = false } }
            Ancho(if (seguro) "¿Seguro?" else "Borrar", sk, Modifier.widthIn(min = 104.dp).spot("kar-toma-borrar"), fondo = if (seguro) p.bad.copy(alpha = .3f) else blanco(.1f)) { if (seguro) { a.borra(); Nativo.toast("Grabación borrada") } else seguro = true }
        }
        if (peor != null && k.letra == "sync") Ancho("Practicar lo que más costó", sk, Modifier.fillMaxWidth().spot("kar-detalles-practicar"), principal = true) { k.detalles = false; k.practicar(peor.first) }
    }
}
@Composable
private fun RowScope.Cuantas(sk: Skin, n: Int, x: String, color: Color) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
    T("$n", 21f * min(sk.tk, 1.2f), color, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.03f, maxLines = 1, num = true); T(x, 14f * min(sk.tk, 1.15f), sk.pal.muted, lh = 1.3f, maxLines = 1)
}
@Composable
private fun Renglon(sk: Skin, x: String, n: String, color: Color = sk.pal.fg) = Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    T(x, 15.5f * sk.tk, sk.pal.fg, Modifier.weight(1f), lh = 1.3f, maxLines = 2); T(n, 16f * sk.tk, color, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1, num = true)
}
/** Tus últimas notas en esta canción: una barra por vez, la de hoy a la derecha y con color. */
@Composable
private fun Ultimas(sk: Skin, l: List<Pair<Int, Int>>) = Column(Modifier.fillMaxWidth().padding(top = 16.dp).cascade(4)) {
    val p = sk.pal; T("Tus últimas veces", 16f * sk.tk, p.fg, Modifier.padding(bottom = 10.dp).semantics { heading() }, weight = FontWeight.Bold, lh = 1.3f)
    Row(Modifier.fillMaxWidth().height(104.dp).semantics(mergeDescendants = true) { contentDescription = "Tus últimas notas: " + l.joinToString { "${it.first}" } }, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
        l.forEachIndexed { i, q ->
            val hoy = i == l.lastIndex; val g = remember { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { delay(260 + i * 55L); g.animateTo(1f, tween(620, easing = REBOTE)) }
            Column(Modifier.weight(1f).widthIn(max = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T("${q.first}", 13.5f, if (hoy) p.accent else p.muted, weight = FontWeight.Bold, lh = 1.4f, maxLines = 1, num = true)
                Box(Modifier.fillMaxWidth().height((10 + q.first * .7f).dp).graphicsLayer { transformOrigin = TransformOrigin(.5f, 1f); scaleY = g.value }.clip(sk.r(9f)).then(if (hoy) Modifier.aColor(p, 180f) else Modifier.background(blanco(.14f))))
            }
        }
    }
}
