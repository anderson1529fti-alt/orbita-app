// 9.0 beta 5 · Prueba en el ordenador de cómo se ordena tu música en «Música» (Discoteca.kt): de quién es cada canción, los artistas,
// los discos, lo que se lee al correr la lista con el dedo y el único aviso de arriba.
// Uso: pruebas/musica/musica.sh
import java.util.Calendar
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

private fun t(id: String, ti: String, a: String, d: String = "", pista: Int = 0, carpeta: String = "", seg: Double = 0.0, veces: Int = 0, portada: Boolean = false, alta: Long = 0L, dur: Double = 200.0) =
    Tema(id, ti, a, d, carpeta, pista, dur, alta, veces, seg, portada)

fun quienes() {
    fun va(s: String, vararg q: String, solos: Set<String> = emptySet()) { val r = Discoteca.quienes(s) { it in solos }; mira("«$s»" + (if (solos.isEmpty()) "" else " (con $solos)") + " es de ${q.toList()}", r == q.toList(), r) }
    va("Kora", "Kora"); va(" Bad  Bunny ", "Bad Bunny"); va(""); va("Artista desconocido"); va("<unknown>"); va("Unknown Artist")
    va("ROSALÍA feat. Travis Scott", "ROSALÍA", "Travis Scott"); va("Quevedo ft. Myke Towers", "Quevedo", "Myke Towers"); va("Anuel AA (feat. Bad Bunny)", "Anuel AA", "Bad Bunny"); va("Feid featuring Young Miko", "Feid", "Young Miko")
    va("Quevedo, Bizarrap", "Quevedo", "Bizarrap"); va("Shakira;Karol G", "Shakira", "Karol G"); va("Rauw Alejandro x Chencho Corleone", "Rauw Alejandro", "Chencho Corleone"); va("Tainy / Feid", "Tainy", "Feid")
    va("Nicky Jam & J Balvin", "Nicky Jam", "J Balvin", solos = setOf("nicky jam")); va("Nicky Jam & J Balvin", "Nicky Jam & J Balvin")
    va("Wisin & Yandel", "Wisin & Yandel", solos = setOf("wisin", "yandel")); va("Zion & Lennox", "Zion & Lennox", solos = setOf("zion")); va("Alexis y Fido", "Alexis y Fido", solos = setOf("alexis"))
    va("Chino & Nacho feat. Farruko", "Chino & Nacho", "Farruko", solos = setOf("nacho")); va("Mau y Ricky, Karol G", "Mau y Ricky", "Karol G")
    va("AC/DC", "AC/DC", solos = setOf("ac")); va("Tyler, The Creator", "Tyler, The Creator"); va("Earth, Wind & Fire", "Earth, Wind & Fire"); va("Simon & Garfunkel", "Simon & Garfunkel", solos = setOf("simon"))
    va("Bob Marley & The Wailers", "Bob Marley & The Wailers", solos = setOf("bob marley")); va("Juan Luis Guerra y Los 440", "Juan Luis Guerra y Los 440", solos = setOf("juan luis guerra")); va("Tom Petty and the Heartbreakers", "Tom Petty and the Heartbreakers", solos = setOf("tom petty"))
    va("Malcolm X", "Malcolm X"); va("X Ambassadors", "X Ambassadors"); va("Lil Nas X", "Lil Nas X"); va("Bebe Rexha, bebe rexha", "Bebe Rexha"); va("David Guetta vs. Benny Benassi", "David Guetta", "Benny Benassi")
    va("Los Rayos y Kora", "Los Rayos", "Kora", solos = setOf("kora")); va("Sin y con", "Sin y con"); va("A, B, C & D", "A", "B", "C", "D", solos = setOf("c")); va(", ,", ); va("Peter, Paul and Mary", "Peter, Paul and Mary")
}

