package __PACKAGE__

import java.text.Normalizer
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 · Lo que se calcula en el apartado de Karaoke, sin nada de Android (se prueba en el ordenador: pruebas/canta/canta.sh):
 * dónde va cada cosa en el escenario ([Planta]), cómo se reparte la letra gigante ([Renglones]), hasta dónde llega tu voz
 * ([Tesitura]), qué canciones salen y por qué ([Cancionero]), la fiesta por turnos ([Fiesta]) y la letra que se ve en la pared
 * mientras eliges ([Pared]).
 */

/**
 * El escenario, en números (dp), para una pantalla de [W] por [H] (sin la barra de estado ni la de gestos): con un 0, eligiendo
 * canción; con un 1, cantándola. Las alturas se cuentan desde arriba; las de la letra, desde debajo de la cabecera (52).
 *
 * Con el móvil tumbado ([ancha]) el escenario va a la izquierda y la letra, a la derecha; ahí solo se canta, así que no cambia
 * de sitio al empezar.
 */
internal class Planta(val W: Float, val H: Float, val ancha: Boolean = W > H && W >= 560f) {
    /** Lo ancho del escenario, su centro, y dónde empieza la letra (con lo que tiene a lo ancho). */
    val esc = if (ancha) W * .38f else W; val cx = esc / 2; val x0 = if (ancha) esc else 0f; val an = W - x0
    /** Lo que mide de alto el escenario al elegir. */
    val S = if (ancha) H - 52f else (H - 428f).coerceIn(226f, 480f)
    /** El radio de la tarima (el escalón de abajo sobresale un 17 %). */
    val ra1 = if (ancha) min(esc * .405f, H * .36f) else min(W * .42f, H * .24f); val ra0 = if (ancha) ra1 else min(W * .375f, S * .42f)
    val k = ra1 / ra0
    /** El centro de la tarima. */
    val y1 = if (ancha) H - 71f - ra1 * 1.17f * COS else H - 98f - ra1 * COS - 12f; val y0 = if (ancha) y1 else 52f + S - ra0 * 1.17f * COS - 31f
    /** El lado del dibujo de Nova y el radio de su cuerpo. */
    val nn = if (ancha) min((y1 - 52f) * 2.08f, ra1 * 2.55f) else min(S * .84f, W * .98f); val r = nn / 4.7f; val n1 = nn * k; val r1 = r * k
    /** Hasta dónde puede bajar la letra: la coronilla de Nova o, tumbado, los mandos (y los de practicar, si están). */
    val cabeza0 = y0 - 52f - nn * .1967f - r * 1.22f; val cabeza1 = if (ancha) H - 138f else y1 - 52f - n1 * .1967f - r1 * 1.22f
    fun suelo(practica: Boolean): Float = if (ancha && practica) cabeza1 - 66f else cabeza1
    /** Dónde empieza la letra al cantar: con nota, debajo de la cinta de la afinación. */
    fun alto1(nota: Boolean): Float = if (ancha) (if (nota) 60f else 14f) else if (nota) 84f else 26f
    companion object { const val COS = .3907f }
}

