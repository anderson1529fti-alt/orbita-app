package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 9.0 beta 3 · La libreta de Nova: además de lo que escuchas ([Memoria]), lo que le pides, lo que buscas, las partes que repites o te
 * saltas, con qué escuchas (el coche, unos auriculares…) y lo que haces con ella. Aquí se apunta, y aquí se le pregunta: entiende la
 * pregunta ([Pregunta]), busca la respuesta ([Recordar]) y hace lo que toque (decirla, poner esas canciones, ofrecerlas u olvidar).
 * Con «Recordar lo que escucho» apagado no apunta nada de esto. Se guarda en la base del móvil, sin límite, y va en la copia.
 */
object Libreta {
    private val main = Handler(Looper.getMainLooper())
    /** Donde se hace memoria: contar años de escuchas no puede parar la pantalla. */
    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-memoria").also { it.isDaemon = true } }
    /** Cambia cuando cambia algo de aquí. */
    var ver by mutableIntStateOf(0); private set
    private fun cambia() { main.post { ver++ } }
    private fun ya() = System.currentTimeMillis()

    // ---------------------------------------------------------------- lo guardado
    @Volatile var pide = Apuntes(TimeZone.getDefault()) { _, _ -> }; private set
    @Volatile var busca = Apuntes(TimeZone.getDefault()) { _, _ -> }; private set
    private val partes = ConcurrentHashMap<String, Partes>()
    private val aparatos = ConcurrentHashMap<String, Aparato>()
    /** Lo que le has dicho que es cada uno, por su nombre ("": que no es lo que creía). */
    private val dichos = ConcurrentHashMap<String, String>()
    private val obras = ArrayList<Obra>()
    @Volatile private var zona = TimeZone.getDefault(); @Volatile private var abierta = false

    private val porEscribir = LinkedHashMap<Pair<String, String>, String?>()
    /** Guarda uno (null: lo borra). Lo que llega a la vez se escribe junto. */
    fun escribe(almacen: String, k: String, v: String?) {
        val sola = synchronized(porEscribir) { porEscribir.isEmpty().also { porEscribir[almacen to k] = v } }
        if (sola) Nativo.bg.execute { escribe() }
    }
    private fun escribe() {
        val l = synchronized(porEscribir) { porEscribir.entries.map { it.key to it.value }.also { porEscribir.clear() } }; if (l.isEmpty()) return
        try { Store.tx { for ((k, v) in l) if (v == null) Store.delRec(k.first, k.second) else Store.putRec(k.first, k.second, v) } } catch (t: Throwable) { Nativo.note("libreta: ${t.message}") }
    }

    /** Al abrir Órbita, y al recuperar una copia: solo los aparatos (hacen falta para leer las escuchas). Lo demás, [abre]. */
    @Synchronized fun load(tz: TimeZone) {
        escribe(); zona = tz; abierta = false
        aparatos.clear(); dichos.clear(); for ((k, v) in Store.recs("aparatos")) Aparato.lee(k, v)?.let { aparatos[k] = it; sabe(it) }
        QueTal.load()   // (9.0 beta 6 · lo que has dicho de los cambios: hace falta desde la primera canción)
    }
    /** Lo demás, la primera vez que hace falta. Nunca en el hilo de la pantalla. */
    @Synchronized fun abre() {
        if (abierta) return
        pide = Apuntes(zona) { k, v -> escribe("pide", k, v) }.also { it.lee(Store.recs("pide")) }; busca = Apuntes(zona) { k, v -> escribe("busca", k, v) }.also { it.lee(Store.recs("busca")) }
        partes.clear(); for ((k, v) in Store.recs("partes")) Json.obj(Json.parseOr(v, null))?.let { partes[k] = Partes.lee(it) }
        synchronized(obras) { obras.clear(); for ((k, v) in Store.recs("hecho")) Obra.lee(k, v)?.let { obras.add(it) } }
        abierta = true; cambia()
    }
    /** Abre, si no lo está, y hace algo, en segundo plano. */
    private fun luego(f: () -> Unit) { hilo.execute { try { abre(); f() } catch (t: Throwable) { Nativo.note("libreta: ${t.message}") } } }
    /** Algo que hay que contar con todo lo guardado, sin parar la pantalla. */
    fun aparte(f: () -> Unit) = luego(f)
    /** (al rato de abrir Órbita, para tenerla a mano) */
    fun prepara() = luego { Saber.prepara() }

