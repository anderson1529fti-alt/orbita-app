package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 9.0 · El tocadiscos de Nova (la Inicio nueva). Ella flota encima y el plato, visto desde delante y un poco desde arriba, gira
 * con lo que suena: alrededor, las barras de la música; en su borde, por dónde va la canción. Girarlo con el dedo es la ruleta;
 * dejar el dedo encima, elegir qué hay debajo de Nova; tocarla a ella, que reaccione; tocar el disco, abrir el reproductor.
 *
 * El plato y sus surcos (que no cambian) se pintan una vez en una imagen; en cada fotograma solo se dibujan la etiqueta y sus
 * brillos girando, las barras y el arco. Como mucho 72 veces por segundo, y ninguna si no se ve.
 */
internal object Plato {
    val MODOS = listOf("vinilo" to "Vinilo", "portada" to "Portada", "galaxia" to "Galaxia", "orbita" to "Órbita", "particulas" to "Partículas")
    /** Lo que hay debajo de Nova (si aún no se ha elegido, lo que se tenía en Ajustes › Portadas de antes de la 9). */
    fun modo(): String {
        @Suppress("UNUSED_VARIABLE") val v = Ver.n
        val m = Prefs.str("plato", ""); if (MODOS.any { it.first == m }) return m
        return when (Prefs.str("heroMode", "vinyl")) { "art" -> "portada"; "viz" -> "galaxia"; else -> "vinilo" }
    }
    fun luz(m: String): Boolean = m != "vinilo" && m != "portada"
    fun pon(m: String) { if (m == modo() || MODOS.none { it.first == m }) return; Prefs.set("plato", m); Ver.bump(); Mascota.pasa(Suceso.SALTA) }

    /** Lo que ha girado y a cuánto gira (grados, y grados por segundo): se guarda aunque se cambie de pantalla. */
    @Volatile var ang = 0f
    @Volatile var vel = 0f
    /** Si lo lleva el dedo. */
    @Volatile var manda = false
    /** Cuándo le ha caído encima el disco de una funda (da un botecito). */
    val botaAt = mutableLongStateOf(0L)
    /** El reloj de lo que se mueve en el plato (ns): quien vaya a su compás (el punto de arriba) no gasta uno suyo. */
    val cuadro = mutableLongStateOf(0L)
    /** Dónde está en la ventana (centro y radio del vinilo, en píxeles) para que el disco de una funda vuele hasta él. */
    @Volatile var sitio: FloatArray? = null
}

private const val COS = .390731f
private const val SEN = .920505f

/** Cómo se ve un punto del plato (en píxeles, desde su centro): tumbado 67 grados y con perspectiva. */
internal class Tumbado(val cx: Float, val cy: Float, d: Float) {
    private val lejos = 1100f * d
    fun w(y: Float): Float = lejos / (lejos - y * SEN)
    fun x(x: Float, y: Float): Float = cx + x * w(y)
    fun y(y: Float): Float = cy + y * COS * w(y)
    /** La misma cuenta para el lienzo ([baja]: algo que está más abajo que el plato, como su canto). */
    fun matriz(baja: Float = 0f): Matrix { val k = SEN / lejos; return Matrix().apply { setValues(floatArrayOf(1f, -cx * k, cx, 0f, COS - cy * k, cy + baja, 0f, -k, 1f)) } }
}

