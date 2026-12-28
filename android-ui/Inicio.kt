package __PACKAGE__

import android.os.Handler
import android.os.Looper
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fase 4, parte 2 · Lo que enseña «Ahora»: el día y los avisos, la cinta, las fundas de «Para ti hoy» y, cuando se abren sus
 * ventanas, «Para ti hoy» entero y la mezcla hecha. Se prepara aquí (y solo se vuelve a pintar lo que ha cambiado), y lo que
 * se toca en la pantalla llega aquí.
 */
object Inicio {
    private val main = Handler(Looper.getMainLooper())
    /** Lo que hace cada botón (la pantalla manda su número). */
    private val acts = HashMap<Int, () -> Unit>()
    private var seq = 0
    private fun k(fn: () -> Unit): Int { val id = ++seq; acts[id] = fn; return id }
    private var dirty = false
    private var dirtyAll = false
    private val dirtyParts = HashSet<String>()
    private val markLock = Any()
    private val keys = HashMap<String, String>()

    /** Algo cambió: se vuelve a preparar (una vez por fotograma como mucho). */
    fun mark() { synchronized(markLock) { dirtyAll = true }; post() }
    /** Solo cambió esto: solo se prepara esto, no todo «Ahora» (lo demás se pone al día con el siguiente cambio de verdad, o a
     *  los 2 s con lo que suena). */
    fun mark(vararg parts: String) { synchronized(markLock) { dirtyParts.addAll(parts) }; post() }
    private fun post() {
        synchronized(markLock) { if (dirty) return; dirty = true }
        main.post {
            val all: Boolean; val ps: Set<String>
            synchronized(markLock) { dirty = false; all = dirtyAll; ps = HashSet(dirtyParts); dirtyAll = false; dirtyParts.clear() }
            if (all) sync(false) else if (Nativo.ready) for (p in PARTS) if (p in ps && toca(p)) part(p)
        }
    }

    private val NUM = Regex("\"k\":\\d+")
    private val PARTS = listOf("top", "tick", "dj", "fundas", "fy", "out")
    /** («Para ti hoy» entero y la mezcla, solo mientras se ve su ventana) */
    private fun toca(p: String): Boolean = when (p) { "fy" -> "parati" in Ventanas.stack; "out" -> "mezcla" in Ventanas.stack; else -> true }
    /** Lo de una ventana, justo antes de abrirla (para que salga ya con todo). */
    fun prepara(p: String) { if (Nativo.ready) part(p) }
    /** (lo que tarda en prepararse «Ahora» entero: el último y el que más, para las pruebas) */
    @Volatile var syncMs = 0L; private set
    @Volatile var syncMax = 0L; private set
    @Volatile var syncN = 0; private set
    fun sync(force: Boolean) {
        if (!Nativo.ready) return
        val t0 = android.os.SystemClock.uptimeMillis()
        if (force) keys.clear()
        if (acts.size > 3000) { acts.clear(); keys.clear() }
        for (p in PARTS) if (toca(p)) part(p)
        syncMs = android.os.SystemClock.uptimeMillis() - t0; syncN++
        if (syncMs > syncMax) syncMax = syncMs
    }
    private fun part(p: String) {
        when (p) {
            "top" -> put("top", { top() }) { UiState.hTop = it }
            "tick" -> put("tick", { tick() }) { UiState.hTick = it }
            "dj" -> put("dj", { dj() }) { UiState.hDj = it }
            "fundas" -> { val l = try { Fundas.lista() } catch (t: Throwable) { Nativo.note("«Ahora» (fundas): ${t.message}"); return }; val clave = l.joinToString("|") { it.clave }; if (keys[p] != clave) { keys[p] = clave; UiState.fundas = l } }
            "fy" -> put("fy", { fy() }) { UiState.hFy = it }
            "out" -> put("out", { out() }) { UiState.hOut = it }
        }
    }

    /** (si no ha cambiado, no se toca: la pantalla no se vuelve a pintar entera) */
    private fun put(name: String, build: () -> JSONObject, set: (JSONObject) -> Unit) {
        val from = seq
        val o = try { build() } catch (t: Throwable) { Nativo.note("«Ahora» ($name): ${t.message}"); return }
        // la clave sin los números de los botones (cambian cada vez); si no ha cambiado, los botones nuevos sobran
        val key = o.toString().replace(NUM, "")
        if (keys[name] == key) { if (seq > from) for (i in from + 1..seq) acts.remove(i); return }
        keys[name] = key; set(o)
    }

