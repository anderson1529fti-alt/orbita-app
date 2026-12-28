// 9.0 beta 5 · Prueba en el ordenador de la cola (Cola.kt): mover, quitar y vaciar lo que viene, qué suena después y qué botones van debajo.
// Uso: pruebas/cola/cola.sh
import kotlin.system.exitProcess
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
fun <T> es(que: String, sale: T, esperado: T) = mira(que, sale == esperado, "$sale (tenía que ser $esperado)")

private val Q = listOf("a", "b", "c", "d", "e")   // (suena la b, la 1)
private fun String.l() = map { "$it" }

fun mover() {
    es("la última, a la primera de las que vienen", Cola.mueve(Q, 1, 4, 2), "abecd".l())
    es("la primera que viene, a la última", Cola.mueve(Q, 1, 2, 4), "abdec".l())
    es("un puesto", Cola.mueve(Q, 1, 3, 2), "abdce".l())
    es("a donde ya está, nada", Cola.mueve(Q, 1, 3, 3), Q)
    es("la que suena no se mueve", Cola.mueve(Q, 1, 1, 3), Q)
    es("ni las que ya han sonado", Cola.mueve(Q, 1, 0, 3), Q)
    es("ninguna se cuela delante de la que suena: se queda detrás de ella", Cola.mueve(Q, 1, 4, 0), "abecd".l())
    es("más allá del final, al final", Cola.mueve(Q, 1, 2, 99), "abdec".l())
    es("una que no hay, nada", Cola.mueve(Q, 1, 9, 2), Q)
}
fun quitar() {
    es("se quita una de las que vienen", Cola.quita(Q, 1, 3), "abce".l())
    es("la que suena no se quita", Cola.quita(Q, 1, 1), Q); es("ni las de antes", Cola.quita(Q, 1, 0), Q); es("ni una que no hay", Cola.quita(Q, 1, 7), Q)
    es("vaciarla deja la que suena y lo de antes", Cola.vacia(Q, 1), "ab".l())
    es("vacía ya, igual", Cola.vacia("ab".l(), 1), "ab".l()); es("sin nada, nada", Cola.vacia(emptyList(), -1), emptyList<String>())
}
fun despues() {
    es("la siguiente", Cola.despues(5, 1, "off"), 2); es("la última no tiene siguiente", Cola.despues(5, 4, "off"), -1)
    es("repitiendo toda la lista, vuelve a la primera", Cola.despues(5, 4, "all"), 0); es("repitiendo toda la lista, por el medio es la siguiente", Cola.despues(5, 1, "all"), 2)
    es("repitiendo esta, es esta", Cola.despues(5, 1, "one"), 1); es("sin nada puesto, ninguna", Cola.despues(0, -1, "all"), -1)
    es("una sola, repitiendo la lista: ella misma", Cola.despues(1, 0, "all"), 0)
}
fun claves() {
    val l = "abcab".l(); val c = Cola.claves(l)
    es("la misma dos veces tiene dos claves", c.toSet().size, 5); es("la última de cada una lleva su nombre", c, listOf("a~2", "b~2", "c", "a", "b"))
    es("al avanzar la cola, las que quedan conservan su clave", Cola.claves(l.drop(1)), c.drop(1)); es("y otra vez", Cola.claves(l.drop(3)), c.drop(3))
    es("de la clave se saca la canción", c.map { Cola.id(it) }, l); es("también si su nombre lleva una raya", Cola.id("x~y"), "x~y"); es("y repetida", Cola.id(Cola.claves(listOf("x~y", "x~y"))[0]), "x~y")
}
fun final() {
    es("sin repetir ni radio, se acaba", Cola.fin("off", false), "Aquí se acaba la música")
    mira("con la radio sigue", "sin parar" in Cola.fin("off", true)); mira("repitiendo todas, vuelve a empezar", "otra vez" in Cola.fin("all", false))
    mira("repitiendo esta, se dice", "repite" in Cola.fin("one", false)); mira("repitiendo esta manda más que la radio", "repite" in Cola.fin("one", true))
}
fun losetas() {
    es("una canción tuya", Cola.losetas("", false, true), listOf("letra", "karaoke", "parecidas", "dormir"))
    es("una que no se puede cantar", Cola.losetas("", false, false), listOf("letra", "parecidas", "dormir"))
    es("un avance de 30 segundos", Cola.losetas("preview", true, false), listOf("apunta", "dormir"))
    es("una emisora", Cola.losetas("radio", true, false), listOf("visual", "dormir")); es("un vídeo", Cola.losetas("yt", true, false), listOf("fuera", "dormir"))
}
fun menu() {
    es("la que suena", Cola.menu(true, false, "", false), listOf("lista", "comparte", "clip", "visual"))
    es("otra de tu música: se puede poner después o al final", Cola.menu(false, false, "", false), listOf("despues", "cola", "lista", "comparte"))
    es("una de prueba no se comparte ni tiene videoclip", Cola.menu(true, false, "", true), listOf("lista", "visual")); es("una de prueba que no suena", Cola.menu(false, false, "", true), listOf("despues", "cola", "lista"))
    es("un avance se puede apuntar para conseguirla", Cola.menu(true, true, "preview", false), listOf("comparte", "visual", "apunta"))
    es("una emisora", Cola.menu(true, true, "radio", false), listOf("comparte", "visual")); es("un vídeo ya se ve", Cola.menu(true, true, "yt", false), listOf("comparte"))
}
fun soltar() {
    es("se suelta dos puestos más abajo", Cola.destino("bcad".l(), "abcd".l(), "a"), 0 to 2); es("y uno más arriba", Cola.destino("acbd".l(), "abcd".l(), "c"), 2 to 1)
    es("donde estaba, nada", Cola.destino("abcd".l(), "abcd".l(), "b"), null)
    es("si mientras la llevas empieza la primera, cuentan las que quedan", Cola.destino("abdce".l(), "bcde".l(), "d"), 2 to 1)
    es("si la que empieza es la que llevas, nada", Cola.destino("bacd".l(), "bcd".l(), "a"), null)
    es("si mientras tanto llega otra al final, no molesta", Cola.destino("bac".l(), "abcx".l(), "a"), 0 to 1)
    es("con la lista de antes y sin moverla, nada aunque haya empezado otra", Cola.destino("abcd".l(), "bcd".l(), "c"), null)
}
fun veces() {
    es("la normal", Cola.veces(1f), "1×"); es("con coma", Cola.veces(1.25f), "1,25×"); es("más despacio", Cola.veces(0.9f), "0,9×"); es("el doble", Cola.veces(2f), "2×"); es("la mitad", Cola.veces(.5f), "0,5×")
    es("sin decimales de más", Cola.veces(1.1500001f), "1,15×"); es("casi la normal es la normal", Cola.veces(1.0004f), "1×"); es("dos decimales, como mucho", Cola.veces(1.3333f), "1,33×")
}
/** Lo que ocupa todo junto. */
private fun total(e: Encaje.Sitio, fijo: Int, n: Int) = fijo + e.arte + n * e.hueco + 2 * e.aire
fun encaje() {
    val m = Encaje.reparte(851, 440, 6, 10, 26, 190, 353); es("en un móvil normal la portada se queda con lo que sobra", listOf(m.arte, m.hueco, m.aire), listOf(351, 10, 0)); es("y todo cabe justo", total(m, 440, 6), 851)
    val a = Encaje.reparte(1000, 440, 6, 10, 26, 190, 353); es("en uno muy alto no pasa del ancho", a.arte, 353); es("los huecos crecen hasta su tope", a.hueco, 26); mira("lo demás, arriba y abajo, sin pasarse", a.aire > 0 && total(a, 440, 6) in 996..1000, total(a, 440, 6))
    val c = Encaje.reparte(640, 440, 6, 10, 26, 190, 353); es("en uno bajito no baja de su mínimo", listOf(c.arte, c.hueco, c.aire), listOf(190, 10, 0)); mira("y entonces se desliza", total(c, 440, 6) > 640)
    val todos = (400..1400).map { Encaje.reparte(it, 440, 6, 10, 26, 190, 353) to it }
    mira("nunca se pasa de lo que se ve si la portada aún podía encoger", todos.all { (e, ve) -> e.arte == 190 || total(e, 440, 6) <= ve }); mira("ni deja un hueco abajo", todos.all { (e, ve) -> total(e, 440, 6) >= ve - 6 || e.arte == 190 && total(e, 440, 6) > ve }, todos.firstOrNull { (e, ve) -> total(e, 440, 6) < ve - 6 }?.second)
    mira("con más alto, nada encoge", todos.zipWithNext().all { (x, y) -> y.first.arte >= x.first.arte && y.first.hueco >= x.first.hueco })
    val l = Encaje.reparte(1000, 440, 6, 10, 26, 190, 9999); es("la letra lo llena todo", listOf(l.arte, l.hueco, l.aire), listOf(500, 10, 0))
    val s = Encaje.reparte(300, 200, 0, 10, 26, 50, 353); es("sin huecos también", listOf(s.arte, s.aire), listOf(100, 0))
}
fun faltan() {
    es("una de las que vienen que ya no está se va, y la que suena sigue", Cola.sin(Q, 1, setOf("d")), "abce".l() to 1); es("una de antes: la que suena baja un puesto", Cola.sin(Q, 1, setOf("a")), "bcde".l() to 0)
    es("si se va la que suena, toca la que venía detrás", Cola.sin(Q, 1, setOf("b")), "acde".l() to 1); es("aunque se vayan varias seguidas", Cola.sin(Q, 1, setOf("b", "c", "d")), "ae".l() to 1)
    es("si no venía ninguna, la última que queda", Cola.sin(Q, 4, setOf("e")), "abcd".l() to 3); es("si no queda ninguna, ninguna", Cola.sin(Q, 1, Q.toSet()), emptyList<String>() to -1)
    es("al poner una lista en la que faltan canciones suena la elegida, no la de al lado", Cola.valen(Q, 3) { it != "a" && it != "b" }, "cde".l() to 1); es("si falta la elegida, la que venía detrás", Cola.valen(Q, 1) { it != "b" }, "acde".l() to 1)
    es("… y si era la última, la última que queda", Cola.valen(Q, 4) { it != "e" }, "abcd".l() to 3); es("sin faltar ninguna, todo igual", Cola.valen(Q, 2) { true }, Q to 2); es("un puesto que no existe: el más cercano", Cola.valen(Q, 9) { true } to Cola.valen(Q, -1) { true }, (Q to 4) to (Q to 0)); es("no queda ninguna", Cola.valen(Q, 2) { false }, emptyList<String>() to -1)
    es("repetida, se van las dos", Cola.sin("abcab".l(), 1, setOf("a")), "bcb".l() to 0); es("las que no están en la cola no cambian nada", Cola.sin(Q, 1, setOf("z")), Q to 1); es("sin nada puesto", Cola.sin(emptyList(), -1, setOf("a")), emptyList<String>() to -1)
}
/** Lo que haría la app con una cola en la que solo se abren las de [bien]: a cuál llega, y cuántas prueba. */
private fun prueba(n: Int, desde: Int, repite: String, bien: Set<Int> = emptySet()): Pair<Int, Int> { var i = desde; var f = 0; while (i !in bien) { f++; i = Cola.trasFallo(n, i, repite, f); if (i < 0) break; check(f < 5000) }; return i to f }
fun fallos() {
    es("una que no se abre: la siguiente", Cola.trasFallo(5, 1, "off", 1), 2); es("la última: ahí se queda", Cola.trasFallo(5, 4, "off", 1), -1); es("la última, repitiendo la lista: la primera", Cola.trasFallo(5, 4, "all", 1), 0)
    es("repitiendo esa misma no insiste con ella", Cola.trasFallo(5, 1, "one", 1), 2); es("una sola, aunque se repita: para", Cola.trasFallo(1, 0, "all", 1), -1)
    es("si no se abre ninguna, no da vueltas sin fin", prueba(3, 0, "all"), -1 to 3); mira("tampoco con una lista larga: para antes de probarlas todas", prueba(2000, 0, "off").let { it.first == -1 && it.second <= 12 }, prueba(2000, 0, "off"))
    es("se salta unas cuantas estropeadas seguidas", prueba(30, 2, "off", setOf(9)), 9 to 7)
}
fun cual() {
    es("la siguiente", Cola.cual("abc".l(), 0, 1, "b"), 1); es("la de antes", Cola.cual("abc".l(), 1, -1, "a"), 0); es("la misma canción delante y detrás: hacia donde va", Cola.cual("aba".l(), 1, 1, "a"), 2); es("… y hacia atrás", Cola.cual("aba".l(), 1, -1, "a"), 0)
    es("de la última a la primera, repitiendo la lista", Cola.cual("abc".l(), 2, 1, "a"), 0); es("más allá (se saltó una que no se abría)", Cola.cual("abcd".l(), 0, 1, "c"), 2); es("una que está antes y otra después: la de después", Cola.cual("cabxc".l(), 1, 1, "c"), 4)
    es("no está", Cola.cual("abc".l(), 0, 1, "z"), -1); es("la misma otra vez, si solo hay una", Cola.cual("a".l(), 0, 1, "a"), 0)
}
fun main() {
    faltan(); fallos(); cual(); mover(); quitar(); despues(); claves(); final(); losetas(); menu(); soltar(); veces(); encaje()
    println(if (fallos == 0) "TODO BIEN: $van de $van" else "$fallos FALLOS de $van"); exitProcess(if (fallos == 0) 0 else 1)
}
