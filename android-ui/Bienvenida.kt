package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Fase 4, parte 2 · La bienvenida (lo que en la web era «3.5 · Primera vez fácil»): para quien acaba de instalar Órbita.
 * Cuatro pasos: tu música (el permiso), lo que te gusta, tu DJ y «todo listo», con Nova hablando en cada uno.
 */
object Bienvenida {
    private val main = Handler(Looper.getMainLooper())
    val STEPS = listOf("hola", "musica", "gustos", "dj", "listo")
    var step by mutableIntStateOf(0); private set
    var genres by mutableStateOf(setOf<String>()); private set
    var energy by mutableStateOf(""); private set
    var scanning by mutableStateOf(false); private set
    var again = false; private set
    var name by mutableStateOf(""); var city by mutableStateOf("")
    private var gen = 0

    /** Alguien que acaba de instalarla: nada escuchado, nada guardado y sin haber visto las novedades de una versión. */
    fun fresh(): Boolean = !Prefs.bool("onboarded", false) && Prefs.str("newsSeen", "").isEmpty() && Memoria.cuantas == 0 && Lib.tracks.none { !it.demo }

    fun open(again0: Boolean) {
        step = 0; again = again0; energy = ""
        genres = Cerebro.prefList().filter { Json.s(it["kind"]) == "boost" && Json.s(Json.obj(it["target"])?.get("type")) == "genre" && Json.s(it["said"]).startsWith("Bienvenida") }.map { Json.s(Json.obj(it["target"])?.get("value")) }.toSet()
        name = Nova.name(); city = ""
        Prefs.set("devWelcomeDone", true); Inicio.mark()
        // (las novedades de esta versión son para quien actualiza, no para quien acaba de llegar)
        val mm = Ajustes.version().split(".").take(2).joinToString("."); if (mm.isNotEmpty() && !again0) Novedades.vistas(mm)
        Ventanas.open("onb")
        show(0)
    }

    fun close() {
        if ("onb" !in Ventanas.stack) return
        Ventanas.gone("onb"); gen++; Prefs.set("onboarded", true); Voz.stop()
    }
    /** «atrás»: el paso de antes (en el primero, fuera). */
    fun back() { if (step > 0) show(step - 1, true) else close() }

