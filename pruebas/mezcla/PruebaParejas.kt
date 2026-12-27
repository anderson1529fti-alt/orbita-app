// 9.0 beta 4 · Prueba en el ordenador de las parejas que propone Nova (Parejas.kt): qué dos canciones casan para un remix o para un
// mashup, con qué motivo, sin repetir canciones, con lo que más te gusta delante y rápido aunque tengas miles.
// Uso: pruebas/mezcla/parejas.sh
import kotlin.random.Random

// (lo que Mezcla.kt pide de la app y aquí no hace falta)
object Prefs { fun get(k: String): Any? = null; fun bool(k: String, d: Boolean) = d; fun num(k: String, d: Double) = d; fun str(k: String, d: String) = d }
object Json { fun s(v: Any?): String = v?.toString() ?: ""; @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?> }

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

const val DO = 0; const val FA = 5; const val SOL = 7; const val LAm = 21
var nId = 0
fun can(bpm: Double, tono: Int = DO, gusto: Double = .5, titulo: String = "Canción $nId", artista: String = "Artista $nId", canta: Double = .6, energia: Double = .5, conf: Double = 3.0, medida: Boolean = true, generos: Set<String> = emptySet()) =
    Sesion.Cancion("c${nId++}", titulo, artista, 200.0, if (medida) bpm else 0.0, if (medida) conf else 0.0, if (medida) tono else -1, energia, gusto, generos, medida, null, canta)
fun Parejas.Pareja.dice() = "${a.titulo} + ${b.titulo}: $porque (${"%.2f".format(nota)})"
fun List<Parejas.Pareja>.dicen() = joinToString(" | ") { it.dice() }
fun Parejas.Pareja.es(x: Sesion.Cancion, y: Sesion.Cancion) = (a.id == x.id && b.id == y.id) || (!mash && a.id == y.id && b.id == x.id)

