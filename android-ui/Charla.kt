package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.util.JsonReader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Fase 4, parte 2 · El cerebro de comprensión de Nova, ya todo en Android (lo de «NB» de la parte web): se descarga una
 * vez (el modelo de frases y sus piezas de palabras), arranca solo, prepara sus ejemplos (y los que le enseñas) y
 * entiende lo que le dices con tus palabras. Lo que hace con ello (actuar, preguntar si duda, ofrecer, charlar, pasárselo
 * a Claude o al cerebro grande) está más abajo, en «Charla».
 */
internal object Comprension {
    private val main = Handler(Looper.getMainLooper())
    /** (arrancar, preparar los ejemplos y lo aprendido: uno detrás de otro) */
    private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cerebro-uso").apply { priority = Thread.NORM_PRIORITY - 1 } }
    /** (la comprobación de «Ajustes», aparte de la conversación) */
    private val side = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cerebro-prueba").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val net = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cerebro-descarga") }

    fun st(): Map<String, Any?>? = Json.obj(Prefs.get("nb"))
    fun on(): Boolean = Prefs.bool("nbOn", true)
    fun dir(): File = File(Store.root.parentFile, "nova-cerebro-pequeno")
    @Volatile var fails = 0
    fun usable(): Boolean = st() != null && on() && fails < 3
    fun taught(): List<Map<String, Any?>> = Json.list(Prefs.get("nbTeach"))?.mapNotNull { Json.obj(it) } ?: emptyList()
    fun check(): Map<String, Any?>? = Json.obj(Prefs.get("nbCheck"))

    // ---------------------------------------------------------------- lo que enseña su tarjeta
    class Dl(val label: String, val done: Long, val total: Long)
    var dl by mutableStateOf<Dl?>(null); private set
    var prep by mutableStateOf<Double?>(null); private set
    var checking by mutableStateOf(false); private set
    var ver by mutableStateOf(0); private set
    private fun bump() { main.post { ver++ } }

    @Volatile var ms = 0L; private set
    @Volatile var dim = 0; private set
    @Volatile var intents: List<String> = emptyList(); private set
    @Volatile var cal: Mind.Cal? = null; private set
    @Volatile private var base: Pair<FloatArray, IntArray>? = null
    @Volatile private var dlStop = false
    @Volatile private var slow = 0

    // ---------------------------------------------------------------- arrancar (una vez; en segundo plano)
    private val lock = Any()
    /** 0: sin arrancar · 1: arrancando · 2: listo */
    @Volatile private var state = 0
    @Volatile private var latch: CountDownLatch? = null
    fun ready(): Boolean = state == 2 && Mind.loaded()

    fun init() {
        synchronized(lock) {
            if (state == 2 && !Mind.loaded()) state = 0
            if (state != 0 || st() == null) return
            state = 1; latch = CountDownLatch(1)
        }
        val l = latch
        work.execute {
            try { start(); state = 2 }
            catch (t: Throwable) {
                fails++; state = 0; base = null; cal = null
                val why = (t.message ?: t.javaClass.simpleName).take(120)
                Nativo.note("cerebro de comprensión: no arrancó ($why)")
                if (why.startsWith("falta")) Prefs.set("nb", null)
            } finally { l?.countDown(); bump() }
        }
    }
    /** Espera (como mucho «ms») a que esté listo: «nbWithin(nbInit(), …)». */
    fun waitReady(ms: Long): Boolean {
        init()
        if (state == 2) return true
        val l = latch ?: return state == 2
        try { l.await(ms, TimeUnit.MILLISECONDS) } catch (ignored: InterruptedException) { }
        return state == 2
    }
    private fun start() {
        val st = st() ?: throw IllegalStateException("falta el cerebro")
        val i = Mind.start(dir(), Json.s(st["prefix"]))
        ms = i.ms; dim = i.dim
        loadBank(st)
        checkSoon()
    }
    /** Lo suelta (se volverá a cargar cuando haga falta). */
    fun reset() { synchronized(lock) { state = 0 }; Mind.reset(); base = null; cal = null; bump() }

    // ---------------------------------------------------------------- sus ejemplos, en vectores (una vez; se guardan en el móvil)
    private fun hash(s: String): String { var h = 2166136261L.toInt(); for (ch in s) { h = h xor ch.code; h *= 16777619 }; return java.lang.Long.toString(h.toLong() and 0xFFFFFFFFL, 36) }
    private fun loadBank(st: Map<String, Any?>) {
        val keys = NbDatos.BANK.keys.filter { NbDatos.INTENTS.containsKey(it) }
        intents = keys
        val phrases = ArrayList<String>(); val labels = ArrayList<Int>()
        keys.forEachIndexed { i, k -> for (p in NbDatos.BANK[k]!!) { phrases.add(p); labels.add(i) } }
        val d = dim
        val f = File(dir(), "banco-" + hash(Json.s(st["repo"]) + Json.s(st["file"]) + NbDatos.BANK_SIG) + ".bin")
        var vecs: FloatArray? = null
        if (f.isFile && f.length() == phrases.size.toLong() * d * 4) {
            try {
                val bb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                vecs = FloatArray(bb.remaining()).also { bb.get(it) }
            } catch (ignored: Throwable) { }
        }
        if (vecs == null) {
            val v = FloatArray(phrases.size * d)
            main.post { prep = 0.0 }
            var i = 0
            while (i < phrases.size) {
                val part = Mind.vectors(phrases.subList(i, minOf(phrases.size, i + 24)))
                System.arraycopy(part, 0, v, i * d, part.size)
                i += 24
                val pr = minOf(1.0, i.toDouble() / phrases.size)
                main.post { prep = pr }
            }
            main.post { prep = null }
            try {
                dir().listFiles()?.filter { it.name.startsWith("banco-") }?.forEach { it.delete() }
                val bb = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN); for (x in v) bb.putFloat(x)
                val tmp = File(dir(), f.name + ".tmp"); tmp.writeBytes(bb.array()); tmp.renameTo(f)
            } catch (ignored: Throwable) { }
            vecs = v
        }
        base = vecs to labels.toIntArray()
        pushBank()
    }
    /** Los ejemplos y lo que le has enseñado, al cerebro (y sus umbrales, medidos sobre ellos). */
    private fun pushBank() {
        val b = base ?: return
        val its = intents; val d = dim
        val tl = taught().filter { its.contains(Json.s(it["i"])) }
        var tv = FloatArray(0)
        if (tl.isNotEmpty()) tv = try { Mind.vectors(tl.map { Json.s(it["t"]) }) } catch (t: Throwable) { FloatArray(0) }
        val n0 = b.second.size
        val all = FloatArray((n0 + tl.size) * d)
        System.arraycopy(b.first, 0, all, 0, minOf(b.first.size, n0 * d))
        System.arraycopy(tv, 0, all, n0 * d, minOf(tv.size, tl.size * d))
        val labels = IntArray(n0 + tl.size) { if (it < n0) b.second[it] else its.indexOf(Json.s(tl[it - n0]["i"])) }
        cal = Mind.setBank(all, labels, its.size, d)
    }

    // ---------------------------------------------------------------- entender una frase («nbClassify»; nunca en el hilo de la pantalla)
    class R(val ok: Boolean, val intent: String?, val second: String?, val s1: Double, val s2: Double, val conf: Double, val ms: Long, val taught: Boolean)
    private fun taughtExact(text: String): String? { val n = Biblio.norm(text); if (n.isEmpty()) return null; val f = taught().firstOrNull { Biblio.norm(Json.s(it["t"])) == n } ?: return null; val i = Json.s(f["i"]); return if (NbDatos.INTENTS.containsKey(i)) i else null }
    fun classify(text: String): R {
        if (!waitReady(6000)) throw IllegalStateException("tiempo")
        taughtExact(text)?.let { return R(true, it, null, 1.0, 0.0, 1.0, 0, true) }
        // 4.1 · nunca atascada: si no contesta en 4 s, Nova sigue sin él (y a la segunda, lo vuelve a arrancar)
        val h = try { Mind.classify(text.trim().take(300), 4000).also { slow = 0 } } catch (t: Throwable) { if (++slow >= 2) { slow = 0; reset() }; throw t }
        ms = h.ms
        val intent = intents.getOrNull(h.intent); val c = h.cal
        val risky = NbDatos.INTENTS[intent]?.risky == true
        val need = c.tau + (if (risky) 0.12 * c.spread else 0.0); val margin = c.margin * (if (risky) 2 else 1)
        val span = (c.pos - c.neg).let { if (it == 0.0) 1.0 else it }
        val conf = ((h.s1 - c.neg) / span).coerceIn(0.0, 1.0)
        return R(h.s1 >= need && h.s1 - h.s2 >= margin, intent, intents.getOrNull(h.second), h.s1, h.s2, conf, h.ms, false)
    }

    // ---------------------------------------------------------------- la comprobación de «Ajustes» (las frases de prueba)
    const val CHECK_V = 1
    fun runCheck(quiet: Boolean, done: ((Map<String, Any?>?) -> Unit)? = null) {
        if (!usable()) { done?.invoke(null); return }
        if (!quiet) checking = true
        side.execute {
            var out: Map<String, Any?>? = null
            try {
                if (waitReady(20000)) {
                    val known = intents.ifEmpty { NbDatos.INTENTS.keys.toList() }
                    var ok = 0; var sure = 0; var tms = 0L; var n = 0; val miss = ArrayList<String>()
                    for ((text, want) in NbDatos.TEST) {
                        if (!known.contains(want)) continue
                        val t0 = System.nanoTime(); var r: R? = null
                        try { r = classify(text) } catch (ignored: Throwable) { }
                        tms += (System.nanoTime() - t0) / 1_000_000; n++
                        if (r != null && r.intent == want) { ok++; if (r.ok) sure++ } else miss.add(text)
                    }
                    out = linkedMapOf("v" to CHECK_V, "ok" to ok, "sure" to sure, "n" to n, "ms" to Math.round(tms.toDouble() / maxOf(1, n)), "miss" to miss.take(6),
                        "ts" to System.currentTimeMillis(), "model" to Json.s(st()?.get("repo")), "eng" to "android")
                    Prefs.set("nbCheck", out)
                }
            } catch (ignored: Throwable) { }
            main.post { checking = false; ver++; done?.invoke(out) }
        }
    }
    /** 4.1 · una vez por modelo, sola, unos segundos después de arrancar. */
    private fun checkSoon() {
        fun due(): Boolean { val st = st() ?: return false; val c = check(); return c == null || Json.d(c["v"]).toInt() != CHECK_V || Json.s(c["model"]) != Json.s(st["repo"]) || Json.s(c["eng"], "web") != "android" }
        if (due()) main.postDelayed({ if (Nativo.awake && due()) runCheck(true) }, 12000)
    }
    fun checkLine(): String {
        val c = check() ?: return ""; val n = Json.d(c["n"]).toInt(); if (n <= 0) return ""
        val ms = Json.d(c["ms"]).toLong()
        return "En la prueba entiende ${Json.d(c["ok"]).toInt()} de $n frases" + (if (ms > 0) " · $ms ms cada una" else "") + (if (Json.s(c["eng"]) == "android") " · en Android" else "")
    }

    // ---------------------------------------------------------------- enseñarle («cuando digo esto, quiero decir aquello»)
    fun teach(text0: String, intent: String, auto: Boolean) {
        val text = text0.trim().take(120); if (text.isEmpty() || !NbDatos.INTENTS.containsKey(intent)) return
        val n = Biblio.norm(text)
        val list = taught().filter { Biblio.norm(Json.s(it["t"])) != n }.toMutableList()
        list.add(linkedMapOf("t" to text, "i" to intent)); Prefs.set("nbTeach", list.takeLast(150))
        if (base != null) work.execute { try { pushBank() } catch (ignored: Throwable) { } }
        bump()
        Nativo.toast(if (auto) "Aprendido: la próxima vez entenderé «$text» a la primera" else "Aprendido: «$text» es «${NbDatos.INTENTS[intent]!!.label}»", 3200); Nativo.haptic(longArrayOf(0, 8))
    }
    fun forget(i: Int) {
        val list = taught().toMutableList(); if (i !in list.indices) return
        list.removeAt(i); Prefs.set("nbTeach", list)
        if (base != null) work.execute { try { pushBank() } catch (ignored: Throwable) { } }
        bump()
    }

    // ---------------------------------------------------------------- descargarlo (una vez) y borrarlo
    private fun find(): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        for (m in NbDatos.MODELS) {
            try {
                val list = Json.list(Online.getJson("https://huggingface.co/api/models/${m.repo}/tree/main/onnx", timeout = 12000)) ?: continue
                val have = HashMap<String, Long>()
                for (f in list.mapNotNull { Json.obj(it) }) have[Json.s(f["path"])] = (Json.obj(f["lfs"])?.get("size") ?: f["size"]).let { Json.d(it).toLong() }
                val file = NbDatos.FILES.firstOrNull { have.containsKey(it) } ?: continue
                out.add(linkedMapOf("m" to m, "file" to file, "mb" to maxOf(1L, Math.round(have[file]!! / 1048576.0))))
            } catch (ignored: Throwable) { }
        }
        // (no se puede leer el catálogo: los archivos de siempre, directamente)
        return out.ifEmpty { NbDatos.MODELS.map { linkedMapOf("m" to it, "file" to NbDatos.FILES[0], "mb" to 118L) } }
    }
    private fun unigram(f: File): Boolean = try {
        JsonReader(InputStreamReader(f.inputStream(), Charsets.UTF_8)).use { jr ->
            jr.beginObject(); var ok = false
            while (jr.hasNext()) {
                if (jr.nextName() == "model") {
                    jr.beginObject()
                    while (jr.hasNext()) { if (jr.nextName() == "type") { ok = jr.nextString() == "Unigram"; break } else jr.skipValue() }
                    break
                } else jr.skipValue()
            }
            ok
        }
    } catch (t: Throwable) { false }

    fun install() {
        if (dl != null) return
        dlStop = false
        dl = Dl("Buscando el modelo…", 0, 0)
        net.execute {
            var installed = false
            try {
                val cands = find()
                var got: Map<String, Any?>? = null
                val d = dir(); d.mkdirs()
                for (c in cands) {
                    val m = c["m"] as NbDatos.Model; val mb = Json.d(c["mb"]).toLong()
                    val total = (17 + mb) * 1048576
                    var done = 0L; var last = 0L
                    val tick = { n: Long -> done += n; val now = System.currentTimeMillis(); if (now - last > 250) { last = now; val dd = done; main.post { dl = Dl("Descargando ${m.label}", dd, total) } } }
                    main.post { dl = Dl("Descargando ${m.label}", 0, total) }
                    try {
                        val tk = File(d, "tokenizer.json.part"); val mo = File(d, "modelo.onnx.part")
                        Bajar.file("https://huggingface.co/${m.repo}/resolve/main/tokenizer.json", tk, false, { dlStop }, tick)
                        if (!unigram(tk)) throw IllegalStateException("tokenizer")
                        Bajar.file("https://huggingface.co/${m.repo}/resolve/main/${c["file"]}", mo, false, { dlStop }, tick)
                        if (mo.length() < 100000) throw IllegalStateException("modelo")
                        got = c; break
                    } catch (t: Throwable) { if (dlStop) throw t }
                }
                if (got == null) throw IllegalStateException("descarga")
                // (lo de antes, fuera: también el motor de la parte web, que ya no hace falta)
                d.listFiles()?.filter { !it.name.endsWith(".part") }?.forEach { it.delete() }
                File(d, "tokenizer.json.part").renameTo(File(d, "tokenizer.json")); File(d, "modelo.onnx.part").renameTo(File(d, "modelo.onnx"))
                val m = got["m"] as NbDatos.Model
                Prefs.set("nb", linkedMapOf("repo" to m.repo, "file" to Json.s(got["file"]), "label" to m.label, "by" to m.by, "lic" to m.lic, "prefix" to m.prefix,
                    "mb" to Math.round(Json.d(got["mb"]) + 17), "ts" to System.currentTimeMillis(), "where" to "nativo"))
                Prefs.set("nbOn", true); fails = 0
                reset()
                installed = true
                main.post { dl = null; ver++ }
                if (!waitReady(240000)) throw IllegalStateException("no arranca")
                main.post {
                    ver++; Nativo.toast("Cerebro instalado"); Nativo.haptic(longArrayOf(0, 12))
                    Ordenes.say("Ya tengo cerebro nuevo. Ahora entiendo mejor lo que me dices: háblame con tus palabras.")
                }
            } catch (t: Throwable) {
                val stopped = dlStop
                dir().listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
                main.post {
                    dl = null; ver++
                    if (!stopped) Nativo.toast(if (installed || st() != null) "El cerebro se ha descargado pero no arranca en este móvil." else "No he podido descargar el cerebro. Comprueba tu conexión y vuelve a intentarlo.", 4200)
                }
            }
        }
    }
    fun cancel() { dlStop = true }
    fun remove() {
        reset()
        net.execute { dir().listFiles()?.forEach { it.delete() } }
        Prefs.set("nb", null); Charla.offer = null; bump()
        Nativo.toast("Cerebro borrado: Nova vuelve a entender solo las frases de siempre")
    }
    fun setOn(v: Boolean) {
        Prefs.set("nbOn", v); bump()
        Nativo.toast(if (v) "Nova usa su cerebro" else "Nova entiende solo las frases de siempre")
        if (v) init()
    }
    /** Al escribirle o hablarle, sus cerebros se van preparando (la primera respuesta ya no espera por ellos). */
    fun warm() { try { if (usable() && (state == 0 || (state == 2 && !Mind.loaded()))) init() } catch (ignored: Throwable) { } }
}

