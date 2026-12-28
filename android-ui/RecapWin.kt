package __PACKAGE__

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fase 4, parte 2 · «Tu año en Órbita» hecho por Android: las tarjetas del año (tu tiempo, tu canción, tu top, tu
 * artista, cuándo suena tu música, tus récords, tu DJ y qué tipo de oyente has sido), contadas por Nova, con sus barras
 * que avanzan solas (tocar a la izquierda vuelve, a la derecha sigue, mantener pulsado para), y la imagen para compartir
 * (1080 × 1920, el tamaño de una historia) dibujada igual que en la web.
 */
object RcWin {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    class Slide(val k: String, val h: Int, val say: String, val last: Boolean = false)
    var s: Recap.Stats? = null; private set
    var slides: List<Slide> = emptyList(); private set
    var i by mutableIntStateOf(0); private set
    var paused by mutableStateOf(false); private set
    var prog by mutableFloatStateOf(0f); private set
    var ver by mutableIntStateOf(0); private set
    private var gen = 0
    private var t0 = 0L; private var dur = 6500L; private var pausedAt = 0L
    private var spoken = true; private var sayOn = false; private var say0 = 0L
    var img by mutableStateOf<Bitmap?>(null); private set
    var imgErr by mutableStateOf(false); private set
    private var imgBytes: ByteArray? = null

    fun voiceOn(): Boolean = Prefs.bool("recapVoice", true) && Nova.voiceOn()
    fun toggleVoice() { Prefs.set("recapVoice", !Prefs.bool("recapVoice", true)); ver++; if (!voiceOn()) { Voz.stop(); spoken = true } }

