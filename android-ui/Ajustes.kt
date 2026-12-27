package __PACKAGE__

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Fase 4, parte 2 · Lo que hace «Ajustes» (lo que en la web estaba repartido: «renderSound», «setEq», «renderLook»,
 * «setCity», «renderPerms», «checkUpdate», «diagCopy»…).
 */
object Ajustes {
    private val main = Handler(Looper.getMainLooper())
    private val net = Executors.newSingleThreadExecutor()

    /** Un ajuste cambiado: se guarda y la pantalla se vuelve a pintar. */
    fun set(k: String, v: Any?) {
        Prefs.set(k, v)
        when (k) {
            "lkForYou", "lkTicker" -> Inicio.mark()
            "djFreq", "who", "mascota" -> Inicio.mark()
            "anim" -> { Nativo.look(); Inicio.mark(); Nativo.act?.let { Anfitrion.fluid(it) } }
            // 8.1 · «Animar Órbita aunque el móvil no anime»
            "animSys" -> { Escala.siempre = Prefs.bool("animSys", false); Nativo.look(); Inicio.mark(); Nativo.act?.let { Anfitrion.fluid(it) } }
            "aDirect", "aLevel", "mixStyle", "mixLong" -> { Player.applyEq(); Player.resync(); Inicio.mark() }
        }
        Ver.bump()
    }

    // ---------------------------------------------------------------- la versión («APP_CFG»)
    private var cfgCache: Map<String, Any?>? = null
    /** Lo que la compilación apuntó en «app-config.js»: el repositorio, la versión, el número y si es beta. */
    fun cfg(): Map<String, Any?> {
        cfgCache?.let { return it }
        val a = Nativo.act
        val txt = try { a?.assets?.open("public/app-config.js")?.bufferedReader()?.use { it.readText() } ?: "" } catch (t: Throwable) { "" }
        val j = Regex("\\{.*\\}", RegexOption.DOT_MATCHES_ALL).find(txt)?.value
        val m = Json.obj(Json.parseOr(j ?: "{}", null)) ?: emptyMap()
        val out = LinkedHashMap(m)
        if (Json.s(out["version"]).isEmpty()) try { val pi = a?.packageManager?.getPackageInfo(a.packageName, 0); out["version"] = pi?.versionName ?: "" } catch (ignored: Throwable) { }
        cfgCache = out
        return out
    }
    fun version(): String = Json.s(cfg()["version"])
    fun versionLine(): String { val v = version(); return (if (v.isNotEmpty()) "Órbita $v" + (if (Json.b(cfg()["beta"])) " (beta)" else "") else "Órbita") + (if (CerebroGrande.included()) ", con el cerebro grande" else ", sin el cerebro grande") }

    // ---------------------------------------------------------------- las actualizaciones («checkUpdate»)
    class Update(val version: String, val url: String, val notes: String)
    @Volatile var update: Update? = null; private set

    fun checkUpdate(manual: Boolean) {
        val repo = Json.s(cfg()["repo"])
        if (repo.isEmpty()) { if (manual) Nativo.toast("Esta versión no tiene configurado un repositorio de actualizaciones."); return }
        net.execute {
            try {
                val j = Json.obj(Online.getJson("https://api.github.com/repos/$repo/releases/latest")) ?: throw IllegalStateException("sin datos")
                val build = Regex("(\\d+)$").find(Json.s(j["tag_name"]))?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val apk = (Json.list(j["assets"]) ?: emptyList()).mapNotNull { Json.obj(it) }.firstOrNull { Regex("\\.apk$", RegexOption.IGNORE_CASE).containsMatchIn(Json.s(it["name"])) }
                val mine = Json.l(cfg()["build"]).toInt()
                val up = if (build > mine && apk != null) Update(Json.s(j["tag_name"]).removePrefix("v"), Json.s(apk["browser_download_url"]), Json.s(j["body"]).split("\n").first().take(140)) else null
                Prefs.set("lastUpdateCheck", System.currentTimeMillis())
                main.post {
                    update = up; Ver.bump(); Inicio.mark()
                    if (manual && up == null) Nativo.toast("Tienes la última versión (${version()})")
                }
            } catch (t: Throwable) { if (manual) Nativo.toast("No he podido comprobar si hay versión nueva. ¿Tienes internet?") }
        }
    }
    /** El aviso de «Ahora» (si hay versión nueva y no se dijo «Luego»). */
    fun banner(): Update? { val u = update ?: return null; return if (Prefs.str("skipUpdate", "") == u.version) null else u }

