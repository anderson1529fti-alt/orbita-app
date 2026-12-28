package __PACKAGE__

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 9.0 beta 5 · «Tú»: tu música, mes a mes. Arriba, la tira con todos tus meses; debajo, el que se mira: cuánto y con qué se compara, sus días
 * como planetas (cuanto más sonó, más grande), sus canciones, quién y a qué hora. «Siempre» lo junta todo, año por año.
 */

/** De qué lado llega lo del mes nuevo, y por dónde va. */
private class Viene(val lado: Int, val x: Animatable<Float, AnimationVector1D>)
private fun Modifier.viene(q: Viene, lv: Int): Modifier = if (q.lado == 0) this else graphicsLayer { val x = q.x.value; if (x < 1f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = .1f + .9f * x; translationX = q.lado * (1f - x) * Mov.dist(lv, 34f).dp.toPx() } }

@Composable
internal fun TuScreen() {
    val sk = rememberSkin(); val p = sk.pal; val l = Vivido.lista; val d = LocalDensity.current.density; val lv = Mov.nivel(); Ver.mira(); val tracks = UiState.tracks
    LaunchedEffect(Vivido.elegido, Vivido.n, tracks) { Vivido.cuenta() }
    val otra = remember { intArrayOf(Canta.otraVez) }; LaunchedEffect(Canta.otraVez) { if (Canta.otraVez != otra[0]) { otra[0] = Canta.otraVez; if (l.firstVisibleItemIndex == 0 && l.firstVisibleItemScrollOffset == 0) Vivido.mira(null) else if (lv == 0) l.scrollToItem(0) else l.animateScrollToItem(0) } }
    val v = Vivido.visto; val antes = remember { arrayOf(v?.clave) }
    // (un mes de después llega por la derecha; uno de antes, por la izquierda)
    val q = remember(v?.clave) { val a = antes[0]; val b = v?.clave; antes[0] = b; val s = if (a == null || b == null || a == b) 0 else if (b > a) 1 else -1; Viene(s, Animatable(if (s == 0 || lv == 0) 1f else 0f)) }
    LaunchedEffect(q) { if (q.x.value < 1f) q.x.animateTo(1f, tween(Mov.ms(lv, 360), easing = CURVA)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancha = maxWidth >= 700.dp; val estrecha = maxWidth.value / min(sk.tk, 1.3f) < 350
        LazyColumn(Modifier.fillMaxSize(), l, PaddingValues(top = DINTEL.dp, bottom = Tubo.viewBottom() + 20.dp)) {
            // (lo que llegue después por encima no se queda escondido)
            item("#arriba") { }
            if (!Memoria.on()) item("#parada") { Parada(sk) }
            if (v == null) return@LazyColumn
            if (v.vacio) item("#nada") { Vacio9("Aquí se irá contando tu música", "Cada canción que escuches queda aquí: cuánto rato, a qué hora y de quién es. Con eso ${Nova.name()} te prepara «Para ti hoy».", sk, Modifier.padding(top = 10.dp), Dib.TU) { BotonDib("Ir a tu música", Dib.MUSICA, sk, "tu-musica", Modifier.padding(top = 18.dp).widthIn(max = 260.dp).fillMaxWidth(), true) { Nativo.go("biblioteca") } } }
            else {
                item("#tira") { Tira9(v, Vivido.elegido ?: v.clave, sk, Modifier.cascade(0)) }
                val dias: @Composable (Modifier) -> Unit = { m -> if (v.siempre) Anios9(v, sk, m) else CalendarioMes(v, sk, m) }
                if (ancha) item("#mes") { Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp).viene(q, lv), Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f)) { Arriba9(v, sk, Modifier); if (v.vuelta != null) Volver9(v.vuelta, sk, "tu-vuelta", Modifier.padding(top = 20.dp)) }
                    if (v.sec >= 60) dias(Modifier.weight(1f))
                } } else {
                    item("#cifra") { Arriba9(v, sk, Modifier.cascade(1).padding(start = 20.dp, end = 20.dp, top = 14.dp).viene(q, lv)) }
                    if (v.vuelta != null) item("#vuelta") { Volver9(v.vuelta, sk, "tu-vuelta", Modifier.cascade(2).padding(start = 20.dp, end = 20.dp, top = 22.dp).viene(q, lv)) }
                    if (v.sec >= 60) item("#dias") { dias(Modifier.cascade(3).padding(start = 20.dp, end = 20.dp, top = 22.dp).viene(q, lv)) }
                }
                val m = v.m
                if (m != null) {
                    item("#canciones") { Titulillo("Tus canciones", sk, Modifier.padding(top = 20.dp).viene(q, lv), if (m.ids.size > 5) "Ver las ${m.ids.size}" else "", "tu-ver") { Montones.abre(m) } }
                    items(min(5, m.ids.size), { "c:$it" }, { "fila" }) { i -> Cancion9(v, m, i, sk, Modifier.viene(q, lv)) }
                }
                if (v.gente.isNotEmpty()) item("#gente") { Column(Modifier.padding(top = 18.dp).viene(q, lv)) {
                    Titulillo("Tus artistas", sk)
                    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(v.gente.size, { v.gente[it].m.clave }) { i -> val a = v.gente[i]; Artista9(a.m, a.peso, sk, 106f, "tu-a-$i", suena = UiState.nowId.isNotEmpty() && UiState.nowId in a.m.ids, debajo = Discoteca.dura(a.sec)) { Montones.abre(a.m) } }
                    }
                } }
                if (v.horas.any { it > 0 }) item("#cuando") { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).viene(q, lv)) { Titulillo("Cuándo escuchas", sk, Modifier.sangra(20.dp)); Cuando9(v, sk, estrecha) } }
                if (v.anual != null) item("#anual") { Anuario9(v.anual, sk, Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp)) }
                if (v.saltas.isNotEmpty()) {
                    item("#saltas") { Column(Modifier.padding(top = 20.dp).viene(q, lv)) { Titulillo("Las que te saltas", sk); T("${Nova.name()} las pone menos en tus mezclas y en la radio. Si te vuelven a gustar, márcalas como favoritas.", 14.5f * sk.tk, p.muted, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), lh = 1.4f) } }
                    items(v.saltas.size, { "s:$it" }, { "fila" }) { i -> val (id, k) = v.saltas[i]; val t = remember(id, tracks) { Lib.byId(id)?.let { Player.uiTrack(it) } }; if (t != null) FilaMusica(sk, t, t.id == UiState.nowId, "tu-s-$i", Modifier.viene(q, lv), "$k saltos") { suenan(v.saltas.map { it.first }, false, i) } }
                }
            }
            item("#mas") { Mas9(v, sk, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp)) }
        }
        Dintel(sk, "Tú", { l.subida(d) }) { Redondo(Dib.AJUSTES, "Ajustes", p.fg, "tu-ajustes", 23f) { Nativo.go("ajustes") } }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

