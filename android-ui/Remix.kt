package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 6.2 beta 4 · «Crear un remix»: eliges de 3 a 8 canciones y DJ Nova hace con ellas un remix de fiesta (el motor está
 * en NovaRemix.java): escucha cada canción, coge su mejor trozo, las pone al mismo ritmo sin cambiarles el tono, las
 * mezcla como una DJ con su voz de fiesta y lo guarda en tu biblioteca como una canción más, con su portada.
 *
 * 7.0 beta 1 · «Remix 2.0»: hasta 15 canciones; «Duración» (corta, normal o larga: unos 35, 60 o 90 s de cada una),
 * «Estilo» (fiesta, chill, reguetón o electrónica) y si Nova dice el nombre de cada canción; «Otra versión» rehace el
 * último con otro orden y otros pasos sin volver a escuchar las canciones (lo escuchado se guarda mientras la app sigue
 * abierta).
 *
 * 7.0 beta 2 · la Cabina de DJ ([Cabina]): el remix a tu manera. [hear] escucha una canción (o da la ya escuchada) y
 * start(cab = true) hace el remix con el orden, los trozos y los pasos de la Cabina. [lastPlan]: el plan del último remix,
 * para «Retocar en la Cabina».
 *
 * 7.0 beta 3 · voces separadas ([Voces]): con el separador descargado, Nova quita la voz de la que se va en algunos pasos
 * y hace algún mashup (la voz de una sobre la música de otra). Se separa solo lo que hace falta, mientras se mezcla.
 */
internal object Remix {
    const val MIN = 3
    const val MAX = 15
    // 7.0 · cómo lo quieres (se recuerda)
    var dur by mutableStateOf("5")           // 8.2 · lo que dura el remix (min): 5 | 8 | 12 | 20
    var style by mutableStateOf("fiesta")    // fiesta | chill | regueton | electro
    var names by mutableStateOf(true)        // Nova dice el nombre de cada canción
    val DURS = listOf("5" to "5 min", "8" to "8 min", "12" to "12 min", "20" to "20 min")
    /** (8.2) lo que dura cada canción en el Estudio, si no eliges su trozo (allí mandas tú en el orden y los pasos) */
    var durCab by mutableStateOf("normal")   // corta | normal | larga
    val DURS_CAB = listOf("corta" to "Corta", "normal" to "Normal", "larga" to "Larga")
    /** 8.2 · Los minutos de una opción (las de antes, «corta», «normal» y «larga», se pasan a 5 u 8 minutos). */
    fun durDe(d: String?): String? = when (d) { "corta", "normal" -> "5"; "larga" -> "8"; else -> d?.takeIf { x -> DURS.any { it.first == x } } }
    /** Los minutos que durará el remix. */
    fun minutos(): Double = if (minPrueba > 0) minPrueba else dur.toDoubleOrNull() ?: 5.0
    /** (solo para las pruebas del emulador, donde se hace muy despacio: un remix más corto) */
    @Volatile var minPrueba = 0.0
    val STYLES = listOf("fiesta" to "Fiesta", "chill" to "Chill", "regueton" to "Reguetón", "electro" to "Electrónica")
    fun perSong(d: String = durCab): Double = when (d) { "corta" -> 35.0; "larga" -> 90.0; else -> 60.0 }
    internal fun styleIdx(): Int = when (style) { "chill" -> NovaRemix.CHILL; "regueton" -> NovaRemix.REGUETON; "electro" -> NovaRemix.ELECTRO; else -> NovaRemix.FIESTA }
    // 8.0 fase 5 · su personalidad (techno, house, EDM, hip-hop o ambient: encima del estilo) y lo que le pides con tus palabras
    // (8.2 beta 2 · ahora «Género», con los cuatro nuevos: Melodic Techno, Industrial Techno, Deep House y Festival EDM)
    var perso by mutableStateOf("")          // "" ninguno | techno | melodic | industrial | house | deep | edm | festival | hiphop | ambient
    var pide by mutableStateOf("")
    val PERSOS = listOf("" to "Ninguno", "techno" to "Techno", "melodic" to "Melodic Techno", "industrial" to "Industrial Techno", "house" to "House",
        "deep" to "Deep House", "edm" to "EDM", "festival" to "Festival EDM", "hiphop" to "Hip-Hop", "ambient" to "Ambient")
    internal fun persoIdx(): Int = NovaRemix.persoDe(perso)
    /** El nombre del género elegido («Deep House»; «» si ninguno). */
    fun persoTitulo(d: String = perso): String = if (d.isEmpty()) "" else PERSOS.firstOrNull { it.first == d }?.second ?: ""
    /**
     * 8.2 beta 2 · Su banda: con un género, Nova toca encima su batería, su bajo, sus acordes, su melodía y su textura,
     * siguiendo los acordes de tus canciones (se recuerda). Con su banda basta una canción: la convierte entera a ese género.
     */
    var banda by mutableStateOf(true)
    fun pickBanda(on: Boolean) { banda = on; Prefs.set("rxBanda", on) }
    /** Las canciones que hacen falta: una si hay género y banda («Convierte esta canción en…»); si no, [MIN]. */
    fun minNeed(): Int = if (perso.isNotEmpty() && banda) 1 else MIN
    /** Si con n canciones lo que se hace es convertir una canción entera a un género (no un remix de varias). */
    fun convierte(n: Int): Boolean = n == 1 && perso.isNotEmpty() && banda
    private fun loadOpts() {
        val d0 = Prefs.str("rxDur", "5")
        dur = durDe(d0) ?: "5"
        durCab = Prefs.str("rxDurCab", if (d0 == "corta" || d0 == "larga") d0 else "normal").takeIf { d -> DURS_CAB.any { it.first == d } } ?: "normal"
        style = Prefs.str("rxStyle", "fiesta").takeIf { d -> STYLES.any { it.first == d } } ?: "fiesta"
        names = Prefs.bool("rxNames", true)
        perso = Prefs.str("rxPerso", "").takeIf { d -> PERSOS.any { it.first == d } } ?: ""
        banda = Prefs.bool("rxBanda", true)
        pide = Prefs.str("rxPide", "")
    }
    fun pickDur(d: String) { durDe(d)?.let { dur = it; Prefs.set("rxDur", it) } }
    fun pickDurCab(d: String) { if (DURS_CAB.any { it.first == d }) { durCab = d; Prefs.set("rxDurCab", d) } }
    fun pickStyle(d: String) { style = d; Prefs.set("rxStyle", d) }
    fun pickNames(on: Boolean) { names = on; Prefs.set("rxNames", on) }
    fun pickPerso(d: String) { perso = if (PERSOS.any { it.first == d }) d else ""; Prefs.set("rxPerso", perso) }
    /**
     * 8.0 fase 5 · Lo que le pides con tus palabras: lo que se ve (personalidad, estilo y lo que dura) se pone al momento
     * en sus botones; lo demás («melódico», la voz, sin efectos o sin sonidos) se aplica al hacer el remix ([pideOpts]).
     */
    fun ponPide(t: String) {
        pide = t.take(200); Prefs.set("rxPide", pide)
        val q = NovaRemix.Pide.de(pide)
        if (q.perso >= 0) pickPerso(NovaRemix.PNAME[q.perso])
        if (q.style >= 0) { pickStyle(NovaRemix.SNAME[q.style]); pickPerso("") }
        if (q.minutos > 0) pickDur(q.minutos.roundToInt().toString()) else if (q.perSong > 0) pickDur(if (q.perSong >= 85) "12" else "5")
        // (8.2 beta 2 · «sin tu banda»; y «conviértela en deep house» es con su banda)
        if (q.sinBanda) pickBanda(false) else if (q.convierte && q.perso >= 0) pickBanda(true)
    }
    fun pideTexto(): String = NovaRemix.Pide.de(pide).texto()
    /** Lo que se aplica al hacer el remix de lo que has pedido con tus palabras (cabina: sin tocar sus efectos ni sus sonidos). */
    fun pideOpts(op: NovaRemix.Opts, cabina: Boolean = false) {
        val q = NovaRemix.Pide.de(pide)
        if (q.melodico) op.melodico = true
        // (8.2 beta 2 · su banda, como esté elegida; y «conviértela en…»: con dos canciones, las lleva más lejos de su ritmo)
        op.banda = banda && !q.sinBanda
        if (cabina) return
        if (q.convierte) op.convierte = true
        if (q.voz >= 0) op.voz = q.voz
        if (q.sinEfectos) op.novaFx = false
        if (q.sinSonidos) op.novaSynth = false
        if (q.master == 0) op.master = false else if (q.master == 2) { op.master = true; op.masterLufs = -9.0 }
    }
    /** Cómo pincha con cada género (y, con su banda, lo que toca encima). */
    fun persoNote(d: String = perso, conBanda: Boolean = banda): String {
        val como = when (d) {
            "techno" -> "Techno: fundidos largos cambiando los graves y ecos dub. Si tus canciones llegan, las lleva a 124–132 BPM."
            "melodic" -> "Melodic Techno: fundidos largos y subidas que respiran, con aire. Las lleva a 120–126 BPM."
            "industrial" -> "Industrial Techno: oscuro y duro, con fundidos largos cambiando los graves. Las lleva a 130–140 BPM."
            "house" -> "House: fundidos y filtros que respiran, a 120–126 BPM."
            "deep" -> "Deep House: cálido y con swing, con filtros que respiran. Las lleva a 118–124 BPM."
            "edm" -> "EDM: subidas, parones y drops con golpes y caídas de graves."
            "festival" -> "Festival EDM: subidas con redoble, parones y drops enormes, como en un festival. Las lleva a 126–130 BPM."
            "hiphop" -> "Hip-Hop: cortes secos, ecos de cinta y redobles cortos, con un toque lo-fi."
            "ambient" -> "Ambient: fundidos muy largos y una reverb que brilla, sin golpes."
            else -> return ""
        }
        val toca = when (d) {
            "techno" -> "bombo seco, un bajo que rueda y acordes dub con eco"
            "melodic" -> "bombo redondo, un bajo que rueda, arpegios y colchones"
            "industrial" -> "bombo sucio, metales, ruido y un dron grave"
            "house" -> "bombo a negras, palmas, un bajo que salta y piano"
            "deep" -> "bombo suave, charles con swing, un bajo cálido y acordes de órgano o piano con séptimas"
            "edm" -> "bombo que hace bombear todo, supersierras y redobles en las subidas"
            "festival" -> "bombo de festival que hace bombear todo, supersierras, una melodía arriba y redobles en las subidas"
            "hiphop" -> "batería con swing, un 808 y piano eléctrico"
            else -> "colchones, un bajo largo, una melodía lejana y aire, sin batería"
        }
        return if (conBanda) "$como Su banda toca encima $toca, siguiendo los acordes de tus canciones."
            else "$como Sin su banda: solo ${if (d == "ambient") "sus colchones" else "su caja de ritmos"} y sus sonidos, como antes."
    }
    /** Lo que durará, más o menos (minutos), con n canciones. */
    fun estMin(n: Int): Int = max(1, minutos().roundToInt())
    // lo ya escuchado (para «otra versión» y para no volver a escuchar las mismas): el análisis tal cual salió
    private val heard = LinkedHashMap<String, NovaRemix.Song>()
    var lastIds: List<String> = emptyList(); private set
    var lastSeed = 0L; private set
    /** (7.0 beta 2) el plan del último remix: para retocarlo en la Cabina */
    var lastPlan: NovaRemix.Plan? = null; private set
    /**
     * (8.2 beta 3) Nova QC: de las tres versiones del último remix, la segunda (ya mirada, corregida y probada en corto),
     * con lo que hace falta para hacerla: «Otra versión» la da sin rehacer nada (si siguen las mismas canciones y opciones).
     */
    private class Segunda(val ids: List<String>, val firma: String, val plan: NovaRemix.Plan, val base: List<NovaRemix.Song>, val op: NovaRemix.Opts, val prod: NovaQC.Produccion)
    @Volatile private var segunda: Segunda? = null
    /** Lo que cambia el plan (si cambia, la segunda ya no vale). */
    private fun firmaOpts(): String = "${minutos()}|${styleIdx()}|${persoIdx()}|$banda|$pide|${Voces.usable()}|${Pistas.usable()}"
    /** Si «Otra versión» dará la segunda de las tres que probó. */
    fun haySegunda(): Boolean = segunda?.let { it.ids == lastIds && it.firma == firmaOpts() } == true
    val picked = mutableStateListOf<String>()
    var query by mutableStateOf("")
    var busy by mutableStateOf(false)
    /** (8.2 beta 2) el género al que se está convirtiendo una canción entera («» si es un remix de varias) */
    var conv by mutableStateOf("")
    var step by mutableStateOf("")
    var prog by mutableFloatStateOf(0f)
    var result by mutableStateOf("")
    var warn by mutableStateOf<List<String>>(emptyList())
    var err by mutableStateOf("")
    /** (8.0) la revisión de Nova del último remix (JSON de NovaRemix.Renderer.revision) y su partitura */
    var rev by mutableStateOf("")
    /** (8.2) Nova QC: lo técnico del último remix, medido (JSON de NovaRemix.Renderer.qc) */
    var qc by mutableStateOf("")
    @Volatile var partitura = ""
    // (para las pruebas y el diagnóstico)
    @Volatile var info = ""; @Volatile var ms = 0L; @Volatile var voices = ""; @Volatile var coverErr = ""
    /** 8.2 · los estilos de voz que ha usado Nova en el último remix (para la información y las pruebas) */
    @Volatile var vozEstilos = ""
    @Volatile private var stop = false
    @Volatile private var sep: AutoCloseable? = null
    private val main = Handler(Looper.getMainLooper())
    // (8.0 fase 7) el último remix en crudo (sin mastering) y lo que decidió Nova: para guardarlo en WAV o FLAC
    private class Ultimo(val crudo: File, val aj: NovaMaster.Ajuste, val title: String, val id: String, val frames: Long)
    @Volatile private var ultimo: Ultimo? = null
    var expState by mutableStateOf("")          // "" · "haciendo" · "listo" · "error"
    var expFmt by mutableStateOf("")
    var expProg by mutableFloatStateOf(0f)
    var expDonde by mutableStateOf("")
    @Volatile private var expFile: File? = null
    @Volatile private var expStop = false
    @Volatile var masterMs = 0L

