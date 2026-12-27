package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/*
 * 9.0 beta 3 · Lo que le pides a Nova, lo que buscas y lo que haces con ella. Cada cosa se guarda una sola vez, con cuántas veces, a qué
 * horas y las últimas fechas: así no hay límite y no pesa. Sin nada de Android: pruebas/memoria.
 */

/** Una cosa que has pedido o buscado: [k], sin tildes ni mayúsculas; [t], como la dijiste la última vez. */
class Apunte(val k: String, var t: String) {
    var n = 0; var ult = 0L
    /** Cuántas veces a cada hora del día. */
    val horas = IntArray(24)
    /** Las últimas fechas ([FECHAS] como mucho), de la más antigua a la más nueva. */
    val fechas = ArrayList<Long>()

    fun guarda(): String = Json.str(linkedMapOf("t" to t, "n" to n, "h" to horas.toList(), "f" to fechas))
    companion object {
        const val FECHAS = 12
        fun lee(k: String, v: String): Apunte? {
            val m = Json.obj(Json.parseOr(v, null)) ?: return null
            return Apunte(k, Json.s(m["t"]).ifEmpty { k }).also { a ->
                a.n = Json.l(m["n"]).toInt(); Json.list(m["h"])?.let { l -> for (i in 0 until minOf(24, l.size)) a.horas[i] = Json.l(l[i]).toInt() }
                for (x in Json.list(m["f"]) ?: emptyList()) a.fechas.add(Json.l(x)); a.ult = a.fechas.lastOrNull() ?: 0L
            }
        }
    }
}

/** Todas las de una clase (peticiones o búsquedas). [guarda]: apunta en la base la de esa clave (null: la borra). */
class Apuntes(private val tz: TimeZone, private val guarda: (String, String?) -> Unit) {
    private val todas = HashMap<String, Apunte>()
    private fun hora(ts: Long): Int = Calendar.getInstance(tz).let { it.timeInMillis = ts; it.get(Calendar.HOUR_OF_DAY) }

    /** Las guardadas (clave y texto). */
    @Synchronized fun lee(l: List<Pair<String, String>>) { todas.clear(); for ((k, v) in l) Apunte.lee(k, v)?.let { todas[k] = it } }
    @Synchronized fun apunta(k: String, texto: String, ts: Long) {
        if (k.isEmpty()) return
        val a = todas.getOrPut(k) { Apunte(k, texto) }; a.t = texto; a.n++; a.horas[hora(ts)]++
        a.fechas.add(ts); if (a.fechas.size > 1 && ts < a.fechas[a.fechas.size - 2]) a.fechas.sort(); while (a.fechas.size > Apunte.FECHAS) a.fechas.removeAt(0); a.ult = a.fechas.last()
        guarda(k, a.guarda())
    }
    /** La de una copia de seguridad, junto a la que haya: se queda la que más sabe, con las fechas de la otra que no tenga. Devuelve si cambia algo. */
    @Synchronized fun junta(k: String, v: String): Boolean {
        val b = Apunte.lee(k, v) ?: return false; val a = todas[k]; if (a == null) { todas[k] = b; guarda(k, b.guarda()); return true }
        val m = if (b.n > a.n) b else a; val o = if (m === a) b else a
        val mas = o.fechas.filter { it !in m.fechas && (m.fechas.size < Apunte.FECHAS || it > m.fechas[0]) }; if (m === a && mas.isEmpty()) return false
        if (o.ult > m.ult) m.t = o.t
        for (t in mas) { m.n++; m.horas[hora(t)]++; m.fechas.add(t) }; m.fechas.sort(); while (m.fechas.size > Apunte.FECHAS) m.fechas.removeAt(0); m.ult = m.fechas.last()
        todas[k] = m; guarda(k, m.guarda()); return true
    }
    @Synchronized fun de(k: String): Apunte? = todas[k]
    val vacio: Boolean @Synchronized get() = todas.isEmpty()
    @Synchronized fun cuantas(): Int = todas.values.sumOf { it.n }
    /** Las [n] últimas, de la más nueva a la más antigua. */
    @Synchronized fun ultimas(n: Int): List<Apunte> = todas.values.sortedByDescending { it.ult }.take(n)
    /** Las que más (dos veces o más). */
    @Synchronized fun masVeces(n: Int): List<Apunte> = todas.values.filter { it.n >= 2 }.sortedWith(compareByDescending<Apunte> { it.n }.thenByDescending { it.ult }).take(n)
    /** Las de costumbre a esta hora: tres días distintos o más, una hora arriba o abajo, y que no lleves meses sin pedirlas. */
    @Synchronized fun aEstaHora(ahora: Long, n: Int): List<Apunte> {
        val h = hora(ahora); fun cerca(x: Int) = abs(x - h).let { minOf(it, 24 - it) } <= 1
        fun fuerza(a: Apunte): Double {
            if (ahora - a.ult > 120 * DIA) return 0.0
            val dias = a.fechas.filter { cerca(hora(it)) }.map { it / DIA }.distinct().size; val veces = (0..23).filter { cerca(it) }.sumOf { a.horas[it] }
            // (si la pides mucho y a todas horas, las últimas fechas no bastan para verlo: se mira también cuántas han sido a esta)
            return if (dias >= 3 || a.fechas.size == Apunte.FECHAS && veces >= 6 && veces * 4 >= a.n) veces.toDouble() else 0.0
        }
        return todas.values.map { it to fuerza(it) }.filter { it.second > 0 }.sortedWith(compareByDescending<Pair<Apunte, Double>> { it.second }.thenByDescending { it.first.ult }).take(n).map { it.first }
    }
    /** Las de un rato, por orden (de cada cosa se guardan las últimas fechas). */
    @Synchronized fun entre(a: Long, b: Long): List<Pair<Long, Apunte>> = todas.values.flatMap { x -> x.fechas.filter { it >= a && it < b }.map { it to x } }.sortedBy { it.first }