/** No se está apuntando lo que suena: se dice, y se vuelve a encender desde aquí. */
@Composable
private fun Parada(sk: Skin) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).recuadro(sk, false, 18f).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        T("${Nova.name()} no está apuntando lo que escuchas", 14.5f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.35f)
        BotonAj("Que lo apunte", sk, Modifier.spot("tu-recuerda"), justo = true) { Vivido.recuerda() }
    }
}

// ================================================================ la tira de los meses
/** Lo menos que ocupa un mes de ancho, y el alto de su barra, en dp. */
private const val PASO = 46f
private const val BARRA = 54f

/** Todos tus meses, del primero a este, cada uno con su barra; a la izquierda, siempre a mano, todos juntos. */
@Composable
private fun Tira9(v: Vivido.Visto, va: String, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val lv = Mov.nivel(); val d = LocalDensity.current.density; val t = v.tira; val tope = remember(t) { t.maxOf { it.sec }.coerceAtLeast(1.0) }; val i = t.indexOfFirst { it.clave == va }
    var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(t) { FloatArray(t.size) { if (t[it].sec < 60) 0f else max(.07f, (t[it].sec / tope).toFloat()) } }, seVe); val alto = BARRA + 41f * min(sk.tk, 1.2f) + 14f; val letra = 12.5f * min(sk.tk, 1.2f)
    Row(modifier.fillMaxWidth().height(alto.dp).alVerse { seVe = true }) {
        Siempre9(i < 0, sk, letra)
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            // (con pocos meses, a sus anchas; con muchos, se deslizan)
            val util = maxWidth.value; val paso = max(PASO, (util - 14f) / t.size); val ls = rememberLazyListState(max(0, (if (i < 0) t.size - 1 else i) - 3))
            val marca = remember { Animatable(max(0, i).toFloat()) }; val luz = enciende(i >= 0, 240); LaunchedEffect(i) { if (i >= 0) { if (lv == 0) marca.snapTo(i.toFloat()) else marca.animateTo(i.toFloat(), tween(Mov.ms(lv, 380), easing = CURVA)) } }
            var ya by remember { mutableStateOf(false) }
            LaunchedEffect(i, t.size) { if (i < 0) return@LaunchedEffect; val lejos = ((util - paso) / 2 * d).roundToInt(); if (lv == 0 || !ya) ls.scrollToItem(i, -lejos) else ls.animateScrollToItem(i, -lejos); ya = true }
            LazyRow(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = if (ls.canScrollBackward) CompositingStrategy.Offscreen else CompositingStrategy.Auto }.drawWithContent {
                // la marca del elegido: va de uno a otro por debajo
                val x = (marca.value - ls.firstVisibleItemIndex) * paso * density - ls.firstVisibleItemScrollOffset; val k = luz.value
                if (k > 0f) drawRoundRect(p.wash, Offset(x + 2 * density, 0f), Size((paso - 4) * density, size.height - 6 * density), CornerRadius(15 * sk.round * density), alpha = k)
                drawContent()
                // (lo que pasa por debajo de «Siempre» se apaga)
                if (ls.canScrollBackward) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, 26 * density), size = Size(26 * density, size.height), blendMode = BlendMode.DstIn)
            }, ls, PaddingValues(end = 14.dp)) {
                items(t.size, { t[it].clave }) { k -> Mes9(t[k], k == i, k == 0 || t[k].clave.endsWith("-01"), paso, sk, letra) { crece.alto(k) } }
            }
        }
    }
}
@Composable
private fun Mes9(m: Diario.Palo, on: Boolean, conAnio: Boolean, paso: Float, sk: Skin, letra: Float, alto: () -> Float) {
    val p = sk.pal; val luz = enciende(on, 260)
    Column(Modifier.width(paso.dp).fillMaxHeight().spot("tu-mes-${m.clave}").semantics(mergeDescendants = true) { contentDescription = Diario.entero(m.clave) + ", " + (if (m.sec < 60) "sin música" else Discoteca.dura(m.sec)); role = Role.Tab; selected = on }.press(.94f, feel = true) { Vivido.mira(m.clave) }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(12.dp, BARRA.dp).drawBehind {
            val h = alto() * size.height; val r = CornerRadius(size.width / 2); if (h < size.width * .5f) { drawCircle(ink(.2f), 2.2f * density, Offset(size.width / 2, size.height - 3 * density)); return@drawBehind }
            val y = size.height - h; val z = Size(size.width, h); drawRoundRect(ink(.2f), Offset(0f, y), z, r); val k = luz.value; if (k > 0f) drawRoundRect(Brush.verticalGradient(listOf(p.accent, p.accent2), y, size.height), Offset(0f, y), z, r, alpha = k)
        })
        T(Diario.corto(m.clave), letra, if (on) p.fg else p.muted, Modifier.padding(top = 5.dp), weight = if (on) FontWeight.Bold else FontWeight.Medium, lh = 1.4f, maxLines = 1)
        if (conAnio) T(m.clave.substringBefore('-'), letra, p.faint, weight = FontWeight.Medium, lh = 1.3f, maxLines = 1, num = true)
    }
}
/** «Siempre»: todos tus meses, juntos (un astro con su órbita). */
@Composable
private fun Siempre9(on: Boolean, sk: Skin, letra: Float) {
    val p = sk.pal; val luz = enciende(on, 260); val g = pulso(on, 0)
    Column(Modifier.padding(start = 10.dp).width(74.dp).fillMaxHeight().spot("tu-siempre").semantics(mergeDescendants = true) { role = Role.Tab; selected = on }.press(.94f, feel = true) { Vivido.mira("") }.drawBehind { val k = luz.value; if (k > 0f) drawRoundRect(p.wash, Offset(2 * density, 0f), Size(size.width - 4 * density, size.height - 6 * density), CornerRadius(15 * sk.round * density), alpha = k) }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(BARRA.dp).drawBehind {
            val c = center; val k = luz.value; val r = 19 * density; val w = 1.6f * density
            drawCircle(ink(.24f), r, c, style = Stroke(w)); drawCircle(ink(.24f), r * .62f, c, style = Stroke(w)); drawCircle(ink(.42f), 6 * density, c)
            if (k > 0f) { drawCircle(p.accent, r, c, k, Stroke(w)); drawCircle(p.accent2, r * .62f, c, k, Stroke(w)); drawCircle(cssLinear(135f, size, .35f to p.accent, .65f to p.accent2), 6 * density, c, k) }
            val a = -.7f + g() * .5f; val b = 2.5f - g() * .8f; drawCircle(lerp(p.muted, p.accent, k), 3.2f * density, Offset(c.x + r * cos(a), c.y + r * sin(a))); drawCircle(lerp(p.muted, p.accent2, k), 2.4f * density, Offset(c.x + r * .62f * cos(b), c.y + r * .62f * sin(b)))
        })
        T("Siempre", letra, if (on) p.fg else p.muted, Modifier.padding(top = 5.dp), weight = if (on) FontWeight.Bold else FontWeight.Medium, lh = 1.4f, maxLines = 1)
    }
}

