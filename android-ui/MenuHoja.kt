package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 9.0 beta 5 · El menú de una canción (sus tres puntos) y lo que abre, en hojas que suben como las demás. Arriba, quién es y adónde lleva; luego, lo
 * de ponerla y guardarla, lo que se puede crear con ella y, al final, lo suyo: su velocidad, sus datos, quitarla.
 */

/** La canción del menú. (Si se acaba de borrar, la última que hubo: su hoja se está yendo y aún se ve.) */
@Composable
private fun laDelMenu(hoja: String): Track? {
    val ult = remember { arrayOfNulls<Track>(1) }; val t = MenuCancion.track(); if (t != null) ult[0] = t else LaunchedEffect(Unit) { if (ult[0] == null) Ventanas.gone(hoja) else Ventanas.close(hoja) }
    return ult[0]
}
/** Un renglón que se toca: su dibujo, lo que hace y, si hace falta, qué pasa. */
@Composable
private fun FilaMenu(dib: Dibujo, n: String, nota: String, sk: Skin, sitio: String, primero: Boolean = false, peligro: Boolean = false, derecha: @Composable () -> Unit = {}, toca: () -> Unit) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().drawBehind { if (!primero) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }.spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true, onClick = toca).heightIn(min = 54.dp).padding(vertical = 7.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        Dibuja(dib, 22f, if (peligro) p.bad else p.accent)
        Column(Modifier.weight(1f)) { T(n, 15.5f * sk.tk, if (peligro) p.bad else p.fg, weight = FontWeight.Bold, lh = 1.25f); if (nota.isNotEmpty()) T(nota, 13.5f * sk.tk, p.muted, weight = FontWeight.Medium, lh = 1.3f) }
        derecha()
    }
}
/** Algo que se puede crear con ella: su dibujo y, al lado, cómo se llama. */
@Composable
private fun Atajo(sk: Skin, sitio: String, n: String, dib: Dibujo, modifier: Modifier, toca: () -> Unit) {
    val p = sk.pal
    Row(modifier.height(54.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.press(.96f, feel = true, onClick = toca).background(ink(.075f), sk.r(17f)).padding(start = 14.dp, end = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Dibuja(dib, 23f, p.accent)
        BoxWithConstraints(Modifier.weight(1f)) { T(n, tamQueCabe(n, style(40f, p.fg, weight = FontWeight.Bold, lh = 1.25f), maxWidth.value, 15f * min(sk.tk, 1.2f)), p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1) }
    }
}
/** Cuántas veces ha sonado y cuándo fue la última. */
private fun haSonado(t: Track): String {
    if (t.net || t.plays < 1) return ""
    val cuando = if (t.lastPlayed > 0) Recordar.hace(t.lastPlayed.toLong(), System.currentTimeMillis(), Memoria.tz) else ""
    return (if (t.plays == 1) "Ha sonado una vez" else "Ha sonado ${t.plays} veces") + (if (cuando.isEmpty()) "" else if (t.plays == 1) ", $cuando" else ", la última $cuando")
}

@Composable
internal fun MenuHoja(sk: Skin) {
    Ver.mira(); val vn = Ver.n; @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen; val tuyas = UiState.tracks; val t = laDelMenu("more") ?: return
    val p = sk.pal; val cur = Player.current(); val suena = cur != null && cur.id == t.id; val mia = !t.net && !t.demo; val u = remember(t.id, vn, tuyas) { Player.uiTrack(t) }
    fun luego(haz: () -> Unit) { Hojas.fuera("more"); haz() }   // (lo que se elige se hace mientras la hoja baja)
    Hoja("more", sk, "Opciones de ${t.title}") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Cover(u, sk, 68f, 14f)
            Column(Modifier.weight(1f)) {
                T(t.title, 18.5f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.18f, ls = -.025f, maxLines = 2)
                T(listOf(t.artist.ifBlank { if (t.net) "" else "Sin artista" }, if (t.duration > 0) reloj(t.duration) else "", calidadDe(t).first).filter { it.isNotEmpty() }.joinToString(", "), 14f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 2)
                val veces = haSonado(t); if (veces.isNotEmpty()) T(veces, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
            }
            if (!t.net) Box(Modifier.size(44.dp).spot("menu-like").semantics { contentDescription = if (u.liked) "Quitar de favoritas" else "Favorita"; role = Role.Button }.press(.85f, feel = true) { Biblio.like(t.id) }, contentAlignment = Alignment.Center) { HeartIco(Dib.CORAZON, u.liked, t.id, 25f, p.accent, p.muted, 44f) }
        }
        // a quién lleva: todo lo de quien la canta, y su disco
        val quien = remember(t.id, tuyas) { if (t.net) null else Musica.artistas().firstOrNull { t.id in it.ids } }; val disco = remember(t.id, tuyas) { if (t.net) null else Musica.discos().firstOrNull { it.ids.size > 1 && t.id in it.ids } }
        if (quien != null || disco != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            if (quien != null) BotonAj(quien.nombre, sk, Modifier.weight(1f, false).spot("menu-artista"), dib = Dib.QUIEN) { luego { Montones.abre(quien) } }
            if (disco != null) BotonAj(disco.nombre, sk, Modifier.weight(1f, false).spot("menu-disco"), dib = Dib.VINILO) { luego { Montones.abre(disco) } }
        }
        // ponerla y guardarla
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
            for (k in Cola.menu(suena, t.net, t.kind.takeIf { t.net } ?: "", t.demo)) key(k) { when (k) {
                "despues" -> Loseta(sk, "menu-despues", "Después", Dib.LUEGO, dice = "Que suene después de esta") { val nada = cur == null; luego { Player.playNext(t.id); if (!nada) Nativo.toast("Sonará después de esta") } }
                "cola" -> Loseta(sk, "menu-cola", "A la cola", Dib.ALFINAL, dice = "Al final de la cola") { val nada = cur == null; luego { if (nada) Player.playNext(t.id) else { Player.append(listOf(t.id)); Nativo.toast("Añadida al final de la cola") } } }
                "lista" -> Loseta(sk, "menu-list", "A una lista", Dib.ALISTA) { MenuCancion.go("addlist") }
                "comparte" -> Loseta(sk, "menu-share", "Compartir", Dib.COMPARTE) { luego { MenuCancion.share(t) } }
                "clip" -> Loseta(sk, "menu-clip", "Su vídeo", Dib.VIDEO, dice = "Ver su videoclip") { luego { Tubo.clip(t) } }
                "visual" -> Loseta(sk, "menu-viz", "Visual", Dib.SONIDO, dice = "Visualizador") { MenuCancion.go("miniviz") }
                "apunta" -> Loseta(sk, "menu-apunta", "Apuntar", Dib.APUNTA, dice = "Apuntarla para conseguirla") { luego { Deseos.add(t.title, t.artist, "La escuchaste en Órbita"); Nativo.toast("Apuntada en lo que quieres conseguir") } }
            } }
        }
        // lo que se puede hacer con ella
        val crea = ArrayList<@Composable (Modifier) -> Unit>()
        if (Remix.usable(t)) {
            crea.add { m -> Atajo(sk, "menu-remix", "Remix", Dib.REMIX, m) { luego { Remix.open(t.id) } } }
            crea.add { m -> Atajo(sk, "menu-nova", "Que lo haga ${Nova.name()}", Dib.CHISPA, m) { luego { Remix.open(t.id, nova = true) } } }
            crea.add { m -> Atajo(sk, "menu-estudio", "Estudio", Dib.ESTUDIO, m) { luego { Cabina.open(listOf(t.id)) } } }
        }
        if (Karaoke.usable(t)) crea.add { m -> Atajo(sk, "menu-karaoke", "Cantarla", Dib.MIC, m) { luego { Karaoke.open(t) } } }
        if (t.srcKey.startsWith("remix|") && Remix.tieneProyecto(t.id)) crea.add { m -> Atajo(sk, "menu-retocar", "Retocar por secciones", Dib.TONOS, m) { luego { Remix.abreProyecto(t.id) } } }
        if (crea.isNotEmpty()) {
            Titular("Crear con ella", sk, Modifier.padding(top = 20.dp, bottom = 10.dp), 18f)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (dos in crea.chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { for (x in dos) x(Modifier.weight(1f)) } }
        }
        // lo suyo
        if (!t.net) Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            if (suena) { var abierto by remember { mutableStateOf(false) }; val v = MenuCancion.speed
                RenglonAbre(Dib.VELOZ, "Velocidad", "", sk, abierto, { abierto = !abierto }, Modifier.spot("menu-speed"), ancla = "menu-velocidad", primero = true, derecha = { T(Cola.veces(v), 14.5f * sk.tk, if (v == 1f) p.muted else p.accent, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1, num = true) }) { Velocidades(sk) } }
            FilaMenu(Dib.CHISPA, if (suena) "Seguir con parecidas a esta" else "Esta y otras parecidas", "", sk, "menu-parecidas", primero = !suena) { luego { if (suena) Nova.moreLike(t) else Player.playQueue(listOf(t.id) + Cerebro.radioBatch(listOf(t.id)), 0, "radio", suya = true) } }
            if (mia) FilaMenu(Dib.LAPIZ, "Cambiar sus datos", "Título, artista, disco y portada", sk, "menu-edita") { luego { Ventanas.openEdit(t.id) } }
            if (mia) FilaMenu(Dib.CAMPANA, "Ponerla de tono de llamada", "", sk, "menu-ring") { luego { MenuCancion.ringtone(t) } }
            val vetada = remember(t.id, vn) { t.id in Cerebro.ban }
            FilaMenu(if (vetada) Dib.VUELVE else Dib.NUNCA, if (vetada) "Que vuelva a sonar" else "No me la pongas más", if (vetada) "Ahora ${Nova.name()} no la pone nunca" else "Solo sonará si la pones tú", sk, "menu-veta") { luego { if (vetada) { Cerebro.unban(t.id); Ver.bump(); Nativo.toast("«${t.title}» vuelve a sonar") } else { Nova.ban(t); Ver.bump() } } }
            if (t.dev) {
                FilaMenu(Dib.OCULTA, "Ocultar en Órbita", "Sigue en tu móvil", sk, "menu-hide") { MenuCancion.hide(t) }
                FilaMenu(Dib.BORRA, "Borrar del móvil", "", sk, "menu-del", peligro = true) { MenuCancion.deleteFromPhone(t) }
            } else if (mia) {
                val seguro = MenuCancion.armed == "del"; LaunchedEffect(seguro) { if (seguro) { delay(3500); MenuCancion.armed = "" } }
                FilaMenu(Dib.BORRA, if (seguro) "¿Seguro? Toca otra vez" else "Borrar", "", sk, "menu-del", peligro = true) { MenuCancion.deleteMine(t) }
            }
        }
    }
}

