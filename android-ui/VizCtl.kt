package __PACKAGE__

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fase 4, parte 2 · Lo que la web le decía al visualizador de Android (qué lienzo se ve, el estilo y sus ajustes, los
 * colores, la portada, si suena y su ritmo) lo dice ahora Android, cada cuarto de segundo. Y el visualizador de «Ahora
 * suena» (con su botón para cambiar de estilo) y el de pantalla completa (girar, acercar y sus ajustes), como en la web.
 */
object VizCtl {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    val SCENES = listOf("orbita" to "Órbita", "galaxia" to "Galaxia", "ondas" to "Ondas", "montanas" to "Montañas", "aurora" to "Aurora", "tunel" to "Túnel", "particulas" to "Partículas")
    private val DEF = mapOf<String, Any?>("detail" to "medio", "speed" to 1.0, "sens" to 1.0, "color" to "portada", "hue" to 300.0)

    var ver by mutableIntStateOf(0); private set
    fun scene(): String = Prefs.str("vizScene", "orbita").let { s -> if (SCENES.any { it.first == s }) s else "orbita" }
    fun sceneName(): String = SCENES.firstOrNull { it.first == scene() }?.second ?: "Órbita"
    fun opts(sc: String = scene()): Map<String, Any?> = LinkedHashMap(DEF).apply { putAll(Json.obj(Json.obj(Prefs.get("vizOpts"))?.get(sc)) ?: emptyMap()) }
    private var gen = 0; private var camGen = 0
    fun setOpt(k: String, v: Any?) {
        val all = LinkedHashMap(Json.obj(Prefs.get("vizOpts")) ?: emptyMap()); val sc = scene()
        all[sc] = LinkedHashMap(Json.obj(all[sc]) ?: emptyMap()).apply { put(k, v) }
        Prefs.set("vizOpts", all); gen++; ver++; sync(true)
    }
    fun reset() {
        val all = LinkedHashMap(Json.obj(Prefs.get("vizOpts")) ?: emptyMap()); all.remove(scene()); Prefs.set("vizOpts", all)
        gen++; camGen++; ver++; sync(true)
    }
    /** Este estilo tiene algo cambiado. */
    fun tocado(): Boolean = !Json.obj(Json.obj(Prefs.get("vizOpts"))?.get(scene())).isNullOrEmpty()
    fun setScene(sc: String) { Prefs.set("vizScene", sc); ver++; sync(true) }
    fun nextScene() {
        val i = SCENES.indexOfFirst { it.first == scene() }; val nx = SCENES[(i + 1) % SCENES.size]
        setScene(nx.first); Nativo.toast("Visualizador: ${nx.second}")
    }

    /** «setVizNP»: el visualizador en el sitio de la portada de «Ahora suena» (con él, la letra se cierra). */
    fun setNP(on: Boolean) {
        Ventanas.vizOn = on; Prefs.set("vizNP", on)
        if (on && Ventanas.lyOn) { Ventanas.lyOn = false; Prefs.set("lyOn", false) }
        sync(true)
    }
    /** La pantalla completa y lo que se ve en ella. */
    var panel by mutableStateOf(false)
    var chrome by mutableStateOf(false)
    fun openFull() { panel = false; chrome = false; Ventanas.open("viz"); sync(true) }

    /** El lienzo que se ve ahora: «vizFS», «vizNP» o «». */
    fun which(): String = when {
        "viz" in Ventanas.stack -> "vizFS"
        Ventanas.npShown() && Ventanas.vizOn && Player.current()?.kind != "yt" -> "vizNP"
        else -> ""
    }

