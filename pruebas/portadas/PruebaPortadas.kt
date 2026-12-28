// 9.0 beta 5 · Prueba en el ordenador de qué portadas se quedan en la memoria (Portadas.kt): cuánto ocupan, cuáles se sueltan y cuándo se vuelven a pedir.
// Uso: pruebas/portadas/portadas.sh
import kotlin.random.Random
import kotlin.system.exitProcess
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
fun <T> es(que: String, sale: T, esperado: T) = mira(que, sale == esperado, "$sale (tenía que ser $esperado)")

/** Pide la portada [k] y hace que llegue: lo que hay que soltar por ella. */
private fun Portadas.trae(k: String, b: Long, lado: Int = 100, fijas: Set<String> = emptySet()): List<String>? { val n = pide(k, lado); return entra(k, n, lado, b, fijas) }

fun pedir() {
    val p = Portadas(100)
    val n = p.pide("a", 100); mira("la primera vez hay que traerla", n > 0, n)
    es("mientras viene, no se pide otra vez", p.pide("a", 100), 0)
    es("cabe: no hay que soltar nada", p.entra("a", n, 100, 40), emptyList<String>()); es("cuenta lo que ocupa", p.bytes, 40L); es("y cuántas hay", p.cuantas, 1)
    es("ya está: no se pide", p.pide("a", 100), 0); es("más pequeña tampoco", p.pide("a", 46), 0); es("ni un pelín más grande", p.pide("a", 112), 0)
    val m = p.pide("a", 300); mira("bastante más grande, sí: otra vez a por ella", m > n, m); es("una sola vez", p.pide("a", 300), 0)
    es("la grande ocupa el sitio de la pequeña", p.entra("a", m, 300, 90), emptyList<String>()); es("y no se cuentan las dos", p.bytes, 90L); es("sigue siendo una", p.cuantas, 1)
}
fun tarde() {
    val p = Portadas(1000); val chica = p.pide("a", 100); val grande = p.pide("a", 300)
    es("llega antes la grande", p.entra("a", grande, 300, 90), emptyList<String>()); es("la pequeña, que venía detrás, sobra", p.entra("a", chica, 100, 10), null); es("y no cuenta", p.bytes, 90L)
    val q = Portadas(1000); val vieja = q.pide("a", 100); q.olvida("a"); val nueva = q.pide("a", 100)
    mira("si la portada cambia, se pide otra vez aunque la de antes esté de camino", nueva > vieja, nueva)
    es("la de antes ya no vale", q.entra("a", vieja, 100, 10), null); es("no se guarda", q.cuantas, 0); es("la nueva, sí", q.entra("a", nueva, 100, 20), emptyList<String>()); es("con lo suyo", q.bytes, 20L)
    q.olvida("a"); es("al cambiar la que ya estaba, deja de contar", q.bytes, 0L); mira("y se puede volver a pedir", q.pide("a", 100) > 0)
    val r = Portadas(1000); val x = r.pide("a", 100); r.vacia(); es("al empezar de cero, lo que venía de antes no vale", r.entra("a", x, 100, 10), null); mira("y se vuelve a pedir", r.pide("a", 100) > x)
}
fun entera() {
    val p = Portadas(1000); val n = p.pide("a", 200); p.entra("a", n, Portadas.ENTERA, 50)
    es("si la foto no da para más, no se vuelve a buscar por mucho que se agrande", p.pide("a", 4000), 0)
}
fun fallar() {
    val p = Portadas(1000); val n = p.pide("a", 100); p.falla("a", n); mira("si no ha llegado, se puede volver a pedir", p.pide("a", 100) > n)
    val q = Portadas(1000); q.trae("a", 10); val m = q.pide("a", 300); q.falla("a", m); es("si falla la grande, la pequeña sigue", q.bytes, 10L); es("y no se pide más pequeña", q.pide("a", 100), 0); mira("pero la grande sí", q.pide("a", 300) > m)
    val r = Portadas(1000); val v = r.pide("a", 100); r.olvida("a"); val w = r.pide("a", 100); r.falla("a", v); es("el fallo de una que ya no vale no toca a la nueva", r.pide("a", 100), 0); es("que llega bien", r.entra("a", w, 100, 5), emptyList<String>())
}
fun soltar() {
    val p = Portadas(100); p.trae("a", 40); p.trae("b", 40)
    es("si no cabe, fuera la que hace más que no se ve", p.trae("c", 40), listOf("a")); es("y deja de contar", p.bytes, 80L); mira("la que se ha soltado se puede volver a pedir", p.pide("a", 100) > 0)
    val q = Portadas(100); q.trae("a", 40); q.trae("b", 40); q.ve("a"); q.deja("a"); es("haberla visto hace un momento cuenta: sale la otra", q.trae("c", 40), listOf("b"))
    val r = Portadas(100); for (i in 0..4) r.trae("$i", 20); es("se sueltan las que hagan falta, en orden", r.trae("x", 50), listOf("0", "1", "2"))
    val s = Portadas(100); s.trae("a", 40); es("una más grande que todo el sitio se queda: es la que se acaba de pedir", s.trae("x", 500), listOf("a")); es("hasta que llega otra", s.trae("b", 10), listOf("x"))
}
fun aLaVista() {
    val p = Portadas(100); p.trae("a", 40); p.trae("b", 40); p.ve("a"); es("la que está a la vista no se suelta", p.trae("c", 40), listOf("b"))
    p.ve("c"); es("si todas están a la vista, ninguna", p.trae("d", 40), emptyList<String>()); es("aunque se pase", p.bytes, 120L)
    p.deja("a"); es("una que deja de verse pasa a ser la última vista: antes sale la otra", p.trae("e", 10), listOf("d")); es("y ya le puede tocar a ella", p.trae("f", 40), listOf("a"))
}
fun variosSitios() {
    val p = Portadas(100); p.trae("a", 40); p.ve("a"); p.ve("a"); p.deja("a"); p.trae("b", 40)
    es("la enseñan dos sitios: con uno que la deje no basta", p.trae("c", 40), listOf("b")); p.deja("a"); es("con los dos, sí", p.trae("d", 40), listOf("c"))
    mira("se sabe cuál está en la pantalla", p.seVe("a").not() && p.apply { ve("d") }.seVe("d"))
    val q = Portadas(100); q.ve("a"); q.trae("a", 60); es("se puede estar mirando antes de que llegue", q.trae("b", 60), emptyList<String>()); q.deja("a"); q.deja("a"); q.deja("a"); q.ve("a"); es("dejarla de más no descuenta", q.trae("c", 60), listOf("b"))
}
fun fijas() {
    val p = Portadas(100); p.trae("suena", 40); p.trae("b", 40); es("la de la canción que suena no se suelta nunca", p.trae("c", 40, fijas = setOf("suena")), listOf("b"))
    val q = Portadas(1000); for (k in listOf("a", "b", "c", "suena")) q.trae(k, 10); q.ve("b"); es("si Android va justo de memoria, solo se queda lo que se ve y lo que suena", q.suelta(setOf("suena")).sorted(), listOf("a", "c")); es("y se cuenta bien", q.bytes, 20L)
    q.vacia(); es("vacía", q.bytes to q.cuantas, 0L to 0)
}
/** Veinte mil cosas al azar: las cuentas cuadran siempre y nunca se suelta lo que no se debe. */
fun azar() {
    val r = Random(7); val p = Portadas(1000); val ks = List(40) { "k$it" }; val hay = HashMap<String, Long>(); val ven = HashMap<String, Int>(); val viene = ArrayList<Triple<String, Int, Int>>(); var mal = ""
    repeat(20000) { i ->
        val k = ks[r.nextInt(ks.size)]; val fija = setOf(ks[i / 500 % ks.size])
        fun fuera(l: List<String>, llega: String?) { for (x in l) { if ((ven[x] ?: 0) > 0) mal = "$i: soltó $x, que se veía"; if (x in fija) mal = "$i: soltó $x, que era fija"; if (x == llega) mal = "$i: soltó la que llegaba"; if (hay.remove(x) == null) mal = "$i: soltó $x, que no estaba" } }
        when (r.nextInt(12)) {
            in 0..4 -> { val l = 50 + r.nextInt(400); val n = p.pide(k, l); if (n > 0) viene.add(Triple(k, n, l)) else if (k !in hay && viene.none { it.first == k }) mal = "$i: no deja pedir $k, que no está ni viene" }
            in 5..8 -> if (viene.isNotEmpty()) { val (x, n, l) = viene.removeAt(r.nextInt(viene.size)); val b = 20L + r.nextInt(200); val s = p.entra(x, n, l, b, fija)
                if (s != null) { hay[x] = b; fuera(s, x); if (p.bytes > 1000 && hay.keys.any { it != x && it !in fija && (ven[it] ?: 0) == 0 }) mal = "$i: se pasa (${p.bytes}) y aún podía soltar" } }
            9 -> { p.ve(k); ven[k] = (ven[k] ?: 0) + 1 }
            10 -> { if ((ven[k] ?: 0) > 0) { p.deja(k); ven[k] = ven[k]!! - 1 } }
            else -> when (r.nextInt(6)) { 0 -> { p.olvida(k); hay.remove(k); viene.removeAll { it.first == k } }; 1 -> fuera(p.suelta(fija), null); 2 -> if (viene.isNotEmpty()) { val (x, n, _) = viene.removeAt(0); p.falla(x, n) } }
        }
        if (mal.isEmpty() && p.bytes != hay.values.sum()) mal = "$i: cuenta ${p.bytes} y hay ${hay.values.sum()}"
        if (mal.isEmpty() && p.cuantas != hay.size) mal = "$i: dice ${p.cuantas} y hay ${hay.size}"
        if (mal.isNotEmpty()) { mira("al azar", false, mal); return }
    }
    mira("veinte mil cosas al azar: las cuentas cuadran y no se suelta nada que se esté viendo", true)
}
/** 9.0 · Los colores de cada portada: se buscan una vez y, si la portada llega más tarde o cambia, otra. */
fun colores() {
    val p = Paletas<String>(3); val n = p.pide("a"); mira("los colores de una portada se buscan la primera vez", n > 0, n); es("mientras vienen, no se buscan otra vez", p.pide("a"), 0); mira("y se sabe que están al llegar", p.buscando("a") && !p.sabe("a"))
    mira("llegan", p.llega("a", n, "azul")); es("y ahí están", p.de("a"), "azul"); mira("ya no están al llegar", p.sabe("a") && !p.buscando("a")); es("no hace falta buscarlos más", p.pide("a"), 0)
    val b = p.pide("b"); p.llega("b", b, null); mira("de una portada gris (o que aún no está) también se sabe: ninguno", p.sabe("b") && p.de("b") == null)
    p.olvida("b"); val otra = p.pide("b"); mira("al llegar la portada, o cambiarla, se buscan otra vez", !p.sabe("b") && otra > b, otra); mira("lo que venía de la de antes ya no vale", !p.llega("b", b, "gris") && !p.sabe("b")); mira("lo de la nueva, sí", p.llega("b", otra, "rojo") && p.de("b") == "rojo")
    p.de("a"); for (k in listOf("c", "d")) p.llega(k, p.pide(k), k); es("solo se guardan las últimas que se han mirado", listOf("a", "b", "c", "d").filter { p.sabe(it) }, listOf("a", "c", "d")); mira("la que se ha soltado se puede volver a buscar", p.pide("b") > 0)
    // (Nova los mira desde su hilo mientras la pantalla los pide y los olvida)
    val q = Paletas<Int>(20); val mal = java.util.concurrent.atomic.AtomicReference("")
    val hilos = List(4) { h -> kotlin.concurrent.thread { val r = Random(h); try { repeat(60000) { val k = "k${r.nextInt(40)}"; when (r.nextInt(5)) { 0 -> q.olvida(k); 1, 2 -> { val x = q.pide(k); if (x > 0) q.llega(k, x, k.drop(1).toInt()) }; else -> { val v = q.de(k); if (v != null && v != k.drop(1).toInt()) mal.set("$k tiene los de $v") } } } } catch (e: Throwable) { mal.set("$e") } } }
    hilos.forEach { it.join() }; mira("desde varios hilos a la vez no se rompe ni se mezclan", mal.get().isEmpty(), mal.get())
}
fun main() {
    pedir(); tarde(); entera(); fallar(); soltar(); aLaVista(); variosSitios(); fijas(); azar(); colores()
    println("$van comprobaciones, $fallos mal"); if (fallos > 0) exitProcess(1)
}
