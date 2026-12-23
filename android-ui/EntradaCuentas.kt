package __PACKAGE__

import __PACKAGE__.Compas.VUELTA
import __PACKAGE__.Compas.aplasta
import __PACKAGE__.Compas.arranca
import __PACKAGE__.Compas.azar
import __PACKAGE__.Compas.bote
import __PACKAGE__.Compas.cl
import __PACKAGE__.Compas.llega
import __PACKAGE__.Compas.mez
import __PACKAGE__.Compas.sale
import __PACKAGE__.Compas.sua
import __PACKAGE__.Compas.tr
import __PACKAGE__.Compas.vuela
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * 9.0 · Las ocho animaciones con las que se abre Órbita: aquí, solo sus cuentas (sin nada de Android: las prueba
 * pruebas/entrada en el ordenador). Las dibuja EntradaDibujos.kt y las lleva Estreno.kt.
 *
 * Cada una tiene dos partes. Mientras Órbita se prepara, a oscuras, una escena que puede durar lo que haga falta (una gota
 * que cae, las letras dando vueltas): su reloj es [Obertura.v]. Cuando todo está listo se suelta, y corre [Obertura.t] hasta
 * [Obertura.dura]: acaba exactamente en tu Inicio, porque lo que se mueve son las cosas de verdad, no un dibujo.
 */
internal object Compas {
    const val VUELTA = 6.2831855f
    fun cl(v: Float): Float = if (v < 0f) 0f else if (v > 1f) 1f else v
    fun tr(t: Float, a: Float, b: Float): Float = cl((t - a) / (b - a))
    fun mez(a: Float, b: Float, v: Float): Float = a + (b - a) * v
    fun sale(v: Float): Float { val u = 1f - v; return 1f - u * u * u }
    fun sua(v: Float): Float = v * v * (3f - 2f * v)
    /** Un número cualquiera de 0 a 1, siempre el mismo para el mismo [n]. */
    fun azar(n: Int): Float { val s = sin(n * 127.1 + 11.7) * 43758.5453; return (s - floor(s)).toFloat() }
    /** Un bote: sale de cero, se pasa y vuelve. */
    fun bote(t: Float, w: Float, f: Float): Float = if (t <= 0f) 0f else exp(-f * t) * sin(w * t)
    /** Llega a su sitio pasándose un poco. */
    fun llega(t: Float, w: Float, f: Float): Float = if (t <= 0f) 0f else 1f - exp(-f * t) * cos(w * t)
    /** Arranca de parado y llega sin pasarse. */
    fun arranca(t: Float, k: Float): Float = if (t <= 0f) 0f else 1f - (1f + k * t) * exp(-k * t)
    /** El golpe al caer: sigue con el estirón [e] que traía. */
    fun aplasta(g: Float, e: Float = .1f, k: Float = .5f): Float = exp(-7f * g) * (e * cos(16f * g) - k * sin(16f * g))
    /** De [a] a [b] saliendo con la velocidad [va] que llevaba y llegando parado. */
    fun vuela(u: Float, a: Float, va: Float, b: Float): Float { val c = u * u; val d = c * u; return (2 * d - 3 * c + 1) * a + (d - 2 * c + u) * va + (3 * c - 2 * d) * b }
    /** Por los puntos [p] (cuándo y cuánto, seguidos). */
    fun curva(t: Float, p: FloatArray): Float { var i = 2; while (i < p.size) { if (t < p[i]) return mez(p[i - 1], p[i + 1], tr(t, p[i - 2], p[i])); i += 2 }; return p[p.size - 1] }
}

/** Dónde está cada cosa en tu Inicio, en dp desde la esquina de arriba de la pantalla ([W] × [H]). */
internal class Croquis(
    val W: Float, val H: Float,
    /** El disco: su centro y lo que mide. */
    val cx: Float, val cy: Float, val D: Float,
    /** Nova: a qué altura está su centro y lo que mide su lienzo. Lo que mide la escena de alto. */
    val ny: Float, val N: Float, val al: Float,
    /** La portada de la primera funda de «Para ti hoy»: su centro y lo que mide. */
    val ax: Float, val ay: Float, val aw: Float,
    /** El día: su centro, su ancho y el tamaño de su letra. */
    val dx: Float, val dy: Float, val dw: Float, val df: Float
) {
    /** El radio del cuerpo de Nova. */
    val r: Float = N / 4.7f
    private fun todo() = floatArrayOf(W, H, cx, cy, D, ny, N, al, ax, ay, aw, dx, dy, dw, df)
    fun texto(): String = todo().joinToString(" ") { ((it * 10f).roundToInt() / 10f).toString() }
    fun hacia(o: Croquis, u: Float): Croquis { val a = todo(); val b = o.todo(); return hecho(FloatArray(a.size) { if (u >= 1f) b[it] else mez(a[it], b[it], u) }) }
    companion object {
        private fun hecho(a: FloatArray) = Croquis(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8], a[9], a[10], a[11], a[12], a[13], a[14])
        /** Lo que se guardó la última vez (nada, si no está entero o no tiene sentido). */
        fun lee(s: String): Croquis? {
            val a = s.split(' ').map { it.toFloatOrNull() ?: return null }
            if (a.size != 15 || a.any { !it.isFinite() || it <= 0f || it > 6000f } || a[2] > a[0] || a[3] > a[1]) return null
            return hecho(a.toFloatArray())
        }
        /** Antes de haberlo visto nunca: con las mismas cuentas que hace Inicio al colocarse. [arriba]: lo que ocupa la barra de estado. */
        fun de(W: Float, H: Float, arriba: Float, limpia: Boolean, tk: Float = 1f): Croquis {
            val alto = H - arriba; val e = if (limpia) (alto - 366f).coerceIn(196f, 430f) else (alto * .275f).coerceIn(150f, 300f)
            val f = if (limpia) min(64f, .083f * alto) else min(50f, .064f * alto); val y0 = arriba + (if (limpia) 14f else 52f)
            val y = y0 + .98f * f + (if (limpia) 0f else 14f + 23f * tk); val nova = if (limpia) min(1.2f * e, 1.12f * W) else 1.5f * e
            val fundas = y + e + 210f + .11f * alto
            return Croquis(W, H, W / 2, y + .665f * e, if (limpia) min(1.24f * W, 1.62f * e) else min(.96f * W, 1.62f * e), y + e * (if (limpia) 1.035f else 1.12f) - nova / 2, nova, e,
                88f, (if (limpia) H + 90f else fundas), 136f, 20f + min(W - (if (limpia) 92f else 40f), 5.4f * f) / 2, y0 + .49f * f, min(W - (if (limpia) 92f else 40f), 5.4f * f), f)
        }
    }
}

