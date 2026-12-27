// 9.0 beta 5 · Prueba en el ordenador de qué enseña «Buscar» según se escribe (Rebusca.kt): lo tuyo (artistas, discos, listas, canciones y
// versos), lo de fuera sin repetir y sin lo que ya tienes, y las emisoras con su nombre limpio, su país y su género en español.
// Uso: pruebas/buscar/buscar.sh

private fun b(id: String, t: String, a: String, al: String = "", p: Float = 0f) = Buscada(id, t, a, al, p)
private fun art(n: String, seg: Double = 0.0) = Monton("artista", if (n == "Sin artista") "" else Hallar.llana(n), n, "3 canciones", listOf("x", "y", "z"), seg = seg)
private fun dis(n: String, de: String, vararg ids: String) = Monton("disco", Hallar.llana(n) + "|" + Hallar.llana(de), n, de, ids.toList())
private fun lis(n: String, tipo: String = "lista") = Monton(tipo, "l-$n", n, "", listOf("x", "y"))

fun loTuyo() {
    val a = listOf(art("Kora", 900.0), art("Los Rayos"), art("María"), art("Bad Bunny", 50.0), art("Sin artista"), art("Banda Kora"))
    val d = listOf(dis("Un verano sin ti", "Bad Bunny", "1", "2"), dis("Marea", "Los Rayos", "3", "4"), dis("DESPECHÁ", "ROSALÍA", "9"), dis("Kora en directo", "Kora", "5", "6"))
    val l = listOf(lis("Verano 2025"), lis("Para correr"), lis("Tardes de Kora", "nova"))
    val c = listOf(b("1", "Tití me preguntó", "Bad Bunny", "Un verano sin ti"), b("2", "Ojitos lindos", "Bad Bunny", "Un verano sin ti"), b("3", "Marea lenta", "Los Rayos", "Marea"), b("4", "Resaca", "Los Rayos", "Marea"),
        b("5", "Pulso", "Kora", "Kora en directo"), b("6", "Luz de las siete", "Kora", "Kora en directo"), b("9", "DESPECHÁ", "ROSALÍA", "DESPECHÁ"))
    val v = listOf(Hallar.Letra("3", listOf(4.0 to "La marea sube lenta", 9.0 to "y no te espera")), Hallar.Letra("5", listOf(7.0 to "Me lleva la marea", 12.0 to "me lleva tu voz")))
    fun va(q: String) = Rebusca.Fondo(c, a, d, l).busca(q, v)
    fun m(q: String) = va(q).montones.map { it.nombre }
    mira("un artista: delante él, luego los que se llaman parecido, y sus discos y listas que lo dicen", m("kora") == listOf("Kora", "Banda Kora", "Kora en directo", "Tardes de Kora"), m("kora"))
    mira("con sus canciones", va("kora").canciones.toSet() == setOf("5", "6"), va("kora").canciones)
    mira("de un artista no salen los discos que no lo dicen en su nombre", m("bad bunny") == listOf("Bad Bunny"), m("bad bunny"))
    mira("un disco, por su nombre", m("un verano") == listOf("Un verano sin ti"), m("un verano")); mira("o por su nombre y de quién es", m("verano sin ti bad bunny") == listOf("Un verano sin ti"), m("verano sin ti bad bunny"))
    mira("discos y listas a la vez", m("verano") == listOf("Un verano sin ti", "Verano 2025"), m("verano"))
    mira("un disco de una sola canción no sale: ya está la canción", m("despecha").isEmpty() && va("despecha").canciones == listOf("9"), m("despecha"))
    mira("si algo se llama así, no sale lo que solo se parece", m("marea") == listOf("Marea"), m("marea"))
    mira("si nada se llama así, sí", m("los rallos") == listOf("Los Rayos"), m("los rallos"))
    mira("«Sin artista» no es nadie", m("sin") == listOf("Un verano sin ti"), m("sin")); mira("sin escribir nada, nada", va(" ").vacio && va("").vacio)
    mira("los versos, sin las canciones que ya se ven", va("marea").versos.map { it.id }.toSet() == setOf("3", "5") && va("marea").versosSin(listOf("3", "4")).map { it.id } == listOf("5"), va("marea").versos.map { it.id })
    mira("solo en la letra", va("me lleva tu").let { it.montones.isEmpty() && it.canciones.isEmpty() && it.versos.map { x -> x.id } == listOf("5") && !it.vacio })
    mira("lo que no hay", va("metallica").vacio)
    val w = Rebusca.Fondo(c, List(9) { art("Ana $it") }, List(9) { dis("Amor $it", "X", "1", "2") }, List(9) { lis("Año $it") }).busca("a", v)
    mira("para empezar, unos pocos y de todo", w.asoman(4).map { it.tipo } == listOf("artista", "artista", "disco", "lista"), w.asoman(4).map { it.tipo }); mira("y todos, si se piden", w.montones.size == 27, w.montones.size)
    mira("si solo hay de una clase, cuatro de esa", Rebusca.Fondo(c, a, List(9) { dis("Amor $it", "X", "1", "2") }, l).busca("amor", v).asoman(4).size == 4)
}

