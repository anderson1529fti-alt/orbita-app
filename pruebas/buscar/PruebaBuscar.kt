// 9.0 beta 5 · Prueba en el ordenador de lo que encuentra «Buscar» entre lo tuyo (Hallar.kt): tus canciones, aunque falte un acento,
// una letra o un espacio, y un trozo de su letra, aunque no se recuerde bien; y qué parte del nombre se pinta.
// Uso: pruebas/buscar/buscar.sh
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

private fun b(id: String, t: String, a: String, al: String = "", p: Float = 0f) = Buscada(id, t, a, al, p)

fun llana() {
    fun va(s: String, x: String) = mira("«$s» se lee «$x»", Hallar.llana(s) == x, Hallar.llana(s))
    va("¡DESPECHÁ!", "despecha"); va("Señorita (feat. Camila)", "senorita feat camila"); va("  a   b ", "a b"); va("AC/DC", "ac dc")
    va("Don't Stop Me Now", "dont stop me now"); va("Rock ’n’ Roll", "rock n roll"); va("夜に駆ける", "夜に駆ける"); va("Кино", "кино"); va("", ""); va("¿?", "")
}

fun canciones() {
    val l = listOf(b("1", "La luna y el toro", "Los Rayos"), b("2", "Luna", "Zoé"), b("3", "Luna llena", "Malú"), b("4", "Media noche", "Luna Ki"), b("5", "Otra", "Nadie", "Lunático"), b("6", "Medialuna", "Kora"),
        b("7", "DESPECHÁ", "ROSALÍA"), b("8", "Malamente", "ROSALÍA"), b("9", "BZRP Music Sessions #53", "Bizarrap, Shakira"), b("10", "Tití me preguntó", "Bad Bunny"), b("11", "Thunderstruck", "AC/DC"), b("12", "夜に駆ける", "YOASOBI"),
        b("13", "Sol", "Kora", p = .1f), b("14", "Sol", "Vera Lima", p = .9f), b("15", "Son de la loma", "Trío"))
    fun va(q: String) = Hallar.canciones(q, l)
    mira("primero la que se llama así, luego las que empiezan así, luego las que lo llevan, luego el artista y el álbum", va("luna") == listOf("2", "3", "1", "4", "6", "5"), va("luna"))
    mira("con media palabra basta", va("desp") == listOf("7"), va("desp"))
    mira("sin acentos y en minúsculas", va("rosalia").toSet() == setOf("7", "8"), va("rosalia"))
    mira("título y artista a la vez, en cualquier orden", va("rosalia malamente") == listOf("8") && va("malamente rosalia") == listOf("8"), va("rosalia malamente"))
    mira("hacen falta todas las palabras", va("malamente bunny").isEmpty(), va("malamente bunny"))
    mira("con una letra de menos", va("bizarap") == listOf("9"), va("bizarap"))
    mira("con dos letras cambiadas de sitio", va("rosalai").toSet() == setOf("7", "8"), va("rosalai"))
    mira("con una letra de más, a medio escribir", va("mallamen") == listOf("8"), va("mallamen"))
    mira("escrita como suena", va("vizarrap") == listOf("9") && va("malamemte") == listOf("8"), va("vizarrap")); mira("quiero, kiero", Hallar.canciones("kiero", listOf(b("k", "Yo quiero más", "X"))) == listOf("k"))
    mira("todo junto", va("badbunny") == listOf("10"), va("badbunny")); mira("con signos en medio", va("acdc") == listOf("11") && va("ac dc") == listOf("11") && va("ac/dc") == listOf("11"), va("acdc"))
    mira("en otro alfabeto", va("夜に") == listOf("12"), va("夜に"))
    mira("si está escrito igual, no salen las que solo se parecen", va("sol").toSet() == setOf("13", "14"), va("sol"))
    mira("a igualdad, delante la que más escuchas", va("sol") == listOf("14", "13"), va("sol"))
    mira("una letra suelta: solo las que empiezan una palabra así", va("z") == listOf("2"), va("z"))
    mira("sin escribir nada, nada", va("").isEmpty() && va("  ").isEmpty() && va("¿?").isEmpty()); mira("lo que no hay, no sale", va("metallica").isEmpty(), va("metallica"))
    mira("dos canciones iguales salen las dos", Hallar.canciones("faro", listOf(b("a", "Faro", "X"), b("b", "Faro", "X"))).size == 2)
    val r = java.util.Random(4); val sil = listOf("ma", "lo", "ri", "ne", "ta", "so", "lu", "ca", "di", "bro", "fe", "gui"); fun pal() = (0..1 + r.nextInt(3)).joinToString("") { sil[r.nextInt(sil.size)] }
    val mil = List(5000) { b("m$it", "${pal()} ${pal()} ${pal()}", "${pal()} ${pal()}", pal()) }; repeat(6) { Hallar.canciones("malori ne", mil) }
    val t0 = System.nanoTime(); repeat(10) { Hallar.canciones("malori ne", mil); Hallar.canciones("lucafegi", mil) }; val ms = (System.nanoTime() - t0) / 2e7
    mira("entre cinco mil canciones, en un momento", ms < 40, "$ms ms")
}

