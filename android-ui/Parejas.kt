package __PACKAGE__

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 beta 4 · «Nova te propone parejas»: mira toda tu biblioteca y busca qué dos canciones casan mejor, para un remix (las dos
 * juntas) o para un mashup (la voz de una sobre la música de otra), y dice por qué. Solo salen las que casan de verdad: con un ritmo
 * claro y casi el mismo (o una al doble), y tonos que van bien, tal cual o moviéndolos lo que no se nota. Entre esas, delante van las
 * que más te gustan. Solo cuentas, sin nada de Android: se prueba en el ordenador (pruebas/mezcla/parejas.sh).
 */
object Parejas {
    /** Dos que casan (o que has elegido tú, y entonces igual no). En un mashup, la voz es la de [a] y la música, la de [b]; en un remix, [a] es la que más te gusta. */
    class Pareja(val a: Sesion.Cancion, val b: Sesion.Cancion, val mash: Boolean, val nota: Double, val porque: String, val casan: Boolean = true) {
        val clave: String get() = clave(a.id, b.id, mash)
    }
    /** (en un remix da igual cuál va delante) */
    fun clave(a: String, b: String, mash: Boolean): String = if (mash) "$a>$b" else if (a < b) "$a+$b" else "$b+$a"

    /** Hasta aquí se nota poco que se mueve el ritmo de una para que vaya con la otra. */
    private const val CERCA = .06
    /** Hasta aquí se ajustan los ritmos de las dos, a medio camino; más lejos ya no suenan a la vez. */
    private val JUNTAS = 2 * ln(NovaRemix.MAX_STRETCH)
    /** Una voz que canta menos que esto de su canción no da para un mashup. */
    private const val CANTA = .3
    /** Con más canciones que estas, mira las que más te gustan. */
    private const val TOPE = 2500
    /** De cada una se guardan sus mejores, y no más: así no salen todas con la misma. */
    private const val SUYAS = 8
    private val OCTAVA = ln(2.0)

    // (lo que se mueve la voz para casar con cada tono, y lo que casan así: siempre lo mismo para los mismos dos tonos)
    private val MUEVE = Array(24) { v -> IntArray(24) { m -> NovaMashup.mejorTono(v, m, 1.0) } }
    private fun casaVoz(v: Int, m: Int) = Mezcla.keyCompat(Mezcla.mueve(v, MUEVE[v][m]), m)

    private fun vale(c: Sesion.Cancion) = c.medida && c.bpm > 0 && c.tono >= 0
    /** Lo bien que quedan juntas, de 0 a 1 y pico; menos de 0, si no casan. [d]: lo lejos que están sus ritmos. */
    private fun nota(a: Sesion.Cancion, b: Sesion.Cancion, d: Double, mash: Boolean): Double {
        if (a.clave == b.clave || d > CERCA) return -1.0
        val gusto = (a.gusto + b.gusto) / 2; val mismo = a.quien.isNotEmpty() && a.quien == b.quien
        if (!mash) {
            if (Mezcla.tonoMovido(a.tono, b.tono) < .8) return -1.0
            return .75 * (Mezcla.casan(a.p, b.p, true, d) + Mezcla.casan(b.p, a.p, true, d)) / 2 + .25 * gusto - (if (mismo) .06 else 0.0)
        }
        val kc = casaVoz(a.tono, b.tono); if (kc < .85 || a.canta < CANTA) return -1.0
        // (lo que más se nota: que cante de verdad, que no haya que tocarle la voz y que debajo no quede otra voz que quitar; dos estilos distintos, mejor que dos iguales)
        val voz = (if (a.canta.isNaN()) .4 else min(1.0, a.canta / .6)) - .3 * (if (b.canta.isNaN()) .5 else b.canta); val otro = a.generos.isNotEmpty() && b.generos.isNotEmpty() && a.generos.none { it in b.generos }
        return .3 * (1 - .5 * d / CERCA) + .25 * kc - .05 * abs(MUEVE[a.tono][b.tono]) + .2 * voz + .1 * b.energia.let { if (it.isNaN()) .5 else it } + .25 * gusto - (if (mismo) .12 else 0.0) + (if (otro) .04 else 0.0)
    }

