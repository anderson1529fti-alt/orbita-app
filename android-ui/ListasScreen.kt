package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 9.0 beta 5 · «Listas»: las tuyas y las que Nova hace sola, todas en cuadrícula. Una lista es un taco de fundas: las suyas asoman por
 * detrás y se abren al tocarlo. Las de Nova llevan su astro, con las portadas de lo que hay dentro girando a su alrededor.
 */
internal object Listados {
    val grid = LazyGridState()
    /** Qué se ve: "" (todas), «mias» o «nova». */
    var ver by mutableStateOf(""); private set
    fun mira(que: String) { ver = que }
    val ORDEN = listOf("recent" to "Recientes", "name" to "Por nombre", "n" to "Más canciones")
    fun orden(): String = Prefs.str("lSort", "recent").let { o -> if (ORDEN.any { it.first == o }) o else "recent" }
    fun ordena(o: String) = Ajustes.set("lSort", o)

    /** Las tuyas, en su orden; delante, las canciones a las que les has dado al corazón. */
    fun tuyas(orden: String): List<Monton> {
        val l = Montones.suyas(); val van = when (orden) { "name" -> l.sortedBy { Discoteca.llave(it.nombre) }; "n" -> l.sortedByDescending { it.ids.size }; else -> l }
        return listOfNotNull(Montones.favoritas()) + van
    }
    /** Las de Nova, como estaban la última vez que se contaron (null: aún no). */
    var novas by mutableStateOf<List<Monton>?>(null); private set
    /** Las que Nova puede hacer ahora mismo. Se cuentan con todo lo escuchado: siempre aparte, sin parar la pantalla. */
    fun deNova(): List<Monton> = try {
        val ya = System.currentTimeMillis(); val c = Calendar.getInstance(Memoria.tz).also { it.timeInMillis = ya }
        val son = Cerebro.pool().filter { !it.demo }.map { Solas.Suya(it.id, Biblio.plays(it), it.skips, Cerebro.vec(it)?.get(0), Biblio.liked(it), it.addedAt, it.lastPlayed) }
        Solas.listas(Memoria.ultimas(ya - Solas.DIAS * 86_400_000L), son, ya, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK) - 1, Libreta.salida()?.clase ?: "").map { Montones.de(it) }
    } catch (ignored: RuntimeException) { novas ?: emptyList() }   // (tu música cambiaba justo entonces: a la próxima)
    suspend fun cuenta() { val l = withContext(Dispatchers.Default) { deNova() }; val a = novas; if (a == null || a.map { it.clave to it.ids } != l.map { it.clave to it.ids }) novas = l }

    /** (pruebas) lo que hay */
    fun natInfo(): JSONObject = JSONObject().put("ver", ver).put("orden", orden()).put("tuyas", JSONArray(tuyas(orden()).map { it.nombre })).put("nova", JSONArray((novas ?: emptyList()).map { it.clave })).put("suena", Montones.puesta)
}

