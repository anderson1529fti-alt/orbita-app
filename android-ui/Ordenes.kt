package __PACKAGE__

import android.os.Handler
import android.os.Looper
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

/**
 * Fase 4, parte 2 · Lo que le pides a Nova (escrito o hablado): «sáltate esta», «más movida», «¿quién canta?»,
 * «apágate en media hora», «algo para entrenar»… (lo de «novaRun» de la parte web). Lo que no es una orden conocida
 * se lo pasa a su cerebro (el de comprensión, ya en Android) y, si no, se convierte en una mezcla.
 */
object Ordenes {
    /** Lo escrito en la caja de «Ahora» (lo que se manda). */
    var draft = ""
    /** Las ideas que ofrece Nova después de contestar (las que salen bajo la caja). */
    var chips: List<String> = emptyList()

    // ---------------------------------------------------------------- la conversación (se guarda: «chat»)
    fun log(): List<Map<String, Any?>> = Json.list(Prefs.get("chat"))?.mapNotNull { Json.obj(it) } ?: emptyList()
    fun chatAdd(who: String, text: String) {
        if (text.isEmpty()) return
        val l = log().toMutableList(); l.add(linkedMapOf("who" to who, "text" to text.take(600), "ts" to System.currentTimeMillis()))
        Prefs.set("chat", l.takeLast(80))
        Nativo.onChat()
    }

    /** «novaSay»: lo dice con su voz (no con tus grabaciones) y queda en la conversación. */
    fun say(text: String) { val a = aparte; if (a != null) { a(text); return }; chatAdd("nova", text); Nova.djTalk(text, "test", forceTTS = true) }
    /** Quien se queda con lo que contesta, en vez de la conversación (lo que se le cuenta desde «Lo que sé de ti»). */
    var aparte: ((String) -> Unit)? = null

    /** «novaCommand»: lo que se escribió o se dijo. */
    fun run(raw: String) {
        chatAdd("me", raw)
        try { Saber.note(raw) } catch (ignored: Throwable) { }
        draft = ""
        // 7.0 beta 4 · dos cosas a la vez («sube el volumen y pasa a la siguiente»): una y, cuando acaba, la otra
        val two = split(raw)
        if (two != null) { go(two.first, false); afterIdle(two.second, 0) } else go(raw, false)
        Inicio.mark()
    }

    private val main = Handler(Looper.getMainLooper())
    private fun afterIdle(text: String, tries: Int) {
        main.postDelayed({ if (Charla.idle() && Libreta.idle() || tries >= 20) go(text, false) else afterIdle(text, tries + 1) }, if (tries == 0) 1400L else 500L)
    }
    /** Lo que empieza como una orden («pon», «sube», «salta»…). */
    private val VERB = Regex("^(pon|ponme|ponnos|pones|sube|subele|subelo|baja|bajale|bajalo|salta|saltate|saltala|pasa|pasala|pasale|para|parala|pausa|pausala|quita|quitala|apaga|apagate|duermete|dime|cuentame|hazme|haz|abre|guarda|guardala|repite|repitela|vuelve|recuerda|recuerdame|avisame|despiertame|cambia|cambiala|siguiente|anterior|dale|reproduce|activa|ensename|muestrame|enseña|busca|añade|anade|olvida|no me pongas)( |$)")
    /** «Haz esto y luego aquello»: las dos partes, si las dos son órdenes (si no, es una sola cosa: «pon rock y pop»). */
    fun split(raw: String): Pair<String, String>? {
        for (sep in SEP.findAll(raw)) {
            val a = raw.substring(0, sep.range.first).trim(); val b = raw.substring(sep.range.last + 1).trim()
            if (a.isEmpty() || b.isEmpty()) continue
            val qa = Biblio.norm(a).replace(Regex("^((oye|hey|venga|porfa|por favor) )?((nova|dj) )?"), ""); val qb = Biblio.norm(b)
            if (VERB.containsMatchIn(qa) && VERB.containsMatchIn(qb)) return a to b
        }
        return null
    }
    private val SEP = Regex("\\s*[,;.]\\s*(?:y\\s+)?(?:(?:luego|después|despues|también|tambien|además|ademas)\\s+)?|\\s+y\\s+(?:(?:luego|después|despues|también|tambien|además|ademas)\\s+)?|\\s+(?:luego|después|despues)\\s+", RegexOption.IGNORE_CASE)

