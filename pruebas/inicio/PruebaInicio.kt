// 9.0 · Prueba en el ordenador de lo que se calcula en la Inicio nueva: la ruleta del tocadiscos (Giro, en Cuentas.kt), qué animación
// sale al abrir (Baraja), cuánto se pide al pedir una mezcla con palabras (Pedido) y a dónde se va con «salta al estribillo» (Estribillo).
// Uso: pruebas/inicio/inicio.sh
import kotlin.math.abs
import kotlin.random.Random

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

fun ruleta() {
    val v = Giro.BOTON
    mira("el botón gira unos 2,3 segundos", abs(Giro.dura(v) - 2.27f) < .05f, Giro.dura(v))
    mira("pasan unas 21 canciones", Giro.cuantas(v) in 20..22, Giro.cuantas(v))
    mira("al caer, la última que pasó es la que toca", Giro.cual(v, Giro.dura(v)) == Giro.cuantas(v) - 1, Giro.cual(v, Giro.dura(v)))
    mira("nunca se pasa de la última, aunque el fotograma llegue tarde", Giro.cual(v, 60f) == Giro.cuantas(v) - 1, Giro.cual(v, 60f))
    mira("empieza por la primera", Giro.cual(v, 0f) == 0, Giro.cual(v, 0f))
    var ant = 0; var seguidas = true; var t = 0f
    while (t < Giro.dura(v)) { val c = Giro.cual(v, t); if (c < ant || c > ant + 1) seguidas = false; ant = c; t += .004f }
    mira("pasan de una en una, sin saltarse ninguna", seguidas, ant)
    mira("cada una se ve más que la anterior (se va frenando)", run {
        val d = ArrayList<Float>(); var c = 0; var ini = 0f; var x = 0f; while (x < Giro.dura(v)) { val k = Giro.cual(v, x); if (k != c) { d.add(x - ini); ini = x; c = k }; x += .001f }
        d.zipWithNext().all { (a, b) -> b >= a - .003f }
    })
    mira("gira hacia el lado del dedo", Giro.angulo(900f, 1f) > 0f && Giro.angulo(-900f, 1f) < 0f)
    mira("la velocidad al caer es la de caer", abs(abs(Giro.velocidad(v, Giro.dura(v))) - Giro.CAE) < .5f, Giro.velocidad(v, Giro.dura(v)))
    mira("un empujoncito no es la ruleta", Giro.lanza(90f) == 0f && Giro.lanza(-120f) == 0f)
    mira("un giro flojo llega al mínimo", Giro.lanza(200f) == 800f && Giro.lanza(-200f) == -800f, Giro.lanza(200f))
    mira("uno normal sale algo más rápido que el dedo", abs(Giro.lanza(900f) - 1170f) < .01f, Giro.lanza(900f))
    mira("uno fortísimo no pasa del máximo", Giro.lanza(9000f) == 1500f, Giro.lanza(9000f))
}

fun dedo() {
    fun g(vararg p: Pair<Long, Float>) = Giro.Dedo().also { d -> p.forEach { (t, x) -> d.apunta(t, x) } }
    val d = Giro.Dedo(); for (i in 0..20) d.apunta(i * 10L, i * 5f)
    mira("la velocidad del dedo al soltar", abs(d.impulso(205L) - 500f) < 1f, d.impulso(205L))
    mira("si el dedo ya estaba parado, no hay impulso", d.impulso(200L + 141L) == 0f, d.impulso(341L))
    mira("solo cuenta lo último: iba deprisa y frenó", run { val e = Giro.Dedo(); for (i in 0..20) e.apunta(i * 10L, i * 20f); for (i in 1..20) e.apunta(200L + i * 10, 400f + i * .5f); abs(e.impulso(402L)) < 60f })
    mira("un solo punto no es un giro", g(0L to 10f).impulso(5L) == 0f)
    mira("dos puntos en el mismo instante no dan infinito", g(5L to 10f, 5L to 60f).impulso(6L).let { it.isFinite() && abs(it) <= 50f / .016f + 1f }, g(5L to 10f, 5L to 60f).impulso(6L))
    val largo = Giro.Dedo(); for (i in 0..5000) largo.apunta(i * 4L, i * 1f)
    mira("arrastrar mucho rato no llena la memoria", largo.puntos <= 64 && abs(largo.impulso(20002L) - 250f) < 2f, "${largo.puntos} ${largo.impulso(20002L)}")
}

