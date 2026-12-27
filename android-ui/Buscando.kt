package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.DisposableEffect

/**
 * 9.0 beta 5 · «Buscar»: un solo campo para todo. Sin escribir, lo que se puede encender ya: lo último que buscaste, las radios (las tuyas y
 * por géneros), los vídeos que viste y lo que está por conseguir. Al escribir, el campo sube y debajo sale lo tuyo a cada letra y lo de
 * internet al parar. Tocar un renglón lo pone; a su derecha, un solo botón. (Lo de dentro, en Buscar.kt.)
 */
internal object Buscando {
    val explora = LazyListState(); val sale = LazyListState()
    /** Todos los géneros a la vista (si no, los ocho primeros). */
    var todos by mutableStateOf(false)
    val FICHAS = listOf("todo" to "Todo", "tuyas" to "Tuyas", "letras" to "Letras", "oir" to "Para oír ya", "radios" to "Radios", "youtube" to "YouTube")
    private val SIEMPRE = listOf("radios de jazz", "rock en español de los 80", "lo-fi para estudiar", "reguetón de 2010")
    /** Con qué probar: quien más escuchas y algunas cosas que quizá no se sabe que se pueden pedir. */
    fun ideas(): List<String> = Musica.artistas().filter { it.clave.isNotEmpty() && it.seg > 0 }.take(3).map { it.nombre } + SIEMPRE
}

/** Lo que ocupan arriba el título y el campo (o, buscando, el campo y las fichas), en dp. */
private const val ALTO = 122f
/** Lo que sube el campo al empezar a buscar, o al bajar por la pantalla. */
private const val SUBE = 54f

@Composable
fun BuscarScreen() {
    val sk = rememberSkin(); val lv = Mov.nivel(); val d = LocalDensity.current.density; val foco = remember { FocusRequester() }; val fm = LocalFocusManager.current
    Ver.mira(); val q = Buscar.q.trim(); val que = Rebusca.que(q); val activa = Buscar.activa
    val modo = when (que) { Rebusca.Que.ENLACE -> "enlace"; Rebusca.Que.BUSCA -> "sale"; else -> if (Buscar.foco) "escribe" else "explora" }
    val tracks = UiState.tracks; val firma = Buscar.firma(); val letras = Buscar.letrasVa
    LaunchedEffect(q, tracks, firma, letras) { if (que == Rebusca.Que.BUSCA) Buscar.mio = withContext(Dispatchers.Default) { Buscar.entre(q, tracks, firma) } }
    // (las letras se leen al ponerse a buscar, no por pasar por aquí)
    if (activa) LaunchedEffect(Store.letras) { Buscar.leeLetras() }
    DisposableEffect(Unit) { onDispose { Buscar.sueltaLetras() } }
    // tocar otra vez «Buscar» abajo: a escribir
    val otra = remember { intArrayOf(Canta.otraVez) }; LaunchedEffect(Canta.otraVez) { if (Canta.otraVez != otra[0]) { otra[0] = Canta.otraVez; try { foco.requestFocus() } catch (ignored: IllegalStateException) { } } }
    val x = animateFloatAsState(if (activa) 1f else 0f, tween(Mov.ms(lv, 320), easing = CURVA), label = "busca")
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(modo, Modifier.fillMaxSize(), transitionSpec = {
            val entra = fadeIn(tween(Mov.ms(lv, 240), Mov.ms(lv, 60))); val se = fadeOut(tween(Mov.ms(lv, 130)))
            (if (lv < 2) entra togetherWith se else (entra + slideInVertically(tween(Mov.ms(lv, 340), easing = CURVA)) { (Mov.dist(lv, 22f) * d).roundToInt() }) togetherWith se).using(null)
        }, label = "modo") { m ->
            when (m) {
                "explora" -> Explora(sk, lv)
                "escribe" -> Escribe(sk)
                "enlace" -> Enlazado(sk)
                else -> Sale(sk, lv)
            }
        }
        Arriba(sk, modo, { x.value }, { if (modo == "explora") sube(Buscando.explora, d) else 0f }, { when (modo) { "sale" -> Buscando.sale.subida(d); "explora" -> sube(Buscando.explora, d); else -> 0f } }, foco)
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
    // (al mover la lista con lo escrito ya puesto, el teclado estorba)
    val mueve = Buscando.sale.isScrollInProgress; LaunchedEffect(mueve) { if (mueve && Buscar.foco && Buscar.q.isNotBlank()) fm.clearFocus() }
}
/** Cuánto ha subido el campo por haber bajado la lista, de 0 a 1. */
private fun sube(l: LazyListState, d: Float): Float = if (l.firstVisibleItemIndex > 0) 1f else min(1f, l.firstVisibleItemScrollOffset / (SUBE * d))

// ================================================================ arriba
@Composable
private fun Arriba(sk: Skin, modo: String, x: () -> Float, sube: () -> Float, s: () -> Float, foco: FocusRequester) {
    val p = sk.pal; val fichas = modo == "sale"
    Box(Modifier.fillMaxWidth().height(ALTO.dp).drawBehind {
        val v = s().coerceIn(0f, 1f); if (v > 0f) { val lleno = (if (fichas) 112 else 60) * density; val al = lleno + 16 * density; drawRect(Brush.verticalGradient(0f to p.bg, lleno / al to p.bg, 1f to p.bg.copy(alpha = 0f), endY = al), size = Size(size.width, al), alpha = v) }
    }) {
        Box(Modifier.height(60.dp).padding(start = 20.dp).graphicsLayer { val v = max(x(), sube()); alpha = max(0f, 1f - 1.7f * v); translationY = -SUBE * .6f * v * density }, contentAlignment = Alignment.CenterStart) {
            T("Buscar", 27f * min(sk.tk, 1.15f), p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.045f, maxLines = 1, brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .05f to p.fg, .5f to p.accent, 1f to p.accent2) })
        }
        Campo9(sk, foco, x, Modifier.padding(horizontal = 16.dp).offset { IntOffset(0, ((60 - SUBE * max(x(), sube())) * density).roundToInt()) })
        if (fichas) Fichitas(Buscando.FICHAS, Buscar.ficha, sk, "busca", Modifier.padding(top = 66.dp).graphicsLayer { val v = x(); alpha = v; translationY = 14 * (1f - v) * density }) { Buscar.mira(it) }
    }
}

