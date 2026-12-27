package __PACKAGE__

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.roundToInt

/** 4.3 · Una canción de «Mi música», tal como la manda la app. */
class UiTrack(
    val id: String, val title: String, val artist: String, val album: String, val folder: String,
    val dur: Double, val added: Double, val plays: Int, val last: Double,
    val liked: Boolean, val demo: Boolean, val mine: Boolean, val dev: Boolean, val cover: Boolean, val hue: Float
) {
    /** Lo que se busca (igual que en la app: sin acentos, en minúsculas, solo letras y números). */
    val key: String = UiState.norm("$title $artist $album $folder")
    val sub: String = artist + (if (album.isNotEmpty()) " · $album" else "") + (if (dev && folder.isNotEmpty()) " · 📁 $folder" else "")
}

/** Un recuadro con texto y un botón (la música del móvil, las pistas de demostración). */
class UiBox(val title: String, val text: String, val button: String, val act: String, val primary: Boolean, val enabled: Boolean)

/** Un mensaje de la conversación: de quien usa la app, o de Nova. */
class UiMsg(val me: Boolean, val text: String, val id: String)

/** Lo que enseñan las pantallas nativas. Lo escribe la app (por el plugin) y lo lee Compose. */
object UiState {
    /** 5.0 · el dedo empezó en la letra del reproductor: no baja el reproductor (como en la web: .np-lyrics se salta). */
    @Volatile var npNoDrag = false
    var look by mutableStateOf(UiLook())
    var tracks by mutableStateOf<List<UiTrack>>(emptyList())
    var filter by mutableStateOf("all")
    var sort by mutableStateOf("recent")
    var search by mutableStateOf("")
    var nowId by mutableStateOf("")
    var meta by mutableStateOf("")
    var warn by mutableStateOf("")          // «N canciones tienen poca calidad…» (la parte en negrita)
    var warnText by mutableStateOf("")
    var dev by mutableStateOf<UiBox?>(null)
    var drop by mutableStateOf("")
    var demos by mutableStateOf<UiBox?>(null)
    var showDev by mutableStateOf(false)     // el filtro «Del móvil»
    var toast by mutableStateOf("")
    var toastN by mutableStateOf(0)
    var toastMs = 2600L
    /** 6.2 · cuándo salió el último aviso (una pantalla o ventana que se abre después solo lo enseña lo que le quede) */
    var toastAt = 0L
    // ---- 4.4 · la conversación con Nova
    /** Qué pantalla se dibuja: «biblioteca» o «chat». */
    var screen by mutableStateOf("biblioteca")
    var chatName by mutableStateOf("Nova")
    var chatNow by mutableStateOf("")
    var chatMsgs by mutableStateOf<List<UiMsg>>(emptyList())
    /** 9.0 · Nova está pensando lo que va a contestar: sus tres puntos, en la conversación. */
    var chatPiensa by mutableStateOf(false)
    var chatChips by mutableStateOf<List<String>>(emptyList())
    var chatMic by mutableStateOf(false)
    /** Lo que se está escribiendo (se conserva si la pantalla se aparta un momento). */
    var chatDraft by mutableStateOf("")
    /** Los márgenes de la pantalla de la web (arriba, derecha, abajo, izquierda): cuentan la barra de estado y los bordes. */
    var chatPad by mutableStateOf(listOf(14f, 16f, 14f, 16f))
    val chatList = LazyListState()
    // ---- 4.5 · «Ahora»: cada parte, tal como la lee la app de su pantalla de siempre
    var hTop by mutableStateOf<JSONObject?>(null)
    var hTick by mutableStateOf<JSONObject?>(null)
    var hDj by mutableStateOf<JSONObject?>(null)
    var hFy by mutableStateOf<JSONObject?>(null)
    var hOut by mutableStateOf<JSONObject?>(null)
    /** Lo que se le está escribiendo a Nova en «Ahora» (se conserva al cambiar de pantalla). */
    var homeDraft by mutableStateOf("")
    // ---- 4.6 · las pantallas que siguen («Mis listas»…): cada parte de cada una, con la clave «pantalla.parte»
    val PAGES = setOf("listas", "tu")
    val pages = mutableStateMapOf<String, JSONObject>()
    private val pageScrolls = HashMap<String, ScrollState>()
    fun pageScroll(name: String): ScrollState = pageScrolls.getOrPut(name) { ScrollState(0) }
    /** Cada vez que la pantalla nativa se aparta (para que no se quede a la vista nada suyo: una lista desplegada). */
    var hideN by mutableStateOf(0)
    /** 9.0 · «Ahora»: por dónde va, sus fundas («Para ti hoy») y por cuál van. */
    val homeScroll = ScrollState(0)
    internal var fundas by mutableStateOf<List<Funda>>(emptyList())
    val fundasList = LazyListState()
    /** 9.0 · El teclado está a la vista (la barra de abajo se queda debajo de él, y la pantalla acaba donde él empieza). */
    var teclado by mutableStateOf(false)
    /** 9.0 · El alto de la pantalla sin contar el teclado, en dp. */
    var hostLleno by mutableFloatStateOf(0f)

    /** Por dónde va la lista (fuera de la pantalla, para que la app pueda subirla al entrar en «Mi música»). */
    val list = LazyListState()
    val covers = mutableStateMapOf<String, ImageBitmap>()
    val asked = HashSet<String>()
    /** Las portadas guardadas, de la más antigua a la más nueva: al pasar de COVERS_MAX se sueltan las más antiguas. */
    val coverOrder = ArrayDeque<String>()
    const val COVERS_MAX = 250

    fun dropCover(id: String) { covers.remove(id); asked.remove(id); coverOrder.remove(id) }

    /** Avisos a la app: qué ha tocado el usuario. */
    var emit: (String, JSObject) -> Unit = { _, _ -> }

