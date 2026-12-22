package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 · Lo que va encima del escenario mientras cantas: abajo, la voz guía, la pausa y volver a empezar, con la línea de por
 * dónde vas; si paras, practicar ese verso; en la pared, lo que haga falta saber si no hay letra; y al acabar, tu nota, con tu
 * mejor momento para escucharlo. «Cómo se canta» y «Ver todo» suben en sus hojas ([HojaOpciones], [HojaDetalles]).
 *
 * Es lo mismo en el apartado de Karaoke y en su ventana, de pie y con el móvil tumbado ([Planta]).
 */
@Composable
internal fun Actuando(f: Funcion, sk: Skin, pl: Planta, arriba: Float, abajo: Float, actua: Boolean) {
    val lv = Mov.nivel(); val ve = remember { Animatable(0f) }; var montada by remember { mutableStateOf(actua) }; if (actua && !montada) montada = true
    LaunchedEffect(actua) { if (actua) ve.animateTo(1f, tween(if (lv == 0) 0 else 350)) else { ve.animateTo(0f, tween(if (lv == 0) 0 else 260)); montada = false } }
    if (montada) {
        val k = Karaoke; @Suppress("UNUSED_VARIABLE") val v = k.ver + Voces.ver
        val fin = k.acabado && !k.practica; val va = Canta.falta().isEmpty()
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ve.value }) {
            // (lo de debajo no se toca; a Nova, sí)
            if (actua) Spacer(Modifier.offset(y = (arriba + 52).dp).fillMaxWidth().height((pl.H - 52 + abajo).dp).pointerInput(pl) { detectTapGestures { o -> val x = (o.x / density - pl.cx) / pl.r1; val y = (pl.y1 - 52 - pl.n1 * .1967f - o.y / density) / pl.r1; if (hypot(x, y) < 1.3f) Mascota.toque(x, y) } })
            val a1 = pl.alto1(k.nota && !fin); val a2 = pl.suelo(k.practica)
            EnLaPared(sk, pl, Modifier.offset(pl.x0.dp, (arriba + 52 + a1).dp).size(pl.an.dp, (a2 - a1).dp), Canta.enPared())
            Mandos(f, sk, pl, arriba, actua && va && !fin)
            if (fin && !k.calificando) Final(f, sk, pl, arriba)
        }
    }
}

/** Mientras se canta (o se prepara): la pantalla no se apaga (cantando no se toca el móvil) y lo que se esperaba, en cuanto llega, sigue. */
@Composable
internal fun EnEscena() {
    val vista = LocalView.current
    DisposableEffect(vista) { vista.keepScreenOn = true; Karaoke.encendida = true; onDispose { vista.keepScreenOn = false; Karaoke.encendida = false } }
    // (el separador recién bajado, a quitar la voz; la letra que esperaba al oído de Nova o a la voz separada, a sacarla)
    LaunchedEffect(Voces.state) { if (Voces.state == "lista" && Karaoke.estado == "modelo") Karaoke.sigue() }
    LaunchedEffect(LetraNova.modelo, LetraNova.estado, Karaoke.estado) { Karaoke.sigueLetra() }
}

internal val OSCURO = Color(0xD1140E22)
internal fun reloj(s: Double): String { val r = max(0, s.roundToInt()); return "${r / 60}:${(r % 60).toString().padStart(2, '0')}" }

