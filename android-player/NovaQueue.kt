package __PACKAGE__

import org.json.JSONArray
import org.json.JSONObject

/**
 * 4.2 · La cola del reproductor, en Kotlin. Es la misma lógica que tenía NovaSession.java (3.5 b3 – 4.1): la canción
 * que suena, las que vienen (con sus fundidos), repetir y las vueltas de la lista. No usa nada de Android, para poder
 * probarla sola.
 */
class PItem {
    var src = ""
    var id = ""            // 4.2: la canción de la app (para reconocerla al volver a abrir Órbita)
    var title = ""
    var artist = ""
    var album = ""
    var dur = 0.0
    /** Su volumen igualado (NaN: no se sabe). */
    var g = Float.NaN
    /** 9.0 · Cómo se pasa a esta desde la de antes: la partitura que escribe Mezcla.fade y toca el motor (null: pegada, sin nada). */
    var cruce: NovaAudioEngine.Item? = null
    /** 9.0 beta 2 · Qué cambio es (Mezcla.Fade.style) y si se ha pensado con las dos canciones ya escuchadas (no se guardan). */
    var estilo = 0; var pensado = false
    /** Único para cada canción de la cola (la misma canción dos veces son dos): lo usa el aviso de Android. */
    var uid: Long = nextUid()

    fun engineItem(): NovaAudioEngine.Item = cruce ?: NovaAudioEngine.Item(src, 0.0, 0.0, 0.0, g)
    /** Por dónde empieza si se pone con un botón: sin el silencio de su principio. */
    val desde: Double get() = cruce?.let { if (it.sa >= 0) it.sa else it.st } ?: 0.0

    /** Otra igual, con su propio uid (para repetir la lista). */
    fun copy(): PItem {
        val o = PItem()
        o.src = src; o.id = id; o.title = title; o.artist = artist; o.album = album; o.dur = dur; o.g = g; o.cruce = cruce
        return o
    }

    /** Para guardarla. entera: con su partitura (las que vienen pronto); si no, con un fundido suave en su sitio. */
    fun toJson(entera: Boolean): JSONObject {
        val o = JSONObject()
        o.put("src", src); o.put("id", id); o.put("title", title); o.put("artist", artist); o.put("album", album); o.put("dur", dur)
        if (!g.isNaN()) o.put("g", g.toDouble())
        val c = cruce ?: return o
        o.put("xf", c.xf); o.put("at", c.at); o.put("st", c.st); o.put("fin", c.fin); o.put("sa", c.sa)
        val p = c.pts
        if (!entera || p == null) return o
        o.put("rate", c.rate); o.put("gridA", c.gridA); o.put("beatA", c.beatA); o.put("gridB", c.gridB); o.put("beatB", c.beatB)
        o.put("wait", c.wait); o.put("mark", c.mark); o.put("ecoT", c.ecoT); o.put("ecoBeat", c.ecoBeat); o.put("ecoG", c.ecoG)
        if (c.truco > 0) { o.put("truco", c.truco); o.put("trT", c.trT); o.put("trD", c.trD); o.put("trP", c.trP); o.put("trS", c.trS) }
        o.put("pts", JSONArray().also { a -> for (v in p) a.put(v.toDouble()) })
        return o
    }

