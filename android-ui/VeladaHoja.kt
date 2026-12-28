package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 beta 6 · «Dibuja tu noche»: el cielo con la curva ([CieloDibujo]), unas formas ya hechas para empezar por ellas, cuánto dura, y las canciones que la
 * siguen, cada una a su hora y colgada de la misma curva, que baja por la lista. Mientras suena se puede volver a dibujar lo que queda.
 */
@Composable
internal fun VeladaHoja(sk: Skin) {
    val v = Velada; remember { v.entra(); 0 }
    val p = sk.pal; val lv = remember { Mov.nivel() }; val ls = rememberLazyListState(); val estreno = remember { booleanArrayOf(lv > 0) }
    LaunchedEffect(Unit) { while (true) { reposa(20_000); v.enHora() } }
    val l = v.puestas; val pocas = v.hay in 0..3; val rato = v.rato(); val titulo = if (v.viva) "Tu $rato" else "Dibuja tu $rato"
    val primera = if (v.viva) max(0, v.sonadas - 1) else 0; val alto = (UiState.hostLleno * .3f).coerceIn(188f, 252f)
    // (las filas de la primera tanda entran una detrás de otra; las que asoman luego al bajar, ya puestas)
    val llega = remember { longArrayOf(0L) }; if (l.isNotEmpty() && llega[0] == 0L) llega[0] = System.nanoTime()
    Hoja(Velada.VENTANA, sk, titulo, if (pocas) null else ({ PieNoche(sk) }), null) {
        if (pocas) {
            Titular(titulo, sk, Modifier.padding(horizontal = 20.dp))
            Vacio9("Te faltan canciones", "Para dibujar tu $rato me hacen falta al menos cuatro. Trae alguna y la hacemos.", sk, Modifier.padding(bottom = (Bar.inset.toFloat() + 12f).dp), Dib.LUNA) { BotonAj("Traer música", sk, Modifier.padding(top = 16.dp).spot("noche-traer"), principal = true, dib = Dib.SUMA) { Hojas.fuera(Velada.VENTANA); Ventanas.open("traer") } }
            return@Hoja
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, false), ls, PaddingValues(bottom = 8.dp)) {
            item("#dibujo") {
                Column(Modifier.fillMaxWidth()) {
                    Titular(titulo, sk, Modifier.padding(horizontal = 20.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) { LineaViva(sk, if (v.viva) "Lo que queda se puede volver a dibujar." else "Traza con el dedo cómo la quieres: arriba, a tope; abajo, tranquila. Yo pongo las canciones.", lv) }
                    CieloDibujo(sk, lv, alto, estreno, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp))
                    Formas9(sk)
                    val ds = v.duraciones(); Fichitas(ds.map { it.toInt().toString() to Discoteca.dura(it) }, v.seg.toInt().toString(), sk, "noche-dura", Modifier.padding(top = 10.dp).heightIn(min = 44.dp)) { k -> ds.firstOrNull { it.toInt().toString() == k }?.let { v.dura(it) } }
                }
            }
            item("#cuantas") {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        val quedan = l.size - primera; val hasta = if (l.isEmpty()) "" else v.hasta()
                        AnimatedContent(if (l.isEmpty()) "Buscando canciones…" to "" else "Hasta $hasta" to Discoteca.canciones(quedan), Modifier.weight(1f), transitionSpec = { (fadeIn(tween(Mov.ms(lv, 220), 60)) + slideInVertically(tween(Mov.ms(lv, 300), easing = CURVA)) { it / 3 }) togetherWith (fadeOut(tween(Mov.ms(lv, 120))) + slideOutVertically(tween(Mov.ms(lv, 200))) { -it / 3 }) using SizeTransform(false) }, label = "cuantas") {
                            Column { T(it.first, 18f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.02f, num = true); if (it.second.isNotEmpty()) T(it.second, 14.5f * sk.tk, p.muted, Modifier.padding(top = 1.dp), lh = 1.35f) }
                        }
                        if (l.isNotEmpty()) Pildora(sk, "Otras", "Otras canciones para la misma curva", Dib.OTRAS, "noche-otras") { v.otras() }
                    }
                    if (v.sinOir >= 3 && v.sinOir * 6 > v.hay) T("Aún no he escuchado ${v.sinOir} de tus canciones y no sé lo movidas que son. Lo haré cuando el móvil esté cargando.", 14f * sk.tk, p.muted, Modifier.padding(top = 4.dp), lh = 1.4f)
                }
            }
            items(l.size - primera, { "f:${it + primera}" }, { "fila" }) { k -> val i = k + primera; val q = l.getOrNull(i); if (q != null) CancionNoche(sk, lv, i, k, v.viva && i == v.sonadas - 1, l.getOrNull(i - 1).takeIf { k > 0 }, q, l.getOrNull(i + 1), System.nanoTime() - llega[0] < 700_000_000L) }
        }
    }
}

