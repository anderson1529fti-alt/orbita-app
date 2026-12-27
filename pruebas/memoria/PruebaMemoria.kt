// 9.0 beta 3 · Prueba en el ordenador de la memoria sin límite: los resúmenes por meses (Meses.kt) dan lo mismo que mirar todas las
// escuchas una por una, también después de guardarlos y volverlos a leer. Uso: pruebas/memoria/memoria.sh
import java.text.Normalizer
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.random.Random

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
fun clave(a: String): String = Normalizer.normalize(a.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "").replace(Regex("[^a-z0-9 ]"), " ").trim().let { if (it == "artista desconocido") "" else it }
val MADRID: TimeZone = TimeZone.getTimeZone("Europe/Madrid")
fun ms(y: Int, m: Int, d: Int, h: Int = 12, mi: Int = 0): Long = Calendar.getInstance(MADRID).run { clear(); set(y, m - 1, d, h, mi, 0); timeInMillis }

/** Escuchas inventadas de [a] a [b]: por ratos, con su artista, sus saltos, alguna radio y algún vídeo de YouTube. */
fun inventa(a: Long, b: Long, n: Int, r: Random): List<Escucha> {
    val out = ArrayList<Escucha>(); val c = Calendar.getInstance(MADRID)
    val casas = listOf("", "auriculares", "coche", "altavoz", "movil"); val artistas = listOf("Rosalía", "Bad Bunny", "Estopa", "Artista desconocido", "ROSALÍA", "La Oreja de Van Gogh")
    var t = a
    while (out.size < n) {
        t += (r.nextDouble() * 9 * (b - a) / n).toLong(); if (t >= b) t = a + (t - b)
        var u = t; val con = casas[r.nextInt(casas.size)]
        repeat(1 + r.nextInt(8)) {
            if (out.size >= n || u >= b) return@repeat
            val k = r.nextInt(60); val tipo = r.nextInt(20); val net = tipo >= 18
            val id = if (tipo == 18) "radio:$k" else if (tipo == 19) "yt:v$k" else "dev:$k"
            val sec = Math.round(r.nextDouble() * r.nextDouble() * 260).toDouble(); val pct = if (tipo == 18) 0.0 else Math.round(minOf(1.0, sec / 210) * 100) / 100.0
            c.timeInMillis = u
            out.add(Escucha(u, id, sec, pct, !net && sec < 60 && pct < .4 && r.nextInt(3) > 0, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK) - 1, listOf("library", "daily", "mix", "radio", "playlist")[r.nextInt(5)],
                "Canción $k", artistas[k % artistas.size], net, con, r.nextInt(5) == 0))
            u += (sec * 1000).toLong() + 200 + (if (r.nextInt(6) == 0) 26 * 60000L else 0L)
        }
    }
    return out.sortedBy { it.ts }
}

// ---------------------------------------------------------------- como se hacía hasta la 9.0 beta 2: una por una
class ViejaC(val id: String, val title: String, val artist: String) { var sec = 0.0; var plays = 0; var skips = 0; var last = 0L }
class ViejaA(val key: String) { var sec = 0.0; var plays = 0; val songs = HashSet<String>() }
class Vieja(val n: Int, val sec: Double, val plays: Int, val skips: Int, val radio: Double, val c: Map<String, ViejaC>, val a: Map<String, ViejaA>, val hours: DoubleArray, val dows: DoubleArray, val days: Int, val first: Long)
fun dia(ts: Long): String = Calendar.getInstance(MADRID).let { it.timeInMillis = ts; "${it.get(Calendar.YEAR)}-${it.get(Calendar.DAY_OF_YEAR)}" }
fun vieja(ev: List<Escucha>): Vieja {
    val tr = LinkedHashMap<String, ViejaC>(); val ar = LinkedHashMap<String, ViejaA>(); val hours = DoubleArray(24); val dows = DoubleArray(7); val dset = HashSet<String>()
    var sec = 0.0; var plays = 0; var skips = 0; var n = 0; var radio = 0.0; var first = 0L
    for (i in ev.indices.reversed()) {
        val e = ev[i]; n++; sec += e.sec; hours[e.hour] += e.sec; dows[e.dow] += e.sec; dset.add(dia(e.ts)); first = e.ts
        if (e.net) { radio += e.sec; continue }
        val full = e.sec >= 30 || e.pct >= 0.5; if (full) plays++; if (e.skip) skips++
        val r = tr.getOrPut(e.id) { ViejaC(e.id, e.title, e.artist).also { it.last = e.ts } }; r.sec += e.sec; if (full) r.plays++; if (e.skip) r.skips++
        val k = clave(e.artist); if (k.isNotEmpty()) { val a = ar.getOrPut(k) { ViejaA(k) }; a.sec += e.sec; if (full) a.plays++; a.songs.add(e.id) }
    }
    return Vieja(n, sec, plays, skips, radio, tr, ar, hours, dows, dset.size, first)
}
fun viejosPares(ev: List<Escucha>): Map<String, Double> {
    val m = HashMap<String, Double>()
    for (i in 1 until ev.size) {
        val a = ev[i - 1]; val b = ev[i]; if (a.net || b.net || a.id == b.id || b.ts - a.ts > 25 * 60000) continue
        val good = !b.skip && (b.pct >= 0.6 || b.sec >= 90); if (!good && !b.skip) continue
        val k = a.id + ">" + b.id; m[k] = (m[k] ?: 0.0) + (if (!good) -1.2 else if (b.el) 1.4 else 1.0)   // (la que elegiste tú dice más que la que vino sola)
    }
    return m
}
fun cerca(a: Double, b: Double) = abs(a - b) < 1e-6 * maxOf(1.0, abs(a))
fun iguales(v: Vieja, c: Cuenta): String {
    val mal = ArrayList<String>()
    if (v.n != c.n) mal.add("n ${v.n} ${c.n}"); if (!cerca(v.sec, c.sec)) mal.add("sec"); if (v.plays != c.plays) mal.add("veces ${v.plays} ${c.plays}"); if (v.skips != c.skips) mal.add("saltos ${v.skips} ${c.skips}")
    if (!cerca(v.radio, c.radioSec)) mal.add("radio ${v.radio} ${c.radioSec}"); if (v.days != c.days) mal.add("días ${v.days} ${c.days}"); if (v.first != c.first) mal.add("primera ${v.first} ${c.first}")
    for (h in 0 until 24) if (!cerca(v.hours[h], c.hours[h])) mal.add("hora $h"); for (d in 0 until 7) if (!cerca(v.dows[d], c.dows[d])) mal.add("día $d")
    val by = c.all.associateBy { it.id }; if (by.keys != v.c.keys) mal.add("canciones ${v.c.size} ${by.size}")
    for ((k, x) in v.c) { val y = by[k] ?: continue; if (!cerca(x.sec, y.sec) || x.plays != y.plays || x.skips != y.skips || x.last != y.last || x.title != y.title || x.artist != y.artist) { mal.add("la canción $k"); break } }
    if (c.artists.map { it.key }.toSet() != v.a.keys) mal.add("artistas ${v.a.keys} ${c.artists.map { it.key }}")
    for (y in c.artists) { val x = v.a[y.key] ?: continue; if (!cerca(x.sec, y.sec) || x.plays != y.plays || x.songs != y.songs) { mal.add("el artista ${y.key}"); break } }
    if (c.tracks.zipWithNext().any { (a, b) -> a.plays < b.plays || (a.plays == b.plays && a.sec < b.sec) }) mal.add("orden de canciones")
    if (c.artists.zipWithNext().any { (a, b) -> a.sec < b.sec }) mal.add("orden de artistas")
    return mal.joinToString("; ")
}

