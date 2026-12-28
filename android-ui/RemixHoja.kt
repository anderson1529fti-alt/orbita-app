package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 beta 4 · La hoja del Remix (y del Mashup). Nova propone parejas de canciones tuyas que casan, en cartas que se pasan con el dedo:
 * tocar una canción la cambia por otra que también case. De ahí, a cómo lo quieres ([RemixComo]), a hacerlo y a escucharlo
 * ([RemixHecho]); o que lo haga ella sola, o montarlo tú en el Estudio. Mientras lo hace se puede cerrar y seguir con la música. Lo que
 * pasa con las cartas, en [RemixDuo]; el remix, en [Remix].
 */
@Composable
internal fun RemixHoja(sk: Skin) {
    val lv = remember { Mov.nivel() }; val m = RemixDuo; val fase = m.fase; val mash = Remix.mashup; val mezcla = fase >= 4 && Remix.esMezcla()
    LaunchedEffect(fase) { if (fase == 1 && m.mazo.cartas.isEmpty() && !m.buscando && !m.vacia) m.entra() }
    LaunchedEffect(Remix.medidas) { m.repasa() }
    // (al cerrarla, lo que se estaba oyendo de lo que hace se queda en pausa: fuera de aquí no habría dónde pararlo)
    DisposableEffect(Unit) { onDispose { if (Previa.suena() && !Previa.manda()) Previa.pausa() } }
    LaunchedEffect(m.oye) { while (m.oye.isNotEmpty()) { reposa(1500); m.alDia() } }
    Hoja("remix", sk, if (mezcla) "Mezcla de DJ" else if (mash) "Mashup" else "Remix", {
        AnimatedContent(fase, transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(240, 70)) togetherWith fadeOut(tween(110)) using null }, label = "pie") { PieRemix(sk, lv, it) }
    }, null) {
        AnimatedVisibility(!mash && !mezcla, enter = expandVertically(tween(Mov.ms(lv, 260), easing = CURVA)) + fadeIn(tween(220)), exit = shrinkVertically(tween(Mov.ms(lv, 220), easing = CURVA)) + fadeOut(tween(120))) { Pasos(sk, lv, fase) }
        AnimatedContent(fase, transitionSpec = {
            val d = if (targetState > initialState) 1 else -1; val t = Mov.ms(lv, 340)
            if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(t)) + slideInHorizontally(tween(t, easing = CURVA)) { it / 5 * d } togetherWith fadeOut(tween(t / 2)) + slideOutHorizontally(tween(t, easing = CURVA)) { -it / 5 * d }) using SizeTransform(false) { _, _ -> tween(t, easing = CURVA) }
        }, label = "fase") { f -> when (f) { 1 -> LasCartas(sk, lv); 2 -> Eligiendo(sk, lv, m); 3 -> RemixComo(sk, lv); 4 -> RemixHaciendo(sk, lv); else -> RemixHecho(sk, lv) } }
    }
}

/** Los tres pasos: canciones, cómo y hacerlo. Lo hecho queda lleno (y se puede volver tocándolo); mientras lo hace, el tercero se va llenando. */
@Composable
private fun Pasos(sk: Skin, lv: Int, fase: Int) {
    val p = sk.pal; val nombres = listOf("Canciones", "Cómo lo quieres", "Hacerlo")
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 6.dp).spot("remix-pasos"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (k in 1..3) {
            val x = when (k) { 1 -> 1f; 2 -> if (fase >= 3) 1f else 0f; else -> if (fase == 5) 1f else if (fase == 4) Remix.prog.coerceIn(.02f, 1f) else 0f }
            val v = animateFloatAsState(x, tween(if (lv == 0) 0 else if (fase == 4) 500 else 380, easing = CURVA), label = "paso $k"); val puede = fase == 3 && k == 1 || fase == 1 && k == 2 && Remix.picked.isNotEmpty()
            Box(Modifier.weight(1f).spot("remix-paso-$k").semantics { contentDescription = "Paso $k de 3: ${nombres[k - 1]}"; selected = x > 0f && (k == 3 || (if (k == 1) fase < 3 else fase == 3)); if (puede) role = Role.Button }.press(1f, enabled = puede) { Remix.irPaso(k) }.height(18.dp).drawBehind {
                val g = 4 * density; val y = size.height / 2 - g / 2; val r = CornerRadius(g / 2); drawRoundRect(ink(.12f), Offset(0f, y), Size(size.width, g), r)
                if (v.value > 0f) drawRoundRect(cssLinear(90f, size, 0f to p.accent, 1f to p.accent2), Offset(0f, y), Size(max(g, size.width * v.value), g), r)
            })
        }
    }
}