    /** Las que pueden ir en un remix: las tuyas de 15 s a 12 min (no las de internet ni los remix ya hechos). */
    fun usable(t: Track): Boolean = !t.net && t.kind != "yt" && !t.srcKey.startsWith("remix|") && (t.duration <= 0 || t.duration in 15.0..720.0)

    /** Abrir la ventana (con una canción ya elegida, si se dice). */
    fun open(withId: String? = null) {
        if (!busy) loadOpts()
        if (!busy && result.isNotEmpty()) { result = ""; picked.clear(); warn = emptyList() }
        err = ""
        if (!busy && withId != null && withId !in picked && picked.size < MAX) Lib.byId(withId)?.let { if (usable(it)) picked.add(withId) }
        // (8.0 fase 7) el crudo de un remix de antes de cerrar la app ya no sirve: fuera (puede ocupar cientos de MB)
        if (!busy && ultimo == null && expState != "haciendo") try { Nativo.act?.cacheDir?.listFiles()?.forEach { if (it.name.startsWith("remix-crudo")) it.delete() } } catch (ignored: Throwable) { }
        Toque.tick(); Ventanas.open("remix")
    }
    fun toggle(id: String) {
        if (busy) return
        if (id in picked) picked.remove(id)
        else if (picked.size >= MAX) { Nativo.toast("Como mucho $MAX canciones en un remix"); return }
        else picked.add(id)
        Nativo.haptic(longArrayOf(0, 6))
    }
    fun again() { result = ""; picked.clear(); warn = emptyList(); err = ""; query = ""; conv = "" }
    fun cancel() { if (busy) { stop = true; step = "Parando…" } }

    private fun set(s: String, p: Float) { main.post { step = s; prog = p } }

    /**
     * «Otra versión»: las mismas canciones, otro orden y otros pasos. (8.2 beta 3) Primero, la segunda de las tres versiones
     * que Nova probó (sin rehacer nada); después, tres nuevas.
     */
    fun other() {
        if (busy || lastIds.isEmpty()) return
        picked.clear(); picked.addAll(lastIds)
        val sg = segunda?.takeIf { it.ids == lastIds && it.firma == firmaOpts() }
        if (sg != null) { start(sg.plan.seed, cab = false, otra = true, usar = sg); return }
        var sd = System.nanoTime() and 0x7FFFFFFFL; if (sd == 0L || sd == lastSeed) sd += 7
        start(sd)
    }
    /** (8.2 beta 3) Las semillas de las tres versiones: la pedida (0: la de siempre) y dos al azar, distintas. */
    private fun semillas(seed: Long): LongArray {
        val r = java.util.Random(System.nanoTime() xor seed)
        val o = longArrayOf(seed, 0L, 0L)
        for (k in 1..2) { var x: Long; do { x = r.nextLong() and 0x7FFFFFFFL } while (x == 0L || x == lastSeed || o.take(k).contains(x)); o[k] = x }
        return o
    }
    // (8.2 beta 3) las huellas de tus últimos remixes (las 20 últimas): para que el siguiente no se parezca demasiado
    private fun huellasFile(): File = File(Store.root.parentFile, "nova-huellas.txt")
    private fun huellas(): List<String> = try { huellasFile().takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.takeLast(20) ?: emptyList() } catch (e: Throwable) { emptyList() }
    private fun guardaHuella(h: String) {
        if (h.isBlank()) return
        try { val l = (huellas() + h).takeLast(20); huellasFile().writeText(l.joinToString("\n") + "\n") } catch (e: Throwable) { Nativo.note("remix: la huella no se guarda: ${e.message}") }
    }

    /**
     * Escucha una canción (en el hilo de quien llama: tarda) o da la ya escuchada: su análisis tal cual salió, para
     * planear con él. Antes de escucharla dice su título a [onListen]. null si ya no está en la biblioteca.
     */
    internal fun hear(id: String, onListen: (String) -> Unit): NovaRemix.Song? {
        val t = Lib.byId(id) ?: return null
        val src = Lib.src(t) ?: throw IllegalStateException("No encuentro el archivo de «${t.title}»")
        // (ya escuchada: su análisis, tal cual)
        val known = synchronized(heard) { heard[id]?.takeIf { it.src == src } }
        if (known != null) return known.copy()
        val a = Analizador.get(t)
        // (8.0 fase 3) ya escuchada otro día: su análisis guardado (ritmo, compases, partes y frases), sin escucharla otra vez
        val f = try { anaFile(id, src) } catch (e: Throwable) { null }
        val saved = if (f != null) NovaRemix.Song.read(f, t.id, src, t.title, Mezcla.anaKey(a), a?.energy ?: 0.5) else null
        if (saved != null) {
            try { f?.setLastModified(System.currentTimeMillis()) } catch (e: Throwable) {}
            anaHits++
            synchronized(heard) { heard.remove(id); heard[id] = saved.copy(); while (heard.size > 40) heard.remove(heard.keys.first()) }
            return saved
        }
        onListen(t.title)
        val pcm = Analizador.decode(src, 8.0) ?: throw IllegalStateException("No he podido leer «${t.title}»")
        val l = pcm.first; val r = pcm.second
        val mono = if (r == null) l else FloatArray(l.size) { (l[it] + r[it]) * 0.5f }
        val hint = if (a != null && a.bpm > 0 && a.conf >= 1.2) a.bpm else 0.0
        val down = if (a != null && a.barSure >= 0.25 && a.downIn.isFinite()) a.downIn else Double.NaN
        val an = NovaRemix.analyze(t.id, src, t.title, mono, Analizador.SR, hint, down, Mezcla.anaKey(a), a?.energy ?: 0.5)
        // (8.2 beta 1 · y dónde canta: con sus dos lados; en mono no se sabe)
        an.vt = try { NovaEscucha.voz(l, r, Analizador.SR) } catch (e: Throwable) { null }
        Nativo.note("remix: «${t.title}»: ${an.entiende()} · voz: ${NovaEscucha.ultima}")
        if (f != null) try { an.write(f); anaPrune() } catch (e: Throwable) { Nativo.note("remix: el análisis no se guarda: ${e.message}") }
        synchronized(heard) { heard.remove(id); heard[id] = an.copy(); while (heard.size > 40) heard.remove(heard.keys.first()) }
        return an
    }

