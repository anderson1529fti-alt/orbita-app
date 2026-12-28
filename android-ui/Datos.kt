package __PACKAGE__

import java.io.File

/**
 * Fase 4, parte 2 · Las canciones, listas y ajustes de Órbita, ya en Android (leídos de [Store]).
 * Son los mismos registros que guardaba la parte web («trackRecord»), con los mismos nombres; lo que un registro
 * traiga y aquí no se use se guarda igual (nada se pierde al volver a escribirlo).
 */
class Track(val id: String) {
    var title = ""; var artist = ""; var album = ""; var genre = ""
    var duration = 0.0; var addedAt = 0.0
    var liked = false; var plays = 0; var lastPlayed = 0.0
    var cover: Map<String, Any?>? = null; var thumb: Map<String, Any?>? = null
    var coverHue: Double? = null; var coverSat: Double? = null
    var size = 0L; var codec = ""; var mine = false; var srcKey = ""
    var dev = false; var uri = ""; var mime = ""; var folder = ""
    /** 9.0 · Su número en el disco (0: no se sabe; en los de varios discos, 1003 es la tercera del primero). */
    var pista = 0
    var artChecked = false; var edited = false
    var skips = 0; var listenSec = 0.0; var hours: MutableList<Double>? = null
    /** Lo que el registro traía de más (de otra versión): se escribe igual que llegó. */
    val extra = LinkedHashMap<String, Any?>()
    // (no se guardan: lo que la app sabe de la canción mientras está abierta)
    var demo = false
    var prevPlayed = 0.0
    /** De internet (muestra, radio, YouTube): no está en la biblioteca. */
    var net = false
    var kind = ""; var url = ""; var art = ""; var artBig = ""; var urlAt = 0L
    /** No se ha podido analizar (no se vuelve a intentar mientras la app esté abierta). */
    var anaFail = false

