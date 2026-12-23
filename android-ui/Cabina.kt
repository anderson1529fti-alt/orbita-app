package __PACKAGE__

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 7.0 beta 2 · La Cabina de DJ: el remix a tu manera, con la ayuda de Nova. Se abre desde «Crear un remix» (con las
 * canciones elegidas), desde un remix hecho («Retocar en la Cabina») o desde un proyecto guardado.
 *
 * - Las canciones, en el orden del remix, con su ritmo (BPM), su tono (8A, 9B…) y una marca entre cada dos: verde si
 *   casan, amarilla si casan con un ajuste (medio tono) y roja si sería forzado. Se suben y bajan con las flechas.
 * - «La órbita de los tonos»: la rueda de los tonos dibujada como dos órbitas (fuera las mayores, dentro las menores), con
 *   cada canción como un planeta y el camino del remix de una a otra.
 * - Tocar una canción: su trozo, sobre la fuerza de cada compás; se arrastran el principio y el final.
 * - Tocar el paso entre dos: el tipo (Auto, Fundido, Filtro, Bucle, Eco, Corte o Personalizado), cuántos compases dura y
 *   las curvas de volumen, graves y filtro de las dos (en «Personalizado», se arrastran sus puntos); «Escuchar el paso»
 *   hace solo ese trozo y lo pone.
 * - «Guardar proyecto» (y al hacer el remix, se guarda solo): sale en «Crear un remix» para volver otro día.
 *
 * Lo que no se toca lo decide Nova (como en el remix de siempre). El motor está en NovaRemix (Opts.order, segT, tType,
 * tBars y curves; preview para escuchar un paso).
 *
 * 7.0 beta 3 · con el separador de voces ([Voces]): el paso «Mashup» (la voz de la nueva sobre la música de la que se
 * va), en fundidos y filtros quitar la voz de la que se va, la curva «Voz» en «Personalizado» y una canción sin su voz.
 *
 * 8.0 fase 1 · la Cabina crece y pasa a ser el Estudio (Nova DJ Studio): efectos en cada canción y en el total (el motor
 * está en NovaFx: 30 efectos con sus mandos), y si Nova pone los suyos. Se guarda con el proyecto.
 */
internal object Cabina {
    /**
     * El paso elegido entre dos canciones (t: NovaRemix.BLEND…MASHUP, o -1 si lo elige Nova; x: compases; c: sus curvas
     * si es «personal»; v: la voz de la que se va en fundidos y filtros: -1 lo que elija Nova, 0 se queda, 1 se quita).
     */
    class Paso(val t: Int, val x: Int, val c: FloatArray?, val v: Int = -1)

    val ids = mutableStateListOf<String>()
    /** 8.2 beta 5 · Las que hacen falta en el Estudio: basta una (las demás se añaden dentro). */
    const val MIN = 1
    /** 8.2 beta 5 · La lista para añadir canciones, abierta, y lo que buscas en ella. */
    var anadir by mutableStateOf(false)
    var anadirQ by mutableStateOf("")
    private val songs = HashMap<String, NovaRemix.Song>()          // lo escuchado, tal cual
    /** El trozo elegido de cada canción: {desde, hasta} en segundos de la canción. */
    val seg = mutableStateMapOf<String, DoubleArray>()
    /** Los pasos elegidos, por las dos canciones («a>b»: si cambias el orden, los de otras parejas vuelven a «Auto»). */
    val pasos = mutableStateMapOf<String, Paso>()
    /** (7.0 beta 3) las canciones que van sin su voz */
    val noVoz = mutableStateMapOf<String, Boolean>()
    /** (8.0 fase 6) el volumen de las pistas de cada canción (por su id): {voz, batería, bajo, resto}, de 0 a 1 */
    val niveles = mutableStateMapOf<String, FloatArray>()
    /** (8.0 fase 6) la pista que se está escuchando: «<id>|<pista>» (vacío: ninguna) */
    var pistaPv by mutableStateOf(""); private set
    /** (8.0 fase 6) lo que tardará en separar el remix (s, más o menos) y si separa pistas */
    var sepEst by mutableIntStateOf(0); private set
    var sepPistas by mutableStateOf(false); private set
    /** (8.0) los efectos tuyos de cada canción (por su id), en orden */
    val fx = mutableStateMapOf<String, List<NovaFx.Spec>>()
    /** (8.0) los tuyos del total (null: los de Nova) */
    var fxTotal by mutableStateOf<List<NovaFx.Spec>?>(null); private set
    /** (8.0) Nova pone sus efectos (en los pasos y en el total) */
    var novaFx by mutableStateOf(true); private set
    /** (8.0 fase 4) Nova toca su sintetizador (subidas, golpes, caídas de graves, redobles…) */
    var novaSynth by mutableStateOf(true); private set
    /** (8.0 fase 7) el mastering de Nova y su volumen final (-14 LUFS como las plataformas · -9 fuerte, de club) */
    var master by mutableStateOf(true); private set
    var masterLufs by mutableStateOf(-14.0); private set
    /** (8.0 fase 4) el sonido de Nova que se está escuchando en el Estudio (vacío: ninguno) */
    var sonPv by mutableStateOf(""); private set
    /** (8.0) dónde está abierta la lista para añadir un efecto («s:<id>» o «total»; vacío: cerrada) y qué familia enseña */
    var fxAdd by mutableStateOf("")
    var fxFam by mutableStateOf("filtros")
    /** (8.0 fase 2) el mando que se mueve con el tiempo: «where|k|mando» (vacío: ninguno) */
    var fxAuto by mutableStateOf("")
    /** (8.0 fase 2) los puntos de una curva dibujada */
    const val NPTS = 33
    /** (7.0 beta 3) lo que hay que separar en el remix (s de sonido) */
    var sepSecs by mutableDoubleStateOf(0.0); private set
    var plan by mutableStateOf<NovaRemix.Plan?>(null); private set
    var ver by mutableIntStateOf(0); private set
    var total by mutableDoubleStateOf(0.0); private set
    var sel by mutableStateOf("")
    var busy by mutableStateOf(false); private set
    var step by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var err by mutableStateOf(""); private set
    var projId by mutableStateOf(""); private set
    var name by mutableStateOf(""); private set
    var projVer by mutableIntStateOf(0); private set
    /** La curva que se mueve con el dedo en un paso «personal»: 0 volumen, 1 graves, 2 filtro, 3 voz. */
    var curveKind by mutableIntStateOf(0)
    // escuchar un paso
    var pvState by mutableStateOf(""); private set     // "" · "haciendo" · "sonando"
    var pvIdx by mutableIntStateOf(-1); private set
    var pvDur = 0.0; private set
    var pvSep by mutableStateOf(false); private set
    private var mp: MediaPlayer? = null
    private var pvGen = 0
    @Volatile private var stopListen = false
    private val main = Handler(Looper.getMainLooper())

    fun key(i: Int): String = if (i >= 0 && i + 1 < ids.size) ids[i] + ">" + ids[i + 1] else ""
    fun raw(id: String): NovaRemix.Song? = songs[id]

