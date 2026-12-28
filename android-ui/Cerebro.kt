package __PACKAGE__

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Fase 4, parte 2 · El cerebro pequeño de Nova (lo de «Nova's brain», «Nova remembers», «Todo mi Órbita» y la mezcla
 * del día de la parte web): aprende de lo que escuchas y saltas, entiende «no me pongas…», ordena, recomienda y
 * prepara mezclas. Todo en el móvil, con los mismos números que la web.
 */
object Cerebro {
    // ---------------------------------------------------------------- lo que recuerda
    val ban: MutableSet<String> = LinkedHashSet()
    private var w: DoubleArray? = null
    var n = 0; private set
    private var at = 0
    var target: Double? = null
    val said = ArrayList<String>()
    var saidHour = false
    private var loaded = false

    fun load() {
        ban.clear(); ban.addAll(Json.list(Prefs.get("banned"))?.map { Json.s(it) } ?: emptyList())
        w = Json.list(Prefs.get("brainW"))?.map { Json.d(it) }?.toDoubleArray()
        n = Prefs.num("brainN", 0.0).toInt(); at = Prefs.num("brainAt", 0.0).toInt()
        loaded = true
    }

    // ---------------------------------------------------------------- utilidades (las de la web)
    fun pick(l: List<String>): String = l[Random.nextInt(l.size)]
    fun <T> shuffle(l: List<T>): List<T> = l.shuffled()
    /** «seeded»: un número de 0 a 1 que sale siempre igual para el mismo texto (FNV-1a de 32 bits). */
    fun seeded(s: String): Double {
        var h = 2166136261L.toInt()
        for (ch in s) { h = h xor ch.code; h *= 16777619 }
        return (h.toLong() and 0xFFFFFFFFL) / 4294967296.0
    }
    fun cap(s: String): String = if (s.isEmpty()) s else if (s == "r&b") "R&B" else s.substring(0, 1).uppercase() + s.substring(1)
    fun argmax(a: DoubleArray): Int { var b = 0; for (i in a.indices) if (a[i] > a[b]) b = i; return b }
    fun listES(a: List<String>): String = if (a.size < 2) (a.firstOrNull() ?: "") else a.dropLast(1).joinToString(", ") + " y " + a.last()
    /** «45 s», «31 min», «2 h 5 min». (Con espacios normales: también se dice en voz alta.) */
    fun fmtLong(s: Double): String = if (s < 59.5) "${Math.round(s)} s" else Discoteca.dura(s).replace('\u00A0', ' ')
    fun fmt(s: Double): String { if (!s.isFinite() || s <= 0) return "0:00"; val r = Math.round(s); return "${r / 60}:${(r % 60).toString().padStart(2, '0')}" }
    fun franjaOf(h: Int): Momento.Franja = Momento.FRANJAS.firstOrNull { h >= it.from && h < it.to } ?: Momento.FRANJAS[0]
    fun nameOf(t: Track): String = if (t.demo) "${t.title}, una pista de prueba" else if (t.mine) "${t.title}, cantada por ti" else if (t.artist.isNotEmpty() && t.artist != "Artista desconocido") "${t.title}, de ${t.artist}" else t.title
    private fun hourNow(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    // ---------------------------------------------------------------- «no me pongas…» y los estilos
    val GENRES: List<Pair<String, Regex>> = listOf(
        "reguetón" to Regex("reguet|reggaet|dembow|perreo"), "trap" to Regex("\\btrap\\b"), "rap" to Regex("\\brap\\b|hip hop|rapero|rapera|\\bmc\\b"),
        "pop" to Regex("\\bpop\\b"), "rock" to Regex("\\brock\\b"), "indie" to Regex("\\bindie\\b"), "electrónica" to Regex("electronic|techno|\\bhouse\\b|\\bedm\\b|\\bdance\\b"),
        "flamenco" to Regex("flamenc|rumba"), "salsa" to Regex("\\bsalsa\\b"), "bachata" to Regex("bachata"), "cumbia" to Regex("cumbia"), "corridos" to Regex("\\bcorrido|regional mexican"),
        "r&b" to Regex("\\br b\\b|rhythm and blues|\\bsoul\\b|\\brnb\\b"), "metal" to Regex("\\bmetal\\b"), "jazz" to Regex("\\bjazz\\b"), "clásica" to Regex("clasica|classical|orquesta|sinfoni"),
        "k-pop" to Regex("\\bk pop\\b|\\bkpop\\b"), "lo-fi" to Regex("\\blo fi\\b|\\blofi\\b"), "punk" to Regex("\\bpunk\\b"), "folk" to Regex("\\bfolk\\b|cantautor")
    )
    fun genreOf(q: String): String? { val n = " " + Biblio.norm(q) + " "; return GENRES.firstOrNull { it.second.containsMatchIn(n) }?.first }
    private var genreVer = 0
    private val genreMemo = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()   // (también se mira desde otros hilos)
    fun genresChanged() { genreVer++; genreMemo.clear() }
    fun taughtGenres(): Map<String, Any?> = Json.obj(Prefs.get("artistGenres")) ?: emptyMap()
    /** Lo que se sabe del artista (de Wikipedia, guardado en el móvil). */
    fun cachedFact(name: String): Map<String, Any?>? { val k = Biblio.artistKey(name); if (k.isEmpty()) return null; val c = Json.obj(Json.obj(Prefs.get("facts"))?.get(k)); return Json.obj(c?.get("f")) }
    fun trackGenres(t: Track?): Set<String> {
        if (t == null) return emptySet()
        val key = t.id + "|" + genreVer
        genreMemo[key]?.let { return it }
        val out = LinkedHashSet<String>(); val ak = Biblio.artistKey(t.artist)
        if (ak.isNotEmpty()) for (g in Json.list(taughtGenres()[ak]) ?: emptyList()) out.add(Json.s(g))
        val f = if (!t.net) cachedFact(t.artist) else null
        val txt = " " + Biblio.norm(t.genre + " " + (if (f != null) Json.s(f["desc"]) + " " + Json.s(f["text"]).take(240) else "")) + " "
        for ((g, re) in GENRES) if (re.containsMatchIn(txt)) out.add(g)
        genreMemo[key] = out; return out
    }

    /** 9.0 beta 2 · El género de una canción (lo que Nova sabe de ella) o, si no se sabe, el que parece por cómo suena. */
    internal fun genero(t: Track?, a: Mezcla.Ana? = Analizador.get(t)): Genero {
        if (t != null) for (g in trackGenres(t)) Genero.de(g)?.let { return it }
        return if (a != null) Genero.porSonido(a.bpm.toFloat(), a.energy.toFloat(), a.bright.toFloat()) else Genero.POP
    }
    /** 9.0 beta 2 · Su aire: qué cambios le van al pasar a otra ([Mezcla.fade]). Las tranquilas, tranquilas, sean de lo que sean. */
    fun aire(t: Track?): Mezcla.Aire {
        val a = Analizador.get(t); if (a != null && a.energy < 0.3) return Mezcla.Aire.CALMA
        val sabe = t != null && trackGenres(t).any { Genero.de(it) != null }
        return when (genero(t, a)) {
            Genero.REGUETON, Genero.TRAP, Genero.RAP, Genero.RNB -> Mezcla.Aire.URBANO
            Genero.ELECTRONICA -> Mezcla.Aire.ELECTRO
            Genero.FLAMENCO, Genero.SALSA, Genero.BACHATA, Genero.CUMBIA, Genero.CORRIDOS -> Mezcla.Aire.LATINO
            Genero.JAZZ, Genero.CLASICA, Genero.LOFI, Genero.FOLK, Genero.BALADA -> Mezcla.Aire.CALMA
            else -> if (sabe) Mezcla.Aire.POP else Mezcla.Aire.NADA
        }
    }

    /** Cuándo vale una regla («por las mañanas», «el finde»…). */
    fun whenActive(w: Map<String, Any?>?, c: Calendar = Calendar.getInstance()): Boolean {
        if (w == null) return true
        val fr = Json.s(w["franja"]); if (fr.isNotEmpty() && Momento.moment(c).franja.id != fr) return false
        val d = Json.list(w["dows"])?.map { Json.l(it).toInt() }; if (d != null && (c.get(Calendar.DAY_OF_WEEK) - 1) !in d) return false
        return true
    }
    private var prefsMemo: List<Map<String, Any?>>? = null
    fun prefList(): List<Map<String, Any?>> = prefsMemo ?: (Json.list(Prefs.get("prefs"))?.mapNotNull { Json.obj(it) } ?: emptyList()).also { prefsMemo = it }
    fun savePrefs(l: List<Map<String, Any?>>) { prefsMemo = l; Prefs.set("prefs", l) }
    fun prefMatches(p: Map<String, Any?>, t: Track): Boolean {
        val tg = Json.obj(p["target"]) ?: return false; val v = Json.s(tg["value"]); if (v.isEmpty()) return false
        return when (Json.s(tg["type"])) { "artist" -> Biblio.artistKey(t.artist) == v; "track" -> t.id == v; "genre" -> v in trackGenres(t); else -> false }
    }
    fun prefBlocked(t: Track, c: Calendar = Calendar.getInstance()): Boolean = prefList().any { Json.s(it["kind"]) == "avoid" && whenActive(Json.obj(it["when"]), c) && prefMatches(it, t) }
    fun prefBoost(t: Track, c: Calendar = Calendar.getInstance()): Double = prefList().count { Json.s(it["kind"]) == "boost" && whenActive(Json.obj(it["when"]), c) && prefMatches(it, t) } * 0.9
    fun prefEnergy(c: Calendar = Calendar.getInstance()): Double? = prefList().firstOrNull { Json.s(it["kind"]) == "energy" && whenActive(Json.obj(it["when"]), c) }?.let { Json.d(it["energy"]) }

    // ---------------------------------------------------------------- el mapa de tu música
    /** «poolTracks»: las que pueden sonar (sin las vetadas, y sin las de «no me pongas…» ahora, si quedan bastantes). */
    fun pool(free: Boolean = false): List<Track> {
        var base = Biblio.visible().filter { !it.net && it.id !in ban }
        // (9.0 beta 2 · con música tuya de sobra, las pistas de prueba solo suenan si las pones tú)
        if (base.count { !it.demo } >= 6) base = base.filter { !it.demo }
        if (free) return base
        val c = Calendar.getInstance(); val out = base.filter { !prefBlocked(it, c) }
        return if (out.size >= min(3, base.size)) out else base
    }

    fun vec(t: Track?): DoubleArray? {
        val a = Analizador.get(t) ?: return null
        if (!a.conEnergia) return null
        return doubleArrayOf(a.energy, if (a.conBrillo) a.bright else 0.5, min(1.0, max(0.0, ((if (a.bpm != 0.0) a.bpm else 110.0) - 70) / 100)), min(1.0, (if (a.rate != 0.0) a.rate else 3.0) / 8))
    }
    fun vdist(a: DoubleArray, b: DoubleArray): Double = Math.sqrt((a[0] - b[0]).let { it * it } + ((a[1] - b[1]) * 0.6).let { it * it } + (a[2] - b[2]).let { it * it } + ((a[3] - b[3]) * 0.5).let { it * it })

    /** De −1 a 1: lo bien que va [b] detrás de [a], por lo que has hecho siempre que han sonado seguidas. */
    fun transScore(a: String?, b: String?): Double = if (a != null && b != null) tanh(Memoria.detras(a, b) / 2) else 0.0

    // ---------------------------------------------------------------- qué canciones se saltan (regresión logística)
    private val W0 = doubleArrayOf(-1.3, -0.9, -0.5, 2.4, -0.9, -0.9, 1.6, -1.6, 0.5, 0.25, 0.15)
    /** [dow] y [con]: qué día es (0, domingo) y con qué se está oyendo ([Con]; vacío, no se sabe). */
    class Ctx(val now: Long, val hour: Int, val prev: String?, val prevArtist: String, val vec: DoubleArray?, val aff: Map<String, Double>, val dow: Int = 0, val con: String = "")
    fun ctx(prev: Track?): Ctx {
        val st = Memoria.stats(30); val amax = st.artists.firstOrNull()?.sec?.takeIf { it != 0.0 } ?: 1.0
        return Ctx(System.currentTimeMillis(), hourNow(), prev?.id, if (prev != null) Biblio.artistKey(prev.artist) else "", vec(prev), st.artists.take(40).associate { it.key to it.sec / amax },
            Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1, Libreta.salida()?.clase ?: "")
    }
    fun feat(t: Track, c: Ctx, hour: Int = c.hour): DoubleArray {
        val v = vec(t); val cv = c.vec; val p = Biblio.plays(t).toDouble(); val sk = t.skips.toDouble()
        var hm = 0.0
        val hs = t.hours
        if (hs != null && hs.size == 24) { val tot = hs.sum(); if (tot >= 2) hm = (hs[hour] + 0.5 * (hs[(hour + 23) % 24] + hs[(hour + 1) % 24])) / tot }
        val ak = Biblio.artistKey(t.artist)
        return doubleArrayOf(1.0, if (Biblio.liked(t)) 1.0 else 0.0, ln(1 + p) / 3, sk / (p + sk + 1), hm, c.aff[ak] ?: 0.0, if (v != null && cv != null) vdist(v, cv) else 0.3,
            transScore(c.prev, t.id), if (t.lastPlayed > 0 && c.now - t.lastPlayed < 864e5) 1.0 else 0.0, if (p <= 1) 1.0 else 0.0, if (c.prevArtist.isNotEmpty() && ak == c.prevArtist) 1.0 else 0.0)
    }
    private fun weights(): DoubleArray = w?.takeIf { it.size == W0.size } ?: W0
    private fun sigmoid(z: Double) = 1 / (1 + exp(-z))
    private fun dot(a: DoubleArray, x: DoubleArray): Double { var s = 0.0; for (i in x.indices) s += a.getOrElse(i) { 0.0 } * x[i]; return s }
    fun pSkip(t: Track, c: Ctx): Double = sigmoid(dot(weights(), feat(t, c)))

    fun train(): Boolean {
        val ev = Memoria.vivas()
        class Row(val e: Escucha, val t: Track, val prev: Track?, val y: Double)
        val rows = ArrayList<Row>()
        for (i in max(1, ev.size - 3000) until ev.size) {
            val e = ev[i]; if (e.net) continue
            val y = if (e.skip) 1.0 else if (e.pct >= 0.6 || e.sec >= 120) 0.0 else continue
            val t = Lib.byId(e.id) ?: continue
            val pe = ev.getOrNull(i - 1); val prev = if (pe != null && !pe.net && e.ts - pe.ts < 25 * 60000) Lib.byId(pe.id) else null
            rows.add(Row(e, t, prev, y))
        }
        if (rows.size < 25) return false
        val st = Memoria.stats(30); val amax = st.artists.firstOrNull()?.sec?.takeIf { it != 0.0 } ?: 1.0
        val aff = st.artists.take(40).associate { it.key to it.sec / amax }
        val X = rows.map { r -> feat(r.t, Ctx(r.e.ts, r.e.hour, r.prev?.id, if (r.prev != null) Biblio.artistKey(r.prev.artist) else "", vec(r.prev), aff), r.e.hour) }
        val Y = rows.map { it.y }
        val ww = W0.copyOf(); val lr = 0.06; val lam = 0.02
        repeat(8) { for (i in X.indices) { val err = sigmoid(dot(ww, X[i])) - Y[i]; for (j in ww.indices) ww[j] -= lr * (err * X[i][j] + lam * (ww[j] - W0[j])) } }
        w = DoubleArray(ww.size) { Math.round(ww[it] * 1000) / 1000.0 }; n = rows.size; at = Memoria.cuantas
        Prefs.set("brainW", w!!.toList()); Prefs.set("brainN", n); Prefs.set("brainAt", at)
        return true
    }
    /** «Borrar mi historial»: lo aprendido de él, también. */
    fun olvida() { w = null; n = 0; at = 0; for (k in listOf("brainW", "brainN", "brainAt")) Prefs.set(k, null) }
    fun maybeTrain() { if (abs(Memoria.cuantas - at) >= 8) Biblio.io.execute { try { train() } catch (ignored: Throwable) { } } }

    // ---------------------------------------------------------------- lo que apetece, con lo que Nova recuerda
    @Volatile private var apego: Apego? = null; @Volatile private var apegoDe = -1; private val pensando = java.util.concurrent.atomic.AtomicBoolean()
    /** 9.0 beta 3 · Lo que ha aprendido de tus escuchas ([Apego]). Si hay algo nuevo se rehace aparte, y mientras vale lo de antes (null: aún no lo ha mirado, o no quieres que recuerde). */
    private fun apego(): Apego? { if (!Memoria.on()) return null; piensaLuego(); return apego }
    /** Si hay algo nuevo que mirar, aparte. */
    fun piensaLuego() { if (Memoria.on() && apegoDe != Memoria.gen && pensando.compareAndSet(false, true)) Libreta.aparte { try { piensa(); Libreta.propone() } finally { pensando.set(false) } } }
    /** Lo mira todo otra vez (nunca en el hilo de la pantalla). */
    fun piensa() = Memoria.mide("piensa") {
        val g = Memoria.gen; val hechas = HashMap<String, Int>(); for (o in Libreta.hechas()) if (o.que != "mezcla") for (id in o.ids) hechas[id] = (hechas[id] ?: 0) + 1   // (las de una sesión las elige ella)
        apego = Apego(Memoria.vivas(), Memoria.stats(0).all, System.currentTimeMillis(), { Memoria.clave(it) }, { id -> trackGenres(Lib.byId(id)).toList() }, Libreta.favoritas().mapTo(HashSet()) { it.first }, hechas); apegoDe = g
    }
    private fun cual(t: Track) = Apego.Cual(t.id, Memoria.clave(t.artist), trackGenres(t).toList())
    /** De −1 a 1, cuánto tira de ti: la eliges, la repites, la cantas… o la dejas a medias. */
    fun tira(t: Track): Double = apego()?.tira(t.id) ?: 0.0

    // ---------------------------------------------------------------- elegir lo que sigue
    class Scored(val t: Track, val s: Double)
    private class Sabido(val ana: Mezcla.Ana?, val ver: Int, val p: Mezcla.Perfil)
    private val perfiles = java.util.concurrent.ConcurrentHashMap<String, Sabido>()
    /** 9.0 beta 2 · Lo que se mira de una canción para ver si casa con otra ([Mezcla.casan]); se guarda mientras no cambie lo que se sabe de ella. */
    fun perfil(t: Track): Mezcla.Perfil {
        val a = Analizador.get(t); perfiles[t.id]?.let { if (it.ana === a && it.ver == genreVer) return it.p }
        return Mezcla.Perfil(a, trackGenres(t)).also { perfiles[t.id] = Sabido(a, genreVer, it) }
    }
    fun pieza(t: Track, gusto: Double = 0.0) = Armonia.Pieza(t.id, perfil(t), Biblio.artistKey(t.artist), gusto)
    /** Cuánto manda que cada canción case con la de antes (con «Mezclas largas», más). */
    private val pega: Double get() = if (Mezcla.Aud.long) 1.8 else 1.3
    /** Lo que apetece t ahora, case o no con lo que suena: lo que te gusta a esta hora y con lo que estás oyendo ([ap]), lo que has pedido y la energía que toca ([target]). */
    private fun apetece(t: Track, c: Ctx, target: Double?, explore: Double, strength: Double, ap: Apego?): Double {
        var s = (1 - pSkip(t, c)) * 2 + prefBoost(t) + Random.nextDouble() * explore + (ap?.de(cual(t), c.con, c.hour, c.dow) ?: 0.0)
        if (target != null) { val e = perfil(t).energia; s -= if (e.isNaN()) 0.25 * strength else abs(e - target) * strength }
        return s
    }
    private fun valen(pool: List<Track>, prev: Track?, exclude: Set<String>) = pool.filter { !it.net && it.id !in ban && it.id !in exclude && (prev == null || it.id != prev.id) }
    fun rank(pool: List<Track>, prev: Track?, target: Double? = null, exclude: Set<String> = emptySet(), explore: Double = 0.35, strength: Double = 1.6): List<Scored> {
        val c = ctx(prev); val p = prev?.let { perfil(it) }; val pg = pega; val ap = apego()
        return valen(pool, prev, exclude).map { t -> Scored(t, apetece(t, c, target, explore, strength, ap) + (if (p != null) (Mezcla.casan(p, perfil(t)) - 0.5) * pg else 0.0)) }.sortedByDescending { it.s }
    }
    /** 9.0 beta 2 · Las [n] que mejor vienen detrás de [prev], en fila: de las que más apetecen, y cada una casa con la de antes (no solo con la que suena ahora). */
    fun detras(pool: List<Track>, prev: Track?, n: Int, target: Double? = null, exclude: Set<String> = emptySet(), explore: Double = 0.35, strength: Double = 1.6): List<String> {
        val c = ctx(prev); val ap = apego(); return Armonia.cadena(valen(pool, prev, exclude).map { pieza(it, apetece(it, c, target, explore, strength, ap)) }, prev?.let { pieza(it) }, n, Random, pega).map { it.id }
    }

    /** Unas ya elegidas (las primeras, las que más pegan con lo que se busca), en el orden en que mejor siguen a [de]. */
    fun enFila(ids: List<String>, de: Track?, n: Int = ids.size): List<String> = Armonia.cadena(ids.mapNotNull { Lib.byId(it) }.let { l -> l.mapIndexed { i, t -> pieza(t, 0.6 * (l.size - i) / l.size) } }, de?.let { pieza(it) }, n, Random, pega).map { it.id }

    /** Las que suenan como t: su sonido, su estilo, su artista y lo que sueles poner al lado; en un orden en que cada una casa con la de antes. */
    fun similarTo(t: Track, k: Int = 15): List<Track> {
        val c = ctx(t); val p = perfil(t); val ak = Biblio.artistKey(t.artist)
        val l = pool().filter { it.id != t.id }.map { x ->
            val q = perfil(x); var s = (1 - pSkip(x, c)) * 0.6 + 0.4 * Mezcla.casan(p, q) + (if (p.a != null && q.a != null) Mezcla.parecen(p.a, q.a) * 1.6 else 0.3)
            if (p.generos.any { it in q.generos }) s += 0.35
            s += 0.6 * (transScore(t.id, x.id) + transScore(x.id, t.id))
            if (ak.isNotEmpty() && Biblio.artistKey(x.artist) == ak) s += 0.3
            Scored(x, s + Random.nextDouble() * 0.15)
        }.sortedByDescending { it.s }.take(k)
        val by = l.associateBy { it.t.id }
        return Armonia.cadena(l.map { pieza(it.t, it.s) }, pieza(t), k, Random, pega).mapNotNull { by[it.id]?.t }
    }

    /** La radio que se adapta: saltar aleja la energía de lo saltado; escuchar entera la acerca. */
    fun radioNext(prev: Track?, k: Int = 6): List<String> {
        val pl = pool()
        val recent = HashSet<String>(); recent.addAll(Biblio.history().take(min(12, pl.size / 2))); recent.addAll(Player.queue.subList(max(0, Player.qi - 30), min(Player.queue.size, Player.qi + 1)))
        return detras(pl, prev, k, target, recent).ifEmpty { detras(pl, prev, k, target) }
    }
    fun radioBatch(avoid: List<String> = emptyList()): List<String> {
        val prev = avoid.lastOrNull()?.let { Lib.byId(it) } ?: Player.current()
        return radioNext(prev, 8).filter { it !in avoid }
    }

    fun onBegin(t: Track) {
        try { Todo.onBegin(t) } catch (ignored: Throwable) { }
        if (t.net) return
        try { Recos.maybeOffer(t) } catch (ignored: Throwable) { }
        val v = vec(t); val pe = prefEnergy()
        if (target == null && (v != null || pe != null)) target = pe ?: v!![0]
        if (Player.source == "radio") Player.replaceAhead(radioNext(t, 6))
    }

    fun onListen(ev: Escucha) {
        val v = vec(Lib.byId(ev.id)) ?: return
        if (target == null) target = v[0]
        val tg = target!!
        if (ev.skip) target = max(0.05, min(0.95, tg + (if (v[0] >= tg) -0.12 else 0.12)))
        else if (ev.pct >= 0.6) target = tg + (v[0] - tg) * 0.3
        maybeTrain()
    }

    fun banTrack(t: Track) {
        if (t.net) return
        ban.add(t.id); Prefs.set("banned", ban.toList())
        Nativo.toast("Vale, «${t.title}» ya no sonará en la radio ni en las mezclas. Si cambias de idea, está en sus tres puntos.", 4200)
        if (Player.current()?.id == t.id) { Player.dropAhead(t.id); Player.next(false) }
    }
    fun unban(id: String) { ban.remove(id); Prefs.set("banned", ban.toList()) }

    fun moreLikeThis() {
        val t = Player.current(); if (t == null || t.net) { Nativo.toast("Pon primero una canción de tu música"); return }
        val sims = similarTo(t, 15).map { it.id }; if (sims.isEmpty()) { Nativo.toast("Aún no conozco bien tu música: escucha unas cuantas canciones más"); return }
        Player.replaceAhead(sims); Player.setSource("mix"); Player.intros = emptyMap(); Player.mixEndless = mapOf("like" to t.id)
        if (Radio.on) Radio.set(false, true)
        Nova.say(pick(listOf("A partir de ahora, canciones que suenan como ${t.title}.", "Marchando más música en la onda de ${t.title}.", "Si te gusta esta, lo que viene te va a encantar.")), "siguiente")
        Nativo.toast("Cola cambiada: canciones parecidas a esta, sin fin")
    }

    // ---------------------------------------------------------------- lo que se pide con palabras (sin IA)
    /** Si la frase pide algo de lo que saben hacer las mezclas («para entrenar», «para dormir»…). */
    fun anyIntent(q: String): Boolean = Entiende.esAnimo(q)
    // (lo que pone el móvil cuando no lo sabe, y lo que Órbita les pone a sus remixes y a tus grabaciones)
    private val SIN_ESTILO = setOf("", "unknown", "desconocido", "other", "otro", "otros", "others", "music", "musica", "misc", "varios", "various", "genre", "genero", "none", "default", "blues 0", "karaoke", "remix")
    private class Suyos(val l: List<Track>, val m: Map<String, Set<String>>)
    @Volatile private var suyos: Suyos? = null
    /** 9.0 · Los estilos que tus canciones llevan escritos y no están entre los de siempre («merengue», «bolero»), con sus canciones. */
    fun estilosTuyos(): Map<String, Set<String>> {
        val l = Lib.tracks; suyos?.let { if (it.l === l) return it.m }
        val m = HashMap<String, HashSet<String>>()
        for (t in l) if (!t.net && t.genre.isNotBlank()) for (x in t.genre.split('/', ',', ';', '|', '&', '\u0000')) { val k = Hallar.llana(x); if (k.length > 2 && k !in SIN_ESTILO && k.any { it.isLetter() } && genreOf(k) == null) m.getOrPut(k) { HashSet() }.add(t.id) }
        return m.also { suyos = Suyos(l, it) }
    }
    /** 9.0 · Si nombra un estilo (de los de siempre o de los tuyos), un ánimo o un momento. */
    fun esEstilo(q: String): Boolean = genreOf(q) != null || Entiende.esAnimo(q) || estilosTuyos().keys.any { " $q ".contains(" $it ") }
    class Req { var energy: Double? = null; var bright: Double? = null; var name = ""; var liked = false; var fresh = false; var forgotten = false
        val artists = ArrayList<String>(); val notArtists = ArrayList<String>(); var count: Int? = null; var minutes: Int? = null
        val genres = ArrayList<String>(); val notGenres = ArrayList<String>(); /** «los 80»: de qué año es cada una no se sabe. */ var decade = ""; /** «en inglés»: ni en qué idioma. */ var idioma = "" }
    private val DECADA = Regex(" (?:los|anos|decada de los|los anos) (sesenta|setenta|ochenta|noventa|dos ?mil|[6-9]0|2000) ")
    private fun tusArtistas(): List<Monton> = Musica.artistas(UiState.tracks.ifEmpty { Lib.tracks.map { Player.uiTrack(it) } })
    fun parseRequest(text: String): Req {
        val q = " " + Hallar.llana(text) + " "; val o = Req()
        val p = Entiende.peticion(q.trim()); o.energy = p.energia; o.bright = p.brillo; o.name = p.nombre; o.liked = p.favoritas; o.fresh = p.nuevas; o.forgotten = p.olvidadas
        // 9.0 · «una hora», «20 canciones», «veinte temas», «hora y media»… (Pedido, en Cuentas.kt)
        Pedido.cuanto(text).let { o.count = it.canciones; o.minutes = it.minutos }
        DECADA.find(q)?.let { o.decade = it.groupValues[1] }; o.idioma = Entiende.idioma(q.trim())
        // 9.0 · quién y qué estilo, y cuáles no: cada artista por su nombre, también si canta con otros («Quevedo, Bizarrap»)
        val m = ArrayList<Entiende.Mencion>()
        for (a in tusArtistas()) {
            if (a.clave.length < 3) continue; val k = " ${a.clave} "; var i = q.indexOf(k)
            while (i >= 0) { if (!Entiende.corriente(a.clave) || q.trim() == a.clave || Regex(" (?:de|a|con|sin|menos|salvo|excepto) $").containsMatchIn(q.substring(0, i + 1))) m.add(Entiende.Mencion("a:" + a.clave, i, i + k.length)); i = q.indexOf(k, i + 1) }
        }
        for ((g, re) in GENRES) for (x in re.findAll(q)) m.add(Entiende.Mencion("g:$g", x.range.first, x.range.last + 1))
        for (g in estilosTuyos().keys) { val i = q.indexOf(" $g "); if (i >= 0) m.add(Entiende.Mencion("g:$g", i, i + g.length + 2)) }
        val (si, no) = Entiende.quiere(q, m)
        for (x in si) (if (x[0] == 'a') o.artists else o.genres).add(x.drop(2)); for (x in no) (if (x[0] == 'a') o.notArtists else o.notGenres).add(x.drop(2))
        return o
    }

    /** Una mezcla (como la de la web: nombre, descripción, saludo, canciones, presentaciones…). */
    class Mix(var source: String, var name: String, var desc: String, var greeting: String, var ids: List<String>, var why: Map<String, String>, var intros: Map<String, String>,
              var discover: List<Map<String, String>>, var moment: String, var mood: String, var scenario: String?) {
        var request: String? = null; var note: String? = null; var endless = false; var refill: Map<String, Any?>? = null
    }

    /** 6.2 · El orden de la mezcla: la energía sigue la forma (el arco de siempre, o solo baja, o solo sube) y cada canción
     *  casa con la siguiente de tono y de ritmo, sin dos del mismo artista seguidas (Armonia.kt). */
    @Volatile var ordenFallo: String? = null
    fun arrangeArc(list: List<Track>, key: String, forma: String = "arco"): List<Track> {
        if (list.size <= 1) return list
        val ps = list.map { pieza(it) }
        val by = list.associateBy { it.id }
        val p = if (Mezcla.Aud.long) Armonia.Pesos(casa = 7.5) else Armonia.Pesos()
        val ids = try { Armonia.ordenar(ps, forma, key.hashCode().toLong(), p) } catch (e: Throwable) { ordenFallo = e.toString(); return list }
        val out = ids.mapNotNull { by[it] }
        return if (out.size == list.size) out else list
    }

    fun intentMix(text: String, pool0: List<Track>, n: Int, m: Momento.Moment): Mix {
        var pool = pool0
        val free = pool(free = true); val rq = parseRequest(text)
        if (rq.artists.isNotEmpty() || rq.genres.isNotEmpty()) { val own = pool.all { !it.demo }; pool = if (own) free.filter { !it.demo } else free }
        val now = System.currentTimeMillis(); val suyas = (rq.artists + rq.notArtists).let { l -> if (l.isEmpty()) emptyMap() else tusArtistas().filter { it.clave in l }.associateBy { it.clave } }
        val mias = rq.artists.flatMapTo(HashSet()) { suyas[it]?.ids ?: emptyList() }; val fuera = rq.notArtists.flatMapTo(HashSet()) { suyas[it]?.ids ?: emptyList() }; val tuyos = estilosTuyos()
        fun de(t: Track, g: String) = g in trackGenres(t) || tuyos[g]?.contains(t.id) == true
        var sel = pool.filter { it.id !in fuera }
        if (rq.artists.isNotEmpty()) sel = sel.filter { it.id in mias }
        var gNote = ""; var unica: Track? = null
        if (rq.genres.isNotEmpty()) {
            val g = sel.filter { t -> rq.genres.any { x -> de(t, x) } }; val gen = listES(rq.genres)
            if (g.size >= 2) sel = g else if (g.size == 1) { unica = g[0]; gNote = "De $gen solo tienes una: es la primera." }
            else gNote = "Aún no sé qué canciones tuyas son de $gen: lo voy aprendiendo, y puedes enseñarme diciendo «tal artista es ${rq.genres[0]}»."
        }
        if (rq.notGenres.isNotEmpty()) sel = sel.filter { t -> rq.notGenres.none { x -> de(t, x) } }
        val limpias = sel
        if (rq.liked) sel = sel.filter { Biblio.liked(it) }
        if (rq.fresh) sel = sel.filter { Biblio.plays(it) <= 1 }
        if (rq.forgotten) sel = sel.filter { t -> Biblio.plays(t) >= 2 && t.lastPlayed > 0 && now - t.lastPlayed > 14 * 864e5 }
        var note = ""
        // (9.0 · al ampliar, primero sin lo de «favoritas», «nuevas»… y nunca con lo que has dicho que no)
        if (sel.size < 2) { sel = limpias; if (sel.size < 2) sel = pool.filter { t -> t.id !in fuera && rq.notGenres.none { x -> de(t, x) } }; if (sel.size < 2) sel = pool; note = "No había suficientes canciones con esos filtros, así que he ampliado un poco." }
        if (rq.decade.isNotEmpty()) note = (if (note.isNotEmpty()) "$note " else "") + "De qué año es cada canción no lo sé, así que lo de los ${rq.decade} no lo he podido mirar."
        if (rq.idioma.isNotEmpty()) note = (if (note.isNotEmpty()) "$note " else "") + "En qué idioma está cada canción no lo sé, así que lo del ${rq.idioma} no lo he podido mirar."
        val target = rq.energy
        val bright = rq.bright
        if (bright != null) sel = sel.map { t -> t to (vec(t)?.get(1) ?: 0.5) }.sortedBy { abs(it.second - bright) }.take(max(n * 2, 12)).map { it.first }
        val want = rq.count ?: n
        if (target != null) { val known = sel.filter { vec(it) != null }; if (known.size >= min(want, 4)) sel = known }
        if (target != null) { val near = sel.filter { t -> val v = vec(t); v == null || abs(v[0] - target) <= 0.32 }; if (near.size >= 3) sel = near }
        val ranked = rank(sel, if (sel.size <= 3) null else Player.current(), target, explore = 0.5, strength = if (target != null) 4.5 else 1.6).map { it.t }
        var picked: List<Track>
        val mins = rq.minutes
        if (mins != null) { val l = ArrayList<Track>(); var tot = 0.0; for (t in ranked) { if (tot >= mins * 60) break; l.add(t); tot += if (t.duration > 0) t.duration else 200.0 }; picked = l }
        else picked = ranked.take(want)
        val ids = arrangeArc(picked, "req$now", if (target != null && target <= 0.35) "baja" else if (target != null && target >= 0.75) "sube" else "arco").map { it.id }.let { l -> unica?.let { u -> (listOf(u.id) + l).distinct().take(max(2, l.size)) } ?: l }
        val artistName = if (rq.artists.size in 1..3) listES(rq.artists.mapNotNull { suyas[it]?.nombre }) else ""
        if (gNote.isNotEmpty()) note = (if (note.isNotEmpty()) "$note " else "") + gNote
        val name = if (artistName.isNotEmpty()) "Solo $artistName" else if (rq.genres.isNotEmpty() && gNote.isEmpty()) "Solo ${listES(rq.genres.take(3))}" else if (rq.liked) "Tus favoritas"
            else if (rq.fresh) "Por descubrir" else if (rq.forgotten) "Las que tenías olvidadas" else rq.name.ifEmpty { "Tu petición de ${m.day}" }
        val first = ids.firstOrNull()?.let { Lib.byId(it) }
        val mix = Mix("local", name, "Elegida por ${Nova.name()} con lo que ha aprendido de ti.",
            if (first != null) "${pick(listOf("Marchando", "Hecho", "Vamos allá", "Aquí lo tienes"))}: ${name.lowercase()}. Empezamos con ${nameOf(first)}." else "",
            ids, emptyMap(), emptyMap(), emptyList(), m.label, "auto", null)
        if (note.isNotEmpty()) mix.note = note
        return mix
    }

    val MOOD_ENERGY = mapOf<String, Double?>("energia" to 0.8, "calma" to 0.22, "foco" to 0.35, "fiesta" to 0.85, "gris" to 0.3, "gym" to 0.92, "nostalgia" to null)
    fun momentEnergy(m: Momento.Moment): Double = when (m.franja.id) { "madrugada" -> 0.2; "manana" -> 0.5; "mediodia" -> 0.62; "tarde" -> 0.55; "noche" -> if (m.weekend) 0.8 else 0.35; else -> 0.5 }
    fun moodLabel(id: String): String = (Momento.MOODS.firstOrNull { it.id == id } ?: Momento.MOODS[0]).label

    fun localMix(pool: List<Track>, m: Momento.Moment, mood: String, scenario: String?, n: Int, minutes: Int = 0): Mix {
        val now = System.currentTimeMillis()
        var sel = pool
        if (mood == "nostalgia") { val f = pool.filter { Biblio.plays(it) >= 2 && it.lastPlayed > 0 && now - it.lastPlayed > 14 * 864e5 }; if (f.size >= min(4, n)) sel = f }
        val t0 = if (mood == "auto") (prefEnergy() ?: momentEnergy(m)) else MOOD_ENERGY[mood]
        val target = t0?.let { max(0.05, min(0.95, it + (if (mood == "auto") Online.weatherBias() else 0.0))) }
        val recent = Biblio.history().take(5).toSet()
        val ranked = rank(sel, Player.current(), target, recent, 0.6).map { it.t }
        val ordered = if (ranked.size >= n || minutes > 0) ranked else rank(sel, Player.current(), target, explore = 0.6).map { it.t }
        var chosen = ordered.take(n)
        if (minutes > 0) { val l = ArrayList<Track>(); var tot = 0.0; for (t in ordered) { if (tot >= minutes * 60) break; l.add(t); tot += if (t.duration > 0) t.duration else 200.0 }; chosen = l }
        val ids = arrangeArc(chosen, "mix$now").map { it.id }
        val names = if (scenario != null) listOf(cap(scenario)) else listOf("${pick(listOf("Sesión", "Ruta", "Mezcla", "Vuelta"))} de ${m.day} ${m.franja.phrase}", "${cap(m.day)} en órbita",
            if (mood == "auto") "Cara B ${m.franja.phrase}" else "Modo ${moodLabel(mood).lowercase()}")
        val first = ids.firstOrNull()?.let { Lib.byId(it) }
        return Mix("local", pick(names), "Elegida por ${Nova.name()} en tu móvil, con lo que ha aprendido de lo que escuchas y saltas.",
            if (first != null) "Te he preparado una mezcla para este ${m.day}. Abrimos con ${nameOf(first)}." else "", ids, emptyMap(), emptyMap(), emptyList(), m.label, mood, scenario)
    }

    // ---------------------------------------------------------------- la mezcla del día
    class Song(val id: String, val why: String)
    class Daily(val key: String, val pool: Int, val ids: List<String>, var name: String, var desc: String, var greeting: String, var intros: Map<String, String>, val song: Song?, var ai: Boolean, var aiTried: Boolean) {
        fun toMap(): Map<String, Any?> = linkedMapOf("v" to DAILY_V, "key" to key, "pool" to pool, "ids" to ids, "name" to name, "desc" to desc, "greeting" to greeting, "intros" to intros,
            "song" to song?.let { linkedMapOf("id" to it.id, "why" to it.why) }, "ai" to ai, "aiTried" to aiTried)
        companion object {
            fun from(m: Map<String, Any?>?): Daily? {
                if (m == null) return null
                val s = Json.obj(m["song"])
                return Daily(Json.s(m["key"]), Json.l(m["pool"]).toInt(), Json.list(m["ids"])?.map { Json.s(it) } ?: emptyList(), Json.s(m["name"]), Json.s(m["desc"]), Json.s(m["greeting"]),
                    (Json.obj(m["intros"]) ?: emptyMap()).mapValues { Json.s(it.value) }, s?.let { Song(Json.s(it["id"]), Json.s(it["why"])) }, Json.b(m["ai"]), Json.b(m["aiTried"]))
            }
        }
    }

    // ---------------------------------------------------------------- 8.1 · tu gusto
    /**
     * 8.1 · Lo que te gusta, para que «Para ti hoy» elija por parecido y no casi al azar: el peso de cada estilo (de lo
     * que escuchas entero, tus favoritas y los estilos que le dijiste a Nova) y el sonido medio de lo que más escuchas
     * (energía, brillo, ritmo y lo cargada que va, como en [vec]). [n]: cuánto se sabe (0 = nada).
     */
    class Gusto(val genres: Map<String, Double>, val sound: DoubleArray?, val n: Double) {
        val top: List<String> = genres.entries.filter { it.value >= 0.3 }.sortedByDescending { it.value }.map { it.key }.take(3)
        /** De 0 a 1: cuánto se parece una canción a lo tuyo, por su estilo y por cómo suena. */
        fun of(t: Track): Double {
            val gs = trackGenres(t)
            val g = if (gs.isEmpty() || genres.isEmpty()) -1.0 else gs.maxOf { genres[it] ?: 0.0 }
            val v = sound?.let { s -> vec(t)?.let { 1 - min(1.0, vdist(it, s) / 0.6) } } ?: -1.0
            return when { g >= 0 && v >= 0 -> 0.6 * g + 0.4 * v; g >= 0 -> g; v >= 0 -> v; else -> 0.35 }
        }
        /** El estilo tuyo que lleva [t] (el que más escuchas de los suyos), si lo lleva. */
        fun genreOf(t: Track): String? = trackGenres(t).filter { (genres[it] ?: 0.0) >= 0.3 }.maxByOrNull { genres[it] ?: 0.0 }
    }
    fun gusto(pool: List<Track>, st: Cuenta = Memoria.stats(90)): Gusto {
        val rec = st.all.associateBy { it.id }
        val gw = HashMap<String, Double>(); val sv = DoubleArray(4); var sw = 0.0; var n = 0.0
        for (t in pool) {
            if (t.demo || t.net) continue
            val r = rec[t.id]; val p = (r?.plays ?: 0).toDouble(); val sk = (r?.skips ?: 0).toDouble()
            val w = ln(1 + p) + min(1.0, (r?.sec ?: 0.0) / 900) + (if (Biblio.liked(t)) 1.2 else 0.0) - 1.5 * sk / max(1.0, p + sk)
            if (w <= 0.05) continue
            n += w
            for (g in trackGenres(t)) gw[g] = (gw[g] ?: 0.0) + w
            val v = vec(t) ?: continue
            for (i in 0 until 4) sv[i] += v[i] * w
            sw += w
        }
        // (los estilos que le dijiste a Nova —en la bienvenida o con «me gusta el…»— cuentan como mucho de lo que escuchas)
        val said = prefList().filter { Json.s(it["kind"]) == "boost" && Json.s(Json.obj(it["target"])?.get("type")) == "genre" }.map { Json.s(Json.obj(it["target"])?.get("value")) }.filter { it.isNotEmpty() }
        val mx0 = gw.values.maxOrNull() ?: 0.0
        for (g in said) gw[g] = (gw[g] ?: 0.0) + max(mx0 * 0.6, 2.0)
        val mx = gw.values.maxOrNull() ?: 0.0
        return Gusto(if (mx > 0) gw.mapValues { it.value / mx } else emptyMap(), if (sw >= 3) DoubleArray(4) { sv[it] / sw } else null, n + said.size * 2.0)
    }

    /** (9.0 beta 3: la mezcla del día elige con todo lo que Nova recuerda; la de antes se rehace) */
    private const val DAILY_V = 3
    /** Si la de hoy está por hacer. */
    fun faltaLaDeHoy(): Boolean = Json.obj(Prefs.get("daily")).let { it == null || Json.l(it["v"]) < DAILY_V || Json.s(it["key"]) != Memoria.dayKey() }

    fun buildDaily(force: Boolean = false): Daily? {
        if (!Nativo.ready) return null
        val key = Memoria.dayKey()
        var pool = pool()
        if (pool.count { !it.demo } >= 6) pool = pool.filter { !it.demo }
        val raw = Json.obj(Prefs.get("daily"))
        val cached = if (Json.l(raw?.get("v")) >= DAILY_V) Daily.from(raw) else null
        if (!force && cached != null && cached.key == key && cached.ids.isNotEmpty() && cached.ids.count { Lib.byId(it) != null } >= min(4, cached.ids.size) && abs(cached.pool - pool.size) <= max(3.0, pool.size * 0.2)) return cached
        if (pool.size < 3) return null
        val salt = if (force) java.lang.Long.toString((Math.random() * 1e9).toLong(), 36).take(5) else ""
        val seed = key + salt
        val st = Memoria.stats(30); val h = hourNow(); val now = System.currentTimeMillis()
        val artistRank = st.artists.take(12).mapIndexed { i, a -> a.key to 1 - i / 12.0 }.toMap()
        val bc = ctx(null)
        val rec = st.all.associateBy { it.id }
        // 8.1 · por parecido a lo tuyo (estilo y sonido) y lo que le dijiste a Nova; con eso, el azar pesa menos
        val gu = gusto(pool); val gk = 1.8 * min(1.0, gu.n / 6); val luck = 1.1 - 0.5 * min(1.0, gu.n / 6)
        val gs = HashMap<String, Double>(); val ap = apego()
        class Sc(val t: Track, val s: Double, val fresh: Boolean)
        val scored = pool.map { t ->
            val r = rec[t.id]; val p = (r?.plays ?: 0).toDouble(); val sk = (r?.skips ?: 0).toDouble()
            var s = ln(1 + p) * 0.9 + (if (Biblio.liked(t)) 1.1 else 0.0) + (artistRank[Biblio.artistKey(t.artist)] ?: 0.0) * 0.8
            s -= (sk / max(1.0, p + sk)) * 1.6 + (if (Memoria.skipProne(t)) 0.6 else 0.0)
            val hs = t.hours
            if (hs != null && hs.size == 24) { val tot = hs.sum(); if (tot >= 3) s += ((hs[h] + 0.5 * (hs[(h + 23) % 24] + hs[(h + 1) % 24])) / tot) * 1.2 }
            val ago = if (t.lastPlayed > 0) (now - t.lastPlayed) / 864e5 else 999.0
            if (ago < 1) s -= 1.6 else if (ago < 3) s -= 0.6 else if (ago > 20 && Biblio.plays(t) >= 3) s += 0.5
            s -= pSkip(t, bc) * 1.4
            val g = gu.of(t); gs[t.id] = g
            s += g * gk + prefBoost(t) * 0.5
            if (ap != null) s += ap.tira(t.id) * 0.9 + ap.rato(cual(t), h, bc.dow) * 0.6   // (con qué la oirás luego no se sabe todavía)
            s += seeded(seed + t.id) * luck
            Sc(t, s, Biblio.plays(t) <= 1)
        }.sortedByDescending { it.s }
        val n = min(20, max(6, Math.round(pool.size * 0.35).toInt()))
        val out = ArrayList<Track>(); val perArtist = HashMap<String, Int>()
        fun take(list: List<Sc>, k0: Int) {
            var k = k0
            for (x in list) {
                if (out.size >= n || k <= 0) break
                val a = Biblio.artistKey(x.t.artist).ifEmpty { x.t.id }
                if (x.t in out || ((perArtist[a] ?: 0) >= 2 && pool.size > 30)) continue
                out.add(x.t); perArtist[a] = (perArtist[a] ?: 0) + 1; k--
            }
        }
        take(scored.filter { !it.fresh }, Math.round(n * 0.7).toInt()); take(scored.filter { it.fresh }, n - out.size); take(scored, n - out.size)
        val ids = arrangeArc(out, seed).map { it.id }
        val m = Momento.moment()
        // la canción del día
        var song: Song? = null
        run {
            val cand = scored.take(30).filter { !it.t.demo || scored.size < 8 }.filter { it.t.lastPlayed == 0.0 || now - it.t.lastPlayed > 2 * 864e5 }
            val x = cand.sortedByDescending { it.s + (if (Biblio.liked(it.t)) 0.4 else 0.0) }.firstOrNull() ?: scored.firstOrNull() ?: return@run
            val t = x.t; val r = st.all.firstOrNull { it.id == t.id }; val ago = if (t.lastPlayed > 0) Math.round((now - t.lastPlayed) / 864e5).toInt() else 0
            val top = st.artists.firstOrNull()?.key == Biblio.artistKey(t.artist)
            val why = Libreta.porque(t).ifEmpty { null } ?: if (ap != null && ap.rato(cual(t), h, bc.dow) > 0.6) "${if (bc.dow == 0 || bc.dow == 6) "Los fines de semana" else "Entre semana"}, ${franjaOf(h).phrase}, la pones mucho."
                else if (r != null && r.plays >= 5) "La has escuchado ${r.plays} veces este mes."
                else if (Biblio.liked(t) && ago > 6) "Es de tus favoritas y hace $ago días que no suena."
                else if (top) "${t.artist} es lo que más escuchas últimamente."
                else if (x.fresh && (gs[t.id] ?: 0.0) >= 0.6) gu.genreOf(t).let { g -> if (g != null) "Apenas la has escuchado y va con lo tuyo: ${g}." else "Apenas la has escuchado, pero suena como lo que más te gusta." }
                else if (x.fresh) "Apenas la has escuchado: dale una oportunidad."
                else if (ago > 14) "Hace $ago días que no la pones." else "Encaja con tu día de hoy."
            song = Song(t.id, why)
        }
        val d = Daily(key, pool.size, ids, "Tu mezcla del ${m.day}",
            if (Memoria.cuantas > 20) "Lo que más te gusta${if (gu.top.isNotEmpty()) " (sobre todo " + joinY(gu.top) + ")" else ""}, lo que te pega a esta hora y alguna que casi no escuchas pero va con lo tuyo."
            else if (gu.top.isNotEmpty()) "Tus favoritas y canciones de lo que te gusta (${joinY(gu.top)}). Cuanto más escuches, mejor te conoceré."
            else "Tus favoritas y canciones que aún no has escuchado mucho. Cuanto más escuches, mejor te conoceré.",
            "", emptyMap(), song, false, false)
        Prefs.set("daily", d.toMap()); return d
    }

    private fun joinY(l: List<String>): String = if (l.size <= 1) l.joinToString("") else l.dropLast(1).joinToString(", ") + " y " + l.last()
    fun rediscover(nmax: Int = 4): List<Track> { val now = System.currentTimeMillis(); return Biblio.visible().filter { !it.net && !it.demo && Biblio.plays(it) >= 4 && it.lastPlayed > 0 && now - it.lastPlayed > 21 * 864e5 && !Memoria.skipProne(it) }.sortedByDescending { Biblio.plays(it) }.take(nmax) }
    /** 9.0 beta 3 · Para volver a oírlas: las que no parabas de poner hace un tiempo ([Libreta.antes]) o, si no hay bastantes, las tuyas que llevan semanas sin sonar. */
    class Regreso(val titulo: String, val linea: String, val dice: String, val l: List<Track>)
    fun regreso(): Regreso {
        val a = Libreta.antes; val l = a?.ids?.mapNotNull { Lib.byId(it) } ?: emptyList()
        return if (a != null && l.size >= 4) Regreso(a.titulo, "Lo que no parabas de poner", a.dice, l) else Regreso("Redescubre", "Hace tiempo que no suenan", "¿Te acuerdas de estas?", rediscover())
    }
    fun newArrivals(nmax: Int = 4): List<Track> { val now = System.currentTimeMillis(); return Biblio.visible().filter { !it.net && !it.demo && it.addedAt > 0 && now - it.addedAt < 14 * 864e5 && Biblio.plays(it) <= 1 }.sortedByDescending { it.addedAt }.take(nmax) }

    fun playDaily(i: Int = 0) {
        val d = buildDaily() ?: return
        val ids = d.ids.filter { Lib.byId(it) != null }; if (ids.isEmpty()) return
        val first = Lib.byId(ids[min(i, ids.size - 1)])!!
        val talk = if (i == 0) (d.greeting.ifEmpty { "${d.name}. Empezamos con ${nameOf(first)}." }) else null
        Player.playQueue(ids, i, "daily", talk?.let { it to "saludo" }, d.intros)
    }

    // ---------------------------------------------------------------- lo que dice de ti
    fun profileText(): String {
        if (Memoria.cuantas < 5) return ""
        val st = Memoria.stats(30); val out = ArrayList<String>()
        if (st.artists.isNotEmpty()) out.add("Artistas que más escucha: " + st.artists.take(6).joinToString(", ") { it.name } + ".")
        if (st.tracks.isNotEmpty()) out.add("Canciones que más pone últimamente: " + st.tracks.take(6).joinToString("; ") { "${it.title} (${it.artist})" } + ".")
        if (st.sec > 900) out.add("Suele escuchar música ${franjaOf(argmax(st.hours)).phrase}.")
        val sk = Memoria.stats(0).all.filter { it.skips >= 2 && it.skips >= it.plays }.take(5)
        if (sk.isNotEmpty()) out.add("Suele saltarse: " + sk.joinToString("; ") { it.title } + ".")
        return out.joinToString(" ")
    }

    fun pickFresh(opts: List<String>): String {
        val fresh = opts.filter { it !in said }; val line = pick(if (fresh.isNotEmpty()) fresh else opts)
        said.add(0, line); while (said.size > 14) said.removeAt(said.size - 1); return line
    }

    fun memoryLine(t: Track): String? {
        if (Memoria.cuantas < 10 || Math.random() > 0.35) return null
        val st = Memoria.stats(30); val r = st.all.firstOrNull { it.id == t.id }; val opts = ArrayList<String>()
        if (st.tracks.firstOrNull()?.id == t.id && st.tracks[0].plays >= 4) opts.add("Tu canción más escuchada del mes: ${t.title}.")
        else if (r != null && r.plays >= 5) opts.add("Esta ya la has puesto ${r.plays} veces este mes: ${t.title}.")
        if (t.prevPlayed > 0 && System.currentTimeMillis() - t.prevPlayed > 30 * 864e5 && Biblio.plays(t) >= 3) opts.add("Hacía mucho que no sonaba ${nameOf(t)}.")
        val a0 = st.artists.firstOrNull()
        if (a0 != null && a0.key == Biblio.artistKey(t.artist) && a0.plays >= 5) opts.add("De tu artista del mes, ${t.artist}: ${t.title}.")
        return if (opts.isNotEmpty()) pick(opts) else null
    }

    fun contextLine(t: Track): String? {
        val prev = Player.queue.getOrNull(Player.qi - 1)?.let { Lib.byId(it) }; val opts = ArrayList<String>()
        val v = vec(t); val pv = vec(prev)
        if (v != null && pv != null && v[0] - pv[0] > 0.22) opts.addAll(listOf("Subimos revoluciones: ${t.title}.", "Toca acelerar. ${nameOf(t)}."))
        if (v != null && pv != null && pv[0] - v[0] > 0.22) opts.addAll(listOf("Bajamos un poco el ritmo con ${t.title}.", "Respiramos un momento: ${nameOf(t)}."))
        val art = Biblio.artistKey(t.artist)
        if (art.isNotEmpty() && prev != null && Biblio.artistKey(prev.artist) == art) opts.addAll(listOf("Seguimos con ${t.artist}, que hoy no hay quien lo pare.", "Repite ${t.artist}: ${t.title}."))
        if (Biblio.plays(t) <= 1 && !t.demo) opts.addAll(listOf("Esta es nueva para ti: ${nameOf(t)}.", "Estreno: ${t.title}. Ya me dirás."))
        if (prev != null && transScore(prev.id, t.id) > 0.5) opts.add("Después de ${prev.title} siempre te pega ${t.title}.")
        if (hourNow() < 5) opts.add("Para los que seguimos despiertos: ${t.title}.")
        if (Memoria.sesion() > 3600 && !saidHour) { saidHour = true; opts.clear(); opts.add("Llevas más de una hora de música conmigo. Seguimos con ${t.title}.") }
        return if (opts.isNotEmpty() && Math.random() < 0.55) pickFresh(opts) else null
    }

    fun memFacts(): List<String> {
        val st = Memoria.stats(30); val all = Memoria.stats(0); val f = ArrayList<String>()
        if (all.n == 0) return f
        st.artists.firstOrNull()?.let { a -> f.add("Tu artista del mes es ${a.name}" + (st.artists.getOrNull(1)?.let { ", seguido de ${it.name}" } ?: "") + ".") }
        st.tracks.firstOrNull()?.let { if (it.plays >= 2) f.add("La canción que más has puesto este mes es «${it.title}» (${it.plays} veces).") }
        if (st.sec > 600) { val ph = argmax(st.hours); f.add("Escuchas más música ${franjaOf(ph).phrase}, sobre las $ph:00.") }
        if (st.sec > 1800) { val pd = argmax(st.dows); f.add("Tu día con más música es el ${Momento.DAYS[pd]}.") }
        val sk = all.all.filter { it.skips >= 2 && it.skips >= it.plays }.take(3)
        if (sk.isNotEmpty()) f.add("Sueles saltarte ${listES(sk.map { "«${it.title}»" })}, así que te las pongo menos.")
        val likes = synchronized(Lib) { ArrayList(Lib.tracks) }.count { !it.demo && Biblio.liked(it) }
        if (likes > 0) f.add("Tienes $likes ${if (likes == 1) "favorita" else "favoritas"}: salen más a menudo en tus mezclas y en la radio.")
        if (all.radioSec > 300) f.add("Has escuchado ${fmtLong(all.radioSec)} de radio por internet.")
        if (n >= 25) f.add("He aprendido de $n canciones que escuchaste enteras o saltaste: ya sé mejor qué ponerte y a qué hora.")
        Memoria.mejorPar()?.takeIf { it.third >= 2 }?.let { (a, b, _) -> val x = Lib.byId(a); val y = Lib.byId(b); if (x != null && y != null) f.add("Te gusta mucho escuchar «${y.title}» justo después de «${x.title}».") }
        return f
    }

    /** Lo que más escuchas y cuándo, en una línea (lo del mes o, si este apenas has puesto música, lo de siempre). */
    fun gustosEnCorto(): String { val st = Memoria.stats(30).takeIf { it.artists.isNotEmpty() } ?: Memoria.stats(0); return Retrato.gustos(st.artists.take(2).map { it.name }, if (st.sec > 600) franjaOf(argmax(st.hours)).phrase else "") }

    /** Lo analizado de tu música (para «Tú»). */
    fun analysedShare(): Pair<Int, Int> { val own = Lib.tracks.filter { !it.net && !it.demo }; return own.count { Analizador.get(it) != null } to own.size }

    // ---------------------------------------------------------------- analizar toda la biblioteca, poco a poco
    /** 9.0 beta 2 · Lo que Nova tiene por escuchar: primero lo que no ha oído nunca y después lo que oyó antes de la 9.0 beta 2; de cada, lo que más suena. (Las pistas de prueba, solo si hay poca música tuya.) */
    fun porOir(): List<Track> {
        val todas = synchronized(Lib) { ArrayList(Lib.tracks) }; val propias = todas.count { !it.net && !it.demo }
        return todas.filter { !it.net && (propias < 6 || !it.demo) && !it.anaFail && (it.duration == 0.0 || it.duration <= 900) && (it.size == 0L || it.size < 60_000_000L) && (Analizador.get(it) == null || Analizador.viejo(it)) && !Analizador.busy(it.id) }
            .sortedByDescending { Biblio.plays(it) + if (Analizador.get(it) == null) 1_000_000 else 0 }
    }
    private var bgDone = 0
    fun bgAnalysis(delay: Long = 8000) {
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!Nativo.on) return@postDelayed
            val charging = Nativo.charging()
            if (!Nativo.awake || Biblio.job != null || Voz.speaking) { bgAnalysis(15000); return@postDelayed }
            if (!charging && bgDone >= 24) return@postDelayed
            // (9.0 beta 2 · con poca música tuya, las de prueba también salen en la radio y en la ruleta: se hacen ahora, y así no hay que esperarlas)
            val propias = Lib.tracks.count { !it.net && !it.demo }
            if (propias < 6) Lib.tracks.firstOrNull { it.demo && Demos.file(it.id) == null }?.let { d -> Demos.render(d.id) { bgAnalysis(3000) }; return@postDelayed }
            val t = porOir().firstOrNull() ?: return@postDelayed; bgDone++
            Analizador.schedule(t) { }
            Analizador.after { if (Analizador.get(t)?.alDia != true) t.anaFail = true; bgAnalysis(if (charging) 4000 else 12000) }
        }, delay)
    }
}

