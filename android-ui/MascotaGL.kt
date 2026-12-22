package __PACKAGE__

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * 8.4 beta 16 · Mascota Nova v9 en Android: el dibujo con la tarjeta gráfica del móvil (OpenGL ES 3.0). Una malla de
 * verdad en vez de «mirar» rayo a rayo en cada punto (lo de antes, lo que más gastaba de Inicio): más nítida, más fluida y
 * gastando mucho menos.
 */

/** [Gl] con OpenGL ES 3.0. Solo lo usa el hilo del dibujo. */
private class GlAndroid : Gl {
    private val i1 = IntArray(1)
    /** Lo que lleva cada lienzo fino (color y fondo), para soltarlo con él. */
    private val finos = HashMap<Int, IntArray>()
    private var fb: FloatBuffer = directo(Agua.N4 * Agua.PASO)
    private val cortaFino = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT); private val cortaLienzo = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0); private val cortaVentana = intArrayOf(GLES30.GL_COLOR)
    override val flota: Boolean = pruebaFlota()
    /** Hasta cuántas muestras por punto deja el móvil con ese tipo de lienzo. */
    private val muestras: Int = run { i1[0] = 0; GLES30.glGetInternalformativ(GLES30.GL_RENDERBUFFER, if (flota) GLES30.GL_RGBA16F else GLES30.GL_RGBA8, GLES30.GL_SAMPLES, 1, i1, 0); i1[0] }

    private fun directo(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    /** Si se puede dibujar en un lienzo de medio decimal (se prueba de verdad: hay móviles que lo dicen y no). */
    private fun pruebaFlota(): Boolean {
        val ex = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""; val v = IntArray(2); GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, v, 0); GLES30.glGetIntegerv(GLES30.GL_MINOR_VERSION, v, 1)
        if (v[0] * 10 + v[1] < 32 && "GL_EXT_color_buffer_half_float" !in ex && "GL_EXT_color_buffer_float" !in ex) return false
        val t = textura(8, 8, true, false); val l = lienzo(t); val ok = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        borraLienzo(l); borraTextura(t); while (GLES30.glGetError() != 0) { /* (si no le ha gustado, que no cuente) */ }
        return ok
    }

    override fun programa(vs: String, fs: String): Int {
        val p = GLES30.glCreateProgram()
        for (i in 0..1) {
            val o = GLES30.glCreateShader(if (i == 0) GLES30.GL_VERTEX_SHADER else GLES30.GL_FRAGMENT_SHADER); GLES30.glShaderSource(o, if (i == 0) vs else fs); GLES30.glCompileShader(o)
            GLES30.glGetShaderiv(o, GLES30.GL_COMPILE_STATUS, i1, 0); if (i1[0] == 0) throw IllegalStateException("dibujo: " + (GLES30.glGetShaderInfoLog(o) ?: "").trim().take(400))
            GLES30.glAttachShader(p, o); GLES30.glDeleteShader(o)
        }
        GLES30.glLinkProgram(p); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, i1, 0); if (i1[0] == 0) throw IllegalStateException("enlace: " + (GLES30.glGetProgramInfoLog(p) ?: "").trim().take(400))
        return p
    }
    override fun usa(p: Int) { GLES30.glUseProgram(p) }
    override fun loc(p: Int, n: String): Int = GLES30.glGetUniformLocation(p, n)
    override fun u4v(l: Int, v: FloatArray, n: Int) { if (l >= 0) GLES30.glUniform4fv(l, n, v, 0) }
    override fun u4(l: Int, a: Float, b: Float, c: Float, d: Float) { if (l >= 0) GLES30.glUniform4f(l, a, b, c, d) }
    override fun u1i(l: Int, v: Int) { if (l >= 0) GLES30.glUniform1i(l, v) }
    override fun vao(): Int { GLES30.glGenVertexArrays(1, i1, 0); return i1[0] }
    override fun usaVao(v: Int) { GLES30.glBindVertexArray(v) }
    override fun buffer(): Int { GLES30.glGenBuffers(1, i1, 0); return i1[0] }
    override fun datos(b: Int, d: FloatArray, n: Int, cambia: Boolean) {
        if (fb.capacity() < n) fb = directo(n); fb.clear(); fb.put(d, 0, n); fb.flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, n * 4, fb, if (cambia) GLES30.GL_STREAM_DRAW else GLES30.GL_STATIC_DRAW)
    }
    override fun indices(b: Int, d: ShortArray) {
        val s = ByteBuffer.allocateDirect(d.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); s.put(d); s.flip()
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, b); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, d.size * 2, s, GLES30.GL_STATIC_DRAW)
    }
    override fun atributo(b: Int, loc: Int, tam: Int, paso: Int, desde: Int, cada: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b); GLES30.glEnableVertexAttribArray(loc); GLES30.glVertexAttribPointer(loc, tam, GLES30.GL_FLOAT, false, paso, desde); GLES30.glVertexAttribDivisor(loc, cada)
    }
    override fun dibuja(n: Int, veces: Int) { if (veces == 1) GLES30.glDrawElements(GLES30.GL_TRIANGLES, n, GLES30.GL_UNSIGNED_SHORT, 0) else GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, n, GLES30.GL_UNSIGNED_SHORT, 0, veces) }
    override fun tira(n: Int, veces: Int) { if (veces == 1) GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, n) else GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, n, veces) }
    override fun textura(w: Int, h: Int, media: Boolean, repite: Boolean): Int {
        GLES30.glGenTextures(1, i1, 0); val t = i1[0]; val g = GLES30.GL_TEXTURE_2D; GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(g, t)
        GLES30.glTexStorage2D(g, if (repite) 32 - Integer.numberOfLeadingZeros(max(w, h)) else 1, if (media) GLES30.GL_RGBA16F else GLES30.GL_RGBA8, w, h)
        GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_MIN_FILTER, if (repite) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR); GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val m = if (repite) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE; GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_WRAP_S, m); GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_WRAP_T, m)
        return t
    }
    override fun lienzo(t: Int): Int {
        GLES30.glGenFramebuffers(1, i1, 0); val f = i1[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t, 0); return f
    }
    override fun lienzoFino(w: Int, h: Int, media: Boolean, muestras: Int): Int {
        val n = min(muestras, this.muestras); val r = IntArray(2); GLES30.glGenFramebuffers(1, i1, 0); val f = i1[0]; GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f); GLES30.glGenRenderbuffers(2, r, 0)
        for (i in 0..1) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, r[i])
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, n, if (i == 1) GLES30.GL_DEPTH_COMPONENT24 else if (media) GLES30.GL_RGBA16F else GLES30.GL_RGBA8, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, cortaFino[i], GLES30.GL_RENDERBUFFER, r[i])
        }
        finos[f] = r
        val e = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER); if (e != GLES30.GL_FRAMEBUFFER_COMPLETE) throw IllegalStateException("lienzo $e (${w}x$h, $n)")
        return f
    }
    override fun resuelve(de: Int, a: Int, w: Int, h: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, de); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, a)
        GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST); GLES30.glInvalidateFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 2, cortaFino, 0)
    }
    override fun en(l: Int, w: Int, h: Int, nuevo: Boolean) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, l); GLES30.glViewport(0, 0, w, h)
        if (nuevo) GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, if (l == 0) cortaVentana else cortaLienzo, 0)
    }
    override fun limpia() { GLES30.glDepthMask(true); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClearDepthf(1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT) }
    override fun modo(mezcla: Int, prueba: Boolean, escribe: Boolean, caras: Boolean) {
        if (caras) { GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glCullFace(GLES30.GL_BACK) } else GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (mezcla > 0) { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, if (mezcla == 1) GLES30.GL_ONE_MINUS_SRC_ALPHA else if (mezcla == 2) GLES30.GL_ONE_MINUS_SRC_COLOR else GLES30.GL_ONE) } else GLES30.glDisable(GLES30.GL_BLEND)
        if (prueba) { GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(if (mezcla == 2) GLES30.GL_GREATER else GLES30.GL_LEQUAL) } else GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(escribe)
    }
    override fun usaTextura(u: Int, t: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + u); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t) }
    override fun miniaturas(t: Int) { usaTextura(0, t); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D) }
    override fun numeros(w: Int, h: Int): Int {
        GLES30.glGenTextures(1, i1, 0); val t = i1[0]; val g = GLES30.GL_TEXTURE_2D; usaTextura(0, t); GLES30.glTexStorage2D(g, 1, GLES30.GL_RG16F, w, h)
        GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE); GLES30.glTexParameteri(g, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return t
    }
    override fun ponNumeros(t: Int, w: Int, h: Int, d: FloatArray) { val n = w * h * 2; fb.clear(); fb.put(d, 0, n); fb.flip(); usaTextura(0, t); GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, w, h, GLES30.GL_RG, GLES30.GL_FLOAT, fb) }
    override fun borraTextura(t: Int) { i1[0] = t; GLES30.glDeleteTextures(1, i1, 0) }
    override fun borraLienzo(l: Int) { finos.remove(l)?.let { GLES30.glDeleteRenderbuffers(2, it, 0) }; i1[0] = l; GLES30.glDeleteFramebuffers(1, i1, 0) }
}