    // ---------------------------------------------------------------- abrir
    /** Con estas canciones: Nova las escucha y las ordena (o en este orden, con keep). */
    fun open(list: List<String>, keep: Boolean = false, project: Map<String, Any?>? = null, from: NovaRemix.Plan? = null) {
        if (busy) { Ventanas.open("cabina"); return }
        stopPv()
        val ok = list.filter { Lib.byId(it) != null }.distinct().take(Remix.MAX)
        // (8.2 beta 5 · con cualquier canción: basta una; las demás se añaden dentro)
        if (ok.size < MIN) { Nativo.toast("Elige una canción de tu biblioteca"); return }
        ids.clear(); ids.addAll(ok); seg.clear(); pasos.clear(); noVoz.clear(); niveles.clear(); sel = ""; err = ""; plan = null; projId = ""; name = ""; anadir = false; anadirQ = ""
        fx.clear(); fxTotal = null; novaFx = true; novaSynth = true; master = true; masterLufs = -14.0; fxAdd = ""; fxAuto = ""
        if (project != null) {
            projId = Json.s(project["id"]); name = Json.s(project["name"])
            Json.obj(project["seg"])?.forEach { (id, v) -> val a = Json.list(v); if (a != null && a.size >= 2) seg[id] = doubleArrayOf(Json.d(a[0]), Json.d(a[1])) }
            Json.obj(project["pasos"])?.forEach { (k, v) ->
                val m = Json.obj(v) ?: return@forEach
                // (las curvas de la beta 2 son 6; desde la beta 3, 8: con las de la voz)
                val c = NovaRemix.full(Json.list(m["c"])?.map { Json.d(it).toFloat() }?.toFloatArray())
                pasos[k] = Paso(Json.d(m["t"]).toInt(), Json.d(m["x"]).toInt(), c, if (m.containsKey("v")) Json.d(m["v"]).toInt() else -1)
            }
            Json.list(project["noVoz"])?.forEach { noVoz[Json.s(it)] = true }
            Json.obj(project["niveles"])?.forEach { (id, v) -> val a = Json.list(v); if (a != null && a.size >= 4) niveles[id] = FloatArray(4) { Json.d(a[it]).toFloat().coerceIn(0f, 1f) } }
            Json.obj(project["fx"])?.forEach { (id, v) -> val l = NovaFx.Spec.lista(Json.s(v)); if (l.isNotEmpty()) fx[id] = l }
            if (project["fxTotal"] != null) fxTotal = NovaFx.Spec.lista(Json.s(project["fxTotal"]))
            (project["novaFx"] as? Boolean)?.let { novaFx = it }
            (project["novaSynth"] as? Boolean)?.let { novaSynth = it }
            (project["master"] as? Boolean)?.let { master = it }
            (project["masterLufs"] as? Number)?.let { masterLufs = if (it.toDouble() > -11) -9.0 else -14.0 }
        }
        if (from != null) {
            for (s in from.order) if (s.barT.isNotEmpty()) seg[s.id] = doubleArrayOf(s.barT[min(s.body, s.barT.size - 1)], s.barT[min(s.body + s.len, s.barT.size - 1)])
            for (i in 0 until from.order.size - 1) {
                val t = from.trans[i]
                val v = if (from.stems && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO)) from.vz.getOrElse(i) { 0 } else -1
                pasos[from.order[i].id + ">" + from.order[i + 1].id] = Paso(t, from.xBars[i], from.curves.getOrNull(i)?.clone(), v)
            }
            for (s in from.order) if (s.inst) noVoz[s.id] = true
            for (s in from.order) s.lv?.let { niveles[s.id] = it.clone() }
            // (8.0 · los efectos tuyos de cada una y del total; los de Nova los vuelve a poner ella)
            for ((i, s) in from.order.withIndex()) { val mine = from.fxDe(i).filter { it.quien != "nova" }.map { it.copia() }; if (mine.isNotEmpty()) fx[s.id] = mine }
            novaFx = from.novaFx
            novaSynth = from.novaSynth
            master = from.master; masterLufs = if (from.masterLufs > -11) -9.0 else -14.0
            if (from.fxTotal.any { it.quien != "nova" }) fxTotal = from.fxTotal.map { it.copia() }
        }
        Toque.tick(); Ventanas.open("cabina")
        listen(!keep)
    }

    /** «Retocar en la Cabina»: el remix que acaba de hacer Nova, tal cual, para cambiarlo. */
    fun fromPlan(p: NovaRemix.Plan) = open(p.order.map { it.id }, keep = true, from = p)

    fun close() { if (busy) stopListen = true; stopPv(); Ventanas.gone("cabina") }

    private fun listen(auto: Boolean) {
        busy = true; step = "Empezando…"; prog = 0f; stopListen = false
        val want = ids.toList()
        val th = Thread({
            try {
                val got = ArrayList<NovaRemix.Song>()
                for ((i, id) in want.withIndex()) {
                    if (stopListen) throw InterruptedException()
                    main.post { prog = i / want.size.toFloat() }
                    val s = Remix.hear(id) { t -> main.post { step = "Escuchando «$t» (${i + 1} de ${want.size})" } } ?: continue
                    got.add(s)
                }
                var order = want.filter { id -> got.any { it.id == id } }
                // (Nova las ordena: el orden de su mejor plan)
                if (auto && got.size >= 2) {
                    val op = NovaRemix.Opts(); op.perSong = Remix.perSong(); op.style = Remix.styleIdx(); op.perso = Remix.persoIdx()
                    order = NovaRemix.plan(got.map { it.copy() }, op).order.map { it.id }
                }
                main.post {
                    for (s in got) songs[s.id] = s
                    while (songs.size > 40) songs.remove(songs.keys.first { it !in order })
                    ids.clear(); ids.addAll(order)
                    busy = false; step = ""; prog = 1f
                    if (ids.size < MIN) err = "No he podido escuchar la canción."
                    replan()
                }
            } catch (e: InterruptedException) {
                main.post { busy = false; step = ""; Ventanas.gone("cabina") }
            } catch (e: Throwable) {
                Nativo.note("cabina: ${e.javaClass.simpleName}: ${e.message}")
                main.post { busy = false; step = ""; err = e.message ?: "No he podido escuchar las canciones" }
            }
        }, "orbita-cabina")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    // ---------------------------------------------------------------- el plan
    /** Lo elegido, para el motor (lo que no está elegido lo decide Nova). */
    fun opts(): NovaRemix.Opts {
        val n = ids.size
        val op = NovaRemix.Opts(); op.perSong = Remix.perSong(); op.style = Remix.styleIdx()
        // (8.0 fase 5 · su personalidad y, de lo que le has pedido con tus palabras, «melódico»)
        op.perso = Remix.persoIdx(); Remix.pideOpts(op, cabina = true)
        op.order = IntArray(n) { it }
        val sg = arrayOfNulls<DoubleArray>(n); for (i in 0 until n) sg[i] = seg[ids[i]]
        op.segT = sg
        op.stems = Voces.usable()
        op.noVoz = BooleanArray(n) { noVoz[ids[it]] == true }
        // (8.0 fase 6 · las 4 pistas, y el volumen de las de cada canción)
        op.pistas = Pistas.usable()
        op.niveles = Array(n) { niveles[ids[it]] }
        // (8.0 · los efectos)
        op.novaFx = novaFx
        op.novaSynth = novaSynth
        // (8.0 fase 7 · el mastering)
        op.master = master; op.masterLufs = masterLufs
        op.fx = Array(n) { i -> fx[ids[i]]?.let { NovaFx.Spec.json(it) } }
        op.fxTotal = fxTotal?.let { NovaFx.Spec.json(it) }
        if (n >= 2) {
            op.tType = IntArray(n - 1) { i -> pasos[key(i)]?.t ?: -1 }
            op.tBars = IntArray(n - 1) { i -> pasos[key(i)]?.x ?: 0 }
            val cv = arrayOfNulls<FloatArray>(n - 1); for (i in 0 until n - 1) cv[i] = pasos[key(i)]?.c
            op.curves = cv
            op.tVoz = IntArray(n - 1) { i -> pasos[key(i)]?.v ?: -1 }
        }
        return op
    }

    /** Vuelve a hacer el plan con lo elegido (es rápido: no escucha nada). */
    fun replan() {
        val list = ids.mapNotNull { id -> songs[id]?.copy() }
        if (list.isEmpty() || list.size != ids.size) { plan = null; ver++; return }
        try {
            val pl = NovaRemix.plan(list, opts())
            plan = pl
            try {
                val r = NovaRemix.Renderer(pl, NovaAudioEngine.DecoderFactory { _ -> throw IllegalStateException("(solo para medir)") }, NovaRemix.Voices())
                total = r.total / NovaRemix.SR.toDouble(); sepSecs = if (pl.stems || pl.pistas) r.sepSecs() else 0.0
                sepPistas = r.sepMask() and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0
                sepEst = if (sepPistas) Pistas.estSecs(r) else Voces.estSecs(sepSecs)
            } catch (e: Throwable) { total = 0.0; sepSecs = 0.0; sepEst = 0; sepPistas = false }
        } catch (e: Throwable) {
            Nativo.note("cabina: plan: ${e.javaClass.simpleName}: ${e.message}")
            err = "No he podido montar el remix con esto: ${e.message}"
        }
        ver++
    }

    fun select(what: String) { sel = if (sel == what) "" else what; Toque.tick() }

    fun move(i: Int, d: Int) {
        val j = i + d
        if (busy || i !in ids.indices || j !in ids.indices) return
        val a = ids[i]; ids[i] = ids[j]; ids[j] = a
        Nativo.haptic(longArrayOf(0, 6)); replan()
    }

    /** 8.2 beta 5 · Añadir una canción al Estudio (al final): la escucha —si ya la escuchó, al momento— y rehace el plan. */
    fun add(id: String) {
        if (busy || id in ids || Lib.byId(id) == null) return
        if (ids.size >= Remix.MAX) { Nativo.toast("En un remix van como mucho ${Remix.MAX} canciones"); return }
        ids.add(id); sel = ""; Toque.tick()
        if (songs.containsKey(id)) replan() else listen(false)
    }

    fun remove(i: Int) {
        if (busy || i !in ids.indices) return
        if (ids.size <= MIN) { Nativo.toast("Deja al menos una canción"); return }
        val id = ids.removeAt(i); seg.remove(id); sel = ""
        replan()
    }

    /** «Nova lo ordena»: el orden de su mejor plan (los pasos de las parejas que siguen juntas se quedan). */
    fun autoOrder() {
        val list = ids.mapNotNull { id -> songs[id]?.copy() }
        if (busy || list.size < 2) return
        val op = NovaRemix.Opts(); op.perSong = Remix.perSong(); op.style = Remix.styleIdx(); op.perso = Remix.persoIdx()
        val order = NovaRemix.plan(list, op).order.map { it.id }
        ids.clear(); ids.addAll(order); sel = ""
        Toque.tick(); replan()
    }

    /** El paso i: t = -1 vuelve a «Auto» (lo decide Nova); x = 0, los compases de ahora. */
    fun setTrans(i: Int, t: Int, x: Int = 0) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        val k = key(i)
        val o = pasos[k]
        if (t < 0) { if (o != null && o.v >= 0) pasos[k] = Paso(-1, 0, null, o.v) else pasos.remove(k); replan(); return }
        if (t == NovaRemix.MASHUP && !Voces.usable()) { Nativo.toast(if (Voces.ready()) "Enciende «Voces separadas» para hacer un mashup" else "Para el mashup hace falta el separador de voces: descárgalo en «Voces separadas», más arriba", 4200); return }
        val xx = if (x > 0) x else pl.xBars[i].takeIf { pl.trans[i] == t || over(t) == over(pl.trans[i]) } ?: if (over(t)) 8 else if (t == NovaRemix.CORTE) 1 else 2
        val c = if (t == NovaRemix.PERSONAL) o?.c ?: NovaRemix.full(pl.curves.getOrNull(i)) ?: curvesOf(i).clone() else null
        pasos[k] = Paso(t, xx, c, o?.v ?: -1)
        Toque.tick(); replan()
    }
    /** (7.0 beta 3) La voz de la que se va en el paso i (fundido o filtro): -1 lo que elija Nova, 0 se queda, 1 se quita. */
    fun setVoz(i: Int, v: Int) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        val k = key(i); val o = pasos[k]
        if (v < 0 && (o == null || o.t < 0)) pasos.remove(k) else pasos[k] = Paso(o?.t ?: -1, o?.x ?: 0, o?.c, v)
        Toque.tick(); replan()
    }
    /** (7.0 beta 3) Una canción sin su voz (solo su música), o con ella. */
    fun setNoVoz(id: String, on: Boolean) {
        if (on && !Voces.usable()) { Nativo.toast("Para quitarle la voz hace falta el separador de voces", 3600); return }
        if (on) noVoz[id] = true else noVoz.remove(id)
        Toque.tick(); replan()
    }
    /** (8.0 fase 6) El volumen de una pista de una canción (0 voz, 1 batería, 2 bajo, 3 lo demás): 1, 0,5 o 0. */
    fun setNivel(id: String, k: Int, v: Float) {
        if (k !in 0..3) return
        if (!Pistas.usable()) { Nativo.toast(if (Pistas.ready()) "Enciende «Las 4 pistas» para tocar sus pistas" else "Para tocar sus pistas hace falta el separador de pistas: descárgalo en «Las 4 pistas», más arriba", 4200); return }
        val a = niveles[id]?.clone() ?: floatArrayOf(1f, 1f, 1f, 1f)
        a[k] = v.coerceIn(0f, 1f)
        if (a.all { it >= 0.999f }) niveles.remove(id) else niveles[id] = a
        Toque.tick(); replan()
    }
    /** (8.0 fase 6) La siguiente: sí → flojo → no → sí. */
    fun nextNivel(id: String, k: Int) {
        val v = niveles[id]?.getOrNull(k) ?: 1f
        setNivel(id, k, if (v >= 0.99f) 0.5f else if (v > 0.01f) 0f else 1f)
    }
    /** Lo que dura el paso i (compases), con el tipo de ahora. */
    fun setX(i: Int, x: Int) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        val k = key(i); val o = pasos[k]
        pasos[k] = Paso(o?.t?.takeIf { it >= 0 } ?: pl.trans[i], x, o?.c, o?.v ?: -1)
        Toque.tick(); replan()
    }
    /** Un punto de una curva del paso i (c: 0–5, k: 0–4, v: 0–1); el paso pasa a «personal». Sin replan (al soltar). */
    fun setCurve(i: Int, c: Int, k: Int, v: Float) {
        val pl = plan ?: return
        if (i !in pl.trans.indices || c !in 0 until NovaRemix.NCURVE || k !in 0 until NovaRemix.NPT) return
        val kk = key(i); val o = pasos[kk]
        val mine = o?.takeIf { it.t == NovaRemix.PERSONAL }
        val cur = NovaRemix.full(mine?.c) ?: curvesOf(i)
        val nc = cur.clone(); nc[c * NovaRemix.NPT + k] = v.coerceIn(0f, 1f)
        pasos[kk] = Paso(NovaRemix.PERSONAL, mine?.x ?: if (over(pl.trans[i])) pl.xBars[i] else 8, nc, o?.v ?: -1)
    }
    /** Las curvas que se ven del paso i: las tuyas si es «personal»; si no, más o menos lo que hace ese paso. */
    fun curvesOf(i: Int): FloatArray {
        val pl = plan ?: return NovaRemix.shape(NovaRemix.BLEND)
        val oc = NovaRemix.full(pasos[key(i)]?.takeIf { it.t == NovaRemix.PERSONAL }?.c)
        if (oc != null && pl.trans.getOrNull(i) == NovaRemix.PERSONAL) return oc
        val t = pl.trans.getOrNull(i) ?: NovaRemix.BLEND
        return if (t == NovaRemix.PERSONAL) NovaRemix.full(pl.curves.getOrNull(i)) ?: NovaRemix.shape(NovaRemix.BLEND) else NovaRemix.shape(t, pl.vz.getOrElse(i) { 0 })
    }
    fun over(t: Int): Boolean = t == NovaRemix.BLEND || t == NovaRemix.FILTRO || t == NovaRemix.PERSONAL || t == NovaRemix.MASHUP

    /** El trozo de la canción i: desde el compás body, len compases. */
    fun setSegBars(i: Int, body: Int, len: Int) {
        val s = plan?.order?.getOrNull(i) ?: return
        if (s.barT.size < 2) return
        val b = body.coerceIn(0, s.barT.size - 2); val e = (b + len).coerceIn(b + 1, s.barT.size - 1)
        seg[s.id] = doubleArrayOf(s.barT[b], s.barT[e])
        replan()
    }
    fun resetSeg(id: String) { seg.remove(id); Toque.tick(); replan() }
    /** (8.0 fase 3) El trozo de la canción i pasa a ser su parte j (la que ha encontrado Nova al escucharla). */
    fun setPart(i: Int, j: Int) {
        val s = plan?.order?.getOrNull(i) ?: return
        val sb = s.secBars(); if (j !in sb.indices) return
        val to = if (j + 1 < sb.size) sb[j + 1] else s.bars()
        Toque.tick(); setSegBars(i, sb[j], max(4, to - sb[j]))
    }
    /** (8.0 fase 3) Los nombres de las partes de s: «Intro», «Estrofa 1», «Estribillo 2»… (con número si hay más de una). */
    fun partNames(s: NovaRemix.Song): List<String> {
        val k = s.secK.map { it.toInt().coerceIn(0, NovaRemix.Frases.NOMBRE.size - 1) }
        val tot = k.groupingBy { it }.eachCount(); val seen = HashMap<Int, Int>()
        return k.map { kk -> val n = (seen[kk] ?: 0) + 1; seen[kk] = n; NovaRemix.Frases.NOMBRE[kk] + if ((tot[kk] ?: 0) > 1) " $n" else "" }
    }

    // ---------------------------------------------------------------- 8.0 · los efectos
    /** Los efectos tuyos de una canción («s:<id>») o del total («total»). */
    fun fxOf(where: String): List<NovaFx.Spec> = if (where == "total") fxTotal ?: emptyList() else fx[where.removePrefix("s:")] ?: emptyList()
    private fun putFx(where: String, l: List<NovaFx.Spec>, re: Boolean = true) {
        if (where == "total") fxTotal = l else { val id = where.removePrefix("s:"); if (l.isEmpty()) fx.remove(id) else fx[id] = l }
        if (re) replan() else ver++
    }
    /** Los del total que pone Nova ahora (al tocar el total por primera vez se empieza desde ellos, ya como tuyos). */
    private fun novaTotal(): List<NovaFx.Spec> = if (!novaFx) emptyList() else plan?.fxTotal?.filter { it.quien == "nova" }?.map { s -> s.copia().also { it.quien = "" } } ?: emptyList()
    fun fxAddTo(where: String, tipo: String) {
        val t = NovaFx.tipo(tipo) ?: return
        val s = NovaFx.Spec(tipo); s.m = if (t.envio) 0.3f else 1f
        val base = if (where == "total" && fxTotal == null) novaTotal() else fxOf(where)
        fxAdd = ""
        putFx(where, base + s); Toque.tick()
    }
    fun fxDel(where: String, k: Int) { val l = fxOf(where).toMutableList(); if (k !in l.indices) return; l.removeAt(k); fxAuto = ""; putFx(where, l); Toque.tick() }
    fun fxOn(where: String, k: Int, on: Boolean) { val l = fxOf(where).map { it.copia() }; if (k !in l.indices) return; l[k].on = on; putFx(where, l); Toque.tick() }
    fun fxMove(where: String, k: Int, d: Int) {
        val l = fxOf(where).toMutableList(); val j = k + d
        if (k !in l.indices || j !in l.indices) return
        val x = l[k]; l[k] = l[j]; l[j] = x
        fxAuto = ""
        putFx(where, l); Toque.tick()
    }
    /** Mueve un mando (par: su id, o «m» para la mezcla). done: al soltarlo (y entonces vuelve a hacer el plan). */
    fun fxSet(where: String, k: Int, par: String, v: Float, done: Boolean = true) {
        val l = fxOf(where).map { it.copia() }
        if (k !in l.indices) return
        if (par == "m") l[k].m = v.coerceIn(0f, 1f)
        else { val t = NovaFx.tipo(l[k].t) ?: return; val i = t.idx(par); if (i < 0) return; l[k].p[par] = t.p[i].lim(v) }
        putFx(where, l, done)
    }
    fun ponNovaFx(on: Boolean) { novaFx = on; Toque.tick(); replan() }
    fun ponNovaSynth(on: Boolean) { novaSynth = on; Toque.tick(); replan() }
    // (8.0 fase 7) el mastering no cambia el plan: solo cómo sale al final
    fun ponMaster(on: Boolean) { master = on; Toque.tick(); plan?.let { it.master = on } }
    fun ponMasterLufs(v: Double) { masterLufs = if (v > -11) -9.0 else -14.0; Toque.tick(); plan?.let { it.masterLufs = masterLufs } }
    /** Los del total, otra vez los de Nova. */
    fun fxTotalNova() { fxTotal = null; fxAuto = ""; Toque.tick(); replan() }

    // ---------------------------------------------------------------- 8.0 fase 2 · mover un mando con el tiempo
    /** Lo que miden las curvas, en compases: en una canción, su trozo; en el total, todo el remix. */
    fun fxRange(where: String): Float {
        val pl = plan ?: return 16f
        if (where == "total") return max(4.0, total / (240.0 / pl.T)).toFloat()
        val s = pl.order.firstOrNull { "s:" + it.id == where } ?: return 16f
        return max(1, s.len).toFloat()
    }
    private fun parOf(s: NovaFx.Spec, par: String): NovaFx.Par? = if (par == "m") null else NovaFx.tipo(s.t)?.let { t -> t.idx(par).takeIf { it >= 0 }?.let { t.p[it] } }
    /** La curva de un mando en NPTS puntos (de 0 a 1, en la escala de su mando), o null si no tiene. */
    fun fxCurvePts(where: String, k: Int, par: String): FloatArray? {
        val s = fxOf(where).getOrNull(k) ?: return null
        val xv = s.c[par] ?: return null
        val pp = parOf(s, par)
        val cv = NovaFx.Curva.de(xv, NovaFx.Reloj { it }, pp) ?: return null
        val len = fxRange(where)
        return FloatArray(NPTS) { j -> val v = cv.at((len * j / (NPTS - 1f)).toDouble()); if (pp == null) v.coerceIn(0f, 1f) else pp.pos(v) }
    }
    /** Pone la curva de un mando (pts: de 0 a 1 en la escala del mando, de principio a fin; null: la quita). */
    fun fxCurve(where: String, k: Int, par: String, pts: FloatArray?, done: Boolean = true) {
        val l = fxOf(where).map { it.copia() }
        if (k !in l.indices) return
        val s = l[k]
        if (par != "m" && parOf(s, par) == null) return
        if (pts == null || pts.size < 2) s.c.remove(par) else {
            val pp = parOf(s, par); val len = fxRange(where)
            val xv = FloatArray(pts.size * 2)
            for (j in pts.indices) { val u = pts[j].coerceIn(0f, 1f); xv[2 * j] = len * j / (pts.size - 1f); xv[2 * j + 1] = if (pp == null) u else pp.valor(u) }
            s.c[par] = xv
        }
        putFx(where, l, done)
    }
    /** Las rampas hechas: «sube», «baja», «subebaja» y «final» (se queda abajo y sube en el último cuarto). */
    fun fxRamp(where: String, k: Int, par: String, kind: String) {
        val n = NPTS
        val pts = FloatArray(n) { j ->
            val u = j / (n - 1f)
            when (kind) { "baja" -> 1 - u; "subebaja" -> 1 - abs(2 * u - 1); "final" -> if (u < 0.75f) 0f else (u - 0.75f) / 0.25f; else -> u }
        }
        fxCurve(where, k, par, pts); Toque.tick()
    }
    /** Pone el vaivén de un mando: forma (0 a 5), cada (golpes) y cuánto (0 a 1). */
    fun fxVaiven(where: String, k: Int, par: String, forma: Int, cada: Float, cuanto: Float, done: Boolean = true) {
        val l = fxOf(where).map { it.copia() }
        if (k !in l.indices) return
        if (par != "m" && parOf(l[k], par) == null) return
        l[k].v[par] = floatArrayOf(forma.coerceIn(0, NovaFx.FORMAS.size - 1).toFloat(), cada, cuanto.coerceIn(0f, 1f), 0f)
        putFx(where, l, done)
    }
    /** Cómo se mueve un mando: «fijo», «curva» o «vaiven». */
    fun fxModeOf(where: String, k: Int, par: String): String {
        val s = fxOf(where).getOrNull(k) ?: return "fijo"
        return if (s.c.containsKey(par)) "curva" else if (s.v.containsKey(par)) "vaiven" else "fijo"
    }
    /** Cambia cómo se mueve: quieto, con una curva (empieza con una rampa que sube) o con un vaivén (una ola cada compás). */
    fun fxMode(where: String, k: Int, par: String, mode: String) {
        val l = fxOf(where).map { it.copia() }
        if (k !in l.indices) return
        val s = l[k]
        if (par != "m" && parOf(s, par) == null) return
        when (mode) {
            "curva" -> { s.v.remove(par); if (!s.c.containsKey(par)) { putFx(where, l, false); fxRamp(where, k, par, "sube"); return } }
            "vaiven" -> { s.c.remove(par); if (!s.v.containsKey(par)) s.v[par] = floatArrayOf(0f, 4f, 0.5f, 0f) }
            else -> { s.c.remove(par); s.v.remove(par) }
        }
        putFx(where, l); Toque.tick()
    }

    // ---------------------------------------------------------------- hacer el remix
    fun make() {
        if (Remix.busy) { Nativo.toast("Ya estoy haciendo un remix: espera a que acabe"); return }
        if (plan == null || ids.size < MIN) return
        save(auto = true)
        stopPv()
        Remix.picked.clear(); Remix.picked.addAll(ids)
        Ventanas.gone("cabina"); Ventanas.open("remix")
        Remix.start(0L, cab = true)
    }

    // ---------------------------------------------------------------- los proyectos
    fun projects(): List<Map<String, Any?>> = (Json.list(Prefs.get("cabProjects")) ?: emptyList()).mapNotNull { Json.obj(it) }

    private fun defaultName(): String {
        val t = ids.mapNotNull { Lib.byId(it)?.title?.trim() }
        val s = t.take(2).joinToString(" × ") + if (t.size > 2) " y ${t.size - 2} más" else ""
        return if (s.length > 48) s.take(47).trimEnd() + "…" else s
    }

    fun save(auto: Boolean = false) {
        if (ids.size < MIN) return
        val id = projId.ifEmpty { "p" + java.lang.Long.toString(System.currentTimeMillis(), 36) }
        val nm = name.ifEmpty { defaultName() }
        val m = linkedMapOf<String, Any?>(
            "id" to id, "name" to nm, "at" to System.currentTimeMillis(), "style" to Remix.style, "dur" to Remix.durCab, "names" to Remix.names,
            "ids" to ids.toList(), "seg" to seg.mapValues { it.value.toList() },
            "pasos" to pasos.mapValues { (_, p) -> mapOf("t" to p.t, "x" to p.x, "c" to p.c?.toList(), "v" to p.v) },
            "noVoz" to noVoz.filter { it.value && it.key in ids }.keys.toList(),
            "niveles" to niveles.filterKeys { it in ids }.mapValues { it.value.map { v -> v.toDouble() } },
            "fx" to fx.filterKeys { it in ids }.mapValues { NovaFx.Spec.json(it.value) },
            "fxTotal" to fxTotal?.let { NovaFx.Spec.json(it) }, "novaFx" to novaFx, "novaSynth" to novaSynth, "perso" to Remix.perso,
            "master" to master, "masterLufs" to masterLufs)
        val list = projects().filter { Json.s(it["id"]) != id }.toMutableList()
        list.add(0, m)
        Prefs.set("cabProjects", list.take(20))
        projId = id; name = nm; projVer++
        if (!auto) { Toque.tick(); Nativo.toast("Proyecto guardado: lo tienes en «Crear un remix»") }
    }

    fun load(pid: String) {
        val m = projects().firstOrNull { Json.s(it["id"]) == pid } ?: return
        Json.s(m["style"]).takeIf { d -> Remix.STYLES.any { it.first == d } }?.let { Remix.pickStyle(it) }
        Json.s(m["dur"]).takeIf { d -> Remix.DURS_CAB.any { it.first == d } }?.let { Remix.pickDurCab(it) }
        (m["names"] as? Boolean)?.let { Remix.pickNames(it) }
        Remix.pickPerso(Json.s(m["perso"]))   // (8.0 fase 5; los proyectos de antes, sin personalidad)
        val list = Json.list(m["ids"])?.map { Json.s(it) } ?: return
        open(list, keep = true, project = m)
    }

    fun delete(pid: String) {
        Prefs.set("cabProjects", projects().filter { Json.s(it["id"]) != pid })
        if (projId == pid) projId = ""
        projVer++
    }

    // ---------------------------------------------------------------- escuchar un paso
    /** Hace solo el paso i (unos 30 s: el final de la que se va y el principio de la que entra) y lo pone. */
    fun listenPaso(i: Int) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        val act = Nativo.act ?: return
        stopPv()
        val my = ++pvGen
        pvIdx = i; pvState = "haciendo"; pvDur = 0.0; pvSep = false
        if (Player.oyendo()) Player.fadePause()
        Toque.tick()
        val th = Thread({
            try {
                val pv = NovaRemix.preview(pl, i)
                // (7.0 beta 3 · con voces separadas, también al escucharlo; tarda unos segundos más; (8.0 fase 6) y con
                // pistas, si es un paso por pistas o alguna de las dos lleva sus pistas cambiadas)
                val need = NovaRemix.sepNeed(pv)
                val sp4 = if (need and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0) Pistas.separator() else null
                val spv = if (sp4 == null && need and NovaRemix.P_VOZ != 0) Voces.separator() else null
                val sp: NovaRemix.Separator? = sp4 ?: spv
                if (sp != null) main.post { if (my == pvGen) pvSep = true }
                val r = NovaRemix.Renderer(pv, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, NovaRemix.Voices()).sep(sp)
                val f = File(act.cacheDir, "cabina-paso.wav")
                val dur = try { wav(r, f) { my != pvGen } } finally { if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv) }
                main.post {
                    if (my != pvGen) return@post
                    val m = MediaPlayer()
                    try {
                        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        m.setDataSource(f.absolutePath)
                        m.prepare()
                        m.setOnCompletionListener { if (my == pvGen) stopPv() }
                        m.start()
                        mp = m; pvDur = dur; pvState = "sonando"
                    } catch (e: Throwable) {
                        try { m.release() } catch (ignored: Throwable) { }
                        pvState = ""; pvIdx = -1
                        Nativo.toast("No he podido poner el paso")
                    }
                }
            } catch (e: InterruptedException) {
            } catch (e: Throwable) {
                Nativo.note("cabina: paso: ${e.javaClass.simpleName}: ${e.message}")
                main.post { if (my == pvGen) { pvState = ""; pvIdx = -1; Nativo.toast("No he podido preparar el paso") } }
            }
        }, "orbita-cabina-paso")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    /** 8.0 fase 4 · Pone unos segundos de un sonido de Nova (en el tono de la primera canción y al ritmo del remix). Otra vez: lo para. */
    fun listenSon(t: String) {
        if (t !in NovaSynth.TIPOS) return
        if (sonPv == t) { stopPv(); return }
        val act = Nativo.act ?: return
        stopPv()
        val my = ++pvGen
        sonPv = t; pvState = "haciendo"
        if (Player.oyendo()) Player.fadePause()
        Toque.tick()
        val key = plan?.order?.firstOrNull()?.keyOut ?: -1
        val bpm = plan?.T?.takeIf { it in 70.0..180.0 } ?: 120.0
        // (8.0 fase 5 · el ritmo de su caja de ritmos en este remix; 8.2 beta 2: las capas de su banda, en su género)
        val pat = if (NovaBanda.esCapa(t)) NovaRemix.PNAME.getOrNull(plan?.perso ?: -1) ?: "melodic" else plan?.let { NovaRemix.patron(it) } ?: "fiesta"
        val th = Thread({
            try {
                val x = NovaSynth.demo(t, if (key >= 0) key else 21, bpm, pat)
                val f = File(act.cacheDir, "estudio-sonido.wav")
                val dur = wavDe(x, f)
                main.post {
                    if (my != pvGen) return@post
                    val m = MediaPlayer()
                    try {
                        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        m.setDataSource(f.absolutePath)
                        m.prepare()
                        m.setOnCompletionListener { if (my == pvGen) stopPv() }
                        m.start()
                        mp = m; pvDur = dur; pvState = "sonando"
                    } catch (e: Throwable) {
                        try { m.release() } catch (ignored: Throwable) { }
                        pvState = ""; sonPv = ""
                        Nativo.toast("No he podido poner el sonido")
                    }
                }
            } catch (e: Throwable) {
                Nativo.note("estudio: sonido: ${e.javaClass.simpleName}: ${e.message}")
                main.post { if (my == pvGen) { pvState = ""; sonPv = ""; Nativo.toast("No he podido preparar el sonido") } }
            }
        }, "orbita-estudio-sonido")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    /**
     * 8.0 fase 6 · Pone 8 compases de una pista de la canción i del plan (0 voz, 1 batería, 2 bajo, 3 lo demás), sola.
     * Separarla tarda unos segundos. Otra vez: la para.
     */
    fun listenPista(i: Int, k: Int) {
        val pl = plan ?: return
        if (i !in pl.order.indices || k !in 0..3) return
        val tag = pl.order[i].id + "|" + k
        if (pistaPv == tag) { stopPv(); return }
        if (!Pistas.usable()) { Nativo.toast("Para escuchar sus pistas hace falta el separador de pistas", 3600); return }
        val act = Nativo.act ?: return
        stopPv()
        val my = ++pvGen
        pistaPv = tag; pvState = "haciendo"; pvSep = true
        if (Player.oyendo()) Player.fadePause()
        Toque.tick()
        val th = Thread({
            var sp: NovaStems? = null
            try {
                val pv = NovaRemix.solo(pl, i, k)
                sp = Pistas.separator() ?: throw IllegalStateException("no se abre el separador")
                val r = NovaRemix.Renderer(pv, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, NovaRemix.Voices()).sep(sp)
                val f = File(act.cacheDir, "estudio-pista.wav")
                val dur = try { wav(r, f) { my != pvGen } } finally { Pistas.done(r, sp); sp = null }
                main.post {
                    if (my != pvGen) return@post
                    val m = MediaPlayer()
                    try {
                        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        m.setDataSource(f.absolutePath)
                        m.prepare()
                        m.setOnCompletionListener { if (my == pvGen) stopPv() }
                        m.start()
                        mp = m; pvDur = dur; pvState = "sonando"
                    } catch (e: Throwable) {
                        try { m.release() } catch (ignored: Throwable) { }
                        pvState = ""; pistaPv = ""
                        Nativo.toast("No he podido poner la pista")
                    }
                }
            } catch (e: InterruptedException) {
            } catch (e: Throwable) {
                Nativo.note("estudio: pista: ${e.javaClass.simpleName}: ${e.message}")
                main.post { if (my == pvGen) { pvState = ""; pistaPv = ""; Nativo.toast("No he podido preparar la pista") } }
            } finally { try { sp?.close() } catch (ignored: Throwable) { } }
        }, "orbita-estudio-pista")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    /** Un sonido ya hecho (estéreo intercalado) a un WAV de 16 bits: lo que dura (s). */
    private fun wavDe(x: FloatArray, f: File): Double {
        val frames = x.size / 2
        val bb = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x46464952); bb.putInt(36 + frames * 4); bb.putInt(0x45564157); bb.putInt(0x20746d66); bb.putInt(16)
        bb.putShort(1); bb.putShort(2); bb.putInt(NovaRemix.SR); bb.putInt(NovaRemix.SR * 4); bb.putShort(4); bb.putShort(16)
        bb.putInt(0x61746164); bb.putInt(frames * 4)
        for (v in x) bb.putShort((v.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
        java.io.FileOutputStream(f).use { it.write(bb.array()) }
        return frames / NovaRemix.SR.toDouble()
    }

    /**
     * 8.2 beta 2 · Lo que toca su banda en este remix: «batería, bajo, acordes y textura de Deep House, con intro de 8
     * compases» («» sin banda).
     */
    fun bandaText(pl: NovaRemix.Plan): String {
        if (!pl.banda) return ""
        val capas = NovaBanda.CAPAS.filter { c -> pl.sonidos.any { it.t == c } }.map { NovaSynth.nombre(it).lowercase() }
        if (capas.isEmpty()) return ""
        val l = if (capas.size == 1) capas[0] else capas.dropLast(1).joinToString(", ") + " y " + capas.last()
        val gen = NovaRemix.PTITULO.getOrNull(pl.perso) ?: ""
        return l + (if (gen.isNotEmpty()) " de $gen" else "") + (if (pl.introBanda > 0) ", con una intro suya de ${pl.introBanda} compases" else "")
    }

    /** Lo que Nova pone en este remix, contado: «2 subidas, 3 golpes y 1 caída de graves» (sin su banda: esa, en [bandaText]). */
    fun sonidosText(pl: NovaRemix.Plan): String {
        val cnt = LinkedHashMap<String, Int>()
        for (s in pl.sonidos) if (!s.banda()) cnt[s.t] = (cnt[s.t] ?: 0) + 1
        val parts = cnt.map { (t, n) ->
            val w = when (t) {
                "subida" -> if (n == 1) "subida" else "subidas"; "golpe" -> if (n == 1) "golpe" else "golpes"
                "caida" -> if (n == 1) "caída de graves" else "caídas de graves"; "bajada" -> if (n == 1) "bajada" else "bajadas"
                "redoble" -> if (n == 1) "redoble" else "redobles"; "arpegio" -> if (n == 1) "arpegio" else "arpegios"
                "colchon" -> if (n == 1) "colchón" else "colchones"; "ritmo" -> if (n == 1) "ritmo" else "ritmos"
                else -> NovaSynth.nombre(t).lowercase()
            }
            "$n $w"
        }
        return when (parts.size) { 0 -> ""; 1 -> parts[0]; else -> parts.dropLast(1).joinToString(", ") + " y " + parts.last() }
    }

    /** 8.0 fase 5 · Sus arreglos en el remix: «intro y final de DJ, 2 parones y 1 rotura». */
    fun arreglosText(pl: NovaRemix.Plan): String {
        val cnt = LinkedHashMap<String, Int>()
        for (a in pl.arreglos) cnt[a.t] = (cnt[a.t] ?: 0) + 1
        val parts = ArrayList<String>()
        val ini = cnt.containsKey("intro"); val fin = cnt.containsKey("final")
        if (ini && fin) parts.add("intro y final de DJ") else if (ini) parts.add("intro de DJ") else if (fin) parts.add("final de DJ")
        for ((t, n) in cnt) when (t) {
            "paron" -> parts.add(if (n == 1) "1 parón" else "$n parones")
            "rotura" -> parts.add(if (n == 1) "1 rotura" else "$n roturas")
            "variacion" -> parts.add(if (n == 1) "1 variación" else "$n variaciones")
        }
        return when (parts.size) { 0 -> ""; 1 -> parts[0]; else -> parts.dropLast(1).joinToString(", ") + " y " + parts.last() }
    }

    fun stopPv() {
        pvGen++
        val m = mp; mp = null
        if (m != null) { try { m.stop() } catch (ignored: Throwable) { }; try { m.release() } catch (ignored: Throwable) { } }
        pvState = ""; pvIdx = -1; sonPv = ""; pistaPv = ""
    }
    fun pvPos(): Double = try { (mp?.currentPosition ?: 0) / 1000.0 } catch (e: Throwable) { 0.0 }

    /** El paso, a un WAV (16 bits, estéreo, 44,1 kHz): lo que dura (s). */
    private fun wav(r: NovaRemix.Renderer, f: File, cancel: () -> Boolean): Double {
        val buf = FloatArray(4096 * 2)
        val bb = ByteBuffer.allocate(4096 * 4).order(ByteOrder.LITTLE_ENDIAN)
        var frames = 0L
        java.io.BufferedOutputStream(java.io.FileOutputStream(f), 1 shl 16).use { out ->
            try {
                out.write(ByteArray(44))
                while (true) {
                    if (cancel()) throw InterruptedException()
                    val k = r.read(buf, 4096)
                    if (k < 0) break
                    bb.clear()
                    for (i in 0 until k * 2) bb.putShort((buf[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
                    out.write(bb.array(), 0, k * 4)
                    frames += k
                }
            } finally { r.close() }
        }
        val data = frames * 4
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.putInt(0x46464952); h.putInt((36 + data).toInt()); h.putInt(0x45564157); h.putInt(0x20746d66); h.putInt(16)
        h.putShort(1); h.putShort(2); h.putInt(NovaRemix.SR); h.putInt(NovaRemix.SR * 4); h.putShort(4); h.putShort(16)
        h.putInt(0x61746164); h.putInt(data.toInt())
        java.io.RandomAccessFile(f, "rw").use { it.seek(0); it.write(h.array()) }
        return frames / NovaRemix.SR.toDouble()
    }

    // ---------------------------------------------------------------- lo que se dice
    fun pasoName(t: Int): String = when (t) {
        NovaRemix.BLEND -> "Fundido"; NovaRemix.FILTRO -> "Filtro"; NovaRemix.ROLL -> "Bucle"; NovaRemix.ECO -> "Eco"
        NovaRemix.CORTE -> "Corte"; NovaRemix.PERSONAL -> "Personalizado"; NovaRemix.MASHUP -> "Mashup"; else -> "Auto"
    }
    fun pasoDesc(t: Int): String = when (t) {
        NovaRemix.BLEND -> "Las dos suenan a la vez: la nueva entra sin graves, a mitad del paso los graves cambian de una a otra y la de antes se va."
        NovaRemix.FILTRO -> "La que se va se apaga por arriba (cada vez más sorda) mientras la nueva entra por los agudos; sus graves llegan al final."
        NovaRemix.ROLL -> "Un trozo de la que se va se repite cada vez más rápido, con una subida, y la nueva entra de golpe."
        NovaRemix.ECO -> "La que se va se queda en un eco que se aleja y la nueva entra limpia. Sirve aunque los ritmos no se parezcan."
        NovaRemix.CORTE -> "Frenazo de disco en el último golpe y la nueva entra de golpe."
        NovaRemix.MASHUP -> "La voz de la nueva suena sobre la música de la que se va (que se queda sin su voz) y, al final, entra de golpe la música de la nueva."
        else -> "Tú mueves las curvas: el volumen, los graves y el filtro de cada una, a lo largo del paso" + if (Voces.usable()) " (y su voz)." else "."
    }
    fun bars(t: Int, x: Int): String = if (t == NovaRemix.CORTE) "de golpe" else if (x == 1) "1 compás" else "$x compases"
    fun markWord(m: Int): String = when (m) { 0 -> "casan"; 1 -> "con ajuste"; else -> "forzado" }
    fun bpmOf(s: NovaRemix.Song): Int = (songs[s.id]?.bpm ?: (s.bpm / s.m)).roundToInt()
    fun keyText(s: NovaRemix.Song): String = NovaRemix.keyCode(s.key) + if (s.shift != 0) " → " + NovaRemix.keyCode(s.keyOut) + (if (s.shift > 0) " (+½)" else " (−½)") else ""
    /** Por qué casan (o no) a y b, para la Cabina. */
    fun why(a: NovaRemix.Song, b: NovaRemix.Song): String {
        if (!a.fit || !b.fit) return "Van a ritmos muy distintos (${bpmOf(a)} y ${bpmOf(b)} BPM): solo se pueden unir con eco o con corte."
        val ka = NovaRemix.keyCode(a.keyOut); val kb = NovaRemix.keyCode(b.keyOut)
        if (a.keyOut < 0 || b.keyOut < 0) return "No sé el tono de alguna de las dos: escúchalo antes por si acaso."
        val sh = if (b.shift != 0) b else if (a.shift != 0) a else null
        return when (NovaRemix.match(a, b)) {
            0 -> if (ka == kb) "Casan: las dos en $ka y al mismo ritmo." else "Casan: $ka y $kb son vecinas en la rueda, y van al mismo ritmo."
            1 -> if (sh != null) "Casan con un ajuste: «${sh.title}» ${if (sh.shift > 0) "sube" else "baja"} medio tono (${NovaRemix.keyCode(sh.key)} → ${NovaRemix.keyCode(sh.keyOut)}), sin cambiar su ritmo."
                 else "Casan a medias ($ka y $kb): un paso corto o un filtro lo disimula."
            else -> "Chocan: $ka y $kb están lejos en la rueda. Prueba otro orden, o un paso corto (corte o eco)."
        }
    }

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "cabOpen" -> { val a = o.optJSONArray("ids"); open(if (a != null) (0 until a.length()).map { a.getString(it) } else Remix.picked.toList()) }
            "cabRetocar" -> Remix.lastPlan?.let { fromPlan(it) }
            "cabMove" -> move(o.optInt("i"), o.optInt("d", 1))
            "cabAuto" -> autoOrder()
            "cabSel" -> sel = o.optString("sel")
            "cabTrans" -> setTrans(o.optInt("i"), NovaRemix.TNAME.indexOf(o.optString("t")), o.optInt("x", 0))
            "cabX" -> setX(o.optInt("i"), o.optInt("x", 8))
            "cabCurve" -> { setCurve(o.optInt("i"), o.optInt("c"), o.optInt("k"), o.optDouble("v", 0.5).toFloat()); replan() }
            "cabSeg" -> setSegBars(o.optInt("i"), o.optInt("body"), o.optInt("len", 8))
            "cabSegReset" -> plan?.order?.getOrNull(o.optInt("i"))?.let { resetSeg(it.id) }
            "cabParte" -> setPart(o.optInt("i"), o.optInt("j"))
            "cabRemove" -> remove(o.optInt("i"))
            "cabAdd" -> add(o.optString("id"))
            "cabAnadir" -> anadir = o.optBoolean("on", true)
            "cabListen" -> listenPaso(o.optInt("i"))
            "cabStop" -> stopPv()
            "cabSave" -> save()
            "cabLoad" -> load(o.optString("id").ifEmpty { projects().firstOrNull()?.let { Json.s(it["id"]) } ?: "" })
            "cabDel" -> delete(o.optString("id"))
            "cabMake" -> make()
            "cabClose" -> close()
            "cabVoz" -> setVoz(o.optInt("i"), o.optInt("v", -1))
            "cabSinVoz" -> plan?.order?.getOrNull(o.optInt("i"))?.let { setNoVoz(it.id, o.optBoolean("on", true)) }
            "cabNivel" -> plan?.order?.getOrNull(o.optInt("i"))?.let { setNivel(it.id, o.optInt("k"), o.optDouble("v", 1.0).toFloat()) }
            "cabPista" -> listenPista(o.optInt("i"), o.optInt("k"))
            "cabCurveKind" -> curveKind = o.optInt("k")
            "cabFxAdd" -> fxAddTo(o.optString("where"), o.optString("t"))
            "cabFxSet" -> fxSet(o.optString("where"), o.optInt("k"), o.optString("p"), o.optDouble("v", 0.0).toFloat())
            "cabFxDel" -> fxDel(o.optString("where"), o.optInt("k"))
            "cabFxOn" -> fxOn(o.optString("where"), o.optInt("k"), o.optBoolean("on", true))
            "cabNovaFx" -> ponNovaFx(o.optBoolean("on", true))
            "cabSynth" -> ponNovaSynth(o.optBoolean("on", true))
            "cabMaster" -> { if (o.has("on")) ponMaster(o.optBoolean("on", true)); if (o.has("lufs")) ponMasterLufs(o.optDouble("lufs", -14.0)) }
            "cabSon" -> listenSon(o.optString("t"))
            "cabPerso" -> { Remix.pickPerso(o.optString("perso")); replan() }
            "cabBanda" -> { Remix.pickBanda(o.optBoolean("on", true)); replan() }
            "cabFxNova" -> fxTotalNova()
            "cabFxPick" -> { fxAdd = o.optString("where"); fxFam = o.optString("fam", fxFam) }
            "cabFxAuto" -> fxAuto = o.optString("a")
            "cabFxModo" -> fxMode(o.optString("where"), o.optInt("k"), o.optString("p"), o.optString("modo"))
            "cabFxRampa" -> fxRamp(o.optString("where"), o.optInt("k"), o.optString("p"), o.optString("kind"))
            "cabFxVaiven" -> fxVaiven(o.optString("where"), o.optInt("k"), o.optString("p"), o.optInt("forma"), o.optDouble("cada", 4.0).toFloat(), o.optDouble("cuanto", 0.5).toFloat())
            else -> return false
        }
        return true
    }

    fun natInfo(): JSONObject {
        val pl = plan
        val o = JSONObject().put("open", "cabina" in Ventanas.stack).put("busy", busy).put("step", step).put("err", err)
            .put("ids", JSONArray(ids.toList())).put("sel", sel).put("proj", projId).put("name", name).put("total", total)
            .put("projects", JSONArray(projects().map { JSONObject().put("id", Json.s(it["id"])).put("name", Json.s(it["name"])).put("n", Json.list(it["ids"])?.size ?: 0) }))
            .put("pv", JSONObject().put("state", pvState).put("i", pvIdx).put("dur", pvDur).put("pos", pvPos()))
            .put("own", JSONArray(pasos.keys.toList())).put("segs", JSONArray(seg.keys.toList()))
            .put("noVoz", JSONArray(noVoz.keys.toList())).put("sepSecs", sepSecs).put("pvSep", pvSep).put("curveKind", curveKind)
            .put("novaFx", novaFx).put("fx", JSONObject(fx.mapValues { NovaFx.Spec.json(it.value) } as Map<*, *>))
            .put("novaSynth", novaSynth).put("sonPv", sonPv).put("master", master).put("masterLufs", masterLufs)
            .put("perso", Remix.perso).put("arreglos", plan?.arreglos?.size ?: 0).put("parones", plan?.nParon() ?: 0)
            .put("banda", Remix.banda).put("bandaPlan", plan?.banda ?: false).put("bandaText", plan?.let { bandaText(it) } ?: "")
            .put("niveles", JSONObject(niveles.mapValues { JSONArray(it.value.map { v -> v.toDouble() }) } as Map<*, *>)).put("pistaPv", pistaPv)
            .put("sepEst", sepEst).put("sepPistas", sepPistas).put("pasosPistas", plan?.nPistas() ?: 0)
            .put("fxTotal", fxTotal?.let { NovaFx.Spec.json(it) } ?: JSONObject.NULL).put("fxAdd", fxAdd).put("fxFam", fxFam).put("fxAuto", fxAuto)
        if (pl != null) {
            o.put("plan", JSONObject(pl.info()))
            o.put("marks", JSONArray((0 until pl.order.size - 1).map { NovaRemix.match(pl.order[it], pl.order[it + 1]) }))
            o.put("trozos", JSONArray(pl.order.map { s -> JSONArray().put(s.body).put(s.len).put(s.bars()) }))
            o.put("curvas", JSONArray((0 until pl.trans.size).map { i -> JSONArray(curvesOf(i).map { it.toDouble() }) }))
            o.put("fxN", JSONArray(pl.order.indices.map { pl.fxDe(it).size })).put("fxTotalN", pl.fxTotal.size)
            o.put("partes", JSONArray(pl.order.map { s -> val sb = s.secBars(); JSONArray(sb.indices.map { j -> JSONArray().put(NovaRemix.Frases.KIND[s.secK[j].toInt()]).put(sb[j]) }) }))
        }
        return o
    }
}

// ---------------------------------------------------------------- la ventana
private const val I_BACK = "M15 5l-7 7 7 7"
private const val I_UPA = "M12 19V5M5 12l7-7 7 7"
private const val I_DOWNA = "M12 5v14M5 12l7 7 7-7"
private const val I_ARROW = "M5 12h14M13 6l6 6-6 6"
private const val I_PLAYP = "M7 4.5v15l13-7.5z"
private const val I_STOPP = "M6 6h12v12H6z"
internal const val I_FX = "M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1M15 4v4M9 10v4M17 16v4"
internal const val I_CABINA = "M4 7h16v10H4zM8 12a1.6 1.6 0 1 0 0.01 0M16 12a1.6 1.6 0 1 0 0.01 0M12 9v6"

private fun mmss(s: Double): String { val r = max(0, s.roundToInt()); return "${r / 60}:${Momento.pad(r % 60)}" }
internal fun markColor(p: Pal, m: Int): Color = when (m) { 0 -> p.good; 1 -> if (p.light) Color(0xFFB7791F) else Color(0xFFFFC857); else -> p.bad }
/** (8.0 fase 3) El color de cada parte de una canción (intro, estrofa, estribillo, subida, drop, puente, final). */
internal fun partColor(p: Pal, k: Int): Color {
    val hue = when (k) { NovaRemix.Frases.INTRO -> 205f; NovaRemix.Frases.ESTROFA -> 165f; NovaRemix.Frases.ESTRIBILLO -> 330f; NovaRemix.Frases.SUBIDA -> 38f
        NovaRemix.Frases.DROP -> 355f; NovaRemix.Frases.PUENTE -> 270f; else -> 220f }
    val soft = k == NovaRemix.Frases.INTRO || k == NovaRemix.Frases.FINAL
    return hsl(hue, if (soft) .35f else .75f, if (p.light) .48f else .64f)
}
/** Los colores de las curvas: volumen, graves, filtro y (7.0 beta 3) voz. */
private fun curveColor(p: Pal, k: Int): Color = when (k) { 0 -> p.fg; 1 -> if (p.light) Color(0xFF1673B8) else Color(0xFF5EC8FF); 2 -> if (p.light) Color(0xFFC4601C) else Color(0xFFFF9F5A); else -> if (p.light) Color(0xFF8A3FD1) else Color(0xFFC79BFF) }
private fun songHue(id: String): Float { val t = Lib.byId(id); return ((t?.coverHue ?: Momento.hashHue(t?.title ?: id).toDouble()).toFloat()) }

@Composable
internal fun CabinaWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Cabina.ver
    DisposableEffect(Unit) { onDispose { Cabina.stopPv() } }
    Box(Modifier.fillMaxSize().background(p.bg).pointerBlock().semantics { contentDescription = "Estudio de DJ" }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = (max(16f, Nativo.topInset()) + 6f).dp, bottom = (28f + Bar.inset.toFloat()).dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(hole(.3f)).border(sk.b, p.line2, CircleShape).press { Cabina.close() }
                    .spot("cab-cerrar").semantics { contentDescription = "Cerrar el Estudio" }, contentAlignment = Alignment.Center) { Ico(I_BACK, 20f, p.fg, sw = 2.4f) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    // (la marca «Nuevo», junto al letrero pequeño: así el título cabe entero)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("ESTUDIO DE DJ", 11.2f * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
                        BetaTag("Nuevo", sk)
                    }
                    T(Cabina.name.ifEmpty { "Tu remix, a tu manera" }, 20f * sk.tk, p.fg, Modifier.spot("cab-titulo"), family = sk.display, weight = sk.displayWeight, maxLines = 2)
                }
            }
            val pl = Cabina.plan
            when {
                Cabina.busy -> CabBusy(sk)
                pl == null -> {
                    Note(Cabina.err.ifEmpty { "No hay canciones en el Estudio." }, sk, color = if (Cabina.err.isNotEmpty()) p.bad else null)
                    SmallBtn(sk, "Cerrar") { Cabina.close() }
                }
                else -> CabMain(sk, pl)
            }
        }
        // (9.0 · lo que se desliza se va por debajo de la hora y los iconos del móvil, sin mezclarse con ellos)
        Spacer(Modifier.fillMaxWidth().height((Nativo.topInset() + 6f).dp).background(Brush.verticalGradient(.7f to p.bg, 1f to p.bg.copy(alpha = 0f))))
    }
}

