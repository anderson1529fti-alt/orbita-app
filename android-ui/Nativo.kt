package __PACKAGE__

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Fase 4, parte 2 · Órbita sin la parte web: la app la lleva Android de principio a fin.
 * Arranca con los datos ya en Android ([Store]: si aún no se habían pasado, primero se pasan), enseña las pantallas
 * nativas de siempre con lo que dice [Lib], atiende lo que se toca en ellas (lo que antes iba a la web) y lleva el
 * reproductor ([Player], con el motor de sonido de siempre).
 *
 * Desde la 5.4 no hay otra: se enciende nada más abrirse la app (la página de arranque solo lo confirma).
 */
object Nativo {
    @Volatile var on = false; private set
    @Volatile var ready = false; private set
    var act: Activity? = null; private set
    var ui: OrbitaUiPlugin? = null; private set
    private val main = Handler(Looper.getMainLooper())
    val bg = Executors.newSingleThreadExecutor()
    /** Lo último que ha pasado (para las pruebas y el diagnóstico). */
    val log = ArrayList<String>()
    /** (las pruebas: lo que entendió el cerebro de cada frase) */
    val nbOut: MutableList<org.json.JSONObject> = java.util.Collections.synchronizedList(ArrayList())
    /** (las pruebas: los fonemas de cada frase, como los saca Android) */
    val g2pOut: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    @Synchronized fun note(s: String) { log.add(s); if (log.size > 200) log.subList(0, log.size - 150).clear() }

    private var prevEmit: ((String, com.getcapacitor.JSObject) -> Unit)? = null
    private var prevSink: NovaCore.Sink? = null

    /** (las pruebas) de vuelta a la app de siempre: lo que recibía la web, otra vez a la web. */
    fun stop() {
        if (!on) return
        on = false; ready = false
        prevEmit?.let { UiState.emit = it }
        NovaCore.sink = prevSink
        back.isEnabled = false
    }