fun artistas() {
    val l = listOf(t("1", "Uno", "Bad Bunny", seg = 900.0, portada = true, veces = 5), t("2", "Dos", "BAD BUNNY feat. Kora", seg = 100.0, veces = 9), t("3", "Tres", "Bad Bunny", seg = 50.0, veces = 5),
        t("4", "Cuatro", "Kora", seg = 3000.0, veces = 20), t("5", "Cinco", "", seg = 9000.0), t("6", "Seis", "Zoé", dur = 100.0), t("7", "Siete", "Ángel"), t("8", "Ocho", "Artista desconocido"))
    val a = Discoteca.artistas(l)
    fun q(n: String) = a.first { it.nombre == n }
    mira("un mismo artista escrito de dos formas es uno, con su nombre más usado", a.count { it.clave == "bad bunny" } == 1 && q("Bad Bunny").ids.size == 3, a.map { it.nombre })
    mira("quien colabora también la tiene entre las suyas", "2" in q("Kora").ids && "2" in q("Bad Bunny").ids)
    mira("sus canciones, la que más suena primero y, a igualdad, por su título", q("Bad Bunny").ids == listOf("2", "3", "1"), q("Bad Bunny").ids)
    mira("la cara, la de la que más suena con portada", q("Bad Bunny").caras == listOf("1"), q("Bad Bunny").caras)
    mira("delante, a quien más has escuchado", a.map { it.nombre }.take(3) == listOf("Kora", "Bad Bunny", "Ángel"), a.map { it.nombre })
    mira("las que no dicen de quién son, juntas y al final", a.last().nombre == "Sin artista" && a.last().ids.toSet() == setOf("5", "8"), a.last().nombre)
    mira("por orden de letra, con los acentos en su sitio y sin artista al final", Discoteca.ordena(a, "title").map { it.nombre } == listOf("Ángel", "Bad Bunny", "Kora", "Zoé", "Sin artista"), Discoteca.ordena(a, "title").map { it.nombre })
    mira("por las que tienes", Discoteca.ordena(a, "n").map { it.nombre } == listOf("Bad Bunny", "Kora", "Ángel", "Zoé", "Sin artista"), Discoteca.ordena(a, "n").map { it.nombre })
    mira("lo que dura y lo que has escuchado", q("Bad Bunny").dur == 600.0 && q("Bad Bunny").seg == 1050.0)
    mira("sin canciones, sin artistas", Discoteca.artistas(emptyList()).isEmpty())
    val dj = Discoteca.artistas(listOf(t("1", "A", "Karol G"), t("2", "B", "Karol G, Shakira"), t("3", "C", "Shakira & Karol G")))
    mira("las colaboraciones se reparten entre quienes tienes", dj.map { it.nombre to it.ids.size }.toSet() == setOf("Karol G" to 3, "Shakira" to 2), dj.map { it.nombre to it.ids })
}

