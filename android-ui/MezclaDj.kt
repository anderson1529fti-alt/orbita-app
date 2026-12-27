package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 9.0 · La Mezcla de DJ. Nova propone hasta cinco canciones tuyas que casan ([Sesion]) y dice cómo se une cada una; se cambia la
 * que no te guste, se piden otras o las eliges tú. Al mezclarlas ([Remix.startMezcla]) la sesión suena en cuanto puede
 * ([Previa]) y es lo que suena en Órbita: la barra, el disco, el aviso del móvil y los auriculares son suyos. Cuando está
 * entera se guarda en tu música y sigue sonando ella, ya masterizada, desde donde iba.
 */
internal object MezclaDj {
    private val main = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "orbita-sesion").apply { priority = 3 } }
    private val azar = Random(System.nanoTime())

    /** Las canciones de la propuesta (o de la sesión que se está haciendo, o de la que suena), en su orden. */
    var ses by mutableStateOf<List<String>>(emptyList()); private set
    /** Una más con cada propuesta entera: los platos vuelven a crecer y las filas a entrar. */
    var tanda by mutableIntStateOf(0); private set
    /** El último puesto que se ha cambiado, y cuántos van. */
    var turno = -1; private set
    var cambios by mutableIntStateOf(0); private set
    /** Menos de dos canciones con las que se pueda hacer. */
    var pocas by mutableStateOf(false); private set
    /** Las has elegido tú. */
    var mia by mutableStateOf(false); private set

    private var lista: List<String>? = null            // la propuesta siguiente, ya pensada
    @Volatile private var todas: List<Sesion.Cancion> = emptyList()
    private val vistas = LinkedHashSet<String>()       // las que ya te ha propuesto
    private val vistasEn = HashMap<Int, Set<String>>() // y las que ya han pasado por cada puesto
    private var ocupada = false
    /** Se ha ordenado sin haber escuchado alguna todavía: al escucharla, se vuelve a mirar el orden. */
    private var aCiegas = false

    /** Qué enseña la hoja: «propone» · «hace» (se está mezclando) · «suena» (la que se acaba de guardar) · «elige». */
    val fase: String get() = if (elige) "elige" else if (Remix.busy && Remix.mezcla) "hace" else if (hecha.isNotEmpty() && Bar.track?.id == hecha) "suena" else "propone"

    // ---------------------------------------------------------------- lo que sabe Nova de tus canciones
    /** Con las que se puede hacer (en el hilo de la pantalla): las tuyas de más de un minuto, si hay bastantes. */
    private fun tuyas(): List<Track> {
        val l = Cerebro.pool().filter { Remix.usable(it) }; val a = l.filter { !it.demo }.let { if (it.size >= 3) it else l }
        return a.filter { it.duration <= 0 || it.duration >= 75 }.let { if (it.size >= 5) it else a }
    }
    private fun cancion(t: Track, gusto: Double = .5): Sesion.Cancion {
        val a = Analizador.get(t)
        return Sesion.Cancion(t.id, t.title, t.artist, t.duration, a?.bpm ?: 0.0, a?.conf ?: 0.0, Mezcla.anaKey(a), a?.energy ?: .5, gusto, Cerebro.trackGenres(t), a != null, a)
    }
    fun cancion(id: String): Sesion.Cancion? = Lib.byId(id)?.let { cancion(it) }
    /** De 0 a 1, cuánto te gusta: por su estilo, lo que la escuchas y si la tienes en favoritas; menos si la sueles saltar o acaba de sonar. */
    private fun gusta(t: Track, g: Cerebro.Gusto, ahora: Long): Double {
        val n = Biblio.plays(t); var v = .45 * g.of(t) + .35 * min(1.0, ln(1.0 + n) / ln(30.0)) + (if (Biblio.liked(t)) .2 else 0.0)
        if (n + t.skips >= 3) v -= .4 * t.skips / (n + t.skips)
        if (Memoria.skipProne(t)) v -= .3
        v += .2 * Cerebro.tira(t)
        if (ahora - t.lastPlayed < 2 * 3600_000.0) v -= .15
        return v.coerceIn(0.0, 1.0)
    }
    private fun arma(l: List<Track>): List<Sesion.Cancion> { val g = Cerebro.gusto(l); val ahora = System.currentTimeMillis(); return l.map { cancion(it, gusta(it, g, ahora)) } }
    private fun aparte(que: String, f: () -> Unit) = hilo.execute { try { f() } catch (t: Throwable) { Nativo.note("$que: ${t.javaClass.simpleName}: ${t.message}"); main.post { ocupada = false } } }

    // ---------------------------------------------------------------- la propuesta
    /** Piensa la propuesta siguiente mientras miras otra cosa: así «Otras» es al momento. */
    private fun piensa(luego: (() -> Unit)? = null) {
        val l = tuyas(); val ya = HashSet(vistas); val ahora = ses.toSet(); val pi = Pistas.canUi()
        aparte("sesión") {
            val c = arma(l); var s = Sesion.propone(c, azar, ya, pi); var vuelta = false
            // (ya han salido casi todas: otra vez desde el principio, sin repetir las que se están viendo)
            if (s.count { it.id in ya } * 2 > s.size) { vuelta = true; s = Sesion.propone(c, azar, ahora, pi) }
            main.post { todas = c; if (vuelta) vistas.clear(); lista = s.map { it.id }; pocas = s.isEmpty(); luego?.invoke() }
        }
    }
    private fun pon(l: List<String>, tuya: Boolean = false) {
        lista = null; mia = tuya; vistas.addAll(l); vistasEn.clear(); turno = -1; ses = l; tanda++
        val sin = l.mapNotNull { Lib.byId(it) }.filter { Analizador.get(it) == null }; aCiegas = sin.isNotEmpty(); Remix.mide(sin)
    }
    /** «Otras»: una sesión distinta. */
    fun otras() {
        if (ocupada) return
        hecha = ""; val l = lista
        if (l != null && l.isNotEmpty()) { pon(l); piensa() } else { ocupada = true; piensa { ocupada = false; lista?.let { if (it.isNotEmpty()) { pon(it); piensa() } } } }
    }
    /** Otra canción para ese puesto, que case con las de al lado. */
    fun cambia(k: Int) {
        val s = ses; if (ocupada || k !in s.indices) return
        val ya = (vistasEn[k] ?: emptySet()) + s[k]; val pi = Pistas.canUi(); val l0 = if (todas.isEmpty()) tuyas() else null; ocupada = true
        aparte("sesión, otra") {
            if (l0 != null) todas = arma(l0)
            val c = todas; val por = c.associateBy { it.id }; val l = s.mapNotNull { por[it] ?: cancion(it) }; var quedan = ya
            var n = if (l.size == s.size) Sesion.cambia(l, k, c, ya, pi) else null
            if (n == null && l.size == s.size && ya.size > 1) { quedan = setOf(s[k]); n = Sesion.cambia(l, k, c, quedan, pi) }   // (ya han pasado todas por ahí: otra vuelta)
            val otra = n?.id
            main.post {
                ocupada = false
                if (otra == null) Nativo.toast("No tienes otra canción que case ahí")
                else if (ses === s) { vistasEn[k] = quedan + otra; vistas.add(otra); turno = k; ses = s.toMutableList().also { it[k] = otra }; cambios++; Lib.byId(otra)?.let { if (Analizador.get(it) == null) { aCiegas = true; Remix.mide(listOf(it)) } } }
            }
        }
    }
    /** Ya ha escuchado las que le faltaban: si en otro orden casan mejor, las recoloca. */
    fun repasa() {
        if (!aCiegas || fase != "propone") return
        val l = ses.mapNotNull { cancion(it) }; if (l.size != ses.size || l.any { !it.medida }) return
        aCiegas = false; val o = Sesion.ordena(l, Pistas.canUi()).map { it.id }; if (o != ses) { vistasEn.clear(); turno = -1; ses = o; tanda++ }
    }
    /** Con Órbita abierta y sin nada que hacer: que la primera propuesta ya esté pensada. */
    fun prepara() { if (ses.isEmpty() && lista == null && !ocupada && !Remix.busy) piensa() }
    /** Se abre la hoja. */
    fun entra() {
        elige = false; if (fase != "propone") return
        val faltan = ses.isEmpty() || ses.any { Lib.byId(it) == null } || hecha.isNotEmpty()
        if (faltan) otras() else Remix.mide(ses.mapNotNull { Lib.byId(it) })
    }

    // ---------------------------------------------------------------- «Elegir yo»
    class Ficha(val id: String, val titulo: String, val artista: String, val busca: String)
    var elige by mutableStateOf(false); private set
    var busca by mutableStateOf("")
    val mias = mutableStateListOf<String>()
    /** Todas las que se pueden poner, primero las que más te gustan. */
    var fichas by mutableStateOf<List<Ficha>>(emptyList()); private set
    /** Las que casan con la última elegida (y cuál es). */
    var casan by mutableStateOf<Pair<String, List<String>>>("" to emptyList()); private set
    fun eligeTu() {
        mias.clear(); if (mia) mias.addAll(ses); busca = ""; casan = "" to emptyList(); elige = true
        val l = Biblio.visible().filter { Remix.usable(it) }; val g0 = todas
        aparte("elegir") {
            val gu = g0.associate { it.id to it.gusto }
            val f = l.sortedWith(compareByDescending<Track> { gu[it.id] ?: 0.0 }.thenBy { it.title }).map { Ficha(it.id, it.title, it.artist, Biblio.norm(it.title + " " + it.artist)) }
            main.post { fichas = f }
        }
        buscaCasan()
    }
    fun marca(id: String) {
        if (id in mias) mias.remove(id) else if (mias.size >= Sesion.MAX) { Nativo.toast("Hasta ${Sesion.MAX}: quita una para cambiarla"); return } else { mias.add(id); Lib.byId(id)?.let { Remix.mide(listOf(it)) } }
        Nativo.haptic(longArrayOf(0, 8)); buscaCasan()
    }
    /** (también al acabar de escuchar una) */
    fun buscaCasan() {
        val u = mias.lastOrNull(); if (u == null || mias.size >= Sesion.MAX) { casan = "" to emptyList(); return }
        val menos = mias.toSet(); val de = cancion(u) ?: return
        aparte("casan") { val r = Sesion.casan(de, todas, menos).map { it.id }; main.post { if (elige && mias.lastOrNull() == u) casan = u to r } }
    }
    fun listo() {
        val l = mias.mapNotNull { cancion(it) }; if (l.size < Sesion.MIN) return
        hecha = ""; pon(Sesion.ordena(l, Pistas.canUi()).map { it.id }, true); elige = false
    }
    /** «Atrás» eligiendo: a la propuesta. Devuelve si estaba eligiendo. */
    fun atras(): Boolean { if (!elige) return false; elige = false; return true }

    // ---------------------------------------------------------------- mezclarlas, y que suene
    /** La última que se ha guardado (su canción, en tu música). */
    var hecha by mutableStateOf(""); private set
    /** Qué canción de la sesión suena ahora. */
    var va by mutableIntStateOf(0); private set
    /** La has pedido y no has puesto otra cosa después: en cuanto se pueda, suena. */
    var quiere = false; private set
    private var resto: List<String> = emptyList(); private var fuente = "library"; private var avisada = false
    private var artDe = ""; private var art: String? = null

    fun mezcla(semilla: Long = 0L) {
        val ids = ses.filter { Lib.byId(it) != null }; if (ids.size < Sesion.MIN) return
        if (Remix.busy) { Nativo.toast("Estoy terminando otra cosa. En cuanto acabe, hacemos tu sesión.", 3600); return }
        // (al acabar la sesión sigue lo que sonaba)
        fuente = Player.source; resto = if (Player.mode == 0 && Player.playing) Player.queue.drop(Player.qi + 1).filter { it !in ids }.take(100) else emptyList()
        Remix.picked.clear(); Remix.picked.addAll(ids); Remix.modo = "mezcla"
        hecha = ""; va = 0; avisada = false; quiere = true
        Remix.startMezcla(semilla, true)
        if (!Remix.busy) { quiere = false; return }
        Ventanas.close("mezcladj"); Mascota.pasa(Suceso.MEZCLA, vale = 3000L); Nova.setBubble("Buscando dónde se une cada una…")
    }
    /** Ya sabe cómo une cada una (sin las que no se hayan podido leer). */
    fun planeada(p: NovaRemix.Plan) { val l = p.order.map { it.id }; if (l != ses && l.all { Lib.byId(it) != null }) ses = l }
    /** Las mismas canciones, unidas de otra manera. */
    fun repite(ids: List<String>) { ses = ids; mia = true; turno = -1; tanda++; mezcla(System.nanoTime() and 0x7FFFFFFFL) }
    /** Has puesto otra cosa: la sesión se termina de hacer, pero ya no la interrumpe. */
    fun otraCosa() { quiere = false }
    /** Escucharla ya, pararla o seguir. */
    fun alterna() { if (fase == "suena") Nativo.onUi("toggle", org.json.JSONObject()) else { quiere = true; Previa.alterna() } }

    /** Lo que pasa con lo que suena mientras se hace ([Previa]). */
    fun previa() {
        if (Previa.estado == "acabada" && quiere) { quiere = false; val r = resto; resto = emptyList(); if (r.isNotEmpty()) Player.playQueue(r, 0, fuente) else Player.vuelve(); return }
        if (!Previa.manda()) return
        barra(true)
        if (Previa.estado == "sonando" && !avisada) {
            avisada = true; quiere = true; val n = ses.size
            Nova.setBubble("Tu sesión: $n canciones, ${max(1, (Previa.duracion() / 60).roundToInt())} minutos. Empieza «${ahora()?.title ?: ""}».")
        }
    }
    /** La canción de la sesión que se oye. */
    fun ahora(): Track? = ses.getOrNull(va)?.let { Lib.byId(it) }
    /** Lo que dice la barra mientras suena: la canción que manda y por dónde va la sesión. */
    fun barra(todo: Boolean = false) {
        val seg = Previa.segundos(); val k = Remix.tramos?.let { Sesion.cual(it.manda, seg) } ?: 0
        Bar.pos = seg; Bar.dur = Previa.duracion(); Bar.live = false; Bar.playing = Previa.suena()
        if (k != va || todo) { if (k != va) Bar.dir = if (k > va) 1 else -1; va = k; val t = ahora() ?: return; Bar.track = Player.uiTrack(t, linea()); if (UiState.nowId != t.id) { UiState.nowId = t.id; Nativo.look(true); Nativo.bgSync() }; aviso() }
    }
    private fun linea() = "Tu sesión, ${va + 1} de ${ses.size}"
    /** Ahora mismo se oyen dos, uniéndose. */
    fun uniendo(): Boolean { val t = Remix.tramos ?: return false; return Previa.manda() && Sesion.entra(t.pasoA, t.pasoZ, Previa.segundos()) > 0 }
    /** Para que Nova baile con ella: el ritmo de la canción que suena y el segundo de uno de sus compases. */
    fun compas(): Pair<Double, Double>? { val s = Remix.planAhora?.order?.getOrNull(va) ?: return null; val m = Remix.tramos?.manda?.getOrNull(va) ?: return null; val b = if (s.tc > 0) s.tc else s.bpm; return if (b in 60.0..200.0) b to m else null }
    /** El aviso del móvil y la pantalla bloqueada. */
    private fun aviso() {
        val t = ahora() ?: return; if (!Previa.manda()) return
        if (artDe != t.id) {
            artDe = t.id; art = null; val f = Lib.coverFile(t)
            if (f != null) aparte("portada") { val x = "data:image/jpeg;base64," + Base64.encodeToString(f.readBytes(), Base64.NO_WRAP); main.post { if (artDe == t.id) { art = x; aviso() } } }
        }
        try { NovaCore.setExternal(t.title, linea(), "Órbita", art, Previa.suena(), Previa.segundos(), Previa.duracion()) } catch (e: Throwable) { Nativo.note("sesión, aviso: ${e.message}") }
    }
    /** «Siguiente» y «anterior», dentro de la sesión. */
    fun salta(d: Int) {
        val a = Sesion.salto((Remix.tramos ?: return).manda, Previa.segundos(), d)
        if (a >= 0) ve(a) else if (resto.isEmpty()) Nativo.toast("Es la última de tu sesión") else { val r = resto; Player.playQueue(r, 0, fuente) }
    }
    fun ve(seg: Double) { if (!Previa.ve(seg)) Nativo.toast("Esa parte aún la estoy mezclando") }
    /** A la canción [k] de la sesión (la que se está haciendo o la ya guardada). */
    fun aLa(k: Int) {
        val m = Remix.tramos?.manda ?: return; val s = if (k <= 0) 0.0 else m.getOrNull(k) ?: return
        if (fase == "suena") { Player.seek(s); if (!Player.playing) Player.resume() } else if (Previa.activa()) { ve(s); if (!Previa.suena()) { quiere = true; Previa.play() } } else if (Previa.puede()) { quiere = true; Previa.play(); if (k > 0) ve(s) }
    }

    /** Ya está guardada: la canción [id]. Si se estaba oyendo ([sonaba], por el segundo [en]), sigue ella desde ahí. */
    fun acaba(id: String, en: Double, sonaba: Boolean, mandaba: Boolean) {
        hecha = id; val cola = listOf(id) + resto; val empieza = !sonaba && !mandaba && quiere
        if (sonaba && mandaba) Player.playQueue(cola, at = max(0.0, en)) else if (mandaba) Player.deja(cola, max(0.0, en)) else if (empieza) Player.playQueue(cola)
        resto = emptyList(); quiere = false
        if (empieza) Lib.byId(ses.firstOrNull() ?: "")?.let { Nova.setBubble("Tu sesión está lista. Empieza «${it.title}».") }
        Nativo.toast("Tu sesión ya está guardada en tu música", 3600)
    }
    /** (para las pruebas) */
    fun info(): org.json.JSONObject = org.json.JSONObject().put("fase", fase).put("ses", org.json.JSONArray(ses)).put("tanda", tanda).put("cambios", cambios).put("turno", turno).put("pocas", pocas).put("mia", mia)
        .put("elige", elige).put("mias", org.json.JSONArray(mias.toList())).put("fichas", fichas.size).put("casan", casan.second.size).put("hecha", hecha).put("va", va).put("quiere", quiere).put("manda", Previa.manda()).put("uniendo", uniendo())
        .put("juntas", org.json.JSONArray(Sesion.juntas(ses.mapNotNull { cancion(it) }, Pistas.canUi()).map { it.como.name })).put("tramos", org.json.JSONArray(Remix.tramos?.manda?.toList() ?: emptyList<Double>()))
    /** Se ha parado (o no ha salido): lo que sonaba, si sonaba ella, vuelve a la barra. */
    fun suelta(mandaba: Boolean, error: String) {
        quiere = false; resto = emptyList(); if (mandaba) Player.vuelve()
        if (error.isNotEmpty()) { Nova.setBubble("No me ha salido la sesión. Prueba con otras canciones."); Nativo.toast(error, 4200) }
    }
}