fun remix() {
    println("== para un remix")
    val a = can(95.0); val b = can(96.0); val lejos = can(120.0)
    Parejas.busca(listOf(a, b, lejos), false).let { mira("dos al mismo ritmo y en el mismo tono salen, y dice por qué", it.size == 1 && it[0].es(a, b) && it[0].porque == "Mismo tono y casi el mismo ritmo: 95\u00A0y\u00A096", it.dicen()) }
    mira("con otro ritmo, no", Parejas.busca(listOf(a, lejos), false).isEmpty(), Parejas.busca(listOf(a, lejos), false).dicen())
    val malos = (0 until 24).filter { k -> Mezcla.tonoMovido(DO, k) < .8 }; mira("(hay tonos que no casan ni moviéndolos medio tono)", malos.size > 5, malos)
    mira("si sus tonos chocan, tampoco", malos.all { k -> Parejas.busca(listOf(can(95.0), can(95.0, k)), false).isEmpty() }, malos)
    mira("si aún no la he escuchado o su ritmo no está claro, tampoco", Parejas.busca(listOf(can(95.0), can(95.0, medida = false), can(95.0, conf = 1.0)), false).isEmpty(), "")
    mira("y sin saber su tono, tampoco", Parejas.busca(listOf(can(95.0), can(95.0, -1)), false).isEmpty(), "")
    fun por(x: Sesion.Cancion, y: Sesion.Cancion) = Parejas.busca(listOf(x, y), false).firstOrNull()?.porque ?: "(ninguna)"
    mira("el mismo ritmo exacto se dice una vez", por(can(95.2), can(94.9)) == "Mismo tono y mismo ritmo: 95", por(can(95.2), can(94.9)))
    mira("tonos de al lado", por(can(95.0), can(96.0, SOL)) == "Tonos vecinos y casi el mismo ritmo: 95\u00A0y\u00A096", por(can(95.0), can(96.0, SOL)))
    mira("ritmos parecidos", por(can(95.0), can(100.0)) == "Mismo tono y ritmos parecidos: 95\u00A0y\u00A0100", por(can(95.0), can(100.0)))
    mira("medio tono se arregla, y se dice", por(can(95.0), can(95.0, DO + 1)) == "Casan moviendo una medio tono. Mismo ritmo: 95", por(can(95.0), can(95.0, DO + 1)))
    mira("una al doble de la otra: también casan", por(can(86.0), can(171.0)) == "Mismo tono, y una va al doble de la otra: 86\u00A0y\u00A0171", por(can(86.0), can(171.0)))
    // (la rueda del ritmo no tiene borde: 140 y 142 son casi iguales aunque una se cuente a medias)
    for ((x, y) in listOf(140.0 to 142.0, 139.0 to 71.0, 69.0 to 141.0, 63.0 to 127.5, 128.0 to 63.5)) mira("$x y $y casan", Parejas.busca(listOf(can(x), can(y)), false).size == 1, por(can(x), can(y)))

    println("== cuáles, y en qué orden")
    val r = Random(4); val muchas = List(60) { can(90.0 + r.nextDouble() * 12, listOf(DO, SOL, FA, LAm)[r.nextInt(4)], r.nextDouble(), artista = "Artista ${r.nextInt(25)}") }
    val seis = Parejas.busca(muchas, false, 6)
    mira("da las que se le piden, sin repetir ninguna canción", seis.size == 6 && seis.flatMap { listOf(it.a.id, it.b.id) }.toSet().size == 12, seis.dicen())
    mira("de mejor a peor", seis.zipWithNext().all { (x, y) -> x.nota >= y.nota - 1e-9 }, seis.dicen())
    mira("la que más te gusta va delante en cada una", seis.all { it.a.gusto >= it.b.gusto }, seis.joinToString { "${it.a.gusto} ${it.b.gusto}" })
    val fav = can(95.0, gusto = .95); val fav2 = can(95.5, gusto = .9); val x1 = can(95.0, gusto = .2); val x2 = can(95.5, gusto = .2)
    Parejas.busca(listOf(x1, x2, fav, fav2), false, 2).let { mira("a igualdad, primero las que más te gustan", it.firstOrNull()?.es(fav, fav2) == true, it.dicen()) }
    val m1 = can(95.0, artista = "Uno"); val m2 = can(95.0, artista = "Uno"); val m3 = can(95.0, artista = "Otro")
    Parejas.busca(listOf(m1, m2, m3), false, 1).let { mira("mejor de dos artistas que del mismo", it.size == 1 && (it[0].es(m1, m3) || it[0].es(m2, m3)), it.dicen()) }
    mira("la misma canción en dos versiones no es una pareja", Parejas.busca(listOf(can(95.0, titulo = "Fuego", artista = "Sol"), can(95.0, titulo = "Fuego (en directo)", artista = "Sol")), false).isEmpty(), "")
    val uno = List(12) { can(95.0 + it * .1, artista = "Solo Uno") } + List(12) { can(95.0 + it * .1) }
    Parejas.busca(uno, false, 8).let { l -> mira("de un mismo artista, dos parejas como mucho", l.count { it.a.artista == "Solo Uno" || it.b.artista == "Solo Uno" } <= 2 && l.size >= 5, l.dicen()) }

    println("== «Otras»")
    val ya = HashSet<String>(); val salen = ArrayList<List<Parejas.Pareja>>(); for (k in 0 until 4) { val l = Parejas.busca(muchas, false, 6, ya); ya.addAll(l.map { it.clave }); salen.add(l) }
    mira("cada vez son otras parejas", salen.all { it.size == 6 } && salen.flatten().map { it.clave }.toSet().size == 24, salen.joinToString(" // ") { it.dicen() })
    val dos = salen[0].flatMap { listOf(it.a.id, it.b.id) }.toSet(); val otra = salen[1].flatMap { listOf(it.a.id, it.b.id) }
    mira("y con otras canciones, si las hay", otra.count { it in dos } <= 6, otra.count { it in dos })
    val c = can(95.5); val todasYa = HashSet<String>(); var n = 0; while (true) { val l = Parejas.busca(listOf(a, b, c), false, 6, todasYa); if (l.isEmpty() || n > 9) break; todasYa.addAll(l.map { it.clave }); n++ }
    mira("cuando se acaban, no sale ninguna (y se empieza otra vez)", n in 1..3, n)

    println("== para una canción")
    val con = muchas[7]; val suyas = Parejas.busca(muchas, false, 5, con = con.id)
    mira("las que casan con la que has elegido: ella siempre la primera, y las otras, distintas", suyas.size == 5 && suyas.all { it.a.id == con.id } && suyas.map { it.b.id }.toSet().size == 5, suyas.dicen())
    val muda = can(95.0, medida = false); mira("si no está escuchada, ninguna", Parejas.busca(muchas + muda, false, 5, con = muda.id).isEmpty(), "")
}

