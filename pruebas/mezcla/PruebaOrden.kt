// 6.2 · Prueba en el ordenador del orden de las mezclas (Armonia.kt) y del plan de las mezclas largas (Mezcla.kt).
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

    // ---- 2 · el plan de la mezcla larga (Mezcla.plan y Mezcla.fade)
    fun ana(bpm: Double, key: Int, dur: Double = 200.0, conf: Double = 4.0, sure: Double = 0.5) = Mezcla.Ana(mapOf("dur" to dur, "introStart" to 0.2, "outroEnd" to dur - 0.5,
        "fadeStart" to dur - 0.5, "bpm" to bpm, "conf" to conf, "gridIn" to 0.25, "gridOut" to dur - 19.75, "downIn" to 0.25, "downOut" to dur - 19.75, "barSure" to sure, "key" to key, "keyConf" to 0.5, "rms" to -12.0))
    val on = Mezcla.fade(ana(120.0, 0), ana(112.0, 0), 200.0, false, "auto", 8.0, false, true)
    check("larga: 32 compases si casan de tono y el ritmo es claro", on.style == 2 && on.stretch && on.xf > 60 && abs((on.swap ?: 0.0) - 32) < 0.01, "xf ${on.xf} swap ${on.swap} rate ${on.rate}")
    val mid = Mezcla.fade(ana(120.0, 0), ana(112.0, 2), 200.0, false, "auto", 8.0, false, true)
    check("larga: 16 compases si el tono no casa del todo", mid.style == 2 && abs(mid.xf - 32) < 1, "xf ${mid.xf} (tono ${Mezcla.keyCompat(0, 2)})")
    val shortB = Mezcla.fade(ana(120.0, 0), ana(112.0, 0, dur = 90.0), 200.0, false, "auto", 8.0, false, true)
    check("larga: más corta si la nueva dura poco (no se come más de media canción)", shortB.style == 2 && shortB.xf * (120 / 112.0) <= 0.5 * 90 + 0.5, "xf ${shortB.xf}")
    val off = Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "auto", 8.0, false, false)
    check("sin la opción: 8 s, y el ritmo se cuadra sin cambiar el tono (8.4 beta 3)", off.style == 2 && off.stretch && off.xf <= 16, "xf ${off.xf} style ${off.style}")

    // ---- 3 · los pasos de DJ nuevos (6.2): a golpes y subida
    val g = Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "golpes", 8.0, false, false)
    check("a golpes: dos compases, al ritmo de la otra y desde el primer pulso de la nueva", g.style == 4 && abs(g.xf - 4.0) < 0.01 && abs((g.rate ?: 0.0) - 120 / 118.0) < 1e-6 && abs(g.st - 0.25) < 0.01,
        "xf ${g.xf} rate ${g.rate} st ${g.st}")
    val gFar = Mezcla.fade(ana(120.0, 0), ana(112.0, 0), 200.0, false, "golpes", 8.0, false, false)
    check("a golpes: si cuadrar el ritmo cambiaría el tono, un filtro", gFar.style == 1, "style ${gFar.style}")
    val sb = Mezcla.fade(ana(120.0, 0), ana(118.0, 3), 200.0, false, "subida", 8.0, false, false)
    val barB = 240 / 118.0
    val k = (sb.st + sb.xf - 0.25) / barB
    check("subida: dos compases y la nueva entra justo en un primer pulso suyo", sb.style == 5 && abs(sb.xf - 4.0) < 0.01 && abs(k - Math.round(k)) < 1e-6 && sb.st >= 0, "xf ${sb.xf} st ${sb.st} (compás ${"%.3f".format(k)})")
    var nG = 0; var nS = 0; var nD = 0
    for (sd in 0 until 400) { val f = Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "auto", 8.0, false, false, sd * 7919); when (f.style) { 4 -> nG++; 5 -> nS++; 2 -> nD++ } }
    check("automática: casi siempre mezcla de DJ y a veces a golpes o una subida", nD > 200 && nG in 30..120 && nS in 30..120, "DJ $nD · a golpes $nG · subida $nS de 400")
    val same2 = (0 until 20).all { Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "auto", 8.0, false, false, 1234).style == Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "auto", 8.0, false, false, 1234).style }
    check("automática: las mismas dos canciones, el mismo truco", same2, "")

    // ---- 4 · 8.4 beta 3: por frases, como un DJ
    // (a: frases de 8 desde el compás 0 de eOut, fuerte hasta el 40 con parones en el 15 y el 31, y luego se apaga; b: intro
    // floja de 8 compases y luego fuerte)
    val eOut = List(57) { k -> if (k == 15 || k == 31) -20 else if (k < 40) -10 else -18 }
    val eIn = List(40) { k -> if (k < 8) -20 else -10 }
    fun anaF(bpm: Double, key: Int) = Mezcla.Ana(mapOf("dur" to 200.0, "introStart" to 0.2, "outroEnd" to 199.5, "fadeStart" to 199.5, "bpm" to bpm, "conf" to 4.0,
        "gridIn" to 0.25, "gridOut" to 180.25, "downIn" to 0.25, "downOut" to 180.25, "barSure" to 0.5, "key" to key, "keyConf" to 0.5, "rms" to -12.0,
        "eIn" to eIn, "eOut" to eOut, "eOutT" to 84.25, "eLoud" to -10, "e84" to 1))
    val fr = Mezcla.fade(anaF(120.0, 0), anaF(118.0, 0), 200.0, false, "auto", 8.0, false, false)
    check("por frases: la otra se va al acabar su última frase fuerte (no al final)", fr.style == 2 && abs(fr.at + fr.xf - 164.25) < 0.01, "acaba en ${fr.at + fr.xf} (de 200)")
    check("por frases: lo fuerte de la nueva llega justo cuando se va la otra", abs(fr.st + 4 * 240 / 118.0 - (0.25 + 8 * 240 / 118.0)) < 0.01 && abs((fr.swap ?: 0.0) - 6) < 0.01,
        "entra en ${"%.2f".format(fr.st)} s · graves a los ${fr.swap} s")
    check("por frases: el ritmo cuadrado sin cambiar el tono", fr.stretch && abs((fr.rate ?: 0.0) - 120 / 118.0) < 1e-6, "rate ${fr.rate}")
    val ec = Mezcla.fade(anaF(120.0, 0), anaF(90.0, 0), 200.0, false, "auto", 8.0, false, false)
    check("ritmos muy distintos: eco al acabar la frase y la nueva con su intro", ec.style == 3 && abs(ec.at + 2 * 0.5 - 164.25) < 0.01 && ec.st < 0.3, "style ${ec.style} at ${ec.at} st ${ec.st}")
    val old = Mezcla.fade(ana(120.0, 0), ana(118.0, 0), 200.0, false, "auto", 8.0, false, false)
    check("análisis de antes (sin compases): como antes, al final", old.style == 2 && old.at + old.xf > 190, "acaba en ${old.at + old.xf}")

    println(if (fails == 0) "TODO BIEN" else "$fails MAL")
    kotlin.system.exitProcess(if (fails == 0) 0 else 1)
}
