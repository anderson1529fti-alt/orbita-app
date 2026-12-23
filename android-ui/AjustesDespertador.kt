package __PACKAGE__

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 9.0 · Ajustes › Despertador: la hora se gira con el dedo, y debajo, con qué te despierta. */
internal val PANES_DESPERTADOR = listOf(PanAj("hora") { PanHora(it) }, PanAj("suena") { PanSuena(it) })

internal object DespertadorAj {
    /** Enciende o apaga el despertador, y dice cuándo va a sonar. */
    fun enciende(on: Boolean) { cambia(false) { it.on = on }; if (on) Nativo.toast("Despertador: ${Alarma.whenText(Alarma.nextNow())}", 3200) }
    /** [callado]: un cambio pequeño, que no pide permisos. */
    fun cambia(callado: Boolean, f: (Alarma.Cfg) -> Unit) { val c = Alarma.cfg(); f(c); Alarma.save(c, callado) }
    /** «Suena mañana, dentro de 10 h 58 min». */
    fun cuando(c: Alarma.Cfg, ahora: Long): String {
        val t = Alarma.next(c, ahora); if (t <= 0) return "Apagado"
        val d = Calendar.getInstance(); d.timeInMillis = t; val dias = (Recap.dayIdx(t) - Recap.dayIdx(ahora)).toInt(); val min = Math.round((t - ahora) / 60000.0).toInt(); val h = min / 60
        val dia = if (dias <= 0) "hoy" else if (dias == 1) "mañana" else "el ${Momento.DAYS[d.get(Calendar.DAY_OF_WEEK) - 1]}"
        val falta = if (h >= 48) "${h / 24} días" else if (h >= 24) "1 día y ${h - 24} h" else (if (h > 0) "$h h " else "") + "${min % 60} min"
        return "Suena $dia, dentro de $falta" + (if (c.days.isEmpty()) ". Solo una vez" else "")
    }
}

// ================================================================ la hora
@Composable
private fun PanHora(sk: Skin) {
    val v = Alarma.ver; val c = remember(v, Ver.n) { Alarma.cfg() }
    Recuadro("hora", "Hora", sk, derecha = { Palanca(c.on, sk, "Despertador", ancla = "hora.on") { DespertadorAj.enciende(!c.on) } }) { _ -> Ver.mira()
        // (mientras giran, lo que falta va con ellas; se guarda al pararse)
        var h by remember(c.h) { mutableIntStateOf(c.h) }; var m by remember(c.m) { mutableIntStateOf(c.m) }; var gira by remember { mutableStateOf(false) }
        var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(v) { while (true) { withFrameNanos { ahora = System.currentTimeMillis() }; delay(60_050 - ahora % 60_000) } }
        fun guarda() { gira = false; DespertadorAj.cambia(false) { it.h = h; it.m = m; it.on = true } }
        val ro = LocalEsquina.current; val t = 46 * sk.tk
        Box(Modifier.fillMaxWidth().height(186.dp).ancla("hora.ruedas").drawBehind { val y = 62.dp.toPx(); val x = 8.dp.toPx(); drawRoundRect(ink(.07f), Offset(x, y), Size(size.width - 2 * x, size.height - 2 * y), CornerRadius(20 * ro() * density)) }, contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Rueda(c.h, 24, false, "Hora", t, sk, { h = it; gira = true }) { h = it; guarda() }
                T(":", t, sk.pal.fg, Modifier.padding(bottom = (4 * sk.tk).dp), family = Display, weight = FontWeight.Black, lh = 1f)
                Rueda(c.m, 60, true, "Minutos", t, sk, { m = it; gira = true }) { m = it; guarda() }
            }
        }
        val vivo = Alarma.cfg().also { it.h = h; it.m = m; if (gira) it.on = true }
        Parrafo(DespertadorAj.cuando(vivo, ahora), sk, Modifier.padding(top = 6.dp), centro = true)
        val justo = LocalEstrecho.current
        Row(Modifier.padding(top = 14.dp).sangra(if (justo) 12.dp else 6.dp).ancla("hora.dias"), Arrangement.spacedBy(if (justo) 3.dp else 4.dp)) {
            for ((d, l, nombre) in Alarma.DAYS) Dia(l, nombre, d in c.days, sk, Modifier.weight(1f)) { DespertadorAj.cambia(false) { if (d in it.days) it.days.remove(d) else it.days.add(d); it.on = true } }
        }
        LoQueFalta(sk, c, v)
    }
}
@Composable
private fun Dia(l: String, nombre: String, on: Boolean, sk: Skin, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal; val x = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(Mov.nivel(), 220), easing = CURVA), label = "dia")
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (LocalEstrecho.current) 43.dp else 44.dp).semantics { contentDescription = nombre; role = Role.Switch; stateDescription = if (on) "Encendido" else "Apagado" }.press(.88f, feel = true, onClick = toca).drawBehind {
            val v = x.value; val g = 1.5.dp.toPx(); if (v < 1f) drawCircle(ink(.14f), size.minDimension / 2 - g / 2, style = Stroke(g), alpha = 1 - v); if (v > 0f) drawCircle(cssLinear(120f, size, 0f to p.accent, 1f to p.accent2), size.minDimension / 2 * (.7f + .3f * v), alpha = v)
        }, contentAlignment = Alignment.Center) { T(l, 15f * sk.tk, lerp(p.muted, p.onAccent, x.value), weight = FontWeight.Bold, lh = 1f, maxLines = 1) }
    }
}

