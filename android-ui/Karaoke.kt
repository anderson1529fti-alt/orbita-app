package __PACKAGE__

import android.media.AudioAttributes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * 8.3 beta 3 · El karaoke: la canción sin su voz y la letra en grande, que se va iluminando.
 *
 * La primera vez con cada canción, Nova le quita la voz en el móvil (con el separador de voces de los remix: si no está,
 * se baja con un toque). Lo va guardando según separa y, en cuanto va lo bastante por delante, empieza a sonar; la
 * próxima vez está al momento (se guardan las últimas [GUARDA]). Mientras suena: la voz guía (sin voz, un poco o toda)
 * y el tono (hasta tres semitonos arriba o abajo, sin cambiar el ritmo). El motor es [NovaKaraoke] (android-player).
 */
internal object Karaoke {
    const val SR = NovaKaraoke.SR
    private const val GUARDA = 5
    private val main = Handler(Looper.getMainLooper())

    var ver by mutableIntStateOf(0); private set
    /** La canción. */
    var id by mutableStateOf(""); private set
    /** "" · "modelo" (falta el separador de voces) · "separando" · "listo" · "error" */
    var estado by mutableStateOf(""); private set
    var err by mutableStateOf(""); private set
    /** Lo separado (0…1). */
    var prog by mutableFloatStateOf(0f); private set
    var sonando by mutableStateOf(false); private set
    /** La canción ha alcanzado a Nova: espera a que separe más. */
    var esperando by mutableStateOf(false); private set
    var acabado by mutableStateOf(false); private set
    /** "no" · "poco" · "toda" */
    var guia by mutableStateOf("no"); private set
    var tono by mutableIntStateOf(0); private set
    var dur = 0.0; private set
    // la letra: "buscando" · "sync" · "plain" · "none"
    var letra by mutableStateOf(""); private set
    var lines: List<Letras.Line> = emptyList(); private set
    var plain = ""; private set
    /** 8.4 beta 10 · De dónde es la letra ("nova": la sacó Nova escuchando; "manual": la tuya; …). */
    var fuenteLetra by mutableStateOf(""); private set
    /** La carpeta de lo separado de esta canción (su voz.pcm es lo que escucha Nova para sacar la letra). */
    @Volatile private var carpeta: File? = null
    /** 8.4 beta 10 · «Grabarme»: tu voz con la música, para escucharla y guardarla (ver [Actuacion]). Se recuerda. */
    var grabar by mutableStateOf(false); private set

    @Volatile private var gen = 0
    @Volatile private var hechas = 0L
    @Volatile private var fuente: NovaKaraoke.Fuente? = null
    @Volatile private var at: AudioTrack? = null
    @Volatile private var base = 0.0
    @Volatile private var pgen = 0
    @Volatile private var quiere = false      // se ha pedido que suene (o se pone solo en cuanto se pueda)
    @Volatile private var empezado = false
    private var foco: Any? = null
    // ---------------------------------------------------------------- 8.4 beta 7 · con nota
    /** Con nota: te escucha por el micrófono mientras cantas y, al acabar, te da tu nota. Se recuerda. */
    var nota by mutableStateOf(false); private set
    /** La nota de la última vez que la cantaste entera (null: aún no; nota -1: no te oyó cantar bastante). */
    var resultado by mutableStateOf<NovaNota.Resultado?>(null); private set
    var calificando by mutableStateOf(false); private set
    /** Cómo vas ahora (la afinación de los últimos 3 s, 0…1; -1: aún no se sabe). */
    var vivo by mutableFloatStateOf(-1f); private set
    /** Tu mejor nota en esta canción (-1: ninguna) y si la última lo ha sido. */
    var mejor by mutableIntStateOf(-1); private set
    var record by mutableStateOf(false); private set
    var micErr by mutableStateOf(""); private set
    /** Si la voz guía sonó entera mientras te escuchaba (entonces el micrófono la oye a ella: no cuenta para tu récord). */
    @Volatile var conGuia = false; private set
    @Volatile private var juez = NovaNota.Juez()
    @Volatile private var ref: NovaNota.Referencia? = null
    @Volatile private var ogen = 0
    @Volatile private var oyendo = false
    /** (pruebas) el micrófono «canta» con la voz del cantante (el emulador no tiene a nadie cantando) */
    @Volatile var micPrueba = false
    /** (pruebas) cantar con la música en vez de con la voz: para canciones de prueba sin voz que separar. */
    @Volatile var micMusica = false
    /** Lo que llega tarde el micrófono (en medidas de 20 ms), para «cómo vas» mientras cantas: lo que salió la última vez. */
    @Volatile private var retraso = 8
    @Volatile var micFrames = 0L
    // ---------------------------------------------------------------- 8.4 beta 9 · karaoke 2.0
    /** El nivel: NovaNota.FACIL (mucho margen), NORMAL o DIFICIL (ninguno). Se recuerda; el récord va por nivel. */
    var nivel by mutableIntStateOf(NovaNota.NORMAL); private set
    /** Lo fuerte que te llega el micrófono (0…1), si ahora te oye cantar y si lleva un rato cantando él sin oírte. */
    var micNivel by mutableFloatStateOf(0f); private set
    var teOye by mutableStateOf(false); private set
    var noTeOye by mutableStateOf(false); private set
    var auriculares by mutableStateOf(false); private set
    /** Nota a nota mientras cantas: la última (FALLO…PERFECTO; vez cambia con cada una, para su animación), la racha y cuántas de cada. */
    var vez by mutableIntStateOf(0); private set
    var ultima by mutableIntStateOf(-1); private set
    var racha by mutableIntStateOf(0); private set
    var vivas by mutableStateOf(IntArray(4)); private set
    /** Tus últimas notas en esta canción (nota, nivel), la última primero. */
    var hist by mutableStateOf<List<Pair<Int, Int>>>(emptyList()); private set
    /** El micrófono: "voz" (el de reconocer voz), "mic" (el normal, si aquel llega flojo) o "prueba"; y cuánto se sube si aún llega flojo. */
    @Volatile var micModo = "voz"; private set
    @Volatile var ganancia = 1f; private set
    /** Lo fuerte que suena la música en cada medida de 20 ms (para quitar lo que se cuela por el altavoz al micrófono). */
    @Volatile private var eco = FloatArray(0)
    /** La letra: como venía, cuánto la movió Nova para cuadrarla con la canción y cuánto la has movido tú. */
    private var lines0: List<Letras.Line> = emptyList()
    var letraAjuste by mutableDoubleStateOf(0.0); private set
    var letraMano by mutableDoubleStateOf(0.0); private set
    /** Cuándo canta él (una medida cada 100 ms, de su voz separada): para cuadrar la letra y llevarla palabra a palabra. */
    @Volatile private var vozDb: DoubleArray? = null
    @Volatile private var vozCanta: BooleanArray? = null
    @Volatile private var cuadrada = 0   // 0 · 1 (con lo separado hasta ahora) · 2 (con la canción entera)
    private val palCache = HashMap<Int, DoubleArray>()
    // ---------------------------------------------------------------- 8.4 beta 14 · karaoke 3.0
    /** El panel de opciones (voz guía, nota, grabarme, tono, letra, práctica, velocidad, girar), abierto o no. */
    var opciones by mutableStateOf(false)
    /** Modo práctica: repite del verso pA al pB (más lento si quieres) y te da nota en cada vuelta. */
    var practica by mutableStateOf(false); private set
    var pA by mutableIntStateOf(-1); private set
    var pB by mutableIntStateOf(-1); private set
    /** La velocidad (1: la de la canción; 0,9, 0,8 o 0,7 para practicar, en el mismo tono) y la del sonido de ahora. */
    var velocidad by mutableFloatStateOf(1f); private set
    @Volatile private var velUsada = 1.0
    var vueltas by mutableIntStateOf(0); private set
    var notaVuelta by mutableIntStateOf(-1); private set
    var mejorVuelta by mutableIntStateOf(-1); private set
    /** Al acabar con nota: tu mejor verso y el que más te ha costado (el verso y su nota). */
    var mejorMomento by mutableStateOf<Pair<Int, Int>?>(null); private set
    var peorMomento by mutableStateOf<Pair<Int, Int>?>(null); private set
    /** La pantalla a lo ancho, pedida en las opciones (la letra, gigante). */
    var girada by mutableStateOf(false); private set
    private var orientAntes = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    /** (pruebas) si la pantalla está pedida siempre encendida (mientras está abierto) y la cuenta 3-2-1 que se ve. */
    @Volatile var encendida = false
    @Volatile var cuentaVista = 0
    @Volatile var cuentas = 0
    /** Los versos movidos uno a uno para que empiecen cuando arranca a cantar (y los tiempos que salieron). */
    var versosMovidos = 0; private set
    private var versosAj: DoubleArray? = null
    // los golpes de lo que suena (los graves que suben de golpe, en segundos de la canción), para que Nova baile a su ritmo
    private val golpesT = DoubleArray(16) { -1.0 }
    @Volatile private var ng = 0
    // por dónde va de verdad: cuándo salió por el altavoz una trama (AudioTrack.getTimestamp; con auriculares bluetooth, mucho después)
    private val ats = android.media.AudioTimestamp()
    @Volatile private var tsAt = 0L; @Volatile private var tsOk = false; @Volatile private var tsF = 0L; @Volatile private var tsN = 0L
    @Volatile var conHora = false; private set
    // ---------------------------------------------------------------- 9.0 · el apartado de Karaoke
    /** Lo que lleva de lo que hace falta para empezar a cantar mientras le quita la voz (0…1; no vuelve atrás). */
    var paraEmpezar by mutableFloatStateOf(0f); private set
    // (para las pruebas y el diagnóstico)
    @Volatile var sepMs = 0L; @Volatile var sepSecs = 0.0; @Volatile var deCache = false; @Volatile var maxPos = 0.0

    fun usable(t: Track?): Boolean = t != null && !t.net && t.kind != "yt"

    fun dir(): File = File(Store.root.parentFile, "nova-karaoke").also { it.mkdirs() }
    private fun key(src: String, t: Track): String {
        val md = MessageDigest.getInstance("SHA-1").digest("$src|${t.size}|${Voces.FILE}|1".toByteArray())
        return md.take(10).joinToString("") { "%02x".format(it) }
    }

    // ---------------------------------------------------------------- abrir y cerrar
    /** (9.0) Lo que tienes puesto (voz guía, nota, nivel y grabarte), para los botones del apartado antes de abrir una canción. */
    fun prefs() {
        guia = Prefs.str("karaokeGuia", "no").ifEmpty { "no" }; nota = Prefs.bool("karaokeNota", false); grabar = Prefs.bool("karaokeGrabar", false)
        nivel = Prefs.num("karaokeNivel", NovaNota.NORMAL.toDouble()).toInt().coerceIn(NovaNota.FACIL, NovaNota.DIFICIL)
    }
    fun open(t: Track) {
        if (!usable(t)) { Nativo.toast("Esta canción no se puede cantar en karaoke"); return }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de «${t.title}»"); return }
        parar()
        val my = ++gen
        id = t.id; estado = ""; err = ""; prog = 0f; sonando = false; esperando = false; acabado = false; empezado = false; quiere = true
        dur = max(1.0, t.duration); hechas = 0; deCache = false; maxPos = 0.0
        prefs(); tono = Canta.enTuTono(t.id); paraEmpezar = 0f
        letra = "buscando"; lines = emptyList(); plain = ""; fuenteLetra = ""; carpeta = null
        resultado = null; calificando = false; vivo = -1f; record = false; micErr = ""; conGuia = false
        juez = NovaNota.Juez(); micFrames = 0
        mejor = Prefs.num(claveNota(t.id, nivel), -1.0).toInt(); hist = leeHist(t.id)
        micNivel = 0f; teOye = false; noTeOye = false; vez = 0; ultima = -1; racha = 0; vivas = IntArray(4); micModo = "voz"; ganancia = 1f
        lines0 = emptyList(); letraAjuste = 0.0; letraMano = Prefs.num("karLetra:" + t.id, 0.0); vozDb = null; vozCanta = null; cuadrada = 0; palCache.clear()
        opciones = false; practica = false; pA = -1; pB = -1; velocidad = 1f; velUsada = 1.0; vueltas = 0; notaVuelta = -1; mejorVuelta = -1
        mejorMomento = null; peorMomento = null; versosAj = null; versosMovidos = 0; golpesT.fill(-1.0); ng = 0; conHora = false; cuentas = 0
        main.removeCallbacks(bucle)
        ver++
        if (Player.playing) Player.fadePause()
        Ventanas.gone("more")
        // (9.0 · desde su apartado, en el propio escenario; desde cualquier otro sitio, en su ventana)
        Canta.enTab = Canta.cabe()
        Ventanas.open("karaoke")
        if (tono != 0) Nativo.toast("${Nova.name()} la ${if (tono < 0) "baja" else "sube"} ${kotlin.math.abs(tono)} ${if (kotlin.math.abs(tono) == 1) "semitono" else "semitonos"} para tu voz")
        cargaLetra(t, my)
        Voces.ensure()
        if (!Voces.ready()) { estado = "modelo"; ver++; return }
        prepara(t, src, my)
    }

    /** Se ha bajado el separador (o se reintenta): a separar. */
    fun sigue() {
        val t = Lib.byId(id) ?: return
        val src = Lib.src(t) ?: return
        if (estado == "separando" || estado == "listo") return
        if (!Voces.ready()) { estado = "modelo"; ver++; return }
        prepara(t, src, gen)
    }

    /** Al cerrar la ventana: para de sonar y de separar (lo separado a medias se tira). */
    fun parar() {
        gen++; pgen++
        quiere = false; sonando = false; esperando = false; empezado = false
        val a = at; at = null
        if (a != null) Thread { try { a.pause(); a.flush() } catch (ignored: Throwable) { }; try { a.release() } catch (ignored: Throwable) { } }.start()
        val f = fuente; fuente = null
        if (f != null) Thread { try { Thread.sleep(300) } catch (ignored: Throwable) { }; f.close() }.start()
        ogen++; oyendo = false
        val rf = ref; ref = null
        if (rf != null) Thread { try { Thread.sleep(300) } catch (ignored: Throwable) { }; rf.close() }.start()
        sueltaFoco()
        LetraNova.parar()
        Actuacion.descarta()
        // (8.4 beta 14 · sin práctica ni opciones, a su velocidad y la pantalla como estaba)
        main.removeCallbacks(bucle); practica = false; opciones = false; velocidad = 1f
        if (girada) girar(false)
        ver++
    }

    // ---------------------------------------------------------------- la letra
    private fun cargaLetra(t: Track, my: Int) {
        Thread {
            val r = try { Letras.get(t, false) } catch (e: Throwable) { null }
            main.post {
                if (my != gen) return@post
                fuenteLetra = Json.s(r?.get("source"))
                val shift = Json.d(r?.get("shift"))
                val syn = Json.s(r?.get("synced"))
                if (syn.isNotEmpty()) {
                    lines0 = Letras.parseLRC(syn).map { Letras.Line(it.t + shift, it.text) }
                    letra = if (lines0.size >= 3) "sync" else "none"
                    aplicaLetra()
                }
                if (letra != "sync") { plain = Json.s(r?.get("plain")).trim(); letra = if (plain.isNotEmpty()) "plain" else "none" }
                ver++
                // (8.4 beta 9 · si ya se sabe cuándo canta, a cuadrarla)
                alinea()
            }
        }.start()
    }

    /**
     * 8.4 beta 10 · «Sacar la letra escuchando»: Nova escucha la voz separada con Whisper y escribe la letra con sus
     * tiempos. Si falta el modelo, se baja primero; si aún está quitando la voz, la saca en cuanto acabe (sigueLetra).
     */
    fun sacaLetra() {
        val t = Lib.byId(id) ?: return
        LetraNova.ensure()
        if (!LetraNova.lista()) { LetraNova.espera(t); LetraNova.bajar(); return }
        val fv = carpeta?.let { File(it, "voz.pcm") }
        if (estado != "listo" || fv == null || !fv.isFile) { LetraNova.espera(t); return }
        LetraNova.sacar(t, fv) { if (id == t.id) recargaLetra() }
    }
    /** Lo que esperaba (el modelo o la voz separada) ya está: a sacarla. */
    fun sigueLetra() {
        if (LetraNova.estado == "esperando" && LetraNova.para == id && LetraNova.modelo == "lista" && estado == "listo") sacaLetra()
    }
    /** Volver a leer la letra (la acaba de sacar Nova o la has corregido). */
    fun recargaLetra() {
        val t = Lib.byId(id) ?: return
        letra = "buscando"; lines = emptyList(); lines0 = emptyList(); plain = ""; letraAjuste = 0.0; versosAj = null; versosMovidos = 0; palCache.clear(); ver++
        cargaLetra(t, gen)
    }
    /** «Corregir»: la ventana de editar la letra (con sus tiempos; al guardar, el karaoke la vuelve a leer). */
    fun corrigeLetra() { val t = Lib.byId(id) ?: return; Ventanas.openLyEdit(t) }

