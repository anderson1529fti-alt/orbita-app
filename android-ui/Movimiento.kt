package __PACKAGE__

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 6.2 · Lo que se mueve (como en la web hasta la 5.3, y algo más): el espectro del motor mientras alguien lo mira, las
 * luces con la música (el bombo y lo fuerte que suena), el corazón que late al marcar una favorita, las filas que entran
 * en cascada y la vibración de los botones.
 */
internal val SALIDA: Easing = Easing { x -> 1f - (1f - x).pow(3) }   // («npEase» de la web: rápido al principio y suave al final)
internal val CURVA = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** El motor solo analiza lo que suena (el espectro) mientras lo mira algo: un visualizador, el disco, las luces… */
internal object Espectro {
    @Volatile private var used = 0L
    /** Lo llama quien lee [NovaCore.lastSpec] (en cada fotograma, mientras lo lee). */
    fun use() { used = SystemClock.uptimeMillis() }
    /** Alguien lo está mirando. */
    val mirado: Boolean get() = SystemClock.uptimeMillis() - used < 1500
    /** Cada cuarto de segundo (VizCtl.sync): encendido si hay un visualizador o alguien lo ha mirado hace poco. */
    fun sync(viz: Boolean) {
        val want = viz || mirado
        try { NovaCore.engine?.setViz(want) } catch (ignored: Throwable) { }
    }
    /** El último espectro, si es de hace menos de medio segundo. */
    fun now(): ByteArray? { val s = NovaCore.lastSpec ?: return null; return if (SystemClock.uptimeMillis() - NovaCore.lastSpecAt < 500) s else null }
}

/** «Luces con la música»: el bombo (k, salta a 1 y se apaga), lo fuerte que suena (l) y lo mismo, lento (slow). */
internal object Luces {
    var k by mutableFloatStateOf(0f); private set
    var l by mutableFloatStateOf(0f); private set
    var slow by mutableFloatStateOf(0f); private set
    private var t = 0L; private var seen: ByteArray? = null; private var avg = 0.4f; private var kickAt = 0L
    // (6.2 beta 6 · con «Animaciones: suaves», nada late con la música)
    fun on(): Boolean = Prefs.bool("lights", true) && !Nativo.lite() && !Uso.soft()
    /** Una vez por fotograma (mientras se ve algo que late). Devuelve si aún se mueve. */
    fun step(now: Long, playing: Boolean): Boolean {
        val dt = min(0.06f, if (t > 0) (now - t) / 1000f else 0.016f); t = now
        var kk = 0f; var lv = 0f; var hit = false
        if (playing) {
            Espectro.use()
            val sp = Espectro.now()
            if (sp != null && sp.size >= 776) {
                kk = (sp[768].toInt() and 255) / 255f; lv = (sp[773].toInt() and 255) / 255f
                if (sp !== seen) { seen = sp; if ((sp[774].toInt() and 1) != 0) hit = true }
            } else if (sp != null && sp.size >= 256) {
                kk = max(sp[1].toInt() and 255, sp[2].toInt() and 255) / 255f
                var b = 0; for (i in 1 until 120) b += sp[i].toInt() and 255; lv = b / 119f / 255f
                avg += (kk - avg) * min(1f, dt * 3)
                if (kk > avg * 1.18f && kk > 0.45f && now - kickAt > 230) hit = true
            }
        }
        if (hit) { k = 1f; kickAt = now } else k *= exp(-dt * 6.5f)
        val L = if (playing) ((lv - 0.45f) / 0.45f).coerceIn(0f, 1f) else 0f
        l += (L - l) * min(1f, dt * (if (L > l) 12f else 4f))
        slow += (L - slow) * min(1f, dt * (if (playing) 0.9f else 2.5f))
        return playing || k > 0.004f || l > 0.004f || slow > 0.004f
    }
    fun rest() { k = 0f; l = 0f; slow = 0f; t = 0 }
}

// ---------------------------------------------------------------- 9.0 · lo que no para, todo al mismo compás ([Cuadros])
// (lo que se cambia se cambia DENTRO del fotograma: así se ve en ese mismo, junto con lo demás, y no en el siguiente)
/** Hace [cosa] en cada fotograma en el que toca moverse: lo que gira, baila o sigue la música. */
internal suspend fun sinParar(cosa: (Long) -> Unit) { while (true) withFrameNanos { if (Cuadros.toca(it)) cosa(it) } }
/** A la mitad de ese paso, descansando entre medias: lo pequeño que late. */
internal suspend fun latiendo(cosa: (Long) -> Unit) { while (true) { while (!withFrameNanos { val ya = Cuadros.medio(it); if (ya) cosa(it); ya }) { }; delay(22) } }
/** De 10 a 13 veces por segundo: lo que va tan despacio que no se le ven los pasos. */
internal suspend fun despacio(cosa: (Long) -> Unit) { while (true) { while (!withFrameNanos { val ya = Cuadros.lento(it); if (ya) cosa(it); ya }) { }; delay(70) } }
/** Espera [ms] antes de volver a mirar algo. Con la app sin verse (la pantalla apagada u otra app delante) no hay fotogramas, y aquí se
 *  queda hasta que se vuelva a ver: un «delay» solo seguiría despertando al móvil toda la noche. */