/** Un verso repartido en renglones parecidos de largos. */
internal object Renglones {
    private fun cuantos(an: FloatArray, hueco: Float, ancho: Float, a: IntArray? = null): Int {
        var r = 0; var x = 0f
        for (i in an.indices) { val y = if (x == 0f) an[i] else x + hueco + an[i]; if (x > 0f && y > ancho) { r++; x = an[i] } else x = y; a?.set(i, r) }
        return if (an.isEmpty()) 0 else r + 1
    }
    /** En qué renglón va cada palabra ([an]: lo que mide cada una): los justos para que quepa, y que ninguno se quede corto. */
    fun reparte(an: FloatArray, hueco: Float, ancho: Float): IntArray {
        val a = IntArray(an.size); if (an.isEmpty()) return a
        val n = cuantos(an, hueco, ancho); var lo = an.max(); var hi = max(ancho, lo)
        repeat(18) { val m = (lo + hi) / 2; if (cuantos(an, hueco, m) <= n) hi = m else lo = m }
        cuantos(an, hueco, hi, a); return a
    }
    /** La letra más grande (hasta [tope]) con la que cabe en [ancho] y en [renglones] como mucho ([an], [hueco]: con letra de 1). */
    fun talla(an: FloatArray, hueco: Float, ancho: Float, tope: Float, renglones: Int, minimo: Float): Float {
        fun cabe(t: Float) = an.all { it * t <= ancho } && cuantos(an, hueco, ancho / t) <= renglones
        if (an.isEmpty() || cabe(tope)) return tope
        if (!cabe(minimo)) return minimo
        var lo = minimo; var hi = tope
        repeat(16) { val m = (lo + hi) / 2; if (cabe(m)) lo = m else hi = m }
        return lo
    }
    /** La letra más grande (hasta [tope]) con la que cabe en [ancho] por [alto], en los renglones que mejor le vengan. */
    fun mejor(an: FloatArray, hueco: Float, ancho: Float, tope: Float, alto: Float, minimo: Float): Float {
        if (an.isEmpty()) return tope
        var t = minimo
        for (r in 1..7) { val q = min(tope, alto / (LH * r)); if (q <= t) break; t = max(t, talla(an, hueco, ancho, q, r, minimo)) }
        return t
    }
    /** Cuándo acaba de llenarse cada palabra: al empezar la siguiente o, si tarda, al paso de sus [silabas]; la última, en [fin]. */
    fun fines(ini: DoubleArray, silabas: IntArray, fin: Double): DoubleArray = DoubleArray(ini.size) { val a = ini[it]; if (it + 1 < ini.size) min(max(ini[it + 1], a + .05), a + .30 * silabas[it] + .25) else max(a + .2, fin) }
    /** Lo que mide un renglón (con letra de 1). */
    const val LH = 1.16f
}

/** La bola que bota de palabra en palabra. */
internal object Bola {
    private fun tr(t: Double, a: Double, b: Double): Float = ((t - a) / (b - a)).toFloat().coerceIn(0f, 1f)
    /**
     * Dónde va en [t]: con el sitio de cada palabra ([xs], [ys]: el centro de su borde de arriba), cuándo empieza cada una ([ini])
     * y cuándo acaba la última ([fin]). En [o]: x, y, cuánto se aplasta (a lo ancho y a lo alto) y cuánto se ve.
     */
    fun en(t: Double, xs: FloatArray, ys: FloatArray, ini: DoubleArray, fin: Double, o: FloatArray) {
        val n = xs.size; if (n == 0 || ini.size != n) { o[4] = 0f; return }
        var w = -1; for (k in 0 until n) if (t >= ini[k]) w = k
        val x0 = if (w < 0) xs[0] - 40 else xs[w]; val y0 = if (w < 0) ys[0] - 16 else ys[w]; val x1 = if (w + 1 < n) xs[w + 1] else xs[w] + 34; val y1 = if (w + 1 < n) ys[w + 1] else ys[w] - 22
        val a = if (w < 0) ini[0] - ANTES else ini[w]; val b = if (w + 1 < n) ini[w + 1] else fin + .3; val d = max(.01, b - a)
        // el salto a la siguiente: todo el rato si es corta; si es larga (o al bajar de renglón), justo antes, y mientras bota en su sitio
        val baja = w >= 0 && y1 - y0 > 8; val s = if (baja) min(.42 * d, .45) else if (d <= .6) d else .45
        val c = tr(t, b - s, b); val espera = d - s; val alto = 6 + 9 * min(1f, (d / .5).toFloat())
        if (c <= 0f && espera > .02) {
            val botes = max(1, Math.round(espera / .5).toInt()); val u = (tr(t, a, b - s) * botes) % 1f
            o[0] = x0; o[1] = y0 - alto * (if (y0 > ys[0] + 8) .55f else 1f) * 4 * u * (1 - u)
        } else {
            val m = c * c * (3 - 2 * c) * .5f + c * .5f; val sube = alto * (if (y0 > ys[0] + 8 && !baja) .55f else 1f) * (if (baja) 1.5f else 1f)
            o[0] = x0 + (x1 - x0) * m; o[1] = y0 + (y1 - y0) * c * c - sube * 4 * c * (1 - c)
        }
        val k = kotlin.math.exp(-14 * (t - a)).toFloat().coerceIn(0f, 1f); o[2] = 1 + .35f * k; o[3] = 1 - .35f * k
        o[4] = tr(t, ini[0] - ANTES, ini[0] - ANTES / 2) * (1 - tr(t, fin, fin + .25)) * (if (baja && c > 0f) 1 - .75f * kotlin.math.sin(Math.PI * c).toFloat() else 1f)
    }
    private const val ANTES = .4
}