/** Cómo está una cosa: cuánto se ve, cuánto se aparta de su sitio (dp), su tamaño y cuánto se tuerce (grados). */
internal class Postura {
    var alfa = 1f; var dx = 0f; var dy = 0f; var sx = 1f; var sy = 1f; var giro = 0f
    fun pon(alfa: Float = 1f, dx: Float = 0f, dy: Float = 0f, sx: Float = 1f, sy: Float = sx, giro: Float = 0f): Postura { this.alfa = alfa; this.dx = dx; this.dy = dy; this.sx = sx; this.sy = sy; this.giro = giro; return this }
}
/** Algo plano que vuela: dónde está su centro, lo que mide y cómo está vuelto (grados). */
internal class Volante { var alfa = 0f; var x = 0f; var y = 0f; var lado = 1f; var ladea = 0f; var cabecea = 0f; var giro = 0f }

internal enum class Que { CARA, GESTO, MIRA, SUCESO, FRASE }
/** Lo que pasa en un momento de la entrada: una cara de Nova, un gesto, adónde mira, un golpe; o que dice su frase. */
internal class Marca(val t: Float, val que: Que, val cual: String = "", val dura: Float = 0f, val x: Float = 0f, val y: Float = 0f)
private fun cara(t: Float, c: String, dura: Float) = Marca(t, Que.CARA, c, dura)
private fun mira(t: Float, x: Float, y: Float, dura: Float) = Marca(t, Que.MIRA, "", dura, x, y)
private fun golpe(t: Float) = Marca(t, Que.SUCESO, "GOLPE_FUERTE")
private fun frase(t: Float) = Marca(t, Que.FRASE)
private fun saluda(t: Float) = Marca(t, Que.SUCESO, "SALUDA")

// ================================================================ lo que tienen todas
internal abstract class Obertura(val id: String, val dura: Float, val minimo: Float, vararg val guion: Marca) {
    var g: Croquis = Croquis.de(393f, 851f, 40f, false); private set
    /** El momento en que está (parado en [t0] hasta que se suelta) y los segundos que hace que se ve. */
    var t = 0f; private set
    var v = 0f; private set
    open val t0: Float get() = 0f
    /** Los segundos [v] que llevaba al soltarla: desde entonces no empieza nada nuevo de lo que se ve a oscuras. */
    var vs = Float.MAX_VALUE; private set
    /** Los segundos [v] de cuando la entrada vaya por [u]. */
    protected fun ve(u: Float): Float = v + (u - t)

    // lo que hace cada cosa de tu Inicio en este momento
    val nova = Postura()
    /** La luz que deja Nova en el suelo, lo clara que se ve y su color; y si está a oscuras, su cuerpo y sus ojos. */
    var suelo = 1f; protected set
    var claridad = 1f; protected set
    var color = 1f; protected set
    var cuerpo = 1f; protected set
    var ojos = 1f; protected set
    /** Qué hace mientras: 0 tranquila, 4 dormida, -1 lo suyo. */
    var modo = 0; protected set
    /** Adónde mira, si sigue algo con los ojos. */
    var sigue = false; protected set
    var sigueX = 0f; protected set
    var sigueY = 0f; protected set
    /** El plato: cuánto se ve, cuánto bota, por dónde está recortado (el radio de lo que se ve, o -1; y el del hueco de en medio) y a cuánto gira. */
    var plato = 1f; protected set
    var platoY = 0f; protected set
    var corte = -1f; protected set
    var hueco = 0f; protected set
    var giro = 1f; protected set
    /** La barra de abajo: de 0 (fuera) a 1. */
    var barra = 1f; protected set
    /** La luz del fondo: cuánta, y si se abre en círculo, desde dónde y entre qué radios se apaga ([foco1] 0: entera). */
    var luz = 1f; protected set
    var focoX = 0f; protected set
    var focoY = 0f; protected set
    var foco0 = 0f; protected set
    var foco1 = 0f; protected set
    /** Cuánto se aparta el vinilo que asoma de la primera funda. */
    var vinilo = 0f; protected set
    /** Si las letras del día salen de detrás de su renglón. */
    open val brota: Boolean get() = false
    /** Si salen las letras de ÓRBITA. */
    open val nombre: Boolean get() = false

    open fun prepara(g: Croquis) { this.g = g; vs = Float.MAX_VALUE; pon(t0, 0f) }
    /** Cambia dónde está cada cosa sin perder el momento (la primera imagen iba con lo de la última vez). */
    fun ajusta(g: Croquis) { this.g = g; pon(t, v) }
    fun pon(t: Float, v: Float) { this.t = t; this.v = v; modo = if (t >= dura) -1 else 0; cuadro() }
    /** Órbita ya está lista: a qué momento salta (el mismo que se estaba viendo). */
    open fun suelta(v: Float): Float { vs = v; return t0 }
    protected abstract fun cuadro()
    /** Lo que hace la cosa que tiene su centro en ([x], [y]). */
    abstract fun pieza(x: Float, y: Float, o: Postura)
    /** Y la primera funda de «Para ti hoy». */
    open fun primera(x: Float, y: Float, o: Postura) = pieza(x, y, o)
    /** La letra [i] de las [n] del día, que tiene su centro en [x]. */
    abstract fun letra(i: Int, n: Int, x: Float, o: Postura)
    /** La letra [i] de ÓRBITA: dónde está su centro y su tamaño (1: el del día). */
    open fun suNombre(i: Int, o: Postura) { o.pon(0f) }
    /** La barra del plato que está en el ángulo [a]: cuánto se ve y cuánto sube de más. */
    abstract fun aguja(a: Float, o: FloatArray)

    // ---------------------------------------------------------------- lo que comparten
    /** Nova, a [y] de su sitio, con el tamaño [s] y estirada [est] (los pies no se despegan). */
    protected fun ponNova(y: Float, s: Float, est: Float = 0f, alfa: Float = 1f, dx: Float = 0f, giro: Float = 0f) { val sy = s * (1f + est); nova.pon(alfa, dx, y + g.r * (s - sy), s * (1f - est * .55f), sy, giro) }
    protected fun sube(t: Float): Float = sale(cl(t / .5f))
    protected fun abre(x: Float, y: Float, r0: Float, r1: Float) { focoX = x; focoY = y; if (r0 > 1.05f * hypot(max(x, g.W - x), max(y, g.H - y))) { foco0 = 0f; foco1 = 0f } else { foco0 = max(0f, r0); foco1 = max(1f, r1) } }
    protected fun alzada(t: Float, o: Postura, y: Float = 26f) { o.pon(tr(t, 0f, .22f), 0f, (1f - llega(t, 9f, 7f)) * y) }
    protected fun deArriba(y: Float): Float = cl((y - g.H * .1f) / g.H)
    protected fun late(b: Float, o: FloatArray, alto: Float, f: Float, nace: Float = .05f) { o[0] = cl(b / nace); o[1] = if (b > 0f) alto * exp(-f * b) * cl(b / .012f) else 0f }
    /** De delante (0) a detrás (1) del plato. */
    protected fun detras(a: Float): Float { var d = (a - VUELTA / 4) % VUELTA; if (d < 0f) d += VUELTA; return abs(d - (if (d > VUELTA / 2) VUELTA else 0f)) / (VUELTA / 2) }
}

