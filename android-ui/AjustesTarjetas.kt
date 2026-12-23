package __PACKAGE__

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 9.0 · Las siete tarjetas de los Ajustes y sus dibujos: los temas en pequeño con sus colores de verdad, Nova viva, las
 * diez barras del sonido, la hora del despertador, el móvil con la Inicio elegida y el anillo de lo que ocupa cada cosa.
 */

// ================================================================ las diez barras del sonido
/** Las diez bandas del ecualizador, como suenan ahora mismo (0 a 1): las barras de «Sonido» y las de detrás del ecualizador. */
internal object Nivel10 {
    private const val MINIMO = .05f
    val v = FloatArray(10) { MINIMO }
    /** Cambia con cada paso: quien las dibuja lo lee. */
    val tic = mutableIntStateOf(0)
    // (qué trozo del espectro es cada banda: son 256 partes iguales de unos 86 Hz)
    private val DE = intArrayOf(0, 1, 1, 2, 5, 9, 17, 34, 67, 131); private val A = intArrayOf(1, 1, 2, 4, 8, 16, 33, 66, 130, 232)
    private var ult = 0L
    /** En reposo, bajitas y con la forma del ecualizador. */
    private fun reposo(g: IntArray?, i: Int): Float = max(MINIMO, .1f + (g?.getOrNull(i) ?: 0) / 34f)
    private fun ganancias(): IntArray? = if (Mezcla.Aud.direct || !Prefs.bool("eqOn", true)) null else Mezcla.eqGains()
    /** Un paso (lo piden las barras que se ven; los que llegan muy seguidos no cuentan). Devuelve si aún se mueven. */
    fun paso(ms: Long, suena: Boolean): Boolean {
        if (ms - ult in 0..19) return true
        ult = ms; if (suena) Espectro.use(); val s = if (suena) Espectro.now() else null; val g = if (s == null) ganancias() else null; var queda = suena
        for (i in 0 until 10) {
            val y = if (s == null || s.size < 256) reposo(g, i) else {
                var alto = 0; var suma = 0; for (j in DE[i]..A[i]) { val b = s[j].toInt() and 255; suma += b; alto = max(alto, b) }
                // (los agudos llevan menos fuerza que los graves: se suben para que se vean igual de vivos)
                val x = (.55f * alto + .45f * suma / (A[i] - DE[i] + 1)) / 255f + .024f * i; ((x - .42f) / .62f).coerceIn(0f, 1f).pow(1.25f).coerceAtLeast(MINIMO)
            }
            val d = y - v[i]; v[i] += d * (if (d > 0) .5f else .3f); if (d > .004f || d < -.004f) queda = true
        }
        tic.intValue++; return queda
    }
    fun quietas() { val g = ganancias(); for (i in 0 until 10) v[i] = (.3f + (g?.getOrNull(i) ?: 0) / 20f).coerceIn(MINIMO, 1f); tic.intValue++ }
}
/** Mientras se ven, las barras van con la música (y, en pausa, bajan hasta quedarse quietas). */
@Composable
internal fun MueveNivel(n: Int, activa: () -> Boolean = { true }) {
    val suena = Bar.playing; val lv = Mov.nivel()
    LaunchedEffect(suena, lv, n) { if (lv == 0) { Nivel10.quietas(); return@LaunchedEffect }; while (true) { var sigue = true; while (!withFrameNanos { val ya = Cuadros.medio(it); if (ya && activa()) sigue = Nivel10.paso(it / 1_000_000L, suena); ya }) { }; if (!sigue) break; delay(22) } }
}

// ================================================================ lo que ocupa Órbita
/** Lo que ocupa cada cosa en el móvil. Se cuenta aparte, sin parar la pantalla; lo último contado se recuerda. */
internal object Peso {
    /** En el orden de [AjustesMapa.PESO] (vacío: aún no se ha contado). */
    var partes by mutableStateOf<List<Long>>(emptyList()); private set
    /** Lo que se puede vaciar porque vuelve a bajarse o a hacerse solo: de las portadas y letras, y del karaoke. */
    var sobra by mutableStateOf(0L to 0L); private set
    val total: Long get() = partes.sum()
    @Volatile private var haciendo = false; private var cuando = 0L; private val main = Handler(Looper.getMainLooper())
    /** Cuáles son de [partes], y lo mínimo que vale la pena vaciar. */
    const val PORTADAS = 2; const val KARAOKE = 5; const val TRAIDAS = 6; const val POCO = 1_000_000L

