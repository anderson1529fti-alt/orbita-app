// 9.0 beta 6 · «Dibuja tu noche», mientras suena: saltarse una, volver atrás o pausarla no la descuadra; qué portadas se ven en la curva, qué dice
// Nova y cuándo, cuánto puede durar, cómo se guarda, y lo que se pide con palabras («tres horas de menos a más»).
import kotlin.math.abs
import kotlin.random.Random

internal fun marcha() {
    val N = Senda.PUNTOS; val todas = musica(300, 1); val por = todas.associateBy { it.id }; fun f(id: String) = Senda.FORMAS.first { it.id == id }.curva
    val curva = f("monte"); val seg = 7200.0; val plan = Senda.rellena(todas, curva, seg, Random(7)); fun dura(p: Senda.Puesta) = p.b - p.a
    /** Suena [s] segundos, de uno en uno, desde el [de]. */
    fun Senda.Marcha.oye(s: Int, de: Double, dur: Double) { for (k in 1..s) suena(1.0, de + k, dur) }

    // ---------------------------------------------------------------- por dónde va
    val m = Senda.Marcha(); mira("antes de empezar no lleva nada", m.van == 0.0 && m.hechas.isEmpty())
    m.pasa(plan[0]); val d0 = dura(plan[0]); m.oye(d0.toInt(), 0.0, d0); m.pasa(plan[1])
    mira("una entera, y empieza la otra justo detrás", m.hechas.size == 2 && abs(m.hechas[0].b - d0) < 1.01 && abs(m.hechas[1].a - m.van) < 1e-6 && abs(m.hechas[1].b - (m.van + dura(plan[1]))) < 1e-6, listOf(r2(m.van), r2(d0)))
    m.oye(30, 0.0, dura(plan[1])); val v1 = m.van; m.pasa(plan[2]); mira("saltarse una a los treinta segundos: esa ha durado treinta", abs(dura(m.hechas[1]) - 30) < 1e-6 && abs(m.hechas[2].a - v1) < 1e-6)
    m.oye(20, 0.0, dura(plan[2])); val d2 = dura(plan[2]); val van2 = m.van; for (k in 1..50) m.suena(1.0, 20.0, d2); mira("en pausa no corre", m.van == van2)
    m.suena(1.0, d2 - 40, d2); m.oye(10, d2 - 40, d2); mira("si adelantas la canción, la noche no salta: lo que queda viene antes", abs(m.van - (van2 + 11)) < 1.01 && abs(m.hechas.last().b - (m.van + 30)) < .5, listOf(r2(m.van - van2), r2(m.hechas.last().b - m.van)))
    val x = m.van; m.suena(1.0, 5.0, d2); mira("y si la echas atrás, tampoco va hacia atrás", m.van >= x && abs(m.hechas.last().b - (m.van + d2 - 5)) < 1e-6)
    val y = m.van; m.suena(95.0, 99.0, d2); mira("con el móvil dormido un rato, cuenta lo que ha sonado", abs(m.van - y - 94) < 1.01, r2(m.van - y))
    val n = m.hechas.size; val a = m.hechas.last().a; m.pasa(plan[2]); mira("la misma otra vez (repetir una): sigue siendo ella, y acaba más tarde", m.hechas.size == n && m.hechas.last().a == a && abs(m.hechas.last().b - (m.van + d2)) < 1e-6)
    m.pasa(plan[1]); mira("volver a la de antes: la noche sigue hacia delante", m.hechas.size == n + 1 && m.hechas.last().id == plan[1].id && m.hechas.last().a == m.van)
    val m2 = Senda.Marcha(m.hechas, m.van); m2.oye(5, 0.0, dura(plan[1])); mira("al volver a abrir Órbita sigue por donde iba", abs(m2.van - m.van - 5) < 1e-6 && m2.hechas.size == m.hechas.size)
    val dor = Senda.Marcha(); dor.pasa(plan[0]); dor.oye(30, 0.0, d0); dor.corre(d0 - 31); mira("con el móvil dormido, lo que ha sonado sin mirar también cuenta", abs(dor.van - (d0 - 1)) < 1e-6, r2(dor.van)); dor.corre(900.0); dor.pasa(plan[1])
    mira("y si la canción se acabó entonces, cuenta entera y no más", abs(dura(dor.hechas[0]) - d0) < 1e-6 && abs(dor.hechas[1].a - d0) < 1e-6 && abs(dor.hechas[1].b - d0 - dura(plan[1])) < 1e-6, listOf(r2(dura(dor.hechas[0])), r2(d0)))
    val vacia = Senda.Marcha(); vacia.corre(9.0); vacia.suena(1.0, 1.0, 200.0); mira("sin ninguna puesta no pasa nada", vacia.hechas.isEmpty())

    // ---------------------------------------------------------------- lo que queda, con sus horas nuevas
    val s = Senda.Marcha(); s.pasa(plan[0]); s.oye(25, 0.0, d0); s.pasa(plan[1]); val faltan = plan.drop(2).map { por[it.id]!! }; val q = Senda.siguen(todas, s.hechas, faltan, curva, seg)
    mira("tras saltarse una, las demás van antes, en su orden y seguidas", q.map { it.id } == plan.map { it.id } && (1 until q.size).all { abs(q[it].a - q[it - 1].b) < 1e-6 } && abs(q.last().b - (plan.last().b - d0 + 25)) < 1.01, r2(plan.last().b - q.last().b))
    mira("y cada una sabe lo que pide la curva en su rato nuevo", q.drop(2).all { abs(it.quiere - Senda.media(curva, it.a / seg, it.b / seg)) < .02 && abs(it.tiene - plan.first { p -> p.id == it.id }.tiene) < 1e-9 })
    val extra = Senda.Cancion(Armonia.Pieza("de fuera", Mezcla.Perfil(null), "otro"), 180.0); val qe = Senda.siguen(todas, s.hechas, listOf(extra) + faltan, curva, seg); mira("una que has colado tú también cuenta", qe[2].id == "de fuera" && abs(qe[3].a - qe[2].b) < 1e-6 && qe.size == q.size + 1)
    mira("si falta poco no se toca; si se queda corta o larga, hay que rehacerla", !Senda.cojea(q, seg, 9000.0) && Senda.cojea(q.dropLast(2), seg, 9000.0) && !Senda.cojea(q.dropLast(2), seg, 0.0) && Senda.cojea(Senda.siguen(todas, s.hechas, faltan + faltan.take(3), curva, seg), seg, 9000.0), r2(seg - q.last().b))

    // ---------------------------------------------------------------- cuánto da de sí, y cambiar lo que dura o la forma a mitad de la noche
    val pocas = todas.take(8); val tot = Senda.cabe(pocas); mira("con música de sobra dura lo que has pedido", Senda.largo(todas, emptyList(), seg) == seg)
    mira("con poca, lo que dé: así la curva entera cabe en ella", abs(Senda.largo(pocas, emptyList(), seg) - tot) < 1e-6 && Senda.largo(emptyList(), emptyList(), seg) == 0.0, listOf(r2(tot), r2(Senda.largo(pocas, emptyList(), seg))))
    val mp = Senda.Marcha(); mp.pasa(Senda.siguen(pocas, emptyList(), pocas, curva, tot)[0]); mp.oye(30, 0.0, pocas[0].dur); mp.pasa(Senda.siguen(pocas, mp.hechas, pocas.drop(1), curva, tot).last { it.id == pocas[1].id })
    mira("y si te has saltado una, lo que quede detrás de lo que ya ha sonado", abs(Senda.largo(pocas, mp.hechas, seg) - (30 + tot - pocas[0].dur)) < 1.01, listOf(r2(Senda.largo(pocas, mp.hechas, seg)), r2(tot - pocas[0].dur + 30)))
    val c2 = Senda.estira(curva, .5, .25); mira("al pasar de una hora a dos, lo que ya ha sonado se queda igual, ahora en la mitad de sitio", c2.size == N && (0..10).all { abs(Senda.altura(c2, it * .025) - Senda.altura(curva, it * .05)) < .03 }, (0..10).map { r2(Senda.altura(c2, it * .025)) })
    mira("y lo que falta ocupa todo lo que queda, con la misma forma", (0..10).all { abs(Senda.altura(c2, .25 + it * .075) - Senda.altura(curva, .5 + it * .05)) < .04 }, (0..10).map { r2(Senda.altura(c2, .25 + it * .075)) })
    mira("sin nada sonado, cambiar lo que dura no toca la curva", (0 until N).all { abs(Senda.estira(curva, 0.0, 0.0)[it] - curva[it]) < 1e-6 })
    val baja = f("baja"); val d5 = Senda.desde(curva, baja, .5); val i5 = N / 2
    mira("elegir otra forma a mitad de la noche: lo pasado no se toca y lo de delante es la nueva", (0 until i5 - 1).all { d5[it] == curva[it] } && (N * 7 / 10 until N).all { abs(d5[it] - baja[it]) < .02 }, d5.map { r2(it.toDouble()) })
    mira("sin escalón al juntarlas", (1 until N).all { abs(d5[it] - d5[it - 1]) < .2 } && Senda.desde(curva, baja, 0.0).toList() == baja.toList())
    val mm = Senda.inclina(curva, .25, .5); mira("«más movida» a mitad de la noche: sube lo que queda, sin salirse por arriba ni tocar lo que ya ha sonado", (0 until i5 - 1).all { mm[it] == curva[it] } && (N * 7 / 10 until N).all { abs(mm[it] - minOf(1f, curva[it] + .25f)) < .02 } && mm.all { it in 0f..1f } && (1 until N).all { abs(mm[it] - mm[it - 1]) < .2 }, mm.map { r2(it.toDouble()) })
    val mt = Senda.inclina(curva, -.25, .0); mira("«más tranquila» desde el principio: baja entera", (N / 6 until N).all { abs(mt[it] - maxOf(0f, curva[it] - .25f)) < .02 } && mt.all { it >= 0f })
    val tiembla = FloatArray(N) { if (it % 2 == 0) .3f else .7f }; val st = Senda.suave(tiembla, .5); mira("al soltar el dedo se alisa solo lo que aún no ha sonado", (0 until i5).all { st[it] == tiembla[it] } && (i5 + 4 until N - 1).all { abs(st[it] - .5) < .08 }, st.toList().takeLast(8).map { r2(it.toDouble()) })

    // ---------------------------------------------------------------- las portadas de la curva
    val l7 = Senda.lucen(plan, 7) { true }; fun centro(i: Int) = (plan[i].a + plan[i].b) / 2 / plan.last().b
    mira("siete portadas repartidas por la curva, sin montarse", l7.size == 7 && l7 == l7.sorted() && l7.toSet().size == 7 && (1 until 7).all { centro(l7[it]) - centro(l7[it - 1]) > .1 } && centro(l7[0]) < .15 && centro(l7[6]) > .85, l7.map { r2(centro(it)) })
    val solo = plan.indices.filter { it % 3 == 0 }.map { plan[it].id }.toSet(); val lc = Senda.lucen(plan, 7) { it in solo }; mira("solo las que tienen portada", lc.isNotEmpty() && lc.all { plan[it].id in solo } && lc.size >= 6, lc.size)
    mira("con pocas canciones, las que haya; sin portadas, ninguna", Senda.lucen(plan.take(3), 7) { true } == listOf(0, 1, 2) && Senda.lucen(plan, 7) { false }.isEmpty() && Senda.lucen(emptyList(), 7) { true }.isEmpty())

    // ---------------------------------------------------------------- lo que dice Nova, y cuándo
    fun dice(id: String, h: Double = 2.0): List<Pair<String, Double>> { val c = f(id); val l = Senda.rellena(todas, c, h * 3600, Random(3)); return Senda.dichos(l).map { (i, q) -> q to (l[i].a / l.last().b) } }
    val dm = dice("monte"); mira("en una montaña: que sube, que ya está arriba, que toca bajar y que se acaba", dm.map { it.first } == listOf("sube", "cima", "baja", "fin") && dm[1].second in 0.4..0.7 && dm[2].second > dm[1].second && dm[3].second > .9, dm.map { it.first + " " + r2(it.second) })
    val db = dice("baja"); mira("en una bajada no dice que sube", db.none { it.first == "sube" } && db.last().first == "fin" && db.any { it.first == "baja" }, db.map { it.first + " " + r2(it.second) })
    val dv = dice("ola", 3.0); mira("en las olas no se pone pesada: nunca dos frases en diez minutos", dv.size in 3..9 && (1 until dv.size).all { (dv[it].second - dv[it - 1].second) * 180 > 10 }, dv.map { it.first + " " + r2(it.second * 180) })
    val lisa = FloatArray(N) { .5f }; val ll = Senda.rellena(todas, lisa, 3600.0, Random(3)); mira("si es toda igual, solo que se acaba", Senda.dichos(ll).map { it.second } == listOf("fin") && Senda.dichos(ll)[0].first == ll.size - 1)
    mira("con cuatro canciones no hace falta decir nada en medio", Senda.dichos(plan.take(4)).map { it.second } == listOf("fin") && Senda.dichos(plan.take(1)).isEmpty() && Senda.dichos(emptyList()).isEmpty())

    // ---------------------------------------------------------------- cuánto puede durar
    fun h(l: List<Double>) = l.map { r2(it / 3600) }
    mira("con mucha música, de una a seis horas", h(Senda.duraciones(90 * 3600.0)) == listOf(1.0, 2.0, 3.0, 4.0, 6.0))
    mira("si da para menos, hasta donde dé", h(Senda.duraciones(2.7 * 3600)) == listOf(1.0, 2.0, 2.7) && h(Senda.duraciones(3.05 * 3600)) == listOf(1.0, 2.0, 3.0) && h(Senda.duraciones(5 * 3600.0)) == listOf(1.0, 2.0, 3.0, 4.0, 5.0), listOf(2.7, 3.05, 5.0).map { h(Senda.duraciones(it * 3600)) })
    mira("con menos de una hora, toda", Senda.duraciones(1500.0) == listOf(1500.0) && Senda.duraciones(0.0).isEmpty() && Senda.duraciones(3700.0) == listOf(3600.0))
    mira("la que se propone depende de la hora", (0..23).map { Senda.deSerie(it) }.all { (id, s) -> Senda.FORMAS.any { it.id == id } && s in 3600.0..10800.0 } && Senda.deSerie(22).first == "monte" && Senda.deSerie(8).first == "sube" && Senda.deSerie(2).first == "baja", (0..23).map { Senda.deSerie(it).first }.distinct())

    // ---------------------------------------------------------------- guardarla
    val g = Senda.lee(Senda.escribe(curva)); mira("la curva se guarda y vuelve igual", g != null && g.size == N && (0 until N).all { abs(g[it] - curva[it]) < .006f }, Senda.escribe(curva).length)
    mira("lo que no es una curva no vale", listOf("", "hola", "1,2,3", List(N) { "x" }.joinToString(",")).all { Senda.lee(it) == null } && Senda.lee(List(N) { "900" }.joinToString(","))!!.all { it == 1f })
}