    fun toRecord(): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        m["id"] = id; m["title"] = title; m["artist"] = artist; m["album"] = album
        m["genre"] = if (genre.isEmpty()) Json.Undefined else genre
        m["duration"] = duration; m["addedAt"] = addedAt; m["liked"] = liked; m["plays"] = plays; m["lastPlayed"] = lastPlayed
        m["cover"] = cover ?: Json.Undefined; m["thumb"] = thumb ?: Json.Undefined
        m["coverHue"] = coverHue ?: Json.Undefined; m["coverSat"] = coverSat ?: Json.Undefined
        m["size"] = size; m["codec"] = codec; m["mine"] = mine; m["srcKey"] = if (srcKey.isEmpty()) Json.Undefined else srcKey
        m["dev"] = dev; m["uri"] = if (uri.isEmpty()) Json.Undefined else uri; m["mime"] = if (mime.isEmpty()) Json.Undefined else mime
        m["folder"] = if (folder.isEmpty()) Json.Undefined else folder; m["pista"] = if (pista == 0) Json.Undefined else pista
        m["artChecked"] = artChecked; m["edited"] = edited; m["skips"] = skips; m["listenSec"] = listenSec; m["hours"] = hours
        for ((k, v) in extra) if (!m.containsKey(k)) m[k] = v
        return m
    }

    /** El archivo, como lo ve ahora el móvil ([x]). Lo que le hayas cambiado tú se queda. Devuelve si es distinto en algo. */
    fun alDia(x: Track): Boolean {
        var c = false
        if (!edited) {
            if (title != x.title) { title = x.title; c = true }
            if (artist != x.artist) { artist = x.artist; c = true }
            if (album != x.album) { album = x.album; c = true }
            if (x.genre.isNotEmpty() && genre != x.genre) { genre = x.genre; c = true }
        }
        if (pista != x.pista) { pista = x.pista; c = true }
        // (el archivo es otro, o antes se estaba copiando y aún no se sabía cuánto dura: eso y su portada, otra vez)
        if (uri != x.uri || size != x.size || duration <= 0 && x.duration > 0) { uri = x.uri; size = x.size; if (x.duration > 0) duration = x.duration; if (!edited) artChecked = false; c = true }
        return c
    }

    /** Recupera lo tuyo de [m], otro registro de esta canción (el de una copia de seguridad, o el que tenía antes de faltar del móvil): de cada cosa, lo que más. */
    fun recupera(m: Map<String, Any?>) {
        liked = liked || Json.b(m["liked"]); plays = maxOf(plays, Json.l(m["plays"]).toInt()); lastPlayed = maxOf(lastPlayed, Json.d(m["lastPlayed"]))
        skips = maxOf(skips, Json.l(m["skips"]).toInt()); listenSec = maxOf(listenSec, Json.d(m["listenSec"]))
        Json.list(m["hours"])?.map { Json.d(it) }?.let { r -> if (r.size == 24) { val h = hours?.takeIf { it.size == 24 } ?: MutableList(24) { 0.0 }; for (i in 0 until 24) h[i] = maxOf(h[i], r[i]); hours = h } }
        if (Json.b(m["edited"]) && !edited) { title = Json.s(m["title"]); artist = Json.s(m["artist"]); album = Json.s(m["album"]); edited = true }
    }

    companion object {
        private val KNOWN = setOf("id", "title", "artist", "album", "genre", "duration", "addedAt", "liked", "plays", "lastPlayed", "cover", "thumb",
            "coverHue", "coverSat", "size", "codec", "mine", "srcKey", "dev", "uri", "mime", "folder", "pista", "artChecked", "edited", "skips", "listenSec", "hours")

        fun from(m: Map<String, Any?>): Track? {
            val id = Json.s(m["id"]); if (id.isEmpty()) return null
            val t = Track(id)
            t.title = Json.s(m["title"]); t.artist = Json.s(m["artist"]); t.album = Json.s(m["album"]); t.genre = Json.s(m["genre"])
            t.duration = Json.d(m["duration"]); t.addedAt = Json.d(m["addedAt"])
            t.liked = Json.b(m["liked"]); t.plays = Json.l(m["plays"]).toInt(); t.lastPlayed = Json.d(m["lastPlayed"])
            t.cover = Json.obj(m["cover"]); t.thumb = Json.obj(m["thumb"])
            t.coverHue = (m["coverHue"] as? Number)?.toDouble(); t.coverSat = (m["coverSat"] as? Number)?.toDouble()
            t.size = Json.l(m["size"]); t.codec = Json.s(m["codec"]); t.mine = Json.b(m["mine"]); t.srcKey = Json.s(m["srcKey"])
            t.dev = Json.b(m["dev"]); t.uri = Json.s(m["uri"]); t.mime = Json.s(m["mime"]); t.folder = Json.s(m["folder"]); t.pista = Json.l(m["pista"]).toInt()
            t.artChecked = Json.b(m["artChecked"]); t.edited = Json.b(m["edited"])
            t.skips = Json.l(m["skips"]).toInt(); t.listenSec = Json.d(m["listenSec"])
            t.hours = Json.list(m["hours"])?.map { Json.d(it) }?.toMutableList()
            for ((k, v) in m) if (k !in KNOWN) t.extra[k] = v
            return t
        }
    }
}

/** Los ajustes (lo que la web tenía en localStorage «orbita:*»): el mismo texto JSON, leído y escrito igual. */
object Prefs {
    fun raw(k: String): String? = if (Store.ready) Store.kv(k) else null
    fun get(k: String): Any? = Json.parseOr(raw(k), null)
    fun str(k: String, d: String): String = (get(k) as? String) ?: d
    fun bool(k: String, d: Boolean): Boolean = (get(k) as? Boolean) ?: d
    fun num(k: String, d: Double): Double = (get(k) as? Number)?.toDouble() ?: d
    fun set(k: String, v: Any?) { if (Store.ready) Store.setKv(k, Json.str(v)) }
    fun del(k: String) { if (Store.ready) Store.setKv(k, null) }
}

/** La biblioteca: las canciones (del móvil, importadas y de prueba), las listas, las grabaciones y lo que quieres. */
object Lib {
    // (9.0 · ni una lista ni la otra cambian por dentro: se pone otra entera. Así la pantalla puede recorrerlas mientras se mira el móvil o llegan canciones)
    @Volatile var tracks: List<Track> = emptyList(); private set
    private val byId = java.util.concurrent.ConcurrentHashMap<String, Track>()
    @Volatile var playlists: List<Map<String, Any?>> = emptyList(); private set
    var loaded = false; private set

    @Synchronized fun load() {
        byId.clear(); val l = ArrayList<Track>()
        for ((_, v) in Store.recs("tracks")) Json.obj(Json.parseOr(v, null))?.let { Track.from(it) }?.let { l.add(it) }
        l.addAll(Demos.entries()); for (t in l) byId[t.id] = t
        tracks = l; olvidaSrc(); playlists = Store.recs("playlists").mapNotNull { Json.obj(Json.parseOr(it.second, null)) }
        loaded = true
    }

