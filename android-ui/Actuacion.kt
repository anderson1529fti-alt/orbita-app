package __PACKAGE__

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * 8.4 beta 10 · «Grabarme» en el karaoke: tu actuación (tu voz, tal cual, con la música que sonaba). Sin eco, sin reverb, sin
 * efectos. La grabación y la mezcla son de [NovaToma] (android-player).
 * 9.0 · Al acabar la canción se guarda sola en tu música, en «Mis actuaciones» («Tus grabaciones», en el apartado de Karaoke). Cada
 * una va por su cuenta: se sigue haciendo aunque cierres el karaoke o ya estés cantando otra.
 */
internal object Actuacion {
    /** Una actuación acabada: de qué canción es, tu nota (-1: sin nota) y, cuando ya está guardada, cuál es en tu música. */
    class Una(val de: Track, val dur: Double, val toma: File) { var nota = -1; var id = "" }

    private val main = Handler(Looper.getMainLooper())
    var ver by mutableIntStateOf(0); private set
    /** Cómo va la de ahora: "" · "grabando" · "mezclando" · "guardada" · "corta" (casi no te has grabado) · "error" */
    var estado by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var oyendo by mutableStateOf(false); private set
    /** La última que has acabado (la que se enseña con tu nota). */
    @Volatile var ultima: Una? = null; private set
    @Volatile private var toma: NovaToma? = null
    private var archivo: File? = null
    /** Las que se están mezclando ahora. */
    private var haciendo = 0
    private var mp: MediaPlayer? = null; private var de = 0.0; private var a = 0.0
    // (para las pruebas y el diagnóstico)
    @Volatile var ultSeg = 0.0; @Volatile var ultGan = 0f; @Volatile var ultMs = 0L; @Volatile var ultErr = ""; @Volatile var ultBytes = 0L; @Volatile var guardadaId = ""

    fun dir(): File = File(Store.root.parentFile, "nova-actuaciones").also { it.mkdirs() }

    /** Empezar a grabar (desde el principio de la canción o desde donde vaya). */
    fun graba() {
        descarta()
        // (lo que quedara a medias de una vez que se cerró la app de golpe)
        if (haciendo == 0) dir().listFiles()?.forEach { it.delete() }
        val f = File(dir(), "toma-${System.currentTimeMillis()}.pcm")
        try { toma = NovaToma(f); archivo = f; estado = "grabando"; ver++ } catch (e: Throwable) { Nativo.note("actuación: ${e.message}"); toma = null }
    }
    fun grabando(): Boolean = toma != null
    /** Lo del micrófono (desde su hilo): k muestras a 16 kHz que acaban en el segundo fin de la canción. */
    fun escribe(x: FloatArray, k: Int, fin: Double) { try { toma?.escribe(x, k, fin) } catch (ignored: Throwable) { } }

    /** Lo que se estaba grabando, fuera (al cerrar el karaoke, al volver a empezar o al quitar «Grabarme»). Las acabadas no se tocan. */
    fun descarta() {
        toma?.close(); toma = null
        archivo?.delete(); archivo = null
        para()
        ultima = null
        if (estado != "") { estado = ""; ver++ }
    }

