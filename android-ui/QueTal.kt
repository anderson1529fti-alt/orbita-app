package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/**
 * 9.0 beta 6 · «¿Qué tal este cambio?» De vez en cuando, en cuanto se ha oído entero un cambio de una canción a otra ([Encuesta]), sale una pastilla con las
 * dos portadas y dos pulgares. Con lo que dices ([Voto]) Nova aprende cómo te gustan ([Paladar]) y lo usa desde el cambio siguiente: en el reproductor, al
 * elegir qué va detrás de qué y en la Mezcla de DJ. También se lo puedes decir hablando, o en cada unión de una Mezcla de DJ.
 */
internal object QueTal {
    private val main = Handler(Looper.getMainLooper())
    private const val ALMACEN = "cambios"
    private fun ya() = System.currentTimeMillis()

    // ---------------------------------------------------------------- lo que has dicho
    @Volatile private var votos: List<Voto> = emptyList()
    /** Lo aprendido (null: aún no has dicho nada). */
    @Volatile var sabe: Paladar? = null; private set
    /** Cambia cuando cambia lo aprendido. */
    var ver by mutableIntStateOf(0); private set
    val cuantos: Int get() = votos.size

    /** Al abrir Órbita, y al recuperar una copia. */
    @Synchronized fun load() = pon(Store.recs(ALMACEN, null, Int.MAX_VALUE).mapNotNull { (k, v) -> Voto.lee(k, v) })
    private fun pon(l: List<Voto>) { votos = l; sabe = if (l.isEmpty()) null else Paladar(l, ya()); Mezcla.tuyo = sabe; main.post { ver++ } }
    /** Apunta uno (en vez del que hubiera de ese mismo cambio), y los cambios que vienen se piensan otra vez. */
    @Synchronized private fun apunta(v: Voto) { Libreta.escribe(ALMACEN, v.clave, v.guarda()); pon(votos.filter { it.ts != v.ts } + v); main.post { Player.repiensa() } }
    @Synchronized private fun borra(ts: Long) { val v = votos.firstOrNull { it.ts == ts } ?: return; Libreta.escribe(ALMACEN, v.clave, null); pon(votos.filter { it.ts != ts }); main.post { Player.repiensa() } }
    /** «Olvidar lo aprendido»: los cambios, otra vez como de serie. */
    @Synchronized fun olvida() { for (v in votos) Libreta.escribe(ALMACEN, v.clave, null); pon(emptyList()); main.post { enDj.clear(); enc = Encuesta(); guarda(); Player.repiensa() } }

    // ---- la copia de seguridad, y las canciones que vuelven con otro número
    /** Uno de una copia ([mapId]: la canción de este móvil). Devuelve si es nuevo. */
    @Synchronized fun junta(k: String, v: String, mapId: (String) -> String?): Boolean {
        val x = Voto.lee(k, v) ?: return false; if (votos.any { it.ts == x.ts }) return false
        val y = Voto(x.ts, mapId(x.a) ?: Reconoce.suelta(x.a), mapId(x.b) ?: Reconoce.suelta(x.b), x.clase, x.dur, x.aire, x.rasgos, x.gusta, x.porque); Libreta.escribe(ALMACEN, y.clave, y.guarda()); votos = votos + y; return true
    }
    @Synchronized fun vuelven(n: Map<String, String>) {
        if (votos.none { it.a in n || it.b in n }) return
        pon(votos.map { x -> if (x.a !in n && x.b !in n) x else Voto(x.ts, n[x.a] ?: x.a, n[x.b] ?: x.b, x.clase, x.dur, x.aire, x.rasgos, x.gusta, x.porque).also { Libreta.escribe(ALMACEN, it.clave, it.guarda()) } })
    }

    // ---------------------------------------------------------------- cuándo se pregunta
    /** «Preguntarme qué tal un cambio» (Ajustes › Sonido › Entre canciones). */
    val on: Boolean get() = Prefs.bool("queTal", true)
    private var enc: Encuesta? = null
    private fun encuesta(): Encuesta = enc ?: Encuesta(Prefs.num("qtDesde", 0.0).toInt(), Prefs.num("qtCalladas", 0.0).toInt()).also { enc = it }
    private fun guarda() { val e = encuesta(); Prefs.set("qtDesde", e.desde); Prefs.set("qtCalladas", e.calladas) }
    /** El último cambio que ha hecho ella, y cuándo: del que hablas si dices «ese cambio…». */
    private var ultimo: CambioOido? = null; private var cuando = 0L

