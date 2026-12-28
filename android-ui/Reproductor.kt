package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Fase 4, parte 2 · El reproductor (lo de «Playback», «naSyncNext» y compañía de la parte web), entero en Android.
 * Las canciones las toca el motor de siempre ([NovaCore]) con la cola entera y las mezclas planeadas aquí (también con
 * la pantalla apagada); los cambios a mano, pausar y seguir se hacen también en el motor, con un fundido corto.
 */
object Player {
    const val MANUAL_XF = NovaCore.A_MANO
    private const val NA_MAX = 120
    /** 9.0 · De cuántas se piensa ya el cambio (las de más allá, cuando se acerquen: la cola se vuelve a mandar en cada canción). */
    private const val NA_PLAN = 8

    var queue: List<String> = emptyList(); private set
    /** Dónde suena lo de ahora: 0 el motor (tus canciones), 2 de internet (radio, muestras: [Calle]), 3 YouTube ([Tubo]). */
    var mode = 0; private set
    var qi = -1; private set
    /** De dónde viene la cola: «library», «radio», «mix», «todo», «daily», «online»… */
    var source = "library"; private set
    /** El plato del motor que suena (0 o 1). */
    var slot = 0; private set
    @Volatile var playing = false; private set
    /** Lo que se dice al empezar la próxima canción (si lo pidió quien puso la cola). */
    var pendingTalk: Pair<String, String>? = null
    var intros: Map<String, String> = emptyMap()
    var mixEndless: Any? = null
    /** Ya ha sonado algo en esta sesión (la tarjeta «Continúa donde lo dejaste» se va). */
    var playedOnce = false; private set
    private val main = Handler(Looper.getMainLooper())
    private var gen = 0
    private var plKey = ""
    private var lastSave = 0L; private var saveQ: List<String>? = null; private var saveKey = ""
    /** La escucha de ahora (lo que solo sabe la app: si se cambió a mano y de dónde venía). */
    private class Listen(val id: String, val at: Long, val src: String, val nat: String?, val el: Boolean = false) { var manual = false }
    /** 9.0 beta 3 · Las que has elegido tú, hasta que suenan: no las que venían detrás en la lista ni las que pone Nova (lo que pones después de otra dice más de lo que te gusta). */
    private val elegidas = HashSet<String>()
    private fun elige(id: String) { if (elegidas.size > 60) elegidas.clear(); elegidas.add(id) }
    private val DE_OTROS = Meses.DE_NOVA + setOf("recuerdo", "todo", "online", "youtube")
    private var listen: Listen? = null
    private val meta = ArrayList<Listen>()
    /** El temporizador para dormir: cuándo para (hora del móvil) y cuánto dura su fundido. */
    var sleepEnd = 0L; private set
    var sleepFade = 30000L; private set

    /** La canción tuya que está sonando ahora mismo en el motor, o null (se puede preguntar desde cualquier hilo). */
    fun sonando(): String? = if (mode == 0 && NovaCore.engine?.playing(slot) == true) queue.getOrNull(qi) else null
    fun current(): Track? = queue.getOrNull(qi)?.let { Lib.byId(it) }
    fun has(): Boolean = current() != null || Previa.manda()
    /** 9.0 · Suena algo de Órbita (la canción de ahora, o la sesión que se está haciendo). */
    fun oyendo(): Boolean = if (Previa.manda()) Previa.suena() else playing

    fun init() {
        NovaCore.sink = object : NovaCore.Sink {
            override fun audio(o: JSONObject) { main.post { try { onAudio(o) } catch (t: Throwable) { Nativo.note("motor: ${t.message}") } } }
            override fun spectrum(b64: String) {}   // (los visualizadores lo leen directamente del motor)
        }
        applyEq()
        if (looping) return
        looping = true
        tick()
        main.postDelayed({ takeListens() }, 3000)
    }
    private var looping = false

    // ---------------------------------------------------------------- la barra y el tiempo
    /** Por dónde va lo que suena, en segundos (al momento: para la letra). */
    fun position(): Double = try {
        when { current() == null -> 0.0; mode == 2 -> Calle.pos(); mode == 3 -> Tubo.pos(); else -> NovaCore.position(slot).optDouble("pos", 0.0) }
    } catch (t: Throwable) { Bar.pos }
    private var tickN = 0; private var tickAt = 0L
    // (8.4 beta 16 · cada cuarto de segundo mientras se ve Órbita; con ella escondida o la pantalla apagada, cada segundo y sin
    //  lo que solo sirve para pintar: la batería)
    private val vuelta = Runnable {
        val lejos = !Nativo.awake; val now = SystemClock.uptimeMillis(); val dt = if (tickAt > 0) min(2.0, (now - tickAt) / 1000.0) else 0.25; tickAt = now
        if (lejos) tickN += (4 - tickN % 4) % 4   // (de cuatro en cuatro: lo de cada segundo, cada 8 y cada 30 sigue tocando)
        if (Nativo.on) try {
            val t = if (Previa.manda()) { MezclaDj.barra(); null } else current()
            if (t != null && mode != 0) {
                Bar.pos = if (mode == 2) Calle.pos() else Tubo.pos()
                Bar.dur = (if (mode == 2) Calle.dur() else Tubo.dur()).let { if (it > 0) it else if (t.kind == "radio") 0.0 else t.duration }
                val pl = if (mode == 2) Calle.playing else Tubo.playing
                if (pl != playing) { playing = pl; Bar.playing = pl }
                netListenTick(dt); netState()
            } else if (t != null) {
                val p = NovaCore.position(slot)
                Bar.pos = p.optDouble("pos", 0.0)
                Bar.dur = p.optDouble("dur", 0.0).let { if (it > 0) it else t.duration }
                val pl = p.optBoolean("playing")
                if (pl != playing) { playing = pl; Bar.playing = pl }
                if (pl && Bar.pos > 2) fallos = 0
                if (Bar.dur > 0 && (t.duration == 0.0 || kotlin.math.abs(t.duration - Bar.dur) > 1)) { t.duration = Bar.dur; Lib.save(t) }
            }
            sleepTick()
            if (lejos) Espectro.sync(false) else VizCtl.sync()
            if (tickN % 4 == 0) Recibir.widgetSync()
            // «Ahora»: el disco (lo que suena, para que gire) y, cada 2 s, la cabecera y el panel de la DJ (la hora…)
            if (!lejos && UiState.screen == "inicio" && tickN % 8 == 0) Inicio.mark()
        } catch (ignored: Throwable) { }
        tickN += if (lejos) 4 else 1
        if (Nativo.on) try { if (tickN % 32 == 0) saveSession(false); if (tickN % 120 == 0) takeListens() } catch (ignored: Throwable) { }
        tick()
    }
    private fun tick() { main.removeCallbacks(vuelta); main.postDelayed(vuelta, if (Nativo.awake) 250 else 1000) }
    /** Órbita vuelve a verse: al día ya, sin esperar a la siguiente vuelta. */
    fun back() { if (looping) { main.removeCallbacks(vuelta); main.post(vuelta) } }

