/* 9.0 beta 3 · Lo que se lee en «Lo que sé de ti» antes de abrir nada ([Retrato]). */

private val HOY4 = ms(2026, 12, 23, 18)
private fun dato(t: String, ts: Long, dia: Long = 0L) = linkedMapOf<String, Any?>("id" to "s$ts", "k" to "dato", "t" to t, "ts" to ts).also { if (dia != 0L) it["dia"] = dia }

fun pruebaRetrato() {
    println("\n— lo que sé de ti, en pocas palabras")
    fun es(v: Any?, q: Any?) = mira("se lee «$q»", v == q, v)

    // los números, como se escriben aquí
    es(Retrato.miles(7), "7"); es(Retrato.miles(3412), "3412"); es(Retrato.miles(60123), "60.123"); es(Retrato.miles(1204005), "1.204.005")

    // cuánto lleváis juntos
    es(Retrato.juntos(2), "2 días"); es(Retrato.juntos(13), "13 días"); es(Retrato.juntos(15), "2 semanas"); es(Retrato.juntos(59), "8 semanas"); es(Retrato.juntos(61), "2 meses"); es(Retrato.juntos(214), "7 meses")
    es(Retrato.juntos(344), "11 meses"); es(Retrato.juntos(350), "un año"); es(Retrato.juntos(400), "un año"); es(Retrato.juntos(548), "un año y medio"); es(Retrato.juntos(730), "2 años"); es(Retrato.juntos(912), "2 años y medio"); es(Retrato.juntos(1460), "4 años")

    // lo que dice Nova al abrirla
    es(Retrato.saluda(0, 0, 0), "Acabamos de conocernos. Pon música y cuéntame cosas: me iré acordando de todo.")
    es(Retrato.saluda(0, 1, 0), "Nos estamos conociendo: ya hemos escuchado una canción. Cuéntame algo de ti y me acordaré.")
    es(Retrato.saluda(214, 3412, 8), "Llevamos 7 meses juntos: hemos escuchado 3412 canciones y me has contado 8 cosas.")
    es(Retrato.saluda(214, 3412, 1), "Llevamos 7 meses juntos: hemos escuchado 3412 canciones y me has contado una cosa.")
    es(Retrato.saluda(1100, 60123, 0), "Llevamos 3 años juntos: hemos escuchado 60.123 canciones. Cuéntame algo de ti y me acordaré.")
    es(Retrato.saluda(0, 0, 3), "Me has contado 3 cosas. Pon música: también me acuerdo de lo que escuchas.")
    es(Retrato.saluda(90, 200, 3, false), "Ahora no apunto lo que escuchas. Lo que ya sabía de ti sigue aquí.")
    es(Retrato.saluda(0, 0, 0, false), "Ahora no apunto lo que escuchas. Lo que me cuentes, sí.")

    // con qué escuchas, en tanto por ciento
    es(Retrato.reparte(emptyMap()), emptyList<Any>()); es(Retrato.reparte(mapOf("movil" to 0)), emptyList<Any>())
    es(Retrato.reparte(mapOf("movil" to 1, "coche" to 1, "auriculares" to 1)).map { it.second }.sum(), 100)
    es(Retrato.reparte(mapOf("movil" to 20, "auriculares" to 70, "coche" to 10)), listOf("auriculares" to 70, "movil" to 20, "coche" to 10))
    es(Retrato.reparte(mapOf("movil" to 1, "auriculares" to 999)), listOf("auriculares" to 99, "movil" to 1))
    run { val r = java.util.Random(5); var mal = 0; repeat(400) { val m = Con.TODOS.associateWith { r.nextInt(if (it == "coche") 3 else 900) }; val l = Retrato.reparte(m); if (m.values.sum() > 0 && (l.sumOf { it.second } != 100 || l.any { it.second < 1 } || l.map { it.first }.toSet() != m.filter { it.value > 0 }.keys || l.map { it.second } != l.map { it.second }.sortedDescending())) mal++ }; mira("cuatrocientos repartos al azar: suman 100, de más a menos y sin que falte ninguno", mal == 0, mal) }
    es(Retrato.conQue(emptyList()), ""); es(Retrato.conQue(listOf("auriculares" to 95, "movil" to 5)), "Casi siempre con auriculares"); es(Retrato.conQue(listOf("coche" to 60, "movil" to 40)), "Sobre todo en el coche")
    es(Retrato.conQue(listOf("auriculares" to 50, "coche" to 50)), "Con auriculares y en el coche"); es(Retrato.conQue(listOf("coche" to 45, "auriculares" to 43, "movil" to 12)), "En el coche y con auriculares")

    // lo que hacéis juntos
    fun o(que: String, n: Int) = List(n) { Obra(HOY4 - it * 1000L, que, "x", emptyList()) }
    es(Retrato.obras(emptyList()), ""); es(Retrato.obras(o("karaoke", 1)), "Un karaoke"); es(Retrato.obras(o("mezcla", 1) + o("karaoke", 3) + o("remix", 2)), "3 karaokes, 2 remixes y una mezcla de DJ")
    es(Retrato.obras(o("mashup", 2) + o("mezcla", 12)), "12 mezclas de DJ y 2 mashups")

    // tus gustos
    es(Retrato.gustos(emptyList(), ""), ""); es(Retrato.gustos(listOf("Estopa"), "por la noche"), "Sobre todo Estopa, por la noche"); es(Retrato.gustos(listOf("Bad Bunny", "Iggy Pop", "Otro"), ""), "Sobre todo Bad Bunny e Iggy Pop")

    // lo que le pides
    val a = Apuntes(MADRID) { _, _ -> }; es(Retrato.pide(a), "")
    a.apunta("pon algo tranquilo", "Pon algo tranquilo", HOY4 - 5000); es(Retrato.pide(a), "Lo último, «Pon algo tranquilo»")
    repeat(3) { a.apunta("ponme estopa", "ponme Estopa", HOY4 - 4000 + it) }; a.apunta("pon la radio", "pon la radio", HOY4); es(Retrato.pide(a), "Lo que más, «ponme Estopa» (3 veces)")

    // lo que se propone pedir: primero lo que ha preguntado ella, luego lo que sueles pedir a esta hora, lo que recuerda y lo de siempre
    val fijas = listOf("Una hora de fiesta", "20 canciones tranquilas", "Algo para el gimnasio", "Para cantar a gritos")
    es(Retrato.ideas(5, emptyList(), emptyList(), emptyList(), fijas) { clave(it) }, fijas)
    es(Retrato.ideas(5, emptyList(), listOf("pon algo tranquilo.", "ponme estopa"), listOf("Pon lo del coche", "Pon lo que más escucho"), fijas) { clave(it) }, listOf("Pon algo tranquilo", "Ponme estopa", "Pon lo del coche", "Una hora de fiesta", "20 canciones tranquilas"))
    es(Retrato.ideas(4, listOf("Es el coche", "Es un altavoz"), listOf("pon algo tranquilo"), emptyList(), fijas) { clave(it) }, listOf("Es el coche", "Es un altavoz", "Pon algo tranquilo", "Una hora de fiesta"))
    es(Retrato.ideas(4, emptyList(), listOf("una hora de fiesta", "hazme una mezcla larguísima con todas las canciones que tengo guardadas desde siempre"), emptyList(), fijas) { clave(it) }, listOf("Una hora de fiesta", "20 canciones tranquilas", "Algo para el gimnasio", "Para cantar a gritos"))

    // cuándo se lo contaste o cuándo es, y en qué orden van
    es(Retrato.cuando(dato("x", HOY4 - 1000), HOY4, MADRID), "Me lo has contado hoy"); es(Retrato.cuando(dato("x", ms(2026, 12, 22)), HOY4, MADRID), "Me lo contaste ayer"); es(Retrato.cuando(dato("x", ms(2026, 12, 19)), HOY4, MADRID), "Me lo contaste hace 4 días")
    es(Retrato.cuando(dato("x", 0L), HOY4, MADRID), "")
    es(Retrato.cuando(dato("x", HOY4, ms(2026, 12, 24, 0)), HOY4, MADRID), "Es mañana"); es(Retrato.cuando(dato("x", HOY4, ms(2026, 12, 23, 0)), HOY4, MADRID), "Es hoy"); es(Retrato.cuando(dato("x", HOY4, ms(2026, 12, 27, 0)), HOY4, MADRID), "Es el domingo")
    es(Retrato.cuando(dato("x", ms(2026, 9, 1), ms(2026, 10, 3, 0)), HOY4, MADRID), "Fue el 3 de octubre"); es(Retrato.cuando(dato("x", ms(2026, 12, 20), ms(2026, 12, 22, 0)), HOY4, MADRID), "Fue ayer")
    es(Retrato.cuando(dato("x", HOY4, ms(2027, 1, 8, 0)), HOY4, MADRID), "Es el 8 de enero")                            // (enero está a la vuelta de la esquina: sobra decir el año)
    es(Retrato.cuando(dato("x", HOY4, ms(2027, 11, 20, 0)), HOY4, MADRID), "Es el 20 de noviembre de 2027"); es(Retrato.cuando(dato("x", ms(2025, 9, 1), ms(2025, 10, 3, 0)), HOY4, MADRID), "Fue el 3 de octubre de 2025")
    // cada día de charla
    es(Retrato.dia("2026-12-23", HOY4, MADRID), "Hoy"); es(Retrato.dia("2026-12-22", HOY4, MADRID), "Ayer"); es(Retrato.dia("2026-12-19", HOY4, MADRID), "Sábado"); es(Retrato.dia("2026-12-16", HOY4, MADRID), "16 de diciembre"); es(Retrato.dia("2025-06-01", HOY4, MADRID), "1 de junio de 2025"); es(Retrato.dia("raro", HOY4, MADRID), "raro")
    val l = listOf(dato("viejo", ms(2025, 1, 1)), dato("pasó", ms(2026, 9, 1), ms(2026, 10, 3, 0)), dato("lejos", ms(2026, 11, 1), ms(2027, 2, 1, 0)), dato("nuevo", ms(2026, 12, 20)), dato("ya", ms(2026, 12, 21), ms(2026, 12, 24, 0)), dato("hoy", ms(2026, 12, 1), ms(2026, 12, 23, 0)))
    es(Retrato.ordena(l, HOY4, MADRID).map { it["t"] }, listOf("hoy", "ya", "lejos", "nuevo", "pasó", "viejo"))

    // «¿qué sabes de mí?»: lo que le has contado, de corrido (lo que ella ha entendido, dicho a ti; lo demás, con tus palabras)
    fun sabe(k: String, t: String, hace: Int, dia: Long = 0L) = mapOf<String, Any?>("id" to t, "k" to k, "t" to t, "ts" to HOY4 - hace * 1000L) + (if (dia == 0L) emptyMap() else mapOf("dia" to dia))
    val lima = sabe("vive", "Vives en Lima", 2); val enf = sabe("trabajo", "Trabajas de enfermero", 3); val exa = sabe("dato", "Tengo un examen de mates", 4, ms(2026, 12, 24, 0)); val perro = sabe("dato", "Mi perro se llama Toby", 1)
    es(Retrato.contado(emptyList(), HOY4, MADRID), ""); es(Retrato.contado(listOf(lima), HOY4, MADRID), "Me has contado que vives en Lima."); es(Retrato.contado(listOf(perro), HOY4, MADRID), "Me has contado una cosa: «Mi perro se llama Toby».")
    es(Retrato.contado(listOf(exa, enf, lima), HOY4, MADRID), "Me has contado 3 cosas: «Tengo un examen de mates» (es mañana), que vives en Lima y que trabajas de enfermero.")
    es(Retrato.contado(List(9) { sabe("dato", "cosa $it", 50 + it) } + listOf(exa, enf, lima, perro), HOY4, MADRID), "Me has contado 13 cosas, entre ellas «Tengo un examen de mates» (es mañana), «Mi perro se llama Toby» y que vives en Lima.")
    es(Retrato.contado(List(10_000) { sabe("dato", "cosa $it", 50 + it) }, HOY4, MADRID), "Me has contado 10.000 cosas, entre ellas «cosa 0», «cosa 1» y «cosa 2».")
}
