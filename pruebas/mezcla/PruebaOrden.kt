// 6.2 · Prueba en el ordenador del orden de las mezclas (Armonia.kt) y del plan de cada cambio (Mezcla.kt).
// 9.0 beta 2 · Y de la cuenta que dice si dos canciones casan (Mezcla.casan), que es la misma en la radio, la ruleta, «Más como
// esta», las mezclas, «Todo mi Órbita» y la Mezcla de DJ.
// Uso: pruebas/mezcla/orden.sh
import kotlin.math.abs
import kotlin.random.Random

// (lo poco de la app que usa Mezcla.kt, de mentira)
object Prefs {
    val m = HashMap<String, Any?>()
    fun bool(k: String, d: Boolean): Boolean = (m[k] as? Boolean) ?: d
    fun num(k: String, d: Double): Double = (m[k] as? Number)?.toDouble() ?: d
    fun get(k: String): Any? = m[k]
    fun str(k: String, d: String): String = (m[k] as? String) ?: d
}
object Json {
    @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>
    fun s(v: Any?): String = v?.toString() ?: ""
}

var fails = 0
fun check(name: String, ok: Boolean, info: String) { println((if (ok) "BIEN  " else "MAL   ") + name + "  " + info); if (!ok) fails++ }

/** El orden de antes (arrangeArc de la 6.1). */
fun antes(ps: List<Armonia.Pieza>): List<String> = Armonia.forma(ps, "arco").map { ps[it].id }

class Medida(val tono: Double, val dj: Double, val choques: Int, val artista: Int, val forma: Double)   // (choques: las que van al mismo ritmo y no pueden ir juntas porque sus tonos chocan)
fun medir(ord: List<String>, ps: List<Armonia.Pieza>, forma: String): Medida {
    val by = ps.associateBy { it.id }; val o = ord.map { by[it]!! }
    var t = 0.0; var dj = 0; var ch = 0; var ar = 0
    for (i in 0 until o.size - 1) {
        val k = Mezcla.keyCompat(o[i].p.tono, o[i + 1].p.tono); t += k
        if (Mezcla.lejos(o[i].p, o[i + 1].p) <= 0.08) { if (k > 0.0) dj++ else ch++ }
        if (o[i].artist == o[i + 1].artist) ar++
    }
    val tgt = Armonia.forma(ps, forma).map { ps[it].e ?: 0.5 }
    var dev = 0.0; for (i in o.indices) dev += abs((o[i].e ?: 0.5) - tgt[i])
    return Medida(t / (o.size - 1), dj.toDouble() / (o.size - 1), ch, ar, dev / o.size)
}

fun biblioteca(n: Int, seed: Int): List<Armonia.Pieza> {
    val r = Random(seed)
    val artists = (1..(n / 3 + 2)).map { "artista$it" }
    return (0 until n).map { i ->
        val bpm = listOf(92.0, 96.0, 100.0, 105.0, 120.0, 124.0, 126.0, 128.0, 140.0, 174.0)[r.nextInt(10)] * (0.98 + r.nextDouble() * 0.04)
        val e = 0.15 + r.nextDouble() * 0.8
        Armonia.Pieza("c$i", Mezcla.Perfil(null, bpm = bpm, conf = 3.0, tono = r.nextInt(24), energia = e), artists[r.nextInt(artists.size)])
    }
}