    private fun de(f: File?): Long = if (f == null) 0L else if (f.isFile) f.length() else f.listFiles()?.sumOf { de(it) } ?: 0L
    private val MODELOS = listOf("nova-voz", "nova-voces", "nova-pistas", "nova-whisper", "nova-cerebro", "nova-cerebro-pequeno")
    private fun baja(cache: File?): List<File> = listOf(File(Store.root, "cache/net")) + (if (cache == null) emptyList() else listOf("nova-estudio", "nova-frases", "compartir", "shared").map { File(cache, it) })

    fun mide(ya: Boolean = false) {
        val now = System.currentTimeMillis(); if (haciendo || (!ya && partes.isNotEmpty() && now - cuando < 20_000)) return
        val a = Nativo.act; val raiz = Store.root.parentFile ?: return; haciendo = true
        Thread({
            Thread.currentThread().priority = Thread.MIN_PRIORITY
            try {
                val mias = synchronized(Lib) { Lib.tracks.filter { !it.demo && !it.net && it.srcKey.startsWith("remix|") } }; val cantadas = mias.filter { it.album == Canta.ALBUM }.sumOf { it.size }; val remixes = mias.filter { it.album != Canta.ALBUM }.sumOf { it.size }
                val vacia = baja(a?.cacheDir).sumOf { de(it) }; val karaoke = de(File(raiz, "nova-karaoke")); val bd = a?.getDatabasePath("orbita.db")
                val l = listOf(remixes + de(File(raiz, "nova-proyectos")), MODELOS.sumOf { de(File(raiz, it)) }, de(File(Store.root, "blob/tracks")) + vacia, de(File(Store.root, "blob/voice")) + cantadas,
                    de(bd) + de(bd?.let { File(it.path + "-wal") }) + de(File(raiz, "nova-analisis")) + de(File(raiz, "nova-huellas.txt")), karaoke, max(0L, de(File(Store.root, "blob/audio")) - cantadas - remixes))
                main.post { partes = l; sobra = vacia to karaoke; cuando = System.currentTimeMillis(); haciendo = false }
            } catch (t: Throwable) { haciendo = false }
        }, "orbita-peso").start()
    }
    /** Vaciar lo que vuelve solo: las portadas y letras bajadas de internet y las frases de Nova ya habladas ([karaoke]: las canciones con la voz quitada). */
    fun vacia(karaoke: Boolean) {
        val a = Nativo.act; val raiz = Store.root.parentFile ?: return
        Thread({
            try { if (karaoke) Karaoke.vacia() else for (d in baja(a?.cacheDir)) d.listFiles()?.forEach { it.deleteRecursively() } } catch (ignored: Throwable) { }
            haciendo = false; mide(true)
        }, "orbita-vacia").start()
    }
    fun texto(b: Long): String = if (b >= 1_000_000_000L) String.format(java.util.Locale.US, "%.1f GB", b / 1e9).replace('.', ',') else if (b in 1 until 1_000_000L) "< 1 MB" else "${(b / 1e6).roundToInt()} MB"
    /** El color de cada parte: los dos del momento, los mismos más apagados y dos grises. */
    fun tinte(i: Int, p: Pal): Color = when (i) { 0 -> p.accent; 1 -> p.accent2; 2 -> lerp(p.panelSolid, p.accent, .48f); 3 -> lerp(p.panelSolid, p.accent2, .48f); 4 -> ink(.42f); 5 -> lerp(p.accent, p.accent2, .5f); else -> ink(.2f) }
}