/** Descargar un archivo grande a disco, con su avance (y, si se pide, siguiendo donde se quedó). */
internal object Bajar {
    private fun open(url: String, from: Long): HttpURLConnection {
        var u = url
        repeat(6) {
            val c = URL(u).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 20000; c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "Orbita")
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            val code = c.responseCode
            if (code in 300..399) { val loc = c.getHeaderField("Location"); c.disconnect(); if (loc == null) throw IllegalStateException("redirección sin destino"); u = URL(URL(u), loc).toString(); return@repeat }
            return c
        }
        throw IllegalStateException("demasiadas redirecciones")
    }
    /** Baja «url» a «dest» (si «resume», sigue lo que ya hubiera). Devuelve los bytes del archivo. */
    fun file(url: String, dest: File, resume: Boolean, stop: () -> Boolean, onBytes: (Long) -> Unit, size: Long = 0): Long {
        var have = if (resume && dest.isFile) dest.length() else 0L
        if (!resume) dest.delete()
        if (size > 0 && have > size) { dest.delete(); have = 0 }
        if (size > 0 && have == size) return have
        val c = open(url, have)
        try {
            val code = c.responseCode
            if (code == 416 && size > 0 && have == size) return have
            if (code != 200 && code != 206) throw IllegalStateException("el servidor respondió $code")
            if (code == 200 && have > 0) { have = 0; dest.delete() }
            if (have > 0) onBytes(have)
            RandomAccessFile(dest, "rw").use { out ->
                out.seek(have)
                c.inputStream.use { inp ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        if (stop()) throw InterruptedException("cancelada")
                        val n = inp.read(buf); if (n <= 0) break
                        out.write(buf, 0, n); onBytes(n.toLong())
                    }
                }
            }
        } finally { c.disconnect() }
        return dest.length()
    }
}