// ================================================================ los mandos
@Composable
private fun Mandos(f: Funcion, sk: Skin, pl: Planta, arriba: Float, on: Boolean) {
    val k = Karaoke; val p = sk.pal; val lv = Mov.nivel()
    val u = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else if (on) 450 else 240, if (on && lv > 0) 350 else 0, CURVA), label = "mandos"); val hay by remember { derivedStateOf { u.value > .002f } }
    if (!on && !hay) return
    val dedo = remember { mutableFloatStateOf(-1f) }; val parada = !k.sonando && !k.esperando
    // encima de la línea: lo que pasa, si pasa algo, y los botones de practicar
    Column(Modifier.offset(pl.x0.dp, (arriba + 52).dp).size(pl.an.dp, (pl.H - 52 - 86 - (if (pl.ancha) 6 else 16)).dp).graphicsLayer { alpha = u.value }.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
        Aviso(on && k.micErr.isNotEmpty(), sk, k.micErr, "kar-mic-error", Dib.MIC) { abreAjustesDelMovil() }
        Aviso(on && k.esperando, sk, "Espera: ${Nova.name()} sigue quitando la voz…", "kar-espera")
        Aviso(on && k.nota && k.sonando && k.noTeOye, sk, if (k.auriculares) "Acerca el micro a la boca: no te oigo bien" else "Acércate más: no te oigo bien", "kar-no-te-oye", Dib.MIC)
        Aviso(on && parada && !k.practica && k.letra == "sync" && dedo.floatValue < 0f, sk, "Practicar este verso", "kar-practicar", Dib.OTRAS) { k.practicar() }
        AnimatedVisibility(k.practica && on, enter = fadeIn(tween(260)) + expandVertically(tween(Mov.ms(lv, 320), easing = CURVA), Alignment.Bottom), exit = fadeOut(tween(160)) + shrinkVertically(tween(Mov.ms(lv, 240)), Alignment.Bottom)) { Practica(sk) }
    }
    Box(Modifier.offset(pl.x0.dp, (arriba + pl.H - 86).dp).size(pl.an.dp, 86.dp).graphicsLayer { alpha = u.value; translationY = (1 - u.value) * 30 * density }) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { BotonRedondo(Dib.CASCOS, if (k.guia == "no") "Voz guía, apagada" else "Voz guía, encendida", "kar-guia-rapida", if (k.guia == "no") p.fg else p.accent) { val si = k.guia == "no"; k.pickGuia(if (si) "poco" else "no"); Nativo.toast(if (si) "Se oye bajito al cantante" else "Voz guía apagada") } }
            Box(Modifier.size(64.dp).spot("kar-play").semantics { contentDescription = if (k.sonando) "Pausa" else "Seguir"; role = Role.Button }.press(.9f, feel = true) { k.playPause() }.clip(CircleShape).aColor(p, 120f), contentAlignment = Alignment.Center) { PlayPausa(k.sonando, 28f, p.onAccent) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                // (practicando ya se repite solo: aquí se sale)
                AnimatedContent(k.practica, transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) }, contentAlignment = Alignment.CenterStart, label = "repetir") { si ->
                    if (si) Box(Modifier.spot("kar-practica-salir")) { Ancho("Seguir", sk, Modifier.widthIn(min = 92.dp), alto = 52f, fondo = OSCURO) { k.salirPractica() } }
                    else BotonRedondo(Dib.OTRAS, "Empezar otra vez", "kar-repetir", p.fg) { k.seek(0.0) }
                }
            }
        }
        Linea(f, sk, pl, dedo, parada)
    }
}
@Composable
internal fun BotonRedondo(dib: Dibujo, dice: String, sitio: String, color: Color, lado: Float = 52f, fondo: Color = OSCURO, tam: Float = 24f, on: Boolean = true, toca: () -> Unit) {
    val x = animateFloatAsState(if (on) 1f else .35f, tween(200), label = "bola")
    Box(Modifier.size(lado.dp).spot(sitio).semantics { contentDescription = dice; role = Role.Button }.press(.9f, enabled = on, feel = true, onClick = toca).clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) { Dibuja(dib, tam, color, Modifier.graphicsLayer { alpha = x.value }) }
}