    // ---------------------------------------------------------------- las frases
    private fun equiv(sec: Double): String = when {
        sec >= 86400 * 1.5 -> "Eso son ${(Math.round(sec / 8640) / 10.0).let { if (it == Math.floor(it)) it.toLong().toString() else it.toString().replace('.', ',') }} días enteros sin parar."
        sec >= 86400 -> "Eso es más de un día entero sin parar."
        sec >= 13200 -> "Como ver ${Recap.nES(sec / 6600)} películas seguidas."
        sec >= 7200 -> "Más que una película entera."
        else -> "Y esto no ha hecho más que empezar."
    }
    fun artistOk(a: String?) = !a.isNullOrEmpty() && a != "Artista desconocido"
    fun song(r: DeCancion, mid: Boolean = false) = if (artistOk(r.artist)) "«${r.title}», de ${r.artist}${if (mid) "," else ""}" else "«${r.title}»"
    fun veces(n: Int) = if (n == 1) "una vez" else "${Recap.nES(n.toDouble())} veces"
    private fun fmtLong(s0: Double): String { val s = Math.round(s0); if (s < 60) return "$s s"; val h = s / 3600; val m = Math.round((s % 3600) / 60.0); return if (h > 0) "$h h${if (m > 0) " $m min" else ""}" else "$m min" }
    private fun spokenDur(s: Double): String { val h = Math.floor(s / 3600).toInt(); val m = Math.round((s % 3600) / 60).toInt(); return if (h > 0) "$h ${if (h == 1) "hora" else "horas"}${if (m > 0) " y $m minutos" else ""}" else "${max(1, m)} minutos" }
    private fun argmax(a: DoubleArray): Int { var b = 0; for (k in a.indices) if (a[k] > a[b]) b = k; return b }
    fun franja(h: Int): Momento.Franja = Momento.FRANJAS.firstOrNull { h >= it.from && h < it.to } ?: Momento.FRANJAS[0]
    /** «recapType»: qué tipo de oyente has sido. */
    fun type(s: Recap.Stats): Pair<String, String> {
        val tot = if (s.sec > 0) s.sec else 1.0
        fun sum(f: Int, t: Int) = (f until t).sumOf { s.hours[it] }
        val night = (sum(0, 5) + s.hours[23]) / tot; val morning = sum(6, 10) / tot; val top = if (s.artists.isNotEmpty()) s.artists[0].sec / tot else 0.0
        return when {
            night > 0.3 -> "Alma nocturna" to "Tu música suena mejor cuando el resto duerme."
            morning > 0.3 -> "Sol de mañana" to "Empiezas el día con banda sonora."
            top > 0.35 -> "Corazón fiel" to "Cuando algo te gusta, no lo sueltas. Y ${s.artists[0].name} lo sabe."
            s.nArtists >= 15 && s.nArtists.toDouble() / max(1, s.plays) > 0.4 -> "Espíritu explorador" to "Siempre a la caza de algo nuevo."
            s.radioSec / tot > 0.35 -> "Alma de radio" to "Lo tuyo es dejarte sorprender por las emisoras."
            s.novaSec / tot > 0.5 -> "En buenas manos" to "Dejaste que ${Nova.name()} eligiera más de la mitad de lo que sonó."
            else -> "Todoterreno" to "Un poco de todo, a cualquier hora. Así da gusto pinchar."
        }
    }
    private fun build(s: Recap.Stats): List<Slide> {
        val y = s.y; val out = ArrayList<Slide>(); val (hn, hu) = Recap.hours(s.sec)
        out.add(Slide("hola", 0, "Hola. He estado tomando nota de todo lo que has escuchado en $y. ¿Vemos tu año?"))
        out.add(Slide("tiempo", 40, "Has escuchado $hn $hu de música. ${equiv(s.sec)}"))
        s.tracks.getOrNull(0)?.let { t1 -> out.add(Slide("cancion", 90, "Tu canción del año es ${song(t1)}. La pusiste ${veces(t1.plays)}.")) }
        if (s.tracks.size >= 3) out.add(Slide("top5", 140, "Detrás vienen ${song(s.tracks[1], true)} y ${song(s.tracks[2])}."))
        s.artists.firstOrNull { artistOk(it.name) }?.let { a1 -> out.add(Slide("artista", 200, "Tu artista del año es ${a1.name}. Le dedicaste ${Recap.hoursTxt(a1.sec)}.")) }
        val pm = argmax(s.months); val ph = argmax(s.hours); val pd = argmax(s.dows); val fr = franja(ph).phrase
        out.add(Slide("cuando", 260, "Tu mes fue ${Recap.MESES[pm]}. Escuchas sobre todo $fr, y tu día es el ${Momento.DAYS[pd]}."))
        val recSay = ArrayList<String>()
        if (s.streak.n >= 2) recSay.add("Tu mejor racha fue de ${s.streak.n} días seguidos con música.")
        val bd = s.bigDay; if (bd != null && bd.sec >= 1800) recSay.add("Y el ${Recap.fmtDia(bd.ts)} fue tu gran día: ${spokenDur(bd.sec)} de música.")
        val ob = s.obs; if (ob != null) s.tracks.firstOrNull { it.id == ob.id }?.let { r -> recSay.add("El ${Recap.fmtDia(ob.topeTs)} pusiste ${song(r, true)} ${ob.tope} veces. Te entiendo.") }
        if (recSay.isNotEmpty()) out.add(Slide("records", 310, recSay.joinToString(" ")))
        if (s.novaSec / (if (s.sec > 0) s.sec else 1.0) >= 0.1) out.add(Slide("nova", 330, "Una cosa más: el ${Math.round(s.novaSec / s.sec * 100)} por ciento de lo que sonó lo elegí yo. Me lo pasé genial pinchando para ti."))
        val (tl, td) = type(s)
        out.add(Slide("tipo", 20, "Este año has sido… $tl. $td"))
        val now = java.util.Calendar.getInstance()
        val later = y == now.get(java.util.Calendar.YEAR) && now.get(java.util.Calendar.MONTH) < 11
        out.add(Slide("fin", 0, if (later) "Gracias por dejarme ser tu DJ. Y lo que queda de año, a seguir sumando." else "Gracias por dejarme ser tu DJ. ¡A por un ${y + 1} con más música!", last = true))
        return out
    }

