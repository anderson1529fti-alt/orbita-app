package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 9.0 beta 5 · La cola entera, en su hoja: la que suena y todo lo que viene. Tocar una salta a ella, la cruz la quita y con el asa se lleva a su
 * sitio; abajo, guardarla como lista o vaciarla.
 */
@Composable
internal fun ColaHoja(sk: Skin) {
    val p = sk.pal; val ls = rememberLazyListState(); val cs = rememberCoroutineScope(); val d = LocalDensity.current.density; val lv = Mov.nivel()
    @Suppress("UNUSED_VARIABLE") val cambia = UiState.cola + Ventanas.gen; val ahora = UiState.nowId; val tuyas = UiState.tracks; val vn = Ver.n
    val q = Player.queue; val va = Player.qi; val cur = Player.current(); val sinFin = Radio.on || Player.mixEndless != null
    val vienen = remember(q, va) { q.drop(va + 1) }; val claves = remember(vienen) { Cola.claves(vienen) }; val puestos = remember(claves) { HashMap<String, Int>(claves.size * 2).also { m -> claves.forEachIndexed { i, k -> m[k] = i } } }
    val ya = remember { arrayOf(claves) }; ya[0] = claves; val dura = remember(vienen, vn) { vienen.sumOf { Lib.byId(it)?.duration ?: 0.0 } }
    // (los puestos se cuentan desde la que suena cuando se suelta: mientras se lleva una ha podido empezar otra)
    val mu = remember { Mudanza(ls, cs, lv, d, "c:", FILA, { ya[0] }) { a, b -> Player.queueMove(Player.qi + 1 + a, Player.qi + 1 + b) } }; val ve = mu.orden ?: claves
    @Composable fun Una(k: String, i: Int) {
        val t = remember(k, tuyas, vn) { Lib.byId(Cola.id(k))?.let { Player.uiTrack(it) } } ?: return
        FilaMusica(sk, t, false, "cola-$i", corazon = false, fin = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Redondo(Dib.QUITA, "Quitar ${t.title} de la cola", p.muted, "cola-quita-$i", 18f) { puestos[k]?.let { Player.queueDel(Player.qi + 1 + it) } }
                Box(Modifier.size(44.dp, FILA.dp).spot("cola-asa-$i").semantics { contentDescription = "Mover ${t.title}" }.asaDe(mu, k), contentAlignment = Alignment.Center) { Dibuja(Dib.ASIDERO, 22f, p.muted) }
            }
        }) { puestos[k]?.let { Player.jumpTo(Player.qi + 1 + it) } }
    }
    Hoja("cola", sk, "La cola", if (vienen.isEmpty()) null else ({ Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BotonPie(sk, "Guardar como lista", "cola-guarda", Modifier.weight(1.55f)) { guardaLaCola() }
        var seguro by remember { mutableStateOf(false) }; LaunchedEffect(seguro) { if (seguro) { delay(3000); seguro = false } }
        BotonPie(sk, if (seguro) "¿Seguro?" else "Vaciar", "cola-vacia", Modifier.weight(1f)) { if (seguro) Player.queueClear() else seguro = true }
    } }), sc = null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Titular("La cola", sk, Modifier.weight(1f)); if (vienen.isNotEmpty()) T(Discoteca.dice(vienen.size, dura), 14.5f * sk.tk, p.muted, Modifier.padding(bottom = 3.dp), lh = 1.35f, maxLines = 1)
        }
        Box(Modifier.weight(1f, false)) {
            LazyColumn(Modifier.fillMaxWidth(), ls, PaddingValues(top = 10.dp, bottom = if (vienen.isEmpty()) (Bar.inset.toFloat() + 20f).dp else 16.dp)) {
                if (cur != null) item("#suena") {
                    // (al empezar otra, la de antes sube y se va, y llega la nueva)
                    val t = remember(ahora, tuyas, vn) { Player.uiTrack(cur) }; val ms = Mov.ms(lv, 320)
                    AnimatedContent(t, transitionSpec = { if (lv < 2) fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) else (fadeIn(tween(ms)) + slideInVertically(tween(ms, easing = CURVA)) { it / 2 }) togetherWith (fadeOut(tween(ms / 2)) + slideOutVertically(tween(ms, easing = CURVA)) { -it / 2 }) }, contentKey = { it.id }, label = "suena") { x -> FilaMusica(sk, x, true, "cola-suena") { Player.toggle() } }
                }
                if (vienen.isNotEmpty()) item("#titulo") { Titulillo("A continuación", sk, Modifier.padding(top = 6.dp)) }
                items(ve.size, { "c:" + ve[it] }, { "fila" }) { i ->
                    val k = ve[i]; val mueve = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 180)), if (lv == 1) null else tween(Mov.ms(lv, 260), easing = CURVA), tween(Mov.ms(lv, 140)))
                    if (k in puestos) Box(mueve.graphicsLayer { alpha = if (mu.lleva == k) 0f else 1f }) { Una(k, i) } else Spacer(Modifier.height(1.dp))
                }
                item("#fin") {
                    val fin = if (cur?.net == true && vienen.isEmpty()) "No hay nada más en la cola" else Cola.fin(Bar.repeat, sinFin)
                    if (vienen.isEmpty()) Vacio9(fin, if (cur == null || cur.net) "" else "Añade canciones con sus tres puntos, o deja que ${Nova.name()} siga con las que se le parecen.", sk, dib = Dib.LUEGO) { if (cur != null && !cur.net) BotonAj("Seguir con parecidas", sk, Modifier.padding(top = 16.dp).spot("cola-parecidas"), principal = true, dib = Dib.CHISPA) { Nova.moreLike(cur) } }
                    else T(fin, 14.5f * sk.tk, p.muted, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), lh = 1.35f, align = TextAlign.Center)
                }
            }
            // la que llevas con el dedo
            if (mu.lleva.isNotEmpty()) { val forma = RoundedCornerShape((14 * sk.round).dp); Box(Modifier.graphicsLayer { val a = mu.alza.value; translationY = mu.y.floatValue; scaleX = 1f + .02f * a; scaleY = scaleX; shadowElevation = 16 * a * density; shape = forma; clip = false }.background(p.panelSolid, forma).border(1.5.dp, p.accent.copy(alpha = .6f), forma)) { Una(mu.lleva, ve.indexOf(mu.lleva)) } }
        }
    }
}

/** La cola entera (la que suena, las de antes y las que vienen) pasa a ser una lista tuya, con el nombre del momento; se abre para que se lo cambies. */
private fun guardaLaCola() {
    val ids = Player.queue.filter { Lib.byId(it)?.net == false }.distinct(); if (ids.isEmpty()) { Nativo.toast("Lo de internet no se puede guardar en una lista"); return }
    val n = Cerebro.cap(Momento.moment().label); val hay = Lib.playlists.mapTo(HashSet()) { Hallar.llana(Json.s(it["name"])) }; val libre = if (Hallar.llana(n) !in hay) n else (2..999).map { "$n $it" }.first { Hallar.llana(it) !in hay }
    val id = Montones.crea(libre, ids); Nativo.toast("Guardada en tus listas"); Hojas.fuera("cola")
    Lib.playlists.firstOrNull { Json.s(it["id"]) == id }?.let { val m = Montones.de(it); Montones.abre(m); Montones.cambiala(m) }
}
