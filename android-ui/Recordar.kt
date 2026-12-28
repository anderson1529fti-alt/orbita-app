package __PACKAGE__

import java.util.Calendar
import java.util.Random
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * 9.0 beta 3 · Lo que Nova contesta cuando le preguntas a su memoria («¿qué escuchaba en verano?», «¿cuántas veces he puesto esta?»,
 * «¿qué te pedí ayer?») o le pides que ponga algo de ella («pon lo del coche», «lo de siempre»): lo que dice y lo que hay que poner,
 * ofrecer u olvidar. La frase ya viene entendida ([Pregunta]). Sin nada de Android: lo que hace falta saber lo da [Fuente] (pruebas/memoria).
 */
object Recordar {
    /** Una canción (o, sin [id], un artista). */
    class Cual(val id: String, val titulo: String, val artista: String, val dur: Double = 0.0)
    /** Por dónde suena ahora: el nombre del aparato, lo que es ([Con]; "" si no se sabe) y si es por Bluetooth. */
    class Salida(val nombre: String, val clase: String, val bt: Boolean)
    interface Fuente {
        val ahora: Long; val tz: TimeZone; val azar: Random; val h: Historial
        val pide: Apuntes; val busca: Apuntes
        /** Sin tildes ni mayúsculas; y la clave de un artista. */
        fun norma(s: String): String
        fun artista(s: String): String
        /** ¿Está en el móvil y se puede poner? */
        fun hay(id: String): Boolean
        fun suena(): Cual?
        fun titulo(id: String): Cual?
        /** Una canción del móvil por su título ([norma]). */
        fun enCasa(k: String): Cual?
        /** Su estilo («reguetón»; "" si no se sabe). */
        fun genero(artista: String): String
        fun partes(id: String): Partes?
        fun hecho(): List<Obra>
        /** Lo que le has contado (id, k: de qué va, t: el texto, v: el dato, ts). */
        fun datos(): List<Map<String, Any?>>
        fun salida(): Salida?
    }
    /**
     * Lo que contesta: [texto]; [ids], lo que pone ([ya]) u ofrece poner; [lista], cómo se llama eso; [pide], una petición que se repite;
     * [parte], el segundo al que ir; [aparato], lo que es el aparato de ahora («?»: lo que se creía, no); y [olvida] (escuchas, pide o
     * busca) de [rato], si dices que sí.
     */
    class R(val texto: String, val ids: List<String> = emptyList(), val ya: Boolean = false, val lista: String = "", val pide: String = "", val parte: Double = -1.0,
            val aparato: String = "", val olvida: String = "", val rato: Rato? = null)

    fun contesta(p: Pregunta.P, f: Fuente): R = when (p.que) {
        Pregunta.Que.PON -> pon(p, f); Pregunta.Que.QUE -> que(p, f); Pregunta.Que.ARTISTAS -> artistas(p, f)
        Pregunta.Que.VECES -> veces(p, f); Pregunta.Que.CUANTO -> cuanto(p, f); Pregunta.Que.PRIMERA -> primera(p, f); Pregunta.Que.ULTIMA -> ultima(p, f)
        Pregunta.Que.GUSTOS -> gustos(p, f); Pregunta.Que.NUEVAS -> nuevas(p, f); Pregunta.Que.DETRAS -> detras(p, f)
        Pregunta.Que.PEDI -> apuntes(p, f, f.pide, true); Pregunta.Que.BUSCO -> apuntes(p, f, f.busca, false)
        Pregunta.Que.PARTE -> parte(p, f, false); Pregunta.Que.PON_PARTE -> parte(p, f, true)
        Pregunta.Que.CON_QUE -> conQue(f); Pregunta.Que.APARATO -> aparato(p, f); Pregunta.Que.HICE -> hice(p, f)
        Pregunta.Que.SOBRE -> sobre(p, f); Pregunta.Que.DATO -> dato(p, f); Pregunta.Que.OLVIDA -> olvida(p, f)
    }

    private const val YA = "(?:(?:si|vale|venga|claro|pues|ok|dale|bueno|anda|va) )*"; private const val COLA = "(?: (?:tod[ao]s?|ya|ahora|por favor|porfa|venga|nova))*"
    private val PONLAS = Regex("^$YA(?:pon(?:me)?l[ao]s?|ponmel[ao]s?|reproducel[ao]s?|pon(?:me)? eso|quiero (?:oir|escuchar)l[ao]s?)$COLA$"); private val BORRALAS = Regex("^$YA(?:borra|olvida|elimina|quita)l[ao]s?$COLA$")
    /** Lo que se contesta a lo que ofrece [r], además de sí o no: 1, que sí («ponlas», «bórralas»); 2, no se sabe («olvídalo» puede ser que lo olvide o que lo deje); 0, es otra cosa. */
    fun responde(q: String, r: R): Int = if (r.olvida.isNotEmpty()) (if (q == "olvidalo") 2 else if (BORRALAS.matches(q)) 1 else 0) else if (r.ids.isNotEmpty() && PONLAS.matches(q)) 1 else 0

    private const val DIA = 86_400_000L
    private const val TOPE = 60
    private const val NADIE = "Ahora mismo no suena ninguna canción tuya."