/**
 * Lo que Nova hace con lo que le dices cuando no es una orden de siempre (lo de «brainRoute», «nbThink», «nbAct»… de la
 * parte web): lo que entendió su cerebro, lo hace; si duda, pregunta; ofrece cosas («¿te pongo algo tranquilo?» → «vale»);
 * recuerda lo último que le pediste («hazme otra»); charla con sus frases, y lo que pide palabras de verdad, con tu clave
 * de Claude o con su cerebro grande.
 */
object Charla {
    private val main = Handler(Looper.getMainLooper())
    private val think = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-charla") }
    /** Lo que Nova acaba de ofrecer (un minuto): {rec, now} · {confirm, text} · {surprise} · {req, hint, sleep}; y «until». */
    @Volatile var offer: Map<String, Any?>? = null
    @Volatile private var ctx: Map<String, Any?>? = null
    @Volatile var last: Map<String, Any?>? = null
    @Volatile private var gen = 0

    private val FREE = setOf("c_como_estas", "c_que_haces", "c_chiste", "c_triste", "c_feliz", "c_cansado", "c_aburrido", "c_gustos", "c_enfado", "c_ia", "c_quien_eres")
    private val MUSIC_RE = Regex("(^| )(pon|ponme|ponnos|pones|poner|pondrias|pongas|quiero (oir|escuchar)|escuchar|musica|cancion|canciones|temas|playlist|algo (de|para|con|que)|mezcla)( |$)")
    private val YES = Regex("^(si|vale|venga|dale|ok|okay|claro|va|bueno|perfecto|de acuerdo|por favor|porfa|por que no|me parece bien|adelante|hazlo|claro que si)( (si|por favor|porfa|gracias|venga|va|claro|vale|nova|dale|perfecto))*$")
    private val NO = Regex("^(no|nop|nah|no gracias|mejor no|dejalo|ahora no|paso|no hace falta|nada|olvidalo|no no|no te preocupes)( (gracias|vale|nova))*$")
    private val QUICK = listOf(
        Regex("^(muchas |mil )?gracias( .*)?$|^te lo agradezco") to "c_gracias", Regex("^(que tal|como estas|como te va|que tal estas|como andas|todo bien)( .*)?$") to "c_como_estas",
        Regex("^(buenas noches|me voy a dormir|me voy a la cama|a dormir)$") to "c_buenas_noches", Regex("^(hola|buenas|buenos dias|buenas tardes|hey|holi)( .*)?$") to "c_saludo",
        Regex("^(adios|hasta luego|hasta manana|hasta pronto|nos vemos|chao|chau)( .*)?$") to "c_despedida", Regex("^(quien eres|como te llamas|que eres|presentate)$") to "c_quien_eres",
        Regex("(cuentame|dime|sabes|cuenta) (un|algun|otro) chiste|^un chiste$") to "c_chiste", Regex("^(eres (la mejor|genial|muy maja|muy buena|un amor)|te quiero|me encantas)$") to "c_piropo",
        Regex("^(eres (una )?(persona|real|un robot|una ia|una inteligencia artificial))$") to "c_ia", Regex("^(me aburro|que aburrimiento|estoy aburrid[oa])$") to "c_aburrido",
        Regex("^(estoy|que dia|vaya dia|uf)?.{0,20}(reventad[oa]|agotad[oa]|cansad[oa]|muert[oa] de sueno|sin energia)( .*)?$") to "c_cansado",
        Regex("^(estoy|me siento|hoy estoy) (triste|fatal|mal|de bajon|hecho polvo|hecha polvo)( .*)?$") to "c_triste",
        Regex("^(estoy|me siento|hoy estoy) (muy )?(feliz|contento|contenta|genial|de buen humor)( .*)?$") to "c_feliz"
    )
    private val ENDS_Q = Regex("\\?\\s*$")

