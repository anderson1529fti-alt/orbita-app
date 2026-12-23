package __PACKAGE__

import __PACKAGE__.Compas.cl
import __PACKAGE__.Compas.sale
import __PACKAGE__.Compas.sua
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONObject

/** Lo que tapa tu Inicio mientras Órbita arranca (la capa de la entrada, [IntroView]). */
internal interface Capa {
    /** Que deje de verse (avisa por [Estreno.destapada]). */
    fun destapa()
    /** Ya no hace falta. */
    fun quita()
}

/**
 * 9.0 · Quien dirige la animación con la que se abre Órbita. Empieza en su propia capa, en su hilo, mientras Órbita arranca
 * ([IntroView]); cuando todo está listo debajo, sigue aquí, sobre tu Inicio de verdad: Nova, su disco, el día, los botones y las
 * fundas son los de siempre, que llegan a su sitio. Cuándo se pasa de lo uno a lo otro lo dice [Relevo]; dónde va cada cosa, su
 * [Obertura]; y lo que se pinta de más, su [Escenografia].
 */
internal object Estreno {
    const val FONDO = 0xFF06050B.toInt()
    // ---------------------------------------------------------------- lo que comparten los dos hilos
    /** La hora (ns) del primer fotograma de la entrada en pantalla: los dos cuentan desde ahí. */
    @Volatile var v0 = 0L
    /** Cuál sale, y si es solo una imagen quieta (sin animaciones). */
    @Volatile var id = ""; private set
    @Volatile var quieta = false; private set
    /** Cuándo dejó de verse la capa de encima (ns). */
    @Volatile var destapada = 0L
    fun segundos(ns: Long): Float { val z = v0; return if (z == 0L || ns < z) 0f else (ns - z) / 1e9f }
    // los sitios y los colores: empieza con los de la última vez y, si han cambiado, se deslizan (los dos hilos, igual)
    private class Cambio(val g0: Croquis, val g1: Croquis, val p0: Pintura, val p1: Pintura, val v: Float)
    @Volatile private var cambio = Croquis.de(393f, 851f, 40f, false).let { g -> val p = Pintura(-1, -1, -1, 0f, 0f, false); Cambio(g, g, p, p, 0f) }
    private fun va(c: Cambio, v: Float): Float = sua(cl((v - c.v) / .3f))
    fun croquis(v: Float): Croquis { val c = cambio; if (c.g0 === c.g1) return c.g1; val u = va(c, v); return if (u >= 1f) c.g1 else if (u <= 0f) c.g0 else c.g0.hacia(c.g1, u) }
    fun pintura(v: Float): Pintura { val c = cambio; if (c.p0 === c.p1) return c.p1; val u = va(c, v); return if (u >= 1f) c.p1 else if (u <= 0f) c.p0 else c.p0.hacia(c.p1, u) }
    /** La letra de «ÓRBITA». */
    @Volatile private var tipo: Typeface? = null
    fun letra(c: Context): Typeface? = tipo ?: (try { ResourcesCompat.getFont(c, R.font.unbounded_900) } catch (t: Throwable) { null } ?: Typeface.DEFAULT_BOLD).also { tipo = it }

    // ---------------------------------------------------------------- (desde aquí, solo el hilo de la pantalla)
    /** Cada vez que se mueve algo. */
    val tic = mutableLongStateOf(0L)
    /** Mientras dura: las láminas de lo que se pinta de más están puestas. */
    var viva by mutableStateOf(false); private set
    /** La frase de Nova aún no se dice. */
    var callada by mutableStateOf(false); private set
    /** Lo que siguen las cosas de tu Inicio (nada: cada una está en su sitio). */
    var obra: Obertura? = null; private set
    /** Aún tapa la pantalla: la hora y la batería van en claro. */
    var oscura = false; private set
    /** Hay una en marcha. */
    val esperando: Boolean get() = rel != null
    private var arriba = 0f
    /** Lo que ocupan la barra de la hora y la de abajo, en píxeles, mientras dura (si no, nada). */
    fun sobra(deArriba: Boolean, dens: Float): Int = if (!viva) 0 else ((if (deArriba) arriba else Bar.alto("inicio") + Bar.inset.toFloat()) * dens).roundToInt()
    /** (para las pruebas: en el emulador, sin gráfica, Inicio tarda en estar lista mucho más que en un móvil) Cuántas veces más de lo normal se le espera. */
    var calma = 1; private set
    /** Lo que se le pinta al disco en el centro (para «Funda»: sale de su funda con ella). */
    var etiqueta: ((Canvas, Float) -> Unit)? = null

