package __PACKAGE__

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mascota Nova: Nova con cuerpo. Una burbuja de gelatina azul, translúcida, con su anillo de planeta, sus ojos sonrientes,
 * burbujas y luces alrededor (de la imagen que hizo Anderson).
 *
 * (8.4 beta 16) Con modelo 3D de verdad: mallas que dibuja la tarjeta gráfica del móvil ([MascotaGL], [MascotaMotor] y
 * [MascotaShaders]) en vez de calcular cada punto a mano. Lo que hace en cada momento lo decide [MascotaNucleo] (la postura
 * que quiere, unos muelles que la llevan hasta ella y la gelatina, que tiembla sola) con lo que sabe hacer ([MascotaBailes]:
 * 33 pasos de baile según el género de la canción, 27 gestos y 25 caras).
 *
 * Aquí está lo que la une a Órbita: qué suena, a qué ritmo y de qué género; lo fuertes que van el bombo, la caja, los
 * platillos y la voz; la boca con la voz de Nova; los ojos detrás de tu dedo; la inclinación del móvil; el volumen; y lo que
 * pasa en la app (un «me gusta», otra canción, un remix terminado, la ruleta, lo que le dices en la conversación, tu nota
 * en el karaoke…). Es una sola Nova: la de Inicio, la del reproductor y las demás hacen lo mismo a la vez.
 */
internal object Mascota {
    /** (lee [Ver.n] para que lo que la enseña se rehaga al encenderla o apagarla en Ajustes) */
    fun on(): Boolean { @Suppress("UNUSED_VARIABLE") val v = Ver.n; return Prefs.bool("mascota", true) }
    /** Si toma el color de la portada de lo que suena (apagado al principio: azul, como la imagen). */
    fun colorOn(): Boolean = Prefs.bool("mascotaColor", false)

    // ---------------------------------------------------------------- lo que le pasa y lo que se le pide
    private class Cosa(val hasta: Long, val f: (MascotaNucleo) -> Unit)
    private val cosas = ConcurrentLinkedQueue<Cosa>()
    /** Que haga algo en su próximo fotograma (si en [vale] milisegundos no se la ha visto, ya no). Desde cualquier hilo. */
    fun pide(vale: Long = 1300L, f: (MascotaNucleo) -> Unit) { while (cosas.size > 10) cosas.poll(); cosas.add(Cosa(SystemClock.uptimeMillis() + vale, f)) }
    /** Le ha pasado algo en la app: reacciona. */
    fun pasa(s: Suceso, x: Float = 0f, y: Float = 0f, vale: Long = 1300L) { apunta(s.name); actividad = SystemClock.uptimeMillis(); pide(vale) { it.suceso(s, x, y) } }
    /** Para el diagnóstico: lo último que le ha pasado (y lo de justo antes: al despertarte, enseguida empieza la canción). */
    private fun apunta(q: String) { ultSuceso = q; sucesos++; ultimos = ("$ultimos $q").takeLast(90) }

    /**
     * Que haga algo ahora (el karaoke: saluda al contar 3-2-1, salta con un «¡Perfecto!», da una vuelta con tu récord):
     * 1 saluda · 2 mira arriba · 3 salta · 4 se ríe · 5 mira a los lados · 6 lo celebra a lo grande.
     */
    fun haz(a: Int) {
        actividad = SystemClock.uptimeMillis(); apunta("haz$a")
        pide { n ->
            when (a) {
                1 -> { n.haz(Gesto.SALUDA); n.pon(Cara.FELIZ, 2.4f) }
                2 -> { n.mira(0f, 1.3f, 1.5f); n.pon(Cara.CURIOSA, 1.8f) }
                3 -> { n.haz(Gesto.SALTA); n.pon(Cara.RISA, 1.8f); n.brota(1, 10, .55f, .92f, 1f) }
                4 -> { n.haz(Gesto.PALMAS); n.pon(Cara.RISA, 2.2f) }
                5 -> { n.haz(Gesto.LADOS); n.pon(Cara.CURIOSA, 2f) }
                6 -> n.suceso(Suceso.LISTO)
            }
        }
    }
    /** Que mueva la boca (como si hablara) hasta entonces (uptime, ms): el karaoke, al darte la nota sin voz. */
    @Volatile var hablaHasta = 0L

    /** Lo que le dices en la conversación (y lo que contesta): también con el cuerpo. */
    fun siente(c: String) {
        actividad = SystemClock.uptimeMillis()
        val q: Triple<Gesto, Cara, Float> = when (c) {
            "c_saludo", "c_despedida" -> Triple(Gesto.SALUDA, Cara.FELIZ, 3f)
            "c_como_estas" -> Triple(Gesto.PASITO, Cara.RISA, 2.6f)
            "c_gracias" -> Triple(Gesto.ASIENTE, Cara.FELIZ, 2.6f)
            "c_piropo" -> Triple(Gesto.CORAZON, Cara.AMOR, 3.4f)
            "c_buenas_noches", "c_cansado" -> Triple(Gesto.BOSTEZA, Cara.SUENO, 3.2f)
            "c_quien_eres", "c_gustos" -> Triple(Gesto.SALUDA, Cara.ORGULLO, 3f)
            "c_chiste" -> Triple(Gesto.PALMAS, Cara.RISA, 4.5f)
            "c_enfado" -> Triple(Gesto.TIMIDA, Cara.TRISTE, 3.2f)
            "c_triste" -> Triple(Gesto.MIMOS, Cara.TRISTE, 3f)
            "c_feliz" -> Triple(Gesto.CELEBRA, Cara.RISA, 3.4f)
            "c_aburrido" -> Triple(Gesto.ESTIRA, Cara.CURIOSA, 2.6f)
            "c_ia" -> Triple(Gesto.HOMBROS, Cara.GATUNA, 2.8f)
            "c_que_haces" -> Triple(Gesto.LADOS, Cara.PICARA, 2.6f)
            "c_no" -> Triple(Gesto.HOMBROS, Cara.NEUTRA, 1.6f)
            "c_si" -> Triple(Gesto.ASIENTE, Cara.FELIZ, 1.8f)
            else -> return
        }
        apunta(c)
        // (la respuesta tarda un poco en sonar: vale un rato)
        pide(4000L) { n -> n.haz(q.first); n.pon(q.second, q.third); if (c == "c_piropo" || c == "c_gracias") n.brota(3, if (c == "c_piropo") 9 else 3, 1f, .36f, .62f) }
    }