fun discos() {
    val l = listOf(t("1", "Moscow Mule", "Bad Bunny", "Un Verano Sin Ti", 1, seg = 100.0, portada = true), t("3", "Me porto bonito", "Bad Bunny, Chencho Corleone", "Un verano sin ti", 3), t("2", "Después de la playa", "Bad Bunny", "Un Verano Sin Ti", 2),
        t("4", "Suelta", "Kora", "Suelta"), t("5", "A", "Banda Sur", "Grandes éxitos"), t("6", "B", "Banda Sur", "Grandes éxitos"), t("7", "C", "Los Rayos", "Grandes éxitos"), t("8", "D", "Los Rayos", "Grandes éxitos"),
        t("9", "x", "Uno", "Download", carpeta = "Download"), t("10", "y", "Dos", "Download", carpeta = "Download"), t("11", "z", "Tres", "WhatsApp Audio"), t("12", "w", "Cuatro", "WhatsApp Audio"),
        t("13", "P", "Ana", "Caribe Mix 2009", 2), t("14", "Q", "Bea", "Caribe Mix 2009", 1), t("15", "R", "Cid", "Caribe Mix 2009", 4), t("16", "S", "Dani", "Caribe Mix 2009", 3), t("17", "sin", "Eva"), t("18", "raro", "Eva", "<unknown>"),
        t("19", "Pista b", "Fede", "Maqueta"), t("20", "Pista a", "Fede", "Maqueta"), t("21", "uno", "Gil", "perreo", carpeta = "Music/perreo"), t("22", "dos", "Hugo", "perreo", carpeta = "Music/perreo"), t("23", "tres", "Ivo", "perreo", carpeta = "Music/perreo"))
    val d = Discoteca.discos(l)
    fun q(n: String) = d.filter { it.nombre == n }
    mira("sus canciones, por su número en el disco, aunque cambien las mayúsculas y haya invitados", q("Un Verano Sin Ti").map { it.ids } == listOf(listOf("1", "2", "3")), d.map { it.nombre to it.ids })
    mira("de quién es", q("Un Verano Sin Ti").first().sub == "Bad Bunny", q("Un Verano Sin Ti").first().sub)
    mira("dos discos con el mismo nombre y de dos artistas son dos", q("Grandes éxitos").map { it.sub to it.ids.size }.toSet() == setOf("Banda Sur" to 2, "Los Rayos" to 2), q("Grandes éxitos").map { it.sub to it.ids })
    mira("un recopilatorio es uno, de varios artistas", q("Caribe Mix 2009").map { it.sub to it.ids } == listOf("Varios artistas" to listOf("14", "13", "16", "15")), q("Caribe Mix 2009").map { it.sub to it.ids })
    mira("las carpetas del móvil no son discos", d.none { it.nombre in listOf("Download", "WhatsApp Audio", "perreo", "<unknown>") }, d.map { it.nombre })
    mira("sin número, por su título", q("Maqueta").first().ids == listOf("20", "19"), q("Maqueta").first().ids)
    mira("los de una sola canción, al final", d.last().nombre == "Suelta" && d.first().nombre == "Un Verano Sin Ti", d.map { it.nombre })
    mira("cuántos tienen más de una", Discoteca.llenos(d) == d.size - 1, Discoteca.llenos(d))
    mira("sin discos, ninguno", Discoteca.discos(listOf(t("1", "a", "b"))).isEmpty())
    val dos = Discoteca.discos(listOf(t("1", "a", "Kora", "Sol", 1), t("2", "b", "Kora", "Sol", 1), t("3", "c", "Kora", "Sol", 0)))
    mira("si los números no sirven, por el título", dos.first().ids == listOf("1", "2", "3"), dos.first().ids)
    val duo = Discoteca.discos(listOf(t("1", "a", "Kora", "Juntos", 1), t("2", "b", "Zoé", "Juntos", 2), t("3", "c", "Kora, Zoé", "Juntos", 3)))
    mira("un disco a medias entre dos es uno", duo.size == 1 && duo.first().ids == listOf("1", "2", "3") && duo.first().sub == "Kora y Zoé", duo.map { it.sub to it.ids })
}

fun tramos() {
    fun k(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m, d, 12, 0) }.timeInMillis
    val hoy = k(2026, 11, 27)
    fun va(t: Tema, o: String, x: String) = mira("ordenadas por «$o», «${t.titulo}» va en «$x»", Discoteca.tramo(t, o, hoy) == x, Discoteca.tramo(t, o, hoy))
    va(t("1", "Ángeles", "x"), "title", "A"); va(t("1", "ñu", "x"), "title", "Ñ"); va(t("1", "24/7", "x"), "title", "#"); va(t("1", "¿Qué más?", "x"), "title", "Q"); va(t("1", "…", "x"), "title", "#"); va(t("1", "夜に", "x"), "title", "夜")
    va(t("1", "a", "Örvar"), "artist", "O"); va(t("1", "a", ""), "artist", "#"); va(t("1", "a", "x", veces = 1), "plays", "1 vez"); va(t("1", "a", "x", veces = 31), "plays", "31 veces"); va(t("1", "a", "x"), "plays", "Sin escuchar")
    va(t("1", "a", "x", alta = k(2025, 6, 3)), "recent", "julio 2025"); va(t("1", "a", "x", alta = k(2024, 0, 31)), "recent", "enero 2024"); va(t("1", "a", "x", alta = k(2026, 2, 5)), "recent", "marzo"); va(t("1", "a", "x"), "recent", "")
    fun dice(n: Int, s: Double, x: String) { val v = Discoteca.dice(n, s).replace('\u00A0', ' '); mira("lo que dice arriba: «$x»", v == x, v) }
    dice(1, 200.0, "1 canción, 3 min"); dice(214, 44640.0, "214 canciones, 12 h 24 min"); dice(0, 0.0, "0 canciones"); dice(1200, 360000.0, "1200 canciones, 100 h"); dice(17, 3590.0, "17 canciones, 1 h"); dice(30, 7205.0, "30 canciones, 2 h"); dice(26, 3900.0, "26 canciones, 1 h 5 min")
    fun horas(s: Double, x: String) { val v = Discoteca.horas(s).replace('\u00A0', ' '); mira("lo que has escuchado: «$x»", v == x, v) }
    horas(1800.0, "30 min"); horas(3580.0, "1 hora"); horas(5000.0, "1 hora"); horas(21960.0, "6 horas"); horas(374400.0, "104 horas")
}

