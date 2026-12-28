package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import java.util.TreeMap

/*
 * 9.0 beta 3 · Tu historial, sin límite. Las escuchas se guardan todas en la base; en memoria están las de verdad de los últimos meses
 * (y tres mil como poco), y de los meses de antes, su resumen ([Mes]), que se hace una vez y se guarda. Así Órbita abre igual de rápido
 * con mil escuchas que con cien mil, y las cuentas de siempre salen de sumar meses. Sin nada de Android: pruebas/memoria.
 */

/** Dónde está guardado: la base del móvil ([Store]) o, en las pruebas, una de mentira. Las escuchas, por fecha: de la más antigua a la más nueva, de [a] a [b] sin contar el final. */
interface Archivo {
    fun escuchas(a: Long, b: Long): List<String>
    /** La última antes de [t]. */
    fun antesDe(t: Long): String?
    /** La fecha de la primera, sin contar las de antes de [desde] (0: no hay). */
    fun primera(desde: Long): Long
    /** La fecha de la que hace [k], contando desde la última (0: no hay tantas). */
    fun haceK(k: Int): Long
    fun cuantas(): Int
    fun apunta(v: String, ts: Long)
    fun quita(a: Long, b: Long): Int
    /** Quita las de esos momentos. */
    fun quita(ts: List<Long>): Int = ts.sumOf { quita(it, it + 1) }
    /** Los resúmenes guardados: su mes y lo que dicen. */
    fun resumenes(): List<Pair<String, String>>
    /** El de un solo mes (son largos: para uno no hace falta leerlos todos). */
    fun resumenDe(k: String): String? = resumenes().firstOrNull { it.first == k }?.second
    /** Guarda el resumen de un mes (o lo borra, con null). */
    fun resumen(k: String, v: String?)
}

/** Con la hora de dónde se cuentan los días y los meses: la de tu casa ([id]). Si el móvil lleva un mes seguido en otra ([otra], desde [desde]), te has mudado. */
data class Zona(val id: String, val otra: String, val desde: Long) {
    companion object {
        private const val MUDANZA = 30 * 86_400_000L
        fun elige(id: String, otra: String, desde: Long, movil: String, ahora: Long): Zona = when {
            id.isEmpty() || id == movil -> Zona(movil, "", 0)
            otra != movil -> Zona(id, movil, ahora)
            ahora - desde >= MUDANZA -> Zona(movil, "", 0)
            else -> Zona(id, otra, desde)
        }
    }
}

/**
 * [con]: lo que es hoy el aparato con el que se oía ([Aparatos.deCruda]). [quien]: cuál es hoy la canción, si ha cambiado de número ([Reconoce]). En
 * la base se guarda lo que se vio; si luego cambia lo que se sabe de un aparato o de una canción, basta con [rehaz].
 */
class Historial(private val db: Archivo, private val tz: TimeZone, private val ahora: () -> Long, private val clave: (String) -> String, private val con: (String) -> String = { it }, private val quien: (String) -> String = { it }) {
    companion object {
        /** Las que hay en memoria: las de este mes y los cuatro de antes, y como poco estas. */
        const val MESES = 4; const val VIVAS = 3000
        /** Lo de antes de 2020 es un móvil con el reloj sin poner: se guarda, pero no cuenta. */
        const val EPOCA = 1_577_836_800_000L
        private const val DIA = 86_400_000L
    }
    /** Los meses de antes ya cerrados: juntos por años, los segundos de cada uno y lo que va detrás de qué. */
    private class Cerrados { val anios = TreeMap<Int, Mes>(); val segs = TreeMap<String, Double>(); val detras = Detras() }

    private val vivas = ArrayList<Escucha>()
    private val abiertos = TreeMap<String, Mes>()
    private var cerrados = Cerrados()
    private val textos = HashMap<String, String>()
    private var antes: Escucha? = null
    /** Desde cuándo están en memoria las escuchas de verdad. */
    var desde = 0L; private set
    /** Todas las guardadas. */
    @Volatile var cuantas = 0; private set
    /** Si ya se cuenta también con los meses de antes ([abre]). */
    @Volatile var completo = false; private set
    /** Cambia cada vez que cambia algo: quien guarde una cuenta sabe así si sigue valiendo. */
    @Volatile var gen = 0
    /** Cambia cuando cambia algo de los meses cerrados (mientras se están haciendo, hay que empezar otra vez). */
    private var obra = 0
    private val cuentas = HashMap<String, Cuenta>(); private val anuales = HashMap<String, Anual>()

