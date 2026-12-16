package __PACKAGE__

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 8.3 beta 3 · El karaoke: la canción sin su voz y la letra en grande, que se va iluminando.
 *
 * La primera vez con cada canción, Nova le quita la voz en el móvil (con el separador de voces de los remix: si no está,
 * se baja con un toque). Lo va guardando según separa y, en cuanto va lo bastante por delante, empieza a sonar; la
 * próxima vez está al momento (se guardan las últimas [GUARDA]). Mientras suena: la voz guía (sin voz, un poco o toda)
 * y el tono (hasta tres semitonos arriba o abajo, sin cambiar el ritmo). El motor es [NovaKaraoke] (android-player).
 */
internal object Karaoke {
    const val SR = NovaKaraoke.SR
    private const val GUARDA = 5
    private val main = Handler(Looper.getMainLooper())

    var ver by mutableIntStateOf(0); private set
    /** La canción. */
    var id by mutableStateOf(""); private set
    /** "" · "modelo" (falta el separador de voces) · "separando" · "listo" · "error" */
    var estado by mutableStateOf(""); private set
    var err by mutableStateOf(""); private set
    /** Lo separado (0…1). */
    var prog by mutableFloatStateOf(0f); private set
    var sonando by mutableStateOf(false); private set
    /** La canción ha alcanzado a Nova: espera a que separe más. */
    var esperando by mutableStateOf(false); private set
    var acabado by mutableStateOf(false); private set
    /** "no" · "poco" · "toda" */
    var guia by mutableStateOf("no"); private set
    var tono by mutableIntStateOf(0); private set
    var dur = 0.0; private set
    // la letra: "buscando" · "sync" · "plain" · "none"
    var letra by mutableStateOf(""); private set
    var lines: List<Letras.Line> = emptyList(); private set
    var plain = ""; private set

    @Volatile private var gen = 0
    @Volatile private var hechas = 0L
    @Volatile private var fuente: NovaKaraoke.Fuente? = null
    @Volatile private var at: AudioTrack? = null
    @Volatile private var base = 0.0
    @Volatile private var pgen = 0
    @Volatile private var quiere = false      // se ha pedido que suene (o se pone solo en cuanto se pueda)
    @Volatile private var empezado = false
    private var foco: Any? = null
    // (para las pruebas y el diagnóstico)
    @Volatile var sepMs = 0L; @Volatile var sepSecs = 0.0; @Volatile var deCache = false; @Volatile var maxPos = 0.0

    fun usable(t: Track?): Boolean = t != null && !t.net && t.kind != "yt"

    fun dir(): File = File(Store.root.parentFile, "nova-karaoke").also { it.mkdirs() }
    private fun key(src: String, t: Track): String {
        val md = MessageDigest.getInstance("SHA-1").digest("$src|${t.size}|${Voces.FILE}|1".toByteArray())
        return md.take(10).joinToString("") { "%02x".format(it) }
    }

    // ---------------------------------------------------------------- abrir y cerrar
    fun open(t: Track) {
        if (!usable(t)) { Nativo.toast("Esta canción no se puede cantar en karaoke"); return }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de «${t.title}»"); return }
        parar()
        val my = ++gen
        id = t.id; estado = ""; err = ""; prog = 0f; sonando = false; esperando = false; acabado = false; empezado = false; quiere = true
        dur = max(1.0, t.duration); hechas = 0; deCache = false; maxPos = 0.0
        guia = Prefs.str("karaokeGuia", "no").ifEmpty { "no" }; tono = 0
        letra = "buscando"; lines = emptyList(); plain = ""
        ver++
        if (Player.playing) Player.fadePause()
        Ventanas.gone("more")
        Ventanas.open("karaoke")
        cargaLetra(t, my)
        Voces.ensure()
        if (!Voces.ready()) { estado = "modelo"; ver++; return }
        prepara(t, src, my)
    }

    /** Se ha bajado el separador (o se reintenta): a separar. */
    fun sigue() {
        val t = Lib.byId(id) ?: return
        val src = Lib.src(t) ?: return
        if (estado == "separando" || estado == "listo") return
        if (!Voces.ready()) { estado = "modelo"; ver++; return }
        prepara(t, src, gen)
    }