/** Una música inventada, pero como las de verdad: cada artista es de un estilo, y cada estilo tiene su ritmo, su fuerza y su sonido. */
class Estilo(val nombre: String, val bpm: ClosedFloatingPointRange<Double>, val fuerza: Double, val graves: Int, val agudos: Int)
val ESTILOS = listOf(Estilo("reguetón", 88.0..100.0, .75, -2, -14), Estilo("trap", 134.0..148.0, .62, 0, -17), Estilo("pop", 98.0..126.0, .6, -8, -10), Estilo("electrónica", 121.0..129.0, .85, -3, -9), Estilo("balada", 62.0..80.0, .25, -14, -18), Estilo("rock", 108.0..150.0, .8, -10, -7))
fun discoteca(n: Int, seed: Int, analizadas: Double = 1.0, sabe: Double = .8): List<Armonia.Pieza> {
    val r = Random(seed); val quien = List(n / 6 + 3) { i -> Triple("artista$i", ESTILOS[r.nextInt(ESTILOS.size)], r.nextDouble() < sabe) }
    return List(n) { i ->
        val (a, e, dice) = quien[r.nextInt(quien.size)]; fun g(s: Double) = (r.nextDouble() + r.nextDouble() + r.nextDouble() - 1.5) * s
        val bpm = e.bpm.start + r.nextDouble() * (e.bpm.endInclusive - e.bpm.start); val dur = 150 + r.nextDouble() * 90
        val an = if (r.nextDouble() < analizadas) Mezcla.Ana(mapOf("bpm" to bpm, "conf" to 3.0, "key" to r.nextInt(24), "keyConf" to .5, "energy" to (e.fuerza + g(.12)).coerceIn(.05, 1.0), "bright" to (.5 + g(.2)), "rate" to 5 + g(2.0), "dur" to dur, "outroEnd" to dur - .5,
            "forma" to List(20) { b -> if (b < 10) (e.graves + (e.agudos - e.graves) * b / 9 + g(4.0)).toInt() else (6 + g(3.0)).toInt() }, "voz" to listOf(if (r.nextBoolean()) 0 else 150, (dur * 10).toInt() - (if (r.nextBoolean()) 5 else 200)))) else null
        Armonia.Pieza("t$i", Mezcla.Perfil(an, if (dice) setOf(e.nombre) else emptySet()), a, r.nextDouble())
    }
}
/** Lo que casan, de media, las que van seguidas (y de cada cien pasos, en cuántos van al mismo ritmo y no chocan). */
fun casanSeguidas(o: List<Armonia.Pieza>): Double = o.zipWithNext { a, b -> Mezcla.casan(a.p, b.p) }.average()
fun deDj(o: List<Armonia.Pieza>): Double = 100 * o.zipWithNext { a, b -> if (Mezcla.lejos(a.p, b.p) <= .08 && Mezcla.keyCompat(a.p.tono, b.p.tono) >= .35) 1.0 else 0.0 }.average()