// ================================================================ la hoja
@Composable
internal fun MezclaDjHoja(sk: Skin) {
    remember { MezclaDj.entra(); 0 }
    val lv = remember { Mov.nivel() }; val m = MezclaDj
    LaunchedEffect(Remix.medidas) { m.repasa(); if (m.elige) m.buscaCasan() }
    Hoja("mezcladj", sk, "Mezcla de DJ", { Pie(sk, lv) }, null) {
        AnimatedContent(m.elige, transitionSpec = {
            val d = if (targetState) 1 else -1; val t = Mov.ms(lv, 340)
            if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(t)) + slideInHorizontally(tween(t, easing = CURVA)) { it / 5 * d } togetherWith fadeOut(tween(t / 2)) + slideOutHorizontally(tween(t, easing = CURVA)) { -it / 5 * d }) using SizeTransform(false) { _, _ -> tween(t, easing = CURVA) }
        }, label = "elige") { e -> if (e) Eligiendo(sk, lv) else LaSesion(sk, lv) }
    }
}

/** El color de una canción en los platos y en las uniones. */
@Composable
private fun colorDe(sk: Skin, t: Track?): Color { val (h, _) = coloresDe(t); return animateColorAsState(if (sk.pal.light) hsl(h, .75f, .47f) else hsl(h, .95f, .65f), tween(400), label = "color").value }

