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
    class Opt(val key: String, val path: String, val mb: Long, val accent: String, val quality: String, val heavy: Boolean, val name: String, val speaker: Int, val label: String)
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
        return out.sortedBy { rank(it) }
    }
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
    fun hideList() { list = null }

    // ---------------------------------------------------------------- la voz: su configuración y su archivo
    private class Cfg(val sr: Int, val noise: Double, val length: Double, val noiseW: Double, val latam: Boolean, val map: Map<String, IntArray>)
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
                val mf = File(dir(), "$k.onnx")
                if (!mf.isFile || mf.length() < 100000) throw IllegalStateException("falta la voz")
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
    private fun phraseKey(text: String, rateMul: Double = 1.0) = "f" + hash("${key()}|${speaker()}|${String.format(java.util.Locale.US, "%.2f", rate())}|" +
        (if (rateMul == 1.0) "" else String.format(java.util.Locale.US, "%.3f|", rateMul)) + text) + "-" + text.length

    /** Un trozo dicho: su sonido (WAV), lo que tardó y lo que dura. */
    class Item(val file: File, val ms: Long, val dur: Double, val cached: Boolean)
    /** Un trozo → sonido (en el hilo de la voz). */
    private fun synthNow(text: String, warm: Boolean, rateMul: Double = 1.0): Item {
        val c = cfg ?: throw IllegalStateException("la voz no está cargada")
        val s = session ?: throw IllegalStateException("la voz no está cargada")
        val k = if (warm) null else phraseKey(text, rateMul)
        val out = File(phraseDir(), (k ?: "tmp-${System.nanoTime()}") + ".wav")
        if (k != null && out.isFile && out.length() > 44) { out.setLastModified(System.currentTimeMillis()); return Item(out, 0, (out.length() - 44) / 2.0 / c.sr, true) }
        val ids = Fonemas.ids(text, c.latam, c.map)
        if (ids.size < 3) throw IllegalStateException("sin fonemas")
        val e = env!!
        val ls = 1 / (rate() * rateMul).coerceIn(0.6, 1.6)
        val n = ids.size
        val tIn = OnnxTensor.createTensor(e, LongBuffer.wrap(LongArray(n) { ids[it].toLong() }), longArrayOf(1, n.toLong()))
        val tLen = OnnxTensor.createTensor(e, LongBuffer.wrap(longArrayOf(n.toLong())), longArrayOf(1))
        val tSc = OnnxTensor.createTensor(e, FloatBuffer.wrap(floatArrayOf(c.noise.toFloat(), (c.length * ls).toFloat(), c.noiseW.toFloat())), longArrayOf(3))
        val tSid = if (hasSid) OnnxTensor.createTensor(e, LongBuffer.wrap(longArrayOf(speaker().toLong())), longArrayOf(1)) else null
        try {
            val feeds = HashMap<String, OnnxTensor>(); feeds["input"] = tIn; feeds["input_lengths"] = tLen; feeds["scales"] = tSc; if (tSid != null) feeds["sid"] = tSid
            val t0 = System.currentTimeMillis()
            s.run(feeds).use { res ->
                val fb = (res.get(0) as OnnxTensor).floatBuffer ?: throw IllegalStateException("salida vacía")
                val samples = fb.remaining()
                val ms = System.currentTimeMillis() - t0
                writeWav(out, fb, samples, c.sr)
                if (!warm) { speedFrom(ms, samples.toDouble() / c.sr); trimPhrases() }
                return Item(out, ms, samples.toDouble() / c.sr, false)
            }
        } finally { tIn.close(); tLen.close(); tSc.close(); tSid?.close() }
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
    fun pcm(text: String, rateMul: Double, prio: Int, ms: Long): Pair<FloatArray, Int>? {
        if (!usable()) return null
        return try {
            val it = synth(text, prio, rateMul).get(ms, TimeUnit.MILLISECONDS)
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
    private fun synth(text: String, prio: Int, rateMul: Double = 1.0): Future<Item> {
        val k = text + "|" + rate() + "|" + rateMul
        synchronized(queue) {
            cache.remove(k)?.let { j ->
                if (!j.isCancelled) {
                    cache[k] = j
                    if (j.prio > prio && !j.isDone && queue.remove(j)) { j.prio = prio; queue.add(j) }
                    return j
                }
            }
            val j = Job(k, text, prio, System.currentTimeMillis(), seqN.incrementAndGet()) { synthNow(text, false, rateMul) }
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
    fun speak(clean: String, my: () -> Boolean, onStart: () -> Unit, onEnd: () -> Unit, fallback: (Boolean) -> Unit) {
        val cs = chunks(clean)
        if (cs.isEmpty()) { onEnd(); return }
        val t0 = android.os.SystemClock.uptimeMillis()
        val fs = cs.mapIndexed { i, c -> synth(c, if (i == 0) 0 else 1) }
        talk.execute {
            val first = try { fs[0].get(5000, TimeUnit.MILLISECONDS) } catch (e: TimeoutException) {
                lastFallback = "lenta"
                slow++
                if (slow >= 3 && !slowSaid && Json.b(st()?.get("heavy"))) { slowSaid = true; main.postDelayed({ Nativo.toast("La voz «${Json.s(st()?.get("label"))}» va lenta en este móvil. En Ajustes › Tu DJ puedes elegir una de calidad buena, que es más rápida.", 6000) }, 2500) }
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
                try { mp.start() } catch (t: Throwable) { d.countDown() }
                var nextMp: android.media.MediaPlayer? = null
                if (i + 1 < cs.size) { val it = try { fs[i + 1].get(60, TimeUnit.SECONDS) } catch (t: Throwable) { null }; if (it != null && my()) nextMp = prepare(it) }
                d.await(30, TimeUnit.SECONDS)
                current = null; currentDone = null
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
                var done = 0L; var last = 0L; val total = o.mb * 1048576
                val tick = { n: Long -> done += n; val now = System.currentTimeMillis(); if (now - last > 250) { last = now; val dd = done; main.post { dl = Dl(o, dd, total) } } }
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
                val old = st(); val changed = old == null || Json.s(old["key"]) != o.key || Json.d(old["speaker"]).toInt() != o.speaker
                Prefs.set("nv", linkedMapOf("key" to o.key, "speaker" to o.speaker, "label" to o.label, "accent" to o.accent, "mb" to o.mb, "heavy" to o.heavy, "ts" to System.currentTimeMillis()))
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