    /**
     * Las [cuantas] mejores de [l], de mejor a peor y sin repetir ninguna canción, quitando las que ya has visto ([vistas], sus
     * [Pareja.clave]). Con [con], las que casan con esa (en un mashup, con su voz), que va siempre la primera.
     */
    fun busca(l: List<Sesion.Cancion>, mash: Boolean, cuantas: Int = 6, vistas: Set<String> = emptySet(), con: String? = null): List<Pareja> {
        var c = l.filter { vale(it) }
        if (con != null) {
            val yo = c.firstOrNull { it.id == con } ?: return emptyList()
            return c.asSequence().filter { it !== yo && clave(yo.id, it.id, mash) !in vistas }.map { it to nota(yo, it, Mezcla.lejos(yo.p, it.p), mash) }.filter { it.second >= 0 }
                .sortedByDescending { it.second }.distinctBy { it.first.clave }.take(cuantas).map { Pareja(yo, it.first, mash, it.second, porque(yo, it.first, mash)) }.toList()
        }
        if (c.size > TOPE) c = c.sortedByDescending { it.gusto }.take(TOPE)
        // ordenadas por su ritmo (sin contar si va al doble), solo hay que mirar las de al lado
        val n = c.size; val o = c.map { it to it.p.lb.mod(OCTAVA) }.sortedBy { it.second }; val m = Array(n) { o[it].first }; val rit = DoubleArray(n) { o[it].second }
        val quien = Array(n) { IntArray(SUYAS) }; val cual = Array(n) { DoubleArray(SUYAS) { -1.0 } }
        fun apunta(i: Int, j: Int, v: Double) { val s = cual[i]; if (v <= s[SUYAS - 1]) return; var k = SUYAS - 1; while (k > 0 && s[k - 1] < v) { s[k] = s[k - 1]; quien[i][k] = quien[i][k - 1]; k-- }; s[k] = v; quien[i][k] = j }
        for (i in 0 until n) for (q in 1 until n) {
            val j = (i + q) % n; val d = rit[j] - rit[i] + (if (j < i) OCTAVA else 0.0); if (d > CERCA) break
            if (mash) { if (clave(m[i].id, m[j].id, true) !in vistas) apunta(i, j, nota(m[i], m[j], d, true)); if (clave(m[j].id, m[i].id, true) !in vistas) apunta(j, i, nota(m[j], m[i], d, true)) }
            else if (clave(m[i].id, m[j].id, false) !in vistas) { val v = nota(m[i], m[j], d, false); apunta(i, j, v); apunta(j, i, v) }
        }
        class Par(val i: Int, val j: Int, val v: Double)
        val todas = ArrayList<Par>(); for (i in 0 until n) for (k in 0 until SUYAS) if (cual[i][k] >= 0) todas.add(Par(i, quien[i][k], cual[i][k]))
        // (una canción que ya has visto en otra pareja puede volver, pero cede el sitio a las que aún no)
        val veces = HashMap<String, Int>(); for (x in vistas) for (id in x.split('+', '>')) veces[id] = (veces[id] ?: 0) + 1
        fun cede(k: Int) = min(3, veces[m[k].id] ?: 0) * .08
        todas.sortWith(compareByDescending<Par> { it.v - cede(it.i) - cede(it.j) }.thenBy { m[it.i].id })
        val usadas = HashSet<String>(); val delMismo = HashMap<String, Int>(); val out = ArrayList<Par>()
        for (x in todas) {
            val a = m[x.i]; val b = m[x.j]; if (a.clave in usadas || b.clave in usadas) continue
            val q = setOf(a.quien, b.quien); if (q.any { it.isNotEmpty() && (delMismo[it] ?: 0) >= 2 }) continue
            out.add(x); usadas.add(a.clave); usadas.add(b.clave); for (y in q) delMismo[y] = (delMismo[y] ?: 0) + 1
            if (out.size >= cuantas) break
        }
        return out.sortedByDescending { it.v }.map { x -> val a = m[x.i]; val b = m[x.j]; val (p, s) = if (mash || a.gusto >= b.gusto) a to b else b to a; Pareja(p, s, mash, x.v, porque(p, s, mash)) }
    }

