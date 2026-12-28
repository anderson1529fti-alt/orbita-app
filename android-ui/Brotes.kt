package __PACKAGE__

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 · Lo que aparece, llega o se quita dentro de una pantalla (mensajes, resultados, portadas, filas, números y barras), con las
 * mismas maneras en toda la app y según «Tu forma de usarla» ([Mov.nivel]): con «suaves» las cosas solo se funden, y sin animaciones
 * salen puestas, sin gastar nada. Las cuentas, en [Cuentas].
 */

/** Algo que aparece en cualquier momento: sube a su sitio y se enciende, el [i] un poco ([cada] ms) después que el anterior. Si no es [nuevo], sale puesto. */
@Composable
internal fun Modifier.brota(i: Int = 0, nuevo: Boolean = true, cada: Int = 28): Modifier {
    val lv = remember { Mov.nivel() }
    val v = remember { if (nuevo && lv > 0 && i < 14) Animatable(0f) else null } ?: return this
    LaunchedEffect(Unit) { delay((if (lv == 3) cada * 6L / 5 else cada.toLong()) * i); v.animateTo(1f, tween(Mov.ms(lv, 320), easing = CURVA)) }
    val dy = Mov.dist(lv, 14f)
    return this.graphicsLayer {
        val x = v.value
        if (x < 1f) {
            // (la transparencia, a cada cosa que se dibuja: así el brillo de los recuadros, que sale por fuera, no se corta)
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = x; translationY = (1f - x) * dy.dp.toPx()
            if (lv == 3) { val k = 0.97f + 0.03f * x; scaleX = k; scaleY = k }
        }
    }
}

/** Una fila que entra en cascada: solo lo que se ve al entrar en la pantalla o al abrir la ventana (lo que asoma al bajar sale puesto). */
@Composable
internal fun Modifier.cascade(index: Int, cada: Int = 28): Modifier = brota(index, remember { SystemClock.uptimeMillis() - Cascada.at < 700 }, cada)

/** 7.0 · Lo mismo para algo que no sabe su turno (los recuadros de Ajustes, de las páginas y de las ventanas). */
@Composable
internal fun Modifier.cascadeNext(cada: Int = 28): Modifier = cascade(remember { Cascada.next() }, cada)

/** Algo pequeño que sale de un sitio («¿Borrar?», un mensaje, el dato de una barra): crece desde ese punto ([x], [y], de 0 a 1) con un muelle. */
@Composable
internal fun Modifier.asoma(x: Float = .5f, y: Float = .5f, nuevo: Boolean = true, de: Float = .6f): Modifier {
    val lv = remember { Mov.nivel() }
    val v = remember { if (nuevo && lv > 0) Animatable(0f) else null } ?: return this
    LaunchedEffect(Unit) { v.animateTo(1f, if (lv == 1) tween(180, easing = CURVA) else if (lv == 3) spring(.55f, 420f) else spring(.72f, 520f)) }
    return this.graphicsLayer {
        val k = v.value; alpha = (k * 1.7f).coerceIn(0f, 1f)
        if (lv > 1) { transformOrigin = TransformOrigin(x, y); val e = de + (1f - de) * k; scaleX = e; scaleY = e }
    }
}

/** Avisa, una vez, cuando esto empieza a verse en la pantalla: los números cuentan y las barras crecen cuando las miras, no antes. */
@Composable
internal fun Modifier.alVerse(visto: () -> Unit): Modifier {
    var ya by remember { mutableStateOf(false) }
    return if (ya) this else onGloballyPositioned { c -> if (!ya && c.boundsInWindow().height > c.size.height * .4f) { ya = true; visto() } }
}

/** Un trozo que se abre y se cierra (los detalles de algo): se estira mientras se enciende, y al cerrarse se recoge. */
@Composable
internal fun Abre(abierto: Boolean, contenido: @Composable () -> Unit) {
    val lv = Mov.nivel(); val a = tween<IntSize>(if (lv < 2) 0 else Mov.ms(lv, 280), easing = CURVA)
    AnimatedVisibility(abierto, enter = expandVertically(a) + fadeIn(tween(Mov.ms(lv, 240))), exit = shrinkVertically(a) + fadeOut(tween(Mov.ms(lv, 150)))) { contenido() }
}
/** El triangulito de lo que se abre y se cierra: mira a la derecha y, abierto, hacia abajo. */
@Composable
internal fun Triangulo(abierto: Boolean, color: Color, modifier: Modifier) {
    val gira by animateFloatAsState(if (abierto) 90f else 0f, tween(Mov.ms(Mov.nivel(), 240), easing = CURVA), label = "tri")
    Canvas(modifier.graphicsLayer { rotationZ = gira }) { drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2f); lineTo(0f, size.height); close() }, color) }
}