/** Lo que le falta para sonar a su hora y verse con el móvil bloqueado. */
@Composable
private fun LoQueFalta(sk: Skin, c: Alarma.Cfg, v: Int) {
    val st = remember(v, Ver.n) { Alarma.st() }; val hay = c.on && st != null
    Column {
        Pliega(hay && st?.notif == false) { Ojo("Sin los avisos de Órbita, el despertador no se ve con el móvil bloqueado.", "Activarlos", sk) { PermisosAj.pideAvisos() } }
        Pliega(hay && st?.exact == false) { Ojo("Android no le deja poner alarmas a su hora exacta: podría sonar unos minutos tarde.", "Permitir", sk) { Alarma.openSettings("exact") } }
        Pliega(hay && st?.fullScreen == false) { Ojo("Con el móvil bloqueado solo verías un aviso, no el despertador entero.", "Permitir", sk) { Alarma.openSettings("fullscreen") } }
    }
}
internal val AMBAR: Color get() = if (claro) Color(0xFFB26A00) else Color(0xFFFFC35C)
@Composable
internal fun Ojo(texto: String, boton: String, sk: Skin, toca: () -> Unit) {
    val ro = LocalEsquina.current
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).drawBehind { val r = CornerRadius(18 * ro() * density); val g = 1.5.dp.toPx(); drawRoundRect(AMBAR.copy(alpha = .1f), cornerRadius = r); drawRoundRect(AMBAR.copy(alpha = .6f), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), r, Stroke(g)) }
        .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        T(texto, 14f * sk.tk, sk.pal.fg, Modifier.weight(1f), lh = 1.35f); BotonAj(boton, sk, justo = true, toca = toca)
    }
}

