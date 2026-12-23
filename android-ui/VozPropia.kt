package __PACKAGE__

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong

/**
 * Fase 4, parte 2 · La voz propia de Nova, ya toda en Android (lo de «NV» de la parte web y lo que hacía su plugin):
 * una voz neuronal de Piper (un archivo de unos 60-115 MB, descargado una vez) que suena igual en todos los móviles y
 * no necesita internet. Del texto a los fonemas se encarga «Fonemas» (lo que antes hacía espeak en la parte web), y de los
 * fonemas al sonido, ONNX Runtime. Habla a trozos (el primero, corto, para empezar enseguida), prepara por adelantado la
 * presentación de la siguiente canción y guarda las frases ya dichas.
 */
object VozPropia {
    private const val HF = "https://huggingface.co/rhasspy/piper-voices/resolve/main/"
    private val ACCENT = mapOf("es_ES" to "España", "es_MX" to "México", "es_AR" to "Argentina", "es_US" to "Estados Unidos", "es_CO" to "Colombia", "es_CL" to "Chile")
    private val QUALITY = mapOf("x_low" to "básica", "low" to "normal", "medium" to "buena", "high" to "muy buena")
    /** (si no se puede leer el catálogo: las voces en español que publica Piper) */
    private val KNOWN = listOf(Triple("es_ES-sharvard-medium", 77.0, mapOf("F" to 1, "M" to 0)), Triple("es_ES-davefx-medium", 63.0, null), Triple("es_MX-ald-medium", 63.0, null),
        Triple("es_AR-daniela-high", 114.0, null), Triple("es_MX-claude-high", 63.0, null), Triple("es_ES-carlfm-x_low", 28.0, null))
    private fun pathOf(key: String): String { val p = key.split('-'); return "${p[0].split('_')[0]}/${p[0]}/${p[1]}/${p[2]}/$key.onnx" }

