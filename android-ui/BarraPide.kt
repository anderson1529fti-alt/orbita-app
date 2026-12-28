package __PACKAGE__

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * 9.0 · La barra para decirle algo a Nova: la misma en Inicio, en la conversación y en la hoja de la mezcla. Se escribe y, a la derecha, un solo
 * botón que cambia con lo que toca: el micrófono ([mic]), la flecha en cuanto hay algo escrito ([manda]) o parar mientras piensa ([para]).
 * [izquierda]: lo que va delante de lo escrito («Más limpia»: el «+»). [foco]: se está escribiendo, o ya no.
 */
@Composable
internal fun BarraPide(sk: Skin, texto: String, pista: String, sitio: String, modifier: Modifier = Modifier, tope: Int = 200, mic: (() -> Unit)? = null, para: (() -> Unit)? = null, izquierda: (@Composable () -> Unit)? = null,
                       foco: (Boolean) -> Unit = {}, cambia: (String) -> Unit, manda: (String) -> Unit) {
    val p = sk.pal; var dentro by remember { mutableStateOf(false) }; val hay = texto.isNotBlank(); val parar = para != null && !hay; val fm = LocalFocusManager.current
    // (el teclado se ha ido con «atrás»: ya no se está escribiendo)
    val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado, dentro) { if (teclado) hubo = dentro else if (hubo) { hubo = false; fm.clearFocus() } }
    val luz = animateFloatAsState(if (dentro) 1f else 0f, tween(220), label = "foco"); val k = animateFloatAsState(if (hay || parar) 1f else 0f, spring(dampingRatio = .7f, stiffness = 600f), label = "manda")
    Box(modifier.fillMaxWidth().height(54.dp).spot("$sitio-pide").clip(RoundedCornerShape(27.dp)).background(ink(.085f))
        .drawBehind { val x = luz.value; if (x > 0f) { val w = 1.5f * density; drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2), alpha = x, style = Stroke(w)) } }, contentAlignment = Alignment.CenterStart) {
        BasicTextField(texto, { cambia(it.take(tope)); Mascota.tecla() },
            Modifier.fillMaxSize().spot("$sitio-texto").semantics { contentDescription = pista }.onFocusChanged { val si = it.isFocused; if (si != dentro) { dentro = si; foco(si); Mascota.leyendo = si; if (si) UiState.send("hFocus") } },
            singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { if (hay) manda(texto.trim()) }),
            decorationBox = { campo ->
                Box(Modifier.fillMaxSize().padding(start = if (izquierda != null) 58.dp else 22.dp, end = 60.dp), contentAlignment = Alignment.CenterStart) {
                    if (texto.isEmpty()) T(pista, 16f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1)
                    campo()
                }
            })
        if (izquierda != null) Box(Modifier.padding(start = 5.dp)) { izquierda() }
        val que = if (hay) "Pedir" else if (parar) "Parar" else if (mic != null) "Háblale a ${Nova.name()}" else "Escribe lo que quieres"
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 5.dp).size(44.dp).spot("$sitio-mic").semantics { contentDescription = que; role = Role.Button }
            .press(.86f, feel = true) { if (hay) manda(texto.trim()) else if (parar) para?.invoke() else mic?.invoke() }.clip(CircleShape).aColor(p) { k.value.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
            Dibuja(if (mic != null) Dib.MIC else Dib.MANDA, 21f, p.fg, Modifier.graphicsLayer { val x = k.value; alpha = (1f - 1.6f * x).coerceIn(0f, 1f); val e = 1f - .4f * x; scaleX = e; scaleY = e })
            Dibuja(if (parar) Dib.PARA else Dib.MANDA, 21f, p.onAccent, Modifier.graphicsLayer { val x = k.value; alpha = (1.6f * x - .6f).coerceIn(0f, 1f); scaleX = .6f + .4f * x; scaleY = scaleX; translationY = (1f - x) * 9 * density })
        }
    }
}

/** Lo que se le puede pedir, si no hay nada mejor que proponer. */
internal val PARA_PEDIR = listOf("Una hora de fiesta", "20 canciones tranquilas", "Algo para el gimnasio", "Para cantar a gritos", "Como si fuera viernes")
/** Unas ideas, en una fila que se desliza de lado: tocar una la pide. */
@Composable
internal fun Sugiere(ideas: List<String>, sk: Skin, sitio: String, modifier: Modifier = Modifier, activo: Boolean = true, pide: (String) -> Unit) {
    if (ideas.isEmpty()) return
    val sc = rememberScrollState(); LaunchedEffect(ideas) { sc.scrollTo(0) }
    Row(modifier.fillMaxWidth().horizontalScroll(sc).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
        for ((i, x) in ideas.withIndex()) key(x) {
            Box(Modifier.brota(i).spot("$sitio-$i").semantics { role = Role.Button }.press(.95f, activo, feel = true) { pide(x) }.height(42.dp).background(ink(.06f), CircleShape).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T(x, 14.5f * sk.tk, sk.pal.fg, weight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}
