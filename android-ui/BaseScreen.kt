package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 5.3 · Fase 4, parte 1: todo lo que se ve, de Android. Esta es la capa de abajo del todo:
 * · el fondo de la app (la aurora que se mueve despacio, o quieta, o la portada de lo que suena, o negro puro), dibujado
 *   aquí con los mismos degradados, el mismo movimiento (al mismo punto que el de la web) y el mismo grano;
 * · la barra de abajo (la canción que suena y las pestañas), leída de la de siempre como las pantallas.
 * Lo que se toca en la barra le llega a la web tal cual (ella ya sabe qué hacer: también subir el reproductor con el
 * dedo); solo la barra de la canción se arrastra aquí, para que vaya pegada al dedo.
 */
internal object Base {
    var on by mutableStateOf(false)
    var bg by mutableStateOf(Bg())
    // (para las pruebas y el diagnóstico)
    @Volatile var syncs = 0
    @Volatile var frames = 0
    @Volatile var drawn = ""
    @Volatile var noiseMs = -1L
    @Volatile var live = false
    /** (para las pruebas: la aurora en cada fotograma, como hasta la 8.4 beta 14, para medir cuánto ahorra) */
    @Volatile var cadaFotograma = false
    // 8.4 beta 15 · el reloj de la aurora: corre solo mientras se mueve a la vista (tapada o quieta, se queda donde estaba)
    // y ya no vuelve a empezar al cambiar de canción o de color (antes daba un saltito)
    //  (cuántos lo mueven: al cambiar el fondo, el de antes se para y el nuevo arranca, en el orden que sea)
    private var relojMs = 0.0
    private var relojAt = 0L
    private var relojN = 0
    fun relojSigue(now: Long) { if (relojN++ == 0) relojAt = now }
    fun relojPara(now: Long) { if (relojN > 0 && --relojN == 0) relojMs += (now - relojAt).coerceAtLeast(0L) }
    fun reloj(now: Long): Double = relojMs + if (relojN > 0) (now - relojAt).coerceAtLeast(0L).toDouble() else 0.0
}

/** El fondo: su tono, cómo es, la portada (si va con portada) y por dónde va su movimiento. */
@Immutable
internal data class Bg(
    val h: Float = 6f, val s: Float = 1f, val mode: String = "aurora", val base: Int = 0xFF06050B.toInt(),
    val cover: String = "", val moving: Boolean = false, val t: Double = 0.0, val at: Long = 0L, val fade: Boolean = true,
    // 6.2 · «Tu Órbita»: el segundo color de la aurora (lo que se aparta del principal) y el modo «Negro puro» (luces más
    // tenues sobre negro de verdad, sin grano)
    val d2: Float = -45f, val amoled: Boolean = false,
    // 6.2 b4 · un tema de «Tu Órbita» (fondos teñidos): las luces, más vivas
    val vivid: Boolean = false,
    // 6.2 beta 8 · el modo claro: las luces, claras y suaves (como acuarela), y la portada de fondo, aclarada
    val light: Boolean = false
)