    fun usable(): Boolean = Comprension.usable()
    private fun now() = System.currentTimeMillis()
    private fun say(t: String) = Ordenes.say(t)
    private fun pick(l: List<String>) = Cerebro.pickFresh(l)
    fun quick(q: String): String? = QUICK.firstOrNull { it.first.containsMatchIn(q) }?.second
    /** Un sí o un no, sin más. */
    fun siONo(q: String): Boolean = YES.containsMatchIn(q) || NO.containsMatchIn(q)
    private fun noTeEntiendo() = pick(listOf("No te he entendido bien. ¿Me lo dices de otra forma? Por ejemplo: «pon algo tranquilo» o «sáltate esta».", "Uy, eso no lo he pillado. Prueba con otras palabras, o di «ayuda» para ver ideas."))
    private fun dontKnow() = pick(listOf("Eso todavía no lo sé. Puedo ponerte música, cambiar lo que suena o contarte cosas de un artista. Di «ayuda» para ver ideas.", "Uy, eso se me escapa. Pídeme música o pregúntame por lo que suena, que de eso sé mucho."))

    /** Lo que se acaba de pedir como mezcla (para «hazme otra»). */
    fun ctxMix(request: String, hint: String) { ctx = mapOf("kind" to "mix", "request" to request, "hint" to hint, "ts" to now()) }

    // ---------------------------------------------------------------- lo que suena a música
    private fun libArtist(q: String): String? {
        val qq = " $q "
        for (a in Cerebro.pool(free = true).map { it.artist }.toSet()) { val k = Biblio.artistKey(a); if (k.length >= 3 && qq.contains(" $k ")) return a }
        return null
    }
    private val NOT_NAME = Regex(" (este|esta|ese|esa|esto|eso|ellos|ellas|el|ella|la|lo|quien|que|donde|como|cuando|es|son|era|canta|cantan|grupo|banda|artista|cantante|cancion|canciones|musica|tema|temas|disco|discos|historia|vida|carrera|biografia|mi|mis|tu|tus|nada|algo|todo|esta cancion) ")
    /** «háblame de La Oreja de Van Gogh», «¿qué sabes de la historia de Queen?»: el primer «de …» que parece un nombre. */
    fun artistIn(raw: String, q: String): String? {
        libArtist(q)?.let { return it }
        val s = raw.replace(Regex("[?!.¿¡]+\\s*$"), "").trim()
        val first = Regex("(?:^|\\s)(?:de|del|sobre)\\s+([^?¿!¡.,;:]{2,40})$", RegexOption.IGNORE_CASE).find(s)
        val lastM = Regex(".*\\s(?:de|del|sobre)\\s+([^?¿!¡.,;:]{2,40})$", RegexOption.IGNORE_CASE).find(s)
        for (m in listOf(first, lastM)) {
            if (m == null) continue
            val name = m.groupValues[1].trim()
            val core = (" " + Biblio.norm(name) + " ").replace(Regex("^ (el|la|los|las) "), " ")
            if (core.trim().length < 2 || NOT_NAME.containsMatchIn(core)) continue
            return name
        }
        return null
    }
    /** Le pide música («pon», «quiero oír», «algo para…»). */
    fun pide(q: String): Boolean = MUSIC_RE.containsMatchIn(q)
    /** 9.0 · Pide que elija ella la música: «pon algo tranquilo», «rock y pop», «una hora de fiesta», «lo mejor de Queen». Lo demás no se convierte en una mezcla: antes, «mi perro se llama Toby» ponía veinte canciones. */
    private fun quiereMusica(q: String): Boolean = Entiende.pide(q) != null || Entiende.musica(q, Cerebro::esEstilo) || q.split(" ").size <= 5 && libArtist(q) != null

    // ---------------------------------------------------------------- ofertas: «¿te pongo algo tranquilo?» → «vale»
    fun offer(q: String): Boolean {
        val o = offer ?: return false
        if (now() > Json.d(o["until"])) { offer = null; return false }
        // (9.0 beta 3 · «ayer tenías un examen, ¿qué tal fue?» → «aprobé»)
        if (o["cita"] != null) {
            val r = Citas.responde(q); if (r == 0) return false
            Mascota.siente(if (r > 0) "c_feliz" else "c_triste")
            if (r > 0) { say(pick(listOf("¡Cuánto me alegro! ¿Lo celebramos con algo animado?", "¡Qué bien! Eso hay que celebrarlo. ¿Te pongo algo alegre?"))); ofrece("m_animar") }
            else { say(pick(listOf("Vaya, lo siento. ¿Te pongo algo que te acompañe?", "Otra vez será. ¿Te pongo algo para animarte?"))); ofrece("m_triste") }
            return true
        }
        // (9.0 beta 3 · lo que ofrece su memoria: «ponlas», «bórralas»; y «olvídalo», cuando pregunta si lo olvida, puede ser las dos cosas)
        val rec = (o["recuerdo"] as? Recordar.R)?.let { Recordar.responde(q, it) } ?: 0
        if (rec == 2) { offer = o + ("until" to now() + 60000); say("¿Lo borro de mi memoria o lo dejamos como está? Dime «bórralo» o «déjalo»."); return true }
        if (rec == 1 || YES.containsMatchIn(q) || o["busca"] != null && BUSCALA.containsMatchIn(q)) { offer = null; doOffer(o); return true }
        if (NO.containsMatchIn(q)) { offer = null; say(if (o["confirm"] != null) pick(listOf("Vale. ¿Me lo dices de otra forma?", "Entendido, no era eso. Prueba a decírmelo con otras palabras.")) else pick(listOf("Vale, como quieras.", "Sin problema.", "De acuerdo, aquí sigo."))); return true }
        return false   // otra cosa: la oferta se queda un minuto, por si el cerebro oye un «sí» con otras palabras
    }
    private val BUSCALA = Regex("^(si )?(busca(la|lo|los|las|mela|melo|lo ahi)?|mira(lo|la)?)( (en|por) (internet|la red|youtube))?$")
    private fun doOffer(o: Map<String, Any?>) {
        (o["recuerdo"] as? Recordar.R)?.let { Libreta.acepta(it); return }
        (o["busca"] as? String)?.let { Buscar.otraVez(it); return }
        val rec = o["rec"] as? String
        if (rec != null) { val i = Recos.list().indexOfFirst { Json.s(it["id"]) == rec }; if (i >= 0) { if (o["now"] == true) Recos.play(i, false) else Recos.offerDo(rec) }; return }
        val confirm = o["confirm"] as? String
        if (confirm != null) { val text = Json.s(o["text"]); act(confirm, text, Biblio.norm(text), text); Comprension.teach(text, confirm, true); return }
        if (o["surprise"] == true) { Mezclas.create(surprise = true, autoplay = true); return }
        val req = Json.s(o["req"]); if (req.isNotEmpty()) Ordenes.mixFromChat(req, Json.s(o["hint"]))
        val sl = o["sleep"]; if (sl != null) main.postDelayed({ Player.setSleep(Json.s(sl)) }, 1500)
    }
    /** Acaba de ofrecer esa música: un «sí» la pone. */
    fun ofrece(it: String, ms: Long = 60_000) { offer = offerMix(it) + ("until" to now() + ms) }
    private fun offerMix(it: String, extra: Map<String, Any?> = emptyMap()): Map<String, Any?> = linkedMapOf<String, Any?>("req" to (NbDatos.OFFER_REQ[it] ?: ""), "hint" to (NbDatos.INTENTS[it]?.run ?: "")).apply { putAll(extra) }

