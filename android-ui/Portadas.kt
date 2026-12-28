package __PACKAGE__

/**
 * 9.0 beta 5 · Qué portadas se quedan en la memoria del móvil. Antes eran las 250 últimas, pesaran lo que pesaran: con portadas grandes eran cientos de
 * megas, y a una app así Android la cierra en cuanto va justo, aunque esté sonando. Ahora caben [tope] bytes: al pasarse se sueltan las que hace más que
 * no se ven; nunca una que esté a la vista, ni la de lo que suena, ni la que acaba de llegar.
 *
 * Cada una se guarda al tamaño al que se pidió. Si luego hace falta más grande (de una cuadrícula al reproductor) se vuelve a pedir, y mientras llega se
 * sigue viendo la que hay. Cada pedido lleva su número: el que llega tarde (la foto cambió, o ya hay una mejor) no se guarda.
 *
 * Solo las cuentas, sin Android (pruebas/portadas/portadas.sh); las fotos, en `UiState.covers`. Todo desde el hilo de la pantalla.
 */
internal class Portadas(var tope: Long) {
    private class Pedido(val n: Int, val lado: Int)
    private class Una(val lado: Int, val bytes: Long)
    /** Las que hay, de la que hace más que no se ve a la última vista. */
    private val hay = LinkedHashMap<String, Una>(64, .75f, true)
    private val pedidas = HashMap<String, Pedido>()
    /** Cuántos sitios de la pantalla están enseñando cada una. */
    private val vistas = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var van = 0; private var suelo = 0; private val viejas = HashMap<String, Int>()
    /** Lo que ocupan todas, y cuántas son. */
    var bytes = 0L; private set
    val cuantas: Int get() = hay.size

    /** ¿Hay que traer [k] para verla a [lado] píxeles? El número del pedido, o 0 si ya está (o viene de camino) así de grande. */
    fun pide(k: String, lado: Int): Int {
        val q = pedidas[k]; if (q != null && lado <= q.lado * 1.15f) return 0
        van++; pedidas[k] = Pedido(van, lado); return van
    }

    /** Ha llegado la del pedido [n], hecha para [lado] ([ENTERA] si la foto no da para más), y ocupa [b]: las que hay que soltar, o null si esta sobra. */
    fun entra(k: String, n: Int, lado: Int, b: Long, fijas: Set<String> = emptySet()): List<String>? {
        if (n <= suelo || n <= (viejas[k] ?: 0)) return null
        val antes = hay[k]; if (antes != null) { if (antes.lado >= lado) return null; bytes -= antes.bytes }
        hay[k] = Una(lado, b); bytes += b
        if (lado > (pedidas[k]?.lado ?: 0)) pedidas[k] = Pedido(n, lado)
        return poda(tope) { it != k && it !in fijas }
    }

    /** El pedido [n] no ha podido ser: que se pueda volver a intentar. */
    fun falla(k: String, n: Int) { if (pedidas[k]?.n == n) { val h = hay[k]; if (h == null) pedidas.remove(k) else pedidas[k] = Pedido(n, h.lado) } }

    /** Ha cambiado la foto de [k]: la que hay y la que venga de camino ya no valen. */
    fun olvida(k: String) { hay.remove(k)?.let { bytes -= it.bytes }; pedidas.remove(k); viejas[k] = van }

    /** Un sitio de la pantalla empieza a enseñarla… */
    fun ve(k: String) { vistas[k] = (vistas[k] ?: 0) + 1; hay[k] }

    /** …y deja de enseñarla. */
    fun deja(k: String) { val v = vistas[k] ?: return; if (v > 1) vistas[k] = v - 1 else { vistas.remove(k); hay[k] } }

    /** ¿Está en la pantalla? (Esto, desde cualquier hilo). */
    fun seVe(k: String): Boolean = vistas.containsKey(k)

    /** Android va justo de memoria, o la app ya no se ve: las que hay que soltar, que son todas menos las que están a la vista y las [fijas]. */
    fun suelta(fijas: Set<String> = emptySet()): List<String> = poda(0) { it !in fijas }

    /** De cero (otra biblioteca): lo que venga de camino tampoco vale. */
    fun vacia() { hay.clear(); pedidas.clear(); viejas.clear(); bytes = 0; suelo = van }

    private fun poda(hasta: Long, puede: (String) -> Boolean): List<String> {
        if (bytes <= hasta) return emptyList()
        val l = ArrayList<String>(); var b = bytes
        for ((k, u) in hay) { if (b <= hasta) break; if (!seVe(k) && puede(k)) { l.add(k); b -= u.bytes } }
        for (k in l) { hay.remove(k); pedidas.remove(k) }
        bytes = b; return l
    }

    companion object { /** La foto entera: no hay más grande que buscar. */ const val ENTERA = Int.MAX_VALUE }
}

/**
 * 9.0 · Los colores de las portadas que se han mirado (las [tope] últimas). Se buscan aparte: [pide] da el número del pedido, o 0 si ya se saben o vienen de
 * camino; null al llegar es que no tiene (es gris, o aún no hay portada). Si la foto llega más tarde que la canción, o cambia ([olvida]), se buscan otra vez y lo
 * que viniera de la de antes ya no vale. Desde cualquier hilo: Nova los mira desde el suyo.
 */
internal class Paletas<T : Any>(private val tope: Int = 60) {
    private val hay = LinkedHashMap<String, T?>(64, .75f, true); private val pedidas = HashMap<String, Int>(); private var van = 0
    @Synchronized fun de(k: String): T? = hay[k]
    @Synchronized fun sabe(k: String): Boolean = hay.containsKey(k)
    @Synchronized fun buscando(k: String): Boolean = pedidas.containsKey(k) && !hay.containsKey(k)
    @Synchronized fun pide(k: String): Int = if (pedidas.containsKey(k)) 0 else { pedidas[k] = ++van; van }
    @Synchronized fun llega(k: String, n: Int, v: T?): Boolean {
        if (pedidas[k] != n) return false
        hay[k] = v; while (hay.size > tope) { val x = hay.keys.first(); hay.remove(x); pedidas.remove(x) }; return true
    }
    @Synchronized fun olvida(k: String) { hay.remove(k); pedidas.remove(k) }
}
