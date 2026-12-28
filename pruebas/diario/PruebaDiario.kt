// 9.0 beta 5 · Prueba en el ordenador de las cuentas de «Tú» (Diario.kt): la tira de los meses, el calendario de cada uno, lo que cambia
// de un mes a otro, a qué hora escuchas y lo que sonaba tal día como hoy.
// Uso: pruebas/diario/diario.sh
import java.util.Calendar
import java.util.TimeZone
import kotlin.system.exitProcess
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

private val TZ: TimeZone = TimeZone.getTimeZone("Europe/Madrid")
private fun ts(y: Int, m: Int, d: Int, h: Int = 12): Long = Calendar.getInstance(TZ).also { it.clear(); it.set(y, m - 1, d, h, 0) }.timeInMillis
private fun dia(y: Int, m: Int, d: Int): Long = Meses.dia(ts(y, m, d), Calendar.getInstance(TZ))
private val HOY = ts(2026, 12, 27, 17)

fun tira() {
    val t = Diario.tira(mapOf("2026-08" to 3600.0, "2026-10" to 7200.0, "2026-12" to 60.0), "2026-12")
    mira("de la primera vez a hoy, también los meses sin nada", t.map { it.clave } == listOf("2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"), t.map { it.clave })
    mira("cada mes, con lo suyo", t.map { it.sec } == listOf(0.0, 3600.0, 0.0, 7200.0, 0.0, 60.0), t.map { it.sec })
    mira("aunque lleves poco, se ven seis meses", Diario.tira(mapOf("2026-12" to 9.0), "2026-12").size == 6 && Diario.tira(emptyMap(), "2026-01").map { it.clave }.first() == "2025-08")
    val l = Diario.tira(mapOf("2024-11" to 1.0, "2026-12" to 1.0), "2026-12"); mira("dos años y pico, todos seguidos", l.size == 26 && l.first().clave == "2024-11" && l[2].clave == "2025-01", l.size)
    mira("un mes de después de hoy (el reloj cambió) no sale", Diario.tira(mapOf("2027-03" to 5.0, "2026-12" to 9.0), "2026-12").last().clave == "2026-12")
}

fun nombres() {
    mira("el mes de este año, a secas", Diario.nombre("2026-08", "2026-12") == "agosto", Diario.nombre("2026-08", "2026-12"))
    mira("el de otro año, con su año", Diario.nombre("2025-12", "2026-12") == "diciembre de 2025", Diario.nombre("2025-12", "2026-12"))
    mira("entero, siempre con su año", Diario.entero("2026-12") == "diciembre de 2026")
    mira("en corto", Diario.corto("2026-01") == "ene" && Diario.corto("2026-09") == "sep")
}