    /** Buscando en el móvil (porque se acaba de dar el permiso, o al volver de darlo en sus ajustes). */
    internal fun busca(): Boolean = scanning || UiState.musica.buscando
    /** Ya se sabe qué música hay. */
    internal fun hallada(): Boolean = UiState.musica.let { it.permiso == "granted" && it.delMovil > 0 } && !busca()
    fun count(): Pair<Int, Int> { val dev = Lib.tracks.filter { it.dev }; return dev.size to dev.map { Biblio.artistKey(it.artist) }.filter { it.isNotEmpty() }.toSet().size }
    fun styles(): List<String> {
        val n = HashMap<String, Int>(); for (t in Lib.tracks) if (t.dev) for (g in Cerebro.trackGenres(t)) n[g] = (n[g] ?: 0) + 1
        return Cerebro.GENRES.mapIndexed { i, (g, _) -> Triple(g, n[g] ?: 0, i) }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenBy { it.third }).map { it.first }
    }

    fun show(i: Int, quiet: Boolean = false) {
        step = max(0, min(STEPS.size - 1, i)); gen++
        if (quiet) return
        val k = STEPS[step]
        val n = Nova.name()
        val say = when (k) {
            "hola" -> "¡Hola! Soy $n, tu DJ. En un minuto lo dejamos todo listo."
            "musica" -> "Primero, tu música. Dame permiso y la busco en tu móvil, sin copiar nada."
            "gustos" -> "¿Qué estilos te gustan? Elige los que quieras."
            "dj" -> "¿Cómo quieres que me llame? ¿Y cuánto hablo entre canciones?"
            else -> "Todo listo. ¿Te pongo tu primera mezcla?"
        }
        Voz.stop(); if (Nova.voiceOn()) Nova.djTalk(say, "test", forceTTS = true) else Nova.setBubble(say)
    }

    fun toggleGenre(g: String) { genres = if (g in genres) genres - g else genres + g }
    fun pickEnergy(e: String) { energy = e }
    fun setFreq(v: String) {
        if (v == "nunca") Prefs.set("intros", false) else { Prefs.set("intros", true); Prefs.set("djFreq", v) }
        Ver.bump(); Inicio.mark()
    }

    fun perm() {
        if (scanning) return
        scanning = true
        Biblio.connect()
        val my = gen
        val poll = object : Runnable { override fun run() {
            if (my != gen && !scanning) return
            val st = Biblio.devState()
            if ((st == "granted" && !Biblio.scanning && Lib.tracks.isNotEmpty()) || st == "denied" || (st == "granted" && !Biblio.scanning)) {
                scanning = false
                if ("onb" !in Ventanas.stack || STEPS[step] != "musica") return
                val (songs, _) = count()
                val line = if (st == "granted") (if (songs > 0) "¡Genial! He encontrado $songs canciones." else "No he encontrado canciones en el móvil, pero no pasa nada.") else "Vale, sin tu música por ahora. Puedes darme permiso más tarde."
                Voz.stop(); if (Nova.voiceOn()) Nova.djTalk(line, "test", forceTTS = true)
                return
            }
            main.postDelayed(this, 400)
        } }
        main.postDelayed(poll, 600)
    }

    private fun saveTastes() {
        val keep = Cerebro.prefList().filter { !Json.s(it["said"]).startsWith("Bienvenida") }
        val add = genres.toList().mapIndexed { i, g -> linkedMapOf<String, Any?>("id" to "p${System.currentTimeMillis()}$i", "kind" to "boost", "target" to linkedMapOf("type" to "genre", "value" to g, "name" to g), "when" to null, "said" to "Bienvenida: me gusta $g") }
        Cerebro.savePrefs(keep + add)
    }
    private fun saveDj() {
        val n = name.replace(Regex("[<>]"), "").trim().take(20)
        if (n.isNotEmpty() && n != Nova.name()) { Prefs.set("djName", n); Ver.bump(); Inicio.mark() }
        val c = city.trim(); if (c.isNotEmpty() && Online.on()) obCity(c)
    }
    private fun obCity(n: String) {
        Thread {
            try {
                val j = Json.obj(Online.getJson("https://geocoding-api.open-meteo.com/v1/search?name=${Online.enc(n)}&count=1&language=es&format=json"))
                val r = Json.list(j?.get("results"))?.firstOrNull()?.let { Json.obj(it) }
                if (r == null) { Nativo.toast("No encuentro «$n». Puedes ponerla luego en Ajustes.", 3600); return@Thread }
                Prefs.set("city", linkedMapOf("name" to Json.s(r["name"]), "lat" to Json.d(r["latitude"]), "lon" to Json.d(r["longitude"]), "country" to Json.s(r["country"]))); Prefs.set("wx", null)
                main.post { Ver.bump(); Online.loadWeather(true) }
            } catch (ignored: Throwable) { }
        }.start()
    }

    fun next() {
        when (STEPS[step]) { "gustos" -> saveTastes(); "dj" -> saveDj() }
        show(step + 1)
    }
    fun skip() { when (STEPS[step]) { "gustos" -> saveTastes(); "dj" -> saveDj() }; close() }
    fun firstMix() {
        val gs = genres.take(3)
        val req = (if (gs.isNotEmpty()) Cerebro.listES(gs) else "una mezcla variada para empezar") + (if (energy == "calma") ", tranquila" else if (energy == "energia") ", con energía" else "")
        close(); Nativo.go("inicio")
        main.postDelayed({ Ordenes.mixFromChat(req) }, 250)
    }
}

// ================================================================ la ventana
private val TINTES9 = floatArrayOf(0f, 185f, 150f, 230f, 310f)