internal suspend fun reposa(ms: Long) { withFrameNanos { }; delay(ms) }

private val PINTA = android.graphics.Paint().apply { color = -1; isFilterBitmap = false }
private val PUNTO by lazy { android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(-1) } }
/** Pinta una [Malla] entera, de una vez. (Antes de Android 10, la tarjeta gráfica no coge triángulos sueltos: van como una red, con los nudos repetidos para que no se vea lo de en medio.) */
internal fun android.graphics.Canvas.malla(m: Malla) {
    if (m.ni == 0) return
    if (android.os.Build.VERSION.SDK_INT >= 29 || !isHardwareAccelerated) { drawVertices(android.graphics.Canvas.VertexMode.TRIANGLES, m.nv * 2, m.xy, 0, null, 0, m.col, 0, m.idx, 0, m.ni, PINTA); return }
    var i = 0
    while (i < m.ni) {
        val n = min(m.ni - i, 30_000) / 3; val xy = FloatArray(n * 12); val col = IntArray(n * 6); var q = 0
        fun v(k: Int) { val j = m.idx[k].toInt() and 0xFFFF; xy[q * 2] = m.xy[j * 2]; xy[q * 2 + 1] = m.xy[j * 2 + 1]; col[q++] = m.col[j] }
        for (t in 0 until n) { val a = i + t * 3; v(a); v(a); v(a); v(a + 1); v(a + 2); v(a + 2) }
        drawBitmapMesh(PUNTO, 1, n * 3 - 1, xy, 0, col, 0, PINTA); i += n * 3
    }
}

/** La vibración corta de los botones (como la de la web), si está puesta «Vibración al tocar». */
internal object Toque {
    private var last = 0L
    fun tick() {
        if (!Prefs.bool("haptics", true)) return
        val now = SystemClock.uptimeMillis(); if (now - last < 40) return; last = now
        try {
            val v = Nativo.act?.getSystemService(android.os.Vibrator::class.java) ?: return
            if (android.os.Build.VERSION.SDK_INT >= 29) v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK))
            else v.vibrate(android.os.VibrationEffect.createOneShot(6, 60))
        } catch (ignored: Throwable) { }
    }
}

/**
 * El corazón de «me gusta»: al marcarla, late (crece, se encoge un poco y vuelve) y sale de él un aro de luz que se
 * abre y se apaga (el «heartPop» de la web). Solo cuando la marcas tú, no al cambiar de canción.
 */
@Composable
internal fun HeartIco(path: String, liked: Boolean, id: String?, size: Float, on: Color, off: Color, box: Float = 34f) {
    val beat = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }
    val was = remember { arrayOf<Any?>(liked, id) }
    LaunchedEffect(liked, id) {
        val wl = was[0] as Boolean; val wid = was[1] as String?
        was[0] = liked; was[1] = id
        if (liked && !wl && id != null && wid == id && !Nativo.lite()) {
            launch { beat.snapTo(1f); beat.animateTo(1f, keyframes { durationMillis = 480; 1.4f at 168; 0.9f at 336 }) }
            launch { ring.snapTo(0f); ring.animateTo(1f, tween(520, easing = SALIDA)) }
        }
    }
    Box(Modifier.size(box.dp).drawBehind {
        val r = ring.value
        if (r < 1f) {
            val sc = 0.3f + 1.4f * r
            val rad = (this.size.minDimension / 2 + 2.dp.toPx()) * sc - 1.dp.toPx()
            drawCircle(on, radius = max(1f, rad), style = Stroke(2.dp.toPx()), alpha = 0.9f * (1f - r))
        }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value }) { Ico(path, size, if (liked) on else off, fill = liked, round = false) }
    }
}

/**
 * 8.1 · Lo que duran las animaciones de Órbita. Las de Android (las de Compose) miran esto en vez de mirar el móvil: la
 * escala de animación del móvil, salvo que la tenga quitada (en sus ajustes, en las opciones de desarrollo o con algunos
 * modos de ahorro de batería) y en Ajustes se haya pedido «Animar Órbita aunque el móvil no anime». Antes, con las del
 * móvil quitadas, en Órbita no se movía nada: ni la entrada, ni los botones al tocarlos, ni la cinta de titulares.
 */