    /** Lo que llega del micrófono (lo entendido y sus otras formas). */
    fun fromVoice(text: String, alts: List<String>, code: String) {
        val quien = Oido.quien; Oido.quien = null
        // (lo que ha fallado lo dice su propia hoja, con «Otra vez»; si no ha llegado ni a escuchar, un aviso)
        if (text.isBlank()) { if (code == "norec") Nativo.toast("El reconocimiento de voz de este móvil no responde.") else if (code == "denied") Nativo.toast("Sin permiso para el micrófono no puedo escucharte."); return }
        if (quien != null) quien(text) else run(text)
    }

    /** 9.0 · Una mezcla pedida desde su hoja: queda en la conversación y en lo que recuerda, como si se le hubiera dicho; suena cuando se le dé. */
    fun encarga(texto: String) {
        chatAdd("me", texto); Libreta.oye(Biblio.norm(texto), texto); Libreta.cumplido()
        Charla.offer = null; Charla.ctxMix(texto, ""); Mezclas.create(request = texto)
    }

    /** 9.0 beta 3 · Lo que le pediste otro día, otra vez (sin apuntarlo de nuevo: lo de ahora fue «pon lo que te pedí»). */
    fun repite(texto: String) = go(texto, false)

    private fun go(raw: String, viaBrain: Boolean) {
        val t = Player.oye(); val playing = t != null && Player.oyendo()
        var q = Biblio.norm(raw)
        val me = Biblio.norm(Nova.name())
        q = q.replace(Regex("^(oye |hey |ey |hola |venga )?(" + (if (me.isNotEmpty()) Regex.escape(me) + "|" else "") + "nova|dj)( |$)"), "").replace(Regex("^(por favor |porfa )|( por favor| porfa)$"), "").trim()
        val clean = raw.replace(Regex("^\\s*((oye|hey|ey|hola|venga)[\\s,]+)?(" + Regex.escape(Nova.name()) + "|nova|dj)[\\s,:]+", RegexOption.IGNORE_CASE), "").trim().ifEmpty { raw }
        if (!viaBrain && Charla.offer(q)) return
        if (!viaBrain) Libreta.oye(q, clean)
        if (!viaBrain && Charla.follow(q)) return
        if (q.isEmpty()) { if (Regex("^[\\s¡!,.]*(hola|buenas|buenos)", RegexOption.IGNORE_CASE).containsMatchIn(raw)) Charla.chat("c_saludo") else say("Dime, te escucho."); return }
        fun iss(re: String) = Regex(re).containsMatchIn(q)
        if (Alarma.command(q)) { Libreta.cumplido(); return }
        // 9.0 beta 3 · lo que recuerda: «¿qué escuchaba en verano?», «pon lo de ayer», «¿cuántas veces he puesto esta?», «esto es el coche»…
        if (Libreta.command(q)) return
        // 7.0 beta 4 · tu nombre y lo que le cuentas («me llamo…», «recuerda que…», «vivo en…»): «Lo que sé de ti»
        if (Saber.command(q, raw)) return
        if (iss("^(ayuda|que puedes hacer|que sabes hacer|que te puedo pedir)$")) { say("Puedes pedirme cosas como: más movida, más tranquila, sáltate esta, salta al estribillo, ¿por qué esta?, más como esta, ¿quién canta?, háblame del artista, apágate en treinta minutos, o una mezcla: algo para entrenar. Y enseñarme lo que te gusta: no me pongas reguetón por la mañana, me encanta el rap, cada noche ponme algo tranquilo, ¿qué recuerdas de mí?" + if (Charla.usable()) " Y con mi cerebro nuevo entiendo también lo que me digas con tus palabras." else ""); return }
        if (iss("(resumen|como ha ido|que tal ha ido) (de )?(mi|la|esta) semana")) { say(Recuerdos.weekSummary().ifEmpty { "Esta semana aún has escuchado poco para hacer un resumen." }); return }
        if (iss("^(que hora es|dime la hora)$")) { val c = Calendar.getInstance(); say("Son las ${c.get(Calendar.HOUR_OF_DAY)} y ${Momento.pad(c.get(Calendar.MINUTE))}."); return }
        if (iss("^(pausa|pausala|para(la)?|deten(la|te)?|stop|silencio|calla(te)?|pon pausa|quita la musica)$")) { if (playing) Player.fadePause(); Nova.setBubble("Pausa.", Nova.name()); return }
        if (iss("^(sigue|continua|reanuda|play|dale|reproduce|pon (la )?musica|vuelve a poner(la)?)$")) { if (t != null) Player.resume() else { Libreta.cumplido(); Mezclas.create(surprise = true, autoplay = true) }; return }
        // 9.0 · «hazme una mezcla de DJ», «una sesión»: su hoja, con las que propone
        if (iss("^(hazme |haz |ponme |pon |prepara(me)? |quiero |abre )?(la |una )?((mezcla|sesion) (de|como) (un |una )?dj|mezcla dj|sesion)$")) { Libreta.cumplido(); say("Mira estas: creo que casan muy bien."); Ventanas.open("mezcladj"); return }
        if (iss("^(siguiente|la siguiente|pasa(la)?|salta(la)?|saltate (esta|esa)|saltatela|otra|otra cancion|cambia(la)?|cambia de cancion|next|no me gusta( esta| nada)?)$")) { if (t != null) { Nova.setBubble("Siguiente.", Nova.name()); Player.next(false) }; return }
        // 9.0 beta 2 · «salta al estribillo», «otra vez el coro», «ponme el estribillo de Bailando»
        Estribillo.pide(q)?.let { if (alEstribillo(it, iss("estribillo"))) return }
        if (iss("^(anterior|la anterior|atras|vuelve atras|la de antes|pon la (de antes|anterior))$")) { if (t != null) Player.prev(); return }
        if (iss("^(sube( el)? volumen|subele|mas alto|mas volumen|sube)$")) { Nativo.volumeStep(+1); return }
        if (iss("^(baja( el)? volumen|bajale|mas bajo|mas flojo|menos volumen|baja)$")) { Nativo.volumeStep(-1); return }
        if (iss("^(me gusta( esta| mucho)?|me encanta( esta)?|guarda(la)?( en favoritas)?|a favoritas|favorita|like)$")) { if (t != null && !t.net) { if (!Biblio.liked(t)) Biblio.like(t.id); say(Cerebro.pickFresh(listOf("Guardada en tus favoritas.", "Apuntada: favorita.", "Hecho, a favoritas."))) }; return }
        if (iss("(no me (la )?pongas mas|no (la )?quiero (volver a )?oir( mas)?|odio esta|quita(la)? para siempre|no la pongas mas)")) { if (t != null) Cerebro.banTrack(t); return }
        if (iss("(mas (como|parecidas a|parecido a) esta|algo parecido|parecidas a esta|mas de este (estilo|rollo|tipo))")) { Cerebro.moreLikeThis(); return }
        if (t != null && iss("^(un poco |algo )?mas (movida|movido|animada|animado|marcha|ritmo|energia|cana|canera|fuerte|rapida|rapido)$|^sube (el|ese) ritmo$|^venga arriba$")) { refineEnergy(+1); return }
        if (t != null && iss("^(un poco |algo )?mas (tranquila|tranquilo|suave|calmada|lenta|lento|relajada|relajado|chill)$|^baja (el|ese) ritmo$|^relaja(nos|te)?$")) { refineEnergy(-1); return }
        if (iss("(que (cancion )?(suena|es esta|esta sonando|estoy escuchando)|como se llama (esta|la cancion)|quien canta( esta)?)")) {
            if (t == null) { say("Ahora mismo no suena nada."); return }
            val f = if (!t.net) Cerebro.cachedFact(t.artist) else null
            say("Suena ${Cerebro.nameOf(t)}." + (if (f != null) " " + Online.shortFact(f) else "")); return
        }
        if (iss("por ?que (has puesto|pusiste|me pones|suena|elegiste|esta)") || iss("^por ?que$")) { explainPick(t); return }
        val ab = Regex("^(quien es|quienes son|hablame (de|del artista|sobre)|cuentame (algo )?(de|del artista|sobre)|que sabes de|dime algo (de|del artista|sobre))( (.+))?$").find(q)
        if (ab != null || iss("^(hablame del artista|quien es el artista|cuentame algo del artista)$")) {
            val who = ab?.groupValues?.getOrNull(7)?.takeIf { it.isNotEmpty() && !Regex("^(este|esta|ese|esa|el|ella|el artista|la artista|el cantante|la cantante|el grupo|la banda|este (grupo|artista|cantante)|esta (banda|artista|cantante)|quien canta)$").matches(it) }
            Libreta.cumplido(); aboutArtist(who ?: t?.artist); return
        }
        if (iss("^(pon |activa |quiero )?(el )?modo radio$|^(pon )?(la )?radio$")) { Libreta.cumplido(); if (!Radio.on) Nova.radioButton(); return }
        if (iss("(^| )(que tiempo hace|que tal (hace|el tiempo)|va a llover|esta lloviendo|como esta el tiempo|que clima hace)")) { Libreta.cumplido(); tellWeather(); return }
        val sl = Regex("(apaga(te)?|duerme(te)?|parate|temporizador|me voy a dormir|a dormir).*?(\\d+|media|una|dos) ?(min|minutos|hora|horas)").find(q)
        if (sl != null) {
            val g4 = sl.groupValues[4]; val g5 = sl.groupValues[5]
            val n = when (g4) { "media" -> 30; "una" -> 1; "dos" -> 2; else -> g4.toIntOrNull() ?: 0 }
            val mins = if (g5.contains("hora")) (if (g4 == "media") 30 else n * 60) else n
            if (mins in 1..600) { Libreta.cumplido(); Player.setSleep(mins.toString()); say("Vale, me apago en ${if (mins >= 60) (if (mins / 60.0 == 1.0) "una hora" else "${trimNum(mins / 60.0)} horas") else "$mins minutos"}.") }
            return
        }
        if (iss("(al (acabar|terminar)|cuando (acabe|termine)) (esta|la cancion)")) { Player.setSleep("track"); return }
        if (iss("^(pon |ensename |muestrame |abre )?(la )?letra$")) { if (t != null) { Ventanas.open("np"); Ventanas.lyOn = true }; return }
        // 9.0 · «quiero cantar esta»: a cantarla; «karaoke», a su apartado, con la que suena ya en el escenario (antes, las dos abrían la letra)
        if (iss("^((quiero|voy a|vamos a|dejame) cantar(la)?( esta| la que suena)?|(pon |ponme )?(esta |la que suena )(en |con )?(el )?karaoke|(el )?karaoke (de|con) (esta|la que suena))( cancion)?$")) { Libreta.cumplido(); if (t != null && Karaoke.usable(t)) Karaoke.open(t) else Nativo.go("karaoke"); return }
        if (iss("(^| )karaoke( |$)")) { Libreta.cumplido(); Nativo.go("karaoke"); return }
        if (iss("visualizador|^(pon )?(el )?visual$")) { VizCtl.openFull(); return }
        if (iss("(resumen|repaso) (de mi|del|de este|de tu|de todo el) ano|(mi|tu) ano en orbita|(^| )wrapped$|que (he|e) escuchado este ano")) { Libreta.cumplido(); Recap.open(0); return }
        if (iss("^(pon |ponme |reproduce |quiero (oir|escuchar) )?(todas (mis|las) canciones|toda mi (musica|biblioteca)|todo mi orbita|todo orbita)( sin repetir)?$|^(ponlas|ponmelas|reproducelas) todas$|^(pon|reproduce|ponme) todas( sin repetir)?$")) { Libreta.cumplido(); Todo.startAll(); return }
        if (iss("(recomienda(me|s)?|que me recomiendas|alguna recomendacion|sugiereme|descubreme (algo|canciones|musica)|(canciones?|algo) nuev[oa]s? (de internet )?que me (puedan? )?gust)")) { Libreta.cumplido(); Recos.ask(); return }
        if (Recuerdos.command(q, raw)) return
        val qn = Regex("^(despues|luego|a continuacion) pon (.+)$|^pon (.+) (despues|luego|a continuacion|la siguiente)$").find(q)
        if (qn != null && t != null) { queueNextByName(qn.groupValues[2].ifEmpty { qn.groupValues[3] }); return }
        val less = Regex("^(nada (mas )?de|sin|menos|quita(me)?) (.+)$").find(q)
        if (less != null && t != null && removeArtistFromQueue(less.groupValues[4])) return
        if (!viaBrain && Charla.route(raw, q, clean)) return
        mixFromChat(clean)
    }