/**
 * 9.0 · Nova va de un paso a otro contigo: grande y en medio al empezar y mientras busca tu música; cuando hay algo que ver o que elegir se
 * hace pequeña y se aparta a un lado, y al acabar vuelve. Abajo, siempre en el mismo sitio, el botón para seguir.
 */
@Composable
internal fun OnbWindow(sk: Skin) {
    Ver.mira(); val p = sk.pal; val st = Bienvenida.step; val k = Bienvenida.STEPS[st]; val lv = Mov.nivel()
    val tono by animateFloatAsState(TINTES9[st], tween(900), label = "tono"); val arriba = max(14f, Nativo.topInset() + 2f)
    val hallada = Bienvenida.hallada(); val cual = st * 2 + (if (k == "musica" && hallada) 1 else 0)   // (qué se ve: el paso y, en el de la música, si ya la ha encontrado)
    LaunchedEffect(st) {
        if (lv == 0) return@LaunchedEffect
        delay(420); Mascota.pide(3000L) { when (k) { "hola" -> { it.haz(Gesto.SALUDA); it.pon(Cara.FELIZ, 3f) }; "musica" -> { it.haz(Gesto.BUSCA); it.pon(Cara.CURIOSA, 2.6f) }; "gustos" -> { it.haz(Gesto.LADOS); it.pon(Cara.PICARA, 2.6f) }; "dj" -> { it.haz(Gesto.TIMIDA); it.pon(Cara.TIMIDA, 2.4f) }; else -> { it.haz(Gesto.CELEBRA); it.pon(Cara.ESTRELLAS, 3f) } } }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF06050B)).pointerBlock()) {
        FloatBg(sk, tono)
        // (tumbado, Nova a un lado y lo demás al otro)
        val w = maxWidth.value; val ap = w > maxHeight.value && w >= 560f; val col = min(560f, if (ap) w * .6f - 24f else w); val izq = if (ap) w * .4f else (w - col) / 2
        Column(Modifier.fillMaxSize().padding(top = arriba.dp)) {
            // por dónde vas, y «Saltar»
            Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 22.dp, end = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                for (n in Bienvenida.STEPS.indices) { val on = animateFloatAsState(if (n == st) 1f else 0f, tween(Mov.ms(lv, 340), easing = CURVA), label = "paso"); val ya = n < st
                    Spacer(Modifier.layout { m, _ -> val x = (8 + 18 * on.value).dp.roundToPx(); val y = 8.dp.roundToPx(); val q = m.measure(Constraints.fixed(x, y)); layout(x, y) { q.place(0, 0) } }.clip(CircleShape).background(blanco(if (ya) .6f else .22f)).aColor(p) { on.value }) }
                Spacer(Modifier.weight(1f))
                if (k != "listo") Box(Modifier.spot("onb-salta").semantics { role = Role.Button }.press(.94f, feel = true) { Bienvenida.skip() }.height(44.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { T("Saltar", 15.5f * sk.tk, blanco(.72f), weight = FontWeight.SemiBold, maxLines = 1) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val h = maxHeight.value; var rollo by remember { mutableStateOf<ScrollState?>(null) }
                // (lo que mide no cambia al salir el teclado ni de un paso a otro: solo se acerca o se aleja)
                val lado = remember(w, ap) { if (ap) min(210f, min(h * .56f, w * .23f)) else (h * .32f).coerceIn(96f, 214f) }; val chica = min(82f, lado)
                val e = tween<Float>(Mov.ms(lv, 640), easing = CURVA); val sola = !ap && k == "hola"; val busca = !ap && k == "musica" && !hallada; val fin = !ap && k == "listo"; val medio = sola || busca || fin
                val nx = animateFloatAsState(if (ap) w * .2f else if (medio) w / 2 else izq + col - 28f - chica / 2, e, label = "nx"); val ny = animateFloatAsState(if (ap) h * .5f else if (sola) h * .36f else if (busca) h * .23f else if (fin) lado * .46f else 16f + chica / 2, e, label = "ny")
                val ne = animateFloatAsState(if (ap || sola) 1f else if (busca) .8f else if (fin) .66f else chica / lado, e, label = "ne")
                AnimatedContent(cual, Modifier.fillMaxSize(), transitionSpec = {
                    val d = if (targetState > initialState) 1 else -1; val ms = Mov.ms(lv, 440)
                    if (lv < 2 || initialState / 2 == targetState / 2) fadeIn(tween(ms, ms / 3)) togetherWith fadeOut(tween(ms / 2)) else (slideInHorizontally(tween(ms, easing = CURVA)) { it * d / 4 } + fadeIn(tween(ms, ms / 6))) togetherWith (slideOutHorizontally(tween(ms, easing = CURVA)) { -it * d / 4 } + fadeOut(tween(ms / 2)))
                }, label = "pasos") { i ->
                    val sc = rememberScrollState(); if (i == cual) SideEffect { rollo = sc }; val q = Bienvenida.STEPS[i / 2]; val centro = !ap && (q == "hola" || q == "listo" || q == "musica" && i % 2 == 0)
                    Box(Modifier.fillMaxSize()) { Column(Modifier.padding(start = izq.dp).width(col.dp).fillMaxHeight().seDesvanece(sc, 28f).verticalScroll(sc).padding(start = 22.dp, end = 22.dp, bottom = 16.dp), if (ap) Arrangement.Center else Arrangement.Top, if (centro) Alignment.CenterHorizontally else Alignment.Start) {
                        if (!ap) Spacer(Modifier.height((if (q == "hola") h * .36f + lado * .74f else if (q == "listo") lado * .46f + lado * .66f * .74f else if (centro) h * .23f + lado * .8f * .74f else 14f).dp))
                        when (q) { "hola" -> Hola9(sk, centro); "musica" -> if (i % 2 == 0) TuMusica9(sk, centro) else Encontradas9(sk, ap); "gustos" -> Gustos9(sk, ap); "dj" -> TuDj9(sk, ap); else -> Listo9(sk, centro) }
                    } }
                }
                // (si no cabe todo y se baja, sube con lo demás y se va borrando: arriba está «Saltar»)
                Box(Modifier.graphicsLayer { val r = (rollo?.value ?: 0).toFloat(); translationX = (nx.value - lado / 2) * density; translationY = (ny.value - lado / 2) * density - r; scaleX = ne.value; scaleY = scaleX; alpha = (1f - (r / density - 6f) / (lado * ne.value * .55f)).coerceIn(0f, 1f) }.size(lado.dp), contentAlignment = Alignment.Center) {
                    Orbitas(sk, medio || ap, Modifier.requiredSize((lado * 2.1f).dp)); BigAvatar(sk, lado)
                }
            }
            PieOnb(sk, k, Modifier.padding(start = izq.dp).width(col.dp))
        }
    }
}

/** El botón para seguir (y, si hace falta, otro debajo): lo que pone cambia con el paso. */
@Composable
private fun PieOnb(sk: Skin, k: String, modifier: Modifier) {
    val p = sk.pal; val fm = LocalFocusManager.current; val lv = Mov.nivel(); val st = UiState.musica.permiso; val pide = k == "musica" && st != "granted" && st != "denied"; Ver.mira(); val hay = Cerebro.pool().size >= 2
    val uno = when { k == "hola" -> "Empezar"; pide -> "Dar acceso a mi música"; k == "listo" -> if (hay) "Ponme mi primera mezcla" else "Traer mi música"; else -> "Siguiente" }; val dos = if (pide) "Ahora no" else if (k == "listo") "Explorar la app" else ""
    val puede = k != "musica" || !Bienvenida.busca(); var ult by remember { mutableStateOf("") }; if (dos.isNotEmpty()) ult = dos
    Column(modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = (if (UiState.teclado) 12f else Bar.inset.toFloat() + 22f).dp)) {
        Box(Modifier.fillMaxWidth().spot("onb-sigue").semantics { contentDescription = uno; role = Role.Button }.press(.97f, puede, feel = true) {
            fm.clearFocus(); if (pide) Bienvenida.perm() else if (k != "listo") Bienvenida.next() else if (hay) Bienvenida.firstMix() else { Bienvenida.close(); Nativo.go("biblioteca"); Ventanas.open("traer") }
        }.graphicsLayer { alpha = if (puede) 1f else .5f }.height(58.dp).clip(CircleShape).aColor(p), contentAlignment = Alignment.Center) {
            AnimatedContent(uno, transitionSpec = { fadeIn(tween(Mov.ms(lv, 260), Mov.ms(lv, 90))) togetherWith fadeOut(tween(Mov.ms(lv, 120))) using SizeTransform(false) { _, _ -> snap() } }, contentAlignment = Alignment.Center, label = "sigue") { T(it, 17f * min(sk.tk, 1.2f), p.onAccent, Modifier.padding(horizontal = 20.dp).cabe(), weight = FontWeight.Bold, lh = 1.25f, maxLines = 1) }
        }
        Pliega(dos.isNotEmpty()) { BotonPie(sk, ult, "onb-otro", Modifier.padding(top = 10.dp).fillMaxWidth()) { if (k == "listo") { Bienvenida.close(); Nativo.go("inicio") } else Bienvenida.next() } }
    }
}