fun mashup() {
    println("== para un mashup")
    val voz = can(95.0, canta = .7); val base = can(96.0, canta = .1, energia = .8)
    Parejas.busca(listOf(voz, base), true).let { mira("la voz de la que canta sobre la base de la otra", it.size == 1 && it[0].mash && it[0].a.id == voz.id && it[0].b.id == base.id && it[0].porque == "Mismo tono y casi el mismo ritmo: 95\u00A0y\u00A096", it.dicen()) }
    mira("de dos que no cantan no sale ninguno", Parejas.busca(listOf(can(95.0, canta = .05), can(95.0, canta = .1)), true).isEmpty(), "")
    fun por(x: Sesion.Cancion, y: Sesion.Cancion) = Parejas.busca(listOf(x, y), true).firstOrNull()?.porque ?: "(ninguna)"
    val gu = can(95.0, DO, canta = .8); mira("si hay que mover la voz, dice cuánto", por(gu, can(95.0, DO + 1, canta = 0.0)) == "Su voz, un semitono más aguda", por(gu, can(95.0, DO + 1, canta = 0.0)))
    mira("y si hay que acelerarla", por(gu, can(99.0, DO, canta = 0.0)) == "Mismo tono, y su voz un 4 % más rápida", por(gu, can(99.0, DO, canta = 0.0)))
    mira("las dos cosas", por(gu, can(91.2, DO - 2 + 12, canta = 0.0)) == "Su voz, dos semitonos más grave y un 4 % más lenta", por(gu, can(91.2, DO - 2 + 12, canta = 0.0)))
    mira("una voz al doble de ritmo también vale", por(gu, can(190.0, DO, canta = 0.0)) == "Mismo tono, y la base va al doble: 95\u00A0y\u00A0190", por(gu, can(190.0, DO, canta = 0.0)))
    mira("con ritmos muy distintos, no", por(gu, can(115.0, DO, canta = 0.0)) == "(ninguna)", por(gu, can(115.0, DO, canta = 0.0)))
    // (de quien no sé cuánto canta: vale, pero detrás)
    val nose = can(95.0, canta = Double.NaN); val si = can(95.0, canta = .7); val b2 = can(95.0, canta = 0.0); val b3 = can(95.0, canta = 0.0)
    Parejas.busca(listOf(nose, si, b2, b3), true, 2).let { mira("primero la que seguro que canta", it.size == 2 && it[0].a.id == si.id && it[1].a.id == nose.id, it.dicen()) }
    val rec = Parejas.busca(listOf(gu, si, b2, b3, can(96.0, SOL, canta = 0.0)), true, 4, con = gu.id); mira("para la voz que has elegido: siempre ella, sobre otras bases", rec.size == 4 && rec.all { it.a.id == gu.id }, rec.dicen())
}