fun calendario() {
    // diciembre de 2026 empieza en martes y tiene 31 días
    val d = mapOf(dia(2026, 12, 1) to 1200.0, dia(2026, 12, 4) to 7200.0, dia(2026, 12, 5) to 3600.0, dia(2026, 12, 27) to 5400.0, dia(2026, 12, 6) to 20.0)
    val c = Diario.casillas("2026-12", d, HOY, TZ)
    mira("la semana empieza en lunes", c.size % 7 == 0 && c[0] == null && c[1]?.n == 1, c.take(9).map { it?.n })
    mira("están todos sus días, y ninguno más", c.filterNotNull().map { it.n } == (1..31).toList() && c.size == 35, c.size)
    fun q(n: Int) = c.filterNotNull().first { it.n == n }
    mira("hoy es hoy, y los que faltan, faltan", q(27).hoy && c.filterNotNull().count { it.hoy } == 1 && !q(27).falta && q(28).falta && !q(26).falta)
    mira("cuanto más, más lleno: de 0 a 4", q(4).nivel == 4 && q(1).nivel in 1..2 && q(5).nivel in 2..3 && q(2).nivel == 0 && q(5).nivel > q(1).nivel, listOf(1, 2, 4, 5, 27).map { q(it).nivel })
    mira("unos segundos sueltos no cuentan como día con música", q(6).nivel == 0)
    mira("cada uno sabe qué día es", q(4).dia == dia(2026, 12, 4) && q(4).sec == 7200.0); mira("y cómo se llama", Diario.delDia(q(4), "2026-12") == "Viernes 4", Diario.delDia(q(4), "2026-12"))
    // un día enorme no deja a los demás en nada
    val g = Diario.casillas("2026-11", (1..20).associate { dia(2026, 11, it) to 3600.0 } + (dia(2026, 11, 21) to 60000.0), HOY, TZ).filterNotNull(); mira("un día enorme no apaga a los demás", g.first { it.n == 3 }.nivel >= 3 && g.first { it.n == 21 }.nivel == 4, g.first { it.n == 3 }.nivel)
    // el mes del cambio de hora (octubre de 2026: el 25 tiene 25 horas) y febrero, que cabe en cuatro semanas justas en 2027
    mira("el mes del cambio de hora, igual", Diario.casillas("2026-10", mapOf(dia(2026, 10, 25) to 4000.0, dia(2026, 10, 31) to 4000.0), HOY, TZ).filterNotNull().filter { it.nivel > 0 }.map { it.n } == listOf(25, 31))
    mira("febrero de 2027 cabe en cuatro filas", Diario.casillas("2027-02", emptyMap(), HOY, TZ).size == 28 && Diario.casillas("2027-02", emptyMap(), HOY, TZ).all { it!!.falta })
}

fun cambios() {
    fun va(a: Double, b: Double, medias: Boolean = false) = Diario.compara(a * 3600, b * 3600, "noviembre", medias)
    mira("más", va(17.0, 12.0) == "5 h más que en noviembre", va(17.0, 12.0)); mira("menos", va(9.0, 12.2) == "3 h menos que en noviembre", va(9.0, 12.2))
    mira("a medio mes se compara con esos mismos días", va(17.0, 12.0, true) == "5 h más que en noviembre a estas alturas", va(17.0, 12.0, true))
    mira("una hora y pico, con sus minutos", va(5.0, 3.67) == "1 h 20 min más que en noviembre", va(5.0, 3.67)); mira("menos de una hora", va(2.0, 1.5) == "30 min más que en noviembre", va(2.0, 1.5))
    mira("casi igual", va(12.2, 12.0) == "Casi lo mismo que en noviembre" && va(0.5, 0.48).startsWith("Casi"), va(12.2, 12.0)); mira("sin nada con qué comparar, nada", va(5.0, 0.0) == "" && va(5.0, 0.01) == "", va(5.0, 0.01))
    mira("si aún no has puesto nada, tampoco", va(0.0, 5.0) == "")
    val dias = (1..30).associate { dia(2026, 11, it) to 100.0 }; mira("lo que llevabas el mes pasado a día 27", Diario.hasta(dias, "2026-11", 27, TZ) == 2700.0, Diario.hasta(dias, "2026-11", 27, TZ))
    mira("el 31 de un mes de 31, con todo el de 30", Diario.hasta(dias, "2026-11", 31, TZ) == 3000.0)
}

fun horas() {
    val h = DoubleArray(24); h[22] = 100.0; h[23] = 300.0; h[0] = 250.0; h[9] = 280.0
    mira("las tres horas que más suenan, aunque pasen de las doce", Diario.pico(h) == 22, Diario.pico(h)); mira("dicho en una frase", Diario.cuando(h) == "Sobre todo entre las 22:00 y la 1:00", Diario.cuando(h))
    val m = DoubleArray(24); m[8] = 9.0; m[9] = 9.0; m[10] = 5.0; mira("por la mañana", Diario.cuando(m) == "Sobre todo entre las 8:00 y las 11:00", Diario.cuando(m))
    val u = DoubleArray(24); u[1] = 9.0; mira("con una sola hora, empieza por ella", Diario.cuando(u) == "Sobre todo entre la 1:00 y las 4:00", Diario.cuando(u))
    mira("sin nada, nada", Diario.cuando(DoubleArray(24)) == "")
    val d = DoubleArray(7); d[5] = 9.0; d[0] = 3.0; mira("tu día", Diario.tuDia(d) == "El viernes es tu día", Diario.tuDia(d)); mira("sin nada, ninguno", Diario.tuDia(DoubleArray(7)) == "")
}