/** Algo que pasa mientras cantas (o que se puede hacer): una pastilla que sale sobre los mandos y se va sola. */
@Composable
private fun ColumnScope.Aviso(on: Boolean, sk: Skin, texto: String, sitio: String, dib: Dibujo? = null, toca: (() -> Unit)? = null) {
    val lv = Mov.nivel(); var ultimo by remember { mutableStateOf(texto) }; if (on) ultimo = texto
    AnimatedVisibility(on, enter = fadeIn(tween(240)) + expandVertically(tween(Mov.ms(lv, 300), easing = CURVA), Alignment.Bottom), exit = fadeOut(tween(160)) + shrinkVertically(tween(Mov.ms(lv, 220)), Alignment.Bottom)) {
        Row(Modifier.heightIn(min = 44.dp).spot(sitio).semantics(mergeDescendants = true) { if (toca != null) role = Role.Button else liveRegion = LiveRegionMode.Polite }.then(if (toca != null) Modifier.press(.96f, feel = true, onClick = toca) else Modifier).clip(sk.r(22f)).background(OSCURO).padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dib != null) Dibuja(dib, 18f, sk.pal.fg); T(ultimo, 15f * min(sk.tk, 1.2f), sk.pal.fg, Modifier.weight(1f, fill = false), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 3)
        }
    }
}
private fun abreAjustesDelMovil() { val a = Nativo.act ?: return; try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", a.packageName, null))) } catch (ignored: Throwable) { } }

/**
 * Por dónde vas: una línea fina con los colores de la canción. Parado (o con el dedo encima) engorda y saca su bolita y sus
 * tiempos; arrastrando, el momento sale en un globo y al soltar se va a él. Lo que Nova aún no ha separado se ve más apagado.
 */
@Composable
private fun Linea(f: Funcion, sk: Skin, pl: Planta, dedo: MutableFloatState, parada: Boolean) {
    val k = Karaoke; val p = sk.pal; val lado = if (pl.ancha) 20f else 0f; val toca = dedo.floatValue >= 0f; val lv = Mov.nivel()
    val g = animateFloatAsState(if (toca || parada) 1f else 0f, tween(if (lv == 0) 0 else 220, easing = CURVA), label = "linea"); val dur = max(1.0, k.dur)
    fun ahora(): Float = if (dedo.floatValue >= 0f) dedo.floatValue else (k.pos() / dur).toFloat().coerceIn(0f, 1f)
    fun ve(u: Float) = k.seek(if (u < .004f) 0.0 else u * dur)
    Box(Modifier.offset(lado.dp, (-13).dp).size((pl.an - 2 * lado).dp, 26.dp).spot("kar-tiempo").clearAndSetSemantics { contentDescription = "Por dónde vas"; stateDescription = "${reloj(ahora() * dur)} de ${reloj(dur)}" }
        .pointerInput(dur) {
            awaitEachGesture {
                val a = awaitFirstDown(); a.consume(); dedo.floatValue = (a.position.x / size.width).coerceIn(0f, 1f); Toque.tick(); var vale = true
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == a.id }; if (c == null) { vale = false; break }
                    // (si el dedo se va lejos de la línea, no se mueve nada)
                    vale = abs(c.position.y - size.height / 2f) < 90 * density; if (c.positionChange() != Offset.Zero) c.consume(); if (!c.pressed) break; dedo.floatValue = if (vale) (c.position.x / size.width).coerceIn(0f, 1f) else (k.pos() / dur).toFloat().coerceIn(0f, 1f) }
                if (vale) ve(dedo.floatValue); dedo.floatValue = -1f
            }
        }.drawBehind {
            f.e.cuadro.longValue; val x = g.value; val h = (3 + 3 * x) * density; val y = (size.height - h) / 2; val c = if (lado > 0f || x > 0f) CornerRadius(h / 2 * (if (lado > 0f) 1f else x)) else CornerRadius.Zero; val an = size.width; val u = ahora()
            fun raya(a: Float, b: Float, co: Color) { if (b > a) drawRoundRect(co, Offset(an * a, y), Size(an * (b - a), h), c) }
            raya(0f, 1f, blanco(.08f + .06f * x)); if (k.estado == "separando") raya(0f, k.prog.coerceIn(0f, 1f), blanco(.1f))
            if (k.practica) { val (a, b) = k.tramo(); raya((a / dur).toFloat(), (b / dur).toFloat(), p.accent.copy(alpha = .4f)) }
            if (u > 0f) drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, max(1f, an * u)), Offset(0f, y), Size(an * u, h), c)
            if (x > .01f) drawCircle(Color.White, 7.5f * density * x, Offset((an * u).coerceIn(8 * density, an - 8 * density), size.height / 2))
        })
    // los tiempos, al parar; y el globo, con el dedo
    if ((parada && !k.practica) || toca) Row(Modifier.offset((lado + (if (lado > 0f) 0 else 16)).dp, (-34).dp).width((pl.an - 2 * lado - (if (lado > 0f) 0 else 32)).dp).graphicsLayer { alpha = g.value }) {
        T(reloj(k.pos()), 13.5f, blanco(.8f), Modifier.graphicsLayer { alpha = if (dedo.floatValue in 0f.. .18f) 0f else 1f }, weight = FontWeight.SemiBold, maxLines = 1, num = true); Spacer(Modifier.weight(1f)); T(reloj(dur), 13.5f, blanco(.8f), Modifier.graphicsLayer { alpha = if (dedo.floatValue > .82f) 0f else 1f }, weight = FontWeight.SemiBold, maxLines = 1, num = true)
    }
    if (toca) Box(Modifier.offset { IntOffset(((lado + (dedo.floatValue * (pl.an - 2 * lado) - 32).coerceIn(8f, pl.an - 2 * lado - 72)) * density).roundToInt(), (-56 * density).roundToInt()) }.size(64.dp, 34.dp).clip(CircleShape).background(p.fg), contentAlignment = Alignment.Center) { T(reloj(dedo.floatValue * dur), 15f, p.onAccent, weight = FontWeight.Bold, maxLines = 1, num = true) }
}