/** 9.0 beta 2 · Si dos canciones casan. */
fun siCasan() {
    fun forma(graves: Int, agudos: Int) = List(20) { if (it < 10) graves + (agudos - graves) * it / 9 else 6 }
    fun ana(bpm: Double = 100.0, key: Int = 0, e: Double = .6, fo: List<Int>? = forma(-3, -14), voz: List<Int>? = null, conf: Double = 3.0) = Mezcla.Ana(mapOf("bpm" to bpm, "conf" to conf, "key" to key, "keyConf" to .5, "energy" to e, "bright" to .5, "rate" to 5.0, "dur" to 200.0, "introStart" to 0.0, "outroEnd" to 199.0) + (if (fo != null) mapOf("forma" to fo) else emptyMap()) + (if (voz != null) mapOf("voz" to voz) else emptyMap()))
    fun p(bpm: Double = 100.0, key: Int = 0, e: Double = .6, g: Set<String> = emptySet(), fo: List<Int>? = forma(-3, -14), voz: List<Int>? = null, conf: Double = 3.0) = Mezcla.Perfil(ana(bpm, key, e, fo, voz, conf), g)
    fun n(x: Double) = "%.2f".format(x)
    val yo = p(g = setOf("pop"))
    check("casan: una consigo misma, casi un 1", Mezcla.casan(yo, yo) > .93, n(Mezcla.casan(yo, yo)))
    val r = listOf(100.0, 102.0, 106.0, 112.0, 125.0, 140.0).map { Mezcla.casan(yo, p(it)) }
    check("casan: cuanto más cerca el ritmo, mejor", r.zipWithNext().all { (a, b) -> a > b }, r.joinToString(" ") { n(it) })
    val oct = listOf(140.0 to 70.0, 171.0 to 85.5, 139.0 to 71.0, 140.0 to 142.0, 68.0 to 138.0).map { (a, b) -> Mezcla.lejos(p(a), p(b)) }
    check("casan: el doble y la mitad son el mismo ritmo (también justo en el borde: 140 y 142, 139 y 71)", oct.all { it < .03 }, oct.joinToString(" ") { n(it) })
    val t = listOf(0, 7, 2, 6).map { Mezcla.casan(yo, p(key = it)) }; val tl = listOf(0, 6).map { Mezcla.casan(yo, p(145.0, it)) }
    check("casan: el mismo tono, luego el de al lado, luego a dos pasos y al final los que chocan", t.zipWithNext().all { (a, b) -> a > b }, t.joinToString(" ") { n(it) })
    check("casan: si los ritmos no cuadran no van a sonar a la vez, y el tono cuenta menos", tl[0] - tl[1] < (t[0] - t[3]) * .7 && tl[0] > tl[1], "${n(tl[0] - tl[1])} contra ${n(t[0] - t[3])}")
    check("casan: si se puede mover medio tono, los que casan así valen casi igual", Mezcla.casan(yo, p(key = 6), true) > Mezcla.casan(yo, p(key = 6)) + .05 && Mezcla.casan(yo, p(key = 6), true) < Mezcla.casan(yo, p(key = 7), true) + 1e-9, "")
    check("casan: con el mismo ritmo y tono, la que suena parecido", Mezcla.casan(yo, p(fo = forma(-4, -13))) > Mezcla.casan(yo, p(fo = forma(-16, -4))) + .1, "")
    val g = listOf(setOf("pop", "indie"), emptySet(), setOf("metal")).map { Mezcla.casan(yo, p(g = it)) }
    check("casan: del mismo estilo, mejor que sin saberlo; y sin saberlo, mejor que de otro", g[0] > g[1] && g[1] > g[2], g.joinToString(" ") { n(it) })
    val sube = Mezcla.casan(p(e = .4), p(e = .8)); val baja = Mezcla.casan(p(e = .8), p(e = .4))
    check("casan: caer de golpe es peor que subir", sube > baja + .1, "${n(sube)} y ${n(baja)}")
    val cantan = Mezcla.casan(p(voz = listOf(0, 1990)), p(voz = listOf(0, 1900))); val espera = Mezcla.casan(p(voz = listOf(0, 1990)), p(voz = listOf(200, 1900)))
    check("casan: si la que se va acaba cantando, mejor una que no empiece cantando", espera > cantan, "${n(espera)} y ${n(cantan)}")
    val nada = Mezcla.Perfil(null); val bien = Mezcla.casan(yo, p(101.0, 7)); val mal = Mezcla.casan(yo, p(140.0, 6, .1, setOf("metal"), forma(-18, -3))); val noSe = Mezcla.casan(yo, nada)
    check("casan: de la que aún no ha oído, ni bien ni mal", noSe < bien && noSe > mal && Mezcla.casan(nada, nada) in .2.. .6, "bien ${n(bien)}, sin saber ${n(noSe)}, mal ${n(mal)}")
    val az = Random(5); val raras = List(400) { Mezcla.Perfil(if (az.nextInt(5) == 0) null else ana(az.nextDouble() * 220, az.nextInt(-1, 24), az.nextDouble(), if (az.nextBoolean()) List(20) { az.nextInt(-36, 20) } else null, if (az.nextBoolean()) listOf(0, az.nextInt(1, 2000)) else null, az.nextDouble() * 4), if (az.nextBoolean()) emptySet() else setOf(ESTILOS[az.nextInt(6)].nombre)) }
    val notas = raras.flatMap { a -> raras.map { b -> Mezcla.casan(a, b, az.nextBoolean()) } }
    check("casan: siempre de 0 a 1, se sepa lo que se sepa", notas.all { it in 0.0..1.0 } && notas.max() - notas.min() > .6, "de ${n(notas.min())} a ${n(notas.max())}")
    val muchas = discoteca(5000, 1); repeat(4) { muchas.sumOf { Mezcla.casan(muchas[0].p, it.p) } }; val t0 = System.nanoTime(); repeat(10) { k -> muchas.sumOf { Mezcla.casan(muchas[k].p, it.p) } }; val ms = (System.nanoTime() - t0) / 1e7
    check("casan: comparar una con 5000 no se nota", ms < 8, "${n(ms)} ms")
    // (las del mismo artista, entre las primeras: es de su estilo y suena como lo suyo)
    val dis = discoteca(400, 9); var bienPuestas = 0; val azar = Random(1)
    repeat(60) { val x = dis[azar.nextInt(dis.size)]; val top = dis.filter { it !== x }.sortedByDescending { Mezcla.casan(x.p, it.p) }.take(10); val es = x.p.generos.firstOrNull(); if (es == null || top.count { es in it.p.generos || it.p.generos.isEmpty() } >= 8) bienPuestas++ }
    check("casan: las diez que mejor le van a una son de su estilo", bienPuestas >= 55, "$bienPuestas de 60")
}