    // ---------------------------------------------------------------- cómo se dicen las cosas
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private fun cap(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)
    /** «a, b y c» (y «e» delante de un sonido i). */
    fun junta(l: List<String>): String = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + (if (Regex("^[«\"]?(?:[iIíÍ]|[hH][iIíÍ])(?![aeoAEO])").containsMatchIn(l.last())) " e " else " y ") + l.last()
    fun veces(n: Int): String = if (n == 1) "una vez" else "$n veces"
    private fun uno(n: Int, s: String, p: String, un: String = "una") = if (n == 1) "$un $s" else "$n $p"
    /** Un tiempo de música: «45 minutos», «2 horas y media». */
    fun rato(sec: Double): String {
        val m = (sec / 60).roundToInt(); if (sec < 50) return "menos de un minuto"; if (m <= 1) return "un minuto"; if (m < 57) return "$m minutos"
        val h = (sec / 1800).roundToInt() / 2.0; val e = floor(h).toInt()
        return if (sec >= 36000) "${(sec / 3600).roundToInt()} horas" else if (h == e.toDouble()) (if (e == 1) "una hora" else "$e horas") else if (e == 1) "una hora y media" else "$e horas y media"
    }
    private fun cal(ts: Long, tz: TimeZone) = Calendar.getInstance(tz).also { it.timeInMillis = ts }
    private fun fecha(ts: Long, f: Fuente, semana: Boolean = false): String {
        val c = cal(ts, f.tz); val y = c.get(Calendar.YEAR)
        return (if (semana) DIAS[c.get(Calendar.DAY_OF_WEEK) - 1] + " " else "") + "${c.get(Calendar.DAY_OF_MONTH)} de ${MESES[c.get(Calendar.MONTH)]}" + (if (y != cal(f.ahora, f.tz).get(Calendar.YEAR)) " de $y" else "")
    }
    /** «ayer», «hace 3 días», «hace casi 5 meses», «hace un año». */
    fun hace(ts: Long, ahora: Long, tz: TimeZone): String {
        val c = cal(ahora, tz); val d = (Meses.dia(ahora, c) - Meses.dia(ts, c)).toInt()
        if (d <= 0) return "hoy"; if (d == 1) return "ayer"; if (d < 7) return "hace $d días"; if (d < 27) { val s = (d / 7.0).roundToInt(); return if (s == 1) "hace una semana" else "hace $s semanas" }
        fun n(x: Double, un: String, varios: String): String { val r = maxOf(1, x.roundToInt()); return "hace " + (if (r > 1 && x < r - 0.1) "casi " else "") + (if (r == 1) un else "$r $varios") }
        val m = d / 30.44; return if (m >= 5.5 && m <= 6.5) "hace medio año" else if (m < 11.3) n(m, "un mes", "meses") else n(d / 365.25, "un año", "años")
    }
    private fun parteDelDia(ts: Long, f: Fuente): String = when (cal(ts, f.tz).get(Calendar.HOUR_OF_DAY)) { in 0..5 -> "de madrugada"; in 6..11 -> "por la mañana"; in 12..14 -> "a mediodía"; in 15..19 -> "por la tarde"; else -> "por la noche" }
    /** «ayer por la noche», «el miércoles 1 de julio, por la tarde». */
    private fun cuando(ts: Long, f: Fuente, con: Boolean = true): String { val h = hace(ts, f.ahora, f.tz); return if (h == "hoy" || h == "ayer") "$h ${parteDelDia(ts, f)}" else "el ${fecha(ts, f, true)}" + (if (con) ", ${parteDelDia(ts, f)}" else "") }
    private fun corto(r: Rato) = !r.siempre && r.b - r.a <= 4 * DIA
    private fun aun(r: Rato, f: Fuente) = !r.siempre && r.b >= f.ahora
    /** Escuchar, en su tiempo: «escuchabas» en verano, «escuchaste» ayer, «has escuchado» hoy, «sueles escuchar» los domingos. */
    private fun oir(r: Rato?, f: Fuente) = if (r == null || r.siempre) "sueles escuchar" else if (aun(r, f)) "has escuchado" else if (corto(r)) "escuchaste" else "escuchabas"
    private fun va(f: Fuente) = listOf("¡Marchando!", "¡Va!", "¡Hecho!", "¡Vamos con ello!")[f.azar.nextInt(4)]
    private fun nom(s: String) = "«$s»"

    // ---------------------------------------------------------------- las escuchas
    private fun suma(l: List<Escucha>, f: Fuente): Cuenta { val m = Mes("", 0, 0, f.tz); var u: Escucha? = null; for (e in l) { m.suma(e, u); u = e }; return Meses.cuenta(listOf(m)) { f.artista(it) } }
    private fun de(r: Rato?, f: Fuente): Cuenta = if (r == null) f.h.cuenta(0) else suma(f.h.en(r), f)
    private fun inicio(f: Fuente) = f.h.cuenta(0).first
    private fun nada(r: Rato?, f: Fuente): R {
        val c = f.h.cuenta(0)
        if (c.n == 0) return R("Todavía no tengo nada apuntado: acabamos de empezar. Pon música y me iré acordando de todo.")
        if (r == null) return R("De eso no tengo nada apuntado todavía.")
        if (r.con.isNotEmpty()) return R("No te he oído nada ${r.dice} todavía. Cuando suene ahí, si ves que no me doy cuenta, dímelo: «${if (r.con == Con.AURICULARES) "estos son mis auriculares" else if (r.con == Con.COCHE) "esto es el coche" else "esto es el altavoz"}».")
        if (!r.siempre && r.b <= c.first) return R("De entonces no me acuerdo: empecé a apuntar lo que escuchas el ${fecha(c.first, f)}.")
        return R(if (aun(r, f)) "Todavía no has escuchado nada ${r.dice}." else "No tengo nada apuntado ${r.dice}.")
    }