    private fun trimNum(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    /** Lo que el cerebro entendió y manda hacer como si se hubiera pedido así. */
    fun runAsBrain(text: String) = go(text, true)

    fun mixFromChat(clean: String, hint: String = "") {
        Charla.offer = null; Charla.ctxMix(clean, hint); Libreta.cumplido()
        Mezclas.create(request = clean, autoplay = true, hint = hint)
    }

    /** Lo que Nova cuenta en la conversación al tener lista una mezcla pedida. */
    fun afterMix(mx: Cerebro.Mix, request: String) {
        if (request.isEmpty() || mx.request != request || mx.ids.isEmpty()) return
        chatAdd("nova", "He preparado «${mx.name}»: ${mx.ids.size} canciones, empezando por ${Lib.byId(mx.ids[0])?.title ?: "la primera"}." + (mx.note?.let { " $it" } ?: ""))
    }

    fun refineEnergy(dir: Int) {
        val t = Player.current(); val v = Cerebro.vec(t)
        val base = Cerebro.target ?: (v?.get(0) ?: 0.5)
        Cerebro.target = max(0.05, min(0.95, base + dir * 0.22))
        val keep = Player.queue.take(Player.qi + 1)
        val exclude = (Biblio.history().take(10) + keep.takeLast(30)).toSet()
        var ids = Cerebro.detras(Cerebro.pool(), t, 10, Cerebro.target, exclude, 0.3, 4.5)
        if (ids.size < 3) ids = Cerebro.detras(Cerebro.pool(), t, 10, Cerebro.target, strength = 4.5)
        if (ids.isEmpty()) { say("No tengo más canciones para cambiar el ritmo."); return }
        Player.replaceAhead(ids); if (Player.source != "radio") Player.setSource("mix")
        val nx = Lib.byId(ids[0])!!
        say(if (dir > 0) Cerebro.pickFresh(listOf("Subimos el ritmo. Lo siguiente: ${nx.title}.", "Marchando algo con más energía, empezando por ${nx.title}.", "Vale, vamos a por más marcha."))
            else Cerebro.pickFresh(listOf("Bajamos revoluciones. Lo siguiente: ${nx.title}.", "Algo más tranquilo, empezando por ${nx.title}.", "Vale, nos relajamos un poco.")))
    }

    fun explainPick(t: Track?) {
        if (t == null) { say("Ahora mismo no suena nada."); return }
        if (t.net) { say(if (t.kind == "radio") "Es una radio que elegiste tú: ${t.title}." else "Es un avance que pusiste tú desde Buscar."); return }
        val r = ArrayList<String>(); val prv = Player.queue.getOrNull(Player.qi - 1)?.let { Lib.byId(it) }
        val mx = Mezclas.mix
        if (mx?.request != null && Player.source == "mix") r.add("me pediste «${mx.request}»")
        if (Biblio.liked(t)) r.add("es una de tus favoritas")
        if (prv != null && Cerebro.transScore(prv.id, t.id) > 0.3) r.add("después de ${prv.title} sueles escucharla")
        val hs = t.hours
        if (hs != null && hs.size == 24) { val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); val tot = hs.sum(); if (tot >= 3 && hs[h] / tot > 0.2) r.add("a esta hora sueles ponerla") }
        if (Biblio.plays(t) <= 1 && !t.demo) r.add("es nueva para ti y quería que la probaras")
        val v = Cerebro.vec(t); val tg = Cerebro.target
        if (v != null && tg != null && kotlin.math.abs(v[0] - tg) < 0.12) r.add("tiene justo la energía que llevamos")
        val a = Analizador.get(t); val pa = Analizador.get(prv)
        if (a != null && pa != null && a.bpm != 0.0 && pa.bpm != 0.0 && a.conf >= 2 && pa.conf >= 2 && kotlin.math.abs(a.bpm / pa.bpm - 1) < 0.06) r.add("su ritmo, ${Math.round(a.bpm)} pulsaciones por minuto, encaja con la anterior para mezclarlas")
        if (pa != null && Mezcla.keyCompat(Mezcla.anaKey(pa), Mezcla.anaKey(a)) >= 0.85) r.add(if (Mezcla.anaKey(pa) == Mezcla.anaKey(a)) "está en ${Mezcla.keyName(Mezcla.anaKey(a))}, el mismo tono que la anterior, y se mezclan sin chocar" else "su tono, ${Mezcla.keyName(Mezcla.anaKey(a))}, pega con el de la anterior")
        if (Biblio.plays(t) >= 3 && Cerebro.pSkip(t, Cerebro.ctx(prv)) < 0.25) r.add("casi nunca la saltas")
        if (r.isEmpty()) r.add(if (Player.source == "radio") "en modo radio voy probando cosas para conocerte mejor" else "va en la lista que estás escuchando")
        say("La he puesto porque ${Cerebro.listES(r.take(3))}.")
    }

