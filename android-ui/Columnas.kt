package __PACKAGE__

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

/**
 * 6.2 beta 7 · Dos columnas: en una tablet, o con el móvil en horizontal, la pantalla a la izquierda y el reproductor a la
 * derecha, siempre a la vista. Sin la barra de la canción (sus botones ya están en el reproductor): las pestañas quedan
 * abajo, en la columna de la izquierda. En vertical (un móvil, o una tablet estrecha), como siempre.
 */
internal object Dos {
    /** Con dos columnas. */
    var on by mutableStateOf(false); private set
    /** Lo que ocupa cada columna, en dp: la de la izquierda (con las pestañas) y la del reproductor (con lo que tapen a la
     *  derecha los botones del móvil). */
    var leftW by mutableFloatStateOf(0f); private set
    var rightW by mutableFloatStateOf(0f); private set
    /** Lo que tapan a cada lado la cámara o los botones del móvil (en horizontal), en dp. */
    var padL by mutableFloatStateOf(0f); private set
    var padR by mutableFloatStateOf(0f); private set
    /** Lo mismo, también con una columna (lo mira lo que va a pantalla completa: el escenario tumbado). */
    var cutL by mutableFloatStateOf(0f); private set
    var cutR by mutableFloatStateOf(0f); private set
    /** El tamaño con el que se ha decidido (dp), para el diagnóstico. */
    private var lastW = 0f; private var lastH = 0f

    /** Si toca (y no se ha elegido «Una columna» en «Tu forma de usarla»): más ancha que alta y de 600 o más (un móvil en horizontal, una tablet tumbada) o muy ancha (840 o más). */
    fun wants(w: Float, h: Float): Boolean = Uso.dosCol && ((w >= 600f && w > h) || w >= 840f)

    /** Con el tamaño de la pantalla [w]×[h] (sin el teclado) y lo que tapan los lados, en dp. */
    fun update(w: Float, h: Float, l: Float, r: Float) {
        lastW = w; lastH = h; if (abs(cutL - l) > 0.5f) cutL = l; if (abs(cutR - r) > 0.5f) cutR = r
        val want = Nativo.on && w > 1f && h > 1f && wants(w, h)
        val dw = if (want) ((w - l - r) * 0.42f).coerceIn(300f, 440f) + r else 0f
        if (abs(padL - (if (want) l else 0f)) > 0.5f) padL = if (want) l else 0f
        if (abs(padR - (if (want) r else 0f)) > 0.5f) padR = if (want) r else 0f
        if (abs(rightW - dw) > 0.5f) rightW = dw
        if (abs(leftW - (w - dw)) > 0.5f) leftW = w - dw
        if (want == on) return
        on = want
        // (si estaba abierto encima, se quita: ya se ve a la derecha; y al volver a una columna, empieza cerrado)
        if ("np" in Ventanas.stack) { Ventanas.npOpen = false; Ventanas.gone("np") }
        try { kotlinx.coroutines.MainScope().launch { Ventanas.npP.snapTo(0f) } } catch (ignored: Throwable) { }
        try { Tubo.place() } catch (ignored: Throwable) { }
        try { VizCtl.sync(true) } catch (ignored: Throwable) { }
    }

    /** Lo que ocupa abajo la barra de la canción (en «px» de CSS): nada con dos columnas. */
    fun playerH(pantalla: String = UiState.screen): Float = if (on) 0f else Bar.cancion(pantalla)

    fun info(): JSONObject = JSONObject().put("on", on).put("leftW", leftW.toDouble()).put("rightW", rightW.toDouble())
        .put("padL", padL.toDouble()).put("padR", padR.toDouble()).put("w", lastW.toDouble()).put("h", lastH.toDouble())
}

/** La capa de abajo con dos columnas: el reproductor a la derecha (de arriba abajo) y las pestañas abajo a la izquierda. */
@Composable
internal fun BoxScope.DosBase(sk: Skin) {
    val line = sk.pal.line
    Box(Modifier.align(Alignment.TopEnd).width(Dos.rightW.dp).fillMaxHeight().clipToBounds()
        .drawWithContent { drawContent(); drawRect(line, size = Size(1.dp.toPx(), size.height)) }
        .padding(end = Dos.padR.dp).spot("dock")) {
        NpDock(sk)
    }
    Box(Modifier.align(Alignment.BottomStart).width(Dos.leftW.dp)) { NatBar(sk, Bar.inset.toFloat(), navOnly = true) }
}