    // ---------------------------------------------------------------- la copia de seguridad
    /** Donde se guarda lo de la libreta y lo que le cuentas. */
    private val ALMACENES = listOf("pide", "busca", "partes", "aparatos", "hecho", "saber", "diario", "cambios")
    /** Todo, para la copia: cada almacén, con sus claves. */
    fun copia(): Map<String, Any?> { Saber.prepara(); escribe(); return ALMACENES.associateWith { s -> Store.recs(s, null, Int.MAX_VALUE).associate { (k, v) -> k to Json.parseOr(v, null) } } }
    /** Lo de una copia, junto a lo que ya hay ([mapId]: la canción de este móvil). Devuelve cuántas cosas entran. */
    @Synchronized fun junta(m: Map<String, Any?>, mapId: (String) -> String?): Int {
        abre(); var n = 0
        fun cada(s: String, f: (String, Map<String, Any?>) -> Boolean) { for ((k, v) in Json.obj(m[s]) ?: return) { val o = Json.obj(v) ?: continue; if (f(k, o)) n++ } }
        cada("pide") { k, v -> pide.junta(k, Json.str(v)) }; cada("busca") { k, v -> busca.junta(k, Json.str(v)) }
        cada("partes") { k, v -> val id = mapId(k) ?: Reconoce.suelta(k); val p = Partes.lee(v); val a = partes[id]; (a == null || a.menos(p)).also { if (it) { partes[id] = p; escribe("partes", id, Json.str(p.guarda())) } } }
        cada("aparatos") { k, v -> val b = Aparato.lee(k, Json.str(v)); (b != null).also { if (it) { val a = aparatos.getOrPut(k) { Aparato(k) }; a.junta(b!!); sabe(a); escribe("aparatos", k, a.guarda()) } } }
        cada("hecho") { k, v ->
            val o = Obra.lee(k, Json.str(v))?.let { x -> Obra(x.ts, x.que, x.titulo, x.ids.map { mapId(it) ?: Reconoce.suelta(it) }, x.nota) }
            (o != null && hechas().none { it.clave == k }).also { if (it) { synchronized(obras) { obras.add(o!!); obras.sortBy { x -> x.ts } }; escribe("hecho", k, o!!.guarda()) } }
        }
        cada("cambios") { k, v -> QueTal.junta(k, Json.str(v), mapId) }
        fun l(s: String) = (Json.obj(m[s]) ?: emptyMap()).values.mapNotNull { Json.obj(it) }
        n += Saber.junta(l("saber"), l("diario")); escribe(); QueTal.load(); cambia(); return n
    }
    /** Canciones que han vuelto con otro número ([Memoria.reconoce]): sus partes y lo que has hecho con ellas, a la de ahora. */
    fun vuelven(n: Map<String, String>) {
        abre(); QueTal.vuelven(n)
        for ((a, b) in n) { val p = partes.remove(a) ?: continue; escribe("partes", a, null); val y = partes[b]; if (y == null || y.menos(p)) { partes[b] = p; escribe("partes", b, Json.str(p.guarda())) } }
        synchronized(obras) { for (i in obras.indices) { val o = obras[i]; if (o.ids.any { it in n }) { val x = Obra(o.ts, o.que, o.titulo, o.ids.map { n[it] ?: it }, o.nota); obras[i] = x; escribe("hecho", x.clave, x.guarda()) } } }
        cambia()
    }

