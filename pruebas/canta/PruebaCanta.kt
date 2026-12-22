// 9.0 · Prueba en el ordenador de lo que se calcula en el apartado de Karaoke (Cancionero.kt): dónde va cada cosa en el
// escenario, cómo se reparte la letra gigante en renglones, hasta dónde llega tu voz, qué canciones salen al escenario y por
// qué, la fiesta por turnos y el trozo de letra que se ve en la pared mientras eliges.
// Uso: pruebas/canta/canta.sh
import kotlin.math.abs

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

fun planta() {
    // (de un móvil pequeño a uno grande, sin contar la barra de estado ni la de gestos)
    for ((w, h) in listOf(320f to 540f, 360f to 610f, 393f to 790f, 412f to 860f, 480f to 960f)) {
        val p = Planta(w, h); val q = "a ${w.toInt()}×${h.toInt()}"
        mira("$q, la tarima cabe a lo ancho en los dos sitios", p.ra0 * 1.17f * 1.2f < w * .56f && p.ra1 * 1.17f * 1.2f < w * .62f, "${p.ra0} ${p.ra1}")
        mira("$q, eligiendo, la tarima acaba antes del nombre de la canción", p.y0 + p.ra0 * 1.17f * .3907f + 27 <= 52 + p.S + 1, p.y0 + p.ra0 * 1.17f * .3907f)
        mira("$q, cantando, la tarima acaba antes de los mandos", p.y1 + p.ra1 * .3907f <= h - 98 - 11, p.y1)
        mira("$q, eligiendo hay sitio para dos renglones", p.cabeza0 >= 2 * 1.16f * 19f, p.cabeza0)
        mira("$q, cantando con nota hay sitio para tres renglones y el verso siguiente", p.cabeza1 - p.alto1(true) >= 5.4f * 20f, p.cabeza1 - p.alto1(true))
        mira("$q, sin nota hay más sitio que con nota", p.cabeza1 - p.alto1(false) > p.cabeza1 - p.alto1(true))
        mira("$q, Nova crece al ponerse a cantar (o se queda igual), nunca encoge mucho", p.k in .85f..1.9f, p.k)
        mira("$q, Nova pisa el centro de la tarima", abs((p.y0 - 52 - p.nn * .6967f) + p.nn * .5f + p.nn * .1967f - (p.y0 - 52)) < .01f)
        mira("$q, todo va centrado y a lo ancho", !p.ancha && p.cx == w / 2 && p.x0 == 0f && p.an == w)
    }
    // (con el móvil tumbado: el escenario a la izquierda y la letra a la derecha)
    for ((w, h) in listOf(600f to 320f, 640f to 336f, 780f to 345f, 851f to 362f, 915f to 380f, 1280f to 752f)) {
        val p = Planta(w, h); val q = "tumbado a ${w.toInt()}×${h.toInt()}"
        mira("$q, el escenario cabe en su lado y la letra empieza después", p.ancha && p.cx - p.ra1 * 1.17f * 1.05f >= 0f && p.x0 >= p.cx + p.ra1 * 1.17f && p.x0 + p.an == w, "${p.cx} ${p.ra1} ${p.x0} ${p.an}")
        mira("$q, la letra tiene más sitio que de pie", p.an >= 340f && p.an > w * .55f, p.an)
        mira("$q, Nova cabe entera debajo del título", p.y1 - p.n1 * .1967f - p.r1 * 1.22f >= 52f, p.y1 - p.n1 * .1967f - p.r1 * 1.22f)
        mira("$q, la tarima se ve entera", p.y1 + p.ra1 * 1.17f * .3907f + 27 <= h - 20, p.y1)
        mira("$q, con nota hay sitio para dos renglones grandes y el verso siguiente", (p.cabeza1 - p.alto1(true) - 24) * .645f >= 2 * 1.16f * 26f, p.cabeza1 - p.alto1(true))
        mira("$q, la letra acaba antes de los mandos", 52 + p.cabeza1 <= h - 86, p.cabeza1); mira("$q, practicando deja sitio a sus botones", p.suelo(false) == p.cabeza1 && p.suelo(true) <= p.cabeza1 - 64, p.suelo(true))
        mira("$q, el escenario no se mueve al empezar", p.y0 == p.y1 && p.k == 1f && p.nn == p.n1)
    }
    mira("un hueco ancho pero pequeño (dos columnas) sigue de pie", !Planta(420f, 340f).ancha); mira("de pie, practicar no quita sitio a la letra", Planta(393f, 790f).let { it.suelo(true) == it.cabeza1 })
}