fun pasan() {
    val r = Random(4); val todas = (0 until 30).map { "c$it" }
    val p = Giro.pasan(todas, "c7", 21, r)
    mira("pasan las que tocan y la última es la elegida", p.size == 21 && p.last() == "c7", p)
    mira("nunca dos veces seguidas la misma", (0 until 300).all { k -> Giro.pasan(todas.take(2 + k % 5), "c1", 21, r).zipWithNext().all { (a, b) -> a != b } })
    mira("la elegida no sale justo antes de caer", (0 until 200).all { Giro.pasan(todas, "c3", 12, r).dropLast(1).takeLast(3).none { it == "c3" } })
    mira("con una sola canción, es esa", Giro.pasan(listOf("c1"), "c1", 21, r).toSet() == setOf("c1"))
    mira("sin canciones de sobra no se rompe", Giro.pasan(emptyList(), "c1", 5, r).last() == "c1")
}

fun aperturas() {
    val ocho = listOf("gota", "luz", "funda", "letras", "planeta", "onda", "barras", "amanecer"); val r = Random(9)
    var bolsa = ""; var ult = ""; val sale = ArrayList<String>()
    repeat(8 * 200) { val s = Baraja.saca(bolsa, ult, ocho, r); bolsa = s.bolsa; ult = s.sale; sale.add(s.sale) }
    mira("salen las ocho antes de repetir ninguna", sale.chunked(8).all { it.toSet().size == 8 }, sale.take(16))
    mira("nunca la misma dos veces seguidas", sale.zipWithNext().all { (a, b) -> a != b })
    mira("no van siempre en el mismo orden", sale.chunked(8).toSet().size > 150, sale.chunked(8).toSet().size)
    mira("cada una abre la vuelta alguna vez", sale.chunked(8).map { it[0] }.toSet().size == 8)
    val v = Baraja.saca("una-que-ya-no-existe,luz", "gota", ocho, r)
    mira("si guarda una que ya no existe, se la salta", v.sale == "luz", v.sale)
    mira("con la bolsa estropeada, empieza otra", Baraja.saca(",,;;", "", ocho, r).sale in ocho)
    mira("con una sola, sale esa", Baraja.saca("", "gota", listOf("gota"), r).sale == "gota")
    mira("sin ninguna, no se rompe", Baraja.saca("", "", emptyList(), r).sale == "")
}

/** 9.0 · «Despiértame a las siete y media», dicho de todas las maneras (las frases, ya sin acentos ni signos). */
fun horas() {
    fun h(t: String, x: String) { val v = Pedido.hora(t); val s = if (v == null) "nada" else if (v < 0) "no existe" else "${v / 60}:${"${v % 60}".padStart(2, '0')}"; mira("«$t»: $x", s == x, s) }
    h("despiertame a las siete y media", "7:30"); h("despiertame a las 7 y media", "7:30"); h("despiertame a las 7 30", "7:30"); h("despiertame manana a las 8", "8:00"); h("a las siete y pico", "7:00")
    h("pon el despertador a las ocho menos cuarto", "7:45"); h("a las ocho menos cuarto de la tarde", "19:45"); h("a las nueve menos veinticinco", "8:35"); h("a la una menos cuarto de la tarde", "12:45"); h("a las 11 menos 10 de la noche", "22:50")
    h("a las siete y cinco", "7:05"); h("a las siete y veinticinco", "7:25"); h("a las siete y treinta y cinco", "7:35"); h("a las seis treinta", "6:30"); h("a las siete cuarenta y cinco", "7:45"); h("a las 19 45", "19:45"); h("a las veintitres", "23:00")
    h("a las doce de la noche", "0:00"); h("a las 12 de la noche", "0:00"); h("a las 24", "0:00"); h("a las doce menos diez de la noche", "23:50"); h("a las doce", "12:00"); h("a las doce de la manana", "12:00"); h("a las doce y media de la madrugada", "0:30")
    h("a la una de la madrugada", "1:00"); h("a las dos de la noche", "2:00"); h("a la una y media de la tarde", "13:30"); h("a las diez de la noche", "22:00"); h("a las 22 de la noche", "22:00"); h("a las 5 por la tarde", "17:00"); h("a la una del mediodia", "13:00"); h("a las 7 30 p m", "19:30"); h("a las 7 30 a m", "7:30"); h("a las 12 a m", "0:00")
    h("a las siete en punto de la manana", "7:00"); h("pon la alarma para las seis y cuarto todos los dias", "6:15"); h("a las 8 de la manana de lunes a viernes", "8:00"); h("alarma a las nueve los fines de semana", "9:00"); h("a las siete y despues pon musica", "7:00"); h("despiertame a las siete por favor", "7:00")
    h("a las 27", "no existe"); h("a las 7 80", "no existe"); h("despiertame con musica suave", "nada"); h("quita la alarma", "nada"); h("despiertame a las tantas", "nada"); h("despiertame a las", "nada"); h("", "nada")
}