    // (8.0 fase 3) los análisis guardados: uno por canción, los 300 últimos usados (unos 80 KB cada uno)
    @Volatile var anaHits = 0
    private fun anaDir(): File = File(Store.root.parentFile, "nova-analisis").also { it.mkdirs() }
    private fun anaFile(id: String, src: String): File {
        val h = java.security.MessageDigest.getInstance("SHA-1").digest("$id|$src".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(anaDir(), h.take(24) + ".ana")
    }
    private fun anaPrune() {
        val fs = anaDir().listFiles()?.filter { it.name.endsWith(".ana") } ?: return
        if (fs.size > 300) fs.sortedBy { it.lastModified() }.take(fs.size - 300).forEach { it.delete() }
    }
    fun anaCount(): Int = try { anaDir().listFiles()?.count { it.name.endsWith(".ana") } ?: 0 } catch (e: Throwable) { 0 }

    /**
     * Hacer el remix (en su hilo: tarda un rato). seed ≠ 0: otra versión. cab: con lo elegido en la Cabina. (8.2 beta 3)
     * Sin la Cabina, Nova hace tres versiones, las mira, las corrige, prueba en corto las dos mejores y se queda con la
     * mejor; usar: la segunda que ya probó (la de «Otra versión»). otra: si el título dice «otra versión».
     */
    fun start(seed: Long = 0L, cab: Boolean = false) = start(seed, cab, seed != 0L, null)
    private fun start(seed: Long, cab: Boolean, otra: Boolean, usar: Segunda?) {
        if (busy) return
        if (expState == "haciendo") { Nativo.toast("Espera a que acabe de guardarse el remix de antes", 3200); return }
        val ids = if (usar != null) usar.ids else if (cab) Cabina.ids.toList() else picked.toList()
        // (8.2 beta 2 · con un género y su banda basta una: la convierte entera)
        val need = if (cab) MIN else minNeed()
        if (ids.size < need) { Nativo.toast(if (need == 1) "Elige una canción" else "Elige al menos $MIN canciones"); return }
        val act = Nativo.act ?: return
        busy = true; stop = false; err = ""; result = ""; warn = emptyList(); step = "Empezando…"; prog = 0f; rev = ""; qc = ""
        conv = if (!cab && convierte(ids.size)) persoTitulo() else ""
        olvidaCrudo(act)
        Toque.tick()
        // (8.2 · el remix dura los minutos elegidos: Nova reparte sus partes y, si hace falta, vuelve a alguna canción)
        val op = if (usar != null) usar.op.copia() else if (cab) Cabina.opts() else NovaRemix.Opts().also { it.minutos = minutos(); it.perSong = (minutos() * 60 / max(ids.size, MIN)).coerceIn(30.0, 120.0); it.style = styleIdx(); it.perso = persoIdx(); it.seed = seed; it.stems = Voces.usable(); it.pistas = Pistas.usable(); pideOpts(it) }
        val sayNames = names
        val again = otra
        val firma = firmaOpts()
        val th = Thread({
            val t0 = System.currentTimeMillis()
            var tmp: File? = null
            var crudoTmp: File? = null
            try {
                // 1 · escuchar cada canción (con la segunda ya hecha, ya están escuchadas: va en su plan)
                val songs = ArrayList<NovaRemix.Song>()
                if (usar == null) for ((i, id) in ids.withIndex()) {
                    if (stop) throw InterruptedException()
                    val an = hear(id) { title -> set("Escuchando «$title» (${i + 1} de ${ids.size})", 0.02f + 0.33f * i / ids.size) }
                    if (an == null) { if (cab) throw IllegalStateException("Una canción del Estudio ya no está en tu biblioteca"); continue }
                    songs.add(an)
                }
                if (usar == null && songs.size < need) throw IllegalStateException(if (need == 1) "No he podido leer la canción" else "Hacen falta al menos $MIN canciones que se puedan leer")
                // 2 · el plan. (8.2 beta 3 · Nova QC) Sin la Cabina, tres versiones: las mira, las corrige, prueba en corto
                // las dos mejores (unos compases de verdad: la entrada, un drop y un paso) y se queda con la mejor
                val hist = huellas()
                val base = usar?.base ?: songs.map { it.copy() }
                var prod: NovaQC.Produccion? = null
                var plan: NovaRemix.Plan
                if (usar != null) { set("Preparando la segunda versión que probé", 0.37f); prod = usar.prod.otra(); plan = usar.plan }
                else if (cab) { set("Buscando lo mejor de cada una", 0.37f); plan = NovaRemix.plan(songs, op) }
                else {
                    set("Diseñando tres versiones", 0.37f)
                    val fac = NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }
                    val pr = NovaQC.produce(base, op, semillas(seed), hist, fac, NovaMaster.Para { stop },
                        NovaMaster.Avance { f -> set("Probando en corto sus momentos clave · ${(f * 100).roundToInt()} %", 0.37f + 0.05f * f.toFloat()) })
                    prod = pr; plan = pr.plan()
                    Nativo.note("remix: Nova QC: ${pr.versiones.size} versiones en ${pr.ms} ms (pruebas ${pr.msPruebas} ms) · elegida la ${pr.elegida.num}.ª (semilla ${pr.elegida.semilla}) · ${pr.por}")
                }
                // (si un separador no se puede abrir: la misma versión, sin lo que lo necesita)
                val rehaz = {
                    if (cab) NovaRemix.plan(base.map { it.copy() }, op)
                    else NovaQC.version(base, op, plan.seed, hist).also { v -> prod?.cambia(v) }.plan
                }
                // (7.0 beta 3 · si hay que separar voces, el separador; si no se puede abrir, el remix sin separar)
                // ((8.0 fase 6) y si hay pasos por pistas, roturas o volúmenes de pistas, el de las 4 pistas, que también
                // saca la voz; si no se puede abrir, sin pistas)
                var sp4: NovaStems? = null
                if (NovaRemix.sepNeed(plan) and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0) {
                    set("Preparando el separador de pistas", 0.43f)
                    sp4 = Pistas.separator()
                    if (sp4 == null) { op.pistas = false; plan = rehaz() }
                }
                var spv: NovaVoces? = null
                if (sp4 == null && NovaRemix.sepNeed(plan) and NovaRemix.P_VOZ != 0) {
                    set("Preparando el separador de voces", 0.43f)
                    spv = Voces.separator()
                    if (spv == null) { op.stems = false; plan = rehaz() }
                }
                val sp: NovaRemix.Separator? = sp4 ?: spv
                sep = sp4 ?: spv
                // 3 · la voz de DJ
                set("Preparando la voz de ${Nova.djName()}", 0.44f)
                val vz = makeVoices(act, 60 / plan.T, plan, sayNames)
                // 4 · la mezcla, a un archivo
                val r = NovaRemix.Renderer(plan, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, vz).sep(sp)
                info = plan.info(); partitura = plan.partitura()
                val out = File(act.cacheDir, "remix-${System.currentTimeMillis()}.m4a"); tmp = out
                val what = if (plan.convierte) "Tocando encima con su banda" + (if (sp4 != null) " y separando pistas" else "")
                    else if (sp4 != null) "Mezclando y separando pistas" else if (sp != null) "Mezclando y separando voces" else "Mezclando como una DJ"
                // (8.0 fase 7 · con mastering: primero «en crudo» a un archivo, midiéndolo todo; luego Nova decide, lo corrige
                // y lo masteriza desde ese archivo. Si no hay sitio para el crudo, como antes: sin mastering)
                val crudo = File(act.cacheDir, "remix-crudo-${System.currentTimeMillis()}.pcm")
                val needBytes = (r.total + NovaRemix.SR * 4L) * 4L
                val master = plan.master && act.cacheDir.usableSpace > needBytes + 300L * 1024 * 1024
                var rv: String
                var aj: NovaMaster.Ajuste? = null
                if (master) {
                    crudoTmp = crudo
                    r.crudo = true
                    val antes = NovaMaster.Mide(false)
                    try {
                        NovaMaster.Escritor(crudo).use { w ->
                            val buf = FloatArray(4096 * 2); var lastP = -1
                            while (true) {
                                if (stop) throw InterruptedException()
                                val k = r.read(buf, 4096); if (k < 0) break
                                antes.push(buf, k); w.write(buf, k)
                                val pr = (r.progress() * 100).toInt(); if (pr != lastP) { lastP = pr; set("$what · $pr %", 0.45f + 0.4f * r.progress().toFloat()) }
                            }
                        }
                    } finally { r.close() }
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    // 5 · Nova lo escucha entero: decide qué corregir, lo ajusta y lo masteriza
                    set("${Nova.djName()} lo escucha entero", 0.86f)
                    val tm = System.currentTimeMillis()
                    val tr = r.tramos()
                    val a = try { NovaMaster.decide(antes, tr, plan.masterLufs, -1.0) } catch (e: Throwable) { Nativo.note("remix: mastering, decidir: $e"); NovaMaster.simple(antes, plan.masterLufs, -1.0) }
                    NovaMaster.ajusta(crudo, a, NovaMaster.Para { stop }, NovaMaster.Avance { f -> set("Revisándolo entero · ${(f * 100).roundToInt()} %", 0.86f + 0.05f * f.toFloat()) })
                    val despues = NovaMaster.Mide(true)
                    NovaMaster.Toca(crudo, a, despues).use { src ->
                        encode(src, { src.progress() }, out) { f -> set("Masterizándolo · ${(f * 100).roundToInt()} %", 0.91f + 0.06f * f) }
                    }
                    masterMs = System.currentTimeMillis() - tm
                    rv = try { NovaMaster.informe(a, despues, NovaRemix.revisaPartitura(plan)) } catch (e: Throwable) { "" }
                    aj = a
                } else {
                    try { encode(NovaMaster.Fuente { b, m -> r.read(b, m) }, { r.progress() }, out) { f -> set("$what · ${(f * 100).roundToInt()} %", 0.45f + 0.5f * f) } } finally { r.close() }
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    // (8.0 · la revisión: volumen, picos y saltos de lo que ha salido)
                    rv = try { r.revision() } catch (e: Throwable) { "" }
                }
                // (8.2 · Nova QC: lo que ha medido de lo que ha salido; 8.2 beta 3: y lo creativo, con sus tres versiones o,
                // en la Cabina, su ficha)
                val ficha = if (prod == null) try { NovaQC.mira(plan, hist) } catch (e: Throwable) { null } else null
                val qj = try { NovaQC.junta(r.qc(), prod, ficha) } catch (e: Throwable) { "" }
                // 5 · a la biblioteca, con su portada
                set("Guardándolo en tu biblioteca", 0.97f)
                // (8.2 beta 2 · una canción convertida: «Let's Go Fishin' (Deep House · DJ Nova Remix)»)
                val gen = NovaRemix.PTITULO.getOrNull(plan.perso) ?: ""
                val title = if (plan.convierte && plan.order.size == 1 && gen.isNotEmpty())
                    plan.order[0].title.trim().let { x -> if (x.length > 60) x.take(59).trimEnd() + "…" else x } + " ($gen · ${Nova.djName()} Remix" + (if (again) ", otra versión)" else ")")
                    else (Nova.djName() + " Remix · " + plan.order.joinToString(" × ") { s -> s.title.trim().let { x -> if (x.length > 22) x.take(21).trimEnd() + "…" else x } }).take(if (again) 104 else 120) + (if (again) " (otra versión)" else "")
                val id = addTrack(act, out, title, plan, r.total / NovaRemix.SR.toDouble())
                tmp = null
                if (aj != null) { ultimo = Ultimo(crudo, aj, title, id, r.total); crudoTmp = null }
                ms = System.currentTimeMillis() - t0
                guardaHuella(prod?.elegida?.f?.huella ?: ficha?.huella ?: "")
                Nativo.note("remix: ${plan.order.size} canciones · ${plan.T} BPM · ${ms / 1000} s (mastering ${masterMs / 1000} s) · $info · revisión $rv · QC $qj")
                main.post {
                    rev = rv; qc = qj
                    busy = false; result = id; warn = plan.warn.toList(); step = ""; prog = 1f; lastIds = ids; lastSeed = plan.seed; lastPlan = plan
                    // (8.2 beta 3 · la segunda, para «Otra versión»: solo la de unas tres recién hechas)
                    val sg = prod?.segunda
                    segunda = if (usar == null && prod != null && sg != null) Segunda(ids, firma, sg.plan, base, op.copia(), prod) else null
                    conv = if (plan.convierte) gen else ""
                    Nativo.libraryChanged()
                    Nativo.toast("Tu remix está listo: ya está en tu biblioteca", 4200)
                    try { Nova.bubble(if (plan.convierte && gen.isNotEmpty()) "¡Listo! «${spokenTitle(plan.order[0].title)}» ya suena a $gen, con mi banda. Dale al play." else "¡Remix listo! ${plan.order.size} canciones al mismo ritmo. Dale al play y que empiece la fiesta.") } catch (ignored: Throwable) { }
                    Ver.bump()
                }
            } catch (e: InterruptedException) {
                main.post { busy = false; step = ""; prog = 0f; Nativo.toast("Remix parado") }
            } catch (e: Throwable) {
                Nativo.note("remix: ${e.javaClass.simpleName}: ${e.message}")
                main.post { busy = false; step = ""; prog = 0f; err = e.message ?: "No he podido hacer el remix" }
            } finally {
                tmp?.delete()
                crudoTmp?.delete(); crudoTmp = null
                sep?.let { try { it.close() } catch (ignored: Throwable) { } }; sep = null
            }
        }, "orbita-remix")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    // ---------------------------------------------------------------- la voz de DJ
    /** Cómo se dice «DJ» de fiesta (si no, la voz lo lee «de jota»). */
    private fun dj(): String = "Diyéi " + Nova.name()

    /** El nombre de una canción para decirlo (sin «(feat. …)», «[Remaster]» ni «- Remastered 2011»). */
    fun spokenTitle(s: String): String {
        var t = s.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "")
        t = t.replace(Regex("\\s+[-–—]\\s+.*$"), "").replace(Regex("(?i)\\s+(feat|ft)\\.?\\s.*$"), "").trim()
        if (t.isEmpty()) t = s.trim()
        return if (t.length > 40) t.take(40).substringBeforeLast(' ').ifEmpty { t.take(40) } else t
    }

