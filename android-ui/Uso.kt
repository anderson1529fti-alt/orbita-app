package __PACKAGE__

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 6.2 beta 6 · «Tu forma de usarla» (la tanda C de la fase 6): el orden de las pestañas y cuáles se ven, qué hacen los
 * gestos, el tamaño de los controles, qué información se ve y cuánto se mueve todo (ninguna, suaves, normales o
 * intensas, con partículas y ondas en el fondo). Lo que viene puesto es lo de siempre.
 */
internal object Uso {
    // (se leen una vez de los ajustes: lo de la barra se vuelve a dibujar muchas veces por segundo; «ver» hace que se
    //  vuelva a dibujar lo que los usa al cambiarlos)
    private var ver by mutableIntStateOf(0)
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun s(k: String, d: String): String { ver; return cache[k] ?: Prefs.str(k, d).also { if (Store.ready) cache[k] = it } }
    private fun put(k: String, v: String) { Prefs.set(k, v); cache[k] = v; ver++; Ver.bump() }

    // ---------------------------------------------------------------- las pestañas
    fun tabOrder(): List<String> {
        val ids = TABS.map { it.first }
        val o = s("tabOrder", "").split(',').filter { it in ids }.distinct()
        return o + ids.filter { it !in o }
    }
    /** Las que no se ven («Ahora» se ve siempre: es la de entrada, y la de la rueda de Ajustes). */
    fun tabHidden(): Set<String> = s("tabHide", "").split(',').filter { it.isNotEmpty() && it != "inicio" }.toSet()
    fun tabs(): List<Triple<String, String, String>> { val h = tabHidden(); return tabOrder().filter { it !in h }.mapNotNull { id -> TABS.find { it.first == id } } }
    fun moveTab(id: String, d: Int) {
        val o = tabOrder().toMutableList(); val i = o.indexOf(id); val j = i + d
        if (i < 0 || j !in o.indices) return
        o[i] = o[j]; o[j] = id; put("tabOrder", o.joinToString(",")); Toque.tick()
    }
    fun showTab(id: String, on: Boolean) {
        if (id == "inicio") return
        val h = tabHidden().toMutableSet(); if (on) h.remove(id) else h.add(id)
        put("tabHide", tabOrder().filter { it in h }.joinToString(","))
    }

    // ---------------------------------------------------------------- los gestos
    /** Deslizar la canción a los lados (en la barra y en la portada grande): «cambiar» de canción o «nada». */
    val lados: String get() = s("gLados", "cambiar")
    /** Dos toques en la portada grande: «megusta», «pausa» o «nada». */
    val doble: String get() = s("gDoble", "megusta")
    /** Subir la barra con el dedo: «abrir» el reproductor o «nada». */
    val arriba: String get() = s("gArriba", "abrir")
    /** Bajar el reproductor con el dedo: «cerrar» o «nada» (se cierra con «Cerrar»). */
    val abajo: String get() = s("gAbajo", "cerrar")
    val GESTOS = mapOf(
        "gLados" to listOf("cambiar" to "Cambiar de canción", "nada" to "Nada"),
        "gDoble" to listOf("megusta" to "Me gusta", "pausa" to "Pausa", "nada" to "Nada"),
        "gArriba" to listOf("abrir" to "Abre el reproductor", "nada" to "Nada"),
        "gAbajo" to listOf("cerrar" to "Lo cierra", "nada" to "Nada"))
    fun setGesto(k: String, v: String) { val ok = GESTOS[k] ?: return; if (ok.none { it.first == v }) return; put(k, v) }

    // ---------------------------------------------------------------- el tamaño de los controles
    val big: Boolean get() = s("ctrlSize", "normal") == "grande"
    fun setBig(on: Boolean) { put("ctrlSize", if (on) "grande" else "normal"); Nativo.haptic(longArrayOf(0, 6)) }
    /** Lo de [n] si los controles son los normales, y algo más si son grandes. */
    fun sz(n: Float, k: Float = 1.25f): Float = if (big) n * k else n

    // ---------------------------------------------------------------- en horizontal y en tablet
    /** 6.2 beta 7 · Dos columnas (lo que viene puesto: la pantalla a la izquierda y el reproductor a la derecha) o una,
     *  como en vertical. */
    val dosCol: Boolean get() = s("columnas", "dos") != "una"
    fun setDosCol(on: Boolean) { put("columnas", if (on) "dos" else "una"); Nativo.ui?.relayout() }