    companion object {
        private var serial = 0L
        @Synchronized private fun nextUid(): Long = ++serial

        /** Lo guardado (también lo de antes de la 9.0: sin partitura, un fundido suave). */
        fun fromJson(j: JSONObject): PItem? {
            val it = PItem()
            it.src = j.optString("src", "")
            if (it.src.isEmpty()) return null
            it.id = j.optString("id", "")
            it.title = j.optString("title", ""); it.artist = j.optString("artist", ""); it.album = j.optString("album", "")
            it.dur = num(j, "dur", 0.0)
            val g = num(j, "g", Double.NaN)
            it.g = if (g.isNaN()) Float.NaN else g.toFloat()
            val c = NovaAudioEngine.Item(it.src, num(j, "xf", 0.0).coerceIn(0.0, 90.0), num(j, "at", 0.0), num(j, "st", 0.0), it.g)
            c.fin = num(j, "fin", 0.0); c.sa = num(j, "sa", -1.0)
            partitura(j.optJSONArray("pts"))?.let { p ->
                c.pts = p; c.rate = num(j, "rate", 1.0).coerceIn(0.85, 1.15)
                c.gridA = num(j, "gridA", 0.0); c.beatA = num(j, "beatA", 0.0); c.gridB = num(j, "gridB", 0.0); c.beatB = num(j, "beatB", 0.0)
                c.wait = num(j, "wait", 0.0); c.mark = num(j, "mark", -1.0); c.ecoT = num(j, "ecoT", -1.0); c.ecoBeat = num(j, "ecoBeat", 0.0); c.ecoG = num(j, "ecoG", 0.0)
                val tr = j.optInt("truco", 0); if (tr in 1..3) { c.truco = tr; c.trT = num(j, "trT", -1.0); c.trD = num(j, "trD", 0.0).coerceIn(0.0, 4.0); c.trP = num(j, "trP", 0.0); c.trS = num(j, "trS", 0.0) }
            }
            if (c.xf > 0 || c.at > 0 || c.st > 0) it.cruce = c
            return it
        }

        /** Filas de seis con sus segundos en orden (o null, si lo guardado no se entiende). */
        private fun partitura(a: JSONArray?): FloatArray? {
            if (a == null || a.length() < 12 || a.length() % 6 != 0) return null
            val p = FloatArray(a.length()) { a.optDouble(it, Double.NaN).toFloat() }
            if (p.any { it.isNaN() || it.isInfinite() }) return null
            for (i in 6 until p.size step 6) if (p[i] < p[i - 6]) return null
            return p
        }

        private fun num(j: JSONObject, k: String, d: Double): Double {
            val v = j.opt(k)
            return if (v is Number) v.toDouble() else d
        }
    }
}

class NovaQueue {
    companion object {
        const val REP_OFF = 0
        const val REP_ONE = 1
        const val REP_ALL = 2
        /** 9.0 · De cuántas de las que vienen se guarda la partitura entera (120 enteras serían medio mega cada vez). */
        private const val GUARDA = 6
        fun repeatOf(s: String?): Int = when (s) { "one" -> REP_ONE; "all" -> REP_ALL; else -> REP_OFF }
        fun repeatName(r: Int): String = when (r) { REP_ONE -> "one"; REP_ALL -> "all"; else -> "off" }

        /** Lo guardado (null si no hay nada que poner). */
        fun parse(o: JSONObject?): Saved? {
            if (o == null) return null
            val a = o.optJSONArray("items") ?: return null
            val list = ArrayList<PItem>()
            var idx = o.optInt("index", 0)
            for (i in 0 until a.length()) {
                val p = a.optJSONObject(i)?.let { PItem.fromJson(it) }
                if (p == null) { if (i < idx) idx--; continue }
                list.add(p)
            }
            if (list.isEmpty()) return null
            val pos = o.optDouble("pos", 0.0)
            return Saved(list, idx.coerceIn(0, list.size - 1), repeatOf(o.optString("repeat", "off")), o.optInt("cycle", 0), if (pos.isNaN() || pos < 0) 0.0 else pos)
        }
    }

    /** Lo guardado: la lista, cuál sonaba y por dónde iba. */
    class Saved(val items: List<PItem>, val index: Int, val repeat: Int, val cycle: Int, val pos: Double)

    val items = ArrayList<PItem>()
    var index = -1
    var slot = 0
    /** Repetir (no, esta, toda la lista) y cuántas canciones forman una vuelta de la lista (0: no se sabe). */
    var repeat = REP_OFF
    var cycle = 0