    /** 9.0 beta 3 · Al abrir Órbita, un día que le habías contado (tu cumpleaños, un examen, un viaje) o al siguiente ([ayer]: pregunta qué tal). */
    fun fecha(tipo: String, ayer: Boolean) = pide(4000L) { n ->
        when {
            ayer -> { n.haz(Gesto.BUSCA); n.pon(Cara.CURIOSA, 3.4f) }
            tipo == "mio" || tipo == "cumple" || tipo == "fiesta" -> { n.haz(Gesto.CELEBRA); n.pon(if (tipo == "mio") Cara.ESTRELLAS else Cara.RISA, 4f); n.brota(5, if (tipo == "mio") 26 else 12, 0f, 0f, 0f) }
            tipo == "salud" -> { n.haz(Gesto.MIMOS); n.pon(Cara.FELIZ, 3.4f) }
            tipo == "viaje" -> { n.haz(Gesto.SALUDA); n.pon(Cara.FELIZ, 3.4f) }
            else -> { n.haz(Gesto.PALMAS); n.pon(Cara.ORGULLO, 3.4f) }
        }
    }

    /** Has saltado de canción con el dedo (no porque se acabara la otra). */
    fun saltada() { saltoAt = SystemClock.uptimeMillis() }
    /** La ruleta: la sigue con la mirada mientras gira y alucina con lo que sale. */
    fun ruleta(fin: Boolean) { if (fin) pide(2500L) { it.haz(Gesto.CELEBRA); it.pon(Cara.ESTRELLAS, 2.6f); it.brota(5, 26, 0f, 0f, 0f); it.cometa(1.2f) } else pide { it.haz(Gesto.PERSIGUE); it.pon(Cara.ASOMBRO, 2.2f) }; apunta(if (fin) "ruletaFin" else "ruleta") }
    /** Te está leyendo mientras le escribes (en Inicio o en la conversación). */
    @Volatile var leyendo = false; set(x) { if (x && !field) pide { it.pon(Cara.CURIOSA, 2.2f) }; field = x }
    /** Cada letra que le escribes: un saltito de los ojos por el renglón. */
    fun tecla() { actividad = SystemClock.uptimeMillis(); renglon = (renglon + .09f) % 1.1f }
    @Volatile private var renglon = 0f

    // ---------------------------------------------------------------- lo que mira de la app (en el hilo de la pantalla)
    /** La canción que baila: su ritmo, dónde cae el «uno», su género y de dónde sale el sonido (1 el reproductor, 2 el karaoke, 0 sin saber). */
    private class Cancion(val id: String, val a: Mezcla.Ana?, val bpm: Double, val uno: Double, val gen: Genero, val donde: Int, val slot: Int)
    @Volatile private var cancion: Cancion? = null
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var mirando = false; @Volatile private var mirado = 0L
    private val mirar = Runnable { mirando = false; try { mira() } catch (t: Throwable) { Nativo.note("mascota: ${t.message}") } }
    @Volatile private var actividad = SystemClock.uptimeMillis()
    /** Con movimientos suaves (los ajustes de Órbita o los del móvil). */
    @Volatile var calma = false; private set
    /** Con el ahorro de batería del móvil puesto (se mira cada minuto): se mueve igual, con menos fotogramas. */
    @Volatile var ahorro = false; private set
    val dormida: Boolean get() = ultModo == "duerme"
    @Volatile private var noche = 0f; private var horaAt = 0L; @Volatile private var giro = 0
    private var antId: String? = null; private var antSuena = false; private var paroAt = 0L; @Volatile private var saltoAt = 0L; private var antRemix = false; private var antLetra = ""; private var antToma = ""
    private var saludada = false; private var ultRacha = 0; private var ultVez = 0; private var fallos = 0; private var antBusca = false; private var mezclaDe = 0L
    @Volatile private var pinchando = false; private var platosAt = 0L

    /** Qué hace ahora: "habla" · "escucha" · "mezcla" (pincha un remix) · "piensa" · "baila" · "duerme" · "feliz". */
    fun modo(now: Long): String {
        if (forzado.isNotEmpty()) return forzado
        val oye = Ear.on && (Ear.step == "ready" || Ear.step == "speech")
        val habla = Voz.speaking || now < hablaHasta
        val escucha = oye || LetraNova.estado == "escuchando"
        val mezcla = Remix.busy && !Previa.manda()   // (9.0 · si ya suena la sesión, la baila)
        // (en el karaoke, mientras le quita la voz antes de que suene y mientras calcula tu nota)
        val piensa = (Ear.on && Ear.step == "think") || Mezclas.busy || Karaoke.calificando ||
            (Karaoke.estado == "separando" && !Karaoke.sonando && !Karaoke.acabado && Karaoke.maxPos <= 0.0 && "karaoke" in Ventanas.stack)
        val suena = Bar.playing || Karaoke.sonando || now < escenaHasta
        if (habla || escucha || mezcla || piensa || suena || leyendo) actividad = now
        return when { habla -> "habla"; escucha -> "escucha"; piensa -> "piensa"; mezcla -> "mezcla"; suena -> "baila"; now - actividad > 60_000 -> "duerme"; else -> "feliz" }
    }

    // 9.0 · En el escenario del karaoke: hasta cuándo baila aunque no suene nada, y qué canción; y canta contigo la letra
    @Volatile var escenaHasta = 0L; @Volatile var escenaDe = ""; @Volatile private var cantaHasta = 0L
    /** Empieza a cantarse una palabra de [letras] letras que dura [dura] segundos: la dice con la boca. */
    fun canta(letras: Int, dura: Double) { Boca.canta(letras, dura); cantaHasta = SystemClock.uptimeMillis() + 4000 }