    fun send(type: String, fill: (JSObject) -> Unit = {}) {
        val o = JSObject()
        o.put("type", type)
        fill(o)
        emit(type, o)
    }

    private val MARKS = Regex("[\\u0300-\\u036f]")
    private val OTHER = Regex("[^a-z0-9 ]")
    private val SPACES = Regex("\\s+")
    fun norm(s: String): String = SPACES.replace(OTHER.replace(MARKS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), ""), " "), " ").trim()

    /** La lista que se ve: el mismo filtro, la misma búsqueda y el mismo orden que la pantalla de siempre. */
    fun filtered(all: List<UiTrack>, filter: String, sort: String, search: String): List<UiTrack> {
        val q = norm(search)
        val out = all.filter { t ->
            (filter != "liked" || t.liked) && (filter != "mine" || t.mine) && (filter != "dev" || t.dev) && (q.isEmpty() || t.key.contains(q))
        }
        val coll = android.icu.text.Collator.getInstance(java.util.Locale.forLanguageTag("es"))
        coll.strength = android.icu.text.Collator.PRIMARY
        (coll as? android.icu.text.RuleBasedCollator)?.numericCollation = true
        val cmp: Comparator<UiTrack> = when (sort) {
            "title" -> Comparator { a, b -> coll.compare(a.title, b.title) }
            "artist" -> Comparator { a, b ->
                var c = coll.compare(a.artist, b.artist)
                if (c == 0) c = coll.compare(a.album, b.album)
                if (c == 0) c = coll.compare(a.title, b.title)
                c
            }
            "plays" -> Comparator { a, b -> if (b.plays != a.plays) b.plays.compareTo(a.plays) else b.last.compareTo(a.last) }
            else -> Comparator { a, b -> if (a.demo != b.demo) (if (a.demo) 1 else 0) - (if (b.demo) 1 else 0) else b.added.compareTo(a.added) }
        }
        return out.sortedWith(cmp)   // estable, como en la app
    }
}

/**
 * 4.3 · Fase 2: las pantallas nativas de Órbita (Kotlin y Compose). Desde la 5.4 son toda la app.
 * 6.1 · Ya no es un plugin de Capacitor: lo crea la pantalla de Órbita ([Anfitrion]) y pone sus capas (el fondo y la
 * barra de abajo, la pantalla de cada pestaña, las ventanas, el oído y la animación de entrada) donde estaba la vista web,
 * en «stage»: una vista vacía, del tamaño de la pantalla, que se encoge cuando sale el teclado (como hacía la web).
 * Lo que tiene «Llamada» son las preguntas de las pruebas del emulador y del diagnóstico ([Pruebas]).
 */
class OrbitaUiPlugin(val activity: androidx.appcompat.app.AppCompatActivity, internal val stage: View) {
    private val context: android.content.Context get() = activity
    private var host: ComposeView? = null
    private var x = 0f
    private var y = 0f
    private var w = 0f
    private var h = 0f
    private var dpr = 1f

    // ---------------------------------------------------------------- fase 4, parte 2 · los datos, en Android
    /** Pasa los datos de la parte web a Android (si no se ha hecho ya; «force»: otra vez, desde cero). */
    fun dataMigrate(call: Llamada) {
        val force = call.getBoolean("force", false) ?: false
        activity.runOnUiThread {
            try { Migra.run(activity, force) { ok, msg -> call.resolve(dataInfoObj().apply { put("ok", ok); put("msg", msg) }) } }
            catch (t: Throwable) { call.reject(t.message ?: "error") }
        }
    }

    fun dataInfo(call: Llamada) { Thread { try { call.resolve(dataInfoObj()) } catch (t: Throwable) { call.reject(t.message ?: "error") } }.start() }

    private fun dataInfoObj(): JSObject {
        Store.init(context)
        val r = JSObject()
        r.put("done", Migra.done()); r.put("state", Migra.state); r.put("detail", Migra.detail); r.put("progress", Migra.progress); r.put("what", Migra.what); r.put("ms", Migra.ms)
        r.put("kv", Store.kvAll().keys.count { !it.startsWith("_") })
        val st = JSObject(); for (s in Store.stores()) st.put(s, Store.count(s)); r.put("stores", st)
        r.put("events", Store.evCount())
        val (bn, bb) = Store.blobStats(); r.put("blobs", bn); r.put("bytes", bb)
        Store.kv(Migra.KEY)?.let { try { r.put("migrado", org.json.JSONObject(it)) } catch (ignored: Throwable) { } }
        return r
    }

    /** Para las pruebas: lo guardado (los ajustes, un almacén, las escuchas, o la huella de un archivo). */
    fun dataDump(call: Llamada) {
        Thread {
            try {
                Store.init(context)
                val r = JSObject(); val items = JSArray()
                when (call.getString("kind", "kv")) {
                    "kv" -> for ((k, v) in Store.kvAll()) items.put(JSArray().put(k).put(v))
                    "rec" -> for ((k, v) in Store.recs(call.getString("store") ?: "", call.getString("after"), call.getInt("limit", 300) ?: 300)) items.put(JSArray().put(k).put(v))
                    "ev" -> for ((n, v) in Store.events(call.getLong("after", 0L) ?: 0L, call.getInt("limit", 2000) ?: 2000)) items.put(JSArray().put(n).put(v))
                    "hash" -> { val f = Store.file(call.getString("rel") ?: ""); r.put("sha", if (f.isFile) Store.sha256(f) else ""); r.put("size", if (f.isFile) f.length() else -1L) }
                }
                r.put("items", items)
                call.resolve(r)
            } catch (t: Throwable) { call.reject(t.message ?: "error") }
        }.start()
    }

    // ---------------------------------------------------------------- fase 4, parte 2 · Órbita sin la parte web

    /** Para las pruebas: cómo va la Órbita nativa. */
    fun natInfo(call: Llamada) { activity.runOnUiThread { try { call.resolve(natInfoObj()) } catch (t: Throwable) { call.reject(t.message ?: "error") } } }