/** Las órbitas de detrás de Nova, cada una con su luna: se ven mientras está en medio. */
@Composable
internal fun Orbitas(sk: Skin, ve: Boolean, modifier: Modifier) {
    val p = sk.pal; val v = enciende(ve, 700); val s = pulso(ve, 1)
    Canvas(modifier) {
        val x = v.value; if (x <= .01f) return@Canvas
        rotate(-14f) { for (i in 0..2) {
            val rx = size.width * (.34f + .075f * i) * (.85f + .15f * x); val ry = rx * (.33f + .035f * i); val a = s() * (.42f - .09f * i) + i * 2.3f
            drawOval(blanco(.13f - .03f * i), Offset(center.x - rx, center.y - ry), Size(rx * 2, ry * 2), alpha = x, style = Stroke(1.2f * density))
            drawCircle(if (i == 1) p.accent2 else p.accent, (4.6f - .8f * i) * density, Offset(center.x + rx * cos(a), center.y + ry * sin(a)), alpha = x * (.62f + .38f * sin(a)))
        } }
    }
}

@Composable
private fun TituloOnb(texto: String, sk: Skin, tam: Float, modifier: Modifier = Modifier, centro: Boolean = false) = BoxWithConstraints(modifier, if (centro) Alignment.Center else Alignment.CenterStart) {
    val p = sk.pal; val st = letraTitular(sk)
    T(texto, tamQueCabe(texto, st, maxWidth.value, tam * sk.tk), p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.035f, maxLines = 1, brush = remember(p.fg, p.accent, p.accent2) { Degradado(100f, .1f to p.fg, .62f to p.accent, 1f to p.accent2) })
}
@Composable
private fun TextoOnb(texto: String, sk: Skin, modifier: Modifier = Modifier, centro: Boolean = false) = T(texto, 16f * sk.tk, blanco(.76f), modifier.padding(top = 8.dp), lh = 1.45f, align = if (centro) TextAlign.Center else TextAlign.Start)

