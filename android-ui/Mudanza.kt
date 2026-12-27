package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * Una fila que se lleva con el dedo (un trozo del remix, una canción de una lista o de la cola): una copia suya va con él por encima de la
 * lista, y en la lista queda su hueco, que se corre según por dónde pasas. Cerca de un borde, la lista avanza sola (si la coges ya junto a uno,
 * no hasta que vas hacia él: si no, se movería la lista y no la fila). Al soltarla, la copia baja a su hueco y entonces se cambia de verdad
 * ([cambia]: de qué puesto a cuál). [pre]: con lo que empiezan las claves de sus filas en la lista; [fila]: lo que mide una, en dp; [ahora]: las
 * que hay, en su orden.
 */
internal class Mudanza(val ls: LazyListState, private val cs: CoroutineScope, private val lv: Int, private val d: Float, private val pre: String, fila: Float, private val ahora: () -> List<String>,
                       private val puede: () -> Boolean = { true }, private val alCoger: () -> Unit = {}, private val cambia: (Int, Int) -> Unit) {
    /** El orden mientras se mueve (null: el de siempre), y la que llevas («»: ninguna). */
    var orden by mutableStateOf<List<String>?>(null); private set
    var lleva by mutableStateOf(""); private set
    /** Dónde va la copia (su borde de arriba, en la lista) y cuánto se ha levantado (de 0 a 1). */
    val y = mutableFloatStateOf(0f); val alza = Animatable(0f)
    private var mira: Job? = null; private var posa: Job? = null; private val alto = fila * d
    /** Cuánto ha ido el dedo desde que la cogió, y si ya ha pasado lejos de los bordes. */
    private var ido = 0f; private var lejos = false
    private val techo: Float get() = -ls.layoutInfo.viewportStartOffset.toFloat()
    private fun sitioDe(q: String) = ls.layoutInfo.visibleItemsInfo.firstOrNull { it.key == pre + q }

    /** Falso si no se puede (o si ya la lleva otro gesto: solo la suelta quien la ha cogido). */
    fun coge(q: String): Boolean {
        if (lleva.isNotEmpty() || !puede() || ahora().size < 2) return false
        val h = sitioDe(q) ?: return false
        y.floatValue = h.offset + techo; ido = 0f; lejos = false; orden = ahora(); lleva = q; alCoger(); Nativo.haptic(longArrayOf(0, 12))
        cs.launch { if (lv == 0) alza.snapTo(1f) else alza.animateTo(1f, spring(.68f, 520f)) }
        mira = cs.launch { var antes = 0L; while (true) { val t = withFrameNanos { it }; if (antes != 0L) desliza(min(.05f, (t - antes) / 1e9f)); antes = t; revisa() } }
        return true
    }
    fun mueve(dy: Float) { if (lleva.isNotEmpty() && posa == null) { ido += dy; y.floatValue = (y.floatValue + dy).coerceIn(-alto / 2, ls.layoutInfo.viewportSize.height - alto / 2) } }
    /** Cerca de un borde, la lista avanza: más deprisa cuanto más cerca. */
    private fun desliza(s: Float) {
        val ve = ls.layoutInfo.viewportSize.height.toFloat(); val c = y.floatValue + alto / 2; val borde = min(88 * d, ve * .24f)
        if (c >= borde && c <= ve - borde) { lejos = true; return }
        val v = if (c < borde) -(1 - c / borde) else 1 - (ve - c) / borde
        if (lejos || ido * v > 8 * d * abs(v)) ls.dispatchRawDelta(v.coerceIn(-1f, 1f) * 900 * d * s)
    }
    /** El hueco, donde está el dedo. Si se corre, dice a qué altura de la lista queda. */
    private fun revisa(): Int? {
        val o = orden ?: return null; val c = y.floatValue + alto / 2 - techo; val l = ls.layoutInfo.visibleItemsInfo.filter { (it.key as? String)?.startsWith(pre) == true }; if (l.isEmpty()) return null
        val en = l.firstOrNull { c < it.offset + it.size } ?: l.last(); val q = (en.key as String).drop(pre.length); val mio = sitioDe(lleva)
        // (los que se están cerrando aún miden más: hasta que no miden lo mismo, no se cambian)
        if (q == lleva || mio != null && abs(mio.size - en.size) > 2 * d) return null
        val a = o.indexOf(lleva); val b = o.indexOf(q); if (a < 0 || b < 0) return null
        // (la lista se queda donde está aunque el que se mueve sea el primero que se ve)
        ls.requestScrollToItem(ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
        orden = o.toMutableList().also { it.add(b, it.removeAt(a)) }; Nativo.haptic(longArrayOf(0, 6))
        return if (b > a) en.offset + en.size - (mio?.size ?: en.size) else en.offset
    }
    /** La deja donde esté el dedo (también si lo último que se ha movido aún no se ha dibujado). */
    fun suelta() {
        val q = lleva; if (q.isEmpty() || posa != null) return; mira?.cancel(); val va = revisa()
        posa = cs.launch {
            val h = va ?: sitioDe(q)?.offset
            if (h != null && lv > 0) coroutineScope { launch { alza.animateTo(0f, tween(Mov.ms(lv, 220), easing = CURVA)) }; launch { Animatable(y.floatValue).animateTo(h + techo, tween(Mov.ms(lv, 220), easing = CURVA)) { y.floatValue = value } } }
            alza.snapTo(0f); val o = orden; val a = ahora().indexOf(q); val b = o?.indexOf(q) ?: -1
            lleva = ""; orden = null; posa = null; if (a >= 0 && b >= 0 && a != b) cambia(a, b)
        }
    }
}

/** Esto es el asa de la fila [q]: al poner el dedo se coge, y va con él hasta que lo levantas. */
internal fun Modifier.asaDe(mu: Mudanza, q: String): Modifier = pointerInput(mu, q) {
    awaitEachGesture { val a = awaitFirstDown(); a.consume(); if (mu.coge(q)) { try { drag(a.id) { c -> mu.mueve(c.positionChange().y); c.consume() } } finally { mu.suelta() } } }
}