    // ---------------------------------------------------------------- separar
    private fun prepara(t: Track, src: String, my: Int) {
        val d = File(dir(), key(src, t)); d.mkdirs(); carpeta = d
        val fi = File(d, "inst.pcm"); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        // ya separada: al momento
        val listo = try { if (ok.isFile) JSONObject(ok.readText()).optLong("frames", 0L) else 0L } catch (e: Throwable) { 0L }
        if (listo > 0 && fi.length() >= listo * 4 && fv.length() >= listo * 2) {
            d.setLastModified(System.currentTimeMillis())
            hechas = listo; dur = listo / SR.toDouble(); prog = 1f; estado = "listo"; deCache = true; ver++
            abreFuente(fi, fv, true)
            cuadraLetra(fv, listo, my, 2)
            if (quiere) empieza(0.0)
            return
        }
        ok.delete()
        estado = "separando"; prog = 0f; ver++
        Thread({
            val act = Nativo.act
            val sp = Voces.separator()
            var dec: NovaAudioEngine.Decoder? = null
            try {
                if (act == null || sp == null) throw IllegalStateException("no se abre el separador de voces")
                dec = NovaAudioIO.AndroidDecoder(act, src)
                val d0 = dec.durationUs() / 1e6
                if (d0 > 1) main.post { if (my == gen) dur = d0 }
                // (la música y la voz se escriben desde ya: se puede leer lo hecho mientras sigue)
                fi.delete(); fv.delete(); fi.createNewFile(); fv.createNewFile()
                main.post { if (my == gen) abreFuente(fi, fv, false) }
                val t0 = System.nanoTime()
                val h = NovaKaraoke.separa(dec, sp, fi, fv) { n, tot ->
                    hechas = n
                    val s = n / SR.toDouble(); val wall = (System.nanoTime() - t0) / 1e9
                    // (8.4 beta 9 · con el primer minuto separado ya se puede cuadrar la letra; al acabar, otra vez con toda)
                    if (cuadrada == 0 && s >= 60) { cuadrada = 1; cuadraLetra(fv, n, my, 1) }
                    val total = tot / SR.toDouble()
                    main.post {
                        if (my != gen) return@post
                        prog = (s / max(1.0, total)).toFloat().coerceIn(0f, 1f); ver++
                        // en cuanto va lo bastante por delante (con lo que tarda de verdad), empieza a sonar
                        val falta = NovaKaraoke.puedeEmpezar(total, s, s / max(.1, wall))
                        paraEmpezar = max(paraEmpezar, min(s / max(1.0, falta), if (wall > 1.0) 1.0 else wall).toFloat().coerceIn(0f, 1f))
                        if (!empezado && quiere && wall > 1.0 && s >= falta) empieza(0.0)
                    }
                    my == gen
                }
                ok.writeText(JSONObject().put("frames", h.frames).put("ms", h.ms).put("voz", h.vozRms).put("musica", h.musRms).toString())
                sepMs = h.ms; sepSecs = h.frames / SR.toDouble()
                main.post {
                    if (my != gen) return@post
                    hechas = h.frames; dur = h.frames / SR.toDouble(); prog = 1f; estado = "listo"; fuente?.acabada(); ver++
                    cuadraLetra(fv, h.frames, my, 2)
                    if (!empezado && quiere) empieza(0.0)
                }
                limpia(d)
            } catch (e: InterruptedException) {
                // (cerrado a medias: lo separado no sirve)
                fi.delete(); fv.delete()
            } catch (e: Throwable) {
                Nativo.note("karaoke: ${e.javaClass.simpleName}: ${e.message}")
                fi.delete(); fv.delete()
                main.post { if (my == gen) { estado = "error"; err = "No he podido quitarle la voz a esta canción."; ver++ } }
            } finally {
                try { dec?.close() } catch (ignored: Throwable) { }
                try { sp?.close() } catch (ignored: Throwable) { }
            }
        }, "nova-karaoke").start()
    }

    /**
     * 8.4 beta 3 · Dónde canta, si ya la has cantado en karaoke: con su voz separada (de verdad, no adivinando por los
     * lados). null si no está separada entera.
     */
    fun vozMapa(t: Track, src: String): FloatArray? {
        val d = File(dir(), key(src, t)); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        if (!ok.isFile || !fv.isFile) return null
        return try {
            val paso = (SR * NovaEscucha.PASO).toInt()
            val db = ArrayList<Double>(); val buf = ByteArray(paso * 2)
            java.io.BufferedInputStream(java.io.FileInputStream(fv), 1 shl 16).use { inp ->
                while (true) {
                    var got = 0
                    while (got < buf.size) { val r = inp.read(buf, got, buf.size - got); if (r <= 0) break; got += r }
                    if (got < buf.size / 2) break
                    var e = 0.0; val m = got / 2
                    for (i in 0 until m) { val v = ((buf[2 * i].toInt() and 0xff) or (buf[2 * i + 1].toInt() shl 8)).toShort() / 32768.0; e += v * v }
                    db.add(10 * log10(e / m + 1e-12))
                }
            }
            NovaEscucha.vozSeparada(db.toDoubleArray())
        } catch (e: Throwable) { null }
    }

    /** 8.4 beta 6 · Una canción separada (su música, estéreo, y su voz, mono) y la fuerza de cada una. */
    class Separada(val inst: File, val voz: File, val frames: Long, val vozRms: Double, val musRms: Double)

    /**
     * 8.4 beta 6 · La música y la voz de t por separado, para el mashup: las del karaoke si ya la cantaste (al momento); si
     * no, se separa ahora (en este hilo: llámalo en uno aparte) y se guarda como las del karaoke, así que luego también
     * se canta al momento. av: lo que lleva (0…1); devuelve false para pararlo. null si no se ha podido.
     */
    fun separada(t: Track, src: String, av: (Float) -> Boolean): Separada? {
        val d = File(dir(), key(src, t)); d.mkdirs()
        val fi = File(d, "inst.pcm"); val fv = File(d, "voz.pcm"); val ok = File(d, "ok.json")
        fun lee(): Separada? = try {
            if (!ok.isFile) null else {
                val j = JSONObject(ok.readText()); val n = j.optLong("frames", 0L)
                if (n > 0 && fi.length() >= n * 4 && fv.length() >= n * 2) Separada(fi, fv, n, j.optDouble("voz", 0.0), j.optDouble("musica", 0.0)) else null
            }
        } catch (e: Throwable) { null }
        lee()?.let { d.setLastModified(System.currentTimeMillis()); return it }
        // (si el karaoke la está separando ahora mismo, no se pisan: se espera a que acabe)
        if (estado == "separando" && id == t.id) { var w = 0; while (estado == "separando" && w++ < 1200) { if (!av(prog)) return null; Thread.sleep(500) } ; lee()?.let { return it } }
        ok.delete()
        val sp = Voces.separator() ?: return null
        var dec: NovaAudioEngine.Decoder? = null
        val act = Nativo.act ?: run { try { sp.close() } catch (ignored: Throwable) { }; return null }
        return try {
            dec = NovaAudioIO.AndroidDecoder(act, src)
            fi.delete(); fv.delete()
            var sigue = true
            val h = NovaKaraoke.separa(dec, sp, fi, fv) { n, tot -> sigue = av((n / max(1.0, tot.toDouble())).toFloat().coerceIn(0f, 1f)); sigue }
            if (!sigue) { fi.delete(); fv.delete(); return null }
            ok.writeText(JSONObject().put("frames", h.frames).put("ms", h.ms).put("voz", h.vozRms).put("musica", h.musRms).toString())
            limpia(d)
            Separada(fi, fv, h.frames, h.vozRms, h.musRms)
        } catch (e: Throwable) {
            Nativo.note("mashup: separar «${t.title}»: ${e.javaClass.simpleName}: ${e.message}")
            fi.delete(); fv.delete(); null
        } finally {
            try { dec?.close() } catch (ignored: Throwable) { }
            try { sp.close() } catch (ignored: Throwable) { }
        }
    }

    /** Se guardan las últimas [GUARDA] (y nada a medias). */
    private fun limpia(keep: File) {
        val all = dir().listFiles()?.filter { it.isDirectory && it != keep } ?: return
        val buenas = all.filter { File(it, "ok.json").isFile }.sortedByDescending { it.lastModified() }
        for (x in all) if (!File(x, "ok.json").isFile && System.currentTimeMillis() - x.lastModified() > 3600_000L) x.deleteRecursively()
        for (x in buenas.drop(GUARDA - 1)) x.deleteRecursively()
    }

    private fun abreFuente(fi: File, fv: File, completa: Boolean) {
        val f = try { NovaKaraoke.Fuente(fi, fv) { hechas } } catch (e: Throwable) { null } ?: return
        if (completa) f.acabada()
        f.setGuia(guiaNivel(guia)); f.setTono(tono); f.setVelocidad(velocidad.toDouble())
        fuente = f
        // (8.4 beta 7 · las notas del cantante, de su voz separada, para tu nota)
        val fm = File(fv.parentFile, "prueba-melodia.pcm")
        try { ref?.close(); ref = NovaNota.Referencia(if (micMusica && fm.isFile) fm else fv).also { if (!micMusica) it.setCanta(vozCanta) } } catch (e: Throwable) { ref = null }
    }

    // ---------------------------------------------------------------- sonar
    private fun guiaNivel(g: String): Float = when (g) { "poco" -> 0.28f; "toda" -> 1f; else -> 0f }

    private fun empieza(from: Double) {
        val f = fuente ?: return
        empezado = true; quiere = true; acabado = false
        val my = ++pgen
        val old = at; at = null
        if (old != null) try { old.pause(); old.flush(); old.release() } catch (ignored: Throwable) { }
        val sec = from.coerceIn(0.0, max(0.0, dur - 0.5))
        f.setVelocidad(velocidad.toDouble()); velUsada = velocidad.toDouble()
        f.seek(sec); base = sec
        // (8.4 beta 14 · la hora de salida, de nuevo; y los golpes, desde aquí)
        tsOk = false; tsAt = 0L; golpesT.fill(-1.0); ng = 0
        // (8.4 beta 7 · desde el principio: la nota, de cero)
        if (sec < 1.0 && !practica) { juez.borra(); resultado = null; vivo = -1f; record = false; conGuia = false; vez = 0; ultima = -1; racha = 0; vivas = IntArray(4); mejorMomento = null; peorMomento = null }
        // (8.4 beta 10 · «Grabarme»: desde el principio, una toma nueva; si no, sigue la que había; practicando, no se graba)
        if (grabar && !practica && (sec < 1.0 || !Actuacion.grabando())) Actuacion.graba()
        // (8.4 beta 9 · lo fuerte que suena, para quitarlo de lo que oye el micrófono)
        val need = ((max(dur, 1.0) + 10) / NovaNota.PASO).toInt()
        if (eco.size < need) eco = FloatArray(need)
        auriculares = hayAuriculares()
        if (nota || (grabar && !practica)) oye()
        val a = try {
            val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val af = AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder().setAudioAttributes(aa).setAudioFormat(af).setBufferSizeInBytes(max(min * 2, SR / 6 * 2 * 4)).setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Throwable) { Nativo.note("karaoke: sin salida de sonido: ${e.message}"); estado = "error"; err = "No he podido poner el sonido."; ver++; return }
        at = a
        pideFoco()
        sonando = true; esperando = false; ver++
        a.play()
        val vv = velUsada
        Thread({
            val buf = FloatArray(1024 * 2)
            var parado = false
            var escritas = 0L
            // (8.4 beta 14 · los golpes: los graves, su media y el último)
            var lp = 0f; var mediaG = 0.05f; var ultG = -9.0
            while (my == pgen) {
                if (!sonando) {
                    if (!parado) { try { a.pause() } catch (ignored: Throwable) { }; parado = true }
                    try { Thread.sleep(30) } catch (e: InterruptedException) { break }
                    continue
                }
                if (parado) { try { a.play() } catch (ignored: Throwable) { }; parado = false }
                val k = try { f.read(buf, 1024) } catch (e: Throwable) { -1 }
                if (k < 0) {
                    // (al acabar: lo que quedaba en la salida suena y se para)
                    try { Thread.sleep(400) } catch (ignored: InterruptedException) { }
                    main.post { if (my == pgen) { sonando = false; acabado = true; ver++; if (!practica) { if (nota) califica(); acabaToma() } } }
                    break
                }
                if (k == 0) { if (!esperando) main.post { if (my == pgen) { esperando = true; ver++ } }; try { Thread.sleep(40) } catch (e: InterruptedException) { break }; continue }
                if (esperando) main.post { if (my == pgen) { esperando = false; ver++ } }
                // (8.4 beta 9 · lo fuerte que suena este trozo, en su momento de la canción)
                var e2 = 0.0
                for (i in 0 until k * 2) e2 += buf[i] * buf[i]
                val tc = sec + escritas / SR.toDouble() * vv
                val ec = eco; val ie = (tc / NovaNota.PASO).toInt()
                val rm = kotlin.math.sqrt(e2 / max(1, k * 2)).toFloat()
                if (ie >= 0 && ie + 1 < ec.size) { ec[ie] = rm; ec[ie + 1] = rm }
                // (8.4 beta 14 · los graves que suben de golpe: un golpe, en su momento de la canción)
                var eg = 0.0
                for (i in 0 until k) { val m = (buf[2 * i] + buf[2 * i + 1]) * 0.5f; lp += (m - lp) * 0.021f; eg += (lp * lp).toDouble() }
                val gL = kotlin.math.sqrt(eg / max(1, k)).toFloat()
                if (gL > mediaG * 1.35f && gL > 0.01f && tc - ultG > 0.26) { ultG = tc; golpesT[ng % golpesT.size] = tc; ng++ }
                mediaG += (gL - mediaG) * 0.08f
                escritas += k
                a.write(buf, 0, k * 2, AudioTrack.WRITE_BLOCKING)
            }
        }, "nova-karaoke-suena").start()
    }

    /** Por dónde va (s): lo que ya ha sonado de verdad. */
    fun pos(): Double {
        val a = at ?: return base
        val h = try { a.playbackHeadPosition.toLong() and 0xffffffffL } catch (e: Throwable) { 0L }
        var f = h.toDouble()
        // 8.4 beta 14 · lo que ha salido de verdad por el altavoz (o los auriculares) a esta hora: la letra y tu nota, a tiempo
        // también con bluetooth (si el móvil no lo sabe o no tiene sentido, lo que ya ha entrado en la salida, como antes)
        if (sonando && !esperando) synchronized(ats) {
            val now = System.nanoTime()
            if (now - tsAt > 300_000_000L) {
                tsAt = now
                tsOk = try { a.getTimestamp(ats) } catch (e: Throwable) { false }
                if (tsOk) { tsF = ats.framePosition; tsN = ats.nanoTime }
            }
            if (tsOk) {
                val g = tsF + (now - tsN) / 1e9 * SR
                if (g <= h + SR * 0.05 && g >= h - SR * 0.6) { f = g; conHora = true }
            }
        }
        val p = base + f / SR * velUsada
        if (p > maxPos) maxPos = p
        return p
    }
    /** 8.4 beta 14 · El golpe de lo que suena ahora (0…1: salta con cada golpe y se apaga), para Nova; -1 si no se sabe. */
    fun golpe(): Float {
        if (!sonando || ng < 2) return -1f
        val p = pos(); var b = -1.0
        for (x in golpesT) if (x in 0.0..p && x > b) b = x
        if (b < 0 || p - b > 2.0) return -1f
        val dt = ((p - b) * 1000 / velUsada).toFloat()
        return kotlin.math.exp(-dt / 110f) * (1f - kotlin.math.exp(-dt / 12f))
    }

    fun playPause() {
        if (acabado || (!empezado && fuente != null && hechas > 0)) { empieza(if (acabado) 0.0 else base); return }
        if (!empezado) { quiere = true; return }
        sonando = !sonando
        if (sonando) pideFoco()
        ver++
    }
    /** Ir a un punto (s): no más allá de lo que lleva separado. */
    fun seek(s: Double) {
        if (fuente == null) return
        val lim = if (estado == "listo") dur - 0.5 else max(0.0, hechas / SR.toDouble() - 3.0)
        val was = sonando || !empezado
        empieza(s.coerceIn(0.0, max(0.0, lim)))
        if (!was) { sonando = false; ver++ }
    }
    fun pickGuia(g: String) { guia = g; Prefs.set("karaokeGuia", g); fuente?.setGuia(guiaNivel(g)); if (g == "toda" && oyendo && sonando) conGuia = true; ver++ }
    fun pickTono(t: Int) { tono = t.coerceIn(-NovaKaraoke.TONO_MAX, NovaKaraoke.TONO_MAX); fuente?.setTono(tono); ver++ }

