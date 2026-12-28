// 9.0 beta 6 · «¿Qué tal este cambio?»: lo que aprende Nova de lo que dices de los cambios (Paladar.kt), y lo que hace con ello al
// decidir cómo pasa de una canción a otra y cuál va detrás de cuál (Mezcla.kt).
// Uso: pruebas/mezcla/paladar.sh
import kotlin.math.abs

// (lo poco de la app que usan, de mentira)
object Prefs {
    val m = HashMap<String, Any?>()
    fun bool(k: String, d: Boolean): Boolean = (m[k] as? Boolean) ?: d
    fun num(k: String, d: Double): Double = (m[k] as? Number)?.toDouble() ?: d
    fun get(k: String): Any? = m[k]
    fun str(k: String, d: String): String = (m[k] as? String) ?: d
}

var bien = 0; var mal = 0
fun es(que: String, ok: Boolean, info: Any? = "") { if (ok) bien++ else mal++; println((if (ok) "BIEN · " else "FALLA · ") + que + (if (ok) "" else "  $info")) }
const val DIA = 86_400_000.0
const val YA = 1_800_000_000_000L
const val SUAVE = 0; const val FILTRO = 1; const val JUNTAS = 2; const val ECO = 3; const val GOLPES = 4; const val SUBIDA = 5; const val RODILLO = 6; const val FRENO = 7; const val REBOBINA = 8; const val SECO = 9
val POP = Mezcla.Aire.POP.ordinal; val CALMA = Mezcla.Aire.CALMA.ordinal; val URBANO = Mezcla.Aire.URBANO.ordinal
private fun voto(clase: Int, gusta: Boolean, porque: Int = 0, hace: Double = 1.0, aire: Int = POP, dur: Double = 8.0, a: String = "a", b: String = "b", r: Float = 1f, k: Float = 1f, s: Float = .5f, g: Float = 1f) =
    Voto(YA - (hace * DIA).toLong(), a, b, clase, dur, aire, floatArrayOf(r, k, s, g), gusta, porque)
private fun sabe(vararg v: Voto) = Paladar(v.toList(), YA)
private fun veces(n: Int, v: () -> Voto) = Array(n) { v() }

