package __PACKAGE__

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Fase 4, parte 2 · Lo que se sabe de cada canción ([Analisis]): se lee lo guardado o se analiza (la canción se
 * descodifica aquí, a 11 025 Hz como la web, en un hilo aparte y sin prisa), y se guarda igual que lo guardaba la web.
 */
object Analizador {
    private val cache = ConcurrentHashMap<String, Mezcla.Ana>()
    private val missing = ConcurrentHashMap.newKeySet<String>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "orbita-analisis").apply { priority = Thread.MIN_PRIORITY } }
    private val main = Handler(Looper.getMainLooper())
    const val SR = 11025

    /** El análisis guardado de una canción (o null si no lo hay o es de otra versión del archivo). */
    fun get(t: Track?): Mezcla.Ana? {
        if (t == null || t.net) return null
        cache[t.id]?.let { return it }
        if (t.id in missing) return null
        return lee(t, try { Store.rec("analysis", t.id) } catch (e: Throwable) { null })
    }
    private fun lee(t: Track, v: String?): Mezcla.Ana? {
        val m = Json.obj(Json.parseOr(v, null))
        if (m != null && Json.l(m["v"]).toInt() == Analisis.V && (t.size == 0L || Json.l(m["size"]) == 0L || Json.l(m["size"]) == t.size)) return Mezcla.Ana(m).also { cache[t.id] = it }
        missing.add(t.id)
        return null
    }
    /** 9.0 beta 2 · Lo que se sabe de todas, leído de antemano y sin prisa: así la ruleta y la radio no lo leen todo de golpe, con la pantalla esperando. */
    fun prepara() { exec.execute {
        try {
            var k: String? = null
            while (true) {
                val r = Store.recs("analysis", k, 100); if (r.isEmpty()) break
                for ((id, v) in r) { if (cache.containsKey(id)) continue; Lib.byId(id)?.let { lee(it, v) } }
                k = r.last().first
            }
        } catch (e: Throwable) { Nativo.note("análisis guardados: ${e.message}") }
    } }
    /** Si ya se ha escuchado (y se sabe sin tener que leerlo). */
    fun sabe(id: String): Boolean = cache.containsKey(id)

    fun busy(id: String): Boolean = id in pending
    /** Si su análisis es de antes de la 9.0 beta 2 (sin dónde canta, dónde acaba lo fuerte ni la forma de su sonido): se vuelve a escuchar. */
    fun viejo(t: Track?): Boolean = get(t)?.alDia == false
    /** 9.0 beta 2 · Lo que sabe para oír si alguien canta (res/raw/nova_canta.bin); se abre la primera vez. */
    @Volatile private var red: NovaEscucha.Red? = null
    private fun red(): NovaEscucha.Red? = red ?: try { Nativo.act?.resources?.openRawResource(R.raw.nova_canta)?.use { NovaEscucha.Red(it) }?.also { red = it } } catch (e: Throwable) { Nativo.note("voces: ${e.message}"); null }
    /** 9.0 beta 2 · Dónde canta (décimas de segundo: empieza, acaba, empieza…; vacío, no canta): si su voz ya está separada en el karaoke, con ella; si no, escuchando. null: no se sabe. */
    fun canta(t: Track, src: String, l: FloatArray, r: FloatArray?): IntArray? = try { Karaoke.vozMapa(t, src)?.let { NovaEscucha.deMapa(it) } ?: red()?.let { NovaEscucha.canta(it, l, r, SR) } } catch (e: Throwable) { Nativo.note("voces de ${t.title}: ${e.message}"); null }
    /** Cuando termine lo que está analizando ahora (en el hilo de la pantalla). */
    fun after(cb: () -> Unit) { exec.execute { main.post(cb) } }

    /** «scheduleAnalysis»: la analiza si hace falta (las de más de 15 minutos, no) y avisa al acabar. */
    fun schedule(t: Track, done: (() -> Unit)? = null) {
        // (las de antes se vuelven a escuchar: mientras, vale la de antes)
        if (t.net || t.duration > 900 || (get(t) != null && !viejo(t)) || !pending.add(t.id)) return
        exec.execute {
            try {
                val src = Lib.src(t)
                if (src != null && (t.size == 0L || t.size <= 80_000_000L)) {
                    val pcm = decode(src)
                    if (pcm != null) {
                        val res = Analisis.analyze(pcm.first, pcm.second, SR)
                        res["v"] = Analisis.V; res["id"] = t.id; res["size"] = if (t.size > 0) t.size else 0L; res["e90"] = 1
                        canta(t, src, pcm.first, pcm.second)?.let { res["voz"] = it.toList() }
                        Store.putRec("analysis", t.id, Json.str(res))
                        cache[t.id] = Mezcla.Ana(res); missing.remove(t.id)
                        Nativo.note("análisis: ${t.title} · ${res["bpm"]} BPM")
                        if (done != null) main.post(done)
                    }
                }
            } catch (e: Throwable) { Nativo.note("análisis de ${t.title}: ${e.message}") }
            pending.remove(t.id)
        }
    }

    /** La canción en muestras a 11 025 Hz (uno o dos canales), como la descodifica la web para analizarla. */
    fun decode(src: String, minSec: Double = 1.0): Pair<FloatArray, FloatArray?>? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val ctx = Nativo.act ?: return null
            if (src.startsWith("content:") || src.startsWith("file:")) ex.setDataSource(ctx, Uri.parse(src), null) else ex.setDataSource(src)
            var tr = -1; var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) { val f = ex.getTrackFormat(i); if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { tr = i; fmt = f; break } }
            if (tr < 0 || fmt == null) return null
            ex.selectTrack(tr)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            var inRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
            if (durUs > 900_000_000L) return null
            val c = MediaCodec.createDecoderByType(mime); codec = c
            c.configure(fmt, null, null, 0); c.start()
            val cap = ((if (durUs > 0) durUs / 1e6 else 600.0) * SR).toInt() + SR
            var L = FloatArray(cap); var R: FloatArray? = null
            var n = 0
            // (de la frecuencia de la canción a 11 025: la media de las muestras de cada hueco)
            var accL = 0.0; var accR = 0.0; var accN = 0; var pos = 0.0; var step = SR.toDouble() / inRate
            var enc = android.media.AudioFormat.ENCODING_PCM_16BIT; var pcm = FloatArray(0)
            val info = MediaCodec.BufferInfo()
            var inDone = false; var outDone = false
            while (!outDone) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(10000)
                    if (ii >= 0) {
                        val buf = c.getInputBuffer(ii)!!
                        val sz = ex.readSampleData(buf, 0)
                        if (sz < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { c.queueInputBuffer(ii, 0, sz, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 10000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = c.outputFormat
                    inRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT); step = SR.toDouble() / inRate
                    enc = if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) of.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT
                } else if (oi >= 0) {
                    val ob = c.getOutputBuffer(oi)!!
                    ob.position(info.offset); ob.limit(info.offset + info.size)
                    if (ch >= 2 && R == null) R = FloatArray(L.size)
                    // (9.0 beta 2 · vengan como vengan sus números, igual que en el motor: un WAV de 24 bits se analizaba como si fuera ruido)
                    val bb = ob.slice().order(java.nio.ByteOrder.nativeOrder()); val hay = info.size / NovaAudioEngine.bytesDe(enc); if (pcm.size < hay) pcm = FloatArray(hay)
                    val frames = NovaAudioEngine.aDecimales(bb, enc, pcm, 0) / ch
                    for (k in 0 until frames) {
                        val l = pcm[k * ch]; val r = if (ch >= 2) pcm[k * ch + 1] else l
                        accL += l; accR += r; accN++
                        pos += step
                        if (pos >= 1.0) {
                            pos -= 1.0
                            if (n >= L.size) { L = L.copyOf(L.size + SR * 60); R = R?.copyOf(L.size) }
                            L[n] = (accL / accN).toFloat(); R?.let { it[n] = (accR / accN).toFloat() }
                            n++; accL = 0.0; accR = 0.0; accN = 0
                        }
                    }
                    c.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
            if (n < SR * minSec || n == 0) return null
            return L.copyOf(n) to R?.copyOf(n)
        } catch (e: Throwable) {
            Nativo.note("descodificar: ${e.message}")
            return null
        } finally {
            try { codec?.stop() } catch (ignored: Throwable) { }
            try { codec?.release() } catch (ignored: Throwable) { }
            try { ex.release() } catch (ignored: Throwable) { }
        }
    }
}
