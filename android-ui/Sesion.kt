package __PACKAGE__

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 9.0 · Lo que piensa Nova para proponer una Mezcla de DJ: qué canciones (de dos a cinco) casan entre ellas y te gustan, en qué
 * orden, cómo se unirá cada una con la siguiente, qué otra vale si cambias una y cuánto durará. Solo cuentas, sin nada de
 * Android: se prueba en el ordenador (pruebas/sesion), donde además se compara con lo que hace de verdad el planificador de
 * las mezclas (NovaRemix.mezcla), que manda: aquí se dice antes lo que él hará.
 */
object Sesion {
    const val MIN = 2
    const val MAX = 5
    /** (los del planificador: hasta aquí van juntas al mismo ritmo, y hasta aquí se unen cambiándolo poco a poco) */
    const val ESTIRA = 1.08
    const val RAMPA = 1.20
    /** Con menos seguridad que esta, su ritmo no está claro. */
    private const val CLARO = 1.5

    /** FUNDE cambio de graves · PISTAS entra por partes · RAMPA cambiando el ritmo · CORTES alternos · GOLPE corte limpio · ECO y su intro · NOSE aún sin medir. */
    enum class Como(vararg val dice: String) {
        FUNDE("El bajo pasa de una a otra al acabar la frase"),
        PISTAS("Primero entra su batería, y luego lo demás", "Batería, bajo y melodía: entra por partes"),
        RAMPA("El ritmo %s poco a poco, sin que se note", "Y %s un poco más, compás a compás"),
        CORTES("Se turnan a cortes, siguiendo el ritmo", "Un compás una, un compás la otra"),
        GOLPE("Corte limpio en el primer golpe", "Cambia de golpe, justo en el compás"),
        ECO("Un eco, y la nueva entra con su intro", "La de antes se va en un eco y entra esta"),
        NOSE("La escucharé antes de unirlas");
        /** Una unión de las que no se notan. */
        val fina: Boolean get() = this != GOLPE && this != ECO && this != NOSE
    }

    /** Lo que hace falta saber de una canción. [tono] −1 si no se sabe; [gusto] de 0 a 1; [medida]: ya la he escuchado. */
    class Cancion(val id: String, val titulo: String, val artista: String, val dura: Double, bpm: Double, conf: Double, val tono: Int,
                  val energia: Double, val gusto: Double, val generos: Set<String> = emptySet(), val medida: Boolean = true) {
        /** Su ritmo entre 70 y 140 (un reguetón a 171 es a 85,5); 0 si no está claro. */
        val bpm: Double = if (!medida || bpm <= 0 || conf < CLARO) 0.0 else if (bpm > 140) bpm / 2 else if (bpm < 70) bpm * 2 else bpm
        internal val lb = if (this.bpm > 0) ln(this.bpm) else 0.0
        internal val quien = limpio(artista.split(',', ';', '&').first())
        /** La misma canción en otra versión (remix, en directo, remasterizada…) tiene la misma clave. */
        internal val clave = limpio(titulo.split(" (", " [", " - ", " feat", " ft.", ignoreCase = true).first().ifBlank { titulo }) + "|" + quien
    }
    /** Cómo se une una canción con la siguiente; [sube]: los semitonos que se mueve la que entra (−1, 0 o 1). */
    class Junta(val como: Como, val sube: Int, val texto: String)

    private val RARO = Regex("[^a-z0-9 ]"); private val MARCAS = Regex("\\p{Mn}+")
    private fun limpio(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARCAS, "").replace(RARO, "").trim()

    /** El tono [k] (0–11 mayor, 12–23 menor), [d] semitonos más arriba. */
    fun mueve(k: Int, d: Int): Int = if (k < 0) k else if (k < 12) (k + d + 12) % 12 else 12 + (k - 12 + d + 12) % 12

    // ---------------------------------------------------------------- cómo se une cada una
    private val SUBE = listOf("La nueva sube medio tono y casan", "La nueva baja medio tono y casan")
    private fun casa(ritmo: String, tono: String) = "$ritmo y $tono"
    /** Todo lo que puede decir de una unión (para comprobar que cabe en un renglón). */
    val TEXTOS: List<String> = Como.values().flatMap { c -> c.dice.flatMap { t -> if ("%s" in t) listOf(t.format("sube"), t.format("baja")) else listOf(t) } } + SUBE +
        listOf("Mismo ritmo", "Ritmos parecidos").flatMap { r -> listOf(casa(r, "mismo tono"), casa(r, "tonos vecinos"), "$r: el bajo pasa de una a otra") }

