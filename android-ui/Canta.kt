package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * 9.0 · El apartado de Karaoke: qué se puede cantar de tu música y lo que se sabe de cada canción (tu mejor nota, hasta dónde
 * llega su voz, lo deprisa que se canta), la que está en el escenario, tu voz, la fiesta y tus grabaciones. Las cuentas son de
 * [Cancionero]; aquí se leen los datos, en su hilo (con miles de canciones la pantalla no espera), y se guarda lo que cambia.
 */
internal object Canta {
    private val main = Handler(Looper.getMainLooper())
    private fun hilo(n: String) = Executors.newSingleThreadExecutor { r -> Thread(r, n).apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }
    private val lector = hilo("orbita-canta"); private val letrista = hilo("orbita-canta-letra")

    /** Una actuación tuya guardada. [puntos]: su nota (-1: sin nota); [onda]: lo fuerte que suena en 24 trozos (de 0 a 1). */
    class Toma(val id: String, val titulo: String, val puntos: Int, val ms: Long, val onda: FloatArray?)
    /** Todo lo que enseña la pantalla, leído de una vez. */
    class Libro(val fichas: List<Ficha>, val orden: List<String>, val razon: Map<String, String>, val filtros: List<String>, val podio: List<Ficha>, val tomas: List<Toma>, val tes: Tesitura?) {
        val porId: Map<String, Ficha> = fichas.associateBy { it.id }
    }
    var libro by mutableStateOf<Libro?>(null); private set

    /** La canción del escenario, y por qué lado ha salido (1: la siguiente; -1: la de antes; 0: sin moverse). */
    var id by mutableStateOf(""); private set
    var lado = 0; private set
    /** Lo que se ve en el cancionero: el filtro ("": el primero que haya), lo que se busca y si están todas o las primeras. */
    var filtro by mutableStateOf(""); private set
    var busca by mutableStateOf(""); var enteras by mutableStateOf(false)
    fun filtroVa(): String { val l = libro?.filtros ?: return "todas"; return if (filtro in l) filtro else l.first() }
    fun filtra(k: String) { busca = ""; enteras = false; vistas.clear(); tanda++; filtro = k }
    /** Las del cancionero, con el filtro y lo que se busca (la misma lista mientras no cambie nada). */
    fun filas(): List<Ficha> {
        val l = libro ?: return emptyList(); val k = listOf(l, filtroVa(), busca); if (filasDe == k) return filasL
        filasL = Cancionero.filtra(l.fichas, filtroVa(), busca, l.tes); filasDe = k; return filasL
    }
    private var filasDe: List<Any>? = null; private var filasL: List<Ficha> = emptyList()
    /** Las filas que ya se han visto entrar (al volver a pasar por ellas no se mueven); [tanda]: cambia con el filtro. */
    private val vistas = HashSet<String>(); var tanda by mutableIntStateOf(0); private set
    fun nueva(i: String): Boolean = vistas.add(i)
    var fiesta by mutableStateOf(Fiesta()); private set
    private var leida = false; private var sonaba = ""

    // ---------------------------------------------------------------- dónde se canta
    /** Se ha empezado a cantar desde aquí: el escenario crece en su sitio, sin abrir ninguna ventana (lo dice [Karaoke.open]). */
    var enTab by mutableStateOf(false)
    /** Lo que se canta lo ha pedido este apartado, aunque vaya en la ventana (con dos columnas o el móvil tumbado): cuenta para la fiesta, y al acabar se sigue con la siguiente. */
    var pedida by mutableStateOf(false)
    val suya: Boolean get() = enTab || pedida
    /** Con el móvil tumbado se canta en la ventana, con la letra a lo ancho. */
    var ancha by mutableStateOf(false)
    /** Se está cantando (o preparando) en el propio apartado. */
    fun aqui(): Boolean = enTab && !ancha && !Dos.on && UiState.screen == "karaoke" && "karaoke" in Ventanas.stack
    /** Si al empezar a cantar ahora sería en el propio apartado. */
    fun cabe(): Boolean = Nativo.on && UiState.screen == "karaoke" && !Dos.on && !ancha && Ventanas.stack.all { it == "karaoke" || it == "imp" }
    /** Lo que ha bajado la barra de abajo (de 0, en su sitio, a 1, fuera). */
    var baja by mutableFloatStateOf(0f)
    /** Los colores de la canción del escenario: el tono y lo que se aparta el segundo. */
    var tono by mutableFloatStateOf(285f); var segundo by mutableFloatStateOf(-45f)
    /** Se ha vuelto a tocar la pestaña en la que ya se estaba: a subir del todo. */
    var otraVez by mutableIntStateOf(0)
    /** Al acabar, a ver el marcador de la fiesta. */
    var alMarcador by mutableIntStateOf(0)