    /** Al cerrar la ventana: para de sonar y de separar (lo separado a medias se tira). */
    fun parar() {
        gen++; pgen++
        quiere = false; sonando = false; esperando = false
        val a = at; at = null
        if (a != null) Thread { try { a.pause(); a.flush() } catch (ignored: Throwable) { }; try { a.release() } catch (ignored: Throwable) { } }.start()
        val f = fuente; fuente = null
        if (f != null) Thread { try { Thread.sleep(300) } catch (ignored: Throwable) { }; f.close() }.start()
        sueltaFoco()
        ver++
    }

    // ---------------------------------------------------------------- la letra
    private fun cargaLetra(t: Track, my: Int) {
        Thread {
            val r = try { Letras.get(t, false) } catch (e: Throwable) { null }
            main.post {
                if (my != gen) return@post
                val shift = Json.d(r?.get("shift"))
                val syn = Json.s(r?.get("synced"))
                if (syn.isNotEmpty()) {
                    lines = Letras.parseLRC(syn).map { Letras.Line(it.t + shift, it.text) }
                    letra = if (lines.size >= 3) "sync" else "none"
                }
                if (letra != "sync") { plain = Json.s(r?.get("plain")).trim(); letra = if (plain.isNotEmpty()) "plain" else "none" }
                ver++
            }
        }.start()
    }

    // ---------------------------------------------------------------- separar
    private fun prepara(t: Track, src: String, my: Int) {
        val d = File(dir(), key(src, t)); d.mkdirs()
        val fi = File(d, "inst.pcm"); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        // ya separada: al momento
        val listo = try { if (ok.isFile) JSONObject(ok.readText()).optLong("frames", 0L) else 0L } catch (e: Throwable) { 0L }
        if (listo > 0 && fi.length() >= listo * 4 && fv.length() >= listo * 2) {
            d.setLastModified(System.currentTimeMillis())
            hechas = listo; dur = listo / SR.toDouble(); prog = 1f; estado = "listo"; deCache = true; ver++
            abreFuente(fi, fv, true)
            if (quiere) empieza(0.0)
            return
        }
        ok.delete()
        estado = "separando"; prog = 0f; ver++
        Thread({
            val act = Nativo.act
            val sp = Voces.separator()
            var dec: NovaAudioEngine.Decoder? = null
            try {
                if (act == null || sp == null) throw IllegalStateException("no se abre el separador de voces")
                dec = NovaAudioIO.AndroidDecoder(act, src)
                val d0 = dec.durationUs() / 1e6
                if (d0 > 1) main.post { if (my == gen) dur = d0 }
                // (la música y la voz se escriben desde ya: se puede leer lo hecho mientras sigue)
                fi.delete(); fv.delete(); fi.createNewFile(); fv.createNewFile()
                main.post { if (my == gen) abreFuente(fi, fv, false) }
                val t0 = System.nanoTime()
                val h = NovaKaraoke.separa(dec, sp, fi, fv) { n, tot ->
                    hechas = n
                    val s = n / SR.toDouble(); val wall = (System.nanoTime() - t0) / 1e9
                    val total = tot / SR.toDouble()
                    main.post {
                        if (my != gen) return@post
                        prog = (s / max(1.0, total)).toFloat().coerceIn(0f, 1f); ver++
                        // en cuanto va lo bastante por delante (con lo que tarda de verdad), empieza a sonar
                        if (!empezado && quiere && wall > 1.0 && s >= NovaKaraoke.puedeEmpezar(total, s, s / wall)) empieza(0.0)
                    }
                    my == gen
                }
                ok.writeText(JSONObject().put("frames", h.frames).put("ms", h.ms).put("voz", h.vozRms).put("musica", h.musRms).toString())
                sepMs = h.ms; sepSecs = h.frames / SR.toDouble()
                main.post {
                    if (my != gen) return@post
                    hechas = h.frames; dur = h.frames / SR.toDouble(); prog = 1f; estado = "listo"; fuente?.acabada(); ver++
                    if (!empezado && quiere) empieza(0.0)
                }
                limpia(d)
            } catch (e: InterruptedException) {
                // (cerrado a medias: lo separado no sirve)
                fi.delete(); fv.delete()
            } catch (e: Throwable) {
                Nativo.note("karaoke: ${e.javaClass.simpleName}: ${e.message}")
                fi.delete(); fv.delete()
                main.post { if (my == gen) { estado = "error"; err = "No he podido quitarle la voz a esta canción."; ver++ } }
            } finally {
                try { dec?.close() } catch (ignored: Throwable) { }
                try { sp?.close() } catch (ignored: Throwable) { }
            }
        }, "nova-karaoke").start()
    }