@Composable
fun OrbitaBase() {
    val dens = LocalDensity.current.density
    val bg = Base.bg
    val noise = rememberNoise(dens)
    // la portada de fondo (si el fondo va con portada)
    val wantCover = bg.mode == "portada" && bg.cover.isNotEmpty()
    val coverBmp = if (wantCover) UiState.covers["${bg.cover}|L"] else null
    if (wantCover && coverBmp == null) LaunchedEffect(bg.cover) { needArt(bg.cover, 400, dens) }
    var gaveUp by remember { mutableStateOf("") }
    if (wantCover && coverBmp == null) LaunchedEffect(bg.cover) { kotlinx.coroutines.delay(1500); gaveUp = bg.cover }
    // (la primera vez, no se ve nada hasta tener la portada; después ya no se deshace: al irse y volver, está al momento; si
    //  cambia la canción, se queda la portada de antes hasta tener la nueva. 8.4 beta 16 · al grano, tan fino, ya no se le
    //  espera: el fondo y la barra salen enseguida y él llega un instante después, detrás de la animación de entrada)
    var live by remember { mutableStateOf(false) }
    val on = Base.on
    if (on && !live && (!wantCover || coverBmp != null || gaveUp == bg.cover)) live = true
    Base.live = live && on
    // (ya se ve: la web guarda el suyo, que ya no hace falta que pinte; se le dice cada vez que vuelve a verse)
    val shown = live && on
    LaunchedEffect(shown) { if (shown) UiState.send("baseLive") { } }
    if (!live) return
    // (fase 4, parte 2 · la Órbita nativa: la barra es de Android de verdad, y se toca y se lee aquí)
    if (Nativo.on) {
        // 9.0 · en el Karaoke todo está a oscuras y la barra lleva los colores de la canción del escenario (y se va al cantar)
        val enCanta = UiState.screen == "karaoke" && !Dos.on
        val noche = animateFloatAsState(if (enCanta) 1f else 0f, tween(if (Mov.nivel() == 0) 0 else 280), label = "noche")
        Box(Modifier.fillMaxSize()) {
            val ns = rememberSkin()
            Box(Modifier.fillMaxSize().drawWithContent { val v = noche.value; if (v < 1f) drawContent(); if (v > 0f) drawRect(NOCHE, alpha = v) }) {
                Backdrop(bg, noise, if (bg.mode == "portada") coverBmp else null, wantCover, quieto = enCanta)
                // 6.2 beta 6 · partículas y ondas (encima de la barra): con «Animaciones: intensas», siempre; 9.0 · y en la
                // Inicio nueva, con la música (ahí las ondas pasan más arriba, por detrás de «Para ti hoy»)
                val nueva = UiState.screen == "inicio" && !Diseno.limpia; val sube = animateFloatAsState(if (nueva) 66f else 0f, tween(if (Mov.nivel() == 0) 0 else 500), label = "ondas")
                if (!enCanta) Ambiente(ns.pal.accent, ns.pal.accent2, floor = { Bar.topWin - sube.value * dens }, debajo = true, conMusica = nueva)
            }
            // 9.0 · al abrir Órbita, lo oscuro que se va abriendo (y lo que la animación pinta en el suelo)
            if (Estreno.viva) Spacer(Modifier.fillMaxSize().drawBehind { Estreno.tic.longValue; drawIntoCanvas { Estreno.pintaFondo(it.nativeCanvas, size.width, size.height) } })
            // 6.2 beta 7 · con dos columnas (tablet o móvil en horizontal), el reproductor a la derecha y las pestañas abajo a la izquierda
            if (Dos.on) DosBase(ns)
            else Box(Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = (Canta.baja + 1f - (if (Estreno.viva) { Estreno.tic.longValue; Estreno.obra?.barra ?: 1f } else 1f)) * 1.1f * size.height }) { NatBar(if (enCanta) pielCanta(ns) else ns, Bar.inset.toFloat()) }
        }
        return
    }
    // (antes de que arranque la parte nativa, solo el fondo)
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        Backdrop(bg, noise, if (bg.mode == "portada") coverBmp else null, wantCover)
    }
}