/** Las que acaban cayendo en el disco: rebota, sale una onda, se levantan las barras y sube todo lo demás. */
internal abstract class ConCaida(id: String, dura: Float, minimo: Float, private val tCae: Float, private val golpe: Float, vararg guion: Marca) : Obertura(id, dura, minimo, *guion) {
    /** Los segundos que hace que cayó. */
    val caida0: Float get() = t - tCae
    protected fun cae() { val q = t - tCae; platoY += bote(q, 19f, 8f) * golpe; barra = sube(q - .1f) }
    override fun pieza(x: Float, y: Float, o: Postura) = alzada(t - tCae - .06f - .4f * deArriba(y), o)
    override fun letra(i: Int, n: Int, x: Float, o: Postura) { val b = t - tCae - .06f - i * .035f; val k = 1f - llega(b, 12f, 7f); o.pon(tr(b, 0f, .12f), 0f, k * 40f, giro = k * -10f) }
    override fun aguja(a: Float, o: FloatArray) = late(t - tCae - .02f - .1f * abs(sin(a)), o, 3f, 6f)
}

// ================================================================ 1 · la gota
/** Cae una gota, el agua se levanta con Nova encima, y al caer ella la onda enciende todo. */
internal class EnGota : Obertura("gota", 2.8f, .35f, cara(.62f, "ASOMBRO", .9f), golpe(1.27f), cara(1.27f, "FELIZ", 2.4f), frase(1.5f), saluda(1.62f)) {
    override val t0 get() = .14f
    val tI = .5f; val tJ = .55f; val tA = .98f; val tC = .95f; val tL = 1.26f; val vel = 1250f
    /** Cuánto se aparta Nova de su sitio y su tamaño, encima del chorro. */
    fun alto(q: Float): Float = if (q < tA) { val u = 1f - tr(q, tJ, tA); mez(g.cy - g.ny, -.4f * g.al, 1f - u * u) } else { val w = tr(q, tA, tL); -.4f * g.al * (1f - w * w) }
    fun tam(q: Float): Float = mez(.15f, 1f, sua(cl(tr(q, tJ, tA) * 1.12f)))
    /** A qué altura va la gota. */
    val gotaY: Float get() { val u = t / tI; return mez(-40f, g.cy - 8f, u * u) }
    override fun cuadro() {
        val q = t - tL; val u = tr(t, tJ, tA)
        if (t > tJ) ponNova(alto(t), tam(t), if (q < 0f) .2f * (1f - u) + .1f * tr(t, tA, tL) else aplasta(q), tr(t, tJ, tJ + .07f)) else nova.pon(0f, sx = .15f)
        suelo = tr(t, tL - .12f, tL); val R = q * vel
        plato = if (q < 0f) 0f else 1f; corte = if (q < 0f) 0f else if (R * .8f > g.D / 2) -1f else R * .8f; platoY = bote(q, 20f, 8f) * 9f
        luz = tr(q, 0f, .05f); abre(g.cx, g.cy, R - 90f, R + 130f); barra = sube(q - (g.H - 60f - g.cy) / vel)
    }
    private fun ola(x: Float, y: Float): Float = t - tL - .05f - hypot((x - g.cx) * .7f, y - g.cy) / vel
    override fun pieza(x: Float, y: Float, o: Postura) { val s = ola(x, y); o.pon(tr(s, 0f, .16f), 0f, if (s < 0f) 0f else sign(y - g.cy) * 24f * exp(-6f * s) * cos(13f * s)) }
    override fun letra(i: Int, n: Int, x: Float, o: Postura) { val s = ola(x, g.dy); if (s < 0f) o.pon(0f) else o.pon(tr(s, 0f, .14f), 0f, -30f * exp(-5.4f * s) * cos(13f * s), giro = (if (i % 2 == 1) 7f else -7f) * exp(-6f * s) * sin(12f * s)) }
    override fun aguja(a: Float, o: FloatArray) { val b = t - tL - g.D * .53f / vel; late(b, o, 3.4f, 5.5f); o[1] *= abs(cos(11f * b)) }
}

// ================================================================ 2 · la luz
/** A oscuras solo se le ven los ojos; da dos palmadas y se enciende todo. */
internal class EnLuz : Obertura("luz", 3f, 1f, mira(.95f, 0f, 0f, 2f), cara(1.04f, "PICARA", .6f), Marca(1.04f, Que.GESTO, "PALMAS"), cara(1.66f, "FELIZ", 2.4f), frase(1.9f), saluda(2.25f)) {
    override val t0 get() = .95f
    val p1 = 1.335f; val p2 = 1.63f; private val vel = 1500f
    /** De dónde sale la luz: de sus manos. */
    val mano: Float get() = g.ny + g.r * .3f
    override fun cuadro() {
        val q = t - p2; ponNova(0f, 1f, alfa = tr(t, 1f, 1.02f)); ojos = tr(t, 1.03f, 1.09f)
        val x = .05f * tr(t, 1.03f, 1.25f) + .33f * sua(tr(t, 1.1f, 1.3f)) + .5f * cl((t - p1) / .03f) * exp(-8f * max(0f, t - p1)); cuerpo = mez(x, 1f, tr(q, -.02f, .03f))
        plato = sua(tr(q, .03f, .24f)); platoY = bote(q, 19f, 9f) * 6f; giro = sua(cl(q / 1.1f)); luz = tr(q, 0f, .04f); abre(g.cx, mano, q * vel - 200f, q * vel + 60f); barra = sube(q - .4f)
    }
    override fun pieza(x: Float, y: Float, o: Postura) { val s = t - p2 - .06f - hypot((x - g.cx) * .7f, y - mano) / vel * 1.5f; o.pon(tr(s, 0f, .2f), sx = mez(.93f, 1f, llega(s, 12f, 8f))) }
    private val tubo = floatArrayOf(0f, 0f, .05f, .9f, .11f, .28f, .17f, .95f, .22f, .7f, .3f, 1f)
    override fun letra(i: Int, n: Int, x: Float, o: Postura) { o.pon(Compas.curva(t - p2 - .12f - .24f * azar(i + 3), tubo)) }
    override fun aguja(a: Float, o: FloatArray) { val s = t - p2 - .1f - .42f * detras(a); o[0] = cl(s / .05f); o[1] = if (s > 0f) 3.2f * cl(s / .05f) * exp(-6.5f * s) else 0f }
}

