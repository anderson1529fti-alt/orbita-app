package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONObject

// ================================================================ «Tu año en Órbita», lo que se ve
/**
 * 9.0 · Cada tarjeta ([RcWin.slides]) cuenta una sola cosa, y muy grande: el número que sube, el disco de tu canción girando, las barras que
 * crecen; Nova sale en las que habla de sí misma. Se pasan solas; tocar a la derecha (o deslizar) sigue, a la izquierda vuelve, y dejar el
 * dedo la para.
 */
@Composable
internal fun RecapWindow(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val v = RcWin.ver
    val st = RcWin.s ?: return; val sl = RcWin.slides.getOrNull(RcWin.i) ?: return
    val lv = Mov.nivel(); val arriba = max(12f, Nativo.topInset())
    Box(Modifier.fillMaxSize().background(Color(0xFF06050B)).pointerInput(Unit) {
        awaitEachGesture {
            val x0 = awaitFirstDown().position.x
            fun suelta(u: PointerInputChange?, toque: Boolean) {
                if (u == null) return
                val dx = u.position.x - x0
                if (abs(dx) > 44.dp.toPx()) { u.consume(); RcWin.tap(if (dx < 0) 1f else 0f) } else if (toque) { u.consume(); RcWin.tap(u.position.x / size.width) }
            }
            val sigue = try { withTimeout(280L) { suelta(waitForUpOrCancellation(), true) }; false } catch (e: PointerEventTimeoutCancellationException) { true }
            if (sigue) { RcWin.pause(true); val u = waitForUpOrCancellation(); RcWin.pause(false); suelta(u, false) }
        }
    }) {
        Crossfade(sl.h, animationSpec = tween(Mov.ms(lv, 900)), label = "luz") { FloatBg(sk, it.toFloat()) }
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = (arriba + 66f).dp, bottom = (Bar.inset + 18f).dp)) {
            val w = maxWidth.value; val h = maxHeight.value; val ap = w > h && w >= 560f
            AnimatedContent(RcWin.i, Modifier.fillMaxSize(), transitionSpec = {
                val d = if (targetState > initialState) 1 else -1; val ms = Mov.ms(lv, 460)
                if (lv < 2) fadeIn(tween(ms, ms / 3)) togetherWith fadeOut(tween(ms / 2)) else (slideInHorizontally(tween(ms, easing = CURVA)) { it * d / 5 } + fadeIn(tween(ms, ms / 6))) togetherWith (slideOutHorizontally(tween(ms, easing = CURVA)) { -it * d / 5 } + fadeOut(tween(ms / 2)))
            }, label = "tarjetas") { k -> val x = RcWin.slides.getOrNull(k); if (x != null) Lamina9(x, st, sk, w, h, ap) }
        }
        // arriba: por dónde va, qué es, la voz y cerrar
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = arriba.dp)) {
            val i = RcWin.i
            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = if (RcWin.paused) .5f else 1f }, Arrangement.spacedBy(4.dp)) {
                for (k in RcWin.slides.indices) Spacer(Modifier.weight(1f).height(4.dp).drawBehind {
                    val f = if (k < i) 1f else if (k == i) RcWin.prog else 0f; val r = CornerRadius(size.height / 2)
                    drawRoundRect(blanco(.24f), cornerRadius = r); if (f > 0f) drawRoundRect(Color.White, size = Size(max(size.height, size.width * f), size.height), cornerRadius = r)
                })
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(start = 8.dp)) { if (sl.k != "hola") T("Tu ${st.y}", 16f * sk.tk, blanco(.8f), weight = FontWeight.Bold, maxLines = 1) }
                val on = RcWin.voiceOn(); val puede = Nova.voiceOn()
                Box(Modifier.graphicsLayer { alpha = if (puede) 1f else .45f }) { EnCristal {
                    Box(Modifier.size(44.dp).spot("rec-voz").semantics { contentDescription = if (on) "Que no lo cuente en voz alta" else "Que lo cuente en voz alta"; role = Role.Button }.press(.88f, puede, feel = true) { RcWin.toggleVoice() }, contentAlignment = Alignment.Center) {
                        Ico(if (on) "M11 5L6 9H2v6h4l5 4V5zM15.5 8.5a5 5 0 010 7M19 5a10 10 0 010 14" else "M11 5L6 9H2v6h4l5 4V5zM22 9l-6 6M16 9l6 6", 20f, Color.White, sw = 2f)
                    }
                } }
                EnCristal { Redondo(Dib.QUITA, "Cerrar", Color.White, "rec-cierra", 19f) { RcWin.close() } }
            }
        }
    }
}