// ---------------------------------------------------------------- el fondo
/** hsla de CSS (tono en grados, saturación y luz de 0 a 1) como color. */
private fun hslaC(h: Float, s: Float, l: Float, a: Float): Int {
    val hh = ((h % 360f) + 360f) % 360f / 360f
    val ss = s.coerceIn(0f, 1f); val ll = l.coerceIn(0f, 1f)
    fun f(n: Float): Float { val k = (n + hh * 12f) % 12f; val q = ss * min(ll, 1f - ll); return ll - q * max(-1f, min(min(k - 3f, 9f - k), 1f)) }
    val r = (f(0f) * 255f).roundToInt(); val g = (f(8f) * 255f).roundToInt(); val b = (f(4f) * 255f).roundToInt()
    return ((a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or (r shl 16) or (g shl 8) or b
}

/** Las cuatro luces de la aurora: [cx, cy, rx, ry] en partes de su caja, y el color (tono relativo, saturación, luz, alfa). */
private val AURORA = arrayOf(
    floatArrayOf(.18f, .22f, .38f, .34f, 0f, .96f, .55f, .36f),
    floatArrayOf(.86f, .18f, .34f, .40f, -45f, .92f, .56f, .30f),
    floatArrayOf(.62f, .98f, .46f, .38f, 150f, .85f, .48f, .20f),
    floatArrayOf(.40f, .60f, .30f, .30f, -90f, .90f, .40f, .16f)
)

/** «ease-in-out» de CSS (cubic-bezier(.42, 0, .58, 1)). */
private fun easeInOut(x: Float): Float {
    if (x <= 0f) return 0f; if (x >= 1f) return 1f
    var lo = 0f; var hi = 1f; var t = x
    repeat(24) {
        val bx = 3f * (1f - t) * (1f - t) * t * .42f + 3f * (1f - t) * t * t * .58f + t * t * t
        if (bx < x) lo = t else hi = t
        t = (lo + hi) / 2f
    }
    return 3f * (1f - t) * t * t + t * t * t
}

/** Por dónde va el movimiento de la aurora (46 s de ida y otros tantos de vuelta), de 0 a 1. */
internal fun driftAt(bg: Bg, now: Long): Float {
    val ms = bg.t + if (bg.moving) Base.reloj(now) else 0.0
    val it = floor(ms / 46000.0)
    var f = ((ms - it * 46000.0) / 46000.0).toFloat()
    if (it.toLong() % 2L != 0L) f = 1f - f
    return easeInOut(f)
}

@Composable
private fun Backdrop(bg: Bg, noise: Bitmap?, coverBmp: androidx.compose.ui.graphics.ImageBitmap?, wantCover: Boolean, quieto: Boolean = false) {
    val dens = LocalDensity.current.density
    var tick by remember { mutableStateOf(0L) }
    // (se mueve solo mientras se ve: guardada o tapada del todo por una ventana, no gasta. 8.4 beta 15 · va tan despacio
    //  —unos pocos píxeles por segundo, con luces muy suaves— que con moverla unas 12 veces por segundo se ve igual, y así la
    //  pantalla no tiene que volver a pintarse entera en cada fotograma solo por ella: con nada más moviéndose, el móvil descansa)
    val on = Base.on
    if (bg.moving && bg.mode != "negro" && on && !Tapa.on && !quieto) LaunchedEffect(bg) {
        Base.relojSigue(SystemClock.uptimeMillis())
        try { while (true) { if (withFrameNanos { n -> val ya = Base.cadaFotograma || Cuadros.lento(n); if (ya) tick = n; ya } && !Base.cadaFotograma) kotlinx.coroutines.delay(70) } }
        finally { Base.relojPara(SystemClock.uptimeMillis()) }
    }
    // la portada: al cambiar de canción, la nueva aparece encima de la de antes (0,9 s, como el «background-image» de
    // la web); al poner o quitar el fondo con portada, aparece o se va (su «opacity», 0,9 s); si la nueva aún no ha
    // llegado, se queda la de antes
    var cur by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var prev by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val fade = remember { androidx.compose.animation.core.Animatable(1f) }
    val first = remember { BooleanArray(1) { true } }
    val target = if (bg.mode == "portada") (coverBmp ?: if (wantCover) cur else null) else null
    LaunchedEffect(target) {
        if (target === cur) return@LaunchedEffect
        if (first[0] || !bg.fade) { prev = null; cur = target; fade.snapTo(1f); return@LaunchedEffect }
        prev = cur; cur = target; fade.snapTo(0f)
        fade.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.CubicBezierEasing(.25f, .1f, .25f, 1f)))
        prev = null
    }
    LaunchedEffect(Unit) { first[0] = false }
    // (9.0 · el fondo entero —color, luces, portada y grano— es UNA imagen que se rehace solo cuando algo suyo cambia: antes, por cada
    //  cosa que se moviera delante, o al bajar por una lista, la tarjeta gráfica lo volvía a pintar todo, capa sobre capa)
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
        // el color de debajo
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(bg.base))
            if (bg.mode == "negro") Base.drawn = "negro"
        }
        if (bg.mode != "negro") {
            // la aurora: su caja es un 25 % más grande por cada lado; se pinta UNA vez en su propia capa y lo que se mueve
            // (se desplaza, gira y crece desde su centro) es la capa entera, como hace la web: moverla no cuesta casi nada.
            // (la capa, a la mitad de tamaño y estirada al doble: la luz es tan suave que se ve igual, y ocupa un cuarto)
            val auroraAlpha = (if (bg.mode == "portada") .35f else 1f) * (if (bg.amoled) .5f else 1f) * (if (bg.vivid) 1.4f else 1f)
            Canvas(
                Modifier
                    .layout { ms, cs ->
                        val w = cs.maxWidth; val h = cs.maxHeight
                        val lw = (w * .75f).roundToInt(); val lh = (h * .75f).roundToInt()
                        val pl = ms.measure(Constraints.fixed(lw, lh))
                        layout(w, h) { pl.place(((w - lw) / 2f).roundToInt(), ((h - lh) / 2f).roundToInt()) }
                    }
                    .graphicsLayer {
                        tick
                        Base.frames++
                        val p = driftAt(bg, SystemClock.uptimeMillis())
                        val bw = size.width * 2f; val bh = size.height * 2f   // (la caja de verdad)
                        translationX = bw * .05f * p; translationY = -bh * .04f * p
                        rotationZ = 10f * p
                        val k = 2f * (1f + .1f * p); scaleX = k; scaleY = k
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
            ) {
                val bw = size.width; val bh = size.height
                drawIntoCanvas { cv ->
                    val nc = cv.nativeCanvas
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
                    // (la primera de la lista es la de arriba: se pintan de la última a la primera)
                    for (i in AURORA.indices.reversed()) {
                        val a = AURORA[i]
                        // (6.2 beta 8 · con el modo claro, luces claras y algo menos fuertes, como acuarela)
                        val c = if (bg.light) hslaC(bg.h + (if (i == 1) bg.d2 else a[4]), bg.s * a[5] * .9f, a[6] + .22f, a[7] * auroraAlpha * .72f)
                            else hslaC(bg.h + (if (i == 1) bg.d2 else a[4]), bg.s * a[5], a[6], a[7] * auroraAlpha)
                        val c0 = c and 0x00FFFFFF   // (el mismo color, transparente: así se desvanece como en la web)
                        val cx = bw * a[0]; val cy = bh * a[1]; val rx = bw * a[2]; val ry = bh * a[3]
                        val sh = android.graphics.RadialGradient(cx, cy, rx, intArrayOf(c, c0, c0), floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
                        val m = android.graphics.Matrix(); m.setScale(1f, ry / rx, cx, cy); sh.setLocalMatrix(m)
                        paint.shader = sh
                        nc.drawRect(0f, 0f, bw, bh, paint)
                    }
                }
                Base.drawn = "${bg.mode}:${bg.h.roundToInt()}:${(bg.s * 100).roundToInt()}:${if (bg.moving) "mueve" else "quieta"}" + if (cur != null) ":portada" else ""
            }
        }
        if (bg.mode != "negro") {
            val pv = prev; val cu = cur
            if (pv != null) CoverBack(pv, if (cu != null) 1f else 1f - fade.value, bg.light)
            if (cu != null) CoverBack(cu, if (pv != null || fade.value < 1f) fade.value else 1f, bg.light)
            // el grano, encima de todo (en «Negro puro» la web no tiene fondo: ni grano)
            if (noise != null && !bg.amoled) Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { cv ->
                    val paint = android.graphics.Paint()
                    paint.shader = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also {
                        val k = 180f * dens / noise.width; val m = android.graphics.Matrix(); m.setScale(k, k); it.setLocalMatrix(m)
                    }
                    paint.alpha = ((if (bg.light) 0.035f else 0.05f) * 255f).roundToInt()
                    cv.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
    }
}

/**
 * La portada de fondo: su caja es un 12 % más grande por cada lado que la pantalla, la imagen la cubre (centrada), y va
 * desenfocada 70 px, con más color y menos luz. Como en la web, el desenfoque se aclara hacia los bordes de esa caja
 * (fuera de ella no hay nada): por eso la caja entera es la capa que se desenfoca.
 */
@Composable
private fun CoverBack(bmp: androidx.compose.ui.graphics.ImageBitmap, alpha: Float, light: Boolean = false) {
    val dens = LocalDensity.current.density
    val cm = remember(light) {
        val m = ColorMatrix(); m.setToSaturation(if (light) 1.2f else 1.35f)
        // (6.2 beta 8 · con el modo claro, aclarada: como si se viera a través de un papel)
        val b = if (light) .4f else .42f; val o = if (light) 255f * .6f else 0f
        val br = ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, o, 0f, b, 0f, 0f, o, 0f, 0f, b, 0f, o, 0f, 0f, 0f, 1f, 0f))
        m.timesAssign(br); m
    }
    var mod = Modifier.layout { ms, cs ->
        val w = cs.maxWidth; val h = cs.maxHeight
        val bw = (w * 1.24f).roundToInt(); val bh = (h * 1.24f).roundToInt()
        val pl = ms.measure(Constraints.fixed(bw, bh))
        layout(w, h) { pl.place(-((bw - w) / 2f).roundToInt(), -((bh - h) / 2f).roundToInt()) }
    }
    if (Build.VERSION.SDK_INT >= 31) mod = mod.graphicsLayer {
        // (el desenfoque de CSS es una gaussiana de desviación 70 px; Android pide el «radio»: desviación = 0,57735 · radio + 0,5)
        val r = max(1f, (70f * dens - 0.5f) / 0.57735f)
        renderEffect = RenderEffect.createBlurEffect(r, r, Shader.TileMode.DECAL).asComposeRenderEffect()
        this.alpha = alpha
    } else mod = mod.graphicsLayer { this.alpha = alpha }
    Canvas(mod) {
        val bw = size.width; val bh = size.height
        // «cover»: la imagen llena la caja, centrada
        val iw = bmp.width.toFloat(); val ih = bmp.height.toFloat()
        val k = max(bw / iw, bh / ih)
        val dw = iw * k; val dh = ih * k
        drawIntoCanvas { cv ->
            val p = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
            p.colorFilter = ColorFilter.colorMatrix(cm).asAndroidColorFilter()
            val src = if (Build.VERSION.SDK_INT >= 31) bmp else blurSoft(bmp)
            cv.nativeCanvas.drawBitmap(src.asAndroidBitmap(), null,
                android.graphics.RectF((bw - dw) / 2f, (bh - dh) / 2f, (bw + dw) / 2f, (bh + dh) / 2f), p)
        }
    }
}