    private var rel: Relevo? = null; private var o: Obertura? = null; private var d = 1f; private var capa: Capa? = null; private var telon: View? = null; private var alAcabar: () -> Unit = {}
    private var pin: Pinceles? = null; private var esc: Escenografia? = null; private var oe: Obertura? = null; private var ee: Escenografia? = null
    private var visible: Escenografia? = null; private var empezo = 0L; private var novaEsta = false; private var clave = ""; private val pend = ArrayList<Pair<Long, () -> Unit>>()
    private val main by lazy { Handler(Looper.getMainLooper()) }
    // (para el diagnóstico)
    private var ant = 0L; private var cuadros = 0; private var peor = 0f; private var peorEnsayo = 0f; private var tLista = 0f; private var tCorre = 0f; private var como = ""

    // ---- empezar
    /** Lo que mide la pantalla y lo que ocupa la barra de arriba, en dp. */
    private fun mide(a: Context): FloatArray {
        val m = a.resources.displayMetrics; val k = m.density
        if (Build.VERSION.SDK_INT >= 30 && a is Activity) try {
            val w = a.windowManager.currentWindowMetrics; val i = w.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout())
            return floatArrayOf(w.bounds.width() / k, w.bounds.height() / k, i.top / k)
        } catch (ignored: Throwable) { }
        val p = android.graphics.Point(m.widthPixels, m.heightPixels); try { @Suppress("DEPRECATION") (a as? Activity)?.windowManager?.defaultDisplay?.getRealSize(p) } catch (ignored: Throwable) { }
        val r = a.resources.getIdentifier("status_bar_height", "dimen", "android"); return floatArrayOf(p.x / k, p.y / k, if (r > 0) a.resources.getDimension(r) / k else 28f)
    }
    /** Órbita se abre: elige cuál sale y la deja lista para empezar. Falso si no se quiere ninguna. [fin]: al acabar. */
    fun empieza(c: Context, tam: FloatArray = mide(c), fin: () -> Unit): Boolean {
        if (rel != null) acaba()
        val el = Entradas.elegida(); if (el == "no") return false
        quieta = Prefs.str("anim", "full") == "lite" || Escala.quitadas()
        val cual = if (quieta) "planeta" else {
            val s = Oberturas.toca(el, Prefs.str("entradaBolsa", ""), Prefs.str("entradaUltima", ""), Mascota.on(), Random.Default) ?: return false
            if (el == "azar") Prefs.set("entradaBolsa", s.bolsa); Prefs.set("entradaUltima", s.sale); s.sale
        }
        val ob = Oberturas.de(cual) ?: return false; arriba = tam[2]
        id = cual; d = c.resources.displayMetrics.density; v0 = 0L; destapada = 0L; empezo = 0L; novaEsta = false; vistos = 0; etiqueta = null; ant = 0L; cuadros = 0; peor = 0f; peorEnsayo = 0f; tLista = 0f; tCorre = 0f; como = ""
        clave = "${tam[0].roundToInt()}x${tam[1].roundToInt()} ${Diseno.limpia}"
        val g = Prefs.str("entradaSitio", "").split('|').let { l -> if (l.size == 2 && l[0] == clave) Croquis.lee(l[1]) else null } ?: Croquis.de(tam[0], tam[1], tam[2], Diseno.limpia, UiState.look.tk)
        val luna = Momento.moment().franja.id.let { it == "noche" || it == "madrugada" }
        // (los colores de la portada no se saben hasta que carga la canción: los de la última vez)
        val p = (if (Prefs.str("theme", "auto") == "cover") Pintura.lee(Prefs.str("entradaColores", ""), luna) else null) ?: Pintura.de(palOf(UiState.look), luna)
        cambio = Cambio(g, g, p, p, 0f); if (quieta) { ob.prepara(g); ob.pon(1.43f, 1.6f) } else ob.prepara(g)
        calma = Prefs.num("entradaCalma", 1.0).toInt().coerceIn(1, 20); o = ob; rel = Relevo(ob, quieta, calma = calma); alAcabar = fin; oscura = true; viva = true; callada = true
        if (!quieta) candil(ob)
        UiState.homeScroll.let { if (it.value > 0) it.dispatchRawDelta(-it.value.toFloat()) }
        return true
    }
    /** Lo que tapa y lo que va por delante de todo; y a andar. */
    fun pon(capa: Capa, telon: View?) { this.capa = capa; this.telon = telon }
    fun anda() { val x = rel ?: return; Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback { override fun doFrame(ns: Long) { if (rel !== x) return; paso(ns); if (rel === x) Choreographer.getInstance().postFrameCallback(this) } }) }

    // ---- lo que se va sabiendo de tu Inicio
    private val sit = FloatArray(13); private var vistos = 0
    private fun coloca() {
        if (vistos and 3 != 3) return
        val c = cambio; val a = c.g1; val f = vistos and 4 != 0; val s = sit
        val n = Croquis(a.W, a.H, s[0], s[1], s[2], s[3], s[4], s[5], if (f) s[6] else a.ax, if (f) s[7] else a.ay, if (f) s[8] else a.aw, s[9], s[10], s[11], s[12])
        if (n.texto() != a.texto()) desliza(n, c.p1)
    }
    private fun desliza(g: Croquis, p: Pintura) { val v = segundos(ant); val c = cambio; val nadie = v0 == 0L; cambio = if (nadie) Cambio(g, g, p, p, 0f) else Cambio(if (g === c.g1) g else croquis(v), g, if (p === c.p1) p else pintura(v), p, v) }
    fun sitioPlato(cx: Float, cy: Float, D: Float, ny: Float, N: Float, al: Float) { if (rel == null) return; val s = sit; s[0] = cx; s[1] = cy; s[2] = D; s[3] = ny; s[4] = N; s[5] = al; vistos = vistos or 1; coloca() }
    fun sitioDia(dx: Float, dy: Float, dw: Float, df: Float) { if (rel == null) return; val s = sit; s[9] = dx; s[10] = dy; s[11] = dw; s[12] = df; vistos = vistos or 2; coloca() }
    fun sitioFunda(ax: Float, ay: Float, aw: Float) { if (rel == null) return; val s = sit; s[6] = ax; s[7] = ay; s[8] = aw; vistos = vistos or 4; coloca() }
    fun colores(p: Pal) { if (rel == null) return; val c = cambio; val n = Pintura.de(p, c.p1.luna); if (!n.igual(c.p1)) desliza(c.g1, n) }
    /** Nova ya tiene su primer dibujo. */
    fun novaLista() { novaEsta = true }

    // ---- cada fotograma
    /** Lo de debajo es tu Inicio, entera y a la vista. */
    private fun revela(): Boolean = UiState.screen == "inicio" && !Dos.on && Ventanas.stack.isEmpty() && !Alarma.busy() && !Bienvenida.fresh() && UiState.homeScroll.value == 0 && !UiState.teclado
    private fun lista(): Boolean {
        if (!Nativo.ready || Intro.drawn == 0L) return false
        val hace = SystemClock.uptimeMillis() - Intro.drawn
        return if (revela()) vistos and 3 == 3 || hace > 400 else !Bienvenida.fresh() || Ventanas.stack.isNotEmpty() || hace > 900
    }
    fun paso(ns: Long) {
        val r = rel ?: return; val ob = o ?: return
        if (!Cuadros.toca(ns)) return
        try {
            val dt = if (ant == 0L) 0f else (ns - ant) / 1e9f; ant = ns; if (empezo == 0L) empezo = ns
            if (v0 == 0L && ns - empezo > 2_500_000_000L) v0 = ns   // (la capa no ha llegado a salir: se sigue sin ella)
            if (destapada != 0L) r.quitada(ns)
            val v = segundos(ns); val g = croquis(v); val antes = r.fase; val rv = revela()
            if (antes == Relevo.Fase.CORRE && !rv) { como = "corta"; acaba(); return }
            if (g !== ob.g) ob.ajusta(g)
            if ((faltaCara || faltaDisco) && ob.t < .9f) pin?.let { completa(it) }
            pin?.let { it.g = g; it.col = pintura(v) }
            val lis = lista(); if (lis && Intro.ready < 0) Intro.ready = Intro.now()
            val f = r.paso(ns, v, lis, novaEsta || !Mascota.on() || !MascotaGL.vale, rv && !quieta) { haz(it) }
            if (f != antes) pasa(f, v)
            when (f) {
                Relevo.Fase.ESPERA -> return
                Relevo.Fase.ENSAYO -> { peorEnsayo = max(peorEnsayo, dt); oe?.let { it.pon(r.momento, v + r.momento); obra = it; visible = ee } }
                Relevo.Fase.FIN -> { acaba(); return }
                else -> { if (f == Relevo.Fase.CORRE) { cuadros++; if (f == antes) peor = max(peor, dt) }; obra = if (r.velo) null else ob; visible = esc }
            }
            if (r.velo) { if (Mascota.candil != null) Mascota.candil = null } else candil(ob)
            val osc = if (f == Relevo.Fase.VELO) r.u < .5f else if (f == Relevo.Fase.CORRE) ob.luz < .5f else true
            if (osc != oscura) { oscura = osc; Nativo.barras() }
            telon?.let { t -> if (f == Relevo.Fase.VELO) { val x = sale(r.u); t.alpha = 1f - x; if (!quieta) { t.scaleX = 1f + .07f * x; t.scaleY = t.scaleX } }; t.invalidate() }
            tic.longValue = ns; Snapshot.sendApplyNotifications()
        } catch (t: Throwable) { Nativo.note("entrada $id: $t"); como = "$t"; acaba() }
    }
    private fun pasa(f: Relevo.Fase, v: Float) {
        when (f) {
            Relevo.Fase.ENSAYO -> { tLista = v; monta(); val x = Oberturas.de(id)!!; x.prepara(o!!.g); x.pon(x.t0, .6f); x.suelta(.6f); oe = x; ee = Escenografia.de(x, pin!!, tipo) }
            Relevo.Fase.PULSO -> { if (tLista == 0f) tLista = v; monta(); oe = null; ee = null }
            Relevo.Fase.QUITA -> { val c = capa; if (c != null) c.destapa() else destapada = ant }
            Relevo.Fase.CORRE -> { capa?.quita(); tCorre = v; como = "abre"; Intro.leave = Intro.now(); Intro.fast = rel?.tocada == true }
            Relevo.Fase.VELO -> { capa?.quita(); tCorre = v; como = "velo"; Intro.leave = Intro.now(); Intro.fast = rel?.tocada == true; telon?.setLayerType(View.LAYER_TYPE_HARDWARE, null) }
            else -> {}
        }
    }
    /** Lo que se pinta de más, preparado (todavía a oscuras). */
    private fun monta() {
        if (esc != null) return
        val ob = o ?: return; val p = Pinceles(d); val v = segundos(ant); val tf = tipo ?: telon?.context?.let { letra(it) }; p.g = ob.g; p.col = pintura(v); p.conNova = Mascota.on(); p.esquina = 5f * UiState.look.round
        FundaDibujo.cara = null; FundaDibujo.disco = null; faltaCara = id == "funda"; faltaDisco = faltaCara; completa(p)
        pin = p; esc = Escenografia.de(ob, p, tf)
    }
    private fun haz(m: Marca) {
        when (m.que) {
            Que.CARA -> Mascota.pide { it.pon(Cara.valueOf(m.cual), m.dura) }
            Que.GESTO -> Mascota.pide { it.haz(Gesto.valueOf(m.cual)) }
            Que.MIRA -> Mascota.pide { it.mira(m.x, m.y, m.dura) }
            Que.SUCESO -> if (m.cual == "SALUDA") Mascota.saludo() else Mascota.pasa(Suceso.valueOf(m.cual))
            Que.FRASE -> callada = false
        }
    }
    private fun candil(ob: Obertura) {
        val c = Mascota.candil ?: Mascota.Candil(); c.suelo = ob.suelo; c.claridad = ob.claridad; c.color = ob.color; c.cuerpo = ob.cuerpo; c.ojos = ob.ojos; c.modo = ob.modo; c.x = ob.sigueX; c.y = ob.sigueY; c.sigue = ob.sigue; Mascota.candil = c
    }
    // ---- para «Funda»: la portada de la primera de «Para ti hoy» y el disco con lo que suena, pintados una vez (y otra si su foto llega tarde)
    private var faltaCara = false; private var faltaDisco = false
    private fun hay(u: String) = u.isEmpty() || UiState.covers.containsKey(u) || UiState.covers.containsKey("$u|L")
    private fun caras(): Boolean = UiState.fundas.firstOrNull()?.caras.orEmpty().take(4).all { hay(it.str("u")) }
    private fun portada(): Boolean = Bar.track.let { t -> t == null || hay(t.id) || Lib.byId(t.id)?.let { Lib.coverFile(it) } == null }
    private fun completa(p: Pinceles) {
        try {
            if (faltaCara && (FundaDibujo.cara == null || caras())) { cara(p); faltaCara = !caras() }
            if (faltaDisco && (FundaDibujo.disco == null || portada())) { disco(p); faltaDisco = !portada() }
        } catch (t: Throwable) { faltaCara = false; faltaDisco = false; Nativo.note("la funda: $t") }
    }
    private fun disco(p: Pinceles) { val e = etiqueta; FundaDibujo.disco = if (e == null) null else FundaDibujo.vinilo((.82f * p.g.D * d).roundToInt().coerceIn(64, 1600), d, p.col.a, e) }
    private fun cara(p: Pinceles) {
        val f = UiState.fundas.firstOrNull(); val px = (p.g.aw * d).roundToInt().coerceIn(64, 900)
        if (f != null) {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val m = px / 2f
            if (f.caras.size >= 4) for (i in 0..3) { c.save(); c.translate(m * (i % 2), m * (i / 2)); cara(c, f.caras[i], m, 22f * d); c.restore() } else cara(c, f.caras.firstOrNull(), px.toFloat(), 50f * d)
            FundaDibujo.cara = b
        } else FundaDibujo.cara = null
    }
    private fun cara(c: Canvas, q: JSONObject?, l: Float, letra: Float) {
        val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); val u = q.str("u"); val b = (UiState.covers["$u|L"] ?: UiState.covers[u])?.asAndroidBitmap()
        if (b != null) { val n = min(b.width, b.height); val x = (b.width - n) / 2; val y = (b.height - n) / 2; c.drawBitmap(b, android.graphics.Rect(x, y, x + n, y + n), android.graphics.RectF(0f, 0f, l, l), pt); return }
        val h = q.num("h", 280f); pt.shader = android.graphics.LinearGradient(0f, 0f, l, l, hsl(h, .75f, .5f).toArgb(), hsl(h + 60f, .7f, .26f).toArgb(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, l, l, pt)
        val z = hsl(h + 40f, .9f, .7f, .9f).toArgb(); pt.shader = RadialGradient(.3f * l, .25f * l, 1.03f * l, intArrayOf(z, z and 0xFFFFFF, z and 0xFFFFFF), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, l, l, pt)
        pt.shader = null; pt.color = -1; pt.typeface = tipo; pt.textSize = letra * UiState.look.tk; pt.textAlign = Paint.Align.CENTER; c.drawText(q.str("i").ifEmpty { "♪" }, l / 2, l / 2 - (pt.ascent() + pt.descent()) / 2, pt)
    }

    // ---- lo que se pinta de más, en sus tres láminas
    private val velo = Paint(); private val claro = 0x0006050B
    private fun con(al: Float): Int = claro or ((cl(al) * 255f + .5f).toInt() shl 24)
    /** Detrás del plato: lo oscuro, que se abre, y lo que va en el suelo. ([w] × [h]: la pantalla, en píxeles.) */
    fun pintaFondo(c: Canvas, w: Float, h: Float) {
        val ob = obra ?: return; val e = visible ?: return; val luz = if (UiState.look.light && ob.foco1 <= 0f) ob.luz * ob.luz else ob.luz   // (en claro, un poco de luz ya es mucha)
        if (ob.foco1 > 0f) {
            val x = con(1f - luz); velo.shader = RadialGradient(ob.focoX * d, ob.focoY * d, ob.foco1 * d, intArrayOf(x, x, FONDO), floatArrayOf(0f, min(.999f, ob.foco0 / ob.foco1), 1f), Shader.TileMode.CLAMP); velo.color = -1; c.drawRect(0f, 0f, w, h, velo)
        } else if (luz < 1f) { velo.shader = null; velo.color = con(1f - luz); c.drawRect(0f, 0f, w, h, velo) }
        c.save(); c.scale(d, d); try { e.detras(c) } catch (ignored: Throwable) { }; c.restore()
    }
    /** Encima del plato y detrás de Nova. ([ox], [oy]: dónde empieza en la pantalla lo que la pinta.) */
    fun pintaMedio(c: Canvas, ox: Float, oy: Float) { if (obra == null) return; val e = visible ?: return; c.save(); c.translate(-ox, -oy); c.scale(d, d); try { e.medio(c) } catch (ignored: Throwable) { }; c.restore() }
    /** Por delante de todo (y todo, cuando en vez de abrirse se desvanece). */
    fun pintaDelante(c: Canvas) {
        val e = visible ?: return; val r = rel ?: return
        c.save(); c.scale(d, d); try { if (r.velo) { c.drawColor(FONDO); e.detras(c); e.medio(c) }; e.delante(c) } catch (ignored: Throwable) { }; c.restore()
    }
    /** Si ya se está abriendo sobre tu Inicio. */
    fun abriendose(): Boolean = viva && rel?.fase == Relevo.Fase.CORRE
    /** Un dedo en la pantalla: lo que quede, deprisa. Falso: que lo reciba lo de debajo (cuando ya casi está). */
    fun toque(): Boolean { val r = rel ?: return false; val ob = o; if (r.fase == Relevo.Fase.VELO || (r.fase == Relevo.Fase.CORRE && ob != null && ob.t > .72f * ob.dura)) return false; r.toca(); return true }

    // ---- y acabar
    /** Se acaba aquí: todo en su sitio y nada de más. */
    fun acaba() {
        if (rel == null) return
        val g = cambio.g1; val p = cambio.p1; val visto = vistos and 3 == 3 && revela()
        rel?.acaba(); rel = null; o = null; obra = null; visible = null; pin = null; esc = null; oe = null; ee = null; etiqueta = null; FundaDibujo.cara = null; FundaDibujo.disco = null; ponDormida(null)
        Mascota.candil = null; callada = false; viva = false; oscura = false; tic.longValue++; Snapshot.sendApplyNotifications()
        capa?.quita(); capa = null; telon = null; val f = alAcabar; alAcabar = {}; f(); Nativo.barras()
        // lo de la próxima vez
        val k = clave; main.postDelayed({ if (visto) { val s = "$k|${g.texto()}"; if (Prefs.str("entradaSitio", "") != s) Prefs.set("entradaSitio", s) }; val s = p.texto(); if (Prefs.str("entradaColores", "") != s) Prefs.set("entradaColores", s) }, 1200)
        val l = ArrayList(pend); pend.clear(); for ((ms, q) in l) main.postDelayed({ q() }, ms)
    }
    /** Lo que puede esperar a que Órbita se haya abierto del todo (y [ms] más). */
    fun despues(ms: Long = 0L, r: () -> Unit) { if (rel != null) pend.add(ms to r) else main.postDelayed({ r() }, ms) }
    suspend fun espera(ms: Long = 0L) { while (rel != null) delay(120); if (ms > 0) delay(ms) }

    fun info(): JSONObject {
        fun r2(x: Float) = (x * 100).roundToInt() / 100.0
        return JSONObject().put("id", id).put("como", como).put("fase", rel?.fase?.name ?: "").put("t", r2(o?.t ?: 0f)).put("v", r2(if (rel != null) segundos(ant) else 0f)).put("lista", r2(tLista)).put("corre", r2(tCorre))
            .put("cuadros", cuadros).put("peor", (peor * 1000).roundToInt()).put("peorEnsayo", (peorEnsayo * 1000).roundToInt()).put("vistos", vistos).put("nova", novaEsta).put("bolsa", Prefs.str("entradaBolsa", ""))
    }
}