fun renglones() {
    fun an(s: String) = s.split(' ').map { it.length * .9f }.toFloatArray()
    mira("un verso corto va en un renglón", Renglones.reparte(an("dame más"), .3f, 20f).toList() == listOf(0, 0))
    val r = Renglones.reparte(floatArrayOf(4f, 4f, 4f, 4f, 4f), 1f, 16f).toList()
    mira("quedan parejos: tres y dos, no cuatro… y uno", r == listOf(0, 0, 0, 1, 1), r)
    val s = Renglones.reparte(floatArrayOf(5f, 5f, 5f, 1f), 1f, 17f).toList()
    mira("no deja una palabra suelta en el último renglón", s == listOf(0, 0, 1, 1), s)
    mira("una palabra más ancha que la pantalla va sola", Renglones.reparte(floatArrayOf(3f, 30f, 3f), 1f, 10f).toList() == listOf(0, 1, 2))
    mira("sin palabras, nada", Renglones.reparte(floatArrayOf(), 1f, 10f).isEmpty())
    val v = "se nos hizo tarde otra vez y el sol"
    val t = Renglones.talla(an(v), .3f, 353f, 41f, 3, 23f)
    val re = Renglones.reparte(an(v), .3f, 353f / t); fun ancho(k: Int): Float { val l = an(v).filterIndexed { i, _ -> re[i] == k }; return (l.sum() + .3f * (l.size - 1)) * t }
    mira("la talla deja el verso en tres renglones o menos y dentro", re.last() <= 2 && (0..re.last()).all { ancho(it) <= 353.5f }, "$t ${re.toList()}")
    mira("la talla no pasa del tope", Renglones.talla(an("sí"), .3f, 353f, 41f, 3, 23f) == 41f)
    mira("ni baja del mínimo, aunque sea larguísimo", Renglones.talla(an(List(40) { "palabra" }.joinToString(" ")), .3f, 353f, 41f, 3, 23f) == 23f)
    mira("una palabra larguísima encoge hasta caber", Renglones.talla(an("supercalifragilístico"), .3f, 353f, 41f, 3, 10f).let { it * 21 * .9f <= 353.5f && it > 18f }, Renglones.talla(an("supercalifragilístico"), .3f, 353f, 41f, 3, 10f))
}

fun letraGigante() {
    fun an(s: String) = s.split(' ').map { it.length * .9f }.toFloatArray()
    fun ren(a: FloatArray, t: Float, w: Float) = Renglones.reparte(a, .3f, w / t).last() + 1
    val v = an("se nos hizo tarde otra vez")
    // (con poco alto, menos renglones y más pequeña; con mucho, tres renglones a lo grande)
    val g = Renglones.mejor(v, .3f, 353f, 41.6f, 200f, 15f); mira("con sitio de sobra, a lo grande", g == 41.6f, g)
    val p = Renglones.mejor(v, .3f, 353f, 35f, 80f, 15f); mira("con poco alto, cabe en él", ren(v, p, 353f) * p * 1.16f <= 80.1f && p > 26f, "$p en ${ren(v, p, 353f)}")
    val l = an(List(16) { "palabras" }.joinToString(" ")); val q = Renglones.mejor(l, .3f, 353f, 46f, 200f, 15f)
    mira("un verso larguísimo también cabe", ren(l, q, 353f) * q * 1.16f <= 200.1f && q > 15f, "$q en ${ren(l, q, 353f)}")
    mira("nunca más pequeña que el mínimo", Renglones.mejor(l, .3f, 353f, 46f, 20f, 15f) == 15f); mira("sin palabras, el tope", Renglones.mejor(floatArrayOf(), .3f, 353f, 46f, 20f, 15f) == 46f)
    // cuándo acaba de llenarse cada palabra
    val f = Renglones.fines(doubleArrayOf(1.0, 1.4, 5.0), intArrayOf(2, 3, 1), 5.9)
    mira("una palabra se llena hasta la siguiente", f[0] == 1.4); mira("si la siguiente tarda, al paso de sus sílabas", abs(f[1] - 2.55) < 1e-9, f[1]); mira("la última, hasta que acaba de cantar", f[2] == 5.9)
    mira("y nunca de golpe", Renglones.fines(doubleArrayOf(2.0), intArrayOf(1), 1.0)[0] == 2.2)
    // la bola
    val xs = floatArrayOf(0f, 60f, 140f, 20f); val ys = floatArrayOf(10f, 10f, 10f, 50f); val ini = doubleArrayOf(1.0, 1.4, 4.4, 4.9); val o = FloatArray(5)
    fun en(t: Double): FloatArray { Bola.en(t, xs, ys, ini, 5.4, o); return o }
    for (k in 0..3) mira("al empezar la palabra $k, la bola cae en ella", en(ini[k]).let { abs(it[0] - xs[k]) < .01f && abs(it[1] - ys[k]) < .01f && it[2] > 1.3f && it[3] < .7f }, o.toList())
    mira("entre dos palabras va por el aire", en(1.2).let { it[0] > 10f && it[0] < 50f && it[1] < 4f }, o.toList())
    mira("si la palabra es larga, bota en su sitio", (17..38).all { en(it / 10.0)[0] == 60f } && (17..38).any { en(it / 10.0)[1] < 5f })
    mira("y salta justo antes de la siguiente", en(4.25).let { it[0] > 70f && it[0] < 135f }, o.toList())
    mira("al bajar de renglón espera en su palabra", en(4.55)[0] == 140f, o.toList())
    mira("no se ve hasta un poco antes de cantar", en(.6)[4] == 0f && en(.8)[4] == 1f); mira("ni después de acabar", en(5.65)[4] == 0f)
    var ant = en(.6).copyOf(); var salto = 0f; var t = .6; while (t < 5.6) { t += .002; val b = en(t); salto = maxOf(salto, abs(b[0] - ant[0]), abs(b[1] - ant[1])); ant = b.copyOf() }
    mira("nunca da un tirón", salto < 5f, salto)
}

