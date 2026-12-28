package __PACKAGE__

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Fase 4, parte 2 · Cómo se pasa de una canción a la siguiente (las mezclas automáticas) y el sonido: lo mismo que
 * «planMix», «naFade», «keyCompat» y «normGainFor» de la parte web, número a número. Sin nada de Android.
 */
object Mezcla {
    /** Un análisis guardado (lo que devuelve [Analisis.analyze], leído de vuelta). */
    class Ana private constructor(l: Lee) {
        constructor(m: Map<String, Any?>) : this(Lee(m))
        /** (9.0 beta 2 · se lee y se suelta: el registro entero no se queda en memoria, que con miles de canciones eran muchos megas) */
        private class Lee(val m: Map<String, Any?>) { fun d(k: String, def: Double): Double = (m[k] as? Number)?.toDouble() ?: def; fun has(k: String) = m[k] is Number }
        val introStart = l.d("introStart", 0.0); val introLoud = l.d("introLoud", 0.0)
        val outroEnd: Double? = if (l.has("outroEnd")) l.d("outroEnd", 0.0) else null
        val fadeStart: Double? = if (l.has("fadeStart")) l.d("fadeStart", 0.0) else null
        val bpm = l.d("bpm", 0.0); val conf = l.d("conf", 0.0)
        val gridIn = if (l.has("gridIn")) l.d("gridIn", 0.0) else Double.NaN
        val gridOut = if (l.has("gridOut")) l.d("gridOut", 0.0) else Double.NaN
        val downIn = if (l.has("downIn")) l.d("downIn", 0.0) else Double.NaN
        val downOut = if (l.has("downOut")) l.d("downOut", 0.0) else Double.NaN
        val barSure = l.d("barSure", 0.0)
        val rms = if (l.has("rms")) l.d("rms", 0.0) else Double.NaN
        val key = if (l.has("key")) l.d("key", -1.0).toInt() else -1
        val keyConf = l.d("keyConf", 0.0)
        val energy = l.d("energy", 0.0); val bright = l.d("bright", 0.0); val rate = l.d("rate", 0.0)
        val dur = l.d("dur", 0.0)
        /** Si se sabe su energía y su brillo, y si se escuchó con la 9.0 beta 2 o después (dónde canta, dónde acaba lo fuerte, su forma…). */
        val conEnergia = l.has("energy"); val conBrillo = l.has("bright"); val alDia = l.m["e90"] != null
        /** 8.4 beta 3 · la fuerza (dB) de cada compás del principio (desde downIn) y del final (desde eOutT), y lo fuerte. */
        val eIn: IntArray? = ints(l.m["eIn"]); val eOut: IntArray? = ints(l.m["eOut"])
        val eOutT = if (l.has("eOutT")) l.d("eOutT", 0.0) else Double.NaN
        val eLoud = l.d("eLoud", -99.0)
        private fun ints(v: Any?): IntArray? = (v as? List<*>)?.let { x -> IntArray(x.size) { (x[it] as? Number)?.toInt() ?: -99 } }?.takeIf { it.size >= 8 }
        /** 9.0 beta 2 · dónde acaba lo fuerte (detrás solo queda la cola de su último golpe, o que se va apagando); null, no se sabe. */
        val remate: Double? = if (l.has("remate")) l.d("remate", 0.0) else null
        /** 9.0 beta 2 · la onda: lo alta que está en cada trozo (0…35); vacía, si no se sabe. Y la forma de su sonido: lo que pesa cada banda y cuánto se mueve (dB). */
        val onda: IntArray = (l.m["onda"] as? String)?.let { s -> IntArray(s.length) { max(0, Character.digit(s[it], 36)) } } ?: IntArray(0)
        val forma: IntArray? = (l.m["forma"] as? List<*>)?.let { x -> IntArray(x.size) { (x[it] as? Number)?.toInt() ?: 0 } }?.takeIf { it.size == 20 }
        /** Qué parte de la canción es cantada (0…1); NaN, no se sabe. */
        val vocal: Double by lazy { val v = voz; if (v == null || dur <= 0) Double.NaN else min(1.0, v.indices.step(2).sumOf { v[it + 1] - v[it] } / 10.0 / dur) }
        /** 9.0 beta 2 · dónde canta: empieza, acaba, empieza, acaba… en décimas de segundo; vacío, no canta; null, no se sabe. */
        val voz: IntArray? = tramos(l.m["voz"])
        /** 9.0 beta 2 · las veces que suena su estribillo (NovaEscucha.coro), igual; vacío, no tiene o no está claro; null, no se sabe. */
        val coro: IntArray? = tramos(l.m["coro"])
        private fun tramos(v: Any?): IntArray? = (v as? List<*>)?.let { x -> IntArray(x.size / 2 * 2) { (x[it] as? Number)?.toInt() ?: 0 } }
        /** 9.0 beta 2 · lo sabe de verdad: por su voz separada en el karaoke, no de oído. */
        val separada = l.has("sepa")
        fun canta(t: Double): Boolean { val v = voz ?: return false; val x = (t * 10).toInt(); var i = 0; while (i < v.size && v[i + 1] <= x) i += 2; return i < v.size && v[i] <= x }
        /** Cuántos segundos canta entre dos momentos. */
        fun cantado(de: Double, hasta: Double): Double { val v = voz ?: return 0.0; var s = 0.0; for (i in v.indices step 2) s += max(0.0, min(hasta, v[i + 1] / 10.0) - max(de, v[i] / 10.0)); return s }
    }

    /** Los ajustes de sonido (los de la web: «aDirect», «eq», «mixStyle», «mixLen»…). */
    object Aud {
        val direct get() = Prefs.bool("aDirect", false)
        val level get() = Prefs.bool("aLevel", true)
        val mix: String get() = Prefs.get("mixStyle") as? String ?: (if ((Prefs.get("xfade") as? Number)?.toDouble() == 0.0) "corte" else "auto")
        val mixLen: Double get() = Prefs.num("mixLen", 8.0)
        /** 6.2 · «Mezclas largas»: cuando el ritmo encaja, de 16 a 32 compases y con la velocidad cambiada sin cambiar el tono. */
        val long: Boolean get() = Prefs.bool("mixLong", false)
    }

    private fun jr(x: Double): Double = Math.floor(x + 0.5)