/** De qué nota a qué nota se canta cómodo (en semitonos MIDI: 57 es el La de en medio de una voz grave). */
internal data class Tesitura(val lo: Float, val hi: Float) {
    /** Movida [s] semitonos y puesta en la octava de [voz]. */
    fun en(voz: Tesitura, s: Int): Tesitura { val k = octava(this, voz, s); return Tesitura(lo + s + 12 * k, hi + s + 12 * k) }
    companion object {
        /** De las notas cantadas (una medida cada 20 ms; NaN, si calla). Hacen falta al menos tres segundos de voz. */
        fun de(notas: FloatArray): Tesitura? {
            val v = notas.filter { !it.isNaN() }.sorted(); if (v.size < 150) return null
            return Tesitura(v[(v.size * .1).toInt()], v[min(v.size - 1, (v.size * .9).toInt())])
        }
        private fun falta(c: Tesitura, voz: Tesitura, m: Int): Pair<Float, Float> { val a = max(0f, voz.lo - (c.lo + m)); val b = max(0f, c.hi + m - voz.hi); return a + b to max(a, b) }
        private fun octava(c: Tesitura, voz: Tesitura, s: Int): Int = (-3..3).minWith(compareBy({ falta(c, voz, s + 12 * it).first }, { falta(c, voz, s + 12 * it).second }, { abs(it) }))
        /** Cuántos semitonos mover la canción para que te quede cómoda (0, si ya lo está en tu octava), hasta [tope]. */
        fun cambio(cancion: Tesitura, voz: Tesitura, tope: Int): Int = (-tope..tope).minWith(compareBy(
            { Math.round(falta(cancion, voz, it + 12 * octava(cancion, voz, it)).first * 20) }, { Math.round(falta(cancion, voz, it + 12 * octava(cancion, voz, it)).second * 20) }, { abs(it) }))
        private val NOM = listOf("Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")
        fun nombre(n: Int): String = NOM[((n % 12) + 12) % 12] + (Math.floorDiv(n, 12) - 1)
    }
}

/** Tu voz: cuántos segundos has dado bien cada nota (en semitonos MIDI). Lo de otras veces pesa cada vez un poco menos. */
internal class MiVoz private constructor(private val seg: FloatArray) {
    constructor() : this(FloatArray(N))
    /**
     * Con lo que acabas de cantar: tus notas y las de la canción (cada 20 ms; NaN, si calla), que iba movida [tono] semitonos.
     * Solo cuenta lo que vas a su nota y en tu octava (la que más usas: el micrófono, a veces, oye una por otra).
     */
    fun con(tuyas: FloatArray, suyas: FloatArray, tono: Int): MiVoz {
        val n = min(tuyas.size, suyas.size); val oct = IntArray(21)
        fun lejos(i: Int): Float = tuyas[i] - suyas[i] - tono
        fun vale(i: Int): Boolean { val x = lejos(i); return !x.isNaN() && abs(x - 12 * Math.round(x / 12)) <= 1.2f && Math.round(x / 12) in -10..10 }
        for (i in 0 until n) if (vale(i)) oct[Math.round(lejos(i) / 12) + 10]++
        val mia = oct.indices.maxBy { oct[it] } - 10
        val s = FloatArray(N) { seg[it] * .92f }
        for (i in 0 until n) if (vale(i) && Math.round(lejos(i) / 12) == mia) { val k = Math.round(tuyas[i]) - BAJA; if (k in s.indices) s[k] += .02f }
        return MiVoz(s)
    }
    /** De la más grave a la más aguda que has dado de verdad (medio segundo o más); null, si aún se sabe poco. */
    val tes: Tesitura? get() {
        if (seg.sum() < 8f) return null
        val a = seg.indexOfFirst { it >= .5f }; val b = seg.indexOfLast { it >= .5f }
        return if (a < 0) null else Tesitura((a + BAJA).toFloat(), (b + BAJA).toFloat())
    }
    fun guarda(): List<Double> = seg.map { Math.round(it * 100) / 100.0 }
    companion object {
        private const val N = 60; private const val BAJA = 30
        fun de(x: Any?): MiVoz { val l = x as? List<*>; return MiVoz(FloatArray(N) { ((l?.getOrNull(it) as? Number)?.toFloat() ?: 0f).coerceIn(0f, 9999f) }) }
    }
}

