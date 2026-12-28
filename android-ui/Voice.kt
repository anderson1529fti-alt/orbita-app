package __PACKAGE__

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * 5.1 · Fase 3, paso 4: la voz de Nova, de Android.
 *
 * «Háblale» ya no abre la ventana de Google: Órbita escucha ella misma, con el reconocimiento de voz del móvil. Mientras
 * hablas, abajo sale una hoja con Nova, unas ondas que se mueven con tu voz y lo que va entendiendo; al callarte, lo que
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
    /** 9.0 · El recuadro se va («atrás» vuelve a ser de quien era). */
    var seFue: (() -> Unit)? = null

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
        if (!v) seFue?.invoke()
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
        // (lo dicho se ve un momento; un aviso, lo que se tarda en leerlo y darle a «Otra vez»; lo cancelado se va ya)
        val ms = when (code) { "ok" -> 550L; "cancel", "denied", "norec" -> 0L; else -> 7000L }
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

/** 9.0 · La hoja que sale cuando Nova escucha (por encima de todo lo demás): tocar fuera es cancelar. */
@Composable
internal fun EarLayer() {
    val sk = rememberSkin(); val lv = Mov.nivel(); val ms = Mov.ms(lv, 380)
    AnimatedVisibility(Ear.on, enter = fadeIn(tween(Mov.ms(lv, 200))), exit = fadeOut(tween(Mov.ms(lv, 260)))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)).pointerInput(Unit) { detectTapGestures { Ear.cancel() } }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.animateEnterExit(if (lv == 0) EnterTransition.None else slideInVertically(tween(ms, easing = CURVA)) { it }, if (lv == 0) ExitTransition.None else slideOutVertically(tween(ms * 2 / 3)) { it })) { EarCard(sk, lv) }
        }
    }
}

/** Nova, asomada a su hoja: te oye (las ondas de detrás crecen con tu voz) y va escribiendo lo que entiende. */
@Composable
private fun EarCard(sk: Skin, lv: Int) {
    val p = sk.pal; val step = Ear.step; val words = Ear.words; val hay = words.isNotBlank() && step != "fail" && step != "perm"; val ms = Mov.ms(lv, 240)
    val titulo = when (step) { "perm" -> "Necesito tu micrófono"; "fail" -> "No ha podido ser"; "think" -> "Un momento…"; else -> "Te escucho" }
    val sub = when (step) { "perm" -> "Android te va a preguntar. Sin tu permiso no puedo oírte."; "fail" -> Ear.fail; else -> "Habla cuando quieras" }
    val forma = RoundedCornerShape(topStart = (28f * sk.round).dp, topEnd = (28f * sk.round).dp)
    Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = titulo }, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = 62.dp).fillMaxWidth().clip(forma).background(p.panelSolid).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 84.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(if (hay) "" else titulo, Modifier.fillMaxWidth(), { (fadeIn(tween(ms, ms / 3)) togetherWith fadeOut(tween(ms / 2))).using(SizeTransform(false) { _, _ -> tween(ms, easing = CURVA) }) }, Alignment.TopCenter, label = "oido") { t ->
                Column(Modifier.fillMaxWidth().heightIn(min = (58 * sk.tk).dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.Center, Alignment.CenterHorizontally) {
                    // (lo que va entendiendo, en grande; mientras no hay nada, qué hacer)
                    if (t.isEmpty()) T("«${Ear.words}»", 21f * sk.tk, p.fg, Modifier.animateContentSize(tween(ms)), weight = FontWeight.Bold, lh = 1.32f, maxLines = 5, align = TextAlign.Center)
                    else { T(t, 23f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f, align = TextAlign.Center); T(sub, 15.5f * sk.tk, p.muted, Modifier.padding(top = 6.dp), lh = 1.42f, align = TextAlign.Center) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(10.dp)) {
                if (step == "fail") BotonPie(sk, "Otra vez", "oido-otra", Modifier.weight(1.55f), principal = true) { Oido.otra() }
                else if (step != "perm") BotonPie(sk, "Listo", "oido-listo", Modifier.weight(1.55f), principal = step == "ready" || step == "speech", enabled = step == "ready" || step == "speech") { Ear.finish() }
                BotonPie(sk, if (step == "fail") "Cerrar" else "Cancelar", "oido-cancela", Modifier.weight(1f)) { Ear.cancel() }
            }
        }
        Box(Modifier.size(300.dp, 146.dp), contentAlignment = Alignment.Center) { Ondas10(sk, step, Modifier.matchParentSize()); BigAvatar(sk, 84f) }
    }
}

/** Las ondas que le llegan: respiran mientras espera y crecen con lo fuerte que hablas. */
@Composable
private fun Ondas10(sk: Skin, step: String, modifier: Modifier) {
    val p = sk.pal; val oye = step == "ready" || step == "speech"; val lite = Ear.lite
    val voz = animateFloatAsState(if (oye) Ear.level else 0f, tween(if (lite) 0 else 120), label = "voz"); val sale = animateFloatAsState(if (oye) 1f else 0f, tween(260), label = "sale"); val s = pulso(oye && !lite, 1)
    Canvas(modifier) {
        val v = voz.value; val x = sale.value; if (x <= 0f) return@Canvas
        for (i in 0..2) {
            val aire = .5f + .5f * sin(s() * 2.1f - i * .9f); val r = (58 + 17 * i + 5 * aire + v * (16 + 13 * i)) * density
            drawCircle(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), r, alpha = x * (.17f - .045f * i) * (.55f + .3f * aire + .9f * v).coerceAtMost(1.6f))
        }
    }
}