    fun aboutArtist(name: String?) {
        if (name.isNullOrEmpty()) { say("¿De qué artista? Pon una canción suya o dime su nombre."); return }
        if (!Online.on()) { say("Para contarte cosas de los artistas necesito internet."); return }
        Nova.setBubble("Buscando a $name…", Nova.name())
        Online.artistFact(name) { f -> say(if (f != null) Json.s(f["text"]).replace(Regex("\\s*\\([^)]*\\)"), "").replace(Regex("\\s+"), " ") else "No he encontrado nada fiable sobre $name.") }
    }

    fun tellWeather() {
        if (Prefs.get("city") == null) { say("Dime tu ciudad en Ajustes, en mi apartado, y te digo qué tiempo hace."); return }
        Online.loadWeather(false) { w -> say(if (w != null) Online.weatherLine().trim() else "No he podido mirar el tiempo. ¿Tienes internet?") }
    }

    /** La canción tuya que se llama así (o casi). */
    private fun porNombre(name: String): Track? {
        val todo = Biblio.norm(name); val k = todo.replace(Regex("^(la |el |una |la cancion |cancion )"), ""); val pl = Cerebro.pool()
        return pl.firstOrNull { Biblio.norm(it.title) == todo } ?: pl.firstOrNull { Biblio.norm(it.title) == k } ?: pl.firstOrNull { k.isNotEmpty() && Biblio.norm(it.title).contains(k) } ?: pl.firstOrNull { k.contains(Biblio.norm(it.title)) && Biblio.norm(it.title).length > 3 }
    }