    /** Cómo se une cada canción con la que viene detrás, en ese orden. [pistas]: el móvil puede separar batería, bajo y voz. */
    fun juntas(ses: List<Cancion>, pistas: Boolean = false): List<Junta> {
        val n = ses.size; if (n < 2) return emptyList()
        // los grupos de ritmo (seguidas y cercanas), cada uno a la media de los suyos
        val va = DoubleArray(n); var g = 0
        for (i in 1..n) {
            var lo = Double.MAX_VALUE; var hi = 0.0; var claras = i < n
            if (claras) for (j in g..i) { val b = ses[j].bpm; if (b <= 0) { claras = false; break }; lo = minOf(lo, b); hi = maxOf(hi, b) }
            if (claras && hi / lo <= ESTIRA) continue
            if (ses[g].bpm > 0) { var s = 0.0; for (j in g until i) s += ses[j].lb; val t = Math.round(exp(s / (i - g)) * 10) / 10.0; for (j in g until i) va[j] = t }
            g = i
        }
        // el tono: si la que entra choca con la de antes, medio tono arriba o abajo (y que no estropee la siguiente)
        val sube = IntArray(n); val sale = IntArray(n) { ses[it].tono }
        for (i in 1 until n) {
            val b = ses[i]; if (va[i] <= 0 || b.tono < 0 || sale[i - 1] < 0) continue
            var k = Mezcla.keyCompat(sale[i - 1], b.tono); if (k >= .85) continue
            var d = 0; for (s in intArrayOf(1, -1)) { val q = Mezcla.keyCompat(sale[i - 1], mueve(b.tono, s)); if (q > k + .1) { k = q; d = s } }
            if (d != 0 && i + 1 < n && Mezcla.keyCompat(mueve(b.tono, d), ses[i + 1].tono) + .35 < Mezcla.keyCompat(b.tono, ses[i + 1].tono)) d = 0
            sube[i] = d; sale[i] = mueve(b.tono, d)
        }
        val out = ArrayList<Junta>(n - 1); var antes: Como? = null
        for (i in 0 until n - 1) {
            val a = ses[i]; val b = ses[i + 1]; val kc = Mezcla.keyCompat(sale[i], sale[i + 1])
            val lejos = if (va[i] > 0 && va[i + 1] > 0) abs(ln(va[i + 1] / va[i])) else 9.0
            val como = when {
                !a.medida || !b.medida -> Como.NOSE
                lejos == 0.0 -> {
                    var funde = if (kc >= .5 || pistas) 3 + (kc - .5) + .4 else -9.0; var cortes = if (kc >= .85) 2.4 else -9.0; var golpe = 1.2
                    when (antes) { Como.FUNDE, Como.PISTAS, Como.RAMPA -> funde -= 1.5; Como.CORTES -> cortes -= 1.5; Como.GOLPE, Como.ECO -> golpe -= 1.5; else -> {} }
                    if (funde >= cortes && funde >= golpe) (if (kc < .85 && pistas) Como.PISTAS else Como.FUNDE) else if (cortes >= golpe) Como.CORTES else Como.GOLPE
                }
                lejos <= ln(RAMPA) && (kc >= .5 || pistas) -> Como.RAMPA
                else -> Como.ECO
            }
            out.add(Junta(como, sube[i + 1], cuenta(como, sube[i + 1], va[i + 1] > va[i], abs(a.lb - b.lb), kc, out.lastOrNull()?.texto)))
            antes = como
        }
        return out
    }
    /** Cómo se une cada una en una mezcla ya planeada: lo que va a hacer de verdad. */
    fun juntas(p: NovaRemix.Plan): List<Junta> {
        val out = ArrayList<Junta>()
        for (i in p.trans.indices) {
            val a = p.order[i]; val b = p.order[i + 1]; val ta = if (a.tc > 0) a.tc else a.bpm; val tb = if (b.tc > 0) b.tc else b.bpm; val kc = Mezcla.keyCompat(a.keyOut, b.keyOut)
            val como = when {
                p.trans[i] == NovaRemix.CORTES -> Como.CORTES
                p.trans[i] == NovaRemix.DROP -> if (p.xBars[i] >= 2) Como.ECO else Como.GOLPE
                abs(ln(tb / ta)) > 1e-9 -> Como.RAMPA
                p.pt.getOrElse(i) { 0 } == 1 -> Como.PISTAS
                else -> Como.FUNDE
            }
            out.add(Junta(como, b.shift, cuenta(como, b.shift, tb > ta, abs(ln(b.bpm / a.bpm)), kc, out.lastOrNull()?.texto)))
        }
        return out
    }
    /** Contado para leerlo ([dicho]: lo que se ha dicho de la unión de antes, para no repetirse). */
    private fun cuenta(como: Como, sube: Int, acelera: Boolean, lejos: Double, kc: Double, dicho: String?): String {
        val va = if (acelera) "sube" else "baja"
        val t = if (como == Como.FUNDE && sube != 0) SUBE[if (sube > 0) 0 else 1]
            else if (como == Como.FUNDE) (if (lejos <= .04) "Mismo ritmo" else "Ritmos parecidos").let { r -> if (kc >= 1) casa(r, "mismo tono") else if (kc >= .85) casa(r, "tonos vecinos") else "$r: el bajo pasa de una a otra" }
            else como.dice[0].format(va)
        return if (t != dicho) t else como.dice.last().format(va)
    }