/**
 * Donde se la ve: una vista transparente que se recorta y se mueve con lo de alrededor. No dibuja ella: lo hace
 * [MascotaGL], en su hilo (la pantalla no espera nunca a la mascota).
 */
internal class MascotaVista(ctx: Context) : TextureView(ctx), TextureView.SurfaceTextureListener {
    // (lo escribe la pantalla y lo lee el hilo del dibujo)
    @Volatile var st: SurfaceTexture? = null; private set
    @Volatile var an = 0; private set
    @Volatile var al = 0; private set
    /** Que se mueva (si algo la tapa, quieta y sin gastar), si está en la pantalla y si lo de detrás es claro. */
    @Volatile var activa = true; private set
    @Volatile var seVe = false; private set
    @Volatile var claro = false
    val lista: Boolean get() = st != null && activa && seVe
    /** Al llegar su primer dibujo (hasta entonces no hay nada que ver). */
    var alPrimero: (() -> Unit)? = null; private var hecho = false
    // (solo del hilo del dibujo)
    var sup: EGLSurface? = null; var supW = 0; var supH = 0; var lienzo: Lienzo? = null; var fallos = 0

    init { isOpaque = false; surfaceTextureListener = this }

    fun activa(x: Boolean) { if (x != activa) { activa = x; if (x) MascotaGL.despierta() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Mascota.entra(this) }
    override fun onDetachedFromWindow() { Mascota.sale(this); super.onDetachedFromWindow() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); seVe = isVisible; if (isVisible) MascotaGL.despierta() else MascotaGL.escondida() }
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { an = w; al = h; st = s; MascotaGL.entra(this) }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) { an = w; al = h; MascotaGL.despierta() }
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { st = null; hecho = false; MascotaGL.sale(this, s); return false }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) { if (!hecho) { hecho = true; alPrimero?.invoke() } }
}