    /**
     * 8.2 · El estilo de la voz de Nova para lo que dice en el remix: el que hayas elegido en Ajustes › Tu DJ; en
     * «Automático», DJ para lo que grita y Radio para los nombres de las canciones y la despedida.
     */
    fun estiloRemix(papel: String): NovaVozStudio.Estilo {
        val e = VozEstudio.elegido()
        return if (e != "auto") NovaVozStudio.estilo(e) else if (papel == "radio") NovaVozStudio.RADIO else NovaVozStudio.DJ
    }

    private fun makeVoices(act: android.app.Activity, beat: Double, plan: NovaRemix.Plan, sayNames: Boolean): NovaRemix.Voices {
        val v = NovaRemix.Voices()
        val said = ArrayList<String>()
        val estilos = LinkedHashSet<String>()
        fun clip(text: String, echo: Boolean = true, head: Double = 0.0, papel: String = "dj"): NovaRemix.Clip? {
            if (stop) return null
            val e = estiloRemix(papel)
            val w = speak(act, text, e) ?: return null
            var x = NovaRemix.trim(w.first, w.second)
            if (head > 0) x = NovaRemix.head(x, head, w.second)
            said.add(text.replace("«", "").replace("»", ""))
            estilos.add(e.nombre)
            return NovaRemix.voiceFx(x, w.second, beat, e, echo)
        }
        v.tag = clip("${dj()} Remix")
        if (v.tag == null) { voices = "sin voz"; return v }
        v.presenta = clip("${dj()} presenta")
        v.dj = clip("Diyéi", false)
        v.di = clip("Diyéi", false, 0.45)
        val shouts = when (plan.style) {
            NovaRemix.CHILL -> emptyList()
            NovaRemix.REGUETON -> listOf("¡Dale, dale!", "¡Que no pare el perreo!", "¡Prende eso!", "¡Esto es ${dj()}!")
            NovaRemix.ELECTRO -> listOf("¡Siente el bajo!", "¡Aquí viene!", "¡Más fuerte!", "¡Esto es ${dj()}!")
            else -> listOf("¡Arriba esas manos!", "¡Que suba eso!", "¡Esto es ${dj()}!", "¡No pares!", "¡Vamos, vamos!")
        }
        val nDrops = plan.phrase.count { it }.coerceIn(1, 3)
        shouts.shuffled().take(nDrops).forEach { t -> clip(t)?.let { v.drops.add(it) } }
        // NOVA Voice Studio · fase B: «NOVA» (sobre su sintonía, al empezar) y «Remixed by NOVA» (sobre su cierre, al acabar),
        // con el estilo Signature; el cierre va en lugar del «Esto ha sido…»
        if (VozEstudio.firmaOn() && !stop) {
            v.firma = VozEstudio.firmaClip(Nova.name())?.also { said.add("[firma] " + Nova.name()) }
            v.cierre = VozEstudio.firmaClip("Remixed by " + Nova.name())?.also { said.add("[cierre] Remixed by " + Nova.name()) }
        }
        if (v.cierre == null) v.end = clip(if (plan.style == NovaRemix.CHILL) "Esto ha sido ${dj()} Remix. Sigue disfrutando." else "Esto ha sido ${dj()} Remix. ¡Gracias por bailar!", papel = "radio")
        // el nombre de cada canción que entra (menos la primera: esa la presenta el «${dj()} Remix»)
        if (sayNames && plan.order.size > 1) {
            val intro = listOf("Ahora suena", "Y ahora", "Con ustedes", "Sigue la fiesta con")
            val arr = arrayOfNulls<NovaRemix.Clip>(plan.order.size)
            for (i in 1 until plan.order.size) {
                if (stop) break
                // (8.2 · por secciones: la que vuelve en otra de sus partes ya se ha presentado; su nombre, solo la primera vez)
                if (plan.order[i].vez > 0) continue
                set("Preparando la voz de ${Nova.djName()} (${i} de ${plan.order.size - 1})", 0.4f + 0.05f * i / plan.order.size)
                arr[i] = clip(intro[(i - 1) % intro.size] + ": «" + spokenTitle(plan.order[i].title) + "»", papel = "radio")
            }
            v.names = arr
        }
        voices = said.joinToString(" | ")
        vozEstilos = estilos.joinToString(", ")
        return v
    }

    /** Una frase dicha (con su voz propia o con la del sistema): las muestras (un canal) y su frecuencia. */
    private fun speak(act: android.app.Activity, text: String, e: NovaVozStudio.Estilo): Pair<FloatArray, Int>? {
        // NOVA Voice Studio: a trozos, con su pausa antes del nombre y el nombre dicho con énfasis (y el inglés mejor dicho)
        if (!e.natural()) try { VozEstudio.dirigida(text, 40000, e)?.let { return it } } catch (ignored: Throwable) { }
        val plain = NovaVozStudio.pronuncia(text.replace("«", "").replace("»", ""))
        try { VozPropia.wavFor(plain, 30000)?.let { f -> readWav(f)?.let { return it } } } catch (ignored: Throwable) { }
        val f = File(act.cacheDir, "remix-voz.wav")
        return try { if (Voz.toFile(plain, f, 15000)) readWav(f) else null } catch (e: Throwable) { null } finally { f.delete() }
    }

    /** Un WAV (16 bits o coma flotante, uno o dos canales) → un canal. */
    fun readWav(f: File, minFrames: Int = -1): Pair<FloatArray, Int>? {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        if (b.limit() < 44 || b.getInt(0) != 0x46464952) return null
        var pos = 12; var ch = 1; var rate = 22050; var bits = 16; var fmt = 1
        while (pos + 8 <= b.limit()) {
            val id = b.getInt(pos); val sz = b.getInt(pos + 4)
            if (id == 0x20746d66) { fmt = b.getShort(pos + 8).toInt(); ch = b.getShort(pos + 10).toInt(); rate = b.getInt(pos + 12); bits = b.getShort(pos + 22).toInt() }
            else if (id == 0x61746164) {
                val start = pos + 8; val len = min(sz.toLong() and 0xFFFFFFFFL, (b.limit() - start).toLong()).toInt()
                val bps = bits / 8; val n = len / (bps * max(1, ch))
                val out = FloatArray(n)
                for (i in 0 until n) {
                    var s = 0f
                    for (c in 0 until ch) { val at = start + (i * ch + c) * bps; s += if (fmt == 3 && bits == 32) b.getFloat(at) else if (bits == 16) b.getShort(at) / 32768f else 0f }
                    out[i] = s / ch
                }
                return if (n > (if (minFrames >= 0) minFrames else rate / 10)) out to rate else null
            }
            pos += 8 + sz + (sz and 1)
        }
        return null
    }