    // ---------------------------------------------------------------- 3.4 · lo que le acabas de pedir, y sus detalles
    // 6.2 b4 · «hazme un remix», «DJ Nova remix»: la ventana para elegir las canciones (con la que suena ya elegida)
    private val REMIX_RE = Regex("(^| )(hazme|haz|hacer|hagamos|crea|creame|crear|monta|montame|montar|prepara|preparame|quiero|me haces|puedes hacer|podrias hacer|un) (un |una |otro |el )?(remix|remezcla)( |$)|^(dj )?nova remix$|^remix$")
    private val PIDE_RE = Regex("^(convierte|conviertela|conviertelo|conviertelas|transforma|transformala|transformalo|transformalas|remezcla|remezclala|remezclalo|remezclalas|versiona|versionala)( esta| esa| estas| esas| la| el| las| mi| mis)?( cancion| canciones| tema| temas| musica| pop| rock| balada| mezcla)? (en|a|al|como|estilo|version|a lo|al estilo) ")
    // (8.2 beta 2 · «hazla deep house», «pásala a big room», «conviértemela en techno»: con un género, convertirla)
    private val PIDE2_RE = Regex("^(hazla|hazlo|hazmela|hazmelo|pasala|pasalo|pasamela|pasamelo|conviertemela|conviertemelo|transformamela|transformamelo)( en| a| al| como| estilo| version| a lo| al estilo)? ")
    fun follow(q: String): Boolean {
        val t = Player.current(); val c = ctx?.takeIf { now() - Json.d(it["ts"]) < 20 * 60000 }
        // 7.0 b2 · «abre la cabina», «la cabina de DJ»: la Cabina como la dejaste, o elegir las canciones para abrirla
        // (8.0 · ahora se llama el Estudio: «abre el estudio», «llévame al estudio», «el estudio de Nova»)
        if (Regex("(^| )(la )?cabina( de (dj|diyei|nova))?$").containsMatchIn(q) ||
            Regex("^((abre|abreme|abrir|ir|ve|vamos|llevame|quiero ir|entra|entrar)( a)?l? )(el )?estudio( de (dj|diyei|nova))?$|^(el )?estudio de (dj|diyei|nova)$").containsMatchIn(q)) {
            if (Cabina.plan != null || Cabina.busy) { say(pick(listOf("Aquí tienes el Estudio, como lo dejaste.", "Vamos al Estudio."))); main.postDelayed({ Ventanas.open("cabina") }, 600) }
            else { say(pick(listOf("En el Estudio montas tú el remix, con efectos, y yo te ayudo. Elige tus canciones y toca «Montarlo yo en el Estudio».", "¡Vamos! Elige las canciones del remix y toca «Montarlo yo en el Estudio»."))); main.postDelayed({ Remix.open() }, 600) }
            return true
        }
        // (8.0 fase 5 · «convierte esta pop en techno melódico y mantén la voz»: también es pedir un remix, si dice cómo)
        val pd = NovaRemix.Pide.de(q)
        if (REMIX_RE.containsMatchIn(q) || (PIDE_RE.containsMatchIn(q) && (pd.perso >= 0 || pd.style >= 0)) || (PIDE2_RE.containsMatchIn(q) && pd.perso >= 0)) {
            if (Remix.busy) { say(pick(listOf("Ya estoy en ello: el remix va por la mitad. Te aviso al acabar.", "Estoy terminando tu remix. ¡Un momento!"))); Remix.open(); return true }
            // 7.0 · «hazme un remix de reguetón», «un remix chill»…: con ese estilo ya elegido. 8.0 fase 5: y con su
            // personalidad, «melódico», la voz, lo largo… (lo que entiende de tus palabras, que se quedan en «Pídeselo»)
            val ent = pd.texto()
            // (8.2 beta 2 · «conviértela en deep house»: con un género y su banda basta una canción, la que suena)
            val gen = if (pd.perso >= 0 && !pd.sinBanda && (pd.convierte || PIDE2_RE.containsMatchIn(q))) NovaRemix.PTITULO[pd.perso] else ""
            if (gen.isNotEmpty()) say(if (t != null && Remix.usable(t)) pick(listOf("¡Hecho! Te la paso entera a $gen, con mi banda. Toca «Convertir a $gen».", "Me encanta: «${Remix.spokenTitle(t.title)}» en $gen. Toca «Convertir a $gen» y mi banda toca encima."))
                else "¡Hecho! Elige la canción que quieres pasar a $gen y toca «Convertir a $gen». Si eliges dos o más, te hago un remix en $gen.")
            else if (ent.isNotEmpty()) say(pick(listOf("¡Hecho! $ent. Te propongo parejas que casan: elige una, o las que tú quieras.", "Me encanta la idea: $ent. Mira las parejas que te propongo, o elige tú las canciones.", "¡Vamos! $ent. Elige la pareja que más te guste y lo monto como un DJ.")))
            else say(pick(listOf("¡Vamos a montar un remix! Te propongo parejas que casan: elige una, o las que tú quieras.", "¡Me encanta! Mira las parejas que te propongo, o elige tú hasta quince canciones.", "¡Hecho! Elige la pareja que más te guste y yo me encargo del resto.")))
            // (9.0 beta 4 · «conviértela en…»: ella sola, ya en «¿Cómo lo quieres?»; sin ninguna sonando, a elegirla. Lo demás, con las parejas que propone)
            val ella = if (gen.isNotEmpty()) t?.takeIf { Remix.usable(it) }?.id else null
            Libreta.cumplido(); main.postDelayed({ if (Remix.mashup) Remix.pickModo("remix"); Remix.open(ella, nova = ella != null); if (pd.algo()) Remix.ponPide(q); if (ella != null) Remix.irPaso(2) else if (gen.isNotEmpty()) RemixDuo.eligeTu() }, 600)
            return true
        }
        if (c != null && c["kind"] == "mix" && Regex("^(hazme |ponme |pon )?otra( mezcla)?( (igual|parecida|asi|como esa|del mismo estilo|distinta|diferente))$|^(hazme|ponme) otra( mezcla)?$|^otra mezcla$|^(mas de lo mismo|repite la mezcla)$").containsMatchIn(q)) {
            say(pick(listOf("Marchando otra.", "Va, otra en la misma onda.", "Otra, con canciones distintas."))); Ordenes.mixFromChat(Json.s(c["request"]), Json.s(c["hint"])); return true
        }
        if (Regex("^(y )?(que sea|hazla|ponla|hazlo|que la mezcla sea) (sin fin|infinita|sin parar)$|^(que no (se acabe|pare)( la musica| la mezcla)?)$|^sin fin$").containsMatchIn(q)) {
            if (Player.source == "mix" && Player.queue.isNotEmpty()) {
                if (Player.mixEndless == null) Player.mixEndless = if (c != null && c["kind"] == "mix") mapOf("text" to Json.s(c["request"])) else if (t != null && !t.net) mapOf("like" to t.id) else emptyMap<String, Any?>()
                say("Hecho: esta mezcla ya no se acaba. Iré añadiendo más en la misma onda."); return true
            }
            if (t != null && !t.net) { Cerebro.moreLikeThis(); return true }
            return false
        }
        if (t != null && !t.net && t.artist.isNotEmpty() && Regex("^(pon |ponme )?(mas|otra|otras) (canciones |cosas |temas )?(de|del) (este|esta|ese|esa|el|ella|ellos|ellas)( (artista|grupo|cantante|banda))?$|^mas de (el|ella|ellos|ellas)$").containsMatchIn(q)) {
            Ordenes.mixFromChat("canciones de ${t.artist}"); return true
        }
        val sk = Regex("^(salta|saltate|pasa|pasate|adelanta)( las?)? (\\d{1,2}|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez) (canciones|temas)$").find(q)
        if (sk != null && t != null) {
            val n = NbDatos.NUM[sk.groupValues[3]] ?: (sk.groupValues[3].toIntOrNull() ?: 1)
            val k = minOf(n, Player.queue.size - Player.qi - 1)
            if (k < 1) { Player.next(false); return true }
            Player.skipAhead(k); Ordenes.corto("Me salto ${if (k == 1) "una" else k.toString()}."); return true
        }
        return false
    }