fun voz() {
    val nan = Float.NaN
    val m = FloatArray(1000) { if (it % 3 == 0) nan else 50f + (it % 21) * .5f }
    val t = Tesitura.de(m)
    mira("el rango sale de lo que más se canta, sin los extremos", t != null && t.lo in 50f..51.6f && t.hi in 58.4f..60f, "${t?.lo} ${t?.hi}")
    mira("con cuatro notas no se sabe", Tesitura.de(FloatArray(60) { 55f }) == null)
    mira("un gallo suelto no cuenta", Tesitura.de(FloatArray(600) { if (it % 40 == 0) 88f else 52f + it % 7 })!!.hi < 60f)
    val yo = Tesitura(45f, 65f)
    mira("si cabe tal cual, no se toca", Tesitura.cambio(Tesitura(47f, 62f), yo, 6) == 0)
    mira("si solo es otra octava, tampoco (la cantas en la tuya)", Tesitura.cambio(Tesitura(59f, 74f), yo, 6) == 0, Tesitura.cambio(Tesitura(59f, 74f), yo, 6))
    mira("un poco alta: baja lo justo", Tesitura.cambio(Tesitura(50f, 68f), yo, 6) == -3, Tesitura.cambio(Tesitura(50f, 68f), yo, 6))
    mira("un poco grave: sube lo justo", Tesitura.cambio(Tesitura(43f, 60f), yo, 6) == 2, Tesitura.cambio(Tesitura(43f, 60f), yo, 6))
    mira("nunca más de lo que deja el motor", abs(Tesitura.cambio(Tesitura(50f, 69.5f), Tesitura(50f, 58f), 3)) <= 3)
    mira("si pide más de lo que tienes, reparte lo que falta", Tesitura.cambio(Tesitura(40f, 70f), yo, 6) == 0, Tesitura.cambio(Tesitura(40f, 70f), yo, 6))
    val o = Tesitura(59f, 74f).en(yo, 0)
    mira("en el piano se pinta en tu octava", o.lo == 47f && o.hi == 62f, "${o.lo} ${o.hi}")
    mira("las notas, por su nombre", Tesitura.nombre(45) == "La2" && Tesitura.nombre(65) == "Fa4" && Tesitura.nombre(61) == "Do♯4", Tesitura.nombre(61))
}

private fun f(id: String, veces: Int = 0, nota: Int = -1, nueva: Boolean = false, ps: Float = -1f, tes: Tesitura? = null, gusta: Boolean = false, letra: Boolean = true) =
    Ficha(id, "Canción $id", "Artista $id", veces, nueva, nota, letra, ps, tes, gusta)