@Composable
internal fun ListasScreen() {
    val sk = rememberSkin(); val p = sk.pal; val l = Listados.grid; val d = LocalDensity.current.density; val lv = Mov.nivel(); Ver.mira(); val n = Ver.n; val orden = Listados.orden(); val tracks = UiState.tracks
    val tuyas = remember(n, tracks, orden) { Listados.tuyas(orden) }; LaunchedEffect(tracks, n) { Listados.cuenta() }
    val novas = Listados.novas ?: emptyList(); val dos = tuyas.isNotEmpty() && novas.isNotEmpty(); val ver = if (dos) Listados.ver else ""; val propias = remember(tuyas) { tuyas.count { it.tipo == "lista" } }
    val otra = remember { intArrayOf(Canta.otraVez) }; LaunchedEffect(Canta.otraVez) { if (Canta.otraVez != otra[0]) { otra[0] = Canta.otraVez; if (lv == 0) l.scrollToItem(0) else l.animateScrollToItem(0) } }
    val antes = remember { arrayOf(ver, orden) }; if (antes[0] != ver || antes[1] != orden) { if (antes[0] != ver) Cascada.enter(); antes[0] = ver; antes[1] = orden; if (l.firstVisibleItemIndex > 0) l.requestScrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hueco = 16f; val lados = 20f; val util = maxWidth.value - 2 * lados; val cols = max(2, ((util + hueco) / (184 + hueco)).toInt()); val lado = (util - hueco * (cols - 1)) / cols; val todo: (Any) -> GridItemSpan = { GridItemSpan(cols) }
        LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), l, PaddingValues(start = lados.dp, end = lados.dp, top = DINTEL.dp, bottom = Tubo.viewBottom() + 12.dp), horizontalArrangement = Arrangement.spacedBy(hueco.dp)) {
            // (lo que llegue después por encima no se queda escondido)
            item("#arriba", { todo(0) }) { }
            if (dos) item("#fichas", { todo(0) }) { Fichitas(remember { listOf("" to "Todas", "mias" to "Tuyas", "nova" to "De ${Nova.name()}") }, ver, sk, "lis", Modifier.sangra(lados.dp).padding(top = 2.dp, bottom = 6.dp)) { Listados.mira(it) } }
            if (ver != "nova") {
                if (tuyas.isEmpty()) item("#primera", { todo(0) }) { Primera(sk, Listados.novas?.isNotEmpty() == true) }
                if (propias > 0) item("#cuantas", { todo(0) }) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(if (propias == 1) "1 lista" else "$propias listas", 14.5f * sk.tk, p.muted, Modifier.weight(1f).spot("lis-cuantas"), weight = FontWeight.Medium, lh = 1.3f, maxLines = 1)
                        if (propias > 1) Box(Modifier.offset(x = 6.dp)) { Ordenar(Listados.ORDEN, orden, sk, "lis-orden") { Listados.ordena(it) } }
                    }
                }
                celdas(tuyas, sk, lado, lv, 0, "lis")
                if (tuyas.isNotEmpty()) item("#nueva", contentType = "celda") { HuecoNuevo(sk, lado, mueve(lv, tuyas.size)) }
            }
            if (ver != "mias" && novas.isNotEmpty()) {
                item("#nova", { todo(0) }) { Column(Modifier.fillMaxWidth().padding(top = if (ver == "nova") 8.dp else 14.dp, bottom = 14.dp)) {
                    if (ver.isEmpty()) Titular("De ${Nova.name()}", sk, tam = 20f)
                    T("Se ponen al día solas con lo que escuchas.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 3.dp), lh = 1.38f)
                } }
                celdas(novas, sk, lado, lv, if (ver == "nova") 0 else tuyas.size + 1, "lis-n")
            }
            if (Listados.novas?.isEmpty() == true) item("#pronto", { todo(0) }) { Pronto(sk) }
        }
        Dintel(sk, "Listas", { if (l.firstVisibleItemIndex > 1) 1f else min(1f, l.firstVisibleItemScrollOffset / (36 * d)) }) { Redondo(Dib.SUMA, "Lista nueva", p.fg, "lis-mas", 23f) { Ventanas.open("nuevalista") } }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

/** Cómo entra una celda, y cómo se va a su sitio nuevo si cambia el orden. */
@Composable
private fun LazyGridItemScope.mueve(lv: Int, i: Int): Modifier = (if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 220)), if (lv == 1) null else tween(Mov.ms(lv, 380), easing = CURVA), tween(Mov.ms(lv, 150)))).cascade(i)
private fun LazyGridScope.celdas(son: List<Monton>, sk: Skin, lado: Float, lv: Int, van: Int, sitio: String) =
    items(son.size, { "l:" + son[it].tipo + son[it].clave }, contentType = { "celda" }) { i -> val m = son[i]; Lista9(m, sk, lado, "$sitio-$i", mueve(lv, van + i), Montones.esta(m), { Montones.pon(m) }) { Montones.abre(m) } }

// ================================================================ una lista
/** Lo que asoman por arriba las fundas de detrás, en dp. */
private const val ASOMAN = 12f

