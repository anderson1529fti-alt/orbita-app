package orbita

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

// 9.0 · El banco del fundido: el motor de verdad toca el cambio que ha pensado el planificador de verdad, y se mide lo que
// sale por el altavoz. Cada cambio se toca dos veces: tal cual, y con la canción que se va solo a la izquierda y la que entra
// solo a la derecha (así se ve cuánto pone cada una).

/** Lee una canción como si la descodificara el móvil. lado: 0 las dos, 1 solo la izquierda, 2 solo la derecha. */
class Dec(private val c: Cancion, private val lado: Int = 0, private val dice: Double = c.dur, tarda: Long = 0, private val acaba: Double = c.dur) : NovaAudioEngine.Decoder {
    private var i = 0; private val tope = min(c.n, (acaba * SR).toInt())
    init { if (tarda > 0) Thread.sleep(tarda) }
    override fun sampleRate() = SR
    override fun channels() = 2
    override fun durationUs() = (dice * 1e6).toLong()
    override fun read(dst: FloatArray, maximo: Int): Int {
        if (i >= tope) return -1
        val k = min(min(maximo, 960), tope - i); c.lee(i, dst, k)
        if (lado > 0) for (j in 0 until k) dst[2 * j + (if (lado == 1) 1 else 0)] = 0f
        i += k; return k
    }
    override fun seekUs(us: Long) { i = Math.round(us / 1e6 * SR).toInt().coerceIn(0, tope) }
    override fun close() {}
}

/**
 * La salida. ritmo 0: tan deprisa como dé el ordenador, pero esperando a lo que aún se está descodificando. ritmo 8: ocho
 * veces más deprisa que en el móvil y sin esperar a nadie (si algo no llega a tiempo, se oye el hueco).
 */
class Salida(val tope: Int, private val ritmo: Double = 0.0) : NovaAudioEngine.Output {
    val x = FloatArray(tope * 2); @Volatile var n = 0; lateinit var e: NovaAudioEngine
    class Nota(val n: Int, val src: String, val pos: Double)
    val notas = ArrayList<Nota>(); private var t0 = 0L
    override fun sampleRate() = SR
    override fun start() {}
    override fun pause() {}
    override fun flush() {}
    override fun close() {}
    override fun latencyFrames() = 0L
    override fun write(st: FloatArray, frames: Int) {
        val k = min(frames, tope - n); System.arraycopy(st, 0, x, n * 2, k * 2)
        n += k
        synchronized(notas) { notas.add(Nota(n, e.source(0) ?: "", e.position(0))) }
        if (n >= tope) { try { Thread.sleep(2) } catch (i: InterruptedException) { }; return }
        if (ritmo > 0) { if (t0 == 0L) t0 = System.nanoTime(); val falta = t0 + (n / (SR * ritmo) * 1e9).toLong() - System.nanoTime(); if (falta > 0) try { Thread.sleep(falta / 1_000_000, (falta % 1_000_000).toInt()) } catch (i: InterruptedException) { }; return }
        val y0 = System.nanoTime()
        while (Motor.reserva(e) < 2048 && !Motor.acabado(e) && System.nanoTime() - y0 < 400_000_000L) try { Thread.sleep(0, 40000) } catch (i: InterruptedException) { return }
    }
}

/** Lo que ha salido: el sonido, por dónde decía la barra que iba, y cuándo dijo el motor que pasaba a otra. */
class Toma(val x: FloatArray, val n: Int, val notas: List<Salida.Nota>, val avisos: List<Pair<Double, String>>, val fallos: List<String>) {
    /** Por qué segundo de su archivo va la canción src en el segundo t de lo que se oye (antes de su aviso, hacia atrás a su velocidad). */
    fun donde(src: String, t: Double, vel: Double): Double {
        val f = t * SR; var a: Salida.Nota? = null; var b: Salida.Nota? = null
        for (q in notas) { if (q.src != src) continue; if (q.n <= f) a = q else { b = q; break } }
        if (a != null && b != null) return a.pos + (b.pos - a.pos) * (f - a.n) / (b.n - a.n)
        if (a != null) return a.pos + (f - a.n) / SR
        return if (b != null) b.pos - (b.n - f) / SR * vel else Double.NaN
    }
}

