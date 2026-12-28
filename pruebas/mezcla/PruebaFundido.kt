package orbita

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// 9.0 · Que el paso de una canción a la siguiente no falle nunca. Primero, todos los cambios entre ocho canciones inventadas
// (y entre las de una carpeta, si se da), medidos en lo que sale por el altavoz; luego, el motor en las situaciones que lo
// hacían fallar: la barra movida, una canción que acaba antes de lo que dice, una que tarda en abrirse o que no se abre…
// Uso: pruebas/mezcla/fundido.sh [carpeta con «id.f32» e «id.11»]

private var fallos = 0; private var hechas = 0
@Synchronized private fun check(que: String, bien: Boolean, info: String = "") { hechas++; if (!bien) fallos++; println((if (bien) "BIEN  " else "MAL   ") + que + (if (info.isEmpty()) "" else "  " + info)) }

// ---------------------------------------------------------------- el motor solo, con canciones que son un tono
class Tono(id: String, private val hz: Double, seg: Double, private val amp: Double = 0.2, calla: Double = 0.0) : Cancion(id) {
    override val n = ((seg + calla) * SR).toInt(); private val suena = (seg * SR).toInt()
    override fun lee(i: Int, dst: FloatArray, k: Int) { for (j in 0 until k) { val v = if (i + j < suena) (amp * sin(2 * PI * hz * (i + j) / SR)).toFloat() else 0f; dst[2 * j] = v; dst[2 * j + 1] = v } }
}
/** Una sirena: en cada segundo tiene su tono (así dos sitios de la misma canción no se anulan entre sí al juntarse). */
class Sirena(id: String, seg: Double) : Cancion(id) {
    override val n = (seg * SR).toInt()
    override fun lee(i: Int, dst: FloatArray, k: Int) { for (j in 0 until k) { val t = (i + j) / SR.toDouble(); val v = (0.2 * sin(2 * PI * (400 * t + 5 * t * t))).toFloat(); dst[2 * j] = v; dst[2 * j + 1] = v } }
}
/** Una de golpes: uno en cada medio pulso, que se apaga enseguida, y cada uno con su nota (van de ocho en ocho): se oye cuál es y cuándo empieza. */
class Golpes(id: String, private val pulso: Double, seg: Double) : Cancion(id) {
    override val n = (seg * SR).toInt()
    fun nota(k: Int) = 600.0 + 150 * Math.floorMod(k, 8)
    override fun lee(i: Int, dst: FloatArray, k: Int) {
        for (j in 0 until k) { val t = (i + j) / SR.toDouble() + 1e-9; val q = Math.floor(t / (pulso / 2)).toInt(); val s = t - q * pulso / 2; val v = (0.3 * exp(-s / 0.02) * min(1.0, s / 0.001) * sin(2 * PI * nota(q) * s)).toFloat(); dst[2 * j] = v; dst[2 * j + 1] = v }
    }
}
/** Un motor con sus canciones: la primera suena por la izquierda y las demás por la derecha. */
private class Mesa(val cs: List<Cancion>, seg: Double, val ritmo: Double = 8.0, private val abre: (String) -> Dec) {
    /** Lo que hace la app al oír que se ha pasado de canción (en el hilo del sonido). */
    @Volatile var alPasar: () -> Unit = {}
    val out = Salida((seg * SR).toInt(), ritmo); val ev = java.util.Collections.synchronizedList(ArrayList<Triple<Double, String, String>>())
    val e = NovaAudioEngine({ abre(it) }, out, object : NovaAudioEngine.Listener {
        override fun onEvent(type: String, slot: Int, src: String?, pos: Double, dur: Double, msg: String?) { ev.add(Triple(out.n / SR.toDouble(), type, src ?: "")); if (type == "gapless") alPasar() }
        override fun onSpectrum(bins: ByteArray?) {}
    }).also { out.e = it }
    /** Espera a que se haya oído hasta el segundo t (o a que esté claro que no va a llegar: un motor parado). */
    fun hasta(t: Double) {
        val meta = min(out.tope.toDouble(), t * SR); val lim = System.nanoTime() + (((meta - out.n) / SR / (if (ritmo > 0) ritmo else 4.0) + 3) * 1e9).toLong()
        while (out.n < meta && System.nanoTime() < lim) Thread.sleep(1)
    }
    fun fin(): Mesa { hasta(1e9); e.release(); return this }
    /** La amplitud de un lado entre a y b (s). */
    fun amp(lado: Int, a: Double, b: Double): Double { var s = 0.0; val i0 = (a * SR).toInt().coerceIn(0, out.n); val i1 = (b * SR).toInt().coerceIn(i0, out.n); for (i in i0 until i1) { val v = out.x[2 * i + lado].toDouble(); s += v * v }; return sqrt(2 * s / max(1, i1 - i0)) }
    fun db(lado: Int, a: Double, b: Double, ref: Double = 0.2) = 20 * log10(amp(lado, a, b) / ref + 1e-6)
    /** Las vueltas que da la onda de un lado entre a y b (s): lo que se ha movido por la canción, si se sabe su tono. */
    fun vueltas(lado: Int, a: Double, b: Double): Double {
        var k0 = -1.0; var k1 = 0.0; var c = 0; for (i in (a * SR).toInt() until min(out.n - 1, (b * SR).toInt())) { val x = out.x[2 * i + lado]; val y = out.x[2 * i + 2 + lado]; if (x < 0 && y >= 0) { val z = i + x / (x - y).toDouble(); if (k0 < 0) k0 = z else c++; k1 = z } }
        return if (c < 1) 0.0 else c * (b - a) * SR / (k1 - k0)
    }
    /** Cuándo empieza cada golpe de un lado, entre a y b: donde la fuerza sube de golpe (en trocitos de 2 ms). */
    fun ataques(lado: Int, a: Double, b: Double): List<Double> {
        val r = ArrayList<Double>(); var t = a; while (t < b) { if (amp(lado, t, t + 0.004) > 0.02 && amp(lado, t, t + 0.004) > 2.2 * amp(lado, t - 0.008, t - 0.001) && (r.isEmpty() || t - r.last() > 0.025)) r.add(t); t += 0.001 }
        return r
    }
    fun suma(a: Double, b: Double, ref: Double = 0.2) = 10 * log10((amp(0, a, b).let { it * it } + amp(1, a, b).let { it * it }) / (ref * ref) + 1e-9)
    /** El rato más largo (s) con la suma por debajo de lim dB, entre a y b. */
    fun hueco(a: Double, b: Double, lim: Double = -9.0): Double { var m = 0; var s = 0; var t = a; while (t < b) { if (suma(t, t + 0.01) < lim) { s++; m = max(m, s) } else s = 0; t += 0.01 }; return m * 0.01 }
    fun cuando(tipo: String, src: String) = ev.firstOrNull { it.second == tipo && it.third == src }?.first ?: Double.NaN
    fun veces(tipo: String, src: String) = ev.count { it.second == tipo && it.third == src }
    fun fuente(t: Double) = synchronized(out.notas) { out.notas.lastOrNull { it.n <= t * SR }?.src }
    fun barra(t: Double) = synchronized(out.notas) { out.notas.lastOrNull { it.n <= t * SR }?.pos ?: -1.0 }
}
private fun suave(b: String, xf: Double, at: Double, fin: Double, g: Float = 1f, sa: Double = 0.0) = Motor.item(b, Motor.suave(xf, at, fin, sa), g)
private fun lados(cs: List<Cancion>, src: String, tarda: Long = 0, acaba: Double = 1e9, dice: Double = -1.0): Dec { val i = cs.indexOfFirst { it.id == src }; val c = cs[i]; return Dec(c, if (i == 0) 1 else 2, if (dice > 0) dice else c.dur, tarda, min(acaba, c.dur)) }

