package __PACKAGE__

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.nio.ByteOrder
import kotlin.math.min

/**
 * 8.4 beta 10 · «Grabarme» en el karaoke: tu actuación (tu voz, tal cual, con la música que sonaba), para escucharla y
 * guardarla en tu música. Sin eco, sin reverb, sin efectos. La grabación y la mezcla son de [NovaToma] (android-player).
 */
internal object Actuacion {
    private val main = Handler(Looper.getMainLooper())
    var ver by mutableIntStateOf(0); private set
    /** "" · "grabando" · "mezclando" · "lista" · "corta" (casi no te oyó) · "error" · "guardada" */
    var estado by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var oyendo by mutableStateOf(false); private set
    var titulo = ""; private set
    @Volatile private var toma: NovaToma? = null
    @Volatile private var gen = 0
    private var hecha: File? = null
    private var deId = ""; private var durS = 0.0
    private var mp: MediaPlayer? = null
    // (para las pruebas y el diagnóstico)
    @Volatile var ultSeg = 0.0; @Volatile var ultGan = 0f; @Volatile var ultMs = 0L; @Volatile var ultErr = ""; @Volatile var ultBytes = 0L; @Volatile var guardadaId = ""

    fun dir(): File = File(Store.root.parentFile, "nova-actuaciones").also { it.mkdirs() }
    private fun archivoToma() = File(dir(), "toma.pcm")

    /** Empezar a grabar (desde el principio de la canción o desde donde vaya). */
    fun graba() {
        descarta()
        try { toma = NovaToma(archivoToma()); estado = "grabando"; ver++ } catch (e: Throwable) { Nativo.note("actuación: ${e.message}"); toma = null }
    }
    fun grabando(): Boolean = toma != null
    /** Lo del micrófono (desde su hilo): k muestras a 16 kHz que acaban en el segundo fin de la canción. */
    fun escribe(x: FloatArray, k: Int, fin: Double) { try { toma?.escribe(x, k, fin) } catch (ignored: Throwable) { } }

    /** Lo grabado y lo hecho sin guardar, fuera (al cerrar el karaoke, al volver a empezar o al quitar «Grabarme»). */
    fun descarta() {
        gen++
        toma?.close(); toma = null
        para()
        hecha?.delete(); hecha = null
        archivoToma().delete()
        if (estado != "") { estado = ""; ver++ }
    }

    /**
     * Al acabar la canción: tu voz con la música (en su tono, sin voz guía), adelantada lo que tarda el micrófono, y a
     * m4a (en su hilo).
     */
    fun acaba(t: Track, inst: File, voz: File, tramas: Long, tono: Int, retraso: Double) {
        val tm = toma ?: return
        toma = null; tm.close()
        val seg = tm.segundos(); ultSeg = seg
        if (seg < 5) { archivoToma().delete(); estado = "corta"; ver++; return }
        val my = ++gen
        deId = t.id; titulo = t.title; durS = tramas / Karaoke.SR.toDouble()
        estado = "mezclando"; prog = 0f; ver++
        Thread({
            val t0 = System.currentTimeMillis()
            var f: NovaKaraoke.Fuente? = null
            val out = File(dir(), "actuacion-${System.currentTimeMillis()}.m4a")
            try {
                val v = NovaToma.lee(archivoToma())
                val g = NovaToma.ganancia(v, NovaToma.rmsMusica(inst, tramas), NovaToma.rmsVoz(voz, tramas))
                ultGan = g
                val fu = NovaKaraoke.Fuente(inst, voz) { tramas }; f = fu
                fu.acabada(); fu.setGuia(0f); fu.setTono(tono)
                val mz = NovaToma.Mezcla(fu, v, g, retraso, tramas)
                aac(mz, out, { my != gen }) { p -> main.post { if (my == gen) prog = p } }
                ultMs = System.currentTimeMillis() - t0; ultBytes = out.length()
                Nativo.note("actuación: ${"%.0f".format(seg)} s de voz, ×${"%.1f".format(g)}, retraso ${"%.2f".format(retraso)} s, en ${ultMs / 1000} s")
                main.post { if (my == gen) { hecha = out; estado = "lista"; prog = 1f; ver++ } else out.delete() }
            } catch (e: InterruptedException) {
                out.delete()
            } catch (e: Throwable) {
                out.delete(); ultErr = "${e.javaClass.simpleName}: ${e.message}"
                Nativo.note("actuación: $ultErr")
                main.post { if (my == gen) { estado = "error"; ver++ } }
            } finally {
                f?.close(); archivoToma().delete()
            }
        }, "orbita-actuacion").start()
    }

