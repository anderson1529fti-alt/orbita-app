package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 9.0 beta 6 · «Dibuja tu noche»: con el dedo se traza cómo tiene que ir la música, de lo más tranquilo a lo más movido, y Nova rellena la
 * curva con tus canciones: cada una va a la altura que toca en su rato y, además, casa con la de antes ([Mezcla.casan]). La altura no es la
 * fuerza a secas, sino su sitio entre las tuyas ([niveles]): arriba del todo está lo más movido que tienes, sea lo que sea.
 * Sin nada de Android: se prueba en el ordenador (pruebas/noche).
 */
internal object Senda {
    /** La curva son estas alturas, de 0 (abajo) a 1 (arriba), repartidas por igual de principio a fin. */
    const val PUNTOS = 48

    // ---------------------------------------------------------------- la curva
    /** Lo alta que va en [x] (de 0, el principio, a 1, el final). */
    fun altura(c: FloatArray, x: Double): Double { val p = x.coerceIn(0.0, 1.0) * (c.size - 1); val i = min(p.toInt(), c.size - 2); val k = p - i; return c[i] * (1 - k) + c[i + 1] * k }
    /** La altura media entre dos momentos. */
    fun media(c: FloatArray, a: Double, b: Double): Double {
        val x = a.coerceIn(0.0, 1.0); val y = b.coerceIn(0.0, 1.0); if (y - x < 1e-6) return altura(c, x)
        val n = max(2, ceil((y - x) * (c.size - 1) * 2).toInt()); var s = 0.0; for (i in 0 until n) s += altura(c, x + (y - x) * (i + .5) / n); return s / n
    }
    /**
     * Un trazo del dedo encima de la curva [antes]. Por donde pasa, la curva es la del dedo, sin huecos aunque vaya deprisa; y lo de al lado, que aún no ha
     * tocado, se dobla hasta juntarse con él, como una goma: un tirón hacia abajo en un solo sitio hunde la curva ahí, y nunca hay un escalón. Más lejos
     * no se mueve nada, ni lo de antes de [desde] (de 0 a 1), que ya ha sonado.
     */
    class Pincel(private val antes: FloatArray, desde: Float = 0f) {
        private val n = antes.size - 1; private val libre = if (desde <= 0f) 0 else ceil(desde * n - 1e-4f).toInt(); private val c = antes.copyOf()
        /** Lo que ha tocado, de un punto a otro (un trazo no deja huecos). */
        private var a = Int.MAX_VALUE; private var b = -1
        val toca: Boolean get() = b >= 0
        /** El dedo va de un punto a otro (de 0 a 1; la y, hacia arriba). */
        fun pasa(x0: Float, y0: Float, x1: Float, y1: Float): FloatArray {
            val p = x0.coerceIn(0f, 1f) * n; val q = x1.coerceIn(0f, 1f) * n
            for (i in max(libre, min(p, q).roundToInt())..max(p, q).roundToInt()) { val k = if (abs(q - p) < 1e-4f) 1f else ((i - p) / (q - p)).coerceIn(0f, 1f); c[i] = (y0 + (y1 - y0) * k).coerceIn(0f, 1f); a = min(a, i); b = max(b, i) }
            if (!toca) return antes
            val da = c[a] - antes[a]; val ra = min(GOMA, a - libre + 1); for (i in max(libre, a - GOMA) until a) c[i] = (antes[i] + da * (1 - rampa((a - i) / ra.toDouble())).toFloat()).coerceIn(0f, 1f)
            val db = c[b] - antes[b]; for (i in b + 1..min(n, b + GOMA)) c[i] = (antes[i] + db * (1 - rampa((i - b) / GOMA.toDouble())).toFloat()).coerceIn(0f, 1f)
            return c.copyOf()
        }
        /** Se levanta el dedo: lo suyo, sin el temblor; lo que no ha tocado, igual que estaba. */
        fun acaba(): FloatArray { if (!toca) return antes; val l = suave(c, libre / n.toDouble()); return FloatArray(n + 1) { i -> val lejos = max(a - i, i - b); c[i] + (l[i] - c[i]) * (1 - rampa(lejos / GOMA.toDouble())).toFloat() } }
    }
    /** Hasta cuántos puntos a cada lado del dedo se dobla la curva. */
    private const val GOMA = 6
    /** Lo dibujado, sin el temblor del dedo. (Lo de antes de [desde], que ya ha sonado, no se toca.) */
    fun suave(c: FloatArray, desde: Double = 0.0): FloatArray {
        var x = c; val a = ceil(desde * (c.size - 1)).toInt(); repeat(4) { val o = x; x = FloatArray(o.size) { i -> if (i < a) o[i] else (o[max(0, i - 1)] + 2 * o[i] + o[min(o.size - 1, i + 1)]) / 4 } }
        return x
    }
    /** Cambia lo que dura cuando ya ha sonado un trozo, que era [era] partes de la curva y ahora son [es]: ese trozo se queda como estaba, y lo que faltaba ocupa todo lo que queda. */
    fun estira(c: FloatArray, era: Double, es: Double): FloatArray = if (abs(era - es) < 1e-6) c.copyOf() else FloatArray(c.size) { i ->
        val x = i / (c.size - 1.0); altura(c, if (x < es) x / es * era else if (es >= 1) 1.0 else era + (x - es) / (1 - es) * (1 - era)).toFloat()
    }
    /** Más arriba ([cuanto] > 0) o más abajo desde [x]: «más movida», «más tranquila». */
    fun inclina(c: FloatArray, cuanto: Double, x: Double): FloatArray = FloatArray(c.size) { i -> val q = i / (c.size - 1.0); if (x > 0 && q <= x) c[i] else (c[i] + cuanto * (if (x <= 0) 1.0 else rampa((q - x) / .16))).coerceIn(0.0, 1.0).toFloat() }
    /** La curva [nueva] de [x] en adelante: lo de antes, que ya ha sonado, no se toca, y se juntan sin escalón. */
    fun desde(c: FloatArray, nueva: FloatArray, x: Double): FloatArray = if (x <= 0) nueva.copyOf() else FloatArray(c.size) { i -> val q = i / (c.size - 1.0); c[i] + (nueva[i] - c[i]) * rampa((q - x) / .16).toFloat() }