/** La lámina de delante: lo que en la entrada va por encima de todo. También recibe el toque que la acelera. */
@SuppressLint("ViewConstructor")
internal class Telon(ctx: Context) : View(ctx) {
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(c: Canvas) { Estreno.pintaDelante(c) }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean = e.actionMasked != MotionEvent.ACTION_DOWN || Estreno.toque()
}

// ================================================================ lo de tu Inicio que la sigue
private class SuSitio { var x = 0f; var y = 0f; val p = Postura() }
/** Una cosa de tu Inicio que llega con la entrada. [funda]: la primera de «Para ti hoy», que en una de ellas llega volando. */
@Composable
internal fun Modifier.pieza(funda: Boolean = false): Modifier {
    val s = remember { if (Estreno.esperando) SuSitio() else null } ?: return this
    val d = LocalDensity.current.density
    return onGloballyPositioned { c -> val q = c.positionInWindow(); s.x = (q.x + c.size.width / 2f) / d; s.y = (q.y + c.size.height / 2f) / d; if (funda) { s.x = q.x / d + 68f; s.y = q.y / d + 68f; Estreno.sitioFunda(s.x, s.y, 136f) } }
        .graphicsLayer {
            Estreno.tic.longValue; val o = Estreno.obra ?: return@graphicsLayer; val p = s.p
            if (funda) o.primera(s.x, s.y, p) else o.pieza(s.x, s.y, p)
            compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = p.alfa.coerceIn(0f, 1f); translationX = p.dx * d; translationY = p.dy * d; scaleX = p.sx; scaleY = p.sy; rotationZ = p.giro
        }
}

