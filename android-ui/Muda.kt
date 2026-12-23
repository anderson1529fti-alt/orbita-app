package __PACKAGE__

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 9.0 · Cuando cambian los colores (al elegir un tema o, con los de la portada, al cambiar de canción). Antes los de los textos
 * y los recuadros iban pasando poco a poco durante un segundo, y para eso la pantalla entera se rehacía en cada fotograma
 * (tirones justo al empezar cada canción), mientras el fondo saltaba de golpe. Ahora se hace una foto de lo que se ve, lo nuevo
 * se pone de una sola vez por debajo, y se descubre: con una ola de luz que sale de donde tocas o de la portada que ha traído
 * los colores ([Cambio.OLA]), o fundiéndose si lo que cambia es la forma o la letra ([Cambio.SUAVE]). Mover la ola no cuesta
 * casi nada: es un recorte redondo, y dentro sigue vivo todo (Nova, el disco, lo que toques).
 */
internal object Muda {
    private val main = Handler(Looper.getMainLooper())
    private var suya: WeakReference<Raiz>? = null
    private val raiz: Raiz? get() = suya?.get()
    fun nace(r: Raiz) { suya = WeakReference(r); foto = null; pidiendo = false }

    // ---------------------------------------------------------------- el dedo: de donde sale la ola
    private var dedoX = 0f; private var dedoY = 0f; private var alzado = 0L
    /** Hay un dedo en la pantalla: lo que cambia ahora va con él (una barra de color, el disco girando), sin ola. */
    private var puesto = false
    fun dedo(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dedoX = ev.x; dedoY = ev.y; puesto = true }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { puesto = false; alzado = SystemClock.uptimeMillis() }
        }
    }

    // ---------------------------------------------------------------- pedirlo
    /** El aspecto que se pondrá en cuanto esté hecha la foto. */
    private var destino: UiLook? = null
    private var pidiendo = false; private var poniendo = false; private var turno = 0; private var como = Cambio.YA; private var cancion = false
    /** Se está haciendo la foto: el fondo espera, y se cambia a la vez que lo demás. */
    val espera: Boolean get() = pidiendo
    /** El aspecto que hay, o el que está a punto de ponerse. */
    fun va(): UiLook = destino ?: UiState.look

    /** Pone el aspecto [n] como toque (lo llama [Nativo.look]); [deCancion]: lo trae la canción que empieza. */
    fun pon(n: UiLook, deCancion: Boolean) {
        val r = raiz; val c = Ola.como(Ola.clase(UiState.look, n), Mov.nivel(), puesto, seVe(r))
        if (pidiendo) { destino = n; if (c > como) { como = c; cancion = deCancion }; return }
        if (c == Cambio.NADA) return
        if (c == Cambio.YA || r == null) { UiState.look = n; return }
        destino = n; retrata(r, c, deCancion)
    }

    /** ¿Solo cambia el fondo (otro color al soltar la barra, quieto, con la portada…)? Entonces, fundido: verdadero si ya se ha encargado. */
    fun fondo(n: Bg): Boolean {
        if (pidiendo) return true
        val a = Base.bg; val r = raiz; val s = max(a.s, n.s)
        if (poniendo || !Base.on || (a.mode == n.mode && a.base == n.base && a.light == n.light && a.amoled == n.amoled && a.vivid == n.vivid && Ola.aparte(a.h, n.h) * s <= 5f && Ola.aparte(a.d2, n.d2) * s <= 9f && kotlin.math.abs(a.s - n.s) <= .06f)) return false
        if (r == null || Ola.como(Cambio.SUAVE, Mov.nivel(), puesto, seVe(r)) != Cambio.SUAVE) return false
        retrata(r, Cambio.SUAVE, false); return true
    }

    /** Se ve, y nada lo impide: ni la animación al abrir, ni un vídeo (se quedaría parado en la foto), ni algo que siempre va a oscuras con sus colores. */
    fun seVe(r: Raiz? = raiz): Boolean = r != null && Build.VERSION.SDK_INT >= 26 && Nativo.ready && Nativo.awake && !Intro.up && r.isAttachedToWindow && r.width > 0 && r.hasWindowFocus() &&
        Player.mode != 3 && !(UiState.screen == "karaoke" && !Dos.on) && !Tapa.opaca()

    /** La foto de lo que se ve (la hace Android con la tarjeta gráfica, en un momento) y, al tenerla, lo nuevo. Si tarda o no puede, se cambia sin ella. */
    private fun retrata(r: Raiz, c: Cambio, deCancion: Boolean) {
        pidiendo = true; como = c; cancion = deCancion; val g = ++turno; val t = SystemClock.uptimeMillis()
        fun hecha(b: Bitmap?) { if (g != turno || !pidiendo) return; pidiendo = false; msFoto = SystemClock.uptimeMillis() - t; if (b == null) sinFoto++; suelta(r, b) }
        try {
            val v = Nativo.act!!.window; val o = IntArray(2); r.getLocationInWindow(o); val b = Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(v, Rect(o[0], o[1], o[0] + r.width, o[1] + r.height), b, { x -> hecha(if (x == PixelCopy.SUCCESS) b else null) }, main)
            main.postDelayed({ hecha(null) }, 260L * lenta)
        } catch (e: Throwable) { hecha(null) }
    }

    /** Lo nuevo, todo a la vez (el aspecto, el fondo y los iconos de arriba), y a descubrirlo. */
    private fun suelta(r: Raiz, b: Bitmap?) {
        val n = destino; destino = null; poniendo = true
        try { if (n != null) UiState.look = n; Nativo.barras(); Nativo.bgSync(); VizCtl.sync() } catch (e: Throwable) { Nativo.note("colores: $e") } finally { poniendo = false }
        tira()
        if (b == null || b.width != r.width || b.height != r.height || !seVe(r)) { r.invalidate(); return }
        val p = r.let { origen(it) }; val pal = palOf(UiState.look)
        foto = Oleaje(b, como, p[0], p[1], r.resources.displayMetrics.density, pal.accent.toArgb(), pal.accent2.toArgb(), pal.light)
        dura = Ola.dura(como, Mov.nivel(), cancion) * lenta; cuadro = 0; antes = 0L; peor = 0L; veces++; ultimo = "$como ${p[0].roundToInt()},${p[1].roundToInt()}"; r.invalidate()
    }

    /** De dónde sale la ola: de donde se acaba de tocar o, si es la canción la que cambia, de su portada (la del reproductor, el disco de tu Inicio o la de la barra). */
    private fun origen(r: Raiz): FloatArray {
        val o = FloatArray(2)
        if (!cancion && SystemClock.uptimeMillis() - alzado < 900) { o[0] = dedoX; o[1] = dedoY }
        else {
            val l = IntArray(2); r.getLocationInWindow(l); val a = NpMove.art; val b = Bar.coverWin; val pl = Plato.sitio
            if ("np" in Ventanas.stack && Ventanas.npOpen && a != null) { o[0] = a.centerX() + NpMove.rootX; o[1] = a.centerY() + NpMove.rootY }
            else if (UiState.screen == "inicio" && !Dos.on && pl != null) { o[0] = pl[0]; o[1] = pl[1] }
            else if (b != null) { o[0] = b[0] + b[2] / 2; o[1] = b[1] + b[3] / 2 }
            else { o[0] = r.width / 2f; o[1] = r.height * .36f }
            o[0] -= l[0]; o[1] -= l[1]
        }
        o[0] = o[0].coerceIn(0f, r.width.toFloat()); o[1] = o[1].coerceIn(0f, r.height.toFloat()); return o
    }

    // ---------------------------------------------------------------- verlo
    private var foto: Oleaje? = null; private var dura = 1; private var t0 = 0L; private var cuadro = 0; private var antes = 0L
    /** Los primeros fotogramas, con la foto encima: ahí es donde la pantalla se rehace con los colores nuevos (lo único que cuesta), y no se ve. */
    private const val TAPADOS = 2

    /** Dibuja la pantalla ([hijos]) a medio cambiar. Falso si no hay ningún cambio en marcha: entonces no ha dibujado nada. */
    fun pinta(c: Canvas, r: Raiz, hijos: (Canvas) -> Unit): Boolean {
        val f = foto ?: return false
        val ahora = AnimationUtils.currentAnimationTimeMillis(); if (cuadro <= TAPADOS) t0 = ahora
        val t = (ahora - t0) / dura.toFloat()
        if (t >= 1f || f.foto.width != r.width || f.foto.height != r.height) { tira(); return false }
        if (cuadro > TAPADOS && antes != 0L) peor = max(peor, ahora - antes); antes = ahora
        f.pinta(c, if (cuadro < TAPADOS) -1f else t, hijos); cuadro++; cuadros = cuadro; r.postInvalidateOnAnimation(); return true
    }
    private fun tira() { val f = foto ?: return; foto = null; main.postDelayed({ try { f.foto.recycle() } catch (ignored: Throwable) { } }, 600) }

    /** (para las pruebas) cuántas veces más despacio va todo: el emulador, sin tarjeta gráfica, tarda más en hacer la foto que la ola en pasar. */
    var lenta = 1
    // (para las pruebas) cuántas veces, cuántas sin foto, lo que tardó la última, sus fotogramas y el rato más largo entre dos
    private var veces = 0; private var sinFoto = 0; private var msFoto = -1L; private var cuadros = 0; private var peor = 0L; private var ultimo = ""
    fun info(): JSONObject = JSONObject().put("n", veces).put("sinFoto", sinFoto).put("msFoto", msFoto).put("cuadros", cuadros).put("peor", peor).put("ultimo", ultimo).put("anda", foto != null || pidiendo)
}

