package __PACKAGE__

import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 9.0 · Una de las fundas de «Para ti hoy»: su nombre, una línea que dice qué hay dentro, su portada (o cuatro) y lo que pasa al
 * tocarla. [van]: cuánto llevas (de 0 a 1; por debajo de 0, no se enseña). [vuela]: su disco vuela al plato y suena ([toca]); si no,
 * [toca] abre algo y ya está.
 */
internal class Funda(val id: String, val titulo: String, val linea: String, val caras: List<JSONObject>, val tono: Float, val suena: Boolean, val van: Float = -1f, val vuela: Boolean = true, val toca: () -> Unit) {
    /** Si es lo mismo que otra, la pantalla no se toca. */
    val clave: String = "$id|$titulo|$linea|$suena|${(van * 200).roundToInt()}|" + caras.joinToString(",")
}

internal object Fundas {
    /** Las de ahora, en su orden: lo que dejaste a medias, lo de hoy, todo lo tuyo y lo que hay por descubrir. */
    fun lista(): List<Funda> {
        if (!Prefs.bool("lkForYou", true)) return emptyList()
        val out = ArrayList<Funda>(); val cur = Player.current(); val sigue = cur != null && Player.playing
        fun cara(t: Track?): JSONObject = Inicio.cover(t)
        fun tono(t: Track?): Float = if (t == null) 280f else Momento.phHue(t).toFloat()
        /** (tocar la que ya suena, la pausa o la sigue) */
        fun pon(suya: Boolean, dice: String?, hace: () -> Unit): () -> Unit = { if (suya && Player.source != "") Nativo.onUi("toggle", JSONObject()) else { hace(); if (dice != null) Nova.setBubble(dice) } }

        if (Remix.busy && Remix.mezcla) { val l = MezclaDj.ses.mapNotNull { Lib.byId(it) }; out.add(Funda("sesion", "Tu sesión", Remix.step.ifEmpty { "Nova la está mezclando" }, cuatro(l), tono(l.firstOrNull()), false, Remix.prog.coerceIn(0f, 1f), false) { Ventanas.open("mezcladj") }) }
        else if (Remix.busy) out.add(Funda("remix", if (Remix.mashup) "Tu mashup" else "Tu remix", Remix.step.ifEmpty { "Nova está escuchando tus canciones" }, listOf(cara(cur)), tono(cur), false, Remix.prog.coerceIn(0f, 1f), false) { Remix.open(null) })
        // por donde lo dejaste (hasta que suene algo)
        val s = Json.obj(Prefs.get("session")); val cont = Json.list(s?.get("q"))?.getOrNull(Json.l(s?.get("i")).toInt())?.let { Lib.byId(Json.s(it)) }
        if (cont != null && !Player.playedOnce) {
            val pos = Json.d(s?.get("pos")); val donde = if (pos > 5) "en el ${Cerebro.fmt(pos)}" else ""
            out.add(Funda("sigue", "Sigue: ${cont.title}", if (donde.isEmpty()) "Por donde ibas" else "La dejaste $donde", listOf(cara(cont)), tono(cont), false, toca = {
                Player.resumeSession(true); Nova.setBubble(if (donde.isEmpty()) "Sigo por donde ibas." else "Sigo donde la dejaste, $donde.")
            }))
        }
        Mezclas.mix?.let { mx ->
            val l = mx.ids.mapNotNull { Lib.byId(it) }
            if (l.isNotEmpty()) out.add(Funda("mezcla", mx.name, cuantas(l), cuatro(l), tono(l[0]), sigue && Player.source == "mix", vuela = false) { Ventanas.open("mezcla") })
        }
        val d = Cerebro.buildDaily()
        if (d != null) {
            val l = d.ids.mapNotNull { Lib.byId(it) }; val suya = sigue && Player.source == "daily"
            if (l.isNotEmpty()) out.add(Funda("dia", "Mezcla del día", cuantas(l), cuatro(l), tono(l[0]), suya, toca = pon(Player.source == "daily" && cur != null, null) { Cerebro.playDaily(0) }))
            val so = d.song?.let { Lib.byId(it.id) }
            if (so != null) { val esta = cur?.id == so.id; out.add(Funda("cancion", "Canción del día", Cerebro.nameOf(so), listOf(cara(so)), tono(so), sigue && esta, toca = pon(esta, "Tu canción del día: «${so.title}». ${d.song.why}".trim()) { Player.playQueue(listOf(so.id), 0, "library") })) }
            if (!d.ai && !d.aiTried && Ia.ready()) Ia.daily(d)
        }
        Todo.card()?.let { c ->
            val l = c.next.map { Lib.byId(it) }
            out.add(Funda("todas", "Todas las tuyas", if (c.done > 0) "Van ${c.done} de ${c.n}, sin repetir" else "Tus ${c.n} canciones, sin repetir ninguna", cuatro(l.filterNotNull()), tono(l.firstOrNull()), c.on && sigue,
                if (c.done > 0 && c.n > 0) c.done.toFloat() / c.n else -1f, toca = pon(c.on, null) { Todo.startAll() }))
        }
        try {
            if (Recos.alDia()) { val l = Recos.list().take(5).map { Recos.track(it) }
                if (l.isNotEmpty()) out.add(Funda("descubre", "Descubre", "Nuevas que te pueden gustar", (if (l.size >= 4) l.take(4) else l.take(1)).map { t -> if (t.art.isNotEmpty()) JSONObject().put("u", t.id) else cara(t) }, tono(l[0]), sigue && cur?.extra?.get("rec") == true,
                    toca = pon(cur?.extra?.get("rec") == true, "Estas no las tienes. Creo que te van a gustar.") { Player.playQueue(l.map { it.id }, 0, "online") })) }
        } catch (t: Throwable) { Nativo.note("descubre: ${t.message}") }
        fun deTuyas(id: String, titulo: String, linea: String, dice: String, l: List<Track>) {
            if (l.isEmpty()) return
            val esta = cur != null && Player.source == "library" && Player.queue.size == l.size && l.any { it.id == cur.id } && Player.queue.containsAll(l.map { it.id })
            out.add(Funda(id, titulo, linea, if (l.size >= 4) cuatro(l) else listOf(cara(l[0])), tono(l[0]), esta && sigue, toca = pon(esta, dice) { Player.playQueue(l.map { it.id }, 0, "library") }))
        }
        deTuyas("redescubre", "Redescubre", "Hace tiempo que no suenan", "¿Te acuerdas de estas?", Cerebro.rediscover())
        deTuyas("nuevas", "Recién llegadas", "Las últimas que añadiste", "Lo último que has traído a Órbita.", Cerebro.newArrivals())
        return out
    }

    /** «18 canciones, 1 h 4 min». */
    fun cuantas(l: List<Track>): String = "${l.size} ${if (l.size == 1) "canción" else "canciones"}, ${Cerebro.fmtLong(l.sumOf { it.duration })}"
    private fun cuatro(l: List<Track>): List<JSONObject> = if (l.size >= 4) l.take(4).map { Inicio.cover(it) } else listOf(Inicio.cover(l.firstOrNull()))
}