@Composable
private fun CabBusy(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().spot("cab-escuchando"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Note("${Nova.djName()} está escuchando tus canciones: su ritmo, su tono y la fuerza de cada compás. Las que ya escuchó van al momento.", sk)
        T(Cabina.step, 15f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 2)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(ink(.08f))) {
            Box(Modifier.fillMaxWidth(Cabina.prog.coerceIn(0.03f, 1f)).height(10.dp).clip(CircleShape).background(p.grad))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SmallBtn(sk, "Parar") { Cabina.close() } }
    }
}

@Composable
private fun CabMain(sk: Skin, pl: NovaRemix.Plan) {
    val p = sk.pal
    val n = pl.order.size
    Note("Toca una canción para elegir su trozo y sus efectos, o el paso entre dos para cambiarlo y escucharlo. Lo que no toques lo decide ${Nova.djName()}.", sk)
    if (Cabina.err.isNotEmpty()) T(Cabina.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    // el resumen
    Row(Modifier.fillMaxWidth().spot("cab-resumen"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun stat(big: String, small: String, m: Modifier) {
            val shape = sk.r(14f)
            Column(m.clip(shape).background(hole(.2f)).border(sk.b, p.line, shape).padding(horizontal = 12.dp, vertical = 10.dp)) {
                T(big, Tipo.TITULO * sk.tk, p.fg, family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                T(small, Tipo.DETALLE * sk.tk, p.muted, maxLines = 1)
            }
        }
        stat("$n", "canciones", Modifier.weight(1f))
        stat(mmss(Cabina.total), "lo que dura", Modifier.weight(1f))
        stat("${pl.T.roundToInt()}", "BPM, todas", Modifier.weight(1f))
    }
    // el estilo y lo que dura cada una (lo que no eliges tú)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl("Estilo", sk)
        Seg(Remix.STYLES, Remix.style, sk, padH = 12.dp) { Remix.pickStyle(it); Remix.pickPerso(""); Cabina.replan() }
        // (8.0 fase 5) o su personalidad (8.2 beta 2: «Género», con su banda)
        Lbl("Género", sk)
        Chips { for ((id, nm) in Remix.PERSOS) Chip(nm, Remix.perso == id, sk, Modifier.spot("cab-perso-" + id.ifEmpty { "ninguna" }), padV = 7.dp, padH = 12.dp) { Remix.pickPerso(id); Cabina.replan() } }
        if (Remix.perso.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Con su banda", sk, Modifier.weight(1f))
            Box(Modifier.spot("cab-banda")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Remix.banda) "si" else "no", sk, padH = 12.dp) { Remix.pickBanda(it == "si"); Cabina.replan() } }
        }
        if (Remix.perso.isNotEmpty()) Note(Remix.persoNote() + if (pl.arreglos.isNotEmpty()) " En este remix: ${Cabina.arreglosText(pl)}." else "", sk)
        else if (pl.arreglos.isNotEmpty()) Note("Sus arreglos en este remix: ${Cabina.arreglosText(pl)}.", sk)
        Lbl("Duración de cada canción (si no eliges su trozo)", sk)
        Seg(Remix.DURS_CAB, Remix.durCab, sk, stretch = true) { Remix.pickDurCab(it); Cabina.replan() }
    }
    // (7.0 beta 3) las voces separadas: descargar el separador, o si se usa
    VocesRow(sk, cabina = true)
    // (8.0 fase 6) las 4 pistas
    PistasRow(sk, cabina = true)
    if (Cabina.sepPistas && Cabina.sepSecs > 0.5 && Pistas.canUi())
        Note("En este remix hay ${mmss(Cabina.sepSecs)} de sonido con pistas separadas" + (if (pl.nPistas() > 0) " (${pl.nPistas()} ${if (pl.nPistas() == 1) "paso" else "pasos"} por pistas)" else "") + ": tardará unos ${Cabina.sepEst} s más en hacerse.", sk)
    else if (pl.stems && Cabina.sepSecs > 0.5 && Voces.canUi())
        Note("En este remix hay ${mmss(Cabina.sepSecs)} de sonido con voces separadas: tardará unos ${Cabina.sepEst} s más en hacerse.", sk)
    // (8.0) los efectos: los de Nova y los del total
    CabFxRow(sk, pl)
    // (8.0 fase 4) los sonidos de Nova: su sintetizador
    CabSonRow(sk, pl)
    // (8.0 fase 7) el mastering de Nova
    CabMasterRow(sk)
    CabWheel(sk, pl)
    // las canciones y los pasos
    Column(Modifier.fillMaxWidth().spot("cab-lista"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until n) {
            val s = pl.order[i]
            key(s.id) {
                CabSong(sk, pl, i)
                if (Cabina.sel == "s:${s.id}") {
                    CabTrozo(sk, pl, i)
                    CabFx(sk, "s:${s.id}", "Efectos de «${s.title}»", pl.fxDe(i).filter { it.quien == "nova" })
                }
            }
            if (i < n - 1) key("t" + i) {
                CabJoin(sk, pl, i)
                if (Cabina.sel == "t:$i") CabPaso(sk, pl, i)
            }
        }
    }
    // (8.2 beta 5 · añadir más canciones, aquí mismo)
    CabAnadir(sk)
    HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
        if (n >= 2) Box(Modifier.spot("cab-ordena")) { SmallBtn(sk, "${Nova.djName()} lo ordena") { Cabina.autoOrder() } }
        Box(Modifier.spot("cab-guardar")) { SmallBtn(sk, "Guardar proyecto") { Cabina.save() } }
        Box(Modifier.spot("cab-hacer")) { SmallBtn(sk, "Hacer el remix", primary = true, enabled = !Remix.busy) { Cabina.make() } }
    }
    Note("El proyecto se guarda también al hacer el remix. Lo tienes en «Crear un remix» para volver otro día.", sk)
}