    /** Unas doce veces por segundo, y solo mientras se la ve. */
    private fun mira() {
        val now = SystemClock.uptimeMillis(); val hueco = now - mirado; mirado = now
        val m = modo(now); val antes = ultModo; ultModo = m
        calma = Nativo.lite() || Uso.soft(); if (leyendo && UiState.screen != "chat" && UiState.screen != "inicio") leyendo = false
        if (now - horaAt > 60_000 || horaAt == 0L) {
            horaAt = now; val c = Calendar.getInstance(); val h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
            noche = if (h >= 23f || h < 6f) 1f else if (h >= 21.5f) (h - 21.5f) / 1.5f else if (h < 8f) (8f - h) / 2f else 0f
            ahorro = try { (Nativo.act?.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true } catch (t: Throwable) { false }
        }
        giro = try { val w = Nativo.act; @Suppress("DEPRECATION") (if (Build.VERSION.SDK_INT >= 30) w?.display else w?.windowManager?.defaultDisplay)?.rotation ?: 0 } catch (t: Throwable) { 0 }
        // lo que suena
        val kar = Karaoke.sonando || ("karaoke" in Ventanas.stack && Karaoke.id.isNotEmpty())
        // (9.0 · en el escenario, mientras eliges qué cantar, baila esa canción aunque no suene nada)
        val esc = !kar && !Bar.playing && now < escenaHasta
        val t = if (kar) Lib.byId(Karaoke.id) else if (esc) Lib.byId(escenaDe) else Player.oye(); val suena = if (kar) Karaoke.sonando else Bar.playing || esc
        val id = t?.id ?: ""; val donde = if (kar) 2 else if (Previa.manda()) 3 else if (Player.mode == 0 && !esc) 1 else 0; val slot = if (donde == 3) MezclaDj.va else Player.slot; val a = if (t != null) Analizador.get(t) else null
        val g = generoDe(t, a); val c = cancion
        if (c == null || c.id != id || c.a !== a || c.donde != donde || c.slot != slot || c.gen != g) cancion = suya(id, a, g, donde, slot)
        color(now, id)
        // lo que ha pasado desde la última vez
        if (antId != null && id != antId && id.isNotEmpty() && suena) pasa(if (now - saltoAt < 2500) Suceso.SALTA else Suceso.CANCION, vale = 2500L)
        else if (suena && !antSuena && now - paroAt > 450 && antId != null) pasa(Suceso.EMPIEZA)
        else if (!suena && antSuena && !(kar && Karaoke.acabado)) pasa(Suceso.PAUSA)
        if (!suena && antSuena) paroAt = now; antSuena = suena; antId = id
        if (antRemix && !Remix.busy) { if (Remix.err.isNotEmpty()) pasa(Suceso.ERROR, vale = 8000L) else if (Remix.result.isNotEmpty()) pasa(Suceso.LISTO, vale = 10_000L) }; antRemix = Remix.busy
        val le = LetraNova.estado; if (le != antLetra) { if (antLetra == "escuchando") { if (le == "hecha") pasa(Suceso.LISTO, vale = 6000L) else if (le == "error" || le == "nada") pasa(Suceso.ERROR, vale = 6000L) }; antLetra = le }
        val to = Actuacion.estado; if (to != antToma) { if (to == "guardada") pasa(Suceso.LISTO, vale = 6000L); antToma = to }
        if (Mezclas.busy != antBusca) { antBusca = Mezclas.busy; if (antBusca) pasa(Suceso.BUSCA) }
        if (antes == "duerme" && m == "feliz") pasa(Suceso.DESPIERTA)
        // al abrir Órbita (y al volver después de un buen rato), saluda
        if (hueco > 600_000L) saludada = false
        if (!saludada && !Intro.up && Intro.drawn != 0L) { saludada = true; if (forzado.isEmpty()) pasa(if (noche > .9f && !suena) Suceso.BUENAS_NOCHES else Suceso.SALUDA, vale = 2500L) }
        // Nova mezclando dos canciones: pincha
        val mez = !kar && suena && (donde == 1 && NovaCore.engine?.mezclando() == true || donde == 3 && MezclaDj.uniendo()); if (!mez) mezclaDe = 0L else if (mezclaDe == 0L) mezclaDe = now
        val p = mez && now - mezclaDe > 700; if (p && !pinchando) pide { it.pon(Cara.COOL, 4f); it.cometa(1.2f) }; pinchando = p
        if (kar) karaoke()
    }
    /** Cantando con nota: se emociona con tus rachas y te anima si se te resiste. */
    private fun karaoke() {
        val r = Karaoke.racha; if (r != ultRacha) { if (r > 0 && r % 5 == 0) pide { it.pon(if (r >= 10) Cara.ESTRELLAS else Cara.ASOMBRO, 1.8f); it.brota(1, 12 + r, 1f, .85f, .4f); if (r >= 10) it.haz(Gesto.VAMOS) }; ultRacha = r }
        val v = Karaoke.vez; if (v != ultVez) { ultVez = v; if (Karaoke.ultima == NovaNota.FALLO) { if (++fallos == 4) { fallos = 0; pide { it.pon(Cara.APRIETA, 1.6f) } } } else fallos = 0 }
    }
    private fun suya(id: String, a: Mezcla.Ana?, g: Genero, donde: Int, slot: Int): Cancion {
        if (donde == 3) MezclaDj.compas()?.let { (b, m) -> return Cancion(id, a, b, m - 8 * ceil(max(0.0, m) * b / 480) * 60 / b, g, donde, slot) }
        if (a == null || a.conf < 1.5 || a.bpm !in 60.0..200.0) return Cancion(id, a, a?.bpm?.takeIf { it in 60.0..200.0 } ?: 0.0, Double.NaN, g, donde, slot)
        var uno = if (!a.downIn.isNaN()) a.downIn else a.gridIn; var bpm = a.bpm
        if (!a.gridIn.isNaN() && !a.gridOut.isNaN()) { // (con el primer y el último golpe se sabe el ritmo exacto: ni al final de la canción se va)
            val n = round((a.gridOut - a.gridIn) * bpm / 60); if (n > 8) { val b = n * 60 / (a.gridOut - a.gridIn); if (abs(b - bpm) < .35) bpm = b } }
        // (se cuenta desde antes de que empiece la canción, de ocho en ocho: así el golpe nunca es negativo)
        if (!uno.isNaN()) uno -= 8 * ceil(max(0.0, uno) * bpm / 480) * 60 / bpm
        return Cancion(id, a, bpm, uno, g, donde, slot)
    }
    /** El género de la canción (lo que Nova sabe de ella) o, si no se sabe, el que parece por cómo suena. */
    private fun generoDe(t: Track?, a: Mezcla.Ana?): Genero = generoPrueba ?: Cerebro.genero(t, a)

    /** 9.0 · La luz que deja en su disco (dos colores, sin transparencia): los de su cuerpo o, con el círculo de siempre, los del momento. */
    private var reflejoDe = Triple(0f, 0f, false); private var reflejoEs = 0xFF4696FF.toInt() to 0xFF285AFF.toInt()
    fun reflejo(a: Int, b: Int): Pair<Int, Int> {
        if (!on()) return a to b
        if (!paleta && abs(tono) < .01f && satur > .98f) return 0xFF4696FF.toInt() to 0xFF285AFF.toInt()
        val q = Triple(round(tono * 60f) / 60f, round(satur * 20f) / 20f, true)
        if (q != reflejoDe) { reflejoDe = q; val g = q.first * 180f / PI.toFloat(); reflejoEs = android.graphics.Color.HSVToColor(floatArrayOf((214f + g + 720f) % 360f, .73f * q.second, 1f)) to android.graphics.Color.HSVToColor(floatArrayOf((226f + g + 720f) % 360f, .84f * q.second, 1f)) }
        return reflejoEs
    }

    // el color de la portada: cuánto girar el tono (en radianes, desde el azul de Nova) y cuánto color dejar
    private const val TONO_NOVA = 226f
    private var conLuz = false   // (del hilo del dibujo)
    private var colorVisto = 0L; private var colorSi = false
    private fun color(now: Long, id: String) {
        if (now - colorVisto > 1000) { colorVisto = now; colorSi = colorOn() }
        val c = if (colorSi && id.isNotEmpty()) VizCtl.coverPal(id)?.firstOrNull() else null
        paleta = c != null
        if (c == null) { tonoObj = 0f; saturObj = 1f; return }
        val r = c[0]; val g = c[1]; val b = c[2]
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        var h = 0f
        if (d > 1e-4f) { h = when (mx) { r -> ((g - b) / d) % 6f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f; if (h < 0f) h += 360f }
        val s = if (mx > 0f) d / mx else 0f
        var q = (h - TONO_NOVA) * (PI.toFloat() / 180f)
        while (q > PI) q -= (2 * PI).toFloat(); while (q < -PI) q += (2 * PI).toFloat()
        tonoObj = q; saturObj = if (s < 0.22f) 0.3f else 1f
    }

    // 9.0 · al abrir Órbita la lleva la animación ([Estreno]): la luz que deja en el suelo, lo clara que se ve, cuánto color, si está
    // a oscuras (su cuerpo y sus ojos), qué hace (0 tranquila, 4 dormida, -1 lo suyo) y adónde mira. Nada: lo de siempre
    class Candil { @Volatile var suelo = 1f; @Volatile var claridad = 1f; @Volatile var color = 1f; @Volatile var cuerpo = 1f; @Volatile var ojos = 1f; @Volatile var modo = -1; @Volatile var sigue = false; @Volatile var x = 0f; @Volatile var y = 0f }
    @Volatile var candil: Candil? = null
    /** Saluda al acabar de abrirse Órbita (y ya no hace falta que salude después). */
    fun saludo() { saludada = true; if (forzado.isEmpty()) pasa(Suceso.SALUDA, vale = 2500L) }

    // ---------------------------------------------------------------- en cada fotograma (en el hilo del dibujo)
    /** Lo que Nova tiene que saber para este fotograma ([dt]: segundos desde el anterior; [adelanto]: los que tardará en verse). */
    fun cuenta(n: MascotaNucleo, dt: Float, adelanto: Float) {
        val now = SystemClock.uptimeMillis()
        if (!mirando && now - mirado > 80) { mirando = true; main.post(mirar) }
        if (!despiertos) despierta()
        val m = ultModo; val c = cancion
        n.modo = when (m) { "baila", "mezcla" -> 1; "habla" -> 2; "piensa" -> 3; "duerme" -> 4; "escucha" -> 5; else -> 0 }
        n.suave = calma; n.noche = noche; n.genero = c?.gen ?: Genero.POP
        // (haciendo un remix o pasando de una canción a otra, a los platos; si tarda, de vez en cuando descansa bailando)
        if (m != "mezcla") platosAt = 0L else if (platosAt == 0L) platosAt = now
        n.pasoFijo = pasoPrueba ?: if (pinchando || (m == "mezcla" && (now - platosAt) % 24_000 < 18_000)) Paso.DJ else null; n.caraFija = caraPrueba
        while (true) { val q = cosas.poll() ?: break; if (now <= q.hasta) try { q.f(n) } catch (t: Throwable) { Nativo.note("mascota: ${t.message}") } }
        ritmo(n, c, dt, adelanto); sonido(n, c, m, dt)
        n.habla = if (m == "habla") Boca.ahora(now, dt, adelanto) else 0f
        n.canta = if (m == "baila" && now < cantaHasta) Boca.cantando(now, dt) else -1f
        val lz = candil; if (lz != null) { n.enciende(lz.suelo, lz.claridad, lz.color, lz.cuerpo, lz.ojos); if (lz.modo >= 0) { n.modo = lz.modo; n.pasoFijo = null }; if (lz.modo == 4 && !conLuz) n.duermete(); conLuz = true } else if (conLuz) { conLuz = false; n.enciende(1f, 1f, 1f, 1f, 1f) }
        // el color: va despacio, por el camino corto
        var d = tonoObj - tono; while (d > PI) d -= (2 * PI).toFloat(); while (d < -PI) d += (2 * PI).toFloat()
        val k = 1f - exp(-dt / .8f); tono += d * k; if (tono > PI) tono -= (2 * PI).toFloat() else if (tono < -PI) tono += (2 * PI).toFloat(); satur += (saturObj - satur) * k; n.tono = tono; n.satur = satur
        if (lz != null && lz.sigue) n.mira(lz.x, lz.y, .3f) else if (now < dedoHasta) n.mira(dedoX, dedoY, .3f) else if (leyendo) n.mira(-.55f + renglon, -1.25f, .3f)
        n.inclina(incX, incY)
        golpes = n.golpes; paso = if (n.modo == 1) n.paso.name else ""; cara = (n.caraFija ?: n.cara).name; gesto = n.haciendo.name
    }

    // el reloj de la canción: por dónde va lo que se oye. El motor lo cuenta a saltitos (por trozos de 10 ms) y, si se
    // busca o cambia de canción, da un salto de verdad: aquí va seguido, y solo salta si el salto se confirma
    private var est = 0.0; private var estOk = false; private var vel = 1.0; private var malas = 0; private var de: Cancion? = null
    private fun ritmo(n: MascotaNucleo, c: Cancion?, dt: Float, adelanto: Float) {
        n.bpm = c?.bpm?.toFloat() ?: 0f
        val med = if (c == null || c.uno.isNaN() || n.modo != 1 || c.donde == 0) -1.0 else try { if (c.donde == 2) Karaoke.pos() else if (c.donde == 3) Previa.segundos() else NovaCore.engine?.heardPosition(c.slot) ?: -1.0 } catch (t: Throwable) { -1.0 }
        if (med < 0 || c == null) { estOk = false; n.pulso = -1.0; return }
        if (de !== c) { de = c; estOk = false }
        if (!estOk) { est = med; estOk = true; malas = 0; vel = 1.0 } else {
            est += dt * vel; val e = med - est
            if (abs(e) > .18) { if (++malas >= 4) { est = med; malas = 0; vel = 1.0 } } else { malas = 0; est += e * (1 - exp(-dt / .35)); vel = (vel + e * dt * 1.2).coerceIn(.7, 1.4) }
        }
        n.pulso = max(0.0, (est + .005 + adelanto - c.uno) * c.bpm / 60)
    }

    // lo que suena, por partes: el bombo, el bajo, la caja, la voz, los platillos y todo (del espectro del reproductor)
    private var visto: ByteArray? = null; private var kBombo = 0f; private var kCaja = 0f; private var kPlato = 0f
    private fun e(x: Float, a: Float, b: Float): Float = ((x - a) / (b - a)).coerceIn(0f, 1f)
    private fun va(x: Float, a: Float, dt: Float): Float = x + (a - x) * (1f - exp(-dt / (if (a > x) .018f else .09f)))
    private fun sonido(n: MascotaNucleo, c: Cancion?, m: String, dt: Float) {
        val sp = if (m == "baila" && (c?.donde == 1 || c?.donde == 3)) { Espectro.use(); Espectro.now() } else null
        var b = 0f; var j = 0f; var q = 0f; var v = 0f; var p = 0f; var l = 0f
        if (sp != null && sp.size >= 776) {
            if (sp !== visto) { visto = sp; val f = sp[774].toInt(); if (f and 1 != 0) kBombo = 1f; if (f and 2 != 0) kCaja = 1f; if (f and 4 != 0) kPlato = .85f }
            fun x(i: Int) = (sp[i].toInt() and 255) / 255f
            b = max(kBombo, .6f * e(x(768), .55f, .95f)); j = e(x(769), .50f, .92f); q = max(kCaja, .4f * e(x(770), .55f, .95f)); v = e(x(771), .52f, .84f); p = max(kPlato, e(x(772), .30f, .70f)); l = e(x(773), .38f, .80f)
        } else if (n.modo == 1) { // (el karaoke, una radio, un remix que se está haciendo: sin espectro, un nivel medio)
            if (c?.donde == 2) b = max(0f, try { Karaoke.golpe() } catch (t: Throwable) { 0f }); j = .45f; v = .35f; p = .35f; l = if (m == "mezcla") .5f else .62f
        }
        val k = exp(-dt * 8.5f); kBombo *= k; kCaja *= k; kPlato *= exp(-dt * 11f)
        n.bBombo = va(n.bBombo, b, dt); n.bBajo = va(n.bBajo, j, dt); n.bCaja = va(n.bCaja, q, dt); n.bVoz = va(n.bVoz, v, dt); n.bAgudo = va(n.bAgudo, p, dt); n.bNivel = va(n.bNivel, l, dt)
    }

    // ---------------------------------------------------------------- tu dedo
    @Volatile private var dedoX = 0f; @Volatile private var dedoY = 0f; @Volatile private var dedoHasta = 0L
    val conDedo: Boolean get() = SystemClock.uptimeMillis() < dedoHasta
    private val vistas = ArrayList<MascotaVista>(); private val sitio = IntArray(2)
    fun entra(v: MascotaVista) { if (v !in vistas) vistas.add(v) }
    fun sale(v: MascotaVista) { vistas.remove(v) }
    /** Un toque en cualquier sitio de la pantalla: lo sigue con los ojos (en el hilo de la pantalla). */
    fun dedo(ev: MotionEvent) {
        if (vistas.isEmpty()) return; val a = ev.actionMasked
        if (a == MotionEvent.ACTION_CANCEL || a == MotionEvent.ACTION_UP) { dedoHasta = min(dedoHasta, SystemClock.uptimeMillis() + 650); return }
        if (a != MotionEvent.ACTION_DOWN && a != MotionEvent.ACTION_MOVE) return
        var v: MascotaVista? = null; for (x in vistas) if (x.lista && x.width > 0) v = x
        if (v == null) return
        v.getLocationOnScreen(sitio); val r = v.width / (2 * CAMPO); val x = (ev.rawX - sitio[0] - v.width / 2f) / r; val y = (sitio[1] + v.height / 2f - ev.rawY) / r
        // (cuanto más lejos, más mira hacia ahí, sin pasarse)
        val d = hypot(x, y); val k = if (d > 1e-3f) 1.33f * (1f - exp(-d / 2.4f)) / d else 0f
        dedoX = x * k; dedoY = y * k; dedoHasta = SystemClock.uptimeMillis() + 1500
        if (a == MotionEvent.ACTION_DOWN && ultModo == "duerme") actividad = SystemClock.uptimeMillis()
    }
    /** La han tocado a ella ([x], [y]: dónde, en radios de su cuerpo). */
    fun toque(x: Float = .3f, y: Float = .3f) { val dormia = ultModo == "duerme"; toques++; pasa(Suceso.TOQUE, x, y); if (dormia) ultModo = "feliz" }

    // ---------------------------------------------------------------- lo que siente (el móvil que se inclina o se agita, y el volumen)
    private var despiertos = false; @Volatile private var incX = 0f; @Volatile private var incY = 0f; private var ayMedia = 7f; private var sacudidas = 0; private var sacudeAt = 0L; private var picoAt = 0L; private var volAt = 0L
    private val nivelado = object : SensorEventListener {
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        override fun onSensorChanged(ev: SensorEvent) {
            val x = ev.values[0]; val y = ev.values[1]; val z = ev.values[2]; val sx: Float; val sy: Float
            when (giro) { 1 -> { sx = -y; sy = x }; 2 -> { sx = -x; sy = -y }; 3 -> { sx = y; sy = -x }; else -> { sx = x; sy = y } }
            ayMedia += (sy - ayMedia) * .012f; incX += ((-sx / 9.81f).coerceIn(-1f, 1f) * .8f - incX) * .25f; incY += (((ayMedia - sy) / 9.81f).coerceIn(-1f, 1f) - incY) * .25f
            // (agitado: tres tirones fuertes en menos de un segundo)
            val now = SystemClock.uptimeMillis()
            if (abs(sqrt(x * x + y * y + z * z) - 9.81f) > 11f && now - picoAt > 90) { picoAt = now; sacudidas = if (now - sacudeAt < 900) sacudidas + 1 else 1; if (sacudidas == 1) sacudeAt = now; if (sacudidas >= 3) { sacudidas = 0; pasa(Suceso.AGITA) } }
        }
    }
    private val volumen = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i == null || i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != android.media.AudioManager.STREAM_MUSIC) return
            val a = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1); val b = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1); val now = SystemClock.uptimeMillis()
            if (a < 0 || b < 0 || a == b || now - volAt < 180) return; volAt = now; pasa(if (a > b) Suceso.SUBE else Suceso.BAJA)
        }
    }
    /** Al empezar a vérsela (en el hilo del dibujo). */
    private fun despierta() {
        despiertos = true; val c = Nativo.act?.applicationContext ?: return; val h = MascotaGL.mano()
        if (!calma) try { val sm = c.getSystemService(Context.SENSOR_SERVICE) as SensorManager; sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(nivelado, it, SensorManager.SENSOR_DELAY_GAME, h) } } catch (ignored: Throwable) { }
        try { ContextCompat.registerReceiver(c, volumen, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), null, h, ContextCompat.RECEIVER_NOT_EXPORTED) } catch (ignored: Throwable) { }
    }
    /** Cuando ya no se la ve en ningún sitio: nada escuchando (en el hilo del dibujo). */
    fun descansa() {
        if (!despiertos) return; despiertos = false; estOk = false; incX = 0f; incY = 0f; val c = Nativo.act?.applicationContext ?: return
        try { (c.getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(nivelado) } catch (ignored: Throwable) { }
        try { c.unregisterReceiver(volumen) } catch (ignored: Throwable) { }
    }

    // ---------------------------------------------------------------- las pruebas y el diagnóstico
    @Volatile var ultModo = "feliz"; private set
    @Volatile var forzado = ""   // (pruebas: un modo fijo)
    @Volatile private var generoPrueba: Genero? = null; @Volatile private var pasoPrueba: Paso? = null; @Volatile private var caraPrueba: Cara? = null
    @Volatile private var golpes = 0; @Volatile private var paso = ""; @Volatile private var cara = ""; @Volatile private var gesto = ""; @Volatile private var ultSuceso = ""; @Volatile private var ultimos = ""; @Volatile private var sucesos = 0; @Volatile private var toques = 0
    @Volatile var tono = 0f; private set
    @Volatile var satur = 1f; private set
    @Volatile private var paleta = false; @Volatile private var tonoObj = 0f; @Volatile private var saturObj = 1f

    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "mascota" -> Ajustes.set("mascota", o.optBoolean("on", true))
            "mascotaColor" -> Ajustes.set("mascotaColor", o.optBoolean("on", false))
            "mascotaModo" -> { forzado = o.optString("m", ""); if (forzado.isEmpty()) actividad = SystemClock.uptimeMillis() }
            "mascotaToque" -> toque()
            // (pruebas: donde sale en grande, sin buscar el botón en Ajustes)
            "mascotaSitio" -> when (o.optString("id")) {
                "bienvenida" -> Bienvenida.open(true)
                "despertador" -> Alarma.wake(System.currentTimeMillis(), "alarm", true)
                else -> { Bienvenida.close(); Alarma.end("off") }
            }
            "mascotaPrueba" -> {
                generoPrueba = Genero.entries.firstOrNull { it.name == o.optString("genero") }; pasoPrueba = Paso.entries.firstOrNull { it.name == o.optString("paso") }; caraPrueba = Cara.entries.firstOrNull { it.name == o.optString("cara") }
                Suceso.entries.firstOrNull { it.name == o.optString("suceso") }?.let { pasa(it) }
            }
            else -> return false
        }
        return true
    }
    private fun r3(x: Float) = Math.round(x * 1000) / 1000.0
    fun natInfo(): JSONObject = JSONObject().put("v", 9).put("on", on()).put("gl", MascotaGL.vale).put("err", MascotaGL.err).put("fotogramas", MascotaGL.fotogramas).put("fps", MascotaGL.fps).put("carga", Math.round(MascotaGL.carga)).put("nivel", MascotaGL.nivel)
        .put("prepMs", MascotaGL.prepMs).put("tarjeta", MascotaGL.tarjeta).put("modo", ultModo).put("calma", calma).put("ahorro", ahorro).put("noche", r3(noche)).put("golpes", golpes).put("paso", paso).put("cara", cara).put("gesto", gesto).put("suceso", ultSuceso).put("ultimos", ultimos).put("sucesos", sucesos).put("toques", toques)
        .put("genero", cancion?.gen?.nombre ?: "").put("bpm", Math.round((cancion?.bpm ?: 0.0) * 10) / 10.0).put("ritmo", cancion?.uno?.isNaN() == false).put("vistas", vistas.size).put("seVen", vistas.count { it.lista })
        .put("color", colorOn()).put("tono", r3(tono)).put("satur", r3(satur)).put("paleta", paleta).put("tonoObj", r3(tonoObj)).put("saturObj", saturObj.toDouble())
        .put("conPortada", JSONArray(try { synchronized(Lib) { Lib.tracks.filter { !it.demo && !it.net && Lib.coverFile(it) != null }.take(4).map { it.id } } } catch (t: Throwable) { emptyList<String>() }))

    /** Medio lado de su dibujo, en radios de su cuerpo (lo demás es para el aro, los brazos y lo que flota alrededor). */
    const val CAMPO = 2.35f
}