/** Practicar: qué verso (o versos) se repite, cómo ha salido la vuelta y a qué velocidad. */
@Composable
private fun Practica(sk: Skin) {
    val k = Karaoke; val p = sk.pal; val n = (k.pA..k.pB).count { k.lines.getOrNull(it)?.text?.isNotBlank() == true }.coerceAtLeast(1)
    val salta = remember { Animatable(1f) }; LaunchedEffect(k.vueltas) { if (k.vueltas > 0 && Mov.nivel() > 0) { salta.snapTo(0f); salta.animateTo(1f, tween(420)) } }
    Row(Modifier.fillMaxWidth().widthIn(max = 520.dp).height(58.dp).clip(sk.r(29f)).background(Color(0xE0140E22)).padding(horizontal = 6.dp).spot("kar-practica"), verticalAlignment = Alignment.CenterVertically) {
        BotonRedondo(Dib.ATRAS, "El verso de antes", "kar-practica-antes", p.fg, 40f, Color.Transparent, 21f) { k.moverPractica(-1) }
        BotonRedondo(MENOS, "Un verso menos", "kar-practica-menos", p.fg, 38f, blanco(.1f), 18f, k.pB > k.pA) { k.alargarPractica(-1) }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp).graphicsLayer { val u = salta.value; val s = 1 + .14f * (1 - u) * (if (u < .2f) u / .2f else 1f); scaleX = s; scaleY = s }.spot("kar-practica-nota").semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
            T(if (n == 1) "1 verso" else "$n versos", 15.5f * min(sk.tk, 1.15f), p.fg, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1)
            T(when { k.vueltas == 0 -> if (k.nota) "Canta, se repite" else "Se repite solo"; k.nota && k.notaVuelta >= 0 -> if (k.mejorVuelta > k.notaVuelta) "${k.notaVuelta}, mejor ${k.mejorVuelta}" else "Vuelta ${k.vueltas}: ${k.notaVuelta}"; else -> "Vuelta ${k.vueltas}" }, 13.5f * min(sk.tk, 1.1f), if (k.vueltas > 0 && k.nota && k.notaVuelta >= 0) p.accent else p.muted, lh = 1.25f, maxLines = 1, num = true)
        }
        BotonRedondo(Dib.SUMA, "Un verso más", "kar-practica-mas", p.fg, 38f, blanco(.1f), 18f, k.pB - k.pA < 6) { k.alargarPractica(1) }
        BotonRedondo(Dib.SIGUE, "El verso siguiente", "kar-practica-despues", p.fg, 40f, Color.Transparent, 21f) { k.moverPractica(1) }
        val v = (k.velocidad * 100).roundToInt(); val lenta = v < 100
        Box(Modifier.height(44.dp).widthIn(min = 62.dp).spot("kar-practica-vel").semantics { contentDescription = if (lenta) "Velocidad, al $v por ciento" else "Velocidad normal"; role = Role.Button }.press(.93f, feel = true) { k.pickVelocidad(when { v > 95 -> .9f; v > 85 -> .8f; v > 75 -> .7f; else -> 1f }) }.clip(CircleShape).background(if (lenta) p.accent.copy(alpha = .22f) else blanco(.1f)).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) { T(if (lenta) "$v %" else "Normal", 14f * min(sk.tk, 1.1f), if (lenta) p.accent else p.fg, weight = FontWeight.SemiBold, maxLines = 1, num = true) }
    }
}
internal val MENOS = Dibujo("M5 12h14")

