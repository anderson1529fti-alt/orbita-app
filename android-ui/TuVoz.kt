package __PACKAGE__

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/**
 * Fase 4, parte 2 · «Tu voz» hecho por Android: tus frases de DJ por huecos (saludo, entre canciones, antes de una
 * favorita, la ruleta y las libres), grabadas con el micrófono (con su nivel en el botón y parada sola) o subidas de un
 * archivo, recortadas como en la web (sin el silencio del principio ni del final) y con su forma de onda; quién habla
 * entre canciones; y tus canciones cantadas, que entran en la biblioteca con «Mi voz». Lo grabado se guarda como antes
 * («voice»), así que tus grabaciones de siempre siguen ahí y suenan igual.
 */
object TuVoz {
    private val main = Handler(Looper.getMainLooper())

    /** Un sitio donde suenan tus frases: cuándo ([cuando]) y qué se puede decir ([ex]). */
    class Slot(val id: String, val name: String, val cuando: String, val ex: String)
    val SLOTS = listOf(
        Slot("saludo", "Saludo", "Al empezar una mezcla o la radio", "«Esto es Órbita FM, y aquí mando yo»"),
        Slot("siguiente", "Entre canciones", "Para pasar de una canción a otra", "«Seguimos», «Escucha esta» o «Vamos con la siguiente»"),
        Slot("favorita", "Antes de una favorita", "Antes de las que tienen corazón", "«Esta es de mis favoritas»"),
        Slot("ruleta", "Ruleta", "Cuando gira la ruleta", "«¡La ruleta ha hablado!»"),
        Slot("libre", "Cuñas libres", "Entre canciones, de vez en cuando", "un grito, una risa o tu frase de siempre")
    )

    class Take(val id: String, val slot: String, val label: String, val start: Double, val end: Double, val duration: Double, val peaks: List<Double>, val addedAt: Double)
    fun takes(): List<Take> = Store.recs("voice").mapNotNull { (_, v) ->
        val m = Json.obj(Json.parseOr(v, null)) ?: return@mapNotNull null
        Take(Json.s(m["id"]), Json.s(m["slot"]).ifEmpty { "libre" }, Json.s(m["label"]), Json.d(m["start"]), Json.d(m["end"]), Json.d(m["duration"]),
            (Json.list(m["peaks"]) ?: emptyList()).map { Json.d(it) }, Json.d(m["addedAt"]))
    }

    /** «setWho»: quién habla entre canciones (Nova, tú o las dos por turnos). */
    fun setWho(w: String) {
        Prefs.set("who", w); Ver.bump(); Inicio.mark()
        if (w != "nova" && takes().isEmpty()) Nova.setBubble("Aún no has grabado ninguna frase. Ve a «Tu voz» y graba tu saludo; mientras tanto hablo yo.")
    }
    fun play(c: Take) = Voz.clip(Grabaciones.Clip(c.id, c.slot, c.label, c.start, c.end, c.duration), "Probando: ${c.label}")
    fun del(id: String) { Store.dropBlobs("voice", id); Store.delRec("voice", id); Ver.bump() }

    // ---------------------------------------------------------------- grabar
    class Rec(val target: String, val file: File, val t0: Long, val max: Int, val r: MediaRecorder) {
        var lvl = 0f; var secs = 0.0
        /** Lo último que se ha oído (cada 120 ms, en redondo), cuántas veces se ha mirado y cuándo la última: la onda en vivo. */
        val olas = FloatArray(OLAS); var k = 0; var ts = 0L
    }
    /** Cuántas barras tiene la onda en vivo. */
    const val OLAS = 44
    var rec by mutableStateOf<Rec?>(null); private set
    /** (cada 120 ms mientras graba: el tiempo y el nivel del botón) */
    var tick by mutableIntStateOf(0); private set

