package __PACKAGE__

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.MessageDigest
import java.util.Calendar
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Fase 4, parte 2 · El cerebro grande de Nova, ya todo en Android (lo de «BB» de la parte web y lo que hacía su plugin):
 * un modelo de lenguaje de verdad (Qwen3 1.7B, formato GGUF, unos 1,1 GB descargados una vez) que corre en el móvil con
 * llama.cpp. Charla con sus propias palabras y entiende peticiones raras; nunca elige canciones ni da datos.
 * Solo en las compilaciones que traen su motor (y en móviles ARM de 64 bits de los últimos años).
 *
 * 7.0 beta 4 · Tres tamaños, según la memoria (RAM) del móvil: el ligero de siempre (Qwen3 1.7B, 1,1 GB), el grande
 * (Qwen3 4B Instruct 2507, 2,5 GB) para móviles de 8 GB y el muy grande (Qwen3 8B, 5 GB) solo para los de 12 GB. Antes de
 * contestar lee lo que Nova sabe de ti ([Saber.context]) y puede pedirle cosas a Órbita: una canción o un artista de tu
 * música, un remix, recordar algo o enseñarte lo que sabe de ti.
 */
object CerebroGrande {
    const val FILE = "cerebro-grande.gguf"
    /**
     * Un tamaño de cerebro: de dónde se descarga, cuánto ocupa, desde cuánta memoria va bien (minRam, en MB de los que
     * dice Android) y desde cuánta se puede probar (hardRam), y si es de los que «piensan».
     */
    class Mdl(val id: String, val label: String, val name: String, val gb: String, val repos: List<String>, val fallback: String, val minRam: Long, val think: Boolean, val desc: String, val hardRam: Long = 0)
    val MODELS = listOf(
        Mdl("ligero", "Ligero", "Qwen3 1.7B", "1,1 GB", listOf("unsloth/Qwen3-1.7B-GGUF", "bartowski/Qwen_Qwen3-1.7B-GGUF", "Qwen/Qwen3-1.7B-GGUF", "ggml-org/Qwen3-1.7B-GGUF"),
            "Qwen3-1.7B-Q4_K_M.gguf", 0, true, "El más rápido y el que menos ocupa."),
        Mdl("grande", "Grande", "Qwen3 4B Instruct 2507", "2,5 GB", listOf("unsloth/Qwen3-4B-Instruct-2507-GGUF", "bartowski/Qwen_Qwen3-4B-Instruct-2507-GGUF", "lmstudio-community/Qwen3-4B-Instruct-2507-GGUF"),
            "Qwen3-4B-Instruct-2507-Q4_K_M.gguf", 6000, false, "Mucho más listo: entiende mejor lo que le pides y charla mejor. Para móviles de 8 GB o más.", 3500),
        Mdl("enorme", "Muy grande", "Qwen3 8B", "5 GB", listOf("unsloth/Qwen3-8B-GGUF", "bartowski/Qwen_Qwen3-8B-GGUF", "Qwen/Qwen3-8B-GGUF", "ggml-org/Qwen3-8B-GGUF"),
            "Qwen3-8B-Q4_K_M.gguf", 10000, true, "El más listo, pero más lento y ocupa mucho. Para móviles de 12 GB: si tarda en contestar, vuelve al grande.", 6600)
    )
    /** Los que caben en este móvil (por su memoria). */
    // (8.0 beta 2 · Android dice algo menos memoria de la que pone en la caja —un móvil de 8 GB, unos 7—: antes, con menos
    //  de 7000 MB, solo se ofrecía el ligero. Ahora se ofrecen todos los que pueden arrancar, y se avisa si van justos)
    fun fits(): List<Mdl> { val r = ramMb(); return if (r <= 0) MODELS else MODELS.filter { r >= it.hardRam } }
    /** Si va bien en este móvil (si no, se puede probar, avisando). */
    fun goesWell(m: Mdl): Boolean { val r = ramMb(); return r <= 0 || r >= m.minRam }
    /** El que le va mejor a este móvil (el muy grande no: ese, si lo eliges tú). */
    fun recommended(): Mdl { val r = ramMb(); return if (r <= 0) MODELS[0] else MODELS.lastOrNull { it.id != "enorme" && r >= it.minRam } ?: MODELS[0] }
    /** La memoria del móvil como la pone en la caja (2, 3, 4, 6, 8, 12, 16… GB), desde lo que dice Android. */
    fun boxGb(): Int { val g = ramMb() / 1024.0; if (g <= 0) return 0; return listOf(2, 3, 4, 6, 8, 10, 12, 16, 18, 24, 32).firstOrNull { it >= g - 0.05 } ?: Math.round(g).toInt() }
    /** El que hay descargado (los de antes de la 7.0 beta 4, el ligero). */
    fun current(): Mdl? { val s = st() ?: return null; val id = Json.s(s["model"]); val repo = Json.s(s["repo"])
        return MODELS.firstOrNull { it.id == id } ?: MODELS.firstOrNull { m -> repo in m.repos } ?: MODELS[0] }
    fun byId(id: String?): Mdl = MODELS.firstOrNull { it.id == id } ?: recommended()
    /** Lo que no hace: los chistes y quién es Nova son suyos, los de siempre. */
    val SKIP = setOf("c_chiste", "c_quien_eres", "c_ia", "c_si", "c_no", "c_saludo", "c_gracias", "c_despedida", "c_buenas_noches", "c_piropo")

