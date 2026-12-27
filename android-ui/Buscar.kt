package __PACKAGE__

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * 9.0 beta 5 · Lo que hay detrás de «Buscar» (su pantalla, en Buscando.kt): una sola búsqueda que mira en tu música según se escribe
 * (canciones, artistas, discos, listas y letras) y, al parar, en internet: muestras de 30 segundos (Deezer o Apple Music) y emisoras
 * (radio-browser.info); con sus claves, también vídeos de YouTube e ideas de Nova. Y las radios por género, las tuyas y «Por conseguir».
 */
object Buscar {
    private val main = Handler(Looper.getMainLooper())
    private val net = Executors.newCachedThreadPool()

    /** El país del móvil («ccGuess»: el de su idioma, p. ej. «es-ES» → ES). */
    val cc: String by lazy {
        try {
            val ll = android.os.LocaleList.getDefault()
            for (i in 0 until ll.size()) { val l = ll[i]; if (l.script.isEmpty() && Regex("^[a-z]{2,3}$").matches(l.language) && Regex("^[A-Z]{2}$").matches(l.country)) return@lazy l.country }
        } catch (ignored: Throwable) { }
        ""
    }

    // ================================================================ lo escrito
    var q by mutableStateOf(""); private set
    /** Se está escribiendo (el cursor está en el campo). */
    var foco by mutableStateOf(false)
    /** Qué se ve de lo encontrado: «todo», «tuyas», «letras», «oir», «radios» o «youtube». */
    var ficha by mutableStateOf("todo"); private set
    val activa: Boolean get() = foco || q.isNotEmpty()
    private val alParar = Runnable { pregunta() }
    /** Lo tuyo se mira a cada letra; internet, cuando se para de escribir. */
    fun escribe(v: String) {
        val t = v.take(300); if (t == q) return
        if (q.isEmpty()) ficha = "todo"
        q = t; main.removeCallbacks(alParar); if (Rebusca.pide(t)) main.postDelayed(alParar, 600) else { oir.deja(); emisoras.deja(); ideas.deja() }
    }
    private fun pregunta() { val t = q.trim(); if (Rebusca.pide(t) && Online.on()) { oir.busca(t); emisoras.busca(t) } }
    /** «Buscar» en el teclado: todo a la vez, también lo que se gasta (las ideas de Nova y las búsquedas de YouTube). Un enlace, se pone. */
    fun ya() {
        val t = q.trim()
        when (Rebusca.que(t)) {
            Rebusca.Que.NADA -> {}
            Rebusca.Que.ENLACE -> enlace("now")
            Rebusca.Que.BUSCA -> { apunta(); main.removeCallbacks(alParar); pregunta(); if (Online.on()) { if (Ia.ready()) ideas.busca(t); if (Tubo.key().isNotEmpty()) Tubo.busca(t) } }
        }
    }
    /** Lo buscado ha servido (se ha tocado algo): se recuerda. */
    fun apunta() { if (Rebusca.que(q) == Rebusca.Que.BUSCA) Libreta.busco(q) }
    fun mira(k: String) { ficha = k; if (k == "youtube" && Rebusca.pide(q) && Online.on() && Tubo.key().isNotEmpty()) Tubo.busca(q.trim()) }
    /** true si había algo que cerrar («atrás» deja de buscar antes de irse a otro sitio). */
    fun cierra(): Boolean { if (!activa) return false; foco = false; escribe(""); return true }
    /** Lo que Nova pone de YouTube («pon el vídeo de…»): se ven los demás que ha encontrado. */
    fun enYouTube(t: String) { Nativo.go("buscar"); escribe(t); ficha = "youtube" }
    /** Buscar algo desde otro sitio: lo que ya buscaste, lo que te comparten… */
    fun otraVez(t: String) { Ventanas.close("np"); Nativo.go("buscar"); escribe(t); ficha = "todo"; ya() }