    /** Una curva ya hecha, para empezar por ella o quedársela. */
    class Forma(val id: String, val nombre: String, val curva: FloatArray)
    /** De 0 a 1 sin esquinas. */
    private fun rampa(x: Double): Double { val k = x.coerceIn(0.0, 1.0); return .5 - .5 * cos(PI * k) }
    private fun forma(id: String, nombre: String, y: (Double) -> Double) = Forma(id, nombre, FloatArray(PUNTOS) { y(it / (PUNTOS - 1.0)).coerceIn(0.0, 1.0).toFloat() })
    val FORMAS = listOf(
        forma("sube", "Subida") { .12 + .83 * rampa(it) },
        forma("monte", "Montaña") { if (it < .62) .2 + .76 * rampa(it / .62) else .96 - .7 * rampa((it - .62) / .38) },
        forma("dos", "Picos") { if (it < .33) .2 + .7 * rampa(it / .33) else if (it < .55) .9 - .45 * rampa((it - .33) / .22) else if (it < .82) .45 + .52 * rampa((it - .55) / .27) else .97 - .5 * rampa((it - .82) / .18) },
        forma("ola", "Olas") { .56 - .28 * cos(it * PI * 7) },
        forma("baja", "Bajada") { .78 - .72 * rampa(it) },
    )

    // ---------------------------------------------------------------- las canciones
    /** Una canción para la curva: lo que se mira de ella para ver si casa ([Armonia.Pieza], con lo que apetece ahora) y lo que dura. */
    class Cancion(val p: Armonia.Pieza, dur: Double) { val id: String get() = p.id; val dur = if (dur > 20) dur else 200.0 }
    /** Una ya puesta: de qué segundo a cuál suena, la altura que pide la curva en su rato y la que tiene. */
    class Puesta(val id: String, val a: Double, val b: Double, val quiere: Double, val tiene: Double)