// ================================================================ cuánto
/** El mes, lo que llevas escuchado, si es más o menos que el de antes y todo lo demás en una frase; y un botón para volver a oírlo. */
@Composable
private fun Arriba9(v: Vivido.Visto, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val tk = min(sk.tk, 1.15f)
    Column(modifier.fillMaxWidth().spot("tu-cifra")) {
        T(if (v.siempre) "Desde siempre" else Cerebro.cap(v.nombre), 20f * sk.tk, p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f)
        if (v.sec < 60) { T("Sin música ese mes.", 15.5f * sk.tk, p.muted, Modifier.padding(top = 6.dp), lh = 1.4f); return@Column }
        Row(Modifier.semantics(mergeDescendants = true) { }) {
            Cifra(v.sec, { Diario.cifra(it, v.sec) }, Modifier.alignByBaseline()) { x -> T(x, 64f * tk, p.fg, family = sk.display, weight = sk.displayWeight, lh = 1.08f, ls = -.055f, maxLines = 1, num = true, brush = remember(p.accent, p.accent2) { Degradado(100f, 0f to p.accent, 1f to p.accent2) }) }
            T(Diario.unidad(v.sec), 21f * tk, p.fg, Modifier.padding(start = 8.dp).alignByBaseline(), family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.02f, maxLines = 1)
        }
        if (v.compara.isNotEmpty()) T(v.compara, 15f * sk.tk, p.muted, Modifier.padding(top = 1.dp), weight = FontWeight.SemiBold, lh = 1.35f)
        BasicText(remember(v.frase, p.fg) { buildAnnotatedString { v.frase.split('*').forEachIndexed { i, x -> if (i % 2 == 1) withStyle(SpanStyle(color = p.fg, fontWeight = FontWeight.Bold)) { append(x.replace(' ', '\u00A0')) } else append(x) } } }, Modifier.padding(top = 10.dp).lines(15.5f * sk.tk * 1.45f), style = style(15.5f * sk.tk, p.muted, lh = 1.45f))
        val m = v.m; if (m != null) BotonDib(if (v.siempre) "Escucharlas todas" else "Escuchar " + v.nombre.substringBefore(' '), Dib.PLAY, sk, "tu-escucha", Modifier.padding(top = 16.dp).widthIn(max = 320.dp).fillMaxWidth(), true) { Montones.suena(m, false) }
    }
}