/** La foto de lo de antes ([foto]) y cómo se va descubriendo lo nuevo desde [x], [y]; [d]: píxeles por dp; [c1] y [c2], los dos colores nuevos. */
internal class Oleaje(val foto: Bitmap, private val como: Cambio, private val x: Float, private val y: Float, private val d: Float, private val c1: Int, private val c2: Int, private val claro: Boolean) {
    private val lejos = Ola.alcance(x, y, foto.width.toFloat(), foto.height.toFloat()); private val camino = Path(); private val paradas = FloatArray(Ola.PARADAS)
    private val papel = Paint(); private val brillo = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { style = Paint.Style.STROKE }

    /** En el momento [t] (de 0 a 1; antes de empezar, negativo: lo nuevo se pinta, pero debajo de la foto). */
    fun pinta(c: Canvas, t: Float, hijos: (Canvas) -> Unit) {
        if (t < 0f || como != Cambio.OLA) {
            hijos(c); val q = 1f - t.coerceIn(0f, 1f); papel.alpha = (q * q * (3f - 2f * q) * 255f).roundToInt(); c.drawBitmap(foto, 0f, 0f, papel); return
        }
        val k = Ola.avance(t); val r = k * (lejos + 2 * d)
        c.drawBitmap(foto, 0f, 0f, null); if (r < .5f) return
        val n = c.save(); camino.rewind(); camino.addCircle(x, y, r, Path.Direction.CW); c.clipPath(camino); hijos(c); c.restoreToCount(n)
        // la luz de la orilla (solo el anillo: por dentro no hay nada que pintar)
        val luz = Ola.luz(k); if (luz <= 0f) return
        val fuera = Ola.borde(r, d, paradas); val dentro = max(0f, r + Ola.DENTRO * d)
        brillo.shader = RadialGradient(x, y, fuera, Ola.colores(c1, c2, luz, claro), paradas, Shader.TileMode.CLAMP); brillo.strokeWidth = fuera - dentro; c.drawCircle(x, y, (fuera + dentro) / 2f, brillo)
    }
}

/** 9.0 · La raíz de la pantalla: sabe dónde se toca (la mascota lo mira, y de ahí salen las olas) y, mientras cambian los colores, dibuja lo de antes y lo nuevo. */
internal class Raiz(ctx: Context) : FrameLayout(ctx) {
    private val suyos: (Canvas) -> Unit = { super.dispatchDraw(it) }
    init { Muda.nace(this) }
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean { try { Mascota.dedo(ev); Muda.dedo(ev) } catch (ignored: Throwable) { }; return super.dispatchTouchEvent(ev) }
    override fun dispatchDraw(canvas: Canvas) { if (!Muda.pinta(canvas, this, suyos)) super.dispatchDraw(canvas) }
}