// ================================================================ 3 · la funda
/** El disco sale de su funda y vuela al plato; la funda se va a su sitio, en «Para ti hoy», y Nova salta encima. */
internal class EnFunda : ConCaida("funda", 2.9f, .35f, 1.6f, 12f,
    cara(.2f, "CURIOSA", .8f), mira(.62f, 3f, -1.2f, .8f), cara(.62f, "ASOMBRO", .8f), mira(1.3f, 0f, -2f, .3f), golpe(1.61f), cara(1.61f, "RISA", 1.4f), frase(1.9f), saluda(2.12f)) {
    override val t0 get() = .2f
    val tV = .92f; val tP = 1.44f; private val tS = 1.18f; private val tN = 1.6f
    val tapa = Volante(); val disco = Volante()
    /** Lo que mide la funda, y el brillo que la cruza (de 0 a 1). */
    val S: Float get() = min(g.W * .62f, g.H * .36f)
    var lustre = 0f; private set
    override fun cuadro() {
        val (W, H) = g.W to g.H; val cx = g.cx; val cy = g.cy; val ny = g.ny; val r = g.r; val q = t - tP; val s0 = S; val sy0 = ny - r * .1f + s0 / 2
        // la funda llega, flota mientras se espera, se ladea y luego se va a su sitio
        val e = sale(tr(v, 0f, .46f)); val u = sua(tr(t, tV, tP + .06f)); val fl = tr(v, .2f, 1.1f) * (1f - sua(tr(t, t0, tV))); val sinU = sin(VUELTA / 2 * u)
        val alza = 70f * (1f - e) + 5f * fl * sin(v * 2.1f); val vaiven = 6f * fl * sin(v * 1.3f)
        tapa.alfa = if (u >= 1f) 0f else tr(v, 0f, .16f); tapa.x = mez(cx - s0 * .13f * sua(tr(t, .4f, .85f)), g.ax, u); tapa.y = mez(sy0 + alza, g.ay, u) - sinU * 26f
        tapa.lado = mez(s0, g.aw, u) * mez(.9f, 1f, e); tapa.ladea = mez(mez(-46f, -14f, e) + vaiven, -180f, u); tapa.cabecea = mez(8f, 0f, u); tapa.giro = sinU * -14f + 1.4f * fl * sin(v * 1.7f)
        lustre = cl(((v - .1f) % 2.1f) / .7f).let { if (v < .1f) 0f else it }
        // el disco sale de la funda, vuela girando, se tumba en el plato y sigue con el giro que traía
        val s = sua(tr(t, .44f, .9f)); val f = sua(tr(t, tV, tP)); val pisa = bote(q, 21f, 10f) * 6f; val fr = 1f - tr(t, .44f, tP)
        disco.alfa = tr(t, .36f, .43f) * (1f - tr(q, .02f, .16f)); disco.x = mez(cx - s0 * .13f * s + s0 * .6f * s, cx, f); disco.y = mez(sy0 + alza, cy, f) - sin(VUELTA / 2 * f) * s0 * .34f + pisa
        disco.lado = mez(s0 * .95f, g.D * .82f, f); disco.ladea = mez(-14f + vaiven, 0f, f); disco.cabecea = 67f * f; disco.giro = if (q < 0f) Giro.SUENA * q - 640f * fr * fr else 0f   // (desde que cae, ya gira con el plato)
        // Nova asoma por encima; cuando el disco se le va a poner debajo se agacha, salta, y cae encima
        val j = tr(t, tS, tN); val n = t - tN; val agacha = sin(VUELTA / 2 * tr(t, tS - .17f, tS + .05f))
        ponNova(mez(r * 1.75f, r * .12f, arranca(t - .22f, 15f)) * (1f - sua(tr(t, tV, tV + .26f))) - H * .4f * j * (1f - j), 1f, if (n < 0f) -.13f * agacha + .1f * sua(j) else aplasta(n), tr(t, .2f, .34f)); suelo = tr(t, tN - .12f, tN)
        luz = .35f * sua(tr(t, t0, .6f)) + .65f * sua(tr(t, tP - .1f, tN + .3f)); vinilo = -24f * (1f - arranca(q - .1f, 13f)); plato = sua(tr(q, -.13f, .02f)); platoY = pisa; giro = if (q < 0f) 0f else 1f; cae()
    }
    /** (la que ha volado se queda en su sitio: es la primera) */
    override fun primera(x: Float, y: Float, o: Postura) { o.pon(if (tapa.alfa <= 0f && t > tV) 1f else 0f) }
    /** Lo que se ve lo que lleva escrito debajo. */
    val rotulo: Float get() = sua(tr(t, tP + .06f, tP + .36f))
}

