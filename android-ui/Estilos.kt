package __PACKAGE__

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

    /** El editor de «Crea el tuyo», abierto o no (y el nombre que se está escribiendo). */
    var editing by mutableStateOf(false)
    var name by mutableStateOf("")
    /** «Borrar» de un tema mío, esperando el segundo toque. */
    var armed by mutableStateOf("")

    fun cur(): String = Prefs.str("lkStyle", "")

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
        name = ""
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
            val (a, b) = Momento.tone(theme, Player.current(), Json.d(prefs["customHue"], 200.0), Json.d(prefs["customSat"], 0.9)); h = a; s = max(0.2, b)
            if (theme == "cover") {
                coverHD(Player.current(), h)?.let { h = it.first; d2 = it.second }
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
            .put("titles", l.titles).put("mine", mine().size).put("editing", editing)
    }

    /** (para las pruebas) lo que se haría tocando */
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "estilo" -> apply(o.optString("id"))
            "estiloModo" -> mode(o.optString("v"))
            "estiloTema" -> Ajustes.setTheme(o.optString("id"))
            "estiloEditor" -> editing = o.optBoolean("on", true)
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

/**
 * La muestra de un tema: un trocito de Órbita con sus colores (el fondo con su luz, un recuadro con una canción, su barra
 * y su botón), sus esquinas y la letra de sus títulos.
 */
@Composable
internal fun EstiloMuestra(lk: Estilos.Look, sk: Skin, modifier: Modifier, big: Boolean = false) {
    val p = lk.pal
    val ms = remember(p, lk.round, lk.titles) { Skin(p, lk.round, 1f, lk.titles, sk.b) }
    val shape = RoundedCornerShape((12f * lk.round).dp)
    val amoled = Prefs.str("lkMode", "oscuro") == "negro"
    Box(modifier.clip(shape).border(sk.b, p.line2, shape)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            drawRect(p.bg)
            val k = if (amoled) 0.5f else 1f
            fun light(c: Color, x: Float, y: Float, r: Float, a: Float) =
                drawRect(Brush.radialGradient(listOf(c.copy(alpha = a * k), c.copy(alpha = 0f)), Offset(x, y), max(1f, r)))
            when (lk.bg) {
                "aurora", "quieto" -> {
                    light(p.accent, w * 0.18f, h * 0.15f, w * 0.7f, 0.5f)
                    light(p.accent2, w * 0.92f, h * 0.1f, w * 0.55f, 0.42f)
                    light(hsl(p.h + 150f, 0.85f, 0.48f), w * 0.6f, h * 1.05f, w * 0.65f, if (lk.bg == "quieto") 0.14f else 0.22f)
                }
                "portada" -> {
                    // (una portada de mentira, como si se viera la de la canción, tapada por su velo)
                    drawRect(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.7f * k), p.accent2.copy(alpha = 0.55f * k), p.bg), Offset.Zero, Offset(w, h)))
                    drawRect(if (p.light) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.25f))
                }
            }
            // el recuadro con la canción
            val px = w * 0.07f; val ph = h * (if (big) 0.42f else 0.5f); val py = h - ph - h * 0.09f; val pw = w * 0.86f
            val pr = 10.dp.toPx() * lk.round
            drawRoundRect(p.panelBg, Offset(px, py), Size(pw, ph), CornerRadius(pr))
            val bw = max(1f, sk.b.toPx())
            if (p.glass) drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.06f)), py, py + ph), Offset(px, py), Size(pw, ph), CornerRadius(pr), style = Stroke(bw))
            else drawRoundRect(p.line2, Offset(px, py), Size(pw, ph), CornerRadius(pr), style = Stroke(bw))
            val cs = ph * 0.62f; val cx = px + ph * 0.19f; val cy = py + (ph - cs) / 2
            drawRoundRect(Brush.linearGradient(listOf(p.accent, p.accent2), Offset(cx, cy), Offset(cx + cs, cy + cs)), Offset(cx, cy), Size(cs, cs), CornerRadius(cs * 0.2f * lk.round))
            val br = ph * 0.24f; val bc = Offset(px + pw - ph * 0.42f, py + ph / 2)
            val tx = cx + cs + ph * 0.16f; val tw = max(4f, bc.x - br - ph * 0.2f - tx)
            drawRoundRect(p.fg, Offset(tx, cy + cs * 0.06f), Size(tw * 0.78f, cs * 0.15f), CornerRadius(cs * 0.075f))
            drawRoundRect(p.muted, Offset(tx, cy + cs * 0.34f), Size(tw * 0.5f, cs * 0.12f), CornerRadius(cs * 0.06f))
            drawRoundRect(ink(0.13f), Offset(tx, cy + cs * 0.78f), Size(tw, cs * 0.09f), CornerRadius(cs * 0.045f))
            drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), tx, tx + tw * 0.6f), Offset(tx, cy + cs * 0.78f), Size(tw * 0.6f, cs * 0.09f), CornerRadius(cs * 0.045f))
            // el botón de «play», con su luz
            drawCircle(Brush.radialGradient(listOf(p.glow, p.glow.copy(alpha = 0f)), bc, br * 1.9f), br * 1.9f, bc)
            drawCircle(Brush.linearGradient(listOf(p.accent, p.accent2), Offset(bc.x - br, bc.y - br), Offset(bc.x + br, bc.y + br)), br, bc)
            val tri = Path().apply { moveTo(bc.x - br * 0.3f, bc.y - br * 0.42f); lineTo(bc.x + br * 0.46f, bc.y); lineTo(bc.x - br * 0.3f, bc.y + br * 0.42f); close() }
            drawPath(tri, p.onAccent)
        }
        T("Aa", (if (big) 26f else 17f), p.fg, Modifier.padding(start = 10.dp, top = 7.dp), family = ms.display, weight = ms.displayWeight, maxLines = 1)
    }
}

