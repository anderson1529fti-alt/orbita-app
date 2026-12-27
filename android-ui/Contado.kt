package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone

/*
 * 9.0 beta 3 · Lo que le cuentas a Nova («vivo en Lima», «mi hermana se llama Ana», «el sábado me voy de viaje») y el diario de vuestras
 * charlas (de qué hablasteis cada día), sin límite: cada cosa y cada día van en su sitio de la base del móvil, así que apuntar algo no
 * vuelve a guardar todo lo demás. Sin nada de Android: pruebas/memoria.
 *
 * Un dato: id, k (de qué es: vive, trabajo, cumple… o «dato»), t (como se lee), v (lo que vale), ts (cuándo lo dijiste) y, si es algo
 * con fecha, dia (su medianoche), que (lo que pasa, con tus palabras) y cl (de qué clase: suerte, viaje…).
 */
class Contado(private val norma: (String) -> String, private val escribe: (almacen: String, clave: String, v: String?) -> Unit) {
    /** Del más viejo al más nuevo. Nunca se cambian por dentro: quien los está leyendo tiene los suyos. */
    @Volatile var datos: List<Map<String, Any?>> = emptyList(); private set
    /** Un apunte por día con charla (d: 2026-12-23, n: cuántas veces, t: de qué), del primero al último. */
    @Volatile var dias: List<Map<String, Any?>> = emptyList(); private set

    private fun id(m: Map<String, Any?>) = Json.s(m["id"])
    private fun ts(m: Map<String, Any?>) = Json.l(m["ts"])
    private fun guarda(m: Map<String, Any?>) = escribe("saber", id(m), Json.str(m))
    /** (dos cosas dichas a la vez no pueden llamarse igual: borrar una borraría las dos) */
    private fun libre(ts: Long, de: Collection<Map<String, Any?>>): String { val ya = de.mapTo(HashSet()) { id(it) }; var n = ts; while ("s$n" in ya) n++; return "s$n" }
    private fun mismo(a: Map<String, Any?>, b: Map<String, Any?>): Boolean {
        val k = Json.s(a["k"]).ifEmpty { "dato" }; if (k != Json.s(b["k"]).ifEmpty { "dato" }) return false
        // (lo de un tipo —dónde vives, de qué trabajas…— es uno; lo demás, si dice lo mismo y del mismo día)
        return if (k == "favorita") quien(a) == quien(b) else k != "dato" || norma(Json.s(a["t"])) == norma(Json.s(b["t"])) && Json.l(a["dia"]) == Json.l(b["dia"])
    }
    /** («tu canción favorita» y «tu artista favorito» son dos cosas) */
    private fun quien(m: Map<String, Any?>) = norma(Json.s(m["t"])).substringBefore(" es ")

    /** Lo guardado (viene como sea). */
    @Synchronized fun carga(datos: Iterable<Map<String, Any?>>, dias: Iterable<Map<String, Any?>>) {
        this.datos = datos.filter { id(it).isNotEmpty() }.sortedWith(compareBy({ ts(it) }, { id(it).length }, { id(it) })); this.dias = dias.filter { Json.s(it["d"]).isNotEmpty() }.sortedBy { Json.s(it["d"]) }
    }