    // ---------------------------------------------------------------- 8.4 beta 7 · con nota: el micrófono y el juez
    /** Poner o quitar la nota (para ponerla hace falta el micrófono: lo pide la primera vez). */
    fun pickNota(on: Boolean) {
        if (!on) { nota = false; Prefs.set("karaokeNota", false); if (!grabar) { ogen++; oyendo = false }; vivo = -1f; ver++; return }
        if (!conMicro { pickNota(true) }) return
        nota = true; micErr = ""; Prefs.set("karaokeNota", true); ver++
        if (empezado) oye()
    }
    /** El permiso del micrófono: si ya está, true; si no, lo pide (y si lo dan, luego()). */
    private fun conMicro(luego: () -> Unit): Boolean {
        val a = Nativo.act as? androidx.activity.ComponentActivity
        if (!micPrueba && a != null && a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), android.Manifest.permission.RECORD_AUDIO) { ok ->
                if (ok) luego() else { micErr = "Sin permiso de micrófono no te puedo escuchar. Actívalo en Ajustes › Apps › Órbita › Permisos."; ver++ }
            }
            return false
        }
        return true
    }
    /** 8.4 beta 10 · «Grabarme» (tu voz con la música, sin efectos): se graba mientras suena; al acabar, a escucharla. */
    fun pickGrabar(on: Boolean) {
        if (!on) {
            grabar = false; Prefs.set("karaokeGrabar", false); Actuacion.descarta()
            if (!nota) { ogen++; oyendo = false }
            ver++; return
        }
        if (!conMicro { pickGrabar(true) }) return
        grabar = true; micErr = ""; Prefs.set("karaokeGrabar", true); ver++
        // (a media canción: desde aquí; al volver a empezar, entera)
        if (empezado && !acabado) { if (!Actuacion.grabando()) Actuacion.graba(); oye() }
    }
    /** Al acabar la canción: lo grabado, con la música (en el tono que suena), adelantado lo que tarda el micrófono. */
    private fun acabaToma() {
        // (sin nota, el micrófono ya no hace falta)
        if (grabar && !nota) { ogen++; oyendo = false }
        if (!Actuacion.grabando()) return
        val t = Lib.byId(id); val d = carpeta
        if (t == null || d == null || estado != "listo") { Actuacion.descarta(); return }
        Actuacion.acaba(t, File(d, "inst.pcm"), File(d, "voz.pcm"), hechas, tono, retraso * NovaNota.PASO)
    }

    /** Escuchar por el micrófono mientras suena (en su hilo): cada 20 ms, tu nota al juez. */
    private fun oye() {
        if (oyendo) return
        val my = ++ogen
        oyendo = true
        val j = juez
        Thread({
            var rec: android.media.AudioRecord? = null
            var aec: android.media.audiofx.AcousticEchoCanceler? = null
            var falsa: java.io.RandomAccessFile? = null
            try {
                val msr = 16000
                if (micPrueba) {
                    val t = Lib.byId(id); val src = t?.let { Lib.src(it) }
                    if (t != null && src != null) {
                        val d = File(dir(), key(src, t))
                        var fm = File(d, "voz.pcm")
                        if (micMusica) {
                            // 8.4 beta 9 · un «cantante» de mentira (las canciones de prueba no tienen voz): una melodía con notas
                            // de medio segundo a uno, con sus silencios, tan larga como la canción (y se la canta igual)
                            val fi = File(d, "inst.pcm"); fm = File(d, "prueba-melodia.pcm")
                            if (fm.length() * 2 != fi.length()) {
                                val tot = fi.length() / 4
                                val esc = intArrayOf(57, 59, 60, 62, 64, 65, 67, 69)
                                val rnd = java.util.Random(9)
                                java.io.BufferedOutputStream(java.io.FileOutputStream(fm), 1 shl 16).use { out ->
                                    var i = 0L; var fase = 0.0
                                    val o = ByteArray(2)
                                    while (i < tot) {
                                        val canta = rnd.nextInt(10) < 8
                                        val len = ((if (canta) 0.45 + rnd.nextDouble() * 0.6 else 0.15 + rnd.nextDouble() * 0.3) * SR).toLong()
                                        val f = 440.0 * Math.pow(2.0, (esc[rnd.nextInt(esc.size)] - 69) / 12.0)
                                        for (k in 0 until len) {
                                            if (i >= tot) break
                                            var v = 0.0
                                            if (canta) {
                                                fase += 2 * Math.PI * f / SR
                                                val env = min(1.0, min(k, len - k) / (0.02 * SR))
                                                v = env * 0.25 * (Math.sin(fase) + 0.5 * Math.sin(2 * fase) + 0.25 * Math.sin(3 * fase))
                                            }
                                            val m = (v * 32767).toInt().coerceIn(-32768, 32767)
                                            o[0] = m.toByte(); o[1] = (m shr 8).toByte(); out.write(o); i++
                                        }
                                    }
                                }
                            }
                            try { ref?.close() } catch (ignored: Throwable) { }
                            ref = NovaNota.Referencia(fm)
                        }
                        falsa = java.io.RandomAccessFile(fm, "r")
                    }
                    micModo = "prueba"
                } else {
                    val r = abreMic(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION, msr)
                    aec = conAec(r); rec = r; micModo = "voz"
                }
                var oido = NovaNota.Oido(msr, j)
                val sh = ShortArray(320); val fl = FloatArray(320); val fb = ByteArray(1 shl 16)
                var antes = -1.0; var ult = 0L
                // (8.4 beta 9) lo oído mientras suena, si ya se cambió de micrófono o se subió, cuándo te oyó por última vez,
                // cuándo se midió, por dónde van las notas ya juzgadas y el rato que canta él sin oírte
                var sonadas = 0L; var cambiado = false; var subida = false
                var ultVoz = 0L; var ultMed = 0L; var ultRet = 0L
                var desde = -1; var antesP = -1.0; var sinOir = 0.0
                // (8.4 beta 14 · cuándo se grabó de verdad lo que llega: lo que tarda en llegar del micrófono, fuera)
                val rts = android.media.AudioTimestamp(); var leidas = 0L; var rtsAt = 0L; var rtsOk = false; var rtsF = 0L; var rtsN = 0L; var deRec: android.media.AudioRecord? = null
                while (my == ogen) {
                    val r = rec
                    if (r != null) {
                        val k = r.read(sh, 0, sh.size)
                        if (k <= 0) { Thread.sleep(10); continue }
                        if (deRec !== r) { deRec = r; leidas = 0L; rtsOk = false; rtsAt = 0L }
                        leidas += k
                        if (!sonando || esperando) { oido.olvida(); continue }
                        val g = ganancia
                        var p0 = pos()
                        val ahoraN = System.nanoTime()
                        if (ahoraN - rtsAt > 500_000_000L) {
                            rtsAt = ahoraN
                            rtsOk = try { r.getTimestamp(rts, android.media.AudioTimestamp.TIMEBASE_MONOTONIC) == android.media.AudioRecord.SUCCESS } catch (e: Throwable) { false }
                            if (rtsOk) { rtsF = rts.framePosition; rtsN = rts.nanoTime }
                        }
                        if (rtsOk) {
                            val atras = (ahoraN - (rtsN + (leidas - rtsF) * 1e9 / msr)) / 1e9
                            if (atras in 0.0..0.4) p0 -= atras * velUsada
                        }
                        // (8.4 beta 10 · «Grabarme»: lo del micrófono tal cual, en su momento de la canción)
                        if (grabar) { for (i in 0 until k) fl[i] = sh[i] / 32768f; Actuacion.escribe(fl, k, p0) }
                        for (i in 0 until k) fl[i] = sh[i] / 32768f * g
                        oido.oye(fl, k, p0, ecoEn(p0))
                        micFrames += k; sonadas += k
                        // (llega casi nada: se prueba con el micrófono normal; y si aún llega flojo, se sube)
                        if (!cambiado && sonadas > msr * 5 && oido.maxNivel < 0.0008) {
                            cambiado = true
                            val nr = try { abreMic(android.media.MediaRecorder.AudioSource.MIC, msr) } catch (e: Throwable) { null }
                            if (nr != null) {
                                try { r.stop() } catch (ignored: Throwable) { }
                                try { r.release() } catch (ignored: Throwable) { }
                                try { aec?.release() } catch (ignored: Throwable) { }
                                aec = conAec(nr); rec = nr; micModo = "mic"; oido = NovaNota.Oido(msr, j); sonadas = 0
                                Nativo.note("karaoke: el micrófono de voz llega flojo: uso el normal")
                            }
                        } else if (!subida && sonadas > msr * 8 && oido.maxNivel < 0.006) {
                            subida = true
                            val mx = oido.maxNivel
                            ganancia = min(8.0, 0.02 / max(1e-4, mx)).toFloat()
                            oido = NovaNota.Oido(msr, j)
                            Nativo.note("karaoke: el micrófono llega flojo ($mx): lo subo ×$ganancia")
                        }
                    } else {
                        // (pruebas: lo que cantaría alguien que la canta igual que él, sacado de su voz separada)
                        Thread.sleep(20)
                        val fa = falsa ?: continue
                        if (!sonando || esperando) { antes = -1.0; oido.olvida(); continue }
                        val p = pos()
                        if (antes < 0 || p < antes || p - antes > 1.0) { antes = p; continue }
                        val n = ((p - antes) * msr).toInt(); if (n <= 0) continue
                        val o = FloatArray(n)
                        val a0 = (antes * SR).toLong(); val m = ((p - antes) * SR).toInt() + 2
                        val nb = min(fb.size / 2, m)
                        var got = 0
                        if (a0 * 2 + nb * 2 <= fa.length()) { fa.seek(a0 * 2); fa.readFully(fb, 0, nb * 2); got = nb }
                        for (i in 0 until n) {
                            val q = i * SR.toDouble() / msr; val q0 = q.toInt()
                            if (q0 + 1 < got) { val fr = (q - q0).toFloat(); val v0 = ((fb[2 * q0].toInt() and 0xff) or (fb[2 * q0 + 1].toInt() shl 8)).toShort() / 32768f; val v1 = ((fb[2 * q0 + 2].toInt() and 0xff) or (fb[2 * q0 + 3].toInt() shl 8)).toShort() / 32768f; o[i] = v0 + (v1 - v0) * fr }
                        }
                        oido.oye(o, n, p); micFrames += n
                        if (grabar) Actuacion.escribe(o, n, p)
                        antes = p
                    }
                    val now = System.currentTimeMillis()
                    // (8.4 beta 9 · el medidor del micrófono, cada décima)
                    if (oido.teOye) ultVoz = now
                    if (now - ultMed > 100) {
                        ultMed = now
                        val lv = ((20 * log10(max(1e-5, oido.nivel)) + 60) / 50).toFloat().coerceIn(0f, 1f)
                        val oye = now - ultVoz < 400
                        main.post { if (my == ogen) { micNivel = lv; teOye = oye } }
                    }
                    // las notas del cantante, un poco por delante (para dibujarlas), y cómo vas (cada cuarto de segundo)
                    if (now - ult > 250) {
                        ult = now
                        val p = pos()
                        try { ref?.avanza(p + 3.5, hechas) } catch (ignored: Throwable) { }
                        val rf = ref
                        val nvl = nivel
                        val ia = (p / NovaNota.PASO).toInt()
                        // (8.4 beta 9 · lo que llega tarde el micrófono, buscado mientras cantas: cada 4 s, con los últimos 16)
                        if (rf != null && sonando && now - ultRet > 4000) {
                            ultRet = now
                            val L = j.retraso(rf.todas(), ia - 800, ia - 30, 100)
                            if (L >= 0) retraso = L
                        }
                        val v = if (rf != null) j.vivo(rf, ia - retraso, 3.0, tono, retraso, nvl) else -1.0
                        if (guia == "toda" && sonando) conGuia = true
                        main.post { if (my == ogen) vivo = v.toFloat() }
                        // (8.4 beta 9 · nota a nota: las suyas que ya han acabado, juzgadas al momento)
                        if (rf != null && sonando && !esperando) {
                            if (desde < 0 || p < antesP - 0.5 || p > antesP + 2.0) desde = ia
                            antesP = p
                            val hasta = ia - retraso - 14
                            if (hasta > desde + 8) {
                                val all = rf.todas()
                                for (q in NovaNota.trocea(all, desde, hasta)) {
                                    if (q.i1 >= hasta - 1) break
                                    desde = q.i1
                                    val f = j.notaDe(q, all, tono, nvl, retraso)
                                    val vv = if (f.isNaN()) -1 else NovaNota.Juez.vale(f)
                                    main.post { if (my == ogen) nuevaNota(vv) }
                                }
                            }
                            // (canta él y a ti no te oye: 8 s seguidos)
                            val cantaEl = !rf.nota(ia - 10).isNaN()
                            if (now - ultVoz < 600) sinOir = 0.0 else if (cantaEl) sinOir += 0.25
                            val aviso = sinOir >= 8
                            main.post { if (my == ogen && noTeOye != aviso) noTeOye = aviso }
                        }
                    }
                }
            } catch (e: InterruptedException) {
            } catch (e: Throwable) {
                Nativo.note("karaoke: micrófono: ${e.javaClass.simpleName}: ${e.message}")
                main.post { if (my == ogen) { micErr = "No he podido usar el micrófono."; ver++ } }
            } finally {
                try { rec?.stop() } catch (ignored: Throwable) { }
                try { rec?.release() } catch (ignored: Throwable) { }
                try { aec?.release() } catch (ignored: Throwable) { }
                try { falsa?.close() } catch (ignored: Throwable) { }
                if (my == ogen) oyendo = false
            }
        }, "nova-karaoke-oye").start()
    }

    /** 8.4 beta 9 · Abre el micrófono (a sr, mono) con esa fuente, ya grabando. */
    @Suppress("MissingPermission")
    private fun abreMic(fuente: Int, sr: Int): android.media.AudioRecord {
        val min = android.media.AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = android.media.AudioRecord(fuente, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, sr / 5 * 2))
        if (r.state != android.media.AudioRecord.STATE_INITIALIZED) { r.release(); throw IllegalStateException("micrófono sin abrir") }
        r.startRecording()
        return r
    }
    /** El quitador de eco del móvil, si tiene (quita parte de la música que vuelve por el micrófono). */
    private fun conAec(r: android.media.AudioRecord): android.media.audiofx.AcousticEchoCanceler? = try {
        if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) android.media.audiofx.AcousticEchoCanceler.create(r.audioSessionId)?.also { it.enabled = true } else null
    } catch (ignored: Throwable) { null }

    /** Lo fuerte que ha sonado la música en el momento p (s) y un poco antes (lo que aún puede estar llegando al micrófono). */
    private fun ecoEn(p: Double): Double {
        val e = eco; if (e.isEmpty()) return 0.0
        val a = max(0, ((p - 0.4) / NovaNota.PASO).toInt()); val b = min(e.size - 1, ((p + 0.04) / NovaNota.PASO).toInt())
        var m = 0f
        for (k in a..b) if (e[k] > m) m = e[k]
        return m.toDouble()
    }

    /** Si suena por auriculares (con cable, bluetooth o USB): entonces la música no se cuela en el micrófono. */
    private fun hayAuriculares(): Boolean {
        val am = Nativo.act?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET || it.type == 26 /* BLE_HEADSET */
            }
        } catch (e: Throwable) { false }
    }

    /** Una nota suya acabada, juzgada (-1: callabas; si no, NovaNota.FALLO…PERFECTO). */
    private fun nuevaNota(v: Int) {
        if (v < 0) { racha = 0; return }
        val c = vivas.copyOf(); c[v.coerceIn(0, 3)]++; vivas = c
        racha = if (v >= NovaNota.BIEN) racha + 1 else 0
        ultima = v; vez++
    }

    /** El nivel (se recuerda; tu mejor nota es la de ese nivel). */
    fun pickNivel(n: Int) {
        nivel = n.coerceIn(NovaNota.FACIL, NovaNota.DIFICIL); Prefs.set("karaokeNivel", nivel)
        mejor = Prefs.num(claveNota(id, nivel), -1.0).toInt(); record = false; ver++
    }
    fun nivelNombre(n: Int): String = when (n) { NovaNota.FACIL -> "Fácil"; NovaNota.DIFICIL -> "Difícil"; else -> "Normal" }
    /** Dónde se guarda tu mejor nota (la de Normal, donde se guardaba antes de los niveles). */
    fun claveNota(tid: String, n: Int): String = if (n == NovaNota.NORMAL) "karNota:$tid" else "karNota:$tid:$n"
    private fun leeHist(tid: String): List<Pair<Int, Int>> = (Json.list(Prefs.get("karHist:$tid")) ?: emptyList()).mapNotNull { Json.obj(it) }
        .map { Json.d(it["n"]).toInt() to Json.d(it["v"]).toInt() }
    private fun guardaHist(tid: String, n: Int, nv: Int) {
        val l = (Json.list(Prefs.get("karHist:$tid")) ?: emptyList()).mapNotNull { Json.obj(it) }
        val nuevo = listOf<Map<String, Any?>>(mapOf("n" to n, "v" to nv, "t" to System.currentTimeMillis())) + l
        Prefs.set("karHist:$tid", nuevo.take(10))
        hist = leeHist(tid)
    }

    // ---------------------------------------------------------------- 8.4 beta 9 · la letra cuadrada y palabra a palabra
    /** Cuándo canta él, de su voz separada (hasta frames), y con eso, la letra cuadrada (en su hilo). */
    private fun cuadraLetra(fv: File, frames: Long, my: Int, fase: Int) {
        val tid = id
        Thread({
            val db = try { NovaLetra.fuerza(fv, SR, frames) } catch (e: Throwable) { null } ?: return@Thread
            val c = NovaLetra.canta(db)
            main.post { if (my == gen && fase >= cuadrada) { cuadrada = fase; vozDb = db; vozCanta = c; palCache.clear(); if (!micMusica) ref?.setCanta(c); alinea(); ver++ } }
            if (fase == 2) aprende(tid, fv, frames, c)
        }, "nova-karaoke-letra").start()
    }
    /** (9.0) De qué nota a qué nota canta el cantante, la primera vez que está separada entera: para «Tu voz» y para ponerla en tu tono. */
    private fun aprende(tid: String, fv: File, frames: Long, c: BooleanArray) {
        if (micMusica || Canta.rango(tid) != null) return
        try {
            Thread.currentThread().priority = Thread.MIN_PRIORITY
            val t = NovaNota.Referencia(fv).use { it.setCanta(c); it.avanza(frames / SR.toDouble() + 1, frames); Tesitura.de(it.todas()) } ?: return
            main.post { Prefs.set("karRango:$tid", listOf(Math.round(t.lo * 10) / 10.0, Math.round(t.hi * 10) / 10.0)); Canta.refresca() }
        } catch (ignored: Throwable) { }
    }
    /** Mueve la letra entera para que sus versos caigan donde canta (de lo que ya se sabe de su voz). */
    private fun alinea() {
        val db = vozDb ?: return
        if (letra != "sync" || lines0.size < 3) return
        // (la que sacó Nova escuchando ya va con los tiempos de esta canción)
        if (fuenteLetra == "nova") return
        val ls = lines0; val my = gen
        Thread({
            val t = DoubleArray(ls.size) { ls[it].t }; val tx = BooleanArray(ls.size) { ls[it].text.isNotBlank() }
            val d = try { NovaLetra.desfase(t, tx, db, 20.0) } catch (e: Throwable) { 0.0 }
            // 8.4 beta 14 · y luego cada verso en su sitio: donde arranca a cantar (hasta 1,5 s)
            val tm = DoubleArray(t.size) { t[it] + d }
            val v = try { NovaLetra.versos(tm, tx, db, 1.5) } catch (e: Throwable) { tm }
            var mv = 0; for (i in v.indices) if (kotlin.math.abs(v[i] - tm[i]) > 0.15) mv++
            main.post {
                if (my != gen || lines0 !== ls) return@post
                val antes = versosMovidos; val antesD = letraAjuste
                letraAjuste = d; versosAj = v; versosMovidos = mv; aplicaLetra()
                if (d != antesD || mv != antes) Nativo.note("karaoke: letra cuadrada con la canción: ${"%+.1f".format(d)} s y $mv versos movidos uno a uno")
            }
        }, "nova-karaoke-cuadra").start()
    }
    private fun aplicaLetra() {
        val va = versosAj
        lines = if (va != null && va.size == lines0.size) lines0.mapIndexed { i, l -> Letras.Line(va[i] + letraMano, l.text) }
            else { val d = letraAjuste + letraMano; if (d == 0.0) lines0 else lines0.map { Letras.Line(it.t + d, it.text) } }
        palCache.clear(); ver++
    }
    /** Mover tú la letra (s: + más tarde). Se recuerda para esta canción. */
    fun moverLetra(ds: Double) {
        letraMano = Math.round((letraMano + ds) * 10) / 10.0
        Prefs.set("karLetra:$id", letraMano); aplicaLetra()
    }
    /** Las palabras del verso i y cuándo empieza cada una (s). */
    fun palabras(i: Int): Pair<List<String>, DoubleArray>? {
        val l = lines.getOrNull(i) ?: return null
        val w = l.text.split(' ', '\t').filter { it.isNotEmpty() }
        if (w.isEmpty()) return null
        val st = palCache.getOrPut(i) {
            val fin = lines.drop(i + 1).firstOrNull()?.t ?: (l.t + 6)
            NovaLetra.palabras(w.toTypedArray(), l.t, fin, vozCanta)
        }
        return w to st
    }
    /** (9.0) Cuándo empieza cada palabra del verso i (la misma lista mientras no cambie nada), sin partirlo otra vez: se pide en cada fotograma. */
    fun cuando(i: Int): DoubleArray? = palCache[i] ?: palabras(i)?.second

    /** 8.4 beta 14 · Cuándo acaba de cantar el verso i (para iluminar su última palabra entera a tiempo). */
    fun finVerso(i: Int): Double {
        val l = lines.getOrNull(i) ?: return 0.0
        val sig = lines.getOrNull(i + 1)?.t ?: (l.t + 6)
        val tu = cuando(i)?.lastOrNull() ?: (l.t + 0.3)
        return NovaLetra.finVerso(tu, min(sig, l.t + 12.0), vozCanta)
    }
    /** (9.0) La nota del verso i, de lo que acabas de cantar en él (0…100; -1 si no canta nada o aún no se sabe). */
    fun notaVerso(i: Int): Int {
        val rf = ref ?: return -1; val l = lines.getOrNull(i) ?: return -1
        return try { juez.tramo(rf.todas(), (l.t / NovaNota.PASO).toInt(), (finVerso(i) / NovaNota.PASO).toInt(), tono, nivel, retraso, 2) } catch (e: Throwable) { -1 }
    }

    /** Al acabar la canción: tu nota (en su hilo), y si es tu mejor nota en esta canción. */
    private fun califica() {
        val rf = ref ?: return
        val j = juez; val my = gen; val tid = id; val tn = tono; val guiaEntera = conGuia || guia == "toda"; val nv = nivel; val ls = lines
        // (el micrófono, cerrado: ya no hace falta hasta que vuelvas a cantar)
        ogen++; oyendo = false
        calificando = true; ver++
        Thread({
            var mm: Pair<Pair<Int, Int>?, Pair<Int, Int>?> = null to null; var voz: MiVoz? = null
            val r = try {
                rf.avanza(dur + 1, hechas); val all = rf.todas()
                val res = j.puntua(all, 0, all.size, tn, nv)
                // 8.4 beta 14 · cada verso con su nota: tu mejor momento y el que más te costó
                if (res.nota >= 0) {
                    val L = (res.retrasoMs / 20).coerceIn(0, 25); mm = momentos(ls, all, j, tn, nv, L)
                    // (9.0 · y hasta dónde llega tu voz, con lo que has cantado de verdad: con la voz guía entera, el micrófono la oye a ella)
                    if (!guiaEntera && !micMusica) voz = Canta.miVoz().con(FloatArray(all.size) { j.tu(it + L) }, all, tn)
                }
                res
            } catch (e: Throwable) { Nativo.note("karaoke: nota: $e"); null }
            main.post {
                if (my != gen) return@post
                calificando = false
                if (r != null) {
                    resultado = r; mejorMomento = mm.first; peorMomento = mm.second
                    if (r.nota >= 0) retraso = (r.retrasoMs / 20).coerceIn(0, 25)
                    record = r.nota >= 0 && !guiaEntera && r.nota > mejor && nv == nivel
                    if (record) { mejor = r.nota; Prefs.set(claveNota(tid, nv), r.nota) }
                    if (r.nota >= 0 && !guiaEntera) guardaHist(tid, r.nota, nv)
                    voz?.let { Prefs.set("karVoz", it.guarda()) }
                    if (Canta.enTab) Canta.apunta(r.nota)
                    Canta.refresca()
                    Nativo.note("karaoke: nota ${r.json()} · guía entera $guiaEntera · récord $record · mejor verso ${mm.first} · peor ${mm.second}")
                    // (Nova te la dice, con su voz si la tiene puesta; si no, mueve la boca mientras sale lo que dice)
                    if (r.nota >= 0 && Nova.voiceOn() && !micPrueba) Voz.speak((if (record) "¡Récord! " else "") + "Un ${r.nota}. " + dice(r), "chat")
                    else Mascota.hablaHasta = android.os.SystemClock.uptimeMillis() + 2600
                }
                ver++
            }
        }, "nova-karaoke-nota").start()
    }
    /** (para dibujar) la nota del cantante en la medida i (con el tono puesto) y la tuya (NaN: no canta / callas). */
    fun suya(i: Int): Float { val v = ref?.nota(i) ?: Float.NaN; return if (v.isNaN()) v else v + tono }
    fun tuya(i: Int): Float = juez.tu(i + retraso)
    /** Lo que dice Nova de tu nota. */
    fun dice(r: NovaNota.Resultado): String = when {
        r.nota < 0 -> "No te he oído cantar lo bastante para darte nota. Acércate al móvil y canta con la letra."
        r.afinacion >= 0.7 && r.ritmo < 0.6 -> "Afinas bien, pero entras a destiempo: sigue la letra, que se ilumina al cantar."
        r.nota >= 90 -> "¡Como una estrella! Afinadísimo de principio a fin."
        r.nota >= 75 -> "¡Muy bien! Casi siempre en su nota."
        r.nota >= 55 -> "Bien. Con un poco más de práctica, la bordas."
        r.nota >= 30 -> "Vas cogiéndole el tono. Prueba con «Un poco» de voz guía para seguirle."
        else -> "Esta se te resiste. Prueba a cambiar el tono (− o +) para que vaya con tu voz."
    }

    /** 8.4 beta 14 · La nota de cada verso (de lo que cantaste en él): el mejor y el que más te costó (con 2 notas suyas o más). */
    private fun momentos(ls: List<Letras.Line>, all: FloatArray, j: NovaNota.Juez, tn: Int, nv: Int, L: Int): Pair<Pair<Int, Int>?, Pair<Int, Int>?> {
        var best: Pair<Int, Int>? = null; var worst: Pair<Int, Int>? = null
        for (i in ls.indices) {
            val l = ls[i]; if (l.text.isBlank()) continue
            val sig = ls.getOrNull(i + 1)?.t ?: (l.t + 6)
            val i0 = (l.t / NovaNota.PASO).toInt(); val i1 = (min(sig, l.t + 12) / NovaNota.PASO).toInt()
            val n = j.tramo(all, i0, i1, tn, nv, L, 2)
            if (n < 0) continue
            if (best == null || n > best.second) best = i to n
            if (worst == null || n < worst.second) worst = i to n
        }
        if (best != null && worst != null && (best.first == worst.first || worst.second >= best.second - 5)) worst = null
        return best to worst
    }
    /** 8.4 beta 14 · Escuchar tu mejor momento en tu actuación (con «Grabarme»). */
    fun escuchaMomento() {
        val m = mejorMomento ?: return
        val l = lines.getOrNull(m.first) ?: return
        val sig = lines.getOrNull(m.first + 1)?.t ?: (l.t + 6)
        Actuacion.escuchaTrozo(max(0.0, l.t - 0.6), min(sig, l.t + 12) + 0.6)
    }

    // ---------------------------------------------------------------- 8.4 beta 14 · el modo práctica
    /** El verso que suena en p (o el último que sonó; -1 si aún ninguno), con 0,15 s de adelanto, como la letra. */
    fun versoAhora(p: Double = pos()): Int {
        val ls = lines; var lo = 0; var hi = ls.size - 1; var i = -1
        while (lo <= hi) { val m = (lo + hi) / 2; if (ls[m].t <= p + 0.15) { i = m; lo = m + 1 } else hi = m - 1 }
        return i
    }
    /** El verso con letra más cerca de i, hacia d (+1 adelante, -1 atrás); -1 si no hay. */
    private fun conTexto(i: Int, d: Int): Int {
        val ls = lines; var k = i
        while (k in ls.indices && ls[k].text.isBlank()) k += d
        return if (k in ls.indices) k else -1
    }
    /**
     * 8.4 beta 14 · Si ahora es un rato largo sin cantar (la intro de 3 s o más, o 4,5 s o más entre un verso y el siguiente):
     * cuánto falta (s) para que entre la voz; -1 si no (se canta, no hay letra con tiempos o ya no viene más letra).
     */
    fun hueco(p: Double): Double {
        if (letra != "sync" || lines.isEmpty()) return -1.0
        val i = versoAhora(p)
        val sig = conTexto(i + 1, 1)
        if (sig < 0) return -1.0
        val ant = if (i >= 0) conTexto(i, -1) else -1
        val desde = if (ant < 0) 0.0 else finVerso(ant)
        val hasta = lines[sig].t
        if (hasta - desde < (if (ant < 0) 3.0 else 4.5)) return -1.0
        val ahora = p + 0.15
        if (ahora < desde + 0.4 || ahora >= hasta) return -1.0
        return hasta - ahora
    }
    /**
     * 8.4 beta 14 · El verso que va en medio de la letra (la entrada, antes del primero, es el 0; el verso i, el i + 1): el de
     * ahora (un poco antes de que empiece, para que llegue a tiempo) o, en un rato sin voz, el que viene.
     */
    fun focoLetra(p: Double): Int {
        if (hueco(p) >= 0) { val s = conTexto(versoAhora(p) + 1, 1); if (s >= 0) return s + 1 }
        return versoAhora(p + 0.25) + 1
    }
    /** 8.4 beta 14 · Si vas en su nota (1), por encima (2: baja un poco) o por debajo (3: sube), con lo último que has cantado con él; 0 si no se sabe. */
    fun afina(p: Double): Int {
        val ahora = (p / NovaNota.PASO).toInt()
        val difs = ArrayList<Float>()
        for (i in ahora - 45 until ahora - 8) {
            val a = suya(i); val u = tuya(i)
            if (a.isNaN() || u.isNaN()) continue
            var d = u - a; d -= 12f * Math.round(d / 12f)
            if (kotlin.math.abs(d) <= 2.5f) difs += d
        }
        if (difs.size < 10) return 0
        difs.sort()
        val med = difs[difs.size / 2]
        val tol = when (nivel) { NovaNota.FACIL -> 0.6f; NovaNota.DIFICIL -> 0.25f; else -> 0.4f }
        return when { kotlin.math.abs(med) <= tol -> 1; med > 0 -> 2; else -> 3 }
    }
    /** Practicar el verso i (si no se dice, el de ahora): se repite una y otra vez, con su nota en cada vuelta. */
    fun practicar(i: Int = -1) {
        if (letra != "sync" || lines.isEmpty()) { Nativo.toast("Para practicar hace falta la letra con tiempos"); return }
        if (fuente == null) return
        var k = if (i >= 0) i else max(0, versoAhora())
        k = conTexto(k, 1).takeIf { it >= 0 } ?: conTexto(k, -1)
        if (k < 0) return
        pA = k; pB = k; practica = true; vueltas = 0; notaVuelta = -1; mejorVuelta = -1; opciones = false
        if (Actuacion.grabando()) Actuacion.descarta()
        empieza(tramo().first)
        main.removeCallbacks(bucle); main.postDelayed(bucle, 100)
        Mascota.haz(1)
        ver++
    }
    /** Dejar de practicar: sigue la canción desde donde iba, a su velocidad. */
    fun salirPractica() {
        if (!practica) return
        practica = false; main.removeCallbacks(bucle)
        val p = pos()
        if (velocidad != 1f) { velocidad = 1f; fuente?.setVelocidad(1.0) }
        if (empezado && !acabado) { val was = sonando; empieza(p); if (!was) sonando = false }
        ver++
    }
    /** Otro verso para practicar (d: -1 el de antes, +1 el siguiente), con los mismos versos de largo. */
    fun moverPractica(d: Int) {
        if (!practica) return
        val a = conTexto(pA + d, d); if (a < 0) return
        val n = pB - pA
        var b = a
        while (b - a < n) { val x = conTexto(b + 1, 1); if (x < 0) break; b = x }
        pA = a; pB = b; vueltas = 0; notaVuelta = -1; mejorVuelta = -1
        empieza(tramo().first); ver++
    }
    /** Un verso más (d = +1) o uno menos (d = -1) en lo que repites. */
    fun alargarPractica(d: Int) {
        if (!practica) return
        if (d > 0) { if (pB - pA >= 6) return; val x = conTexto(pB + 1, 1); if (x < 0) return; pB = x }
        else { if (pB == pA) return; var x = conTexto(pB - 1, -1); if (x < pA) x = pA; pB = x }
        vueltas = 0; notaVuelta = -1; mejorVuelta = -1; ver++
    }
    /** La velocidad: 1 (la de la canción), 0,9, 0,8 o 0,7 (más lenta, en el mismo tono). */
    fun pickVelocidad(v: Float) {
        val nv = v.coerceIn(0.5f, 1f)
        if (nv == velocidad) return
        velocidad = nv; fuente?.setVelocidad(nv.toDouble())
        if (empezado && !acabado) { val was = sonando; empieza(pos()); if (!was) sonando = false }
        ver++
    }
    /** Lo que se repite (s): desde un poco antes del primer verso hasta que acaba de cantar el último. */
    fun tramo(): Pair<Double, Double> {
        val ls = lines
        val a = ls.getOrNull(pA)?.t ?: return 0.0 to 0.0
        val b0 = ls.getOrNull(pB) ?: return 0.0 to 0.0
        return max(0.0, a - 1.6) to min(max(1.0, dur - 0.3), max(finVerso(pB) + 0.45, b0.t + 0.8))
    }
    private val bucle = object : Runnable {
        override fun run() {
            if (!practica) return
            val (a, b) = tramo()
            if (b > a) {
                if (acabado) empieza(a)
                else if (sonando && !esperando && pos() >= b) { cierraVuelta(a, b); empieza(a) }
            }
            main.postDelayed(this, 40)
        }
    }
    /** Una vuelta de la práctica, acabada: su nota (con nota) y, para la siguiente, de cero. */
    private fun cierraVuelta(a: Double, b: Double) {
        vueltas++
        val rf = ref
        if (nota && rf != null) {
            val i0 = (a / NovaNota.PASO).toInt(); val i1 = (b / NovaNota.PASO).toInt()
            val n = try { juez.tramo(rf.todas(), i0, i1, tono, nivel, retraso, 1) } catch (e: Throwable) { -1 }
            notaVuelta = n
            if (n > mejorVuelta) { if (mejorVuelta >= 0 && n >= 0) Mascota.haz(3); mejorVuelta = n }
            juez.borra(i0, i1 + 40)
        }
        ver++
    }

    /** 8.4 beta 14 · La pantalla a lo ancho (la letra, gigante), o como estaba. */
    fun girar(on: Boolean) {
        val a = Nativo.act ?: return
        try {
            if (on && !girada) { orientAntes = a.requestedOrientation; a.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE; girada = true }
            else if (!on && girada) { a.requestedOrientation = orientAntes; girada = false }
        } catch (e: Throwable) { Nativo.note("karaoke: girar: ${e.message}") }
        ver++
    }
    /** «Atrás» con el karaoke abierto: primero cierra las opciones; luego deja la práctica; si no, se cierra (false). */
    fun atras(): Boolean {
        if (opciones) { opciones = false; return true }
        if (practica) { salirPractica(); return true }
        return false
    }

    // ---------------------------------------------------------------- el foco del sonido (una llamada, otra app)
    private val alCambiar = AudioManager.OnAudioFocusChangeListener { c ->
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.post { if (sonando) { sonando = false; ver++ } }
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

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "karaokeAbrir" -> { val t = Lib.byId(o.optString("id")) ?: Player.current(); if (t != null) open(t) }
            "karaokePlay" -> playPause()
            "karaokeSeek" -> seek(o.optDouble("s", 0.0))
            "karaokeGuia" -> pickGuia(o.optString("g", "no"))
            "karaokeTono" -> pickTono(o.optInt("t", 0))
            "karaokeNivel" -> pickNivel(o.optInt("n", NovaNota.NORMAL))
            "karaokeLetraMover" -> moverLetra(o.optDouble("s", 0.0))
            "karaokeNota" -> { if (o.has("prueba")) { micPrueba = o.opt("prueba") == true || o.optString("prueba") == "musica"; micMusica = o.optString("prueba") == "musica" }; pickNota(o.optBoolean("on", true)) }
            "karaokeSacarLetra" -> sacaLetra()
            "karaokeGrabar" -> { if (o.has("prueba")) { micPrueba = o.opt("prueba") == true || o.optString("prueba") == "musica"; micMusica = o.optString("prueba") == "musica" }; pickGrabar(o.optBoolean("on", true)) }
            "karaokeCerrar" -> Ventanas.close("karaoke")
            "karaokeBorrar" -> { parar(); dir().deleteRecursively() }
            // 8.4 beta 14 · karaoke 3.0
            "karaokeOpciones" -> opciones = o.optBoolean("on", !opciones)
            "karaokePracticar" -> practicar(o.optInt("i", -1))
            "karaokePracticaSalir" -> salirPractica()
            "karaokePracticaMover" -> moverPractica(o.optInt("d", 1))
            "karaokePracticaAlargar" -> alargarPractica(o.optInt("d", 1))
            "karaokeVelocidad" -> pickVelocidad(o.optDouble("v", 1.0).toFloat())
            "karaokeGirar" -> girar(o.optBoolean("on", !girada))
            "karaokeMomento" -> escuchaMomento()
            // (las canciones del emulador no traen letra: una con tiempos, guardada como si la hubieras pegado en «Editar»)
            "karaokeLetraPrueba" -> { val t = Lib.byId(o.optString("id", id)) ?: Lib.byId(id); if (t != null) Letras.save(t.id, o.optString("lrc")) }
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject = JSONObject().put("id", id).put("estado", estado).put("err", err).put("prog", prog.toDouble()).put("sonando", sonando)
        .put("esperando", esperando).put("acabado", acabado).put("empezado", empezado).put("guia", guia).put("tono", tono).put("dur", dur)
        .put("pos", pos()).put("maxPos", maxPos).put("hechas", hechas / SR.toDouble()).put("letra", letra).put("lineas", lines.size)
        .put("deCache", deCache).put("sepMs", sepMs).put("sepSecs", sepSecs).put("abierta", "karaoke" in Ventanas.stack)
        .put("guardadas", dir().listFiles()?.count { File(it, "ok.json").isFile } ?: 0)
        .put("nota", JSONObject().put("on", nota).put("oyendo", oyendo).put("vivo", vivo.toDouble()).put("mejor", mejor).put("record", record).put("calificando", calificando)
            .put("err", micErr).put("conGuia", conGuia).put("micSecs", micFrames / 16000.0).put("medidas", ref?.hechas() ?: 0)
            .put("resultado", resultado?.let { JSONObject(it.json()) } ?: JSONObject())
            .put("nivel", nivel).put("micModo", micModo).put("ganancia", ganancia.toDouble()).put("micNivel", micNivel.toDouble()).put("teOye", teOye)
            .put("noTeOye", noTeOye).put("auriculares", auriculares).put("retraso", retraso).put("racha", racha).put("hist", hist.size)
            .put("vivas", JSONObject().put("perfectas", vivas[3]).put("buenas", vivas[2]).put("casi", vivas[1]).put("falladas", vivas[0])))
        .put("letraAjuste", letraAjuste).put("letraMano", letraMano).put("vozMedidas", vozCanta?.size ?: 0)
        .put("fuenteLetra", fuenteLetra).put("whisper", LetraNova.natInfo()).put("grabar", grabar).put("actuacion", Actuacion.natInfo())
        .put("v3", JSONObject().put("opciones", opciones).put("versosMovidos", versosMovidos).put("girada", girada).put("encendida", encendida)
            .put("conHora", conHora).put("golpes", ng).put("cuenta", cuentaVista).put("cuentas", cuentas).put("verso", versoAhora())
            .put("hueco", pos().let { p -> Math.round(hueco(p) * 100) / 100.0 }).put("foco", focoLetra(pos()))
            .put("tiempos", org.json.JSONArray(lines.map { Math.round(it.t * 100) / 100.0 }))
            .put("mejorMomento", mejorMomento?.let { JSONObject().put("verso", it.first).put("nota", it.second) } ?: JSONObject())
            .put("peorMomento", peorMomento?.let { JSONObject().put("verso", it.first).put("nota", it.second) } ?: JSONObject())
            .put("practica", JSONObject().put("on", practica).put("a", pA).put("b", pB).put("vel", velocidad.toDouble()).put("vueltas", vueltas)
                .put("nota", notaVuelta).put("mejor", mejorVuelta).put("desde", tramo().first).put("hasta", tramo().second)))
}