// ================================================================ a una lista
@Composable
internal fun ListaHoja(sk: Skin) {
    Ver.mira(); val vn = Ver.n; val p = sk.pal; val t = laDelMenu("addlist") ?: return
    // (en el orden que tenían al abrir: al tocar una no salta de sitio)
    val orden = remember { HashMap<String, Int>() }; val l = remember(vn) { val s = Montones.suyas(); if (orden.isEmpty()) s.forEachIndexed { i, m -> orden[m.clave] = i }; s.sortedBy { orden[it.clave] ?: -1 } }
    Hoja("addlist", sk, "Añadir a una lista", sc = null) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Titular("A una lista", sk); T("«${t.title}»", 15f * sk.tk, p.muted, Modifier.padding(top = 2.dp, bottom = 14.dp), lh = 1.35f, maxLines = 1)
            CampoAj("", if (l.isEmpty()) "Tu primera lista: cómo se llama" else "Nombre de una lista nueva", sk, Modifier.spot("lista-nueva"), max = 60, vacioVale = false) { Montones.crea(it, listOf(t.id)); Nativo.toast("Añadida a «$it»"); Hojas.fuera("addlist") }
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(top = 10.dp, bottom = (if (UiState.teclado) 12f else Bar.inset.toFloat() + 20f).dp)) {
            items(l.size, { l[it].clave }, { "fila" }) { i -> val m = l[i]; val ya = t.id in m.ids
                Renglon9(sk, false, "lista-$i", clave = m.clave, cara = { CaraDe(m, sk, Modifier.size(50.dp).clip(sk.r(11f)), 50f) }, fin = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Marca9(ya, sk) } },
                    toca = { if (ya) { Montones.quita(m, m.ids.indexOf(t.id)); Nativo.toast("Quitada de «${m.nombre}»") } else { Montones.suma(m.clave, listOf(t.id)); Hojas.fuera("addlist") } }) {
                    T(m.nombre, 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1); T(Discoteca.canciones(m.ids.size), 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
                }
            }
        }
    }
}