/** Donde se escribe: la lupa se vuelve la flecha de salir, y a su alrededor gira algo mientras se busca fuera. */
@Composable
private fun Campo9(sk: Skin, foco: FocusRequester, x: () -> Float, modifier: Modifier) {
    val p = sk.pal; val fm = LocalFocusManager.current; val activa = Buscar.activa; val hay = Buscar.q.isNotEmpty(); val luz = enciende(Buscar.foco)
    var v by remember { mutableStateOf(TextFieldValue(Buscar.q, TextRange(Buscar.q.length))) }; if (v.text != Buscar.q) v = TextFieldValue(Buscar.q, TextRange(Buscar.q.length))
    // (el teclado se ha ido con «atrás»: ya no se escribe)
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (teclado) hubo = true else if (hubo) { hubo = false; fm.clearFocus() } }
    LaunchedEffect(Buscar.foco) { if (!Buscar.foco) fm.clearFocus() }
    val busca = hay && (Buscar.oir.va.isNotEmpty() || Buscar.emisoras.va.isNotEmpty() || Buscar.ideas.va.isNotEmpty() || Tubo.search?.loading == true); val gira = enciende(busca, 260); val s = pulso(busca, 2)
    Box(modifier.fillMaxWidth().height(52.dp).spot("busca-campo").clip(CircleShape).background(p.bg.copy(alpha = .55f)).background(ink(.1f)).drawBehind {
        val k = luz.value; if (k > 0f) { val w = 1.5f * density; drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), alpha = k, style = Stroke(w)) }
    }) {
        BasicTextField(v, { v = it; Buscar.escribe(it.text) }, Modifier.fillMaxSize().focusRequester(foco).onFocusChanged { Buscar.foco = it.isFocused }.semantics { contentDescription = "Buscar canciones, letras, radios y vídeos" }, singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fm.clearFocus(); Buscar.ya() }),
            decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(start = 52.dp, end = 50.dp), contentAlignment = Alignment.CenterStart) { if (!hay) Reclamo(sk); campo() } })
        Box(Modifier.padding(start = 4.dp).align(Alignment.CenterStart), contentAlignment = Alignment.Center) {
            Spacer(Modifier.size(36.dp).drawBehind { val k = gira.value; if (k > 0f) { val w = 2f * density; val a = s() * 300f; rotate(a) { drawArc(Brush.sweepGradient(0f to p.accent.copy(alpha = 0f), .5f to p.accent2, 1f to p.accent2), 0f, 180f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), alpha = k, style = Stroke(w, cap = StrokeCap.Round)) } } })
            Box(Modifier.graphicsLayer { val k = x(); alpha = 1f - k; rotationZ = 60 * k; scaleX = 1f - .3f * k; scaleY = scaleX }) { Dibuja(Dib.BUSCAR, 21f, p.muted) }
            Box(Modifier.graphicsLayer { val k = x(); alpha = k; rotationZ = -60 * (1f - k); scaleX = .7f + .3f * k; scaleY = scaleX }) { Dibuja(Dib.ATRAS, 21f, p.fg) }
            Redondo(Dibujo(""), if (activa) "Dejar de buscar" else "Buscar", Color.Transparent, "busca-atras") { if (!Buscar.cierra()) try { foco.requestFocus() } catch (ignored: IllegalStateException) { } }
        }
        if (hay) Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).asoma()) { Redondo(Dib.QUITA, "Borrar lo escrito", p.muted, "busca-borra", 19f) { Buscar.escribe(""); try { foco.requestFocus() } catch (ignored: IllegalStateException) { } } }
    }
}
private val RECLAMOS = listOf("Una canción o un artista", "Un trozo de la letra", "Una radio", "Un enlace de YouTube")
/** Lo que se puede escribir, una cosa detrás de otra (una vuelta; luego, quieto). */
@Composable
private fun Reclamo(sk: Skin) {
    val p = sk.pal; val lv = Mov.nivel(); var i by remember { mutableIntStateOf(0) }
    if (lv > 0 && !Buscar.foco) LaunchedEffect(Unit) { repeat(RECLAMOS.size) { reposa(2800); i = (i + 1) % RECLAMOS.size } }
    AnimatedContent(if (Buscar.foco) -1 else i, transitionSpec = { ((slideInVertically(tween(Mov.ms(lv, 380), easing = CURVA)) { it * 3 / 4 } + fadeIn(tween(Mov.ms(lv, 300)))) togetherWith (slideOutVertically(tween(Mov.ms(lv, 300), easing = CURVA)) { -it * 3 / 4 } + fadeOut(tween(Mov.ms(lv, 180))))).using(null) }, label = "reclamo") {
        T(RECLAMOS.getOrElse(it) { "Canción, letra, radio o enlace" }, 16f * sk.tk, p.muted, Modifier.clearAndSetSemantics { }, weight = FontWeight.Medium, maxLines = 1)
    }
}

// ================================================================ sin escribir nada
@Composable
private fun Explora(sk: Skin, lv: Int) {
    Ver.mira(); val p = sk.pal; val n = Ver.n; val ultimas = remember(n) { Libreta.buscadas(8) }; val favs = remember(n) { Buscar.favs().map { Buscar.station(it) } }; val videos = remember(n) { Tubo.recent() }; val faltan = remember(n) { Deseos.all().size }
    val suena = UiState.nowId; val deGenero = if (suena.startsWith("rb:") && Buscar.radio.list?.any { it.id == suena } == true) Buscar.rTag() else null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val col = max(2, ((maxWidth.value - 30) / 190).toInt()); val gen = if (Buscando.todos) Rebusca.GENEROS else Rebusca.GENEROS.take(8)
        LazyColumn(Modifier.fillMaxSize(), Buscando.explora, PaddingValues(top = (ALTO + 4).dp, bottom = Tubo.viewBottom() + 16.dp)) {
            item("#arriba") { }
            if (ultimas.isNotEmpty()) item("#ultimas") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Dibuja(Dib.ANTES, 19f, p.muted, Modifier.padding(end = 3.dp))
                    ultimas.forEachIndexed { i, a -> key(a.k) { Chapita(a.t, sk, "busca-r-$i", Modifier.cascade(i)) { Buscar.otraVez(a.t) } } }
                }
            }
            item("#radios") {
                Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(start = 20.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Titular("Radios", sk, tam = 20f) }; Pais(sk)
                }
            }
            if (favs.isNotEmpty()) item("#mias") {
                LazyRow(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                    items(favs.size, { favs[it].id }) { i -> Emisorita(favs[i], favs[i].id == suena, sk, "busca-f-$i", (if (lv == 0) Modifier else Modifier.animateItem()).cascade(i)) { Buscar.playStation(favs[i].id, favs) } }
                }
            }
            val filas = gen.chunked(col)
            items(filas.size, { "g:" + filas[it][0].id }, { "genero" }) { i ->
                Row((if (lv == 0) Modifier else Modifier.animateItem()).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                    filas[i].forEachIndexed { j, g -> Losa(g, g.id == deGenero, sk, "busca-g-${g.id.ifEmpty { "todas" }}", Modifier.weight(1f).cascade(if (i < 5) i * col + j else 0)) { Buscar.abreGenero(g.id) } }
                    repeat(col - filas[i].size) { Spacer(Modifier.weight(1f)) }
                }
            }
            item("#todos") { Ancho(if (Buscando.todos) "Ver menos géneros" else "Ver todos los géneros", sk, Modifier.then(if (lv == 0) Modifier else Modifier.animateItem()).padding(horizontal = 20.dp).padding(top = 2.dp).fillMaxWidth().spot("busca-generos"), alto = 48f, fondo = ink(.08f)) { Buscando.todos = !Buscando.todos } }
            if (videos.isNotEmpty()) {
                item("#videos") { Titulillo("Vídeos que viste", sk, Modifier.padding(top = 20.dp)) }
                item("#vistos") {
                    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(videos.size, { Json.s(videos[it]["id"]) + "|" + Json.s(videos[it]["list"]) }) { i -> val r = videos[i]; val id = Json.s(r["id"]); val v = Tubo.V(id, Json.s(r["list"]), Json.s(r["title"]), Json.s(r["author"]), thumb = miniatura(id)); Visto9(v, sk, "busca-h-$i", Modifier.cascade(i)) { Tubo.playV(v, "now"); Ventanas.open("np") } }
                    }
                }
            }
            if (faltan > 0) item("#faltan") {
                Row(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp).fillMaxWidth().heightIn(min = 64.dp).spot("busca-conseguir").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Ventanas.open("conseguir") }.recuadro(sk).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Dibuja(Dib.BAJAR, 22f, p.accent)
                    Column(Modifier.weight(1f)) { T("Por conseguir", 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T(if (faltan == 1) "Una canción que quieres tener" else "$faltan canciones que quieres tener", 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1) }
                    Dibuja(Dib.SIGUE, 20f, p.muted)
                }
            }
        }
    }
}
internal fun miniatura(id: String): String = if (id.isEmpty()) "" else "https://i.ytimg.com/vi/$id/mqdefault.jpg"

