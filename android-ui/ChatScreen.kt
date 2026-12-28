package __PACKAGE__

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * La conversación con Nova. Lo que entiende y contesta lo decide la app ([Ordenes]): aquí se ve y se le escribe.
 *
 * 9.0 · Con la misma barra, las mismas ideas y los mismos botones que el resto: arriba, ella, que te mira mientras le escribes; los
 * mensajes seguidos de una misma persona van juntos y, si aún no os habéis dicho nada, Nova te espera en medio.
 */
@Composable
fun ChatScreen() {
    val sk = rememberSkin(); val p = sk.pal; val msgs = UiState.chatMsgs; val list = UiState.chatList; val piensa = UiState.chatPiensa
    val fm = LocalFocusManager.current; val lv = Mov.nivel(); val vacia = msgs.isEmpty() && !piensa
    // (los que ya estaban al entrar salen puestos; los que llegan salen de su esquina, con un muelle)
    val vistos = remember { msgs.mapTo(HashSet()) { it.id } }; val abierta = remember { booleanArrayOf(false) }
    var borra by remember { mutableStateOf(false) }; LaunchedEffect(borra) { if (borra) { delay(6000); borra = false } }

    // lo último, siempre a la vista: al llegar un mensaje (bajando despacio), y cuando el teclado se abre y la pantalla encoge
    LaunchedEffect(msgs.lastOrNull()?.id, piensa) {
        if (msgs.isEmpty()) { abierta[0] = true; return@LaunchedEffect }
        if (lv == 0 || !abierta[0]) { abierta[0] = true; list.scrollToItem(msgs.size - 1, 100000) } else { withFrameNanos { }; list.alFinal(lv) }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { list.layoutInfo.viewportSize.height }.collectLatest { delay(120); val n = UiState.chatMsgs.size; if (n > 0) list.scrollToItem(n - 1, 100000) }
    }

    // (arriba, el fondo empieza poco a poco: se funde con la aurora, sin una raya debajo de la hora)
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg), 0f, 64.dp.toPx())) }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            // quién es y qué suena
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 9.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Redondo(Dib.ATRAS, "Volver", p.fg, "chat-atras", 24f) { fm.clearFocus(); UiState.send("chatClose") }
                // (Nova en persona: te mira mientras le escribes y contesta también con el cuerpo)
                if (Mascota.on() && !vacia) { Box(Modifier.padding(start = 4.dp).size(58.dp).spot("chat-mascota"), contentAlignment = Alignment.Center) { NovaMascota(104.dp, Modifier.requiredSize(104.dp), toque = true) { Ventanas.stack.isEmpty() } }; Spacer(Modifier.width(16.dp)) } else Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f).heightIn(min = 58.dp), Arrangement.Center) {
                    T(UiState.chatName, 21f * sk.tk, p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1)
                    T(UiState.chatNow, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
                }
                if (msgs.isNotEmpty()) Redondo(Dib.BORRA, "Borrar la conversación", p.muted, "chat-borra", 21f) { borra = !borra }
            }
            Pliega(borra && msgs.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    T("¿Borrar lo que os habéis dicho?", 15f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 2)
                    BotonAj("Borrar", sk, Modifier.spot("chat-borra-si"), principal = true) { borra = false; UiState.send("chatClear") }
                    BotonAj("No", sk, Modifier.spot("chat-borra-no")) { borra = false }
                }
            }
            // los mensajes (se van por detrás de la cabecera y de las ideas poco a poco, sin que se vea el corte)
            Box(Modifier.weight(1f).fillMaxWidth().drawWithContent { drawContent(); val h = 14 * density; drawRect(Brush.verticalGradient(listOf(p.bg, p.bg.copy(alpha = 0f)), 0f, h), size = Size(size.width, h)); drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg), size.height - h, size.height), Offset(0f, size.height - h), Size(size.width, h)) }) {
                if (vacia) Espera(sk)
                LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
                    items(msgs.size, { msgs[it].id }) { i ->
                        val m = msgs[i]; val nuevo = remember(m.id) { vistos.add(m.id) }; val sigue = i > 0 && msgs[i - 1].me == m.me; val otro = i < msgs.size - 1 && msgs[i + 1].me == m.me
                        Box((if (lv == 0) Modifier else Modifier.animateItem(null, null, tween(Mov.ms(lv, 200)))).fillMaxWidth().padding(top = if (i == 0) 0.dp else if (sigue) 4.dp else 12.dp), contentAlignment = if (m.me) Alignment.CenterEnd else Alignment.CenterStart) {
                            Box(Modifier.fillMaxWidth(.86f), contentAlignment = if (m.me) Alignment.CenterEnd else Alignment.CenterStart) { Bubble(m, sk, !otro, Modifier.asoma(if (m.me) 1f else 0f, 1f, nuevo, .78f)) }
                        }
                    }
                    if (piensa) item("#piensa") {
                        Box(Modifier.padding(top = 12.dp).asoma(0f, 1f, de = .78f).semantics { contentDescription = "${UiState.chatName} está pensando" }.clip(globo(sk, false, true)).background(ink(.085f)).padding(horizontal = 18.dp, vertical = 14.dp)) { Puntitos(p.fg, Modifier.size(32.dp, 16.dp)) }
                    }
                }
            }
            // lo que se le puede pedir, y escribirle
            Sugiere(UiState.chatChips, sk, "chat-idea", Modifier.padding(top = 4.dp)) { x -> UiState.send("chatCmd") { it.put("text", x) } }
            BarraPide(sk, UiState.chatDraft, "Escríbele a ${UiState.chatName}", "chat", Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp), 240, mic = if (UiState.chatMic) ({ fm.clearFocus(); UiState.send("chatMic") }) else null,
                cambia = { UiState.chatDraft = it }) { v -> UiState.chatDraft = ""; UiState.send("chatSend") { it.put("text", v) } }
        }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter).padding(bottom = 132.dp))
    }
}

