// 9.0 · Prueba en el ordenador de las ocho animaciones con las que se abre Órbita (EntradaCuentas.kt): que mientras se
// prepara no se vea nada de la app, que nada dé un salto (tampoco al soltarla, sea cuando sea), que todas acaben justo en
// tu Inicio, y que su reloj no se pierda nada aunque el móvil tarde.
// Uso: pruebas/entrada/entrada.sh
package prueba

import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private var fallos = 0; private var van = 0
private fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

private val OCHO = listOf("gota", "luz", "funda", "letras", "planeta", "onda", "barras", "amanecer")
private val SITIOS = linkedMapOf(
    "393×851" to Croquis.de(393f, 851f, 40f, false), "360×640" to Croquis.de(360f, 640f, 24f, false), "412×915" to Croquis.de(412f, 915f, 36f, false),
    "600×960" to Croquis.de(600f, 960f, 24f, false), "limpia" to Croquis.de(393f, 851f, 40f, true))
private val DIAS = listOf(5, 9)   // («LUNES» y «MIÉRCOLES»)

/** Cómo está todo en un momento. De cada cosa: cuánto se ve y, si se ve, dónde, su tamaño y su giro. */
private class Foto {
    val que = ArrayList<String>(); val v = ArrayList<FloatArray>()
    fun pon(n: String, ve: Float, x: Float = 0f, y: Float = 0f, sx: Float = 1f, sy: Float = sx, giro: Float = 0f) { que.add(n); v.add(floatArrayOf(ve, x, y, sx, sy, giro)) }
    fun pon(n: String, o: Postura, x: Float = 0f, y: Float = 0f) = pon(n, o.alfa, x + o.dx, y + o.dy, o.sx, o.sy, o.giro)
    private fun visto(a: FloatArray): Float = a[0] * (abs(a[3]) * 4f).coerceAtMost(1f) * (abs(a[4]) * 4f).coerceAtMost(1f)
    /** Lo más que cambia algo de una foto a otra (1: se nota) y qué es. */
    fun cambia(o: Foto): Pair<Float, String> {
        var m = 0f; var cual = ""
        for (i in que.indices) {
            val a = v[i]; val b = o.v[i]; val va = visto(a); val vb = visto(b); var d = abs(va - vb) / .05f; var q = "se ve"
            if (va > .02f && vb > .02f) for (k in 1..5) { val x = (if (k == 5) abs(sin((a[k] - b[k]) / 114.59f)) * 114.59f else abs(a[k] - b[k])) / (if (k < 3) .8f else if (k < 5) .02f else 3f); if (x > d) { d = x; q = listOf("", "x", "y", "ancho", "alto", "giro")[k] } }
            if (d > m || d.isNaN()) { m = if (d.isNaN()) 99f else d; cual = "${que[i]} ($q: ${a.joinToString { "%.3f".format(it) }} → ${b.joinToString { "%.3f".format(it) }})" }
        }
        return m to cual
    }
}

private val COSAS = listOf(30f to 66f, 345f to 66f, 100f to 160f, 196f to 200f, 196f to 480f, 196f to 540f, 60f to 610f, 150f to 610f, 240f to 610f, 335f to 610f, 80f to 690f, 88f to 760f, 250f to 760f)

