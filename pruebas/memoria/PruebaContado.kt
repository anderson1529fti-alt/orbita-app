// 9.0 beta 3 · Prueba en el ordenador de lo que le cuentas a Nova y del diario de vuestras charlas, sin límite (Contado.kt), y de lo que
// te dice el día de una cita y al siguiente (Citas.kt). Uso: pruebas/memoria/memoria.sh

/** Lo guardado, como en la base de datos: por almacén y clave. */
private class Disco {
    val m = HashMap<String, LinkedHashMap<String, String>>(); var veces = 0
    val pon: (String, String, String?) -> Unit = { a, k, v -> veces++; val x = m.getOrPut(a) { LinkedHashMap() }; if (v == null) x.remove(k) else x[k] = v }
    fun de(a: String): List<Map<String, Any?>> = (m[a] ?: emptyMap<String, String>()).values.mapNotNull { Json.obj(Json.parseOr(it, null)) }
}
private fun t(m: Map<String, Any?>?) = Json.s(m?.get("t"))

fun pruebaContado() {
    val ya = ms(2026, 12, 23, 21); val d = Disco(); val c = Contado(::clave, d.pon)
    for (i in 1..500) c.pon("Dato número $i", ts = ya)
    mira("se quedan los quinientos, no solo los últimos sesenta", c.datos.size == 500 && t(c.datos.first()) == "Dato número 1", c.datos.size)
    mira("… cada uno con su clave, aunque se apunten a la vez", c.datos.map { Json.s(it["id"]) }.toSet().size == 500 && d.de("saber").size == 500)
    d.veces = 0; c.pon("Mi hermana se llama Ana", ts = ya + 1); mira("apuntar uno escribe uno", d.veces == 1, d.veces)
    c.pon("mi hermana se llama ANA", ts = ya + 2); mira("lo mismo dicho otra vez no se repite", c.datos.count { clave(t(it)) == "mi hermana se llama ana" } == 1)
    c.pon("Vives en Madrid", "vive", "Madrid", ya + 3); c.pon("Vives en Lima", "vive", "Lima", ya + 4)
    mira("dónde vives cambia, no se suma", c.datos.filter { it["k"] == "vive" }.map { it["v"] } == listOf("Lima") && d.de("saber").count { it["k"] == "vive" } == 1, c.datos.filter { it["k"] == "vive" })
    mira("en blanco no se apunta", c.pon("  ", ts = ya) == null && c.pon("…", ts = ya) == null)

    val e = Contado(::clave, d.pon); e.carga(d.de("saber").shuffled(), d.de("diario")); mira("vuelto a leer, igual y en su orden", e.datos == c.datos.map { Json.obj(Json.parse(Json.str(it))) }, "${e.datos.size} y ${c.datos.size}")
    val ana = c.datos.first { t(it) == "Mi hermana se llama Ana" || t(it) == "mi hermana se llama ANA" }; c.cambia(Json.s(ana["id"]), " Mi hermana se llama Eva. "); mira("se puede cambiar", c.datos.any { t(it) == "Mi hermana se llama Eva" && it["id"] == ana["id"] }, c.datos.takeLast(3))
    mira("«olvida lo de mi hermana»: es ese", t(c.cual("mi hermana")) == "Mi hermana se llama Eva" && t(c.cual("que vivo en lima")) == "Vives en Lima" && c.cual("mi primo") == null, t(c.cual("mi hermana")))
    c.quita(Json.s(ana["id"])); mira("… y borrado, no queda ni guardado", c.datos.none { it["id"] == ana["id"] } && d.de("saber").none { it["id"] == ana["id"] })

    // lo de antes (los ajustes de la 9.0 beta 2) y lo de una copia
    val v = Disco(); val n = Contado(::clave, v.pon)
    val viejos = listOf(mapOf("id" to "s5", "k" to "dato", "t" to "Tengo un perro", "ts" to 5L), mapOf("id" to "s5", "k" to "dato", "t" to "Me gusta el mar", "ts" to 5L), mapOf("id" to "s6", "k" to "vive", "t" to "Vives en Cádiz", "v" to "Cádiz", "ts" to 6L))
    val dias = listOf(mapOf("d" to "2026-12-01", "n" to 2, "t" to listOf("fiesta")), mapOf("d" to "2026-11-30", "n" to 1, "t" to listOf("lluvia")))
    n.pon("Vives en Lugo", "vive", "Lugo", 4L); n.habla("2026-12-01", listOf("dormir"))
    mira("lo de antes entra entero, también dos con la misma clave", n.junta(viejos, dias) == 5 && n.datos.map { t(it) } == listOf("Tengo un perro", "Me gusta el mar", "Vives en Cádiz") && n.datos.map { it["id"] }.toSet().size == 3, n.datos)
    mira("… los días, en orden, y si uno está en los dos, con lo de los dos", n.dias.map { it["d"] } == listOf("2026-11-30", "2026-12-01") && Json.d(n.dias[1]["n"]).toInt() == 2 && Json.list(n.dias[1]["t"])!!.toSet() == setOf("fiesta", "dormir"), n.dias)
    mira("… y otra vez lo mismo no suma nada", n.junta(viejos, dias) == 0 && n.datos.size == 3 && v.de("saber").size == 3 && v.de("diario").size == 2, n.datos.size)
    n.pon("Vives en Vigo", "vive", "Vigo", 9L); n.junta(viejos, dias); mira("lo último que dijiste manda sobre la copia", n.datos.single { it["k"] == "vive" }["v"] == "Vigo")

    // el diario
    val w = Disco(); val x = Contado(::clave, w.pon)
    for (y in 2023..2026) for (m in 1..12) for (k in 1..28) x.habla("%04d-%02d-%02d".format(y, m, k), listOf("fiesta"))
    mira("el diario guarda años, no seis meses", x.dias.size == 4 * 336 && w.de("diario").size == 4 * 336, x.dias.size)
    w.veces = 0; x.habla("2026-12-29", listOf("trabajo", "rock")); x.habla("2026-12-29", listOf("trabajar", "lluvia")); val hoy = x.dias.last()
    mira("un día es uno, con cuántas veces y de qué, sin repetir el tema con otra forma", Json.d(hoy["n"]).toInt() == 2 && Json.list(hoy["t"]) == listOf("trabajo", "rock", "lluvia") && w.veces == 2, hoy)
    x.quitaDia("2026-12-29"); mira("un día se borra", x.dias.last()["d"] == "2026-12-28" && w.de("diario").none { it["d"] == "2026-12-29" })
    x.quitaDias(); mira("… y todos", x.dias.isEmpty() && w.de("diario").isEmpty()); c.olvida(); mira("olvidar todo", c.datos.isEmpty() && d.de("saber").isEmpty())

    // lo que viene a cuento, para el cerebro grande
    val r = Contado(::clave) { _, _, _ -> }
    r.pon("Mi hermana se llama Ana", ts = ms(2024, 3, 1)); r.pon("Trabajas de enfermera", "trabajo", "de enfermera", ms(2024, 3, 2)); r.pon("Tengo un gato que se llama Lolo", ts = ms(2024, 3, 3))
    for (i in 1..200) r.pon("Cosa $i", ts = ms(2025, 1, 1) + i)
    r.pon("Tengo un examen", ts = ms(2026, 12, 20), cita = Citas.Cita(ms(2026, 12, 25, 0), "tengo un examen", "suerte")); r.pon("Tengo dentista", ts = ms(2026, 5, 1), cita = Citas.Cita(ms(2026, 5, 3, 0), "tengo dentista", "salud"))
    fun va(q: String) = r.elige(q, 6, ya, MADRID).map { t(it) }
    mira("«¿cómo se llama mi hermana?»: le pasa lo de hace años", "Mi hermana se llama Ana" in va("como se llama mi hermana") && "Tengo un gato que se llama Lolo" !in va("como se llama mi hermana").take(1), va("como se llama mi hermana"))
    mira("… con lo que eres, siempre", "Trabajas de enfermera" in va("hola") && va("hola").size <= 6, va("hola"))
    mira("… lo que está por llegar, también, y lo que ya pasó, no", "Tengo un examen" in va("hola") && "Tengo dentista" !in va("hola"), va("hola"))
    mira("… salvo que se lo preguntes", "Tengo dentista" in va("cuando fui al dentista"), va("cuando fui al dentista"))
}

