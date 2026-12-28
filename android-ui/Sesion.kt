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
 * orden, cómo casa cada una con la siguiente, qué otra vale si cambias una y cuánto durará. Solo cuentas, sin nada de
 * Android: se prueba en el ordenador (pruebas/sesion), donde además se compara con lo que hace de verdad el planificador de
 * las mezclas (NovaRemix.mezcla), que manda: qué truco hace en cada unión lo elige él después de escucharlas (NovaDj).
 */
object Sesion {
    const val MIN = 2
    const val MAX = 5
    /** (los del planificador: hasta aquí van juntas al mismo ritmo, y hasta aquí se unen cambiándolo poco a poco) */
    const val ESTIRA = 1.08
    const val RAMPA = 1.20
    /** Con menos seguridad que esta, su ritmo no está claro. */
    private const val CLARO = 1.5

    /**
     * Cómo casan dos seguidas. FUNDE mismo ritmo y tonos que van bien · PISTAS mismo ritmo y otro tono, pero el móvil puede unirlas por
     * partes · RAMPA un ritmo cerca del otro · CHOCA mismo ritmo y tonos que chocan · APARTE no pueden sonar juntas · NOSE aún sin medir.
     */
    enum class Como(vararg val dice: String) {
        FUNDE("Esta también casa con la de antes"),
        PISTAS("Mismo ritmo, aunque cambia el tono", "Vuelve a cambiar el tono, no el ritmo"),
        RAMPA("Un poco más %s que la de antes", "Y esta, otro poco más %s"),
        CHOCA("Mismo ritmo, pero sus tonos chocan", "Tampoco casan los tonos, y el ritmo sí"),
        APARTE("Cambia mucho de ritmo: una acaba y entra otra", "También cambia mucho de ritmo"),
        NOSE("La escucharé antes de unirlas");
        /** De las que se pueden unir sin que se note. */
        val fina: Boolean get() = this == FUNDE || this == PISTAS || this == RAMPA
    }

    /** Lo que hace falta saber de una canción. [tono] −1 si no se sabe; [gusto] de 0 a 1; [medida]: ya la he escuchado; [canta]: en qué parte de ella canta alguien (0…1; NaN, si no se sabe). */
    class Cancion(val id: String, val titulo: String, val artista: String, val dura: Double, bpm: Double, conf: Double, val tono: Int,
                  val energia: Double, val gusto: Double, val generos: Set<String> = emptySet(), val medida: Boolean = true, ana: Mezcla.Ana? = null, val canta: Double = ana?.vocal ?: Double.NaN) {
        /** Su ritmo; 0 si no está claro. */
        val bpm: Double = if (!medida || bpm <= 0 || conf < CLARO) 0.0 else bpm
        /** Lo que se mira para ver si casa con otra (la misma cuenta que en toda la app: [Mezcla.casan]). */
        internal val p = Mezcla.Perfil(ana, generos, this.bpm, if (this.bpm > 0) 3.0 else 0.0, tono, if (medida) energia else Double.NaN, id)
        internal val quien = limpio(artista.split(',', ';', '&').first())
        /** La misma canción en otra versión (remix, en directo, remasterizada…) tiene la misma clave. */
        internal val clave = limpio(titulo.split(" (", " [", " - ", " feat", " ft.", ignoreCase = true).first().ifBlank { titulo }) + "|" + quien
    }
    /** Cómo se une una canción con la siguiente; [sube]: los semitonos que se mueve la que entra (−1, 0 o 1). */
    class Junta(val como: Como, val sube: Int, val texto: String)

    private val RARO = Regex("[^a-z0-9 ]"); private val MARCAS = Regex("\\p{Mn}+")
    private fun limpio(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARCAS, "").replace(RARO, "").trim()

    // ---------------------------------------------------------------- cómo se une cada una
    private val SUBE = listOf("La nueva sube medio tono y casan", "La nueva baja medio tono y casan")
    private fun casa(ritmo: String, tono: String) = "$ritmo y $tono"
    private const val SIN = "Sin un ritmo claro: entra al acabar la otra"
    /** Todo lo que puede decir de una unión antes de planearla (para comprobar que cabe en un renglón). */
    val TEXTOS: List<String> = Como.values().flatMap { c -> c.dice.flatMap { t -> if ("%s" in t) listOf(t.format("rápida"), t.format("lenta")) else listOf(t) } } + SUBE + SIN +
        listOf("Mismo ritmo", "Ritmos parecidos").flatMap { r -> listOf("mismo tono", "tonos vecinos", "tonos distintos").map { casa(r, it) } }
    /** Cómo casan: [lejos], el logaritmo de lo que va de un ritmo a otro (0, el mismo); [kc], lo que casan sus tonos. */
    private fun como(lejos: Double, kc: Double, pistas: Boolean): Como = if (lejos <= 1e-9) (if (kc >= .5) Como.FUNDE else if (pistas) Como.PISTAS else Como.CHOCA) else if (lejos <= ln(RAMPA) && (kc >= .5 || pistas)) Como.RAMPA else Como.APARTE