/** Lo de una pestaña de dentro de la pantalla (canciones, radios, YouTube…): al pasar a otra, llega un poco del lado de la que se toca. */
@Composable
internal fun PorPestanas(orden: List<String>, cual: String, contenido: @Composable (String) -> Unit) {
    val antes = remember { arrayOf(cual) }
    key(cual) {
        val lado = remember { (orden.indexOf(cual) - orden.indexOf(antes[0])).coerceIn(-1, 1).also { antes[0] = cual } }; val lv = remember { Mov.nivel() }
        val v = remember { if (lado != 0 && lv > 0) Animatable(0f) else null }
        if (v != null) LaunchedEffect(Unit) { v.animateTo(1f, tween(Mov.ms(lv, 300), easing = CURVA)) }
        Box(if (v == null) Modifier else Modifier.graphicsLayer {
            val x = v.value; if (x < 1f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = .25f + .75f * x; translationX = lado * (1f - x) * Mov.dist(lv, 26f).dp.toPx() }
        }) { contenido(cual) }
    }
}

/** La caja donde se escribe (fondo y borde): con el cursor dentro, su borde se enciende y le sale un halo de 3 por fuera. */
@Composable
internal fun Modifier.caja(foco: Boolean, sk: Skin, radio: Float, fondo: Color): Modifier {
    val p = sk.pal; val lv = Mov.nivel(); val k by animateFloatAsState(if (foco) 1f else 0f, if (lv == 0) snap() else tween(Mov.ms(lv, 220), easing = CURVA), label = "foco")
    return this.drawBehind {
        if (k > 0f) { val w = 3.dp.toPx() * k; drawRoundRect(p.wash, Offset(-w / 2, -w / 2), Size(size.width + w, size.height + w), CornerRadius((radio * sk.round).dp.toPx() + w / 2), style = Stroke(w), alpha = k) }
    }.clip(sk.r(radio)).background(fondo).drawBehind {
        val w = sk.b.toPx(); drawRoundRect(lerp(p.line2, p.accent, k), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius((radio * sk.round).dp.toPx() - w / 2), style = Stroke(w))
    }
}

// ---------------------------------------------------------------- las imágenes
/** Una imagen que llega después que su sitio: cuánto se ve ya ([v], se lee al dibujar) y si aún se ve lo de debajo ([falta]). */
internal class Revelado(ya: Boolean) {
    var v by mutableFloatStateOf(if (ya) 1f else 0f); internal set
    val falta by derivedStateOf { v < 1f }
}

/** Una portada que llega después que su sitio se revela sobre lo que había debajo; si ya estaba cargada, sale puesta. */
@Composable
internal fun revela(id: Any?, hay: Boolean): Revelado {
    val q = remember(id) { Revelado(hay || Mov.nivel() == 0) }
    if (hay && q.falta) LaunchedEffect(q) { animate(q.v, 1f, animationSpec = tween(Mov.ms(Mov.nivel(), 260), easing = LinearEasing)) { x, _ -> q.v = x } }
    return q
}
internal fun Modifier.revelado(q: Revelado): Modifier = if (q.falta) this.graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = q.v } else this

private class Encima<T>(val cosa: T, a0: Float) { val a = Animatable(a0) }
/**
 * Un fondo que cambia: el nuevo se enciende en [ms] encima del que hubiera, y el de debajo se quita cuando ya no se ve. Aunque cambie
 * otra vez a medias, nada salta: se pone otro encima. [dibuja] recibe cuánto se ve el suyo (se lee al dibujar) y lo tapa todo.
 */
@Composable
internal fun <T> EnCapas(cosa: T, ms: () -> Int, dibuja: @Composable (T, () -> Float) -> Unit) {
    val pila = remember { arrayListOf(Encima(cosa, 1f)) }; var quitadas by remember { mutableIntStateOf(0) }
    if (quitadas >= 0 && pila.last().cosa != cosa) { val ya = Snapshot.withoutReadObservation { ms() } <= 0; if (ya) pila.clear(); pila.add(Encima(cosa, if (ya) 1f else 0f)) }
    for (c in pila.toList()) key(c) {
        LaunchedEffect(c) { if (c.a.value < 1f) { c.a.animateTo(1f, tween(ms(), easing = FastOutSlowInEasing)); val n = pila.indexOf(c); if (n > 0) { repeat(n) { pila.removeAt(0) }; quitadas++ } } }
        dibuja(c.cosa) { c.a.value }
    }
}