    /** «Otras», una ronda detrás de otra: parejas que aún no has visto y, cuando se acaban, otra vez desde las mejores (sin las que se están viendo). */
    class Rondas {
        private val vistas = HashMap<String, HashSet<String>>(); private var ahora = emptySet<String>()
        /** Con [suena] (la que está sonando), la primera es con ella, si alguna le va. */
        fun otra(l: List<Sesion.Cancion>, mash: Boolean, con: String? = null, cuantas: Int = 6, suena: String? = null): List<Pareja> {
            val v = vistas.getOrPut("$mash ${con ?: ""}") { HashSet() }; val s = if (con == null && suena != null) busca(l, mash, 1, v, suena) else emptyList()
            var r = if (s.isEmpty()) busca(l, mash, cuantas, v, con) else { val suyas = setOf(s[0].a.clave, s[0].b.clave); s + busca(l.filter { it.clave !in suyas }, mash, cuantas - 1, v) }
            if (r.isEmpty() && v.isNotEmpty()) { v.clear(); r = busca(l, mash, cuantas, ahora, con).ifEmpty { busca(l, mash, cuantas, con = con) } }
            ahora = r.map { it.clave }.toSet(); v.addAll(ahora); return r
        }
    }

    /**
     * Otra canción para el sitio [k] (0 o 1) de la pareja [a] y [b]: la que mejor casa con la que se queda, que no se mueve de su sitio
     * (en un mashup, con su papel). Sin las que ya han pasado por ahí ([vistas]); null si no queda ninguna.
     */
    fun cambia(l: List<Sesion.Cancion>, a: Sesion.Cancion, b: Sesion.Cancion, k: Int, mash: Boolean, vistas: Set<String>): Pareja? {
        val queda = if (k == 0) b else a; val sale = if (k == 0) a else b; if (!vale(queda)) return null
        val x = l.asSequence().filter { vale(it) && it.id !in vistas && it.clave != sale.clave }.map { val d = Mezcla.lejos(queda.p, it.p); it to (if (k == 0) nota(it, queda, d, mash) else nota(queda, it, d, mash)) }.filter { it.second >= 0 }.maxByOrNull { it.second } ?: return null
        val p = if (k == 0) x.first else a; val s = if (k == 0) b else x.first; return Pareja(p, s, mash, x.second, porque(p, s, mash))
    }

