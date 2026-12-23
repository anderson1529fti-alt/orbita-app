// 6.2 · Prueba en el ordenador del orden de las mezclas (Armonia.kt) y del plan de cada cambio (Mezcla.kt).
// Uso: pruebas/mezcla/orden.sh
import kotlin.math.abs
import kotlin.random.Random

// (lo poco de la app que usa Mezcla.kt, de mentira)
object Prefs {
    val m = HashMap<String, Any?>()
    fun bool(k: String, d: Boolean): Boolean = (m[k] as? Boolean) ?: d
    fun num(k: String, d: Double): Double = (m[k] as? Number)?.toDouble() ?: d
    fun get(k: String): Any? = m[k]
    fun str(k: String, d: String): String = (m[k] as? String) ?: d
}
object Json {
    @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>
    fun s(v: Any?): String = v?.toString() ?: ""
}

var fails = 0
fun check(name: String, ok: Boolean, info: String) { println((if (ok) "BIEN  " else "MAL   ") + name + "  " + info); if (!ok) fails++ }

/** El orden de antes (arrangeArc de la 6.1). */
fun antes(ps: List<Armonia.Pieza>): List<String> = Armonia.forma(ps, "arco").map { ps[it].id }

class Medida(val tono: Double, val dj: Double, val choques: Int, val artista: Int, val forma: Double)
fun medir(ord: List<String>, ps: List<Armonia.Pieza>, forma: String): Medida {
    val by = ps.associateBy { it.id }; val o = ord.map { by[it]!! }
    var t = 0.0; var dj = 0; var ch = 0; var ar = 0
    for (i in 0 until o.size - 1) {
        val k = Mezcla.keyCompat(o[i].key, o[i + 1].key); t += k; if (k == 0.0) ch++
        if (Armonia.ritmo(o[i].bpm, o[i + 1].bpm) <= 0.45 && k > 0.0) dj++
        if (o[i].artist == o[i + 1].artist) ar++
    }
    val tgt = Armonia.forma(ps, forma).map { ps[it].e ?: 0.5 }
    var dev = 0.0; for (i in o.indices) dev += abs((o[i].e ?: 0.5) - tgt[i])
    return Medida(t / (o.size - 1), dj.toDouble() / (o.size - 1), ch, ar, dev / o.size)
}

fun biblioteca(n: Int, seed: Int): List<Armonia.Pieza> {
    val r = Random(seed)
    val artists = (1..(n / 3 + 2)).map { "artista$it" }
    return (0 until n).map { i ->
        val bpm = listOf(92.0, 96.0, 100.0, 105.0, 120.0, 124.0, 126.0, 128.0, 140.0, 174.0)[r.nextInt(10)] * (0.98 + r.nextDouble() * 0.04)
        Armonia.Pieza("c$i", 0.15 + r.nextDouble() * 0.8, bpm, r.nextInt(24), artists[r.nextInt(artists.size)])
    }
}

