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
        Regex("viaje|viajo|me voy|nos vamos|vuelo|avion|vacaciones|excursion|me mudo|mudanza") to "viaje",
        Regex("boda|bautizo|comunion|fiesta|concierto|festival|cena|comida|graduacion|aniversario|quedada|salgo|barbacoa|nochevieja") to "fiesta")

    /** Una cita, si la frase (sin tildes ni mayúsculas) tiene un día que está por llegar y algo que pasa ese día; si no, null. */
    fun lee(q: String, ahora: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault()): Cita? {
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
            return Cita(d, que, TIPOS.firstOrNull { it.first.containsMatchIn(que) }?.second ?: "")
        }
        return null
    }

    /** Lo que Nova te dice el día de la cita ([pasados] 0) o al siguiente (1); [que], como lo dijiste («un examen», «la boda de mi prima»). */
    fun saluda(tipo: String, que: String, pasados: Int): String? = when (pasados) {
        0 -> when (tipo) {
            "suerte" -> "Hoy tienes $que: ¡mucha suerte!"; "salud" -> "Hoy tienes $que. Que vaya todo muy bien."; "viaje" -> "¡Hoy es el día del viaje! ¿Te preparo música para el camino?"
            "fiesta" -> "Hoy es $que. ¡Que lo pases genial!"; "cumple" -> "Hoy es $que. ¡Felicidades de mi parte!"; "deporte" -> "Hoy es $que. ¡A por todas!"; else -> "Hoy es el día: $que."
        }
        1 -> when (tipo) { "suerte" -> "¿Qué tal te fue ayer con $que?"; "salud" -> "¿Qué tal ayer con $que? Espero que todo bien."; "viaje" -> "¿Qué tal el viaje?"; "fiesta", "cumple" -> "¿Qué tal ayer, $que?"; "deporte" -> "¿Cómo quedó ayer $que?"; else -> null }
        else -> null
    }
}