/** Aún no os habéis dicho nada: Nova, y qué se le puede decir. */
@Composable
private fun Espera(sk: Skin) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val p = sk.pal; val justo = maxHeight < 300.dp; val cabe = maxHeight > 190.dp
    Column(Modifier.fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (cabe) Box(Modifier.padding(bottom = if (justo) 14.dp else 26.dp).spot("chat-mascota")) { BigAvatar(sk, if (justo) 70f else 118f) }
        T("Dime lo que quieras", 23f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, align = TextAlign.Center)
        T("Te pongo música, te cuento qué suena o me dices cómo estás y elijo yo.", 15.5f * sk.tk, p.muted, Modifier.padding(top = 7.dp).widthIn(max = 330.dp), lh = 1.45f, align = TextAlign.Center)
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

/** La forma de un mensaje: redondo, y con la esquina de quien habla en punta si es el [ultimo] de los suyos. */
private fun globo(sk: Skin, mio: Boolean, ultimo: Boolean): RoundedCornerShape {
    val r = (21f * sk.round).dp; val q = (if (ultimo) 5f * sk.round else 21f * sk.round).dp
    return if (mio) RoundedCornerShape(r, r, q, r) else RoundedCornerShape(r, r, r, q)
}

/** Un mensaje: los míos a la derecha, con el color de la app; los de Nova a la izquierda. Mantenerlo pulsado lo copia. */
@Composable
private fun Bubble(m: UiMsg, sk: Skin, ultimo: Boolean, modifier: Modifier) {
    val p = sk.pal; val ctx = LocalContext.current; val haptic = LocalHapticFeedback.current
    Box(modifier.clip(globo(sk, m.me, ultimo)).then(if (m.me) Modifier.background(p.grad) else Modifier.background(ink(.085f))).pointerInput(m.text) {
        detectTapGestures(onLongPress = {
            try {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Órbita", m.text))
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                // (desde Android 13 el propio sistema avisa de que se ha copiado)
                if (Build.VERSION.SDK_INT < 33) Nativo.toast("Mensaje copiado", 1800)
            } catch (ignored: Throwable) { }
        })
    }.padding(horizontal = 16.dp, vertical = 11.dp)) {
        T(m.text, 16f * sk.tk, if (m.me) p.onAccent else p.fg, weight = if (m.me) FontWeight.SemiBold else FontWeight.Normal, lh = 1.4f)
    }
}