fun marca() {
    fun va(t: String, q: String, vararg x: String) { val r = Hallar.marca(t, q); mira("en «$t», con «$q», se pinta ${x.toList()}", r.map { t.substring(it.first, it.last + 1) } == x.toList(), r.map { t.substring(it.first, it.last + 1) }) }
    va("DESPECHÁ", "despecha", "DESPECHÁ"); va("DESPECHÁ", "desp", "DESP"); va("Canción de verano", "cancion", "Canción"); va("Luna llena", "llena luna", "Luna", "llena"); va("Medialuna", "luna", "luna")
    va("Luna, lunera", "lun", "Lun", "lun"); va("Otra cosa", "luna"); va("Don't Stop", "dont", "Don't"); va("AC/DC", "acdc", "AC/DC"); va("Fiesta 🎉 en casa", "casa", "casa"); va("Señorita", "seño", "Seño"); va("Tití me preguntó", "", *emptyArray())
    va("Te vi bailando en la disco", "bailando en", "bailando en")
}

fun letras() {
    val a = Hallar.Letra("a", listOf(0.5 to "", 10.0 to "Se ha puesto la noche rara,", 14.0 to "han salío luna y estrellas", 18.5 to "Me lo dijo esa gitana", 22.0 to "Se ha puesto la noche rara"))
    val c = Hallar.Letra("c", listOf(5.0 to "Te vi bailando en la disco", 9.0 to "y no pude dormir", 12.0 to "Escritorio de madera"), .8f)
    val d = Hallar.Letra("d", listOf(-1.0 to "La noche es larga", -1.0 to "y yo me quedé contigo")); val l = listOf(a, c, d)
    fun va(q: String) = Hallar.letras(q, l)
    fun uno(q: String) = va(q).firstOrNull()
    mira("un trozo de un verso, con su momento", uno("noche rara")?.let { it.id == "a" && it.t == 10.0 && it.verso == "Se ha puesto la noche rara," && it.igual } == true, uno("noche rara"))
    mira("sin acentos, comas ni mayúsculas", uno("PUESTO LA NOCHE")?.id == "a")
    mira("de un verso al siguiente", uno("la noche rara han salio")?.let { it.id == "a" && it.t == 10.0 } == true, uno("la noche rara han salio"))
    mira("a medio escribir", uno("me qued")?.id == "d", uno("me qued")); mira("sin tiempos, se sabe que no los hay", uno("me quede contigo")!!.t < 0)
    mira("empieza en una palabra: «rio de» no es «escritorio de»", va("rio de").isEmpty(), va("rio de").map { it.id })
    mira("con muy poco escrito, no se busca", va("la").isEmpty() && va("ve").isEmpty()); mira("una palabra larga vale", va("bailando").map { it.id } == listOf("c"), va("bailando").map { it.id })
    mira("no hace falta recordarla bien", uno("bailando en la disco te vi")?.let { it.id == "c" && it.t == 5.0 && !it.igual } == true, uno("bailando en la disco te vi")?.verso)
    mira("ni todas las palabras", uno("te vi cantando en la disco")?.id == "c", uno("te vi cantando en la disco")?.verso)
    mira("pero si se parece poco, no", va("quiero vivir en la playa").isEmpty(), va("quiero vivir en la playa").map { it.verso })
    mira("si alguna la lleva tal cual, las parecidas no salen", va("la noche rara").map { it.id } == listOf("a"), va("la noche rara").map { it.id })
    mira("cada canción sale una vez, por donde primero lo dice", va("noche").map { it.id }.sorted() == listOf("a", "d") && va("noche").first { it.id == "a" }.t == 10.0, va("noche").map { it.id })
    val e = Hallar.Letra("e", listOf(1.0 to "la noche", 2.0 to "la noche", 3.0 to "la noche"), .9f); mira("delante, la que más escuchas", Hallar.letras("la noche", l + e).first().id == "e", Hallar.letras("la noche", l + e).map { it.id })
    mira("sin nada escrito, nada", va("").isEmpty() && va("!!").isEmpty())
    val r = java.util.Random(3); val v = List(900) { (0..2 + r.nextInt(3)).map { ('a' + r.nextInt(26)) }.joinToString("") }; val mil = List(1500) { i -> Hallar.Letra("m$i", List(45) { (it * 4.0) to (0..6).joinToString(" ") { v[r.nextInt(v.size)] } }) }
    repeat(4) { Hallar.letras("te vi cantando en la disco", mil) }; val t0 = System.nanoTime(); repeat(5) { Hallar.letras("${v[3]} ${v[9]} ${v[40]} ${v[70]}", mil); Hallar.letras("te vi cantando", mil) }; val ms = (System.nanoTime() - t0) / 1e7
    mira("entre mil quinientas letras, en un momento", ms < 120, "$ms ms")
}

fun casan() {
    val x = b("1", "DESPECHÁ", "ROSALÍA"); mira("lleva lo escrito", Hallar.casa("despecha", x) && Hallar.casa("rosalia desp", x) && Hallar.casa("bad bunny", b("2", "BadBunny", "")) && Hallar.casa("badbunny", b("2", "Bad Bunny", "")))
    mira("solo se le parece", !Hallar.casa("despacha", x) && !Hallar.casa("rosalai", x)); mira("sin escribir nada, no", !Hallar.casa(" ", x))
}

fun main() {
    llana(); canciones(); marca(); letras(); casan(); rebusca()
    println(if (fallos == 0) "\nTODO BIEN: $van de $van" else "\n$fallos MAL de $van"); if (fallos > 0) kotlin.system.exitProcess(1)
}