/** Una lista: su portada, con otras dos fundas asomando detrás, su nombre y lo que dura. El triángulo la pone (o la para); lo demás, la abre. */
@Composable
internal fun Lista9(m: Monton, sk: Skin, lado: Float, sitio: String, modifier: Modifier = Modifier, esta: Boolean = false, pon: () -> Unit, toca: () -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val x = remember { Animatable(0f) }; val cs = rememberCoroutineScope(); val ya by rememberUpdatedState(toca); val anda = esta && Bar.playing
    val tono = remember(m) { ASTROS[m.clave]?.tono ?: tonoDe(m) }; val cerca = lerp(p.bg, hsl(tono, .55f, if (p.light) .6f else .56f), .52f); val lejos = lerp(p.bg, hsl(tono, .55f, if (p.light) .6f else .56f), .27f)
    // (mientras suena, lo de dentro flota: va y viene despacio, y al parar vuelve a su sitio)
    val t = pulso(anda); val va = animateFloatAsState(if (anda) 1f else 0f, tween(Mov.ms(lv, 900)), label = "flota")
    Column(modifier.width(lado.dp).spot(sitio).semantics(mergeDescendants = true) { role = Role.Button; onClick { ya(); true } }.pointerInput(Unit) {
        detectTapGestures(onPress = { if (lv > 0) cs.launch { x.animateTo(1f, tween(380, easing = CURVA)) }; tryAwaitRelease(); cs.launch { x.animateTo(0f, tween(420, easing = CURVA)) } }, onTap = { Toque.tick(); ya() })
    }.padding(bottom = 22.dp)) {
        Box(Modifier.size(lado.dp, (lado + ASOMAN).dp).drawBehind {
            val k = x.value; val r = CornerRadius(13 * sk.round * density); val alto = 44 * density
            var a = size.width * (.115f - .02f * k); drawRoundRect(lejos, Offset(a, -5 * k * density), Size(size.width - 2 * a, alto), r)
            a = size.width * (.055f - .01f * k); drawRoundRect(cerca, Offset(a, (6 - 3.5f * k) * density), Size(size.width - 2 * a, alto), r)
        }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.size(lado.dp).graphicsLayer { val k = x.value; scaleX = 1f - .018f * k; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 1f) }.glow(Color(0x59000000), (15 * sk.round).dp, 10.dp, 1.dp, 0.dp).clip(sk.r(16f))) {
                CaraDe(m, sk, Modifier.fillMaxSize(), lado) { 13f * x.value + 7f * va.value * sin(t() * 1.1f) }
                if (m.ids.isNotEmpty()) Box(Modifier.align(Alignment.BottomEnd).size(56.dp).spot("$sitio-pon").semantics { contentDescription = (if (anda) "Pausar " else "Reproducir ") + m.nombre; role = Role.Button }.press(.88f, feel = true, onClick = pon), contentAlignment = Alignment.Center) {
                    val luz = enciende(esta)
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xA6100B1C)).aColor(p) { luz.value }, contentAlignment = Alignment.Center) { if (esta) Sonando(p.onAccent, Bar.playing, Modifier.size(20.dp, 17.dp)) else Dibuja(Dib.PLAY, 21f, Color.White) }
                }
            }
        }
        T(m.nombre, 15.5f * sk.tk, if (esta) p.accent else p.fg, Modifier.padding(top = 10.dp), weight = FontWeight.Bold, lh = 1.24f, ls = -.01f, maxLines = 2)
        T(if (m.ids.isEmpty()) "Sin canciones todavía" else Discoteca.canciones(m.ids.size), 13.5f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 1)
    }
}