    /** Cómo se une cada canción con la que viene detrás, en ese orden. [pistas]: el móvil puede separar batería, bajo y voz. */
    fun juntas(ses: List<Cancion>, pistas: Boolean = false): List<Junta> {
        val n = ses.size; if (n < 2) return emptyList()
        // los grupos de ritmo (seguidas y cercanas), cada uno a la media de los suyos
        // (al doble o a la mitad, para que las que van seguidas queden cerca: igual que el motor)
        val corte = NovaRemix.corteMez(DoubleArray(n) { ses[it].bpm }); val rit = DoubleArray(n) { NovaRemix.enCorte(ses[it].bpm, corte) }; val lr = DoubleArray(n) { if (rit[it] > 0) ln(rit[it]) else 0.0 }
        val va = DoubleArray(n); var g = 0
        for (i in 1..n) {
            var lo = Double.MAX_VALUE; var hi = 0.0; var claras = i < n
            if (claras) for (j in g..i) { val b = rit[j]; if (b <= 0) { claras = false; break }; lo = minOf(lo, b); hi = maxOf(hi, b) }
            if (claras && hi / lo <= ESTIRA) continue
            if (ses[g].bpm > 0) { var s = 0.0; for (j in g until i) s += lr[j]; val t = Math.round(exp(s / (i - g)) * 10) / 10.0; for (j in g until i) va[j] = t }
            g = i
        }
        // el tono: si la que entra choca con la de antes, medio tono arriba o abajo (y que no estropee la siguiente)
        val sube = IntArray(n); val sale = IntArray(n) { ses[it].tono }
        for (i in 1 until n) {
            val b = ses[i]; if (va[i] <= 0 || b.tono < 0 || sale[i - 1] < 0) continue
            var k = Mezcla.keyCompat(sale[i - 1], b.tono); if (k >= .85) continue
            var d = 0; for (s in intArrayOf(1, -1)) { val q = Mezcla.keyCompat(sale[i - 1], Mezcla.mueve(b.tono, s)); if (q > k + .1) { k = q; d = s } }
            if (d != 0 && i + 1 < n && Mezcla.keyCompat(Mezcla.mueve(b.tono, d), ses[i + 1].tono) + .35 < Mezcla.keyCompat(b.tono, ses[i + 1].tono)) d = 0
            sube[i] = d; sale[i] = Mezcla.mueve(b.tono, d)
        }
        val out = ArrayList<Junta>(n - 1)
        for (i in 0 until n - 1) {
            val kc = Mezcla.keyCompat(sale[i], sale[i + 1]); val claro = va[i] > 0 && va[i + 1] > 0
            val como = if (!ses[i].medida || !ses[i + 1].medida) Como.NOSE else como(if (claro) abs(ln(va[i + 1] / va[i])) else 9.0, kc, pistas)
            out.add(Junta(como, sube[i + 1], cuenta(como, sube[i + 1], va[i + 1] > va[i], claro, abs(lr[i] - lr[i + 1]), kc, out.lastOrNull()?.texto)))
        }
        return out
    }
    /** Contado para leerlo ([dicho]: lo que se ha dicho de la unión de antes, para no repetirse). */
    private fun cuenta(como: Como, sube: Int, acelera: Boolean, claro: Boolean, lejos: Double, kc: Double, dicho: String?): String {
        val va = if (acelera) "rápida" else "lenta"
        val t = if (como == Como.FUNDE && sube != 0) SUBE[if (sube > 0) 0 else 1]
            else if (como == Como.FUNDE) casa(if (lejos <= .04) "Mismo ritmo" else "Ritmos parecidos", if (kc >= 1) "mismo tono" else if (kc >= .85) "tonos vecinos" else "tonos distintos")
            else if (como == Como.APARTE && !claro) SIN else como.dice[0].format(va)
        return if (t != dicho) t else como.dice.last().format(va)
    }