    // ---------------------------------------------------------------- el espacio
    fun gb(b: Double): String = if (b >= 1e9) String.format(java.util.Locale.US, "%.1f GB", b / 1e9) else "${Math.round(b / 1e6)} MB"
    @Volatile private var storeCache: Pair<Long, Long> = 0L to 0L; @Volatile private var storeAt = 0L; @Volatile private var storeBusy = false
    /** Lo que ocupa Órbita en el móvil y lo que queda libre (se cuenta aparte, sin parar la pantalla). */
    fun storage(): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        if (now - storeAt > 20000 && !storeBusy) {
            val a = Nativo.act ?: return storeCache
            storeBusy = true
            Thread {
                fun size(f: java.io.File): Long = if (f.isFile) f.length() else (f.listFiles()?.sumOf { size(it) } ?: 0L)
                val used = try { size(a.filesDir) + (a.getDatabasePath("orbita.db")?.let { if (it.isFile) it.length() else 0L } ?: 0L) } catch (t: Throwable) { 0L }
                val free = try { a.filesDir.usableSpace } catch (t: Throwable) { 0L }
                storeCache = used to free; storeAt = System.currentTimeMillis(); storeBusy = false
                Ver.bump()
            }.apply { priority = Thread.MIN_PRIORITY }.start()
        }
        return storeCache
    }

    // ---------------------------------------------------------------- el micrófono
    fun micState(): String {
        val a = Nativo.act ?: return "prompt"
        return if (androidx.core.content.ContextCompat.checkSelfPermission(a, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) "granted"
            else if (Prefs.bool("_micAsked", false) && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(a, android.Manifest.permission.RECORD_AUDIO)) "denied" else "prompt"
    }
    fun askMic() {
        val a = Nativo.act as? androidx.activity.ComponentActivity ?: return
        Prefs.set("_micAsked", true)
        Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), android.Manifest.permission.RECORD_AUDIO) { ok ->
            Nativo.toast(if (ok == true) "Micrófono permitido" else "Has bloqueado el micrófono. Puedes activarlo en los ajustes del sistema.", if (ok == true) 2600 else 4200)
            Ver.bump()
        }
    }

    // ---------------------------------------------------------------- la clave de la IA
    fun setKey(v: String): Boolean {
        if (v.isEmpty()) return false
        if (!v.startsWith("sk-ant-")) { Nativo.toast("Esa clave no parece de la API de Claude (empieza por sk-ant-).", 4000); return false }
        Prefs.set("apiKey", v); Ver.bump(); Inicio.mark(); Nativo.toast("Clave guardada: la IA de Nova está lista")
        return true
    }

    // ---------------------------------------------------------------- el ecualizador
    fun setEq(id0: String) {
        val id = if (Mezcla.eqPreset(id0) != null) id0 else "plano"
        if (id == "custom" && Prefs.str("eq", "plano") != "custom") Prefs.set("eqCustom", Mezcla.eqGains().toList())
        Prefs.set("eq", id)
        if (!Prefs.bool("eqOn", true)) Prefs.set("eqOn", true)
        Player.applyEq(); Ver.bump()
    }
    fun delEq(id: String) {
        Prefs.set("eqMine", Mezcla.eqMine().filter { Json.s(it["id"]) != id })
        if (Prefs.str("eq", "plano") == "mine-$id") { Prefs.set("eqCustom", Mezcla.eqGains().toList()); Prefs.set("eq", "custom") }
        Player.applyEq(); Ver.bump(); Nativo.toast("Ajuste borrado")
    }
    fun saveEq(name0: String): Boolean {
        val name = name0.trim().take(24); if (name.isEmpty()) return false
        val list = Mezcla.eqMine().filter { Biblio.norm(Json.s(it["name"])) != Biblio.norm(name) }.toMutableList()
        if (list.size >= 8) { Nativo.toast("Puedes guardar hasta 8 ajustes tuyos: borra alguno antes."); return false }
        val id = Listas.uid("eq")
        list.add(linkedMapOf("id" to id, "name" to name, "g" to Mezcla.eqMigrate(Prefs.get("eqCustom")).toList()))
        Prefs.set("eqMine", list); Prefs.set("eq", "mine-$id")
        Player.applyEq(); Ver.bump(); Nativo.toast("Guardado: «$name»"); Nativo.haptic(longArrayOf(0, 8))
        return true
    }

    // ---------------------------------------------------------------- el tema y el aspecto
    fun setTheme(id: String) {
        Prefs.set("theme", id); Estilos.touched(); Nativo.look(); Nativo.bgSync(); Ver.bump(); Inicio.mark()
        if (id == "cover" && Player.current() == null) Nativo.toast("Pon una canción y la app tomará el color de su portada")
    }
    private val START_NAMES = mapOf("inicio" to "Ahora", "biblioteca" to "Música", "buscar" to "Buscar", "tu" to "Tú")
    fun setLook(key: String, v: String) {
        Prefs.set(key, v); if (key in listOf("lkBg", "lkRound", "lkTitles")) Estilos.touched()
        Nativo.look(); Nativo.bgSync(); Nativo.haptic(longArrayOf(0, 6)); Ver.bump(); Inicio.mark()
        if (key == "startView") Nativo.toast("Órbita se abrirá en «${START_NAMES[v] ?: v}»")
    }

    // ---------------------------------------------------------------- la DJ
    fun setCity(name: String) {
        if (!Online.on()) { Nativo.toast("Sin internet no puedo buscar la ciudad."); return }
        net.execute {
            try {
                val j = Json.obj(Online.getJson("https://geocoding-api.open-meteo.com/v1/search?name=${Online.enc(name)}&count=1&language=es&format=json"))
                val r = Json.list(j?.get("results"))?.firstOrNull()?.let { Json.obj(it) }
                if (r == null) { Nativo.toast("No encuentro esa ciudad"); return@execute }
                Prefs.set("city", linkedMapOf("name" to Json.s(r["name"]), "lat" to Json.d(r["latitude"]), "lon" to Json.d(r["longitude"]), "country" to Json.s(r["country"])))
                Prefs.set("wx", null)
                main.post {
                    Ver.bump()
                    Online.loadWeather(true) { w -> Ordenes.say("Apuntado: ${Json.s(r["name"])}.${if (w != null) Online.weatherLine() else ""}") }
                }
            } catch (t: Throwable) { Nativo.toast("No he podido buscar la ciudad. ¿Tienes internet?") }
        }
    }
    /** Cómo se llama desde ahora (devuelve el nombre que se queda: si no hay ninguno, Nova). */
    fun setDjName(v0: String): String {
        val v = v0.replace(Regex("[<>]"), "").trim().take(20).ifEmpty { "Nova" }
        Prefs.set("djName", v); Ver.bump(); Inicio.mark(); Paginas.mark(); return v
    }
    fun setPersona(id: String) { Prefs.set("djPersona", id); Ver.bump(); Inicio.mark() }

    // ---------------------------------------------------------------- el diagnóstico («diagCopy»)
    fun copyDiag() {
        val t = Player.current()
        val sb = StringBuilder()
        sb.append("Órbita ${version().ifEmpty { "?" }}${if (Json.b(cfg()["beta"])) " beta" else ""} · motor Android · Órbita nativa (Kotlin y Compose) · Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.MODEL})\n")
        sb.append("Ahora: ${if (t != null) t.title + " — " + t.artist else "nada"} · ${if (Player.playing) "sonando" else "en pausa"} · mezcla ${Mezcla.Aud.mix} ${Mezcla.Aud.mixLen.toInt()}s${if (Mezcla.Aud.long) " largas" else ""} · igualar ${Mezcla.Aud.level} · directo ${Mezcla.Aud.direct}\n")
        sb.append("Canciones: ${Lib.tracks.count { !it.demo }} · listas: ${Lib.playlists.size} · escuchas guardadas: ${Memoria.cuantas}\n")
        sb.append("Descubre: ${if (Prefs.bool("recOn", true)) "encendido" else "apagado"} · ${Recos.count()} recomendaciones\n")
        sb.append("Cerebros: ${try { CerebroGrande.diag() } catch (e: Throwable) { "?" }}\n")
        sb.append("Pantalla: ${UiState.screen}${if (Ventanas.stack.isNotEmpty()) " · ventanas: " + Ventanas.stack.joinToString(" + ") else ""}")
        // 8.1 · (para lo que no se mueve: las animaciones de Órbita, las del móvil y si van dos columnas)
        val escala = try { android.provider.Settings.Global.getFloat(Nativo.act?.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) } catch (e: Throwable) { -1f }
        sb.append(" · animaciones ${Uso.anim()} (móvil ×$escala${if (Escala.siempre) ", Órbita anima igualmente" else ""}) · ${if (Dos.on) "dos columnas" else "una columna"} · Inicio ${Diseno.home}\n\n")
        synchronized(Nativo) { for (l in Nativo.log.takeLast(80)) sb.append(l).append('\n') }
        try {
            val cm = Nativo.act?.getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Diagnóstico de Órbita", sb.toString()))
            Nativo.toast("Diagnóstico copiado: pégamelo en el chat", 4200)
        } catch (t: Throwable) { Nativo.toast("No he podido copiar el diagnóstico.") }
    }
}

