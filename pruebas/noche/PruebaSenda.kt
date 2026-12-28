// 9.0 beta 6 · «Dibuja tu noche»: la curva que se traza con el dedo (Senda.kt) y las canciones que la rellenan.
// Uso: pruebas/noche/senda.sh
import kotlin.math.abs
import kotlin.random.Random

// (lo poco de la app que usa Mezcla.kt, de mentira)
object Prefs { val m = HashMap<String, Any?>(); fun bool(k: String, d: Boolean): Boolean = (m[k] as? Boolean) ?: d; fun num(k: String, d: Double): Double = (m[k] as? Number)?.toDouble() ?: d; fun get(k: String): Any? = m[k]; fun str(k: String, d: String): String = (m[k] as? String) ?: d }
object Json { @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>; fun s(v: Any?): String = v?.toString() ?: "" }

var mal = 0; var van = 0
fun mira(que: String, ok: Boolean, info: Any? = "") { van++; if (!ok) mal++; println((if (ok) "BIEN  " else "MAL   ") + que + "  " + info) }
internal fun r2(x: Double) = Math.round(x * 100) / 100.0

class Estilo(val bpm: ClosedFloatingPointRange<Double>, val fuerza: Double, val graves: Int, val agudos: Int)
val ESTILOS = listOf(Estilo(88.0..100.0, .75, -2, -14), Estilo(134.0..148.0, .62, 0, -17), Estilo(98.0..126.0, .6, -8, -10), Estilo(121.0..129.0, .85, -3, -9), Estilo(62.0..80.0, .25, -14, -18), Estilo(110.0..150.0, .7, -7, -6))
/** Una música inventada, pero como las de verdad: cada artista es de un estilo, y cada estilo tiene su ritmo, su fuerza y su sonido. */
internal fun musica(n: Int, seed: Int, sabe: Double = 1.0, solo: Estilo? = null): List<Senda.Cancion> {
    val r = Random(seed); val quien = List(n / 6 + 3) { "artista$it" to (solo ?: ESTILOS[r.nextInt(ESTILOS.size)]) }; fun g(s: Double) = (r.nextDouble() + r.nextDouble() + r.nextDouble() - 1.5) * s
    return List(n) { i ->
        val (a, e) = quien[r.nextInt(quien.size)]; val bpm = e.bpm.start + r.nextDouble() * (e.bpm.endInclusive - e.bpm.start); val dur = 150 + r.nextDouble() * 90
        val an = if (r.nextDouble() < sabe) Mezcla.Ana(mapOf("bpm" to bpm, "conf" to 3.0, "key" to r.nextInt(24), "keyConf" to .5, "energy" to (e.fuerza + g(.12)).coerceIn(.05, 1.0), "bright" to (.5 + g(.2)), "rate" to 5 + g(2.0), "dur" to dur, "e90" to dur - 9,
            "forma" to List(20) { b -> if (b < 10) (e.graves + (e.agudos - e.graves) * b / 9 + g(4.0)).toInt() else (6 + g(3.0)).toInt() })) else null
        Senda.Cancion(Armonia.Pieza("c$i", Mezcla.Perfil(an), a, r.nextDouble()), dur)
    }
}
internal fun conEnergia(vararg e: Double) = e.mapIndexed { i, x -> Senda.Cancion(Armonia.Pieza("c$i", Mezcla.Perfil(null, energia = x), "a$i"), 200.0) }
/** Lo lejos que queda cada canción de la altura que se dibujó en su rato. */
internal fun aparta(l: List<Senda.Puesta>) = l.map { abs(it.tiene - it.quiere) }.average()
internal fun casan(l: List<Senda.Puesta>, por: Map<String, Senda.Cancion>) = (1 until l.size).map { Mezcla.casan(por[l[it - 1].id]!!.p.p, por[l[it].id]!!.p.p) }.average()
internal fun seguidos(l: List<Senda.Puesta>, por: Map<String, Senda.Cancion>) = (1 until l.size).count { i -> (1..2).any { k -> i - k >= 0 && por[l[i].id]!!.p.de(por[l[i - k].id]!!.p) } }

