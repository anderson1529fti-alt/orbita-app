package __PACKAGE__

import kotlin.math.abs

/*
 * 9.0 beta 3 · Reconocer tus canciones cuando su número ha cambiado: en otro móvil, con una copia de seguridad, o porque las has pasado a otra
 * carpeta. En Android una canción es un número, y el mismo número es otra canción en otro móvil: se mira cómo se llama, de quién es y lo que
 * dura. Así lo que has escuchado durante años vuelve con cada una. Sin nada de Android: pruebas/memoria.
 */
object Reconoce {
    /** Lo que se mira de una canción: su número, cómo se llama, de quién es, lo que dura (0: no se sabe), el archivo que importaste ("" en las del móvil) y si le has cambiado el nombre. */
    class Ficha(val id: String, val titulo: String, val artista: String, val dura: Double = 0.0, val src: String = "", val cambiada: Boolean = false)

    /** Cuál de las de [aqui] es cada una de las de la [copia]. Las que no están, no salen. */
    fun casa(copia: List<Ficha>, aqui: List<Ficha>, norma: (String) -> String): Map<String, String> {
        val porId = aqui.associateBy { it.id }; val porSrc = aqui.filter { it.src.isNotEmpty() }.associateBy { it.src }
        val porNombre = HashMap<String, ArrayList<Ficha>>(); for (f in aqui) nombre(f, norma)?.let { k -> porNombre.getOrPut(k) { ArrayList() }.add(f) }
        val out = LinkedHashMap<String, String>()
        for (c in copia) {
            val k = nombre(c, norma); val i = porId[c.id]
            val t = i?.takeIf { (c.src.isNotEmpty() && it.src == c.src) || (k != null && nombre(it, norma) == k) }
                ?: (if (c.src.isEmpty()) null else porSrc[c.src])
                ?: porNombre[k]?.filter { c.dura == 0.0 || it.dura == 0.0 || abs(it.dura - c.dura) < 4 }?.minByOrNull { abs(it.dura - c.dura) }
                ?: i?.takeIf { (c.cambiada || it.cambiada) && c.dura > 0 && it.dura > 0 && abs(it.dura - c.dura) < 1 } ?: continue
            out[c.id] = t.id
        }
        return out
    }
    /**
     * 9.0 · El mismo número, ¿es ya otra canción? Pasa en otro móvil con todo lo de este, o si Android hace su lista de nuevo. Los datos de un archivo se
     * pueden cambiar con otra app, y una canción se puede volver a bajar: si se llama igual, si dura exactamente lo mismo o si se le parece, es la misma.
     */
    fun otra(antes: Ficha, ahora: Ficha, norma: (String) -> String): Boolean {
        if (antes.dura <= 0 || ahora.dura <= 0) return false
        val k = nombre(antes, norma); if (k != null && k == nombre(ahora, norma)) return false
        val dif = abs(antes.dura - ahora.dura); if (antes.cambiada) return dif >= 2
        fun palabras(f: Ficha) = norma(Acentos.lee(f.titulo)).split(' ').filterTo(HashSet()) { it.length > 2 }
        return dif >= (if (palabras(antes).any { it in palabras(ahora) }) 10.0 else .05)
    }
    /** Lo que ha pasado con las canciones del móvil desde la última vez que se miró ([compara]). */
    class Cambio(
        /** Los números en los que hay una que no estaba (en ellos). */ val nuevas: Set<String>,
        /** De las que había, los números que ya no son los suyos: no están, o ahora son de otra. */ val idas: Set<String>,
        /** De las que se han ido, ahora o antes, las que están: con qué número y con cuál ahora (al volver, muchas veces es el mismo). */ val son: Map<String, String>,
        /** Las que faltan y el número que tenían ya es de otra: con cuál se apuntan hasta que vuelvan. */ val aparte: Map<String, String>) {
        /** Los números que hay que cambiar en todo lo guardado. */
        val n: Map<String, String> = LinkedHashMap<String, String>().also { m -> for ((a, b) in son + aparte) if (a != b) m[a] = b }
    }
    /**
     * 9.0 · El mismo número y dura lo mismo, pero no es la misma: su archivo (lo que ocupa y lo que dura, [Ficha.src]) o su nombre están ahora en otro número en
     * el que no estaban. Sin eso, dos canciones que duran igual se cambiaban lo suyo al cambiar todos los números.
     */
    private fun mudadas(tenia: List<Ficha>, hay: List<Ficha>, norma: (String) -> String): (Ficha, Ficha) -> Boolean {
        val antes = tenia.associateBy { it.id }; val archivo by lazy { hay.filter { it.src.isNotEmpty() }.groupBy { it.src } }; val nombres by lazy { hay.groupBy { nombre(it, norma) } }
        return fun(t: Ficha, ahora: Ficha): Boolean {
            val k = nombre(t, norma); if (t.src.isNotEmpty() && t.src == ahora.src || k != null && k == nombre(ahora, norma)) return false
            fun llego(f: Ficha, igual: (Ficha) -> Boolean) = f.id != t.id && antes[f.id]?.let(igual) != true
            if (t.src.isNotEmpty() && archivo[t.src].orEmpty().any { llego(it) { a -> a.src == t.src } }) return true
            return !t.cambiada && k != null && nombres[k].orEmpty().any { abs(it.dura - t.dura) < 4 && llego(it) { a -> nombre(a, norma) == k } }
        }
    }
    /** Las que se tenían ([tenia]), las que hay ahora en el móvil ([hay]) y las que ya faltaban ([faltaban]). [clave] da un número que no es de nadie. */
    fun compara(tenia: List<Ficha>, hay: List<Ficha>, faltaban: List<Ficha>, norma: (String) -> String, clave: () -> String): Cambio {
        val por = hay.associateBy { it.id }; val muda = mudadas(tenia, hay, norma)
        val idas = tenia.filter { t -> por[t.id].let { it == null || otra(t, it, norma) || muda(t, it) } }; val ids = idas.mapTo(LinkedHashSet()) { it.id }
        val siguen = tenia.mapNotNullTo(HashSet()) { t -> t.id.takeIf { it !in ids } }; val nuevas = hay.filter { it.id !in siguen }; val son = LinkedHashMap<String, String>(); val aparte = LinkedHashMap<String, String>()
        val sueltas = idas + faltaban.filter { it.id !in siguen && it.id !in ids }; if (nuevas.isNotEmpty()) son.putAll(casa(sueltas, nuevas, norma))
        for (s in sueltas) if (s.id !in son && s.id in por) aparte[s.id] = clave()
        return Cambio(nuevas.mapTo(LinkedHashSet()) { it.id }, ids, son, aparte)
    }

