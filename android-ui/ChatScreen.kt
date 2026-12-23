package __PACKAGE__

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * 4.4 · Fase 3, primer paso: la conversación con Nova, dibujada por Android (Kotlin y Compose) con las medidas de la
 * pantalla de siempre. Lo que Nova entiende y contesta lo sigue decidiendo la app: aquí solo se enseña y se escribe.
 */
private const val I_MIC = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1 -6 0V6a3 3 0 0 1 3 -3zM5 11a7 7 0 0 0 14 0M12 18v3"

@Composable
fun ChatScreen() {
    val sk = rememberSkin()
    val p = sk.pal
    val pad = UiState.chatPad
    val msgs = UiState.chatMsgs
    val list = UiState.chatList
    val focus = LocalFocusManager.current; val lv = Mov.nivel(); val piensa = UiState.chatPiensa
    // (9.0 · los que ya estaban al entrar salen puestos; los que llegan salen de su esquina, con un muelle)
    val vistos = remember { msgs.mapTo(HashSet()) { it.id } }; val abierta = remember { booleanArrayOf(false) }

    // lo último, siempre a la vista: al llegar un mensaje (bajando despacio), y cuando el teclado se abre y la pantalla encoge
    LaunchedEffect(msgs.lastOrNull()?.id, piensa) {
        if (msgs.isEmpty()) { abierta[0] = true; return@LaunchedEffect }
        if (lv == 0 || !abierta[0]) { abierta[0] = true; list.scrollToItem(msgs.size - 1, 100000) } else { withFrameNanos { }; list.alFinal(lv) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { list.layoutInfo.viewportSize.height }.collectLatest {
            delay(120)
            val n = UiState.chatMsgs.size
            if (n > 0) list.scrollToItem(n - 1, 100000)
        }
    }

    // (8.4 beta 16 · arriba, el fondo empieza poco a poco: se funde con la aurora, sin una raya debajo de la hora)
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg), 0f, 64.dp.toPx())) }) {
        val bubbleMax = (maxWidth - pad[1].dp - pad[3].dp) * 0.86f
        Column(Modifier.fillMaxSize().padding(start = pad[3].dp, top = pad[0].dp, end = pad[1].dp, bottom = pad[2].dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // quién es y qué suena · borrar la conversación · cerrar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // (8.4 beta 16) Nova en persona: te mira mientras le escribes y contesta también con el cuerpo
                if (Mascota.on()) { Box(Modifier.size(58.dp).spot("chat-mascota"), contentAlignment = Alignment.Center) { NovaMascota(104.dp, Modifier.requiredSize(104.dp), toque = true) { Ventanas.stack.isEmpty() } }; Spacer(Modifier.width(18.dp)) }
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    T(UiState.chatName, 20.8f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, ls = -0.02f, maxLines = 1)
                    T(UiState.chatNow, 13.44f * sk.tk, p.muted, maxLines = 1)
                }
                Btn("Borrar", sk, small = true) { UiState.send("chatClear") }
                Spacer(Modifier.width(8.dp))
                Btn("Cerrar", sk, small = true) { focus.clearFocus(); UiState.send("chatClose") }
            }
            // los mensajes
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(msgs.size, key = { msgs[it].id }) { i ->
                    val m = msgs[i]; val nuevo = remember(m.id) { vistos.add(m.id) }
                    Box((if (lv == 0) Modifier else Modifier.animateItem(null, null, tween(Mov.ms(lv, 200)))).fillMaxWidth(), contentAlignment = if (m.me) Alignment.CenterEnd else Alignment.CenterStart) {
                        Bubble(m, sk, bubbleMax, Modifier.asoma(if (m.me) 1f else 0f, 1f, nuevo, .78f))
                    }
                }
                if (piensa) item(key = "#piensa") {
                    val r = (18f * sk.round).dp; val shape = RoundedCornerShape(r, r, r, (4f * sk.round).dp)
                    Box(Modifier.asoma(0f, 1f, de = .78f).semantics { contentDescription = "${UiState.chatName} está pensando" }.clip(shape).background(ink(0.06f)).border(sk.b, p.line2, shape).padding(horizontal = 16.dp + sk.b, vertical = 13.dp + sk.b)) {
                        Puntitos(p.fg, Modifier.size(32.dp, 16.dp))
                    }
                }
            }
            // cosas que se le pueden pedir (las nuevas, una detrás de otra)
            if (UiState.chatChips.isNotEmpty()) Flow(8.dp) { for ((i, c) in UiState.chatChips.withIndex()) key(c) { Chip(c, sk, Modifier.brota(i)) } }
            ChatInput(sk)
        }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter).padding(bottom = 180.dp))
    }
}

/** Baja hasta lo último, despacio; si está lejos, primero se acerca de un salto. */
private suspend fun LazyListState.alFinal(lv: Int) {
    val n = layoutInfo.totalItemsCount; if (n == 0) return
    if ((layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) < n - 3) scrollToItem(n - 2)
    repeat(3) {
        val i = layoutInfo; val u = i.visibleItemsInfo.lastOrNull() ?: return; val falta = u.offset + u.size + i.afterContentPadding - i.viewportEndOffset
        if (u.index >= n - 1 && falta <= 0) return
        animateScrollBy(if (u.index < n - 1) i.viewportSize.height * .7f else falta.toFloat(), tween(Mov.ms(lv, 300), easing = CURVA))
    }
}