// ================================================================ un día
/** Tres portadas en abanico, la primera delante. */
@Composable
private fun Fundas3(m: Monton, sk: Skin, lado: Float) {
    val son = remember(m) { (m.caras + m.ids).distinct().take(3).map { Inicio.cover(Lib.byId(it)) } }; val lv = Mov.nivel(); val x = remember(m) { Animatable(if (lv < 2) 1f else 0f) }; LaunchedEffect(x) { x.animateTo(1f, spring(.62f, 260f)) }
    Box(Modifier.size((lado * 1.62f).dp, (lado * 1.16f).dp), contentAlignment = Alignment.Center) {
        for (i in son.indices.reversed()) { val s = if (i == 0) 0 else if (i == 1) -1 else 1
            HCover(son[i], sk, Modifier.size(lado.dp).graphicsLayer { val k = x.value; val z = if (i == 0) 1f else .84f; scaleX = z; scaleY = z; translationX = s * lado * .33f * k * density; rotationZ = s * 11f * k; transformOrigin = TransformOrigin(.5f, .9f) }.glow(Color(0x59000000), 9.dp, 9.dp, 1.dp, 0.dp).clip(sk.r(10f)), 17f, lado.roundToInt())
        }
    }
}
/** Un día con su música: tocarlo enseña lo que sonó; el triángulo lo pone otra vez. */
@Composable
private fun Suelto9(x: Vivido.Suelto, sk: Skin, sitio: String, modifier: Modifier = Modifier) {
    val p = sk.pal; val m = x.m
    Row(modifier.fillMaxWidth().spot(sitio).then(if (m == null) Modifier else Modifier.semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Montones.abre(m) }), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (m != null) Fundas3(m, sk, 48f)
        Column(Modifier.weight(1f)) {
            T(x.titulo, 17f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.22f, ls = -.025f)
            T(x.sub, 14.5f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 2)
        }
        if (m != null) { val esta = Montones.esta(m); val luz = enciende(!esta)
            Box(Modifier.size(50.dp).spot("$sitio-pon").semantics { contentDescription = (if (esta && Bar.playing) "Pausar " else "Volver a ") + m.nombre; role = Role.Button }.press(.88f, feel = true) { Montones.pon(m) }.clip(CircleShape).background(p.wash).aColor(p) { luz.value }, contentAlignment = Alignment.Center) { if (esta) Sonando(p.accent, Bar.playing, Modifier.size(21.dp, 18.dp)) else Dibuja(Dib.PLAY, 23f, p.onAccent) }
        }
    }
}
/** «Hace un año hoy». */
@Composable
private fun Volver9(x: Vivido.Suelto, sk: Skin, sitio: String, modifier: Modifier) = Box(modifier.fillMaxWidth().recuadro(sk, true).padding(start = 12.dp, end = 14.dp, top = 13.dp, bottom = 13.dp)) { Suelto9(x, sk, sitio) }

