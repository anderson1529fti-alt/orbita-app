// 9.0 · Prueba en el ordenador de lo que piensa Nova para proponer una Mezcla de DJ (Sesion.kt): qué canciones casan, en qué
// orden, cómo se une cada una con la siguiente, cambiar una sin romper lo de al lado y cuánto dura. Lo que la hoja dice de cada
// unión se compara con lo que hace de verdad el planificador de las mezclas (NovaRemix.mezcla).
// Uso: pruebas/sesion/sesion.sh
import kotlin.math.abs
import kotlin.random.Random

// (lo que Mezcla.kt pide de la app y aquí no hace falta)
object Prefs { fun get(k: String): Any? = null; fun bool(k: String, d: Boolean) = d; fun num(k: String, d: Double) = d; fun str(k: String, d: String) = d }
object Json { fun s(v: Any?): String = v?.toString() ?: ""; @Suppress("UNCHECKED_CAST") fun obj(v: Any?): Map<String, Any?>? = v as? Map<String, Any?> }

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

const val DO = 0; const val DOS = 1; const val RE = 2; const val SOL = 7; const val FA = 5; const val LAm = 21; const val FAS = 6
var nId = 0
fun can(bpm: Double, tono: Int = DO, energia: Double = .5, gusto: Double = .5, artista: String = "Artista ${nId}", titulo: String = "Canción ${nId}", dura: Double = 200.0, conf: Double = 3.0, generos: Set<String> = emptySet(), medida: Boolean = true, ana: Mezcla.Ana? = null) =
    Sesion.Cancion("c${nId++}", titulo, artista, dura, if (medida) bpm else 0.0, if (medida) conf else 0.0, if (medida) tono else -1, if (medida) energia else .5, gusto, generos, medida, ana)
fun une(a: Sesion.Cancion, b: Sesion.Cancion, pistas: Boolean = false) = Sesion.juntas(listOf(a, b), pistas)[0]
fun Sesion.Junta.dice() = "$como «$texto» $sube"