/** 8.2 beta 5 · Añadir canciones al Estudio: el botón y, abierta, tu biblioteca para buscar (tocar una la añade al final). */
@Composable
private fun CabAnadir(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.spot("cab-anadir")) {
            SmallBtn(sk, if (Cabina.anadir) "Cerrar la lista" else "Añadir canciones", primary = !Cabina.anadir && Cabina.ids.size < 2) { Cabina.anadir = !Cabina.anadir; Toque.tick() }
        }
        if (!Cabina.anadir) return@Column
        Field(Cabina.anadirQ, { Cabina.anadirQ = it }, sk, Modifier.fillMaxWidth(), placeholder = "Buscar en tu biblioteca", mono = false)
        val q = Biblio.norm(Cabina.anadirQ)
        val all = Biblio.visible().filter { Remix.usable(it) && it.id !in Cabina.ids && (q.isEmpty() || Biblio.norm(it.title + " " + it.artist).contains(q)) }
        val list = if (q.isEmpty()) all.filter { Biblio.liked(it) }.take(8).let { f -> f + all.filter { it !in f }.take(30 - f.size) } else all.take(30)
        if (list.isEmpty()) Note(if (q.isEmpty()) "No quedan más canciones en tu biblioteca para añadir." else "No encuentro ninguna con «${Cabina.anadirQ}».", sk)
        for (t in list) {
            val shape = sk.r(12f)
            Row(Modifier.fillMaxWidth().clip(shape).background(hole(.22f)).border(sk.b, p.line, shape).press(0.98f) { Cabina.add(t.id) }
                .spot("cab-anadir-${t.id}").semantics { contentDescription = "Añadir ${t.title}" }.padding(horizontal = 8.dp + sk.b, vertical = 6.dp + sk.b),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Cover(Player.uiTrack(t), sk, 34f, 8f)
                Column(Modifier.weight(1f)) {
                    T(t.title, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                    T(t.artist, Tipo.DATO * sk.tk, p.muted, maxLines = 1)
                }
                T("+", Tipo.TITULO * sk.tk, p.accent, weight = FontWeight.Bold)
            }
        }
        if (q.isEmpty() && all.size > list.size) Note("Busca por el nombre para encontrar las demás.", sk)
    }
}