/** Un trozo de texto que se toca (lo último buscado, algo con que probar). */
@Composable
private fun Chapita(texto: String, sk: Skin, sitio: String, modifier: Modifier = Modifier, toca: () -> Unit) =
    Box(modifier.height(44.dp).spot(sitio).semantics { role = Role.Button }.press(feel = true, onClick = toca).padding(vertical = 3.dp).clip(CircleShape).background(ink(.08f)).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) { T(texto, 14.5f * sk.tk, sk.pal.fg, Modifier.widthIn(max = 220.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1) }

/** De qué país son las radios. */
@Composable
internal fun Pais(sk: Skin) { Ver.mira(); Ordenar(Buscar.CC, Buscar.rCC(), sk, "busca-pais", "País") { Buscar.setCC(it) } }

/** Un género de radio: su color y un sistema pequeño de órbitas con su planeta, que da vueltas si suena una de las suyas. */
@Composable
private fun Losa(g: Genero9, suena: Boolean, sk: Skin, sitio: String, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal; val s = pulso(suena, 2); val lv = Mov.nivel(); val abre = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(Unit) { abre.animateTo(1f, tween(Mov.ms(lv, 1100), easing = CURVA)) }
    val a = if (g.id.isEmpty()) p.accent else hsl(g.tono, .7f, if (p.light) .55f else .46f); val b = if (g.id.isEmpty()) p.accent2 else hsl(g.tono - 36f, .74f, if (p.light) .42f else .24f); val azar = remember(g.id) { (g.nombre.hashCode() and 0xff) / 255f }
    Box(modifier.height(82.dp).spot(sitio).semantics(mergeDescendants = true) { contentDescription = "Radios: ${g.nombre}"; role = Role.Button; selected = suena }.press(.96f, feel = true, onClick = toca).clip(sk.r(18f)).drawWithCache {
        val f = density; val fondo = cssLinear(125f, size, 0f to a, 1f to b); val c = Offset(size.width - 34 * f, size.height - 27 * f); val luz = Brush.radialGradient(0f to Color.White.copy(alpha = .3f), 1f to Color.White.copy(alpha = 0f), center = c, radius = 74 * f); val fino = Stroke(1.4f * f)
        onDrawBehind {
            drawRect(fondo); drawRect(luz); val x = abre.value
            for (i in 1..4) drawCircle(Color.White, 13.5f * i * f * (.5f + .5f * x), c, alpha = (.46f - .09f * i) * x, style = fino)
            drawCircle(Color.White, 4.5f * f * x, c, alpha = .92f)
            // (quietos, donde no tapan el nombre)
            for (i in 0..1) { val r = 13.5f * (2 + i) * f * (.5f + .5f * x); val an = (if (i == 0) 2.25f + 1.2f * azar else -1.35f + .6f * azar) - (1f - x) * 1.6f + s() * (if (i == 0) .9f else -.55f); drawCircle(Color.White, (3.6f - i * .9f) * f, Offset(c.x + r * kotlin.math.cos(an), c.y + r * kotlin.math.sin(an)), alpha = x) }
        }
    }.padding(horizontal = 15.dp, vertical = 13.dp)) { T(g.nombre, 17f * min(sk.tk, 1.15f), Color.White, Modifier.clearAndSetSemantics { }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f, maxLines = 1) }
}

/** El dibujo de una emisora: su logo sobre blanco o, si no tiene (o no llega), su inicial sobre su color. */
@Composable
internal fun Logotipo(t: Track, sk: Skin, lado: Float, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { lado.dp.roundToPx() }; if (t.art.isNotEmpty()) LaunchedEffect(t.art) { NetImg.want(t.art, px) }
    val bmp = NetImg.got[t.art]; val h = remember(t.id) { ((t.title.hashCode() % 360) + 360) % 360f }; val luz = revela(t.art, bmp != null)
    val sello = remember(bmp) { bmp?.let { b -> val c = IntArray(1); Rebusca.sello(b.width, b.height) { x, y -> b.readPixels(c, x, y, 1, 1); c[0] } } }
    Box(modifier.size(lado.dp).clip(CircleShape).drawBehind { drawRect(cssLinear(135f, size, 0f to hsl(h, .62f, .5f), 1f to hsl(h - 40f, .66f, .28f))) }, contentAlignment = Alignment.Center) {
        if (bmp == null || luz.falta) T(t.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "♪", lado * .4f, Color.White, family = sk.display, weight = sk.displayBold, lh = 1f)
        if (bmp != null && sello != null) Image(bmp, null, Modifier.fillMaxSize().revelado(luz).background(Color(sello.fondo)).padding((lado * (1f - sello.parte) / 2).dp), contentScale = if (sello.parte == 1f) ContentScale.Crop else ContentScale.Fit)
    }
}
/** Una de tus radios: su logo en redondo, con su órbita encendida mientras suena. */
@Composable
private fun Emisorita(t: Track, suena: Boolean, sk: Skin, sitio: String, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal; val luz = enciende(suena, 320); val s = pulso(suena, 1)
    Column(modifier.width(82.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button; selected = suena }.press(.95f, feel = true, onClick = toca).padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(70.dp).drawBehind {
            val w = 2.2f * density; val r = size.width / 2 - w; drawCircle(ink(.12f), r, style = Stroke(w)); val v = luz.value
            if (v > 0f) { drawCircle(Brush.sweepGradient(0f to p.accent, .5f to p.accent2, 1f to p.accent), r, style = Stroke(w), alpha = v); val an = s() * 1.4f - 1.2f; drawCircle(p.accent2, 4.6f * density, Offset(center.x + r * kotlin.math.cos(an), center.y + r * kotlin.math.sin(an)), alpha = v) }
        }.padding(6.dp)) { Logotipo(t, sk, 58f) }
        T(t.title, 13f * sk.tk, if (suena) p.accent else p.fg, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 2, align = TextAlign.Center)
    }
}
/** La imagen de un vídeo, a 16:9, con su triángulo. */
@Composable
internal fun Miniatura(url: String, sk: Skin, modifier: Modifier, ancho: Float, radio: Float = 10f) {
    val px = with(LocalDensity.current) { (ancho * 9 / 16).dp.roundToPx() }; if (url.isNotEmpty()) LaunchedEffect(url) { NetImg.want(url, px) }
    val bmp = NetImg.got[url]; val luz = revela(url, bmp != null)
    Box(modifier.clip(sk.r(radio)).background(Color(0xFF1C1630)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize().revelado(luz), contentScale = ContentScale.Crop)
        else Dibuja(Dib.PLAY, ancho * .18f, Color(0x80FFFFFF))
    }
}
@Composable
private fun Visto9(v: Tubo.V, sk: Skin, sitio: String, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal
    Column(modifier.width(176.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.97f, feel = true, onClick = toca)) {
        Miniatura(v.thumb, sk, Modifier.size(176.dp, 99.dp), 176f, 14f)
        T(v.title.ifEmpty { if (v.id.isEmpty()) "Lista de YouTube" else "Vídeo de YouTube" }, 14.5f * sk.tk, p.fg, Modifier.padding(top = 8.dp), weight = FontWeight.Bold, lh = 1.28f, maxLines = 2)
        if (v.author.isNotEmpty()) T(v.author, 13f * sk.tk, p.muted, Modifier.padding(top = 1.dp), lh = 1.35f, maxLines = 1)
    }
}