internal const val I_KARAOKE = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM19 11a7 7 0 0 1-14 0M12 18v3M8 21h8"
private const val K_PLAY = "M7 4.5v15l13-7.5z"
private const val K_PAUSE = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"
private const val K_OPCIONES = "M4 7h9M17 7h3M15 5v4M4 17h3M11 17h9M9 15v4"
private const val K_CERRAR = "M6 6l12 12M18 6L6 18"
private const val K_VOZ = "M12 4v16M8 8v8M16 8v8M4 11v2M20 11v2"
private const val K_REPETIR = "M17 3l3 3-3 3M4 11V9a3 3 0 0 1 3-3h13M7 21l-3-3 3-3M20 13v2a3 3 0 0 1-3 3H4"
private const val K_SEGUIR = "M5 12h14M13 6l6 6-6 6"

private fun fmtK(s: Double): String { if (s.isNaN() || s <= 0) return "0:00"; val r = Math.round(s); return (r / 60).toString() + ":" + (r % 60).toString().padStart(2, '0') }

// ================================================================ la ventana
/**
 * 8.4 beta 14 · Karaoke 3.0: la letra manda. Arriba, la canción y «Opciones»; con nota, una franja fina con sus notas que
 * llegan y tu voz; en medio, la letra en grande (el verso de ahora se llena de color palabra a palabra y los demás suben y
 * entran); abajo, el tiempo, la voz guía, cantar y practicar, con Nova bailando al ritmo. En los ratos sin voz sale Nova y
 * cuenta 3-2-1; al acabar, Nova te da tu nota. Lo demás, en el panel de opciones. A lo ancho, la letra gigante y Nova al lado.
 * Mientras está abierto, la pantalla no se apaga.
 */
