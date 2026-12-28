package __PACKAGE__

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.json.JSONObject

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
    /** Tu mejor nota de antes de la que acaban de darte (-1: era la primera). */
    var antes = -1; private set
    /** «Ver todo»: tu nota, contada entera. */
    var detalles by mutableStateOf(false)
    /** Cambia cuando hay que volver a leer desde el principio lo que canta el cantante ([notaSuya]). */
    @Volatile var lectura = 0; private set
    // (para las pruebas y el diagnóstico)
    @Volatile var sepMs = 0L; @Volatile var sepSecs = 0.0; @Volatile var deCache = false; @Volatile var maxPos = 0.0

    fun usable(t: Track?): Boolean = t != null && !t.net && t.kind != "yt"

    fun dir(): File = File(Store.root.parentFile, "nova-karaoke").also { it.mkdirs() }
    /** (9.0 · Ajustes › Copia) Fuera las canciones ya separadas: se vuelven a hacer al cantarlas. La que está puesta y las que se están haciendo no se tocan. */
    fun vacia() { val una = System.currentTimeMillis() - 3_600_000L; for (d in dir().listFiles() ?: return) if (d != carpeta && (File(d, "ok.json").isFile || d.lastModified() < una)) d.deleteRecursively() }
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
        if (t.demo && Demos.file(t.id) == null) { Demos.render(t.id) { if (Demos.file(t.id) != null) open(t) }; return }   // (9.0 · una pista de prueba sin hacer todavía: se hace, y se canta)
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de «${t.title}»"); return }
        parar()
        val my = ++gen
        id = t.id; estado = ""; err = ""; prog = 0f; sonando = false; esperando = false; acabado = false; empezado = false; quiere = true; base = 0.0
        dur = max(1.0, t.duration); hechas = 0; deCache = false; maxPos = 0.0
        prefs(); tono = Canta.enTuTono(t.id); paraEmpezar = 0f
        letra = "buscando"; lines = emptyList(); plain = ""; fuenteLetra = ""; carpeta = null
        resultado = null; calificando = false; vivo = -1f; record = false; micErr = ""; conGuia = false
        juez = NovaNota.Juez(); micFrames = 0
        mejor = Prefs.num(claveNota(t.id, nivel), -1.0).toInt(); hist = leeHist(t.id)
        micNivel = 0f; teOye = false; noTeOye = false; vez = 0; ultima = -1; racha = 0; vivas = IntArray(4); micModo = "voz"; ganancia = 1f
        lines0 = emptyList(); letraAjuste = 0.0; letraMano = Prefs.num("karLetra:" + t.id, 0.0); vozDb = null; vozCanta = null; cuadrada = 0; palCache.clear()
        opciones = false; detalles = false; antes = -1; practica = false; pA = -1; pB = -1; velocidad = 1f; velUsada = 1.0; vueltas = 0; notaVuelta = -1; mejorVuelta = -1
        mejorMomento = null; peorMomento = null; versosAj = null; versosMovidos = 0; golpesT.fill(-1.0); ng = 0; conHora = false; cuentas = 0
        main.removeCallbacks(bucle)
        ver++
        if (Player.oyendo()) Player.fadePause()
        Ventanas.gone("more")
        // (9.0 · desde su apartado, en el propio escenario; desde cualquier otro sitio, en su ventana)
        Canta.pedida = false; Canta.enTab = Canta.cabe(); if (Canta.enTab) Canta.pon(t.id, 0)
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
        // (9.0 · la letra se queda por donde iba: la ventana se va con su animación)
        base = pos(); quiere = false; sonando = false; esperando = false; empezado = false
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
        main.removeCallbacks(bucle); practica = false; opciones = false; detalles = false; velocidad = 1f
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
                Analizador.aprende(t, src)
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
            Analizador.aprende(t, src)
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
        lectura++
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
                    main.post { if (my == pgen) { sonando = false; acabado = true; ver++; if (!practica) { val u = acabaToma(); if (nota) califica(u) } } }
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
                // (9.0 beta 5 · si justo ahora se ha ido a otro sitio de la canción, o se ha cerrado, esta salida ya la ha soltado otro hilo: se acaba aquí)
                try { a.write(buf, 0, k * 2, AudioTrack.WRITE_BLOCKING) } catch (e: IllegalStateException) { break }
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
                if (ok) luego() else { micErr = "Sin permiso de micrófono no te puedo escuchar. Actívalo en Ajustes del móvil › Apps › Órbita › Permisos."; ver++ }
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
    /** Al acabar la canción: lo grabado, con la música (en el tono que suena), adelantado lo que tarda el micrófono (y se guarda solo). */
    private fun acabaToma(): Actuacion.Una? {
        // (sin nota, el micrófono ya no hace falta)
        if (grabar && !nota) { ogen++; oyendo = false }
        if (!Actuacion.grabando()) return null
        val t = Lib.byId(id); val d = carpeta
        if (t == null || d == null || estado != "listo") { Actuacion.descarta(); return null }
        return Actuacion.acaba(t, File(d, "inst.pcm"), File(d, "voz.pcm"), hechas, tono, retraso * NovaNota.PASO)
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
                            ref = NovaNota.Referencia(fm); lectura++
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
        Prefs.set("karHist:$tid", nuevo.take(10)); Libreta.hice("karaoke", Lib.byId(tid)?.title ?: "", listOf(tid), n.toDouble())
        hist = leeHist(tid)
    }

    // ---------------------------------------------------------------- 8.4 beta 9 · la letra cuadrada y palabra a palabra
    /** Cuándo canta él, de su voz separada (hasta frames), y con eso, la letra cuadrada (en su hilo). */
    private fun cuadraLetra(fv: File, frames: Long, my: Int, fase: Int) {
        val tid = id
        Thread({
            val db = try { NovaLetra.fuerza(fv, SR, frames) } catch (e: Throwable) { null } ?: return@Thread
            val c = NovaLetra.canta(db)
            main.post { if (my == gen && fase >= cuadrada) { cuadrada = fase; vozDb = db; vozCanta = c; palCache.clear(); if (!micMusica) { ref?.setCanta(c); lectura++ }; alinea(); ver++ } }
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
    private fun califica(u: Actuacion.Una?) {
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
                // (9.0 · y a lo que te has grabado, su nota: aunque ya hayas cerrado)
                if (u != null && r != null && r.nota >= 0) Actuacion.puntua(u, r.nota)
                if (my != gen) return@post
                calificando = false
                if (r != null) {
                    resultado = r; mejorMomento = mm.first; peorMomento = mm.second
                    if (r.nota >= 0) retraso = (r.retrasoMs / 20).coerceIn(0, 25)
                    antes = mejor; record = r.nota >= 0 && !guiaEntera && r.nota > mejor && nv == nivel
                    if (record) { mejor = r.nota; Prefs.set(claveNota(tid, nv), r.nota) }
                    if (r.nota >= 0 && !guiaEntera) guardaHist(tid, r.nota, nv)
                    voz?.let { Prefs.set("karVoz", it.guarda()) }
                    if (Canta.suya) Canta.apunta(r.nota)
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
    /** (para dibujar) hasta qué medida se sabe lo que canta; la nota del cantante en la medida i (sin el tono puesto y con él) y la tuya (NaN: no canta / callas). */
    fun sabidas(): Int = ref?.hechas() ?: 0
    fun notaSuya(i: Int): Float = ref?.nota(i) ?: Float.NaN
    fun suya(i: Int): Float { val v = ref?.nota(i) ?: Float.NaN; return if (v.isNaN()) v else v + tono }
    fun tuya(i: Int): Float = juez.tu(i + retraso)
    /** Las medidas que tarda en llegar lo que cantas (lo de ahora aún no se sabe). */
    val tarda: Int get() = retraso + 1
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
    /** «Atrás» con el karaoke abierto: primero cierra las opciones o los detalles; luego deja la práctica; si no, se cierra (false). */
    fun atras(): Boolean {
        if (opciones) { opciones = false; return true }
        if (detalles) { detalles = false; return true }
        if (practica) { salirPractica(); return true }
        return false
    }

    // ---------------------------------------------------------------- el foco del sonido (una llamada, otra app)
    private val alCambiar = AudioManager.OnAudioFocusChangeListener { c ->
        if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.post { calla() }
    }
    /** Se pausa, si sonaba (una llamada, otra app, los auriculares que se desconectan). */
    fun calla(): Boolean { if (!sonando) return false; sonando = false; ver++; return true }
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