    // ---------------------------------------------------------------- a un archivo (AAC, como las canciones del móvil)
    private fun encode(r: NovaMaster.Fuente, progress: () -> Double, out: File, onProg: (Float) -> Unit) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, NovaRemix.SR, 2)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000)
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1; var started = false
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
            val info = MediaCodec.BufferInfo()
            val buf = FloatArray(2048 * 2)
            var frames = 0L; var inDone = false; var outDone = false; var lastP = -1
            var pend = 0; var pendAt = 0
            val q16 = NovaMaster.Q16()
            while (!outDone) {
                if (stop) throw InterruptedException()
                if (!inDone) {
                    val ii = enc.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = enc.getInputBuffer(ii)!!; ib.clear()
                        val cap = ib.capacity() / 4
                        var put = 0
                        val sb = ib.order(ByteOrder.nativeOrder()).asShortBuffer()
                        while (put < cap) {
                            if (pend == 0) { val k = r.read(buf, min(2048, cap - put)); if (k < 0) { inDone = true; break }; pend = k; pendAt = 0; if (k == 0) continue }
                            val k = min(pend, cap - put)
                            for (i in 0 until k * 2) sb.put(q16.q(buf[pendAt * 2 + i].toDouble()))
                            pend -= k; pendAt += k; put += k
                        }
                        val us = frames * 1_000_000L / NovaRemix.SR
                        frames += put
                        enc.queueInputBuffer(ii, 0, put * 4, us, if (inDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        val pg = progress(); val pr = (pg * 100).toInt(); if (pr != lastP) { lastP = pr; onProg(pg.toFloat()) }
                    }
                }
                val oi = enc.dequeueOutputBuffer(info, 5000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.outputFormat); mux.start(); started = true }
                else if (oi >= 0) {
                    val ob = enc.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) { ob.position(info.offset); ob.limit(info.offset + info.size); mux.writeSampleData(track, ob, info) }
                    enc.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            try { enc.stop() } catch (ignored: Throwable) { }
            try { enc.release() } catch (ignored: Throwable) { }
            try { if (started) mux.stop() } catch (ignored: Throwable) { }
            try { mux.release() } catch (ignored: Throwable) { }
        }
    }

    // ---------------------------------------------------------------- a la biblioteca
    private fun addTrack(act: android.app.Activity, f: File, title: String, plan: NovaRemix.Plan, dur: Double): String {
        val id = "t" + java.lang.Long.toString(System.currentTimeMillis(), 36) + "rx"
        val rel = Store.blobPath("audio", id, "")
        val dst = Store.file(rel); dst.parentFile?.mkdirs()
        if (!f.renameTo(dst)) { f.copyTo(dst, overwrite = true); f.delete() }
        val t = Track(id)
        t.title = title; t.artist = Nova.djName(); t.album = "Remixes de ${Nova.djName()}"; t.genre = "Remix"
        t.duration = dur; t.addedAt = System.currentTimeMillis().toDouble()
        t.size = dst.length(); t.codec = "M4A"; t.srcKey = "remix|$id"
        coverErr = ""
        try { Biblio.setCover(t, cover(plan)) } catch (e: Throwable) { coverErr = e.toString() + " @ " + e.stackTrace.take(3).joinToString(" < "); Nativo.note("remix: portada $coverErr") }
        Store.putRec("audio", id, Json.str(mapOf("\$blob" to rel, "type" to "audio/mp4", "size" to t.size, "name" to "$title.m4a", "lastModified" to System.currentTimeMillis())))
        Lib.save(t)
        synchronized(Lib) { Lib.add(t) }
        return id
    }

    /** La portada: las de las canciones en mosaico, con los colores de DJ Nova y «DJ NOVA REMIX» encima. */
    private fun cover(plan: NovaRemix.Plan): ByteArray {
        val S = 720
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val tracks = plan.order.mapNotNull { Lib.byId(it.id) }
        val hues = tracks.map { (it.coverHue ?: Momento.hashHue(it.title).toDouble()).toFloat() }.ifEmpty { listOf(290f) }
        // el fondo, con los colores de las canciones
        p.shader = LinearGradient(0f, 0f, S.toFloat(), S.toFloat(), intArrayOf(hslInt(hues[0], .85f, .45f), hslInt(hues.getOrElse(1) { hues[0] + 60 }, .85f, .35f), hslInt(hues.last() + 30, .8f, .2f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, S.toFloat(), S.toFloat(), p); p.shader = null
        // las portadas, en mosaico (hasta 4)
        val n = min(4, tracks.size); val cell = S / 2f
        for (i in 0 until n) {
            val f = Lib.coverFile(tracks[i]) ?: continue
            val b = try { BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 }) } catch (e: Throwable) { null } ?: continue
            val x = (i % 2) * cell; val y = (i / 2) * cell
            val side = min(b.width, b.height)
            val srcR = android.graphics.Rect((b.width - side) / 2, (b.height - side) / 2, (b.width + side) / 2, (b.height + side) / 2)
            p.alpha = 210
            c.drawBitmap(b, srcR, RectF(x, y, x + cell, y + cell), p)
            p.alpha = 255
            b.recycle()
        }
        // un velo oscuro abajo y un vinilo
        p.shader = LinearGradient(0f, S * 0.35f, 0f, S.toFloat(), intArrayOf(0x00000000, 0xE0050310.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, S.toFloat(), S.toFloat(), p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = 0x55FFFFFF
        for (k in 0 until 5) c.drawCircle(S * 0.78f, S * 0.24f, S * (0.09f + k * 0.025f), p)
        p.style = Paint.Style.FILL; p.color = hslInt(hues[0], .9f, .62f); c.drawCircle(S * 0.78f, S * 0.24f, S * 0.05f, p)
        // el nombre
        p.color = 0xFFFFFFFF.toInt(); p.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        p.textSize = S * 0.12f; p.letterSpacing = -0.02f
        c.drawText(Nova.djName().uppercase(), S * 0.07f, S * 0.80f, p)
        p.shader = LinearGradient(S * 0.07f, 0f, S * 0.8f, 0f, hslInt(hues[0], .95f, .65f), hslInt(hues[0] - 45, .95f, .7f), Shader.TileMode.CLAMP)
        p.textSize = S * 0.15f
        c.drawText("REMIX", S * 0.07f, S * 0.94f, p); p.shader = null
        val o = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, o); bmp.recycle()
        return o.toByteArray()
    }
    private fun hslInt(h: Float, s: Float, l: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val cc = (1 - kotlin.math.abs(2 * l - 1)) * s; val x = cc * (1 - kotlin.math.abs((hh / 60f) % 2 - 1)); val m = l - cc / 2
        val (r, g, b) = when ((hh / 60).toInt()) { 0 -> Triple(cc, x, 0f); 1 -> Triple(x, cc, 0f); 2 -> Triple(0f, cc, x); 3 -> Triple(0f, x, cc); 4 -> Triple(x, 0f, cc); else -> Triple(cc, 0f, x) }
        return android.graphics.Color.rgb(((r + m) * 255).roundToInt(), ((g + m) * 255).roundToInt(), ((b + m) * 255).roundToInt())
    }

    fun play() { val id = result; if (id.isNotEmpty() && Lib.byId(id) != null) { Ventanas.gone("remix"); Player.playQueue(listOf(id)) } }

    // ---------------------------------------------------------------- 8.0 fase 7 · guardarlo en WAV o FLAC
    /** Si el remix de ahora se puede guardar en WAV o FLAC (su crudo sigue en el móvil hasta el siguiente remix). */
    fun puedeExportar(): Boolean = ultimo?.let { it.id == result && it.crudo.exists() } == true
    /** Borra el crudo del remix anterior (y los que se quedaran de otras veces). */
    private fun olvidaCrudo(act: android.app.Activity) {
        expStop = true
        ultimo = null; expState = ""; expDonde = ""; expFmt = ""; expProg = 0f; expFile = null
        try { act.cacheDir.listFiles()?.forEach { if (it.name.startsWith("remix-crudo")) it.delete() } } catch (ignored: Throwable) { }
    }
    /** Lo vuelve a masterizar desde su crudo (igual que el de la biblioteca, sin pérdida) a WAV o FLAC, en Descargas › Orbita. */
    fun exporta(fmt: String) {
        if (expState == "haciendo" || busy) return
        val u = ultimo
        if (u == null || !u.crudo.exists()) { ultimo = null; Nativo.toast("Para guardarlo así, haz el remix otra vez", 3800); return }
        val act = Nativo.act ?: return
        val f = if (fmt == "flac") "flac" else "wav"
        expState = "haciendo"; expFmt = f; expProg = 0f; expDonde = ""; expStop = false; expFile = null
        Toque.tick()
        Thread({
            var tmpF: File? = null
            try {
                val dir = File(act.cacheDir, "compartir"); dir.mkdirs()
                dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                val name = u.title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().take(90).ifEmpty { "Remix" } + "." + f
                val file = File(dir, name); tmpF = file
                NovaMaster.Toca(u.crudo, u.aj, null).use { src ->
                    val o: NovaMaster.Salida = if (f == "flac") NovaMaster.Flac(file, u.title, Nova.djName()) else NovaMaster.Wav(file)
                    o.use { NovaMaster.vuelca(src, it, NovaMaster.Para { expStop }, NovaMaster.Avance { x -> main.post { if (expState == "haciendo") expProg = x.toFloat() } }, u.frames.toDouble()) }
                }
                if (expStop) throw InterruptedException()
                val where = guardaEnDescargas(act, file, name, if (f == "flac") "audio/flac" else "audio/wav")
                expFile = file; tmpF = null
                Nativo.note("remix: guardado en ${f.uppercase()} (${file.length() / 1024} KB) · $where")
                main.post { expState = "listo"; expDonde = where; expProg = 1f; Nativo.toast("Guardado en $where", 5200) }
            } catch (e: InterruptedException) {
                main.post { if (expState == "haciendo") { expState = ""; expProg = 0f } }
            } catch (e: Throwable) {
                Nativo.note("remix: guardar en $f: $e")
                main.post { expState = "error"; expProg = 0f }
            } finally { tmpF?.delete() }
        }, "orbita-exporta").start()
    }
    private fun guardaEnDescargas(a: android.app.Activity, f: File, name: String, mime: String): String {
        return if (android.os.Build.VERSION.SDK_INT >= 29) {
            val v = android.content.ContentValues()
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Orbita")
            val uri = a.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw IllegalStateException("insert")
            a.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o, 1 shl 16) } } ?: throw IllegalStateException("open")
            // (en tu biblioteca no sale repetido: al leer la música del móvil, Órbita se salta Descargas › Orbita)
            "Descargas › Orbita › $name"
        } else {
            val dir = a.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC) ?: a.filesDir
            dir.mkdirs(); val d = File(dir, name); f.copyTo(d, overwrite = true); d.absolutePath
        }
    }
    /** Compartir el WAV o el FLAC que se acaba de guardar. */
    fun compartirExport() {
        val a = Nativo.act ?: return
        val f = expFile?.takeIf { it.exists() } ?: run { Nativo.toast("Vuelve a guardarlo para compartirlo"); return }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".fileprovider", f)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(if (f.extension == "flac") "audio/flac" else "audio/wav").putExtra(android.content.Intent.EXTRA_STREAM, uri)
            send.clipData = android.content.ClipData.newRawUri(f.name, uri); send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val ch = android.content.Intent.createChooser(send, "Compartir «${f.nameWithoutExtension}»"); ch.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(ch)
        } catch (e: Throwable) { Nativo.toast("No he podido compartirlo", 3800) }
    }

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "remixOpen" -> open(o.optString("id").ifEmpty { null })
            "remixPick" -> {
                val a = o.optJSONArray("ids")
                // (8.0 fase 3) titles: primero las de esos títulos y luego otras, hasta n
                val tt = o.optJSONArray("titles")?.let { j -> (0 until j.length()).map { j.getString(it) } } ?: emptyList()
                val first = tt.mapNotNull { ti -> Lib.tracks.firstOrNull { usable(it) && it.title == ti }?.id }
                val ids = if (a != null && a.length() > 0) (0 until a.length()).map { a.getString(it) }.filter { Lib.byId(it) != null }
                    else (first + Lib.tracks.filter { usable(it) && it.id !in first }.map { it.id }).take(o.optInt("n", MIN))
                picked.clear(); picked.addAll(ids.take(MAX))
            }
            "remixStart" -> start()
            "remixOther" -> other()
            "remixOpts" -> {
                if (!busy) loadOpts()
                o.optString("dur").takeIf { it.isNotEmpty() }?.let { d -> pickDur(d); if (DURS_CAB.any { it.first == d }) pickDurCab(d) }
                o.optString("durCab").takeIf { it.isNotEmpty() }?.let { pickDurCab(it) }
                if (o.has("minPrueba")) minPrueba = o.optDouble("minPrueba", 0.0)
                o.optString("style").takeIf { d -> STYLES.any { it.first == d } }?.let { pickStyle(it) }
                if (o.has("names")) pickNames(o.optBoolean("names"))
                if (o.has("perso")) pickPerso(o.optString("perso"))
                if (o.has("banda")) pickBanda(o.optBoolean("banda", true))
                if (o.has("pide")) ponPide(o.optString("pide"))
            }
            "remixPlay" -> play()
            "remixClose" -> Ventanas.gone("remix")
            "remixAgain" -> again()
            "remixCancel" -> cancel()
            "remixOlvida" -> synchronized(heard) { heard.clear() }   // (pruebas) olvidar lo escuchado en memoria: queda lo guardado
            "remixExport" -> exporta(o.optString("fmt", "wav"))
            "remixExportStop" -> expStop = true
            "remixExportShare" -> compartirExport()
            else -> return false
        }
        return true
    }
    fun natInfo(): org.json.JSONObject = org.json.JSONObject().put("busy", busy).put("step", step).put("prog", prog.toDouble()).put("result", result)
        .put("picked", org.json.JSONArray(picked.toList())).put("err", err).put("warn", warn.size).put("info", info).put("ms", ms).put("voices", voices)
        .put("rev", rev).put("revText", revText()).put("partitura", partitura)
        .put("dur", Lib.byId(result)?.duration ?: 0.0).put("title", Lib.byId(result)?.title ?: "").put("open", "remix" in Ventanas.stack)
        .put("cover", Lib.byId(result)?.let { t -> Lib.coverFile(t)?.length() } ?: -1L).put("coverErr", coverErr).put("coverUi", coverUi())
        .put("qc", qc).put("qcText", qcText()).put("qcCrea", qcCreaText()).put("haySegunda", haySegunda()).put("segunda", segunda?.plan?.seed ?: -1L).put("vozEstilos", vozEstilos)
        .put("opts", org.json.JSONObject().put("dur", dur).put("durCab", durCab).put("min", minutos()).put("style", style).put("names", names).put("max", MAX).put("perso", perso).put("pide", pide).put("entiende", pideTexto())
            .put("banda", banda).put("minNeed", minNeed()).put("persoNote", persoNote())).put("seed", lastSeed).put("conv", conv)
        .put("accion", if (convierte(picked.size)) "Convertir a ${persoTitulo()}" else "Crear remix").put("heard", synchronized(heard) { heard.size })
        .put("anaHits", anaHits).put("anaSaved", anaCount())
        .put("exp", org.json.JSONObject().put("puede", puedeExportar()).put("state", expState).put("fmt", expFmt).put("prog", expProg.toDouble()).put("donde", expDonde)
            .put("size", expFile?.length() ?: -1L).put("head", expFile?.let { f -> try { f.inputStream().use { i -> val b = ByteArray(4); i.read(b); String(b, Charsets.US_ASCII) } } catch (e: Throwable) { "" } } ?: "")
            .put("masterMs", masterMs).put("enBiblio", synchronized(Lib) { Lib.tracks.count { it.dev && it.folder == "Orbita" } }).put("scans", Biblio.scans))
    /**
     * 8.2 · Nova QC en una frase: lo que dura, si su voz ha pisado a quien canta, si algún efecto cae sobre una voz, si
     * cantan dos a la vez y lo que ha estirado como mucho una canción (vacío si no hay).
     */
    fun qcText(): String {
        val o = try { org.json.JSONObject(qc) } catch (e: Throwable) { return "" }
        fun n1(v: Double) = String.format(java.util.Locale("es", "ES"), "%.1f", v)
        val dura = o.optDouble("dura", 0.0); val mm = (dura * 60).roundToInt()
        val sb = StringBuilder("${Nova.djName()} QC: dura ${mm / 60}:${Momento.pad(mm % 60)}")
        if (o.optDouble("pide", 0.0) > 0) sb.append(" (pediste ${o.optDouble("pide").roundToInt()} min)")
        sb.append(". ")
        if (o.optInt("sabe") == 0) sb.append(if (o.optInt("de") <= 1) "No he podido saber dónde canta, así que mi voz va donde siempre. " else "No he podido saber dónde canta cada canción, así que mi voz va donde siempre. ")
        else {
            val pisa = o.optDouble("sobreVoz", 0.0); val q = o.optInt("quitadas")
            sb.append(if (pisa < 0.5) "Mi voz no pisa a nadie que cante" else "Mi voz pisa ${n1(pisa)} s a quien canta")
            sb.append(if (q > 0) " ($q ${if (q == 1) "frase me la he callado" else "frases me las he callado"}: no había hueco). " else ". ")
            val fx = o.optInt("efectosSobreVoz"); val dos = o.optDouble("dosVoces", 0.0)
            sb.append(if (fx == 0) "Ningún redoble ni bucle sobre una voz. " else "$fx ${if (fx == 1) "efecto cae" else "efectos caen"} sobre una voz. ")
            sb.append(if (dos < 1) "Nunca cantan dos a la vez. " else "Cantan dos a la vez ${n1(dos)} s. ")
        }
        sb.append("Estiro como mucho un ${n1(o.optDouble("estira", 0.0))} %.")
        if (o.optDouble("silencios", 0.0) > 0) sb.append(" Ojo: ${n1(o.optDouble("silencios"))} s de silencio.")
        return sb.toString()
    }
    /**
     * 8.2 beta 3 · Nova QC, lo creativo (como lo oiría un productor): cuántas versiones hizo y con cuál se queda (y por qué),
     * lo más flojo, lo que ha corregido ella sola y cómo sonó al probarla en corto. Vacío si no hay.
     */
    fun qcCreaText(): String {
        val o = try { org.json.JSONObject(qc) } catch (e: Throwable) { return "" }
        val c = o.optJSONObject("creativa") ?: return ""
        val pts = c.optDouble("puntos", 0.0).roundToInt().coerceIn(0, 100)
        val nv = o.optInt("versiones", 1)
        val sb = StringBuilder()
        if (nv <= 1) sb.append("Lo creativo, como lo oiría un productor: $pts de 100. Es tu versión: no he cambiado nada.")
        else if (o.optBoolean("otra")) sb.append("Es la segunda de las $nv versiones que probé: $pts de 100.")
        else {
            sb.append("He hecho $nv versiones y me quedo con la ${o.optInt("elegida", 1)}.ª: $pts de 100")
            val por = o.optString("por")
            sb.append(if (por.isNotBlank()) ", porque $por." else ".")
        }
        // (lo más flojo, si algo lo es)
        val flojo = listOf("progresion" to "algún drop podría llegar con más fuerza", "variedad" to "se repite un poco",
            "momentos" to "hay un rato largo sin un momento fuerte", "identidad" to "se parece bastante a uno de tus últimos remixes")
            .filter { c.optDouble(it.first, 1.0) < 0.7 }.minByOrNull { c.optDouble(it.first, 1.0) }
        if (flojo != null) sb.append(if (nv <= 1) " Una idea: ${flojo.second}." else " Lo más flojo: ${flojo.second}.")
        // (lo que ha corregido ella sola: hasta 3)
        val co = o.optJSONArray("correcciones")
        if (co != null && co.length() > 0) {
            sb.append(if (co.length() == 1) "\nLo que he corregido yo sola:" else "\nLo que he corregido yo sola (${co.length()} cosas):")
            for (k in 0 until min(3, co.length())) sb.append("\n• ").append(co.optString(k))
            if (co.length() > 3) sb.append("\n• y ${co.length() - 3} más")
        }
        // (lo que ha probado en corto)
        val pr = o.optJSONArray("pruebas")
        if (pr != null && pr.length() > 0) {
            fun mm(s: Double): String { val x = s.roundToInt(); return "${x / 60}:${Momento.pad(x % 60)}" }
            fun que(j: org.json.JSONObject): String = when (j.optString("que")) {
                "entrada" -> "la entrada"; "vuelta" -> "la vuelta de ${mm(j.optDouble("s"))}"; "drop" -> "el drop de ${mm(j.optDouble("s"))}"; else -> "el paso de ${mm(j.optDouble("s"))}"
            }
            val js = (0 until pr.length()).mapNotNull { pr.optJSONObject(it) }
            val lista = js.map { que(it) }
            val dicho = if (lista.size == 1) lista[0] else lista.dropLast(1).joinToString(", ") + " y " + lista.last()
            val flojas = js.filter { it.optDouble("nota", 1.0) < 0.5 }.map { que(it) }
            sb.append("\nLa he probado en corto ($dicho): ")
            sb.append(if (flojas.isEmpty()) "suena como quería." else (if (flojas.size == 1) flojas[0] else flojas.joinToString(" y ")) + " aún podría pegar más.")
        }
        return sb.toString()
    }
    /** (8.0) La revisión de Nova en una frase (vacío si no hay). */
    fun revText(): String {
        val o = try { org.json.JSONObject(rev) } catch (e: Throwable) { return "" }
        fun n1(v: Double) = String.format(java.util.Locale("es", "ES"), "%.1f", v)
        if (o.has("obj")) return masterText(o)
        val sb = StringBuilder("Revisado por ${Nova.djName()}: volumen ${n1(o.optDouble("lufs", 0.0))} LUFS, picos ${n1(o.optDouble("pico", 0.0))} dB. ")
        when (o.optString("nota")) {
            "saltos" -> {
                val j = o.optJSONArray("saltos")?.optJSONObject(0)
                if (j != null) { val d = j.optDouble("db"); sb.append("Ojo: la ${j.optInt("a") + 1}.ª suena ${n1(kotlin.math.abs(d))} dB más ${if (d > 0) "fuerte" else "flojo"} que la anterior. ") }
                sb.append("De momento solo lo aviso; más adelante lo corregiré yo sola.")
            }
            "fuerte" -> {
                val a = o.optJSONArray("aplastadas")
                val which = if (a != null && a.length() > 0) " (sobre todo la " + (0 until a.length()).joinToString(", ") { "${a.optInt(it) + 1}.ª" } + ")" else ""
                sb.append("Suena muy apretado$which: el limitador ha tenido que aplastar bastante. De momento solo lo aviso; más adelante lo corregiré yo sola.")
            }
            "flojo" -> sb.append("Suena algo flojo.")
            else -> sb.append("Todo bien: sin picos que saturen ni saltos de volumen entre canciones.")
        }
        return sb.toString()
    }
    /** (8.0 fase 7) La revisión completa y el mastering, en dos o tres frases. */
    private fun masterText(o: org.json.JSONObject): String {
        fun n1(v: Double) = String.format(java.util.Locale("es", "ES"), "%.1f", v)
        fun ord(i: Int) = "${i + 1}.ª"
        val dj = Nova.djName()
        val obj = o.optDouble("obj", -14.0)
        val sb = StringBuilder("Revisado y masterizado por $dj: ${n1(o.optDouble("lufs"))} LUFS, picos de ${n1(o.optDouble("tp"))} dB")
        sb.append(if (obj > -11) " (fuerte, de club). " else " (como piden las plataformas). ")
        val hecho = ArrayList<String>()
        val cs = o.optJSONArray("correcciones")
        var mono = false
        if (cs != null) for (k in 0 until cs.length()) {
            val c = cs.optJSONObject(k) ?: continue
            val db = c.optDouble("db", 0.0); val i = c.optInt("i", -1)
            when (c.optString("t")) {
                "igualar" -> { val d = c.optDouble("antes", 0.0); hecho.add("he igualado la ${ord(i)}, que sonaba ${n1(kotlin.math.abs(d))} dB más ${if (d > 0) "fuerte" else "floja"}") }
                "paso" -> hecho.add("he bajado el paso a la ${ord(i)}, que se amontonaba (${n1(db)} dB)")
                "graves" -> hecho.add(if (i < 0) "le he quitado graves de sobra (${n1(db)} dB)" else "he quitado los graves de sobra en el paso a la ${ord(i)}, donde se juntaban dos bajos")
                "ancho" -> hecho.add("he cerrado un poco el estéreo, que se anulaba al oírlo en mono")
                "continua" -> hecho.add("he quitado la continua")
                "menos" -> hecho.add("lo he dejado ${n1(db)} dB más bajo para que no distorsione")
                "mono" -> mono = true
            }
        }
        if (mono) hecho.add("he juntado en el centro unos graves que iban en contra")
        if (hecho.isEmpty()) sb.append("Lo he escuchado entero y estaba bien: sin saltos de volumen, sin graves de sobra y sin nada que se anule en mono. Solo le he puesto el volumen y el techo.")
        else sb.append("Lo he escuchado entero y ").append(hecho.joinToString("; ")).append('.')
        val sl = o.optJSONArray("saltos")?.optJSONObject(0)
        if (sl != null) sb.append(" Ojo: la ${ord(sl.optInt("a"))} sigue sonando ${n1(kotlin.math.abs(sl.optDouble("db")))} dB más ${if (sl.optDouble("db") > 0) "fuerte" else "floja"} que la anterior.")
        val pt = o.optJSONObject("partitura")
        if (pt != null && (pt.optInt("semitonos") > 0 || pt.optInt("fuera") > 0)) {
            val l = ArrayList<String>()
            if (pt.optInt("semitonos") > 0) l.add("${pt.optInt("semitonos")} ${if (pt.optInt("semitonos") == 1) "canción sube o baja" else "canciones suben o bajan"} medio tono para casar")
            if (pt.optInt("fuera") > 0) l.add("${pt.optInt("fuera")} con un ritmo muy distinto ${if (pt.optInt("fuera") == 1) "entra" else "entran"} con un corte limpio")
            sb.append(" En la partitura: ").append(l.joinToString(", y ")).append('.')
        }
        return sb.toString()
    }
    /** (pruebas) cómo ve la pantalla la portada del remix: si la tiene, si la ha pedido y si la tiene ya cargada. */
    private fun coverUi(): org.json.JSONObject {
        val t = Lib.byId(result) ?: return org.json.JSONObject()
        fun w(f: File?): Int { if (f == null) return -1; val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.absolutePath, o); return o.outWidth }
        return org.json.JSONObject().put("ui", Player.uiTrack(t).cover).put("bar", Bar.track?.let { it.id == t.id && it.cover }).put("cached", UiState.covers.containsKey(t.id)).put("cachedL", UiState.covers.containsKey(t.id + "|L"))
            .put("asked", UiState.asked.contains(t.id)).put("askedL", UiState.asked.contains(t.id + "|L")).put("w", w(Lib.coverFile(t))).put("wL", w(Lib.bigCoverFile(t)))
            .put("thumb", t.thumb?.toString() ?: "").put("big", t.cover?.toString() ?: "")
    }
}