fun uniones() {
    val C = Sesion.Como.values().associateBy { it.name }
    une(can(100.0), can(100.0)).let { mira("mismo ritmo y mismo tono: se funden", it.como == C["FUNDE"] && it.texto == "Mismo ritmo y mismo tono", it.dice()) }
    une(can(100.0), can(101.0, SOL)).let { mira("mismo ritmo y tono de al lado: lo dice", it.como == C["FUNDE"] && it.texto == "Mismo ritmo y tonos vecinos", it.dice()) }
    une(can(171.0), can(85.5, LAm)).let { mira("un reguetón a 171 es a 85,5: mismo ritmo", it.como == C["FUNDE"] && it.texto == "Mismo ritmo y tonos vecinos", it.dice()) }
    // (9.0 beta 2 · la rueda del ritmo no tiene borde: 140 y 142 son casi iguales, no una el doble de la otra)
    for ((x, y) in listOf(140.0 to 142.0, 142.0 to 140.0, 139.0 to 71.0, 69.0 to 141.0)) une(can(x), can(y)).let { mira("$x y $y son el mismo ritmo: se funden", it.como == C["FUNDE"] && it.texto == "Mismo ritmo y mismo tono", it.dice()) }
    une(can(100.0), can(107.0, SOL)).let { mira("un 7 % más rápida: ritmos parecidos, se funden", it.como == C["FUNDE"] && it.texto == "Ritmos parecidos y tonos vecinos", it.dice()) }
    une(can(100.0), can(114.0, SOL)).let { mira("un 14 % más rápida: lo dice", it.como == C["RAMPA"] && it.texto == "Un poco más rápida que la de antes", it.dice()) }
    une(can(114.0), can(100.0, SOL)).let { mira("un 14 % más lenta: también", it.como == C["RAMPA"] && it.texto == "Un poco más lenta que la de antes", it.dice()) }
    une(can(90.0), can(125.0)).let { mira("ritmos muy distintos: no sonarán juntas", it.como == C["APARTE"] && it.texto == "Cambia mucho de ritmo: una acaba y entra otra", it.dice()) }
    // (de Do a Fa sostenido no hay medio tono que lo arregle… hacia Fa o Sol, sí)
    une(can(100.0, DO), can(100.0, FAS)).let { mira("tonos que casan moviendo la nueva medio tono: lo hace y lo dice", it.como == C["FUNDE"] && it.sube != 0 && it.texto.startsWith("La nueva ${if (it.sube > 0) "sube" else "baja"} medio tono"), it.dice()) }
    val malos = (0 until 24).filter { k -> Mezcla.keyCompat(DO, k) < .5 && (-1..1).all { d -> Mezcla.keyCompat(DO, Mezcla.mueve(k, d)) < .5 } }
    mira("hay tonos que no casan ni moviéndolos medio tono", malos.isNotEmpty())
    val m = malos.firstOrNull() ?: RE
    une(can(100.0, DO), can(100.0, m)).let { mira("mismo ritmo pero tonos que chocan, sin separar pistas: lo dice", it.como == C["CHOCA"] && it.texto == "Mismo ritmo, pero sus tonos chocan", it.dice()) }
    une(can(100.0, DO), can(100.0, m), true).let { mira("mismo ritmo y tonos que chocan, separando pistas: se pueden unir por partes", it.como == C["PISTAS"] && it.texto == "Mismo ritmo, aunque cambia el tono", it.dice()) }
    une(can(100.0, DO), can(114.0, m)).let { mira("otro ritmo y tonos que chocan, sin separar pistas: aparte", it.como == C["APARTE"], it.dice()) }
    une(can(100.0), can(100.0, medida = false)).let { mira("sin medir: no inventa cómo se unen", it.como == C["NOSE"] && it.texto == "La escucharé antes de unirlas", it.dice()) }
    une(can(100.0), can(100.0, conf = .6)).let { mira("medida, pero sin un ritmo claro: aparte, y dice por qué", it.como == C["APARTE"] && it.texto == "Sin un ritmo claro: entra al acabar la otra", it.dice()) }
    // (tres y cuatro seguidas que casan igual: que no diga siempre lo mismo ni haga siempre lo mismo)
    val j = Sesion.juntas(List(5) { can(100.0, if (it % 2 == 0) DO else SOL) })
    mira("cinco que casan: nunca dos uniones seguidas con el mismo texto", j.zipWithNext().all { (a, b) -> a.texto != b.texto }, j.map { it.dice() })
    mira("todos los textos caben en un renglón", Sesion.TEXTOS.all { it.length <= 45 }, Sesion.TEXTOS.filter { it.length > 45 })
    mira("una sola canción no tiene uniones", Sesion.juntas(listOf(can(100.0))).isEmpty() && Sesion.juntas(emptyList()).isEmpty())
}