    /** Lo de una copia, o lo que hasta la 9.0 beta 2 iba en los ajustes, junto a lo que ya hay. Devuelve cuánto era nuevo o ha cambiado. */
    @Synchronized fun junta(datos: Iterable<Map<String, Any?>>, dias: Iterable<Map<String, Any?>>): Int {
        var n = 0; val l = ArrayList(this.datos)
        for (x in datos) {
            if (Json.s(x["t"]).isEmpty()) continue; val i = l.indexOfFirst { mismo(it, x) }
            if (i >= 0) { if (ts(x) <= ts(l[i])) continue; escribe("saber", id(l[i]), null); l.removeAt(i) }
            val m = LinkedHashMap(x); if (id(m).isEmpty() || l.any { id(it) == id(m) }) m["id"] = libre(ts(m), l)
            l.add(m); guarda(m); n++
        }
        this.datos = l.sortedWith(compareBy({ ts(it) }, { id(it).length }, { id(it) }))
        val d = LinkedHashMap<String, Map<String, Any?>>(); for (x in this.dias) d[Json.s(x["d"])] = x
        for (x in dias) {
            val k = Json.s(x["d"]); if (k.isEmpty()) continue; val a = d[k]
            val m = if (a == null) LinkedHashMap(x) else linkedMapOf<String, Any?>("d" to k, "n" to maxOf(Json.d(a["n"]).toInt(), Json.d(x["n"]).toInt()), "t" to temas(a["t"], Json.list(x["t"])?.map { Json.s(it) } ?: emptyList()))
            if (a != null && Json.str(a) == Json.str(m)) continue
            d[k] = m; escribe("diario", k, Json.str(m)); n++
        }
        this.dias = d.values.sortedBy { Json.s(it["d"]) }
        return n
    }

    /** Apunta algo que le cuentas; null si no dice nada. */
    @Synchronized fun pon(texto: String, tipo: String = "dato", valor: String = "", ts: Long, cita: Citas.Cita? = null): Map<String, Any?>? {
        val t = limpio(texto); if (t.none { it.isLetterOrDigit() } && valor.isEmpty()) return null
        val m = linkedMapOf<String, Any?>("id" to libre(ts, datos), "k" to tipo, "t" to t, "v" to valor.ifEmpty { null }, "ts" to ts)
        if (cita != null) { m["dia"] = cita.dia; m["que"] = cita.que; m["cl"] = cita.tipo }
        for (x in datos) if (mismo(x, m)) escribe("saber", id(x), null)
        datos = datos.filter { !mismo(it, m) } + m; guarda(m); return m
    }
    private fun limpio(s: String) = s.replace(Regex("\\s+"), " ").trim().trimEnd('.', ',', ';', ' ').take(300)
    /** Cambiado a mano, ya es lo que tú escribes: un dato suelto (con su fecha, si la tenía). En blanco, se borra. */
    @Synchronized fun cambia(id: String, texto: String) {
        val t = limpio(texto); if (t.isEmpty()) { quita(id); return }
        val a = datos.firstOrNull { id(it) == id } ?: return; val m = linkedMapOf<String, Any?>("id" to id, "k" to "dato", "t" to t, "ts" to a["ts"])
        if (a["dia"] != null) { m["dia"] = a["dia"]; m["que"] = t.replaceFirstChar { it.lowercase() }; m["cl"] = a["cl"] }
        datos = datos.map { if (id(it) == id) m else it }; guarda(m)
    }
    @Synchronized fun quita(id: String) { if (datos.none { id(it) == id }) return; datos = datos.filter { id(it) != id }; escribe("saber", id, null) }
    @Synchronized fun olvida() { for (x in datos) escribe("saber", id(x), null); datos = emptyList() }
    /** El dato del que habla «olvida que vivo en Lima» ([k], ya sin tildes ni mayúsculas): el último que lo dice. */
    fun cual(k: String): Map<String, Any?>? = if (k.isEmpty()) null else datos.lastOrNull { x -> val t = norma(Json.s(x["t"])); val v = norma(Json.s(x["v"])); t.contains(k) || k.length >= 4 && k.contains(t) || v.isNotEmpty() && " $k ".contains(" $v ") }

