package __PACKAGE__

import android.content.Context
import android.content.Intent
import android.graphics.BlurMaskFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 5.1 · Fase 3, paso 4: la voz de Nova, de Android.
 *
 * «Háblale» ya no abre la ventana de Google: Órbita escucha ella misma, con el reconocimiento de voz del móvil. Mientras
 * hablas, abajo sale un recuadro con el aro de Nova, que se mueve con tu voz, y lo que va entendiendo; al callarte, lo que
 * has dicho le llega a Nova como siempre. «Listo» termina antes; «Cancelar» (o tocar fuera, o «atrás») no le manda nada.
 * Sin permiso del micrófono, o sin reconocimiento en el móvil, la app usa la ventana de Google de siempre.
 */
internal object Ear {
    // ---- lo que se ve (lo lee Compose)
    var on by mutableStateOf(false)
    /** «perm» (pidiendo permiso), «ready» (esperando a que hables), «speech» (hablando), «think» (pensando), «done», «fail». */
    var step by mutableStateOf("")
    var words by mutableStateOf("")
    var level by mutableFloatStateOf(0f)
    var who by mutableStateOf("Nova")
    var fail by mutableStateOf("")
    var lite by mutableStateOf(false)
    // ---- (para las pruebas)
    @Volatile var sessions = 0
    @Volatile var last = ""
    @Volatile var partials = 0
    @Volatile var levels = 0
    @Volatile var maxLevel = 0f
    @Volatile var permCards = 0

    /** Lo que se le cuenta a la app: lo que va entendiendo, y cómo acabó (lo dicho, las otras formas de entenderlo y un código). */
    var onPartial: ((String) -> Unit)? = null
    var onEnd: ((String, List<String>, String) -> Unit)? = null
    /** La capa donde se dibuja el recuadro (se esconde del todo cuando no escucha). */
    var host: View? = null

    private val main = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    private var gen = 0
    private var ended = true
    private var tries = 0
    private var ctx: Context? = null
    private var lang = "es-ES"
    private var offline = false
    /** Android está preguntando por el micrófono (y desde cuándo). */
    @Volatile var asking = false
    private var askAt = 0L

    val busy: Boolean get() = !ended || step == "perm" || (asking && SystemClock.uptimeMillis() - askAt < 60000)

    /** El recuadro sale ya (mientras Android pide permiso para el micrófono, explica por qué). */
    fun open(who: String, lite: Boolean, perm: Boolean) {
        gen++; ended = true
        this.who = who.ifBlank { "Nova" }; this.lite = lite
        words = ""; fail = ""; level = 0f; step = if (perm) "perm" else "ready"
        if (perm) permCards++
        show(true)
    }

    /**
     * Android va a preguntar por el micrófono. El recuadro que lo explica sale solo si de verdad pregunta: si ya le dijiste
     * dos veces que no, Android contesta al momento sin preguntar, y el recuadro ni se asoma (se va directo a la ventana
     * de Google).
     */
    fun ask(who: String, lite: Boolean) {
        gen++; val g = gen
        ended = true; asking = true; askAt = SystemClock.uptimeMillis()
        main.postDelayed({ if (asking && g == gen) open(who, lite, true) }, 500)
    }

    /** Empieza a escuchar. */
    fun start(ctx: Context, lang: String, offline: Boolean) {
        gen++; val g = gen
        ended = false; tries = 0; sessions++; partials = 0; levels = 0; maxLevel = 0f
        this.ctx = ctx.applicationContext; this.lang = lang; this.offline = offline
        words = ""; fail = ""; level = 0f; step = "ready"
        show(true)
        launch(g)
        after(g, 30000) // (nunca más de medio minuto)
    }

    /** «Listo»: deja de escuchar y se queda con lo dicho. */
    fun finish() {
        if (ended) return
        val g = gen
        step = "think"; level = 0f
        try { sr?.stopListening() } catch (ignored: Throwable) { }
        after(g, 4000)
    }

    /** «Cancelar», tocar fuera o «atrás»: no le llega nada a Nova. */
    fun cancel() {
        if (!ended) { end("", emptyList(), "cancel"); return }
        val wasAsking = asking; asking = false
        if (on) { gen++; step = ""; show(false) } else if (wasAsking) gen++
    }

