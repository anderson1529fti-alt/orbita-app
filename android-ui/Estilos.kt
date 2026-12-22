package __PACKAGE__

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 6.2 · «Tu Órbita»: los temas enteros (color, segundo color, fondo, esquinas, letra de los títulos, brillo y, en
 * «Glass», recuadros de cristal), los que guarda quien usa la app con su nombre («Mis temas») y el modo (oscuro o negro
 * puro). Un tema es solo un puñado de ajustes de siempre puestos a la vez: elegirlo los cambia y tocar después cualquiera
 * de ellos lo deja «a tu manera». El de siempre («Órbita») es el que viene puesto.
 */
internal object Estilos {
    class Estilo(val id: String, val name: String, val desc: String, val prefs: Map<String, Any>)

    /** Lo que guarda un tema (los mismos ajustes de siempre; el tamaño del texto y el modo no van: son de quien lo usa). */
    val KEYS = listOf("theme", "tmHue", "tmSat", "tmD2", "tmTint", "cvTint", "customHue", "customSat", "lkBg", "lkRound", "lkTitles", "lkGlow", "lkGlass")

    private fun tema(h: Int, s: Double, d2: Int, tint: Double, bg: String, round: String, titles: String, glow: Double, glass: Boolean = false): Map<String, Any> =
        mapOf("theme" to "tema", "tmHue" to h, "tmSat" to s, "tmD2" to d2, "tmTint" to tint, "lkBg" to bg, "lkRound" to round, "lkTitles" to titles, "lkGlow" to glow, "lkGlass" to glass)

    val LIST = listOf(
        Estilo("orbita", "Órbita", "El de siempre: cambia de color con la hora",
            mapOf("theme" to "auto", "lkBg" to "aurora", "lkRound" to "redondo", "lkTitles" to "orbita", "lkGlow" to 1.0, "lkGlass" to false)),
        // 6.2 b4 · el de la portada: toma los dos colores de la canción que suena y cambia con cada una (también los fondos)
        Estilo("portada", "Portada", "Cambia de color con la portada de cada canción",
            mapOf("theme" to "cover", "cvTint" to 1.0, "lkBg" to "portada", "lkRound" to "redondo", "lkTitles" to "orbita", "lkGlow" to 1.3, "lkGlass" to false)),
        Estilo("obsidian", "Obsidian", "Negro volcánico y un violeta frío", tema(262, 0.55, -28, 0.6, "quieto", "suave", "limpia", 0.8)),
        Estilo("aurora", "Aurora", "Luces del norte: verde y violeta", tema(158, 0.95, 105, 1.0, "aurora", "redondo", "orbita", 1.3)),
        Estilo("cyberpunk", "Cyberpunk", "Neón magenta y cian, esquinas rectas", tema(322, 1.0, -140, 1.0, "quieto", "recto", "retro", 1.5)),
        Estilo("minimal", "Minimal", "Tranquilo, sin brillos", tema(215, 0.3, -12, 0.25, "quieto", "suave", "limpia", 0.0)),
        Estilo("glass", "Glass", "Cristal sobre la portada de lo que suena", tema(198, 0.75, 62, 0.8, "portada", "redondo", "limpia", 0.8, glass = true)),
        Estilo("crimson", "Crimson", "Rojo intenso con algo de fuego", tema(352, 0.9, 28, 1.0, "aurora", "redondo", "orbita", 1.1)),
        Estilo("ocean", "Ocean", "Turquesa y azul profundo", tema(192, 0.95, 38, 1.0, "aurora", "redondo", "limpia", 1.0)),
        Estilo("monochrome", "Monochrome", "Blanco y negro, sin color", tema(0, 0.0, 0, 0.0, "quieto", "recto", "limpia", 0.3))
    )

    /** «Borrar» de un tema mío, esperando el segundo toque. */
    var armed by mutableStateOf("")