@Composable
internal fun KaraokeWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Karaoke.ver
    @Suppress("UNUSED_VARIABLE") val vv = Voces.ver
    val t = Lib.byId(Karaoke.id)
    // (el separador recién bajado: a separar)
    LaunchedEffect(Voces.state) { if (Voces.state == "lista" && Karaoke.estado == "modelo") Karaoke.sigue() }
    // (8.4 beta 10 · la letra que esperaba al oído de Nova o a la voz separada: a sacarla)
    LaunchedEffect(LetraNova.modelo, LetraNova.estado, Karaoke.estado) { Karaoke.sigueLetra() }
    // (la pantalla, siempre encendida mientras el karaoke está abierto: cantando no se toca el móvil)
    val vista = LocalView.current
    DisposableEffect(vista) {
        vista.keepScreenOn = true; Karaoke.encendida = true
        onDispose { vista.keepScreenOn = false; Karaoke.encendida = false }
    }
    // por dónde va (cada fotograma): se lee al dibujar, así no se rehace toda la pantalla en cada fotograma
    val ps = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(Unit) { while (true) { withFrameNanos { }; ps.doubleValue = Karaoke.pos() } }
    val pos: () -> Double = remember { { ps.doubleValue } }
    // un rato sin voz (la intro, o entre versos): sale Nova; en sus 3 últimos segundos, la cuenta
    val enHueco by remember { derivedStateOf { Karaoke.hueco(ps.doubleValue) >= 0.0 } }
    val cuenta by remember { derivedStateOf { val f = Karaoke.hueco(ps.doubleValue); if (f in 0.0..3.0) ceil(f).toInt().coerceIn(1, 3) else 0 } }
    LaunchedEffect(cuenta) {
        Karaoke.cuentaVista = cuenta
        if (cuenta == 3 && Karaoke.sonando) { Karaoke.cuentas++; if (Mascota.on()) Mascota.haz(1) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF06050B)).pointerInput(Unit) { detectTapGestures { } }.semantics { contentDescription = "Karaoke" }) {
        val ancho = maxWidth > maxHeight && maxWidth >= 560.dp
        val altoMax = maxHeight
        KaraokeFondo(t, maxWidth.value, maxHeight.value)
        KaraokeLuz(sk, pos)
        val conNova = Mascota.on()
        val final = Karaoke.acabado && Karaoke.nota && (Karaoke.calificando || Karaoke.resultado != null)
        val cantando = Karaoke.nota && !Karaoke.acabado && (Karaoke.sonando || Karaoke.maxPos > 0.0)
        val separandoIni = !Karaoke.sonando && !Karaoke.acabado && Karaoke.estado == "separando" && Karaoke.maxPos <= 0.0
        val lado = if (ancho) 22.dp else 16.dp
        Column(Modifier.fillMaxSize().padding(start = lado, end = lado, top = max(12f, Nativo.topInset() + 6f).dp, bottom = max(12f, Bar.inset.toFloat() + 6f).dp),
            verticalArrangement = Arrangement.spacedBy(if (ancho) 6.dp else 10.dp)) {
            KaraokeCabecera(sk, t)
            // (con nota, mientras cantas: una franja fina con sus notas que llegan y tu voz)
            if (cantando) KaraokeAfina(sk, pos, ancho)
            Row(Modifier.fillMaxWidth().weight(1f)) {
                // (a lo ancho: Nova a un lado, bailando, y en los ratos sin voz, la cuenta encima)
                if (ancho && conNova && !final) KaraokeNovaLado(sk, cuenta, Modifier.width(150.dp).fillMaxHeight())
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    when {
                        Karaoke.estado == "modelo" -> KaraokeModelo(sk)
                        Karaoke.estado == "error" -> KaraokeAviso(sk, Karaoke.err, "Reintentar") { val tt = Lib.byId(Karaoke.id); if (tt != null) Karaoke.open(tt) }
                        separandoIni -> KaraokeSeparando(sk, conNova && !ancho)
                        // (al acabar, con nota: Nova te da tu nota)
                        final -> KaraokeNotaFinal(sk, ancho)
                        else -> KaraokeLetra(sk, pos, ancho, enHueco, cuenta, conNova && !ancho)
                    }
                }
            }
            // (8.4 beta 10 · al acabar, con «Grabarme»: tu actuación; con nota va con tu nota)
            if (!final && Karaoke.acabado && Actuacion.estado != "" && Actuacion.estado != "grabando") KaraokeToma(sk)
            if (Karaoke.practica && !final) KaraokePractica(sk)
            if (Karaoke.estado == "separando" && Karaoke.maxPos > 0.0)
                T(if (Karaoke.esperando) "Esperando a ${Nova.name()}: aún le está quitando la voz a lo que viene…" else "${Nova.name()} sigue quitándole la voz: ${(Karaoke.prog * 100).roundToInt()} %",
                    12f * sk.tk, Color.White.copy(alpha = .6f), Modifier.fillMaxWidth(), align = TextAlign.Center, maxLines = 1)
            if (Karaoke.micErr.isNotEmpty()) T(Karaoke.micErr, 12.5f * sk.tk, p.bad, lh = 1.3f, maxLines = 2)
            KaraokeAbajo(sk, pos, ancho, conNova && !ancho && !enHueco && !final && !separandoIni)
        }
        // las opciones: un panel que sube desde abajo
        KaraokeOpciones(sk, altoMax * 0.88f)
    }
}

/** La portada, muy desenfocada y oscura (o la luz de la app, sin portada). */
@Composable
private fun KaraokeFondo(t: Track?, wDp: Float, hDp: Float) {
    val p = rememberSkin().pal
    val dens = LocalDensity.current.density
    val has = t != null && (t.cover != null || t.thumb != null)
    val big = if (t != null && has) UiState.covers[t.id + "|L"] else null
    if (t != null && has && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    val soft = if (big != null) remember(big, wDp, hDp) { blurredCover(t!!.id + "|karaoke", big, (wDp + 120) * dens, (hDp + 120) * dens, 50f * dens) } else null
    val cm = remember { val m = ColorMatrix(); m.setToSaturation(1.3f); val b = .38f; m.timesAssign(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))); m }
    if (soft != null) Image(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = ColorFilter.colorMatrix(cm))
    else Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(p.accent.copy(alpha = .35f), Color.Transparent), center = Offset(wDp * dens * .2f, hDp * dens * .15f), radius = wDp * dens)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .25f), Color.Black.copy(alpha = .55f)))))
}

/** 8.4 beta 14 · Una luz del color de la app detrás de la letra, que late con los golpes de lo que suena. */
@Composable
private fun KaraokeLuz(sk: Skin, pos: () -> Double) {
    val p = sk.pal
    val lento = remember { Nativo.lite() }
    Canvas(Modifier.fillMaxSize()) {
        pos()
        val g = if (lento) 0f else max(0f, Karaoke.golpe())
        val c = Offset(size.width / 2f, size.height * 0.38f)
        val r = max(size.width, size.height) * (0.6f + 0.05f * g)
        drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = .11f + .11f * g), Color.Transparent), center = c, radius = r), radius = r, center = c)
    }
}

/** 8.4 beta 14 · Arriba: la canción (y si practicas, a qué velocidad o en qué tono), «Opciones» y cerrar. */
@Composable
private fun KaraokeCabecera(sk: Skin, t: Track?) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(p.grad), contentAlignment = Alignment.Center) { Ico(I_KARAOKE, 18f, p.onAccent, sw = 2.1f) }
        Column(Modifier.weight(1f)) {
            T(t?.title ?: "Karaoke", 16.5f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, maxLines = 1)
            val partes = ArrayList<String>()
            if (t != null && t.artist.isNotEmpty()) partes += t.artist
            if (Karaoke.practica) partes += "Practicando"
            if (Karaoke.velocidad < 0.99f) partes += "al ${(Karaoke.velocidad * 100).roundToInt()} %"
            if (Karaoke.tono != 0) partes += "tono ${if (Karaoke.tono > 0) "+" else ""}${Karaoke.tono}"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Karaoke.grabar && Actuacion.estado == "grabando" && Karaoke.sonando) T("● REC", 11.5f * sk.tk, Color(0xFFFF6B6B), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                T(if (partes.isEmpty()) "Karaoke" else partes.joinToString(" · "), 12.5f * sk.tk, Color.White.copy(alpha = .62f), maxLines = 1)
            }
        }
        Box(Modifier.spot("kar-opciones")) { HBtn("Opciones", sk, kind = 1, icon = K_OPCIONES, iconSize = 16f, on = Karaoke.opciones) { Karaoke.opciones = !Karaoke.opciones } }
        Box(Modifier.press(0.9f) { Ventanas.close("karaoke") }.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = .1f)).spot("kar-cerrar")
            .semantics { contentDescription = "Cerrar" }, contentAlignment = Alignment.Center) { Ico(K_CERRAR, 17f, Color.White.copy(alpha = .85f), sw = 2.2f) }
    }
}

@Composable
private fun KaraokeModelo(sk: Skin) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .45f)).padding(18.dp).spot("kar-modelo"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T("Para quitarle la voz a la canción", 18f * sk.tk, Color.White, weight = FontWeight.Bold)
        T("${Nova.name()} necesita su separador de voces: se descarga una vez (${Voces.MB} MB, mejor con wifi) y funciona sin internet. Es el mismo de los remix.",
            14f * sk.tk, Color.White.copy(alpha = .75f))
        when (Voces.state) {
            "bajando", "comprobando" -> {
                Barra(Voces.prog, p.grad)
                T(if (Voces.state == "comprobando") "Comprobando que está entero…" else "Descargando: ${(Voces.prog * 100).roundToInt()} %", 13f * sk.tk, Color.White.copy(alpha = .7f))
            }
            else -> {
                if (Voces.err.isNotEmpty()) T(Voces.err, 13f * sk.tk, p.bad)
                Box(Modifier.spot("kar-bajar")) { HBtn("Descargar (${Voces.MB} MB)", sk, primary = true) { Voces.download() } }
            }
        }
    }
}

@Composable
private fun KaraokeAviso(sk: Skin, text: String, btn: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .45f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        T(text, 16f * sk.tk, Color.White, weight = FontWeight.Bold)
        HBtn(btn, sk, primary = true, onClick = onClick)
    }
}

/** Mientras le quita la voz por primera vez (8.4 beta 14 · con Nova pensando). */
@Composable
private fun KaraokeSeparando(sk: Skin, conNova: Boolean) {
    val p = sk.pal
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).spot("kar-separando"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (conNova) NovaMascota(156.dp, Modifier.spot("kar-nova-piensa"), claro = false) else EqBarras(sk)
        T("${Nova.name()} le está quitando la voz…", 21f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, align = TextAlign.Center)
        Barra(Karaoke.prog, p.grad, Modifier.width(260.dp))
        T("${(Karaoke.prog * 100).roundToInt()} % · Empieza a sonar en cuanto pueda. La próxima vez con esta canción, al momento.",
            13.5f * sk.tk, Color.White.copy(alpha = .7f), align = TextAlign.Center)
    }
}

@Composable
private fun Barra(f: Float, brush: Brush, modifier: Modifier = Modifier.fillMaxWidth()) {
    Box(modifier.height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .16f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp)).background(brush))
    }
}

/**
 * La letra (8.4 beta 14 · karaoke 3.0): la que corre, grande, con el verso de ahora en medio; sin tiempos, la letra entera
 * que avanza sola; sin letra, «Sacar la letra escuchando». [nova]: en los ratos sin voz, Nova sale encima del verso que viene.
 */
@Composable
private fun KaraokeLetra(sk: Skin, pos: () -> Double, ancho: Boolean, enHueco: Boolean, cuenta: Int, nova: Boolean) {
    when (Karaoke.letra) {
        "buscando" -> T("Buscando la letra…", 16f * sk.tk, Color.White.copy(alpha = .6f), align = TextAlign.Center)
        "none" -> Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("♪", 46f, Color.White.copy(alpha = .8f))
            T("No tengo la letra de esta canción.", 18f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center)
            // 8.4 beta 10 · que la saque Nova escuchando
            KaraokeSacar(sk, false)
        }
        "plain" -> {
            // (sin tiempos: avanza sola, al paso de la canción)
            val sc = rememberScrollState()
            val seg by remember { derivedStateOf { pos().toInt() } }
            LaunchedEffect(seg) { val f = (seg / max(1.0, Karaoke.dur)).coerceIn(0.0, 1.0); sc.animateScrollTo((sc.maxValue * f).roundToInt()) }
            Column(Modifier.fillMaxSize().verticalScroll(sc), horizontalAlignment = Alignment.CenterHorizontally) {
                T("Esta letra no lleva tiempos: avanza sola, más o menos.", 12.5f * sk.tk, Color.White.copy(alpha = .55f), align = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                KaraokeSacar(sk, true)
                Spacer(Modifier.height(12.dp))
                T(Karaoke.plain, (if (ancho) 26f else 20f) * sk.tk, Color.White, align = TextAlign.Center, lh = 1.6f)
            }
        }
        else -> {
            val rato = animateFloatAsState(if (enHueco) 1f else 0f, tween(if (enHueco) 650 else 420, easing = FastOutSlowInEasing), label = "rato")
            val objetivo by remember { derivedStateOf { Karaoke.focoLetra(pos()) } }
            val conSlot by remember { derivedStateOf { rato.value > 0.002f } }
            KaraokeVersos(sk, pos, ancho, objetivo, { rato.value }, Modifier.spot("kar-letra")) {
                if (enHueco || conSlot) KaraokeNovaRato(sk, cuenta, nova && !ancho, { rato.value })
            }
        }
    }
}

/**
 * 8.4 beta 14 · La letra que corre: el verso de ahora en grande, a algo menos de media altura; los que ya cantaste suben,
 * se encogen y se apagan; los que vienen esperan debajo, más pequeños. Al pasar al siguiente, todo se desliza (con un
 * muelle suave) y el nuevo crece hasta su tamaño. [encima]: lo que sale justo encima del verso que viene (Nova en un rato
 * sin voz; [rato], de 0 a 1, cuánto se ve).
 */
@Composable
private fun KaraokeVersos(sk: Skin, pos: () -> Double, ancho: Boolean, objetivo: Int, rato: () -> Float, modifier: Modifier = Modifier, encima: @Composable () -> Unit) {
    val n = Karaoke.lines.size + 1   // (el 0: la entrada, antes del primer verso)
    val lento = remember { Nativo.lite() }
    val foco = remember { Animatable(objetivo.toFloat()) }
    LaunchedEffect(objetivo) {
        val o = objetivo.toFloat()
        if (lento || abs(o - foco.value) > 3f) foco.snapTo(o)
        else foco.animateTo(o, spring(dampingRatio = 0.86f, stiffness = 140f))
    }
    val fv: () -> Float = remember { { foco.value } }
    val desde = max(0, objetivo - 3); val hasta = min(n - 1, objetivo + 6)
    val fs = if (ancho) 44f else 31f
    val gap = with(LocalDensity.current) { (if (ancho) 12.dp else 18.dp).roundToPx() }
    Layout(
        content = {
            for (k in desde..hasta) key(k) {
                Box(Modifier.fillMaxWidth().graphicsLayer {
                    val d = k - fv()
                    val s = 1f - 0.28f * min(1f, abs(d))
                    scaleX = s; scaleY = s
                    alpha = alfaVerso(d, rato())
                }) { VersoItem(sk, k, pos, fv, fs, lento) }
            }
            Box(Modifier.graphicsLayer { val r = rato(); alpha = r; val s = 0.6f + 0.4f * r; scaleX = s; scaleY = s }) { encima() }
        },
        modifier = modifier.fillMaxSize().clipToBounds()
    ) { ms, c ->
        val w = c.maxWidth; val h = c.maxHeight
        val ni = ms.size - 1
        val pl = Array(ni) { ms[it].measure(Constraints(minWidth = w, maxWidth = w)) }
        val slot = ms[ni].measure(Constraints(maxWidth = w, maxHeight = h))
        val f = foco.value
        val r = rato()
        // cada uno a continuación del anterior, con lo que ocupa a su escala; lo de encima, justo antes del verso que viene
        val esc = FloatArray(ni) { j -> 1f - 0.28f * min(1f, abs((desde + j) - f)) }
        val top = FloatArray(ni)
        var y = 0f; var slotY = 0f
        for (j in 0 until ni) {
            if (desde + j == objetivo) { slotY = y; y += (slot.height + gap) * r }
            top[j] = y
            y += pl[j].height * esc[j] + gap
        }
        // el centro del de ahora (entre dos, mientras pasa de uno a otro), a algo menos de media altura (con Nova, más abajo)
        fun centro(k: Int): Float { val j = (k - desde).coerceIn(0, ni - 1); return top[j] + pl[j].height * esc[j] / 2f }
        val f0 = floor(f).toInt(); val fr = f - f0
        val cy = centro(f0) + (centro(f0 + 1) - centro(f0)) * fr
        val ancla = h * ((if (ancho) 0.46f else 0.40f) + (if (ancho) 0.08f else 0.14f) * r)
        val off = ancla - cy
        layout(w, h) {
            for (j in 0 until ni) {
                val sh = pl[j].height * esc[j]
                pl[j].place(0, (top[j] + off + sh / 2f - pl[j].height / 2f).roundToInt())
            }
            if (r > 0.002f) slot.place((w - slot.width) / 2, (slotY + off + slot.height * r / 2f - slot.height / 2f).roundToInt())
        }
    }
}

