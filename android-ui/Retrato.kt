package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * 9.0 beta 3 · «Lo que sé de ti», en pocas palabras: lo que dice Nova al abrir esa pantalla y lo que se lee en cada renglón antes de
 * abrirlo. Sin nada de Android: pruebas/memoria.
 */
object Retrato {
    /** Un número como se escribe aquí: «3412», «60.123». */
    fun miles(n: Int): String = n.toString().let { s -> if (s.length < 5) s else s.reversed().chunked(3).joinToString(".").reversed() }

    /** Cuánto tiempo son [dias] días: «13 días», «7 meses», «un año y medio». */
    fun juntos(dias: Int): String {
        if (dias < 14) return "$dias días"; if (dias < 60) return "${(dias / 7.0).roundToInt()} semanas"; if (dias < 345) return "${(dias / 30.44).roundToInt()} meses"
        val m = max(2, (dias / 365.25 * 2).roundToInt()); return (if (m < 4) "un año" else "${m / 2} años") + (if (m % 2 == 1) " y medio" else "")
    }
    /** Lo que dice Nova: [dias] desde la primera canción, [canciones] que habéis escuchado y [cosas] que le has contado. [apunta]: si va apuntando lo que escuchas. */
    fun saluda(dias: Int, canciones: Int, cosas: Int, apunta: Boolean = true): String {
        val hay = canciones > 0; val dichas = if (cosas == 1) "una cosa" else "${miles(cosas)} cosas"
        if (!apunta) return "Ahora no apunto lo que escuchas. " + (if (hay || cosas > 0) "Lo que ya sabía de ti sigue aquí." else "Lo que me cuentes, sí.")
        if (!hay) return if (cosas == 0) "Acabamos de conocernos. Pon música y cuéntame cosas: me iré acordando de todo." else "Me has contado $dichas. Pon música: también me acuerdo de lo que escuchas."
        val oidas = if (canciones == 1) "una canción" else "${miles(canciones)} canciones"
        return (if (dias < 2) "Nos estamos conociendo: ya hemos escuchado $oidas" else "Llevamos ${juntos(dias)} juntos: hemos escuchado $oidas") + (if (cosas == 0) ". Cuéntame algo de ti y me acordaré." else " y me has contado $dichas.")
    }

    /** Con qué escuchas, de más a menos, en tanto por ciento: suman 100, y lo poco que sea también se ve. */
    fun reparte(veces: Map<String, Int>): List<Pair<String, Int>> {
        val l = veces.filter { it.value > 0 }.entries.sortedByDescending { it.value }; val n = l.sumOf { it.value }; if (n == 0) return emptyList()
        val v = IntArray(l.size) { max(1, (l[it].value * 100L / n).toInt()) }
        // (lo que falta para cien, a los que más se quedan a medias; lo que sobra por los que no llegan a uno, del primero)
        val medias = l.indices.sortedByDescending { l[it].value * 100L % n }; var falta = 100 - v.sum(); var i = 0
        while (falta > 0) { v[medias[i++ % l.size]]++; falta-- }; v[0] += falta
        return l.indices.map { l[it].key to v[it] }.sortedByDescending { it.second }
    }
    /** Con lo que más: «Casi siempre con auriculares», «En el coche y con auriculares» si van a la par. */
    fun conQue(r: List<Pair<String, Int>>): String {
        if (r.isEmpty()) return ""; val a = r[0]; val b = r.getOrNull(1); val x = Aparatos.enEl(a.first)
        return if (a.second >= 90) "Casi siempre $x" else if (b != null && b.second * 10 >= a.second * 8) cap("$x y ${Aparatos.enEl(b.first)}") else "Sobre todo $x"
    }
    /** Lo que habéis hecho: «3 karaokes, 2 remixes y una mezcla de DJ». */
    fun obras(l: List<Obra>): String { val m = l.groupingBy { it.que }.eachCount(); return cap(Recordar.junta(Obra.TODAS.mapNotNull { k -> m[k]?.let { Obra.cuantas(k, it) } })) }
    /** Lo que más te gusta: [artistas], de más a menos, y [cuando] sueles escuchar. */
    fun gustos(artistas: List<String>, cuando: String): String = if (artistas.isEmpty()) "" else "Sobre todo ${Recordar.junta(artistas.take(2))}" + (if (cuando.isEmpty()) "" else ", $cuando")
    /** Lo que más le pides (o lo último, si aún no se repite nada). */
    fun pide(a: Apuntes): String = a.masVeces(1).firstOrNull()?.let { "Lo que más, «${it.t}» (${it.n} veces)" } ?: a.ultimas(1).firstOrNull()?.let { "Lo último, «${it.t}»" } ?: ""