/** El hueco que queda después de las tuyas: para otra. */
@Composable
private fun HuecoNuevo(sk: Skin, lado: Float, modifier: Modifier) {
    val p = sk.pal
    Column(modifier.width(lado.dp).padding(top = ASOMAN.dp, bottom = 22.dp).spot("lis-nueva").semantics(mergeDescendants = true) { contentDescription = "Lista nueva"; role = Role.Button }.press(.96f, feel = true) { Ventanas.open("nuevalista") }) {
        Box(Modifier.size(lado.dp).dashed(ink(.2f), (16 * sk.round).dp, 1.6.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(54.dp).background(p.wash, CircleShape), contentAlignment = Alignment.Center) { Dibuja(Dib.SUMA, 26f, p.accent, sw = 2.2f) } }
        T("Lista nueva", 15.5f * sk.tk, p.muted, Modifier.padding(top = 10.dp), weight = FontWeight.SemiBold, lh = 1.24f, maxLines = 1)
    }
}

/** Todavía sin ninguna lista tuya: qué es y cómo se empieza ([corta]: debajo ya están las de Nova, y no hay que taparlas). */
@Composable
private fun Primera(sk: Skin, corta: Boolean) = if (corta) Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp).recuadro(sk, false, 20f).padding(16.dp)) {
    val p = sk.pal
    T("Tu primera lista", 17f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.02f)
    T("Junta las canciones que van contigo: las del coche, las de una fiesta, las de quedarse en casa.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 4.dp), lh = 1.38f)
    HFlow(8.dp, 8.dp, Modifier.padding(top = 12.dp)) { BotonAj("Crear una lista", sk, Modifier.spot("lis-crea"), true, dib = Dib.SUMA) { Ventanas.open("nuevalista") }; BotonAj("Que la haga ${Nova.name()}", sk, Modifier.spot("lis-pide"), dib = Dib.CHISPA) { Ventanas.open("mezcla") } }
} else Vacio9("Tu primera lista", "Junta las canciones que van contigo: las del coche, las de una fiesta, las de quedarse en casa.", sk, Modifier.padding(top = 6.dp), Dib.LISTAS) {
    BotonDib("Crear una lista", Dib.SUMA, sk, "lis-crea", Modifier.padding(top = 18.dp).widthIn(max = 260.dp).fillMaxWidth(), true) { Ventanas.open("nuevalista") }
    BotonDib("Que la haga ${Nova.name()}", Dib.CHISPA, sk, "lis-pide", Modifier.padding(top = 10.dp).widthIn(max = 260.dp).fillMaxWidth()) { Ventanas.open("mezcla") }
}

/** Nova aún no puede hacer las suyas: qué hará y qué le falta. */
@Composable
private fun Pronto(sk: Skin) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).recuadro(sk, false, 20f).padding(horizontal = 16.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(58.dp).clip(sk.r(14f))) { CaraNova("n-noches", emptyList(), sk, Modifier.fillMaxSize(), 58f) }
        Column(Modifier.weight(1f)) {
            T("${Nova.name()} te hará listas sola", 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f)
            T("Tus mañanas, tus noches, las del coche, para entrenar… Saldrán aquí cuando te haya escuchado un poco más.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 3.dp), lh = 1.38f)
        }
    }
}

// ================================================================ sus caras
/** El astro de una lista de Nova: sus dos colores y su dibujo. */
internal class Astro(val tono: Float, val fondo: Float, val dib: Dibujo)
internal val ASTROS: Map<String, Astro> = mapOf(
    "fav" to Astro(346f, 306f, Dibujo("", Dib.CORAZON)), "n-finde" to Astro(318f, 268f, Dib.COPA), "n-mananas" to Astro(41f, 12f, Dib.SOL), "n-noches" to Astro(252f, 230f, Dib.LUNA), "n-coche" to Astro(206f, 234f, Dib.COCHE),
    "n-nunca" to Astro(150f, 186f, Dib.ESTRELLA), "n-vuelve" to Astro(24f, 344f, Dib.VUELVE), "n-nuevas" to Astro(84f, 158f, Dib.COPIA), "n-energia" to Astro(6f, 332f, Dib.RAYO), "n-calma" to Astro(180f, 214f, Dib.OLA)
)
/** Las portadas que giran: en qué órbita (parte del lado), dónde paran (grados) y cuánto miden (parte del lado). */
private val GIRAN = listOf(Triple(.66f, -44f, .315f), Triple(.40f, -86f, .215f))