// ================================================================ 1 · las cartas
@Composable
private fun LasCartas(sk: Skin, lv: Int) {
    val p = sk.pal; val m = RemixDuo; val mash = Remix.mashup; val z = m.mazo; val c = z.cartas.getOrNull(m.va); val sc = rememberScrollState(); val foco = Remix.novaFoco && !mash
    @Suppress("UNUSED_VARIABLE") val medidas = Remix.medidas
    LaunchedEffect(foco, z.cartas.isEmpty()) { if (foco && z.cartas.isNotEmpty()) sc.animateScrollTo(sc.maxValue, tween(Mov.ms(lv, 500), easing = CURVA)) }
    Column(Modifier.fillMaxWidth().verticalScroll(sc).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Modos(sk, lv, Modifier.weight(1f))
            if (z.cartas.isNotEmpty()) { if (sk.tk > 1.15f) Redondo(Dib.OTRAS, "Que ${Nova.name()} proponga otras", p.fg, "remix-otras") { m.otras() } else Pildora(sk, "Otras", "Que ${Nova.name()} proponga otras", Dib.OTRAS, "remix-otras") { m.otras() } }
        }
        val dice = when {
            m.vacia -> "Necesito alguna canción tuya para hacerlo."
            c == null -> "Buscando parejas que casen…"
            m.oye.isNotEmpty() -> "Escucho tus canciones para encontrar más: ${m.oidas()} de ${m.oye.size}."
            c.tuya && c.ids.size == 2 -> "Las has elegido tú. Toca una para cambiarla."
            c.tuya -> if (c.ids.size == 1) "La has elegido tú." else "Las has elegido tú. Tócalas para cambiarlas."
            c.ids.size == 1 -> if (mash) "Falta otra que case con ella." else "Ella sola, pasada a otro género."
            !c.casan && z.parejas == 0 -> "No encuentro dos que casen del todo. Estas son de las que más te gustan."
            mash -> "La voz de una sobre la música de otra. Toca una para cambiarla."
            else -> "${Nova.name()} propone parejas que casan. Toca una canción para cambiarla."
        }
        Box(Modifier.padding(horizontal = 20.dp)) { LineaViva(sk, dice, lv) }
        if (Remix.err.isNotEmpty()) T(Remix.err, 14.5f * sk.tk, p.bad, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp).brota(), weight = FontWeight.SemiBold, lh = 1.35f)
        if (m.vacia) { Box(Modifier.height(18.dp)); return@Column }
        ElMazo(sk, lv, z, mash)
        if (mash) { if (!Voces.ready()) T("Para separar la voz de la música necesito mi separador: se descarga una vez, ${Voces.MB}\u00A0MB, y funciona sin internet. Es el mismo del karaoke.", 14.5f * sk.tk, p.muted, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp).spot("mashup-modelo"), lh = 1.4f) }
        else {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp).spot("remix-nova-panel")) {
                T(if (foco) "Que lo haga ${Nova.name()}" else "O que lo haga ${Nova.name()} sola", 17f * sk.tk, p.fg, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
                Box(Modifier.padding(horizontal = 20.dp)) { Pidelo(sk, Remix.frase, { Remix.frase = it }, "Dile cómo: para correr, melódico…", "Dile a ${Nova.name()} cómo lo quieres", "remix-nova-frase", "remix-nova", "Que lo haga ${Nova.name()}", Dib.CHISPA, foco) { Remix.autonomo(it) } }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, x) in FRASES_NOVA.withIndex()) Box(Modifier.spot("remix-idea-$i").semantics { role = Role.Button }.press(feel = true) { Remix.autonomo(x.second) }.height(42.dp).background(ink(.06f), CircleShape).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T(x.first, 14.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
            AlEstudio(sk)
        }
    }
}
/** Lo que se le puede decir con un toque (el primero, nada: que te sorprenda). */
private val FRASES_NOVA = listOf("Sorpréndeme" to "", "Para correr" to "para correr", "Para relajarme" to "para relajarme", "Melodic techno" to "melodic techno", "Festival" to "festival", "Deep house" to "deep house")