// ================================================================ a punto de escribir
@Composable
private fun Escribe(sk: Skin) {
    Ver.mira(); val p = sk.pal; val n = Ver.n; val ultimas = remember(n) { Libreta.buscadas(12) }; val ideas = remember { Buscando.ideas() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 70.dp, bottom = Tubo.viewBottom() + 16.dp)) {
        if (ultimas.isNotEmpty()) {
            item("#ultimas") { Titulillo("Lo último", sk) }
            items(ultimas.size, { ultimas[it].k }) { i ->
                val a = ultimas[i]
                Row((if (Mov.nivel() == 0) Modifier else Modifier.animateItem()).fillMaxWidth().height(50.dp).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).height(50.dp).spot("busca-u-$i").semantics(mergeDescendants = true) { role = Role.Button }.press(.985f, feel = true) { Buscar.otraVez(a.t) }.padding(start = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Dibuja(Dib.ANTES, 20f, p.muted); T(a.t, 16f * sk.tk, p.fg, weight = FontWeight.Medium, maxLines = 1) }
                    Redondo(Dib.QUITA, "Olvidar «${a.t}»", p.muted, "busca-u-$i-fuera", 16f) { Libreta.olvidaBusqueda(a.k) }
                }
            }
        }
        item("#prueba") {
            Titulillo("Prueba con", sk, Modifier.padding(top = if (ultimas.isEmpty()) 0.dp else 10.dp))
            HFlow(8.dp, 2.dp, Modifier.padding(horizontal = 20.dp).padding(top = 4.dp)) { ideas.forEachIndexed { i, x -> Chapita(x, sk, "busca-p-$i") { Buscar.otraVez(x) } } }
            T("También la encuentro por un trozo de su letra. Y si pegas un enlace de YouTube, te lo pongo.", 14.5f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp).padding(top = 16.dp), lh = 1.45f)
        }
    }
}

// ================================================================ un enlace pegado
@Composable
private fun Enlazado(sk: Skin) {
    Ver.mira(); val p = sk.pal; val v = remember(Buscar.q) { Buscar.video() }; val fm = LocalFocusManager.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 78.dp, bottom = Tubo.viewBottom())) {
        if (v == null) { Vacio9("Ese enlace no es de YouTube", "Aquí se pueden pegar enlaces de vídeos y de listas de YouTube. Para lo demás, escribe el nombre.", sk, dib = Dib.BUSCAR); return@Column }
        val t = remember(v.id, v.list) { Tubo.track(v) }
        Column(Modifier.padding(horizontal = 20.dp).widthIn(max = 520.dp)) {
            Miniatura(v.thumb, sk, Modifier.fillMaxWidth().aspectRatio(16f / 9f).brota(), 360f, 18f)
            T(t.title, 18f * sk.tk, p.fg, Modifier.padding(top = 14.dp).brota(1), weight = FontWeight.Bold, lh = 1.3f, maxLines = 2)
            T(t.artist, 14.5f * sk.tk, p.muted, Modifier.brota(2), lh = 1.4f, maxLines = 1)
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().brota(3), Arrangement.spacedBy(10.dp)) {
                BotonDib("Ver ahora", Dib.PLAY, sk, "busca-ve", Modifier.weight(1f), true) { fm.clearFocus(); Buscar.enlace("now") }
                BotonDib("Después", Dib.SUMA, sk, "busca-despues", Modifier.weight(1f)) { fm.clearFocus(); Buscar.enlace("next") }
            }
        }
    }
}