// ================================================================ 4 · las letras
/** ÓRBITA da vueltas alrededor de una luz; de la luz sale Nova, y cada letra sale disparada hacia arriba y se vuelve el día. */
internal class EnLetras : Obertura("letras", 3.1f, .75f, cara(0f, "ASOMBRO", 1f), cara(1.5f, "FELIZ", 2.4f), mira(1.5f, -1.6f, 3f, .6f), golpe(1.66f), frase(2f), saluda(2.4f)) {
    private var suya = .35f
    override val t0 get() = suya
    override val nombre get() = true
    val tL = 1.62f; private val w0 = 6.6f; private val vuelo = .5f; private val inc = 72 / 57.29578f; private val la = -13 / 57.29578f
    /** Dónde caen los centros de las letras de ÓRBITA, en tamaños de su letra (lo mide quien las dibuja). */
    var centros = floatArrayOf(.46f, 1.37f, 2.13f, 2.63f, 3.1f, 3.83f)
    /** El camino por el que van: su radio y el centro. */
    val R: Float get() = min(g.W * .37f, g.al * .8f)
    val oy: Float get() = g.ny + g.r * .22f
    /** Dónde va la letra [i] (o un punto del camino): su sitio, si va por delante y lo cerca que está. */
    var px = 0f; private set
    var py = 0f; private set
    var pz = 0f; private set
    var pw = 1f; private set
    var ang = 0f; private set
    /** En qué momento sale disparada la letra [i]. */
    fun sale(i: Int): Float = 1.1f + i * .5f / w0
    // al pasar por la izquierda, que ya van hacia arriba, salen: por eso al soltarla se salta justo a lo que les falta para llegar
    override fun suelta(v: Float): Float { super.suelta(v); val vuelta = VUELTA / w0; var x = ((8.42f - w0 * v) / w0) % vuelta; if (x < 0f) x += vuelta; while (x < .35f) x += vuelta; suya = 1.1f - x; return suya }
    override fun prepara(g: Croquis) { suya = .35f; super.prepara(g) }
    private fun enOrbita(i: Float, v: Float) { ang = w0 * v + (2.5f - i) * .5f; val ra = R * (1f + .8f * (1f - sua(tr(v, .02f, .72f)))); punto(ang, ra, inc, la, oy, 560f) }
    fun punto(a: Float, ra: Float, inc: Float, la: Float, y: Float, lejos: Float) { val x = cos(a) * ra; val s = sin(a) * ra; val c = s * cos(inc); pz = s * sin(inc); pw = lejos / (lejos - pz); px = g.cx + (x * cos(la) - c * sin(la)) * pw; py = y + (x * sin(la) + c * cos(la)) * pw }
    /** La vía: cuánto hay dibujado (0 a 1), cuánto se ha tumbado ya hasta ser el borde del disco, y cuánto se ve. */
    val via: Float get() = tr(v, .15f, .6f)
    val tumba: Float get() = sua(tr(t, 1.14f, tL))
    val viaVe: Float get() = 1f - tr(t - tL, 0f, .12f)
    fun enVia(a: Float) { val c = tumba; punto(a, mez(R, g.D * .424f, c), mez(inc, 67 / 57.29578f, c), la * (1f - c), mez(oy, g.cy, c), mez(560f, 1100f, c)) }
    override fun cuadro() {
        val q = t - t0; val n = t - tL; ponNova(0f, max(.01f, llega(q - .02f, 11f, 6f)), .16f * bote(q - .04f, 18f, 7f), tr(q, .02f, .08f))
        sigue = q > .2f && t < 1.5f; if (sigue) { enOrbita(2.5f, v); sigueX = cos(ang) * 3.2f; sigueY = -sin(ang) * .8f - .2f }
        luz = .3f * tr(q, 0f, .4f) + .7f * tr(t, 1.3f, 1.8f); plato = tr(n, 0f, .14f); platoY = bote(n, 19f, 8f) * 8f; barra = sube(n - .12f)
    }
    override fun pieza(x: Float, y: Float, o: Postura) = alzada(t - tL - .04f - .45f * deArriba(y), o)
    override fun letra(i: Int, n: Int, x: Float, o: Postura) { val b = t - 2.31f - i * .045f; o.pon(if (b > 0f) 1f else 0f, sx = 1f, sy = cos(VUELTA / 4 * (1f - llega(b, 13f, 9f)))) }
    /** Si la letra [i] pasa ahora por detrás de Nova. */
    var detras = false; private set
    override fun suNombre(i: Int, o: Postura) {
        val s = sale(i); val u = tr(t, s, s + vuelo); val f = g.df
        enOrbita(i.toFloat(), ve(min(t, s))); val x = px; val y = py; val z = pz; val k = 38f * pw / f; val a = tr(v, .14f + i * .02f, .3f + i * .02f) * (if (z < 0f) 1f + .55f * z / R else 1f)
        detras = z < 0f && u <= 0f; if (u <= 0f) { o.pon(a, x, y, k); return }
        enOrbita(i.toFloat(), ve(s) - .01f); val vx = (x - px) * 100f * vuelo; val vy = (y - py) * 100f * vuelo; val b = t - s - vuelo; val gira = tr(t, 2.16f + i * .045f, 2.33f + i * .045f); val e = mez(k, 1f, sua(u)) + .1f * bote(b, 18f, 9f)
        o.pon(if (gira < 1f) mez(a, 1f, tr(u, 0f, .2f)) else 0f, vuela(u, x, vx, g.dx - g.dw / 2 + centros[i] * f), vuela(u, y, vy, g.dy), e, e * cos(VUELTA / 4 * gira))
    }
    override fun aguja(a: Float, o: FloatArray) = late(t - tL - .12f * (1f + sin(a)), o, 2.8f, 6f)
}

// ================================================================ 5 · el planeta
/** El planeta de siempre: Nova da una vuelta a su alrededor y le deja el anillo, se tira de cabeza, y el anillo es el borde del disco. */
internal class EnPlaneta : ConCaida("planeta", 3.05f, .5f, 2.08f, 9f, cara(.06f, "PICARA", 1.4f), cara(1.44f, "ASOMBRO", .6f), golpe(2.08f), cara(2.08f, "FELIZ", 2.4f), frase(2.2f), saluda(2.42f)) {
    override val t0 get() = .06f
    override val nombre get() = true
    val tP = 1.56f; val tL = 2.08f; val la = -24 / 57.29578f; val ac = .357f
    var centros = floatArrayOf(.46f, 1.37f, 2.13f, 2.63f, 3.1f, 3.83f); var ancho = 4.3f
    /** El planeta: su sitio, su radio, el del anillo, su tamaño ahora y cuánto se ve. */
    val px: Float get() = g.cx
    val py: Float get() = g.H * .37f
    val Rp: Float get() = min(g.W * .2f, g.H * .12f)
    val Ro: Float get() = Rp * 1.75f
    var planeta = 0f; private set
    var planetaVe = 0f; private set
    /** El anillo que va dejando: de qué ángulo a qué ángulo; y si ella va por detrás del planeta. */
    var anillo = 0f; private set
    var desde = 0f; private set
    var hasta = 0f; private set
    var lejos = false; private set
    /** Y cuando cae: cuánto se ve, su radio, lo tumbado que va y a qué altura. */
    var caida = 0f; private set
    var caeR = 0f; private set
    var caeY = 0f; private set
    var tumba = 0f; private set
    /** Las estrellas. */
    val estrellas: Float get() = tr(v, 0f, .3f) * (1f - tr(t, 1.6f, 2f))
    private fun giro(t: Float): Float = -.394f - VUELTA * 1.42f * (1f - tr(t, .06f, 1.42f)).pow(1.7f)
    override fun cuadro() {
        val cx = g.cx; val ny = g.ny; val q = t - tL; val a = giro(t); val ra = Ro * (1f + 2.1f * (1f - sale(tr(t, .06f, .62f)))); val c = sua(tr(t, tP - .04f, tL)); val z = sin(a)
        platoY = 0f; planeta = llega(v - .04f, 10f, 6f) * (1f - .1f * sin(VUELTA / 2 * tr(t, tP - .1f, tP))) * (1f + .16f * tr(t, tP, tP + .05f)); planetaVe = tr(v, .04f, .07f) * (1f - tr(t, tP, tP + .05f))
        hasta = a; desde = if (t < .3f) a else max(a - VUELTA, giro(.3f)); anillo = if (t < .3f) 0f else 1f - tr(t, tP - .04f, tP); lejos = z < 0f && t < 1.42f
        caida = tr(t, tP - .04f, tP - .02f) * (1f - tr(q, 0f, .12f)); tumba = c; caeR = mez(Ro, g.D * .424f, c); caeY = mez(py, g.cy, c) - 40f * sin(VUELTA / 2 * c)
        // ella da la vuelta, se tira de cabeza, y del estallido salta a su sitio
        val ox = cos(a) * ra; val oy = z * ra * ac; val x0 = cx + ox * cos(la) - oy * sin(la); val y0 = py + ox * sin(la) + oy * cos(la)
        val za = tr(t, 1.42f, tP); val k0 = .36f + .1f * z + .2f * (ra / Ro - 1f) * (.3f + .7f * z); val kn = if (t < tP) mez(k0, .5f, za) else mez(.5f, 1f, llega(t - tP, 12f, 6f)); val b = tr(t, 1.84f, tL)
        val Y = if (t < tP) mez(y0, py, za * za) else mez(py, ny, b * b) - 26f * sin(VUELTA / 2 * tr(t, tP, 1.9f))
        ponNova(Y - ny, max(.05f, kn), if (q < 0f) .12f * tr(t, 1.9f, tL) else aplasta(q, .12f), tr(t, .06f, .2f), mez(x0, cx, za * za) - cx, cos(a) * 16f * (1f - sua(tr(t, 1.36f, tP)))); suelo = tr(t, tL - .12f, tL)
        luz = .25f * tr(t, t0, .46f) + .75f * tr(t, tP, tL + .2f); plato = tr(q, -.06f, .03f); cae()
    }
    override fun suNombre(i: Int, o: Postura) { val b = v - .5f - i * .055f; val f = tr(t, tP - .04f + i * .012f, tP + .16f + i * .012f); val k = .74f; val x = (centros[i] - ancho / 2) * k * g.df; o.pon(tr(b, 0f, .1f) * (1f - f), g.cx + x * (1f + .9f * f), py + Ro * .72f + 34f + (1f - llega(b, 13f, 8f)) * 26f + f * 34f, k * (1f + .3f * f)) }
}