@Composable
private fun Hola9(sk: Skin, centro: Boolean) {
    TituloOnb("Hola, soy ${Nova.name()}", sk, 40f, Modifier.fillMaxWidth(), centro)
    TextoOnb("Soy tu DJ. Pongo tu música, la mezclo sin cortes y te hablo entre canciones, como en la radio. En un minuto lo dejamos listo.", sk, Modifier.widthIn(max = 420.dp), centro)
}

/** Lo que hay que elegir deja sitio a Nova, a la derecha (menos tumbado, que va a su lado). */
private fun aSuLado(ap: Boolean) = if (ap) Modifier else Modifier.padding(end = 112.dp)

/** Tu música, antes de verla: el permiso, la búsqueda y, si no sale nada, qué hacer. */
@Composable
private fun TuMusica9(sk: Skin, centro: Boolean) {
    val p = sk.pal; val m = UiState.musica; val busca = Bienvenida.busca(); val al = if (centro) TextAlign.Center else TextAlign.Start
    // (ya se tiene permiso, o se acaba de dar en los ajustes del móvil: se busca sin tener que pedirlo)
    LaunchedEffect(m.permiso) { if (m.permiso == "granted" && m.delMovil == 0) Bienvenida.perm() }
    TituloOnb("Tu música", sk, 38f, Modifier.fillMaxWidth(), centro)
    TextoOnb("Pongo las canciones que ya tienes en el móvil, sin copiarlas ni ocupar espacio." + if (m.permiso == "prompt") " Android te va a pedir permiso para que las vea." else "", sk, Modifier.widthIn(max = 420.dp), centro)
    AnimatedContent(if (busca) 1 else if (m.permiso == "granted") 2 else if (m.permiso == "denied") 3 else 0, Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 26.dp), transitionSpec = { fadeIn(tween(320, 90)) togetherWith fadeOut(tween(160)) }, label = "busca") { que ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centro) Alignment.CenterHorizontally else Alignment.Start) { when (que) {
            1 -> { Trabajando(p.accent, p.accent2, Modifier.size(132.dp, 34.dp), 19); T("Buscando tu música…", 17f * sk.tk, p.fg, Modifier.padding(top = 14.dp), weight = FontWeight.SemiBold, lh = 1.35f, align = al) }
            2 -> T("No he encontrado canciones en el móvil. Cuando quieras, tráelas desde «Música».", 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.45f, align = al)
            3 -> { T("Sin permiso no puedo verla. Se da en los ajustes del móvil, en «Permisos» y «Música y audio».", 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.45f, align = al); BotonAj("Abrir los ajustes", sk, Modifier.padding(top = 16.dp), ancla = "onb-permiso", dib = Dib.LLAVE) { abreAjustesDelMovil() } }
            else -> {}
        } }
    }
}
/** Unas cuantas carátulas, puestas una encima de otra como quien las echa en la mesa. */
@Composable
internal fun CarasEnFila(caras: List<JSONObject>, sk: Skin, tope: Float, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val lado = min(tope, maxWidth.value * .3f); val paso = if (caras.size < 2) 0f else min(lado * .72f, (maxWidth.value - lado) / (caras.size - 1))
    Box(Modifier.fillMaxWidth().height((lado + 18f).dp)) { for ((i, c) in caras.withIndex()) Box(Modifier.offset((i * paso).dp, (4 + 9 * (i % 2)).dp).brota(i, cada = 90).graphicsLayer { rotationZ = (i - (caras.size - 1) / 2f) * 3.4f }.size(lado.dp).glow(Color(0x73000000), 14.dp, 16.dp, 6.dp, 0.dp).clip(sk.r(16f))) { HCover(c, sk, Modifier.fillMaxSize(), lado * .33f, lado.roundToInt()) } }
}
/** Tu música, encontrada: unas cuantas carátulas y cuántas son. */
@Composable
private fun Encontradas9(sk: Skin, ap: Boolean) {
    val p = sk.pal; val n = UiState.musica.delMovil; val quienes = remember(n) { Bienvenida.count().second }; LaunchedEffect(Unit) { delay(500); Mascota.pide { it.haz(Gesto.PALMAS); it.pon(Cara.ESTRELLAS, 2.4f) } }
    val caras = remember(n) { Lib.tracks.filter { it.dev }.let { l -> l.filter { Lib.coverFile(it) != null }.ifEmpty { l } }.distinctBy { it.album.ifEmpty { it.id } }.take(5).map { Inicio.cover(it) } }
    TituloOnb("Tu música", sk, 32f, aSuLado(ap)); TextoOnb("Aquí está. Cuando metas canciones nuevas en el móvil, saldrán sin que hagas nada.", sk, aSuLado(ap))
    @Composable fun cuantas(modifier: Modifier, tam: Float) = Column(modifier) {
    Cifra(n.toDouble(), { Retrato.miles(it.roundToInt()) }) { T(it, tam * min(sk.tk, 1.2f), p.fg, family = sk.display, weight = sk.displayBold, lh = 1f, ls = -.05f, maxLines = 1, num = true, brush = Degradado(100f, .1f to p.fg, .7f to p.accent, 1f to p.accent2)) }
    T((if (n == 1) "canción" else "canciones") + ", de " + Retrato.miles(quienes) + if (quienes == 1) " artista" else " artistas", 18f * sk.tk, p.fg, Modifier.padding(top = 6.dp), weight = FontWeight.SemiBold, lh = 1.35f)
    }
    // (tumbado, una cosa al lado de la otra: si no, no cabe)
    if (ap) Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) { CarasEnFila(caras, sk, 74f, Modifier.weight(1f)); cuantas(Modifier, 48f) }
    else { CarasEnFila(caras, sk, 104f, Modifier.fillMaxWidth().padding(top = 34.dp)); cuantas(Modifier.padding(top = 30.dp), 72f) }
}

