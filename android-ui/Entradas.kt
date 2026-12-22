package __PACKAGE__

/**
 * 9.0 · Las ocho animaciones con las que se abre Órbita. Cada vez sale una distinta: al azar, sin repetir ninguna hasta que
 * han salido todas ([Baraja]); o siempre la misma, si se elige una en Ajustes › Aspecto; o ninguna.
 */
internal object Entradas {
    val TODAS = listOf("gota" to "Gota", "luz" to "Luz", "funda" to "Funda", "letras" to "Letras", "planeta" to "Planeta", "onda" to "Onda", "barras" to "Barras", "amanecer" to "Amanecer")
    val OPCIONES = listOf("azar" to "Al azar") + TODAS + listOf("no" to "Ninguna")
    /** Lo elegido: «azar», una de ellas o «no». */
    fun elegida(): String = if (Prefs.bool("introOff", false)) "no" else Prefs.str("entrada", "azar").let { v -> if (TODAS.any { it.first == v }) v else "azar" }
    fun elige(v: String) { if (OPCIONES.none { it.first == v }) return; Prefs.set("introOff", v == "no"); if (v != "no") Prefs.set("entrada", v); Ver.bump() }
}