// ================================================================ una rueda de números
/** Lo que se gira: por dónde va (en renglones, sin tope: da la vuelta) y lo que la lleva cuando se suelta. */
private class Giro9(v: Int) { val pos = mutableFloatStateOf(v.toFloat()); var va: Job? = null; var destino = v; var pendiente = false; var antes = v }
/** Se gira con el dedo, sigue sola lo que lleve de impulso y se para siempre en un número; tocar el de arriba o el de abajo lo trae al centro. */
@Composable
private fun Rueda(valor: Int, cuantos: Int, dosCifras: Boolean, dice: String, tam: Float, sk: Skin, cambia: (Int) -> Unit, fija: (Int) -> Unit) {
    val p = sk.pal; val g = remember { Giro9(valor) }; val cs = rememberCoroutineScope(); val fila = 62 * LocalDensity.current.density; val alCambiar by rememberUpdatedState(cambia); val alFijar by rememberUpdatedState(fija)
    fun real(x: Int) = Math.floorMod(x, cuantos)
    fun mueve(y: Float) { g.pos.floatValue = y; val i = y.roundToInt(); if (i != g.antes) { g.antes = i; g.pendiente = true; Toque.tick(); alCambiar(real(i)) } }
    fun para() { val i = g.pos.floatValue.roundToInt(); g.destino = i; g.pos.floatValue = i.toFloat(); if (g.pendiente) { g.pendiente = false; alFijar(real(i)) } }
    fun ve(a: Int, impulso: Float = 0f) { g.destino = a; g.va?.cancel(); g.va = cs.launch { if (Mov.nivel() == 0) mueve(a.toFloat()) else animate(g.pos.floatValue, a.toFloat(), impulso, spring(dampingRatio = 1f, stiffness = 130f, visibilityThreshold = .002f)) { y, _ -> mueve(y) }; para() } }
    // (si se cierra antes de que se pare, se queda en el número al que iba; si la hora cambia por otro lado —se la has pedido a Nova—, gira hasta ella)
    DisposableEffect(Unit) { onDispose { if (g.pendiente) { g.pendiente = false; alFijar(real(g.destino)) } } }
    LaunchedEffect(valor) { val aqui = g.destino; if (real(aqui) != valor && !g.pendiente) { var d = valor - real(aqui); if (d > cuantos / 2) d -= cuantos; if (d < -cuantos / 2) d += cuantos; g.antes = aqui + d; ve(aqui + d) } }
    val tm = rememberTextMeasurer(0); val st = style(tam, p.fg, Display, FontWeight.Black, 1f, -.05f); val hechos = remember(st, cuantos) { arrayOfNulls<TextLayoutResult>(cuantos) }; val gasta = remember { exponentialDecay<Float>(frictionMultiplier = 1.7f) }
    val arrastra = rememberDraggableState { d -> mueve(g.pos.floatValue - d / fila) }
    Spacer(Modifier.size(118.dp, 186.dp).semantics {
        val i = real(g.antes); contentDescription = dice; stateDescription = i.toString(); progressBarRangeInfo = ProgressBarRangeInfo(i.toFloat(), 0f..(cuantos - 1).toFloat(), cuantos - 2); setProgress { x -> ve(g.antes - i + x.roundToInt().coerceIn(0, cuantos - 1)); true }
    }.draggable(arrastra, Orientation.Vertical, startDragImmediately = g.va?.isActive == true, onDragStarted = { g.va?.cancel() }, onDragStopped = { v -> val y = g.pos.floatValue; ve(gasta.calculateTargetValue(y, -v / fila).roundToInt(), -v / fila) })
        .pointerInput(Unit) { detectTapGestures { o -> val d = floor(o.y / fila).toInt() - 1; if (d != 0) ve(g.pos.floatValue.roundToInt() + d) } }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            // fuera del centro, más apagados cuanto más lejos
            val nada = Color.Transparent; val poco = Color.Black.copy(alpha = .35f); val vela = Brush.verticalGradient(0f to nada, .33f to poco, .345f to Color.Black, .655f to Color.Black, .67f to poco, 1f to nada)
            onDrawBehind {
                val y = g.pos.floatValue; val i = y.roundToInt(); val medio = size.height / 2
                for (k in i - 2..i + 2) { val n = real(k); val l = hechos[n] ?: tm.measure(if (dosCifras) Alarma.pad2(n) else n.toString(), st, softWrap = false, maxLines = 1).also { hechos[n] = it }; drawText(l, topLeft = Offset((size.width - l.size.width) / 2, medio + (k - y) * fila - l.size.height / 2)) }
                drawRect(vela, blendMode = BlendMode.DstIn)
            }
        })
}

// ================================================================ con qué te despierta
@Composable
private fun PanSuena(sk: Skin) {
    val v = Alarma.ver; val c = remember(v, Ver.n) { Alarma.cfg() }; val listas = remember(v, Ver.n) { Lib.playlists.filter { (Json.list(it["trackIds"]) ?: emptyList()).isNotEmpty() }.map { Json.s(it["id"]) to Json.s(it["name"]) } }
    Recuadro("suena", "Con qué te despierta", sk) { _ -> Ver.mira()
        val lista = c.music.startsWith("list:"); var vol by remember(c.vol) { mutableFloatStateOf(c.vol.toFloat()) }
        Fichas(AjustesMapa.SUENA.filter { it.first != "list" || listas.isNotEmpty() }, if (lista) "list" else c.music, sk, "Música para despertarte", ancla = "suena.musica") { q -> DespertadorAj.cambia(true) { it.music = if (q == "list") (if (lista) c.music else "list:" + listas[0].first) else q } }
        Pliega(lista && listas.isNotEmpty()) { Column { Rotulo("Qué lista", sk); Fichas(listas, c.music.removePrefix("list:"), sk, "Qué lista", lado = true) { q -> DespertadorAj.cambia(true) { it.music = "list:$q" } } } }
        Barra("Volumen mínimo", "${vol.roundToInt()} %", vol, 20f, 100f, 5f, sk, ancla = "suena.minimo", suelta = { x -> DespertadorAj.cambia(true) { it.vol = x.roundToInt() } }) { vol = it }
        Tecla("${Nova.name()} te da los buenos días", c.talk, sk, Modifier.padding(top = 16.dp), "Te dice la hora y el tiempo que hace.", ancla = "suena.saludo") { DespertadorAj.cambia(true) { it.talk = !it.talk } }
        Rotulo("Posponer", sk)
        Tira(AjustesMapa.POSPONE, c.snooze.toString(), sk, "Posponer", ancla = "suena.pospone") { q -> DespertadorAj.cambia(true) { it.snooze = q.toInt() } }
        BotonAj("Probar ahora", sk, Modifier.fillMaxWidth().padding(top = 16.dp), principal = true, ancla = "suena.prueba") { Alarma.wake(System.currentTimeMillis(), "alarm", true) }
        Parrafo("Si no puede poner tu música, suena la alarma del móvil.", sk, Modifier.padding(top = 12.dp), centro = true)
    }
}