    /** No hubo permiso (o la app dijo que no): el recuadro se va sin más. */
    fun close() { gen++; ended = true; asking = false; step = ""; show(false) }

    private fun show(v: Boolean) {
        on = v
        val h = host ?: return
        if (v) { h.visibility = View.VISIBLE; return }
        val g = gen
        main.postDelayed({ if (!on && g == gen) h.visibility = View.GONE }, 320)
    }

    // El reconocimiento de voz del móvil se queda el mismo de una vez para otra (soltarlo y pedir otro enseguida hace que
    // Android aún lo esté soltando, y falla); si no se usa en un minuto, se suelta.
    private var attempt = 0
    private var ready = false
    private val idle = Runnable { if (ended) drop() }
    private fun drop() { try { sr?.destroy() } catch (ignored: Throwable) { }; sr = null }

    /** Se cierra la app: deja de escuchar y suelta el reconocimiento de voz. */
    fun release() { main.removeCallbacks(idle); if (!ended) end("", emptyList(), "cancel"); drop(); asking = false; host = null }

    private fun launch(g: Int) {
        val c = ctx ?: return end("", emptyList(), "norec")
        main.removeCallbacks(idle)
        var r = sr
        if (r == null) {
            r = try { SpeechRecognizer.createSpeechRecognizer(c) } catch (t: Throwable) { null } ?: return end("", emptyList(), "norec")
            sr = r
        }
        val a = ++attempt
        ready = false
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.packageName)
        if (offline) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        try { r.setRecognitionListener(listener(g, a)); r.startListening(i) } catch (t: Throwable) { drop(); end("", emptyList(), "norec") }
    }

    /** Una vez más (si estaba ocupado, o se había caído): lo de esta vez ya no cuenta. */
    private fun again(g: Int, fresh: Boolean, ms: Long) {
        tries++; attempt++
        if (fresh) drop() else try { sr?.cancel() } catch (ignored: Throwable) { }
        main.postDelayed({ if (g == gen && !ended) launch(g) }, ms)
    }

    /** Pasado un rato, si aún no ha acabado: con lo que haya entendido (o con nada). */
    private fun after(g: Int, ms: Long) {
        main.postDelayed({ if (g == gen && !ended) { if (words.isNotBlank()) end(words, listOf(words), "ok") else end("", emptyList(), "timeout") } }, ms)
    }

    private fun end(text: String, alts: List<String>, code: String) {
        if (ended) return
        ended = true; gen++
        val g = gen
        try { sr?.cancel() } catch (ignored: Throwable) { }
        main.removeCallbacks(idle); main.postDelayed(idle, 60000)
        last = code; level = 0f
        when (code) {
            "ok" -> { words = text; step = "done" }
            "cancel", "denied", "norec" -> { }
            else -> {
                step = "fail"
                fail = when (code) {
                    "net" -> "No te he entendido: parece que no hay internet."
                    "lang" -> "Sin internet, el móvil necesita el español descargado para entenderte."
                    "audio" -> "El micrófono lo está usando otra cosa."
                    "busy" -> "El reconocimiento de voz está ocupado. Prueba otra vez."
                    else -> "No te he oído bien. Prueba otra vez."
                }
            }
        }
        try { onEnd?.invoke(text, alts, code) } catch (ignored: Throwable) { }
        // (lo dicho se ve un momento; un aviso, algo más; lo cancelado se va ya)
        val ms = when (code) { "ok" -> 550L; "cancel", "denied", "norec" -> 0L; else -> 2400L }
        if (ms == 0L) show(false) else main.postDelayed({ if (g == gen) show(false) }, ms)
    }

    private fun listener(g: Int, a: Int) = object : RecognitionListener {
        fun mine() = g == gen && a == attempt && !ended
        override fun onReadyForSpeech(params: Bundle?) { if (mine()) { ready = true; if (step != "speech") step = "ready" } }
        override fun onBeginningOfSpeech() { if (mine()) step = "speech" }
        override fun onRmsChanged(rmsdB: Float) {
            if (!mine()) return
            levels++
            val v = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            if (v > maxLevel) maxLevel = v
            level = level * 0.45f + v * 0.55f
        }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() { if (mine()) { step = "think"; level = 0f; after(g, 8000) } }
        override fun onError(error: Int) { if (mine()) failed(g, error) }
        override fun onResults(results: Bundle?) {
            if (!mine()) return
            val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            when {
                l.isNotEmpty() -> end(l[0], l, "ok")
                words.isNotBlank() -> end(words, listOf(words), "ok")   // (sin final: lo que iba entendiendo)
                else -> end("", emptyList(), "nomatch")
            }
        }
        override fun onPartialResults(partial: Bundle?) {
            if (!mine()) return
            val t = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (t.isEmpty() || t == words) return
            words = t; partials++
            if (step == "ready") step = "speech"
            try { onPartial?.invoke(t) } catch (ignored: Throwable) { }
        }
        override fun onEvent(eventType: Int, params: Bundle?) { }
    }

    private fun failed(g: Int, error: Int) {
        when {
            // ocupado: una vez más, enseguida
            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && tries < 1 -> again(g, false, 350)
            // se ha caído, o falló antes de empezar siquiera: una vez más, con uno nuevo
            (error == 11 || (error == SpeechRecognizer.ERROR_CLIENT && !ready && words.isBlank())) && tries < 1 -> again(g, true, 800)
            else -> when (error) {
                // no ha oído nada (o nada que entienda): con lo que fuera entendiendo, si algo
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT ->
                    if (words.isNotBlank()) end(words, listOf(words), "ok") else end("", emptyList(), if (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "timeout" else "nomatch")
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, 10 -> end("", emptyList(), "busy")
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> end("", emptyList(), "denied")
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> end("", emptyList(), "net")
                12, 13 -> end("", emptyList(), "lang")
                SpeechRecognizer.ERROR_AUDIO -> end("", emptyList(), "audio")
                else -> end("", emptyList(), "err$error")
            }
        }
    }
}