/** Una canción: su puesto, su ritmo, su tono, su trozo y las flechas para moverla. */
@Composable
private fun CabSong(sk: Skin, pl: NovaRemix.Plan, i: Int) {
    val p = sk.pal
    val s = pl.order[i]; val n = pl.order.size
    val t = Lib.byId(s.id)
    val on = Cabina.sel == "s:${s.id}"
    val shape = sk.r(13f)
    val t0 = s.barT.getOrElse(s.body) { 0.0 }; val t1 = s.barT.getOrElse(min(s.body + s.len, s.barT.size - 1)) { 0.0 }
    Row(Modifier.fillMaxWidth().clip(shape).background(if (on) p.wash else hole(.22f)).border(sk.b, if (on) p.accent.copy(alpha = .6f) else p.line, shape)
        .press(0.98f) { Cabina.select("s:${s.id}") }.spot("cab-c-$i").semantics { contentDescription = "${i + 1}. ${s.title}" }
        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(hsl(songHue(s.id), .75f, if (p.light) .5f else .62f)), contentAlignment = Alignment.Center) {
            T("${i + 1}", Tipo.DETALLE * sk.tk, Color.White, family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
        }
        if (t != null) Cover(Player.uiTrack(t), sk, 40f, 9f)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(s.title, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val ks = CircleShape
                Box(Modifier.clip(ks).background(p.wash).border(sk.b, p.accent.copy(alpha = .45f), ks).padding(horizontal = 7.dp, vertical = 1.dp)) {
                    T(Cabina.keyText(s), Tipo.DETALLE * sk.tk, p.fg, family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                }
                T("${Cabina.bpmOf(s)} BPM", Tipo.DETALLE * sk.tk, p.muted, family = Mono, weight = FontWeight.Medium, maxLines = 1)
            }
            val nfx = Cabina.fx[s.id]?.size ?: 0
            T("${mmss(t0)}–${mmss(t1)} · ${Cabina.bars(-1, s.len)}" + (if (s.id in Cabina.seg) " · tuyo" else "") + (if (s.inst) " · sin voz" else "") + (if (nfx > 0) " · $nfx efecto" + (if (nfx > 1) "s" else "") else ""), 11.2f * sk.tk, p.faint, family = Mono, maxLines = 1)
        }
        Column {
            Box(Modifier.size(34.dp).press(enabled = i > 0) { Cabina.move(i, -1) }.spot("cab-sube-$i").semantics { contentDescription = "Subir ${s.title}" }, contentAlignment = Alignment.Center) {
                Ico(I_UPA, 16f, if (i > 0) p.muted else p.faint.copy(alpha = .4f), sw = 2.2f)
            }
            Box(Modifier.size(34.dp).press(enabled = i < n - 1) { Cabina.move(i, 1) }.spot("cab-baja-$i").semantics { contentDescription = "Bajar ${s.title}" }, contentAlignment = Alignment.Center) {
                Ico(I_DOWNA, 16f, if (i < n - 1) p.muted else p.faint.copy(alpha = .4f), sw = 2.2f)
            }
        }
    }
}