/** La fuerza de un sonido como la oye una persona (filtro K de la norma BS.1770), en trozos de 0,05 s. */
class Oido {
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0; private var u1 = 0.0; private var u2 = 0.0; private var v1 = 0.0; private var v2 = 0.0
    fun oye(s: Double): Double {
        val y = 1.53512485958697 * s - 2.69169618940638 * x1 + 1.19839281085285 * x2 + 1.69065929318241 * y1 - 0.73248077421585 * y2
        x2 = x1; x1 = s; y2 = y1; y1 = y
        val v = y - 2.0 * u1 + u2 + 1.99004745483398 * v1 - 0.99007225036621 * v2
        u2 = u1; u1 = y; v2 = v1; v1 = v
        return v * v
    }
}
const val TROZO = 2400   // 0,05 s
const val NADA = -70.0
/** La energía de cada 0,05 s. canal: −1 los dos, 0 izquierda, 1 derecha. */
fun energias(n: Int, canal: Int, g: Double, lee: (Int, FloatArray, Int) -> Unit): DoubleArray {
    val e = DoubleArray(n / TROZO); val l = Oido(); val r = Oido(); val b = FloatArray(TROZO * 2)
    for (k in e.indices) { lee(k * TROZO, b, TROZO); var s = 0.0; for (j in 0 until TROZO) { if (canal != 1) s += l.oye(b[2 * j] * g); if (canal != 0) s += r.oye(b[2 * j + 1] * g) }; e[k] = s / TROZO }
    return e
}
fun energias(x: FloatArray, n: Int, canal: Int) = energias(n, canal, 1.0) { i, b, k -> System.arraycopy(x, i * 2, b, 0, k * 2) }
/** En ventanas de 0,4 s, en dB. */
fun nivel(e: DoubleArray): DoubleArray = DoubleArray(max(0, e.size - 7)) { k -> var s = 0.0; for (j in 0 until 8) s += e[k + j]; max(NADA, -0.691 + 10 * log10(s / 8 + 1e-12)) }

/** Cómo suena cada canción sola, de principio a fin, en este mismo motor (los dos lados, el izquierdo y el derecho). */
class Sola(val c: Cancion) {
    val g = Mezcla.normGain(c.ana, true, false)
    private var z = 0.0
    private val e = arrayOf(-1, 0, 1).map { canal ->
        val out = Salida(c.n + SR / 2); val e = NovaAudioEngine({ Dec(c, canal + 1) }, out, object : NovaAudioEngine.Listener { override fun onEvent(type: String, slot: Int, src: String?, pos: Double, dur: Double, msg: String?) {}; override fun onSpectrum(bins: ByteArray?) {} })
        out.e = e; Motor.gana(e, c.id, g.toFloat()); Motor.carga(e, c.id, 0.0, 0.0); Motor.gana(e, c.id, g.toFloat()); e.start()
        val t0 = System.nanoTime(); while (out.n < c.n - SR / 4 && System.nanoTime() - t0 < 60e9) Thread.sleep(2); e.release()
        out.notas.lastOrNull { it.pos in 0.5..c.dur - 1 }?.let { z = it.n / SR.toDouble() - it.pos }
        nivel(energias(out.x, out.n, canal))
    }
    /** El nivel que tiene ella sola en su segundo t. (El nivel se mide en ventanas de 0,4 s: un pelo antes de su principio ya se nota.) */
    fun en(canal: Int, t: Double): Double {
        val v = e[canal + 1]; val k = Math.round((max(0.0, t) + z) / 0.05).toInt()
        return if (t.isNaN() || t <= -0.19 || t > c.dur || k < 0 || k >= v.size) NADA else if (t < 0) max(NADA, v[k] + 10 * log10(1 + t / 0.2)) else v[k]
    }
    val fuerte: Double = e[0].copyOf().also { it.sort() }.let { it[(it.size * 0.8).toInt()] }
    val fin: Double get() = c.ana.outroEnd ?: c.dur
}