    private val main = Handler(Looper.getMainLooper())
    /** (el modelo: cargar, completar, soltar; uno detrás de otro) */
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cerebro-grande").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val wait = Executors.newCachedThreadPool { r -> Thread(r, "nova-cerebro-grande-espera") }
    private val net = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cerebro-grande-descarga") }

    fun st(): Map<String, Any?>? = Json.obj(Prefs.get("bb"))
    fun on(): Boolean = Prefs.bool("bbOn", true)
    @Volatile var fails = 0
    fun dir(): File = File(Store.root.parentFile, "nova-cerebro").also { it.mkdirs() }
    /** Si esta compilación trae el motor del cerebro grande (llama.cpp). */
    fun included(): Boolean = Jni.available()
    fun hasClass(): Boolean = Jni.cls != null
    fun usable(): Boolean = st() != null && on() && included() && fails < 3
    fun speed(): Map<String, Any?>? = Json.obj(Prefs.get("bbSpeed"))
    fun check(): Map<String, Any?>? = Json.obj(Prefs.get("bbCheck"))

    class Dl(val label: String, val done: Long, val total: Long)
    var dl by mutableStateOf<Dl?>(null); private set
    var checking by mutableStateOf(false); private set
    var ver by mutableStateOf(0); private set
    private fun bump() { main.post { ver++ } }
    @Volatile private var dlStop = false
    @Volatile private var mem: Map<String, Any?>? = null