/** Una canción para el planificador de verdad: 8 compases de intro floja (16 si va muy deprisa, que la contará a la mitad) y después fuerte y cantando, a su ritmo exacto. */
fun paraElMotor(c: Sesion.Cancion, bpm: Double): NovaRemix.Song {
    val s = NovaRemix.Song(c.id, c.id, c.titulo); val bar = 240 / bpm; val n = (c.dura / bar).toInt()
    s.dur = c.dura; s.bpm = bpm; s.key = c.tono; s.keyOut = c.tono; s.grid = true; s.conf = 3.0; s.energy = c.energia; s.loud = -10.0
    s.barT = DoubleArray(n + 1) { it * bar }; s.barE = FloatArray(n) { val floja = if (bpm > 130) 16 else 8; if (it < floja) -22f else -10f }
    s.beats = DoubleArray(n * 4) { it * bar / 4 }; s.fps = 20.0; val floja = (if (bpm > 130) 16 else 8) * bar
    s.ms = FloatArray((c.dura * 20).toInt()) { if (it / 20.0 < floja) 0.0063f else 0.1f }
    // (y canta por frases que respiran; una de cada tres, casi sin parar)
    val z = Random(c.id.hashCode()); val seguida = z.nextInt(3) == 0; val v = ArrayList<Int>(); var t = floja + z.nextInt(2) * bar / 4
    while (t < c.dura - 4 * bar) { val hasta = t + (if (seguida) 14 else 1 + z.nextInt(5)) * bar - bar * .2 * z.nextInt(3); v.add((t * 10).toInt()); v.add((hasta * 10).toInt()); t = hasta + bar * (if (seguida) .15 else .25 + .25 * z.nextInt(5)) }
    s.vt = NovaEscucha.deTramos(v.toIntArray(), c.dura)
    return s
}
fun igualQueElMotor() {
    mira("los límites de ritmo son los del motor", Sesion.ESTIRA == NovaRemix.MEZ_ESTIRA && Sesion.RAMPA == NovaRemix.MEZ_RAMPA && Sesion.MAX == NovaRemix.MEZ_MAX, "${NovaRemix.MEZ_ESTIRA} ${NovaRemix.MEZ_RAMPA} ${NovaRemix.MEZ_MAX}")
    val r = Random(7); var mal = 0; var total = 0; var ej = ""; var juntas = 0; var iguales = 0; val vistos = HashSet<String>(); val dichos = HashSet<String>(); val hace = HashSet<String>()
    for (v in 0 until 600) {
        val n = r.nextInt(2, 6); val base = 80 + r.nextDouble() * 50; val pistas = v % 2 == 0
        // (de todos los ritmos, también cerca de 70 y de 140, y al doble o a la mitad)
        val bp = List(n) { val x = base * (1 + (r.nextDouble() - .5) * (if (v % 3 == 0) .1 else .5)); (if (v % 4 == 1) x * 1.3 else x) * (if (v % 5 == 2 && r.nextInt(3) == 0) 2.0 else 1.0) }.map { it.coerceIn(58.0, 205.0) }
        val ses = bp.map { can(it, r.nextInt(24), r.nextDouble()) }
        val op = NovaRemix.Opts(); op.seed = v.toLong(); op.stems = v % 4 < 3; op.pistas = pistas; op.style = NovaRemix.FIESTA; op.order = IntArray(n) { it }
        val p = NovaRemix.mezcla(ses.mapIndexed { i, c -> paraElMotor(c, bp[i]).also { it.aire = v % 5 } }, op)
        val j = Sesion.juntas(ses, pistas)
        for (i in 0 until n - 1) {
            total++
            val real = Sesion.juntas(p)[i]; val u = p.union[i]; hace.add(NovaDj.NOMBRE[u.truco] + (if (u.pistas) " por partes" else if (u.acaba) " al acabar" else ""))
            if (real.como != j[i].como || real.sube != j[i].sube || p.order[i + 1].shift != j[i].sube) { mal++; if (ej.isEmpty()) ej = "sesión $v, unión $i: el motor ${real.dice()}; la hoja ${j[i].dice()} · ${bp.map { it.toInt() }} ${ses.map { it.tono }} pistas=$pistas" }
            // (las que no pueden sonar juntas, no suenan juntas)
            if (j[i].como == Sesion.Como.APARTE && u.x > 0) juntas++
            vistos.add(real.como.name); dichos.add(real.texto); if (i > 0 && Sesion.juntas(p)[i - 1].texto == real.texto) iguales++
        }
    }
    mira("en 600 sesiones, la hoja dice lo que se encuentra el motor ($total uniones)", mal == 0, "$mal distintas · $ej")
    mira("si dice que una acaba y entra otra, no suenan juntas", juntas == 0, juntas)
    mira("y en ellas salen todas las formas de casar", vistos.containsAll(listOf("FUNDE", "PISTAS", "RAMPA", "CHOCA", "APARTE")), vistos)
    mira("ya planeada, dice lo que hace: con sus palabras cada truco, sin repetirse", iguales == 0 && dichos.size >= 12 && hace.size >= 8, "$iguales iguales · $hace · $dichos")
    mira("y todo cabe en un renglón", dichos.all { it.length <= 45 }, dichos.filter { it.length > 45 })
}

