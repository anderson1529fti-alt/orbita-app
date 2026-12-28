package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import java.util.TreeMap

/*
 * 9.0 beta 3 · La memoria de lo que escuchas, sin límite y sin que pese (sin nada de Android: se prueba en el ordenador, en
 * pruebas/memoria). Todas las escuchas se guardan para siempre en la base; aquí cada mes se queda en un resumen con lo que hace falta
 * para «Tú», «Tu año» y lo que Nova aprende, y sumando meses sale lo mismo que mirándolas todas una por una. Un resumen se puede
 * volver a hacer siempre (sale de las escuchas): si cambia su forma, se cambia [Mes.V] y se rehacen solos.
 */

/** Una escucha: cuánto sonó, si se saltó, a qué hora y de dónde venía; y, desde la 9.0 beta 3, con qué se oía ([con]) y si la elegiste tú ([el]). */
class Escucha(val ts: Long, val id: String, val sec: Double, val pct: Double, val skip: Boolean, val hour: Int, val dow: Int, val src: String,
              val title: String, val artist: String, val net: Boolean, val con: String = "", val el: Boolean = false) {
    /** Cuenta como puesta: al menos medio minuto o media canción. */
    val vale: Boolean get() = sec >= 30 || pct >= 0.5
    val yt: Boolean get() = id.startsWith("yt:")
    /** La misma, con lo que se sabe hoy: con qué se oía ([c]) y cuál es la canción ([i]). */
    fun sabida(c: String, i: String): Escucha = if (c == con && i == id) this else Escucha(ts, i, sec, pct, skip, hour, dow, src, title, artist, net, c, el)
    fun toMap(): Map<String, Any?> = linkedMapOf<String, Any?>("ts" to ts, "id" to id, "sec" to Math.round(sec), "pct" to pct, "skip" to skip, "hour" to hour, "dow" to dow,
        "src" to src, "title" to title, "artist" to artist, "net" to net).also { if (con.isNotEmpty()) it["con"] = con; if (el) it["el"] = true }

    companion object {
        fun from(m: Map<String, Any?>): Escucha? {
            val ts = Json.l(m["ts"]); val id = Json.s(m["id"]); if (ts == 0L || id.isEmpty()) return null
            return Escucha(ts, id, Json.d(m["sec"]), Json.d(m["pct"]), Json.b(m["skip"]), Json.l(m["hour"]).toInt().coerceIn(0, 23), Json.l(m["dow"]).toInt().coerceIn(0, 6), Json.s(m["src"]),
                Acentos.lee(Json.s(m["title"])), Acentos.lee(Json.s(m["artist"])), Json.b(m["net"]), Json.s(m["con"]), Json.b(m["el"]))
        }
    }
}

/** Con qué se escucha. */
object Con {
    const val AURICULARES = "auriculares"; const val COCHE = "coche"; const val ALTAVOZ = "altavoz"; const val MOVIL = "movil"
    val TODOS = listOf(AURICULARES, COCHE, ALTAVOZ, MOVIL)
}

/** Lo que se sabe de una canción en un rato (un mes, siempre…): segundos, veces, saltos, la primera y la última vez, el día que más y con qué. */
class DeCancion(val id: String, var title: String, var artist: String, val net: Boolean) {
    var sec = 0.0; var plays = 0; var skips = 0; var first = 0L; var last = 0L
    /** El día que más veces sonó: cuántas, y a qué hora empezó. */
    var tope = 0; var topeTs = 0L
    /** Cuántas veces con cada cosa de [Con.TODOS]. */
    var con: IntArray? = null
    /** Una canción de siempre, sumando otro rato. */
    fun junta(o: DeCancion) {
        if (o.last >= last) { title = o.title; artist = o.artist; last = o.last }
        if (first == 0L || (o.first != 0L && o.first < first)) first = o.first
        sec += o.sec; plays += o.plays; skips += o.skips
        if (o.tope > tope || (o.tope == tope && o.topeTs < topeTs)) { tope = o.tope; topeTs = o.topeTs }
        o.con?.let { c -> val m = con ?: IntArray(c.size).also { con = it }; for (i in c.indices) m[i] += c[i] }
    }
}
class DeArtista(val key: String, val name: String) { var sec = 0.0; var plays = 0; val songs = HashSet<String>() }

/** Las cuentas de un rato: lo que se enseña en «Tú» y mira Nova. [tracks]: las que cuentan, de más a menos; [all]: todas. */
class Cuenta(val n: Int, val sec: Double, val plays: Int, val skips: Int, val radioSec: Double, val tracks: List<DeCancion>, val artists: List<DeArtista>,
             val hours: DoubleArray, val dows: DoubleArray, val days: Int, val first: Long, val all: List<DeCancion>)

