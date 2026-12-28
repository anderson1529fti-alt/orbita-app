package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * 9.0 beta 6 · «Dibuja tu noche», con tu música: la curva que has trazado, las canciones que la siguen ([Senda]) y, mientras suena, por dónde va.
 * La noche es la cola de siempre con su nombre ([SRC]), así que se puede saltar, repetir, colar una o quitarla: lo que viene se recoloca solo y, si se
 * queda corta, Nova la completa por donde dice la curva. Lo que ha sonado ya no cambia. Todo, en el hilo de la pantalla; pensar, aparte.
 */
internal object Velada {
    /** El nombre de su cola ([Player.source]): solo se lo pone ella. */
    const val SRC = "noche"
    /** Su ventana. */
    const val VENTANA = "noche"
    /** La forma de la que has dibujado tú. */
    const val MIA = "mia"
    private val main = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "orbita-velada").apply { priority = 3 } }
    private val azar = Random(System.nanoTime())

    // ---------------------------------------------------------------- lo que se ve
    /** La curva, y la forma de la que sale ([Senda.FORMAS], o [MIA]). */
    var curva by mutableStateOf(Senda.FORMAS[1].curva); private set
    var forma by mutableStateOf(Senda.FORMAS[1].id); private set
    /** Lo que has pedido que dure, y lo que va a durar de verdad: de punta a punta de la curva, en segundos. */
    var seg by mutableDoubleStateOf(10800.0); private set
    var largo by mutableDoubleStateOf(10800.0); private set
    /** Las canciones, cada una en su rato: las que han sonado, la de ahora y las que vienen. */
    var puestas by mutableStateOf<List<Senda.Puesta>>(emptyList()); private set
    /** Una más cada vez que salen otras: las filas y las portadas vuelven a entrar. */
    var tanda by mutableIntStateOf(0); private set
    /** Los segundos de música que hay para elegir (−1: aún no se sabe), y cuántas canciones no ha escuchado Nova todavía. */
    var cabe by mutableDoubleStateOf(-1.0); private set
    var sinOir by mutableIntStateOf(0); private set
    /** Cuántas canciones hay para elegir (−1: aún no se sabe). */
    var hay by mutableIntStateOf(-1); private set
    var pensando by mutableStateOf(false); private set
    /** Es lo que suena (o está en pausa); cuántas van, con la de ahora, y los segundos que lleva. */
    var viva by mutableStateOf(false); private set
    var sonadas by mutableIntStateOf(0); private set
    var van by mutableDoubleStateOf(0.0); private set
    /** A qué hora empieza la curva (la del móvil). Si la pausas, se retrasa contigo. */
    var desde by mutableLongStateOf(0L); private set

    // ---------------------------------------------------------------- lo que sabe
    private var todas: List<Senda.Cancion> = emptyList(); private var por: Map<String, Senda.Cancion> = emptyMap()
    private var marcha = Senda.Marcha()
    /** Las que ha puesto Nova en la cola, detrás de la de ahora (las demás que haya ahí las has colado tú). */
    private var mias: List<String> = emptyList()
    /** Las que ya te ha enseñado («Otras»), y las que has quitado o te has saltado: esas, esta noche, no vuelven. */
    private val vistas = HashSet<String>(); private val quitadas = HashSet<String>(); private val vistasEn = HashMap<Int, Set<String>>()
    private var gen = 0; private var otra = false; private var quiere: (() -> Unit)? = null; private var rehecha = -1; private var tocada = false
    private var mando = false; private var avisada = false; private var ult = 0L; private var suena = false; private var apuntado = 0L
    /** Lo que dirá Nova en cada una, para no decirlo de otra manera si se recoloca (ya lo puede tener dicho). */
    private var frases: Map<String, Pair<String, String>> = emptyMap(); private var cima = false

    private fun aparte(f: () -> Unit) = hilo.execute { try { f() } catch (t: Throwable) { Nativo.note("noche: ${t.javaClass.simpleName}: ${t.message}"); main.post { pensando = false } } }
    private fun cancion(id: String): Senda.Cancion? = por[id] ?: Lib.byId(id)?.let { Senda.Cancion(Cerebro.pieza(it), it.duration) }
    private fun hora(ms: Long): Int = Calendar.getInstance(Memoria.tz).let { it.timeInMillis = ms; it.get(Calendar.HOUR_OF_DAY) }
    /** «noche», «tarde» o «mañana»: el rato en que empieza. */
    fun rato(): String = Senda.rato(hora(desde))
    /** La hora a la que acaba: «las 2:10». */
    fun hasta(): String { val c = Calendar.getInstance(Memoria.tz); c.timeInMillis = desde + ((puestas.lastOrNull()?.b ?: largo) * 1000).toLong(); return hora(c) }
    /** La hora a la que empieza la [i]: «23:40». */
    fun cuando(p: Senda.Puesta): String { val c = Calendar.getInstance(Memoria.tz); c.timeInMillis = desde + (p.a * 1000).toLong(); return "${c.get(Calendar.HOUR_OF_DAY)}:${Momento.pad(c.get(Calendar.MINUTE))}" }
    private fun hora(c: Calendar): String { val h = c.get(Calendar.HOUR_OF_DAY); return (if (h == 1) "la " else "las ") + "$h:${Momento.pad(c.get(Calendar.MINUTE))}" }
    /** De dónde viene lo que suena, en el reproductor. */
    fun deDonde(): String = if (puestas.size < 2) "Tu ${rato()}" else "Tu ${rato()}, hasta ${hasta()}"
    /** Por dónde va, de 0 a 1. (Con [van], que avisa a la pantalla cuando cambia.) */
    fun va(): Double = if (viva && largo > 0) (van / largo).coerceIn(0.0, 1.0) else 0.0

    // ---------------------------------------------------------------- prepararla
    /** Con qué se hace: las tuyas que sirven, con lo que Nova sabe de cada una (tarda: aparte). */
    private fun lee(l: List<Track>, luego: () -> Unit) {
        val ahora = System.currentTimeMillis()
        aparte {
            val g = Cerebro.gusto(l); val c = l.map { Senda.Cancion(Cerebro.pieza(it, MezclaDj.gusta(it, g, ahora)), it.duration) }
            main.post { todas = c; por = c.associateBy { it.id }; cabe = Senda.cabe(c); hay = c.size; sinOir = c.count { it.p.e == null }; luego() }
        }
    }
    /** De lo que se puede elegir, lo más parecido a [s] sin pasarse. */
    private fun ajusta(s: Double): Double = duraciones().let { l -> l.lastOrNull { it <= s * 1.01 } ?: l.firstOrNull() ?: s }
    /** Lo que puede durar; si ya suena, solo lo que aún no ha pasado. */
    fun duraciones(): List<Double> = Senda.duraciones(cabe).let { l -> if (viva) l.filter { it > marcha.van + 600 || it == seg } else l }

    /** Se abre su hoja: como la dejaste hace un rato o, si no, con la curva que pega a esta hora. Si está sonando, tal como va. */
    fun entra() {
        if (viva) { if (todas.isEmpty()) lee(MezclaDj.tuyas()) { recoloca() }; return }
        val ahora = System.currentTimeMillis()
        if (!tocada || ahora - desde > 4 * 3600_000L) { val (f, s) = Senda.deSerie(hora(ahora)); forma = f; curva = Senda.FORMAS.first { it.id == f }.curva; seg = s; tocada = false; vistas.clear(); puestas = emptyList() }
        quitadas.clear(); desde = ahora; lee(MezclaDj.tuyas()) { if (!viva) { seg = ajusta(seg); rehaz() } }
    }
    /** Con la hoja abierta y sin sonar: la curva empieza ahora, no cuando la abriste. */
    fun enHora() { if (!viva) desde = System.currentTimeMillis() }

    // ---------------------------------------------------------------- rellenarla
    private fun porDelante(): List<String> = Player.queue.drop(Player.qi + 1)
    /** Lo que has colado tú en la cola: detrás de la que suena, y al final del todo. */
    private fun ajenas(): Pair<List<String>, List<String>> { val m = mias.toHashSet(); val q = porDelante(); val z = if (q.none { it in m }) emptyList() else q.takeLastWhile { it !in m }; return q.dropLast(z.size).filter { it !in m } to z }
    /** Lo que no se toca: lo que ha sonado, la de ahora y las que has colado detrás. */
    private fun fijas(): List<Senda.Puesta> = if (!viva) emptyList() else Senda.siguen(todas, marcha.hechas, ajenas().first.mapNotNull { cancion(it) }, curva, largo)
    /** Rellena lo que falta (si no suena, entera). [otras]: que no se queden las que había. */
    private fun rehaz(otras: Boolean = false) {
        val my = ++gen; val fijo = fijas(); val ya = fijo.mapTo(HashSet()) { it.id }; val l = todas.filter { it.id !in quitadas || it.id in ya }; val c = curva; val s = seg; val no = HashSet(vistas); val r = Random(azar.nextLong())
        val antes = if (otras) emptyList() else puestas.drop(fijo.size); pensando = true; otra = otras
        aparte {
            val q = Senda.rellena(l, c, s, r, no, antes, fijo); val z = Senda.largo(l, fijo, s); val ids = l.mapTo(HashSet()) { it.id }; val n = fijo.count { it.id in ids }
            main.post {
                if (my != gen) return@post
                pensando = false; largo = z; vistasEn.clear(); puestas = fijo + q.drop(n); vistas.addAll(puestas.map { it.id }); if (otras) tanda++
                if (viva) manda(); quiere?.let { quiere = null; it() }
            }
        }
    }
    /** Lo que viene, a la cola. */
    private fun manda() {
        if (Player.source != SRC) return
        val n = marcha.hechas.size; val (d, z) = ajenas(); val m = puestas.drop(n + d.size).map { it.id }.filter { Lib.byId(it) != null }
        mias = m; mando = true; try { Player.replaceAhead(d + m + z) } finally { mando = false }
        if (z.isNotEmpty()) recoloca(); presenta(); apunta()
    }
    /** Las mismas, cada una en su rato de ahora. */
    private fun recoloca() { if (!viva) return; largo = Senda.largo(todas.filter { it.id !in quitadas }, marcha.hechas, seg).let { if (it > 0) it else seg }; puestas = Senda.siguen(todas, marcha.hechas, porDelante().mapNotNull { cancion(it) }, curva, largo) }

    // ---------------------------------------------------------------- lo que se toca
    /** El dedo va de un punto a otro (de 0 a 1; la y, hacia arriba). Lo que ya ha sonado no se mueve. */
    fun pinta(x0: Float, y0: Float, x1: Float, y1: Float) { val z = pincel ?: Senda.Pincel(curva, if (viva) va().toFloat() + .01f else 0f).also { pincel = it }; val c = z.pasa(x0, y0, x1, y1); if (z.toca) { curva = c; if (forma != MIA) forma = MIA } }
    private var pincel: Senda.Pincel? = null
    /** Se levanta el dedo. */
    fun suelta() { val z = pincel ?: return; pincel = null; if (!z.toca) return; curva = z.acaba(); tocada = true; Prefs.set("veladaMia", Senda.escribe(curva)); rehaz() }
    /** La última que dibujaste (null: ninguna todavía). */
    fun mia(): FloatArray? = Senda.lee(Prefs.str("veladaMia", ""))
    /** Una de las formas ya hechas, o la última tuya: si suena, de aquí en adelante. */
    fun elige(id: String) { val c = (if (id == MIA) mia() else Senda.FORMAS.firstOrNull { it.id == id }?.curva) ?: return; curva = Senda.desde(curva, c, va()); forma = id; tocada = true; rehaz() }
    fun dura(s: Double) {
        if (abs(s - seg) < 1) return
        val z = Senda.largo(todas, fijas(), s); if (viva && z > 0) curva = Senda.estira(curva, va(), (marcha.van / z).coerceIn(0.0, 1.0)); seg = s; if (!viva) largo = z; tocada = true; rehaz()
    }
    /** «Más movida», «más tranquila»: lo que queda, más arriba o más abajo. */
    fun mas(cuanto: Double) { curva = Senda.inclina(curva, cuanto, va()); forma = MIA; tocada = true; rehaz() }
    /** Otras canciones para la misma curva. */
    fun otras() {
        if (pensando) return
        // (cuando ya las has visto casi todas, otra vez desde el principio: solo se descartan las que hay ahora)
        val van = puestas.mapTo(HashSet()) { it.id }; vistas.addAll(van); if (todas.sumOf { if (it.id in vistas) 0.0 else it.dur } < (largo - marcha.van) * 1.1) { vistas.clear(); vistas.addAll(van) }
        rehaz(otras = true)
    }
    /** Otra en el sitio [i], que vaya bien entre las de al lado. */
    fun cambia(i: Int) {
        val p = puestas; if (pensando || i !in p.indices || viva && i < marcha.hechas.size) return
        val l = todas.filter { it.id !in quitadas }; val c = curva; val z = largo; val no = (vistasEn[i] ?: emptySet()) + p[i].id; val my = ++gen
        aparte {
            var fuera = no; var q = Senda.cambia(l, p, c, z, i, fuera); if (q === p && no.size > 1) { fuera = setOf(p[i].id); q = Senda.cambia(l, p, c, z, i, fuera) }   // (han pasado todas por ahí: otra vuelta)
            main.post {
                if (my != gen) return@post
                if (q === p) { Nativo.toast("No tienes otra que vaya bien ahí"); return@post }
                vistasEn[i] = fuera + q[i].id; if (!viva) { puestas = q; return@post }
                // (sonando, cada una tiene su hora de verdad: de aquí solo sale cuál va)
                val m = porDelante().toMutableList(); val k = i - marcha.hechas.size; if (m.getOrNull(k) != p[i].id) return@post
                m[k] = q[i].id; mias = mias.map { if (it == p[i].id) q[i].id else it }; mando = true; try { Player.replaceAhead(m) } finally { mando = false }; recoloca(); presenta(); apunta()
            }
        }
    }

    // ---------------------------------------------------------------- mientras suena
    /** Escucharla; si ya es lo que suena, pausa y sigue. */
    fun escucha() { if (viva) { Player.toggle(); return }; if (pensando) { quiere = { escucha() }; return }; empieza(Cerebro.pickFresh(if (forma == MIA) listOf("Tu ${rato()}, tal como la has dibujado.", "Allá va tu ${rato()}, hasta ${hasta()}.") else listOf("Allá va tu ${rato()}, hasta ${hasta()}.", "Empieza tu ${rato()}."))) }
    private fun empieza(saludo: String?) {
        val ids = puestas.map { it.id }.filter { Lib.byId(it) != null }; if (ids.isEmpty()) return
        gen++; marcha = Senda.Marcha(); sonadas = 0; van = 0.0; mias = ids.drop(1); rehecha = -1; ult = 0L; frases = emptyMap(); cima = false; desde = System.currentTimeMillis()
        Nova.mixName = null; Player.playQueue(ids, 0, SRC, saludo?.let { it to "saludo" }, dice())
    }
    /** Empieza una canción, o queda puesta en pausa: si es la noche lo que suena, sigue por ella; si has puesto otra cosa, se acaba. (La llama el reproductor.) */
    fun pasa(t: Track) {
        if (Player.source != SRC) { if (viva) deja(); return }
        val ya = SystemClock.elapsedRealtime(); if (suena && ult > 0) marcha.corre((ya - ult) / 1000.0); ult = ya
        val n = marcha.hechas.size; val p = puestas.drop(max(0, n - 1)).firstOrNull { it.id == t.id } ?: Senda.siguen(todas, marcha.hechas, listOf(cancion(t.id) ?: Senda.Cancion(Cerebro.pieza(t), t.duration)), curva, largo).last()
        marcha.pasa(p); viva = true; suena = Player.playing; sonadas = marcha.hechas.size; frases[t.id]?.let { if (it.first == "cima") cima = true }; enSuHora(); sigue(); apunta()
    }
    /** Cada vuelta del reloj del reproductor: por dónde va la de ahora. */
    fun tic(pos: Double, dur: Double) {
        if (!viva) return
        val ya = SystemClock.elapsedRealtime(); val dt = if (ult > 0) (ya - ult) / 1000.0 else 1.0; if (dt < .9) return
        ult = ya; suena = Player.playing; if (dur > 0) marcha.suena(dt, pos, dur); enSuHora(); if (suena && ya - apuntado > 30_000) apunta()
        // (si la has adelantado o atrasado, lo que viene cambia de hora)
        val b = marcha.hechas.lastOrNull()?.b ?: return; if (abs((puestas.getOrNull(marcha.hechas.size - 1)?.b ?: b) - b) > 8) recoloca()
    }
    private fun enSuHora() { van = marcha.van; val d = System.currentTimeMillis() - (van * 1000).toLong(); if (abs(d - desde) > 25_000) desde = d }
    /** Ha cambiado la cola: la has tocado tú, u otra cosa la ha hecho suya. (Un instante después, cuando ya se sabe de quién es.) */
    fun cola() {
        if (!viva || mando) return
        if (pensando) gen++   // (lo que estaba pensando era para la cola de antes)
        if (avisada) return
        avisada = true; main.post { avisada = false; if (viva) { if (Player.source != SRC) deja() else if (porDelante().isEmpty() && mias.any { it != Player.current()?.id }) { deja(); Player.setSource("library") } else sigue() } }
    }
    /** Lo que hay en la cola es lo que manda: se recoloca y, si la noche se ha quedado corta o larga, se rellena otra vez lo que falta (una vez por canción como mucho). */
    private fun sigue() {
        val q = porDelante().toHashSet(); val ya = marcha.hechas.mapTo(HashSet()) { it.id }; for (x in mias) if (x !in q && x !in ya) quitadas.add(x)
        mias = mias.filter { it in q }; if (pensando) { rehaz(otra); return }
        recoloca(); val estan = puestas.mapTo(HashSet()) { it.id }; val quedan = todas.sumOf { if (it.id in estan || it.id in quitadas) 0.0 else it.dur }
        if (todas.isNotEmpty() && Senda.cojea(puestas, seg, quedan) && rehecha != marcha.hechas.size) { rehecha = marcha.hechas.size; rehaz() } else presenta()
    }
    /** Ha acabado la última. */
    fun acaba() { if (viva && Player.source == SRC) { deja(); Player.setSource("library") } }
    private fun deja() { gen++; viva = false; pensando = false; quiere = null; marcha = Senda.Marcha(); sonadas = 0; van = 0.0; mias = emptyList(); tocada = true; Prefs.del("velada"); Player.intros = Player.intros.filter { (k, v) -> frases[k]?.second != v } }

    // ---------------------------------------------------------------- lo que dice Nova
    private fun presenta() { if (viva && Player.source == SRC) Player.intros = dice() }
    /** En cuál dice por dónde va la noche ([Senda.dichos]), y qué: lo que ya tenía pensado para una, se queda. */
    private fun dice(): Map<String, String> {
        val n = marcha.hechas.size; val r = rato(); val l = Senda.dichos(puestas).filter { (i, q) -> i >= max(1, n) && !(q == "cima" && cima) }
        frases = l.associate { (i, q) ->
            val id = puestas[i].id; id to (frases[id]?.takeIf { it.first == q } ?: (q to Cerebro.pickFresh(when (q) {
                "sube" -> listOf("A partir de aquí vamos subiendo.", "Ahora toca ir a más.", "Empieza la subida.")
                "cima" -> listOf("Estamos en lo más alto de la curva.", "Arriba del todo. Esto es lo más movido que viene.", "Hasta aquí sube tu $r: a disfrutarlo.")
                "baja" -> listOf("Ahora toca bajar, poco a poco.", "Vamos aflojando.", "Bajamos un poco el ritmo.")
                else -> listOf("Con esta se acaba tu $r.", "La última de tu $r.")
            })))
        }
        return frases.mapValues { it.value.second }
    }

    // ---------------------------------------------------------------- con palabras, y guardarla
    /** «Dos horas de menos a más», «dibuja mi noche»: lo que se ha entendido de [texto]. */
    fun pide(z: Trazado, texto: String) {
        if (!z.abre && viva) deja()
        if (!viva) { val h = hora(System.currentTimeMillis()); if (z.curva != null) { curva = z.curva; forma = MIA }; if (z.curva != null || z.seg != null) { seg = z.seg ?: Senda.deSerie(h).second; tocada = true; desde = System.currentTimeMillis(); vistas.clear(); puestas = emptyList() } }
        else { z.seg?.let { dura(ajusta(it)) }; z.curva?.let { curva = Senda.desde(curva, it, va()); forma = MIA; rehaz() } }
        if (z.abre) { entra(); Ordenes.say(if (viva) "Aquí la tienes: lo que queda se puede volver a dibujar." else "Traza con el dedo cómo quieres que suba y baje. Yo pongo las canciones."); Ventanas.open(VENTANA); return }
        quitadas.clear(); lee(Cerebro.cumplen(texto, MezclaDj.tuyas())) {
            if (todas.size < 3) { Ordenes.say("Para eso me hacen falta más canciones tuyas."); return@lee }
            seg = ajusta(seg); quiere = { empieza(null); Ordenes.say("Hecho: ${Discoteca.canciones(puestas.size)}, hasta ${hasta()}.") }; rehaz()
        }
    }
    /** Se queda en tus listas, con su nombre: «Noche del sábado». */
    fun guarda() {
        val ids = puestas.map { it.id }.filter { Lib.byId(it)?.net == false }.distinct(); if (ids.isEmpty()) return
        // (la que empieza de madrugada es de la noche de antes)
        val c = Calendar.getInstance(Memoria.tz); c.timeInMillis = desde; if (c.get(Calendar.HOUR_OF_DAY) < 6) c.add(Calendar.DAY_OF_YEAR, -1)
        Montones.crea(Montones.libre("${Cerebro.cap(rato())} del ${DIAS[c.get(Calendar.DAY_OF_WEEK) - 1]}"), ids); Nativo.toast("Guardada en tus listas")
    }
    private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

    // ---------------------------------------------------------------- al cerrar y volver a abrir Órbita
    fun apunta() {
        if (!viva) return; apuntado = SystemClock.elapsedRealtime()
        Prefs.set("velada", linkedMapOf("c" to Senda.escribe(curva), "f" to forma, "s" to seg, "v" to marcha.van, "h" to marcha.hechas.map { listOf(it.id, it.a, it.b, it.quiere, it.tiene) }, "m" to mias, "q" to quitadas.toList()))
    }
    /** Lo que sonaba era una noche: la curva y por dónde iba. (La llama el reproductor, con la cola ya puesta.) */
    fun vuelve() {
        if (Player.source != SRC || viva) return
        val o = Json.obj(Prefs.get("velada")); val c = Senda.lee(Json.s(o?.get("c"))); if (o == null || c == null) { Player.setSource("library"); return }
        fun textos(k: String) = Json.list(o[k])?.map { Json.s(it) } ?: emptyList()
        curva = c; forma = Json.s(o["f"]).ifEmpty { MIA }; seg = Json.d(o["s"]).let { if (it > 0) it else 3600.0 }; largo = seg; tocada = true; mias = textos("m"); quitadas.clear(); quitadas.addAll(textos("q"))
        val h = Json.list(o["h"])?.mapNotNull { x -> Json.list(x)?.takeIf { it.size == 5 }?.let { Senda.Puesta(Json.s(it[0]), Json.d(it[1]), Json.d(it[2]), Json.d(it[3]), Json.d(it[4])) } } ?: emptyList()
        marcha = Senda.Marcha(h, Json.d(o["v"])); viva = true; sonadas = h.size; ult = 0L; suena = false; enSuHora(); recoloca()
        // (lo que sabe de cada canción, cuando Órbita ya esté abierta del todo)
        main.postDelayed({ if (viva && todas.isEmpty()) lee(MezclaDj.tuyas()) { if (viva) sigue() } }, 5000)
    }

    /** (pruebas) */
    fun olvida() { gen++; viva = false; pensando = false; todas = emptyList(); por = emptyMap(); marcha = Senda.Marcha(); puestas = emptyList(); mias = emptyList(); sonadas = 0; van = 0.0; frases = emptyMap(); quitadas.clear(); vistas.clear(); tocada = false }
    fun info(): JSONObject = JSONObject().put("viva", viva).put("forma", forma).put("seg", seg).put("largo", largo).put("n", puestas.size).put("sonadas", sonadas).put("van", van).put("cabe", cabe).put("hay", hay).put("sinOir", sinOir).put("pensando", pensando).put("tanda", tanda)
        .put("ids", JSONArray(puestas.map { it.id })).put("a", JSONArray(puestas.map { it.a.toInt() })).put("quiere", JSONArray(puestas.map { (it.quiere * 100).toInt() })).put("tiene", JSONArray(puestas.map { (it.tiene * 100).toInt() })).put("curva", Senda.escribe(curva))
        .put("hasta", hasta()).put("dice", deDonde()).put("frases", JSONObject(frases.mapValues { it.value.first + ": " + it.value.second })).put("duraciones", JSONArray(duraciones().map { it.toInt() }))
}
