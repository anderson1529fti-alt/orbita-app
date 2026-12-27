// 9.0 beta 3 · Prueba en el ordenador de lo que apetece según lo que Nova recuerda (Apego.kt). Hoy es miércoles 23 de diciembre de 2026, a las seis de la tarde.

private val HOY5 = ms(2026, 12, 23, 18)
private const val UN_DIA = 86_400_000L
/** [veces] escuchas de una canción, una por día hacia atrás desde hace [dias]. */
private fun puso(id: String, veces: Int, dias: Int = 1, hora: Int = 18, con: String = Con.MOVIL, pct: Double = .95, el: Boolean = false, art: String = "Artista $id", porDia: Int = 1): List<Escucha> =
    (0 until veces).flatMap { v -> (0 until porDia).map { k ->
        val c = java.util.Calendar.getInstance(MADRID); c.timeInMillis = HOY5 - (dias + v) * UN_DIA; c.set(java.util.Calendar.HOUR_OF_DAY, hora); c.set(java.util.Calendar.MINUTE, k * 5)
        Escucha(c.timeInMillis, id, 200 * pct, pct, false, hora, c.get(java.util.Calendar.DAY_OF_WEEK) - 1, "library", "Canción $id", art, false, con, el)
    } }
private fun apego(l: List<Escucha>, partes: Set<String> = emptySet(), cantadas: Map<String, Int> = emptyMap(), generos: Map<String, List<String>> = emptyMap()): Apego {
    val o = l.sortedBy { it.ts }; val m = Mes("", 0, 0, MADRID); var u: Escucha? = null; for (e in o) { m.suma(e, u); u = e }
    return Apego(o, Meses.cuenta(listOf(m)) { clave(it) }.all, HOY5, { clave(it) }, { generos[it] ?: emptyList() }, partes, cantadas)
}
private fun q(id: String, art: String = "Artista $id", generos: List<String> = emptyList()) = Apego.Cual(id, clave(art), generos)