    // ---------------------------------------------------------------- el móvil
    private fun cpuFeatures(): String = try { File("/proc/cpuinfo").readLines().firstOrNull { it.startsWith("Features") }?.substringAfter(':')?.trim() ?: "" } catch (t: Throwable) { "" }
    /** El cerebro está compilado para ARMv8.2 con dotprod y fp16. */
    fun cpuOk(): Boolean {
        val f = " " + cpuFeatures() + " "
        val arm64 = Build.SUPPORTED_ABIS.isNotEmpty() && Build.SUPPORTED_ABIS[0] == "arm64-v8a"
        return arm64 && f.contains(" asimddp ") && (f.contains(" asimdhp ") || f.contains(" fphp "))
    }
    @Volatile private var ramCache = 0L
    /** La memoria del móvil en MB (la que dice Android; si no la dice, la de /proc/meminfo). */
    fun ramMb(): Long {
        if (ramCache > 0) return ramCache
        var r = try { val am = Nativo.act?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager; val mi = ActivityManager.MemoryInfo(); am?.getMemoryInfo(mi); mi.totalMem / 1048576 } catch (t: Throwable) { 0L }
        if (r <= 0) r = try { File("/proc/meminfo").useLines { ls -> ls.firstOrNull { it.startsWith("MemTotal:") }?.replace(Regex("[^0-9]"), "")?.toLongOrNull() ?: 0L } / 1024 } catch (t: Throwable) { 0L }
        if (r > 0) ramCache = r
        return r
    }
    /** (para «Copiar diagnóstico») la memoria, el procesador y los tamaños que se ofrecen. */
    fun diag(): String = "memoria ${ramMb()} MB (unos ${boxGb()} GB) · procesador ${if (cpuOk()) "compatible" else "no compatible"} · motor ${if (hasClass() && included()) "sí" else "no"} · " +
        "cerebro grande: ${current()?.id ?: "ninguno"} · se ofrecen: ${fits().joinToString(", ") { it.id }} · recomendado: ${recommended().id}"
    fun freeMb(): Long = try { dir().usableSpace / 1048576 } catch (t: Throwable) { 0 }
    fun partMb(id: String? = null): Long { if (id != null && Prefs.str("bbPart", "ligero") != id) return 0; val p = File(dir(), "$FILE.part"); return if (p.isFile) p.length() / 1048576 else 0 }

    // ---------------------------------------------------------------- el motor (llama.cpp), si está
    internal object Jni {
        val cls: Class<*>? = try { Class.forName("orbita.nova.NovaLlm") } catch (t: Throwable) { null }
        private val I = Int::class.javaPrimitiveType!!; private val L = Long::class.javaPrimitiveType!!; private val F = Float::class.javaPrimitiveType!!
        private fun m(name: String, vararg p: Class<*>) = cls!!.getMethod(name, *p)
        private val mLoad by lazy { m("nLoad", String::class.java, I, I) }
        private val mComplete by lazy { m("nComplete", L, ByteArray::class.java, ByteArray::class.java, I, F, F, I) }
        private val mErr by lazy { m("nLastError") }
        private val mInfo by lazy { m("nInfo", L) }
        private val mCancel by lazy { m("nCancel", L) }
        private val mFree by lazy { m("nFree", L) }
        private fun <T> call(f: () -> T): T = try { f() } catch (e: java.lang.reflect.InvocationTargetException) { throw e.targetException ?: e }
        fun available(): Boolean = try { cls != null && m("available").invoke(null) == true } catch (t: Throwable) { false }
        fun loadError(): String = try { (m("loadError").invoke(null) as? String) ?: "" } catch (t: Throwable) { "" }
        fun load(path: String, nCtx: Int, th: Int): Long = call { mLoad.invoke(null, path, nCtx, th) as Long }
        fun complete(h: Long, prompt: ByteArray, grammar: ByteArray?, max: Int, temp: Float, topP: Float, seed: Int): ByteArray? = call { mComplete.invoke(null, h, prompt, grammar, max, temp, topP, seed) as ByteArray? }
        fun lastError(): String = try { (mErr.invoke(null) as? String) ?: "" } catch (t: Throwable) { "" }
        fun info(h: Long): String = try { (mInfo.invoke(null, h) as? String) ?: "" } catch (t: Throwable) { "" }
        fun cancel(h: Long) { try { mCancel.invoke(null, h) } catch (ignored: Throwable) { } }
        fun free(h: Long) { try { mFree.invoke(null, h) } catch (ignored: Throwable) { } }
    }
    @Volatile private var handle = 0L
    @Volatile var loaded = false; private set
    @Volatile private var busy = 0
    private fun freeModel() { val h = handle; handle = 0; loaded = false; if (h != 0L) Jni.free(h) }