class Paso(val a: Sola, val b: Sola, val f: Mezcla.Fade)

/** Toca el paso con el motor de Órbita, desde [antes] segundos antes del cambio. */
fun suena(p: Paso, lados: Boolean, antes: Double, total: Double): Toma {
    val out = Salida((total * SR).toInt()); val avisos = java.util.Collections.synchronizedList(ArrayList<Pair<Double, String>>()); val fallos = java.util.Collections.synchronizedList(ArrayList<String>())
    val e = NovaAudioEngine({ src -> if (src == p.a.c.id) Dec(p.a.c, if (lados) 1 else 0) else Dec(p.b.c, if (lados) 2 else 0) }, out, object : NovaAudioEngine.Listener {
        override fun onEvent(type: String, slot: Int, src: String?, pos: Double, dur: Double, msg: String?) { if (type == "gapless") avisos.add(out.n / SR.toDouble() to (src ?: "")); if (type == "error") fallos.add(msg ?: "?") }
        override fun onSpectrum(bins: ByteArray?) {}
    })
    out.e = e
    Motor.gana(e, p.a.c.id, p.a.g.toFloat()); Motor.carga(e, p.a.c.id, Motor.empieza(p.f, p.a.c.dur) - antes, 0.0); Motor.gana(e, p.a.c.id, p.a.g.toFloat())
    e.setItems(0, listOf(Motor.item(p.b.c.id, p.f, p.b.g.toFloat())))
    e.start()
    val t0 = System.nanoTime(); while (out.n < out.tope && System.nanoTime() - t0 < 90e9) Thread.sleep(2)
    e.release()
    return Toma(out.x, out.n, synchronized(out.notas) { ArrayList(out.notas) }, avisos.toList(), fallos.toList())
}

/** Lo que se mide de un cambio. Todo en segundos o en dB; «mal» dice qué se pasa del límite. */
class Medida(val p: Paso) {
    var hueco = 0.0; var huecoT = 0.0; var salto = 0.0; var saltoT = 0.0; var perdida = 0.0; var saltada = 0.0; var choque = 0.0; var desritmo = 0.0
    var silencio = 0.0; var despues = 0.0; var aviso = Double.NaN; var avisoB = 0.0; var desfase = Double.NaN; var trucoAlto = 0.0; var trucoBajo = 0.0; var voces = 0.0; val mal = ArrayList<String>()
}

private val NOMBRES = listOf("suave", "filtro", "dj", "eco", "golpes", "subida", "rodillo", "freno", "rebobina")
fun estilo(f: Mezcla.Fade) = f.style?.let { NOMBRES[it] } ?: "pegadas"