/** Cómo se coloca una tarjeta: el dibujo encima de lo que dice o, tumbado, a su lado. Si no cabe, se baja. */
@Composable
private fun Coloca(ap: Boolean, centro: Boolean = false, figura: (@Composable () -> Unit)? = null, texto: @Composable ColumnScope.() -> Unit) {
    val sc = rememberScrollState()
    if (ap && figura != null) Row(Modifier.fillMaxSize().padding(horizontal = 26.dp), Arrangement.spacedBy(30.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(.8f), contentAlignment = Alignment.Center) { figura() }
        Column(Modifier.weight(1f).seDesvanece(sc, 22f).verticalScroll(sc), content = texto)
    } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().seDesvanece(sc, 22f).verticalScroll(sc).padding(horizontal = 26.dp), horizontalAlignment = if (centro) Alignment.CenterHorizontally else Alignment.Start) { figura?.invoke(); texto() }
    }
}
private fun tinta(p: Pal) = Degradado(100f, .08f to p.fg, .62f to p.accent, 1f to p.accent2)
@Composable
private fun Antes9(texto: String, sk: Skin, modifier: Modifier = Modifier) = T(texto, 18f * sk.tk, blanco(.8f), modifier.padding(bottom = 6.dp), weight = FontWeight.SemiBold, lh = 1.35f)
@Composable
private fun Dice9(texto: String, sk: Skin, centro: Boolean = false) = T(texto, 18f * sk.tk, blanco(.86f), Modifier.padding(top = 12.dp).widthIn(max = 460.dp), lh = 1.45f, align = if (centro) TextAlign.Center else TextAlign.Start)
/** Dos palabras (o un [numero], con las cifras de ancho fijo), tan grande como quepa en un renglón. */
@Composable
private fun Enorme(cabe: String, sk: Skin, tam: Float, numero: Boolean = false, dibuja: @Composable (Float) -> Unit) = BoxWithConstraints { dibuja(if (numero) min(tam, (maxWidth.value - 8f) / ancho9(cabe, sk.display, sk.displayBold, -.035f)) else tamQueCabe(cabe, letraTitular(sk), maxWidth.value - 8f, tam)) }
/** Un nombre: grande, en los renglones que haga falta y sin partir ninguna palabra. */
@Composable
private fun Nombre9(texto: String, sk: Skin, tam: Float, color: Boolean = false) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val p = sk.pal; val larga = remember(texto) { texto.split(' ').maxByOrNull { it.length } ?: texto }; val cabe = tamQueCabe(larga, letraTitular(sk), maxWidth.value - 4f, tam * sk.tk)
    T(texto, min(cabe, (if (texto.length > 40) .62f else if (texto.length > 24) .78f else 1f) * tam * sk.tk), p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.12f, ls = -.035f, maxLines = 4, brush = if (color) remember(p.fg, p.accent, p.accent2) { tinta(p) } else null)
}
/** Nova, con sus órbitas y la cara que toca. */
@Composable
private fun NovaLoDice(sk: Skin, lado: Float, gesto: Gesto, cara: Cara) {
    LaunchedEffect(Unit) { delay(520); Mascota.pide(3200L) { it.haz(gesto); it.pon(cara, 3.2f) } }
    Box(Modifier.size((lado * 1.5f).dp, (lado * 1.24f).dp), contentAlignment = Alignment.Center) { Orbitas(sk, true, Modifier.requiredSize((lado * 2.1f).dp)); BigAvatar(sk, lado) }
}