// ================================================================ lo que sale
@Composable
private fun Sale(sk: Skin, lv: Int) {
    Ver.mira(); val q = Buscar.q.trim(); val f = Buscar.ficha; val l = Buscando.sale; val m = Buscar.mio; val n = Ver.n
    // (al cambiar lo escrito o lo que se mira, desde arriba)
    val antes = remember { arrayOf(q, f) }
    if (antes[0] != q || antes[1] != f) { if (antes[1] != f) Cascada.enter(); antes[0] = q; antes[1] = f; if (l.firstVisibleItemIndex > 0 || l.firstVisibleItemScrollOffset > 0) l.requestScrollToItem(0) }
    val red = remember(n, q) { Online.on() }; val deseos = remember(n) { Deseos.llaves() }; val fm = LocalFocusManager.current; val v = Vista9(sk, q, lv, red, deseos) { fm.clearFocus(); Buscar.apunta() }
    LazyColumn(Modifier.fillMaxSize(), l, PaddingValues(top = (ALTO + 2).dp, bottom = Tubo.viewBottom() + 16.dp)) {
        item("#arriba") { }   // (la lista se queda con el primero que se ve: con este, lo que llega después encima de lo demás no se queda escondido)
        when (f) {
            "tuyas" -> tuyas(v, m, false)
            "letras" -> { versos(v, m, false); item("#cosecha") { DeLetras(sk) } }
            "oir" -> muestras(v, false)
            "radios" -> emisoras(v, false)
            "youtube" -> videos(v, false)
            else -> {
                if (m != null && m.t.vacio && nadaFuera(red)) item("#nada") { Vacio9("Nada con «${q.take(24)}»", if (red) "Prueba con menos letras o con otra palabra." else "Sin conexión solo puedo buscar en tu música, y ahí no está.", sk, dib = Dib.BUSCAR) }
                tuyas(v, m, true); versos(v, m, true)
                if (red) { muestras(v, true); emisoras(v, true); videos(v, true); ideas(v) }
                else item("#red") { T("Sin conexión: solo busco en tu música.", 14.5f * sk.tk, sk.pal.muted, Modifier.padding(horizontal = 20.dp, vertical = 14.dp), lh = 1.4f) }
            }
        }
    }
}
private fun nadaFuera(red: Boolean): Boolean = !red || Buscar.oir.let { it.de.isNotEmpty() && it.va.isEmpty() && it.l.isEmpty() } && Buscar.emisoras.let { it.va.isEmpty() && it.l.isEmpty() }

/** Lo que necesitan todos los trozos de lo que sale. [usa]: se ha tocado algo de lo encontrado (se va el teclado y se recuerda la búsqueda). */
private class Vista9(val sk: Skin, val q: String, val lv: Int, val red: Boolean, val deseos: Set<String>, val usa: () -> Unit)
@Composable
private fun LazyItemScope.mueve(v: Vista9, i: Int): Modifier = (if (v.lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(v.lv, 220)), if (v.lv == 1) null else tween(Mov.ms(v.lv, 320), easing = CURVA), tween(Mov.ms(v.lv, 120)))).cascade(i)
private fun LazyListScope.titulo(v: Vista9, clave: String, texto: String, ver: String = "", ficha: String = "") = item("#$clave", "titulo") { Titulillo(texto, v.sk, mueve(v, 0).padding(top = 6.dp), ver, "busca-ver-$clave") { Buscar.mira(ficha) } }
/** Mientras llega algo por primera vez, su hueco: así lo de debajo no salta. */
private fun LazyListScope.huecos(v: Vista9, clave: String, n: Int, redondo: Boolean = false) = items(n, { "$clave-hueco-$it" }, { "hueco" }) { i -> Espera9(v.sk, i, redondo, mueve(v, i)) }