fun vueltas() {
    fun v(vararg d: Pair<Long, Double>) = d.toMap().let { m -> Diario.vuelta(HOY, TZ) { m[it] ?: 0.0 } }
    val a = v(dia(2025, 12, 27) to 3000.0, dia(2026, 9, 27) to 9000.0)
    mira("hace un año hoy", a?.dice == "Hace un año hoy" && a.dia == dia(2025, 12, 27), a?.dice); mira("y se sabe de cuándo a cuándo", a!!.a == ts(2025, 12, 27, 0) && a.b == ts(2025, 12, 28, 0))
    mira("si ese día no pusiste nada, el de al lado", v(dia(2025, 12, 29) to 3000.0, dia(2025, 12, 25) to 5000.0)?.let { it.dice == "Hace un año, por estos días" && it.dia == dia(2025, 12, 25) } == true)
    mira("hace dos años", v(dia(2024, 12, 27) to 3000.0)?.dice == "Hace dos años hoy"); mira("con un ratito no basta", v(dia(2025, 12, 27) to 200.0) == null)
    mira("sin un año todavía, hace seis meses", v(dia(2026, 6, 27) to 3000.0, dia(2026, 11, 27) to 9000.0)?.dice == "Hace seis meses hoy"); mira("o hace tres", v(dia(2026, 9, 27) to 3000.0, dia(2026, 11, 27) to 9000.0)?.dice == "Hace tres meses hoy")
    mira("o hace uno", v(dia(2026, 11, 27) to 3000.0)?.dice == "Hace un mes hoy"); mira("sin nada, nada", v() == null)
    // el 31 de marzo hace un mes no existe el 31 de febrero: el último que hubo
    val f = Diario.vuelta(ts(2026, 3, 31), TZ) { if (it == dia(2026, 2, 28)) 3000.0 else 0.0 }; mira("el 31, hace un mes, es el último de febrero", f?.dia == dia(2026, 2, 28), f?.dia)
}

fun siempre() {
    val y = Diario.anios(mapOf("2025-11" to 3600.0, "2026-02" to 36000.0, "2026-12" to 18000.0), "2026-12")
    mira("cada año, con sus doce meses, el de ahora delante", y.map { it.anio } == listOf(2026, 2025) && y.all { it.meses.size == 12 }, y.map { it.anio })
    val m = y[0].meses; mira("cuanto más, más lleno", m[1].nivel == 4 && m[11].nivel in 2..3 && m[4].nivel == 0 && y[1].meses[10].nivel == 1, m.map { it.nivel })
    mira("los de después de hoy, faltan", Diario.anios(mapOf("2026-02" to 9.0), "2026-06").first().meses.map { it.falta } == List(12) { it > 5 })
}