private fun barraPasada() {
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 24.0) { lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 20.0, 0.0); m.e.setItems(0, listOf(suave("b", 8.0, 48.0, 60.0)))
    m.hasta(3.0); m.e.seek(0, 53.0); m.fin()
    val t0 = 3.2   // (la barra queda en 53 a los ~3 s: la canción acaba 7 s después, sobre los 10)
    check("mover la barra pasado el punto del cambio: la barra se queda en la canción", m.fuente(t0 + 1) == "a" && abs(m.barra(t0 + 1) - 54.2) < 0.6, "un segundo después suena «${m.fuente(t0 + 1)}» y dice %.1f".format(m.barra(t0 + 1)))
    check("y la canción sigue entera hasta casi su final, donde entra la otra sin hueco", m.db(0, 4.0, 5.5) > -1 && m.db(1, 4.0, 5.5) < -40 && m.hueco(1.0, 22.0) < 0.03 && m.db(1, 11.0, 13.0) > -1,
        "la de antes %.1f dB, la nueva %.1f dB, el hueco más largo %.2f s, la nueva luego %.1f dB".format(m.db(0, 4.0, 5.5), m.db(1, 4.0, 5.5), m.hueco(1.0, 22.0), m.db(1, 11.0, 13.0)))
}
private fun acabaAntes() {
    // dice que dura 60 s, pero se acaba en el 49,5: segundo y medio después de empezar el cambio
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 24.0, 0.0) { if (it == "a") lados(cs, it, acaba = 49.5, dice = 60.0) else lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 40.0, 0.0); m.e.setItems(0, listOf(suave("b", 8.0, 48.0, 60.0))); m.fin()
    var paso = 0.0; var t = 8.5; while (t < 14) { val x = m.db(1, t, t + 0.01); val y = m.db(1, t + 0.01, t + 0.02); if (y > -30) paso = max(paso, y - max(-30.0, x)); t += 0.01 }
    check("una canción que acaba antes de lo que dice: la nueva sube del todo enseguida, sin un golpe de volumen", m.hueco(1.0, 22.0) < 0.12 && paso < 4 && m.db(1, 10.1, 12.0) > -0.5, "hueco %.2f s, el mayor salto en 10 ms %.1f dB, la nueva a los 0,6 s %.1f dB".format(m.hueco(1.0, 22.0), paso, m.db(1, 10.1, 12.0)))
}
private fun acabaMuchoAntes() {
    // dice que dura 90 s y se acaba en el 50 (a Android lo engañan los MP3 sin índice): el cambio era en el 78, y la siguiente aún ni se había empezado
    // a abrir. (Que se acabe justo ahí importa: el último trozo leído se gasta entero, y al volver a leer ya no queda nada)
    val cs = listOf(Tono("a", 440.0, 90.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 24.0, 0.0) { if (it == "a") lados(cs, it, acaba = 49.955, dice = 90.0) else lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 49.0, 0.0); m.e.setItems(0, listOf(suave("b", 8.0, 78.0, 90.0))); m.fin()
    check("una canción que se acaba mucho antes de lo que dice: entra la siguiente, sin error y sin hueco", m.veces("error", "a") == 0 && m.veces("gapless", "b") == 1 && m.hueco(0.5, 22.0) < 0.2 && m.db(1, 3.0, 8.0) > -1,
        "${m.veces("error", "a")} errores, b entra ${m.veces("gapless", "b")} vez, hueco %.2f s, la nueva %.1f dB".format(m.hueco(0.5, 22.0), m.db(1, 3.0, 8.0)))
}
private fun abreLenta() {
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 34.0) { lados(cs, it, tarda = if (it == "b") 440 else 0) }   // (3,5 s de móvil)
    m.e.start(); Motor.carga(m.e, "a", 32.0, 0.0); m.e.setItems(0, listOf(suave("b", 6.0, 54.0, 60.0))); m.fin()
    check("una canción que tarda 3,5 s en abrirse: no se nota", m.hueco(1.0, 33.0) < 0.03 && m.veces("gapless", "b") == 1, "el hueco más largo %.2f s".format(m.hueco(1.0, 33.0)))
}
private fun gananciaDeOtra() {
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 24.0) { lados(cs, it) }
    m.e.start(); Motor.gana(m.e, "a", 1f); Motor.carga(m.e, "a", 48.0, 0.0); m.e.setItems(0, listOf(NovaAudioEngine.Item("b", 0.0, 0.0, 0.0, 0.25f)))
    m.hasta(11.2); Motor.gana(m.e, "a", 1f); m.fin()   // (la nueva ya se está preparando, pero aún se oye la de antes)
    check("el volumen de la que suena no se le pega a la que viene", abs(m.db(1, 12.3, 13.0) + 12) < 0.7 && abs(m.db(1, 16.0, 20.0) + 12) < 0.7, "la nueva: %.1f dB al entrar y %.1f dB después (tocan −12)".format(m.db(1, 12.3, 13.0), m.db(1, 16.0, 20.0)))
}
private fun gananciaTarde() {
    val cs = listOf(Tono("a", 440.0, 60.0)); val m = Mesa(cs, 16.0) { lados(cs, it) }
    m.e.start(); Motor.gana(m.e, "a", 1f); Motor.carga(m.e, "a", 0.0, 0.0); m.hasta(2.0); Motor.gana(m.e, "a", 0.355f); m.fin()
    var paso = 0.0; var t = 2.0; while (t < 14) { paso = max(paso, abs(m.db(0, t, t + 0.1) - m.db(0, t + 0.5, t + 0.6))); t += 0.05 }
    check("el volumen igualado que llega tarde entra poco a poco", paso < 2.0 && abs(m.db(0, 13.0, 15.0) + 9) < 0.4, "en medio segundo cambia %.1f dB como mucho; al final %.1f dB (tocan −9)".format(paso, m.db(0, 13.0, 15.0)))
}
private fun colaReenviada() {
    // como la app (NovaCore.manda): la cola se vuelve a mandar en cualquier momento, también en el instante del cambio, y una vez más cada vez que se pasa a otra
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 30.0), Tono("c", 880.0, 20.0)); val m = Mesa(cs, 66.0) { lados(cs, it) }
    val turno = Any(); val van = java.util.concurrent.atomic.AtomicInteger()
    fun manda() = synchronized(turno) { m.e.setItems(0, listOf(suave("b", 6.0, 54.0, 60.0), suave("c", 6.0, 24.0, 30.0)).drop(van.get())) }
    m.alPasar = { van.incrementAndGet(); Thread { manda() }.start() }
    m.e.start(); Motor.carga(m.e, "a", 34.0, 0.0); manda()
    for (t in listOf(5.5, 8.0, 17.6, 18.5, 19.5, 21.0, 22.98, 22.99, 23.0, 23.01, 23.02, 41.0, 43.5, 46.9, 47.0, 47.1)) { m.hasta(t); manda() }
    m.fin()
    check("la cola enviada otra vez en cualquier momento: cada canción entra una vez y en orden", m.veces("gapless", "b") == 1 && m.veces("gapless", "c") == 1 && m.cuando("gapless", "b") < m.cuando("gapless", "c") && m.veces("ended", "c") == 1 && m.hueco(1.0, 60.0) < 0.03,
        "b ${m.veces("gapless", "b")} vez, c ${m.veces("gapless", "c")} vez, final ${m.veces("ended", "c")}, hueco %.2f s".format(m.hueco(1.0, 60.0)))
}
private fun noAbre() {
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("c", 880.0, 30.0)); val m = Mesa(cs, 30.0) { if (it == "b") throw Exception("roto") else lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 45.0, 0.0); m.e.setItems(0, listOf(suave("b", 8.0, 52.0, 60.0), NovaAudioEngine.Item("c", 0.0, 0.0, 0.0, Float.NaN))); m.fin()
    var paso = 0.0; var t = 5.0; while (t < 20) { val x = m.db(1, t, t + 0.02); val y = m.db(1, t + 0.02, t + 0.04); if (y > -30) paso = max(paso, y - max(-30.0, x)); t += 0.02 }
    check("la siguiente no se puede abrir: entra la de después, al final y suave", m.db(0, 8.0, 10.0) > -1.5 && m.hueco(1.0, 28.0) < 0.03 && m.db(1, 16.0, 20.0) > -0.5 && paso < 9, "a 5 s del final sonaba a %.1f dB, hueco %.2f s, el mayor salto %.1f dB".format(m.db(0, 8.0, 10.0), m.hueco(1.0, 28.0), paso))
}
private fun aMano() {
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 14.0) { lados(cs, it, tarda = if (it == "b") 90 else 0) }   // (0,7 s en abrirse)
    m.e.start(); Motor.carga(m.e, "a", 0.0, 0.0); m.hasta(4.0); Motor.carga(m.e, "b", 0.0, 0.8); m.fin()
    check("cambiar a mano: la de antes sigue hasta que la nueva suena, y se va suave", m.hueco(1.0, 13.0) < 0.03 && m.db(0, 6.5, 9.0) < -50 && m.db(1, 6.5, 9.0) > -0.5, "hueco %.2f s, la de antes luego %.0f dB, la nueva %.1f dB".format(m.hueco(1.0, 13.0), m.db(0, 6.5, 9.0), m.db(1, 6.5, 9.0)))
    check("y la barra pasa a la nueva al momento", m.fuente(4.4) == "b" && m.barra(4.4) < 0.7, "a los 0,4 s: ${m.fuente(4.4)} %.1f".format(m.barra(4.4)))
}
private fun moverBarra() {
    val cs = listOf(Sirena("a", 60.0)); val m = Mesa(cs, 14.0) { lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 0.0, 0.0)
    for ((t, p) in listOf(4.0 to 30.013, 6.0 to 10.007, 8.0 to 44.021)) { m.hasta(t); m.e.seek(0, p) }; m.fin()
    // (la onda más empinada es la del segundo 50, a 900 Hz; dos a la vez pueden sumar hasta el doble)
    var paso = 0.0; for (i in SR until m.out.n - 1) paso = max(paso, abs(m.out.x[2 * i + 2] - m.out.x[2 * i]).toDouble()); val propio = 0.2 * 2 * PI * 900 / SR
    check("mover la barra: ni silencio ni chasquido", m.hueco(1.0, 13.0, -7.0) < 0.03 && paso < propio * 2, "hueco %.2f s, el mayor escalón %.1f veces el de la propia onda".format(m.hueco(1.0, 13.0, -7.0), paso / propio))
    check("y la barra queda donde se pone", abs(m.barra(9.5) - 45.5) < 0.6, "%.1f (tocan 45,5)".format(m.barra(9.5)))
}
private fun sinAnalisis() {
    // sin análisis: la canción acaba con seis segundos de silencio que nadie sabía
    val cs = listOf(Tono("a", 440.0, 50.0, calla = 6.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 24.0, 0.0) { lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 40.0, 0.0); m.e.setItems(0, listOf(suave("b", 3.0, 0.0, 0.0))); m.fin()
    check("una canción sin analizar que acaba en silencio: la nueva no espera a que termine", m.hueco(1.0, 22.0, -20.0) < 1.6, "silencio %.1f s".format(m.hueco(1.0, 22.0, -20.0)))
}
private fun otraVez() {
    val cs = listOf(Tono("a", 440.0, 12.0)); val m = Mesa(cs, 16.0) { lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 6.0, 0.0); var n = 0; while (m.veces("ended", "a") == 0 && n++ < 3000) Thread.sleep(2)
    m.e.play(0); m.fin()
    check("darle a sonar cuando ya ha acabado: empieza otra vez", m.db(0, 9.0, 14.0) > -0.5 && m.veces("ended", "a") == 1, "%.1f dB".format(m.db(0, 9.0, 14.0)))
}
private fun muchasSeguidas() {
    val cs = listOf("a", "b", "c", "d").mapIndexed { i, x -> Tono(x, 300.0 + 100 * i, 40.0) }; val m = Mesa(cs, 40.0) { lados(cs, it, tarda = 5) }
    val r = java.util.Random(3); m.e.start(); Motor.carga(m.e, "a", 0.0, 0.0); var ult = "a"
    for (k in 0 until 60) {
        Thread.sleep(r.nextInt(28).toLong())
        when (r.nextInt(5)) { 0, 1 -> { ult = cs[r.nextInt(4)].id; Motor.carga(m.e, ult, r.nextDouble() * 20, 0.8) }; 2 -> m.e.seek(0, r.nextDouble() * 20); 3 -> { m.e.pause(0); m.e.play(0) }; else -> m.e.setItems(0, listOf(suave(cs[r.nextInt(4)].id, 4.0, 34.0, 40.0))) }
    }
    m.e.setItems(0, emptyList()); Motor.carga(m.e, "b", 1.0, 0.8); val t = m.out.n / SR.toDouble(); m.hasta(t + 4)
    val hilos = Thread.getAllStackTraces().keys.count { it.name.startsWith("orbita-plato") && it.isAlive }
    check("sesenta órdenes seguidas (cargar, mover, parar, cola): suena la última y no queda nada suelto", m.fuente(t + 3) == "b" && abs(m.barra(t + 3) - 4) < 0.6 && m.db(1, t + 2, t + 4) > -0.6 && m.ev.none { it.second == "error" }, "suena ${m.fuente(t + 3)} en el %.1f, %.1f dB, %d hilos".format(m.barra(t + 3), m.db(1, t + 2, t + 4), hilos))
    m.e.release()
}
/** Tres seguidas con el ritmo cuadrado: la segunda aún vuelve a su velocidad cuando entra la tercera. */
private fun aunVolviendo() {
    val a = Tema("a", 100.0, 9, List(24) { 0.0 }); val b = Tema("b", 94.0, 9, List(18) { 0.0 }); val c = Tema("c", 98.0, 9, List(24) { 0.0 })
    val cs = listOf(b, a, c); val out = arrayOfNulls<Mesa>(1); val m = Mesa(cs, 100.0, 0.0) { src -> Dec(cs.first { it.id == src }, if (src == "b") 1 else 2) }; out[0] = m
    val f1 = Mezcla.fade(a.ana, b.ana, a.dur, false, "dj", 8.0, false, false, 1); val f2 = Mezcla.fade(b.ana, c.ana, b.dur, false, "dj", 8.0, false, false, 1)
    // para que toque pronto: el segundo cambio, tantos compases antes como quepan después del primero (b aún va casi al 1,06)
    val listaB = f1.st + (f1.xf - Motor.espera(f1)) * Motor.velocidad(f1) + 1; val f2b = Motor.antes(f2, Math.floor((f2.at - listaB) / (240 / 94.0)) * 240 / 94.0)
    m.e.start(); Motor.carga(m.e, "a", 40.0, 0.0); m.e.setItems(0, listOf(Motor.item("b", f1, 1f), Motor.item("c", f2b, 1f))); m.fin()
    val t1 = m.cuando("gapless", "b"); val t2 = m.cuando("gapless", "c")
    val d = desfase(m.out.notas, b, c)
    check("dos mezclas seguidas, con la segunda canción aún volviendo a su velocidad: los golpes siguen a la vez", t2 > t1 + 5 && abs(d) < 0.025, "entran a los %.1f y %.1f s · desfase %.0f ms".format(t1, t2, d * 1000))
}

// ---------------------------------------------------------------- 9.0 beta 2 · los trucos con que se despide la que se va
/** Un cambio con truco: empieza en el segundo r de la que se va, dura d, y la nueva entra justo después. s: desde dónde lee el rodillo. */
private fun conTruco(b: String, cual: Int, r: Double, d: Double, pulso: Double, s: Double = 0.0, antes: Double = 5.0): NovaAudioEngine.Item {
    val f = Mezcla.Fade(antes + d + 0.2, r - antes, 0.0, 6).also { it.fin = r + d; it.sa = 0.0; it.wait = antes + d; it.mark = antes + d; it.truco = cual; it.trT = antes; it.trD = d; it.trP = pulso; it.trS = s - (r - antes) }
    val g = antes.toFloat(); val h = (antes + d).toFloat(); val x = (antes + d + 0.2).toFloat()
    f.pts = floatArrayOf(0f, 1f, 0f, 16f, 20000f, 16f, g, 1f, 0f, 16f, 20000f, 16f, g + 0.01f, 0f, 0f, 16f, 20000f, 16f, h, 0f, 0f, 16f, 20000f, 16f, h + 0.005f, 0f, 1f, 16f, 20000f, 16f, x, 0f, 1f, 16f, 20000f, 16f)
    return Motor.item(b, f, 1f)
}
/** En qué segundo de lo que se oye empieza el truco (la barra de la que se va, contada hacia atrás desde que entra la nueva). */
private fun Mesa.empieza(d: Double) = cuando("gapless", "b").let { v -> val i0 = (((v - 1.0) * SR).toInt()).coerceAtLeast(0); var i = i0; while (i < out.n && abs(out.x[2 * i + 1]) < 0.01f) i++; i / SR.toDouble() - d }
private fun rodillo() {
    val a = Golpes("a", 0.6, 30.0); val cs = listOf(a, Tono("b", 2000.0, 20.0)); val m = Mesa(cs, 16.0) { lados(cs, it) }
    // tres pulsos: medio, medio · cuatro cuartos · ocho octavos, siempre el principio del último pulso (el golpe 58)
    m.e.start(); Motor.carga(m.e, "a", 10.0, 0.0); m.e.setItems(0, listOf(conTruco("b", 1, 18.0, 1.8, 0.6, 17.4))); m.fin()
    val t0 = m.empieza(1.8); val toca = listOf(0.0, 0.3, 0.6, 0.75, 0.9, 1.05) + List(8) { 1.2 + it * 0.075 }; val sale = m.ataques(0, t0 - 0.02, t0 + 1.79).map { it - t0 }
    check("el rodillo repite su último golpe a trocitos cada vez más cortos, a tiempo", sale.size == toca.size && sale.zip(toca).all { (x, y) -> abs(x - y) < 0.008 }, "salen ${sale.size} de ${toca.size}: " + sale.joinToString(" ") { "%.3f".format(it) })
    val notas = listOf(0.004, 0.304).map { m.vueltas(0, t0 + it, t0 + it + 0.04) / 0.04 }
    check("y es ese golpe, no otro", notas.all { abs(it - a.nota(58)) < 25 }, "suena a " + notas.joinToString(" y ") { "%.0f".format(it) } + " Hz (toca ${a.nota(58)})")
    check("la nueva entra al acabar, sin hueco y sin que quede nada de la otra", m.db(1, t0 + 1.83, t0 + 3) > -0.5 && m.db(0, t0 + 1.83, t0 + 3) < -50, "la nueva %.1f dB, la otra %.0f dB".format(m.db(1, t0 + 1.83, t0 + 3), m.db(0, t0 + 1.83, t0 + 3)))
}
/** Lo que avanza el plato (s de la canción) en un truco de d segundos, cuando ha pasado u (0…1) de él. */
private fun frena(u: Double, d: Double) = d * (u - 0.325 * u * u - 0.35 / 3 * u * u * u)
private fun rebobina(u: Double, d: Double) = d * 3.2 * (if (u < 0.08) u * u / 0.16 else 0.04 + 0.92 / 2.6 * (1 - Math.pow((1 - u) / 0.92, 2.6)))
private fun gira(x: Double, y: Double) = abs(400 * (y - x) + 5 * (y * y - x * x))   // (las vueltas de la Sirena entre dos segundos suyos)
private fun frenoYRebobina() {
    for ((cual, nombre) in listOf(2 to "el freno", 3 to "rebobinar")) {
        val d = 1.2; val r = 40.0; val cs = listOf(Sirena("a", 60.0), Tono("b", 2000.0, 20.0)); val m = Mesa(cs, 16.0) { lados(cs, it) }
        m.e.start(); Motor.carga(m.e, "a", 32.0, 0.0); m.e.setItems(0, listOf(conTruco("b", cual, r, d, 0.6))); m.fin(); val t0 = m.empieza(d); val mal = ArrayList<String>(); var sale = ""
        for (u in listOf(0.12, 0.25, 0.4, 0.55)) {
            val v = u + 0.1; val quiere = if (cual == 2) gira(r + frena(u, d), r + frena(v, d)) else gira(r - rebobina(u, d), r - rebobina(v, d)); val hay = m.vueltas(0, t0 + u * d, t0 + v * d)
            sale += " %.0f/%.0f".format(hay, quiere); if (abs(hay - quiere) > 1.3) mal.add("%.2f".format(u))
        }
        check("$nombre: el plato va por donde tiene que ir y a su velocidad", mal.isEmpty(), "vueltas de la onda, las que da / las que tocan:$sale")
        val fuerte = m.db(0, t0 + 0.2 * d, t0 + 0.5 * d); var paso = 0.0; for (i in (SR * 1) until m.out.n - 1) paso = max(paso, abs(m.out.x[2 * i + 2] - m.out.x[2 * i]).toDouble()); val propio = 0.2 * 2 * PI * 800 / SR * (if (cual == 3) 3.2 else 1.0)
        check("$nombre: suena fuerte, se va del todo y no da chasquidos", fuerte > -6 && m.db(0, t0 + d + 0.03, t0 + d + 1) < -50 && m.db(1, t0 + d + 0.03, t0 + d + 1) > -0.5 && paso < propio * 1.6, "%.1f dB, después %.0f; la nueva %.1f dB; el mayor escalón %.1f veces el de su onda".format(fuerte, m.db(0, t0 + d + 0.03, t0 + d + 1), m.db(1, t0 + d + 0.03, t0 + d + 1), paso / propio))
    }
}
private fun trucoSinFinal() {
    // dice que dura 60 s pero se acaba en el 39, un segundo antes del truco: no hay nada que repetir
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 40.0)); val m = Mesa(cs, 16.0, 0.0) { if (it == "a") lados(cs, it, acaba = 39.0, dice = 60.0) else lados(cs, it) }
    m.e.start(); Motor.carga(m.e, "a", 32.0, 0.0); m.e.setItems(0, listOf(conTruco("b", 1, 40.0, 1.8, 0.6, 39.4))); m.fin()
    check("un truco en una canción que se acaba antes de tiempo: entra la nueva y ya está", m.hueco(1.0, 15.0) < 0.12 && m.db(1, 8.0, 10.0) > -0.5 && m.db(0, 8.0, 10.0) < -50, "hueco %.2f s, la nueva %.1f dB, la otra %.0f dB".format(m.hueco(1.0, 15.0), m.db(1, 8.0, 10.0), m.db(0, 8.0, 10.0)))
}