    // ================================================================ en tu música
    /** Lo tuyo que casa con [q], con sus canciones listas para verse. */
    internal class Mio(val q: String, val t: Tuyo, val filas: List<UiTrack>) { val ids by lazy { filas.map { it.id } } }
    internal var mio by mutableStateOf<Mio?>(null)
    /** Si cambia, tus listas ya no son las mismas. */
    internal fun firma(): Int = Lib.playlists.sumOf { Json.s(it["id"]).hashCode() + Json.s(it["name"]).hashCode() + (Json.list(it["trackIds"])?.size ?: 0) }
    private class De(val l: List<UiTrack>, val firma: Int, val listas: List<Monton>) {
        val por = l.associateBy { it.id }
        val fondo = Rebusca.Fondo(l.map { Buscada(it.id, it.title, it.artist, it.album, it.plays.toFloat()) }, Musica.artistas(l), Musica.discos(l), listas)
        val llaves by lazy { l.flatMapTo(HashSet()) { Rebusca.llaves(it.title, it.artist) } }
    }
    @Volatile private var de: De? = null
    private fun fondo(l: List<UiTrack>, firma: Int): De {
        val x = de; if (x != null && x.l === l && x.firma == firma) return x
        // (si justo ahora se está cambiando una lista, sin ellas: al acabar se vuelve a mirar)
        val listas = if (x != null && x.firma == firma) x.listas else try { Montones.suyas() + Paginas.novaLists().map { Montones.de(it) } } catch (e: RuntimeException) { emptyList() }
        return De(l, firma, listas).also { de = it }
    }
    /** (no en el hilo de la pantalla) */
    internal fun entre(q: String, l: List<UiTrack>, firma: Int): Mio { val d = fondo(l, firma); val t = d.fondo.busca(q, letras); return Mio(q, t, t.canciones.mapNotNull { d.por[it] }) }

    // ---------------------------------------------------------------- las letras
    private class Leida(val h: Int, val l: Hallar.Letra?)
    private val leidas = LinkedHashMap<String, Leida>(); private var leidasDe = -1; private val lector = Executors.newSingleThreadExecutor()
    @Volatile private var letras: List<Hallar.Letra> = emptyList()
    /** Cada vez que hay letras nuevas en las que mirar. */
    var letrasVa by mutableIntStateOf(0); private set
    fun conLetra(): Int = letras.size
    private val suelta = Runnable { lector.execute { leidas.clear(); letras = emptyList(); leidasDe = -1 } }
    /** Se leen las guardadas (solo las que han cambiado), para encontrar una canción por un trozo de la suya. Al irse, se sueltan al rato. */
    fun leeLetras() {
        main.removeCallbacks(suelta)
        lector.execute {
            val v = Store.letras; if (v == leidasDe) return@execute
            val ya = HashSet<String>(); var tras: String? = null; var antes = letras.size
            fun publica() { letras = leidas.values.mapNotNull { it.l }; antes = letras.size; main.post { letrasVa++ } }
            while (true) {   // (de pocas en pocas: así nadie espera a la base de datos)
                val r = Store.recs("lyrics", tras, 40); if (r.isEmpty()) break; tras = r.last().first
                for ((k, x) in r) { ya.add(k); val h = x.hashCode(); if (leidas[k]?.h != h) leidas[k] = Leida(h, letra(k, x)) }
                if (leidas.size - antes > 300) publica()
                if (r.size < 40) break
            }
            leidas.keys.retainAll(ya); leidasDe = v; publica()
        }
    }
    fun sueltaLetras() { main.removeCallbacks(suelta); main.postDelayed(suelta, 90_000) }
    private fun letra(id: String, x: String): Hallar.Letra? {
        val t = Lib.byId(id)?.takeIf { !it.net } ?: return null; val r = Json.obj(Json.parseOr(x, null)) ?: return null; val d = Json.d(r["shift"])
        val syn = Json.s(r["synced"]).let { if (it.isEmpty()) emptyList() else Letras.parseLRC(it) }.map { maxOf(0.0, it.t + d) to it.text }
        val v = syn.ifEmpty { Json.s(r["plain"]).split('\n').map { -1.0 to it } }
        return Hallar.Letra(id, v, t.listenSec.toFloat()).takeIf { it.versos > 0 }
    }

