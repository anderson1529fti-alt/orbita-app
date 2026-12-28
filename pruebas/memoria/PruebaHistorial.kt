// 9.0 beta 3 · Prueba en el ordenador de cómo se guarda la memoria sin límite (Historial.kt): en memoria, solo lo último; lo de antes,
// en resúmenes por meses; y las cuentas, las mismas que mirando todas las escuchas una por una.
import java.util.Calendar
import java.util.TimeZone
import java.util.TreeMap
import kotlin.math.abs
import kotlin.random.Random

/** La base del móvil, de mentira: las escuchas en el orden en que se apuntan y los resúmenes; cuenta cuántas se leen. */
class BaseFalsa(ev: List<Escucha> = emptyList()) : Archivo {
    val filas = ArrayList<Pair<Long, String>>(); val res = TreeMap<String, String>(); var leidas = 0; var escritos = 0; var todosLeidos = 0
    init { for (e in ev) filas.add(e.ts to Json.str(e.toMap())); }
    private fun orden() = filas.sortedBy { it.first }
    override fun escuchas(a: Long, b: Long) = orden().filter { it.first in a until b }.map { it.second }.also { leidas += it.size }
    override fun antesDe(t: Long) = orden().lastOrNull { it.first < t }?.second
    override fun primera(desde: Long) = filas.filter { it.first >= desde }.minOfOrNull { it.first } ?: 0L
    override fun haceK(k: Int): Long = orden().let { if (it.size < k) 0L else it[it.size - k].first }
    override fun cuantas() = filas.size
    override fun apunta(v: String, ts: Long) { filas.add(ts to v) }
    override fun quita(a: Long, b: Long): Int { val n = filas.size; filas.removeAll { it.first in a until b }; return n - filas.size }
    override fun resumenes() = res.entries.map { it.key to it.value }.also { todosLeidos++ }
    override fun resumenDe(k: String) = res[k]
    override fun resumen(k: String, v: String?) { if (v == null) res.remove(k) else { res[k] = v; escritos++ } }
    fun todas() = orden().mapNotNull { Json.obj(Json.parseOr(it.second, null))?.let { m -> Escucha.from(m) } }
}

// ---------------------------------------------------------------- «Tu año» como se contaba hasta la 9.0 beta 2
class ViejoAnio(val sec: Double, val plays: Int, val radio: Double, val nova: Double, val canciones: List<String>, val artistas: List<String>, val meses: DoubleArray, val dias: Int,
                val racha: Int, val rachaDe: String, val gran: String, val granSec: Double, val bucle: String, val bucleN: Int, val primera: Long)