    private fun btn(t: String, primary: Boolean = false, small: Boolean = false, icon: Boolean = false, disabled: Boolean = false, on: Boolean = false, fn: () -> Unit): JSONObject =
        JSONObject().put("t", t).put("a", 0).put("sm", if (small) 1 else 0).put("p", if (primary) 1 else 0).put("i", if (icon) 1 else 0).put("d", if (disabled) 1 else 0).put("on", if (on) 1 else 0).put("k", k(fn))

    /** La portada de una canción como la ve «Ahora»: su id (Android ya sabe dónde está) o la inicial y el tono. */
    fun cover(t: Track?): JSONObject {
        if (t == null) return JSONObject().put("i", "♪").put("h", 280)
        if (Lib.coverFile(t) != null) return JSONObject().put("u", t.id)
        return JSONObject().put("i", t.title.trim().take(1).uppercase().ifEmpty { "♪" }).put("h", Momento.phHue(t))
    }

    // ---------------------------------------------------------------- arriba: la hora, el día y los avisos
    private fun top(): JSONObject {
        val m = Momento.moment()
        val ban = JSONArray()
        Ajustes.banner()?.let { u ->
            ban.put(JSONObject().put("fino", 1).put("b", "Nueva versión de Órbita: ${u.version}").put("t", u.notes.ifEmpty { "Descárgala e instálala encima: tus canciones y ajustes se conservan." })
                .put("btns", JSONArray().put(btn("Descargar", primary = true, small = true) { Nativo.openExternal(u.url) })
                    .put(btn("Luego", small = true) { Prefs.set("skipUpdate", u.version); mark() })))
        }
        if (Biblio.devState() != "granted" && !Prefs.bool("devWelcomeDone", false)) {
            ban.put(JSONObject().put("b", "Conecta la música de tu móvil").put("t", "Dale acceso y Órbita reproducirá todas tus canciones directamente, sin copiarlas ni ocupar espacio extra.")
                .put("btns", JSONArray().put(btn("Dar acceso", primary = true, small = true) { Prefs.set("devWelcomeDone", true); Biblio.connect(); mark() })
                    .put(btn("Luego", small = true) { Prefs.set("devWelcomeDone", true); mark() })))
        }
        Recap.hint()?.let { (head, text) ->
            ban.put(JSONObject().put("fino", 1).put("b", head).put("t", text)
                .put("btns", JSONArray().put(btn("Verlo", primary = true, small = true) { Recap.open(0) })
                    .put(btn("Luego", small = true) { Prefs.set("recapHintOff", Recap.year()); mark() })))
        }
        return JSONObject().put("ban", ban).put("alarm", Alarma.pill()).put("day", m.day).put("frag", m.franja.phrase).put("hint", m.hint)
    }

    private fun tick(): JSONObject {
        // (9.0 · la cinta de titulares, solo si se pide en Ajustes › Inicio)
        if (!Prefs.bool("lkTicker", false)) return JSONObject().put("off", 1)
        val m = Momento.moment(); val t = Player.current()
        val parts = listOf(if (t != null) "Ahora suena: ${t.title} · ${t.artist}" else "Órbita FM", "${m.day} ${m.franja.phrase}", "Pídele lo que quieras a la DJ",
            "Elige la voz que más te guste", "Importa carpetas enteras", if (t != null) "Calidad: ${Biblio.quality(t)?.label ?: "directo"}" else "Sonido directo del archivo")
        return JSONObject().put("items", JSONArray(parts))
    }

    // ---------------------------------------------------------------- la barra para pedir y la radio
    private fun dj(): JSONObject = JSONObject().put("busy", if (Mezclas.busy) 1 else 0).put("mic", if (Oido.available()) 1 else 0).put("radio", if (Radio.on && Player.source == "radio") 1 else 0)

