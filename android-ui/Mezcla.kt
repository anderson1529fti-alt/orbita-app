package __PACKAGE__

import kotlin.math.abs
import kotlin.math.ceil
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
    class Ana(private val m: Map<String, Any?>) {
        private fun d(k: String, def: Double): Double = (m[k] as? Number)?.toDouble() ?: def
        private fun has(k: String) = m[k] is Number
        val introStart = d("introStart", 0.0); val introLoud = d("introLoud", 0.0)
        val outroEnd: Double? = if (has("outroEnd")) d("outroEnd", 0.0) else null
        val fadeStart: Double? = if (has("fadeStart")) d("fadeStart", 0.0) else null
        val bpm = d("bpm", 0.0); val conf = d("conf", 0.0)
        val gridIn = if (has("gridIn")) d("gridIn", 0.0) else Double.NaN
        val gridOut = if (has("gridOut")) d("gridOut", 0.0) else Double.NaN
        val downIn = if (has("downIn")) d("downIn", 0.0) else Double.NaN
        val downOut = if (has("downOut")) d("downOut", 0.0) else Double.NaN
        val barSure = d("barSure", 0.0)
        val rms = if (has("rms")) d("rms", 0.0) else Double.NaN
        val key = if (has("key")) d("key", -1.0).toInt() else -1
        val keyConf = d("keyConf", 0.0)
        val energy = d("energy", 0.0); val bright = d("bright", 0.0); val rate = d("rate", 0.0)
        val dur = d("dur", 0.0)
        /** 8.4 beta 3 · la fuerza (dB) de cada compás del principio (desde downIn) y del final (desde eOutT), y lo fuerte. */
        val eIn: IntArray? = ints(m["eIn"]); val eOut: IntArray? = ints(m["eOut"])
        val eOutT = if (has("eOutT")) d("eOutT", 0.0) else Double.NaN
        val eLoud = d("eLoud", -99.0)
        private fun ints(v: Any?): IntArray? = (v as? List<*>)?.let { l -> IntArray(l.size) { (l[it] as? Number)?.toInt() ?: -99 } }?.takeIf { it.size >= 8 }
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
     * 4 a golpes, 5 subida), solo para contarlo. Lo demás, en segundos desde at: la partitura (pts), cuándo empieza a sonar la nueva
     * (wait), cuándo pasa a ser «la que suena» (mark) y el eco. fin: hasta dónde se oye la que se va; sa: desde dónde se oye la que
     * entra (por si hay que improvisar un fundido: se ha movido la barra, la siguiente no se abre…).
     */
    class Fade(var xf: Double = 0.0, var at: Double = 0.0, var st: Double = 0.0, val style: Int? = null) {
        var rate = 1.0; var gridA = 0.0; var beatA = 0.0; var gridB = 0.0; var beatB = 0.0
        var pts: FloatArray? = null
        var wait = 0.0; var mark = -1.0; var fin = 0.0; var sa = -1.0
        var ecoT = -1.0; var ecoBeat = 0.0; var ecoG = 0.0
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

    /**
     * Cómo se pasa de a (que dura durA) a b. Las dos reglas que no se rompen nunca: la que se va suena hasta su final (o hasta que
     * ella sola empieza a apagarse) y la que entra se oye desde su principio.
     *
     * Con el ritmo parecido (hasta un 8 % se cuadra, sin cambiar el tono) y tonos que casan, como un DJ: el primer «uno» de la nueva cae
     * en un «uno» de la otra, van a la vez unos compases y los graves cambian de manos a la mitad; si la nueva empieza flojita, su
     * principio va por debajo y lo fuerte llega justo cuando se va la otra. Si no casan, no se pisan: la que se va acaba en su último
     * compás y deja un eco, y la nueva entra en ese mismo «uno» (o, de vez en cuando, una subida). Sin ritmo claro, un fundido.
     */
    fun fade(pA: Ana?, tA: Ana?, durA: Double, albumPair: Boolean, mixSel: String = Aud.mix, mixLenSel: Double = Aud.mixLen, direct: Boolean = Aud.direct, long0: Boolean = Aud.long, seed: Int = 0, level: Boolean = Aud.level): Fade {
        if (albumPair) return Fade()
        val dur = if (durA > 0) durA else pA?.dur ?: 0.0
        val oye = if (tA != null && tA.introStart > 0.3) tA.introStart - 0.03 else 0.0                                  // desde dónde se oye b
        val acaba = pA?.outroEnd?.takeIf { it > 0 && it.isFinite() }?.let { if (dur > 0) min(dur, it) else it } ?: dur   // hasta dónde se oye a
        if (mixSel == "corte") return Fade(0.0, if (pA != null && dur - acaba > 0.4) acaba else 0.0, oye)
        val quiere = mixLenSel.coerceIn(2.0, 16.0)
        if (pA == null || acaba <= 0) return Fade(quiere, 0.0, oye, 0).apply { sa = oye }
        return Cambio(pA, tA, dur, acaba, oye, quiere, long0 && !direct, normGain(pA, level, direct), normGain(tA, level, direct)).hace(mixSel, direct, seed)
    }

    private class Cambio(val a: Ana, val b: Ana?, val dur: Double, val acaba: Double, val oye: Double, val quiere: Double, val largo: Boolean, ga: Double, gb: Double) {
        /** Dónde empieza a apagarse la que se va (si acaba en seco, su final). */
        val baja = a.fadeStart?.takeIf { it > 0 && acaba - it > 1.5 } ?: acaba
        val seApaga = baja < acaba
        val hk = keyCompat(anaKey(a), anaKey(b))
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

        fun hace(sel: String, direct: Boolean, seed: Int): Fade {
            val f = when {
                direct || sel == "suave" -> suave(!direct)
                sel == "filtro" -> filtro()
                !ritmoA || !ritmoB && sel != "eco" && sel != "subida" -> suave(true)
                sel == "golpes" && casan && !seApaga && !flojaB -> golpes()
                sel == "subida" -> subida()
                sel == "eco" -> eco()
                casan && hk >= 0.35 -> dj()
                // (siempre lo mismo para las mismas dos canciones)
                sel == "auto" && acabaFuerte && flojos == 0 && Math.floorMod(seed * 31 + 7, 100) < 30 -> subida()
                else -> eco()
            }
            f.fin = acaba; f.sa = oye; f.st = max(0.0, f.st)
            return f
        }
        private fun Fade.cuadra(): Fade { rate = vel; gridA = a.downOut; beatA = pulso; gridB = b!!.downIn; beatB = 60 / b.bpm * dobleB; return this }

        // ---- como un DJ
        /** Cuántos compases van juntas: los segundos elegidos, en 2, 4 u 8 (con «Mezclas largas», hasta 32 si casan muy bien). */
        private fun compases(): Int {
            var n = if (largo) (if (hk >= 0.85 && a.conf >= 3 && b!!.conf >= 3 && a.barSure >= 0.3 && b.barSure >= 0.3) 32 else 16) else if (quiere / comp < 2.8) 2 else if (quiere / comp < 5.7) 4 else 8
            while (n > (if (largo) 8 else 2) && (ultimo - n * comp < pronto || quedaB > 0 && n * comp * vel > quedaB * 0.5)) n /= 2
            return n
        }
        fun dj(): Fade {
            val n = compases(); val antes = max(0.0, uno - oye) / vel   // (lo que suena de la nueva antes de su primer «uno»)
            /* si la nueva empieza floja, ese principio va por debajo de la otra (lo que quepa) y lo fuerte llega en el cambio; si no, van
               juntas y los graves cambian de manos a la mitad */
            val bajo = if (flojos == 0) 0.0 else { val paso = compB / vel; var k = min(flojos.toDouble(), Math.floor((if (largo) n * comp else quiere * 1.25) / paso + 1e-6)); if (dobleB == 2) k -= k % 2; k * paso }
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
                val at = max(0.5, t - antes); val g = t - at; val fin = g + min(if (hk == 0.0) 1.5 else 2.0, max(0.1, acaba - t))
                return Fade(fin, at, min(oye, uno), 3).apply { pts = Partitura(fin).a(0.0 to 1.0, g to 1.0, fin to 0.0).altoA(g - 0.1 to FUERA_ALTO, g + 0.1 to 250.0).carrerilla(0.0, g).filas(); mark = g }
            }
            if (flojaB) {
                // la nueva empieza floja: el último golpe de la otra se queda sonando hasta apagarse, y ella entra por debajo
                val g = max(antes, 0.1); val fin = g + (acaba - t).coerceIn(0.05, compA) + 0.15
                return Fade(fin, max(0.5, t - g), min(oye, uno), 3).apply { pts = Partitura(fin).a(0.0 to 1.0, fin - 0.15 to 1.0, fin to 0.0).carrerilla(g - antes, g).filas(); mark = fin - 0.15; wait = g - antes }
            }
            var eb = if (ritmoB) compB / 4 else compA / 4; while (eb > 0.75) eb /= 2; while (eb < 0.25) eb *= 2
            val g = max(antes, eb + 0.15); val fin = g + (if (hk == 0.0) 3 else 4) * eb + 0.2
            return Fade(fin, max(0.5, t - g), min(oye, uno), 3).apply {
                pts = Partitura(fin).a(0.0 to 1.0, g to 1.0, g + 0.03 to 0.0).carrerilla(g - antes, g).filas(); mark = g; wait = g - antes; ecoT = g; ecoBeat = eb; ecoG = if (hk == 0.0) 0.25 else 0.5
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
            if (filtros && casan && !separa) { val f = dj(); if (flojos == 0) f.pts = suaves(f.xf, f.mark); return Fade(f.xf, f.at, f.st, 0).cuadra().apply { pts = f.pts; mark = f.mark } }
            val (at, w) = ventana(if (separa) min(quiere, 4.4) else quiere); val p = Partitura(w)
            if (separa) p.a(0.3 * w to 1.0, 0.8 * w to 0.0).b(0.25 * w to 0.0, 0.6 * w to 1.0) else p.a(0.3 * w to 1.0, w to 0.0).b(0.0 to 0.0, 0.55 * w to 1.0)
            p.altoA(0.45 * w to FUERA_ALTO, 0.6 * w to 250.0).altoB(0.45 * w to 250.0, 0.6 * w to FUERA_ALTO)
            return Fade(w, at, oye, 0).apply { pts = p.filas(); mark = w * (if (flojaB) 0.85 else 0.5) }
        }
        private fun suaves(w: Double, g: Double): FloatArray = Partitura(w).a(g * 0.7 to 1.0, w to 0.0).b(0.0 to 0.0, g to 1.0).altoA(g - pulso / 2 to FUERA_ALTO, g to 250.0).altoB(g - pulso / 2 to 250.0, g to FUERA_ALTO).filas()
        /** Una se apaga por arriba mientras la otra entra desde los agudos. */
        fun filtro(): Fade {
            val junto = casan && hk >= 0.35; val f: Fade; val w: Double
            if (junto) { f = dj(); w = f.xf } else { val v = ventana(if (claros || hk == 0.0) min(quiere, if (hk == 0.0) 2.8 else 4.0) else quiere); w = v.second; f = Fade(w, v.first, oye, 1) }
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

    val MIX_ORDER = listOf("auto", "dj", "golpes", "subida", "filtro", "suave", "eco", "corte")
    val MIX_STYLES = mapOf(
        "auto" to ("Automática" to "Nova elige en cada cambio, según cómo casen las dos canciones."),
        "dj" to ("DJ" to "Iguala el ritmo y pasa los graves de una canción a la otra, como en una cabina. Si no casan, un eco."),
        "suave" to ("Fundido" to "Una baja mientras la otra sube, sin silencios."),
        "eco" to ("Eco" to "La canción se despide con un eco al ritmo y entra la siguiente."),
        "golpes" to ("A golpes" to "Las dos se turnan en cada golpe y se queda la nueva. Si no casan, un eco."),
        "subida" to ("Subida" to "La canción se queda sin graves, y la siguiente entra de golpe."),
        "filtro" to ("Filtro" to "Una se va apagando y la otra entra desde los agudos."),
        "corte" to ("Corte seco" to "Sin mezcla, pero sin el silencio del final y del principio.")
    )
}
