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
    // lo guardado con el número de antes (una lista, un proyecto, tus notas del karaoke), con el de ahora
    val nn = mapOf("dev:12" to "dev:90", "dev:90" to "dev:5")
    es(Reconoce.cambia("""{"trackIds":["dev:12","dev:123","t12","dev:90"],"intros":{"dev:12":"Hola"}}""", nn), """{"trackIds":["dev:90","dev:123","t12","dev:5"],"intros":{"dev:90":"Hola"}}""")
    es(Reconoce.cambia("karNota:dev:12:2", nn), "karNota:dev:90:2"); es(Reconoce.cambia("dev:12~2>dev:90", nn), "dev:90~2>dev:5"); es(Reconoce.cambia("dev:12", emptyMap()), "dev:12")
    es(Reconoce.lista(listOf("a", "dev:12", "dev:90", "b"), mapOf("dev:12" to "dev:90")), listOf("a", "dev:90", "b")); es(Reconoce.lista(listOf("a", "b", "a"), nn), listOf("a", "b", "a"))
    es(Reconoce.suelta("dev:20"), "antes:dev:20"); es(Reconoce.suelta("antes:dev:20"), "antes:dev:20")
    // (el de una que falta, apuntada aparte; y las sueltas de una copia, que ya no son de ningún número, se quedan como están)
    es(Reconoce.cambia("""["falta:1","falta:12","antes:dev:12","dev:12"]""", mapOf("falta:1" to "dev:7", "dev:12" to "falta:9")), """["dev:7","falta:12","antes:dev:12","falta:9"]""")

    // el mismo número, ¿es la misma canción? (en otro móvil con todo lo de este, o si Android hace su lista de nuevo, puede ser cualquiera)
    fun otra(a: Reconoce.Ficha, b: Reconoce.Ficha) = Reconoce.otra(a, b, ::clave)
    mira("se llama igual: es la misma, aunque ahora dure otra cosa", !otra(fi("dev:20", "Faros"), fi("dev:20", "FAROS", "kora", 231.0)))
    mira("ni se llama igual ni dura lo mismo: es otra", otra(fi("dev:20", "Faros"), fi("dev:20", "Pulso", "Los Rayos", 187.0)) && otra(fi("dev:20", "Faros"), fi("dev:20", "Pulso", "Los Rayos", 200.4)))
    mira("le has puesto los datos al archivo con otra app: es la misma", !otra(fi("dev:20", "faros_final_01", "Artista desconocido"), fi("dev:20", "Luz de mar")))
    mira("la misma, bajada otra vez con otros datos: es la misma", !otra(fi("dev:20", "Faros (Audio)", "Artista desconocido", 200.0), fi("dev:20", "Faros", "Kora", 203.1)))
    mira("comparten una palabra, y nada más: es otra", otra(fi("dev:20", "Noche de mar"), fi("dev:20", "Otra noche", "Los Rayos", 311.0)))
    mira("le cambiaste el nombre en Órbita: por lo que dura", !otra(fi("dev:20", "La mía", c = true), fi("dev:20", "faros_01", "", 200.3)) && otra(fi("dev:20", "La mía", c = true), fi("dev:20", "Pulso", "", 187.0)))
    mira("si no se sabe cuánto dura, no se dice que es otra", !otra(fi("dev:20", "Faros", d = 0.0), fi("dev:20", "Pulso", d = 187.0)) && !otra(fi("dev:20", "Faros"), fi("dev:20", "Pulso", d = 0.0)))

    // se vuelve a mirar el móvil: cuáles son las de siempre, cuáles se han ido, cuáles vuelven y con qué número
    var c9 = 0
    fun compara(tenia: List<Reconoce.Ficha>, hay: List<Reconoce.Ficha>, faltaban: List<Reconoce.Ficha> = emptyList()): String { c9 = 0; val c = Reconoce.compara(tenia, hay, faltaban, ::clave) { "falta:${++c9}" }
        fun m(m: Map<String, String>) = m.entries.joinToString(" ") { "${it.key}>${it.value}" }
        return "nuevas ${c.nuevas.joinToString(" ")} | idas ${c.idas.joinToString(" ")} | son ${m(c.son)} | aparte ${m(c.aparte)} | n ${m(c.n)}" }
    val faros = fi("dev:20", "Faros"); val pulso = fi("dev:31", "Pulso", "Los Rayos", 187.0); val luna = fi("dev:40", "Luna", "Zoé", 254.0)
    fun Reconoce.Ficha.con(id: String) = Reconoce.Ficha(id, titulo, artista, dura, src, cambiada)
    es(compara(listOf(faros, pulso), listOf(pulso, faros)), "nuevas  | idas  | son  | aparte  | n ")
    es(compara(listOf(faros), listOf(faros, pulso)), "nuevas dev:31 | idas  | son  | aparte  | n ")
    es(compara(listOf(faros, pulso), listOf(faros)), "nuevas  | idas dev:31 | son  | aparte  | n ")                                          // (se ha ido)
    es(compara(listOf(faros), listOf(faros, pulso), listOf(pulso)), "nuevas dev:31 | idas  | son dev:31>dev:31 | aparte  | n ")               // (vuelve, con su número)
    es(compara(listOf(faros), listOf(faros, pulso.con("dev:77")), listOf(pulso)), "nuevas dev:77 | idas  | son dev:31>dev:77 | aparte  | n dev:31>dev:77")   // (con otro)
    es(compara(listOf(faros, pulso), listOf(faros, pulso.con("dev:77"))), "nuevas dev:77 | idas dev:31 | son dev:31>dev:77 | aparte  | n dev:31>dev:77")     // (de un golpe: la has pasado a otra carpeta)
    es(compara(listOf(faros, pulso, luna), listOf(faros.con("dev:31"), pulso.con("dev:40"), luna.con("dev:20"))),                              // (otro móvil: todas cambiadas entre sí)
        "nuevas dev:31 dev:40 dev:20 | idas dev:20 dev:31 dev:40 | son dev:20>dev:31 dev:31>dev:40 dev:40>dev:20 | aparte  | n dev:20>dev:31 dev:31>dev:40 dev:40>dev:20")
    // … y se abre Órbita cuando aún están llegando: la que falta se apunta aparte (su número ya es de otra) y, al llegar, es ella
    es(compara(listOf(faros, pulso), listOf(pulso.con("dev:20"))), "nuevas dev:20 | idas dev:20 dev:31 | son dev:31>dev:20 | aparte dev:20>falta:1 | n dev:31>dev:20 dev:20>falta:1")
    es(compara(listOf(pulso.con("dev:20")), listOf(pulso.con("dev:20"), faros.con("dev:21")), listOf(faros.con("falta:1"))), "nuevas dev:21 | idas  | son falta:1>dev:21 | aparte  | n falta:1>dev:21")
    es(compara(emptyList(), listOf(luna.con("dev:20")), listOf(faros)), "nuevas dev:20 | idas  | son  | aparte dev:20>falta:1 | n dev:20>falta:1")   // (faltaba, y ahora su número es de otra)
    es(compara(listOf(faros), listOf(faros), listOf(faros)), "nuevas  | idas  | son  | aparte  | n ")                                          // (apuntada dos veces: manda la que está)
    // … también con canciones que duran lo mismo, que podrían ser la misma con otros datos: su archivo, o su nombre, están ahora en otro número
    val gemelas = listOf(fi("dev:20", "Faros", "Banda Sur", 40.0, "640|40000"), fi("dev:31", "Pulso", "Kora", 40.0, "638|40000"), fi("dev:40", "Luna", "Zoé", 40.02, "651|40020"))
    fun gira(l: List<Reconoce.Ficha>) = l.mapIndexed { i, f -> f.con(l[(i + 1) % l.size].id) }
    fun sinArchivo(l: List<Reconoce.Ficha>) = l.map { fi(it.id, it.titulo, it.artista, it.dura) }
    val giradas = "nuevas dev:31 dev:40 dev:20 | idas dev:20 dev:31 dev:40 | son dev:20>dev:31 dev:31>dev:40 dev:40>dev:20 | aparte  | n dev:20>dev:31 dev:31>dev:40 dev:40>dev:20"
    es(compara(gemelas, gira(gemelas)), giradas); es(compara(sinArchivo(gemelas), gira(sinArchivo(gemelas))), giradas)
    es(compara(gemelas.map { fi(it.id, "La mía de ${it.titulo}", it.artista, it.dura, it.src, true) }, gira(gemelas)), giradas)                // (con otro nombre en Órbita: por el archivo)
    // … y las que siguen en su sitio con otros datos, se quedan: aunque haya otra copia, o llegue una que se llama como otra
    es(compara(listOf(gemelas[0], gemelas[0].con("dev:31")), listOf(gemelas[0], fi("dev:31", "Luz de mar", "Zoé", 40.0, "702|40000"))), "nuevas  | idas  | son  | aparte  | n ")
    es(compara(gemelas, gemelas.map { fi(it.id, "pista ${it.titulo.length}", "", it.dura, it.src + "0") }), "nuevas  | idas  | son  | aparte  | n ")
    es(compara(listOf(gemelas[0]), listOf(fi("dev:20", "Faros y mareas", "Banda Sur", 40.0, "640|40000"), fi("dev:77", "Faros", "Banda Sur", 40.0, "911|40000"))), "nuevas dev:77 | idas  | son  | aparte  | n ")   // (el archivo es el mismo)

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