    // ---------------------------------------------------------------- «Para ti hoy»
    private fun eye(t: String) = JSONObject().put("e", "eye").put("t", t)
    private fun h3(t: String) = JSONObject().put("e", "h3").put("t", t)
    private fun sub(t: String) = JSONObject().put("e", "sub").put("t", t)
    private fun note(t: String) = JSONObject().put("e", "note").put("t", t)
    private fun btns(vararg b: JSONObject) = JSONObject().put("e", "btns").put("b", JSONArray(b.toList()))
    private fun card(daily: Boolean, grid: List<Track?>?, xl: Track?, body: List<JSONObject>): JSONObject {
        val o = JSONObject().put("daily", if (daily) 1 else 0)
        o.put("grid", if (grid != null) JSONArray(grid.take(4).let { g -> g + List(max(0, 4 - g.size)) { null } }.map { cover(it) }) else JSONObject.NULL)
        o.put("xl", if (xl != null) cover(xl) else JSONObject.NULL)
        o.put("body", JSONArray(body))
        return o
    }
    private fun mini(title: String, list: List<Track>, play: (Track) -> Unit): JSONObject {
        val cur = Player.current()
        val rows = JSONArray(list.map { t -> JSONObject().put("c", cover(t)).put("t", t.title).put("s", t.artist).put("k", k { play(t) })
            .put("play", if (cur?.id == t.id && Player.playing) 1 else 0).put("liked", 0).put("acts", JSONArray()) })
        return card(false, null, null, listOf(eye(title), JSONObject().put("e", "mini").put("rows", rows)))
    }

    private fun fy(): JSONObject {
        // 8.1 · «Para ti hoy» de Ajustes (antes no se miraba: no se quitaba)
        if (!Prefs.bool("lkForYou", true)) return JSONObject().put("off", 1)
        val cards = JSONArray()
        val s = Json.obj(Prefs.get("session")); val q = Json.list(s?.get("q"))?.map { Json.s(it) }
        val cont = q?.getOrNull(Json.l(s?.get("i")).toInt())?.let { Lib.byId(it) }
        if (cont != null && !Player.playedOnce) {
            val pos = Json.d(s?.get("pos"))
            cards.put(card(false, null, cont, listOf(eye("Continúa donde lo dejaste"), h3(cont.title), sub(cont.artist + if (pos > 0) " · en el ${Cerebro.fmt(pos)}" else ""),
                btns(btn("Seguir escuchando", primary = true, small = true, icon = true) { Player.resumeSession(true) }))))
        }
        val d = Cerebro.buildDaily()
        if (d != null) {
            val items = d.ids.mapNotNull { Lib.byId(it) }; val total = items.sumOf { it.duration }
            cards.put(card(true, items, null, listOf(eye((if (d.ai) "Mezcla del día · por ${Nova.name()}" else "Mezcla del día") + " · ${items.size} canciones · ${Cerebro.fmtLong(total)}"), h3(d.name), note(d.desc),
                btns(btn("Escuchar", primary = true, small = true, icon = true) { Cerebro.playDaily(0) }, btn("Guardar lista", small = true) { Listas.saveIds(d.name, d.ids) },
                    btn("Otra", small = true) { Cerebro.buildDaily(true); mark() }))))
            val so = d.song?.let { Lib.byId(it.id) }
            if (so != null) cards.put(card(false, null, so, listOf(eye("Canción del día"), h3(so.title), sub(so.artist), note(d.song.why),
                btns(btn("Escuchar", primary = true, small = true, icon = true) { Player.playQueue(listOf(so.id), 0, "library", suya = false) }))))
            if (!d.ai && !d.aiTried && Ia.ready()) Ia.daily(d)
        }
        Todo.card()?.let { c ->
            val pct = if (c.n > 0) Math.round(c.done * 100.0 / c.n) else 0
            val body = arrayListOf(eye("Todo mi Órbita · ${c.n} canciones" + if (c.cycle > 1) " · vuelta ${c.cycle}" else ""), h3("Todas tus canciones"), sub("Sin repetir ninguna hasta que suenen todas, en un orden que fluye"))
            if (c.done > 0) { body.add(note("")); body.add(note("Van ${c.done} de ${c.n}" + if (c.on) " · sonando ahora" else "")) }
            @Suppress("UNUSED_VARIABLE") val unused = pct
            val bs = arrayListOf(btn(if (c.done > 0 && !c.on) "Seguir" else if (c.on) "Sonando" else "Empezar", primary = true, small = true, icon = true) { Todo.startAll() })
            if (c.done > 0) bs.add(btn("Empezar de nuevo", small = true) { Todo.startAll(true) })
            body.add(JSONObject().put("e", "btns").put("b", JSONArray(bs)))
            cards.put(card(true, c.next.map { Lib.byId(it) }, null, body))
        }
        try { Recos.card { fn -> k(fn) }?.let { cards.put(it) } } catch (t: Throwable) { Nativo.note("descubre: ${t.message}") }
        val re = Cerebro.regreso(); val nw = Cerebro.newArrivals()
        if (re.l.isNotEmpty()) cards.put(mini(re.titulo, re.l.take(4)) { t -> Player.playQueue(re.l.map { it.id }, re.l.indexOf(t), "library") })
        if (nw.isNotEmpty()) cards.put(mini("Recién llegadas", nw) { t -> Player.playQueue(nw.map { it.id }, nw.indexOf(t), "library") })
        if (cards.length() == 0) return JSONObject().put("off", 1)
        return JSONObject().put("date", Cerebro.cap(Momento.moment().day)).put("cards", cards)
    }