fun mide(p: Paso, elegido: Double, elige: String): Medida {
    val m = Medida(p); val f = p.f; val A = p.a; val B = p.b; val ini = Motor.empieza(f, A.c.dur); val z = min(12.0, ini - 0.5); val total = z + f.xf + 16
    val dos = suena(p, false, z, total); val sep = suena(p, true, z, total)
    if (dos.fallos.isNotEmpty() || dos.n < dos.x.size / 2) { m.mal.add("el motor falla ${dos.fallos}"); return m }
    val vel = Motor.velocidad(f); val L = nivel(energias(dos.x, dos.n, -1)); val la = nivel(energias(sep.x, sep.n, 0)); val lb = nivel(energias(sep.x, sep.n, 1)); val n = min(L.size, min(la.size, lb.size))
    val t0B = z + Motor.espera(f)   // (cuándo suena el primer segundo de la nueva)
    fun NA(t: Double, canal: Int = -1) = A.en(canal, dos.donde(A.c.id, 1.0, 1.0) + t - 1.0)
    fun posB(t: Double) = if (t < t0B - 0.19) Double.NaN else dos.donde(B.c.id, max(t, t0B), vel) - max(0.0, t0B - t) * vel
    fun NB(t: Double, canal: Int = -1) = B.en(canal, posB(t))
    val na = DoubleArray(n) { NA(it * 0.05) }; val nb = DoubleArray(n) { NB(it * 0.05) }; val nc = DoubleArray(n) { max(na[it], nb[it]) }
    // --- 1 · huecos: un valle entre dos ratos más fuertes que ninguna de las dos canciones explica
    fun valle(v: DoubleArray, k: Int): Double { var x = NADA; for (j in max(0, k - 100)..k) x = max(x, v[j]); var y = NADA; for (j in k..min(n - 1, k + 100)) y = max(y, v[j]); return min(x, y) - v[k] }
    val k0 = max(0, ((z - 1) / 0.05).toInt()); val k1 = min(n - 9, ((z + f.xf + 4) / 0.05).toInt())
    val va = DoubleArray(n) { valle(na, it) }; val vb = DoubleArray(n) { valle(nb, it) }; val vc = DoubleArray(n) { valle(nc, it) }
    // (de menos de 0,2 s no es un hueco: es el respiro de antes de un golpe)
    val h = DoubleArray(n); for (k in k0..k1) { val v = valle(L, k); if (v < 3) continue; var ex = 0.0; for (j in max(0, k - 5)..min(n - 1, k + 5)) ex = max(ex, max(va[j], max(vb[j], vc[j]))); h[k] = max(0.0, v - ex) }
    for (k in k0..k1 - 4) { val v = min(h[k], min(min(h[k + 1], h[k + 2]), min(h[k + 3], h[k + 4]))); if (v > m.hueco) { m.hueco = v; m.huecoT = (k + 2) * 0.05 - z } }
    // --- 2 · saltos de volumen de golpe (en 0,4 s) que no da ya la propia música (una canción que empieza o acaba de golpe, lo hace ella sola)
    //     (si es hacia abajo, tiene que quedarse abajo más de 0,2 s: si no, es el respiro de antes de un golpe)
    for (k in k0..min(k1, n - 13)) { val d = min(max(L[k + 8], max(max(L[k + 9], L[k + 10]), max(L[k + 11], L[k + 12]))) - L[k], 0.0).let { if (it < 0) it else L[k + 8] - L[k] }; var ex = abs(d); for (s in -5..5) { if (k + s < 0 || k + s + 8 >= n) continue; for (v in arrayOf(na, nb, nc)) { val dv = v[k + s + 8] - v[k + s]; ex = if (dv * d > 0 && abs(dv) >= abs(d)) 0.0 else min(ex, abs(d - dv)) } }; if (ex > m.salto) { m.salto = ex; m.saltoT = k * 0.05 - z + 0.4 } }
    // --- 3 · música fuerte de la que se va que no se llega a oír
    run {
        val a0 = dos.donde(A.c.id, 1.0, 1.0) - 1.0; var t = k0 * 0.05; val fuerte = A.fuerte - 8
        while (a0 + t < A.c.dur - 0.4) { if (NA(t) >= fuerte) { val k = Math.round(t / 0.05).toInt(); if (k >= n || la[k] < NA(t, 0) - 9) m.perdida += 0.05 }; t += 0.05 }
    }
    // --- 4 · principio de la nueva que se salta
    m.saltada = max(0.0, f.st - B.c.ana.introStart)
    // --- 5 y 6 · tonos que chocan y ritmos que no casan, con las dos a menos de 10 dB
    val an = A.c.ana; val bn = B.c.ana; val chocan = Mezcla.keyCompat(Mezcla.anaKey(an), Mezcla.anaKey(bn)) == 0.0
    val ritmos = an.conf >= 2 && bn.conf >= 2; var q = if (ritmos) an.bpm / (bn.bpm * vel) else 1.0; if (q > 1.6) q /= 2 else if (q < 0.625) q *= 2
    for (k in k0..k1) if (abs(la[k] - lb[k]) < 10 && max(la[k], lb[k]) > -38) { if (chocan) m.choque += 0.05; if (ritmos && abs(q - 1) > 0.02) m.desritmo += 0.05 }
    // --- 7 · silencio seguido
    var s = 0; for (k in k0..k1) { if (L[k] < -50) { s++; m.silencio = max(m.silencio, s * 0.05 + 0.4) } else s = 0 }
    // --- 8 · después, la nueva suena como es ella
    run { val d = ArrayList<Double>(); for (k in ((z + f.xf + 2) / 0.05).toInt() until min(n, ((z + f.xf + 9) / 0.05).toInt())) if (nb[k] > -45) d.add(L[k] - nb[k]); if (d.isNotEmpty()) { d.sort(); m.despues = d[d.size / 2] } }
    // --- 9 · el título cambia cuando la nueva ya se oye
    dos.avisos.firstOrNull { it.second == B.c.id }?.let { m.aviso = it.first - z; val k = (it.first / 0.05).toInt().coerceIn(0, n - 1); m.avisoB = lb[min(n - 1, k + 10)] - la[min(n - 1, k + 10)] }
    // --- 10 · con el ritmo cuadrado, los golpes de las dos caen a la vez
    if (Motor.cuadra(f) && B.c is Tema && A.c is Tema) m.desfase = desfase(dos.notas, A.c, B.c)
    // --- 11 · un truco se oye como la canción de la que sale: ni más fuerte ni tan flojo que parezca un hueco
    if (f.truco > 0) {
        val de = ((z + f.trT) / 0.05).toInt(); val hasta = min(n - 1, ((z + f.trT + f.trD * 0.7 - 0.4) / 0.05).toInt()); val v = (de..max(de, hasta)).map { la[it] }.sorted(); val fuerte = A.fuerte - 3   // (la izquierda sola: 3 dB menos)
        m.trucoAlto = v.last() - fuerte; m.trucoBajo = fuerte - v[v.size / 2]
    }
    // --- 12 · las dos cantando a la vez, y oyéndose las dos (a menos de 14 dB de lo fuerte de cada una)
    val ca = A.c.canta; val cb = B.c.canta
    if (ca != null && cb != null) {
        fun canta(v: List<Int>, t: Double): Boolean { var i = 0; while (i < v.size && v[i + 1] <= t * 10) i += 2; return i < v.size && v[i] <= t * 10 }
        val a0 = dos.donde(A.c.id, 1.0, 1.0) - 1.0; val hasta = if (f.truco > 0) z + f.trT else 1e9
        for (k in k0..k1) { val t = k * 0.05 + 0.2; if (t < hasta && la[k] > A.fuerte - 17 && lb[k] > B.fuerte - 17 && canta(ca, a0 + t) && canta(cb, posB(t))) m.voces += 0.05 }
    }
    val tope = elegido + 240 / max(60.0, an.bpm)
    fun mira(que: String, v: Double, lim: Double) { if (v > lim + 1e-9) m.mal.add("%s %.1f (tope %.1f)".format(que, v, lim)) }
    mira("hueco", m.hueco, 9.0); mira("salto", m.salto, if (f.truco > 0) 18.0 else if (f.style == 4 || f.style == 5) 12.0 else 9.0); mira("perdida", m.perdida, tope); mira("saltada", m.saltada, 3.0); mira("choque", m.choque, 2.0); mira("desritmo", m.desritmo, 3.5); mira("silencio", m.silencio, 1.0)
    mira("después", abs(m.despues), 1.5); if (m.aviso.isNaN()) m.mal.add("sin aviso") else { if (m.aviso < -0.1 || m.aviso > f.xf + 0.1) m.mal.add("aviso a los %.1f".format(m.aviso)); mira("aviso sin oírse", -m.avisoB, 12.0) }
    if (elige == "auto") mira("dos voces", m.voces, 1.5)
    mira("truco fuerte", m.trucoAlto, 2.5); mira("truco flojo", m.trucoBajo, 14.0)
    if (!m.desfase.isNaN()) mira("desfase ms", abs(m.desfase) * 1000, 25.0)
    return m
}