// La página de tu Inicio, mientras se abre Órbita, es más alta que su hueco: Nova salta por encima de la hora, y las fundas llegan
// hasta la barra de abajo aunque aún esté subiendo. Al acabar, su hueco y nada más (y nada se mueve de su sitio).
/** Por fuera del que la desliza: el hueco, más grande; de lo de abajo se ve hasta donde va la barra. */
internal fun Modifier.holgada(): Modifier = layout { m, c ->
    val a = Estreno.sobra(true, density); val q = m.measure(Constraints.fixed(c.maxWidth, c.maxHeight + a + Estreno.sobra(false, density))); layout(c.maxWidth, c.maxHeight) { q.place(0, -a) }
}.drawWithContent {
    if (!Estreno.viva) drawContent() else {
        Estreno.tic.longValue; val o = Estreno.obra
        clipRect(top = if (o == null) Estreno.sobra(true, density).toFloat() else 0f, bottom = size.height - Estreno.sobra(false, density) * (o?.barra ?: 1f).coerceIn(0f, 1f)) { this@drawWithContent.drawContent() }
    }
}
/** Y por dentro: lo mismo, en blanco, arriba y abajo de lo que lleva. */
internal fun Modifier.holgura(): Modifier = layout { m, c -> val a = Estreno.sobra(true, density); val q = m.measure(c); layout(q.width, q.height + a + Estreno.sobra(false, density)) { q.place(0, a) } }