    // ---------------------------------------------------------------- la mezcla
    private fun out(): JSONObject {
        if (Mezclas.busy) {
            val r = Mezclas.thinkingNote
            return JSONObject().put("e", "think").put("b", "Nova está escuchando tu biblioteca…").put("t", r).put("stop", btn("Parar", small = true) { Mezclas.cancel() })
        }
        val mx = Mezclas.mix
        if (mx != null) {
            val items = mx.ids.mapNotNull { Lib.byId(it) }; val total = items.sumOf { it.duration }
            val ps = JSONArray()
            if (mx.desc.isNotEmpty()) ps.put(JSONObject().put("t", mx.desc).put("n", 0))
            mx.request?.let { ps.put(JSONObject().put("t", "Pedido: «$it»").put("n", 1)) }
            val acts = JSONArray().put(btn("Reproducir", primary = true, icon = true) { Mezclas.play(0) }).put(btn("Guardar lista") { Listas.saveIds(mx.name, mx.ids) }).put(btn("Otra versión") { Mezclas.again() })
            val cur = Player.current()
            val its = JSONArray(items.mapIndexed { i, t -> JSONObject().put("n", Momento.pad(i + 1)).put("c", cover(t)).put("t", t.title).put("s", t.artist).put("w", mx.why[t.id] ?: "")
                .put("d", Cerebro.fmt(t.duration)).put("play", if (cur?.id == t.id && Player.source == "mix") 1 else 0).put("k", k { Mezclas.play(i) }) })
            val o = JSONObject().put("e", "mix").put("eye", (if (mx.source == "ai") "Mezcla de Nova (IA)" else "Mezcla aleatoria") + " · ${mx.moment} · ${items.size} canciones · ${Cerebro.fmt(total)}")
                .put("name", mx.name).put("ps", ps).put("acts", acts).put("items", its)
            if (mx.discover.isNotEmpty()) o.put("disc", JSONObject().put("eye", "Para descubrir fuera de tu biblioteca").put("rows", JSONArray(mx.discover.map { d ->
                JSONObject().put("b", d["title"] ?: "").put("r", if ((d["artist"] ?: "").isNotEmpty()) " · ${d["artist"]}" else "").put("w", d["why"] ?: "")
                    .put("links", JSONArray(listOf("YouTube", "Spotify", "SoundCloud").map { s -> JSONObject().put("t", s).put("k", k { Nativo.openExternal(Mezclas.link(s, d["title"] ?: "", d["artist"] ?: "")) }) }))
            })))
            o.put("note", mx.note ?: "")
            return o
        }
        val own = Lib.tracks.count { !it.demo }
        return JSONObject().put("e", "empty").put("h", "Aquí aparecerá tu mezcla").put("t", if (own > 0) "Tienes $own ${if (own == 1) "canción" else "canciones"}. Pídele a ${Nova.name()} lo que quieras oír y la verás aquí."
            else "Ya puedes probar con las cuatro pistas de demostración. Cuando subas tu música en Biblioteca, la DJ pinchará tus canciones.")
    }