    /** De algo que le has contado: cuándo es, si tiene fecha, o cuándo se lo contaste. */
    fun cuando(f: Map<String, Any?>, ahora: Long, tz: TimeZone): String {
        val d = Json.l(f["dia"]); val ts = Json.l(f["ts"]); if (d != 0L) return (if (d >= Citas.medianoche(ahora, tz)) "Es " else "Fue ") + Contado.fecha(d, ahora, tz)
        if (ts == 0L) return ""; val h = Recordar.hace(ts, ahora, tz); return if (h == "hoy") "Me lo has contado hoy" else "Me lo contaste $h"
    }
    /** Un día de charla («2026-12-19»): «Hoy», «Ayer», «Sábado», «16 de diciembre». */
    fun dia(clave: String, ahora: Long, tz: TimeZone): String {
        val (y, m, d) = clave.split("-").map { it.toIntOrNull() ?: return clave }.takeIf { it.size == 3 } ?: return clave
        val c = Calendar.getInstance(tz); c.clear(); c.set(y, m - 1, d); val hace = Math.round((Citas.medianoche(ahora, tz) - c.timeInMillis) / 864e5).toInt()
        return cap(if (hace in 2..6) Contado.semana(c.timeInMillis, tz) else Contado.fecha(c.timeInMillis, ahora, tz).removePrefix("el "))
    }
    /** En qué orden se enseña lo que le has contado: primero lo que está por llegar, lo más cercano antes; después, de lo último a lo primero. */
    fun ordena(l: List<Map<String, Any?>>, ahora: Long, tz: TimeZone): List<Map<String, Any?>> {
        val hoy = Citas.medianoche(ahora, tz); val (llega, resto) = l.partition { Json.l(it["dia"]) >= hoy }
        return llega.sortedBy { Json.l(it["dia"]) } + resto.sortedByDescending { max(Json.l(it["ts"]), Json.l(it["dia"])) }
    }
    /** «¿Qué sabes de mí?»: lo que le has contado, de corrido. Lo que ella ha entendido, dicho a ti; lo demás, con tus palabras, y cuándo es si tiene fecha. */
    fun contado(l: List<Map<String, Any?>>, ahora: Long, tz: TimeZone): String {
        if (l.isEmpty()) return ""; val v = ordena(l, ahora, tz).take(3).map { f ->
            val t = Json.s(f["t"]); if (Json.s(f["k"]) != "dato") "que " + t.replaceFirstChar { it.lowercase() } else "«$t»" + (if (Json.l(f["dia"]) == 0L) "" else " (${cuando(f, ahora, tz).replaceFirstChar { it.lowercase() }})")
        }
        return "Me has contado " + (if (l.size > 3) "${miles(l.size)} cosas, entre ellas " else if (l.size > 1) "${l.size} cosas: " else if (v[0].startsWith("que ")) "" else "una cosa: ") + Recordar.junta(v) + "."
    }
    /** Lo que se propone pedir, [n] como mucho: lo que ella acaba de preguntar ([duda]), lo que sueles pedir a esta hora, una cosa de las que recuerda y, hasta llenar, las [fijas]. */
    fun ideas(n: Int, duda: List<String>, costumbre: List<String>, recuerda: List<String>, fijas: List<String>, clave: (String) -> String): List<String> {
        val out = ArrayList<String>(); val ya = HashSet<String>()
        fun mete(s: String) { val t = cap(s.trim().trimEnd('.')); if (out.size < n && t.isNotEmpty() && t.length <= 44 && ya.add(clave(t))) out.add(t) }
        duda.forEach { mete(it) }; costumbre.forEach { mete(it) }; recuerda.take(1).forEach { mete(it) }; fijas.forEach { mete(it) }
        return out
    }
    private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
}
