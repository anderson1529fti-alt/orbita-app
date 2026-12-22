package __PACKAGE__

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.res.ResourcesCompat
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 6.1 · Los tiempos de la animación de entrada (para las pruebas y el diagnóstico): ms desde que se abrió la pantalla. */
object Intro {
    @Volatile var start = -1L
    @Volatile var leave = -1L
    @Volatile var gone = -1L
    @Volatile var fast = false
    @Volatile var frames = 0
    /** Cuándo empezó a arrancar Órbita debajo (uptime, ms; 0: aún no). */
    @Volatile var begun = 0L
    /** (cómo de fluida va) el hueco más largo entre dos fotogramas antes de irse, y los fotogramas del primer segundo */
    @Volatile var gap = 0L
    @Volatile var f1 = 0
    /** Cuándo la vio lista para irse (ms desde que se abrió la pantalla). */
    @Volatile var ready = -1L
    /** Cuándo se dibujó por primera vez la pantalla de debajo (uptime, ms; 0: aún no). */
    @Volatile var drawn = 0L
    /** 8.1 · La entrada está encima (lo de debajo que se mueve solo, como la cinta de titulares, espera). */
    @Volatile var up = false
    /** 8.1 · Cuándo terminó de entrar: el planeta, las letras y «Tu música · tu DJ» ya en su sitio (uptime, ms; 0: aún no). */
    @Volatile var calmAt = 0L
    /** 8.1 · Si esta vez Órbita ya estaba en marcha (al volver a abrirla desde su icono, con la música sonando o no). */
    @Volatile var warm = false
    /** 8.1 · Cómo se dibuja (para el diagnóstico): «cpu», su propio hilo, sin esperar a lo que dibuja Órbita debajo. */
    @Volatile var how = ""
    /**
     * 8.2 · En qué se le va el tiempo a cada fotograma mientras entra y se queda (hasta que se va), para el diagnóstico:
     * lo que tarda en llegarle su turno desde el aviso de la pantalla, lo que trabaja el procesador en su hilo, lo que
     * tarda en dibujar y lo que espera a la pantalla (al pedirle dónde dibujar y al entregárselo). Solo mide: no cambia nada.
     */
    class Coste {
        @Volatile var n = 0
        @Volatile var tarde = 0L; @Volatile var tardeMax = 0L
        @Volatile var cpu = 0L; @Volatile var cpuMax = 0L
        @Volatile var dibujo = 0L; @Volatile var dibujoMax = 0L
        @Volatile var pide = 0L; @Volatile var pideMax = 0L
        @Volatile var entrega = 0L; @Volatile var entregaMax = 0L
        fun json(): JSONObject {
            val k = max(1, n)
            fun ms(ns: Long) = Math.round(ns / 1e5) / 10.0
            return JSONObject().put("n", n).put("tarde", ms(tarde / k)).put("tardeMax", ms(tardeMax)).put("cpu", ms(cpu / k)).put("cpuMax", ms(cpuMax))
                .put("dibujo", ms(dibujo / k)).put("dibujoMax", ms(dibujoMax)).put("pide", ms(pide / k)).put("pideMax", ms(pideMax))
                .put("entrega", ms(entrega / k)).put("entregaMax", ms(entregaMax))
        }
    }
    @Volatile var coste = Coste()
    /** 8.1 final · (para las pruebas) lo que le cuesta al procesador dibujar la entrada sin pasar por la pantalla ([IntroView.banco]); null: aún no. */
    @Volatile var banco: JSONObject? = null
    /** 8.1 · Qué vez es (cada vez que sale, una más): lo que se programó para una vez anterior no toca esta. */
    @Volatile var gen = 0; private set
    private val waiting = ArrayList<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    /** 8.1 · Los tiempos de esta vez, desde cero: la entrada ya puede salir más de una vez en el mismo proceso. */
    fun reset(warm: Boolean) {
        start = -1; leave = -1; gone = -1; fast = false; frames = 0; begun = 0; gap = 0; f1 = 0; ready = -1; drawn = 0; coste = Coste()
        synchronized(waiting) { calmAt = 0; waiting.clear() }
        up = true; this.warm = warm; how = ""; gen++
    }

