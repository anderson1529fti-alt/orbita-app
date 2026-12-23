// 9.0 · Prueba en el ordenador de los números que cuentan, las barras que crecen, los puntos de «está pensando» (Cuentas.kt) y las
// listas de las que se quitan cosas (Pila.mezcla): lo quitado se queda en su sitio mientras se va, y lo demás no se mueve de orden.
// Uso: pruebas/muda/muda.sh
package prueba

import kotlin.math.abs
import kotlin.random.Random

private var fallos = 0; private var van = 0
private fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
private fun es(que: String, sale: Any?, esperado: Any?) = mira(que, sale == esperado, "sale $sale, tocaba $esperado")
private fun List<Puesta>.di() = joinToString(" ") { it.id + (if (it.va) "~" else "") }

fun main() {
    val pasos = (0..200).map { it / 200f }
    // ---- un número que cuenta hasta su valor
    es("empieza en lo que había", Cuentas.entre(40.0, 128.0, 0f), 40.0); es("y acaba justo en su valor", Cuentas.entre(40.0, 128.0, 1f), 128.0)
    es("pasado el tiempo, ahí se queda", Cuentas.entre(0.0, 12345.0, 1.4f), 12345.0); es("antes de empezar, lo que había", Cuentas.entre(3.0, 9.0, -.2f), 3.0)
    mira("al subir no baja nunca, ni se pasa", pasos.zipWithNext().all { (x, y) -> Cuentas.entre(0.0, 500.0, y) >= Cuentas.entre(0.0, 500.0, x) } && pasos.all { Cuentas.entre(0.0, 500.0, it) in 0.0..500.0 })
    mira("de más a menos, tampoco", pasos.zipWithNext().all { (x, y) -> Cuentas.entre(500.0, 20.0, y) <= Cuentas.entre(500.0, 20.0, x) } && pasos.all { Cuentas.entre(500.0, 20.0, it) in 20.0..500.0 })
    mira("corre al principio: a la mitad ya lleva más de cuatro quintos", Cuentas.entre(0.0, 100.0, .5f) > 80.0, Cuentas.entre(0.0, 100.0, .5f))
    mira("y llega despacio: en la última décima, casi nada", 100.0 - Cuentas.entre(0.0, 100.0, .9f) < 1.0, Cuentas.entre(0.0, 100.0, .9f))

    // ---- las barras de una gráfica
    for (r in listOf(false, true)) {
        val c = if (r) " (con rebote)" else ""
        mira("cada barra sale de donde estaba y acaba en su altura$c", (0 until 24).all { Cuentas.barra(12f, 80f, it, 24, 0f, r) == 12f && Cuentas.barra(12f, 80f, it, 24, 1f, r) == 80f })
        mira("nunca por debajo de cero$c", pasos.all { t -> (0 until 7).all { Cuentas.barra(60f, 0f, it, 7, t, r) >= 0f && Cuentas.barra(0f, 60f, it, 7, t, r) >= 0f } })
        mira("al empezar todas están quietas y la primera sale ya$c", Cuentas.barra(0f, 100f, 0, 24, .05f, r) > 4f, Cuentas.barra(0f, 100f, 0, 24, .05f, r))
        mira("la última sale antes de los dos tercios$c", Cuentas.barra(0f, 100f, 23, 24, .66f, r) > 10f, Cuentas.barra(0f, 100f, 23, 24, .66f, r))
        mira("una sola también va$c", Cuentas.barra(0f, 100f, 0, 1, .5f, r) > 70f, Cuentas.barra(0f, 100f, 0, 1, .5f, r))
        mira("sin saltos: en 700 ms, de un fotograma a otro nunca más de un quinto$c", (0..42).map { it / 42f }.zipWithNext().all { (x, y) -> (0 until 24).all { abs(Cuentas.barra(0f, 100f, it, 24, y, r) - Cuentas.barra(0f, 100f, it, 24, x, r)) < 20f } })
    }
    mira("salen de izquierda a derecha", pasos.all { t -> (0 until 23).all { Cuentas.barra(0f, 100f, it, 24, t, false) >= Cuentas.barra(0f, 100f, it + 1, 24, t, false) } })
    mira("sin rebote no se pasan", pasos.all { t -> (0 until 24).all { Cuentas.barra(0f, 100f, it, 24, t, false) <= 100f } })
    val alto = pasos.maxOf { Cuentas.barra(0f, 90f, 0, 24, it, true) }; mira("con rebote se pasan una pizca, sin salirse de la gráfica (90 de 96)", alto > 91f && alto <= 96f, alto)

    // ---- los puntos de «está pensando»
    val s = (0..600).map { it / 100f }
    mira("suben entre 0 y 1", s.all { t -> (0..2).all { Cuentas.punto(it, t) in 0f..1f } } && s.maxOf { Cuentas.punto(0, it) } > .95f)
    es("empiezan abajo", (0..2).map { Cuentas.punto(it, 0f) }, listOf(0f, 0f, 0f))
    val picos = (0..2).map { i -> (0..100).map { it / 100f }.maxByOrNull { Cuentas.punto(i, it) }!! }; mira("uno detrás de otro", picos[0] < picos[1] && picos[1] < picos[2], picos)
    mira("y descansan un momento los tres antes de volver", s.any { t -> t > .5f && (0..2).all { Cuentas.punto(it, t) == 0f } })
    mira("sin saltos entre fotogramas", (0..360).map { it / 60f }.zipWithNext().all { (x, y) -> (0..2).all { abs(Cuentas.punto(it, y) - Cuentas.punto(it, x)) < .2f } })

    // ---- los nombres de los mensajes (dos en el mismo milisegundo, dos nombres)
    es("los que se repiten llevan número", Cuentas.sinRepetir(listOf("7", "8", "7", "7")), listOf("7", "8", "7#1", "7#2")); es("ninguno, ninguno", Cuentas.sinRepetir(listOf()), listOf<String>())
    val raros = Cuentas.sinRepetir(listOf("a", "a#1", "a", "a#1")); mira("ni aunque ya hubiera uno con ese número", raros.toSet().size == 4 && raros[0] == "a" && raros[1] == "a#1", raros)

    // ---- la fila que se va (o que llega): cuánto de su hueco ocupa y cuánto se ve
    es("puesta: su hueco entero y se ve del todo", Cuentas.hueco(1f) to Cuentas.luz(1f), 1f to 1f); es("fuera: ni hueco ni luz", Cuentas.hueco(0f) to Cuentas.luz(0f), 0f to 0f)
    val ks = (0..200).map { it / 200f }; mira("las dos, siempre a más", ks.zipWithNext().all { (x, y) -> Cuentas.hueco(y) >= Cuentas.hueco(x) && Cuentas.luz(y) >= Cuentas.luz(x) })
    mira("mientras se ve, las de debajo casi no han subido (no la pisan)", ks.filter { Cuentas.luz(it) > .05f }.all { Cuentas.hueco(it) > .8f }, ks.filter { Cuentas.luz(it) > .05f }.minOf { Cuentas.hueco(it) })
    mira("el hueco no da tirones: ni al empezar ni al acabar", ks.zipWithNext().maxOf { (x, y) -> Cuentas.hueco(y) - Cuentas.hueco(x) } < .012f && Cuentas.hueco(.02f) < .01f, ks.zipWithNext().maxOf { (x, y) -> Cuentas.hueco(y) - Cuentas.hueco(x) })

    // ---- una lista de la que se quitan cosas
    var n = 0; val sig = { ++n }
    val l = Pila.mezcla(listOf(), listOf("a", "b", "c"), sig); es("las primeras, en su orden", l.di(), "a b c"); es("sin cambios, igual", Pila.mezcla(l, listOf("a", "b", "c"), sig), l)
    es("la quitada se queda en su sitio, yéndose", Pila.mezcla(l, listOf("a", "c"), sig).di(), "a b~ c"); es("la primera", Pila.mezcla(l, listOf("b", "c"), sig).di(), "a~ b c"); es("la última", Pila.mezcla(l, listOf("a", "b"), sig).di(), "a b c~")
    es("dos seguidas, en su orden", Pila.mezcla(l, listOf("c"), sig).di(), "a~ b~ c"); es("todas", Pila.mezcla(l, listOf(), sig).di(), "a~ b~ c~")
    val q = Pila.mezcla(l, listOf("a", "c"), sig); es("si cambia algo más mientras se va, sigue ahí", Pila.mezcla(q, listOf("a", "c", "d"), sig).di(), "a b~ c d")
    es("cuando acaba de irse, fuera", Pila.fuera(q, q[1].n).di(), "a c")
    val v = Pila.mezcla(q, listOf("a", "b", "c"), sig); mira("si vuelve mientras se iba, es otra", v.count { it.id == "b" && it.va } == 1 && v.count { it.id == "b" && !it.va } == 1 && v.map { it.n }.toSet().size == 4, v.di())
    es("con otro orden, manda el nuevo y la que se va sigue detrás de la suya", Pila.mezcla(q, listOf("c", "a"), sig).di(), "c a b~"); es("las que siguen son las mismas, no se rehacen", Pila.mezcla(l, listOf("c", "a", "b"), sig).map { it.n }, listOf(l[2].n, l[0].n, l[1].n))
    fun cruza(ids: String) = Pila.cruza(l, Pila.mezcla(l, ids.split(" ").filter { it.isNotEmpty() }, sig))
    es("si las que siguen cambian de orden, se cruzan", listOf(cruza("c a b"), cruza("b a"), cruza("c d a")), listOf(true, true, true))
    es("si no (igual, una menos, una más en medio, ninguna), no", listOf(cruza("a b c"), cruza("a c"), cruza("a d b c"), cruza("x y"), cruza("")), listOf(false, false, false, false, false))
    var p = listOf<Puesta>(); var mal = ""; val az = Random(9)
    repeat(3000) {
        val ids = (0..9).map { "x$it" }.shuffled(az).take(az.nextInt(10)); val antes = p; p = Pila.mezcla(p, ids, sig)
        if (Pila.abiertas(p) != ids) mal = "orden: ${p.di()} de $ids"
        if (p.map { it.n }.toSet().size != p.size) mal = "repetidas: $p"
        if (p.filter { it.va }.any { x -> antes.none { it.n == x.n } }) mal = "se va una que no estaba"
        if (antes.filter { !it.va && it.id !in ids }.any { x -> p.none { it.n == x.n && it.va } }) mal = "una quitada ha desaparecido de golpe"
        while (p.count { it.va } > 3) p = Pila.fuera(p, p.first { it.va }.n)
    }
    es("tres mil cambios al azar: siempre el orden bueno, ninguna repetida y ninguna desaparece de golpe", mal, "")
    println("$van pruebas, $fallos mal"); if (fallos > 0) kotlin.system.exitProcess(1)
}