/** El hueco de cada planeta en su casilla, de 0 a 1, según lo que sonó. */
private val GORDO = floatArrayOf(0f, .46f, .62f, .78f, .94f)
/** Un planeta: iluminado desde arriba a la izquierda; cuanto más sonó, más encendido. */
private fun DrawScope.planeta(p: Pal, c: Offset, r: Float, nivel: Int) {
    if (r < .5f) return; val a = when (nivel) { 1 -> .3f; 2 -> .5f; 3 -> .78f; else -> 1f }
    drawCircle(Brush.radialGradient(0f to lerp(p.accent, Color.White, if (p.light) .1f else .22f), .55f to p.accent, 1f to lerp(p.accent, p.accent2, .75f), center = Offset(c.x - r * .38f, c.y - r * .42f), radius = r * 1.7f), r, c, a)
}
/** El color del número encima de un planeta de cada nivel: el que mejor se lee con los colores que haya puestos. */
private fun numeros(p: Pal): List<Color> = List(5) { n ->
    val f = p.accent.copy(alpha = floatArrayOf(0f, .3f, .5f, .78f, 1f)[n]).compositeOver(p.panelSolid.copy(alpha = 1f)).luminance() + .05f
    listOf(p.fg, p.onAccent, Color.White).maxByOrNull { val x = it.luminance() + .05f; max(x, f) / min(x, f) } ?: p.fg
}
private val LETRAS = listOf("L", "M", "X", "J", "V", "S", "D")