/** Lo que se ve un verso según lo lejos que está del de ahora (d: - ya cantado, + por venir); con Nova, los cantados se van. */
private fun alfaVerso(d: Float, rato: Float): Float {
    val a = when {
        d <= -2f -> 0f
        d <= -1f -> 0.40f * (d + 2f)
        d <= 0f -> 0.40f + 0.60f * (d + 1f)
        d <= 1f -> 1f - 0.38f * d
        d <= 2f -> 0.62f - 0.22f * (d - 1f)
        d <= 3f -> 0.40f - 0.16f * (d - 2f)
        else -> max(0f, 0.24f - 0.12f * (d - 3f))
    }
    return if (d < 0f) a * (1f - rato) else a
}

@Composable
private fun VersoItem(sk: Skin, k: Int, pos: () -> Double, fv: () -> Float, fs: Float, lento: Boolean) {
    val l = if (k >= 1) Karaoke.lines.getOrNull(k - 1) else null
    when {
        l == null -> Box(Modifier.fillMaxWidth().height(10.dp))
        l.text.isBlank() -> VersoPausa(k, pos, fv)
        else -> Verso(sk, k - 1, k, l.text, pos, fv, fs, lento)
    }
}

/** Un verso vacío de la letra (un trozo sin voz): tres puntos que respiran. */
@Composable
private fun VersoPausa(k: Int, pos: () -> Double, fv: () -> Float) {
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val t = pos()
        val cerca = 1f - min(1f, abs(k - fv()))
        for (j in 0..2) {
            val ph = (t * 2.2 - j * 0.33).toFloat()
            val a = 0.35f + 0.65f * cerca * (0.5f + 0.5f * sin(ph * 2f * PI.toFloat()))
            drawCircle(Color.White.copy(alpha = a), 4.5.dp.toPx(), Offset(size.width / 2f + (j - 1) * 18.dp.toPx(), size.height / 2f))
        }
    }
}

/** Los destellos de un verso: al acabar cada palabra salen unos pocos; con un «¡Perfecto!», un estallido dorado. */
private class Chispas {
    val x = FloatArray(48); val y = FloatArray(48); val vx = FloatArray(48); val vy = FloatArray(48); val t0 = LongArray(48); val c = IntArray(48); val r = FloatArray(48)
    var n = 0; var hechas = 0; var vez = -1
    fun suelta(px: Float, py: Float, cuantas: Int, fuerza: Float, color: Int, radio: Float, now: Long) {
        repeat(cuantas) {
            val j = n; n = (n + 1) % x.size
            val ang = Math.random() * 2 * PI; val v = fuerza * (0.45f + 0.55f * Math.random().toFloat())
            x[j] = px; y[j] = py; vx[j] = (cos(ang) * v).toFloat(); vy[j] = (sin(ang) * v).toFloat() - fuerza * 0.35f
            t0[j] = now; c[j] = if (color >= 0) color else (Math.random() * 3).toInt(); r[j] = radio * (0.6f + 0.4f * Math.random().toFloat())
        }
    }
    fun dibuja(ds: DrawScope, now: Long, cols: Array<Color>, g: Float) {
        for (j in x.indices) {
            if (t0[j] == 0L) continue
            val a = (now - t0[j]) / 1000f
            if (a > 0.8f) { t0[j] = 0L; continue }
            val al = 1f - a / 0.8f
            ds.drawCircle(cols[c[j] % cols.size].copy(alpha = al), r[j] * (0.5f + 0.5f * al), Offset(x[j] + vx[j] * a, y[j] + vy[j] * a + 0.5f * g * a * a))
        }
    }
}

/**
 * Un verso con letra. Se ve en blanco y, según lo canta, se va llenando de color palabra a palabra (cada palabra, de
 * izquierda a derecha, al ritmo de sus sílabas; la última, hasta que acaba de cantar), con brillo y una lucecita en el
 * borde que avanza. Ya cantado y arriba, vuelve a blanco apagado.
 */
@Composable
private fun Verso(sk: Skin, i: Int, k: Int, texto: String, pos: () -> Double, fv: () -> Float, fs: Float, lento: Boolean) {
    val p = sk.pal
    val dens = LocalDensity.current
    val ws = remember(texto) { texto.split(' ', '\t').filter { it.isNotEmpty() } }
    val txt = remember(ws) { ws.joinToString(" ") }
    val ini = remember(ws) { val a = IntArray(ws.size); var o = 0; for (w in ws.indices) { a[w] = o; o += ws[w].length + 1 }; a }
    val base = style(fs * sk.tk, Color.White, Body, FontWeight.ExtraBold, 1.18f, align = TextAlign.Center)
    val glowPx = with(dens) { 9.dp.toPx() }
    val relleno = remember(base, p.accent, p.accent2) { base.copy(shadow = Shadow(p.accent.copy(alpha = .85f), Offset.Zero, glowPx)).copy(brush = p.grad) }
    val blanco = remember(base) { base.copy(color = Color.White.copy(alpha = .9f)) }
    var lay by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cajas = remember(lay, ini) {
        val L = lay
        if (L == null || L.layoutInput.text.length != txt.length) null
        else Array(ws.size) { w ->
            val s = ini[w]; val e = min(txt.length, s + ws[w].length)
            var r = L.getBoundingBox(s)
            for (ch in s + 1 until e) { val b = L.getBoundingBox(ch); r = Rect(min(r.left, b.left), min(r.top, b.top), max(r.right, b.right), max(r.bottom, b.bottom)) }
            r
        }
    }
    val chispas = remember { Chispas() }
    val cols = remember(p.accent, p.accent2) { arrayOf(p.accent, p.accent2, Color.White, Color(0xFFFFD166)) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        BasicText(txt, Modifier.fillMaxWidth(), style = blanco, onTextLayout = { lay = it })
        BasicText(txt, Modifier.fillMaxWidth().graphicsLayer { alpha = ((k - fv() + 1f) / 0.7f).coerceIn(0f, 1f) }.drawWithContent {
            val cj = cajas ?: return@drawWithContent
            val pw = Karaoke.palabras(i) ?: return@drawWithContent
            val st = pw.second
            if (st.size != cj.size) return@drawWithContent
            val ahora = pos() + 0.15
            val fin = Karaoke.finVerso(i)
            val pad = 12.dp.toPx()
            val path = Path()
            var hay = false; var borde = -1f; var bordeY = 0f; var acabadas = 0
            for (w in st.indices) {
                val a = st[w]
                if (ahora <= a) break
                val b = if (w + 1 < st.size) min(st[w + 1], a + 0.30 * NovaLetra.silabas(ws[w]) + 0.25) else max(a + 0.2, fin)
                val fr = ((ahora - a) / max(0.05, b - a)).toFloat().coerceIn(0f, 1f)
                val r = cj[w]
                val nueva = w == 0 || abs(cj[w - 1].top - r.top) > 1f
                val sigueIgual = w + 1 < cj.size && abs(cj[w + 1].top - r.top) <= 1f
                val x0 = if (nueva) r.left - pad else r.left - 1f
                val x1 = if (fr >= 1f) (if (sigueIgual) cj[w + 1].left - 0.5f else r.right + pad) else r.left + r.width * fr
                path.addRect(Rect(x0, r.top - pad, x1, r.bottom + pad))
                hay = true
                if (fr >= 1f) acabadas++ else { borde = x1; bordeY = r.center.y }
            }
            val enFoco = abs(k - fv()) < 0.5f
            if (hay) clipPath(path) { this@drawWithContent.drawContent() }
            if (lento) return@drawWithContent
            // la lucecita del borde que avanza
            if (enFoco && borde >= 0f) drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .55f), p.accent.copy(alpha = .25f), Color.Transparent), center = Offset(borde, bordeY), radius = 22.dp.toPx()),
                radius = 22.dp.toPx(), center = Offset(borde, bordeY))
            // destellos: al acabar cada palabra y, con un «¡Perfecto!», un estallido dorado
            val now = android.os.SystemClock.uptimeMillis()
            if (acabadas < chispas.hechas) chispas.hechas = acabadas
            if (enFoco && acabadas > chispas.hechas) {
                for (w in chispas.hechas until acabadas) { val r = cj[w]; chispas.suelta(r.right, r.center.y, 5, 90.dp.toPx(), -1, 2.6.dp.toPx(), now) }
            }
            chispas.hechas = acabadas
            val vez = Karaoke.vez
            if (vez != chispas.vez) {
                if (chispas.vez >= 0 && enFoco && Karaoke.ultima == NovaNota.PERFECTO) {
                    val px = if (borde >= 0f) borde else cj.getOrNull(max(0, acabadas - 1))?.right ?: (size.width / 2f)
                    val py = if (borde >= 0f) bordeY else cj.getOrNull(max(0, acabadas - 1))?.center?.y ?: (size.height / 2f)
                    chispas.suelta(px, py, 16, 160.dp.toPx(), 3, 3.4.dp.toPx(), now)
                }
                chispas.vez = vez
            }
            chispas.dibuja(this, now, cols, 260.dp.toPx())
        }, style = relleno)
    }
}

/** 8.4 beta 14 · En un rato sin voz: Nova (bailando) encima del verso que viene y, en los 3 últimos segundos, la cuenta. */
@Composable
private fun KaraokeNovaRato(sk: Skin, cuenta: Int, conNova: Boolean, rato: () -> Float) {
    if (conNova) Box(Modifier.size(172.dp, 150.dp).spot("kar-nova-rato"), contentAlignment = Alignment.Center) {
        NovaMascota(164.dp, Modifier.requiredSize(164.dp), claro = false, activa = { rato() > 0.05f })
        KaraokeCuenta(sk, cuenta, false, Modifier.align(Alignment.TopEnd))
    } else Box(Modifier.height(96.dp).fillMaxWidth().spot("kar-nova-rato"), contentAlignment = Alignment.Center) {
        if (cuenta > 0) KaraokeCuenta(sk, cuenta, true)
        else T("♪", 44f, Color.White.copy(alpha = .75f))
    }
}

/** 8.4 beta 14 · A lo ancho: Nova a un lado, grande y bailando, y la cuenta encima en los ratos sin voz. */
@Composable
private fun KaraokeNovaLado(sk: Skin, cuenta: Int, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val tam = minOf(maxWidth, maxHeight - 56.dp, 176.dp).coerceAtLeast(60.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.height(50.dp), contentAlignment = Alignment.Center) { KaraokeCuenta(sk, cuenta, false) }
            NovaMascota(tam, Modifier.spot("kar-nova-lado"), toque = true, claro = false)
        }
    }
}

/** La cuenta 3-2-1 antes de que entre la voz: cada número salta y deja una onda. */
@Composable
private fun KaraokeCuenta(sk: Skin, cuenta: Int, grande: Boolean, modifier: Modifier = Modifier) {
    val p = sk.pal
    val an = remember { Animatable(0f) }
    LaunchedEffect(cuenta) { if (cuenta > 0) { an.snapTo(0f); an.animateTo(1f, tween(760, easing = FastOutSlowInEasing)) } }
    if (cuenta <= 0) return
    val sz = if (grande) 78.dp else 50.dp
    Box(modifier.size(sz).graphicsLayer { val a = an.value; val s = 1.45f - 0.45f * min(1f, a * 1.7f); scaleX = s; scaleY = s; alpha = min(1f, a * 4f) }
        .drawBehind { val a = an.value; drawCircle(p.accent.copy(alpha = .55f * (1f - a)), radius = size.minDimension / 2f * (1f + a * 0.9f), style = Stroke(2.5.dp.toPx())) }
        .clip(CircleShape).background(p.grad).spot("kar-cuenta"), contentAlignment = Alignment.Center) {
        T("$cuenta", (if (grande) 42f else 26f) * sk.tk, p.onAccent, family = sk.display, weight = FontWeight.Black, maxLines = 1, lh = 1.1f)
    }
}

/** 8.4 beta 10 · Tu actuación, al acabar con «Grabarme»: escucharla y guardarla en tu música. */
@Composable
private fun KaraokeToma(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Actuacion.ver
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .5f)).padding(14.dp).spot("kar-toma"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("TU ACTUACIÓN", 10.5f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, weight = FontWeight.SemiBold, ls = .12f)
        when (Actuacion.estado) {
            "mezclando" -> {
                T("Juntando tu voz con la música…", 15f * sk.tk, Color.White, weight = FontWeight.Bold)
                Barra(Actuacion.prog, p.grad)
            }
            "corta" -> T("Casi no te he oído cantar: no hay grabación. Acerca el micrófono y vuelve a probar.", 13.5f * sk.tk, Color.White.copy(alpha = .75f))
            "error" -> T("No he podido preparar tu grabación.", 13.5f * sk.tk, p.bad)
            else -> {
                val guardada = Actuacion.estado == "guardada"
                T(if (guardada) "Guardada en tu música, en «Mis actuaciones»." else "Tu voz con la música, tal cual (sin eco ni efectos). Guárdala si te gusta: si vuelves a cantar o cierras, se borra.",
                    13f * sk.tk, Color.White.copy(alpha = .75f), lh = 1.3f)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.spot("kar-toma-escuchar")) { HBtn(if (Actuacion.oyendo) "Parar" else "Escuchar", sk, kind = 1) { Actuacion.escucha() } }
                    if (!guardada) Box(Modifier.spot("kar-toma-guardar")) { HBtn("Guardar en mi música", sk, primary = true) { Actuacion.guarda() } }
                }
            }
        }
    }
}

/**
 * 8.4 beta 10 · «Sacar la letra escuchando» (para las que no la tienen o no lleva tiempos): el botón, la descarga del
 * oído de Nova (Whisper, una vez) y cómo va. corto: debajo de una letra sin tiempos (más pequeño).
 */
@Composable
private fun KaraokeSacar(sk: Skin, corto: Boolean) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = LetraNova.ver
    LaunchedEffect(Unit) { LetraNova.ensure() }
    val est = if (LetraNova.para == Karaoke.id) LetraNova.estado else ""
    val gris = Color.White.copy(alpha = .68f)
    Column(Modifier.fillMaxWidth().spot("kar-sacar"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            est == "escuchando" -> {
                EqBarras(sk)
                T("${Nova.name()} está escuchando la letra…", 17f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center)
                Barra(LetraNova.prog, p.grad, Modifier.width(240.dp))
                T("${(LetraNova.prog * 100).roundToInt()} % · Mientras, puedes seguir cantando.", 13f * sk.tk, gris, align = TextAlign.Center)
            }
            est == "esperando" && (LetraNova.modelo == "bajando" || LetraNova.modelo == "comprobando") -> {
                T(if (LetraNova.modelo == "comprobando") "Comprobando que está entero…" else "Descargando el oído de ${Nova.name()}…", 16f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center)
                Barra(LetraNova.bajado, p.grad, Modifier.width(240.dp))
                T("${(LetraNova.bajado * 100).roundToInt()} % de ${LetraNova.MB} MB · Solo la primera vez. Luego, la letra.", 13f * sk.tk, gris, align = TextAlign.Center)
                SmallBtn(sk, "Cancelar", size = 12.5f) { LetraNova.cancelar() }
            }
            est == "esperando" && LetraNova.modelo == "lista" ->
                T("La sacaré escuchando en cuanto acabe de quitarle la voz (${(Karaoke.prog * 100).roundToInt()} %).", 13.5f * sk.tk, gris, align = TextAlign.Center)
            else -> {
                if (est == "nada") T("No he entendido la letra: puede que casi no tenga voz.", 13.5f * sk.tk, gris, align = TextAlign.Center)
                if (est == "error") T("No he podido sacar la letra. Prueba otra vez.", 13.5f * sk.tk, p.bad, align = TextAlign.Center)
                if (LetraNova.errModelo.isNotEmpty()) T(LetraNova.errModelo, 13f * sk.tk, p.bad, align = TextAlign.Center)
                Box(Modifier.spot("kar-sacar-btn")) {
                    if (corto) SmallBtn(sk, "Sacarla con tiempos escuchando", size = 12.5f) { Karaoke.sacaLetra() }
                    else HBtn("Sacar la letra escuchando", sk, primary = true) { Karaoke.sacaLetra() }
                }
                if (!corto) T(if (LetraNova.modelo == "lista") "${Nova.name()} escucha su voz y escribe la letra con sus tiempos (tarda un poco). Luego la puedes corregir."
                    else "${Nova.name()} escucha su voz y escribe la letra con sus tiempos. La primera vez descarga su oído (${LetraNova.MB} MB, mejor con wifi); luego funciona sin internet.",
                    12.5f * sk.tk, Color.White.copy(alpha = .6f), align = TextAlign.Center)
            }
        }
    }
}

/**
 * 8.4 beta 7 · Mientras cantas con nota: sus notas y las tuyas. 8.4 beta 14 · Ahora en una franja fina que no tapa la letra:
 * sus notas llegan por la derecha como pastillas (se encienden si las das), tu voz deja una estela (de color cuando vas en su
 * nota) y, encima, la racha, tu afinación, «¡Perfecto!», «¡Bien!» o «Casi» nota a nota y «Sube» o «Baja» si te vas de su nota.
 */