    // ================================================================ en internet
    /** Lo que trae un sitio para lo escrito. Mientras busca, sigue a la vista lo de antes; si llega algo viejo, se tira. */
    internal class Trae<T>(private val pide: (String) -> List<T>, private val falla: (Throwable) -> String) {
        var l by mutableStateOf<List<T>>(emptyList()); private set
        /** Para qué es [l], qué falló y qué se está buscando ("": nada). */
        var de by mutableStateOf(""); private set
        var err by mutableStateOf(""); private set
        var va by mutableStateOf(""); private set
        private var n = 0
        fun busca(q: String) {
            if (q == va || va.isEmpty() && q == de && err.isEmpty()) return
            val mio = ++n; va = q; err = ""
            net.execute { val (r, e) = try { pide(q) to "" } catch (t: Throwable) { emptyList<T>() to falla(t) }; main.post { if (mio == n) { l = r; de = q; err = e; va = "" } } }
        }
        fun deja() { n++; va = ""; de = ""; err = ""; l = emptyList() }
    }
    internal val oir = Trae({ sinRepetir(it, onlineSongs(it)) }) { "No he podido conectar para buscar canciones en internet." }
    private fun sinRepetir(q: String, l: List<Track>): List<Track> { val s = Rebusca.sueltas(q, l.map { DeFuera(it.id, it.title, it.artist) }, de?.llaves ?: emptySet()).toSet(); return l.filter { it.id in s } }

    class Idea(val title: String, val artist: String, val year: String, val genre: String, val why: String)
    /** Lo que añade Nova a sus ideas, o por qué no ha podido. */
    var ideasNota by mutableStateOf(""); private set
    internal val ideas = Trae({ pideIdeas(it) }) { "" }
    private fun pideIdeas(q: String): List<Idea> {
        val (r, code) = Ia.json("Eres el buscador musical de una app. La persona busca: \"$q\".\n" +
            "Devuelve hasta 8 canciones reales que existan y respondan a la búsqueda. Si es un artista, sus canciones más conocidas y alguna joya menos famosa. Si es una canción, esa canción (con su artista correcto) y otras parecidas. Si es un género, una época o un ambiente, una selección variada.\n" +
            "No inventes canciones: si dudas de que exista, no la pongas. Escribe en español de España.\n" +
            "Responde solo con JSON: {\"resultados\":[{\"titulo\":\"\",\"artista\":\"\",\"año\":\"\",\"genero\":\"\",\"motivo\":\"máximo 10 palabras\"}],\"nota\":\"opcional, una frase corta\"}", cancellable = false)
        val nota = if (r == null) Ia.errorNote(code) else Json.s(r["nota"]).take(200); main.post { ideasNota = nota }
        return (Json.list(r?.get("resultados")) ?: emptyList()).take(8).map { Json.obj(it) ?: emptyMap() }.map { x ->
            Idea(Json.s(x["titulo"]).take(120), Json.s(x["artista"]).take(120), Json.s(x["año"] ?: x["ano"]).take(10), Json.s(x["genero"]).take(40), Json.s(x["motivo"]).take(120))
        }.filter { it.title.isNotEmpty() }
    }