    // los colores («glColors»): los de la portada (si se pueden leer) o los del tono de la app
    private val palCache = HashMap<String, List<FloatArray>?>()
    private val palAsked = HashSet<String>()
    private fun hsl(h0: Double, s: Double, l: Double): FloatArray {
        val h = ((h0 % 360) + 360) % 360 / 360; val q = if (l < 0.5) l * (1 + s) else l + s - l * s; val p = 2 * l - q
        fun f(x0: Double): Double { val x = (x0 + 1) % 1; return if (x < 1.0 / 6) p + (q - p) * 6 * x else if (x < 0.5) q else if (x < 2.0 / 3) p + (q - p) * (2.0 / 3 - x) * 6 else p }
        return floatArrayOf(f(h + 1.0 / 3).toFloat(), f(h).toFloat(), f(h - 1.0 / 3).toFloat())
    }
    /** «coverPalette»: los dos colores con más fuerza de la portada (en pequeño, 12 × 12), o nada si es gris. */
    private fun coverPalette(t: Track): List<FloatArray>? {
        val f = (if (t.net) Online.cachedImage(t.art.ifEmpty { t.artBig }) else Lib.coverFile(t)) ?: return null
        val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.absolutePath, o)
        var sm = 1; while (o.outWidth / (sm * 2) >= 48 && o.outHeight / (sm * 2) >= 48) sm *= 2
        val o2 = BitmapFactory.Options(); o2.inSampleSize = sm
        val b0 = BitmapFactory.decodeFile(f.absolutePath, o2) ?: return null
        val b = android.graphics.Bitmap.createScaledBitmap(b0, 12, 12, true)
        class C(val r: Int, val g: Int, val b: Int, val h: Double, val w: Double)
        val cs = ArrayList<C>()
        for (y in 0 until 12) for (x in 0 until 12) {
            val px = b.getPixel(x, y); val r = (px shr 16) and 255; val g = (px shr 8) and 255; val bb = px and 255
            val mx = max(r, max(g, bb)); val mn = min(r, min(g, bb)); val sat = if (mx > 0) (mx - mn).toDouble() / mx else 0.0
            var h = 0.0; if (mx != mn) { h = if (mx == r) (g - bb).toDouble() / (mx - mn) else if (mx == g) 2 + (bb - r).toDouble() / (mx - mn) else 4 + (r - g).toDouble() / (mx - mn); h = (h * 60 + 360) % 360 }
            cs.add(C(r, g, bb, h, sat * (mx / 255.0) * (if (mx > 40) 1.0 else 0.2)))
        }
        cs.sortByDescending { it.w }
        val c1 = cs[0]; val c2 = cs.firstOrNull { min(abs(it.h - c1.h), 360 - abs(it.h - c1.h)) > 35 && it.w > c1.w * 0.35 } ?: c1
        if (c1.w <= 0.08) return null
        fun rgb(c: C) = floatArrayOf(min(255, Math.round(c.r * 1.15).toInt()) / 255f, min(255, Math.round(c.g * 1.15).toInt()) / 255f, min(255, Math.round(c.b * 1.15).toInt()) / 255f)
        return listOf(rgb(c1), rgb(c2))
    }
    /** 6.2 · Los dos colores de la portada de una canción (para el halo del reproductor), o null si aún no se saben
     *  (se buscan aparte y, al llegar, se rehace lo que los mira: [ver]). */
    fun coverPal(id: String): List<FloatArray>? {
        if (palCache.containsKey(id)) return palCache[id]
        val t = Lib.byId(id) ?: return null
        if (palAsked.add(id)) io.execute { val pal = try { coverPalette(t) } catch (e: Throwable) { null }; main.post { palCache[id] = pal; if (palCache.size > 60) palCache.keys.firstOrNull()?.let { if (it != id) { palCache.remove(it); palAsked.remove(it) } }; ver++; palReady(id) } }
        return null
    }
    /** 9.0 · Los colores de esa portada se han pedido y están al llegar. */
    fun buscando(id: String): Boolean = id in palAsked && !palCache.containsKey(id)
    /** (con el tema «Según la portada», los dos colores de la que suena, en cuanto se saben) */
    private fun palReady(id: String) { if (Player.oye()?.id == id && Prefs.str("theme", "auto") == "cover") { Nativo.look(true); Nativo.bgSync() } }
    private fun colors(o: Map<String, Any?>, t: Track?): List<FloatArray> {
        var c: List<FloatArray>? = null
        if (Json.s(o["color"]) == "portada" && t != null) {
            if (palCache.containsKey(t.id)) c = palCache[t.id]
            else if (palAsked.add(t.id)) io.execute { val pal = try { coverPalette(t) } catch (e: Throwable) { null }; main.post { palCache[t.id] = pal; if (palCache.size > 60) palCache.keys.firstOrNull()?.let { if (it != t.id) { palCache.remove(it); palAsked.remove(it) } }; sync(true); palReady(t.id) } }
        }
        if (c == null) { val h = if (Json.s(o["color"]) == "libre") Json.d(o["hue"], 300.0) else UiState.look.h.toDouble(); c = listOf(hsl(h, 0.92, 0.6), hsl(h - 55, 0.9, 0.58)) }
        val c3 = FloatArray(3) { i -> min(1f, (c[0][i] + c[1][i]) * 0.5f * 0.6f + 0.45f) }
        return listOf(c[0], c[1], c3)
    }

    private var lastKey = ""
    /** «vizNatTick»: lo de ahora, al visualizador de Android (solo si ha cambiado algo). */
    fun sync(force: Boolean = false) {
        try {
            val which = which()
            // 6.2 · el motor analiza lo que suena mientras se ve un visualizador (o algo lo mira: el disco, las luces…)
            Espectro.sync(which.isNotEmpty() && Player.oyendo())
            val t = Player.oye(); val playing = t != null && Player.oyendo()
            val o = opts(); val lite = Nativo.lite()
            val an = if (t != null && !t.net) Analizador.get(t) else null
            val pal = colors(o, t)
            val v = JSONObject().put("active", which).put("scene", scene()).put("detail", Json.s(o["detail"])).put("speed", Json.d(o["speed"], 1.0)).put("sens", Json.d(o["sens"], 1.0))
                .put("pal", JSONArray(pal.map { a -> JSONArray(a.map { x -> Math.round(x * 10000) / 10000.0 }) }))
                .put("bpm", if (an != null && an.bpm > 0 && an.conf >= 2) an.bpm else 0.0)
                .put("art", if (t != null && (Lib.coverFile(t) != null || (t.net && t.art.isNotEmpty()))) t.id else "")
                .put("play", playing).put("own", playing && Player.mode == 0).put("gl", !lite).put("lite", lite)
                .put("slow", lite || t == null || !playing).put("hue", UiState.look.h.toDouble()).put("sat", UiState.look.s.toDouble()).put("gen", gen).put("camGen", camGen)
            val k = v.toString()
            if (k == lastKey && !force) return
            lastKey = k
            Viz.set(v)
        } catch (e: Throwable) { Viz.err = "ajustes: " + e.toString().take(120) }
    }
}