fun arriba() {
    // con qué mes se entra
    mira("se entra por el mes de ahora", Diario.deEntrada(mapOf("2026-10" to 900.0, "2026-12" to 80.0), "2026-12") == "2026-12")
    mira("el día 1, sin nada todavía, por el último que tenga", Diario.deEntrada(mapOf("2026-10" to 900.0, "2026-12" to 12.0), "2026-12") == "2026-10", Diario.deEntrada(mapOf("2026-10" to 900.0, "2026-12" to 12.0), "2026-12"))
    mira("sin nada, por todo", Diario.deEntrada(emptyMap(), "2026-12") == "" && Diario.deEntrada(mapOf("2026-12" to 5.0), "2026-12") == "")
    // la cifra grande, en la unidad de donde acaba (mientras cuenta no salta de minutos a horas)
    fun c(s: Double, de: Double = s) = Diario.cifra(s, de)
    fun h(x: Double) = x * 3600
    mira("muchas horas, enteras", c(h(42.2)) == "42" && c(h(21.1), h(42.2)) == "21" && Diario.unidad(h(42.2)) == "horas" && c(h(12345.0)) == "12.345", c(h(42.2)) + " " + c(h(12345.0)))
    mira("pocas, con su decimal", c(h(3.5)) == "3,5" && c(h(3.0)) == "3" && c(h(1.52), h(3.5)) == "1,5" && Diario.unidad(h(3.5)) == "horas", c(h(3.5)))
    mira("una hora, en singular", c(3600.0) == "1" && Diario.unidad(3600.0) == "hora"); mira("menos de una hora, en minutos", c(1800.0) == "30" && Diario.unidad(1800.0) == "minutos" && Diario.unidad(60.0) == "minuto" && c(0.0, 1800.0) == "0")
    mira("nueve horas y 59 minutos y medio son 10", c(35970.0) == "10", c(35970.0))
    // la frase de debajo
    fun f(canciones: Int, artistas: Int, nuevas: Int, dias: Int, racha: Int = 0, red: Double = 0.0, sec: Double = h(42.0)) = Diario.frase(canciones, artistas, nuevas, dias, racha, red, sec)
    mira("lo de un mes, en una frase", f(118, 41, 12, 23, 5) == "*118* canciones de *41* artistas, *12* por primera vez, en *23* días. Llevas *5* días seguidos.", f(118, 41, 12, 23, 5))
    mira("en singular", f(1, 1, 0, 1) == "*1* canción de *1* artista, en *1* día.", f(1, 1, 0, 1)); mira("un día no es una racha", !f(9, 2, 0, 3, 1).contains("seguidos"))
    mira("el primer mes son todas nuevas: no hace falta decirlo", !f(20, 5, 20, 6).contains("primera"), f(20, 5, 20, 6)); mira("miles, con su punto", f(12345, 300, 0, 900).startsWith("*12.345* canciones"), f(12345, 300, 0, 900))
    mira("sin saber de quién son", f(3, 0, 0, 2) == "*3* canciones, en *2* días.", f(3, 0, 0, 2))
    mira("si un buen rato fue de radio, se dice", f(118, 41, 0, 23, 0, h(6.0)) == "*118* canciones de *41* artistas, en *23* días. *6 h* fueron de radio y YouTube.", f(118, 41, 0, 23, 0, h(6.0)))
    mira("si fue un momento, no", !f(118, 41, 0, 23, 0, h(1.0)).contains("radio")); mira("si solo fue radio, solo eso", f(0, 0, 0, 3, 0, h(2.0), h(2.0)) == "Todo de radio y YouTube, en *3* días.", f(0, 0, 0, 3, 0, h(2.0), h(2.0)))
    // de qué hora a qué hora va un día, también los de 23 y 25 horas
    val x = Diario.limitesDia("2026-12", 4, TZ); mira("un día va de medianoche a medianoche", x.first == ts(2026, 12, 4, 0) && x.second == ts(2026, 12, 5, 0), x)
    val v = Diario.limitesDia("2026-10", 25, TZ); mira("el del cambio de hora tiene 25", v.second - v.first == 25 * 3_600_000L, (v.second - v.first) / 3_600_000); mira("el último del mes acaba en el siguiente", Diario.limitesDia("2026-12", 31, TZ).second == ts(2027, 1, 1, 0))
}

fun main() {
    tira(); nombres(); arriba(); calendario(); cambios(); horas(); vueltas(); siempre()
    println(if (fallos == 0) "TODO BIEN · $van de $van" else "$fallos MAL de $van"); exitProcess(if (fallos == 0) 0 else 1)
}