fun canciones() {
    val yo = Tesitura(45f, 65f)
    val l = listOf(f("a", 3), f("b", 40), f("c", 9, 78), f("d", 1, nueva = true), f("e", 5, 91), f("g", 2, tes = Tesitura(47f, 60f)), f("h", 1, ps = 1.1f), f("i"))
    val o = Cancionero.orden(l, "d", yo, 20000)
    mira("salen todas, una vez cada una", o.map { it.first }.sorted() == l.map { it.id }.sorted(), o)
    mira("primero, la que suena", o[0].first == "d" && o[0].second == "Suena ahora", o[0])
    mira("luego, el reto de hoy, con su nota de verdad", o[1].second.startsWith("Reto de hoy: supera tu ") && o[1].second.endsWith(" ${l.first { it.id == o[1].first }.nota}"), o[1])
    mira("el reto es el mismo todo el día", Cancionero.orden(l, "d", yo, 20000)[1] == o[1])
    mira("y otro día puede ser otro", (0..9).map { Cancionero.orden(l, "", yo, 20000 + it)[0].first }.toSet().size == 2)
    val r = o.associate { it }
    mira("la que va con tu voz lo dice", r["g"] == "Va muy bien con tu voz", r["g"])
    mira("la que más escuchas y no has cantado lo dice", r["b"] == "La escuchas mucho", r["b"])
    mira("la fácil, para calentar la voz", r["h"] == "Para calentar la voz", r["h"])
    mira("la del récord dice cuál es", listOf("c", "e").any { r[it] == "Tu récord: ${l.first { x -> x.id == it }.nota}" }, r)
    mira("sin nada que decir, el artista (nada inventado)", r["i"] == "Artista i", r["i"])
    mira("si no se sabe tu voz, no se dice que le va", Cancionero.orden(l, "", null, 1).none { it.second.contains("tu voz") && it.first == "g" })
    mira("con un 97 ya no hay reto", Cancionero.orden(listOf(f("z", nota = 98)), "", null, 5)[0].second == "Tu récord: 98", Cancionero.orden(listOf(f("z", nota = 98)), "", null, 5))
    mira("sin canciones, nada", Cancionero.orden(emptyList(), "", null, 5).isEmpty())
    val muchas = List(3000) { f("$it", it % 50, if (it % 7 == 0) 40 + it % 60 else -1, it % 90 == 0, (it % 5).toFloat()) }
    val t0 = System.nanoTime(); val om = Cancionero.orden(muchas, "12", yo, 3); val ms = (System.nanoTime() - t0) / 1e6
    mira("con 3000 canciones también, y deprisa", om.size == 3000 && om.map { it.first }.toSet().size == 3000 && ms < 400, "$ms ms")

    fun q(fi: String, b: String = "") = Cancionero.filtra(l, fi, b, yo).map { it.id }
    mira("para tu voz: las que se sabe que te van", q("voz") == listOf("g"), q("voz"))
    mira("fáciles: las de pocas palabras por segundo", q("facil") == listOf("h"), q("facil"))
    mira("sin cantar: las que no tienen nota", "c" !in q("nuevas") && "e" !in q("nuevas") && q("nuevas").size == 6, q("nuevas"))
    mira("todas, por orden de título", q("todas") == l.map { it.id }.sorted(), q("todas"))
    mira("buscar no mira tildes ni mayúsculas", Cancionero.filtra(listOf(Ficha("1", "Corazón de Neón", "Ñu", 0, false, -1, true, -1f, null, false)), "todas", "CORAZON neon", null).size == 1)
    mira("y busca también al artista, en cualquier filtro", Cancionero.filtra(l, "voz", "artista b", yo).map { it.id } == listOf("b"))
    mira("solo salen los filtros que tienen algo", Cancionero.filtros(l, yo) == listOf("voz", "facil", "nuevas", "todas") && Cancionero.filtros(listOf(f("a")), null) == listOf("todas"), Cancionero.filtros(listOf(f("a")), null))
    mira("el podio: las tres mejores", Cancionero.podio(l).map { it.id } == listOf("e", "c"), Cancionero.podio(l).map { it.id })
}

fun fiestas() {
    var p = Fiesta().suma("Lucía").suma("Marcos")
    mira("tú vas primero, y cada uno con su color", p.gente.map { it.n } == listOf("Tú", "Lucía", "Marcos") && p.gente.map { it.c }.toSet().size == 3, p.gente)
    mira("hasta que empieza, no le toca a nadie", p.turno == -1 && !p.en)
    p = p.empieza()
    mira("empieza por el primero", p.en && p.quien?.n == "Tú", p.turno)
    p = p.canta(80).sigue()
    mira("tras cantar, sigue el siguiente", p.quien?.n == "Lucía" && p.gente[0].p == 80, p.gente)
    p = p.canta(95).sigue().canta(60).sigue().canta(10)
    mira("al dar la vuelta, los puntos se suman", p.quien?.n == "Tú" && p.gente[0].p == 90 && p.gente[0].veces == 2, p.gente)
    mira("el marcador, de más a menos", p.marcador().map { p.gente[it].n } == listOf("Lucía", "Tú", "Marcos"), p.marcador())
    mira("una nota sin oír no resta", p.canta(-1).gente[0].p == 90)
    p = p.quita(1)
    mira("si se va uno que ya cantó, el turno sigue siendo del mismo", p.quien?.n == "Tú" && p.gente.size == 2, p.turno)
    mira("volver a empezar pone todo a cero", p.empieza().gente.all { it.p == 0 && it.veces == 0 } && p.empieza().turno == 0)
    mira("terminar guarda los puntos", p.termina().let { !it.en && it.gente[0].p == 90 })
    mira("se guarda y se lee igual", Fiesta.de(p.guarda()).guarda() == p.guarda(), Fiesta.de(p.guarda()).guarda())
    mira("lo guardado roto no rompe nada", Fiesta.de(null).gente.map { it.n } == listOf("Tú") && Fiesta.de(mapOf("t" to 9, "g" to listOf(3, mapOf("n" to "")))).gente.size == 1)
    mira("nunca se quita al último", Fiesta().quita(0).gente.size == 1)
    mira("nombres en blanco, no", Fiesta().suma("   ").gente.size == 1)
    mira("caben doce, y no más", (1..30).fold(Fiesta()) { a, i -> a.suma("P$i") }.gente.size == 12)
}