private fun reglas() {
    fun p(disco: String, disco2: String, artista: String, artista2: String, carpeta: String, n: Int, m: Int) = Mezcla.pegadas(disco, disco2, artista, artista2, carpeta, n, m)
    check("dos pistas seguidas de un disco van pegadas, como en el disco", p("el disco", "el disco", "ana", "ana", "musica", 3, 4) && p("el disco", "el disco", "ana", "ana", "musica", 1003, 1004), "")
    check("dos de un disco que no van seguidas se mezclan", !p("el disco", "el disco", "ana", "ana", "musica", 3, 5) && !p("el disco", "el disco", "ana", "ana", "musica", 4, 3) && !p("el disco", "el disco", "ana", "ana", "musica", 1012, 2001), "")
    check("dos canciones sin etiquetas (Android les pone de disco el nombre de su carpeta) se mezclan", !p("download", "download", "", "", "download", 0, 0) && !p("download", "download", "ana", "ana", "download", 1, 2), "")
    check("sin número de pista, sin artista o de otro disco, se mezclan", !p("el disco", "el disco", "ana", "ana", "musica", 0, 0) && !p("el disco", "el disco", "", "", "musica", 1, 2) && !p("el disco", "otro", "ana", "ana", "musica", 1, 2), "")
}

/** Un WAV llega tal cual, con sus números como estén (de 8, 16, 24 o 32 bits, o ya con decimales): tienen que salir los mismos y ser los mismos. */
private fun sinComprimir() {
    val x = FloatArray(960) { (0.7 * sin(2 * PI * 440 * it / SR)).toFloat() }
    fun trozo(enc: Int): java.nio.ByteBuffer {
        val b = java.nio.ByteBuffer.allocate(4 * x.size + 6).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.position(6)   // (Android los da empezando donde le parece)
        for (v in x) when (enc) {
            3 -> b.put((v * 127 + 128).toInt().toByte()); 2 -> b.putShort((v * 32767).toInt().toShort()); 4 -> b.putFloat(v); 22 -> b.putInt((v * 2147483000.0).toInt())
            else -> { val i = (v * 8388607).toInt(); b.put(i.toByte()); b.put((i shr 8).toByte()); b.put((i shr 16).toByte()) }
        }
        b.limit(b.position()); b.position(6); return b
    }
    val mal = ArrayList<String>()
    for ((enc, tope) in listOf(3 to .02, 2 to 1e-4, 21 to 1e-6, 22 to 1e-6, 4 to 0.0)) {
        val d = FloatArray(x.size + 20); val n = NovaAudioEngine.aDecimales(trozo(enc), enc, d, 10); var peor = 0.0
        for (i in x.indices) peor = max(peor, abs(d[10 + i] - x[i]).toDouble())
        if (n != x.size || peor > tope || d[9] != 0f || d[10 + x.size] != 0f) mal.add("$enc: $n de ${x.size}, se aparta %.5f".format(peor))
    }
    check("un WAV suena como es, venga con los números que venga", mal.isEmpty(), mal.joinToString(" · "))
    check("y no se le piden decimales a lo que ya viene sin comprimir (duraba la mitad y sonaba a ruido)", !NovaAudioEngine.pideDecimales("audio/raw") && NovaAudioEngine.pideDecimales("audio/mpeg") && NovaAudioEngine.pideDecimales("audio/flac") && NovaAudioEngine.pideDecimales("audio/mp4a-latm"))
}