/**
 * Las copias de seguridad («Hacer copia» y «Restaurar una copia»): tus favoritas, listas, letras, estadísticas,
 * grabaciones de voz y ajustes, y (8.4 beta 8) tus remixes con su sonido y sus proyectos, y los proyectos del Estudio.
 * Desde la 8.4 beta 8 es un .zip (copia.json, con el formato de siempre, y los archivos al lado); las de antes (.json) se
 * siguen restaurando igual.
 */
object Copia {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    @Volatile var busy = false; private set
    private val SKIP = setOf("memTz", "apiKey", "ytKey", "nv", "nb", "session", "daily", "lastUpdateCheck", "skipUpdate", "devWelcomeDone", "devHidden")
    /** Lo que puede ir dentro del .zip (y nada más: lo demás se ignora al restaurar). */
    private val ENTRADA = Regex("^(copia\\.json|escuchas\\.jsonl|(remixes|proyectos|voz)/[A-Za-z0-9_.-]{1,80})$")
    /** (pruebas y diagnóstico) cómo fue la última copia o restauración */
    @Volatile var info: org.json.JSONObject = org.json.JSONObject()

    private fun esRemix(t: Track): Boolean = !t.demo && !t.net && t.srcKey.startsWith("remix|")
    private fun audioDe(t: Track): java.io.File? = try { Store.blobFile(Json.obj(Json.parseOr(Store.rec("audio", t.id), null))) } catch (e: Throwable) { null }
    private fun nombre(id: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60)
    /** Tus remixes (los que guarda Órbita: los del móvil no hacen falta) y lo que ocupan, para la pantalla. */
    fun remixesInfo(): Pair<Int, Long> { val l = synchronized(Lib) { Lib.tracks.filter { esRemix(it) } }; return l.size to l.sumOf { it.size } }