fun main() {
    // ---- 1 · el orden de las mezclas, en 200 mezclas de prueba de 8 a 24 canciones
    var a0 = 0.0; var a1 = 0.0; var d0 = 0.0; var d1 = 0.0; var c0 = 0; var c1 = 0; var r0 = 0; var r1 = 0; var f0 = 0.0; var f1 = 0.0; var ms = 0L; var same = true; var all = true
    val N = 200
    for (k in 0 until N) {
        val n = 8 + k % 17
        val ps = biblioteca(n, k)
        val old = antes(ps)
        val t0 = System.nanoTime()
        val new = Armonia.ordenar(ps, "arco", k.toLong(), Mezcla::keyCompat)
        ms += (System.nanoTime() - t0) / 1_000_000
        if (new != Armonia.ordenar(ps, "arco", k.toLong(), Mezcla::keyCompat)) same = false
        if (new.sorted() != ps.map { it.id }.sorted()) all = false
        val mo = medir(old, ps, "arco"); val mn = medir(new, ps, "arco")
        a0 += mo.tono; a1 += mn.tono; d0 += mo.dj; d1 += mn.dj; c0 += mo.choques; c1 += mn.choques; r0 += mo.artista; r1 += mn.artista; f0 += mo.forma; f1 += mn.forma
    }
    println(String.format("      antes: tono %.2f · pasos de DJ %.0f %% · choques de tono %d · mismo artista seguido %d · desvío del arco %.3f", a0 / N, 100 * d0 / N, c0, r0, f0 / N))
    println(String.format("      ahora: tono %.2f · pasos de DJ %.0f %% · choques de tono %d · mismo artista seguido %d · desvío del arco %.3f · %d ms en total", a1 / N, 100 * d1 / N, c1, r1, f1 / N, ms))
    check("están todas, y con la misma semilla sale lo mismo", all && same, "")
    check("casan mejor de tono", a1 / N > a0 / N + 0.15 && c1 < c0 / 3, String.format("%.2f → %.2f · choques %d → %d", a0 / N, a1 / N, c0, c1))
    check("más pasos se pueden mezclar como un DJ (ritmo y tono)", d1 > d0 * 1.4, String.format("%.0f %% → %.0f %%", 100 * d0 / N, 100 * d1 / N))
    check("menos veces el mismo artista seguido", r1 < r0 / 3 + 1, "$r0 → $r1")
    check("la energía sigue el arco (sube y al final baja)", f1 / N < 0.12, String.format("desvío medio %.3f (antes %.3f)", f1 / N, f0 / N))
    check("rápido", ms < 4000, "$ms ms para $N mezclas")
    // baja y sube: la energía va de verdad en esa dirección
    run {
        val ps = biblioteca(16, 7)
        val by = ps.associateBy { it.id }
        fun tend(o: List<String>): Double { val e = o.map { by[it]!!.e!! }; val h = e.size / 2; return e.takeLast(h).average() - e.take(h).average() }
        val dn = tend(Armonia.ordenar(ps, "baja", 1, Mezcla::keyCompat)); val up = tend(Armonia.ordenar(ps, "sube", 1, Mezcla::keyCompat))
        check("«algo tranquilo» acaba más tranquila y «algo con marcha» acaba con más marcha", dn < -0.2 && up > 0.2, String.format("baja %.2f · sube %.2f", dn, up))
    }
    // sin saber la energía: igual ordena por tono y ritmo
    run {
        var ch0 = 0; var ch1 = 0; var ok = true
        for (k in 0 until 50) {
            val q = biblioteca(14, 100 + k).map { Armonia.Pieza(it.id, null, it.bpm, it.key, it.artist) }
            val o = Armonia.ordenar(q, "arco", k.toLong(), Mezcla::keyCompat); if (o.size != 14) ok = false
            ch0 += medir(q.shuffled(Random(k)).map { it.id }, q, "arco").choques; ch1 += medir(o, q, "arco").choques
        }
        check("sin saber la energía, igual casan de tono", ok && ch1 < ch0 / 3, "choques en 50 mezclas: al azar $ch0, ordenadas $ch1")
    }

    // una mezcla muy larga (200 canciones) no tarda
    run {
        val ps = biblioteca(200, 3); val t0 = System.nanoTime()
        val o = Armonia.ordenar(ps, "arco", 3, Mezcla::keyCompat); val t = (System.nanoTime() - t0) / 1_000_000
        check("200 canciones: están todas y no tarda", o.sorted() == ps.map { it.id }.sorted() && t < 1500, "$t ms")
    }

    // ---- 2 · el plan de cada cambio (Mezcla.fade). 9.0 · La que se va suena siempre hasta su final (o hasta que ella sola se apaga)
    fun ana(bpm: Double, key: Int, dur: Double = 200.0, conf: Double = 4.0, sure: Double = 0.5, otros: Map<String, Any?> = emptyMap()) = Mezcla.Ana(mapOf("dur" to dur, "introStart" to 0.2, "outroEnd" to dur - 0.5,
        "fadeStart" to dur - 0.5, "bpm" to bpm, "conf" to conf, "gridIn" to 0.25, "gridOut" to dur - 19.75, "downIn" to 0.25, "downOut" to dur - 19.75, "barSure" to sure, "key" to key, "keyConf" to 0.5, "rms" to -12.0) + otros)
    fun f(a: Mezcla.Ana, b: Mezcla.Ana, estilo: String = "auto", largas: Boolean = false, seed: Int = 0) = Mezcla.fade(a, b, a.dur, false, estilo, 8.0, false, largas, seed)
    val a120 = ana(120.0, 0); val ultimo = 198.25   // (el último «uno» de una de 120: 180,25 + 9 compases de 2 s; a la mezcla se le suma lo que suena la nueva antes de su primer «uno», 0,25 s)
    val on = f(a120, ana(112.0, 0), largas = true)
    check("larga: 32 compases si casan de tono y el ritmo es claro, y los graves cambian a la mitad", on.style == 2 && abs(on.xf - 64) < 0.3 && abs(on.mark - 32) < 0.3 && abs(on.rate - 120 / 112.0) < 1e-6 && abs(on.at + on.xf - ultimo) < 0.01, "xf ${on.xf} cambio ${on.mark} velocidad ${on.rate}")
    val mid = f(a120, ana(112.0, 2), largas = true)
    check("larga: 16 compases si el tono no casa del todo", mid.style == 2 && abs(mid.xf - 32) < 0.3, "xf ${mid.xf} (tono ${Mezcla.keyCompat(0, 2)})")
    val shortB = f(a120, ana(112.0, 0, dur = 90.0), largas = true)
    check("larga: más corta si la nueva dura poco (no se come más de media canción)", shortB.style == 2 && shortB.xf * (120 / 112.0) <= 0.5 * 90 + 0.5, "xf ${shortB.xf}")
    val off = f(a120, ana(118.0, 0))
    check("sin la opción: los 8 s elegidos, en compases, y acaba en el último de la otra", off.style == 2 && abs(off.xf - 8) < 0.3 && abs(off.at + off.xf - ultimo) < 0.01, "xf ${off.xf} acaba en ${off.at + off.xf}")
    check("el primer «uno» de la nueva cae en un «uno» de la otra", abs((off.at + (0.25 - off.st) / off.rate - ultimo) / 2 - Math.rint((off.at + (0.25 - off.st) / off.rate - ultimo) / 2)) < 1e-3, "entra en ${off.at} desde ${off.st}")

    // ---- 3 · los pasos de DJ (6.2): a golpes y subida
    val g = f(a120, ana(118.0, 0), "golpes")
    check("a golpes: dos compases, al ritmo de la otra y desde el primer pulso de la nueva", g.style == 4 && abs(g.xf - 4.05) < 0.01 && abs(g.at + 4 - ultimo) < 0.01 && abs(g.rate - 120 / 118.0) < 1e-6 && abs(g.st - 0.25) < 0.01, "xf ${g.xf} velocidad ${g.rate} st ${g.st}")
    val gFar = f(a120, ana(96.0, 0), "golpes")
    check("a golpes, si los ritmos no se pueden cuadrar: un eco", gFar.style == 3, "estilo ${gFar.style}")
    val sb = f(a120, ana(118.0, 3), "subida")
    check("subida: dos compases, y el primer pulso de la nueva cae en el último «uno» de la otra", sb.style == 5 && abs(sb.at + sb.mark - ultimo) < 0.01 && abs(sb.mark - 4.0) < 0.01 && abs(sb.at + sb.wait + (0.25 - sb.st) - ultimo) < 0.01, "xf ${sb.xf} st ${sb.st} espera ${sb.wait}")
    val nDj = (0 until 200).count { f(a120, ana(118.0, 0), seed = it * 7919).style == 2 }
    check("automática: si casan, siempre como un DJ", nDj == 200, "$nDj de 200")
    val fuerte = ana(120.0, 0, otros = mapOf("eOut" to List(57) { -10 }, "eOutT" to 84.25, "eLoud" to -10)); val otra = ana(96.0, 6, otros = mapOf("eIn" to List(40) { -10 }))
    val es = (0 until 400).groupingBy { f(fuerte, otra, seed = it * 7919).style }.eachCount()
    check("automática: si no casan, casi siempre un eco y a veces una subida", (es[3] ?: 0) > 200 && (es[5] ?: 0) in 60..180 && es.keys == setOf(3, 5), "$es")
    check("automática: las mismas dos canciones, el mismo truco", (0 until 20).all { f(fuerte, otra, seed = 1234).style == f(fuerte, otra, seed = 1234).style }, "")

    // ---- 4 · las partes flojas
    val floja = f(a120, ana(118.0, 0, otros = mapOf("eIn" to List(40) { k -> if (k < 4) -24 else -10 })))
    check("si la nueva empieza flojita, su principio va por debajo y lo fuerte llega justo cuando se va la otra", floja.style == 2 && abs(floja.st + (floja.mark - floja.wait) * floja.rate - (0.25 + 4 * 240 / 118.0)) < 0.01 && abs(floja.at + floja.mark - ultimo) < 0.01,
        "entra en %.2f y cambia a los %.2f s".format(floja.st, floja.mark))
    val apaga = ana(120.0, 0, otros = mapOf("fadeStart" to 188.0))
    val ap = f(apaga, ana(118.0, 0)); val ap2 = f(apaga, ana(96.0, 6))
    check("si la otra se apaga sola, el cambio es donde empieza a apagarse, no antes", abs(ap.at + ap.mark - 188.25) < 0.01 && ap2.at + ap2.mark >= 188 && ap2.at + ap2.mark < 194, "de DJ en ${ap.at + ap.mark}, con eco en ${ap2.at + ap2.mark}")
    val ec = f(a120, ana(90.0, 0))
    check("ritmos muy distintos: un eco en su último compás y la nueva desde el principio", ec.style == 3 && abs(ec.at + ec.mark - ultimo) < 0.01 && ec.st < 0.3 && ec.ecoT > 0, "estilo ${ec.style} entra en ${ec.at + ec.mark} desde ${ec.st}")
    check("sin análisis: un fundido suave al final", Mezcla.fade(null, null, 200.0, false, "auto", 8.0, false, false).let { it.xf == 8.0 && it.at == 0.0 && it.style == 0 }, "")

    println(if (fails == 0) "TODO BIEN" else "$fails MAL")
    kotlin.system.exitProcess(if (fails == 0) 0 else 1)
}