    // ---------------------------------------------------------------- las cartas de la hoja
    /** Una carta: con qué canciones se haría y por qué. [tuya]: las has elegido tú. */
    class Carta(val ids: List<String>, val porque: String, val casan: Boolean = true, val tuya: Boolean = false)
    /**
     * Las cartas, por orden: lo que has elegido tú ([mias]), las parejas de Nova y, si se ha pedido con una canción ([sola]), ella sola
     * al final ([delante]: antes que las parejas). Ninguna sale dos veces. En un mashup hacen falta dos: sola, solo si no hay otra cosa.
     */
    fun cartas(mias: List<Sesion.Cancion>, nova: List<Pareja>, mash: Boolean, sola: Sesion.Cancion? = null, delante: Boolean = false): List<Carta> {
        val m = if (mash) mias.take(2) else mias; val suya = if (m.size == 2) clave(m[0].id, m[1].id, mash) else ""; val out = ArrayList<Carta>()
        if (m.isNotEmpty()) out.add(carta(m, mash, true))
        val uno = sola?.takeIf { s -> !(m.size == 1 && m[0].id == s.id) && (!mash || nova.isEmpty() && m.isEmpty()) }?.let { carta(listOf(it), mash, false) }
        if (uno != null && delante) out.add(uno)
        for (p in nova) if (p.clave != suya) out.add(Carta(listOf(p.a.id, p.b.id), p.porque))
        if (uno != null && !delante) out.add(uno)
        return out
    }
    /** Las cartas que se ven. [n] es otro cuando es un mazo nuevo («Otras», o al elegir tú); al cambiar una canción, o al encontrar más parejas, sigue siendo el mismo. */
    class Mazo(val n: Int, val mash: Boolean, val cartas: List<Carta>) {
        /** Con qué canciones es (en un remix da igual el orden). */
        private fun son(c: Carta): List<String> = if (mash) c.ids else c.ids.sorted()
        /** Cuántas parejas de las que casan ha encontrado Nova. */
        val parejas: Int get() = cartas.count { !it.tuya && it.casan && it.ids.size == 2 }
        /** La carta [k] pasa a ser [c]. */
        fun cambia(k: Int, c: Carta): Mazo = Mazo(n, mash, cartas.mapIndexed { i, x -> if (i == k) c else x })
        /** Lo que has elegido tú, delante de todo (y si elegiste antes otra cosa, en su lugar). */
        fun conTuya(c: Carta, n: Int): Mazo = Mazo(n, mash, listOf(c) + cartas.filter { !it.tuya && son(it) != son(c) })
        /** Y detrás, las que se van encontrando. */
        fun suma(l: List<Carta>): Mazo { val ya = cartas.mapTo(HashSet()) { son(it) }; val mas = l.filter { ya.add(son(it)) }; return if (mas.isEmpty()) this else Mazo(n, mash, cartas + mas) }
        /** Lo mismo, pero si las que había no casan (era lo mejor que tenía hasta entonces) y estas sí, van delante: es otro mazo, el [n]. */
        fun mejora(l: List<Carta>, n: Int): Mazo { val x = suma(l); val mas = x.cartas.drop(cartas.size); return if (cartas.isNotEmpty() && cartas.none { it.tuya || it.casan } && mas.any { it.casan }) Mazo(n, mash, mas + cartas) else x }
        /** Ha escuchado alguna que le faltaba: lo que ahora se sabe de cada carta (null: lo mismo). */
        fun repasa(sabe: (List<String>) -> Carta?): Mazo {
            val l = cartas.map { c -> sabe(c.ids)?.takeIf { it.porque != c.porque || it.casan != c.casan }?.let { Carta(c.ids, it.porque, it.casan, c.tuya) } ?: c }
            return if (l.indices.all { l[it] === cartas[it] }) this else Mazo(n, mash, l)
        }
    }
    /** Las que ya han pasado por cada sitio al tocar una canción para cambiarla. */
    class Relevos {
        private val vistas = HashMap<String, Set<String>>()
        /** Otra para el sitio [k] de la carta [n] de [m]: antes las que no están en el mazo, luego las demás y, cuando se acaban, otra vuelta. null: ninguna casa. */
        fun otra(l: List<Sesion.Cancion>, m: Mazo, n: Int, k: Int): Carta? {
            val c = m.cartas.getOrNull(n)?.takeIf { it.ids.size == 2 } ?: return null; val a = l.firstOrNull { it.id == c.ids[0] } ?: return null; val b = l.firstOrNull { it.id == c.ids[1] } ?: return null
            val lugar = "${m.mash} $k ${c.ids[1 - k]}"; var v = (vistas[lugar] ?: emptySet()) + c.ids[k]
            var x = cambia(l, a, b, k, m.mash, v + m.cartas.flatMap { it.ids }) ?: cambia(l, a, b, k, m.mash, v); if (x == null && v.size > 1) { v = setOf(c.ids[k]); x = cambia(l, a, b, k, m.mash, v) }
            if (x == null) return null; val ids = listOf(x.a.id, x.b.id); vistas[lugar] = v + ids[k]; return Carta(ids, x.porque, true, c.tuya)
        }
    }
    /** Cuando no casa ninguna del todo: las dos que mejor pueden ir de las que más te gustan (o una sola, si no hay otra). null: no hay canciones. */
    fun apuro(l: List<Sesion.Cancion>, mash: Boolean): Carta? {
        val o = l.sortedWith(compareByDescending<Sesion.Cancion> { it.medida }.thenByDescending { it.gusto }).take(40); val uno = o.firstOrNull() ?: return null; var mejor: Pareja? = null; var nota = 0.0
        for (i in o.indices) for (j in o.indices) {
            if (i == j || !mash && j < i || o[i].clave == o[j].clave) continue
            val p = una(o[i], o[j], mash); val v = 1 + o[i].gusto + o[j].gusto + (if (p.casan) 2 else 0) + (if (o[i].medida) 2 else 0) + (if (o[j].medida) 2 else 0)
            if (v > nota) { nota = v; mejor = p }
        }
        return mejor?.let { Carta(listOf(it.a.id, it.b.id), it.porque, it.casan) } ?: carta(listOf(uno), mash, false)
    }
    /** Lo que hay que saber de unas cuantas: una, dos o las que sean. */
    fun carta(l: List<Sesion.Cancion>, mash: Boolean, tuya: Boolean): Carta {
        val ids = l.map { it.id }; val n = l.size
        if (n == 1) return if (mash) Carta(ids, "Falta la otra: la voz de una va sobre la música de otra", false, tuya) else Carta(ids, "Con una sola, la paso entera a otro género", true, tuya)
        if (n == 2) return una(l[0], l[1], mash).let { Carta(ids, it.porque, it.casan, tuya) }
        val sin = l.filter { !it.medida }; fun no(porque: String) = Carta(ids, porque, false, tuya)
        if (sin.isNotEmpty()) return no(if (sin.size == n) "Aún no las he escuchado. Lo hago al empezar" else if (sin.size == 1) "Aún no he escuchado «${sin[0].titulo}». Lo hago al empezar" else "Me faltan ${sin.size} por escuchar. Lo hago al empezar")
        // (las que no pueden ir al mismo ritmo que ninguna de las otras)
        val fuera = l.filter { x -> x.bpm <= 0 || l.none { it !== x && it.bpm > 0 && Mezcla.lejos(x.p, it.p) <= JUNTAS } }
        return if (fuera.isEmpty()) Carta(ids, "$n canciones que pueden ir juntas. Yo busco el mejor orden", true, tuya)
            else if (fuera.size == n) no("Van a ritmos muy distintos: las uno con cortes limpios")
            else if (fuera.size == 1) no("«${fuera[0].titulo}» va a un ritmo muy distinto: entrará con un corte limpio") else no("${fuera.size} van a ritmos muy distintos: entrarán con un corte limpio")
    }