fun viejoAnio(ev: List<Escucha>, y: Int): ViejoAnio {
    class T(val id: String) { var sec = 0.0; var plays = 0 }
    val a = ms(y, 1, 1, 0); val b = ms(y + 1, 1, 1, 0); val tr = LinkedHashMap<String, T>(); val ar = LinkedHashMap<String, T>(); val meses = DoubleArray(12); val dias = TreeMap<Long, DoubleArray>(); val por = LinkedHashMap<String, IntArray>()
    var sec = 0.0; var plays = 0; var radio = 0.0; var nova = 0.0; var primera = 0L; val c = Calendar.getInstance(MADRID)
    fun idx(ts: Long): Long { c.timeInMillis = ts; c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); return Math.round(c.timeInMillis / 864e5) }
    for (e in ev) {
        if (e.ts < a || e.ts >= b) continue
        c.timeInMillis = e.ts; sec += e.sec; meses[c.get(Calendar.MONTH)] += e.sec; val di = idx(e.ts); dias.getOrPut(di) { doubleArrayOf(e.ts.toDouble(), 0.0) }[1] += e.sec
        if (e.src in setOf("daily", "mix", "ai", "nova", "radio")) nova += e.sec
        val yt = e.id.startsWith("yt:"); if (e.net && !yt) { radio += e.sec; continue }
        val full = e.sec >= 30 || e.pct >= .5; if (full) { plays++; if (primera == 0L) primera = e.ts }
        val r = tr.getOrPut(e.id) { T(e.id) }; r.sec += e.sec; if (full) { r.plays++; por.getOrPut("$di|${e.id}") { IntArray(1) }[0]++ }
        val k = clave(e.artist); if (k.isNotEmpty()) { val x = ar.getOrPut(k) { T(k) }; x.sec += e.sec; if (full) x.plays++ }
    }
    var mejor = 0; var de = 0L; var van = 0; var ini = 0L; var ant = Long.MIN_VALUE
    for (k in dias.keys) { if (k == ant + 1) van++ else { van = 1; ini = k }; ant = k; if (van > mejor) { mejor = van; de = ini } }
    var gran = 0L; var granSec = -1.0; for ((_, d) in dias) if (d[1] > granSec) { granSec = d[1]; gran = d[0].toLong() }
    var bucle = ""; var n = 0; for ((k, x) in por) if (x[0] >= 3 && x[0] > n) { n = x[0]; bucle = k.substringAfter('|') }
    return ViejoAnio(sec, plays, radio, nova, tr.values.filter { it.plays > 0 }.sortedWith(compareByDescending<T> { it.plays }.thenByDescending { it.sec }).map { it.id }, ar.values.filter { it.plays > 0 }.sortedByDescending { it.sec }.map { it.id },
        meses, dias.size, mejor, if (mejor > 0) dia(dias[de]!![0].toLong()) else "", if (granSec >= 0) dia(gran) else "", granSec, bucle, n, primera)
}
fun iguales(v: ViejoAnio, x: Anual): String {
    val mal = ArrayList<String>()
    if (!cerca(v.sec, x.sec)) mal.add("sec ${v.sec} ${x.sec}"); if (v.plays != x.plays) mal.add("veces ${v.plays} ${x.plays}"); if (!cerca(v.radio, x.radioSec)) mal.add("radio ${v.radio} ${x.radioSec}"); if (!cerca(v.nova, x.novaSec)) mal.add("nova")
    if (v.canciones.toSet() != x.tracks.map { it.id }.toSet()) mal.add("canciones"); if (v.canciones.firstOrNull() != x.tracks.firstOrNull()?.id) mal.add("la primera ${v.canciones.firstOrNull()} ${x.tracks.firstOrNull()?.id}")
    if (v.artistas != x.artists.map { it.key }) mal.add("artistas ${v.artistas} ${x.artists.map { it.key }}")
    for (i in 0 until 12) if (!cerca(v.meses[i], x.months[i])) mal.add("mes $i ${v.meses[i]} ${x.months[i]}")
    if (v.dias != x.nDays) mal.add("días ${v.dias} ${x.nDays}"); if (v.racha != x.racha.n || (v.racha > 0 && v.rachaDe != dia(x.racha.from))) mal.add("racha ${v.racha} ${v.rachaDe} ${x.racha.n}")
    if (v.gran != (x.bigDay?.let { dia(it.ts) } ?: "") || (x.bigDay != null && !cerca(v.granSec, x.bigDay!!.sec))) mal.add("gran día ${v.gran} ${x.bigDay?.let { dia(it.ts) }}")
    if (v.bucleN != (x.obs?.tope ?: 0)) mal.add("en bucle ${v.bucleN} ${x.obs?.tope}"); if (v.primera != (x.first?.ts ?: 0L)) mal.add("la primera")
    return mal.joinToString("; ")
}
fun viejaRacha(ev: List<Escucha>, ahora: Long): Int {
    val d = ev.map { dia(it.ts) }.toHashSet(); val c = Calendar.getInstance(MADRID); c.timeInMillis = ahora; var n = 0
    if (dia(c.timeInMillis) !in d) c.add(Calendar.DAY_OF_MONTH, -1); while (dia(c.timeInMillis) in d) { n++; c.add(Calendar.DAY_OF_MONTH, -1) }; return n
}