private fun foto(o: Obertura, t: Float, v: Float, dias: Int = 9): Foto {
    o.pon(t, v); val g = o.g; val f = Foto(); val p = Postura(); val kx = g.W / 393f; val ky = g.H / 851f
    f.pon("Nova", o.nova, 0f, g.ny); f.pon("su luz en el suelo", o.suelo * o.nova.alfa); f.pon("su color", 1f, o.claridad * 40f, o.color * 40f); f.pon("sus ojos", o.nova.alfa * o.ojos); f.pon("su cuerpo", o.nova.alfa * o.cuerpo)
    val hay = o.plato * (if (o.corte < 0f) 1f else (o.corte / g.D * 6f).coerceAtMost(1f)) * ((.5f - o.hueco / g.D) * 6f).coerceIn(0f, 1f)
    f.pon("el plato", hay, 0f, o.platoY); f.pon("su recorte", hay, if (o.corte < 0f) g.D / 2 else o.corte, o.hueco); if (o !is EnFunda) f.pon("su giro", hay, o.giro * 20f)   // (en «Funda» el disco cae ya girando)
    val b = FloatArray(2); for (i in 0 until 12) { val a = i / 12f * 6.2831855f; o.aguja(a, b); f.pon("la barra $i del plato", b[0] * o.plato, 0f, b[1] * 30f) }
    f.pon("la barra de abajo", o.barra, 0f, (1f - o.barra) * 80f)
    for ((x, y) in listOf(g.cx to g.cy, 0f to 0f, g.W to g.H, g.W * .3f to g.H * .8f)) f.pon("la luz en $x $y", luzEn(o, x, y))
    for ((i, c) in COSAS.withIndex()) { o.pieza(c.first * kx, c.second * ky, p); f.pon("la cosa $i", p, c.first * kx, c.second * ky) }
    for (i in 0 until dias) { val x = letraX(g, i, dias); o.letra(i, dias, x, p); if (o.brota) p.alfa *= (1f - p.dy / (.98f * g.df)).coerceIn(0f, 1f); f.pon("la letra $i del día", p, x, g.dy) }
    if (o.nombre) for (i in 0 until 6) { o.suNombre(i, p); f.pon("la letra $i de ÓRBITA", p, 0f, 0f) }
    when (o) {
        is EnFunda -> { val ya = o.tapa.alfa <= 0f; o.primera(g.ax, g.ay, p); f.pon("la funda", max(o.tapa.alfa, p.alfa), if (ya) g.ax else o.tapa.x, if (ya) g.ay else o.tapa.y, (if (ya) g.aw else o.tapa.lado) / 100f); f.pon("su vuelta", max(o.tapa.alfa, p.alfa), if (ya) 0f else (o.tapa.ladea + 360f) % 180f, o.tapa.cabecea, 1f, 1f, o.tapa.giro); f.pon("el disco", o.disco.alfa, o.disco.x, o.disco.y, o.disco.lado / 100f); f.pon("cómo cae el disco", o.disco.alfa, o.disco.ladea, o.disco.cabecea) }
        is EnBarras -> for (i in 0 until 7) { f.pon("la barra $i", (o.alto(i) / 6f).coerceIn(0f, 1f), 0f, o.alto(i)); f.pon("el tope de la $i", (o.alto(i) / 6f).coerceIn(0f, 1f), 0f, o.tope(i)) }
        is EnOnda -> for (i in 0..6) { o.en((i / 3f - 1f) * o.largo / 2f); f.pon("la onda en $i", o.linea, o.px, o.py) }
        is EnPlaneta -> { f.pon("el planeta", o.planetaVe, o.px, o.py, o.planeta); f.pon("su anillo", o.anillo * ((o.hasta - o.desde) * 4f).coerceIn(0f, 1f), o.hasta * 40f, (o.hasta - o.desde) * 40f); f.pon("el anillo que cae", o.caida, o.caeR, o.caeY) }
        is EnAmanecer -> f.pon("el sol", o.sol, o.solR, o.solY)
        is EnGota -> if (t < o.tI) f.pon("la gota", 1f, 0f, o.gotaY) else f.pon("la gota", 1f, 0f, g.cy - 8f)   // (al llegar al agua desaparece en ella)
        else -> {}
    }
    return f
}
private fun letraX(g: Croquis, i: Int, n: Int): Float = g.dx - g.dw / 2 + (i + .5f) * g.dw / n
private fun luzEn(o: Obertura, x: Float, y: Float): Float { if (o.foco1 <= 0f) return o.luz; val d = hypot(x - o.focoX, y - o.focoY); return o.luz * (1f - ((d - o.foco0) / (o.foco1 - o.foco0)).coerceIn(0f, 1f)) }

/** Si entre [a] y [b] algo da un salto: lo busca partiendo por la mitad, hasta casi el mismo instante. */
private fun salto(a: Float, b: Float, fa: Foto, fb: Foto, f: (Float) -> Foto): String? {
    var l = a; var r = b; var fl = fa; var fr = fb; if (fl.cambia(fr).first < 1f) return null
    repeat(12) { val m = (l + r) / 2; if (m > l && m < r) { val fm = f(m); if (fl.cambia(fm).first >= fm.cambia(fr).first) { r = m; fr = fm } else { l = m; fl = fm } } }
    val (d, q) = fl.cambia(fr); return if (d < 1f) null else "a los %.4f s: %s".format(l, q)
}