// ================================================================ el móvil en pequeño
/** Un móvil dibujado con lo que se elige: la Inicio («nueva», «limpia») o el reproductor («clasico», «sangre», «vinilo», «compacto»). */
@Composable
internal fun Movilito(que: String, sk: Skin, modifier: Modifier) {
    val p = sk.pal
    Canvas(modifier) {
        val u = size.width / 56f; val fondo = p.bg; val raya = ink(.28f); val claro = ink(.2f); val poco = ink(.1f); val disco = Color(0xFF0B0912); val azul = Color(0xFF2F7BFF)
        fun r(c: Color, x: Float, y: Float, w: Float, h: Float, q: Float = 1f) = drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(q * u))
        fun o(c: Color, x: Float, y: Float, a: Float, b: Float = a) = drawOval(c, Offset((x - a) * u, (y - b) * u), Size(2 * a * u, 2 * b * u))
        fun plato(x: Float, y: Float, a: Float, b: Float = a) { o(disco, x, y, a, b); drawOval(Color.White.copy(alpha = .25f), Offset((x - a) * u, (y - b) * u), Size(2 * a * u, 2 * b * u), style = Stroke(.8f * u)) }
        fun mandos(y: Float) { o(p.accent, 28f, y, 5.5f); o(claro, 15f, y, 2f); o(claro, 41f, y, 2f) }
        fun cancion() { r(p.fg, 9f, 60f, 25f, 3f); r(claro, 9f, 66f, 16f, 2f); r(claro, 9f, 74f, 38f, 1.6f); r(p.accent, 9f, 74f, 17f, 1.6f); mandos(87f) }
        r(fondo, .7f, .7f, 54.6f, 102.6f, 9f)
        when (que) {
            "nueva" -> {
                r(p.accent, 6f, 9f, 27f, 6f, 1.5f); r(claro, 6f, 18f, 16f, 2f); plato(28f, 39f, 21f, 8.5f); o(p.accent, 28f, 39f, 6f, 2.4f); o(azul, 28f, 30.5f, 6.5f); r(poco, 6f, 52f, 44f, 7f, 3.5f)
                for (i in 0 until 4) r(if (i == 0) p.accent else poco, 6f + 11.5f * i, 62f, 9.5f, 8f, 2.5f)
                r(p.accent2, 6f, 74f, 13f, 10f, 1.5f); r(claro, 24f, 74f, 13f, 10f, 1.5f); r(poco, 1.5f, 84f, 53f, 18.5f, 8f); r(p.accent, 6f, 87f, 7f, 7f, 2f); r(p.fg, 16f, 87.5f, 18f, 2f); r(claro, 16f, 91f, 12f, 1.6f); o(p.accent, 45f, 90.5f, 4f)
            }
            "limpia" -> {
                r(p.accent, 6f, 9f, 32f, 7f, 1.5f); plato(28f, 42f, 25f, 11f); o(p.accent, 28f, 42f, 7f, 3f); o(azul, 28f, 30f, 8.5f); o(p.accent, 28f, 58f, 4.5f); r(p.fg, 17f, 67f, 22f, 2.4f); r(poco, 6f, 75f, 44f, 8f, 4f); for (i in 0 until 5) o(claro, 10f + 9 * i, 94f, 2f)
            }
            "sangre" -> { drawPath(Path().apply { addRoundRect(RoundRect(Rect(1.5f * u, 1.5f * u, 54.5f * u, 54f * u), CornerRadius(8.5f * u), CornerRadius(8.5f * u), CornerRadius.Zero, CornerRadius.Zero)) }, p.accent); cancion() }
            "vinilo" -> { plato(28f, 34f, 21f); o(p.accent, 28f, 34f, 10f); o(fondo, 28f, 34f, 1.4f); r(p.fg, 15f, 61f, 26f, 3f); r(claro, 20f, 67f, 16f, 2f); r(claro, 9f, 74f, 38f, 1.6f); r(p.accent, 9f, 74f, 17f, 1.6f); mandos(87f) }
            "compacto" -> { r(p.accent, 9f, 14f, 17f, 17f, 3f); r(p.fg, 9f, 37f, 34f, 4f); r(claro, 9f, 44f, 20f, 2.4f); r(claro, 9f, 52f, 38f, 1.6f); r(p.accent, 9f, 52f, 17f, 1.6f); mandos(63f); for (i in 0 until 4) r(poco, if (i % 2 == 0) 9f else 29f, if (i < 2) 75f else 87f, 18f, 9f, 3f) }
            else -> { r(p.accent, 9f, 15f, 38f, 38f, 5f); cancion() }
        }
        drawRoundRect(raya, Offset(.7f * u, .7f * u), Size(54.6f * u, 102.6f * u), CornerRadius(9 * u), Stroke(1.2f * u))
    }
}