    @Synchronized fun olvida(k: String) { if (todas.remove(k) != null) guarda(k, null) }
    /** Olvida las de un rato («ayer», «por las noches»); devuelve cuántas cosas eran. */
    fun olvida(a: Long, b: Long): Int = olvida { it >= a && it < b }
    fun olvida(r: Rato): Int = olvida { r.cae(it, tz) }
    @Synchronized private fun olvida(es: (Long) -> Boolean): Int {
        var c = 0
        for (x in todas.values.toList()) {
            val q = x.fechas.filter(es); if (q.isEmpty()) continue
            c++; x.fechas.removeAll(q.toSet()); x.n -= q.size; for (t in q) hora(t).let { if (x.horas[it] > 0) x.horas[it]-- }
            if (x.n <= 0 || x.fechas.isEmpty()) { todas.remove(x.k); guarda(x.k, null) } else { x.ult = x.fechas.last(); guarda(x.k, x.guarda()) }
        }
        return c
    }
    @Synchronized fun olvidaTodo() { for (k in todas.keys) guarda(k, null); todas.clear() }

    companion object {
        private const val DIA = 86_400_000L
        private val MANDO = Regex("^(?:pausa|pausala|para|parala|deten|detente|stop|silencio|calla|callate|sigue|continua|reanuda|play|dale|siguiente|la siguiente|pasa|pasala|salta|saltala|otra|otra cancion|cambia|cambiala|next|anterior|la anterior|atras|vuelve atras|sube|baja|subele|bajale|mas alto|mas bajo|(?:sube|baja|pon|deja) ?(?:el )?volumen.*|volumen .*|me gusta.*|no me gusta.*|me encanta.*|like|favorita|ayuda|que puedes hacer|que sabes hacer|que hora es|que suena|que es esto|quien canta.*|por que.*|mas movida|mas tranquila)$")
        /** Lo que depende de lo que sonaba o de lo que se acababa de pedir: dicho otro día no significa nada. */
        private val SUELTA = Regex("^(?:(?:hazme |ponme |pon |quiero )?otra(?: mezcla| vez)?(?: (?:igual|parecida|asi|como es[ao]|del mismo estilo|distinta|diferente))?|(?:pon |ponme |quiero )?(?:mas|otras?) (?:canciones |cosas |temas |musica )?(?:de|del) (?:est[aeo]s?|es[aeo]s?|el|ella|ellos|ellas)(?: .*)?|" +
            "(?:pon |ponme |quiero )?(?:canciones |algo |musica )?(?:mas )?(?:como est[aeo]|parecid[ao]s? a .*)|(?:pon |ponme )?algo parecido|(?:pon |ponme )?mas de lo mismo|repite(?: la mezcla| esta| la cancion)?|(?:pon |ponme )?(?:un poco |algo |mucho )?mas (?:movid[ao]|animad[ao]|marcha|ritmo|energia|cana|caner[ao]|fuerte|rapid[ao]|tranquil[ao]|suave|calmad[ao]|lent[ao]|relajad[ao]|chill)|" +
            "(?:y )?(?:(?:que sea|hazla|ponla|hazlo|que la mezcla sea) )?(?:sin fin|infinita|sin parar)|que no (?:se acabe|pare).*|(?:despues|luego|a continuacion) .*|(?:nada|sin|menos|quita|quitame) .+)$")
        private val HABLA = Regex("^(?:si|no|vale|ok|okey|claro|venga|gracias|muchas gracias|hola|buenas|buenos dias|buenas (?:tardes|noches)|adios|hasta luego|que tal|como estas|jaja.*|te quiero|perfecto|genial|bien|mal)$")
        private val MIO = Regex("^(?:me llamo|mi nombre|llamame|vivo en|soy|trabajo|estudio|tengo \\d+ anos|mi cumple|recuerda|recuerdame|apunta|apuntate|memoriza|acuerdate|olvida|olvidate|borra|estoy|me siento|manana (?:tengo|es))(?: |$)")
        /** ¿Es algo que se le pide y vale la pena recordar? No lo son los mandos («pausa»), saludar, contarle cosas tuyas ni preguntarle por lo que recuerda. [q], sin tildes ni mayúsculas. */
        fun vale(q: String): Boolean {
            if (q.length < 3 || q.length > 160 || MANDO.matches(q) || SUELTA.matches(q) || HABLA.matches(q) || MIO.containsMatchIn(q)) return false
            val p = Pregunta.lee(q) { Cuando.busca(it) }; return p == null || p.que == Pregunta.Que.PON && p.extra != "pedido"   // («pon lo que te pedí»: si se apuntara, sería lo último que le pediste)
        }
    }
}