/**
 * La boca de Nova cuando habla: se abre con lo fuerte que suena su voz en cada momento (la suya, que es un archivo) o por
 * sílabas (la voz del móvil, que avisa al empezar cada palabra). Si no se sabe, como quien habla.
 */
internal object Boca {
    private class Dicho(val mp: android.media.MediaPlayer) { @Volatile var env: FloatArray? = null; @Volatile var t0 = 0L; var visto = 0L }
    @Volatile private var d: Dicho? = null
    @Volatile private var palAt = 0L; @Volatile private var palMs = 0f; @Volatile private var palN = 1
    private var t = 0f; private var nivel = 0f
    private const val PASO = 20

    /** Empieza a sonar [f] (un WAV suyo) en [mp]. */
    fun suena(f: File?, mp: android.media.MediaPlayer) {
        val x = Dicho(mp); x.t0 = SystemClock.uptimeMillis() + 60; d = x
        if (f != null && Mascota.on()) Thread({ x.env = try { fuerza(f) } catch (t: Throwable) { null } }, "nova-boca").start()
    }
    fun calla() { d = null }
    /** La voz del móvil empieza una palabra de [letras] letras. */
    fun palabra(letras: Int) { palN = max(1, Math.round(letras / 2.5f)); palMs = 40f + 62f * letras; palAt = SystemClock.uptimeMillis() }