private fun cadaUna() { OCHO.map { id -> val l = ArrayList<Triple<String, Boolean, Any?>>(); l to kotlin.concurrent.thread { unaA(id) { q, ok, d -> l.add(Triple(q, ok, d)) } } }.forEach { (l, h) -> h.join(); for (x in l) mira(x.first, x.second, x.third) } }
private fun unaA(id: String, mira: (String, Boolean, Any?) -> Unit) {
    val r = Random(7)
    run {
        val o = Oberturas.de(id)
        if (o == null) { mira("$id: existe", false, ""); return }
        var malDentro = ""; var malFin = ""; var malOscuro = ""; var malSalto = ""; var malAntes = ""; var malNumero = ""; var malUnion = ""
        for ((sitio, g) in SITIOS) for (dias in DIAS) for (vs in listOf(0f, .31f, 1.07f, 2.9f + r.nextFloat(), 7.3f + r.nextFloat())) {
            o.prepara(g); val donde = "$sitio, soltada a los %.2f: ".format(vs)
            // mientras Órbita se prepara: a oscuras, y lo que se mueve va seguido
            var ant = 0f; var fa = foto(o, o.t0, 0f, dias); while (ant < minOf(vs, 3f)) { val b = minOf(ant + 1 / 60f, vs); if (b <= ant) break; val fb = foto(o, o.t0, b, dias); salto(ant, b, fa, fb) { foto(o, o.t0, it, dias) }?.let { if (malAntes.isEmpty()) malAntes = donde + it }; ant = b; fa = fb }
            foto(o, o.t0, vs, dias).let { f -> for (i in f.que.indices) if (f.v[i][0] > .004f && (f.que[i].startsWith("la cosa") || f.que[i].contains("del día") || f.que[i].contains("luz en") || f.que[i].startsWith("la barra de abajo") || f.que[i].startsWith("el plato") || (f.que[i] == "Nova" && f.v[i][2] > -g.r && f.v[i][1] > -g.cx - g.r)) && malOscuro.isEmpty()) malOscuro = donde + f.que[i] + " " + f.v[i].joinToString() }
            val a = foto(o, o.t0, vs, dias); val t0 = o.suelta(vs)
            // al soltarla: la misma imagen, un instante después
            foto(o, t0, vs, dias).cambia(a).let { (d, q) -> if (d > .05f && malUnion.isEmpty()) malUnion = "$donde$d $q" }
            var t = t0; fa = foto(o, t0, vs, dias)
            while (t < o.dura) { val b = minOf(t + 1 / 90f, o.dura); val fb = foto(o, b, vs + (b - t0), dias); salto(t, b, fa, fb) { foto(o, it, vs + (it - t0), dias) }?.let { if (malSalto.isEmpty()) malSalto = donde + it }; t = b; fa = fb
                fb.let { f -> for (i in f.que.indices) { val x = f.v[i]; if (x.any { !it.isFinite() } && malNumero.isEmpty()) malNumero = donde + "a los $t: " + f.que[i] + " " + x.joinToString(); if ((x[0] < 0f || x[0] > 1.0001f || (!f.que[i].contains("funda") && !f.que[i].contains("disco") && (x[3] > 2.6f || x[4] > 2.6f))) && malDentro.isEmpty()) malDentro = donde + "a los $t: " + f.que[i] + " " + x.joinToString() } } }
            // al final: tu Inicio, exactamente
            o.pon(o.dura, vs + o.dura - t0); val p = Postura(); val b = FloatArray(2)
            fun esta(q: String, x: Postura) { if ((abs(x.alfa - 1f) > .004f || abs(x.dx) > .3f || abs(x.dy) > .3f || abs(x.sx - 1f) > .004f || abs(x.sy - 1f) > .004f || abs(sin(x.giro / 57.29578f)) > .004f || cos(x.giro / 57.29578f) < 0f) && malFin.isEmpty()) malFin = "$donde$q ${x.alfa} ${x.dx} ${x.dy} ${x.sx} ${x.sy} ${x.giro}" }
            esta("Nova", o.nova); for (c in COSAS) { o.pieza(c.first * g.W / 393f, c.second * g.H / 851f, p); esta("la cosa de $c", p) }; o.pieza(g.cx, g.H, p); esta("lo de más abajo", p)
            o.primera(g.ax, g.ay, p); esta("la primera funda", p); for (i in 0 until dias) { o.letra(i, dias, letraX(g, i, dias), p); esta("la letra $i", p) }
            if (o.nombre) for (i in 0 until 6) { o.suNombre(i, p); if (p.alfa * abs(p.sy) > .004f && malFin.isEmpty()) malFin = "$donde aún se ve ÓRBITA" }
            for (i in 0 until 12) { o.aguja(i / 12f * 6.28f, b); if ((b[0] < .998f || abs(b[1]) > .02f) && malFin.isEmpty()) malFin = "$donde la barra $i del plato ${b[0]} ${b[1]}" }
            val fin = listOf("plato" to o.plato, "luz" to o.luz, "barra" to o.barra, "suelo" to o.suelo, "claridad" to o.claridad, "color" to o.color, "cuerpo" to o.cuerpo, "ojos" to o.ojos, "giro" to o.giro)
            for ((n, x) in fin) if (abs(x - 1f) > .004f && malFin.isEmpty()) malFin = "$donde$n $x"
            if ((abs(o.platoY) > .3f || abs(o.vinilo) > .3f || o.hueco > .3f || (o.corte >= 0f && o.corte < g.D / 2) || (o.foco1 > 0f && o.foco0 < hypot(g.W, g.H)) || o.modo != -1) && malFin.isEmpty()) malFin = "${donde}platoY ${o.platoY} vinilo ${o.vinilo} hueco ${o.hueco} corte ${o.corte} foco ${o.foco0} modo ${o.modo}"
        }
        mira("$id: mientras Órbita se prepara no se ve nada de la app", malOscuro.isEmpty(), malOscuro)
        mira("$id: mientras se prepara, nada da un salto", malAntes.isEmpty(), malAntes)
        mira("$id: al soltarla sigue justo donde estaba", malUnion.isEmpty(), malUnion)
        mira("$id: nada da un salto hasta el final", malSalto.isEmpty(), malSalto)
        mira("$id: todos los números son buenos", malNumero.isEmpty() && malDentro.isEmpty(), malNumero + malDentro)
        mira("$id: acaba justo en tu Inicio", malFin.isEmpty(), malFin)
        // lo que hace Nova
        val gu = o.guion; val ts = gu.map { it.t }
        mira("$id: lo que pasa va en orden y dentro de lo que dura", ts == ts.sorted() && ts.last() < o.dura && ts.first() >= 0f, ts)
        mira("$id: dice su frase una vez y saluda una vez", gu.count { it.que == Que.FRASE } == 1 && gu.count { it.cual == "SALUDA" } == 1, gu.map { it.cual })
        mira("$id: dura entre 2,5 y 3,5 segundos", o.dura in 2.5f..3.5f, o.dura)
    }
}