    // ---------------------------------------------------------------- la tonalidad (rueda de Camelot)
    val KEY_NAMES = listOf("Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si")
    private val CAM_MAJ = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)
    private val CAM_MIN = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)
    fun anaKey(a: Ana?): Int = if (a != null && a.key >= 0 && a.keyConf >= 0.1) a.key else -1
    fun keyName(k: Int): String = if (k < 0) "" else KEY_NAMES[k % 12] + (if (k >= 12) " menor" else " mayor")
    /** 1 la misma · 0,85 vecina o relativa · 0,5 no se sabe · 0,35 a dos pasos · 0 chocan. */
    fun keyCompat(ka: Int, kb: Int): Double {
        if (ka < 0 || kb < 0) return 0.5
        val an = if (ka < 12) CAM_MAJ[ka] else CAM_MIN[ka - 12]; val am = if (ka < 12) 'B' else 'A'
        val bn = if (kb < 12) CAM_MAJ[kb] else CAM_MIN[kb - 12]; val bm = if (kb < 12) 'B' else 'A'
        val d0 = abs(an - bn) % 12; val d = min(d0, 12 - d0)
        return if (am == bm) when (d) { 0 -> 1.0; 1 -> 0.85; 2 -> 0.35; else -> 0.0 } else when (d) { 0 -> 0.85; 1 -> 0.5; else -> 0.0 }
    }

    // ---------------------------------------------------------------- 9.0 beta 2 · lo que se parecen
    /**
     * Cuánto se parecen dos canciones por cómo suenan (1, la misma; 0,6, como dos de un mismo artista; menos de 0,3, dos cualesquiera):
     * su energía, su brillo, sus golpes, la forma de su sonido y cuánto cantan. Lo que cuenta cada cosa se ha medido buscando, entre
     * 529 trozos de música, cuáles eran del mismo artista. Si de alguna no se sabe la forma, con lo demás.
     */
    fun parecen(a: Ana, b: Ana): Double {
        fun d(x: Double, y: Double, s: Double) = (x - y) / s * ((x - y) / s)
        var s = 4 * d(a.energy, b.energy, 0.13) + 0.5 * d(a.bright, b.bright, 0.2) + 0.5 * d(a.rate, b.rate, 2.4); var n = 5.0
        val x = a.forma; val y = b.forma
        if (x != null && y != null) { for (k in 0 until 10) s += d(x[k].toDouble(), y[k].toDouble(), 6.0) + 0.3 * d(x[k + 10].toDouble(), y[k + 10].toDouble(), 3.0); n += 13 }
        if (!a.vocal.isNaN() && !b.vocal.isNaN()) { s += 2 * d(a.vocal, b.vocal, 0.35); n += 2 }
        return Math.exp(-s / n / 1.7)
    }

    // ---------------------------------------------------------------- 9.0 beta 2 · si dos canciones casan
    /**
     * Lo que se mira de una canción para saber si casa con otra: su ritmo, su tono, su fuerza, sus géneros, cómo suena y si canta justo
     * al empezar y al acabar. Se hace una vez por canción; luego se compara con miles.
     */
    class Perfil(val a: Ana?, val generos: Set<String> = emptySet(), bpm: Double = a?.bpm ?: 0.0, conf: Double = a?.conf ?: 0.0, val tono: Int = anaKey(a), val energia: Double = a?.energy ?: Double.NaN, val id: String = "") {
        /** Su ritmo, en logaritmos (así, la distancia entre dos es en proporción); NaN, si no está claro. */
        val lb = if (bpm > 0 && conf >= 1.5) ln(bpm) else Double.NaN
        /** Qué parte de sus primeros y de sus últimos segundos canta (0…1). */
        val entraCantando = a?.let { it.cantado(it.introStart, it.introStart + BORDE) / BORDE } ?: 0.0
        val saleCantando = a?.let { val z = it.remate ?: it.outroEnd ?: it.dur; it.cantado(z - BORDE, z) / BORDE } ?: 0.0
    }
    private const val BORDE = 8.0
    private val OCTAVA = ln(2.0)
    /** Lo lejos que quedan sus ritmos (.05, un 5 %), con el doble y la mitad como el mismo; NaN, si alguno no está claro. */
    fun lejos(a: Perfil, b: Perfil): Double { val d = abs(a.lb - b.lb) % OCTAVA; return min(d, OCTAVA - d) }
    /** El tono [k] (0–11 mayor, 12–23 menor), [d] semitonos más arriba. */
    fun mueve(k: Int, d: Int): Int = if (k < 0) k else if (k < 12) (k + d + 12) % 12 else 12 + (k - 12 + d + 12) % 12
    /** Lo bien que casa el tono de b después de a si se la puede mover medio tono (que casi no se nota). */
    fun tonoMovido(ka: Int, kb: Int): Double { val k = keyCompat(ka, kb); return if (k >= 0.85 || ka < 0 || kb < 0) k else max(k, 0.95 * max(keyCompat(ka, mueve(kb, 1)), keyCompat(ka, mueve(kb, -1)))) }

    /**
     * Lo bien que va [b] detrás de [a], de 0 a 1. Es la única cuenta de «estas dos pegan» que hay en Órbita: la usan la radio, la
     * ruleta, «Más como esta», las mezclas, «Todo mi Órbita» y la Mezcla de DJ (cada una le suma lo suyo: tus gustos, la hora, la ola
     * de energía…). Cuenta que vayan al mismo ritmo (o al doble), que sus tonos casen (menos si los ritmos no cuadran, que entonces no
     * suenan a la vez), que suenen parecido y que sean de lo mismo; y resta si la fuerza cae de golpe o si las dos cantan justo donde
     * se juntan. Lo que no se sabe, ni suma ni resta. [medio]: a la nueva se la puede mover medio tono (en la Mezcla de DJ). (9.0 beta 6 ·
     * y cuenta lo que has dicho de los cambios: qué te importa más, y las parejas que te han gustado o no; ver [tuyo].)
     */
    fun casan(a: Perfil, b: Perfil, medio: Boolean = false, lejos: Double = lejos(a, b)): Double {
        // (hasta un 8 % se cuadran sin que se note, y pueden ir juntas; más lejos, no: ahí hay un escalón y luego va a menos)
        val r = if (lejos.isNaN()) 0.4 else alRitmo(lejos)
        val k = 0.5 + ((if (medio) tonoMovido(a.tono, b.tono) else keyCompat(a.tono, b.tono)) - 0.5) * (0.25 + 0.75 * r)
        val s = if (a.a != null && b.a != null) parecen(a.a, b.a) else 0.4
        val g = if (a.generos.isEmpty() || b.generos.isEmpty()) 0.45 else if (a.generos.any { it in b.generos }) 1.0 else 0.0
        val cae = a.energia - b.energia - 0.12; val t = tuyo; val p = t?.pesos; val q = t?.pareja(a.id, b.id) ?: 0.0
        val bien = if (p == null) PESOS[0] * r + PESOS[1] * k + PESOS[2] * s + PESOS[3] * g else PESOS[0] * p[0] * r + PESOS[1] * p[1] * k + PESOS[2] * p[2] * s + PESOS[3] * p[3] * g
        return (bien - (if (cae > 0) 0.6 * cae else 0.0) - 0.06 * a.saleCantando * b.entraCantando + (if (q > 0) 0.12 * q else 0.4 * q)).coerceIn(0.0, 1.0)
    }
    /** Lo que cuenta cada cosa: el ritmo, el tono, cómo suenan y el género. */
    val PESOS = doubleArrayOf(0.28, 0.26, 0.28, 0.18)
    private fun alRitmo(lejos: Double) = if (lejos <= 0.08) 1 - 0.25 * (lejos / 0.08) * (lejos / 0.08) else 0.5 / (1 + (lejos - 0.08) * (lejos - 0.08) / 0.01)
    /** Lo que casan dos en cada una de esas cosas, de 0 a 1 (NaN: no se sabe). */
    fun rasgos(a: Perfil, b: Perfil): FloatArray = floatArrayOf(lejos(a, b).let { if (it.isNaN()) Float.NaN else alRitmo(it).toFloat() }, if (a.tono < 0 || b.tono < 0) Float.NaN else keyCompat(a.tono, b.tono).toFloat(),
        if (a.a == null || b.a == null) Float.NaN else parecen(a.a, b.a).toFloat(), if (a.generos.isEmpty() || b.generos.isEmpty()) Float.NaN else if (a.generos.any { it in b.generos }) 1f else 0f)

    // ---------------------------------------------------------------- 9.0 beta 6 · lo que has dicho de los cambios
    /** Lo que Nova ha aprendido de tus «¿Qué tal este cambio?» ([Paladar]), para lo que se decide aquí. Null: nada todavía. */
    interface Tuyo {
        /** Cuánto más a menudo sale cada manera de cambiar ([clase]: como [Fade.style]) en esa música ([Aire]): 1, como de serie; 0, nunca. */
        fun truco(clase: Int, aire: Int): Double
        /** Lo que duran los cambios, comparados con lo que has elegido en Ajustes. */
        val largo: Double
        /** Lo que tienen que casar los tonos de dos canciones para que vayan juntas. */
        val tono: Double
        /** Lo que se pueden pisar dos voces (s). */
        val pisa: Double
        /** Estas dos, en este orden: 1, te gustó; −1, dijiste que no pegaban; 0, nada. */
        fun pareja(a: String, b: String): Double
        /** Lo que te importa cada una de las cosas de [PESOS] (1: como de serie). */
        val pesos: DoubleArray
        /** Cuánto más cuenta, al elegir la siguiente, que case con la que suena (1: como de serie). */
        val exige: Double
    }
    @Volatile var tuyo: Tuyo? = null

    // ---------------------------------------------------------------- el volumen igualado
    const val TARGET_DB = -10.0
    fun normGain(a: Ana?, level: Boolean = Aud.level, direct: Boolean = Aud.direct): Double {
        if (!level || direct || a == null || !a.rms.isFinite()) return 1.0
        return 10.0.pow(max(-9.0, min(4.0, TARGET_DB - a.rms)) / 20)
    }

    // ---------------------------------------------------------------- 9.0 · el cambio de una canción a la siguiente
    /**
     * Un cambio, listo para que el motor lo toque tal cual (NovaAudioEngine.Item). at: en qué segundo de la que se va empieza (0: al
     * final); xf: cuánto dura (0: pegadas); st: por qué segundo empieza la que entra; style: cómo es (0 suave, 1 filtro, 2 DJ, 3 eco,
     * 4 a golpes, 5 subida, 6 rodillo, 7 freno, 8 rebobina), solo para contarlo. Lo demás, en segundos desde at: la partitura (pts), cuándo empieza a sonar la nueva
     * (wait), cuándo pasa a ser «la que suena» (mark) y el eco. fin: hasta dónde se oye la que se va; sa: desde dónde se oye la que
     * entra (por si hay que improvisar un fundido: se ha movido la barra, la siguiente no se abre…).
     */
    class Fade(var xf: Double = 0.0, var at: Double = 0.0, var st: Double = 0.0, val style: Int? = null) {
        var rate = 1.0; var gridA = 0.0; var beatA = 0.0; var gridB = 0.0; var beatB = 0.0
        var pts: FloatArray? = null
        var wait = 0.0; var mark = -1.0; var fin = 0.0; var sa = -1.0
        var ecoT = -1.0; var ecoBeat = 0.0; var ecoG = 0.0
        /** 9.0 beta 2 · El truco con que se despide la que se va (ver NovaAudioEngine.Item): cuál, cuándo empieza, lo que dura, el pulso y desde dónde lee. */
        var truco = 0; var trT = -1.0; var trD = 0.0; var trP = 0.0; var trS = 0.0
        /** Los segundos en que se oyen las dos o cambia algo (para contarlo). */
        val dur get() = xf
    }

    /**
     * ¿Van pegadas, como en el disco? Solo dos pistas seguidas de un disco de verdad: a las canciones sin etiquetas, Android les pone
     * de disco el nombre de su carpeta, y no por eso son un disco. (Los nombres, ya normalizados; "" si no se saben.)
     */
    fun pegadas(disco: String, disco2: String, artista: String, artista2: String, carpeta: String, pista: Int, pista2: Int): Boolean =
        disco.isNotEmpty() && disco == disco2 && disco != carpeta && artista.isNotEmpty() && artista == artista2 && pista > 0 && pista2 == pista + 1

    /** Una partitura se escribe por líneas (lo que se oye cada una y sus filtros), cada una con sus momentos; al final se juntan en filas. */
    private class Partitura(private val xf: Double) {
        private class Linea(val log: Boolean, val ini: Double) {
            val t = ArrayList<Double>(); val v = ArrayList<Double>()
            fun en(x: Double): Double {
                if (t.isEmpty()) return ini
                if (x <= t[0]) return v[0]
                for (i in 1 until t.size) if (x < t[i]) { val k = (x - t[i - 1]) / (t[i] - t[i - 1]); return if (log) v[i - 1] * (v[i] / v[i - 1]).pow(k) else v[i - 1] + (v[i] - v[i - 1]) * k }
                return v.last()
            }
        }
        private val l = arrayOf(Linea(false, 1.0), Linea(false, 0.0), Linea(true, FUERA_ALTO), Linea(true, FUERA_BAJO), Linea(true, FUERA_ALTO))
        private fun pon(k: Int, p: Array<out Pair<Double, Double>>): Partitura {
            for ((t, v) in p) { val x = t.coerceIn(0.0, xf); if (l[k].t.isNotEmpty() && x <= l[k].t.last()) { if (x == l[k].t.last()) l[k].v[l[k].v.size - 1] = v; continue }; l[k].t.add(x); l[k].v.add(v) }
            return this
        }
        /** Cuánto se oye la que se va y la que entra (0…1: el motor lo pasa por un seno, para que la suma no suba ni baje). */
        fun a(vararg p: Pair<Double, Double>) = pon(0, p)
        fun b(vararg p: Pair<Double, Double>) = pon(1, p)
        /** Los filtros, en Hz: el paso alto y el paso bajo de la que se va, y el paso alto de la que entra. */
        fun altoA(vararg p: Pair<Double, Double>) = pon(2, p)
        fun bajoA(vararg p: Pair<Double, Double>) = pon(3, p)
        fun altoB(vararg p: Pair<Double, Double>) = pon(4, p)
        fun filas(): FloatArray {
            val ts = java.util.TreeSet<Double>().apply { add(0.0); add(xf); l.forEach { addAll(it.t) } }.toList(); val o = FloatArray(ts.size * 6)
            for ((i, t) in ts.withIndex()) { o[i * 6] = t.toFloat(); for (k in 0 until 5) o[i * 6 + 1 + k] = l[k].en(t).toFloat() }
            return o
        }
    }
    private const val FUERA_ALTO = 16.0
    private const val FUERA_BAJO = 20000.0
    /** 9.0 beta 2 · El aire de una canción: qué cambios le van (lo dice su género, ver Cerebro.aire). */
    enum class Aire { NADA, URBANO, ELECTRO, LATINO, POP, CALMA }
    /** Lo que le va a cada uno cuando dos canciones no casan, y cuánto más que lo demás: eco, a golpes, subida, rodillo, freno y rebobina. */
    private val TRUCOS = mapOf(
        Aire.NADA to intArrayOf(50, 10, 10, 8, 6, 0), Aire.URBANO to intArrayOf(50, 20, 8, 15, 15, 7), Aire.ELECTRO to intArrayOf(40, 15, 25, 25, 5, 0),
        Aire.LATINO to intArrayOf(70, 20, 0, 10, 0, 0), Aire.POP to intArrayOf(50, 8, 12, 8, 9, 0), Aire.CALMA to intArrayOf(1, 0, 0, 0, 0, 0))
    /** Los que solo miran el ritmo de la que se va (la nueva puede no tenerlo). */
    private val SOLO_A = setOf("eco", "subida", "rodillo", "freno", "rebobina")
    /** 9.0 beta 2 · lo que se pueden pisar dos voces en un cambio sin que moleste (s): la cola de una palabra. */
    private const val SUSPIRO = 0.5

    /**
     * Cómo se pasa de a (que dura durA) a b. Las dos reglas que no se rompen nunca: la que se va suena hasta su final (o hasta que
     * ella sola empieza a apagarse) y la que entra se oye desde su principio.
     *
     * Con el ritmo parecido (hasta un 8 % se cuadra, sin cambiar el tono) y tonos que casan, como un DJ: el primer «uno» de la nueva cae
     * en un «uno» de la otra, van a la vez unos compases y los graves cambian de manos a la mitad; si la nueva empieza flojita, su
     * principio va por debajo y lo fuerte llega justo cuando se va la otra. Si no casan, no se pisan: la que se va acaba en su último
     * compás y deja un eco, y la nueva entra en ese mismo «uno»; o, de vez en cuando, el truco que le va a su música ([aire], y el de la
     * nueva, [aireB]; [previo]: el cambio de antes, para no repetirlo). Sin ritmo claro, un fundido.
     */
    fun fade(pA: Ana?, tA: Ana?, durA: Double, albumPair: Boolean, mixSel: String = Aud.mix, mixLenSel: Double = Aud.mixLen, direct: Boolean = Aud.direct, long0: Boolean = Aud.long, seed: Int = 0, level: Boolean = Aud.level,
             aire: Aire = Aire.NADA, aireB: Aire = Aire.NADA, previo: Int = 0, tuyo: Tuyo? = Mezcla.tuyo): Fade {
        if (albumPair) return Fade()
        val dur = if (durA > 0) durA else pA?.dur ?: 0.0
        val oye = if (tA != null && tA.introStart > 0.3) tA.introStart - 0.03 else 0.0                                  // desde dónde se oye b
        val acaba = pA?.outroEnd?.takeIf { it > 0 && it.isFinite() }?.let { if (dur > 0) min(dur, it) else it } ?: dur   // hasta dónde se oye a
        if (mixSel == "corte") return Fade(0.0, if (pA != null && dur - acaba > 0.4) acaba else 0.0, oye)
        val quiere = (mixLenSel * (tuyo?.largo ?: 1.0)).coerceIn(2.0, 16.0)
        if (pA == null || acaba <= 0) return Fade(quiere, 0.0, oye, 0).apply { sa = oye }
        return Cambio(pA, tA, dur, acaba, oye, quiere, long0 && !direct, normGain(pA, level, direct), normGain(tA, level, direct), aire, aireB, tuyo).hace(mixSel, direct, seed, previo)
    }

    private class Cambio(val a: Ana, val b: Ana?, val dur: Double, val acaba: Double, val oye: Double, val quiere: Double, val largo: Boolean, ga: Double, gb: Double, val aire: Aire, val aireB: Aire, val tuyo: Tuyo?) {
        /** Dónde empieza a apagarse la que se va (si acaba en seco, su final). */
        val baja = a.fadeStart?.takeIf { it > 0 && acaba - it > 1.5 } ?: acaba
        val seApaga = baja < acaba
        val hk = keyCompat(anaKey(a), anaKey(b))
        /** Con lo que has dicho: cuánto te va cada manera de cambiar en esta música, lo que tienen que casar los tonos para ir juntas y lo que se pueden pisar dos voces. */
        private fun va(clase: Int) = tuyo?.truco(clase, aire.ordinal) ?: 1.0
        private val tonos = tuyo?.tono ?: 0.35; private val suspiro = min(SUSPIRO, tuyo?.pisa ?: SUSPIRO)
        val ritmoA = a.bpm > 0 && a.conf >= 1.5 && a.downOut.isFinite(); val ritmoB = b != null && b.bpm > 0 && b.conf >= 1.5 && b.downIn.isFinite()
        val claros = ritmoA && ritmoB && a.conf >= 2 && b!!.conf >= 2
        val compA = if (ritmoA) 240 / a.bpm else 2.0; val compB = if (ritmoB) 240 / b!!.bpm else 2.0
        // 140 y 70 son el mismo ritmo: se cuadra el pulso lento de las dos
        private val r0 = if (ritmoA && ritmoB) a.bpm / b!!.bpm else 1.0
        val dobleA = if (r0 > 1.6) 2 else 1; val dobleB = if (r0 < 0.625) 2 else 1
        /** A qué velocidad va la nueva para ir con la otra, y si se nota poco (hasta un 8 %). */
        val vel = r0 / dobleA * dobleB; val casan = claros && abs(vel - 1) <= 0.08
        /** El compás en el que van las dos (segundos de la que se va), y su pulso. */
        val comp = compA * dobleA; val pulso = comp / 4
        val uno = if (ritmoB) b!!.downIn else oye
        /** El último «uno» de la que se va: donde acaba su último compás. */
        val ultimo = if (ritmoA) a.downOut + Math.floor((acaba + compA * 0.25 - a.downOut) / compA + 1e-6) * compA else acaba
        val pronto = max(1.0, min(dur * 0.4, dur - 4))
        val quedaB = (b?.dur ?: 0.0) - oye
        private val dbA = 20 * log10(max(1e-3, ga)); private val dbB = 20 * log10(max(1e-3, gb)); private val fuerteA = (if (a.eLoud > -90) a.eLoud else a.rms) + dbA
        /** Cuántos compases flojos (3 s o más) lleva la nueva al principio, comparados con lo fuerte de la que se va. */
        val flojos: Int = b?.eIn?.let { e -> if (!ritmoB || !fuerteA.isFinite()) return@let 0; var k = 0; while (k < e.size && e[k] + dbB < fuerteA - 9) k++; if (k < e.size && k * compB >= 3) k else 0 } ?: 0
        /** ¿Acaba fuerte y en seco? */
        val acabaFuerte = !seApaga && (a.eOut?.let { e -> val k = Math.round((ultimo - a.eOutT) / compA).toInt().coerceIn(2, e.size); a.eLoud > -90 && min(e[k - 1], e[k - 2]) >= a.eLoud - 5 } ?: false)

        /** La primera línea de compás de la que se va desde el segundo x. */
        fun linea(x: Double) = a.downOut + ceil((x - a.downOut) / compA - 1e-6) * compA

        fun hace(sel: String, direct: Boolean, seed: Int, previo: Int): Fade {
            val f = when {
                direct || sel == "suave" -> suave(!direct)
                sel == "filtro" -> filtro()
                !ritmoA || !ritmoB && sel !in SOLO_A -> suave(true)
                sel == "golpes" && casan && !seApaga && !flojaB -> golpes()
                sel == "subida" -> subida()
                sel == "eco" -> eco()
                sel == "rodillo" -> truco(1)
                sel == "freno" -> truco(2)
                sel == "rebobina" -> truco(3)
                else -> (if (casan && hk >= tonos && (sel != "auto" || juntasVan(seed))) dj() else null) ?: if (sel == "auto") elige(seed, previo) else eco()
            }
            f.fin = acaba; f.sa = oye; f.st = max(0.0, f.st)
            return f
        }
        /** Si ir juntas te gusta menos, van juntas menos veces (para las mismas dos, siempre lo mismo). */
        private fun juntasVan(seed: Int): Boolean { val q = va(2); return q >= 0.8 || java.util.Random(seed * 17L + 3).let { it.nextInt(); it.nextDouble() } < q }
        /** Cuando no casan (o cantarían las dos a la vez): lo que le va a la música. Para las mismas dos, siempre lo mismo; y nunca el mismo truco que la vez de antes. */
        private fun elige(seed: Int, previo: Int): Fade {
            val w = TRUCOS.getValue(aire).copyOf(); val calma = flojaB || aireB == Aire.CALMA; val r = a.remate
            if (!casan || seApaga || flojaB || a.cantado(ultimo - 2 * comp, ultimo) > suspiro && b!!.cantado(uno, uno + 2 * comp * vel) > suspiro) w[1] = 0
            if (!acabaFuerte || flojos > 0 || calma) w[2] = 0
            // (los trucos, solo si detrás de lo último fuerte no queda más que su cola: lo demás no se lo come nadie)
            for (k in 3..5) if (r == null || !seApaga && acaba - r > compA + 1.5 || calma && k == 3 || aireB == Aire.CALMA && k == 5) w[k] = 0 else if (seApaga) w[k] /= 2
            if (previo > 3) for (k in 1..5) w[k] = if (k == previo - 3) 0 else w[k] / 2
            val azar = java.util.Random(seed * 31L + 7); azar.nextInt(); var cual = 0; var nota = -1.0
            // (y con lo que has dicho de cada uno: los que te gustan, más veces; los que no, menos)
            for (k in w.indices) { val x = w[k] * va(3 + k); val q = azar.nextDouble().pow(1.0 / max(0.02, x)); if (x > 0 && q > nota) { nota = q; cual = k } }
            if (nota < 0) return suave(true)
            val f = when (cual) { 1 -> golpes(); 2 -> subida(); 3 -> truco(1); 4 -> truco(2); 5 -> truco(3); else -> eco() }
            return if (f.style == 3 && va(3) == 0.0) suave(true) else f   // (el truco no cabía y se quedaba en eco)
        }
        // ---- 9.0 beta 2 · que nunca canten las dos a la vez
        /** Cuántos segundos se oirían las dos voces a la vez con este cambio (0 si de alguna no se sabe dónde canta). */
        private fun pisan(f: Fade): Double {
            val p = f.pts; if (p == null || b == null || a.voz == null || b.voz == null) return 0.0
            var s = 0.0; var i = 0; var t = f.wait + 0.05
            while (t < f.xf) {
                while (i + 12 < p.size && p[i + 6] <= t) i += 6
                val k = if (i + 6 < p.size) ((t - p[i]) / max(1e-6, (p[i + 6] - p[i]).toDouble())).coerceIn(0.0, 1.0) else 0.0
                fun en(c: Int) = if (i + 6 < p.size) p[i + c] + (p[i + 6 + c] - p[i + c]) * k else p[i + c].toDouble()
                if (en(1) > 0.2 && en(2) > 0.2 && a.canta(f.at + t) && b.canta(f.st + (t - f.wait) * f.rate)) s += 0.1
                t += 0.1
            }
            return s
        }
        /** Se prueba el cambio entero, la mitad, la cuarta parte… y se queda el primero en que no se pisan (o el más corto). */
        private inline fun sinPisar(veces: Int, haz: (Int) -> Fade?): Fade? { var f: Fade? = null; for (k in 0 until veces) { f = haz(k) ?: return null; if (pisan(f) <= suspiro) return f }; return f }
        private fun Fade.cuadra(): Fade { rate = vel; gridA = a.downOut; beatA = pulso; gridB = b!!.downIn; beatB = 60 / b.bpm * dobleB; return this }

        // ---- como un DJ
        /** Cuántos compases van juntas: los segundos elegidos, en 2, 4 u 8 (con «Mezclas largas», hasta 32 si casan muy bien). */
        private fun compases(): Int {
            var n = if (largo) (if (hk >= 0.85 && a.conf >= 3 && b!!.conf >= 3 && a.barSure >= 0.3 && b.barSure >= 0.3) 32 else 16) else if (quiere / comp < 2.8) 2 else if (quiere / comp < 5.7) 4 else 8
            if (largo) { var q = tuyo?.largo ?: 1.0; while (q < 0.75 && n > 4) { n /= 2; q *= 2 } }
            while (n > (if (largo) 8 else 2) && (ultimo - n * comp < pronto || quedaB > 0 && n * comp * vel > quedaB * 0.5)) n /= 2
            return n
        }
        /** Lo que quepa sin que canten las dos a la vez: los compases elegidos, la mitad… hasta uno. Y si ni en uno, null: no van juntas. */
        fun dj(): Fade? { val n = compases(); var k = 0; while (n shr k >= 1) { val f = juntas(n shr k, k) ?: break; if (pisan(f) <= suspiro) return f; k++ }; return null }
        private fun juntas(n: Int, corta: Int): Fade? {
            val antes = max(0.0, uno - oye) / vel   // (lo que suena de la nueva antes de su primer «uno»)
            /* si la nueva empieza floja, ese principio va por debajo de la otra (lo que quepa) y lo fuerte llega en el cambio; si no, van
               juntas y los graves cambian de manos a la mitad */
            val bajo = if (flojos == 0) (if (n == 1) comp else 0.0) else { val paso = compB / vel; var k = min(flojos.toDouble(), Math.floor((if (largo) n * comp else quiere * 1.25 / (1 shl corta)) / paso + 1e-6)); if (dobleB == 2) k -= k % 2; if (k < 1) return null; k * paso }
            val cambia = if (seApaga) linea(baja - compA * 0.25) else if (bajo > 0) ultimo else ultimo - n / 2 * comp
            val at = max(0.5, cambia - (if (bajo > 0) bajo else n / 2 * comp) - antes); val g = cambia - at
            val fin = (if (seApaga) min(acaba, cambia + max(4.0, n / 2 * comp)) else if (bajo > 0) ultimo + (acaba - ultimo).coerceIn(0.05, pulso) else ultimo) - at
            val p = Partitura(fin)
                .a(0.0 to 1.0, g to 1.0, fin to 0.0).altoA(g - pulso / 2 to FUERA_ALTO, g to 250.0)
                .b(0.0 to 0.0, (if (bajo > 0) min(g * 0.5, 2 * comp) else g - pulso * 0.75) to (if (bajo > 0) 1.0 else 0.9), g to 1.0).altoB(0.0 to 280.0, g - pulso / 2 to 280.0, g to FUERA_ALTO)
            if (fin - g > pulso) p.bajoA(g to FUERA_BAJO, fin to 6000.0)
            return Fade(fin, at, min(oye, uno), 2).cuadra().apply { pts = p.filas(); mark = g }
        }

        // ---- cuando no casan
        /** Lo fuertes que son los dos últimos compases de la que se va y el primero de la que entra (dB, ya igualadas). */
        private val finalA = a.eOut?.let { e -> if (!ritmoA) return@let fuerteA; val k = Math.round((ultimo - a.eOutT) / compA).toInt().coerceIn(2, e.size); (e[k - 1] + e[k - 2]) / 2.0 + dbA } ?: fuerteA
        private val inicioB = b?.eIn?.let { it[0] + dbB } ?: ((b?.rms ?: -10.0) + dbB)
        /** ¿Empieza la nueva bastante más floja de como va la otra justo antes del cambio? */
        private val flojaB = inicioB < (if (seApaga) fuerteA else finalA) - 6
        /** Dónde entra la nueva: en el último «uno» de la que se va, o en el primero en que ya se está apagando (si la nueva empieza floja, en el primero en que la otra ha bajado hasta ella). */
        private fun entrada(): Double {
            if (!seApaga) return ultimo
            var l = linea(baja + compA * 0.5); a.eOut?.let { e -> while (l + compA <= acaba - 0.3 && (e.getOrNull(Math.round((l - a.eOutT) / compA).toInt()) ?: -99) + dbA > inicioB + 6) l += compA }
            if (l <= acaba - 0.3) return l
            val m = linea(baja - compA * 0.25); return if (m <= acaba) m else acaba
        }
        /** Lo que se oye de la nueva antes de su primer «uno»: si es menos de un pulso, va encima del final de la otra; si es más, la nueva espera entera a que la otra acabe (son otro ritmo u otro tono). */
        private val antes = max(0.0, uno - oye).let { if (it > compB * 0.3) 0.0 else it }
        /** Esa carrerilla: casi entera y sin graves, y el «uno» ya con todo. */
        private fun Partitura.carrerilla(de: Double, hasta: Double): Partitura {
            if (hasta - de < 0.02) return b(hasta - 0.004 to 0.0, hasta + 0.004 to 1.0)
            return b(de to 0.0, de + min(0.1, (hasta - de) / 2) to 0.7, hasta - 0.01 to 0.7, hasta + 0.01 to 1.0).altoB(de to 250.0, hasta - 0.03 to 250.0, hasta to FUERA_ALTO)
        }
        fun eco(): Fade {
            val t = entrada()
            if (seApaga) {
                // ya se está yendo sola: la nueva entra en el «uno» y la otra se quita en un par de segundos, sin graves
                val at = max(0.5, t - antes); val g = t - at; val queda = min(if (hk == 0.0) 1.5 else 2.0, max(0.1, acaba - t))
                return sinPisar(3) { k -> val fin = g + queda / (1 shl k); Fade(fin, at, min(oye, uno), 3).apply { pts = Partitura(fin).a(0.0 to 1.0, g to 1.0, fin to 0.0).altoA(g - 0.1 to FUERA_ALTO, g + 0.1 to 250.0).carrerilla(0.0, g).filas(); mark = g } }!!
            }
            if (flojaB) {
                // la nueva empieza floja: el último golpe de la otra se queda sonando hasta apagarse, y ella entra por debajo
                val g = max(antes, 0.1); val fin = g + (acaba - t).coerceIn(0.05, compA) + 0.15
                return Fade(fin, max(0.5, t - g), min(oye, uno), 3).apply { pts = Partitura(fin).a(0.0 to 1.0, fin - 0.15 to 1.0, fin to 0.0).carrerilla(g - antes, g).filas(); mark = fin - 0.15; wait = g - antes }
            }
            var eb = if (ritmoB) compB / 4 else compA / 4; while (eb > 0.75) eb /= 2; while (eb < 0.25) eb *= 2
            val g = max(antes, eb + 0.15); val fin = g + (if (hk == 0.0) 3 else 4) * eb + 0.2
            return Fade(fin, max(0.5, t - g), min(oye, uno), 3).apply {
                pts = Partitura(fin).a(0.0 to 1.0, g to 1.0, g + 0.03 to 0.0).carrerilla(g - antes, g).filas(); mark = g; wait = g - antes; ecoT = g; ecoBeat = eb; ecoG = if (hk == 0.0) 0.25 else if (aire == Aire.CALMA) 0.35 else 0.5
            }
        }
        fun subida(): Fade {
            if (flojaB) return eco()   // (subir para caer en un principio flojo no lleva a ningún sitio)
            val t = if (seApaga) linea(baja - compA * 0.25) else ultimo
            val n = if (t - 2 * compA >= pronto) 2 else 1; val g = max(n * compA, antes); val fin = g + 0.25
            return Fade(fin, max(0.5, t - g), min(oye, uno), 5).apply {
                pts = Partitura(fin).a(0.0 to 1.0, g to 1.0, g + 0.01 to 0.0).altoA(g - n * compA to FUERA_ALTO, g - n * compA / 2 to 60.0, g to 200.0).carrerilla(g - antes, g).filas(); mark = g; wait = g - antes
            }
        }
        /**
         * 9.0 beta 2 · Los trucos: 1 rodillo (su último golpe, a trocitos cada vez más cortos), 2 freno (el plato se para) y 3 rebobina. La que se
         * va suena hasta que ya no le queda nada fuerte (Ana.remate); ahí el truco, con lo último que ha sonado, y la nueva entra cuando
         * acaba, en una línea de compás de la otra (o de medio): el pulso no se pierde y las dos voces no se juntan nunca.
         */
        private fun truco(cual: Int): Fade {
            val p = compA / 4; var fuerte = a.remate ?: return eco()
            fuerte = a.downOut + Math.round((fuerte - a.downOut) / p * 2) * p / 2; val golpe = a.downOut + ceil((fuerte - a.downOut) / p - 1e-6) * p - p   // (a medio pulso; y el último golpe con fuerza)
            /* el rodillo y el rebobinado empiezan al acabar lo fuerte; el freno, tanto antes como dure después: mientras se para gasta la mitad
               de canción que de tiempo, y así frena música y no silencio */
            val (min, max, mejor) = when (cual) { 1 -> Triple(max(1.5 * p, 0.75), 2.5, 1.8); 2 -> Triple(0.65, 2.1, 1.4); else -> Triple(0.7, 1.7, 1.2) }
            var entra = 0.0; var dura = 0.0; var nota = 1e9
            for (k in 1..9) {
                val l = golpe + k * p; val d = (l - fuerte) * (if (cual == 2) 2 else 1); if (d < min - 1e-6 || d > max + 1e-6) continue
                val m = Math.floorMod(Math.round((l - a.downOut) / p), 4L).toInt(); val n = abs(d - mejor) + (if (m == 0) 0.0 else if (m == 2) 0.2 else 0.5); if (n < nota) { nota = n; entra = l; dura = d }
            }
            val ini = entra - dura; val at = ini - max(1.2, (if (cual == 1) ini - golpe else if (cual == 3) 1.3 * dura else 0.0) + 0.4)
            if (nota > 1e8 || at < pronto) return eco()
            val g = entra - at; val fin = g + 0.25
            return Fade(fin, at, min(oye, uno), 5 + cual).apply {
                pts = Partitura(fin).a(0.0 to 1.0, ini - at to 1.0, ini - at + 0.01 to 0.0).carrerilla(g - antes, g).filas(); mark = g; wait = g - antes
                truco = cual; trT = ini - at; trD = dura; trP = p; trS = golpe - at
            }
        }
        /** Dos compases: el primero se turnan a cada pulso y el segundo a cada medio, y se queda la nueva. */
        fun golpes(): Fade {
            val at = max(0.5, ultimo - 2 * comp); val medio = pulso / 2; val fin = 2 * comp + 0.05; val p = Partitura(fin); var era = true
            p.a(0.0 to 1.0); p.b(0.0 to 0.0)
            for (e in 1 until 16) {
                val deA = if (e < 8) (e / 2) % 2 == 0 else e < 12 && e % 2 == 0; if (deA == era) continue; era = deA
                val t = e * medio; p.a(t - 0.004 to (if (deA) 0.0 else 1.0), t + 0.004 to (if (deA) 1.0 else 0.0)); p.b(t - 0.004 to (if (deA) 1.0 else 0.0), t + 0.004 to (if (deA) 0.0 else 1.0))
            }
            return Fade(fin, at, uno, 4).cuadra().apply { pts = p.filas(); mark = 11 * medio }
        }

        // ---- fundidos
        private fun ventana(seg: Double): Pair<Double, Double> {
            var w = seg; if (quedaB > 0) w = min(w, max(0.5, quedaB / 2))
            var de = if (seApaga) baja - 0.3 * w else acaba - w; val fin = min(acaba, de + w); de = max(de, min(pronto, fin - 0.5))
            return de to fin - de
        }
        /** Una baja mientras la otra sube. Si chocan de tono o de ritmo, se pisan lo justo. */
        fun suave(filtros: Boolean): Fade {
            val separa = hk == 0.0 || claros && !casan
            if (filtros && casan && !separa) { val f = dj(); if (f != null) { if (flojos == 0) f.pts = suaves(f.xf, f.mark); return Fade(f.xf, f.at, f.st, 0).cuadra().apply { pts = f.pts; mark = f.mark } } }
            return sinPisar(3) { k -> funde(max(1.5, (if (separa) min(quiere, 4.4) else quiere) / (1 shl k)), separa) }!!
        }
        private fun funde(seg: Double, separa: Boolean): Fade {
            val (at, w) = ventana(seg); val p = Partitura(w)
            if (separa) p.a(0.3 * w to 1.0, 0.8 * w to 0.0).b(0.25 * w to 0.0, 0.6 * w to 1.0) else p.a(0.3 * w to 1.0, w to 0.0).b(0.0 to 0.0, 0.55 * w to 1.0)
            p.altoA(0.45 * w to FUERA_ALTO, 0.6 * w to 250.0).altoB(0.45 * w to 250.0, 0.6 * w to FUERA_ALTO)
            return Fade(w, at, oye, 0).apply { pts = p.filas(); mark = w * (if (flojaB) 0.85 else 0.5) }
        }
        private fun suaves(w: Double, g: Double): FloatArray = Partitura(w).a(g * 0.7 to 1.0, w to 0.0).b(0.0 to 0.0, g to 1.0).altoA(g - pulso / 2 to FUERA_ALTO, g to 250.0).altoB(g - pulso / 2 to 250.0, g to FUERA_ALTO).filas()
        /** Una se apaga por arriba mientras la otra entra desde los agudos. */
        fun filtro(): Fade {
            val d = if (casan && hk >= tonos) dj() else null; return if (d != null) filtra(d.xf, d) else sinPisar(3) { k -> filtra(max(1.5, (if (claros || hk == 0.0) min(quiere, if (hk == 0.0) 2.8 else 4.0) else quiere) / (1 shl k)), null) }!!
        }
        private fun filtra(seg: Double, d: Fade?): Fade {
            val junto = d != null; val f: Fade; val w: Double
            if (d != null) { f = d; w = d.xf } else { val v = ventana(seg); w = v.second; f = Fade(w, v.first, oye, 1) }
            val p = Partitura(w).a(0.2 * w to 1.0, 0.95 * w to 0.0).bajoA(0.0 to 18000.0, w to 420.0).b(0.0 to 0.0, 0.7 * w to 1.0).altoB(0.0 to 1500.0, 0.7 * w to FUERA_ALTO)
            return Fade(w, f.at, f.st, 1).apply { if (junto) cuadra(); pts = p.filas(); mark = w * (if (flojaB) 0.85 else 0.5) }
        }
    }

    // ---------------------------------------------------------------- el ecualizador
    val EQ_BANDS = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    val EQ_LABELS = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
    class Eq(val id: String, val name: String, val g: IntArray?)
    val EQ_PRESETS = listOf(
        Eq("plano", "Normal", intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        Eq("graves", "Aumento de graves", intArrayOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0)),
        Eq("voces", "Aumento de voz", intArrayOf(-2, -2, -1, 0, 2, 3, 3, 2, 1, 0)),
        Eq("agudos", "Aumento de agudos", intArrayOf(0, 0, 0, 0, 0, 1, 2, 2, 3, 5)),
        Eq("pop", "Pop", intArrayOf(-1, 1, 3, 3, 2, 0, -1, -1, 0, 1)),
        Eq("rock", "Rock", intArrayOf(4, 3, 2, 0, -1, -1, 1, 2, 3, 4)),
        Eq("reggaeton", "Reguetón", intArrayOf(6, 5, 3, 1, 0, -1, 0, 1, 2, 2)),
        Eq("hiphop", "Hip hop", intArrayOf(5, 4, 2, 1, -1, -1, 1, 0, 1, 2)),
        Eq("electronica", "Electrónica", intArrayOf(5, 4, 2, 0, -1, 0, 1, 2, 4, 4)),
        Eq("latina", "Latina", intArrayOf(3, 2, 1, 0, -1, 0, 1, 3, 3, 2)),
        Eq("acustico", "Acústico", intArrayOf(2, 2, 1, 1, 1, 1, 2, 2, 2, 1)),
        Eq("clasica", "Clásica", intArrayOf(3, 2, 1, 0, 0, 0, -1, 0, 2, 3)),
        Eq("jazz", "Jazz", intArrayOf(3, 2, 1, 2, -1, -1, 0, 1, 2, 3)),
        Eq("auriculares", "Auriculares", intArrayOf(3, 2, 1, 0, 0, 0, 1, 1, 0, -1)),
        Eq("altavoz", "Altavoz del móvil", intArrayOf(-6, -4, -1, 1, 1, 1, 2, 2, 1, 0)),
        Eq("noche", "Noche (suave)", intArrayOf(-1, -1, 0, 0, 0, 0, -1, -2, -3, -4)),
        Eq("custom", "Personalizado", null)
    )

    /** Un ecualizador de antes de la 3.3 (5 bandas) pasa a las 10 con la misma curva. */
    fun eqMigrate(v: Any?): IntArray {
        val l = (v as? List<*>)?.map { (it as? Number)?.toDouble() ?: 0.0 }
        if (l != null && l.size == 10) return IntArray(10) { max(-12.0, min(12.0, jr(l[it]))).toInt() }
        if (l == null || l.size != 5) return IntArray(10)
        val of = doubleArrayOf(60.0, 250.0, 1000.0, 4000.0, 12000.0)
        return IntArray(10) { idx ->
            val f = EQ_BANDS[idx].toDouble()
            if (f <= of[0]) l[0].toInt() else if (f >= of[4]) l[4].toInt() else {
                var i = 0; while (f > of[i + 1]) i++
                val k = (kotlin.math.log2(f) - kotlin.math.log2(of[i])) / (kotlin.math.log2(of[i + 1]) - kotlin.math.log2(of[i]))
                jr(l[i] + (l[i + 1] - l[i]) * k).toInt()
            }
        }
    }

    fun eqMine(): List<Map<String, Any?>> = (Prefs.get("eqMine") as? List<*>)?.mapNotNull { Json.obj(it) } ?: emptyList()
    fun eqPreset(id: String): Eq? = EQ_PRESETS.firstOrNull { it.id == id } ?: if (id.startsWith("mine-")) eqMine().firstOrNull { "mine-" + Json.s(it["id"]) == id }?.let { Eq(id, Json.s(it["name"]), eqMigrate(it["g"])) } else null
    fun eqGains(): IntArray {
        if (!Prefs.bool("eqOn", true)) return IntArray(10)
        val id = Prefs.str("eq", "plano")
        if (id == "custom") return eqMigrate(Prefs.get("eqCustom"))
        return (eqPreset(id) ?: EQ_PRESETS[0]).g ?: IntArray(10)
    }
    fun eqName(): String = (eqPreset(Prefs.str("eq", "plano")) ?: EQ_PRESETS[0]).name
    fun eqActive(): Boolean = !Aud.direct && eqGains().any { it != 0 }

    val MIX_ORDER = listOf("auto", "dj", "golpes", "rodillo", "freno", "rebobina", "subida", "filtro", "suave", "eco", "corte")
    val MIX_STYLES = mapOf(
        "auto" to ("Automática" to "Nova elige en cada cambio, según cómo casen las dos canciones y la música que sean. Y que nunca canten las dos a la vez."),
        "dj" to ("DJ" to "Iguala el ritmo y pasa los graves de una canción a la otra, como en una cabina. Si no casan, un eco."),
        "suave" to ("Fundido" to "Una baja mientras la otra sube, sin silencios."),
        "eco" to ("Eco" to "La canción se despide con un eco al ritmo y entra la siguiente."),
        "golpes" to ("A golpes" to "Las dos se turnan en cada golpe y se queda la nueva. Si no casan, un eco."),
        "rodillo" to ("A trocitos" to "El último golpe se repite, cada vez más deprisa, y entra la siguiente."),
        "freno" to ("Freno" to "El disco se va parando, como si lo sujetaras con la mano, y entra la siguiente."),
        "rebobina" to ("Rebobinar" to "El disco va hacia atrás a toda velocidad, y entra la siguiente."),
        "subida" to ("Subida" to "La canción se queda sin graves, y la siguiente entra de golpe."),
        "filtro" to ("Filtro" to "Una se va apagando y la otra entra desde los agudos."),
        "corte" to ("Corte seco" to "Sin mezcla, pero sin el silencio del final y del principio.")
    )
}