fun historial(db: BaseFalsa, ahora: () -> Long, tz: TimeZone = MADRID, con: (String) -> String = { it }) = Historial(db, tz, ahora, ::clave, con)
/** Todo lo que se puede contar sale igual que mirando todas las escuchas guardadas una por una. */
fun igual(h: Historial, db: BaseFalsa, ahora: Long): String {
    val ev = db.todas(); val mal = ArrayList<String>()
    for (d in listOf(7, 30, 60, 90)) iguales(vieja(ev.filter { it.ts >= ahora - d * 86_400_000L }), h.cuenta(d)).let { if (it.isNotEmpty()) mal.add("$d días: $it") }
    iguales(vieja(ev), h.cuenta(0)).let { if (it.isNotEmpty()) mal.add("siempre: $it") }
    for (y in 2023..2027) iguales(viejoAnio(ev, y), h.anio(y)).let { if (it.isNotEmpty()) mal.add("$y: $it") }
    if (viejaRacha(ev, ahora) != h.racha()) mal.add("racha ${viejaRacha(ev, ahora)} ${h.racha()}")
    val p = viejosPares(ev); for ((k, v) in p) { val (x, y) = k.split(">"); if (abs(h.detras(x, y) - v) > .06) { mal.add("detrás $k $v ${h.detras(x, y)}"); break } }
    if (h.cuantas != ev.size) mal.add("cuántas ${ev.size} ${h.cuantas}")
    if ((ev.firstOrNull { !it.net }?.ts ?: 0L) != (h.estreno()?.ts ?: 0L)) mal.add("la primera tuya")
    return mal.joinToString(" · ")
}