/** Una tarjeta para elegir: su muestra, su nombre y lo que es. */
@Composable
private fun EstiloCard(lk: Estilos.Look, name: String, desc: String, on: Boolean, sk: Skin, modifier: Modifier, onClick: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    val p = sk.pal
    val shape = sk.r(16f)
    Column(modifier.then(if (on) Modifier.glow(p.glow, (16f * sk.round).dp, 26.dp, 0.dp, (-8).dp) else Modifier).press(feel = true) { onClick() }.clip(shape).background(hole(0.3f))
        .border(if (on) sk.b * 2 else sk.b, if (on) p.accent else p.line2, shape).padding(10.dp + sk.b), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        EstiloMuestra(lk, sk, Modifier.fillMaxWidth().height(84.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(name, 14.4f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.Bold, maxLines = 1)
            if (extra != null) extra()
        }
        if (desc.isNotEmpty()) T(desc, 11.84f * sk.tk, p.muted, lh = 1.3f, maxLines = 2)
    }
}

/** Tarjetas en filas, tantas por fila como quepan (al menos dos en un móvil). */
@Composable
internal fun <X> CardGrid(items: List<X>, mark: String, card: @Composable (X, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = max(2, ((maxWidth.value + 10f) / 150f).toInt())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((ri, row) in items.chunked(cols).withIndex()) Row(Modifier.ajMark("$mark-$ri"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (x in row) card(x, Modifier.weight(1f))
                for (k in row.size until cols) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------- «Tu Órbita», en Ajustes
@Composable
internal fun TuOrbitaPanel(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n   // (que se rehaga cuando cambia lo de dentro)
    val p = sk.pal
    val cur = Estilos.cur()
    Panel(sk, glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { H2("Tu Órbita", sk); BetaTag("Nuevo", sk) }
        Note("Elige un tema entero (color, fondo, esquinas, letra y brillo) o crea el tuyo y guárdalo con un nombre. Lo puedes cambiar cuando quieras.", sk)
        Column(Modifier.ajMark("modo"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Lbl("Modo", sk)
            Seg(listOf("oscuro" to "Oscuro", "claro" to "Claro", "negro" to "Negro puro"), Prefs.str("lkMode", "oscuro"), sk) { Estilos.mode(it) }
        }
        Note(if (Prefs.str("lkMode", "oscuro") == "claro") "«Claro»: el fondo y los recuadros claros y las letras oscuras, con los colores de tu tema. Lo que va a pantalla completa (el despertador, el resumen del año, el visualizador) sigue oscuro."
            else "«Negro puro»: el fondo, negro del todo, y las luces más tenues. En las pantallas OLED gasta menos batería. «Claro»: fondo claro y letras oscuras.", sk)
        Eyebrow("Temas", sk, Modifier.ajMark("temas"))
        CardGrid(Estilos.LIST, "estilo-fila") { e, m ->
            EstiloCard(remember(e, Ver.n, UiState.look.amoled) { Estilos.lookOf(e.prefs) }, e.name, e.desc, cur == e.id, sk, m, { Estilos.apply(e.id) })
        }
        val mine = Estilos.mine()
        if (mine.isNotEmpty()) {
            Eyebrow("Mis temas", sk, Modifier.ajMark("mis-temas"))
            CardGrid(mine, "mio-fila") { m, mod ->
                val id = Json.s(m["id"])
                EstiloCard(remember(m, Ver.n, UiState.look.amoled) { Estilos.lookOf(m) }, Json.s(m["name"]), "", cur == id, sk, mod, { Estilos.applyMine(id) }) {
                    val armed = Estilos.armed == id
                    T(if (armed) "¿Seguro?" else "Borrar", 12f * sk.tk, if (armed) p.bad else p.muted, Modifier.press { Estilos.delMine(id) }.padding(start = 6.dp, top = 4.dp, bottom = 4.dp), weight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Eyebrow("Crea el tuyo", sk, Modifier.ajMark("crea"))
        if (!Estilos.editing) {
            Note("Parte del aspecto de ahora y cambia lo que quieras: lo ves en toda la app mientras lo mueves.", sk)
            HBtn("Crear o cambiar mi tema", sk, kind = 1) { Estilos.editing = true }
        } else EstiloEditor(sk)
        // 6.2 beta 5 · cómo se ven Inicio y el reproductor, y cómo entra la canción nueva
        DisenoSection(sk)
    }
}

@Composable
private fun EstiloEditor(sk: Skin) {
    Column(Modifier.ajMark("editor"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // la muestra grande: lo de ahora (y, además, toda la app se ve ya así)
        EstiloMuestra(Estilos.Look(sk.pal, sk.round, sk.titles, Prefs.str("lkBg", "aurora")), sk, Modifier.fillMaxWidth().height(150.dp), big = true)
        Slider("Color principal", "", Estilos.hue(), 0f, 359f, 1f, sk, hue = true, onChange = { Estilos.setColor(h = it) }, onDone = { Estilos.setColor(h = it, done = true) })
        Slider("Intensidad", "${(Estilos.sat() * 100).roundToInt()} %", Estilos.sat(), 0f, 1f, 0.01f, sk, onChange = { Estilos.setColor(s = it) }, onDone = { Estilos.setColor(s = it, done = true) })
        Slider("Segundo color", "", Estilos.hue2(), 0f, 359f, 1f, sk, hue = true, onChange = { Estilos.setColor(h2 = it) }, onDone = { Estilos.setColor(h2 = it, done = true) })
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Lbl("Fondos y textos", sk)
            Seg(listOf("orbita" to "Violeta de siempre", "color" to "De tu color", "gris" to "Grises"), Estilos.tint(), sk) { Estilos.setTint(it) }
        }
        for ((key, label) in listOf("lkBg" to "Fondo", "lkRound" to "Esquinas", "lkTitles" to "Letra de los títulos")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Lbl(label, sk)
                Seg(LOOK_OPTS[key]!!, Prefs.str(key, LOOK_DEF[key]!!), sk) { v -> Ajustes.setLook(key, v) }
            }
        }
        var glow by remember { mutableStateOf(-1f) }
        val gv = if (glow >= 0) glow else Prefs.num("lkGlow", 1.0).toFloat()
        Slider("Brillo de los efectos", "${Math.round(gv * 100)} %", gv, 0f, 1.6f, 0.05f, sk, Modifier.widthIn(max = 420.dp),
            onChange = { glow = it; Prefs.set("lkGlow", Math.round(it * 100) / 100.0); Estilos.touched(); Nativo.look() }, onDone = { glow = -1f; Ver.bump() })
        RowWrap { Toggle("Recuadros de cristal", Prefs.bool("lkGlass", false), sk) { Estilos.setGlass(!Prefs.bool("lkGlass", false)) } }
        Lbl("Guárdalo con un nombre", sk)
        KeyRow(field = { m -> Field(Estilos.name, { Estilos.name = it.take(30) }, sk, m, placeholder = "Por ejemplo: Mi noche", mono = false, onDone = { Estilos.save(Estilos.name) }) }) {
            HBtn("Guardar", sk, primary = true) { Estilos.save(Estilos.name) }
        }
        HBtn("Cerrar el editor", sk, kind = 1, ghost = true) { Estilos.editing = false }
    }
}