fun deFuera() {
    fun li(s: String, x: String) = mira("«$s» es «$x»", Rebusca.limpia(s) == x, Rebusca.limpia(s))
    li("Luna", "Luna"); li("Luna - Remastered 2011", "Luna"); li("Luna (Remastered)", "Luna"); li("Luna (En Vivo)", "Luna"); li("Luna - Live at Wembley", "Luna"); li("Luna (feat. Kora)", "Luna"); li("Luna [Official Video]", "Luna")
    li("Luna (Remix)", "Luna (Remix)"); li("(I Can't Get No) Satisfaction", "(I Can't Get No) Satisfaction"); li("Luna - Radio Edit", "Luna"); li("Live Forever", "Live Forever"); li("Con altura (con J Balvin)", "Con altura"); li("(Live)", "(Live)")
    val l = listOf(DeFuera("1", "Luna", "Zoé"), DeFuera("2", "Luna - Remastered 2011", "Zoé"), DeFuera("3", "Luna (En Vivo)", "Zoé"), DeFuera("4", "Luna", "Kora"), DeFuera("5", "Luna (Remix)", "Zoé"), DeFuera("6", "LUNA", "ZOÉ, Hello Seahorse!"))
    fun va(q: String, vararg m: Pair<String, String>) = Rebusca.sueltas(q, l, m.flatMapTo(HashSet()) { Rebusca.llaves(it.first, it.second) })
    mira("la misma canción, una sola vez", va("luna") == listOf("1", "4", "5"), va("luna"))
    mira("si se busca en directo, sus versiones también", va("luna en vivo") == listOf("1", "2", "3", "4", "5"), va("luna en vivo"))
    mira("la que ya tienes no sale", va("luna", "Luna" to "Zoé") == listOf("4", "5"), va("luna", "Luna" to "Zoé"))
    mira("aunque la tengas con más gente", va("luna", "luna" to "Kora feat. Malú") == listOf("1", "5"), va("luna", "luna" to "Kora feat. Malú"))
    mira("o como la dejó el conversor", va("luna", "Zoé - Luna (Video Oficial)" to "") == listOf("4", "5"), va("luna", "Zoé - Luna (Video Oficial)" to ""))
    mira("sin nada, nada", Rebusca.sueltas("x", emptyList(), emptySet()).isEmpty())
}

fun loEscrito() {
    fun va(q: String, x: Rebusca.Que) = mira("«$q» es $x", Rebusca.que(q) == x, Rebusca.que(q))
    va("", Rebusca.Que.NADA); va("   ", Rebusca.Que.NADA); va("luna", Rebusca.Que.BUSCA); va("ac/dc", Rebusca.Que.BUSCA); va("P.I.M.P.", Rebusca.Que.BUSCA); va("http", Rebusca.Que.BUSCA)
    va("https://youtu.be/dQw4w9WgXcQ", Rebusca.Que.ENLACE); va("Mira esto https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3", Rebusca.Que.ENLACE); va("youtu.be/dQw4w9WgXcQ", Rebusca.Que.ENLACE); va("www.youtube.com/playlist?list=PL1234567890", Rebusca.Que.ENLACE); va("https://open.spotify.com/track/1", Rebusca.Que.ENLACE)
    mira("a internet, con dos letras o más", !Rebusca.pide("a") && !Rebusca.pide(" ¿a? ") && Rebusca.pide("u2") && Rebusca.pide("夜に") && !Rebusca.pide("https://youtu.be/dQw4w9WgXcQ"))
}

