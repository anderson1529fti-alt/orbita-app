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
 * 8.0 fase 6 · Las 4 pistas: los dos modelos que sacan la batería y el bajo de una canción (NovaStems, en android-player)
 * se descargan una vez (60 MB en total, de las descargas públicas de Ultimate Vocal Remover en GitHub) y se comprueba que
 * están enteros. Con ellos y el separador de voces, Nova separa voz, batería, bajo y resto: mezcla por pistas (la nueva
 * entra por su batería y los bajos se cambian de verdad), hace roturas sin batería ni bajo y, en el Estudio, puedes
 * bajar o quitar cada pista de una canción y escucharlas.
 *
 * [on]: si Nova los usa (se recuerda). [separator] los abre para un remix (hay que cerrarlo al acabar: cerca de 1 GB
 * mientras separa).
 */
internal object Pistas {
    /** Cada modelo: su nombre, de dónde se baja, su tamaño y su huella. */
    private val SRC = listOf(
        Triple("kuielab_a_drums.onnx", 29703204L, "40f586b7091934dd6f5563f0cba8f14bad57ce88440da1098bf388ea716c2901"),
        Triple("kuielab_a_bass.onnx", 29703204L, "0c3e77b9963185b1ea6bb46a4b8924137d9370fc1ccdefec7b1b416ef550dcaa"))
    private const val BASE = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/"
    const val MB = 60

    var ver by mutableIntStateOf(0); private set
    /** "" sin descargar · "bajando" · "comprobando" · "lista" */
    var state by mutableStateOf(""); private set
    var prog by mutableFloatStateOf(0f); private set
    var err by mutableStateOf(""); private set
    var on by mutableStateOf(true); private set
    @Volatile private var stop = false
    private val main = Handler(Looper.getMainLooper())
    // (para las pruebas y el diagnóstico: lo último que separó)
    @Volatile var lastRuns = 0; @Volatile var lastMs = 0L; @Volatile var lastSecs = 0.0; @Volatile var lastErr = ""
    @Volatile var lastBat = 0; @Volatile var lastBaj = 0; @Volatile var lastVoz = 0

    fun dir(): File = File(Store.root.parentFile, "nova-pistas").also { it.mkdirs() }
    private fun file(name: String): File = File(dir(), name)
    fun bateria(): File = file(SRC[0].first)
    fun bajo(): File = file(SRC[1].first)
    /** Que estén descargados y enteros (se comprobó al bajarlos: aquí, su tamaño). */
    fun ready(): Boolean = SRC.all { (n, size, _) -> file(n).let { it.isFile && it.length() == size } } && Prefs.str("pistasOk", "").isNotEmpty()
    /** Nova los puede usar ahora (con el separador de voces, que hace falta para la voz). */
    fun usable(): Boolean { ensure(); return on && ready() && Voces.usable() }
    /** Lo mismo, para la pantalla (sin mirar los archivos: con lo que ya se sabe). */
    fun canUi(): Boolean { ensure(); return on && state == "lista" && Voces.canUi() }
    private var loaded = false
    fun ensure() { if (!loaded) { loaded = true; load() } }

    fun load() { on = Prefs.bool("pistasOn", true); state = if (ready()) "lista" else if (state == "bajando" || state == "comprobando") state else ""; ver++ }
    fun pickOn(v: Boolean) { on = v; Prefs.set("pistasOn", v); ver++ }