@Composable
private fun LaSesion(sk: Skin, lv: Int) {
    val p = sk.pal; val m = MezclaDj; val ids = m.ses; val fase = m.fase; val n = ids.size
    val ts = remember(ids) { ids.map { Lib.byId(it) } }; val cols = ts.mapIndexed { i, t -> key(i) { colorDe(sk, t) } }
    // cómo se une cada una: lo que Nova prevé y, en cuanto está planeada, lo que va a hacer
    val plan = if (fase == "propone") null else Remix.planAhora; val medidas = Remix.medidas
    val une = remember(ids, medidas, plan) { if (plan != null && plan.order.size == n) Sesion.juntas(plan) else ids.mapNotNull { m.cancion(it) }.let { if (it.size == n) Sesion.juntas(it, Pistas.canUi()) else emptyList() } }
    @Suppress("UNUSED_VARIABLE") val v = Previa.ver; val suya = Previa.manda()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Titular(if (fase == "suena" || fase == "hace" && suya) "Tu sesión" else "Mezcla de DJ", sk, Modifier.weight(1f))
            if (fase == "propone" && n > 0) Pastilla(sk, "Otras", "Que ${Nova.name()} proponga otras", Dib.OTRAS, "dj-otras") { m.otras() }
            if (fase == "suena") Pastilla(sk, "Detalles", "Ver cómo se ha hecho y guardarla fuera", Dib.AJUSTES, "dj-detalles") { Ventanas.open("remix") }
        }
        val dice = when {
            m.pocas -> "Necesito al menos dos canciones tuyas para unirlas."
            fase == "hace" -> haciendo(ts, suya)
            fase == "suena" -> "$n canciones, ${max(1, (Bar.dur / 60).roundToInt())} minutos. Guardada en tu música."
            n == 0 -> "Buscando canciones que casen…"
            m.mia -> "Las has elegido tú. Toca una para cambiarla."
            else -> "${Nova.name()} propone $n. Toca una para cambiarla."
        }
        Dice(sk, dice, lv)
        if (Remix.err.isNotEmpty() && Remix.mezcla && fase == "propone") T(Remix.err, 14f * sk.tk, p.bad, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold)
        if (m.pocas) { Spacer(Modifier.height(18.dp)); return@Column }
        Platos(sk, lv, ids, cols, fase)
        val va = vaPor(fase)
        for (k in 0 until n) key(k) {
            Fila(sk, lv, ts[k], k, fase, va == k)
            if (k < n - 1) Une(sk, lv, une.getOrNull(k), k, cols[k], cols[k + 1], fase != "propone" && entrando(fase) == k + 1)
        }
        if (n == 0) Spacer(Modifier.height((50 * 5 + 25 * 4).dp))
    }
}