    /** La canción que está escuchando entera para poder ir a su estribillo, y lo último que se le ha pedido de ella. */
    private var espera: Pair<String, Estribillo.Pide>? = null
    /** 9.0 beta 2 · «Salta al estribillo»: el de la que suena o el de otra tuya. false: no era eso («el coro de los esclavos»; [claro], ha dicho «estribillo»). */
    private fun alEstribillo(p: Estribillo.Pide, claro: Boolean): Boolean {
        val t = if (p.de.isEmpty()) Player.oye() else porNombre(p.de)
        if (t == null) { if (p.de.isNotEmpty() && !claro) return false; say(if (p.de.isEmpty()) "Ahora mismo no suena nada." else "No encuentro «${p.de}» en tu música."); return true }
        if (t.net) { say("De lo que suena por internet no sé dónde está el estribillo: solo de las canciones de tu móvil."); return true }
        if (p.de.isEmpty() && Previa.manda()) { say("En mitad de una mezcla no salto: se perdería la unión."); return true }
        fun ve(a: Mezcla.Ana?, p: Estribillo.Pide) {
            val suena = Player.current()?.id == t.id; val s = a?.coro?.let { Estribillo.momento(it, if (suena) Player.position() else -1.0, p.otra) }
            if (s == null) { say(Cerebro.pickFresh(listOf("En «${Remix.spokenTitle(t.title)}» no encuentro un estribillo claro.", "No me sale un estribillo que se repita en «${Remix.spokenTitle(t.title)}».", "Esta no tiene un estribillo claro: no sé adónde saltar."))); return }
            if (suena) { Player.seek(s, p.otra); if (!Player.playing) Player.resume() } else if (Player.current() == null) Player.playQueue(listOf(t.id), at = s) else { Player.playNext(t.id); Player.jumpTo(Player.qi + 1, s) }
            Nova.setBubble(if (p.otra) "Otra vez el estribillo." else "Al estribillo.", Nova.name())
        }
        val a = Analizador.get(t); if (a?.coro != null) { ve(a, p); return true }
        if (espera?.first == t.id) { espera = t.id to p; say("Ya casi: la estoy escuchando."); return true }
        // (aún no la ha escuchado, o fue antes de saber de estribillos: la escucha ahora y va)
        say("Dame un momento, que la escucho entera y te llevo."); val sonaba = Player.current()?.id; espera = t.id to p
        Analizador.schedule(t); Analizador.after { val q = espera; if (q?.first == t.id) { espera = null; if (Player.current()?.id == sonaba) ve(Analizador.get(t), q.second) } }
        return true
    }