    /** Dos cualesquiera, casen o no, con lo que hay que saber de ellas: para las que eliges tú. */
    fun una(a: Sesion.Cancion, b: Sesion.Cancion, mash: Boolean): Pareja {
        fun no(porque: String) = Pareja(a, b, mash, -1.0, porque, false)
        fun si(porque: String) = Pareja(a, b, mash, 0.0, porque)
        if (!a.medida && !b.medida) return no("Aún no las he escuchado. Lo hago al empezar")
        (if (!a.medida) a else if (!b.medida) b else null)?.let { return no("Aún no he escuchado «${it.titulo}». Lo hago al empezar") }
        (if (a.bpm <= 0) a else if (b.bpm <= 0) b else null)?.let { return no("El ritmo de «${it.titulo}» no está claro: ${if (mash) "no sabría dónde poner la voz" else "entrará con un corte limpio"}") }
        val x = a.bpm.roundToInt(); val y = b.bpm.roundToInt(); val d = Mezcla.lejos(a.p, b.p)
        if (mash) {
            if (a.canta < CANTA) return no(if (b.canta >= CANTA) "«${a.titulo}» casi no canta. Cámbialas de sitio" else "Casi no cantan: no hay voz que poner encima")
            val pc = ((NovaMashup.ratio(a.bpm, b.bpm) - 1) * 100).roundToInt()
            if (d > ln(1 + NovaMashup.RITMO_MAX)) return no("Su voz tendría que ir un ${abs(pc)} % más ${if (pc > 0) "rápida" else "lenta"}: sonaría forzada")
        } else if (d > JUNTAS) return no("Van a ritmos muy distintos, $x\u00A0y\u00A0$y: las uno con un corte limpio")
        val ritmo = if (x == y) "Llevan el mismo ritmo" else if (d <= .03) "Llevan casi el mismo ritmo" else "Llevan ritmos parecidos"; val cifras = if (x == y) "$x" else "$x\u00A0y\u00A0$y"
        (if (a.tono < 0) a else if (b.tono < 0) b else null)?.let { return si("$ritmo: $cifras. No sé el tono de «${it.titulo}»") }
        if (mash && casaVoz(a.tono, b.tono) < .85) return no("$ritmo, pero sus tonos no acaban de casar")
        if (!mash && Mezcla.tonoMovido(a.tono, b.tono) < .8) return no("$ritmo, pero sus tonos chocan: sonarán por turnos")
        if (!mash && d > CERCA) return si((if (Mezcla.keyCompat(a.tono, b.tono) >= 1) "Mismo tono" else if (Mezcla.keyCompat(a.tono, b.tono) >= .85) "Tonos vecinos" else "Muevo una medio tono") + ", y ajusto sus ritmos: $cifras")
        return si(porque(a, b, mash))
    }