/** Las formas ya hechas, y la última que dibujaste. */
@Composable
private fun Formas9(sk: Skin) {
    val v = Velada; val p = sk.pal; val lv = Mov.nivel(); val va = v.forma; val mia = remember(va, v.puestas) { v.mia() }
    val fs = remember(mia) { Senda.FORMAS.map { Triple(it.id, it.nombre, it.curva) } + listOfNotNull(mia?.let { Triple(Velada.MIA, "La tuya", it) }) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        val cada = maxWidth.value / fs.size - 5f; val pide = 13.5f * min(sk.tk, 1.25f); var tam = pide; for (f in fs) tam = min(tam, tamQueCabe(f.second, style(40f, p.fg, Body, FontWeight.Bold, 1.3f), cada, pide))
        Row(Modifier.fillMaxWidth()) { for (f in fs) key(f.first) {
            val on = va == f.first; val x = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else 220), label = f.first)
            Column(Modifier.weight(1f).spot("noche-forma-${f.first}").semantics { contentDescription = f.second; role = Role.RadioButton; selected = on }.press(.93f, feel = true) { v.elige(f.first) }.clip(RoundedCornerShape((16 * sk.round).dp)).background(ink(.09f * x.value)).padding(vertical = 9.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                Garabato(f.third, Modifier.size(44.dp, 25.dp).graphicsLayer { val a = if (p.light) .85f else .62f; alpha = a + (1 - a) * x.value }, p.light)
                T(f.second, tam, if (on) p.fg else p.muted, weight = if (on) FontWeight.Bold else FontWeight.Medium, lh = 1.3f, maxLines = 1)
            }
        } }
    }
}

/**
 * Una canción de la noche: su hora, el trozo de curva que le toca (que sigue en la de arriba y en la de abajo) y ella. Tocarla la cambia por otra que vaya
 * bien en ese sitio; la que suena, pausa y sigue. [k]: la que hace en lo que se ve.
 */
