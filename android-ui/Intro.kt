package __PACKAGE__

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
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
import android.view.View
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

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
 * 9.0 · La capa con la que se abre Órbita: el principio de cada una de las ocho animaciones (la gota que tiembla antes de caer,
 * los ojos de Nova a oscuras, el planeta que gira…), que da vueltas mientras Órbita arranca. Encima de todo, en su propio hilo y
 * pintada por el procesador, solo lo que se mueve: va fluida aunque debajo se esté montando la primera pantalla (cuando la pintaba
 * la gráfica, que comparte con Órbita, daba saltos). El reloj, los sitios y los colores los comparte con [Estreno], que sigue la
 * animación sobre tu Inicio por donde va esta; entonces deja de verse.
 */
@SuppressLint("ViewConstructor")
internal class IntroView(ctx: Context, private val onUp: () -> Unit) : SurfaceView(ctx), SurfaceHolder.Callback, Capa {
    private val main = Handler(Looper.getMainLooper()); private val lock = Any(); private var th: HandlerThread? = null
    @Volatile private var alive = false; @Volatile private var fuera = false; @Volatile private var full = true
    private val d = ctx.resources.displayMetrics.density; private val o = Oberturas.de(Estreno.id) ?: EnGota(); private val quieta = Estreno.quieta
    // (solo de su hilo)
    private var p: Pinceles? = null; private var e: Escenografia? = null; private var ult = 0L; private var hecha = false; private var calmada = false; private var puesta = 0; private var lista = false
    private val ahora = RectF(); private val antes = RectF(); private val area = Rect()

