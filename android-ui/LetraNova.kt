package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 8.4 beta 10 · La letra sacada por Nova escuchando la canción (en el karaoke, para las que no tienen letra).
 *
 * Usa Whisper «small» de OpenAI (licencia MIT; en ONNX, de onnx-community en Hugging Face): se baja una vez (unos 215 MB,
 * mejor con wifi) y funciona sin internet. Escucha la voz que el karaoke ya ha separado (sin la música se entiende mucho
 * mejor) y escribe la letra con sus tiempos; se guarda como la letra de la canción (la ves también en el reproductor, y
 * la puedes corregir en «Letra» › «Editar»). El motor es [NovaWhisper] (android-player).
 */
internal object LetraNova {
    private const val REPO = "https://huggingface.co/onnx-community/whisper-small/resolve/36050c46d777d46dc4b5f43f6d90574fc38f8732/"
    /** Lo que se baja: (dónde, cómo se guarda, tamaño, huella SHA-256). */
    private val ARCHIVOS = listOf(
        listOf(REPO + "onnx/encoder_model_q4.onnx", "encoder.onnx", 66182104L, "9f088ad0fe15ba2cf094c9fb22ac7fe1111fc9ef317c1e4d1f6a3bca38a931ba"),
        listOf(REPO + "onnx/decoder_model_merged_int8.onnx", "decoder.onnx", 156750845L, "ec07c3cbb64172c39791e26ee870a65ac22b458c36722bfe2776b3dbf741e0c9"),
        listOf(REPO + "tokenizer.json", "tokenizer.json", 2480466L, "27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566"))
    const val MB = 215
    private val main = Handler(Looper.getMainLooper())

    var ver by mutableIntStateOf(0); private set
    /** El modelo: "" sin bajar · "bajando" · "comprobando" · "lista" */
    var modelo by mutableStateOf(""); private set
    var bajado by mutableFloatStateOf(0f); private set
    var errModelo by mutableStateOf(""); private set
    /** Escuchando: "" · "esperando" (a que el karaoke acabe de separar la voz) · "escuchando" · "hecha" · "nada" (no ha entendido nada) · "error" */
    var estado by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var para by mutableStateOf(""); private set          // la canción (id)
    var idioma = ""; private set
    @Volatile private var stop = false
    @Volatile private var gen = 0
    // (para las pruebas y el diagnóstico)
    @Volatile var ultMs = 0L; @Volatile var ultFrases = 0; @Volatile var ultTexto = ""; @Volatile var ultErr = ""

    fun dir(): File = File(Store.root.parentFile, "nova-whisper").also { it.mkdirs() }
    fun lista(): Boolean = ARCHIVOS.all { File(dir(), it[1] as String).length() == it[2] as Long } && Prefs.str("whisperOk", "").isNotEmpty()
    private var cargado = false
    fun ensure() { if (!cargado) { cargado = true; modelo = if (lista()) "lista" else ""; ver++ } }