    /** «toggleRec»: grabar en ese hueco (o «mine», una canción cantada); si ya graba, parar. */
    fun toggle(target: String) {
        if (rec != null) { stopRec(); return }
        val a = Nativo.act as? ComponentActivity ?: return
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Actos.launch(a, ActivityResultContracts.RequestPermission(), Manifest.permission.RECORD_AUDIO) { ok ->
                if (ok) start(target) else { Nativo.toast("Sin permiso de micrófono. Actívalo en Ajustes › Permisos.", 4200); Ver.bump() }
            }
            return
        }
        start(target)
    }

    private fun start(target: String) {
        val a = Nativo.act ?: return
        val mine = target == "mine"
        if (Player.oyendo()) Player.fadePause()
        Voz.stop()
        val f = File(a.cacheDir, "grabacion-${System.currentTimeMillis()}.m4a")
        val r = try {
            @Suppress("DEPRECATION") val m = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(a) else MediaRecorder()
            m.setAudioSource(MediaRecorder.AudioSource.MIC)
            m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            m.setAudioEncodingBitRate(if (mine) 192000 else 96000)
            m.setAudioSamplingRate(44100); m.setAudioChannels(1)
            m.setOutputFile(f.absolutePath)
            m.prepare(); m.start(); m
        } catch (t: Throwable) { f.delete(); Nativo.toast("No he podido usar el micrófono.", 4200); return }
        val R = Rec(target, f, SystemClock.uptimeMillis(), if (mine) 600 else 15, r)
        rec = R
        if (mine) Nativo.go("voz")
        Ver.bump()
        poll(R)
    }
    private fun poll(R: Rec) {
        main.postDelayed({
            if (rec !== R) return@postDelayed
            R.secs = (SystemClock.uptimeMillis() - R.t0) / 1000.0
            val m = try { R.r.maxAmplitude } catch (t: Throwable) { 0 }
            R.lvl = R.lvl * 0.6f + (m / 32767f) * 0.4f
            R.olas[R.k++ % OLAS] = R.lvl; R.ts = SystemClock.uptimeMillis()
            tick++
            if (R.secs >= R.max) stopRec() else poll(R)
        }, 120)
    }

    /** «onRecStop»: lo grabado, a su hueco (recortado) o a tu biblioteca si es una canción cantada. */
    fun stopRec() {
        val R = rec ?: return; rec = null
        val ok = try { R.r.stop(); true } catch (t: Throwable) { false }
        try { R.r.release() } catch (ignored: Throwable) { }
        Ver.bump()
        val secs = (SystemClock.uptimeMillis() - R.t0) / 1000.0
        if (!ok || R.file.length() < 1500 || secs < 0.6) { R.file.delete(); Nativo.toast("La grabación ha salido vacía. Mantén el botón un poco más."); return }
        if (R.target == "mine") {
            val c = Calendar.getInstance()
            fun p2(n: Int) = n.toString().padStart(2, '0')
            val name = "Mi versión ${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}/${c.get(Calendar.YEAR)} ${p2(c.get(Calendar.HOUR_OF_DAY))}.${p2(c.get(Calendar.MINUTE))}.m4a"
            Biblio.importFile(R.file, name, "audio/mp4", mine = true)
        } else importClips(listOf(Src({ R.file.readBytes().also { R.file.delete() } }, "toma.m4a", "audio/mp4")), R.target)
    }

    // ---------------------------------------------------------------- subir y recortar
    class Src(val read: () -> ByteArray?, val name: String, val type: String)
    private val AUDIO_RE = Regex("\\.(mp3|m4a|aac|wav|ogg|oga|opus|flac|webm|caf|3gp|amr)$", RegexOption.IGNORE_CASE)

    /** «Subir archivo» en un hueco: el selector del móvil (solo audio). */
    fun pickFor(slot: String) {
        val a = Nativo.act as? ComponentActivity ?: return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        Actos.launch(a, ActivityResultContracts.StartActivityForResult(), i) { res ->
            val d = res.data ?: return@launch
            if (res.resultCode != android.app.Activity.RESULT_OK) return@launch
            val uris = ArrayList<Uri>()
            val cd = d.clipData
            if (cd != null) for (k in 0 until cd.itemCount) cd.getItemAt(k).uri?.let { uris.add(it) } else d.data?.let { uris.add(it) }
            val cr = a.contentResolver
            importClips(uris.map { u ->
                var name = u.lastPathSegment ?: "archivo"
                try { cr.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { name = it } } } catch (ignored: Throwable) { }
                Src({ try { cr.openInputStream(u)?.use { it.readBytes() } } catch (t: Throwable) { null } }, name, cr.getType(u) ?: "")
            }, slot)
        }
    }

    /** «importClips»: cada archivo, guardado en su hueco como «Toma N», recortado y con su forma de onda. */
    fun importClips(srcs: List<Src>, slot: String) {
        val list = srcs.filter { it.type.startsWith("audio/") || it.type == "video/webm" || AUDIO_RE.containsMatchIn(it.name) }
        if (list.isEmpty()) { Nativo.toast("Elige un archivo de audio con tu voz."); return }
        Biblio.io.execute {
            var n = 0
            for (s in list) {
                val bytes = s.read() ?: continue
                if (bytes.size > 40_000_000) continue
                val id = Listas.uid("v")
                val blob = Store.putBlob("voice", id, "blob", bytes, s.type.ifEmpty { "audio/mp4" })
                val a = analyze(Store.blobFile(blob))
                val cnt = takes().count { it.slot == slot } + 1
                Store.putRec("voice", id, Json.str(linkedMapOf("id" to id, "slot" to slot, "label" to "Toma $cnt", "blob" to blob, "start" to a.start, "end" to a.end,
                    "duration" to a.duration, "peaks" to a.peaks, "addedAt" to System.currentTimeMillis())))
                n++
            }
            main.post {
                Ver.bump()
                if (n == 0) { Nativo.toast("No he podido leer ese archivo."); return@post }
                Nativo.toast(if (n == 1) "Grabación guardada y recortada" else "$n grabaciones guardadas")
                if (Nova.who() == "nova") { setWho("mix"); Nativo.toast("Ahora hablaréis Nova y tú por turnos. Cámbialo arriba si quieres.", 3600) }
            }
        }
    }

    class Ana(val start: Double, val end: Double, val duration: Double, val peaks: List<Double>)
    /** «analyzeClip»: dónde empieza y acaba de verdad la voz (sin el silencio de los lados, como mucho 15 s) y su forma. */
    fun analyze(f: File?): Ana {
        val d = try { if (f == null) null else Analizador.decode(f.absolutePath, 0.05) } catch (t: Throwable) { null }
        if (d == null) {
            // (si no se puede leer el sonido: su duración, sin recortar)
            var dur = 0.0
            if (f != null) try { val mmr = android.media.MediaMetadataRetriever(); mmr.setDataSource(f.absolutePath); dur = (mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull() ?: 0.0) / 1000.0; mmr.release() } catch (ignored: Throwable) { }
            return Ana(0.0, 0.0, dur, emptyList())
        }
        val (L, R) = d
        val sr = Analizador.SR.toDouble(); val n = L.size
        fun amp(i: Int): Float = if (R != null) max(Math.abs(L[i]), Math.abs(R[i])) else Math.abs(L[i])
        // (los pasos de la web, a 44 100 Hz, pasados a esta frecuencia)
        val k = sr / 44100.0
        val s64 = max(1, (64 * k).roundToInt()); val s32 = max(1, (32 * k).roundToInt()); val s16 = max(1, (16 * k).roundToInt())
        var peak = 0f; var i = 0; while (i < n) { peak = max(peak, amp(i)); i += s64 }
        val th = max(0.015f, peak * 0.08f)
        var s = 0; while (s < n && amp(s) < th) s += s32
        var e = n - 1; while (e > s && amp(e) < th) e -= s32
        val dur = n / sr
        val start = max(0.0, s / sr - 0.06)
        var end = min(dur, e / sr + 0.18)
        if (end - start > 15) end = start + 15
        val bars = 18; val step = ((e - s) / bars).takeIf { it > 0 } ?: 1
        val peaks = ArrayList<Double>()
        for (b in 0 until bars) {
            var m = 0f; var j = s + b * step
            while (j < s + (b + 1) * step && j < n) { m = max(m, amp(j)); j += s16 }
            peaks.add(Math.round((m / (if (peak > 0) peak else 1f)) * 100) / 100.0)
        }
        return Ana(start, end, dur, peaks)
    }
}