// ---------------------------------------------------------------- la ventana
internal const val I_REMIX = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M16 4.5l3.5-2"

@Composable
internal fun RemixWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
    Modal(sk, "Crear un remix", { if (!Remix.busy) Ventanas.gone("remix") }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(p.grad), contentAlignment = Alignment.Center) { Ico(I_REMIX, 22f, p.onAccent, sw = 2.2f) }
            Column(Modifier.weight(1f)) {
                T("CREAR UN REMIX", 11.2f * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
                T("${Nova.djName()} Remix", 20f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, maxLines = 1)
            }
            BetaTag("Nuevo", sk)
        }
        when {
            Remix.busy -> RemixBusy(sk)
            Remix.result.isNotEmpty() -> RemixDone(sk)
            else -> RemixPick(sk)
        }
    }
}

@Composable
private fun RemixBusy(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().spot("remix-busy"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Note(if (Remix.conv.isNotEmpty()) "${Nova.djName()} está escuchando tu canción y tocando encima con su banda de ${Remix.conv}, siguiendo sus acordes. Tarda un poco: puedes cerrar esto y seguir con la música."
            else "${Nova.djName()} está escuchando tus canciones, buscando lo mejor de cada una y mezclándolas. Tarda un poco: puedes cerrar esto y seguir con la música.", sk)
        // 7.0 · mientras trabaja, se mueve: unas barras como de ecualizador y la barra de lo que lleva, que avanza suave
        // y con un brillo que la recorre (según «Tu forma de usarla»)
        Trabajando(p.accent, p.accent2, Modifier.fillMaxWidth().height(44.dp).spot("remix-trabajando"))
        T(Remix.step, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 2, num = true)
        val lv = remember { Mov.nivel() }
        val pr by androidx.compose.animation.core.animateFloatAsState(Remix.prog.coerceIn(0.02f, 1f), tween(if (lv == 0) 0 else 600, easing = CURVA), label = "pr")
        val sh = if (lv == 0) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "brillo")
            .animateFloat(-0.3f, 1.3f, androidx.compose.animation.core.infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "sh")
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(ink(.08f))) {
            Box(Modifier.fillMaxWidth(pr).height(10.dp).clip(CircleShape).background(p.grad).drawWithContent {
                drawContent()
                if (sh != null) { val x = sh.value * size.width; drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), x - 40.dp.toPx(), x + 40.dp.toPx())) }
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Parar") { Remix.cancel() }
            SmallBtn(sk, "Seguir con la música", primary = true) { Ventanas.gone("remix") }
        }
    }
}