// ================================================================ 6 · la onda
/** Nova surfea la música; la onda se enrosca y se tumba hasta ser el disco. */
internal class EnOnda : ConCaida("onda", 2.95f, .3f, 1.74f, 8f, cara(.16f, "FELIZ", 1.4f), cara(1.08f, "RISA", .9f), golpe(1.74f), cara(1.74f, "FELIZ", 2.4f), frase(1.95f), saluda(2.15f)) {
    override val t0 get() = .16f
    val tS = 1.08f; val tL = 1.74f; val tE = 1.66f
    val Rc: Float get() = g.D * .437f
    /** Cuánto se ve la onda, lo que mide de punta a punta, y cuánto se ha enroscado (de 0 a 1). */
    var linea = 0f; private set
    var largo = 0f; private set
    var rosca = 0f; private set
    /** Dónde queda el punto que se pidió con [en]. */
    var px = 0f; private set
    var py = 0f; private set
    private var tumba = 0f; private var cY = 0f
    private fun pulso(e: Float): Float = if (e <= 0f) 0f else 1.3f * (1f - exp(-24f * e)) * exp(-5f * e)
    private fun golpe(u: Float): Float = pulso(u - .36f) + pulso(u - .74f)
    /** Mientras se espera, un golpe cada medio segundo (los que ya sonaban al soltarla se van apagando). */
    private fun compas(v: Float): Float { var s = 0f; var k = floor(v / .5f).toInt(); var n = 0; while (k >= 1 && n < 4) { if (k * .5f < vs) s += pulso(v - k * .5f); k--; n++ }; return s }
    private fun sacude(q: Float, u: Float, c: Float): Float { val f = q / g.W; val w = ve(u); return (6f + 40f * golpe(u) + 24f * compas(w)) * (sin(f * 15f - w * 17f) * .62f + sin(f * 27f + w * 23f) * .26f + sin(f * 6.5f - w * 9f) * .5f) * (1f - c * .72f) }
    private fun recta(q: Float, u: Float): Float = g.cy - 2f - sacude(q, u, 0f)
    /** El punto que está a [q] del centro de la onda, como era en [u]. */
    fun en(q: Float, u: Float = t) {
        val c = rosca; val k = c / Rc; val th = k * q; val d = sacude(q, u, c); val recta = k < 1e-7f; val m = sin(th / 2); val x = if (recta) q else sin(th) / k; val y = if (recta) 0f else 2f * m * m / k
        val sx = x + sin(th) * d; val sy = y - cos(th) * d - Rc; val z = min(1000f, sy * sin(tumba)); val w = 1100f / (1100f - z); px = g.cx + sx * w; py = cY + sy * cos(tumba) * w
    }
    private fun lleva(u: Float): Float = mez(-g.cx - g.r * 1.6f, 0f, sale(tr(u, .16f, 1.04f)))
    private fun ola(u: Float): Float { val q = lleva(u); return atan2(recta(q + 10f, u) - recta(q - 10f, u), 20f) * 57.3f * .55f + 11f * (1f - sale(tr(u, .16f, 1.04f))) - 7f * tr(u, .95f, tS) }
    private fun estira(u: Float): Float = -.12f * golpe(u) * cos(u * 20f)
    override fun cuadro() {
        val ny = g.ny; val r = g.r; val q = t - tL; rosca = sua(tr(t, 1.1f, tE)); tumba = 67 / 57.29578f * rosca; cY = mez(g.cy - 2f + Rc, g.cy, rosca); linea = 1f - tr(q, 0f, .16f); val ab = sale(tr(v, 0f, .42f)); largo = VUELTA * Rc * ab
        // Nova entra por la izquierda, de pie en la cresta; cuando la onda se enrosca, salta y da la voltereta
        val k = .82f + .18f * tr(t, .9f, tL)
        if (t < tS) { val x = lleva(t); ponNova(recta(x, t) - r * .9f * k - ny, k, estira(t), 1f, x, ola(t)) }
        else if (q < 0f) { val s = tr(t, tS, tL); val y1 = recta(0f, tS) - r * .9f * k - ny; ponNova(mez(y1, 0f, s) - g.al * 1.42f * s * (1f - s), k, mez(estira(tS), .1f, s) + .07f * sin(VUELTA / 2 * s), 1f, 0f, mez(ola(tS), -360f, sua(tr(s, .02f, .92f)))) }
        else ponNova(0f, 1f, aplasta(q))
        suelo = tr(t, tL - .14f, tL); luz = .22f * tr(t, t0, .56f) + .78f * tr(t, 1.4f, 1.95f)
        // y el plato se llena desde el borde
        val e = t - tE; plato = if (e < 0f) 0f else 1f; hueco = (1f - sale(tr(e, 0f, .3f))) * g.D * .5f; platoY = 0f; cae()
    }
    override fun aguja(a: Float, o: FloatArray) = late(t - tE - .28f * detras(a), o, 2.4f, 6f)
}