    // ---------------------------------------------------------------- abrir, pasar, cerrar
    fun start(st: Recap.Stats) {
        s = st; slides = build(st); i = 0; paused = false; img = null; imgErr = false; imgBytes = null; gen++
        Ventanas.open("recap")
        // (la música de debajo: si no suena nada, tus canciones del año)
        val playing = Player.oyendo()
        var started = false
        if (!playing) { val ids = st.tracks.map { it.id }.filter { Lib.byId(it) != null }.take(30); if (ids.isNotEmpty()) { started = true; Player.playQueue(ids, 0, "library", suya = false) } }
        val my = gen
        main.postDelayed({ if (my == gen) show(0) }, if (started) 700 else 150)
        loop(my)
    }
    fun show(k: Int) {
        if ("recap" !in Ventanas.stack) return
        val ni = k.coerceIn(0, max(0, slides.size - 1)); i = ni; ver++
        val sl = slides.getOrNull(ni) ?: return
        t0 = SystemClock.uptimeMillis(); pausedAt = if (paused) t0 else 0L
        dur = min(16000L, max(6500L, 1500L + sl.say.length * 62L))
        Voz.stop(); spoken = true; sayOn = false
        if (voiceOn() && sl.say.isNotEmpty()) { spoken = false; say0 = SystemClock.uptimeMillis(); Voz.speak(sl.say) } else Nova.setBubble(sl.say)
        if (sl.k == "fin") prepareCard()
    }
    private fun loop(my: Int) {
        main.postDelayed({
            if (my != gen || "recap" !in Ventanas.stack) return@postDelayed
            val sl = slides.getOrNull(i)
            if (sl != null && !paused) {
                val now = SystemClock.uptimeMillis()
                val f = min(1f, (now - t0).toFloat() / dur)
                prog = if (sl.last) 1f else f
                // (la voz: cuando empieza y cuando acaba; si no habla en 3 s, o 12 s tras su tiempo, se sigue)
                if (!spoken) { if (Voz.speaking) sayOn = true else if (sayOn || now - say0 > 3000) spoken = true }
                if (!spoken && now - t0 > dur + 12000) spoken = true
                if (f >= 1 && spoken && !sl.last) show(i + 1)
            }
            loop(my)
        }, 33)
    }
    fun pause(on: Boolean) {
        if (paused == on) return
        paused = on; val now = SystemClock.uptimeMillis()
        if (on) pausedAt = now else { t0 += now - (if (pausedAt > 0) pausedAt else now); pausedAt = 0 }
    }
    fun close() { if ("recap" !in Ventanas.stack) return; gen++; Voz.stop(); Ventanas.gone("recap") }
    fun tap(x: Float) { pause(false); val ni = i + (if (x < 0.3f) -1 else 1); if (ni < slides.size) show(ni) }

    // lo que se toca dentro
    fun playTop() {
        val st = s ?: return; val id = st.tracks.getOrNull(0)?.id ?: return
        if (Lib.byId(id) == null) return
        val t = Player.current()
        if (t == null || t.id != id) Player.playQueue(listOf(id) + st.tracks.drop(1).take(29).map { it.id }.filter { Lib.byId(it) != null }, 0, "library", suya = false)
        else if (!Player.playing) Player.toggle()
    }
    fun listen() {
        val st = s ?: return
        val ids = st.tracks.map { it.id }.filter { Lib.byId(it) != null }.take(50)
        if (ids.isEmpty()) { Nativo.toast("Esas canciones ya no están en tu música"); return }
        val name = "Tu ${st.y}"
        val old = Lib.playlists.firstOrNull { Json.s(it["name"]) == name && Json.s(it["source"]) == "recap" }
        val p = LinkedHashMap(old ?: mapOf("id" to Listas.uid("p"), "name" to name, "createdAt" to System.currentTimeMillis(), "source" to "recap"))
        p["description"] = "Las ${ids.size} canciones que más escuchaste en ${st.y}."; p["trackIds"] = ids
        Listas.put(p)
        close(); Player.playQueue(ids, 0, "library"); Nativo.toast("Suena «$name» y la tienes en tus listas", 3600)
    }
    fun share(save: Boolean) {
        val st = s ?: return
        val go = {
            val b = imgBytes
            if (b != null) {
                pause(true)
                val t1 = st.tracks.getOrNull(0)
                val text = "Mi ${st.y} en Órbita: ${Recap.hoursTxt(st.sec)} de música${if (t1 != null) ". Mi canción del año: «${t1.title}»${if (artistOk(t1.artist)) ", de ${t1.artist}" else ""}" else ""}."
                if (save) Compartir.saveImage(b, "orbita-${st.y}.jpg", "image/jpeg")
                else Compartir.share(b, "orbita-${st.y}.jpg", "image/jpeg", text, "Tu ${st.y} en Órbita")
            }
        }
        if (imgBytes == null) prepareCard { go() } else go()
    }