fun meses() {
    val a = ms(2024, 3, 9); val b = ms(2026, 12, 23, 20); val ev = inventa(a, b, 30000, Random(7)); val v = vieja(ev)
    // los meses, cada uno con las suyas (y la última de antes, para saber detrás de cuál va la primera)
    val porMes = LinkedHashMap<String, ArrayList<Escucha>>(); for (e in ev) porMes.getOrPut(Meses.clave(e.ts, MADRID)) { ArrayList() }.add(e)
    var antes: Escucha? = null
    val todos = porMes.map { (k, l) -> val (x, y) = Meses.limites(k, MADRID); Mes(k, x, y, MADRID).also { m -> for (e in l) { m.suma(e, antes); antes = e } } }
    mira("salen los 34 meses, de marzo de 2024 a diciembre de 2026", todos.size == 34 && todos.first().clave == "2024-03" && todos.last().clave == "2026-12", todos.map { it.clave })
    mira("cada escucha cae dentro de su mes", todos.all { m -> porMes[m.clave]!!.all { it.ts >= m.a && it.ts < m.b } })
    mira("un mes acaba donde empieza el siguiente", todos.zipWithNext().all { (x, y) -> x.b == y.a })
    mira("sumando meses sale lo mismo que mirándolas una a una", iguales(v, Meses.cuenta(todos, ::clave)).isEmpty(), iguales(v, Meses.cuenta(todos, ::clave)))
    val textos = todos.map { Json.str(it.guarda()) }; val leidos = textos.map { Mes.lee(Json.obj(Json.parse(it))!!, MADRID)!! }
    mira("guardados y vueltos a leer, también", iguales(v, Meses.cuenta(leidos, ::clave)).isEmpty(), iguales(v, Meses.cuenta(leidos, ::clave)))
    mira("un mes de unas 900 escuchas ocupa poco", textos.maxOf { it.length } < 30_000, textos.maxOf { it.length })
    val p0 = viejosPares(ev); val p1 = Meses.pares(leidos)
    mira("lo que pones detrás de cada una, igual", p0.keys == p1.keys && p0.all { (k, x) -> cerca(x, p1[k]!!) }, "${p0.size} y ${p1.size}: " + p0.filter { (k, x) -> !cerca(x, p1[k] ?: 0.0) }.entries.take(3))
    mira("un resumen de otra versión no vale: se rehace", Mes.lee(LinkedHashMap(todos[0].guarda()).also { it["v"] = 0 }, MADRID) == null)
}

fun main() {
    meses(); pruebaHistorial(); pruebaCuando(); pruebaPregunta(); pruebaAparatos(); pruebaPartes(); pruebaCitas(); pruebaSaludos(); pruebaContado(); pruebaCopia(); pruebaApuntes(); pruebaRetrato(); pruebaApego(); pruebaRecordar(); pruebaAcentos(); pruebaReconoce()
    println(if (fallos == 0) "\nTODO BIEN: $van de $van" else "\n$fallos MAL de $van"); if (fallos > 0) kotlin.system.exitProcess(1)
}
