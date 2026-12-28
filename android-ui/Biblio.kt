package __PACKAGE__

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.Normalizer
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fase 4, parte 2 · «Mi música» (lo de «Library», «Music on the phone», «Import» y «Tracks, covers, quality» de la
 * parte web): lo que dice la pantalla, la música del móvil, añadir canciones, borrar, me gusta y las portadas.
 */
object Biblio {
    private val main = Handler(Looper.getMainLooper())
    val io = Executors.newSingleThreadExecutor()

    // ---------------------------------------------------------------- lo de cada canción
    fun norm(s: String?): String {
        val n = Normalizer.normalize((s ?: "").lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "")
        return n.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
    fun artistKey(a: String?): String { val k = norm(a); return if (k.isEmpty() || k == "artista desconocido") "" else k }

    private fun demoStats(): MutableMap<String, Any?> = (Json.obj(Prefs.get("demoStats")) ?: emptyMap()).toMutableMap()
    fun plays(t: Track): Int = if (t.demo) Json.l(Json.obj(demoStats()[t.id])?.get("plays")).toInt() else t.plays
    fun liked(t: Track): Boolean = if (t.demo) Json.b(Json.obj(demoStats()[t.id])?.get("liked")) else t.liked

    /** «saveTrack»: las de prueba guardan lo suyo aparte (no son canciones de verdad). */
    fun save(t: Track) {
        if (t.net) return
        if (t.demo) {
            val m = demoStats()
            m[t.id] = linkedMapOf("plays" to t.plays, "liked" to t.liked, "lastPlayed" to t.lastPlayed, "skips" to t.skips, "listenSec" to t.listenSec, "hours" to t.hours)
            Prefs.set("demoStats", m); return
        }
        Lib.save(t)
    }

    fun addPlay(t: Track) { t.plays += 1; t.lastPlayed = System.currentTimeMillis().toDouble(); save(t) }
    fun history(): List<String> = Json.list(Prefs.get("history"))?.map { Json.s(it) } ?: emptyList()

    fun visible(): List<Track> { val hide = Prefs.bool("hideDemos", false); return Lib.tracks.filter { !(it.demo && hide) } }

    class Q(val label: String, val short: String, val tier: String, val kbps: Int)
    fun quality(t: Track): Q? {
        if (t.size <= 0 || t.duration <= 0 || t.codec.isEmpty()) return null
        if (t.codec == "WAV" || t.codec == "FLAC") return Q("${t.codec} · sin pérdida", t.codec + " · HI-FI", "lossless", 0)
        val kbps = Math.round(t.size * 8 / t.duration / 1000).toInt()
        val eff = t.codec in listOf("M4A", "AAC", "OPUS", "OGG", "WEBM")
        val hi = if (eff) 192 else 256; val lo = if (eff) 112 else 160
        if (kbps <= 0) return null
        val tier = if (t.mine) "alta" else if (kbps >= hi) "alta" else if (kbps >= lo) "media" else "baja"
        return Q("${t.codec} · $kbps kbps", "${t.codec} ${kbps}k", tier, kbps)
    }

    fun codecOf(type: String?, name: String?): String {
        val n = (name ?: "").lowercase(); val ty = (type ?: "").lowercase()
        return when {
            "flac" in ty || n.endsWith(".flac") -> "FLAC"
            "wav" in ty || "wave" in ty || n.endsWith(".wav") -> "WAV"
            "mpeg" in ty || "mp3" in ty || n.endsWith(".mp3") -> "MP3"
            n.endsWith(".aac") || "aac" in ty -> "AAC"
            "mp4" in ty || "m4a" in ty || n.endsWith(".m4a") || n.endsWith(".mp4") -> "M4A"
            "opus" in ty || n.endsWith(".opus") -> "OPUS"
            "ogg" in ty || n.endsWith(".ogg") || n.endsWith(".oga") -> "OGG"
            "webm" in ty || n.endsWith(".webm") -> "WEBM"
            else -> (n.substringAfterLast('.', "").ifEmpty { "audio" }).uppercase().take(5)
        }
    }

    // ---------------------------------------------------------------- cómo está
    /** Cómo está la música: el permiso para leer la del móvil, si se está buscando, cuántas son de él, cuántas suenan mal, si se ven las de prueba y cuántas has quitado de Órbita. */
    data class Estado(val permiso: String = "prompt", val buscando: Boolean = false, val delMovil: Int = 0, val malas: Int = 0, val prueba: Boolean = true, val quitadas: Int = 0)
    /** Se vuelve a mirar (las pantallas solo cambian si algo es distinto). */
    fun mira() {
        val antes = UiState.musica.permiso
        UiState.musica = Estado(devState(), scanning, Lib.tracks.count { it.dev }, Lib.tracks.count { mala(it) }, !Prefs.bool("hideDemos", false), quitadas)
        if (UiState.musica.permiso != antes) Inicio.mark()   // (su aviso, el de que falta el permiso, sale o se va)
    }
    fun mala(t: Track): Boolean = !t.demo && quality(t)?.tier == "baja"

    // ---------------------------------------------------------------- la música del móvil (sin copiarla)
    @Volatile var scanning = false; private set
    /** (pruebas) cuántas veces ha terminado de leer la música del móvil */
    @Volatile var scans = 0; private set
    /** Las que has quitado de Órbita y siguen en el móvil. */
    @Volatile private var quitadas = 0
    private var lastState = ""
    private fun perm(): String = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun devState(): String {
        val a = Nativo.act ?: Store.app ?: return "prompt"   // (también con la pantalla cerrada: el reproductor lo pregunta)
        if (ContextCompat.checkSelfPermission(a, perm()) == PackageManager.PERMISSION_GRANTED) return "granted"
        return if (lastState == "denied") "denied" else "prompt"
    }

    /** «connectDevice»: pide el permiso y, si lo da, lee la música. */
    fun connect() {
        val a = Nativo.act as? ComponentActivity ?: return
        if (devState() == "granted") { syncDevice(true); return }
        Actos.launch(a, ActivityResultContracts.RequestPermission(), perm()) { ok ->
            lastState = if (ok) "granted" else "denied"
            if (ok) syncDevice(true)
            else if ("onb" !in Ventanas.stack) Nativo.toast(if (lastState == "denied") "Sin permiso. Actívalo en Ajustes del móvil › Apps › Órbita › Permisos › Música y audio." else "Necesito permiso para ver tu música.", 4800)
            mira()
        }
    }

    private fun cleanTag(v: String?, d: String): String { val x = Acentos.lee(v ?: "").trim(); return if (x.isEmpty() || Regex("^<?unknown>?$", RegexOption.IGNORE_CASE).matches(x)) d else x }

    /** Si es un archivo de Descargas › Orbita (lo guarda Órbita: los remix en WAV o FLAC). */
    internal fun ownExport(raw: String?): Boolean {
        val p = (raw ?: return false).replace('\\', '/')
        return p.startsWith("Download/Orbita/") || p.contains("/Download/Orbita/")
    }

    private fun folderName(raw: String?, relative: Boolean): String {
        var p = raw ?: return ""
        if (!relative) { val s = p.lastIndexOf('/'); p = if (s > 0) p.substring(0, s) else "" }
        while (p.endsWith("/")) p = p.dropLast(1)
        val l = p.lastIndexOf('/'); return if (l >= 0) p.substring(l + 1) else p
    }

    /** «syncDevice»: las canciones del móvil (las nuevas entran, las que ya no están salen). */
    fun syncDevice(manual: Boolean) {
        val a = Nativo.act ?: return
        if (scanning) return
        if (devState() != "granted") { mira(); return }
        scanning = true; mira()
        io.execute {
            var msg: String? = null; var msg2: String? = null; var otraVez = false
            try {
                val hidden = (Json.list(Prefs.get("devHidden")) ?: emptyList()).map { Json.s(it) }.toSet()
                val modern = Build.VERSION.SDK_INT >= 29
                val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val folderCol = if (modern) MediaStore.Audio.Media.RELATIVE_PATH else @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
                val cols = arrayListOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.DATE_ADDED, folderCol, MediaStore.Audio.Media.TRACK)
                if (Build.VERSION.SDK_INT >= 30) cols.add("genre")
                class F(val id: String, val uri: String, val title: String?, val artist: String?, val album: String?, val dur: Double, val size: Long, val mime: String?, val name: String?, val added: Long, val folder: String, val genre: String?, val pista: Int)
                val found = ArrayList<F>()
                // (9.0 · si Android no contesta, no es que no haya canciones: no se sabe, y no se quita ninguna)
                val lista = a.contentResolver.query(base, cols.toTypedArray(), MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.DATE_ADDED + " DESC") ?: throw IllegalStateException("Android no da su lista de música")
                lista.use { c ->
                    val iG = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex("genre") else -1
                    while (c.moveToNext()) {
                        val dur = c.getLong(4); if (dur in 1 until 20000) continue
                        // (8.0 · lo que Órbita guarda en Descargas › Orbita, los remix en WAV o FLAC, ya está en tu biblioteca: no se repite)
                        if (ownExport(c.getString(9))) continue
                        val id = c.getLong(0)
                        found.add(F(id.toString(), ContentUris.withAppendedId(base, id).toString(), c.getString(1), c.getString(2), c.getString(3), dur / 1000.0, c.getLong(5),
                            c.getString(6), c.getString(7), c.getLong(8) * 1000L, folderName(c.getString(9), modern), if (iG >= 0) c.getString(iG) else null, c.getInt(10)))
                    }
                }
                val todas = found.map { f ->
                    val nt = Track("dev:" + f.id); val baseName = (f.name ?: "").replace(Regex("\\.[^.]+$"), "")
                    nt.dev = true; nt.uri = f.uri; nt.mime = f.mime ?: ""; if (!f.genre.isNullOrEmpty()) nt.genre = cleanTag(f.genre, "")
                    nt.title = cleanTag(f.title, baseName.ifEmpty { "Sin título" }); nt.artist = cleanTag(f.artist, "Artista desconocido"); nt.album = cleanTag(f.album, "")
                    nt.duration = f.dur; nt.size = f.size; nt.codec = codecOf(f.mime, f.name); nt.folder = f.folder; nt.pista = f.pista
                    nt.addedAt = (if (f.added > 0) f.added else System.currentTimeMillis()).toDouble(); nt
                }
                val v = Ausentes.alDia(todas, hidden, Player.sonando()); otraVez = v.tomados
                if (v.tomados) { Analizador.suelta(); Cerebro.genresChanged(); Prefs.set("devHidden", v.ocultas) }
                val fuera = if (v.tomados) v.ocultas.toSet() else hidden; quitadas = todas.count { it.id in fuera }
                if (v.idas.isNotEmpty() || v.n.isNotEmpty()) main.post { if (v.tomados) vaciaPortadas(); Player.alDia(v.idas, v.n); Nativo.onLists() }
                msg = if (v.nuevas > 0) "${v.nuevas} ${if (v.nuevas == 1) "canción nueva" else "canciones nuevas"} " + (if (manual) "del móvil" else "en tu móvil")
                    else if (v.han > 0) (if (v.han == 1) "Ha vuelto 1 canción, como la tenías" else "Han vuelto ${v.han} canciones, como las tenías")
                    else if (manual) "Tu música está al día (${Discoteca.canciones(Lib.tracks.count { it.dev })})" else null
                if (v.menos > 0 && manual) msg2 = if (v.menos == 1) "1 canción ya no está en el móvil y la he quitado" else "${v.menos} canciones ya no están en el móvil y las he quitado"
                Prefs.set("devConnected", true)
                if (v.tomados || v.nuevas + v.han + v.n.size > 0) Nativo.bg.execute { try { if (v.tomados) Memoria.cuentaDeNuevo(v.n) else Memoria.reconoce() } catch (t: Throwable) { Nativo.note("memoria, las que vuelven: ${t.message}") } }
            } catch (t: Throwable) { if (manual) msg = "No he podido leer la música del móvil."; Nativo.note("móvil: ${t.message}") }
            main.post {
                scanning = false; scans++
                Nativo.libraryChanged()
                msg?.let { Nativo.toast(it) }; msg2?.let { m -> main.postDelayed({ Nativo.toast(m) }, 2700) }
                if (otraVez) syncDevice(false)   // (las que quitaste de Órbita ya se sabe cuáles son: sin ellas)
                crawlArt()
            }
        }
    }

