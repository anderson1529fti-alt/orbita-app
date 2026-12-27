package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 9.0 beta 4 · «Elegir yo», igual en la Mezcla de DJ y en el Remix: tu música con las que más te gustan delante, un buscador y, en
 * cuanto eliges una, las que casan con ella. Quien lo usa ([MezclaDj], [RemixDuo]) dice cuántas caben y qué se hace con ellas.
 */
internal interface Elector {
    class Ficha(val id: String, val titulo: String, val artista: String, val busca: String)
    /** Cómo empiezan los nombres de sus sitios. */
    val sitio: String
    /** Lo que se dice debajo del título. */
    val pista: String
    /** El título, y a dónde lleva «atrás». */
    val titulo: String get() = "Elige tú"
    val vuelta: String get() = "Volver a lo que propone ${Nova.name()}"
    val minimo: Int
    val maximo: Int
    var busca: String
    /** Las elegidas, en su orden. */
    val mias: List<String>
    /** Todas las que se pueden poner. */
    val fichas: List<Ficha>
    /** Las que casan con la última elegida (y cuál es). */
    val casan: Pair<String, List<String>>
    /** El sitio de una de la lista («»: sin nombre). */
    fun fila(id: String): String = ""
    /** Lo que hace la elegida en el puesto [k], si cada una tiene su papel. */
    fun papel(k: Int): String = ""
    fun marca(id: String)
    fun listo()
    /** Deja de elegir (devuelve si se estaba eligiendo). */
    fun atras(): Boolean
}
/** Las fichas de [l], primero las que más te gustan. */
internal fun fichasDe(l: List<Track>, gusto: Map<String, Double>): List<Elector.Ficha> =
    l.sortedWith(compareByDescending<Track> { gusto[it.id] ?: 0.0 }.thenBy { it.title }).map { Elector.Ficha(it.id, it.title, it.artist, Biblio.norm(it.title + " " + it.artist)) }

@Composable
internal fun Eligiendo(sk: Skin, lv: Int, m: Elector) {
    val p = sk.pal; val foco = remember { FocusRequester() }; val q = Biblio.norm(m.busca)
    val lista = remember(m.fichas, q) { if (q.isBlank()) m.fichas else m.fichas.filter { q in it.busca } }
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) { Redondo(Dib.ATRAS, m.vuelta, p.fg, "${m.sitio}-atras") { m.atras() }; TitularCabe(m.titulo, sk, Modifier.padding(start = 4.dp).weight(1f)) }
        T(m.pista, 15f * sk.tk, p.muted, Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp), lh = 1.35f)
        Box(Modifier.padding(horizontal = 20.dp)) { Buscador(sk, foco, m.busca, { m.busca = it }, "Busca en tu música", "Buscar una canción tuya", "${m.sitio}-busca", ink(.06f)) }
        // (al irse, se va con lo que tenía)
        val hay = q.isBlank() && m.casan.second.isNotEmpty(); val casan = remember { arrayOf(m.casan) }; if (hay) casan[0] = m.casan
        AnimatedVisibility(hay, enter = fadeIn(tween(260)) + expandVertically(tween(Mov.ms(lv, 320), easing = CURVA)), exit = fadeOut(tween(160)) + shrinkVertically(tween(Mov.ms(lv, 240), easing = CURVA))) { Casan(sk, m, casan[0].first, casan[0].second) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).spot("${m.sitio}-lista"), contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp)) {
            items(lista, key = { it.id }) { f -> Elegible(sk, lv, m, f, m.mias.indexOf(f.id), Modifier.animateItem()) }
            if (lista.isEmpty() && m.fichas.isNotEmpty()) item("nada") { T("No encuentro ninguna con «${m.busca.trim()}».", 15f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) }
        }
    }
}