fun pruebaApego() {
    println("\n— lo que apetece, con lo que recuerda")
    fun va(que: String, x: Double, de: Double, a: Double) = mira("$que (${Math.round(x * 100) / 100.0})", x in de..a, "$x, y tenía que estar entre $de y $a")

    // con qué se está oyendo
    val casa = puso("a", 12, con = Con.COCHE) + puso("b", 12, con = Con.AURICULARES) + puso("c", 6, con = Con.COCHE) + puso("c", 6, 8, con = Con.AURICULARES) + puso("d", 2, con = Con.COCHE) + puso("e", 1, con = Con.AURICULARES)
    val x = apego(casa)
    va("la del coche, en el coche, sube", x.con(q("a"), Con.COCHE), .3, 1.0); va("la de los auriculares, en el coche, baja", x.con(q("b"), Con.COCHE), -1.0, -.6)
    va("la que suena en los dos sitios se queda como está", x.con(q("c"), Con.COCHE), -.12, .12)
    mira("oída dos veces en el coche pesa menos que oída doce", x.con(q("d"), Con.COCHE) in .05..x.con(q("a"), Con.COCHE), x.con(q("d"), Con.COCHE))
    va("y de una que no conoce no dice nada", x.con(q("nueva"), Con.COCHE), 0.0, 0.0)
    va("si no sabe con qué suena, tampoco", x.con(q("a"), ""), 0.0, 0.0); va("ni con algo que casi no ha oído", x.con(q("a"), Con.ALTAVOZ), 0.0, 0.0)
    va("con siempre lo mismo, no hay nada que aprender", apego(puso("a", 9) + puso("b", 9)).con(q("a"), Con.MOVIL), -.01, .01)
    // lo que aprende vale para las que aún no ha oído: por su artista y por su estilo
    val g = mapOf("a" to listOf("rock"), "a2" to listOf("rock"), "b" to listOf("rap"), "b2" to listOf("rap"))
    val y = apego(puso("a", 9, con = Con.COCHE, art = "Estopa") + puso("a2", 9, con = Con.COCHE, art = "Estopa") + puso("b", 9, con = Con.AURICULARES, art = "Kase.O") + puso("b2", 9, con = Con.AURICULARES, art = "Kase.O"), generos = g)
    val otraDeEstopa = y.con(q("z", "Estopa", listOf("rock")), Con.COCHE); val otraDeRock = y.con(q("z", "Fito", listOf("rock")), Con.COCHE); val rap = y.con(q("z", "Fito", listOf("rap")), Con.COCHE)
    va("otra de quien pones en el coche", otraDeEstopa, .3, 1.0); va("otra de ese estilo", otraDeRock, .15, 1.0); mira("su artista dice más que su estilo", otraDeEstopa > otraDeRock, "$otraDeEstopa y $otraDeRock"); va("y una del estilo que no", rap, -1.0, -.2)

    // a qué hora y qué días: del miércoles 23, el sábado es el 19
    val z = apego((0 until 8).flatMap { puso("noche", 1, 4 + 7 * it, 23) } + (0 until 40).flatMap { d -> puso("diario", 1, 1 + d, 9) })
    va("la de los sábados por la noche, un sábado por la noche", z.rato(q("noche"), 23, 6), .5, 1.0); va("y un martes por la mañana, no", z.rato(q("noche"), 9, 2), -1.0, -.3)
    va("la de todas las mañanas, un martes por la mañana", z.rato(q("diario"), 9, 2), .05, 1.0)

    // lo que dejas a medias, lo que eliges, lo que repites
    val w = apego(puso("media", 6, pct = .5) + puso("entera", 6) + puso("tuya", 6, el = true) + puso("otra", 6) + puso("bucle", 3, porDia = 3) + puso("suelta", 9))
    va("la que siempre dejas a medias baja", w.tira("media"), -1.0, -.3); mira("la que oyes entera, no", w.tira("entera") >= 0, w.tira("entera"))
    mira("la que eliges tú tira más que la que viene sola", w.tira("tuya") > w.tira("otra") + .2, "${w.tira("tuya")} y ${w.tira("otra")}")
    mira("la que pones tres veces seguidas, más que la que suena un día y otro", w.tira("bucle") > w.tira("suelta") + .1, "${w.tira("bucle")} y ${w.tira("suelta")}")
    va("de una que no ha sonado no dice nada", w.tira("nueva"), 0.0, 0.0)
    val todoAMedias = apego(puso("a", 6, pct = .5) + puso("b", 6, pct = .5)); va("a quien lo deja todo a medias no se lo tiene en cuenta", todoAMedias.tira("a"), -.1, .1)
    mira("una sola vez a medias casi no pesa", apego(puso("a", 1, pct = .4) + puso("b", 9)).tira("a") in -.35..0.0, apego(puso("a", 1, pct = .4) + puso("b", 9)).tira("a"))
    // las partes que repites y las que cantas
    val v = apego(puso("a", 4) + puso("b", 4) + puso("c", 4), setOf("a"), mapOf("c" to 2)); mira("repetir una parte suma", v.tira("a") > v.tira("b") + .2, v.tira("a")); mira("cantarla, también", v.tira("c") > v.tira("b") + .1, v.tira("c"))
    // los gustos cambian: lo de esta semana manda más que lo de hace un año
    val u = apego(puso("antes", 4, 360, el = true) + puso("ahora", 4, el = true)); mira("lo que elegías hace un año pesa menos que lo de ahora", u.tira("antes") < u.tira("ahora") / 2, "${u.tira("antes")} y ${u.tira("ahora")}")

    // todo junto, y sin pasarse
    mira("la que siempre dejas a medias sale menos que una que no conoce", w.de(q("media"), Con.MOVIL, 18, 3) < w.de(q("nueva"), Con.MOVIL, 18, 3) - .6, w.de(q("media"), Con.MOVIL, 18, 3))
    val co = apego(puso("a", 12, con = Con.COCHE) + puso("tuya", 8, con = Con.AURICULARES, el = true)); mira("en el coche, una tuya que allí nunca ha sonado no se queda por detrás de una que no conoce", co.de(q("tuya"), Con.COCHE, 18, 3) > -.15, co.de(q("tuya"), Con.COCHE, 18, 3))
    va("en el coche, la del coche manda", x.de(q("a"), Con.COCHE, 18, 3) - x.de(q("b"), Con.COCHE, 18, 3), .8, 2.5)
    val todas = listOf(x, y, z, w, v, u).flatMap { p -> listOf("a", "b", "c", "media", "tuya", "noche", "nueva").flatMap { id -> Con.TODOS.flatMap { c -> listOf(3, 9, 23).map { h -> p.de(q(id), c, h, 6) } } } }
    mira("nunca sale más de dos puntos y medio", todas.all { it in -2.5..2.5 }, "${todas.minOrNull()} … ${todas.maxOrNull()}")
    mira("sin historia, nadie sube ni baja", apego(emptyList()).de(q("a"), Con.COCHE, 18, 3) == 0.0)
}