    // ---------------------------------------------------------------- las portadas
    /** Una imagen reducida (180 px como mucho) en JPEG, con su tono dominante («makeThumb» + «dominantTone»). */
    class Thumb(val jpeg: ByteArray?, val hue: Double?, val sat: Double?)
    fun makeThumb(bytes: ByteArray, size: Int = 180): Thumb {
        try {
            val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth <= 0) return Thumb(null, null, null)
            var smp = 1; while (o.outWidth / (smp * 2) >= size && o.outHeight / (smp * 2) >= size) smp *= 2
            val o2 = BitmapFactory.Options(); o2.inSampleSize = smp
            val b0 = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2) ?: return Thumb(null, null, null)
            val s = min(1.0, size.toDouble() / max(b0.width, b0.height))
            val w = max(1, (b0.width * s).roundToInt()); val h = max(1, (b0.height * s).roundToInt())
            val b = if (w != b0.width || h != b0.height) Bitmap.createScaledBitmap(b0, w, h, true) else b0
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            var sx = 0.0; var sy = 0.0; var wsum = 0.0; var ssum = 0.0; var n = 0
            var i = 0
            while (i < px.size) {
                val c = px[i]; val r = ((c shr 16) and 255) / 255.0; val g = ((c shr 8) and 255) / 255.0; val bl = (c and 255) / 255.0
                val mx = max(r, max(g, bl)); val mn = min(r, min(g, bl)); val l = (mx + mn) / 2; val dd = mx - mn
                if (dd < 0.08 || l < 0.12 || l > 0.92) { n++; i += 4; continue }
                val sa = dd / (1 - abs(2 * l - 1))
                var hh = if (mx == r) ((g - bl) / dd) % 6 else if (mx == g) (bl - r) / dd + 2 else (r - g) / dd + 4
                hh *= 60; if (hh < 0) hh += 360
                val wg = sa * sa; sx += cos(hh * PI / 180) * wg; sy += sin(hh * PI / 180) * wg; wsum += wg; ssum += sa; n++
                i += 4
            }
            val bos = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 84, bos)
            if (wsum < 0.5) return Thumb(bos.toByteArray(), null, 0.3)
            var hh = atan2(sy, sx) * 180 / PI; if (hh < 0) hh += 360
            return Thumb(bos.toByteArray(), Math.round(hh).toDouble(), max(0.45, min(1.0, (ssum / max(1, n)) * 2.2)))
        } catch (t: Throwable) { return Thumb(null, null, null) }
    }

    /** Guarda una portada (la grande y la pequeña) en una canción. */
    fun setCover(t: Track, bytes: ByteArray?, type: String = "image/jpeg") {
        if (bytes == null) { t.cover = null; t.thumb = null; t.coverHue = null; t.coverSat = null; return }
        val big = Store.putBlob("tracks", t.id, "cover", bytes, type)
        val th = makeThumb(bytes)
        t.cover = big
        t.thumb = th.jpeg?.let { Store.putBlob("tracks", t.id, "thumb", it, "image/jpeg") }
        t.coverHue = th.hue; t.coverSat = th.sat
    }

    /** «fetchArt»: la portada de una canción del móvil (la de dentro del archivo o la que tenga Android). */
    fun fetchArt(t: Track, after: (() -> Unit)? = null) {
        if (!t.dev || t.artChecked || devState() != "granted") return   // (sin permiso no se puede mirar: no se da por mirada)
        val a = Store.app ?: return   // (9.0 beta 5 · no la pantalla: con la música sonando y la app cerrada, esa canción se quedaba sin portada para siempre)
        t.artChecked = true
        io.execute {
            var bytes: ByteArray? = null
            try {
                val uri = Uri.parse(t.uri)
                val mmr = MediaMetadataRetriever()
                try { mmr.setDataSource(a, uri); bytes = mmr.embeddedPicture } catch (ignored: Throwable) { } finally { try { mmr.release() } catch (ignored: Throwable) { } }
                var bmp: Bitmap? = bytes?.let { decodeScaled(it, 512) }
                if (bmp == null && Build.VERSION.SDK_INT >= 29) bmp = try { a.contentResolver.loadThumbnail(uri, android.util.Size(512, 512), null) } catch (e: Throwable) { null }
                val out = bmp?.let { val bos = ByteArrayOutputStream(); it.compress(Bitmap.CompressFormat.JPEG, 86, bos); bos.toByteArray() }
                if (out != null) setCover(t, out)
                Lib.save(t)
                main.post {
                    if (out != null) {
                        olvidaPortada(t.id); Nativo.pushPronto()
                        if (Player.oye() === t) { Player.barSync(); Nativo.look(true); Nativo.bgSync() }
                    }
                    after?.invoke()
                }
            } catch (e: Throwable) { main.post { after?.invoke() } }   // (la que revienta, por enorme o por estropeada, se deja para otro día: insistir con ella sin parar solo gastaría batería)
        }
    }

    private fun decodeScaled(data: ByteArray, size: Int): Bitmap? {
        val b = BitmapFactory.Options(); b.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(data, 0, data.size, b)
        var s = 1; while (b.outWidth / (s * 2) >= size && b.outHeight / (s * 2) >= size) s *= 2
        val o = BitmapFactory.Options(); o.inSampleSize = s
        return BitmapFactory.decodeByteArray(data, 0, data.size, o)
    }

    private var crawling = false
    /** «crawlArtwork»: las portadas de las canciones del móvil, de una en una y sin prisa (la que suena, primero). */
    fun crawlArt() {
        if (crawling) return
        // (9.0 beta 5 · una sola vez: las que se dieron por miradas sin mirarlas, por empezar a sonar con la app cerrada)
        if (Prefs.num("artRepaso", 0.0) < 1) { Prefs.set("artRepaso", 1); for (t in Lib.tracks) if (t.dev && t.cover == null && !t.edited) t.artChecked = false }
        val cur = Player.current()
        val t = if (cur != null && cur.dev && !cur.artChecked) cur else Lib.tracks.firstOrNull { it.dev && !it.artChecked } ?: return
        crawling = true
        fetchArt(t) { crawling = false; main.postDelayed({ crawlArt() }, 120) }
    }

    // ---------------------------------------------------------------- lo que se toca
    fun like(id: String) {
        val t = Lib.byId(id) ?: return
        t.liked = !liked(t)
        save(t)
        Nativo.pushLibrary()
        if (Player.oye() === t) Player.barSync()
        Memoria.onLike(t)
        Nativo.toast(if (t.liked) "Añadida a favoritas" else "Quitada de favoritas", 1600)
        Mascota.pasa(if (t.liked) Suceso.ME_GUSTA else Suceso.YA_NO_GUSTA)
    }

    /** «deleteTrack»: una importada se borra; una del móvil solo se quita de Órbita (el archivo sigue ahí), menos si también se ha borrado de él ([delMovil]). */
    fun delete(id: String, delMovil: Boolean = false) {
        val t = Lib.byId(id) ?: return
        if (t.demo) return
        if (t.dev && !delMovil) { val h = (Json.list(Prefs.get("devHidden")) ?: emptyList()).map { Json.s(it) }.toMutableSet(); h.add(id); Prefs.set("devHidden", h.toList()); quitadas++ }
        if (t.dev) Ausentes.quita(t)
        Player.alDia(setOf(id))
        Lib.remove(id)
        if (!t.dev) { Store.dropBlobs("audio", id); Store.delRec("audio", id); Store.dropBlobs("tracks", id) }
        Store.delRec("tracks", id)
        Nativo.libraryChanged()
        Nativo.toast(if (delMovil) "Canción borrada del móvil" else if (t.dev) "Quitada de Órbita (el archivo sigue en tu móvil)" else "Canción borrada")
    }
    /** 9.0 · Las que quitaste de Órbita y siguen en el móvil: otra vez en tu música, como estaban. */
    fun devuelve() { Prefs.set("devHidden", emptyList<String>()); quitadas = 0; syncDevice(false) }

    // ---------------------------------------------------------------- añadir canciones (desde el selector del móvil)
    private val AUDIO_RE = Regex("\\.(mp3|m4a|aac|wav|ogg|oga|opus|flac|webm|caf|3gp|amr)$", RegexOption.IGNORE_CASE)
    private val IMG_RE = Regex("\\.(jpe?g|png|webp|gif|bmp)$", RegexOption.IGNORE_CASE)
    @Volatile var job: Job? = null; private set
    class Job(val total: Int, val skipped: Int) { @Volatile var done = 0; @Volatile var added = 0; @Volatile var cancel = false }

    fun pick(mine: Boolean = false) {
        val a = Nativo.act as? ComponentActivity ?: return
        if (job != null) { Nativo.toast("Espera a que termine la importación en curso."); return }
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "image/*")).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        Actos.launch(a, ActivityResultContracts.StartActivityForResult(), i) { res ->
            val d = res.data ?: return@launch
            if (res.resultCode != android.app.Activity.RESULT_OK) return@launch
            val uris = ArrayList<Uri>()
            val clip = d.clipData
            if (clip != null) for (k in 0 until clip.itemCount) clip.getItemAt(k).uri?.let { uris.add(it) } else d.data?.let { uris.add(it) }
            if (uris.size > 2) Nativo.toast("Preparando ${uris.size} archivos…", 4000)
            importUris(uris, mine)
        }
    }

    private class In(val uri: Uri, val name: String, val type: String, val size: Long)

    fun importUris(uris: List<Uri>, mine: Boolean) {
        val a = Nativo.act ?: return
        io.execute {
            val ins = uris.mapNotNull { u ->
                try {
                    var name = u.lastPathSegment ?: "archivo"; var size = -1L
                    a.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { c.getString(0)?.let { name = it }; if (!c.isNull(1)) size = c.getLong(1) } }
                    In(u, name, a.contentResolver.getType(u) ?: "", size)
                } catch (t: Throwable) { null }
            }
            importIns(ins, mine)
        }
    }
    /** Lo que otra app ha compartido con Órbita (ya copiado en la app): como si se hubiera elegido en el selector. */
    fun importShared(files: List<Triple<java.io.File, String, String>>) {
        io.execute { importIns(files.filter { it.first.isFile }.map { (f, name, type) -> In(Uri.fromFile(f), name, type, f.length()) }, false) }
    }
    private fun importIns(ins: List<In>, mine: Boolean) {
        val a = Nativo.act ?: return
        run {
            val audio = ins.filter { it.type.startsWith("audio/") || AUDIO_RE.containsMatchIn(it.name) || it.type == "video/webm" }
            if (audio.isEmpty()) { Nativo.toast("No he encontrado archivos de audio en lo que has elegido."); return }
            // (una imagen elegida a la vez, como la portada de la carpeta)
            val img = ins.firstOrNull { it.type.startsWith("image/") || IMG_RE.containsMatchIn(it.name) }
            val folderCover = img?.let { try { a.contentResolver.openInputStream(it.uri)?.use { s -> s.readBytes() } } catch (t: Throwable) { null } }
            val have = Lib.tracks.mapNotNull { it.srcKey.ifEmpty { null } }.toHashSet()
            val seen = HashSet<String>()
            val todo = audio.filter { val k = "${it.name}|${it.size}"; if (k in have || k in seen) false else { seen.add(k); true } }
            val skipped = audio.size - todo.size
            if (todo.isEmpty()) { Nativo.toast(if (skipped == 1) "Esa canción ya la tenías" else "Esas canciones ya las tenías"); return }
            val j = Job(todo.size, skipped); job = j
            main.post { Nativo.onImport() }
            for (e in todo) {
                if (j.cancel) break
                try { importOne(e, folderCover, mine); j.added++ } catch (t: Throwable) { Nativo.note("importar ${e.name}: ${t.message}") }
                j.done++
                main.post { Nativo.onImport(); Nativo.libraryChanged() }
            }
            job = null
            val low = Lib.tracks.count { quality(it)?.tier == "baja" }
            main.post {
                Nativo.onImport(); Nativo.libraryChanged()
                Nativo.toast((if (j.added == 1) "1 canción añadida" else "${j.added} canciones añadidas") + (if (j.cancel) " (paraste la importación)" else "") +
                    (if (skipped > 0) " · $skipped repetidas omitidas" else "") + (if (low > 0) " · revisa la calidad" else ""), 4200)
                if (mine) Nova.bubble("¡Tienes ${if (j.added == 1) "una canción nueva cantada" else "${j.added} canciones nuevas cantadas"} por ti! La pincharé cuando toque.")
            }
        }
    }

    fun stopImport() { job?.cancel = true; Nativo.onImport() }

    /** Un archivo que ya está en el móvil (lo grabado con «Grabarme cantando»), como si se hubiera elegido en el selector. */
    fun importFile(f: java.io.File, name: String, type: String, mine: Boolean) {
        if (job != null) { Nativo.toast("Espera a que termine la importación en curso."); return }
        io.execute {
            val j = Job(1, 0); job = j
            main.post { Nativo.onImport() }
            try { importOne(In(Uri.fromFile(f), name, type, f.length()), null, mine); j.added++ } catch (t: Throwable) { Nativo.note("importar $name: ${t.message}") }
            j.done++; job = null
            try { f.delete() } catch (ignored: Throwable) { }
            main.post {
                Nativo.onImport(); Nativo.libraryChanged()
                if (j.added == 0) { Nativo.toast("No he podido guardar la grabación."); return@post }
                Nativo.toast("1 canción añadida", 4200)
                if (mine) Nova.bubble("¡Tienes una canción nueva cantada por ti! La pincharé cuando toque.")
            }
        }
    }

    private fun parseName(name: String): Pair<String, String> {
        val base = name.replace(Regex("\\.[^.]+$"), "").replace('_', ' ').replace(Regex("^\\s*\\d{1,3}[\\s.\\-_]+"), "").trim()
        val m = base.split(Regex("\\s+[-–—]\\s+"))
        return if (m.size >= 2) m[0].trim() to m.drop(1).joinToString(" - ").trim() else "" to base
    }

    private fun cap(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)

    private fun importOne(e: In, folderCover: ByteArray?, mine: Boolean) {
        val a = Nativo.act ?: return
        val id = "t" + java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Long.toString((Math.random() * 1e10).toLong(), 36).take(5)
        // el archivo, tal cual, a la carpeta de Órbita
        val rel = Store.blobPath("audio", id, "")
        val f = Store.file(rel); f.parentFile?.mkdirs()
        var size = 0L
        a.contentResolver.openInputStream(e.uri)?.use { inp -> f.outputStream().use { out -> size = inp.copyTo(out, 1 shl 16) } } ?: throw IllegalStateException("no se puede leer")
        var title: String? = null; var artist: String? = null; var album: String? = null; var pic: ByteArray? = null; var dur = 0.0
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(f.absolutePath)
            if (!mine) { title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE); artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST); album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM); pic = mmr.embeddedPicture }
            dur = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull() ?: 0.0) / 1000.0
        } catch (ignored: Throwable) { } finally { try { mmr.release() } catch (ignored: Throwable) { } }
        title = title?.let { Acentos.lee(it) }; artist = artist?.let { Acentos.lee(it) }; album = album?.let { Acentos.lee(it) }
        val (pArtist, pTitle) = parseName(e.name)
        val t = Track(id)
        t.srcKey = "${e.name}|${if (e.size >= 0) e.size else size}"
        t.title = ((title?.trim()?.ifEmpty { null }) ?: (if (mine) cap(pTitle).ifEmpty { "Mi versión" } else pTitle).ifEmpty { "Sin título" }).trim()
        t.artist = if (mine) "Yo" else ((artist?.trim()?.ifEmpty { null }) ?: pArtist.ifEmpty { "Artista desconocido" }).trim()
        t.album = if (mine) "Cantadas por mí" else (album ?: "").trim()
        t.duration = dur; t.addedAt = System.currentTimeMillis().toDouble()
        t.size = size; t.codec = codecOf(e.type, e.name); t.mine = mine
        val cover = pic ?: folderCover
        if (cover != null) setCover(t, cover)
        Store.putRec("audio", id, Json.str(mapOf("\$blob" to rel, "type" to e.type, "size" to size, "name" to e.name, "lastModified" to System.currentTimeMillis())))
        Lib.save(t)
        synchronized(Lib) { Lib.add(t) }
    }

    /** Ocultar o enseñar las canciones de prueba. */
    fun toggleDemos() {
        val h = !Prefs.bool("hideDemos", false)
        Prefs.set("hideDemos", h)
        Nativo.libraryChanged()
    }
}

/** Las ventanas del sistema (el selector de archivos, los permisos…) desde fuera de una pantalla, con su respuesta. */
object Actos {
    private var n = 0
    fun <I, O> launch(a: ComponentActivity, c: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, cb: (O) -> Unit) {
        var l: androidx.activity.result.ActivityResultLauncher<I>? = null
        l = a.activityResultRegistry.register("orbita-nat-" + (n++), c) { r -> try { cb(r) } catch (t: Throwable) { Nativo.note("respuesta: ${t.message}") } finally { l?.unregister() } }
        try { l.launch(input) } catch (t: Throwable) { l.unregister(); Nativo.toast("No he podido abrirlo: ${t.message}") }
    }
}