// ================================================================ la pantalla
/** «Tu voz» (9.0 beta 5): tus frases de DJ, cada una en su sitio, con un micrófono que enseña cómo te oye; y las canciones que cantas tú. */
@Composable
fun VozScreen() {
    val sk = rememberSkin(); val p = sk.pal; Ver.mira(); val sc = UiState.pageScroll("voz"); val d = LocalDensity.current.density; val takes = TuVoz.takes().sortedWith(compareBy({ it.addedAt }, { it.id }))
    // (sin nada grabado, el primero ya está abierto)
    var abierto by rememberSaveable { mutableStateOf(if (takes.isEmpty()) TuVoz.SLOTS[0].id else "") }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(sc).padding(start = 20.dp, end = 20.dp, top = DINTEL.dp, bottom = Tubo.viewBottom() + 20.dp), Arrangement.spacedBy(14.dp)) {
            T("Graba frases cortas y suenan entre canciones: la música baja justo cuando hablas.", 15.5f * sk.tk, p.muted, Modifier.cascade(0).padding(bottom = 4.dp), lh = 1.45f)
            Recuadro("tuvoz.quien", "Quién presenta", sk, Modifier.cascade(1)) { Tira(AjustesMapa.QUIEN, Nova.who(), sk, "Quién presenta") { TuVoz.setWho(it) } }
            Recuadro("tuvoz.frases", "Tus frases", sk, Modifier.cascade(2)) {
                TuVoz.SLOTS.forEachIndexed { i, s ->
                    val van = takes.filter { it.slot == s.id }; val ab = abierto == s.id
                    RenglonAbre(null, s.name, s.cuando, sk, ab, { abierto = if (ab) "" else s.id }, Modifier.spot("voz-${s.id}"), primero = i == 0, derecha = { if (van.isNotEmpty()) Pastillita("${van.size}", sk) }) {
                        T("Por ejemplo: ${s.ex}.", 14.5f * sk.tk, p.muted, Modifier.padding(bottom = 10.dp), lh = 1.4f)
                        for (c in van) key(c.id) { Toma9(c, sk) }
                        Graba9(s.id, if (van.isEmpty()) "Grabar" else "Grabar otra", "Subir archivo", sk, Modifier.padding(top = 4.dp, bottom = 12.dp)) { TuVoz.pickFor(s.id) }
                    }
                }
            }
            Recuadro("tuvoz.canta", "Cantadas por ti", sk, Modifier.cascade(3)) {
                val mine = Lib.tracks.count { it.mine }
                Parrafo("Grábate cantando y la canción entra en tu música, como una más." + (if (mine == 0) "" else if (mine == 1) " Ya tienes una." else " Ya tienes $mine."), sk, Modifier.padding(bottom = 14.dp))
                Graba9("mine", "Grabarme", "Subir grabación", sk) { Biblio.pick(true) }
                Parrafo("Con auriculares, el micrófono no recoge la música. Se para sola a los 10 minutos.", sk, Modifier.padding(top = 12.dp))
            }
            Parrafo("Órbita no imita tu voz para decir frases nuevas: suenan tus grabaciones, tal cual.", sk, Modifier.padding(horizontal = 6.dp), centro = true)
        }
        Dintel(sk, "Tu voz", { sc.value / (18f * d) }, atras = { Nativo.goBack() })
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