    // ---------------------------------------------------------------- cuánto cuesta unir dos
    /** Lo bien que casa el tono de [b] después de [a], si hace falta moviéndola medio tono. */
    private fun tonos(a: Int, b: Int): Double {
        val k = Mezcla.keyCompat(a, b); if (k >= .85 || a < 0 || b < 0) return k
        return max(k, .95 * max(Mezcla.keyCompat(a, mueve(b, 1)), Mezcla.keyCompat(a, mueve(b, -1))))
    }
    /** Lo que cuesta poner [b] detrás de [a] (0: como si fueran la misma): el ritmo, el tono, que la energía no caiga de golpe y no repetir artista. */
    private fun cuesta(a: Cancion, b: Cancion): Double {
        var c = max(0.0, a.energia - b.energia - .1) * 3
        if (a.quien == b.quien && a.quien.isNotEmpty()) c += 2.5
        if (a.bpm <= 0 || b.bpm <= 0) return c + (if (a.generos.any { it in b.generos }) 1.4 else if (a.generos.isEmpty() || b.generos.isEmpty()) 2.2 else 3.4)
        val d = abs(a.lb - b.lb)
        return c + d * 6 + (if (d > LE) .6 else 0.0) + (if (d > LR) 1.5 else 0.0) + (1 - tonos(a.tono, b.tono)) * 1.4
    }
    private val LE = ln(ESTIRA); private val LR = ln(RAMPA)
    private fun une(a: Cancion, b: Cancion) = if (a.bpm <= 0 || b.bpm <= 0) a.generos.any { it in b.generos } || a.generos.isEmpty() && b.generos.isEmpty() else abs(a.lb - b.lb) <= LR && tonos(a.tono, b.tono) >= .5

    /** Una de cada canción (la misma en dos versiones, la que más te gusta). */
    private fun unicas(todas: List<Cancion>, menos: Set<String> = emptySet()): List<Cancion> {
        val m = LinkedHashMap<String, Cancion>(todas.size * 2)
        for (c in todas) { if (c.clave in menos) continue; val y = m[c.clave]; if (y == null || c.gusto > y.gusto) m[c.clave] = c }
        return ArrayList(m.values)
    }
    /** Las uniones que se notarían en esa sesión (las que aún no se han medido no cuentan: no se sabe). */
    private fun bruscas(ses: List<Cancion>, pistas: Boolean) = juntas(ses, pistas).count { it.como == Como.GOLPE || it.como == Como.ECO }

    // ---------------------------------------------------------------- la propuesta
    private const val GUSTO = 2.4; private const val SUERTE = 1.1; private const val VISTA = 3.0; private const val MEDIDA = 1.2
    private class Hilo(val ses: IntArray, val vale: Double, val feas: Int)

