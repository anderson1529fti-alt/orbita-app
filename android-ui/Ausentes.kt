package __PACKAGE__

/**
 * 9.0 · Las canciones del móvil que dejan de estar, y las que cambian de número: un archivo que pasa a otra carpeta, la tarjeta de memoria fuera, otro
 * móvil con todo lo de este… Salen de tu música, pero lo tuyo de cada una (si es favorita, el nombre que le pusiste, las veces, su portada) se guarda
 * medio año. Si vuelve, con su número de siempre o con otro, está como la dejaste: también en tus listas, en el karaoke y en los proyectos. Las cuentas,
 * en [Reconoce.compara]. Nunca en el hilo de la pantalla.
 */
internal object Ausentes {
    private const val S = "ausentes"
    private const val GUARDA = 183L * 24 * 3600 * 1000
    private class Falta(val t: Track, val ts: Long)
    private var limpio = false
    /** La que sonaba cuando dejó de estar, y la que es ahora: no se cambia a media canción. */
    private var sonaba: Map<String, String> = emptyMap()

    /**
     * Lo que ha cambiado: los números que ya no son de la canción que eran ([idas]) y el que tienen ahora las que lo han cambiado ([n]); cuántas son nuevas,
     * han vuelto o ya no están; y, si esos números son ahora de otras ([tomados]), los de ahora de las que quitaste de Órbita ([ocultas]).
     */
    class Vuelta(val idas: Set<String>, val n: Map<String, String>, val nuevas: Int, val han: Int, val menos: Int, val tomados: Boolean, val ocultas: List<String>)

    /** (lo que ocupa y lo que dura, al milésimo: es el mismo archivo, aunque haya cambiado de sitio o le hayas cambiado el nombre en Órbita) */
    private fun ficha(t: Track) = Reconoce.Ficha(t.id, t.title, t.artist, t.duration, if (t.size > 0 && t.duration > 0) "${t.size}|${Math.round(t.duration * 1000)}" else "", t.edited)
    private fun faltan(): Map<String, Falta> {
        val o = LinkedHashMap<String, Falta>(); if (Store.count(S) == 0) return o; val hasta = System.currentTimeMillis() - GUARDA
        for ((k, v) in Store.recs(S)) {
            val m = Json.obj(Json.parseOr(v, null)); val t = Json.obj(m?.get("t"))?.let { Track.from(it) }; val ts = Json.l(m?.get("ts"))
            if (!limpio && ts < hasta) { Store.dropBlobs(S, k); Store.delRec(S, k) } else if (t != null) o[k] = Falta(t, ts)
        }
        limpio = true; return o
    }
    private fun guarda(k: String, t: Track, ts: Long) { if (k != t.id) lleva(t, S, k); Store.putRec(S, k, Json.str(mapOf("ts" to ts, "t" to LinkedHashMap(t.toRecord()).also { it["id"] = k }))) }
    /** Su portada, al sitio de otro número. */
    private fun lleva(t: Track, s: String, k: String) { t.cover = Store.llevaBlob(t.cover, s, k, "cover"); t.thumb = Store.llevaBlob(t.thumb, s, k, "thumb") }

    /** La has quitado de Órbita: su archivo sigue en el móvil, y puede volver. */
    fun quita(t: Track) = guarda(t.id, t, System.currentTimeMillis())