// ================================================================ la pared, cuando no hay letra que cantar
@Composable
private fun EnLaPared(sk: Skin, pl: Planta, modifier: Modifier, que: String) {
    AnimatedContent(que, modifier, transitionSpec = { (fadeIn(tween(300, if (targetState == "busca") 700 else 120))) togetherWith fadeOut(tween(160)) }, contentAlignment = Alignment.Center, label = "pared") { q ->
        if (q == "entera") Entera(sk, pl)
        else if (q.isNotEmpty()) Box(Modifier.fillMaxSize().padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).spot("kar-$q"), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                val k = Karaoke; val nova = Nova.name()
                when (q) {
                    "modelo" -> {
                        Dicho(sk, "Para quitarle la voz a la canción"); Texto(sk, "$nova necesita su separador de voces. Se descarga una vez (${Voces.MB} MB, mejor con wifi) y luego funciona sin internet.")
                        if (Voces.state == "bajando" || Voces.state == "comprobando") { Avance(sk, Voces.prog); Texto(sk, if (Voces.state == "comprobando") "Comprobando que está entero…" else "Descargando, ${(Voces.prog * 100).roundToInt()} %") }
                        else { if (Voces.err.isNotEmpty()) Texto(sk, Voces.err, sk.pal.bad); Ancho("Descargar", sk, Modifier.widthIn(min = 250.dp).spot("kar-bajar"), principal = true) { Voces.download() } }
                    }
                    "error" -> { Dicho(sk, k.err.ifEmpty { "No he podido preparar esta canción." }); Ancho("Probar otra vez", sk, Modifier.widthIn(min = 250.dp).spot("kar-otra"), principal = true) { Lib.byId(k.id)?.let { k.open(it) } } }
                    "separa" -> { Dicho(sk, "$nova le quita la voz"); Avance(sk, k.paraEmpezar); Texto(sk, "${(k.paraEmpezar * 100).roundToInt()} %. La próxima vez, al momento.") }
                    "calcula" -> Dicho(sk, "$nova está calculando tu nota…")
                    "busca" -> Texto(sk, "Buscando la letra…")
                    "sin" -> { Dicho(sk, "No tengo la letra de esta canción"); Sacar(sk, false) }
                }
            }
        }
    }
}
@Composable
internal fun Dicho(sk: Skin, x: String) = T(x, 21f * sk.tk, sk.pal.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.04f, align = TextAlign.Center)
@Composable
internal fun Texto(sk: Skin, x: String, color: Color = Color(0xFFC4BBD9)) = T(x, 15.5f * sk.tk, color, lh = 1.4f, align = TextAlign.Center, num = true)
@Composable
internal fun Avance(sk: Skin, f: Float) {
    val p = sk.pal; val x = animateFloatAsState(f.coerceIn(0f, 1f), tween(600, easing = LinearEasing), label = "avance")
    Spacer(Modifier.padding(vertical = 4.dp).widthIn(max = 280.dp).fillMaxWidth().height(8.dp).drawBehind { val c = CornerRadius(size.height / 2); drawRoundRect(blanco(.14f), cornerRadius = c); val w = max(size.height, size.width * x.value); drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, w), size = Size(w, size.height), cornerRadius = c) })
}