fun rondas() {
    println("== «Otras», una ronda detrás de otra")
    val muchas = List(40) { can(94.0 + it % 5 * .4, if (it % 2 == 0) DO else SOL, gusto = (it % 10) / 10.0) }
    val r = Parejas.Rondas(); val salen = List(3) { r.otra(muchas, false, cuantas = 4) }
    mira("cada ronda trae parejas nuevas", salen.all { it.size == 4 } && salen.flatten().map { it.clave }.toSet().size == 12, salen.joinToString(" // ") { it.dicen() })
    val pocas = List(4) { can(95.0) }; val q = Parejas.Rondas(); val l = List(7) { q.otra(pocas, false) }
    mira("con pocas, nunca se queda sin nada", l.all { it.isNotEmpty() }, l.joinToString { "${it.size}" })
    mira("y al volver a empezar no repite las que se estaban viendo", l.zipWithNext().all { (x, y) -> x.none { p -> y.any { it.clave == p.clave } } }, l.joinToString(" // ") { it.dicen() })
    val dos = listOf(can(95.0), can(95.0)); val u = Parejas.Rondas(); mira("si solo hay una, siempre es ella", List(3) { u.otra(dos, false) }.all { it.size == 1 && it[0].es(dos[0], dos[1]) }, "")
    mira("y si no casa ninguna, ninguna", Parejas.Rondas().otra(listOf(can(95.0), can(120.0)), false).isEmpty(), "")
    val con = muchas[3]; val c = Parejas.Rondas(); val suyas = List(3) { c.otra(muchas, false, con.id, 5) }
    mira("para una canción, todas con ella, y cada vez con otras", suyas.flatten().all { it.a.id == con.id } && suyas.flatten().map { it.b.id }.toSet().size == 15, suyas.joinToString(" // ") { it.dicen() })
    // (lo que has visto en un remix no se gasta para el mashup ni para otra canción)
    mira("lo visto de una cosa no quita nada de la otra", c.otra(muchas, false, null, 4).map { it.clave } == salen[0].map { it.clave }, "")
    // (al abrirla con una sonando: la primera, con ella; las demás, sin ella)
    val s = muchas[9]; Parejas.Rondas().otra(muchas, false, cuantas = 5, suena = s.id).let { x -> mira("si suena una, la primera es con ella, y las demás no", x.size == 5 && (x[0].a.id == s.id || x[0].b.id == s.id) && x.drop(1).none { it.a.id == s.id || it.b.id == s.id } && x.flatMap { listOf(it.a.id, it.b.id) }.toSet().size == 10, x.dicen()) }
    val rara = can(120.0, 3); Parejas.Rondas().otra(muchas + rara, false, cuantas = 4, suena = rara.id).let { x -> mira("y si con esa no casa ninguna, como siempre", x.map { it.clave } == salen[0].map { it.clave }, x.dicen()) }
}

fun cambia() {
    println("== tocar una para cambiarla")
    val a = can(95.0, canta = .7, titulo = "A"); val b = can(95.0, SOL, canta = 0.0, titulo = "B"); val c = can(95.5, canta = .7, gusto = .9, titulo = "C"); val d = can(96.0, SOL, canta = 0.0, gusto = .2, titulo = "D"); val no = can(120.0, titulo = "No"); val l = listOf(a, b, c, d, no)
    fun P(x: Parejas.Pareja?) = if (x == null) "nada" else x.a.titulo + "+" + x.b.titulo
    Parejas.cambia(l, a, b, 1, false, setOf(b.id)).let { mira("cambia la que tocas por la que mejor casa con la otra, que no se mueve", P(it) == "A+C" && it!!.porque == "Mismo tono y casi el mismo ritmo: 95\u00A0y\u00A096", it?.dice()) }
    Parejas.cambia(l, a, b, 0, false, setOf(a.id)).let { mira("… también la de delante", P(it) == "C+B", P(it)) }
    Parejas.cambia(l, a, b, 1, false, setOf(b.id, c.id)).let { mira("y no vuelven las que ya han pasado por ahí", P(it) == "A+D", P(it)) }
    mira("hasta que no queda ninguna", Parejas.cambia(l, a, b, 1, false, setOf(b.id, c.id, d.id)) == null, "")
    Parejas.cambia(l, a, b, 0, true, setOf(a.id)).let { mira("en un mashup, otra voz para esa música", P(it) == "C+B" && it!!.mash, P(it)) }
    val e = can(95.5, canta = .7, titulo = "E"); val f = can(95.5, canta = 0.0, titulo = "F"); Parejas.cambia(listOf(a, b, e, f), a, b, 1, true, setOf(b.id)).let { mira("… u otra música para esa voz, mejor si no canta", P(it) == "A+F", P(it)) }
    mira("una que no canta no vale de voz", Parejas.cambia(listOf(a, b, d), a, b, 0, true, setOf(a.id)) == null, P(Parejas.cambia(listOf(a, b, d), a, b, 0, true, setOf(a.id))))
    val v = can(95.0, titulo = "A (en directo)", artista = a.artista); mira("ni otra versión de la que se queda", Parejas.cambia(listOf(a, b, v), a, b, 1, false, setOf(b.id)) == null, "")
    mira("si la que se queda no tiene un ritmo claro, ninguna", Parejas.cambia(l, can(95.0, conf = 1.0), b, 1, false, setOf(b.id)) == null, "")
}