/** El mes, día a día: cada uno es un planeta, más grande cuanto más música tuvo. Tocar uno enseña lo que sonó. */
@Composable
private fun CalendarioMes(v: Vivido.Visto, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val lv = Mov.nivel(); val cs = v.casillas; var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(cs) { FloatArray(42) { GORDO[cs.getOrNull(it)?.nivel ?: 0] } }, seVe); val dia = Vivido.dia
    // (al cerrar un día se sigue viendo lo suyo mientras se recoge)
    var x by remember { mutableStateOf<Vivido.Suelto?>(null) }; LaunchedEffect(v, dia) { if (dia > 0) x = Vivido.suelto(v, dia) }; val gira = pulso(Bar.playing, 0)
    val tonos = remember(p) { numeros(p) }
    Column(modifier.fillMaxWidth().recuadro(sk).padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 12.dp).alVerse { seVe = true }.then(if (lv == 0) Modifier else Modifier.animateContentSize(tween(Mov.ms(lv, 280), easing = CURVA)))) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp).clearAndSetSemantics { }) { for (s in LETRAS) T(s, 13f * min(sk.tk, 1.15f), p.faint, Modifier.weight(1f), weight = FontWeight.Bold, lh = 1.4f, align = TextAlign.Center, maxLines = 1) }
        for (f in 0 until cs.size / 7) Row(Modifier.fillMaxWidth()) { for (k in 0 until 7) { val i = f * 7 + k; val c = cs[i]; Box(Modifier.weight(1f).height(46.dp), contentAlignment = Alignment.Center) { if (c != null) Dia9(c, v.clave, dia == c.n, sk, tonos, { crece.alto(i) }, gira) } } }
        Abre(dia > 0) { val s = x; Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) { Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp).height(1.dp).background(ink(.1f))); if (s != null) Suelto9(s, sk, "tu-dia") else Spacer(Modifier.height(56.dp)) } }
        if (dia == 0 && !Prefs.bool("diaVisto", false)) T("Toca un día y vuelve a él.", 14f * sk.tk, p.muted, Modifier.fillMaxWidth().padding(top = 8.dp), lh = 1.35f, align = TextAlign.Center)
    }
}
@Composable
private fun Dia9(c: Diario.Casilla, mes: String, on: Boolean, sk: Skin, tonos: List<Color>, alto: () -> Float, gira: () -> Float) {
    val p = sk.pal; val luz = enciende(on, 240)
    Box((if (c.falta) Modifier else Modifier.semantics { contentDescription = Diario.delDia(c, mes) + ", " + (if (c.sec < 60) "sin música" else Discoteca.dura(c.sec)); role = Role.Button; selected = on }.press(.88f, feel = true) { if (!Prefs.bool("diaVisto", false)) Prefs.set("diaVisto", true); Vivido.toca(c.n) }).fillMaxSize().spot("tu-d-${c.n}").drawBehind {
        val r = min(size.width, size.height) / 2; val o = center; planeta(p, o, r * alto(), c.nivel)
        if (c.hoy) { val w = 1.5f * density; drawCircle(p.fg, r - w, o, .5f, Stroke(w)); val a = -.8f + gira() * .7f; drawCircle(p.fg, 2.8f * density, Offset(o.x + (r - w) * cos(a), o.y + (r - w) * sin(a))) }
        val k = luz.value; if (k > 0f) { val w = 2.5f * density; drawCircle(p.accent2, (r - w / 2) * (.8f + .2f * k), o, k, Stroke(w)) }
    }, contentAlignment = Alignment.Center) { T("${c.n}", 14f * min(sk.tk, 1.15f), if (c.falta) p.faint else if (c.nivel > 0) tonos[c.nivel] else p.muted, Modifier.clearAndSetSemantics { }, weight = if (c.nivel > 0) FontWeight.Bold else FontWeight.Medium, lh = 1.2f, maxLines = 1, num = true) }
}

private val INICIALES = listOf("E", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
/** «Siempre», año por año: cada mes es un planeta. Tocar uno lleva a él. */
@Composable
private fun Anios9(v: Vivido.Visto, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val l = v.anios; var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(l) { FloatArray(l.size * 12) { GORDO[l[it / 12].meses[it % 12].nivel] } }, seVe); val letra = 13f * min(sk.tk, 1.15f); val izq = 40f * min(sk.tk, 1.15f)
    Column(modifier.fillMaxWidth().recuadro(sk).padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 12.dp).alVerse { seVe = true }) {
        Row(Modifier.fillMaxWidth().padding(start = izq.dp, bottom = 2.dp).clearAndSetSemantics { }) { for (s in INICIALES) T(s, letra, p.faint, Modifier.weight(1f), weight = FontWeight.Bold, lh = 1.4f, align = TextAlign.Center, maxLines = 1) }
        l.forEachIndexed { f, y -> key(y.anio) { Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            T("${y.anio}", letra, p.muted, Modifier.width(izq.dp), weight = FontWeight.Bold, maxLines = 1, num = true)
            y.meses.forEachIndexed { k, c ->
                Box(Modifier.weight(1f).fillMaxHeight().spot("tu-m-${c.clave}").then(if (c.falta || c.sec < 60) Modifier else Modifier.semantics { contentDescription = Diario.entero(c.clave) + ", " + Discoteca.dura(c.sec); role = Role.Button }.press(.86f, feel = true) { Vivido.mira(c.clave) }).drawBehind {
                    val r = min(size.width, size.height) / 2 * .92f; if (c.nivel == 0) drawCircle(ink(if (c.falta) .08f else .2f), 2.2f * density) else planeta(p, center, r * crece.alto(f * 12 + k), c.nivel) })
            }
        } } }
    }
}

