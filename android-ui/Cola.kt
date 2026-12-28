package __PACKAGE__

import kotlin.math.max
import kotlin.math.min

/** 9.0 beta 5 · La cola, en cuentas (sin Android: la prueba pruebas/cola en el ordenador). En todas, [q] es la cola entera e [i], el puesto de la que suena: solo se toca lo que viene. */
internal object Cola {
    /** La que va en [a] pasa a [b]; nunca delante de la que suena. */
    fun mueve(q: List<String>, i: Int, a: Int, b: Int): List<String> {
        if (a <= i || a !in q.indices) return q
        val c = b.coerceIn(i + 1, q.size - 1); return if (c == a) q else q.toMutableList().also { it.add(c, it.removeAt(a)) }
    }
    fun quita(q: List<String>, i: Int, k: Int): List<String> = if (k <= i || k !in q.indices) q else q.filterIndexed { j, _ -> j != k }
    fun vacia(q: List<String>, i: Int): List<String> = q.take(i + 1)

    /** 9.0 · De una lista, las que siguen estando ([hay]) y el puesto de la elegida; si es una de las que faltan, el de la que venía detrás (o el de la última que queda; -1 si no queda ninguna). */
    fun valen(q: List<String>, i: Int, hay: (String) -> Boolean): Pair<List<String>, Int> { val l = q.filter(hay); return l to min(q.take(max(0, i)).count(hay), l.size - 1) }
    /** 9.0 · La cola sin las de [fuera] (las has borrado, o ya no están en el móvil) y el puesto de la que suena, o el de la que venía detrás. */
    fun sin(q: List<String>, i: Int, fuera: Set<String>): Pair<List<String>, Int> = valen(q, i) { it !in fuera }
    /** 9.0 · El puesto de la canción [id] yendo desde [i] hacia delante ([hacia] 1) o hacia atrás (-1), dando la vuelta: la misma puede estar varias veces en la cola. -1: no está. */
    fun cual(q: List<String>, i: Int, hacia: Int, id: String): Int { for (k in 1..q.size) { val j = Math.floorMod(i + hacia * k, q.size); if (q[j] == id) return j }; return -1 }
    /** Las que no se pueden abrir, seguidas, antes de dejarlo. */
    private const val SEGUIDAS = 12
    /** 9.0 · Una que no se puede abrir: a cuál se pasa ([fallos]: cuántas seguidas van, con esta), o -1 si es mejor parar. No insiste con la misma ni da vueltas sin fin a una lista que no se abre. */
    fun trasFallo(n: Int, i: Int, repite: String, fallos: Int): Int = if (fallos >= min(n, SEGUIDAS)) -1 else if (i + 1 < n) i + 1 else if (repite == "all") 0 else -1

    /** El puesto de la que sonará cuando acabe esta (de [n] que hay), o -1 si ahí se acaba. */
    fun despues(n: Int, i: Int, repite: String): Int = if (n == 0) -1 else if (repite == "one") i else if (i + 1 < n) i + 1 else if (repite == "all") 0 else -1

    /** Una clave para cada una: la misma puede estar dos veces. Se numeran desde el final, para que las que quedan no cambien de clave al avanzar. */
    fun claves(l: List<String>): List<String> {
        val n = HashMap<String, Int>(); val r = ArrayList<String>(l.size)
        for (k in l.indices.reversed()) { val x = l[k]; val v = (n[x] ?: 0) + 1; n[x] = v; r.add(if (v == 1) x else "$x~$v") }
        r.reverse(); return r
    }
    private val OTRA = Regex("~\\d+$")
    /** La canción de una clave. */
    fun id(clave: String): String = clave.replace(OTRA, "")

    /** Qué pasa después de la última. */
    fun fin(repite: String, sinParar: Boolean): String = when {
        repite == "one" -> "Se repite la que suena"
        sinParar -> "Y seguirá sin parar"
        repite == "all" -> "Al acabar, empieza otra vez"
        else -> "Aquí se acaba la música"
    }

    /** Al soltar la que se llevaba ([q]) con las demás en este [orden]: de qué puesto a cuál va entre las que hay [ahora] (mientras tanto ha podido empezar una o llegar otra). Sin cambio, null. */
    fun destino(orden: List<String>, ahora: List<String>, q: String): Pair<Int, Int>? {
        val hay = ahora.toHashSet(); val a = ahora.indexOf(q); val b = orden.filter { it in hay }.indexOf(q); return if (a < 0 || b < 0 || a == b) null else a to b
    }
    /** «1,25×». */
    fun veces(v: Float): String { val c = Math.round(v * 100); val d = c % 100; return "${c / 100}" + (if (d == 0) "" else "," + "$d".padStart(2, '0').trimEnd('0')) + "×" }

    /** Los botones de debajo de los mandos, según lo que suene ([clase]: vacía, «radio», «yt» o «preview»; [canta]: se puede cantar). */
    fun losetas(clase: String, red: Boolean, canta: Boolean): List<String> = when {
        clase == "radio" -> listOf("visual", "dormir")
        clase == "yt" -> listOf("fuera", "dormir")
        red -> listOf("apunta", "dormir")
        canta -> listOf("letra", "karaoke", "parecidas", "dormir")
        else -> listOf("letra", "parecidas", "dormir")
    }

    /** Los botones de arriba del menú de una canción ([suena]: es la que suena ahora). */
    fun menu(suena: Boolean, red: Boolean, clase: String, prueba: Boolean): List<String> = when {
        clase == "yt" -> listOf("comparte")
        clase == "radio" -> listOf("comparte", "visual")
        red -> listOf("comparte", "visual", "apunta")
        suena -> if (prueba) listOf("lista", "visual") else listOf("lista", "comparte", "clip", "visual")
        else -> if (prueba) listOf("despues", "cola", "lista") else listOf("despues", "cola", "lista", "comparte")
    }
}

/** Cómo se reparte el alto del reproductor: cada cosa mide lo suyo y la portada se queda con lo que sobra, para que quepa todo sin deslizar. */
internal object Encaje {
    /** [arte]: lo que mide la portada de alto; [hueco]: lo que hay entre cada dos cosas; [aire]: lo que aún sobra, encima de la portada y otro tanto antes de lo último. */
    class Sitio(val arte: Int, val hueco: Int, val aire: Int)
    /** [ve]: el alto que se ve; [fijo]: lo que miden juntas las demás cosas; [n]: los huecos que hay, de [base] a [tope] cada uno; la portada, de [minimo] a [maximo]. */
    fun reparte(ve: Int, fijo: Int, n: Int, base: Int, tope: Int, minimo: Int, maximo: Int): Sitio {
        val libre = ve - fijo - n * base; val arte = libre.coerceIn(minimo, max(minimo, maximo)); val sobra = max(0, libre - arte)
        val mas = if (n > 0) min(sobra / n, tope - base) else 0; return Sitio(arte, base + mas, (sobra - mas * n) / 2)
    }
}