/** El resumen de un mes, [clave] «2026-07» (o de cualquier rato): las escuchas de [a] a [b], sin contar esta. */
class Mes(val clave: String, val a: Long, val b: Long, private val tz: TimeZone = TimeZone.getDefault()) {
    class Dia(val ts: Long) { var sec = 0.0 }
    var n = 0; var sec = 0.0; var plays = 0; var skips = 0
    /** Lo de internet (radios y vídeos), y de eso los vídeos de YouTube; [nova], lo que eligió Nova. */
    var netSec = 0.0; var ytSec = 0.0; var ytPlays = 0; var novaSec = 0.0
    val hours = DoubleArray(24); val dows = DoubleArray(7)
    val dias = TreeMap<Long, Dia>()
    val canciones = LinkedHashMap<String, DeCancion>()
    val pares = HashMap<String, Double>()
    var first = 0L
    /** La primera canción puesta de verdad (también de YouTube), y la primera tuya que sonó. */
    var primera: Escucha? = null; var estreno: Escucha? = null
    private val hoy = HashMap<String, Int>(); private var hoyI = Long.MIN_VALUE; private val hoyTs = HashMap<String, Long>()
    private val cal = Calendar.getInstance(tz)

    /** Suma una escucha (en orden, de la más antigua a la más nueva); [antes], la que sonó antes que ella. */
    fun suma(e: Escucha, antes: Escucha?) {
        n++; sec += e.sec; hours[e.hour] += e.sec; dows[e.dow] += e.sec; if (first == 0L) first = e.ts
        val di = Meses.dia(e.ts, cal); dias.getOrPut(di) { Dia(e.ts) }.sec += e.sec
        if (e.src in Meses.DE_NOVA) novaSec += e.sec
        if (e.net) { netSec += e.sec; if (!e.yt) return; ytSec += e.sec } else if (estreno == null) estreno = e
        if (e.vale) { if (e.net) ytPlays++ else plays++; if (primera == null) primera = e }
        if (e.skip && !e.net) skips++
        val c = canciones.getOrPut(e.id) { DeCancion(e.id, e.title, e.artist, e.net) }
        c.sec += e.sec; if (e.skip) c.skips++; if (c.first == 0L) c.first = e.ts; c.last = e.ts; c.title = e.title; c.artist = e.artist
        if (e.vale) {
            c.plays++
            if (di != hoyI) { hoy.clear(); hoyTs.clear(); hoyI = di }
            val k = (hoy[e.id] ?: 0) + 1; hoy[e.id] = k; val t0 = hoyTs.getOrPut(e.id) { e.ts }; if (k > c.tope) { c.tope = k; c.topeTs = t0 }
            val i = Con.TODOS.indexOf(e.con); if (i >= 0) { val m = c.con ?: IntArray(Con.TODOS.size).also { c.con = it }; m[i]++ }
        }
        Meses.par(antes, e)?.let { (k, v) -> pares[k] = (pares[k] ?: 0.0) + v }
    }

    /** Suma otro mes entero (para juntar años; las parejas van aparte, en [Detras]). */
    fun junta(o: Mes) {
        if (o.n == 0) return
        n += o.n; sec += o.sec; plays += o.plays; skips += o.skips; netSec += o.netSec; ytSec += o.ytSec; ytPlays += o.ytPlays; novaSec += o.novaSec
        for (i in 0 until 24) hours[i] += o.hours[i]; for (i in 0 until 7) dows[i] += o.dows[i]
        for ((k, d) in o.dias) { val x = dias[k]; if (x == null) dias[k] = Dia(d.ts).also { it.sec = d.sec } else x.sec += d.sec }
        for (c in o.canciones.values) canciones.getOrPut(c.id) { DeCancion(c.id, c.title, c.artist, c.net) }.junta(c)
        if (first == 0L || o.first < first) first = o.first
        o.primera?.let { p -> if (primera.let { it == null || p.ts < it.ts }) primera = p }; o.estreno?.let { p -> if (estreno.let { it == null || p.ts < it.ts }) estreno = p }
    }