/** Una biblioteca de mentira: [buenas] que casan entre ellas (sobre 98) y [sueltas] cada una de su padre y de su madre. */
fun biblio(buenas: Int, sueltas: Int, r: Random, gustoBuenas: Double = .7): List<Sesion.Cancion> =
    List(buenas) { can(96 + r.nextDouble() * 5, listOf(DO, SOL, FA, LAm)[it % 4], .4 + r.nextDouble() * .3, gustoBuenas, "Buena ${it % 9}") } +
        List(sueltas) { can(72 + r.nextDouble() * 66, r.nextInt(24), r.nextDouble(), r.nextDouble() * .7, "Suelta $it") }
val FEAS = setOf("CHOCA", "APARTE", "NOSE")

fun proponer() {
    val r = Random(3); val bib = biblio(12, 60, r).shuffled(r)
    val ses = List(40) { Sesion.propone(bib, Random(it)) }
    mira("propone cinco", ses.all { it.size == 5 }, ses.map { it.size })
    mira("sin repetir ninguna", ses.all { s -> s.map { it.id }.toSet().size == s.size })
    mira("y casan: ninguna que choque ni que cambie mucho de ritmo, si hay de sobra", ses.all { s -> Sesion.juntas(s).none { it.como.name in FEAS } }, ses.map { s -> Sesion.juntas(s).map { it.como.name } }.firstOrNull { l -> l.any { it in FEAS } })
    mira("nunca dos seguidas del mismo artista", ses.all { s -> s.zipWithNext().all { (a, b) -> a.artista != b.artista } })
    mira("ni más de dos suyas en la misma sesión", ses.all { s -> s.groupBy { it.artista }.values.all { it.size <= 2 } })
    mira("la energía no cae de golpe de una a otra", ses.all { s -> s.zipWithNext().all { (a, b) -> a.energia - b.energia <= .25 } }, ses.map { s -> s.map { "%.2f".format(it.energia) } }.firstOrNull())
    mira("con la misma suerte sale lo mismo", Sesion.propone(bib, Random(5)).map { it.id } == Sesion.propone(bib, Random(5)).map { it.id })
    mira("y con otra, casi siempre otra cosa", ses.map { s -> s.map { it.id } }.toSet().size >= 25, ses.map { s -> s.map { it.id } }.toSet().size)
    mira("empieza por sitios distintos", ses.map { it[0].id }.toSet().size >= 5, ses.map { it[0].id }.toSet().size)
    // «Otras»
    val una = Sesion.propone(bib, Random(1)); val otra = Sesion.propone(bib, Random(2), una.map { it.id }.toSet())
    mira("«Otras» cambia al menos cuatro de las cinco", otra.count { x -> una.any { it.id == x.id } } <= 1, "${una.map { it.id }} ${otra.map { it.id }}")
    mira("y siguen casando", Sesion.juntas(otra).none { it.como.name in FEAS }, Sesion.juntas(otra).map { it.dice() })
    // (lo que te gusta pesa: entre las que casan, las tuyas)
    nId = 1000; val g = List(8) { can(100.0 + it * .3, DO, .5, .95, "Mía $it") }; val h = List(30) { can(100.0 + it * .1, DO, .5, .05, "Ni fu ni fa $it") }
    val sg = List(20) { Sesion.propone((g + h).shuffled(Random(it)), Random(it)) }
    mira("de las que casan, elige las que te gustan", sg.sumOf { s -> s.count { it.artista.startsWith("Mía") } } >= 90, sg.sumOf { s -> s.count { it.artista.startsWith("Mía") } })
    // (pocas canciones)
    mira("con dos canciones propone las dos", Sesion.propone(listOf(can(100.0), can(130.0)), Random(1)).size == 2)
    mira("con una o ninguna no hay sesión", Sesion.propone(listOf(can(100.0)), Random(1)).isEmpty() && Sesion.propone(emptyList(), Random(1)).isEmpty())
    nId = 2000; val tres = listOf(can(100.0), can(101.0, SOL), can(102.0, FA)) + listOf(can(75.0, FAS), can(135.0, DOS))
    val st = List(12) { Sesion.propone(tres, Random(it)) }
    mira("si solo casan tres, propone esas tres: antes corta que mal unida", st.all { s -> s.size == 3 && s.all { it.id in setOf("c2000", "c2001", "c2002") } }, st.map { s -> s.map { it.id } })
    nId = 3000; val nada = List(6) { can(listOf(72.0, 92.0, 117.0)[it % 3], listOf(0, 1, 6, 3, 4, 9)[it]) }
    mira("si no casa ninguna, propone igual (al menos dos): Nova las une sin juntarlas", List(8) { Sesion.propone(nada, Random(it)) }.all { it.size in 2..3 }, List(8) { Sesion.propone(nada, Random(it)).size })
    // (la misma canción en dos versiones)
    nId = 4000; val dos = List(4) { can(100.0, DO, titulo = "Noche", artista = "Uno") } + listOf(can(100.0, DO, titulo = "Noche (Remix)", artista = "Uno"), can(100.0, DO, titulo = "NOCHE - Remastered 2011", artista = "Uno"), can(100.0, SOL, titulo = "Otra", artista = "Dos"), can(100.0, FA, titulo = "Más", artista = "Tres"))
    val sd = List(10) { Sesion.propone(dos, Random(it)) }
    mira("la misma canción en dos versiones no sale dos veces", sd.all { s -> s.count { it.titulo.lowercase().startsWith("noche") } <= 1 && s.size == 3 }, sd.map { s -> s.map { it.titulo } })
    // (ninguna medida aún: por gusto y por estilo)
    nId = 5000; val sin = List(30) { can(0.0, medida = false, gusto = if (it < 15) .8 else .2, generos = setOf(if (it % 2 == 0) "reggaeton" else "rock")) }
    val ss = List(12) { Sesion.propone(sin, Random(it)) }
    mira("sin medir ninguna, propone cinco del mismo estilo y que te gustan", ss.all { s -> s.size == 5 && s.map { it.generos }.toSet().size == 1 && s.count { it.gusto > .5 } >= 4 }, ss.map { s -> s.map { "${it.generos} ${it.gusto}" } }.firstOrNull())
    // (con unas medidas y otras no, antes las medidas)
    val mz = biblio(8, 0, Random(4)) + List(40) { can(0.0, medida = false, gusto = .75) }
    mira("si hay medidas que casan, van delante de las que no lo están", List(12) { Sesion.propone(mz.shuffled(Random(it)), Random(it)) }.all { s -> s.all { it.medida } }, List(12) { Sesion.propone(mz, Random(it)).count { it.medida } })
    // (9.0 beta 2 · y cómo suenan: con el mismo ritmo y el mismo tono, juntas las que se parecen)
    nId = 6000; fun suena(graves: Int, e: Double) = Mezcla.Ana(mapOf("bpm" to 100.0, "conf" to 3.0, "key" to DO, "keyConf" to .5, "energy" to e, "bright" to .5, "rate" to 5.0, "dur" to 200.0, "forma" to List(20) { if (it < 10) graves + it * (if (graves < -8) 1 else -1) else 6 }))
    val dosMundos = List(40) { val duro = it % 2 == 0; can(100.0, DO, if (duro) .7 else .55, .5, "Quien $it", ana = suena(if (duro) -2 else -16, if (duro) .7 else .55)) }
    val sm = List(20) { Sesion.propone(dosMundos.shuffled(Random(it)), Random(it)) }
    mira("de las que casan igual, juntas las que suenan parecido", sm.count { s -> s.size == 5 && s.map { it.energia > .6 }.toSet().size == 1 } >= 17, sm.map { s -> s.map { if (it.energia > .6) "D" else "s" }.joinToString("") })
    // (rápida aunque haya miles)
    val miles = biblio(300, 5000, Random(9)); Sesion.propone(miles, Random(0)); val t0 = System.nanoTime(); repeat(5) { Sesion.propone(miles, Random(it)) }; val ms = (System.nanoTime() - t0) / 5e6
    mira("con 5.300 canciones tarda menos de 60 ms", ms < 60, ms)
}

