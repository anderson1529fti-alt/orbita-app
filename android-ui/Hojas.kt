package __PACKAGE__

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 · Las hojas: suben desde abajo, con su asa, y dejan ver lo de detrás. Se cierran bajándolas con el dedo (desde el asa, o
 * desde cualquier sitio cuando lo de dentro ya está arriba del todo), tocando fuera o con «atrás».
 */
internal object Hojas {
    val IDS = Pila.HOJAS
    /** Las que se están yendo (al acabar su animación, [Ventanas.gone]). */
    var seVan by mutableStateOf(setOf<String>()); private set
    fun fuera(id: String) { if (id in Ventanas.stack) seVan = seVan + id }
    fun olvida(id: String) { if (id in seVan) seVan = seVan - id }
}

@Composable
internal fun Hoja(id: String, sk: Skin, nombre: String, pie: (@Composable () -> Unit)? = null, sc: ScrollState? = rememberScrollState(), contenido: @Composable ColumnScope.() -> Unit) =
    HojaBase(id in Hojas.seVan, { Hojas.fuera(id) }, { Ventanas.gone(id) }, sk, nombre, pie, sc = sc, contenido = contenido)

/** Una hoja encima de la función del Karaoke: no es una ventana; está mientras [on] (y hasta que acaba de irse). */
@Composable
internal fun HojaCanta(on: Boolean, sk: Skin, nombre: String, fuera: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    var hay by remember { mutableStateOf(on) }; if (on && !hay) hay = true
    if (hay) HojaBase(!on, fuera, { hay = false }, sk, nombre, asa = blanco(.24f), contenido = contenido)
}

/** [seVa]: se está yendo; [fuera]: se quiere cerrar (bajándola, tocando fuera o el asa); [ida]: ya no se ve. Sin [sc], lo de dentro se desliza solo y pone sus márgenes. */
@Composable
private fun HojaBase(seVa: Boolean, fuera: () -> Unit, ida: () -> Unit, sk: Skin, nombre: String, pie: (@Composable () -> Unit)? = null, asa: Color = ink(.2f), sc: ScrollState? = rememberScrollState(), contenido: @Composable ColumnScope.() -> Unit) {
    val p = sk.pal; val lv = remember { Mov.nivel() }; val cs = rememberCoroutineScope(); val d = LocalDensity.current.density
    val y = remember { Animatable(if (lv == 0) 0f else 1f) }   // (0: en su sitio; 1: abajo del todo, sin verse)
    val alto = remember { intArrayOf(1) }; val cierra by rememberUpdatedState(fuera); val seFue by rememberUpdatedState(ida)
    remember { Cascada.enter(); 0 }
    LaunchedEffect(seVa) {
        if (!seVa) { if (lv > 0) y.animateTo(0f, tween(Mov.ms(lv, 420), easing = CURVA)) }
        else { if (lv > 0) y.animateTo(1f, tween((Mov.ms(lv, 280) * (1f - y.value * .5f)).toInt(), easing = CubicBezierEasing(.4f, 0f, .9f, .6f))); seFue() }
    }
    val dedo = remember {
        object : NestedScrollConnection {
            var on = false; var en = 0f
            /** Baja (o vuelve a subir) con el dedo; devuelve lo que se ha llevado. */
            fun mueve(dy: Float): Float {
                if (!on) { on = true; en = y.value }
                val antes = en; en = (en + dy / max(1, alto[0])).coerceIn(0f, 1f); val a = en; cs.launch { y.snapTo(a) }
                if (en <= 0f) on = false
                return (en - antes) * alto[0]
            }
            fun suelta(v: Float) { if (!on) return; on = false; if ((en > .3f && v > -200 * d) || v > 700 * d) cierra() else cs.launch { y.animateTo(0f, spring(dampingRatio = .9f, stiffness = 420f)) } }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = if (!on || source != NestedScrollSource.UserInput) Offset.Zero else Offset(0f, mueve(available.y))
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = if (source != NestedScrollSource.UserInput || available.y <= .5f) Offset.Zero else Offset(0f, mueve(available.y))
            override suspend fun onPreFling(available: Velocity): Velocity { if (!on) return Velocity.Zero; suelta(available.y); return available }
        }
    }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .66f * (1f - y.value)) }.pointerInput(Unit) { detectTapGestures { cierra() } }.padding(top = maxOf(Nativo.topInset() + 8f, 28f).dp), contentAlignment = Alignment.BottomCenter) {
        val forma = RoundedCornerShape(topStart = (28f * sk.round).dp, topEnd = (28f * sk.round).dp)
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().spot("ventana").semantics { paneTitle = nombre }.onSizeChanged { alto[0] = it.height }.graphicsLayer { translationY = y.value * size.height }
            .clip(forma).background(p.panelSolid).pointerInput(Unit) { detectTapGestures { } }.nestedScroll(dedo)) {
            // el asa
            Box(Modifier.fillMaxWidth().spot("hoja-asa").semantics { contentDescription = "Cerrar $nombre"; role = Role.Button }.pointerInput(Unit) {
                var t = 0L; var v = 0f
                detectVerticalDragGestures(onDragStart = { t = 0L; v = 0f }, onDragEnd = { dedo.suelta(v) }, onDragCancel = { dedo.suelta(0f) }) { c, dy -> val dt = c.uptimeMillis - t; if (t != 0L && dt > 0) v = v * .3f + dy / dt * 1000 * .7f; t = c.uptimeMillis; c.consume(); dedo.mueve(dy) }
            }.pointerInput(Unit) { detectTapGestures { cierra() } }.padding(top = 10.dp, bottom = 18.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(40.dp, 5.dp).background(asa, CircleShape)) }
            val abajo = if (UiState.teclado) 12f else Bar.inset.toFloat() + 20f
            Column(Modifier.weight(1f, fill = false).then(if (sc == null) Modifier else Modifier.verticalScroll(sc).padding(start = 20.dp, end = 20.dp, bottom = (if (pie == null) abajo else 8f).dp)), content = contenido)
            if (pie != null) Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = abajo.dp)) { pie() }
        }
    }
}