fun avisos() {
    fun va(que: String, x: String, permiso: String, buscando: Boolean = false, malas: Int = 0, vistas: Int = 0, suyas: Int = 10) { val a = Discoteca.aviso(permiso, buscando, malas, vistas, suyas); mira(que, (a?.clave ?: "") == x, a?.clave) }
    va("todo bien: nada", "", "granted"); va("buscando, lo dice", "busca", "granted", buscando = true); va("sin permiso, eso primero", "conecta", "prompt", malas = 4); va("dijo que no: cómo cambiarlo", "ajustes", "denied")
    va("algunas suenan mal", "malas", "granted", malas = 3); va("ya lo ha visto: no insiste", "", "granted", malas = 3, vistas = 3); va("hay más que entonces", "malas", "granted", malas = 5, vistas = 3); va("sin canciones no hace falta: ya lo dice la pantalla vacía", "", "prompt", suyas = 0)
    // (el repaso final) el permiso que se pierde: Android se lo quita a las apps que llevan meses sin abrirse, y las canciones siguen en la lista
    fun pierde(que: String, x: String, a: Aviso9?) = mira(que, "${a?.clave}|${a?.dice}" == x, "${a?.clave}|${a?.dice}")
    pierde("tenía permiso y ya no: lo que pasa de verdad", "conecta|Órbita ya no puede abrir tu música", Discoteca.aviso("prompt", false, 0, 0, 40, 40))
    pierde("… y ya no deja preguntar: a los ajustes del móvil", "ajustes|Órbita ya no puede abrir tu música", Discoteca.aviso("denied", false, 0, 0, 40, 3))
    pierde("solo tiene canciones traídas: nunca la conectó", "conecta|Falta la música de tu móvil", Discoteca.aviso("prompt", false, 0, 0, 6, 0))
    pierde("con permiso no dice nada", "null|null", Discoteca.aviso("granted", false, 0, 0, 40, 40))
    fun inicio(que: String, x: String, permiso: String, delMovil: Int, visto: Boolean, luego: Boolean) = Discoteca.avisoInicio(permiso, delMovil, visto, luego).let { mira(que, it == x, it) }
    inicio("Inicio, recién puesta: que la conecte", "estrena", "prompt", 0, false, false); inicio("dijo «Luego» y no tiene ninguna del móvil: no insiste nunca más", "", "prompt", 0, true, false)
    inicio("la perdió, aunque ya hubiera visto la bienvenida: se le dice", "perdida", "prompt", 214, true, false); inicio("… también si Android ya no deja preguntar", "perdida", "denied", 214, true, false)
    inicio("dijo «Luego»: hoy no se repite", "", "prompt", 214, true, true); inicio("con permiso, nada", "", "granted", 214, false, false)
    mira("una o varias", Discoteca.aviso("granted", false, 1, 0, 9)!!.dice == "Una canción tiene poca calidad" && Discoteca.aviso("granted", false, 12, 0, 40)!!.dice == "12 canciones tienen poca calidad", Discoteca.aviso("granted", false, 1, 0, 9)!!.dice)
}

fun prisa() {
    val r = java.util.Random(7); val quien = List(700) { "Artista $it" }
    val mil = List(8000) { t("m$it", "Canción $it", quien[r.nextInt(700)] + (if (it % 5 == 0) ", " + quien[r.nextInt(700)] else if (it % 7 == 0) " & " + quien[r.nextInt(700)] else ""), "Disco ${r.nextInt(900)}", r.nextInt(14), seg = r.nextInt(900).toDouble(), portada = true) }
    repeat(5) { Discoteca.artistas(mil); Discoteca.discos(mil) }
    val t0 = System.nanoTime(); repeat(5) { Discoteca.artistas(mil); Discoteca.discos(mil) }; val ms = (System.nanoTime() - t0) / 5e6
    mira("con ocho mil canciones, en un momento", ms < 250, "$ms ms")
}

fun main() { quienes(); artistas(); discos(); tramos(); avisos(); prisa(); println("\n${van - fallos} de $van"); System.exit(if (fallos == 0) 0 else 1) }
