package __PACKAGE__

/** 9.0 · El tiempo y la hora, como se dicen en voz alta: lo que contesta Nova («una hora y media», «las ocho menos cuarto»). Sin nada de Android (pruebas/ordenes). */
internal object EnPalabras {
    private val N = ("doce uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte " +
        "veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve").split(' ')
    private fun numero(n: Int): String = if (n < 30) N[n] else listOf("treinta", "cuarenta", "cincuenta")[n / 10 - 3] + if (n % 10 == 0) "" else " y " + N[n % 10]
    private fun cuantos(n: Int, uno: String, varios: String) = if (n == 1) uno else "$n $varios"

    /** Unos minutos: «media hora», «una hora y cuarto», «2 horas y 20 minutos». */
    fun rato(min: Int): String {
        val h = min / 60; val m = min % 60; val mm = cuantos(m, "un minuto", "minutos")
        if (h == 0) return if (m == 30) "media hora" else mm
        return cuantos(h, "una hora", "horas") + when (m) { 0 -> ""; 15 -> " y cuarto"; 30 -> " y media"; else -> " y $mm" }
    }
    /** Lo que dura una canción, o lo que le queda: «3 minutos y 20 segundos». */
    fun dura(seg: Int): String {
        if (seg <= 0) return "nada"; if (seg >= 3600) return rato((seg + 30) / 60)
        val m = seg / 60; val s = seg % 60; val ss = cuantos(s, "un segundo", "segundos"); if (m == 0) return ss
        return cuantos(m, "un minuto", "minutos") + when (s) { 0 -> ""; 30 -> " y medio"; else -> " y $ss" }
    }
    /** Una hora, en minutos desde la medianoche: «las diez y cuarto», «la una menos cinco». [parte]: «… de la noche». */
    fun hora(min: Int, parte: Boolean = false): String {
        val h = min / 60 % 24; val m = min % 60; val menos = m >= 35 && m % 5 == 0; val k = (if (menos) h + 1 else h) % 12
        val y = if (m == 0) "" else if (m == 15) " y cuarto" else if (m == 30) " y media" else if (m == 45) " menos cuarto" else if (menos) " menos " + numero(60 - m) else " y " + numero(m)
        return (if (k == 1) "la una" else "las " + N[k]) + y + if (!parte) "" else when (h) { 0, in 21..23 -> " de la noche"; in 1..5 -> " de la madrugada"; in 6..11 -> " de la mañana"; 12 -> " del mediodía"; else -> " de la tarde" }
    }
    /** Los minutos que faltan para esa [hora] (las dos, en minutos desde la medianoche). Si no está [clara] («a las once»), la que antes llegue de las dos del día. */
    fun faltan(ahora: Int, hora: Int, clara: Boolean): Int { val v = if (clara) 1440 else 720; return Math.floorMod(hora - ahora, v).let { if (it == 0) v else it } }
}