/** Las caras, los gestos y lo que le pasa: con los nombres de verdad de la mascota. */
private fun nombres(app: File) {
    fun enum(f: String, n: String): Set<String> { val s = File(app, f).readText(); val i = s.indexOf("enum class $n"); if (i < 0) return emptySet(); val a = s.indexOf('{', i); val b = s.indexOf("\n}", a).let { x -> val y = s.indexOf(" }", a); if (y in (a + 1) until (if (x < 0) Int.MAX_VALUE else x)) y else x }; return Regex("[A-Z][A-Z_]+").findAll(s.substring(a, b)).map { it.value }.toSet() }
    val caras = enum("MascotaBailes.kt", "Cara"); val gestos = enum("MascotaBailes.kt", "Gesto"); val sucesos = enum("MascotaNucleo.kt", "Suceso")
    mira("se leen los nombres de la mascota", caras.size > 20 && gestos.size > 20 && sucesos.size > 15, "$caras $gestos $sucesos")
    val malos = OCHO.mapNotNull { Oberturas.de(it) }.flatMap { o -> o.guion.filter { m -> when (m.que) { Que.CARA -> m.cual !in caras || m.dura <= 0f; Que.GESTO -> m.cual !in gestos; Que.SUCESO -> m.cual !in sucesos; Que.MIRA -> m.dura <= 0f; Que.FRASE -> false } }.map { "${o.id} ${it.que} ${it.cual}" } }
    mira("todo lo que se le pide a Nova existe", malos.isEmpty(), malos)
}