    // ---------------------------------------------------------------- la imagen para compartir
    private fun prepareCard(then: (() -> Unit)? = null) {
        if (imgBytes != null) { then?.invoke(); return }
        val st = s ?: return; val my = gen
        io.execute {
            val r = try {
                val bmp = image(st)
                val bo = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 92, bo)
                bmp to bo.toByteArray()
            } catch (e: Throwable) { Nativo.note("tu año: ${e.message}"); null }
            main.post {
                if (my != gen) return@post
                if (r == null) { imgErr = true; return@post }
                img = r.first; imgBytes = r.second; then?.invoke()
            }
        }
    }
    private fun font(id: Int): Typeface = Nativo.act?.let { androidx.core.content.res.ResourcesCompat.getFont(it, id) } ?: Typeface.DEFAULT
    private fun hslI(h: Double, s: Double, l: Double): Int { val c = hsl(h.toFloat(), s.toFloat(), l.toFloat()); return android.graphics.Color.argb(255, (c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt()) }
    /** La imagen para compartir, del tamaño de una historia. 9.0 · Con las órbitas detrás, el disco de tu canción asomando y sin rótulos en mayúsculas. */
    fun image(s: Recap.Stats): Bitmap {
        val W = 1080; val H = 1920
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(bmp)
        val hue = UiState.look.h.toDouble(); val sat = max(0.2, UiState.look.s.toDouble())
        val a1 = hslI(hue, 0.96 * sat, 0.64); val a2 = hslI(hue - 45, 0.92 * sat, 0.66); val a3 = hslI(hue + 150, 0.85 * sat, 0.58)
        val unb9 = font(R.font.unbounded_900); val unb7 = font(R.font.unbounded_700); val fig8 = font(R.font.figtree_800); val fig7 = font(R.font.figtree_700); val fig6 = font(R.font.figtree_600)
        c.drawColor(android.graphics.Color.rgb(6, 5, 11))
        fun glow(x: Float, y: Float, r: Float, col: Int, alpha: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); p.shader = RadialGradient(x, y, r, intArrayOf(col, android.graphics.Color.argb(0, 6, 5, 11)), null, Shader.TileMode.CLAMP); p.alpha = (alpha * 255).roundToInt()
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        }
        glow(980f, 180f, 820f, a1, 0.55f); glow(60f, 1500f, 900f, a2, 0.4f); glow(900f, 1700f, 600f, a3, 0.22f)
        val M = 84f
        fun paint(tf: Typeface, size: Float, color: Int, ls: Float = 0f): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; if (ls != 0f) letterSpacing = ls / size }
        fun grad(p: Paint, x0: Float, x1: Float) { p.shader = LinearGradient(x0, 0f, x1, 0f, a1, a2, Shader.TileMode.CLAMP) }
        fun fit(p: Paint, text: String, maxW: Float): String {
            if (p.measureText(text) <= maxW) return text
            var lo = 0; var hi = text.length
            while (lo < hi) { val m = (lo + hi + 1) / 2; if (p.measureText(text.substring(0, m) + "…") <= maxW) lo = m else hi = m - 1 }
            return text.substring(0, lo).trimEnd() + "…"
        }
        fun wrap(p: Paint, text: String, maxW: Float, lines: Int): List<String> {
            val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }; val out = ArrayList<String>(); var cur = ""
            var k = 0
            while (k < words.size) {
                val tryL = if (cur.isNotEmpty()) "$cur ${words[k]}" else words[k]
                if (p.measureText(tryL) <= maxW || cur.isEmpty()) cur = tryL
                else { out.add(cur); cur = words[k]; if (out.size == lines - 1) { cur = words.drop(k).joinToString(" "); break } }
                k++
            }
            if (cur.isNotEmpty()) out.add(cur)
            return out.take(lines).mapIndexed { ix, l -> if (ix == min(lines, out.size) - 1) fit(p, l, maxW) else l }
        }
        fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Int, stroke: Int? = null) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = fill; c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, p)
            if (stroke != null) { val ps = Paint(Paint.ANTI_ALIAS_FLAG); ps.style = Paint.Style.STROKE; ps.strokeWidth = 2f; ps.color = stroke; c.drawRoundRect(RectF(x, y, x + w, y + h), r, r, ps) }
        }
        val fg = android.graphics.Color.rgb(247, 242, 255)
        fun fga(a: Float) = android.graphics.Color.argb((a * 255).roundToInt(), 247, 242, 255)
        // las órbitas, alrededor de la esquina, con dos lunas (donde no hay letra)
        c.save(); c.rotate(-14f, 1000f, 300f)
        for (k in 0..3) {
            val rx = floatArrayOf(150f, 300f, 460f, 640f)[k]; val ry = rx * .36f; val po = Paint(Paint.ANTI_ALIAS_FLAG); po.style = Paint.Style.STROKE; po.strokeWidth = 3f; po.color = fga(.17f - .03f * k)
            c.drawOval(RectF(1000f - rx, 300f - ry, 1000f + rx, 300f + ry), po)
            if (k < 2) { val an = if (k == 0) 1.5 else -1.3; val pl = Paint(Paint.ANTI_ALIAS_FLAG); pl.color = if (k == 0) a1 else a2; c.drawCircle(1000f + rx * Math.cos(an).toFloat(), 300f + ry * Math.sin(an).toFloat(), 14f - 3f * k, pl) }
        }
        c.restore()
        c.drawText("Órbita", M, 150f, paint(unb7, 42f, fg))
        paint(fig7, 38f, fga(.8f)).also { it.textAlign = Paint.Align.RIGHT; c.drawText(fit(it, "Mi DJ, ${Nova.name()}", 520f), W - M, 150f, it) }
        val pMi = paint(unb9, 172f, fg); grad(pMi, M, M + 820); c.drawText("Mi ${s.y}", M - 6, 352f, pMi)
        // el tiempo
        val (hn, hu) = Recap.hours(s.sec)
        val pBig = paint(unb9, 216f, fg); val hw = pBig.measureText(hn); c.drawText(hn, M - 8, 626f, pBig)
        val pU = paint(fig8, 56f, a1); val unitX = M + hw + 30
        if (unitX + pU.measureText("de música") < W - M) { c.drawText(hu, unitX, 556f, pU); pU.color = fg; c.drawText("de música", unitX, 622f, pU) }
        else c.drawText("$hu de música", M, 700f, pU)
        val pC = paint(fig6, 39f, fga(.8f)); c.drawText(fit(pC, "${Recap.nES(s.plays.toDouble())} canciones, ${Recap.nES(s.nArtists.toDouble())} ${if (s.nArtists == 1) "artista" else "artistas"} y ${Recap.nES(s.nDays.toDouble())} ${if (s.nDays == 1) "día" else "días"} con música", W - 2 * M), M, 768f, pC)
        // la canción del año
        s.tracks.getOrNull(0)?.let { t1 ->
            val y0 = 822f; val h0 = 316f
            rrect(M, y0, W - 2 * M, h0, 36f, android.graphics.Color.argb(18, 255, 255, 255), android.graphics.Color.argb(31, 255, 255, 255))
            val cs = 252f; val cx = M + 32; val cy = y0 + 32; val t = Lib.byId(t1.id)
            // (el disco, asomando por detrás)
            val rd = cs * .47f; val dx = cx + cs * .73f; val dy = cy + cs / 2; val pd0 = Paint(Paint.ANTI_ALIAS_FLAG); pd0.color = android.graphics.Color.rgb(14, 11, 22); c.drawCircle(dx, dy, rd, pd0)
            pd0.style = Paint.Style.STROKE; pd0.strokeWidth = 1.5f; for (k in 0 until 14) { pd0.color = fga(if (k % 4 == 0) .2f else .09f); c.drawCircle(dx, dy, rd * (1f - .045f * k), pd0) }
            c.save(); val clip = android.graphics.Path(); clip.addRoundRect(RectF(cx, cy, cx + cs, cy + cs), 26f, 26f, android.graphics.Path.Direction.CW); c.clipPath(clip)
            var drew = false
            val f = t?.let { Lib.bigCoverFile(it) ?: Lib.coverFile(it) }
            if (f != null) try {
                val im = BitmapFactory.decodeFile(f.absolutePath)
                if (im != null) { val sc = max(cs / im.width, cs / im.height); val w = im.width * sc; val h = im.height * sc; c.drawBitmap(im, null, RectF(cx + (cs - w) / 2, cy + (cs - h) / 2, cx + (cs + w) / 2, cy + (cs + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG)); drew = true }
            } catch (ignored: Throwable) { }
            if (!drew) {
                val ph = Momento.phHue(t)
                val p = Paint(Paint.ANTI_ALIAS_FLAG); p.shader = LinearGradient(cx, cy, cx + cs, cy + cs, hslI(ph, 0.7, 0.55), hslI(ph + 50, 0.7, 0.3), Shader.TileMode.CLAMP)
                c.drawRect(cx, cy, cx + cs, cy + cs, p)
                val pt = paint(unb9, 120f, android.graphics.Color.argb(230, 255, 255, 255)); pt.textAlign = Paint.Align.CENTER
                c.drawText(((t1.title.trim().take(1)).ifEmpty { "♪" }).uppercase(), cx + cs / 2, cy + cs / 2 + 44, pt)
            }
            c.restore()
            val tx = cx + cs * 1.2f + 34; val tw = W - M - 32 - tx
            c.drawText("Mi canción del año", tx, cy + 32, paint(fig7, 34f, a1))
            val pT = paint(unb7, 46f, fg); val tl = wrap(pT, t1.title, tw, 2); tl.forEachIndexed { ix, l -> c.drawText(l, tx, cy + 98 + ix * 58, pT) }
            val yy = cy + 96 + tl.size * 58
            val pa = paint(fig6, 36f, fga(.8f)); c.drawText(fit(pa, if (artistOk(t1.artist)) "${t1.artist}, ${veces(t1.plays)}" else Cerebro.cap(veces(t1.plays)), tw), tx, yy, pa)
        }
        // el top 5 y los artistas
        val colW = (W - 2 * M - 40) / 2; val y1 = 1216f
        fun col(x: Float, head: String, rows: List<String>) {
            c.drawText(head, x, y1, paint(fig7, 36f, a1))
            rows.forEachIndexed { ix, r ->
                val yy = y1 + 72 + ix * 66
                c.drawText("${ix + 1}", x, yy, paint(unb9, 34f, if (ix > 0) fga(0.5f) else a1))
                val pr = paint(fig7, 36f, fg); c.drawText(fit(pr, r, colW - 56), x + 52, yy, pr)
            }
        }
        col(M, "Mis canciones", s.tracks.take(5).map { it.title })
        col(M + colW + 40, "Mis artistas", s.artists.filter { artistOk(it.name) }.take(5).map { it.name })
        // qué tipo de oyente
        val (tl) = type(s); val y2 = 1600f
        rrect(M, y2, W - 2 * M, 170f, 36f, android.graphics.Color.argb(18, 255, 255, 255))
        c.drawText("Este año he sido", M + 36, y2 + 60, paint(fig7, 34f, fga(.8f)))
        paint(unb9, 62f, fg).also { grad(it, M + 36, M + 700); c.drawText(fit(it, tl, W - 2 * M - 72), M + 33, y2 + 136, it) }
        val pd = argmax(s.dows); val ph = argmax(s.hours); val day = Momento.DAYS[pd]
        val pf = paint(fig6, 37f, fga(.8f)); val cola = Cerebro.cap(franja(ph).phrase) + " y los " + day + (if (day.endsWith("s")) "" else "s") + "." + if (s.streak.n >= 2) " Racha de ${s.streak.n} días." else ""
        c.drawText(fit(pf, cola, W - 2 * M), M, 1846f, pf)
        return bmp
    }
}