/** Remix o Mashup: dos títulos, y la raya debajo del que está. */
@Composable
private fun Modos(sk: Skin, lv: Int, modifier: Modifier) = BoxWithConstraints(modifier) {
    val p = sk.pal; val tam = tamQueCabe(Remix.MODOS.joinToString("") { it.second }, letraTitular(sk), maxWidth.value - 28f, 24f * sk.tk) / sk.tk
    Row(Modifier.spot("remix-modo"), horizontalArrangement = Arrangement.spacedBy(18.dp)) { for ((id, nombre) in Remix.MODOS) {
        val on = (id == "mashup") == Remix.mashup; val x = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(lv, 280), easing = CURVA), label = id)
        Box(Modifier.spot("remix-modo-$id").semantics { role = Role.Tab; selected = on }.press(.95f, enabled = !on, feel = true) { RemixDuo.modo(id) }.height(44.dp).drawBehind { val v = x.value; if (v > 0f) { val g = 3 * density; drawRoundRect(cssLinear(90f, size, 0f to p.accent, 1f to p.accent2), Offset(0f, size.height - g), Size(size.width * v, g), CornerRadius(g / 2)) } }, contentAlignment = Alignment.CenterStart) {
            Titular(nombre, sk, Modifier.graphicsLayer { alpha = .42f + .58f * x.value }, tam)
        }
    } }
}

/** Las cartas: se pasan con el dedo, y la siguiente asoma. */
@Composable
private fun ElMazo(sk: Skin, lv: Int, z: Parejas.Mazo, mash: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp).spot("remix-mazo")) {
    val movil = UiState.hostLleno + Bar.alto("inicio"); val ancho = maxWidth.value
    AnimatedContent(z, transitionSpec = {
        val t = Mov.ms(lv, 380)
        if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(t, 40)) + slideInHorizontally(tween(t, easing = CURVA)) { it / 3 } togetherWith fadeOut(tween(t / 2)) + slideOutHorizontally(tween(t, easing = CURVA)) { -it / 3 }) using null
    }, contentKey = { if (it.cartas.isEmpty()) "busca" else "${it.mash} ${it.n}" }, label = "mazo") { x ->
        val n = x.cartas.size; val w = if (n > 1) ancho - 64f else ancho - 40f; val lado = min((w - 36f) / 2, movil * .185f).coerceAtLeast(84f); val alto = lado + 52f + 46f + 18f + 74f * max(1f, sk.tk)
        if (n == 0) CartaBusca(sk, lado, Modifier.padding(horizontal = 20.dp).width(w.dp).height(alto.dp))
        else {
            val pag = rememberPagerState(RemixDuo.va.coerceIn(0, n - 1)) { x.cartas.size }; val cs = rememberCoroutineScope()
            LaunchedEffect(pag.currentPage) { if (RemixDuo.mazo.n == x.n) RemixDuo.ponte(pag.currentPage) }
            val nace = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(Unit) { if (nace.value < 1f) nace.animateTo(1f, tween(Mov.ms(lv, 760), 160, CURVA)) }
            HorizontalPager(pag, Modifier.fillMaxWidth().height(alto.dp), contentPadding = PaddingValues(start = 20.dp, end = if (n > 1) 44.dp else 20.dp), pageSpacing = 12.dp, beyondViewportPageCount = 1) { k ->
                val c = x.cartas.getOrNull(k) ?: return@HorizontalPager
                Carta(sk, lv, c, mash, lado, k == pag.currentPage, { if (k < pag.pageCount) pag.getOffsetDistanceInPages(k) else 1f }, { nace.value }) { cs.launch { pag.animateScrollToPage(k) } }
            }
        }
    }
}