/** La cara de lo que hace Nova: su astro encendido en una esquina y, en sus órbitas, las portadas de lo que lleva dentro ([giro]: cuántos grados se han movido). */
@Composable
internal fun CaraNova(clave: String, ids: List<String>, sk: Skin, modifier: Modifier, lado: Float, giro: () -> Float = { 0f }) {
    val a = ASTROS[clave] ?: ASTROS.getValue("n-nunca"); val chica = lado < 84; val cx = if (chica) .5f else .285f; val cy = if (chica) .5f else .715f; val nucleo = if (chica) .29f else .185f
    Box(modifier.drawWithCache {
        val w = size.width; val c = Offset(w * cx, size.height * cy); val r = w * nucleo
        val cielo = Brush.radialGradient(0f to hsl(a.tono, .85f, .6f), .3f to hsl(a.tono, .76f, .45f), 1f to hsl(a.fondo, .68f, .15f), center = c, radius = w * (if (chica) .78f else 1.08f))
        val halo = Brush.radialGradient(0f to Color.White.copy(alpha = .55f), .5f to Color.White.copy(alpha = .3f), 1f to Color.Transparent, center = c, radius = r * 1.75f); val astro = Brush.radialGradient(0f to hsl(a.tono, 1f, .97f), 1f to hsl(a.tono, .95f, .8f), center = Offset(c.x - r * .3f, c.y - r * .3f), radius = r * 1.5f)
        val g = density * 1.2f; val orbitas = if (chica) floatArrayOf(.41f) else floatArrayOf(.40f, .66f, .93f)
        onDrawBehind {
            drawRect(cielo); drawCircle(halo, r * 1.75f, c)
            for ((i, o) in orbitas.withIndex()) drawCircle(Color.White.copy(alpha = (.34f - .09f * i)), w * o, c, style = Stroke(g))
            // (una luna suelta, que se mueve con ellas)
            val an = Math.toRadians((if (chica) -48f else -8f) + giro() * 1.6).toFloat(); val o = w * orbitas[0]; drawCircle(Color.White.copy(alpha = .92f), w * (if (chica) .045f else .024f), Offset(c.x + o * cos(an), c.y + o * sin(an)))
            drawCircle(astro, r, c)
        }
    }) {
        val dib = lado * nucleo * 1.12f
        Box(Modifier.size(dib.dp).graphicsLayer { translationX = (lado * cx - dib / 2) * density; translationY = (lado * cy - dib / 2) * density }) { Dibuja(a.dib, dib, hsl(a.tono, .8f, .26f), sw = 2.1f) }
        if (!chica) GIRAN.forEachIndexed { i, (o, ang, mide) -> ids.getOrNull(i)?.let { id -> key(id) {
            val s = lado * mide; val c = remember(id) { Inicio.cover(Lib.byId(id)) }
            Box(Modifier.size(s.dp).graphicsLayer { val an = Math.toRadians((ang + giro() * (1.3f - .3f * i)).toDouble()); translationX = (lado * (cx + o * cos(an).toFloat()) - s / 2) * density; translationY = (lado * (cy + o * sin(an).toFloat()) - s / 2) * density }
                .glow(Color(0x73000000), s.dp, 7.dp, 2.dp, 0.dp).clip(CircleShape).border(1.6.dp, Color.White.copy(alpha = .75f), CircleShape)) { HCover(c, sk, Modifier.fillMaxSize(), s * .4f, s.roundToInt()) }
        } } }
    }
}

/** La cara de unas canciones que van juntas: el astro de las de Nova y de tus favoritas; las portadas, de lo demás. */
@Composable
internal fun CaraDe(m: Monton, sk: Skin, modifier: Modifier, lado: Float, giro: () -> Float = { 0f }) {
    if ((m.tipo == "nova" || m.tipo == "fav") && m.clave in ASTROS) CaraNova(m.clave, m.caras, sk, modifier, lado, giro)
    else Caras(if (m.tipo == "artista" || m.tipo == "disco") m.caras.take(1) else m.caras, m.nombre, remember(m) { tonoDe(m) }, sk, modifier, lado)
}