    /** De quién o de qué hablas. */
    private class Nombre(val artista: String, val clave: String, val cancion: Cual?) { val dice: String get() = cancion?.let { "«${it.titulo}»" } ?: artista }
    /** El título sin lo que cuelga: «(feat. X)», «- Remastered 2011». */
    private fun limpio(t: String, f: Fuente) = f.norma(t.replace(Regex("\\s*[(\\[].*$"), "").replace(Regex("\\s+-\\s+.*$"), "").ifBlank { t })
    private fun quien(n: String, f: Fuente): Nombre? {
        if (n == "esta") return f.suena()?.let { Nombre(it.artista, f.artista(it.artista), it) }
        val c = f.h.cuenta(0); val k = f.artista(n)
        c.artists.firstOrNull { it.key == k }?.let { return Nombre(it.name, it.key, null) }
        fun cual(x: DeCancion) = Nombre(x.artist, f.artista(x.artist), f.titulo(x.id) ?: Cual(x.id, x.title, x.artist))
        fun tit(t: String, a: String = ""): Nombre? = c.all.filter { (f.norma(it.title) == t || limpio(it.title, f) == t) && (a.isEmpty() || f.artista(it.artist).let { x -> x == a || " $x ".contains(" $a ") }) }.maxByOrNull { it.plays }?.let { cual(it) }
        tit(n)?.let { return it }; f.enCasa(n)?.let { return Nombre(it.artista, f.artista(it.artista), it) }
        var i = n.indexOf(" de "); while (i > 0) { tit(n.substring(0, i), f.artista(n.substring(i + 4)))?.let { return it }; i = n.indexOf(" de ", i + 1) }
        if (n.length >= 4) {
            c.artists.firstOrNull { " ${it.key} ".contains(" $k ") }?.let { return Nombre(it.name, it.key, null) }
            c.all.filter { " ${f.norma(it.title)} ".contains(" $n ") }.maxByOrNull { it.plays }?.let { return cual(it) }
        }
        return null
    }
    private fun noSuena(n: String, f: Fuente) = R(if (n == "esta") NADIE else if (f.h.cuenta(0).n == 0) nada(null, f).texto else "${cap(nom(n))} no me suena: conmigo no ha sonado todavía.")
    /** Las suyas (de un artista, o esa canción aunque esté dos veces). */
    private fun suyas(l: List<DeCancion>, q: Nombre, f: Fuente): List<DeCancion> { val x = q.cancion ?: return l.filter { f.artista(it.artist) == q.clave }; val t = limpio(x.titulo, f); return l.filter { it.id == x.id || limpio(it.title, f) == t && f.artista(it.artist) == q.clave } }

    /** El orden en que se ponen: las que más, delante; pero no siempre igual, y sin dos seguidas del mismo si se puede. */
    private fun ordena(l: List<DeCancion>, f: Fuente): List<String> {
        val v = l.sortedWith(compareByDescending<DeCancion> { it.plays }.thenByDescending { it.sec }).take(TOPE); val out = ArrayList<DeCancion>(); var i = 0
        while (i < v.size) { val n = if (i == 0) 2 else 4; val t = v.subList(i, minOf(v.size, i + n)).toMutableList(); t.shuffle(f.azar); out.addAll(t); i += n }
        for (j in 1 until out.size) if (f.artista(out[j].artist) == f.artista(out[j - 1].artist)) { val k = (j + 1..minOf(out.size - 1, j + 4)).firstOrNull { f.artista(out[it].artist) != f.artista(out[j - 1].artist) } ?: continue; out.add(j, out.removeAt(k)) }
        return out.map { it.id }
    }
    private fun titulos(ids: List<String>, f: Fuente, n: Int = 2): String { val t = ids.mapNotNull { f.titulo(it)?.titulo }.distinct(); return if (t.size <= n + 1) junta(t.map { nom(it) }) else t.take(n).joinToString(", ") { nom(it) } + " y más" }

    // ---------------------------------------------------------------- pon…
    private fun pon(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; if (f.h.cuantas == 0 && p.extra != "pedido") return nada(r, f)
        if (p.extra == "pedido") {
            val x = (if (r != null) f.pide.entre(r.a, r.b).lastOrNull()?.second else f.pide.ultimas(1).firstOrNull()) ?: return R("No tengo apuntado que me pidieras nada ${r?.dice ?: "todavía"}.".replace("  ", " "))
            return R("${va(f)} Otra vez: ${nom(x.t)}.", pide = x.t)
        }
        if (p.extra == "ultimo") {
            val v = f.h.vivas(); val ids = LinkedHashSet<String>(); var antes = 0L
            for (e in v.asReversed()) { if (antes != 0L && antes - e.ts > 45 * 60_000L && ids.isNotEmpty()) break; antes = e.ts; if (e.vale && !e.skip && f.hay(e.id)) ids.add(e.id); if (ids.size >= TOPE) break }
            return if (ids.isEmpty()) nada(null, f) else R("${va(f)} Lo último que sonó: ${titulos(ids.toList(), f)}.", ids.toList(), true, "Lo último que sonó")
        }
        if (p.extra == "siempre") { val ids = ordena(f.h.cuenta(0).tracks.filter { it.plays >= 3 && f.hay(it.id) }, f); return if (ids.isEmpty()) R("Aún no hay «lo de siempre»: llevamos poco tiempo juntos. Escucha un poco más y te lo pongo.") else R("${va(f)} Lo de siempre: ${titulos(ids, f)}.", ids, true, "Lo de siempre") }
        if (p.extra == "nuevas") { val l = nuevasDe(r, f); val ids = ordena(l.filter { f.hay(it.id) }, f); val cu = r?.dice ?: "este último mes"; return if (ids.isEmpty()) R("No veo canciones nuevas $cu.") else R("${va(f)} Lo que ${if (r != null && !aun(r, f)) "descubriste" else "has descubierto"} $cu: ${titulos(ids, f)}.", ids, true, "Descubiertas $cu") }
        val q = if (p.de.isEmpty()) null else quien(p.de, f) ?: return noSuena(p.de, f)
        // (sin decir cuándo: lo que más escuchas ahora; y si es poco, desde siempre)
        var l = if (r == null) emptyList() else f.h.en(r); if (p.extra == "nova") l = l.filter { it.src in Meses.DE_NOVA }
        var c = if (r == null) f.h.cuenta(90).tracks.filter { it.plays >= 2 }.let { x -> if (x.count { f.hay(it.id) } < 8) f.h.cuenta(0).tracks else x } else suma(l, f).tracks
        if (q != null) c = suyas(c, q, f)
        if (c.isEmpty()) return if (q != null && r != null) R("De ${q.artista} no tengo nada apuntado ${r.dice}.") else nada(r, f)
        val si = c.filter { f.hay(it.id) }; val cu = r?.dice ?: ""; val quienes = if (q == null) "" else " de ${q.artista}"
        if (si.isEmpty()) return R("${cap(cu.ifEmpty { "antes" })} ${oir(r, f)} ${junta(c.sortedByDescending { it.plays }.take(3).map { nom(it.title) })}, pero ya no ${if (c.size == 1) "la tienes" else "las tienes"} en el móvil.")
        val ids = if (r != null && corto(r)) { val s = si.map { it.id }.toHashSet(); l.filter { it.id in s && it.vale }.map { it.id }.distinct().take(TOPE) } else ordena(si, f)
        val que = if (p.extra == "nova") "Lo que te ${if (r != null && !aun(r, f)) "puse" else "he puesto"}" else if (r == null) "Lo que más escuchas$quienes" else "Lo que ${oir(r, f)}$quienes"
        return R("${va(f)} $que${if (cu.isEmpty()) "" else " $cu"}: ${titulos(ids, f)}.", ids, true, if (cu.isEmpty()) que else cap(cu))
    }

