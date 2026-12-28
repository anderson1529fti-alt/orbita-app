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
    /** Lo que ya se nota solo («Siguiente.», «Pausa.»): lo contesta escrito, sin decirlo en voz alta. */
    fun corto(text: String) { val a = aparte; if (a != null) { a(text); return }; chatAdd("nova", text); Nova.setBubble(text, Nova.name()) }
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
        main.postDelayed({ if (Charla.idle() && Libreta.idle() && Cumple.idle() || tries >= 20) go(text, false) else afterIdle(text, tries + 1) }, if (tries == 0) 1400L else 500L)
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

    /** [viaBrain]: lo manda su cerebro. [otra]: ya se ha mirado si nombraba canciones para juntarlas, y no. */
    private fun go(raw: String, viaBrain: Boolean, otra: Boolean = false) {
        val t = Player.oye()
        var q = Biblio.norm(raw)
        val me = Biblio.norm(Nova.name())
        q = q.replace(Regex("^(oye |hey |ey |hola |venga )?(" + (if (me.isNotEmpty()) Regex.escape(me) + "|" else "") + "nova|dj)( |$)"), "").replace(Regex("^(por favor |porfa )|( por favor| porfa)$"), "").trim()
        val clean = raw.replace(Regex("^\\s*((oye|hey|ey|hola|venga)[\\s,]+)?(" + Regex.escape(Nova.name()) + "|nova|dj)[\\s,:]+", RegexOption.IGNORE_CASE), "").trim().ifEmpty { raw }
        if (!viaBrain && !otra) {
            if (Charla.offer(q)) return
            Libreta.oye(q, clean)
            // 9.0 · «haz un remix de Gasolina», «un mashup de X y Y», «mezcla X con Y»: con esas ya puestas
            Entiende.junta(q)?.let { if (Cumple.junta(it, clean) { go(raw, false, true) }) return }
            // («canciones como Gasolina», «más como esta», «una mezcla con Gasolina»)
            Entiende.parecido(q)?.let { Cumple.parecido(it, clean, q) { go(raw, false, true) }; return }
        }
        if (!viaBrain && Charla.follow(q)) return
        if (q.isEmpty()) { if (Regex("^[\\s¡!,.]*(hola|buenas|buenos)", RegexOption.IGNORE_CASE).containsMatchIn(raw)) Charla.chat("c_saludo") else say("Dime, te escucho."); return }
        fun iss(re: String) = Regex(re).containsMatchIn(q)
        if (Alarma.command(q)) { Libreta.cumplido(); return }
        // 9.0 beta 3 · lo que recuerda: «¿qué escuchaba en verano?», «pon lo de ayer», «¿cuántas veces he puesto esta?», «esto es el coche»…
        if (Libreta.command(q)) return
        // 7.0 beta 4 · tu nombre y lo que le cuentas («me llamo…», «recuerda que…», «vivo en…»): «Lo que sé de ti»
        if (Saber.command(q, raw)) return
        // 9.0 beta 2 · «salta al estribillo», «otra vez el coro», «ponme el estribillo de Bailando»
        Estribillo.pide(q)?.let { if (alEstribillo(it, iss("estribillo"))) return }
        // 9.0 · las órdenes de todos los días, dichas como las dice cualquiera (Entiende las lee; Cumple las hace)
        Entiende.lee(q)?.let { Cumple.orden(it, clean); return }
        if (iss("(resumen|como ha ido|que tal ha ido) (de )?(mi|la|esta) semana")) { say(Recuerdos.weekSummary().ifEmpty { "Esta semana aún has escuchado poco para hacer un resumen." }); return }
        // 9.0 · «hazme una mezcla de DJ», «una sesión»: su hoja, con las que propone
        if (iss("^(hazme |haz |ponme |pon |prepara(me)? |quiero |abre )?(la |una )?((mezcla|sesion) (de|como) (un |una )?dj|mezcla dj|sesion)$")) { Libreta.cumplido(); say("Mira estas: creo que casan muy bien."); Ventanas.open("mezcladj"); return }
        if (iss("(mas (como|parecidas a|parecido a) esta|algo parecido|parecidas a esta|mas de este (estilo|rollo|tipo))")) { Cerebro.moreLikeThis(); return }
        if (t != null && iss("^(un poco |algo )?mas (movida|movido|animada|animado|marcha|ritmo|energia|cana|canera|fuerte|rapida|rapido)$|^sube (el|ese) ritmo$|^venga arriba$")) { refineEnergy(+1); return }
        if (t != null && iss("^(un poco |algo )?mas (tranquila|tranquilo|suave|calmada|lenta|lento|relajada|relajado|chill)$|^baja (el|ese) ritmo$|^relaja(nos|te)?$")) { refineEnergy(-1); return }
        if (iss("por ?que (has puesto|pusiste|me pones|suena|elegiste|esta)") || iss("^por ?que$")) { explainPick(t); return }
        val ab = Regex("^(quien es|quienes son|hablame (de|del artista|sobre)|cuentame (algo )?(de|del artista|sobre)|que sabes de|dime algo (de|del artista|sobre))( (.+))?$").find(q)
        if (ab != null || iss("^(hablame del artista|quien es el artista|cuentame algo del artista)$")) {
            val who = ab?.groupValues?.getOrNull(7)?.takeIf { it.isNotEmpty() && !Regex("^(este|esta|ese|esa|el|ella|el artista|la artista|el cantante|la cantante|el grupo|la banda|este (grupo|artista|cantante)|esta (banda|artista|cantante)|quien canta)$").matches(it) }
            Libreta.cumplido(); aboutArtist(who ?: t?.artist); return
        }
        if (iss("(^| )(que tiempo hace|que tal (hace|el tiempo)|va a llover|esta lloviendo|como esta el tiempo|que clima hace)")) { Libreta.cumplido(); tellWeather(); return }
        // 9.0 · «quiero cantar esta»: a cantarla; «karaoke», a su apartado, con la que suena ya en el escenario (antes, las dos abrían la letra)
        if (iss("^((quiero|voy a|vamos a|dejame) cantar(la)?( esta| la que suena)?|(pon |ponme )?(esta |la que suena )(en |con )?(el )?karaoke|(el )?karaoke (de|con) (esta|la que suena))( cancion)?$")) { Libreta.cumplido(); if (t != null && Karaoke.usable(t)) Karaoke.open(t) else Nativo.go("karaoke"); return }
        if (iss("(^| )karaoke( |$)")) { Libreta.cumplido(); Nativo.go("karaoke"); return }
        if (iss("visualizador|^(pon )?(el )?visual$")) { VizCtl.openFull(); return }
        if (iss("(resumen|repaso) (de mi|del|de este|de tu|de todo el) ano|(mi|tu) ano en orbita|(^| )wrapped$|que (he|e) escuchado este ano")) { Libreta.cumplido(); Recap.open(0); return }
        if (iss("(recomienda(me|s)?|que me recomiendas|alguna recomendacion|sugiereme|descubreme (algo|canciones|musica)|(canciones?|algo) nuev[oa]s? (de internet )?que me (puedan? )?gust)")) { Libreta.cumplido(); Recos.ask(); return }
        if (Recuerdos.command(q, raw)) return
        val sin = Regex("^(?:no quiero )?(?:nada (?:mas )?de|sin|menos|quita(?:me)?) (.+)$").find(q)
        if (sin != null && t != null && fuera(Entiende.comoLoDijo(clean, sin.groupValues[1]))) return
        // 9.0 · «pon Gasolina», «quiero oír a Queen», «mi lista del gimnasio»: lo que nombra, si lo tienes; y si no nombra nada, una mezcla o la charla
        fun loDemas() { if (viaBrain || !Charla.route(raw, q, clean)) mixFromChat(clean) }
        if (viaBrain || !Cumple.nombra(raw, q, clean, ::loDemas)) loDemas()
    }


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
            corto(if (p.otra) "Otra vez el estribillo." else "Al estribillo.")
        }
        val a = Analizador.get(t); if (a?.coro != null) { ve(a, p); return true }
        if (espera?.first == t.id) { espera = t.id to p; say("Ya casi: la estoy escuchando."); return true }
        // (aún no la ha escuchado, o fue antes de saber de estribillos: la escucha ahora y va)
        say("Dame un momento, que la escucho entera y te llevo."); val sonaba = Player.current()?.id; espera = t.id to p
        Analizador.schedule(t); Analizador.after { val q = espera; if (q?.first == t.id) { espera = null; if (Player.current()?.id == sonaba) ve(Analizador.get(t), q.second) } }
        return true
    }

    /** «Sin Estopa», «nada de reguetón», «quita la salsa»: fuera de lo que viene. false: no es nadie ni ningún estilo de los que conoce, o no viene nada más. */
    private fun fuera(name: String): Boolean {
        val k = Biblio.norm(name).replace(Regex("^(el|la|los|las) "), ""); val up = Player.queue.drop(Player.qi + 1); if (k.length < 3 || up.isEmpty() || Previa.manda()) return false
        val deEl = up.filter { id -> val x = Lib.byId(id); x != null && Biblio.artistKey(x.artist).let { it.isNotEmpty() && (it == k || it.contains(k)) } }
        val g = Cerebro.genreOf(k); val suyas = Cerebro.estilosTuyos()[Hallar.llana(k)]; if (deEl.isEmpty() && g == null && suyas == null) return false
        // (cómo se llama: el artista, como está escrito; el estilo, como lo ha dicho)
        val de = if (deEl.isNotEmpty()) Lib.byId(deEl[0])!!.artist else name; val clave = if (deEl.isNotEmpty()) Biblio.artistKey(de) else ""
        fun es(id: String): Boolean = Lib.byId(id)?.let { t -> if (clave.isNotEmpty()) Biblio.artistKey(t.artist).let { it == clave || it.contains(k) } else g != null && g in Cerebro.trackGenres(t) || suyas?.contains(id) == true } == true
        val hit = up.filter { es(it) }; if (hit.isEmpty()) { say("De lo que viene, nada es de $de."); return true }
        var rest = up.filter { it !in hit }
        if (Player.source == "radio" && rest.size < 4) rest = rest + Cerebro.radioNext(Player.current(), 12).filter { it !in up && !es(it) }.take(6)
        if (rest.isEmpty()) return false
        say("Quito ${if (hit.size == 1) "la canción" else "las ${hit.size} canciones"} de $de que ${if (hit.size == 1) "venía" else "venían"}.")
        Player.replaceAhead(rest)
        return true
    }
}