    /** Una muestra de 30 segundos de internet (no está en tu biblioteca). */
    private fun preview(id: String, title: String, artist: String, album: String, art: String, artBig: String, url: String, full: Double, link: String): Track {
        val t = Lib.net[id] ?: Track(id).also { Lib.net[id] = it }
        t.net = true; t.kind = "preview"; t.title = title; t.artist = artist; t.album = album; t.art = art; t.artBig = artBig
        t.url = url; t.duration = 30.0; t.urlAt = System.currentTimeMillis()
        t.extra["full"] = full; t.extra["link"] = link
        return t
    }
    /** «onlineSongs»: canciones de verdad con muestra y portada (Deezer; si falla, iTunes). */
    fun onlineSongs(q: String): List<Track> {
        try {
            val j = Json.obj(Online.getJson("https://api.deezer.com/search?q=${Online.enc(q)}&limit=25", timeout = 15000))
            val list = (Json.list(j?.get("data")) ?: emptyList()).mapNotNull { Json.obj(it) }.filter { Json.s(it["preview"]).isNotEmpty() && it["readable"] != false }
            if (list.isNotEmpty()) return list.map { x ->
                val al = Json.obj(x["album"])
                preview("dz:" + Json.s(x["id"]), Json.s(x["title_short"]).ifEmpty { Json.s(x["title"]) }, Json.s(Json.obj(x["artist"])?.get("name")), Json.s(al?.get("title")),
                    Json.s(al?.get("cover_medium")).ifEmpty { Json.s(al?.get("cover")) }, Json.s(al?.get("cover_xl")).ifEmpty { Json.s(al?.get("cover_big")) }, Json.s(x["preview"]), Json.d(x["duration"]), Json.s(x["link"]))
            }
        } catch (ignored: Throwable) { }
        val j = Online.getJson("https://itunes.apple.com/search?term=${Online.enc(q)}&media=music&entity=song&limit=25${if (cc.isNotEmpty()) "&country=" + cc.lowercase() else ""}", timeout = 15000, throwStatus = true)
        return (Json.list(Json.obj(j)?.get("results")) ?: emptyList()).mapNotNull { Json.obj(it) }.filter { Json.s(it["previewUrl"]).isNotEmpty() }.map { x ->
            val a100 = Json.s(x["artworkUrl100"])
            preview("it:" + Json.s(x["trackId"]), Json.s(x["trackName"]), Json.s(x["artistName"]), Json.s(x["collectionName"]), a100.replace("100x100", "300x300"), a100.replace("100x100", "600x600"),
                Json.s(x["previewUrl"]), Math.round(Json.d(x["trackTimeMillis"]) / 1000).toDouble(), Json.s(x["trackViewUrl"]))
        }
    }
    /** «previewFor»: la muestra de una canción concreta (la que mejor encaja con su título). */
    fun previewFor(title: String, artist: String): Track? {
        val list = onlineSongs("$title $artist".trim())
        val nt = Biblio.norm(Recos.cleanTitle(title))
        return list.firstOrNull { Biblio.norm(Recos.cleanTitle(it.title)) == nt } ?: list.firstOrNull { val n = Biblio.norm(it.title); n.contains(nt) || nt.contains(n) } ?: list.firstOrNull()
    }

    // ---------------------------------------------------------------- lo que se toca
    /** «net-play»: una tuya (desde [desde], si se sabe) y, después, la radio. */
    fun playLib(id: String, desde: Double = 0.0) {
        if (Lib.byId(id) == null) return
        Player.playQueue(listOf(id) + Cerebro.radioBatch(listOf(id)), 0, "radio", at = desde, suya = true)
        Radio.set(true, true)
    }
    fun playOnline(i: Int) { val l = oir.l; if (i in l.indices) Player.playQueue(l.map { it.id }, i, "online") }
    /** La muestra de una idea, que se está buscando (su puesto; -1, ninguna). */
    var ideaVa by mutableIntStateOf(-1); private set
    fun oyeIdea(i: Int) {
        val x = ideas.l.getOrNull(i) ?: return; if (ideaVa >= 0) return
        ideaVa = i
        net.execute {
            val t = try { previewFor(x.title, x.artist) } catch (e: Throwable) { main.post { ideaVa = -1; Nativo.toast("No he podido conectar para escucharla.") }; return@execute }
            main.post { ideaVa = -1; if (t != null) Player.playQueue(listOf(t.id), 0, "online") else Nativo.toast("No he encontrado un avance de esa canción.") }
        }
    }
    fun links(title: String, artist: String): List<Pair<String, String>> {
        val qq = Online.enc("$title $artist".trim())
        return listOf("YouTube" to "https://www.youtube.com/results?search_query=$qq", "Spotify" to "https://open.spotify.com/search/$qq", "SoundCloud" to "https://soundcloud.com/search?q=$qq")
    }