/** Un mensaje: los míos a la derecha, con el color de la app; los de Nova a la izquierda. Mantenerlo pulsado lo copia. */
@Composable
private fun Bubble(m: UiMsg, sk: Skin, maxW: Dp, modifier: Modifier) {
    val p = sk.pal
    val r = (18f * sk.round).dp
    val r4 = (4f * sk.round).dp
    val shape = if (m.me) RoundedCornerShape(r, r, r4, r) else RoundedCornerShape(r, r, r, r4)
    var mod = modifier.widthIn(max = maxW).clip(shape)
    mod = if (m.me) mod.background(p.grad) else mod.background(ink(0.06f)).border(sk.b, p.line2, shape)
    val b = if (m.me) 0.dp else sk.b
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    mod = mod.pointerInput(m.text) {
        detectTapGestures(onLongPress = {
            try {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Órbita", m.text))
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                // (desde Android 13 el propio sistema avisa de que se ha copiado)
                if (Build.VERSION.SDK_INT < 33) { UiState.toast = "Mensaje copiado"; UiState.toastMs = 1800L; UiState.toastAt = android.os.SystemClock.uptimeMillis(); UiState.toastN = UiState.toastN + 1 }
            } catch (ignored: Throwable) { }
        })
    }
    Box(mod.padding(horizontal = 14.dp + b, vertical = 10.dp + b)) {
        T(m.text, 15f * sk.tk, if (m.me) p.onAccent else p.fg, weight = if (m.me) FontWeight.Bold else FontWeight.Normal, lh = 1.4f)
    }
}

/** Una sugerencia: al tocarla se le dice a Nova tal cual. */
@Composable
private fun Chip(text: String, sk: Skin, modifier: Modifier) {
    Box(modifier.press { UiState.send("chatCmd") { it.put("text", text) } }.dashed(sk.pal.line2, 999.dp, sk.b).padding(horizontal = 11.dp + sk.b, vertical = 6.dp + sk.b)) {
        T(text, 12.8f * sk.tk, sk.pal.muted, weight = FontWeight.Bold, maxLines = 1)
    }
}

/** Las sugerencias, una detrás de otra, y al renglón siguiente cuando no caben. */
@Composable
private fun Flow(gap: Dp, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val g = gap.roundToPx()
        val maxW = constraints.maxWidth
        val ps = measurables.map { it.measure(Constraints(0, maxW, 0, Constraints.Infinity)) }
        val xs = IntArray(ps.size)
        val ys = IntArray(ps.size)
        var x = 0
        var y = 0
        var rowH = 0
        for (i in ps.indices) {
            val pl = ps[i]
            if (x > 0 && x + pl.width > maxW) { x = 0; y += rowH + g; rowH = 0 }
            xs[i] = x; ys[i] = y
            x += pl.width + g
            rowH = maxOf(rowH, pl.height)
        }
        layout(maxW, y + rowH) { for (i in ps.indices) ps[i].place(xs[i], ys[i]) }
    }
}

/** Escribirle: la caja, el micrófono (si el móvil tiene) y «Enviar». */
@Composable
private fun ChatInput(sk: Skin) {
    val p = sk.pal
    var focused by remember { mutableStateOf(false) }
    fun submit() {
        val v = UiState.chatDraft.trim()
        if (v.isEmpty()) return
        UiState.chatDraft = ""
        UiState.send("chatSend") { it.put("text", v) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().caja(focused, sk, 14f, hole(0.4f)).padding(horizontal = 16.dp + sk.b, vertical = 13.dp + sk.b)) {
            BasicTextField(
                value = UiState.chatDraft, onValueChange = { UiState.chatDraft = it.take(240); Mascota.tecla() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Mensaje para la DJ" }.onFocusChanged {
                    if (it.isFocused && !focused) UiState.send("chatFocus")
                    focused = it.isFocused; Mascota.leyendo = it.isFocused
                },
                singleLine = true, textStyle = style(15.68f * sk.tk, p.fg), cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { submit() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (UiState.chatDraft.isEmpty()) T("Escribe a la DJ…", 15.68f * sk.tk, p.faint, maxLines = 1)
                        inner()
                    }
                }
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (UiState.chatMic) {
                val bs = sk.r(14f)
                Box(Modifier.semantics { contentDescription = "Háblale" }.press { UiState.send("chatMic") }.clip(bs).background(ink(0.04f)).border(sk.b, p.line2, bs)
                    .padding(horizontal = 18.dp + sk.b, vertical = 12.dp + sk.b)) {
                    Box(Modifier.height((21.75f * sk.tk).dp), contentAlignment = Alignment.Center) { Ico(I_MIC, 18f, p.fg) }
                }
            }
            Btn("Enviar", sk, Modifier.weight(1f), primary = true) { submit() }
        }
    }
}