/** Qué está haciendo Nova mientras la mezcla. */
private fun haciendo(ts: List<Track?>, suena: Boolean): String {
    val g = Remix.prog; val tr = Remix.tramos
    if (suena) return if (g < .85f) "Ya suena, y sigo mezclando lo que falta." else "Ya suena, y le doy el último repaso."
    if (g >= .97f) return "Guardándola en tu música…"
    if (g >= .85f) return "Dándole el último repaso…"
    if (tr != null && tr.n == ts.size && Remix.rprog > 0f) { val s = Remix.rprog * tr.total; val k = tr.pasoZ.indices.firstOrNull { it > 0 && s < tr.pasoZ[it] } ?: return "Terminando con «${ts.last()?.title ?: ""}»"; return "Uniendo «${ts[k - 1]?.title ?: ""}» con «${ts[k]?.title ?: ""}»" }
    return Remix.step.substringBefore(" · ").ifEmpty { "Preparando los platos…" }
}
/** El segundo de la sesión por el que va (−1 si aún no suena). */
private fun segundo(fase: String): Double = if (fase == "suena" || Previa.manda()) Bar.pos else -1.0
@Composable
private fun vaPor(fase: String): Int { val x by remember(fase) { derivedStateOf { val s = segundo(fase); val t = Remix.tramos; if (s < 0 || t == null || fase == "propone") -1 else Sesion.cual(t.manda, s) } }; return x }
@Composable
private fun entrando(fase: String): Int { val x by remember(fase) { derivedStateOf { val s = segundo(fase); val t = Remix.tramos; if (s < 0 || t == null) -1 else Sesion.entra(t.pasoA, t.pasoZ, s) } }; return x }