    /** Lo tranquila (0) o movida (1) que es cada una al lado de las demás. La que aún no se ha escuchado, en medio. */
    fun niveles(l: List<Cancion>): DoubleArray {
        val s = l.mapNotNull { it.p.e }.sorted(); val n = s.size; if (n == 0) return DoubleArray(l.size) { .5 }
        fun corte(q: Double): Double { val p = q * (n - 1); val i = p.toInt(); return if (i >= n - 1) s[n - 1] else s[i] + (s[i + 1] - s[i]) * (p - i) }
        fun antesDe(e: Double): Int { var a = 0; var b = n; while (a < b) { val m = (a + b) / 2; if (s[m] < e) a = m + 1 else b = m }; return a }
        // (sin contar las cinco de cada cien más raras de cada punta; y si casi no se diferencian, sin exagerarlo)
        val lo = corte(.05); val hi = corte(.95); val medio = (lo + hi) / 2; val ancho = max(hi - lo, POCO); val vale = min(1.0, (hi - lo) / POCO)
        return DoubleArray(l.size) { i ->
            val e = l[i].p.e ?: return@DoubleArray .5; val a = antesDe(e); val b = antesDe(e + 1e-9) - 1
            // (sobre todo, cuánta fuerza tiene; y un poco, su puesto: las que están amontonadas se separan)
            val puesto = if (n < 2) .5 else (a + b) / 2.0 / (n - 1); .7 * (.5 + (e - medio) / ancho).coerceIn(0.0, 1.0) + .3 * (.5 + (puesto - .5) * vale)
        }
    }
    private const val POCO = .16
    /** Los segundos que da de sí esa música. */
    fun cabe(l: List<Cancion>): Double = l.sumOf { it.dur }
    /** Lo que va a durar de verdad: [seg], o hasta donde dé la música que queda detrás de lo que ya ha sonado. */
    fun largo(todas: List<Cancion>, hechas: List<Puesta>, seg: Double): Double { val ya = hechas.mapTo(HashSet()) { it.id }; return min(seg, (hechas.lastOrNull()?.b ?: 0.0) + todas.sumOf { if (it.id in ya) 0.0 else it.dur }) }

    // ---------------------------------------------------------------- rellenar
    // Lo que pesa cada cosa en lo que cuesta poner una canción: que vaya a la altura dibujada, que case con la de antes, que apetezca, que no se
    // repita quien canta y que ya se sepa cómo suena. Y lo que se gana por dejar la que ya estaba, si la curva no ha cambiado ahí
    private const val ALTURA = 3.2; private const val LEJOS = 3.5; private const val CASA = 1.3; private const val GUSTO = .5; private const val REPITE = 3.0; private const val SINOIR = .6; private const val QUEDA = 1.6
    private const val HILOS = 8; private const val CERCA = 140
    private fun desvio(e: Double) = ALTURA * e + LEJOS * max(0.0, e - .14)