    // ---------------------------------------------------------------- qué, a quién
    private fun ofrece(n: Int) = if (n == 1) " ¿Te la pongo?" else " ¿Te las pongo?"
    private fun que(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; val q = if (p.de.isEmpty()) null else quien(p.de, f) ?: return noSuena(p.de, f)
        var l = de(r, f).tracks; if (q != null) l = suyas(l, q, f); if (l.isEmpty()) return if (q != null && r != null) R("De ${q.artista} no tengo nada apuntado ${r.dice}.") else nada(r, f)
        val si = l.filter { f.hay(it.id) }
        if (p.extra == "una") {
            val x = l[0]; val t = "${nom(x.title)}, de ${x.artist}: "; val hay = f.hay(x.id)
            return R((if (r == null) "Tu canción es $t" + "ha sonado ${veces(x.plays)}." else "${cap(r.dice)}, tu canción ${if (r.siempre || aun(r, f)) "es" else "fue"} $t${if (r.siempre || aun(r, f)) "ha sonado" else "sonó"} ${veces(x.plays)}.") + (if (hay) ofrece(1) else ""), if (hay) listOf(x.id) else emptyList(), lista = x.title)
        }
        val t = l.take(3).mapIndexed { i, x -> nom(x.title) + (if (x.plays > 1) " (${x.plays}${if (i == 0) " veces" else ""})" else "") }; val ids = ordena(si, f); val quienes = if (q == null) "" else "De ${q.artista}, "
        val ini = if (r == null) "${quienes}lo que más escuchas es" else "$quienes${r.dice} ${oir(r, f)}" + (if (l.size > 3) " sobre todo" else "")
        return R("${cap(ini)} ${junta(t)}." + (if (ids.isEmpty()) "" else ofrece(ids.size)), ids, lista = if (r == null) "Lo que más escuchas" else cap(r.dice))
    }
    private fun artistas(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; val c = de(r, f); val l = c.artists.filter { it.plays > 0 }; if (l.isEmpty()) return nada(r, f)
        val x = l[0]; val ids = ordena(c.tracks.filter { f.artista(it.artist) == x.key && f.hay(it.id) }, f); val fin = if (ids.isEmpty()) "" else " ¿Te pongo lo suyo?"; val hoy = r == null || r.siempre || aun(r, f)
        if (p.extra == "una" || l.size == 1) return R((if (r == null) "Tu artista es ${x.name}" else "${cap(r.dice)}, tu artista ${if (hoy) "es" else "fue"} ${x.name}") + ": ${if (hoy) "ha sonado" else "sonó"} ${veces(x.plays)}, ${rato(x.sec)} en total.$fin", ids, lista = x.name)
        val top = c.tracks.firstOrNull { f.artista(it.artist) == x.key }
        return R((if (r == null) "A quien más escuchas es a " else "${cap(r.dice)} ${oir(r, f)} sobre todo a ") + junta(l.take(3).map { it.name }).replace(", ", ", a ").replace(Regex(" (y|e) (?=[^,]+$)"), " $1 a ") + "." + (if (top != null) " De ${x.name}, lo que más, ${nom(top.title)}." else "") + fin, ids, lista = x.name)
    }