    // ---------------------------------------------------------------- lo que le pides y lo que buscas
    private class Dicho(val k: String, val t: String, val ts: Long)
    @Volatile private var dicho: Dicho? = null
    /** Lo que le acabas de decir. Se apunta si acaba haciendo algo con ello ([cumplido]); si solo charláis, no. */
    fun oye(q: String, texto: String) { dicho = if (q.isEmpty()) null else Dicho(q, texto.trim().take(160), ya()) }
    fun cumplido() {
        val d = dicho ?: return; dicho = null; val ts = ya(); if (ts - d.ts > 90_000 || !Memoria.on()) return
        luego { if (Apuntes.vale(d.k)) { pide.apunta(d.k, d.t, ts); cambia() } }
    }
    fun olvidaPedido(k: String) { pide.olvida(k); cambia() }
    fun olvidaBusqueda(k: String) { busca.olvida(k); cambia() }
    /** Lo último que has buscado, de lo más nuevo a lo más antiguo. */
    fun buscadas(n: Int): List<Apunte> = if (Memoria.on()) busca.ultimas(n) else emptyList()
    private var buscada = "" to 0L
    fun busco(texto: String) {
        val t = texto.trim().take(120); val k = Biblio.norm(t); val ts = ya(); if (k.length < 2 || !Memoria.on() || k == buscada.first && ts - buscada.second < 60_000) return
        buscada = k to ts; luego { busca.apunta(k, t, ts); cambia() }
    }

    // ---------------------------------------------------------------- las partes que repites y las que te saltas
    private val saltos = ArrayList<Pair<String, Partes.Salto>>()
    /** Has movido la barra de una canción tuya. */
    fun salto(id: String, de: Double, a: Double) { if (Memoria.on()) synchronized(saltos) { saltos.add(id to Partes.Salto(de, a, ya())) } }
    /** Esa canción ya no suena: lo que se ha movido la barra, a la libreta (arrastrarla es un solo salto). */
    fun cierraPartes() {
        val l = synchronized(saltos) { saltos.toList().also { saltos.clear() } }; if (l.isEmpty()) return
        luego {
            for ((id, v) in l.groupBy({ it.first }, { it.second })) { val p = partes.getOrPut(id) { Partes() }; for (s in Partes.junta(v)) p.apunta(s); if (p.vacia) partes.remove(id) else escribe("partes", id, Json.str(p.guarda())) }
            cambia()
        }
    }
    fun parte(id: String): Partes? = partes[id]
    /** Las canciones con una parte que repites, de la última a la primera (id, desde, hasta). */
    fun favoritas(): List<Triple<String, Double, Double>> = partes.entries.sortedByDescending { it.value.ts }.mapNotNull { (id, p) -> Lib.byId(id)?.let { p.favorita(it.duration) }?.let { Triple(id, it.first, it.second) } }
    fun olvidaParte(id: String) { if (partes.remove(id) != null) { escribe("partes", id, null); cambia() } }

    // ---------------------------------------------------------------- con qué escuchas
    /** Lo que es hoy el aparato con el que se oyó algo (en las escuchas se guarda lo que se vio: [Aparatos.cruda]). */
    fun que(con: String): String = Aparatos.deCruda(con, dichos)
    fun aparatos(): List<Aparato> = aparatos.values.sortedByDescending { it.ult }
    /** Por dónde suena ahora (o por dónde sonaría). */
    fun salida(): Recordar.Salida? { val c = NovaCore.salida(); return if (c.isEmpty()) null else Aparatos.deBt(c).let { Recordar.Salida(it?.second ?: "", que(c), it != null) } }
    private fun sabe(a: Aparato) { if (a.dicho.isEmpty()) dichos.remove(a.nombre) else dichos[a.nombre] = if (a.dicho == Aparato.NO) "" else a.dicho }