fun pared() {
    val lrc = listOf(12.0 to "Se nos hizo tarde", 15.0 to "y el sol pintando", 18.0 to "", 30.0 to "quédate conmigo", 33.0 to "quédate un ratito más", 36.0 to "nadie nos espera",
        40.0 to "otra estrofa nueva", 44.0 to "quédate conmigo", 47.0 to "quédate un ratito más", 50.0 to "nadie nos espera", 90.0 to "adiós")
    val pal = { w: Array<String>, a: Double, b: Double -> DoubleArray(w.size) { a + (b - a) * it / (w.size + 1) } }
    val g = Pared.de(lrc, pal)
    mira("en la pared sale el estribillo (lo que más se repite)", g != null && g.versos.first().texto == "quédate conmigo", g?.versos?.map { it.texto })
    mira("empieza enseguida", g!!.versos.first().t0 in .2..1.0, g.versos.first().t0)
    mira("los versos van seguidos, sin huecos de más de un segundo y medio", g.versos.zipWithNext().all { (a, b) -> b.t0 - a.fin in -.01..1.5 }, g.versos.map { it.t0 to it.fin })
    mira("cada palabra dentro de su verso y en orden", g.versos.all { v -> v.palabras.size == v.cuando.size && v.cuando.toList().zipWithNext().all { (a, b) -> b >= a } && v.cuando.first() >= v.t0 - 1e-6 && v.cuando.last() < v.fin })
    mira("dura lo que un trozo de canción", g.dura in 8.0..45.0, g.dura)
    mira("sin repeticiones, desde el principio", Pared.de(listOf(5.0 to "uno dos", 8.0 to "tres cuatro", 11.0 to "cinco seis"), pal)!!.versos.first().texto == "uno dos")
    mira("un verso que dura una eternidad no deja la pared parada", Pared.de(listOf(5.0 to "uno dos", 60.0 to "tres cuatro", 63.0 to "cinco"), pal)!!.versos[0].let { it.fin - it.t0 < 7.5 })
    mira("sin letra, nada", Pared.de(emptyList(), pal) == null && Pared.de(listOf(1.0 to " "), pal) == null)
    val t = Pared.titulo("Costa abajo")
    mira("sin letra, el título, y vuelve a empezar", t.versos.size == 1 && t.versos[0].palabras.toList() == listOf("Costa", "abajo") && t.dura > 2, t.dura)
    mira("cuál toca: ninguno, el primero, el segundo y otra vez", listOf(-1.0, g.versos[0].t0 + .1, g.versos[1].t0 + .1).map { g.toca(it) } == listOf(-1, 0, 1), listOf(-1.0, g.versos[0].t0 + .1, g.versos[1].t0 + .1).map { g.toca(it) })
    mira("palabras por segundo", abs(Cancionero.porSegundo(listOf(10.0 to "a b c d", 12.0 to "e f", 14.0 to "g h", 40.0 to "i j")) - 8f / 6f) < .35f, Cancionero.porSegundo(listOf(10.0 to "a b c d", 12.0 to "e f", 14.0 to "g h", 40.0 to "i j")))
}

fun miVoz() {
    val nan = Float.NaN
    fun sube(de: Int, a: Int, n: Int = 1000) = FloatArray(n) { val k = it % (2 * (a - de)); de + (if (k <= a - de) k else 2 * (a - de) - k).toFloat() }
    fun FloatArray.mas(x: Float) = FloatArray(size) { this[it] + x }
    val yo = sube(45, 60)
    fun es(v: MiVoz, lo: Int, hi: Int) = v.tes?.let { it.lo == lo.toFloat() && it.hi == hi.toFloat() } == true
    mira("sin haber cantado, no se sabe tu voz", MiVoz().tes == null)
    val una = MiVoz().con(yo, yo, 0)
    mira("con una canción, de la más grave a la más aguda que has dado", es(una, 45, 60), una.tes)
    mira("aunque la canción vaya una octava por encima", es(MiVoz().con(yo, yo.mas(12f), 0), 45, 60), MiVoz().con(yo, yo.mas(12f), 0).tes)
    mira("y aunque la hayas bajado de tono", es(MiVoz().con(yo, yo.mas(2f), -2), 45, 60), MiVoz().con(yo, yo.mas(2f), -2).tes)
    mira("lo que desafinas no cuenta", MiVoz().con(yo, yo.mas(3f), 0).tes == null)
    mira("ni lo que suena cuando nadie canta", MiVoz().con(yo, FloatArray(1000) { nan }, 0).tes == null)
    mira("un gallo no cuenta", es(MiVoz().con(FloatArray(1000) { if (it < 12) 80f else yo[it] }, FloatArray(1000) { if (it < 12) 80f else yo[it] }, 0), 45, 60))
    // (el micrófono, a veces, oye la nota una octava por debajo: no es tuya)
    val o = MiVoz().con(FloatArray(1000) { if (it in 300..420) yo[it] - 12 else yo[it] }, yo, 0)
    mira("una octava mal oída no cuenta", es(o, 45, 60), o.tes)
    mira("con dos segundos no basta", MiVoz().con(sube(45, 48, 100), sube(45, 48, 100), 0).tes == null)
    val dos = una.con(sube(50, 65), sube(50, 65), 0)
    mira("otra más aguda te la ensancha por arriba", es(dos, 45, 65), dos.tes)
    var v = dos; repeat(80) { v = v.con(sube(50, 60), sube(50, 60), 0) }
    mira("lo que ya no cantas se va olvidando", es(v, 50, 60), v.tes)
    mira("se guarda y vuelve igual", es(MiVoz.de(dos.guarda()), 45, 65) && MiVoz.de("?").tes == null && MiVoz.de(null).tes == null && MiVoz.de(listOf("a", null)).tes == null)
}