    // ---------------------------------------------------------------- arrancar (una vez: cargar el modelo y leer sus instrucciones)
    private val lock = Any()
    /** 0: sin cargar · 1: cargando · 2: listo */
    @Volatile private var state = 0
    @Volatile private var latch: CountDownLatch? = null
    fun init() {
        synchronized(lock) {
            if (state != 0 || !usable()) return
            state = 1; latch = CountDownLatch(1)
        }
        val l = latch
        exec.execute {
            try {
                if (!Jni.available()) throw IllegalStateException("el motor no está en esta versión: " + Jni.loadError())
                if (!cpuOk()) throw IllegalStateException("este móvil no es compatible")
                val f = File(dir(), FILE); if (!f.exists()) throw IllegalStateException("falta el modelo")
                if (handle == 0L) {
                    val cores = Runtime.getRuntime().availableProcessors()
                    // (7.0 beta 4 · más sitio: ahora también lee lo que sabe de ti)
                    val h = Jni.load(f.absolutePath, if (ramMb() >= 6000) 2560 else 2048, maxOf(2, minOf(4, cores / 2)))
                    if (h == 0L) throw IllegalStateException(Jni.lastError())
                    handle = h
                }
                // (lee las instrucciones de Nova una vez ahora: cada respuesta solo tiene que leer lo nuevo)
                try { Jni.complete(handle, prompt("hola").toByteArray(), null, 1, 0f, 0.9f, 0) } catch (ignored: Throwable) { }
                loaded = true; state = 2
            } catch (t: Throwable) {
                fails++; state = 0
                Nativo.note("cerebro grande: no arrancó (${(t.message ?: t.javaClass.simpleName).take(120)})")
            } finally { l?.countDown(); bump() }
        }
    }
    private fun waitReady(ms: Long): Boolean {
        init(); if (state == 2) return true
        val l = latch ?: return state == 2
        try { l.await(ms, TimeUnit.MILLISECONDS) } catch (ignored: InterruptedException) { }
        return state == 2
    }
    fun unload() { synchronized(lock) { state = 0 }; loaded = false; exec.execute { freeModel(); bump() } }

    /** Completa un texto (sin el hilo de la pantalla); si tarda más de «timeout», lo corta. */
    private fun complete(prompt: String, grammar: String?, max: Int = 110, temp: Double = 0.5, timeout: Long = 30000): String {
        busy++
        try {
            if (!waitReady(240000)) throw IllegalStateException("no arranca")
            val fu = exec.submit(Callable {
                val h = handle; if (h == 0L) throw IllegalStateException("el cerebro grande no está cargado")
                val out = Jni.complete(h, prompt.toByteArray(Charsets.UTF_8), grammar?.toByteArray(Charsets.UTF_8), max, temp.toFloat(), 0.9f, (Math.random() * 1e9).toInt())
                    ?: throw IllegalStateException(Jni.lastError())
                speedFrom(Jni.info(h))
                String(out, Charsets.UTF_8)
            })
            try { return fu.get(timeout, TimeUnit.MILLISECONDS) }
            catch (e: java.util.concurrent.TimeoutException) { Jni.cancel(handle); throw IllegalStateException("tiempo") }
            catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        } finally { busy-- }
    }
    private fun speedFrom(info: String) {
        try {
            val i = Json.obj(Json.parse(info)) ?: return
            val gen = Json.d(i["generated"]); val msGen = Json.d(i["msGen"]); if (gen <= 0 || msGen <= 0) return
            val tps = gen / (msGen / 1000); val sp = speed(); val prev = Json.d(sp?.get("tps"))
            val n = Json.d(sp?.get("n")).toInt() + 1
            val next = linkedMapOf<String, Any?>("tps" to if (prev > 0) prev * 0.7 + tps * 0.3 else tps, "n" to n)
            mem = next
            if (n % 3 == 1) Prefs.set("bbSpeed", next)
        } catch (ignored: Throwable) { }
    }
    private fun tps(): Double = Json.d((mem ?: speed())?.get("tps"))
    /** Lo que debería tardar en contestar, por lo que ha medido en este móvil. */
    fun expectMs(): Long { val c = check(); val ms = Json.d(c?.get("ms")); if (ms > 0) return ms.toLong(); val t = tps(); return if (t > 0) (1200 + 85 / t * 1000).toLong() else 9000 }
    /** El cerebro grande para charlar, solo si contesta en un tiempo razonable en este móvil. */
    fun quick(): Boolean = expectMs() <= 12000
    fun wordsLabel(): String { val t = tps(); return if (t > 0) " · piensa a unas ${maxOf(1, Math.round(t / 1.4))} palabras por segundo" else "" }