    /** Una palabra cantada: se abre con cada sílaba, mientras dura. */
    fun canta(letras: Int, dura: Double) { palN = max(1, Math.round(letras / 2.7f)); palMs = (dura * 940).toFloat().coerceIn(90f, 2600f); palAt = SystemClock.uptimeMillis() }
    fun cantando(now: Long, dt: Float): Float {
        val u = (now - palAt) / palMs; val x = if (u in 0f..1f) .3f + .7f * abs(sin(PI.toFloat() * palN * u)) else 0f
        nivel += (x - nivel) * (1f - exp(-dt / (if (x > nivel) .03f else .06f))); return nivel
    }

    /** Lo abierta que va, de 0 a 1 (en el hilo del dibujo). */
    fun ahora(now: Long, dt: Float, adelanto: Float): Float {
        val q = d; val env = q?.env; t += dt; val x: Float
        if (q != null && env != null) {
            // (el reproductor dice por dónde va: se mira cuatro veces por segundo)
            if (now - q.visto > 250) { q.visto = now; try { val p = q.mp.currentPosition; if (p > 0) q.t0 = now - p } catch (ignored: Throwable) { } }
            val i = ((now - q.t0) / PASO.toFloat() + adelanto * 1000 / PASO).toInt(); x = if (i in env.indices) env[i] else 0f
        } else if (now - palAt < 1200) { val u = (now - palAt) / palMs; x = if (u < 1f) abs(sin(PI.toFloat() * palN * u)) else 0f }
        else x = if (sin(t * 1.1f) > -.55f) abs(sin(t * 11f) * sin(t * 6.3f + 1f)) else 0f
        nivel += (x - nivel) * (1f - exp(-dt / (if (x > nivel) .028f else .055f))); return nivel
    }