    /** Cómo se une cada una en una mezcla ya planeada: lo que va a hacer Nova de verdad. */
    fun juntas(p: NovaRemix.Plan): List<Junta> {
        val out = ArrayList<Junta>()
        for (i in p.union.indices) {
            val a = p.order[i]; val b = p.order[i + 1]
            out.add(Junta(como(if (a.fit && b.fit) abs(ln(b.tc / a.tc)) else 9.0, Mezcla.keyCompat(a.keyOut, b.keyOut), p.pistas), b.shift, hace(p.union[i], a, b, out.lastOrNull()?.texto)))
        }
        return out
    }
    /** Lo que hace en una unión, para leerlo: de las dos formas de decirlo, la que no se haya dicho en la de antes. */
    private fun hace(u: NovaDj.Union, a: NovaRemix.Song, b: NovaRemix.Song, dicho: String?): String {
        val sube = b.tc > a.tc
        val l = when (u.truco) {
            NovaDj.FUNDIDO -> when {
                u.pistas -> listOf("Primero su batería, y luego lo demás", "Entra por partes: batería, bajo y melodía")
                a.fit && b.fit && abs(ln(b.tc / a.tc)) > .004 -> if (sube) listOf("Se funden y el ritmo sube poco a poco", "Otra vez juntas, y el ritmo sube") else listOf("Se funden y el ritmo baja poco a poco", "Otra vez juntas, y el ritmo baja")
                u.vozA >= 0 || u.vozB >= 0 -> listOf("Se funden sin que se pisen las voces", "Suenan juntas y solo canta una")
                u.aguanta >= 0 || u.acaba -> listOf("Entra debajo de su última frase", "Asoma mientras la otra acaba de cantar")
                u.giro == 0 -> listOf("Entra de lleno y la otra se apaga debajo", "Manda esta, y la de antes se va por debajo")
                else -> listOf("Se funden ${u.x} compases y cambian los bajos", "${u.x} compases juntas, y el bajo cambia")
            }
            NovaDj.FILTRO -> listOf("Una se apaga por arriba y la otra asoma", "Otro filtro: una se va y la otra asoma")
            NovaDj.ECO -> if (u.acaba) listOf("La de antes acaba del todo y entra esta", "Esta también espera a que la otra acabe") else listOf("Su última palabra se queda en un eco", "Acaba su frase, un eco, y entra esta")
            NovaDj.GOLPE -> listOf("Corte limpio en el primer golpe", "Cambia de golpe, justo en el compás")
            NovaDj.FRENO -> listOf("El disco se frena, y entra esta", "Otro frenazo, y entra esta")
            NovaDj.REBOBINA -> listOf("El disco sale hacia atrás, y entra esta", "Otra vez el disco hacia atrás, y esta")
            NovaDj.RODILLO -> listOf("Un trocito se repite cada vez más rápido", "Otra vez se repite un trocito, y entra")
            else -> listOf("Medio compás una, medio compás la otra", "Otra vez a trocitos, siguiendo el ritmo")
        }
        return if (l[0] != dicho) l[0] else l[1]
    }

    // ---------------------------------------------------------------- cuánto cuesta unir dos
    /** Lo que cuesta poner [b] detrás de [a] (0: como si fueran la misma): lo que les falta para casar (moviendo la nueva medio tono, si hace falta) y repetir artista. */
    private fun cuesta(a: Cancion, b: Cancion): Double = (1 - Mezcla.casan(a.p, b.p, true)) * 6 + (if (a.quien == b.quien && a.quien.isNotEmpty()) 2.5 else 0.0)
    private val LR = ln(RAMPA)
    private fun une(a: Cancion, b: Cancion) = if (a.bpm <= 0 || b.bpm <= 0) a.generos.any { it in b.generos } || a.generos.isEmpty() && b.generos.isEmpty() else Mezcla.lejos(a.p, b.p) <= LR && Mezcla.tonoMovido(a.tono, b.tono) >= .5

    /** Una de cada canción (la misma en dos versiones, la que más te gusta). */
    private fun unicas(todas: List<Cancion>, menos: Set<String> = emptySet()): List<Cancion> {
        val m = LinkedHashMap<String, Cancion>(todas.size * 2)
        for (c in todas) { if (c.clave in menos) continue; val y = m[c.clave]; if (y == null || c.gusto > y.gusto) m[c.clave] = c }
        return ArrayList(m.values)
    }
    /** Las uniones que se notarían en esa sesión (las que aún no se han medido no cuentan: no se sabe). */
    private fun bruscas(ses: List<Cancion>, pistas: Boolean) = juntas(ses, pistas).count { it.como == Como.CHOCA || it.como == Como.APARTE }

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
        val coste = Array(m) { i -> DoubleArray(m) { j -> if (i == j) 99.0 else cuesta(u[b[i]], u[b[j]]) } }; val casa = Array(m) { i -> BooleanArray(m) { j -> i != j && (une(u[b[i]], u[b[j]]) || pistas && u[b[i]].bpm > 0 && u[b[j]].bpm > 0 && Mezcla.lejos(u[b[i]].p, u[b[j]].p) <= LR) } }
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