    /** Se ha escuchado algo con eso. */
    fun usa(con: String, sec: Double, ts: Long) {
        val (tipo, nombre) = Aparatos.deBt(con) ?: return; val a = aparatos.getOrPut(nombre) { Aparato(nombre) }
        a.usa(tipo, sec, ts); escribe("aparatos", nombre, a.guarda()); cambia(); if (Aparatos.duda(a, ya())) main.post { pregunta(a) }
    }
    val DUDA = listOf("Es el coche", "Son mis auriculares", "Es un altavoz")
    private var preguntado = "" to 0L
    /** Se lo ha preguntado hace nada y aún no lo sabe. */
    fun espera(): Boolean = preguntado.first.isNotEmpty() && ya() - preguntado.second < 10 * 60_000
    /** Un aparato que por su nombre no se sabe qué es: lo pregunta mientras lo usas (y si no se ve Órbita, otro día). */
    private fun pregunta(a: Aparato) {
        if (!Nativo.awake || Alarma.busy() || !Aparatos.duda(a, ya()) || Aparatos.deBt(NovaCore.salida())?.second != a.nombre) return
        a.pregunta(ya()); escribe("aparatos", a.nombre, a.guarda()); preguntado = a.nombre to ya()
        val t = "Estás escuchando con «${a.nombre}». ¿Qué es? Así me acuerdo de lo que pones ahí."
        Ordenes.chips = DUDA; Ordenes.chatAdd("nova", t); Nova.setBubble(t, Nova.name()); cambia()
    }
    /** Lo que es un aparato, porque se lo dices tú ([clase], de [Con]; [Aparato.NO], no es lo que creía). Lo que ya se escuchó con él cambia también. */
    fun esEl(nombre: String, clase: String) {
        val a = aparatos.getOrPut(nombre) { Aparato(nombre) }; val antes = a.clase; a.dicho = clase; sabe(a); escribe("aparatos", nombre, a.guarda())
        if (Ordenes.chips === DUDA) Ordenes.chips = emptyList(); preguntado = "" to 0L; cambia()
        if (a.clase != antes) luego { Memoria.rehaz(); Nativo.onMemory() }
    }
    fun olvidaAparato(nombre: String) { val a = aparatos.remove(nombre) ?: return; dichos.remove(nombre); escribe("aparatos", nombre, null); cambia(); if (a.dicho.isNotEmpty()) luego { Memoria.rehaz(); Nativo.onMemory() } }

    // ---------------------------------------------------------------- lo que haces con ella
    /** Un karaoke, un remix, una mezcla de DJ o un mashup. */
    fun hice(que: String, titulo: String, ids: List<String>, nota: Double = -1.0) {
        if (!Memoria.on()) return; val o = Obra(ya(), que, titulo, ids, nota)
        luego { synchronized(obras) { obras.add(o) }; escribe("hecho", o.clave, o.guarda()); cambia() }
    }
    fun hechas(): List<Obra> = synchronized(obras) { obras.toList() }
    /** La canción de una de ellas: la que cantaste, o la que salió de hacerla (null: ya no está). */
    fun cancionDe(o: Obra): Track? = if (o.que == "karaoke") Lib.byId(o.ids.firstOrNull() ?: "") else synchronized(Lib) { Lib.tracks.lastOrNull { it.title == o.titulo && it.srcKey.startsWith("remix|") } }
    fun olvidaObra(o: Obra) { synchronized(obras) { obras.remove(o) }; escribe("hecho", o.clave, null); cambia() }

