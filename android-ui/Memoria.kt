package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone

/**
 * Fase 4, parte 2 · La memoria de lo que escuchas (lo de «Listening memory» y «Nova's memory» de la parte web): cada
 * escucha (cuánto sonó, si se saltó, a qué hora, de dónde venía) se guarda, y de ahí salen «Tú», «Tu año» y lo que Nova aprende.
 * 9.0 beta 3 · Sin límite: se guardan todas y se cuenta con todas ([Historial]: las últimas, de una en una; las de antes, por meses).
 */
object Memoria {
    /** Lo guardado, en la base del móvil. */
    private val base = object : Archivo {
        override fun escuchas(a: Long, b: Long) = Store.evEntre(a, b)
        override fun antesDe(t: Long) = Store.evAntes(t)
        override fun primera(desde: Long) = Store.evPrimera(desde)
        override fun haceK(k: Int) = Store.evHaceK(k)
        override fun cuantas() = Store.evCount()
        override fun apunta(v: String, ts: Long) { try { Store.addEvent(v, null, ts) } catch (ignored: Throwable) { } }
        override fun quita(a: Long, b: Long): Int = if (a == Long.MIN_VALUE && b == Long.MAX_VALUE) { Store.clearEvents(); cuantas } else Store.evQuita(a, b)
        override fun quita(ts: List<Long>): Int = Store.evQuita(ts)
        override fun resumenes() = Store.recs("mes")
        override fun resumenDe(k: String) = Store.rec("mes", k)
        override fun resumen(k: String, v: String?) { if (v == null) Store.delRec("mes", k) else Store.putRec("mes", k, v) }
    }
    /** (hasta que se carga, sin nada) */
    private object Nada : Archivo {
        override fun escuchas(a: Long, b: Long) = emptyList<String>(); override fun antesDe(t: Long): String? = null; override fun primera(desde: Long) = 0L; override fun haceK(k: Int) = 0L; override fun cuantas() = 0
        override fun apunta(v: String, ts: Long) {}; override fun quita(a: Long, b: Long) = 0; override fun resumenes() = emptyList<Pair<String, String>>(); override fun resumen(k: String, v: String?) {}
    }
    private val claves = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** La clave de un artista (se pregunta miles de veces por los mismos). */
    fun clave(artista: String): String = claves.getOrPut(artista) { if (claves.size > 20000) claves.clear(); Biblio.artistKey(artista) }
    /** Las canciones que han cambiado de número ([Reconoce]): el que tenían y el de ahora. */
    @Volatile private var alias: Map<String, String> = emptyMap()
    /** Cuál es ahora la canción que tenía ese número. */
    private fun quien(id: String): String = alias.let { a -> if (a.isEmpty() || Lib.byId(id) != null) id else a[id] ?: id }
    private fun nuevo(a: Archivo, tz: TimeZone) = Historial(a, tz, { System.currentTimeMillis() }, { clave(it) }, { Libreta.que(it) }, { quien(it) })
    @Volatile private var h = nuevo(Nada, TimeZone.getDefault()).also { it.carga() }
    /** Todo lo escuchado (para lo que se le pregunta: [Recordar]) y la hora con la que se cuentan los días. */
    val historial: Historial get() = h
    @Volatile var tz: TimeZone = TimeZone.getDefault(); private set

    fun on(): Boolean = Prefs.bool("memOn", true)
    /** Cambia cada vez que cambia algo de lo escuchado. */
    val gen: Int get() = h.gen
    /** Todas las escuchas guardadas. */
    val cuantas: Int get() = h.cuantas

    /** «loadMemory»: lo último que has escuchado (rápido: se hace al abrir). Lo de los meses de antes, [abre]. */
    @Synchronized fun load() {
        val g = Prefs.str("memTz", "").split("|"); val hoy = System.currentTimeMillis()
        val z = Zona.elige(g[0], g.getOrElse(1) { "" }, g.getOrElse(2) { "" }.toLongOrNull() ?: 0L, TimeZone.getDefault().id, hoy)
        tz = TimeZone.getTimeZone(z.id); alias = Store.recs("alias").toMap(); val x = nuevo(base, tz)
        try { Libreta.load(tz) } catch (t: Throwable) { Nativo.note("libreta: ${t.message}") }   // (antes que las escuchas: sabe qué es cada aparato)
        if (z.id != g[0] && g[0].isNotEmpty()) x.rehaz() else x.carga()   // (te has mudado: los días y los meses, con la hora de allí)
        val t = "${z.id}|${z.otra}|${z.desde}"; if (t != g.joinToString("|")) Prefs.set("memTz", t)
        h = x
    }
    /** Lo de los meses de antes (en segundo plano: la primera vez hay que resumirlos). */
    fun abre() { if (!h.completo && mide("meses") { h.abre() }) Nativo.onMemory() }
    /** Se ha recuperado una copia: se vuelve a contar todo. */
    fun rehaz() { h.rehaz(); h.abre() }

