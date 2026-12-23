package orbita

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// 9.0 · Las canciones del banco del fundido: ocho inventadas (con todo lo que hacía fallar los cambios) y, si se le da una
// carpeta, las que haya en ella. Lo de abajo hace de la app: los ajustes y el lector de JSON que usa Mezcla.kt.

object Prefs {
    val m = HashMap<String, Any?>()
    fun bool(k: String, d: Boolean): Boolean = (m[k] as? Boolean) ?: d
    fun num(k: String, d: Double): Double = (m[k] as? Number)?.toDouble() ?: d
    fun get(k: String): Any? = m[k]
    fun str(k: String, d: String): String = (m[k] as? String) ?: d
}
object Json {
    @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>
    fun s(v: Any?): String = v?.toString() ?: ""
}

const val SR = 48000

/** Una canción entera en memoria (o en el disco), a 48 000 Hz y en estéreo. */
abstract class Cancion(val id: String) {
    abstract val n: Int
    abstract fun lee(i: Int, dst: FloatArray, k: Int)
    val dur get() = n / SR.toDouble()
    /** Como la descodifica la app para analizarla: a 11 025 Hz, con la media de cada hueco. */
    open fun once(): Pair<FloatArray, FloatArray> {
        val m = (n.toLong() * 11025 / SR).toInt(); val l = FloatArray(m + 1); val r = FloatArray(m + 1)
        var pos = 0.0; var al = 0.0; var ar = 0.0; var c = 0; var o = 0; val b = FloatArray(8192); var i = 0
        while (i < n) {
            val k = min(4096, n - i); lee(i, b, k)
            for (j in 0 until k) { al += b[2 * j]; ar += b[2 * j + 1]; c++; pos += 11025.0 / SR; if (pos >= 1.0) { pos -= 1.0; if (o <= m) { l[o] = (al / c).toFloat(); r[o] = (ar / c).toFloat(); o++ }; al = 0.0; ar = 0.0; c = 0 } }
            i += k
        }
        return l.copyOf(o) to r.copyOf(o)
    }
    /** Dónde canta de verdad (décimas de segundo: empieza, acaba…), para medirlo; y dónde cree Nova que canta, para pensar el cambio. null: no se sabe. */
    open val canta: List<Int>? = null
    open val oida: List<Int>? = null
    /** 9.0 beta 2 · Su aire (con -Daire=URBANO, el mismo para todas). */
    open val aire: Mezcla.Aire = Mezcla.Aire.NADA
    val ana: Mezcla.Ana by lazy { val (l, r) = once(); Mezcla.Ana(Analisis.analyze(l, r, 11025) + (oida?.let { mapOf("voz" to it) } ?: emptyMap())) }
}

/** Una de verdad: «id.f32» (48 000 Hz, estéreo) e «id.11» (11 025 Hz, estéreo) en una carpeta; y, si están, «id.voz» (dónde canta, «de hasta» en segundos) y «aires.txt» («id AIRE»). Con -Doida=red, lo que ha oído Nova está en «id.red». */
class Disco(private val dir: File, id: String) : Cancion(id) {
    private fun trozos(ext: String): List<Int>? = File(dir, "$id.$ext").takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.flatMap { l -> l.trim().split(Regex("\\s+")).take(2).map { Math.round(it.toDouble() * 10).toInt() } }
    override val canta by lazy { trozos("voz") }
    override val oida by lazy { trozos(System.getProperty("oida") ?: "voz") }
    override val aire by lazy { (System.getProperty("aire") ?: File(dir, "aires.txt").takeIf { it.exists() }?.readLines()?.map { it.trim().split(" ") }?.firstOrNull { it[0] == id }?.get(1))?.let { Mezcla.Aire.valueOf(it) } ?: Mezcla.Aire.NADA }
    private val fb: FloatBuffer = mapa(File(dir, "$id.f32")); private val f11 = File(dir, "$id.11")
    override val n = fb.capacity() / 2
    override fun lee(i: Int, dst: FloatArray, k: Int) { val b = fb.duplicate(); b.position(i * 2); b.get(dst, 0, k * 2) }
    override fun once(): Pair<FloatArray, FloatArray> { val b = mapa(f11); val m = b.capacity() / 2; val l = FloatArray(m); val r = FloatArray(m); for (i in 0 until m) { l[i] = b.get(2 * i); r[i] = b.get(2 * i + 1) }; return l to r }
    private fun mapa(f: File): FloatBuffer = RandomAccessFile(f, "r").use { x -> x.channel.map(FileChannel.MapMode.READ_ONLY, 0, x.length()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer() }
}

/** Una inventada: batería, bajo, acordes y una melodía, con la fuerza (dB) que se pida en cada compás. */
class Tema(id: String, val bpm: Double, val tono: Int, val niveles: List<Double>, val apaga: Double = 0.0, val calla0: Double = 0.0, val calla1: Double = 0.0, val ritmo: Boolean = true, override val aire: Mezcla.Aire = Mezcla.Aire.NADA) : Cancion(id) {
    private val bar = 240 / bpm
    override val n = ((calla0 + niveles.size * bar + 0.9 + calla1) * SR).toInt()
    private val x: FloatArray by lazy { hace() }
    override fun lee(i: Int, dst: FloatArray, k: Int) { System.arraycopy(x, i * 2, dst, 0, k * 2) }