    fun byId(id: String): Track? = byId[id] ?: net[id]
    /** Las de internet que se han tocado (muestras, radios, vídeos), mientras la app está abierta. */
    val net = java.util.concurrent.ConcurrentHashMap<String, Track>()
    @Synchronized fun add(t: Track) { if (!byId.containsKey(t.id)) pon(listOf(t), emptySet()) }
    @Synchronized fun remove(id: String) { if (byId.containsKey(id)) pon(emptyList(), setOf(id)) }
    /** De un golpe: fuera las de [van] y dentro las [nuevas] (una puede tener el número de otra que se va). */
    @Synchronized fun pon(nuevas: List<Track>, van: Set<String>) {
        if (nuevas.isEmpty() && van.isEmpty()) return
        val fuera = van.mapNotNullTo(HashSet()) { byId.remove(it) }; for (t in nuevas) byId[t.id] = t
        tracks = tracks.filter { it !in fuera } + nuevas; olvidaSrc()
    }
    /** Listas tuyas, nuevas o cambiadas. */
    @Synchronized fun listas(l: List<Map<String, Any?>>) { val por = l.associateBy { Json.s(it["id"]) }; val ya = playlists.mapTo(HashSet()) { Json.s(it["id"]) }; playlists = playlists.map { por[Json.s(it["id"])] ?: it } + l.filter { Json.s(it["id"]) !in ya } }
    @Synchronized fun sinLista(id: String) { playlists = playlists.filter { Json.s(it["id"]) != id } }
    private val bySrc = HashMap<String, Track>()
    private fun olvidaSrc() = synchronized(bySrc) { bySrc.clear() }
    /** La canción de un archivo o dirección del motor. (9.0 · con su propio cerrojo: se pide al pasar de canción, y no espera a que se termine de mirar el móvil) */
    fun bySrc(src: String): Track? = synchronized(bySrc) {
        if (bySrc.isEmpty()) for (t in tracks) { val s = if (t.dev) t.uri else if (t.demo) Demos.file(t.id)?.absolutePath else null; if (!s.isNullOrEmpty()) bySrc[s] = t }
        bySrc[src] ?: tracks.firstOrNull { !it.dev && !it.demo && src(it) == src }?.also { bySrc[src] = it }
    }

    fun save(t: Track) { if (!t.demo) Store.putRec("tracks", t.id, Json.str(t.toRecord())) }

    /** 9.0 · Lo mismo que [src], pero si es una pista de prueba que aún no está hecha, la hace (tarda un poco: nunca en el hilo de la pantalla). */
    fun fuente(t: Track): String? {
        if (t.demo && Demos.file(t.id) == null) { val l = java.util.concurrent.CountDownLatch(1); Demos.render(t.id) { l.countDown() }; l.await(30, java.util.concurrent.TimeUnit.SECONDS) }
        return src(t)
    }
    /** Lo que suena: el archivo o la dirección que entiende el motor (las del móvil, por su content://). */
    fun src(t: Track): String? {
        if (t.net) return t.url.ifEmpty { null }
        if (t.demo) return Demos.file(t.id)?.absolutePath
        if (t.dev && t.uri.isNotEmpty()) return t.uri
        val a = Store.rec("audio", t.id) ?: return null
        val rel = Json.s(Json.obj(Json.parseOr(a, null))?.get("\$blob")); if (rel.isEmpty()) return null
        val f = Store.file(rel)
        return if (f.isFile) f.absolutePath else null
    }

    /** El archivo de la portada grande (o de la pequeña si no hay grande). */
    fun bigCoverFile(t: Track): File? {
        for (m in listOf(t.cover, t.thumb)) { val rel = Json.s(m?.get("\$blob")); if (rel.isNotEmpty()) { val f = Store.file(rel); if (f.isFile) return f } }
        return null
    }

    /** El archivo de la portada pequeña (o de la grande si no hay pequeña). */
    fun coverFile(t: Track): File? {
        for (m in listOf(t.thumb, t.cover)) { val rel = Json.s(m?.get("\$blob")); if (rel.isNotEmpty()) { val f = Store.file(rel); if (f.isFile) return f } }
        return null
    }
}