@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
internal object Escala : androidx.compose.ui.MotionDurationScale {
    @Volatile private var ctx: android.content.Context? = null
    /** «Animar Órbita aunque el móvil no anime» (aquí, para no leerlo de la base de datos en cada animación). */
    @Volatile var siempre = false
    @Volatile private var puesta = false
    /** (para las pruebas) si las pantallas de Órbita la usan de verdad */
    @Volatile var visto: Boolean? = null
    @Volatile private var leida = 1f
    @Volatile private var leidaAt = -1L
    fun init(c: android.content.Context) {
        ctx = c.applicationContext
        siempre = try { Prefs.bool("animSys", false) } catch (t: Throwable) { false }
        leidaAt = -1L
    }
    /** La del móvil: 1 normal, 0 quitadas (se vuelve a mirar como mucho cada medio segundo). */
    fun sistema(): Float {
        val now = android.os.SystemClock.uptimeMillis()
        if (leidaAt < 0 || now - leidaAt > 500) {
            leida = try { android.provider.Settings.Global.getFloat(ctx?.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (t: Throwable) { 1f }
            leidaAt = now
        }
        return leida
    }
    /** ¿Quitadas para Órbita? (las del móvil quitadas y sin pedir que Órbita anime igualmente) */
    fun quitadas(): Boolean = sistema() == 0f && !siempre
    override val scaleFactor: Float get() { val s = sistema(); return if (s == 0f && siempre) 1f else s }
    /** Que las pantallas de Órbita usen esta escala (una vez, antes de crear ninguna). */
    fun instalar() {
        if (puesta) return
        puesta = true
        androidx.compose.ui.platform.WindowRecomposerPolicy.setFactory(object : androidx.compose.ui.platform.WindowRecomposerFactory {
            override fun createRecomposer(windowRootView: android.view.View): androidx.compose.runtime.Recomposer =
                windowRootView.createLifecycleAwareWindowRecomposer(Escala)
        })
    }
}

/**
 * 7.0 · Cuánto se mueve todo, según «Tu forma de usarla» (y «quitar animaciones» de Android): 0 nada, 1 suaves (las
 * cosas aparecen y desaparecen sin desplazarse), 2 normales (lo de siempre) y 3 intensas (algo más de recorrido y un
 * pequeño rebote). Todo lo que se mueve al entrar o al tocar lo mira: pantallas, ventanas, listas y botones.
 */
internal object Mov {
    fun nivel(): Int = if (Nativo.lite()) 0 else when (Uso.anim()) { "soft" -> 1; "intense" -> 3; else -> 2 }
    /** El recorrido (en dp) de algo que entra: nada en «suaves», más en «intensas». */
    fun dist(n: Int, base: Float): Float = when (n) { 0, 1 -> 0f; 3 -> base * 1.7f; else -> base }
    /** Lo que dura (ms): algo menos en «suaves», algo más en «intensas». */
    fun ms(n: Int, base: Int): Int = when (n) { 0 -> 0; 1 -> base * 4 / 5; 3 -> base * 13 / 10; else -> base }
}

/** Cuándo se ha entrado en la pantalla (o abierto la ventana) de ahora: lo que se ve al entrar llega en cascada. */
internal object Cascada {
    @Volatile var at = 0L
    private var n = 0
    fun enter() { at = SystemClock.uptimeMillis(); n = 0 }
    /** El turno de lo siguiente que aparece (los recuadros no saben cuántos hay antes que ellos). */
    fun next(): Int = n++
}

/**
 * 9.0 · El paso de una pantalla a otra, cuando ha pasado [t] (de 0 a 1) de su tiempo: la que llega entra del lado de su pestaña (o
 * sube, si se va hacia dentro: Ajustes, la conversación…) mientras la de antes ([seVa]) se aparta hacia el otro. [sola]: no hay otra
 * debajo. Con «suaves», solo se funden; sin animaciones, nada.
 */
internal fun Modifier.pasoDePantalla(t: () -> Float, lv: Int, r: Rumbo, seVa: Boolean, sola: Boolean): Modifier = this.graphicsLayer {
    val v = t()   // (se lee al dibujar: la pantalla no se rehace en cada imagen de la animación)
    if (lv == 0 || (v >= 1f && !seVa)) return@graphicsLayer
    val k = CURVA.transform(v)
    alpha = if (seVa) Pila.apaga(v) else if (sola) .3f + .7f * k else Pila.enciende(v)
    if (lv == 1) return@graphicsLayer
    if (r.x != 0f) translationX = r.x * (if (seVa) -k else 1f - k) * Mov.dist(lv, 24f).dp.toPx()
    // (hacia dentro: la nueva sube y la de antes se queda un poco atrás; de vuelta, al revés)
    else if (seVa == (r.y < 0f)) translationY = (if (seVa) k * Mov.dist(lv, 16f) else (1f - k) * Mov.dist(lv, 14f)).dp.toPx()
    else { val e = .03f * (if (seVa) k else 1f - k); scaleX = 1f - e; scaleY = 1f - e }
    if (lv == 3 && !seVa && r.x != 0f) { val e = .985f + .015f * k; scaleX = e; scaleY = e }
}

/** 9.0 · Lo que se está yendo: se ve un momento más, pero ya no se puede tocar ni lo lee quien no ve. */
internal fun Modifier.yaNo(): Modifier = this.clearAndSetSemantics { }
    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }

/**
 * 7.0 · Mientras Nova trabaja (el remix): unas barras que suben y bajan como un ecualizador, con los colores del tema.
 * Sin animaciones se quedan quietas; con «suaves», más despacio y más bajas; con «intensas», más altas.
 */
@Composable
internal fun Trabajando(a: Color, b: Color, modifier: Modifier = Modifier, bars: Int = 24) {
    val lv = remember { Mov.nivel() }
    // (sin animaciones, ni se pone en marcha: no gasta)
    val s = pulso()
    androidx.compose.foundation.Canvas(modifier) {
        val t = s() / (if (lv == 1) 3.2f else 2f)
        val w = size.width / bars; val gap = w * 0.32f; val hMax = size.height
        val amp = when (lv) { 0 -> 0f; 1 -> 0.45f; 3 -> 1f; else -> 0.8f }
        for (i in 0 until bars) {
            val ph = (t + i * 0.073f) * 6.2832f
            val wave = 0.5f + 0.5f * (kotlin.math.sin(ph) * 0.6f + kotlin.math.sin(ph * 2.3f + i) * 0.4f)
            val h = hMax * (0.18f + if (lv == 0) 0.25f + 0.2f * ((i * 7) % 5) / 4f else amp * 0.82f * wave)
            val f = i / (bars - 1f)
            val c = androidx.compose.ui.graphics.lerp(a, b, f)
            drawRoundRect(c, androidx.compose.ui.geometry.Offset(i * w + gap / 2, (hMax - h) / 2), androidx.compose.ui.geometry.Size(w - gap, h), androidx.compose.ui.geometry.CornerRadius((w - gap) / 2))
        }
    }
}

/**
 * El halo de la portada (como el de la web: los dos colores de la portada, muy difuminados, saliendo por los lados).
 * Una imagen pequeñita con el degradado que, agrandada con suavizado, queda difuminada (sirve en todos los Android).
 */
internal object Halo {
    private val cache = HashMap<Long, ImageBitmap>()
    fun of(c1: Color, c2: Color): ImageBitmap {
        val key = (c1.value.toLong() * 31) xor c2.value.toLong()
        cache[key]?.let { return it }
        val n = 24; val m = 5
        val b = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b)
        val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        pt.shader = android.graphics.LinearGradient(m.toFloat(), m.toFloat(), (n - m).toFloat(), (n - m).toFloat(), c1.toArgbInt(), c2.toArgbInt(), android.graphics.Shader.TileMode.CLAMP)
        cv.drawRoundRect(android.graphics.RectF(m.toFloat(), m.toFloat(), (n - m).toFloat(), (n - m).toFloat()), 3.5f, 3.5f, pt)
        // dos pasadas de difuminado de 3 × 3 (en pequeño): al agrandarla queda como el «blur(30px)» de la web
        val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n)
        repeat(2) {
            val o = IntArray(n * n)
            for (y in 0 until n) for (x in 0 until n) {
                // (los colores, pesados por lo que se ven: lo transparente no oscurece los bordes)
                var a = 0; var r = 0; var g = 0; var bl = 0; var c = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = x + dx; val yy = y + dy; if (xx < 0 || yy < 0 || xx >= n || yy >= n) continue
                    val v = px[yy * n + xx]; val va = v ushr 24
                    a += va; r += ((v shr 16) and 255) * va; g += ((v shr 8) and 255) * va; bl += (v and 255) * va; c++
                }
                val w = max(1, a)
                o[y * n + x] = ((a / c) shl 24) or ((r / w) shl 16) or ((g / w) shl 8) or (bl / w)
            }
            System.arraycopy(o, 0, px, 0, n * n)
        }
        b.setPixels(px, 0, n, 0, 0, n, n)
        val img = b.asImageBitmap()
        if (cache.size > 24) cache.clear()
        cache[key] = img
        return img
    }
    private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
}