    private fun hz(m: Int) = 440 * 2.0.pow((m - 69) / 12.0)
    /** Una nota: suena [seg] segundos, se apaga con [cae] (s) y lleva sus armónicos. */
    private fun nota(o: FloatArray, t: Double, seg: Double, f: Double, a: Double, cae: Double, arm: DoubleArray, lado: Double = 0.0) {
        val i0 = (t * SR).toInt(); val m = min((seg * SR).toInt(), n - i0); val gl = a * cos((lado + 1) * PI / 4) * 1.414; val gr = a * sin((lado + 1) * PI / 4) * 1.414
        for ((h, ah) in arm.withIndex()) {
            val w = 2 * PI * f * (h + 1) / SR; if (f * (h + 1) > 9000) break
            val c = 2 * cos(w); var y1 = -sin(w); var y2 = -sin(2 * w)
            for (i in 0 until m) {
                val y = c * y1 - y2; y2 = y1; y1 = y
                val s = i / SR.toDouble(); val e = min(1.0, s / 0.004) * (if (cae > 0) exp(-s / cae) else 1.0) * min(1.0, (m - i) / (0.006 * SR))
                val v = y * ah * e; o[2 * (i0 + i)] += (v * gl).toFloat(); o[2 * (i0 + i) + 1] += (v * gr).toFloat()
            }
        }
    }
    private val azar = java.util.Random(id.hashCode().toLong())
    private fun ruido(o: FloatArray, t: Double, seg: Double, a: Double, cae: Double) {
        val i0 = (t * SR).toInt(); val m = min((seg * SR).toInt(), n - i0); var p = 0.0
        for (i in 0 until m) { val r = azar.nextDouble() * 2 - 1; val v = (r - p) * a * exp(-i / SR.toDouble() / cae); p = r; o[2 * (i0 + i)] += v.toFloat(); o[2 * (i0 + i) + 1] += v.toFloat() }
    }
    private fun bombo(o: FloatArray, t: Double, a: Double) {
        val i0 = (t * SR).toInt(); val m = min((0.16 * SR).toInt(), n - i0); var ph = 0.0
        for (i in 0 until m) { val s = i / SR.toDouble(); ph += 2 * PI * (48 + 90 * exp(-s / 0.025)) / SR; val v = (a * exp(-s / 0.06) * min(1.0, s / 0.001) * sin(ph)).toFloat(); o[2 * (i0 + i)] += v; o[2 * (i0 + i) + 1] += v }
    }
    private fun hace(): FloatArray {
        val o = FloatArray(n * 2); val men = tono >= 12; val raiz = 48 + tono % 12; val beat = 60 / bpm
        val esc = if (men) intArrayOf(0, 2, 3, 5, 7, 8, 10) else intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val grados = if (men) intArrayOf(0, 5, 2, 6) else intArrayOf(0, 4, 5, 3)
        val suave = doubleArrayOf(1.0, 0.35, 0.18); val lleno = doubleArrayOf(1.0, 0.5, 0.25, 0.12)
        fun g(gr: Int) = esc[gr % 7] + 12 * (gr / 7)
        for ((b, db) in niveles.withIndex()) {
            if (db.isNaN()) continue
            val a = 10.0.pow(db / 20); val t = calla0 + b * bar; val gr = grados[b % 4]; val fuerte = db > -7 && ritmo
            for (k in 0..2) nota(o, t, bar, hz(raiz + 12 + g(gr + 2 * k)), 0.075 * a, 0.0, suave, (k - 1) * 0.4)
            for (e in 0 until 8) { val q = intArrayOf(0, 2, 4, 7, 4, 2, 4, 1)[e]; nota(o, t + e * beat / 2, beat / 2, hz(raiz + 24 + g(gr + q)), 0.10 * a, 0.18, suave, if (e % 2 == 0) -0.3 else 0.3) }
            if (ritmo) for (e in 0 until (if (fuerte) 8 else 2)) nota(o, t + e * bar / (if (fuerte) 8 else 2), beat * 0.45, hz(raiz - 12 + g(gr) % 12), 0.20 * a, 0.35, lleno)
            if (fuerte) {
                for (e in 0 until 4) bombo(o, t + e * beat, 0.60 * a)
                for (e in intArrayOf(1, 3)) ruido(o, t + e * beat, 0.12, 0.16 * a, 0.035)
                for (e in 0 until 4) ruido(o, t + (e + 0.5) * beat, 0.03, 0.06 * a, 0.010)
            }
        }
        // (el último golpe se queda sonando un poco, como en las canciones que acaban en seco)
        val fin = calla0 + niveles.size * bar; val aF = 10.0.pow(niveles.last { !it.isNaN() } / 20)
        for (k in 0..2) nota(o, fin, 0.9, hz(raiz + 12 + g(2 * k)), 0.10 * aF, 0.25, suave)
        if (ritmo && niveles.last() > -7) bombo(o, fin, 0.60 * aF)
        if (apaga > 0) { val i1 = ((fin + 0.9) * SR).toInt(); val i0 = i1 - (apaga * SR).toInt(); for (i in i0 until min(i1, n)) { val q = (10.0.pow(-45.0 * (i - i0) / (i1 - i0) / 20)).toFloat(); o[2 * i] *= q; o[2 * i + 1] *= q } }
        return o
    }