    fun guarda(): Map<String, Any?> {
        val ix = HashMap<String, Int>(); for (id in canciones.keys) ix[id] = ix.size
        fun c1(x: Double) = Math.round(x * 100) / 100.0
        return linkedMapOf("v" to V, "k" to clave, "a" to a, "b" to b, "n" to n, "sec" to c1(sec), "pl" to plays, "sk" to skips, "net" to c1(netSec), "yt" to c1(ytSec), "ytp" to ytPlays, "nova" to c1(novaSec),
            "h" to hours.map { c1(it) }, "d" to dows.map { c1(it) }, "f" to first - a, "dias" to dias.values.map { listOf(it.ts - a, c1(it.sec)) },
            "c" to canciones.values.map { c -> listOf(c.id, c.title, c.artist, if (c.net) 1 else 0, c1(c.sec), c.plays, c.skips, c.first - a, c.last - a, c.tope, if (c.tope > 0) c.topeTs - a else 0) + (c.con?.toList() ?: emptyList()) },
            "p" to pares.entries.mapNotNull { (k, v) -> val i = k.indexOf('>'); val x = ix[k.substring(0, i)]; val y = ix[k.substring(i + 1)]; if (y == null) null else listOf(x ?: k.substring(0, i), y, Math.round(v * 10)) },
            "pri" to primera?.toMap(), "est" to estreno?.toMap())
    }

    companion object {
        /** La forma de lo que se guarda: si cambia, los resúmenes se rehacen. */
        const val V = 1
        fun lee(m: Map<String, Any?>, tz: TimeZone = TimeZone.getDefault(), textos: HashMap<String, String>? = null): Mes? {
            if (Json.l(m["v"]).toInt() != V) return null
            // (los nombres se repiten de un mes a otro: uno solo para todos)
            fun u(s: String): String = textos?.getOrPut(s) { s } ?: s
            val a = Json.l(m["a"]); val o = Mes(Json.s(m["k"]), a, Json.l(m["b"]), tz)
            o.n = Json.l(m["n"]).toInt(); o.sec = Json.d(m["sec"]); o.plays = Json.l(m["pl"]).toInt(); o.skips = Json.l(m["sk"]).toInt()
            o.netSec = Json.d(m["net"]); o.ytSec = Json.d(m["yt"]); o.ytPlays = Json.l(m["ytp"]).toInt(); o.novaSec = Json.d(m["nova"])
            Json.list(m["h"])?.forEachIndexed { i, x -> if (i < 24) o.hours[i] = Json.d(x) }; Json.list(m["d"])?.forEachIndexed { i, x -> if (i < 7) o.dows[i] = Json.d(x) }
            o.first = if (o.n > 0) a + Json.l(m["f"]) else 0L
            val cal = Calendar.getInstance(tz)
            for (x in Json.list(m["dias"]) ?: emptyList()) { val l = Json.list(x) ?: continue; val ts = a + Json.l(l[0]); o.dias.getOrPut(Meses.dia(ts, cal)) { Dia(ts) }.sec += Json.d(l[1]) }
            val ids = ArrayList<String>()
            for (x in Json.list(m["c"]) ?: emptyList()) {
                val l = Json.list(x) ?: return null; if (l.size < 11) return null
                val c = DeCancion(u(Json.s(l[0])), u(Json.s(l[1])), u(Json.s(l[2])), Json.l(l[3]) == 1L); ids.add(c.id)
                c.sec = Json.d(l[4]); c.plays = Json.l(l[5]).toInt(); c.skips = Json.l(l[6]).toInt(); c.first = a + Json.l(l[7]); c.last = a + Json.l(l[8]); c.tope = Json.l(l[9]).toInt(); if (c.tope > 0) c.topeTs = a + Json.l(l[10])
                if (l.size >= 11 + Con.TODOS.size) c.con = IntArray(Con.TODOS.size) { Json.l(l[11 + it]).toInt() }
                o.canciones[c.id] = c
            }
            for (x in Json.list(m["p"]) ?: emptyList()) {
                val l = Json.list(x) ?: continue; val de = (l[0] as? String) ?: ids.getOrNull(Json.l(l[0]).toInt()) ?: continue; val y = ids.getOrNull(Json.l(l[1]).toInt()) ?: continue
                o.pares["$de>$y"] = Json.d(l[2]) / 10
            }
            o.primera = Json.obj(m["pri"])?.let { Escucha.from(it) }; o.estreno = Json.obj(m["est"])?.let { Escucha.from(it) }
            return o
        }
    }
}

/** Días seguidos con música: cuántos, y el primero y el último. */
class Racha(val n: Int, val from: Long, val to: Long)

