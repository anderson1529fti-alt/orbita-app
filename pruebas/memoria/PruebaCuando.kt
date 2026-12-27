// 9.0 beta 3 · Prueba en el ordenador de los ratos que entiende Nova («en verano», «anoche», «los domingos por la mañana en el coche»…):
// Cuando.kt. Hoy es miércoles 23 de diciembre de 2026, a las nueve de la noche, en Madrid.

private val HOY = ms(2026, 12, 23, 21)
private fun f(t: Long): String = java.text.SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale("es")).let { it.timeZone = MADRID; it.format(java.util.Date(t)) }
private fun ve(q: String, ahora: Long = HOY, sur: Boolean = false, cumple: Pair<Int, Int>? = null) = Cuando.busca(q, ahora, MADRID, sur, cumple)
private fun rato(q: String, a: Long, b: Long, dice: String, resto: String? = null, ahora: Long = HOY, sur: Boolean = false, cumple: Pair<Int, Int>? = null) {
    val x = ve(q, ahora, sur, cumple); val r = x?.rato
    mira("«$q» → $dice", r != null && r.a == a && r.b == b && r.dice == dice && r.horas == null && r.dias == null && r.con.isEmpty() && (resto == null || x.resto == resto),
        r?.let { "${f(it.a)} … ${f(it.b)} «${it.dice}» horas ${it.horas?.toList()} dias ${it.dias} con «${it.con}» resto «${x.resto}»" } ?: "nada")
}
private fun filtro(q: String, dice: String, horas: List<Int>? = null, dias: Set<Int>? = null, con: String = "", a: Long = 0, b: Long = HOY + 1, resto: String? = null) {
    val x = ve(q); val r = x?.rato
    mira("«$q» → $dice", r != null && r.a == a && r.b == b && r.dice == dice && r.horas?.toList() == horas && r.dias == dias && r.con == con && (resto == null || x.resto == resto),
        r?.let { "${f(it.a)} … ${f(it.b)} «${it.dice}» horas ${it.horas?.toList()} dias ${it.dias} con «${it.con}» resto «${x.resto}»" } ?: "nada")
}
private const val D = 86_400_000L