    /**
     * Al acabar la canción: tu voz con la música (en su tono, sin voz guía), adelantada lo que tarda el micrófono, a m4a y a tu
     * música (en su hilo). null si no se guarda: no se estaba grabando o es solo un trocito.
     */
    fun acaba(t: Track, inst: File, voz: File, tramas: Long, tono: Int, retraso: Double): Una? {
        val tm = toma ?: return null; val f = archivo ?: return null
        toma = null; archivo = null; tm.close()
        val seg = tm.segundos(); ultSeg = seg
        val dur = tramas / Karaoke.SR.toDouble()
        if (seg < min(20.0, dur * .4)) { f.delete(); estado = "corta"; ver++; return null }
        val u = Una(t, dur, f); ultima = u; haciendo++
        estado = "mezclando"; prog = 0f; ver++
        Thread({
            val t0 = System.currentTimeMillis()
            var fu: NovaKaraoke.Fuente? = null
            val out = File(dir(), "actuacion-$t0.m4a")
            var n: Track? = null
            try {
                val v = NovaToma.lee(f)
                val g = NovaToma.ganancia(v, NovaToma.rmsMusica(inst, tramas), NovaToma.rmsVoz(voz, tramas))
                ultGan = g
                val m = NovaKaraoke.Fuente(inst, voz) { tramas }; fu = m
                m.acabada(); m.setGuia(0f); m.setTono(tono)
                val onda = Silueta(tramas)
                // (si ya estás con otra, sin prisa: que no le quite sitio a lo que suena)
                var prisa = true
                aac(NovaToma.Mezcla(m, v, g, retraso, tramas), out, onda) { p ->
                    if (prisa && ultima !== u) { prisa = false; try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) } catch (ignored: Throwable) { } }
                    main.post { if (ultima === u) prog = p }
                }
                ultMs = System.currentTimeMillis() - t0; ultBytes = out.length()
                n = alta(u, out, onda.valores())
                Nativo.note("actuación: ${"%.0f".format(seg)} s de voz, ×${"%.1f".format(g)}, retraso ${"%.2f".format(retraso)} s, en ${ultMs / 1000} s")
            } catch (e: Throwable) {
                ultErr = "${e.javaClass.simpleName}: ${e.message}"
                Nativo.note("actuación: $ultErr")
            } finally {
                fu?.close(); f.delete(); out.delete()
            }
            main.post { haciendo--; hecha(u, n) }
        }, "orbita-actuacion").start()
        return u
    }

    /** A tu música: «Título (mi versión)», en el álbum «Mis actuaciones», con la portada de la canción y su dibujo. */
    private fun alta(u: Una, f: File, onda: List<Int>): Track {
        val t = u.de
        val id = "t" + java.lang.Long.toString(System.currentTimeMillis(), 36) + "ka"
        val rel = Store.blobPath("audio", id, "")
        val dst = Store.file(rel); dst.parentFile?.mkdirs()
        if (!f.renameTo(dst)) { f.copyTo(dst, overwrite = true); f.delete() }
        val n = Track(id)
        n.title = "${t.title} (mi versión)"; n.artist = t.artist.ifEmpty { "Karaoke" }; n.album = Canta.ALBUM; n.genre = "Karaoke"
        n.duration = u.dur; n.addedAt = System.currentTimeMillis().toDouble()
        n.size = dst.length(); n.codec = "M4A"; n.srcKey = "remix|$id"
        n.extra["onda"] = onda; n.extra["karNota"] = u.nota
        try { val c = Lib.coverFile(t); if (c != null && c.isFile) Biblio.setCover(n, c.readBytes()) } catch (ignored: Throwable) { }
        Store.putRec("audio", id, Json.str(mapOf("\$blob" to rel, "type" to "audio/mp4", "size" to n.size, "name" to "${n.title}.m4a", "lastModified" to System.currentTimeMillis())))
        Lib.save(n)
        synchronized(Lib) { Lib.add(n) }
        return n
    }
    /** Ya está (o no ha podido ser). */
    private fun hecha(u: Una, n: Track?) {
        if (n != null) {
            u.id = n.id; guardadaId = n.id
            if (Json.d(n.extra["karNota"], -1.0).toInt() != u.nota) { n.extra["karNota"] = u.nota; Lib.save(n) }
            Nativo.libraryChanged(); Canta.refresca(); Ver.bump()
            // (9.0 · si estás viendo cómo te ha ido, lo dice ahí mismo: el aviso solo taparía a Nova)
            val loVe = ultima === u && Karaoke.acabado && (!Karaoke.nota || Karaoke.mejorMomento == null) && ("karaoke" in Ventanas.stack || UiState.screen == "karaoke")
            if (!loVe) Nativo.toast("Tu versión, guardada en «Tus grabaciones»")
            Nativo.haptic(longArrayOf(0, 12))
        } else Nativo.toast("No he podido guardar tu grabación de «${u.de.title}»")
        if (ultima === u) { estado = if (n != null) "guardada" else "error"; prog = 1f; ver++ }
    }
    /** Tu nota en esa actuación (puede llegar antes o después de que esté guardada). */
    fun puntua(u: Una, nota: Int) {
        u.nota = nota
        val n = Lib.byId(u.id) ?: return
        n.extra["karNota"] = nota; Lib.save(n); Canta.refresca()
    }

    /** Escucharla entera (o parar). */
    fun escucha() { if (oyendo) para() else pon(0.0, ultima?.dur ?: 0.0) }
    /** 8.4 beta 14 · Escuchar solo un trozo (de desde a hasta, en segundos de la canción): tu mejor momento. */
    fun escuchaTrozo(desde: Double, hasta: Double) { if (oyendo) para() else pon(desde.coerceAtLeast(0.0), hasta) }
    private fun pon(desde: Double, hasta: Double) {
        val f = guardada() ?: return
        try {
            val p = MediaPlayer(); p.setDataSource(f.absolutePath); p.prepare()
            if (desde > 0) p.seekTo((desde * 1000).toInt())
            p.setOnCompletionListener { para() }
            p.start(); mp = p; de = desde; a = hasta; oyendo = true; ver++
            if (hasta < (ultima?.dur ?: 0.0) - .5) { val my = ++trozo; main.postDelayed({ if (my == trozo && mp === p) para() }, ((hasta - desde) * 1000).toLong().coerceIn(500L, 20000L)) }
        } catch (e: Throwable) { Nativo.toast("No he podido ponerla") }
    }
    private var trozo = 0
    fun para() {
        val p = mp; mp = null; trozo++
        if (p != null) try { p.stop(); p.release() } catch (ignored: Throwable) { }
        if (oyendo) { oyendo = false; ver++ }
    }
    /** Lo que lleva lo que estás escuchando (0…1). */
    fun lleva(): Float { val p = mp ?: return 0f; return try { ((p.currentPosition / 1000.0 - de) / max(.1, a - de)).toFloat().coerceIn(0f, 1f) } catch (e: Throwable) { 0f } }
    private fun guardada(): File? {
        val id = ultima?.id?.ifEmpty { null } ?: return null
        return Json.obj(Json.parseOr(Store.rec("audio", id), null))?.let { Store.file(Json.s(it["\$blob"])) }?.takeIf { it.isFile }
    }
    /** La última, fuera de tu música. */
    fun borra() {
        val u = ultima ?: return; para()
        if (u.id.isNotEmpty()) { Biblio.delete(u.id); Canta.refresca() }
        ultima = null; estado = ""; ver++
    }

    /** A m4a (AAC, 192 kbps, estéreo, 44,1 kHz). */
    private fun aac(r: NovaToma.Mezcla, out: File, onda: Silueta, onProg: (Float) -> Unit) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Karaoke.SR, 2)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000)
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1; var started = false
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
            val info = MediaCodec.BufferInfo()
            val buf = FloatArray(2048 * 2)
            var frames = 0L; var inDone = false; var outDone = false; var lastP = -1
            var pend = 0; var pendAt = 0
            val q16 = NovaMaster.Q16()
            while (!outDone) {
                if (!inDone) {
                    val ii = enc.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = enc.getInputBuffer(ii)!!; ib.clear()
                        val cap = ib.capacity() / 4
                        var put = 0
                        val sb = ib.order(ByteOrder.nativeOrder()).asShortBuffer()
                        while (put < cap) {
                            if (pend == 0) { val k = r.read(buf, min(2048, cap - put)); if (k < 0) { inDone = true; break }; onda.mas(buf, k); pend = k; pendAt = 0; if (k == 0) continue }
                            val k = min(pend, cap - put)
                            for (i in 0 until k * 2) sb.put(q16.q(buf[pendAt * 2 + i].toDouble()))
                            pend -= k; pendAt += k; put += k
                        }
                        val us = frames * 1_000_000L / Karaoke.SR
                        frames += put
                        enc.queueInputBuffer(ii, 0, put * 4, us, if (inDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        val pr = (r.avance() * 100).toInt(); if (pr != lastP) { lastP = pr; onProg(r.avance().toFloat()) }
                    }
                }
                val oi = enc.dequeueOutputBuffer(info, 5000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.outputFormat); mux.start(); started = true }
                else if (oi >= 0) {
                    val ob = enc.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) { ob.position(info.offset); ob.limit(info.offset + info.size); mux.writeSampleData(track, ob, info) }
                    enc.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            try { enc.stop() } catch (ignored: Throwable) { }
            try { enc.release() } catch (ignored: Throwable) { }
            try { if (started) mux.stop() } catch (ignored: Throwable) { }
            try { mux.release() } catch (ignored: Throwable) { }
        }
    }

    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "actuacionEscuchar" -> escucha()
            "actuacionBorrar" -> borra()
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("estado", estado).put("prog", prog.toDouble()).put("oyendo", oyendo).put("grabando", toma != null)
        .put("seg", ultSeg).put("ganancia", ultGan.toDouble()).put("ms", ultMs).put("bytes", ultBytes).put("err", ultErr).put("guardada", guardadaId)
        .put("grabado", toma?.segundos() ?: 0.0)
}