    /**
     * 8.1 · Lo pesado de montar la pantalla de Órbita (y su primer dibujo), cuando la entrada ya ha terminado de entrar:
     * así no le quita fluidez mientras crece el planeta y salen las letras (lo de leer tus canciones del móvil va a la vez,
     * en otro hilo). Sin la entrada encima, enseguida. Siempre en el hilo de la pantalla.
     */
    fun whenCalm(r: () -> Unit) {
        synchronized(waiting) { if (up && calmAt == 0L) { waiting.add(r); return } }
        main.post { r() }
    }
    /** Ya ha entrado (o se ha ido, o no ha podido salir): lo que esperaba, ya. */
    fun calm() {
        val l: List<() -> Unit>
        synchronized(waiting) { if (calmAt == 0L) calmAt = SystemClock.uptimeMillis(); l = ArrayList(waiting); waiting.clear() }
        for (r in l) main.post { r() }
    }
    /** Se ha ido. */
    fun down() { up = false; calm() }

    fun times(): JSONObject = JSONObject().put("start", start).put("leave", leave).put("gone", gone).put("fast", fast).put("frames", frames)
        .put("gap", gap).put("f1", f1).put("ready", ready).put("begun", if (begun > 0) begun - Anfitrion.t0 else -1)
        .put("drawn", if (drawn > 0) drawn - Anfitrion.t0 else -1).put("calm", if (calmAt > 0) calmAt - Anfitrion.t0 else -1)
        .put("warm", warm).put("how", how).put("grano", Base.noiseMs).put("nova", MascotaGL.nivel).put("coste", coste.json())
    internal fun now() = SystemClock.uptimeMillis() - Anfitrion.t0
}

/**
 * 6.1 · La animación de entrada de siempre (la de la web hasta la 5.3, igual: el planeta con su anillo, el brillo, los
 * pulsos y el satélite con su estela; «ÓRBITA» letra a letra y «Tu música · tu DJ»), dibujada por Android en una capa
 * propia que pinta su propio hilo, al ritmo de la pantalla: va fluida aunque Órbita esté arrancando a la vez (como iba la
 * de la web, que la movía la vista web por su cuenta). Las medidas, los colores, los tiempos y las curvas son los de su
 * CSS (1 px de la web = 1 dp; la letra, con el tamaño de texto del móvil, como hacía la vista web).
 * Avisa con su primer fotograma ya en pantalla (para que Órbita arranque debajo sin que se vea negro antes). Se va
 * cuando Órbita ya está lista (como pronto a los 1,6 s), al tocarla (rápido) o a los 8 s, y avisa al terminar.
 * Con las animaciones del móvil quitadas (o «Animaciones: ligeras»), como la web: todo quieto y se va enseguida.
 * 8.1 · La pinta el procesador, en su hilo, y solo la parte que se mueve: antes la pintaba la gráfica que comparte con
 * el resto de Órbita, y mientras Órbita dibujaba su primera pantalla debajo, la entrada esperaba y daba saltos (en el
 * emulador, 3 fotogramas en su primer segundo). Y avisa cuando ya ha entrado (a los 1,15 s): lo pesado de la pantalla de
 * debajo espera a ese momento ([Intro.whenCalm]).
 */