    /** (para las pruebas) «Ahora» entero, con lo que dice Nova y lo de sus ventanas. */
    fun info(): JSONObject {
        val n = min(Nova.bubText.length, Nova.bubShown)
        return JSONObject().put("top", top()).put("tick", tick()).put("dj", dj()).put("fy", fy()).put("out", out()).put("diseno", Diseno.home).put("plato", Plato.modo())
            .put("bub", JSONObject().put("who", Nova.bubWho).put("t", Nova.bubText.take(n)).put("c", if (n < Nova.bubText.length) 1 else 0))
            .put("slot", if (!Nova.slotOn) JSONObject().put("off", 1) else JSONObject().put("t", Nova.slotText).put("s", Nova.slotSub).put("l", if (Nova.slotLanded) 1 else 0))
            .put("fundas", JSONArray(UiState.fundas.map { JSONObject().put("id", it.id).put("t", it.titulo).put("s", it.linea).put("van", it.van.toDouble()).put("suena", it.suena) }))
    }

    // ---------------------------------------------------------------- lo que se toca
    fun onTap(o: JSONObject) {
        val kv = o.opt("k")
        if (kv is Number) { acts[kv.toInt()]?.invoke(); mark(); return }
        when (o.optString("k")) {
            "#alarmPill" -> { Nativo.go("ajustes"); Aj.entra("des") }
            ".hero-top .gear" -> Nativo.go("ajustes")
            "#vinylWrap" -> Ventanas.open("np")
            "#openChat" -> Nativo.go("chat")
            "#btnRoulette" -> Nova.spinRoulette()
            "#btnRadio" -> Nova.radioButton()
            "#btnAll" -> if (Todo.on()) Todo.stopAll() else Todo.startAll()
            "#djMic" -> Oido.listen()
            "#btnSurprise" -> Mezclas.create(surprise = true)
            else -> Nativo.note("«Ahora»: sin hacer todavía: ${o.optString("k")}")
        }
        mark()
    }
}

/** Las mezclas que se le piden a Nova («una hora de fiesta», «20 canciones tranquilas», «sorpréndeme»…). */
object Mezclas {
    /** 9.0 · Cuántas canciones, si no se dice ni cuántas ni cuánto rato. */
    private const val DE_SERIE = 20
    var mix: Cerebro.Mix? = null
    @Volatile var busy = false; private set
    var thinkingNote = ""; private set
    private var gen = 0
    private val main = Handler(Looper.getMainLooper())

    val SCENARIOS = listOf("banda sonora de un viaje en coche de noche", "tu día como si fuera una película indie", "cocinar algo nuevo sin receta",
        "lluvia contra la ventana", "el último día de vacaciones", "un videojuego de los 90", "domingo sin planes",
        "concierto en una azotea al atardecer", "entrenamiento de protagonista de anime", "paseo largo sin destino",
        "fiesta en la cocina con amigos", "estudiar en una biblioteca enorme y silenciosa", "tren hacia la costa",
        "recuperarse de una semana larga", "la escena final de una serie")

    fun moodFromText(s0: String): String {
        val s = s0.lowercase()
        val map = listOf(Regex("gym|gimnas|entren|correr|pesas|cardio") to "gym", Regex("estudi|concentr|trabaj|foco|leer") to "foco", Regex("dormir|relaj|calma|tranquil|chill") to "calma",
            Regex("fiesta|bailar|baile|viernes|perreo") to "fiesta", Regex("trist|llorar|gris|lluvia|bajón|bajon|melanc") to "gris", Regex("nostal|recuerd|antig|infancia") to "nostalgia",
            Regex("energ|subir|motiv|gritos|cantar") to "energia")
        for ((re, m) in map) if (re.containsMatchIn(s)) return m
        return "auto"
    }

    fun link(site: String, title: String, artist: String): String {
        val q = Online.enc("$title $artist".trim())
        return when (site) { "YouTube" -> "https://www.youtube.com/results?search_query=$q"; "Spotify" -> "https://open.spotify.com/search/$q"; else -> "https://soundcloud.com/search?q=$q" }
    }