    /**
     * [seg] segundos de música que siguen la [curva], sin repetir ninguna. Con [antes] (lo que había), donde la curva no ha cambiado se quedan las
     * mismas. [hechas]: las que ya han sonado y la que suena, que no se tocan: se sigue desde ahí. [fuera]: esas no, mientras haya otras. Si no hay
     * música para tanto, la curva entera cabe en la que haya.
     */
    fun rellena(todas: List<Cancion>, curva: FloatArray, seg: Double, azar: Random, fuera: Set<String> = emptySet(), antes: List<Puesta> = emptyList(), hechas: List<Puesta> = emptyList()): List<Puesta> {
        if (todas.isEmpty() || seg <= 0) return emptyList()
        val sitio = HashMap<String, Int>(); todas.forEachIndexed { i, x -> sitio[x.id] = i }; val sonadas = hechas.filter { it.id in sitio }; val ya = IntArray(sonadas.size) { sitio[sonadas[it].id]!! }; val t0 = hechas.lastOrNull()?.b ?: 0.0
        val nivel = niveles(todas); val quedan = todas.indices.filter { it !in ya }; val libres = quedan.filter { todas[it].id !in fuera }; val van = if (libres.sumOf { todas[it].dur } > (seg - t0) * 1.1) libres else quedan
        val dura = largo(todas, hechas, seg); val suerte = DoubleArray(todas.size) { azar.nextDouble() * .3 }
        val ps = escoge(van, nivel, todas, suerte).sortedBy { nivel[it] }.toIntArray(); val alturas = DoubleArray(ps.size) { nivel[ps[it]] }; val estaba = antes.associateBy { it.id }
        class Hilo(val va: IntArray, val t: Double, val cuesta: Double) { val media: Double get() = cuesta / max(1.0, t - t0) }
        fun una(h: Hilo, i: Int): Double {
            val x = todas[i]; val q = media(curva, h.t / dura, (h.t + x.dur) / dura); var c = desvio(abs(nivel[i] - q)) + GUSTO * (1 - x.p.gusto) + suerte[i] + (if (x.p.e == null) SINOIR else 0.0)
            val u = h.va.lastOrNull(); if (u != null) c += CASA * (1 - Mezcla.casan(todas[u].p.p, x.p.p)); for (k in 1..2) { val j = h.va.size - k; if (j >= 0 && x.p.de(todas[h.va[j]].p)) { c += REPITE; break } }
            val y = estaba[x.id]; if (y != null && min(y.b, h.t + x.dur) - max(y.a, h.t) > x.dur / 2) c -= QUEDA * max(0.0, 1 - abs(y.quiere - q) / .15)
            return c * x.dur
        }
        var hilos = listOf(Hilo(ya, t0, 0.0)); var mejor: Hilo? = null; val usada = BooleanArray(todas.size)
        while (hilos.isNotEmpty()) {
            val nuevos = ArrayList<Hilo>()
            for (h in hilos) {
                for (i in h.va) usada[i] = true
                // las que quedan a su altura (de miles, las más cercanas), y solo si acaban más o menos cuando toca
                val q = media(curva, h.t / dura, (h.t + 210) / dura); var a = alturas.binarySearch(q).let { if (it < 0) -it - 1 else it } - 1; var b = a + 1; var n = 0; val m = java.util.PriorityQueue<Pair<Double, Int>>(HILOS + 1, compareByDescending { it.first })
                while (n < CERCA && (a >= 0 || b < ps.size)) {
                    val i = if (b >= ps.size || a >= 0 && q - alturas[a] <= alturas[b] - q) ps[a--] else ps[b++]; if (usada[i] || h.t + todas[i].dur / 2 > dura) continue
                    n++; val c = una(h, i); if (m.size < HILOS) m.add(c to i) else if (c < m.peek()!!.first) { m.poll(); m.add(c to i) }
                }
                for (i in h.va) usada[i] = false
                if (m.isEmpty()) { if (h.va.size > ya.size && (mejor == null || h.media < mejor!!.media)) mejor = h } else for ((c, i) in m) nuevos.add(Hilo(h.va + i, h.t + todas[i].dur, h.cuesta + c))
            }
            hilos = nuevos.sortedBy { it.media }.take(HILOS)
        }
        return sonadas + puestas(mejor?.va?.drop(ya.size) ?: return sonadas, todas, nivel, curva, dura, t0)
    }
    /** De miles, unas cuantas de cada altura: las que más apetecen y otras al azar. */
    private fun escoge(van: List<Int>, nivel: DoubleArray, todas: List<Cancion>, suerte: DoubleArray): List<Int> {
        if (van.size <= 1500) return van
        return van.groupBy { (nivel[it] * 24).toInt() }.values.flatMap { g -> val m = g.sortedByDescending { todas[it].p.gusto }; m.take(50) + m.drop(50).sortedBy { suerte[it] }.take(20) }
    }
    private fun puestas(va: List<Int>, todas: List<Cancion>, nivel: DoubleArray, curva: FloatArray, dura: Double, desde: Double = 0.0): List<Puesta> { var t = desde; return va.map { i -> val a = t; t += todas[i].dur; Puesta(todas[i].id, a, t, media(curva, a / dura, t / dura), nivel[i]) } }