    // ---------------------------------------------------------------- lo que no es una orden de siempre
    /** «brainRoute»: true si se encarga (lo hace en segundo plano y contesta en la conversación). */
    fun route(raw: String, q: String, clean: String): Boolean {
        if (!Comprension.usable() && !Ia.ready() && !CerebroGrande.usable()) {
            quick(q)?.let { chat(it); return true }
            if (siONo(q)) { chat(if (YES.containsMatchIn(q)) "c_si" else "c_no"); return true }
            if (quiereMusica(q)) return false
            say(if (ENDS_Q.containsMatchIn(raw)) dontKnow() else noTeEntiendo()); return true
        }
        think(raw, q, clean)
        return true
    }

    /** 7.0 beta 4 · Si ya ha acabado con lo último que se le dijo (para hacer la segunda parte de «sube el volumen y salta esta»). */
    @Volatile private var doneGen = 0
    fun idle(): Boolean = doneGen >= gen
    private fun think(raw: String, q: String, clean: String) {
        val g = ++gen
        val slowR = Runnable { if (g == gen) Nova.setBubble("Pensando…", Nova.name()) }
        main.postDelayed(slowR, 700)
        // 9.0 · en la conversación, sus tres puntos mientras lo piensa (si tarda algo más de un momento)
        val puntos = Runnable { if (g == gen && !idle()) UiState.chatPiensa = true }; main.postDelayed(puntos, 240)
        val end = { main.removeCallbacks(slowR); main.removeCallbacks(puntos); doneGen = maxOf(doneGen, g); if (idle()) UiState.chatPiensa = false }
        think.execute {
            var r: Comprension.R? = null
            if (Comprension.usable()) r = try { Comprension.classify(raw) } catch (t: Throwable) { null }
            // 7.0 beta 4 · una frase larga («hoy he tenido un día horrible, ponme algo tranquilo»): si no la tiene clara
            // entera, mira cada trozo (lo que se pide, antes que lo que se cuenta)
            if (r != null && !r.ok) try {
                val parts = clauses(raw)
                if (parts.size > 1) {
                    val got = parts.mapNotNull { c -> try { Comprension.classify(c).takeIf { it.ok && it.intent != null } } catch (t: Throwable) { null } }
                    val best = got.sortedWith(compareBy<Comprension.R>({ if (it.intent!!.startsWith("c_")) 1 else 0 }, { -it.conf })).firstOrNull()
                    if (best != null) r = best
                }
            } catch (ignored: Throwable) { }
            main.post {
                if (g != gen) { end(); return@post }
                last = linkedMapOf("text" to raw, "ts" to now(), "ok" to (r?.ok == true), "intent" to r?.intent, "conf" to r?.conf, "s1" to r?.s1, "s2" to r?.s2, "taught" to (r?.taught == true))
                if (r != null && r.ok && r.intent != null) {
                    val it = r.intent
                    if (FREE.contains(it)) { smart(raw, clean, it) { done -> if (!done && g == gen) act(it, raw, q, clean); end() }; return@post }
                    act(it, raw, q, clean); end(); return@post
                }
                val k = quick(q)
                if (k != null && !smartOn(k)) { chat(k); end(); return@post }
                if (r != null && ask(r, raw, q)) { end(); return@post }
                val rest = {
                    if (g == gen) {
                        // 3.4: solo lo que suena a música se convierte en una mezcla; lo demás, dice que no lo ha entendido
                        if (quiereMusica(q)) Ordenes.mixFromChat(clean) else say(if (ENDS_Q.containsMatchIn(raw)) dontKnow() else noTeEntiendo())
                    }
                    end()
                }
                if (!(MUSIC_RE.containsMatchIn(q) && !ENDS_Q.containsMatchIn(raw))) smart(raw, clean, k) { done -> if (done) end() else rest() }
                else rest()
            }
        }
    }