/** Las letras dan vueltas antes de soltarlas: salga cuando salga, cada una se va desde el mismo sitio. */
private fun letras() {
    val o = Oberturas.de("letras") as? EnLetras ?: return mira("letras: existe", false); val g = SITIOS.values.first(); val p = Postura(); val r = Random(3)
    var malo = ""; var t0s = ArrayList<Float>()
    repeat(200) {
        o.prepara(g); val vs = r.nextFloat() * 9f; val t0 = o.suelta(vs); t0s.add(t0); val x = ArrayList<Pair<Float, Float>>()
        for (i in 0 until 6) { val s = o.sale(i); o.pon(s, vs + s - t0); o.suNombre(i, p); x.add(p.dx to p.dy) }
        if (x.any { hypot(it.first - x[0].first, it.second - x[0].second) > 1.5f } || x[0].first > g.cx - 60f) malo = "$vs $x"
    }
    var tiron = ""; o.prepara(g); val t0 = o.suelta(2.3f); fun en(i: Int, t: Float): Pair<Float, Float> { o.pon(t, 2.3f + t - t0); o.suNombre(i, p); return p.dx to p.dy }
    for (i in 0 until 6) { val s = o.sale(i); val a = en(i, s - .02f); val b = en(i, s - .01f); val c = en(i, s + .001f); val d = en(i, s + .011f); val antes = hypot(b.first - a.first, b.second - a.second); val luego = hypot(d.first - c.first, d.second - c.second); if (abs(antes - luego) > .12f * antes || antes < 1f) tiron = "$i: $antes → $luego" }
    mira("letras: salen con la velocidad que llevaban", tiron.isEmpty(), tiron)
    mira("letras: cada una sale disparada desde el mismo sitio, a la izquierda", malo.isEmpty(), malo)
    mira("letras: al soltarla queda al menos un tercio de segundo de vuelta, y como mucho una y pico", t0s.all { it in -.21f..(.751f) } && t0s.max() - t0s.min() > .8f, "${t0s.min()} ${t0s.max()}")
}

/** El reloj: espera a oscuras, no corre de más si el móvil se atasca, y no se salta nada de lo que pasa. */
private fun reloj() {
    val r = Random(11)
    for (id in OCHO) {
        val o = Oberturas.de(id) ?: continue; o.prepara(SITIOS.values.first()); val m = Marcha(o); val hecho = ArrayList<Marca>(); var malo = ""
        repeat(30) { m.paso(.016f) { hecho.add(it) }; if (o.t != o.t0) malo = "corre sin soltarla" }
        if (hecho.isNotEmpty()) malo = "hace cosas sin soltarla"; if (abs(o.v - .48f) > .001f) malo = "lleva ${o.v}"
        m.suelta(); var n = 0; var ant = o.t; val dts = floatArrayOf(.0083f, .0167f, .033f)
        while (!m.fin && n < 5000) { val dt = if (n == 9 || n == 31) .4f else dts[r.nextInt(3)]; m.paso(dt) { hecho.add(it) }; n++; if (o.t - ant > .0501f) malo = "ha corrido ${o.t - ant} de golpe"; ant = o.t }
        mira("$id: el reloj espera, no salta y acaba", malo.isEmpty() && m.fin && o.t == o.dura, "$malo ${m.fin} ${o.t}")
        mira("$id: cada cosa pasa una vez y en su orden", hecho == o.guion.toList(), hecho.map { it.t })
    }
    // (y con un parón muy largo en medio —se ha ido a otra app—, al volver sigue por donde iba)
    run { val o = Oberturas.de("gota")!!; o.prepara(SITIOS.values.first()); val m = Marcha(o); m.suelta(); repeat(40) { m.paso(.0167f) {} }; val a = o.t; m.paso(9f) {}; val b = o.t; m.paso(.0167f) {}; mira("tras un parón muy largo, sigue por donde iba", b - a < .051f && o.t - b < .017f, "$a $b ${o.t}") }
    // un toque: lo que queda, deprisa; y si aún se está preparando, se recuerda
    val o = Oberturas.de("planeta")!!; o.prepara(SITIOS.values.first()); val m = Marcha(o); val h = ArrayList<Marca>(); repeat(20) { m.paso(.016f) { h.add(it) } }; m.suelta(); repeat(30) { m.paso(.016f) { h.add(it) } }
    m.deprisa(); var s = 0f; var paso = 0f; while (!m.fin && s < 9f) { val a = o.t; m.paso(.0083f) { h.add(it) }; paso = max(paso, o.t - a); s += .0083f }
    mira("al tocarla, lo que queda pasa deprisa", s in .2f.. .75f && paso < .06f, "$s $paso"); mira("y no se pierde nada", h == o.guion.toList(), h.size)
    val o2 = Oberturas.de("gota")!!; o2.prepara(SITIOS.values.first()); val m2 = Marcha(o2); val h2 = ArrayList<Marca>(); m2.paso(.016f) { h2.add(it) }; m2.deprisa(); mira("tocarla mientras se prepara no la suelta", !m2.suelta && !m2.fin)
    m2.suelta(); m2.paso(.016f) { h2.add(it) }; mira("pero en cuanto está lista, ya está", m2.fin && h2.count { it.que == Que.FRASE } == 1 && o2.t == o2.dura, "${m2.fin} ${o2.t} ${h2.map { it.cual }}")
    // un mínimo a oscuras, para que se vea lo que hay
    mira("ninguna se suelta sin que se haya visto lo que hay antes", OCHO.mapNotNull { Oberturas.de(it) }.all { it.minimo in .2f..1.1f })
}

