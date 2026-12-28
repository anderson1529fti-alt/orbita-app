// 9.0 · Prueba en el ordenador de lo que se va con su animación (Pila, en Cuentas.kt): las ventanas que se cierran se quedan un momento
// yéndose, sin contar ya como abiertas, y al cambiar de pestaña la de antes se aparta hacia el lado bueno mientras llega la nueva.
// Uso: pruebas/muda/muda.sh
package prueba

import kotlin.math.abs

private var fallos = 0; private var van = 0
private fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
private fun es(que: String, sale: Any?, esperado: Any?) = mira(que, sale == esperado, "sale $sale, tocaba $esperado")
private fun List<Puesta>.di() = joinToString(" ") { it.id + (if (it.va) "~" else "") }

fun main() {
    // ---- las ventanas
    var p = listOf<Puesta>()
    p = Pila.abre(p, "np", 1); p = Pila.abre(p, "more", 2)
    es("se abren una encima de otra", p.di(), "np more"); es("y las dos cuentan", Pila.abiertas(p), listOf("np", "more"))
    es("abrir la que ya está no la mueve ni la hace otra vez", Pila.abre(p, "np", 3), p)
    val c = Pila.cierra(p, "more", true)
    es("al cerrarla se queda, yéndose, en su sitio", c.di(), "np more~"); es("pero ya no cuenta como abierta", Pila.abiertas(c), listOf("np"))
    es("es la misma, no se vuelve a hacer", c[1].n, 2); es("cerrarla dos veces da igual", Pila.cierra(c, "more", true), c)
    es("lo que se abre mientras se va, encima", Pila.abre(c, "speed", 3).di(), "np more~ speed")
    es("si se abre otra vez mientras se iba, es otra y va arriba", Pila.abre(Pila.abre(c, "speed", 3), "more", 4).let { it.di() + " " + it.last().n }, "np speed more 4")
    es("cuando acaba de irse, fuera", Pila.fuera(c, 2).di(), "np"); es("el aviso de una que ya no está no quita otra", Pila.fuera(Pila.abre(c, "more", 9), 2).di(), "np more")
    es("sin animación, fuera al momento", Pila.cierra(p, "more", false).di(), "np"); es("la de abajo también puede irse antes", Pila.cierra(p, "np", true).di(), "np~ more")
    es("cerrar la que no está no hace nada", Pila.cierra(p, "sleep", true), p); es("sin animación no toca a la que ya se estaba yendo", Pila.cierra(c, "more", false).di(), "np more~")
    es("ninguna, ninguna", Pila.abiertas(listOf()), listOf<String>())

    // ---- las pantallas: solo dos a la vez, la que se va (debajo) y la que llega (encima)
    var h = Pila.pasa(listOf(), "inicio", 1, false); es("la primera llega sola", h.di(), "inicio")
    h = Pila.pasa(h, "buscar", 2, true); es("al cambiar, la de antes se va por debajo", h.di(), "inicio~ buscar")
    es("la misma otra vez no cambia nada", Pila.pasa(h, "buscar", 3, true), h)
    es("con prisa, solo queda la última que se iba", Pila.pasa(h, "listas", 3, true).di(), "buscar~ listas")
    es("de vuelta a la que se estaba yendo: llega de nuevo", Pila.pasa(h, "inicio", 3, true).let { it.di() + " " + it.last().n }, "buscar~ inicio 3")
    es("sin animación, solo la nueva", Pila.pasa(h, "listas", 3, false).di(), "listas"); es("al acabar, solo la nueva", Pila.quedan(h).di(), "buscar")

    // ---- hacia dónde
    val t = listOf("inicio", "biblioteca", "buscar", "karaoke", "listas", "tu")
    es("a una pestaña de la derecha: llega de la derecha", Pila.rumbo(t, "inicio", "listas"), Rumbo(1f, 0f)); es("a una de la izquierda: de la izquierda", Pila.rumbo(t, "tu", "buscar"), Rumbo(-1f, 0f))
    es("a Ajustes o a la conversación: hacia dentro", Pila.rumbo(t, "inicio", "ajustes"), Rumbo(0f, 1f)); es("de vuelta: hacia fuera", Pila.rumbo(t, "chat", "inicio"), Rumbo(0f, -1f))
    es("de una de dentro a otra, hacia dentro", Pila.rumbo(t, "ajustes", "voz"), Rumbo(0f, 1f)); es("la primera de todas, desde abajo", Pila.rumbo(t, "", "inicio"), Rumbo(0f, 1f))
    es("el Karaoke llega con lo suyo", Pila.rumbo(t, "inicio", "karaoke"), Rumbo(0f, 1f)); es("al salir del Karaoke, por su lado", Pila.rumbo(t, "karaoke", "tu"), Rumbo(1f, 0f))
    es("con las pestañas en otro orden, manda ese orden", Pila.rumbo(t.reversed(), "inicio", "listas"), Rumbo(-1f, 0f))

    // ---- cuándo se ven las dos
    es("entre pestañas, sí", Pila.juntas("inicio", "buscar", 2, false), true); es("con suaves también (solo se funden)", Pila.juntas("inicio", "buscar", 1, false), true)
    es("sin animaciones, no", Pila.juntas("inicio", "buscar", 0, false), false); es("abriéndose Órbita, no", Pila.juntas("inicio", "buscar", 2, true), false)
    es("al Karaoke, no (ocupa toda la pantalla)", Pila.juntas("inicio", "karaoke", 2, false), false); es("ni al salir de él", Pila.juntas("karaoke", "inicio", 2, false), false)
    es("la primera no echa a nadie", Pila.juntas("", "inicio", 2, false), false)

    // ---- cómo: la que se va se apaga antes de que la nueva se vea del todo, y las dos corren a la vez
    val pasos = (0..100).map { it / 100f }
    es("al empezar solo se ve la de antes", Pila.apaga(0f) to Pila.enciende(0f), 1f to 0f); es("al acabar solo la nueva", Pila.apaga(1f) to Pila.enciende(1f), 0f to 1f)
    mira("la de antes solo se apaga, y la nueva solo se enciende", pasos.zipWithNext().all { (a, b) -> Pila.apaga(b) <= Pila.apaga(a) && Pila.enciende(b) >= Pila.enciende(a) })
    mira("no se leen las dos a la vez: juntas nunca pasan de lo de una entera", pasos.all { Pila.apaga(it) + Pila.enciende(it) <= 1.02f }, pasos.maxOf { Pila.apaga(it) + Pila.enciende(it) })
    mira("ni se queda vacía: siempre se ve al menos un tercio de algo", pasos.all { maxOf(Pila.apaga(it), Pila.enciende(it)) >= .33f }, pasos.minOf { maxOf(Pila.apaga(it), Pila.enciende(it)) })
    mira("la nueva se lee ya a la mitad", Pila.enciende(.5f) > .8f, Pila.enciende(.5f)); mira("la de antes se ha ido antes de la mitad", Pila.apaga(.45f) == 0f, Pila.apaga(.45f))
    // (en 300 ms, a 60 por segundo, son 18 fotogramas)
    val fotos = (0..18).map { it / 18f }
    mira("sin destellos: entre un fotograma y el siguiente no cambia de golpe", fotos.zipWithNext().all { (a, b) -> Pila.apaga(a) - Pila.apaga(b) < .22f && Pila.enciende(b) - Pila.enciende(a) < .22f }, fotos.zipWithNext().maxOf { (a, b) -> maxOf(Pila.apaga(a) - Pila.apaga(b), Pila.enciende(b) - Pila.enciende(a)) })

    // ---- las ventanas al irse
    es("puesta, entera", Pila.queda(0f), 1f); es("al acabar, nada", Pila.queda(1f), 0f); mira("y solo se apaga", pasos.zipWithNext().all { (a, b) -> Pila.queda(b) <= Pila.queda(a) })
    mira("a la mitad del tiempo ya se ve bien lo de debajo", Pila.queda(.5f) in .15f..(.55f), Pila.queda(.5f))
    mira("las grandes tardan algo más que las pequeñas, y ninguna hace esperar", listOf("imp").all { Pila.tarda(it) in 120..200 } && listOf("cabina", "karaoke", "recap", "viz").all { Pila.tarda(it) in 200..280 }, Pila.tarda("imp"))
    es("el reproductor y las hojas se van con lo suyo", listOf("np", "mezcladj", "mas", "parati", "mezcla", "saber", "remix", "cola", "more", "addlist", "speed", "sleep", "miniviz", "edit", "lyedit", "news", "monton", "sumar").map { Pila.tarda(it) }, List(18) { 0 })
    mira("fuera de tiempo, en su sitio", abs(Pila.apaga(-1f) - 1f) < 1e-4 && Pila.apaga(9f) == 0f && Pila.enciende(-1f) == 0f && Pila.enciende(9f) == 1f && Pila.queda(9f) == 0f)

    println("$van pruebas, $fallos mal"); if (fallos > 0) kotlin.system.exitProcess(1)
}