    /** Se ha vuelto a mirar el móvil. [todas], las que tiene ahora; [quitadas], las que no quieres en Órbita; [suena], la que está sonando: aunque ya no esté, se queda hasta que acabe. */
    fun alDia(todas: List<Track>, quitadas: Set<String>, suena: String?): Vuelta = synchronized(Lib) {
        val hay = todas.filter { it.id !in quitadas }; val aqui = hay.associateBy { it.id }
        val hoy = System.currentTimeMillis(); val falta = faltan(); val tenia = Lib.tracks.filter { it.dev }.associateBy { it.id }
        val c = Reconoce.compara(tenia.values.map { ficha(it) }, hay.map { ficha(it) }, falta.values.map { ficha(it.t) }, { Biblio.norm(it) }) { "falta:" + Listas.uid("") }
        val queda = suena?.takeIf { it in c.idas && it !in aqui }; val idas = c.idas.filterTo(LinkedHashSet()) { it != queda }
        val cambian = hay.filter { it.id !in c.nuevas && tenia.getValue(it.id).alDia(it) }.map { tenia.getValue(it.id) }
        val n = LinkedHashMap(sonaba.mapValues { c.n[it.value] ?: it.value }).also { it.putAll(c.n) }; val tomados = c.n.keys.any { it in c.nuevas }
        val perdidas = idas.filter { it !in c.son && it !in sonaba }; var listas = emptyList<Map<String, Any?>>()
        // (los números de las que quitaste tampoco valen ya: se buscan por su archivo)
        val ocultas = if (!tomados) emptyList() else todas.associateBy { ficha(it).src }.let { por -> quitadas.mapNotNull { o -> falta[o]?.let { ficha(it.t).src }?.takeIf { it.isNotEmpty() }?.let { por[it]?.id } } }
        Store.tx {
            // (se cambia todo lo guardado antes de tocar las canciones; si algo falla a medias, no se cambia nada)
            listas = renumera(c.n, if (tomados) hoy else 0L)
            for ((a, b) in c.son) if (a != b && a != queda) lleva(tenia[a] ?: falta.getValue(a).t, S, a)   // (primero, todas a un lado: dos pueden haberse cambiado el número)
            for ((a, b) in c.son) {
                val v = tenia[a] ?: falta.getValue(a).t; val x = aqui.getValue(b); x.recupera(v.toRecord()); if (v.addedAt > 0) x.addedAt = minOf(x.addedAt, v.addedAt)
                if (x.cover == null && v.cover != null) { if (a != b && a != queda) lleva(v, "tracks", b); x.cover = v.cover; x.thumb = v.thumb; x.coverHue = v.coverHue; x.coverSat = v.coverSat; x.artChecked = v.artChecked }
                if (a in falta) Store.delRec(S, a)
            }
            for (a in perdidas) guarda(c.aparte[a] ?: a, tenia.getValue(a), hoy)
            for ((a, k) in c.aparte) if (a !in c.idas) falta[a]?.let { Store.delRec(S, a); guarda(k, it.t, it.ts) }
            for (a in falta.keys) if (a in aqui && a !in c.nuevas) Store.delRec(S, a)                       // (apuntada, y estaba)
            for (a in idas) if (a !in aqui) Store.delRec("tracks", a)
            for (t in cambian) Lib.save(t); for (b in c.nuevas) Lib.save(aqui.getValue(b))
        }
        Lib.pon(c.nuevas.map { aqui.getValue(it) }, idas); if (listas.isNotEmpty()) Lib.listas(listas); proyectos(c.n)
        sonaba = if (queda == null) emptyMap() else n.filterKeys { it == queda }
        Vuelta(idas, n, c.nuevas.size - c.son.values.toSet().size, c.son.keys.count { it in falta }, perdidas.size, tomados, ocultas)
    }

    /** Lo guardado con los números de antes, con los de ahora: la letra, lo que Nova sabe de cada una, tus notas del karaoke, tus listas… Y lo escuchado, si alguno de esos números es ya de otra ([hasta]: lo de antes de ahora). Devuelve las listas que cambian. */
    private fun renumera(n: Map<String, String>, hasta: Long): List<Map<String, Any?>> {
        if (n.isEmpty()) return emptyList()
        for (s in listOf("lyrics", "analysis")) {
            val l = n.keys.mapNotNull { a -> Store.rec(s, a)?.let { a to it } }; for ((a, _) in l) Store.delRec(s, a)
            for ((a, v) in l) { val b = n.getValue(a); if (Store.rec(s, b) == null) Store.putRec(s, b, Reconoce.cambia(v, n)) }
        }
        val l = ArrayList<Triple<String, String, String>>(); for ((k, v) in Store.kvAll()) if (k != "devHidden") { val a = Reconoce.cambia(k, n); val b = Reconoce.cambia(v, n); if (a != k || b != v) l.add(Triple(k, a, b)) }
        for ((k, a, _) in l) if (a != k) Store.setKv(k, null)
        for ((k, a, v) in l) if (a == k || Store.kv(a) == null) Store.setKv(a, v)
        if (hasta > 0) Memoria.renumera(n, hasta)
        return Lib.playlists.mapNotNull { p ->
            val a = Json.str(p); val b = Reconoce.cambia(a, n); val m = if (a == b) null else Json.obj(Json.parseOr(b, null))
            m?.let { LinkedHashMap(it) }?.also { it["trackIds"] = Reconoce.lista((Json.list(p["trackIds"]) ?: emptyList()).map { x -> Json.s(x) }, n); Store.putRec("playlists", Json.s(it["id"]), Json.str(it)) }
        }
    }
    /** Con qué canciones se hizo cada remix. */
    private fun proyectos(n: Map<String, String>) {
        if (n.isNotEmpty()) Remix.proyArchivo("x").parentFile?.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".json")) try { val a = f.readText(); val b = Reconoce.cambia(a, n); if (a != b) f.writeText(b) } catch (e: Throwable) { Nativo.note("proyecto ${f.name}: ${e.message}") }
        }
    }
}