/** Un móvil de mentira para el relevo: cada cuánto dibuja ([ms]), cuándo está todo listo y cuándo contesta la capa de encima. */
private class Movil9(val o: Obertura, val r: Relevo, val ms: Float = 16.7f, val lista: Float = 1f, val nova: Float = 1f, val revela: Boolean = true, val contesta: Float = .03f, val capa: Boolean = true) {
    var v = 0f; val marcas = ArrayList<Marca>(); val fases = ArrayList<Relevo.Fase>(); val cuando = HashMap<Relevo.Fase, Float>(); var pedida = -1f; var saltos = 0f; var antes = true
    fun corre(hasta: Float, cada: (Movil9) -> Unit = {}) {
        while (v < hasta && r.fase != Relevo.Fase.FIN) {
            v += ms / 1000; val t0 = o.t; val ant = r.fase; if (pedida >= 0f && capa && v - pedida >= contesta) r.quitada((v * 1e9).toLong())
            val f = r.paso((v * 1e9).toLong(), v, v >= lista, v >= nova, revela) { marcas.add(it) }
            if (fases.lastOrNull() != f) { fases.add(f); cuando[f] = v }; if (f == Relevo.Fase.QUITA && pedida < 0f) pedida = v
            if (f != Relevo.Fase.CORRE && f != Relevo.Fase.FIN && o.t != o.t0) antes = false; if (f == Relevo.Fase.CORRE && ant == f) saltos = max(saltos, o.t - t0); cada(this) // (al soltarla, «Letras» entra por donde iba su vuelta)
        }
    }
}
private fun relevo() {
    fun nuevo(id: String, quieta: Boolean = false, calma: Int = 1): Pair<Obertura, Relevo> { val o = Oberturas.de(id)!!; o.prepara(SITIOS.values.first()); return o to Relevo(o, quieta, calma = calma) }
    val E = Relevo.Fase.ESPERA; val N = Relevo.Fase.ENSAYO; val P = Relevo.Fase.PULSO; val Q = Relevo.Fase.QUITA; val C = Relevo.Fase.CORRE; val V = Relevo.Fase.VELO; val F = Relevo.Fase.FIN
    for (id in OCHO) {
        val (o, r) = nuevo(id); val ens = ArrayList<Int>(); val m = Movil9(o, r, lista = .4f, nova = .5f); m.corre(12f) { if (r.fase == N) ens.add(r.ensayo) }
        mira("$id: espera, ensaya a oscuras, coge el paso, se quita la capa y corre", m.fases == listOf(E, N, P, Q, C, F), m.fases)
        mira("$id: hasta que se quita la capa, quieta en su primer momento", m.antes); mira("$id: ensaya cada momento una vez", ens == ens.indices.toList() && ens.size in 6..12, ens)
        mira("$id: se ha visto lo que hay antes, y no se hace esperar", (m.cuando[Q] ?: 0f) >= o.minimo && (m.cuando[C] ?: 9f) < max(o.minimo, .5f) + .5f, "${m.cuando[Q]} ${m.cuando[C]} ${o.minimo}")
        mira("$id: con la capa quitada, todo pasa y en su orden", m.marcas == o.guion.toList() && m.saltos < .051f, "${m.marcas.size} ${m.saltos}")
    }
    run { val (o, r) = nuevo("gota"); val m = Movil9(o, r, lista = 3f, nova = 3f); m.corre(2.9f); mira("mientras Órbita no está lista, no se va", m.fases == listOf(E) && o.t == o.t0, m.fases) }
    run { val (o, r) = nuevo("gota"); val m = Movil9(o, r, lista = 99f); m.corre(12f); mira("si Órbita no llega nunca, a los ocho segundos se desvanece", m.fases == listOf(E, P, Q, V, F) && (m.cuando[Q] ?: 0f) in 8f..8.8f, "${m.fases} ${m.cuando[Q]}") }
    run { val (o, r) = nuevo("gota", calma = 5); val m = Movil9(o, r, lista = 20f, nova = 24f); m.corre(40f); mira("en el emulador, que va despacio, se la espera más", m.fases == listOf(E, N, P, Q, C, F) && (m.cuando[N] ?: 0f) in 24f..24.2f, "${m.fases} ${m.cuando[N]}") }
    run { val (o, r) = nuevo("onda"); val m = Movil9(o, r, lista = .5f, nova = 99f); m.corre(12f); mira("si Nova no llega, no se la espera más de un rato", m.fases.last() == F && C in m.fases && (m.cuando[N] ?: 9f) in 1.5f..1.9f, m.cuando[N]) }
    run { val (o, r) = nuevo("onda"); val m = Movil9(o, r, lista = .5f, nova = 99f, revela = false); m.corre(12f); mira("si se abre en otra pantalla no hay nada que esperar: se desvanece", m.fases == listOf(E, P, Q, V, F) && (m.cuando[P] ?: 9f) < .55f && o.t == o.t0, "${m.fases} ${m.cuando[P]}")
        mira("y Nova dice su frase igual, y saluda", m.marcas.map { it.que } == listOf(Que.FRASE, Que.SUCESO) && m.marcas.last().cual == "SALUDA", m.marcas.map { it.cual }) }
    run { val (o, r) = nuevo("planeta", quieta = true); o.pon(1.43f, 1.6f); val m = Movil9(o, r, lista = .2f); var movida = false; m.corre(12f) { if (o.t != 1.43f || o.v != 1.6f) movida = true }
        mira("sin animaciones: una imagen quieta que se desvanece", m.fases == listOf(E, P, Q, V, F) && !movida && (m.cuando[V] ?: 0f) >= .45f && m.cuando[F]!! - m.cuando[V]!! < .4f, "${m.fases} $movida ${m.cuando[V]}") }
    run { val (o, r) = nuevo("luz"); val m = Movil9(o, r, lista = 1f); m.corre(.3f); r.toca(); m.corre(.9f); val quieta = r.fase == E; m.corre(12f); mira("tocarla mientras espera: en cuanto está lista, se desvanece deprisa", quieta && m.fases == listOf(E, P, Q, V, F) && m.cuando[F]!! - m.cuando[V]!! < .34f && m.cuando[V]!! < 1.3f, "${m.fases} ${m.cuando}") }
    run { val (o, r) = nuevo("luz"); val m = Movil9(o, r, lista = .2f, nova = .2f); m.corre(12f) { if (it.cuando[P] != null && it.pedida < 0f) r.toca() }; mira("tocarla con todo casi listo, también", m.fases.takeLast(3) == listOf(Q, V, F) && C !in m.fases, m.fases) }
    run { val (o, r) = nuevo("planeta"); val m = Movil9(o, r, lista = .2f, nova = .2f, contesta = .2f); m.corre(12f) { if (r.fase == Q) r.toca() }; mira("tocarla justo en el relevo: corre, pero deprisa", m.fases.last() == F && C in m.fases && m.cuando[F]!! - m.cuando[C]!! < .8f && m.marcas.size == o.guion.size, "${m.cuando[F]!! - m.cuando[C]!!} ${m.marcas.size}") }
    run { val (o, r) = nuevo("barras"); val m = Movil9(o, r, lista = .2f, nova = .2f); m.corre(12f) { if (r.fase == C && o.t > 1f) r.toca() }; mira("tocarla mientras se abre: lo que queda, deprisa", m.cuando[F]!! - m.cuando[C]!! < o.dura - o.t0 - .8f && m.marcas == o.guion.toList(), "${m.cuando[F]!! - m.cuando[C]!!}") }
    run { val (o, r) = nuevo("funda"); val m = Movil9(o, r, lista = .2f, nova = .2f, capa = false); m.corre(12f); mira("si la capa de encima no contesta, sigue igual", m.fases.last() == F && m.cuando[C]!! - m.cuando[Q]!! in .4f.. .7f, "${m.cuando[C]!! - m.cuando[Q]!!}") }
    run { val (o, r) = nuevo("funda"); val m = Movil9(o, r, lista = .2f, nova = .2f, ms = 90f); m.corre(20f); mira("en un móvil lento tampoco se queda esperando el paso", m.fases.last() == F && m.cuando[Q]!! - m.cuando[P]!! < .85f, "${m.cuando[Q]!! - m.cuando[P]!!}") }
    // (el emulador, sin tarjeta gráfica: un fotograma cada 0,35 s; a cámara lenta, abrirse le costaba 17 segundos)
    for (id in OCHO) { val (o, r) = nuevo(id); val m = Movil9(o, r, lista = .4f, nova = .5f, ms = 350f); m.corre(40f); val ensaya = (m.cuando[P] ?: 99f) - (m.cuando[N] ?: 0f); val abre = (m.cuando[F] ?: 99f) - (m.cuando[C] ?: 0f)
        mira("$id: en un móvil muy lento ni el ensayo ni el estreno se eternizan", ensaya <= 1.6f && abre <= o.dura - o.t0 + 2f && m.marcas == o.guion.toList(), "ensaya $ensaya, abre $abre de ${o.dura - o.t0}, ${m.marcas.size}") }
    run { val (o, r) = nuevo("funda"); val m = Movil9(o, r, lista = .2f, nova = .2f); m.corre(1.2f); r.acaba(); mira("si algo se abre encima, se acaba ahí", r.fase == F && r.paso(2_000_000_000L, 2f, true, true, true) {} == F) }
    run { val (o, r) = nuevo("gota"); val m = Movil9(o, r, lista = .2f, revela = false); val us = ArrayList<Float>(); m.corre(12f) { if (r.fase == V) us.add(r.u) }; mira("se desvanece poco a poco, de 0 a 1", us.size > 20 && us.first() < .1f && us.last() > .9f && us.zipWithNext().all { it.second > it.first }, us) }
}