/** 9.0 beta 2 · Lo que viene detrás (la radio, la ruleta, «Más como esta») y la vuelta entera («Todo mi Órbita»). */
fun loQueViene() {
    fun n(x: Double) = "%.2f".format(x)
    var c0 = 0.0; var c1 = 0.0; var g1 = 0.0; var mal = 0; var rep = 0; val N = 60
    for (k in 0 until N) {
        val d = discoteca(300, 50 + k); val de = d[0]; val otras = d.drop(1)
        val o = Armonia.cadena(otras, de, 8, Random(k)); if (o.size != 8 || o.toSet().size != 8 || de in o) mal++
        if ((listOf(de) + o).windowed(4).any { w -> w.map { it.artist }.toSet().size < 4 }) rep++
        // (como hasta ahora: las ocho que mejor van con la que suena, aunque entre ellas no peguen)
        val viejas = otras.sortedByDescending { it.gusto + 1.3 * Mezcla.casan(de.p, it.p) }.distinctBy { it.artist }.take(8)
        c0 += casanSeguidas(listOf(de) + viejas); c1 += casanSeguidas(listOf(de) + o); g1 += o.map { it.gusto }.average()
    }
    check("lo que viene: ocho, distintas y sin la que suena", mal == 0, "$mal mal")
    check("lo que viene: cada una casa con la de antes, no solo con la que suena ahora", c1 / N > c0 / N + .05, "${n(c0 / N)} → ${n(c1 / N)}")
    check("lo que viene: nadie se repite en cuatro seguidas", rep == 0, "$rep de $N")
    check("lo que viene: y siguen siendo de las que te gustan", g1 / N > .6, "gusto medio ${n(g1 / N)} (al azar, 0,50)")
    val pocas = discoteca(5, 3); check("lo que viene: con pocas canciones, las que haya", Armonia.cadena(pocas.drop(1), pocas[0], 8, Random(1)).size == 4 && Armonia.cadena(emptyList(), pocas[0], 8, Random(1)).isEmpty() && Armonia.cadena(pocas, null, 3, Random(1)).size == 3, "")

    val muchas = discoteca(5000, 21); repeat(3) { Armonia.cadena(muchas, muchas[it], 6, Random(it)) }; val tc = System.nanoTime(); var cm = 0.0; repeat(10) { cm += casanSeguidas(listOf(muchas[it]) + Armonia.cadena(muchas.drop(10), muchas[it], 6, Random(it))) / 10 }; val msc = (System.nanoTime() - tc) / 1e7
    check("lo que viene: con 5000 canciones no se nota, y casan igual de bien", msc < 25 && cm > .85, "${n(msc)} ms, casan ${n(cm)}")

    var v0 = 0.0; var v1 = 0.0; var dj0 = 0.0; var dj1 = 0.0; var falta = 0; var seguidas = 0; var pasos = 0; var ms = 0L; var peor = 0.0
    for (k in 0 until 20) {
        val d = discoteca(if (k < 12) 60 + 28 * k else 420 + 80 * k, 200 + k, .95); val r = Random(k); val t0 = System.nanoTime(); val o = Armonia.vuelta(d, k % d.size, r).map { d[it] }; ms = maxOf(ms, (System.nanoTime() - t0) / 1_000_000)
        if (o.toSet().size != d.size || o.size != d.size || o[0] !== d[k % d.size]) falta++
        val az = d.shuffled(r); v0 += casanSeguidas(az); v1 += casanSeguidas(o); dj0 += deDj(az); dj1 += deDj(o)
        seguidas += o.windowed(3).count { w -> w[0].artist == w[1].artist || w[1].artist == w[2].artist || w[0].artist == w[2].artist }; pasos += o.size
        // (que lo que no pega con nada no se quede todo junto para el final; las que no ha oído aún sí pueden acabar ahí)
        val dt = discoteca(d.size, 600 + k); val ot = Armonia.vuelta(dt, 0, r).map { dt[it] }; peor = maxOf(peor, casanSeguidas(ot) - casanSeguidas(ot.takeLast(ot.size / 5)))
    }
    check("la vuelta entera: están todas, una vez cada una, y empieza por la que se pide", falta == 0, "$falta mal")
    check("la vuelta entera: casan mucho mejor que al azar", v1 / 20 > v0 / 20 + .25 && dj1 > 2.5 * dj0, "${n(v0 / 20)} → ${n(v1 / 20)} · al mismo ritmo y sin chocar, de cada cien cambios ${"%.0f".format(dj0 / 20)} → ${"%.0f".format(dj1 / 20)}")
    check("la vuelta entera: el final casa como el principio (no se deja lo difícil para el último)", peor < .13, "el último quinto, como mucho ${n(peor)} peor")
    check("la vuelta entera: casi nunca el mismo artista en tres seguidas", seguidas < pasos / 100, "$seguidas de $pasos")
    val miles = discoteca(4000, 77); val t0 = System.nanoTime(); val om = Armonia.vuelta(miles, 0, Random(1)); val tm = (System.nanoTime() - t0) / 1_000_000
    check("la vuelta entera: 4000 canciones no tardan", om.toSet().size == 4000 && tm < 900, "$tm ms · casan ${n(casanSeguidas(om.map { miles[it] }))}")
    // (una canción nueva en una vuelta a medias: donde mejor casa, y nunca entre las que ya han sonado)
    val dn = discoteca(200, 31); val yaPuesta = Armonia.vuelta(dn.take(150), 0, Random(2)).map { dn[it] }; var dentro = 0.0; var alAzar = 0.0; var fuera = 0; val rn = Random(4)
    fun une(x: Armonia.Pieza, j: Int): Double = Mezcla.casan(yaPuesta[j - 1].p, x.p) + Mezcla.casan(x.p, yaPuesta[j].p)
    for (x in dn.drop(150)) {
        val i = Armonia.donde(yaPuesta, x, 40, rn); if (i !in 40..150) fuera++
        dentro += une(x, i.coerceIn(1, 149)) / 100; alAzar += une(x, rn.nextInt(40, 150)) / 100
    }
    check("la vuelta entera: una canción nueva entra donde casa, sin tocar lo que ya ha sonado", fuera == 0 && dentro > alAzar + .25 && Armonia.donde(emptyList(), dn[0], 0, rn) == 0 && Armonia.donde(yaPuesta, dn[199], 150, rn) == 150, "al azar ${n(alAzar)}, así ${n(dentro)}")
    val e = om.map { miles[it].p.energia }; val media = e.average(); val olas = e.windowed(5, 5) { it.average() }.zipWithNext().count { (a, b) -> (a - media) * (b - media) < 0 }
    check("la vuelta entera: la energía va y viene, no todas las tranquilas juntas", olas > 60, "cruza la media $olas veces")
}