/** Algo que has hecho con Nova: [que], karaoke, remix, mezcla (de DJ) o mashup; [ids], sus canciones; [nota], la del karaoke. */
class Obra(val ts: Long, val que: String, val titulo: String, val ids: List<String>, val nota: Double = -1.0) {
    val clave: String get() = ts.toString().padStart(13, '0') + "-" + que
    fun guarda(): String = Json.str(linkedMapOf<String, Any?>("t" to titulo, "ids" to ids).also { if (nota >= 0) it["nota"] = nota })
    companion object {
        val TODAS = listOf("karaoke", "remix", "mezcla", "mashup")
        fun nombre(que: String): String = if (que == "mezcla") "mezcla de DJ" else que
        /** «un karaoke», «3 mezclas de DJ». */
        fun cuantas(que: String, n: Int): String = if (n == 1) (if (que == "mezcla") "una " else "un ") + nombre(que) else "$n " + when (que) { "mezcla" -> "mezclas de DJ"; "remix" -> "remixes"; else -> que + "s" }
        fun lee(k: String, v: String): Obra? {
            val m = Json.obj(Json.parseOr(v, null)) ?: return null; val ts = k.substringBefore('-').toLongOrNull() ?: return null
            return Obra(ts, k.substringAfter('-'), Json.s(m["t"]), (Json.list(m["ids"]) ?: emptyList()).map { Json.s(it) }, if (m["nota"] == null) -1.0 else Json.d(m["nota"]))
        }
    }
}