    /** El tema puesto; vacío, a tu manera. (Sin haber cambiado nada, o si se deja todo como venía, es el de siempre.) */
    fun cur(): String = Prefs.str("lkStyle", "").ifEmpty { if (LIST[0].prefs.all { (k, v) -> val x = Prefs.get(k); x == null || x == v || (x is Number && v is Number && x.toDouble() == v.toDouble()) }) "orbita" else "" }

    private fun put(prefs: Map<String, Any?>) {
        for ((k, v) in prefs) if (k in KEYS && v != null) Prefs.set(k, v)
        // (lo que un tema no dice, como era: el cristal, apagado)
        if (!prefs.containsKey("lkGlass")) Prefs.set("lkGlass", false)
        if (!prefs.containsKey("cvTint")) Prefs.set("cvTint", -1.0)
    }
    private fun refresh() { Nativo.look(); Nativo.bgSync(); Ver.bump(); Inicio.mark() }

    /** Poner un tema de los de la lista. */
    fun apply(id: String) {
        val e = LIST.firstOrNull { it.id == id } ?: return
        put(e.prefs); Prefs.set("lkStyle", e.id); armed = ""
        Toque.tick(); refresh()
    }

    /** El modo: «oscuro» (el de siempre) o «negro» (negro puro). */
    fun mode(v: String) { Prefs.set("lkMode", if (v == "negro" || v == "claro") v else "oscuro"); Nativo.haptic(longArrayOf(0, 6)); refresh() }

    /** Lo que se toca a mano deja de ser «un tema de la lista». */
    fun touched() { if (cur().isNotEmpty()) Prefs.set("lkStyle", "") }

    // ---------------------------------------------------------------- mis temas
    fun mine(): List<Map<String, Any?>> = (Json.list(Prefs.get("myThemes")) ?: emptyList()).mapNotNull { Json.obj(it) }

    /** Guardar el aspecto de ahora con un nombre (si ya hay uno con ese nombre, lo cambia). */
    fun save(raw: String): Boolean {
        val n = raw.trim().take(30)
        if (n.isEmpty()) { Nativo.toast("Ponle un nombre a tu tema"); return false }
        val m = LinkedHashMap<String, Any?>()
        m["name"] = n
        for (k in KEYS) Prefs.get(k)?.let { m[k] = it }
        val old = mine()
        val same = old.firstOrNull { Json.s(it["name"]).equals(n, ignoreCase = true) }
        m["id"] = same?.let { Json.s(it["id"]) } ?: ("m" + System.currentTimeMillis())
        val list = if (same != null) old.map { if (it === same) m else it } else old + m
        if (list.size > 24) { Nativo.toast("Ya tienes 24 temas guardados: borra alguno primero"); return false }
        Prefs.set("myThemes", list)
        Prefs.set("lkStyle", Json.s(m["id"]))
        Toque.tick(); Nativo.toast(if (same != null) "«$n» guardado de nuevo" else "«$n» guardado en Mis temas"); Ver.bump()
        return true
    }

    fun applyMine(id: String) {
        val m = mine().firstOrNull { Json.s(it["id"]) == id } ?: return
        put(m); Prefs.set("lkStyle", id); armed = ""
        Toque.tick(); refresh()
    }

    /** Borrar uno de los míos: el primer toque lo pregunta, el segundo lo borra. */
    fun delMine(id: String, sure: Boolean = false) {
        if (!sure && armed != id) { armed = id; Nativo.toast("Toca otra vez «Borrar» para quitarlo"); return }
        armed = ""
        Prefs.set("myThemes", mine().filter { Json.s(it["id"]) != id })
        if (cur() == id) Prefs.set("lkStyle", "")
        Ver.bump()
    }

    // ---------------------------------------------------------------- el editor
    /** Pasar al color «a tu manera» partiendo de lo que se ve ahora (para que no salte nada al empezar a moverlo). */
    private fun own() {
        if (Prefs.str("theme", "auto") == "tema") return
        val l = UiState.look
        Prefs.set("tmHue", l.h.roundToInt()); Prefs.set("tmSat", Math.round(l.s * 100) / 100.0); Prefs.set("tmD2", l.d2.roundToInt())
        Prefs.set("tmTint", if (l.nh >= 0) Math.round(l.ns * 100) / 100.0 else -1.0)
        Prefs.set("theme", "tema")
    }