fun cartas() {
    println("== las cartas de la hoja")
    val a = can(95.0, titulo = "A"); val b = can(95.0, titulo = "B"); val c = can(96.0, titulo = "C"); val d = can(96.0, titulo = "D"); val e = can(150.0, titulo = "E"); val nom = listOf(a, b, c, d, e).associate { it.id to it.titulo }
    fun List<Parejas.Carta>.van() = joinToString(" ") { k -> k.ids.joinToString("") { nom[it] ?: "?" } + (if (k.tuya) "*" else "") }
    val n = listOf(Parejas.una(a, b, false), Parejas.una(c, d, false))
    mira("las de Nova, como vienen", Parejas.cartas(emptyList(), n, false).van() == "AB CD", Parejas.cartas(emptyList(), n, false).van())
    mira("si has elegido tú, lo tuyo delante", Parejas.cartas(listOf(b, c), n, false).van() == "BC* AB CD", Parejas.cartas(listOf(b, c), n, false).van())
    mira("… y si es una de las suyas, no sale dos veces", Parejas.cartas(listOf(d, c), n, false).van() == "DC* AB", Parejas.cartas(listOf(d, c), n, false).van())
    mira("pedida con una canción, al final ella sola", Parejas.cartas(emptyList(), n, false, a).van() == "AB CD A", Parejas.cartas(emptyList(), n, false, a).van())
    mira("o delante, si es para que lo haga Nova con ella", Parejas.cartas(emptyList(), n, false, a, true).van() == "A AB CD", Parejas.cartas(emptyList(), n, false, a, true).van())
    mira("si ella sola ya es lo tuyo, una vez", Parejas.cartas(listOf(a), n, false, a, true).van() == "A* AB CD", Parejas.cartas(listOf(a), n, false, a, true).van())
    mira("en un mashup hacen falta dos: sola, solo si no hay otra cosa", Parejas.cartas(emptyList(), n, true, a).van() == "AB CD" && Parejas.cartas(emptyList(), emptyList(), true, a).van() == "A", "")
    mira("y de las tuyas, las dos primeras, en su papel", Parejas.cartas(listOf(b, a, c), emptyList(), true).van() == "BA*", Parejas.cartas(listOf(b, a, c), emptyList(), true).van())
    mira("dos al revés, en un mashup, es otra cosa", Parejas.cartas(listOf(b, a), listOf(Parejas.una(a, b, true)), true).van() == "BA* AB", "")
    fun es(que: String, l: List<Sesion.Cancion>, debe: String, mash: Boolean = false) = Parejas.cartas(l, emptyList(), mash).first().let { mira(que, (if (it.casan) "sí: " else "no: ") + it.porque == debe, it.porque) }
    es("una sola", listOf(a), "sí: Con una sola, la paso entera a otro género"); es("una sola en un mashup", listOf(a), "no: Falta la otra: la voz de una va sobre la música de otra", true)
    es("dos, lo que se sabe de ellas", listOf(a, c), "sí: Mismo tono y casi el mismo ritmo: 95\u00A0y\u00A096")
    es("varias que van juntas", listOf(a, b, c, d), "sí: 4 canciones que pueden ir juntas. Yo busco el mejor orden")
    es("una que se sale", listOf(a, b, e), "no: «E» va a un ritmo muy distinto: entrará con un corte limpio")
    es("dos que se salen", listOf(a, b, e, can(118.0, titulo = "F")), "no: 2 van a ritmos muy distintos: entrarán con un corte limpio")
    es("ninguna va con otra", listOf(can(80.0), can(100.0), can(125.0)), "no: Van a ritmos muy distintos: las uno con cortes limpios")
    es("varias sin escuchar", listOf(a, b, can(95.0, medida = false), can(95.0, medida = false)), "no: Me faltan 2 por escuchar. Lo hago al empezar"); es("una sin escuchar", listOf(a, b, can(95.0, medida = false, titulo = "Faro")), "no: Aún no he escuchado «Faro». Lo hago al empezar"); es("ninguna escuchada", List(3) { can(95.0, medida = false) }, "no: Aún no las he escuchado. Lo hago al empezar")
}