fun pruebaCuando() {
    val ya = HOY + 1
    // ---- días
    rato("que he escuchado hoy", ms(2026, 12, 23, 0), ya, "hoy", "que he escuchado")
    rato("que escuche ayer", ms(2026, 12, 22, 0), ms(2026, 12, 23, 0), "ayer", "que escuche")
    rato("pon lo de ayer", ms(2026, 12, 22, 0), ms(2026, 12, 23, 0), "ayer", "pon lo")
    rato("lo que escuche antes de ayer", ms(2026, 12, 21, 0), ms(2026, 12, 22, 0), "anteayer", "lo que escuche")
    rato("lo de anteayer", ms(2026, 12, 21, 0), ms(2026, 12, 22, 0), "anteayer")
    rato("pon lo de anoche", ms(2026, 12, 22, 20), ms(2026, 12, 23, 6), "anoche", "pon lo")
    rato("lo de anoche", ms(2026, 12, 21, 20), ms(2026, 12, 22, 6), "anoche", ahora = ms(2026, 12, 23, 2))          // (a las dos de la madrugada, «anoche» es la noche de antes)
    rato("lo que ha sonado esta noche", ms(2026, 12, 22, 20), ms(2026, 12, 23, 2) + 1, "esta noche", ahora = ms(2026, 12, 23, 2))
    rato("lo de esta manana", ms(2026, 12, 23, 6), ms(2026, 12, 23, 12), "esta mañana")
    rato("lo de esta tarde", ms(2026, 12, 23, 15), ms(2026, 12, 23, 20), "esta tarde")
    rato("que puse ayer por la tarde", ms(2026, 12, 22, 15), ms(2026, 12, 22, 20), "ayer por la tarde", "que puse")
    rato("que puse ayer por la noche", ms(2026, 12, 22, 20), ms(2026, 12, 23, 6), "ayer por la noche")
    rato("lo que escuche el viernes por la noche", ms(2026, 12, 18, 20), ms(2026, 12, 19, 6), "el viernes por la noche", "lo que escuche")
    rato("lo del sabado", ms(2026, 12, 19, 0), ms(2026, 12, 20, 0), "el sábado")
    rato("lo que sono el miercoles", ms(2026, 12, 16, 0), ms(2026, 12, 17, 0), "el miércoles")                       // (hoy es miércoles: el de la semana pasada)
    rato("lo del lunes pasado", ms(2026, 12, 21, 0), ms(2026, 12, 22, 0), "el lunes")
    rato("que escuche hace 3 dias", ms(2026, 12, 20, 0), ms(2026, 12, 21, 0), "hace tres días", "que escuche")
    rato("que escuche hace dos dias", ms(2026, 12, 21, 0), ms(2026, 12, 22, 0), "hace dos días")
    rato("que escuche el 3 de octubre", ms(2026, 10, 3, 0), ms(2026, 10, 4, 0), "el 3 de octubre")
    rato("que escuche el 31 de diciembre", ms(2025, 12, 31, 0), ms(2026, 1, 1, 0), "el 31 de diciembre de 2025")     // (el de este año aún no ha llegado)
    rato("que escuche el 5 de mayo de 2025", ms(2025, 5, 5, 0), ms(2025, 5, 6, 0), "el 5 de mayo de 2025")
    rato("lo del otro dia", HOY - 10 * D, HOY - 1 * D, "el otro día")
    rato("lo de hace un rato", HOY - 4 * 3_600_000L, ya, "hace un rato")
    // ---- semanas
    rato("que he puesto esta semana", ms(2026, 12, 21, 0), ya, "esta semana", "que he puesto")
    rato("que escuche la semana pasada", ms(2026, 12, 14, 0), ms(2026, 12, 21, 0), "la semana pasada")
    rato("que escuche hace una semana", ms(2026, 12, 14, 0), ms(2026, 12, 21, 0), "hace una semana")
    rato("que escuche hace dos semanas", ms(2026, 12, 7, 0), ms(2026, 12, 14, 0), "hace dos semanas")
    rato("que escuche hace un par de semanas", ms(2026, 12, 7, 0), ms(2026, 12, 14, 0), "hace dos semanas")
    rato("lo que puse el finde", ms(2026, 12, 18, 18), ms(2026, 12, 21, 4), "el fin de semana", "lo que puse")
    rato("lo del fin de semana pasado", ms(2026, 12, 18, 18), ms(2026, 12, 21, 4), "el fin de semana")
    rato("lo del finde pasado", ms(2026, 12, 11, 18), ms(2026, 12, 14, 4), "el fin de semana pasado", ahora = ms(2026, 12, 19, 13))   // (un sábado: el de antes)
    rato("lo de este finde", ms(2026, 12, 18, 18), ms(2026, 12, 19, 13) + 1, "este fin de semana", ahora = ms(2026, 12, 19, 13))
    // ---- meses
    rato("lo que escuchaba en agosto", ms(2026, 8, 1, 0), ms(2026, 9, 1, 0), "en agosto", "lo que escuchaba")
    rato("lo de agosto", ms(2026, 8, 1, 0), ms(2026, 9, 1, 0), "en agosto")
    rato("lo que escuchaba en agosto del ano pasado", ms(2025, 8, 1, 0), ms(2025, 9, 1, 0), "en agosto de 2025")
    rato("lo que escuchaba en agosto de 2024", ms(2024, 8, 1, 0), ms(2024, 9, 1, 0), "en agosto de 2024")
    rato("que escuchaba en enero", ms(2026, 1, 1, 0), ms(2026, 2, 1, 0), "en enero")
    rato("que he escuchado en diciembre", ms(2026, 12, 1, 0), ya, "en diciembre")
    rato("que escuchaba en diciembre", ms(2025, 12, 1, 0), ms(2026, 1, 1, 0), "en diciembre de 2025", ahora = ms(2026, 12, 3, 9))    // (acaba de empezar: el de antes)
    rato("que he escuchado este mes", ms(2026, 12, 1, 0), ya, "este mes")
    rato("que escuche el mes pasado", ms(2026, 11, 1, 0), ms(2026, 12, 1, 0), "el mes pasado")
    rato("a principios de mes", ms(2026, 12, 1, 0), ms(2026, 12, 11, 0), "a principios de mes")
    rato("lo que ponia a finales de agosto", ms(2026, 8, 21, 0), ms(2026, 9, 1, 0), "a finales de agosto", "lo que ponia")
    rato("a mediados de octubre", ms(2026, 10, 11, 0), ms(2026, 10, 21, 0), "a mediados de octubre")
    rato("que escuchaba hace tres meses", ms(2026, 9, 16, 0), ms(2026, 10, 1, 0), "hace tres meses")
    rato("que escuchaba hace un mes", ms(2026, 11, 16, 0), ms(2026, 12, 1, 0), "hace un mes")
    rato("que escuchaba hace medio ano", ms(2026, 6, 13, 0), ms(2026, 7, 4, 0), "hace medio año")
    // ---- estaciones (y al sur del mundo, al revés)
    rato("lo que escuchaba en verano", ms(2026, 6, 21, 0), ms(2026, 9, 23, 0), "en verano", "lo que escuchaba")
    rato("lo del verano", ms(2026, 6, 21, 0), ms(2026, 9, 23, 0), "en verano")
    rato("lo que escuchaba el verano pasado", ms(2026, 6, 21, 0), ms(2026, 9, 23, 0), "el verano pasado")
    rato("lo que escuchaba este verano", ms(2026, 6, 21, 0), ms(2026, 9, 23, 0), "este verano")
    rato("lo que escuchaba en el verano de 2025", ms(2025, 6, 21, 0), ms(2025, 9, 23, 0), "en el verano de 2025")
    rato("lo que escuchaba el verano pasado", ms(2025, 6, 21, 0), ms(2025, 9, 23, 0), "el verano pasado", ahora = ms(2026, 7, 20, 12))
    rato("lo que escuchaba en verano", ms(2025, 6, 21, 0), ms(2025, 9, 23, 0), "el verano pasado", ahora = ms(2026, 6, 25, 12))               // (acaba de empezar: el de antes)
    rato("lo que escuchaba en invierno", ms(2025, 12, 21, 0), ms(2026, 3, 20, 0), "el invierno pasado")
    rato("lo de este invierno", ms(2026, 12, 21, 0), ya, "este invierno")
    rato("en primavera", ms(2026, 3, 20, 0), ms(2026, 6, 21, 0), "en primavera")
    rato("en otono", ms(2026, 9, 23, 0), ms(2026, 12, 21, 0), "en otoño")
    rato("lo que escuchaba en verano", ms(2025, 12, 21, 0), ms(2026, 3, 20, 0), "el verano pasado", sur = true)
    // ---- fiestas
    rato("lo que ponia en navidad", ms(2025, 12, 20, 0), ms(2026, 1, 8, 0), "las Navidades pasadas", "lo que ponia")
    rato("lo de las navidades pasadas", ms(2025, 12, 20, 0), ms(2026, 1, 8, 0), "las Navidades pasadas")
    rato("lo de estas navidades", ms(2026, 12, 20, 0), ya, "estas Navidades")
    rato("lo de nochevieja", ms(2025, 12, 31, 18), ms(2026, 1, 1, 12), "en Nochevieja")
    rato("lo de nochebuena", ms(2025, 12, 24, 18), ms(2025, 12, 25, 6), "en Nochebuena")
    rato("lo de halloween", ms(2026, 10, 31, 18), ms(2026, 11, 1, 6), "en Halloween")
    rato("lo de semana santa", ms(2026, 3, 29, 0), ms(2026, 4, 7, 0), "en Semana Santa")
    rato("lo de carnaval", ms(2026, 2, 13, 0), ms(2026, 2, 18, 6), "en Carnaval")
    rato("lo de mi cumpleanos", ms(2026, 10, 3, 0), ms(2026, 10, 4, 6), "en tu cumpleaños", cumple = 10 to 3)
    for ((s, d) in listOf("3 de octubre" to (10 to 3), "3 de octubre de 1990" to (10 to 3), "el 15 de marzo" to (3 to 15), "Uno de Enero" to (1 to 1), "veintitrés de mayo" to (5 to 23), "treinta y uno de diciembre" to (12 to 31), "15/3" to (3 to 15), "15-03-1990" to (3 to 15), "29 de febrero" to (2 to 29)))
        mira("«$s» es el día ${d.second} del mes ${d.first}", Cuando.diaMes(s) == d, Cuando.diaMes(s))
    for (s in listOf("mayo", "pronto", "31 de febrero", "45 de mayo", "", "3 del 15")) mira("«$s» no es un día del año", Cuando.diaMes(s) == null, Cuando.diaMes(s))
    mira("«mi cumpleaños», sin saber cuándo es: nada", ve("lo de mi cumpleanos") == null, ve("lo de mi cumpleanos")?.rato?.dice)
    // ---- años
    rato("que escuche el ano pasado", ms(2025, 1, 1, 0), ms(2026, 1, 1, 0), "el año pasado")
    rato("que he escuchado este ano", ms(2026, 1, 1, 0), ya, "este año")
    rato("lo que escuchaba en 2025", ms(2025, 1, 1, 0), ms(2026, 1, 1, 0), "en 2025")
    rato("lo que escuchaba hace un ano", ms(2025, 12, 13, 0), ms(2026, 1, 3, 0), "hace un año", "lo que escuchaba")
    rato("lo que escuchaba hace dos anos", ms(2024, 11, 23, 0), ms(2025, 1, 23, 0), "hace dos años")
    // ---- desde…, últimamente, hace tiempo
    rato("que he escuchado desde enero", ms(2026, 1, 1, 0), ya, "desde enero")
    rato("que he escuchado desde el lunes", ms(2026, 12, 21, 0), ya, "desde el lunes")
    rato("que he escuchado desde el verano", ms(2026, 6, 21, 0), ya, "desde el verano")
    rato("que escucho ultimamente", HOY - 14 * D, ya, "últimamente")
    rato("que he puesto estos dias", HOY - 7 * D, ya, "estos días")
    rato("los ultimos 10 dias", HOY - 10 * D, ya, "los últimos diez días")
    rato("lo de la ultima semana", HOY - 7 * D, ya, "la última semana")
    rato("en los ultimos tres meses", HOY - 91 * D, ya, "los últimos tres meses")
    rato("en el ultimo mes", HOY - 30 * D, ya, "el último mes")
    rato("lo que escuchaba hace tiempo", 0, HOY - 180 * D, "hace tiempo")
    rato("lo que escuchaba antes", 0, HOY - 180 * D, "antes")
    // ---- costumbres: solo a unas horas, unos días o con algo
    filtro("lo que escucho los domingos", "los domingos", dias = setOf(0), resto = "lo que escucho")
    filtro("lo que pongo los domingos por la manana", "los domingos por la mañana", listOf(6, 12), setOf(0), resto = "lo que pongo")
    filtro("lo que pongo los fines de semana", "los fines de semana", dias = setOf(6, 0))
    filtro("lo que escucho entre semana", "entre semana", dias = setOf(1, 2, 3, 4, 5))
    filtro("lo que escucho por las noches", "por la noche", listOf(20, 6))
    filtro("lo que escucho por la manana", "por la mañana", listOf(6, 12))
    filtro("lo que escucho de madrugada", "de madrugada", listOf(0, 6))
    filtro("lo que escucho a esta hora", "a esta hora", listOf(20, 23))
    filtro("lo del coche", "en el coche", con = "coche", resto = "lo")
    filtro("que escucho en el coche", "en el coche", con = "coche", resto = "que escucho")
    filtro("lo que escucho con los cascos", "con los auriculares", con = "auriculares", resto = "lo que escucho")
    filtro("lo que pongo en el altavoz", "en el altavoz", con = "altavoz")
    filtro("lo que escuchaba en verano en el coche", "en verano en el coche", con = "coche", a = ms(2026, 6, 21, 0), b = ms(2026, 9, 23, 0), resto = "lo que escuchaba")
    filtro("lo que escuchaba en verano por las noches", "en verano por la noche", listOf(20, 6), a = ms(2026, 6, 21, 0), b = ms(2026, 9, 23, 0))
    // ---- lo que no es un rato
    for (q in listOf("pon algo tranquilo", "pon musica de los 80", "pon rock de 1999", "la noche de anoche no existe".substring(0, 8), "ponme a estopa", "salta al estribillo", "el sol del desierto", "domingo", "pon marzo"))
        mira("«$q» no es ningún rato", ve(q) == null, ve(q)?.rato?.dice)
    // ---- qué escuchas caben
    fun e(ts: Long, con: String = "") = java.util.Calendar.getInstance(MADRID).let { c -> c.timeInMillis = ts; Escucha(ts, "dev:1", 200.0, 1.0, false, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.DAY_OF_WEEK) - 1, "library", "x", "y", false, con) }
    val sab = ve("lo que pongo los sabados por la noche")!!.rato
    mira("los sábados por la noche: el sábado a las once sí", sab.vale(e(ms(2026, 12, 19, 23)))); mira("… y a las dos de la madrugada del domingo, también", sab.vale(e(ms(2026, 12, 20, 2))))
    mira("… pero el sábado a las dos de la madrugada no (es la noche del viernes)", !sab.vale(e(ms(2026, 12, 19, 2)))); mira("… ni el domingo a las once de la noche", !sab.vale(e(ms(2026, 12, 20, 23))))
    val co = ve("lo del coche")!!.rato; mira("en el coche: solo lo del coche", co.vale(e(ms(2026, 5, 1), "coche")) && !co.vale(e(ms(2026, 5, 1), "auriculares")) && !co.vale(e(ms(2026, 5, 1))))
}