    // ---------------------------------------------------------------- 8.1 · NOVA Voice Studio fase C: la voz HD
    // Kokoro-82M (Apache 2.0): más natural y se entiende mejor que las de Piper, pero pesa más y va más lenta. El modelo y
    // sus voces salen de las versiones publicadas de kokoro-onnx (MIT) en GitHub; de su paquete de voces se guardan solo
    // las tres en español. Habla con los mismos fonemas (Fonemas.kt) que las de Piper.
    private const val KGH = "https://github.com/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0/"
    private const val KMODEL = "kokoro-v1.0.fp16.onnx"
    private const val KVOICES = "voices-v1.0.bin"
    private const val KMODEL_B = 177464787L
    private const val KVOICES_B = 28214398L
    private const val KSTYLE_B = 510L * 256 * 4
    /**
     * Una voz HD: su clave, su nombre, si es de mujer o de hombre y de qué voces del paquete sale. 8.2 beta 8: además de
     * las tres en español, mezclas (la española con un poco de otra, como hace Kokoro con sus voces) para tener más
     * donde elegir; se calculan al bajar el paquete y ocupan lo mismo que una voz (510 × 256 números).
     */
    private class HdVoz(val v: String, val nombre: String, val genero: String, val mezcla: List<Pair<String, Float>> = listOf(v to 1f))
    private val HD = listOf(HdVoz("ef_dora", "Dora", "mujer"), HdVoz("em_alex", "Álex", "hombre"), HdVoz("em_santa", "Santa", "hombre")
,
        // (medidas en el ordenador con Whisper: se entienden igual o mejor que Dora y Álex; ver pruebas/voz-hd)
        HdVoz("mx_luna", "Luna", "mujer", listOf("ef_dora" to 0.7f, "if_sara" to 0.3f)),
        HdVoz("mx_vera", "Vera", "mujer", listOf("ef_dora" to 0.7f, "af_bella" to 0.3f)),
        HdVoz("mx_mateo", "Mateo", "hombre", listOf("em_alex" to 0.5f, "im_nicola" to 0.5f)))
    fun isHd(k: String) = k.startsWith("kokoro-")
    /** Los símbolos que entiende Kokoro y su número (los de su config.json, en orden). */
    private val KVOCAB: Map<String, IntArray> by lazy {
        val c = ";:,.!?\u2014\u2026\"()\u201c\u201d \u0303\u02a3\u02a5\u02a6\u02a8\u1d5d\uab67AIOQSTWY\u1d4aabcdefhijklmnopqrstuvwxyz\u0251\u0250\u0252\u00e6\u03b2\u0254\u0255\u00e7\u0256\u00f0\u02a4\u0259\u025a\u025b\u025c\u025f\u0261\u0265\u0268\u026a\u029d\u026f\u0270\u014b\u0273\u0272\u0274\u00f8\u0278\u03b8\u0153\u0279\u027e\u027b\u0281\u027d\u0282\u0283\u0288\u02a7\u028a\u028b\u028c\u0263\u0264\u03c7\u028e\u0292\u0294\u02c8\u02cc\u02d0\u02b0\u02b2\u2193\u2192\u2197\u2198\u1d7b"
        val n = intArrayOf(1,2,3,4,5,6,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,31,33,35,36,39,41,42,43,44,45,46,47,48,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,75,76,77,78,80,81,82,83,85,86,87,90,92,99,101,102,103,110,111,112,113,114,115,116,118,119,120,123,125,126,128,129,130,131,132,133,135,136,138,139,140,142,143,147,148,156,157,158,162,164,169,171,172,173,177)
        HashMap<String, IntArray>().also { m -> for (i in c.indices) m[c[i].toString()] = intArrayOf(n[i]) }
    }
    /** Un trozo → los números de Kokoro: un 0, sus fonemas (la «ch» como un solo sonido, como la aprendió) y otro 0. */
    private fun hdIds(text: String): IntArray {
        val ps = Fonemas.sentences(text, false).joinToString(" ") { it.joinToString("") }.trim().replace("tʃ", "ʧ").replace("dʒ", "ʤ")
        val out = ArrayList<Int>(); out.add(0)
        for (ch in ps) { val m = KVOCAB[ch.toString()] ?: continue; if (out.size > 510) break; out.add(m[0]) }
        out.add(0)
        return out.toIntArray()
    }
    /** De su paquete de voces (un .npz: un zip con un .npy por voz) se sacan las de español y las mezclas: 510 × 256 números. */
    private fun hdVoces(vf: File) {
        java.util.zip.ZipFile(vf).use { z ->
            val leidas = HashMap<String, FloatArray?>()
            fun lee(v: String): FloatArray? = leidas.getOrPut(v) {
                val en = z.getEntry("$v.npy") ?: return@getOrPut null
                val b = z.getInputStream(en).use { it.readBytes() }
                // (un .npy: «\x93NUMPY», su versión, lo que ocupa la cabecera, la cabecera y los números en float32)
                if (b.size < 16 || b[0] != 0x93.toByte() || String(b, 1, 5, Charsets.ISO_8859_1) != "NUMPY") return@getOrPut null
                val v1 = b[6].toInt() == 1
                val hl = if (v1) (b[8].toInt() and 255) or ((b[9].toInt() and 255) shl 8) else ByteBuffer.wrap(b, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val at = (if (v1) 10 else 12) + hl
                val head = String(b, if (v1) 10 else 12, hl, Charsets.ISO_8859_1)
                if (!head.contains("<f4") || head.contains("True") || b.size - at != KSTYLE_B.toInt()) return@getOrPut null
                val fb = ByteBuffer.wrap(b, at, b.size - at).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                FloatArray(fb.remaining()).also { fb.get(it) }
            }
            for (h in HD) {
                // (la suma de sus voces, cada una con su peso; si falta alguna, esa voz no se guarda)
                val partes = h.mezcla.map { (v, w) -> (lee(v) ?: return@map null) to w }
                if (partes.any { it == null }) continue
                val out = FloatArray(KSTYLE_B.toInt() / 4)
                for (pw in partes) { val (a, w) = pw!!; for (i in out.indices) out[i] += a[i] * w }
                val bb = ByteBuffer.allocate(out.size * 4).order(ByteOrder.LITTLE_ENDIAN); bb.asFloatBuffer().put(out)
                File(dir(), "kokoro-${h.v}.bin.part").writeBytes(bb.array())
            }
        }
    }
    private fun leeEstilo(f: File): FloatArray {
        val b = f.readBytes()
        if (b.size.toLong() != KSTYLE_B) throw IllegalStateException("falta la voz")
        val fb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }
    @Volatile private var hdStyle: FloatArray? = null

    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz").apply { priority = Thread.NORM_PRIORITY } }
    private val net = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-descarga") }
    private val talk = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-habla") }

    fun st(): Map<String, Any?>? = Json.obj(Prefs.get("nv"))
    fun on(): Boolean = Prefs.bool("nvOn", true)
    @Volatile var fails = 0
    fun usable(): Boolean = st() != null && on() && fails < 3
    fun dir(): File = File(Store.root.parentFile, "nova-voz").also { it.mkdirs() }
    private fun phraseDir(): File = File(Nativo.act?.cacheDir ?: File(Store.root.parentFile!!.parentFile, "cache"), "nova-frases").also { it.mkdirs() }
    private fun key(): String = Json.s(st()?.get("key"))
    private fun speaker(): Int = Json.d(st()?.get("speaker")).toInt()
    private fun rate(): Double = Prefs.num("vRate", 1.0)

    // ---------------------------------------------------------------- la tarjeta
    class Opt(val key: String, val path: String, val mb: Long, val accent: String, val quality: String, val heavy: Boolean, val name: String, val speaker: Int, val label: String, val hd: Boolean = false)
    class Dl(val opt: Opt?, val done: Long, val total: Long)
    var dl by mutableStateOf<Dl?>(null); private set
    var list by mutableStateOf<List<Opt>?>(null); private set
    var ver by mutableStateOf(0); private set
    private fun bump() { main.post { ver++ } }
    @Volatile private var dlStop = false

    private fun options(src: List<Triple<String, Double, Map<String, Int>?>>, paths: Map<String, String> = emptyMap()): List<Opt> {
        val out = ArrayList<Opt>()
        for ((k, mb, sp) in src) {
            val p = k.split('-'); if (p.size < 3) continue
            val name = p[1].replace('_', ' ').replaceFirstChar { it.uppercase() }
            val acc = ACCENT[p[0]] ?: p[0]; val q = QUALITY[p[2]] ?: p[2]
            val path = paths[k] ?: pathOf(k)
            if (sp != null && sp.size > 1) for ((s, id) in sp.entries.take(4)) out.add(Opt(k, path, Math.round(mb), acc, q, p[2] == "high", name, id, "$name · ${if (s == "F") "mujer" else if (s == "M") "hombre" else "voz $s"}"))
            else out.add(Opt(k, path, Math.round(mb), acc, q, p[2] == "high", name, 0, name))
        }
        fun rank(o: Opt) = (if (o.key == "es_ES-sharvard-medium" && o.speaker == 1) -10 else 0) + (if (o.accent == "España") -2 else 0) - (mapOf("muy buena" to 3, "buena" to 2, "normal" to 1)[o.quality] ?: 0)
        val l = out.sortedBy { rank(it) }.toMutableList()
        // (las HD, detrás de la recomendada)
        l.addAll(minOf(1, l.size), HD.map { h -> Opt("kokoro-${h.v}", h.v, (KMODEL_B + KVOICES_B) / 1048576, "España", "HD", true, h.nombre, 0, "${h.nombre} · voz HD (${h.genero})", hd = true) })
        return l
    }
    /** (para las pruebas) descargar una voz por su clave. */
    fun installKey(k: String, sp: Int): Boolean { val o = options(KNOWN).firstOrNull { it.key == k && it.speaker == sp } ?: return false; install(o); return true }
    /** El catálogo de voces en español de Piper (o, sin internet, las de siempre). */
    fun showList() {
        if (list != null) { return }
        net.execute {
            val l = try {
                val all = Json.obj(Online.getJson(HF + "voices.json", timeout = 12000)) ?: throw IllegalStateException()
                val src = ArrayList<Triple<String, Double, Map<String, Int>?>>(); val paths = HashMap<String, String>()
                for ((_, v0) in all) {
                    val v = Json.obj(v0) ?: continue
                    if (Json.s(Json.obj(v["language"])?.get("family")) != "es") continue
                    val f = (Json.obj(v["files"]) ?: continue).entries.firstOrNull { it.key.endsWith(".onnx") } ?: continue
                    val k = Json.s(v["key"]); paths[k] = f.key
                    val sp = Json.obj(v["speaker_id_map"])?.mapValues { Json.d(it.value).toInt() }
                    src.add(Triple(k, Json.d(Json.obj(f.value)?.get("size_bytes"), 6e7) / 1048576, sp))
                }
                if (src.isEmpty()) throw IllegalStateException()
                options(src, paths)
            } catch (t: Throwable) { options(KNOWN) }
            main.post { list = l; ver++ }
        }
    }
    // ---------------------------------------------------------------- la voz: su configuración y su archivo
    private class Cfg(val sr: Int, val noise: Double, val length: Double, val noiseW: Double, val latam: Boolean, val map: Map<String, IntArray>, val hd: Boolean = false)
    private fun parseCfg(f: File): Cfg? = try {
        val j = Json.obj(Json.parse(f.readText())) ?: throw IllegalStateException()
        val audio = Json.obj(j["audio"]) ?: throw IllegalStateException(); val esp = Json.obj(j["espeak"]) ?: throw IllegalStateException()
        val inf = Json.obj(j["inference"]) ?: emptyMap()
        val map = HashMap<String, IntArray>()
        for ((k, v) in Json.obj(j["phoneme_id_map"]) ?: emptyMap()) map[k] = (Json.list(v) ?: emptyList()).map { Json.d(it).toInt() }.toIntArray()
        if (map.isEmpty()) throw IllegalStateException()
        val voice = Json.s(esp["voice"], "es")
        Cfg(Json.d(audio["sample_rate"], 22050.0).toInt(), Json.d(inf["noise_scale"], 0.667), Json.d(inf["length_scale"], 1.0), Json.d(inf["noise_w"], 0.8), voice != "es" && voice != "es-es", map)
    } catch (t: Throwable) { null }
    /** Lo de la parte web, traído al pasar los datos (la voz y su ficha), al sitio de Android. */
    private fun fromWeb(k: String) {
        val old = File(Store.root, "cache/orbita-voz-1")
        val js = File(old, "voz.onnx.json"); val mo = File(old, "voz.onnx")
        val cf = File(dir(), "$k.onnx.json"); val mf = File(dir(), "$k.onnx")
        try { if (!cf.isFile && js.isFile) js.copyTo(cf, true) } catch (ignored: Throwable) { }
        try { if (!mf.isFile && mo.isFile && mo.length() > 100000) { if (!mo.renameTo(mf)) { mo.copyTo(mf, true); mo.delete() } } } catch (ignored: Throwable) { }
    }
    private fun ensureCfg(k: String, path: String?): Cfg {
        if (isHd(k)) return Cfg(24000, 0.0, 1.0, 0.0, false, KVOCAB, true)
        fromWeb(k)
        val cf = File(dir(), "$k.onnx.json")
        parseCfg(cf)?.let { return it }
        // (sin su ficha: se baja otra vez, son unos pocos KB)
        val tmp = File(dir(), "$k.onnx.json.part")
        Bajar.file(HF + (path ?: pathOf(k)) + ".json", tmp, false, { false }, { })
        parseCfg(tmp) ?: throw IllegalStateException("la ficha de la voz no vale")
        tmp.renameTo(cf)
        return parseCfg(cf) ?: throw IllegalStateException("config")
    }

    // ---------------------------------------------------------------- el motor (ONNX Runtime)
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var loadedKey = ""
    private var hasSid = false
    private var cfg: Cfg? = null
    @Volatile var threads = 0; private set
    private val lock = Any()
    @Volatile private var state = 0
    @Volatile private var latch: CountDownLatch? = null
    fun ready(): Boolean = state == 2

    private fun closeSession() { try { session?.close() } catch (ignored: Throwable) { }; session = null; loadedKey = ""; cfg = null }
    /** Carga la voz (una vez; en su hilo) y dice algo corto sin que se oiga: la primera frase siempre es la más lenta. */
    fun init() {
        synchronized(lock) { if (state != 0 || st() == null) return; state = 1; latch = CountDownLatch(1) }
        val l = latch
        exec.execute {
            try {
                val k = key()
                val c = ensureCfg(k, null)
                val mf = if (c.hd) File(dir(), KMODEL) else File(dir(), "$k.onnx")
                if (!mf.isFile || mf.length() < 100000) throw IllegalStateException("falta la voz")
                hdStyle = if (c.hd) leeEstilo(File(dir(), "$k.bin")) else null
                if (session == null || loadedKey != k) {
                    closeSession()
                    val e = env ?: OrtEnvironment.getEnvironment().also { env = it }
                    val cores = Runtime.getRuntime().availableProcessors()
                    threads = (cores / 2).coerceIn(1, 4)
                    val o = OrtSession.SessionOptions()
                    o.setIntraOpNumThreads(threads)
                    o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    // (frases de distinta longitud: sin estas dos, la memoria crece con cada frase)
                    o.setMemoryPatternOptimization(false)
                    o.setCPUArenaAllocator(false)
                    session = e.createSession(mf.absolutePath, o)
                    hasSid = session!!.inputNames.contains("sid")
                    loadedKey = k
                }
                cfg = c
                state = 2
                try { synthNow("Hola.", true) } catch (ignored: Throwable) { }
            } catch (t: Throwable) {
                fails++; state = 0; closeSession()
                Nativo.note("voz propia: no arrancó (${(t.message ?: t.javaClass.simpleName).take(120)})")
            } finally { l?.countDown(); bump() }
        }
    }
    private fun waitReady(ms: Long): Boolean {
        init(); if (state == 2) return true
        val l = latch ?: return state == 2
        try { l.await(ms, TimeUnit.MILLISECONDS) } catch (ignored: InterruptedException) { }
        return state == 2
    }
    fun reset() {
        synchronized(lock) { state = 0 }
        synchronized(queue) { while (true) { val j = queue.poll() ?: break; j.cancel(true) }; cache.clear() }
        exec.execute { closeSession() }
        bump()
    }

    private fun hash(s: String): String { var h = 2166136261L.toInt(); for (ch in s) { h = h xor ch.code; h *= 16777619 }; return java.lang.Long.toString(h.toLong() and 0xFFFFFFFFL, 36) }
    private fun phraseKey(text: String, rateMul: Double = 1.0, ex: String = "") = "f" + hash("${key()}|${speaker()}|${String.format(java.util.Locale.US, "%.2f", rate())}|" +
        (if (rateMul == 1.0) "" else String.format(java.util.Locale.US, "%.3f|", rateMul)) + ex + text) + "-" + text.length
    /** (la expresividad de un estilo, en la clave: nada si es la de siempre o si la voz es HD, que no la usa) */
    private fun exKey(ns: Double, nw: Double) = if ((ns == 1.0 && nw == 1.0) || isHd(key())) "" else String.format(java.util.Locale.US, "x%.2f,%.2f|", ns, nw)

    /** Un trozo dicho: su sonido (WAV), lo que tardó y lo que dura. */
    class Item(val file: File, val ms: Long, val dur: Double, val cached: Boolean)
    /** Un trozo → sonido (en el hilo de la voz). */
    private fun synthNow(text: String, warm: Boolean, rateMul: Double = 1.0, ns: Double = 1.0, nw: Double = 1.0): Item {
        val c = cfg ?: throw IllegalStateException("la voz no está cargada")
        val s = session ?: throw IllegalStateException("la voz no está cargada")
        val k = if (warm) null else phraseKey(text, rateMul, exKey(ns, nw))
        val out = File(phraseDir(), (k ?: "tmp-${System.nanoTime()}") + ".wav")
        if (k != null && out.isFile && out.length() > 44) { out.setLastModified(System.currentTimeMillis()); return Item(out, 0, (out.length() - 44) / 2.0 / c.sr, true) }
        val ids = if (c.hd) hdIds(text) else Fonemas.ids(text, c.latam, c.map)
        if (ids.size < 3) throw IllegalStateException("sin fonemas")
        val e = env!!
        val sp = (rate() * rateMul).coerceIn(0.6, 1.6)
        val n = ids.size
        val ts = ArrayList<OnnxTensor>(); val feeds = HashMap<String, OnnxTensor>()
        fun put(name: String, t: OnnxTensor) { ts.add(t); feeds[name] = t }
        try {
            put(if (c.hd) "tokens" else "input", OnnxTensor.createTensor(e, LongBuffer.wrap(LongArray(n) { ids[it].toLong() }), longArrayOf(1, n.toLong())))
            if (c.hd) {
                // (Kokoro: el estilo de la voz según lo largo que es el trozo, y su velocidad)
                val st = hdStyle ?: throw IllegalStateException("la voz no está cargada")
                val row = (n - 2).coerceIn(0, st.size / 256 - 1) * 256
                put("style", OnnxTensor.createTensor(e, FloatBuffer.wrap(st.copyOfRange(row, row + 256)), longArrayOf(1, 256)))
                put("speed", OnnxTensor.createTensor(e, FloatBuffer.wrap(floatArrayOf(sp.toFloat())), longArrayOf(1)))
            } else {
                put("input_lengths", OnnxTensor.createTensor(e, LongBuffer.wrap(longArrayOf(n.toLong())), longArrayOf(1)))
                put("scales", OnnxTensor.createTensor(e, FloatBuffer.wrap(floatArrayOf((c.noise * ns).toFloat(), (c.length / sp).toFloat(), (c.noiseW * nw).toFloat())), longArrayOf(3)))
                if (hasSid) put("sid", OnnxTensor.createTensor(e, LongBuffer.wrap(longArrayOf(speaker().toLong())), longArrayOf(1)))
            }
            val t0 = System.currentTimeMillis()
            s.run(feeds).use { res ->
                val fb = (res.get(0) as OnnxTensor).floatBuffer ?: throw IllegalStateException("salida vacía")
                val samples = fb.remaining()
                val ms = System.currentTimeMillis() - t0
                writeWav(out, fb, samples, c.sr)
                if (!warm) { speedFrom(ms, samples.toDouble() / c.sr); trimPhrases() }
                return Item(out, ms, samples.toDouble() / c.sr, false)
            }
        } finally { ts.forEach { it.close() } }
    }
    private fun writeWav(out: File, pcm: FloatBuffer, n: Int, sr: Int) {
        val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(n * 2)
        for (i in 0 until n) b.putShort((pcm.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        val tmp = File(out.absolutePath + ".tmp"); tmp.writeBytes(b.array())
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) throw IllegalStateException("no se pudo guardar el audio")
    }
    /** Las frases guardadas ocupan como mucho unos 60 MB. */
    private fun trimPhrases() {
        val fs = phraseDir().listFiles() ?: return
        val now = System.currentTimeMillis(); var total = 0L
        for (f in fs) { if (f.name.startsWith("tmp-") && now - f.lastModified() > 600000) f.delete() else total += f.length() }
        val all = phraseDir().listFiles() ?: return
        if (all.size <= 400 && total <= 60L * 1048576) return
        var left = all.size
        for (f in all.sortedBy { it.lastModified() }) {
            if (left <= 300 && total <= 45L * 1048576) break
            if (f.name.startsWith("tmp-") && now - f.lastModified() < 600000) continue
            total -= f.length(); if (f.delete()) left--
        }
    }
    /** Lo rápida que es esta voz en este móvil (segundos de trabajo por segundo de voz). */
    fun speed(): Map<String, Any?>? = Json.obj(Prefs.get("nvSpeed"))
    @Volatile private var speedMem: Map<String, Any?>? = null
    private fun speedFrom(ms: Long, dur: Double) {
        if (dur < 0.4 || ms <= 0) return
        val rtf = ms / (dur * 1000); val sp = speedMem ?: speed()
        val prev = if (sp != null && Json.s(sp["key"]) == key() && Json.s(sp["eng"]) == "nativo") Json.d(sp["rtf"]) else -1.0
        val n = Json.d(sp?.get("n")).toInt() + 1
        val next = linkedMapOf<String, Any?>("key" to key(), "eng" to "nativo", "rtf" to if (prev < 0) rtf else prev * 0.75 + rtf * 0.25, "n" to n)
        speedMem = next
        if (n % 4 == 1) Prefs.set("nvSpeed", next)
    }
    private fun rtf(): Double { val s = speedMem ?: speed() ?: return 0.0; return if (Json.s(s["key"]) == key() && Json.s(s["eng"]) == "nativo") Json.d(s["rtf"]) else 0.0 }
    fun rtfNow(): Double = rtf()
    fun speedLabel(): String { val r = rtf(); if (r <= 0) return ""; return if (r < 0.3) "responde rápido" else if (r < 0.75) "velocidad normal" else "**va lenta en este móvil**" }

    // ---------------------------------------------------------------- una cola con prioridades
    /** Lo que dice ahora (0) va antes que el resto de la frase (1) y que lo que prepara por adelantado (2). */
    private class Job(val k: String, val text: String, @Volatile var prio: Int, val ts: Long, val seq: Long, task: () -> Item) : FutureTask<Item>(java.util.concurrent.Callable { task() }), Comparable<Job> {
        override fun compareTo(other: Job): Int = if (prio != other.prio) prio - other.prio else seq.compareTo(other.seq)
    }
    private val queue = PriorityBlockingQueue<Job>()
    private val cache = LinkedHashMap<String, Job>()
    private val seqN = AtomicLong()
    private val pump = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-cola") }.also { ex ->
        ex.execute {
            while (true) {
                val j = try { queue.take() } catch (e: InterruptedException) { break }
                if (j.isDone) continue
                if (j.prio >= 2 && System.currentTimeMillis() - j.ts > 90000) { j.cancel(false); continue }
                if (!waitReady(60000)) { j.cancel(false); continue }
                try { exec.submit { j.run() }.get() } catch (ignored: Throwable) { }
            }
        }
    }
    /** NOVA Voice Studio · un trozo dicho con su voz y su velocidad (×rateMul): un canal y su frecuencia; null si no puede. */
    fun pcm(text: String, rateMul: Double, prio: Int, ms: Long, ns: Double = 1.0, nw: Double = 1.0): Pair<FloatArray, Int>? {
        if (!usable()) return null
        return try {
            val it = synth(text, prio, rateMul, ns, nw).get(ms, TimeUnit.MILLISECONDS)
            Remix.readWav(it.file, 0)
        } catch (t: Throwable) { null }
    }
    /** (NOVA Voice Studio dijo una frase con esta voz: para las pruebas y el diagnóstico) */
    fun contada(firstMs: Long, chunks: Int) { said++; lastFirstMs = firstMs; lastChunks = chunks; lastFallback = "" }
    /** 6.2 b4 · una frase dicha con su voz, en un archivo WAV (para los remix); null si no la tiene o tarda demasiado. */
    fun wavFor(text: String, ms: Long): File? {
        if (!usable()) return null
        return try { synth(text, 0).get(ms, TimeUnit.MILLISECONDS).file.takeIf { it.isFile && it.length() > 44 } } catch (t: Throwable) { null }
    }
    private fun synth(text: String, prio: Int, rateMul: Double = 1.0, ns0: Double = 1.0, nw0: Double = 1.0): Future<Item> {
        val ex = exKey(ns0, nw0); val ns = if (ex.isEmpty()) 1.0 else ns0; val nw = if (ex.isEmpty()) 1.0 else nw0
        val k = text + "|" + rate() + "|" + rateMul + "|" + ex
        synchronized(queue) {
            cache.remove(k)?.let { j ->
                if (!j.isCancelled) {
                    cache[k] = j
                    if (j.prio > prio && !j.isDone && queue.remove(j)) { j.prio = prio; queue.add(j) }
                    return j
                }
            }
            val j = Job(k, text, prio, System.currentTimeMillis(), seqN.incrementAndGet()) { synthNow(text, false, rateMul, ns, nw) }
            cache[k] = j; while (cache.size > 30) cache.remove(cache.keys.first())
            queue.add(j)
            return j
        }
    }

    // ---------------------------------------------------------------- a trozos
    private val CONN = Regex("^(y|e|o|u|ni|que|pero|porque|cuando|mientras|aunque|donde|pues|así)$", RegexOption.IGNORE_CASE)
    private val CONN2 = Regex("^(con|para|sin|hasta|desde|por|como|si|en)$", RegexOption.IGNORE_CASE)
    private fun cut(s: String, lim: Int): Pair<String, String> {
        if (s.length <= lim * 1.25) return s to ""
        var punct = -1
        for (m in Regex("[,;:—–]\\s+").findAll(s)) { val i = m.range.first + 1; if (i > lim * 1.3) break; if (i >= maxOf(10.0, lim * 0.35)) punct = i }
        if (punct > 0 && s.length - punct > 10) return s.substring(0, punct).trim() to s.substring(punct).trim()
        val w = s.split(" "); fun bare(x: String?) = (x ?: "").replace(Regex("[^\\wáéíóúñü]", RegexOption.IGNORE_CASE), "")
        var pos = 0; var conn = -1; var conn2 = -1; var plain = -1
        for (i in 0 until w.size - 1) {
            pos += w[i].length
            if (pos > lim * 1.3) break
            val cur = bare(w[i]); val nxt = bare(w[i + 1])
            if (pos >= lim * 0.45 && !CONN.matches(cur) && !CONN2.matches(cur)) {   // nunca «y», «que», «con»… al final de un trozo
                if (CONN.matches(nxt)) conn = pos else if (CONN2.matches(nxt)) conn2 = pos
                if (pos <= lim) plain = pos
            }
            pos += 1
        }
        val at = if (conn > 0) conn else if (conn2 > 0) conn2 else plain
        return if (at > 0 && s.length - at > 10) s.substring(0, at).trim() to s.substring(at).trim() else s to ""
    }
    private fun sentences(text: String): List<String> {
        val out = ArrayList<String>(); val buf = StringBuilder()
        for (i in text.indices) { val ch = text[i]; buf.append(ch); if (ch in ".!?…;" && (text.getOrNull(i + 1) == ' ' || i == text.length - 1)) { out.add(buf.toString().trim()); buf.setLength(0) } }
        if (buf.isNotBlank()) out.add(buf.toString().trim())
        val merged = ArrayList<String>(); for (s in out) { if (merged.isNotEmpty() && merged.last().length < 22) merged[merged.size - 1] = merged.last() + " " + s else merged.add(s) }
        return merged.ifEmpty { listOf(text) }
    }
    /** El primer trozo, corto (2-3 segundos de voz) para empezar enseguida; los siguientes, tan largos como dé tiempo a prepararlos. */
    fun chunks(text: String): List<String> {
        val sp = rtf()
        val grow = maxOf(1.5, minOf(3.0, 0.85 / (if (sp > 0) sp else 0.45)))
        val out = ArrayList<String>(); var lim = 40
        for (s0 in sentences(text)) {
            var s = s0
            while (s.isNotEmpty()) { val (h, r) = cut(s, lim); out.add(h); s = r; lim = minOf(160, Math.round(maxOf(lim, h.length) * grow).toInt()) }
        }
        return out.filter { Regex("[a-záéíóúñü0-9]", RegexOption.IGNORE_CASE).containsMatchIn(it) }
    }

    // ---------------------------------------------------------------- hablar
    @Volatile private var slow = 0
    @Volatile private var slowSaid = false
    @Volatile private var current: android.media.MediaPlayer? = null
    @Volatile private var currentDone: CountDownLatch? = null
    /** Lo dice con su voz. «fallback(lenta)»: si no puede (o tarda en empezar), lo dice la voz del sistema. */
    /** (lo último que dijo con su voz: para las pruebas y el diagnóstico) */
    @Volatile var said = 0; private set
    @Volatile var lastFirstMs = 0L; private set
    @Volatile var lastChunks = 0; private set
    @Volatile var lastSynthMs = 0L; private set
    @Volatile var lastDur = 0.0; private set
    @Volatile var lastFallback = ""; private set
    /**
     * Una frase que no estuvo lista a tiempo (y la dijo la voz del sistema). A la tercera, si la voz es de las pesadas
     * (las de calidad muy buena y las HD), avisa una vez de que va lenta en este móvil y de cómo cambiarla.
     */
    fun lenta() {
        slow++
        if (slow >= 3 && !slowSaid && Json.b(st()?.get("heavy"))) {
            slowSaid = true
            val hd = isHd(key())
            main.postDelayed({ Nativo.toast("La voz «${Json.s(st()?.get("label"))}» va lenta en este móvil" + (if (hd) " para hablar al momento" else "") + ". En Ajustes › ${Nova.name()} puedes elegir una de calidad buena, que es más rápida.", 6000) }, 2500)
        }
    }
    fun speak(clean: String, my: () -> Boolean, onStart: () -> Unit, onEnd: () -> Unit, fallback: (Boolean) -> Unit) {
        val cs = chunks(clean)
        if (cs.isEmpty()) { onEnd(); return }
        val t0 = android.os.SystemClock.uptimeMillis()
        val fs = cs.mapIndexed { i, c -> synth(c, if (i == 0) 0 else 1) }
        talk.execute {
            val first = try { fs[0].get(5000, TimeUnit.MILLISECONDS) } catch (e: TimeoutException) {
                lastFallback = "lenta"
                lenta()
                main.post { fallback(true) }; return@execute
            } catch (t: Throwable) { lastFallback = "error: " + (t.cause?.message ?: t.message ?: t.javaClass.simpleName).take(80); main.post { fallback(false) }; return@execute }
            if (!my()) return@execute
            lastFirstMs = android.os.SystemClock.uptimeMillis() - t0; lastChunks = cs.size; lastSynthMs = first.ms; lastDur = first.dur; lastFallback = ""
            main.post { onStart() }
            // dos reproductores por turnos: mientras uno habla, el siguiente trozo ya está cargado
            var cur = prepare(first)
            var curDone = CountDownLatch(1)
            for (i in cs.indices) {
                val mp = cur ?: break
                if (!my()) { try { mp.release() } catch (ignored: Throwable) { }; break }
                val d = curDone
                mp.setOnCompletionListener { d.countDown() }; mp.setOnErrorListener { _, _, _ -> d.countDown(); true }
                current = mp; currentDone = d
                try { mp.start(); Boca.suena(fs[i].get().file, mp) } catch (t: Throwable) { d.countDown() }
                var nextMp: android.media.MediaPlayer? = null
                if (i + 1 < cs.size) { val it = try { fs[i + 1].get(60, TimeUnit.SECONDS) } catch (t: Throwable) { null }; if (it != null && my()) nextMp = prepare(it) }
                d.await(30, TimeUnit.SECONDS)
                current = null; currentDone = null; Boca.calla()
                try { mp.release() } catch (ignored: Throwable) { }
                if (nextMp == null) break
                cur = nextMp; curDone = CountDownLatch(1)
            }
            said++
            main.post { if (my()) onEnd() }
        }
    }
    private fun prepare(item: Item): android.media.MediaPlayer? {
        val mp = android.media.MediaPlayer()
        return try {
            mp.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(item.file.absolutePath)
            mp.prepare(); mp
        } catch (t: Throwable) { try { mp.release() } catch (ignored: Throwable) { }; null }
    }
    /** Se calla (lo que esté diciendo). */
    fun stop() { current?.let { try { it.stop() } catch (ignored: Throwable) { } }; currentDone?.countDown() }

    /** La presentación de la siguiente canción, preparada por adelantado (solo el principio). */
    fun prepareIntro(t: Track) {
        if (!usable() || t.net || !Nova.voiceOn() || Nova.freq() == "inicio") return
        val text = VozEstudio.textoPara(t)
        val clean = NovaVozStudio.pronuncia(NovaVozStudio.limpio(text).replace(Regex("[«»\"“”]"), "").replace(" · ", ", ").replace(Regex("\\s+"), " ").trim())
        for (p in chunks(clean).take(2)) synth(p, 2)
    }

    // ---------------------------------------------------------------- descargarla, probarla, borrarla
    fun install(o: Opt) {
        if (dl != null) return
        dlStop = false
        dl = Dl(o, 0, (o.mb + 0.01).toLong() * 1048576)
        net.execute {
            try {
                var done = 0L; var last = 0L; var total = o.mb * 1048576
                val tick = { n: Long -> done += n; val now = System.currentTimeMillis(); if (now - last > 250) { last = now; val dd = done; val tt = total; main.post { dl = Dl(o, dd, tt) } } }
                if (o.hd) {
                    // la voz HD: el modelo (una vez, vale para las tres) y su paquete de voces, del que se guardan las de español
                    val mfin = File(dir(), KMODEL); val vfin = File(dir(), "${o.key}.bin")
                    val needModel = !(mfin.isFile && mfin.length() > 100000000L)
                    val needVoice = !(vfin.isFile && vfin.length() == KSTYLE_B)
                    total = (if (needModel) KMODEL_B else 0L) + (if (needVoice) KVOICES_B else 0L)
                    val mf = File(dir(), "$KMODEL.part")
                    if (needModel) { Bajar.file(KGH + KMODEL, mf, false, { dlStop }, tick); if (mf.length() < 100000000L) throw IllegalStateException("voz") }
                    if (needVoice) {
                        val vf = File(dir(), "$KVOICES.part")
                        Bajar.file(KGH + KVOICES, vf, false, { dlStop }, tick)
                        try { hdVoces(vf) } finally { vf.delete() }
                        if (!File(dir(), "${o.key}.bin.part").isFile) throw IllegalStateException("voz")
                    }
                    reset()
                    // (las de Piper, fuera; lo de la HD se queda)
                    dir().listFiles()?.filter { !it.name.endsWith(".part") && !it.name.startsWith("kokoro-") }?.forEach { it.delete() }
                    if (needModel) mf.renameTo(mfin)
                    for (f in dir().listFiles() ?: emptyArray()) if (f.name.startsWith("kokoro-") && f.name.endsWith(".bin.part")) f.renameTo(File(dir(), f.name.removeSuffix(".part")))
                    if (!vfin.isFile) throw IllegalStateException("voz")
                } else {
                    val cj = File(dir(), "${o.key}.onnx.json.part")
                    Bajar.file(HF + o.path + ".json", cj, false, { dlStop }, tick)
                    if (parseCfg(cj) == null) throw IllegalStateException("config")
                    val mf = File(dir(), "${o.key}.onnx.part")
                    Bajar.file(HF + o.path, mf, false, { dlStop }, tick)
                    if (mf.length() < 100000) throw IllegalStateException("voz")
                    reset()
                    // (las otras voces, fuera)
                    dir().listFiles()?.filter { !it.name.endsWith(".part") }?.forEach { it.delete() }
                    cj.renameTo(File(dir(), "${o.key}.onnx.json")); mf.renameTo(File(dir(), "${o.key}.onnx"))
                }
                val old = st(); val changed = old == null || Json.s(old["key"]) != o.key || Json.d(old["speaker"]).toInt() != o.speaker
                Prefs.set("nv", linkedMapOf("key" to o.key, "speaker" to o.speaker, "label" to o.label, "accent" to o.accent, "mb" to o.mb, "heavy" to o.heavy, "hd" to o.hd, "ts" to System.currentTimeMillis()))
                Prefs.set("nvOn", true); fails = 0; slow = 0; slowSaid = false
                if (changed) clearPhrases()
                main.post { dl = null; list = null; ver++ }
                // lo rápida que va en este móvil
                if (waitReady(120000)) try { val it = exec.submit<Item> { synthNow("Esta es una prueba rápida de mi voz nueva, para ver cómo va en tu móvil.", true) }.get(); speedFrom(it.ms, it.dur); speedMem?.let { Prefs.set("nvSpeed", it) } } catch (ignored: Throwable) { }
                main.post { ver++; Nativo.toast("Voz propia instalada"); Nativo.haptic(longArrayOf(0, 12)); Voz.speak("Hola, soy ${Nova.name()}. Esta es mi voz nueva, y funciona sin internet.") }
            } catch (t: Throwable) {
                val stopped = dlStop
                dir().listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
                main.post { dl = null; ver++; if (!stopped) Nativo.toast("No he podido descargar la voz. Comprueba tu conexión y vuelve a intentarlo.", 4200) }
            }
        }
    }
    fun cancel() { dlStop = true }
    /** 8.2 beta 8 · Si la voz que tiene puesta es una HD. */
    fun tieneHd(): Boolean = st()?.let { Json.b(it["hd"]) } == true
    /** 8.2 beta 8 · Lo que se baja la primera voz HD (MB). */
    fun mbHd(): Long = (KMODEL_B + KVOICES_B) / 1048576
    /** 8.2 beta 8 · Descargar una voz HD (el botón «Descargar» de la voz natural del remix): la de mujer, si no se dice otra. */
    fun instalaHd(v: String = "ef_dora") { val o = options(KNOWN).firstOrNull { it.key == "kokoro-$v" } ?: return; install(o) }
    private fun clearPhrases() { try { phraseDir().listFiles()?.forEach { it.delete() } } catch (ignored: Throwable) { }; synchronized(queue) { cache.clear() } }
    fun remove() {
        reset()
        net.execute { dir().listFiles()?.forEach { it.delete() }; clearPhrases(); try { File(Store.root, "cache/orbita-voz-1").deleteRecursively() } catch (ignored: Throwable) { } }
        Prefs.set("nv", null); Prefs.set("nvSpeed", null); speedMem = null; bump()
        Nativo.toast("Voz propia borrada: vuelvo a la voz del sistema")
    }
    fun setOn(v: Boolean) { Prefs.set("nvOn", v); bump(); Nativo.toast(if (v) "Nova usará su voz propia" else "Nova usará la voz del sistema") }
    fun test() { fails = 0; Voz.speak("Hola, soy ${Nova.name()}. Así sueno con mi voz propia. ¿Te gusta?") }

    // (las pruebas: los fonemas de unas frases, y una frase dicha de verdad)
    fun testIds(texts: List<String>, latam: Boolean, map: Map<String, IntArray>?): List<IntArray> {
        val m = map ?: cfg?.map ?: emptyMap()
        return texts.map { try { Fonemas.ids(it, latam, m) } catch (t: Throwable) { IntArray(0) } }
    }
}