    fun hue(): Float = if (Prefs.str("theme", "auto") == "tema") Prefs.num("tmHue", 276.0).toFloat() else UiState.look.h
    fun sat(): Float = if (Prefs.str("theme", "auto") == "tema") Prefs.num("tmSat", 1.0).toFloat() else UiState.look.s
    fun hue2(): Float = ((hue() + (if (Prefs.str("theme", "auto") == "tema") Prefs.num("tmD2", -45.0).toFloat() else UiState.look.d2)) % 360f + 360f) % 360f
    /** Cómo se tiñen los fondos y los textos grises: «orbita» (los violetas de siempre), «color» (del tuyo) o «gris». */
    fun tint(): String {
        val t = if (Prefs.str("theme", "auto") == "tema") Prefs.num("tmTint", -1.0) else if (UiState.look.nh >= 0) UiState.look.ns.toDouble() else -1.0
        return if (t < 0) "orbita" else if (t < 0.15) "gris" else "color"
    }

    /** Mover el color (mientras se arrastra, solo los colores; al soltar, también el fondo). */
    fun setColor(h: Float? = null, s: Float? = null, h2: Float? = null, done: Boolean = false) {
        own(); touched()
        if (h != null) { val d2 = hue2() - h; Prefs.set("tmHue", h.roundToInt()); Prefs.set("tmD2", (((d2 + 540f) % 360f) - 180f).roundToInt()) }
        if (s != null) Prefs.set("tmSat", Math.round(s * 100) / 100.0)
        if (h2 != null) { val d2 = h2 - hue(); Prefs.set("tmD2", (((d2 + 540f) % 360f) - 180f).roundToInt()) }
        Nativo.look(); if (done) Nativo.bgSync(); Ver.bump()
    }
    fun setTint(v: String) { own(); touched(); Prefs.set("tmTint", when (v) { "color" -> 1.0; "gris" -> 0.0; else -> -1.0 }); Nativo.haptic(longArrayOf(0, 6)); refresh() }
    fun setGlass(on: Boolean) { Prefs.set("lkGlass", on); touched(); Nativo.haptic(longArrayOf(0, 6)); refresh() }

    // ---------------------------------------------------------------- las muestras
    /** Cómo se ve un tema (o uno de los míos), sin ponerlo: sus colores, sus esquinas, su letra y su fondo. */
    class Look(val pal: Pal, val round: Float, val titles: String, val bg: String)

    fun lookOf(prefs: Map<String, Any?>): Look {
        val theme = Json.s(prefs["theme"], "auto")
        var h: Double; var s: Double; var d2 = -45.0; var nh = -1.0; var ns = 1.0
        if (theme == "tema") {
            h = Json.d(prefs["tmHue"], 276.0); s = Json.d(prefs["tmSat"], 1.0).coerceIn(0.0, 1.0); d2 = Json.d(prefs["tmD2"], -45.0)
            val t = Json.d(prefs["tmTint"], -1.0); if (t >= 0) { nh = h; ns = t.coerceIn(0.0, 1.0) }
        } else {
            val (a, b) = Momento.tone(theme, Player.oye(), Json.d(prefs["customHue"], 200.0), Json.d(prefs["customSat"], 0.9)); h = a; s = max(0.2, b)
            if (theme == "cover") {
                coverHD(Player.oye(), h)?.let { h = it.first; d2 = it.second }
                val t = Json.d(prefs["cvTint"], -1.0); if (t >= 0) { nh = h; ns = t.coerceIn(0.0, 1.0) }
            }
        }
        val bg = Json.s(prefs["lkBg"], "aurora")
        val light = Prefs.str("lkMode", "oscuro") == "claro"
        val black = !light && (Prefs.str("lkMode", "oscuro") == "negro" || bg == "negro")
        val round = when (Json.s(prefs["lkRound"], "redondo")) { "suave" -> 0.55f; "recto" -> 0.18f; else -> 1f }
        val pal = Pal(h.toFloat(), s.toFloat(), Json.d(prefs["lkGlow"], 1.0).toFloat(), black, d2.toFloat(), nh.toFloat(), ns.toFloat(), Json.b(prefs["lkGlass"]), light)
        return Look(pal, round, Json.s(prefs["lkTitles"], "orbita"), bg)
    }