/** (Android 11 o antes, sin desenfoque de capa: la imagen en pequeñito y estirada se parece mucho a una muy borrosa) */
private val softCache = HashMap<androidx.compose.ui.graphics.ImageBitmap, androidx.compose.ui.graphics.ImageBitmap>()
private fun blurSoft(b: androidx.compose.ui.graphics.ImageBitmap): androidx.compose.ui.graphics.ImageBitmap {
    softCache[b]?.let { return it }
    val src = b.asAndroidBitmap()
    val small = Bitmap.createScaledBitmap(src, 6, max(1, (6f * src.height / max(1, src.width)).roundToInt()), true)
    val out = Bitmap.createScaledBitmap(small, 96, max(1, (96f * src.height / max(1, src.width)).roundToInt()), true).asImageBitmap()
    if (softCache.size > 4) softCache.clear()
    softCache[b] = out
    return out
}

// ---------------------------------------------------------------- el grano
/**
 * El grano de la web: un «feTurbulence» de SVG (ruido fractal, frecuencia .85, dos octavas, en baldosas de 180 px que
 * casan), calculado aquí con el algoritmo de la especificación de SVG, en el espacio de color «linearRGB» que usan los
 * filtros y pasado a sRGB. Se hace una vez por pantalla (unos milisegundos, fuera del hilo de la pantalla).
 */