    /**
     * 8.4 beta 3 · Dónde canta, si ya la has cantado en karaoke: con su voz separada (de verdad, no adivinando por los
     * lados). null si no está separada entera.
     */
    fun vozMapa(t: Track, src: String): FloatArray? {
        val d = File(dir(), key(src, t)); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        if (!ok.isFile || !fv.isFile) return null
        return try {
            val paso = (SR * NovaEscucha.PASO).toInt()
            val db = ArrayList<Double>(); val buf = ByteArray(paso * 2)
            java.io.BufferedInputStream(java.io.FileInputStream(fv), 1 shl 16).use { inp ->
                while (true) {
                    var got = 0
                    while (got < buf.size) { val r = inp.read(buf, got, buf.size - got); if (r <= 0) break; got += r }
                    if (got < buf.size / 2) break
                    var e = 0.0; val m = got / 2
                    for (i in 0 until m) { val v = ((buf[2 * i].toInt() and 0xff) or (buf[2 * i + 1].toInt() shl 8)).toShort() / 32768.0; e += v * v }
                    db.add(10 * log10(e / m + 1e-12))
                }
            }
            NovaEscucha.vozSeparada(db.toDoubleArray())
        } catch (e: Throwable) { null }
    }

    /** 8.4 beta 6 · Una canción separada (su música, estéreo, y su voz, mono) y la fuerza de cada una. */
    class Separada(val inst: File, val voz: File, val frames: Long, val vozRms: Double, val musRms: Double)

    /**
     * 8.4 beta 6 · La música y la voz de t por separado, para el mashup: las del karaoke si ya la cantaste (al momento); si
     * no, se separa ahora (en este hilo: llámalo en uno aparte) y se guarda como las del karaoke, así que luego también
     * se canta al momento. av: lo que lleva (0…1); devuelve false para pararlo. null si no se ha podido.
     */
    fun separada(t: Track, src: String, av: (Float) -> Boolean): Separada? {
        val d = File(dir(), key(src, t)); d.mkdirs()
        val fi = File(d, "inst.pcm"); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        fun lee(): Separada? = try {
            if (!ok.isFile) null else {
                val j = JSONObject(ok.readText()); val n = j.optLong("frames", 0L)
                if (n > 0 && fi.length() >= n * 4 && fv.length() >= n * 2) Separada(fi, fv, n, j.optDouble("voz", 0.0), j.optDouble("musica", 0.0)) else null
            }
        } catch (e: Throwable) { null }
        lee()?.let { d.setLastModified(System.currentTimeMillis()); return it }
        // (si el karaoke la está separando ahora mismo, no se pisan: se espera a que acabe)
        if (estado == "separando" && id == t.id) { var w = 0; while (estado == "separando" && w++ < 1200) { if (!av(prog)) return null; Thread.sleep(500) } ; lee()?.let { return it } }
        ok.delete()
        val sp = Voces.separator() ?: return null
        var dec: NovaAudioEngine.Decoder? = null
        val act = Nativo.act ?: run { try { sp.close() } catch (ignored: Throwable) { }; return null }
        return try {
            dec = NovaAudioIO.AndroidDecoder(act, src)
            fi.delete(); fv.delete()
            var sigue = true
            val h = NovaKaraoke.separa(dec, sp, fi, fv) { n, tot -> sigue = av((n / max(1.0, tot.toDouble())).toFloat().coerceIn(0f, 1f)); sigue }
            if (!sigue) { fi.delete(); fv.delete(); return null }
            ok.writeText(JSONObject().put("frames", h.frames).put("ms", h.ms).put("voz", h.vozRms).put("musica", h.musRms).toString())
            limpia(d)
            Separada(fi, fv, h.frames, h.vozRms, h.musRms)
        } catch (e: Throwable) {
            Nativo.note("mashup: separar «${t.title}»: ${e.javaClass.simpleName}: ${e.message}")
            fi.delete(); fv.delete(); null
        } finally {
            try { dec?.close() } catch (ignored: Throwable) { }
            try { sp.close() } catch (ignored: Throwable) { }
        }
    }