// ---------------------------------------------------------------- en tu música
private fun LazyListScope.tuyas(v: Vista9, m: Buscar.Mio?, todo: Boolean) {
    if (m == null) return
    val mo = if (todo) m.t.asoman(3) else m.t.montones; val c = if (todo) m.filas.take(4) else m.filas
    if (mo.isEmpty() && c.isEmpty()) { if (!todo && m.q == v.q) item("#nada") { Vacio9("No lo tienes", "Ninguna canción, artista, disco ni lista tuya se llama así.", v.sk, dib = Dib.MUSICA) }; return }
    if (todo) titulo(v, "tuyas", "En tu música", if (m.t.montones.size + m.filas.size > mo.size + c.size) "Ver todo" else "", "tuyas")
    else if (c.size > 1) item("#suena") { DosBotones(v.sk, "busca", Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)) { v.usa(); suenan(m.ids, it) } }
    items(mo.size, { "m:" + mo[it].tipo + mo[it].clave }, { "monton" }) { i -> FilaMonton(mo[i], v.sk, m.q, "busca-m-$i", mueve(v, i), v.usa) }
    items(c.size, { "t:" + c[it].id }, { "fila" }) { i -> val t = c[i]; FilaMusica(v.sk, t, t.id == UiState.nowId, "busca-mia-$i", mueve(v, mo.size + i), q = m.q) { v.usa(); if (todo) Buscar.playLib(t.id) else suenan(m.ids, false, i) } }
}
/** Un artista, un disco o una lista tuya: tocarlo lo abre; su triángulo, lo pone. */
@Composable
private fun FilaMonton(m: Monton, sk: Skin, q: String, sitio: String, modifier: Modifier, usa: () -> Unit) {
    val p = sk.pal; val suena = UiState.nowId.isNotEmpty() && UiState.nowId in m.ids; val forma = if (m.tipo == "artista") CircleShape else sk.r(if (m.tipo == "disco") 5f else 10f); val n = Discoteca.canciones(m.ids.size)
    Renglon9(sk, suena, sitio, modifier, m.tipo + m.clave, 50f, forma, { Caras(if (m.tipo == "artista" || m.tipo == "disco") m.caras.take(1) else m.caras, m.nombre, tonoDe(m), sk, Modifier.size(50.dp).clip(forma), 50f) },
        fin = { Redondo(Dib.PLAY, "Reproducir ${m.nombre}", p.accent, "$sitio-toca", 22f) { usa(); Montones.suena(m, false) } }, toca = { usa(); Montones.abre(m) }) {
        Resalta(m.nombre, q, 16f * sk.tk, if (suena) p.accent else p.fg, sk, weight = FontWeight.Bold)
        T(when (m.tipo) { "artista" -> "Artista, $n"; "disco" -> "Disco de ${m.sub}, $n"; "nova" -> "Lista de ${Nova.name()}, $n"; else -> "Lista tuya, $n" }, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
    }
}

// ---------------------------------------------------------------- en la letra
private fun LazyListScope.versos(v: Vista9, m: Buscar.Mio?, todo: Boolean) {
    if (m == null) return
    val l = if (todo) m.t.versosSin(m.ids.take(4)) else m.t.versos; val ve = if (todo) l.take(3) else l
    if (ve.isEmpty()) { if (!todo && m.q == v.q) item("#nada") { Vacio9("Ninguna letra lo dice", "Escribe unas cuantas palabras seguidas de la canción, como las recuerdes.", v.sk, dib = Dib.CANTA) }; return }
    if (todo) titulo(v, "letras", "En la letra", if (l.size > ve.size) "Ver las ${l.size}" else "", "letras")
    items(ve.size, { "v:" + ve[it].id }, { "verso" }) { i -> FilaVerso(ve[i], v.sk, m.q, "busca-v-$i", mueve(v, i), v.usa) }
}
/** Un verso que dice lo escrito, y de qué canción es: tocarlo la pone desde ahí. */
@Composable
private fun FilaVerso(e: Hallar.EnLetra, sk: Skin, q: String, sitio: String, modifier: Modifier, usa: () -> Unit) {
    val p = sk.pal; val t = remember(e.id) { Lib.byId(e.id)?.let { Player.uiTrack(it) } } ?: return; val suena = t.id == UiState.nowId
    Renglon9(sk, suena, sitio, modifier, e.id, cara = { Cover(t, sk, 50f, 10f) }, fin = { Redondo(Dib.MAS, "Más opciones de ${t.title}", p.muted, "$sitio-mas", 20f) { MenuCancion.open(t.id) } }, toca = { usa(); Buscar.playLib(t.id, max(0.0, e.t - 1.5)) }) {
        Resalta("«${e.verso}»", q, 15.5f * sk.tk, if (suena) p.accent else p.fg, sk, Modifier.padding(top = 7.dp), FontWeight.SemiBold, 1.32f, 2)
        T(t.title + (if (t.artist.isBlank()) "" else ", ${t.artist}") + (if (e.t > 0) ", ${reloj(e.t)}" else ""), 14f * sk.tk, p.muted, Modifier.padding(bottom = 7.dp), lh = 1.35f, maxLines = 1)
    }
}
/** En cuántas letras se ha mirado, y cómo traer las que faltan. */
@Composable
private fun DeLetras(sk: Skin) {
    Ver.mira(); val p = sk.pal; val va = Cosecha.va; val n = Buscar.letrasVa.let { Buscar.conLetra() }
    val faltan by produceState(-1, Store.letras, va == null) { value = withContext(Dispatchers.Default) { Cosecha.faltan().size } }
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp).fillMaxWidth().recuadro(sk).padding(18.dp)) {
        T(if (n == 0) "Aún no tengo ninguna letra" else if (n == 1) "He mirado en una letra" else "He mirado en $n letras", 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f)
        val dice = when { va != null -> if (va.total == 0) "Mirando cuáles faltan…" else "${va.hechas} de ${va.total}, y he encontrado ${va.halladas}"; faltan > 0 -> if (faltan == 1) "Falta buscar la de una canción. Vienen de LRCLIB, que es gratis." else "Falta buscar las de $faltan canciones. Vienen de LRCLIB, que es gratis."; faltan == 0 -> "Son todas las que hay de tus canciones."; else -> "" }
        T(dice, 14.5f * sk.tk, p.muted, Modifier.padding(top = 3.dp), lh = 1.42f, num = va != null)
        if (va != null) Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).drawBehind { val c = CornerRadius(size.height / 2); drawRoundRect(ink(.14f), cornerRadius = c); val k = if (va.total == 0) 0f else va.hechas / va.total.toFloat(); if (k > 0f) drawRoundRect(Brush.horizontalGradient(0f to p.accent, 1f to p.accent2), size = Size(max(size.height, size.width * k), size.height), cornerRadius = c) })
        if (va != null || faltan > 0) BotonAj(if (va != null) "Dejarlo" else if (faltan == 1) "Traerla" else "Traerlas ahora", sk, Modifier.padding(top = 14.dp).spot("busca-cosecha"), va == null) { if (va != null) Cosecha.para() else Cosecha.empieza() }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 44.dp).spot("busca-noche").semantics(mergeDescendants = true) { role = Role.Switch; stateDescription = if (Cosecha.deNoche()) "Activado" else "Desactivado" }.press(.99f, feel = true) { Ajustes.set("letrasNoche", !Cosecha.deNoche()) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            T("Traerlas por la noche, con el móvil cargando y wifi", 14.5f * sk.tk, p.fg, Modifier.weight(1f), lh = 1.38f); Interruptor(sk, Cosecha.deNoche(), ink(.2f))
        }
    }
}

// ---------------------------------------------------------------- muestras de internet
private fun LazyListScope.muestras(v: Vista9, todo: Boolean) {
    val o = Buscar.oir; val l = if (todo) o.l.take(4) else o.l
    if (l.isEmpty()) {
        if (o.va.isNotEmpty() || o.de.isEmpty() && o.err.isEmpty() && v.red && Rebusca.pide(v.q)) { if (todo) titulo(v, "oir", "Para oír ya"); huecos(v, "oir", if (todo) 3 else 7) }
        else if (!todo) item("#nada") { if (!v.red) SinRed(v.sk) else if (o.err.isNotEmpty()) Vacio9("No he podido conectar", "No me ha contestado nadie al buscar canciones en internet.", v.sk, dib = Dib.BUSCAR) { BotonAj("Probar otra vez", v.sk, Modifier.padding(top = 14.dp)) { Buscar.ya() } } else Vacio9("Nada fuera con «${v.q.take(24)}»", "Prueba con menos letras o con el nombre del artista.", v.sk, dib = Dib.BUSCAR) }
        return
    }
    if (todo) titulo(v, "oir", "Para oír ya", if (o.l.size > l.size) "Ver las ${o.l.size}" else "", "oir")
    else item("#suena") { Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 8.dp)) { BotonDib("Escuchar todas", Dib.PLAY, v.sk, "busca-toca-fuera", Modifier.fillMaxWidth(), true) { v.usa(); Buscar.playOnline(0) }; T("Un trozo de 30 segundos de cada una, de Deezer o Apple Music.", 13.5f * v.sk.tk, v.sk.pal.muted, Modifier.padding(top = 9.dp), lh = 1.4f) } }
    items(l.size, { "o:" + l[it].id }, { "fila" }) { i ->
        val t = l[i]; val u = remember(t.id, t.title) { Player.uiTrack(t) }; val ya = Deseos.llave(t.title, t.artist) in v.deseos
        FilaMusica(v.sk, u, t.id == UiState.nowId, "busca-o-$i", mueve(v, i), "30 s", q = v.q, fin = { Apunta(ya, t.title, v.sk, "busca-o-$i-mas") { v.usa(); Deseos.add(t.title, t.artist, t.album) } }) { v.usa(); Buscar.playOnline(i) }
    }
}
/** «+»: a «Por conseguir» (y, si ya está, su marca). */
@Composable
private fun Apunta(ya: Boolean, titulo: String, sk: Skin, sitio: String, toca: () -> Unit) {
    val p = sk.pal; val x = enciende(ya, 280, true)
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { val k = x.value.coerceIn(0f, 1f); alpha = 1f - k; rotationZ = 90 * k }) { Dibuja(Dib.SUMA, 22f, p.muted) }
        Box(Modifier.graphicsLayer { val k = x.value; alpha = k.coerceIn(0f, 1f); scaleX = k; scaleY = k }) { Dibuja(Dib.BIEN, 20f, p.accent, sw = 2.6f) }
        Redondo(Dibujo(""), if (ya) "«$titulo» ya está en Por conseguir" else "«$titulo», a Por conseguir", Color.Transparent, sitio) { if (!ya) { toca(); Nativo.toast("Apuntada en «Por conseguir»") } }
    }
}
@Composable
private fun SinRed(sk: Skin) = Vacio9("Sin conexión", "Esto se busca en internet, y ahora mismo no hay. Lo tuyo sigue en «Tuyas» y en «Letras».", sk, dib = Dib.RADIO)