@Composable
private fun rememberNoise(dens: Float): Bitmap? {
    var bmp by remember { mutableStateOf<Bitmap?>(Noise.cached(dens)) }
    if (bmp == null) LaunchedEffect(dens) {
        bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Noise.make(dens) }
    }
    return bmp
}

internal object Noise {
    private class Hecho(val d: Float, val bmp: Bitmap)
    @Volatile private var hecho: Hecho? = null
    /** El de una pantalla de densidad [d], si ya está hecho. (8.4 beta 16 · sin esperar a que se acabe: lo pregunta la pantalla al abrir Órbita, y antes se quedaba parada hasta tenerlo.) */
    fun cached(d: Float): Bitmap? = hecho?.takeIf { it.d == d }?.bmp

    private const val BSIZE = 0x100
    private const val BM = 0xff
    private const val PERLIN_N = 0x1000
    private val lattice = IntArray(BSIZE + BSIZE + 2)
    private val grad = Array(4) { Array(BSIZE + BSIZE + 2) { DoubleArray(2) } }
    private var ready = false

    private fun random(s: Long): Long {
        var r = 16807L * (s % 127773L) - 2836L * (s / 127773L)
        if (r <= 0) r += 2147483647L
        return r
    }
    private fun init(seed0: Long) {
        var seed = seed0
        if (seed <= 0) seed = -(seed % (2147483647L - 1)) + 1
        if (seed > 2147483647L - 1) seed = 2147483647L - 1
        var i = 0
        for (k in 0 until 4) {
            i = 0
            while (i < BSIZE) {
                lattice[i] = i
                for (j in 0 until 2) { seed = random(seed); grad[k][i][j] = ((seed % (BSIZE + BSIZE)) - BSIZE).toDouble() / BSIZE }
                val s = sqrt(grad[k][i][0] * grad[k][i][0] + grad[k][i][1] * grad[k][i][1])
                grad[k][i][0] /= s; grad[k][i][1] /= s
                i++
            }
        }
        while (--i > 0) {
            val k = lattice[i]
            seed = random(seed)
            val j = (seed % BSIZE).toInt()
            lattice[i] = lattice[j]; lattice[j] = k
        }
        for (ii in 0 until BSIZE + 2) {
            lattice[BSIZE + ii] = lattice[ii]
            for (k in 0 until 4) for (j in 0 until 2) grad[k][BSIZE + ii][j] = grad[k][ii][j]
        }
        ready = true
    }
    private fun suave(t: Double) = t * t * (3.0 - 2.0 * t)