    // ---------------------------------------------------------------- lo que se ve
    /** «time» (los tiempos de la barra), «qual» (la calidad), «src» (de dónde viene) y «next» (la siguiente canción). */
    val INFO = listOf("time" to "El tiempo", "qual" to "La calidad", "src" to "De dónde viene", "next" to "La siguiente canción")
    fun info(k: String): Boolean = s("info_$k", if (k == "next") "0" else "1") == "1"
    fun setInfo(k: String, on: Boolean) { if (INFO.none { it.first == k }) return; put("info_$k", if (on) "1" else "0") }
    /** La que va después de la que suena (la de la cola), si hay. */
    fun nextTrack(): Track? = Player.queue.getOrNull(Player.qi + 1)?.let { Lib.byId(it) }

    // ---------------------------------------------------------------- cuánto se mueve
    /** «lite» (ninguna: lo de «ligeras» de antes), «soft» (suaves), «full» (normales, lo de siempre) o «intense». */
    val ANIM = listOf("lite" to "Ninguna", "soft" to "Suaves", "full" to "Normales", "intense" to "Intensas")
    fun anim(): String = Prefs.str("anim", "full").let { v -> if (ANIM.any { it.first == v }) v else "full" }
    /** Suaves: lo que tocas y la canción al cambiar se mueven, pero nada late con la música y el fondo está quieto. */
    fun soft(): Boolean = anim() == "soft"
    /** Intensas: además, partículas y ondas en el fondo que se mueven con la música, y las luces laten más. */
    val intense: Boolean get() = s("anim", "full") == "intense" && !Nativo.reduceMotion()
    fun setAnim(v: String) {
        if (ANIM.none { it.first == v }) return
        cache["anim"] = v; Ajustes.set("anim", v); ver++; Nativo.bgSync()
    }

    // ---------------------------------------------------------------- para las pruebas y el diagnóstico
    fun info(): JSONObject = JSONObject().put("tabs", JSONArray(tabs().map { it.first })).put("order", JSONArray(tabOrder())).put("lados", lados).put("doble", doble)
        .put("arriba", arriba).put("abajo", abajo).put("big", big).put("anim", anim()).put("intense", intense).put("columnas", dosCol)
        .put("quitadas", Escala.quitadas()).put("animSys", Escala.siempre).put("escala", Escala.scaleFactor.toDouble()).put("escalaPropia", Escala.visto ?: JSONObject.NULL)
        .put("info", JSONObject().apply { for ((k, _) in INFO) put(k, info(k)) })
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "usoTabs" -> {
                val a = o.optJSONArray("order"); if (a != null) { cache.remove("tabOrder"); put("tabOrder", (0 until a.length()).map { a.optString(it) }.joinToString(",")) }
                val h = o.optJSONArray("hide"); if (h != null) put("tabHide", (0 until h.length()).map { h.optString(it) }.filter { it != "inicio" }.joinToString(","))
            }
            "usoGesto" -> setGesto(o.optString("k"), o.optString("v"))
            "usoTamano" -> setBig(o.optString("v") == "grande")
            "usoInfo" -> setInfo(o.optString("k"), o.optBoolean("on"))
            "usoAnim" -> setAnim(o.optString("v"))
            "usoColumnas" -> setDosCol(o.optString("v") != "una")
            else -> return false
        }
        return true
    }
}

private const val U_UP = "M12 19V5M5 12l7-7 7 7"
private const val U_DOWN = "M12 5v14M5 12l7 7 7-7"