/** La capa del recuadro que escucha (por encima de todo lo demás). */
@Composable
internal fun EarLayer() {
    val sk = rememberSkin()
    AnimatedVisibility(Ear.on, enter = fadeIn(tween(180)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).pointerInput(Unit) { detectTapGestures { Ear.cancel() } }) {
            AnimatedVisibility(Ear.on, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(260)) { it / 3 }, exit = fadeOut(tween(160))) {
                EarCard(sk)
            }
        }
    }
}

@Composable
private fun EarCard(sk: Skin) {
    val p = sk.pal
    val step = Ear.step
    val words = Ear.words
    val who = Ear.who.uppercase()
    val label = when (step) {
        "perm" -> "PERMISO DEL MICRÓFONO"
        "fail" -> "NO HA PODIDO SER"
        else -> "$who TE ESCUCHA"
    }
    val text = when {
        step == "perm" -> "Para escucharte sin salir de Órbita, Android te va a pedir permiso para usar el micrófono."
        step == "fail" -> Ear.fail
        words.isNotBlank() -> "«$words»"
        step == "think" -> "…"
        else -> "Habla cuando quieras…"
    }
    val dim = words.isBlank() && step != "fail" && step != "perm"
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 14.dp)
            .glowPanel(sk, 22f).pointerInput(Unit) { detectTapGestures { } }
            .semantics { contentDescription = "$label. $text" }
            .padding(18.dp + sk.b),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            EarOrb(sk, step)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(label, 11f * sk.tk, if (step == "fail") p.bad else p.accent, family = Mono, weight = FontWeight.Medium, ls = 0.16f, maxLines = 1)
                T(text, 18f * sk.tk, if (dim) p.muted else p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 4)
            }
        }
        if (step != "done" && step != "fail") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            Btn("Cancelar", sk, small = true) { Ear.cancel() }
            if (step != "perm") Btn("Listo", sk, primary = true, small = true, enabled = step != "think") { Ear.finish() }
        }
    }
}