    /**
     * Si una canción que ya no estaba ha vuelto con otro número (otro móvil con tu copia de seguridad, o la has pasado a otra carpeta), lo que
     * has escuchado de ella vuelve con la de ahora. Nunca en el hilo de la pantalla.
     */
    fun reconoce() {
        if (!h.completo) return
        val l = synchronized(Lib) { ArrayList(Lib.tracks) }.filter { !it.net && !it.demo }; if (l.isEmpty()) return
        val sueltas = h.cuenta(0).all.filter { !it.net && Lib.byId(it.id) == null }; if (sueltas.isEmpty()) return
        val n = Reconoce.vuelven(sueltas.map { Reconoce.Ficha(it.id, it.title, it.artist) }, l.map { Reconoce.Ficha(it.id, it.title, it.artist) }) { Biblio.norm(it) }; if (n.isEmpty()) return
        val a = Reconoce.suma(alias, n); Store.tx { for (k in alias.keys) if (k !in a) Store.delRec("alias", k); for ((k, v) in a) if (alias[k] != v) Store.putRec("alias", k, v) }; alias = a
        Libreta.vuelven(n); rehaz(); val todo = h.cuenta(0).all.associateBy { it.id }
        for (id in n.values.toSet()) {
            val t = Lib.byId(id) ?: continue; val x = todo[id] ?: continue
            t.plays = maxOf(t.plays, x.plays); t.skips = maxOf(t.skips, x.skips); t.listenSec = maxOf(t.listenSec, x.sec); t.lastPlayed = maxOf(t.lastPlayed, x.last.toDouble()); Biblio.save(t)
        }
        Nativo.note("memoria: ${n.size} canciones han vuelto con otro número"); Nativo.onMemory()
    }

    /**
     * 9.0 · El número de algunas canciones es ya de otras (otro móvil con todo lo de este, o Android ha hecho su lista de nuevo): lo escuchado antes de
     * [hasta] se apunta con el que tiene ahora cada una ([n]). Va dentro del mismo cambio que las canciones ([Ausentes]); después, [cuentaDeNuevo].
     */
    fun renumera(n: Map<String, String>, hasta: Long) {
        val m = Reconoce.suma(alias, n); Store.evCambia(hasta) { Reconoce.cambia(it, m) }
        val a = m.filterKeys { !Reconoce.numero(it) }; for (k in alias.keys) Store.delRec("alias", k); for ((k, v) in a) Store.putRec("alias", k, v); alias = a
    }
    fun cuentaDeNuevo(n: Map<String, String>) { Libreta.vuelven(n); rehaz(); reconoce(); Nativo.onMemory() }

    /** «makeEvent». [con]: con qué se oía; [el]: la elegiste tú. */
    fun makeEvent(id: String, acc: Double, manual: Boolean, title: String, artist: String, dur: Double, net: Boolean, src: String, ts: Long, con: String = "", el: Boolean = false): Escucha {
        val c = Calendar.getInstance(); c.timeInMillis = ts
        val pct = if (dur > 0) minOf(1.0, acc / dur) else 0.0
        return Escucha(ts, id, Math.round(acc).toDouble(), Math.round(pct * 100) / 100.0, manual && !net && pct < 0.4 && acc < 60, c.get(Calendar.HOUR_OF_DAY),
            c.get(Calendar.DAY_OF_WEEK) - 1, src, title, artist, net, con, el)
    }

    /** «recordEvent»: se guarda, se suma a la canción y se lo cuenta a Nova. */
    fun record(ev: Escucha) {
        if (!on()) return
        h.suma(ev); Libreta.usa(ev.con, ev.sec, ev.ts)
        val t = Lib.byId(ev.id)
        if (t != null && !t.net) {
            t.listenSec += ev.sec
            if (ev.skip) t.skips += 1
            if (ev.sec >= 30) { val hs = if (t.hours?.size == 24) t.hours!! else MutableList(24) { 0.0 }; hs[ev.hour] = hs[ev.hour] + 1; t.hours = hs }
            Biblio.save(t)
        }
        if (!h.completo) Nativo.bg.execute { abre() }   // (llegó tarde, de un mes ya cerrado)
        Nativo.onMemory()
        Nova.onListen(ev)
    }

    fun onLike(t: Track) { Nova.onLike(t) }

