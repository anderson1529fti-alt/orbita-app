package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 7.0 beta 4 · Lo que Nova sabe de ti, todo junto y a la vista: tu nombre, lo que le cuentas («recuerda que mañana tengo
 * un examen», «vivo en Lima», «trabajo de enfermera»), lo que le pides para siempre, tus rutinas, los estilos que le
 * enseñas, lo que aprende escuchándote, sus recuerdos y un diario de vuestras charlas (de qué hablasteis cada día, no lo
 * que dijiste palabra por palabra). Todo se puede cambiar o borrar, y todo se queda en el móvil. El cerebro grande (y Claude,
 * con clave) lo leen antes de contestar: [context].
 * 9.0 beta 3 · Sin límite, en la base del móvil ([Contado]); y con las fechas que le cuentas ([Citas]).
 */
object Saber {
    private val main = Handler(Looper.getMainLooper())

    var ver by mutableIntStateOf(0); private set
    private fun changed() { main.post { ver++ }; Ver.bump(); try { Paginas.mark("tu") } catch (ignored: Throwable) { } }
    private fun say(s: String) = Ordenes.say(s)

    // ---------------------------------------------------------------- lo que guarda
    fun name(): String = Prefs.str("userName", "")
    private val c = Contado(Biblio::norm) { a, k, v -> Libreta.escribe(a, k, v) }
    @Volatile private var abierto = false
    /** Lo lee la primera vez que hace falta. */
    private fun abre(): Contado {
        if (!abierto) synchronized(c) {
            if (abierto || !Store.ready) return c
            fun de(a: String) = Store.recs(a, null, Int.MAX_VALUE).mapNotNull { (_, v) -> Json.obj(Json.parseOr(v, null)) }
            c.carga(de("saber"), de("diario")); abierto = true; deAntes()
        }
        return c
    }
    /** Hasta la 9.0 beta 2 iba en los ajustes, y así viene en las copias de entonces: a su sitio, y cuando ya está guardado se quita de allí. */
    private fun deAntes() {
        fun l(k: String) = Json.list(Prefs.get(k))?.mapNotNull { Json.obj(it) } ?: emptyList()
        val f = l("saber"); val d = l("diario"); if (f.isNotEmpty() || d.isNotEmpty()) { c.junta(f, d); Nativo.bg.execute { Prefs.del("saber"); Prefs.del("diario") } }
    }
    fun prepara() { abre() }
    /** Lo de una copia de seguridad, junto a lo que ya sabe. */
    fun junta(datos: List<Map<String, Any?>>, dias: List<Map<String, Any?>>): Int { abre(); deAntes(); return c.junta(datos, dias).also { changed() } }
    fun facts(): List<Map<String, Any?>> = abre().datos
    fun diary(): List<Map<String, Any?>> = abre().dias
    fun diaryOn(): Boolean = Prefs.bool("diarioOn", true)

    fun pickName(v: String?) {
        val n = (v ?: "").replace(Regex("[^\\p{L}\\p{N}' -]"), " ").replace(Regex("\\s+"), " ").trim().take(30)
        Prefs.set("userName", n.ifEmpty { null }); changed()
    }
    fun addFact(text: String, kind: String = "dato", value: String = "", cita: Citas.Cita? = null): Map<String, Any?>? =
        abre().pon(text, kind, value, System.currentTimeMillis(), cita)?.also { changed() }
    fun editFact(id: String, text: String) { abre().cambia(id, text); changed() }
    fun delFact(id: String) { abre().quita(id); changed() }

    /** Un dato, dicho a ti («Vives en Lima») o, para el cerebro grande, del usuario («vive en Lima»). */
    fun second(f: Map<String, Any?>): String = Json.s(f["t"])
    fun third(f: Map<String, Any?>): String {
        val v = Json.s(f["v"])
        return when (Json.s(f["k"])) {
            "vive" -> "vive en $v"; "de" -> "es de $v"; "trabajo" -> "trabaja $v"; "estudia" -> "estudia $v"
            "cumple" -> "su cumpleaños es el $v"; "edad" -> "tiene $v años"; "favorita" -> Json.s(f["t"]).replace(Regex("^Tu "), "su ")
            else -> "te contó: «${Json.s(f["t"])}»" + (if (f["dia"] != null) " (${Contado.fecha(Json.l(f["dia"]), System.currentTimeMillis(), Memoria.tz)})" else "")
        }
    }