fun pruebaHistorial() {
    println("\n== lo guardado")
    var hoy = ms(2026, 12, 23, 20); val DIA = 86_400_000L
    run {
        val db = BaseFalsa(inventa(ms(2026, 6, 3), hoy, 900, Random(3))); val h = historial(db, { hoy }); h.carga()
        mira("con pocas escuchas están todas en memoria, y no hacen falta resúmenes", h.completo && !h.abre() && db.res.isEmpty() && h.ultimas(0).size == 900, "${h.completo} ${db.res.size} ${h.ultimas(0).size}")
        mira("con pocas, las cuentas de siempre", igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
        val v = historial(BaseFalsa(), { hoy }); v.carga(); mira("sin ninguna, todo a cero", v.completo && v.cuantas == 0 && v.cuenta(0).n == 0 && v.racha() == 0 && v.anio(2026).plays == 0 && v.estreno() == null && v.tras("dev:1").isEmpty())
    }
    val todas = inventa(ms(2023, 11, 20), hoy, 40000, Random(11)); val db = BaseFalsa(todas)
    var h = historial(db, { hoy }); h.carga()
    run {
        val t = hoy - 90 * DIA; val q = todas.filter { it.ts >= t && it.vale && it.con.isNotEmpty() }.groupingBy { it.con }.eachCount()
        mira("con qué has escuchado estos meses: las veces de cada cosa, sin las que se saltaron", h.conQue(t) == q && q.size == 4, "${h.conQue(t)} $q")
    }
    val vivas = todas.count { it.ts >= ms(2026, 8, 1, 0) }
    mira("al abrir solo se leen las de los últimos meses: $vivas de 40000", db.leidas == vivas && h.desde == ms(2026, 8, 1, 0), "${db.leidas} ${dia(h.desde)}")
    mira("mientras no están los meses de antes, se sabe", !h.completo && h.cuantas == 40000)
    mira("la semana, el mes y los tres meses ya están bien", listOf(7, 30, 60, 90).all { d -> iguales(vieja(todas.filter { it.ts >= hoy - d * DIA }), h.cuenta(d)).isEmpty() })
    mira("después se hacen los resúmenes de los 33 meses de antes", h.abre() && h.completo && db.res.size == 33 && db.res.firstKey() == "2023-11" && db.res.lastKey() == "2026-07", "${db.res.keys}")
    mira("y todo sale igual que mirándolas una a una", igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    mira("«detrás de» da las que mejor van, de más a menos", h.tras("dev:4").let { l -> val p = viejosPares(todas).filter { it.key.startsWith("dev:4>") && it.value > 0.1 }; l.isNotEmpty() && l.size == p.size && l.zipWithNext().all { (a, b) -> a.second >= b.second } && abs(l[0].second - p.values.max()) < .06 }, h.tras("dev:4").take(4))
    mira("y la pareja que más se repite", h.mejorPar()!!.let { (a, b, v) -> abs(v - viejosPares(todas).values.max()) < .06 && abs(viejosPares(todas)["$a>$b"]!! - v) < .06 }, h.mejorPar())
    db.leidas = 0; db.escritos = 0; h = historial(db, { hoy }); h.carga(); h.abre()
    mira("la próxima vez los meses ya están hechos: no se vuelven a leer", db.leidas == vivas && db.escritos == 0 && igual(h, db, hoy).isEmpty(), "${db.leidas} ${db.escritos} ${igual(h, db, hoy)}")

    // escuchas nuevas, con la app abierta
    val g0 = h.gen; var u = hoy
    for (e in inventa(hoy, hoy + 12 * DIA, 400, Random(5))) { u = e.ts; hoy = e.ts; h.suma(e) }
    mira("lo que escuchas ahora se guarda y se cuenta al momento (y pasa el año)", h.gen > g0 && db.filas.size == 40400 && dia(u).startsWith("2027") && igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    // el motor apunta algunas con la app dormida: llegan tarde
    for (k in listOf(3, 40, 1, 90)) h.suma(todas[5].let { Escucha(hoy - k * DIA / 2, "dev:7", 200.0, 1.0, false, 9, 3, "library", "Canción 7", "Bad Bunny", false, "coche", true) })
    mira("las que llegan tarde se ponen en su sitio", igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    h.suma(Escucha(ms(2025, 2, 3, 9), "dev:7", 200.0, 1.0, false, 9, 1, "library", "Canción 7", "Bad Bunny", false))
    mira("una de un mes ya cerrado: ese mes se vuelve a hacer", !h.completo && "2025-02" !in db.res && h.abre() && h.completo && igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    h.suma(Escucha(5000, "dev:7", 200.0, 1.0, false, 9, 1, "library", "Canción 7", "Bad Bunny", false))
    mira("una con el reloj del móvil sin poner (1970) se guarda, pero no cuenta ni inventa meses", db.filas.size == 40406 && db.res.firstKey() == "2023-11" && h.cuenta(0).n == 40405 && h.cuenta(0).first == todas[0].ts, "${db.res.firstKey()} ${h.cuenta(0).n}")
    db.filas.removeAll { it.first == 5000L }
    // el mes siguiente
    hoy = ms(2027, 1, 9); db.escritos = 0; h = historial(db, { hoy }); h.carga(); h.abre()
    mira("al cambiar de mes se cierra otro, y solo ese", h.desde == ms(2026, 9, 1, 0) && db.escritos == 1 && db.res.lastKey() == "2026-08" && igual(h, db, hoy).isEmpty(), "${db.escritos} ${db.res.lastKey()} ${igual(h, db, hoy)}")

    // olvidar
    val n0 = db.filas.size; val q = h.olvida(ms(2026, 12, 24, 0), ms(2026, 12, 25, 0))
    mira("«olvida lo de Nochebuena» quita ese día y nada más", q > 0 && db.filas.size == n0 - q && h.completo && db.todas().none { dia(it.ts) == dia(ms(2026, 12, 24)) } && igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    h.olvida(ms(2025, 6, 1, 0), ms(2025, 9, 1, 0)); val huecos = listOf("2025-06", "2025-07", "2025-08").none { it in db.res }
    mira("«olvida lo del verano pasado»: se rehacen esos meses", huecos && !h.completo && h.abre() && igual(h, db, hoy).isEmpty() && Json.obj(Json.parse(db.res["2025-07"]!!))!!["n"] == 0L, "$huecos ${igual(h, db, hoy)}")
    // una copia que se recupera: las escuchas entran en la base sin pasar por aquí
    for (e in inventa(ms(2024, 2, 1), ms(2026, 12, 1), 3000, Random(8))) db.apunta(Json.str(e.toMap()), e.ts)
    h.rehaz(); h.abre(); mira("después de recuperar una copia, todo se vuelve a contar", igual(h, db, hoy).isEmpty(), igual(h, db, hoy))
    // otra versión de la app, con otra forma de resumir; o uno estropeado
    db.res["2024-05"] = "{\"v\":0}"; db.res["2024-06"] = "roto"; db.escritos = 0; h = historial(db, { hoy }); h.carga(); h.abre()
    mira("un resumen de otra versión, o roto, se vuelve a hacer", db.escritos == 2 && igual(h, db, hoy).isEmpty(), "${db.escritos} ${igual(h, db, hoy)}")
    db.filas.add(ms(2025, 1, 5) to "{\"ts\":173607"); db.filas.add(ms(2026, 12, 5) to "basura"); h = historial(db, { hoy }); h.rehaz(); h.abre()
    mira("una escucha estropeada no lo para", h.cuenta(0).n == db.todas().size && h.cuantas == db.filas.size)
    db.filas.removeAll { Json.parseOr(it.second, null) == null }; h.rehaz(); h.abre()

    // olvidar una costumbre: solo lo que es, pero desde el principio
    run {
        val b = BaseFalsa(inventa(ms(2024, 3, 1), hoy, 9000, Random(31))); val x = historial(b, { hoy }); x.carga(); x.abre(); val antes = b.todas()
        val coche = Rato(0, hoy, "en el coche", con = Con.COCHE); val son = antes.filter { it.con == Con.COCHE && it.ts < hoy }
        mira("«olvida lo del coche» sabe cuántas son: todas, no solo las del último año", x.todas(coche).size == son.size && x.en(coche).size < son.size, "${x.todas(coche).size} ${son.size} ${x.en(coche).size}")
        mira("… y quita esas y nada más", x.olvida(coche) == son.size && !x.completo && x.abre() && b.todas().map { it.ts to it.id } == antes.filter { it !in son }.map { it.ts to it.id } && igual(x, b, hoy).isEmpty(), igual(x, b, hoy))
        val dom = Rato(0, hoy, "los domingos por la noche", intArrayOf(20, 5), setOf(0)); val q = b.todas(); val van = q.count { dom.vale(it) }
        mira("«olvida lo de los domingos por la noche», también", van > 20 && x.olvida(dom) == van && (x.completo || x.abre()) && b.todas().none { dom.vale(it) } && b.todas().size == q.size - van && igual(x, b, hoy).isEmpty(), igual(x, b, hoy))
        val mes = Rato(ms(2026, 12, 1, 0), ms(2026, 12, 11, 0), "a principios de mes"); val m = b.todas().count { mes.vale(it) }
        mira("un rato del calendario, por fechas", m > 0 && x.todas(mes).size == m && x.olvida(mes) == m && x.completo && b.todas().none { mes.vale(it) } && igual(x, b, hoy).isEmpty(), igual(x, b, hoy))
        val tarde = Rato(ms(2024, 5, 1, 0), ms(2024, 6, 1, 0), "por las tardes de mayo", intArrayOf(15, 20)); val t = b.todas().filter { it.ts < ms(2024, 6, 1, 0) && it.ts >= ms(2024, 5, 1, 0) }
        mira("y un rato con horas, solo a esas horas", x.olvida(tarde) == t.count { it.hour in 15..19 } && x.abre() && b.todas().count { it.ts in ms(2024, 5, 1, 0) until ms(2024, 6, 1, 0) } == t.count { it.hour !in 15..19 } && igual(x, b, hoy).isEmpty(), igual(x, b, hoy))
        mira("si no hay ninguna, no pasa nada", x.olvida(coche) == 0 && x.completo)
    }
    // con qué se oía: en la base, lo que se vio; al leer, lo que se sabe hoy
    run {
        val l = inventa(ms(2025, 2, 1), hoy, 5000, Random(41)).map { e -> Escucha(e.ts, e.id, e.sec, e.pct, e.skip, e.hour, e.dow, e.src, e.title, e.artist, e.net, if (e.con == "coche") "bt8:MI-XYZ123" else if (e.con == "altavoz") "bt8:JBL Flip 5" else e.con, e.el) }
        val b = BaseFalsa(l); val dichos = HashMap<String, String>(); val x = historial(b, { hoy }, con = { Aparatos.deCruda(it, dichos) }); x.carga(); x.abre()
        val coche = Rato(ms(2025, 2, 1), hoy + 1, "", con = Con.COCHE); val sala = Rato(ms(2025, 2, 1), hoy + 1, "", con = Con.ALTAVOZ)
        fun conCoche() = x.cuenta(0).all.sumOf { it.con?.get(Con.TODOS.indexOf(Con.COCHE)) ?: 0 }
        mira("de un aparato que no se sabe qué es, no se dice nada; del que sí, sí", x.en(coche).isEmpty() && conCoche() == 0 && x.en(sala).size == l.count { it.con == "bt8:JBL Flip 5" && it.ts < hoy + 1 }, "${x.en(coche).size} ${x.en(sala).size}")
        x.suma(Escucha(hoy, "dev:1", 200.0, 1.0, false, 20, 3, "library", "C", "Estopa", false, "bt8:MI-XYZ123")); mira("lo nuevo se guarda como se vio", b.filas.last().second.contains("bt8:MI-XYZ123"), b.filas.last().second)
        dichos["MI-XYZ123"] = Con.COCHE; x.rehaz(); x.abre(); val son = b.todas().count { it.con == "bt8:MI-XYZ123" && it.id.startsWith("dev") && (it.sec >= 30 || it.pct >= .5) }
        mira("al decirle que es el coche, lo de antes también es del coche", x.en(coche).size == b.todas().count { it.con == "bt8:MI-XYZ123" } && conCoche() == son && son > 100, "${x.en(coche).size} ${conCoche()} $son"); mira("… y en la base sigue como se vio", b.todas().none { it.con == "coche" })
        mira("«olvida lo del coche» quita las de ese aparato", x.olvida(Rato(0, hoy + 1, "", con = Con.COCHE)) > son && b.todas().none { it.con == "bt8:MI-XYZ123" })
    }

    // un rato
    val ev = db.todas(); fun ids(l: List<Escucha>) = l.map { it.ts to it.id }
    val verano = Rato(ms(2024, 6, 21, 0), ms(2024, 9, 23, 0), "en verano")
    mira("lo de un verano sale de la base", ids(h.en(verano)) == ids(ev.filter { it.ts >= verano.a && it.ts < verano.b }) && h.en(verano).size > 500, h.en(verano).size)
    db.leidas = 0; val mes = Rato(hoy - 30 * DIA, hoy, "este mes"); mira("lo de este mes, de la memoria", ids(h.en(mes)) == ids(ev.filter { it.ts >= mes.a && it.ts < mes.b }) && db.leidas == 0, db.leidas)
    val cruza = Rato(ms(2026, 8, 20), ms(2026, 9, 10), "a finales de agosto"); mira("entre lo uno y lo otro, sin repetir ni saltarse nada", ids(h.en(cruza)) == ids(ev.filter { it.ts >= cruza.a && it.ts < cruza.b }))
    val coche = Rato(0, hoy, "en el coche", con = Con.COCHE); mira("«en el coche», de siempre: lo del último año", h.en(coche).let { l -> l.isNotEmpty() && l.all { it.con == Con.COCHE && it.ts >= hoy - 366 * DIA } && l.size == ev.count { it.con == Con.COCHE && it.ts >= hoy - 365 * DIA } }, h.en(coche).size)
    mira("un mes suelto: uno de hace mucho y el de ahora", h.mes("2024-07")!!.n == ev.count { it.ts >= ms(2024, 7, 1, 0) && it.ts < ms(2024, 8, 1, 0) } && h.mes("2027-01")!!.n == ev.count { it.ts >= ms(2027, 1, 1, 0) } && h.mes("2019-01") == null)
    // (la tira de «Tú»: lo de cada mes, sin leer sus resúmenes; y abrir un mes suelto lee solo el suyo)
    val segs = h.segs(); mira("lo que tiene cada mes, uno por uno", segs.keys.toList() == h.meses() && segs.all { (c, s) -> val (a, b) = Meses.limites(c, MADRID); abs(s - ev.filter { it.ts >= a && it.ts < b }.sumOf { it.sec }) < .5 }, segs.size)
    val leidos = db.todosLeidos; h.mes("2024-07"); h.mes("2019-01"); mira("un mes suelto se lee solo, sin leerlos todos", db.todosLeidos == leidos, db.todosLeidos - leidos)
    val cu = Calendar.getInstance(MADRID)
    fun esDia(t: Long) = Meses.dia(t, cu)
    mira("lo de un día cualquiera, de hace años o de ayer", listOf(ms(2024, 7, 3), ms(2025, 2, 11), ms(2026, 12, 20), hoy - DIA, ms(2019, 5, 5)).all { t -> val d = esDia(t); abs(h.segDia(d) - ev.filter { esDia(it.ts) == d }.sumOf { it.sec }) < .5 })
    mira("las cuentas de un mes suelto, las de sus escuchas", listOf("2024-07", "2026-12", "2027-01").all { c -> val (a, b) = Meses.limites(c, MADRID); val e = ev.filter { it.ts in a until b }; val x = h.delMes(c)!!; x.n == e.size && abs(x.sec - e.sumOf { it.sec }) < .5 && x.tracks.sumOf { it.plays } == e.count { it.vale && !it.net } } && h.delMes("2019-01") == null)
    mira("los meses que hay", h.meses().let { it.first() == "2023-11" && it.last() == "2027-01" && it.size == 39 }, h.meses().size)

    h.olvidaTodo(); mira("«borrar mi historial» lo borra todo", db.filas.isEmpty() && db.res.isEmpty() && h.cuantas == 0 && h.cuenta(0).n == 0 && h.completo && h.racha() == 0 && h.tras("dev:4").isEmpty() && h.anio(2026).plays == 0)

    // una racha larga
    run {
        val l = (0 until 400).map { Escucha(hoy - it * DIA, "dev:${it % 9}", 180.0, 1.0, false, 12, 1, "library", "C", "Estopa", false) }.reversed() + (0 until 4000).map { Escucha(hoy - 5000 - it * 1000, "dev:3", 40.0, .3, false, 12, 1, "library", "C", "Estopa", false) }
        val b = BaseFalsa(l.sortedBy { it.ts }); val x = historial(b, { hoy }); x.carga(); x.abre(); mira("400 días seguidos se cuentan enteros", x.racha() == 400 && b.res.isNotEmpty(), x.racha())
    }
    // varios a la vez: mientras se cierran los meses, sigue sonando
    run {
        val b = BaseFalsa(inventa(ms(2025, 1, 1), hoy, 12000, Random(21))); val real = object : Archivo {   // (como SQLite: cada cosa, entera; y leer un mes tarda)
            override fun escuchas(a: Long, b1: Long): List<String> { val l = synchronized(b) { b.escuchas(a, b1) }; Thread.sleep(3); return l }
            override fun antesDe(t: Long) = synchronized(b) { b.antesDe(t) }; override fun primera(desde: Long) = synchronized(b) { b.primera(desde) }; override fun haceK(k: Int) = synchronized(b) { b.haceK(k) }; override fun cuantas() = synchronized(b) { b.cuantas() }
            override fun apunta(v: String, ts: Long) = synchronized(b) { b.apunta(v, ts) }; override fun quita(a: Long, b1: Long) = synchronized(b) { b.quita(a, b1) }
            override fun resumenes() = synchronized(b) { b.resumenes() }; override fun resumen(k: String, v: String?) = synchronized(b) { b.resumen(k, v) } }
        val una = b.todas().associateBy { it.id }; val x = Historial(real, MADRID, { hoy }, ::clave); x.carga(); val t = Thread { x.abre() }; t.start(); val r = Random(4)
        for (i in 0 until 60) { val c = una["dev:${r.nextInt(60)}"]!!; x.suma(Escucha(hoy + i * 1000L, c.id, 100.0, .9, false, 12, 6, "mix", c.title, c.artist, false)); if (i == 20) x.olvida(ms(2025, 3, 1, 0), ms(2025, 3, 20, 0)); Thread.sleep(1) }
        t.join(); while (!x.completo) x.abre(); mira("mientras se cierran los meses se puede seguir escuchando y borrando", igual(x, b, hoy).isEmpty(), igual(x, b, hoy))
    }
    // el móvil, en otro país
    val CARACAS = TimeZone.getTimeZone("America/Caracas")
    mira("de viaje no cambia la hora con la que se cuentan los días", Zona.elige("Europe/Madrid", "", 0, "America/Caracas", hoy) == Zona("Europe/Madrid", "America/Caracas", hoy) && Zona.elige("Europe/Madrid", "America/Caracas", hoy - 20 * DIA, "America/Caracas", hoy).id == "Europe/Madrid")
    mira("si te mudas, sí (al mes), y al volver antes se olvida", Zona.elige("Europe/Madrid", "America/Caracas", hoy - 31 * DIA, "America/Caracas", hoy) == Zona("America/Caracas", "", 0) && Zona.elige("Europe/Madrid", "America/Caracas", hoy - 9 * DIA, "Europe/Madrid", hoy) == Zona("Europe/Madrid", "", 0))
    mira("la primera vez, la del móvil", Zona.elige("", "", 0, "Europe/Madrid", hoy) == Zona("Europe/Madrid", "", 0) && CARACAS.rawOffset != MADRID.rawOffset)
    // lo que cuesta
    run {
        val r = Random(2); val a = ms(2024, 1, 1); val l = (0 until 60000).map { i -> val k = (r.nextDouble() * r.nextDouble() * 2000).toInt(); val t = a + i * ((hoy - a) / 60000); Escucha(t, "dev:$k", 190.0, .95, false, (t / 3600000 % 24).toInt(), 2, "library", "Una canción con su título $k", "El artista número ${k / 9}", false, "auriculares") }
        val b = object : Archivo by BaseFalsa() { val ts = LongArray(60000) { l[it].ts }; val v = l.map { Json.str(it.toMap()) }; val m = TreeMap<String, String>(); fun i(t: Long): Int { val x = java.util.Arrays.binarySearch(ts, t); return if (x < 0) -x - 1 else x }
            override fun escuchas(a: Long, b: Long) = v.subList(i(a), i(b)); override fun antesDe(t: Long) = v.getOrNull(i(t) - 1); override fun primera(desde: Long) = ts[0]; override fun haceK(k: Int) = ts[ts.size - k]; override fun cuantas() = ts.size
            override fun resumenes() = m.entries.map { it.key to it.value }; override fun resumen(k: String, v: String?) { if (v != null) m[k] = v } }
        val t0 = System.nanoTime(); val x = Historial(b, MADRID, { hoy }, ::clave); x.carga(); val t1 = System.nanoTime(); x.abre(); val t2 = System.nanoTime(); val y = Historial(b, MADRID, { hoy }, ::clave); y.carga(); val t3 = System.nanoTime(); y.abre(); val t4 = System.nanoTime(); repeat(9) { y.gen++; y.cuenta(0) }; val t5 = System.nanoTime()
        println("      60000 escuchas en tres años: abrir ${(t1 - t0) / 1000000} ms, cerrar los meses la primera vez ${(t2 - t1) / 1000000} ms; después, abrir ${(t3 - t2) / 1000000} ms y los meses ${(t4 - t3) / 1000000} ms (${b.m.values.sumOf { it.length } / 1024} KB); contarlo todo ${(t5 - t4) / 9000000} ms")
        mira("con 60000 escuchas, cuenta 60000", y.cuenta(0).n == 60000)
    }
}