/** «Tu año»: lo de un año entero, también los vídeos de YouTube. [months]: segundos de cada mes; [obs]: la que más veces sonó en un día (tres como poco). */
class Anual(val sec: Double, val plays: Int, val radioSec: Double, val novaSec: Double, val tracks: List<DeCancion>, val artists: List<DeArtista>, val months: DoubleArray,
            val hours: DoubleArray, val dows: DoubleArray, val nDays: Int, val racha: Racha, val bigDay: Mes.Dia?, val obs: DeCancion?, val first: Escucha?)

/** Lo que pones detrás de cada canción, en poco sitio (son miles de parejas): cada una es dos números y lo bien que van. */
class Detras {
    private val num = HashMap<String, Int>(); private val ids = ArrayList<String>()
    private var k = LongArray(256); private var v = FloatArray(256); private var n = 0; private var lista = true
    private fun de(id: String): Int = num.getOrPut(id) { ids.add(id); ids.size - 1 }
    fun mete(pares: Map<String, Double>) {
        for ((x, y) in pares) {
            val i = x.indexOf('>'); if (i <= 0) continue
            if (n == k.size) { k = k.copyOf(n * 2); v = v.copyOf(n * 2) }
            k[n] = (de(x.substring(0, i)).toLong() shl 32) or de(x.substring(i + 1)).toLong(); v[n] = y.toFloat(); n++
        }
        lista = false
    }
    /** Ordenadas y sin repetir (la misma pareja sale en varios meses). */
    private fun ordena() {
        if (lista) return
        val o = (0 until n).sortedBy { k[it] }; val k2 = LongArray(n); val v2 = FloatArray(n); var m = 0
        for (i in o) { if (m > 0 && k2[m - 1] == k[i]) v2[m - 1] += v[i] else { k2[m] = k[i]; v2[m] = v[i]; m++ } }
        k = k2.copyOf(maxOf(1, m)); v = v2.copyOf(maxOf(1, m)); n = m; lista = true
    }
    private fun lugar(x: Long): Int { val i = java.util.Arrays.binarySearch(k, 0, n, x); return if (i < 0) -i - 1 else i }
    @Synchronized fun valor(a: String, b: String): Double { ordena(); val x = num[a] ?: return 0.0; val y = num[b] ?: return 0.0; val q = (x.toLong() shl 32) or y.toLong(); val i = lugar(q); return if (i < n && k[i] == q) v[i].toDouble() else 0.0 }
    @Synchronized fun tras(a: String): Map<String, Double> { ordena(); val x = num[a] ?: return emptyMap(); var i = lugar(x.toLong() shl 32); val m = HashMap<String, Double>(); while (i < n && (k[i] shr 32).toInt() == x) { m[ids[(k[i] and 0xffffffffL).toInt()]] = v[i].toDouble(); i++ }; return m }
    /** La que mejor va, y con cuánto. */
    @Synchronized fun mejor(): Triple<String, String, Double>? { ordena(); val i = (0 until n).maxByOrNull { v[it] } ?: return null; return Triple(ids[(k[i] shr 32).toInt()], ids[(k[i] and 0xffffffffL).toInt()], v[i].toDouble()) }
}

object Meses {
    /** De dónde viene lo que elige Nova. */
    val DE_NOVA = setOf("daily", "mix", "ai", "nova", "radio", "noche")