// ================================================================ los temas, en pequeño
/** Un tema en pequeño, con sus colores de verdad: su fondo, su letra, sus esquinas y una canción sonando. */
@Composable
internal fun TemaMini(lk: Estilos.Look, modifier: Modifier = Modifier) {
    val p = lk.pal; val ms = remember(p, lk.titles) { Skin(p, lk.round, 1f, lk.titles, 1.dp) }; val q = lk.round
    Box(modifier.size(108.dp, 72.dp).clip(RoundedCornerShape((14 * q).dp)).drawWithCache {
        val w = size.width; val h = size.height; val l = if (p.light) .7f else .46f; val u = density; val lado = 17 * u; val g = lk.pal.glow
        val a = hsl(p.h, p.s * (if (p.light) .92f else .96f), l); val b = hsl(p.h + p.d2, p.s * (if (p.light) .88f else .92f), l); val luz = if (lk.bg == "negro") .3f else 1f
        // (las dos luces son óvalos: se pintan redondas y se estiran)
        val r1 = .85f * w; val r2 = .85f * w; val uno = Brush.radialGradient(0f to a.copy(alpha = .8f * luz), .72f to a.copy(alpha = 0f), center = Offset.Zero, radius = r1); val dos = Brush.radialGradient(0f to b.copy(alpha = .7f * luz), .72f to b.copy(alpha = 0f), center = Offset.Zero, radius = r2)
        val hay = Offset(8 * u, h - 39 * u); val caja = Size(w - 16 * u, 31 * u); val cub = Offset(hay.x + 7 * u, hay.y + 7 * u); val grad = Brush.linearGradient(listOf(p.accent, p.accent2), cub, cub + Offset(lado, lado)); val play = Offset(w - 23 * u, hay.y + 15.5f * u)
        val halo = Brush.radialGradient(listOf(p.accent.copy(alpha = .5f * g.alpha.coerceIn(0f, 1f)), p.accent.copy(alpha = 0f)), play, 15 * u)
        onDrawBehind {
            drawRect(p.bg)
            withTransform({ translate(.04f * w, 0f); scale(1f, 1.2f * h / (.85f * w), Offset.Zero) }) { drawCircle(uno, r1, Offset.Zero) }
            withTransform({ translate(w, .06f * h); scale(1f, 1.3f * h / (.85f * w), Offset.Zero) }) { drawCircle(dos, r2, Offset.Zero) }
            val c9 = CornerRadius(9 * q * u); if (p.glass) drawRoundRect(ink(.14f), hay, caja, c9) else drawRoundRect(p.bg.copy(alpha = .62f), hay, caja, c9); drawRoundRect(ink(.16f), hay + Offset(u / 2, u / 2), Size(caja.width - u, caja.height - u), CornerRadius(max(0f, 9 * q * u - u / 2)), Stroke(u))
            drawRoundRect(grad, cub, Size(lado, lado), CornerRadius(5 * q * u)); drawCircle(halo, 15 * u, play); drawCircle(p.accent, 8 * u, play); drawCircle(p.onAccent, 2.7f * u, play + Offset(.8f * u, 0f))
            drawRoundRect(p.fg, Offset(38 * u, 41 * u), Size(32 * u, 3.5f * u), CornerRadius(2 * u)); drawRoundRect(p.fg, Offset(38.4f * u, 47.9f * u), Size(31.2f * u, 2.7f * u), CornerRadius(2 * u), alpha = .45f)
            drawRoundRect(ink(.2f), Offset(38 * u, 54.5f * u), Size(36 * u, 2.5f * u), CornerRadius(2 * u)); drawRoundRect(p.accent, Offset(38 * u, 54.5f * u), Size(21.6f * u, 2.5f * u), CornerRadius(2 * u))
            drawRoundRect(ink(.14f), Offset(u / 2, u / 2), Size(w - u, h - u), CornerRadius(max(0f, 14 * q * u - u / 2)), Stroke(u))
        }
    }) { T("Aa", 15f, p.fg, Modifier.padding(start = 9.dp, top = 7.dp), family = ms.display, weight = ms.displayWeight, lh = 1f, ls = -.03f, maxLines = 1) }
}