/**
 * El dibujo de Nova: un hilo, un motor y una sola Nova para todos los sitios (la de Inicio y la del reproductor son la
 * misma: hacen lo mismo a la vez). Dibuja al ritmo de la pantalla (la mitad en las de 120 o 144) y, si el móvil no llega,
 * baja sola la resolución y los fotogramas; sin nadie que la mire, no hace nada.
 */
internal object MascotaGL {
    /** Falso si este móvil no puede con ella (entonces sale la sencilla, con formas). */
    var vale by mutableStateOf(true); private set
    // (para las pruebas y el diagnóstico)
    @Volatile var err = ""; private set
    @Volatile var fps = 0; private set
    @Volatile var carga = 0f; private set
    @Volatile var nivel = 0; private set
    @Volatile var fotogramas = 0L; private set
    @Volatile var prepMs = 0L; private set
    @Volatile var tarjeta = ""; private set

    private val principal = Handler(Looper.getMainLooper()); private var h: Handler? = null
    @Synchronized private fun hilo(): Handler = h ?: HandlerThread("nova-mascota", Process.THREAD_PRIORITY_DISPLAY).let { it.start(); Handler(it.looper) }.also { h = it }

    // ---------------------------------------------------------------- lo que llega de la pantalla
    /** Que lo tenga todo listo (al abrir Órbita: así aparece sin esperar). */
    fun prepara() { val k = hilo(); k.post { if (vale) try { arranca() } catch (e: Throwable) { falla(e) } }; k.removeCallbacks(aligera); k.postDelayed(aligera, 30_000) }
    fun entra(v: MascotaVista) { hilo().post { if (v !in vistas) vistas.add(v); v.fallos = 0; pide() } }
    fun sale(v: MascotaVista, s: SurfaceTexture) { hilo().post { try { suelta(v) } catch (ignored: Throwable) { }; if (v.st == null) vistas.remove(v); try { s.release() } catch (ignored: Throwable) { } } }
    fun despierta() { hilo().post { pide() } }
    /** El hilo del dibujo (para lo que se escucha solo mientras se la ve). */
    fun mano(): Handler = hilo()
    /** Una que ya no se ve: al rato se sueltan sus lienzos y, si no se ve ninguna, todo (con la pantalla apagada no ocupa memoria). */
    fun escondida() { val k = hilo(); k.removeCallbacks(aligera); k.post { if (vistas.none { it.lista }) Mascota.descansa() }; k.postDelayed(aligera, 20_000) }
    private val aligera = Runnable { try { if (vistas.none { it.seVe }) sueltaTodo() else if (motor != null) for (v in vistas) if (!v.seVe) v.lienzo?.suelta() } catch (ignored: Throwable) { } }