private fun suave(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

/**
 * Una carta: sus canciones (una, dos o las que hayas elegido), cómo casan y sus ondas, que encajan una en otra como una cremallera al
 * llegar delante. [lejos]: lo que le falta para estar delante, en cartas; [nace]: de 0 a 1, al salir el mazo.
 */
@Composable
private fun Carta(sk: Skin, lv: Int, c: Parejas.Carta, mash: Boolean, lado: Float, delante: Boolean, lejos: () -> Float, nace: () -> Float, trae: () -> Unit) {
    val p = sk.pal; val m = RemixDuo; val ids = c.ids; val ts = remember(ids) { ids.map { Lib.byId(it) } }; val cols = ts.take(8).mapIndexed { i, t -> key(i) { colorDe(sk, t) } }
    val junta = { nace() * (1f - suave(abs(lejos()) * 1.5f)) }; val a = cols[0]; val b = cols.getOrElse(1) { cols[0] }; val fondo = if (p.light) .15f else .2f
    Column(Modifier.fillMaxSize().graphicsLayer { val q = min(1f, abs(lejos())); alpha = 1f - .4f * q; scaleX = 1f - .05f * q; scaleY = scaleX }.clip(sk.r(24f)).background(ink(.05f)).drawBehind { drawRect(cssLinear(125f, size, 0f to a.copy(alpha = fondo), 1f to b.copy(alpha = fondo))) }.padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height((lado + 44f * max(1f, sk.tk)).dp), contentAlignment = Alignment.TopCenter) {
            if (ids.size > 2) Abanico(sk, ts, lado, if (delante) "remix-varias" else "", junta) { if (delante) m.eligeTu() else trae() }
            else {
                // (en un mashup, al cambiarlas de sitio se cruzan)
                val cruce = remember(ids) { Animatable(if (delante && lv > 0 && m.sitioNuevo == -1 && m.cambios > 0) 1f else 0f) }; LaunchedEffect(cruce) { if (cruce.value > 0f) cruce.animateTo(0f, tween(Mov.ms(lv, 520), easing = CURVA)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0..1) key(i) {
                        val d = if (i == 0) -1 else 1
                        Box(Modifier.width(lado.dp).graphicsLayer { val j = junta(); val x = cruce.value; val y = sin(x * PI.toFloat()); translationX = (d * (1f - j) * 9f - d * x * (lado + 8f)) * density; translationY = d * y * 16 * density; val e = 1f + d * .05f * y; scaleX = e; scaleY = e }) {
                            if (i < ids.size) Puesta(sk, lv, ts[i], lado, if (mash) i else -1, cruce.value > 0f, if (delante) (if (ids.size == 1) "Elegir otra" else "Cambiarla por otra") else "Ver esta pareja", if (delante) "remix-duo-$i" else "") { if (!delante) trae() else if (ids.size == 1) m.eligeTu() else m.cambia(i) }
                            else Falta(sk, lado, if (delante) "remix-anade" else "") { if (delante) m.eligeTu() else trae() }
                        }
                    }
                }
                if (ids.size == 2) Box(Modifier.offset(y = (lado / 2 - 24f).dp)) { if (mash && delante) Cruza(sk, junta) else Anillos(p, a, b, junta) }
            }
        }
        Ondas(sk, ids, cols, junta, delante, Modifier.fillMaxWidth().padding(top = 8.dp).height(46.dp))
        AnimatedContent(c.porque, Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp), transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(260, 90)) togetherWith fadeOut(tween(110)) using null }, contentAlignment = Alignment.Center, label = "porque") {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { T(it, 14.5f * sk.tk, if (c.casan) p.fg else p.muted, if (delante) Modifier.spot("remix-porque") else Modifier, weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 2, align = TextAlign.Center) }
        }
    }
}