/** Entre dos canciones: el paso y si casan (verde, amarillo o rojo). */
@Composable
private fun CabJoin(sk: Skin, pl: NovaRemix.Plan, i: Int) {
    val p = sk.pal
    val a = pl.order[i]; val b = pl.order[i + 1]
    val m = NovaRemix.match(a, b); val col = markColor(p, m)
    val own = (Cabina.pasos[Cabina.key(i)]?.t ?: -1) >= 0
    val on = Cabina.sel == "t:$i"
    val t = pl.trans[i]
    val quita = pl.stems && pl.vz.getOrElse(i) { 0 } == 1 && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO)
    Row(Modifier.fillMaxWidth().press(0.98f) { Cabina.select("t:$i") }.spot("cab-t-$i")
        .semantics { contentDescription = "Paso de ${a.title} a ${b.title}: ${Cabina.pasoName(t)}" }.padding(start = 21.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(3.dp).height(34.dp).clip(CircleShape).background(col.copy(alpha = .55f)))
        Box(Modifier.size(10.dp).clip(CircleShape).background(col))
        T(Cabina.pasoName(t) + (if (quita) " sin voz" else "") + " · " + Cabina.bars(t, pl.xBars[i]) + if (own) "" else " · elige ${Nova.djName()}", 12.8f * sk.tk, if (on) p.fg else p.muted,
            Modifier.weight(1f), weight = FontWeight.SemiBold, maxLines = 1)
        T(Cabina.markWord(m), Tipo.DETALLE * sk.tk, col, family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** El paso entre dos: su tipo, lo que dura, sus curvas y escucharlo. */
@Composable
private fun CabPaso(sk: Skin, pl: NovaRemix.Plan, i: Int) {
    val p = sk.pal
    val a = pl.order[i]; val b = pl.order[i + 1]
    val own = Cabina.pasos[Cabina.key(i)]
    val t = pl.trans[i]; val x = pl.xBars[i]
    val shape = sk.r(16f)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(p.panelBg).border(sk.b, p.accent.copy(alpha = .45f), shape).padding(14.dp).spot("cab-paso"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun side(label: String, s: NovaRemix.Song, m: Modifier) = Column(m) {
                T(label, Tipo.DETALLE * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .12f, maxLines = 1)
                T(s.title, Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                T("${Cabina.bpmOf(s)} BPM · ${NovaRemix.keyCode(s.keyOut)}", Tipo.DETALLE * sk.tk, p.muted, family = Mono, maxLines = 1)
            }
            side("SE VA", a, Modifier.weight(1f))
            Ico(I_ARROW, 18f, p.accent, sw = 2.2f)
            side("ENTRA", b, Modifier.weight(1f))
        }
        T(Cabina.why(a, b), 12.8f * sk.tk, markColor(p, NovaRemix.match(a, b)), weight = FontWeight.SemiBold)
        Lbl("El paso", sk)
        val kinds = listOf(-1, NovaRemix.BLEND, NovaRemix.FILTRO, NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE, NovaRemix.MASHUP, NovaRemix.PERSONAL)
        HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
            for (k in kinds) {
                val name = if (k < 0) "auto" else NovaRemix.TNAME[k]
                Chip(Cabina.pasoName(k), (own?.t ?: -1) == k, sk, Modifier.spot("cab-tipo-$name"), padV = 7.dp, padH = 12.dp) { Cabina.setTrans(i, k) }
            }
        }
        val mineT = own?.t ?: -1
        Note((if (mineT < 0) "${Nova.djName()} ha elegido «${Cabina.pasoName(t)}». " else "") + Cabina.pasoDesc(t) +
            if (mineT >= 0 && mineT != t) " (Aquí no se puede «${Cabina.pasoName(mineT)}»: los ritmos no casan o la que entra no tiene compases antes de su trozo.)" else "", sk)
        // (7.0 beta 3) en fundidos y filtros: la voz de la que se va (con el separador de voces)
        if (Voces.canUi() && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO)) {
            val now = if (pl.vz.getOrElse(i) { 0 } == 1) "se quita" else "se queda"
            Lbl("La voz de la que se va" + if ((own?.v ?: -1) < 0) " · ahora $now" else "", sk)
            Box(Modifier.fillMaxWidth().spot("cab-voz")) {
                Seg(listOf("-1" to "Auto", "0" to "Se queda", "1" to "Se quita"), "${own?.v ?: -1}", sk, stretch = true) { Cabina.setVoz(i, it.toInt()) }
            }
        }
        if (t != NovaRemix.CORTE) {
            Lbl("Cuánto dura", sk)
            val opts = (if (Cabina.over(t)) listOf(2, 4, 8, 16, 32) else listOf(1, 2, 4)).filter { NovaRemix.fitX(t, it, a, b) == it }
            HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
                for (o in opts) Chip(Cabina.bars(t, o), x == o, sk, Modifier.spot("cab-x-$o"), padV = 7.dp, padH = 12.dp) { Cabina.setX(i, o) }
            }
        }
        CabCurves(sk, pl, i)
        // escucharlo
        val st = Cabina.pvState; val mine = Cabina.pvIdx == i
        var pos by remember { mutableDoubleStateOf(0.0) }
        LaunchedEffect(st, mine) { while (mine && st == "sonando") { pos = Cabina.pvPos(); reposa(250) } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val label = when { mine && st == "haciendo" -> if (Cabina.pvSep) "Separando voces…" else "Preparando…"; mine && st == "sonando" -> "Parar"; else -> "Escuchar el paso" }
            val bs = CircleShape
            Row(Modifier.clip(bs).background(p.grad).press { if (mine && st.isNotEmpty()) Cabina.stopPv() else Cabina.listenPaso(i) }.spot("cab-escuchar")
                .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ico(if (mine && st == "sonando") I_STOPP else I_PLAYP, 15f, p.onAccent, fill = true, sw = 0f)
                T(label, Tipo.BOTON * sk.tk, p.onAccent, weight = FontWeight.ExtraBold, maxLines = 1)
            }
            T(if (mine && st == "sonando") "${mmss(pos)} / ${mmss(Cabina.pvDur)}" else "unos 30 s: el final de una y el principio de la otra", Tipo.DETALLE * sk.tk, p.muted,
                Modifier.weight(1f), family = if (mine && st == "sonando") Mono else Body, maxLines = 2)
        }
    }
}

/** Las curvas de volumen, graves y filtro de las dos (en «Personalizado», se arrastran los puntos). */
@Composable
private fun CabCurves(sk: Skin, pl: NovaRemix.Plan, i: Int) {
    val p = sk.pal
    val t = pl.trans[i]; val x = max(1, pl.xBars[i])
    val edit = t == NovaRemix.PERSONAL
    val npt = NovaRemix.NPT
    // (7.0 beta 3) con el separador de voces, también la curva de la voz de cada una
    val vo = Voces.canUi()
    if (!vo && Cabina.curveKind == 3) Cabina.curveKind = 0
    // la curva que se mueve: 0–2 de cada una (volumen, graves, filtro); la voz va aparte (6 y 7)
    fun row(lane: Int): Int = if (Cabina.curveKind == 3) NovaRemix.NCURVE0 + lane else lane * 3 + Cabina.curveKind
    val names = if (vo) listOf("Volumen", "Graves", "Filtro", "Voz") else listOf("Volumen", "Graves", "Filtro")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HFlow(12.dp, 4.dp, Modifier.fillMaxWidth()) {
            for ((k, nm) in names.withIndex()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(curveColor(p, k)))
                T(nm, Tipo.DETALLE * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        for (lane in 0..1) {
            val s = if (lane == 0) pl.order[i] else pl.order[i + 1]
            T((if (lane == 0) "La que se va · " else "La que entra · ") + s.title, Tipo.DETALLE * sk.tk, p.muted, maxLines = 1)
            val cs = sk.r(10f)
            var grab by remember(i, lane) { mutableIntStateOf(-1) }
            val drag = if (!edit) Modifier else Modifier
                .pointerInput(i, lane) {
                    val pad = 10.dp.toPx()
                    fun kAt(px: Float): Int = (((px - pad) / max(1f, size.width - 2 * pad)) * (npt - 1)).roundToInt().coerceIn(0, npt - 1)
                    fun vAt(py: Float): Float = (1f - (py - pad) / max(1f, size.height - 2 * pad)).coerceIn(0f, 1f)
                    detectDragGestures(
                        onDragStart = { o -> grab = kAt(o.x); Cabina.setCurve(i, row(lane), grab, vAt(o.y)) },
                        onDragEnd = { grab = -1; Cabina.replan() },
                        onDragCancel = { grab = -1; Cabina.replan() },
                        onDrag = { ch, _ -> if (grab >= 0) Cabina.setCurve(i, row(lane), grab, vAt(ch.position.y)) })
                }
                .pointerInput(i, lane, 1) {
                    val pad = 10.dp.toPx()
                    detectTapGestures { o ->
                        val k = (((o.x - pad) / max(1f, size.width - 2 * pad)) * (npt - 1)).roundToInt().coerceIn(0, npt - 1)
                        Cabina.setCurve(i, row(lane), k, (1f - (o.y - pad) / max(1f, size.height - 2 * pad)).coerceIn(0f, 1f)); Cabina.replan()
                    }
                }
            @Suppress("UNUSED_VARIABLE") val vv = Cabina.pasos[Cabina.key(i)]
            val c = Cabina.curvesOf(i)
            Canvas(Modifier.fillMaxWidth().height(96.dp).clip(cs).background(hole(.25f)).border(sk.b, p.line, cs).then(drag).spot("cab-curvas-$lane")) {
                val pad = 10.dp.toPx()
                val w = size.width - 2 * pad; val h = size.height - 2 * pad
                // los compases del paso
                for (bb in 0..x) { val xx = pad + w * bb / x; drawLine(p.line2, Offset(xx, 0f), Offset(xx, size.height), if (bb == 0 || bb == x) 1.5f else 1f) }
                drawLine(p.line, Offset(0f, pad), Offset(size.width, pad), 1f); drawLine(p.line, Offset(0f, pad + h), Offset(size.width, pad + h), 1f)
                // (la de la voz, debajo de las otras)
                for (k in (if (vo) listOf(3, 0, 1, 2) else listOf(0, 1, 2))) {
                    val base = (if (k == 3) NovaRemix.NCURVE0 + lane else lane * 3 + k) * npt
                    val col = curveColor(p, k)
                    val path = Path()
                    for (j in 0 until npt) {
                        val px = pad + w * j / (npt - 1); val py = pad + h * (1f - c[base + j])
                        if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    val sel = edit && k == Cabina.curveKind
                    drawPath(path, col.copy(alpha = if (!edit || sel) 1f else .45f), style = Stroke(if (sel) 3.dp.toPx() else 2.2.dp.toPx()))
                    if (sel) for (j in 0 until npt) {
                        val px = pad + w * j / (npt - 1); val py = pad + h * (1f - c[base + j])
                        drawCircle(col, if (grab == j) 8.dp.toPx() else 6.dp.toPx(), Offset(px, py))
                        drawCircle(p.bg, 2.5.dp.toPx(), Offset(px, py))
                    }
                }
            }
        }
        if (edit) {
            Note("Arrastra los puntos arriba o abajo (o toca donde quieras). Eliges qué curva mueves:", sk)
            Box(Modifier.fillMaxWidth().spot("cab-curva-tipo")) {
                Seg(names.mapIndexed { k, nm -> "$k" to nm }, "${Cabina.curveKind}", sk, stretch = true) { Cabina.curveKind = it.toInt() }
            }
            if (vo && Cabina.curveKind == 3) Note("La voz: arriba suena su voz y abajo se queda solo su música (lo demás no cambia).", sk)
        } else Note("Así va más o menos el paso. Para moverlo tú, elige «Personalizado».", sk)
    }
}

/** El trozo de una canción: la fuerza de cada compás y lo que entra en el remix (se arrastran el principio y el final). */
@Composable
private fun CabTrozo(sk: Skin, pl: NovaRemix.Plan, i: Int) {
    val p = sk.pal
    val s = pl.order[i]
    val nb = s.bars()
    val shape = sk.r(16f)
    var dA by remember(s.id) { mutableIntStateOf(-1) }
    var dB by remember(s.id) { mutableIntStateOf(-1) }
    val a = if (dA >= 0) dA else s.body
    val b = if (dB >= 0) dB else s.body + s.len
    val t0 = s.barT.getOrElse(a) { 0.0 }; val t1 = s.barT.getOrElse(min(b, s.barT.size - 1)) { 0.0 }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(p.panelBg).border(sk.b, p.accent.copy(alpha = .45f), shape).padding(14.dp).spot("cab-trozo"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("El trozo de «${s.title}»", 15f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
        T("Desde ${mmss(t0)} hasta ${mmss(t1)} · ${Cabina.bars(-1, b - a)} (${mmss(t1 - t0)})", Tipo.DATO * sk.tk, p.muted, family = Mono, weight = FontWeight.Medium, maxLines = 1)
        if (nb >= 6) {
            var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
            for (e in s.barE) { if (e > -80f) { lo = min(lo, e); hi = max(hi, e) } }
            if (hi <= lo) { lo = -60f; hi = 0f }
            val tail = if (i == pl.order.size - 1) 2 else 1
            val cs = sk.r(10f)
            val parts = remember(s) { s.secBars() }
            Canvas(Modifier.fillMaxWidth().height(100.dp).clip(cs).background(hole(.25f)).border(sk.b, p.line, cs).spot("cab-onda")
                .pointerInput(s.id, nb, s.body, s.len, i) {
                    val pad = 8.dp.toPx()
                    fun barAt(px: Float): Int = (((px - pad) / max(1f, size.width - 2 * pad)) * nb).roundToInt().coerceIn(0, nb)
                    var which = 0
                    detectDragGestures(
                        onDragStart = { o ->
                            val k = barAt(o.x)
                            which = if (abs(k - s.body) <= abs(k - (s.body + s.len))) 0 else 1
                            if (which == 0) { dA = k.coerceIn(0, s.body + s.len - 4); dB = s.body + s.len } else { dA = s.body; dB = k.coerceIn(s.body + 4, nb - tail) }
                        },
                        onDragEnd = { if (dA >= 0 && dB >= 0) Cabina.setSegBars(i, dA, dB - dA); dA = -1; dB = -1 },
                        onDragCancel = { dA = -1; dB = -1 },
                        onDrag = { ch, _ ->
                            val k = barAt(ch.position.x)
                            if (which == 0) dA = k.coerceIn(0, max(0, dB - 4)) else dB = k.coerceIn(min(nb - tail, dA + 4), nb - tail)
                        })
                }) {
                val pad = 8.dp.toPx()
                val w = size.width - 2 * pad; val h = size.height - 2 * pad
                val bw = w / nb
                val pre = min(s.pre, a)
                for (k in 0 until nb) {
                    val e = ((s.barE[k] - lo) / (hi - lo)).coerceIn(0f, 1f)
                    val bh = max(2f, h * (0.12f + 0.88f * e))
                    val col = when { k in a until b -> p.accent; k in (a - pre) until a -> p.accent2.copy(alpha = .45f); else -> p.faint.copy(alpha = .45f) }
                    drawRect(col, Offset(pad + k * bw + bw * 0.12f, pad + (h - bh) / 2), Size(max(1f, bw * 0.76f), bh))
                }
                // (8.0 fase 3) sus partes, en una franja de colores abajo
                if (parts.size >= 2) for (j in parts.indices) {
                    val from = parts[j]; val to = if (j + 1 < parts.size) parts[j + 1] else nb
                    if (to <= from) continue
                    drawRect(partColor(p, s.secK[j].toInt()), Offset(pad + from * bw + 1f, size.height - pad + 2.dp.toPx()), Size(max(1f, (to - from) * bw - 2f), 3.dp.toPx()))
                }
                for ((hx, nm) in listOf(a to 0, b to 1)) {
                    val xx = pad + hx * bw
                    drawLine(p.fg, Offset(xx, 0f), Offset(xx, size.height), 2.5.dp.toPx())
                    drawCircle(p.fg, 7.dp.toPx(), Offset(xx, if (nm == 0) pad + 2f else size.height - pad - 2f))
                }
            }
            Note("Arrastra las marcas blancas: dónde empieza y dónde acaba. Lo de color suave de delante es por donde entra en el paso.", sk)
            // (8.0 fase 3) sus partes: tocando una, el trozo es esa parte
            if (parts.size >= 2) {
                Lbl("Sus partes", sk)
                val names = Cabina.partNames(s)
                HFlow(6.dp, 6.dp, Modifier.fillMaxWidth().spot("cab-partes")) {
                    for (j in parts.indices) {
                        val from = parts[j]; val to = if (j + 1 < parts.size) parts[j + 1] else nb
                        val on = a == from && b == to
                        val cs2 = CircleShape
                        Row(Modifier.clip(cs2).background(if (on) p.wash else Color.Transparent).border(sk.b, if (on) p.accent.copy(alpha = .7f) else p.line, cs2)
                            .press(0.96f) { Cabina.setPart(i, j) }.spot("cab-parte-$j").semantics { contentDescription = "${names[j]}, desde ${mmss(s.barT.getOrElse(from) { 0.0 })}" }
                            .padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(partColor(p, s.secK[j].toInt())))
                            T(names[j], Tipo.DETALLE * sk.tk, if (on) p.fg else p.muted, weight = FontWeight.SemiBold, maxLines = 1)
                            T(mmss(s.barT.getOrElse(from) { 0.0 }), Tipo.DETALLE * sk.tk, p.faint, family = Mono, maxLines = 1)
                        }
                    }
                }
                Note("Las ha encontrado ${Nova.djName()} al escucharla. Toca una para que el trozo sea esa parte.", sk)
            }
        } else Note("Esta canción es muy corta para elegir su trozo.", sk)
        // (7.0 beta 3) con el separador de voces: esta canción con su voz o solo su música
        if (Voces.canUi()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Lbl("Su voz", sk, Modifier.weight(1f))
                Box(Modifier.spot("cab-voz-cancion")) {
                    Seg(listOf("con" to "Con voz", "sin" to "Sin voz"), if (Cabina.noVoz[s.id] == true) "sin" else "con", sk, padH = 12.dp) { Cabina.setNoVoz(s.id, it == "sin") }
                }
            }
            if (Cabina.noVoz[s.id] == true) Note("Sin voz: en el remix suena solo su música (la voz de los pasos de al lado sí se oye).", sk)
        }
        // (8.0 fase 6) con el separador de pistas: el volumen de cada pista de esta canción, y escucharlas solas
        if (Pistas.canUi()) {
            val lv = Cabina.niveles[s.id]
            Lbl("Sus pistas", sk)
            Chips {
                for (k in 0 until 4) {
                    val v = lv?.getOrNull(k) ?: 1f
                    val st = if (v >= 0.99f) "sí" else if (v > 0.01f) "flojo" else "no"
                    Chip("${PISTA_N[k]}: $st", v < 0.99f, sk, Modifier.spot("cab-nivel-$k").semantics { contentDescription = "${PISTA_N[k]}: $st. Toca para cambiarlo" }, padV = 7.dp, padH = 12.dp) { Cabina.nextNivel(s.id, k) }
                }
            }
            Note(if (lv == null) "Toca una pista para bajarla (flojo) o quitarla (no). Así puedes dejar solo su batería, o su voz sobre lo demás…"
                else "En el remix: " + (0 until 4).joinToString(", ") { k -> val v = lv[k]; PISTA_N[k].lowercase() + (if (v >= 0.99f) " entera" else if (v > 0.01f) " floja" else " fuera") } + ".", sk)
            Lbl("Escúchalas", sk)
            HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
                for (k in 0 until 4) {
                    val on = Cabina.pistaPv == s.id + "|" + k
                    val cs2 = CircleShape
                    Row(Modifier.clip(cs2).background(if (on) p.wash else Color.Transparent).border(sk.b, if (on) p.accent.copy(alpha = .7f) else p.line, cs2)
                        .press(0.96f) { Cabina.listenPista(i, k) }.spot("cab-pista-$k").semantics { contentDescription = "Escuchar ${PISTA_N[k].lowercase()}" }
                        .padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        T(if (on) (if (Cabina.pvState == "haciendo") "…" else "■") else "▶", Tipo.DETALLE * sk.tk, if (on) p.accent else p.faint, maxLines = 1)
                        T(PISTA_N[k], Tipo.DETALLE * sk.tk, if (on) p.fg else p.muted, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            if (Cabina.pistaPv.startsWith(s.id + "|") && Cabina.pvState == "haciendo") Note("Separando la pista… tarda unos segundos.", sk)
        }
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
            Box(Modifier.spot("cab-trozo-nova")) { SmallBtn(sk, "El que elige ${Nova.djName()}", enabled = s.id in Cabina.seg) { Cabina.resetSeg(s.id) } }
            Box(Modifier.spot("cab-quitar")) { SmallBtn(sk, "Quitar del remix", enabled = pl.order.size > Cabina.MIN) { Cabina.remove(i) } }
        }
    }
}

/** «La órbita de los tonos»: la rueda de los tonos como dos órbitas, cada canción un planeta y el camino del remix. */
@Composable
private fun CabWheel(sk: Skin, pl: NovaRemix.Plan) {
    val p = sk.pal
    val shape = sk.r(18f)
    val n = pl.order.size
    // la que está elegida (o las dos del paso elegido): se ven las que casan con ella
    val selKeys = when {
        Cabina.sel.startsWith("s:") -> pl.order.filter { "s:" + it.id == Cabina.sel }.map { it.keyOut }
        Cabina.sel.startsWith("t:") -> Cabina.sel.drop(2).toIntOrNull()?.let { k -> listOfNotNull(pl.order.getOrNull(k)?.keyOut) } ?: emptyList()
        else -> emptyList()
    }.filter { it >= 0 }
    val tp = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER } }
    Column(Modifier.fillMaxWidth().clip(shape).background(p.panelBg).border(sk.b, p.line, shape).padding(14.dp).spot("cab-rueda"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("La órbita de los tonos", 15f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
        Note("Cada canción es un planeta: en la órbita de fuera, los tonos mayores (B); en la de dentro, los menores (A). Casan las que están en el mismo número o al lado. La línea es el camino del remix.", sk)
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = if (maxWidth < 340.dp) maxWidth else 340.dp
            Canvas(Modifier.size(side)) {
                val c = center; val R = size.minDimension / 2
                val rB = R * 0.78f; val rA = R * 0.50f
                fun num(k: Int): Int = NovaRemix.keyCode(k).dropLast(1).toIntOrNull() ?: 12
                fun ang(nm: Int): Double = Math.toRadians(nm * 30.0 - 90.0)
                // el sol
                drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = .45f), Color.Transparent), c, R * 0.3f), R * 0.3f, c)
                // lo que casa con la elegida
                for (k in selKeys) {
                    val nm = num(k); val outer = k < 12
                    for ((ring, d) in listOf((if (outer) rB else rA) to -1, (if (outer) rB else rA) to 0, (if (outer) rB else rA) to 1, (if (outer) rA else rB) to 0)) {
                        val a0 = (((nm + d + 11) % 12) + 1) * 30f - 90f - 13f
                        drawArc(p.accent.copy(alpha = .22f), a0, 26f, false, Offset(c.x - ring, c.y - ring), Size(ring * 2, ring * 2), style = Stroke(16.dp.toPx()))
                    }
                }
                // las dos órbitas y los números
                drawCircle(p.line2, rB, c, style = Stroke(1.5.dp.toPx())); drawCircle(p.line2, rA, c, style = Stroke(1.5.dp.toPx()))
                tp.color = p.muted.toArgb(); tp.textSize = 11.dp.toPx() * sk.tk
                for (nm in 1..12) {
                    val an = ang(nm)
                    val lx = c.x + cos(an).toFloat() * R * 0.93f; val ly = c.y + sin(an).toFloat() * R * 0.93f
                    drawContext.canvas.nativeCanvas.drawText("$nm", lx, ly + tp.textSize * 0.35f, tp)
                    for (r in listOf(rA, rB)) drawCircle(p.line2, 2.dp.toPx(), Offset(c.x + cos(an).toFloat() * r, c.y + sin(an).toFloat() * r))
                }
                tp.textSize = 10.dp.toPx() * sk.tk
                drawContext.canvas.nativeCanvas.drawText("B", c.x, c.y - rB + 14.dp.toPx(), tp)
                drawContext.canvas.nativeCanvas.drawText("A", c.x, c.y - rA + 14.dp.toPx(), tp)
                // dónde va cada canción (si hay varias en el mismo tono, un poco separadas)
                val seen = HashMap<Int, Int>()
                val pos = pl.order.map { s ->
                    val k = s.keyOut
                    if (k < 0) Offset(c.x, c.y) else {
                        val j = seen[k] ?: 0; seen[k] = j + 1
                        val off = if (j == 0) 0.0 else (if (j % 2 == 1) 1 else -1) * ((j + 1) / 2) * Math.toRadians(9.0)
                        val an = ang(num(k)) + off; val r = if (k < 12) rB else rA
                        Offset(c.x + cos(an).toFloat() * r, c.y + sin(an).toFloat() * r)
                    }
                }
                // el camino del remix
                for (k in 0 until n - 1) drawLine(markColor(p, NovaRemix.match(pl.order[k], pl.order[k + 1])).copy(alpha = .75f), pos[k], pos[k + 1], 2.5.dp.toPx())
                // los planetas
                tp.color = android.graphics.Color.WHITE; tp.textSize = 10.5f.dp.toPx() * sk.tk; tp.isFakeBoldText = true
                for (k in 0 until n) {
                    val s = pl.order[k]
                    val on = Cabina.sel == "s:" + s.id
                    drawCircle(hsl(songHue(s.id), .75f, if (p.light) .5f else .6f), (if (on) 13 else 11).dp.toPx(), pos[k])
                    if (on) drawCircle(p.fg, 13.dp.toPx(), pos[k], style = Stroke(2.dp.toPx()))
                    drawContext.canvas.nativeCanvas.drawText("${k + 1}", pos[k].x, pos[k].y + tp.textSize * 0.36f, tp)
                }
                tp.isFakeBoldText = false
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            for (m in 0..2) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(markColor(p, m)))
                T(Cabina.markWord(m), Tipo.DETALLE * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- 8.0 fase 4 · los sonidos de Nova
/** Si Nova toca su sintetizador, lo que pone en este remix y cada sonido para escucharlo. */
@Composable
private fun CabSonRow(sk: Skin, pl: NovaRemix.Plan) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("cab-sonidos"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Sonidos de ${Nova.djName()}", sk, Modifier.weight(1f))
            Box(Modifier.spot("cab-synth")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Cabina.novaSynth) "si" else "no", sk, padH = 12.dp) { Cabina.ponNovaSynth(it == "si") } }
        }
        val txt = Cabina.sonidosText(pl)
        Note(when {
            !Cabina.novaSynth -> "Sin sus sonidos: solo tus canciones y los efectos."
            txt.isEmpty() -> "${Nova.djName()} toca su sintetizador en los momentos fuertes (subidas, golpes, caídas de graves…). En este remix no le toca ninguno."
            else -> "${Nova.djName()} toca su sintetizador en los momentos fuertes, en el tono de cada canción. En este remix: $txt."
        }, sk)
        // (8.2 beta 2 · y su banda, si toca)
        val bt = Cabina.bandaText(pl)
        if (bt.isNotEmpty()) Box(Modifier.spot("cab-banda-texto")) { Note("Su banda toca $bt, siguiendo los acordes de cada canción.", sk, color = p.accent) }
        Lbl("Escúchalos", sk)
        HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
            for (t in NovaSynth.TIPOS) {
                if (NovaBanda.esCapa(t) && !pl.banda) continue   // (las capas de su banda, solo si toca)
                val on = Cabina.sonPv == t
                val cs2 = CircleShape
                Row(Modifier.clip(cs2).background(if (on) p.wash else Color.Transparent).border(sk.b, if (on) p.accent.copy(alpha = .7f) else p.line, cs2)
                    .press(0.96f) { Cabina.listenSon(t) }.spot("cab-son-$t").semantics { contentDescription = "Escuchar ${NovaSynth.nombre(t)}" }
                    .padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T(if (on) (if (Cabina.pvState == "haciendo") "…" else "■") else "▶", Tipo.DETALLE * sk.tk, if (on) p.accent else p.faint, maxLines = 1)
                    T(NovaSynth.nombre(t), Tipo.DETALLE * sk.tk, if (on) p.fg else p.muted, weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 8.0 fase 7 · el mastering
/** Si Nova lo masteriza (lo escucha entero, corrige y le pone el volumen y el techo), y a qué volumen. */
@Composable
private fun CabMasterRow(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("cab-master"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Mastering de ${Nova.djName()}", sk, Modifier.weight(1f))
            Box(Modifier.spot("cab-master-onoff")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Cabina.master) "si" else "no", sk, padH = 12.dp) { Cabina.ponMaster(it == "si") } }
        }
        if (Cabina.master) {
            Box(Modifier.spot("cab-master-vol")) { Seg(listOf("plat" to "Plataformas", "club" to "Fuerte"), if (Cabina.masterLufs > -11) "club" else "plat", sk, stretch = true) { Cabina.ponMasterLufs(if (it == "club") -9.0 else -14.0) } }
            Note((if (Cabina.masterLufs > -11) "Fuerte, como en un club (-9 LUFS): suena más alto, con menos aire entre golpe y golpe. "
                  else "Como piden Spotify o YouTube (-14 LUFS): suena igual de alto que lo demás y respira. ") +
                 "${Nova.djName()} lo escucha entero antes de dártelo: iguala las canciones que se salen de volumen, baja los pasos que se amontonan, quita los graves de sobra donde se juntan dos bajos, lleva los graves al centro, comprime un poco por bandas y deja los picos por debajo de -1 dB. Tarda un poco más.", sk)
        } else Note("Sin mastering: sale como antes, con el limitador sencillo del final.", sk)
    }
}

