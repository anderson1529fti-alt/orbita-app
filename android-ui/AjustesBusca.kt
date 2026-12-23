package __PACKAGE__

import java.text.Normalizer

/**
 * 9.0 · El buscador de los Ajustes: se escribe lo que se quiere cambiar («volumen», «letra grande», «voz más lenta») y sale
 * dónde está; al tocarlo se abre su apartado justo ahí. Aquí solo se busca (se prueba en el ordenador: pruebas/ajustes);
 * lo que hay en cada apartado lo dice [AjustesMapa].
 */
internal object AjustesBusca {
    /** Un mando: su [ancla] en la pantalla, cómo se llama (vacío: solo sus opciones), otras palabras con las que se busca, y sus opciones. */
    class Mando(val ancla: String, val nombre: String, val pal: String = "", val opciones: () -> List<String> = { emptyList() })
    class Pan(val id: String, val nombre: String, val pal: String, val mandos: List<Mando>)
    class Seccion(val id: String, val nombre: String, val pal: String, val panes: List<Pan>)
    /** Algo que se encuentra: en qué apartado, recuadro y mando está. [peso]: 0 el apartado, 1 el recuadro, 2 lo de dentro. */
    class Sitio(val sec: String, val pan: String, val ancla: String, val nombre: String, val donde: String, val pal: String, val peso: Int) {
        internal val n = norma(nombre); internal val p = norma(pal); internal val d = norma(donde)
        /** Su nombre sin lo de delante que no dice nada: «su voz» = voz. */
        internal val corto = n.split(' ').dropWhile { it in SOBRAN }.joinToString(" ")
    }

    private val TILDE = Regex("\\p{M}+")
    private val RARO = Regex("[^\\p{L}\\p{N}]+")
    /** Las palabras que no ayudan a buscar («la velocidad de su voz» = velocidad, voz). */
    private val SOBRAN = "a al con de del el en la las lo los mas me mi mis muy para por que se su sus tan tanto tu tus un una y no quiero quitar cambiar poner activar desactivar apagar encender".split(' ').toSet()
    private val SE_SUAVE = Regex("c(?=[ei])"); private val JOTA = Regex("g(?=[ei])")

    /** En minúsculas, sin tildes y sin signos. */
    fun norma(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(TILDE, "").replace(RARO, " ").trim()
    /** Como suena: «bolumen» y «volumen», «ecualisador» y «ecualizador» son lo mismo. */
    private fun oido(s: String): String = s.replace("h", "").replace("ll", "y").replace("qu", "k").replace(SE_SUAVE, "s").replace(JOTA, "j").replace('z', 's').replace('v', 'b').replace('c', 'k')

    /** La palabra sin su final, para que den igual el género, el plural y el verbo: «lenta» y «lentos» = lent; «hable» y «hablar» = habl. */
    private val FINALES = listOf("ar", "er", "ir", "as", "es", "os", "a", "e", "o", "s")
    private fun raiz(x: String): String = FINALES.firstOrNull { x.endsWith(it) && x.length - it.length >= 4 }?.let { x.dropLast(it.length) } ?: x

    /** Todo lo que se puede encontrar, en el orden en que está en la pantalla. */
    fun sitios(mapa: List<Seccion>): List<Sitio> {
        val l = ArrayList<Sitio>(); val ya = HashSet<String>()
        for (s in mapa) {
            l.add(Sitio(s.id, "", "", s.nombre, "Ajustes", s.pal, 0))
            for (p in s.panes) {
                if (ya.add(p.id + "|" + p.nombre)) l.add(Sitio(s.id, p.id, "", p.nombre, s.nombre, p.pal, 1))
                for (m in p.mandos) {
                    val donde = "${s.nombre}, ${p.nombre}"
                    if (m.nombre.isNotBlank() && ya.add(p.id + "|" + m.nombre)) l.add(Sitio(s.id, p.id, m.ancla, m.nombre, donde, m.pal, 2))
                    for (o in m.opciones()) if (o.isNotBlank() && ya.add(p.id + "|" + o)) l.add(Sitio(s.id, p.id, m.ancla, o, donde, "${m.nombre} ${m.pal}", 2))
                }
            }
        }
        return l
    }

    /** Lo que mejor encaja con [q0], lo primero lo que se llama igual; detrás, si queda sitio, lo que se le parece; y si no hay nada, lo que suena igual. */
    fun busca(q0: String, sitios: List<Sitio>, max: Int = 8): List<Sitio> {
        val q = norma(q0); if (q.length < 2) return emptyList()
        val pals = q.split(' ').let { l -> l.filter { it !in SOBRAN }.ifEmpty { l } }
        val clavado = ordena(q, pals, sitios, max) { it }; if (clavado.size >= max) return clavado
        val raices = pals.map(::raiz); val casi = if (raices == pals) emptyList() else ordena(raices.joinToString(" "), raices, sitios, max) { it }.filter { it !in clavado }
        return (clavado + casi).take(max).ifEmpty { ordena(oido(q), pals.map(::oido), sitios, max, ::oido) }
    }

    private fun ordena(q: String, pals: List<String>, sitios: List<Sitio>, max: Int, como: (String) -> String): List<Sitio> {
        return sitios.map { it to puntos(q, pals, it, como) }.filter { it.second < NADA }.sortedBy { it.second }.take(max).map { it.first }
    }

    private const val NADA = 9f
    /** 0 se llama igual (y antes, si además se busca por esa palabra), 1 empieza así, 2 una de sus palabras, 3 lo lleva dentro, 4 se busca también así, 5 todas las palabras están en su nombre o en su sitio. */
    private fun puntos(q: String, pals: List<String>, s: Sitio, como: (String) -> String): Float {
        val n = como(s.n); val p = como(s.p); val peso = s.peso * .1f
        fun empieza(t: String, x: String) = t.startsWith(x) || t.contains(" $x")
        if (n == q) return if (empieza(p, q)) peso - .05f else peso
        if (como(s.corto) == q) return .5f + peso
        if (n.startsWith(q)) return 1f + peso
        if (n.contains(" $q")) return 2f + peso
        if (n.contains(q)) return 3f + peso
        if (empieza(p, q)) return 4f + peso
        val d = como(s.d); var suyas = 0
        for (x in pals) if (empieza(n, x)) suyas++ else if (!empieza(p, x) && !empieza(d, x)) return NADA
        return 5f + peso - .5f * suyas / pals.size
    }
}