/** Una canción de la carta: su portada y debajo cómo se llama. Al cambiarla, la nueva cae en su sitio. [papel]: 0, pone la voz; 1, la música. */
@Composable
private fun Puesta(sk: Skin, lv: Int, t: Track?, lado: Float, papel: Int, cruza: Boolean, dice: String, sitio: String, toca: () -> Unit) {
    val p = sk.pal; val es = when (papel) { 0 -> "La voz: "; 1 -> "La música: "; else -> "" }
    Box((if (sitio.isEmpty()) Modifier else Modifier.spot(sitio)).semantics(mergeDescendants = true) { contentDescription = "$es${t?.title ?: ""}, ${t?.artist ?: ""}. $dice"; role = Role.Button }.press(.95f, feel = true, onClick = toca)) {
        AnimatedContent(t, transitionSpec = {
            if (lv == 0 || cruza) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(240, 60)) + scaleIn(tween(Mov.ms(lv, 380), easing = CURVA), .8f) + slideInVertically(tween(Mov.ms(lv, 380), easing = CURVA)) { -it / 7 } togetherWith fadeOut(tween(150)) + scaleOut(tween(200), .92f) + slideOutVertically(tween(200)) { it / 8 }) using null
        }, contentKey = { it?.id }, label = "canción") { x ->
            Column(Modifier.width(lado.dp)) {
                Box(Modifier.size(lado.dp).clip(sk.r(16f))) {
                    HCover(remember(x?.id) { Inicio.cover(x) }, sk, Modifier.fillMaxSize(), lado * .36f, 300)
                    if (papel >= 0) Row(Modifier.padding(8.dp).height(28.dp).background(Color(0xB0100B1C), CircleShape).padding(start = 8.dp, end = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Dibuja(if (papel == 0) Dib.MIC else Dib.MUSICA, 15f, Color.White); T(if (papel == 0) "Voz" else "Música", 13f * min(sk.tk, 1.15f), Color.White, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1)
                    }
                }
                T(x?.title ?: "", 16f * sk.tk, p.fg, Modifier.padding(top = 7.dp), weight = FontWeight.Bold, lh = 1.2f, maxLines = 1)
                T(x?.artist ?: "", 13.5f * sk.tk, p.muted, lh = 1.25f, maxLines = 1)
            }
        }
    }
}

/** El sitio de la que falta, si solo hay una. */
@Composable
private fun Falta(sk: Skin, lado: Float, sitio: String, toca: () -> Unit) {
    val p = sk.pal
    Column((if (sitio.isEmpty()) Modifier else Modifier.spot(sitio)).semantics(mergeDescendants = true) { contentDescription = "Añadir otra canción"; role = Role.Button }.press(.95f, feel = true, onClick = toca)) {
        Box(Modifier.size(lado.dp).drawBehind { val g = 1.5f * density; drawRoundRect(p.fg, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(16 * sk.round * density), alpha = .26f, style = Stroke(g, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * density, 6 * density)))) }, contentAlignment = Alignment.Center) { Dibuja(Dib.SUMA, 30f, p.fg) }
        T("Añadir otra", 16f * sk.tk, p.fg, Modifier.padding(top = 7.dp), weight = FontWeight.Bold, lh = 1.2f, maxLines = 1)
    }
}

/** Dos anillos, uno del color de cada canción: se acercan y se enlazan. */
@Composable
private fun Anillos(p: Pal, a: Color, b: Color, junta: () -> Float) = Canvas(Modifier.size(48.dp)) {
    val j = junta(); if (j <= 0f) return@Canvas
    val r = size.minDimension / 2; drawCircle(p.panelSolid, r * (.6f + .4f * j), alpha = j)
    val q = r * .37f; val d = r * (.95f - .7f * suave(j)); val g = Stroke(2.8f * density, cap = StrokeCap.Round); val i = Offset(center.x - d, center.y); val o = Offset(center.x + d, center.y)
    drawCircle(a, q, i, alpha = j, style = g); drawCircle(b, q, o, alpha = j, style = g)
    // (el cruce de arriba: el de la izquierda pasa por encima, y así están enlazados)
    if (d < q) {
        val s = -acos(d / q) * 180f / PI.toFloat()
        fun arco(c: Color, w: Float, f: Float) = drawArc(c, s - f, 2 * f, false, Offset(i.x - q, i.y - q), Size(2 * q, 2 * q), alpha = j, style = Stroke(w * density, cap = StrokeCap.Butt))
        arco(p.panelSolid, 6f, 17f); arco(a, 2.8f, 26f)
    }
}
/** En un mashup, en medio va el botón que las cambia de sitio. */
@Composable
private fun Cruza(sk: Skin, junta: () -> Float) {
    val p = sk.pal; val cs = rememberCoroutineScope(); val gira = remember { Animatable(0f) }
    Box(Modifier.size(48.dp).graphicsLayer { val j = junta(); alpha = j; scaleX = .5f + .5f * j; scaleY = scaleX }.spot("mashup-cambiar").semantics { contentDescription = "Cambiarlas de sitio: la voz de la otra"; role = Role.Button }
        .press(.88f, feel = true) { if (Mov.nivel() > 0) cs.launch { gira.snapTo(0f); gira.animateTo(180f, tween(520, easing = CURVA)); gira.snapTo(0f) }; RemixDuo.cruza() }.clip(CircleShape).background(p.panelSolid), contentAlignment = Alignment.Center) { Dibuja(Dib.CRUZA, 23f, p.fg, Modifier.graphicsLayer { rotationZ = gira.value }) }
}