@Composable
private fun LazyItemScope.CancionNoche(sk: Skin, lv: Int, i: Int, k: Int, esta: Boolean, antes: Senda.Puesta?, q: Senda.Puesta, luego: Senda.Puesta?, nueva: Boolean) {
    val v = Velada; val p = sk.pal; val hora = v.cuando(q); val tuyas = UiState.tracks; val titulo = remember(q.id, tuyas) { Lib.byId(q.id)?.title ?: "" }
    val e = animateFloatAsState(q.quiere.toFloat(), tween(Mov.ms(lv, 440), easing = CURVA), label = "altura"); val de = animateFloatAsState((((antes ?: q).quiere + q.quiere) / 2).toFloat(), tween(Mov.ms(lv, 440), easing = CURVA), label = "de"); val a = animateFloatAsState((((luego ?: q).quiere + q.quiere) / 2).toFloat(), tween(Mov.ms(lv, 440), easing = CURVA), label = "a")
    val gira = remember { Animatable(0f) }; val era = remember { arrayOf(q.id) }; LaunchedEffect(q.id) { if (era[0] != q.id) { era[0] = q.id; if (lv > 0) { gira.snapTo(0f); gira.animateTo(360f, tween(Mov.ms(lv, 520), easing = CURVA)); gira.snapTo(0f) } } }
    val mueve = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 180)), if (lv == 1) null else tween(Mov.ms(lv, 260), easing = CURVA), tween(Mov.ms(lv, 140)))
    Row(mueve.brota(min(k, 9), nueva).fillMaxWidth().height(64.dp).spot("noche-$i").semantics(true) { role = Role.Button; contentDescription = "$hora, $titulo. " + if (esta) "Suena ahora" else "Tocar para cambiarla" }.press(.985f, feel = true) { if (esta) v.escucha() else v.cambia(i) }.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        T(hora, 13.5f * sk.tk, if (esta) p.fg else p.muted, Modifier.width((40 * min(sk.tk, 1.3f)).dp), weight = if (esta) FontWeight.Bold else FontWeight.Medium, num = true, maxLines = 1)
        val hueco = p.panelSolid
        Canvas(Modifier.width(34.dp).fillMaxHeight()) {
            val d = density; val h = size.height; fun x(y: Float) = 7 * d + y * (size.width - 14 * d)
            val x0 = x(de.value); val x1 = x(e.value); val x2 = x(a.value); fun c(y: Float) = Color(-0x1000000 or Senda.tinta(y))
            val t = Path(); if (antes != null) { t.moveTo(x0, 0f); t.cubicTo(x0, h * .25f, x1, h * .25f, x1, h / 2) } else t.moveTo(x1, h / 2)
            if (luego != null) t.cubicTo(x1, h * .75f, x2, h * .75f, x2, h) else t.lineTo(x1, h / 2 + .1f)
            drawPath(t, Brush.verticalGradient(0f to c(de.value), .5f to c(e.value), 1f to c(a.value)), style = Stroke(3 * d, cap = StrokeCap.Butt))
            drawCircle(c(e.value), (if (esta) 7f else 5f) * d, Offset(x1, h / 2)); drawCircle(if (esta) Color.White else hueco, (if (esta) 3.4f else 2.2f) * d, Offset(x1, h / 2))
        }
        AnimatedContent(q.id, Modifier.weight(1f).padding(start = 4.dp), transitionSpec = {
            val s = Mov.ms(lv, 320); val z = if (lv == 0) 0 else min(k, 8) * 30
            if (lv < 2) fadeIn(tween(s)) togetherWith fadeOut(tween(s)) else (fadeIn(tween(s, z)) + slideInVertically(tween(s, z, easing = CURVA)) { it / 2 }) togetherWith (fadeOut(tween(s / 2, z)) + slideOutVertically(tween(s, z, easing = CURVA)) { -it / 2 }) using SizeTransform(false)
        }, label = "cancion") { id ->
            val t = remember(id, tuyas) { Lib.byId(id) }; val c = remember(id, tuyas) { Inicio.cover(t) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape((11 * sk.round).dp))) {
                    HCover(c, sk, Modifier.fillMaxSize(), 19f, 48)
                    if (esta) Box(Modifier.fillMaxSize().background(Color(0x85000000)), Alignment.Center) { Sonando(Color.White, Bar.playing, Modifier.size(22.dp, 18.dp)) }
                }
                Column(Modifier.weight(1f)) {
                    T(t?.title ?: "", 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1)
                    T(t?.artist ?: "", 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
                }
            }
        }
        if (!esta) Box(Modifier.size(44.dp), Alignment.Center) { Dibuja(Dib.OTRAS, 19f, p.muted, Modifier.graphicsLayer { rotationZ = gira.value; alpha = .8f }) }
    }
}

@Composable
private fun PieNoche(sk: Skin) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    val v = Velada; val l = v.puestas; val ids = remember(l) { l.map { it.id } }; var guardada by remember { mutableStateOf<List<String>?>(null) }; val ya = guardada == ids
    BotonPie(sk, if (!v.viva) "Escuchar" else if (Bar.playing) "Pausa" else "Seguir", "noche-escuchar", Modifier.weight(1.55f), principal = true, enabled = l.isNotEmpty()) { v.escucha() }
    BotonPie(sk, if (ya) "Guardada" else "Guardar", "noche-guardar", Modifier.weight(1f), enabled = l.isNotEmpty() && !ya) { guardada = ids; v.guarda() }
}