// ---------------------------------------------------------------- 8.0 · los efectos
/** Si Nova pone sus efectos, y los del total (el maestro: lo último antes del limitador). */
@Composable
private fun CabFxRow(sk: Skin, pl: NovaRemix.Plan) {
    val p = sk.pal
    val shape = sk.r(14f)
    val on = Cabina.sel == "fx:total"
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("cab-efectos"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Efectos de ${Nova.djName()}", sk, Modifier.weight(1f))
            Box(Modifier.spot("cab-novafx")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Cabina.novaFx) "si" else "no", sk, padH = 12.dp) { Cabina.ponNovaFx(it == "si") } }
        }
        Note(if (Cabina.novaFx) "${Nova.djName()} pone los suyos y los mueve con el tiempo: un filtro que se abre al empezar, una sala que crece en los fundidos, subidas antes de los cortes, ecos que se van, bombeo en los bucles y, en el total, ecualizador y compresor según el estilo. Los tuyos van detrás."
             else "Sin los efectos de ${Nova.djName()}: solo suenan los tuyos.", sk)
        val tot = Cabina.fxTotal
        val names = (tot ?: pl.fxTotal).filter { it.on }.mapNotNull { NovaFx.tipo(it.t)?.nombre }
        val rs = sk.r(12f)
        Row(Modifier.fillMaxWidth().clip(rs).background(if (on) p.wash else hole(.22f)).border(sk.b, if (on) p.accent.copy(alpha = .6f) else p.line, rs)
            .press(0.98f) { Cabina.select("fx:total") }.spot("cab-total").semantics { contentDescription = "Efectos del total" }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Ico(I_FX, 20f, p.accent, sw = 2f)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T("Efectos del total", Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                T((if (tot != null) "Tuyos: " else if (names.isNotEmpty()) "De ${Nova.djName()}: " else "") + names.joinToString(", ").ifEmpty { "Ninguno" }, Tipo.DETALLE * sk.tk, p.muted, maxLines = 2)
            }
        }
        if (on) CabFx(sk, "total", "Efectos del total", if (tot == null) pl.fxTotal.filter { it.quien == "nova" } else emptyList())
    }
}

/** Los efectos de una canción o del total: los de Nova (solo se ven), los tuyos (con sus mandos) y añadir uno. */
@Composable
private fun CabFx(sk: Skin, where: String, title: String, nova: List<NovaFx.Spec>) {
    val p = sk.pal
    val shape = sk.r(16f)
    val mine = Cabina.fxOf(where)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(p.panelBg).border(sk.b, p.accent.copy(alpha = .45f), shape).padding(14.dp).spot("cab-fx"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(title, 15f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 2)
        if (nova.isNotEmpty()) Note("${Nova.djName()} pone: " + nova.joinToString(", ") { s -> (NovaFx.tipo(s.t)?.nombre ?: s.t) + (if (s.c.isNotEmpty() || s.v.isNotEmpty()) " (se mueve)" else "") } +
            (if (where == "total") ". Si añades uno, empiezas desde estos y pasan a ser tuyos." else ". Van antes que los tuyos."), sk)
        if (mine.isEmpty()) Note(if (where == "total") "Aún no has cambiado los efectos del total." else "Aún no tiene efectos tuyos.", sk)
        for ((k, s) in mine.withIndex()) key(where + "/" + k + "/" + s.t) { CabFxCard(sk, where, k, s, mine.size) }
        if (Cabina.fxAdd == where) CabFxPick(sk, where)
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
            Box(Modifier.spot("cab-fx-anadir")) { SmallBtn(sk, if (Cabina.fxAdd == where) "Cerrar la lista" else "Añadir efecto", primary = Cabina.fxAdd != where) { Cabina.fxAdd = if (Cabina.fxAdd == where) "" else where; Toque.tick() } }
            if (where == "total" && Cabina.fxTotal != null) Box(Modifier.spot("cab-fx-nova")) { SmallBtn(sk, "Volver a los de ${Nova.djName()}") { Cabina.fxTotalNova() } }
        }
    }
}

