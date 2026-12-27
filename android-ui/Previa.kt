package __PACKAGE__

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/**
 * 8.4 beta 4 · La mezcla de DJ suena mientras se hace: se escucha lo que ya está mezclado (el «crudo» que se va
 * escribiendo, antes de masterizarlo) en cuanto va lo bastante por delante para no alcanzarlo. Si aun así lo alcanza (un
 * paso que tarda en separar voces o pistas), espera unos segundos y sigue. Al acabar, la buena —ya masterizada— se guarda
 * en tu biblioteca, y «Escuchar» sigue con ella desde donde ibas.
 */
internal object Previa {
    private const val SR = NovaRemix.SR
    /** «» nada · «haciendo» aún no puede empezar · «lista» puede empezar · «sonando» · «esperando» (la ha alcanzado) · «pausa» · «acabada». */
    @Volatile var estado = ""; private set
    var ver by mutableIntStateOf(0); private set
    @Volatile private var file: File? = null
    @Volatile private var total = 0L          // tramas que tendrá la mezcla entera
    @Volatile private var hechas = 0L         // tramas ya mezcladas (las que se han escrito)
    @Volatile private var terminada = false   // ya está mezclada entera
    @Volatile private var pos = 0L            // por dónde va lo que suena (tramas)
    @Volatile private var auto = false
    /** 9.0 · Empieza aunque suene otra cosa, que se va poco a poco (la has pedido en la hoja de Mezcla de DJ). */
    @Volatile private var encima = false
    /** 9.0 · Has puesto otra canción mientras sonaba (o estaba en pausa): la barra ya no es suya, hasta que vuelva a sonar. */
    private var apartada = false
    private var t0 = 0L
    @Volatile private var at: AudioTrack? = null
    private var gen = 0
    private var foco: Any? = null
    private val main = Handler(Looper.getMainLooper())
    // (para las pruebas: cuándo pudo empezar, en segundos desde que empezó a mezclar, y cuántas veces tuvo que esperar)
    @Volatile var listaEn = -1.0; private set
    @Volatile var esperas = 0; private set
    @Volatile private var gObj = 0.8f          // la ganancia a la que va lo que suena (se acerca poco a poco)
    @Volatile private var medido = 0L