// ================================================================ lo que no cambia
/** El plato quieto (su canto, el vinilo con sus surcos y el carril del tiempo), pintado una vez para cada tamaño. */
private object PlatoFijo {
    /** ([sale]: lo que asoma por cada lado de la pantalla; al encogerse la escena, se ve) */
    class Hecho(val clave: String, val bmp: Bitmap, val sube: Int, val sale: Float)
    private val hechos = ArrayList<Hecho>()
    @Synchronized fun de(w: Int, r: Float, d: Float, luz: Boolean, claro: Boolean, barras: Boolean): Hecho {
        val clave = "$w ${r.roundToInt()} $luz $claro $barras"
        hechos.firstOrNull { it.clave == clave }?.let { return it }
        val p0 = Tumbado(w / 2f, 0f, d); val sale = max(0f, ceil(.9f * r * p0.w(r) - w / 2f)); val an = w + 2 * sale.toInt()
        val sube = ceil(-p0.y(-r)).toInt() + 2; val alto = sube + ceil(p0.y(r) + 8 * d * p0.w(r)).toInt() + 3
        val b = Bitmap.createBitmap(max(1, an), max(1, alto), Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        val t = Tumbado(an / 2f, sube.toFloat(), d); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val v = .82f * r
        // el canto: el mismo disco, un poco más abajo
        c.save(); c.concat(t.matriz(8 * d))
        p.shader = LinearGradient(-v, 0f, v, 0f, intArrayOf(0xFF1B1627.toInt(), 0xFF3A3350.toInt(), 0xFF15111F.toInt()), floatArrayOf(0f, .48f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, v, p); c.restore()
        c.save(); c.concat(t.matriz())
        p.shader = RadialGradient(0f, 0f, v * 1.4142f, if (luz) intArrayOf(0xFF0F0A1A.toInt(), 0xFF07050C.toInt(), 0xFF07050C.toInt()) else intArrayOf(0xFF241D33.toInt(), 0xFF241D33.toInt(), 0xFF08060D.toInt(), 0xFF08060D.toInt()),
            if (luz) floatArrayOf(0f, .71f, 1f) else floatArrayOf(0f, .2f, .71f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, v, p); p.shader = null
        p.style = android.graphics.Paint.Style.STROKE
        if (!luz) { p.strokeWidth = d; var q = .5f * d; while (q < v - d) { p.color = 0x10FFFFFF; c.drawCircle(0f, 0f, q, p); q += 5 * d } }
        // el carril de por dónde va la canción
        p.color = if (claro) 0x1C1C1530 else 0x1FFFFFFF
        if (barras) { p.strokeWidth = .025f * r; c.drawCircle(0f, 0f, .848f * r, p) }
        else { p.color = if (claro) 0x231C1530 else 0x26FFFFFF; p.strokeWidth = .021f * r; p.strokeCap = android.graphics.Paint.Cap.ROUND; val q = .872f * r; c.drawArc(RectF(-q, -q, q, q), 17.2f, 145.6f, false, p) }
        c.restore()
        val h = Hecho(clave, b, sube, sale); hechos.add(h); if (hechos.size > 3) hechos.removeAt(0)
        return h
    }
}

/** La portada de una canción que no tiene, en un cuadro de lado [x]: su inicial sobre su color. Sin canción, la etiqueta de Órbita FM en los dos colores [c1] y [c2]. */
internal fun sinPortada(c: android.graphics.Canvas, x: Float, t: Track?, c1: Int, c2: Int, tf: Typeface?) {
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    if (t == null) p.shader = LinearGradient(0f, 0f, x, x, c1, c2, Shader.TileMode.CLAMP)
    else { val h = Momento.phHue(t).toFloat(); p.shader = LinearGradient(0f, 0f, x, x, hsl(h, .75f, .5f).toArgb(), hsl(h + 60f, .7f, .26f).toArgb(), Shader.TileMode.CLAMP) }
    c.drawRect(0f, 0f, x, x, p); p.shader = null
    p.typeface = tf; p.textAlign = android.graphics.Paint.Align.CENTER
    if (t == null) { p.color = 0xD914081C.toInt(); p.textSize = x * .15f; c.drawText("ÓRBITA", x / 2, x * .34f - (p.ascent() + p.descent()) / 2, p); p.textSize = x * .1f; c.drawText("FM", x / 2, x * .7f - (p.ascent() + p.descent()) / 2, p) }
    else { p.color = -1; p.textSize = x * .42f; c.drawText(t.title.trim().take(1).uppercase().ifEmpty { "♪" }, x / 2, x / 2 - (p.ascent() + p.descent()) / 2, p) }
}

/** Las etiquetas (las portadas hechas círculo): cada una se prepara una vez, al tamaño al que se va a ver. */
internal class Etiquetas(private val d: Float, private val tf: Typeface?, private val c1: Int, private val c2: Int) {
    private class Una(val sh: BitmapShader, val px: Int, val de: java.lang.ref.WeakReference<Bitmap?>)
    private val m = LinkedHashMap<String, Una>()
    private val mt = Matrix()
    /** La de la canción [id], para un círculo de radio [r] ([surcos]: la portada como disco entero, con sus surcos y su agujero). */
    fun de(id: String, r: Float, tope: Float, surcos: Boolean): Shader {
        val px = max(48, (tope * 2 * .8f).roundToInt()); val clave = "$id $px $surcos"
        var u = m[clave]
        // (otra vez si su foto llega después, llega más grande o cambia; si solo se ha soltado de la memoria, vale la que hay hecha)
        val f = foto(id); if (u == null || (f != null && f !== u.de.get())) { u = haz(id, px, tope, surcos); m[clave] = u; if (m.size > 5) m.remove(m.keys.first()) }
        mt.setScale(2 * r / u.px, 2 * r / u.px); mt.postTranslate(-r, -r); u.sh.setLocalMatrix(mt)
        return u.sh
    }
    private fun foto(id: String): Bitmap? = if (id.isEmpty()) null else (UiState.covers["$id|L"] ?: UiState.covers[id])?.asAndroidBitmap()
    private fun haz(id: String, px: Int, tope: Float, surcos: Boolean): Una {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val t = if (id.isEmpty()) null else Lib.byId(id); val f = foto(id); val x = px.toFloat()
        if (f != null) {
            val s = min(f.width, f.height); val l = (f.width - s) / 2; val a = (f.height - s) / 2
            // (en dos pasos si hay que encogerla mucho: que no quede con dientes)
            val g = if (s > px * 2) Bitmap.createScaledBitmap(f, f.width * px * 3 / 2 / s, f.height * px * 3 / 2 / s, true) else f
            if (g === f) c.drawBitmap(f, android.graphics.Rect(l, a, l + s, a + s), RectF(0f, 0f, x, x), p) else { val q = min(g.width, g.height); val gl = (g.width - q) / 2; val ga = (g.height - q) / 2; c.drawBitmap(g, android.graphics.Rect(gl, ga, gl + q, ga + q), RectF(0f, 0f, x, x), p) }
        } else {
            sinPortada(c, x, t, c1, c2, tf)
        }
        if (surcos) {
            val k = px / (2 * tope); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = max(1f, d * k); p.color = 0x33000000
            var q = 6 * d * k; while (q < x / 2) { c.drawCircle(x / 2, x / 2, q, p); q += 4 * d * k }
            p.style = android.graphics.Paint.Style.FILL; p.color = 0x88FFFFFF.toInt(); c.drawCircle(x / 2, x / 2, x / 2 * .044f, p); p.color = 0xFF06050B.toInt(); c.drawCircle(x / 2, x / 2, x / 2 * .032f, p)
        }
        return Una(BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP), px, java.lang.ref.WeakReference(f))
    }
}

// ================================================================ lo que se mueve
private const val N = 72
/** A qué parte de lo que suena mira cada barra: los graves delante, los agudos detrás (y a los dos lados igual). */
private val BANDA = IntArray(37) { floor((it / 36.0).pow(1.6) * 170).toInt() + 1 }

/** Lo que el plato recuerda de un fotograma a otro. */
private class PlatoMem {
    val v = FloatArray(N); var ant = 0L; var pos = 0f; var antK = 0f; var id = ""; var antId = ""; var cambio = 1f; var crece = 0f; var luz = 0f; var brillo = 0f
    val ondas = Array(4) { floatArrayOf(1f, 0f) }; var onda = 0
    val col = IntArray(N); var colDe = ""
    val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG); val malla = Malla(3072)
    var brillos: SweepGradient? = null; var brillosDe = 0; var blancos: SweepGradient? = null; var reflejo: RadialGradient? = null; var reflejoDe = ""; var halo: RadialGradient? = null; var haloDe = ""
    val ag = FloatArray(2); private val borde = android.graphics.Path()
    /** Un círculo del plato de radio [q], tal como se ve (tumbado y de lejos es una elipse). */
    fun corte(t: Tumbado, q: Float): android.graphics.Path { val a = max(.5f, q); val e = a * (t.w(a) - 1f) / t.w(a); val an = a / sqrt(max(.05f, 1f - (e / a) * (e / a))); borde.rewind(); borde.addOval(t.cx - an, t.y(-a), t.cx + an, t.y(a), android.graphics.Path.Direction.CW); return borde }

    /** Un paso: cuánto gira, qué canción se ve en la etiqueta, por dónde va y cómo están las barras. */
    fun paso(n: Long, dt: Float, modo: String, barras: Boolean) {
        val ms = n / 1_000_000L; val suena = Bar.playing; val lv = Mov.nivel(); val up = SystemClock.uptimeMillis()
        if (Luces.on()) { Luces.step(ms, suena && Player.mode == 0); if (Luces.k > .97f && antK <= .97f) { ondas[onda][0] = 0f; ondas[onda][1] = 1f; onda = (onda + 1) % ondas.size }; antK = Luces.k }
        for (o in ondas) if (o[0] < 1f) { o[0] = min(1f, o[0] + dt / .85f); o[1] = 1f - o[0] }
        // el giro: con la ruleta, el de sus cuentas; si no, a su paso (y del final de la ruleta a su paso, sin tirón)
        if (Nova.spinning && Nova.giroT > 0L) { val t = (up - Nova.giroT) / 1000f; Plato.vel = Giro.velocidad(Nova.giroV, t); Plato.ang += Plato.vel * dt }
        else if (!Plato.manda && Estreno.obra != null) { val e = Estreno.obra!!; if (Estreno.id == "funda" && e.plato <= 0f) { Plato.ang = 0f; Plato.vel = 0f } else Plato.vel = Giro.SUENA * e.giro } else if (!Plato.manda) { val a = if (suena && lv > 0) Giro.SUENA else 0f; Plato.vel += (a - Plato.vel) * (1f - exp(-dt * (if (a == 0f) 2.2f else 3.2f))); if (abs(Plato.vel) < .4f && a == 0f) Plato.vel = 0f; Plato.ang += Plato.vel * dt }
        if (abs(Plato.ang) > 36000f) Plato.ang %= 360f
        // la etiqueta: la canción que suena o la que va pasando en la ruleta
        val ve = if (Nova.spinning) Nova.giroIds.getOrNull(Giro.cual(Nova.giroV, (up - Nova.giroT) / 1000f)) ?: "" else (Bar.track?.id ?: "")
        if (ve != id) { antId = id; id = ve; cambio = if (lv == 0 || Nova.spinning) 1f else 0f }
        if (cambio < 1f) cambio = min(1f, cambio + dt / .42f)
        val gr = if (modo == "portada") 1f else 0f; crece = acerca(crece, gr, dt / .6f, lv); luz = acerca(luz, if (Plato.luz(modo)) 1f else 0f, dt / .45f, lv)
        // por dónde va (de seguido: el reproductor lo dice a saltos)
        val p = Bar.pos.toFloat(); if (suena) pos += dt; val dif = p - pos; if (abs(dif) > 1.2f || !suena) pos = p else pos += dif * min(1f, dt * 2f)
        if (!barras) return
        val sp = if (suena && Player.mode == 0) { Espectro.use(); Espectro.now() } else null; val ts = ms.toDouble()
        for (i in 0 until N) {
            val j = if (i <= N / 2) i else N - i
            val x = if (sp != null && sp.size >= 256) (sp[BANDA[j]].toInt() and 255) / 255f
                else if (suena) (.22 + .2 * sin(ts / 260 + i * .55) * sin(ts / 410 + i * .21) + .08 * sin(ts / 90 + i)).toFloat().coerceAtLeast(0f) + .3f * Luces.k * abs(sin(i * 1.7f))
                else (.05 + .03 * sin(ts / 900 + i * .4)).toFloat()
            v[i] += (x - v[i]) * (1f - exp(-dt * (if (x > v[i]) 38f else 11f)))
        }
    }
    private fun acerca(x: Float, a: Float, paso: Float, lv: Int): Float = if (lv == 0) a else if (x < a) min(a, x + paso) else max(a, x - paso)
    /** En pausa y con todo quieto: solo respiran las barras, muy despacio. */
    fun respira(): Boolean = !Bar.playing && !Estreno.viva && Mov.nivel() > 0 && !vivo()
    /** Si hay algo moviéndose además de la música. */
    fun vivo(): Boolean = Plato.manda || Nova.spinning || Plato.vel != 0f || cambio < 1f || ondas.any { it[0] < 1f } || (crece > 0f && crece < 1f) || (luz > 0f && luz < 1f)
}
private fun curva(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/**
 * La escena entera: el plato y Nova encima. [ancho] y [alto0]: lo que mide (dp) con todo en su sitio; [alto]: lo que mide ahora
 * (al escribir se encoge: se escala, no se vuelve a pintar); [baja]: cuánto se ha bajado la pantalla (de 0 a 1); [entra]: la
 * caída del plato al abrir la app (de 0 a 1).
 */
@Composable
internal fun Tocadiscos(sk: Skin, ancho: Float, alto0: Float, limpia: Boolean, modifier: Modifier = Modifier, alto: () -> Float = { alto0 }, baja: () -> Float = { 0f }, visible: () -> Boolean = { true }, onElige: () -> Unit = {}) {
    val d = LocalDensity.current.density; val ctx = LocalContext.current; val p = sk.pal
    val lado = if (limpia) min(1.24f * ancho, 1.62f * alto0) else min(.96f * ancho, 1.62f * alto0)   // el plato
    val nova = if (limpia) min(1.2f * alto0, 1.12f * ancho) else 1.5f * alto0; val novaAbajo = (if (limpia) -.035f else -.12f) * alto0
    val r = lado / 2 * d; val cy = (alto0 - alto0 * .335f) * d; val w = (ancho * d).roundToInt()
    val modo = Plato.modo(); val esLuz = Plato.luz(modo); val ve by rememberUpdatedState(visible); val elige by rememberUpdatedState(onElige)
    val mem = remember { PlatoMem() }; val cuadro = Plato.cuadro
    val tf = remember { try { ResourcesCompat.getFont(ctx, R.font.unbounded_900) } catch (t: Throwable) { null } }
    val fijo = remember(w, r, claro, limpia) { PlatoFijo.de(w, r, d, false, claro, !limpia) }
    val fijoLuz = remember(w, r, claro, limpia, esLuz) { if (esLuz || mem.luz > 0f) PlatoFijo.de(w, r, d, true, claro, !limpia) else null }
    val et = remember(d, if (Bar.track == null) p.accent else null) { Etiquetas(d, tf, p.accent.toArgb(), p.accent2.toArgb()) }
    val tum = remember(w, cy, d) { Tumbado(w / 2f, cy, d) }; val mat = remember(tum) { tum.matriz() }
    // (al abrir Órbita con «Funda», el disco que sale de ella es este: con su etiqueta o, si va entera, con la portada)
    if (Estreno.esperando) SideEffect {
        Estreno.etiqueta = { c, q ->
            val x = if (modo == "portada") q / .46f else q; val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG); pt.shader = et.de(Bar.track?.id ?: "", x, x, x > q); c.drawCircle(0f, 0f, x, pt)
            if (x > q) { pt.shader = barrido(0x57FFFFFF, 0xFFFFFF, 24f, 52f); c.drawCircle(0f, 0f, x, pt) }
        }
    }
    val cs = rememberCoroutineScope(); val aprieta = remember { Animatable(0f) }; val bota = remember { Animatable(0f) }
    LaunchedEffect(Plato.botaAt.longValue) { if (SystemClock.uptimeMillis() - Plato.botaAt.longValue < 400 && Mov.nivel() > 0) { bota.snapTo(1f); bota.animateTo(0f, spring(dampingRatio = .42f, stiffness = 520f)) } }
    // las portadas: la de lo que suena, grande; las de la ruleta, pequeñas
    val id = Bar.track?.id ?: ""; val girando = Nova.spinning
    LaunchedEffect(id) { if (id.isNotEmpty() && Lib.byId(id)?.let { Lib.coverFile(it) } != null) needArt(id, 200, d) }
    LaunchedEffect(girando) { if (girando) for (x in Nova.giroIds.distinct()) if (Lib.byId(x)?.let { Lib.coverFile(it) } != null) needArt(x, 60, d) }
    LaunchedEffect(modo, limpia) {
        while (true) {
            if (Tapa.on || !Nativo.awake || !ve()) { mem.ant = 0L; reposa(260); continue }
            withFrameNanos { n ->
                // (como mucho unas 72 por segundo: en un móvil de 144 no se nota la diferencia y gasta la mitad. En pausa, con las barras
                //  respirando nada más, al paso lento de la aurora: las dos se pintan a la vez, unas 12 por segundo)
                if (mem.ant == 0L || (if (mem.respira()) Cuadros.lento(n) else Cuadros.toca(n))) { val dt = if (mem.ant == 0L) .016f else min(.05f, (n - mem.ant) / 1e9f); mem.ant = n; mem.paso(n, dt, modo, !limpia); cuadro.longValue = n }
            }
            if (Estreno.viva) continue; if (Mov.nivel() == 0) delay(450) else if (mem.respira()) delay(66)
        }
    }
    val abre = { if (Player.has()) Ventanas.open("np") else Nova.spinRoulette() }
    Box(modifier.fillMaxWidth().layout { m, c ->
            val h = (alto() * d).roundToInt(); val q = m.measure(c.copy(minHeight = 0, maxHeight = (alto0 * d).roundToInt()))
            layout(c.maxWidth, h) { q.placeWithLayer((c.maxWidth - q.width) / 2, h - q.height) { val k = alto() / alto0 * (1f - baja() * .16f); scaleX = k; scaleY = k; transformOrigin = TransformOrigin(.5f, 1f); translationY = baja() * 22 * d } }
        }) {
        Box(Modifier.requiredSize(ancho.dp, alto0.dp).spot("escena").onGloballyPositioned { c -> val o = c.positionInWindow(); Plato.sitio = floatArrayOf(o.x + w / 2f, o.y + cy, .82f * r); Estreno.sitioPlato((o.x + w / 2f) / d, (o.y + cy) / d, lado, o.y / d + alto0 - novaAbajo - nova / 2, nova, alto0) }
            .semantics {
                contentDescription = "Nova, sobre su tocadiscos"; onClick("Abrir el reproductor") { abre(); true }
                customActions = listOf(CustomAccessibilityAction("Girar la ruleta") { Nova.spinRoulette(); true }, CustomAccessibilityAction("Elegir qué hay debajo de Nova") { elige(); true })
            }
            .pointerInput(ancho, alto0, limpia) {
                gestos(r * .82f, w / 2f, (alto0 - novaAbajo - nova / 2) * d, nova * d / (2 * Mascota.CAMPO), { si -> cs.launch { if (si) aprieta.animateTo(1f, tween(330, easing = CURVA)) else aprieta.animateTo(0f, spring(dampingRatio = .55f, stiffness = 420f)) } }, { elige() }, abre)
            }) {
            // el plato
            // (con sitio de sobra alrededor: medio transparente, lo que se saliera de su recuadro se vería cortado)
            val lados = (28 * d).roundToInt(); val bajo = (90 * d).roundToInt()
            Spacer(Modifier.layout { m, c -> val q = m.measure(Constraints.fixed(c.maxWidth + 2 * lados, c.maxHeight + bajo)); layout(c.maxWidth, c.maxHeight) { q.place(-lados, 0) } }.graphicsLayer {
                val k = 1f - .07f * aprieta.value; scaleX = k; scaleY = k; val e = if (Estreno.viva) { Estreno.tic.longValue; Estreno.obra } else null
                alpha = e?.plato?.coerceIn(0f, 1f) ?: 1f; translationY = 5 * d * bota.value + (e?.platoY ?: 0f) * d; transformOrigin = TransformOrigin(.5f, .665f * (size.height - bajo) / size.height); clip = false
            }.drawBehind { cuadro.longValue; if (Estreno.viva) Estreno.tic.longValue; translate(lados.toFloat(), 0f) { plato(mem, tum, mat, fijo, fijoLuz, et, r, d, p, limpia, Estreno.obra) } })
            // y lo que cambia con el modo de luz, tumbado en el plato
            if (esLuz) AstroCapa(modo, sk, ancho, alto0, lado, Modifier.graphicsLayer { val k = 1f - .07f * aprieta.value; scaleX = k; scaleY = k; if (Estreno.viva) { Estreno.tic.longValue; Estreno.obra?.let { alpha = if (it.corte >= 0f || it.hueco > 0f) 0f else it.plato.coerceIn(0f, 1f); translationY = it.platoY * d } } }, visible)
            // (lo que la animación al abrir pinta encima del plato)
            if (Estreno.viva) { val yo = remember { FloatArray(2) }; Spacer(Modifier.fillMaxSize().onGloballyPositioned { c -> val o = c.positionInWindow(); yo[0] = o.x; yo[1] = o.y }.drawBehind { Estreno.tic.longValue; drawIntoCanvas { Estreno.pintaMedio(it.nativeCanvas, yo[0], yo[1]) } }) }
            // Nova
            val cuerpo = Modifier.graphicsLayer {
                val k = 1f - .03f * aprieta.value; scaleX = k; scaleY = k
                // (al abrir Órbita, donde diga la entrada; nunca del todo transparente: si no se la dibuja, no llega su primer dibujo)
                if (Estreno.viva) { Estreno.tic.longValue; Estreno.obra?.nova?.let { alpha = it.alfa.coerceIn(.01f, 1f); translationX = it.dx * d; translationY = it.dy * d; scaleX = k * it.sx; scaleY = k * it.sy; rotationZ = it.giro } }
            }
            if (Mascota.on()) NovaMascota(nova.dp, Modifier.sobresale(nova, nova, novaAbajo).then(cuerpo), estreno = true, activa = { !Tapa.on && visible() })
            else Box(Modifier.sobresale(alto0 * .62f, alto0 * .62f, alto0 * .36f).then(cuerpo), contentAlignment = Alignment.Center) { BigAvatar(sk, alto0 * .5f) }
        }
    }
}

/** Algo de [an] por [al] (dp) centrado en la escena, con su borde de abajo a [abajo] del suyo; puede salirse por arriba y por los lados. */
internal fun Modifier.sobresale(an: Float, al: Float, abajo: Float): Modifier = layout { m, c ->
    val q = m.measure(Constraints.fixed((an * density).roundToInt(), (al * density).roundToInt()))
    layout(c.maxWidth, c.maxHeight) { q.place((c.maxWidth - q.width) / 2, c.maxHeight - q.height - (abajo * density).roundToInt()) }
}

private fun DrawScope.plato(m: PlatoMem, tum: Tumbado, mat: Matrix, fijo: PlatoFijo.Hecho, fijoLuz: PlatoFijo.Hecho?, et: Etiquetas, r: Float, d: Float, p: Pal, limpia: Boolean, ob: Obertura? = null) = drawIntoCanvas { lienzo ->
    val c = lienzo.nativeCanvas; val pt = m.pt; val v = .82f * r; val luces = Luces.on() && Bar.playing
    val a1 = p.accent.toArgb(); val rgb = a1 and 0xFFFFFF
    // (al abrir Órbita, el plato sale recortado: un círculo que crece o un hueco que se cierra; las barras, no)
    val corta = ob != null && (ob.corte >= 0f || ob.hueco > 0f)
    if (corta) { c.save(); if (ob!!.corte >= 0f) c.clipPath(m.corte(tum, ob.corte * d)); if (ob.hueco > 0f) @Suppress("DEPRECATION") c.clipPath(m.corte(tum, ob.hueco * d), android.graphics.Region.Op.DIFFERENCE) }
    // 1 · detrás del plato, su luz (late con la música) y las ondas del bombo, que se abren por el suelo
    val hc = "$a1 ${p.light} ${r.toInt()}"; if (m.haloDe != hc) { m.haloDe = hc; m.halo = RadialGradient(0f, 0f, 1.34f * r, intArrayOf(rgb, rgb, 0xFF000000.toInt() or rgb, rgb), floatArrayOf(0f, .5f, .62f, 1f), Shader.TileMode.CLAMP) }
    c.save(); c.concat(mat)
    val fuerza = (if (p.light) .7f else 1f) * (if (luces) .13f + .2f * Luces.slow + .3f * Luces.k else .11f)
    pt.shader = m.halo; pt.alpha = (255 * fuerza.coerceIn(0f, .6f)).roundToInt(); c.drawCircle(0f, 0f, 1.34f * r, pt); pt.shader = null; pt.alpha = 255
    c.restore(); val g = m.malla; g.vacia()
    if (luces) { for (o in m.ondas) if (o[0] < 1f) { val col = ((130 * o[1] * o[1]).roundToInt() shl 24) or rgb; g.aro(tum, r * (.98f + .5f * curvaSale(o[0])), (2.6f - 1.4f * o[0]) * d, 0f, VUELTA, col, col) }; c.malla(g); g.vacia() }
    // 2 · el plato quieto (y, si toca, su versión oscura para los de luz)
    c.drawBitmap(fijo.bmp, -fijo.sale, tum.cy - fijo.sube, null)
    if (fijoLuz != null && m.luz > 0f) { pt.alpha = (255 * m.luz).roundToInt(); c.drawBitmap(fijoLuz.bmp, -fijoLuz.sale, tum.cy - fijoLuz.sube, pt); pt.alpha = 255 }
    // 3 · lo que gira: los dos brillos y la etiqueta (o la portada, de disco entero)
    c.save(); c.concat(mat); c.rotate(Plato.ang)
    if (m.luz < 1f) {
        val ver = 1f - m.luz
        if (m.brillosDe != a1) { m.brillosDe = a1; m.brillos = barrido((87 shl 24) or rgb, rgb, 22f, 44f) }
        pt.shader = m.brillos; pt.alpha = (255 * ver).roundToInt(); c.drawCircle(0f, 0f, v, pt)
        val g = curva(m.crece); val chica = .46f * v; val re = chica + (v - chica) * g; val surcos = m.crece > 0f; val tope = if (surcos) v else chica
        if (g < 1f) { pt.shader = null; pt.color = ((136 * ver).roundToInt() shl 24); c.drawCircle(0f, 0f, re + 3 * d * (1 - g), pt); pt.color = -1; pt.alpha = (255 * ver).roundToInt() }
        // (al cambiar de canción, la nueva se abre desde el centro sobre la de antes)
        if (m.cambio < 1f) { pt.shader = et.de(m.antId, re, tope, surcos); c.drawCircle(0f, 0f, re, pt) }
        val ab = curvaSale(m.cambio); pt.shader = et.de(m.id, re, tope, surcos); if (ab > .001f) c.drawCircle(0f, 0f, re * ab, pt)
        if (m.crece > 0f) { val b = m.blancos ?: barrido(0x57FFFFFF, 0xFFFFFF, 24f, 52f).also { m.blancos = it }; pt.shader = b; pt.alpha = (255 * m.crece * ver).roundToInt(); c.drawCircle(0f, 0f, re, pt) }
        pt.shader = null; pt.alpha = 255
    }
    c.restore()
    c.save(); c.concat(mat)
    // 4 · la luz de Nova en el disco (del color de su cuerpo)
    val (n1, n2) = Mascota.reflejo(a1, p.accent2.toArgb()); val rn = (if (limpia) .72f else .6f) * r; val rc = "$n1 $n2 ${rn.toInt()}"
    if (m.reflejoDe != rc) { m.reflejoDe = rc; val x = n1 and 0xFFFFFF; val y = n2 and 0xFFFFFF; m.reflejo = RadialGradient(0f, 0f, rn * 1.4142f, intArrayOf((191 shl 24) or x, (77 shl 24) or y, y), floatArrayOf(0f, .38f, .68f), Shader.TileMode.CLAMP) }
    pt.shader = m.reflejo; pt.alpha = (255 * (1f - .45f * m.luz)).roundToInt(); c.drawCircle(0f, 0f, rn, pt); pt.shader = null; pt.alpha = 255
    c.restore()
    // 5 · por dónde va la canción (el aro y las barras, de triángulos: inclinados y como trazos, los dibujaba el procesador uno a uno)
    val dur = Bar.dur.toFloat(); val por = if (dur > 0f && Bar.track != null) (m.pos / dur).coerceIn(0f, 1f) else 0f
    if (limpia) {
        val q = .872f * r; val de = VUELTA * 162.8f / 360; val a = de - VUELTA * 145.6f / 360 * por; if (por > 0f) { g.aro(tum, q, .021f * r, a, de, p.accent2.toArgb(), a1); c.malla(g); g.vacia() }
        if (Bar.track != null) { c.save(); c.concat(mat); pt.color = if (p.light) a1 else -1; c.drawCircle(cos(a) * q, sin(a) * q, .027f * r, pt); pt.color = -1; c.restore() }
    } else if (por > 0f) g.aro(tum, .848f * r, .025f * r, VUELTA / 4, VUELTA / 4 + VUELTA * por, a1, a1)
    if (corta) { c.malla(g); g.vacia(); c.restore() }
    // 6 · las barras de la música (rectas y sin inclinar el lienzo: cada una con el grosor con el que se vería)
    if (!limpia) {
        val cc = "${p.h} ${p.d2} $a1"
        if (m.colDe != cc) { m.colDe = cc; for (i in 0 until N) { val j = (if (i <= N / 2) i else N - i) / 36f; m.col[i] = androidx.compose.ui.graphics.lerp(p.accent, p.accent2, j).toArgb() and 0xFFFFFF } }
        val gira = (Plato.ang * .0009f); val g0 = gira - floor(gira / 6.2832f) * 6.2832f
        for (i in 0 until N) {
            val a = i * (6.2832f / N) + PI.toFloat() / 2 + g0 % (6.2832f / N); var se = 1f; var mas = 0f; if (ob != null) { ob.aguja(a, m.ag); se = m.ag[0]; mas = m.ag[1]; if (se <= .004f) continue }
            val x = cos(a); val y = sin(a); val z = (m.v[i] + mas).coerceIn(0f, 4f)
            val r1 = .885f * r; val r2 = r1 + r * (.018f + .15f * z); val ym = (r1 + r2) / 2 * y; val xm = (r1 + r2) / 2 * x; val w = tum.w(ym); val k = w * w * SEN / (1100f * d)
            val px = -y * w + xm * k * x; val py = COS * (x * w + ym * k * x); val qx = x * w + xm * k * y; val qy = COS * (y * w + ym * k * y)
            g.raya(tum.x(r1 * x, r1 * y), tum.y(r1 * y), tum.x(r2 * x, r2 * y), tum.y(r2 * y), .017f * r * abs(px * qy - py * qx) / max(.01f, sqrt(qx * qx + qy * qy)), ((255 * se * (.3f + .9f * z).coerceAtMost(1f)).roundToInt() shl 24) or m.col[i])
        }
        c.malla(g)
    }
}
private const val VUELTA = 6.2831855f
/** Un trozo del plato: un aro de radio [q] y [an] de ancho, de [a0] a [a1] (vueltas de reloj, en radianes), con las puntas redondas y de [izq] a la izquierda a [der] a la derecha. Entero, se cierra. */
private fun Malla.aro(t: Tumbado, q: Float, an: Float, a0: Float, a1: Float, izq: Int, der: Int) {
    val todo = a1 - a0 >= VUELTA - 1e-4f; val n = max(2, ceil((a1 - a0) / VUELTA * 128).toInt()); val m = an / 2; empieza()
    // (cada punto, por sus dos bordes: de lejos se ve más fino)
    fun pon(a: Float, m: Float) { val x = cos(a); val y = sin(a); val c = if (izq == der) izq else Malla.entre(izq, der, (x + 1) / 2); entre(t.x((q - m) * x, (q - m) * y), t.y((q - m) * y), t.x((q + m) * x, (q + m) * y), t.y((q + m) * y), c) }
    if (!todo) for (i in 4 downTo 1) pon(a0 - m / q * sin(i * VUELTA / 16), m * cos(i * VUELTA / 16))
    for (i in 0..(if (todo) n - 1 else n)) pon(a0 + (a1 - a0) * i / n, m)
    if (!todo) for (i in 1..4) pon(a1 + m / q * sin(i * VUELTA / 16), m * cos(i * VUELTA / 16))
    acaba(cierra = todo)
}
private fun curvaSale(x: Float): Float { val u = 1f - x.coerceIn(0f, 1f); return 1f - u * u * u }
/** Dos brillos enfrentados que dan la vuelta con el disco: suben hasta [a] grados y se apagan en [b]. */
private fun barrido(col: Int, nada: Int, a: Float, b: Float): SweepGradient = SweepGradient(0f, 0f, intArrayOf(nada, col, nada, nada, col, nada, nada), floatArrayOf(0f, a / 360, b / 360, .5f, .5f + a / 360, .5f + b / 360, 1f))
    .apply { setLocalMatrix(Matrix().apply { setRotate(-30f) }) }

// ================================================================ el dedo
/** [rv]: el radio del vinilo; [nx], [ny], [nr]: Nova y su radio (todo en píxeles de la escena). */
private suspend fun PointerInputScope.gestos(rv: Float, nx: Float, ny: Float, nr: Float, aprieta: (Boolean) -> Unit, elige: () -> Unit, abre: () -> Unit) = awaitEachGesture {
    val b = awaitFirstDown(requireUnconsumed = false); val t0 = b.uptimeMillis; val dedo = Giro.Dedo(); var x = b.position.x; var fase = 0; val margen = 9 * density
    dedo.apunta(t0, x)
    try {
        while (true) {
            // (dejar el dedo quieto: a las 150 milésimas el plato se hunde un poco y, a las 480, se elige)
            val falta = t0 + (if (fase == 0) 150 else 480) - SystemClock.uptimeMillis()
            val ev = if (Plato.manda || Nova.spinning) awaitPointerEvent() else withTimeoutOrNull(max(1L, falta)) { awaitPointerEvent() }
            if (ev == null) {
                if (fase == 0) { fase = 1; aprieta(true); continue }
                aprieta(false); Nativo.haptic(longArrayOf(0, 14)); elige()
                while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }
                return@awaitEachGesture
            }
            val c = ev.changes.firstOrNull { it.id == b.id } ?: break
            val dx = c.position.x - b.position.x; val dy = c.position.y - b.position.y
            if (!c.pressed) {
                if (fase == 1) aprieta(false)
                if (Plato.manda) {
                    Plato.manda = false; c.consume(); dedo.apunta(c.uptimeMillis, c.position.x)
                    val v = -dedo.impulso(c.uptimeMillis) / rv * 57.2958f; Plato.vel = v.coerceIn(-1500f, 1500f)
                    val l = Giro.lanza(v); if (l != 0f) Nova.spinRoulette(l)
                } else if (!c.isConsumed && hypot(dx, dy) < margen) {
                    c.consume(); val qx = (c.position.x - nx) / nr; val qy = (ny - c.position.y) / nr
                    if (hypot(qx, qy) < 1.25f) { Toque.tick(); Mascota.toque(qx, qy) } else if (qy < -.6f) { Toque.tick(); abre() }
                }
                return@awaitEachGesture
            }
            if (!Plato.manda) {
                if (c.isConsumed) break
                if (hypot(dx, dy) > margen) { if (fase == 1) { aprieta(false); fase = 0 }; if (abs(dy) >= abs(dx)) break; Plato.manda = true; Plato.vel = 0f; x = c.position.x }
            }
            if (Plato.manda) {
                c.consume(); val a = (c.position.x - x) / rv * 57.2958f; x = c.position.x; Plato.ang -= a; dedo.apunta(c.uptimeMillis, x)
                val mx = (x - nx) / nr; Mascota.pide { it.mira(mx, -.6f, .6f) }
            }
        }
        if (fase == 1) aprieta(false)
    } finally { if (Plato.manda) Plato.manda = false }
}