/**
 * Cuánto se separan los golpes de dos inventadas (s) cuando la segunda pasa a ser «la que suena»: de las inventadas se sabe el segundo
 * exacto de cada golpe. (Que los segundos que dice el motor son los que se oyen lo mira PruebaMezcla, con las ondas.)
 */
fun desfase(notas: List<Salida.Nota>, a: Tema, b: Tema): Double {
    val i = notas.indices.firstOrNull { it > 1 && notas[it].src == b.id && notas[it - 1].src == a.id && notas[it - 2].src == a.id } ?: return Double.NaN
    val x = notas[i - 1]; val y = notas[i - 2]; val pa = x.pos + (x.pos - y.pos) / (x.n - y.n) * (notas[i].n - x.n)
    var fa = (pa - a.calla0) * a.bpm / 60; var fb = (notas[i].pos - b.calla0) * b.bpm / 60; if (a.bpm / b.bpm > 1.6) fb *= 2 else if (b.bpm / a.bpm > 1.6) fa *= 2
    val e = fb - fa; return (e - Math.round(e)) * 60 / max(a.bpm, b.bpm)
}

/** Todos con todos. */
fun banco(cs: List<Cancion>, elige: String, elegido: Double, largas: Boolean = false, solo: Set<String> = emptySet(), hilos: Int = Runtime.getRuntime().availableProcessors()): List<Medida> {
    val ex = Executors.newFixedThreadPool(hilos)
    try {
        val solas = cs.map { c -> ex.submit(Callable { Sola(c) }) }.map { it.get() }
        val tareas = ArrayList<java.util.concurrent.Future<Medida>>()
        for (a in solas) for (b in solas) if (a !== b && (solo.isEmpty() || "${a.c.id}>${b.c.id}" in solo)) tareas.add(ex.submit(Callable {
            mide(Paso(a, b, Mezcla.fade(a.c.ana, b.c.ana, a.c.dur, false, elige, elegido, false, largas, "${a.c.id}>${b.c.id}".hashCode(), aire = a.c.aire, aireB = b.c.aire)), elegido, elige)
        }))
        return tareas.map { it.get() }
    } finally { ex.shutdown() }
}
fun fila(m: Medida) = "%-8s → %-8s %-7s at %6.1f xf %4.1f st %4.1f vel %.3f | hueco %4.1f en %5.1f · salto %4.1f en %5.1f · perdida %4.1f · saltada %4.1f · choque %4.1f · desritmo %4.1f · silencio %3.1f · dos voces %3.1f · después %4.1f · aviso %4.1f (%.0f dB)%s %s".format(
    m.p.a.c.id, m.p.b.c.id, estilo(m.p.f), m.p.f.at, m.p.f.xf, m.p.f.st, Motor.velocidad(m.p.f), m.hueco, m.huecoT, m.salto, m.saltoT, m.perdida, m.saltada, m.choque, m.desritmo, m.silencio, m.voces, m.despues, m.aviso, m.avisoB,
    (if (m.desfase.isNaN()) "" else " · desfase %.0f ms".format(m.desfase * 1000)) + (if (m.p.f.truco == 0) "" else " · truco de %.1f s, de %.1f a %.1f dB".format(m.p.f.trD, -m.trucoBajo, m.trucoAlto)), if (m.mal.isEmpty()) "" else "  <<< " + m.mal.joinToString(", "))