    // ---------------------------------------------------------------- entrar, y la canción del escenario
    /** Lo tuyo grabado en el karaoke y lo que hace Nova (remix, mezclas) no se canta. */
    private fun cantable(t: Track?): Boolean = t != null && Karaoke.usable(t) && !t.srcKey.startsWith("remix|") && (t.duration <= 0 || t.duration in 25.0..1500.0)
    /** Se entra: si lo que suena ha cambiado desde la última vez, eso sale al escenario; si no, sigue la que estaba. */
    fun entra() {
        if (!leida) { leida = true; fiesta = Fiesta.de(Prefs.get("karFiesta")) }
        vistas.clear(); busca = ""; enteras = false; enMiTono = Prefs.bool("karaokeTono", true)
        if ("karaoke" !in Ventanas.stack) Karaoke.prefs()
        val s = Player.current()?.takeIf { cantable(it) }?.id ?: ""
        if (s.isNotEmpty() && s != sonaba) pon(s, 0)
        else if (!cantable(Lib.byId(id))) {
            val antes = Lib.byId(Prefs.str("karEscena", "")); val masOida = if (cantable(antes)) antes else synchronized(Lib) { Lib.tracks.filter { cantable(it) && !it.demo }.maxByOrNull { it.plays } ?: Lib.tracks.firstOrNull { cantable(it) } }
            pon(masOida?.id ?: "", 0)
        }
        sonaba = s; coloresYa(Lib.byId(id)).let { (h, d) -> pinta(h, d) }; carga()
    }
    /** Se sale del apartado: la función se acaba y Nova vuelve a lo suyo. */
    fun fuera() { if (enTab && "karaoke" in Ventanas.stack) Ventanas.close("karaoke"); baja = 0f; Mascota.escenaHasta = 0 }
    /** Ha empezado a sonar otra con el apartado abierto: el escenario no se mueve, pero ella pasa a ser la primera. */
    fun suena(i: String) { val s = if (cantable(Lib.byId(i))) i else ""; if (s == sonaba) return; sonaba = s; refresca() }
    /** Los colores de la canción del escenario (el tono, por el camino más corto). */
    fun pinta(h: Float, d2: Float) { val de = (((h - tono) % 360f) + 540f) % 360f - 180f; if (kotlin.math.abs(de) > .3f) tono += de; segundo = d2 }
    fun pon(i: String, de: Int) { if (i == id) return; lado = de; id = i; if (i.isNotEmpty()) Prefs.set("karEscena", i) }
    /** La siguiente (1) o la de antes (-1). */
    fun mueve(d: Int) { val o = libro?.orden ?: return; if (o.size > 1) pon(Cancionero.vecina(o, id, d), d) }
    fun vecina(d: Int): String { val o = libro?.orden ?: return ""; return if (o.size < 2) "" else Cancionero.vecina(o, id, d) }
    /** Lo que se lee debajo del título. */
    fun cartel(): String {
        val l = libro; val f = l?.porId?.get(id)
        return Cancionero.cartel(l?.razon?.get(id) ?: Lib.byId(id)?.artist ?: "", l?.razon?.get(id) == SUENA, f?.nota ?: -1, fiesta)
    }

    /** (para las pruebas) */
    fun info(): org.json.JSONObject = org.json.JSONObject().put("id", id).put("enTab", enTab).put("aqui", aqui()).put("canciones", libro?.fichas?.size ?: -1).put("filtros", org.json.JSONArray(libro?.filtros ?: emptyList<String>()))
        .put("filas", if (libro != null) filas().size else -1).put("tomas", libro?.tomas?.size ?: -1).put("podio", libro?.podio?.size ?: -1).put("cartel", cartel()).put("fiesta", fiesta.en).put("gente", fiesta.gente.size).put("turno", fiesta.turno).put("baja", baja.toDouble())