/** El día, en grande: letra a letra (cada una llega por su cuenta al abrir Órbita) y con un solo degradado. */
@Composable
internal fun DiaGrande(texto: String, tope: Float, sitio: Float, sk: Skin) {
    val p = sk.pal; val d = LocalDensity.current.density; val fr = LocalFontFamilyResolver.current; val ctx = LocalContext.current
    val tf = remember(sk.display, sk.displayWeight) { (try { fr.resolve(sk.display, sk.displayWeight).value as? Typeface } catch (t: Throwable) { null }) ?: try { ResourcesCompat.getFont(ctx, if (sk.titles == "limpia") R.font.figtree_800 else if (sk.titles == "retro") R.font.plexmono_600 else R.font.unbounded_900) } catch (t: Throwable) { null } }
    val l = remember(texto, tf) { Letrero(texto, tf) }; val tam = if (l.ancho * tope > sitio) sitio / l.ancho * .995f else tope
    val gr = remember(l, p.fg, p.accent, p.accent2) { l.colores(p.fg.toArgb(), p.accent.toArgb(), p.accent2.toArgb()) }; val pt = remember { Paint(Paint.ANTI_ALIAS_FLAG) }; val q = remember { Postura() }; val esta = remember { FloatArray(1) }
    Spacer(Modifier.semantics { heading(); contentDescription = texto }.size((l.ancho * tam).dp, (.98f * tam).dp).onGloballyPositioned { c -> val o = c.positionInWindow(); esta[0] = o.x / d; Estreno.sitioDia((o.x + c.size.width / 2f) / d, (o.y + c.size.height / 2f) / d, l.ancho * tam, tam) }
        .drawBehind {
            Estreno.tic.longValue; val o = Estreno.obra; pt.shader = gr; val cy = .49f * tam
            drawIntoCanvas { z ->
                val c = z.nativeCanvas; c.save(); c.scale(d, d); if (o?.brota == true) c.clipRect(-tam, -tam, l.ancho * tam + tam, 2 * cy)
                for (i in 0 until l.n) {
                    if (texto[i].isWhitespace()) continue
                    val x = l.centro(i) * tam; if (o == null) q.pon() else o.letra(i, l.n, esta[0] + x, q)
                    if (q.alfa > .003f) { pt.alpha = (255 * q.alfa.coerceIn(0f, 1f) + .5f).toInt(); l.pinta(c, i, x + q.dx, cy + q.dy, tam, q.sx, q.sy, q.giro, pt) }
                }
                c.restore()
            }
        })
}

// ================================================================ cuál sale
/**
 * 9.0 · Las ocho animaciones con las que se abre Órbita. Cada vez sale una distinta: al azar, sin repetir ninguna hasta que
 * han salido todas ([Baraja]); o siempre la misma, si se elige una en Ajustes › Aspecto; o ninguna.
 */
internal object Entradas {
    val TODAS = listOf("gota" to "Gota", "luz" to "Luz", "funda" to "Funda", "letras" to "Letras", "planeta" to "Planeta", "onda" to "Onda", "barras" to "Barras", "amanecer" to "Amanecer")
    val OPCIONES = listOf("azar" to "Al azar") + TODAS + listOf("no" to "Ninguna")
    /** Lo elegido: «azar», una de ellas o «no». */
    fun elegida(): String = if (Prefs.bool("introOff", false)) "no" else Prefs.str("entrada", "azar").let { v -> if (TODAS.any { it.first == v }) v else "azar" }
    fun elige(v: String) { if (OPCIONES.none { it.first == v }) return; Prefs.set("introOff", v == "no"); if (v != "no") Prefs.set("entrada", v); Ver.bump() }
}