    private fun u(s: String): String = textos.getOrPut(s) { s }
    private fun lee(v: String): Escucha? = try { Json.obj(Json.parseOr(v, null))?.let { Escucha.from(it) }?.takeIf { it.ts >= EPOCA }?.let { sabida(it) } } catch (e: Exception) { null }
    private val cons = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun sabida(e: Escucha) = e.sabida(if (e.con.isEmpty()) "" else cons.getOrPut(e.con) { con(e.con) }, quien(e.id))
    /** (los nombres se repiten mil veces: uno solo para todas) */
    private fun lisa(e: Escucha) = Escucha(e.ts, u(e.id), e.sec, e.pct, e.skip, e.hour, e.dow, u(e.src), u(e.title), u(e.artist), e.net, u(e.con), e.el)

    // ---------------------------------------------------------------- abrir
    /** Lo primero, y deprisa: solo las últimas. Con lo de los meses de antes, [abre], cuando se pueda (en segundo plano). */
    @Synchronized fun carga() {
        val k = db.haceK(VIVAS); cuantas = db.cuantas()
        // (si no hay tantas, están todas)
        desde = if (k == 0L) EPOCA else maxOf(EPOCA, minOf(Meses.limites(Meses.mas(Meses.clave(ahora(), tz), -MESES), tz).first, Meses.limites(Meses.clave(k, tz), tz).first))
        vivas.clear(); textos.clear(); cons.clear(); cerrados = Cerrados(); obra++
        for (v in db.escuchas(desde, Long.MAX_VALUE)) vivas.add(lisa(lee(v) ?: continue))
        antes = if (k == 0L) null else db.antesDe(desde)?.let { lee(it) }
        abiertos.clear(); mesesDe(vivas, antes, abiertos)
        val p = db.primera(EPOCA); completo = p == 0L || p >= desde
        for ((c, _) in db.resumenes()) if (completo || c >= Meses.clave(desde, tz)) db.resumen(c, null)
        cambia()
    }
    private fun cambia() { gen++; cuentas.clear(); anuales.clear() }
    private fun mesesDe(l: List<Escucha>, a: Escucha?, m: TreeMap<String, Mes>) {
        var u = a; var hoy: Mes? = null
        for (e in l) { val x = hoy?.takeIf { e.ts >= it.a && e.ts < it.b } ?: Meses.clave(e.ts, tz).let { c -> m.getOrPut(c) { val (i, f) = Meses.limites(c, tz); Mes(c, i, f, tz) } }; hoy = x; x.suma(e, u); u = e }
    }

    /** Los meses de antes: lee sus resúmenes y hace los que falten. Tarda, y puede sonar música a la vez. Devuelve si ha cambiado algo. */
    fun abre(): Boolean {
        if (completo) return false
        while (true) {
            val v0: Int; val fin: Long; synchronized(this) { if (completo) return false; v0 = obra; fin = desde }
            val hechos = db.resumenes().toMap(); val todo = Cerrados(); val nombres = HashMap<String, String>(); var bien = true
            val p = db.primera(EPOCA)
            if (p != 0L && p < fin) {
                var c = Meses.clave(p, tz)
                while (true) {
                    val (a, b) = Meses.limites(c, tz); if (a >= fin) break
                    var m = hechos[c]?.let { try { Mes.lee(Json.obj(Json.parseOr(it, null)) ?: emptyMap(), tz, nombres) } catch (e: Exception) { null } }
                    if (m == null) {
                        val x = Mes(c, a, b, tz); var u = db.antesDe(a)?.let { lee(it) }
                        for (v in db.escuchas(a, b)) { val e = lee(v) ?: continue; x.suma(e, u); u = e }
                        // (si mientras tanto se ha borrado o ha llegado algo de esos meses, este resumen ya no vale)
                        bien = synchronized(this) { if (obra == v0) { db.resumen(c, Json.str(x.guarda())); true } else false }
                        if (!bien) break
                        m = x
                    }
                    todo.anios.getOrPut(c.substringBefore('-').toInt()) { Mes("", 0, 0, tz) }.junta(m); todo.segs[c] = m.sec; todo.detras.mete(m.pares)
                    c = Meses.mas(c, 1)
                }
            }
            if (bien) synchronized(this) { if (obra == v0) { cerrados = todo; completo = true; cambia(); return true } }
        }
    }
    /** Cuando las escuchas de la base han cambiado sin pasar por aquí (una copia que se recupera): todo otra vez. */
    fun rehaz() { synchronized(this) { obra++; for ((c, _) in db.resumenes()) db.resumen(c, null); carga() } }