    /** Por qué casan, en una frase: «Mismo tono y casi el mismo ritmo: 95 y 96». */
    fun porque(a: Sesion.Cancion, b: Sesion.Cancion, mash: Boolean): String {
        val x = a.bpm.roundToInt(); val y = b.bpm.roundToInt(); val r = NovaMashup.ratio(a.bpm, b.bpm); val doble = abs(ln(b.bpm / a.bpm)) > OCTAVA / 2; val d = abs(ln(r))
        val ritmo = if (x == y) "mismo ritmo: $x" else if (d <= .03) "casi el mismo ritmo: $x\u00A0y\u00A0$y" else "ritmos parecidos: $x\u00A0y\u00A0$y"
        val kc = Mezcla.keyCompat(a.tono, b.tono); val tono = if (kc >= 1) "Mismo tono" else "Tonos vecinos"
        if (!mash) return if (kc < .85) (if (doble) "Casan moviendo una medio tono, y una va al doble de la otra: $x\u00A0y\u00A0$y" else "Casan moviendo una medio tono. ${ritmo.replaceFirstChar { it.uppercase() }}")
            else if (doble) "$tono, y una va al doble de la otra: $x\u00A0y\u00A0$y" else "$tono y $ritmo"
        val s = MUEVE[a.tono][b.tono]; val pc = ((r - 1) * 100).roundToInt(); val prisa = if (abs(pc) <= 2) "" else "un ${abs(pc)} % más ${if (pc > 0) "rápida" else "lenta"}"
        if (s != 0) return "Su voz, ${listOf("un semitono", "dos semitonos", "tres semitonos")[abs(s) - 1]} más ${if (s > 0) "aguda" else "grave"}" + (if (prisa.isEmpty()) "" else " y $prisa")
        return if (prisa.isNotEmpty()) "$tono, y su voz $prisa" else if (doble) "$tono, y la base va ${if (b.bpm > a.bpm) "al doble" else "a la mitad"}: $x\u00A0y\u00A0$y" else "$tono y $ritmo"
    }
}