    // ---------------------------------------------------------------- lo que se le dice
    private val LEAD = "^(pues |oye |bueno |y |por cierto |sabes que |que sepas que |te cuento que |una cosa |mira )*"
    /** Las palabras de la frase tal como la escribiste (con sus mayúsculas y tildes), alineadas con las de [q]. */
    private fun rawTail(raw: String, q: String, n: Int): String {
        val rw = raw.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.takeLast(n)
        val qw = q.split(" ").filter { it.isNotEmpty() }.takeLast(n)
        return if (rw.size == n && Biblio.norm(rw.joinToString(" ")) == qw.joinToString(" ")) rw.joinToString(" ") else qw.joinToString(" ")
    }
    private fun words(s: String) = s.split(" ").count { it.isNotEmpty() }
    private fun capWords(s: String) = s.split(" ").joinToString(" ") { w -> if (w.isNotEmpty() && w[0].isLowerCase()) w.substring(0, 1).uppercase() + w.substring(1) else w }
    private val NOT_NAME = Regex("(^| )(nova|dj|musica|cancion|canciones|fan|de|del|un|una|el|la|los|las|muy|mas|feliz|triste|cansad[oa]|nuev[oa]|tu|yo|y|no|que|a|en|con|por|para|se|lo|le|me|te|si|asi)( |$)")

    /** Lo que es para él (tu nombre, lo que le cuentas, qué sabe de ti). Devuelve si era una de esas cosas. */
    fun command(q0: String, raw: String): Boolean {
        val q = q0.replace(Regex(LEAD), "").trim()
        if (q.isEmpty()) return false
        val me = name()
        // ¿cómo me llamo?
        if (Regex("^(como me llamo|sabes como me llamo|cual es mi nombre|te acuerdas de (mi nombre|como me llamo)|sabes mi nombre|quien soy( yo)?)$").containsMatchIn(q)) {
            say(if (me.isNotEmpty()) Cerebro.pickFresh(listOf("Te llamas $me. ¿Cómo iba a olvidarlo?", "¡$me! Lo tengo apuntado.")) else "Aún no me lo has dicho. Dime «me llamo…» y lo recordaré."); return true
        }
        if (Regex("^(olvida|borra|olvidate de) (mi nombre|como me llamo)$|^no me llames (asi|por mi nombre)$").containsMatchIn(q)) { pickName(null); say("Hecho: ya no uso tu nombre."); return true }
        // «me llamo Anderson», «llámame Ana»
        val nm = Regex("^(me llamo|mi nombre es|llamame|puedes llamarme|me puedes llamar|soy) ([a-z][a-z ']{1,40})$").find(q)
        if (nm != null) {
            val nq = nm.groupValues[2].trim(); val n = words(nq)
            val v = rawTail(raw, q0, n)
            val soy = nm.groupValues[1] == "soy"
            if (n in 1..3 && !NOT_NAME.containsMatchIn(nq) && Cerebro.genreOf(nq) == null && (!soy || (n <= 2 && v.firstOrNull()?.isUpperCase() == true))) {
                val nn = capWords(v); pickName(nn)
                say(Cerebro.pickFresh(listOf("¡Encantada, $nn! Me lo apunto.", "¡Hola, $nn! Ya no se me olvida.", "Apuntado: te llamas $nn."))); return true
            }
        }
        // qué sabe de ti: lo dice y abre «Lo que sé de ti»
        if (Regex("^(que (recuerdas|sabes|tienes apuntado) (de|sobre) mi|que te he (dicho|pedido|contado)|que recuerdas|lo que sabes de mi|ensename lo que sabes de mi|que has aprendido de mi)$").containsMatchIn(q)) { show(); return true }
        // «recuerda que…», «apúntate que…»
        val rm = Regex("^(recuerda(me)?|acuerdate( de)?|apunta(te)?|memoriza|no (te )?olvides( de)?|quiero que sepas|que sepas|ten en cuenta|guarda) (que |de que )(.+)$").find(q)
            ?: Regex("^(recuerda|acuerdate de|apuntate|memoriza|no olvides) (.+)$").find(q)
        if (rm != null) {
            val restQ = rm.groupValues.last().trim()
            if (Regex("^(esta|esa|este|ese)( cancion| tema)?$").containsMatchIn(restQ)) return false
            // (si es una de las de siempre —«me encanta el rap», «cada noche ponme algo tranquilo»—, es eso)
            if (Recuerdos.command(restQ, raw)) return true
            if (structured(restQ, raw, q0)) return true
            val v = rawTail(raw, q0, words(restQ))
            if (words(restQ) < 2) return false
            if (cita(restQ, v, false)) return true
            addFact(Cerebro.cap(v))
            say(Cerebro.pickFresh(listOf("Apuntado. Lo recordaré.", "Hecho, me lo guardo.", "Vale, no se me olvida.")) + " Lo tienes en «Lo que sé de ti»."); return true
        }
        if (structured(q, raw, q0)) return true
        if (!Charla.askOnly(raw) && cita(q, rawTail(raw, q0, words(q)), true)) return true
        // «olvida que vivo en Lima»
        val fg = Regex("^(olvida|borra|olvidate de) (que |lo de |lo del |lo que te dije de )?(.+)$").find(q)
        if (fg != null && facts().isNotEmpty() && !fg.groupValues[3].startsWith("todo")) {
            val f = abre().cual(fg.groupValues[3])
            if (f != null) { delFact(Json.s(f["id"])); say("Olvidado: ${Recuerdos.lc1(second(f))}."); return true }
        }
        return false
    }