    // ---------------------------------------------------------------- una escucha nueva, y olvidar
    @Synchronized fun suma(e0: Escucha) {
        val e = lisa(sabida(e0)); db.apunta(Json.str(e0.toMap()), e.ts); cuantas++
        if (e.ts < EPOCA) return
        if (e.ts < desde) { cierraDeNuevo(e.ts, e.ts + 1); cambia(); return }
        val ult = vivas.lastOrNull()
        if (ult == null || e.ts >= ult.ts) { vivas.add(e); mesesDe(listOf(e), ult ?: antes, abiertos) }
        else {   // (la apuntó el motor con la app dormida: a su sitio, y ese mes y el siguiente, otra vez)
            var i = vivas.size; while (i > 0 && vivas[i - 1].ts > e.ts) i--
            vivas.add(i, e); rehazAbiertos()
        }
        cambia()
    }
    private fun rehazAbiertos() { abiertos.clear(); mesesDe(vivas, antes, abiertos) }
    /** Los resúmenes de los meses de [a] a [b] ya no valen (ni la primera pareja del siguiente). */
    private fun cierraDeNuevo(a: Long, b: Long) {
        obra++; completo = false; val x = Meses.clave(maxOf(a, EPOCA), tz); val y = Meses.mas(Meses.clave(maxOf(b - 1, EPOCA), tz), 1)
        for ((c, _) in db.resumenes()) if (c >= x && c <= y) db.resumen(c, null)
        antes = db.antesDe(desde)?.let { lee(it) }
    }
    /** Borra las escuchas de un rato, y dice cuántas eran. */
    @Synchronized fun olvida(a: Long, b: Long): Int {
        val n = db.quita(a, b); if (n == 0) return 0
        cuantas -= n; vivas.removeAll { it.ts >= a && it.ts < b }
        if (a < desde) cierraDeNuevo(a, minOf(b, desde))
        rehazAbiertos(); cambia(); return n
    }
    /** Las de un rato, desde el principio y mes a mes (las de una costumbre pueden ser de cualquier año): las que borraría [olvida]. */
    fun todas(r: Rato): List<Escucha> {
        val l = ArrayList<Escucha>(); val p = db.primera(maxOf(r.a, EPOCA)); if (p == 0L) return l
        var c = Meses.clave(p, tz); val fin = minOf(r.b, ahora() + DIA)
        while (true) { val (a, b) = Meses.limites(c, tz); if (a >= fin) return l; for (v in db.escuchas(maxOf(a, r.a), minOf(b, r.b))) lee(v)?.let { if (r.vale(it)) l.add(it) }; c = Meses.mas(c, 1) }
    }
    /** Borra las de un rato, también las de una costumbre («lo del coche»), y dice cuántas eran. */
    fun olvida(r: Rato): Int {
        if (r.horas == null && r.dias == null && r.con.isEmpty()) return olvida(r.a, r.b)
        val l = todas(r).map { it.ts }; if (l.isEmpty()) return 0
        synchronized(this) {
            val n = db.quita(l.distinct()); val s = l.toHashSet(); cuantas -= n; vivas.removeAll { it.ts in s }
            if (l.first() < desde) cierraDeNuevo(l.first(), l.last { it < desde } + 1)
            rehazAbiertos(); cambia(); return n
        }
    }
    @Synchronized fun olvidaTodo() {
        obra++; db.quita(Long.MIN_VALUE, Long.MAX_VALUE); for ((c, _) in db.resumenes()) db.resumen(c, null)
        vivas.clear(); abiertos.clear(); textos.clear(); cerrados = Cerrados(); antes = null; cuantas = 0; desde = EPOCA; completo = true; cambia()
    }