    /** Escucharla (o parar). */
    fun escucha() {
        if (oyendo) { para(); return }
        val f = hecha?.takeIf { it.isFile } ?: guardadaFile() ?: return
        try {
            val p = MediaPlayer(); p.setDataSource(f.absolutePath); p.prepare()
            p.setOnCompletionListener { para() }
            p.start(); mp = p; oyendo = true; ver++
        } catch (e: Throwable) { Nativo.toast("No he podido ponerla") }
    }
    /** 8.4 beta 14 · Escuchar solo un trozo (de desde a hasta, en segundos de la canción): tu mejor momento. */
    fun escuchaTrozo(desde: Double, hasta: Double) {
        para()
        val f = hecha?.takeIf { it.isFile } ?: guardadaFile() ?: return
        try {
            val p = MediaPlayer(); p.setDataSource(f.absolutePath); p.prepare()
            p.seekTo((desde * 1000).toInt().coerceAtLeast(0))
            p.setOnCompletionListener { para() }
            p.start(); mp = p; oyendo = true; ver++
            val my = ++trozo
            main.postDelayed({ if (my == trozo && mp === p) para() }, ((hasta - desde) * 1000).toLong().coerceIn(500L, 20000L))
        } catch (e: Throwable) { Nativo.toast("No he podido ponerla") }
    }
    private var trozo = 0
    fun para() {
        val p = mp; mp = null
        if (p != null) try { p.stop(); p.release() } catch (ignored: Throwable) { }
        if (oyendo) { oyendo = false; ver++ }
    }
    private fun guardadaFile(): File? {
        val t = Lib.byId(guardadaId) ?: return null
        return Json.obj(Json.parseOr(Store.rec("audio", t.id), null))?.let { Store.file(Json.s(it["\$blob"])) }?.takeIf { it.isFile }
    }

    /** A tu música: «Título (mi versión)», en el álbum «Mis actuaciones», con la portada de la canción. */
    fun guarda() {
        val f = hecha?.takeIf { it.isFile } ?: return
        para()
        val t = Lib.byId(deId)
        val id = "t" + java.lang.Long.toString(System.currentTimeMillis(), 36) + "ka"
        val rel = Store.blobPath("audio", id, "")
        val dst = Store.file(rel); dst.parentFile?.mkdirs()
        if (!f.renameTo(dst)) { f.copyTo(dst, overwrite = true); f.delete() }
        hecha = null
        val n = Track(id)
        n.title = "$titulo (mi versión)"; n.artist = t?.artist?.ifEmpty { null } ?: "Karaoke"; n.album = "Mis actuaciones"; n.genre = "Karaoke"
        n.duration = durS; n.addedAt = System.currentTimeMillis().toDouble()
        n.size = dst.length(); n.codec = "M4A"; n.srcKey = "remix|$id"
        try { val c = t?.let { Lib.coverFile(it) }; if (c != null && c.isFile) Biblio.setCover(n, c.readBytes()) } catch (ignored: Throwable) { }
        Store.putRec("audio", id, Json.str(mapOf("\$blob" to rel, "type" to "audio/mp4", "size" to n.size, "name" to "${n.title}.m4a", "lastModified" to System.currentTimeMillis())))
        Lib.save(n)
        synchronized(Lib) { Lib.add(n) }
        guardadaId = id; estado = "guardada"; ver++
        Nativo.libraryChanged()
        Ver.bump()
        Nativo.toast("Guardada en tu música, en «Mis actuaciones»")
        Nativo.haptic(longArrayOf(0, 12))
    }

    /** A m4a (AAC, 192 kbps, estéreo, 44,1 kHz). */
    private fun aac(r: NovaToma.Mezcla, out: File, parar: () -> Boolean, onProg: (Float) -> Unit) {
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
                if (parar()) throw InterruptedException()
                if (!inDone) {
                    val ii = enc.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = enc.getInputBuffer(ii)!!; ib.clear()
                        val cap = ib.capacity() / 4
                        var put = 0
                        val sb = ib.order(ByteOrder.nativeOrder()).asShortBuffer()
                        while (put < cap) {
                            if (pend == 0) { val k = r.read(buf, min(2048, cap - put)); if (k < 0) { inDone = true; break }; pend = k; pendAt = 0; if (k == 0) continue }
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
            "actuacionGuardar" -> guarda()
            "actuacionDescartar" -> descarta()
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("estado", estado).put("prog", prog.toDouble()).put("oyendo", oyendo).put("grabando", toma != null)
        .put("seg", ultSeg).put("ganancia", ultGan.toDouble()).put("ms", ultMs).put("bytes", ultBytes).put("err", ultErr).put("guardada", guardadaId)
        .put("grabado", toma?.segundos() ?: 0.0)
}
