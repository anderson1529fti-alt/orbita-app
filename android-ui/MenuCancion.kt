package __PACKAGE__

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** 6.2 · Lo que se hace desde el menú «⋮» de una canción: compartirla, su velocidad, ponerla de tono de llamada, ocultarla o borrarla. (9.0 beta 5 · Lo que se ve, en MenuHoja.kt.) */
internal object MenuCancion {
    /** La canción del menú. */
    var id by mutableStateOf("")
    /** «del» mientras se pide que toques otra vez para borrar. */
    var armed by mutableStateOf("")
    /** La velocidad de lo que suena (1 = la normal): no se guarda, al cerrar Órbita vuelve a 1. */
    var speed by mutableFloatStateOf(1f); private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun open(id: String) { this.id = id; armed = ""; Toque.tick(); Ventanas.open("more") }
    fun track(): Track? = Lib.byId(id) ?: Player.current()?.takeIf { it.id == id }
    /** Cierra el menú y abre otra ventana. */
    fun go(next: String) { Ventanas.close("more"); Ventanas.open(next) }

    fun changeSpeed(v: Float) {
        speed = v
        NovaCore.setSpeed(v)
        Ventanas.gen++
    }

    private fun safeName(t: Track): String = (t.title.ifEmpty { "cancion" } + if (t.artist.isNotEmpty() && t.artist != "Artista desconocido") " - " + t.artist else "")
        .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().take(80).ifEmpty { "cancion" }
    private fun ext(t: Track, src: String): String {
        val e = if (src.startsWith("content://")) "" else File(src).extension
        if (e.isNotEmpty() && e.length <= 5) return e.lowercase()
        return when {
            t.mime.contains("mpeg") -> "mp3"; t.mime.contains("mp4") || t.mime.contains("aac") || t.mime.contains("m4a") -> "m4a"
            t.mime.contains("flac") -> "flac"; t.mime.contains("ogg") -> "ogg"; t.mime.contains("opus") -> "opus"; t.mime.contains("wav") -> "wav"
            else -> "mp3"
        }
    }
    private fun mime(t: Track, e: String): String = t.mime.ifEmpty {
        when (e) { "mp3" -> "audio/mpeg"; "m4a", "aac" -> "audio/mp4"; "flac" -> "audio/flac"; "ogg", "oga" -> "audio/ogg"; "opus" -> "audio/opus"; "wav" -> "audio/wav"; else -> "audio/*" }
    }
    private fun input(src: String): java.io.InputStream? {
        val a = Nativo.act ?: return null
        return if (src.startsWith("content://")) a.contentResolver.openInputStream(Uri.parse(src)) else File(src).inputStream()
    }

