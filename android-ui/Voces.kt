package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * 7.0 beta 3 · Voces separadas: el modelo que saca la voz de una canción (NovaVoces, en android-player) se descarga una
 * vez (30 MB, de las descargas públicas de Ultimate Vocal Remover en GitHub; si falla, de las de sherpa-onnx) y se
 * comprueba que está entero. Con él, Nova puede quitar la voz de la que se va en un paso, hacer mashups (la voz de una
 * sobre la música de otra) y, en la Cabina, dejar una canción sin su voz.
 *
 * [on]: si Nova lo usa en sus remix (se recuerda). [separator] lo abre para un remix (hay que cerrarlo al acabar: ocupa
 * unos 500 MB mientras separa).
 */
internal object Voces {
    const val FILE = "UVR_MDXNET_1_9703.onnx"
    const val MB = 30
    /** De dónde se baja (el mismo modelo; cada copia con su tamaño y su huella). */
    private val SRC = listOf(
        Triple("https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR_MDXNET_1_9703.onnx", 29704436L, "229ad3bb96a037e89d8ed86732d6d3675856e6a07c3e3f02896eac01ec7ee4be"),
        Triple("https://github.com/k2-fsa/sherpa-onnx/releases/download/source-separation-models/UVR_MDXNET_1_9703.onnx", 29704740L, "1edd6f6891afd845cdc5b325d008075007ccffa6965861ae88411396d60fcc03"))

    var ver by mutableIntStateOf(0); private set
    /** "" sin descargar · "bajando" · "comprobando" · "lista" */
    var state by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var err by mutableStateOf(""); private set
    var on by mutableStateOf(true); private set
    @Volatile private var stop = false
    private val main = Handler(Looper.getMainLooper())
    // (para las pruebas y el diagnóstico: lo último que separó)
    @Volatile var lastRuns = 0; @Volatile var lastMs = 0L; @Volatile var lastSecs = 0.0; @Volatile var lastErr = ""; @Volatile var from = ""

    fun dir(): File = File(Store.root.parentFile, "nova-voces").also { it.mkdirs() }
    fun file(): File = File(dir(), FILE)
    /** Que esté descargado y entero (se comprobó al bajarlo: aquí, su tamaño). */
    fun ready(): Boolean { val f = file(); return f.isFile && SRC.any { it.second == f.length() } && Prefs.str("vocesOk", "").isNotEmpty() }
    /** Nova lo puede usar en el remix ahora. */
    fun usable(): Boolean { ensure(); return on && ready() }
    /** Lo mismo, para la pantalla (sin mirar el archivo: con lo que ya se sabe). */
    fun canUi(): Boolean { ensure(); return on && state == "lista" }
    private var loaded = false
    fun ensure() { if (!loaded) { loaded = true; load() } }

    fun load() { on = Prefs.bool("vocesOn", true); state = if (ready()) "lista" else if (state == "bajando" || state == "comprobando") state else ""; ver++ }
    fun pickOn(v: Boolean) { on = v; Prefs.set("vocesOn", v); ver++ }