    /** Los dos colores de la portada de una canción: el tono principal y lo que se aparta el segundo (si no se parecen). */
    fun coverHD(t: Track?, h0: Double): Pair<Double, Double>? {
        val cp = t?.let { VizCtl.coverPal(it.id) } ?: return null
        if (cp.size < 2) return null
        var h = h0; var d2 = -45.0
        val (h1, s1) = hueSat(cp[0]); val (h2, s2) = hueSat(cp[1])
        if (s1 >= 0.18) h = h1
        val dd = ((h2 - h + 540.0) % 360.0) - 180.0
        if (s2 >= 0.18 && kotlin.math.abs(dd) >= 22) d2 = dd
        return h to d2
    }

    /** El tono y la intensidad (de 0 a 1) de un color de la portada (rgb de 0 a 1). */
    fun hueSat(c: FloatArray): Pair<Double, Double> {
        val r = c[0].toDouble(); val g = c[1].toDouble(); val b = c[2].toDouble()
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
        if (d <= 1e-6) return 0.0 to 0.0
        var h = when (mx) { r -> ((g - b) / d) % 6.0; g -> (b - r) / d + 2.0; else -> (r - g) / d + 4.0 } * 60.0
        if (h < 0) h += 360.0
        val l = (mx + mn) / 2.0
        val s = d / (1.0 - kotlin.math.abs(2.0 * l - 1.0)).coerceAtLeast(1e-6)
        return h to s.coerceIn(0.0, 1.0)
    }

    /** (para las pruebas y el diagnóstico) cómo está el aspecto */
    fun info(): org.json.JSONObject {
        val l = UiState.look
        return org.json.JSONObject().put("style", cur()).put("theme", Prefs.str("theme", "auto")).put("mode", Prefs.str("lkMode", "oscuro"))
            .put("h", l.h.toDouble()).put("s", l.s.toDouble()).put("d2", l.d2.toDouble()).put("nh", l.nh.toDouble()).put("ns", l.ns.toDouble())
            .put("glass", l.glass).put("black", l.black).put("amoled", l.amoled).put("light", l.light).put("bg", Prefs.str("lkBg", "aurora")).put("round", l.round.toDouble())
            .put("titles", l.titles).put("mine", mine().size)
    }

    /** (para las pruebas) lo que se haría tocando */
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "estilo" -> apply(o.optString("id"))
            "estiloModo" -> mode(o.optString("v"))
            "estiloTema" -> Ajustes.setTheme(o.optString("id"))
            "estiloColor" -> setColor(if (o.has("h")) o.optDouble("h").toFloat() else null, if (o.has("s")) o.optDouble("s").toFloat() else null,
                if (o.has("h2")) o.optDouble("h2").toFloat() else null, true)
            "estiloTinte" -> setTint(o.optString("v"))
            "estiloCristal" -> setGlass(o.optBoolean("on"))
            "estiloGuardar" -> save(o.optString("name"))
            "estiloMio" -> mine().firstOrNull { Json.s(it["name"]) == o.optString("name") }?.let { applyMine(Json.s(it["id"])) }
            "estiloBorrar" -> mine().firstOrNull { Json.s(it["name"]) == o.optString("name") }?.let { delMine(Json.s(it["id"]), true) }
            else -> return false
        }
        return true
    }
}