    // ================================================================ un enlace de YouTube
    fun video(): Tubo.V? = Tubo.linkFrom(q)?.let { Tubo.V(it.first, it.second, thumb = if (it.first.isEmpty()) "" else "https://i.ytimg.com/vi/${it.first}/mqdefault.jpg") }
    /** El vídeo (o la lista) del enlace pegado: ahora («now») o después de la que suena («next»). */
    fun enlace(como: String) {
        val v = video(); if (v == null) { Nativo.toast("Ese enlace no es de un vídeo ni de una lista de YouTube."); return }
        Tubo.playV(v, como); cierra(); if (como == "now") Ventanas.open("np")
    }
    /** Guarda la clave de YouTube; false si no tiene su forma. */
    fun guardaClave(k: String): Boolean {
        val v = k.replace(Regex("\\s+"), ""); if (v.isEmpty()) return false
        if (!Regex("^AIza[0-9A-Za-z_-]{35}$").matches(v)) { Nativo.toast("Esa clave no tiene la forma de una clave de Google (empieza por AIza y tiene 39 caracteres; esta tiene ${v.length}). Cópiala con el botón de copiar de la consola.", 6000); return false }
        Prefs.set("ytKey", v); Ver.bump(); Nativo.toast("Clave de YouTube guardada en este móvil"); if (Rebusca.pide(q)) Tubo.busca(q.trim()); return true
    }
    fun quitaClave() { Prefs.set("ytKey", ""); Ver.bump(); Nativo.toast("Clave de YouTube quitada") }