    // ---------------------------------------------------------------- (desde aquí, solo el hilo del dibujo)
    private val vistas = ArrayList<MascotaVista>()
    private val nucleo by lazy(LazyThreadSafetyMode.NONE) { MascotaNucleo(4) }   // (se hace en el hilo del dibujo: la pantalla no espera)
    private var dpy: EGLDisplay? = null; private var ctx: EGLContext? = null; private var cfg: EGLConfig? = null; private var nada: EGLSurface? = null
    private var gl: GlAndroid? = null; private var motor: MascotaMotor? = null
    private var pedido = false; private var ult = 0L; private var ultDib = 0L; private var valla = 0L; private var vallaT = 0L; private var intentos = 0
    private var cuenta = 0; private var periodo = 16.7f; private var antNs = 0L; private var hechos = 0; private var nuevos = 0; private var ventana = 0; private var suma = 0f; private var buenas = 0; private var noSubir = 0L; private var malas = 0; private var fpsT = 0L; private var fpsN = 0

    private fun arranca() {
        if (motor != null) return
        val t0 = SystemClock.uptimeMillis()
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); check(d != null && d != EGL14.EGL_NO_DISPLAY) { "sin pantalla EGL" }
        val v = IntArray(2); check(EGL14.eglInitialize(d, v, 0, v, 1)) { "eglInitialize" }
        val cs = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        val pide = intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(d, pide, 0, cs, 0, 1, n, 0) && n[0] > 0) { "sin OpenGL ES 3" }
        // (con menos prioridad que la pantalla: si hay que elegir, lo primero es que Órbita vaya suave)
        var c: EGLContext? = null
        if ("EGL_IMG_context_priority" in (EGL14.eglQueryString(d, EGL14.EGL_EXTENSIONS) ?: "")) c = EGL14.eglCreateContext(d, cs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, 0x3100, 0x3103, EGL14.EGL_NONE), 0)
        if (c == null || c == EGL14.EGL_NO_CONTEXT) c = EGL14.eglCreateContext(d, cs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(c != null && c != EGL14.EGL_NO_CONTEXT) { "eglCreateContext ${EGL14.eglGetError()}" }
        dpy = d; ctx = c; cfg = cs[0]
        val p = EGL14.eglCreatePbufferSurface(d, cs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0); check(p != null && p != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface ${EGL14.eglGetError()}" }
        nada = p; check(EGL14.eglMakeCurrent(d, p, p, c)) { "eglMakeCurrent ${EGL14.eglGetError()}" }
        tarjeta = (GLES30.glGetString(GLES30.GL_RENDERER) ?: "").take(60)
        val g = GlAndroid(); val m = MascotaMotor(g, nucleo.malla, 512); m.inicia(); val e = GLES30.glGetError(); check(e == 0) { "GL $e" }
        gl = g; motor = m; hechos = 0; prepMs = SystemClock.uptimeMillis() - t0
    }

    private fun suelta(v: MascotaVista) {
        val d = dpy; val s = v.sup; v.sup = null
        if (d != null && s != null) { EGL14.eglMakeCurrent(d, nada, nada, ctx); EGL14.eglDestroySurface(d, s) }
        val z = v.lienzo; v.lienzo = null; if (d != null && motor != null) z?.suelta()
    }
    private fun sueltaTodo() {
        for (v in vistas) try { suelta(v) } catch (ignored: Throwable) { }
        val d = dpy; if (d != null) {
            if (valla != 0L) GLES30.glDeleteSync(valla)
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); nada?.let { EGL14.eglDestroySurface(d, it) }; ctx?.let { EGL14.eglDestroyContext(d, it) }; EGL14.eglReleaseThread()
        }
        valla = 0L; dpy = null; ctx = null; cfg = null; nada = null; gl = null; motor = null; ult = 0L
    }
    /** Algo no ha ido: se intenta otra vez desde cero (la tarjeta gráfica se puede haber reiniciado) y, si tampoco, la sencilla. */
    private fun falla(e: Throwable) {
        err = (e.message ?: e.toString()).take(300); Nativo.note("mascota: $err"); try { sueltaTodo() } catch (ignored: Throwable) { }
        if (++intentos <= 2) hilo().postDelayed({ pide() }, 600L * intentos) else principal.post { vale = false }
    }

    private val cb = Choreographer.FrameCallback { ns -> pedido = false; try { cuadro(ns) } catch (e: Throwable) { falla(e) } }
    private val luego = Runnable { pide() }
    private fun pide() {
        if (vistas.none { it.lista }) { Mascota.descansa(); return }
        if (!pedido && intentos <= 2) { pedido = true; Choreographer.getInstance().postFrameCallback(cb) }
    }

    private fun cuadro(ns: Long) {
        val v0 = vistas.firstOrNull { it.lista }
        if (v0 == null) { ult = 0L; antNs = 0L; Mascota.descansa(); return }
        arranca()
        // cada cuánto dibuja la pantalla (se mide: hay móviles que cambian solos de 60 a 144)
        if (antNs != 0L) { val p = (ns - antNs) / 1e6f; if (p in 3f..40f) periodo += (p - periodo) * (if (p < periodo) .30f else .02f) }; antNs = ns
        // lo de antes, ¿ya está dibujado? Si no, este fotograma se deja pasar (nunca se acumulan)
        val ahora = SystemClock.elapsedRealtimeNanos()
        if (valla != 0L) {
            val r = GLES30.glClientWaitSync(valla, 0, 0); val ms = (ahora - vallaT) / 1e6f
            if (r == GLES30.GL_TIMEOUT_EXPIRED && ms < 4000f) { pide(); return }
            GLES30.glDeleteSync(valla); valla = 0L; mide(ms)
        }
        // a 60–90 fotogramas por segundo; flotando sin hacer nada, con algo menos se ve igual (y con el ahorro de batería del
        // móvil, con menos); con movimientos suaves, dormida o si el móvil no llega, a 30 (y en uno sin tarjeta gráfica, casi quieta)
        val mueve = nucleo.modo == 1 || nucleo.modo == 2 || nucleo.haciendo != Gesto.NADA || Mascota.conDedo
        val quiere = if (nivel >= 3 || Mascota.calma || Mascota.dormida) 30f else if (Mascota.ahorro) (if (mueve) 45f else 30f) else if (mueve) 72f else 48f
        val cada = max(1, (1000f / periodo / quiere).roundToInt())
        if (++cuenta % cada != 0) { pide(); return }
        val real = if (ult == 0L) 1f / 60 else ((ns - ult) / 1e9f).coerceIn(0f, 3.2f); ult = ns
        // lo que se verá, se verá dentro de un poco: baila con ese adelanto
        Mascota.cuenta(nucleo, real, 3.2f * periodo / 1000f)
        var q = real; do { nucleo.fotograma(min(q, .05f), max(v0.an, 8), max(v0.al, 8)); q -= .05f } while (q > .002f)
        var hay = false; for (i in vistas.size - 1 downTo 0) { val v = vistas[i]; if (v.lista && pinta(v)) hay = true }
        if (hay) { valla = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); GLES30.glFlush(); vallaT = ahora; fotogramas++; fpsN++ }
        if (ns - fpsT > 2_000_000_000L) { if (fpsT != 0L) fps = (fpsN * 1e9f / (ns - fpsT)).roundToInt(); fpsT = ns; fpsN = 0 }
        val espera = if (nivel < NIVELES) 0L else when { carga > 300f -> 3000L; carga > 120f -> 400L; carga > 60f -> 60L; else -> 0L }
        if (espera > 0) { val k = hilo(); k.removeCallbacks(luego); k.postDelayed(luego, espera) } else pide()
    }

    private fun pinta(v: MascotaVista): Boolean {
        val g = gl ?: return false; val m = motor ?: return false; val d = dpy ?: return false; val st = v.st ?: return false; val w = v.an; val al = v.al
        if (w < 8 || al < 8 || v.fallos > 4) return false
        if (v.sup != null && (v.supW != w || v.supH != al)) { EGL14.eglMakeCurrent(d, nada, nada, ctx); EGL14.eglDestroySurface(d, v.sup); v.sup = null }
        var s = v.sup
        if (s == null) {
            s = EGL14.eglCreateWindowSurface(d, cfg, st, intArrayOf(EGL14.EGL_NONE), 0)
            if (s == null || s == EGL14.EGL_NO_SURFACE) { v.fallos++; err = "eglCreateWindowSurface ${EGL14.eglGetError()}"; return false }
            // (sin esperar a que la pantalla recoja el dibujo anterior: el ritmo ya lo lleva el fotograma)
            v.sup = s; v.supW = w; v.supH = al; nuevos = 4; if (EGL14.eglMakeCurrent(d, s, s, ctx)) EGL14.eglSwapInterval(d, 0)
        }
        if (!EGL14.eglMakeCurrent(d, s, s, ctx)) { val e = EGL14.eglGetError(); if (e == EGL14.EGL_CONTEXT_LOST) throw IllegalStateException("contexto perdido"); suelta(v); v.fallos++; return false }
        val z = v.lienzo ?: Lienzo(g).also { v.lienzo = it }
        z.tamano(w, al, fina(max(w, al)) * ESCALA[nivel], MUESTRAS[nivel])
        nucleo.claro = v.claro; nucleo.vista(w, al); nucleo.moja(m, z); m.dibuja(z, nucleo.P, nucleo.parts, nucleo.nParts)
        if (hechos < 3) { hechos++; val e = GLES30.glGetError(); check(e == 0) { "GL $e al dibujar" } }
        if (!EGL14.eglSwapBuffers(d, s)) { val e = EGL14.eglGetError(); if (e == EGL14.EGL_CONTEXT_LOST) throw IllegalStateException("contexto perdido"); suelta(v); v.fallos++; return false }
        intentos = 0; return true
    }

    /**
     * Lo que ha tardado el último ([ms], desde que se empezó hasta que la tarjeta gráfica acabó). Si de media no llega a
     * tiempo, un nivel menos de detalle; si va muy sobrado un buen rato, uno más.
     */
    private fun mide(ms: Float) {
        if (nuevos > 0) { nuevos--; return }   // (el primero de cada sitio tarda más: prepara sus lienzos)
        carga += (ms - carga) * (if (carga == 0f) 1f else .15f)
        // muy lento (un móvil sin tarjeta gráfica que ayude, como el emulador de las pruebas): directo al último nivel
        if (ms > 130f) { if (++malas >= 3 && nivel < NIVELES) { nivel = NIVELES; ventana = 0; suma = 0f } } else malas = 0
        ventana++; suma += ms; if (ventana < 40) return
        val media = suma / ventana; ventana = 0; suma = 0f; val meta = max(periodo, 12f); val now = SystemClock.uptimeMillis()
        if (media > meta * 1.55f && nivel < NIVELES) { nivel++; buenas = 0; noSubir = now + 60_000 }
        else if (media < meta * 1.05f && nivel > 0) { if (++buenas >= 12 && now > noSubir) { nivel--; buenas = 0; noSubir = now + 20_000 } } else buenas = 0
    }

    /** Cuántos puntos se dibujan por cada uno de la pantalla: en pequeño (Inicio, el reproductor), uno y medio, y así se ven nítidos hasta los pliegues y las pestañas. */
    private fun fina(lado: Int): Float = (700f / lado).coerceIn(1f, 1.5f)
    private const val NIVELES = 4
    private val ESCALA = floatArrayOf(1f, .82f, .68f, .6f, .5f); private val MUESTRAS = intArrayOf(4, 4, 2, 2, 0)
}