@Composable
private fun RemixDone(sk: Skin) {
    val p = sk.pal
    val t = Lib.byId(Remix.result) ?: return
    Column(Modifier.fillMaxWidth().spot("remix-listo"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(Player.uiTrack(t), sk, 64f, 12f)
            Column(Modifier.weight(1f)) {
                T(if (Remix.conv.isNotEmpty()) "¡Ya suena a ${Remix.conv}!" else "¡Tu remix está listo!", 16.8f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                T(t.title, Tipo.TEXTO * sk.tk, p.muted, maxLines = 3, lh = 1.3f)
                T("${(t.duration / 60).toInt()}:${Momento.pad((t.duration % 60).toInt())} · en tu biblioteca", Tipo.DATO * sk.tk, p.faint, family = Mono, maxLines = 1)
            }
        }
        for (w in Remix.warn) Note("• $w", sk)
        // (8.0) la revisión de Nova
        val rt = Remix.revText()
        if (rt.isNotEmpty()) Box(Modifier.spot("remix-revision")) { Note(rt, sk) }
        // (8.2) Nova QC
        val qt = Remix.qcText()
        if (qt.isNotEmpty()) Box(Modifier.spot("remix-qc")) { Note(qt, sk) }
        // (8.2 beta 3) lo creativo: sus tres versiones, lo que ha corregido sola y lo que ha probado en corto
        val qcr = Remix.qcCreaText()
        if (qcr.isNotEmpty()) Box(Modifier.spot("remix-qc-crea")) { Note(qcr, sk) }
        // (8.0 fase 7) guardarlo en WAV o FLAC, sin pérdida
        if (Remix.puedeExportar()) RemixExport(sk)
        // (8.2 beta 2 · una canción convertida: otra versión es otra banda; el Estudio es para remixes de varias)
        val uno = (Remix.lastPlan?.order?.size ?: 0) < Remix.MIN
        // (8.2 beta 3 · «Otra versión»: primero la segunda de las tres que probó; después, tres nuevas)
        val seg = Remix.haySegunda()
        Note(if (uno) (if (seg) "¿No te convence? «Otra versión» te da la segunda de las tres que he probado, con otra batería, otro bajo y otros acordes de mi banda (sin volver a escucharla)."
                else "¿No te convence? «Otra versión» la vuelve a convertir con otra batería, otro bajo y otros acordes de mi banda (sin volver a escucharla).")
            else (if (seg) "¿No te convence? «Otra versión» te da la segunda de las tres que he probado, en otro orden y con otros pasos (sin volver a escucharlas)."
                else "¿No te convence? «Otra versión» lo rehace con las mismas canciones, en otro orden y con otros pasos (sin volver a escucharlas).") +
                " En «Retocar en el Estudio» cambias tú lo que quieras, también los efectos.", sk)
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
            SmallBtn(sk, "Hacer otro") { Remix.again() }
            Box(Modifier.spot("remix-otra")) { SmallBtn(sk, "Otra versión") { Remix.other() } }
            if (!uno) Box(Modifier.spot("remix-retocar")) { SmallBtn(sk, "Retocar en el Estudio") { Remix.lastPlan?.let { Cabina.fromPlan(it) } } }
            SmallBtn(sk, "Compartir") { MenuCancion.share(t) }
            SmallBtn(sk, "Escuchar ahora", primary = true) { Remix.play() }
        }
    }
}