// ================================================================ la velocidad
/** La barra (de la mitad al doble) y las de siempre, a un toque. */
@Composable
internal fun Velocidades(sk: Skin) {
    val v = MenuCancion.speed
    Barra("Más despacio o más deprisa, en el mismo tono", Cola.veces(v), v, .5f, 2f, .05f, sk) { MenuCancion.changeSpeed((it * 100).roundToInt() / 100f) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(7.dp)) { for (x in listOf(.75f, 1f, 1.25f, 1.5f, 2f)) BotonAj(Cola.veces(x), sk, Modifier.weight(1f).spot("speed-$x"), principal = v == x, justo = true) { MenuCancion.changeSpeed(x) } }
}
@Composable
internal fun VelHoja(sk: Skin) { @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen; Hoja("speed", sk, "Velocidad") { Titular("Velocidad", sk); T("Al cerrar Órbita vuelve a la normal.", 15f * sk.tk, sk.pal.muted, Modifier.padding(top = 2.dp), lh = 1.4f); Velocidades(sk) } }

// ================================================================ dormir
/** «Se para a la 1:32». */
private fun paraA(ts: Long): String { val c = java.util.Calendar.getInstance(); c.timeInMillis = ts; val h = c.get(java.util.Calendar.HOUR_OF_DAY); return (if (h == 1 || h == 13) "Se para a la " else "Se para a las ") + h + ":" + "${c.get(java.util.Calendar.MINUTE)}".padStart(2, '0') }
/** Lo más que se puede poner girando la luna, en minutos (una vuelta entera); va de cinco en cinco. */
private const val VUELTA = 120f