    /** El motor ha pasado solo de [a] a [b], como decía [it]; la nueva va por su segundo [en]. */
    fun pasa(a: Track, b: Track, it: PItem?, en: Double) {
        val c = it?.cruce; if (c == null || c.xf <= 0 || !it.pensado) { ultimo = null; enc?.deja(); return }   // (pegadas, como en el disco: ahí no ha hecho nada)
        val x = CambioOido(a.id, b.id, it.estilo, c.xf, Cerebro.aire(a).ordinal, Mezcla.rasgos(Cerebro.perfil(a), Cerebro.perfil(b)), CambioOido.acaba(en, c.xf, c.mark, c.rate)); ultimo = x; cuando = ya()
        if (!on || !Memoria.on() || Mezcla.Aud.direct || Mezcla.Aud.mix != "auto") return
        val v = votos; encuesta().pasa(x, v.size, v.none { q -> q.clase == x.clase }); guarda()
    }
    /** Has cambiado tú de canción. */
    fun deja() { enc?.deja() }
    /** Suena [id], por el segundo [pos] (cuatro veces por segundo). */
    fun tic(id: String, pos: Double) { if (preg != null) { if (!libre()) retira(); return }; val c = enc?.toca(id, pos, Player.playing && libre()) ?: return; preg = Preg(c, cuando); dura(ESPERA) }
    /** ¿Se ve Órbita, y no hay nada encima que lo tape o a lo que estorbe? */
    private fun libre(): Boolean {
        val l = Ventanas.stack; val np = "np" in l
        return Nativo.awake && !Intro.up && !UiState.teclado && l.all { it == "np" || it == "imp" || np && it == "cola" } && (np || UiState.screen != "chat" && UiState.screen != "voz")
    }

    // ---------------------------------------------------------------- lo que se pregunta
    const val PREGUNTA = 0; const val GRACIAS = 1; const val PORQUE = 2; const val DICHO = 3
    private const val ESPERA = 12_000L
    /** Un cambio por el que se pregunta, y por dónde va la charla. */
    class Preg(val c: CambioOido, val ts: Long) {
        val desde = SystemClock.uptimeMillis(); val a: Track? = Lib.byId(c.a); val b: Track? = Lib.byId(c.b)
        var fase by mutableIntStateOf(PREGUNTA); var gusta by mutableStateOf<Boolean?>(null); var dice by mutableStateOf("")
    }
    var preg by mutableStateOf<Preg?>(null); private set
    /** Lo alta que es ahora la pastilla (puntos de pantalla): los avisos salen por encima (o por debajo) de ella. */
    var alto by mutableIntStateOf(0)
    private val vence = Runnable { preg?.let { aparta(it) } }
    private fun dura(ms: Long) { main.removeCallbacks(vence); main.postDelayed(vence, ms) }
    /** Se va (porque la apartas con el dedo o porque ha pasado su rato). Si no has contestado, la próxima tarda más. */
    fun aparta(p: Preg) { if (preg !== p) return; if (p.gusta == null) { encuesta().calla(); guarda() }; retira() }
    private fun retira() { main.removeCallbacks(vence); preg = null }

    /** Un pulgar. */
    fun contesta(p: Preg, gusta: Boolean) {
        if (preg !== p || p.gusta != null) return
        p.gusta = gusta; encuesta().responde(); guarda(); apunta(p.c.voto(p.ts, gusta)); Mascota.pasa(if (gusta) Suceso.ME_GUSTA else Suceso.YA_NO_GUSTA)
        if (gusta) { p.dice = Encuesta.dice(true, 0); p.fase = GRACIAS; dura(2200) } else { main.postDelayed({ if (preg === p) p.fase = PORQUE }, 280); dura(10_500) }
    }
    /** Y qué ha fallado (como en [Voto]). */
    fun porque(p: Preg, q: Int) { if (preg !== p || p.fase != PORQUE) return; apunta(p.c.voto(p.ts, false, q)); p.dice = Encuesta.dice(false, q); p.fase = DICHO; dura(2800) }