/** Todos los temas (los de la lista y los míos), en [filas] que se deslizan de lado: tocar uno lo pone. */
@Composable
internal fun Temas(sk: Skin, n: Int, filas: Int, margen: Float, modifier: Modifier = Modifier) {
    val cur = Estilos.cur(); val lk = UiState.look; val oye = Player.oye()?.id
    // (sus colores solo cambian con el modo, la hora o la canción: no se vuelven a calcular al mover otra cosa)
    val todos = remember(n, lk.light, lk.black, oye) { Estilos.LIST.map { Triple(it.id, it.name, Estilos.lookOf(it.prefs)) } + Estilos.mine().map { m -> Triple(Json.s(m["id"]), Json.s(m["name"]), Estilos.lookOf(m)) } }
    val s = rememberScrollState(); val d = LocalDensity.current.density; val i = todos.indexOfFirst { it.first == cur }; val paso = if (filas > 1) 121f else 118f
    LaunchedEffect(Unit) { withFrameNanos { }; val x = i / filas * paso * d; if (i >= 0 && x + 108 * d > s.viewportSize - margen * d) s.scrollTo((x - 24 * d).roundToInt()) }
    Row(modifier.fillMaxWidth().horizontalScroll(s).padding(horizontal = margen.dp, vertical = 5.dp).semantics { contentDescription = "Tema" }, Arrangement.spacedBy((paso - 108).dp)) {
        for (c in todos.chunked(filas)) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for ((id, nombre, l) in c) UnTema(id, nombre, l, id == cur, filas > 1, sk) }
    }
}
@Composable
private fun UnTema(id: String, nombre: String, lk: Estilos.Look, on: Boolean, conNombre: Boolean, sk: Skin) {
    val p = sk.pal; val ro = LocalEsquina.current; val gl = UiState.look.glowK; val x = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(Mov.nivel(), 250), easing = CURVA), label = "tema")
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = nombre; role = Role.RadioButton; selected = on }.spot("tema-$id").press(.95f, feel = true) { if (Estilos.LIST.any { it.id == id }) Estilos.apply(id) else Estilos.applyMine(id) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.drawBehind {
            val v = x.value; if (v <= 0f) return@drawBehind
            val g = 2.5f * density; val f = 4 * density; val r = 18 * ro(); if (gl > 0f) translate9(-f, -f, Size(size.width + 2 * f, size.height + 2 * f)) { brilla(p.accent.copy(alpha = .45f * v), r.dp, (20 * gl).dp) }
            drawRoundRect(p.accent, Offset(-f + g / 2, -f + g / 2), Size(size.width + 2 * f - g, size.height + 2 * f - g), CornerRadius(max(0f, r * density - g / 2)), Stroke(g), alpha = v)
        }) { TemaMini(lk) }
        if (conNombre) Box(Modifier.padding(top = 7.dp).size(108.dp, 20.dp), Alignment.Center) { T(nombre, 13.5f * min(sk.tk, 1.12f), lerp(p.muted, p.fg, x.value), weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.Center) }
    }
}
/** Dibujar en otra caja: corrida [x], [y] y de otro tamaño. */
private inline fun DrawScope.translate9(x: Float, y: Float, s: Size, dibuja: DrawScope.() -> Unit) { val antes = size; drawContext.transform.translate(x, y); drawContext.size = s; try { dibuja() } finally { drawContext.size = antes; drawContext.transform.translate(-x, -y) } }

