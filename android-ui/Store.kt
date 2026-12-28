package __PACKAGE__

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Fase 4, parte 2 · Los datos de Órbita, en Android.
 *
 * Lo que la parte web guardaba en localStorage («orbita:*») y en IndexedDB («orbita»: tracks, audio, playlists, voice,
 * wishlist, analysis, events, lyrics), aquí: una base SQLite y archivos.
 *  - kv:  los ajustes (clave → el mismo texto JSON que había en localStorage)
 *  - rec: los registros de cada almacén (almacén + clave → JSON)
 *  - ev:  las escuchas, todas y para siempre, en orden (con su número de siempre) y con su fecha aparte ([ts], 9.0 beta 3): así las de
 *         un rato se leen sin mirar las demás
 * Un Blob de la web (el audio de una canción importada, una portada, una grabación de «Tu voz») es aquí un archivo;
 * en el JSON queda en su sitio {"$blob": ruta relativa, "type", "size", "name"}.
 */
object Store {
    private var helper: Helper? = null
    lateinit var root: File; private set
    /** 9.0 beta 2 · La app, aunque no haya ninguna pantalla abierta ([OrbitaNoche]). */
    @Volatile var app: Context? = null; private set

    @Synchronized fun init(ctx: Context) {
        if (helper != null) return
        val app = ctx.applicationContext; this.app = app
        root = File(app.filesDir, "orbita").also { it.mkdirs() }
        val h = Helper(app); lee(h.writableDatabase); helper = h
    }

    val ready: Boolean get() = helper != null
    /** (pruebas) 1: no espera al disco en cada cosa que se apunta; 2: sí. */
    fun espera(): Int = db.rawQuery("PRAGMA synchronous", null).use { if (it.moveToFirst()) it.getInt(0) else -1 }
    private val db: SQLiteDatabase get() = helper!!.writableDatabase

    // ---------------------------------------------------------------- ajustes
    // (8.4 beta 16 · se leen de la base una vez, al abrir, y luego de memoria: la pantalla los mira a cada momento —decenas al
    //  abrir una ventana, y cada cuarto de segundo aunque nadie toque nada— y cada mirada era una consulta. Lo que cambia se
    //  apunta en los dos sitios, dentro de la misma operación: así, si dos hilos cambian lo mismo, manda el mismo en los dos)
    private val ajustes = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun lee(d: SQLiteDatabase) {
        d.beginTransactionNonExclusive()   // (mientras se leen, que nadie cambie uno a medias)
        try {
            val m = HashMap<String, String>()
            try { d.rawQuery("SELECT k, v FROM kv", null).use { while (it.moveToNext()) m[it.getString(0)] = it.getString(1) } }
            catch (t: Throwable) {   // (si uno no cabe al leerlos juntos, de uno en uno: solo se queda sin leer ese, como antes)
                val ks = ArrayList<String>(); d.rawQuery("SELECT k FROM kv", null).use { while (it.moveToNext()) ks.add(it.getString(0)) }
                for (k in ks) try { d.rawQuery("SELECT v FROM kv WHERE k = ?", arrayOf(k)).use { if (it.moveToFirst()) m[k] = it.getString(0) } } catch (ignored: Throwable) { }
            }
            ajustes.keys.retainAll(m.keys); ajustes.putAll(m)
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
    }

    fun kv(k: String): String? = ajustes[k]

    fun setKv(k: String, v: String?) = tx {
        if (v == null) { db.delete("kv", "k = ?", arrayOf(k)); ajustes.remove(k) }
        else { db.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE); ajustes[k] = v }
        Unit
    }