    /** Bajarlo (sigue donde se quedó si se cortó). */
    fun bajar() {
        if (modelo == "bajando" || modelo == "comprobando") return
        if (lista()) { modelo = "lista"; ver++; return }
        stop = false; errModelo = ""; modelo = "bajando"; bajado = 0f; ver++
        Thread({
            try {
                val total = ARCHIVOS.sumOf { it[2] as Long }
                var antes = 0L
                for (a in ARCHIVOS) {
                    val url = a[0] as String; val nombre = a[1] as String; val size = a[2] as Long; val sha = a[3] as String
                    val fin = File(dir(), nombre)
                    if (fin.length() == size) { antes += size; continue }
                    val part = File(dir(), "$nombre.part")
                    var hecho = if (part.isFile) part.length() else 0L; var last = 0L
                    val base = antes
                    val got = Bajar.file(url, part, true, { stop }, { n ->
                        hecho += n; val now = System.currentTimeMillis()
                        if (now - last > 300) { last = now; val f = ((base + hecho) / total.toDouble()).toFloat().coerceIn(0f, 1f); main.post { bajado = f } }
                    }, size)
                    if (got != size) throw IllegalStateException("la descarga se ha cortado")
                    main.post { modelo = "comprobando" }
                    val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(1 shl 16)
                    part.inputStream().use { inp -> while (true) { if (stop) throw InterruptedException(); val n = inp.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
                    if (md.digest().joinToString("") { "%02x".format(it) } != sha) { part.delete(); throw IllegalStateException("el archivo descargado no es correcto") }
                    if (fin.exists()) fin.delete()
                    if (!part.renameTo(fin)) throw IllegalStateException("no se ha podido guardar")
                    antes += size
                    main.post { modelo = "bajando" }
                }
                Prefs.set("whisperOk", "small-1")
                main.post { modelo = "lista"; bajado = 1f; ver++; Nativo.toast("Ya puedo sacar letras escuchando"); Nativo.haptic(longArrayOf(0, 12)) }
            } catch (e: InterruptedException) {
                main.post { modelo = ""; bajado = 0f; ver++ }
            } catch (e: Throwable) {
                val msg = e.message ?: e.javaClass.simpleName
                Nativo.note("letra nova: descarga: $msg")
                main.post { modelo = ""; bajado = 0f; errModelo = "No he podido descargarlo ($msg). Vuelve a probar con conexión."; ver++ }
            }
        }, "orbita-whisper-bajar").start()
    }
    fun cancelar() { stop = true }
    fun borrar() {
        stop = true
        for (a in ARCHIVOS) { File(dir(), a[1] as String).delete(); File(dir(), "${a[1]}.part").delete() }
        Prefs.set("whisperOk", null); modelo = ""; bajado = 0f; ver++
    }

    /**
     * Sacar la letra de t escuchando su voz separada (voz: mono, 16 bits, 44,1 kHz; la del karaoke). En su hilo; al
     * acabar, se guarda como la letra de la canción y listo() la vuelve a cargar.
     */
    fun sacar(t: Track, voz: File, listo: () -> Unit) {
        if (estado == "escuchando") return
        if (!lista()) { modelo = ""; ver++; return }
        val my = ++gen
        para = t.id; estado = "escuchando"; prog = 0f; ultErr = ""; ver++
        Thread({
            val t0 = System.currentTimeMillis()
            try {
                // la voz, a 16 kHz (lo que oye Whisper)
                val n = (voz.length() / 2).toInt()
                val x = FloatArray(n)
                java.io.BufferedInputStream(java.io.FileInputStream(voz), 1 shl 16).use { inp ->
                    val b = ByteArray(1 shl 15); var i = 0
                    while (i < n) { val r = inp.read(b, 0, minOf(b.size, (n - i) * 2)); if (r <= 0) break; var k = 0; while (k + 1 < r) { x[i++] = ((b[k].toInt() and 0xff) or (b[k + 1].toInt() shl 8)).toShort() / 32768f; k += 2 } }
                }
                val y = a16k(x, Karaoke.SR)
                val canta = NovaLetra.canta(NovaLetra.fuerza(voz, Karaoke.SR, Long.MAX_VALUE))
                val hilos = Runtime.getRuntime().availableProcessors().let { if (it >= 8) 4 else if (it >= 4) 3 else 2 }
                val w = NovaWhisper(dir(), hilos)
                val fr = try {
                    w.escucha(y, canta, "") { f -> main.post { if (my == gen) prog = f.coerceIn(0f, 1f) }; my == gen && !stop }
                } finally { idioma = w.idioma; w.close() } ?: return@Thread
                val vs = NovaWhisper.versos(fr, canta)
                ultMs = System.currentTimeMillis() - t0; ultFrases = vs.size; ultTexto = vs.joinToString(" / ") { it.texto }.take(400)
                Nativo.note("letra nova: ${vs.size} versos en ${ultMs / 1000} s (idioma $idioma)")
                if (vs.size < 2) { main.post { if (my == gen) { estado = "nada"; ver++ } }; return@Thread }
                val lrc = NovaWhisper.lrc(vs)
                val r = Letras.mk(t.id, lrc, "nova") ?: throw IllegalStateException("letra vacía")
                Store.putRec("lyrics", t.id, Json.str(r))
                main.post { if (my == gen) { estado = "hecha"; prog = 1f; ver++; Letras.recarga(t); listo() } }
            } catch (e: Throwable) {
                ultErr = "${e.javaClass.simpleName}: ${e.message}"
                Nativo.note("letra nova: $ultErr")
                main.post { if (my == gen) { estado = "error"; ver++ } }
            }
        }, "orbita-whisper").start()
    }
    /** Dejar de escuchar (al cerrar el karaoke). */
    fun parar() { gen++; if (estado == "escuchando" || estado == "esperando") { estado = ""; ver++ } }
    /** Que la saque en cuanto el karaoke acabe de quitarle la voz. */
    fun espera(t: Track) { para = t.id; estado = "esperando"; ver++ }

    /** De sr a 16 kHz (con un filtro sencillo para que no se cuelen agudos). */
    fun a16k(x: FloatArray, sr: Int): FloatArray {
        val m = (x.size.toLong() * NovaWhisper.SR / sr).toInt(); val y = FloatArray(m)
        val r = sr.toDouble() / NovaWhisper.SR
        for (i in 0 until m) {
            val q = i * r; val q0 = q.toInt(); var s = 0.0; var c = 0
            for (k in q0 - 1..q0 + 2) if (k >= 0 && k < x.size) { s += x[k]; c++ }
            y[i] = (s / maxOf(1, c)).toFloat()
        }
        return y
    }

    // ---------------------------------------------------------------- (pruebas)
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "whisperBajar" -> bajar()
            "whisperBorrar" -> borrar()
            // (pruebas: sacar la letra de un .wav cualquiera, mono, 16 bits)
            "whisperPrueba" -> {
                val f = File(o.optString("wav")).let { if (it.isAbsolute) it else File(Store.root.parentFile, it.path) }
                val my = ++gen; estado = "escuchando"; prog = 0f; ultErr = ""; ver++
                Thread({
                    val t0 = System.currentTimeMillis()
                    try {
                        val b = f.readBytes(); val sr = ((b[24].toInt() and 0xff) or ((b[25].toInt() and 0xff) shl 8) or ((b[26].toInt() and 0xff) shl 16))
                        val n = (b.size - 44) / 2; val x = FloatArray(n) { ((b[44 + 2 * it].toInt() and 0xff) or (b[45 + 2 * it].toInt() shl 8)).toShort() / 32768f }
                        val y = a16k(x, sr)
                        val hilos = Runtime.getRuntime().availableProcessors().let { if (it >= 8) 4 else if (it >= 4) 3 else 2 }
                        val w = NovaWhisper(dir(), hilos)
                        val fr = try { w.escucha(y, null, o.optString("idioma"), null) } finally { idioma = w.idioma; w.close() } ?: emptyList()
                        ultMs = System.currentTimeMillis() - t0; ultFrases = fr.size; ultTexto = fr.joinToString(" / ") { it.texto }.take(400)
                        main.post { if (my == gen) { estado = if (fr.isEmpty()) "nada" else "hecha"; ver++ } }
                    } catch (e: Throwable) { ultErr = "${e.javaClass.simpleName}: ${e.message}"; main.post { if (my == gen) { estado = "error"; ver++ } } }
                }, "orbita-whisper-prueba").start()
            }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("modelo", modelo).put("bajado", bajado.toDouble()).put("err", errModelo).put("lista", lista()).put("estado", estado)
        .put("prog", prog.toDouble()).put("idioma", idioma).put("ms", ultMs).put("frases", ultFrases).put("texto", ultTexto).put("ultErr", ultErr)
}