    fun uiTrack(it: Track, linea: String = it.artist): UiTrack = UiTrack(it.id, it.title, linea, it.album, it.folder, it.duration, it.addedAt, Biblio.plays(it), it.lastPlayed,
        Biblio.liked(it), it.demo, it.mine, it.dev, Lib.coverFile(it) != null || (it.net && (it.art.isNotEmpty() || it.artBig.isNotEmpty())), Momento.phHue(it).toFloat())

    /** Lo que dice la barra de abajo: la canción, si suena, aleatorio, repetir y el temporizador. */
    fun barSync() {
        if (Previa.manda()) MezclaDj.barra(true) else { Bar.track = current()?.let { uiTrack(it) }; Bar.playing = playing }
        Bar.shuffle = Prefs.bool("shuffle", false)
        Bar.repeat = Prefs.str("repeat", "off")
        val left = sleepLeft()
        Bar.sleep = if (left != null && left > 0) min(99L, (left + 59999) / 60000).toString() else ""
    }

    // ---------------------------------------------------------------- poner música
    /** «playQueue»: una cola nueva desde la canción «start» (con aleatorio, la elegida primero y el resto barajado). */
    fun playQueue(ids0: List<String>, start: Int = 0, src: String = "library", talk: Pair<String, String>? = null, intros: Map<String, String> = emptyMap(), at: Double = 0.0, suya: Boolean = src !in DE_OTROS) {
        val (ids, elegida) = Cola.valen(ids0, start) { Lib.byId(it) != null }
        if (ids.isEmpty()) return
        var q = ids; var i = elegida
        if (Prefs.bool("shuffle", false) && src !in listOf("radio", "online", "daily", "todo", "recuerdo")) {
            val first = q[i]; q = listOf(first) + q.filterIndexed { k, _ -> k != i }.shuffled(); i = 0
        }
        markManual(); MezclaDj.otraCosa(); if (suya) elige(q[i])
        queue = q; qi = i; source = src; mixEndless = null; UiState.cola++
        this.intros = intros; pendingTalk = talk
        loadCurrent(true, if (playing) MANUAL_XF else 0.0, at)
    }

    fun markManual() { listen?.manual = true }

    /** Lo último que se pidió fue que sonara (y no dejarla puesta, en pausa). */
    private var conSonido = false
    /** 9.0 · Las que no se han podido abrir, seguidas. */
    private var fallos = 0
    /** 9.0 · La de ahora no se ha podido abrir y ya se va a la siguiente: no suena nada, pero la música sigue (el [gen] de entonces). */
    private var pasando = -1
    /** 9.0 · La de ahora no se puede abrir (un formato raro, un archivo que ya no está): se dice y se pasa a la siguiente; si van muchas seguidas, se para. Con la música en pausa no se dice nada ni empieza a sonar otra. */
    private fun fallo(t: Track) {
        if (t.dev && Biblio.devState() != "granted") {   // (sin permiso no se abre ninguna del móvil: se para y, si está delante, se le pide)
            if (conSonido) { fallos = 0; fadePause(suya = true); barSync(); if (Nativo.awake) Biblio.connect() }
            return
        }
        if (t.dev) Biblio.syncDevice(false)   // (si ya no está en el móvil, así sale de tu música y de la cola)
        if (!conSonido) return
        fallos++; val my = gen; fun sigue() = Cola.trasFallo(queue.size, qi, Prefs.str("repeat", "off"), fallos)
        if (sigue() < 0) {
            Nativo.toast(if (fallos > 1) "No consigo abrir estas canciones. He parado la música." else "No consigo abrir «${t.title}».", 4000)
            fallos = 0; fadePause(suya = true); barSync(); return
        }
        Nativo.toast("No consigo abrir «${t.title}». Paso a la siguiente."); pasando = my
        main.postDelayed({ if (my == gen) sigue().let { k -> if (k >= 0) { Radio.onNext(true); Bar.dir = 1; qi = k; loadCurrent(true) } } }, 600)
    }

    /** «loadCurrent»: pone la canción de ahora (con un fundido corto si ya sonaba otra) y le dice al motor lo que sigue. */
    fun loadCurrent(autoplay: Boolean, xf: Double = 0.0, at: Double = 0.0) {
        val t = current() ?: return
        conSonido = autoplay
        if (autoplay) Previa.aparta()   // (8.4 beta 4 · si sonaba una mezcla mientras se hacía, se pausa)
        val my = ++gen
        if (t.net) { loadNet(t, autoplay, at, my); return }
        if (mode != 0) leaveNet()
        if (t.demo && Demos.file(t.id) == null) {
            Demos.render(t.id) { if (my == gen && current() === t) loadCurrent(autoplay, xf, at) }
            return
        }
        val src = Lib.src(t)
        if (src == null) { if (t.demo) Nativo.toast("Las pistas de prueba aún se están preparando. Inténtalo en un segundo.") else fallo(t); return }
        // (9.0 · si la lista se acaba mientras Nova habla, termina la frase: solo se calla cuando empieza otra canción)
        if (autoplay) Voz.stop()
        if (!autoplay) {
            applyNorm(slot, t)
            NovaCore.load(slot, src, desde(t, at), false)
            playing = false
            plKey = ""; syncPlaylist()
            begin(t, silent = true)
            return
        }
        val talk = pendingTalk; pendingTalk = null
        startOn(src, t, xf, at)
        plKey = ""; syncPlaylist()
        begin(t, talk = talk)
    }