    @Synchronized fun item(i: Int): PItem? = if (i >= 0 && i < items.size) items[i] else null
    @Synchronized fun now(): PItem? = item(index)
    @Synchronized fun isEmpty(): Boolean = items.isEmpty() || index < 0

    @Synchronized fun set(list: List<PItem>, idx: Int, slot: Int, repeat: Int, cycle: Int) {
        val old = ArrayList(items)
        val oldIdx = index
        items.clear(); items.addAll(list)
        this.index = if (list.isEmpty()) -1 else idx.coerceIn(0, list.size - 1)
        // las que ya estaban (en el mismo sitio respecto a la que suena) siguen siendo las mismas para Android: la app
        // vuelve a mandar la cola a menudo y el aviso no tiene por qué ver una cola nueva cada vez
        if (oldIdx >= 0 && index >= 0 && this.slot == slot) {
            // dónde estaba antes la que suena ahora (la más cercana a la que sonaba)
            val cur = list[index].src
            var at = -1
            for (j in old.indices) if (old[j].src == cur && (at < 0 || Math.abs(j - oldIdx) < Math.abs(at - oldIdx))) at = j
            if (at >= 0) {
                val shift = at - index
                for (k in list.indices) { val o = old.getOrNull(k + shift); if (o != null && o.src == list[k].src) list[k].uid = o.uid }
            }
        }
        this.slot = slot; this.repeat = repeat; this.cycle = maxOf(0, cycle)
    }

    @Synchronized fun clear() { items.clear(); index = -1 }

    /** La cola desde la canción i (las siguientes, para el motor). */
    @Synchronized fun after(i: Int): List<NovaAudioEngine.Item> {
        val out = ArrayList<NovaAudioEngine.Item>()
        if (repeat == REP_ONE) {
            // repetir esta: la misma otra vez, pegada y desde el principio
            val it = item(i)
            if (it != null) out.add(NovaAudioEngine.Item(it.src, 0.0, 0.0, 0.0, it.g))
            return out
        }
        for (k in i + 1 until items.size) out.add(items[k].engineItem())
        return out
    }

    /**
     * Repetir toda la lista: cuando quedan pocas, otra vuelta al final (la app manda la lista entera desde la que
     * suena). Así sigue sonando aunque la app no despierte. Devuelve si ha cambiado.
     */
    @Synchronized fun extend(): Boolean {
        if (repeat != REP_ALL || cycle <= 0 || cycle > items.size || index < items.size - 3) return false
        val again = items.subList(items.size - cycle, items.size).map { it.copy() }
        items.addAll(again)
        // las de hace mucho ya no hacen falta (solo unas pocas, para «anterior»)
        if (index > 60) {
            val cut = index - 3
            items.subList(0, cut).clear()
            index -= cut
        }
        return true
    }

    /** El motor ha pasado solo a otra canción de la cola (o un botón lo ha hecho): se busca en la cola. */
    @Synchronized fun onSource(slot: Int, src: String?): Boolean {
        if (slot != this.slot || src == null) return false
        var found = -1
        val here = item(index)
        if (repeat == REP_ONE && here != null && src == here.src) found = index
        var k = maxOf(0, index + 1)
        while (k < items.size && found < 0) { if (src == items[k].src) found = k; k++ }
        k = 0
        while (k < items.size && found < 0) { if (src == items[k].src) found = k; k++ }
        if (found >= 0) index = found
        return found >= 0
    }

    // ---------------------------------------------------------------- guardar y recuperar
    @Synchronized fun toJson(pos: Double): JSONObject {
        val o = JSONObject()
        o.put("v", 1); o.put("index", index); o.put("slot", slot); o.put("repeat", repeatName(repeat)); o.put("cycle", cycle)
        o.put("pos", pos); o.put("ts", System.currentTimeMillis())
        val a = JSONArray()
        for ((i, it) in items.withIndex()) a.put(it.toJson(i in index..index + GUARDA))
        o.put("items", a)
        return o
    }
}
