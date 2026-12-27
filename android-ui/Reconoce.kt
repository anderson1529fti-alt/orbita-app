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
    /** El número con el que se guarda lo de una canción que aquí no está, para que nunca sea el de otra. */
    fun suelta(id: String): String = if (id.startsWith("antes:")) id else "antes:$id"
}