    /** «Borrar mi historial»: todas las escuchas, y lo que cada canción sabía de ellas (las favoritas y las listas, igual). */
    fun forget() {
        try { h.olvidaTodo(); for (k in alias.keys) Store.delRec("alias", k); alias = emptyMap() } catch (ignored: Throwable) { }
        for (t in Lib.tracks) if (t.listenSec != 0.0 || t.skips != 0 || t.hours != null) { t.listenSec = 0.0; t.skips = 0; t.hours = null; Biblio.save(t) }
        Libreta.olvidaPartes(); Cerebro.olvida(); Nativo.onMemory()
    }
    /** «Olvida lo de anoche», «olvida lo del coche»: esas escuchas y lo que cada canción sabía de ellas. Devuelve cuántas eran (tarda: nunca en el hilo de la pantalla). */
    fun olvida(r: Rato): Int {
        val l = h.todas(r); val n = h.olvida(r); if (n == 0) return 0
        h.abre(); val ult = HashMap<String, Long>(); for (c in h.cuenta(0).all) ult[c.id] = c.last
        val fuera = HashSet<String>()
        for ((id, v) in l.groupBy { it.id }) {
            val t = Lib.byId(id) ?: continue; if (t.net) continue
            t.listenSec = maxOf(0.0, t.listenSec - v.sumOf { it.sec }); t.skips = maxOf(0, t.skips - v.count { it.skip }); t.plays = maxOf(0, t.plays - v.size)
            t.hours?.let { x -> if (x.size == 24) for (e in v) if (e.sec >= 30) x[e.hour] = maxOf(0.0, x[e.hour] - 1) }
            if (v.any { it.ts >= t.lastPlayed }) { t.lastPlayed = (ult[id] ?: 0L).toDouble(); fuera.add(id) }
            Biblio.save(t)
        }
        if (fuera.isNotEmpty()) Prefs.set("history", Biblio.history().filter { it !in fuera })
        Libreta.yaNo(); Nativo.onMemory(); return n
    }

    // ---------------------------------------------------------------- lo que se cuenta
    fun dayKey(ts: Long = System.currentTimeMillis()): String { val c = Calendar.getInstance(); c.timeInMillis = ts; return "${c.get(Calendar.YEAR)}-${Momento.pad(c.get(Calendar.MONTH) + 1)}-${Momento.pad(c.get(Calendar.DAY_OF_MONTH))}" }

    /** «memStats»: lo de los últimos [days] días (0: desde siempre). */
    fun stats(days: Int): Cuenta = h.cuenta(days)
    /** Las tres mil últimas escuchas, como poco (o todas, si no hay tantas). */
    fun vivas(): List<Escucha> = h.vivas()
    /** Las escuchas, una por una, desde un momento. */
    fun ultimas(desde: Long): List<Escucha> = h.ultimas(desde)
    /** Cuánta música llevas seguida (en segundos): la de la última hora y media. */
    fun sesion(): Double = ultimas(System.currentTimeMillis() - 90 * 60000).sumOf { it.sec }
    /** Las de un rato: «en verano», «los domingos», «en el coche»… */
    fun en(r: Rato): List<Escucha> = h.en(r)
    fun anio(y: Int): Anual = h.anio(y)
    fun mes(c: String): Mes? = h.mes(c)
    fun meses(): List<String> = h.meses()
    fun segs(): Map<String, Double> = h.segs()
    fun delMes(c: String): Cuenta? = h.delMes(c)
    fun segDia(dia: Long): Double = h.segDia(dia)
    fun streakDays(): Int = h.racha()
    /** La primera canción tuya que sonó. */
    fun estreno(): Escucha? = h.estreno()
    fun detras(a: String, b: String): Double = h.detras(a, b)
    fun tras(a: String): List<Pair<String, Double>> = h.tras(a)
    fun mejorPar(): Triple<String, String, Double>? = h.mejorPar()

    fun skipProne(t: Track): Boolean = t.skips >= 2 && t.skips > t.plays * 0.5

    // ---------------------------------------------------------------- (para las pruebas)
    /** Lo que tardó cada cosa la última vez, en milésimas. */
    internal val tardo = java.util.concurrent.ConcurrentHashMap<String, Double>()
    internal inline fun <T> mide(que: String, f: () -> T): T { val t = System.nanoTime(); return f().also { tardo[que] = Math.round((System.nanoTime() - t) / 1e4) / 100.0 } }
    fun natInfo(): org.json.JSONObject = org.json.JSONObject().put("cuantas", cuantas).put("completo", h.completo).put("desde", h.desde).put("meses", meses().size).put("alias", alias.size).put("tz", tz.id).put("tardo", org.json.JSONObject(tardo as Map<*, *>))
}