/**
 * «Todo mi Órbita»: todas tus canciones, sin repetir ninguna hasta que suenen todas, en un orden que fluye.
 * 9.0 beta 2 · Las vueltas se piensan en segundo plano, antes de que hagan falta. Las canciones nuevas entran donde casan; y si se ordenó
 * con otra cuenta o desde entonces Nova ha oído muchas más canciones, lo que queda de la vuelta se ordena otra vez (menos lo que ya está en la cola).
 */
object Todo {
    private var o: MutableMap<String, Any?>? = null
    private var nextRound: MutableMap<String, Any?>? = null
    private var loaded = false
    /** Con qué cuenta se ordenan ahora (las vueltas de antes de la 9.0 beta 2 no lo dicen). */
    private const val CUENTA = 2
    /** La vuelta siguiente, ya pensada. */
    private var pensada: List<String>? = null
    private var turno = 0; private var hecho = 0
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun st(): MutableMap<String, Any?>? { if (!loaded) { o = Json.obj(Prefs.get("todo"))?.toMutableMap(); loaded = true }; return o }
    private fun order(x: Map<String, Any?>?): MutableList<String> = (Json.list(x?.get("order"))?.map { Json.s(it) } ?: emptyList()).toMutableList()
    private fun pos(x: Map<String, Any?>?): Int = Json.l(x?.get("pos")).toInt().let { if (x?.get("pos") == null) -1 else it }
    private fun save() { o?.let { Prefs.set("todo", it) } }