// ================================================================ las siete tarjetas
@Composable
internal fun Tarjetas(sk: Skin, n: Int, reloj: () -> Float) {
    LaunchedEffect(Unit) { Peso.mide() }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(11.dp)) {
        DeAspecto(sk, n, reloj)
        Dos9 { m -> DeNova(sk, m, reloj); DeSonido(sk, n, m, reloj) }
        DeDespertador(sk, reloj)
        Dos9 { m -> DeInicio(sk, m, reloj); DeCopia(sk, m, reloj) }
        DePermisos(sk, reloj)
    }
}
/** Dos tarjetas, una al lado de la otra e igual de altas. */
@Composable
private fun Dos9(contenido: @Composable (Modifier) -> Unit) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(11.dp)) { contenido(Modifier.weight(1f).fillMaxHeight()) }

/** Una tarjeta: entra subiendo cuando le toca ([i]), se hunde al tocarla y crece hasta ser su apartado. */
@Composable
private fun Tarjeta(id: String, i: Int, dice: String, sk: Skin, reloj: () -> Float, modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit) {
    val ro = LocalEsquina.current
    Box(modifier.graphicsLayer {
        val x = ((reloj() - 90 - 45 * i) / 460f).coerceIn(0f, 1f); if (x >= 1f) return@graphicsLayer
        val v = CURVA.transform(x); compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = v; translationY = (1f - v) * (when (Mov.nivel()) { 1 -> 12; 3 -> 60; else -> 30 }) * density
    }.onPlaced { Aj.tarjetas[id] = it }.spot("aj-$id").semantics(mergeDescendants = true) { contentDescription = dice; role = Role.Button }.press(.985f, feel = true) { Aj.abre(id) }.recuadro(sk, fuerte = true)
        .graphicsLayer { shape = RoundedCornerShape((22 * ro()).dp); clip = true }, content = contenido)
}
/** Lo que ocupa un texto de ancho, por cada punto de su letra. */
@Composable
internal fun ancho9(t: String, f: FontFamily, w: FontWeight, ls: Float): Float {
    val tm = rememberTextMeasurer(2); val d = LocalDensity.current; val st = style(40f, Color.White, f, w, 1f, ls, num = true)
    return remember(t, st) { tm.measure(t, st, softWrap = false, maxLines = 1).size.width / d.density / 40f + .01f }
}
@Composable
private fun Titulo9(t: String, sk: Skin, modifier: Modifier = Modifier, tope: Float = 99f) = T(t, min(17f * sk.tk, tope), sk.pal.fg, modifier, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, maxLines = 1)
@Composable
private fun Chico9(t: String, sk: Skin, modifier: Modifier = Modifier, renglones: Int = 2) = T(t, 13.5f * sk.tk, sk.pal.muted, modifier, lh = 1.3f, maxLines = renglones)
/** Una de las cuatro cuadradas: su dibujo arriba y, debajo, qué es y cómo está. */
@Composable
private fun ConDibujo(id: String, i: Int, t: String, nota: String, sk: Skin, modifier: Modifier, reloj: () -> Float, dibujo: @Composable BoxScope.() -> Unit) =
    Tarjeta(id, i, "$t. $nota", sk, reloj, modifier) {
        Column(Modifier.fillMaxWidth().padding(1.5.dp)) {
            Box(Modifier.fillMaxWidth().height(116.dp).clipToBounds(), content = dibujo)
            Column(Modifier.padding(start = 15.dp, end = 15.dp, top = 8.dp, bottom = 14.dp)) { Titulo9(t, sk); Chico9(nota, sk, Modifier.padding(top = 3.dp)) }
        }
    }

@Composable
private fun DeAspecto(sk: Skin, n: Int, reloj: () -> Float) {
    val cur = Estilos.cur(); val nombre = Estilos.LIST.firstOrNull { it.id == cur }?.name ?: Estilos.mine().firstOrNull { Json.s(it["id"]) == cur }?.let { Json.s(it["name"]) } ?: "A tu manera"
    val como = "$nombre, " + when (Prefs.str("lkMode", "oscuro")) { "claro" -> "claro"; "negro" -> "negro puro"; else -> "oscuro" }
    Tarjeta("asp", 0, "Aspecto. $como", sk, reloj, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(1.5.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 15.dp, end = 10.dp, top = 14.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Titulo9("Aspecto", sk); T(como, 13.5f * sk.tk, sk.pal.muted, Modifier.weight(1f).padding(start = 8.dp), align = TextAlign.End, maxLines = 1); Dibuja(Dib.SIGUE, 18f, sk.pal.muted)
            }
            Temas(sk, n, 1, 15f, Modifier.padding(top = 10.dp, bottom = 10.dp))
        }
    }
}