    // ---------------------------------------------------------------- las cuentas
    /** Lo de los últimos [dias] días (0: desde siempre). */
    @Synchronized fun cuenta(dias: Int): Cuenta {
        val k = "$dias:${ahora() / 3_600_000}"; cuentas[k]?.let { return it }
        if (cuentas.size > 12) cuentas.clear()
        val c = if (dias <= 0) Meses.cuenta(cerrados.anios.values + abiertos.values, clave)
        else { val m = Mes("", 0, 0, tz); var u: Escucha? = null; for (e in ultimas(ahora() - dias * DIA)) { m.suma(e, u); u = e }; Meses.cuenta(listOf(m), clave) }
        cuentas[k] = c; return c
    }
    /** Las que hay en memoria: las tres mil últimas, como poco. */
    @Synchronized fun vivas(): List<Escucha> = ArrayList(vivas)
    /** Las de verdad desde un momento (las de antes de [desde], de la base). */
    @Synchronized fun ultimas(t: Long): List<Escucha> {
        if (t < desde && !(completo && cerrados.anios.isEmpty())) return db.escuchas(t, desde).mapNotNull { lee(it) } + vivas
        var i = vivas.size; while (i > 0 && vivas[i - 1].ts >= t) i--
        return ArrayList(vivas.subList(i, vivas.size))
    }
    /** Con qué has escuchado desde un momento, y cuántas veces (sin las que no llegaron a sonar). */
    fun conQue(t: Long): Map<String, Int> { val m = HashMap<String, Int>(); for (e in ultimas(t)) if (e.con.isNotEmpty() && e.vale) m[e.con] = (m[e.con] ?: 0) + 1; return m }
    /** Las de un rato. Las de una costumbre («en el coche», «los domingos»), las del último año. */
    fun en(r: Rato): List<Escucha> {
        val a = if (r.siempre) ahora() - 365 * DIA else r.a; val lim: Long; val v: List<Escucha>
        synchronized(this) { lim = desde; v = if (r.b > lim) vivas.filter { it.ts >= a && r.vale(it) } else emptyList() }
        return (if (a < lim) db.escuchas(a, minOf(r.b, lim)).mapNotNull { lee(it) }.filter { r.vale(it) } else emptyList()) + v
    }
    @Synchronized fun anio(y: Int): Anual {
        anuales["$y"]?.let { return it }
        val ab = abiertos.values.filter { it.clave.startsWith("$y-") }
        return Meses.anual(listOfNotNull(cerrados.anios[y]) + ab, { i -> val c = Meses.mas("$y-01", i); (cerrados.segs[c] ?: 0.0) + (abiertos[c]?.sec ?: 0.0) }, clave).also { anuales["$y"] = it }
    }
    /** Cuántos días seguidos llevas con música (si hoy todavía no, hasta ayer). */
    @Synchronized fun racha(): Int {
        val c = Calendar.getInstance(tz); var d = Meses.dia(ahora(), c); var n = 0
        fun hay(k: Long) = abiertos.values.any { it.dias.containsKey(k) } || cerrados.anios.values.any { it.dias.containsKey(k) }
        if (!hay(d)) d--; while (hay(d)) { n++; d-- }
        return n
    }
    /** La primera canción tuya que sonó. */
    @Synchronized fun estreno(): Escucha? = (cerrados.anios.values + abiertos.values).mapNotNull { it.estreno }.minByOrNull { it.ts }
    /** Un mes suelto, «2026-07» (null: no hay nada de ese mes). */
    fun mes(c: String): Mes? { synchronized(this) { abiertos[c]?.let { return it } }; return db.resumenDe(c)?.let { Mes.lee(Json.obj(Json.parseOr(it, null)) ?: emptyMap(), tz) }?.takeIf { it.n > 0 } }
    /** Las cuentas de un mes suelto (null: no hay nada de ese mes). */
    fun delMes(c: String): Cuenta? { val m = mes(c) ?: return null; return synchronized(this) { Meses.cuenta(listOf(m), clave) } }
    /** Los segundos de música de un día, por su número ([Meses.dia]). */
    @Synchronized fun segDia(k: Long): Double = abiertos.values.sumOf { it.dias[k]?.sec ?: 0.0 } + cerrados.anios.values.sumOf { it.dias[k]?.sec ?: 0.0 }
    /** Los meses con escuchas, del primero al último. */
    @Synchronized fun meses(): List<String> = (cerrados.segs.keys + abiertos.keys).toList()
    /** Los segundos de música de cada uno. */
    @Synchronized fun segs(): Map<String, Double> = TreeMap(cerrados.segs).also { for ((c, x) in abiertos) it[c] = (it[c] ?: 0.0) + x.sec }

    // ---------------------------------------------------------------- lo que pones detrás de qué
    /** Lo bien que va [b] detrás de [a]: suma uno cada vez que la escuchaste entera, y resta cuando la saltaste. */
    @Synchronized fun detras(a: String, b: String): Double { val k = "$a>$b"; return cerrados.detras.valor(a, b) + abiertos.values.sumOf { it.pares[k] ?: 0.0 } }
    /** Lo que sueles poner detrás de [a], de más a menos. */
    @Synchronized fun tras(a: String): List<Pair<String, Double>> {
        val m = HashMap(cerrados.detras.tras(a)); val ini = "$a>"
        for (x in abiertos.values) for ((k, v) in x.pares) if (k.startsWith(ini)) { val b = k.substring(ini.length); m[b] = (m[b] ?: 0.0) + v }
        return m.entries.filter { it.value > 0.1 }.sortedByDescending { it.value }.map { it.key to it.value }
    }
    /** La pareja que más se repite. */
    @Synchronized fun mejorPar(): Triple<String, String, Double>? {
        var x = cerrados.detras.mejor()?.let { (a, b, _) -> Triple(a, b, detras(a, b)) }
        val m = HashMap<String, Double>(); for (z in abiertos.values) for ((k, v) in z.pares) m[k] = (m[k] ?: 0.0) + v
        // (las de ahora, sumando lo de antes: basta mirar las que podrían ganar)
        for ((k, _) in m) { val i = k.indexOf('>'); val a = k.substring(0, i); val b = k.substring(i + 1); val v = detras(a, b); if (x == null || v > x.third) x = Triple(a, b, v) }
        return x
    }
}