private fun cual() {
    val r = Random(5); var bolsa = ""; var ult = ""; val sale = ArrayList<String>()
    repeat(160) { val s = Oberturas.toca("azar", bolsa, ult, true, r)!!; bolsa = s.bolsa; ult = s.sale; sale.add(s.sale) }
    mira("al azar salen las ocho antes de repetir", sale.chunked(8).all { it.toSet() == OCHO.toSet() }, sale.take(9))
    mira("sin la mascota no sale «Luz», que son sus ojos", (0 until 100).all { Oberturas.toca("azar", "luz,gota", "", false, r)!!.sale != "luz" } && Oberturas.toca("luz", "", "", false, r)!!.sale != "luz")
    val f = Oberturas.toca("onda", "luz,gota", "gota", true, r)!!; mira("con una elegida sale esa, y la bolsa se queda como estaba", f.sale == "onda" && f.bolsa == "luz,gota", "${f.sale} ${f.bolsa}")
    mira("con «Ninguna», ninguna", Oberturas.toca("no", "", "", true, r) == null)
    mira("lo que no existe, al azar", Oberturas.toca("no-sé", "", "", true, r)!!.sale in OCHO)
}

private fun sitio() {
    for ((n, g) in SITIOS) { val t = g.texto(); val h = Croquis.lee(t); mira("$n: el sitio de cada cosa se guarda y se lee igual", h != null && h.texto() == t && abs(h.cy - g.cy) < .1f && abs(h.dw - g.dw) < .1f, t) }
    val bien = SITIOS.values.first().texto()
    mira("lo que está mal guardado no vale", listOf("", "1 2 3", bien.replace(' ', ','), "$bien 4", bien.replaceFirst(Regex("[0-9.]+"), "NaN"), bien.replaceFirst(Regex("[0-9.]+"), "-20"), bien.replaceFirst(Regex("[0-9.]+"), "0")).all { Croquis.lee(it) == null }, listOf("", "1 2 3", bien.replace(' ', ','), "$bien 4", bien.replaceFirst(Regex("[0-9.]+"), "NaN"), bien.replaceFirst(Regex("[0-9.]+"), "-20"), bien.replaceFirst(Regex("[0-9.]+"), "0")).map { Croquis.lee(it) != null })
    val a = SITIOS.values.first(); val b = SITIOS.getValue("412×915"); mira("de un sitio a otro, poco a poco", a.hacia(b, 0f).texto() == a.texto() && a.hacia(b, 1f).texto() == b.texto() && abs(a.hacia(b, .5f).cy - (a.cy + b.cy) / 2) < .01f)
    // (en la maqueta aprobada, a 393×851: el centro del disco a la mitad del ancho, Nova por encima de él, y el disco más ancho que ella)
    for ((n, g) in SITIOS) mira("$n: las cuentas ponen a Nova sobre su disco", abs(g.cx - g.W / 2) < .01f && g.ny < g.cy && g.cy - g.ny < 1.4f * g.N && g.D > 1.6f * g.r && g.cy < g.H * .62f && g.dy < g.ny && g.dw <= g.W - 40f + .1f && g.ay > g.cy, g.texto())
}

fun main(a: Array<String>) {
    cadaUna(); letras(); reloj(); relevo(); cual(); sitio(); nombres(File(a[0]))
    println("\n$van pruebas, $fallos mal"); if (fallos > 0) kotlin.system.exitProcess(1)
}
