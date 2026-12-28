package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 9.0 beta 5 · Las cuentas de «Tú»: tus meses, el calendario de cada uno, lo que cambia y lo que sonaba tal día como hoy. */
internal object Diario {
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val SEMANA = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private fun mes(clave: String): Int = clave.substringAfter('-').toInt()
    private fun anio(clave: String): Int = clave.substringBefore('-').toInt()
    private fun cal(ts: Long, tz: TimeZone): Calendar = Calendar.getInstance(tz).also { it.timeInMillis = ts }

    // ---------------------------------------------------------------- los meses
    /** Un mes en la tira. */
    class Palo(val clave: String, val sec: Double)
    /** Del primer mes con música a [hoy], sin saltarse ninguno (y nunca menos de seis). */
    fun tira(segs: Map<String, Double>, hoy: String): List<Palo> {
        val a = minOf(segs.filter { it.value > 0 && it.key <= hoy }.keys.minOrNull() ?: hoy, Meses.mas(hoy, -5)); val l = ArrayList<Palo>(); var c = a
        while (c <= hoy) { l.add(Palo(c, segs[c] ?: 0.0)); c = Meses.mas(c, 1) }; return l
    }
    /** «agosto» o, si no es de este año, «agosto de 2025». */
    fun nombre(clave: String, hoy: String): String = MESES[mes(clave) - 1] + (if (anio(clave) == anio(hoy)) "" else " de ${anio(clave)}")
    /** «diciembre de 2026», siempre con su año. */
    fun entero(clave: String): String = MESES[mes(clave) - 1] + " de ${anio(clave)}"
    fun corto(clave: String): String = MESES[mes(clave) - 1].take(3)
    /** Con cuál se entra: el de ahora o, si aún no tiene nada, el último que lo tenga ("": con ninguno, todo junto). */
    fun deEntrada(segs: Map<String, Double>, hoy: String): String = segs.filter { it.value >= 60 && it.key <= hoy }.keys.maxOrNull() ?: ""

    // ---------------------------------------------------------------- lo de arriba
    private fun miles(n: Long): String { if (n < 10000) return "$n"; val s = "$n"; return s.indices.joinToString("") { (if (it > 0 && (s.length - it) % 3 == 0) "." else "") + s[it] } }
    private fun decimas(sec: Double): Long = Math.round(sec / 360)
    /** La cifra grande: [sec] escrito como se escribe [de], que es donde acaba (mientras cuenta no pasa de minutos a horas). */
    fun cifra(sec: Double, de: Double): String {
        if (de < 3600) return "${if (sec <= 0) 0 else max(1L, Math.round(sec / 60))}"
        val x = decimas(sec); return if (decimas(de) >= 100) miles(Math.round(sec / 3600)) else if (x % 10 == 0L) "${x / 10}" else "${x / 10},${x % 10}"
    }
    fun unidad(de: Double): String = if (de < 3600) (if (Math.round(de / 60) <= 1) "minuto" else "minutos") else if (decimas(de) == 10L) "hora" else "horas"
    /** Lo de un mes (o lo de siempre) en una frase; entre asteriscos, lo que va en negrita. [red]: los segundos de radio y de YouTube, que cuentan en [sec]. */
    fun frase(canciones: Int, artistas: Int, nuevas: Int, dias: Int, racha: Int, red: Double, sec: Double): String {
        fun de(n: Int, uno: String, son: String) = "*${miles(n.toLong())}* " + (if (n == 1) uno else son)
        val en = "en " + de(dias, "día", "días") + "."; val sigue = if (racha > 1) " Llevas *$racha* días seguidos." else ""
        if (canciones == 0) return (if (red > 0) "Todo de radio y YouTube, $en" else "Música $en") + sigue
        val o = StringBuilder(de(canciones, "canción", "canciones")); if (artistas > 0) o.append(" de ").append(de(artistas, "artista", "artistas"))
        if (nuevas in 1 until canciones) o.append(", *${miles(nuevas.toLong())}* por primera vez"); o.append(", ").append(en).append(sigue)
        if (red >= 600 && red >= sec * .1) o.append(" *${rato(red)}* fueron de radio y YouTube."); return o.toString()
    }

    /** Lo lleno que va un día (o un mes) al lado de los demás, de 0 a 4. */
    private fun nivel(sec: Double, tope: Double): Int = if (sec < 60) 0 else (sec / max(60.0, tope) * 4 + .5).toInt().coerceIn(1, 4)
    /** Con qué se compara: el que más, sin contar los que se salen (un día enorme dejaría a los demás en nada). */
    private fun tope(l: Collection<Double>): Double { val s = l.filter { it >= 60 }.sorted(); return if (s.isEmpty()) 0.0 else s[((s.size - 1) * .85).roundToInt()] }

    /** Un mes en el año entero, para «Siempre». */
    class Celda(val clave: String, val sec: Double, val nivel: Int, val falta: Boolean)
    class Anio(val anio: Int, val meses: List<Celda>)
    /** Todos los años, el de ahora delante, con sus doce meses. */
    fun anios(segs: Map<String, Double>, hoy: String): List<Anio> {
        val t = tope(segs.values); val desde = segs.filter { it.value > 0 }.keys.minOrNull()?.let { min(anio(it), anio(hoy)) } ?: anio(hoy)
        return (anio(hoy) downTo desde).map { y -> Anio(y, (0..11).map { i -> val c = Meses.mas("$y-01", i); val s = segs[c] ?: 0.0; Celda(c, s, nivel(s, t), c > hoy) }) }
    }