    // ---------------------------------------------------------------- lo de internet (radio, muestras, YouTube)
    /** El motor se calla y suena lo de internet (con una dirección fresca, si es una muestra). */
    private fun loadNet(t: Track, autoplay: Boolean, at: Double, my: Int) {
        Voz.stop()
        if (mode == 0) try { NovaCore.pausaSuave(250) } catch (ignored: Throwable) { }
        plKey = ""
        val talk = pendingTalk; pendingTalk = null
        if (t.kind == "yt") {
            Calle.stop(); mode = 3
            Tubo.play(t, autoplay)
            playing = autoplay; Bar.playing = autoplay
            begin(t, talk = talk, silent = !autoplay)
            return
        }
        Tubo.stop(); mode = 2
        playing = autoplay; Bar.playing = autoplay
        Bar.pos = 0.0; Bar.dur = t.duration
        Biblio.io.execute {
            val u = if (t.kind == "preview") Recos.sampleUrl(t, false) else t.url
            main.post {
                if (my != gen || current() !== t) return@post
                Calle.play(t, u, autoplay, at) { ok ->
                    if (my != gen || current() !== t) return@play
                    if (ok) { netState(true); return@play }
                    // (una muestra que no arranca: otra dirección, una vez más, antes de decir nada)
                    if (t.kind == "preview") Biblio.io.execute {
                        val u2 = Recos.sampleUrl(t, true)
                        main.post {
                            if (my != gen || current() !== t) return@post
                            if (u2.isNotEmpty() && u2 != u) Calle.play(t, u2, autoplay, at) { ok2 -> if (my == gen && current() === t) { if (!ok2) netFailed(t) else netState(true) } }
                            else netFailed(t)
                        }
                    } else netFailed(t)
                }
            }
        }
        begin(t, talk = talk, silent = !autoplay)
        netState(true)
    }
    private fun netFailed(t: Track) {
        playing = false; Bar.playing = false; barSync()
        Nativo.toast(if (t.kind == "radio") "Esta emisora no responde ahora mismo. Prueba con otra." else "No se puede reproducir ahora mismo. Prueba con otra.")
        netState(true)
    }
    /** Fuera la de ahora de la cola (✕ en el vídeo sin nada después): la de antes queda puesta, en pausa. */
    fun dropCurrent() {
        if (qi !in queue.indices) return
        val q = queue.toMutableList(); q.removeAt(qi); queue = q
        qi = if (q.isEmpty()) -1 else max(0, min(qi, q.size - 1))
        leaveNet()
        playing = false; Bar.playing = false
        if (current() != null) loadCurrent(false) else { barSync(); try { NovaCore.sessionEnd() } catch (ignored: Throwable) { } }
        Nativo.onQueue()
    }

    /** 9.0 · Lo que suena de verdad: la canción de ahora, o la de la sesión que se está haciendo. */
    fun oye(): Track? = if (Previa.manda()) MezclaDj.ahora() else current()
    /** 9.0 · La sesión que sonaba ha dejado la barra: vuelve lo que había (en pausa), también en el aviso del móvil. */
    fun vuelve() {
        plKey = ""; val t = current()
        if (t == null) try { NovaCore.sessionEnd() } catch (ignored: Throwable) { } else if (mode == 0) syncPlaylist() else netState(true)
        UiState.nowId = t?.id ?: ""; barSync(); Nativo.look(true); Nativo.bgSync()
    }
    /** 9.0 · Una cola nueva, puesta pero en pausa. */
    fun deja(ids: List<String>, at: Double) { markManual(); queue = ids.filter { Lib.byId(it) != null }; if (queue.isEmpty()) return; qi = 0; source = "library"; mixEndless = null; intros = emptyMap(); pendingTalk = null; loadCurrent(false, 0.0, at) }

    /** De vuelta a tus canciones: lo de internet, fuera. */
    private fun leaveNet() {
        netListenEnd()
        Calle.stop(); Tubo.stop(); mode = 0
    }
    /** Lo de internet se acabó (o se cortó): la siguiente. */
    fun netEnded(id: String, failed: Boolean = false) {
        if (current()?.id != id) return
        if (failed) { netFailed(current()!!); return }
        next(true)
    }
    /** El aviso del móvil (y la pantalla de bloqueo) con lo de internet que suena. */
    private var netAt = 0L
    fun netState(force: Boolean = false) {
        val t = current() ?: return
        if (mode == 0 || !t.net) return
        val now = SystemClock.uptimeMillis(); if (!force && now - netAt < 900) return; netAt = now
        val pos = if (mode == 2) Calle.pos() else Tubo.pos(); val dur = if (mode == 2) Calle.dur() else Tubo.dur()
        try { NovaCore.setExternal(t.title, t.artist.ifEmpty { if (t.kind == "radio") "Radio en directo" else "" }, t.album.ifEmpty { "Órbita · internet" }, null, playing, pos, dur) } catch (ignored: Throwable) { }
    }
    /** Lo que se oyó de internet cuenta como escucha (la web lo apuntaba igual). */
    private var netAcc = 0.0; private var netLast = -1.0; private var netId = ""; private var netManual = false; private var netSrc = ""; private val netCon = Reparto(); private var netVez = 0
    private fun netListenTick(dt: Double) {
        val t = current() ?: return
        if (!t.net || mode == 0) return
        if (netId != t.id) { netListenEnd(); netId = t.id; netAcc = 0.0; netLast = -1.0; netManual = false; netSrc = source; netCon.limpia(); netVez = 0 }
        // (cada vuelta del reloj, lo que haya pasado desde la anterior, si suena)
        if (playing) { netAcc += dt; if (netVez++ % 16 == 0) NovaCore.salida(); netCon.suma(NovaCore.con, dt) }
    }
    private fun netListenEnd() {
        if (netId.isEmpty()) return
        val t = Lib.byId(netId); val acc = netAcc; val id = netId
        netId = ""; netAcc = 0.0
        if (t == null) return
        try { Recos.heard(t, acc) } catch (ignored: Throwable) { }
        if (acc < 1) return
        Memoria.record(Memoria.makeEvent(id, acc, netManual, t.title, t.artist, if (t.kind == "radio") 0.0 else t.duration, true, netSrc, System.currentTimeMillis(), netCon.mas()))
    }

