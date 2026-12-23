package __PACKAGE__

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 · Lo que Nova puede tener debajo en vez del vinilo: Galaxia, Órbita o Partículas (la portada hecha de puntos de luz). Son
 * los visualizadores de la app con las mismas cuentas, pero tumbados en el plato: 9.000 puntos que la tarjeta gráfica mueve
 * sola con la música, y que giran si giras el disco. Solo existe mientras se ha elegido uno de ellos.
 */
@Composable
internal fun AstroCapa(modo: String, sk: Skin, ancho: Float, alto0: Float, lado: Float, modifier: Modifier, visible: () -> Boolean) {
    var vale by remember { mutableStateOf(true) }
    if (!vale) return
    val d = LocalDensity.current.density; val p = sk.pal; val ve by rememberUpdatedState(visible); val vista = remember { arrayOfNulls<AstroVista>(1) }
    val id = Bar.track?.id ?: ""; val foto = if (id.isEmpty()) null else UiState.covers["$id|L"] ?: UiState.covers[id]
    AndroidView(factory = { c -> AstroVista(c).also { vista[0] = it; it.alFallar = { vale = false } } },
        modifier = Modifier.sobresale(ancho, 1.45f * alto0, -.25f * alto0).then(modifier),
        update = { v ->
            v.pon(modo); v.r = lado / 2 * .82f; v.cy = (1f - .335f + .2f) * alto0; v.d = d
            v.col = floatArrayOf(p.accent.red, p.accent.green, p.accent.blue, p.accent2.red, p.accent2.green, p.accent2.blue)
            v.foto(id, foto?.asAndroidBitmap(), p.accent.toArgb(), p.accent2.toArgb())
        })
    LaunchedEffect(Unit) { snapshotFlow { !Tapa.on && ve() }.collect { vista[0]?.activa(it) } }
}

/** El lienzo: transparente, encima del plato y debajo de Nova. */
internal class AstroVista(ctx: Context) : TextureView(ctx), TextureView.SurfaceTextureListener {
    @Volatile var modo = "galaxia"; private set
    @Volatile var nace = 0L; private set
    @Volatile var col = floatArrayOf(1f, .5f, .2f, 1f, .3f, .5f)
    /** El radio del vinilo y dónde está su centro (en dp, desde arriba del lienzo), y los píxeles de cada dp. */
    @Volatile var r = 150f; @Volatile var cy = 200f; @Volatile var d = 2.6f
    @Volatile var activa = true; private set
    @Volatile var seVe = true; private set
    /** Los colores de la portada en una cuadrícula de 104 (para hacerla de puntos), el principal y de qué canción son. */
    @Volatile var puntos: IntArray? = null; private set
    @Volatile var claro = floatArrayOf(1f, 1f, 1f); private set
    private var fotoDe = ""; private var fotoB: Bitmap? = null
    var alFallar: (() -> Unit)? = null
    private var h: AstroHilo? = null

    init { isOpaque = false; surfaceTextureListener = this }
    fun pon(m: String) { if (m != modo || nace == 0L) { modo = m; nace = SystemClock.uptimeMillis() } }
    fun activa(x: Boolean) { if (x != activa) { activa = x; if (x) h?.sigue() } }
    fun foto(id: String, b0: Bitmap?, c1: Int, c2: Int) {
        val clave = if (b0 != null) id else if (id.isEmpty()) "- $c1 $c2" else "$id -"
        if (clave == fotoDe && b0 === fotoB) return
        // (sin portada: su inicial sobre su color, como en el vinilo; si la tiene y aún se está leyendo, se espera a ella)
        val b = b0 ?: run {
            val t = if (id.isEmpty()) null else Lib.byId(id); if (t != null && Lib.coverFile(t) != null) return
            val tf = try { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.unbounded_900) } catch (e: Throwable) { null }
            Bitmap.createBitmap(312, 312, Bitmap.Config.ARGB_8888).also { sinPortada(android.graphics.Canvas(it), 312f, t, c1, c2, tf) }
        }
        fotoDe = clave; fotoB = b0
        try {
            val s = Bitmap.createScaledBitmap(b, 104, 104, true); val px = IntArray(104 * 104); s.getPixels(px, 0, 104, 0, 0, 104, 104); puntos = px
            VizCtl.coverPal(id)?.getOrNull(1)?.let { claro = floatArrayOf(it[0], it[1], it[2]) }
        } catch (ignored: Throwable) { }
    }
    fun falla(e: Throwable) { Nativo.note("astro: ${e.message}"); post { alFallar?.invoke() } }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); seVe = isVisible; if (isVisible) h?.sigue() }
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, al: Int) { h?.fuera(); h = AstroHilo(this, s, w, al).also { it.start() } }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, al: Int) { h?.mide(w, al) }
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { val x = h; h = null; if (x == null) return true; x.fuera(); return false }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}