    /** Otra en el sitio [i], que vaya bien entre las dos de al lado; las demás se quedan. [fuera]: las que ya se han probado ahí. */
    fun cambia(todas: List<Cancion>, puestas: List<Puesta>, curva: FloatArray, seg: Double, i: Int, fuera: Set<String>): List<Puesta> {
        val y = puestas.getOrNull(i) ?: return puestas; val nivel = niveles(todas); val por = HashMap<String, Int>(); todas.forEachIndexed { k, x -> por[x.id] = k }; val va = puestas.mapNotNull { por[it.id] }; if (va.size != puestas.size) return puestas
        val dura = min(seg, max(cabe(todas), 1.0)); val estan = va.toSet(); val a = va.getOrNull(i - 1); val b = va.getOrNull(i + 1)
        fun cuesta(k: Int): Double {
            val x = todas[k]; var c = desvio(abs(nivel[k] - media(curva, y.a / dura, (y.a + x.dur) / dura))) + GUSTO * (1 - x.p.gusto) + (if (x.p.e == null) SINOIR else 0.0)
            if (a != null) c += CASA * (1 - Mezcla.casan(todas[a].p.p, x.p.p)); if (b != null) c += CASA * (1 - Mezcla.casan(x.p.p, todas[b].p.p))
            for (d in intArrayOf(-2, -1, 1, 2)) { val z = va.getOrNull(i + d); if (z != null && x.p.de(todas[z].p)) { c += REPITE; break } }
            return c
        }
        val otra = todas.indices.filter { it !in estan && todas[it].id !in fuera }.minByOrNull { cuesta(it) } ?: return puestas
        return puestas(va.toMutableList().also { it[i] = otra }, todas, nivel, curva, dura)
    }

    // ---------------------------------------------------------------- mientras suena
    /**
     * Lo que lleva sonando la noche: las que ya han pasado y la de ahora (la última), con los segundos en que han sonado de verdad. Da igual que te
     * saltes una, la repitas, la adelantes o la pauses: la noche solo corre mientras suena algo.
     */
    class Marcha(antes: List<Puesta> = emptyList(), van: Double = 0.0) {
        var hechas: List<Puesta> = antes; private set
        /** Los segundos que lleva. */
        var van = van; private set
        private var en = -1.0   // (por dónde iba la canción la última vez que se miró)
        private fun acaba(u: Puesta, b: Double) = hechas.dropLast(1) + Puesta(u.id, u.a, b, u.quiere, u.tiene)
        /** Empieza a sonar [p]. (Si es la de ahora otra vez, sigue siendo ella.) */
        fun pasa(p: Puesta) { val u = hechas.lastOrNull(); val z = van + p.b - p.a; en = 0.0; hechas = if (u != null && u.id == p.id) acaba(u, z) else (if (u == null) hechas else acaba(u, van)) + Puesta(p.id, van, z, p.quiere, p.tiene) }
        /** Han pasado [dt] segundos sonando sin que nadie mirara por dónde iba (el móvil, dormido): la de ahora avanza, como mucho hasta su final. */
        fun corre(dt: Double) { val u = hechas.lastOrNull() ?: return; van = min(van + max(0.0, dt), max(van, u.b)) }
        /** Han pasado [dt] segundos, y la de ahora va por el [pos] de sus [dur]. */
        fun suena(dt: Double, pos: Double, dur: Double) {
            // (lo que ha avanzado, si cuadra con el reloj; si no, es que la has movido tú)
            val u = hechas.lastOrNull() ?: return; val x = pos - en; van += if (en >= 0 && x >= 0 && x <= dt + 1.5) x else min(dt, 2.0); en = pos; hechas = acaba(u, van + max(0.0, dur - pos))
        }
    }
    /** La noche como queda: lo que ha sonado y, detrás, las que [faltan], cada una en su rato de ahora. */
    fun siguen(todas: List<Cancion>, hechas: List<Puesta>, faltan: List<Cancion>, curva: FloatArray, seg: Double): List<Puesta> {
        val nivel = niveles(todas); val sitio = HashMap<String, Int>(); todas.forEachIndexed { i, x -> sitio[x.id] = i }; var t = hechas.lastOrNull()?.b ?: 0.0
        return hechas + faltan.map { x -> val a = t; t += x.dur; Puesta(x.id, a, t, media(curva, a / seg, t / seg), sitio[x.id]?.let { nivel[it] } ?: .5) }
    }
    /** Se ha quedado corta (y hay música para alargarla: [quedan] segundos) o larga: hay que rellenar otra vez lo que falta. */
    fun cojea(l: List<Puesta>, seg: Double, quedan: Double): Boolean { val z = l.lastOrNull()?.b ?: return false; return z < seg - 300 && quedan > 100 || z > seg + 260 }