/** Una canción que se puede cantar: lo que se sabe de ella. [nota]: tu mejor nota (-1: sin cantar); [porSegundo]: palabras (-1: no se sabe). */
internal data class Ficha(val id: String, val titulo: String, val artista: String, val veces: Int, val nueva: Boolean, val nota: Int, val letra: Boolean, val porSegundo: Float, val tes: Tesitura?, val gusta: Boolean) {
    val busca: String by lazy(LazyThreadSafetyMode.NONE) { Cancionero.llana("$titulo $artista") }
}

internal object Cancionero {
    private val MARCAS = Regex("\\p{Mn}+")
    fun llana(s: String): String = MARCAS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
    private fun leVa(f: Ficha, voz: Tesitura?): Boolean = voz != null && f.tes != null && Tesitura.cambio(f.tes, voz, 3) == 0
    private fun facil(f: Ficha): Boolean = f.porSegundo in .01f..1.9f

    /** En qué orden salen al escenario y qué se dice de cada una (solo cosas ciertas; si no hay nada que decir, su artista). */
    fun orden(l: List<Ficha>, suena: String, voz: Tesitura?, dia: Int): List<Pair<String, String>> {
        val o = ArrayList<Pair<String, String>>(l.size); val ya = HashSet<String>()
        fun pon(f: Ficha, por: String) { if (ya.add(f.id)) o.add(f.id to por) }
        l.firstOrNull { it.id == suena }?.let { pon(it, "Suena ahora") }
        val retos = l.filter { it.nota in 1..96 && it.id !in ya }.sortedBy { it.id }
        if (retos.isNotEmpty()) { val f = retos[Math.floorMod(dia, retos.size)]; pon(f, "Reto de hoy: supera tu ${f.nota}") }
        val sin = l.filter { it.nota < 0 }
        val grupos = listOf<Pair<List<Ficha>, (Ficha) -> String>>(
            sin.filter { leVa(it, voz) }.sortedByDescending { it.veces } to { _ -> "Va muy bien con tu voz" },
            sin.filter { it.veces >= 8 }.sortedByDescending { it.veces } to { _ -> "La escuchas mucho" },
            l.filter { it.nota >= 0 }.sortedByDescending { it.nota } to { f -> "Tu récord: ${f.nota}" },
            sin.filter { it.gusta }.sortedByDescending { it.veces } to { _ -> "Te gusta y no la has cantado" },
            sin.filter { facil(it) }.sortedBy { it.porSegundo } to { _ -> "Para calentar la voz" },
            sin.filter { it.nueva } to { _ -> "Nueva en tu música" })
        // (una de cada grupo, por turnos)
        val por = IntArray(grupos.size)
        while (true) {
            var alguna = false
            for (g in grupos.indices) { val (q, dice) = grupos[g]; while (por[g] < q.size && q[por[g]].id in ya) por[g]++; if (por[g] < q.size) { val f = q[por[g]++]; pon(f, dice(f)); alguna = true } }
            if (!alguna) break
        }
        for (f in l.sortedWith(compareByDescending<Ficha> { it.letra }.thenByDescending { it.veces })) pon(f, f.artista)
        return o
    }

    /** Los filtros que tienen algo que enseñar. */
    fun filtros(l: List<Ficha>, voz: Tesitura?): List<String> = buildList {
        if (l.any { leVa(it, voz) }) add("voz")
        if (l.any { facil(it) }) add("facil")
        if (l.any { it.nota >= 0 } && l.any { it.nota < 0 }) add("nuevas")
        add("todas")
    }
    /** Las del cancionero: con [busca], las que tengan todas sus palabras (título o artista); si no, las del [filtro]. */
    fun filtra(l: List<Ficha>, filtro: String, busca: String, voz: Tesitura?): List<Ficha> {
        val b = llana(busca).split(' ').filter { it.isNotEmpty() }
        val q = if (b.isNotEmpty()) l.filter { f -> b.all { it in f.busca } } else when (filtro) {
            "voz" -> l.filter { leVa(it, voz) }; "facil" -> l.filter { facil(it) }; "nuevas" -> l.filter { it.nota < 0 }; else -> l }
        return q.sortedBy { it.busca }
    }
    /** Tus tres mejores notas, de más a menos. */
    fun podio(l: List<Ficha>): List<Ficha> = l.filter { it.nota >= 0 }.sortedByDescending { it.nota }.take(3)