/** Una línea que cambia: la de antes sube y se va, la nueva llega. */
@Composable
private fun Dice(sk: Skin, texto: String, lv: Int) = AnimatedContent(texto, Modifier.fillMaxWidth().padding(top = 4.dp), transitionSpec = {
    if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
    else (fadeIn(tween(240, 60)) + slideInVertically(tween(300, easing = CURVA)) { it / 2 } togetherWith fadeOut(tween(120)) + slideOutVertically(tween(200)) { -it / 3 }) using SizeTransform(false)
}, label = "dice") { T(it, 15f * sk.tk, sk.pal.muted, lh = 1.35f) }

@Composable
private fun Pastilla(sk: Skin, texto: String, dice: String, dib: Dibujo, sitio: String, toca: () -> Unit) {
    val p = sk.pal; val gira = remember { Animatable(0f) }; var veces by remember { mutableIntStateOf(0) }
    LaunchedEffect(veces) { if (veces > 0 && Mov.nivel() > 0) { gira.snapTo(0f); gira.animateTo(360f, tween(600, easing = CURVA)); gira.snapTo(0f) } }
    Row(Modifier.spot(sitio).semantics { contentDescription = dice; role = Role.Button }.press(.94f, feel = true) { veces++; toca() }.height(42.dp).background(ink(.08f), CircleShape).padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dibuja(dib, 20f, p.fg, Modifier.graphicsLayer { rotationZ = gira.value }); T(texto, 14.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ================================================================ los dos platos
private fun sua(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
/** Lo fuerte que suena cada trocito de una canción (de .25 a 1), de su principio a su final; si aún no la ha escuchado, uno inventado que siempre es el mismo. */
private class OndaDj(id: String, a: Mezcla.Ana?) {
    private val s = (id.hashCode() and 1023) / 60f; val real = a?.eIn != null
    private val ei = a?.eIn; private val eo = a?.eOut; private val alto = a?.eLoud ?: -10.0
    /** ([k]: la raya; [u]: de 0 a 1, dónde cae) */
    fun de(k: Int, u: Float): Float {
        val q = abs(sin(k * 1.37f + s * 2.1f) * cos(k * .41f + s)); if (ei == null) return .3f + .7f * q
        val e = if (eo == null) ei[(u * (ei.size - 1)).roundToInt()] else if (u < .6f) ei[(u / .6f * (ei.size - 1)).roundToInt()] else eo[((u - .6f) / .4f * (eo.size - 1)).roundToInt()]
        return (1f + ((e - alto) / 14).toFloat()).coerceIn(.25f, 1f) * (.72f + .28f * q)
    }
}

/**
 * Las canciones de la sesión en los dos platos: una arriba y otra abajo, por turnos, cada una con su color y su forma, montándose
 * donde se unen. Mientras se mezclan están apagadas y se van encendiendo; cuando suena, una aguja dice por dónde va.
 */
@Composable
private fun Platos(sk: Skin, lv: Int, ids: List<String>, cols: List<Color>, fase: String) {
    val p = sk.pal; val m = MezclaDj; val n = ids.size; val medidas = Remix.medidas; val formas = remember(ids, medidas) { ids.map { OndaDj(it, Analizador.get(Lib.byId(it))) } }
    val movil = UiState.hostLleno + Bar.alto("inicio"); val alto = (movil * .11f).coerceIn(54f, 88f); val hueco = (movil * .018f).coerceIn(8f, 16f)
    // cuándo nació cada una (al proponer otras, todas; al cambiar una, solo ella)
    val nace = remember { LongArray(Sesion.MAX) }; val entera = remember { booleanArrayOf(true) }; val ahora = remember { mutableFloatStateOf(if (lv == 0) 99f else 0f) }; val cero = remember { longArrayOf(0L) }
    LaunchedEffect(m.tanda, m.cambios) {
        if (lv == 0) return@LaunchedEffect
        val t0 = withFrameMillis { it }; if (cero[0] == 0L) cero[0] = t0
        val una = m.turno; entera[0] = una < 0; if (una < 0) nace.fill(t0) else if (una < nace.size) nace[una] = t0
        while (true) { val t = withFrameMillis { it }; ahora.floatValue = (t - cero[0]) / 1000f; if (t - t0 > 1300) break }
    }
    // mientras las escucha (antes de unirlas), la que está oyendo late
    val pasa = fase == "hace" && Remix.rprog <= 0f && lv > 0; val late = remember { mutableFloatStateOf(0f) }
    if (pasa) LaunchedEffect(Unit) { sinParar { late.floatValue = (it / 1_000_000L % 1200L) / 1200f } }
    val luz = animateFloatAsState(if (fase == "hace") 0f else 1f, tween(500), label = "luz"); val barrido = animateFloatAsState(if (fase == "hace") Remix.rprog else 1f, tween(400, easing = LinearEasing), label = "mezclado")
    val aguja = animateFloatAsState(if (fase != "propone" && segundo(fase) >= 0) 1f else 0f, tween(300), label = "aguja"); val entra = if (fase == "propone") -1 else entrando(fase)
    val salta = animateFloatAsState(if (entra > 0) 1f else 0f, tween(260), label = "junta")
    Canvas(Modifier.fillMaxWidth().padding(top = hueco.dp, bottom = 4.dp).height(alto.dp).spot("dj-platos").semantics { contentDescription = "Las $n canciones de la sesión y dónde se une cada una" }) {
        if (n < 2) return@Canvas
        val d = density; val w = size.width / d; val h = size.height / d; val cr = Sesion.MONTA.toFloat(); val L = w / (n - (n - 1) * cr); val t = ahora.floatValue; val tr = Remix.tramos
        fun donde(seg: Double): Float = if (tr == null || tr.n != n) 0f else Sesion.aguja(tr.pasoA, tr.pasoZ, tr.total, seg).toFloat() * w
        val hecho = if (tr != null) donde(barrido.value * tr.total) else 0f; val oye = if (pasa) floor((Remix.prog - .02f) / .33f * n).toInt().coerceIn(0, n - 1) else -1
        for (i in 0 until n) {
            val x0 = i * L * (1 - cr); val f = formas[i]; val c = cols[i]; val t1 = if (lv == 0) 99f else t - (nace[i] - cero[0]) / 1000f; var k = 0
            while (k * 5 < L - 1) {
                val x = x0 + k * 5; val u = k * 5 / L
                val e = (if (i > 0) sua(u / cr) else 1f) * (if (i < n - 1) sua((1 - u) / cr) else 1f)
                val a = if (entera[0]) sua((t1 - x / w * .5f) / .35f) else sua((t1 - u * .3f) / .35f)
                val b = max(1.5f, e * f.de(k, u) * a * (h / 2 - 3))
                val enc = max(luz.value, if (x <= hecho && barrido.value > 0f) 1f else 0f); val o = .26f + .74f * enc + (if (i == oye) .5f * (.5f - .5f * cos(2 * PI.toFloat() * (late.floatValue - u * .5f))) else 0f)
                drawRoundRect(c, Offset(x * d, (if (i % 2 == 1) h / 2 + 1.5f else h / 2 - 1.5f - b) * d), Size(3 * d, b * d), CornerRadius(1.5f * d), alpha = min(1f, o)); k++
            }
        }
        val g = sua(((if (lv == 0) 99f else if (entera[0]) t - (nace[0] - cero[0]) / 1000f else 99f) - .55f) / .25f)
        for (i in 1 until n) drawCircle(p.fg, (4f + (if (i == entra) 2.5f * salta.value else 0f)) * g * d, Offset((i * L * (1 - cr) + L * cr / 2) * d, h / 2 * d))
        // la aguja
        if (aguja.value > 0f && tr != null) { val s = segundo(m.fase); if (s >= 0) { val x = donde(s).coerceIn(1.5f, w - 1.5f) * d; drawLine(p.panelSolid, Offset(x, 0f), Offset(x, size.height), 6 * d, alpha = aguja.value * .8f); drawLine(p.fg, Offset(x, 0f), Offset(x, size.height), 2 * d, StrokeCap.Round, alpha = aguja.value) } }
    }
}

// ================================================================ las filas
@Composable
private fun Fila(sk: Skin, lv: Int, t: Track?, k: Int, fase: String, esta: Boolean) {
    val p = sk.pal; val m = MezclaDj
    val e = remember(m.tanda) { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(e) { if (e.value < 1f) { delay(70L + k * 55L); e.animateTo(1f, tween(Mov.ms(lv, 400), easing = CURVA)) } }
    val dice = "${t?.title ?: ""}, ${t?.artist ?: ""}. " + (if (fase == "propone") "Cambiarla por otra" else if (esta) "Suena ahora" else "Ir a ella")
    Row(Modifier.fillMaxWidth().graphicsLayer { val x = e.value; alpha = x; translationY = (1 - x) * 20 * density }.height((50f * max(1f, sk.tk * .97f)).dp).spot("dj-fila-$k").semantics(mergeDescendants = true) { contentDescription = dice; role = Role.Button; selected = esta }
        .press(.98f, feel = true) { if (fase == "propone") m.cambia(k) else m.aLa(k) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        AnimatedContent(t, Modifier.weight(1f), transitionSpec = {
            if (lv == 0) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(280)) + slideInHorizontally(tween(Mov.ms(lv, 280), easing = CURVA)) { it / 24 } togetherWith fadeOut(tween(90))) using null
        }, contentKey = { it?.id }, label = "fila") { x ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                HCover(remember(x?.id) { Inicio.cover(x) }, sk, Modifier.size(44.dp).clip(sk.r(9f)), 17f)
                Column(Modifier.weight(1f)) {
                    T(x?.title ?: "", 16f * sk.tk, if (esta) p.accent else p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
                    T(x?.artist ?: "", 13.5f * sk.tk, p.muted, lh = 1.3f, maxLines = 1)
                }
            }
        }
        if (esta && Bar.playing) Box(Modifier.size(26.dp, 18.dp), contentAlignment = Alignment.Center) { EqBarras(sk, Modifier.requiredSize(41.dp, 28.dp).graphicsLayer { scaleX = .62f; scaleY = .62f }) }
    }
}

/** Cómo se une una canción con la siguiente, con una raya que va del color de una al de la otra ([pasa]: se están uniendo ahora). */
@Composable
private fun Une(sk: Skin, lv: Int, j: Sesion.Junta?, k: Int, a: Color, b: Color, pasa: Boolean) {
    val p = sk.pal; val m = MezclaDj; val e = remember(m.tanda) { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(e) { if (e.value < 1f) { delay(130L + k * 55L); e.animateTo(1f, tween(Mov.ms(lv, 420), easing = CURVA)) } }
    val x = animateFloatAsState(if (pasa) 1f else 0f, tween(300), label = "une"); val col = animateColorAsState(if (pasa) p.fg else p.muted, tween(300), label = "texto").value
    Box(Modifier.fillMaxWidth().heightIn(min = 25.dp).spot("dj-une-$k").drawBehind {
        val v = e.value; val g = (3f + 2f * x.value) * density; val cx = 22.5f * density
        drawRoundRect(Brush.verticalGradient(listOf(a, b)), Offset(cx - g / 2, 0f), Size(g, size.height * v), CornerRadius(g / 2))
    }.padding(start = 57.dp), contentAlignment = Alignment.CenterStart) {
        AnimatedContent(j?.texto ?: "", Modifier.graphicsLayer { alpha = e.value }, transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(260, 60)) togetherWith fadeOut(tween(120)) }, label = "junta") { T(it, 13.5f * sk.tk, col, lh = 1.3f, maxLines = 2) }
    }
}

// ================================================================ abajo: los botones de cada momento
@Composable
private fun Pie(sk: Skin, lv: Int) {
    val m = MezclaDj; val fase = m.fase; val n = m.ses.size
    @Suppress("UNUSED_VARIABLE") val v = Previa.ver
    if (fase == "elige") { PieElige(sk, lv); return }
    if (m.pocas) { Boton(sk, "Añadir música", "dj-anade", Modifier.fillMaxWidth(), true) { Ventanas.close("mezcladj"); Biblio.pick() }; return }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (fase) {
            "hace" -> Boton(sk, "Parar", "dj-parar") { Remix.cancel() }
            "suena" -> Boton(sk, "Otra sesión", "dj-otra") { m.otras() }
            else -> Boton(sk, "Elegir yo", "dj-elijo") { m.eligeTu() }
        }
        val e = Previa.estado; val suena = if (fase == "suena") Bar.playing else Previa.manda() && Previa.suena()
        val ids = m.ses; val min = remember(ids) { Sesion.minutos(ids.mapNotNull { m.cancion(it) }) }
        val hace = fase == "hace" && !(e == "lista" || Previa.activa())
        val texto = when { fase == "propone" -> if (n < 2) "Mezclar" else "Mezclar, $min min"; hace -> "Preparándola, ${(Remix.prog * 100).roundToInt()} %"; suena -> "Pausa"; e == "lista" && fase == "hace" -> "Escuchar ya"; else -> "Seguir" }
        val van = animateFloatAsState(if (hace) Remix.prog.coerceIn(0f, 1f) else 1f, tween(if (lv == 0) 0 else 400, easing = LinearEasing), label = "van")
        Boton(sk, texto, if (fase == "propone") "dj-mezclar" else "dj-escuchar", Modifier.weight(1f), true, enabled = !hace && n >= 2, van = { van.value }) { if (fase == "propone") m.mezcla() else m.alterna() }
    }
}

/** Un botón del pie. [van]: cuánto está lleno (con lo que falta, apagado). */
@Composable
private fun Boton(sk: Skin, texto: String, sitio: String, modifier: Modifier = Modifier, principal: Boolean = false, enabled: Boolean = true, van: () -> Float = { 1f }, toca: () -> Unit) {
    val p = sk.pal; val tam = 16f * min(sk.tk, 1.2f)
    Box(modifier.spot(sitio).semantics { contentDescription = texto; role = Role.Button; if (!enabled) disabled() }.press(.97f, enabled, feel = true, onClick = toca).height(54.dp).clip(CircleShape).background(ink(.08f)), contentAlignment = Alignment.Center) {
        T(texto, tam, p.fg, Modifier.padding(horizontal = 20.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
        if (principal) Box(Modifier.matchParentSize().drawWithContent { val v = van(); if (v > 0f) clipRect(right = size.width * v) { this@drawWithContent.drawContent() } }.aColor(p), contentAlignment = Alignment.Center) {
            T(texto, tam, p.onAccent, Modifier.padding(horizontal = 20.dp), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1)
        }
    }
}

// ================================================================ «Elegir yo»
@Composable
private fun Eligiendo(sk: Skin, lv: Int) {
    val p = sk.pal; val m = MezclaDj; val foco = remember { FocusRequester() }; val q = Biblio.norm(m.busca)
    val lista = remember(m.fichas, q) { if (q.isBlank()) m.fichas else m.fichas.filter { q in it.busca } }
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) { Redondo(Dib.ATRAS, "Volver a lo que propone ${Nova.name()}", p.fg, "dj-atras") { m.atras() }; Titular("Elige tú", sk, Modifier.padding(start = 4.dp)) }
        T("Hasta ${Sesion.MAX}. Yo busco el mejor orden.", 15f * sk.tk, p.muted, Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp), lh = 1.35f)
        Box(Modifier.padding(horizontal = 20.dp)) { Buscador(sk, foco, m.busca, { m.busca = it }, "Busca en tu música", "Buscar una canción tuya", "dj-busca", ink(.06f)) }
        // (al irse, se va con lo que tenía)
        val hay = q.isBlank() && m.casan.second.isNotEmpty(); val casan = remember { arrayOf(m.casan) }; if (hay) casan[0] = m.casan
        AnimatedVisibility(hay, enter = fadeIn(tween(260)) + expandVertically(tween(Mov.ms(lv, 320), easing = CURVA)), exit = fadeOut(tween(160)) + shrinkVertically(tween(Mov.ms(lv, 240), easing = CURVA))) { Casan(sk, casan[0].first, casan[0].second) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).spot("dj-lista"), contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp)) {
            items(lista, key = { it.id }) { f -> Elegible(sk, lv, f, m.mias.indexOf(f.id), Modifier.animateItem()) }
            if (lista.isEmpty() && m.fichas.isNotEmpty()) item("nada") { T("No encuentro ninguna con «${m.busca.trim()}».", 15f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) }
        }
    }
}