/** Un efecto tuyo: su nombre, encendido o apagado, su mezcla y sus mandos; moverlo o quitarlo. */
@Composable
private fun CabFxCard(sk: Skin, where: String, k: Int, s: NovaFx.Spec, n: Int) {
    val p = sk.pal
    val t = NovaFx.tipo(s.t) ?: return
    val shape = sk.r(13f)
    var open by remember(where, k, s.t) { mutableStateOf(true) }
    val fam = NovaFx.FAMILIAS.indexOf(t.familia).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.22f)).border(sk.b, if (s.on) p.line2 else p.line, shape).padding(12.dp).spot("cab-fx-$k"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).press(0.98f) { open = !open }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                T(t.nombre, Tipo.SUB * sk.tk, if (s.on) p.fg else p.muted, weight = FontWeight.Bold, maxLines = 1)
                T(NovaFx.FAMILIA_NOMBRE[fam] + " · " + t.ayuda, Tipo.DETALLE * sk.tk, p.muted, maxLines = 2)
            }
            Box(Modifier.spot("cab-fx-on-$k")) { Seg(listOf("si" to "Sí", "no" to "No"), if (s.on) "si" else "no", sk, padH = 10.dp) { Cabina.fxOn(where, k, it == "si") } }
        }
        if (open && s.on) {
            // (8.0 fase 2 · si el mando va con curva, la curva manda; con vaivén, se mueve alrededor de donde lo pongas)
            fun how(id: String, txt: String) = if (s.c.containsKey(id)) "con curva" else if (s.v.containsKey(id)) "$txt ± vaivén" else txt
            Slider("Mezcla", how("m", NovaFx.fmt("%.0f %%", s.m * 100.0)), s.m, 0f, 1f, 0.01f, sk,
                onChange = { Cabina.fxSet(where, k, "m", it, done = false) }, onDone = { Cabina.fxSet(where, k, "m", it) })
            for (par in t.p) if (!par.oculto) {
                val v = s.p[par.id] ?: par.def
                Slider(par.nombre, how(par.id, par.texto(v)), par.pos(v), 0f, 1f, 0.01f, sk,
                    onChange = { Cabina.fxSet(where, k, par.id, par.valor(it), done = false) }, onDone = { Cabina.fxSet(where, k, par.id, par.valor(it)) })
            }
            if (t.id.startsWith("frenazo")) Note("Frena al final de su trozo (en el total, al final de la última canción).", sk)
            else if (NovaFx.unaVez(t.id)) Note("Suena al final de su trozo (en el total, al final de la última canción).", sk)
            CabFxAuto(sk, where, k, s, t)
        }
        HFlow(8.dp, 6.dp, Modifier.fillMaxWidth()) {
            if (k > 0) SmallBtn(sk, "Antes") { Cabina.fxMove(where, k, -1) }
            if (k < n - 1) SmallBtn(sk, "Después") { Cabina.fxMove(where, k, 1) }
            Box(Modifier.spot("cab-fx-quitar-$k")) { SmallBtn(sk, "Quitar") { Cabina.fxDel(where, k) } }
        }
    }
}

/** 8.0 fase 2 · Mover un mando con el tiempo: cuál, y cómo (quieto, con una curva dibujada o con un vaivén al ritmo). */
@Composable
private fun CabFxAuto(sk: Skin, where: String, k: Int, s: NovaFx.Spec, t: NovaFx.Tipo) {
    val pars = listOf("m" to "Mezcla") + t.p.filter { !it.oculto }.map { it.id to it.nombre }
    val key0 = "$where|$k|"
    val cur = Cabina.fxAuto.takeIf { it.startsWith(key0) }?.removePrefix(key0) ?: ""
    Column(Modifier.fillMaxWidth().spot("cab-fxa-$k"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl("Mover con el tiempo", sk)
        HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
            for ((id, nm) in pars) {
                val mark = if (s.c.containsKey(id)) " · curva" else if (s.v.containsKey(id)) " · vaivén" else ""
                Box(Modifier.spot("cab-fxa-$k-$id")) { Chip(nm + mark, cur == id, sk, padV = 6.dp, padH = 11.dp) { Cabina.fxAuto = if (cur == id) "" else key0 + id; Toque.tick() } }
            }
        }
        if (cur.isNotEmpty() && pars.any { it.first == cur }) CabFxAutoPanel(sk, where, k, s, t, cur)
    }
}

@Composable
private fun CabFxAutoPanel(sk: Skin, where: String, k: Int, s: NovaFx.Spec, t: NovaFx.Tipo, par: String) {
    val p = sk.pal
    val pi = t.idx(par); val pp = if (pi >= 0) t.p[pi] else null
    val mode = Cabina.fxModeOf(where, k, par)
    val shape = sk.r(12f)
    val bars = Cabina.fxRange(where)
    val nb = bars.roundToInt()
    val span = if (where == "total") "todo el remix ($nb compases)" else "su trozo ($nb compases)"
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(10.dp).spot("cab-fxa-panel"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.spot("cab-fxa-modo")) {
            Seg(listOf("fijo" to "Quieto", "curva" to "Curva", "vaiven" to "Vaivén"), mode, sk, padH = 12.dp) { Cabina.fxMode(where, k, par, it) }
        }
        when (mode) {
            "curva" -> {
                CabFxLienzo(sk, where, k, par, pp, bars)
                Note("Dibuja con el dedo: de izquierda a derecha es $span; arriba, " + (if (pp != null) pp.texto(pp.valor(1f)) else "100 %") + "; abajo, " + (if (pp != null) pp.texto(pp.valor(0f)) else "0 %") + ".", sk)
                HFlow(8.dp, 6.dp, Modifier.fillMaxWidth().spot("cab-fxa-rampas")) {
                    SmallBtn(sk, "Sube") { Cabina.fxRamp(where, k, par, "sube") }
                    SmallBtn(sk, "Baja") { Cabina.fxRamp(where, k, par, "baja") }
                    SmallBtn(sk, "Sube y baja") { Cabina.fxRamp(where, k, par, "subebaja") }
                    SmallBtn(sk, "Sube al final") { Cabina.fxRamp(where, k, par, "final") }
                }
            }
            "vaiven" -> {
                val w = s.v[par] ?: floatArrayOf(0f, 4f, 0.5f, 0f)
                val forma = w[0].roundToInt().coerceIn(0, NovaFx.FORMAS.size - 1)
                var ci = NovaFx.CADA.indices.minByOrNull { abs(NovaFx.CADA[it] - w[1]) } ?: 4
                HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
                    for (i in NovaFx.FORMAS.indices) Box(Modifier.spot("cab-fxa-forma-$i")) {
                        Chip(NovaFx.FORMAS[i], i == forma, sk, padV = 6.dp, padH = 11.dp) { Cabina.fxVaiven(where, k, par, i, w[1], w[2]); Toque.tick() }
                    }
                }
                CabVaivenDibujo(sk, forma, w[1], w[2])
                Slider("Cada", NovaFx.CADA_NOMBRE[ci], ci.toFloat(), 0f, (NovaFx.CADA.size - 1).toFloat(), 1f, sk,
                    onChange = { ci = it.roundToInt().coerceIn(0, NovaFx.CADA.size - 1); Cabina.fxVaiven(where, k, par, forma, NovaFx.CADA[ci], w[2], done = false) },
                    onDone = { val j = it.roundToInt().coerceIn(0, NovaFx.CADA.size - 1); Cabina.fxVaiven(where, k, par, forma, NovaFx.CADA[j], w[2]) })
                Slider("Cuánto", NovaFx.fmt("%.0f %%", w[2] * 100.0), w[2], 0f, 1f, 0.01f, sk,
                    onChange = { Cabina.fxVaiven(where, k, par, forma, w[1], it, done = false) }, onDone = { Cabina.fxVaiven(where, k, par, forma, w[1], it) })
                Note("Sube y baja al ritmo de la canción, alrededor de donde lo pongas arriba.", sk)
            }
            else -> Note("Quieto: se queda donde lo pongas arriba todo el rato.", sk)
        }
    }
}

/** El lienzo de una curva: se dibuja con el dedo (y los compases, de fondo). */
@Composable
private fun CabFxLienzo(sk: Skin, where: String, k: Int, par: String, pp: NovaFx.Par?, bars: Float) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val vv = Cabina.ver
    val n = Cabina.NPTS
    var live by remember(where, k, par) { mutableStateOf<FloatArray?>(null) }
    val pts = live ?: Cabina.fxCurvePts(where, k, par) ?: FloatArray(n) { 0.5f }
    val cs = sk.r(10f)
    val drag = Modifier.pointerInput(where, k, par) {
        val pad = 10.dp.toPx()
        var last = -1
        fun jAt(px: Float): Int = (((px - pad) / max(1f, size.width - 2 * pad)) * (n - 1)).roundToInt().coerceIn(0, n - 1)
        fun vAt(py: Float): Float = (1f - (py - pad) / max(1f, size.height - 2 * pad)).coerceIn(0f, 1f)
        fun paint(px: Float, py: Float) {
            val b = (live ?: Cabina.fxCurvePts(where, k, par) ?: FloatArray(n) { 0.5f }).copyOf()
            val j = jAt(px); val v = vAt(py)
            if (last < 0 || last == j) b[j] = v
            else { val lv = b[last]; val d = if (j > last) 1 else -1; var q = last; while (q != j) { q += d; b[q] = lv + (v - lv) * (q - last).toFloat() / (j - last).toFloat() } }
            last = j; live = b
            Cabina.fxCurve(where, k, par, b, done = false)
        }
        fun end() { val b = live; last = -1; if (b != null) Cabina.fxCurve(where, k, par, b); live = null }
        detectDragGestures(onDragStart = { o -> last = -1; paint(o.x, o.y) }, onDragEnd = { end() }, onDragCancel = { end() }, onDrag = { ch, _ -> paint(ch.position.x, ch.position.y) })
    }
    Canvas(Modifier.fillMaxWidth().height(112.dp).clip(cs).background(hole(.25f)).border(sk.b, p.line, cs).then(drag).spot("cab-fxa-lienzo")) {
        val pad = 10.dp.toPx()
        val w = size.width - 2 * pad; val h = size.height - 2 * pad
        // los compases (en el total, de cuatro en cuatro)
        val every = if (bars > 48) 4 else 1
        var bb = 0
        while (bb <= bars + 0.01f) { val xx = pad + w * bb / bars; drawLine(if (bb % 4 == 0) p.line2 else p.line, Offset(xx, 0f), Offset(xx, size.height), if (bb % 4 == 0) 1.5f else 1f); bb += every }
        drawLine(p.line, Offset(0f, pad), Offset(size.width, pad), 1f); drawLine(p.line, Offset(0f, pad + h), Offset(size.width, pad + h), 1f)
        val path = Path()
        for (j in 0 until n) { val px = pad + w * j / (n - 1); val py = pad + h * (1f - pts[j]); if (j == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        drawPath(path, p.accent, style = Stroke(3.dp.toPx()))
    }
}

/** Cómo sube y baja un vaivén, dibujado (dos compases). */
@Composable
private fun CabVaivenDibujo(sk: Skin, forma: Int, cada: Float, cuanto: Float) {
    val p = sk.pal
    val cs = sk.r(10f)
    val vz = remember(forma, cada, cuanto) { NovaFx.Vaiven(floatArrayOf(forma.toFloat(), cada, cuanto, 0f)) }
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(cs).background(hole(.25f)).border(sk.b, p.line, cs).spot("cab-fxa-ola")) {
        val pad = 8.dp.toPx()
        val w = size.width - 2 * pad; val h = size.height - 2 * pad
        for (g in 0..8) { val xx = pad + w * g / 8f; drawLine(if (g % 4 == 0) p.line2 else p.line, Offset(xx, 0f), Offset(xx, size.height), 1f) }
        val path = Path(); val m = 160
        for (j in 0..m) {
            val g = 8.0 * j / m
            val y = 0.5 + 0.5 * cuanto * vz.onda(g)
            val px = pad + w * j / m; val py = pad + h * (1f - y.toFloat())
            if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, p.accent, style = Stroke(2.4f.dp.toPx()))
    }
}

/** La lista para añadir un efecto, por familias. */
@Composable
private fun CabFxPick(sk: Skin, where: String) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().spot("cab-fx-lista"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
            for (i in NovaFx.FAMILIAS.indices) Box(Modifier.spot("cab-fx-fam-${NovaFx.FAMILIAS[i]}")) {
                Chip(NovaFx.FAMILIA_NOMBRE[i], Cabina.fxFam == NovaFx.FAMILIAS[i], sk, padV = 7.dp, padH = 12.dp) { Cabina.fxFam = NovaFx.FAMILIAS[i]; Toque.tick() }
            }
        }
        for (t in NovaFx.TIPOS) if (t.familia == Cabina.fxFam) {
            val shape = sk.r(12f)
            Row(Modifier.fillMaxWidth().clip(shape).background(hole(.22f)).border(sk.b, p.line, shape).press(0.98f) { Cabina.fxAddTo(where, t.id) }
                .spot("cab-fx-tipo-${t.id}").semantics { contentDescription = "Añadir ${t.nombre}" }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    T(t.nombre, Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                    T(t.ayuda, Tipo.DETALLE * sk.tk, p.muted, maxLines = 2)
                }
                T("+", 18f * sk.tk, p.accent, weight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** En «Crear un remix»: los proyectos guardados del Estudio (abrir o borrar). */
@Composable
internal fun CabProjects(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val pv = Cabina.projVer
    val list = Cabina.projects()
    if (list.isEmpty()) return
    var armed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().spot("remix-proyectos"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Lbl("Tus proyectos del Estudio", sk)
        val fmt = remember { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.forLanguageTag("es-ES")) }
        for ((k, m) in list.take(5).withIndex()) {
            val id = Json.s(m["id"]); val n = Json.list(m["ids"])?.size ?: 0
            val shape = sk.r(12f)
            Row(Modifier.fillMaxWidth().clip(shape).background(hole(.22f)).border(sk.b, p.line, shape).press(0.98f) { Cabina.load(id) }.spot("remix-proy-$k")
                .semantics { contentDescription = "Abrir el proyecto ${Json.s(m["name"])}" }.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ico(I_CABINA, 20f, p.accent, sw = 2f)
                Column(Modifier.weight(1f)) {
                    T(Json.s(m["name"]).ifEmpty { "Proyecto" }, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                    T("$n canciones · " + fmt.format(java.util.Date(Json.l(m["at"]))), Tipo.DETALLE * sk.tk, p.muted, family = Mono, maxLines = 1)
                }
                Box(Modifier.press { if (armed == id) { Cabina.delete(id); armed = "" } else armed = id }.spot("remix-proy-borrar-$k")
                    .semantics { contentDescription = "Borrar el proyecto" }.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    T(if (armed == id) "Borrar" else "×", if (armed == id) 12.5f * sk.tk else 16f * sk.tk, if (armed == id) p.bad else p.muted, weight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/** (8.0 fase 6) Los nombres de las 4 pistas. */
private val PISTA_N = listOf("Voz", "Batería", "Bajo", "Lo demás")