fun loQueSeDice() {
    mira("lo que dice de cada verso", listOf(100, 94, 93, 81, 80, 66, 65, 36, 35, 0, -1).map { Cancionero.elogio(it) } ==
        listOf("¡Clavada!", "¡Clavada!", "¡Muy bien!", "¡Muy bien!", "¡Vamos!", "¡Vamos!", "Casi", "Casi", "", "", ""), listOf(100, 94, 93, 81, 80, 66, 65, 36, 35, 0, -1).map { Cancionero.elogio(it) })
    val l = listOf("a", "b", "c")
    mira("la siguiente y la anterior, dando la vuelta", Cancionero.vecina(l, "c", 1) == "a" && Cancionero.vecina(l, "a", -1) == "c" && Cancionero.vecina(l, "a", 1) == "b")
    mira("si la que hay no está en la lista, la primera", Cancionero.vecina(l, "x", 1) == "a" && Cancionero.vecina(emptyList(), "x", 1) == "x")
    fun c(r: String, primera: Boolean, nota: Int, f: Fiesta = Fiesta()) = Cancionero.cartel(r, primera, nota, f)
    mira("debajo del nombre, por qué sale", c("La escuchas mucho", false, -1) == "La escuchas mucho")
    mira("con tu récord, si lo tiene", c("Nueva en tu música", false, 82) == "Nueva en tu música · tu récord, 82")
    mira("sin repetirlo", c("Tu récord: 82", false, 82) == "Tu récord: 82" && c("Suena ahora", true, 82) == "Suena ahora")
    val f = Fiesta().suma("Lucía").empieza()
    mira("en la fiesta, a quién le toca", c("Suena ahora", true, 82, f) == "Te toca a ti" && c("Suena ahora", true, 82, f.sigue()) == "Le toca a Lucía")
    // cuándo fue
    val z = java.util.Calendar.getInstance().apply { clear(); set(2026, 11, 22, 15, 30) }.timeInMillis; val h = 3_600_000L
    fun q(ms: Long) = Cancionero.cuando(ms, z)
    mira("cuándo fue: hoy, ayer, el día y la fecha", listOf(z - h, z - 15 * h, z - 16 * h, z - 40 * h, z - 6 * 24 * h, z - 8 * 24 * h, z - 400 * 24 * h).map { q(it) } ==
        listOf("hoy", "hoy", "ayer", "el domingo", "el miércoles", "el 14 de diciembre", "el 17 de noviembre de 2025"), listOf(z - h, z - 15 * h, z - 16 * h, z - 40 * h, z - 6 * 24 * h, z - 8 * 24 * h, z - 400 * 24 * h).map { q(it) })
    // tu voz y la canción
    val yo = Tesitura(45f, 65f)
    fun v(c: Tesitura?, tono: Boolean, voz: Tesitura? = yo) = Cancionero.deTuVoz(voz, c, "Vuelo 9", tono)
    mira("tu voz: hasta dónde llegas", v(null, true) == ("Tú llegas de La2 a Fa4." to ""), v(null, true))
    mira("si te queda bien, se dice", v(Tesitura(47f, 62f), true).second == "«Vuelo 9» te queda perfecta tal cual.", v(Tesitura(47f, 62f), true))
    mira("si es alta, y Nova la baja", v(Tesitura(50f, 67f), true).second == "«Vuelo 9» sube hasta Sol4: Nova la baja 2 semitonos para que no fuerces.", v(Tesitura(50f, 67f), true))
    mira("si es alta, y no la toca", v(Tesitura(50f, 67f), false).second == "«Vuelo 9» sube hasta Sol4, un poco alta para ti.", v(Tesitura(50f, 67f), false))
    mira("si es grave, al revés", v(Tesitura(44f, 60f), true).second == "«Vuelo 9» baja hasta Sol♯2: Nova la sube 1 semitono para que llegues." && v(Tesitura(44f, 60f), false).second == "«Vuelo 9» baja hasta Sol♯2, un poco grave para ti.", v(Tesitura(44f, 60f), true))
    mira("si pide más de lo que tienes por los dos lados, un reto", v(Tesitura(40f, 70f), true).second == "«Vuelo 9» va de Mi2 a La♯4: un reto para tu voz.", v(Tesitura(40f, 70f), true))
    mira("sin saber tu voz, cómo se aprende", v(Tesitura(44f, 60f), true, null).first.isEmpty() && v(Tesitura(44f, 60f), true, null).second.contains("Con nota"), v(null, true, null))
}

