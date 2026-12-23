package __PACKAGE__

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File

/**
 * Fase 4, parte 2 · Lo que llega de fuera, ya en Android (lo de «handleShare» y los botones del widget de la parte web):
 * un enlace de YouTube compartido (se pone, o se guarda como el videoclip de la canción que lo buscó), otro texto (se
 * busca en «Buscar»), canciones compartidas desde otra app (a tu música), y los botones del widget cuando lo que suena no
 * es del motor (la radio, YouTube). El widget también dice lo que suena en esos casos.
 */
object Recibir {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var pending: JSONObject? = null

    /** Lo llama la parte Java (el plugin de la música) con lo que le llega; «false» si la Órbita nativa no está. */
    @JvmStatic fun from(kind: String, json: String): Boolean {
        if (!Nativo.on) return false
        val o = try { JSONObject(json) } catch (t: Throwable) { return false }
        main.post {
            when (kind) {
                "share" -> if (Nativo.ready) share(o) else pending = o
                "widget" -> widget(o.optString("action"))
            }
        }
        return true
    }
    /** (al terminar de arrancar: lo que llegó mientras tanto) */
    fun onReady() { val p = pending ?: return; pending = null; main.postDelayed({ share(p) }, 600) }

    /**
     * 6.1 · Con Órbita ya abierta llega otra orden (compartir algo con ella, un botón del widget): si ya está lista, se
     * atiende al momento; si aún arranca, la atiende ella al terminar (es la orden que tiene la pantalla).
     */
    fun newIntent(i: android.content.Intent) {
        if (Nativo.ready) main.post { try { launch(i) } catch (t: Throwable) { Nativo.note("compartido: ${t.message}") } }
    }

    /** Las canciones que otras apps compartieron con Órbita y se copiaron (hasta la 6.0): las de hace más de un día, fuera. */
    fun cleanShared(ctx: android.content.Context) {
        Thread({
            try {
                val old = System.currentTimeMillis() - 24L * 3600 * 1000
                File(ctx.cacheDir, "shared").listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
            } catch (ignored: Throwable) { }
        }, "orbita-compartido").start()
    }

    /** Lo que traía la orden con la que se abrió Órbita (compartir algo con ella, un botón del widget). */
    fun launch(i: android.content.Intent) {
        if (i.getBooleanExtra("orbita_done", false)) return
        i.getStringExtra("orbita_widget_action")?.let { i.putExtra("orbita_done", true); widget(it); return }
        val action = i.action ?: return
        if (action != android.content.Intent.ACTION_SEND && action != android.content.Intent.ACTION_SEND_MULTIPLE && action != android.content.Intent.ACTION_VIEW) return
        i.putExtra("orbita_done", true)
        val type = i.type ?: ""
        if (action == android.content.Intent.ACTION_SEND && type.startsWith("text/")) {
            val text = i.getStringExtra(android.content.Intent.EXTRA_TEXT) ?: return
            share(JSONObject().put("type", "text").put("text", text).put("subject", i.getStringExtra(android.content.Intent.EXTRA_SUBJECT) ?: "")); return
        }
        val uris = ArrayList<android.net.Uri>()
        @Suppress("DEPRECATION")
        when (action) {
            android.content.Intent.ACTION_SEND -> (i.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))?.let { uris.add(it) }
            android.content.Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
            else -> i.data?.let { uris.add(it) }
        }
        if (uris.isEmpty()) return
        Ventanas.close("np"); Nativo.go("biblioteca"); Biblio.importUris(uris, false)
    }

    private fun widget(a: String) {
        Nativo.haptic(longArrayOf(0, 6))
        when (a) { "toggle" -> Player.toggle(); "next" -> Player.next(false); "prev" -> Player.prev() }
    }

    private fun share(o: JSONObject) {
        when (o.optString("type")) {
            "text" -> {
                val text = o.optString("text")
                val lk = Tubo.linkFrom(text)
                if (lk != null) {
                    val song = if (lk.first.isNotEmpty()) Tubo.clipFromShare(lk.first) else null
                    if (song != null) { Tubo.playV(Tubo.V(lk.first, "", "${Tubo.cleanTitle(song.title)} (videoclip)", song.artist, song.id), "now"); Nativo.toast("Guardado como el videoclip de «${song.title}»") }
                    else Tubo.playV(Tubo.V(lk.first, lk.second), "now")
                    Ventanas.open("np"); return
                }
                val q = o.optString("subject").ifEmpty { text }.replace(Regex("https?://\\S+"), "").trim().take(160)
                if (q.isNotEmpty()) { Ventanas.close("np"); Nativo.go("buscar"); Buscar.pickTab("canciones"); Buscar.q = q; Buscar.run(q) }
                else Nativo.toast("Ese enlace no es de un vídeo de YouTube. Comparte un vídeo, una lista o una canción.")
            }
            "files" -> {
                val a = o.optJSONArray("files")
                val files = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { f -> Triple(File(f.optString("path")), f.optString("name", "cancion"), f.optString("mime", "")) } }.filter { it.first.isFile }
                if (files.isEmpty()) { Nativo.toast("No he podido recibir la canción compartida."); return }
                Ventanas.close("np"); Nativo.go("biblioteca"); Biblio.importShared(files)
            }
        }
    }

    // ---------------------------------------------------------------- el widget, con la radio o YouTube
    private var sig = ""
    /** Lo que dice el widget cuando lo que suena no lo lleva el motor (él solo se encarga de sus canciones). */
    fun widgetSync() {
        val t = Player.oye() ?: return; val dj = Previa.manda(); val suena = Player.oyendo()   // (9.0 · y con la sesión que se está haciendo)
        if (!dj && Player.mode != 2 && Player.mode != 3) { sig = ""; return }
        val a = Nativo.act ?: return
        val s = t.title + "\n" + t.artist + "\n" + suena + "\n" + (if (dj) t.id else t.art)
        if (s == sig) return
        sig = s
        val ctx = a.applicationContext
        Thread {
            try {
                ctx.getSharedPreferences("orbita_widget", android.content.Context.MODE_PRIVATE).edit()
                    .putString("title", t.title).putString("artist", t.artist).putBoolean("playing", suena).apply()
                val f = File(ctx.filesDir, "widget_art.jpg")
                val img = if (dj) Lib.coverFile(t) else if (t.art.startsWith("http")) Online.cachedImage(t.art) else null
                val bmp = img?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
                if (bmp != null) {
                    val side = 144; val k = maxOf(side.toFloat() / bmp.width, side.toFloat() / bmp.height)
                    val out = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(out); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                    val path = android.graphics.Path().apply { addRoundRect(0f, 0f, side.toFloat(), side.toFloat(), 22f, 22f, android.graphics.Path.Direction.CW) }
                    c.clipPath(path)
                    val w = bmp.width * k; val h = bmp.height * k
                    c.drawBitmap(bmp, null, android.graphics.RectF((side - w) / 2, (side - h) / 2, (side + w) / 2, (side + h) / 2), p)
                    f.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                } else if (f.exists()) f.delete()
                Class.forName(ctx.packageName + ".OrbitaWidget").getMethod("refresh", android.content.Context::class.java).invoke(null, ctx)
            } catch (ignored: Throwable) { /* sin widget (la versión segura de la app no lo tiene) */ }
        }.start()
    }
}