    /** Cuántas palabras por segundo se cantan (cuándo empieza cada verso y qué dice). -1 si no se puede saber. */
    fun porSegundo(l: List<Pair<Double, String>>): Float {
        var p = 0; var s = 0.0
        for (i in 0 until l.size - 1) { val n = l[i].second.split(' ').count { it.isNotBlank() }; if (n > 0) { p += n; s += min(max(.2, l[i + 1].first - l[i].first), .8 * n + .6) } }
        return if (p < 6) -1f else (p / s).toFloat()
    }

    /** Lo que se dice al acabar un verso, con su nota (de 0 a 100; -1, si no lo has cantado). */
    fun elogio(n: Int): String = when { n > 93 -> "¡Clavada!"; n > 80 -> "¡Muy bien!"; n > 65 -> "¡Vamos!"; n > 35 -> "Casi"; else -> "" }
    /** Lo que se lee al acabar de cantar, debajo de la [nota] ([antes]: tu mejor nota hasta ahora; -1, ninguna). */
    fun alAcabar(nota: Int, record: Boolean, antes: Int, f: Fiesta): String {
        if (nota < 0) return "No te he oído cantar"
        f.quien?.let { return "${it.n}, $nota punto" + (if (nota == 1) "" else "s") }
        return when { record && antes >= 0 -> "¡Tu récord! Antes, $antes"; nota >= 85 -> "¡Vaya voz!"; nota >= 40 -> "¡Buen trabajo!"; else -> "¡A por otra!" }
    }
    fun estrellas(nota: Int): Int = if (nota < 0) 0 else ((nota + 10) / 20).coerceIn(0, 5)
    /** La que va [d] sitios después de [id], dando la vuelta. */
    fun vecina(orden: List<String>, id: String, d: Int): String { if (orden.isEmpty()) return id; val i = orden.indexOf(id); return if (i < 0) orden[0] else orden[Math.floorMod(i + d, orden.size)] }
    /** Lo que se lee debajo del nombre de la canción que está en el escenario. */
    fun cartel(razon: String, primera: Boolean, nota: Int, f: Fiesta): String {
        f.quien?.let { return if (f.turno == 0) "Te toca a ti" else "Le toca a ${it.n}" }
        return if (nota >= 0 && !primera && razon.none { it.isDigit() }) "$razon · tu récord, $nota" else razon
    }
    private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private fun medioDia(ms: Long): Calendar = Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    /** Cuándo fue: «hoy», «ayer», «el domingo», «el 14 de diciembre». */
    fun cuando(ms: Long, ahora: Long): String {
        val a = medioDia(ms); val h = medioDia(ahora); val hace = Math.round((h.timeInMillis - a.timeInMillis) / 86_400_000.0)
        return when {
            hace <= 0 -> "hoy"; hace == 1L -> "ayer"; hace < 7 -> "el ${DIAS[a.get(Calendar.DAY_OF_WEEK) - 1]}"
            else -> "el ${a.get(Calendar.DAY_OF_MONTH)} de ${MESES[a.get(Calendar.MONTH)]}" + (if (a.get(Calendar.YEAR) == h.get(Calendar.YEAR)) "" else " de ${a.get(Calendar.YEAR)}")
        }
    }
    /** Hasta dónde llega tu voz y cómo te queda la canción (y qué hace Nova, si [enMiTono]). */
    fun deTuVoz(voz: Tesitura?, can: Tesitura?, titulo: String, enMiTono: Boolean): Pair<String, String> {
        fun n(x: Float) = Tesitura.nombre(Math.round(x))
        if (voz == null) return "" to "Canta una «Con nota» y Nova aprende hasta dónde llega tu voz."
        val yo = "Tú llegas de ${n(voz.lo)} a ${n(voz.hi)}."; if (can == null) return yo to ""
        val c = can.en(voz, 0); val s = Tesitura.cambio(can, voz, 3); val q = "${abs(s)} semitono" + (if (abs(s) == 1) "" else "s")
        return yo to "«$titulo» " + when {
            s < 0 -> "sube hasta ${n(c.hi)}" + (if (enMiTono) ": Nova la baja $q para que no fuerces." else ", un poco alta para ti.")
            s > 0 -> "baja hasta ${n(c.lo)}" + (if (enMiTono) ": Nova la sube $q para que llegues." else ", un poco grave para ti.")
            c.lo < voz.lo - .5f || c.hi > voz.hi + .5f -> "va de ${n(c.lo)} a ${n(c.hi)}: un reto para tu voz."
            else -> "te queda perfecta tal cual."
        }
    }
}