    /**
     * Una octava del ruido (8.4 beta 16 · la misma cuenta de la especificación, haciendo una sola vez lo que se repite: cada
     * columna, y cada fila, cae siempre en el mismo sitio de la rejilla; y en una fila, lo que pone cada nudo vale para todos
     * sus puntos. Sale el mismo grano, punto por punto, y tarda unas cinco veces menos). [f]: la frecuencia; [w]: cada cuántas
     * casillas se repite, y [tope]: desde dónde.
     */
    private class Octava(n: Int, k: Double, f: Double, private val w: Int, private val tope: Int, private val peso: Double) {
        private val casilla = IntArray(n); private val dentro = DoubleArray(n); private val sube = DoubleArray(n)
        private val base: Int; private val nudo: IntArray; private val gx: DoubleArray; private val gy: DoubleArray
        init {
            // (la región del filtro es la del dibujo con un 10 % más por cada lado: 216 px desde −18; y el navegador toma cada
            //  punto medio px más adentro; así, medido contra Chrome, sale el mismo grano, punto por punto)
            for (q in 0 until n) { val t = ((q + 0.5) * k + 0.5) * f + PERLIN_N; casilla[q] = t.toInt(); dentro[q] = t - t.toInt(); sube[q] = suave(dentro[q]) }
            base = casilla[0]; nudo = IntArray(casilla[n - 1] + 2 - base) { lattice[casa(base + it)] }; gx = DoubleArray(nudo.size); gy = DoubleArray(nudo.size)
        }
        private fun casa(c: Int) = (if (c >= tope) c - w else c) and BM   // (después de casar las baldosas, como en la especificación)
        /** Suma en [a] lo de la fila [y] para el canal [ch]. */
        fun fila(ch: Int, y: Int, a: DoubleArray) {
            val b0 = casa(casilla[y]); val b1 = casa(casilla[y] + 1); val ry0 = dentro[y]; val ry1 = ry0 - 1.0; val sy = sube[y]; val g = grad[ch]
            for (m in nudo.indices) {
                val g0 = g[lattice[nudo[m] + b0]]; val g1 = g[lattice[nudo[m] + b1]]
                val u = ry0 * g0[1]; gx[m] = g0[0] + sy * (g1[0] - g0[0]); gy[m] = u + sy * (ry1 * g1[1] - u)
            }
            for (x in a.indices) {
                val m = casilla[x] - base; val rx = dentro[x]
                val u = rx * gx[m] + gy[m]; val v = (rx - 1.0) * gx[m + 1] + gy[m + 1]
                a[x] += (u + sube[x] * (v - u)) * peso
            }
        }
    }