/** Compartir y guardar imágenes (lo que la web pedía a «MusicLibrary»: «shareFile» y «saveImage»). */
object Compartir {
    fun share(bytes: ByteArray, name: String, mime: String, text: String, title: String) {
        val a = Nativo.act ?: return
        try {
            val dir = File(a.cacheDir, "compartir"); dir.mkdirs()
            dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
            val f = File(dir, name); f.writeBytes(bytes)
            val uri: Uri = try { androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".fileprovider", f) } catch (t: Throwable) { insertImage(bytes, name, mime) ?: throw t }
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text)
            send.clipData = android.content.ClipData.newRawUri(name, uri); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val ch = Intent.createChooser(send, title); ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(ch)
        } catch (e: Throwable) { Nativo.toast("No he podido compartir la imagen", 3800) }
    }
    private fun insertImage(bytes: ByteArray, name: String, mime: String): Uri? {
        val a = Nativo.act ?: return null
        if (Build.VERSION.SDK_INT < 29) return null
        val v = ContentValues(); v.put(MediaStore.MediaColumns.DISPLAY_NAME, name); v.put(MediaStore.MediaColumns.MIME_TYPE, mime); v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Orbita")
        val uri = a.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        a.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
        return uri
    }
    fun saveImage(bytes: ByteArray, name: String, mime: String) {
        val a = Nativo.act ?: return
        try {
            val where = if (Build.VERSION.SDK_INT >= 29) { insertImage(bytes, name, mime) ?: throw IllegalStateException("insert"); "Galería › Orbita" }
            else { val dir = a.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: a.filesDir; dir.mkdirs(); val f = File(dir, name); f.writeBytes(bytes); f.absolutePath }
            Nativo.toast("Imagen guardada en $where", 4200)
        } catch (e: Throwable) { Nativo.toast("No he podido guardar la imagen", 3800) }
    }
}