    private fun cambia(e: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) { estado = e; main.post { ver++; MezclaDj.previa() }; return }
        if (estado != e) { estado = e; ver++; MezclaDj.previa() }
    }

    /** Empieza a escribirse la mezcla en f (total tramas). auto: que suene sola en cuanto pueda (si no suena otra cosa, o [encima]). */
    fun prepara(f: File, total: Long, auto: Boolean, encima: Boolean = false) {
        para()
        file = f; this.total = max(1L, total); hechas = 0; terminada = false; pos = 0; this.auto = auto; this.encima = encima
        t0 = System.currentTimeMillis(); listaEn = -1.0; esperas = 0; gObj = 0.8f; medido = 0
        cambia("haciendo")
    }

    /** Lo que lleva mezclado (tramas): cuando va lo bastante por delante, se puede empezar a escuchar. Con m (lo que mide
     *  el volumen de lo mezclado) y obj (el volumen al que quedará), suena ya casi tan fuerte como la buena: al pasar a
     *  ella no hay salto de volumen. */
    fun avance(frames: Long, m: NovaMaster.Mide? = null, obj: Double = -14.0) {
        hechas = frames
        if (m != null && frames - medido >= 10L * SR) {
            medido = frames
            val l = m.lufs()
            if (l > -60) gObj = Math.pow(10.0, (obj - 1 - l) / 20).coerceIn(0.3, 1.5).toFloat()
        }
        if (estado != "haciendo") return
        val s = (System.currentTimeMillis() - t0) / 1000.0
        val hechoS = frames / SR.toDouble()
        if (s < 1.5 || hechoS < 12) return
        val v = hechoS / s
        if (hechoS >= NovaKaraoke.puedeEmpezar(total / SR.toDouble(), hechoS, v)) {
            listaEn = s
            cambia("lista")
            if (auto) main.post { sola() }
        }
    }
    /** (9.0 beta 4 · la del remix y la del mashup, solo con su hoja delante: ahí está el botón para pararla) */
    private fun sola() { if (estado == "lista" && (if (encima) MezclaDj.quiere else !Player.playing && "remix" in Ventanas.stack)) play() }

    /** Ya está mezclada entera (lo que falta es masterizarla y guardarla). */
    fun fin() { terminada = true; if (estado == "haciendo") main.post { if (estado == "haciendo") { cambia("lista"); if (auto && encima) sola() } } }

    fun puede(): Boolean = estado == "lista" || estado == "pausa"
    fun activa(): Boolean = estado == "sonando" || estado == "esperando" || estado == "pausa"
    fun suena(): Boolean = estado == "sonando" || estado == "esperando"
    /** 9.0 · La sesión de la Mezcla de DJ es lo que suena (o está en pausa) en Órbita: la barra, el disco y los botones de los auriculares son suyos. */
    fun manda(): Boolean = encima && activa() && !apartada
    /** Por dónde va lo que suena de verdad (s). */
    fun segundos(): Double {
        val a = at ?: return pos / SR.toDouble()
        val h = try { a.playbackHeadPosition.toLong() and 0xffffffffL } catch (e: Throwable) { 0L }
        return min(pos, base + h) / SR.toDouble()
    }
    fun duracion(): Double = total / SR.toDouble()

    fun play() {
        if (file == null || !(estado == "lista" || estado == "pausa")) return
        apartada = false
        if (Player.playing) Player.fadePause(if (encima) 900 else 160, suya = true)
        arranca()
    }
    /** Suena desde [pos]. */
    private fun arranca() {
        val f = file ?: return
        val my = ++gen
        val a = try {
            val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val af = AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder().setAudioAttributes(aa).setAudioFormat(af).setBufferSizeInBytes(max(min * 2, SR / 6 * 2 * 4)).setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Throwable) { Nativo.note("previa: sin salida de sonido: ${e.message}"); if (suena()) cambia("pausa"); return }
        cierraTrack()
        at = a
        pideFoco()
        cambia("sonando")
        a.play()
        Thread({
            val raf = try { RandomAccessFile(f, "r") } catch (e: Throwable) { null }
            if (raf == null) { main.post { if (my == gen) cambia("lista") }; return@Thread }
            val n = 1024; val bytes = ByteArray(n * 4); val buf = FloatArray(n * 2)
            val k = 1f / (32767f * NovaMaster.CRUDO)
            // (lo crudo puede pasar un poco de 0 dB: un poco más bajo y, si aun así pasa, se redondea sin cortar)
            var g = gObj
            var espera = false
            // (9.0 · lo que se oye, para las luces, el disco y Nova: se enseña cuando de verdad está saliendo)
            val esp = if (encima) NovaAudioEngine.Spectrum(SR) else null; val partes = NovaAudioEngine.Bands(SR); val cola = java.util.ArrayDeque<Pair<Long, ByteArray>>(); var cada = 0
            var sube = 0f
            try {
                while (my == gen) {
                    // lo que ya está en el archivo (el que escribe lo va soltando a trozos)
                    val listo = min(hechas, raf.length() / 4)
                    val fin = terminada && listo >= hechas
                    val falta = listo - pos
                    if (falta < n && !fin) {
                        if (!espera) { espera = true; esperas++; main.post { if (my == gen) cambia("esperando") } }
                        Thread.sleep(60); continue
                    }
                    // (tras alcanzarla, sigue cuando lleva 8 s por delante, o cuando ya está entera)
                    if (espera && falta < 8L * SR && !fin) { Thread.sleep(60); continue }
                    if (espera) { espera = false; main.post { if (my == gen && estado == "esperando") cambia("sonando") } }
                    val m = min(n.toLong(), falta).toInt()
                    if (m <= 0) {
                        Thread.sleep(400)
                        main.post { if (my == gen) { cambia("acabada"); sueltaFoco() } }
                        break
                    }
                    raf.seek(pos * 4); raf.readFully(bytes, 0, m * 4)
                    g += (gObj - g) * 0.03f   // (unos 0,8 s para ir a la nueva)
                    for (i in 0 until m * 2) {
                        val s = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
                        if (sube < 1f && i % 2 == 0) sube = min(1f, sube + 1f / 700)   // (entra en 16 ms: sin chasquido)
                        var x = s * k * g * sube
                        if (abs(x) > 0.85f) x = (if (x > 0) 1f else -1f) * (0.85f + 0.15f * tanh((abs(x) - 0.85f) / 0.15f).toFloat())
                        buf[i] = x
                    }
                    a.write(buf, 0, m * 2, AudioTrack.WRITE_BLOCKING)
                    pos += m
                    if (esp != null && Espectro.mirado) {
                        esp.push(buf, m); partes.push(buf, m)
                        if (++cada >= 2) { cada = 0; val b = esp.bins(); partes.fill(b, 768); cola.add(pos to b) }
                        val va = base + (a.playbackHeadPosition.toLong() and 0xffffffffL); var golpes = 0; var b: ByteArray? = null
                        while (cola.isNotEmpty() && cola.peek()!!.first <= va) { b = cola.poll()!!.second; golpes = golpes or b[774].toInt() }
                        if (b != null) { b[774] = golpes.toByte(); NovaCore.lastSpec = b; NovaCore.lastSpecAt = SystemClock.uptimeMillis() }
                    }
                }
            } catch (e: InterruptedException) {
            } catch (e: Throwable) { Nativo.note("previa: ${e.message}") }
            finally { try { raf.close() } catch (ignored: Throwable) { } }
        }, "nova-previa").start()
    }

    fun pausa() {
        if (!(estado == "sonando" || estado == "esperando")) return
        gen++
        // (vuelve atrás lo que estaba en la salida y aún no había sonado)
        val a = at
        if (a != null) try { val h = a.playbackHeadPosition.toLong() and 0xffffffffL; a.pause(); a.flush(); pos = min(pos, base + h) } catch (ignored: Throwable) { }
        cierraTrack(); sueltaFoco()
        cambia("pausa")
    }
    @Volatile private var base = 0L           // por dónde iba al empezar a sonar esta vez (tramas)

    /** 9.0 · Otra canción toma su sitio: se queda en pausa y suelta la barra. */
    fun aparta() { if (!activa()) return; apartada = true; pausa() }
    /** 9.0 · A otro sitio de la mezcla (s), si ya está hecho. */
    fun ve(seg: Double): Boolean {
        if (!activa()) return false
        val a = (seg * SR).toLong().coerceIn(0L, total); if (!terminada && a > hechas - 3L * SR) return false
        gen++; cierraTrack(); pos = a; base = a
        if (estado != "pausa") arranca()
        MezclaDj.previa()
        return true
    }

    fun alterna() { if (estado == "sonando" || estado == "esperando") pausa() else play() }

    /** Lo para del todo (y olvida la mezcla). */
    fun para() {
        gen++
        cierraTrack(); sueltaFoco()
        file = null; hechas = 0; terminada = false; pos = 0; encima = false; apartada = false
        cambia("")
    }

    private fun cierraTrack() {
        val a = at; at = null
        if (a != null) try { a.pause(); a.flush(); a.release() } catch (ignored: Throwable) { }
        base = pos
    }

    private val alCambiar = AudioManager.OnAudioFocusChangeListener { c ->
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.post { pausa() }
    }
    private fun pideFoco() {
        val am = Nativo.act?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val r = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(alCambiar).build()
                am.requestAudioFocus(r); foco = r
            } else {
                @Suppress("DEPRECATION") am.requestAudioFocus(alCambiar, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN); foco = alCambiar
            }
        } catch (ignored: Throwable) { }
    }
    private fun sueltaFoco() {
        val am = Nativo.act?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
        val f = foco ?: return; foco = null
        try {
            if (Build.VERSION.SDK_INT >= 26 && f is android.media.AudioFocusRequest) am.abandonAudioFocusRequest(f)
            else @Suppress("DEPRECATION") am.abandonAudioFocus(alCambiar)
        } catch (ignored: Throwable) { }
    }
}