// ---------------------------------------------------------------- los números y las barras
/** Un número que cuenta hasta su valor cuando se ve, y del de antes al nuevo cuando cambia. [escribe]: cómo se escribe cada paso. */
@Composable
internal fun Cifra(valor: Double, escribe: (Double) -> String, modifier: Modifier = Modifier, dibuja: @Composable (String) -> Unit) {
    val lv = Mov.nivel(); val con by rememberUpdatedState(escribe)
    var va by remember { mutableDoubleStateOf(if (lv < 2) valor else 0.0) }; var seVe by remember { mutableStateOf(false) }
    LaunchedEffect(valor, seVe) {
        if (lv < 2) va = valor
        else if (seVe) { val de = va; if (de != valor) { delay(90); animate(0f, 1f, animationSpec = tween(Mov.ms(lv, 900), easing = LinearEasing)) { t, _ -> va = Cuentas.entre(de, valor, t) } } }
    }
    val txt by remember { derivedStateOf { con(va) } }   // (solo se vuelve a escribir cuando cambia lo que se lee)
    Box(modifier.alVerse { seVe = true }) { dibuja(txt) }
}

/** Las barras de una gráfica (o de una lista): crecen desde abajo la primera vez que se ven, y de como estaban a lo nuevo cuando cambian. */
internal class Crecida(private val n: Int) {
    private var de = FloatArray(n); private var a = FloatArray(n)
    /** Por dónde va (0 a 1): se lee al dibujar. */
    var t by mutableFloatStateOf(1f); private set
    private var rebote = false
    fun alto(i: Int): Float = if (i !in 0 until n) 0f else Cuentas.barra(de[i], a[i], i, n, t, rebote)
    /** Las alturas nuevas: parten de como están ahora (y ya en el primer fotograma, aunque aún no hayan empezado a moverse). */
    fun pon(nuevas: FloatArray) {
        if (nuevas.contentEquals(a)) return
        val lv = Mov.nivel(); de = if (lv == 0) nuevas else FloatArray(n) { alto(it) }; a = nuevas; rebote = lv > 1; t = if (lv == 0) 1f else 0f
    }
    suspend fun ve() { if (t < 1f) animate(t, 1f, animationSpec = tween((Mov.ms(Mov.nivel(), 760) * (1f - t)).roundToInt(), easing = LinearEasing)) { x, _ -> t = x } }
}

@Composable
internal fun crecida(altos: FloatArray, seVe: Boolean): Crecida {
    val q = remember(altos.size) { Crecida(altos.size) }; val clave = altos.contentHashCode()
    remember(q, clave) { q.pon(altos); 0 }
    LaunchedEffect(q, clave, seVe) { if (seVe) q.ve() }
    return q
}

// ---------------------------------------------------------------- las filas que se quitan y se ponen
private class Filera<T> {
    var son = listOf<Puesta>(); private set
    val datos = HashMap<String, T>(); val altos = HashMap<Int, Animatable<Float, *>>()
    var ver by mutableIntStateOf(0); private set
    private var n = 0
    /** Dónde está cada una; y, si han cambiado de orden, dónde estaba y cuánto le falta para llegar a su sitio ([cruce], de 1 a 0). */
    val ys = HashMap<Int, Float>(); var desde: Map<Int, Float> = emptyMap(); private set
    var cruce by mutableFloatStateOf(0f); var cruces = 0; private set
    fun pasa(ids: List<String>, lv: Int) {
        val primera = son.isEmpty() && n == 0
        val l = Pila.mezcla(son, ids) { ++n }; if (lv > 1 && Pila.cruza(son, l)) { desde = HashMap(ys); cruce = 1f; cruces++ }
        son = if (lv == 0) Pila.quedan(l) else l
        for (h in son) altos.getOrPut(h.n) { Animatable(if (primera || lv == 0) 1f else 0f) }
    }
    fun fuera(h: Puesta) { son = Pila.fuera(son, h.n); altos.remove(h.n); ys.remove(h.n); if (son.none { it.id == h.id }) datos.remove(h.id); ver++ }
}

/**
 * Unas filas una debajo de otra, con [hueco] entre ellas: la que se quita se apaga y las de debajo suben a su sitio, la que llega se
 * abre su hueco, y las que cambian de orden se deslizan. Las que ya estaban cuando aparece la lista salen puestas (si entran en
 * cascada, es cosa de la fila).
 */