    fun queueNextByName(name: String) {
        val tr = porNombre(name)
        if (tr == null) { say("No encuentro «$name» en tu música."); return }
        Player.playNext(tr.id)
        say("Hecho: después suena ${tr.title}.")
    }

    fun removeArtistFromQueue(name: String): Boolean {
        val k = Biblio.norm(name); if (k.length < 3) return false
        val up = Player.queue.drop(Player.qi + 1)
        val hit = up.filter { id -> val x = Lib.byId(id); x != null && Biblio.artistKey(x.artist).isNotEmpty() && (Biblio.artistKey(x.artist) == k || Biblio.artistKey(x.artist).contains(k)) }
        if (hit.isEmpty()) return false
        val artist = Lib.byId(hit[0])!!.artist
        var rest = up.filter { it !in hit }
        if (Player.source == "radio" && rest.size < 4) rest = rest + Cerebro.radioNext(Player.current(), 6).filter { id -> Lib.byId(id)?.let { Biblio.artistKey(it.artist) != Biblio.artistKey(artist) } == true }
        Player.replaceAhead(rest)
        say("Quito ${if (hit.size == 1) "la canción" else "las ${hit.size} canciones"} de $artist que ${if (hit.size == 1) "venía" else "venían"}.")
        return true
    }
}