/** Una toma: oírla, su forma, lo que dura, recortarla o quitarla. */
@Composable
private fun Toma9(c: TuVoz.Take, sk: Skin) {
    val p = sk.pal; val pk = c.peaks.ifEmpty { listOf(.4, .7, .5, .9, .6, .3) }; val s = max(0.0, (if (c.end > 0) c.end else c.duration) - c.start); var seVe by remember { mutableStateOf(false) }; val crece = crecida(remember(c.id) { FloatArray(pk.size) { pk[it].toFloat() } }, seVe)
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).alVerse { seVe = true }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).semantics { contentDescription = "Oír ${c.label}"; role = Role.Button }.press(.88f, feel = true) { TuVoz.play(c) }.background(p.wash, CircleShape), contentAlignment = Alignment.Center) { Dibuja(Dib.PLAY, 20f, p.accent) }
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().widthIn(max = 150.dp).height(22.dp).drawBehind {
                val n = pk.size; val paso = size.width / n; val w = min(paso * .56f, 4 * density)
                for (i in 0 until n) { val h = max(w, crece.alto(i) * size.height); drawRoundRect(p.accent, Offset(i * paso, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2), alpha = .9f) }
            })
            T(c.label + ", " + String.format(java.util.Locale.US, "%.1f", s).replace('.', ',') + " s", 14f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 1)
        }
        Redondo(Dib.LAPIZ, "Recortar ${c.label}", p.muted, "voz-lapiz", 19f) { Ventanas.openClipEdit(c.id) }
        Quitar(c.label, sk, "voz-quita") { TuVoz.del(c.id) }
    }
}

