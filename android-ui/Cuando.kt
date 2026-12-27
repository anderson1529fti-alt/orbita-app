package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone

/*
 * 9.0 beta 3 · De qué rato hablas: «lo que escuchaba en verano», «lo de anoche», «hace un año», «los domingos por la mañana»,
 * «lo del coche»… De lo que se le dice (ya sin tildes ni mayúsculas, [Biblio.norm]) saca desde cuándo hasta cuándo y, si hace falta,
 * a qué horas, qué días de la semana o con qué se oía; y devuelve lo demás de la frase. Sin nada de Android: pruebas/memoria.
 */

/** Un rato: de [a] a [b] (sin contar el final). Si solo valen unas horas ([horas]: desde, hasta; puede dar la vuelta a medianoche), unos [dias] (0, domingo) o algo con lo que se oye ([con]), también. */
class Rato(val a: Long, val b: Long, val dice: String, val horas: IntArray? = null, val dias: Set<Int>? = null, val con: String = "") {
    /** Es una costumbre («los domingos», «en el coche»), no un trozo del pasado. */
    val siempre: Boolean get() = a <= 0L
    /** ¿Cae aquí esta escucha? (la madrugada del domingo es todavía la noche del sábado). */
    fun vale(e: Escucha): Boolean = (con.isEmpty() || e.con == con) && cae(e.ts, e.hour, e.dow)
    /** ¿Cae aquí este momento? (sin mirar con qué se oía). */
    fun cae(ts: Long, tz: TimeZone): Boolean { val c = Calendar.getInstance(tz); c.timeInMillis = ts; return cae(ts, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.DAY_OF_WEEK) - 1) }
    private fun cae(ts: Long, hora: Int, dow: Int): Boolean {
        if (ts < a || ts >= b) return false
        val h = horas; var d = dow
        if (h != null) { if (h[0] < h[1]) { if (hora < h[0] || hora >= h[1]) return false } else { if (hora < h[0] && hora >= h[1]) return false; if (hora < h[1]) d = (d + 6) % 7 } }
        return dias == null || d in dias
    }
}

object Cuando {
    class Hallado(val rato: Rato, val resto: String)
    /** Un trozo del calendario. [nombre]: cómo se dice tras «desde»; [dia]: es un solo día (y se le puede decir a qué hora). */
    private class Tramo(val a: Long, val b: Long, val dice: String, val nombre: String = dice, val dia: Boolean = false)
    private class Regla(val re: Regex, val haz: Reloj.(MatchResult) -> Tramo?)

    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val DIAS = listOf("domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado")
    private val DIAS_BIEN = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private val NUM = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce")
    private const val MES = "enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre"
    private const val DIA = "domingo|lunes|martes|miercoles|jueves|viernes|sabado"
    private const val EST = "verano|invierno|otono|primavera"
    private const val N = "\\d{1,3}|una?|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|quince|veinte|un par de|unas?|unos|varias|varios"
    /** «de 2025», «del año pasado», «del 2025». */
    private const val ANO = "(?: (?:de|del|en) (?:(?:el )?ano )?(20\\d\\d|pasado)| (?:de|del) (ano pasado))?"
    private const val DIA_MS = 86_400_000L; private const val HORA = 3_600_000L

    private fun numero(s: String): Int = when (s) { "un", "una", "uno" -> 1; "un par de" -> 2; "quince" -> 15; "veinte" -> 20; "unos", "unas", "varios", "varias" -> 3; else -> NUM.indexOf(s).takeIf { it >= 0 } ?: s.toIntOrNull() ?: 1 }
    private val DIAS_DEL_MES = NUM.drop(1) + listOf("trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve", "treinta", "treinta y uno")
    private val CUANTOS = intArrayOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    /** El día del año de una fecha dicha («3 de octubre de 1990», «15/3»): el mes y el día; null, si no lo es. */
    fun diaMes(fecha: String): Pair<Int, Int>? {
        val s = fecha.trim().lowercase().map { c -> "áéíóú".indexOf(c).let { if (it < 0) c else "aeiou"[it] } }.joinToString("")
        val r = Regex("^(?:el )?(?:dia )?(\\d{1,2}|[a-z ]+?) (?:de |del )?($MES)(?:,? (?:de|del) .*)?$").find(s); val n = Regex("^(?:el )?(\\d{1,2})[/. -](\\d{1,2})(?:[/. -]\\d{2,4})?$").find(s)
        val x = r?.groupValues?.get(1) ?: n?.groupValues?.get(1) ?: return null; val d = x.toIntOrNull() ?: if (x == "primero") 1 else DIAS_DEL_MES.indexOf(x) + 1
        val m = if (r != null) MESES.indexOf(r.groupValues[2].replace("setiembre", "septiembre")) + 1 else n!!.groupValues[2].toInt()
        return if (m in 1..12 && d in 1..CUANTOS[m - 1]) m to d else null
    }
    private fun dicho(n: Int, fem: Boolean = false): String = if (n == 1) (if (fem) "una" else "un") else NUM.getOrNull(n) ?: n.toString()