    /**
     * Una sesión de hasta [n] canciones: que te gusten, que casen de verdad y que no se repitan ([vistas]: las que ya te he
     * propuesto, que se dejan para el final). Si para llegar a [n] hay que unir dos que no casan, se queda más corta.
     */
    fun propone(todas: List<Cancion>, azar: Random, vistas: Set<String> = emptySet(), pistas: Boolean = false, n: Int = MAX): List<Cancion> {
        val u = unicas(todas); if (u.size < MIN) return emptyList()
        val vale = DoubleArray(u.size) { val c = u[it]; c.gusto * GUSTO + azar.nextDouble() * SUERTE + (if (c.medida) MEDIDA else 0.0) - (if (c.id in vistas) VISTA else 0.0) }
        // en el bombo, las que más valen y, para las doce primeras, las que mejor les siguen de toda tu música
        val orden = u.indices.sortedByDescending { vale[it] }
        val bombo = LinkedHashSet<Int>(orden.take(48))
        for (a in orden.take(12)) u.indices.asSequence().filter { it != a && une(u[a], u[it]) }.map { it to vale[it] - cuesta(u[a], u[it]) }.let { mejores(it, 8) }.forEach { bombo.add(it) }
        val b = bombo.toIntArray(); val m = b.size
        val coste = Array(m) { i -> DoubleArray(m) { j -> if (i == j) 99.0 else cuesta(u[b[i]], u[b[j]]) } }; val casa = Array(m) { i -> BooleanArray(m) { j -> i != j && (une(u[b[i]], u[b[j]]) || pistas && u[b[i]].bpm > 0 && u[b[j]].bpm > 0 && abs(u[b[i]].lb - u[b[j]].lb) <= LR) } }
        // se van alargando los hilos, siempre con los mejores (y nunca todos empezando por la misma)
        var hilos = List(m) { Hilo(intArrayOf(it), vale[b[it]], 0) }.sortedByDescending { it.vale }.take(30)
        val largos = ArrayList<List<Hilo>>(); val tope = minOf(n, m)
        for (l in 2..tope) {
            val nuevos = ArrayList<Hilo>(hilos.size * m)
            for (h in hilos) for (j in 0 until m) {
                if (j in h.ses) continue
                val x = u[b[j]]; val suyas = h.ses.count { u[b[it]].quien == x.quien && x.quien.isNotEmpty() }
                nuevos.add(Hilo(h.ses + j, h.vale + vale[b[j]] - coste[h.ses.last()][j] * 1.5 - (if (suyas >= 2) 4.0 else suyas * .4), h.feas + (if (casa[h.ses.last()][j]) 0 else 1)))
            }
            nuevos.sortWith(compareBy<Hilo> { it.feas }.thenByDescending { it.vale })
            val por = HashMap<Int, Int>(); hilos = nuevos.filter { h -> val k = (por[h.ses[0]] ?: 0) + 1; por[h.ses[0]] = k; k <= 12 }.take(90)
            largos.add(hilos)
        }
        fun de(h: Hilo) = h.ses.map { u[b[it]] }
        for (l in largos.indices.reversed()) largos[l].firstOrNull { it.feas == 0 && bruscas(de(it), pistas) == 0 }?.let { if (l > 0 || tope == 2) return de(it) }
        return de(largos[minOf(1, largos.size - 1)].minWith(compareBy<Hilo> { bruscas(de(it), pistas) }.thenByDescending { it.vale }))
    }
    private fun mejores(s: Sequence<Pair<Int, Double>>, k: Int): List<Int> {
        val q = java.util.PriorityQueue<Pair<Int, Double>>(k + 1, compareBy { it.second }); for (p in s) { q.add(p); if (q.size > k) q.poll() }
        return q.map { it.first }
    }

    /** Otra canción para el puesto [k], que case con las de al lado (sin las [vistas] ahí); nada si ya no quedan. */
    fun cambia(ses: List<Cancion>, k: Int, todas: List<Cancion>, vistas: Set<String>, pistas: Boolean = false): Cancion? {
        val puestas = ses.mapTo(HashSet()) { it.clave }; val a = ses.getOrNull(k - 1); val z = ses.getOrNull(k + 1)
        fun vale(c: Cancion): Double = c.gusto * GUSTO + (if (c.medida) MEDIDA else 0.0) - (if (a != null) cuesta(a, c) else 0.0) * 1.5 - (if (z != null) cuesta(c, z) else 0.0) * 1.5
        fun feas(c: Cancion): Int = (if (a == null || une(a, c)) 0 else 1) + (if (z == null || une(c, z)) 0 else 1)
        val v = unicas(todas, puestas).filter { it.id !in vistas }.map { Triple(it, feas(it), vale(it)) }.sortedWith(compareBy<Triple<Cancion, Int, Double>> { it.second }.thenByDescending { it.third })
        // (de las primeras, la que de verdad deja la sesión entera más fina)
        return v.take(12).minWithOrNull(compareBy { t -> bruscas(ses.toMutableList().also { it[k] = t.first }, pistas) })?.first
    }