    /** Se guardan las últimas [GUARDA] (y nada a medias). */
    private fun limpia(keep: File) {
        val all = dir().listFiles()?.filter { it.isDirectory && it != keep } ?: return
        val buenas = all.filter { File(it, "ok.json").isFile }.sortedByDescending { it.lastModified() }
        for (x in all) if (!File(x, "ok.json").isFile && System.currentTimeMillis() - x.lastModified() > 3600_000L) x.deleteRecursively()
        for (x in buenas.drop(GUARDA - 1)) x.deleteRecursively()
    }

    private fun abreFuente(fi: File, fv: File, completa: Boolean) {
        val f = try { NovaKaraoke.Fuente(fi, fv) { hechas } } catch (e: Throwable) { null } ?: return
        if (completa) f.acabada()
        f.setGuia(guiaNivel(guia)); f.setTono(tono)
        fuente = f
    }

    // ---------------------------------------------------------------- sonar
    private fun guiaNivel(g: String): Float = when (g) { "poco" -> 0.28f; "toda" -> 1f; else -> 0f }

    private fun empieza(from: Double) {
        val f = fuente ?: return
        empezado = true; quiere = true; acabado = false
        val my = ++pgen
        val old = at; at = null
        if (old != null) try { old.pause(); old.flush(); old.release() } catch (ignored: Throwable) { }
        val sec = from.coerceIn(0.0, max(0.0, dur - 0.5))
        f.seek(sec); base = sec
        val a = try {
            val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val af = AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder().setAudioAttributes(aa).setAudioFormat(af).setBufferSizeInBytes(max(min * 2, SR / 6 * 2 * 4)).setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Throwable) { Nativo.note("karaoke: sin salida de sonido: ${e.message}"); estado = "error"; err = "No he podido poner el sonido."; ver++; return }
        at = a
        pideFoco()
        sonando = true; esperando = false; ver++
        a.play()
        Thread({
            val buf = FloatArray(1024 * 2)
            var parado = false
            while (my == pgen) {
                if (!sonando) {
                    if (!parado) { try { a.pause() } catch (ignored: Throwable) { }; parado = true }
                    try { Thread.sleep(30) } catch (e: InterruptedException) { break }
                    continue
                }
                if (parado) { try { a.play() } catch (ignored: Throwable) { }; parado = false }
                val k = try { f.read(buf, 1024) } catch (e: Throwable) { -1 }
                if (k < 0) {
                    // (al acabar: lo que quedaba en la salida suena y se para)
                    try { Thread.sleep(400) } catch (ignored: InterruptedException) { }
                    main.post { if (my == pgen) { sonando = false; acabado = true; ver++ } }
                    break
                }
                if (k == 0) { if (!esperando) main.post { if (my == pgen) { esperando = true; ver++ } }; try { Thread.sleep(40) } catch (e: InterruptedException) { break }; continue }
                if (esperando) main.post { if (my == pgen) { esperando = false; ver++ } }
                a.write(buf, 0, k * 2, AudioTrack.WRITE_BLOCKING)
            }
        }, "nova-karaoke-suena").start()
    }

    /** Por dónde va (s): lo que ya ha sonado de verdad. */
    fun pos(): Double {
        val a = at ?: return base
        val h = try { a.playbackHeadPosition.toLong() and 0xffffffffL } catch (e: Throwable) { 0L }
        val p = base + h / SR.toDouble()
        if (p > maxPos) maxPos = p
        return p
    }