    /** Los puntos de una baldosa de [n] × [n]: ruido fractal de dos octavas en cada canal (transparencia, rojo, verde y azul). */
    private fun puntos(n: Int): IntArray {
        if (!ready) init(0L)
        val k = 180.0 / n; val tile = 216.0
        // (baldosas que casan: la frecuencia se ajusta al tamaño de la baldosa)
        val lo = floor(tile * .85) / tile; val hi = ceil(tile * .85) / tile; val f = if (.85 / lo < hi / .85) lo else hi
        val w = (tile * f + 0.5).toInt(); val tope = (-18.0 * f + PERLIN_N + w).toInt()
        val octavas = arrayOf(Octava(n, k, f, w, tope, 1.0), Octava(n, k, f * 2, w * 2, tope * 2 - PERLIN_N, 0.5))
        // de «linearRGB» a sRGB: desde qué luz toca cada uno de los 256 tonos, y por cuál empezar a mirar
        val desde = DoubleArray(257) { val s = (it - 0.5) / 255.0; if (it == 256) 2.0 else if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        val cerca = IntArray(1025); var t = 0; for (q in cerca.indices) { while (desde[t + 1] <= q / 1024.0) t++; cerca[q] = t }
        val px = IntArray(n * n); val a = DoubleArray(n)
        for (y in 0 until n) for (ch in 0 until 4) {
            a.fill(0.0); for (o in octavas) o.fila(ch, y, a)
            for (x in 0 until n) {
                // (suma · 255 + 255) / 2, de 0 a 1
                val c = ((a[x] + 1.0) / 2.0).coerceIn(0.0, 1.0)
                val v = if (ch == 3) (c * 255.0).roundToInt() else { var q = cerca[(c * 1024.0).toInt()]; while (c >= desde[q + 1]) q++; q }
                px[y * n + x] = px[y * n + x] or (v shl (if (ch == 3) 24 else 16 - 8 * ch))
            }
        }
        return px
    }

    @Synchronized fun make(d: Float): Bitmap {
        cached(d)?.let { return it }
        val t0 = SystemClock.uptimeMillis()
        val n = max(8, (180f * d).roundToInt())
        val bmp = Bitmap.createBitmap(puntos(n), n, n, Bitmap.Config.ARGB_8888)
        hecho = Hecho(d, bmp)
        Base.noiseMs = SystemClock.uptimeMillis() - t0
        return bmp
    }
}