    /** Las que se ven en la curva, hasta [n], repartidas y sin montarse. [hay]: tiene portada. */
    fun lucen(l: List<Puesta>, n: Int, hay: (String) -> Boolean): List<Int> {
        val fin = l.lastOrNull()?.b ?: return emptyList(); val van = ArrayList<Int>(); fun centro(i: Int) = (l[i].a + l[i].b) / 2 / fin
        for (k in 0 until n) { val c = (k + .5) / n; l.indices.filter { abs(centro(it) - c) <= .5 / n && hay(l[it].id) && (van.isEmpty() || centro(it) - centro(van.last()) > .7 / n) }.minByOrNull { abs(centro(it) - c) }?.let { van.add(it) } }
        return van
    }

    // ---------------------------------------------------------------- para dibujarla
    /** La curva en [n] puntos, redonda: en los picos se queda plana y en los escalones no se pasa de largo. */
    fun fina(c: FloatArray, n: Int): FloatArray {
        val q = c.size; val d = FloatArray(q - 1) { c[it + 1] - c[it] }
        val m = FloatArray(q) { i -> if (i == 0) d[0] else if (i == q - 1) d[q - 2] else if (d[i - 1] * d[i] <= 0f) 0f else { val tope = 3 * min(abs(d[i - 1]), abs(d[i])); ((d[i - 1] + d[i]) / 2).coerceIn(-tope, tope) } }
        return FloatArray(n) { j ->
            val p = j * (q - 1f) / (n - 1); val i = min(p.toInt(), q - 2); val k = p - i; val k2 = k * k; val k3 = k2 * k
            ((2 * k3 - 3 * k2 + 1) * c[i] + (k3 - 2 * k2 + k) * m[i] + (3 * k2 - 2 * k3) * c[i + 1] + (k3 - k2) * m[i + 1]).coerceIn(0f, 1f)
        }
    }
    // (tranquila, azul; subiendo, violeta y rosa; a tope, naranja)
    private val TINTAS = listOf(0f to 0x4A86FF, .38f to 0x8B62FF, .72f to 0xFF5C9E, 1f to 0xFF9B45)
    /** El color de una altura (0xRRGGBB). */
    fun tinta(y: Float): Int {
        val v = y.coerceIn(0f, 1f); val i = (1 until TINTAS.size).first { v <= TINTAS[it].first }; val (a, p) = TINTAS[i - 1]; val (b, z) = TINTAS[i]; val k = (v - a) / (b - a)
        var r = 0; for (s in intArrayOf(16, 8, 0)) { val x = (p shr s) and 255; val w = (z shr s) and 255; r = r or ((x + (w - x) * k).roundToInt() shl s) }; return r
    }
    /** Qué canción cae en [x], de 0 a 1 (−1: ninguna). */
    fun cual(l: List<Puesta>, x: Double): Int { val fin = l.lastOrNull()?.b ?: return -1; val t = x * fin; val i = l.indexOfFirst { t < it.b }; return if (i < 0) l.size - 1 else i }