    fun playPause() {
        if (acabado || (!empezado && fuente != null && hechas > 0)) { empieza(if (acabado) 0.0 else base); return }
        if (!empezado) { quiere = true; return }
        sonando = !sonando
        if (sonando) pideFoco()
        ver++
    }
    /** Ir a un punto (s): no más allá de lo que lleva separado. */
    fun seek(s: Double) {
        if (fuente == null) return
        val lim = if (estado == "listo") dur - 0.5 else max(0.0, hechas / SR.toDouble() - 3.0)
        val was = sonando || !empezado
        empieza(s.coerceIn(0.0, max(0.0, lim)))
        if (!was) { sonando = false; ver++ }
    }
    fun pickGuia(g: String) { guia = g; Prefs.set("karaokeGuia", g); fuente?.setGuia(guiaNivel(g)); ver++ }
    fun pickTono(t: Int) { tono = t.coerceIn(-NovaKaraoke.TONO_MAX, NovaKaraoke.TONO_MAX); fuente?.setTono(tono); ver++ }

    // ---------------------------------------------------------------- el foco del sonido (una llamada, otra app)
    private val alCambiar = AudioManager.OnAudioFocusChangeListener { c ->
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.post { if (sonando) { sonando = false; ver++ } }
    }
    private fun pideFoco() {
        val am = Nativo.act?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val r = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(alCambiar).build()
                am.requestAudioFocus(r); foco = r
            } else {
                @Suppress("DEPRECATION") am.requestAudioFocus(alCambiar, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); foco = alCambiar
            }
        } catch (ignored: Throwable) { }
    }
    private fun sueltaFoco() {
        val am = Nativo.act?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
        val f = foco ?: return; foco = null
        try {
            if (Build.VERSION.SDK_INT >= 26 && f is android.media.AudioFocusRequest) am.abandonAudioFocusRequest(f)
            else @Suppress("DEPRECATION") am.abandonAudioFocus(alCambiar)
        } catch (ignored: Throwable) { }
    }

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "karaokeAbrir" -> { val t = Lib.byId(o.optString("id")) ?: Player.current(); if (t != null) open(t) }
            "karaokePlay" -> playPause()
            "karaokeSeek" -> seek(o.optDouble("s", 0.0))
            "karaokeGuia" -> pickGuia(o.optString("g", "no"))
            "karaokeTono" -> pickTono(o.optInt("t", 0))
            "karaokeCerrar" -> Ventanas.close("karaoke")
            "karaokeBorrar" -> { parar(); dir().deleteRecursively() }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("id", id).put("estado", estado).put("err", err).put("prog", prog.toDouble()).put("sonando", sonando)
        .put("esperando", esperando).put("acabado", acabado).put("empezado", empezado).put("guia", guia).put("tono", tono).put("dur", dur)
        .put("pos", pos()).put("maxPos", maxPos).put("hechas", hechas / SR.toDouble()).put("letra", letra).put("lineas", lines.size)
        .put("deCache", deCache).put("sepMs", sepMs).put("sepSecs", sepSecs).put("abierta", "karaoke" in Ventanas.stack)
        .put("guardadas", dir().listFiles()?.count { File(it, "ok.json").isFile } ?: 0)
}

internal const val I_KARAOKE = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM19 11a7 7 0 0 1-14 0M12 18v3M8 21h8"
private const val K_PLAY = "M7 4.5v15l13-7.5z"
private const val K_PAUSE = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"

private fun fmtK(s: Double): String { if (s.isNaN() || s <= 0) return "0:00"; val r = Math.round(s); return (r / 60).toString() + ":" + (r % 60).toString().padStart(2, '0') }