/** Grabar y, a su lado, traer un archivo. Grabando: el botón, en rojo, para; y encima se ve cómo te oye el micrófono. */
@Composable
private fun Graba9(sitio: String, texto: String, sube: String, sk: Skin, modifier: Modifier = Modifier, trae: () -> Unit) {
    val p = sk.pal; val r = TuVoz.rec; val on = r != null && r.target == sitio; val luz = enciende(on, 240)
    Column(modifier.fillMaxWidth()) {
        Abre(on) { if (r != null) Ola9(r, sk) }
        ParDeBotones { m ->
            val seg = if (on) { TuVoz.tick; Cerebro.fmt(r!!.secs) } else ""
            Row(m.spot("voz-graba-$sitio").semantics { contentDescription = if (on) "Parar" else texto; role = Role.Button }.press(.95f, feel = true) { TuVoz.toggle(sitio) }.height(48.dp).drawBehind {
                val e = CornerRadius(24 * density); drawRoundRect(cssLinear(100f, size, 0f to p.accent, 1f to p.accent2), cornerRadius = e); val k = luz.value; if (k > 0f) drawRoundRect(p.bad, cornerRadius = e, alpha = k)
            }.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                if (on) Box(Modifier.size(13.dp).background(Color.White, RoundedCornerShape(3.dp))) else Dibuja(Dib.MIC, 19f, p.onAccent)
                T(if (on) "Parar, $seg" else texto, 15f * sk.tk, if (on) Color.White else p.onAccent, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1, num = on)
            }
            Row(m.spot("voz-sube-$sitio").semantics { role = Role.Button }.press(.95f, !on, feel = true, onClick = trae).height(48.dp).background(ink(.09f), CircleShape).padding(horizontal = 14.dp), Arrangement.Center, Alignment.CenterVertically) { T(sube, 15f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1) }
        }
    }
}
/** Lo que oye el micrófono, en vivo: las barras entran por la derecha y se van por la izquierda, sin saltos. */
@Composable
private fun Ola9(r: TuVoz.Rec, sk: Skin) {
    val p = sk.pal; val g = pulso(true, 2)
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(58.dp).clipToBounds().drawBehind {
        g(); val n = TuVoz.OLAS; val paso = size.width / (n - 2); val w = paso * .52f; val f = ((SystemClock.uptimeMillis() - r.ts) / 120f).coerceIn(0f, 1f); val k = r.k
        for (i in 0 until n) { val j = k - n + i; val v = if (j < 0) 0f else sqrt(min(1f, r.olas[j % n] * 2.4f)); val h = max(w, v * size.height); val x = (i - f) * paso
            drawRoundRect(lerp(p.accent, p.bad, i / (n - 1f)), Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2), alpha = min(1f, (i + 1) / 9f)) }
    })
}