    /** De unas canciones que ya no están ([sueltas]: solo se sabe su nombre), las que han vuelto con otro número. */
    fun vuelven(sueltas: List<Ficha>, aqui: List<Ficha>, norma: (String) -> String): Map<String, String> {
        val por = HashMap<String, String>(); for (f in aqui) nombre(f, norma)?.let { por.getOrPut(it) { f.id } }
        val out = LinkedHashMap<String, String>(); for (s in sueltas) nombre(s, norma)?.let { por[it] }?.let { out[s.id] = it }; return out
    }
    private fun nombre(f: Ficha, norma: (String) -> String): String? = norma(Acentos.lee(f.titulo)).let { t -> if (t.isEmpty()) null else t + "|" + norma(Acentos.lee(f.artista)) }

    /** Suma a lo que ya se sabía ([alias]: el número de antes y el de ahora) lo [nuevo]: lo que apuntaba a una que ha vuelto a cambiar, va a la de ahora. */
    fun suma(alias: Map<String, String>, nuevo: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>(); for ((k, v) in alias) out[k] = nuevo[v] ?: v
        out.putAll(nuevo); out.entries.removeAll { it.key == it.value }; return out
    }
    /** El de una canción del móvil, o el que se le da mientras falta (el de una suelta, no: de esas solo se sabe el nombre). */
    private val NUMERO = Regex("(?<!antes:)dev:\\d+|falta:\\w+")
    /** 9.0 · Algo guardado (una lista, un proyecto, tus notas del karaoke…) con los números de ahora ([n]: el de antes y el de ahora). */
    fun cambia(texto: String, n: Map<String, String>): String = if (n.isEmpty()) texto else NUMERO.replace(texto) { n[it.value] ?: it.value }
    /** Si [cambia] entiende ese número. */
    fun numero(id: String): Boolean = NUMERO.matches(id)
    /** Las canciones de una lista con los números de ahora; si la de ahora ya estaba en ella, una sola vez. */
    fun lista(ids: List<String>, n: Map<String, String>): List<String> { if (ids.none { it in n }) return ids; val nuevos = ids.mapNotNullTo(HashSet()) { n[it] }; val van = HashSet<String>(); return ids.map { n[it] ?: it }.filter { it !in nuevos || van.add(it) } }

    /** El número con el que se guarda lo de una canción que aquí no está, para que nunca sea el de otra. */
    fun suelta(id: String): String = if (id.startsWith("antes:")) id else "antes:$id"
}