/** La fiesta: cada uno canta una, por turnos, y los puntos se van sumando. [turno]: a quién le toca (-1: no ha empezado). */
internal class Fiesta(val gente: List<Persona> = listOf(Persona("Tú", COLORES[0])), val turno: Int = -1) {
    /** [c]: su color (el tono); [p]: sus puntos; [veces]: las que ha cantado. */
    data class Persona(val n: String, val c: Int, val p: Int = 0, val veces: Int = 0)
    val en: Boolean get() = turno in gente.indices
    val quien: Persona? get() = gente.getOrNull(turno)
    fun empieza(): Fiesta = Fiesta(gente.map { Persona(it.n, it.c) }, 0)
    fun termina(): Fiesta = Fiesta(gente, -1)
    fun canta(nota: Int): Fiesta = if (!en || nota < 0) this else Fiesta(gente.mapIndexed { i, x -> if (i == turno) x.copy(p = x.p + nota, veces = x.veces + 1) else x }, turno)
    fun sigue(): Fiesta = if (!en) this else Fiesta(gente, (turno + 1) % gente.size)
    fun suma(nombre: String): Fiesta {
        val n = nombre.trim().take(14); if (n.isEmpty() || gente.size >= COLORES.size) return this
        return Fiesta(gente + Persona(n, COLORES.first { c -> gente.none { it.c == c } }), turno)
    }
    fun quita(i: Int): Fiesta {
        if (gente.size < 2 || i !in gente.indices) return this
        val g = gente.filterIndexed { k, _ -> k != i }; return Fiesta(g, if (!en) -1 else (if (i < turno) turno - 1 else turno) % g.size)
    }
    /** Quién va delante. */
    fun marcador(): List<Int> = gente.indices.sortedByDescending { gente[it].p }
    fun guarda(): Map<String, Any?> = mapOf("t" to turno, "g" to gente.map { mapOf("n" to it.n, "c" to it.c, "p" to it.p, "v" to it.veces) })
    companion object {
        private val COLORES = intArrayOf(205, 335, 38, 150, 268, 12, 95, 180, 300, 60, 235, 350).toList()
        fun de(x: Any?): Fiesta {
            val m = x as? Map<*, *> ?: return Fiesta(); fun e(v: Any?) = (v as? Number)?.toInt() ?: 0
            val g = (m["g"] as? List<*>)?.mapNotNull { it as? Map<*, *> }?.filter { !(it["n"] as? String).isNullOrBlank() }?.map { Persona(it["n"] as String, e(it["c"]), e(it["p"]), e(it["v"])) }?.take(COLORES.size)
            if (g.isNullOrEmpty()) return Fiesta()
            return Fiesta(g, e(m["t"]).let { if (m["t"] is Number && it in g.indices) it else -1 })
        }
    }
}

/**
 * Lo que se ve en la pared mientras eliges: un trozo de la canción con sus tiempos de verdad (el estribillo, si se sabe cuál es:
 * lo que más se repite), que empieza enseguida, sin los ratos en los que no se canta, y vuelve a empezar.
 */