// ---------------------------------------------------------------- radios
private fun LazyListScope.emisoras(v: Vista9, todo: Boolean) {
    val e = Buscar.emisoras; val l = if (todo) e.l.take(3) else e.l; val g = Rebusca.genero(v.q); val gen = Rebusca.GENEROS.firstOrNull { it.id == g }
    val espera = l.isEmpty() && (e.va.isNotEmpty() || e.de.isEmpty() && e.err.isEmpty() && v.red && Rebusca.pide(v.q))
    if (l.isEmpty() && gen == null && !espera) {
        if (!todo) item("#nada") { if (!v.red) SinRed(v.sk) else if (e.err.isNotEmpty()) Vacio9("Las radios no contestan", "El directorio de emisoras no responde ahora mismo. Tus radios del corazón siguen funcionando.", v.sk, dib = Dib.RADIO) { BotonAj("Probar otra vez", v.sk, Modifier.padding(top = 14.dp)) { Buscar.ya() } } else Vacio9("Ninguna radio se llama así", "Prueba con otro nombre, o elige un género al salir de la búsqueda.", v.sk, dib = Dib.RADIO) }
        return
    }
    if (todo) titulo(v, "radios", "Radios", if (e.l.size > l.size) "Ver las ${e.l.size}" else "", "radios")
    if (gen != null) item("#genero") {
        val p = v.sk.pal
        Renglon9(v.sk, false, "busca-genero", mueve(v, 0), "g:" + gen.id, cara = { Box(Modifier.size(50.dp).clip(CircleShape).drawBehind { drawRect(cssLinear(135f, size, 0f to hsl(gen.tono, .7f, .5f), 1f to hsl(gen.tono - 36f, .74f, .28f))) }, contentAlignment = Alignment.Center) { Dibuja(Dib.RADIO, 24f, Color.White) } },
            fin = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Dibuja(Dib.SIGUE, 20f, p.muted) } }, toca = { v.usa(); Buscar.abreGenero(gen.id) }) {
            T("Radios de ${enFrase(gen.nombre)}", 16f * v.sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T("Las más escuchadas", 14f * v.sk.tk, p.muted, lh = 1.35f, maxLines = 1)
        }
    }
    if (espera) huecos(v, "radio", if (todo) 2 else 7, true)
    items(l.size, { "e:" + l[it].id }, { "emisora" }) { i -> FilaEmisora(l[i], v.sk, v.q, "busca-e-$i", mueve(v, i)) { v.usa(); Buscar.playStation(l[i].id, e.l) } }
}
/** Una emisora: tocarla la sintoniza; el corazón la guarda entre las tuyas. */
@Composable
internal fun FilaEmisora(t: Track, sk: Skin, q: String, sitio: String, modifier: Modifier, toca: () -> Unit) {
    Ver.mira(); val p = sk.pal; val suena = t.id == UiState.nowId; val uuid = Json.s(t.extra["uuid"]); val n = Ver.n; val mia = remember(n, uuid) { Buscar.favs().any { Json.s(it["stationuuid"]) == uuid } }
    Renglon9(sk, suena, sitio, modifier, t.id, velo = CircleShape, cara = { Logotipo(t, sk, 50f) },
        fin = { Box(Modifier.size(44.dp).spot("$sitio-mia").semantics { contentDescription = if (mia) "Quitar ${t.title} de tus radios" else "${t.title}, a tus radios"; role = Role.Button }.press(.86f, feel = true) { Buscar.toggleFav(uuid) }, contentAlignment = Alignment.Center) { HeartIco(Dib.CORAZON, mia, t.id, 20f, p.accent, p.muted, 34f) } }, toca = toca) {
        Resalta(t.title, q, 16f * sk.tk, if (suena) p.accent else p.fg, sk, weight = FontWeight.Bold)
        val dice = Json.s(t.extra["dice"]); if (dice.isNotEmpty()) T(dice, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
    }
}

// ---------------------------------------------------------------- YouTube
private fun LazyListScope.videos(v: Vista9, todo: Boolean) {
    val s = Tubo.search?.takeIf { it.q == v.q || it.loading }; val r = s?.results ?: emptyList(); val clave = Tubo.key().isNotEmpty(); val fuera = { v.usa(); Nativo.openExternal("https://www.youtube.com/results?search_query=" + Online.enc(v.q)) }
    if (todo) {
        titulo(v, "youtube", "YouTube", if (r.size > 3) "Ver los ${r.size}" else "", "youtube")
        if (s?.loading == true && r.isEmpty()) huecos(v, "yt", 2)
        else if (r.isEmpty()) item("#yt-busca") { FilaIr("Buscar «${v.q}» en YouTube", if (clave) "" else "Se abre YouTube", Dib.BUSCAR, v.sk, "busca-yt", mueve(v, 0)) { if (clave) { v.usa(); Buscar.mira("youtube") } else fuera() } }
        items(min(3, r.size), { "y:" + r[it].id }, { "video" }) { i -> FilaVideo(r[i], v.sk, v.q, "busca-y-$i", mueve(v, i), v.usa) }
        return
    }
    if (!v.red) { item("#nada") { SinRed(v.sk) }; return }
    if (!clave) {
        item("#clave") {
            Vacio9("YouTube, sin salir de Órbita", "Para buscar vídeos aquí hace falta una clave gratuita de Google: te digo cómo sacarla, son cinco minutos. Sin clave, busca en YouTube y comparte el vídeo con Órbita, o pega aquí su enlace.", v.sk, dib = Dib.PLAY) {
                Row(Modifier.padding(top = 18.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { BotonDib("Abrir YouTube", Dib.BUSCAR, v.sk, "busca-yt", Modifier.weight(1f), true) { fuera() }; BotonDib("La clave", Dib.LLAVE, v.sk, "busca-clave", Modifier.weight(1f)) { v.usa(); Ventanas.open("claveyt") } }
            }
        }
        return
    }
    if (s?.loading == true && r.isEmpty()) huecos(v, "yt", 6)
    else if (r.isEmpty()) item("#nada") { Vacio9(if (s?.err.isNullOrEmpty()) "Ningún vídeo con «${v.q.take(24)}»" else "YouTube no me deja buscar", s?.err?.ifEmpty { null } ?: "Prueba con otras palabras.", v.sk, dib = Dib.PLAY) { if (!s?.err.isNullOrEmpty()) BotonAj("Cambiar la clave", v.sk, Modifier.padding(top = 14.dp).spot("busca-clave")) { v.usa(); Ventanas.open("claveyt") } } }
    items(r.size, { "y:" + r[it].id }, { "video" }) { i -> FilaVideo(r[i], v.sk, v.q, "busca-y-$i", mueve(v, i), v.usa) }
    if (r.isNotEmpty()) item("#yt-clave") { T("Cambiar la clave de YouTube", 14f * v.sk.tk, v.sk.pal.muted, Modifier.padding(start = 8.dp, top = 6.dp).spot("busca-clave").press(feel = true) { v.usa(); Ventanas.open("claveyt") }.padding(horizontal = 12.dp, vertical = 12.dp), weight = FontWeight.SemiBold) }
}
@Composable
private fun FilaVideo(v: Tubo.V, sk: Skin, q: String, sitio: String, modifier: Modifier, usa: () -> Unit) {
    val p = sk.pal; val suena = UiState.nowId == "yt:" + v.id
    Renglon9(sk, suena, sitio, modifier, v.id, 84f, sk.r(9f), { Miniatura(v.thumb.ifEmpty { miniatura(v.id) }, sk, Modifier.size(84.dp, 47.dp), 84f, 9f) },
        fin = { Redondo(Dib.SUMA, "«${v.title}», después de la que suena", p.muted, "$sitio-mas", 22f) { usa(); Tubo.playV(v, "next") } }, toca = { usa(); Tubo.playV(v, "now"); Ventanas.open("np") }) {
        Resalta(v.title, q, 15f * sk.tk, if (suena) p.accent else p.fg, sk, weight = FontWeight.Bold, lh = 1.27f, lineas = 2)
        T(v.author, 13.5f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
    }
}
/** Un renglón que lleva a otro sitio. */
@Composable
private fun FilaIr(texto: String, nota: String, dib: Dibujo, sk: Skin, sitio: String, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal
    Renglon9(sk, false, sitio, modifier, sitio, cara = { Box(Modifier.size(50.dp).background(ink(.08f), CircleShape), contentAlignment = Alignment.Center) { Dibuja(dib, 21f, p.fg) } }, fin = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Dibuja(Dib.SIGUE, 20f, p.muted) } }, toca = toca) {
        T(texto, 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1); if (nota.isNotEmpty()) T(nota, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
    }
}

// ---------------------------------------------------------------- ideas de Nova
private fun LazyListScope.ideas(v: Vista9) {
    if (!Ia.ready()) return
    val o = Buscar.ideas; val mias = o.de == v.q; val nova = Nova.name()
    if (o.va.isEmpty() && !mias) { item("#ideas-pide") { FilaIr("Que $nova piense en canciones así", "Con la IA", Dib.CHISPA, v.sk, "busca-ideas", mueve(v, 0)) { v.usa(); Buscar.ideas.busca(v.q) } }; return }
    titulo(v, "ideas", "Ideas de $nova")
    if (o.va.isNotEmpty() && !mias) { huecos(v, "idea", 3); return }
    items(o.l.size, { "i:$it" }, { "idea" }) { i ->
        val x = o.l[i]; val p = v.sk.pal; val tengo = remember(x) { Recos.inLibrary(x.title, x.artist) }; val ya = Deseos.llave(x.title, x.artist) in v.deseos
        Renglon9(v.sk, tengo != null && tengo.id == UiState.nowId, "busca-i-$i", mueve(v, i), x, cara = { if (tengo != null) Cover(Player.uiTrack(tengo), v.sk, 50f, 10f) else Box(Modifier.size(50.dp).background(ink(.08f), v.sk.r(10f)), contentAlignment = Alignment.Center) { if (Buscar.ideaVa == i) Trabajando(p.accent, p.accent2, Modifier.size(24.dp, 18.dp), 6) else T("${i + 1}", 18f, p.accent, family = v.sk.display, weight = v.sk.displayBold, num = true) } },
            fin = { if (tengo != null) Redondo(Dib.MAS, "Más opciones de ${x.title}", p.muted, "busca-i-$i-mas", 20f) { MenuCancion.open(tengo.id) } else Apunta(ya, x.title, v.sk, "busca-i-$i-mas") { v.usa(); Deseos.add(x.title, x.artist, x.why) } }, toca = { v.usa(); if (tengo != null) Buscar.playLib(tengo.id) else Buscar.oyeIdea(i) }) {
            T(x.title, 16f * v.sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T(listOf(x.artist, x.year, x.why).filter { it.isNotEmpty() }.joinToString(", "), 14f * v.sk.tk, p.muted, lh = 1.35f, maxLines = 2)
        }
    }
    val nota = Buscar.ideasNota.ifEmpty { if (o.l.isEmpty()) "No se me ocurre ninguna. Prueba con otras palabras." else "" }; if (nota.isNotEmpty()) item("#ideas-nota") { T(nota, 14f * v.sk.tk, v.sk.pal.muted, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), lh = 1.42f) }
}

/** El hueco de un renglón que está por llegar: late despacio. */
@Composable
internal fun Espera9(sk: Skin, i: Int, redondo: Boolean = false, modifier: Modifier = Modifier) {
    val s = pulso(true, 0); val forma: Shape = if (redondo) CircleShape else sk.r(10f)
    Row(modifier.fillMaxWidth().height(FILA.dp).padding(horizontal = 20.dp).graphicsLayer { alpha = .62f + .38f * kotlin.math.sin(s() * 3.2f - i * .7f) }, verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(50.dp).background(ink(.08f), forma)); Column(Modifier.padding(start = 13.dp)) { Spacer(Modifier.size((170 - i % 3 * 26).dp, 13.dp).background(ink(.09f), CircleShape)); Spacer(Modifier.padding(top = 9.dp).size((104 + i % 2 * 30).dp, 11.dp).background(ink(.06f), CircleShape)) }
    }
}