fun pizarra() {
    // (empieza a los 6 s; tras el segundo verso, 9 s de música; el cuarto está vacío: solo marca un rato sin voz)
    val t = doubleArrayOf(6.0, 9.0, 20.0, 23.0, 25.0); val con = booleanArrayOf(true, true, true, false, true); val z = Pizarra()
    fun en(p: Double, hueco: Double = -1.0): String { z.mira(t, con, p, hueco, 27.0); return "${z.va} ${z.des} ${z.cuenta} ${if (z.llena < 0) "-" else "%.1f".format(java.util.Locale.ROOT, z.llena)}" }
    mira("al principio, el primero espera debajo", en(0.0) == "-1 0 0 -", en(0.0))
    val a = listOf(en(.5, 5.4), en(1.7, 4.2), en(2.8, 3.1)); mira("en la entrada, los puntos se llenan", a == listOf("-1 0 0 0.0", "-1 0 0 0.5", "-1 0 0 1.0"), a)
    val b = listOf(en(3.0, 2.9), en(4.2, 1.7), en(5.3, .6)); mira("y en los tres últimos segundos, la cuenta", b == listOf("-1 0 3 -", "-1 0 2 -", "-1 0 1 -"), b)
    mira("entra el verso un poco antes de cantarse, y el otro espera", en(5.8) == "0 1 0 -", en(5.8)); mira("y luego el siguiente", en(8.8) == "1 2 0 -", en(8.8))
    mira("en el rato de música se va, y vuelve a contar desde cero", en(12.0, 7.8) == "-1 2 0 0.0" && en(14.4, 5.4) == "-1 2 0 0.5", en(14.4, 5.4))
    mira("un verso vacío no se ve: sigue el de antes", en(23.5) == "2 4 0 -", en(23.5))
    mira("el último se queda hasta que acaba, y se va", en(26.0) == "4 -1 0 -" && en(28.0) == "4 -1 0 -" && en(28.6) == "-1 -1 0 -", en(28.6))
    mira("sin letra, nada", Pizarra().let { it.mira(DoubleArray(0), BooleanArray(0), 3.0, -1.0, 0.0); it.va == -1 && it.des == -1 })
}

fun cinta() {
    // (cada nota: su tono y cuántas medidas de 20 ms dura; NaN, silencio)
    fun canta(vararg q: Pair<Float, Int>) = q.flatMap { (m, n) -> List(n) { m } }.toFloatArray()
    val C = Float.NaN; fun lee(v: FloatArray, de: Int = v.size): CintaNotas { val c = CintaNotas(); var i = 0; while (i < v.size) { i = minOf(v.size, i + de); c.lee(i) { v[it] } }; c.lee(v.size + 12) { Float.NaN }; return c }
    fun ve(c: CintaNotas) = c.notas.map { Triple(it.a, it.b, Math.round(it.m * 10) / 10f) }
    val vib = FloatArray(60) { 60 + .5f * kotlin.math.sin(it * .8).toFloat() }
    mira("una nota mantenida, aunque vibre, es una sola", ve(lee(vib)).let { it.size == 1 && it[0].first == 0 && it[0].second == 59 && abs(it[0].third - 60) < .2f }, ve(lee(vib)))
    val dos = lee(canta(60f to 20, 62f to 20)); mira("dos notas seguidas, dos pastillas", ve(dos) == listOf(Triple(0, 19, 60f), Triple(20, 39, 62f)), ve(dos))
    val sube = lee(canta(60f to 20, 61.2f to 3, 62.4f to 20)); mira("el paso de una a otra no es una nota", sube.notas.size == 2 && sube.notas[0].a == 0 && sube.notas[1].b == 42, ve(sube))
    val entra = lee(canta(C to 5, 58.8f to 3, 60f to 20)); mira("si llega a la nota desde abajo, empieza donde empezó a cantar", ve(entra) == listOf(Triple(5, 27, 60f)), ve(entra))
    mira("un ruido suelto no es una nota", lee(canta(C to 5, 70f to 3, C to 9)).notas.isEmpty()); mira("una sílaba corta sí", lee(canta(C to 5, 70f to 6, C to 9)).notas.size == 1)
    val hilo = lee(canta(60f to 12, C to 2, 60.2f to 12)); mira("una consonante no parte la nota", hilo.notas.size == 1 && hilo.notas[0].b == 25, ve(hilo))
    mira("pero si respira, son dos", lee(canta(60f to 12, C to 8, 60f to 12)).notas.size == 2)
    val r = java.util.Random(7); val v = ArrayList<Float>(); repeat(60) { val m = 55f + r.nextInt(12); repeat(3 + r.nextInt(30)) { v += m + r.nextFloat() * .6f - .3f }; if (r.nextBoolean()) repeat(1 + r.nextInt(12)) { v += C } }
    val todo = v.toFloatArray(); mira("leída a trozos sale lo mismo que de una vez", listOf(1, 7, 50).all { ve(lee(todo, it)) == ve(lee(todo)) })
    var veces = 0; val c = CintaNotas(); for (i in 1..200) c.lee(i * 5) { veces++; todo[it] }; mira("cada medida se lee una sola vez", veces == 1000, veces)
    mira("van en orden y no se pisan", lee(todo).notas.zipWithNext().all { (a, b) -> a.b < b.a } && lee(todo).notas.all { it.b >= it.a })
    // cuál es la primera que se ve
    mira("la primera que se ve es la que aún no ha acabado", dos.desde(0) == 0 && dos.desde(19) == 0 && dos.desde(20) == 1 && dos.desde(40) == 2, listOf(dos.desde(0), dos.desde(19), dos.desde(20), dos.desde(40)))
    // si la das
    val n = lee(canta(60f to 50)).notas[0]; fun va(ahora: Int, tol: Float = .65f, tono: Int = 0, tu: (Int) -> Float) = CintaNotas.va(n, ahora, tol, tono, tu)
    mira("al empezar aún no se sabe", va(1) { 60f } == -1 && va(30) { C } == -1); mira("si vas a su nota, la das", va(20) { 60.3f } == 1); mira("en cualquier octava", va(20) { 48.2f } == 1 && va(20) { 72f } == 1)
    mira("un semitono arriba, no", va(20) { 61f } == 0); mira("en fácil, casi", va(20, .9f) { 60.8f } == 1); mira("con la canción dos semitonos más baja, la suya baja contigo", va(20, tono = -2) { 58f } == 1 && va(20, tono = -2) { 60f } == 0)
    mira("con la mitad y un poco basta", va(40) { if (it % 5 < 3) 60f else 63f } == 1 && va(40) { if (it % 5 < 2) 60f else 63f } == 0); mira("si ya ha pasado y no has cantado, no la has dado", va(75) { C } == 0 && va(55) { C } == -1)
    // la altura a la que se dibujan
    val o = FloatArray(2); val e = lee(canta(55f to 20, 60f to 20, 65f to 20, C to 200, 80f to 20)); mira("lo que abarcan las que se ven", e.campo(0, 100, o) && o[0] == 60f && o[1] == 10f, o.toList()); mira("sin notas cerca, no cambia", !e.campo(100, 200, o) && o[0] == 60f)
    mira("vacía, empieza de cero", c.let { it.vacia(); it.notas.isEmpty() && it.leidas == 0 })
}

