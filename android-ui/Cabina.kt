package __PACKAGE__

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * El Estudio de DJ: el remix a tu manera, con la ayuda de Nova. Se abre desde «Remix» (con las canciones elegidas), desde el
 * menú de una canción, desde un remix hecho («Retocar en el Estudio») o desde un proyecto guardado. Aquí está lo que hace; lo
 * que se ve, en Estudio.kt, EstudioPiezas.kt y EstudioEfectos.kt.
 *
 * - El remix es una fila de piezas (9.0 beta 4, [Piezas]): cada una es una canción, con la parte que suena, sus pistas y sus
 *   efectos. Una canción puede salir varias veces. Se mueven, se repiten y se quitan, y todo se puede deshacer.
 * - El paso entre dos: el tipo (Auto, Salto, Fundido, Filtro, Bucle, Eco, Corte, Mashup o Personalizado), cuántos compases dura
 *   y, en «Personalizado», las curvas de volumen, graves, filtro y voz de las dos. Entre cada dos, si casan, casan con un ajuste
 *   (medio tono) o chocan.
 * - Los efectos de una pieza y de todo el remix (el motor está en NovaFx), que se pueden mover con una curva o con un vaivén.
 * - Escuchar un paso, una pieza, una pista o un sonido de Nova hace solo ese trozo y lo pone.
 * - «Guardar» (y al hacer el remix, se guarda solo): sale en «Remix», en «Montarlo yo en el Estudio», para volver otro día.
 *
 * Lo que no se toca lo decide Nova, como en sus remixes. El motor está en NovaRemix (Opts.order, segT, tType, tBars, curves…).
 */
internal object Cabina {
    /**
     * El paso elegido entre dos canciones (t: NovaRemix.BLEND…MASHUP, o -1 si lo elige Nova; x: compases; c: sus curvas
     * si es «personal»; v: la voz de la que se va en fundidos y filtros: -1 lo que elija Nova, 0 se queda, 1 se quita).
     */
    class Paso(val t: Int, val x: Int, val c: FloatArray?, val v: Int = -1)