    /** El contenido de la copia y, si va en .zip, los archivos que van al lado (su nombre dentro y el archivo). */
    private fun build(): Pair<Map<String, Any?>, List<Pair<String, java.io.File>>> {
        val files = ArrayList<Pair<String, java.io.File>>()
        val settings = LinkedHashMap<String, Any?>()
        for ((k, v) in Store.kvAll()) { if (k.startsWith("_") || k in SKIP) continue; settings[k] = Json.parseOr(v, null) }
        val all = synchronized(Lib) { Lib.tracks.toList() }
        val tracks = all.filter { !it.demo && !it.net }.map { t -> LinkedHashMap(t.toRecord()).also { it.remove("cover"); it.remove("thumb") } }
        val lyrics = Store.recs("lyrics").mapNotNull { (_, v) -> Json.obj(Json.parseOr(v, null)) }.filter { !Json.b(it["none"]) }
        val clips = ArrayList<Map<String, Any?>>()
        for ((_, v) in Store.recs("voice")) {
            val c = Json.obj(Json.parseOr(v, null)) ?: continue
            val f = Store.blobFile(c["blob"]) ?: continue
            if (!f.isFile) continue
            val out = LinkedHashMap(c); out.remove("blob")
            val n = "voz/" + nombre(Json.s(c["id"]).ifEmpty { f.name }) + "-" + clips.size
            out["file"] = n; files.add(n to f)
            out["type"] = Json.s(Json.obj(c["blob"])?.get("type")).ifEmpty { "audio/webm" }
            clips.add(out)
        }
        // (8.4 beta 8 · los remixes: su sonido, su portada y su proyecto, para rehacerlos o retocarlos en el otro móvil)
        val remixes = ArrayList<Map<String, Any?>>()
        for (t in all) {
            if (!esRemix(t)) continue
            val fa = audioDe(t) ?: continue
            val n = nombre(t.id)
            val r = linkedMapOf<String, Any?>("id" to t.id, "audio" to "remixes/$n.m4a")
            files.add("remixes/$n.m4a" to fa)
            Lib.bigCoverFile(t)?.let { files.add("remixes/$n.jpg" to it); r["cover"] = "remixes/$n.jpg" }
            Remix.proyArchivo(t.id).takeIf { it.isFile }?.let { files.add("proyectos/$n.json" to it); r["proyecto"] = "proyectos/$n.json" }
            remixes.add(r)
        }
        return linkedMapOf("app" to "orbita", "kind" to "backup", "v" to 4, "created" to System.currentTimeMillis(), "version" to Ajustes.version(), "settings" to settings,
            "tracks" to tracks, "playlists" to Lib.playlists, "wishlist" to Store.recs("wishlist").mapNotNull { (_, v) -> Json.obj(Json.parseOr(v, null)) },
            "lyrics" to lyrics, "clips" to clips, "remixes" to remixes, "demoStats" to (Prefs.get("demoStats") ?: emptyMap<String, Any?>()), "libreta" to Libreta.copia()) to files
    }

    /** (pruebas) la copia de las pruebas: en la app, no en Descargas */
    private fun archivoPrueba(): java.io.File = java.io.File(Nativo.act?.cacheDir ?: Store.root.parentFile, "copia-prueba.zip")