// ================================================================ 7 · las barras
/** Nova salta de barra en barra: de cada una salen letras del día. De la última, a su disco. */
internal class EnBarras : ConCaida("barras", 3.05f, .3f, 1.96f, 12f,
    cara(.08f, "ASOMBRO", .6f), golpe(.46f), cara(.46f, "RISA", .5f), golpe(.86f), cara(.86f, "FELIZ", .5f), golpe(1.26f), cara(1.26f, "PICARA", .5f), golpe(1.97f), cara(1.97f, "FELIZ", 2.4f), frase(2.12f), saluda(2.32f)) {
    override val t0 get() = .08f
    val n = 7; val salta = intArrayOf(1, 3, 5); val cuando = floatArrayOf(.46f, .86f, 1.26f); val tL = 1.96f; private val pie = .12f; private val k = .6f
    fun x(i: Int): Float = (i + .5f) * g.W / n
    /** Lo que mide la barra [i] (y lo que medía o medirá en [u]). */
    fun alto(i: Int, u: Float = t): Float {
        val w = ve(u); val nace = llega(w - .02f - i * .025f, 9f, 6f); val a = 1.3f + abs(i - 5) * .055f; val re = tr(u, a, a + .38f).let { it * it }
        // (mientras se espera bailan más)
        val baila = .055f * abs(sin(5.2f * w + i * 1.3f)) * (1f - sua(tr(u, t0, .42f)))
        var h = g.H * (.33f + .1f * sin(i * 2.3f + .6f) + .035f * sin(w * 8.5f + i * 1.9f) + .02f * sin(w * 15f + i) + baila) * nace * (1f - re)
        for (j in 0..2) if (u > cuando[j]) { val e = u - cuando[j]; val l = abs(i - salta[j]); if (l < 2) h -= (if (l == 0) 62f else 22f) * exp(-6f * e) * sin(13f * e) }
        return max(0f, h) * (1f - re)
    }
    /** El tope de la barra, que sube con ella y baja más despacio. */
    fun tope(i: Int): Float { var m = 0f; for (j in 0 until 9) m = max(m, alto(i, t - j * .035f) - j * j * .9f); return m }
    /** Cuánto brilla porque la acaban de pisar. */
    fun pisada(i: Int): Float { var m = 0f; for (j in 0..2) if (salta[j] == i && t > cuando[j]) m = max(m, exp(-4f * (t - cuando[j])) * tr(t, cuando[j], cuando[j] + .02f)); return m }
    private fun encima(i: Int, u: Float): Float = g.H - alto(i, u) - g.r * .9f * k
    override fun cuadro() {
        val cx = g.cx; val ny = g.ny; val q = t - tL; var j = -1; for (i in 0..2) if (t >= cuando[i]) j = i
        // al pisar, la barra se hunde y ella se encoge; la barra vuelve y la lanza
        if (q >= 0f) ponNova(0f, 1f, aplasta(q, .14f))
        else if (j < 0) { val u = tr(t, t0, cuando[0]); ponNova(mez(-g.r * 1.4f, encima(1, cuando[0]), u * u) - ny, k, .14f * u, 1f, x(1) - cx) }
        else if (t < cuando[j] + pie) ponNova(encima(salta[j], t) - ny, k, .14f - .48f * sin(VUELTA / 2 * (t - cuando[j]) / pie), 1f, x(salta[j]) - cx)
        else {
            val otra = j < 2; val a = cuando[j] + pie; val b = if (otra) cuando[j + 1] else tL; val x1 = if (otra) x(salta[j + 1]) else cx; val y1 = if (otra) encima(salta[j + 1], b) else ny; val s = tr(t, a, b)
            ponNova(mez(encima(salta[j], a), y1, s) - 4f * g.H * (if (otra) .13f else .2f) * s * (1f - s) - ny, if (otra) k else mez(k, 1f, sua(s)), .14f * abs(1f - 2f * s), 1f, mez(x(salta[j]), x1, s) - cx, (if (otra) 13f else -12f) * sin(VUELTA / 2 * s))
        }
        suelo = tr(t, tL - .16f, tL); luz = .4f * tr(t, t0, .48f) + .6f * tr(t, 1.5f, 2f); val su = sale(tr(t, 1.42f, 1.86f)); plato = su; platoY = (1f - su) * 190f; cae()
    }
    override fun letra(i: Int, n: Int, x: Float, o: Postura) {
        val j = min(2, i * 3 / max(1, n)); val s = cuando[j] + .02f + (i % 2) * .05f; val u = tr(t, s, s + .5f); val a = sale(u)
        o.pon(tr(u, 0f, .12f), (x(salta[j]) - x) * (1f - a), (g.H - alto(salta[j], max(t, s)) - g.dy) * (1f - a) - 60f * sin(VUELTA / 2 * a), mez(.3f, 1f, a) + .12f * bote(t - cuando[j] - .5f, 18f, 9f), giro = (1f - a) * (if (i % 2 == 1) 200f else -200f))
    }
}

// ================================================================ 8 · el amanecer
/** Nova duerme; por detrás del disco sale el sol (de noche, la luna), y se despierta. */
internal class EnAmanecer : Obertura("amanecer", 3.4f, .6f, cara(0f, "DORMIDA", 1.25f), Marca(1.16f, Que.SUCESO, "DESPIERTA"), cara(1.16f, "SORPRESA", .45f), cara(1.6f, "FELIZ", 2.6f), frase(2.2f), saluda(3f)) {
    override val brota get() = true
    /** El sol: cuánto se ve, su radio, a qué altura va y cuánto ha subido. */
    var sol = 1f; private set
    var solR = 0f; private set
    var solY = 0f; private set
    var subida = 0f; private set
    /** El dibujo de Nova dormida que se ve mientras llega ella. */
    val bulto: Float get() = tr(v, .05f, .5f) * (1f - tr(t, .16f, .4f))
    val respira: Float get() = sin(v * 3.4f) * 2f * (1f - tr(t, .35f, 1.5f))
    override fun cuadro() {
        val a = min(g.W * .34f, g.H * .2f); subida = 1f - (1f - tr(t, .16f, 1.62f)).pow(2.2f); val va = sua(tr(t, 1.72f, 2.5f)); solY = mez(g.cy + a * 1.02f, g.ny - g.r * .55f, subida); solR = a * (1f + .9f * va); sol = 1f - va
        // a contraluz, y poco a poco con su color
        val c = tr(t, .35f, 1.5f); ponNova(mez(5f, 0f, sua(tr(t, 1.1f, 1.4f))) + respira, 1f, .07f * bote(t - 1.18f, 15f, 7f), tr(t, 0f, .3f)); claridad = mez(.26f, 1f, sua(c)); color = mez(.7f, 1f, c); if (t < 1.16f) modo = 4
        plato = mez(.12f, 1f, sua(tr(t, .3f, 1.5f))) * tr(t, 0f, .3f); giro = sua(tr(t, 1.1f, 1.9f)); luz = .1f * tr(t, 0f, .3f) + .15f * subida + .75f * va; barra = sube(t - 1.75f - .42f)
    }
    override fun pieza(x: Float, y: Float, o: Postura) = alzada(t - 1.75f - .5f * deArriba(y), o, 22f)
    /** (el día sale también del horizonte: de detrás de su renglón) */
    override fun letra(i: Int, n: Int, x: Float, o: Postura) { val b = t - 1.5f - i * .055f; o.pon(if (b > 0f) 1f else 0f, 0f, (1f - llega(b, 8f, 8f)) * .98f * g.df) }
    override fun aguja(a: Float, o: FloatArray) = late(t - 1f - .35f * (1f + sin(a)), o, 1.5f, 5f, .1f)
}