    // ---------------------------------------------------------------- lo que se le pregunta
    private var turno = 0; private var hecha = 0
    /** Si ya ha contestado a lo último que se le ha preguntado. */
    fun idle(): Boolean = hecha >= turno
    /** Una pregunta de las suyas («¿qué escuchaba en verano?»), que le pidas algo de lo que recuerda («pon lo del coche») o que lo olvide. false: no es para ella. */
    fun command(q: String): Boolean {
        val es = if (espera()) Pregunta.esUn(q) else null; if (es != null) { contesta(Pregunta.P(Pregunta.Que.APARATO, extra = es)); return true }
        val p = Pregunta.lee(q) { Cuando.busca(it, ya(), Memoria.tz, alSur(), cumple(), Memoria.estreno()?.ts ?: 0L) } ?: return false
        if (!Memoria.on() && Memoria.cuantas == 0 && p.que !in SIN_ESCUCHAS) { Ordenes.say("Tengo la memoria apagada, así que no te lo sé decir. Enciéndela en «Tú», con «Recordar lo que escucho», y desde entonces me acordaré de todo."); return true }
        contesta(p); return true
    }
    private val SIN_ESCUCHAS = setOf(Pregunta.Que.APARATO, Pregunta.Que.DATO, Pregunta.Que.SOBRE, Pregunta.Que.OLVIDA)
    /** ¿Vive en el sur del mundo? (allí el verano es en enero) */
    private fun alSur(): Boolean = Json.obj(Prefs.get("city"))?.let { it["lat"] != null && Json.d(it["lat"]) < 0 } == true
    private fun cumple(): Pair<Int, Int>? = Saber.facts().lastOrNull { Json.s(it["k"]) == "cumple" }?.let { Cuando.diaMes(Json.s(it["v"])) }
    private fun contesta(p: Pregunta.P) { val suena = Player.oye(); piensa { Memoria.abre(); Recordar.contesta(p, F(suena)) } }
    /** Hace memoria en su hilo (si tarda, se le ve pensar) y luego hace lo que toque. */
    private fun piensa(f: () -> Recordar.R) {
        val g = ++turno; val lenta = Runnable { UiState.chatPiensa = true; Nova.setBubble("Déjame hacer memoria…", Nova.name()) }; main.postDelayed(lenta, 500)
        hilo.execute {
            val r = try { abre(); f() } catch (t: Throwable) { Nativo.note("memoria, contestar: $t"); Recordar.R("Uy, ahora no me acuerdo. Pregúntamelo otra vez.") }
            main.post { main.removeCallbacks(lenta); hecha = maxOf(hecha, g); if (idle() && Charla.idle()) UiState.chatPiensa = false; haz(r) }
        }
    }
    private fun haz(r: Recordar.R) {
        if (r.aparato.isNotEmpty()) salida()?.takeIf { it.bt && it.nombre.isNotEmpty() }?.let { esEl(it.nombre, r.aparato) }
        if (r.pide.isNotEmpty()) { Ordenes.chatAdd("nova", r.texto); Ordenes.repite(r.pide); return }
        if (r.ya) { pon(r, r.texto); return }
        Ordenes.say(r.texto); if (r.ids.isNotEmpty() || r.olvida.isNotEmpty()) Charla.offer = mapOf("recuerdo" to r, "until" to ya() + 60_000)
    }
    /** Le has dicho que sí a lo que ofrecía: ponerlas, u olvidar. */
    fun acepta(r: Recordar.R) {
        if (r.olvida.isNotEmpty()) piensa { val n = olvida(r.olvida, r.rato); Recordar.R(if (n == 0) "No quedaba nada que olvidar." else "Hecho: ya no me acuerdo de eso.") }
        else pon(r, if (r.ids.size == 1) "¡Marchando!" else "¡Marchando! Empezamos con «${Lib.byId(r.ids[0])?.title ?: ""}».")
    }
    /** Cómo se llama lo último que ha puesto de memoria («En verano», «Lo de siempre»). */
    var nombre = ""; private set
    private fun pon(r: Recordar.R, dice: String) {
        Ordenes.chatAdd("nova", dice); val id = r.ids[0]
        if (r.parte < 0) { nombre = r.lista; Player.playQueue(r.ids, 0, "recuerdo", talk = dice to "chat"); return }
        ponParte(id, r.parte); Nova.setBubble(dice, Nova.name())
    }
    /** Una canción desde ese segundo: si ya suena, allí; si no, después de esta sin esperar, y la cola sigue como estaba. */
    fun ponParte(id: String, seg: Double) {
        if (Player.current()?.id == id && !Previa.manda()) { Player.seek(seg, false); if (!Player.playing) Player.resume() }
        else if (Player.current() == null) Player.playQueue(listOf(id), at = seg) else { Player.playNext(id); Player.jumpTo(Player.qi + 1, seg) }
    }