/** Las que se unirían bien con la última elegida. */
@Composable
private fun Casan(sk: Skin, de: String, van: List<String>) {
    val p = sk.pal; val m = MezclaDj; val sitio = rememberLazyListState(); LaunchedEffect(de) { sitio.scrollToItem(0) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        T("Casan con «${Lib.byId(de)?.title ?: ""}»", 15f * sk.tk, p.fg, Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 9.dp).semantics { heading() }, weight = FontWeight.Bold, maxLines = 1)
        LazyRow(Modifier.fillMaxWidth().spot("dj-casan"), sitio, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(van, key = { it }) { id ->
                val t = remember(id) { Lib.byId(id) }
                Row(Modifier.animateItem().semantics(mergeDescendants = true) { contentDescription = "Añadir ${t?.title}, ${t?.artist}"; role = Role.Button }.press(.95f, feel = true) { m.marca(id) }.height(44.dp).background(ink(.08f), CircleShape).padding(start = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    HCover(remember(id) { Inicio.cover(t) }, sk, Modifier.size(32.dp).clip(CircleShape), 13f); T(t?.title ?: "", 14.5f * sk.tk, p.fg, Modifier.widthIn(max = 170.dp), weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Elegible(sk: Skin, lv: Int, f: MezclaDj.Ficha, n: Int, modifier: Modifier) {
    val p = sk.pal; val on = n >= 0; val x = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else 260, easing = REBOTE), label = "elegida")
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${f.titulo}, ${f.artista}" + (if (on) ", elegida" else ""); role = Role.Checkbox; selected = on }.press(.98f, feel = true) { MezclaDj.marca(f.id) }.height(62.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        HCover(remember(f.id) { Inicio.cover(Lib.byId(f.id)) }, sk, Modifier.size(48.dp).clip(sk.r(10f)), 18f)
        Column(Modifier.weight(1f)) {
            T(f.titulo, 16f * sk.tk, if (on) p.accent else p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            T(f.artista, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
        }
        Box(Modifier.size(28.dp).border(1.5.dp, ink(.24f), CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().graphicsLayer { val v = x.value; alpha = v.coerceIn(0f, 1f); scaleX = .4f + .6f * v; scaleY = scaleX }.clip(CircleShape).aColor(p), contentAlignment = Alignment.Center) { if (on) T("${n + 1}", 14f, p.onAccent, weight = FontWeight.ExtraBold, lh = 1.2f, maxLines = 1) }
        }
    }
}

/** Los cinco huecos (tocar una la quita) y «Listo». */
@Composable
private fun PieElige(sk: Skin, lv: Int) {
    val m = MezclaDj; val n = m.mias.size
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val lado = ((maxWidth.value - 124f) / 5 - 6f).coerceIn(26f, 42f)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in 0 until Sesion.MAX) {
                val id = m.mias.getOrNull(k)
                Box(Modifier.size(lado.dp).border(1.5.dp, ink(.16f), sk.r(9f)).animateContentSize(), contentAlignment = Alignment.Center) {
                    AnimatedContent(id, transitionSpec = { if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith fadeOut(tween(140)) using null }, label = "hueco") { x ->
                        if (x == null) Spacer(Modifier.fillMaxSize())
                        else HCover(remember(x) { Inicio.cover(Lib.byId(x)) }, sk, Modifier.fillMaxSize().semantics { contentDescription = "Quitar ${Lib.byId(x)?.title}"; role = Role.Button }.press(.9f, feel = true) { m.marca(x) }.clip(sk.r(9f)), 15f)
                    }
                }
            }
            Boton(sk, if (n == 0) "Elige 2" else if (n == 1) "Una más" else "Listo", "dj-listo", Modifier.padding(start = 4.dp).weight(1f), true, enabled = n >= Sesion.MIN, van = { if (n >= Sesion.MIN) 1f else 0f }) { m.listo() }
        }
    }
}
