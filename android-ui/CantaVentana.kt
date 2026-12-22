package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 · El Karaoke en su ventana: cuando se canta desde otro sitio de la app (el reproductor, el menú de una canción), con dos
 * columnas o con el móvil tumbado, que ahí el escenario va a la izquierda y la letra, a la derecha. La función es la misma que
 * en su apartado ([CantaScreen]); los colores, los de la canción que se canta.
 */
@Composable
internal fun CantaVentana(base: Skin) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val k = Karaoke; val lv = remember { Mov.nivel() }
    val t = remember(k.id) { Lib.byId(k.id) }; val col = coloresDe(t); val sk = pielCanta(base, col.first, col.second)
    val f = remember(d, base.titles) { Funcion(d, letraDe(ctx, base.titles), letraDe(ctx, "texto")).also { it.e.m = 1f } }; f.tk = min(1.25f, base.tk)
    remember(f, t, col) { f.cancion(t, col.first, col.second, 0); 0 }
    val ve = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(Unit) { ve.animateTo(1f, tween(Mov.ms(lv, 300), easing = CURVA)) }
    EnEscena()
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = ve.value }.background(NOCHE).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Karaoke" }) {
        val arriba = Nativo.topInset().toFloat(); val abajo = Bar.inset.toFloat(); val l = Dos.cutL; val r = Dos.cutR
        val w = maxWidth.value - l - r; val h = maxHeight.value - arriba - abajo; val pl = remember(w, h) { Planta(w, h) }
        Box(Modifier.offset(x = l.dp).width(w.dp).fillMaxHeight()) {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) { Tablado(f.e, sk, pl, arriba, abajo, lados = max(l, r), cadaCuadro = { f.cuadro(it, true) }) { f.pinta(it) } }
            Cabeza(sk, t?.title ?: "Karaoke", arriba, { 0f }) { DeCantar(f) }
            Actuando(f, sk, pl, arriba, abajo, true)
        }
        HojaOpciones(sk); HojaDetalles(sk)
    }
}