    // ---------------------------------------------------------------- lo que dice Nova
    /**
     * En qué canciones se dice por dónde va la noche: que empieza a subir («sube»), que ya está en lo más alto («cima»), que toca bajar («baja») y
     * que es la última («fin»). Solo las subidas y bajadas de verdad, y sin ponerse pesada.
     */
    fun dichos(l: List<Puesta>): List<Pair<Int, String>> {
        if (l.size < 2) return emptyList(); val fin = l.size - 1; if (l.size < 6) return listOf(fin to "fin")
        val h = l.map { it.quiere }; val picos = ArrayList<Int>(); var lo = 0; var hi = 0; var va = 0
        for (i in h.indices) {
            if (va >= 0 && h[i] > h[hi]) hi = i; if (va <= 0 && h[i] < h[lo]) lo = i
            if (va >= 0 && h[i] < h[hi] - DESNIVEL) { picos.add(hi); va = -1; lo = i } else if (va <= 0 && h[i] > h[lo] + DESNIVEL) { picos.add(lo); va = 1; hi = i }
        }
        if (va != 0) picos.add(if (va > 0) hi else lo)
        val todo = ArrayList<Pair<Int, String>>(); val alto = h.max()
        for (k in 1 until picos.size) { val a = picos[k - 1]; val b = picos[k]; val sube = h[b] > h[a]; (a + 1..b).firstOrNull { if (sube) h[it] >= h[a] + .12 else h[it] <= h[a] - .12 }?.let { todo.add(it to if (sube) "sube" else "baja") } }
        picos.firstOrNull { h[it] >= alto - .04 }?.takeIf { alto >= .7 }?.let { p -> todo.add((0..p).first { h[it] >= h[p] - .05 } to "cima") }
        val van = ArrayList<Pair<Int, String>>()
        for (x in todo.sortedBy { it.first }) {
            if (l[x.first].a < 600 || l[fin].a - l[x.first].a < 600) continue
            val y = van.lastOrNull(); if (y != null && l[x.first].a - l[y.first].a < 900) { if (x.second != "cima") continue; van.removeAt(van.size - 1) }; van.add(x)
        }
        return van + (fin to "fin")
    }
    private const val DESNIVEL = .3

    // ---------------------------------------------------------------- cuánto dura, y por dónde se empieza
    /** Lo que puede durar, si hay música para [cabe] segundos: de una a seis horas, o hasta donde dé. */
    fun duraciones(cabe: Double): List<Double> {
        if (cabe <= 0) return emptyList(); val l = listOf(1, 2, 3, 4, 6).map { it * 3600.0 }.filter { it <= cabe }
        return if (l.isEmpty()) listOf(cabe) else if (l.size == 5 || cabe < l.last() * 1.08) l else l + cabe
    }
    /** La que viene puesta a la hora [h]: su forma y lo que dura. */
    fun deSerie(h: Int): Pair<String, Double> = when (h) { in 6..12 -> "sube" to 7200.0; in 13..16 -> "ola" to 7200.0; in 17..19 -> "sube" to 7200.0; in 20..23 -> "monte" to 10800.0; else -> "baja" to 3600.0 }
    /** Para guardarla, y de vuelta (null si eso no es una curva). */
    fun escribe(c: FloatArray): String = c.joinToString(",") { (it * 100).roundToInt().toString() }
    fun lee(s: String): FloatArray? { val l = s.split(',').map { it.trim().toIntOrNull() ?: return null }; return if (l.size == PUNTOS) FloatArray(PUNTOS) { l[it].coerceIn(0, 100) / 100f } else null }

    // ---------------------------------------------------------------- a qué hora
    /** Una hora en la curva: por dónde cae, de 0 a 1, y lo que pone. */
    class Hora(val x: Float, val dice: String)
    /** Las horas de debajo de la curva: cada cuarto, cada media, cada hora… lo que haga falta para que no pasen de cuatro. Las que caen en las puntas no caben. */
    fun horas(desde: Long, seg: Double, tz: TimeZone): List<Hora> {
        val todas = ArrayList<Pair<Int, Hora>>(); val c = Calendar.getInstance(tz); val CUARTO = 900_000L; c.timeInMillis = desde; c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        var t = c.timeInMillis + (15 - c.get(Calendar.MINUTE) % 15) * 60_000L   // (de cuarto en cuarto, y mirando el reloj cada vez: hay noches en que se adelanta o se atrasa)
        while (t < desde + seg * 1000) { val x = ((t - desde) / (seg * 1000)).toFloat(); if (x in .1f..  .9f) { c.timeInMillis = t; val h = c.get(Calendar.HOUR_OF_DAY); val m = c.get(Calendar.MINUTE); todas.add(h * 60 + m to Hora(x, "$h:${if (m < 10) "0" else ""}$m")) }; t += CUARTO }
        for (paso in intArrayOf(15, 30, 60, 120, 180, 240, 360)) { val l = todas.filter { it.first % paso == 0 }; if (l.size <= 4) return l.map { it.second } }
        return emptyList()
    }
    /** Cómo se llama ese rato: «Dibuja tu noche», «tu tarde»… */
    fun rato(h: Int): String = if (h in 6..12) "mañana" else if (h in 13..19) "tarde" else "noche"
}