fun main() {
    siCasan(); loQueViene()
    // ---- 1 · el orden de las mezclas, en 200 mezclas de prueba de 8 a 24 canciones
    var a0 = 0.0; var a1 = 0.0; var d0 = 0.0; var d1 = 0.0; var c0 = 0; var c1 = 0; var r0 = 0; var r1 = 0; var f0 = 0.0; var f1 = 0.0; var ms = 0L; var same = true; var all = true
    val N = 200
    for (k in 0 until N) {
        val n = 8 + k % 17
        val ps = biblioteca(n, k)
        val old = antes(ps)
        val t0 = System.nanoTime()
        val new = Armonia.ordenar(ps, "arco", k.toLong())
        ms += (System.nanoTime() - t0) / 1_000_000
        if (new != Armonia.ordenar(ps, "arco", k.toLong())) same = false
        if (new.sorted() != ps.map { it.id }.sorted()) all = false
        val mo = medir(old, ps, "arco"); val mn = medir(new, ps, "arco")
        a0 += mo.tono; a1 += mn.tono; d0 += mo.dj; d1 += mn.dj; c0 += mo.choques; c1 += mn.choques; r0 += mo.artista; r1 += mn.artista; f0 += mo.forma; f1 += mn.forma
    }
    println(String.format("      antes: tono %.2f · pasos de DJ %.0f %% · choques de tono %d · mismo artista seguido %d · desvío del arco %.3f", a0 / N, 100 * d0 / N, c0, r0, f0 / N))
    println(String.format("      ahora: tono %.2f · pasos de DJ %.0f %% · choques de tono %d · mismo artista seguido %d · desvío del arco %.3f · %d ms en total", a1 / N, 100 * d1 / N, c1, r1, f1 / N, ms))
    check("están todas, y con la misma semilla sale lo mismo", all && same, "")
    check("casan mejor de tono", a1 / N > a0 / N + 0.15, String.format("%.2f → %.2f · al mismo ritmo y chocando %d → %d", a0 / N, a1 / N, c0, c1))
    check("muchos más pasos se pueden mezclar como un DJ (ritmo y tono)", d1 > d0 * 4, String.format("%.0f %% → %.0f %%", 100 * d0 / N, 100 * d1 / N))
    check("menos veces el mismo artista seguido", r1 < r0 / 3 + 1, "$r0 → $r1")
    check("la energía sigue el arco (sube y al final baja)", f1 / N < 0.12, String.format("desvío medio %.3f (antes %.3f)", f1 / N, f0 / N))
    check("rápido", ms < 4000, "$ms ms para $N mezclas")
    // baja y sube: la energía va de verdad en esa dirección
    run {
        val ps = biblioteca(16, 7)
        val by = ps.associateBy { it.id }
        fun tend(o: List<String>): Double { val e = o.map { by[it]!!.e!! }; val h = e.size / 2; return e.takeLast(h).average() - e.take(h).average() }
        val dn = tend(Armonia.ordenar(ps, "baja", 1)); val up = tend(Armonia.ordenar(ps, "sube", 1))
        check("«algo tranquilo» acaba más tranquila y «algo con marcha» acaba con más marcha", dn < -0.2 && up > 0.2, String.format("baja %.2f · sube %.2f", dn, up))
    }
    // sin saber la energía: igual ordena por tono y ritmo
    run {
        var dj0 = 0.0; var dj1 = 0.0; var ok = true
        for (k in 0 until 50) {
            val q = biblioteca(14, 100 + k).map { Armonia.Pieza(it.id, Mezcla.Perfil(null, bpm = Math.exp(it.p.lb), conf = 3.0, tono = it.p.tono), it.artist) }
            val o = Armonia.ordenar(q, "arco", k.toLong()); if (o.size != 14) ok = false
            dj0 += medir(q.shuffled(Random(k)).map { it.id }, q, "arco").dj / 50; dj1 += medir(o, q, "arco").dj / 50
        }
        check("sin saber la energía, igual casan de ritmo y de tono", ok && dj1 > dj0 * 4, "de cada cien pasos, como un DJ: al azar ${"%.0f".format(100 * dj0)}, ordenadas ${"%.0f".format(100 * dj1)}")
    }

    // una mezcla muy larga (200 canciones) no tarda
    run {
        val ps = biblioteca(200, 3); val t0 = System.nanoTime()
        val o = Armonia.ordenar(ps, "arco", 3); val t = (System.nanoTime() - t0) / 1_000_000
        check("200 canciones: están todas y no tarda", o.sorted() == ps.map { it.id }.sorted() && t < 1500, "$t ms")
    }

    // ---- 2 · el plan de cada cambio (Mezcla.fade). 9.0 · La que se va suena siempre hasta su final (o hasta que ella sola se apaga)
    fun ana(bpm: Double, key: Int, dur: Double = 200.0, conf: Double = 4.0, sure: Double = 0.5, otros: Map<String, Any?> = emptyMap()) = Mezcla.Ana(mapOf("dur" to dur, "introStart" to 0.2, "outroEnd" to dur - 0.5,
        "fadeStart" to dur - 0.5, "bpm" to bpm, "conf" to conf, "gridIn" to 0.25, "gridOut" to dur - 19.75, "downIn" to 0.25, "downOut" to dur - 19.75, "barSure" to sure, "key" to key, "keyConf" to 0.5, "rms" to -12.0) + otros)
    fun f(a: Mezcla.Ana, b: Mezcla.Ana, estilo: String = "auto", largas: Boolean = false, seed: Int = 0, aire: Mezcla.Aire = Mezcla.Aire.NADA, aireB: Mezcla.Aire = aire, previo: Int = 0) =
        Mezcla.fade(a, b, a.dur, false, estilo, 8.0, false, largas, seed, aire = aire, aireB = aireB, previo = previo)
    val a120 = ana(120.0, 0); val ultimo = 198.25   // (el último «uno» de una de 120: 180,25 + 9 compases de 2 s; a la mezcla se le suma lo que suena la nueva antes de su primer «uno», 0,25 s)
    val on = f(a120, ana(112.0, 0), largas = true)
    check("larga: 32 compases si casan de tono y el ritmo es claro, y los graves cambian a la mitad", on.style == 2 && abs(on.xf - 64) < 0.3 && abs(on.mark - 32) < 0.3 && abs(on.rate - 120 / 112.0) < 1e-6 && abs(on.at + on.xf - ultimo) < 0.01, "xf ${on.xf} cambio ${on.mark} velocidad ${on.rate}")
    val mid = f(a120, ana(112.0, 2), largas = true)
    check("larga: 16 compases si el tono no casa del todo", mid.style == 2 && abs(mid.xf - 32) < 0.3, "xf ${mid.xf} (tono ${Mezcla.keyCompat(0, 2)})")
    val shortB = f(a120, ana(112.0, 0, dur = 90.0), largas = true)
    check("larga: más corta si la nueva dura poco (no se come más de media canción)", shortB.style == 2 && shortB.xf * (120 / 112.0) <= 0.5 * 90 + 0.5, "xf ${shortB.xf}")
    val off = f(a120, ana(118.0, 0))
    check("sin la opción: los 8 s elegidos, en compases, y acaba en el último de la otra", off.style == 2 && abs(off.xf - 8) < 0.3 && abs(off.at + off.xf - ultimo) < 0.01, "xf ${off.xf} acaba en ${off.at + off.xf}")
    check("el primer «uno» de la nueva cae en un «uno» de la otra", abs((off.at + (0.25 - off.st) / off.rate - ultimo) / 2 - Math.rint((off.at + (0.25 - off.st) / off.rate - ultimo) / 2)) < 1e-3, "entra en ${off.at} desde ${off.st}")

    // ---- 3 · los pasos de DJ (6.2): a golpes y subida
    val g = f(a120, ana(118.0, 0), "golpes")
    check("a golpes: dos compases, al ritmo de la otra y desde el primer pulso de la nueva", g.style == 4 && abs(g.xf - 4.05) < 0.01 && abs(g.at + 4 - ultimo) < 0.01 && abs(g.rate - 120 / 118.0) < 1e-6 && abs(g.st - 0.25) < 0.01, "xf ${g.xf} velocidad ${g.rate} st ${g.st}")
    val gFar = f(a120, ana(96.0, 0), "golpes")
    check("a golpes, si los ritmos no se pueden cuadrar: un eco", gFar.style == 3, "estilo ${gFar.style}")
    val sb = f(a120, ana(118.0, 3), "subida")
    check("subida: dos compases, y el primer pulso de la nueva cae en el último «uno» de la otra", sb.style == 5 && abs(sb.at + sb.mark - ultimo) < 0.01 && abs(sb.mark - 4.0) < 0.01 && abs(sb.at + sb.wait + (0.25 - sb.st) - ultimo) < 0.01, "xf ${sb.xf} st ${sb.st} espera ${sb.wait}")
    val nDj = (0 until 200).count { f(a120, ana(118.0, 0), seed = it * 7919).style == 2 }
    check("automática: si casan, siempre como un DJ", nDj == 200, "$nDj de 200")
    // (9.0 beta 2 · cuando no casan, el truco lo pide la música: 3 eco, 4 a golpes, 5 subida, 6 rodillo, 7 freno, 8 rebobina)
    val fuerteEn = mapOf("eOut" to List(57) { -10 }, "eOutT" to 84.25, "eLoud" to -10, "remate" to 198.35)
    val fuerte = ana(120.0, 0, otros = fuerteEn); val otra = ana(96.0, 6, otros = mapOf("eIn" to List(40) { -10 }))
    fun reparto(a: Mezcla.Ana, b: Mezcla.Ana, aire: Mezcla.Aire, aireB: Mezcla.Aire = aire, previo: Int = 0) = (0 until 400).groupingBy { f(a, b, seed = it * 7919, aire = aire, aireB = aireB, previo = previo).style ?: -1 }.eachCount().toSortedMap()
    val rs = Mezcla.Aire.entries.associateWith { reparto(fuerte, otra, it) }
    check("automática: lo que más, un eco", rs.values.all { r -> (r[3] ?: 0) == r.values.max() && (r[3] ?: 0) >= 150 }, "$rs")
    check("automática, música urbana: también frena el disco, repite a trocitos, rebobina y sube", rs.getValue(Mezcla.Aire.URBANO).let { r -> r.keys == setOf(3, 5, 6, 7, 8) && r.getValue(7) >= 35 && r.getValue(6) >= 35 && r.getValue(8) >= 10 }, "${rs[Mezcla.Aire.URBANO]}")
    check("automática, electrónica: sobre todo sube y repite a trocitos; no rebobina", rs.getValue(Mezcla.Aire.ELECTRO).let { r -> 8 !in r.keys && r.getValue(5) >= 60 && r.getValue(6) >= 60 }, "${rs[Mezcla.Aire.ELECTRO]}")
    check("automática, salsa y bachata: ni filtros ni discos que se frenan", rs.getValue(Mezcla.Aire.LATINO).keys.let { 3 in it && 5 !in it && 7 !in it && 8 !in it }, "${rs[Mezcla.Aire.LATINO]}")
    check("automática, música tranquila: sin trucos", rs.getValue(Mezcla.Aire.CALMA).keys == setOf(3), "${rs[Mezcla.Aire.CALMA]}")
    val aCalma = reparto(fuerte, otra, Mezcla.Aire.URBANO, Mezcla.Aire.CALMA); val aFloja = reparto(fuerte, ana(96.0, 6, otros = mapOf("eIn" to List(40) { k -> if (k < 3) -26 else -10 })), Mezcla.Aire.URBANO)
    check("automática: si la nueva es tranquila o empieza floja, nada que la anuncie a lo grande (el disco se frena o, si no es tranquila, se rebobina)", aCalma.keys == setOf(3, 7) && aFloja.keys == setOf(3, 7, 8), "tranquila $aCalma, floja $aFloja")
    val tras = (3..8).associateWith { reparto(fuerte, otra, Mezcla.Aire.URBANO, previo = it) }
    check("automática: nunca el mismo truco dos veces seguidas, y después de uno, casi siempre un eco", (5..8).all { k -> k !in tras.getValue(k).keys && tras.getValue(k).getValue(3) > rs.getValue(Mezcla.Aire.URBANO).getValue(3) } && tras[3] == rs[Mezcla.Aire.URBANO], "$tras")
    val suelta = reparto(ana(120.0, 0, otros = fuerteEn + ("remate" to 189.0)), otra, Mezcla.Aire.URBANO)
    check("automática: si detrás de lo último fuerte queda música, se oye (sin trucos que la corten)", suelta.keys.all { it == 3 || it == 5 }, "$suelta")
    val chocan = reparto(fuerte, ana(118.0, 6, otros = mapOf("eIn" to List(40) { -10 })), Mezcla.Aire.URBANO); val cantan = reparto(ana(120.0, 0, otros = fuerteEn + ("voz" to listOf(0, 1980))), ana(118.0, 6, otros = mapOf("eIn" to List(40) { -10 }, "voz" to listOf(0, 1900))), Mezcla.Aire.URBANO)
    check("automática: el mismo ritmo y tonos que chocan, a golpes algunas veces (si no cantan las dos)", (chocan[4] ?: 0) in 40..200 && 4 !in cantan.keys, "chocan $chocan, cantando $cantan")
    check("automática: las mismas dos canciones, el mismo truco", (0 until 20).all { f(fuerte, otra, seed = 1234, aire = Mezcla.Aire.URBANO).style == f(fuerte, otra, seed = 1234, aire = Mezcla.Aire.URBANO).style }, "")

    // ---- 4 · las partes flojas
    val floja = f(a120, ana(118.0, 0, otros = mapOf("eIn" to List(40) { k -> if (k < 4) -24 else -10 })))
    check("si la nueva empieza flojita, su principio va por debajo y lo fuerte llega justo cuando se va la otra", floja.style == 2 && abs(floja.st + (floja.mark - floja.wait) * floja.rate - (0.25 + 4 * 240 / 118.0)) < 0.01 && abs(floja.at + floja.mark - ultimo) < 0.01,
        "entra en %.2f y cambia a los %.2f s".format(floja.st, floja.mark))
    val apaga = ana(120.0, 0, otros = mapOf("fadeStart" to 188.0))
    val ap = f(apaga, ana(118.0, 0)); val ap2 = f(apaga, ana(96.0, 6))
    check("si la otra se apaga sola, el cambio es donde empieza a apagarse, no antes", abs(ap.at + ap.mark - 188.25) < 0.01 && ap2.at + ap2.mark >= 188 && ap2.at + ap2.mark < 194, "de DJ en ${ap.at + ap.mark}, con eco en ${ap2.at + ap2.mark}")
    val ec = f(a120, ana(90.0, 0))
    check("ritmos muy distintos: un eco en su último compás y la nueva desde el principio", ec.style == 3 && abs(ec.at + ec.mark - ultimo) < 0.01 && ec.st < 0.3 && ec.ecoT > 0, "estilo ${ec.style} entra en ${ec.at + ec.mark} desde ${ec.st}")
    check("sin análisis: un fundido suave al final", Mezcla.fade(null, null, 200.0, false, "auto", 8.0, false, false).let { it.xf == 8.0 && it.at == 0.0 && it.style == 0 }, "")

    println(if (fails == 0) "TODO BIEN" else "$fails MAL")
    kotlin.system.exitProcess(if (fails == 0) 0 else 1)
}