fun pedidos() {
    fun q(t: String, n: Int?, m: Int?) { val c = Pedido.cuanto(t); mira("«$t»", c.canciones == n && c.minutos == m, "${c.canciones} canciones, ${c.minutos} minutos") }
    q("una hora de fiesta", null, 60); q("20 canciones tranquilas", 20, null); q("media hora para correr", null, 30)
    q("hora y media de salsa", null, 90); q("una hora y media de salsa", null, 90); q("dos horas y media de rock", null, 150)
    q("una hora y cuarto", null, 75); q("tres cuartos de hora de pop", null, 45); q("un par de horas de trabajo", null, 120)
    q("45 minutos de cardio", null, 45); q("1 h de rock", null, 60); q("90 min de techno", null, 90)
    q("veinte canciones para cantar", 20, null); q("quince temas de los rayos", 15, null); q("cinco canciones tristes", 5, null); q("un par de canciones de kora", 2, null)
    q("treinta y cinco canciones", 35, null); q("cuarenta minutos de siesta", null, 40)
    q("una cancion de kora", null, null); q("algo para el gimnasio", null, null); q("musica de los 80", null, null); q("como si fuera viernes", null, null)
    q("la hora feliz", null, null); q("a esta hora de la tarde", null, null); q("canciones de una hora perdida de mi vida en minutos musicales", null, 60)
    q("500 canciones", 60, null); q("20 horas de musica", null, 300); q("0 canciones", null, null)
}

fun estribillo() {
    fun q(t: String, va: Boolean, otra: Boolean = false, de: String = "") { val p = Estribillo.pide(t); mira("«$t»" + (if (va) "" else " no es pedir el estribillo"), if (va) p != null && p.otra == otra && p.de == de else p == null, p?.let { "otra ${it.otra}, de «${it.de}»" }) }
    for (t in listOf("salta al estribillo", "saltate al coro", "ve al estribillo", "llevame al estribillo", "pon el estribillo", "ponme el coro", "quiero oir el estribillo", "al estribillo", "el estribillo", "estribillo", "adelanta hasta el estribillo",
        "adelantala al coro", "pasa al siguiente estribillo", "vamos directo al estribillo", "pon la parte del estribillo", "el estribillo de esta cancion", "salta al estribillo de esta", "pon el coro de la cancion", "dale al coro", "puedes ir al estribillo")) q(t, true)
    for (t in listOf("otra vez el estribillo", "repite el estribillo", "vuelve al estribillo", "vuelve a poner el coro", "el estribillo otra vez", "pon otra vez el estribillo", "ponme el coro de nuevo", "repiteme el coro", "quiero oir otra vez el estribillo")) q(t, true, otra = true)
    q("ponme el estribillo de bailando", true, de = "bailando"); q("quiero escuchar el coro de la bicicleta", true, de = "la bicicleta"); q("el estribillo de despacito", true, de = "despacito"); q("salta al estribillo de la flaca otra vez", true, otra = true, de = "la flaca"); q("el coro de la flaca de nuevo", true, otra = true, de = "la flaca")
    for (t in listOf("me gusta el estribillo", "que dice el estribillo", "cual es el estribillo", "pon musica con coros", "pon un coro gospel", "salta esta", "pon algo tranquilo", "no me gusta el coro", "canciones de coro", "")) q(t, false)
    // sus veces: de 40 a 60 s, de 100 a 121 y de 160 a 180,5
    val c = intArrayOf(400, 600, 1000, 1210, 1600, 1805)
    fun a(t: Double, otra: Boolean, va: Double?) = mira("en el segundo $t" + (if (otra) ", «otra vez»" else ""), Estribillo.momento(c, t, otra) == va, Estribillo.momento(c, t, otra))
    a(5.0, false, 40.0); a(39.5, false, 100.0); a(50.0, false, 100.0); a(130.0, false, 160.0); a(170.0, false, 160.0); a(190.0, false, 160.0)
    a(5.0, true, 40.0); a(55.0, true, 40.0); a(62.0, true, 40.0); a(100.5, true, 100.0); a(159.0, true, 100.0); a(200.0, true, 160.0)
    mira("sin estribillo, a ningún sitio", Estribillo.momento(IntArray(0), 10.0, false) == null)
}

fun main() {
    ruleta(); dedo(); pasan(); aperturas(); pedidos(); horas(); estribillo()
    println(if (fallos == 0) "\nTODO BIEN: $van de $van" else "\n$fallos MAL de $van"); if (fallos > 0) kotlin.system.exitProcess(1)
}