/** Con más de dos: las portadas en abanico. */
@Composable
private fun Abanico(sk: Skin, ts: List<Track?>, lado: Float, sitio: String, junta: () -> Float, toca: () -> Unit) {
    val p = sk.pal; val n = min(5, ts.size); val s = lado * .8f
    Box((if (sitio.isEmpty()) Modifier else Modifier.spot(sitio)).fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${ts.size} canciones: ${ts.joinToString { it?.title ?: "" }}. Cambiarlas"; role = Role.Button }.press(.97f, feel = true, onClick = toca), contentAlignment = Alignment.TopCenter) {
        for (i in 0 until n) key(i) {
            val q = i - (n - 1) / 2f; val t = ts[i]
            HCover(remember(t?.id) { Inicio.cover(t) }, sk, Modifier.padding(top = (lado * .08f).dp).size(s.dp).graphicsLayer { val j = junta(); val k = .35f + .65f * j; rotationZ = q * 6.5f * k; translationX = q * s * .36f * k * density; translationY = q * q * 3.2f * k * density }.clip(sk.r(14f)), s * .36f, 300)
        }
        Column(Modifier.padding(top = (lado + 7f).dp).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("${ts.size} canciones", 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1)
            T(ts.joinToString { it?.title ?: "" }, 13.5f * sk.tk, p.muted, lh = 1.25f, maxLines = 1)
        }
    }
}

/**
 * Las ondas de las canciones. Dos: la de una hacia arriba y la de la otra hacia abajo, que llegan cada una por su lado y encajan raya con
 * raya. Una, sola; más de dos, seguidas. En la carta de delante, una luz las recorre.
 */
@Composable
internal fun Ondas(sk: Skin, ids: List<String>, cols: List<Color>, junta: () -> Float, delante: Boolean, modifier: Modifier) {
    val medidas = Remix.medidas; val n = min(ids.size, cols.size); val fs = remember(ids, medidas) { ids.take(n).map { OndaDj(it, Analizador.get(Lib.byId(it))) } }; val s = pulso(delante, 1)
    Canvas(modifier) {
        val d = density; val w = size.width / d; val h = size.height / d; val j = junta(); val luz = (s() % 3.6f) / 2.4f * 1.5f - .25f; val y0 = h / 2
        fun raya(c: Color, x: Float, sube: Float, baja: Float, dy: Float) { val q = 1f - abs(x / w - luz) / .16f; drawRoundRect(c, Offset(x * d, (y0 - sube + dy) * d), Size(3 * d, (sube + baja) * d), CornerRadius(1.5f * d), alpha = ((if (delante && q > 0f) .68f + .32f * suave(q) else .68f) * (.35f + .65f * j)).coerceIn(0f, 1f)) }
        when {
            n == 2 -> { val total = floor((w - 3f) / 8f).toInt(); val pasa = (1f - j); for (k in 0..total) { val u = k / total.toFloat(); val e = (y0 - 1.5f); val va = fs[0].de(k, u) * e; val vb = fs[1].de(k, u) * e; raya(cols[0], k * 8f - pasa * 30f, va, va * .28f, -pasa * 7f); if (k < total) raya(cols[1], k * 8f + 4f + pasa * 30f, vb * .28f, vb, pasa * 7f) } }
            else -> { val total = floor((w - 3f) / 5f).toInt(); for (k in 0..total) { val u = k / total.toFloat() * n; val i = min(n - 1, u.toInt()); val v = u - i; val borde = if (n == 1) 1f else suave(min(v, 1 - v) * 7f + .3f); val a = fs[i].de(k, v) * (y0 - 1.5f) * borde * (.4f + .6f * j); raya(cols[i], k * 5f, max(1.5f, a), max(1.5f, a), 0f) } }
        }
    }
}