/** El temporizador, como un reloj de cocina: la luna recorre su órbita y, al volver arriba, se acaba la música. Se pone girándola con el dedo. */
@Composable
private fun Luna9(sk: Skin, pon: (String) -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val g = Ventanas.gen; var queda by remember { mutableFloatStateOf(0f) }; var coge by remember { mutableFloatStateOf(-1f) }; val ya by rememberUpdatedState(pon)
    LaunchedEffect(g) { while (true) { queda = max(0L, Player.sleepLeft() ?: 0L) / 60000f; reposa(1000) } }
    val m = if (coge >= 0f) coge else queda; val va = remember { Animatable(0f) }; LaunchedEffect(m, coge >= 0f) { if (coge >= 0f || lv == 0 || abs(va.value - m) < .5f) va.snapTo(m) else va.animateTo(m, tween(Mov.ms(lv, 700), easing = CURVA)) }
    val alza = enciende(coge >= 0f, 180); val noche = remember(p.accent, p.accent2) { Brush.sweepGradient(0f to p.accent, .955f to p.accent2, .965f to p.accent, 1f to p.accent) }
    Box(Modifier.size(212.dp).spot("sleep-luna").semantics { contentDescription = "Girar la luna para poner el tiempo" }.pointerInput(Unit) {
        val c = Offset(size.width / 2f, size.height / 2f)
        fun ang(o: Offset): Float = ((Math.toDegrees(atan2((o.y - c.y).toDouble(), (o.x - c.x).toDouble())) + 450.0) % 360.0).toFloat()
        fun dif(a: Float, b: Float): Float = ((a - b + 540f) % 360f) - 180f
        awaitEachGesture {
            val a = awaitFirstDown(); if ((a.position - c).getDistance() < size.width * .27f) return@awaitEachGesture   // (en medio no se coge nada)
            a.consume(); var antes = ang(a.position); val esta = va.value / VUELTA * 360f; var giro = if (abs(dif(antes, esta)) < 26f) esta else antes   // (cogida por la luna, sigue desde ella; en otro sitio, viene al dedo)
            fun marca() { val x = (giro / 360f * VUELTA / 5f).roundToInt() * 5f; if (x != coge) { if (coge >= 0f) Nativo.haptic(longArrayOf(0, 5)); coge = x } }
            marca()
            try { drag(a.id) { ch -> val x = ang(ch.position); giro = (giro + dif(x, antes)).coerceIn(0f, 360f); antes = x; marca(); ch.consume() } }
            finally { val x = coge; queda = x; coge = -1f; ya(if (x < 1f) "off" else "${x.toInt()}") }
        }
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.width / 2 - 20 * density; val w = 9 * density; val x = (va.value / VUELTA).coerceIn(0f, 1f); val gr = Math.PI.toFloat() * (2 * x - .5f); val luna = Offset(center.x + r * cos(gr), center.y + r * sin(gr))
            drawCircle(ink(.1f), r, style = Stroke(w))
            for (i in 0 until 8) { val q = Math.PI.toFloat() * i / 4; drawCircle(ink(if (i % 2 == 0) .34f else .18f), (if (i % 2 == 0) 2f else 1.5f) * density, Offset(center.x + (r - 17 * density) * sin(q), center.y - (r - 17 * density) * cos(q))) }
            if (x > 0f) rotate(-90f) { drawArc(noche, 0f, 360f * x, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round)) }
            // la luna, con sus cráteres
            val l = (14f + 3f * alza.value) * density; drawCircle(Brush.radialGradient(0f to p.accent2.copy(alpha = .5f), 1f to Color.Transparent, center = luna, radius = l * 2.1f), l * 2.1f, luna)
            drawCircle(Brush.radialGradient(0f to Color(0xFFFFFDF4), 1f to Color(0xFFD9D4EA), center = luna - Offset(l * .35f, l * .35f), radius = l * 1.7f), l, luna)
            for ((dx, dy, k) in CRATERES) drawCircle(Color(0x33584E7A), l * k, luna + Offset(l * dx, l * dy))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (m <= 0f) { T("Gira la luna", 17f * min(sk.tk, 1.15f), p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.02f, maxLines = 1); T("y elige cuánto", 13.5f * min(sk.tk, 1.15f), p.muted, lh = 1.35f, maxLines = 1) }
            else { Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) { T("${ceil(m).toInt()}", 46f, p.fg, family = Display, weight = FontWeight.Black, lh = 1f, ls = -.05f, maxLines = 1, num = true); T("min", 15f, p.muted, Modifier.padding(bottom = 6.dp), weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1) }
                T(paraA(System.currentTimeMillis() + (m * 60000).toLong()), 13.5f * min(sk.tk, 1.15f), p.muted, Modifier.padding(top = 3.dp), lh = 1.35f, maxLines = 1) }
        }
    }
}
private val CRATERES = listOf(Triple(-.3f, -.18f, .24f), Triple(.34f, .22f, .19f), Triple(-.1f, .5f, .14f))