@Composable
internal fun <T> Filas(cosas: List<T>, nombre: (T) -> String, hueco: Dp, modifier: Modifier = Modifier, fila: @Composable (Int, T) -> Unit) {
    val lv = Mov.nivel(); val q = remember { Filera<T>() }; val ids = cosas.map(nombre)
    remember(ids) { q.pasa(ids, lv); 0 }; for (i in cosas.indices) q.datos[ids[i]] = cosas[i]
    @Suppress("UNUSED_VARIABLE") val v = q.ver
    val son = q.son; val lejos = Mov.dist(lv, 18f)
    LaunchedEffect(q.cruces) { if (q.cruce > 0f) animate(q.cruce, 0f, animationSpec = tween(Mov.ms(lv, 420), easing = CURVA)) { x, _ -> q.cruce = x } }
    Layout(modifier = modifier, content = {
        for ((i, h) in son.withIndex()) key(h.n) {
            val k = q.altos[h.n] ?: remember { Animatable(1f) }
            LaunchedEffect(h.va) { if (h.va) { k.animateTo(0f, tween(Mov.ms(lv, 340), easing = LinearEasing)); q.fuera(h) } else if (k.value < 1f) k.animateTo(1f, tween(Mov.ms(lv, 340), easing = LinearEasing)) }
            Box(if (h.va) Modifier.yaNo() else Modifier) { q.datos[h.id]?.let { fila(i, it) } }
        }
    }) { ms, c ->
        val ps = ms.map { it.measure(Constraints(c.minWidth, c.maxWidth, 0, Constraints.Infinity)) }; val g = hueco.toPx()
        val ks = son.map { (q.altos[it.n]?.value ?: 1f).coerceIn(0f, 1f) }; val hs = ks.map { Cuentas.hueco(it) }
        val alto = (ps.indices.sumOf { ((ps[it].height + g) * hs[it]).toDouble() } - g * min(1f, hs.sum())).toFloat()
        layout(ps.maxOfOrNull { it.width } ?: c.minWidth, maxOf(0, alto.roundToInt())) {
            var y = 0f
            for (i in ps.indices) {
                val k = Cuentas.luz(ks[i]); val n = son[i].n; val c0 = q.cruce; val dy = if (c0 > 0f) (q.desde[n] ?: y) - y else 0f; val yo = (y + dy * c0).roundToInt(); q.ys[n] = y
                // (al cruzarse, la que baja se atenúa un poco y se lee la que sube)
                if (k >= 1f && dy < -1f) ps[i].placeWithLayer(0, yo) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = 1f - .75f * kotlin.math.sin(c0 * Math.PI.toFloat()) }
                else if (k >= 1f) ps[i].place(0, yo)
                else if (k > 0f) ps[i].placeWithLayer(0, yo) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = k; translationX = (if (son[i].va) -1f else 1f) * (1f - k) * lejos * density }
                y += (ps[i].height + g) * hs[i]
            }
        }
    }
}

// ---------------------------------------------------------------- lo que no para quieto
/**
 * Los segundos que lleva algo que no para (unas barritas, unos puntos, un aro que gira), al compás de todo lo demás ([Cuadros]):
 * [paso] 0, despacio (lo grande y borroso); 1, a la mitad (lo pequeño); 2, en todos los que tocan (lo que gira o se desplaza). Quieto
 * donde esté, sin animaciones, tapado o con [anda] en false.
 *
 * ([LocalEncima] se lee siempre, antes de la cuenta: detrás de un «&&», al cambiar [anda], quien la llama tiraba lo que viene después y
 * lo hacía otra vez. Lo vigila pruebas/compose.)
 */
@Composable
internal fun pulso(anda: Boolean = true, paso: Int = 1): () -> Float {
    val s = remember { mutableFloatStateOf(0f) }
    val encima = LocalEncima.current
    if (anda && Mov.nivel() > 0 && (!Tapa.on || encima)) LaunchedEffect(paso) {
        var de = 0L; val pon = { t: Long -> if (de == 0L) de = t - (s.floatValue * 1e9f).toLong(); s.floatValue = (t - de) / 1e9f }
        when (paso) { 0 -> despacio(pon); 1 -> latiendo(pon); else -> sinParar(pon) }
    }
    return { s.floatValue }
}

/** Cuatro barritas sobre la portada de la canción que suena: suben y bajan, y en pausa se quedan bajas. */
@Composable
internal fun Sonando(color: Color, anda: Boolean, modifier: Modifier) {
    val s = pulso(anda)
    Canvas(modifier) {
        val t = s(); val w = size.width / 7f
        for (i in 0 until 4) {
            val h = size.height * (if (anda) .3f + .7f * kotlin.math.abs(kotlin.math.sin(t * (4.1f + i * .9f) + i * 1.9f)) else .24f)
            drawRoundRect(color, Offset(i * 2 * w, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

/** Los tres puntos que saltan mientras Nova piensa lo que va a decir. */
@Composable
internal fun Puntitos(color: Color, modifier: Modifier) {
    val s = pulso()
    Canvas(modifier) {
        val r = size.height * .19f; val t = s()
        for (i in 0 until 3) { val k = Cuentas.punto(i, t); drawCircle(color, r, Offset(r + i * (size.width - 2 * r) / 2f, size.height - r - k * (size.height - 2 * r)), alpha = .45f + .55f * k) }
    }
}
