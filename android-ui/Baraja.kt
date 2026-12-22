package __PACKAGE__

import kotlin.random.Random

/**
 * 9.0 · Al azar, pero como una baraja: salen todas antes de repetir ninguna, y nunca la misma dos veces seguidas (la
 * animación con la que se abre Órbita). Lo que queda por salir se guarda en un texto («luz,onda,barras»).
 */
internal object Baraja {
    class Saca(val sale: String, val bolsa: String)
    fun saca(bolsa: String, ultima: String, todas: List<String>, azar: Random): Saca {
        if (todas.isEmpty()) return Saca("", "")
        val quedan = bolsa.split(',').filter { it in todas }.distinct().toMutableList()
        if (quedan.isEmpty()) {
            quedan.addAll(todas.shuffled(azar))
            if (quedan.size > 1 && quedan[0] == ultima) { val k = 1 + azar.nextInt(quedan.size - 1); quedan[0] = quedan[k]; quedan[k] = ultima }
        }
        return Saca(quedan[0], quedan.drop(1).joinToString(","))
    }
}