    /** Lo que sabe [Recordar] de la biblioteca y de la libreta. */
    private class F(private val t: Track?) : Recordar.Fuente {
        override val ahora = ya(); override val tz = Memoria.tz; override val azar = java.util.Random(); override val h = Memoria.historial
        override val pide = Libreta.pide; override val busca = Libreta.busca
        private val normas = HashMap<String, String>()
        override fun norma(s: String): String = normas.getOrPut(s) { Biblio.norm(s) }
        override fun artista(s: String): String = Memoria.clave(s)
        private fun cual(t: Track) = Recordar.Cual(t.id, t.title, t.artist, t.duration)
        override fun hay(id: String): Boolean = Lib.byId(id)?.let { !it.net && (it.demo || Lib.src(it) != null) } == true && id !in Cerebro.ban
        override fun suena(): Recordar.Cual? = t?.takeIf { !it.net }?.let { cual(it) }
        override fun titulo(id: String): Recordar.Cual? = Lib.byId(id)?.let { cual(it) }
        private val casa by lazy { val m = HashMap<String, Track>(); for (x in Cerebro.pool(free = true)) { m.putIfAbsent(norma(x.title), x); m.putIfAbsent(norma(x.title.replace(Regex("\\s*[(\\[].*$"), "")), x) }; m }
        override fun enCasa(k: String): Recordar.Cual? = if (k.isEmpty()) null else casa[k]?.let { cual(it) }
        private val suyos by lazy { val m = HashMap<String, Track>(); for (x in Cerebro.pool(free = true)) m.putIfAbsent(artista(x.artist), x); m }
        override fun genero(artista: String): String = suyos[artista(artista)]?.let { Cerebro.trackGenres(it).firstOrNull() } ?: ""
        override fun partes(id: String): Partes? = Libreta.partes[id]
        override fun hecho(): List<Obra> = hechas()
        override fun datos(): List<Map<String, Any?>> = Saber.facts()
        override fun salida(): Recordar.Salida? = Libreta.salida()
    }