internal class Pared(val versos: List<Verso>, val dura: Double) {
    class Verso(val texto: String, val palabras: Array<String>, val cuando: DoubleArray, val t0: Double, val fin: Double)
    /** El verso que toca en [t] (sale un poco antes de cantarse); -1, si aún ninguno. */
    fun toca(t: Double): Int { var i = -1; for (k in versos.indices) if (t >= versos[k].t0 - ANTES) i = k; return i }
    companion object {
        const val ANTES = .4
        private const val LARGO = 6
        private fun trocea(s: String) = s.split(' ', '\t').filter { it.isNotEmpty() }.toTypedArray()
        /** [l]: cuándo empieza cada verso y qué dice; [pal]: cuándo empieza cada palabra de un verso que va de un momento a otro. */
        fun de(l: List<Pair<Double, String>>, pal: (Array<String>, Double, Double) -> DoubleArray): Pared? {
            val con = l.indices.filter { l[it].second.isNotBlank() }; if (con.isEmpty()) return null
            val ll = con.map { Cancionero.llana(l[it].second) }; val veces = ll.groupingBy { it }.eachCount()
            var de = 0; var mejor = 0
            for (i in con.indices) { var s = 0; for (j in i until min(con.size, i + LARGO)) s += min(3, veces.getValue(ll[j]) - 1); if (s > mejor && veces.getValue(ll[i]) > 1) { mejor = s; de = i } }
            var c = .5; val vs = ArrayList<Verso>()
            for (j in de until min(con.size, de + LARGO)) {
                val i = con[j]; val p = trocea(l[i].second); val sig = l.getOrNull(i + 1)?.first ?: (l[i].first + 4)
                val d = min(max(.9, sig - l[i].first), max(2.2, .8 * p.size + 1.2)); vs.add(Verso(p.joinToString(" "), p, pal(p, c, c + d), c, c + d)); c += d + .35
            }
            return Pared(vs, c + .7)
        }
        /** Sin letra: el título, palabra a palabra. */
        fun titulo(t: String): Pared {
            val p = trocea(t).ifEmpty { arrayOf("♪") }; val c = DoubleArray(p.size) { .7 + it * .34 }; val fin = c.last() + .6
            return Pared(listOf(Verso(p.joinToString(" "), p, c, .5, fin)), fin + 2.8)
        }
    }
}

/**
 * Lo que hay en la pared al cantar, en cada momento: el verso de ahora ([va]) y el que espera debajo ([des]); -1, si no hay. En
 * un rato sin voz, los puntos que se van llenando ([llena], de 0 a 1; -1, sin ellos) y, en los tres últimos segundos, la [cuenta].
 */
internal class Pizarra {
    var va = -1; private set
    var des = -1; private set
    var cuenta = 0; private set
    var llena = -1f; private set
    private var largo = 0.0
    /** [t]: cuándo empieza cada verso; [con]: si tiene letra; [p]: por dónde va; [hueco]: lo que falta para que entre la voz (-1: se canta); [fin]: cuándo acaba el último. */
    fun mira(t: DoubleArray, con: BooleanArray, p: Double, hueco: Double, fin: Double) {
        var i = -1; for (k in t.indices) { if (t[k] > p + .25) break; if (con[k]) i = k }
        var s = i + 1; while (s < t.size && !con[s]) s++
        des = if (s < t.size) s else -1; cuenta = 0; llena = -1f
        if (hueco < 0 || des < 0) { largo = 0.0; va = if (des < 0 && p > fin + 1.2) -1 else i; return }
        va = -1; if (hueco > largo) largo = hueco
        if (hueco <= 3) cuenta = max(1, kotlin.math.ceil(hueco).toInt()) else if (largo > 3.2) llena = (1 - (hueco - 3) / (largo - 3)).toFloat().coerceIn(0f, 1f)
    }
}

/**
 * La franja de notas al cantar: las del cantante, de una en una. Se leen según se van sabiendo (en medidas de 20 ms), cada
 * medida una sola vez: así no hay que mirar su voz entera en cada fotograma, y una nota que ya se ve no cambia de sitio.
 */
internal class CintaNotas {
    /** De la medida [a] a la [b], en el tono [m] (en semitonos MIDI). [luz] y [mal]: lo encendida o lo fallada que se dibuja. */
    class Nota(var a: Int, var b: Int, var m: Float) { var luz = 0f; var mal = 0f }
    val notas = ArrayList<Nota>(); var leidas = 0; private set
    // la que se está leyendo (aún puede alargarse), cuántas medidas suyas van, cuántas hace que calla y si ya cuenta como nota
    private var va: Nota? = null; private var suma = 0f; private var son = 0; private var calla = 0; private var vale = false
    // un trocito demasiado corto, por si es el principio de la siguiente
    private var suelta: Nota? = null

