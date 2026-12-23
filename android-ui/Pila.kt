package __PACKAGE__

import kotlin.math.pow

/** Una pantalla o una ventana puesta: [n] distingue dos veces que se abre la misma; [va]: ya se ha dejado o cerrado, y se está yendo. */
internal data class Puesta(val id: String, val n: Int, val va: Boolean = false)

/** Hacia dónde se va: [x], a una pestaña de la derecha (1) o de la izquierda (−1); [y], hacia dentro (1: Ajustes, la conversación…) o de vuelta (−1). */
internal data class Rumbo(val x: Float, val y: Float)

/**
 * 9.0 · Lo que se va, se va con su animación, igual que llegó (sin nada de Android, con su prueba en pruebas/muda): qué ventanas y
 * qué pantallas se ven todavía aunque ya no cuenten como abiertas, hacia qué lado se apartan y cuánto se ven en cada momento.
 * Las listas van de la de abajo a la de arriba. Quien lo dibuja: [NatWindows], [OrbitaScreens] y, las filas quitadas, [Filas].
 */
internal object Pila {
    /** Las que tapan toda la pantalla, con su fondo sin transparencia. */
    val GRANDES = setOf("karaoke", "cabina", "recap", "viz", "onb", "alarm")
    /** Las hojas que suben desde abajo: se van como vinieron, con lo suyo (y el reproductor, a la barra). */
    val HOJAS = setOf("mezcladj", "mas", "parati", "mezcla")

    // ---- las ventanas
    /** Se abre [id], encima de todas. Si ya estaba, se queda como estaba y donde estaba; si se estaba yendo, llega una nueva. */
    fun abre(p: List<Puesta>, id: String, n: Int): List<Puesta> = if (p.any { it.id == id && !it.va }) p else p.filter { it.id != id } + Puesta(id, n)
    /** Se cierra [id]: con [anda], se queda en su sitio mientras se va; si no, fuera ya. */
    fun cierra(p: List<Puesta>, id: String, anda: Boolean): List<Puesta> = if (anda) p.map { if (it.id == id && !it.va) it.copy(va = true) else it } else p.filter { it.id != id || it.va }
    /** La que se iba ya no se ve. */
    fun fuera(p: List<Puesta>, n: Int): List<Puesta> = p.filter { it.n != n }
    fun abiertas(p: List<Puesta>): List<String> = p.filter { !it.va }.map { it.id }
    /** Lo que tarda en irse, en ms (0: tiene su propia manera de irse). */
    fun tarda(id: String): Int = if (id == "np" || id in HOJAS) 0 else if (id in GRANDES) 240 else 170
    /** Cuánto se ve la que se va, cuando ha pasado [t] (de 0 a 1) de su tiempo: empieza a irse en cuanto se toca. */
    fun queda(t: Float): Float = (1f - t.coerceIn(0f, 1f)).pow(1.4f)

    // ---- las pantallas
    /** Se pasa a [id]: con [anda], la que estaba se queda debajo mientras se va (solo ella: con prisa, la anterior ya sobra). */
    fun pasa(p: List<Puesta>, id: String, n: Int, anda: Boolean): List<Puesta> {
        val hoy = p.lastOrNull { !it.va }; if (hoy?.id == id) return p
        return if (anda && hoy != null) listOf(hoy.copy(va = true), Puesta(id, n)) else listOf(Puesta(id, n))
    }
    fun quedan(p: List<Puesta>): List<Puesta> = p.filter { !it.va }
    fun rumbo(pestanas: List<String>, de: String, a: String): Rumbo {
        val i = pestanas.indexOf(de); val j = pestanas.indexOf(a)
        return if (a == "karaoke" || j < 0 || de.isEmpty()) Rumbo(0f, 1f) else if (i < 0) Rumbo(0f, -1f) else Rumbo(if (j > i) 1f else -1f, 0f)
    }
    /** Si las dos se ven un momento a la vez: sin animaciones, abriéndose Órbita o con el Karaoke (que ocupa la pantalla entera), no. */
    fun juntas(de: String, a: String, nivel: Int, abriendo: Boolean): Boolean = nivel > 0 && !abriendo && de.isNotEmpty() && de != a && de != "karaoke" && a != "karaoke"
    /** Cuánto se ve la que se va y cuánto la que llega: nunca se leen las dos a la vez, ni se queda vacía. */
    fun apaga(t: Float): Float { val x = (t / .42f).coerceIn(0f, 1f); return 1f - x * x * (3f - 2f * x) }
    fun enciende(t: Float): Float { val x = 1f - ((t - .16f) / .52f).coerceIn(0f, 1f); return 1f - x * x }

    // ---- las filas de una lista
    /**
     * La lista pasa a ser [ids] (sin repetir): las que siguen son las mismas, las nuevas llevan un número nuevo y las quitadas se quedan
     * yéndose donde estaban (detrás de la que tenían delante) hasta que se avisa de que han acabado ([fuera]).
     */
    fun mezcla(antes: List<Puesta>, ids: List<String>, nuevo: () -> Int): List<Puesta> {
        val eran = antes.filter { !it.va }.associateBy { it.id }; val son = ids.toHashSet()
        val l = ArrayList(ids.map { eran[it] ?: Puesta(it, nuevo()) }); var delante = -1
        for (a in antes) {
            if (a.va || a.id !in son) l.add(l.indexOfFirst { it.n == delante } + 1, if (a.va) a else a.copy(va = true))
            delante = a.n
        }
        return l
    }
    /** ¿Han cambiado de orden las que siguen? */
    fun cruza(antes: List<Puesta>, ahora: List<Puesta>): Boolean {
        val a = antes.filter { !it.va }.map { it.n }; val b = ahora.filter { !it.va }.map { it.n }
        return a.filter { it in b } != b.filter { it in a }
    }
}