    // ---------------------------------------------------------------- cuántas veces, cuánto, cuándo
    private fun veces(p: Pregunta.P, f: Fuente): R {
        val q = quien(p.de, f) ?: return noSuena(p.de, f); val r = p.rato; val l = suyas(de(r, f).all, q, f); val n = l.sumOf { it.plays }; val s = l.sumOf { it.sec }
        if (q.cancion == null) {
            if (n == 0) return R(if (r == null) "A ${q.artista} todavía no le hemos puesto ninguna." else "De ${q.artista} no sonó ninguna ${r.dice}.")
            val top = l.maxByOrNull { it.plays }!!
            return R((if (r == null) "Has puesto a ${q.artista} ${veces(n)}" else "${cap(r.dice)} ${if (aun(r, f) || r.siempre) "has puesto" else "pusiste"} a ${q.artista} ${veces(n)}") + ", ${rato(s)} en total." + (if (l.count { it.plays > 0 } > 1) " Lo que más, ${nom(top.title)}." else ""))
        }
        val t = q.dice; if (n == 0) return R(if (r == null) "$t no ha sonado entera ninguna vez conmigo." else "$t no ${if (aun(r, f) || r.siempre) "ha sonado" else "sonó"} ninguna vez ${r.dice}.")
        if (r != null) return R("${cap(r.dice)}, $t ${if (aun(r, f) || r.siempre) "ha sonado" else "sonó"} ${veces(n)}.")
        val a = l.filter { it.first != 0L }.minOfOrNull { it.first } ?: 0L; val b = l.maxOf { it.last }; val ha = hace(a, f.ahora, f.tz); val hb = hace(b, f.ahora, f.tz)
        return R(if (n == 1) "$t ha sonado una vez: $hb." else "$t ha sonado ${veces(n)} conmigo. La primera, ${if (ha == "hoy" || ha == "ayer") ha else "el ${fecha(a, f)}"}; la última, $hb.")
    }
    private fun cuanto(p: Pregunta.P, f: Fuente): R {
        val r = p.rato
        if (p.de.isNotEmpty()) {
            val q = quien(p.de, f) ?: return noSuena(p.de, f); val l = suyas(de(r, f).all, q, f); val s = l.sumOf { it.sec }; if (s < 1) return R("De ${q.dice} no tengo nada apuntado${r?.let { " " + it.dice } ?: ""}.")
            return R((if (r == null) "Has escuchado " else "${cap(r.dice)} ${if (aun(r, f) || r.siempre) "has escuchado" else "escuchaste"} ") + (if (q.cancion == null) "a " else "") + "${q.dice} ${rato(s)}, ${veces(l.sumOf { it.plays })}.")
        }
        val c = de(r, f); if (c.n == 0) return nada(r, f); val d = c.tracks.size; val ini = if (r == null) "Desde que empezamos, el ${fecha(c.first, f)}, has escuchado" else "${cap(r.dice)} ${if (aun(r, f) || r.siempre) "has escuchado" else "escuchaste"}"
        val can = uno(c.plays, "canción", "canciones") + (if (d != c.plays && c.plays > 1) " ($d ${if (d == 1) "distinta" else "distintas"})" else "")
        return R(if (p.extra == "canciones") "$ini $can: ${rato(c.sec)} de música." else "$ini ${rato(c.sec)} de música: $can.")
    }
    private fun primera(p: Pregunta.P, f: Fuente): R {
        if (p.de.isEmpty()) { val e = f.h.estreno() ?: return nada(null, f); return R("La primera que sonó conmigo fue ${nom(e.title)}, de ${e.artist}: ${cuando(e.ts, f)}." + (if (f.hay(e.id)) " ¿Te la pongo, por los viejos tiempos?" else ""), if (f.hay(e.id)) listOf(e.id) else emptyList(), lista = "La primera") }
        val q = quien(p.de, f) ?: return noSuena(p.de, f); val x = suyas(f.h.cuenta(0).all, q, f).filter { it.first != 0L }.minByOrNull { it.first } ?: return noSuena(p.de, f)
        return R("La primera vez que escuchaste ${if (q.cancion == null) "a ${q.artista}" else q.dice} fue ${cuando(x.first, f)}" + (if (q.cancion == null) ", con ${nom(x.title)}." else ".") + (if (x.first < inicio(f) + 7 * DIA) " Seguro que ya venía de antes, pero yo empecé a apuntar entonces." else ""))
    }
    private fun ultima(p: Pregunta.P, f: Fuente): R {
        val q = quien(p.de, f) ?: return noSuena(p.de, f); val x = suyas(f.h.cuenta(0).all, q, f).maxByOrNull { it.last } ?: return noSuena(p.de, f); val h = hace(x.last, f.ahora, f.tz)
        return R("La última vez que escuchaste ${if (q.cancion == null) "a ${q.artista}" else q.dice} fue ${cuando(x.last, f, false)}" + (if (h == "hoy" || h == "ayer") "" else ", $h") + (if (q.cancion == null) ", con ${nom(x.title)}." else "."))
    }