    /** Lo fuerte que suena cada 20 milésimas, de 0 a 1 (16 bits, uno o dos canales). */
    private fun fuerza(f: File): FloatArray? {
        java.io.RandomAccessFile(f, "r").use { r ->
            val map = r.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, min(r.length(), 40_000_000L)).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            if (map.limit() < 48 || map.getInt(0) != 0x46464952) return null
            var p = 12; var ch = 1; var sr = 0; var ini = 0; var fin = 0
            while (p + 8 <= map.limit()) { val id = map.getInt(p); val n = map.getInt(p + 4); if (id == 0x20746d66) { ch = map.getShort(p + 10).toInt().coerceIn(1, 8); sr = map.getInt(p + 12); if (map.getShort(p + 22).toInt() != 16) return null } else if (id == 0x61746164) { ini = p + 8; fin = if (n <= 0) map.limit() else min(map.limit().toLong(), ini.toLong() + n).toInt(); break }; if (n < 0) return null; p += 8 + n + (n and 1) }
            if (sr < 4000 || ini == 0) return null
            val paso = sr * PASO / 1000; val n = (fin - ini) / 2 / ch / paso; val o = FloatArray(n)
            for (i in 0 until n) { var s = 0.0; var c = 0; var k = 0; while (k < paso) { val v = map.getShort(ini + (i * paso + k) * ch * 2) / 32768.0; s += v * v; c++; k += 2 }; val db = 10 * log10(s / max(1, c) + 1e-9); o[i] = (((db + 40) / 27).coerceIn(0.0, 1.0)).toFloat() }
            return o
        }
    }
}