// ================================================================ el visualizador de «Ahora suena»
@Composable
internal fun NpViz(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = VizCtl.ver
    // (un toque, a pantalla completa; dejando el dedo o con la cruz, vuelve la portada)
    val shape = sk.r(22f)
    Box(Modifier.fillMaxSize().clip(shape).background(Color(0xFF06050B)).border(sk.b, p.line, shape).semantics { contentDescription = "Visualizador. Tócalo para verlo a pantalla completa" }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { Nativo.haptic(longArrayOf(0, 12)); VizCtl.setNP(false) }) { VizCtl.openFull() } }) {
        VizBox("vizNP", Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(44.dp).padding(5.dp).background(Color(0x73000000), CircleShape))
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { Redondo(Dib.QUITA, "Volver a la portada", Color.White, "viz-quita", 17f) { VizCtl.setNP(false) } }
        // (el estilo: tocarlo cambia al siguiente)
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp).height(48.dp).spot("viz-estilo").semantics { contentDescription = "Cambiar de estilo: ${VizCtl.sceneName()}"; role = Role.Button }.press(.94f, feel = true) { VizCtl.nextScene() }, contentAlignment = Alignment.Center) {
            T(VizCtl.sceneName(), 13.5f * min(sk.tk, 1.15f), Color.White, Modifier.background(Color(0x80000000), CircleShape).padding(horizontal = 13.dp, vertical = 6.dp), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1)
        }
    }
}

// ================================================================ a pantalla completa
/**
 * 9.0 · Lo que se ve es él: arriba, salir y sus ajustes; abajo, qué suena y los siete estilos. Un toque lo esconde todo (y entonces no queda
 * ningún botón debajo del dedo); otro lo vuelve a sacar.
 */
@Composable
internal fun VizFullWindow(sk: Skin) {
    val p = sk.pal; val lv = Mov.nivel()
    @Suppress("UNUSED_VARIABLE") val v = VizCtl.ver
    @Suppress("UNUSED_VARIABLE") val cual = UiState.nowId
    Box(Modifier.fillMaxSize().background(Color(0xFF06050B)).pointerInput(Unit) {
        detectTapGestures { if (VizCtl.panel) VizCtl.panel = false else VizCtl.chrome = !VizCtl.chrome }
    }) {
        VizBox("vizFS", Modifier.fillMaxSize(), gestures = true)
        AnimatedVisibility(!VizCtl.chrome, Modifier.fillMaxSize(), fadeIn(tween(Mov.ms(lv, 260))), fadeOut(tween(Mov.ms(lv, 200)))) {
            Box(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x8C000000), Color.Transparent))).padding(start = 12.dp, end = 12.dp, top = (max(8f, Nativo.topInset()) + 4f).dp, bottom = 30.dp), Arrangement.SpaceBetween) {
                    EnCristal { Redondo(Dib.BAJA, "Cerrar el visualizador", Color.White, "vizg-cierra") { Ventanas.close("viz") } }
                    EnCristal { Redondo(Dib.AJUSTES, "Ajustes del visualizador", Color.White, "vizg-ajustes") { VizCtl.panel = !VizCtl.panel } }
                }
                // (con sus ajustes abiertos, lo de abajo se aparta: se transparentaba)
                AnimatedVisibility(!VizCtl.panel, Modifier.align(Alignment.BottomStart), fadeIn(tween(Mov.ms(lv, 260))), fadeOut(tween(Mov.ms(lv, 160)))) { Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .55f to Color(0x80000000), 1f to Color(0xB8000000))).padding(top = 64.dp, bottom = (max(14f, Bar.inset.toFloat() + 10f)).dp)) {
                    val t = Player.current()
                    AnimatedContent(t?.id ?: "", Modifier.fillMaxWidth(), transitionSpec = { fadeIn(tween(Mov.ms(lv, 380), Mov.ms(lv, 90))) togetherWith fadeOut(tween(Mov.ms(lv, 180))) }, label = "suena") { id ->
                        val x = Lib.byId(id) ?: t
                        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                            T(x?.title ?: "Órbita", 25f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f, maxLines = 1)
                            if (x != null) T(x.artist, 16f * sk.tk, blanco(.78f), Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 1)
                        }
                    }
                    Fichitas(VizCtl.SCENES, VizCtl.scene(), sk, "vizg", Modifier.padding(top = 16.dp)) { VizCtl.setScene(it) }
                } }
            }
        }
        AnimatedVisibility(VizCtl.panel, Modifier.align(Alignment.BottomEnd), slideInVertically(tween(Mov.ms(lv, 380), easing = CURVA)) { it / 3 } + fadeIn(tween(Mov.ms(lv, 240))), slideOutVertically(tween(Mov.ms(lv, 260), easing = CURVA)) { it / 3 } + fadeOut(tween(Mov.ms(lv, 200)))) { VizPanel(sk) }
    }
}
/** Un botón que se lee encima de cualquier cosa. */
@Composable
internal fun EnCristal(boton: @Composable () -> Unit) = Box(Modifier.size(44.dp).background(Color(0x66000000), CircleShape).border(1.dp, blanco(.14f), CircleShape)) { boton() }