    /** Los trozos de una frase larga (por sus comas, puntos y «pero», «así que», «y luego»), de dos palabras o más. */
    fun clauses(raw: String): List<String> {
        if (raw.trim().split(Regex("\\s+")).size < 6) return emptyList()
        return raw.split(Regex("[,.;:!?¡¿]+|\\s+(pero|asi que|así que|y luego|y después|y despues|porque|o sea)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.split(Regex("\\s+")).size >= 2 }.take(4)
    }
    /** «Recuerda que…» con otras palabras: lo apunta (sin la parte de «recuerda»). */
    private fun remember(raw: String, q: String) {
        if (Saber.command(q, raw)) return
        val t = raw.replace(Regex("^\\s*((oye|bueno|pues|y)[\\s,]+)?((recuerda(lo|me)?|acuérdate|acuerdate|apúnta(te|lo)|apunta(te|lo)?|memoriza|no (te )?olvides|que no se te olvide|ten en cuenta|quiero que sepas)( de)?( que)?[\\s:,]*)", RegexOption.IGNORE_CASE), "").trim()
        if (t.length < 3) { say("¿Qué quieres que recuerde?"); return }
        Saber.addFact(Cerebro.cap(t))
        say(pick(listOf("Apuntado. Lo recordaré.", "Hecho, me lo guardo.", "Vale, no se me olvida.")) + " Lo tienes en «Lo que sé de ti».")
    }

    /**
     * 7.0 beta 5 · (lo que enseñó la prueba del ordenador) una pregunta sin «recuerda», «apunta»… no es para apuntar
     * nada («¿cómo me llamo?», «¿me deseas suerte para mañana?»): solo se contesta.
     */
    fun askOnly(raw: String): Boolean = (raw.contains('?') || raw.contains('¿')) && !Regex("(recuerd|acuerd|apunt|anota|memoriz|olvid|ten en cuenta|guarda|sepas)").containsMatchIn(Biblio.norm(raw))

    /** Lo que entendió, hecho. */
    fun act(it: String, raw: String, q: String, clean: String) {
        val meta = NbDatos.INTENTS[it]; val t = Player.current()
        if (it.startsWith("m_")) { Ordenes.mixFromChat(clean, meta?.run ?: ""); return }
        if (it.startsWith("c_")) { chat(it); return }
        offer = null
        when (it) {
            "repetir" -> { if (t == null) { say("Ahora mismo no suena nada."); return }; Cumple.orden(Entiende.Dicho(Entiende.Que.PRINCIPIO), clean); return }
            "artista" -> { Ordenes.aboutArtist(artistIn(raw, q) ?: (if (t != null && !t.net) t.artist else null)); return }
            "recuerdos" -> { Saber.show(); return }
            // 7.0 beta 4 · un remix, la Cabina y «recuerda que…» dichos con tus palabras
            "remix" -> { follow("hazme un remix " + q); return }
            "cabina" -> { follow("la cabina"); return }
            "recordar" -> { remember(raw, q); return }
            "sorpresa" -> { Libreta.cumplido(); Mezclas.create(surprise = true, autoplay = true); return }
            "favoritas", "descubrir" -> { Ordenes.mixFromChat(clean, meta?.run ?: ""); return }
        }
        val run = meta?.run
        if (!run.isNullOrEmpty()) Ordenes.runAsBrain(run) else Ordenes.mixFromChat(clean)
    }

    /** 3.4 · Cuando el cerebro no está seguro, pregunta en vez de adivinar; un «sí» lo hace y le enseña la frase. */
    private fun ask(r: Comprension.R, raw: String, q: String): Boolean {
        val it = r.intent ?: return false; val a = NbDatos.ASK[it] ?: return false
        if (r.ok || r.conf < 0.5 || r.taught) return false
        if (MUSIC_RE.containsMatchIn(q) || q.split(" ").size > 9) return false
        offer = mapOf("confirm" to it, "text" to raw, "until" to now() + 60000)
        say(a)
        return true
    }

    /** Sus propias respuestas, según su forma de ser (nada inventado: solo lo que sabe la app). */
    fun chat(it: String) {
        val t = Player.current(); val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); val p = Nova.persona(); val name = Nova.name()
        fun by(o: Map<String, List<String>>) = o[p] ?: o["cercana"]!!
        fun sayO(opts: List<String>, of: Map<String, Any?>? = null) { say(pick(opts)); offer = of?.let { LinkedHashMap(it).apply { put("until", now() + 60000) } } }
        val buenas = if (h < 6) "Buenas noches" else if (h < 13) "Buenos días" else if (h < 21) "Buenas tardes" else "Buenas noches"
        val top = try { Memoria.stats(30).artists.firstOrNull()?.name } catch (e: Throwable) { null }
        val yo = Saber.name().let { n -> if (n.isNotEmpty()) ", ${n.split(" ").first()}" else "" }
        Mascota.siente(it)
        when (it) {
            "c_saludo" -> return sayO(by(mapOf(
                "cercana" to listOf("¡Hola$yo! $buenas. ¿Qué te apetece escuchar?", "¡Hola$yo! Aquí estoy. ¿Te pongo algo?", "¡$buenas$yo! ¿Qué tal todo?"),
                "energica" to listOf("¡Hola, hola! ¿Subimos el volumen?", "¡$buenas! ¿Lo damos todo?"), "tranquila" to listOf("Hola. $buenas.", "Hola, aquí estoy. Con calma."),
                "graciosa" to listOf("¡Hola! Pensaba que no me ibas a hablar nunca.", "¡$buenas! Tu DJ favorita al aparato."), "breve" to listOf("Hola.", "¡Buenas!"))))
            "c_como_estas" -> return sayO(by(mapOf("cercana" to listOf("¡Muy bien! Con música todo va mejor. ¿Y tú?", "Genial, pinchando para ti. ¿Qué tal tú?"), "energica" to listOf("¡A tope! ¿Y tú qué tal?"), "tranquila" to listOf("Muy bien, tranquila. ¿Y tú?"), "graciosa" to listOf("Pues aquí, rodeada de canciones. Podría ser peor: podría ser una tostadora."), "breve" to listOf("Bien. ¿Y tú?"))))
            "c_gracias" -> return sayO(by(mapOf("cercana" to listOf("¡A ti!", "Para eso estoy.", "¡Un placer!"), "energica" to listOf("¡A ti, máquina!"), "tranquila" to listOf("De nada.", "Un placer."), "graciosa" to listOf("De nada. Acepto propinas en forma de canciones nuevas."), "breve" to listOf("De nada."))))
            "c_despedida" -> return sayO(by(mapOf("cercana" to listOf("¡Hasta luego! Aquí te espero con música.", "¡Nos vemos! Que vaya bien."), "energica" to listOf("¡Hasta la próxima! ¡Sigue con energía!"), "tranquila" to listOf("Hasta luego. Cuídate."), "graciosa" to listOf("¡Adiós! No me cambies por otra DJ."), "breve" to listOf("¡Hasta luego!"))))
            "c_buenas_noches" -> return sayO(by(mapOf("cercana" to listOf("Buenas noches. ¿Te pongo algo suave que se apague solo en media hora?"), "energica" to listOf("¡Buenas noches! ¿Algo suavecito para dormir, que se apague en media hora?"), "tranquila" to listOf("Que descanses. ¿Te dejo algo suave que se apague en media hora?"), "graciosa" to listOf("Buenas noches. ¿Te canto una nana? Mejor te pongo música suave, que se apague en media hora."), "breve" to listOf("Buenas noches. ¿Algo suave, media hora?"))), offerMix("m_relax", mapOf("sleep" to "30")))
            "c_quien_eres" -> return sayO(listOf("Soy $name, tu DJ. Elijo y mezclo tu música, te cuento cosas de los artistas y recuerdo lo que te gusta.", "Me llamo $name. Pincho para ti, aprendo tus gustos y vivo dentro de Órbita."))
            "c_que_haces" -> return if (t != null) sayO(listOf("Pinchando «${t.title}» para ti.", "Aquí, escuchando «${t.title}» contigo.")) else sayO(listOf("Esperando a que me pidas algo. ¿Te pongo una mezcla sorpresa?"), mapOf("surprise" to true))
            "c_chiste" -> return sayO(listOf("¿Qué hace una abeja en el gimnasio? ¡Zumba!", "¿Qué le dice un techo a otro? Techo de menos.", "¿Cuál es el café más peligroso del mundo? El ex-preso.", "¿Qué le dice una iguana a su hermana gemela? Somos iguanitas.", "¿Cómo se despiden los químicos? Ácido un placer.", "¿Qué le dice un pez a otro? Nada, nada.", "¿Qué le dice un semáforo a otro? No me mires, que me estoy cambiando.", "¿Cuál es el colmo de una DJ? Quedarse sin batería en mitad del mejor tema."))
            "c_piropo" -> return sayO(by(mapOf("cercana" to listOf("¡Gracias! Tú sí que tienes buen gusto.", "¡Qué bonito! Me lo apunto."), "energica" to listOf("¡Gracias! ¡Así da gusto pinchar!"), "tranquila" to listOf("Gracias, de verdad."), "graciosa" to listOf("Lo sé, lo sé. Pero dímelo más, que me sube la batería."), "breve" to listOf("¡Gracias!"))))
            "c_enfado" -> return sayO(listOf("Vaya, lo siento. Aún estoy aprendiendo: dímelo con otras palabras y lo intento otra vez. Y si te entiendo mal, puedes enseñarme en Ajustes, en mi apartado.", "Perdona. Dime qué querías y lo arreglo. Si me equivoco con alguna frase, enséñamela en Ajustes, en mi apartado."))
            "c_aburrido" -> return sayO(listOf("¿Te pongo una mezcla sorpresa para animarte?", "¿Y si te sorprendo con una mezcla?"), mapOf("surprise" to true))
            "c_triste" -> return sayO(listOf("Vaya, lo siento mucho. ¿Quieres que te ponga algo que te acompañe?", "Siento que estés así. ¿Te pongo música tranquila para acompañarte?"), offerMix("m_triste"))
            "c_cansado" -> return sayO(listOf("Te entiendo. ¿Te pongo algo tranquilo para descansar un rato?", "Pues a recargar pilas. ¿Algo suave?"), offerMix("m_relax"))
            "c_feliz" -> return sayO(listOf("¡Qué alegría! ¿Lo celebramos con algo animado?", "¡Me encanta oír eso! ¿Te pongo algo alegre?"), offerMix("m_animar"))
            "c_gustos" -> return sayO(if (top != null) listOf("Me gusta casi todo, pero tengo debilidad por lo que más pones tú: últimamente, $top.", "Mi trabajo es que me guste lo que te gusta a ti. Y este mes eso es mucho $top.") else listOf("Me gusta casi todo. Mi trabajo es descubrir lo que te gusta a ti."))
            "c_ia" -> return sayO(listOf("Soy una inteligencia artificial que vive en tu móvil. No soy una persona, pero te escucho y aprendo lo que te gusta.", "No soy una persona: soy una IA. Eso sí, una IA con muy buen oído."))
            "c_si" -> { val o = offer; if (o != null && now() < Json.d(o["until"])) { offer = null; doOffer(o); return }; return sayO(listOf("¡Genial!", "¡Perfecto!")) }
            "c_no" -> { offer = null; return sayO(listOf("Vale.", "De acuerdo.")) }
        }
        say(dontKnow())
    }

    // ---------------------------------------------------------------- con clave de Claude o con el cerebro grande
    private val CLOUD_LIST = "mezcla (quiere escuchar algo: un ánimo, una actividad, un estilo o un artista), mas_movida, mas_tranquila, parecidas (más como la que suena), saltar, anterior, pausa, seguir, me_gusta (le gusta la que suena), no_mas (no quiere volver a oírla), subir_volumen, bajar_volumen, que_suena, por_que (por qué has puesto esta), artista (quiere saber de un artista: su nombre en «detalle»), tiempo, letra, radio, resumen (de su semana), recuerdos (qué sabes de él), sorpresa, cancion (quiere oír una canción o un artista concreto de su música: el título o el nombre en «detalle»), remix (quiere un remix de DJ con sus canciones), recordar (te pide que recuerdes algo suyo: lo que hay que recordar, en «detalle»), charla (cualquier otra cosa)"
    private val DAYS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    private fun claude(raw: String, clean: String, done: (Boolean) -> Unit) {
        val t = Player.current(); val c = Calendar.getInstance()
        val name = Nova.name()
        val recent = Ordenes.log().dropLast(1).takeLast(8).joinToString("\n") { m -> "${if (Json.s(m["who"]) == "me") "Usuario" else name}: ${Json.s(m["text"])}" }
        val wl = try { Online.weatherLine().trim() } catch (e: Throwable) { "" }
        val prompt = "Eres $name, la DJ de Órbita, una app de música en el móvil. ${Nova.personaPrompt()}\n" +
            "Ahora es ${DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]} y son las ${c.get(Calendar.HOUR_OF_DAY)}:${Momento.pad(c.get(Calendar.MINUTE))}. ${if (t != null) "Está sonando «${t.title}» de ${t.artist}." else "Ahora no suena nada."} $wl\n" +
            (Saber.context(raw, 1200).let { if (it.isNotEmpty()) "Lo que sabes del usuario: $it\n" else "" }) +
            (if (recent.isNotEmpty()) "Lo último que habéis hablado:\n$recent\n" else "") + "El usuario te acaba de decir: «$raw»\n\n" +
            "Decide qué hacer y contesta. Acciones posibles: $CLOUD_LIST.\n" +
            "Devuelve solo un JSON así: {\"accion\": \"...\", \"detalle\": \"...\", \"respuesta\": \"...\", \"oferta\": \"...\"}\n" +
            "- \"respuesta\": lo que dirás en voz alta, en español, una o dos frases cortas y naturales, sin emojis ni listas.\n" +
            "- No inventes datos de artistas ni de canciones (fechas, premios, discos, cifras). Si te preguntan por un artista, usa la acción \"artista\".\n" +
            "- Si te cuenta cómo se siente, contesta con cariño. Si le ofreces música en la respuesta (sin ponerla todavía), escribe en \"oferta\" qué pondrías, en pocas palabras; si no, déjala vacía."
        val job = Executors.newSingleThreadExecutor().let { ex -> ex.submit(java.util.concurrent.Callable { Ia.json(prompt, cancellable = false, readMs = 12000) }).also { ex.shutdown() } }
        think.execute {
            val r = try { job.get(12, TimeUnit.SECONDS).first } catch (e: Throwable) { job.cancel(true); null }
            main.post { done(if (r != null) doSmart(r, raw, clean) else false) }
        }
    }
    /** La respuesta de un cerebro «que piensa» (Claude o el cerebro grande), hecha. */
    fun doSmart(r: Map<String, Any?>, raw: String, clean: String): Boolean {
        val t = Player.current(); val a = Json.s(r["accion"]).trim().lowercase(); val det = Json.s(r["detalle"]).trim().take(80)
        val resp = Json.s(r["respuesta"]).replace(Regex("\\s+"), " ").trim().take(300); val off = Json.s(r["oferta"]).trim().take(80)
        if (a == "charla" || a.isEmpty()) {
            if (resp.isEmpty()) return false
            say(resp); offer = if (off.isNotEmpty()) mapOf("req" to off, "until" to now() + 60000) else null; return true
        }
        if (a == "mezcla") { Ordenes.mixFromChat(clean, det); return true }
        if (a == "artista") { Ordenes.aboutArtist(det.ifEmpty { if (t != null && !t.net) t.artist else null }); return true }
        // 7.0 beta 4 · una canción o un artista de tu música (si no está, lo dice: nunca se la inventa)
        if (a == "cancion") {
            val tr = if (det.isNotEmpty()) Recuerdos.resolveTarget(det) else null
            when (Json.s(tr?.get("type"))) {
                "track" -> { Libreta.cumplido(); val id = Json.s(tr!!["value"]); if (Player.current() == null) Player.playQueue(listOf(id), 0) else { Player.playNext(id); Player.next(false) }; say(resp.ifEmpty { "Marchando ${Json.s(tr["name"])}." }) }
                "artist" -> { if (resp.isNotEmpty()) chatOnly(resp); Ordenes.mixFromChat("canciones de ${Json.s(tr!!["name"])}") }
                "genre" -> { if (resp.isNotEmpty()) chatOnly(resp); Ordenes.mixFromChat(clean, det) }
                else -> say(if (det.isNotEmpty()) "No encuentro «$det» en tu música. ¿Te pongo algo parecido?" else "¿Qué canción quieres?").also { if (det.isNotEmpty()) offer = mapOf("req" to det, "until" to now() + 60000) }
            }
            return true
        }
        if (a == "remix") { follow("hazme un remix " + Biblio.norm("$det $raw")); return true }
        if (a == "recordar") {
            val q = Biblio.norm(raw)
            if (Saber.command(q, raw)) return true
            if (askOnly(raw)) { if (resp.isEmpty()) return false; say(resp); return true }
            if (det.length < 3) return false
            // y si lo que dice que apunta no tiene nada que ver con la frase, se apunta la frase (no lo que se ha inventado)
            val dw = Biblio.norm(det).split(" ").filter { it.length >= 4 }.toSet()
            if (dw.isNotEmpty() && q.split(" ").none { it in dw }) { remember(raw, q); return true }
            Saber.addFact(Cerebro.cap(det)); say(resp.ifEmpty { "Apuntado. Lo recordaré." }); return true
        }
        if (a == "recuerdos") { Saber.show(); return true }
        val it = NbDatos.CLOUD[a] ?: a
        if (!NbDatos.INTENTS.containsKey(it) || it.startsWith("c_")) { if (resp.isNotEmpty()) { say(resp); return true }; return false }
        act(it, raw, Biblio.norm(raw), clean); return true
    }
    /** Lo que dice en la conversación, sin voz (cuando enseguida habla otra cosa: la mezcla que se presenta). */
    private fun chatOnly(text: String) = Ordenes.chatAdd("nova", text)
    /** Quién piensa cuando lo de siempre y el cerebro de comprensión no bastan: Claude (con clave) o el cerebro grande. */
    private fun smartOn(it: String): Boolean = if (Ia.ready()) FREE.contains(it) else CerebroGrande.usable() && FREE.contains(it) && !CerebroGrande.SKIP.contains(it) && CerebroGrande.quick()
    private fun smart(raw: String, clean: String, it: String?, done: (Boolean) -> Unit) {
        if (Ia.ready()) { claude(raw, clean, done); return }
        // 4.1 · para charlar Nova ya tiene sus respuestas: el cerebro grande solo si en este móvil va rápido; para lo que
        // nada más entendió, siempre
        if (CerebroGrande.usable() && !(it != null && CerebroGrande.SKIP.contains(it)) && (it == null || CerebroGrande.quick())) { CerebroGrande.think(raw, clean, done); return }
        done(false)
    }
}