@Composable
private fun KaraokeAfina(sk: Skin, pos: () -> Double, ancho: Boolean) {
    val p = sk.pal
    val on = p.accent; val off = Color(0xFFFF8A65); val verde = Color(0xFF7CE38B); val ambar = Color(0xFFFFD166)
    val af by remember { derivedStateOf { Karaoke.afina(pos()) } }
    val alPrincipio by remember { derivedStateOf { pos() < 12.0 } }
    val esc = remember { floatArrayOf(Float.NaN, Float.NaN) }
    val alto = if (ancho) 46.dp else 58.dp
    Column(Modifier.fillMaxWidth().spot("kar-afina"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(alto).clip(sk.r(14f)).background(Color.Black.copy(alpha = .30f))) {
            Canvas(Modifier.fillMaxSize()) {
                val now = pos()
                val paso = NovaNota.PASO
                val atras = 1.6; val delante = 3.4; val total = atras + delante
                val w = size.width; val h = size.height
                val xNow = (w * atras / total).toFloat()
                val ia = floor((now - atras) / paso).toInt(); val ib = ceil((now + delante) / paso).toInt()
                val iNow = (now / paso).toInt()
                fun x(i: Int): Float = ((i * paso - (now - atras)) / total * w).toFloat()
                // la escala: de sus notas de alrededor, y se mueve despacio (que no salte)
                var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
                var q = ia - 100
                while (q <= ib + 150) { val m = Karaoke.suya(q); if (!m.isNaN()) { if (m < lo) lo = m; if (m > hi) hi = m }; q += 3 }
                if (lo > hi) { lo = 55f; hi = 67f }
                val mid = (lo + hi) / 2f; val span = max(9f, hi - lo + 3f)
                if (esc[0].isNaN()) { esc[0] = mid; esc[1] = span } else { esc[0] += (mid - esc[0]) * 0.05f; esc[1] += (span - esc[1]) * 0.05f }
                val bajo = esc[0] - esc[1] / 2f; val sp = esc[1]
                val padY = 7.dp.toPx()
                fun y(m: Float): Float = padY + (h - 2f * padY) * (1f - ((m - bajo) / sp).coerceIn(0f, 1f))
                val tol = when (Karaoke.nivel) { NovaNota.FACIL -> 0.9f; NovaNota.DIFICIL -> 0.45f; else -> 0.65f }
                // sus notas: pastillas (las que ya diste, encendidas)
                val gruesa = 6.dp.toPx()
                var a = ia
                while (a <= ib) {
                    val m0 = Karaoke.suya(a)
                    if (m0.isNaN()) { a++; continue }
                    var b = a; var suma = m0; var cu = 1
                    while (b + 1 <= ib + 40) { val m = Karaoke.suya(b + 1); if (m.isNaN() || abs(m - suma / cu) > 0.7f) break; b++; suma += m; cu++ }
                    val m = suma / cu
                    var oidas = 0; var dadas = 0
                    for (i in a..min(b, iNow - 8)) {
                        var u = Karaoke.tuya(i); if (u.isNaN()) continue
                        u += 12f * Math.round((m - u) / 12f)
                        oidas++; if (abs(u - m) <= tol) dadas++
                    }
                    val empezada = x(a) <= xNow
                    val dada = oidas >= 3 && dadas >= 0.55f * oidas
                    val col = when { !empezada -> Color.White.copy(alpha = .40f); dada -> on; else -> Color.White.copy(alpha = .20f) }
                    val yy = y(m); val x0 = x(a) + gruesa / 2f; val x1 = max(x0, x(b + 1) - gruesa / 2f)
                    if (dada) drawLine(on.copy(alpha = .28f), Offset(x0, yy), Offset(x1, yy), strokeWidth = gruesa * 2.3f, cap = StrokeCap.Round)
                    drawLine(col, Offset(x0, yy), Offset(x1, yy), strokeWidth = gruesa, cap = StrokeCap.Round)
                    a = b + 1
                }
                // tu voz: una estela (de color cuando vas en su nota)
                var prev: Offset? = null; var ref = esc[0]; var ult: Offset? = null; var ultBien = false
                for (i in ia..(iNow - 8)) {
                    var u = Karaoke.tuya(i)
                    val s = Karaoke.suya(i)
                    if (!s.isNaN()) ref = s
                    if (u.isNaN()) { prev = null; continue }
                    u += 12f * Math.round((ref - u) / 12f)
                    val bien = !s.isNaN() && abs(u - s) <= tol
                    val pt = Offset(x(i), y(u))
                    val pv = prev
                    if (pv != null) {
                        val c = if (bien) on else off
                        drawLine(c.copy(alpha = .25f), pv, pt, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(c, pv, pt, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    }
                    prev = pt; ult = pt; ultBien = bien
                }
                // ahora: la raya, y tu punto en ella
                drawLine(Color.White.copy(alpha = .45f), Offset(xNow, 0f), Offset(xNow, h), strokeWidth = 1.dp.toPx())
                val u0 = ult
                if (u0 != null && xNow - u0.x < 20.dp.toPx()) {
                    val c = if (ultBien) on else off
                    drawCircle(c.copy(alpha = .3f), 7.dp.toPx(), Offset(xNow, u0.y))
                    drawCircle(Color.White, 3.2.dp.toPx(), Offset(xNow, u0.y))
                }
            }
            // arriba: la racha y tu afinación
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (Karaoke.racha >= 3) {
                    val salto = remember { Animatable(1f) }
                    LaunchedEffect(Karaoke.racha) { salto.snapTo(1.35f); salto.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f)) }
                    // (con su fondo, para que las notas que pasan por arriba no lo tapen)
                    T("Racha ×${Karaoke.racha}", 11.5f * sk.tk, ambar, Modifier.graphicsLayer { scaleX = salto.value; scaleY = salto.value }
                        .clip(CircleShape).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 7.dp, vertical = 1.dp).spot("kar-racha"),
                        family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                val vi = Karaoke.vivo
                T(if (vi < 0) "Canta…" else "${(vi * 100).roundToInt()} %", 11.5f * sk.tk, if (vi >= 0.7f) on else Color.White.copy(alpha = .75f),
                    Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 7.dp, vertical = 1.dp), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
            }
            // nota a nota: «¡Perfecto!», «¡Bien!», «Casi» o «Fallo», que salta en la raya de ahora y se va
            val an = remember { Animatable(1f) }
            val vez = Karaoke.vez
            LaunchedEffect(vez) { if (vez > 0) { an.snapTo(0f); an.animateTo(1f, tween(1100, easing = LinearEasing)) } }
            val a = an.value
            if (vez > 0 && a < 1f) {
                val (txt, col) = when (Karaoke.ultima) {
                    NovaNota.PERFECTO -> "¡Perfecto!" to on; NovaNota.BIEN -> "¡Bien!" to verde; NovaNota.CASI -> "Casi" to ambar; else -> "Fallo" to off
                }
                val sc = if (a < 0.15f) 0.6f + 0.6f * (a / 0.15f) else 1.2f - 0.2f * min(1f, (a - 0.15f) / 0.2f)
                val al = if (a < 0.7f) 1f else (1f - a) / 0.3f
                T(txt, 19f * sk.tk, col, Modifier.align(Alignment.Center).spot("kar-nota-viva").graphicsLayer { scaleX = sc; scaleY = sc; alpha = al; translationY = -a * 10.dp.toPx() },
                    family = sk.display, weight = FontWeight.Black, maxLines = 1)
            }
            // «Sube» o «Baja» (o «¡Afinado!»), abajo a la derecha
            if (af >= 1) {
                val inf = rememberInfiniteTransition(label = "afina")
                val bote by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "bote")
                val afCol by animateColorAsState(if (af == 1) on else off, tween(250), label = "afCol")
                val flecha = if (af == 2) "↓" else if (af == 3) "↑" else ""
                Row(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)).padding(horizontal = 9.dp, vertical = 2.dp).spot("kar-sube-baja"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T(when (af) { 1 -> "¡Afinado!"; 2 -> "Baja un poco"; else -> "Sube un poco" }, 11.5f * sk.tk, afCol, weight = FontWeight.Bold, maxLines = 1)
                    if (flecha.isNotEmpty()) T(flecha, 13f * sk.tk, afCol, Modifier.graphicsLayer { translationY = (if (af == 2) 1f else -1f) * bote * 3.dp.toPx() }, weight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        if (Karaoke.noTeOye) T(if (Karaoke.auriculares) "No te oigo bien: acerca el micrófono a la boca y canta un poco más fuerte."
            else "No te oigo bien: acércate al móvil y canta un poco más fuerte. Con auriculares te oigo mucho mejor.",
            12f * sk.tk, ambar, Modifier.spot("kar-no-te-oye"), lh = 1.3f, maxLines = 2)
        else if (!Karaoke.auriculares && alPrincipio) T("Consejo: con auriculares te oigo mejor.", 11.5f * sk.tk, Color.White.copy(alpha = .55f), maxLines = 1)
    }
}

/**
 * Al acabar, con nota (8.4 beta 14 · Nova te la da): Nova grande, tu nota que sube contando, las estrellas que saltan una a
 * una, lo que te dice en un bocadillo (letra a letra), confeti si lo has bordado, cuántas perfectas, bien, casi y falladas,
 * tu mejor momento (y escucharlo, si te grabaste), practicar el verso que más te costó, tus últimas notas y «Otra vez».
 */
@Composable
private fun KaraokeNotaFinal(sk: Skin, ancho: Boolean) {
    val p = sk.pal
    val r = Karaoke.resultado
    val lento = remember { Nativo.lite() }
    val conNova = Mascota.on()
    if (r == null) {
        Column(Modifier.fillMaxWidth().spot("kar-nota-final"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (conNova && !ancho) NovaMascota(150.dp, Modifier.spot("kar-nova-final"), claro = false) else EqBarras(sk)
            T("${Nova.name()} está calculando tu nota…", 18f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center)
        }
        return
    }
    // la nota sube contando; al llegar, Nova lo celebra (o te anima) y salen las estrellas
    val cuenta = remember(r) { Animatable(0f) }
    var dicha by remember(r) { mutableStateOf(false) }
    LaunchedEffect(r) {
        if (r.nota < 0) { dicha = true; return@LaunchedEffect }
        if (lento) cuenta.snapTo(r.nota.toFloat())
        else { delay(300); cuenta.animateTo(r.nota.toFloat(), tween((700 + r.nota * 10).coerceAtMost(1700), easing = FastOutSlowInEasing)) }
        dicha = true
        if (conNova) Mascota.haz(when { Karaoke.record -> 6; r.nota >= 75 -> 3; r.nota >= 40 -> 4; else -> 1 })
    }
    val frase = Karaoke.dice(r)
    var letras by remember(r) { mutableIntStateOf(0) }
    LaunchedEffect(r, dicha) {
        if (!dicha) return@LaunchedEffect
        if (lento) { letras = frase.length; return@LaunchedEffect }
        while (letras < frase.length) { delay(26); letras++ }
    }
    val bote by animateFloatAsState(if (dicha) 1f else 0.94f, spring(dampingRatio = 0.35f, stiffness = 520f), label = "bote")
    Box(Modifier.fillMaxSize()) {
        if (!lento && dicha && (r.nota >= 75 || Karaoke.record)) KaraokeConfeti(sk, Modifier.matchParentSize())
        val nova: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (conNova) NovaMascota(if (ancho) 172.dp else 156.dp, Modifier.spot("kar-nova-final"), toque = true, claro = false)
                if (letras > 0) Bocadillo(sk, frase, letras, Modifier.widthIn(max = 420.dp))
            }
        }
        val datos: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T("TU NOTA · ${Karaoke.nivelNombre(r.nivel).uppercase()}", 11.2f * sk.tk, Color.White.copy(alpha = .62f), family = Mono, weight = FontWeight.SemiBold, ls = .14f)
                if (r.nota >= 0) {
                    T("${cuenta.value.roundToInt()}", 70f * sk.tk, Color.White, Modifier.graphicsLayer { scaleX = bote; scaleY = bote }, family = sk.display, weight = FontWeight.Black,
                        brush = p.grad, lh = 1.05f, align = TextAlign.Center, num = true)
                    KaraokeEstrellas(sk, ((r.nota + 10) / 20).coerceIn(0, 5), cuenta.value)
                    T("Afinación ${(r.afinacion * 100).roundToInt()} % · Ritmo ${(r.ritmo * 100).roundToInt()} %", 13f * sk.tk, Color.White.copy(alpha = .75f), family = Mono, align = TextAlign.Center)
                    val tot = r.perfectas + r.buenas + r.casi + r.falladas
                    if (tot > 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.spot("kar-nota-notas")) {
                            for ((nn, txt, c) in listOf(Triple(r.perfectas, "¡Perfecto!", p.accent), Triple(r.buenas, "Bien", Color(0xFF7CE38B)), Triple(r.casi, "Casi", Color(0xFFFFD166)), Triple(r.falladas, "Falladas", Color(0xFFFF8A65))))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    T("$nn", 19f * sk.tk, c, weight = FontWeight.Black, maxLines = 1)
                                    T(txt, 11f * sk.tk, Color.White.copy(alpha = .65f), maxLines = 1)
                                }
                        }
                        val partes = ArrayList<String>()
                        if (r.racha >= 2) partes += "mejor racha ${r.racha}"
                        if (r.largas > 0) partes += "notas largas ${r.sostenidas} de ${r.largas}"
                        if (r.vibratos > 0) partes += if (r.vibratos == 1) "1 vibrato" else "${r.vibratos} vibratos"
                        if (partes.isNotEmpty()) T(partes.joinToString(" · ").replaceFirstChar { it.uppercase() }, 12.5f * sk.tk, Color.White.copy(alpha = .7f), align = TextAlign.Center)
                        if (r.extra > 0) T("+${r.extra} por notas largas, vibrato y rachas", 12.5f * sk.tk, p.accent, weight = FontWeight.Bold, align = TextAlign.Center)
                    }
                }
                if (!conNova) T(frase, 16f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center, lh = 1.35f)
                if (Karaoke.record) T("¡Tu mejor nota en esta canción (${Karaoke.nivelNombre(r.nivel)})!", 14f * sk.tk, p.accent, weight = FontWeight.Bold, align = TextAlign.Center)
                else if (Karaoke.mejor >= 0) T("Tu mejor nota en esta canción (${Karaoke.nivelNombre(Karaoke.nivel)}): ${Karaoke.mejor}", 13.5f * sk.tk, Color.White.copy(alpha = .62f), align = TextAlign.Center)
                if (Karaoke.hist.size >= 2) T("Tus últimas: " + Karaoke.hist.take(5).joinToString(" · ") { (n, v) -> if (v == NovaNota.NORMAL) "$n" else "$n (${Karaoke.nivelNombre(v)})" },
                    12.5f * sk.tk, Color.White.copy(alpha = .6f), align = TextAlign.Center)
                if (Karaoke.conGuia && r.nota >= 0) T("Con la voz guía entera, el micrófono la oye a ella: esta vez no cuenta para tu récord.", 12.5f * sk.tk, Color.White.copy(alpha = .6f), align = TextAlign.Center, lh = 1.35f)
                KaraokeMomentos(sk)
                if (Karaoke.acabado && Actuacion.estado != "" && Actuacion.estado != "grabando") KaraokeToma(sk)
                Box(Modifier.spot("kar-otra-vez")) { HBtn("Otra vez", sk, primary = true) { Karaoke.playPause() } }
            }
        }
        if (ancho) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.weight(0.42f).fillMaxHeight(), contentAlignment = Alignment.Center) { nova() }
            Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()).spot("kar-nota-final"), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(6.dp)); datos(); Spacer(Modifier.height(10.dp))
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).spot("kar-nota-final"), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            nova(); datos(); Spacer(Modifier.height(8.dp))
        }
    }
}

/** Las 5 estrellas de la nota: se encienden una a una mientras sube la cuenta, con un saltito. */
@Composable
private fun KaraokeEstrellas(sk: Skin, n: Int, cuenta: Float) {
    val p = sk.pal
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (k in 1..5) {
            val luz = k <= n && cuenta >= k * 20f - 10f
            val s by animateFloatAsState(if (luz) 1f else 0.78f, spring(dampingRatio = 0.38f, stiffness = 420f), label = "estrella")
            T(if (luz) "★" else "☆", 26f * sk.tk, if (luz) p.accent else Color.White.copy(alpha = .35f), Modifier.graphicsLayer { scaleX = s; scaleY = s }, maxLines = 1)
        }
    }
}

/** Lo que te dice Nova al darte la nota, en un bocadillo que sale de ella (letra a letra). */
@Composable
private fun Bocadillo(sk: Skin, texto: String, letras: Int, modifier: Modifier = Modifier) {
    val fondo = Color.White.copy(alpha = .13f)
    Box(modifier.padding(top = 10.dp).drawBehind {
        val pa = Path().apply { moveTo(size.width / 2f - 9.dp.toPx(), 0.5f); lineTo(size.width / 2f, -9.dp.toPx()); lineTo(size.width / 2f + 9.dp.toPx(), 0.5f); close() }
        drawPath(pa, fondo)
    }.clip(RoundedCornerShape(18.dp)).background(fondo).padding(horizontal = 16.dp, vertical = 11.dp).spot("kar-nova-dice")) {
        val txt = buildAnnotatedString { append(texto.take(letras)); withStyle(SpanStyle(color = Color.Transparent)) { append(texto.drop(letras)) } }
        BasicText(txt, style = style(15.5f * sk.tk, Color.White, Body, FontWeight.Bold, 1.35f, align = TextAlign.Center))
    }
}