// ================================================================ en Ajustes
@Composable
internal fun UsoPanel(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
    val p = sk.pal
    Panel(sk) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { H2("Tu forma de usarla", sk); BetaTag("Nuevo", sk) }
        Note("Las pestañas, los gestos, el tamaño de los botones, lo que se ve y cuánto se mueve todo. Lo que viene puesto es lo de siempre.", sk)

        // las pestañas: en su orden, con flechas para moverlas y si se ven
        Eyebrow("Pestañas", sk, Modifier.ajMark("uso-pestanas"))
        val order = Uso.tabOrder(); val hidden = Uso.tabHidden()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.forEachIndexed { i, id ->
                val tab = TABS.find { it.first == id } ?: return@forEachIndexed
                val shape = sk.r(12f)
                val seen = id !in hidden
                Row(Modifier.fillMaxWidth().clip(shape).background(hole(0.28f)).border(sk.b, p.line, shape).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Ico(tab.third, 20f, if (seen) p.accent else p.faint)
                    T(tab.second, 15f * sk.tk, if (seen) p.fg else p.muted, Modifier.weight(1f).padding(start = 6.dp), weight = FontWeight.Bold, maxLines = 1)
                    if (id == "inicio") T("Siempre", 12.5f * sk.tk, p.muted, Modifier.padding(end = 8.dp), maxLines = 1)
                    else Toggle(if (seen) "Se ve" else "Oculta", seen, sk) { Uso.showTab(id, !seen) }
                    val upOk = i > 0; val dnOk = i < order.size - 1
                    Box(Modifier.size(36.dp).clip(CircleShape).press(enabled = upOk) { Uso.moveTab(id, -1) }.semantics { contentDescription = "Subir ${tab.second}" }, contentAlignment = Alignment.Center) {
                        Ico(U_UP, 18f, if (upOk) p.fg else p.faint, sw = 2.2f)
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).press(enabled = dnOk) { Uso.moveTab(id, 1) }.semantics { contentDescription = "Bajar ${tab.second}" }, contentAlignment = Alignment.Center) {
                        Ico(U_DOWN, 18f, if (dnOk) p.fg else p.faint, sw = 2.2f)
                    }
                }
            }
        }
        Note("Arriba es la de la izquierda. Ajustes sigue en la rueda de «Ahora», que se ve siempre.", sk)

        // los gestos
        Eyebrow("Gestos", sk, Modifier.ajMark("uso-gestos"))
        for ((k, label) in listOf("gLados" to "Deslizar la canción a un lado (en la barra y en la portada grande)", "gDoble" to "Dos toques en la portada grande",
            "gArriba" to "Subir la barra con el dedo", "gAbajo" to "Bajar el reproductor con el dedo")) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Lbl(label, sk)
                val cur = when (k) { "gLados" -> Uso.lados; "gDoble" -> Uso.doble; "gArriba" -> Uso.arriba; else -> Uso.abajo }
                Seg(Uso.GESTOS.getValue(k), cur, sk) { Uso.setGesto(k, it) }
            }
        }

        // el tamaño de los botones
        Column(Modifier.ajMark("uso-tamano"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Tamaño de los controles", sk)
            Seg(listOf("normal" to "Normal", "grande" to "Grande"), if (Uso.big) "grande" else "normal", sk) { Uso.setBig(it == "grande") }
        }
        Note("«Grande»: los botones de la barra, de las pestañas, del reproductor y de «Ahora», más grandes y fáciles de tocar.", sk)

        // 6.2 beta 7 · en horizontal y en tablet
        Column(Modifier.ajMark("uso-columnas"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("En horizontal y en tablet", sk)
            Seg(listOf("dos" to "Dos columnas", "una" to "Una columna"), if (Uso.dosCol) "dos" else "una", sk) { Uso.setDosCol(it == "dos") }
        }
        Note(if (Uso.dosCol) "Con la tablet tumbada o el móvil en horizontal, la pantalla a la izquierda y el reproductor a la derecha, siempre a la vista." else "En horizontal, igual que en vertical: el reproductor se abre desde la barra.", sk)

        // lo que se ve
        Eyebrow("Información que se ve", sk, Modifier.ajMark("uso-info"))
        RowWrap { for ((k, label) in Uso.INFO) Toggle(label, Uso.info(k), sk) { Uso.setInfo(k, !Uso.info(k)) } }
        Note("El tiempo: lo que lleva y lo que dura, en la barra y en el reproductor. La calidad y de dónde viene, en el reproductor. La siguiente canción, debajo del artista en la barra y en el reproductor.", sk)

        // cuánto se mueve
        Column(Modifier.ajMark("uso-anim"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Animaciones", sk)
            Seg(Uso.ANIM, Uso.anim(), sk) { Uso.setAnim(it) }
        }
        Note(when (Uso.anim()) {
            "lite" -> "«Ninguna»: todo quieto (los botones no rebotan, las canciones cambian sin moverse, sin luces). Va más suave en móviles lentos y gasta menos batería."
            "soft" -> "«Suaves»: se mueve lo que tocas y la canción al cambiar; las pantallas, las ventanas y las listas aparecen sin desplazarse, nada late con la música y el fondo está quieto."
            "intense" -> "«Intensas»: lo de siempre, con algo más de recorrido y rebote al entrar en las pantallas, abrir ventanas y tocar botones, y además partículas que flotan y ondas suaves en el fondo, que se mueven con la música. Gasta algo más de batería."
            else -> "«Normales»: las de siempre: las pantallas entran del lado de su pestaña, las ventanas suben un poco y las listas llegan en cascada."
        }, sk)
        AnimSistema(sk)
    }
}

/**
 * 8.1 · Solo si el móvil tiene quitadas sus animaciones (en sus ajustes, en las opciones de desarrollo o con el ahorro de
 * batería): Órbita las respeta y no se mueve nada; con esto, se anima igualmente ([Escala]).
 */
@Composable
internal fun AnimSistema(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n   // (que se rehaga al cambiarlo: si no, Compose se la salta)
    if (Escala.sistema() != 0f) return
    RowWrap(Modifier.ajMark("uso-animsys")) {
        Toggle("Animar Órbita aunque el móvil no anime", Escala.siempre, sk) {
            val on = !Escala.siempre
            Ajustes.set("animSys", on)
            Nativo.toast(if (on) "Órbita se anima aunque el móvil no anime" else "Órbita no se mueve, como el resto del móvil")
        }
    }
    Note(if (Escala.siempre) "Tu móvil tiene quitadas sus animaciones, pero Órbita se anima igualmente: la entrada, los botones al tocarlos, las pantallas y la cinta de titulares."
        else "Tu móvil tiene quitadas sus animaciones (en sus ajustes, en las opciones de desarrollo o con el ahorro de batería) y Órbita las respeta: no se mueve la entrada, ni los botones al tocarlos, ni las pantallas. Enciende esto para que Órbita se anime igualmente.", sk)
}

// ================================================================ «Intensas»: partículas y ondas en el fondo
private class Mota(var x: Float, var y: Float, val r: Float, val v: Float, val ph: Float, val tw: Float, val c2: Boolean)

/**
 * Partículas que suben despacio, con su brillo, y tres ondas suaves encima de [floor] (px desde arriba; sin él, abajo del
 * todo). Con música, las partículas van más deprisa y brillan con el bombo, y las ondas crecen con lo fuerte que suena.
 */
@Composable
internal fun Ambiente(c1: Color, c2: Color, modifier: Modifier = Modifier, floor: (() -> Float)? = null, debajo: Boolean = false) {
    if (!Uso.intense) return
    val rnd = remember { java.util.Random(7) }
    val motas = remember { List(44) { Mota(rnd.nextFloat(), rnd.nextFloat(), 0.8f + rnd.nextFloat() * 2.2f, 0.010f + rnd.nextFloat() * 0.028f, rnd.nextFloat() * 6.28f, 0.4f + rnd.nextFloat() * 1.4f, rnd.nextBoolean()) } }
    var frame by remember { mutableLongStateOf(0L) }
    val clock = remember { floatArrayOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            // (8.4 beta 15 · [debajo]: las del fondo, quietas mientras una ventana lo tapa todo)
            if (debajo && Tapa.on) { last = 0L; kotlinx.coroutines.delay(300); continue }
            withFrameMillis { ms ->
                val dt = if (last == 0L) 0.016f else min(0.05f, (ms - last) / 1000f); last = ms
                Luces.step(ms, Bar.playing && Player.mode == 0)
                val go = 1f + 1.6f * Luces.l + 2.2f * Luces.k
                clock[0] += dt * (0.6f + 0.8f * Luces.slow)
                for (m in motas) {
                    m.y -= m.v * dt * go
                    m.x += sin(m.ph + clock[0] * 0.7f) * 0.0009f
                    if (m.y < -0.04f) { m.y = 1.04f; m.x = rnd.nextFloat() }
                }
                frame = ms
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        @Suppress("UNUSED_VARIABLE") val f = frame
        val w = size.width; val h = size.height; val d = density
        val k = Luces.k; val l = Luces.l; val t = clock[0]
        // las ondas: tres, encima del suelo, cada una a su paso
        val fl = (floor?.invoke() ?: h).coerceIn(h * 0.3f, h)
        for (i in 0 until 3) {
            val base = fl - (34f + i * 30f) * d
            val amp = (7f + i * 3f + 26f * Luces.slow + 12f * k) * d
            val len = w * (0.85f + i * 0.38f)
            val ph = t * (0.9f - i * 0.22f) * (if (i % 2 == 0) 1f else -1f) + i * 1.7f
            val path = Path()
            var x = 0f
            path.moveTo(0f, base + amp * sin(ph))
            while (x <= w + 8f) { x += 8f; path.lineTo(x, base + amp * sin(ph + x / len * 2f * PI.toFloat())) }
            val c = if (i % 2 == 0) c1 else c2
            val fill = Path().apply { addPath(path); lineTo(w + 8f, fl); lineTo(0f, fl); close() }
            drawPath(fill, Brush.verticalGradient(listOf(c.copy(alpha = 0.10f + 0.06f * l), Color.Transparent), base - amp, fl))
            drawPath(path, c.copy(alpha = 0.22f + 0.2f * l), style = Stroke(max(1f, 1.4f * d)))
        }
        // las partículas
        for (m in motas) {
            val tw = 0.5f + 0.5f * sin(m.ph + t * m.tw * 2f)
            val a = (0.16f + 0.34f * tw + 0.4f * k).coerceIn(0f, 0.9f)
            val c = if (m.c2) c2 else c1
            val o = Offset(m.x * w, m.y * h)
            val r = m.r * d * (1f + 0.5f * k)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a * 0.45f), Color.Transparent), o, r * 4.5f), r * 4.5f, o)
            drawCircle(Color.White.copy(alpha = a * 0.85f), r * 0.6f, o)
            drawCircle(c.copy(alpha = a), r, o)
        }
    }
}