    fun kvAll(): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        db.rawQuery("SELECT k, v FROM kv ORDER BY k", null).use { while (it.moveToNext()) m[it.getString(0)] = it.getString(1) }
        return m
    }

    // ---------------------------------------------------------------- registros
    fun rec(s: String, k: String): String? = db.rawQuery("SELECT v FROM rec WHERE s = ? AND k = ?", arrayOf(s, k)).use { if (it.moveToFirst()) it.getString(0) else null }

    /** (9.0) Cuántas veces ha cambiado alguna letra guardada: quien ya las leyó todas sabe así si tiene que volver a mirarlas. */
    @Volatile var letras = 0; private set
    fun putRec(s: String, k: String, v: String) {
        if (s == "lyrics") letras++
        db.insertWithOnConflict("rec", null, ContentValues().apply { put("s", s); put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun delRec(s: String, k: String) { if (s == "lyrics") letras++; db.delete("rec", "s = ? AND k = ?", arrayOf(s, k)) }

    /** Los de un almacén, por orden de clave: de [limit] en [limit] a partir de la clave [after] (sin incluirla). */
    fun recs(s: String, after: String? = null, limit: Int = 100000): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val q = if (after == null) db.rawQuery("SELECT k, v FROM rec WHERE s = ? ORDER BY k LIMIT ?", arrayOf(s, limit.toString()))
                else db.rawQuery("SELECT k, v FROM rec WHERE s = ? AND k > ? ORDER BY k LIMIT ?", arrayOf(s, after, limit.toString()))
        q.use { while (it.moveToNext()) out.add(it.getString(0) to it.getString(1)) }
        return out
    }

    /** Solo las claves (sin leer lo que guardan). */
    fun claves(s: String): Set<String> = db.rawQuery("SELECT k FROM rec WHERE s = ?", arrayOf(s)).use { val o = HashSet<String>(it.count * 2); while (it.moveToNext()) o.add(it.getString(0)); o }
    fun count(s: String): Int = db.rawQuery("SELECT COUNT(*) FROM rec WHERE s = ?", arrayOf(s)).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun stores(): List<String> {
        val out = ArrayList<String>()
        db.rawQuery("SELECT DISTINCT s FROM rec ORDER BY s", null).use { while (it.moveToNext()) out.add(it.getString(0)) }
        return out
    }

    // ---------------------------------------------------------------- escuchas
    fun addEvent(v: String, n: Long? = null, ts: Long = fecha(v)): Long {
        val cv = ContentValues().apply { if (n != null) put("n", n); put("v", v); put("ts", ts) }
        return db.insertWithOnConflict("ev", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }
    /** La fecha de una escucha guardada (0 si no se entiende). */
    private fun fecha(v: String): Long = Json.l(Json.obj(Json.parseOr(v, null))?.get("ts"))

    fun events(after: Long = 0, limit: Int = 100000): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        db.rawQuery("SELECT n, v FROM ev WHERE n > ? ORDER BY n LIMIT ?", arrayOf(after.toString(), limit.toString())).use { while (it.moveToNext()) out.add(it.getLong(0) to it.getString(1)) }
        return out
    }

    fun evCount(): Int = db.rawQuery("SELECT COUNT(*) FROM ev", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    // (9.0 beta 3 · por fecha, de la más antigua a la más nueva)
    /** Las de [a] a [b], sin contar el final. */
    fun evEntre(a: Long, b: Long): List<String> {
        val out = ArrayList<String>()
        db.rawQuery("SELECT v FROM ev WHERE ts >= ? AND ts < ? ORDER BY ts, n", arrayOf(a.toString(), b.toString())).use { while (it.moveToNext()) out.add(it.getString(0)) }
        return out
    }
    /** La última antes de [t]. */
    fun evAntes(t: Long): String? = db.rawQuery("SELECT v FROM ev WHERE ts < ? ORDER BY ts DESC, n DESC LIMIT 1", arrayOf(t.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
    private fun numero(q: String, vararg a: String): Long = db.rawQuery(q, a).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L }
    /** La fecha de la primera, a partir de [desde] (0: no hay). */
    fun evPrimera(desde: Long): Long = numero("SELECT MIN(ts) FROM ev WHERE ts >= ?", desde.toString())
    /** La fecha de la que hace [k] contando desde la última (0: no hay tantas). */
    fun evHaceK(k: Int): Long = numero("SELECT ts FROM ev ORDER BY ts DESC LIMIT 1 OFFSET ?", (k - 1).toString())
    fun evQuita(a: Long, b: Long): Int = db.delete("ev", "ts >= ? AND ts < ?", arrayOf(a.toString(), b.toString()))
    fun evQuita(ts: List<Long>): Int { var n = 0; tx { for (t in ts) n += db.delete("ev", "ts = ?", arrayOf(t.toString())) }; return n }
    /** Todas, una por una y sin juntarlas en memoria (para la copia). */
    fun evCada(f: (String) -> Unit) { db.rawQuery("SELECT v FROM ev ORDER BY ts, n", null).use { while (it.moveToNext()) f(it.getString(0)) } }
    /** 9.0 · Las de antes de [hasta], cada una como diga [f] (las canciones que han cambiado de número). */
    fun evCambia(hasta: Long, f: (String) -> String) = tx {
        var n = 0L
        while (true) {
            val l = db.rawQuery("SELECT n, v FROM ev WHERE n > ? AND ts < ? ORDER BY n LIMIT 500", arrayOf(n.toString(), hasta.toString())).use { c -> val o = ArrayList<Pair<Long, String>>(); while (c.moveToNext()) o.add(c.getLong(0) to c.getString(1)); o }
            if (l.isEmpty()) break; n = l.last().first
            for ((k, v) in l) { val x = f(v); if (x != v) db.execSQL("UPDATE ev SET v = ? WHERE n = ?", arrayOf<Any>(x, k)) }
        }
    }
    /** Las que hay de un momento exacto (para no repetir una al recuperar una copia). */
    fun evDe(ts: Long): List<String> = db.rawQuery("SELECT v FROM ev WHERE ts = ?", arrayOf(ts.toString())).use { val l = ArrayList<String>(); while (it.moveToNext()) l.add(it.getString(0)); l }

    // ---------------------------------------------------------------- archivos
    /** Dónde va el archivo de un Blob: el almacén, su clave y dónde estaba dentro del registro ("" = el registro entero). */
    fun blobPath(s: String, k: String, path: String): String = "blob/" + safe(s) + "/" + sha1(k + "\u0000" + path).take(24) + (if (path.isEmpty()) "" else "-" + safe(path).take(24))

    fun file(rel: String): File = File(root, rel)

    /** El archivo de una marca {"$blob": …} (o null si no lo es o no está). */
    fun blobFile(o: Any?): File? {
        // (la marca puede llegar como JSONObject o ya leída como mapa)
        val rel = when (o) { is JSONObject -> o.optString("\$blob", ""); is Map<*, *> -> (o["\$blob"] as? String) ?: ""; else -> "" }
        if (rel.isEmpty()) return null
        val f = file(rel)
        return if (f.isFile) f else null
    }

    /** Guarda unos bytes como archivo de un registro y devuelve su marca {"$blob": …, type, size}. */
    fun putBlob(s: String, k: String, path: String, bytes: ByteArray, type: String): Map<String, Any?> {
        val rel = blobPath(s, k, path); val f = file(rel); f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp"); tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        return linkedMapOf("\$blob" to rel, "type" to type, "size" to bytes.size.toLong())
    }

    /** 9.0 · Lleva el archivo de una marca al registro [k] de [s] (una canción que cambia de número). Devuelve su marca de ahora, o null si el archivo no estaba. */
    fun llevaBlob(m: Map<String, Any?>?, s: String, k: String, path: String): Map<String, Any?>? {
        val r = m?.get("\$blob") as? String ?: return m; val rel = blobPath(s, k, path); if (rel == r) return m
        val a = file(r); val b = file(rel); if (!a.isFile) return null
        b.parentFile?.mkdirs(); if (!a.renameTo(b)) { b.delete(); if (!a.renameTo(b)) return m }
        return LinkedHashMap(m).also { it["\$blob"] = rel }
    }

    /** Borra los archivos de un registro (los que dicen sus marcas). */
    fun dropBlobs(s: String, k: String) {
        val v = try { rec(s, k) } catch (t: Throwable) { null } ?: return
        fun walk(x: Any?) {
            when (x) {
                is Map<*, *> -> { val r = x["\$blob"]; if (r is String && r.startsWith("blob/")) file(r).delete(); for (y in x.values) walk(y) }
                is List<*> -> for (y in x) walk(y)
            }
        }
        walk(Json.parseOr(v, null))
    }

    /** Lo que hay guardado en archivos: cuántos y cuánto ocupan (para comprobar un traspaso). */
    fun blobStats(): Pair<Int, Long> {
        var n = 0; var b = 0L
        File(root, "blob").walkTopDown().filter { it.isFile }.forEach { n++; b += it.length() }
        return n to b
    }

    // ---------------------------------------------------------------- todo
    /** «Borrar mi historial»: todas las escuchas guardadas. */
    @Synchronized fun clearEvents() { db.delete("ev", null, null) }

    /** Borra todo (antes de un traspaso desde cero). Los archivos de la web que no son de aquí no se tocan. */
    fun clearAll() {
        tx { db.delete("kv", null, null); db.delete("rec", null, null); db.delete("ev", null, null); ajustes.clear() }
        File(root, "blob").deleteRecursively()
        File(root, "cache").deleteRecursively()
    }

    /** Todo o nada (y si es nada, los ajustes de memoria vuelven a ser los de la base: al acabar la de fuera, si iba una dentro de otra). */
    private val nada = ThreadLocal<Boolean>()
    fun <T> tx(f: () -> T): T {
        val d = db; var bien = false
        d.beginTransactionNonExclusive()
        try { val r = f(); d.setTransactionSuccessful(); bien = true; return r }
        finally {
            if (!bien) nada.set(true)
            try { d.endTransaction() } finally { if (nada.get() == true && !d.inTransaction()) { nada.remove(); lee(d) } }
        }
    }

    fun sha1(s: String): String = hex(MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)))
    fun hex(b: ByteArray): String { val sb = StringBuilder(b.size * 2); for (x in b) { val v = x.toInt() and 0xff; sb.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 15]) }; return sb.toString() }
    fun safe(s: String): String = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { inp -> val buf = ByteArray(1 shl 16); while (true) { val n = inp.read(buf); if (n <= 0) break; md.update(buf, 0, n) } }
        return hex(md.digest())
    }

    private class Helper(ctx: Context) : SQLiteOpenHelper(ctx, "orbita.db", null, 2) {
        override fun onCreate(d: SQLiteDatabase) {
            d.execSQL("CREATE TABLE kv (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
            d.execSQL("CREATE TABLE rec (s TEXT NOT NULL, k TEXT NOT NULL, v TEXT NOT NULL, PRIMARY KEY (s, k))")
            d.execSQL("CREATE TABLE ev (n INTEGER PRIMARY KEY AUTOINCREMENT, v TEXT NOT NULL)")
            conFecha(d)
        }
        override fun onUpgrade(d: SQLiteDatabase, old: Int, new: Int) { if (old < 2) conFecha(d) }
        /** (volver a una versión de antes: lo que sobra no le estorba) */
        override fun onDowngrade(d: SQLiteDatabase, old: Int, new: Int) {}
        /** 9.0 beta 3 · Cada escucha, con su fecha en su casilla (la que lleva escrita al principio: {"ts":1797912535123,…). */
        private fun conFecha(d: SQLiteDatabase) {
            d.execSQL("ALTER TABLE ev ADD COLUMN ts INTEGER NOT NULL DEFAULT 0")
            d.execSQL("UPDATE ev SET ts = CAST(substr(v, 7, 13) AS INTEGER) WHERE v LIKE '{\"ts\":%'")
            // (alguna que venga escrita en otro orden, leyéndola entera)
            val raras = ArrayList<Pair<Long, Long>>()
            d.rawQuery("SELECT n, v FROM ev WHERE ts < 1000000000000", null).use { while (it.moveToNext()) raras.add(it.getLong(0) to fecha(it.getString(1))) }
            for ((n, t) in raras) d.execSQL("UPDATE ev SET ts = ? WHERE n = ?", arrayOf<Any>(t, n))
            d.execSQL("CREATE INDEX IF NOT EXISTS ev_ts ON ev (ts)")
        }
        // (8.4 beta 16 · con el diario —WAL— no hace falta esperar al disco en cada cosa que se apunta: un «me gusta» o un ajuste no
        //  frenan la pantalla. Si Órbita se cierra de golpe no se pierde nada; si se apaga el móvil de golpe, como mucho lo último)
        override fun onConfigure(d: SQLiteDatabase) {
            d.enableWriteAheadLogging()
            if (android.os.Build.VERSION.SDK_INT >= 30) try { d.execPerConnectionSQL("PRAGMA synchronous=NORMAL", null) } catch (ignored: Throwable) { }
        }
    }
}