fun cambiar() {
    val r = Random(11); val bib = biblio(14, 50, r); val ses = Sesion.propone(bib, Random(4))
    for (k in ses.indices) {
        val c = Sesion.cambia(ses, k, bib, emptySet())
        mira("cambiar la ${k + 1}.ª da otra que no estaba", c != null && ses.none { it.id == c.id }, c?.id)
        if (c != null) { val j = Sesion.juntas(ses.toMutableList().also { it[k] = c }); mira("y casa con las de al lado", listOf(k - 1, k).filter { it in j.indices }.all { j[it].como.name !in FEAS }, j.map { it.dice() }) }
    }
    val vistas = LinkedHashSet<String>(); val sal = ArrayList<String>()
    while (true) { val c = Sesion.cambia(ses, 2, bib, vistas) ?: break; sal.add(c.id); vistas.add(c.id); if (sal.size > 200) break }
    mira("tocar y tocar enseña otras, sin repetir, hasta que se acaban", sal.size == sal.toSet().size && sal.size in 20..(bib.size - 5), sal.size)
    val juntas = sal.map { id -> Sesion.juntas(ses.toMutableList().also { l -> l[2] = bib.first { it.id == id } }).let { j -> listOf(j[1], j[2]).count { it.como.name in FEAS } } }
    mira("primero las que mejor casan", juntas.take(5).all { it == 0 } && juntas.takeLast(10).sum() > juntas.take(10).sum(), juntas)
    mira("si no hay más canciones, no hay cambio", Sesion.cambia(ses, 0, ses, emptySet()) == null)
}