fun emisoras() {
    fun va(s: String, x: String) = mira("«$s» se llama «$x»", Rebusca.emisora(s) == x, Rebusca.emisora(s))
    va("Los 40 España", "Los 40 España"); va(" \tSmooth  Chill ", "Smooth Chill"); va("Cadena 100 (128 kbps)", "Cadena 100"); va("RNE Radio 3 - [AAC]", "RNE Radio 3"); va("__ROCK_ANTENNE__", "ROCK ANTENNE"); va("Radio María España - MP3 64k", "Radio María España")
    va("KISS FM | HQ", "KISS FM"); va("M80 Radio (España) 192 kbps", "M80 Radio (España)"); va("- 0 N - 80s on Radio", "0 N - 80s on Radio"); va("SomaFM: Groove Salad [SomaFM]", "SomaFM: Groove Salad [SomaFM]"); va("Radio HD", "Radio HD"); va("Europa FM (MP3 128k) (Stereo)", "Europa FM")
    va("1000 Hits 80s", "1000 Hits 80s"); va("Radio 128", "Radio 128"); va("", "Radio"); va("***", "Radio"); va("[MP3]", "Radio"); va("¡Qué Radio!", "¡Qué Radio!"); va("Radio 5 Todo Noticias, AAC+ 48 kbps", "Radio 5 Todo Noticias"); va("Jazz24 - 192k", "Jazz24")
    fun pa(c: String, n: String, x: String) = mira("$c / $n es «$x»", Rebusca.pais(c, n) == x, Rebusca.pais(c, n))
    pa("ES", "Spain", "España"); pa("us", "The United States Of America", "Estados Unidos"); pa("", "Spain", "Spain"); pa("DO", "The Dominican Republic", "República Dominicana"); pa("ZZ", "Atlantis", "Atlantis"); pa("", "", "")
    fun ge(s: String, vararg x: String) = mira("«$s» es ${x.toList()}", Rebusca.generos(s) == x.toList(), Rebusca.generos(s))
    ge("40 principales,hits,música,pop,top 40", "Pop", "Éxitos"); ge("estación,español,méxico,moi merino,norteamérica"); ge("Reggaeton, Latin Pop,urbano", "Reguetón", "Latina"); ge("80s,1980s,oldies", "Años 80", "Clásicos"); ge("hip-hop,rap,trap", "Hip hop", "Trap"); ge(""); ge("jazz,blues,soul,funk", "Jazz", "Blues")
    fun dd(c: String, n: String, t: String, k: Int, x: String) = mira("lo que se lee debajo: «$x»", Rebusca.dice(c, n, t, k) == x, Rebusca.dice(c, n, t, k))
    dd("ES", "Spain", "pop,hits", 128, "España, pop, 128 kbps"); dd("MX", "Mexico", "estación", 64, "México, 64 kbps"); dd("", "", "r&b", 0, "R&B"); dd("US", "", "R&B", 0, "Estados Unidos, R&B"); dd("", "", "jazz", 0, "Jazz"); dd("FR", "France", "", 0, "Francia"); dd("", "", "", 0, "")
    mira("delante, las de tu país, sin perder su orden", Rebusca.cerca(listOf("a" to "US", "b" to "ES", "c" to "FR", "d" to "ES"), "es") { it.second }.map { it.first } == listOf("b", "d", "a", "c")); mira("y sin país, como vienen", Rebusca.cerca(listOf("a", "b"), "") { "ES" } == listOf("a", "b"))
    fun gn(q: String, x: String?) = mira("buscar «$q» es el género $x", Rebusca.genero(q) == x, Rebusca.genero(q))
    gn("jazz", "jazz"); gn("Reguetón", "reggaeton"); gn("reggaeton", "reggaeton"); gn("regueton", "reggaeton"); gn("años 80", "80s"); gn("80s", "80s"); gn("música clásica", "classical"); gn("radios de jazz", "jazz"); gn("noticias", "news"); gn("rosalia", null); gn("", null); gn("radio", null); gn("lofi", "lofi"); gn("lo-fi", "lofi"); gn("rock en español", null); gn("ochenta", null)
}

/** Los logos de las emisoras vienen de todas las formas: cómo se pone cada uno en su círculo. */
fun sellos() {
    val B = 0xFFFFFFFF.toInt(); val R = 0xFFD01020.toInt(); val Z = 0xFF102060.toInt(); val N = 0x00000000; val A = 0xFFFFE040.toInt()
    fun va(que: String, w: Int, h: Int, px: (Int, Int) -> Int, x: Rebusca.Sello) { val s = Rebusca.sello(w, h, px); mira("$que: $x", s == x, s) }
    fun dentro(x: Int, y: Int, w: Int, h: Int, r: Double) = Math.hypot(x - w / 2.0, y - h / 2.0) < r
    va("rojo sobre blanco", 100, 100, { x, y -> if (dentro(x, y, 100, 100, 30.0)) R else B }, Rebusca.Sello(B, .74f))
    va("sobre un azul liso, sigue el azul", 64, 64, { x, y -> if (dentro(x, y, 64, 64, 20.0)) B else Z }, Rebusca.Sello(Z, .74f))
    va("una foto, llena", 100, 100, { x, y -> if (x > 50) R else if (y > 50) Z else A }, Rebusca.Sello(B, 1f))
    va("redondo y recortado, llena", 100, 100, { x, y -> if (dentro(x, y, 100, 100, 49.9)) R else N }, Rebusca.Sello(B, 1f))
    va("letras oscuras sin fondo, sobre blanco", 100, 100, { x, y -> if (dentro(x, y, 100, 100, 30.0)) Z else N }, Rebusca.Sello(B, .74f))
    va("letras blancas sin fondo, sobre su color", 100, 100, { x, y -> if (dentro(x, y, 100, 100, 30.0)) B else N }, Rebusca.Sello(0, .74f))
    va("apaisado, un poco más grande", 200, 80, { x, y -> if (dentro(x, y, 200, 80, 25.0)) R else B }, Rebusca.Sello(B, .86f))
    va("todo vacío", 40, 40, { _, _ -> N }, Rebusca.Sello(0, .74f)); va("de un punto", 1, 1, { _, _ -> R }, Rebusca.Sello(R, .74f))
}

fun rebusca() { loTuyo(); deFuera(); loEscrito(); emisoras(); sellos() }