    // ---------------------------------------------------------------- compartir
    fun share(t: Track) {
        val a = Nativo.act ?: return
        if (t.net) {
            // (de internet: el nombre, y el enlace si es un vídeo)
            val txt = t.title + (if (t.artist.isNotEmpty()) " — " + t.artist else "") + (if (t.kind == "yt" && t.url.isNotEmpty()) "\n" + t.url else "")
            try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt), "Compartir")) } catch (e: Throwable) { Nativo.toast("No he podido compartirla") }
            return
        }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de esta canción."); return }
        Biblio.io.execute {
            try {
                val e = ext(t, src); val mt = mime(t, e)
                val uri: Uri = if (src.startsWith("content://")) Uri.parse(src) else {
                    // (las importadas viven dentro de la app: se comparte una copia que se borra sola en una hora)
                    val dir = File(a.cacheDir, "compartir"); dir.mkdirs()
                    dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                    val f = File(dir, safeName(t) + "." + e); File(src).copyTo(f, overwrite = true)
                    androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".fileprovider", f)
                }
                main.post {
                    try {
                        val send = Intent(Intent.ACTION_SEND).setType(mt).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TITLE, t.title)
                        send.clipData = android.content.ClipData.newRawUri(t.title, uri); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        val ch = Intent.createChooser(send, "Compartir «${t.title}»"); ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        a.startActivity(ch)
                    } catch (x: Throwable) { Nativo.toast("No he podido compartirla", 3800) }
                }
            } catch (x: Throwable) { Nativo.toast("No he podido compartirla", 3800) }
        }
    }

    // ---------------------------------------------------------------- tono de llamada
    /**
     * Se guarda una copia en la carpeta de tonos del móvil (Tonos › Orbita) y se abren los ajustes de sonido para
     * elegirla: así no hace falta darle a Órbita permiso para cambiar los ajustes del sistema.
     */
    @android.annotation.SuppressLint("NewApi", "InlinedApi")
    fun ringtone(t: Track) {
        val a = Nativo.act ?: return
        if (Build.VERSION.SDK_INT < 29) { Nativo.toast("Para ponerla de tono hace falta Android 10 o más nuevo.", 4200); return }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de esta canción."); return }
        Nativo.toast("Preparando el tono…", 1600)
        Biblio.io.execute {
            try {
                val e = ext(t, src); val mt = mime(t, e)
                val file = safeName(t) + "." + e
                val dir = Environment.DIRECTORY_RINGTONES + "/Orbita/"
                val cr = a.contentResolver
                val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                // (si ya se puso antes, la misma)
                var uri: Uri? = null
                cr.query(base, arrayOf(MediaStore.Audio.Media._ID), MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?", arrayOf(file, dir), null)?.use { c ->
                    if (c.moveToFirst()) uri = android.content.ContentUris.withAppendedId(base, c.getLong(0))
                }
                if (uri == null) {
                    val v = ContentValues()
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, file); v.put(MediaStore.MediaColumns.MIME_TYPE, mt); v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
                    v.put(MediaStore.MediaColumns.TITLE, t.title); v.put(MediaStore.Audio.Media.IS_RINGTONE, 1); v.put(MediaStore.Audio.Media.IS_MUSIC, 0)
                    v.put(MediaStore.Audio.Media.IS_NOTIFICATION, 0); v.put(MediaStore.Audio.Media.IS_ALARM, 0); v.put(MediaStore.MediaColumns.IS_PENDING, 1)
                    val u = cr.insert(base, v) ?: throw IllegalStateException("insert")
                    try {
                        val ok = cr.openOutputStream(u)?.use { out -> input(src)?.use { it.copyTo(out); true } ?: false } ?: false
                        if (!ok) throw IllegalStateException("copia")
                        val d = ContentValues(); d.put(MediaStore.MediaColumns.IS_PENDING, 0); cr.update(u, d, null, null)
                    } catch (x: Throwable) { try { cr.delete(u, null, null) } catch (ignored: Throwable) { }; throw x }
                    uri = u
                }
                val done = uri!!
                main.post {
                    if (android.provider.Settings.System.canWrite(a)) {
                        try { android.media.RingtoneManager.setActualDefaultRingtoneUri(a, android.media.RingtoneManager.TYPE_RINGTONE, done); Nativo.toast("«${t.title}» es tu tono de llamada", 4200); return@post } catch (ignored: Throwable) { }
                    }
                    Nativo.toast("Lista. Elige «${t.title}» en Tono de llamada (está en Tonos › Orbita)", 7000)
                    try { a.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) } catch (ignored: Throwable) { }
                }
            } catch (x: Throwable) { Nativo.toast("No he podido ponerla de tono", 3800) }
        }
    }

    // ---------------------------------------------------------------- ocultar y borrar
    fun hide(t: Track) { Ventanas.close("more"); Biblio.delete(t.id) }

    /** Del móvil: Android pregunta antes de borrar el archivo; si dices que sí, también sale de Órbita. */
    @android.annotation.SuppressLint("NewApi")
    fun deleteFromPhone(t: Track) {
        val a = Nativo.act as? androidx.activity.ComponentActivity ?: return
        Ventanas.close("more")
        if (Build.VERSION.SDK_INT < 30 || t.uri.isEmpty()) { Nativo.toast("En este móvil solo se puede quitar de Órbita (el archivo sigue ahí).", 4200); return }
        try {
            val pi = MediaStore.createDeleteRequest(a.contentResolver, listOf(Uri.parse(t.uri)))
            Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
                androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build()) { r ->
                if (r.resultCode == android.app.Activity.RESULT_OK) { Biblio.delete(t.id); Nativo.toast("Canción borrada del móvil") }
            }
        } catch (x: Throwable) { Nativo.toast("No he podido borrarla", 3800) }
    }

    fun deleteMine(t: Track) {
        if (armed != "del") { armed = "del"; Toque.tick(); return }
        armed = ""; Ventanas.close("more"); Biblio.delete(t.id)
    }
}