    // ---------------------------------------------------------------- leer los datos
    private const val SUENA = "Suena ahora"
    @Volatile private var pide = 0
    /** Algo ha cambiado (una nota, una grabación…): si ya se había leído, se lee otra vez. */
    fun refresca() { if (libro != null) carga() }
    private fun carga() {
        val my = ++pide; val s = if (Player.oyendo()) sonaba else ""
        lector.execute {
            if (my != pide) return@execute
            val l = try { lee(s) } catch (t: Throwable) { Nativo.note("canta: ${t.javaClass.simpleName}: ${t.message}"); null } ?: return@execute
            main.post { if (my == pide) { libro = l; if (id !in l.porId) pon(l.orden.firstOrNull() ?: "", 0) } }
        }
    }
    private fun lee(suena: String): Libro {
        val todas = synchronized(Lib) { ArrayList(Lib.tracks) }; val ahora = System.currentTimeMillis()
        val l0 = todas.filter { cantable(it) }; val l1 = l0.filter { !it.demo }.ifEmpty { l0 }
        // («nueva» solo dice algo si no lo son casi todas)
        val desde = ahora - 14 * 864e5; val nuevas = l1.count { it.addedAt > desde }.let { it * 3 < l1.size }
        letras()
        val fichas = l1.map { t -> val v = deLetra[t.id]?.second; Ficha(t.id, t.title, t.artist, t.plays, nuevas && t.addedAt > desde, nota(t.id), v != null && v > -2f, v ?: -1f, rango(t.id), t.liked) }
        val tes = miVoz().tes; val c = Calendar.getInstance(); val o = Cancionero.orden(fichas, suena, tes, c.get(Calendar.YEAR) * 366 + c.get(Calendar.DAY_OF_YEAR))
        val tomas = todas.filter { it.album == ALBUM && it.srcKey.startsWith("remix|") }.sortedByDescending { it.addedAt }.map { t ->
            val q = (t.extra["onda"] as? List<*>)?.mapNotNull { (it as? Number)?.toFloat() }
            Toma(t.id, t.title.removeSuffix(" (mi versión)"), Json.d(t.extra["karNota"], -1.0).toInt(), t.addedAt.toLong(), if (q != null && q.size == ONDA) FloatArray(ONDA) { (q[it] / 100f).coerceIn(0f, 1f) } else null) }
        return Libro(fichas, o.map { it.first }, o.toMap(), Cancionero.filtros(fichas, tes), Cancionero.podio(fichas), tomas, tes)
    }
    const val ALBUM = "Mis actuaciones"; const val ONDA = 24
    /** Tu mejor nota en una canción, en cualquier nivel (-1: ninguna). */
    private fun nota(tid: String): Int = max(Prefs.num("karNota:$tid", -1.0), max(Prefs.num("karNota:$tid:${NovaNota.FACIL}", -1.0), Prefs.num("karNota:$tid:${NovaNota.DIFICIL}", -1.0))).toInt()
    /** De qué nota a qué nota canta el cantante (lo apunta [Karaoke] al acabar de cantarla); null, si aún no se sabe. */
    fun rango(tid: String): Tesitura? { val l = Json.list(Prefs.get("karRango:$tid")) ?: return null; return if (l.size < 2) null else Tesitura(Json.d(l[0]).toFloat(), Json.d(l[1]).toFloat()) }
    fun miVoz(): MiVoz = MiVoz.de(Json.list(Prefs.get("karVoz")))
    /** «Poner cada canción en mi tono». */
    var enMiTono by mutableStateOf(true); private set
    fun ponTono(si: Boolean) { enMiTono = si; Prefs.set("karaokeTono", si) }
    /** Los semitonos que Nova sube o baja la canción para que te vaya bien (0: ninguno, o aún no se sabe). */
    fun enTuTono(tid: String): Int { if (!Prefs.bool("karaokeTono", true)) return 0; val c = rango(tid) ?: return 0; val v = miVoz().tes ?: return 0; return Tesitura.cambio(c, v, NovaKaraoke.TONO_MAX) }