@Composable
private fun Gustos9(sk: Skin, ap: Boolean) {
    TituloOnb("¿Qué te gusta?", sk, 32f, aSuLado(ap)); TextoOnb("Elige los estilos que más escuchas. Los tendré en cuenta en tus mezclas y en la radio.", sk, aSuLado(ap))
    HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 24.dp)) { for ((i, g) in remember { Bienvenida.styles() }.withIndex()) key(g) { Box(Modifier.brota(i, cada = 22)) { Gusto9(Cerebro.cap(g), g in Bienvenida.genres, sk, "onb-g-$i") { Bienvenida.toggleGenre(g) } } } }
    T("¿Y cómo te gusta?", 16f * sk.tk, sk.pal.fg, Modifier.padding(top = 26.dp, bottom = 11.dp).semantics { heading() }, weight = FontWeight.Bold)
    Tira(listOf("calma" to "Tranquila", "" to "De todo", "energia" to "Con energía"), Bienvenida.energy, sk, "Cómo te gusta") { Bienvenida.pickEnergy(it) }
}
/** Un estilo: se tocan los que se quiera, y se llenan de color. */
@Composable
private fun Gusto9(texto: String, on: Boolean, sk: Skin, sitio: String, toca: () -> Unit) {
    val p = sk.pal; val x = enciende(on, 220); val bota = enciende(on, 320, true)
    Box(Modifier.graphicsLayer { val e = 1f + .05f * (bota.value - x.value).coerceIn(-1f, 1f); scaleX = e; scaleY = e }.spot(sitio).semantics { role = Role.Checkbox; toggleableState = ToggleableState(on) }.press(.93f, feel = true) { toca(); if (!on) Mascota.pasa(Suceso.ME_GUSTA) }
        .height(46.dp).clip(CircleShape).background(blanco(.1f)).aColor(p) { x.value }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { val st = style(15.5f * sk.tk, p.fg, weight = FontWeight.SemiBold); BasicText(texto, style = st, color = { lerp(p.fg, p.onAccent, x.value) }, maxLines = 1) }
}

@Composable
private fun TuDj9(sk: Skin, ap: Boolean) {
    val p = sk.pal; val hecha = Json.obj(Prefs.get("city"))
    @Composable fun que(t: String, modifier: Modifier = Modifier) = T(t, 16f * sk.tk, p.fg, modifier.padding(top = 26.dp, bottom = 11.dp).semantics { heading() }, weight = FontWeight.Bold, lh = 1.3f)
    TituloOnb("Tu DJ", sk, 32f, aSuLado(ap)); TextoOnb("Me puedes llamar como quieras, y tú decides cuánto hablo.", sk, aSuLado(ap))
    que("¿Cómo me llamas?"); Escribe10(Bienvenida.name, "Nova", "Nombre de tu DJ", "onb-nombre", sk, 20) { Bienvenida.name = it }
    que("¿Cuánto hablo entre canciones?"); Tira(AjustesMapa.CUANDO, if (!Nova.intros()) "nunca" else Nova.freq(), sk, "Cuánto habla entre canciones") { Bienvenida.setFreq(it) }
    que("¿Dónde vives?"); Escribe10(Bienvenida.city, if (hecha != null) Json.s(hecha["name"]) else "Por ejemplo, Sevilla", "Tu ciudad", "onb-ciudad", sk, 60, ultima = true) { Bienvenida.city = it }
    T("Si me lo dices, te cuento qué tiempo hace. Puedes dejarlo en blanco.", 14.5f * sk.tk, blanco(.62f), Modifier.padding(top = 9.dp, start = 4.dp), lh = 1.4f)
}
/** Un renglón para escribir. */
@Composable
private fun Escribe10(valor: String, pista: String, dice: String, sitio: String, sk: Skin, tope: Int, ultima: Boolean = false, cambia: (String) -> Unit) {
    val p = sk.pal; var dentro by remember { mutableStateOf(false) }; val luz = enciende(dentro)
    val fm = LocalFocusManager.current; val teclado = UiState.teclado; var hubo by remember { mutableStateOf(false) }; LaunchedEffect(teclado, dentro) { if (teclado) hubo = dentro else if (hubo) { hubo = false; fm.clearFocus() } }
    BasicTextField(valor, { cambia(it.take(tope)) }, Modifier.fillMaxWidth().height(54.dp).spot(sitio).semantics { contentDescription = dice }.onFocusChanged { dentro = it.isFocused }, singleLine = true, textStyle = style(17f * sk.tk, p.fg, weight = FontWeight.SemiBold), cursorBrush = SolidColor(p.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = if (ultima) ImeAction.Done else ImeAction.Next), keyboardActions = KeyboardActions(onDone = { fm.clearFocus(); Bienvenida.next() }),
        decorationBox = { campo -> Box(Modifier.fillMaxSize().drawBehind { hondo(p, size.height / 2, 1.2f.dp.toPx(), lerp(blanco(.2f), p.accent, luz.value)) }.padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) { if (valor.isEmpty()) T(pista, 17f * sk.tk, blanco(.5f), weight = FontWeight.Medium, maxLines = 1); campo() } })
}

@Composable
private fun Listo9(sk: Skin, centro: Boolean) {
    val p = sk.pal; val (n, _) = Bienvenida.count(); val gs = Bienvenida.genres.take(3)
    TituloOnb("Todo listo", sk, 38f, Modifier.fillMaxWidth(), centro)
    TextoOnb((if (n > 0) "Tengo tus ${Discoteca.canciones(n)}" else "Todo preparado") + (if (gs.isNotEmpty()) ", y ya sé lo que te gusta: ${Cerebro.listES(gs)}." else "."), sk, Modifier.widthIn(max = 420.dp), centro)
    Column(Modifier.padding(top = 22.dp).fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        for ((i, x) in listOf(Dib.CHARLA to "Pídeme lo que quieras: «una hora de fiesta», «algo para cenar».", Dib.RULETA to "Si no sabes qué escuchar, gira mi disco.", Dib.TU to "En «Tú» verás lo que escuchas y, a final de año, tu resumen.").withIndex()) Row(Modifier.fillMaxWidth().brota(i, cada = 110), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(blanco(.1f)), contentAlignment = Alignment.Center) { Dibuja(x.first, 21f, p.accent) }
            T(x.second, 15.5f * sk.tk, blanco(.86f), Modifier.weight(1f), lh = 1.4f)
        }
    }
}