    fun vacia() { notas.clear(); leidas = 0; va = null; suelta = null }
    /** Lee hasta la medida [hasta] (sin ella): [suya] dice en qué nota canta (NaN, si calla). */
    fun lee(hasta: Int, suya: (Int) -> Float) { while (leidas < hasta) { una(leidas, suya(leidas)); leidas++ } }
    private fun una(i: Int, v: Float) {
        val n = va
        if (v.isNaN()) { if (n != null && ++calla > CONSONANTE) cierra(); return }
        if (n != null && abs(v - n.m) <= MISMA) { n.b = i; suma += v; son++; n.m = suma / son }
        else { cierra(); va = Nota(i, i, v); suma = v; son = 1; vale = false }
        calla = 0
        val x = va!!; if (!vale && x.b - x.a + 1 >= MINIMA) { vale = true; suelta?.let { if (pega(it, x)) x.a = it.a }; suelta = null; notas.add(x) }
    }
    /** Se acaba la que se leía. Si no llega a nota, es el paso de la de antes a la siguiente (o un ruido, y se olvida). */
    private fun cierra() {
        val n = va ?: return; va = null; if (vale) return
        val ant = notas.lastOrNull(); if (ant != null && pega(ant, n)) { ant.b = n.b; suelta = null } else suelta = n
    }
    private fun pega(x: Nota, y: Nota): Boolean = y.a - x.b <= CONSONANTE + 1 && abs(y.m - x.m) <= PASO

    /** La primera que en la medida [i] aún no ha acabado. */
    fun desde(i: Int): Int { var lo = 0; var hi = notas.size; while (lo < hi) { val k = (lo + hi) / 2; if (notas[k].b < i) lo = k + 1 else hi = k }; return lo }
    /** Lo que abarcan las que suenan entre [i0] y [i1]: en [o], el tono de en medio y de la más grave a la más aguda. Sin ninguna, no lo toca. */
    fun campo(i0: Int, i1: Int, o: FloatArray): Boolean {
        for (corta in intArrayOf(8, 0)) { // (las muy cortas, que a veces salen en otra octava, solo si no hay más)
            var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE; var k = desde(i0)
            while (k < notas.size && notas[k].a <= i1) { val n = notas[k++]; if (n.b - n.a >= corta) { lo = min(lo, n.m); hi = max(hi, n.m) } }
            if (lo <= hi) { o[0] = (lo + hi) / 2; o[1] = hi - lo; return true }
        }
        return false
    }
    companion object {
        private const val MISMA = .7f; private const val PASO = 1.5f; private const val MINIMA = 5; private const val CONSONANTE = 2
        /**
         * Si das la nota [n] (con la canción movida [tono] semitonos), con lo oído hasta la medida [ahora] y en la octava que sea:
         * 1, sí; 0, no (o ya ha pasado y no has cantado); -1, aún no se sabe. [tol]: lo que te puedes apartar.
         */
        fun va(n: Nota, ahora: Int, tol: Float, tono: Int, tuya: (Int) -> Float): Int {
            val m = n.m + tono; var oidas = 0; var dadas = 0
            for (i in n.a..min(n.b, ahora)) { val u = tuya(i); if (u.isNaN()) continue; oidas++; if (abs(enSuOctava(u, m) - m) <= tol) dadas++ }
            return if (oidas >= 3) (if (dadas >= .55f * oidas) 1 else 0) else if (ahora - n.b > 18) 0 else -1
        }
        /** Tu nota, en la octava más cercana a [m]. */
        fun enSuOctava(u: Float, m: Float): Float = u + 12 * Math.round((m - u) / 12)
    }
}

/** El dibujo de una grabación: lo fuerte que suena en cada uno de sus 24 trozos, de 0 a 100 (100, el más fuerte). */
internal class Silueta(private val total: Long) {
    private val suma = DoubleArray(TROZOS); private val son = LongArray(TROZOS); private var van = 0L
    /** Lo siguiente que suena: [tramas], en estéreo (izquierda y derecha, una tras otra). */
    fun mas(x: FloatArray, tramas: Int) {
        for (i in 0 until tramas) {
            val k = ((van + i) * TROZOS / max(1L, total)).coerceAtMost(TROZOS - 1L).toInt()
            suma[k] += (x[2 * i] * x[2 * i] + x[2 * i + 1] * x[2 * i + 1]).toDouble(); son[k]++
        }
        van += tramas
    }
    fun valores(): List<Int> {
        val v = DoubleArray(TROZOS) { if (son[it] == 0L) 0.0 else Math.sqrt(suma[it] / (2 * son[it])) }; val top = v.max()
        return v.map { if (top <= 1e-6) 0 else Math.round(it / top * 100).toInt() }
    }
    companion object { const val TROZOS = 24 }
}
