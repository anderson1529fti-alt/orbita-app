package __PACKAGE__

/**
 * Fase 4, parte 2 · «Órbita se ha actualizado»: lo nuevo de la versión que se acaba de instalar, una vez (lo que la web
 * enseñaba con «showNews»). Lo de cada versión, con lo que va en negrita entre asteriscos dobles.
 */
object Novedades {
    val NEWS = mapOf(
        "6.0" to listOf(
            "**Órbita 6.0, la primera versión final desde la 3.9.** Por dentro ya es una app de Android de principio a fin. Se ve y se toca como siempre, y tus canciones, listas, grabaciones, letras, ajustes y escuchas pasan solas: no hay que hacer nada.",
            "**Visualizadores nuevos**, hechos con la gráfica del móvil, y en el reproductor **la letra tipo karaoke y el videoclip**.",
            "**Todas mis canciones**, **mezclas armónicas** (Nova une las que pegan de tono, como un DJ) y **Descubre**: canciones nuevas para ti, con muestras de 30 segundos.",
            "**Nova te escucha sin salir de Órbita**, entiende mejor lo que le dices con tus palabras y puede hablar con **voz propia**.",
            "**La música sigue aunque cierres Órbita** desde las apps recientes, y el «play» de los auriculares la retoma donde se quedó."
        ),
        "5.4" to listOf(
            "**Órbita ya es una app de Android de principio a fin**: tus datos, el reproductor, «Buscar», «Tu voz», la letra, el visualizador, «Tu año», el despertador y todo lo que Nova decide y recuerda los hace Android. La parte web se ha ido.",
            "Se ve y se toca igual que siempre.",
            "Tus canciones, listas, grabaciones, letras, ajustes y escuchas siguen ahí: no hay que hacer nada.",
            "YouTube se sigue viendo con su reproductor oficial (es lo único que va en una página dentro de la app, como pide YouTube)."
        )
    )
    var ver = ""; private set
    var items: List<String> = emptyList(); private set
    /** Al abrir: si esta versión trae novedades y aún no se han visto. */
    fun show() {
        val v = Ajustes.version(); val mm = v.split('.').take(2).joinToString(".")
        val list = NEWS[mm] ?: return
        if (Prefs.str("newsSeen", "") == mm) return
        Prefs.set("newsSeen", mm)
        ver = "Versión $v instalada"; items = list
        Ventanas.open("news")
    }
}