    /** Lo que suena, en orden. (9.0 beta 4 · una canción puede salir varias veces, cada vez con lo suyo: cada vez es una pieza; ver [Piezas].) */
    val ids = mutableStateListOf<String>()
    /** 8.2 beta 5 · Las que hacen falta en el Estudio: basta una (las demás se añaden dentro). */
    const val MIN = 1
    /** 9.0 beta 4 · Los compases del trozo más corto (el motor, con el repertorio de ahora, ya los une bien). */
    const val MINIMO = 2
    /** 8.2 beta 5 · Se están eligiendo canciones para añadirlas (9.0 beta 4 · en [Suma]). */
    var anadir by mutableStateOf(false)
    private val songs = HashMap<String, NovaRemix.Song>()          // lo escuchado, tal cual
    /** El trozo elegido de cada pieza: {desde, hasta} en segundos de la canción. */
    val seg = mutableStateMapOf<String, DoubleArray>()
    /** Los pasos elegidos, por las dos piezas («a>b»: si cambias el orden, los de otras parejas vuelven a «Auto»). */
    val pasos = mutableStateMapOf<String, Paso>()
    /** (7.0 beta 3) las piezas que van sin su voz */
    val noVoz = mutableStateMapOf<String, Boolean>()
    /** (8.0 fase 6) el volumen de las pistas de cada pieza: {voz, batería, bajo, resto}, de 0 a 1 */
    val niveles = mutableStateMapOf<String, FloatArray>()
    /** (8.0 fase 6) la pista que se está escuchando: «<pieza>|<pista>» (vacío: ninguna) */
    var pistaPv by mutableStateOf(""); private set
    /** (9.0 beta 4) la pieza que se está escuchando sola (vacío: ninguna) */
    var trozoPv by mutableStateOf(""); private set
    /** (9.0 beta 4) la línea del remix: sus partes, con la pieza de cada una */
    var linea by mutableStateOf<List<Trozos.Trozo>>(emptyList()); private set
    /** (9.0 beta 4) lo que ha entendido de cada canción al escucharla, y lo que está desplegado en la pantalla */
    val oido = mutableStateMapOf<String, String>()
    val abierto = mutableStateMapOf<String, Boolean>()
    /** (8.0 fase 6) lo que tardará en separar el remix (s, más o menos) y si separa pistas */
    var sepEst by mutableIntStateOf(0); private set
    var sepPistas by mutableStateOf(false); private set
    /** (8.0) los efectos tuyos de cada pieza, en orden */
    val fx = mutableStateMapOf<String, List<NovaFx.Spec>>()
    /** (8.0) los tuyos del total (null: los de Nova) */
    var fxTotal by mutableStateOf<List<NovaFx.Spec>?>(null); private set
    /** (8.0) Nova pone sus efectos (en los pasos y en el total) */
    var novaFx by mutableStateOf(true); private set
    /** (9.0 beta 4) con qué repertorio de efectos los pone: el de ahora, o el de cuando se hizo el proyecto */
    private var fxv = NovaRemix.FXV
    /** (9.0 beta 4) la semilla del remix de Nova que se retoca (con ella salen sus mismos detalles), cómo entra (−1: lo elige ella) y las entradas de tus últimos, que no repite */
    private var seed = 0L; private var entrada = -1; private var evita = IntArray(0)
    private val atras = Deshace<String>()
    /** (9.0 beta 4) si queda algo que deshacer, y si Nova está montando el remix entero */
    var puede by mutableStateOf(false); private set
    var montando by mutableStateOf(false); private set
    /** (9.0 beta 4) el último remix hecho aquí: al volver a él, todo está como lo dejaste */
    private var suyo: NovaRemix.Plan? = null
    /** (8.0 fase 4) Nova toca su sintetizador (subidas, golpes, caídas de graves, redobles…) */
    var novaSynth by mutableStateOf(true); private set
    /** (8.0 fase 7) el mastering de Nova y su volumen final (-14 LUFS como las plataformas · -9 fuerte, de club) */
    var master by mutableStateOf(true); private set
    var masterLufs by mutableStateOf(-14.0); private set
    /** (8.0 fase 4) el sonido de Nova que se está escuchando en el Estudio (vacío: ninguno) */
    var sonPv by mutableStateOf(""); private set
    /** (8.0) dónde está abierta la lista para añadir un efecto («s:<pieza>» o «total»; vacío: cerrada) y qué familia enseña */
    var fxAdd by mutableStateOf("")
    var fxFam by mutableStateOf("montadas")   // (9.0 beta 4 · primero, las combinaciones ya montadas; luego, las familias)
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
    @Volatile private var lisGen = 0
    @Volatile private var planGen = 0
    private val main = Handler(Looper.getMainLooper())
    /** (lo que se mide de cada plan, de uno en uno y sin parar la pantalla) */
    private val aparte = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "orbita-estudio").also { it.priority = Thread.NORM_PRIORITY - 1 } }

    /** 9.0 beta 4 · Algo que no puede parar la pantalla, por su orden; y, con lo que salga, de vuelta a ella. */
    fun detras(que: String, f: () -> Unit) = aparte.execute { try { f() } catch (e: Throwable) { Nativo.note("estudio: $que: ${e.javaClass.simpleName}: ${e.message}") } }
    fun delante(f: () -> Unit) { main.post(f) }

    /** 9.0 beta 4 · Si el remix está montado con las piezas que hay ahora. */
    fun montado(): Boolean { val o = plan?.order ?: return false; return o.isNotEmpty() && o.size == ids.size && o.indices.all { o[it].id == Piezas.de(ids[it]) } }

    fun key(i: Int): String = if (i >= 0 && i + 1 < ids.size) ids[i] + ">" + ids[i + 1] else ""
    /** Cuántas canciones distintas hay. */
    fun canciones(): Int = Piezas.canciones(ids).size

    // ---------------------------------------------------------------- abrir
    /** Lo elegido, como al empezar. */
    private fun limpia() {
        seg.clear(); pasos.clear(); noVoz.clear(); niveles.clear(); fx.clear(); fxTotal = null; novaFx = true; fxv = NovaRemix.FXV; novaSynth = true; master = true; masterLufs = -14.0; fxAdd = ""; fxAuto = ""; seed = 0L; entrada = -1
    }
    /** Con estas canciones: Nova las escucha y las ordena (o en este orden, con keep). */
    fun open(list: List<String>, keep: Boolean = false, project: Map<String, Any?>? = null, from: NovaRemix.Plan? = null) {
        if (busy) { Ventanas.open("cabina"); return }
        stopPv()
        val ok = Piezas.caben(list, Remix.MAX) { Lib.byId(it) != null }
        // (8.2 beta 5 · con cualquier canción: basta una; las demás se añaden dentro)
        if (ok.size < MIN) { Nativo.toast("Elige una canción de tu biblioteca"); return }
        ids.clear(); ids.addAll(ok); limpia(); sel = ""; err = ""; plan = null; linea = emptyList(); total = 0.0; projId = ""; name = ""; anadir = false; suyo = null; oido.clear()
        atras.olvida(); puede = false; abierto.clear(); evita = Remix.entradasRecientes()
        if (project != null) { projId = Json.s(project["id"]); name = Json.s(project["name"]); pon(project) }
        if (from != null) ponPlan(from)
        Toque.tick(); Ventanas.open("cabina")
        listen(!keep)
    }

    /**
     * Todo lo elegido: es lo que se guarda en un proyecto y a lo que se vuelve al deshacer (por eso, siempre escrito igual: si no cambia nada, sale
     * lo mismo). Los nombres de sus claves son los de los proyectos ya guardados.
     */
    private fun datos(): LinkedHashMap<String, Any?> = linkedMapOf(
        "style" to Remix.style, "dur" to Remix.durCab, "names" to Remix.names, "perso" to Remix.perso, "banda" to Remix.banda,
        "ids" to ids.toList(), "seg" to seg.filterKeys { it in ids }.toSortedMap().mapValues { it.value.toList() },
        "pasos" to pasos.filterKeys { k -> k.split(">").all { it in ids } }.toSortedMap().mapValues { (_, p) -> mapOf("t" to p.t, "x" to p.x, "c" to p.c?.toList(), "v" to p.v) },
        "noVoz" to noVoz.filter { it.value && it.key in ids }.keys.sorted(),
        "niveles" to niveles.filterKeys { it in ids }.toSortedMap().mapValues { it.value.map { v -> v.toDouble() } },
        "fx" to fx.filterKeys { it in ids }.toSortedMap().mapValues { NovaFx.Spec.json(it.value) },
        "fxTotal" to fxTotal?.let { NovaFx.Spec.json(it) }, "novaFx" to novaFx, "fxv" to fxv, "novaSynth" to novaSynth,
        "master" to master, "masterLufs" to masterLufs, "seed" to seed, "entrada" to entrada)
    /** Pone lo elegido en un proyecto (o antes del último cambio); las piezas ya están puestas. */
    private fun pon(m: Map<String, Any?>) {
        Json.s(m["style"]).takeIf { d -> Remix.STYLES.any { it.first == d } }?.let { Remix.pickStyle(it) }
        Json.s(m["dur"]).takeIf { d -> Remix.DURS_CAB.any { it.first == d } }?.let { Remix.pickDurCab(it) }
        Remix.pickPerso(Json.s(m["perso"]))   // (8.0 fase 5; los proyectos de antes, sin personalidad)
        (m["banda"] as? Boolean)?.let { Remix.pickBanda(it) }
        Json.obj(m["seg"])?.forEach { (id, v) -> val a = Json.list(v); if (a != null && a.size >= 2) seg[id] = doubleArrayOf(Json.d(a[0]), Json.d(a[1])) }
        Json.obj(m["pasos"])?.forEach { (k, v) ->
            val q = Json.obj(v) ?: return@forEach
            // (las curvas de la beta 2 son 6; desde la beta 3, 8: con las de la voz)
            val c = NovaRemix.full(Json.list(q["c"])?.map { Json.d(it).toFloat() }?.toFloatArray())
            pasos[k] = Paso(Json.d(q["t"]).toInt(), Json.d(q["x"]).toInt(), c, if (q.containsKey("v")) Json.d(q["v"]).toInt() else -1)
        }
        Json.list(m["noVoz"])?.forEach { noVoz[Json.s(it)] = true }
        Json.obj(m["niveles"])?.forEach { (id, v) -> val a = Json.list(v); if (a != null && a.size >= 4) niveles[id] = FloatArray(4) { Json.d(a[it]).toFloat().coerceIn(0f, 1f) } }
        Json.obj(m["fx"])?.forEach { (id, v) -> val l = NovaFx.Spec.lista(Json.s(v)); if (l.isNotEmpty()) fx[id] = l }
        if (m["fxTotal"] != null) fxTotal = NovaFx.Spec.lista(Json.s(m["fxTotal"]))
        (m["novaFx"] as? Boolean)?.let { novaFx = it }
        (m["novaSynth"] as? Boolean)?.let { novaSynth = it }
        fxv = (m["fxv"] as? Number)?.toInt() ?: 1   // (9.0 beta 4 · los de antes, con los efectos que Nova usaba entonces: suenan igual)
        (m["master"] as? Boolean)?.let { master = it }
        (m["masterLufs"] as? Number)?.let { masterLufs = if (it.toDouble() > -11) -9.0 else -14.0 }
        seed = Json.l(m["seed"]); entrada = (m["entrada"] as? Number)?.toInt() ?: -1
    }
    /** Lo de un remix de Nova, pieza a pieza: sus trozos, sus pasos, tus efectos y su semilla (con ella, todo lo que pone Nova sale igual). */
    private fun ponPlan(p: NovaRemix.Plan) {
        val nom = Piezas.nombra(p.order.map { it.id })
        for ((i, s) in p.order.withIndex()) {
            val q = nom[i]
            if (s.barT.isNotEmpty()) seg[q] = doubleArrayOf(s.barT[min(s.body, s.barT.size - 1)], s.barT[min(s.body + s.len, s.barT.size - 1)])
            if (s.inst) noVoz[q] = true
            s.lv?.let { niveles[q] = it.clone() }
            // (8.0 · los efectos tuyos; los de Nova los vuelve a poner ella)
            val mine = p.fxDe(i).filter { it.quien != "nova" }.map { it.copia() }; if (mine.isNotEmpty()) fx[q] = mine
            if (i + 1 < p.order.size) {
                val t = p.trans[i]
                pasos[q + ">" + nom[i + 1]] = Paso(t, p.xBars[i], p.curves.getOrNull(i)?.clone(), if (p.stems && (t == NovaRemix.BLEND || t == NovaRemix.FILTRO)) p.vz.getOrElse(i) { 0 } else -1)
            }
        }
        novaFx = p.novaFx; fxv = p.fxv; novaSynth = p.novaSynth; master = p.master; masterLufs = if (p.masterLufs > -11) -9.0 else -14.0
        if (p.fxTotal.any { it.quien != "nova" }) fxTotal = p.fxTotal.map { it.copia() }
        seed = p.seed; entrada = p.entrada
    }

    /** «Retocar en el Estudio»: el remix que acaba de hacer Nova, tal cual y en piezas, para cambiarlo. Si se hizo aquí, como lo dejaste. */
    fun fromPlan(p: NovaRemix.Plan) {
        if (p === suyo && plan != null && !busy) { Toque.tick(); Ventanas.open("cabina"); return }
        // (con su estilo y su género, aunque ahora estén puestos otros)
        if (!busy) { Remix.pickStyle(NovaRemix.SNAME[p.style]); Remix.pickPerso(NovaRemix.PNAME.getOrNull(p.perso) ?: ""); if (p.perso >= 0) Remix.pickBanda(p.banda) }
        open(Piezas.nombra(p.order.map { it.id }), keep = true, from = p)
    }
    /** El remix de aquí ya está hecho: este es su plan. */
    fun hizo(p: NovaRemix.Plan) { suyo = p }

    fun close() { if (busy) para(); stopPv(); Ventanas.gone("cabina") }
    /** 9.0 beta 4 · «Parar» mientras escucha: si ya había un remix montado, se queda como estaba antes de añadirle nada. */
    fun para() {
        if (!busy) return
        lisGen++; busy = false; step = ""
        val m = atras.esta()?.takeIf { plan != null }?.let { Json.obj(Json.parseOr(it, null)) }
        if (m == null) { Ventanas.gone("cabina"); return }
        repon(m); replan()
    }

    private fun listen(auto: Boolean) {
        busy = true; step = "Empezando…"; prog = 0f; val my = ++lisGen
        val todas = ids.toList(); val want = Piezas.canciones(todas)
        fun di(cosa: () -> Unit) { main.post { if (my == lisGen) cosa() } }
        val th = Thread({
            try {
                val got = ArrayList<NovaRemix.Song>(); val mal = ArrayList<String>()
                for ((i, id) in want.withIndex()) {
                    if (my != lisGen) return@Thread
                    di { prog = i / want.size.toFloat() }
                    // (9.0 beta 4 · si una no se puede leer, el remix sigue con las demás)
                    val s = try { Remix.hear(id) { t -> di { step = "Escuchando «$t» (${i + 1} de ${want.size})" } } } catch (e: IllegalStateException) { null }
                    if (s == null) { mal.add(id); continue }
                    got.add(s); val que = try { s.entiende() } catch (e: Throwable) { "" }; di { oido[id] = que }
                }
                if (got.isEmpty()) throw IllegalStateException(if (want.size == 1) "No he podido leer «${Lib.byId(want[0])?.title ?: ""}»." else "No he podido leer ninguna de esas canciones.")
                var order = todas.filter { q -> got.any { it.id == Piezas.de(q) } }
                // (Nova las ordena: el orden de su mejor plan)
                if (auto && got.size >= 2 && order.size == got.size) {
                    val op = NovaRemix.Opts(); op.perSong = Remix.perSong(); op.style = Remix.styleIdx(); op.perso = Remix.persoIdx()
                    order = NovaRemix.plan(got.map { it.copy() }, op).order.map { it.id }
                }
                di {
                    for (s in got) songs[s.id] = s
                    while (songs.size > 40) songs.remove(songs.keys.first { it !in want })
                    ids.clear(); ids.addAll(order)
                    busy = false; step = ""; prog = 1f
                    if (mal.isNotEmpty()) Nativo.toast(if (mal.size == 1) "No he podido leer «${Lib.byId(mal[0])?.title ?: ""}»: la dejo fuera" else "Hay ${mal.size} canciones que no he podido leer: las dejo fuera", 4200)
                    replan()
                }
            } catch (e: Throwable) {
                Nativo.note("cabina: ${e.javaClass.simpleName}: ${e.message}")
                di { if (plan != null) { para(); Nativo.toast(e.message ?: "No he podido escucharla", 4200) } else { busy = false; step = ""; err = e.message ?: "No he podido escuchar las canciones" } }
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
        op.novaFx = novaFx; op.fxv = fxv
        // (9.0 beta 4 · con la semilla y la entrada del remix que se retoca, lo que pone Nova sale igual)
        op.seed = seed; op.entrada = entrada; op.evitaEntradas = evita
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

    /** Vuelve a hacer el plan con lo elegido (es rápido: no escucha nada). Cada vez, lo de antes se guarda por si quieres volver. */
    fun replan() {
        atras.mira(Json.str(datos())); puede = atras.hay()
        val list = ids.mapNotNull { q -> songs[Piezas.de(q)]?.copy() }
        if (list.isEmpty() || list.size != ids.size) { plan = null; planGen++; ver++; return }
        try { val pl = NovaRemix.plan(list, opts()); plan = pl; err = ""; mide(pl) }
        catch (e: Throwable) {
            Nativo.note("cabina: plan: ${e.javaClass.simpleName}: ${e.message}")
            err = "No he podido montar el remix así. Deshaz el último cambio, o prueba con otro."
        }
        ver++
    }
    /** Lo que dura, lo que hay que separar y la línea del plan (9.0 beta 4 · aparte: con muchas piezas, en la pantalla se notaría). Solo cuenta el último. */
    private fun mide(pl: NovaRemix.Plan) {
        val my = ++planGen
        aparte.execute {
            if (my != planGen) return@execute
            var dura = 0.0; var sep = 0.0; var est = 0; var cuatro = false
            try {
                val r = NovaRemix.Renderer(pl, NovaAudioEngine.DecoderFactory { _ -> throw IllegalStateException("(solo para medir)") }, NovaRemix.Voices())
                dura = r.total / NovaRemix.SR.toDouble(); sep = if (pl.stems || pl.pistas) r.sepSecs() else 0.0
                cuatro = r.sepMask() and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0; est = if (cuatro) Pistas.estSecs(r) else Voces.estSecs(sep)
            } catch (e: Throwable) { dura = 0.0; sep = 0.0; est = 0; cuatro = false }
            val l = try { Trozos.lee("{" + NovaQC.lineaJson(NovaQC.mira(pl, null), pl) + "}") } catch (e: Throwable) { emptyList() }
            main.post { if (my == planGen) { total = dura; sepSecs = sep; sepEst = est; sepPistas = cuatro; if (l != linea) linea = l } }
        }
    }

    /** 9.0 beta 4 · «Deshacer»: todo como estaba antes del último cambio. */
    fun deshaz() {
        if (busy || montando) return
        val m = Json.obj(Json.parseOr(atras.vuelve() ?: return, null)) ?: return
        repon(m); stopPv(); Nativo.haptic(longArrayOf(0, 6))
        if (Piezas.canciones(ids).all { songs.containsKey(it) }) replan() else listen(false)
    }
    /** Todo como estaba en [m] (lo de [datos]). */
    private fun repon(m: Map<String, Any?>) {
        ids.clear(); ids.addAll(Json.list(m["ids"])?.map { Json.s(it) } ?: emptyList()); limpia(); pon(m)
        if (sel.startsWith("s:") && sel.drop(2) !in ids || sel.startsWith("t:") && (sel.drop(2).toIntOrNull() ?: 0) >= ids.size - 1) sel = ""
    }
    /** 9.0 beta 4 · «Atrás» dentro del Estudio: cierra lo último que esté abierto (devuelve si había algo). */
    fun vuelve(): Boolean {
        if (anadir) { anadir = false; return true }
        if (busy) { if (plan == null) return false; para(); return true }
        if (fxAdd.isNotEmpty()) { fxAdd = ""; return true }
        if (sel.isNotEmpty()) { sel = ""; return true }
        return false
    }

    fun select(what: String) { sel = if (sel == what) "" else what; Toque.tick() }

    fun move(i: Int, d: Int) = lleva(i, i + d)
    /** Lleva la pieza i al puesto j (las de en medio se corren). */
    fun lleva(i: Int, j: Int) {
        if (busy || i == j || i !in ids.indices || j !in ids.indices) return
        ids.add(j, ids.removeAt(i)); if (sel.startsWith("t:")) sel = ""
        Nativo.haptic(longArrayOf(0, 6)); replan()
    }

    /** 8.2 beta 5 · Añadir una canción al Estudio (al final): la escucha —si ya la escuchó, al momento— y rehace el plan. (9.0 beta 4 · si ya estaba, sale otra vez, con otra de sus partes.) */
    fun add(id: String) = suma(listOf(id))
    /** 9.0 beta 4 · Y varias de una vez. */
    fun suma(l: List<String>) {
        if (busy) return
        val hay = Piezas.canciones(ids).toHashSet(); val van = l.filter { Lib.byId(it) != null }; if (van.isEmpty()) return
        val caben = van.filter { it in hay || hay.size < Remix.MAX && hay.add(it) }
        if (caben.isEmpty()) { Nativo.toast("En un remix van como mucho ${Remix.MAX} canciones"); return }
        if (llena()) return
        for (id in caben) if (ids.size < Piezas.MAX) ids.add(Piezas.otra(ids, id))
        sel = ""; Toque.tick()
        if (caben.all { songs.containsKey(it) }) replan() else listen(false)
    }
    private fun llena(): Boolean = (ids.size >= Piezas.MAX).also { if (it) Nativo.toast("En un remix caben ${Piezas.MAX} trozos") }
    /** 9.0 beta 4 · Que esa canción salga otra vez, justo detrás: Nova le busca otra de sus partes (y se queda abierta, para elegirla tú). */
    fun otraVez(i: Int) {
        if (busy || i !in ids.indices || llena()) return
        val q = Piezas.otra(ids, ids[i]); ids.add(i + 1, q); sel = "s:$q"
        Nativo.haptic(longArrayOf(0, 6)); replan()
    }

    fun remove(i: Int) {
        if (busy || i !in ids.indices) return
        if (ids.size <= MIN) { Nativo.toast("Deja al menos una canción"); return }
        val q = ids.removeAt(i); sel = ""
        seg.remove(q); fx.remove(q); noVoz.remove(q); niveles.remove(q); for (k in pasos.keys.toList()) if (q in k.split(">")) pasos.remove(k)
        replan()
    }

    /**
     * 9.0 beta 4 · «Que lo monte Nova»: con estas canciones, un remix entero como los que hace ella sola (el estribillo que vuelve, las canciones que se
     * contestan…), pero en piezas, para retocarlo. Otra vez, otro distinto. Lo que habías puesto se recupera con «Deshacer».
     */
    fun monta() {
        if (busy || montando) return
        val l = Piezas.canciones(ids).mapNotNull { songs[it]?.copy() }; if (l.isEmpty()) return
        montando = true; stopPv(); Toque.tick()
        val suyos = opts()
        val th = Thread({
            val p = try { Remix.monta(l) { op -> op.novaFx = suyos.novaFx; op.novaSynth = suyos.novaSynth; op.master = suyos.master; op.masterLufs = suyos.masterLufs; op.fxTotal = suyos.fxTotal } }
                catch (e: Throwable) { Nativo.note("cabina: monta: ${e.javaClass.simpleName}: ${e.message}"); null }
            main.post {
                montando = false
                if (p == null || busy) { if (p == null) Nativo.toast("No he podido montarlo con estas canciones"); return@post }
                ids.clear(); ids.addAll(Piezas.nombra(p.order.map { it.id })); limpia(); ponPlan(p); sel = ""
                Nativo.haptic(longArrayOf(0, 12)); replan()
            }
        }, "orbita-estudio-monta")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    /** «Nova lo ordena»: el orden de su mejor plan (los pasos de las parejas que siguen juntas se quedan). Con una canción que sale varias veces, no: eso ya es montarlo. */
    fun autoOrder() {
        val list = ids.mapNotNull { q -> songs[Piezas.de(q)]?.copy() }
        if (busy || list.size < 2 || canciones() < ids.size) return
        val op = NovaRemix.Opts(); op.perSong = Remix.perSong(); op.style = Remix.styleIdx(); op.perso = Remix.persoIdx()
        val order = NovaRemix.plan(list, op).order.map { it.id }; Toque.tick()
        if (order == ids.toList()) { Nativo.toast("Ya van en el orden que mejor casa"); return }
        ids.clear(); ids.addAll(order); sel = ""; replan()
    }

    /** El paso i: t = -1 vuelve a «Auto» (lo decide Nova); x = 0, los compases de ahora. */
    fun setTrans(i: Int, t: Int, x: Int = 0) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        val k = key(i)
        val o = pasos[k]
        if (t < 0) { if (o != null && o.v >= 0) pasos[k] = Paso(-1, 0, null, o.v) else pasos.remove(k); replan(); return }
        if (t == NovaRemix.MASHUP && !Voces.usable()) { Nativo.toast(if (Voces.ready()) "Enciende «Voces por separado», más abajo, para hacer un mashup" else "Para el mashup hace falta el separador de voces: descárgalo más abajo, en «Voces y pistas»", 4200); return }
        val xx = if (deGolpe(t)) 1 else if (x > 0) x else pl.xBars[i].takeIf { pl.trans[i] == t || over(t) == over(pl.trans[i]) && !deGolpe(pl.trans[i]) } ?: if (over(t)) 8 else 2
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
    /** (7.0 beta 3) Una pieza sin su voz (solo su música), o con ella. */
    fun setNoVoz(id: String, on: Boolean) {
        if (on && !Voces.usable()) { Nativo.toast("Para quitarle la voz hace falta el separador de voces: está más abajo, en «Voces y pistas»", 3600); return }
        if (on) noVoz[id] = true else noVoz.remove(id)
        Toque.tick(); replan()
    }
    /** (8.0 fase 6) El volumen de una pista de una pieza (0 voz, 1 batería, 2 bajo, 3 lo demás): 1, 0,5 o 0. */
    fun setNivel(id: String, k: Int, v: Float) {
        if (k !in 0..3) return
        // (9.0 beta 4 · si iba sin su voz, al tocarla vuelve)
        if (k == 0 && v > 0 && noVoz.remove(id) != null) { niveles[id]?.let { a -> val b = a.clone(); b[0] = v; if (b.all { it >= .999f }) niveles.remove(id) else niveles[id] = b }; Toque.tick(); replan(); return }
        if (!Pistas.usable()) { Nativo.toast(if (Pistas.ready()) "Enciende «Las cuatro pistas», más abajo, para tocarlas" else "Para tocar sus pistas hace falta el separador de pistas: descárgalo más abajo, en «Voces y pistas»", 4200); return }
        val a = niveles[id]?.clone() ?: floatArrayOf(1f, 1f, 1f, 1f)
        a[k] = v.coerceIn(0f, 1f)
        if (a.all { it >= 0.999f }) niveles.remove(id) else niveles[id] = a
        Toque.tick(); replan()
    }
    /** (8.0 fase 6) La siguiente: entera, floja, fuera y otra vez entera. */
    fun nextNivel(id: String, k: Int) = setNivel(id, k, Piezas.sigue(nivelDe(id, k)))
    /** Lo que se oye de la pista [k] de una pieza (de 0 a 1). */
    fun nivelDe(id: String, k: Int): Float = Piezas.nivel(noVoz[id] == true, niveles[id], k)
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
    /** Los que no duran nada: el corte y (9.0 beta 4) el salto. */
    fun deGolpe(t: Int): Boolean = t == NovaRemix.CORTE || t == NovaRemix.SALTO

    /** El trozo de la canción i: desde el compás body, len compases. */
    fun setSegBars(i: Int, body: Int, len: Int) {
        val s = plan?.order?.getOrNull(i) ?: return
        if (s.barT.size < 2) return
        val b = body.coerceIn(0, s.barT.size - 2); val e = (b + len).coerceIn(b + 1, s.barT.size - 1)
        seg[ids.getOrNull(i) ?: return] = doubleArrayOf(s.barT[b], s.barT[e])
        replan()
    }
    fun resetSeg(id: String) { seg.remove(id); Toque.tick(); replan() }
    /** (8.0 fase 3) El trozo de la canción i pasa a ser su parte j (la que ha encontrado Nova al escucharla). */
    fun setPart(i: Int, j: Int) {
        val s = plan?.order?.getOrNull(i) ?: return
        val sb = s.secBars(); if (j !in sb.indices) return
        val to = if (j + 1 < sb.size) sb[j + 1] else s.bars()
        Toque.tick(); setSegBars(i, sb[j], max(MINIMO, to - sb[j]))
    }
    /** (8.0 fase 3) Los nombres de las partes de s: «Intro», «Estrofa 1», «Estribillo 2»… (con número si hay más de una). */
    fun partNames(s: NovaRemix.Song): List<String> {
        val k = s.secK.map { it.toInt().coerceIn(0, NovaRemix.Frases.NOMBRE.size - 1) }
        val tot = k.groupingBy { it }.eachCount(); val seen = HashMap<Int, Int>()
        return k.map { kk -> val n = (seen[kk] ?: 0) + 1; seen[kk] = n; NovaRemix.Frases.NOMBRE[kk] + if ((tot[kk] ?: 0) > 1) " $n" else "" }
    }

    /** 9.0 beta 4 · Lo que se dice de un trozo en la lista: «Estribillo 2, 16 compases, sin voz, 2 efectos» ([corto]: sin los compases). */
    fun dice(i: Int, corto: Boolean = false): String {
        val s = plan?.order?.getOrNull(i) ?: return ""; val q = ids.getOrNull(i) ?: return ""
        val suena = if (noVoz[q] == true || niveles.containsKey(q)) FloatArray(4) { nivelDe(q, it) } else null
        return Piezas.dice(Piezas.parte(partNames(s), s.secBars(), s.bars(), s.body, s.body + s.len), s.len, suena, fxOf("s:$q").count { it.on }, corto)
    }

    // ---------------------------------------------------------------- 8.0 · los efectos
    /** Los efectos tuyos de una pieza («s:<pieza>») o del total («total»). */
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
        if (t.familia == "voz" && where != "total") s.en = "voz"   // (9.0 beta 4 · los de la voz, en su voz; si no se puede separar, en toda la canción)
        val base = if (where == "total" && fxTotal == null) novaTotal() else fxOf(where)
        fxAdd = ""
        putFx(where, base + s); Toque.tick()
    }
    /** 9.0 beta 4 · Una combinación ya montada, de un toque: sus efectos, detrás de los que ya tenga. */
    fun fxComboTo(where: String, id: String) {
        val l = NovaFx.combo(id)?.monta() ?: return
        if (where == "total") for (s in l) s.en = ""   // (el total es la mezcla: ahí no hay voz aparte)
        val base = if (where == "total" && fxTotal == null) novaTotal() else fxOf(where)
        fxAdd = ""; putFx(where, base + l); Toque.tick()
    }
    /** 9.0 beta 4 · En qué suena un efecto: en toda la canción (""), solo en su voz ("voz") o solo en su música ("base"). */
    fun fxEn(where: String, k: Int, en: String) { val l = fxOf(where).map { it.copia() }; if (k !in l.indices || where == "total") return; l[k].en = if (en == "voz" || en == "base") en else ""; putFx(where, l); Toque.tick() }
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
    fun ponNovaFx(on: Boolean) { if (on && !novaFx) fxv = NovaRemix.FXV; novaFx = on; Toque.tick(); replan() }   // (al volver a ponerlos, ya con los nuevos)
    fun ponNovaSynth(on: Boolean) { novaSynth = on; Toque.tick(); replan() }
    // (8.0 fase 7) el mastering no cambia el plan: solo cómo sale al final
    fun ponMaster(on: Boolean) { master = on; Toque.tick(); plan?.let { it.master = on }; apunta() }
    fun ponMasterLufs(v: Double) { masterLufs = if (v > -11) -9.0 else -14.0; Toque.tick(); plan?.let { it.masterLufs = masterLufs }; apunta() }
    private fun apunta() { atras.mira(Json.str(datos())); puede = atras.hay() }
    /** 9.0 beta 4 · El estilo, el género, su banda y lo que suena de cada canción, cambiados aquí: con otro, Nova vuelve a elegir cómo entra. */
    private fun conOtro(pon: () -> Unit) { pon(); entrada = -1; Toque.tick(); replan() }
    fun ponEstilo(d: String) = conOtro { Remix.pickStyle(d); Remix.pickPerso("") }   // (un estilo, o un género)
    fun ponPerso(d: String) = conOtro { Remix.pickPerso(d) }
    fun ponBanda(on: Boolean) = conOtro { Remix.pickBanda(on) }
    fun ponDur(d: String) = conOtro { Remix.pickDurCab(d) }
    /** Los del total, otra vez los de Nova. */
    fun fxTotalNova() { fxTotal = null; fxAuto = ""; Toque.tick(); replan() }

    // ---------------------------------------------------------------- 8.0 fase 2 · mover un mando con el tiempo
    /** Lo que miden las curvas, en compases: en una canción, su trozo; en el total, todo el remix. */
    fun fxRange(where: String): Float {
        val pl = plan ?: return 16f
        if (where == "total") return max(4.0, total / (240.0 / pl.T)).toFloat()
        val s = pl.order.getOrNull(ids.indexOf(where.removePrefix("s:"))) ?: return 16f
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
        Remix.picked.clear(); Remix.picked.addAll(Piezas.canciones(ids))
        Ventanas.gone("cabina"); Ventanas.open("remix")
        Remix.start(0L, cab = true)
    }

    // ---------------------------------------------------------------- los proyectos
    fun projects(): List<Map<String, Any?>> = (Json.list(Prefs.get("cabProjects")) ?: emptyList()).mapNotNull { Json.obj(it) }

    private fun defaultName(): String {
        val t = Piezas.canciones(ids).mapNotNull { Lib.byId(it)?.title?.trim() }
        val s = t.take(2).joinToString(" × ") + if (t.size > 2) " y ${t.size - 2} más" else ""
        return if (s.length > 48) s.take(47).trimEnd() + "…" else s
    }

    fun save(auto: Boolean = false) {
        if (ids.size < MIN) return
        val id = projId.ifEmpty { "p" + java.lang.Long.toString(System.currentTimeMillis(), 36) }
        val nm = name.ifEmpty { defaultName() }
        val m = linkedMapOf<String, Any?>("id" to id, "name" to nm, "at" to System.currentTimeMillis()); m.putAll(datos())
        plan?.let { m["entrada"] = it.entrada }   // (9.0 beta 4 · la que suena: otro día entra igual, aunque la hayan llevado otros remixes)
        val list = projects().filter { Json.s(it["id"]) != id }.toMutableList()
        list.add(0, m)
        Prefs.set("cabProjects", list.take(20))
        projId = id; name = nm; projVer++
        if (!auto) { Toque.tick(); Nativo.toast("Proyecto guardado: lo tienes en Remix, en «Montarlo yo en el Estudio»") }
    }

    fun load(pid: String) {
        val m = projects().firstOrNull { Json.s(it["id"]) == pid } ?: return
        (m["names"] as? Boolean)?.let { Remix.pickNames(it) }
        val list = Json.list(m["ids"])?.map { Json.s(it) } ?: return
        open(list, keep = true, project = m)
    }

    fun delete(pid: String) {
        Prefs.set("cabProjects", projects().filter { Json.s(it["id"]) != pid })
        if (projId == pid) projId = ""
        projVer++
    }

    // ---------------------------------------------------------------- escuchar un paso
    /**
     * Prepara un sonido aparte (a un WAV) y lo pone en cuanto está; lo que sonara, se para. [que]: lo que es, para decirlo si falla. [marca]: apunta
     * cuál es, para que se vea en su botón. [hace] devuelve lo que dura (s) y deja de hacerlo si ya no hace falta.
     */
    private fun escucha(que: String, separa: Boolean = false, marca: () -> Unit, hace: (android.app.Activity, File, () -> Boolean) -> Double) {
        val act = Nativo.act ?: return
        stopPv(); val my = ++pvGen
        marca(); pvState = "haciendo"; pvDur = 0.0; pvSep = separa
        if (Player.oyendo()) Player.fadePause()
        Toque.tick()
        val th = Thread({
            try {
                val f = File(act.cacheDir, "estudio-${my % 4}.wav"); val dur = hace(act, f) { my != pvGen }
                main.post {
                    if (my != pvGen) return@post
                    val m = MediaPlayer()
                    try {
                        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        m.setDataSource(f.absolutePath); m.prepare(); m.setOnCompletionListener { if (my == pvGen) stopPv() }; m.start()
                        mp = m; pvDur = dur; pvState = "sonando"
                    } catch (e: Throwable) { try { m.release() } catch (ignored: Throwable) { }; stopPv(); Nativo.toast("No he podido poner $que") }
                }
            } catch (e: InterruptedException) {
            } catch (e: Throwable) {
                Nativo.note("estudio: $que: ${e.javaClass.simpleName}: ${e.message}")
                main.post { if (my == pvGen) { stopPv(); Nativo.toast("No he podido preparar $que") } }
            }
        }, "orbita-estudio-escucha")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }
    /** Un plan, a su WAV: con las voces o las pistas separadas, si le hacen falta (tarda unos segundos más). */
    private fun hazlo(act: android.app.Activity, pv: NovaRemix.Plan, f: File, sobra: () -> Boolean): Double {
        val need = NovaRemix.sepNeed(pv)
        val sp4 = if (need and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0) Pistas.separator() else null
        val spv = if (sp4 == null && need and NovaRemix.P_VOZ != 0) Voces.separator() else null
        val sp: NovaRemix.Separator? = sp4 ?: spv
        if (sp != null) main.post { if (!sobra()) pvSep = true }
        val r = NovaRemix.Renderer(pv, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, NovaRemix.Voices()).sep(sp)
        return try { wav(r, f, sobra) } finally { if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv) }
    }

    /** Pone solo el paso i (unos 30 s: el final de la que se va y el principio de la que entra). */
    fun listenPaso(i: Int) {
        val pl = plan ?: return
        if (i !in pl.trans.indices) return
        escucha("el paso", marca = { pvIdx = i }) { act, f, sobra -> hazlo(act, NovaRemix.preview(pl, i), f, sobra) }
    }

    /** 9.0 beta 4 · Los compases que se oyen, como mucho, al escuchar un trozo suelto. */
    const val OYE = 16
    /** 9.0 beta 4 · Pone solo el trozo i, tal como suena en el remix: a su ritmo, en su tono, con sus efectos y sus pistas. Otra vez: lo para. */
    fun listenTrozo(i: Int) {
        val pl = plan ?: return; val q = ids.getOrNull(i) ?: return
        if (i !in pl.order.indices) return
        if (trozoPv == q) { stopPv(); return }
        escucha("el trozo", marca = { trozoPv = q }) { act, f, sobra -> hazlo(act, NovaRemix.trozo(pl, i, OYE), f, sobra) }
    }

    /** 8.0 fase 4 · Pone unos segundos de un sonido de Nova (en el tono de la primera canción y al ritmo del remix). Otra vez: lo para. */
    fun listenSon(t: String) {
        if (t !in NovaSynth.TIPOS) return
        if (sonPv == t) { stopPv(); return }
        val key = plan?.order?.firstOrNull()?.keyOut ?: -1
        val bpm = plan?.T?.takeIf { it in 70.0..180.0 } ?: 120.0
        // (8.0 fase 5 · el ritmo de su caja de ritmos en este remix; 8.2 beta 2: las capas de su banda, en su género)
        val pat = if (NovaBanda.esCapa(t)) NovaRemix.PNAME.getOrNull(plan?.perso ?: -1) ?: "melodic" else plan?.let { NovaRemix.patron(it) } ?: "fiesta"
        escucha("el sonido", marca = { sonPv = t }) { _, f, _ -> wavDe(NovaSynth.demo(t, if (key >= 0) key else 21, bpm, pat), f) }
    }

    /**
     * 8.0 fase 6 · Pone 8 compases de una pista de la canción i del plan (0 voz, 1 batería, 2 bajo, 3 lo demás), sola.
     * Separarla tarda unos segundos. Otra vez: la para.
     */
    fun listenPista(i: Int, k: Int) {
        val pl = plan ?: return
        if (i !in pl.order.indices || k !in 0..3) return
        val tag = (ids.getOrNull(i) ?: return) + "|" + k
        if (pistaPv == tag) { stopPv(); return }
        if (!Pistas.usable()) { Nativo.toast("Para escuchar sus pistas hace falta el separador de pistas: está más abajo, en «Voces y pistas»", 3600); return }
        escucha("la pista", separa = true, marca = { pistaPv = tag }) { act, f, sobra ->
            val pv = NovaRemix.solo(pl, i, k); val sp = Pistas.separator() ?: throw IllegalStateException("no se abre el separador")
            val r = try { NovaRemix.Renderer(pv, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, NovaRemix.Voices()).sep(sp) } catch (e: Throwable) { try { sp.close() } catch (ignored: Throwable) { }; throw e }
            try { wav(r, f, sobra) } finally { Pistas.done(r, sp) }
        }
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
        pvState = ""; pvIdx = -1; sonPv = ""; pistaPv = ""; trozoPv = ""
    }
    /** 9.0 beta 4 · En qué segundo del remix empieza lo que se está escuchando (−1: no es un sitio del remix, o no se escucha nada). */
    fun pvEn(): Double {
        val pl = plan ?: return -1.0; val paso = pvIdx; val q = if (trozoPv.isNotEmpty()) trozoPv else pistaPv.substringBeforeLast('|')
        val i = if (paso >= 0) paso + 1 else if (q.isEmpty()) return -1.0 else ids.indexOf(q); val t = linea.firstOrNull { it.p == i }?.t0 ?: return -1.0
        return if (paso in pl.trans.indices) max(0.0, t - NovaRemix.antes(pl, paso) * 240 / pl.T) else t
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
        NovaRemix.CORTE -> "Corte"; NovaRemix.PERSONAL -> "Personalizado"; NovaRemix.MASHUP -> "Mashup"; NovaRemix.SALTO -> "Salto"; else -> "Auto"
    }
    fun pasoDesc(t: Int): String = when (t) {
        NovaRemix.BLEND -> "Las dos suenan a la vez: la nueva entra sin graves, a mitad del paso los graves cambian de una a otra y la de antes se va."
        NovaRemix.FILTRO -> "La que se va se apaga por arriba (cada vez más sorda) mientras la nueva entra por los agudos; sus graves llegan al final."
        NovaRemix.ROLL -> "Un trozo de la que se va se repite cada vez más rápido, con una subida, y la nueva entra de golpe."
        NovaRemix.ECO -> "La que se va se queda en un eco que se aleja y la nueva entra limpia. Sirve aunque los ritmos no se parezcan."
        NovaRemix.CORTE -> "Frenazo de disco en el último golpe y la nueva entra de golpe."
        NovaRemix.SALTO -> "Se corta justo en el compás y sigue la otra, sin perder el ritmo: así vuelve un estribillo o se contestan dos canciones."
        NovaRemix.MASHUP -> "La voz de la nueva suena sobre la música de la que se va (que se queda sin su voz) y, al final, entra de golpe la música de la nueva."
        else -> "Tú mueves las curvas: el volumen, los graves y el filtro de cada una, a lo largo del paso" + if (Voces.usable()) " (y su voz)." else "."
    }
    fun bars(t: Int, x: Int): String = if (deGolpe(t)) "de golpe" else if (x == 1) "1\u00A0compás" else "$x\u00A0compases"
    fun markWord(m: Int): String = when (m) { 0 -> "casan"; 1 -> "con ajuste"; else -> "chocan" }
    /** Si casan (0), a medias (1) o no (2). (9.0 beta 4 · una canción, siempre consigo misma.) */
    fun marca(a: NovaRemix.Song, b: NovaRemix.Song): Int = if (a.id == b.id) 0 else NovaRemix.match(a, b)
    fun bpmOf(s: NovaRemix.Song): Int = (songs[s.id]?.bpm ?: (s.bpm / s.m)).roundToInt()
    fun keyText(s: NovaRemix.Song): String = NovaRemix.keyCode(s.key) + if (s.shift != 0) " → " + NovaRemix.keyCode(s.keyOut) + (if (s.shift > 0) " (+½)" else " (−½)") else ""
    /** Por qué casan (o no) a y b, para la Cabina. */
    fun why(a: NovaRemix.Song, b: NovaRemix.Song): String {
        if (a.id == b.id) return "Es la misma canción: sigue a su ritmo y en su tono, desde otra parte."
        if (!a.fit || !b.fit) return "Van a ritmos muy distintos (${bpmOf(a)} y ${bpmOf(b)} BPM): solo se pueden unir con eco o con corte."
        val ka = NovaRemix.keyCode(a.keyOut); val kb = NovaRemix.keyCode(b.keyOut)
        if (a.keyOut < 0 || b.keyOut < 0) return "No sé el tono de alguna de las dos: escúchalo antes por si acaso."
        val sh = if (b.shift != 0) b else if (a.shift != 0) a else null
        return when (NovaRemix.match(a, b)) {
            0 -> if (ka == kb) "Casan: están en el mismo tono, $ka, y van al mismo ritmo." else "Casan: sus tonos, $ka y $kb, son vecinos, y van al mismo ritmo."
            1 -> if (sh != null) "Casan con un ajuste: «${sh.title}» ${if (sh.shift > 0) "sube" else "baja"} medio tono (de ${NovaRemix.keyCode(sh.key)} a ${NovaRemix.keyCode(sh.keyOut)}), sin cambiar su ritmo."
                 else "Casan a medias ($ka y $kb): con un paso corto o un filtro se nota menos."
            else -> "Chocan: sus tonos, $ka y $kb, están lejos. Prueba otro orden, o un paso corto (corte o eco)."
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
            "cabSegReset" -> ids.getOrNull(o.optInt("i"))?.let { resetSeg(it) }
            "cabOtraVez" -> otraVez(o.optInt("i"))
            "cabLleva" -> lleva(o.optInt("i"), o.optInt("j"))
            "cabDeshacer" -> deshaz()
            "cabMonta" -> monta()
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
            "cabSinVoz" -> ids.getOrNull(o.optInt("i"))?.let { setNoVoz(it, o.optBoolean("on", true)) }
            "cabNivel" -> ids.getOrNull(o.optInt("i"))?.let { setNivel(it, o.optInt("k"), o.optDouble("v", 1.0).toFloat()) }
            "cabPista" -> listenPista(o.optInt("i"), o.optInt("k"))
            "cabCurveKind" -> curveKind = o.optInt("k")
            "cabFxAdd" -> fxAddTo(o.optString("where"), o.optString("t"))
            "cabFxSet" -> fxSet(o.optString("where"), o.optInt("k"), o.optString("p"), o.optDouble("v", 0.0).toFloat())
            "cabFxCombo" -> fxComboTo(o.optString("where"), o.optString("id"))
            "cabFxEn" -> fxEn(o.optString("where"), o.optInt("k"), o.optString("en"))
            "cabFxDel" -> fxDel(o.optString("where"), o.optInt("k"))
            "cabFxOn" -> fxOn(o.optString("where"), o.optInt("k"), o.optBoolean("on", true))
            "cabNovaFx" -> ponNovaFx(o.optBoolean("on", true))
            "cabSynth" -> ponNovaSynth(o.optBoolean("on", true))
            "cabMaster" -> { if (o.has("on")) ponMaster(o.optBoolean("on", true)); if (o.has("lufs")) ponMasterLufs(o.optDouble("lufs", -14.0)) }
            "cabSon" -> listenSon(o.optString("t"))
            "cabPerso" -> ponPerso(o.optString("perso"))
            "cabBanda" -> ponBanda(o.optBoolean("on", true))
            "cabTrozo" -> listenTrozo(o.optInt("i"))
            "cabAbre" -> abierto[o.optString("que")] = o.optBoolean("on", true)
            "cabAtras" -> vuelve()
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
            .put("ids", JSONArray(ids.toList())).put("dice", JSONArray(ids.indices.map { dice(it) })).put("canciones", canciones()).put("linea", linea.size).put("puede", puede).put("montando", montando).put("semilla", seed).put("sel", sel).put("proj", projId).put("name", name).put("total", total)
            .put("projects", JSONArray(projects().map { JSONObject().put("id", Json.s(it["id"])).put("name", Json.s(it["name"])).put("n", Json.list(it["ids"])?.size ?: 0) }))
            .put("pv", JSONObject().put("state", pvState).put("i", pvIdx).put("dur", pvDur).put("pos", pvPos()).put("trozo", trozoPv))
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
            o.put("marks", JSONArray((0 until pl.order.size - 1).map { marca(pl.order[it], pl.order[it + 1]) }))
            o.put("trozos", JSONArray(pl.order.map { s -> JSONArray().put(s.body).put(s.len).put(s.bars()) }))
            o.put("curvas", JSONArray((0 until pl.trans.size).map { i -> JSONArray(curvesOf(i).map { it.toDouble() }) }))
            o.put("fxN", JSONArray(pl.order.indices.map { pl.fxDe(it).size })).put("fxTotalN", pl.fxTotal.size)
            o.put("partes", JSONArray(pl.order.map { s -> val sb = s.secBars(); JSONArray(sb.indices.map { j -> JSONArray().put(NovaRemix.Frases.KIND[s.secK[j].toInt()]).put(sb[j]) }) }))
        }
        return o
    }
}

/** El dibujo del Estudio (en el menú de cada canción y en la hoja del remix). */
internal const val I_CABINA = "M4 7h16v10H4zM8 12a1.6 1.6 0 1 0 0.01 0M16 12a1.6 1.6 0 1 0 0.01 0M12 9v6"