/** 8.0 fase 7 · Guardar el remix en WAV o FLAC (sin pérdida, ya masterizado) en Descargas › Orbita, y compartirlo. */
@Composable
private fun RemixExport(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-exportar"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl("Guárdalo sin pérdida", sk)
        when (Remix.expState) {
            "haciendo" -> {
                Note("Guardándolo en ${Remix.expFmt.uppercase()}… ${(Remix.expProg * 100).roundToInt()} %", sk)
                Box(Modifier.spot("remix-exp-parar")) { SmallBtn(sk, "Parar") { Remix.onUi("remixExportStop", org.json.JSONObject()) } }
            }
            else -> {
                Note(when (Remix.expState) {
                    "listo" -> "Guardado en ${Remix.expDonde}."
                    "error" -> "No he podido guardarlo. Prueba otra vez o mira si te queda sitio en el móvil."
                    else -> "El de tu biblioteca va en AAC, como tus canciones. Aquí lo guardas tal cual sale del mastering, en WAV (el de siempre, ocupa más) o en FLAC (igual de bueno y ocupa la mitad), en Descargas › Orbita."
                }, sk)
                HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
                    Box(Modifier.spot("remix-wav")) { SmallBtn(sk, "Guardar en WAV") { Remix.exporta("wav") } }
                    Box(Modifier.spot("remix-flac")) { SmallBtn(sk, "Guardar en FLAC") { Remix.exporta("flac") } }
                    if (Remix.expState == "listo") Box(Modifier.spot("remix-exp-compartir")) { SmallBtn(sk, "Compartir el ${Remix.expFmt.uppercase()}") { Remix.compartirExport() } }
                }
            }
        }
    }
}

/** Cómo lo quieres: lo que dura, el estilo y si Nova dice el nombre de cada canción. */
@Composable
private fun RemixOpts(sk: Skin, n: Int) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-opciones"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Lbl("Duración", sk, Modifier.weight(1f))
            T(if (n > 0) "con $n ${if (n == 1) "canción" else "canciones"}" else "", Tipo.DATO * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
        }
        Seg(Remix.DURS, Remix.dur, sk, stretch = true) { Remix.pickDur(it) }
        // (8.2 beta 2 · una sola canción con un género: la convierte entera; dura lo que ella)
        if (Remix.convierte(n)) Note("Con una canción, ${Nova.djName()} la convierte entera a ${Remix.persoTitulo()}: dura lo que dura ella.", sk, color = p.accent)
        Lbl("Estilo", sk)
        Seg(Remix.STYLES, Remix.style, sk, padH = 12.dp) { Remix.pickStyle(it); Remix.pickPerso("") }
        // 8.0 fase 5 · o su personalidad (si eliges una, pincha a su manera). 8.2 beta 2: «Género», con su banda
        Lbl("Género", sk)
        Chips { for ((id, nm) in Remix.PERSOS) Chip(nm, Remix.perso == id, sk, Modifier.spot("remix-perso-" + id.ifEmpty { "ninguna" }), padV = 7.dp, padH = 12.dp) { Remix.pickPerso(id) } }
        Note(if (Remix.perso.isNotEmpty()) Remix.persoNote() else when (Remix.style) {
            "chill" -> "Pasos largos y suaves, sin golpes ni gritos: para relajarse."
            "regueton" -> "Cortes a golpe con frenazo de disco, pasos cortos y más voz de ${Nova.djName()}."
            "electro" -> "Fundidos largos cambiando los graves y subidones antes de lo más fuerte."
            else -> "De todo un poco: fundidos, bucles que suben, filtros y algún corte. La energía sube hasta casi el final."
        } + " Elige un género y su banda toca encima; con una sola canción, la convierte a ese género.", sk)
        if (Remix.perso.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Con su banda", sk, Modifier.weight(1f))
            Box(Modifier.spot("remix-banda")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Remix.banda) "si" else "no", sk, padH = 12.dp) { Remix.pickBanda(it == "si") } }
        }
        // 8.0 fase 5 · o pídeselo con tus palabras
        Lbl("Pídeselo con tus palabras", sk)
        Field(Remix.pide, { Remix.ponPide(it) }, sk, Modifier.fillMaxWidth().spot("remix-pide"), placeholder = "Ej.: conviértela en deep house y mantén la voz", mono = false)
        val ent = Remix.pideTexto()
        if (Remix.pide.isNotBlank()) Note(if (ent.isNotEmpty()) "Entiendo: $ent." else "No lo entiendo del todo. Prueba con un género (techno, deep house, festival…), «conviértela en…», «melódico», «con la voz» o «sin voz», «largo» o «corto».", sk, color = if (ent.isNotEmpty()) sk.pal.accent else null)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Dice el nombre de cada canción", sk, Modifier.weight(1f))
            Seg(listOf("si" to "Sí", "no" to "No"), if (Remix.names) "si" else "no", sk, padH = 12.dp) { Remix.pickNames(it == "si") }
        }
        VocesRow(sk)
        PistasRow(sk)
    }
}

@Composable
private fun RemixPick(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    val need = Remix.minNeed()
    Note((if (need == 1) "Elige una canción para convertirla a ${Remix.persoTitulo()}, o de ${Remix.MIN} a ${Remix.MAX} para un remix. " else "Elige de ${Remix.MIN} a ${Remix.MAX} canciones. ") +
        "${Nova.djName()} coge lo mejor de cada una, las ordena para que sus tonos casen, las pone al mismo ritmo sin cambiarles el tono y las mezcla como un DJ, con su voz. Se guarda en tu biblioteca como una canción más. En «Abrir el Estudio» lo haces tú, con su ayuda y sus efectos.", sk)
    if (Remix.err.isNotEmpty()) T(Remix.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    RemixOpts(sk, n)
    CabProjects(sk)
    // las elegidas, en orden (tocar una la quita)
    if (n > 0) HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
        for ((i, id) in Remix.picked.withIndex()) {
            val t = Lib.byId(id) ?: continue
            val shape = CircleShape
            Row(Modifier.clip(shape).background(p.wash).border(sk.b, p.accent.copy(alpha = .5f), shape).press { Remix.toggle(id) }
                .semantics { contentDescription = "Quitar ${t.title}" }.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                T("${i + 1}", Tipo.DETALLE * sk.tk, p.accent, family = Mono, weight = FontWeight.Bold)
                T(t.title, Tipo.DATO * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.width(110.dp))
                T("×", Tipo.TEXTO * sk.tk, p.muted, weight = FontWeight.Bold)
            }
        }
    }
    Field(Remix.query, { Remix.query = it }, sk, Modifier.fillMaxWidth(), placeholder = "Buscar en tu biblioteca", mono = false)
    val q = Biblio.norm(Remix.query)
    val all = Biblio.visible().filter { Remix.usable(it) && (q.isEmpty() || Biblio.norm(it.title + " " + it.artist).contains(q)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (all.isEmpty()) Note(if (q.isEmpty()) "Aún no tienes canciones en tu biblioteca para hacer un remix." else "No encuentro ninguna con «${Remix.query}».", sk)
        for (t in all.take(60)) {
            val on = t.id in Remix.picked
            val shape = sk.r(12f)
            Row(Modifier.cascadeNext().fillMaxWidth().clip(shape).background(if (on) p.wash else hole(.22f)).border(sk.b, if (on) p.accent.copy(alpha = .6f) else p.line, shape)
                .press(0.98f) { Remix.toggle(t.id) }.spot("remix-c-${t.id}").semantics { contentDescription = (if (on) "Quitar " else "Elegir ") + t.title }
                .padding(horizontal = 8.dp + sk.b, vertical = 6.dp + sk.b), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Cover(Player.uiTrack(t), sk, 38f, 8f)
                Column(Modifier.weight(1f)) {
                    T(t.title, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                    T(t.artist, Tipo.DATO * sk.tk, p.muted, maxLines = 1)
                }
                Box(Modifier.size(22.dp).clip(CircleShape).then(if (on) Modifier.background(p.grad) else Modifier.border(sk.b * 1.5f, p.line2, CircleShape)), contentAlignment = Alignment.Center) {
                    if (on) T("${Remix.picked.indexOf(t.id) + 1}", Tipo.DETALLE * sk.tk, p.onAccent, family = Mono, weight = FontWeight.Bold)
                }
            }
        }
        if (all.size > 60) Note("Y ${all.size - 60} más: busca por el nombre para encontrarlas.", sk)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        T(if (n < need) "Faltan ${need - n}" else if (n == 1) "1 elegida" else "$n elegidas", Tipo.DATO * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
        SmallBtn(sk, "Cerrar") { Ventanas.gone("remix") }
    }
    // 7.0 beta 2 · o hacerlo tú, en la Cabina de DJ (8.2 beta 2: con una sola canción y un género, «Convertir a…»)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        val cv = Remix.convierte(n)
        if (!cv) Box(Modifier.spot("remix-cabina")) { SmallBtn(sk, "Abrir el Estudio", enabled = n >= Remix.MIN) { Cabina.open(Remix.picked.toList()) } }
        Box(Modifier.spot("remix-crear")) { SmallBtn(sk, if (cv) "Convertir a ${Remix.persoTitulo()}" else "Crear remix", primary = true, enabled = n >= need) { Remix.start() } }
    }
}