    fun pool(): List<Track> { val all = Cerebro.pool(free = true); val own = all.filter { !it.demo }; return if (own.size >= 2) own else all }
    private fun alive(id: String): Boolean { val t = Lib.byId(id); return t != null && !t.net && id !in Cerebro.ban }

    /** [ts] en fila: cada una casa con la siguiente, la energía va y viene y nadie se repite seguido ([Armonia.vuelta]). Detrás de [de], o sin empezar por ninguna de las [ultimas]. */
    private fun fila(ts: List<Track>, de: Track?, ultimas: Set<String>): List<String> {
        val ps = ts.map { Cerebro.pieza(it) }; if (ps.isEmpty()) return emptyList()
        if (de != null) return Armonia.vuelta(listOf(Cerebro.pieza(de)) + ps, 0, Random).drop(1).map { ps[it - 1].id }
        val otras = ps.indices.filter { ps[it].id !in ultimas }.ifEmpty { ps.indices.toList() }
        return Armonia.vuelta(ps, otras[Random.nextInt(otras.size)], Random).map { ps[it].id }
    }
    /** Lo mismo, en segundo plano (si mientras tanto se pide otra cosa, esta ya no vale). */
    private fun ordena(ts: List<Track>, de: Track?, ultimas: Set<String>, cb: (List<String>) -> Unit) {
        val n = ++turno
        Thread({ val r = try { fila(ts, de, ultimas) } catch (t: Throwable) { Nativo.note("orden: ${t.message}"); ts.map { it.id } }; main.post { if (n == turno) { hecho = n; cb(r) } } }, "orbita-orden").start()
    }
    private fun ronda(l: List<String>, cycle: Int): MutableMap<String, Any?> =
        linkedMapOf("order" to l, "pos" to -1, "cycle" to cycle, "ts" to System.currentTimeMillis(), "cuenta" to CUENTA, "oidas" to l.count { Analizador.sabe(it) })
    private fun ciclo(x: Map<String, Any?>?) = if (order(x).isEmpty()) 1 else max(1, Json.l(x?.get("cycle")).toInt()) + 1
    /** La vuelta ya pensada, si es de estas mismas canciones y no empieza por ninguna de las [ultimas]. */
    private fun coge(pl: List<Track>, ultimas: Set<String>): List<String>? { val ya = pensada; pensada = null; return ya?.takeIf { it.size == pl.size && it.firstOrNull() !in ultimas && it.toHashSet() == pl.mapTo(HashSet()) { t -> t.id } } }