    // las letras con tiempos que ya se han bajado: cuántas palabras por segundo tiene cada una (se vuelve a mirar solo si hay cambios)
    private val deLetra = HashMap<String, Pair<Int, Float>>(); private var letrasDe = -1
    private fun letras() {
        val v = Store.letras; if (v == letrasDe) return
        val ya = HashSet<String>(); var tras: String? = null
        while (true) { // (de pocas en pocas: así nadie espera a la base de datos)
            val q = Store.recs("lyrics", tras, 40); if (q.isEmpty()) break; tras = q.last().first
            for ((k, x) in q) { ya.add(k); val h = x.hashCode(); if (deLetra[k]?.first == h) continue
                val syn = Json.s(Json.obj(Json.parseOr(x, null))?.get("synced")); val l = if (syn.isEmpty()) emptyList() else Letras.parseLRC(syn)
                deLetra[k] = h to (if (l.size < 3) -2f else Cancionero.porSegundo(l.map { it.t to it.text })) }
            if (q.size < 40) break
        }
        deLetra.keys.retainAll(ya); letrasDe = v
    }

    // ---------------------------------------------------------------- lo que se lee en la pared mientras eliges
    /** Un trozo de la letra de la canción [id], con sus tiempos (o su título, si no hay letra). */
    class Muestra(val id: String, val pared: Pared, val deLetra: Boolean)
    @Volatile var muestra: Muestra? = null; private set
    /** Pone el título y busca la letra de la canción del escenario (si la hay, la cambia por el estribillo). */
    fun buscaLetra(i: String) {
        val t = Lib.byId(i) ?: return; if (muestra?.let { it.id == i && it.deLetra } == true) return
        letrista.execute {
            if (i != id) return@execute
            val p = try {
                val r = Letras.get(t, false); val l = Letras.parseLRC(Json.s(r["synced"])).map { it.t to it.text }
                if (l.size < 3) null else Pared.de(l) { w, a, b -> NovaLetra.palabras(w, a, b, null) }
            } catch (e: Throwable) { null }
            if (p != null && i == id) muestra = Muestra(i, p, true)
        }
    }
    fun soloTitulo(i: String) { if (muestra?.id != i) muestra = Lib.byId(i)?.let { Muestra(i, Pared.titulo(it.title), false) } }

    // ---------------------------------------------------------------- la pared, cuando no hay letra que cantar
    /** Lo que aún falta para poder cantar: el separador ("modelo"), que ha fallado ("error") o quitarle la voz ("separa"); "", si nada. */
    fun falta(): String { val k = Karaoke; return when { k.estado == "modelo" || k.estado == "error" -> k.estado; k.estado == "separando" && !k.sonando && !k.acabado && k.maxPos <= 0.0 -> "separa"; else -> "" } }
    /** Lo que se dice en la pared en vez de la letra ("", si es la letra lo que va). */
    fun enPared(): String { val k = Karaoke; return falta().ifEmpty { if (k.acabado && !k.practica) (if (k.calificando) "calcula" else "") else when (k.letra) { "buscando" -> "busca"; "none" -> "sin"; "plain" -> "entera"; else -> "" } } }

    // ---------------------------------------------------------------- cantar, y la fiesta
    /** A cantar la del escenario. */
    fun canta() { Lib.byId(id)?.let { Karaoke.open(it); pedida = "karaoke" in Ventanas.stack } }
    fun cambia(f: Fiesta) { fiesta = f; Prefs.set("karFiesta", f.guarda()) }
    /** Empieza (los puntos, de cero; se canta con nota) o se acaba. */
    fun fiestaSiNo() {
        if (fiesta.en) { cambia(fiesta.termina()); return }
        cambia(fiesta.empieza()); if (!Karaoke.nota) Karaoke.pickNota(true); Mascota.pide { it.haz(Gesto.CELEBRA) }
    }
    /** (la nota de la que se acaba de cantar, para quien le tocaba) */
    fun apunta(n: Int) { if (fiesta.en) { cambia(fiesta.canta(n)); cantada = true } }
    private var cantada = false
    /** Se deja de cantar. En la fiesta, si ya ha salido la nota, le toca al siguiente. */
    fun cierra() { Ventanas.close("karaoke"); if (cantada) { cantada = false; cambia(fiesta.sigue()) } }
}