    /** Descargarlo (sigue donde se quedó si se cortó). */
    fun download() {
        if (state == "bajando" || state == "comprobando") return
        if (ready()) { state = "lista"; return }
        stop = false; err = ""; state = "bajando"; prog = 0f; ver++
        Thread({
            var lastE = ""
            for ((url, size, sha) in SRC) {
                if (stop) break
                val part = File(dir(), "$FILE.part")
                try {
                    // (si lo que había a medias era de la otra copia, no vale)
                    if (part.isFile && part.length() > size) part.delete()
                    var done = if (part.isFile) part.length() else 0L; var last = 0L
                    val got = Bajar.file(url, part, true, { stop }, { n ->
                        done += n; val now = System.currentTimeMillis()
                        if (now - last > 300) { last = now; val f = (done / size.toDouble()).toFloat().coerceIn(0f, 1f); main.post { prog = f } }
                    }, size)
                    if (got != size) throw IllegalStateException("la descarga se ha cortado")
                    main.post { state = "comprobando" }
                    val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(1 shl 16)
                    part.inputStream().use { inp -> while (true) { if (stop) throw InterruptedException(); val n = inp.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
                    if (md.digest().joinToString("") { "%02x".format(it) } != sha) { part.delete(); throw IllegalStateException("el archivo descargado no es correcto") }
                    val fin = file(); if (fin.exists()) fin.delete()
                    if (!part.renameTo(fin)) throw IllegalStateException("no se ha podido guardar")
                    Prefs.set("vocesOk", sha); from = url
                    main.post { state = "lista"; prog = 1f; on = true; Prefs.set("vocesOn", true); ver++; Nativo.toast("Ya puedo separar voces en tus remix"); Nativo.haptic(longArrayOf(0, 12)) }
                    return@Thread
                } catch (e: InterruptedException) {
                    break
                } catch (e: Throwable) {
                    lastE = e.message ?: e.javaClass.simpleName
                    Nativo.note("voces: descarga de $url: $lastE")
                    try { File(dir(), "$FILE.part").delete() } catch (ignored: Throwable) { }
                }
            }
            val msg = if (stop) "" else lastE
            main.post { state = ""; prog = 0f; err = msg; ver++; if (msg.isNotEmpty()) Nativo.toast("No he podido descargarlo ($msg). Vuelve a probar con conexión.", 5200) }
        }, "orbita-voces-bajar").start()
    }
    fun cancel() { stop = true }
    fun delete() {
        stop = true
        file().delete(); File(dir(), "$FILE.part").delete(); Prefs.set("vocesOk", null)
        state = ""; prog = 0f; ver++
        Nativo.toast("Separador de voces borrado")
    }

    /** Abre el separador para un remix (o null si no está o no se puede): hay que cerrarlo al acabar. */
    fun separator(): NovaVoces? {
        if (!ready()) return null
        return try {
            val th = Runtime.getRuntime().availableProcessors().let { if (it >= 8) 4 else if (it >= 4) 3 else 2 }
            NovaVoces(file().absolutePath, th)
        } catch (e: Throwable) { lastErr = "${e.javaClass.simpleName}: ${e.message}"; Nativo.note("voces: no se abre el modelo: $lastErr"); null }
    }
    /** Lo que ha hecho el separador en un remix (para el diagnóstico). */
    fun done(r: NovaRemix.Renderer, sp: NovaVoces?) {
        lastRuns = r.sepRuns(); lastMs = r.sepMs(); lastSecs = r.sepSecs()
        if (r.sepFailed()) lastErr = "falló al separar"
        try { sp?.close() } catch (ignored: Throwable) { }
    }
    /** Más o menos lo que tardará en separar (s) en un móvil: unos 3 s por cada 6 s de sonido. */
    fun estSecs(secs: Double): Int = (Math.ceil(secs / 5.78) * 3.0).roundToInt()

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "vocesBajar" -> download()
            "vocesParar" -> cancel()
            "vocesBorrar" -> delete()
            "vocesOn" -> pickOn(o.optBoolean("on", true))
            "vocesMirar" -> { Prefs.set("vocesOk", if (file().isFile) "push" else null); load() }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().also { ensure() }.put("state", state).put("prog", prog.toDouble()).put("err", err).put("on", on).put("ready", ready())
        .put("bytes", file().let { if (it.isFile) it.length() else 0L }).put("from", from)
        .put("runs", lastRuns).put("ms", lastMs).put("secs", lastSecs).put("lastErr", lastErr)
}

/** En «Crear un remix» y en la Cabina: descargar el separador de voces, o si Nova lo usa. */
@Composable
internal fun VocesRow(sk: Skin, cabina: Boolean = false) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Voces.ver
    LaunchedEffect(Unit) { Voces.ensure() }
    Column(Modifier.fillMaxWidth().spot(if (cabina) "cab-voces" else "remix-voces"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (Voces.state) {
            "lista" -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Lbl("Voces separadas", sk, Modifier.weight(1f))
                    Box(Modifier.spot(if (cabina) "cab-voces-onoff" else "remix-voces-onoff")) {
                        Seg(listOf("si" to "Sí", "no" to "No"), if (Voces.on) "si" else "no", sk, padH = 12.dp) { Voces.pickOn(it == "si"); if (cabina) Cabina.replan() }
                    }
                }
                Note(if (Voces.on) (if (cabina) "Puedes quitar la voz de una canción, de la que se va en un paso o hacer un mashup (la voz de la nueva sobre la música de la que se va). Separar tarda unos segundos más." else "${Nova.djName()} quita la voz de la que se va en algunos pasos y hace algún mashup: la voz de una sobre la música de otra. Tarda un poco más.")
                    else "Sin separar voces: los remix como siempre.", sk)
            }
            "bajando", "comprobando" -> {
                Lbl("Voces separadas", sk)
                T(if (Voces.state == "comprobando") "Comprobando que está entero…" else "Descargando el separador · ${(Voces.prog * 100).roundToInt()} % de $MB_TXT", Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1, num = true)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(ink(.08f))) {
                    Box(Modifier.fillMaxWidth(Voces.prog.coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(p.grad))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SmallBtn(sk, "Parar") { Voces.cancel() } }
            }
            else -> {
                val shape = sk.r(12f)
                Column(Modifier.fillMaxWidth().clip(shape).background(p.wash).border(sk.b, p.accent.copy(alpha = .4f), shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Voces separadas", Tipo.SUB * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                    Note("Con el separador de voces (se descarga una vez, $MB_TXT), ${Nova.djName()} puede quitar la voz de una canción o hacer mashups: la voz de una sobre la música de otra. Todo en tu móvil.", sk)
                    if (Voces.err.isNotEmpty()) T("La última vez falló: ${Voces.err}", Tipo.DATO * sk.tk, p.bad, weight = FontWeight.SemiBold, maxLines = 2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(Modifier.spot(if (cabina) "cab-voces-bajar" else "remix-voces-bajar")) { SmallBtn(sk, "Descargar ($MB_TXT)", primary = true) { Voces.download() } }
                    }
                }
            }
        }
    }
}
private const val MB_TXT = "30 MB"
