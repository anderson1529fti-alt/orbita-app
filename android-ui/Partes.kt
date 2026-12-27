package __PACKAGE__

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * 9.0 beta 3 · Las partes de una canción que repites o te saltas: sale de cuando mueves la barra. Volver atrás un trozo es que lo quieres
 * oír otra vez; adelantar, que ese no. Se guarda en casillas de cinco segundos, sin límite de veces.
 */
class Partes {
    /** Un salto de la barra: de [de] a [a] (segundos). */
    class Salto(val de: Double, val a: Double, val ts: Long)

    /** Cuántas veces se ha repetido y cuántas saltado cada casilla. */
    private var rep = IntArray(0); private var sal = IntArray(0)
    var ts = 0L; private set
    /** Dónde empiezan y acaban de verdad los trozos repetidos y los saltados (para no quedarse en las casillas): los últimos. */
    private val trozos = ArrayList<DoubleArray>(); private val saltos = ArrayList<DoubleArray>()
    val vacia: Boolean @Synchronized get() = trozos.isEmpty() && saltos.isEmpty()

    /** Apunta un salto (ya junto, [junta]). */
    @Synchronized fun apunta(s: Salto) {
        val x = min(s.de, s.a); val y = max(s.de, s.a); val d = y - x; if (d < 4) return
        if (s.a < s.de) { if (d > LARGO) return; rep = suma(rep, x, y); trozos.add(doubleArrayOf(x, y)); if (trozos.size > 24) trozos.removeAt(0) }
        else { sal = suma(sal, x, y); saltos.add(doubleArrayOf(x, y)); if (saltos.size > 24) saltos.removeAt(0) }
        ts = max(ts, s.ts)
    }
    private fun suma(v: IntArray, x: Double, y: Double): IntArray { val a = (x / CASILLA).toInt(); val b = ((y - 0.5) / CASILLA).toInt().coerceIn(a, 4000); val w = if (v.size > b) v else v.copyOf(b + 1); for (i in a..b) w[i]++; return w }

    /** La parte que repites (desde, hasta), o null si aún no se sabe (hacen falta dos veces). */
    @Synchronized fun favorita(dur: Double): Pair<Double, Double>? = trozo(rep, trozos, dur, 2)
    /** La que te saltas siempre (tres veces o más, y más que las que la repites). Lo que tardas en tocar la barra al empezar cuenta como principio. */
    @Synchronized fun saltada(dur: Double): Pair<Double, Double>? = trozo(IntArray(sal.size) { i -> sal[i] - (rep.getOrNull(i) ?: 0) }, saltos, dur, 3)?.let { if (it.first < 8) 0.0 to it.second else it }
    private fun trozo(v: IntArray, de: List<DoubleArray>, dur: Double, minimo: Int): Pair<Double, Double>? {
        val m = v.maxOrNull() ?: 0; if (m < minimo) return null
        val i = v.indexOfFirst { it == m }; var a = i; var b = i; val corte = m * 0.6
        while (a > 0 && v[a - 1] >= corte) a--; while (b < v.size - 1 && v[b + 1] >= corte) b++
        // (los bordes, donde los pones tú: la mediana de los trozos que pisan esas casillas)
        val x = a * CASILLA; val y = (b + 1) * CASILLA; val cerca = de.filter { it[0] < y - 1 && it[1] > x + 1 && abs(it[0] - x) <= 2 * CASILLA && abs(it[1] - y) <= 2 * CASILLA }
        fun med(k: Int, si: Double): Double { val l = cerca.map { it[k] }.sorted(); return if (l.isEmpty()) si else l[(l.size - 1) / 2] }
        val r = max(0.0, med(0, x)) to min(if (dur > 0) dur else 1e9, med(1, y)); return if (r.second - r.first >= 4) r else null
    }

    private fun marcas() = synchronized(this) { rep.sum() + sal.sum() }
    /** ¿Sabe menos que [o] (la de una copia de seguridad)? */
    fun menos(o: Partes): Boolean = marcas() < o.marcas()

    @Synchronized fun guarda(): Map<String, Any?> = linkedMapOf("ts" to ts, "r" to rep.toList(), "s" to sal.toList(), "tr" to trozos.map { t -> t.map { Math.round(it * 10) } }, "ts2" to saltos.map { t -> t.map { Math.round(it * 10) } })

    companion object {
        const val CASILLA = 5.0
        /** Volver más atrás que esto es ponerla otra vez, no repetir una parte. */
        const val LARGO = 90.0
        fun lee(m: Map<String, Any?>): Partes {
            fun v(k: String) = (Json.list(m[k]) ?: emptyList()).let { l -> IntArray(l.size) { i -> Json.l(l[i]).toInt() } }
            fun t(k: String) = (Json.list(m[k]) ?: emptyList()).mapNotNull { x -> Json.list(x)?.takeIf { it.size == 2 }?.let { doubleArrayOf(Json.d(it[0]) / 10, Json.d(it[1]) / 10) } }
            return Partes().also { p -> p.ts = Json.l(m["ts"]); p.rep = v("r"); p.sal = v("s"); p.trozos.addAll(t("tr")); p.saltos.addAll(t("ts2")) }
        }
        /** Arrastrar la barra son muchos saltos seguidos: uno solo, de donde estaba a donde se queda. */
        fun junta(l: List<Salto>): List<Salto> {
            val out = ArrayList<Salto>()
            for (s in l) { val u = out.lastOrNull(); if (u != null && s.ts - u.ts <= 1500 && abs(s.de - u.a) < 3) out[out.size - 1] = Salto(u.de, s.a, s.ts) else out.add(s) }
            return out
        }
    }
}