    /** Descargarlos (uno detrás de otro; cada uno sigue donde se quedó si se cortó). */
    fun download() {
        if (state == "bajando" || state == "comprobando") return
        if (ready()) { state = "lista"; return }
        stop = false; err = ""; state = "bajando"; prog = 0f; ver++
        Thread({
            val total = SRC.sumOf { it.second }.toDouble()
            var before = 0L
            try {
                for ((name, size, sha) in SRC) {
                    if (stop) throw InterruptedException()
                    val fin = file(name)
                    if (fin.isFile && fin.length() == size) { before += size; continue }
                    val part = File(dir(), "$name.part")
                    if (part.isFile && part.length() > size) part.delete()
                    var done = if (part.isFile) part.length() else 0L; var last = 0L
                    val base = before
                    val got = Bajar.file(BASE + name, part, true, { stop }, { n ->
                        done += n; val now = System.currentTimeMillis()
                        if (now - last > 300) { last = now; val f = ((base + done) / total).toFloat().coerceIn(0f, 1f); main.post { prog = f } }
                    }, size)
                    if (stop) throw InterruptedException()
                    if (got != size) throw IllegalStateException("la descarga se ha cortado")
                    main.post { state = "comprobando" }
                    val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(1 shl 16)
                    part.inputStream().use { inp -> while (true) { if (stop) throw InterruptedException(); val n = inp.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
                    if (md.digest().joinToString("") { "%02x".format(it) } != sha) { part.delete(); throw IllegalStateException("el archivo descargado no es correcto") }
                    if (fin.exists()) fin.delete()
                    if (!part.renameTo(fin)) throw IllegalStateException("no se ha podido guardar")
                    before += size
                    main.post { state = "bajando" }
                }
                Prefs.set("pistasOk", "1")
                main.post { state = "lista"; prog = 1f; on = true; Prefs.set("pistasOn", true); ver++; Nativo.toast("Ya puedo separar las 4 pistas en tus remix"); Nativo.haptic(longArrayOf(0, 12)) }
            } catch (e: InterruptedException) {
                main.post { state = ""; prog = 0f; ver++ }
            } catch (e: Throwable) {
                val msg = e.message ?: e.javaClass.simpleName
                Nativo.note("pistas: descarga: $msg")
                main.post { state = ""; prog = 0f; err = msg; ver++; Nativo.toast("No he podido descargarlos ($msg). Vuelve a probar con conexión.", 5200) }
            }
        }, "orbita-pistas-bajar").start()
    }
    fun cancel() { stop = true }
    fun delete() {
        stop = true
        for ((n, _, _) in SRC) { file(n).delete(); File(dir(), "$n.part").delete() }
        Prefs.set("pistasOk", null)
        state = ""; prog = 0f; ver++
        Nativo.toast("Separador de pistas borrado")
    }

    /** Abre el separador de 4 pistas para un remix (o null si no está o no se puede): hay que cerrarlo al acabar. */
    fun separator(): NovaStems? {
        if (!ready()) return null
        val voz = Voces.separator() ?: return null
        return try {
            val th = Runtime.getRuntime().availableProcessors().let { if (it >= 8) 4 else if (it >= 4) 3 else 2 }
            NovaStems(voz, bateria().absolutePath, bajo().absolutePath, th)
        } catch (e: Throwable) {
            try { voz.close() } catch (ignored: Throwable) { }
            lastErr = "${e.javaClass.simpleName}: ${e.message}"; Nativo.note("pistas: no se abren los modelos: $lastErr"); null
        }
    }
    /** Lo que ha hecho el separador en un remix (para el diagnóstico). */
    fun done(r: NovaRemix.Renderer, sp: NovaStems?) {
        if (sp != null) {
            lastRuns = r.sepRuns(); lastMs = r.sepMs(); lastSecs = r.sepSecs()
            lastBat = sp.runsBat; lastBaj = sp.runsBaj; lastVoz = sp.runsVoz
            if (r.sepFailed()) lastErr = "falló al separar"
        }
        try { sp?.close() } catch (ignored: Throwable) { }
    }
    /**
     * Más o menos lo que tardará en separar (s) en un móvil: unos 6 s por cada tanda de 11,5 s y cada pista (la voz, la
     * batería y el bajo), sobre lo que pide el remix.
     */
    fun estSecs(r: NovaRemix.Renderer): Int {
        var s = 0.0
        for (m in intArrayOf(NovaRemix.P_VOZ, NovaRemix.P_BAT, NovaRemix.P_BAJ)) s += Math.ceil(r.sepSecs(m) / 11.5) * 6.0
        return s.roundToInt()
    }

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "pistasBajar" -> download()
            "pistasParar" -> cancel()
            "pistasBorrar" -> delete()
            "pistasOn" -> pickOn(o.optBoolean("on", true))
            "pistasMirar" -> { Prefs.set("pistasOk", if (SRC.all { file(it.first).isFile }) "push" else null); load() }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().also { ensure() }.put("state", state).put("prog", prog.toDouble()).put("err", err).put("on", on).put("ready", ready())
        .put("usable", usable()).put("bytes", SRC.sumOf { file(it.first).let { f -> if (f.isFile) f.length() else 0L } })
        .put("runs", lastRuns).put("ms", lastMs).put("secs", lastSecs).put("bat", lastBat).put("baj", lastBaj).put("voz", lastVoz).put("lastErr", lastErr)
}

/** En «Crear un remix» y en el Estudio, debajo de las voces: descargar el separador de pistas, o si Nova lo usa. */
@Composable
internal fun PistasRow(sk: Skin, cabina: Boolean = false) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Pistas.ver
    @Suppress("UNUSED_VARIABLE") val vv = Voces.ver
    LaunchedEffect(Unit) { Pistas.ensure(); Voces.ensure() }
    // (sin el separador de voces todavía, nada: primero ese)
    if (Voces.state != "lista") return
    Column(Modifier.fillMaxWidth().spot(if (cabina) "cab-pistas" else "remix-pistas"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (Pistas.state) {
            "lista" -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Lbl("Las 4 pistas", sk, Modifier.weight(1f))
                    Box(Modifier.spot(if (cabina) "cab-pistas-onoff" else "remix-pistas-onoff")) {
                        Seg(listOf("si" to "Sí", "no" to "No"), if (Pistas.on) "si" else "no", sk, padH = 12.dp) { Pistas.pickOn(it == "si"); if (cabina) Cabina.replan() }
                    }
                }
                Note(if (!Pistas.on) "Sin separar pistas: los pasos y las roturas como siempre."
                    else if (!Voces.on) "Enciende «Voces separadas» para usar las 4 pistas."
                    else if (cabina) "En cada canción puedes bajar o quitar su voz, su batería, su bajo o lo demás, y escucharlas. ${Nova.djName()} mezcla algunos pasos por pistas. Separar tarda más."
                    else "${Nova.djName()} mezcla algunos pasos por pistas (la nueva entra por su batería y los bajos se cambian de verdad) y hace roturas sin batería ni bajo. Tarda bastante más.", sk)
            }
            "bajando", "comprobando" -> {
                Lbl("Las 4 pistas", sk)
                T(if (Pistas.state == "comprobando") "Comprobando que están enteros…" else "Descargando el separador de pistas · ${(Pistas.prog * 100).roundToInt()} % de $PISTAS_MB", Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1, num = true)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(ink(.08f))) {
                    Box(Modifier.fillMaxWidth(Pistas.prog.coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(p.grad))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SmallBtn(sk, "Parar") { Pistas.cancel() } }
            }
            else -> {
                val shape = sk.r(12f)
                Column(Modifier.fillMaxWidth().clip(shape).background(p.wash).border(sk.b, p.accent.copy(alpha = .4f), shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("Las 4 pistas", Tipo.SUB * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                    Note("Con el separador de pistas (se descarga una vez, $PISTAS_MB), ${Nova.djName()} separa cada canción en voz, batería, bajo y lo demás: mezcla por pistas, como un DJ con sus controles, y en el Estudio puedes tocar cada pista. Todo en tu móvil.", sk)
                    if (Pistas.err.isNotEmpty()) T("La última vez falló: ${Pistas.err}", Tipo.DATO * sk.tk, p.bad, weight = FontWeight.SemiBold, maxLines = 2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(Modifier.spot(if (cabina) "cab-pistas-bajar" else "remix-pistas-bajar")) { SmallBtn(sk, "Descargar ($PISTAS_MB)", primary = true) { Pistas.download() } }
                    }
                }
            }
        }
    }
}
private const val PISTAS_MB = "60 MB"