    /** «vivo en…», «soy de…», «trabajo de…», «estudio…», «mi cumpleaños es…», «tengo 30 años», «mi canción favorita es…». */
    private fun structured(q: String, raw: String, q0: String): Boolean {
        fun tail(g: String) = rawTail(raw, q0, words(g)).trim()
        fun ok(g: String, max: Int) = g.isNotEmpty() && words(g) <= max && Cerebro.genreOf(g) == null
        Regex("^(ahora )?vivo en (.+)$").find(q)?.let { m -> val g = m.groupValues[2]; if (ok(g, 5)) { val v = capWords(tail(g)); addFact("Vives en $v", "vive", v); say("Apuntado: vives en $v."); return true } }
        Regex("^soy de (.+)$").find(q)?.let { m -> val g = m.groupValues[1]
            if (ok(g, 4) && !Regex("^(los|las|la|el|lo|un|una|mucho|poco|pocos|muchos|esos|esas|aqui|alli|ahi|que|tu|mi|fiesta|campo|ciudad)( |$)").containsMatchIn(g)) { val v = capWords(tail(g)); addFact("Eres de $v", "de", v); say("¡Apuntado! Eres de $v."); return true } }
        Regex("^(trabajo|curro) (de|como|en) (.+)$").find(q)?.let { m -> val g = m.groupValues[3]
            if (ok(g, 6)) { val v = m.groupValues[2] + " " + tail(g); addFact("Trabajas $v", "trabajo", v); say("Apuntado: trabajas $v."); return true } }
        Regex("^estudio (.+)$").find(q)?.let { m -> val g = m.groupValues[1]
            if (ok(g, 5) && !Regex("^(para|que|y|a|en|con|mucho|poco|ahora|hoy|mañana|manana|todos|todo|cada)( |$)").containsMatchIn(g)) { val v = tail(g); addFact("Estudias $v", "estudia", v); say("Apuntado: estudias $v. ¡Ánimo!"); return true } }
        Regex("^(mi cumpleanos es|cumplo (los )?anos) (el )?(.+)$").find(q)?.let { m -> val g = m.groupValues[4]
            if (words(g) <= 5) { val v = tail(g); addFact("Tu cumpleaños es el $v", "cumple", v); say("¡Apuntado! Tu cumpleaños es el $v."); return true } }
        Regex("^tengo (\\d{1,2}) anos$").find(q)?.let { m -> val v = m.groupValues[1]; addFact("Tienes $v años", "edad", v); say("Apuntado: tienes $v años."); return true }
        Regex("^mi (cancion|artista|grupo|cantante|banda|disco|estilo|genero) (favorit[oa]|preferid[oa]) es (.+)$").find(q)?.let { m ->
            val g = m.groupValues[3]; if (words(g) <= 8) { val what = m.groupValues[1].replace("cancion", "canción").replace("genero", "género"); val v = tail(g)
                val t = "Tu $what ${m.groupValues[2]} es ${if (what == "canción") "«$v»" else v}"; addFact(t, "favorita", v); say("¡Apuntado! ${t}."); return true } }
        return false
    }