    /**
     * «startOn»: pone la canción. 9.0 · Todo en el mismo plato: lo que sonaba sigue hasta que la nueva tiene sonido de verdad y se va
     * en xf segundos (lo hace el motor: sin hueco aunque el móvil tarde en abrirla, y sin escalones aunque la pantalla esté ocupada).
     */
    private fun startOn(src: String, t: Track, xf: Double, at: Double = 0.0) {
        applyNorm(slot, t)
        NovaCore.load(slot, src, desde(t, at), true, if (playing && xf > 0) xf else 0.12)
        playing = true; Bar.playing = true
    }
    /** Por dónde empieza: la que tiene un rato de silencio al principio, donde ya se oye. */
    private fun desde(t: Track, at: Double): Double { val i = Analizador.get(t)?.introStart ?: 0.0; return if (at <= 0.0 && i > 0.3 && i < 4 && !Mezcla.Aud.direct) i - 0.03 else at }

    /**
     * 9.0 · La cola, al día. [idas]: los números que ya no son de la canción que eran (la has borrado, se ha ido del móvil o ha cambiado de número); [n]: el
     * que tienen ahora las que lo han cambiado. Si se va la que sonaba, sigue la que venía detrás; si no venía ninguna, queda puesta la última, en pausa.
     */
    fun alDia(idas: Set<String>, n: Map<String, String> = emptyMap()) {
        // (a la que está sonando y solo ha cambiado de sitio no se le cambia el número a media canción)
        val era = queue.getOrNull(qi) ?: ""; val puesta = if (era in idas) n[era] ?: era else era; val q0 = queue.mapIndexed { i, x -> if (i == qi) puesta else n[x] ?: x }
        val fuera = idas.filterTo(HashSet()) { it !in n }; for (x in n.values) if (Lib.byId(x) == null) fuera.add(x)
        val (q, i) = Cola.sin(q0, qi, fuera); if (q == queue) return
        // (si no se podía abrir y se estaba pasando a la siguiente, tiene que sonar: al mirar el móvil se sale de la cola antes de que dé tiempo)
        val sonaba = playing || pasando == gen; val sigue = sonaba && q0.drop(qi + 1).any { it !in fuera }; val iba = if (puesta != era) position() else 0.0
        queue = q; qi = i; plKey = ""
        if (q.isEmpty()) {
            try { NovaCore.stop(0); NovaCore.stop(1); NovaCore.sessionEnd() } catch (ignored: Throwable) { }
            gen++; playing = false; Bar.playing = false; UiState.nowId = ""; barSync(); Nativo.look(true); Nativo.bgSync()
        } else if (puesta in fuera) { markManual(); loadCurrent(sigue, if (playing) MANUAL_XF else 0.0) }
        else if (puesta != era) loadCurrent(sonaba, 0.0, iba)
        else { syncPlaylist(); barSync() }
        Nativo.onQueue()
    }

    /** El volumen igualado de una canción (va con su nombre: nunca se le pega a otra). */
    fun applyNorm(sl: Int, t: Track) { try { Lib.src(t)?.let { NovaCore.eng().setSongGain(sl, it, Mezcla.normGain(Analizador.get(t)).toFloat()) } } catch (ignored: Throwable) { } }

    fun applyEq() {
        try {
            val g = Mezcla.eqGains()
            NovaCore.eng().setEq(FloatArray(10) { g[it].toFloat() }, !Mezcla.Aud.direct && Mezcla.eqActive())
            NovaCore.eng().setDirect(Mezcla.Aud.direct)
        } catch (ignored: Throwable) { }
    }

    /** Lo de cada vez que una canción pasa a ser la de ahora («beginTrack»). */
    fun begin(t: Track, talk: Pair<String, String>? = null, silent: Boolean = false, again: Boolean = false) {
        Nativo.note("suena: ${t.title}" + if (silent) " (en pausa)" else "")
        finishListen()
        if (!silent) {
            playedOnce = true
            listen = Listen(t.id, System.currentTimeMillis(), source, Lib.src(t), elegidas.remove(t.id))
            t.prevPlayed = t.lastPlayed
            Biblio.addPlay(t)
            val h = Biblio.history().filter { it != t.id }.toMutableList(); h.add(0, t.id); Prefs.set("history", h.take(30))
        }
        UiState.nowId = t.id
        barSync()
        Nativo.look(true)
        Nativo.bgSync()
        if (t.dev && !t.artChecked) Biblio.fetchArt(t)
        Analizador.get(t)?.let { if (!silent) applyNorm(slot, t) } ?: main.postDelayed({ Analizador.schedule(t) { if (current() === t) { applyNorm(slot, t); plKey = ""; syncPlaylist() } } }, 1500)
        // (8.4 beta 3 · analizada antes de las mezclas por frases: se vuelve a escuchar, y la mezcla con la siguiente se rehace)
        if (Analizador.viejo(t)) main.postDelayed({ Analizador.schedule(t) { if (current() === t) { plKey = ""; syncPlaylist() } } }, 2500)
        // (9.0 · las tres siguientes: así el cambio se piensa con tiempo, aunque se salte una)
        main.postDelayed({ if (current() === t) for (k in 1..3) queue.getOrNull(qi + k)?.let { Lib.byId(it) }?.let { nx -> Analizador.schedule(nx) { plKey = ""; syncPlaylist() } } }, 4000)
        if (!silent) Nova.onBegin(t, talk, again)
        saveSession(true)
        Nativo.onTrack(t)
    }

    // ---------------------------------------------------------------- la cola que sigue el motor
    private fun own(t: Track?): Boolean = t != null && !t.net && (if (t.demo) Demos.file(t.id) != null else Lib.src(t) != null)
    private fun pegadas(a: Track, b: Track): Boolean = a.dev && b.dev && Mezcla.pegadas(Biblio.norm(a.album), Biblio.norm(b.album), Biblio.artistKey(a.artist), Biblio.artistKey(b.artist), Biblio.norm(a.folder), a.pista, b.pista)