fun ordenar() {
    val r = Random(21); var peor = 0; var igual = true; var gana = 0
    for (v in 0 until 60) {
        val l = List(r.nextInt(2, 6)) { can(85 + r.nextDouble() * 40, r.nextInt(24), r.nextDouble()) }; val o = Sesion.ordena(l)
        if (o.map { it.id }.toSet() != l.map { it.id }.toSet() || o.size != l.size) igual = false
        fun feas(s: List<Sesion.Cancion>) = Sesion.juntas(s).count { it.como.name in FEAS }
        // (contra veinte órdenes al azar: ninguno la deja más fina)
        if (List(20) { feas(l.shuffled(r)) }.any { it < feas(o) }) peor++
        if (feas(o) < feas(l)) gana++
    }
    mira("las que eliges tú se quedan todas, solo cambia el orden", igual)
    mira("en el orden en que mejor casan", peor == 0, peor); mira("y casi siempre gana algo", gana >= 15, gana)
    nId = 7000; val e = listOf(can(100.0, energia = .9), can(100.0, energia = .2), can(100.0, energia = .5))
    mira("si casan igual, de menos a más", Sesion.ordena(e).map { it.energia } == listOf(.2, .5, .9), Sesion.ordena(e).map { it.energia })
    mira("con una o ninguna, tal cual", Sesion.ordena(e.take(1)).size == 1 && Sesion.ordena(emptyList()).isEmpty())
}