    private fun falta(x: Map<String, Any?>?): Boolean { val n = order(x).size; return n == 0 || pos(x) >= n - 1 }
    /** Una vuelta nueva: la que ya estaba pensada o, si no la hay, se piensa ahora. */
    private fun nueva(pl: List<Track>, cb: () -> Unit) {
        val x = st(); val ultimas = order(x).takeLast(10).toSet(); val c = ciclo(x)
        fun pon(l: List<String>) { o = ronda(l, c); nextRound = null; save(); cb() }
        val ya = coge(pl, ultimas); if (ya != null) pon(ya) else ordena(pl, null, ultimas) { pon(it) }
    }
    /** Las canciones que han llegado después de ordenarla entran donde casan con las de al lado. */
    private fun mete(x: MutableMap<String, Any?>) {
        val ord = order(x); val have = ord.toHashSet(); val fresh = pool().filter { it.id !in have }; if (fresh.isEmpty()) return
        val p = pos(x); val f = ArrayList(ord.map { id -> Lib.byId(id)?.let { Cerebro.pieza(it) } ?: Armonia.Pieza(id, Mezcla.Perfil(null), "") })
        for (t in Cerebro.shuffle(fresh)) { val z = Cerebro.pieza(t); val at = Armonia.donde(f, z, min(p + 1, f.size), Random); f.add(at, z); ord.add(at, t.id) }
        x["order"] = ord; save()
    }
    private fun vieja(x: Map<String, Any?>) = Json.l(x["cuenta"]).toInt() != CUENTA
    /** Lo que queda de la vuelta, otra vez en orden. */
    private fun repasa(x: MutableMap<String, Any?>, cb: () -> Unit) {
        val ord = order(x); val cola = if (on()) Player.queue.toHashSet() else HashSet<String>()
        var q = pos(x) + 1; while (q < ord.size && ord[q] in cola) q++
        ordena(ord.drop(q).mapNotNull { Lib.byId(it) }, ord.getOrNull(q - 1)?.let { Lib.byId(it) }, emptySet()) { l ->
            if (o === x && order(x) == ord) { x["order"] = ord.take(q) + l; x["cuenta"] = CUENTA; x["oidas"] = ord.count { Analizador.sabe(it) }; save() }; cb()
        }
    }
    /** Al día, sin prisa: al rato de abrir y con cada canción de la vuelta. */
    fun alDia() {
        val x = st() ?: return; if (turno != hecho) return
        mete(x); val ord = order(x)
        if (ord.size - pos(x) < 60) { if (nextRound == null && pensada == null) ordena(pool(), null, ord.takeLast(12).toSet()) { pensada = it } }
        else if (vieja(x) || ord.count { Analizador.sabe(it) } > Json.l(x["oidas"]) * 1.25 + 20) repasa(x) { }
    }