/** Los ajustes del estilo que se está viendo (cada uno guarda los suyos). */
@Composable
private fun VizPanel(sk: Skin) {
    val p = sk.pal; val o = VizCtl.opts(); val libre = Json.s(o["color"]) == "libre"; val forma = RoundedCornerShape(28.dp)
    BoxWithConstraints(Modifier.padding(start = 10.dp, end = 10.dp, top = (Nativo.topInset() + 56f).dp, bottom = (Bar.inset + 10f).dp), Alignment.BottomEnd) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().spot("vizg-panel").glow(Color(0x8C000000), 28.dp, 30.dp, 10.dp, 0.dp).clip(forma).background(Color(0xF5120E1F)).border(1.dp, blanco(.1f), forma).pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                T(VizCtl.sceneName(), 23f * sk.tk, p.fg, Modifier.weight(1f).semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f, maxLines = 1)
                Box(Modifier.offset(x = 10.dp)) { Redondo(Dib.QUITA, "Cerrar los ajustes", blanco(.7f), "vizg-panel-cierra", 19f) { VizCtl.panel = false } }
            }
            Rotulo("Detalle", sk); Tira(listOf("bajo" to "Bajo", "medio" to "Medio", "alto" to "Alto"), Json.s(o["detail"]), sk, "Detalle") { VizCtl.setOpt("detail", it) }
            val vel = Json.d(o["speed"], 1.0).toFloat(); Barra("Velocidad", Cola.veces(vel), vel, .3f, 2f, .1f, sk, Modifier.padding(top = 4.dp)) { VizCtl.setOpt("speed", Math.round(it * 10) / 10.0) }
            val sens = Json.d(o["sens"], 1.0).toFloat(); Barra("Cuánto se mueve con la música", Cola.veces(sens), sens, .5f, 2f, .1f, sk) { VizCtl.setOpt("sens", Math.round(it * 10) / 10.0) }
            Rotulo("Color", sk); Tira(listOf("portada" to "De la portada", "orbita" to "De Órbita", "libre" to "Elegir"), Json.s(o["color"]), sk, "Color") { VizCtl.setOpt("color", it) }
            Pliega(libre) { Barra("Tono", "", Json.d(o["hue"], 300.0).toFloat(), 0f, 359f, 1f, sk, arco = true) { VizCtl.setOpt("hue", it.roundToInt()) } }
            val nota = if (Nativo.lite()) "Con las animaciones «Ligeras» (o si el móvil no puede) se ven los visualizadores clásicos." else if (VizCtl.scene() in listOf("galaxia", "orbita", "particulas")) "Arrástralo para girarlo y pellízcalo para acercarlo." else ""
            if (nota.isNotEmpty()) Parrafo(nota, sk, Modifier.padding(top = 16.dp))
            Pliega(VizCtl.tocado()) { BotonAj("Dejarlo como venía", sk, Modifier.padding(top = 14.dp), ancla = "vizg-vuelve", dib = Dib.DESHACE) { VizCtl.reset() } }
        }
    }
}
