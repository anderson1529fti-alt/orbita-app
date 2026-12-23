package orbita

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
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
/** Un motor con sus canciones: la primera suena por la izquierda y las demás por la derecha. */
private class Mesa(val cs: List<Cancion>, seg: Double, val ritmo: Double = 8.0, private val abre: (String) -> Dec) {
    val out = Salida((seg * SR).toInt(), ritmo); val ev = java.util.Collections.synchronizedList(ArrayList<Triple<Double, String, String>>())
    val e = NovaAudioEngine({ abre(it) }, out, object : NovaAudioEngine.Listener {
        override fun onEvent(type: String, slot: Int, src: String?, pos: Double, dur: Double, msg: String?) { ev.add(Triple(out.n / SR.toDouble(), type, src ?: "")) }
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
    val cs = listOf(Tono("a", 440.0, 60.0), Tono("b", 660.0, 30.0), Tono("c", 880.0, 20.0)); val m = Mesa(cs, 66.0) { lados(cs, it) }
    fun cola() = listOf(suave("b", 6.0, 54.0, 60.0), suave("c", 6.0, 24.0, 30.0))
    m.e.start(); Motor.carga(m.e, "a", 34.0, 0.0); m.e.setItems(0, cola())
    for (t in listOf(5.5, 8.0, 17.6, 18.5, 19.5, 21.0, 23.0)) { m.hasta(t); m.e.setItems(0, if (m.fuente(t) == "a") cola() else cola().drop(1)) }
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

private fun motor() {
    reglas(); sinComprimir()
    val ex = Executors.newFixedThreadPool(4)
    listOf(::barraPasada, ::acabaAntes, ::abreLenta, ::gananciaDeOtra, ::gananciaTarde, ::colaReenviada, ::noAbre, ::aMano, ::moverBarra, ::sinAnalisis, ::otraVez, ::aunVolviendo).map { f -> ex.submit(Callable { try { f() } catch (t: Throwable) { check(f.name, false, "error: $t") } }) }.forEach { it.get() }
    ex.shutdown(); muchasSeguidas()
}

private fun resume(nombre: String, ms: List<Medida>, ver: Boolean) {
    if (ver) for (m in ms) println(fila(m)) else for (m in ms) if (m.mal.isNotEmpty()) println(fila(m))
    fun cuenta(que: String) = ms.count { m -> m.mal.any { it.startsWith(que) } }
    val malos = ms.count { it.mal.isNotEmpty() }
    check("$nombre: ${ms.size} cambios", malos == 0, if (malos == 0) "" else "$malos mal · " + listOf("hueco", "salto", "perdida", "saltada", "choque", "desritmo", "silencio", "después", "aviso", "sin aviso", "desfase", "el motor").map { it to cuenta(it) }.filter { it.second > 0 }.joinToString(" · ") { "${it.first} ${it.second}" })
}

fun main(a: Array<String>) {
    val ver = System.getProperty("ver") != null; val partes = (System.getProperty("partes") ?: "motor,temas,estilos,disco").split(","); val carpeta = a.firstOrNull()
    if ("motor" in partes) motor()
    val temas = if ("temas" in partes || "estilos" in partes) Tema.todas() else emptyList()
    if ("temas" in partes) resume("automática, entre las ocho inventadas", banco(temas, "auto", 8.0), ver)
    if ("estilos" in partes) for (e in listOf("dj", "suave", "eco", "subida", "golpes", "filtro")) {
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