@Composable
internal fun DormirHoja(sk: Skin) {
    val p = sk.pal; @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen; Ver.mira(); val on = (Player.sleepLeft() ?: 0L) > 0L; val cs = rememberCoroutineScope()
    Hoja("sleep", sk, "Temporizador para dormir") {
        Titular("Dormir", sk); T("La música va bajando y se para sola. ${Nova.name()} te dará las buenas noches.", 15f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.4f)
        Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp), contentAlignment = Alignment.Center) { Luna9(sk) { v -> if (v != "off" || (Player.sleepLeft() ?: 0L) > 0L) Player.setSleep(v) } }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (tres in listOf("15" to "15 min", "30" to "30 min", "45" to "45 min", "60" to "1 hora", "90" to "1 h 30", "track" to "Tras esta").chunked(3)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                // (la luna llega a su sitio y la hoja se va)
                for ((v, n) in tres) BotonAj(n, sk, Modifier.weight(1f).spot("sleep-$v"), justo = true) { Player.setSleep(v); cs.launch { delay(if (Mov.nivel() == 0) 0L else 750L); Hojas.fuera("sleep") } }
            }
            if (on) BotonAj("Quitar el temporizador", sk, Modifier.fillMaxWidth().spot("sleep-off")) { Player.setSleep("off") }
        }
        val c = Alarma.cfg()
        FilaMenu(Dib.RELOJ, "Despertador", if (c.on) "${Alarma.hm(c.h, c.m)}, ${Alarma.daysText(c.days)}" else "Que te despierte tu música", sk, "sleep-despertador", primero = true, derecha = { Dibuja(Dib.SIGUE, 20f, p.muted) }) { Hojas.fuera("sleep"); if (!Dos.on) Ventanas.close("np"); Nativo.go("ajustes"); Aj.entra("des") }
    }
}