/** Lo que cuenta cada tarjeta, en [w] × [h]; [ap]: tumbado. */
@Composable
private fun Lamina9(sl: RcWin.Slide, s: Recap.Stats, sk: Skin, w: Float, h: Float, ap: Boolean) {
    val p = sk.pal; val nova = Nova.name(); val ladoNova = if (ap) min(h * .62f, 210f) else min(w * .5f, min(h * .3f, 214f))
    val letra: @Composable (String, Float) -> Unit = { txt, t -> T(txt, t, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.08f, ls = -.035f, maxLines = 1, num = true, brush = remember(p.fg, p.accent, p.accent2) { tinta(p) }) }
    when (sl.k) {
        "hola" -> Coloca(ap, !ap, { NovaLoDice(sk, ladoNova * (if (ap) 1f else 1.1f), Gesto.SALUDA, Cara.FELIZ) }) {
            if (!ap) Spacer(Modifier.height(18.dp))
            Enorme("Tu ${s.y}", sk, 92f * sk.tk, true) { t -> letra("Tu ${s.y}", t) }; Dice9("$nova ha estado tomando nota. ¿Vemos lo que ha sonado?", sk, !ap)
        }
        "tiempo" -> {
            val (n, u) = Recap.hours(s.sec); val dec = ',' in n
            val rato: @Composable () -> Unit = { Column(Modifier.fillMaxWidth()) {
                Antes9("Has escuchado", sk)
                Enorme(n, sk, if (ap) h * .5f else min(210f, h * .34f), true) { t -> Cifra(n.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0, { x -> if (dec) (Math.round(x * 10) / 10.0).toString().replace('.', ',') else Recap.nES(x) }) { letra(it, t) } }
                Enorme("$u de música", sk, 32f * sk.tk) { t -> T("$u de música", t, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1) }
            } }
            Coloca(ap, false, rato) {
            Dice9(sl.say.substringAfter("de música. ", ""), sk)
            HFlow(28.dp, 16.dp, Modifier.padding(top = if (ap) 20.dp else 30.dp)) { for ((k, que) in listOf(s.plays to "canciones", s.nSongs to "distintas", s.nArtists to (if (s.nArtists == 1) "artista" else "artistas")).withIndex()) Column(Modifier.brota(k + 2, cada = 130)) {
                Cifra(que.first.toDouble(), { Recap.nES(it) }) { T(it, 28f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.035f, maxLines = 1, num = true) }; T(que.second, 15.5f * sk.tk, blanco(.74f), lh = 1.35f)
            } } }
        }
        "cancion" -> {
            val c = s.tracks[0]; val t = Lib.byId(c.id); var sale by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(480); sale = true }
            Coloca(ap, false, { FundaChica(listOf(if (t != null) Inicio.cover(t) else JSONObject().put("i", c.title.trim().take(1).uppercase().ifEmpty { "♪" }).put("h", 280)), Momento.phHue(t).toFloat(), sale, sk, if (ap) min(h * .74f, w * .27f) else min(w * .64f, min(h * .4f, 290f))) }) {
                if (!ap) Spacer(Modifier.height(30.dp))
                Antes9("Tu canción del año", sk); Nombre9(c.title, sk, 44f)
                if (RcWin.artistOk(c.artist)) T(c.artist, 20f * sk.tk, blanco(.8f), Modifier.padding(top = 5.dp), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 2)
                HFlow(14.dp, 10.dp, Modifier.padding(top = 18.dp)) {
                    Box(Modifier.height(42.dp), contentAlignment = Alignment.Center) { T("Sonó ${RcWin.veces(c.plays)}", 18f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1) }
                    if (t != null && !(UiState.nowId == c.id && Bar.playing)) Pildora(sk, "Ponla", "Poner ${c.title}", Dib.PLAY, "rec-ponla") { RcWin.playTop() }
                }
            }
        }
        "top5" -> { val top = s.tracks.take(5); Coloca(ap, false, { Nombre9("Tus ${listOf("tres", "cuatro", "cinco")[(top.size - 3).coerceIn(0, 2)]} canciones", sk, 40f) }) {
            Column(Modifier.padding(top = if (ap) 0.dp else 14.dp)) { for ((k, r) in top.withIndex()) Row(Modifier.fillMaxWidth().brota(top.size - k, cada = 120).padding(vertical = 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.width((30f * sk.tk).dp)) { if (k == 0) letra("1", 32f * sk.tk) else T("${k + 1}", 32f * sk.tk, blanco(.5f), family = sk.display, weight = sk.displayBold, lh = 1.08f, ls = -.035f, maxLines = 1) }
                Portadita(r, sk, 54f)
                Column(Modifier.weight(1f)) { T(r.title, 17f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T((if (RcWin.artistOk(r.artist)) r.artist + ", " else "") + RcWin.veces(r.plays), 15f * sk.tk, blanco(.74f), lh = 1.35f, maxLines = 1) }
            } }
        } }
        "artista" -> {
            val a = s.artists.first { RcWin.artistOk(it.name) }; val otros = s.artists.filter { it !== a && RcWin.artistOk(it.name) }.take(if (h < 560f) 3 else 4); val mx = max(1.0, a.sec)
            val caras = remember(a) { s.tracks.filter { it.artist == a.name }.mapNotNull { Lib.byId(it.id) }.distinctBy { it.album.ifEmpty { it.id } }.take(5).map { Inicio.cover(it) } }
            Coloca(ap, false, if (caras.isEmpty()) null else { -> CarasEnFila(caras, sk, if (ap) 92f else min(112f, h * .17f), Modifier.fillMaxWidth()) }) {
                if (!ap && caras.isNotEmpty()) Spacer(Modifier.height(26.dp))
                Antes9("Tu artista del año", sk); Nombre9(a.name, sk, 54f, true); Dice9("${Recap.hoursTxt(a.sec)} con su música, ${Discoteca.canciones(a.songs.size)}.", sk)
                val k = remember { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { delay(420); k.animateTo(1f, tween(1000, easing = CURVA)) }
                if (otros.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.spacedBy(13.dp)) { for ((i, x) in otros.withIndex()) Column(Modifier.fillMaxWidth().brota(i + 2, cada = 110)) {
                    T("${i + 2}. ${x.name}", 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1)
                    Spacer(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(blanco(.1f), cornerRadius = r); val x1 = max(size.height, size.width * max(.04f, (x.sec / mx).toFloat()) * k.value); drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, size.width), size = Size(x1, size.height), cornerRadius = r) })
                } }
            }
        }
        "cuando" -> {
            fun top(a: DoubleArray): Int { var b = 0; for (k in a.indices) if (a[k] > a[b]) b = k; return b }
            val pm = top(s.months); val ph = top(s.hours); val pd = top(s.dows); val mx = max(1.0, s.months[pm])
            val uno: @Composable (Int, String, String) -> Unit = { i, que, x -> Column(Modifier.brota(i, cada = 170).padding(top = if (i == 0) 0.dp else 14.dp)) { T(que, 16f * sk.tk, blanco(.74f), weight = FontWeight.SemiBold, lh = 1.3f); Enorme(x, sk, 36f * sk.tk) { t -> T(x, t, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1) } } }
            val k = remember { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { delay(520); k.animateTo(1f, tween(1200)) }
            val meses: @Composable () -> Unit = { Column(Modifier.fillMaxWidth()) {
            Canvas(Modifier.padding(top = if (ap) 0.dp else 30.dp).fillMaxWidth().height((h * (if (ap) .5f else .2f)).coerceIn(64f, 132f).dp).semantics { contentDescription = "Tu música mes a mes: donde más, en ${Recap.MESES[pm]}" }) {
                val g = 5 * density; val an = (size.width - 11 * g) / 12; val r = CornerRadius(min(an / 2, 7 * density))
                for (i in 0 until 12) { val x = CURVA.transform(((k.value * 1.7f - i * .06f)).coerceIn(0f, 1f)); val al = max(an.coerceAtMost(8 * density), size.height * (s.months[i] / mx).toFloat() * x); val de = Offset(i * (an + g), size.height - al)
                    if (i == pm) drawRoundRect(Brush.verticalGradient(listOf(p.accent, p.accent2), 0f, size.height), de, Size(an, al), r) else drawRoundRect(blanco(.22f), de, Size(an, al), r) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 7.dp), Arrangement.spacedBy(5.dp)) { for (i in 0 until 12) T(Recap.MESES[i].take(1).uppercase(), 13f * min(sk.tk, 1.15f), if (i == pm) p.fg else blanco(.6f), Modifier.weight(1f), weight = if (i == pm) FontWeight.Bold else FontWeight.Medium, align = TextAlign.Center, maxLines = 1) }
            } }
            Coloca(ap, false, if (ap) meses else null) {
                uno(0, "Tu mes", Cerebro.cap(Recap.MESES[pm])); uno(1, "Tu momento, sobre las $ph:00", Cerebro.cap(RcWin.franja(ph).phrase)); uno(2, "Tu día", "El ${Momento.DAYS[pd]}")
                if (!ap) meses()
            }
        }
        "records" -> Coloca(ap) {
            Nombre9("Tus récords", sk, 40f)
            val uno: @Composable (Int, Dibujo, String, String, String) -> Unit = { i, dib, que, x, mas -> Row(Modifier.fillMaxWidth().brota(i + 1, cada = 170).padding(top = 24.dp), Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(50.dp).background(blanco(.1f), CircleShape), contentAlignment = Alignment.Center) { Dibuja(dib, 24f, p.accent) }
                Column(Modifier.weight(1f)) { T(que, 16f * sk.tk, blanco(.74f), weight = FontWeight.SemiBold, lh = 1.3f); T(x, 25f * sk.tk, p.fg, Modifier.padding(top = 1.dp), family = sk.display, weight = sk.displayBold, lh = 1.18f, ls = -.035f, maxLines = 3); T(mas, 16f * sk.tk, blanco(.8f), Modifier.padding(top = 3.dp), lh = 1.35f) }
            } }
            var i = 0
            if (s.streak.n >= 2) uno(i++, Dib.RAYO, "Tu mejor racha", "${Recap.nES(s.streak.n.toDouble())} días seguidos", "Del ${Recap.fmtDia(s.streak.from)} al ${Recap.fmtDia(s.streak.to)}")
            val bd = s.bigDay; if (bd != null && bd.sec >= 1800) uno(i++, Dib.SOL, "Tu gran día", Cerebro.cap(Recap.fmtDia(bd.ts)), "${Cerebro.fmtLong(bd.sec)} de música")
            val ob = s.obs; val r = if (ob == null) null else s.tracks.firstOrNull { it.id == ob.id }; if (ob != null && r != null) uno(i, Dib.REPITE, "En bucle", "«${r.title}»", "${Cerebro.cap(RcWin.veces(ob.tope))} el ${Recap.fmtDia(ob.topeTs)}")
        }
        "nova" -> Coloca(ap, false, { NovaLoDice(sk, ladoNova, Gesto.PALMAS, Cara.ORGULLO) }) {
            val pct = Math.round(s.novaSec / s.sec * 100).toDouble()
            if (!ap) Spacer(Modifier.height(14.dp))
            Enorme("${pct.toInt()} %", sk, min(150f, h * .24f), true) { t -> Cifra(pct, { "${it.roundToInt()} %" }) { letra(it, t) } }
            Nombre9("lo elegí yo", sk, 36f); Dice9("${Recap.hoursTxt(s.novaSec)} de mezclas, de radio y de tu mezcla del día.${if (s.radioSec >= 600) " Y ${Recap.hoursTxt(s.radioSec)} de emisoras." else ""}", sk)
        }
        "tipo" -> { val (que, dice) = RcWin.type(s)
            val (g, c) = when (que) { "Alma nocturna" -> Gesto.LADOS to Cara.COOL; "Sol de mañana" -> Gesto.ESTIRA to Cara.FELIZ; "Corazón fiel" -> Gesto.CORAZON to Cara.AMOR; "Espíritu explorador" -> Gesto.BUSCA to Cara.CURIOSA; "Alma de radio" -> Gesto.ESCUCHA to Cara.CANTA; "En buenas manos" -> Gesto.TIMIDA to Cara.TIMIDA; else -> Gesto.CELEBRA to Cara.ESTRELLAS }
            Coloca(ap, false, { NovaLoDice(sk, ladoNova, g, c) }) { if (!ap) Spacer(Modifier.height(18.dp)); Antes9("Este año has sido", sk); Nombre9(que, sk, 62f, true); Dice9(dice, sk) }
        }
        "fin" -> Coloca(ap, true, { LaTarjeta(s.y, sk, if (ap) h * .84f else min(h - 202f, 560f)) }) {
            if (!ap) Spacer(Modifier.height(24.dp)) else { Nombre9("Tu ${s.y}", sk, 60f, true); Spacer(Modifier.height(18.dp)) }
            Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                BotonPie(sk, "Compartir", "rec-comparte", Modifier.weight(1.3f), true) { RcWin.share(false) }; BotonPie(sk, "Guardar", "rec-guarda", Modifier.weight(1f)) { RcWin.share(true) }
            }
            Spacer(Modifier.height(12.dp)); Pildora(sk, "Escuchar tu ${s.y}", "Escuchar tus canciones de ${s.y}", Dib.PLAY, "rec-escucha") { RcWin.listen() }
        }
    }
}