    // ---------------------------------------------------------------- hablando
    /** «Ese cambio ha sonado fatal», «me ha gustado cómo las has juntado»… Devuelve si iba de eso. */
    fun oye(q: String): Boolean {
        val (gusta, porque) = Voto.deFrase(q) ?: return false; val c = ultimo; val a = c?.let { Lib.byId(it.a) }; val b = c?.let { Lib.byId(it.b) }
        if (c == null || a == null || b == null || ya() - cuando > 20 * 60_000L) { Ordenes.say("Aún no he hecho ningún cambio del que hablar. En cuanto haga uno, dímelo."); return true }
        preg?.let { retira() }; encuesta().responde(); guarda(); apunta(c.voto(cuando, gusta, porque))
        Ordenes.say(Encuesta.enCharla(a.title, b.title, Mezcla.MIX_STYLES[Paladar.ESTILOS[c.clase]]?.first ?: "", gusta, porque)); return true
    }

    // ---------------------------------------------------------------- en la Mezcla de DJ
    private val enDj = HashMap<String, Long>()
    /** Lo que has dicho de esa unión (null: nada). */
    fun enDj(clave: String): Boolean? { val ts = enDj[clave] ?: return null; return votos.firstOrNull { it.ts == ts }?.gusta }
    /** Un pulgar en una unión: el mismo otra vez lo quita. */
    fun enDj(clave: String, c: CambioOido, gusta: Boolean) {
        if (enDj(clave) == gusta) { borra(enDj.remove(clave)!!); return }
        val ts = enDj.getOrPut(clave) { ya() }; apunta(c.voto(ts, gusta)); Mascota.pasa(if (gusta) Suceso.ME_GUSTA else Suceso.YA_NO_GUSTA)
    }

    /** (para las pruebas) */
    fun info(): org.json.JSONObject = org.json.JSONObject().put("n", cuantos).put("on", on).put("desde", encuesta().desde).put("calladas", encuesta().calladas).put("fase", preg?.fase ?: -1).put("dice", preg?.dice ?: "").put("a", ultimo?.a ?: "").put("b", ultimo?.b ?: "")
        .put("clase", ultimo?.clase ?: -1).put("acaba", ultimo?.acaba ?: 0.0).put("aprende", org.json.JSONArray(sabe?.dice() ?: emptyList<String>())).put("votos", org.json.JSONArray(votos.takeLast(6).map { "${it.a}>${it.b} ${it.clase} ${it.gusta} ${it.porque}" }))
}