/**
 * Nova, con cuerpo y animada. [tam]: lo que mide de lado su dibujo (su cuerpo es algo menos de la mitad: el resto es para el
 * aro, los brazos y lo que flota alrededor); [toque]: si reacciona al tocarla o acariciarla; [claro]: si lo de detrás es
 * claro; [estreno]: si al abrir Órbita la trae la animación ([Estreno]); [activa]: si se ve (si algo la tapa, se queda quieta y no
 * gasta).
 */
@Composable
internal fun NovaMascota(tam: Dp, modifier: Modifier = Modifier, toque: Boolean = false, claro: Boolean = UiState.look.light, estreno: Boolean = false, activa: () -> Boolean = { true }) {
    val act by rememberUpdatedState(activa)
    var m = modifier.size(tam).semantics { contentDescription = "Nova" }
    if (toque) m = m.pointerInput(Unit) { mimos() }
    if (!MascotaGL.vale) { MascotaSencilla(m) { act() }; return }
    // (aparece creciendo desde pequeña cuando llega su primer dibujo; las siguientes veces, solo un fundido)
    val sale = remember { Animatable(0f) }; val cs = rememberCoroutineScope()
    val vista = remember { arrayOfNulls<MascotaVista>(1) }
    Box(m) {
        AndroidView(factory = { c -> MascotaVista(c).also { v ->
                vista[0] = v; v.activa(act())
                v.alPrimero = { Estreno.novaLista(); cs.launch { if (estreno && Estreno.esperando) { estrenada = true; if (Estreno.obra == null) sale.snapTo(1f) else sale.animateTo(1f, tween(180)) } else if (estrenada || Mascota.calma) sale.animateTo(1f, tween(180)) else { estrenada = true; sale.animateTo(1f, spring(dampingRatio = .52f, stiffness = 210f)) } } }
            } },
            modifier = Modifier.matchParentSize().graphicsLayer { val x = sale.value; alpha = (x * 1.7f).coerceIn(.01f, 1f); val s = if (estrenada && x < 1f || x > 1f) .7f + .3f * x else 1f; scaleX = s; scaleY = s },
            update = { it.claro = claro })
    }
    LaunchedEffect(Unit) { snapshotFlow { act() }.collect { vista[0]?.activa(it) } }
}
private var estrenada = false