    /** Para las pruebas: «Ahora» tal como lo prepara Android (las mismas piezas que mandaba la web). */
    fun natHome(call: Llamada) {
        activity.runOnUiThread {
            try {
                Inicio.sync(false)
                val r = JSObject(Inicio.info().toString())
                r.put("cinta", org.json.JSONObject().put("x", Cinta.x.toDouble()).put("w", Cinta.w))
                call.resolve(r)
            } catch (t: Throwable) { call.reject(t.message ?: "error") }
        }
    }

    /** Para las pruebas: «Mis listas» o «Tú» tal como los prepara Android (las mismas piezas que mandaba la web). */
    fun natPage(call: Llamada) {
        val name = call.getString("name", "") ?: ""
        activity.runOnUiThread {
            try {
                Paginas.sync(name, true)
                val r = JSObject()
                for ((k, v) in UiState.pages) if (k.startsWith("$name.")) r.put(k.substring(name.length + 1), v)
                call.resolve(r)
            } catch (t: Throwable) { call.reject(t.message ?: "error") }
        }
    }

    /** Para las pruebas: mueve una pantalla nativa hasta «y» (en puntos), para sacar sus capturas. */
    fun natScroll(call: Llamada) {
        val name = call.getString("name", "") ?: ""
        val y = call.getDouble("y", 0.0) ?: 0.0
        activity.runOnUiThread {
            try {
                val st = if (name == "ajustes" && Aj.sec.isNotEmpty()) Aj.dentro ?: Aj.casa else UiState.pageScroll(name)
                val px = (y * activity.resources.displayMetrics.density).toFloat()
                st.dispatchRawDelta(px - st.value)
                val r = JSObject(); r.put("y", st.value / activity.resources.displayMetrics.density); r.put("max", st.maxValue / activity.resources.displayMetrics.density)
                if (name == "ajustes") {
                    val dm = activity.resources.displayMetrics
                    val vy = st.value / dm.density.toDouble(); val vh = dm.heightPixels / dm.density.toDouble()
                    r.put("vis", JSArray(Aj.alturas(dm.density).filter { it.value >= vy && it.value < vy + vh }.entries.sortedBy { it.value }.map { it.key + "@" + Math.round(it.value) }))
                }
                call.resolve(r)
            } catch (t: Throwable) { call.reject(t.message ?: "error") }
        }
    }

    /** Para las pruebas: lo que se toca en una pantalla nativa, como si se hubiera tocado. */
    fun natUi(call: Llamada) {
        val type = call.getString("type", "") ?: ""
        val o = call.getObject("o", JSObject()) ?: JSObject()
        activity.runOnUiThread { try { Nativo.onUi(type, o); call.resolve() } catch (t: Throwable) { call.reject(t.message ?: "error") } }
    }