fun duracion() {
    nId = 9000
    mira("cinco de 3:20 son unos 13 minutos", Sesion.minutos(List(5) { can(100.0) }) == 13, Sesion.minutos(List(5) { can(100.0) }))
    mira("nunca dice cero minutos", Sesion.minutos(List(2) { can(100.0, dura = 20.0) }) == 1)
    mira("si no se sabe cuánto dura una, cuenta como una normal", Sesion.minutos(List(5) { can(100.0, dura = 0.0) }) in 12..15)
    // (y que de verdad dure eso: con el motor, sobre canciones de tres a cinco minutos)
    val r = Random(2); var peor = 0.0
    for (v in 0 until 60) {
        val n = r.nextInt(3, 6); val bp = List(n) { 95 + r.nextDouble() * 8 }; val ses = bp.map { can(it, listOf(DO, SOL, FA)[r.nextInt(3)], .5, dura = 170 + r.nextDouble() * 120) }
        val op = NovaRemix.Opts(); op.order = IntArray(n) { it }; op.style = NovaRemix.FIESTA; val p = NovaRemix.mezcla(ses.mapIndexed { i, c -> paraElMotor(c, bp[i]) }, op)
        val real = NovaRemix.duraPlan(p) / 60; peor = maxOf(peor, abs(Sesion.minutos(ses) - real) / real)
    }
    mira("lo que dice se parece a lo que durará (menos de un 20 % de error)", peor < .2, peor)
}

/** La sesión ya planeada: qué canción suena, a dónde van «siguiente» y «anterior», cuándo se oyen dos y por dónde va la aguja. */
fun laLinea() {
    val manda = doubleArrayOf(12.0, 100.0, 200.0); val a = doubleArrayOf(0.0, 90.0, 190.0); val z = doubleArrayOf(0.0, 105.0, 200.0); val total = 290.0
    mira("suena la que manda", listOf(0.0, 50.0, 99.9, 100.0, 199.0, 200.0, 289.0).map { Sesion.cual(manda, it) } == listOf(0, 0, 0, 1, 1, 2, 2))
    mira("«siguiente» lleva a donde manda la que viene", Sesion.salto(manda, 50.0, 1) == 100.0 && Sesion.salto(manda, 100.0, 1) == 200.0, "${Sesion.salto(manda, 50.0, 1)} ${Sesion.salto(manda, 100.0, 1)}")
    mira("detrás de la última no hay más", Sesion.salto(manda, 201.0, 1) < 0 && Sesion.salto(manda, 289.0, 1) < 0)
    mira("«anterior» vuelve al principio de la que suena", Sesion.salto(manda, 50.0, -1) == 0.0 && Sesion.salto(manda, 110.0, -1) == 100.0, "${Sesion.salto(manda, 50.0, -1)} ${Sesion.salto(manda, 110.0, -1)}")
    mira("y, si acaba de empezar, a la de antes", Sesion.salto(manda, 102.0, -1) == 0.0 && Sesion.salto(manda, 203.0, -1) == 100.0, "${Sesion.salto(manda, 102.0, -1)} ${Sesion.salto(manda, 203.0, -1)}")
    mira("se oyen dos solo mientras se unen", listOf(0.0, 89.0, 90.0, 104.9, 105.0, 150.0, 195.0, 200.0).map { Sesion.entra(a, z, it) } == listOf(-1, -1, 1, 1, -1, -1, 2, -1), listOf(0.0, 89.0, 90.0, 104.9, 105.0, 150.0, 195.0, 200.0).map { Sesion.entra(a, z, it) })
    val L = 1 / (3 - 2 * Sesion.MONTA)
    fun x(i: Int) = i * L * (1 - Sesion.MONTA)
    fun cerca(p: Double, q: Double) = abs(p - q) < 1e-6
    mira("la aguja empieza en un borde y acaba en el otro", cerca(Sesion.aguja(a, z, total, 0.0), 0.0) && cerca(Sesion.aguja(a, z, total, total), 1.0) && cerca(Sesion.aguja(a, z, total, 999.0), 1.0) && cerca(Sesion.aguja(a, z, total, -3.0), 0.0))
    mira("al entrar la segunda, está donde se dibuja su principio", cerca(Sesion.aguja(a, z, total, 90.0), x(1)) && cerca(Sesion.aguja(a, z, total, 190.0), x(2)), "${Sesion.aguja(a, z, total, 90.0)} ${x(1)}")
    mira("al irse la primera, donde se dibuja su final", cerca(Sesion.aguja(a, z, total, 105.0), L) && cerca(Sesion.aguja(a, z, total, 200.0), x(1) + L), "${Sesion.aguja(a, z, total, 105.0)} $L")
    // (con un corte limpio no hay rato en que suenen las dos: ni se para ni divide entre cero; y con tiempos raros, nunca vuelve atrás)
    for ((n, p) in listOf("cortes limpios" to (doubleArrayOf(0.0, 90.0, 190.0) to doubleArrayOf(0.0, 90.0, 190.0)), "uniones que se pisan" to (doubleArrayOf(0.0, 90.0, 100.0) to doubleArrayOf(0.0, 120.0, 130.0)))) {
        val l = (0..2900).map { Sesion.aguja(p.first, p.second, total, it / 10.0) }
        mira("$n: la aguja siempre va hacia delante", l.all { it in 0.0..1.0 } && l.zipWithNext().all { (q, r) -> r >= q } && l.last() > .999, l.zipWithNext().firstOrNull { (q, r) -> r < q })
    }
    mira("con dos canciones también", cerca(Sesion.aguja(doubleArrayOf(0.0, 60.0), doubleArrayOf(0.0, 70.0), 130.0, 60.0), (1 - Sesion.MONTA) / (2 - Sesion.MONTA)))
}