    fun total(): Int { val x = st(); return if (x != null) order(x).count { alive(it) } else pool().size }

    fun after(id: String, k: Int = 12): List<String> {
        val x = st() ?: ronda(fila(pool(), null, emptySet()), 1).also { o = it; save() }
        val ord = order(x); val i0 = ord.indexOf(id)
        var i = if (i0 >= 0) i0 + 1 else pos(x) + 1
        val out = ArrayList<String>()
        while (i < ord.size && out.size < k) { if (alive(ord[i])) out.add(ord[i]); i++ }
        if (out.size < k) {
            if (nextRound == null) { val pl = pool(); val u = ord.takeLast(12).toSet(); nextRound = ronda(coge(pl, u) ?: fila(pl, null, u), ciclo(x)) }
            for (y in order(nextRound)) { if (out.size >= k) break; if (alive(y) && y !in out) out.add(y) }
        }
        return out
    }

    fun refill(): List<String> {
        if (Player.source != "todo") return emptyList()
        val last = Player.queue.lastOrNull() ?: return emptyList()
        val tail = Player.queue.takeLast(20).toSet()
        return after(last, 12).filter { it !in tail }
    }

    fun onBegin(t: Track) {
        if (Player.source != "todo" || t.net) return
        val x = st() ?: return
        val ord = order(x); val i = ord.indexOf(t.id); val p = pos(x)
        val nx = nextRound; val j = if (nx != null) order(nx).indexOf(t.id) else -1
        if (nx != null && j in 0 until 60 && (i < 0 || i <= p) && ord.drop(p + 1).none { alive(it) }) {
            nx["pos"] = j; o = nx; nextRound = null; save()
            if (Nova.voiceOn()) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (Player.current() === t) Nova.say("Ya han sonado todas tus canciones, las ${order(o).size}. Empezamos otra vuelta, en otro orden.") }, 4000)
            Nativo.onHome(); return
        }
        if (i >= 0 && i > p && i - p < 400) { x["pos"] = i; save(); Nativo.onHome() }
        alDia()
    }

    fun on(): Boolean = Player.source == "todo"

    fun startAll(fresh: Boolean = false) {
        if (fresh) { o = null; nextRound = null; loaded = true }
        val pl = pool()
        if (pl.size < 2) { Nova.say("Todavía tienes muy pocas canciones para esto. Trae más música y te las pongo todas."); return }
        val x = st(); if (x == null || falta(x)) { nueva(pl) { startAll() }; return }
        if (vieja(x)) { repasa(x) { x["cuenta"] = CUENTA; startAll() }; return }
        mete(x); val ord = order(x); val n = ord.count { alive(it) }; val p = pos(x); val begun = p >= 0
        val ids = ArrayList<String>()
        var i = p + 1; while (i < ord.size && ids.size < 40) { if (alive(ord[i])) ids.add(ord[i]); i++ }
        if (ids.isEmpty()) { o = null; loaded = true; startAll(); return }
        val talk = if (begun) "Seguimos con todas tus canciones: van ${p + 1} de $n." else Cerebro.pickFresh(listOf(
            "Vamos con todas tus canciones: $n, sin repetir ninguna hasta que suenen todas. Las he ordenado para que una lleve a la otra.",
            "Todo tu Órbita: $n canciones, ninguna repetida. Te las pongo en un orden que fluye."))
        Player.playQueue(ids, 0, "todo", if (Nova.voiceOn()) talk to "saludo" else null)
        if (!Nova.voiceOn()) Nativo.toast(talk, 4200)
        Nativo.onHome()
    }

    fun stopAll() {
        if (Player.source != "todo") return
        Player.setSource("library"); Nativo.onHome()
        Nativo.toast("Todas tus canciones: en pausa. Cuando vuelvas, sigo por donde iba.", 3600)
    }

    /** Lo de la tarjeta de «Para ti hoy»: cuántas, cuántas van, cuál es la vuelta y las próximas. */
    class Card(val n: Int, val done: Int, val cycle: Int, val on: Boolean, val next: List<String>)
    fun card(): Card? {
        val pl = pool(); if (pl.size < 8) return null
        val x = st(); val n = if (x != null) total() else pl.size
        val done = if (x != null) max(0, min(n, pos(x) + 1)) else 0
        val on = on()
        val cur = Player.current()
        val nextIds = if (x != null) after(if (on && cur != null) cur.id else (order(x).getOrNull(pos(x)) ?: ""), 4) else Cerebro.shuffle(pl.map { it.id }).take(4)
        return Card(n, done, if (x != null) Json.l(x["cycle"]).toInt() else 1, on, nextIds)
    }
}
