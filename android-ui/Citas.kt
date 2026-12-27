package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone

/*
 * 9.0 beta 3 · Las cosas con fecha que le cuentas a Nova («mañana tengo un examen», «el sábado es la boda de mi prima»): se queda con el
 * día, y al abrir Órbita ese día te lo dice a su manera (y al siguiente te pregunta qué tal). Sin nada de Android: pruebas/memoria.
 */
object Citas {
    /** [dia]: su medianoche; [que]: lo que pasa, sin la fecha; [tipo]: suerte, viaje, fiesta, salud, cumple, deporte o "" (otra cosa). */
    class Cita(val dia: Long, val que: String, val tipo: String)

    private const val DIA = "domingo|lunes|martes|miercoles|jueves|viernes|sabado"
    private val DIAS = DIA.split("|")
    private const val MES = "enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|octubre|noviembre|diciembre"
    private val MESES = MES.split("|")
    private val TIPOS: List<Pair<Regex, String>> = listOf(
        Regex("examen|examenes|oposicion|selectividad|entrevista|audicion|casting|presentacion|exposicion|juicio|reunion|prueba(?! de sonido)|me examino|carnet|defensa|tribunal") to "suerte",
        Regex("cumple(?:anos)?|cumplo") to "cumple",
        Regex("medico|dentista|medica|operan|operacion|hospital|analisis|consulta|cirugia|fisio|vacuna") to "salud",
        Regex("partido|final|carrera|maraton|torneo|competicion|juego|competimos|jugamos") to "deporte",
        Regex("viaje|viajo|(?:me voy|nos vamos)(?! a \\w+(?:ar|er|ir)(?:me|nos)?\\b)|vuelo|avion|vacaciones|excursion|me mudo|nos mudamos|mudanza") to "viaje",
        Regex("me caso|casarme|casarnos|a casar|nos casamos|se casa|boda|bautizo|comunion|fiesta|concierto|festival|cena|comida|graduacion|aniversario|quedada|salgo|barbacoa|nochevieja") to "fiesta")