    /**
     * 9.0 beta 3 · «Mañana tengo un examen», «recuerda que el sábado es la boda de mi prima»: ese día, al abrir Órbita, se acuerda (y al
     * siguiente pregunta qué tal). [directa]: sin «recuerda», así que solo si se ve que es una cita y no le pides música.
     */
    private fun cita(q: String, crudo: String, directa: Boolean): Boolean {
        val ya = System.currentTimeMillis(); val x = Citas.lee(q, ya, Memoria.tz, crudo) ?: return false
        if (directa && (x.tipo.isEmpty() || Charla.pide(q))) return false
        // (tu cumpleaños es de cada año, y va con lo que eres)
        if (Regex("^(es mi cumple|cumplo( los)?( \\d+)?( años| anos)?$)").containsMatchIn(x.que)) {
            val v = Contado.diaMes(x.dia, Memoria.tz); addFact("Tu cumpleaños es el $v", "cumple", v); say("¡Apuntado! Tu cumpleaños es el $v."); return true
        }
        addFact(Cerebro.cap(x.que), cita = x); val (dice, ofrece) = Citas.anota(x, ya, Memoria.tz)
        if (Ordenes.aparte != null) say(dice.substringBefore(" ¿")) else { say(dice); if (ofrece.isNotEmpty()) Charla.ofrece(ofrece) }   // (en la hoja no hay dónde decirle que sí)
        return true
    }

    /** Lo que le cuentas desde «Lo que sé de ti»: lo entiende como en la conversación (tu nombre, una fecha, «me encanta el rap»…) y, si no es nada de eso, lo apunta tal cual. Devuelve lo que contesta. */
    fun cuenta(texto: String): String {
        val t = texto.trim(); val q = Biblio.norm(t); if (q.isEmpty()) return ""; var dice = ""; Ordenes.aparte = { dice = it }
        try { if (!command(q, t) && !Recuerdos.command(q, t)) { addFact(Cerebro.cap(t)); dice = "Apuntado. No se me olvida." } } finally { Ordenes.aparte = null }
        return dice
    }

    /** «¿Qué sabes de mí?»: lo dice y abre la ventana. */
    fun show() { say(Recuerdos.recallText()); main.postDelayed({ open() }, 700) }
    fun open() { Ventanas.open("saber") }