    /** «createMix»: con la IA (si hay clave) o con el cerebro del móvil. */
    fun create(surprise: Boolean = false, request: String = "", autoplay: Boolean = false, hint: String = "") {
        val pool = Cerebro.pool()
        if (pool.size < 2) { Nova.setBubble("Necesito al menos dos canciones. Súbelas en Biblioteca y lo intentamos."); return }
        if (busy) return
        val m = Momento.moment()
        val scenario = if (surprise) Cerebro.pick(SCENARIOS) else null
        val md = if (surprise) Cerebro.pick(Momento.MOODS.drop(1).map { it.id }) else if (request.isNotEmpty()) moodFromText(request) else "auto"
        val reqN = if (request.isNotEmpty()) " " + Biblio.norm(request) + " " else ""
        val endless = Regex("sin fin|infinit|sin parar|todo el rato|toda la (noche|tarde|manana)").containsMatchIn(reqN)
        // 9.0 · cuánta música, con lo que se ha pedido («una hora», «20 canciones»…): los minutos, a lo que duran las tuyas
        val pide = Pedido.cuanto(request); val media = pool.map { it.duration }.filter { it > 0 }.let { if (it.isEmpty()) 200.0 else it.average() }
        val n = min(if (endless) 25 else pide.canciones ?: pide.minutos?.let { Math.ceil(it * 60 / media).toInt().coerceIn(2, 90) } ?: DE_SERIE, pool.size)
        val my = ++gen
        fun finish(mx0: Cerebro.Mix?, note: String) {
            if (my != gen) return
            var mx = mx0
            if (mx == null) {
                mx = if (request.isNotEmpty()) Cerebro.intentMix(if (hint.isNotEmpty()) "$request $hint" else request, pool, n, m) else Cerebro.localMix(pool, m, md, scenario, n)
                if (request.isNotEmpty()) mx.request = request
                if (note.isNotEmpty()) mx.note = note + (mx.note?.let { " $it" } ?: "")
            }
            if (endless) { mx.endless = true; mx.refill = if (request.isNotEmpty()) mapOf("text" to (if (hint.isNotEmpty()) "$request $hint" else request)) else mapOf("mood" to md); mx.desc = (if (mx.desc.isNotEmpty()) mx.desc + " " else "") + "Sin fin: cuando se vaya acabando, Nova añade más canciones en la misma onda." }
            mix = mx; busy = false
            Inicio.mark()
            if (autoplay) play(0) else Nova.setBubble(mx.greeting.ifEmpty { "Lista: ${mx.name}. Dale a reproducir cuando quieras." })
            Ordenes.afterMix(mx, request)
        }
        if (Ia.ready()) {
            busy = true; thinkingNote = if (request.isNotEmpty()) "Petición: $request" else if (scenario != null) "Tema sorpresa: $scenario" else "Buscando el orden perfecto para este momento."
            Nova.setBubble(if (request.isNotEmpty()) "Marchando: «$request». Déjame buscar en tu biblioteca…" else if (scenario != null) "Tema sorpresa: $scenario. Buscando…" else "Buscando el orden perfecto para este momento…")
            Inicio.mark()
            Ia.mix(pool, m, md, scenario, n, request) { r, err ->
                main.post {
                    if (my != gen) return@post
                    if (err == "cancelled") { busy = false; Inicio.mark(); Nova.setBubble("Vale, lo dejo. ¿Probamos otra cosa?"); return@post }
                    finish(r, if (r == null) (Ia.errorNote(err) + " He hecho la mezcla al azar.") else "")
                }
            }
            return
        }
        finish(null, "")
    }

    fun cancel() { gen++; busy = false; Ia.cancel(); Inicio.mark(); Nova.setBubble("Vale, lo dejo. ¿Probamos otra cosa?") }
    fun again() { val mx = mix ?: return; create(request = mx.request ?: "", surprise = mx.scenario != null && mx.request == null) }

    fun play(i: Int) {
        val mx = mix ?: return
        val t = mx.ids.getOrNull(i)?.let { Lib.byId(it) }
        val talk = if (i == 0) (mx.greeting.ifEmpty { if (t != null) Nova.introFor(t) else "" }).ifEmpty { null } else null
        Nova.mixName = mx.name
        Player.playQueue(mx.ids, i, "mix", talk?.let { it to "saludo" }, mx.intros)
        Player.mixEndless = if (mx.endless) (mx.refill ?: emptyMap<String, Any?>()) else null
    }