/** Lo que se pide con palabras. */
internal fun frases() {
    fun pinta(c: FloatArray?): String = c?.let { l -> listOf(0.0, .25, .5, .75, 1.0).joinToString(" ") { "%.1f".format(java.util.Locale.US, Senda.altura(l, it)) } } ?: "-"
    fun va(q: String): String { val c = Senda.deFrase(q, 21.5)?.curva ?: return "nada"; val a = c.first(); val z = c.last(); val hi = c.max(); val lo = c.min(); val d = .3f
        return if (hi - max3(a, z) > d) (if (min3(a, z) - lo > d) "ola" else "monte") else if (min3(a, z) - lo > d) "valle" else if (z - a > d) "sube" else if (a - z > d) "baja" else "lisa" }
    val tabla = listOf(
        "ponme tres horas de menos a mas" to "sube", "de menos a mas" to "sube", "musica de mas a menos" to "baja", "algo para la cena que vaya subiendo poco a poco" to "sube", "que empiece tranquila y acabe a tope" to "sube",
        "quiero que empiece a tope y termine tranquila" to "baja", "que suba y luego baje" to "monte", "una hora que suba hasta la mitad y despues vaya bajando" to "monte", "empieza suave sube a tope y acaba tranquilo" to "monte",
        "empieza fuerte baja un poco y acaba a tope" to "valle", "de tranquila a movida" to "sube", "de fiesta a relax en dos horas" to "baja", "para dormir que vaya bajando" to "baja", "que vaya de lo mas tranquilo a lo mas canero" to "sube",
        "musica que vaya cada vez mas arriba" to "sube", "cada vez mas tranquila" to "baja", "que empiece floja y vaya a mas" to "sube", "que vaya a menos" to "baja")
    for ((q, r) in tabla) mira("«$q»: $r", va(q) == r, va(q) + " " + pinta(Senda.deFrase(q, 21.5)?.curva))
    val dos = Senda.deFrase("una noche con dos subidones", 21.5)?.curva; mira("con dos picos, dos", dos != null && Senda.FORMAS.first { it.id == "dos" }.curva.indices.all { abs(dos[it] - Senda.FORMAS.first { f -> f.id == "dos" }.curva[it]) < 1e-6 }); mira("con olas, olas", Senda.deFrase("que suba y baje todo el rato", 21.5)?.curva?.let { c -> Senda.FORMAS.first { it.id == "ola" }.curva.contentEquals(c) } == true)
    for (q in listOf("dibuja mi noche", "quiero dibujar la noche", "dibujame la tarde", "vamos a dibujar tu noche", "abre dibuja tu noche", "dibujar una noche de tres horas")) mira("«$q»: se abre la hoja", Senda.deFrase(q, 21.5)?.abre == true, Senda.deFrase(q, 21.5)?.seg)
    // (y lo que no lo es)
    for (q in listOf("sube", "baja", "sube el volumen", "baja la musica", "sube el volumen poco a poco", "musica tranquila", "ponme algo movido", "una hora de fiesta", "mas tranquila", "pon la que suena a tope", "acaba de sonar una muy buena", "quien canta esta", "pon la noche boca arriba", "20 canciones tranquilas",
        "de que va esta cancion", "pon sube la radio", "que empiece la fiesta", "ponme mas canciones de menos conocidas", "me voy de fiesta a las diez", "dibujame un corazon")) mira("«$q» no es una curva", Senda.deFrase(q, 21.5) == null, pinta(Senda.deFrase(q, 21.5)?.curva))
    fun h(q: String, a: Double = 21.5) = Senda.deFrase(q, a)?.seg?.let { r2(it / 3600) }
    mira("cuánto dura, si se dice", h("tres horas de menos a mas") == 3.0 && h("de menos a mas durante hora y media") == 1.5 && h("de menos a mas") == null && h("noventa minutos de mas a menos") == 1.5 && h("de menos a mas toda la noche") == 6.0, listOf(h("tres horas de menos a mas"), h("de menos a mas durante hora y media"), h("de menos a mas toda la noche")))
    mira("o hasta qué hora", h("de menos a mas hasta las dos") == 4.5 && h("de menos a mas hasta las 12") == 2.5 && h("de menos a mas hasta la una y media") == 4.0 && h("que vaya subiendo hasta las 2 30") == 5.0 && h("de menos a mas hasta las 11 y cuarto", 20.0) == 3.25 && h("que vaya bajando hasta las 5 de la tarde", 15.0) == 2.0,
        listOf(h("de menos a mas hasta las dos"), h("de menos a mas hasta las 12"), h("de menos a mas hasta la una y media"), h("que vaya subiendo hasta las 2 30"), h("de menos a mas hasta las 11 y cuarto", 20.0), h("que vaya bajando hasta las 5 de la tarde", 15.0)))
    mira("hasta una hora que ya no tiene sentido, como si no se dijera", h("de menos a mas hasta las 10 de la manana", 21.5) == null && h("de menos a mas hasta las 9 y media", 21.5).let { it == null || it in 11.0..12.0 }, listOf(h("de menos a mas hasta las 10 de la manana"), h("de menos a mas hasta las 9 y media")))
}
private fun max3(a: Float, b: Float) = kotlin.math.max(a, b)
private fun min3(a: Float, b: Float) = kotlin.math.min(a, b)