@Composable
private fun DeNova(sk: Skin, modifier: Modifier, reloj: () -> Float) {
    Ver.mira()
    val per = Nova.PERSONAS[Nova.persona()]?.name ?: ""
    val nota = "$per, " + if (!Nova.voiceOn()) "con la voz apagada" else if (!Nova.intros()) "sin presentar" else when (Nova.freq()) { "aveces" -> "presenta una de cada 3"; "inicio" -> "saluda al empezar"; else -> "presenta todas" }
    ConDibujo("nov", 1, Nova.name(), nota, sk, modifier, reloj) {
        // (se para cuando no se ve: con un apartado abierto o si se ha subido por encima de la pantalla)
        val alto = with(LocalDensity.current) { 330.dp.toPx() }
        if (Mascota.on()) NovaMascota(182.dp, Modifier.align(Alignment.Center).offset(y = 8.2.dp).requiredSize(182.dp), claro = sk.pal.light, activa = { !Aj.lleno && Aj.casa.value < alto })
        else Box(Modifier.align(Alignment.Center).offset(y = 2.dp)) { BigAvatar(sk, 72f) }
    }
}

@Composable
private fun DeSonido(sk: Skin, n: Int, modifier: Modifier, reloj: () -> Float) {
    val p = sk.pal; val mix = Mezcla.Aud.mix
    val nota = if (Mezcla.Aud.direct) "Sonido directo" else (Mezcla.MIX_STYLES[mix]?.first ?: "") + (if (mix in SIN_SEGUNDOS) "" else ", ${Mezcla.Aud.mixLen.toInt()} s")
    MueveNivel(n) { !Aj.lleno }
    ConDibujo("son", 2, "Sonido", nota, sk, modifier, reloj) {
        Canvas(Modifier.fillMaxSize().padding(start = 15.dp, end = 15.dp, top = 24.dp, bottom = 10.dp)) {
            Nivel10.tic.intValue; val g = 5 * density; val w = (size.width - 9 * g) / 10; val c = CornerRadius(min(w / 2, 4 * density))
            for (i in 0 until 10) { val h = max(4 * density, size.height * Nivel10.v[i]); val y = size.height - h; drawRoundRect(Brush.verticalGradient(0f to p.accent2, 1f to p.accent, startY = y, endY = size.height), Offset(i * (w + g), y), Size(w, h), c) }
        }
    }
}
/** Las maneras de cruzar dos canciones que duran lo suyo: sin segundos que elegir. */
internal val SIN_SEGUNDOS = setOf("corte", "eco", "golpes", "subida", "rodillo", "freno", "rebobina")

@Composable
private fun DeDespertador(sk: Skin, reloj: () -> Float) {
    Ver.mira(); val p = sk.pal; val c = Alarma.cfg(); val x = animateFloatAsState(if (c.on) 1f else 0f, tween(Mov.ms(Mov.nivel(), 250), easing = CURVA), label = "despertador")
    Tarjeta("des", 3, "Despertador, ${Alarma.hm(c.h, c.m)}, ${if (c.on) Alarma.daysText(c.days) else "apagado"}", sk, reloj, Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // (los siete días y el nombre se ven siempre enteros: con «10:30», en un móvil estrecho o con la letra grande, la hora encoge lo justo)
            val hm = Alarma.hm(c.h, c.m); val libre = maxWidth.value - 24f - 28f - 66f; val na = ancho9(hm, Display, FontWeight.Black, -.06f); val nn = ancho9("Despertador", sk.display, sk.displayBold, -.035f)
            val hora = min(34f * sk.tk, max(24f, (libre - 143f) / na)); val medio = libre - hora * na; val sep = if (medio < 143f) 3f else 4f; val dia = min(17f, (medio - 6 * sep) / 7)
            Row(Modifier.fillMaxWidth().padding(start = 16.5.dp, end = 7.5.dp, top = 15.5.dp, bottom = 15.5.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                T(hm, hora, p.fg, Modifier.graphicsLayer { alpha = .5f + .5f * x.value }, family = Display, weight = FontWeight.Black, lh = 1f, ls = -.06f, maxLines = 1, num = true)
                Column(Modifier.weight(1f)) {
                    Titulo9("Despertador", sk, tope = (medio - 2) / nn)
                    Row(Modifier.padding(top = 6.dp).graphicsLayer { alpha = .5f + .5f * x.value }, Arrangement.spacedBy(sep.dp)) {
                        for ((d, l, _) in Alarma.DAYS) { val on = d in c.days; Box(Modifier.size(dia.dp).drawBehind { if (on) drawCircle(p.accent) }, Alignment.Center) { T(l, 11.5f * dia / 17f, if (on) p.onAccent else p.muted, weight = FontWeight.SemiBold, lh = 1f, maxLines = 1) } }
                    }
                }
                Palanca(c.on, sk, "Despertador", Modifier.spot("aj-des-on").padding(horizontal = 7.dp, vertical = 4.dp)) { DespertadorAj.enciende(!c.on) }
            }
        }
    }
}