    companion object {
        private fun f(n: Int, db: Double) = List(n) { db }
        /** Las ocho, y lo que tiene cada una. */
        fun todas(): List<Tema> = listOf(
            Tema("reg90", 90.0, 21, f(28, 0.0), aire = Mezcla.Aire.URBANO),                                                      // La menor · fuerte de principio a fin y acaba en seco
            Tema("reg96", 96.0, 21, f(30, 0.0), apaga = 9.0, aire = Mezcla.Aire.URBANO),                                         // el mismo tono, otro ritmo · se apaga en 9 s
            Tema("pop120", 120.0, 0, f(8, -14.0) + f(28, 0.0), aire = Mezcla.Aire.POP),                                       // Do mayor · ocho compases de intro flojita
            Tema("pop124", 124.0, 6, f(32, 0.0) + f(4, -12.0), aire = Mezcla.Aire.ELECTRO),                                       // Fa♯ mayor (choca con Do) · acaba con cuatro compases flojos
            Tema("trap140", 140.0, 9, f(2, -9.0) + f(38, 0.0), aire = Mezcla.Aire.URBANO),                                       // el doble de 70 · dos compases flojos y en seco
            Tema("bal70", 70.0, 9, f(4, -10.0) + f(14, 0.0) + f(2, -8.0), apaga = 6.0),               // la mitad de 140 · intro y final flojos
            Tema("piano", 80.0, 5, f(3, -16.0) + f(14, -8.0) + f(3, -14.0), apaga = 5.0, ritmo = false, aire = Mezcla.Aire.CALMA),  // sin batería
            Tema("corta", 100.0, 7, f(17, 0.0), calla0 = 1.5, calla1 = 3.0, aire = Mezcla.Aire.ELECTRO)                           // 45 s, con silencio al principio y al final
        )
    }
}
