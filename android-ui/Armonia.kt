package __PACKAGE__

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * 6.2 · Fase 5, tanda 2 · El orden de una mezcla, como lo haría un DJ. La energía sigue la forma que toca (el arco de
 * siempre: sube y al final baja un poco; o solo baja, o solo sube) y, además, cada canción casa con la siguiente. Tampoco
 * van dos del mismo artista seguidas. Sin nada de Android: se prueba en el ordenador (pruebas/mezcla).
 *
 * 9.0 beta 2 · Lo que casan dos canciones lo dice una sola cuenta para toda la app ([Mezcla.casan]). Y aquí se ponen en fila todas:
 * las de una mezcla ([ordenar]), las que vienen detrás de la que suena ([cadena]) y las de toda tu música ([vuelta]).
 */
object Armonia {
    /** Una canción para ordenar: lo que se mira de ella para ver si casa ([p]), su artista y cuánto apetece ahora ([gusto]). */
    class Pieza(val id: String, val p: Mezcla.Perfil, val artist: String, val gusto: Double = 0.0) {
        /** Su energía (0…1), o null si no se sabe. */
        val e: Double? get() = p.energia.takeIf { !it.isNaN() }
        fun de(otra: Pieza) = artist.isNotEmpty() && artist == otra.artist
    }

    /** Lo que pesa cada cosa: seguir la forma, que cada una case con la siguiente (más, con «Mezclas largas») y no repetir artista. */
    class Pesos(val forma: Double = 1.2, val casa: Double = 5.5, val artista: Double = 4.0)

    /** Lo que cuesta pasar de a a b (0 = perfecto). */
    fun paso(a: Pieza, b: Pieza, p: Pesos): Double = p.casa * (1 - Mezcla.casan(a.p, b.p)) + (if (a.de(b)) p.artista else 0.0)

    /** El orden de partida: el de siempre («arrangeArc»: de menos a más energía y, una de cada tres, de vuelta al final),
     *  o de más a menos («baja»), o de menos a más («sube»). */
    fun forma(ps: List<Pieza>, forma: String): List<Int> {
        val s = ps.indices.sortedBy { ps[it].e ?: 0.5 }
        return when (forma) {
            "baja" -> s.reversed()
            "sube" -> s
            else -> { val up = ArrayList<Int>(); val down = ArrayList<Int>(); s.forEachIndexed { i, x -> if (i % 3 == 2) down.add(x) else up.add(x) }; up + down.reversed() }
        }
    }

