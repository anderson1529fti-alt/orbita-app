// 9.0 beta 3 · reconocer tus canciones en otro móvil, o si cambian de número (Reconoce.kt), y que su historia vaya con ellas (Historial.kt)

private fun fi(id: String, t: String, a: String = "Kora", d: Double = 200.0, src: String = "", c: Boolean = false) = Reconoce.Ficha(id, t, a, d, src, c)
private fun es(a: Any?, b: Any?) = mira("$b", a == b, a)

fun pruebaReconoce() {
    fun casa(c: List<Reconoce.Ficha>, a: List<Reconoce.Ficha>) = Reconoce.casa(c, a, ::clave)
    // el mismo móvil: las mismas canciones, aunque les hayas cambiado el nombre
    es(casa(listOf(fi("dev:20", "Faros"), fi("dev:21", "Pulso")), listOf(fi("dev:21", "Pulso"), fi("dev:20", "Faros"))), mapOf("dev:20" to "dev:20", "dev:21" to "dev:21"))
    es(casa(listOf(fi("dev:20", "Faros (la buena)", c = true)), listOf(fi("dev:20", "faros_final_01", "Artista desconocido", 200.3))), mapOf("dev:20" to "dev:20"))
    es(casa(listOf(fi("dev:20", "Faros", "Kora", 0.0)), listOf(fi("dev:20", "FAROS", "kora", 201.0))), mapOf("dev:20" to "dev:20"))
    // otro móvil: el mismo número es otra canción
    es(casa(listOf(fi("dev:20", "Faros")), listOf(fi("dev:20", "Pulso", "Los Rayos", 187.0), fi("dev:31", "Faros", d = 201.2))), mapOf("dev:20" to "dev:31"))
    es(casa(listOf(fi("dev:20", "Faros")), listOf(fi("dev:20", "Pulso", "Los Rayos", 187.0))), emptyMap<String, String>())
    es(casa(listOf(fi("dev:20", "Faros")), listOf(fi("dev:20", "Pulso", "Los Rayos", 200.4))), emptyMap<String, String>())   // (dura lo mismo, por casualidad)
    es(casa(listOf(fi("dev:20", "Faros"), fi("dev:31", "Pulso", d = 187.0)), listOf(fi("dev:20", "Pulso", d = 187.0), fi("dev:31", "Faros"))), mapOf("dev:20" to "dev:31", "dev:31" to "dev:20"))
    // dos con el mismo nombre: la que dura lo mismo; si ninguna dura lo mismo, no es
    es(casa(listOf(fi("dev:5", "Faros", d = 312.0)), listOf(fi("dev:7", "Faros", d = 200.0), fi("dev:8", "Faros", d = 311.0))), mapOf("dev:5" to "dev:8"))
    es(casa(listOf(fi("dev:5", "Faros", d = 312.0)), listOf(fi("dev:7", "Faros", d = 200.0))), emptyMap<String, String>())
    // las que importaste, por su archivo; y un remix tuyo, por el suyo
    es(casa(listOf(fi("a1", "Tema", src = "tema.mp3|3400")), listOf(fi("zz", "Otro nombre", "Otro", 90.0, "tema.mp3|3400"))), mapOf("a1" to "zz"))
    es(casa(listOf(fi("a1", "Tema", src = "tema.mp3|3400")), listOf(fi("dev:9", "TEMA", "kora", 200.0))), mapOf("a1" to "dev:9"))

    // las que se fueron y han vuelto con otro número (de lo escuchado solo se sabe cómo se llaman)
    fun vuelven(s: List<Reconoce.Ficha>, a: List<Reconoce.Ficha>) = Reconoce.vuelven(s, a, ::clave)
    es(vuelven(listOf(fi("dev:20", "Faros", d = 0.0), fi("x9", "Nunca", d = 0.0)), listOf(fi("dev:31", "faros", "KORA"), fi("dev:32", "Pulso"))), mapOf("dev:20" to "dev:31"))
    es(vuelven(listOf(fi("dev:20", "Faros", "Otro", 0.0), fi("dev:21", "", "", 0.0)), listOf(fi("dev:31", "Faros"), fi("dev:33", "", ""))), emptyMap<String, String>())
    // y si vuelve a cambiar, todo lo de antes va a la de ahora
    es(Reconoce.suma(emptyMap(), mapOf("a" to "b")), mapOf("a" to "b")); es(Reconoce.suma(mapOf("a" to "b", "c" to "d"), mapOf("b" to "e")), mapOf("a" to "e", "c" to "d", "b" to "e"))
    es(Reconoce.suma(mapOf("a" to "b"), mapOf("b" to "a")), mapOf("b" to "a"))                 // (ha vuelto a la de antes: sin dar vueltas)
    es(Reconoce.suelta("dev:20"), "antes:dev:20"); es(Reconoce.suelta("antes:dev:20"), "antes:dev:20")

    // la historia de una canción va con ella
    val hoy = ms(2026, 12, 23); val ev = inventa(ms(2025, 1, 1), hoy, 9000, kotlin.random.Random(31)); val db = BaseFalsa(ev)
    val a = ev.first { it.id.startsWith("dev:") }.id; val b = "dev:nueva"
    val x = Historial(db, MADRID, { hoy }, ::clave); x.carga(); x.abre(); val antes = x.cuenta(0).all.first { it.id == a }
    val y = Historial(db, MADRID, { hoy }, ::clave, { it }, { if (it == a) b else it }); y.rehaz(); y.abre(); val c = y.cuenta(0)
    mira("lo escuchado con el número de antes es de la de ahora", c.all.none { it.id == a } && c.all.first { it.id == b }.let { it.plays == antes.plays && it.sec == antes.sec && it.first == antes.first && it.last == antes.last } && c.n == x.cuenta(0).n)
    y.suma(Escucha(hoy + 1000, b, 100.0, .9, false, 12, 3, "mix", antes.title, antes.artist, false)); mira("… y lo que se escucha desde ahora, también", y.cuenta(0).all.first { it.id == b }.plays == antes.plays + 1)
    mira("… en un rato y en un año", y.en(Rato(ms(2025, 1, 1), hoy + 2000, "")).none { it.id == a } && y.vivas().none { it.id == a } && y.ultimas(ms(2025, 6, 1)).none { it.id == a })
    mira("… y lo guardado no cambia", db.todas().any { it.id == a })
}