    /** «Hacer copia»: el archivo, en Descargas › Orbita. */
    fun export(prueba: Boolean = false) {
        if (busy) return
        busy = true; Ver.bump()
        io.execute {
            val t0 = System.currentTimeMillis()
            try {
                val (m, files) = build()
                val text = Json.str(m)
                val name = "orbita-copia-${Memoria.dayKey()}.zip"
                val a = Nativo.act ?: throw IllegalStateException("sin app"); var evs = 0
                fun escribe(os: java.io.OutputStream) {
                    java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(os, 1 shl 16)).use { z ->
                        z.setLevel(6)
                        z.putNextEntry(java.util.zip.ZipEntry("copia.json")); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry()
                        // (9.0 beta 3 · todas las escuchas, una en cada línea: aunque sean cien mil, no se juntan en memoria)
                        z.putNextEntry(java.util.zip.ZipEntry("escuchas.jsonl")); Store.evCada { z.write((it.replace('\n', ' ') + "\n").toByteArray(Charsets.UTF_8)); evs++ }; z.closeEntry()
                        // (el sonido y las portadas ya van comprimidos: se guardan tal cual, que es más rápido)
                        z.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
                        for ((n, f) in files) {
                            z.setLevel(if (n.endsWith(".json")) 6 else java.util.zip.Deflater.NO_COMPRESSION)
                            z.putNextEntry(java.util.zip.ZipEntry(n)); f.inputStream().use { it.copyTo(z, 1 shl 16) }; z.closeEntry()
                        }
                    }
                }
                val where: String; var bytes = -1L
                if (prueba) {
                    val f = archivoPrueba(); f.parentFile?.mkdirs(); java.io.FileOutputStream(f).use { escribe(it) }; where = f.absolutePath; bytes = f.length()
                } else if (android.os.Build.VERSION.SDK_INT >= 29) {
                    val v = android.content.ContentValues()
                    v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                    v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Orbita")
                    val uri = a.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw IllegalStateException("insert")
                    try { a.contentResolver.openOutputStream(uri)?.use { escribe(it) } ?: throw IllegalStateException("open") }
                    catch (e: Throwable) { try { a.contentResolver.delete(uri, null, null) } catch (ignored: Throwable) { }; throw e }
                    where = "Descargas › Orbita › $name"
                } else {
                    val dir = a.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: a.filesDir
                    dir.mkdirs(); val f = java.io.File(dir, name); java.io.FileOutputStream(f).use { escribe(it) }; where = f.absolutePath; bytes = f.length()
                }
                val nrx = Json.list(m["remixes"])?.size ?: 0
                info = org.json.JSONObject().put("hecha", true).put("donde", where).put("bytes", bytes).put("ms", System.currentTimeMillis() - t0)
                    .put("remixes", nrx).put("escuchas", evs).put("archivos", files.size).put("canciones", Json.list(m["tracks"])?.size ?: 0)
                    .put("proyectosEstudio", Json.list(Json.obj(m["settings"])?.get("cabProjects"))?.size ?: 0)
                if (!prueba) Prefs.set("lastBackup", System.currentTimeMillis())
                Nativo.toast("Copia guardada en $where" + if (nrx > 0) " (con ${if (nrx == 1) "tu remix" else "tus $nrx remixes"})" else "", 5200)
            } catch (t: Throwable) {
                info = org.json.JSONObject().put("hecha", false).put("err", t.toString())
                Nativo.note("copia: ${t.javaClass.simpleName}: ${t.message}")
                Nativo.toast("No he podido guardar la copia en Descargas.", 4200)
            }
            main.post { busy = false; Ver.bump() }
        }
    }

    /** «Restaurar una copia»: se elige el archivo y se junta con lo que hay (las canciones, por título y artista). */
    fun pickAndRestore() {
        val a = Nativo.act as? androidx.activity.ComponentActivity ?: return
        Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.GetContent(), "*/*") { uri ->
            val u = uri as? android.net.Uri ?: return@launch
            restoreFrom(false) { a.contentResolver.openInputStream(u) }
        }
    }

    /** Lee la copia (.json de antes o .zip de ahora) y la restaura. */
    private fun restoreFrom(prueba: Boolean, open: () -> java.io.InputStream?) {
        if (busy) return
        busy = true; main.post { Ver.bump() }
        io.execute {
            val dir = java.io.File(Nativo.act?.cacheDir ?: Store.root.parentFile, "copia-restaura")
            try {
                dir.deleteRecursively(); dir.mkdirs()
                var j: Map<String, Any?>? = null; var zip = false
                val ins = java.io.BufferedInputStream(open() ?: throw IllegalStateException("sin archivo"), 1 shl 16)
                ins.use {
                    ins.mark(8); val b0 = ins.read(); val b1 = ins.read(); ins.reset()
                    if (b0 == 'P'.code && b1 == 'K'.code) {
                        zip = true
                        java.util.zip.ZipInputStream(ins).use { z ->
                            while (true) {
                                val e = z.nextEntry ?: break
                                if (e.isDirectory || !ENTRADA.matches(e.name)) continue
                                val f = java.io.File(dir, e.name); f.parentFile?.mkdirs()
                                java.io.FileOutputStream(f).use { z.copyTo(it, 1 shl 16) }
                            }
                        }
                        val cj = java.io.File(dir, "copia.json")
                        if (cj.isFile) j = Json.obj(Json.parseOr(cj.readText(), null))
                    } else j = Json.obj(Json.parseOr(ins.bufferedReader().readText(), null))
                }
                val jj = j
                if (jj == null || Json.s(jj["app"]) != "orbita" || Json.s(jj["kind"]) != "backup") {
                    info = org.json.JSONObject().put("restaurada", false).put("err", "no es una copia")
                    Nativo.toast("Ese archivo no es una copia de seguridad de Órbita.", 4000)
                } else restore(jj, if (zip) dir else null, prueba)
            } catch (t: Throwable) {
                info = org.json.JSONObject().put("restaurada", false).put("err", t.toString())
                Nativo.note("copia: restaurar: ${t.javaClass.simpleName}: ${t.message}")
                Nativo.toast("No he podido restaurar la copia.", 4000)
            } finally {
                try { dir.deleteRecursively() } catch (ignored: Throwable) { }
                main.post { busy = false; Ver.bump() }
            }
        }
    }

    /** Un archivo de dentro del .zip (ya sacado), o null. */
    private fun entra(dir: java.io.File?, n: String): java.io.File? {
        if (dir == null || n.isEmpty() || !ENTRADA.matches(n)) return null
        val f = java.io.File(dir, n); return if (f.isFile) f else null
    }

    private fun restore(j: Map<String, Any?>, dir: java.io.File?, prueba: Boolean) {
        val bySrc = Lib.tracks.filter { it.srcKey.isNotEmpty() }.associateBy { it.srcKey }
        val idMap = HashMap<String, String>(); var matched = 0
        val recs = (Json.list(j["tracks"]) ?: emptyList()).mapNotNull { Json.obj(it) }
        // (9.0 beta 3 · en otro móvil, el número de una canción puede ser el de otra: se mira cómo se llama y lo que dura)
        val casa = Reconoce.casa(recs.map { Reconoce.Ficha(Json.s(it["id"]), Json.s(it["title"]), Json.s(it["artist"]), Json.d(it["duration"]), Json.s(it["srcKey"]), Json.b(it["edited"])) },
            synchronized(Lib) { Lib.tracks.filter { !it.demo && !it.net }.map { Reconoce.Ficha(it.id, it.title, it.artist, it.duration, it.srcKey, it.edited) } }) { Biblio.norm(it) }
        for (r in recs) {
            val rid = Json.s(r["id"]); val t = casa[rid]?.let { Lib.byId(it) } ?: continue
            idMap[rid] = t.id; matched++
            t.liked = t.liked || Json.b(r["liked"]); t.plays = maxOf(t.plays, Json.l(r["plays"]).toInt()); t.lastPlayed = maxOf(t.lastPlayed, Json.d(r["lastPlayed"]))
            t.skips = maxOf(t.skips, Json.l(r["skips"]).toInt()); t.listenSec = maxOf(t.listenSec, Json.d(r["listenSec"]))
            val rh = Json.list(r["hours"])?.map { Json.d(it) }
            if (rh != null && rh.size == 24) { val h = if (t.hours?.size == 24) t.hours!! else MutableList(24) { 0.0 }; for (i in 0 until 24) h[i] = maxOf(h[i], rh[i]); t.hours = h }
            if (Json.b(r["edited"]) && !t.edited) { t.title = Json.s(r["title"]); t.artist = Json.s(r["artist"]); t.album = Json.s(r["album"]); t.edited = true }
            Biblio.save(t)
        }
        // (8.4 beta 8 · los remixes que no tienes: vuelven con su sonido, su portada y el mismo id, para que sus listas y su proyecto sigan valiendo)
        var rxs = 0
        val proys = ArrayList<Pair<String, java.io.File>>()
        for (r in (Json.list(j["remixes"]) ?: emptyList()).mapNotNull { Json.obj(it) }) {
            val rid = Json.s(r["id"]); if (rid.isEmpty()) continue
            val ya = Lib.byId(rid) ?: bySrc["remix|$rid"]
            if (ya != null) { idMap[rid] = ya.id; continue }
            val fa = entra(dir, Json.s(r["audio"])) ?: continue
            val t = recs.firstOrNull { Json.s(it["id"]) == rid }?.let { Track.from(it) } ?: continue
            try {
                t.cover = null; t.thumb = null; t.coverHue = null; t.coverSat = null
                val rel = Store.blobPath("audio", rid, ""); val dst = Store.file(rel); dst.parentFile?.mkdirs()
                val tmp = java.io.File(dst.path + ".tmp"); fa.copyTo(tmp, overwrite = true); if (!tmp.renameTo(dst)) { dst.delete(); tmp.renameTo(dst) }
                t.size = dst.length()
                entra(dir, Json.s(r["cover"]))?.let { c -> try { Biblio.setCover(t, c.readBytes()) } catch (ignored: Throwable) { } }
                Store.putRec("audio", rid, Json.str(mapOf("\$blob" to rel, "type" to "audio/mp4", "size" to t.size, "name" to "${t.title}.m4a", "lastModified" to System.currentTimeMillis())))
                Lib.save(t)
                synchronized(Lib) { Lib.add(t) }
                idMap[rid] = rid; rxs++
                entra(dir, Json.s(r["proyecto"]))?.let { proys.add(rid to it) }
            } catch (e: Throwable) { Nativo.note("copia: un remix no vuelve: ${e.message}") }
        }
        val suyas = recs.mapTo(HashSet()) { Json.s(it["id"]) }; fun mapId(id: String): String? = idMap[id] ?: if (id !in suyas && !id.startsWith("dev:") && Lib.byId(id) != null) id else null
        // sus proyectos (con qué canciones se hicieron, ya con las de este móvil)
        var prs = 0
        for ((rid, pf) in proys) {
            try {
                val dst = Remix.proyArchivo(rid); if (dst.exists()) continue
                val o = org.json.JSONObject(pf.readText())
                val a = o.optJSONArray("ids") ?: continue
                val ids = org.json.JSONArray(); for (i in 0 until a.length()) ids.put(mapId(a.optString(i)) ?: a.optString(i))
                o.put("ids", ids).put("id", rid)
                dst.parentFile?.mkdirs(); dst.writeText(o.toString()); prs++
            } catch (e: Throwable) { Nativo.note("copia: un proyecto no vuelve: ${e.message}") }
        }
        var pls = 0
        for (p in (Json.list(j["playlists"]) ?: emptyList()).mapNotNull { Json.obj(it) }) {
            val pid = Json.s(p["id"]); if (pid.isEmpty() || Lib.playlists.any { Json.s(it["id"]) == pid }) continue
            val ids = (Json.list(p["trackIds"]) ?: emptyList()).mapNotNull { mapId(Json.s(it)) }; if (ids.isEmpty()) continue
            val intros = LinkedHashMap<String, Any?>(); for ((k, v) in Json.obj(p["intros"]) ?: emptyMap()) { mapId(k)?.let { intros[it] = v } }
            val np = LinkedHashMap(p); np["trackIds"] = ids; np["intros"] = intros
            main.post { Listas.put(np) }; pls++
        }
        for (w in (Json.list(j["wishlist"]) ?: emptyList()).mapNotNull { Json.obj(it) }) { val wid = Json.s(w["id"]); if (wid.isNotEmpty() && Store.rec("wishlist", wid) == null) Store.putRec("wishlist", wid, Json.str(w)) }
        // (las escuchas: las de una copia de antes van dentro de «copia.json»; desde la 9.0 beta 3, en su archivo, una por línea)
        //  Las de canciones que no están en este móvil también vuelven, sueltas: siguen contando, y si un día aparece la canción se juntan con ella)
        var evs = 0; val vacia = Store.evCount() == 0
        fun escucha(e: Map<String, Any?>) {
            val ts = Json.l(e["ts"]); val i0 = Json.s(e["id"]); if (ts == 0L || i0.isEmpty()) return
            val id = if (Json.b(e["net"])) i0 else mapId(i0) ?: Reconoce.suelta(i0)
            if (!vacia && Store.evDe(ts).any { v -> Json.s(Json.obj(Json.parseOr(v, null))?.get("id")).let { it == id || it == i0 || it == Reconoce.suelta(i0) } }) return
            val ne = LinkedHashMap(e); ne["id"] = id; Store.addEvent(Json.str(ne), null, ts); evs++
        }
        fun escuchas(l: Sequence<Map<String, Any?>>) { for (x in l.chunked(500)) Store.tx { for (e in x) escucha(e) } }
        escuchas((Json.list(j["events"]) ?: emptyList()).asSequence().mapNotNull { Json.obj(it) })
        entra(dir, "escuchas.jsonl")?.useLines { l -> escuchas(l.mapNotNull { Json.obj(Json.parseOr(it, null)) }) }
        for (l in (Json.list(j["lyrics"]) ?: emptyList()).mapNotNull { Json.obj(it) }) { val id = mapId(Json.s(l["id"])) ?: continue; val nl = LinkedHashMap(l); nl["id"] = id; Store.putRec("lyrics", id, Json.str(nl)) }
        var clips = 0
        for (c in (Json.list(j["clips"]) ?: emptyList()).mapNotNull { Json.obj(it) }) {
            val cid = Json.s(c["id"]); if (cid.isEmpty() || Store.rec("voice", cid) != null) continue
            try {
                val b64 = Json.s(c["b64"])
                val bytes = if (b64.isNotEmpty()) android.util.Base64.decode(b64, android.util.Base64.DEFAULT) else entra(dir, Json.s(c["file"]))?.readBytes() ?: continue
                val blob = Store.putBlob("voice", cid, "blob", bytes, Json.s(c["type"]).ifEmpty { "audio/webm" })
                val nc = LinkedHashMap(c); nc.remove("b64"); nc.remove("type"); nc.remove("file"); nc["blob"] = blob
                Store.putRec("voice", cid, Json.str(nc)); clips++
            } catch (ignored: Throwable) { }
        }
        Json.obj(j["demoStats"])?.let { ds -> val cur = Json.obj(Prefs.get("demoStats")) ?: emptyMap(); Prefs.set("demoStats", LinkedHashMap(ds).apply { putAll(cur) }) }
        // (8.4 beta 8 · los proyectos del Estudio: con las canciones de este móvil y junto a los que ya tengas)
        var cab = 0
        fun cabDe(p: Map<String, Any?>): Map<String, Any?>? {
            // (9.0 beta 4 · una canción puede salir varias veces: la misma pieza, con la canción de este móvil)
            fun pieza(q: String): String? = mapId(Piezas.de(q))?.let { Piezas.como(q, it) }
            val ids = (Json.list(p["ids"]) ?: return null).mapNotNull { pieza(Json.s(it)) }.distinct(); if (ids.isEmpty()) return null
            val n = LinkedHashMap(p); n["ids"] = ids
            for (k in listOf("seg", "niveles", "fx")) Json.obj(p[k])?.let { o -> n[k] = LinkedHashMap<String, Any?>().also { m -> for ((kk, v) in o) pieza(kk)?.let { m[it] = v } } }
            Json.obj(p["pasos"])?.let { o -> n["pasos"] = LinkedHashMap<String, Any?>().also { m -> for ((kk, v) in o) { val ab = kk.split(">"); if (ab.size != 2) continue; val x = pieza(ab[0]); val y = pieza(ab[1]); if (x != null && y != null) m["$x>$y"] = v } } }
            Json.list(p["noVoz"])?.let { l -> n["noVoz"] = l.mapNotNull { pieza(Json.s(it)) } }
            return n
        }
        for ((k, v) in Json.obj(j["settings"]) ?: emptyMap()) {
            if (k in SKIP || k == "demoStats" || k.startsWith("_")) continue
            when {
                k == "cabProjects" -> {
                    val cur = (Json.list(Prefs.get("cabProjects")) ?: emptyList()).mapNotNull { Json.obj(it) }
                    val tiene = cur.map { Json.s(it["id"]) }.toHashSet()
                    val nuevos = (Json.list(v) ?: emptyList()).mapNotNull { Json.obj(it) }.filter { Json.s(it["id"]) !in tiene }.mapNotNull { cabDe(it) }
                    cab = nuevos.size
                    if (nuevos.isNotEmpty()) Prefs.set("cabProjects", (cur + nuevos).sortedByDescending { Json.d(it["at"]) }.take(20))
                }
                k.startsWith("karNota:") -> {
                    // (8.4 beta 9 · «karNota:<id>:<nivel>»: el récord de Fácil y Difícil)
                    val partes = k.removePrefix("karNota:").split(":")
                    val id = mapId(partes[0]) ?: continue
                    val kk = "karNota:$id" + (if (partes.size > 1) ":" + partes[1] else "")
                    val n = (v as? Number)?.toDouble() ?: continue
                    if (n > Prefs.num(kk, -1.0)) Prefs.set(kk, n)
                }
                // (8.4 beta 9 · tus últimas notas y lo que moviste la letra, en cada canción del karaoke)
                k.startsWith("karHist:") -> {
                    val id = mapId(k.removePrefix("karHist:")) ?: continue
                    val cur = Json.list(Prefs.get("karHist:$id")) ?: emptyList()
                    val l = (cur + (Json.list(v) ?: emptyList())).mapNotNull { Json.obj(it) }.distinctBy { Json.d(it["t"]) }.sortedByDescending { Json.d(it["t"]) }.take(10)
                    Prefs.set("karHist:$id", l)
                }
                k == "saber" || k == "diario" -> { }   // (los de una copia de antes de la 9.0 beta 3: abajo, a su sitio)
                k.startsWith("karLetra:") -> { val id = mapId(k.removePrefix("karLetra:")) ?: continue; if (v is Number) Prefs.set("karLetra:$id", v) }
                k.startsWith("karRango:") -> { val id = mapId(k.removePrefix("karRango:")) ?: continue; if (Prefs.get("karRango:$id") == null) Prefs.set("karRango:$id", v) }
                else -> Prefs.set(k, v)
            }
        }
        // (9.0 beta 3 · su libreta y lo que le cuentas; y con los aparatos ya sabidos, las cuentas de lo que escuchas)
        val aj = Json.obj(j["settings"]); fun deAntes(k: String) = (Json.list(aj?.get(k)) ?: emptyList()).mapNotNull { Json.obj(it) }
        var cosas = 0
        try { cosas = Libreta.junta(Json.obj(j["libreta"]) ?: emptyMap(), ::mapId) + Saber.junta(deAntes("saber"), deAntes("diario")) } catch (e: Throwable) { Nativo.note("copia: la libreta: ${e.message}") }
        if (evs > 0 || cosas > 0) { Memoria.rehaz(); Memoria.reconoce() }
        info = org.json.JSONObject().put("restaurada", true).put("libreta", cosas).put("canciones", matched).put("listas", pls).put("remixes", rxs).put("proyectos", prs)
            .put("proyectosEstudio", cab).put("grabaciones", clips).put("eventos", evs)
        val extra = (if (rxs > 0) ", $rxs ${if (rxs == 1) "remix" else "remixes"}" else "") + (if (cab > 0) ", $cab ${if (cab == 1) "proyecto" else "proyectos"} del Estudio" else "") +
            (if (clips > 0) ", $clips grabaciones" else "")
        if (prueba) { main.post { Nativo.libraryChanged() }; return }
        Nativo.toast("Copia restaurada: $matched ${if (matched == 1) "canción" else "canciones"}, $pls ${if (pls == 1) "lista" else "listas"}$extra. Reiniciando…", 4200)
        main.postDelayed({ Nativo.restart() }, 2200)
    }

    // ---------------------------------------------------------------- pruebas
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "copiaHacer" -> export(o.optBoolean("prueba"))
            "copiaRestaurar" -> { if (o.optBoolean("prueba")) { val f = archivoPrueba(); restoreFrom(true) { if (f.isFile) java.io.FileInputStream(f) else null } } else pickAndRestore() }
            // (pruebas: como en un móvil nuevo, sin un remix ni su proyecto)
            "copiaPruebaQuita" -> { val id = o.optString("id"); if (Lib.byId(id)?.let { esRemix(it) } == true) { Biblio.delete(id); try { Remix.proyArchivo(id).delete() } catch (ignored: Throwable) { } } }
            else -> return false
        }
        return true
    }
    fun natInfo(): org.json.JSONObject {
        val rx = org.json.JSONArray()
        for (t in synchronized(Lib) { Lib.tracks.filter { esRemix(it) } }) {
            rx.put(org.json.JSONObject().put("id", t.id).put("title", t.title).put("bytes", audioDe(t)?.length() ?: -1L).put("portada", Lib.bigCoverFile(t) != null)
                .put("proyecto", Remix.proyArchivo(t.id).isFile))
        }
        return org.json.JSONObject().put("busy", busy).put("info", info).put("remixes", rx)
            .put("estudio", org.json.JSONArray((Json.list(Prefs.get("cabProjects")) ?: emptyList<Any?>()).mapNotNull { Json.obj(it) }.map { Json.s(it["id"]) }))
    }
}