fun mazo() {
    println("== el mazo que se ve: al cambiar una, al elegir tú y al sumar las que se encuentran después")
    fun c(x: String, tuya: Boolean = false) = Parejas.Carta(x.map { "$it" }, "", true, tuya)
    fun Parejas.Mazo.van() = "$n " + cartas.joinToString(" ") { k -> k.ids.joinToString("") + (if (k.tuya) "*" else "") }
    fun es(que: String, m: Parejas.Mazo, debe: String) = mira(que, m.van() == debe, m.van())
    val m = Parejas.Mazo(1, false, listOf(c("AB"), c("CD"), c("EF"))); val x = Parejas.Mazo(1, true, m.cartas)
    es("al cambiar una canción es el mismo mazo, con esa carta en su sitio", m.cambia(1, c("CG")), "1 AB CG EF")
    es("fuera del mazo no cambia nada", m.cambia(7, c("CG")), "1 AB CD EF")
    val t = m.conTuya(c("XY", true), 2); es("lo que eliges tú va delante, y es otro mazo", t, "2 XY* AB CD EF")
    es("si eliges otra vez, se cambia por lo nuevo", t.conTuya(c("Z", true), 3), "3 Z* AB CD EF")
    es("si eliges una de las suyas, no sale dos veces (da igual el orden)", m.conTuya(c("DC", true), 2), "2 DC* AB EF")
    es("en un mashup, al revés es otra", x.conTuya(c("DC", true), 2), "2 DC* AB CD EF")
    es("las que se encuentran después van detrás, sin repetir", m.suma(listOf(c("GH"), c("BA"), c("HG"))), "1 AB CD EF GH")
    mira("si no hay ninguna nueva, es el mismo", m.suma(listOf(c("BA"))) === m, "")
    es("y con el mazo vacío, las que haya", Parejas.Mazo(4, false, emptyList()).suma(listOf(c("AB"), c("CD"))), "4 AB CD")
    // (recién instalada aún no ha escuchado nada: enseña dos cualesquiera y, cuando encuentra las que casan, esas van delante)
    fun no(x: String, tuya: Boolean = false) = Parejas.Carta(x.map { "$it" }, "", false, tuya)
    val solo = Parejas.Mazo(5, false, listOf(no("EF")))
    es("si la que había no casa y estas sí, van delante, y es otro mazo", solo.mejora(listOf(c("AB"), c("FE"), c("CD")), 6), "6 AB CD EF")
    es("si estas tampoco casan, detrás", solo.mejora(listOf(no("GH")), 6), "5 EF GH")
    es("si la que no casa la elegiste tú, se queda delante", Parejas.Mazo(5, false, listOf(no("EF", true))).mejora(listOf(c("AB")), 6), "5 EF* AB")
    es("si ya había una que casa, detrás", m.mejora(listOf(c("GH")), 6), "1 AB CD EF GH")
    mira("y si no hay ninguna nueva, es el mismo", solo.mejora(listOf(c("FE")), 6) === solo, "")
    mira("cuántas parejas de Nova casan", Parejas.Mazo(1, false, listOf(c("XY", true), c("AB"), c("CD"), c("Z"), Parejas.Carta(listOf("E", "F"), "", false))).parejas == 2, "")
    // (al acabar de escuchar una, lo que se dice de la carta puede ser otra cosa)
    val r = t.repasa { ids -> if (ids == listOf("X", "Y")) Parejas.Carta(ids, "Ya la he escuchado", false) else null }
    mira("al escuchar una que faltaba, su carta lo dice, y sigue siendo tuya", r.van() == "2 XY* AB CD EF" && r.cartas[0].porque == "Ya la he escuchado" && !r.cartas[0].casan, r.van() + " " + r.cartas[0].porque)
    mira("si no cambia nada, es el mismo", t.repasa { ids -> Parejas.Carta(ids, "") } === t && t.repasa { null } === t, "")
}