/** Lo que hace falta para dibujarla: la línea fina, su color y qué canción cae en cada sitio. */
private fun dibujo() {
    val m = Senda.FORMAS.first { it.id == "monte" }.curva; val f = Senda.fina(m, 160)
    mira("la línea fina empieza y acaba donde la curva, y no se sale", f.size == 160 && abs(f[0] - m[0]) < 1e-4f && abs(f[159] - m[Senda.PUNTOS - 1]) < 1e-4f && f.all { it in 0f..1f })
    mira("y pasa por donde pasa ella", (0 until 160).all { abs(f[it] - Senda.altura(m, it / 159.0)) < .02 }, (0 until 160).maxOf { abs(f[it] - Senda.altura(m, it / 159.0)) })
    val e = FloatArray(Senda.PUNTOS) { if (it < 24) 0f else 1f }; val g = Senda.fina(e, 200)
    mira("en un escalón no se pasa de largo ni por arriba ni por abajo", g.all { it in 0f..1f } && (1 until 200).all { g[it] >= g[it - 1] - 1e-4f })
    fun rgb(c: Int) = intArrayOf((c shr 16) and 255, (c shr 8) and 255, c and 255)
    val a = rgb(Senda.tinta(0f)); val z = rgb(Senda.tinta(1f)); mira("lo tranquilo es azul y lo movido, naranja", a[2] > a[0] + 80 && z[0] > z[2] + 80, listOf(a.toList(), z.toList()))
    mira("y de uno a otro cambia poco a poco", (0 until 100).all { k -> val x = rgb(Senda.tinta(k / 100f)); val y = rgb(Senda.tinta((k + 1) / 100f)); (0..2).all { abs(x[it] - y[it]) <= 6 } } && Senda.tinta(-3f) == Senda.tinta(0f) && Senda.tinta(9f) == Senda.tinta(1f))
    val l = listOf(0.0 to 100.0, 100.0 to 350.0, 350.0 to 400.0).mapIndexed { i, (x, y) -> Senda.Puesta("c$i", x, y, .5, .5) }
    mira("al tocar la curva, la canción que cae ahí", listOf(0.0, .24, .26, .8, .9, 1.0).map { Senda.cual(l, it) } == listOf(0, 0, 1, 1, 2, 2) && Senda.cual(emptyList(), .5) == -1, listOf(0.0, .24, .26, .8, .9, 1.0).map { Senda.cual(l, it) })
}