// ================================================================ la ventana
@Composable
internal fun KaraokeWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Karaoke.ver
    @Suppress("UNUSED_VARIABLE") val vv = Voces.ver
    val t = Lib.byId(Karaoke.id)
    // (el separador recién bajado: a separar)
    LaunchedEffect(Voces.state) { if (Voces.state == "lista" && Karaoke.estado == "modelo") Karaoke.sigue() }
    // por dónde va (cada fotograma, mientras se ve)
    var pos by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(Unit) { while (true) { withFrameNanos { }; pos = Karaoke.pos() } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF06050B)).pointerInput(Unit) { detectTapGestures { } }.semantics { contentDescription = "Karaoke" }) {
        KaraokeFondo(t, maxWidth.value, maxHeight.value)
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = max(18f, Nativo.topInset() + 10f).dp, bottom = max(18f, Bar.inset.toFloat() + 10f).dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // arriba: qué canción y cerrar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(p.grad), contentAlignment = Alignment.Center) { Ico(I_KARAOKE, 21f, p.onAccent, sw = 2.1f) }
                Column(Modifier.weight(1f)) {
                    T("KARAOKE", 11.2f * sk.tk, Color.White.copy(alpha = .62f), family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
                    T(t?.title ?: "", 19f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, maxLines = 1)
                    if (t != null && t.artist.isNotEmpty()) T(t.artist, 13.5f * sk.tk, Color.White.copy(alpha = .62f), maxLines = 1)
                }
                Box(Modifier.spot("kar-cerrar")) { HBtn("Cerrar", sk, kind = 1) { Ventanas.close("karaoke") } }
            }
            // en medio: la letra (o lo que falta para cantar)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    Karaoke.estado == "modelo" -> KaraokeModelo(sk)
                    Karaoke.estado == "error" -> KaraokeAviso(sk, Karaoke.err, "Reintentar") { val tt = Lib.byId(Karaoke.id); if (tt != null) Karaoke.open(tt) }
                    !Karaoke.sonando && !Karaoke.acabado && Karaoke.estado == "separando" && Karaoke.maxPos <= 0.0 -> KaraokeSeparando(sk)
                    else -> KaraokeLetra(sk, pos)
                }
            }
            if (Karaoke.estado == "separando" && Karaoke.maxPos > 0.0)
                T(if (Karaoke.esperando) "Esperando a ${Nova.name()}: aún le está quitando la voz a lo que viene…" else "${Nova.name()} sigue quitándole la voz: ${(Karaoke.prog * 100).roundToInt()} %",
                    12.5f * sk.tk, Color.White.copy(alpha = .6f), Modifier.fillMaxWidth(), align = TextAlign.Center, maxLines = 2)
            KaraokeMandos(sk, pos)
        }
    }
}

/** La portada, muy desenfocada y oscura (o la luz de la app, sin portada). */
@Composable
private fun KaraokeFondo(t: Track?, wDp: Float, hDp: Float) {
    val p = rememberSkin().pal
    val dens = LocalDensity.current.density
    val has = t != null && (t.cover != null || t.thumb != null)
    val big = if (t != null && has) UiState.covers[t.id + "|L"] else null
    if (t != null && has && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    val soft = if (big != null) remember(big, wDp, hDp) { blurredCover(t!!.id + "|karaoke", big, (wDp + 120) * dens, (hDp + 120) * dens, 50f * dens) } else null
    val cm = remember { val m = ColorMatrix(); m.setToSaturation(1.3f); val b = .38f; m.timesAssign(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))); m }
    if (soft != null) Image(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(cm))
    else Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(p.accent.copy(alpha = .35f), Color.Transparent), center = Offset(wDp * dens * .2f, hDp * dens * .15f), radius = wDp * dens)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .25f), Color.Black.copy(alpha = .55f)))))
}

@Composable
private fun KaraokeModelo(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .45f)).padding(18.dp).spot("kar-modelo"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T("Para quitarle la voz a la canción", 18f * sk.tk, Color.White, weight = FontWeight.Bold)
        T("${Nova.name()} necesita su separador de voces: se descarga una vez (${Voces.MB} MB, mejor con wifi) y funciona sin internet. Es el mismo de los remix.",
            14f * sk.tk, Color.White.copy(alpha = .75f))
        when (Voces.state) {
            "bajando", "comprobando" -> {
                Barra(Voces.prog, p.grad)
                T(if (Voces.state == "comprobando") "Comprobando que está entero…" else "Descargando: ${(Voces.prog * 100).roundToInt()} %", 13f * sk.tk, Color.White.copy(alpha = .7f))
            }
            else -> {
                if (Voces.err.isNotEmpty()) T(Voces.err, 13f * sk.tk, p.bad)
                Box(Modifier.spot("kar-bajar")) { HBtn("Descargar (${Voces.MB} MB)", sk, primary = true) { Voces.download() } }
            }
        }
    }
}

@Composable
private fun KaraokeAviso(sk: Skin, text: String, btn: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .45f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T(text, 16f * sk.tk, Color.White, weight = FontWeight.Bold)
        HBtn(btn, sk, primary = true, onClick = onClick)
    }
}