/** Las que irían bien con la última elegida. */
@Composable
private fun Casan(sk: Skin, m: Elector, de: String, van: List<String>) {
    val p = sk.pal; val sitio = rememberLazyListState(); LaunchedEffect(de) { sitio.scrollToItem(0) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        T("Casan con «${Lib.byId(de)?.title ?: ""}»", 15f * sk.tk, p.fg, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 9.dp).semantics { heading() }, weight = FontWeight.Bold, maxLines = 1)
        LazyRow(Modifier.fillMaxWidth().spot("${m.sitio}-casan"), sitio, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(van, key = { it }) { id ->
                val t = remember(id) { Lib.byId(id) }
                Row(Modifier.animateItem().semantics(mergeDescendants = true) { contentDescription = "Añadir ${t?.title}, ${t?.artist}"; role = Role.Button }.press(.95f, feel = true) { m.marca(id) }.height(44.dp).background(ink(.08f), CircleShape).padding(start = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    HCover(remember(id) { Inicio.cover(t) }, sk, Modifier.size(32.dp).clip(CircleShape), 13f); T(t?.title ?: "", 14.5f * sk.tk, p.fg, Modifier.widthIn(max = 170.dp), weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Elegible(sk: Skin, lv: Int, m: Elector, f: Elector.Ficha, n: Int, modifier: Modifier) {
    val p = sk.pal; val on = n >= 0; val x = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else 260, easing = REBOTE), label = "elegida"); val donde = remember(f.id) { m.fila(f.id) }
    Row(modifier.fillMaxWidth().then(if (donde.isEmpty()) Modifier else Modifier.spot(donde)).semantics(mergeDescendants = true) { contentDescription = "${f.titulo}, ${f.artista}" + (if (on) ", elegida" else ""); role = Role.Checkbox; selected = on }.press(.98f, feel = true) { m.marca(f.id) }.height(62.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        HCover(remember(f.id) { Inicio.cover(Lib.byId(f.id)) }, sk, Modifier.size(48.dp).clip(sk.r(10f)), 18f)
        Column(Modifier.weight(1f)) {
            T(f.titulo, 16f * sk.tk, if (on) p.accent else p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            T(f.artista, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
        }
        Box(Modifier.size(28.dp).border(1.5.dp, ink(.24f), CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { val v = x.value; alpha = v.coerceIn(0f, 1f); scaleX = .4f + .6f * v; scaleY = scaleX }.clip(CircleShape).aColor(p), contentAlignment = Alignment.Center) { if (on) T("${n + 1}", 14f, p.onAccent, weight = FontWeight.ExtraBold, lh = 1.2f, maxLines = 1) }
        }
    }
}

/** Las elegidas (tocar una la quita) y «Listo»: con pocas, un hueco para cada una; si caben muchas, en fila. */
@Composable
internal fun PieElige(sk: Skin, lv: Int, m: Elector) {
    val n = m.mias.size; val vale = n >= m.minimo
    val texto = if (n == 0) (if (m.minimo > 1) "Elige ${m.minimo}" else "Elige una") else if (!vale) "Una más" else if (m.maximo > 5) "Listo, $n" else "Listo"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val roles = m.papel(0).isNotEmpty(); val lado = if (roles || m.maximo > 5) 42f else ((maxWidth.value - 124f) / m.maximo - 6f).coerceIn(26f, 42f)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (m.maximo > 5) Puestas(sk, m, lado, Modifier.weight(1.15f))
            else for (k in 0 until m.maximo) {
                Hueco(sk, lv, m, m.mias.getOrNull(k), lado)
                if (roles) T(m.papel(k), 14f * sk.tk, sk.pal.muted, Modifier.padding(end = 6.dp), weight = FontWeight.SemiBold, maxLines = 1)
            }
            BotonPie(sk, texto, "${m.sitio}-listo", Modifier.padding(start = 4.dp).weight(1f), true, enabled = vale, van = { if (vale) 1f else 0f }) { m.listo() }
        }
    }
}
@Composable
private fun Hueco(sk: Skin, lv: Int, m: Elector, id: String?, lado: Float) = Box(Modifier.size(lado.dp).border(1.5.dp, ink(.16f), sk.r(9f)).animateContentSize(), contentAlignment = Alignment.Center) {
    AnimatedContent(id, transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith fadeOut(tween(140)) using null }, label = "hueco") { x ->
        if (x == null) Spacer(Modifier.fillMaxSize())
        else HCover(remember(x) { Inicio.cover(Lib.byId(x)) }, sk, Modifier.fillMaxSize().semantics { contentDescription = "Quitar ${Lib.byId(x)?.title}"; role = Role.Button }.press(.9f, feel = true) { m.marca(x) }.clip(sk.r(9f)), 15f)
    }
}
/** Las que lleves, una detrás de otra (la última, siempre a la vista). */
@Composable
private fun Puestas(sk: Skin, m: Elector, lado: Float, modifier: Modifier) {
    val sitio = rememberLazyListState(); val n = m.mias.size; LaunchedEffect(n) { if (n > 0) sitio.animateScrollToItem(n - 1) }
    LazyRow(modifier.height(lado.dp).spot("${m.sitio}-elegidas"), sitio, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(m.mias, key = { it }) { x -> HCover(remember(x) { Inicio.cover(Lib.byId(x)) }, sk, Modifier.animateItem().size(lado.dp).semantics { contentDescription = "Quitar ${Lib.byId(x)?.title}"; role = Role.Button }.press(.9f, feel = true) { m.marca(x) }.clip(sk.r(9f)), 15f) }
    }
}