fun pruebaSaludos() {
    val ya = ms(2026, 12, 23, 21)
    fun que(q: String, crudo: String) = Citas.lee(q, ya, MADRID, crudo)?.que
    mira("lo que pasa, con tus palabras", que("manana tengo un examen de ingles", "Mañana tengo un examen de inglés") == "tengo un examen de inglés" && que("tengo examen de ingles el viernes", "Tengo examen de Inglés el viernes") == "tengo examen de Inglés", que("manana tengo un examen de ingles", "Mañana tengo un examen de inglés"))
    mira("… si no cuadran las palabras, sin tildes", que("manana tengo un examen de ingles", "Mañana") == "tengo un examen de ingles")
    for ((a, b, c) in listOf(Triple("tengo un examen de inglés", "tienes un examen de inglés", "tenías un examen de inglés"), Triple("es la boda de mi prima", "es la boda de tu prima", "era la boda de tu prima"), Triple("me voy a Londres", "te vas a Londres", "te ibas a Londres"),
        Triple("nos vamos a Cádiz con mis padres", "os vais a Cádiz con tus padres", "os ibais a Cádiz con tus padres"), Triple("me operan", "te operan", "te operaban"), Triple("juego la final", "juegas la final", "jugabas la final"), Triple("tenemos cena", "tenéis cena", "teníais cena"),
        Triple("viene mi hermano", "viene tu hermano", "venía tu hermano"), Triple("voy al médico", "vas al médico", "ibas al médico"), Triple("es nuestro aniversario", "es vuestro aniversario", "era vuestro aniversario"), Triple("cumplo 30 años", "cumples 30 años", "cumplías 30 años"), Triple("me caso", "te casas", "te casabas"),
        Triple("se casa mi hermana", "se casa tu hermana", "se casaba tu hermana"), Triple("empiezo a trabajar", "empiezas a trabajar", "empezabas a trabajar"), Triple("hay fiesta en mi casa", "hay fiesta en tu casa", "había fiesta en tu casa"))) {
        mira("«$a» → «$b»", Citas.tu(a) == b, Citas.tu(a)); mira("… → «$c»", Citas.ayer(a) == c, Citas.ayer(a))
    }
    fun di(tipo: String, que: String, n: Int) = Citas.saluda(tipo, que, n)
    mira("ese día te desea suerte", di("suerte", "tengo un examen", 0)?.let { it.startsWith("Hoy tienes un examen") && it.contains("suerte") } == true, di("suerte", "tengo un examen", 0))
    mira("… y al siguiente te pregunta", di("suerte", "tengo un examen", 1)?.let { it.startsWith("Ayer tenías un examen.") && it.endsWith("?") } == true, di("suerte", "tengo un examen", 1))
    mira("… luego, nada", di("suerte", "tengo un examen", 2) == null && di("suerte", "tengo un examen", -1) == null)
    for (tipo in listOf("suerte", "salud", "viaje", "fiesta", "cumple", "deporte", "")) for (n in 0..1) mira("«$tipo», $n: una frase entera", di(tipo, "viene mi hermano", n)?.let { it.first() in "HA¿¡" && it.last() in ".!?" && "mi hermano" !in it } ?: (tipo == "" && n == 1), di(tipo, "viene mi hermano", n))

    fun dato(id: String, tipo: String, que: String, dia: Long) = mapOf<String, Any?>("id" to id, "k" to "dato", "t" to que, "dia" to dia, "que" to que, "cl" to tipo)
    val fs = listOf(dato("a", "suerte", "tengo un examen", ms(2026, 12, 24, 0)), dato("b", "cumple", "es el cumpleaños de mi madre", ms(2026, 6, 10, 0)), dato("c", "viaje", "me voy a Roma", ms(2027, 1, 5, 0)), mapOf<String, Any?>("id" to "d", "k" to "dato", "t" to "Tengo un perro"))
    fun hoy(ts: Long, l: List<Map<String, Any?>> = fs, yo: String = "Ana") = Citas.hoy(l, ts, MADRID, yo)
    mira("el día del examen", hoy(ms(2026, 12, 24, 8))?.let { it.texto.startsWith("Hoy tienes un examen") && it.id == "a" && it.pasados == 0 } == true, hoy(ms(2026, 12, 24, 8))?.texto)
    mira("… al siguiente, qué tal", hoy(ms(2026, 12, 25, 23))?.let { it.texto.startsWith("Ayer tenías un examen") && it.pasados == 1 } == true, hoy(ms(2026, 12, 25, 23))?.texto)
    mira("… y un día cualquiera, nada", hoy(ms(2026, 12, 26)) == null && hoy(ms(2026, 12, 23, 23)) == null)
    mira("un cumpleaños vuelve cada año", hoy(ms(2027, 6, 10))?.texto?.contains("el cumpleaños de tu madre") == true && hoy(ms(2031, 6, 10)) != null, hoy(ms(2027, 6, 10))?.texto); mira("… un viaje, no", hoy(ms(2028, 1, 5)) == null)
    val mio = listOf(mapOf<String, Any?>("id" to "z", "k" to "cumple", "t" to "Tu cumpleaños es el 3 de octubre", "v" to "3 de octubre"))
    mira("tu cumpleaños, con tu nombre", hoy(ms(2027, 10, 3), mio)?.texto == "¡Feliz cumpleaños, Ana!" && hoy(ms(2027, 10, 3), mio, "")?.texto == "¡Feliz cumpleaños!", hoy(ms(2027, 10, 3), mio)?.texto); mira("… y no antes", hoy(ms(2027, 10, 2), mio) == null)
    mira("quien nació un 29 de febrero lo celebra el 28 si no hay 29", hoy(ms(2027, 2, 28), listOf(mapOf<String, Any?>("id" to "z", "k" to "cumple", "v" to "29 de febrero"))) != null && hoy(ms(2028, 2, 28), listOf(mapOf<String, Any?>("id" to "z", "k" to "cumple", "v" to "29 de febrero"))) == null)

    // al contárselo
    fun cita(q: String) = Citas.lee(q, ya, MADRID)
    for (q in listOf("manana me voy a dormir tarde", "hoy me voy a la cama pronto", "manana es lunes", "hoy es viernes", "hoy es 23", "esta noche me voy a acostar pronto")) mira("«$q» no es una cita", cita(q) == null, cita(q)?.que)
    for ((q, tipo) in listOf("manana me voy a londres" to "viaje", "el sabado nos vamos a la playa" to "viaje", "el lunes me voy de vacaciones" to "viaje", "el lunes me voy a poner a dieta" to "", "el viernes me caso" to "fiesta", "el 3 de enero me voy a casar" to "fiesta", "manana es fiesta" to "fiesta", "el jueves me operan" to "salud"))
        mira("«$q»: ${tipo.ifEmpty { "otra cosa" }}", cita(q)?.tipo == tipo, cita(q)?.let { it.que + " " + it.tipo })
    fun anota(q: String) = Citas.anota(cita(q)!!, ya, MADRID)
    mira("un examen que está al caer: suerte, y música para concentrarte", anota("manana tengo un examen").let { "suerte" in it.first && it.first.endsWith("?") && it.second == "m_focus" }, anota("manana tengo un examen")); mira("… si es dentro de un mes, solo suerte", anota("el 25 de enero tengo un examen").let { "suerte" in it.first && it.second == "" && "?" !in it.first }, anota("el 25 de enero tengo un examen"))
    mira("una entrevista: suerte, sin música", anota("manana tengo una entrevista").second == ""); mira("un viaje mañana: música para el camino", anota("manana me voy a londres").second == "m_coche" && anota("el 25 de enero me voy a londres").second == "")
    mira("una fiesta esta noche: música de fiesta; una cena, no", anota("esta noche tengo una fiesta").second == "m_fiesta" && anota("esta noche tengo una cena").second == "", anota("esta noche tengo una fiesta")); for (q in listOf("el jueves me operan", "manana es el cumpleanos de mi madre", "el viernes viene mi hermano", "hoy juego la final")) mira("«$q»: contesta algo", anota(q).first.length > 8 && anota(q).second.isEmpty() == !anota(q).first.endsWith("?"), anota(q))

    for (q in listOf("bien", "muy bien", "genial", "pues muy bien", "aprobe", "he aprobado", "ganamos", "fue increible", "de maravilla", "super bien", "todo bien", "me fue genial", "salio muy bien", "estuvo genial")) mira("«$q»: fue bien", Citas.responde(q) == 1, Citas.responde(q))
    for (q in listOf("mal", "fatal", "suspendi", "he suspendido", "perdimos", "no muy bien", "no aprobe", "regular", "un desastre", "no me fue bien", "bastante mal")) mira("«$q»: no fue bien", Citas.responde(q) == -1, Citas.responde(q))
    for (q in listOf("pon rock", "la musica esta bien", "siguiente", "bien quiero oir a rosalia", "")) mira("«$q»: no es una respuesta", Citas.responde(q) == 0, Citas.responde(q))
}