// ================================================================ la pastilla
/** Donde salen los avisos: encima de la barra o, con el reproductor puesto, arriba. Llega con un muelle, y con el dedo se aparta. */
@Composable
internal fun QueTalHueco(sk: Skin, modifier: Modifier, arriba: Boolean) {
    val aqui = if ("np" in Ventanas.stack) arriba else !arriba && Ventanas.stack.all { it == "imp" }; val q = if (aqui) QueTal.preg else null
    var va by remember { mutableStateOf<QueTal.Preg?>(null) }; val sale = remember { Animatable(0f) }
    LaunchedEffect(q) {
        val lv = Mov.nivel()
        if (q != null) { if (va !== q) { sale.snapTo(if (lv == 0 || SystemClock.uptimeMillis() - q.desde > 900) 1f else 0f); va = q }; sale.animateTo(1f, spring(if (lv == 3) .58f else .74f, 320f)) }
        else if (va != null) { if (lv > 0) sale.animateTo(0f, tween(Mov.ms(lv, 230), easing = CURVA)); va = null }
    }
    val p = va ?: return; val lv = remember { Mov.nivel() }; val d = LocalDensity.current.density; val cs = rememberCoroutineScope(); val dx = remember(p) { Animatable(0f) }; val pal = sk.pal; val forma = sk.r(24f)
    DisposableEffect(Unit) { onDispose { QueTal.alto = 0 } }
    Column(modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp).widthIn(max = 440.dp).fillMaxWidth().onSizeChanged { QueTal.alto = it.height + (8 * d).roundToInt() }.graphicsLayer {
        val k = sale.value; val x = dx.value; compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (k * 1.5f).coerceIn(0f, 1f) * (1f - abs(x) / size.width).coerceIn(0f, 1f)
        translationX = x; translationY = (1f - k) * Mov.dist(lv, 44f) * d * (if (arriba) -1f else 1f); val s = if (lv > 1) .94f + .06f * k else 1f; scaleX = s; scaleY = s
    }.pointerInput(p) {
        detectHorizontalDragGestures(onDragEnd = { val x = dx.value; if (abs(x) > 80 * d) cs.launch { dx.animateTo(sign(x) * size.width * 1.1f, tween(180, easing = CURVA)); QueTal.aparta(p) } else cs.launch { dx.animateTo(0f, spring(.6f, 420f)) } },
            onDragCancel = { cs.launch { dx.animateTo(0f, tween(180)) } }) { ch, a -> ch.consume(); cs.launch { dx.snapTo(dx.value + a) } }
    }.glow(pal.glow, (24f * sk.round).dp, 44.dp, 14.dp, (-10).dp).background(pal.panelSolid, forma).border(1.dp, pal.line, forma).spot("quetal").padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            LasDos9(p, sk, lv)
            // (con los pulgares, el texto tiene su hueco; al preguntar qué ha fallado, todo el renglón)
            AnimatedContent(p.fase >= QueTal.PORQUE, Modifier.weight(1f).padding(start = 12.dp), transitionSpec = {
                if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else (fadeIn(tween(240, 60)) togetherWith fadeOut(tween(120))) using SizeTransform(false)
            }, contentAlignment = Alignment.CenterStart, label = "quetal") { mal ->
                if (mal) Dice9(p, sk, lv, Modifier.fillMaxWidth()) else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dice9(p, sk, lv, Modifier.weight(1f).padding(end = 4.dp)); PulgarQt(true, p, sk, lv); PulgarQt(false, p, sk, lv)
                }
            }
        }
        Pliega(p.fase == QueTal.PORQUE) {
            HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 3.dp)) {
                Encuesta.PORQUE.forEachIndexed { i, n -> key(i) {
                    Box(Modifier.brota(i, cada = 45).height(42.dp).spot("quetal-por-${i + 1}").semantics { role = Role.Button }.press(.94f, feel = true) { QueTal.porque(p, i + 1) }.background(ink(.09f), CircleShape).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                        T(n, 14.5f * min(sk.tk, 1.12f), pal.fg, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                } }
            }
        }
    }
}

/** Lo que dice: la pregunta y, según lo que contestes, lo que va a hacer. */
@Composable
private fun Dice9(p: QueTal.Preg, sk: Skin, lv: Int, modifier: Modifier) {
    val t = when (p.fase) { QueTal.PREGUNTA -> "¿Qué tal este cambio?"; QueTal.PORQUE -> "¿Qué ha fallado?"; else -> p.dice }
    AnimatedContent(t, modifier.semantics { liveRegion = LiveRegionMode.Polite }, transitionSpec = {
        if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else (fadeIn(tween(240, 80)) + slideInVertically(tween(300, 60, CURVA)) { it / 3 } togetherWith fadeOut(tween(110))) using SizeTransform(false)
    }, contentAlignment = Alignment.CenterStart, label = "dice") { T(it, 15.5f * min(sk.tk, 1.15f), sk.pal.fg, weight = FontWeight.Bold, lh = 1.22f, maxLines = 3) }
}