/** Dónde acaba lo fuerte de una canción (el sitio de los trucos): en las inventadas se sabe el segundo exacto de cada compás. */
private fun remates(temas: List<Tema>) {
    val mal = ArrayList<String>(); val sale = ArrayList<String>()
    for (t in temas) {
        // (el final del último compás fuerte: si detrás hay compases flojos, eso ya es irse)
        val pulso = 60 / t.bpm; val u = t.niveles.indexOfLast { it > -7 }; val ultima = u == t.niveles.size - 1; val fin = t.calla0 + (u + 1) * 4 * pulso; val r = t.ana.remate
        // sin batería no hay pulso que valga; las que se apagan, en cuanto han bajado un poco; las demás, en su último golpe (el que se queda sonando)
        val ok = if (!t.ritmo) r == null || r <= t.dur else if (r == null) false else if (t.apaga > 0 && ultima) r in fin - t.apaga - 2 * pulso..fin + 0.9 - t.apaga * 0.45 else r in fin - 0.05..fin + (if (ultima) 1.05 else 0.55) * pulso
        if (!ok) mal.add(t.id); sale.add("${t.id} %.1f (acaba en %.1f)".format(r ?: -1.0, fin))
    }
    check("dónde acaba lo fuerte de cada canción", mal.isEmpty(), sale.joinToString(" · ") + if (mal.isEmpty()) "" else " <<< $mal")
}
/** 9.0 beta 2 · La onda de la canción (para la barra del reproductor) y la forma de su sonido (para encontrar las que se parecen). */
private fun retratos(temas: List<Tema>) {
    val mal = ArrayList<String>()
    for (t in temas) {
        val o = t.ana.onda; if (o.size != Analisis.ONDA || o.any { it !in 0..35 }) { mal.add("${t.id}: ${o.size} trozos"); continue }
        // (en el centro de cada compás, lo alto que está: los flojos por debajo de los fuertes, y callada donde calla)
        fun en(s: Double) = o[(s / t.dur * o.size).toInt().coerceIn(0, o.size - 1)]
        val c = 240 / t.bpm; val llega = t.calla0 + t.niveles.size * c - t.apaga; val fuertes = t.niveles.indices.filter { t.niveles[it] == t.niveles.max() && t.calla0 + (it + 1) * c < llega }.map { en(t.calla0 + (it + 0.5) * c) }; val flojos = t.niveles.indices.filter { t.niveles[it] < t.niveles.max() - 7 && t.calla0 + (it + 1) * c < llega }.map { en(t.calla0 + (it + 0.5) * c) }
        if (fuertes.min() < 25 || flojos.isNotEmpty() && flojos.max() > fuertes.min() - 4 || t.calla0 > 1 && en(0.5) != 0) mal.add("${t.id}: fuertes ${fuertes.min()}, flojos ${flojos.maxOrNull()}, al principio ${en(0.5)}")
    }
    check("la onda de cada canción enseña dónde va fuerte, dónde floja y dónde calla", mal.isEmpty(), mal.joinToString(" · "))
    fun de(id: String) = temas.first { it.id == id }.ana
    val igual = Mezcla.parecen(de("reg90"), de("reg96")); val batería = Mezcla.parecen(de("pop120"), de("corta")); val piano = Mezcla.parecen(de("pop120"), de("piano"))
    val (l, r) = temas.first { it.id == "pop124" }.once(); val baja = Mezcla.Ana(Analisis.analyze(FloatArray(l.size) { l[it] * 0.3f }, FloatArray(r.size) { r[it] * 0.3f }, 11025)); val misma = Mezcla.parecen(de("pop124"), baja)
    // (más baja tiene menos energía, pero la forma es la misma)
    check("la forma del sonido no cambia con el volumen", baja.forma != null && baja.forma!!.indices.all { abs(baja.forma!![it] - de("pop124").forma!![it]) <= 1 }, "${baja.forma?.toList()} y ${de("pop124").forma?.toList()}")
    check("una canción se parece a sí misma, una con batería a otra con batería, y un piano a ninguna de ellas", misma > 0.6 && igual > 0.6 && batería > piano + 0.2 && piano < 0.2, "la misma más baja %.2f · dos de reguetón %.2f · dos con batería %.2f · con un piano %.2f".format(misma, igual, batería, piano))
}
private fun motor() {
    reglas(); sinComprimir()
    val ex = Executors.newFixedThreadPool(4)
    listOf(::barraPasada, ::acabaAntes, ::acabaMuchoAntes, ::abreLenta, ::gananciaDeOtra, ::gananciaTarde, ::colaReenviada, ::noAbre, ::aMano, ::moverBarra, ::sinAnalisis, ::otraVez, ::aunVolviendo, ::rodillo, ::frenoYRebobina, ::trucoSinFinal).map { f -> ex.submit(Callable { try { f() } catch (t: Throwable) { check(f.name, false, "error: $t") } }) }.forEach { it.get() }
    ex.shutdown(); muchasSeguidas()
}