/** La imagen para compartir, como una lámina que se ha dejado encima. */
@Composable
private fun LaTarjeta(y: Int, sk: Skin, alto: Float) {
    val lv = Mov.nivel(); val im = RcWin.img; val k = remember { Animatable(if (lv < 2) 1f else 0f) }; LaunchedEffect(im != null) { if (im != null) k.animateTo(1f, tween(Mov.ms(lv, 620), easing = CURVA)) }
    val forma = RoundedCornerShape(22.dp)
    Box(Modifier.graphicsLayer { val x = k.value; rotationZ = -2.2f * x; val e = .94f + .06f * x; scaleX = e; scaleY = e }.padding(vertical = 13.dp).size((alto * .5625f).dp, alto.dp).glow(Color(0x80000000), 22.dp, 34.dp, 14.dp, 0.dp).clip(forma).background(Color(0xFF15101F)).border(1.dp, blanco(.14f), forma), contentAlignment = Alignment.Center) {
        if (im != null) Image(remember(im) { im.asImageBitmap() }, "Tu $y en Órbita: tu tiempo, tu canción, tus cinco canciones y tus artistas", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (RcWin.imgErr) T("No he podido dibujar la imagen.", 16f * sk.tk, blanco(.8f), Modifier.padding(20.dp), lh = 1.4f, align = TextAlign.Center)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) { Trabajando(sk.pal.accent, sk.pal.accent2, Modifier.size(96.dp, 30.dp), 15); T("Preparando tu imagen…", 15f * sk.tk, blanco(.8f), Modifier.padding(top = 12.dp), align = TextAlign.Center) }
    }
}

/** La portada de una canción del resumen (o su inicial, si ya no está en el móvil). */
@Composable
private fun Portadita(r: DeCancion, sk: Skin, lado: Float) { val t = Lib.byId(r.id); HCover(if (t != null) Inicio.cover(t) else JSONObject().put("i", r.title.trim().take(1).uppercase().ifEmpty { "♪" }).put("h", 280), sk, Modifier.size(lado.dp).clip(sk.r(13f)), lado * .36f, lado.roundToInt()) }