    // ---------------------------------------------------------------- cómo cambian tus gustos, lo que descubres y lo que pones detrás
    private fun estacion(t: Long, f: Fuente) = when (cal(t, f.tz).get(Calendar.MONTH)) { 11, 0, 1 -> "en invierno"; in 2..4 -> "en primavera"; in 5..7 -> "en verano"; else -> "en otoño" }
    private fun gustos(p: Pregunta.P, f: Fuente): R {
        val ini = inicio(f); if (f.h.cuenta(0).n == 0) return nada(null, f); val r = p.rato; val hoy = f.ahora
        class T(val dice: String, val c: Cuenta) { val quienes = c.artists.filter { it.plays >= 2 }.take(2) }
        fun tramo(a: Long, b: Long, dice: String) = T(dice, suma(f.h.en(Rato(a, b, "")), f))
        val l = ArrayList<T>()
        if (r != null && !r.siempre && !aun(r, f)) { if (r.b <= ini) return nada(r, f); l.add(T(r.dice, suma(f.h.en(r), f))) }
        else {   // el último año por trimestres (y el mismo de hace un año), o el rato que digas, su principio
            val a = maxOf(ini, if (r != null && !r.siempre) r.a else hoy - 455 * DIA); if (hoy - a < 45 * DIA) return R("Te conozco desde hace poco, así que aún no puedo comparar. Pregúntamelo dentro de un par de meses y te lo cuento.")
            val paso = if (hoy - a >= 270 * DIA) 90 * DIA else (hoy - a) / 3; var b = hoy - paso
            while (b > a + paso / 3 && l.size < 4) { val x = maxOf(a, b - paso); val m = (x + b) / 2; l.add(0, tramo(x, b, if (hoy - m >= 330 * DIA) "hace un año" else if (paso >= 80 * DIA) estacion(m, f) else hace(m, hoy, f.tz))); b = x }
        }
        val ya = tramo(hoy - minOf(90 * DIA, maxOf(30 * DIA, (hoy - ini) / 3)), hoy + 1, "ahora"); l.removeAll { it.quienes.isEmpty() }
        if (l.isEmpty() || ya.quienes.isEmpty()) return R("Todavía no tengo bastante para comparar. Escucha un poco más y te lo cuento.")
        fun a(t: T) = junta(t.quienes.map { "a ${it.name}" })
        // (dos ratos seguidos con lo mismo se cuentan una vez)
        val hitos = ArrayList<T>(); for (t in l) if (hitos.isEmpty() || hitos.last().quienes.map { it.key } != t.quienes.map { it.key }) hitos.add(t)
        val s = StringBuilder("${cap(hitos[0].dice)} escuchabas sobre todo ${a(hitos[0])}"); for (t in hitos.drop(1)) s.append("; ${t.dice}, ${a(t)}")
        s.append(if (hitos.last().quienes.map { it.key } == ya.quienes.map { it.key }) ". Y ahora sigues igual." else "; y ahora, ${a(ya)}.")
        fun estilo(t: T): String { val m = HashMap<String, Double>(); for (x in t.c.artists) f.genero(x.name).let { if (it.isNotEmpty()) m[it] = (m[it] ?: 0.0) + x.sec }; return m.maxByOrNull { it.value }?.key ?: "" }
        val g0 = estilo(hitos[0]); val g1 = estilo(ya); if (g0.isNotEmpty() && g1.isNotEmpty()) s.append(if (g0 != g1) " Has pasado de escuchar más $g0 a más $g1." else " Eso sí, siempre con $g1.")
        val fiel = hitos.flatMap { it.quienes }.map { it.key }.toSet().let { v -> ya.quienes.firstOrNull { it.key in v } }; if (fiel != null && hitos.last().quienes.map { it.key } != ya.quienes.map { it.key }) s.append(" Con ${fiel.name} no has fallado.")
        return R(s.toString())
    }
    /** Las que sonaron por primera vez en ese rato (las de las dos primeras semanas no cuentan: entonces todo era nuevo para mí). */
    private fun nuevasDe(r: Rato?, f: Fuente): List<DeCancion> { val a = maxOf(r?.takeIf { !it.siempre }?.a ?: (f.ahora - 30 * DIA), inicio(f) + 14 * DIA); val b = r?.takeIf { !it.siempre }?.b ?: (f.ahora + 1); return f.h.cuenta(0).tracks.filter { it.first in a until b } }
    private fun nuevas(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; if (f.h.cuenta(0).n == 0) return nada(r, f); if (r != null && !r.siempre && r.b <= inicio(f)) return nada(r, f); val l = nuevasDe(r, f); val cu = r?.dice ?: "este último mes"
        if (l.isEmpty()) return R("No veo canciones nuevas $cu. ¿Quieres que te busque alguna? Dime «recomiéndame algo».")
        val si = l.filter { f.hay(it.id) }; val ids = ordena(si, f); val x = if (r != null && !aun(r, f)) "descubriste" else "has descubierto"
        return R("${cap(cu)} $x ${uno(l.size, "canción", "canciones")}: " + (if (l.size == 1) "${nom(l[0].title)}, de ${l[0].artist}" else if (l.size <= 3) junta(l.map { nom(it.title) }) else "las que más te han enganchado son ${junta(l.take(3).map { nom(it.title) })}") + "." + (if (ids.isEmpty()) "" else ofrece(ids.size)), ids, lista = "Descubiertas $cu")
    }
    private fun detras(p: Pregunta.P, f: Fuente): R {
        val q = quien(p.de, f) ?: return noSuena(p.de, f); val c = q.cancion ?: return R("Dime una canción concreta y te digo qué sueles poner detrás.")
        val l = suyas(f.h.cuenta(0).all, q, f).flatMap { f.h.tras(it.id) }.sortedByDescending { it.second }.mapNotNull { (id, v) -> (f.titulo(id)?.titulo ?: f.h.cuenta(0).all.firstOrNull { it.id == id }?.title)?.let { it to v } }.distinctBy { it.first }.filter { it.second >= 1.5 }
        return if (l.isEmpty()) R("Detrás de ${nom(c.titulo)} no pones siempre lo mismo: aún no veo una costumbre.") else R("Detrás de ${nom(c.titulo)} sueles poner ${junta(l.take(2).map { nom(it.first) })}.")
    }