    // ---------------------------------------------------------------- lo que propone ella
    @Volatile private var viene: Map<String, List<String>> = emptyMap(); private var antesDe = ""
    /** Lo que no parabas de poner hace un tiempo y has dejado: la funda «Redescubre» de Inicio (null: nada, o aún no lo ha mirado). */
    @Volatile var antes: Recordar.Antes? = null; private set
    /** Piensa qué proponer, con todo lo escuchado (nunca en el hilo de la pantalla). Lo de hace un tiempo, una vez al día, que hay que ir a buscarlo. */
    @Synchronized fun propone() = Memoria.mide("propone") { mira() }
    private fun mira() {
        val c = Memoria.stats(0); val t = ya(); viene = (Con.TODOS + "").associateWith { Recordar.vienen(c, it, t) }
        val d = Memoria.dayKey(); if (d == antesDe || !Memoria.historial.completo) return
        antesDe = d; val x = Recordar.deAntes(F(null)); if (x == null && antes == null) return; antes = x; Nativo.onMemory()
    }
    /** (ha olvidado algo: lo que iba a proponer ya no vale) */
    fun yaNo() { antesDe = ""; antes = null; viene = emptyMap() }
    /** Lo que se le puede pedir ahora, hasta [n]: lo tuyo por delante de lo de siempre ([fijas]). */
    fun ideas(n: Int, fijas: List<String>): List<String> {
        val si = Memoria.on(); return Retrato.ideas(n, if (espera()) DUDA else emptyList(), if (si) pide.aEstaHora(ya(), 2).map { it.t } else emptyList(), if (si) viene[salida()?.clase ?: ""] ?: emptyList() else emptyList(), fijas) { Biblio.norm(it) }
    }
    /** Lo último que buscaste, y las de siempre. */
    fun busquedas(n: Int, fijas: List<String>): List<String> = Retrato.ideas(n, emptyList(), if (Memoria.on()) busca.ultimas(4).map { it.t } else emptyList(), emptyList(), fijas) { Biblio.norm(it) }
    /** Por qué esta canción, con lo que recuerda de ella ("" si no hay nada que contar). */
    fun porque(t: Track): String {
        parte(t.id)?.favorita(t.duration)?.let { return "Siempre vuelves a su mejor parte, la del ${Cerebro.fmt(it.first)}." }
        val k = hechas().lastOrNull { it.que == "karaoke" && t.id in it.ids } ?: return ""
        return "La cantaste ${Recordar.hace(k.ts, ya(), Memoria.tz)}" + (if (k.nota >= 60) " y sacaste un ${Math.round(k.nota)}." else ".")
    }

    // ---------------------------------------------------------------- olvidar
    private fun olvida(que: String, r: Rato?): Int {
        fun de(a: Apuntes): Int = if (r != null) a.olvida(r) else a.cuantas().also { a.olvidaTodo() }
        return when (que) { "escuchas" -> if (r == null) 0 else Memoria.olvida(r); "pide" -> de(pide); else -> de(busca) }.also { cambia() }
    }
    /** Con el historial de lo que escuchas se van las partes y cuánto has usado cada aparato (lo que le dijiste que son, no). */
    fun olvidaPartes() {
        yaNo()
        synchronized(saltos) { saltos.clear() }
        for (a in aparatos.values.toList()) { val b = Aparato(a.nombre).also { it.tipo = a.tipo; it.dicho = a.dicho }; if (b.dicho.isEmpty()) { aparatos.remove(a.nombre); escribe("aparatos", a.nombre, null) } else { aparatos[a.nombre] = b; escribe("aparatos", b.nombre, b.guarda()) } }
        luego { for (k in partes.keys.toList()) escribe("partes", k, null); partes.clear(); cambia() }
    }
    fun olvidaTodo() {
        dicho = null; dichos.clear(); for (a in aparatos.values) a.dicho = ""; olvidaPartes()
        luego { pide.olvidaTodo(); busca.olvidaTodo(); synchronized(obras) { for (o in obras) escribe("hecho", o.clave, null); obras.clear() }; cambia() }
    }

    // ---------------------------------------------------------------- (para las pruebas)
    fun natInfo(): JSONObject = JSONObject().put("abierta", abierta).put("idle", idle()).put("espera", espera()).put("con", NovaCore.con).put("salida", salida()?.let { JSONObject().put("nombre", it.nombre).put("clase", it.clase).put("bt", it.bt) } ?: JSONObject.NULL)
        .put("pide", JSONArray(pide.ultimas(20).map { it.t })).put("busca", JSONArray(busca.ultimas(20).map { it.t })).put("partes", partes.size).put("hecho", JSONArray(hechas().map { it.que + ": " + it.titulo }))
        .put("aparatos", JSONArray().also { l -> for (a in aparatos()) l.put(JSONObject().put("nombre", a.nombre).put("clase", a.clase).put("dicho", a.dicho).put("n", a.n)) }).put("nombre", nombre).put("ideas", JSONArray(ideas(6, emptyList()))).put("antes", antes?.let { JSONObject().put("titulo", it.titulo).put("n", it.ids.size) } ?: JSONObject.NULL)
}