    // ---------------------------------------------------------------- el diario
    /** Hoy ([dia]) se ha hablado, y de esto. */
    @Synchronized fun habla(dia: String, de: List<String>) {
        val u = dias.lastOrNull(); val mismo = u != null && Json.s(u["d"]) == dia
        val m = linkedMapOf<String, Any?>("d" to dia, "n" to (if (mismo) Json.d(u!!["n"]).toInt() else 0) + 1, "t" to temas(if (mismo) u!!["t"] else null, de))
        dias = if (mismo) dias.dropLast(1) + m else (dias + m).let { if (u != null && Json.s(u["d"]) > dia) it.sortedBy { x -> Json.s(x["d"]) } else it }
        escribe("diario", dia, Json.str(m))
    }
    /** (sin repetir el mismo tema con otra forma: «trabajo» y «trabajar») */
    private fun temas(a: Any?, de: List<String>): List<String> {
        val l = LinkedHashSet((Json.list(a) ?: emptyList()).map { Json.s(it) }); for (x in de) if (l.size < 14 && l.none { it.take(5) == x.take(5) && minOf(it.length, x.length) >= 5 }) l.add(x); return l.toList()
    }
    @Synchronized fun quitaDia(dia: String) { if (dias.none { Json.s(it["d"]) == dia }) return; dias = dias.filter { Json.s(it["d"]) != dia }; escribe("diario", dia, null) }
    @Synchronized fun quitaDias() { for (x in dias) escribe("diario", Json.s(x["d"]), null); dias = emptyList() }

    // ---------------------------------------------------------------- lo que viene a cuento
    /**
     * Los [n] datos que ayudan a contestar a [q] (sin tildes ni mayúsculas), del más viejo al más nuevo: los que hablan de lo mismo, aunque
     * sean de hace años; quién eres (dónde vives, de qué trabajas…), lo que está por llegar y lo último que has contado.
     */
    fun elige(q: String, n: Int, ahora: Long, tz: TimeZone): List<Map<String, Any?>> {
        val l = datos; if (l.size <= n && l.none { it["dia"] != null }) return l
        val dice = raices(q); val hoy = Citas.medianoche(ahora, tz)
        val v = l.mapIndexed { i, x ->
            val comun = raices(norma(Json.s(x["t"]) + " " + Json.s(x["v"]))).count { it in dice }; val dia = Json.l(x["dia"]); val falta = if (dia == 0L) 0L else (dia - hoy) / 864e5.toLong()
            var p = comun * 10.0 + (if (Json.s(x["k"]) != "dato") 4.0 else 0.0) + 2.0 * (i + 1) / l.size
            if (dia != 0L) { if (falta in 0..14) p += 5.0 else if (comun == 0) p = -1.0 }
            i to p
        }
        return v.filter { it.second >= 0 }.sortedByDescending { it.second }.take(n).map { it.first }.sorted().map { l[it] }
    }
    private fun raices(s: String): Set<String> = s.split(" ").filter { it.length >= 4 && it !in VACIAS }.mapTo(HashSet()) { it.take(5) }

    companion object {
        private val VACIAS = setOf("como", "cual", "cuando", "donde", "para", "porque", "pero", "esta", "este", "esto", "esos", "esas", "tengo", "tiene", "tienes", "llama", "llamo", "llamas", "sabes", "dime", "cosa", "algo", "todo", "todos", "nada", "mucho", "muchas", "gusta", "favorita", "favorito")
        private val MES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
        private val DIA = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
        /** «3 de octubre». */
        fun diaMes(dia: Long, tz: TimeZone): String = Calendar.getInstance(tz).let { it.timeInMillis = dia; "${it.get(Calendar.DAY_OF_MONTH)} de ${MES[it.get(Calendar.MONTH)]}" }
        fun semana(dia: Long, tz: TimeZone): String = DIA[Calendar.getInstance(tz).let { it.timeInMillis = dia; it.get(Calendar.DAY_OF_WEEK) } - 1]
        private const val CERCA = 270   // (nueve meses: hasta ahí no hay duda de qué enero es)
        /** Un día, dicho desde hoy: «hoy», «mañana», «el viernes», «el 3 de enero» y, si cae lejos, «el 3 de enero de 2028». */
        fun fecha(dia: Long, ahora: Long, tz: TimeZone): String {
            val c = Calendar.getInstance(tz); c.timeInMillis = dia; val falta = Math.round((dia - Citas.medianoche(ahora, tz)) / 864e5).toInt()
            return when (falta) { 0 -> "hoy"; 1 -> "mañana"; -1 -> "ayer"; in 2..6 -> "el " + semana(dia, tz); else -> "el " + diaMes(dia, tz) + (if (falta in -CERCA..CERCA) "" else " de ${c.get(Calendar.YEAR)}") }
        }
    }
}