    /** El calendario de donde vives, y ahora. */
    private class Reloj(val ya: Long, val tz: TimeZone, val sur: Boolean, val cumple: Pair<Int, Int>?, val primera: Long) {
        val c: Calendar = Calendar.getInstance(tz).also { it.timeInMillis = ya }
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH) + 1; val h = c.get(Calendar.HOUR_OF_DAY); val dow = c.get(Calendar.DAY_OF_WEEK) - 1
        /** Hasta ahora mismo (contando lo de ahora). */
        val fin = ya + 1
        fun fecha(y: Int, m: Int, d: Int, h: Int = 0): Long { c.clear(); c.set(y, m - 1, d, h, 0, 0); return c.timeInMillis }
        fun mas(t: Long, dias: Int, hora: Int = 0): Long { c.timeInMillis = t; c.set(Calendar.HOUR_OF_DAY, hora); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); c.add(Calendar.DAY_OF_MONTH, dias); return c.timeInMillis }
        fun hoy(dias: Int = 0, hora: Int = 0): Long = mas(ya, dias, hora)
        fun hace(campo: Int, n: Int): Long { c.timeInMillis = ya; c.add(campo, -n); return mas(c.timeInMillis, 0) }
        /** Alrededor de un día: [w] días antes y después. */
        fun cerca(t: Long, w: Int): Pair<Long, Long> = mas(t, -w) to mas(t, w + 1)
        fun ano(m: MatchResult, i: Int): Int? { val x = m.groupValues[i]; val z = m.groupValues[i + 1]; return if (x == "pasado" || z.isNotEmpty()) y - 1 else x.toIntOrNull() }
        /** El último que ya ha empezado (por años); [pronto]: si lleva menos de esos días, el de antes. */
        fun ultimo(pronto: Int = 0, de: (Int) -> Pair<Long, Long>): Pair<Long, Long> { for (k in y + 1 downTo y - 2) { val r = de(k); if (r.first + pronto * DIA_MS <= ya) return r }; return de(y - 1) }
        fun acabado(de: (Int) -> Pair<Long, Long>): Pair<Long, Long> { for (k in y + 1 downTo y - 2) { val r = de(k); if (r.second <= ya) return r }; return de(y - 1) }
        fun mes(y: Int, m: Int): Pair<Long, Long> = fecha(y, m, 1) to (if (m == 12) fecha(y + 1, 1, 1) else fecha(y, m + 1, 1))
        /** La estación que empieza en el año [y] (al sur del mundo, medio año después). */
        fun estacion(cual: String, y: Int): Pair<Long, Long> {
            val k = when (cual) { "primavera" -> 0; "verano" -> 1; "otono" -> 2; else -> 3 }.let { if (sur) (it + 2) % 4 else it }
            return when (k) { 0 -> fecha(y, 3, 20) to fecha(y, 6, 21); 1 -> fecha(y, 6, 21) to fecha(y, 9, 23); 2 -> fecha(y, 9, 23) to fecha(y, 12, 21); else -> fecha(y, 12, 21) to fecha(y + 1, 3, 20) }
        }
        /** El Domingo de Pascua de un año (la cuenta de Butcher). */
        fun pascua(y: Int): Long {
            val a = y % 19; val b = y / 100; val c = y % 100; val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7; val k = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114
            return fecha(y, k / 31, k % 31 + 1)
        }
        fun hasta(t: Long) = minOf(t, fin)
    }

    private fun bien(est: String) = if (est == "otono") "otoño" else est
    private fun el(est: String) = if (est == "primavera") "la" else "el"
    private fun pasado(est: String) = if (est == "primavera") "pasada" else "pasado"

    private val REGLAS: List<Regla> = listOf(
        // ---- un día del calendario
        Regla(Regex("(?:el )?(\\d{1,2}|primero|uno) de ($MES)$ANO")) { r ->
            val d = r.groupValues[1].toIntOrNull() ?: 1; val me = mesDe(r.groupValues[2]); val an = ano(r, 3); if (d !in 1..31) return@Regla null
            var a = fecha(an ?: y, me, d); var yy = an ?: y; if (an == null && a > ya) { yy = y - 1; a = fecha(yy, me, d) }
            val s = "el $d de ${MESES[me - 1]}" + (if (yy != y) " de $yy" else ""); Tramo(a, mas(a, 1), s, s, true)
        },
        // ---- a principios, a mediados, a finales
        Regla(Regex("(?:a |de |desde )?(principios?|primeros|comienzos|inicios|mediados|finales|fines|final) (?:de |del )(?:este )?(mes|ano|$MES|$EST)$ANO")) { r ->
            val k = when (r.groupValues[1]) { "mediados" -> 1; "finales", "fines", "final" -> 2; else -> 0 }; val q = r.groupValues[2]; val an = ano(r, 3)
            fun parte(p: Pair<Long, Long>, dias: Boolean): Pair<Long, Long> = if (dias) (if (k == 0) p.first to mas(p.first, 10) else if (k == 1) mas(p.first, 10) to mas(p.first, 20) else mas(p.first, 20) to p.second)
                else { val n = Math.round((p.second - p.first) / 3.0 / DIA_MS).toInt(); (if (k == 0) p.first else mas(p.first, n * k)) to (if (k == 2) p.second else mas(p.first, n * (k + 1))) }
            fun ult(f: (Int) -> Pair<Long, Long>): Pair<Long, Long> = if (an != null) f(an) else ultimo(0, f)
            val p = when { q == "mes" -> { val x = parte(mes(y, m), true); if (x.first <= ya) x else parte(if (m == 1) mes(y - 1, 12) else mes(y, m - 1), true) }
                q == "ano" -> ult { parte(fecha(it, 1, 1) to fecha(it + 1, 1, 1), false) }; q in listOf("verano", "invierno", "otono", "primavera") -> ult { parte(estacion(q, it), false) }; else -> { val me = mesDe(q); ult { parte(mes(it, me), true) } } }
            val s = "a " + (when (k) { 0 -> "principios"; 1 -> "mediados"; else -> "finales" }) + " de " + (if (q == "ano") "año" else if (q == "setiembre") "septiembre" else bien(q)) + (if (an != null) " de $an" else "")
            Tramo(p.first, hasta(p.second), s, s.removePrefix("a "))
        },
        // ---- estaciones
        Regla(Regex("(este |esta |(?:(?:el|la|del|de la|al|a la) )?pasad[oa] |el |la |del |de la |en |de |durante |desde )(?:el |la )?($EST)( pasad[oa]| anterior)?$ANO")) { r ->
            val q = r.groupValues[2]; val an = ano(r, 4); val pre = r.groupValues[1]; val f = { k: Int -> estacion(q, k) }
            if (an != null) { val p = f(an); return@Regla if (p.first > ya) null else Tramo(p.first, hasta(p.second), "en ${el(q)} ${bien(q)} de $an", "${el(q)} ${bien(q)} de $an") }
            if (pre.contains("pasad") || r.groupValues[3].isNotEmpty()) { val p = acabado(f); val s = "${el(q)} ${bien(q)} ${pasado(q)}"; return@Regla Tramo(p.first, p.second, s) }
            val este = pre.startsWith("est"); val tal = ultimo(0, f); val p = if (este || pre.startsWith("desde") || lleva(tal) >= 21) tal else acabado(f)
            val s = if (este) "${if (q == "primavera") "esta" else "este"} ${bien(q)}" else if (p.first != tal.first) "${el(q)} ${bien(q)} ${pasado(q)}" else "en ${bien(q)}"
            Tramo(p.first, hasta(p.second), s, if (p.first != tal.first || este) s else "${el(q)} ${bien(q)}")
        },
        // ---- fiestas
        Regla(Regex("(estas? |las? pasadas? |las? |en |de |por |durante |desde )(?:las? )?(?:navidad(?:es)?|fiestas de navidad)( pasadas?)?$ANO")) { r ->
            val an = ano(r, 3); val f = { k: Int -> fecha(k, 12, 20) to fecha(k + 1, 1, 8) }; val pre = r.groupValues[1]
            if (an != null) { val p = f(an); return@Regla if (p.first > ya) null else Tramo(p.first, hasta(p.second), "en la Navidad de $an", "la Navidad de $an") }
            if (pre.contains("pasada") || r.groupValues[2].isNotEmpty()) { val p = acabado(f); return@Regla Tramo(p.first, p.second, "las Navidades pasadas") }
            val tal = ultimo(0, f); if (pre.startsWith("esta")) return@Regla Tramo(tal.first, hasta(tal.second), "estas Navidades")
            if (lleva(tal) >= 5) Tramo(tal.first, hasta(tal.second), "en Navidad", "Navidad") else { val p = acabado(f); Tramo(p.first, p.second, "las Navidades pasadas") }
        },
        Regla(Regex("(?:en |de |la |el |del |por |desde )(?:la |el )?(nochevieja|noche vieja|fin de ano|nochebuena|noche buena|ano nuevo|dia de reyes|noche de reyes|san valentin|dia de los enamorados|halloween|noche de san juan|semana santa|carnaval(?:es)?)( pasad[oa])?$ANO")) { r ->
            val q = r.groupValues[1]; val an = ano(r, 3)
            val (s, f) = when {
                q.contains("vieja") || q == "fin de ano" -> "Nochevieja" to { k: Int -> fecha(k, 12, 31, 18) to fecha(k + 1, 1, 1, 12) }
                q.contains("buena") -> "Nochebuena" to { k: Int -> fecha(k, 12, 24, 18) to fecha(k, 12, 25, 6) }
                q == "ano nuevo" -> "Año Nuevo" to { k: Int -> fecha(k, 1, 1) to fecha(k, 1, 2) }
                q.contains("reyes") -> "Reyes" to { k: Int -> fecha(k, 1, 5, 17) to fecha(k, 1, 7) }
                q == "halloween" -> "Halloween" to { k: Int -> fecha(k, 10, 31, 18) to fecha(k, 11, 1, 6) }
                q.contains("san juan") -> "la noche de San Juan" to { k: Int -> fecha(k, 6, 23, 18) to fecha(k, 6, 24, 6) }
                q == "semana santa" -> "Semana Santa" to { k: Int -> pascua(k).let { mas(it, -7) to mas(it, 2) } }
                q.startsWith("carnaval") -> "Carnaval" to { k: Int -> pascua(k).let { mas(it, -51) to mas(it, -46, 6) } }
                else -> "San Valentín" to { k: Int -> fecha(k, 2, 14) to fecha(k, 2, 15, 6) }
            }
            val p = if (an != null) f(an) else ultimo(0, f); if (p.first > ya) return@Regla null
            val nom = s + (if (an != null) " de $an" else ""); Tramo(p.first, hasta(p.second), "en $nom", nom)
        },
        Regla(Regex("(?:en |el dia de |de |por |el )?(?:el )?(?:mi|tu) (?:ultimo )?cumple(?:anos)?( pasado)?")) { _ ->
            val (me, d) = cumple ?: return@Regla null; val p = ultimo { fecha(it, me, d) to mas(fecha(it, me, d), 1, 6) }; Tramo(p.first, hasta(p.second), "en tu cumpleaños", "tu cumpleaños")
        },
        // ---- meses
        Regla(Regex("(este |(?:(?:el|del) )?pasado |en |de |del |durante |desde |por )(?:el mes de )?($MES)( pasado)?$ANO")) { r ->
            val me = mesDe(r.groupValues[2]); val an = ano(r, 4); val f = { k: Int -> mes(k, me) }; val nom = MESES[me - 1]; val pre = r.groupValues[1]
            if (an != null) { val p = f(an); return@Regla if (p.first > ya) null else Tramo(p.first, hasta(p.second), "en $nom de $an", "$nom de $an") }
            val tal = ultimo(0, f); val p = if (pre.contains("pasado") || r.groupValues[3].isNotEmpty() || !pre.startsWith("este") && !pre.startsWith("desde") && lleva(tal) < 7) acabado(f) else tal
            c.timeInMillis = p.first; val yy = c.get(Calendar.YEAR); val n2 = nom + (if (me == m && yy != y) " de $yy" else ""); Tramo(p.first, hasta(p.second), "en $n2", n2)
        },
        // ---- los últimos…
        Regla(Regex("(?:en |de |durante )?(?:el|la|los|las) (?:(ultim[oa]s?) (?:($N) )?(dias?|semanas?|mes(?:es)?|anos?)|($N) (ultim[oa]s) (dias?|semanas?|mes(?:es)?|anos?))")) { r ->
            val u = r.groupValues[3].ifEmpty { r.groupValues[6] }; val s = r.groupValues[2].ifEmpty { r.groupValues[4] }; val n = if (s.isEmpty()) (if (u.endsWith("s") && u != "mes") 3 else 1) else numero(s)
            val fem = u.startsWith("semana"); val dias = when { u.startsWith("dia") -> n * 1.0; fem -> n * 7.0; u.startsWith("mes") -> if (n == 1) 30.0 else Math.floor(n * 30.44); else -> n * 365.0 }
            val como = when { u.startsWith("dia") -> if (n == 1) "día" else "días"; fem -> if (n == 1) "semana" else "semanas"; u.startsWith("mes") -> if (n == 1) "mes" else "meses"; else -> if (n == 1) "año" else "años" }
            Tramo(ya - Math.round(dias * DIA_MS), fin, if (n == 1) "${if (fem) "la última" else "el último"} $como" else "${if (fem) "las últimas" else "los últimos"} ${dicho(n)} $como")
        },
        // ---- hace…
        Regla(Regex("hace (?:como |unos |casi |mas de |mas o menos |alrededor de )?($N|medio) (horas?|dias?|semanas?|mes(?:es)?|anos?)")) { r ->
            val u = r.groupValues[2]; if (r.groupValues[1] == "medio") { val p = cerca(hace(Calendar.MONTH, 6), 10); return@Regla Tramo(p.first, hasta(p.second), "hace medio año") }
            val n = numero(r.groupValues[1])
            when {
                u.startsWith("hora") -> Tramo(ya - n * HORA - HORA / 2, hasta(ya - n * HORA + HORA / 2), "hace ${dicho(n, true)} ${if (n == 1) "hora" else "horas"}")
                u.startsWith("dia") -> Tramo(hoy(-n), hoy(1 - n), "hace ${dicho(n)} ${if (n == 1) "día" else "días"}", dia = true)
                u.startsWith("semana") -> { val l = hoy(-((dow + 6) % 7) - 7 * n); Tramo(l, mas(l, 7), "hace ${dicho(n, true)} ${if (n == 1) "semana" else "semanas"}") }
                u.startsWith("mes") -> { val p = cerca(hace(Calendar.MONTH, n), if (n >= 6) 10 else 7); Tramo(p.first, hasta(p.second), "hace ${dicho(n)} ${if (n == 1) "mes" else "meses"}") }
                else -> { val p = cerca(hace(Calendar.YEAR, n), if (n == 1) 10 else 30); Tramo(p.first, hasta(p.second), "hace ${dicho(n)} ${if (n == 1) "año" else "años"}") }
            }
        },
        Regla(Regex("hace (?:un )?(ratito|rato|momento)")) { _ -> Tramo(ya - 4 * HORA, fin, "hace un rato") },
        Regla(Regex("hace (?:ya )?(?:mucho|bastante|tiempo|un tiempo)(?: tiempo)?")) { _ -> Tramo(0, ya - 180 * DIA_MS, "hace tiempo") },
        // ---- semanas y fines de semana
        Regla(Regex("(?:la |esta )?(?:semana (pasada|anterior|que viene)|(pasada) semana|(?<=esta )(semana))")) { r ->
            if (r.groupValues[1] == "que viene") return@Regla null; val l = hoy(-((dow + 6) % 7))
            if (r.groupValues[3].isNotEmpty()) Tramo(l, fin, "esta semana") else Tramo(mas(l, -7), l, "la semana pasada")
        },
        Regla(Regex("(este |el pasado |el |del |al |de este |desde el )(?:ultimo )?(?:fin de semana|finde)( pasado| anterior)?")) { r ->
            val dentro = dow == 6 || dow == 0 || dow == 5 && h >= 18; val este = r.groupValues[1].contains("este"); val v = hoy(-((dow + 2) % 7), 18)   // (el viernes de esta semana o el que acaba de pasar)
            val a = if (dentro && !este) mas(v, -7, 18) else v
            Tramo(a, hasta(mas(a, 3, 4)), if (este) "este fin de semana" else if (dentro) "el fin de semana pasado" else "el fin de semana")
        },
        // ---- este mes, el año pasado…
        Regla(Regex("(?:(este|el|del|de este) )?(?:mes|(pasado) mes)( pasado| anterior)?")) { r ->
            val antes = r.groupValues[2].isNotEmpty() || r.groupValues[3].isNotEmpty(); if (!antes && !r.groupValues[1].endsWith("este")) return@Regla null
            if (antes) { val p = if (m == 1) mes(y - 1, 12) else mes(y, m - 1); Tramo(p.first, p.second, "el mes pasado") } else Tramo(mes(y, m).first, fin, "este mes")
        },
        Regla(Regex("(?:(este|el|del|de este) )?(?:ano|(pasado) ano)( pasado| anterior)?(?! (?:20|nuevo))")) { r ->
            val antes = r.groupValues[2].isNotEmpty() || r.groupValues[3].isNotEmpty(); if (!antes && !r.groupValues[1].endsWith("este")) return@Regla null
            if (antes) Tramo(fecha(y - 1, 1, 1), fecha(y, 1, 1), "el año pasado") else Tramo(fecha(y, 1, 1), fin, "este año")
        },
        Regla(Regex("(?:en|de|del|durante|desde)(?: el)?(?: ano)? (20[12]\\d)")) { r -> val k = r.groupValues[1].toInt(); if (k < 2015 || k > y) null else Tramo(fecha(k, 1, 1), hasta(fecha(k + 1, 1, 1)), "en $k", "$k") },
        // ---- ayer, hoy, anoche
        Regla(Regex("antes de anoche|ante ?anoche|ante ?noche")) { _ -> val d = if (h < 6) -3 else -2; Tramo(hoy(d, 20), hoy(d + 1, 6), "anteanoche") },
        Regla(Regex("antes de ayer|ante ?ayer|antier")) { _ -> Tramo(hoy(-2), hoy(-1), "anteayer", dia = true) },
        Regla(Regex("anoche|(?:la noche de ayer)|(?:la noche pasada)")) { _ -> val d = if (h < 6) -2 else -1; Tramo(hoy(d, 20), hoy(d + 1, 6), "anoche") },
        Regla(Regex("ayer")) { _ -> Tramo(hoy(-1), hoy(0), "ayer", dia = true) },
        Regla(Regex("esta (noche|manana|tarde|madrugada)")) { r ->
            when (r.groupValues[1]) { "noche" -> Tramo(hoy(if (h < 6) -1 else 0, 20), fin, "esta noche"); "manana" -> Tramo(hoy(0, 6), hasta(hoy(0, 12)), "esta mañana"); "tarde" -> Tramo(hoy(0, 15), hasta(hoy(0, 20)), "esta tarde"); else -> Tramo(hoy(0), hasta(hoy(0, 6)), "esta madrugada") }
                .takeIf { it.a <= ya }
        },
        Regla(Regex("hoy")) { _ -> Tramo(hoy(0), fin, "hoy", dia = true) },
        Regla(Regex("(?:el |del |el pasado |desde el |este )($DIA)(?: pasado| anterior)?(?! santo| de (?:pascua|ramos|carnaval))")) { r ->
            val d = DIAS.indexOf(r.groupValues[1]); val n = ((dow - d + 7) % 7).let { if (it == 0) 7 else it }; Tramo(hoy(-n), hoy(1 - n), "el ${DIAS_BIEN[d]}", dia = true)
        },
        // ---- más o menos
        Regla(Regex("(?:el|del) otro dia")) { _ -> Tramo(ya - 10 * DIA_MS, ya - DIA_MS, "el otro día") },
        Regla(Regex("ultimamente")) { _ -> Tramo(ya - 14 * DIA_MS, fin, "últimamente") },
        Regla(Regex("est[oa]s (?:ultim[oa]s )?(dias|semanas|meses)")) { r ->
            when (r.groupValues[1]) { "dias" -> Tramo(ya - 7 * DIA_MS, fin, "estos días"); "semanas" -> Tramo(ya - 21 * DIA_MS, fin, "estas semanas"); else -> Tramo(ya - 91 * DIA_MS, fin, "estos meses") }
        },
        Regla(Regex("(?:al|el|del) principio(?! de)|(?:en |de )?(?:mis|los) primeros (?:dias|meses)|cuando (?:empece|te instale|instale orbita|te conoci|empezamos)(?: contigo| con orbita| a usar(?:te| orbita))?")) { _ -> if (primera <= 0) null else Tramo(mas(primera, 0), hasta(mas(primera, 30)), "al principio", "el principio") },
        Regla(Regex("antes(?= $)")) { _ -> Tramo(0, ya - 180 * DIA_MS, "antes") }
    )
    private fun mesDe(s: String): Int = if (s == "setiembre") 9 else MESES.indexOf(s) + 1
    /** Cuántos días lleva empezado. */
    private fun Reloj.lleva(p: Pair<Long, Long>): Long = (ya - p.first) / DIA_MS

    // ---- a qué horas, qué días, con qué
    private class Parte(val re: Regex, val de: Int, val a: Int, val dice: String)
    private val PARTES = listOf(
        Parte(Regex("(?:por|de|en|a|durante) las? mananas?|(?:cada|todas las) mananas?"), 6, 12, "por la mañana"),
        Parte(Regex("(?:al|a|del|de) mediodia"), 12, 15, "al mediodía"),
        Parte(Regex("(?:por|de|en|a|durante) las? tardes?|(?:cada|todas las) tardes?"), 15, 20, "por la tarde"),
        Parte(Regex("(?:por|de|en|a|durante) las? noches?|(?:cada|todas las) noches?"), 20, 6, "por la noche"),
        Parte(Regex("(?:de|por la|a la|en la|durante la) madrugadas?"), 0, 6, "de madrugada"),
        Parte(Regex("antes de (?:dormir|acostarme|irme a (?:dormir|la cama))"), 22, 3, "antes de dormir"),
        Parte(Regex("(?:al|nada mas) (?:despertar|levantar|despertarme|levantarme)|cuando me (?:levanto|despierto)"), 6, 10, "al despertarte"))
    private val ESTA_HORA = Regex("(?:a|por) estas? horas?")
    private val HABITO: List<Triple<Regex, Set<Int>, String>> = listOf(
        Triple(Regex("(?:los|cada|todos los|en los|de los) (?:fin(?:es)? de semana|findes?)"), setOf(6, 0), "los fines de semana"),
        Triple(Regex("entre semana|(?:los )?dias de diario|de lunes a viernes|los dias laborables"), setOf(1, 2, 3, 4, 5), "entre semana")) +
        DIAS.mapIndexed { i, d -> Triple(Regex("(?:(?:los|todos los|de los) ${if (d.endsWith("s")) d else d + "s"}|cada $d)"), setOf(i), "los " + DIAS_BIEN[i] + (if (d.endsWith("s")) "" else "s")) }
    private val COSAS: List<Triple<Regex, String, String>> = listOf(
        Triple(Regex("(?:en|con|por|de|del|desde) (?:el |la )?(?:altavoz (?:del|de mi) (?:movil|telefono)|movil|telefono)"), Con.MOVIL, "en el móvil"),
        Triple(Regex("(?:en|con|de|del|por|desde) (?:el |la |mi )?(?:coche|carro|auto|furgo|furgoneta|camion)|conduciendo|al volante|cuando (?:conduzco|conducia|voy en coche)"), Con.COCHE, "en el coche"),
        Triple(Regex("(?:en|con|de|por) (?:los |mis |unos )?(?:auriculares|cascos|audifonos|airpods|buds)"), Con.AURICULARES, "con los auriculares"),
        Triple(Regex("(?:en|con|de|del|por) (?:el |los |la |mi )?(?:altavoz|altavoces|bafle|bafles|parlante|parlantes|bocina|equipo de musica|tele|television|barra de sonido)"), Con.ALTAVOZ, "en el altavoz"))
    /** Lo que queda colgando delante de lo que se quita: «lo de» → «lo». */
    private val CUELGA = Regex("(?:^|(?<= ))(?:(desde) (?:el |la |los |las )?|(?:de|del|en|durante|por|a|para|al) (?:el |la |los |las )?)$")

    /**
     * El rato del que habla [q] (sin tildes ni mayúsculas), o null si no habla de ninguno. [sur]: vives en el sur del mundo; [cumple]: tu
     * cumpleaños (mes, día); [primera]: tu primera escucha.
     */
    fun busca(q: String, ahora: Long = System.currentTimeMillis(), tz: TimeZone = TimeZone.getDefault(), sur: Boolean = false, cumple: Pair<Int, Int>? = null, primera: Long = 0): Hallado? {
        val rj = Reloj(ahora, tz, sur, cumple, primera); var resto = " $q "; var t: Tramo? = null; var desde = false
        fun quita(r: IntRange) {
            var a = r.first; val antes = resto.substring(0, a); val m = CUELGA.find(antes); if (m != null) { a = m.range.first; if (m.groupValues[1].isNotEmpty()) desde = true }
            resto = resto.substring(0, a) + " " + resto.substring(r.last + 1)
        }
        /** Dónde está, como palabras enteras. */
        fun Regex.en(s: String): MatchResult? { var m = find(s); while (m != null) { if (s[m.range.first - 1] == ' ' && s[m.range.last + 1] == ' ') return m; m = find(s, m.range.first + 1) }; return null }
        for (r in REGLAS) {
            val m = r.re.en(resto) ?: continue; val x = r.haz(rj, m) ?: continue
            t = x; if (m.value.startsWith("desde ")) desde = true; quita(m.range); break
        }
        var horas: IntArray? = null; var dias: Set<Int>? = null; var con = ""; val mas = ArrayList<String>()
        for ((re, d, s) in HABITO) { val m = re.en(resto) ?: continue; dias = d; mas.add(s); quita(m.range); break }
        for (p in PARTES) {
            val m = p.re.en(resto) ?: continue; val x = t; quita(m.range)
            // (de un solo día, sus horas; la noche acaba a las seis de la mañana siguiente)
            if (x != null && x.dia) t = Tramo(rj.mas(x.a, 0, p.de), rj.hasta(rj.mas(x.a, if (p.a <= p.de) 1 else 0, p.a)), x.dice + " " + p.dice) else { horas = intArrayOf(p.de, p.a); mas.add(p.dice) }
            break
        }
        if (horas == null) ESTA_HORA.en(resto)?.let { m -> horas = intArrayOf((rj.h + 23) % 24, (rj.h + 2) % 24); mas.add("a esta hora"); quita(m.range) }
        for ((re, c, s) in COSAS) { val m = re.en(resto) ?: continue; con = c; mas.add(s); quita(m.range); break }
        val x = t; if (x == null && mas.isEmpty()) return null
        val r = resto.replace(Regex(" +"), " ").trim()
        if (x == null) return Hallado(Rato(0, rj.fin, mas.joinToString(" "), horas, dias, con), r)
        val a = x.a; val b = if (desde) rj.fin else x.b; val dice = if (desde) "desde " + x.nombre else x.dice
        return Hallado(Rato(a, b, (listOf(dice) + mas).joinToString(" "), horas, dias, con), r)
    }
}