/** Lo que se desliza se desvanece por donde queda más (y solo por ahí): en [m] dp. */
internal fun Modifier.seDesvanece(sc: ScrollState, m: Float) = graphicsLayer { compositingStrategy = if (sc.canScrollForward || sc.canScrollBackward) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
    drawContent(); val h = m * density
    if (sc.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
    if (sc.canScrollForward) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h), blendMode = BlendMode.DstIn)
}
/** La letra entera, sin tiempos: sube sola al paso de la canción (si la mueves tú, espera un poco). */
@Composable
private fun Entera(sk: Skin, pl: Planta) {
    val k = Karaoke; val sc = rememberScrollState(); val mia by sc.interactionSource.collectIsDraggedAsState(); val tuya = remember { longArrayOf(0L) }; if (mia) tuya[0] = System.currentTimeMillis()
    LaunchedEffect(k.id) { while (true) { delay(900); if (mia || System.currentTimeMillis() - tuya[0] < 6000 || !k.sonando) continue; sc.animateScrollTo((sc.maxValue * (k.pos() / max(1.0, k.dur)).coerceIn(0.0, 1.0)).roundToInt(), tween(900, easing = LinearEasing)) } }
    Column(Modifier.fillMaxSize().spot("kar-letra").seDesvanece(sc, 26f).verticalScroll(sc).padding(horizontal = 24.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Texto(sk, "Letra sin tiempos: sube sola, a ojo."); Spacer(Modifier.height(10.dp)); Sacar(sk, true); Spacer(Modifier.height(18.dp))
        T(k.plain, (if (pl.ancha) 25f else 21f) * sk.tk, sk.pal.fg, weight = FontWeight.Bold, lh = 1.5f, align = TextAlign.Center)
    }
}

/** «Sacar la letra escuchando»: el botón, la descarga del oído de Nova (una vez) y cómo va. [corto]: encima de una letra sin tiempos. */
@Composable
private fun Sacar(sk: Skin, corto: Boolean) {
    val l = LetraNova; @Suppress("UNUSED_VARIABLE") val v = l.ver; val nova = Nova.name(); LaunchedEffect(Unit) { l.ensure() }; val est = if (l.para == Karaoke.id) l.estado else ""
    Column(Modifier.fillMaxWidth().spot("kar-sacar"), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        when {
            est == "escuchando" -> { Avance(sk, l.prog); Texto(sk, "$nova está escuchando la letra, ${(l.prog * 100).roundToInt()} %. Mientras, puedes cantar.") }
            est == "esperando" && l.modelo != "lista" && l.errModelo.isEmpty() -> { Avance(sk, l.bajado); Texto(sk, if (l.modelo == "comprobando") "Comprobando que está entero…" else "Descargando el oído de $nova, ${(l.bajado * 100).roundToInt()} % de ${l.MB} MB. Solo la primera vez."); Ancho("Cancelar", sk, Modifier.widthIn(min = 130.dp), alto = 44f) { l.cancelar() } }
            est == "esperando" && l.modelo == "lista" -> Texto(sk, "La saco en cuanto acabe de quitarle la voz, ${(Karaoke.prog * 100).roundToInt()} %.")
            else -> {
                if (est == "nada") Texto(sk, "No he entendido la letra: puede que casi no tenga voz.") else if (est == "error") Texto(sk, "No he podido sacar la letra. Prueba otra vez.", sk.pal.bad)
                if (l.errModelo.isNotEmpty()) Texto(sk, l.errModelo, sk.pal.bad)
                Box(Modifier.spot("kar-sacar-btn")) { Ancho(if (corto) "Sacarla con tiempos" else "Sacar la letra escuchando", sk, Modifier.widthIn(min = if (corto) 190.dp else 250.dp), principal = !corto, alto = if (corto) 46f else 54f) { Karaoke.sacaLetra() } }
                if (!corto) Texto(sk, "$nova escucha su voz y escribe la letra. Luego la puedes corregir." + if (l.modelo == "lista") "" else " La primera vez descarga su oído (${l.MB} MB, mejor con wifi).")
            }
        }
    }
}

// ================================================================ el final
/** Al acabar: tu nota que sube contando, tus estrellas, lo que has hecho bien y tu mejor momento. */
@Composable
private fun Final(f: Funcion, sk: Skin, pl: Planta, arriba: Float) {
    val k = Karaoke; val p = sk.pal; val r = if (k.nota) k.resultado else null; val lv = Mov.nivel(); val tk = min(sk.tk, 1.2f); val fiesta = if (Canta.suya) Canta.fiesta else Fiesta()
    // (los segundos desde que sale: todo entra uno detrás de otro)
    val t = remember(r) { Animatable(if (lv == 0) 9f else 0f) }; LaunchedEffect(t) { if (lv > 0) t.animateTo(3f, tween(3000, easing = LinearEasing)) }
    fun Modifier.entra(i: Int) = graphicsLayer { val u = CURVA.transform(((t.value - i * .12f) / .5f).coerceIn(0f, 1f)); alpha = u; translationY = (1 - u) * 26 * density }
    val nota = r?.nota ?: -1
    val cifra: @Composable () -> Unit = {
        if (r != null && nota >= 0) {
            val n by remember(r) { derivedStateOf { val u = 1 - ((t.value - .15f) / 1f).coerceIn(0f, 1f); (nota * (1 - u * u * u)).roundToInt() } }; val tam = min(if (pl.ancha) (pl.H * .36f).coerceIn(84f, 190f) else (pl.H * .28f - 92).coerceIn(76f, 132f), (if (pl.ancha) (pl.an - 60) * IZQ else pl.an - 40) / ANCHAS[(nota.toString().length - 1).coerceIn(0, 2)])
            T("$n", tam, p.fg, Modifier.entra(0).spot("kar-nota-numero").semantics { contentDescription = "$nota puntos" }.padding(top = (tam * .04f).dp, end = (tam * .06f).dp), family = sk.display, weight = sk.displayWeight, lh = 1f, ls = -.07f, maxLines = 1, brush = remember(p.fg, p.accent, p.accent2) { Degradado(160f, .15f to p.fg, .6f to p.accent, 1f to p.accent2) }, num = true)
            Estrellas(sk, Cancionero.estrellas(nota)) { t.value }
            T(Cancionero.alAcabar(nota, k.record, k.antes, fiesta), 21f * tk, p.fg, Modifier.entra(2), family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.04f, align = TextAlign.Center)
        } else if (r != null) { T("No te he oído cantar", 25f * tk, p.fg, Modifier.entra(0).padding(top = (pl.H * .05f).dp), family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.04f, align = TextAlign.Center); T("Acércate al móvil y canta con la letra: con auriculares te oigo mucho mejor.", 15.5f * tk, p.muted, Modifier.entra(1).padding(top = 8.dp).widthIn(max = 320.dp), lh = 1.4f, align = TextAlign.Center) }
        else { T("¡Bravo!", 34f * tk, p.fg, Modifier.entra(0).padding(top = (pl.H * (if (pl.ancha) .04f else .1f)).dp), family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.05f, brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .1f to p.fg, .6f to p.accent, 1f to p.accent2) }); T("Enciende «Con nota» y te digo qué tal lo haces.", 15.5f * tk, p.muted, Modifier.entra(1).padding(top = 6.dp).widthIn(max = 300.dp), lh = 1.4f, align = TextAlign.Center) }
    }
    val datos: @Composable () -> Unit = {
        if (r != null && nota >= 0) Row(Modifier.entra(3).fillMaxWidth().padding(top = 12.dp, bottom = 4.dp).spot("kar-nota-datos")) { Dato(sk, "${(r.afinacion * 100).roundToInt()} %", "afinación"); Dato(sk, "${(r.ritmo * 100).roundToInt()} %", "a tiempo"); Dato(sk, "${r.racha}", "seguidas") }
        MejorMomento(f, sk, Modifier.entra(4).padding(top = 8.dp))
        val peor = k.peorMomento; val practica: @Composable (Modifier) -> Unit = { m -> if (peor != null && k.letra == "sync") Ancho("Practicar lo que más costó", sk, m.spot("kar-practicar-peor"), alto = 44f, fondo = blanco(.1f)) { k.practicar(peor.first) } }
        val todo: @Composable () -> Unit = { Ancho("Ver todo", sk, Modifier.spot("kar-ver-todo"), alto = 44f, fondo = blanco(.1f)) { k.detalles = true } }
        // (tumbado no caben los dos juntos: uno encima del otro)
        if (nota >= 0) { if (pl.ancha) Column(Modifier.entra(5).padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { practica(Modifier); todo() } else Row(Modifier.entra(5).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { practica(Modifier.weight(1f, fill = false)); todo() } }
    }
    val alto = if (pl.ancha) pl.H - 54 - 82 else pl.cabeza1 - 10
    Box(Modifier.offset((pl.x0 + 20).dp, (arriba + 54).dp).size((pl.an - 40).dp, alto.dp).spot("kar-nota-final")) {
        if (pl.ancha) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(IZQ).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { cifra() }; val sc = rememberScrollState(); Column(Modifier.weight(1 - IZQ).seDesvanece(sc, 20f).verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) { datos() }
        } else { val sc = rememberScrollState(); Column(Modifier.fillMaxWidth().seDesvanece(sc, 24f).verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) { cifra(); datos() } }
    }
    // qué toca ahora
    Row(Modifier.offset((pl.x0 + 20).dp, (arriba + pl.H - 72).dp).width((pl.an - 40).dp).graphicsLayer { val u = CURVA.transform(((t.value - .35f) / .45f).coerceIn(0f, 1f)); alpha = u; translationY = (1 - u) * 30 * density }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val otro = Color(0xEB201832); val une = Modifier.weight(1f); val mas = Modifier.weight(1.35f)
        if (fiesta.en) { Ancho("Marcador", sk, une.spot("kar-marcador"), fondo = otro) { Canta.cierra(); Canta.alMarcador++ }; Ancho("Siguiente: ${fiesta.sigue().quien?.n ?: "Tú"}", sk, mas.spot("kar-siguiente"), principal = true) { Canta.cierra(); Canta.mueve(1) } }
        else { Ancho("Otra vez", sk, une.spot("kar-otra-vez"), fondo = otro) { k.playPause() }; if (Canta.suya) Ancho("Siguiente canción", sk, mas.spot("kar-siguiente"), principal = true) { Canta.cierra(); Canta.mueve(1) } else Ancho("Listo", sk, une.spot("kar-listo"), principal = true) { Canta.cierra() } }
    }
}
@Composable
private fun RowScope.Dato(sk: Skin, n: String, x: String) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
    T(n, 19f * min(sk.tk, 1.2f), sk.pal.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.03f, maxLines = 1, num = true); T(x, 14f * min(sk.tk, 1.2f), sk.pal.muted, lh = 1.3f, maxLines = 1)
}
/** Las cinco estrellas: las tuyas saltan una a una cuando la nota acaba de contar. */
@Composable
private fun Estrellas(sk: Skin, n: Int, t: () -> Float) = Row(Modifier.padding(top = 4.dp, bottom = 8.dp).semantics { contentDescription = if (n == 1) "Una estrella" else "$n estrellas de cinco" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for (i in 0 until 5) Box(Modifier.size(30.dp)) {
        Ico(Dib.ESTRELLA.linea, 30f, blanco(.18f), fill = true)
        if (i < n) Ico(Dib.ESTRELLA.linea, 30f, Color(0xFFFFD45E), Modifier.graphicsLayer { val u = ((t() - 1.1f - i * .13f) / .5f).coerceIn(0f, 1f); val e = SALTA.transform(u); alpha = min(1f, u * 5); scaleX = e; scaleY = e; rotationZ = -70 * (1 - e) }, fill = true)
    }
}
private val SALTA = CubicBezierEasing(.2f, 1.6f, .4f, 1f)
/** Tumbado, lo que se lleva la nota (a la izquierda), y lo anchas que son una, dos y tres cifras (en veces su tamaño). */
private const val IZQ = .44f
private val ANCHAS = floatArrayOf(.9f, 1.72f, 2.35f)

/** Tu mejor momento (o, sin nota, tu grabación), con su botón para escucharlo si te has grabado. */
@Composable
private fun MejorMomento(f: Funcion, sk: Skin, modifier: Modifier) {
    val k = Karaoke; val a = Actuacion; val p = sk.pal; val tk = min(sk.tk, 1.2f); @Suppress("UNUSED_VARIABLE") val v = a.ver; val m = if (k.nota) k.mejorMomento else null; val hay = a.estado != "" && a.estado != "grabando"
    if (m == null && !hay) return
    val verso = m?.let { k.lines.getOrNull(it.first)?.text?.trim() } ?: ""
    val arriba = when (a.estado) { "corta" -> "Casi no te he oído: esta no se ha grabado"; "error" -> "No he podido guardar tu grabación"; "mezclando" -> "Juntando tu voz con la música…"; else -> if (m != null) "Tu mejor momento" else "Tu grabación" }
    val abajo = if (verso.isNotEmpty()) "«$verso»" else if (a.estado == "guardada") "Está en «Tus grabaciones»" else Lib.byId(k.id)?.title ?: ""
    fun toca() { when { a.estado == "guardada" -> if (m != null && verso.isNotEmpty()) k.escuchaMomento() else a.escucha(); a.estado == "mezclando" -> Nativo.toast("Ya casi está: en un momento la escuchas"); hay -> {}; else -> Nativo.toast("Con «Grabarme» encendido, aquí te oyes") } }
    Row(modifier.heightIn(min = 56.dp).spot("kar-mejor-momento").semantics(mergeDescendants = true) { role = Role.Button }.press(.97f, feel = true, onClick = { toca() }).clip(sk.r(28f)).background(blanco(.1f)).padding(start = 8.dp, end = 22.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        val hecho = animateFloatAsState(if (a.estado == "mezclando") max(.03f, a.prog) else 0f, tween(400, easing = LinearEasing), label = "mezcla")
        Box(Modifier.size(40.dp).drawBehind {
            // (el aro: lo que lleva de prepararse o, sonando, lo que llevas oído)
            val u = if (a.oyendo) { f.e.cuadro.longValue; a.lleva() } else hecho.value; val on = a.estado == "guardada" || a.estado == ""
            if (on && !a.oyendo) drawCircle(p.accent) else { val g = 3 * density; drawCircle(blanco(.14f), size.minDimension / 2 - g / 2, style = Stroke(g)); drawArc(p.accent, -90f, 360 * u, false, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), style = Stroke(g, cap = StrokeCap.Round)) }
        }, contentAlignment = Alignment.Center) { if (a.estado == "corta" || a.estado == "error") Dibuja(Dib.QUITA, 17f, p.fg) else if (a.estado != "mezclando") PlayPausa(a.oyendo, 18f, if (a.oyendo) p.fg else p.onAccent) }
        Column(Modifier.weight(1f, fill = false)) { T(arriba, 14f * tk, p.muted, weight = FontWeight.Medium, lh = 1.25f, maxLines = 1); T(abajo, 16f * tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = if (sk.tk <= 1.05f) 2 else 1) }
    }
}