    private fun natInfoObj(): JSObject {
        val r = JSObject()
        r.put("on", Nativo.on); r.put("ready", Nativo.ready); r.put("songs", UiState.tracks.size); r.put("lib", Lib.tracks.size)
        r.put("intro", introState); r.put("introT", Intro.times()); r.put("estreno", Estreno.info()); r.put("introBanco", Intro.banco ?: JSONObject()); r.put("host", "propio"); r.put("topCut", try { topCut() } catch (t: Throwable) { -1 })
        r.put("own", Lib.tracks.count { !it.demo }); r.put("demos", Lib.tracks.count { it.demo })
        try {
            val b = JSObject(); val c = Buscar.cur
            b.put("online", if (c == null) -1 else if (c.onLoading) -2 else c.online?.size ?: -3); b.put("onErr", c?.onErr ?: "")
            b.put("radios", if (Buscar.radio.loading) -2 else Buscar.radio.list?.size ?: -1); b.put("rErr", Buscar.radio.err); b.put("rNames", JSArray(Buscar.radio.list?.take(3)?.map { it.title.take(24) } ?: emptyList<String>())); b.put("tab", Buscar.tab)
            r.put("buscar", b)
            val tk = TuVoz.takes(); val last = tk.maxByOrNull { it.addedAt }
            val vz = JSObject(); vz.put("n", tk.size); vz.put("rec", TuVoz.rec != null)
            if (last != null) { val l = JSObject(); l.put("start", last.start); l.put("end", last.end); l.put("duration", last.duration); l.put("peaks", last.peaks.size); l.put("label", last.label); vz.put("last", l) }
            r.put("voz", vz); r.put("speaking", Voz.speaking)
            r.put("ly", JSObject().put("open", Ventanas.lyOn).put("forId", Letras.forId ?: "").put("synced", Json.s(Letras.rec?.get("synced")).isNotEmpty()).put("idx", Letras.shownIdx).put("loading", Letras.loading))
            r.put("viz", JSObject().put("active", Viz.active).put("frames", Viz.frames).put("np", Ventanas.vizOn).put("err", Viz.err))
            r.put("rc", JSObject().put("open", "recap" in Ventanas.stack).put("i", RcWin.i).put("n", RcWin.slides.size).put("img", RcWin.img != null).put("err", RcWin.imgErr))
            r.put("wins", JSArray(Ventanas.stack))
            val nb = JSObject(); val nst = Comprension.st()
            nb.put("st", nst != null).put("ready", Comprension.ready()).put("dim", Comprension.dim).put("ms", Comprension.ms).put("intents", Comprension.intents.size)
                .put("cal", Comprension.cal != null).put("prep", Comprension.prep ?: -1.0).put("fails", Comprension.fails).put("taught", Comprension.taught().size)
                .put("check", Comprension.check()?.let { JSObject(Json.str(it)) } ?: JSObject()).put("out", JSArray(Nativo.nbOut.toList()))
                .put("last", Charla.last?.let { JSObject(Json.str(it)) } ?: JSObject()).put("offer", Charla.offer?.keys?.joinToString(",") ?: "")
            r.put("nb", nb)
            val bb = JSObject(); bb.put("st", CerebroGrande.st() != null).put("included", CerebroGrande.included()).put("loaded", CerebroGrande.loaded).put("fails", CerebroGrande.fails)
            r.put("bb", bb)
            val nv = JSObject(); nv.put("st", VozPropia.st() != null).put("usable", VozPropia.usable()).put("ready", VozPropia.ready()).put("fails", VozPropia.fails).put("said", VozPropia.said)
                .put("firstMs", VozPropia.lastFirstMs).put("chunks", VozPropia.lastChunks).put("synthMs", VozPropia.lastSynthMs).put("dur", VozPropia.lastDur).put("fb", VozPropia.lastFallback).put("threads", VozPropia.threads)
                .put("key", Json.s(VozPropia.st()?.get("key"))).put("hd", VozPropia.isHd(Json.s(VozPropia.st()?.get("key")))).put("dl", VozPropia.dl != null).put("rtf", VozPropia.rtfNow())
            r.put("nv", nv)
            r.put("ve", JSObject().put("elegido", VozEstudio.elegido()).put("firma", VozEstudio.firmaOn()).put("said", VozEstudio.said).put("fails", VozEstudio.fails).put("last", JSObject(Json.str(VozEstudio.last)))
                .put("muestras", JSArray(VozEstudio.muestras.map { JSObject(Json.str(it)) })))
            r.put("g2p", JSArray(Nativo.g2pOut.toList()))
            r.put("likedN", Lib.tracks.count { Biblio.liked(it) })
            Pruebas.mz?.let { r.put("mz", JSObject(it.toString())) }
            r.put("nueve", Pruebas.info())
            r.put("act", System.identityHashCode(activity)).put("reattaches", Nativo.reattaches)
            val chat = Ordenes.log().takeLast(6).map { JSObject().put("who", Json.s(it["who"])).put("text", Json.s(it["text"])) }
            r.put("chat", JSArray(chat)).put("chatIdeas", JSArray(UiState.chatChips)).put("globo", Nova.bubText)
            // (8.4 beta 13) los mensajes que enseña la pantalla de la conversación
            r.put("chatUi", UiState.chatMsgs.size)
            val ap = JSObject(); for ((k, v) in Aj.alturas(activity.resources.displayMetrics.density)) ap.put(k, v); r.put("ajPos", ap); r.put("ajSec", Aj.sec).put("ajListo", Aj.lleno)
            val cur = Player.current(); r.put("liked", cur != null && Biblio.liked(cur)); r.put("mixReq", Mezclas.mix?.request ?: "")
            r.put("home", JSONObject().put("ms", Inicio.syncMs).put("max", Inicio.syncMax).put("n", Inicio.syncN))
        } catch (ignored: Throwable) { }
        r.put("covers", UiState.covers.size); r.put("screen", UiState.screen); r.put("shown", host?.let { it.visibility != View.GONE } == true); r.put("tapada", tapado); r.put("tapadaVeces", Tapa.veces)
        r.put("now", UiState.nowId); r.put("qi", Player.qi); r.put("queue", JSArray(Player.queue.take(50))); r.put("playing", Player.playing)
        r.put("pos", try { NovaCore.position(Player.slot) } catch (t: Throwable) { JSObject() })
        r.put("hue", Muda.va().h.toDouble()); r.put("muda", Muda.info()); r.put("toast", UiState.toast); r.put("toastN", UiState.toastN)
        r.put("log", JSArray(synchronized(Nativo) { ArrayList(Nativo.log) }.takeLast(30)))
        r.put("migra", Migra.state); r.put("migraDetail", Migra.detail)
        r.put("barTitle", Bar.track?.title ?: ""); r.put("barPlaying", Bar.playing); r.put("barPos", Bar.pos); r.put("barDur", Bar.dur)
        r.put("shuffle", Bar.shuffle); r.put("repeat", Bar.repeat); r.put("baseLive", Base.live); r.put("baseOn", Base.on); r.put("granoMs", Base.noiseMs)
        r.put("inset", Bar.inset); r.put("dens", activity.resources.displayMetrics.density.toDouble()); r.put("webH", stage.height); r.put("webY", stage.y.toDouble())
        val rs = JSObject(); for ((k, v) in Bar.rects) rs.put(k, JSArray(listOf(v[0].toDouble(), v[1].toDouble(), v[2].toDouble(), v[3].toDouble()))); r.put("rects", rs)
        r.put("wins", JSArray(Ventanas.stack)); r.put("npP", Ventanas.npP.value.toDouble()); r.put("meta", UiState.meta); r.put("drop", UiState.drop.isNotEmpty())
        r.put("devBox", UiState.dev?.title ?: ""); r.put("devText", UiState.dev?.text ?: ""); r.put("sleep", Bar.sleep); r.put("source", Player.source); r.put("mode", Player.mode)
        r.put("miniViz", if (MiniVisual.on()) MiniVisual.style() else ""); r.put("speed", MenuCancion.speed.toDouble()); r.put("speedReal", NovaAudioIO.AndroidOutput.real.toDouble()); r.put("speedErr", NovaAudioIO.AndroidOutput.speedErr)
        r.put("look", try { Estilos.info() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("bgBase", Base.bg.base.toLong() and 0xFFFFFFFFL)
        r.put("remix", try { Remix.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("cabina", try { Cabina.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("cg", try { CerebroGrande.diag() } catch (t: Throwable) { t.toString() })
        r.put("voces", try { Voces.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("karaoke", try { Karaoke.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("disco", try { Store.espera() } catch (t: Throwable) { -2 })
        r.put("copia", try { Copia.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("mascota", try { Mascota.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("pistas", try { Pistas.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("saber", try { Saber.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("libreta", try { Libreta.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) }); r.put("memoria", try { Memoria.natInfo() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("diseno", try { Diseno.info() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("uso", try { Uso.info() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("dos", try { Dos.info() } catch (t: Throwable) { JSONObject().put("err", t.toString()) })
        r.put("hostW", (host?.width ?: 0)); r.put("hostX", (host?.x ?: 0f).toDouble()); r.put("orient", activity.resources.configuration.orientation)
        return r
    }

    /** Enseña una pantalla nativa, sin la web: a todo lo ancho, encima de la barra de abajo. */
    internal fun nativoShow(screen: String) {
        ensureHost()
        val wv = stage
        val dens = activity.resources.displayMetrics.density
        val inset = try { androidx.core.view.ViewCompat.getRootWindowInsets(wv)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0 } catch (t: Throwable) { 0 }
        // 5.5 · por debajo de la hora y la batería (como la web: «padding-top: env(safe-area-inset-top)»)
        val top = topCut() / dens
        // 6.2 beta 7 · con dos columnas (tablet o móvil en horizontal), en la de la izquierda y sin la barra de la canción
        cols(dens, inset)
        dpr = dens; x = if (Dos.on) Dos.padL else 0f; y = if (entera(screen)) 0f else top; w = if (Dos.on) Dos.leftW - Dos.padL else wv.width / dens
        h = altoHost(screen, top, inset / dens, dens)
        place()
        UiState.screen = screen; Nativo.barras()
        host?.visibility = if (tapado) View.INVISIBLE else View.VISIBLE
        // 6.1 · (la animación de entrada se va cuando esta pantalla ya se ha dibujado de verdad: sin un rato en negro)
        if (Intro.drawn == 0L && !drawWatch) host?.let { v ->
            drawWatch = true
            val obs = v.viewTreeObserver
            obs.addOnDrawListener(object : android.view.ViewTreeObserver.OnDrawListener {
                override fun onDraw() {
                    if (Intro.drawn != 0L || v.visibility != View.VISIBLE || v.width <= 1) return
                    // (después de este fotograma: el de la pantalla ya pedido)
                    v.post { if (Intro.drawn == 0L) Intro.drawn = android.os.SystemClock.uptimeMillis() }
                    val me = this
                    v.post { try { if (obs.isAlive) obs.removeOnDrawListener(me) else v.viewTreeObserver.removeOnDrawListener(me) } catch (ignored: Throwable) { } }
                }
            })
        }
        if (!showWatch) {
            // (si cambian el tamaño o la barra de arriba —al girar, con el teclado, la primera vez que Android los sabe—, otra vez)
            showWatch = true
            wv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> try { if (host?.let { it.visibility != View.GONE } == true) wv.post { reShow() } } catch (ignored: Throwable) { } }
        }
    }
    private var showWatch = false
    private var drawWatch = false
    private fun reShow() {
        val wv = stage
        val dens = activity.resources.displayMetrics.density
        val inset = try { androidx.core.view.ViewCompat.getRootWindowInsets(wv)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0 } catch (t: Throwable) { 0 }
        val top = topCut() / dens
        cols(dens, inset)
        val nh = altoHost(UiState.screen, top, inset / dens, dens)
        val nx = if (Dos.on) Dos.padL else 0f
        val nw = if (Dos.on) Dos.leftW - Dos.padL else wv.width / dens
        val ny = if (entera(UiState.screen)) 0f else top
        if (y == ny && h == nh && w == nw && x == nx) return
        x = nx; y = ny; w = nw; h = nh
        place(); Nativo.barras()
    }
    /** 9.0 · El Karaoke ocupa la ventana entera: los focos llegan arriba del todo y, al cantar, la barra se va y el escenario crece. */
    private fun entera(screen: String): Boolean = screen == "karaoke" && !Dos.on

    /** 9.0 · Lo que mide la pantalla [screen], en dp: hasta la barra de abajo o, con el teclado a la vista, hasta donde él empieza. */
    private fun altoHost(screen: String, top: Float, inset: Float, dens: Float): Float {
        val wv = stage; val todo = maxOf(wv.height, (wv.parent as? View)?.height ?: 0) / dens
        val lleno = maxOf(100f, todo - top - Bar.alto(screen) - inset)
        if (UiState.hostLleno != lleno) UiState.hostLleno = lleno
        val ancho = wv.width / dens; val tumbado = !Dos.on && ancho > todo && ancho >= 560f; if (Canta.ancha != tumbado) Canta.ancha = tumbado
        if (entera(screen)) return if (UiState.teclado) maxOf(100f, wv.height / dens) else todo
        return if (UiState.teclado) maxOf(100f, wv.height / dens - top - inset) else lleno
    }

    /** 6.2 beta 7 · Que se vuelva a colocar todo (al elegir una o dos columnas). */
    internal fun relayout() { try { stage.post { try { reShow() } catch (ignored: Throwable) { } } } catch (ignored: Throwable) { } }

    /**
     * 6.2 beta 7 · Si van dos columnas: con el tamaño de la pantalla (sin contar el teclado, que no las cambia) y lo que tapan
     * a los lados la cámara o los botones del móvil (en horizontal). Y lo de abajo del todo, que al girar cambia.
     */
    private fun cols(dens: Float, inset: Int) {
        val wv = stage
        val root = wv.parent as? View
        val ins = try { androidx.core.view.ViewCompat.getRootWindowInsets(wv)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout()) } catch (t: Throwable) { null }
        val l = (ins?.left ?: 0) / dens; val r = (ins?.right ?: 0) / dens
        val fullH = maxOf(wv.height, root?.height ?: 0)
        Dos.update(wv.width / dens, fullH / dens, l, r)
        val b = (inset / dens).toDouble()
        if (Base.on && Bar.inset != b) Bar.inset = b
    }

    /**
     * 5.5 · Lo que la barra de arriba del móvil (la hora, la batería, la cámara) tapa de la web, en píxeles. Con la vista web
     * nueva (la 140 o más, la de casi todos los móviles al día), Capacitor la deja a pantalla completa y la web se apartaba
     * sola con «safe-area»; con una vieja (la del emulador de las pruebas), la pone ya por debajo y aquí sale 0.
     */
    internal fun topCut(): Int {
        val wv = stage
        val ins = androidx.core.view.ViewCompat.getRootWindowInsets(wv)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())?.top ?: 0
        val loc = IntArray(2); wv.getLocationInWindow(loc)
        return maxOf(0, ins - loc[1])
    }

    /** (las pruebas, al volver a la app de siempre) la web a la vista y las capas nativas fuera */
    internal fun nativoOff() {
        tapado = false
        Nativo.stop()
        natWinHost?.visibility = View.GONE
        Base.on = false; baseHost?.visibility = View.GONE
        host?.visibility = View.GONE
    }

    /** Fase 4, parte 2 · La capa de las ventanas nativas (el reproductor, el temporizador…): encima de todo, del tamaño de la web. */
    private var natWinHost: View? = null
    /** Se ve la capa de las ventanas o ya no. (9.0 · al cerrar la última, el teclado baja ya y la capa espera a que acabe de irse; [teclado]: bajarlo) */
    internal fun nativoWin(show: Boolean, teclado: Boolean = !show) {
        if (natWinHost == null) {
            if (!show) return
            Ventanas.quita()
            val cv = ComposeView(activity)
            cv.setContent { NatWindows() }
            cv.translationZ = 50f
            val wv = stage
            (wv.parent as ViewGroup).addView(cv, ViewGroup.LayoutParams(maxOf(1, wv.width), maxOf(1, wv.height)))
            natWinHost = cv
            wv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> try { placeNatWin() } catch (ignored: Throwable) { } }
        }
        placeNatWin()
        natWinHost?.visibility = if (show || Ventanas.puestas.isNotEmpty()) View.VISIBLE else View.GONE
        if (teclado) try { (activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(natWinHost?.windowToken, 0) } catch (ignored: Throwable) { }
    }
    private fun placeNatWin() {
        val v = natWinHost ?: return
        if (Ventanas.stack.isEmpty() && Ventanas.puestas.isNotEmpty()) return   // (la que se va no da un salto cuando baja el teclado)
        val wv = stage
        val lp = v.layoutParams
        if (lp.width != wv.width || lp.height != wv.height) { lp.width = maxOf(1, wv.width); lp.height = maxOf(1, wv.height); v.layoutParams = lp }
        v.x = wv.x; v.y = wv.y
    }

    /** El fondo y la barra de abajo de la Órbita nativa (la barra, de Android de verdad: se toca y se lee). */
    internal fun nativoBase(bg: Bg) {
        ensureBaseHost(); placeBase()
        val wv = stage
        val dens = activity.resources.displayMetrics.density
        val inset = try { androidx.core.view.ViewCompat.getRootWindowInsets(wv)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0 } catch (t: Throwable) { 0 }
        Bar.inset = (inset / dens).toDouble()
        if (Base.bg.copy(at = bg.at) != bg) Base.bg = bg   // (9.0 · igual que estaba: ni se vuelve a pintar)
        Base.on = true
        baseHost?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        baseHost?.visibility = if (tapado) View.INVISIBLE else View.VISIBLE
    }

    /**
     * 8.4 beta 15 · Lo de debajo de una ventana que lo tapa todo ([Tapa]): el fondo con la barra y la pantalla, escondidos
     * (siguen en su sitio, pero Android no los dibuja) o a la vista otra vez. Se ven en el mismo fotograma en que la ventana
     * empieza a irse, así que no se nota.
     */
    @Volatile internal var tapado = false; private set
    internal fun tapar(on: Boolean) {
        if (on == tapado) return
        tapado = on
        val vis = if (on) View.INVISIBLE else View.VISIBLE
        baseHost?.let { if (it.visibility != View.GONE) it.visibility = vis }
        host?.let { if (it.visibility != View.GONE) it.visibility = vis }
    }

    // ---------------------------------------------------------------- la animación con la que se abre (9.0: una de ocho, que acaba en tu Inicio)
    private var introUp = false
    /** (diagnóstico y pruebas) «» aún nada, «sale», «hecho», «no» (quitada o pantalla vuelta a crear) */
    @Volatile var introState = ""; private set
    private var introView: IntroView? = null; private var telon: Telon? = null
    /**
     * La pone encima de todo; [go] (arrancar Órbita) en cuanto su primer fotograma está en pantalla. 8.1 · [warm]: Órbita ya estaba
     * en marcha (se vuelve a abrir desde su icono): se pone en esta pantalla un momento después. Falso si no hay que poner ninguna.
     */
    private fun introShow(go: () -> Unit, warm: Boolean): Boolean {
        Nativo.look()   // (los colores con los que va a salir)
        if (!Estreno.empieza(activity) { introHide() }) return false
        introUp = true; introState = "sale"; Intro.reset(warm); Nativo.barras()
        try { if (Mascota.on() && !Estreno.quieta) MascotaGL.prepara() } catch (ignored: Throwable) { }
        val start = { if (warm) Intro.whenCalm { go() } else go() }
        val lp = { ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }; val sitio = stage.parent as ViewGroup
        // (lo que va por delante de todo, encima de la pantalla nativa, el fondo, la barra y las ventanas; y encima, la capa que tapa)
        sitio.clipChildren = false   // (Nova salta por encima de la hora, y tu Inicio llega hasta la barra, que aún está subiendo)
        val t = Telon(activity); t.translationZ = 290f; sitio.addView(t, lp()); telon = t
        val v = IntroView(activity, start); v.translationZ = 300f; sitio.addView(v, lp()); introView = v
        Estreno.pon(v, t); Estreno.anda()
        // (si su capa tarda en salir, Órbita arranca igual, poco después de verse la pantalla; si no avisa, lo de debajo no espera
        //  más de segundo y medio; y por si no termina sola)
        val h = android.os.Handler(android.os.Looper.getMainLooper()); val g = Intro.gen
        stage.post { h.postDelayed({ start() }, 300) }
        h.postDelayed({ if (Intro.gen == g) Intro.calm() }, 1500)
        // (si justo entonces se está abriendo, se la deja acabar)
        h.postDelayed({ if (Intro.gen == g) { if (Estreno.abriendose()) h.postDelayed({ if (Intro.gen == g) introHide() }, 4000L * Estreno.calma) else introHide() } }, 14000L * Estreno.calma)
        return true
    }
    private fun introHide() {
        if (!introUp) return
        introUp = false; introState = "hecho"; Intro.gone = Intro.now()
        // (8.2 · cómo ha ido, en el registro de Android: así se puede medir también sin la página de las pruebas)
        try { android.util.Log.i("Orbita", "entrada " + Intro.times() + " " + Estreno.info()) } catch (ignored: Throwable) { }
        val v = introView; introView = null; val t = telon; telon = null
        try { (stage.parent as? ViewGroup)?.clipChildren = true; v?.stop(); (v?.parent as? ViewGroup)?.removeView(v); (t?.parent as? ViewGroup)?.removeView(t) } catch (ignored: Throwable) { }
        Intro.down(); Estreno.acaba()
    }

    /** 6.1 · Si Órbita no puede arrancar: lo dice (como la página de arranque de antes), en vez de quedarse en negro. */
    private fun fallo(t: Throwable) {
        try {
            val d = activity.resources.displayMetrics.density
            val box = android.widget.LinearLayout(activity)
            box.orientation = android.widget.LinearLayout.VERTICAL
            box.gravity = android.view.Gravity.CENTER
            box.setPadding((32 * d).toInt(), (32 * d).toInt(), (32 * d).toInt(), (32 * d).toInt())
            box.setBackgroundColor(0xFF06050B.toInt())
            box.isClickable = true
            box.translationZ = 400f
            fun line(text: String, sp: Float, bold: Boolean, alpha: Float) = android.widget.TextView(activity).apply {
                this.text = text; textSize = sp; setTextColor(0xFFE9E6F5.toInt()); this.alpha = alpha
                gravity = android.view.Gravity.CENTER; if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, (7 * d).toInt(), 0, (7 * d).toInt())
            }
            box.addView(line("Órbita no ha podido arrancar", 18f, true, 1f))
            box.addView(line("Ciérrala del todo y vuelve a abrirla. Tus canciones y ajustes siguen guardados en el móvil.", 16f, false, 1f))
            box.addView(line(t.message ?: t.javaClass.simpleName, 13f, false, 0.6f))
            val b = android.widget.Button(activity)
            b.text = "Probar otra vez"; b.isAllCaps = false; b.setTextColor(0xFFFFFFFF.toInt())
            b.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 999 * d; setColor(0xFF7C5CFF.toInt()) }
            b.setOnClickListener { try { activity.recreate() } catch (ignored: Throwable) { } }
            box.addView(b, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (6 * d).toInt() })
            (stage.parent as ViewGroup).addView(box, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } catch (ignored: Throwable) { }
    }

    /** Al abrirse la pantalla de Órbita (la llama [Anfitrion]; [fresh]: de cero, no vuelta a crear por Android). */
    fun load(fresh: Boolean = false) {
        try { Store.init(context) } catch (ignored: Throwable) { }
        // 5.4 · Órbita es solo Android: arranca en cuanto la pantalla está lista (si Android vuelve a crear la pantalla con
        // la app ya en marcha, se pone en la nueva)
        var started = false
        val go = {
            if (!started && !activity.isDestroyed) {
                started = true
                Intro.begun = android.os.SystemClock.uptimeMillis()
                try { Nativo.start(activity, this) } catch (t: Throwable) { introHide(); fallo(t) }
            }
        }
        // la animación al abrir (una de las ocho), si no está quitada en Ajustes, encima de todo; Órbita arranca debajo en cuanto
        // se ve. La primera vez en este proceso y (8.1) cada vez que se abre Órbita desde su icono, aunque ya estuviera en
        // marcha (con la música sonando, por ejemplo); no si Android solo ha vuelto a crear la pantalla (al girar el móvil)
        // ni si se abre por otra cosa con Órbita en marcha (la notificación, el despertador, algo compartido)
        val warm = Nativo.on
        val icon = try { activity.intent?.let { it.action == android.content.Intent.ACTION_MAIN && it.hasCategory(android.content.Intent.CATEGORY_LAUNCHER) } ?: false } catch (t: Throwable) { false }
        val intro = (!warm || (fresh && icon)) && !(try { Prefs.bool("introOff", false) } catch (t: Throwable) { false })
        // (sin ella, Órbita arranca justo después de verse la pantalla: así no se queda la de inicio de Android más rato)
        if (intro) {
            val si = try { introShow(go, warm) } catch (t: Throwable) { Nativo.note("entrada: $t"); introHide(); false }
            if (!si) { introState = "no"; Intro.down(); stage.post { go() } }
        } else {
            introState = "no"
            Intro.up = false
            stage.post { go() }
        }
        // (lo que se toca en las pantallas lo atiende Android: lo pone Nativo al arrancar)
        UiState.emit = { _, _ -> }
        // 5.3 · el grano del fondo, preparado ya (unos milisegundos, fuera del hilo de la pantalla)
        try { val d = activity.resources.displayMetrics.density; Thread({ try { Noise.make(d) } catch (ignored: Throwable) { } }, "orbita-grano").start() } catch (ignored: Throwable) { }
        // 5.1 · lo que va entendiendo y cómo acabó, a la app (lo que se va entendiendo, como mucho cada 150 ms)
        var partAt = 0L
        Ear.onPartial = { t ->
            val now = android.os.SystemClock.uptimeMillis()
            if (now - partAt >= 150) { partAt = now; UiState.send("earPart") { it.put("text", t) } }
        }
        Ear.onEnd = { text, alts, code ->
            earBack.isEnabled = false
            val a = JSArray(); for (x in alts) a.put(x)
            UiState.send("earEnd") { it.put("text", text); it.put("alts", a); it.put("code", code) }
        }
        // «atrás» mientras escucha: deja de escuchar (y nada más)
        try { activity.onBackPressedDispatcher.addCallback(activity, earBack) } catch (ignored: Throwable) { }
    }

    private val earBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { Ear.cancel(); isEnabled = false }
    }

    // la app se va (o se apaga la pantalla) mientras escucha: deja de escuchar (pedir el permiso también la deja en
    // pausa un momento: eso no cuenta)
    fun onResume() {
        try { if (Nativo.on) Nativo.onBack() } catch (ignored: Throwable) { }
    }

    fun onPause() {
        try { if (Nativo.on) Nativo.onAway() } catch (ignored: Throwable) { }
        if (!Ear.asking && Ear.step != "perm" && (Ear.on || Ear.busy)) { Ear.cancel(); earBack.isEnabled = false }
    }

    // la app se cierra: suelta el reconocimiento de voz
    fun onDestroy() {
        try { introHide() } catch (ignored: Throwable) { }
        try { Ear.release() } catch (ignored: Throwable) { }
        try { Mind.release() } catch (ignored: Throwable) { }
    }

    // ---------------------------------------------------------------- 5.1 · Nova te escucha
    private var earHost: ComposeView? = null
    // (antes de preguntar por el micrófono: ¿ya se le había dicho que no una vez? Si se le vuelve a decir que no, Android
    // ya no pregunta más, y Órbita se acuerda para ir directa a la ventana de Google, sin asomar el recuadro)
    private var micWhy = false
    private fun earPrefs() = context.getSharedPreferences("orbita_oido", android.content.Context.MODE_PRIVATE)
    private fun micRationale(): Boolean = try { androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, android.Manifest.permission.RECORD_AUDIO) } catch (t: Throwable) { false }
    private fun ensureEarHost() {
        if (earHost != null) return
        val v = ComposeView(activity)
        v.setContent { EarLayer() }
        v.visibility = View.GONE
        v.translationZ = 45f   // (por encima de las ventanas)
        val wv = stage
        (wv.parent as ViewGroup).addView(v, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        earHost = v; Ear.host = v
    }

    /** Fase 4, parte 2 · Escuchar desde la Órbita nativa (sin la web): lo mismo que «listen», con su permiso. */
    internal fun nativoListen(who: String, lite: Boolean, offline: Boolean): String {
        if (Ear.busy) return "busy"
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(context)) return "norec"
        ensureEarHost()
        val go = { Ear.open(who, lite, false); Ear.start(context, "es-ES", offline); earBack.isEnabled = true }
        if (androidx.core.content.ContextCompat.checkSelfPermission(activity, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (earPrefs().getBoolean("nunca", false) && !micRationale()) return "denied"
            micWhy = micRationale()
            Ear.ask(who, lite); earBack.isEnabled = true
            Actos.launch(activity, androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), android.Manifest.permission.RECORD_AUDIO) { ok ->
                val wanted = Ear.asking
                if (ok && wanted) { Ear.asking = false; go(); return@launch }
                if (wanted && micWhy && !micRationale()) try { earPrefs().edit().putBoolean("nunca", true).apply() } catch (ignored: Throwable) { }
                Ear.close(); earBack.isEnabled = false
                if (wanted) Nativo.toast("Sin permiso para el micrófono no puedo escucharte.")
            }
            return "perm"
        }
        if (earPrefs().contains("nunca")) earPrefs().edit().remove("nunca").apply()
        go()
        return "ok"
    }

    private fun place() {
        val v = host ?: return
        val wv = stage
        val pw = maxOf(1, (w * dpr).roundToInt())
        val ph = maxOf(1, (h * dpr).roundToInt())
        val lp = v.layoutParams
        if (lp.width != pw || lp.height != ph) { lp.width = pw; lp.height = ph; v.layoutParams = lp }
        v.x = wv.x + x * dpr
        v.y = wv.y + y * dpr
    }

    // ---- 5.3 · la capa de abajo: el fondo y la barra de abajo. Justo encima de la web (debajo de la pantalla nativa, las
    // ventanas y el oído), del tamaño de la web entera
    private var baseHost: ComposeView? = null
    private fun ensureBaseHost() {
        if (baseHost != null) return
        val v = ComposeView(activity)
        v.setContent { OrbitaBase() }
        v.visibility = View.GONE
        // (lo que se toca aquí le llega a la web: lo que lee TalkBack, también lo de la web, que es lo que se toca)
        v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val wv = stage
        val parent = wv.parent as ViewGroup
        parent.addView(v, parent.indexOfChild(wv) + 1, ViewGroup.LayoutParams(maxOf(1, wv.width), maxOf(1, wv.height)))
        baseHost = v
        placeBase()
        wv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> try { placeBase() } catch (ignored: Throwable) { } }
    }
    private fun placeBase() {
        val v = baseHost ?: return
        val wv = stage
        // 9.0 · hasta abajo del todo, también con el teclado: el fondo no se encoge y la barra se queda debajo de él
        val alto = maxOf(1, wv.height, (wv.parent as? View)?.height ?: 0)
        val lp = v.layoutParams
        if (lp.width != wv.width || lp.height != alto) { lp.width = maxOf(1, wv.width); lp.height = alto; v.layoutParams = lp }
        v.x = wv.x; v.y = wv.y
    }

    private fun ensureHost() {
        if (host != null) return
        val v = ComposeView(activity)
        v.setContent { OrbitaScreens() }
        v.visibility = View.GONE
        (stage.parent as ViewGroup).addView(v, ViewGroup.LayoutParams(1, 1))
        host = v
    }

}