fun main() {
    val N = Senda.PUNTOS
    // ---------------------------------------------------------------- la curva
    val plana = FloatArray(N) { .4f }; val rampa = FloatArray(N) { it / (N - 1f) }
    mira("la altura en cada punto sale de los dos de al lado", abs(Senda.altura(rampa, 0.0)) < 1e-6 && abs(Senda.altura(rampa, 1.0) - 1) < 1e-6 && abs(Senda.altura(rampa, .5) - .5) < 1e-6 && abs(Senda.altura(rampa, .123) - .123) < 1e-6 && abs(Senda.altura(plana, .77) - .4) < 1e-6)
    mira("fuera de la curva, la de la punta", abs(Senda.altura(rampa, -3.0)) < 1e-6 && abs(Senda.altura(rampa, 9.0) - 1) < 1e-6)
    mira("la altura media de un rato", abs(Senda.media(rampa, .2, .6) - .4) < .01 && abs(Senda.media(plana, 0.0, 1.0) - .4) < 1e-6 && abs(Senda.media(rampa, .5, .5) - .5) < 1e-6 && abs(Senda.media(rampa, .9, 1.4) - .97) < .03, Senda.media(rampa, .9, 1.4))
    fun escalon(x: FloatArray) = (1 until N).maxOf { abs(x[it] - x[it - 1]) }
    val c = Senda.Pincel(plana).pasa(0f, 0f, 1f, 1f); mira("de lado a lado de un trazo, sin saltarse ningún punto", (0 until N).all { abs(c[it] - rampa[it]) < .02f }, c.toList().take(5))
    val d = Senda.Pincel(plana).pasa(.7f, .9f, .5f, .9f); mira("hacia atrás también: por donde pasa el dedo, la del dedo; y lejos, la que había", (0 until N).all { val x = it / (N - 1f); if (x in .5f..  .7f) abs(d[it] - .9f) < .001f else if (x < .36f || x > .84f) d[it] == .4f else d[it] in .4f..  .9f })
    mira("lo de al lado se dobla hasta juntarse con el dedo, sin escalones", escalon(d) < .16f, r2(escalon(d).toDouble()))
    val e = Senda.Pincel(plana).pasa(.3f, 1.7f, .31f, -2f); mira("el dedo se sale por arriba o por abajo: hasta el borde", e.all { it in 0f..1f } && e.any { it > .9f || it < .1f }, e.filter { it != .4f })
    val hondo = Senda.Pincel(plana).let { p -> for (k in 0..10) p.pasa(.5f, .4f - k * .04f, .5f, .4f - (k + 1) * .04f); p }; val hh = hondo.pasa(.5f, 0f, .5f, 0f); val hf = hondo.acaba()
    mira("un tirón hacia abajo en un solo sitio hunde la curva ahí, y sigue hundida al soltar", hh.min() < .01f && hf.min() < .12f && abs(Senda.altura(hf, .5) - hf.min()) < .02 && escalon(hf) < .1f, r2(hf.min().toDouble()))
    val va = Senda.Pincel(plana); va.pasa(.2f, .9f, .4f, .9f); val vd = va.pasa(.4f, .9f, .4f, .9f); mira("mientras el dedo va, lo que tiene delante ya se dobla hacia él", vd[(N * .42f).toInt() + 1] > .7f && vd[(N * .8f).toInt()] == .4f)
    val ida = Senda.Pincel(plana); ida.pasa(.2f, .9f, .6f, .9f); val vuelta = ida.pasa(.6f, .9f, .6f, .1f); mira("lo que ya ha dibujado no se dobla: se queda donde lo puso", (0 until N).all { val x = it / (N - 1f); if (x in .21f..  .56f) abs(vuelta[it] - .9f) < .001f else true } && abs(Senda.altura(vuelta, .6) - .1) < .1)
    val uno = Senda.Pincel(plana).let { it.pasa(.2f, 1f, .2f, 1f); it.acaba() }; val dos = Senda.Pincel(uno).let { it.pasa(.8f, 0f, .8f, 0f); it.acaba() }; mira("retocar en un sitio no aplana lo que se dibujó en otro", (0 until N / 2).all { dos[it] == uno[it] } && uno.max() > .85f && dos.min() < .15f, listOf(r2(uno.max().toDouble()), r2(dos.min().toDouble())))
    val son = Senda.Pincel(rampa, .4f).let { it.pasa(.1f, 1f, .5f, 1f); it.acaba() }; mira("lo que ya ha sonado no se mueve", (0 until N).all { it / (N - 1f) >= .4f || son[it] == rampa[it] } && Senda.altura(son, .47) > .85, r2(Senda.altura(son, .47)))
    val nada = Senda.Pincel(rampa, .4f).let { it.pasa(.1f, 1f, .3f, 1f); it.acaba() }; mira("y dibujar solo ahí no hace nada", nada.contentEquals(rampa))
    fun quiebros(x: FloatArray) = (1 until N - 1).sumOf { abs(x[it - 1] - 2 * x[it] + x[it + 1]).toDouble() }
    val az = Random(3); val dedo = FloatArray(N) { (.5f + .35f * kotlin.math.sin(it * .22f) + (az.nextFloat() - .5f) * .12f).coerceIn(0f, 1f) }; val lisa = Senda.suave(dedo)
    mira("al soltar se alisa el temblor del dedo", quiebros(lisa) < quiebros(dedo) * .35, listOf(r2(quiebros(dedo)), r2(quiebros(lisa))))
    mira("sin perder lo que se quería dibujar", (0 until N).all { abs(lisa[it] - (.5f + .35f * kotlin.math.sin(it * .22f))) < .1f } && lisa.all { it in 0f..1f })
    val pico = FloatArray(N) { if (it in 20..27) 1f else .1f }; val lp = Senda.suave(pico); mira("un pico dibujado sigue siendo un pico", lp.max() > .9f && lp[5] < .15f && lp[N - 3] < .15f, lp.max()); mira("lo plano, plano", Senda.suave(plana).all { abs(it - .4f) < 1e-4 })
    // ---------------------------------------------------------------- las formas hechas
    val F = Senda.FORMAS; mira("cinco formas hechas, cada una con su nombre", F.size == 5 && F.map { it.id }.toSet().size == 5 && F.all { it.nombre.isNotBlank() && it.curva.size == N && it.curva.all { y -> y in 0f..1f } }, F.map { it.nombre })
    fun f(id: String) = F.first { it.id == id }.curva
    fun picos(x: FloatArray): Int { var n = 0; var sube = true; var alto = x[0]; var bajo = x[0]; for (y in x) { if (sube) { if (y > alto) alto = y; if (y < alto - .15f) { n++; sube = false; bajo = y } } else { if (y < bajo) bajo = y; if (y > bajo + .15f) { sube = true; alto = y } } }; return if (sube && alto > bajo + .15f) n + 1 else n }
    mira("sube, baja, una montaña, dos picos y olas", f("sube").let { it.last() > it.first() + .5f && picos(it) == 1 } && f("baja").let { it.last() < it.first() - .5f } && picos(f("monte")) == 1 && f("monte").let { it.max() > it.last() + .4f && it.max() > it.first() + .4f } && picos(f("dos")) == 2 && picos(f("ola")) >= 3, F.map { it.id to picos(it.curva) })
    // ---------------------------------------------------------------- lo tranquila o movida que es cada una, entre las tuyas
    fun niv(vararg x: Double) = Senda.niveles(conEnergia(*x))
    val u = niv(.60, .65, .70, .75, .80); mira("si todas son movidas, la más tranquila de ellas está abajo y la más movida arriba", u[0] < .1 && u[4] > .9 && (1..4).all { u[it] > u[it - 1] }, u.map { r2(it) })
    val muchas = DoubleArray(100) { if (it < 90) .72 + it * .0006 else .2 + (it - 90) * .004 }; val nm = Senda.niveles(conEnergia(*muchas)); mira("con casi todo reguetón y diez baladas, lo de abajo son las baladas, y el reguetón no pasa por tranquilo", (90 until 100).all { nm[it] < .15 } && (0 until 90).all { nm[it] > .6 }, listOf(r2(nm[90]), r2(nm[99]), r2(nm[0]), r2(nm[89])))
    val iguales = niv(.5, .5, .5, .5); mira("si todas son iguales, en medio", iguales.all { abs(it - .5) < .01 }); val casi = niv(.50, .51, .52, .53); mira("y si casi no se diferencian, no se exagera", casi.max() - casi.min() < .6, casi.map { r2(it) })
    val nd = niv(.2, Double.NaN, .8); mira("la que aún no se ha escuchado, en medio", abs(nd[1] - .5) < .01 && nd[0] < .1 && nd[2] > .9, nd.map { r2(it) })
    // ---------------------------------------------------------------- rellenarla
    val todas = musica(300, 1); val por = todas.associateBy { it.id }; val nivel = Senda.niveles(todas); val dice = todas.indices.associate { todas[it].id to nivel[it] }
    for (x in F) for (h in listOf(1, 3)) { val l = Senda.rellena(todas, x.curva, h * 3600.0, Random(7)); val tot = l.last().b
        val suerte = (1..20).map { k -> val s = todas.shuffled(Random(k)).take(l.size); s.indices.map { i -> abs(dice[s[i].id]!! - l[i].quiere) }.average() }.average(); val alAzar = (1..20).map { k -> val s = todas.shuffled(Random(k)).take(l.size); (1 until s.size).map { Mezcla.casan(s[it - 1].p.p, s[it].p.p) }.average() }.average()
        mira("«${x.nombre}», $h h: sin repetir, seguidas y con lo que dura", l.map { it.id }.toSet().size == l.size && abs(tot - h * 3600) < 150 && l[0].a == 0.0 && (1 until l.size).all { abs(l[it].a - l[it - 1].b) < 1e-6 } && l.all { abs(it.b - it.a - por[it.id]!!.dur) < 1e-6 }, "${l.size} canciones, ${tot.toInt()} s")
        mira("«${x.nombre}», $h h: va por donde se dibujó", aparta(l) < .09 && aparta(l) < suerte / 3 && l.all { abs(it.tiene - dice[it.id]!!) < 1e-9 }, "se aparta ${r2(aparta(l))} (al azar, ${r2(suerte)})")
        mira("«${x.nombre}», $h h: cada una casa con la siguiente", casan(l, por) > alAzar + .12 && seguidos(l, por) == 0, "${r2(casan(l, por))} (al azar, ${r2(alAzar)}), repetidos ${seguidos(l, por)}") }
    val m = f("monte"); val l1 = Senda.rellena(todas, m, 7200.0, Random(7)); val l2 = Senda.rellena(todas, m, 7200.0, Random(7)); val l3 = Senda.rellena(todas, m, 7200.0, Random(8), fuera = l1.map { it.id }.toSet())
    mira("con la misma suerte, lo mismo; «otra» es otra", l1.map { it.id } == l2.map { it.id } && l3.none { x -> l1.any { it.id == x.id } } && aparta(l3) < .12, r2(aparta(l3)))
    // (cambiar un trozo de la curva no cambia lo demás)
    val m2 = m.copyOf(); for (i in N * 2 / 3 until N) m2[i] = .95f; val l4 = Senda.rellena(todas, m2, 7200.0, Random(9), antes = l1); val mitad = l1.filter { it.b < 3600 }
    mira("si se redibuja el final, el principio se queda como estaba", mitad.indices.count { l4[it].id == mitad[it].id } >= mitad.size * .85 && aparta(l4) < .1 && l4.takeLast(5).all { it.tiene > .7 }, "${mitad.indices.count { l4[it].id == mitad[it].id }} de ${mitad.size}, se aparta ${r2(aparta(l4))}")
    // (cambiar una)
    val i = 6; val v1 = Senda.cambia(todas, l1, m, 7200.0, i, emptySet()); val v2 = Senda.cambia(todas, v1, m, 7200.0, i, setOf(l1[i].id))
    mira("cambiar una deja las demás en su sitio y pone otra que pega ahí", v1.size == l1.size && v1.indices.all { it == i || v1[it].id == l1[it].id } && v1[i].id != l1[i].id && v1.map { it.id }.toSet().size == v1.size && abs(v1[i].tiene - v1[i].quiere) < .2 && abs(v1.last().b - v1.sumOf { por[it.id]!!.dur }) < 1e-6, r2(abs(v1[i].tiene - v1[i].quiere)))
    mira("y otra vez, otra", v2[i].id != v1[i].id && v2[i].id != l1[i].id && abs(v2[i].tiene - v2[i].quiere) < .25)
    // ---------------------------------------------------------------- con poca música, y con mucha
    val pocas = conEnergia(.9, .2, .5, .35, .75); val p5 = Senda.rellena(pocas, f("sube"), 3 * 3600.0, Random(1)); mira("con cinco canciones y tres horas, las cinco, una vez y en su orden", p5.map { it.id } == listOf("c1", "c3", "c2", "c4", "c0"), p5.map { it.id })
    mira("cuánto da de sí tu música", abs(Senda.cabe(pocas) - 1000.0) < 1e-6 && Senda.cabe(emptyList()) == 0.0); mira("sin canciones, nada", Senda.rellena(emptyList(), m, 3600.0, Random(1)).isEmpty() && Senda.rellena(pocas, m, 0.0, Random(1)).isEmpty())
    val una = Senda.rellena(conEnergia(.4), m, 3600.0, Random(1)); mira("con una, esa", una.size == 1 && Senda.cambia(conEnergia(.4), una, m, 3600.0, 0, emptySet()).map { it.id } == listOf("c0"))
    val sinSaber = musica(200, 5, sabe = .4); val ls = Senda.rellena(sinSaber, f("sube"), 7200.0, Random(2)); val sabidas = ls.count { x -> !sinSaber.first { it.id == x.id }.p.p.energia.isNaN() }; mira("si hay muchas sin escuchar aún, van delante las que ya sabe cómo son", sabidas >= ls.size * .9 && aparta(ls) < .13, "$sabidas de ${ls.size}, se aparta ${r2(aparta(ls))}")
    val soloRegueton = musica(150, 6, solo = ESTILOS[0]); val lr = Senda.rellena(soloRegueton, f("monte"), 7200.0, Random(4)); mira("con una música toda del mismo estilo también sube y baja", aparta(lr) < .1 && lr.maxOf { it.tiene } - lr.minOf { it.tiene } > .5, "se aparta ${r2(aparta(lr))}, de ${r2(lr.minOf { it.tiene })} a ${r2(lr.maxOf { it.tiene })}")
    val enorme = musica(6000, 11); Senda.rellena(enorme, m, 3600.0, Random(1)); val t0 = System.nanoTime(); val lg = Senda.rellena(enorme, m, 4 * 3600.0, Random(1)); val ms = (System.nanoTime() - t0) / 1e6; mira("con seis mil canciones y cuatro horas, sin esperar", ms < 700 && aparta(lg) < .06, "${ms.toInt()} ms, ${lg.size} canciones, se aparta ${r2(aparta(lg))}")
    // (lo que apetece también cuenta: entre dos que van igual de bien, la que más te gusta)
    val gusto = List(60) { k -> Senda.Cancion(Armonia.Pieza("g$k", Mezcla.Perfil(null, energia = .3 + (k % 6) * .1), "a$k", if (k < 30) 1.0 else 0.0), 200.0) }; val lgu = Senda.rellena(gusto, f("sube"), 15 * 200.0, Random(3)); mira("entre las que van igual de bien, las que más te gustan", lgu.count { it.id.drop(1).toInt() < 30 } >= lgu.size * .8, "${lgu.count { it.id.drop(1).toInt() < 30 }} de ${lgu.size}")
    // ---------------------------------------------------------------- con la noche ya empezada: lo que ha sonado no se toca, y lo que queda sigue la curva nueva
    val van3 = l1.take(9); val otraIdea = m.copyOf(); for (k in 0 until N) if (k / (N - 1.0) > l1[8].b / 7200) otraIdea[k] = .08f
    val r1 = Senda.rellena(todas, otraIdea, 7200.0, Random(5), hechas = van3); val resto = r1.drop(9)
    mira("si ya va por la novena, las nueve se quedan y lo que queda sigue lo dibujado ahora", r1.take(9).map { it.id } == van3.map { it.id } && r1.map { it.id }.toSet().size == r1.size && abs(r1.last().b - 7200) < 150 && aparta(resto.drop(1)) < .12 && resto.all { it.tiene < .45 }, "se aparta ${r2(aparta(resto))}")
    // (bajar de golpe de lo más movido a lo más tranquilo no casa nunca del todo: se mira entre las que van a esa altura)
    val ahora = por[van3.last().id]!!
    fun casa(id: String) = Mezcla.casan(ahora.p.p, por[id]!!.p.p)
    val iguales9 = todas.filter { x -> van3.none { it.id == x.id } && abs(dice[x.id]!! - resto[0].quiere) < .15 }.map { casa(it.id) }.sortedDescending()
    mira("y la primera de lo nuevo es de las que mejor casan con la que está sonando", casa(resto[0].id) >= iguales9[iguales9.size / 4] && !ahora.p.de(por[resto[0].id]!!.p), "${r2(casa(resto[0].id))}; de ${iguales9.size}, la mejor ${r2(iguales9[0])}, la del medio ${r2(iguales9[iguales9.size / 2])}")
    val fueraDe = Senda.rellena(todas, otraIdea, 7200.0, Random(5), hechas = van3 + Senda.Puesta("de otro sitio", van3.last().b, van3.last().b + 180, .5, .5)); mira("una que ya no está en tu música no lo estropea", fueraDe.size > 12 && fueraDe.none { it.id == "de otro sitio" } && fueraDe.map { it.id }.toSet().size == fueraDe.size)
    val yaEsta = Senda.rellena(todas, m, 1500.0, Random(5), hechas = van3); mira("si se acorta por debajo de lo que ya ha sonado, no se añade nada", yaEsta.map { it.id } == van3.map { it.id }, yaEsta.size)
    // ---------------------------------------------------------------- las horas de abajo y el nombre
    val tz = java.util.TimeZone.getTimeZone("Europe/Madrid"); fun ms(s: String) = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").also { it.timeZone = tz }.parse(s).time
    val h3 = Senda.horas(ms("2026-12-28 21:20"), 3 * 3600.0, tz); mira("tres horas desde las 21:20: 22:00, 23:00 y 0:00, cada una en su sitio", h3.map { it.dice } == listOf("22:00", "23:00", "0:00") && abs(h3[0].x - 40 / 180f) < .002f && abs(h3[2].x - 160 / 180f) < .002f, h3.map { it.dice + " " + r2(it.x.toDouble()) })
    val h1 = Senda.horas(ms("2026-12-28 21:10"), 3600.0, tz); mira("en una hora, cada cuarto", h1.map { it.dice } == listOf("21:30", "21:45", "22:00"), h1.map { it.dice })
    val h8 = Senda.horas(ms("2026-12-28 22:00"), 8 * 3600.0, tz); mira("con muchas horas, de dos en dos: nunca más de cinco", h8.size in 2..5 && h8.all { it.dice.endsWith(":00") }, h8.map { it.dice })
    mira("las de las puntas se quitan: no caben", (0 until 60 step 7).all { k -> Senda.horas(ms("2026-12-28 21:00") + k * 60_000L, 2 * 3600.0, tz).all { it.x >= .1f && it.x <= .9f } })
    mira("en dos horas, cada media; y la noche en que se adelanta el reloj, sin las que no existen", Senda.horas(ms("2026-12-28 21:00"), 2 * 3600.0, tz).map { it.dice } == listOf("21:30", "22:00", "22:30") && Senda.horas(ms("2027-03-28 01:30"), 2 * 3600.0, tz).map { it.dice } == listOf("3:00", "3:30", "4:00"), Senda.horas(ms("2027-03-28 01:30"), 2 * 3600.0, tz).map { it.dice })
    mira("de noche es tu noche, y a otras horas, lo que sea", listOf(23 to "noche", 3 to "noche", 9 to "mañana", 16 to "tarde", 20 to "noche").all { (h, d) -> Senda.rato(h) == d }, (0..23).map { Senda.rato(it) }.distinct())
    // ---------------------------------------------------------------- el cielo de esas horas
    fun claro(c: Int) = (((c shr 16) and 255) * .3 + ((c shr 8) and 255) * .59 + (c and 255) * .11) / 255
    fun rojo(c: Int) = ((c shr 16) and 255) - (c and 255)
    val dic = ms("2026-12-28 12:00"); val jun = ms("2027-06-21 12:00"); val (sd, pd) = Cielo.sol(dic, tz); val (sj, pj) = Cielo.sol(jun, tz)
    mira("en Madrid, en diciembre el sol se va sobre las seis y en junio sobre las nueve y media", pd in 17.0..18.6 && sd in 7.7..9.1 && pj in 20.8..22.2 && sj in 5.8..7.3, listOf(sd, pd, sj, pj).map { r2(it) })
    val ar = Cielo.sol(dic, java.util.TimeZone.getTimeZone("America/Santiago")); val ca = Cielo.sol(dic, java.util.TimeZone.getTimeZone("America/Caracas")); mira("en el sur, al revés; y cerca del ecuador, casi igual todo el año", ar.second - ar.first > 13.5 && ca.second - ca.first in 11.0..12.6, listOf(r2(ar.second - ar.first), r2(ca.second - ca.first)))
    val noche = Cielo.de(23.5, sd, pd); val dia = Cielo.de(13.0, sd, pd); val puesta = Cielo.de(pd, sd, pd)
    mira("de noche está oscuro y con estrellas; de día, azul y sin ellas; y al ponerse el sol, abajo es naranja", claro(noche.arriba) < .12 && claro(noche.abajo) < .2 && noche.estrellas > .95f && dia.estrellas == 0f && claro(dia.arriba) > claro(noche.arriba) + .1 && rojo(dia.abajo) < -40 && rojo(puesta.abajo) > 40 && puesta.estrellas < .3f,
        listOf(noche, puesta, dia).map { Integer.toHexString(it.arriba) + "/" + Integer.toHexString(it.abajo) + " " + it.estrellas })
    mira("y cambia poco a poco, también al pasar la medianoche", (0 until 24 * 60 step 5).all { k -> val a = Cielo.de(k / 60.0, sd, pd); val b = Cielo.de((k + 5) / 60.0 % 24, sd, pd); listOf(16, 8, 0).all { q -> abs(((a.arriba shr q) and 255) - ((b.arriba shr q) and 255)) < 14 && abs(((a.abajo shr q) and 255) - ((b.abajo shr q) and 255)) < 22 } && abs(a.estrellas - b.estrellas) < .12f })
    mira("la hora del día de un momento", abs(Cielo.hora(ms("2026-12-28 21:30"), tz) - 21.5) < .001 && abs(Cielo.hora(ms("2026-12-28 00:15"), tz) - .25) < .001)
    marcha(); frases(); dibujo()
    println(if (mal == 0) "\nTODO BIEN: $van de $van" else "\nMAL: $mal de $van"); System.exit(if (mal == 0) 0 else 1)
}