@SuppressLint("ViewConstructor")
internal class IntroView(ctx: Context, private val rm: Boolean, private val onUp: () -> Unit, private val onGone: () -> Unit) : SurfaceView(ctx), SurfaceHolder.Callback {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var th: HandlerThread? = null
    private var alive = false
    @Volatile private var sw = 0
    @Volatile private var sh = 0
    @Volatile private var leaveNs = -1L
    @Volatile private var fastOut = false
    @Volatile private var tapped = false
    private var t0 = -1L
    private var readyNs = -1L
    private var lastNs = 0L
    private var finished = false
    /** (8.1) el próximo fotograma, entero (al empezar o si cambia el tamaño); si no, solo [area], lo que se mueve */
    @Volatile private var full = true
    private val area = android.graphics.Rect()
    private var calmed = false
    /** (8.1) cuándo ha terminado de entrar: el planeta en su sitio (1,1 s), la última letra (1,2 s) y la frase (1,25 s), casi */
    private val CALM = 1.15f
    private val d = ctx.resources.displayMetrics.density
    private val fs = ctx.resources.configuration.fontScale
    private val unb: Typeface = try { ResourcesCompat.getFont(ctx, R.font.unbounded_900) } catch (t: Throwable) { null } ?: Typeface.DEFAULT_BOLD
    private val mono: Typeface = try { ResourcesCompat.getFont(ctx, R.font.plexmono_400) } catch (t: Throwable) { null } ?: Typeface.MONOSPACE

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = true
    }

    // ---------------------------------------------------------------- la capa y su hilo
    override fun surfaceCreated(h: SurfaceHolder) {
        synchronized(lock) { if (finished) return; alive = true }
        // (8.1 · con la prioridad de lo que se ve: Órbita arranca a la vez en los otros hilos)
        val t = HandlerThread("orbita-entrada", Process.THREAD_PRIORITY_URGENT_DISPLAY)
        t.start(); th = t
        Handler(t.looper).post { Choreographer.getInstance().postFrameCallback(frame) }
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) { sw = w; sh = hh; full = true }

    override fun surfaceDestroyed(h: SurfaceHolder) { stop() }

    /** Deja de dibujar (y suelta su hilo). */
    fun stop() {
        synchronized(lock) { alive = false }
        th?.quitSafely(); th = null
        Intro.calm()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (leaveNs >= 0) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) tapped = true
        return true
    }

    companion object {
        /**
         * 8.1 final · (para las pruebas) Lo que le cuesta al procesador dibujar la entrada, sin pasar por la pantalla: n
         * fotogramas de su primer segundo y medio en una imagen del tamaño de la pantalla (después del primero, solo lo que
         * se mueve, como la de verdad). En el emulador, pasar cada fotograma a la pantalla es muy lento —no tiene gráfica de
         * verdad— y no dice nada de un móvil; esto mide solo el dibujo. En otro hilo; lo deja en [Intro.banco].
         */
        fun banco(ctx: Context, n: Int) {
            Intro.banco = null
            val v = IntroView(ctx, false, {}, {})
            val w = ctx.resources.displayMetrics.widthPixels; val h = ctx.resources.displayMetrics.heightPixels
            Thread { Intro.banco = try { v.medir(w, h, max(3, n)) } catch (t: Throwable) { JSONObject().put("n", 0).put("err", t.toString()) } }.start()
        }
    }

    private fun medir(w: Int, h: Int, n: Int): JSONObject {
        val bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        sw = w; sh = h
        var cpu = 0L; var cpuMax = 0L; var pared = 0L
        for (i in 0 until n) {
            val t = 1.5f * i / (n - 1)
            val c0 = Debug.threadCpuTimeNanos(); val w0 = System.nanoTime()
            c.save()
            if (i > 0 && !area.isEmpty) c.clipRect(area)
            c.drawColor(0, PorterDuff.Mode.CLEAR); paint(c, t, -1f)
            c.restore()
            val c1 = Debug.threadCpuTimeNanos(); val w1 = System.nanoTime()
            if (i > 0) { cpu += c1 - c0; cpuMax = max(cpuMax, c1 - c0); pared += w1 - w0 }
        }
        bm.recycle()
        val k = n - 1
        fun ms(ns: Long) = Math.round(ns / 1e5) / 10.0
        return JSONObject().put("n", k).put("cpu", ms(cpu / k)).put("cpuMax", ms(cpuMax)).put("pared", ms(pared / k)).put("w", w).put("h", h)
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(ns: Long) {
            synchronized(lock) {
                if (!alive) return
                // (8.2 · para el diagnóstico: lo que ha tardado en llegarle su turno desde el aviso de la pantalla)
                val n0 = System.nanoTime(); val c0 = Debug.threadCpuTimeNanos()
                // (el reloj de la animación empieza cuando su primer fotograma ya está en pantalla: si la capa tarda en salir
                //  —la gráfica del móvil arrancando—, empieza desde el principio, sin saltarse nada)
                if (t0 < 0 && Intro.frames > 0) { t0 = ns; Intro.start = Intro.now() }
                val t = if (t0 < 0) 0f else (ns - t0) / 1e9f
                if (leaveNs < 0) {
                    if (t0 >= 0) { if (lastNs > 0) Intro.gap = max(Intro.gap, (ns - lastNs) / 1_000_000L); lastNs = ns }
                    if (tapped) leave(true, ns)
                    else {
                        // (como la de la web: cuando Órbita ya está lista y su primera pantalla ya se ha dibujado debajo —sin un
                        //  rato en negro al irse—, y un momento más; como pronto a los 1,6 s y como mucho a los 8)
                        if (Nativo.ready && Intro.drawn > 0 && t >= (if (rm) 0.45f else 1.6f) && readyNs < 0) { readyNs = ns; Intro.ready = Intro.now() }
                        if ((readyNs >= 0 && ns - readyNs >= 60_000_000L) || t >= 8f || Intro.now() >= 8500) leave(false, ns)
                    }
                }
                // (8.1 · ya ha entrado: lo pesado de la pantalla de debajo puede empezar)
                if (!calmed && t0 >= 0 && (rm || t >= CALM)) { calmed = true; Intro.calm() }
                val out = if (leaveNs < 0) -1f else (ns - leaveNs) / 1e9f
                if (out >= (if (fastOut) 0.28f else if (rm) 0.34f else 0.54f)) { finish(); return }
                // (quieta, sin animaciones: una vez pintada, nada que volver a pintar hasta que se va)
                val still = rm && out < 0f && Intro.frames > 0 && !full
                if (sw > 0 && sh > 0 && !still) {
                    // 8.1 · con el procesador (no con la gráfica que comparte con Órbita) y solo lo que se mueve: el fondo se
                    // queda como estaba. Entera al empezar, si cambia el tamaño y al irse (se desvanece todo)
                    val part = if (full || out >= 0f || Intro.frames == 0 || area.isEmpty) null else android.graphics.Rect(area)
                    val c: Canvas? = try { if (part != null) holder.lockCanvas(part) else holder.lockCanvas() } catch (e: Throwable) { full = true; null }
                    if (c != null) {
                        val n1 = System.nanoTime()
                        full = false
                        try { c.drawColor(0, PorterDuff.Mode.CLEAR); paint(c, t, out) } catch (ignored: Throwable) { }
                        val n2 = System.nanoTime()
                        try { holder.unlockCanvasAndPost(c) } catch (ignored: Throwable) { }
                        // (8.2 · solo mide, mientras entra y se queda: el turno, el procesador, el dibujo y las esperas a la pantalla)
                        if (t0 >= 0 && leaveNs < 0) {
                            val n3 = System.nanoTime(); val c1 = Debug.threadCpuTimeNanos(); val k = Intro.coste
                            k.n++
                            val late = max(0L, n0 - ns); k.tarde += late; k.tardeMax = max(k.tardeMax, late)
                            if (c0 >= 0 && c1 >= c0) { k.cpu += c1 - c0; k.cpuMax = max(k.cpuMax, c1 - c0) }
                            k.dibujo += n2 - n1; k.dibujoMax = max(k.dibujoMax, n2 - n1)
                            k.pide += n1 - n0; k.pideMax = max(k.pideMax, n1 - n0)
                            k.entrega += n3 - n2; k.entregaMax = max(k.entregaMax, n3 - n2)
                        }
                        // (con el primer fotograma ya en pantalla, Órbita empieza a arrancar debajo)
                        if (Intro.frames++ == 0) { Intro.how = "cpu"; main.post { try { onUp() } catch (ignored: Throwable) { } } }
                        if (t0 >= 0 && t < 1f) Intro.f1++
                    }
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun leave(fast: Boolean, ns: Long) {
        if (leaveNs >= 0) return
        fastOut = fast; leaveNs = ns
        Intro.leave = Intro.now(); Intro.fast = fast
        Intro.calm()
        main.post { isClickable = false }
    }

    private fun finish() {
        if (finished) return
        finished = true; alive = false
        Intro.gone = Intro.now()
        Intro.calm()
        main.post { try { onGone() } catch (ignored: Throwable) { } }
    }

    // ---------------------------------------------------------------- las curvas del CSS
    private class Bez(x1: Float, y1: Float, x2: Float, y2: Float) {
        private val cx = 3f * x1; private val bx = 3f * (x2 - x1) - cx; private val ax = 1f - cx - bx
        private val cy = 3f * y1; private val by = 3f * (y2 - y1) - cy; private val ay = 1f - cy - by
        private fun x(t: Float) = ((ax * t + bx) * t + cx) * t
        private fun y(t: Float) = ((ay * t + by) * t + cy) * t
        private fun dx(t: Float) = (3f * ax * t + 2f * bx) * t + cx
        fun at(p: Float): Float {
            if (p <= 0f) return 0f
            if (p >= 1f) return 1f
            var t = p
            for (i in 0 until 8) {
                val e = x(t) - p
                if (kotlin.math.abs(e) < 1e-5f) return y(t)
                val dd = dx(t)
                if (kotlin.math.abs(dd) < 1e-6f) break
                t -= e / dd
            }
            var lo = 0f; var hi = 1f; t = p
            for (i in 0 until 30) { val v = x(t); if (kotlin.math.abs(v - p) < 1e-5f) break; if (v < p) lo = t else hi = t; t = (lo + hi) / 2f }
            return y(t)
        }
    }
    private val bMark = Bez(.16f, 1f, .3f, 1f)          // imark, iup
    private val bOut = Bez(.45f, 0f, .7f, .25f)          // iout, izoom
    private val bPulse = Bez(.2f, .6f, .3f, 1f)          // ipulse
    private val bShine = Bez(.5f, 0f, .3f, 1f)           // ishine
    private val bEaseOut = Bez(0f, 0f, .58f, 1f)         // iglow, itag
    private val bEaseInOut = Bez(.42f, 0f, .58f, 1f)     // ibreathe
    private fun cl(x: Float) = min(1f, max(0f, x))

    /** La opacidad del satélite a lo largo de la vuelta (detrás del planeta casi no se ve): la tabla de «orbO». */
    private val orbO: FloatArray = FloatArray(49) { k ->
        when {
            k == 0 -> .99f
            k < 24 -> 1f
            else -> floatArrayOf(.99f, .98f, .96f, .93f, .88f, .81f, .71f, .60f, .47f, .34f, .22f, .15f, .12f, .15f, .22f, .34f, .47f, .60f, .71f, .81f, .88f, .93f, .96f, .98f, .99f)[k - 24]
        }
    }
    private fun orbOp(ph: Float): Float { val x = ph * 48f; val k = min(47, floor(x).toInt()); val f = x - k; return orbO[k] + (orbO[k + 1] - orbO[k]) * f }

    // ---------------------------------------------------------------- el dibujo
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pClear = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val pWord = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = unb }
    private val pTag = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = mono; letterSpacing = .3f; color = 0xFFACA2CB.toInt() }
    private val rect = RectF()
    private val clip = Path()
    private val word = arrayOf("Ó", "R", "B", "I", "T", "A")
    private val tag = "TU MÚSICA · TU DJ"
    private val ringCols = intArrayOf(0xFFFFD76B.toInt(), 0xFFFF5C8A.toInt(), 0xFFA98BFF.toInt())
    private val ringPos = floatArrayOf(0f, .5f, 1f)

    private fun a255(a: Float) = (cl(a) * 255f + .5f).toInt()
    private fun argb(a: Float, rgb: Int) = (a255(a) shl 24) or (rgb and 0xFFFFFF)

    private fun paint(c: Canvas, t: Float, out: Float) {
        val W = sw.toFloat(); val H = sh.toFloat()
        // la salida: se desvanece y lo de dentro crece un poco (rápida si se tocó; sin crecer con las animaciones quitadas)
        val oDur = if (fastOut) .24f else if (rm) .3f else .5f
        val qa = if (out < 0f) 0f else bOut.at(cl(out / oDur))
        val qz = if (out < 0f) 0f else if (rm) 1f else qa
        val ga = 1f - qa
        if (ga <= 0f) return
        c.drawColor(argb(ga, 0x06050B))

        // medidas (las del CSS: 1 px = 1 dp; la letra, con el tamaño de texto del móvil)
        val S = min(.46f * W, 200f * d)
        val wSize = min(50f * d, max(32f * d, .09f * W)) * fs
        val tSize = 12f * d * fs
        val tLine = tSize * 1.45f
        val gap = 18f * d
        pWord.textSize = wSize
        val adv = FloatArray(word.size) { pWord.measureText(word[it]) + .05f * wSize }
        val wordW = adv.sum()
        pTag.textSize = tSize
        val tagW = pTag.measureText(tag)
        val stageW = max(S, max(wordW, tagW))
        val wordMt = -.02f * stageW
        val totalH = S + gap + wSize + wordMt + gap + tLine
        val top = (H - totalH) / 2f
        val cx = W / 2f
        val markCy = top + S / 2f
        val wordTop = top + S + gap + wordMt
        val tagTop = wordTop + wSize + gap
        // (8.1) lo que se mueve, con margen: el resplandor más grande (0,83 de la marca), los pulsos, el satélite, las letras
        // que suben a su sitio y la frase; el próximo fotograma pinta solo esto
        run {
            val pad = 6f * d
            val half = max(.95f * S, max(wordW, tagW) / 2f + .25f * wSize)
            area.set(max(0f, cx - half - pad).toInt(), max(0f, markCy - .98f * S - pad).toInt(),
                min(W, cx + half + pad + 1f).toInt(), min(H, max(markCy + .95f * S, tagTop + 1.7f * tLine) + pad + 1f).toInt())
        }

        c.save()
        val z = 1f + .12f * qz
        c.scale(z, z, cx, top + totalH / 2f)

        // ---- la marca: entra desde abajo, pequeña, y se queda algo por encima
        val tm = if (rm) 10f else t
        val pm = cl(tm / 1.1f)
        val em = bMark.at(pm)
        val ty = (.04f - .12f * em) * S
        val sc = .62f + .24f * em
        val mo = (if (pm < .45f) bMark.at(pm / .45f) else 1f) * ga
        val k = S / 512f
        c.save()
        c.translate(cx, markCy + ty)
        c.scale(sc, sc)
        if (mo > 0f) {
            // el resplandor: aparece y luego respira
            var gOp: Float; var gS: Float
            if (rm) { gOp = .6f; gS = 1.05f }
            else if (tm < .9f) {
                val ph = tm / .9f
                if (ph < .5f) { val e = bEaseOut.at(ph / .5f); gOp = e; gS = .6f + .4f * e }
                else { val e = bEaseOut.at((ph - .5f) / .5f); gOp = 1f - .4f * e; gS = 1f + .05f * e }
            } else {
                val tt = tm - .9f
                val n = floor(tt / 2.4f).toInt()
                var f = (tt - n * 2.4f) / 2.4f
                if (n % 2 == 1) f = 1f - f
                val e = bEaseInOut.at(f)
                gOp = .6f + .3f * e; gS = 1.05f + .08f * e
            }
            val gr = .85f * S * gS
            pFill.shader = RadialGradient(0f, 0f, gr, intArrayOf(argb(.34f, 0xFF4D8D), argb(.12f, 0x7A4DFF), 0x007A4DFF), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            pFill.alpha = a255(mo * gOp)
            c.drawCircle(0f, 0f, gr, pFill)
            pFill.shader = null; pFill.alpha = 255

            // los tres pulsos
            if (!rm) {
                val pc = intArrayOf(0xFF5C8A, 0xFFB35C, 0xA98BFF)
                for (i in 0 until 3) {
                    val tt = tm - .7f * i
                    if (tt < 0f) continue
                    val e = bPulse.at((tt % 2.1f) / 2.1f)
                    val op = .7f * (1f - e)
                    val s = .75f + 1.45f * e
                    pStroke.shader = null
                    pStroke.strokeWidth = 2f * d * s
                    pStroke.color = argb(op * mo, pc[i])
                    c.drawCircle(0f, 0f, (.26f * S - d) * s, pStroke)
                }
            }

            // el anillo de detrás
            rect.set(-172f * k, -62f * k, 172f * k, 62f * k)
            c.save(); c.rotate(-24f)
            pStroke.shader = LinearGradient(-172f * k, 0f, 172f * k, 0f, ringCols, ringPos, Shader.TileMode.CLAMP)
            pStroke.strokeWidth = 22f * k; pStroke.alpha = a255(.6f * mo)
            c.drawOval(rect, pStroke)
            c.restore()

            // el planeta, con el hueco por donde pasa el anillo de delante
            val pr = 98f * k
            c.saveLayerAlpha(-pr - 2f, -pr - 2f, pr + 2f, pr + 2f, a255(mo))
            pFill.shader = LinearGradient(-68.6f * k, -88.2f * k, 68.6f * k, 88.2f * k, intArrayOf(0xFFFFB35C.toInt(), 0xFFFF4D8D.toInt(), 0xFF7A4DFF.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, pr, pFill)
            pFill.shader = RadialGradient(-39.2f * k, -49f * k, 117.6f * k, intArrayOf(argb(.45f, 0xFFFFFF), 0x00FFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, pr, pFill)
            pFill.shader = null
            c.save(); c.rotate(-24f); c.clipRect(-300f * k, 0f, 300f * k, 300f * k)
            pClear.strokeWidth = 46f * k
            c.drawOval(rect, pClear)
            c.restore()
            c.restore()

            // el brillo que cruza el planeta
            if (!rm && tm >= .3f) {
                val ph = ((tm - .3f) % 2.8f) / 2.8f
                val p = if (ph < .32f) bShine.at(ph / .32f) else 1f
                val D = .382f * S
                val sx = -.975f * D + p * 4.7f * .45f * D
                c.save()
                clip.reset(); clip.addCircle(0f, 0f, D / 2f, Path.Direction.CW)
                c.clipPath(clip)
                c.translate(sx, 0f); c.rotate(18f)
                pFill.shader = LinearGradient(-.225f * D, 0f, .225f * D, 0f, intArrayOf(0x00FFFFFF, argb(.42f, 0xFFFFFF), 0x00FFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
                pFill.alpha = a255(mo)
                c.drawRect(-.225f * D, -.8f * D, .225f * D, .8f * D, pFill)
                pFill.shader = null; pFill.alpha = 255
                c.restore()
            }

            // el anillo de delante
            c.save(); c.rotate(-24f); c.clipRect(-300f * k, 0f, 300f * k, 300f * k)
            pStroke.shader = LinearGradient(-172f * k, 0f, 172f * k, 0f, ringCols, ringPos, Shader.TileMode.CLAMP)
            pStroke.strokeWidth = 22f * k; pStroke.alpha = a255(mo)
            c.drawOval(rect, pStroke)
            pStroke.shader = null
            c.restore()

            // el satélite y su estela (detrás del planeta casi no se ve)
            c.save(); c.rotate(-24f)
            val em1 = min(.016f * W, 7f * d)
            val trail = arrayOf(floatArrayOf(.135f, .12f, .8f), floatArrayOf(.09f, .25f, .8f), floatArrayOf(.045f, .45f, .8f), floatArrayOf(0f, 1f, 1f))
            for ((i, tr) in trail.withIndex()) {
                var x = 0f; var y = 0f; var o = 1f
                if (!rm) {
                    val tt = max(0f, tm - tr[0])
                    val ph = (tt % 1.8f) / 1.8f
                    x = .3359f * S * cos(2f * PI.toFloat() * ph); y = .121f * S * sin(2f * PI.toFloat() * ph); o = orbOp(ph)
                }
                val r = .037f * S * tr[2]
                val a = tr[1] * o * mo
                if (i == 3) {
                    val R = r + 1.1f * em1
                    pFill.shader = RadialGradient(x, y, R, intArrayOf(argb(.9f, 0xFFFFFF), argb(.9f, 0xFFFFFF), 0x00FFFFFF), floatArrayOf(0f, r / R, 1f), Shader.TileMode.CLAMP)
                    pFill.alpha = a255(a)
                    c.drawCircle(x, y, R, pFill)
                    pFill.shader = null
                    pFill.color = argb(.16f * a, 0xFFFFFF)
                    c.drawCircle(x, y, r + .5f * em1, pFill)
                }
                pFill.color = argb(a, 0xFFFFFF)
                c.drawCircle(x, y, r, pFill)
            }
            pFill.alpha = 255
            c.restore()
        }
        c.restore()

        // ---- «ÓRBITA», letra a letra
        val fm = pWord.fontMetrics
        var x = cx - wordW / 2f
        for (i in word.indices) {
            val tt = if (rm) 10f else t - (.2f + .05f * i)
            if (tt > 0f) {
                val e = bMark.at(cl(tt / .75f))
                val bt = wordTop + .45f * wSize * (1f - e)
                pWord.shader = LinearGradient(0f, bt, 0f, bt + wSize, intArrayOf(Color.WHITE, Color.WHITE, 0xFFFFB35C.toInt(), 0xFFFF4D8D.toInt()), floatArrayOf(0f, .3f, .78f, 1f), Shader.TileMode.CLAMP)
                pWord.alpha = a255(e * ga)
                c.drawText(word[i], x, bt + (wSize - (fm.descent - fm.ascent)) / 2f - fm.ascent, pWord)
            }
            x += adv[i]
        }
        pWord.shader = null

        // ---- «Tu música · tu DJ»
        val tt = if (rm) 10f else t - .65f
        if (tt > 0f) {
            val e = bEaseOut.at(cl(tt / .6f))
            val tm2 = pTag.fontMetrics
            val bt = tagTop + .4f * tLine * (1f - e)
            pTag.alpha = a255(e * ga)
            c.drawText(tag, cx - tagW / 2f, bt + (tLine - (tm2.descent - tm2.ascent)) / 2f - tm2.ascent, pTag)
        }
        c.restore()
    }
}