/** El aro de Nova, que se mueve con tu voz: gira, su halo crece con lo fuerte que hablas y las barras suben y bajan. */
@Composable
private fun EarOrb(sk: Skin, step: String) {
    val p = sk.pal
    val lite = Ear.lite
    val lv by animateFloatAsState(if (step == "speech" || step == "ready") Ear.level else 0f, tween(if (lite) 0 else 110), label = "lv")
    val tr = if (lite) null else rememberInfiniteTransition(label = "ear")
    val spinS = tr?.animateFloat(0f, 360f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "s")
    val waveS = tr?.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "w")
    val lime = Color(0xFFA3E635); val teal = Color(0xFF21D4A8)
    val halo = remember { Paint().also { it.asFrameworkPaint().isAntiAlias = true } }
    // (8.3 · en capas que giran: el aro —120 tramos— se pinta una vez y el móvil solo lo gira; el halo se vuelve a pintar
    //  solo cuando cambia tu voz; encima, el centro y las barras)
    val giro: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = { rotationZ = (spinS?.value ?: 0f) - 50f }
    Box(Modifier.size(66.dp)) {
        // el halo: una luz de cada color del aro, a su lado, difuminadas una a una (un degradado circular difuminado
        // deja una raya fina donde empieza y acaba), girando y creciendo con tu voz
        Canvas(Modifier.matchParentSize().graphicsLayer(giro)) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val rr = (size.width / 2 + 8.dp.toPx()) * (1f + 0.3f * lv)
            val al = if (step == "fail") 0.35f else 0.45f + 0.55f * lv
            drawIntoCanvas { cv ->
                if (halo.asFrameworkPaint().maskFilter == null) halo.asFrameworkPaint().maskFilter = BlurMaskFilter(17.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                val cols = listOf(lime, p.accent, p.accent2, teal)
                for (k in cols.indices) {
                    val ang = k * PI / 2.0
                    halo.color = cols[k].copy(alpha = (al * 0.85f).coerceIn(0f, 1f))
                    cv.drawCircle(Offset(ctr.x + (cos(ang) * rr * 0.3).toFloat(), ctr.y + (sin(ang) * rr * 0.3).toFloat()), rr * 0.8f, halo)
                }
            }
        }
        // el aro, en tramos de color que se solapan un poco (un degradado circular deja una rayita donde empieza y acaba)
        Canvas(Modifier.matchParentSize().graphicsLayer(giro)) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val ringCols = listOf(lime, p.accent, p.accent2, teal, lime)
            val segs = 120
            val sw = 6.dp.toPx(); val rm = size.width / 2 - sw / 2
            for (i in 0 until segs) {
                val pos = i * 4f / segs
                val k = pos.toInt().coerceAtMost(3)
                drawArc(lerp(ringCols[k], ringCols[k + 1], pos - k), i * 360f / segs - 0.5f, 360f / segs + 1f, false,
                    Offset(ctr.x - rm, ctr.y - rm), Size(rm * 2, rm * 2), style = Stroke(sw))
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val wave = waveS?.value ?: 0f
            val ctr = Offset(size.width / 2, size.height / 2)
            drawCircle(Brush.radialGradient(0f to Color(0xFF2A1F45), 0.7f to Color(0xFF0B0814), 1f to Color(0xFF0B0814),
                center = Offset(4.dp.toPx() + 58.dp.toPx() * 0.35f, 4.dp.toPx() + 58.dp.toPx() * 0.30f), radius = 58.dp.toPx() * 0.72f), 29.dp.toPx(), ctr)
            // las barras: con tu voz (al pensar, una ola tranquila)
            val hs = floatArrayOf(8f, 16f, 22f, 14f, 8f)
            val w = 4.dp.toPx(); val g = 3.dp.toPx()
            var x = ctr.x - (5 * w + 4 * g) / 2
            for (i in 0 until 5) {
                val hh = when (step) {
                    "think" -> 6f + 10f * (0.5f + 0.5f * sin((wave + i * 0.18f) * 2f * PI.toFloat()))
                    "speech", "ready" -> 5f + (hs[i] - 3f) * (0.25f + 0.75f * lv) * (0.85f + 0.15f * cos((wave + i * 0.23f) * 2f * PI.toFloat()))
                    else -> hs[i] * 0.6f
                }
                val hp = hh.dp.toPx()
                drawRoundRect(if (step == "speech" && lv > 0.08f) p.accent else p.fg, Offset(x, ctr.y - hp / 2), Size(w, hp), CornerRadius(2.dp.toPx() * sk.round))
                x += w + g
            }
        }
    }
}