/** Eligiendo tú: las que casan con la última elegida. */
fun vecinas() {
    nId = 11000; val r = Random(5)
    val de = can(100.0, DO, titulo = "Marea lenta", artista = "Vera")
    val todas = List(300) { can(70 + r.nextDouble() * 70, r.nextInt(24), r.nextDouble(), r.nextDouble()) } + de + can(100.0, DO, gusto = 1.0, titulo = "Marea lenta (en directo)", artista = "Vera") + can(100.0, DO, gusto = 1.0, titulo = "Costa abajo", artista = "Leo")
    val v = Sesion.casan(de, todas, setOf(de.id)); val bruscas = v.filter { !une(de, it).como.fina }
    mira("todas las que propone se unen sin que se note", v.isNotEmpty() && bruscas.isEmpty(), bruscas.map { une(de, it).dice() })
    mira("como mucho ocho", v.size == 8 && Sesion.casan(de, todas, setOf(de.id), 3).size == 3, v.size)
    mira("ni la elegida ni otra versión suya", v.none { it.titulo.startsWith("Marea lenta") }, v.map { it.titulo })
    mira("primero, la que casa igual y más te gusta", v.firstOrNull()?.titulo == "Costa abajo", v.map { it.titulo })
    mira("las ya elegidas no vuelven a salir", Sesion.casan(de, todas, setOf(de.id, v.firstOrNull()?.id ?: "")).none { it.id == v.firstOrNull()?.id })
    val sin = can(0.0, medida = false, generos = setOf("latina")); val g = Sesion.casan(sin, listOf(sin, can(100.0, generos = setOf("latina")), can(100.0, generos = setOf("rock"))), setOf(sin.id))
    mira("de una sin medir, las de su mismo estilo", g.size == 1 && "latina" in g[0].generos, g.map { it.generos })
}

fun main() {
    uniones(); igualQueElMotor(); proponer(); cambiar(); ordenar(); duracion(); laLinea(); vecinas()
    println("${van - fallos} de $van bien"); if (fallos > 0) System.exit(1)
}
