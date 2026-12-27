// 9.0 beta 4 · Prueba en el ordenador de la línea de un remix (Trozos.kt): qué trozo suena, de qué canción es, cómo entra y cómo se
// dice. Uso: pruebas/mezcla/trozos.sh
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
fun es(que: String, sale: Any?, debe: Any?) = mira(que, sale == debe, "$sale (debe ser $debe)")

/** Como lo escribe NovaQC.lineaJson. */
fun sec(k: String, n: String, t0: Double, t1: Double, p: Int, c: String, i: String = "", u: String = "") =
    """{"k":"$k","n":"$n","t0":$t0,"t1":$t1,"j0":${(t0 / 2).toInt()},"j1":${(t1 / 2).toInt()},"p":$p,"b":false,"c":"$c","i":"$i"${if (u.isEmpty()) "" else ""","u":"$u""""}}"""
fun linea(vararg s: String) = """{"forma":"x","genero":"","estilo":0,"banda":false,"secciones":[${s.joinToString(",")}]}"""

fun main() {
    println("== leerla")
    val js = linea(sec("intro", "Intro", 0.0, 8.0, 0, "Faro", "a"), sec("estribillo", "Estribillo", 8.0, 24.0, 0, "Faro", "a"), sec("estrofa", "Estrofa", 24.0, 40.0, 1, "Marea", "b", "eco"),
        sec("estribillo", "Estribillo", 40.0, 56.0, 2, "Faro", "a", "salto"), sec("puente", "Puente", 56.0, 64.0, 3, "Faro", "a", "salto"), sec("final", "Final", 64.0, 80.0, 4, "Marea", "b", "fundido"))
    val l = Trozos.lee(js)
    es("sus trozos", l.map { it.k }, listOf("intro", "estribillo", "estrofa", "estribillo", "puente", "final")); es("con su sitio", listOf(l[2].t0, l[2].t1, l[2].j0, l[2].j1), listOf(24.0, 40.0, 12, 20))
    es("de qué canción y cómo entra", listOf(l[2].c, l[2].i, l[2].u, l[2].p), listOf("Marea", "b", "eco", 1)); es("si sigue la misma, no entra de ninguna manera", l[1].u, "")
    es("sin línea, ninguno", Trozos.lee("").size + Trozos.lee("{}").size + Trozos.lee("{\"secciones\":7}").size, 0)
    val vieja = Trozos.lee("""{"secciones":[{"k":"drop","n":"Drop","t0":0,"t1":10,"j0":0,"j1":5,"c":"Faro"}]}"""); es("los de antes no traen la canción ni cómo entra", listOf(vieja[0].c, vieja[0].i, vieja[0].u, vieja[0].p), listOf("Faro", "", "", -1))

    println("== cuál suena")
    es("al empezar", Trozos.en(l, 0.0), 0); es("en medio", Trozos.en(l, 30.0), 2); es("justo en el borde, el que entra", Trozos.en(l, 40.0), 3); es("al acabar, el último", Trozos.en(l, 90.0), 5); es("antes de empezar, ninguno", Trozos.en(l, -1.0), -1); es("sin trozos, ninguno", Trozos.en(emptyList(), 3.0), -1)

    println("== las canciones, por orden")
    es("cada una, una vez", Trozos.canciones(l), listOf("a", "b")); es("en los de antes, por su título", Trozos.canciones(vieja), listOf("Faro")); es("de cuál es cada trozo", l.map { Trozos.de(l, it) }, listOf(0, 0, 1, 0, 0, 1))
    val banda = Trozos.lee(linea(sec("intro", "Intro", 0.0, 8.0, -1, ""), sec("drop", "Drop", 8.0, 30.0, 0, "Faro", "a", ""))); es("lo de la banda no es de ninguna", banda.map { Trozos.de(banda, it) }, listOf(-1, 0))

    println("== qué es")
    es("con varias canciones, de cuál", Trozos.que(l, 1), "Estribillo de «Faro»"); es("con una sola, no hace falta", Trozos.que(vieja, 0), "Drop"); es("lo que toca la banda", Trozos.que(banda, 0), "Intro de mi banda"); es("fuera de la línea, nada", Trozos.que(l, 9), "")

    println("== cómo entra")
    es("la primera, de ninguna manera", Trozos.como(l, 0), ""); es("si sigue la misma, tampoco", Trozos.como(l, 1), ""); es("con el eco de la otra", Trozos.como(l, 2), "Entra con el eco de «Faro»")
    es("un salto desde otra canción le contesta", Trozos.como(l, 3), "Le contesta a «Marea»"); es("un salto en la misma canción", Trozos.como(l, 4), "Salta aquí sin perder el compás"); es("fundida", Trozos.como(l, 5), "Se funde con «Faro»")
    fun con(u: String) = Trozos.lee(linea(sec("estrofa", "Estrofa", 0.0, 8.0, 0, "Faro", "a"), sec("estrofa", "Estrofa", 8.0, 16.0, 1, "Marea", "b", u))).let { Trozos.como(it, 1) }
    es("un corte", con("corte"), "Entra con un corte limpio"); es("un bucle", con("bucle"), "Entra tras un bucle de «Faro»"); es("un filtro", con("filtro"), "Entra mientras «Faro» se va con un filtro"); es("un mashup", con("mashup"), "Su voz entra sobre la música de «Faro»"); es("a tu manera, en el Estudio", con("personal"), "Entra como tú la pusiste")
    es("si no se sabe cómo, nada", con("otra cosa"), ""); es("sin saberlo (los de antes), nada", con(""), "")
    mira("ninguno se queda sin decir", listOf("fundido", "bucle", "eco", "filtro", "corte", "personal", "mashup", "cortes", "drop", "salto").all { con(it).isNotEmpty() }, listOf("fundido", "bucle", "eco", "filtro", "corte", "personal", "mashup", "cortes", "drop", "salto").filter { con(it).isEmpty() })
    es("las veces que salta o se contestan", Trozos.saltos(l), 2)

    println("== cómo se dibuja")
    for (k in listOf("intro", "estrofa", "estribillo", "subida", "drop", "respiro", "puente", "ritmo", "final", "")) { val (a, b) = Trozos.alto(k); mira("«$k» cabe", a in .1f..1f && b in .1f..1f, "$a $b") }
    mira("el estribillo y el drop, los más altos", listOf("estribillo", "drop").all { Trozos.alto(it) == (1f to 1f) }, ""); mira("la subida sube y el final baja", Trozos.alto("subida").let { it.second > it.first } && Trozos.alto("final").let { it.second < it.first }, "")

    println("== sus rayas")
    val w = 353f; val r = Trozos.rayas(l, w, 3.5f, 3f); val total = 80.0; fun de(k: Int) = r.x.indices.filter { r.k[it] == k }
    mira("caben, de izquierda a derecha", r.x.isNotEmpty() && r.x.first() >= 0f && r.x.last() <= w && r.x.toList().zipWithNext().all { (a, b) -> b > a }, "${r.x.firstOrNull()} ${r.x.lastOrNull()}")
    mira("cada una, dentro de su trozo y sin tocar el siguiente", r.x.indices.all { i -> val t = l[r.k[i]]; r.x[i] >= (t.t0 / total * w).toFloat() - .01f && r.x[i] <= (t.t1 / total * w).toFloat() - 3f + .01f }, "")
    mira("todos los trozos tienen alguna", l.indices.all { de(it).isNotEmpty() }, l.indices.map { de(it).size }); mira("el doble de largo, el doble de rayas (más o menos)", kotlin.math.abs(de(1).size - 2 * de(0).size) <= 2, "${de(0).size} ${de(1).size}")
    mira("su altura, entre .08 y 1", r.h.all { it in .08f..1f }, "${r.h.minOrNull()} ${r.h.maxOrNull()}"); fun media(k: Int) = de(k).map { r.h[it] }.average()
    mira("el estribillo, más alto que la estrofa y la estrofa, más que la intro", media(1) > media(2) + .15 && media(2) > media(0) + .1, "${media(0)} ${media(2)} ${media(1)}")
    val sube = Trozos.lee(linea(sec("subida", "Subida", 0.0, 30.0, 0, "Faro", "a"), sec("drop", "Drop", 30.0, 60.0, 0, "Faro", "a"))); val s = Trozos.rayas(sube, w, 3.5f, 3f); val su = s.h.filterIndexed { i, _ -> s.k[i] == 0 }
    mira("la subida, de menos a más", su.takeLast(8).average() > su.take(8).average() + .25, "${su.take(8).average()} ${su.takeLast(8).average()}"); mira("no son todas iguales: parece música", s.h.filterIndexed { i, _ -> s.k[i] == 1 }.toSet().size > 8, "")
    es("siempre las mismas", Trozos.rayas(l, w, 3.5f, 3f).h.toList(), r.h.toList())
    val muchos = Trozos.lee(linea(*Array(60) { sec("estrofa", "Estrofa", it * 5.0, it * 5.0 + 5, it, "Faro", "a") })); val m = Trozos.rayas(muchos, 200f, 3.5f, 3f); mira("aunque sean muy cortos, ninguno se queda sin raya", (0 until 60).all { k -> m.k.any { it == k } }, m.k.toSet().size)
    es("sin trozos, ninguna", Trozos.rayas(emptyList(), w, 3.5f, 3f).x.size, 0)

    println("== la línea de un mashup")
    val mh = Trozos.lee(Trozos.delMashup("a", "Faro \"en vivo\"", "b", "Marea", 12.0, 130.0, 150.0, 200.0))
    es("la música sola, la voz de la otra encima, otra vez sola y su propia voz", mh.map { it.k }, listOf("base", "voz", "base", "suya")); es("cada cosa en su sitio", mh.map { listOf(it.t0, it.t1) }, listOf(listOf(0.0, 12.0), listOf(12.0, 130.0), listOf(130.0, 150.0), listOf(150.0, 200.0)))
    es("de quién es", mh.map { it.i }, listOf("b", "a", "b", "b")); es("cómo se dice", mh.indices.map { Trozos.que(mh, it) }, listOf("La música de «Marea»", "La voz de «Faro \"en vivo\"»", "La música de «Marea»", "La voz de «Marea»"))
    es("y cómo entra", mh.indices.map { Trozos.como(mh, it) }, listOf("", "Entra sobre la música de «Marea»", "", "Vuelve su propia voz")); mira("la voz, lo más alto", Trozos.alto("voz").first == 1f && Trozos.alto("base").first < .6f, "")
    fun ks(entra: Double, acaba: Double, vuelve: Double) = Trozos.lee(Trozos.delMashup("a", "Faro", "b", "Marea", entra, acaba, vuelve, 200.0)).let { x -> x.joinToString(" ") { it.k } + (if (x.last().t1 == 200.0 && x.first().t0 == 0.0 && x.zipWithNext().all { (p, q) -> p.t1 == q.t0 }) "" else " ¡con huecos!") }
    es("si su voz no vuelve, acaba la música sola", ks(12.0, 130.0, -1.0), "base voz base"); es("si la voz llega hasta el final, nada más", ks(12.0, 200.0, -1.0), "base voz"); es("si entra nada más empezar", ks(.3, 130.0, 131.0), "voz suya"); es("si vuelve antes de que acabe la otra, desde ahí", ks(12.0, 130.0, 128.0), "base voz suya")

    println("== la línea de una mezcla de DJ")
    val mz = Trozos.lee(Trozos.deMezcla(listOf("a", "b", "c"), listOf("Faro", "Marea", "Pulso"), doubleArrayOf(0.0, 100.0, 220.0), 300.0))
    es("una detrás de otra", mz.map { listOf(it.i, it.t0, it.t1) }, listOf(listOf("a", 0.0, 100.0), listOf("b", 100.0, 220.0), listOf("c", 220.0, 300.0))); es("se dice cuál es, y ya está", mz.indices.map { Trozos.que(mz, it) + "|" + Trozos.como(mz, it) }, listOf("«Faro»|", "«Marea»|", "«Pulso»|"))
    es("la primera, desde el principio", Trozos.lee(Trozos.deMezcla(listOf("a", "b"), listOf("Faro", "Marea"), doubleArrayOf(14.0, 90.0), 200.0)).map { it.t0 }, listOf(0.0, 90.0)); es("si no cuadran, ninguna", Trozos.deMezcla(listOf("a"), listOf("Faro"), doubleArrayOf(0.0, 9.0), 20.0), "")

    println("== los colores de las canciones")
    fun lejos(a: Float, b: Float): Float { val d = kotlin.math.abs(a - b) % 360f; return minOf(d, 360f - d) }
    fun menor(q: List<Float>) = q.indices.flatMap { i -> q.indices.filter { it > i }.map { lejos(q[i], q[it]) } }.minOrNull() ?: 999f
    es("una sola, el suyo", Trozos.separa(listOf(285f)), listOf(285f)); es("si ya se distinguen, los suyos", Trozos.separa(listOf(10f, 120f, 250f)), listOf(10f, 120f, 250f))
    val dos = Trozos.separa(listOf(285f, 285f)); mira("dos iguales, se apartan", dos[0] == 285f && menor(dos) >= 40f, dos); val vuelta = Trozos.separa(listOf(10f, 350f)); mira("por el lado que tiene más cerca, dando la vuelta", lejos(vuelta[1], 330f) < 3f, vuelta)
    val ocho = Trozos.separa(List(8) { 200f }); mira("ocho iguales: todas distintas", menor(ocho) >= 22f, ocho); val quince = Trozos.separa(List(15) { 200f + it }); mira("quince, también", menor(quince) >= 11.9f, "${menor(quince)}")
    mira("siempre de 0 a 360", (dos + vuelta + ocho + quince).all { it in 0f..360f }, ""); es("ninguna canción, ningún color", Trozos.separa(emptyList()), emptyList<Float>())

    println("== las piezas del Estudio: una canción puede salir varias veces")
    es("la primera se llama como su canción; las demás, con su número", Piezas.nombra(listOf("a", "b", "a", "a", "b", "dev:12", "dev:12")), listOf("a", "b", "a~2", "a~3", "b~2", "dev:12", "dev:12~2"))
    es("de qué canción es cada una", listOf("a", "a~2", "dev:12~13", "yt:x_-9", "a~", "~2", "a~b").map { Piezas.de(it) }, listOf("a", "a", "dev:12", "yt:x_-9", "a~", "~2", "a~b"))
    es("otra vez: un nombre que no esté", listOf(Piezas.otra(listOf("a", "b"), "a"), Piezas.otra(listOf("a", "a~2", "a~3"), "a~2"), Piezas.otra(listOf("a", "a~3"), "a"), Piezas.otra(listOf("a~2"), "a"), Piezas.otra(emptyList(), "c")), listOf("a~2", "a~4", "a~2", "a", "c"))
    es("las canciones, una vez cada una", Piezas.canciones(listOf("a", "b", "a~2", "c~2", "b~2")), listOf("a", "b", "c")); es("qué vez es, y de cuántas", (0..3).map { Piezas.vez(listOf("a", "b", "a~3", "a~2"), it) }, listOf(1 to 3, 1 to 1, 2 to 3, 3 to 3))
    val hay = { c: String -> c != "z" }; es("se abren las que siguen en la biblioteca, sin repetir una pieza", Piezas.caben(listOf("a", "z", "a~2", "z~2", "a", "b"), 15, hay), listOf("a", "a~2", "b"))
    es("como mucho, tantas canciones distintas; sus otras veces, sí", Piezas.caben(listOf("a", "b", "a~2", "c", "b~2"), 2, hay), listOf("a", "b", "a~2", "b~2")); es("y tantas piezas", Piezas.caben(List(80) { if (it == 0) "a" else "a~${it + 1}" }, 15, hay).size, Piezas.MAX)
    es("con la canción de otro móvil, la misma pieza", listOf(Piezas.como("a~2", "z9"), Piezas.como("a", "z9")), listOf("z9~2", "z9")); es("cada nombre, una vez", Piezas.nombra(List(60) { "a" }).distinct().size, 60)

    println("== lo que se dice y se toca de cada pieza")
    val no = listOf("Intro", "Estrofa 1", "Estribillo 1", "Estrofa 2", "Estribillo 2", "Final"); val de = intArrayOf(0, 8, 24, 40, 56, 72)
    fun pa(a: Int, b: Int) = Piezas.parte(no, de, 80, a, b)
    es("si es una parte, esa", listOf(pa(24, 40), pa(56, 72), pa(72, 80)), listOf("Estribillo 1", "Estribillo 2", "Final")); es("si coge un poco de la de al lado, también", listOf(pa(22, 40), pa(24, 44), pa(26, 30)), listOf("Estribillo 1", "Estribillo 1", "Estribillo 1"))
    es("si coge dos, las dos", listOf(pa(8, 40), pa(32, 48)), listOf("Estrofa 1 y estribillo 1", "Estribillo 1 y estrofa 2")); es("si coge más, de cuál a cuál", listOf(pa(8, 56), pa(0, 80)), listOf("De estrofa 1 a estrofa 2", "De intro a final"))
    es("sin partes, o con una sola, nada", listOf(Piezas.parte(emptyList(), IntArray(0), 80, 0, 8), Piezas.parte(listOf("Estrofa"), intArrayOf(0), 80, 0, 8)), listOf("", ""))
    es("lo que lleva, contado", listOf(Piezas.dice("Estribillo 2", 16, null, 0), Piezas.dice("", 1, null, 1), Piezas.dice("Intro", 8, floatArrayOf(0f, 1f, 1f, 1f), 2), Piezas.dice("Intro", 8, floatArrayOf(0f, 1f, 0f, .5f), 0), Piezas.dice("Intro", 8, floatArrayOf(0f, 1f, 0f, 0f), 0), Piezas.dice("Intro", 8, FloatArray(4), 0), Piezas.dice("Intro", 8, floatArrayOf(.5f, 1f, 1f, 1f), 0)),
        listOf("Estribillo 2, 16\u00A0compases", "1\u00A0compás, 1\u00A0efecto", "Intro, 8\u00A0compases, sin\u00A0voz, 2\u00A0efectos", "Intro, 8\u00A0compases, sin\u00A0voz ni\u00A0bajo", "Intro, 8\u00A0compases, solo\u00A0batería", "Intro, 8\u00A0compases, en\u00A0silencio", "Intro, 8\u00A0compases"))
    es("si no cabe, sin los compases (si no tiene partes, con ellos)", listOf(Piezas.dice("Estribillo 2", 16, null, 0, true), Piezas.dice("Intro", 8, floatArrayOf(0f, 1f, 1f, 1f), 2, true), Piezas.dice("", 8, null, 1, true)), listOf("Estribillo 2", "Intro, sin\u00A0voz, 2\u00A0efectos", "8\u00A0compases, 1\u00A0efecto"))
    es("lo que se oye de su voz: sin ella, nada", listOf(Piezas.nivel(true, null, 0), Piezas.nivel(true, floatArrayOf(.5f, 1f, 1f, 1f), 0), Piezas.nivel(true, null, 1), Piezas.nivel(false, floatArrayOf(.5f, 1f, 1f, 1f), 0), Piezas.nivel(false, null, 3)), listOf(0f, 0f, 1f, .5f, 1f))
    es("cada toque: entera, floja, fuera y entera", listOf(1f, .5f, 0f, .3f).map { Piezas.sigue(it) }, listOf(.5f, 0f, 1f, 0f))
    println("== recortarla con el dedo")
    fun mu(cual: Int, k: Int, a: Int = 20, b: Int = 36) = Piezas.mueve(cual, k, a, b, 2, 79).toList()
    es("el principio, hasta dos compases del final", listOf(mu(0, 28), mu(0, -5), mu(0, 60)), listOf(listOf(28, 36), listOf(0, 36), listOf(34, 36)))
    es("el final, hasta donde llega la canción", listOf(mu(1, 50), mu(1, 200), mu(1, 3)), listOf(listOf(20, 50), listOf(20, 79), listOf(20, 22))); es("todo él, sin cambiar lo que dura", listOf(mu(2, 24), mu(2, -9), mu(2, 90)), listOf(listOf(24, 40), listOf(0, 16), listOf(63, 79)))
    es("lo que coge el dedo: un borde, o el trozo entero por el medio", listOf(90f, 104f, 150f, 196f, 230f, 10f).map { Piezas.coge(it, 100f, 200f, 18f) }, listOf(0, 0, 2, 1, 1, 0)); es("si es muy estrecho, por el medio también se mueve", listOf(98f, 103f, 108f).map { Piezas.coge(it, 100f, 106f, 18f) }, listOf(0, 2, 1))
    val bo = intArrayOf(0, 8, 24, 40, 80); es("cerca de donde empieza una de sus partes, se pega a ella", listOf(23, 25, 24, 27, 9).map { Piezas.iman(it, bo, 1) }, listOf(24, 24, 24, 27, 8))
    es("con más tirón, a la que tiene más cerca", listOf(Piezas.iman(21, bo, 3), Piezas.iman(11, bo, 9), Piezas.iman(17, bo, 9), Piezas.iman(12, bo, 3)), listOf(24, 8, 24, 12)); es("sin partes, a ninguna", Piezas.iman(21, IntArray(0), 3), 21)
    println("== de qué pieza es cada parte de la línea")
    fun li(vararg q: Int) = Trozos.lee("{\"secciones\":[" + q.withIndex().joinToString(",") { (i, x) -> "{\"k\":\"ritmo\",\"t0\":$i,\"t1\":${i + 1},\"p\":$x}" } + "]}")
    val lp = li(-1, 0, 0, 1, -1, 2, -1)
    es("lo de su banda va con la que entra después y, al final, con la última", lp.indices.map { Trozos.pieza(lp, it) }, listOf(0, 0, 0, 1, 2, 2, 2)); es("y las partes de cada pieza", (0..3).map { Trozos.dePieza(lp, it) }, listOf(0..2, 3..3, 4..6, IntRange.EMPTY)); es("sin saber de cuál, ninguna", Trozos.pieza(li(-1, -1), 0), -1)

    println("== deshacer")
    val d = Deshace<List<Int>>(3); mira("al principio no hay nada que deshacer", !d.hay() && d.vuelve() == null, ""); d.mira(listOf(1)); mira("ni con lo primero que se ve", !d.hay(), ""); d.mira(listOf(1)); mira("si no cambia nada, tampoco", !d.hay(), "")
    d.mira(listOf(1, 2)); d.mira(listOf(1, 2, 3)); es("se vuelve a lo de antes, paso a paso", listOf(d.vuelve(), d.vuelve(), d.vuelve()), listOf(listOf(1, 2), listOf(1), null)); mira("y ya no queda nada", !d.hay(), "")
    d.mira(listOf(1)); mira("ver otra vez lo que se ha recuperado no cuenta como un cambio", !d.hay(), ""); d.mira(listOf(9)); es("después se sigue como siempre", d.vuelve(), listOf(1)); for (k in 0 until 9) d.mira(listOf(k)); es("se guardan las últimas", List(5) { d.vuelve() }, listOf(listOf(7), listOf(6), listOf(5), null, null)); d.mira(listOf(5)); d.mira(listOf(4)); d.olvida(); mira("al abrir otro remix, se olvida", !d.hay(), "")

    println(if (fallos == 0) "TODO BIEN ($van)" else "$fallos de $van MAL"); if (fallos > 0) System.exit(1)
}