/** El título de una hoja (o de un apartado). */
@Composable
internal fun Titular(texto: String, sk: Skin, modifier: Modifier = Modifier, tam: Float = 24f) =
    T(texto, tam * sk.tk, sk.pal.fg, modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f)
/** El tamaño (dp) con el que cabe en un renglón de [ancho] lo que ocupa [st], que mide 40; como mucho, [tam]. */
@Composable
internal fun tamQueCabe(texto: String, st: TextStyle, ancho: Float, tam: Float): Float {
    val tm = rememberTextMeasurer(1); val d = LocalDensity.current; val an = remember(texto, st, d) { tm.measure(texto, st, softWrap = false, maxLines = 1).size.width / d.density }
    return min(tam, ancho / max(1f, an) * 39.4f)
}
/** Lo de un renglón que tiene que caber en su sitio sin cortarse (el texto de un botón): si no cabe, un poco más pequeño. Al revés que [tamQueCabe], no mide aparte: vale en cualquier sitio. */
internal fun Modifier.cabe(): Modifier = layout { m, c ->
    val q = m.measure(Constraints()); val k = if (c.hasBoundedWidth && q.width > c.maxWidth) c.maxWidth / q.width.toFloat() else 1f
    layout((q.width * k).roundToInt(), (q.height * k).roundToInt()) { if (k == 1f) q.place(0, 0) else q.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) } }
}
/** La letra de los títulos, a 40: para medirlos ([tamQueCabe]). */
@Composable
internal fun letraTitular(sk: Skin): TextStyle = style(40f, sk.pal.fg, sk.display, sk.displayBold, 1.2f, -.035f)
/** Un título que va en un solo renglón, al lado de otra cosa: si no cabe, un poco más pequeño. */
@Composable
internal fun TitularCabe(texto: String, sk: Skin, modifier: Modifier = Modifier, tam: Float = 24f) = BoxWithConstraints(modifier) { Titular(texto, sk, tam = tamQueCabe(texto, letraTitular(sk), maxWidth.value, tam * sk.tk) / sk.tk) }

// ================================================================ «Más limpia»: lo que hay detrás del «+»
@Composable
internal fun MasHoja(sk: Skin) = Hoja("mas", sk, "Más cosas") {
    val radio = UiState.hDj.on("radio"); val nova = Nova.name()
    Titular("¿Qué ponemos?", sk, Modifier.padding(bottom = 8.dp))
    Accion(0, sk, "mezcla", Dib.MEZCLA, "Mezcla de DJ", "Hasta ${NovaRemix.MEZ_MAX} canciones, sin cortes entre ellas", true) { Ventanas.open("mezcladj") }
    Accion(1, sk, "remix", Dib.REMIX, "Remix", "Tus canciones, con otra forma") { Remix.open() }
    Accion(2, sk, "radio", Dib.RADIO, if (radio) "Apagar la radio" else "Radio", if (radio) "Está encendida" else "Música sin parar, presentada por $nova") { Nova.radioButton() }
    Accion(3, sk, "ruleta", Dib.RULETA, "Ruleta", "Una al azar. También girando el disco") { Nova.spinRoulette() }
    Accion(4, sk, "charla", Dib.CHARLA, "Conversación", "Habla con $nova de lo que quieras") { Nativo.go("chat") }
}

@Composable
private fun Accion(i: Int, sk: Skin, id: String, dib: Dibujo, titulo: String, linea: String, principal: Boolean = false, hace: () -> Unit) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().cascade(i).heightIn(min = 72.dp).spot("mas-$id").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Hojas.fuera("mas"); hace() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        Box(Modifier.size(50.dp).clip(CircleShape).then(if (principal) Modifier.aColor(p, 120f) else Modifier.background(ink(.08f))), contentAlignment = Alignment.Center) { Dibuja(dib, 25f, if (principal) p.onAccent else p.fg) }
        Column(Modifier.weight(1f)) {
            T(titulo, 17f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f)
            T(linea, 14f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f)
        }
    }
}

// ================================================================ «Para ti hoy» entero, y la mezcla que ha hecho Nova
@Composable
internal fun ParaTiHoja(sk: Skin) = Hoja("parati", sk, "Para ti hoy") {
    val fy = UiState.hFy
    Titular("Para ti hoy", sk)
    T("Lo que ${Nova.name()} ha preparado este ${fy.str("date").lowercase()}", 15f * sk.tk, sk.pal.muted, Modifier.padding(top = 4.dp, bottom = 16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { fy.arr("cards").forEachIndexed { i, c -> Box(Modifier.cascade(i)) { FyCard(c, sk) } } }
}

@Composable
internal fun MezclaHoja(sk: Skin) = Hoja("mezcla", sk, "Tu mezcla") {
    val o = UiState.hOut
    if (o != null && o.str("e") == "mix") MixPanel(o, sk) else T(o.str("t"), 15f * sk.tk, sk.pal.muted)
}