// ================================================================ el visualizador
@Composable
internal fun VisualHoja(sk: Skin) {
    Ver.mira(); val p = sk.pal; val on = MiniVisual.on(); val va = MiniVisual.style(); val grande = Ventanas.vizOn
    Hoja("miniviz", sk, "Visualizador") {
        Titular("Visualizador", sk, Modifier.padding(bottom = 4.dp))
        FilaMenu(Dib.NIVEL, "En la barra", "La línea de la canción se mueve con lo que suena", sk, "miniviz-barra", primero = true, derecha = { Interruptor(sk, on, ink(.18f)) }) { MiniVisual.set(!on) }
        Column(Modifier.padding(top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for (dos in MiniVisual.STYLES.chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) { for ((id, n) in dos) key(id) {
                val sel = on && id == va; val x = enciende(sel, 220)
                Column(Modifier.weight(1f).spot("miniviz-$id").semantics(mergeDescendants = true) { role = Role.RadioButton; selected = sel }.press(.96f, feel = true) { MiniVisual.pick(id) }.background(ink(.06f), sk.r(17f)).drawBehind { val v = x.value; if (v > 0f) { val g = 2 * density; drawRoundRect(p.accent, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(17 * sk.round * density), Stroke(g), alpha = v) } }.padding(horizontal = 12.dp, vertical = 11.dp), Arrangement.spacedBy(7.dp)) {
                    VisualSeek(sk, id, .42f, false, Modifier.fillMaxWidth().height(36.dp), demo = true); T(n, 14.5f * sk.tk, if (sel) p.fg else p.muted, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
                }
            } }
        }
        FilaMenu(Dib.SONIDO, "En grande", "En el sitio de la portada", sk, "miniviz-grande", derecha = { Interruptor(sk, grande, ink(.18f)) }) { VizCtl.setNP(!grande) }
        FilaMenu(Dib.SUBE, "A pantalla completa", "", sk, "miniviz-todo", derecha = { Dibuja(Dib.SIGUE, 20f, p.muted) }) { Hojas.fuera("miniviz"); VizCtl.openFull() }
    }
}

// ================================================================ sus datos y su letra
/** Un campo con su nombre encima. Mientras se escribe, debajo sale lo que ya tienes y se le parece ([sugiere]). */
@Composable
private fun ColumnScope.Campo8(n: String, valor: String, sk: Skin, sitio: String, sugiere: List<String> = emptyList(), cambia: (String) -> Unit) {
    val p = sk.pal; val fm = LocalFocusManager.current; var dentro by remember { mutableStateOf(false) }; val luz = enciende(dentro); val ro = LocalEsquina.current
    T(n, 14f * sk.tk, p.muted, Modifier.padding(top = 14.dp, bottom = 6.dp), weight = FontWeight.SemiBold, lh = 1.3f)
    Box(Modifier.fillMaxWidth().height(50.dp).spot(sitio).drawBehind { hondo(p, 18 * ro() * density, 1.dp.toPx(), lerp(ink(.14f), p.accent, luz.value)) }) {
        BasicTextField(valor, { cambia(it.replace('\n', ' ')) }, Modifier.fillMaxSize().onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = n }, singleLine = true, textStyle = style(16f * sk.tk, p.fg, weight = FontWeight.Medium), cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { if (!fm.moveFocus(FocusDirection.Down)) fm.clearFocus() }), decorationBox = { campo -> Box(Modifier.fillMaxSize().padding(horizontal = 17.dp), contentAlignment = Alignment.CenterStart) { campo() } })
    }
    Pliega(dentro && sugiere.isNotEmpty()) { Row(Modifier.padding(top = 8.dp).sangra(20.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) { for ((i, x) in sugiere.withIndex()) BotonAj(x, sk, Modifier.widthIn(max = 220.dp).spot("$sitio-$i"), justo = true) { cambia(x); fm.clearFocus() } } }
}

@Composable
internal fun EditaHoja(sk: Skin) {
    val clip = Ventanas.editKind == "clip"; val ult = remember { arrayOfNulls<Track>(1) }; if (!clip) Lib.byId(Ventanas.editId)?.let { ult[0] = it }; val t = ult[0]
    if (!clip && t == null) { LaunchedEffect(Unit) { Ventanas.gone("edit") }; return }
    Hoja("edit", sk, if (clip) "Nombre de la grabación" else "Cambiar sus datos", { BotonPie(sk, "Guardar", "edita-guarda", Modifier.fillMaxWidth(), principal = true) { Ventanas.saveEdit() } }) {
        Titular(if (clip) "Cómo se llama" else "Sus datos", sk)
        if (!clip && t != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            val cg = Ventanas.editCoverGen; val nb = Ventanas.editCover; val quita = Ventanas.editCoverSet && nb == null; val img = remember(cg, nb) { nb?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
            Box(Modifier.size(104.dp).clip(sk.r(16f))) {
                if (Ventanas.editCoverSet && img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else { val u = Player.uiTrack(t); Cover(if (quita) UiTrack("none", u.title, u.artist, u.album, u.folder, u.dur, u.added, u.plays, u.last, u.liked, u.demo, u.mine, u.dev, false, u.hue) else u, sk, 104f, 16f) }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { BotonAj("Cambiar la portada", sk, Modifier.spot("edita-portada"), justo = true) { Ventanas.pickCover() }; if (!quita && (Lib.coverFile(t) != null || nb != null)) BotonAj("Quitarla", sk, Modifier.spot("edita-sin"), justo = true) { Ventanas.editCover = null; Ventanas.editCoverSet = true; Ventanas.editCoverGen++ } }
        }
        Campo8(if (clip) "Nombre" else "Título", Ventanas.editTitle, sk, "edita-titulo") { Ventanas.editTitle = it.take(160) }
        if (!clip) {
            // (con lo que ya tienes: así no queda el mismo artista escrito de dos maneras)
            val a = Ventanas.editArtist; val d = Ventanas.editAlbum; val qa = Hallar.llana(a); val qd = Hallar.llana(d)
            val artistas = remember(qa) { if (qa.length < 2) emptyList() else Musica.artistas().map { it.nombre }.filter { val n = Hallar.llana(it); qa in n && n != qa }.take(5) }
            val discos = remember(qa, qd) { val l = Musica.discos(); (l.filter { Hallar.llana(it.sub) == qa } + (if (qd.length < 2) emptyList() else l)).map { it.nombre }.distinct().filter { val n = Hallar.llana(it); qd in n && n != qd }.take(5) }
            Campo8("Artista", a, sk, "edita-artista", artistas) { Ventanas.editArtist = it.take(160) }
            Campo8("Disco", d, sk, "edita-disco", discos) { Ventanas.editAlbum = it.take(160) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** La letra de una canción: escribirla o pegarla (con tiempos irá a la vez que la música), o dejarla vacía para borrarla. */
@Composable
internal fun LetraHoja(sk: Skin) {
    val p = sk.pal; val ro = LocalEsquina.current; var dentro by remember { mutableStateOf(false) }; val luz = enciende(dentro); @Suppress("DEPRECATION") val copia = androidx.compose.ui.platform.LocalClipboardManager.current
    Hoja("lyedit", sk, "Letra de «${Ventanas.lyEditTitle}»", { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BotonPie(sk, "Pegar", "letra-pega", Modifier.weight(1f)) { val x = copia.getText()?.text.orEmpty(); if (x.isBlank()) Nativo.toast("No hay nada copiado") else Ventanas.lyText = (if (Ventanas.lyText.isBlank()) x else Ventanas.lyText.trimEnd() + "\n" + x).take(20000) }
        BotonPie(sk, "Guardar", "letra-guarda", Modifier.weight(1.4f), principal = true) { Letras.save(Ventanas.lyEditId, Ventanas.lyText); Hojas.fuera("lyedit") }
    } }) {
        Titular("Su letra", sk); T("«${Ventanas.lyEditTitle}»", 15f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 1)
        T("Si cada verso lleva su tiempo, como [01:23.45], irá a la vez que la canción. Déjala vacía para borrarla.", 15f * sk.tk, p.muted, Modifier.padding(top = 10.dp, bottom = 12.dp), lh = 1.4f)
        BasicTextField(Ventanas.lyText, { Ventanas.lyText = it.take(20000) }, Modifier.fillMaxWidth().heightIn(min = 230.dp).spot("letra-texto").onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = "La letra" }.drawBehind { hondo(p, 18 * ro() * density, 1.dp.toPx(), lerp(ink(.14f), p.accent, luz.value)) }.padding(horizontal = 16.dp, vertical = 14.dp),
            textStyle = style(16f * sk.tk, p.fg, lh = 1.5f), cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))
    }
}

// ================================================================ lo nuevo
/** «Órbita se ha actualizado»: lo que trae esta versión. */
@Composable
internal fun NovedadesHoja(sk: Skin) {
    val p = sk.pal
    Hoja("news", sk, Novedades.titulo, { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BotonPie(sk, "Vale", "news-vale", Modifier.weight(1f)) { Hojas.fuera("news") }
        BotonPie(sk, "Ver mi música", "news-ver", Modifier.weight(1.5f), principal = true) { Hojas.fuera("news"); Nativo.go("biblioteca") }
    } }) {
        Titular(Novedades.titulo, sk); T(Novedades.ver, 15f * sk.tk, p.muted, Modifier.padding(top = 2.dp, bottom = 6.dp), lh = 1.35f)
        for ((i, x) in Novedades.items.withIndex()) Row(Modifier.cascade(min(i, 9)).padding(top = 13.dp), Arrangement.spacedBy(13.dp)) {
            // (cada una, con su planetita en los colores del momento)
            Spacer(Modifier.padding(top = (15f * sk.tk * .72f - 4.5f).coerceAtLeast(0f).dp).size(9.dp).drawBehind { drawCircle(cssLinear(120f, size, 0f to p.accent, 1f to p.accent2)) })
            val txt = remember(x, p.fg) { buildAnnotatedString { x.split("**").forEachIndexed { k, s -> if (k % 2 == 1) { pushStyle(SpanStyle(color = p.fg, fontWeight = FontWeight.Bold)); append(s); pop() } else append(s) } } }
            BasicText(txt, Modifier.weight(1f).lines(15f * sk.tk * 1.45f), style = style(15f * sk.tk, p.muted, lh = 1.45f))
        }
    }
}