    // ---------------------------------------------------------------- el diario de las charlas (de qué, no lo que dijiste)
    private val TOPICS: List<Pair<Regex, String>> = listOf(
        Regex("cansad|agotad|reventad|hecho polvo|muert[oa] de sueno|sin energia") to "cansancio",
        Regex("triste|bajon|mal dia|fatal|deprimid|llorar|desamor|me ha dejado") to "un mal momento",
        Regex("content[oa]|feliz|alegr|buena noticia|aprobad|gran dia") to "una alegría",
        Regex("aburr") to "aburrimiento",
        Regex("estres|agobi|nervios|ansiedad") to "estrés",
        Regex("estudi|examen|deberes|concentr|clase|universidad|uni ") to "estudios",
        Regex("trabaj|oficina|curro|jefe|reunion") to "trabajo",
        Regex("entren|gimnasio|gym|correr|deporte|pesas|bici") to "deporte",
        Regex("fiesta|bailar|discoteca|perreo|de marcha|cumpleanos") to "fiesta",
        Regex("coche|conducir|carretera|viaje") to "viajes",
        Regex("dormir|a la cama|buenas noches|insomnio") to "dormir",
        Regex("cocin|comida|cena|limpi|ducha") to "casa",
        Regex("amor|novi[oa]|pareja|romantic|enamorad") to "amor",
        Regex("remix|remezcla|mashup|cabina") to "remix",
        Regex("que tiempo|llover|lluvia|frio|calor") to "el tiempo",
        Regex("letra|karaoke|cantar") to "cantar",
        Regex("recomiend|descubr|algo nuevo|canciones nuevas") to "música nueva",
        Regex("me llamo|recuerda|apunta|vivo en|soy de|trabajo de|estudio ") to "cosas de ti"
    )
    private fun dayKey(ts: Long = System.currentTimeMillis()): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(ts))
    private fun topicsOf(raw: String, q: String): List<String> {
        val out = ArrayList<String>(); val qq = " $q "
        for ((re, t) in TOPICS) if (re.containsMatchIn(qq)) out.add(t)
        Cerebro.genreOf(q)?.let { out.add(it) }
        try { Charla.artistIn(raw, q)?.let { out.add(it) } } catch (ignored: Throwable) { }
        return out
    }
    /** Lo que le acabas de decir, al diario de hoy (cuántas veces y de qué). */
    fun note(raw: String) {
        if (!diaryOn()) return
        val q = Biblio.norm(raw); if (q.isEmpty()) return
        abre().habla(dayKey(), topicsOf(raw, q)); main.post { ver++ }
    }
    fun dayLabel(d: String): String = Retrato.dia(d, System.currentTimeMillis(), Memoria.tz)
    fun dayText(e: Map<String, Any?>): String {
        val n = Json.d(e["n"]).toInt(); val ts = (Json.list(e["t"]) ?: emptyList()).map { Json.s(it) }
        return (if (n == 1) "Hablamos una vez" else "Hablamos $n veces") + (if (ts.isNotEmpty()) ": " + Cerebro.listES(ts.take(6)) + "." else ".")
    }
    fun delDay(d: String) { abre().quitaDia(d); changed() }
    fun clearDiary() { abre().quitaDias(); changed() }
    fun pickDiaryOn(v: Boolean) { Prefs.set("diarioOn", v); if (!v) abre().quitaDias(); changed() }

    // ---------------------------------------------------------------- para el cerebro grande (y Claude): lo que sabe de ti, en corto
    /** … y de lo que le has contado, lo que viene a cuento de [dice] (lo que le acabas de decir). */
    fun context(dice: String = "", max: Int = 650): String {
        val out = ArrayList<String>()
        val me = name(); if (me.isNotEmpty()) out.add("Se llama $me.")
        val fs = abre().elige(Biblio.norm(dice), 6, System.currentTimeMillis(), Memoria.tz); if (fs.isNotEmpty()) out.add(Cerebro.cap(fs.joinToString("; ") { third(it) }) + ".")
        val ps = try { Cerebro.prefList().take(4).map { Recuerdos.lc1(Recuerdos.describePref(it)) } } catch (t: Throwable) { emptyList() }
        if (ps.isNotEmpty()) out.add("Te ha pedido: " + ps.joinToString("; ") + ".")
        val st = try { Memoria.stats(30) } catch (t: Throwable) { null }
        val arts = st?.artists?.take(3)?.map { it.name } ?: emptyList()
        if (arts.isNotEmpty()) out.add("Lo que más escucha este mes: " + Cerebro.listES(arts) + ".")
        val days = diary().takeLast(3).filter { (Json.list(it["t"]) ?: emptyList()).isNotEmpty() }
        if (days.isNotEmpty()) out.add("Habéis hablado de: " + days.joinToString("; ") { e -> dayLabel(Json.s(e["d"])).lowercase() + ", " + (Json.list(e["t"]) ?: emptyList()).take(4).joinToString(", ") { Json.s(it) } } + ".")
        var s = out.joinToString(" ")
        if (s.length > max) s = s.take(max).substringBeforeLast(' ') + "…"
        return s
    }

    // ---------------------------------------------------------------- borrar
    /** «Olvida todo lo que te he dicho»: tu nombre, lo que le contaste y el diario. */
    fun clearTold() { Prefs.set("userName", null); abre().olvida(); c.quitaDias(); changed() }
    /** «Borrar todo lo que sé de ti»: también lo que le pediste, tus rutinas, los estilos, las que no quieres oír, el historial y su libreta. */
    fun clearAll() {
        clearTold()
        Cerebro.savePrefs(emptyList()); Recuerdos.saveRoutines(emptyList())
        Prefs.set("artistGenres", null); Cerebro.genresChanged()
        for (id in Cerebro.ban.toList()) Cerebro.unban(id)
        Prefs.set("chat", null)
        Memoria.forget(); Libreta.olvidaTodo(); Prefs.set("daily", null)
        try { Inicio.mark() } catch (ignored: Throwable) { }
        changed()
        Nativo.toast("He olvidado todo lo que sabía de ti. Tus canciones, favoritas y listas siguen igual.", 4200)
    }
    fun taught(): List<Pair<String, String>> {
        val m = Cerebro.taughtGenres(); val pool = Biblio.visible()
        return m.entries.map { (k, v) ->
            val nm = pool.firstOrNull { Biblio.artistKey(it.artist) == k }?.artist ?: Cerebro.cap(k)
            k to "$nm es ${Cerebro.listES((Json.list(v) ?: emptyList()).map { Json.s(it) })}"
        }
    }
    fun forgetTaught(k: String) { val m = LinkedHashMap(Cerebro.taughtGenres()); m.remove(k); Prefs.set("artistGenres", m); Cerebro.genresChanged(); changed() }

    // ---------------------------------------------------------------- lo que se toca (y para las pruebas)
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "saberOpen" -> open()
            "saberAbre" -> LoQueSe.abre(o.optString("id"))
            "saberCuenta" -> LoQueSe.apunta(o.optString("t"))
            "saberName" -> pickName(o.optString("v"))
            "saberAdd" -> addFact(o.optString("t"))
            "saberEdit" -> editFact(o.optString("id"), o.optString("t"))
            "saberDel" -> delFact(o.optString("id"))
            "saberDiaryOn" -> pickDiaryOn(o.optBoolean("on", true))
            "saberDelDay" -> delDay(o.optString("d"))
            "saberClear" -> clearAll()
            else -> return false
        }
        return true
    }
    fun natInfo(): JSONObject {
        val fa = JSONArray(); for (f in facts().takeLast(60)) fa.put(JSONObject().put("id", Json.s(f["id"])).put("k", Json.s(f["k"])).put("t", Json.s(f["t"])).put("dia", Json.l(f["dia"])).put("cl", Json.s(f["cl"])))
        val da = JSONArray(); for (e in diary().takeLast(5)) da.put(JSONObject().put("d", Json.s(e["d"])).put("n", Json.d(e["n"]).toInt()).put("t", JSONArray((Json.list(e["t"]) ?: emptyList()).map { Json.s(it) })))
        return JSONObject().put("name", name()).put("facts", fa).put("diary", da).put("cuantos", facts().size).put("dias", diary().size).put("diaryOn", diaryOn()).put("ctx", context()).put("open", "saber" in Ventanas.stack)
    }
}