    // ---------------------------------------------------------------- el botón de «atrás» del móvil (como en la app de siempre)
    /** Las pantallas por las que se ha pasado (como el historial de la web). */
    private val hist = ArrayList<String>()
    private val back = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (!goBack()) {
                // (nada más atrás: fuera de la app, como siempre; la música sigue)
                isEnabled = false
                try { (act as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() ?: act?.moveTaskToBack(true) } catch (ignored: Throwable) { act?.moveTaskToBack(true) }
                isEnabled = on
            }
        }
    }
    /** «popstate»: lo de encima se cierra; si no hay nada encima, la pantalla de antes. */
    fun goBack(): Boolean {
        if (Alarma.active) return true
        if (Ventanas.back()) return true
        if (UiState.screen == "ajustes" && Aj.atras()) return true
        if (UiState.screen == "biblioteca" && Musica.lupa.cierra()) return true
        if (UiState.screen == "buscar" && Buscar.cierra()) return true
        if (UiState.screen == "chat") { val v = hist.removeLastOrNull() ?: "inicio"; show(v); return true }
        val v = hist.removeLastOrNull() ?: return false
        show(v)
        return true
    }

    fun start(act: Activity, ui: OrbitaUiPlugin) {
        if (on && this.act === act) return
        if (on) { reattach(act, ui); return }
        on = true; this.act = act; this.ui = ui
        try { begin(act) } catch (t: Throwable) { on = false; note("arranque: ${t.message}"); throw t }
    }
    /** (las pruebas: cuántas veces se ha vuelto a poner en una pantalla nueva) */
    @Volatile var reattaches = 0; private set
    /**
     * La pantalla de Órbita es otra (Android cerró la de antes —por ejemplo, con la app en segundo plano y la música
     * sonando— y la vuelve a abrir en el mismo proceso): todo lo de Android sigue en marcha; solo hay que ponerlo otra vez
     * en la ventana nueva, como estaba (la pantalla, el fondo y la barra, las ventanas abiertas y los avisos del motor),
     * y volver a cargar el cerebro de comprensión, que se suelta al cerrarse la pantalla para no ocupar memoria.
     */
    private fun reattach(act: Activity, ui: OrbitaUiPlugin) {
        this.act = act; this.ui = ui; reattaches++
        note("otra vez a la vista (ventana nueva)")
        // 6.2 b4 · la pantalla nueva deja sin atender lo que se toca (lo pone así al cargarse): se vuelve a atender aquí.
        // (antes, tras volver a abrirse la pantalla, no salían las portadas nuevas y algunos toques no hacían nada)
        UiState.emit = emitFn
        try { (act as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.addCallback(act as androidx.activity.ComponentActivity, back); back.isEnabled = true } catch (ignored: Throwable) { }
        if (!ready) return   // (aún arrancando: al terminar se pone en esta ventana, la de ahora)
        try { Player.init() } catch (t: Throwable) { note("otra ventana (motor): ${t.message}") }
        try {
            look(); ui.nativoBase(bgNow())
            show(UiState.screen.ifEmpty { "inicio" })
            if (Ventanas.stack.isNotEmpty()) ui.nativoWin(true)
            Player.barSync()
        } catch (t: Throwable) { note("otra ventana: ${t.message}") }
        main.postDelayed({ try { Comprension.warm() } catch (ignored: Throwable) { } }, 3000)
    }

    /** Lo que se toca en las pantallas (las portadas que piden, una canción de «Mi música», «me gusta»…): lo atiende Android. */
    private val emitFn: (String, com.getcapacitor.JSObject) -> Unit = { type, o -> main.post { try { onUi(type, o) } catch (t: Throwable) { note("ui $type: ${t.message}") } } }

    private fun begin(act: Activity) {
        Store.init(act)
        // (lo que la parte web dejó puesto en esta misma sesión no vale: aquí manda Android)
        UiState.covers.clear(); UiState.asked.clear(); UiState.coverOrder.clear()
        prevEmit = UiState.emit; prevSink = NovaCore.sink
        UiState.emit = emitFn
        try { (act as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.addCallback(act as androidx.activity.ComponentActivity, back); back.isEnabled = true } catch (ignored: Throwable) { }
        if (!Migra.done()) { note("traspaso de los datos"); Migra.run(act, false) { ok, msg -> note("traspaso: $ok $msg"); boot() } }
        else boot()
    }

    private fun boot() {
        bg.execute {
            try { Lib.load() } catch (t: Throwable) { note("biblioteca: ${t.message}") }
            try { Memoria.mide("abrir") { Memoria.load() } } catch (t: Throwable) { note("memoria: ${t.message}") }
            try { Cerebro.load(); if (Memoria.on() && Cerebro.faltaLaDeHoy()) { Libreta.abre(); Cerebro.piensa() } } catch (t: Throwable) { note("cerebro: ${t.message}") }   // (la mezcla del día, con todo lo que recuerda)
            // (8.4 beta 16 · la mascota se prepara a la vez, en su hilo: al acabar la entrada ya está lista)
            try { if (Mascota.on()) MascotaGL.prepara() } catch (t: Throwable) { note("mascota: ${t.message}") }
            // (8.1 · montar la pantalla, cuando la animación de entrada ya ha entrado: así no le quita fluidez; leer lo de
            //  arriba ya se ha hecho a la vez, en este hilo)
            Intro.whenCalm {
                look()
                pushLibrary()
                Biblio.mira()
                Player.init()
                // (si el motor seguía sonando con la app cerrada, se sigue con eso; si no, lo último, en pausa)
                if (!Player.adopt()) Player.resumeSession(false)
                ready = true
                // (la letra y el visualizador de «Ahora suena», como se dejaron)
                Ventanas.lyOn = Prefs.bool("lyOn", false); Ventanas.vizOn = Prefs.bool("vizNP", false) && !Ventanas.lyOn
                val start = Prefs.str("startView", "inicio").let { if (it in VIEWS) it else "inicio" }
                show(start)
                Estreno.despues(500) { Analizador.prepara(); Cerebro.bgAnalysis() }   // (lo que puede esperar, cuando acabe la animación al abrir)
                Estreno.despues(12000) { bg.execute { try { Store.app?.let { Noche.pide(it) } } catch (t: Throwable) { note("noche: ${t.message}") } } }   // (lo que falte por escuchar, mientras el móvil carga)
                Estreno.despues(1500) { Libreta.prepara(); bg.execute { try { Memoria.abre(); Memoria.reconoce(); Cerebro.piensaLuego() } catch (t: Throwable) { note("memoria, los meses: ${t.message}") } } }   // (9.0 beta 3 · lo de los meses de antes, y lo que sale de ahí)
                Estreno.despues(9000) { try { Todo.alDia() } catch (t: Throwable) { note("todo: ${t.message}") } }
                ui?.nativoBase(bgNow())
                Player.barSync()
                note("listo: ${Lib.tracks.size} canciones")
                // (lo que se compartió con Órbita o se tocó en el widget para abrirla)
                try { Recibir.onReady(); act?.intent?.let { Recibir.launch(it) } } catch (t: Throwable) { note("compartido: ${t.message}") }
                if (Biblio.devState() == "granted") Estreno.despues(1000) { Biblio.syncDevice(false) }
                try { Alarma.boot() } catch (t: Throwable) { note("despertador: ${t.message}") }
                // (al rato: la bienvenida a quien acaba de instalarla; si no, lo que dice Nova al abrir, si no suena el despertador)
                if (Bienvenida.fresh()) main.postDelayed({ if (!Alarma.busy()) Bienvenida.open(false) }, 450)
                else {
                    if (!Bienvenida.fresh()) Prefs.set("onboarded", true)
                    Estreno.despues(700) { if (!Alarma.busy()) try { Novedades.show() } catch (t: Throwable) { note("novedades: ${t.message}") } }
                    // sus cerebros, en segundo plano unos segundos después de abrir (el grande, más tarde)
                    Estreno.despues(7000) { try { if (Comprension.usable()) Comprension.init() } catch (t: Throwable) { note("cerebro: ${t.message}") } }
                    Estreno.despues(18000) { try { if (CerebroGrande.usable() && awake) CerebroGrande.init() } catch (t: Throwable) { note("cerebro grande: ${t.message}") } }
                    Estreno.despues(1200) { if (!Alarma.busy()) try { Recuerdos.openGreeting() } catch (t: Throwable) { note("saludo: ${t.message}") } }
                }
                if (System.currentTimeMillis() - Prefs.num("lastUpdateCheck", 0.0) > 3 * 3600 * 1000) Estreno.despues(5000) { Ajustes.checkUpdate(false) }
            }
        }
    }

    // ---------------------------------------------------------------- lo que se ve
    fun toast(text: String, ms: Long = 2600) { main.post { UiState.toast = text; UiState.toastMs = ms; UiState.toastAt = android.os.SystemClock.uptimeMillis(); UiState.toastN++ } }

    /** 5.5 · El tamaño de letra del móvil (1 = normal): ya va dentro de «tk»; esto, para las letras que no van con «tk». */
    @Volatile var sysFont = 1f; private set

    /** 9.0 · [deCancion]: lo pide la canción que empieza (la ola de los colores sale de su portada, y no de donde se tocó por último). */
    fun look(deCancion: Boolean = false) {
        val theme = Prefs.str("theme", "auto")
        var (h, s) = if (theme == "tema") Prefs.num("tmHue", 276.0) to Prefs.num("tmSat", 1.0)
            else Momento.tone(theme, Player.oye(), Prefs.num("customHue", 200.0), Prefs.num("customSat", 0.9))
        // 6.2 · «Tu Órbita»: el segundo color y el tinte de los fondos (los de un tema, o los de siempre)
        var d2 = -45.0; var nh = -1.0; var ns = 1.0
        if (theme == "tema") {
            d2 = Prefs.num("tmD2", -45.0)
            val tint = Prefs.num("tmTint", -1.0); if (tint >= 0) { nh = h; ns = tint.coerceIn(0.0, 1.0) }
        } else if (theme == "cover") {
            // con los dos colores de la portada: el principal y el segundo (si no se parecen), también en la barra y el reproductor
            // (9.0 · si sus dos colores se están buscando todavía, se les espera un momento: así cambia todo una vez, con los de verdad)
            val t = Player.oye(); val dos = Estilos.coverHD(t, h)
            if (dos == null && deCancion && t != null && buscaColores != t.id && VizCtl.buscando(t.id) && Muda.seVe()) { buscaColores = t.id; main.postDelayed({ if (buscaColores == t.id) { look(true); bgSync() } }, 240); return }
            dos?.let { h = it.first; d2 = it.second }
            Uso.nextTrack()?.let { VizCtl.coverPal(it.id) }   // (y los de la siguiente, para cuando llegue)
            // 6.2 b4 · el tema «Portada» de «Tu Órbita»: los fondos y los textos, teñidos del color de la portada
            val ct = Prefs.num("cvTint", -1.0); if (ct >= 0) { nh = h; ns = ct.coerceIn(0.0, 1.0) }
        }
        val round = when (Prefs.str("lkRound", "redondo")) { "suave" -> 0.55f; "recto" -> 0.18f; else -> 1f }
        // 5.5 · por el tamaño de letra del móvil también (Ajustes del móvil › Pantalla › Tamaño del texto), como antes: la
        // vista web lo aplicaba a todo el texto, y desde la 5.4 se había perdido (la letra salía más pequeña que siempre)
        val sys = try { (act?.resources?.configuration?.fontScale ?: 1f).coerceIn(0.85f, 1.5f) } catch (t: Throwable) { 1f }
        val tk = when (Prefs.str("lkText", "m")) { "s" -> 0.92f; "l" -> 1.1f; else -> 1f } * sys
        sysFont = sys
        val amoled = Prefs.str("lkMode", "oscuro") == "negro"
        // 6.2 beta 8 · el modo claro (con él, el fondo «Negro» es el claro liso)
        val light = Prefs.str("lkMode", "oscuro") == "claro"
        Muda.pon(UiLook(h.toFloat(), (if (theme == "tema") s.coerceIn(0.0, 1.0) else maxOf(0.2, s)).toFloat(), Prefs.num("lkGlow", 1.0).toFloat(), round, tk, Prefs.str("lkTitles", "orbita"),
            !light && (amoled || Prefs.str("lkBg", "aurora") == "negro"), d2.toFloat(), nh.toFloat(), ns.toFloat(), Prefs.bool("lkGlass", false), amoled, light), deCancion)
        barras()
    }
    private var buscaColores = ""
    /** 9.0 · Los iconos de arriba y de abajo, según lo que se ve: claros donde siempre es de noche (el Karaoke, el visualizador…) y mientras se abre Órbita. */
    fun barras() {
        var osc: Boolean? = null
        for (id in Ventanas.stack.asReversed()) { osc = when (id) { "karaoke", "viz" -> true; "np", "recap", "onb", "alarm", "cabina" -> false; else -> null }; if (osc != null) break }
        bars(UiState.look.light && !Estreno.oscura && !(osc ?: (UiState.screen == "karaoke" && !Dos.on)))
    }

    /** 6.2 beta 8 · Los iconos de arriba (la hora, la batería) y los de abajo: oscuros con el modo claro, claros si no. */
    fun bars(light: Boolean) {
        val a = act ?: return
        try {
            val w = a.window
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).let {
                if (it.isAppearanceLightStatusBars != light) it.isAppearanceLightStatusBars = light
                if (it.isAppearanceLightNavigationBars != light) it.isAppearanceLightNavigationBars = light
            }
        } catch (ignored: Throwable) { }
    }

    /** El fondo de ahora (como lo pide la web: su tono, su clase y si se mueve). */
    internal fun bgNow(): Bg {
        val l = UiState.look
        val mode = Prefs.str("lkBg", "aurora").let { if (it in listOf("aurora", "quieto", "portada", "negro")) it else "aurora" }
        // (6.2 beta 6 · con «Animaciones: suaves», el fondo también quieto)
        val lite = Prefs.str("anim", "full") == "lite" || Prefs.str("anim", "full") == "soft"
        // (6.2 beta 8 · con el modo claro, el color de debajo es el claro del tema)
        val base = if (l.light) (if (l.nh >= 0) hsl(l.nh, 0.5f * l.ns, 0.955f) else hsl(262f, 0.4f, 0.955f)).toArgb()
            else if (mode == "negro" || l.amoled) 0xFF000000.toInt() else if (l.nh >= 0) hsl(l.nh, 0.375f * l.ns, 0.031f).toArgb() else 0xFF06050B.toInt()
        return Bg(l.h, l.s, mode, base,
            if (mode == "portada") (Player.oye()?.id ?: "") else "", mode == "aurora" && !lite, 0.0, android.os.SystemClock.uptimeMillis(), true, l.d2, l.amoled, l.nh >= 0, l.light)
    }

    fun pushLibrary() {
        UiState.tracks = Biblio.visible().map { Player.uiTrack(it) }
        UiState.filter = UiState.filter.ifEmpty { "all" }
        UiState.sort = Prefs.str("sort", "recent")
        UiState.nowId = Player.oye()?.id ?: ""
    }

    /** Las portadas que pide la pantalla: del archivo, al tamaño al que se ven (las grandes, de la portada grande). */
    private fun covers(ids: List<String>, sideDp: Int = 46, tag: String = "") {
        val d = act?.resources?.displayMetrics?.density ?: 2.6f
        val side = maxOf(32, Math.ceil(sideDp * d.toDouble()).toInt())
        bg.execute {
            val got = ArrayList<Pair<String, androidx.compose.ui.graphics.ImageBitmap>>()
            for (id in ids) {
                val t = Lib.byId(id) ?: continue
                val f = (if (t.net) Online.cachedImage(if (sideDp > 100) t.artBig.ifEmpty { t.art } else t.art.ifEmpty { t.artBig }) else if (sideDp > 100) Lib.bigCoverFile(t) else Lib.coverFile(t)) ?: continue
                try {
                    val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.absolutePath, o)
                    var s = 1; while (o.outWidth / (s * 2) >= side && o.outHeight / (s * 2) >= side) s *= 2
                    val o2 = BitmapFactory.Options(); o2.inSampleSize = s
                    val b = BitmapFactory.decodeFile(f.absolutePath, o2) ?: continue
                    val sc = if (b.width > side * 2 || b.height > side * 2) android.graphics.Bitmap.createScaledBitmap(b, side, side, true) else b
                    got.add(id + tag to sc.asImageBitmap())
                } catch (ignored: Throwable) { }
            }
            main.post {
                for ((id, bmp) in got) { if (!UiState.covers.containsKey(id)) UiState.coverOrder.addLast(id); UiState.covers[id] = bmp }
                while (UiState.coverOrder.size > UiState.COVERS_MAX) { val old = UiState.coverOrder.removeFirst(); UiState.covers.remove(old); UiState.asked.remove(old) }
            }
        }
    }

    // ---------------------------------------------------------------- lo que se toca (lo que antes iba a la web)
    fun onUi(type: String, o: JSONObject) {
        when (type) {
            "needCovers" -> { val a = o.optJSONArray("ids"); if (a != null) covers(List(a.length()) { a.optString(it) }) }
            "needArt" -> { val a = o.optJSONArray("urls"); if (a != null) covers(List(a.length()) { a.optString(it) }, o.optInt("side", 46), o.optString("tag", "")) }
            "baseLive" -> {}
            // ---- «Mi música»
            "play" -> {
                val a = o.optJSONArray("ids") ?: return
                Player.playQueue(List(a.length()) { a.optString(it) }, o.optInt("index", 0))
            }
            "like" -> Biblio.like(o.optString("id"))
            "del" -> Biblio.delete(o.optString("id"))
            "edit" -> Ventanas.openEdit(o.optString("id"))
            "add" -> Biblio.pick()
            "dev" -> if (o.optString("act") == "sync") Biblio.syncDevice(true) else Biblio.connect()
            "demos" -> Biblio.toggleDemos()
            "pref" -> {
                if (o.has("filter")) UiState.filter = o.optString("filter", "all")
                if (o.has("sort")) { UiState.sort = o.optString("sort", "recent"); Prefs.set("sort", UiState.sort) }
                // (8.1 · para las pruebas: un ajuste de los de Inicio, como si se tocara en Ajustes)
                if (o.optString("key") in listOf("lkTicker", "lkForYou", "animSys")) Ajustes.set(o.optString("key"), o.optBoolean("v", true))
            }
            // ---- «Ahora»
            "hTap" -> { val kv = o.opt("k"); if (kv is Number && Paginas.owns(kv.toInt())) Paginas.onTap(o) else Inicio.onTap(o) }
            "hAsk" -> Ordenes.run(o.optString("text"))
            // (al ir a escribirle a Nova, sus cerebros se van preparando: la primera respuesta ya no espera por ellos)
            "hFocus", "chatFocus" -> { Comprension.warm(); CerebroGrande.warm() }
            // ---- (8.4 beta 13) la conversación con Nova («Conversación» en Inicio)
            "chatSend", "chatCmd" -> { val s = o.optString("text").trim(); if (s.isNotEmpty()) Ordenes.run(s.take(240)); chatSync() }
            "chatClear" -> { Prefs.set("chat", null); Ordenes.chips = emptyList(); chatSync(); toast("Conversación borrada") }
            "chatClose" -> goBack()
            "chatMic" -> Oido.listen()
            "earPart" -> {}
            "earEnd" -> { val a = o.optJSONArray("alts"); Ordenes.fromVoice(o.optString("text"), if (a != null) List(a.length()) { a.optString(it) } else emptyList(), o.optString("code")) }
            // ---- la barra de abajo
            "toggle" -> Player.toggle()
            "next" -> Player.next(false)
            "prev" -> Player.prev()
            "seek" -> Player.seek(o.optDouble("pos", 0.0))
            // (8.1 final · para las pruebas: lo que cuesta dibujar la entrada, sin la pantalla del emulador)
            "introBanco" -> act?.let { IntroView.banco(it, o.optInt("n", 40)) }
            "shuffle" -> Player.setShuffle(!Prefs.bool("shuffle", false))
            "repeat" -> Player.cycleRepeat()
            "sleep-open" -> Ventanas.open("sleep")
            "np-open" -> Ventanas.open("np")
            "tab" -> go(o.optString("view"))
            // ---- (pruebas)
            "anaOlvida" -> bg.execute { Analizador.olvida(); Store.app?.let { Noche.pide(it) } }
            "test-seek" -> NovaCore.eng().seek(Player.slot, o.optDouble("pos", 0.0))
            "buscarRun" -> { Buscar.escribe(o.optString("q")); Buscar.ya() }
            "buscarEscribe" -> Buscar.escribe(o.optString("q"))
            "buscarGenero" -> Buscar.abreGenero(o.optString("id"))
            "buscarTab" -> Buscar.mira(o.optString("tab"))
            // («Tu voz»: una toma de prueba hecha aquí: medio segundo de silencio, un segundo de tono y otro medio de silencio)
            "vozTest" -> {
                val sr = 44100; val n = sr * 2
                val bb = java.nio.ByteBuffer.allocate(44 + n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                bb.put("RIFF".toByteArray()); bb.putInt(36 + n * 2); bb.put("WAVE".toByteArray()); bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1)
                bb.putInt(sr); bb.putInt(sr * 2); bb.putShort(2); bb.putShort(16); bb.put("data".toByteArray()); bb.putInt(n * 2)
                for (i in 0 until n) bb.putShort(if (i in sr / 2 until sr * 3 / 2) (Math.sin(2 * Math.PI * 440 * i / sr) * 16000).toInt().toShort() else 0)
                val bytes = bb.array()
                TuVoz.importClips(listOf(TuVoz.Src({ bytes }, "prueba-voz.wav", "audio/wav")), "saludo")
            }
            "vozPlay" -> TuVoz.takes().maxByOrNull { it.addedAt }?.let { TuVoz.play(it) }
            // (la letra, el visualizador y «Tu año», para las pruebas)
            "lyTest" -> { val t = Player.current(); if (t != null) { Letras.save(t.id, "[00:00.50] Primera línea de prueba\n[00:02.00] Segunda línea, algo más larga para que ocupe dos renglones en la caja\n[00:04.00] Tercera\n[00:06.00] Cuarta línea\n[00:08.00] Quinta"); Ventanas.open("np"); Letras.setOpen(true) } }
            "lyOff" -> { Letras.setOpen(false); Player.current()?.let { Store.delRec("lyrics", it.id) } }
            "vizNP" -> VizCtl.setNP(o.optBoolean("on"))
            "vizFull" -> VizCtl.openFull()
            "winClose" -> Ventanas.close(o.optString("id"))
            // (8.4 beta 15 · para medir el antes y el después en las pruebas: sin el ahorro, lo de debajo se dibuja siempre y la
            //  aurora se mueve en cada fotograma, como hasta la beta 14)
            "ahorro" -> { val on = o.optBoolean("on", true); Tapa.apagada = !on; Base.cadaFotograma = !on; if (!on) Tapa.fuera() }
            "recapOpen" -> Recap.open(0)
            "recapGo" -> RcWin.show(o.optInt("i"))
            "recapClose" -> RcWin.close()
            // (las pruebas: el cerebro de comprensión que se ha puesto en su carpeta, lo que entiende y una conversación)
            "nbSet" -> { Prefs.set("nb", Json.obj(Json.parse(o.optJSONObject("st")?.toString() ?: "null"))); Prefs.set("nbOn", true); Comprension.fails = 0; Comprension.reset(); Comprension.init() }
            "nbCheck" -> Comprension.runCheck(true)
            "nbClassify" -> { val a = o.optJSONArray("texts"); val texts = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }; nbOut.clear()
                Thread { for (t in texts) { val r = try { Comprension.classify(t) } catch (e: Throwable) { null }; nbOut.add(org.json.JSONObject().put("t", t).put("i", r?.intent ?: "").put("ok", r?.ok == true).put("conf", r?.conf ?: 0.0).put("ms", r?.ms ?: 0)) } }.start() }
            // (las pruebas: la voz propia que se ha puesto en su carpeta, lo que dice y sus fonemas)
            "nvSet" -> { Prefs.set("nv", Json.obj(Json.parse(o.optJSONObject("st")?.toString() ?: "null"))); Prefs.set("nvOn", true); VozPropia.fails = 0; VozPropia.reset(); VozPropia.init() }
            "nvInstall" -> VozPropia.installKey(o.optString("key"), o.optInt("speaker", 0))
            "nvSay" -> Voz.speak(o.optString("text"), o.optString("kind", ""), o.optString("estilo", "").ifEmpty { null }, o.optString("cortinilla", "").ifEmpty { null })
            // NOVA Voice Studio: el estilo de voz, y una muestra de un estilo en un WAV (para escucharla fuera)
            "vozEstilo" -> VozEstudio.elige(o.optString("id"))
            "vozMuestra" -> VozEstudio.muestra(o.optString("text"), o.optString("estilo"), o.optString("name"))
            // (fase B: la sintonía de Nova, encendida o no, y una muestra de la sintonía, la cortinilla o el cierre)
            "vozFirma" -> VozEstudio.pon(o.optBoolean("on", true))
            "vozMuestraFirma" -> VozEstudio.muestraFirma(o.optString("tipo"), o.optString("name"))
            "g2p" -> { val a = o.optJSONArray("texts"); val latam = o.optBoolean("latam"); val texts = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }; g2pOut.clear()
                Thread { for (t in texts) g2pOut.add(try { Fonemas.sentences(t, latam).joinToString("|") { it.joinToString("") } } catch (e: Throwable) { "!" + (e.message ?: "error") }) }.start() }
            "playIds" -> { val a = o.optJSONArray("ids"); val ids = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { Lib.byId(it) != null }; if (ids.isNotEmpty()) Player.playQueue(ids, 0) }
            "playAny" -> { val t = Biblio.visible().firstOrNull { !Biblio.liked(it) && !it.net }; if (t != null) Player.playQueue(listOf(t.id), 0) }
            "vozDel" -> { TuVoz.takes().filter { it.label.startsWith("Toma") && System.currentTimeMillis() - it.addedAt < 30 * 60000 }.forEach { TuVoz.del(it.id) }; Prefs.set("who", "nova") }
            // (las pruebas vuelven a la app de siempre: la web, otra vez a la vista, y lo nativo, fuera)
            "test-web" -> { try { NovaCore.pause(0); NovaCore.pause(1) } catch (ignored: Throwable) { }; ui?.nativoOff() }
            else -> if (!Pruebas.onUi(type, o) && !Ventanas.onUi(type, o) && !Estilos.onUi(type, o) && !Aj.onUi(type, o) && !Remix.onUi(type, o) && !Cabina.onUi(type, o) && !Voces.onUi(type, o) && !Pistas.onUi(type, o) && !Karaoke.onUi(type, o) && !LetraNova.onUi(type, o) && !Actuacion.onUi(type, o) && !Mascota.onUi(type, o) && !Copia.onUi(type, o) && !Saber.onUi(type, o) && !Diseno.onUi(type, o) && !Uso.onUi(type, o)) note("sin hacer todavía: $type")
        }
    }

    /** Todo otra vez desde los datos (tras restaurar una copia). */
    fun restart() { if (!on) return; ready = false; UiState.covers.clear(); UiState.asked.clear(); boot() }

    /** Las pantallas que ya hace Android. */
    val VIEWS = listOf("biblioteca", "inicio", "listas", "tu", "ajustes", "buscar", "voz", "chat", "karaoke")

    /** Cambiar de pestaña (y apuntarlo, para volver con «atrás»). */
    fun go(view: String) {
        val v = if (view in VIEWS) view else "biblioteca"
        val cur = UiState.screen
        if (cur == v) { Canta.otraVez++; show(v); return }
        if (cur.isNotEmpty() && cur != "chat") { hist.add(cur); if (hist.size > 40) hist.removeAt(0) }
        if (v == "ajustes") Aj.cierra()   // (por sus tarjetas; al volver con «atrás» desde otra pantalla, por donde se quedó)
        show(v)
    }

    private fun show(v: String) {
        // (se va a otro sitio cantando en el apartado de Karaoke: la función se acaba)
        if (v != "karaoke" && Canta.enTab && "karaoke" in Ventanas.stack) Ventanas.close("karaoke")
        if (v == "inicio") Inicio.sync(true)
        if (v == "chat") chatSync()
        if (v in Paginas.NAMES) { UiState.screen = v; Paginas.sync(v, true) }
        Prefs.set("lastView", v)
        Ver.bump()
        ui?.nativoShow(v)
    }

    // ---------------------------------------------------------------- lo que pasa (y lo que hay que volver a enseñar)
    /** La app se ve (o está en segundo plano). */
    @Volatile var awake = true; private set
    private var lastBack = 0L
    /** Fuera de Órbita (otra app, la pantalla apagada). */
    fun onAway() { awake = false; Tubo.onAway(); CerebroGrande.onAway(); Libreta.cierraPartes() }
    /** De vuelta: lo que esperaba (el vídeo), y la música del móvil, por si hay canciones nuevas. */
    fun onBack() {
        awake = true; Tubo.onBack(); CerebroGrande.onBack(); Player.back()
        val now = System.currentTimeMillis()
        if (ready && Biblio.devState() == "granted" && now - lastBack > 60000) { lastBack = now; main.postDelayed({ Biblio.syncDevice(false) }, 800) }
        if (ready) { look(); bgSync(); Alarma.changed(); Ver.bump() }   // (9.0 · y los colores de la hora, si mientras tanto se ha hecho de noche)
    }

    fun libraryChanged() { pushLibrary(); Biblio.mira(); if (Player.has()) Player.barSync() }
    fun onTrack(t: Track) { UiState.nowId = t.id; Paginas.mark("tu") }
    fun onQueue() { Ventanas.refresh("np") }
    fun onSleep() { Player.barSync(); Ventanas.refresh("sleep") }
    fun onImport() { Ventanas.refresh("imp") }
    fun onMemory() { Paginas.mark("tu"); Inicio.mark() }
    fun onHome() { Inicio.mark() }
    /** Algo nuevo en la conversación: si se está viendo, se enseña. */
    fun onChat() { if (on) main.post { if (UiState.screen == "chat") chatSync() } }

    /** Lo que se le puede pedir a Nova, si después de contestar no ha propuesto nada. */
    private val CHAT_IDEAS = listOf("¿Quién canta?", "Más movida", "Sáltate esta", "Algo para entrenar", "¿Qué puedes hacer?")
    private val CHAT_ESTRIBILLO = listOf("Salta al estribillo") + CHAT_IDEAS
    /** (8.4 beta 13) La conversación con Nova, en Android: lo que os habéis dicho, lo que suena y qué se le puede pedir. */
    fun chatSync() {
        UiState.chatName = Nova.name()
        val t = Player.oye()
        UiState.chatNow = if (t == null) "Ahora no suena nada" else (if (Player.oyendo()) "Suena: " else "En pausa: ") + t.title + (if (t.artist.isNotEmpty()) " · " + t.artist else "")
        val l = Ordenes.log().filter { Json.s(it["text"]).isNotEmpty() }; val ids = Cuentas.sinRepetir(l.map { Json.s(it["ts"]) })
        UiState.chatMsgs = l.mapIndexed { i, x -> UiMsg(Json.s(x["who"]) == "me", Json.s(x["text"]), ids[i]) }
        UiState.chatChips = Ordenes.chips.ifEmpty { Libreta.ideas(7, if (Analizador.get(t)?.coro?.isNotEmpty() == true) CHAT_ESTRIBILLO else CHAT_IDEAS) }
        UiState.chatMic = Oido.available()
    }
    fun onLists() { Paginas.mark("listas"); Ver.bump() }

    /** Animaciones reducidas (las del móvil quitadas, salvo que en Ajustes se pida animar Órbita igualmente: [Escala]). */
    fun reduceMotion(): Boolean = Escala.quitadas()
    fun lite(): Boolean = Prefs.str("anim", "full") == "lite" || reduceMotion()

    fun haptic(pattern: LongArray) {
        if (!Prefs.bool("haptics", true)) return
        try {
            val v = act?.getSystemService(android.os.Vibrator::class.java) ?: return
            v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
        } catch (ignored: Throwable) { }
    }

    fun charging(): Boolean = try {
        val b = act?.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val st = b?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL
    } catch (t: Throwable) { false }

    fun openExternal(url: String) {
        try { act?.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (t: Throwable) { toast("No he podido abrirlo.") }
    }

    /** «Sube el volumen» / «baja el volumen»: el del móvil, de 15 en 15 %. */
    /** «pon el volumen al 50». */
    fun volumeSet(pct: Int) {
        try {
            val am = act?.getSystemService(android.media.AudioManager::class.java) ?: return
            val mx = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(mx * pct.coerceIn(0, 100) / 100f), 0)
            toast("Volumen ${pct.coerceIn(0, 100)} %")
        } catch (ignored: Throwable) { }
    }

    fun volumeStep(dir: Int) {
        try {
            val am = act?.getSystemService(android.media.AudioManager::class.java) ?: return
            val mx = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            val cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            val step = maxOf(1, Math.round(mx * 0.15f))
            val v = (cur + dir * step).coerceIn(0, mx)
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, v, 0)
            toast("Volumen ${Math.round(v * 100f / maxOf(1, mx))} %")
        } catch (ignored: Throwable) { }
    }

    /**
     * Lo de arriba del todo del móvil (la hora, la batería), en «px» de CSS: lo que tapa de la capa de las ventanas, que va
     * donde la web. 5.5 · Con la vista web nueva la web va a pantalla completa y esto no es 0 (antes se daba por hecho).
     */
    fun topInset(): Float = try { val u = ui; val a = act; if (u == null || a == null) 0f else u.topCut() / a.resources.displayMetrics.density } catch (t: Throwable) { 0f }

    /** El fondo (con la portada de la que suena, si va con portada). */
    /** 9.0 · (mientras se prepara un cambio de colores, espera a hacerse a la vez que lo demás; si solo cambia él, se funde: [Muda]) */
    fun bgSync() { if (!ready) return; val b = bgNow(); if (!Muda.fondo(b)) ui?.nativoBase(b) }
}