private class AstroHilo(private val v: AstroVista, private val st: SurfaceTexture, w: Int, al: Int) : HandlerThread("nova-astro", Process.THREAD_PRIORITY_DISPLAY) {
    @Volatile private var w = w; @Volatile private var al = al; @Volatile private var fin = false; private var hnd: Handler? = null; @Volatile private var parado = false
    private var dpy: EGLDisplay? = null; private var ctx: EGLContext? = null; private var sup: EGLSurface? = null; private var prog = 0; private val u = HashMap<String, Int>(); private var aP = 0; private var aQ = 0
    private val bufs = HashMap<String, IntArray>(); private var ant = 0L; private var prev = 0L; private var per = 16.7f; private var tarda = 2f; private var anA = Float.NaN; private var g = 0f; private val s = FloatArray(32); private val c = FloatArray(9); private var bw = 0; private var bh = 0; private var fotoDe: IntArray? = null
    fun mide(a: Int, b: Int) { w = a; al = b }
    override fun onLooperPrepared() { hnd = Handler(looper); Choreographer.getInstance().postFrameCallback(cb) }
    fun sigue() { val k = hnd ?: return; k.post { if (parado && !fin) { parado = false; ant = 0L; prev = 0L; Choreographer.getInstance().postFrameCallback(cb) } } }
    fun fuera() { fin = true; val l = looper ?: return; Handler(l).post { try { Choreographer.getInstance().removeFrameCallback(cb); suelta() } catch (ignored: Throwable) { }; try { st.release() } catch (ignored: Throwable) { }; quitSafely() } }
    private val cb: Choreographer.FrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(ns: Long) {
            if (fin) return; if (!v.activa || !v.seVe) { parado = true; return }
            // (al compás de la pantalla, como Nova: ver Metronomo.encaja)
            if (prev != 0L) { val p = (ns - prev) / 1e6f; if (p in 3f..40f) per += (p - per) * (if (p < per) .3f else .02f) }; prev = ns
            try { if (ant == 0L || ns - ant >= 10_400_000L && Cuadros.encaja(ns, per, tarda)) { cuadro(ns); val ms = (System.nanoTime() - ns) / 1e6f; if (ms in 0f..60f) tarda += (ms - tarda) * .15f } } catch (e: Throwable) { if (!fin) { fin = true; try { suelta() } catch (ignored: Throwable) { }; v.falla(e) }; return }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private fun u(n: String): Int = u.getOrPut(n) { GLES20.glGetUniformLocation(prog, n) }

    private fun cuadro(ns: Long) {
        if (w < 8 || al < 8) return
        val dt = if (ant == 0L) .016f else min(.06f, (ns - ant) / 1e9f); ant = ns; val e = min(1f, 2f / v.d); val W = (w * e).roundToInt(); val H = (al * e).roundToInt()
        if (W != bw || H != bh) { st.setDefaultBufferSize(W, H); bw = W; bh = H }
        if (prog == 0) arranca()
        val k = v.modo; val t = ns / 1e9f; val suena = Bar.playing; val giro = Nova.spinning || Plato.manda; val a = Plato.ang
        // lo que suena, en 32 trozos
        val sp = if (suena && Player.mode == 0) { Espectro.use(); Espectro.now() } else null; val kick = if (suena) Luces.k else 0f; val vuela = if (giro) min(1f, abs(Plato.vel) / 900f) else 0f
        for (i in 0 until 32) {
            val x = if (sp != null && sp.size >= 256) { val i0 = ((i / 32f).pow(1.6f) * 170).toInt() + 1; val i1 = max(i0 + 1, (((i + 1) / 32f).pow(1.6f) * 170).toInt() + 1); var q = 0; for (j in i0 until i1) q += sp[j].toInt() and 255; val m = q / (i1 - i0) / 255f; m * m * .9f + .08f * m }
                else (if (suena) 1f else .25f) * (.28f + .24f * sin(t * 2.1f + i * .31f) * sin(t * 1.3f + i * .07f) + .12f * sin(t * 7f + i))
            val y = (x + vuela * .35f).coerceIn(0f, 1f); s[i] += (y - s[i]) * (1f - exp(-dt * (if (y > s[i]) 40f else 10f)))
        }
        val col = v.col; val cl = v.claro; for (i in 0 until 9) { val y = if (i < 6) col[i] else cl[i - 6]; c[i] += (y - c[i]) * min(1f, dt * 4.5f) }
        g += dt * (if (suena) .32f else .06f); if (giro && !anA.isNaN()) g += (a - anA) / 57.3f; anA = a
        // (la portada de puntos se rehace al cambiar de canción)
        val foto = v.puntos; if (k == "particulas" && foto !== fotoDe) { bufs.remove(k)?.let { GLES20.glDeleteBuffers(1, it, 0) }; fotoDe = foto }
        val b = bufs[k] ?: haz(k, foto).also { bufs[k] = it }
        val n = ((SystemClock.uptimeMillis() - v.nace) / 1100f).coerceIn(0f, 1f); val naz = 1f - (1f - n) * (1f - n) * (1f - n)
        GLES20.glViewport(0, 0, W, H); GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); GLES20.glUseProgram(prog)
        GLES20.glUniform2f(u("uV"), w / v.d, al / v.d); GLES20.glUniform2f(u("uC"), w / v.d / 2, v.cy); GLES20.glUniform1f(u("uR"), v.r); GLES20.glUniform1f(u("uD"), min(v.d, 2f)); GLES20.glUniform1f(u("uG"), g); GLES20.glUniform1f(u("uA"), a / 57.2958f)
        GLES20.glUniform1f(u("uK"), kick); GLES20.glUniform1f(u("uN"), naz); GLES20.glUniform4fv(u("uS[0]"), 8, s, 0); GLES20.glUniform3f(u("u1"), c[0], c[1], c[2]); GLES20.glUniform3f(u("u2"), c[3], c[4], c[5]); GLES20.glUniform3f(u("u3"), c[6], c[7], c[8])
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b[0]); GLES20.glEnableVertexAttribArray(aP); GLES20.glEnableVertexAttribArray(aQ); GLES20.glVertexAttribPointer(aP, 4, GLES20.GL_FLOAT, false, 32, 0); GLES20.glVertexAttribPointer(aQ, 4, GLES20.GL_FLOAT, false, 32, 16)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, b[1])
        if (!EGL14.eglSwapBuffers(dpy, sup)) throw IllegalStateException("swap ${EGL14.eglGetError()}")
    }

    /** Los puntos: dónde está cada uno (radio, ángulo, altura…), su tamaño y a qué parte de la música atiende. */
    private fun haz(k: String, foto: IntArray?): IntArray {
        val o = FloatArray(when (k) { "galaxia" -> 9200; "orbita" -> 9000; else -> 104 * 104 } * 8); var n = 0
        fun pon(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double, g: Double, h: Double) { val i = n * 8; o[i] = a.toFloat(); o[i + 1] = b.toFloat(); o[i + 2] = c.toFloat(); o[i + 3] = d.toFloat(); o[i + 4] = e.toFloat(); o[i + 5] = f.toFloat(); o[i + 6] = g.toFloat(); o[i + 7] = h.toFloat(); n++ }
        if (k == "galaxia") {
            val z = kotlin.random.Random(1)
            fun r() = z.nextDouble()
            for (i in 0 until 9000) { val brazo = floor(r() * 3); val dentro = r() < .16; val rr = if (dentro) r().pow(1.5) * .25 else .12 + r().pow(.9) * .88; val ab = if (dentro) 6.28 else (if (r() < .75) .22 else .7) * (.6 + .6 * rr); pon(rr, brazo * 2.094 + (r() - .5) * ab, (r() + r() + r() - 1.5) / 1.5, r(), r().pow(3), min(.999, rr * .85 + r() * .15), 0.0, 0.0) }
            for (i in 0 until 200) { val rr = .1 + r() * .7; pon(rr, floor(r() * 3) * 2.094 + (r() - .5) * .7, r() - .5, r(), r(), rr, 0.0, 1.0) }
        } else if (k == "orbita") {
            val z = kotlin.random.Random(2)
            fun r() = z.nextDouble()
            val f = arrayOf(doubleArrayOf(.5, .6), doubleArrayOf(.68, .86), doubleArrayOf(.93, .99))
            for (i in 0 until 9000) { val an = i < 7800; val b = f[if (r() < .28) 0 else if (r() < .75) 1 else 2]; val rr = if (an) b[0] + r() * (b[1] - b[0]) else 1.1 + r() * .42; pon(rr, r() * 6.2832, if (an) (r() - .5) * .01 else (r() - .5) * .26, r(), r().pow(2), min(.999, (rr - .46) / 1.05), if (an) 1.0 else .3, if (an) 2.0 else 3.0) }
        } else {
            val z = kotlin.random.Random(3)
            fun r() = z.nextDouble()
            val m = 104
            for (j in 0 until m) for (i in 0 until m) { val x = i / (m - 1.0) * 2 - 1; val y = j / (m - 1.0) * 2 - 1; val q = hypot(x, y); if (q > 1) continue; val c = foto?.getOrNull(j * m + i); pon(x, y, r(), .3 + r() * .7, if (c != null) (c shr 16 and 255) / 255.0 else .6, min(.999, q), if (c != null) (c shr 8 and 255) / 255.0 else .4, 4 + if (c != null) (c and 255) / 256.0 else .8) }
        }
        val b = ByteBuffer.allocateDirect(n * 32).order(ByteOrder.nativeOrder()); b.asFloatBuffer().put(o, 0, n * 8); val id = IntArray(1); GLES20.glGenBuffers(1, id, 0); GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, n * 32, b, GLES20.GL_STATIC_DRAW)
        return intArrayOf(id[0], n)
    }

    private fun arranca() {
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); check(d != null && d != EGL14.EGL_NO_DISPLAY) { "sin pantalla EGL" }
        val x = IntArray(2); check(EGL14.eglInitialize(d, x, 0, x, 1)) { "eglInitialize" }; val cs = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        check(EGL14.eglChooseConfig(d, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE), 0, cs, 0, 1, n, 0) && n[0] > 0) { "eglChooseConfig" }
        val c = EGL14.eglCreateContext(d, cs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0); check(c != null && c != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        dpy = d; ctx = c; val q = EGL14.eglCreateWindowSurface(d, cs[0], st, intArrayOf(EGL14.EGL_NONE), 0); check(q != null && q != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface ${EGL14.eglGetError()}" }
        sup = q; check(EGL14.eglMakeCurrent(d, q, q, c)) { "eglMakeCurrent" }
        fun sh(t: Int, f: String): Int { val o = GLES20.glCreateShader(t); GLES20.glShaderSource(o, f); GLES20.glCompileShader(o); val r = IntArray(1); GLES20.glGetShaderiv(o, GLES20.GL_COMPILE_STATUS, r, 0); check(r[0] != 0) { "sombreador: ${GLES20.glGetShaderInfoLog(o)}" }; return o }
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, sh(GLES20.GL_VERTEX_SHADER, V)); GLES20.glAttachShader(p, sh(GLES20.GL_FRAGMENT_SHADER, F)); GLES20.glLinkProgram(p); val r = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, r, 0); check(r[0] != 0) { "enlace: ${GLES20.glGetProgramInfoLog(p)}" }
        prog = p; aP = GLES20.glGetAttribLocation(p, "aP"); aQ = GLES20.glGetAttribLocation(p, "aQ"); GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }
    private fun suelta() {
        val d = dpy ?: return; EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); sup?.let { EGL14.eglDestroySurface(d, it) }; ctx?.let { EGL14.eglDestroyContext(d, it) }; EGL14.eglReleaseThread(); dpy = null; prog = 0
    }

    private companion object {
        /** aP: radio, ángulo, altura, azar · aQ: tamaño, música, brillo, qué es (0 estrella, 1 nube, 2 anillo, 3 polvo, 4 y pico: punto de la portada, con su azul detrás de la coma). */
        const val V = """attribute vec4 aP, aQ; uniform vec2 uV, uC; uniform float uR, uD, uG, uA, uK, uN; uniform vec4 uS[8]; uniform vec3 u1, u2, u3; varying vec3 vC; varying vec2 vA;
float B(float x) { int k = int(clamp(x, 0., .999) * 31.); float v = 0.; for (int j = 0; j < 8; j++) { if (j == k / 4) { int c = k - (k / 4) * 4; vec4 q = uS[j]; v = c == 0 ? q.x : c == 1 ? q.y : c == 2 ? q.z : q.w; } } return v; }
void main() {
  float s = B(aQ.y), t = aQ.w, a, al, z = 2.6; vec3 p, c;
  if (t < 1.5) {
    float r = aP.x; a = aP.y + r * 4.6 + uG * (1.3 - r) + (1. - uN) * 5.; float q = r * (1. + uK * .03 + s * .04) * uN; float h = r < .25 ? .2 * (1. - r / .25) * sqrt(1. - min(1., aP.z * aP.z)) : .03; p = vec3(cos(a) * q, sin(a) * q, aP.z * h + (t < .5 ? s * s * .16 * aP.w : 0.));
    if (t < .5) { c = mix(mix(u1, u2, min(1., r * 1.15)), u3, aQ.x * .35); c = mix(c, vec3(1.), .02 + s * .2 + .4 * (1. - smoothstep(0., .2, r))); al = (.4 + s * .8) * (1. - r * .25) * (1. + (uK * 1.6) * (1. - smoothstep(0., .35, r))); z = 1.05 + aQ.x * 2.1 + s * 1.7; }
    else { c = mix(u1, u2, aQ.x); al = .12 * (.7 + uK * .6) * (1. - r * .3); z = 44.; }
  } else if (t < 3.5) {
    float o = t > 2.5 ? -.7 : 1., q = (aP.x + s * .06 * aQ.z) * mix(.4, 1., uN); a = aP.y + uG * (.5 / aP.x) * o + (1. - uN) * 4.; p = vec3(cos(a) * q, sin(a) * q, aP.z + (t < 2.5 ? s * s * .62 * (.25 + .75 * aP.w) : .08 + .1 * sin(uG + aP.w * 6.)));
    c = mix(mix(u1, u2, smoothstep(.05, .62, aQ.y)), u3, .1 + s * .35); c = mix(c, vec3(1.), s * s * .5); al = (.6 + s * 1.2) * (t > 2.5 ? .55 : 1.); z = .8 + aQ.x * 1.6 + s * 1.4;
  } else {
    float ca = cos(uA), sa = sin(uA); vec2 g = aP.xy * mix(1.5, 1., uN); p = vec3(ca * g.x - sa * g.y, sa * g.x + ca * g.y, s * s * .4 * aP.w + uK * .2 * aP.z * aP.w + (1. - uN) * aP.z * 1.3); c = vec3(aQ.x, aQ.z, fract(t)) * (.85 + s * .6); al = .95; z = 2.5 + s * 1.2;
  }
  vec3 e = p * uR; float y = e.y * .39073 - e.z * .9205, w = 1100. / (1100. - (e.y * .9205 + e.z * .39073)); vec2 q = uC + vec2(e.x, y) * w; gl_Position = vec4(q.x / uV.x * 2. - 1., 1. - q.y / uV.y * 2., 0., 1.);
  gl_PointSize = clamp(z * (uR / 125.) * uD * w, 1., 120.); vC = c; vA = vec2(al * smoothstep(0., .35, uN), t > 3.5 ? 1. : 0.);
}"""
        const val F = """precision mediump float; varying vec3 vC; varying vec2 vA; void main() { float a = max(0., 1. - length(gl_PointCoord - .5) * 2.); if (vA.y > .5) { a = smoothstep(0., .4, a) * vA.x; gl_FragColor = vec4(vC * a, a); } else gl_FragColor = vec4(vC * a * a * vA.x, 0.); }"""
    }
}