@Composable
private fun DeInicio(sk: Skin, modifier: Modifier, reloj: () -> Float) {
    Ver.mira(); val t = Uso.tabs().size; val nota = (Plato.MODOS.firstOrNull { it.first == Plato.modo() }?.second ?: "") + ", $t pestaña" + (if (t == 1) "" else "s")
    ConDibujo("ini", 4, "Inicio", nota, sk, modifier, reloj) { Movilito(Diseno.home, sk, Modifier.align(Alignment.TopCenter).padding(top = 14.dp).requiredSize(80.77.dp, 150.dp).offset(y = 24.dp)) }
}

@Composable
private fun DeCopia(sk: Skin, modifier: Modifier, reloj: () -> Float) {
    Ver.mira(); val p = sk.pal; val l = Peso.partes; val k = remember { mutableFloatStateOf(0f) }; val hay = l.isNotEmpty()
    LaunchedEffect(hay) { if (hay && k.floatValue < 1f) animate(0f, 1f, animationSpec = tween(Mov.ms(Mov.nivel(), 700), easing = CURVA)) { v, _ -> k.floatValue = v } }
    ConDibujo("cop", 5, "Copia", CopiaAj.hace(), sk, modifier, reloj) {
        Box(Modifier.align(Alignment.Center).padding(top = 12.dp).size(86.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val g = 9 * density; val r = 38 * density; val e = Offset(size.width / 2 - r, size.height / 2 - r); val s = Size(2 * r, 2 * r); val gir = 360f * k.floatValue; val hueco = 3 * density / r * 57.2958f
                if (k.floatValue < 1f) drawArc(ink(.08f), -90f, 360f, false, e, s, style = Stroke(g))
                val t = l.sum().toFloat(); if (t <= 0f) return@Canvas; val n9 = l.count { it / t > .004f }; var a = -90f
                l.forEachIndexed { i, b -> val x = b / t; if (x > .004f) { val an = x * gir; drawArc(Peso.tinte(i, p), a, max(1.5f, an - (if (n9 > 1) hueco else 0f)), false, e, s, style = Stroke(g)); a += an } }
            }
            T(if (hay) Peso.texto(Peso.total) else "…", 13f, p.fg, family = Mono, weight = FontWeight.SemiBold, lh = 1f, ls = -.04f, maxLines = 1)
        }
    }
}

@Composable
private fun DePermisos(sk: Skin, reloj: () -> Float) {
    Ver.mira(); val falta = PermisosAj.falta(); val nota = "Órbita ${Ajustes.version()}".trim() + ", " + if (Ajustes.update != null) "hay una versión nueva" else "al día"
    Tarjeta("app", 6, "Permisos. $nota. ${if (falta == 0) "Todo en orden" else "Falta algo por permitir"}", sk, reloj, Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.5.dp, end = 16.5.dp, top = 12.5.dp, bottom = 12.5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Titulo9("Permisos", sk); Chico9(nota, sk, Modifier.padding(top = 3.dp)) }
            Pastillita(if (falta == 0) "Todo en orden" else "Por revisar", sk, falta == 0)
        }
    }
}