    init {
        setZOrderOnTop(true); holder.setFormat(PixelFormat.TRANSLUCENT); holder.addCallback(this)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; isClickable = true
    }
    override fun surfaceCreated(h: SurfaceHolder) {
        synchronized(lock) { if (fuera) return; alive = true }
        // (con la prioridad de lo que se ve: Órbita arranca a la vez en los otros hilos)
        val t = HandlerThread("orbita-entrada", Process.THREAD_PRIORITY_URGENT_DISPLAY); t.start(); th = t; Handler(t.looper).post { Choreographer.getInstance().postFrameCallback(frame) }
    }
    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) { full = true }
    /** (si la pantalla se va a medias, se acaba: al volver, Órbita ya está) */
    override fun surfaceDestroyed(h: SurfaceHolder) { val corta = !fuera; stop(); if (corta) main.post { Estreno.acaba() } }
    /** Deja de dibujar (y suelta su hilo). */
    fun stop() { synchronized(lock) { alive = false }; th?.quitSafely(); th = null; Intro.calm() }
    override fun destapa() { fuera = true }
    override fun quita() { visibility = View.INVISIBLE }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean { if (ev.actionMasked == MotionEvent.ACTION_DOWN) Estreno.toque(); return true }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(ns: Long) {
            synchronized(lock) {
                if (!alive) return
                if (fuera) { // ya hay relevo: transparente, y se acabó
                    try { val c = holder.lockCanvas(); if (c != null) { c.drawColor(0, PorterDuff.Mode.CLEAR); holder.unlockCanvasAndPost(c) } } catch (ignored: Throwable) { }
                    Estreno.destapada = ns; return
                }
                // (el reloj empieza cuando su primer fotograma ya está en pantalla: si la capa tarda en salir, no se salta nada)
                if (Estreno.v0 == 0L && Intro.frames > 0) { Estreno.v0 = ns; Intro.start = Intro.now() }
                if (ult == 0L || ns < ult || ns - ult >= 11_000_000L) { cuadro(ns); if (ult != 0L && Estreno.v0 != 0L) Intro.gap = max(Intro.gap, (ns - ult) / 1_000_000L); ult = ns }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun prepara(): Escenografia = e ?: run {
        val tf = Estreno.letra(context); val g = Estreno.croquis(0f)
        if (quieta) { o.prepara(g); o.pon(1.43f, 1.6f) } else o.prepara(g)
        val q = Pinceles(d); q.g = g; q.col = Estreno.pintura(0f); q.conNova = Mascota.on(); p = q; Escenografia.de(o, q, tf).also { e = it }
    }
    /** Lo que hay que volver a pintar: donde se mueve algo ahora y donde se movía en el anterior. Nada: todo. */
    private fun parte(): Rect? {
        val q = e ?: return null; q.zona(ahora); val h = hecha; val x = RectF(ahora); if (h) x.union(antes); antes.set(ahora); hecha = true
        if (!h || full) return null
        area.set(floor(x.left * d).toInt() - 2, floor(x.top * d).toInt() - 2, ceil(x.right * d).toInt() + 2, ceil(x.bottom * d).toInt() + 2); return area
    }
    private fun pinta(c: Canvas) { val q = e ?: return; c.drawColor(Estreno.FONDO, PorterDuff.Mode.SRC); c.save(); c.scale(d, d); q.detras(c); q.medio(c); q.delante(c); c.restore() }
    private fun cuadro(ns: Long) {
        val k = Intro.coste; val n0 = System.nanoTime(); val c0 = Debug.threadCpuTimeNanos()
        val v = Estreno.segundos(ns); prepara(); val g = Estreno.croquis(v)
        if (g !== o.g) o.ajusta(g); p?.let { it.g = g; it.col = Estreno.pintura(v) }
        if (!quieta) o.pon(o.t0, v)
        // (quieta: una vez pintada, nada que volver a pintar)
        if (!(quieta && puesta > 0 && !full)) {
            val r = parte(); val c: Canvas? = try { if (r != null) holder.lockCanvas(r) else holder.lockCanvas() } catch (t: Throwable) { full = true; null }
            if (c != null) {
                full = false; val n1 = System.nanoTime(); try { pinta(c) } catch (ignored: Throwable) { }; val n2 = System.nanoTime(); try { holder.unlockCanvasAndPost(c) } catch (ignored: Throwable) { }
                puesta++
                if (Estreno.v0 != 0L) { // (para el diagnóstico: en qué se va el tiempo)
                    val n3 = System.nanoTime(); val c1 = Debug.threadCpuTimeNanos(); val late = max(0L, n0 - ns)
                    k.n++; k.tarde += late; k.tardeMax = max(k.tardeMax, late); if (c0 >= 0 && c1 >= c0) { k.cpu += c1 - c0; k.cpuMax = max(k.cpuMax, c1 - c0) }
                    k.dibujo += n2 - n1; k.dibujoMax = max(k.dibujoMax, n2 - n1); k.pide += n1 - n0; k.pideMax = max(k.pideMax, n1 - n0); k.entrega += n3 - n2; k.entregaMax = max(k.entregaMax, n3 - n2)
                }
                // (con el primero ya en pantalla, Órbita empieza a arrancar debajo)
                if (Intro.frames++ == 0) { Intro.how = "cpu"; main.post { try { onUp() } catch (ignored: Throwable) { } } }
                if (Estreno.v0 != 0L && v < 1f) Intro.f1++
            }
        }
        // (lo que se hace una vez, y la imagen de Nova dormida, después del primero: ni lo retrasa ni corta la animación, que aún no ha empezado)
        if (puesta == 1 && !lista) { lista = true; try { e?.prepara() } catch (ignored: Throwable) { }; if (o is EnAmanecer) dormida(context) }
        // (y lo pesado de montar la primera pantalla, un momento después: esto va por su cuenta)
        if (!calmada && Estreno.v0 != 0L && v >= .12f) { calmada = true; Intro.calm() }
    }

    companion object {
        private fun dormida(c: Context) { ponDormida(try { BitmapFactory.decodeResource(c.resources, R.drawable.nova_dormida, BitmapFactory.Options().apply { inScaled = false }) } catch (t: Throwable) { null }) }
        /**
         * (para las pruebas) Lo que le cuesta al procesador pintar el principio de cada una, sin pasar por la pantalla: [n]
         * fotogramas en una imagen del tamaño de la pantalla (después del primero, solo lo que se mueve, como la de verdad). En
         * otro hilo; lo deja en [Intro.banco]: la que más cuesta y, en «por», todas.
         */
        fun banco(ctx: Context, n: Int) {
            Intro.banco = null; val m = ctx.resources.displayMetrics; val w = m.widthPixels; val h = m.heightPixels
            Thread { Intro.banco = try { medir(ctx, w, h, m.density, max(3, n)) } catch (t: Throwable) { JSONObject().put("n", 0).put("err", t.toString()) } }.start()
        }
        private fun medir(ctx: Context, w: Int, h: Int, d: Float, n: Int): JSONObject {
            fun ms(ns: Long) = Math.round(ns / 1e5) / 10.0
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val por = JSONObject(); var peor = JSONObject(); val g = Croquis.de(w / d, h / d, 32f, false); val tf = Estreno.letra(ctx); val zona = RectF(); val ant = RectF()
            for (id in Oberturas.TODAS) {
                val o = Oberturas.de(id) ?: continue; o.prepara(g); val p = Pinceles(d); p.g = g; p.col = Pintura(0xFFFF9A3D.toInt(), 0xFFFF4D8D.toInt(), -1, 24f, -45f, id == "amanecer"); if (id == "amanecer") dormida(ctx); val e = Escenografia.de(o, p, tf); val c = Canvas(bm)
                var cpu = 0L; var mas = 0L; var pared = 0L; var px = 0.0
                for (i in 0 until n) {
                    o.pon(o.t0, i / 60f); e.zona(zona); val x = RectF(zona); if (i > 0) x.union(ant); ant.set(zona); val c0 = Debug.threadCpuTimeNanos(); val w0 = System.nanoTime()
                    c.save(); if (i > 0) c.clipRect(x.left * d - 2, x.top * d - 2, x.right * d + 2, x.bottom * d + 2); c.drawColor(Estreno.FONDO, PorterDuff.Mode.SRC); c.scale(d, d); e.detras(c); e.medio(c); e.delante(c); c.restore()
                    val c1 = Debug.threadCpuTimeNanos(); val w1 = System.nanoTime()
                    if (i == 0) e.prepara() else { cpu += c1 - c0; mas = max(mas, c1 - c0); pared += w1 - w0; px += x.width() * d * x.height() * d / 1e6 }
                }
                val k = n - 1; val r = JSONObject().put("n", k).put("cpu", ms(cpu / k)).put("cpuMax", ms(mas)).put("pared", ms(pared / k)).put("mp", Math.round(px / k * 100) / 100.0)
                por.put(id, r); if (peor.length() == 0 || r.optDouble("cpu") > peor.optDouble("cpu")) peor = JSONObject(r.toString()).put("cual", id)
            }
            bm.recycle(); ponDormida(null); return peor.put("w", w).put("h", h).put("por", por)
        }
    }
}
