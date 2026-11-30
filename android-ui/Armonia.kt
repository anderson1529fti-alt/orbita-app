package __PACKAGE__

import kotlin.math.abs
import kotlin.random.Random

/**
 * 6.2 · Fase 5, tanda 2 · El orden de una mezcla, como lo haría un DJ. La energía sigue la forma que toca (el arco de
 * siempre: sube y al final baja un poco; o solo baja, o solo sube) y, además, cada canción con la siguiente casa de tono
 * (rueda de Camelot) y de ritmo (para que el paso pueda ser de DJ y, con «Mezclas largas», largo). Tampoco van dos del
 * mismo artista seguidas. Sin nada de Android: se prueba en el ordenador (pruebas/mezcla).
 */
object Armonia {
    /** Una canción para ordenar: su energía (0…1, null si no se sabe), su tempo (0 = no se sabe), su tonalidad (-1 = no
     *  se sabe) y su artista. */
    class Pieza(val id: String, val e: Double?, val bpm: Double, val key: Int, val artist: String)

    /** Lo que pesa cada cosa. ritmo sube con «Mezclas largas» (cuadrar el ritmo importa más). */
    class Pesos(val forma: Double = 1.2, val tono: Double = 1.5, val ritmo: Double = 0.8, val artista: Double = 2.0, val salto: Double = 0.6)

    /** 0 si el ritmo encaja para una mezcla de DJ (la mitad o el doble también vale, como en Mezcla.plan), 1 si no. */
    fun ritmo(x: Double, y: Double): Double {
        if (x <= 0 || y <= 0) return 0.4
        var r = x / y; if (r > 1.6) r /= 2 else if (r < 0.625) r *= 2
        val d = abs(r - 1)
        return if (d <= 0.04) 0.0 else if (d <= 0.08) 0.25 else if (d <= 0.105) 0.45 else 1.0
    }

    /** Lo que cuesta pasar de a a b (0 = perfecto). */
    fun paso(a: Pieza, b: Pieza, tono: (Int, Int) -> Double, p: Pesos): Double {
        var c = p.tono * (1 - tono(a.key, b.key)) + p.ritmo * ritmo(a.bpm, b.bpm)
        if (a.artist.isNotEmpty() && a.artist == b.artist) c += p.artista
        if (a.e != null && b.e != null) c += p.salto * abs(a.e - b.e)
        return c
    }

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
    fun ordenar(ps: List<Pieza>, forma: String, seed: Long, tono: (Int, Int) -> Double, p: Pesos = Pesos()): List<String> {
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
            // sin saber la energía de casi ninguna: solo el tono, el ritmo y los artistas
            val l = ps.indices.toMutableList(); l.shuffle(rnd); start = l.toIntArray(); tgt = null
        }
        // («baja» y «sube» son lo que se ha pedido —algo tranquilo, algo con marcha—: ahí la forma manda más)
        val fw = if (forma == "arco") p.forma else p.forma * 1.8
        val T = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 0.0 else paso(ps[i], ps[j], tono, p) } }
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
}