    // ---------------------------------------------------------------- el calendario
    /** Un día del mes: su número, qué día es (los días seguidos van de uno en uno), cuánto y lo lleno que va; si es hoy o todavía no ha llegado. */
    class Casilla(val n: Int, val dia: Long, val sec: Double, val nivel: Int, val hoy: Boolean, val falta: Boolean)
    /** El mes por semanas, de lunes a domingo (null: huecos de antes del día 1 y de después del último). [dias]: lo escuchado, por el número de cada día. */
    fun casillas(clave: String, dias: Map<Long, Double>, ahora: Long, tz: TimeZone): List<Casilla?> {
        val c = cal(Meses.limites(clave, tz).first, tz); val van = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; val son = c.getActualMaximum(Calendar.DAY_OF_MONTH); val d0 = Meses.dia(c.timeInMillis, c); val hoy = Meses.dia(ahora, cal(ahora, tz))
        val t = tope((0 until son).map { dias[d0 + it] ?: 0.0 }); val l = ArrayList<Casilla?>(); repeat(van) { l.add(null) }
        for (i in 0 until son) { val d = d0 + i; val s = dias[d] ?: 0.0; l.add(Casilla(i + 1, d, s, nivel(s, t), d == hoy, d > hoy)) }
        while (l.size % 7 != 0) l.add(null); return l
    }
    /** De cuándo a cuándo va el día [n] de un mes. */
    fun limitesDia(clave: String, n: Int, tz: TimeZone): Pair<Long, Long> { val c = cal(Meses.limites(clave, tz).first, tz); c.add(Calendar.DAY_OF_MONTH, n - 1); val a = c.timeInMillis; c.add(Calendar.DAY_OF_MONTH, 1); return a to c.timeInMillis }
    /** Lo que llevaba el mes [clave] al acabar su día [n]. */
    fun hasta(dias: Map<Long, Double>, clave: String, n: Int, tz: TimeZone): Double { val c = cal(Meses.limites(clave, tz).first, tz); val d0 = Meses.dia(c.timeInMillis, c); return dias.filterKeys { it >= d0 && it < d0 + n }.values.sum() }

    /** «5 h», «1 h 20 min», «30 min». */
    private fun rato(sec: Double): String { val m = (sec / 60).roundToInt(); return if (m >= 170) "${(m / 60.0).roundToInt()} h" else if (m >= 60) "${m / 60} h" + (if (m % 60 >= 1) " ${m % 60} min" else "") else "${max(1, m)} min" }
    /** Lo de un mes al lado del de antes ([mes]): «5 h más que en noviembre». [aMedias]: este va por la mitad, y se compara con esos mismos días. "" si no hay con qué. */
    fun compara(sec: Double, antes: Double, mes: String, aMedias: Boolean): String {
        if (sec < 60 || antes < 60) return ""
        val d = sec - antes; val cola = "que en $mes" + (if (aMedias) " a estas alturas" else "")
        return if (abs(d) < 60 || abs(d) / antes < .07) "Casi lo mismo $cola" else rato(abs(d)) + (if (d > 0) " más " else " menos ") + cola
    }

    // ---------------------------------------------------------------- a qué hora
    /** La primera de las tres horas seguidas que más suenan. */
    fun pico(horas: DoubleArray): Int = (0 until 24).filter { horas[it] > 0 }.maxByOrNull { h -> horas[h] + horas[(h + 1) % 24] + horas[(h + 2) % 24] } ?: 0
    private fun laHora(h: Int): String = (if (h == 1) "la " else "las ") + "$h:00"
    fun cuando(horas: DoubleArray): String { if (horas.none { it > 0 }) return ""; val h = pico(horas); return "Sobre todo entre ${laHora(h)} y ${laHora((h + 3) % 24)}" }
    /** «El viernes es tu día». */
    fun tuDia(dias: DoubleArray): String { val i = dias.indices.maxByOrNull { dias[it] } ?: return ""; return if (dias[i] <= 0) "" else "El ${SEMANA[i]} es tu día" }
    /** «Viernes 5». */
    fun delDia(c: Casilla, clave: String): String { val k = Calendar.getInstance(TimeZone.getTimeZone("UTC")).also { it.clear(); it.set(anio(clave), mes(clave) - 1, c.n) }; return SEMANA[k.get(Calendar.DAY_OF_WEEK) - 1].replaceFirstChar { it.uppercase() } + " ${c.n}" }

    // ---------------------------------------------------------------- tal día como hoy
    /** Un día de otro año (o de hace unos meses): de cuándo a cuándo va, y cómo se dice. */
    class Vuelta(val dia: Long, val a: Long, val b: Long, val dice: String)
    private val ATRAS = listOf(12 to "un año", 24 to "dos años", 36 to "tres años", 48 to "cuatro años", 60 to "cinco años", 6 to "seis meses", 3 to "tres meses", 1 to "un mes")
    /** Lo más lejos que haya con música de verdad (diez minutos): hace un año, dos…, seis meses, tres o uno; si ese día justo no la hubo, uno de los tres de al lado. */
    fun vuelta(ahora: Long, tz: TimeZone, sec: (Long) -> Double): Vuelta? {
        for ((n, dice) in ATRAS) {
            val c = cal(ahora, tz); c.set(Calendar.HOUR_OF_DAY, 12); c.add(Calendar.MONTH, -n); val t = c.timeInMillis; val d = Meses.dia(t, c)
            val cerca = if (sec(d) >= 600) 0 else (-3..3).filter { it != 0 && sec(d + it) >= 600 }.maxByOrNull { sec(d + it) } ?: continue
            c.timeInMillis = t; c.add(Calendar.DAY_OF_MONTH, cerca); c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); val a = c.timeInMillis; c.add(Calendar.DAY_OF_MONTH, 1)
            return Vuelta(d + cerca, a, c.timeInMillis, "Hace $dice" + (if (cerca == 0) " hoy" else ", por estos días"))
        }
        return null
    }
}