fun relevos() {
    println("== tocar una canción de una carta, una y otra vez")
    val a = can(95.0, titulo = "A", gusto = .9); val l = listOf(a) + "BCDE".mapIndexed { i, x -> can(95.0, titulo = "$x", gusto = .8 - i * .1) }; val nom = l.associate { it.id to it.titulo }
    fun c(x: String, tuya: Boolean = false) = Parejas.Carta(x.map { y -> l.first { it.titulo == "$y" }.id }, "", true, tuya)
    fun Parejas.Carta?.va() = if (this == null) "nada" else ids.joinToString("") { nom[it] ?: "?" } + (if (tuya) "*" else "")
    // (pedidas con una canción, todas las cartas son con ella: que no salga la de otra carta)
    val r = Parejas.Relevos(); var m = Parejas.Mazo(1, false, listOf(c("AB"), c("AC"), c("AD"))); val van = ArrayList<String>()
    for (k in 0 until 5) { val x = r.otra(l, m, 0, 1) ?: break; van.add(x.va()); m = m.cambia(0, x) }
    mira("primero, las que no están en el mazo; luego las demás y, al acabarse, otra vuelta", van.toString() == "[AE, AC, AD, AB, AE]", van)
    mira("cambiar la otra es otra cuenta", Parejas.Relevos().otra(l, Parejas.Mazo(1, false, listOf(c("AB", true))), 0, 0).va() == "CB*", Parejas.Relevos().otra(l, Parejas.Mazo(1, false, listOf(c("AB", true))), 0, 0).va())
    mira("si no hay ninguna que case, nada", Parejas.Relevos().otra(l.take(2), Parejas.Mazo(1, false, listOf(c("AB"))), 0, 1) == null, "")
    mira("y si la carta no es de dos, tampoco", Parejas.Relevos().otra(l, Parejas.Mazo(1, false, listOf(c("A"), c("ABC"))), 0, 0) == null && Parejas.Relevos().otra(l, Parejas.Mazo(1, false, listOf(c("ABC"))), 0, 1) == null, "")
}

fun apuro() {
    println("== si no casa ninguna del todo, lo mejor que haya")
    fun List<Sesion.Cancion>.da(mash: Boolean = false) = Parejas.apuro(this, mash).let { k -> if (k == null) "nada" else k.ids.joinToString("+") { x -> first { it.id == x }.titulo } + (if (k.casan) " sí: " else " no: ") + k.porque }
    fun es(que: String, x: String, y: String) = mira(que, x == y, x)
    val a = can(95.0, titulo = "A", gusto = .9); val b = can(120.0, titulo = "B", gusto = .8); val c = can(103.0, titulo = "C", gusto = .2); val sin = can(95.0, titulo = "S", gusto = 1.0, medida = false)
    es("las que más te gustan, aunque no casen", listOf(can(150.0, titulo = "D", gusto = .1), b, a).da(), "A+B no: Van a ritmos muy distintos, 95\u00A0y\u00A0120: las uno con un corte limpio")
    es("mejor unas que se puedan ajustar", listOf(a, b, c).da(), "A+C sí: Mismo tono, y ajusto sus ritmos: 95\u00A0y\u00A0103")
    es("y que ya haya escuchado", listOf(sin, a, b).da(), "A+B no: Van a ritmos muy distintos, 95\u00A0y\u00A0120: las uno con un corte limpio")
    es("si no ha escuchado ninguna, también", listOf(sin, can(95.0, titulo = "T", gusto = .7, medida = false)).da(), "S+T no: Aún no las he escuchado. Lo hago al empezar")
    es("no dos versiones de la misma", listOf(a, can(95.0, titulo = "A (en directo)", artista = a.artista, gusto = 1.0), b).da(), "A (en directo)+B no: Van a ritmos muy distintos, 95\u00A0y\u00A0120: las uno con un corte limpio")
    es("con una sola, ella", listOf(a).da(), "A sí: Con una sola, la paso entera a otro género"); es("en un mashup, le falta la otra", listOf(a).da(true), "A no: Falta la otra: la voz de una va sobre la música de otra")
    es("la voz, la que canta", listOf(can(95.0, titulo = "Muda", gusto = .9, canta = .05), can(103.0, titulo = "Voz", gusto = .1, canta = .7)).da(true), "Voz+Muda sí: Mismo tono, y su voz un 8 % más lenta")
    es("y sin canciones, nada", emptyList<Sesion.Cancion>().da(), "nada")
}