    // ---------------------------------------------------------------- lo que pides, lo que buscas, tus partes
    private fun deRato(a: Apuntes, r: Rato, f: Fuente): List<Apunte> = a.entre(if (r.siempre) 0L else r.a, r.b).filter { r.cae(it.first, f.tz) }.map { it.second }
    private fun apuntes(p: Pregunta.P, f: Fuente, a: Apuntes, pide: Boolean): R {
        val r = p.rato; val nadie = if (pide) "No tengo apuntado que me pidieras nada" else "No tengo apuntado que buscaras nada"
        if (r != null) {
            val v = deRato(a, r, f); if (v.isEmpty()) return R(if (aun(r, f)) (if (pide) "Todavía no me has pedido nada ${r.dice}." else "Todavía no has buscado nada ${r.dice}.") else "$nadie ${r.dice}.")
            val l = if (r.siempre) v.groupBy { it.k }.values.sortedByDescending { it.size }.map { it[0] } else v.distinct(); val x = junta(l.take(5).map { nom(it.t) })
            return R("${cap(r.dice)} " + (if (pide) (if (r.siempre) "me sueles pedir" else if (aun(r, f)) "me has pedido" else "me pediste") else if (r.siempre) "sueles buscar" else if (aun(r, f)) "has buscado" else "buscaste") + " $x." + (if (l.size > 5) " Y ${uno(l.size - 5, "cosa", "cosas")} más." else ""))
        }
        if (!pide) { val l = a.ultimas(5); return if (l.isEmpty()) R("$nadie todavía.") else R("Lo último que has buscado: ${junta(l.map { nom(it.t) })}.") }
        val l = a.masVeces(3); if (l.isEmpty()) return a.ultimas(3).let { u -> if (u.isEmpty()) R("$nadie todavía.") else R("Aún no me has repetido nada. Lo último: ${junta(u.map { nom(it.t) })}.") }
        return R("Lo que más me pides es ${junta(l.mapIndexed { i, x -> nom(x.t) + if (i == 0) " (${veces(x.n)})" else " (${x.n})" })}.")
    }
    private fun mmss(s: Double): String { val x = s.roundToInt(); return "${x / 60}:${(x % 60).toString().padStart(2, '0')}" }
    private fun parte(p: Pregunta.P, f: Fuente, ya: Boolean): R {
        val q = quien(p.de, f) ?: return noSuena(p.de, f); val c = q.cancion ?: return R("Dime una canción y te digo qué parte repites más.")
        val x = f.partes(c.id)?.favorita(c.dur) ?: return R("De ${nom(c.titulo)} todavía no sé cuál es tu parte favorita: vuelve atrás un par de veces a oírla y me la aprendo.")
        if (!f.hay(c.id)) return R("De ${nom(c.titulo)} repites sobre todo del ${mmss(x.first)} al ${mmss(x.second)}.")
        return if (ya) R("${va(f)} Tu parte favorita de ${nom(c.titulo)}.", listOf(c.id), true, parte = x.first) else R("De ${nom(c.titulo)} repites sobre todo del ${mmss(x.first)} al ${mmss(x.second)}. ¿Te la pongo?", listOf(c.id), parte = x.first)
    }

    // ---------------------------------------------------------------- con qué escuchas
    private fun conQue(f: Fuente): R {
        if (f.h.cuantas == 0) return nada(null, f)
        val l = f.h.conQue(f.ahora - 90 * DIA).entries.sortedByDescending { it.value }; val n = l.sumOf { it.value }; if (n < 3) return R("Aún no lo sé: hace poco que me fijo en eso. Pregúntamelo dentro de unos días.")
        val x = l[0].value * 10.0 / n
        return R((if (x >= 9) "Casi siempre " else "Sobre todo ") + Aparatos.enEl(l[0].key) + (if (x < 9) " (${x.roundToInt()} de cada 10 veces)" else "") + (if (l.size > 1) ", y también ${junta(l.drop(1).map { Aparatos.enEl(it.key) })}" else "") + ".")
    }
    private fun aparato(p: Pregunta.P, f: Fuente): R {
        val no = p.extra.startsWith("no "); val c = p.extra.removePrefix("no "); val s = f.salida(); val el = Aparatos.dice(c)
        if (s != null && !s.bt && !no && s.clase == c) return R("Sí, ya lo sé: ahora mismo suena ${Aparatos.enEl(c)}.")
        if (s == null || !s.bt || s.nombre.isEmpty()) return R(if (no) "Vale." else "Ahora mismo suena ${if (s == null || s.clase == Con.MOVIL || s.clase.isEmpty()) "por el altavoz del móvil" else Aparatos.enEl(s.clase)}. Cuando esté conectado ${if (c == Con.COCHE) "al coche" else "por Bluetooth"}, dímelo otra vez y me lo apunto.")
        if (no) return R("Vale, «${s.nombre}» no es $el. Dime qué es, por ejemplo «estos son mis auriculares», y me lo apunto.", aparato = "?")
        return R("Apuntado: «${s.nombre}» ${if (c == Con.AURICULARES) "son tus auriculares" else "es $el"}. Me acordaré de lo que escuchas ahí: luego puedes pedirme «pon lo que escucho ${Aparatos.enEl(c)}».", aparato = c)
    }

    // ---------------------------------------------------------------- lo que has hecho con ella
    private fun hice(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; val nota = p.extra == "nota"; val k = if (nota) "karaoke" else p.extra; val l = f.hecho().filter { it.que == k && (r == null || r.cae(it.ts, f.tz)) }.sortedBy { it.ts }
        val ella = k == "mezcla"; if (l.isEmpty()) return R("No tengo apuntado ${if (ella) "ninguna" else "ningún"} ${Obra.nombre(k)} ${r?.dice ?: "todavía"}.")
        val mejor = l.filter { it.nota >= 0 }.maxByOrNull { it.nota }
        if (nota) return if (mejor == null) R("Aún no tienes ninguna nota: canta una entera con «Nota» y te la digo.") else R("Tu mejor nota es un ${mejor.nota.roundToInt()}, con ${nom(mejor.titulo)}, ${hace(mejor.ts, f.ahora, f.tz)}.")
        val u = l.last(); val n = Obra.cuantas(k, l.size); val ini = if (r == null) "Has hecho $n" else "${cap(r.dice)} ${if (aun(r, f) || r.siempre) "has hecho" else "hiciste"} $n"
        val s = (if (l.size == 1) ": ${nom(u.titulo)}, " else ". ${if (ella) "La última" else "El último"}, ${nom(u.titulo)}, ") + hace(u.ts, f.ahora, f.tz) + (if (u.nota >= 0) ", con un ${u.nota.roundToInt()}" else "") + "."
        return R(ini + s + (if (l.size > 1 && mejor != null && mejor !== u) " Tu mejor nota, un ${mejor.nota.roundToInt()} con ${nom(mejor.titulo)}." else ""))
    }