/** Las dos portadas: llega cada una por su lado y se montan, como en el cambio. Si te gusta, dan un botecito juntas; si no, se separan. */
@Composable
private fun LasDos9(p: QueTal.Preg, sk: Skin, lv: Int) {
    val ca = remember(p) { Inicio.cover(p.a) }; val cb = remember(p) { Inicio.cover(p.b) }; val j = remember(p) { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(p) { if (j.value < 1f) { delay(110); j.animateTo(1f, spring(.6f, 210f)) } }
    val mal = animateFloatAsState(if (p.gusta == false) 1f else 0f, if (lv == 0) tween(0) else spring(.42f, 260f), label = "mal"); val bote = remember(p) { Animatable(0f) }
    LaunchedEffect(p, p.gusta) { if (p.gusta == true && lv > 0) bote.animateTo(1f, tween(520, easing = LinearEasing)) }
    Box(Modifier.size(70.dp, 48.dp).semantics { contentDescription = "De ${p.a?.title ?: ""} a ${p.b?.title ?: ""}" }) {
        for (i in 0..1) { val si = if (i == 0) -1f else 1f
            HCover(if (i == 0) ca else cb, sk, Modifier.align(if (i == 0) Alignment.CenterStart else Alignment.CenterEnd).graphicsLayer {
                val k = j.value; val m = mal.value; val b = sin(bote.value * PI.toFloat()); translationX = si * ((1f - k) * 30f + 3f * m) * density; translationY = -5f * b * density; rotationZ = si * (6.5f * k + 7f * m); alpha = (k * 1.6f).coerceIn(0f, 1f)
                val s = 1f + .09f * b - .05f * m; scaleX = s; scaleY = s
            }.size(42.dp).clip(sk.r(10f)).then(if (i == 1) Modifier.border(2.dp, sk.pal.panelSolid, sk.r(10f)) else Modifier), 16f)
        }
    }
}

/** Un pulgar: al tocarlo se enciende, da un salto (el de «sí», soltando chispas) y el otro se apaga. */
@Composable
private fun PulgarQt(si: Boolean, p: QueTal.Preg, sk: Skin, lv: Int) {
    val pal = sk.pal; val esta = p.gusta == si; val otro = p.gusta != null && !esta; val x = enciende(esta, 160); val y = animateFloatAsState(if (otro) 0f else 1f, tween(Mov.ms(lv, 200)), label = "otro")
    val salto = remember(p) { Animatable(0f) }; LaunchedEffect(p, esta) { if (esta && lv > 0) salto.animateTo(1f, tween(640, easing = LinearEasing)) }
    val tinta = animateColorAsState(if (!esta) pal.fg else if (si) pal.onAccent else androidx.compose.ui.graphics.Color.White, tween(140), label = "tinta").value
    Box(Modifier.brota(if (si) 3 else 5, cada = 45).size(46.dp).spot(if (si) "quetal-si" else "quetal-no").semantics { contentDescription = if (si) "Me ha gustado este cambio" else "No me ha gustado este cambio"; role = Role.Button; selected = esta }
        .press(.86f, p.gusta == null, feel = true) { QueTal.contesta(p, si) }.graphicsLayer { alpha = y.value; val s = .82f + .18f * y.value; scaleX = s; scaleY = s }.drawBehind {
            val r = CornerRadius(size.height / 2); val k = x.value; val t = salto.value
            if (k < 1f) drawRoundRect(ink(.09f), cornerRadius = r, alpha = 1f - k); if (k > 0f) { if (si) drawRoundRect(cssLinear(120f, size, 0f to pal.accent, 1f to pal.accent2), cornerRadius = r, alpha = k) else drawRoundRect(pal.bad, cornerRadius = r, alpha = .85f * k) }
            if (si && t > 0f && t < 1f) { val f = 1f - (1f - t) * (1f - t); for (i in 0 until 10) { val g = (i * 36 + (i % 3) * 7) * PI.toFloat() / 180f; val l = (22f + (17f + 6f * (i % 2)) * f) * density
                drawCircle(if (i % 3 == 0) pal.fg else if (i % 2 == 0) pal.accent else pal.accent2, (3.1f - .8f * (i % 2)) * (1f - t) * density, Offset(size.width / 2 + cos(g) * l, size.height / 2 + sin(g) * l)) } }
        }, contentAlignment = Alignment.Center) {
        Dibuja(if (si) Dib.GUSTA else Dib.NOGUSTA, 22f, tinta, Modifier.graphicsLayer { val t = salto.value; val a = if (si) -1f else 1f; rotationZ = a * 24f * sin(t * 2.2f * PI.toFloat()) * (1f - t); translationY = a * 6f * sin(t * PI.toFloat()) * density })
    }
}