    /** Hasta [n] canciones que se unirían bien detrás de [de] (sin las ya elegidas, [menos], ni otras versiones suyas), primero las que más te gustan y mejor casan. */
    fun casan(de: Cancion, todas: List<Cancion>, menos: Set<String>, n: Int = 8): List<Cancion> {
        val fuera = todas.filter { it.id in menos }.mapTo(hashSetOf(de.clave)) { it.clave }
        return unicas(todas, fuera).filter { une(de, it) }.sortedByDescending { it.gusto * GUSTO + (if (it.medida) MEDIDA else 0.0) - cuesta(de, it) * 1.5 }.take(n)
    }

    /** Las que has elegido tú, en el orden en que mejor casan (y, si da igual, de menos a más). */
    fun ordena(ses: List<Cancion>, pistas: Boolean = false): List<Cancion> {
        if (ses.size < 2) return ses
        var mejor = ses; var va = Double.MAX_VALUE; val a = ses.toMutableList()
        fun prueba(k: Int) {
            if (k == a.size) {
                val c = bruscas(a, pistas) * 10 + a.zipWithNext().sumOf { (x, y) -> cuesta(x, y) } + (a.first().energia - a.last().energia) * .5
                if (c < va - 1e-9) { va = c; mejor = a.toList() }
                return
            }
            for (i in k until a.size) { val x = a[k]; a[k] = a[i]; a[i] = x; prueba(k + 1); a[i] = a[k]; a[k] = x }
        }
        prueba(0); return mejor
    }

    // ---------------------------------------------------------------- la que ya está planeada: por dónde va
    /** Lo que se montan dos seguidas en el dibujo de los platos (de 0 a 1 de lo que ocupa cada una). */
    const val MONTA = .24
    /** Qué canción suena a los [seg] segundos ([manda]: desde cuándo manda cada una). */
    fun cual(manda: DoubleArray, seg: Double): Int { var k = 0; for (i in 1 until manda.size) if (seg >= manda[i]) k = i; return k }
    /** El segundo al que llevan «siguiente» ([d] = 1; −1 si detrás no hay ninguna) y «anterior» ([d] = −1: al principio de la que suena o, si acaba de empezar, a la de antes). */
    fun salto(manda: DoubleArray, seg: Double, d: Int): Double {
        fun en(i: Int) = if (i <= 0) 0.0 else manda[i]
        val k = cual(manda, seg); return if (d > 0) (if (k + 1 < manda.size) manda[k + 1] else -1.0) else if (seg - en(k) > 4) en(k) else en(k - 1)
    }
    /** La canción que está entrando a los [seg] segundos mientras aún se oye la de antes (desde [pasoA] hasta [pasoZ]); −1 si se oye una sola. */
    fun entra(pasoA: DoubleArray, pasoZ: DoubleArray, seg: Double): Int { for (i in 1 until pasoA.size) if (seg >= pasoA[i] && seg < pasoZ[i]) return i; return -1 }
    /** Por dónde va la aguja en el dibujo de los platos (de 0 a 1), donde todas ocupan lo mismo duren lo que duren. */
    fun aguja(pasoA: DoubleArray, pasoZ: DoubleArray, total: Double, seg: Double): Double {
        val n = pasoA.size; val largo = 1 / (n - (n - 1) * MONTA); var t0 = 0.0; var x0 = 0.0
        for (k in 1..2 * n - 1) {   // (lo que dura cada tramo: hasta que entra la siguiente, hasta que se va la de antes… y hasta el final)
            val i = (k + 1) / 2; val fin = i >= n
            val t = maxOf(t0, if (fin) total else if (k % 2 == 1) pasoA[i] else pasoZ[i]); val x = if (fin) 1.0 else i * largo * (1 - MONTA) + (if (k % 2 == 1) 0.0 else largo * MONTA)
            if (seg < t) return if (seg <= t0) x0 else x0 + (x - x0) * (seg - t0) / (t - t0)
            t0 = t; x0 = x; if (fin) break
        }
        return 1.0
    }

    /** Los minutos que durará (cada una pierde un poco de su intro y de su final, y se montan unas en otras). */
    fun minutos(ses: List<Cancion>): Int = max(1, (ses.sumOf { if (it.dura > 0) it.dura else 200.0 } * .8 / 60).roundToInt())
}