@Composable
private fun KaraokeSeparando(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().spot("kar-separando"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        EqBarras(sk)
        T("${Nova.name()} le está quitando la voz…", 21f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, align = TextAlign.Center)
        Barra(Karaoke.prog, p.grad, Modifier.width(260.dp))
        T("${(Karaoke.prog * 100).roundToInt()} % · Empieza a sonar en cuanto pueda. La próxima vez con esta canción, al momento.",
            13.5f * sk.tk, Color.White.copy(alpha = .7f), align = TextAlign.Center)
    }
}

@Composable
private fun Barra(f: Float, brush: Brush, modifier: Modifier = Modifier.fillMaxWidth()) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .16f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp)).background(brush))
    }
}

/** La letra: el verso de ahora en grande, iluminándose según se canta, y el que viene debajo. */
@Composable
private fun KaraokeLetra(sk: Skin, pos: Double) {
    val p = sk.pal
    when (Karaoke.letra) {
        "buscando" -> T("Buscando la letra…", 16f * sk.tk, Color.White.copy(alpha = .6f), align = TextAlign.Center)
        "none" -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("♪", 46f, Color.White.copy(alpha = .8f))
            T("No tengo la letra de esta canción.", 18f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center)
            T("Suena sin su voz igual. Si tienes la letra, añádela en el reproductor › «Letra» › Editar (con tiempos, va sincronizada).", 13.5f * sk.tk, Color.White.copy(alpha = .7f), align = TextAlign.Center)
        }
        "plain" -> {
            // (sin tiempos: avanza sola, al paso de la canción)
            val sc = rememberScrollState()
            LaunchedEffect(pos.toInt()) { val f = (pos / max(1.0, Karaoke.dur)).coerceIn(0.0, 1.0); sc.animateScrollTo((sc.maxValue * f).roundToInt()) }
            Column(Modifier.fillMaxSize().verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Esta letra no lleva tiempos: avanza sola, más o menos.", 12.5f * sk.tk, Color.White.copy(alpha = .55f), align = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                T(Karaoke.plain, 20f * sk.tk, Color.White, align = TextAlign.Center, lh = 1.6f)
            }
        }
        else -> {
            val ls = Karaoke.lines
            // el verso de ahora (con 0,15 s de adelanto, como en la letra del reproductor)
            var lo = 0; var hi = ls.size - 1; var i = -1
            while (lo <= hi) { val m = (lo + hi) / 2; if (ls[m].t <= pos + 0.15) { i = m; lo = m + 1 } else hi = m - 1 }
            val cur = ls.getOrNull(i)
            val nx = ls.drop(i + 1).firstOrNull { it.text.isNotEmpty() }
            val nxT = ls.getOrNull(i + 1)?.t
            // la cuenta atrás: antes de que entre la voz, si hay un rato sin cantar
            val vacio = cur == null || cur.text.isEmpty()
            val falta = (nx?.t ?: Double.MAX_VALUE) - pos
            val tres = if (vacio && falta in 0.0..3.0 && (nx?.t ?: 0.0) - (cur?.t ?: 0.0) >= 4.0) falta.toInt() + 1 else 0
            Column(Modifier.fillMaxWidth().spot("kar-letra"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val prev = ls.take(max(0, i)).lastOrNull { it.text.isNotEmpty() }
                T(if (!vacio) prev?.text ?: "" else "", 15f * sk.tk, Color.White.copy(alpha = .35f), align = TextAlign.Center, maxLines = 2)
                if (vacio) {
                    if (tres > 0) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (k in 1..3) Box(Modifier.size(14.dp).clip(CircleShape).background(if (k <= tres) p.accent else Color.White.copy(alpha = .18f)))
                    } else T("♪", 40f, Color.White.copy(alpha = .7f))
                } else {
                    // se ilumina de izquierda a derecha en lo que dura el verso (hasta el siguiente, 10 s como mucho)
                    val d = min(10.0, max(0.8, (nxT ?: (cur!!.t + 4)) - cur!!.t))
                    val f = ((pos + 0.15 - cur.t) / d).toFloat().coerceIn(0f, 1f)
                    val on = p.accent; val off = Color.White
                    val brush = Brush.horizontalGradient(0f to on, f to on, (f + 0.0001f).coerceAtMost(1f) to off, 1f to off)
                    T(cur.text, 30f * sk.tk, Color.White, family = sk.display, weight = FontWeight.Black, align = TextAlign.Center, brush = brush, lh = 1.25f, maxLines = 3)
                }
                T(nx?.text ?: "", 19f * sk.tk, Color.White.copy(alpha = .62f), align = TextAlign.Center, maxLines = 2, weight = FontWeight.Bold)
            }
        }
    }
}