    /** El mes de un momento: «2026-07». */
    fun clave(ts: Long, tz: TimeZone = TimeZone.getDefault()): String { val c = Calendar.getInstance(tz); c.timeInMillis = ts; val m = c.get(Calendar.MONTH) + 1; return "${c.get(Calendar.YEAR)}-${if (m < 10) "0" else ""}$m" }
    /** Desde cuándo y hasta cuándo va un mes (sin contar el final). */
    fun limites(clave: String, tz: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val y = clave.substringBefore('-').toInt(); val m = clave.substringAfter('-').toInt() - 1; val c = Calendar.getInstance(tz)
        c.clear(); c.set(y, m, 1); val a = c.timeInMillis; c.add(Calendar.MONTH, 1); return a to c.timeInMillis
    }
    /** El mes que va [n] después (o antes, si es negativo). */
    fun mas(clave: String, n: Int): String { val t = clave.substringBefore('-').toInt() * 12 + clave.substringAfter('-').toInt() - 1 + n; val m = t % 12 + 1; return "${t / 12}-${if (m < 10) "0" else ""}$m" }
    /** El número del día de un momento (los días seguidos van de uno en uno). */
    fun dia(ts: Long, c: Calendar): Long {
        c.timeInMillis = ts; c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return Math.floorDiv(c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET), 86_400_000L)
    }
    /** Lo que dice [b] de ir detrás de [a]: que casan (la escuchaste casi entera; si la elegiste tú, dice más que si vino sola) o que no (la saltaste). */
    fun par(a: Escucha?, b: Escucha): Pair<String, Double>? {
        if (a == null || a.net || b.net || a.id == b.id || b.ts - a.ts > 25 * 60000) return null
        val good = !b.skip && (b.pct >= 0.6 || b.sec >= 90); if (!good && !b.skip) return null
        return a.id + ">" + b.id to (if (!good) -1.2 else if (b.el) 1.4 else 1.0)
    }
    fun pares(ms: Iterable<Mes>): HashMap<String, Double> { val m = HashMap<String, Double>(); for (x in ms) for ((k, v) in x.pares) m[k] = (m[k] ?: 0.0) + v; return m }

    /** Las cuentas de varios meses juntos: lo mismo que mirando todas sus escuchas una por una. [clave], el nombre de un artista sin tildes ni mayúsculas. */
    fun cuenta(ms: Iterable<Mes>, clave: (String) -> String): Cuenta {
        var n = 0; var sec = 0.0; var plays = 0; var skips = 0; var net = 0.0; var days = 0; var first = 0L
        val hours = DoubleArray(24); val dows = DoubleArray(7); val tr = LinkedHashMap<String, DeCancion>(); val ar = LinkedHashMap<String, DeArtista>()
        for (m in ms) {
            if (m.n == 0) continue
            n += m.n; sec += m.sec; plays += m.plays; skips += m.skips; net += m.netSec; days += m.dias.size; if (first == 0L || m.first < first) first = m.first
            for (i in 0 until 24) hours[i] += m.hours[i]; for (i in 0 until 7) dows[i] += m.dows[i]
            for (c in m.canciones.values) if (!c.net) {
                tr.getOrPut(c.id) { DeCancion(c.id, c.title, c.artist, false) }.junta(c)
                val k = clave(c.artist); if (k.isNotEmpty()) { val x = ar.getOrPut(k) { DeArtista(k, c.artist) }; x.sec += c.sec; x.plays += c.plays; x.songs.add(c.id) }
            }
        }
        val todas = tr.values.sortedByDescending { it.last }
        return Cuenta(n, sec, plays, skips, net, todas.filter { it.plays > 0 || it.sec >= 10 }.sortedWith(compareByDescending<DeCancion> { it.plays }.thenByDescending { it.sec }),
            ar.values.sortedByDescending { it.sec }, hours, dows, days, if (first == 0L) System.currentTimeMillis() else first, todas)
    }

    /** Lo de un año, sumando sus meses (en orden). [suma]: los meses juntos que ya se tengan; [segs]: los segundos de cada mes, por su clave. */
    fun anual(ms: Iterable<Mes>, segs: (Int) -> Double, clave: (String) -> String): Anual {
        val m = Mes("", 0, 0); for (x in ms) m.junta(x)
        val ar = LinkedHashMap<String, DeArtista>()
        for (c in m.canciones.values) { val k = clave(c.artist); if (k.isNotEmpty()) { val x = ar.getOrPut(k) { DeArtista(k, c.artist) }; x.sec += c.sec; x.plays += c.plays; x.songs.add(c.id) } }
        var gran: Mes.Dia? = null; for (d in m.dias.values) if (gran == null || d.sec > gran.sec) gran = d
        var obs: DeCancion? = null; for (c in m.canciones.values) if (c.tope >= 3 && obs.let { it == null || c.tope > it.tope || (c.tope == it.tope && c.topeTs < it.topeTs) }) obs = c
        return Anual(m.sec, m.plays + m.ytPlays, m.netSec - m.ytSec, m.novaSec, m.canciones.values.filter { it.plays > 0 }.sortedWith(compareByDescending<DeCancion> { it.plays }.thenByDescending { it.sec }),
            ar.values.filter { it.plays > 0 }.sortedByDescending { it.sec }, DoubleArray(12) { segs(it) }, m.hours, m.dows, m.dias.size, racha(m.dias), gran, obs, m.primera)
    }
    /** Los días seguidos más largos. */
    fun racha(dias: TreeMap<Long, Mes.Dia>): Racha {
        var mejor = Racha(0, 0, 0); var n = 0; var ini = 0L; var ant = Long.MIN_VALUE
        for ((k, d) in dias) { if (n > 0 && k == ant + 1) n++ else { n = 1; ini = d.ts }; ant = k; if (n > mejor.n) mejor = Racha(n, ini, d.ts) }
        return mejor
    }
}