// ================================================================ qué, y cuándo
/** Una de tus canciones, con las veces que sonó. */
@Composable
private fun Cancion9(v: Vivido.Visto, m: Monton, i: Int, sk: Skin, modifier: Modifier) {
    val id = m.ids[i]; val t = remember(id, UiState.tracks) { Lib.byId(id)?.let { Player.uiTrack(it) } } ?: return; val n = v.veces[id] ?: 0
    FilaMusica(sk, t, t.id == UiState.nowId, "tu-c-$i", modifier, if (n == 1) "1 vez" else if (n > 1) "$n veces" else reloj(t.dur)) { Montones.suena(m, false, i) }
}

/** A qué hora: un día entero en redondo (las doce de la noche, arriba) y, al lado, los días de la semana. */
@Composable
private fun Cuando9(v: Vivido.Visto, sk: Skin, estrecha: Boolean) {
    val p = sk.pal; val pico = remember(v.horas) { Diario.pico(v.horas) }; val dia = remember(v.dows) { Diario.tuDia(v.dows) }; val dice = remember(v.horas, dia) { Diario.cuando(v.horas) + "." + if (dia.isEmpty()) "" else " $dia." }
    Column(Modifier.fillMaxWidth().recuadro(sk).padding(horizontal = 16.dp, vertical = 18.dp)) {
        if (estrecha) { Reloj24(v.horas, pico, sk, Modifier.align(Alignment.CenterHorizontally)); Semana7(v.dows, sk, Modifier.padding(top = 16.dp).fillMaxWidth().height(104.dp)) }
        else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Reloj24(v.horas, pico, sk, Modifier); Semana7(v.dows, sk, Modifier.weight(1f).height(132.dp)) }
        T(dice, 15f * sk.tk, p.fg, Modifier.padding(top = 14.dp).spot("tu-cuando"), weight = FontWeight.SemiBold, lh = 1.4f)
    }
}
@Composable
private fun Reloj24(horas: DoubleArray, pico: Int, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val tope = horas.maxOrNull() ?: 0.0; var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(horas) { FloatArray(24) { if (tope <= 0) 0f else (horas[it] / tope).toFloat() } }, seVe); val letra = 12.5f * min(sk.tk, 1.15f)
    Box(modifier.size(158.dp).alVerse { seVe = true }.semantics { contentDescription = Diario.cuando(horas) }.drawBehind {
        val c = center; val r0 = size.width * .185f; val r1 = size.width * .385f; val w = size.width * .036f; drawCircle(ink(.1f), r0 - w, c, style = Stroke(1.2f * density)); drawCircle(ink(.07f), r1 + w * .9f, c, style = Stroke(1.2f * density))
        val luz = Brush.sweepGradient(listOf(p.accent, p.accent2, p.accent), c)
        for (h in 0 until 24) {
            val a = ((h + .5f) / 12f - .5f) * PI.toFloat(); val x = cos(a); val y = sin(a); val k = r0 + (r1 - r0) * max(.02f, crece.alto(h)); val u = Offset(c.x + x * r0, c.y + y * r0); val z = Offset(c.x + x * k, c.y + y * k)
            if ((h - pico + 24) % 24 < 3) drawLine(luz, u, z, w, StrokeCap.Round) else drawLine(ink(.24f), u, z, w, StrokeCap.Round)
        }
    }) {
        for ((t, s) in listOf("0" to Alignment.TopCenter, "6" to Alignment.CenterEnd, "12" to Alignment.BottomCenter, "18" to Alignment.CenterStart)) T(t, letra, p.muted, Modifier.align(s).clearAndSetSemantics { }, weight = FontWeight.Bold, lh = 1.1f, maxLines = 1, num = true)
        Dibuja(if (pico in 6..19) Dib.SOL else Dib.LUNA, 22f, p.accent, Modifier.align(Alignment.Center))
    }
}
/** De lunes a domingo, con el que más suena encendido. */
@Composable
private fun Semana7(dows: DoubleArray, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val l = remember(dows) { FloatArray(7) { i -> val t = dows.maxOrNull() ?: 0.0; if (t <= 0) 0f else (dows[(i + 1) % 7] / t).toFloat() } }; var seVe by remember { mutableStateOf(false) }; val crece = crecida(l, seVe); val mas = l.indices.maxByOrNull { l[it] } ?: 0
    Row(modifier.alVerse { seVe = true }.clearAndSetSemantics { }, Arrangement.SpaceBetween) {
        for (i in 0 until 7) Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).width(11.dp).drawBehind { val h = max(size.width, crece.alto(i) * size.height); val y = size.height - h; val z = Size(size.width, h); val r = CornerRadius(size.width / 2); if (i == mas && l[i] > 0f) drawRoundRect(Brush.verticalGradient(listOf(p.accent, p.accent2), y, size.height), Offset(0f, y), z, r) else drawRoundRect(ink(.24f), Offset(0f, y), z, r) })
            T(LETRAS[i], 12.5f * min(sk.tk, 1.15f), if (i == mas) p.fg else p.muted, Modifier.padding(top = 6.dp), weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
        }
    }
}