/** 8.4 beta 14 · Tu mejor momento (el verso que mejor cantaste; si te grabaste, se puede escuchar) y practicar el que más te costó. */
@Composable
private fun KaraokeMomentos(sk: Skin) {
    val p = sk.pal
    val mm = Karaoke.mejorMomento; val pm = Karaoke.peorMomento
    val ls = Karaoke.lines
    if (mm != null) Column(Modifier.fillMaxWidth().clip(sk.r(16f)).background(Color.Black.copy(alpha = .38f)).padding(12.dp).spot("kar-mejor-momento"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("TU MEJOR MOMENTO · ${mm.second}", 10.5f * sk.tk, p.accent, family = Mono, weight = FontWeight.SemiBold, ls = .12f, maxLines = 1)
        T("«${ls.getOrNull(mm.first)?.text ?: ""}»", 15f * sk.tk, Color.White, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 2)
        if (Actuacion.estado == "lista" || Actuacion.estado == "guardada")
            Box(Modifier.spot("kar-momento-escuchar")) { HBtn("Escúchalo", sk, kind = 1, icon = K_PLAY, iconFill = true, iconSize = 14f) { Karaoke.escuchaMomento() } }
    }
    if (pm != null && Karaoke.letra == "sync") Box(Modifier.spot("kar-practicar-peor")) {
        HBtn("Practicar el que más te costó", sk, kind = 1, icon = K_REPETIR, iconSize = 15f) { Karaoke.practicar(pm.first) }
    }
}

/** El confeti de cuando lo bordas: cae unos segundos y se va. */
@Composable
private fun KaraokeConfeti(sk: Skin, modifier: Modifier) {
    val p = sk.pal
    val n = 64
    val dat = remember { Array(n) { FloatArray(5) { Math.random().toFloat() } } }
    var ms by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { val t0 = withFrameMillis { it }; while (ms < 5400L) { withFrameMillis { ms = it - t0 } } }
    val cols = remember(p.accent, p.accent2) { arrayOf(p.accent, p.accent2, Color(0xFFFFD166), Color.White, Color(0xFF7CE38B)) }
    Canvas(modifier) {
        val t = ms / 1000f
        if (t <= 0f || t > 5.4f) return@Canvas
        val fin = (1f - (t - 4f).coerceAtLeast(0f) / 1.4f).coerceIn(0f, 1f)
        for (j in 0 until n) {
            val d = dat[j]
            val tt = t - d[4] * 1.1f
            if (tt < 0f) continue
            val x = size.width * d[0] + sin(tt * (1.4f + d[2] * 2f) + d[3] * 6f) * 20.dp.toPx()
            val y = -16.dp.toPx() + tt * size.height * (0.2f + 0.16f * d[1])
            if (y > size.height + 16.dp.toPx()) continue
            val w = (5f + 4f * d[2]).dp.toPx(); val hh = w * 0.45f
            rotate(tt * 200f * (0.4f + d[3]), pivot = Offset(x, y)) {
                drawRect(cols[j % cols.size].copy(alpha = fin), topLeft = Offset(x - w / 2f, y - hh / 2f), size = Size(w, hh))
            }
        }
    }
}

/**
 * 8.4 beta 14 · Las opciones del karaoke, en un panel que sube desde abajo: la voz guía, la nota y su nivel, grabarte, el
 * tono, la letra (antes, después, corregir), practicar, la velocidad y la pantalla a lo ancho.
 */
@Composable
private fun BoxScope.KaraokeOpciones(sk: Skin, altoMax: Dp) {
    val p = sk.pal
    val abre by animateFloatAsState(if (Karaoke.opciones) 1f else 0f, tween(if (Karaoke.opciones) 320 else 220, easing = FastOutSlowInEasing), label = "opciones")
    if (abre <= 0.001f && !Karaoke.opciones) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = abre }.background(Color.Black.copy(alpha = .55f)).pointerInput(Unit) { detectTapGestures { Karaoke.opciones = false } })
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = altoMax)
        .graphicsLayer { translationY = (1f - abre) * size.height; alpha = min(1f, abre * 2f) }
        .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Color(0xF5120F1C))
        .pointerInput(Unit) { detectTapGestures { } }
        .verticalScroll(rememberScrollState())
        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = max(18f, Bar.inset.toFloat() + 12f).dp)
        .spot("kar-opciones-panel"),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .25f)))
        T("Opciones del karaoke", 17f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, maxLines = 1)
        OpcBloque(sk, "VOZ GUÍA", "Cuánto se oye su voz") {
            Box(Modifier.spot("kar-guia")) { Seg(listOf("no" to "Sin voz", "poco" to "Un poco", "toda" to "Toda"), Karaoke.guia, sk, stretch = true, padH = 10.dp) { Karaoke.pickGuia(it) } }
        }
        OpcBloque(sk, "NOTA", if (Karaoke.nota) "Te escucho por el micrófono" else "Canta y te doy nota") {
            Box(Modifier.spot("kar-nota")) { Seg(listOf("no" to "Sin nota", "si" to "Con nota"), if (Karaoke.nota) "si" else "no", sk, stretch = true, padH = 10.dp) { Karaoke.pickNota(it == "si") } }
        }
        if (Karaoke.nota) OpcBloque(sk, "NIVEL", "En fácil hay mucho margen; en difícil, ninguno") {
            Box(Modifier.spot("kar-nivel")) { Seg(listOf("0" to "Fácil", "1" to "Normal", "2" to "Difícil"), "${Karaoke.nivel}", sk, stretch = true, padH = 10.dp) { Karaoke.pickNivel(it.toInt()) } }
        }
        val grab = Karaoke.grabar && Actuacion.estado == "grabando" && Karaoke.sonando
        OpcBloque(sk, "GRABARME", when { grab -> "● Grabando tu voz…"; Karaoke.grabar -> "Al acabar, la escuchas y la guardas"; else -> "Tu voz con la música, sin efectos" }) {
            Box(Modifier.spot("kar-grabar")) { Seg(listOf("no" to "No", "si" to "Grabarme"), if (Karaoke.grabar) "si" else "no", sk, stretch = true, padH = 10.dp) { Karaoke.pickGrabar(it == "si") } }
        }
        OpcBloque(sk, "TONO", "Para que vaya con tu voz (sin cambiar el ritmo)") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.spot("kar-tono-menos")) { HBtn("−", sk, kind = 1, enabled = Karaoke.tono > -NovaKaraoke.TONO_MAX) { Karaoke.pickTono(Karaoke.tono - 1) } }
                T(when { Karaoke.tono == 0 -> "El de la canción"; Karaoke.tono > 0 -> "+${Karaoke.tono} (más agudo)"; else -> "${Karaoke.tono} (más grave)" },
                    13.5f * sk.tk, Color.White, Modifier.weight(1f), align = TextAlign.Center, weight = FontWeight.Bold, maxLines = 1)
                Box(Modifier.spot("kar-tono-mas")) { HBtn("+", sk, kind = 1, enabled = Karaoke.tono < NovaKaraoke.TONO_MAX) { Karaoke.pickTono(Karaoke.tono + 1) } }
            }
        }
        if (Karaoke.letra == "sync") OpcBloque(sk, "LETRA", when {
            Karaoke.letraMano != 0.0 -> "Movida ${"%+.1f".format(Karaoke.letraMano + Karaoke.letraAjuste).replace('.', ',')} s"
            Karaoke.versosMovidos > 0 -> "Cuadrada verso a verso con su voz"
            Karaoke.letraAjuste != 0.0 -> "Cuadrada con la canción"
            else -> "Al tiempo de la canción"
        }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.spot("kar-letra-antes")) { HBtn("Antes", sk, kind = 1) { Karaoke.moverLetra(-0.5) } }
                T("Si aún no va con la voz", 12f * sk.tk, Color.White.copy(alpha = .6f), Modifier.weight(1f), align = TextAlign.Center, maxLines = 2)
                Box(Modifier.spot("kar-letra-despues")) { HBtn("Después", sk, kind = 1) { Karaoke.moverLetra(0.5) } }
            }
            if (Karaoke.fuenteLetra == "nova" || Karaoke.fuenteLetra == "manual")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    T(if (Karaoke.fuenteLetra == "nova") "Letra sacada por ${Nova.name()} escuchando" else "Letra tuya", 12f * sk.tk, Color.White.copy(alpha = .55f), Modifier.weight(1f), maxLines = 1)
                    Box(Modifier.spot("kar-corregir")) { SmallBtn(sk, "Corregir", size = 12.5f) { Karaoke.opciones = false; Karaoke.corrigeLetra() } }
                }
        }
        if (Karaoke.letra == "sync") OpcBloque(sk, "PRACTICAR", "Repite un verso una y otra vez, con nota en cada vuelta") {
            Box(Modifier.spot("kar-practicar-op")) { HBtn(if (Karaoke.practica) "Dejar de practicar" else "Practicar este verso", sk, kind = 1, icon = K_REPETIR, iconSize = 15f, on = Karaoke.practica) {
                if (Karaoke.practica) Karaoke.salirPractica() else Karaoke.practicar()
            } }
        }
        OpcBloque(sk, "VELOCIDAD", "Más lenta para aprenderla, en el mismo tono") {
            Box(Modifier.spot("kar-velocidad")) { Seg(VELOCIDADES, velClave(Karaoke.velocidad), sk, stretch = true, padH = 8.dp) { Karaoke.pickVelocidad(it.toInt() / 100f) } }
        }
        OpcBloque(sk, "PANTALLA", "A lo ancho, la letra gigante") {
            Box(Modifier.spot("kar-girar")) { Seg(listOf("v" to "Vertical", "h" to "A lo ancho"), if (Karaoke.girada) "h" else "v", sk, stretch = true, padH = 10.dp) { Karaoke.girar(it == "h") } }
        }
        Box(Modifier.align(Alignment.CenterHorizontally).spot("kar-opciones-listo")) { HBtn("Listo", sk, primary = true) { Karaoke.opciones = false } }
    }
}

private val VELOCIDADES = listOf("100" to "Normal", "90" to "90 %", "80" to "80 %", "70" to "70 %")
private fun velClave(v: Float): String = when { v >= 0.995f -> "100"; v >= 0.895f -> "90"; v >= 0.795f -> "80"; else -> "70" }

@Composable
private fun OpcBloque(sk: Skin, titulo: String, nota: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(titulo, 10.5f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, weight = FontWeight.SemiBold, ls = .12f, maxLines = 1)
            if (nota.isNotEmpty()) T(nota, 12f * sk.tk, Color.White.copy(alpha = .55f), Modifier.weight(1f), maxLines = 1)
        }
        content()
    }
}

/**
 * 8.4 beta 14 · Practicando: qué versos repites, la vuelta y su nota (salta al llegar; «¡Mejor!» si mejoras), ir al verso de
 * antes o al siguiente, uno más o uno menos, la velocidad y seguir con la canción.
 */
@Composable
private fun KaraokePractica(sk: Skin) {
    val p = sk.pal
    val ls = Karaoke.lines
    val a = Karaoke.pA; val b = Karaoke.pB
    val cuantos = (a..b).count { ls.getOrNull(it)?.text?.isNotBlank() == true }
    val salto = remember { Animatable(1f) }
    LaunchedEffect(Karaoke.vueltas) { if (Karaoke.vueltas > 0) { salto.snapTo(0.5f); salto.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 380f)) } }
    Column(Modifier.fillMaxWidth().clip(sk.r(18f)).background(Color.Black.copy(alpha = .42f)).border(1.dp, p.accent.copy(alpha = .35f), sk.r(18f))
        .padding(horizontal = 12.dp, vertical = 10.dp).spot("kar-practica"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("PRACTICANDO", 10.5f * sk.tk, p.accent, family = Mono, weight = FontWeight.SemiBold, ls = .12f, maxLines = 1)
            T(if (cuantos <= 1) "1 verso" else "$cuantos versos", 12f * sk.tk, Color.White.copy(alpha = .6f), Modifier.weight(1f), maxLines = 1)
            if (Karaoke.vueltas > 0) T("Vuelta ${Karaoke.vueltas}", 12f * sk.tk, Color.White.copy(alpha = .7f), family = Mono, maxLines = 1)
            if (Karaoke.notaVuelta >= 0) {
                val mejor = Karaoke.notaVuelta >= Karaoke.mejorVuelta && Karaoke.vueltas > 1
                T(if (mejor) "¡${Karaoke.notaVuelta}!" else "${Karaoke.notaVuelta}", 16f * sk.tk, if (mejor) p.accent else Color.White,
                    Modifier.graphicsLayer { scaleX = salto.value; scaleY = salto.value }.spot("kar-practica-nota"), family = sk.display, weight = FontWeight.Black, maxLines = 1)
            }
        }
        T(ls.getOrNull(a)?.text ?: "", 14f * sk.tk, Color.White.copy(alpha = .85f), weight = FontWeight.Bold, maxLines = 1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.spot("kar-practica-antes")) { SmallBtn(sk, "‹", size = 15f) { Karaoke.moverPractica(-1) } }
            Box(Modifier.spot("kar-practica-menos")) { SmallBtn(sk, "− verso", size = 12.5f, enabled = b > a) { Karaoke.alargarPractica(-1) } }
            Box(Modifier.spot("kar-practica-mas")) { SmallBtn(sk, "+ verso", size = 12.5f) { Karaoke.alargarPractica(1) } }
            Box(Modifier.spot("kar-practica-despues")) { SmallBtn(sk, "›", size = 15f) { Karaoke.moverPractica(1) } }
            Spacer(Modifier.weight(1f))
            Box(Modifier.spot("kar-practica-salir")) { SmallBtn(sk, "Seguir", size = 12.5f, primary = true) { Karaoke.salirPractica() } }
        }
        Box(Modifier.spot("kar-practica-vel")) { Seg(VELOCIDADES, velClave(Karaoke.velocidad), sk, stretch = true, padH = 8.dp) { Karaoke.pickVelocidad(it.toInt() / 100f) } }
    }
}

/**
 * Abajo (8.4 beta 14): el tiempo (con lo que repites, marcado) y, en grande, cantar o pausa, con la voz guía a un lado y
 * practicar al otro; Nova pequeña bailando a la izquierda y, con nota, el micrófono a la derecha. A lo ancho, todo en una fila.
 */
@Composable
private fun KaraokeAbajo(sk: Skin, pos: () -> Double, ancho: Boolean, mini: Boolean) {
    val p = sk.pal
    val tPos by remember { derivedStateOf { fmtK(pos()) } }
    val puede = Karaoke.estado == "listo" || Karaoke.estado == "separando"
    val guiaTxt = when (Karaoke.guia) { "poco" -> "Un poco"; "toda" -> "Toda"; else -> "Sin voz" }
    val guiaSig = when (Karaoke.guia) { "no" -> "poco"; "poco" -> "toda"; else -> "no" }
    val play: @Composable (Dp) -> Unit = { d ->
        Box(Modifier.press(0.92f, enabled = puede) { Karaoke.playPause() }.size(d)
            .drawBehind { pos(); val g = max(0f, Karaoke.golpe()); if (g > 0f) drawCircle(p.accent.copy(alpha = .28f * g), radius = size.minDimension / 2f + 9.dp.toPx() * g) }
            .clip(CircleShape).background(if (puede) p.grad else Brush.linearGradient(listOf(Color.Gray, Color.Gray)))
            .spot("kar-play").semantics { contentDescription = if (Karaoke.sonando) "Pausa" else "Cantar" }, contentAlignment = Alignment.Center) {
            Ico(if (Karaoke.sonando) K_PAUSE else K_PLAY, d.value * 0.42f, p.onAccent, fill = true)
        }
    }
    val guia: @Composable () -> Unit = { KBoton(sk, K_VOZ, guiaTxt, Modifier.spot("kar-guia-rapida"), on = Karaoke.guia != "no") { Karaoke.pickGuia(guiaSig) } }
    val practicar: @Composable () -> Unit = {
        KBoton(sk, if (Karaoke.practica) K_SEGUIR else K_REPETIR, if (Karaoke.practica) "Seguir" else "Practicar", Modifier.spot("kar-practicar"),
            on = Karaoke.practica, enabled = Karaoke.letra == "sync" && puede) { if (Karaoke.practica) Karaoke.salirPractica() else Karaoke.practicar() }
    }
    if (ancho) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(tPos, 12f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, maxLines = 1)
        KaraokeTiempo(sk, pos, Modifier.weight(1f))
        T(fmtK(Karaoke.dur), 12f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, maxLines = 1)
        guia(); play(54.dp); practicar()
        if (Karaoke.nota) KaraokeMic(sk)
    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        KaraokeTiempo(sk, pos, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth()) {
            T(tPos, 11.5f * sk.tk, Color.White.copy(alpha = .6f), Modifier.weight(1f), family = Mono, maxLines = 1)
            T(fmtK(Karaoke.dur), 11.5f * sk.tk, Color.White.copy(alpha = .6f), family = Mono, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().height(80.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                val ve by animateFloatAsState(if (mini) 1f else 0f, tween(380), label = "mini")
                if (ve > 0.01f) NovaMascota(96.dp, Modifier.requiredSize(96.dp).graphicsLayer { alpha = ve; val s = 0.5f + 0.5f * ve; scaleX = s; scaleY = s }.spot("kar-nova-mini"), claro = false, activa = { mini })
            }
            Spacer(Modifier.weight(1f))
            guia()
            Spacer(Modifier.width(16.dp))
            play(64.dp)
            Spacer(Modifier.width(16.dp))
            practicar()
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) { if (Karaoke.nota) KaraokeMic(sk) }
        }
    }
}

/** La barra del tiempo: lo que aún no está separado, más tenue (hasta ahí no se puede ir); lo que repites, marcado. */
@Composable
private fun KaraokeTiempo(sk: Skin, pos: () -> Double, modifier: Modifier) {
    val p = sk.pal
    Box(modifier.height(22.dp).spot("kar-tiempo")
        .pointerInput(Unit) { detectTapGestures { o -> Karaoke.seek(o.x / max(1, size.width) * Karaoke.dur) } }
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { }) { c, _ -> Karaoke.seek(c.position.x / max(1, size.width) * Karaoke.dur) } },
        contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.fillMaxWidth().height(5.dp)) {
            val dur = max(1.0, Karaoke.dur)
            val f = (pos() / dur).toFloat().coerceIn(0f, 1f)
            val listo = if (Karaoke.estado == "listo") 1f else Karaoke.prog
            val r = CornerRadius(2.5.dp.toPx())
            drawRoundRect(Color.White.copy(alpha = .12f), cornerRadius = r)
            drawRoundRect(Color.White.copy(alpha = .22f), size = size.copy(width = size.width * listo.coerceIn(0f, 1f)), cornerRadius = r)
            if (Karaoke.practica) {
                val (a, b) = Karaoke.tramo()
                if (b > a) drawRoundRect(p.accent.copy(alpha = .45f), topLeft = Offset(size.width * (a / dur).toFloat(), -3.dp.toPx()),
                    size = Size(size.width * ((b - a) / dur).toFloat(), size.height + 6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
            }
            drawRoundRect(p.grad, size = size.copy(width = size.width * f), cornerRadius = r)
            drawCircle(Color.White, 5.dp.toPx(), Offset(size.width * f, size.height / 2f))
        }
    }
}

/** Un botón redondo con su nombre debajo (la voz guía, practicar). */
@Composable
private fun KBoton(sk: Skin, icon: String, label: String, modifier: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = sk.pal
    Column(modifier.press(0.9f, enabled = enabled, onClick = onClick).graphicsLayer { alpha = if (enabled) 1f else .45f },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(if (on) p.accent.copy(alpha = .22f) else Color.White.copy(alpha = .09f))
            .border(1.dp, if (on) p.accent.copy(alpha = .75f) else Color.White.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
            Ico(icon, 20f, if (on) p.accent else Color.White.copy(alpha = .9f), sw = 2f)
        }
        T(label, 10.5f * sk.tk, Color.White.copy(alpha = .72f), weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** El micrófono (con nota): un círculo que crece con lo fuerte que te llega; de color si te oye. */
@Composable
private fun KaraokeMic(sk: Skin) {
    val p = sk.pal
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(46.dp).spot("kar-mic").drawBehind {
            val nv = Karaoke.micNivel.coerceIn(0f, 1f)
            val c = if (Karaoke.teOye) p.accent else Color.White
            drawCircle(c.copy(alpha = .10f + .28f * nv), radius = size.minDimension / 2f * (0.72f + 0.28f * nv))
            drawCircle(c.copy(alpha = .5f), radius = size.minDimension / 2f * 0.72f, style = Stroke(1.5.dp.toPx()))
        }, contentAlignment = Alignment.Center) {
            Ico(I_KARAOKE, 19f, if (Karaoke.teOye) p.accent else Color.White.copy(alpha = .7f), sw = 2f)
        }
        T(if (Karaoke.teOye) "Te oigo" else "Micro", 10.5f * sk.tk, Color.White.copy(alpha = .65f), maxLines = 1)
    }
}