/** Mientras las busca: dos sitios vacíos que laten y los anillos, que se buscan. */
@Composable
private fun CartaBusca(sk: Skin, lado: Float, modifier: Modifier) {
    val p = sk.pal; val s = pulso(true, 1)
    Box(modifier.clip(sk.r(24f)).background(ink(.05f)).padding(14.dp), contentAlignment = Alignment.TopCenter) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in 0..1) Box(Modifier.size(lado.dp).graphicsLayer { alpha = .5f + .5f * sin(s() * 3.2f - i * 1.3f) }.clip(sk.r(16f)).background(ink(.1f))) }
        Box(Modifier.offset(y = (lado / 2 - 24f).dp)) { Anillos(p, p.accent, p.accent2) { .74f + .26f * sin(s() * 3.2f) } }
    }
}

// ================================================================ pedírselo con palabras, y el Estudio
/** Una barra para decirle algo a Nova. El botón, siempre a mano: sin escribir nada, también vale ([vacio]: su dibujo entonces). */
@Composable
internal fun Pidelo(sk: Skin, texto: String, cambia: (String) -> Unit, pista: String, dice: String, sitio: String, boton: String, que: String, vacio: Dibujo?, brilla: Boolean = false, manda: (String) -> Unit) {
    val p = sk.pal; val fm = LocalFocusManager.current; var dentro by remember { mutableStateOf(false) }; val hay = texto.isNotBlank()
    val luz = animateFloatAsState(if (dentro || brilla) 1f else 0f, tween(260), label = "foco"); val k = animateFloatAsState(if (hay || vacio == null) 1f else 0f, spring(dampingRatio = .7f, stiffness = 600f), label = "manda"); val color = animateFloatAsState(if (hay || vacio != null) 1f else 0f, tween(200), label = "color")
    fun va() { fm.clearFocus(); manda(texto.trim()) }
    Box(Modifier.fillMaxWidth().height(54.dp).spot(sitio).clip(CircleShape).background(ink(.085f)).drawBehind { val x = luz.value; if (x > 0f) { val w = 1.5f * density; drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), alpha = x, style = Stroke(w)) } }, contentAlignment = Alignment.CenterStart) {
        BasicTextField(texto, { cambia(it.take(200)); Mascota.tecla() }, Modifier.fillMaxWidth().fillMaxHeight().semantics { contentDescription = dice }.onFocusChanged { dentro = it.isFocused },
            singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { va() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(start = 22.dp, end = 60.dp), contentAlignment = Alignment.CenterStart) { if (texto.isEmpty()) T(pista, 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1); campo() } })
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp).size(44.dp).spot(boton).semantics { contentDescription = que; role = Role.Button }.press(.86f, enabled = hay || vacio != null, feel = true) { va() }.clip(CircleShape).background(ink(.06f)).aColor(p) { color.value }, contentAlignment = Alignment.Center) {
            if (vacio != null) Dibuja(vacio, 23f, p.onAccent, Modifier.graphicsLayer { val x = k.value; alpha = (1f - 1.6f * x).coerceIn(0f, 1f); val e = 1f - .4f * x; scaleX = e; scaleY = e; rotationZ = 60f * x })
            Dibuja(Dib.MANDA, 21f, if (hay) p.onAccent else p.muted, Modifier.graphicsLayer { val x = k.value; alpha = (1.6f * x - .6f).coerceIn(0f, 1f); scaleX = .6f + .4f * x; scaleY = scaleX; translationY = (1f - x) * 9 * density })
        }
    }
}

/** Montarlo tú, en el Estudio; y al lado, lo que dejaste a medias allí. */
@Composable
private fun AlEstudio(sk: Skin) {
    val p = sk.pal; @Suppress("UNUSED_VARIABLE") val pv = Cabina.projVer; val l = remember(pv) { Cabina.projects().take(8) }; var borra by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp).spot("remix-proyectos"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.spot("remix-cabina").semantics { role = Role.Button }.press(.96f, enabled = Remix.picked.size >= Cabina.MIN, feel = true) { Cabina.open(Remix.picked.toList()) }.height(46.dp).background(ink(.085f), CircleShape).padding(start = 14.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dibuja(Dib.ESTUDIO, 22f, p.accent); T("Montarlo yo en el Estudio", 15f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
        }
        l.forEachIndexed { k, x ->
            val id = Json.s(x["id"]); val nombre = Json.s(x["name"]).ifEmpty { "Proyecto" }; val sale = borra == id
            key(id) {
                Row(Modifier.height(46.dp).background(ink(.06f), CircleShape).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.spot("remix-proy-$k").semantics { contentDescription = "Abrir el proyecto $nombre"; role = Role.Button }.press(.97f, feel = true) { Cabina.load(id) }.fillMaxHeight(), contentAlignment = Alignment.CenterStart) { T(nombre, 14.5f * sk.tk, p.fg, Modifier.widthIn(max = 170.dp), weight = FontWeight.SemiBold, maxLines = 1) }
                    Box(Modifier.spot("remix-proy-borrar-$k").semantics { contentDescription = if (sale) "Borrarlo del todo" else "Borrar el proyecto $nombre"; role = Role.Button }.press(.9f, feel = true) { if (sale) { Cabina.delete(id); borra = "" } else borra = id }.height(46.dp).widthIn(min = 40.dp).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                        if (sale) T("Borrar", 14f * sk.tk, p.bad, Modifier.asoma(), weight = FontWeight.Bold, maxLines = 1) else Dibuja(Dib.QUITA, 16f, p.muted)
                    }
                }
            }
        }
    }
}