    /**
     * El orden: parte de la forma de la energía y prueba cambios (intercambiar dos, darle la vuelta a un trozo, mover
     * una) quedándose con los que dejan la mezcla mejor. Con la misma semilla sale siempre lo mismo.
     */
    fun ordenar(ps: List<Pieza>, forma: String, seed: Long, p: Pesos = Pesos()): List<String> {
        val n = ps.size
        if (n <= 2) return forma(ps, forma).map { ps[it].id }
        val rnd = Random(seed)
        val known = ps.count { it.e != null } >= n * 0.6
        val start: IntArray
        val tgt: DoubleArray?
        if (known) {
            start = forma(ps, forma).toIntArray()
            tgt = DoubleArray(n) { ps[start[it]].e ?: 0.5 }
        } else {
            // sin saber la energía de casi ninguna: solo lo que casan y los artistas
            val l = ps.indices.toMutableList(); l.shuffle(rnd); start = l.toIntArray(); tgt = null
        }
        // («baja» y «sube» son lo que se ha pedido —algo tranquilo, algo con marcha—: ahí la forma manda más)
        val fw = if (forma == "arco") p.forma else p.forma * 1.8
        val T = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 0.0 else paso(ps[i], ps[j], p) } }
        val e = DoubleArray(n) { ps[it].e ?: 0.5 }
        fun cost(o: IntArray): Double {
            var c = 0.0
            if (tgt != null) for (i in 0 until n) c += fw * abs(e[o[i]] - tgt[i])
            for (i in 0 until n - 1) c += T[o[i]][o[i + 1]]
            return c
        }
        val nx = IntArray(n)
        // un cambio al azar: intercambiar dos, darle la vuelta a un trozo o mover una
        fun mueve(o: IntArray) {
            var i = rnd.nextInt(n); var j = rnd.nextInt(n); if (i == j) return
            if (i > j) { val t = i; i = j; j = t }
            when (rnd.nextInt(3)) {
                0 -> { val t = o[i]; o[i] = o[j]; o[j] = t }
                1 -> { var a = i; var b = j; while (a < b) { val t = o[a]; o[a] = o[b]; o[b] = t; a++; b-- } }
                else -> { val v = o[i]; System.arraycopy(o, i + 1, o, i, j - i); o[j] = v }
            }
        }
        // mejorar mientras se pueda (con un tope, para que una mezcla muy larga no tarde)
        val tries = minOf(200 * n, 24000)
        fun sube(o: IntArray, c0: Double): Double {
            var cc = c0
            repeat(tries) {
                System.arraycopy(o, 0, nx, 0, n); mueve(nx)
                val c = cost(nx)
                if (c < cc - 1e-9) { cc = c; System.arraycopy(nx, 0, o, 0, n) }
            }
            return cc
        }
        val best = start.copyOf(); var bc = sube(best, cost(best))
        // y unas vueltas más: se sacude un poco lo mejor y se vuelve a mejorar (para no quedarse en lo primero que sale)
        val cur = IntArray(n)
        repeat(if (n > 60) 3 else 8) {
            System.arraycopy(best, 0, cur, 0, n); repeat(3) { mueve(cur) }
            val c = sube(cur, cost(cur))
            if (c < bc - 1e-9) { bc = c; System.arraycopy(cur, 0, best, 0, n) }
        }
        return best.map { ps[it].id }
    }

    // ---------------------------------------------------------------- 9.0 beta 2 · lo que viene detrás
    /**
     * Las [n] que vienen detrás de [de]: cada una va bien con la de antes (no solo con la que suena ahora) y son de las que más
     * apetecen ([Pieza.gusto]). Nadie se repite en cuatro seguidas mientras haya de otros. [pega]: cuánto manda que casen.
     */
    fun cadena(todas: List<Pieza>, de: Pieza?, n: Int, azar: Random, pega: Double = 1.3): List<Pieza> {
        if (todas.isEmpty() || n <= 0) return emptyList()
        // (de miles, las que más apetecen y las que mejor siguen a la que suena)
        val ps = if (todas.size <= 2 * BOMBO) todas else { val m = todas.sortedByDescending { it.gusto }; val a = m.take(BOMBO); if (de == null) a else a + m.drop(BOMBO).map { it to it.gusto + 2 * pega * Mezcla.casan(de.p, it.p) }.sortedByDescending { it.second }.take(BOMBO).map { it.first } }
        val suerte = DoubleArray(ps.size) { azar.nextDouble() * 0.12 }
        class Hilo(val va: IntArray, val vale: Double)
        fun ultima(h: Hilo): Pieza? = if (h.va.isEmpty()) de else ps[h.va.last()]
        fun repite(h: Hilo, x: Pieza): Boolean { for (k in 1..3) { val i = h.va.size - k; val y = if (i >= 0) ps[h.va[i]] else if (i == -1) de else null; if (y != null && x.de(y)) return true }; return false }
        var hilos = listOf(Hilo(IntArray(0), 0.0))
        repeat(minOf(n, ps.size)) {
            // (de cada hilo salen las que mejor le siguen, y se quedan los mejores: así la primera también se elige pensando en la segunda)
            val nuevos = ArrayList<Hilo>()
            for (h in hilos) {
                val u = ultima(h); val m = java.util.PriorityQueue<Pair<Double, Int>>(ANCHO + 1, compareBy { it.first })
                for (i in ps.indices) {
                    if (i in h.va) continue
                    val x = ps[i]; val v = x.gusto + suerte[i] + (if (u != null) pega * Mezcla.casan(u.p, x.p) else 0.0) - (if (repite(h, x)) 3.0 else 0.0)
                    if (m.size < ANCHO) m.add(v to i) else if (v > m.peek()!!.first) { m.poll(); m.add(v to i) }
                }
                for ((v, i) in m) nuevos.add(Hilo(h.va + i, h.vale + v))
            }
            if (nuevos.isNotEmpty()) hilos = nuevos.sortedByDescending { it.vale }.take(ANCHO)
        }
        return hilos[0].va.map { ps[it] }
    }
    private const val ANCHO = 6
    private const val BOMBO = 200

    /** En qué sitio de una fila ya hecha entra mejor [x], del [desde] en adelante. */
    fun donde(fila: List<Pieza>, x: Pieza, desde: Int, azar: Random): Int {
        val n = fila.size; if (desde >= n) return n
        val p = Pesos(casa = 3.0, artista = 2.5); var mejor = n; var menos = Double.MAX_VALUE; val hay = n - desde + 1
        for (t in 0 until minOf(hay, 2 * MIRA)) {
            val i = desde + (if (hay <= 2 * MIRA) t else azar.nextInt(hay)); val a = fila.getOrNull(i - 1); val b = fila.getOrNull(i)
            val c = (if (a != null) paso(a, x, p) else p.casa / 2) + (if (b != null) paso(x, b, p) else p.casa / 2) - (if (a != null && b != null) paso(a, b, p) else 0.0)
            if (c < menos) { menos = c; mejor = i }
        }
        return mejor
    }

    /**
     * Toda la música en fila, sin repetir ninguna (para «Todo mi Órbita»), empezando por la [primera]: cada una casa con la siguiente,
     * la energía va y viene en olas de unas catorce canciones y nadie se repite en tres seguidas. Primero se va eligiendo la que
     * mejor sigue; después, las que han quedado mal puestas (sobre todo las últimas) se cambian a donde casen mejor.
     */
    fun vuelta(ps: List<Pieza>, primera: Int, azar: Random): List<Int> {
        val n = ps.size; if (n == 0) return emptyList()
        val fase = azar.nextDouble() * 6.28; val p = Pesos(casa = 3.0, artista = 2.5)
        // (hasta 400, lo que cuesta cada pareja se calcula una vez y se prueban todos los sitios; con más, unos cuantos al azar)
        val pocas = n <= 400; val t2 = if (pocas) FloatArray(n * n) { paso(ps[it / n], ps[it % n], p).toFloat() } else null; val mira = if (pocas) n else MIRA
        fun cuesta(a: Int, b: Int): Double = t2?.get(a * n + b)?.toDouble() ?: paso(ps[a], ps[b], p)
        fun ola(i: Int, en: Int): Double = ps[i].e?.let { abs(it - 0.5 - 0.22 * sin(fase + en * 2 * Math.PI / 14)) * 0.5 } ?: 0.0
        val quedan = IntArray(n) { it }; var k = n; fun coge(j: Int): Int { val x = quedan[j]; quedan[j] = quedan[--k]; return x }
        val o = IntArray(n); o[0] = coge(primera.coerceIn(0, n - 1))
        for (q in 1 until n) {
            var bj = 0; var bc = Double.MAX_VALUE; val prueba = minOf(k, mira)
            for (t in 0 until prueba) {
                val j = if (k <= mira) t else azar.nextInt(k); val x = quedan[j]
                val c = cuesta(o[q - 1], x) + ola(x, q) + (if (q > 1 && ps[x].de(ps[o[q - 2]])) 1.0 else 0.0) + azar.nextDouble() * 0.2
                if (c < bc) { bc = c; bj = j }
            }
            o[q] = coge(bj)
        }
        // lo que cuesta un sitio con lo que tiene al lado (la primera no se mueve)
        fun une(a: Int, b: Int): Double = if (a < 0 || b < 0) 0.0 else cuesta(a, b)
        fun salta(a: Int, b: Int): Double = if (a < 0 || b < 0 || !ps[a].de(ps[b])) 0.0 else 1.0
        fun en(i: Int) = if (i in 0 until n) o[i] else -1
        fun mal(i: Int) = une(en(i - 1), o[i]) + une(o[i], en(i + 1)) + ola(o[i], i)
        repeat(if (pocas) 8 else 3) {
            val peores = (1 until n).map { it to mal(it) }.sortedByDescending { it.second }.take(if (pocas) n else n / 3 + 1).map { o[it.first] }
            val donde = IntArray(n); for (i in 0 until n) donde[o[i]] = i
            for (x in peores) {
                val i = donde[x]; if (i == 0) continue
                val a = en(i - 1); val c = en(i + 1); val quita = une(a, x) + une(x, c) + ola(x, i) + salta(en(i - 2), x) + salta(x, en(i + 2)) - une(a, c)
                var bj = -1; var bd = 1e-6
                for (t in 0 until minOf(n, mira)) {
                    // (entre la que está en j y la siguiente)
                    val j = if (n <= mira) t else azar.nextInt(n); if (j == i || j == i - 1) continue
                    val l = o[j]; val r = en(j + 1); val sitio = if (j < i) j + 1 else j
                    val d = quita - (une(l, x) + une(x, r) + ola(x, sitio) + salta(en(j - 1), x) + salta(x, en(j + 2)) - une(l, r))
                    if (d > bd) { bd = d; bj = j }
                }
                if (bj < 0) continue
                if (bj < i) { System.arraycopy(o, bj + 1, o, bj + 2, i - bj - 1); o[bj + 1] = x; for (q in bj + 1..i) donde[o[q]] = q }
                else { System.arraycopy(o, i + 1, o, i, bj - i); o[bj] = x; for (q in i..bj) donde[o[q]] = q }
            }
        }
        return o.toList()
    }
    private const val MIRA = 64
}