    // 9.0 beta 2 · para no repetir el mismo truco dos veces seguidas: de cada tres canciones, el cambio que había entre las dos primeras cuando se pensó el
    // siguiente. Se queda apuntado: la cola se manda muchas veces, y lo ya elegido no puede cambiar a media canción
    private val previos = object : LinkedHashMap<String, Int>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Int>?) = size > 400 }
    private fun previo(pp: Track?, prev: Track?, t: Track, antes: PItem?): Int {
        if (pp == null || prev == null || antes == null) return 0
        val k = "${pp.id}>${prev.id}>${t.id}"; previos[k]?.let { return it }; if (antes.pensado) previos[k] = antes.estilo; return antes.estilo
    }
    /** Una de la cola, con su volumen y su cambio desde la de antes (piensa: con sus análisis; si no, un fundido suave de momento). previo: el cambio de antes. */
    private fun item(t: Track, prev: Track?, piensa: Boolean, previo: Int = 0): PItem? {
        val src = Lib.src(t) ?: return null; val a = if (piensa) Analizador.get(t) else null
        val it = PItem(); it.src = src; it.id = t.id; it.title = t.title; it.artist = t.artist; it.album = t.album; it.dur = t.duration; it.g = Mezcla.normGain(a).toFloat()
        val f = if (prev == null) Mezcla.fade(null, a, 0.0, false) else Mezcla.fade(if (piensa) Analizador.get(prev) else null, a, prev.duration, pegadas(prev, t), seed = (prev.id + ">" + t.id).hashCode(),
            aire = Cerebro.aire(prev), aireB = Cerebro.aire(t), previo = previo)
        it.cruce = delMotor(src, f, it.g); it.estilo = f.style ?: 0; it.pensado = piensa && a != null && Analizador.get(prev) != null
        return it
    }
    /** El cambio que ha pensado [Mezcla.fade], para el motor. */
    fun delMotor(src: String, f: Mezcla.Fade, g: Float) = NovaAudioEngine.Item(src, f.xf, f.at, f.st, g).also {
        it.rate = f.rate; it.gridA = f.gridA; it.beatA = f.beatA; it.gridB = f.gridB; it.beatB = f.beatB; it.pts = f.pts
        it.wait = f.wait; it.mark = f.mark; it.fin = f.fin; it.sa = f.sa; it.ecoT = f.ecoT; it.ecoBeat = f.ecoBeat; it.ecoG = f.ecoG
        it.truco = f.truco; it.trT = f.trT; it.trD = f.trD; it.trP = f.trP; it.trS = f.trS
    }
    /** Lo que distingue a una cola de otra, en un número (para no mandar dos veces la misma). */
    private fun firma(l: List<PItem>): Long {
        var h = l.size.toLong(); fun m(x: Long) { h = h * 1000003L + x }
        for (it in l) {
            m(it.src.hashCode().toLong()); m(it.title.hashCode().toLong()); m(it.artist.hashCode().toLong()); m(it.album.hashCode().toLong()); m(it.dur.toBits()); m(it.g.toRawBits().toLong())
            it.cruce?.let { c -> m(c.xf.toBits()); m(c.at.toBits()); m(c.st.toBits()); m(c.rate.toBits()); m(c.wait.toBits()); m(c.mark.toBits()); m(c.fin.toBits()); m(c.sa.toBits()); m(c.ecoT.toBits()); m(c.truco.toLong()); m(c.trT.toBits()); m(c.trD.toBits()); m(c.pts.contentHashCode().toLong()) }
        }
        return h
    }

    /** «naSyncNext»: unas pocas antes (para «anterior» en el aviso), esta y hasta 120 después, con su mezcla cada una. */
    fun syncPlaylist() {
        if (Previa.manda()) { plKey = ""; return }   // (9.0 · suena la sesión: el aviso del móvil es suyo)
        val t = current() ?: return
        if (!own(t)) return
        Radio.runway()
        var from = qi; while (from > 0 && qi - from < 3 && own(Lib.byId(queue[from - 1]))) from--
        val left = sleepLeft()
        val sleepTrack = left != null && sleepFade == 12000L
        val rp = if (sleepTrack) "off" else Prefs.str("repeat", "off")
        val L = queue.size
        val wrap = rp == "all" && L > 1 && source != "radio" && source != "todo" && mixEndless == null && queue.all { own(Lib.byId(it)) }
        val last = if (rp == "one" || sleepTrack) qi else qi + (if (wrap) min(NA_MAX, L) else NA_MAX)
        val items = ArrayList<PItem>(); var prevT: Track? = null; var prevPrev: Track? = null
        val skipOthers = !Nativo.awake
        var k = from
        while (k <= last) {
            if (!wrap && k >= L) break
            val n = Lib.byId(queue[k % L])
            if (!own(n)) { if (skipOthers && k > qi) { k++; continue }; break }
            val it = item(n!!, prevT, k <= qi + NA_PLAN, previo(prevPrev, prevT, n, items.lastOrNull())) ?: break
            items.add(it); prevPrev = prevT; prevT = n; k++
        }
        if (items.isEmpty()) return
        val index = qi - from
        val repeat = if (rp == "one") "one" else if (wrap) "all" else "off"
        val cycle = if (wrap && L <= NA_MAX) L else 0
        val key = "$slot|$index|$repeat$cycle|${firma(items)}"
        if (key == plKey) return
        plKey = key
        NovaCore.setPlaylist(items, index, slot, NovaQueue.repeatOf(repeat), cycle)
    }

    // ---------------------------------------------------------------- los botones
    fun toggle() {
        if (Previa.manda()) { Previa.alterna(); return }
        if (current() == null) { if (resumeSession(true)) return; Nova.spinRoulette(); return }
        if (playing) fadePause() else resume()
    }

    /** Pausa con un fundido corto; si mientras tanto se pide otra cosa (otra canción, «play»), manda eso. */
    fun fadePause(ms: Long = 160, suya: Boolean = false) {
        if (!suya && Previa.manda()) { Previa.pausa(); return }
        Voz.stop()
        if (mode == 2) { Calle.pause(); playing = false; Bar.playing = false; netState(true); saveSession(true); return }
        if (mode == 3) { Tubo.pause(); playing = false; Bar.playing = false; netState(true); saveSession(true); return }
        playing = false; Bar.playing = false; conSonido = false
        try { NovaCore.pausaSuave(ms.toInt()) } catch (ignored: Throwable) { }
        saveSession(true)
    }

    fun resume() {
        if (Previa.manda()) { if (!Previa.suena()) Previa.play(); return }
        val t = current() ?: return
        Previa.pausa()
        if (mode == 2) { if (Calle.resume()) { playing = true; Bar.playing = true; netState(true) } else loadCurrent(true); return }
        if (mode == 3) { Tubo.resume(); playing = true; Bar.playing = true; netState(true); return }
        if (t.net) { loadCurrent(true); return }
        // (9.0 · si el motor no la tiene, o no pudo abrirla, se vuelve a poner: el botón nunca se queda sin hacer nada)
        if (NovaCore.eng().let { it.rota(slot) || it.source(slot) != Lib.src(t) }) { loadCurrent(true, 0.0, Bar.pos); return }
        conSonido = true
        try { NovaCore.sigueSuave(slot, 240) } catch (ignored: Throwable) { }
        playing = true; Bar.playing = true
    }

    /** La siguiente («auto»: porque acabó la anterior). */
    fun next(auto: Boolean) {
        if (!auto && Previa.manda()) { MezclaDj.salta(1); return }
        if (queue.isEmpty()) return
        if (auto && Prefs.str("repeat", "off") == "one") { if (mode == 2) { Calle.seek(0.0); Calle.resume() } else if (mode == 0) { NovaCore.eng().seek(slot, 0.0); NovaCore.play(slot) } else loadCurrent(true); return }
        if (!auto) { markManual(); netManual = true; Mascota.saltada() }
        Radio.onNext(auto)
        val xf = if (auto) 0.0 else if (playing) MANUAL_XF else 0.0
        Bar.dir = 1
        if (qi + 1 < queue.size) { qi++; loadCurrent(true, xf) }
        else if (Prefs.str("repeat", "off") == "all" || !auto) { qi = 0; loadCurrent(true, xf) }
        else { fadePause(); barSync() }
    }

    /** «salta dos canciones»: se salta «k» de lo que viene. */
    fun skipAhead(k: Int) { if (queue.isEmpty()) return; if (k > 1) qi = minOf(qi + k - 1, queue.size - 2).coerceAtLeast(qi); next(false) }

    /** La de antes; si esta ya lleva un poco, primero a su principio (menos con [ya]: «pon la anterior»). */
    fun prev(ya: Boolean = false) {
        if (Previa.manda()) { if (ya) MezclaDj.aLa(MezclaDj.va - 1) else MezclaDj.salta(-1); return }
        if (queue.isEmpty()) return
        val pos = if (mode == 2) Calle.pos() else if (mode == 3) Tubo.pos() else try { NovaCore.position(slot).optDouble("pos", 0.0) } catch (t: Throwable) { 0.0 }
        val live = mode == 2 && Calle.dur() <= 0
        if (!ya && pos > 3 && !live) { seek(0.0, false); return }
        markManual(); Mascota.saltada()
        Bar.dir = -1
        qi = if (qi > 0) qi - 1 else if (Prefs.str("repeat", "off") == "all") queue.size - 1 else 0
        loadCurrent(true, if (playing) MANUAL_XF else 0.0)
    }

    /** [apunta]: mueves tú la barra (dice qué partes repites y cuáles te saltas); volver al principio o saltar al estribillo, no. */
    fun seek(pos: Double, apunta: Boolean = true) {
        if (Previa.manda()) { MezclaDj.ve(pos); return }
        val t = current() ?: return; if (apunta && mode == 0 && !t.net) Libreta.salto(t.id, position(), pos)
        when (mode) { 2 -> Calle.seek(max(0.0, pos)); 3 -> Tubo.seek(max(0.0, pos)); else -> NovaCore.eng().seek(slot, max(0.0, pos)) }
        Bar.pos = pos; netState(true)
    }

    /** Ir a una canción de la cola (desde «A continuación»), por el segundo [at]. */
    fun jumpTo(i: Int, at: Double = 0.0) { if (i !in queue.indices) return; markManual(); elige(queue[i]); Bar.dir = if (i > qi) 1 else -1; qi = i; loadCurrent(true, if (playing) MANUAL_XF else 0.0, at) }

    /** La cola pasa a ser esta (la que suena, donde estaba): el motor la recibe entera y se vuelve a dibujar. */
    private fun ahora(q: List<String>) { if (q == queue) return; queue = q; plKey = ""; syncPlaylist(); Nativo.onQueue() }
    /** Mover una de las que vienen a otro puesto, subirla uno, quitarla, o quitarlas todas ([Cola]). */
    fun queueMove(a: Int, b: Int) = ahora(Cola.mueve(queue, qi, a, b))
    fun queueUp(i: Int) = ahora(Cola.mueve(queue, qi, i, i - 1))
    fun queueDel(i: Int) = ahora(Cola.quita(queue, qi, i))
    fun queueClear() { mixEndless = null; if (Radio.on) Radio.set(false, true); ahora(Cola.vacia(queue, qi)) }
    /** Que suene después de la de ahora, o al final de la cola. */
    fun playNext(id: String) { if (current() == null) { playQueue(listOf(id)); return }; elige(id); val q = queue.toMutableList(); q.add(qi + 1, id); queue = q; plKey = ""; syncPlaylist(); Nativo.onQueue() }
    /** Cambia lo que viene después de la de ahora (la radio, Nova…). */
    fun replaceAhead(ids: List<String>) { if (qi < 0) return; queue = queue.take(qi + 1) + ids; plKey = ""; syncPlaylist(); Nativo.onQueue() }
    fun append(ids: List<String>) = ahora(queue + ids)
    /** Quita una canción de lo que viene. */
    fun dropAhead(id: String) = ahora(queue.filterIndexed { i, x -> i <= qi || x != id })
    /** Los ajustes de las mezclas cambiaron: el motor recibe la cola otra vez, con las mezclas nuevas. */
    fun resync() { plKey = ""; syncPlaylist() }
    fun setSource(s: String) { source = s }

    fun setShuffle(on: Boolean) {
        Prefs.set("shuffle", on)
        if (on && qi >= 0 && queue.size > qi + 2) { val rest = queue.subList(qi + 1, queue.size).shuffled(); queue = queue.subList(0, qi + 1) + rest; plKey = ""; syncPlaylist(); Nativo.onQueue() }
        barSync()
        Nativo.toast(if (on) "Aleatorio activado" else "Aleatorio desactivado")
    }

    fun cycleRepeat() = setRepeat(when (Prefs.str("repeat", "off")) { "off" -> "all"; "all" -> "one"; else -> "off" })
    /** «off», «all» (la lista) o «one» (esta). */
    fun setRepeat(r: String) {
        Prefs.set("repeat", r)
        plKey = ""; syncPlaylist()
        barSync()
        Nativo.toast(when (r) { "all" -> "Repetir toda la lista"; "one" -> "Repetir esta canción"; else -> "Repetir desactivado" })
    }

    // ---------------------------------------------------------------- lo que cuenta el motor
    private val DEL_MOTOR = setOf("jump", "gapless", "state", "ended", "error")
    private fun onAudio(o: JSONObject) {
        val type = o.optString("type")
        val sl = o.optInt("slot", -1)
        // (9.0 · con la radio o YouTube puestos, el motor puede estar aún bajando para callarse: lo que diga ya no es de lo que suena)
        if (mode != 0 && type in DEL_MOTOR) return
        when (type) {
            "jump", "gapless" -> {
                if (sl >= 0 && sl != slot) return
                val src = o.optString("src")
                val auto = type == "gapless"
                // (9.0 · la más cercana hacia donde se va: la misma canción puede estar dos veces en la cola)
                val id = Lib.bySrc(src)?.id ?: ""
                val idx = if (auto && Prefs.str("repeat", "off") == "one" && queue.getOrNull(qi) == id) qi else Cola.cual(queue, qi, if (o.optInt("hacia", 1) < 0) -1 else 1, id)
                Nativo.note((if (auto) "el motor pasó solo a la siguiente" else "el motor cambió de canción (botón)") + " → " + (if (idx < 0) "no está en la cola" else "#$idx"))
                val left = sleepLeft()
                if (auto && left != null && left < 4000) { sleepFinish(); return }
                if (idx < 0) return
                if (!auto) { markManual(); Mascota.saltada() }
                conSonido = true; playing = true; Bar.playing = true
                if (auto && idx == qi) { current()?.let { begin(it, again = true) }; return }
                Bar.dir = if (idx >= qi || (idx == 0 && qi == queue.size - 1)) 1 else -1
                qi = idx
                current()?.let { begin(it) }
                plKey = ""; syncPlaylist()
            }
            "state" -> if (sl == slot) { playing = o.optBoolean("playing"); conSonido = playing; Bar.playing = playing; if (!playing) saveSession(true) }
            "ended" -> if (sl == slot) {
                val left = sleepLeft()
                if (left != null && left < 4000) { sleepFinish(); return }
                next(true)
            }
            "error" -> if (sl == slot) current()?.let { if (o.optString("src") == Lib.src(it)) fallo(it) }
            "button" -> onButton(o)
            "noisy" -> {
                val fresh = !o.has("t") || System.currentTimeMillis() - o.optLong("t") < 4000
                if (o.optBoolean("handled")) { conSonido = false; playing = false; Bar.playing = false }
                val otras = fresh && callaLoDemas(); val esta = fresh && playing
                if (esta) fadePause(500, suya = true)
                if (fresh && (otras || esta || o.optBoolean("handled"))) Nativo.toast("Auriculares desconectados: pausa")
            }
            "sleep" -> if (sleepEnd > 0) sleepFinish()
            "focus" -> {
                // (otra app quiere sonar: el motor baja y pausa solo con un fundido, y vuelve solo si puede)
                if (o.optInt("value") == 1 && o.optBoolean("resumed")) { conSonido = true; playing = true; Bar.playing = true }
            }
            "resumed" -> { adopt(); }
        }
    }

    /** 9.0 · Sin los auriculares, por el altavoz no sigue nada: tampoco lo que no suena en el motor (una mezcla que se está haciendo, el karaoke, lo que escuchas en el Estudio, tu grabación). */
    private fun callaLoDemas(): Boolean {
        val p = Previa.suena(); if (p) Previa.pausa(); val k = Karaoke.calla(); val g = Actuacion.oyendo; if (g) Actuacion.para()
        val e = Cabina.pvState == "sonando"; if (e) Cabina.stopPv(); return p || k || g || e
    }

    /** Un botón del aviso, los auriculares o el reloj que el motor le pasa a la app (lo que no es suyo). */
    private fun onButton(e: JSONObject) {
        if (!e.optBoolean("forward")) return
        when (e.optString("action")) {
            "play" -> if (has()) resume() else toggle()
            "pause" -> fadePause()
            "playpause" -> toggle()
            "next" -> next(false)
            "prev" -> prev()
            "seek" -> if (e.has("pos")) seek(e.optDouble("pos"))
        }
    }

    // ---------------------------------------------------------------- las escuchas (lo que se oyó, también con la app dormida)
    private fun finishListen() {
        val l = listen ?: return; listen = null; Libreta.cierraPartes()
        meta.add(l); while (meta.size > 40) meta.removeAt(0)
        main.postDelayed({ takeListens() }, 1500)
    }

    /** «naImport»: las escuchas que apuntó el motor, cada una una vez (con lo que solo sabía la app, si lo sabía). */
    fun takeListens() {
        try {
            val after = Prefs.num("naSeq", 0.0).toLong()
            val r = NovaCore.takeListens(after)
            val items = r.optJSONArray("items") ?: JSONArray()
            var seq = after; var added = 0
            val unseen = ArrayList<Pair<Track, JSONObject>>()
            for (i in 0 until items.length()) {
                val x = items.optJSONObject(i) ?: continue
                val xs = x.optLong("seq")
                if (xs <= seq) continue
                val l0 = listen
                if (l0 != null && l0.nat != null && l0.nat == x.optString("src") && l0.at < x.optLong("ts") - 500) break
                seq = xs
                val mi = meta.indexOfFirst { it.nat == x.optString("src") && it.at < x.optLong("ts") + 1000 && it.at > x.optLong("start") - 15000 }
                val m = if (mi >= 0) meta.removeAt(mi) else null
                val t = Lib.bySrc(x.optString("src"))
                if (t == null || !(x.optDouble("sec", 0.0) >= 1)) continue
                val end = x.optString("end")
                val manual = end == "boton" || (end == "app" && m != null && m.manual)
                if (m == null) unseen.add(t to x)
                Memoria.record(Memoria.makeEvent(t.id, x.optDouble("sec"), manual, t.title, t.artist, if (x.optDouble("dur", 0.0) > 0) x.optDouble("dur") else t.duration, false, m?.src ?: source, x.optLong("ts"), x.optString("con"), m?.el == true))
                added++
            }
            if (unseen.isNotEmpty()) {
                for ((t, x) in unseen) { t.prevPlayed = t.lastPlayed; t.plays += 1; t.lastPlayed = max(t.lastPlayed, (if (x.has("start")) x.optLong("start") else x.optLong("ts")).toDouble()); Lib.save(t) }
                val ids = unseen.map { it.first.id }.reversed().distinct()
                val cur = current(); val h = Biblio.history()
                val head = if (cur != null && h.firstOrNull() == cur.id) listOf(cur.id) else emptyList()
                Prefs.set("history", (head + ids.filter { it !in head } + h.filter { it !in head && it !in ids }).take(30))
            }
            if (seq != after) Prefs.set("naSeq", seq)
            if (added > 0) Nativo.note("escuchas del motor: $added" + if (unseen.isNotEmpty()) " (${unseen.size} con la app dormida)" else "")
        } catch (t: Throwable) { Nativo.note("escuchas: ${t.message}") }
    }

    // ---------------------------------------------------------------- dónde se quedó (al volver a abrir)
    fun saveSession(force: Boolean) {
        if (!force && System.currentTimeMillis() - lastSave < 8000) return
        lastSave = System.currentTimeMillis()
        val t = current() ?: return
        if (t.net) return
        val pos = try { NovaCore.position(slot).optDouble("pos", 0.0) } catch (e: Throwable) { 0.0 }
        // (8.4 beta 16 · en pausa no cambia nada: no se vuelve a apuntar lo mismo cada 8 segundos)
        val que = "$qi|${Math.floor(pos).toLong()}|$source"; if (!force && queue === saveQ && que == saveKey) return
        saveQ = queue; saveKey = que
        val o = LinkedHashMap<String, Any?>()
        o["q"] = queue.subList(max(0, qi - 50), min(queue.size, qi + 150))
        o["i"] = min(qi, 50); o["pos"] = Math.floor(pos).toLong(); o["src"] = source; o["ts"] = System.currentTimeMillis()
        Prefs.set("session", o)
    }

    /** Lo último que sonaba, en pausa donde se quedó (o sonando, si se pide). */
    fun resumeSession(play: Boolean): Boolean {
        val s = Json.obj(Prefs.get("session")) ?: return false
        val q = Json.list(s["q"])?.map { Json.s(it) } ?: return false
        val ids = q.filter { Lib.byId(it) != null }; if (ids.isEmpty()) return false
        val i = max(0, ids.indexOf(q.getOrNull(Json.l(s["i"]).toInt()) ?: ""))
        queue = ids; qi = i; source = Json.s(s["src"]).let { if (it == "radio" || it.isEmpty()) "library" else it }
        loadCurrent(false, 0.0, Json.d(s["pos"]))
        if (play) main.postDelayed({ resume() }, 300)
        return true
    }

    /** «naAdopt»: al abrir, si el motor ya estaba sonando (con la app cerrada), se sigue con eso tal cual. */
    fun adopt(): Boolean {
        val a = try { NovaCore.attach() } catch (t: Throwable) { return false }
        if (!a.optBoolean("active") || a.optBoolean("external")) return false
        val items = a.optJSONArray("items") ?: return false
        val ids = ArrayList<String>(); var cur = -1
        val idx = a.optInt("index", 0)
        for (k in 0 until items.length()) {
            val it = items.optJSONObject(k) ?: continue
            val t = Lib.byId(it.optString("id")) ?: Lib.bySrc(it.optString("src")) ?: continue
            if (k == idx) cur = ids.size
            ids.add(t.id)
        }
        if (cur < 0 || ids.isEmpty()) return false
        slot = a.optInt("slot", 0)
        queue = ids; qi = cur
        playing = a.optBoolean("playing"); conSonido = playing; Bar.playing = playing
        val s = Json.obj(Prefs.get("session")); source = Json.s(s?.get("src")).ifEmpty { "library" }
        plKey = ""
        current()?.let { t ->
            listen = Listen(t.id, System.currentTimeMillis(), source, Lib.src(t))
            UiState.nowId = t.id; barSync(); Nativo.look(true); Nativo.bgSync()
        }
        Nativo.note("sigo con lo que sonaba: ${current()?.title}")
        return true
    }

    // ---------------------------------------------------------------- el temporizador para dormir
    fun sleepLeft(): Long? = if (sleepEnd > 0) sleepEnd - System.currentTimeMillis() else null

    /** «setSleep»: «off», «track» (al acabar esta) o los minutos. */
    fun setSleep(v: String) {
        if (v == "off") { sleepEnd = 0; NovaCore.setSleep(0, sleepFade); plKey = ""; syncPlaylist(); barSync(); Nativo.toast("Temporizador desactivado"); Nativo.onSleep(); return }
        if (v == "track") {
            if (current() == null || Bar.dur <= 0) { Nativo.toast("Pon una canción primero"); return }
            sleepEnd = System.currentTimeMillis() + (max(5.0, Bar.dur - Bar.pos) * 1000).toLong(); sleepFade = 12000
        } else { val m = v.toDoubleOrNull() ?: return; sleepEnd = System.currentTimeMillis() + (m * 60000).toLong(); sleepFade = 30000 }
        NovaCore.setSleep(sleepEnd, sleepFade); plKey = ""; syncPlaylist(); barSync()
        Nativo.toast(if (v == "track") "Me paro al terminar esta canción" else "Me paro dentro de ${EnPalabras.rato(max(1, Math.round(v.toDouble()).toInt()))}")
        Nativo.onSleep(); Mascota.pasa(Suceso.BUENAS_NOCHES)
    }

    private fun sleepTick() {
        val left = sleepLeft() ?: return
        // (el motor baja la música y la para solo; la app espera un momento a que lo haga)
        if (left <= 0 && left < -4000) sleepFinish()
        if (tickN % 4 == 0) barSync()
    }

    fun sleepFinish() {
        val late = sleepEnd > 0 && System.currentTimeMillis() - sleepEnd > 15000
        sleepEnd = 0; NovaCore.setSleep(0, sleepFade)
        fadePause()
        barSync(); Nativo.onSleep()
        if (late) return
        Nova.goodNight()
    }
}