    // ================================================================ las radios (radio-browser.info)
    /** Tiene varios espejos que van y vienen; «all» apunta a los que están vivos. */
    @Volatile private var RB = listOf("https://all.api.radio-browser.info", "https://de2.api.radio-browser.info", "https://fi1.api.radio-browser.info", "https://nl1.api.radio-browser.info", "https://at1.api.radio-browser.info", "https://de1.api.radio-browser.info")
    @Volatile private var rbFound = false
    /**
     * 5.5 · Los espejos, escalonados: si el primero no contesta en 2,5 s se pregunta también al siguiente (y así), y vale el
     * primero que conteste bien. Antes se esperaba a cada uno hasta 8 s, dos vueltas: con varios caídos, «Sintonizando
     * emisoras…» se quedaba minutos. Como mucho 25 s en total; luego, el aviso (y la copia de otro día, si la hay).
     */
    fun rbGet(path: String): Any? {
        val hosts = (listOf(Prefs.str("rbHost", ""), RB[0]) + RB.drop(1).shuffled()).filter { it.isNotEmpty() }.distinct()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(hosts.size.coerceIn(1, 8))
        val cs = java.util.concurrent.ExecutorCompletionService<Pair<String, Any?>>(pool)
        var err: Throwable? = null
        try {
            val end = System.currentTimeMillis() + 25_000
            var started = 0; var done = 0
            while (done < hosts.size) {
                if (started < hosts.size) { val h = hosts[started++]; cs.submit { h to Online.getJson(h + path, timeout = 8000, throwStatus = true) } }
                val left = end - System.currentTimeMillis()
                if (left <= 0) break
                val f = cs.poll(if (started < hosts.size) minOf(2500L, left) else left, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                done++
                try {
                    val (h, j) = f.get()
                    if (Prefs.str("rbHost", "") != h) Prefs.set("rbHost", h)
                    discover(h)
                    return j
                } catch (e: java.util.concurrent.ExecutionException) { err = e.cause ?: e }
            }
        } finally { pool.shutdownNow() }
        throw err ?: RuntimeException("radio")
    }
    private fun discover(h: String) {
        if (rbFound) return; rbFound = true
        net.execute {
            try {
                val names = (Json.list(Online.getJson("$h/json/servers", timeout = 8000)) ?: emptyList()).mapNotNull { Json.obj(it) }.map { Json.s(it["name"]) }
                    .filter { Regex("^[a-z0-9.-]+\\.radio-browser\\.info$", RegexOption.IGNORE_CASE).matches(it) }
                if (names.isNotEmpty()) RB = listOf(RB[0]) + names.map { "https://$it" }.distinct()
            } catch (ignored: Throwable) { }
        }
    }
    val CC = listOf("" to "Todo el mundo", "ES" to "España", "MX" to "México", "AR" to "Argentina", "CO" to "Colombia", "CL" to "Chile", "PE" to "Perú", "VE" to "Venezuela", "EC" to "Ecuador", "US" to "EE. UU.",
        "CU" to "Cuba", "DO" to "Rep. Dominicana", "PR" to "Puerto Rico", "UY" to "Uruguay", "PY" to "Paraguay", "BO" to "Bolivia", "CR" to "Costa Rica", "GT" to "Guatemala", "HN" to "Honduras", "NI" to "Nicaragua",
        "PA" to "Panamá", "SV" to "El Salvador", "GB" to "Reino Unido", "FR" to "Francia", "IT" to "Italia", "DE" to "Alemania", "BR" to "Brasil", "PT" to "Portugal")
    /** Las de un género: las más escuchadas del país elegido (y una copia, por si el directorio no responde otro día). */
    class RadioSt { var list: List<Track>? = null; var loading = false; var err = ""; var stale = false; var req = 0; var de = ""; var ts = 0L }
    val radio = RadioSt()
    fun rTag(): String = Prefs.str("rTag", "")
    fun rCC(): String = Prefs.str("rCC", if (CC.any { it.first == cc }) cc else "")
    fun favs(): List<Map<String, Any?>> = (Json.list(Prefs.get("radioFavs")) ?: emptyList()).mapNotNull { Json.obj(it) }
    fun setCC(id: String) { Prefs.set("rCC", id); loadRadios() }
    /** Las radios de un género, en su hoja. */
    fun abreGenero(id: String) { Prefs.set("rTag", id); loadRadios(); Ventanas.open("genero") }

    private fun raw(s: Map<String, Any?>): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        fun put(k: String, v: Any?) { if (v != null) m[k] = v }
        put("stationuuid", s["stationuuid"]); put("name", s["name"]); put("url_resolved", Json.s(s["url_resolved"]).ifEmpty { Json.s(s["url"]) })
        put("favicon", s["favicon"]); put("country", s["country"]); put("countrycode", s["countrycode"]); put("tags", s["tags"]); put("codec", s["codec"]); put("bitrate", s["bitrate"])
        return m
    }
    /** «stationTrack»: una emisora como una canción de la cola (no está en tu biblioteca). */
    fun station(s: Map<String, Any?>): Track {
        val uuid = Json.s(s["stationuuid"]); val id = "rb:$uuid"
        val t = Lib.net[id] ?: Track(id).also { Lib.net[id] = it }
        val c = Json.s(s["countrycode"]); val tags = Json.s(s["tags"]); val kbps = Json.l(s["bitrate"]).toInt().let { if (it in 16..2000) it else 0 }
        t.net = true; t.kind = "radio"; t.title = Rebusca.emisora(Json.s(s["name"])); t.artist = Rebusca.dice(c, Json.s(s["country"]), tags, 0).ifEmpty { "Radio" }
        val fav = Json.s(s["favicon"]); t.art = if (Regex("^https?:").containsMatchIn(fav)) fav else ""
        t.url = Json.s(s["url_resolved"]).ifEmpty { Json.s(s["url"]) }; t.duration = 0.0
        t.extra["uuid"] = uuid; t.extra["country"] = Rebusca.pais(c, Json.s(s["country"])); t.extra["cc"] = c; t.extra["codec"] = Json.s(s["codec"]); t.extra["bitrate"] = kbps.toLong(); t.extra["raw"] = raw(s)
        t.extra["dice"] = Rebusca.dice(c, Json.s(s["country"]), tags, kbps)
        return t
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun pideRadios(n: Int, vararg p: Pair<String, String>): String = (listOf("limit" to "$n", "hidebroken" to "true", "order" to "clickcount", "reverse" to "true") + p.filter { it.second.isNotEmpty() }).joinToString("&") { enc(it.first) + "=" + enc(it.second) }
    /** Las que se pueden oír, cada una una vez aunque esté apuntada con varias calidades. */
    private fun buenas(j: Any?): List<Map<String, Any?>> {
        val seen = HashSet<String>()
        return (Json.list(j) ?: emptyList()).mapNotNull { Json.obj(it) }.filter { s ->
            (Json.s(s["url_resolved"]).isNotEmpty() || Json.s(s["url"]).isNotEmpty()) && !Json.b(s["hls"]) && !(s["lastcheckok"] is Number && Json.d(s["lastcheckok"]) == 0.0) && seen.add(Hallar.llana(Rebusca.emisora(Json.s(s["name"]))) + "|" + Json.s(s["countrycode"]))
        }.map { raw(it) }
    }
    /** Por su nombre, en todo el mundo (delante, las de tu país). */
    internal val emisoras = Trae({ q -> Rebusca.cerca(buenas(rbGet("/json/stations/search?" + pideRadios(100, "name" to q))), rCC().ifEmpty { cc }) { Json.s(it["countrycode"]) }.take(40).map { station(it) } }) { "El directorio de radios no responde ahora mismo." }

    private fun guardadas(p: String): Pair<Long, List<Map<String, Any?>>>? = Json.obj(Json.obj(Prefs.get("radioCache"))?.get(p))?.let { c -> Json.d(c["ts"]).toLong() to (Json.list(c["list"]) ?: emptyList()).mapNotNull { Json.obj(it) } }?.takeIf { it.second.isNotEmpty() }
    /** «loadRadios»: si hay una copia de hoy, vale; si es más vieja, se ve mientras llega la nueva. */
    fun loadRadios(otra: Boolean = false) {
        val p = pideRadios(60, "tag" to rTag(), "countrycode" to rCC()); val ahora = System.currentTimeMillis()
        if (!otra && radio.de == p && radio.list != null && radio.err.isEmpty() && !radio.stale && ahora - radio.ts < 12 * 3600_000L) return
        val my = ++radio.req; val copia = guardadas(p); radio.de = p; radio.err = ""; radio.stale = false; radio.list = copia?.second?.map { station(it) }; radio.ts = copia?.first ?: 0L
        radio.loading = otra || copia == null || ahora - copia.first > 12 * 3600_000L; Ver.bump(); if (!radio.loading) return
        net.execute {
            var raws: List<Map<String, Any?>>? = null; var status = 0
            try {
                raws = buenas(rbGet("/json/stations/search?$p")).take(40)
                try {
                    val c = LinkedHashMap(Json.obj(Prefs.get("radioCache")) ?: emptyMap())
                    c[p] = linkedMapOf("ts" to System.currentTimeMillis(), "list" to raws)
                    val keys = c.keys.sortedByDescending { Json.d(Json.obj(c[it])?.get("ts")) }.take(25)
                    Prefs.set("radioCache", LinkedHashMap<String, Any?>().apply { for (k in keys) put(k, c[k]) })
                } catch (ignored: Throwable) { }
            } catch (e: Throwable) { status = (e as? Online.HttpError)?.status ?: 0 }
            main.post {
                if (radio.req != my) return@post
                if (raws != null) { radio.list = raws.map { station(it) }; radio.ts = System.currentTimeMillis() }
                else if (copia != null) radio.stale = true
                else radio.err = if (!Online.on()) "No tienes conexión a internet." else "El directorio de radios no responde ahora mismo${if (status > 0) " (error $status, es un fallo de su servidor)" else ""}. Tus radios guardadas con el corazón siguen funcionando. Prueba otra vez en unos minutos."
                radio.loading = false; Ver.bump()
            }
        }
    }
    fun toggleFav(uuid: String) {
        val t = Lib.byId("rb:$uuid") ?: return
        val f = favs()
        val nf = if (f.any { Json.s(it["stationuuid"]) == uuid }) f.filter { Json.s(it["stationuuid"]) != uuid } else listOf(Json.obj(t.extra["raw"]) ?: return) + f
        Prefs.set("radioFavs", nf.take(60)); Ver.bump()
    }
    /** «playStation»: esa emisora (y las demás de [l] detrás), presentada por Nova. */
    fun playStation(id: String, l: List<Track>) {
        val ids = l.map { it.id }; val i = ids.indexOf(id); val t = Lib.byId(id) ?: return
        Player.playQueue(if (i >= 0) ids else listOf(id), maxOf(0, i), "online", if (Nova.intros()) radioIntro(t) to "saludo" else null)
        // (cuenta como escuchada en el directorio, como hace la web)
        val uuid = Json.s(t.extra["uuid"]); if (uuid.isNotEmpty()) net.execute { try { rbGet("/json/url/$uuid") } catch (ignored: Throwable) { } }
    }
    /** «radioIntro»: lo que dice Nova al sintonizar. */
    fun radioIntro(t: Track): String {
        val country = Json.s(t.extra["country"]); val where = if (country.isNotEmpty()) ", desde $country" else ""
        val P = when (Nova.persona()) {
            "energica" -> listOf("¡Sintonizamos ${t.title}$where!", "¡Cambio de dial! Esto es ${t.title}.")
            "tranquila" -> listOf("Te dejo con ${t.title}$where.", "Ahora suena ${t.title}.")
            "graciosa" -> listOf("Cambio de emisora: ${t.title}. Yo no cobro comisión.", "Te paso con ${t.title}$where. Sé buena con ellos.")
            "breve" -> listOf("${t.title}.")
            else -> listOf("Sintonizamos ${t.title}$where.", "Ahora, en directo: ${t.title}.", "Nos vamos a ${t.title}$where.")
        }
        return Cerebro.pick(P)
    }

    /** (pruebas) lo que se busca y lo que ha salido */
    internal fun natInfo(): JSONObject {
        fun <T> n(t: Trae<T>) = if (t.va.isNotEmpty()) -2 else if (t.err.isNotEmpty()) -3 else if (t.de.isEmpty()) -1 else t.l.size
        val m = mio; val y = Tubo.search
        return JSONObject().put("q", q).put("ficha", ficha).put("activa", activa).put("deQ", m?.q ?: "").put("montones", JSONArray(m?.t?.montones?.take(20)?.map { it.tipo + ":" + it.nombre } ?: emptyList<String>())).put("filas", JSONArray(m?.filas?.take(20)?.map { it.title } ?: emptyList<String>()))
            .put("versos", JSONArray(m?.t?.versos?.take(20)?.map { it.verso } ?: emptyList<String>())).put("letras", letras.size).put("online", n(oir)).put("onErr", oir.err).put("emisoras", n(emisoras)).put("eErr", emisoras.err).put("ideas", n(ideas))
            .put("yt", if (y == null) -1 else if (y.loading) -2 else y.results?.size ?: -3).put("radios", if (radio.loading) -2 else radio.list?.size ?: -1).put("rErr", radio.err).put("rTag", rTag()).put("rNames", JSONArray(radio.list?.take(3)?.map { it.title.take(24) } ?: emptyList<String>()))
    }
}

/** Imágenes de internet en las filas (logos de radios, miniaturas de YouTube), guardadas en el móvil para la próxima. */
object NetImg {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(2)
    val got = mutableStateMapOf<String, ImageBitmap>()
    private val order = ArrayDeque<String>()
    private val asked = HashSet<String>()
    val failed = mutableStateMapOf<String, Boolean>()
    fun want(url: String, sidePx: Int) {
        if (url.isEmpty() || !asked.add(url)) return
        io.execute {
            val f = Online.cachedImage(url)
            val bmp = try {
                if (f == null) null else {
                    val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.absolutePath, o)
                    var s = 1; while (o.outWidth / (s * 2) >= sidePx && o.outHeight / (s * 2) >= sidePx) s *= 2
                    val o2 = BitmapFactory.Options(); o2.inSampleSize = s
                    BitmapFactory.decodeFile(f.absolutePath, o2)?.asImageBitmap()
                }
            } catch (t: Throwable) { null }
            main.post {
                if (bmp == null) { failed[url] = true; return@post }
                got[url] = bmp; order.addLast(url)
                while (order.size > 160) { val old = order.removeFirst(); got.remove(old); asked.remove(old) }
            }
        }
    }
}