fun mias() {
    println("== dos que eliges tú: por qué casan, o por qué no")
    fun por(x: Sesion.Cancion, y: Sesion.Cancion, mash: Boolean = false) = Parejas.una(x, y, mash).let { (if (it.casan) "sí: " else "no: ") + it.porque }
    fun es(que: String, x: String, y: String) = mira(que, x == y, x)
    es("si casan, lo mismo que diría de las suyas", por(can(95.0), can(96.0)), "sí: Mismo tono y casi el mismo ritmo: 95\u00A0y\u00A096")
    es("sin escuchar una", por(can(95.0), can(95.0, medida = false, titulo = "Faro")), "no: Aún no he escuchado «Faro». Lo hago al empezar")
    es("sin escuchar ninguna", por(can(95.0, medida = false), can(95.0, medida = false)), "no: Aún no las he escuchado. Lo hago al empezar")
    es("con un ritmo que no está claro", por(can(95.0), can(95.0, conf = 1.0, titulo = "Faro")), "no: El ritmo de «Faro» no está claro: entrará con un corte limpio")
    es("con ritmos algo distintos, los ajusta", por(can(95.0), can(103.0)), "sí: Mismo tono, y ajusto sus ritmos: 95\u00A0y\u00A0103")
    es("con ritmos muy distintos, un corte", por(can(95.0), can(120.0)), "no: Van a ritmos muy distintos, 95\u00A0y\u00A0120: las uno con un corte limpio")
    es("con tonos que chocan, por turnos", por(can(95.0), can(95.0, (0 until 24).first { Mezcla.tonoMovido(DO, it) < .8 })), "no: Llevan el mismo ritmo, pero sus tonos chocan: sonarán por turnos")
    es("sin saber el tono de una", por(can(95.0), can(95.0, -1, titulo = "Faro")), "sí: Llevan el mismo ritmo: 95. No sé el tono de «Faro»")
    es("en un mashup, si casan", por(can(95.0, canta = .7), can(95.0, canta = 0.0), true), "sí: Mismo tono y mismo ritmo: 95")
    es("si la de la voz no canta y la otra sí, que las cambie", por(can(95.0, canta = .05, titulo = "Faro"), can(95.0, canta = .7), true), "no: «Faro» casi no canta. Cámbialas de sitio")
    es("si no canta ninguna", por(can(95.0, canta = .05), can(95.0, canta = .1), true), "no: Casi no cantan: no hay voz que poner encima")
    es("una voz que habría que acelerar mucho", por(can(95.0, canta = .7), can(120.0, canta = 0.0), true), "no: Su voz tendría que ir un 26 % más rápida: sonaría forzada")
    es("con ritmos algo distintos, dice cuánto", por(can(95.0, canta = .7), can(104.5, canta = 0.0), true), "sí: Mismo tono, y su voz un 10 % más rápida")
}

fun deprisa() {
    println("== deprisa")
    val r = Random(9); fun una() = can(70.0 + r.nextDouble() * 100, r.nextInt(24), r.nextDouble(), canta = r.nextDouble(), energia = r.nextDouble(), generos = setOf(listOf("pop", "reggaeton", "rock", "salsa")[r.nextInt(4)]))
    val mil = List(3000) { una() }; Parejas.busca(mil.take(400), false); Parejas.busca(mil.take(400), true)
    var t = System.nanoTime(); val x = Parejas.busca(mil, false, 8); val ms = (System.nanoTime() - t) / 1e6; t = System.nanoTime(); val y = Parejas.busca(mil, true, 8); val ms2 = (System.nanoTime() - t) / 1e6
    mira("con 3.000 canciones, en menos de un segundo y medio (${ms.toInt()} y ${ms2.toInt()} ms)", x.size == 8 && y.size == 8 && ms < 1500 && ms2 < 1500, "$ms $ms2")
    mira("y todas casan de verdad", (x + y).all { p -> Mezcla.lejos(p.a.p, p.b.p) <= .07 && Mezcla.tonoMovido(p.a.tono, p.b.tono) >= (if (p.mash) 0.0 else .8) }, (x + y).dicen())
}

fun main() { remix(); mashup(); rondas(); cambia(); mias(); cartas(); mazo(); relevos(); apuro(); deprisa(); println(if (fallos == 0) "TODO BIEN ($van)" else "$fallos de $van MAL"); if (fallos > 0) System.exit(1) }