// ================================================================ cuál sale, y su reloj
internal object Oberturas {
    val TODAS = listOf("gota", "luz", "funda", "letras", "planeta", "onda", "barras", "amanecer")
    fun de(id: String): Obertura? = when (id) { "gota" -> EnGota(); "luz" -> EnLuz(); "funda" -> EnFunda(); "letras" -> EnLetras(); "planeta" -> EnPlaneta(); "onda" -> EnOnda(); "barras" -> EnBarras(); "amanecer" -> EnAmanecer(); else -> null }
    /** La que toca: la elegida en Ajustes o, al azar, la siguiente de la bolsa ([Baraja]); nada, si no se quiere ninguna. Sin la mascota no sale «Luz», que son sus ojos. */
    fun toca(elegida: String, bolsa: String, ultima: String, conNova: Boolean, azar: Random): Baraja.Saca? {
        if (elegida == "no") return null
        val hay = if (conNova) TODAS else TODAS - "luz"
        return if (elegida in hay) Baraja.Saca(elegida, bolsa) else Baraja.saca(bolsa, ultima, hay, azar)
    }
}

/** El reloj de una entrada: espera a oscuras, y al soltarla corre hasta el final (sin saltos, aunque el móvil se atasque). */
internal class Marcha(val o: Obertura) {
    var suelta = false; private set
    var fin = false; private set
    private var prisa = false; private var i = 0; private var debe = 0f
    fun suelta() { if (suelta) return; suelta = true; o.pon(o.suelta(o.v), o.v) }
    /** La han tocado: lo que queda, deprisa (si aún se estaba preparando, en cuanto esté lista se ve ya tu Inicio). */
    fun deprisa() { prisa = true; if (!suelta) i = -1 }
    /** Lo que corre en un fotograma de [dt] segundos: si el móvil se atasca una vez, no salta; si va siempre despacio (ya debe más de un segundo), se pone a su hora en vez de abrirse a cámara lenta. */
    private fun tramo(dt: Float): Float { val h = min(dt, if (debe < 1f) .05f else .5f); debe += min(dt, 1f) - h; return h }
    fun paso(dt: Float, haz: (Marca) -> Unit) {
        if (fin) return
        if (!suelta) { o.pon(o.t, o.v + dt); return }
        val h = tramo(dt) * (if (prisa) 5f else 1f); val t = if (i < 0) o.dura else min(o.dura, o.t + h); o.pon(t, o.v + h)
        if (i < 0) for (m in o.guion) { if (m.que == Que.FRASE || m.cual == "SALUDA") haz(m) } else while (i < o.guion.size && o.guion[i].t <= t) haz(o.guion[i++])
        fin = t >= o.dura
    }
}

/**
 * El relevo: la entrada empieza en su propia capa, en su hilo, mientras Órbita arranca; cuando todo está listo debajo, sigue
 * sobre tu Inicio de verdad, por el mismo sitio. Antes se ensaya entera a oscuras (la primera vez que la gráfica pinta algo tarda
 * más) y se espera a que la pantalla coja el paso. Si se abre en otra pantalla, si no se quieren animaciones o si la han tocado
 * mientras esperaba, en vez de abrirse se desvanece.
 */
internal class Relevo(val o: Obertura, private val quieta: Boolean = false, private val ensayos: Int = 8, /** (para las pruebas) cuántas veces más de lo normal espera */ private val calma: Int = 1) {
    enum class Fase { ESPERA, ENSAYO, PULSO, QUITA, CORRE, VELO, FIN }
    var fase = Fase.ESPERA; private set
    /** Qué momento se ensaya (de los [ensayos]). */
    var ensayo = 0; private set
    /** Si se desvanece, por dónde va (de 0 a 1) y lo que tarda en total. */
    var velo = false; private set
    var u = 0f; private set
    val cuanto: Float get() = if (quieta) .34f else if (tocada) .28f else .5f
    var tocada = false; private set
    private val marcha = Marcha(o); private var listo = 0L; private var desde = 0L; private var ant = 0L; private var quita = 0L; private var tras = 0; private var buenos = 0
    /** El momento de la entrada que toca ensayar (los segundos [Obertura.t]). */
    val momento: Float get() = o.t0 + (o.dura - o.t0) * (ensayo + .5f) / ensayos
    /** Un toque: lo que quede, deprisa. */
    fun toca() { tocada = true; if (fase == Fase.CORRE) marcha.deprisa() }
    /** La capa de encima ya no se ve. */
    fun quitada(ns: Long) { if (quita == 0L) quita = ns }
    fun acaba() { fase = Fase.FIN }
    private fun pasa(f: Fase, ns: Long): Fase { fase = f; desde = ns; return f }
    private fun lleva(ns: Long): Float = (ns - desde) / 1e9f
    /**
     * Un fotograma ([ns]: su hora; [v]: los segundos que hace que se ve la entrada). [lista]: Órbita ya está dibujada debajo;
     * [nova]: y ella también; [revela]: lo de debajo es tu Inicio, a la vista. Devuelve qué toca dibujar.
     */
    fun paso(ns: Long, v: Float, lista: Boolean, nova: Boolean, revela: Boolean, haz: (Marca) -> Unit): Fase {
        val dt = if (ant == 0L) 0f else (ns - ant) / 1e9f; ant = ns
        if (!quieta && fase != Fase.CORRE && fase != Fase.FIN) marcha.paso(max(0f, v - o.v), haz)
        when (fase) {
            Fase.ESPERA -> {
                if (lista && listo == 0L) listo = ns
                if ((lista && (nova || !revela || tocada || quieta || ns - listo > 1_200_000_000L * calma)) || v >= 8f * calma) {
                    velo = quieta || tocada || !revela || !lista; ensayo = 0; pasa(if (velo) Fase.PULSO else Fase.ENSAYO, ns)
                }
            }
            // (en un móvil muy lento, los que quepan en un segundo y pico)
            Fase.ENSAYO -> if (++ensayo >= ensayos || lleva(ns) > 1.2f) pasa(Fase.PULSO, ns)
            Fase.PULSO -> {
                if (tocada) velo = true
                buenos = if (dt < .04f) buenos + 1 else 0
                if (v >= (if (tocada) 0f else if (quieta) .45f else o.minimo) && (buenos >= 3 || lleva(ns) > .7f)) pasa(Fase.QUITA, ns)
            }
            // (quitada, dos fotogramas más: los que tarda la pantalla en enseñarlo)
            Fase.QUITA -> { if (quita != 0L) tras++; if (tras > 2 || lleva(ns) > .5f) {
                if (velo) { pasa(Fase.VELO, ns); for (m in o.guion) if (m.que == Que.FRASE || m.cual == "SALUDA") haz(m) }
                else { marcha.suelta(); if (tocada) marcha.deprisa(); pasa(Fase.CORRE, ns) }
            } }
            Fase.CORRE -> { marcha.paso(dt, haz); if (marcha.fin) pasa(Fase.FIN, ns) }
            Fase.VELO -> { u = min(1f, lleva(ns) / cuanto); if (u >= 1f) pasa(Fase.FIN, ns) }
            Fase.FIN -> {}
        }
        return fase
    }
}