    // ---------------------------------------------------------------- lo que se le dice y lo que contesta
    private fun clean(s: String?) = (s ?: "").replace("<|", "<").replace(Regex("\\s+"), " ").trim()
    private val DAYS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    fun prompt(raw: String): String {
        val name = Nova.name()
        val sys = NbDatos.BB_SYSTEM.replaceFirst("{NAME}", name).replaceFirst("{PERSONA}", Nova.personaPrompt())
        val t = Player.current(); val c = Calendar.getInstance()
        val wl = try { Online.weatherLine().trim() } catch (e: Throwable) { "" }
        val recent = Ordenes.log().dropLast(1).takeLast(6).joinToString("\n") { m -> "${if (Json.s(m["who"]) == "me") "Usuario" else name}: ${clean(Json.s(m["text"])).take(160)}" }
        val known = try { clean(Saber.context(raw)) } catch (e: Throwable) { "" }
        val user = "Contexto: ${DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]}, ${c.get(Calendar.HOUR_OF_DAY)}:${Momento.pad(c.get(Calendar.MINUTE))}. " +
            (if (t != null) "Suena «${clean(t.title)}» de ${clean(t.artist)}." else "No suena nada.") + (if (wl.isNotEmpty()) " $wl" else "") + "\n" +
            (if (known.isNotEmpty()) "Lo que sabes del usuario: $known\n" else "") +
            (if (recent.isNotEmpty()) "Lo último que habéis hablado:\n$recent\n" else "") + "Ahora el usuario dice: «${clean(raw).take(300)}»"
        // (los Qwen3 «híbridos» piensan si no se les dice que no; el 4B Instruct 2507 nunca piensa)
        val noThink = if (current()?.think != false) "<think>\n\n</think>\n\n" else ""
        return "<|im_start|>system\n$sys<|im_end|>\n<|im_start|>user\n$user<|im_end|>\n<|im_start|>assistant\n$noThink"
    }
    fun parse(txt: String?): Map<String, String> {
        val o = LinkedHashMap<String, String>()
        for (line in (txt ?: "").split("\n")) { val m = Regex("^(accion|respuesta|detalle|oferta):\\s?(.*)$").find(line) ?: continue; o[m.groupValues[1]] = m.groupValues[2].trim() }
        return o
    }
    private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{E0020}-\\x{E007F}]|\\x{FE0F}|\\x{200D}|\\x{20E3}")
    /** Lo que dice en voz alta: sin emojis, dos frases como mucho y sin cifras que se haya podido inventar. */
    fun safe(text: String?, raw: String): String {
        var s = (text ?: "").replace(EMOJI, "").replace(Regex("\\s+"), " ").trim()
        val nums = Regex("\\d+").findAll(raw + " " + Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).map { it.value }.toSet()
        val parts = (Regex("[^.!?…]+[.!?…]*").findAll(s).map { it.value }.toList().ifEmpty { listOf(s) }).map { it.trim() }.filter { it.isNotEmpty() }
            .filter { p -> Regex("\\d+").findAll(p).none { it.value.length >= 3 && it.value !in nums } }
        s = parts.take(2).joinToString(" ").take(220).trim()
        return if (s.length >= 2) s else ""
    }
    /** Lo que cambia lo que suena necesita una palabra que lo respalde (el modelo se puede equivocar). */
    private val EVIDENCE = mapOf("saltar" to Regex("(otra|siguiente|pasa|salta|quita|cambia|next|no me gusta|aburr)"), "pausa" to Regex("(para |^para$|pausa|deten|silencio|calla|espera|momento)"),
        "remix" to Regex("(remix|remezcla|mashup|dj|pincha|mezcla(s|r)? (mis|las|varias|como)|cabina)"),
        "recordar" to Regex("(recuerd|acuerd|apunt|memoriz|olvid|sepas|ten en cuenta|me llamo|mi nombre|vivo|trabajo|estudio|cumple|tengo)"),
        "recuerdos" to Regex("(de mi|sobre mi|recuerdas|te acuerdas|sabes de|conoces)"),
        // 7.0 beta 5 · (en la prueba del ordenador, el ligero marcaba como favorita «¿me deseas suerte para mañana?»)
        "me_gusta" to Regex("(gust|favorit|encant|guarda|flip|mola|chifla|temaz|temon|joya|buen[ao]|bonit|pasada|brutal|chever|bacan|mejor|like|corazon)"))

    /** «bbThink»: lo que no entendió nada más (o una charla, si en este móvil va rápido). */
    fun think(raw: String, cleanText: String, done: (Boolean) -> Unit) {
        if (!usable()) { done(false); return }
        // 4.1 · cargando todavía (la primera vez, o al volver): Nova contesta con lo que sabe; la siguiente ya es suya
        if (!loaded) { init(); done(false); return }
        wait.execute {
            val res: Map<String, Any?>? = try {
                val o = parse(complete(prompt(raw), NbDatos.BB_GRAMMAR, timeout = maxOf(6000L, minOf(20000L, (expectMs() * 1.7).toLong()))))
                var a = (o["accion"] ?: "").trim(); val q = " " + Biblio.norm(raw) + " "
                if (a == "recordar" && Charla.askOnly(raw)) a = "charla"   // (7.0 beta 5 · ver Charla.askOnly)
                if (EVIDENCE[a]?.containsMatchIn(q) == false) null
                else mapOf("accion" to a, "detalle" to (o["detalle"] ?: ""), "respuesta" to safe(o["respuesta"], raw), "oferta" to safe(o["oferta"], raw))
            } catch (t: Throwable) { null }
            main.post { done(if (res == null) false else Charla.doSmart(res, raw, cleanText)) }
        }
    }

    // ---------------------------------------------------------------- la tarjeta: probarlo y comprobarlo
    class Try(val text: String, val ms: Long, val o: Map<String, String>?, val err: String?)
    var tryOut by mutableStateOf<Try?>(null); private set
    var trying by mutableStateOf(false); private set
    fun tryIt(text: String) {
        trying = true; tryOut = null
        wait.execute {
            val t0 = System.currentTimeMillis()
            val r = try { Try(text, 0, parse(complete(prompt(text), NbDatos.BB_GRAMMAR)), null) } catch (t: Throwable) { Try(text, 0, null, t.message ?: "") }
            val ms = System.currentTimeMillis() - t0
            main.post { trying = false; tryOut = Try(r.text, ms, r.o, r.err); ver++ }
        }
    }
    const val CHECK_V = 1
    fun runCheck(quiet: Boolean, done: ((Map<String, Any?>?) -> Unit)? = null) {
        if (!usable()) { done?.invoke(null); return }
        if (!quiet) checking = true
        wait.execute {
            var good = 0; var ms = 0L; var n = 0; var worst = 0L; var out: Map<String, Any?>? = null
            try {
                for (text in NbDatos.BB_TEST) {
                    val t0 = System.currentTimeMillis(); var o: Map<String, String>? = null
                    try { o = parse(complete(prompt(text), NbDatos.BB_GRAMMAR, timeout = 45000)) } catch (ignored: Throwable) { }
                    val d = System.currentTimeMillis() - t0; ms += d; n++; worst = maxOf(worst, d)
                    val a = o?.get("accion") ?: ""
                    if (a.isNotEmpty() && ((o?.get("respuesta") ?: "").isNotEmpty() || a != "charla")) good++
                }
                out = linkedMapOf("v" to CHECK_V, "good" to good, "n" to n, "ms" to Math.round(ms.toDouble() / maxOf(1, n)), "worst" to worst, "ts" to System.currentTimeMillis())
                Prefs.set("bbCheck", out)
            } catch (ignored: Throwable) { }
            main.post { checking = false; ver++; done?.invoke(out) }
        }
    }
    fun checkLine(): String {
        val c = check() ?: return ""; val n = Json.d(c["n"]).toInt(); if (n <= 0) return ""
        val ms = Json.d(c["ms"]); val good = Json.d(c["good"]).toInt()
        return "En la prueba contesta en ${Json.fixed(ms / 1000, 1).toString().replace('.', ',')} s de media" + (if (good < n) " (${n - good} de $n sin respuesta útil)" else "") +
            (if (ms > 12000) " · en este móvil va lento: Nova lo usa solo para lo que no entiende de otra forma" else "")
    }
    fun setOn(v: Boolean) {
        Prefs.set("bbOn", v); bump()
        Nativo.toast(if (v) "Nova usa su cerebro grande" else "Cerebro grande apagado")
        if (!v) unload()
    }
    fun ready(): Boolean = state != 0

    // ---------------------------------------------------------------- descargarlo (sigue donde se quedó) y borrarlo
    private fun find(md: Mdl): Map<String, Any?> {
        for (repo in md.repos) {
            try {
                val list = Json.list(Online.getJson("https://huggingface.co/api/models/$repo/tree/main", timeout = 12000)) ?: continue
                val f = list.mapNotNull { Json.obj(it) }.firstOrNull { Regex("(^|/)[^/]*q4_k_m\\.gguf$", RegexOption.IGNORE_CASE).containsMatchIn(Json.s(it["path"])) } ?: continue
                val lfs = Json.obj(f["lfs"])
                return mapOf("repo" to repo, "file" to Json.s(f["path"]), "size" to Json.d(lfs?.get("size") ?: f["size"]).toLong(), "sha" to Json.s(lfs?.get("oid")))
            } catch (ignored: Throwable) { }
        }
        return mapOf("repo" to md.repos[0], "file" to md.fallback, "size" to 0L, "sha" to "")
    }
    /** El que se está descargando (o el último que se eligió). */
    @Volatile var getting: Mdl? = null; private set
    fun install(id: String? = null) {
        if (dl != null) return
        if (!included()) { Nativo.toast("Esta versión de la app no trae el motor del cerebro grande"); return }
        if (!cpuOk()) { Nativo.toast("El procesador de este móvil no es compatible con el cerebro grande"); return }
        val md = byId(id); getting = md
        if (md !in fits()) { Nativo.toast("Este móvil no tiene memoria suficiente para el cerebro ${md.label.lowercase()}"); return }
        // (lo que quedó a medias de otro tamaño no sirve)
        if (Prefs.str("bbPart", "ligero") != md.id) File(dir(), "$FILE.part").delete()
        Prefs.set("bbPart", md.id)
        dlStop = false
        dl = Dl("Buscando el modelo…", 0, 0)
        net.execute {
            val m = find(md); val size = Json.d(m["size"]).toLong()
            val free = freeMb()
            // (si ya hay otro, se borra al acabar: mientras, hacen falta los dos)
            if (free > 0 && size > 0 && free * 1048576.0 < size * 1.05 + 150e6) { main.post { dl = null; Nativo.toast("No hay espacio suficiente: hacen falta unos ${Json.fixed((size * 1.05 + 150e6) / 1073741824.0, 1).toString().replace('.', ',')} GB libres", 4200) }; return@execute }
            val label = "Descargando el cerebro ${md.label.lowercase()} (${md.gb})"
            main.post { dl = Dl(label, 0, size) }
            try {
                val part = File(dir(), "$FILE.part"); val fin = File(dir(), FILE)
                var done = 0L; var last = 0L
                val got = Bajar.file("https://huggingface.co/${m["repo"]}/resolve/main/${m["file"]}", part, true, { dlStop }, { n ->
                    done += n; val now = System.currentTimeMillis()
                    if (now - last > 500) { last = now; val dd = done; main.post { dl = Dl(label, dd, if (size > 0) size else dd) } }
                }, size)
                if (size > 0 && got != size) throw IllegalStateException("la descarga se ha cortado")
                val sha = Json.s(m["sha"])
                if (sha.length == 64) {
                    val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(1 shl 16)
                    part.inputStream().use { inp -> while (true) { if (dlStop) throw InterruptedException(); val n = inp.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
                    if (md.digest().joinToString("") { "%02x".format(it) } != sha.lowercase()) { part.delete(); throw IllegalStateException("el archivo descargado no es correcto") }
                }
                exec.execute { freeModel() }
                if (fin.exists()) fin.delete()
                if (!part.renameTo(fin)) throw IllegalStateException("no se pudo guardar")
                Prefs.set("bb", linkedMapOf("model" to md.id, "repo" to Json.s(m["repo"]), "file" to Json.s(m["file"]), "size" to fin.length(), "ts" to System.currentTimeMillis()))
                Prefs.set("bbOn", true); Prefs.set("bbSpeed", null); Prefs.set("bbCheck", null); mem = null; fails = 0; synchronized(lock) { state = 0 }
                main.post { dl = null; ver++ }
                // arranca, mide lo rápido que va y se comprueba
                try { complete(prompt("Di hola en una frase."), NbDatos.BB_GRAMMAR, max = 40); mem?.let { Prefs.set("bbSpeed", it) } } catch (ignored: Throwable) { }
                runCheck(true) { main.post { ver++; Nativo.toast("Cerebro ${md.label.lowercase()} instalado"); Nativo.haptic(longArrayOf(0, 12)); Ordenes.say("Ya tengo mi cerebro ${md.label.lowercase()}. Ahora puedo charlar contigo con mis propias palabras.") } }
            } catch (e: InterruptedException) {
                main.post { dl = null; ver++ }
            } catch (t: Throwable) {
                main.post { dl = null; ver++; Nativo.toast("La descarga se ha cortado (${t.message ?: "sin conexión"}). Vuelve a tocar «Descargar» y seguirá donde se quedó.", 5200) }
            }
        }
    }
    fun pause() { dlStop = true }
    fun remove() {
        exec.execute { freeModel(); File(dir(), FILE).delete(); File(dir(), "$FILE.part").delete(); bump() }
        synchronized(lock) { state = 0 }
        Prefs.set("bb", null); Prefs.set("bbSpeed", null); mem = null; bump()
        Nativo.toast("Cerebro grande borrado")
    }

    // ---------------------------------------------------------------- con la app en segundo plano un rato, deja la memoria
    private var away = false
    private val hide = Runnable { if (Nativo.awake || !loaded || busy > 0) return@Runnable; away = true; unload() }
    fun onAway() { main.removeCallbacks(hide); main.postDelayed(hide, 90000) }
    fun onBack() {
        main.removeCallbacks(hide)
        if (away) { away = false; main.postDelayed({ if (Nativo.awake && usable() && state == 0) init() }, 2500) }
    }
    fun warm() { try { if (usable() && state == 0 && Nativo.awake) init() } catch (ignored: Throwable) { } }
}