/** Tocarla (un toque: reacciona), dejar el dedo encima o pasarlo de lado a lado (la acaricias). Hacia arriba y abajo, la lista se mueve como siempre. */
private suspend fun PointerInputScope.mimos() = awaitEachGesture {
    val d = awaitFirstDown(requireUnconsumed = false); val r = size.width / (2 * Mascota.CAMPO)
    fun x(p: Offset) = (p.x - size.width / 2f) / r
    fun y(p: Offset) = (size.height / 2f - p.y) / r
    if (hypot(x(d.position), y(d.position)) > 1.6f) return@awaitEachGesture
    var p = d.position; var mimo = false; var ult = 0L
    while (true) {
        val ev = withTimeoutOrNull(if (mimo) 200L else 430L) { awaitPointerEvent() }
        if (ev == null) mimo = true else {
            val c = ev.changes.firstOrNull { it.id == d.id } ?: break
            if (c.isConsumed) break
            p = c.position
            if (!c.pressed) { if (!mimo) Mascota.toque(x(p), y(p)); c.consume(); break }
            val dx = abs(p.x - d.position.x); val dy = abs(p.y - d.position.y); val s = viewConfiguration.touchSlop
            if (!mimo) { if (dy > s && dy >= dx) break; if (dx > s) mimo = true }
            if (mimo) c.consume()
        }
        val now = SystemClock.uptimeMillis(); if (mimo && now - ult > 850) { ult = now; Mascota.pasa(Suceso.CARICIA, x(p), y(p)) }
    }
}

// ---------------------------------------------------------------- la sencilla
/** Lo que se va suavizando de un fotograma a otro (en la sencilla). */
private class MascotaSt { var t = 0f; var prev = 0L; var think = 0f; var sleep = 0f; var talk = 0f; var blink = 0f; var sigue = 2f; var beat = 0f; var visto: ByteArray? = null }

/** Si este móvil no puede con la de verdad (sin OpenGL ES 3.0): la misma Nova con formas sencillas, a 20 fotogramas por segundo. */
@Composable
private fun MascotaSencilla(modifier: Modifier, activa: () -> Boolean) {
    val st = remember { MascotaSt() }; var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) if (activa()) { withFrameNanos { tick = it / 1_000_000L }; delay(50) } else { st.prev = 0L; reposa(400) } }
    Canvas(modifier) {
        val now = tick; if (now == 0L) return@Canvas
        val dt = if (st.prev == 0L) 0f else ((now - st.prev).coerceIn(0L, 500L)) / 1000f; st.prev = now; st.t += dt
        val m = Mascota.modo(SystemClock.uptimeMillis()); val k = 1f - exp(-dt / .25f)
        st.think += ((if (m == "piensa" || m == "escucha") 1f else 0f) - st.think) * k; st.sleep += ((if (m == "duerme") 1f else 0f) - st.sleep) * k
        st.talk = if (m == "habla") Boca.ahora(SystemClock.uptimeMillis(), dt, 0f) else 0f
        st.beat *= exp(-dt * 7f); if (m == "baila") { Espectro.use(); val sp = Espectro.now(); if (sp != null && sp !== st.visto && sp.size >= 776) { st.visto = sp; if (sp[774].toInt() and 1 != 0) st.beat = 1f } }
        if (st.t > st.sigue + .16f) st.sigue = st.t + 2.2f + (Math.random() * 2.5).toFloat(); st.blink = if (st.t > st.sigue) sin((st.t - st.sigue) / .16f * PI.toFloat()) else 0f
        mascotaSencilla(st.t, st.beat, st)
    }
}
private fun DrawScope.mascotaSencilla(t: Float, beat: Float, st: MascotaSt) {
    val w = size.minDimension; val c = Offset(size.width / 2f, size.height / 2f - w * (0.03f + 0.015f * sin(t * 1.3f) - beat * 0.02f))
    val r = w * 0.24f * (1f + 0.015f * sin(t * 1.6f)) * (1f + beat * 0.04f)
    val dim = 1f - st.sleep * 0.35f
    fun T(c: Long) = Color(c)
    // el halo y la luz del suelo
    drawCircle(Brush.radialGradient(listOf(T(0xFF2F5BFF).copy(alpha = .45f * dim), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
    drawOval(Brush.radialGradient(listOf(T(0xFF2A4BFF).copy(alpha = .5f * dim), Color.Transparent), Offset(size.width / 2f, size.height * 0.84f), w * 0.3f),
        Offset(size.width / 2f - w * 0.3f, size.height * 0.84f - w * 0.035f), Size(w * 0.6f, w * 0.07f))
    val ring = Brush.linearGradient(listOf(T(0xFFB07CFF), T(0xFF55F0FF), T(0xFF55F0FF)), Offset(c.x - w * 0.4f, c.y), Offset(c.x + w * 0.4f, c.y))
    val rw = w * 0.82f; val rh = rw * 0.24f
    // anillo de atrás, cuerpo, anillo de delante
    rotate(-18f, c) { drawArc(ring, 180f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2 + r * 0.2f), Size(rw, rh), style = Stroke(w * 0.012f), alpha = .8f * dim) }
    drawCircle(Brush.radialGradient(listOf(T(0xFF061A70), T(0xFF0A2AB0), T(0xFF1E5BFF), T(0xFF7FE8FF)), Offset(c.x, c.y), r * 1.02f), r, c, alpha = dim)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .3f), Color.Transparent), Offset(c.x - r * 0.4f, c.y - r * 0.45f), r * 0.4f), r * 0.4f, Offset(c.x - r * 0.4f, c.y - r * 0.45f))
    rotate(-18f, c) { drawArc(ring, 0f, 180f, false, Offset(c.x - rw / 2, c.y - rh / 2 + r * 0.2f), Size(rw, rh), style = Stroke(w * 0.014f), alpha = dim) }
    // la cara
    val face = T(0xFFBFF6FF)
    val ey = c.y - r * 0.18f - st.think * r * 0.1f; val ex = r * 0.42f
    for (s in listOf(-1f, 1f)) {
        val ec = Offset(c.x + s * ex, ey)
        when {
            st.sleep > 0.5f -> drawArc(face, 20f, 140f, false, Offset(ec.x - r * 0.16f, ec.y - r * 0.2f), Size(r * 0.32f, r * 0.2f), style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            st.think > 0.5f -> drawCircle(face, r * 0.08f, ec)
            else -> drawArc(face, 200f, 140f, false, Offset(ec.x - r * 0.17f, ec.y - r * 0.1f), Size(r * 0.34f, r * 0.3f * (1f - st.blink * 0.8f)), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
        }
    }
    val mc = Offset(c.x, c.y + r * 0.14f)
    if (st.sleep > 0.5f) drawLine(face, Offset(mc.x - r * 0.05f, mc.y), Offset(mc.x + r * 0.05f, mc.y), r * 0.03f, StrokeCap.Round)
    else if (st.think > 0.5f) drawCircle(face, r * 0.05f, mc)
    else drawArc(T(0xFFC9B8FF), 0f, 180f, true, Offset(mc.x - r * 0.15f, mc.y - r * 0.12f), Size(r * 0.3f, r * (0.24f + st.talk * 0.25f)))
}