    /**
     * Una cita, si la frase (sin tildes ni mayúsculas) tiene un día que está por llegar y algo que pasa ese día; si no, null. Con [crudo] (la
     * misma frase como la escribiste), lo que pasa va con tus palabras.
     */
    fun lee(q: String, ahora: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault(), crudo: String = ""): Cita? {
        val c = Calendar.getInstance(tz); c.timeInMillis = ahora; val dow = c.get(Calendar.DAY_OF_WEEK) - 1; val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH); val dm = c.get(Calendar.DAY_OF_MONTH)
        fun hoy(n: Int): Long { c.timeInMillis = ahora; c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); c.add(Calendar.DAY_OF_MONTH, n); return c.timeInMillis }
        fun fecha(y: Int, m: Int, d: Int): Long { c.clear(); c.set(y, m, d); return c.timeInMillis }
        fun num(s: String) = when (s) { "un", "una" -> 1; else -> listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez").indexOf(s).takeIf { it > 0 } ?: s.toIntOrNull() ?: 1 }
        val s = " $q "; val n = "(\\d{1,2}|una?|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez)"
        val reglas: List<Pair<Regex, (MatchResult) -> Long?>> = listOf(
            Regex(" pasado manana ") to { _ -> hoy(2) },
            Regex(" (?:el )?(\\d{1,2}) de ($MES)(?: (?:de|del) (20\\d\\d))? ") to { r -> val d = r.groupValues[1].toInt(); val me = MESES.indexOf(r.groupValues[2]); val a = r.groupValues[3].toIntOrNull(); if (d !in 1..31) null else if (a != null) fecha(a, me, d) else fecha(y, me, d).let { if (it < hoy(0)) fecha(y + 1, me, d) else it } },
            Regex(" (?:dentro de|en) $n (dias?|semanas?) ") to { r -> hoy(num(r.groupValues[1]) * (if (r.groupValues[2].startsWith("s")) 7 else 1)) },
            Regex(" (?:el|este|el proximo) ($DIA)(?: que viene| proximo)? ") to { r -> hoy(((DIAS.indexOf(r.groupValues[1]) - dow + 7) % 7).let { if (it == 0) 7 else it }) },
            Regex(" (?:el|este)(?: proximo)? (?:finde|fin de semana)(?: que viene)? ") to { _ -> hoy((6 - dow + 7) % 7) },
            Regex(" (?:el )?(?:dia )?(?<= el | dia )(\\d{1,2}) ") to { r -> val d = r.groupValues[1].toInt(); if (d !in 1..31) null else if (d >= dm) fecha(y, m, d) else fecha(y, m + 1, d) },
            Regex(" (?:hoy|esta (?:noche|tarde)) ") to { _ -> hoy(0) },
            Regex("(?<! la| las| por la| de la| esta| cada) manana(?: por la (?:manana|tarde|noche))? ") to { _ -> hoy(1) })
        for ((re, dia) in reglas) {
            val r = re.find(s) ?: continue; val d = dia(r) ?: continue; if (d < hoy(0)) continue
            val que = s.replaceRange(r.range, " ").replace(Regex(" +"), " ").trim().replace(Regex("^(?:que|y|es que) "), "").replace(Regex(" (?:a las .+|por la (?:manana|tarde|noche))$"), "")
            // (tiene que pasar algo: «tengo…», «es…», «me voy…»)
            if (que.length < 5 || !Regex("^(?:(?:yo|ya) )?(?:tengo|tenemos|es|son|sera|me|nos|juego|jugamos|viajo|vuelo|salgo|voy|vamos|hay|empiezo|empezamos|cumplo|cumple|se casa|viene|vienen|hago|presento|corro)(?: |$)").containsMatchIn(que)) return null
            // («mañana es lunes», «me voy a dormir»: no es nada que recordar)
            if (Regex("^(?:(?:hoy )?es (?:$DIA|\\d+|tarde|pronto|finde)|(?:me voy|nos vamos) (?:ya )?a (?:la cama|casa|dormir|acostar\\w*|duchar\\w*|levantar\\w*|cenar|comer))(?: |$)").containsMatchIn(que)) return null
            return Cita(d, tuyas(q, crudo, que), TIPOS.firstOrNull { it.first.containsMatchIn(que) }?.second ?: "")
        }
        return null
    }

    /** Las palabras de [que] (salen de [q], sin tildes) como están en [crudo], si cuadran una a una. */
    private fun tuyas(q: String, crudo: String, que: String): String {
        val a = q.split(" ").filter { it.isNotEmpty() }; val b = crudo.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }; if (a.size != b.size) return que
        val l = que.split(" "); var i = -1; val r = ArrayList<String>()
        for (x in l) { i = ((i + 1) until a.size).firstOrNull { a[it] == x } ?: return que; r.add(b[i]) }
        return r.joinToString(" ").replaceFirstChar { it.lowercase() }
    }

    fun medianoche(ts: Long, tz: TimeZone): Long = Calendar.getInstance(tz).run { timeInMillis = ts; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); timeInMillis }

    /** Lo que te contesta cuando se la cuentas, y la música que te ofrece (la intención de su cerebro; "", nada). */
    fun anota(c: Cita, ahora: Long, tz: TimeZone): Pair<String, String> {
        val falta = Math.round((c.dia - medianoche(ahora, tz)) / 864e5).toInt()
        return when (c.tipo) {
            "suerte" -> if (falta <= 3 && Regex("examen|examenes|exámenes|oposici|selectividad|carnet|examino").containsMatchIn(c.que)) "Me lo apunto. ¡Mucha suerte! ¿Te pongo música para concentrarte?" to "m_focus" else "Me lo apunto. ¡Mucha suerte!" to ""
            "viaje" -> if (falta <= 1) "¡Qué ganas! Me lo apunto. ¿Te preparo música para el camino?" to "m_coche" else "¡Qué ganas! Me lo apunto." to ""
            "fiesta" -> if (falta == 0 && Regex("fiesta|salgo|nochevieja|barbacoa|quedada|concierto|festival").containsMatchIn(c.que)) "¡Qué bien! Me lo apunto. ¿Te pongo música de fiesta para ir entrando en calor?" to "m_fiesta" else "¡Qué bien! Me lo apunto." to ""
            "deporte" -> if (falta == 0) "¡A por todas! ¿Te pongo algo con energía para prepararte?" to "m_deporte" else "¡A por todas! Me lo apunto." to ""
            "salud" -> "Me lo apunto. Que vaya todo muy bien." to ""; "cumple" -> "Me lo apunto. Ese día, cuando abras Órbita, te lo recuerdo." to ""; else -> "Me lo apunto." to ""
        }
    }

    // ---------------------------------------------------------------- lo que te dice ese día
    /** (como lo dices tú, como te lo dice ella hoy y como te lo dice mañana) */
    private val VERBOS: List<Triple<String, String, String>> = listOf(Triple("tengo", "tienes", "tenías"), Triple("tenemos", "tenéis", "teníais"), Triple("me voy", "te vas", "te ibas"), Triple("nos vamos", "os vais", "os ibais"), Triple("voy", "vas", "ibas"), Triple("vamos", "vais", "ibais"),
        Triple("es", "es", "era"), Triple("son", "son", "eran"), Triple("será", "es", "era"), Triple("sera", "es", "era"), Triple("hay", "hay", "había"), Triple("juego", "juegas", "jugabas"), Triple("jugamos", "jugáis", "jugabais"), Triple("viajo", "viajas", "viajabas"), Triple("vuelo", "vuelas", "volabas"),
        Triple("salgo", "sales", "salías"), Triple("empiezo", "empiezas", "empezabas"), Triple("empezamos", "empezáis", "empezabais"), Triple("cumplo", "cumples", "cumplías"), Triple("cumple", "cumple", "cumplía"), Triple("se casa", "se casa", "se casaba"), Triple("me caso", "te casas", "te casabas"),
        Triple("nos casamos", "os casáis", "os casabais"), Triple("viene", "viene", "venía"), Triple("vienen", "vienen", "venían"), Triple("hago", "haces", "hacías"), Triple("presento", "presentas", "presentabas"), Triple("corro", "corres", "corrías"), Triple("me operan", "te operan", "te operaban"),
        Triple("me examino", "te examinas", "te examinabas"), Triple("me mudo", "te mudas", "te mudabas"), Triple("nos mudamos", "os mudáis", "os mudabais"), Triple("me dan", "te dan", "te daban"), Triple("me quitan", "te quitan", "te quitaban"), Triple("me ponen", "te ponen", "te ponían"))
    private val SUYO = mapOf("mi" to "tu", "mis" to "tus", "me" to "te", "nos" to "os", "conmigo" to "contigo", "mío" to "tuyo", "mía" to "tuya", "nuestro" to "vuestro", "nuestra" to "vuestra", "nuestros" to "vuestros", "nuestras" to "vuestras", "yo" to "tú")
    private fun dicho(que: String, ayer: Boolean): String {
        val s = que.trim().replace(Regex("^(yo|ya) ", RegexOption.IGNORE_CASE), ""); val b = s.lowercase()
        val v = VERBOS.filter { b == it.first || b.startsWith(it.first + " ") }.maxByOrNull { it.first.length }
        val resto = (if (v != null) s.substring(v.first.length) else " $s").split(" ").joinToString(" ") { SUYO[it.lowercase()] ?: it }
        return if (v == null) resto.trim() else (if (ayer) v.third else v.second) + resto
    }
    /** «tengo un examen» → «tienes un examen»; «es la boda de mi prima» → «es la boda de tu prima». */
    fun tu(que: String): String = dicho(que, false)
    /** … → «tenías un examen», «era la boda de tu prima». */
    fun ayer(que: String): String = dicho(que, true)

    /** Lo que Nova te dice el día de la cita ([pasados] 0) o al siguiente (1); [que], como lo dijiste («tengo un examen»). */
    fun saluda(tipo: String, que: String, pasados: Int): String? = when (pasados) {
        0 -> "Hoy ${tu(que)}" + when (tipo) { "suerte" -> ": ¡mucha suerte!"; "salud" -> ". Que vaya todo muy bien."; "viaje" -> ". ¿Te preparo música para el camino?"; "fiesta" -> ". ¡A pasarlo genial!"; "cumple" -> ". ¡Felicidades de mi parte!"; "deporte" -> ". ¡A por todas!"; else -> ", que no se me olvida." }
        1 -> if (tipo.isEmpty()) null else "Ayer ${ayer(que)}. " + when (tipo) { "suerte" -> "¿Qué tal fue?"; "salud" -> "¿Cómo estás?"; "viaje" -> "¿Qué tal el viaje?"; "deporte" -> "¿Cómo quedó la cosa?"; else -> "¿Qué tal estuvo?" }
        else -> null
    }

    /** Cuántos días hace de la fecha (0, es hoy; 1, fue ayer), o null. Un cumpleaños vuelve cada año. */
    fun toca(dia: Long, tipo: String, ahora: Long, tz: TimeZone): Int? {
        val c = Calendar.getInstance(tz); val hoy = medianoche(ahora, tz)
        if (tipo != "cumple") return Math.round((hoy - dia) / 864e5).toInt().takeIf { it in 0..1 }
        c.timeInMillis = dia; return anual(c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), ahora, tz)
    }
    private fun anual(mes: Int, dia: Int, ahora: Long, tz: TimeZone): Int? {
        val c = Calendar.getInstance(tz)
        for (n in 0..1) { c.timeInMillis = medianoche(ahora, tz); c.add(Calendar.DAY_OF_MONTH, -n); if (c.get(Calendar.MONTH) + 1 == mes && c.get(Calendar.DAY_OF_MONTH) == minOf(dia, c.getActualMaximum(Calendar.DAY_OF_MONTH))) return n }
        return null
    }

    /** Lo que te dice al abrir Órbita: de qué dato, el texto, su clase y cuántos días hace. */
    class Saludo(val id: String, val texto: String, val tipo: String, val pasados: Int)
    /** Si hoy (o ayer) era un día de los que le has contado: primero tu cumpleaños, luego lo de hoy y luego lo de ayer. */
    fun hoy(datos: List<Map<String, Any?>>, ahora: Long, tz: TimeZone, nombre: String): Saludo? {
        for (x in datos) if (Json.s(x["k"]) == "cumple") Cuando.diaMes(Json.s(x["v"]))?.let { (m, d) -> when (anual(m, d, ahora, tz)) { 0 -> return Saludo(Json.s(x["id"]), "¡Feliz cumpleaños" + (if (nombre.isEmpty()) "!" else ", $nombre!"), "mio", 0); else -> { } } }
        val l = datos.filter { Json.l(it["dia"]) != 0L }.mapNotNull { x -> toca(Json.l(x["dia"]), Json.s(x["cl"]), ahora, tz)?.let { x to it } }.sortedBy { it.second }
        for ((x, n) in l) saluda(Json.s(x["cl"]), Json.s(x["que"]).ifEmpty { Json.s(x["t"]) }, n)?.let { return Saludo(Json.s(x["id"]), it, Json.s(x["cl"]), n) }
        return null
    }

    private const val MUCHO = "(?:(?:pues|bueno|todo|la verdad|al final|me|nos|fue|ha ido|ido|salio|ha salido|salido|estuvo|ha estado|estado|he|hemos|muy|super|bastante|genial|bien|un|una|la mar de|que) )*"
    private val BIEN = Regex("^$MUCHO(?:bien|genial|estupendo|estupenda|increible|perfecto|perfecta|de maravilla|de lujo|de diez|de cine|fenomenal|fantastico|fantastica|guay|brutal|aprobe|aprobado|aprobada|aprobamos|gane|ganamos|ganado|pasada|exito|muy contento|muy contenta)(?: gracias| nova| la verdad)*$")
    private val MAL = Regex("^$MUCHO(?:mal|fatal|horrible|regular|desastre|suspendi|suspendido|suspendida|suspendimos|perdi|perdimos|perdido|asi asi|meh|triste|malamente|faena|pena)(?: la verdad| nova)*$|^(?:pues |bueno )?no (?:muy|me|nos|fue|ha|he|aprobe|aprobamos|ganamos|gane|estuvo|salio)(?: (?:muy|fue|ha|ido|salio|estado|aprobado|ganado|tan))*(?: (?:bien|genial))?$")
    /** Lo que contestas a «¿qué tal fue?» (sin tildes): 1, bien; -1, mal; 0, no era para eso. */
    fun responde(q: String): Int = if (q.isEmpty()) 0 else if (MAL.containsMatchIn(q)) -1 else if (BIEN.containsMatchIn(q)) 1 else 0
}
