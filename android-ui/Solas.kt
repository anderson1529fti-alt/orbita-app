package __PACKAGE__

import kotlin.math.max

/** 9.0 beta 5 · Las listas que Nova hace sola con lo que escuchas, y que se ponen al día sin que hagas nada. */
internal object Solas {
    /** Una canción de tu música, con lo que hace falta para elegir ([energia]: null si aún no se ha analizado; [alta] y [ultima], cuándo llegó y cuándo sonó). */
    class Suya(val id: String, val veces: Int = 0, val saltos: Int = 0, val energia: Double? = null, val gusta: Boolean = false, val alta: Double = 0.0, val ultima: Double = 0.0)
    class Hecha(val clave: String, val nombre: String, val dice: String, val ids: List<String>)
    /** Cuántos días de escuchas se miran. */
    const val DIAS = 120
    private const val DIA = 86_400_000.0
    private const val POCAS = 5
    private const val MUCHAS = 30

    /** La noche del viernes o la del sábado, con su madrugada. */
    private fun finde(hora: Int, dia: Int): Boolean = if (hora >= 20) dia == 5 || dia == 6 else hora < 5 && (dia == 6 || dia == 0)

    /**
     * Las que se pueden hacer ya: de [oidas], lo que has escuchado, y [son], tu música. Delante va la que toca a esta [hora] de este [dia]
     * (0 = domingo), o la del coche si es ahí donde suena ([con]).
     */
    fun listas(oidas: List<Escucha>, son: List<Suya>, ahora: Long, hora: Int, dia: Int, con: String): List<Hecha> {
        val tuyas = son.mapTo(HashSet()) { it.id }; val oi = oidas.filter { !it.net && !it.skip && (it.pct >= .5 || it.sec >= 60) && it.id in tuyas && ahora - it.ts < DIAS * DIA }
        fun mas(vale: (Escucha) -> Boolean): List<String> {
            val n = HashMap<String, Int>(); val u = HashMap<String, Long>()
            for (e in oi) if (vale(e)) { n[e.id] = (n[e.id] ?: 0) + 1; u[e.id] = max(u[e.id] ?: 0L, e.ts) }
            return n.keys.sortedWith(compareByDescending<String> { n[it] }.thenByDescending { u[it] }.thenBy { it })
        }
        fun dias(t: Double) = (ahora - t) / DIA
        val nuevas = son.filter { it.alta > 0 && dias(it.alta) < 30 }
        val toca = if (con == Con.COCHE) "n-coche" else if (finde(hora, dia)) "n-finde" else if (hora in 6..11) "n-mananas" else if (hora >= 22 || hora < 5) "n-noches" else ""
        return listOf(
            Hecha("n-finde", "Tus noches de fin de semana", "Lo que pones los viernes y los sábados por la noche.", mas { finde(it.hour, it.dow) }),
            Hecha("n-mananas", "Tus mañanas", "Lo que más escuchas antes de mediodía.", mas { it.hour in 6..11 }),
            Hecha("n-noches", "Tus noches", "Lo que más escuchas cuando ya es tarde.", mas { it.hour >= 22 || it.hour < 5 }),
            Hecha("n-coche", "Para el coche", "Lo que más te acompaña en la carretera.", mas { it.con == Con.COCHE }),
            Hecha("n-nunca", "Las que nunca saltas", "Siempre las escuchas enteras.", son.filter { it.veces >= 3 && it.saltos <= 0 }.sortedWith(compareByDescending<Suya> { it.veces }.thenByDescending { it.ultima }).map { it.id }),
            Hecha("n-vuelve", "Hace tiempo que no suenan", "Las ponías mucho y llevan meses en silencio.", son.filter { it.veces >= 4 && it.saltos * 2 <= it.veces && it.ultima > 0 && dias(it.ultima) > 60 }.sortedByDescending { it.veces }.map { it.id }),
            // (si casi toda tu música acaba de llegar, eso no es una lista)
            Hecha("n-nuevas", "Recién llegadas", "Lo último que ha entrado en tu música.", if (nuevas.size * 2 > son.size) emptyList() else nuevas.sortedByDescending { it.alta }.map { it.id }),
            Hecha("n-energia", "Para entrenar", "Tus canciones con más energía.", son.filter { (it.energia ?: 0.0) >= .62 }.sortedByDescending { it.energia!! + (if (it.gusta) .2 else 0.0) }.map { it.id }),
            Hecha("n-calma", "Para bajar revoluciones", "Lo más tranquilo de tu música.", son.filter { (it.energia ?: 1.0) <= .38 }.sortedBy { it.energia!! }.map { it.id })
        ).filter { it.ids.size >= POCAS }.map { Hecha(it.clave, it.nombre, it.dice, it.ids.take(MUCHAS)) }.sortedByDescending { it.clave == toca }
    }
}