fun main() {
    // ================================================================ sin votos, nada cambia
    val cero = Paladar(emptyList(), YA)
    es("sin votos, todo como estaba", (0..9).all { c -> (0..5).all { cero.truco(c, it) == 1.0 } } && cero.largo == 1.0 && cero.tono == .35 && cero.pisa == .5 && cero.exige == 1.0 && cero.pareja("a", "b") == 0.0 && cero.pesos.all { it == 1.0 } && cero.dice().isEmpty())

    // ================================================================ lo que dice de cada truco
    val uno = sabe(voto(FRENO, false)); es("un «no» solo no lo quita: lo hace más raro", uno.truco(FRENO, POP) in .25..(.6), uno.truco(FRENO, POP)); es("y los demás, igual", (0..9).filter { it != FRENO }.all { uno.truco(it, POP) == 1.0 })
    val tres = sabe(*veces(3) { voto(FRENO, false) }); es("tres, mucho más", tres.truco(FRENO, POP) in .02..(.22), tres.truco(FRENO, POP)); es("y siete, nunca", sabe(*veces(7) { voto(FRENO, false) }).truco(FRENO, POP) == 0.0)
    val si = sabe(voto(RODILLO, true)); es("un «sí», algo más a menudo", si.truco(RODILLO, POP) in 1.2..1.8, si.truco(RODILLO, POP)); es("y muchos, bastante más, pero sin quedarse solo con ese", sabe(*veces(20) { voto(RODILLO, true) }).truco(RODILLO, POP) in 2.2..4.0)
    es("la mitad sí y la mitad no: como estaba", abs(sabe(voto(ECO, true), voto(ECO, false), voto(ECO, true), voto(ECO, false)).truco(ECO, POP) - 1.0) < .05)
    val urb = sabe(*veces(4) { voto(ECO, false, aire = URBANO) }); es("lo que no te va en un reguetón, en una balada pesa menos", urb.truco(ECO, URBANO) < urb.truco(ECO, CALMA) - .15 && urb.truco(ECO, CALMA) < .8, "${urb.truco(ECO, URBANO)} ${urb.truco(ECO, CALMA)}")
    val cambia = sabe(*(veces(3) { voto(SUBIDA, false, hace = 500.0) } + veces(3) { voto(SUBIDA, true, hace = 2.0) })); es("si cambias de opinión, manda lo de ahora", cambia.truco(SUBIDA, POP) > 1.3, cambia.truco(SUBIDA, POP))

    // ================================================================ y por qué
    val brusco = sabe(voto(FRENO, false, Voto.BRUSCO)); es("«muy brusco» pesa más que un «no» a secas, y salpica a los demás que son de golpe", brusco.truco(FRENO, POP) < uno.truco(FRENO, POP) && brusco.truco(REBOBINA, POP) in .5..(.95) && brusco.truco(ECO, POP) == 1.0 && brusco.truco(JUNTAS, POP) == 1.0, listOf(brusco.truco(FRENO, POP), brusco.truco(REBOBINA, POP), brusco.truco(ECO, POP)))
    val pegan = sabe(voto(FRENO, false, Voto.PEGAN)); es("«no pegaban» no es culpa del truco", pegan.truco(FRENO, POP) > .75, pegan.truco(FRENO, POP)); es("es de esas dos: no las vuelve a juntar en ese orden, y al revés tampoco le hace gracia", pegan.pareja("a", "b") == -1.0 && pegan.pareja("b", "a") in -.7..(-.3) && pegan.pareja("a", "c") == 0.0)
    es("y a partir de ahí, que casen importa más", pegan.exige in 1.05..1.3 && sabe(*veces(12) { voto(FRENO, false, Voto.PEGAN) }).exige in 1.4..1.7)
    es("un «sí» las recuerda como buena pareja", sabe(voto(JUNTAS, true)).pareja("a", "b") == 1.0); es("un «no» por otra cosa, casi no las toca", sabe(voto(FRENO, false, Voto.BRUSCO)).pareja("a", "b") in -.5..(-.1)); es("manda lo último que dijiste de ellas", sabe(voto(JUNTAS, false, Voto.PEGAN, hace = 9.0), voto(ECO, true, hace = 1.0)).pareja("a", "b") == 1.0)
    val largo = sabe(voto(JUNTAS, false, Voto.LARGO)); es("«muy largo» los acorta, y no toca el truco", largo.largo in .6..(.85) && largo.truco(JUNTAS, POP) > .8, "${largo.largo} ${largo.truco(JUNTAS, POP)}"); es("hasta un límite", sabe(*veces(9) { voto(JUNTAS, false, Voto.LARGO) }).largo in .35..(.55))
    es("«muy brusco» en uno que va mezclado los alarga", sabe(voto(JUNTAS, false, Voto.BRUSCO)).largo in 1.1..1.5 && sabe(voto(FRENO, false, Voto.BRUSCO)).largo == 1.0); es("y si te pasas de uno, el otro lo devuelve", abs(sabe(voto(JUNTAS, false, Voto.LARGO), voto(JUNTAS, false, Voto.BRUSCO)).largo - 1) < .15)
    val voces = sabe(voto(JUNTAS, false, Voto.VOCES)); es("«se pisaban las voces»: deja que se pisen menos, y no toca el truco", voces.pisa in .15..(.35) && voces.truco(JUNTAS, POP) > .8 && sabe(*veces(9) { voto(JUNTAS, false, Voto.VOCES) }).pisa in .05..(.12))
    val chocan = sabe(voto(JUNTAS, false, Voto.PEGAN, k = .35f)); es("juntas y «no pegaban» con los tonos justos: pide que casen mejor", chocan.tono in .45..(.6) && sabe(*veces(5) { voto(JUNTAS, false, Voto.PEGAN, k = .5f) }).tono == .85 && sabe(voto(JUNTAS, false, Voto.PEGAN, k = 1f)).tono == .35, chocan.tono)

    // ================================================================ qué es lo que te importa de que dos peguen
    val porRitmo = sabe(*(veces(4) { voto(ECO, false, Voto.PEGAN, r = .1f, k = .9f, s = .6f, g = 1f) } + veces(4) { voto(ECO, true, r = .95f, k = .3f, s = .5f, g = 0f) }))
    es("si las que no pegan son las de otro ritmo, el ritmo cuenta más; y el tono y el género, menos", porRitmo.pesos[0] > 1.3 && porRitmo.pesos[1] < .85 && porRitmo.pesos[3] < .85, porRitmo.pesos.toList())
    es("lo que suman entre todos no cambia", abs(Paladar.BASE.indices.sumOf { Paladar.BASE[it] * porRitmo.pesos[it] } - Paladar.BASE.sum()) < 1e-9); es("con lo que no se sabe (NaN) no se inventa nada", sabe(voto(ECO, false, Voto.PEGAN, r = Float.NaN, k = Float.NaN, s = Float.NaN, g = Float.NaN)).pesos.all { abs(it - 1) < 1e-9 })

    // ================================================================ cuándo pregunta
    es("el primer cambio que oyes, sí", Paladar.pregunta(0, 1, 0, true)); es("al principio, uno de cada dos", !Paladar.pregunta(3, 1, 0, false) && Paladar.pregunta(3, 2, 0, false)); es("con muchos votos, muy de vez en cuando", !Paladar.pregunta(60, 7, 0, false) && Paladar.pregunta(60, 8, 0, false))
    es("si no contestas, cada vez menos", !Paladar.pregunta(3, 5, 2, false) && Paladar.pregunta(3, 6, 2, false) && !Paladar.pregunta(3, 13, 90, false) && Paladar.pregunta(3, 14, 90, false)); es("y uno que aún no conoce tu opinión, antes", Paladar.pregunta(10, 3, 0, true) && !Paladar.pregunta(10, 3, 0, false))

    // ================================================================ se guarda y vuelve
    val v0 = voto(GOLPES, false, Voto.VOCES, dur = 7.4, a = "dev:12|x", b = "u\"ñ,3", r = Float.NaN, k = .35f, s = .52f, g = 0f); val v1 = Voto.lee(v0.clave, v0.guarda())
    es("se guarda y vuelve igual", v1 != null && v1.ts == v0.ts && v1.a == v0.a && v1.b == v0.b && v1.clase == GOLPES && abs(v1.dur - 7.4) < .05 && v1.aire == POP && !v1.gusta && v1.porque == Voto.VOCES && v1.rasgos[0].isNaN() && abs(v1.rasgos[1] - .35f) < .01f && abs(v1.rasgos[2] - .52f) < .01f && v1.rasgos[3] == 0f, v0.guarda())
    es("y lo que no es un voto, no", Voto.lee("x", "{}") == null && Voto.lee("123", "nada") == null && Voto.lee("123", "{\"a\":\"\",\"b\":\"b\",\"c\":3}") == null && Voto.lee("123", "{\"a\":\"a\",\"b\":\"b\",\"c\":44}") == null)

    // ================================================================ dicho con palabras
    fun dicho(q: String) = Voto.deFrase(q)
    for ((q, r) in listOf("me ha gustado este cambio" to (true to 0), "que buen cambio" to (true to 0), "ese cambio ha sonado genial" to (true to 0), "buena transicion" to (true to 0), "me gusta como has juntado esas dos" to (true to 0), "me encanta ese cambio" to (true to 0),
        "no me ha gustado ese cambio" to (false to 0), "ese cambio ha sonado fatal" to (false to 0), "que cambio mas feo" to (false to 0), "ese cambio ha sido muy brusco" to (false to Voto.BRUSCO), "que cambio tan brusco" to (false to Voto.BRUSCO), "el cambio ha sido demasiado largo" to (false to Voto.LARGO),
        "en ese cambio se pisaban las voces" to (false to Voto.VOCES), "esas dos no pegan" to (false to Voto.PEGAN), "esas dos canciones no pegan nada" to (false to Voto.PEGAN), "no me ha gustado ese cambio, no pegaban" to (false to Voto.PEGAN), "no juntes mas esas dos" to (false to Voto.PEGAN)))
        es("«$q»", dicho(q) == r, dicho(q))
    for (q in listOf("me gusta", "no me gusta esta cancion", "cambia de cancion", "cambio de planes, pon rock", "pon algo que pegue con esta", "quiero un cambio", "me ha gustado la cancion", "que canciones pegan con esta", "haz una mezcla", "cambia el tema", "juntalas", "en cambio esta me gusta")) es("«$q» no va de esto", dicho(q) == null, dicho(q))

    // ================================================================ lo que cuenta en Ajustes
    val todo = sabe(*(veces(5) { voto(JUNTAS, true) } + veces(3) { voto(FRENO, false) } + veces(8) { voto(REBOBINA, false) } + veces(2) { voto(JUNTAS, false, Voto.LARGO) } + voto(ECO, true)))
    es("lo cuenta: lo que te va, lo que menos, lo que nunca y que los quieres más cortos", todo.dice() == listOf("Más: DJ y Eco", "Menos: Freno", "Nunca: Rebobinar", "Más cortos"), todo.dice())

    // ================================================================ en Mezcla.kt: cómo se pasa de una a otra
    val bajo = (0 until 48).map { if (it < 44) -4 else -6 }
    fun ana(bpm: Double, key: Int, otros: Map<String, Any?> = emptyMap()) = Mezcla.Ana(mapOf("dur" to 200.0, "introStart" to .2, "outroEnd" to 199.0, "bpm" to bpm, "conf" to 4.0, "key" to key, "keyConf" to .6, "energy" to .7, "bright" to .5, "rate" to 5.0, "rms" to -9.0, "barSure" to .5, "eLoud" to -4.0,
        "downIn" to .5, "gridIn" to .5, "downOut" to 199.0 - 240 / bpm, "gridOut" to 199.0 - 240 / bpm, "eIn" to (0 until 40).map { -4 }, "eOut" to bajo, "eOutT" to 199.0 - 240 / bpm * 48, "remate" to 197.6) + otros)
    val a = ana(128.0, 0); val otra = ana(96.0, 6); val igual = ana(128.0, 0); val justa = ana(128.0, 2)   // (otra: ni el ritmo ni el tono; justa: a dos pasos)
    fun cambio(b: Mezcla.Ana, t: Paladar?, seed: Int = 1, len: Double = 8.0) = Mezcla.fade(a, b, 200.0, false, "auto", len, false, false, seed, true, Mezcla.Aire.POP, Mezcla.Aire.POP, 0, t)
    fun igualito(x: Mezcla.Fade, y: Mezcla.Fade) = x.style == y.style && x.xf == y.xf && x.at == y.at && x.st == y.st && x.pts.contentEquals(y.pts) && x.mark == y.mark && x.truco == y.truco && x.wait == y.wait
    es("con un paladar vacío, cada cambio es exactamente el de siempre", (0 until 300).all { igualito(cambio(otra, null, it), cambio(otra, cero, it)) } && listOf(igual, justa).all { igualito(cambio(it, null), cambio(it, cero)) })
    fun cuenta(t: Paladar?) = (0 until 1200).groupingBy { cambio(otra, t, it).style }.eachCount()
    val n0 = cuenta(null); es("(de serie, salen varios trucos)", listOf(ECO, SUBIDA, RODILLO, FRENO).all { (n0[it] ?: 0) > 40 }, n0)
    val n1 = cuenta(sabe(*veces(3) { voto(FRENO, false) })); es("si el freno no te gusta, casi no sale", (n1[FRENO] ?: 0) < n0[FRENO]!! * .3, "${n0[FRENO]} -> ${n1[FRENO]}"); es("y si nunca te gusta, nunca", (cuenta(sabe(*veces(8) { voto(FRENO, false) }))[FRENO] ?: 0) == 0)
    val n2 = cuenta(sabe(*veces(5) { voto(RODILLO, true) })); es("el que te gusta sale más", (n2[RODILLO] ?: 0) > n0[RODILLO]!! * 1.6, "${n0[RODILLO]} -> ${n2[RODILLO]}")
    val n3 = cuenta(sabe(*veces(9) { voto(ECO, false) })); es("sin eco: sale otra cosa, y nunca se queda sin cambio", (n3[ECO] ?: 0) == 0 && n3.values.sum() == 1200, n3)
    val nada = sabe(*(ECO..SECO).flatMap { c -> veces(9) { voto(c, false) }.toList() }.toTypedArray()); val n4 = cuenta(nada); es("si no te gusta ninguno, un fundido", n4.keys == setOf(SUAVE), n4)
    val j0 = cambio(igual, null); val j1 = cambio(igual, sabe(*veces(3) { voto(JUNTAS, false, Voto.LARGO) })); val j2 = cambio(igual, sabe(*veces(2) { voto(JUNTAS, false, Voto.BRUSCO) }), len = 4.0); es("las que van juntas: «muy largo» las acorta", j0.style == JUNTAS && j1.style == JUNTAS && j1.xf < j0.xf * .6, "${j0.xf} -> ${j1.xf}"); es("y «muy brusco» las alarga", j2.style == JUNTAS && j2.xf > cambio(igual, null, len = 4.0).xf * 1.5, "${cambio(igual, null, len = 4.0).xf} -> ${j2.xf}")
    es("con los tonos justos van juntas… hasta que dices que así no pegan", cambio(justa, null).style == JUNTAS && cambio(justa, sabe(*veces(2) { voto(JUNTAS, false, Voto.PEGAN, k = .35f) })).style != JUNTAS && cambio(igual, sabe(*veces(2) { voto(JUNTAS, false, Voto.PEGAN, k = .35f) })).style == JUNTAS)
    es("si ir juntas no te gusta, aunque casen, otra cosa", cambio(igual, sabe(*veces(8) { voto(JUNTAS, false) })).style != JUNTAS)
    // (la que se va canta hasta el segundo 197,4 y la otra desde el principio: en un cambio de los de siempre se pisan casi medio segundo)
    val canta = ana(128.0, 0, mapOf("voz" to listOf(1200, 1945))); val entra = ana(128.0, 0, mapOf("voz" to listOf(20, 900)))
    fun pisan(f: Mezcla.Fade): Double { var s = 0.0; var t = f.wait; while (t < f.xf) { if (canta.canta(f.at + t) && entra.canta(f.st + (t - f.wait) * f.rate)) s += .05; t += .05 }; return s }
    val p0 = Mezcla.fade(canta, entra, 200.0, false, "auto", 8.0, false, false, 1, true, Mezcla.Aire.POP, Mezcla.Aire.POP, 0, null); val p1 = Mezcla.fade(canta, entra, 200.0, false, "auto", 8.0, false, false, 1, true, Mezcla.Aire.POP, Mezcla.Aire.POP, 0, sabe(*veces(3) { voto(JUNTAS, false, Voto.VOCES) }))
    es("«se pisaban las voces»: la siguiente vez se pisan menos", pisan(p1) <= pisan(p0) && pisan(p1) < .2, "${pisan(p0)} -> ${pisan(p1)}")

    // ================================================================ y cuál va detrás de cuál
    fun perfil(id: String, bpm: Double, key: Int, g: String) = Mezcla.Perfil(ana(bpm, key), setOf(g), id = id)
    val x = perfil("x", 128.0, 0, "Pop"); val y = perfil("y", 127.0, 0, "Pop"); val z = perfil("z", 96.0, 0, "Pop"); val w = perfil("w", 128.0, 0, "Rock")
    val c0 = Mezcla.casan(x, y); val r = Mezcla.rasgos(x, z); es("lo que se mira de dos: ritmo, tono, cómo suenan y género", r.size == 4 && r[0] < .5f && r[1] == 1f && r[3] == 1f && Mezcla.rasgos(x, w)[3] == 0f && Mezcla.rasgos(x, Mezcla.Perfil(null)).let { it[0].isNaN() && it[1].isNaN() && it[2].isNaN() && it[3].isNaN() }, r.toList())
    Mezcla.tuyo = cero; es("sin votos, casan lo mismo", Mezcla.casan(x, y) == c0); Mezcla.tuyo = sabe(voto(ECO, false, Voto.PEGAN, a = "x", b = "y")); es("«no pegaban»: esas dos ya no casan", Mezcla.casan(x, y) < c0 - .3, "$c0 -> ${Mezcla.casan(x, y)}")
    Mezcla.tuyo = sabe(voto(JUNTAS, true, a = "x", b = "z")); es("y las que te gustaron juntas, casan más", Mezcla.casan(x, z) > run { Mezcla.tuyo = null; Mezcla.casan(x, z) } + .05)
    Mezcla.tuyo = porRitmo; val conR = Mezcla.casan(x, z); val conG = Mezcla.casan(x, w); Mezcla.tuyo = null; es("si lo que te importa es el ritmo, la de otro ritmo baja y la de otro género sube", conR < Mezcla.casan(x, z) - .03 && conG > Mezcla.casan(x, w) + .02, "$conR ${Mezcla.casan(x, z)} · $conG ${Mezcla.casan(x, w)}")

    // ================================================================ cuándo pregunta
    fun oido(n: Int, clase: Int = ECO) = CambioOido("c$n", "c${n + 1}", clase, 8.0, POP, floatArrayOf(1f, 1f, .5f, 1f), 9.0)
    es("un cambio acaba cuando se deja de oír la de antes, y un respiro", abs(CambioOido.acaba(4.0, 8.0, -1.0, 1.0) - (8.0 + CambioOido.RESPIRO)) < 1e-9 && abs(CambioOido.acaba(4.0, 8.0, 6.0, 1.05) - (6.1 + CambioOido.RESPIRO)) < 1e-9 && CambioOido.acaba(4.0, 2.0, 3.0, 1.0) == 4.0 + CambioOido.RESPIRO)
    // (n cambios seguidos; en cada uno, la nueva suena de principio a fin y se puede preguntar)
    fun pregunta(e: Encuesta, n: Int, votos: Int, nuevo: Boolean = false, luego: (Encuesta) -> Unit) = (1..n).filter { k -> e.pasa(oido(k), votos, nuevo); var si = false; var t = 0.0; while (t < 30) { if (e.toca("c${k + 1}", t, true) != null) { si = true; luego(e) }; t += .25 }; si }
    es("al principio, cada dos cambios", pregunta(Encuesta(), 8, 0) { it.responde() } == listOf(2, 4, 6, 8)); es("con unos cuantos votos, cada cuatro; y con muchos, cada ocho", pregunta(Encuesta(), 9, 10) { it.responde() } == listOf(4, 8) && pregunta(Encuesta(), 17, 60) { it.responde() } == listOf(8, 16))
    es("de una manera de cambiar de la que aún no has dicho nada, un poco antes", pregunta(Encuesta(), 7, 10, true) { it.responde() } == listOf(3, 6))
    es("si no contestas, cada vez pregunta menos", pregunta(Encuesta(), 24, 0) { it.calla() } == listOf(2, 6, 12, 20)); es("y si vuelves a contestar, como antes", Encuesta(0, 5).let { it.responde(); it.calladas == 0 && it.desde == 0 })
    val e1 = Encuesta(1, 0); e1.pasa(oido(1), 0, false); es("no pregunta hasta que el cambio se ha oído entero", e1.toca("c2", 5.0, true) == null && e1.toca("c2", 8.9, true) == null && e1.toca("c2", 9.1, true)?.a == "c1"); es("y solo una vez", e1.toca("c2", 9.4, true) == null)
    val e2 = Encuesta(1, 0); e2.pasa(oido(1), 0, false); es("con algo encima, espera a que se vaya", e2.toca("c2", 9.5, false) == null && e2.toca("c2", 14.0, true) != null)
    val e3 = Encuesta(1, 0); e3.pasa(oido(1), 0, false); es("pero no mucho: luego ya no se acuerda nadie", e3.toca("c2", 9.5, false) == null && e3.toca("c2", 9.0 + 21, true) == null && e3.toca("c2", 10.0, true) == null)
    val e4 = Encuesta(1, 0); e4.pasa(oido(1), 0, false); es("si saltas a otra, no pregunta por esa", e4.toca("c7", 1.0, true) == null && e4.toca("c2", 12.0, true) == null); e4.pasa(oido(7), 0, false); es("pregunta por el siguiente", e4.toca("c8", 9.5, true)?.a == "c7")
    val e5 = Encuesta(1, 0); e5.pasa(oido(1), 0, false); e5.deja(); es("si cambias tú de canción o se para, ese no cuenta", e5.toca("c2", 9.5, true) == null)
    es("lo que se apunta es ese cambio", oido(3, FRENO).voto(YA, false, Voto.LARGO).let { it.a == "c3" && it.b == "c4" && it.clase == FRENO && it.dur == 8.0 && it.aire == POP && !it.gusta && it.porque == Voto.LARGO && it.ts == YA })
    // lo que contesta
    es("lo que puede fallar, cada cosa con su botón", Encuesta.PORQUE.size == 4 && Encuesta.PORQUE.all { it.length in 5..22 }); val dichos = (0..4).map { Encuesta.dice(false, it) } + Encuesta.dice(true, 0); es("y a cada cosa, lo suyo, en una línea o dos", dichos.toSet().size == 6 && dichos.all { it.length in 8..34 && !it.contains('—') }, dichos)

    println(if (mal == 0) "TODO BIEN: $bien de $bien" else "$mal mal de ${bien + mal}"); if (mal > 0) System.exit(1)
}