// ================================================================ tu año, y lo demás
/** Tu año: sus doce meses girando, y la historia que cuenta Nova. */
@Composable
private fun Anuario9(a: Vivido.Anuario, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val tope = a.meses.maxOrNull() ?: 0.0; val g = pulso(true, 0); var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(a) { FloatArray(12) { if (tope <= 0) 0f else sqrt(a.meses[it] / tope).toFloat() } }, seVe)
    val ro = LocalEsquina.current
    Column(modifier.fillMaxWidth().recuadro(sk, true).clip(RoundedCornerShape((22 * ro()).dp)).alVerse { seVe = true }.drawBehind {
        // (un año es una vuelta: los meses, en su órbita alrededor del borde derecho)
        val r = 100 * density; val c = Offset(size.width + 8 * density, size.height * .5f); drawCircle(ink(.13f), r, c, style = Stroke(1.3f * density))
        for (i in 0 until 12) { val an = (i / 6f - .5f) * PI.toFloat() + g() * .09f; val o = Offset(c.x + r * cos(an), c.y + r * sin(an)); planeta(p, o, (3f + 11f * crece.alto(i)) * density, if (crece.alto(i) > .7f) 4 else if (crece.alto(i) > .3f) 3 else 2) }
    }.padding(18.dp)) {
        T("Tu ${a.y} en Órbita", 20f * sk.tk, p.fg, Modifier.padding(end = 84.dp).semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f)
        T("${Recap.hoursTxt(a.sec)} de música, tus canciones y tus récords, contados por ${Nova.name()}.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 4.dp, end = 104.dp), lh = 1.4f)
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { BotonAj("Verlo", sk, Modifier.spot("tu-anio"), true, dib = Dib.PLAY) { Recap.open(a.y) }; if (a.antes) BotonAj("El de ${a.y - 1}", sk, Modifier.spot("tu-anio-antes")) { Recap.open(a.y - 1) } }
    }
}

/** Lo que Nova sabe, tu voz y borrar lo escuchado. */
@Composable
private fun Mas9(v: Vivido.Visto?, sk: Skin, modifier: Modifier) {
    val p = sk.pal
    @Composable fun lleva(dib: Dibujo, n: String, nota: String, sitio: String, primero: Boolean, va: () -> Unit) = RenglonAj(dib, n, nota, sk, Modifier.spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true, onClick = va), primero = primero) { Dibuja(Dib.SIGUE, 20f, p.muted) }
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().recuadro(sk).padding(horizontal = 16.dp, vertical = 6.dp)) {
            lleva(Dib.CEREBRO, "Lo que ${Nova.name()} sabe de ti", v?.suenan?.ifEmpty { null } ?: "Tus gustos, tus rutinas y lo que le has contado", "tu-sabe", true) { Saber.open() }
            lleva(Dib.MIC, "Tu voz", "Graba tus frases de DJ", "tu-voz", false) { Nativo.go("voz") }
        }
        if (v?.vacio == false) {
            T("Lo que escuchas se guarda solo en este móvil.", 14f * sk.tk, p.muted, Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), lh = 1.4f, align = TextAlign.Center)
            BotonSeguro("Borrar mi historial", sk, Modifier.align(Alignment.CenterHorizontally).spot("tu-borra")) { Vivido.olvida() }
        }
    }
}