/** Abajo: el tiempo, pausa, la voz guía y el tono. */
@Composable
private fun KaraokeMandos(sk: Skin, pos: Double) {
    val p = sk.pal
    val dur = Karaoke.dur
    val listo = if (Karaoke.estado == "listo") 1f else Karaoke.prog
    Column(Modifier.fillMaxWidth().clip(sk.r(20f)).background(Color.Black.copy(alpha = .42f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // la barra del tiempo (lo que aún no está separado, más tenue: hasta ahí no se puede ir)
        var w by remember { mutableFloatStateOf(1f) }
        val f = (pos / max(1.0, dur)).toFloat().coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(26.dp).spot("kar-tiempo")
            .pointerInput(Unit) { detectTapGestures { o -> w = size.width.toFloat(); Karaoke.seek(o.x / w * Karaoke.dur) } }
            .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { }) { c, _ -> w = size.width.toFloat(); Karaoke.seek(c.position.x / w * Karaoke.dur) } },
            contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                val r = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                drawRoundRect(Color.White.copy(alpha = .12f), cornerRadius = r)
                drawRoundRect(Color.White.copy(alpha = .22f), size = size.copy(width = size.width * listo.coerceIn(0f, 1f)), cornerRadius = r)
                drawRoundRect(p.grad, size = size.copy(width = size.width * f), cornerRadius = r)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            T(fmtK(pos), 12f * sk.tk, Color.White.copy(alpha = .6f), Modifier.weight(1f), family = Mono)
            T(fmtK(dur), 12f * sk.tk, Color.White.copy(alpha = .6f), family = Mono)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val puede = Karaoke.estado == "listo" || Karaoke.estado == "separando"
            Box(Modifier.size(58.dp).clip(CircleShape).background(if (puede) p.grad else Brush.linearGradient(listOf(Color.Gray, Color.Gray)))
                .press(0.94f, enabled = puede) { Karaoke.playPause() }.spot("kar-play").semantics { contentDescription = if (Karaoke.sonando) "Pausa" else "Cantar" },
                contentAlignment = Alignment.Center) { Ico(if (Karaoke.sonando) K_PAUSE else K_PLAY, 26f, p.onAccent, fill = true) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T("VOZ GUÍA", 10.5f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, weight = FontWeight.SemiBold, ls = .12f)
                Box(Modifier.spot("kar-guia")) { Seg(listOf("no" to "Sin voz", "poco" to "Un poco", "toda" to "Toda"), Karaoke.guia, sk, padH = 11.dp) { Karaoke.pickGuia(it) } }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T("TONO", 10.5f * sk.tk, Color.White.copy(alpha = .6f), Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, ls = .12f)
            Box(Modifier.spot("kar-tono-menos")) { HBtn("−", sk, kind = 1, enabled = Karaoke.tono > -NovaKaraoke.TONO_MAX) { Karaoke.pickTono(Karaoke.tono - 1) } }
            T(when { Karaoke.tono == 0 -> "El de la canción"; Karaoke.tono > 0 -> "+${Karaoke.tono} (más agudo)"; else -> "${Karaoke.tono} (más grave)" },
                13.5f * sk.tk, Color.White, Modifier.width(150.dp), align = TextAlign.Center, weight = FontWeight.Bold, maxLines = 1)
            Box(Modifier.spot("kar-tono-mas")) { HBtn("+", sk, kind = 1, enabled = Karaoke.tono < NovaKaraoke.TONO_MAX) { Karaoke.pickTono(Karaoke.tono + 1) } }
        }
    }
}
