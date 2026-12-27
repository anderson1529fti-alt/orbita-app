package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/**
 * 9.0 beta 4 · Lo que pasa en la hoja del Remix antes de hacerlo: las cartas de parejas que propone Nova ([Parejas]), cuál tienes
 * delante (con esas canciones se hace: son las [Remix.picked]), «Otras», tocar una canción para cambiarla y elegirlas tú. Vale para
 * el remix y para el mashup. Del remix en sí se encarga [Remix].
 */
internal object RemixDuo : Elector {
    private const val CUANTAS = 6; private const val CON_UNA = 8
    /** Con menos parejas que estas, escucha más canciones tuyas para encontrar otras (hasta tantas de una vez). */
    private const val POCAS = 3; private const val OYE = 24
    private val main = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "orbita-parejas").apply { priority = 3 } }
    private val rondas = Parejas.Rondas(); private val relevos = Parejas.Relevos()   // (solo en su hilo)
    @Volatile private var todas: List<Sesion.Cancion> = emptyList()

    /** Las cartas (vacío: todavía las está buscando, o no hay canciones). */
    var mazo by mutableStateOf(Parejas.Mazo(0, false, emptyList())); private set
    /** La que tienes delante. */
    var va by mutableIntStateOf(0); private set
    var buscando by mutableStateOf(false); private set
    /** No hay ninguna canción con la que se pueda hacer. */
    var vacia by mutableStateOf(false); private set
    /** Las que está escuchando para encontrar más parejas. */
    var oye by mutableStateOf<List<String>>(emptyList()); private set
    /** El último cambio: qué sitio de la carta de delante (−1: las dos se han cruzado) y cuántos van. */
    var sitioNuevo = 0; private set
    var cambios by mutableIntStateOf(0); private set

    private var tuyas: List<String> = emptyList()       // las que has elegido tú
    private var sola: String? = null                    // la canción de la que vienes (su menú)
    private var delante = false                         // … y si va ella sola delante, para que la haga Nova
    private var llave = ""; private var pedido = 0; private var cuenta = 0; private var ocupada = false
    /** Lo que había en el otro modo (remix o mashup), para volver a ello. */
    private class Aparte(val llave: String, val mazo: Parejas.Mazo, val va: Int)
    private val otro = HashMap<Boolean, Aparte>()

    /** Lo que enseña la hoja: 1 las cartas · 2 «Elegir yo» · 3 cómo lo quieres · 4 haciéndolo · 5 listo. */
    val fase: Int get() = if (Remix.busy) 4 else if (Remix.result.isNotEmpty()) 5 else if (elige) 2 else if (Remix.paso == 2 && !Remix.mashup) 3 else 1

    // ---------------------------------------------------------------- las cartas
    private fun suena(): String? = Player.current()?.takeIf { Remix.usable(it) }?.id
    private fun llaveDe(): String = "$sola $delante ${if (sola == null) suena() else ""} $tuyas"
    private fun viva(m: Parejas.Mazo) = m.cartas.isNotEmpty() && m.cartas.all { c -> c.ids.all { Lib.byId(it) != null } }
    private fun aparte(que: String, f: () -> Unit) = hilo.execute { try { f() } catch (t: Throwable) { Nativo.note("$que: ${t.javaClass.simpleName}: ${t.message}"); main.post { buscando = false; ocupada = false } } }
    /** Las que se harían: las de la carta de delante (y mientras busca, las tuyas). */
    private fun aplica() {
        if (Remix.busy || Remix.mezcla) return   // (las de una mezcla de DJ se eligen en su hoja)
        val ids = mazo.cartas.getOrNull(va)?.ids ?: tuyas.ifEmpty { listOfNotNull(sola) }
        if (Remix.picked.toList() != ids) { Remix.picked.clear(); Remix.picked.addAll(ids) }
    }

    /** Se abre la hoja: con lo que propone Nova o, desde el menú de una canción, con esa ([solo]: ella sola delante, para que la haga Nova). */
    fun entra(con: String? = null, solo: Boolean = false) {
        elige = false; sola = con?.takeIf { x -> Lib.byId(x)?.let { Remix.usable(it) } == true }; delante = solo && sola != null; if (sola != null) tuyas = emptyList()
        tuyas = tuyas.filter { Lib.byId(it) != null }
        if (mazo.mash == Remix.mashup && llave == llaveDe() && viva(mazo)) aplica() else nuevo(true)
    }
    /** Remix o Mashup: cada uno con sus cartas. */
    fun modo(m: String) {
        if (m == Remix.modo || Remix.busy) return
        otro[mazo.mash] = Aparte(llave, mazo, va); Remix.pickModo(m)
        val o = otro[Remix.mashup]; if (o != null && o.llave == llaveDe() && viva(o.mazo)) { pedido++; buscando = false; llave = o.llave; mazo = o.mazo; va = o.va; aplica() } else nuevo(true)
    }
    /** «Otras»: parejas que aún no has visto (las que eligiste tú se van). */
    fun otras() { if (buscando) return; tuyas = emptyList(); delante = false; nuevo(false) }

    /** Busca las cartas. [limpia]: mientras, no se ven las de antes. */
    private fun nuevo(limpia: Boolean) {
        val q = ++pedido; val mash = Remix.mashup; val con = sola; val de = delante; val mias = tuyas; val ahora = if (con == null) suena() else null
        val l = MezclaDj.tuyas().let { x -> if (con == null || x.any { it.id == con }) x else x + listOfNotNull(Lib.byId(con)) }
        llave = llaveDe(); vacia = l.isEmpty() && mias.isEmpty(); buscando = !vacia; oye = emptyList()
        if (limpia) { mazo = Parejas.Mazo(mazo.n, mash, emptyList()); va = 0; aplica() }
        if (vacia) return
        aparte("parejas") {
            val c = MezclaDj.arma(l); val por = c.associateBy { it.id }; val p = rondas.otra(c, mash, con, if (con != null) CON_UNA else CUANTAS, ahora)
            val k = Parejas.cartas(mias.mapNotNull { por[it] ?: MezclaDj.cancion(it) }, p, mash, con?.let { por[it] }, de).ifEmpty { listOfNotNull(Parejas.apuro(c, mash)) }
            main.post {
                if (q == pedido) {
                    todas = c; buscando = false; val iguales = !limpia && k.map { it.ids } == mazo.cartas.map { it.ids }
                    if (iguales) Nativo.toast("No encuentro más parejas que casen") else { mazo = Parejas.Mazo(++cuenta, mash, k); va = 0; aplica() }
                    escucha(c)
                }
            }
        }
    }
    /** Las de tus cartas que le falten por escuchar y, si salen pocas parejas, unas cuantas más: primero las que más te gustan. */
    private fun escucha(c: List<Sesion.Cancion>) {
        val falta = c.filter { !it.medida }.map { it.id }.toSet(); val estas = mazo.cartas.flatMap { it.ids }.filter { it in falta }
        val mas = if (mazo.parejas >= POCAS) emptyList() else c.filter { it.id in falta }.sortedByDescending { it.gusto }.map { it.id }
        val l = (estas + mas).distinct().take(OYE); oye = if (mas.isEmpty()) emptyList() else l; Remix.mide(l.mapNotNull { Lib.byId(it) })
    }
    /** Cuántas ha escuchado ya de las que está escuchando. */
    fun oidas(): Int = oye.count { !Analizador.busy(it) }
    /** (cada poco, mientras escucha) Si ya no le queda ninguna —las que no se pueden leer no avisan—, a ver si ahora hay más parejas. */
    fun alDia() { if (oye.isNotEmpty() && oidas() >= oye.size) repasa() }
    /** Ha acabado de escuchar una: lo que se dice de las cartas puede ser otra cosa y, si eran pocas, igual ya hay más. */
    fun repasa() {
        if (oye.isNotEmpty() && oidas() >= oye.size) oye = emptyList()
        if (elige) buscaCasan()
        val m = mazo; if (buscando || m.cartas.isEmpty() || Remix.busy) return
        val dudas = m.cartas.flatMap { it.ids }.any { x -> todas.firstOrNull { it.id == x }?.medida != true }; if (!dudas && m.parejas >= POCAS) return
        val q = pedido; val con = sola; val l = MezclaDj.tuyas().let { x -> val ids = x.mapTo(HashSet()) { it.id }; x + (m.cartas.flatMap { it.ids } + listOfNotNull(con)).distinct().filter { it !in ids }.mapNotNull { Lib.byId(it) } }
        aparte("parejas, repaso") {
            val c = MezclaDj.arma(l); val por = c.associateBy { it.id }; val nuevas = if (m.parejas >= POCAS) emptyList() else Parejas.cartas(emptyList(), rondas.otra(c, m.mash, con, if (con != null) CON_UNA else CUANTAS), m.mash)
            main.post {
                if (q == pedido) {
                    todas = c; val r = mazo.repasa { ids -> val s = ids.mapNotNull { por[it] }; if (s.size == ids.size) Parejas.carta(s, m.mash, false) else null }
                    // (si lo que tienes delante no casaba y ahora hay parejas que sí, pasan delante; si ya has seguido con ella, no)
                    mazo = if (fase == 1) r.mejora(nuevas, cuenta + 1) else r.suma(nuevas); if (mazo.n != m.n) { cuenta = mazo.n; va = 0 }; aplica()
                }
            }
        }
    }
    /** Has pasado a la carta [k]. */
    fun ponte(k: Int) { if (k in mazo.cartas.indices && k != va) { va = k; aplica() } }

    /** Tocar la canción del sitio [k] de la carta de delante: otra que case con la que se queda. */
    fun cambia(k: Int) {
        val m = mazo; val c = m.cartas.getOrNull(va)?.takeIf { it.ids.size == 2 && k in 0..1 } ?: return; if (ocupada || Remix.busy) return
        val queda = Lib.byId(c.ids[1 - k]) ?: return; if (Analizador.get(queda) == null) { Remix.mide(listOf(queda)); Nativo.toast("Aún estoy escuchando «${queda.title}»"); return }
        val q = pedido; val n = va; val l0 = if (c.ids.all { x -> todas.any { it.id == x && it.medida } }) null else (MezclaDj.tuyas() + c.ids.mapNotNull { Lib.byId(it) }).distinctBy { it.id }; ocupada = true
        aparte("parejas, otra") {
            if (l0 != null) todas = MezclaDj.arma(l0)
            val x = relevos.otra(todas, m, n, k)
            main.post {
                ocupada = false
                if (x == null) Nativo.toast("No tienes otra canción que case con «${queda.title}»") else if (q == pedido && mazo === m) pon(n, x, k)
            }
        }
    }
    /** En un mashup, la voz de la otra sobre la música de la una. */
    fun cruza() {
        val c = mazo.cartas.getOrNull(va)?.takeIf { it.ids.size == 2 && mazo.mash } ?: return; if (Remix.busy) return
        val a = MezclaDj.cancion(c.ids[1]) ?: return; val b = MezclaDj.cancion(c.ids[0]) ?: return; val x = Parejas.una(a, b, true); pon(va, Parejas.Carta(listOf(a.id, b.id), x.porque, x.casan, c.tuya), -1); Toque.tick()
    }
    private fun pon(n: Int, c: Parejas.Carta, sitio: Int) { mazo = mazo.cambia(n, c); if (c.tuya) { tuyas = c.ids; llave = llaveDe() }; sitioNuevo = sitio; cambios++; aplica() }

    /** Estas, que has elegido tú: delante de todo. */
    fun pon(ids: List<String>) {
        val mash = Remix.mashup; val l = ids.distinct().take(maximo).mapNotNull { MezclaDj.cancion(it) }; if (l.isEmpty() || Remix.busy) return
        val antes = mazo.takeIf { it.mash == mash } ?: Parejas.Mazo(0, mash, emptyList()); val a = llave == llaveDe()
        tuyas = l.map { it.id }; delante = false; mazo = antes.conTuya(Parejas.carta(l, mash, true), ++cuenta); va = 0; elige = false; vacia = false
        // (si aún no había buscado las de Nova, la próxima vez que se abra las busca)
        if (a && antes.cartas.isNotEmpty() && !buscando) llave = llaveDe() else { pedido++; buscando = false; llave = "" }
        aplica(); Remix.mide(l.filter { !it.medida }.mapNotNull { Lib.byId(it.id) })
    }

    // ---------------------------------------------------------------- «Elegir yo»
    var elige by mutableStateOf(false); private set
    override var busca by mutableStateOf("")
    override val mias = mutableStateListOf<String>()
    override var fichas by mutableStateOf<List<Elector.Ficha>>(emptyList()); private set
    override var casan by mutableStateOf<Pair<String, List<String>>>("" to emptyList()); private set
    override val sitio = "remix"
    override val minimo: Int get() = if (Remix.mashup) 2 else 1
    override val maximo: Int get() = if (Remix.mashup) 2 else Remix.MAX
    override val pista: String get() = if (Remix.mashup) "Primero la que pone la voz; después, la que pone la música." else "Con una, la paso a otro género. Con más, hasta ${Remix.MAX}, las mezclo."
    override fun fila(id: String) = "remix-c-$id"
    override fun papel(k: Int) = if (!Remix.mashup) "" else if (k == 0) "Voz" else "Música"
    /** Con las de la carta de delante, si son tuyas o es una sola; si es una pareja de Nova, desde cero. */
    fun eligeTu() {
        val c = mazo.cartas.getOrNull(va); mias.clear(); if (c != null && (c.tuya || c.ids.size == 1)) mias.addAll(c.ids)
        busca = ""; casan = "" to emptyList(); elige = true; val l = Biblio.visible().filter { Remix.usable(it) }; val c0 = todas
        aparte("elegir") { val f = fichasDe(l, c0.associate { it.id to it.gusto }); main.post { fichas = f } }
        buscaCasan()
    }
    override fun marca(id: String) {
        if (id in mias) mias.remove(id) else if (mias.size >= maximo && !Remix.mashup) { Nativo.toast("Hasta $maximo: quita una para cambiarla"); return }
        else { if (mias.size >= maximo) mias.removeAt(mias.size - 1); mias.add(id); Lib.byId(id)?.let { Remix.mide(listOf(it)) } }
        Nativo.haptic(longArrayOf(0, 8)); buscaCasan()
    }
    private fun buscaCasan() {
        val u = mias.lastOrNull(); val mash = Remix.mashup; if (u == null || mias.size >= maximo) { casan = "" to emptyList(); return }
        val menos = mias.toSet(); val de = MezclaDj.cancion(u) ?: return
        aparte("casan") { val r = Parejas.busca(todas.filter { it.id != u } + de, mash, 12 + menos.size, con = u).map { it.b.id }.filter { it !in menos }.take(12); main.post { if (elige && mias.lastOrNull() == u) casan = u to r } }
    }
    override fun listo() { if (mias.size >= minimo) pon(mias.toList()) }
    override fun atras(): Boolean { if (elige) { elige = false; return true }; if (fase == 3) { Remix.irPaso(1); return true }; return false }

    /** (para las pruebas) */
    fun info(): org.json.JSONObject = org.json.JSONObject().put("fase", fase).put("n", mazo.n).put("va", va).put("mash", mazo.mash).put("buscando", buscando).put("vacia", vacia).put("oye", oye.size).put("cambios", cambios).put("parejas", mazo.parejas)
        .put("cartas", org.json.JSONArray(mazo.cartas.map { c -> org.json.JSONObject().put("ids", org.json.JSONArray(c.ids)).put("porque", c.porque).put("casan", c.casan).put("tuya", c.tuya) }))
        .put("elige", elige).put("mias", org.json.JSONArray(mias.toList())).put("fichas", fichas.size).put("casan", casan.second.size)
}