// ================================================================ abajo: los botones de cada momento
@Composable
private fun PieRemix(sk: Skin, lv: Int, fase: Int) {
    val m = RemixDuo; val n = Remix.picked.size; val mash = Remix.mashup
    @Suppress("UNUSED_VARIABLE") val v = Previa.ver
    if (fase == 2) { PieElige(sk, lv, m); return }
    if (fase == 1 && m.vacia) { BotonPie(sk, "Añadir música", "remix-anade", Modifier.fillMaxWidth(), true) { Ventanas.close("remix"); Biblio.pick() }; return }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (fase) {
            1 -> {
                BotonPie(sk, "Elegir yo", "remix-elijo") { m.eligeTu() }
                if (!mash) BotonPie(sk, "Siguiente", "remix-siguiente", Modifier.weight(1f), true, enabled = n > 0) { Remix.irPaso(2) }
                else if (Voces.ready()) BotonPie(sk, "Crear mashup", "mashup-crear", Modifier.weight(1f), true, enabled = n == 2, van = { if (n == 2) 1f else 0f }) { Remix.startMashup() }
                else {
                    val baja = Voces.state == "bajando" || Voces.state == "comprobando"; val van = animateFloatAsState(if (baja) Voces.prog.toFloat().coerceIn(0f, 1f) else 1f, tween(if (lv == 0) 0 else 400, easing = LinearEasing), label = "baja")
                    BotonPie(sk, if (Voces.state == "comprobando") "Comprobándolo…" else if (baja) "Descargando, ${(Voces.prog * 100).roundToInt()} %" else "Descargarlo, ${Voces.MB}\u00A0MB", "mashup-bajar", Modifier.weight(1f), true, enabled = !baja, van = { van.value }) { Voces.download() }
                }
            }
            3 -> BotonPie(sk, if (Remix.convierte(n)) "Convertir a ${Remix.persoTitulo()}" else "Crear remix, ${Remix.minutos().roundToInt()} min", "remix-crear", Modifier.weight(1f), true, enabled = n >= Remix.minNeed(), van = { if (n >= Remix.minNeed()) 1f else 0f }) { Remix.start() }
            4 -> {
                val e = Previa.estado; val lista = e == "lista" || Previa.activa(); val van = animateFloatAsState(if (lista) 1f else Remix.prog.coerceIn(0f, 1f), tween(if (lv == 0) 0 else 400, easing = LinearEasing), label = "van")
                BotonPie(sk, "Parar", "remix-parar") { Remix.cancel() }
                BotonPie(sk, if (!lista) "Preparándolo, ${(Remix.prog * 100).roundToInt()} %" else if (Previa.suena()) "Pausa" else if (e == "lista") "Escuchar ya" else "Seguir", "mezcla-previa", Modifier.weight(1f), true, enabled = lista, van = { van.value }) { Previa.alterna() }
            }
            else -> {
                val id = Remix.result; val suya = Bar.track?.id == id
                BotonPie(sk, if (Remix.lastMash != null) "Al revés" else "Otra versión", "remix-otra", enabled = Remix.lastIds.isNotEmpty()) { Remix.other() }
                BotonPie(sk, if (suya && Bar.playing) "Pausa" else if (suya && Bar.pos > 1) "Seguir" else "Escuchar", "remix-escuchar", Modifier.weight(1f), true, enabled = Lib.byId(id) != null) { Remix.play() }
            }
        }
    }
}
