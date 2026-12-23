// 9.0 · Prueba en el ordenador de los números que cuentan, las barras que crecen, los puntos de «está pensando» (Cuentas.kt) y las
// listas de las que se quitan cosas (Pila.mezcla): lo quitado se queda en su sitio mientras se va, y lo demás no se mueve de orden.
// Y el compás al que se mueve todo lo que no para (Metronomo, también en Cuentas.kt).
// Uso: pruebas/muda/muda.sh
package prueba

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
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

    // ---- el compás de lo que se mueve sin parar: todos en los mismos fotogramas
    class Va(val toca: Int, val medio: Int, val lento: Int, val sueltos: Int, val seguidos: Double)
    fun va(hz: Double, seg: Int = 10, tiembla: Double = 0.0, aturde: Int = 0): Va {
        val m = Metronomo(); val az = Random(3); var a = 0; var b = 0; var c = 0; var mal = 0; var ant = 0L; var largo = 0.0; var i = 0
        while (i < hz * seg) {
            val ns = 5_000_000_000L + ((i / hz + tiembla * (az.nextDouble() - .5) / 1000) * 1e9).toLong()
            // (preguntan en cualquier orden, y varias veces en el mismo fotograma: la respuesta es la misma)
            val x = m.toca(ns); val z = m.lento(ns); val y = m.medio(ns); if (m.toca(ns) != x || m.medio(ns) != y || m.lento(ns) != z) mal++
            if (y && !x || z && !y) mal++
            if (x) { a++; if (ant != 0L) largo = maxOf(largo, (ns - ant) / 1e6); ant = ns }; if (y) b++; if (z) c++
            i += if (aturde > 0 && az.nextInt(aturde) == 0) 4 else 1
        }
        return Va((a / seg.toDouble()).roundToInt(), (b / seg.toDouble()).roundToInt(), (c / seg.toDouble()).roundToInt(), mal, largo)
    }
    for ((hz, bien) in listOf(144.0 to Triple(72, 36, 12), 120.0 to Triple(60, 30, 10), 90.0 to Triple(90, 30, 10), 60.0 to Triple(60, 30, 10))) {
        val v = va(hz); es("a ${hz.toInt()} por segundo: lo rápido, lo de la mitad y lo lento", Triple(v.toca, v.medio, v.lento), bien); es("y todos reciben la misma respuesta, unos dentro de otros", v.sueltos, 0)
        val t = va(hz, tiembla = .5); es("aunque la pantalla tiemble media milésima", Triple(t.toca, t.medio, t.lento), bien)
    }
    mira("con fotogramas que se saltan, lo rápido no se pasa nunca de los 14 ms por su culpa", va(144.0, aturde = 1_000_000).seguidos < 14.0)
    run {
        val m = Metronomo(); mira("la primera vez, toca todo", m.toca(7_000_000L) && m.medio(7_000_000L) && m.lento(7_000_000L)); mira("si el reloj vuelve atrás, no se queda parado", m.toca(3_000_000L) && m.lento(3_000_000L))
        mira("después de un rato sin nadie, también", m.lento(9_000_000_000L))
        // los que duermen entre medias y solo preguntan al despertar (con nadie más moviéndose): a su paso también, sin perder el compás
        for ((hz, m1, l1) in listOf(Triple(144.0, 34..37, 11..14), Triple(120.0, 28..41, 10..14), Triple(90.0, 28..31, 10..14), Triple(60.0, 28..31, 10..13))) {
            fun solo(ms: Int, cual: Metronomo.(Long) -> Boolean): Int {
                val q = Metronomo(); val az = Random(5); var i = 0; var n = 0; var desde = 0L
                while (i < hz * 10) { val ns = 1_000_000_000L + (i / hz * 1e9).toLong(); if (ns >= desde && q.cual(ns)) { n++; desde = ns + ((ms + 1 + 2 * az.nextDouble()) * 1e6).toLong() }; i++ }
                return (n / 10.0).roundToInt()
            }
            val x = solo(22) { medio(it) }; val y = solo(70) { lento(it) }; mira("a ${hz.toInt()}, los que duermen y preguntan al despertar van a su paso", x in m1 && y in l1, "$x $y")
        }
    }

    // ---- Nova dibuja por su cuenta, en otro hilo: que acabe justo antes de que la pantalla vuelva a pintar
    fun pinta(hz: Double, tarda: Double, conUi: Boolean = true, deja: Boolean = true, cada: Int = if (hz > 100) 2 else 1, aurora: Boolean = false): Pair<Int, Int> {
        val m = Metronomo(); val p = 1e9 / hz; val pantalla = HashSet<Long>(); var nova = 0; var i = 40L; val fin = 40L + (hz * 5).toLong(); var ult = -9L; val hechos = ArrayList<Double>(); var duerme = 0L
        while (i < fin) {
            val ns = (i * p).toLong(); if (conUi && m.toca(ns)) pantalla.add(i); if (aurora && ns >= duerme && m.lento(ns)) { pantalla.add(i); duerme = ns + 72_000_000L }
            if (i - ult >= cada && (!deja || m.encaja(ns, (p / 1e6).toFloat(), tarda.toFloat()))) { ult = i; nova++; hechos.add(i + tarda * 1e6 / p) }
            i++
        }
        // (su dibujo se ve en el primer fotograma de la pantalla después de acabar: si no tocaba, es uno de más)
        for (h in hechos) pantalla.add(ceil(h).toLong()); return (pantalla.size / 5.0).roundToInt() to (nova / 5.0).roundToInt()
    }
    for (tarda in listOf(1.0, 3.0, 5.5, 8.0, 11.0)) { val (ve, nova) = pinta(144.0, tarda); mira("a 144, tardando $tarda ms: la pantalla no pinta de más y ella va a 72", ve in 71..73 && nova in 71..73, "$ve $nova") }
    for (tarda in listOf(2.0, 6.0, 9.5)) { val (ve, nova) = pinta(120.0, tarda); mira("a 120, tardando $tarda ms: a 60 las dos", ve in 59..61 && nova in 59..61, "$ve $nova") }
    es("a 60, en cada fotograma, como siempre", pinta(60.0, 6.0), 60 to 60); es("sin nada más moviéndose, no espera a nadie", pinta(144.0, 3.0, conUi = false).second, 72)
    es("ni con solo el fondo, que se mueve de vez en cuando", pinta(144.0, 3.0, conUi = false, cada = 3, aurora = true).second, 48)
    run { val (sin, _) = pinta(144.0, 3.0, deja = false); val (con, _) = pinta(144.0, 3.0); mira("(sin ponerse de acuerdo pintaría más)", sin >= con, "$sin $con") }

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