    // ---------------------------------------------------------------- lo que le has contado
    private fun sobre(p: Pregunta.P, f: Fuente): R {
        val w = f.norma(p.de).split(" ").filter { it.length >= 3 && it !in setOf("mis", "del", "las", "los", "una", "unos", "mia", "mio", "que", "con") }; val l = f.datos()
        fun da(todas: Boolean) = l.filter { d -> val t = " " + f.norma(Json.s(d["t"]) + " " + Json.s(d["v"])) + " "; w.isNotEmpty() && (if (todas) w.all { t.contains(" $it") } else w.any { it.length >= 4 && t.contains(" $it") }) }
        val x = da(true).ifEmpty { da(false) }.sortedBy { Json.l(it["ts"]) }.takeLast(3); if (x.isEmpty()) return R("De ${p.de.replace(Regex("^mis "), "tus ").replace(Regex("^mi "), "tu ")} no tengo nada apuntado. Cuéntamelo con «recuerda que…» y no se me olvida.")
        return R("Me contaste: ${junta(x.map { nom(Json.s(it["t"])) })}" + (if (x.size == 1 && Json.l(x[0]["ts"]) > 0) ", ${hace(Json.l(x[0]["ts"]), f.ahora, f.tz)}" else "") + ".")
    }
    private fun dato(p: Pregunta.P, f: Fuente): R {
        val k = p.extra.substringBefore(' '); val algo = p.extra.substringAfter(' ', ""); val x = f.datos().lastOrNull { Json.s(it["k"]) == k && (algo.isEmpty() || f.norma(Json.s(it["t"])).contains(algo)) }
        return if (x != null) R(Json.s(x["t"]).trimEnd('.') + ".") else R("Eso todavía no me lo has contado. Dímelo («" + (when (k) { "cumple" -> "mi cumpleaños es el…"; "vive" -> "vivo en…"; "de" -> "soy de…"; "trabajo" -> "trabajo de…"; "estudia" -> "estudio…"; "edad" -> "tengo… años"; else -> "mi " + (when (algo) { "", "cancion" -> "canción favorita"; "banda" -> "banda favorita"; "genero" -> "género favorito"; else -> "$algo favorito" }) + " es…" }) + "») y no se me olvida.")
    }

    // ---------------------------------------------------------------- olvida
    private fun olvida(p: Pregunta.P, f: Fuente): R {
        val r = p.rato; val cu = r?.let { " " + it.dice } ?: ""
        if (p.extra == "escuchas") { val n = if (r == null) 0 else f.h.todas(r).size; return if (n == 0) nada(r, f) else R("¿Olvido lo que ${if (r!!.siempre) "has escuchado" else oir(r, f)}$cu? ${if (n == 1) "Es una escucha" else "Son $n escuchas"}, y no se puede deshacer.", olvida = "escuchas", rato = r) }
        val a = if (p.extra == "pide") f.pide else f.busca; val n = if (r == null) a.ultimas(Int.MAX_VALUE).size else deRato(a, r, f).distinct().size; val que = if (p.extra == "pide") "me has pedido" else "has buscado"
        return if (n == 0) R("No hay nada que olvidar: no tengo apuntado nada que ${if (p.extra == "pide") "me hayas pedido" else "hayas buscado"}$cu.") else R("¿Olvido lo que $que$cu? ${if (n == 1) "Es una cosa" else "Son $n cosas"}, y no se puede deshacer.", olvida = p.extra, rato = r)
    }

    // ---------------------------------------------------------------- lo que propone ella
    /** Unas que no parabas de poner hace un tiempo y has dejado: [titulo] («Hace un año»), lo que [dice] al ponerlas y cuáles. */
    class Antes(val titulo: String, val dice: String, val ids: List<String>)
    /** (hace cuántos días, cuántos antes y después, y cuántas veces tienen que haber sonado entonces) */
    private val CUANDO_ANTES = listOf(intArrayOf(730, 12, 2), intArrayOf(365, 12, 2), intArrayOf(182, 12, 2), intArrayOf(91, 10, 2), intArrayOf(35, 8, 3))
    /** De lo más lejos a lo más cerca, el primer rato con cuatro o más que ya no suenan. Lee escuchas de hace mucho: nunca en el hilo de la pantalla. */
    fun deAntes(f: Fuente): Antes? {
        val ahora = suma(f.h.ultimas(f.ahora - 21 * DIA), f).all.associate { it.id to it.plays }; val desde = inicio(f)
        for ((hace, mas, veces) in CUANDO_ANTES.map { Triple(it[0], it[1], it[2]) }) {
            val a = f.ahora - (hace + mas) * DIA; val b = f.ahora - (hace - mas) * DIA; if (b <= desde) continue
            val l = suma(f.h.en(Rato(a, b, "")), f).tracks.filter { it.plays >= veces && (ahora[it.id] ?: 0) <= 1 && f.hay(it.id) }; if (l.size < 4) continue
            val t = hace(f.ahora - hace * DIA, f.ahora, f.tz); return Antes(cap(t), "${cap(t)}, por estas fechas, no parabas de poner estas. ¿Te acuerdas?", ordena(l, f).take(14))
        }
        return null
    }
    /** Lo que se le puede pedir ahora a su memoria: lo de donde estás ([con]), si allí ha sonado bastante, y lo de antes, hasta donde llega. [c], lo de siempre. */
    fun vienen(c: Cuenta, con: String, ahora: Long): List<String> {
        if (c.plays < 30) return emptyList()
        val out = ArrayList<String>(); val i = Con.TODOS.indexOf(con); val alli = if (i < 0) 0 else c.all.sumOf { it.con?.get(i) ?: 0 }; val dias = (ahora - c.first) / DIA
        if (alli >= 15 && alli * 10 <= c.plays * 9) when (con) { Con.COCHE -> out.add("Pon lo del coche"); Con.ALTAVOZ -> out.add("Pon lo del altavoz") }
        (if (dias >= 360) "un año" else if (dias >= 97) "3 meses" else if (dias >= 38) "un mes" else null)?.let { out.add("Pon lo que escuchaba hace $it") }
        if (c.tracks.count { it.plays >= 3 } >= 8) out.add("Pon lo que más escucho")
        return out
    }
}