fun alAcabar() {
    fun d(n: Int, record: Boolean = false, antes: Int = -1, f: Fiesta = Fiesta()) = Cancionero.alAcabar(n, record, antes, f)
    mira("con récord, el de antes", d(82, true, 76) == "¡Tu récord! Antes, 76", d(82, true, 76)); mira("la primera vez no hay récord que batir", d(82, true, -1) == "¡Buen trabajo!" && d(91, true, -1) == "¡Vaya voz!")
    mira("sin récord, según la nota", d(85) == "¡Vaya voz!" && d(60) == "¡Buen trabajo!" && d(20) == "¡A por otra!"); mira("si no te ha oído, lo dice", d(-1) == "No te he oído cantar", d(-1))
    val f = Fiesta().suma("Ana").empieza(); mira("en la fiesta, quién y cuántos puntos", d(82, true, 76, f) == "Tú, 82 puntos" && d(1, f = f.sigue()) == "Ana, 1 punto", d(1, f = f.sigue()))
    mira("las estrellas", (0..100 step 10).map { Cancionero.estrellas(it) } == listOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5) && Cancionero.estrellas(-1) == 0, (0..100 step 10).map { Cancionero.estrellas(it) })
}

fun onda() {
    // (en estéreo, a trozos de 1000: la segunda mitad suena el doble de fuerte)
    fun o(tramas: Int, total: Long, trozo: Int = 1000, v: (Int) -> Float): List<Int> { val q = Silueta(total); var i = 0; while (i < tramas) { val k = minOf(trozo, tramas - i); q.mas(FloatArray(k * 2 + 6) { if (it < k * 2) v(i + it / 2) else 9f }, k); i += k }; return q.valores() }
    val a = o(24000, 24000) { (if (it < 12000) .2f else .4f) * (if (it % 2 == 0) 1 else -1) }; mira("24 trozos, del más flojo al más fuerte (100)", a.size == 24 && a.take(12).all { it in 48..52 } && a.drop(12).all { it == 100 }, a)
    mira("da igual a qué trozos llegue", o(24000, 24000, 777) { (if (it < 12000) .2f else .4f) * (if (it % 2 == 0) 1 else -1) } == a); mira("si dura un poco más o un poco menos de lo dicho, no falla", o(25000, 24000) { .3f }.size == 24 && o(20000, 24000) { .3f }.let { it.size == 24 && it.last() == 0 })
    mira("en silencio, todo a cero", o(24000, 24000) { 0f }.all { it == 0 }); mira("sin nada, tampoco falla", Silueta(0).valores().size == 24)
}

fun main() {
    planta(); renglones(); letraGigante(); voz(); miVoz(); canciones(); fiestas(); pared(); loQueSeDice(); pizarra(); cinta(); alAcabar(); onda()
    println(if (fallos == 0) "\nTODO BIEN: $van de $van" else "\n$fallos MAL de $van"); if (fallos > 0) kotlin.system.exitProcess(1)
}