private fun resume(nombre: String, ms: List<Medida>, ver: Boolean) {
    if (ver) for (m in ms) println(fila(m)) else for (m in ms) if (m.mal.isNotEmpty()) println(fila(m))
    fun cuenta(que: String) = ms.count { m -> m.mal.any { it.startsWith(que) } }
    val malos = ms.count { it.mal.isNotEmpty() }
    println("      ${ms.groupingBy { estilo(it.p.f) }.eachCount().toList().sortedByDescending { it.second }.joinToString(" · ") { "${it.first} ${it.second}" }}" + ms.filter { it.voces > 0 }.let { v -> if (v.isEmpty()) "" else " · dos voces a la vez en ${v.size}, %.1f s en total, la que más %.1f s".format(v.sumOf { it.voces }, v.maxOf { it.voces }) })
    check("$nombre: ${ms.size} cambios", malos == 0, if (malos == 0) "" else "$malos mal · " + listOf("hueco", "salto", "perdida", "saltada", "choque", "desritmo", "silencio", "después", "aviso", "sin aviso", "desfase", "dos voces", "truco", "el motor").map { it to cuenta(it) }.filter { it.second > 0 }.joinToString(" · ") { "${it.first} ${it.second}" })
}

fun main(a: Array<String>) {
    val ver = System.getProperty("ver") != null; val partes = (System.getProperty("partes") ?: "motor,temas,estilos,disco").split(","); val carpeta = a.firstOrNull()
    if ("motor" in partes) motor()
    val temas = if ("temas" in partes || "estilos" in partes) Tema.todas() else emptyList()
    if ("temas" in partes) { remates(temas); retratos(temas) }
    if ("temas" in partes) resume("automática, entre las ocho inventadas", banco(temas, "auto", 8.0), ver)
    if ("estilos" in partes) for (e in listOf("dj", "suave", "eco", "subida", "golpes", "filtro", "rodillo", "freno", "rebobina")) {
        val pares = temas.flatMap { x -> temas.filter { it !== x }.map { "${x.id}>${it.id}" } }.filterIndexed { i, _ -> i % 4 == e.length % 4 }.toSet()
        resume("«$e» elegida a mano", banco(temas, e, 8.0, solo = pares), ver)
    }
    // las canciones de una carpeta: «id.f32» (48 kHz, dos canales) e «id.11» (11 025 Hz, una). Con -Destilo, -Dseg y -Dlargas, como si se eligiera en Ajustes
    if (carpeta != null && "disco" in partes) {
        val d = File(carpeta); val cs = d.list()!!.filter { it.endsWith(".f32") }.map { it.removeSuffix(".f32") }.sorted().map { Disco(d, it) }; val solo = System.getProperty("solo")?.split(",")?.toSet() ?: emptySet()
        val seg = System.getProperty("seg")?.toDouble() ?: 8.0; val largas = System.getProperty("largas") != null
        for (e in (System.getProperty("estilo") ?: "auto").split(",")) resume("«$e» de %.0f s%s entre las de la carpeta".format(seg, if (largas) ", largas," else ""), banco(cs, e, seg, largas, solo), ver)
    }
    println(if (fallos == 0) "TODO BIEN ($hechas)" else "$fallos de $hechas MAL"); kotlin.system.exitProcess(if (fallos == 0) 0 else 1)
}