/** Lo de una copia de seguridad, junto a lo que ya hay: ni se pierde nada ni se cuenta dos veces. */
fun pruebaCopia() {
    val g = LinkedHashMap<String, String>(); val a = Apuntes(MADRID) { k, v -> if (v == null) g.remove(k) else g[k] = v }
    for (d in 1..20) a.apunta("pon rock", "Pon rock", ms(2026, 3, d, 9)); val copia = g.toMap(); a.apunta("pon rock", "Ponme rock", ms(2026, 4, 1, 20)); a.apunta("pon salsa", "Pon salsa", ms(2026, 4, 2, 20))
    mira("la copia de antes, en el mismo móvil, no cambia nada", !a.junta("pon rock", copia["pon rock"]!!) && a.de("pon rock")!!.n == 21 && a.de("pon rock")!!.t == "Ponme rock", a.de("pon rock")!!.n)
    val h = LinkedHashMap<String, String>(); val b = Apuntes(MADRID) { k, v -> if (v == null) h.remove(k) else h[k] = v }; b.apunta("pon rock", "PON ROCK", ms(2026, 5, 1, 9)); b.apunta("pon jazz", "Pon jazz", ms(2026, 5, 2))
    for ((k, v) in g) b.junta(k, v)
    mira("en un móvil nuevo: lo de la copia y lo de ahora", b.de("pon rock")!!.let { it.n == 22 && it.t == "PON ROCK" && it.ult == ms(2026, 5, 1, 9) && it.horas[9] == 21 && it.fechas.size == Apunte.FECHAS } && b.de("pon salsa") != null && b.de("pon jazz")!!.n == 1, b.de("pon rock")!!.guarda())
    mira("… y otra vez la misma copia, igual", g.none { (k, v) -> b.junta(k, v) } && b.de("pon rock")!!.n == 22, b.de("pon rock")!!.n); mira("… guardado", Apunte.lee("pon rock", h["pon rock"]!!)!!.n == 22 && h.size == 3)

    val x = Aparato("MAZDA").also { it.usa(8, 100.0, ms(2026, 1, 1)); it.usa(8, 100.0, ms(2026, 1, 9)); it.dicho = Con.COCHE }; val y = Aparato("MAZDA").also { it.usa(8, 30.0, ms(2026, 5, 1)) }
    y.junta(x); mira("un aparato: lo que le dijiste que es, desde cuándo y lo que más", y.dicho == Con.COCHE && y.n == 2 && y.sec == 200.0 && y.ts0 == ms(2026, 1, 1) && y.ult == ms(2026, 5, 1), y.guarda())
    val z = Aparato("MAZDA").also { it.dicho = Con.ALTAVOZ }; z.junta(x); mira("… lo último que le has dicho aquí manda", z.dicho == Con.ALTAVOZ && z.n == 2)
    val p = Partes(); repeat(3) { p.apunta(Partes.Salto(80.0, 60.0, 1000L + it)) }; val q = Partes(); q.apunta(Partes.Salto(50.0, 30.0, 9000L))
    mira("las partes: las de donde más se sabe", q.menos(p) && !p.menos(q) && !p.menos(p))
}