    /** «mixRefill»: más canciones en la misma onda antes de que se acabe la cola (nunca las que acaban de sonar). */
    fun refill(): List<String> {
        val e = Player.mixEndless as? Map<*, *> ?: return emptyList()
        if (Player.source != "mix") return emptyList()
        val pool = Cerebro.pool(); if (pool.size < 3) return emptyList()
        val cands: List<String> = try {
            val like = e["like"] as? String; val text = e["text"] as? String
            if (like != null) { val seed = Lib.byId(like) ?: Player.current(); if (seed != null && !seed.net) Cerebro.similarTo(seed, 40).map { it.id } else emptyList() }
            else if (text != null) Cerebro.intentMix(text, pool, 40, Momento.moment()).ids
            else Cerebro.localMix(pool, Momento.moment(), (e["mood"] as? String) ?: "auto", null, 40).ids
        } catch (t: Throwable) { emptyList() }
        val q = Player.queue
        val recent = q.takeLast(min(60, max(8, (pool.size * 0.6).toInt()))).toSet()
        var ids = cands.filter { Lib.byId(it) != null && it !in recent }
        if (ids.size < 3) { val last = q.takeLast(5).toSet(); ids = cands.filter { Lib.byId(it) != null && it !in last } }
        // (9.0 beta 2 · en el orden en que mejor siguen a la última de la cola)
        return Cerebro.enFila(ids.distinct().take(18), q.lastOrNull()?.let { Lib.byId(it) }, 10)
    }
}

// ================================================================ «Para ti hoy»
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
            if (so != null) { val esta = cur?.id == so.id; out.add(Funda("cancion", "Canción del día", Cerebro.nameOf(so), listOf(cara(so)), tono(so), sigue && esta, toca = pon(esta, "Tu canción del día: «${so.title}». ${d.song.why}".trim()) { Player.playQueue(listOf(so.id), 0, "library", suya = false) })) }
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
            out.add(Funda(id, titulo, linea, if (l.size >= 4) cuatro(l) else listOf(cara(l[0])), tono(l[0]), esta && sigue, toca = pon(esta, dice) { Player.playQueue(l.map { it.id }, 0, "library", suya = false) }))
        }
        Cerebro.regreso().let { deTuyas("redescubre", it.titulo, it.linea, it.dice, it.l) }
        deTuyas("nuevas", "Recién llegadas", "Las últimas que añadiste", "Lo último que has traído a Órbita.", Cerebro.newArrivals())
        // 9.0 beta 6 · «Dibuja tu noche» (y, mientras suena, por dónde va)
        val v = Velada; val hora = java.util.Calendar.getInstance(Memoria.tz).get(java.util.Calendar.HOUR_OF_DAY); val rato = if (v.viva) v.rato() else Senda.rato(hora)
        if (v.viva || MezclaDj.tuyas().size >= 8) out.add(dondeNoche(out.map { it.id }, hora, v.viva), Funda(Velada.SRC, if (v.viva) "Tu $rato" else "Dibuja tu $rato", if (v.viva) "Hasta ${v.hasta()}" else "Traza la curva y pongo las canciones", emptyList(), 265f, v.viva && sigue, if (v.viva) v.va().toFloat() else -1f, false) { Ventanas.open(Velada.VENTANA) })
        return out
    }
    /** El sitio de «Dibuja tu noche» entre las fundas [ids]: desde que cae la tarde y mientras suena, la segunda (detrás de lo que se esté mezclando); el resto del día, tras la canción del día. */
    fun dondeNoche(ids: List<String>, hora: Int, viva: Boolean): Int {
        val haciendo = if (ids.firstOrNull() == "sesion" || ids.firstOrNull() == "remix") 1 else 0
        return if (viva || hora >= 18 || hora < 3) min(ids.size, 1 + haciendo) else ids.indexOf("cancion").let { if (it < 0) ids.size else it + 1 }
    }

    /** «18 canciones, 1 h 4 min». */
    fun cuantas(l: List<Track>): String = "${l.size} ${if (l.size == 1) "canción" else "canciones"}, ${Cerebro.fmtLong(l.sumOf { it.duration })}"
    private fun cuatro(l: List<Track>): List<JSONObject> = if (l.size >= 4) l.take(4).map { Inicio.cover(it) } else listOf(Inicio.cover(l.firstOrNull()))
}
