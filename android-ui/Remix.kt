package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 6.2 beta 4 · «Crear un remix»: eliges de 3 a 8 canciones y DJ Nova hace con ellas un remix de fiesta (el motor está
 * en NovaRemix.java): escucha cada canción, coge su mejor trozo, las pone al mismo ritmo sin cambiarles el tono, las
 * mezcla como una DJ con su voz de fiesta y lo guarda en tu biblioteca como una canción más, con su portada.
 *
 * 7.0 beta 1 · «Remix 2.0»: hasta 15 canciones; «Duración» (corta, normal o larga: unos 35, 60 o 90 s de cada una),
 * «Estilo» (fiesta, chill, reguetón o electrónica) y si Nova dice el nombre de cada canción; «Otra versión» rehace el
 * último con otro orden y otros pasos sin volver a escuchar las canciones (lo escuchado se guarda mientras la app sigue
 * abierta).
 *
 * 7.0 beta 2 · la Cabina de DJ ([Cabina]): el remix a tu manera. [hear] escucha una canción (o da la ya escuchada) y
 * start(cab = true) hace el remix con el orden, los trozos y los pasos de la Cabina. [lastPlan]: el plan del último remix,
 * para «Retocar en la Cabina».
 *
 * 7.0 beta 3 · voces separadas ([Voces]): con el separador descargado, Nova quita la voz de la que se va en algunos pasos
 * y hace algún mashup (la voz de una sobre la música de otra). Se separa solo lo que hace falta, mientras se mezcla.
 */
internal object Remix {
    const val MIN = 3
    const val MAX = 15
    // 7.0 · cómo lo quieres (se recuerda)
    var dur by mutableStateOf("5")           // 8.2 · lo que dura el remix (min): 5 | 8 | 12 | 20
    var style by mutableStateOf("fiesta")    // fiesta | chill | regueton | electro
    var names by mutableStateOf(true)        // Nova dice el nombre de cada canción
    val DURS = listOf("5" to "5 min", "8" to "8 min", "12" to "12 min", "20" to "20 min")
    /** (8.2) lo que dura cada canción en el Estudio, si no eliges su trozo (allí mandas tú en el orden y los pasos) */
    var durCab by mutableStateOf("normal")   // corta | normal | larga
    val DURS_CAB = listOf("corta" to "Corta", "normal" to "Normal", "larga" to "Larga")
    /** 8.2 · Los minutos de una opción (las de antes, «corta», «normal» y «larga», se pasan a 5 u 8 minutos). */
    fun durDe(d: String?): String? = when (d) { "corta", "normal" -> "5"; "larga" -> "8"; else -> d?.takeIf { x -> DURS.any { it.first == x } } }
    /** Los minutos que durará el remix. */
    fun minutos(): Double = if (minPrueba > 0) minPrueba else dur.toDoubleOrNull() ?: 5.0
    /** (solo para las pruebas del emulador, donde se hace muy despacio: un remix más corto) */
    @Volatile var minPrueba = 0.0
    val STYLES = listOf("fiesta" to "Fiesta", "chill" to "Chill", "regueton" to "Reguetón", "electro" to "Electrónica")
    fun perSong(d: String = durCab): Double = when (d) { "corta" -> 35.0; "larga" -> 90.0; else -> 60.0 }
    internal fun styleIdx(): Int = when (style) { "chill" -> NovaRemix.CHILL; "regueton" -> NovaRemix.REGUETON; "electro" -> NovaRemix.ELECTRO; else -> NovaRemix.FIESTA }
    // 8.0 fase 5 · su personalidad (techno, house, EDM, hip-hop o ambient: encima del estilo) y lo que le pides con tus palabras
    // (8.2 beta 2 · ahora «Género», con los cuatro nuevos: Melodic Techno, Industrial Techno, Deep House y Festival EDM)
    var perso by mutableStateOf("")          // "" ninguno | techno | melodic | industrial | house | deep | edm | festival | hiphop | ambient | (8.2 beta 6) cumbia | salsa | merengue | vallenato | bachata | dembow
    var pide by mutableStateOf("")
    val PERSOS = listOf("" to "Ninguno", "techno" to "Techno", "melodic" to "Melodic Techno", "industrial" to "Industrial Techno", "house" to "House",
        "deep" to "Deep House", "edm" to "EDM", "festival" to "Festival EDM", "hiphop" to "Hip-Hop", "ambient" to "Ambient",
        "cumbia" to "Cumbia", "salsa" to "Salsa", "merengue" to "Merengue", "vallenato" to "Vallenato", "bachata" to "Bachata", "dembow" to "Dembow")
    internal fun persoIdx(): Int = NovaRemix.persoDe(perso)
    /** El nombre del género elegido («Deep House»; «» si ninguno). */
    fun persoTitulo(d: String = perso): String = if (d.isEmpty()) "" else PERSOS.firstOrNull { it.first == d }?.second ?: ""
    /**
     * 8.2 beta 2 · Su banda: con un género, Nova toca encima su batería, su bajo, sus acordes, su melodía y su textura,
     * siguiendo los acordes de tus canciones (se recuerda). Con su banda basta una canción: la convierte entera a ese género.
     */
    var banda by mutableStateOf(true)
    fun pickBanda(on: Boolean) { banda = on; Prefs.set("rxBanda", on) }
    /** Las canciones que hacen falta: una si hay género y banda («Convierte esta canción en…»); si no, [MIN]. */
    fun minNeed(): Int = if (perso.isNotEmpty() && banda) 1 else MIN
    /** Si con n canciones lo que se hace es convertir una canción entera a un género (no un remix de varias). */
    fun convierte(n: Int): Boolean = n == 1 && perso.isNotEmpty() && banda
    private fun loadOpts() {
        val d0 = Prefs.str("rxDur", "5")
        dur = durDe(d0) ?: "5"
        durCab = Prefs.str("rxDurCab", if (d0 == "corta" || d0 == "larga") d0 else "normal").takeIf { d -> DURS_CAB.any { it.first == d } } ?: "normal"
        style = Prefs.str("rxStyle", "fiesta").takeIf { d -> STYLES.any { it.first == d } } ?: "fiesta"
        names = Prefs.bool("rxNames", true)
        perso = Prefs.str("rxPerso", "").takeIf { d -> PERSOS.any { it.first == d } } ?: ""
        banda = Prefs.bool("rxBanda", true)
        pide = Prefs.str("rxPide", "")
        habla = Prefs.str("rxHabla", "mucho").takeIf { d -> HABLA.any { it.first == d } } ?: "mucho"
        vozRx = Prefs.str("rxVoz", "auto").takeIf { d -> VOCES_RX.any { it.first == d } } ?: "auto"
        modo = Prefs.str("rxModo", "remix").takeIf { it == "mezcla" || it == "remix" || it == "mashup" } ?: "remix"
    }
    fun pickDur(d: String) { durDe(d)?.let { dur = it; Prefs.set("rxDur", it) } }
    fun pickDurCab(d: String) { if (DURS_CAB.any { it.first == d }) { durCab = d; Prefs.set("rxDurCab", d) } }
    fun pickStyle(d: String) { style = d; Prefs.set("rxStyle", d) }
    fun pickNames(on: Boolean) { names = on; Prefs.set("rxNames", on) }
    fun pickPerso(d: String) { perso = if (PERSOS.any { it.first == d }) d else ""; Prefs.set("rxPerso", perso) }
    /**
     * 8.0 fase 5 · Lo que le pides con tus palabras: lo que se ve (personalidad, estilo y lo que dura) se pone al momento
     * en sus botones; lo demás («melódico», la voz, sin efectos o sin sonidos) se aplica al hacer el remix ([pideOpts]).
     */
    fun ponPide(t: String) {
        pide = t.take(200); Prefs.set("rxPide", pide)
        val q = NovaRemix.Pide.de(pide)
        if (q.perso >= 0) pickPerso(NovaRemix.PNAME[q.perso])
        if (q.style >= 0) { pickStyle(NovaRemix.SNAME[q.style]); pickPerso("") }
        if (q.minutos > 0) pickDur(q.minutos.roundToInt().toString()) else if (q.perSong > 0) pickDur(if (q.perSong >= 85) "12" else "5")
        // (8.2 beta 2 · «sin tu banda»; y «conviértela en deep house» es con su banda)
        if (q.sinBanda) pickBanda(false) else if (q.convierte && q.perso >= 0) pickBanda(true)
    }
    fun pideTexto(): String = NovaRemix.Pide.de(pide).texto()
    /** Lo que se aplica al hacer el remix de lo que has pedido con tus palabras (cabina: sin tocar sus efectos ni sus sonidos). */
    fun pideOpts(op: NovaRemix.Opts, cabina: Boolean = false) {
        val q = NovaRemix.Pide.de(pide)
        if (q.melodico) op.melodico = true
        // (8.2 beta 2 · su banda, como esté elegida; y «conviértela en…»: con dos canciones, las lleva más lejos de su ritmo)
        op.banda = banda && !q.sinBanda
        if (cabina) return
        if (q.convierte) op.convierte = true
        if (q.voz >= 0) op.voz = q.voz
        if (q.sinEfectos) op.novaFx = false
        if (q.sinSonidos) op.novaSynth = false
        if (q.master == 0) op.master = false else if (q.master == 2) { op.master = true; op.masterLufs = -9.0 }
    }
    /** Cómo pincha con cada género (y, con su banda, lo que toca encima). */
    fun persoNote(d: String = perso, conBanda: Boolean = banda): String {
        val como = when (d) {
            "techno" -> "Techno: fundidos largos cambiando los graves y ecos dub. Si tus canciones llegan, las lleva a 124–132 BPM."
            "melodic" -> "Melodic Techno: fundidos largos y subidas que respiran, con aire. Las lleva a 120–126 BPM."
            "industrial" -> "Industrial Techno: oscuro y duro, con fundidos largos cambiando los graves. Las lleva a 130–140 BPM."
            "house" -> "House: fundidos y filtros que respiran, a 120–126 BPM."
            "deep" -> "Deep House: cálido y con swing, con filtros que respiran. Las lleva a 118–124 BPM."
            "edm" -> "EDM: subidas, parones y drops con golpes y caídas de graves."
            "festival" -> "Festival EDM: subidas con redoble, parones y drops enormes, como en un festival. Las lleva a 126–130 BPM."
            "hiphop" -> "Hip-Hop: cortes secos, ecos de cinta y redobles cortos, con un toque lo-fi."
            "ambient" -> "Ambient: fundidos muy largos y una reverb que brilla, sin golpes."
            "cumbia" -> "Cumbia: fundidos que respiran y su cierre antes de cada subida. Si tus canciones llegan, las lleva a 90–104 BPM."
            "salsa" -> "Salsa: fundidos que respiran y el cierre de la orquesta antes del montuno. Las lleva a 176–200 BPM (88–100 contadas a medias)."
            "merengue" -> "Merengue: rápido y alegre, con su cierre antes de cada subida. Las lleva a 124–136 BPM."
            "vallenato" -> "Vallenato: fundidos que respiran, a ritmo de paseo, a 96–110 BPM."
            "bachata" -> "Bachata: suave y romántica, con su requinto en las entradas y las pausas. Las lleva a 120–132 BPM."
            "dembow" -> "Dembow: cortes secos y el golpe del reguetón, a 90–100 BPM."
            else -> return ""
        }
        val toca = when (d) {
            "techno" -> "bombo seco, un bajo que rueda y acordes dub con eco"
            "melodic" -> "bombo redondo, un bajo que rueda, arpegios y colchones"
            "industrial" -> "bombo sucio, metales, ruido y un dron grave"
            "house" -> "bombo a negras, palmas, un bajo que salta y piano"
            "deep" -> "bombo suave, charles con swing, un bajo cálido y acordes de órgano o piano con séptimas"
            "edm" -> "bombo que hace bombear todo, supersierras y redobles en las subidas"
            "festival" -> "bombo de festival que hace bombear todo, supersierras, una melodía arriba y redobles en las subidas"
            "hiphop" -> "batería con swing, un 808 y piano eléctrico"
            "cumbia" -> "guacharaca, llamador y alegre, un bajo de raíz y quinta, su teclado a contratiempo y una flauta"
            "salsa" -> "clave, congas con su tumbao, güiro, cáscara y campana, el tumbao del bajo, el piano del montuno y metales"
            "merengue" -> "güira y tambora, un bajo que salta, acordeón y su melodía que no para"
            "vallenato" -> "guacharaca y caja, un bajo de paseo y acordeón"
            "bachata" -> "bongó, güira, un bajo sincopado, guitarra rasgueada y el requinto"
            "dembow" -> "bombo a negras con su golpe de dembow, un 808 y un pluck"
            else -> "colchones, un bajo largo, una melodía lejana y aire, sin batería"
        }
        return if (conBanda) "$como Su banda toca encima $toca, siguiendo los acordes de tus canciones."
            else "$como Sin su banda: solo ${if (d == "ambient") "sus colchones" else "su caja de ritmos"} y sus sonidos, como antes."
    }
    // ---------------------------------------------------------------- 8.2 beta 4 · tres pasos, el productor y el proyecto
    /** El paso de «Crear un remix»: 1 tus canciones · 2 cómo lo quieres (el 3, crear, es mientras lo hace y al acabar). */
    var paso by mutableStateOf(1)
    /** «Más opciones» del paso 2, abierto. */
    var masOpc by mutableStateOf(false)
    /** Lo que habla Nova en el remix: nada · poco (el nombre del remix y su firma) · mucho (como siempre). Se recuerda. */
    var habla by mutableStateOf("mucho")
    val HABLA = listOf("nada" to "Nada", "poco" to "Poco", "mucho" to "Mucho")
    fun pickHabla(d: String) { if (HABLA.any { it.first == d }) { habla = d; Prefs.set("rxHabla", d) } }
    /** Con qué voz habla en el remix: la de Ajustes («La de siempre») u otra solo para el remix. Se recuerda. */
    var vozRx by mutableStateOf("auto")
    val VOCES_RX = listOf("auto" to "La de siempre", "dj" to "DJ", "radio" to "Radio", "cine" to "Cinematic")
    fun pickVozRx(d: String) { if (VOCES_RX.any { it.first == d }) { vozRx = d; Prefs.set("rxVoz", d) } }
    @Volatile private var vozProd = "auto"
    /** «Que lo haga Nova»: lo que le dices (o nada), si el último lo hizo ella sola y su panel destacado (desde el menú ⋮). */
    var frase by mutableStateOf("")
    var auto by mutableStateOf(false)
    var novaFoco by mutableStateOf(false)
    /** Lo que entiende de cada canción mientras la escucha («122 BPM · La menor · estribillo en 0:48»). */
    val entiende = mutableStateListOf<String>()
    /** La línea del remix (su JSON: forma, género y secciones) mientras lo hace y al acabar, y lo que lleva de la mezcla (0 a 1). */
    var linea by mutableStateOf("")
    var rprog by mutableFloatStateOf(0f)
    /** Las que te propone Nova para el remix, por tu gusto (al abrir). */
    val propone = mutableStateListOf<String>()
    /** La sección que estás retocando (-1: ninguna) y lo último que ha retocado. */
    var retoque by mutableStateOf(-1)
    var retocado by mutableStateOf("")
    /** El remix de antes de retocarlo (se queda en tu biblioteca: «Quitar el de antes» lo borra). */
    var antesId by mutableStateOf("")

    /** Ir al paso 1 o 2 de «Crear un remix» (al 2, con alguna canción elegida). */
    fun irPaso(k: Int) {
        if (busy || result.isNotEmpty()) return
        if (k >= 2 && picked.isEmpty()) { Nativo.toast("Elige al menos una canción"); return }
        val n = k.coerceIn(1, 2)
        if (paso != n) { paso = n; novaFoco = false; Toque.tick() }
    }
    /** Tocar una sección de la línea: se elige para retocarla (otra vez: se suelta). */
    fun selecciona(k: Int) { if (busy) return; retoque = if (retoque == k) -1 else k; Nativo.haptic(longArrayOf(0, 6)) }
    /** Borra el remix de antes de retocarlo (y su proyecto). */
    fun quitaAntes() {
        val id = antesId; if (id.isEmpty() || busy) return
        antesId = ""
        if (id == result || Lib.byId(id) == null) return
        try { proyFile(id).delete() } catch (ignored: Throwable) { }
        Biblio.delete(id)
    }
    /** La ficha del remix: su género (o su estilo), su forma, su nota de Nova QC y por qué es esta versión. */
    class FichaUi(val genero: String, val forma: String, val puntos: Int, val por: String, val entrada: String = "")
    fun fichaUi(): FichaUi? {
        val o = try { org.json.JSONObject(qc) } catch (e: Throwable) { return null }
        val forma0 = o.optString("forma"); if (forma0.isEmpty()) return null
        // (de varias canciones y sin su banda, su forma es el orden de las canciones: dice más que «Estribillo»)
        val cs = secciones(qc).map { it.c.trim() }.filter { it.isNotEmpty() }.fold(mutableListOf<String>()) { l, c -> if (l.lastOrNull() != c) l.add(c); l }
        val forma = if (o.optBoolean("banda") || cs.toSet().size < 2) forma0 else (if (cs.size > 6) cs.take(5) + listOf("…", cs.last()) else cs).joinToString(" → ")
        val gen = o.optString("genero").ifEmpty { STYLES.getOrNull(o.optInt("estilo", -1))?.second ?: "" }
        val pts = o.optJSONObject("creativa")?.let { c -> if (c.has("puntos")) c.optDouble("puntos").roundToInt().coerceIn(0, 100) else -1 } ?: -1
        val nv = o.optInt("versiones", 1); val nr = o.optJSONArray("retoques")?.length() ?: 0
        val por = when {
            nr > 0 -> "Retocado por secciones (${if (nr == 1) "1 cambio" else "$nr cambios"}); lo demás, igual que estaba."
            nv <= 1 -> "Es tu versión, tal cual la hiciste."
            o.optBoolean("otra") -> "Es la segunda de las $nv versiones que probé."
            else -> "De las $nv versiones que hice, me quedo con la ${o.optInt("elegida", 1)}.ª" + o.optString("por").let { if (it.isBlank()) "." else ", porque $it." }
        }
        return FichaUi(gen, forma, pts, por, o.optString("entrada"))
    }
    /** El género de la línea que se está dibujando («» si no hay). */
    fun fichaLinea(): String = try { org.json.JSONObject(linea).optString("genero") } catch (e: Throwable) { "" }
    /** (pruebas) la línea en corto: su forma, su género y sus secciones. */
    private fun lineaInfo(): org.json.JSONObject {
        val o = try { org.json.JSONObject(linea) } catch (e: Throwable) { return org.json.JSONObject() }
        val a = org.json.JSONArray()
        for (x in secciones()) a.put(org.json.JSONObject().put("k", x.k).put("j0", x.j0).put("j1", x.j1).put("t0", (x.t0 * 10).roundToInt() / 10.0).put("t1", (x.t1 * 10).roundToInt() / 10.0))
        return org.json.JSONObject().put("forma", o.optString("forma")).put("genero", o.optString("genero")).put("banda", o.optBoolean("banda")).put("n", a.length()).put("secs", a)
    }

    /** Las tarjetas de «Cómo lo quieres»: su nombre, su frase, su estilo y su género (con su banda; "" ninguno). */
    class Tarjeta(val id: String, val nombre: String, val frase: String, val style: String, val perso: String)
    val TARJETAS = listOf(
        Tarjeta("fiesta", "Fiesta", "Bucles que suben, cortes y gritos", "fiesta", ""),
        Tarjeta("festival", "Festival", "Subidas con redoble y drops enormes", "fiesta", "festival"),
        Tarjeta("club", "Club", "Techno: bombo seco y un bajo que rueda", "electro", "techno"),
        Tarjeta("melodic", "Melodic", "Arpegios y colchones que respiran", "electro", "melodic"),
        Tarjeta("house", "House", "Bombo a negras, palmas y piano", "fiesta", "house"),
        Tarjeta("deep", "Deep House", "Cálido, con swing y acordes de órgano", "chill", "deep"),
        Tarjeta("regueton", "Reguetón", "Cortes a golpe y más voz de DJ", "regueton", ""),
        Tarjeta("hiphop", "Hip-Hop", "Swing, un 808 y piano eléctrico", "fiesta", "hiphop"),
        Tarjeta("salsa", "Salsa", "Clave, congas, piano y metales", "fiesta", "salsa"),
        Tarjeta("cumbia", "Cumbia", "Guacharaca, llamador y flauta", "fiesta", "cumbia"),
        Tarjeta("bachata", "Bachata", "Bongó, güira y requinto", "fiesta", "bachata"),
        Tarjeta("dembow", "Dembow", "El golpe del reguetón, con su 808", "regueton", "dembow"),
        Tarjeta("chill", "Chill", "Pasos largos y suaves, para relajarte", "chill", ""),
        Tarjeta("ambient", "Ambient", "Fundidos muy largos que brillan", "chill", "ambient"))
    fun tarjeta(): String = TARJETAS.firstOrNull { it.perso == perso && (perso.isNotEmpty() || it.style == style) }?.id ?: ""
    fun pickTarjeta(id: String) { val t = TARJETAS.firstOrNull { it.id == id } ?: return; pickStyle(t.style); pickPerso(t.perso); if (t.perso.isNotEmpty()) pickBanda(true); Nativo.haptic(longArrayOf(0, 6)) }

    /** Una sección de la línea (del JSON de Nova QC): qué es, su nombre, dónde está (s y compases de su línea) y de qué canción. */
    class Sec(val k: String, val n: String, val t0: Double, val t1: Double, val j0: Int, val j1: Int, val c: String)
    fun secciones(js: String = linea): List<Sec> {
        val a = try { org.json.JSONObject(js).optJSONArray("secciones") } catch (e: Throwable) { null } ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o -> Sec(o.optString("k"), o.optString("n"), o.optDouble("t0"), o.optDouble("t1"), o.optInt("j0"), o.optInt("j1"), o.optString("c")) }
    }
    /** Lo que se puede retocar en una sección: (qué, cómo se dice). */
    fun opcionesDe(k: String): List<Pair<String, String>> = when (k) {
        "drop" -> listOf("otro" to "Otro drop", "subida" to "Subida más larga", "calla" to "Sin mi voz aquí")
        "estribillo" -> listOf("otro" to "Otra variante", "subida" to "Subida antes", "calla" to "Sin mi voz aquí")
        "subida" -> listOf("subida" to "Más larga", "calla" to "Sin mi voz aquí")
        "respiro" -> listOf("respiro" to "Que respire más", "calla" to "Sin mi voz aquí")
        "ritmo", "estrofa", "puente" -> listOf("otro" to "Otra variante", "respiro" to "Un respiro aquí", "calla" to "Sin mi voz aquí")
        else -> listOf("calla" to "Sin mi voz aquí")
    }
    /**
     * 8.3 · Nova te recomienda (paso 2 de «Crear un remix»): al elegir tus canciones, las escucha (o usa lo que ya sabe de
     * ellas) y dice el género y el estilo que mejor les van —como «Que lo haga Nova», pero sin repetir por tus remix de antes—,
     * con el porqué. Con un toque, se usa. Tú decides.
     */
    class Recom(val perso: String, val style: String, val porque: String)
    var recom by mutableStateOf<Recom?>(null); private set
    @Volatile private var recomIds = ""
    fun recomienda() {
        val ids = picked.toList(); val k = ids.joinToString(",")
        if (k == recomIds) return
        recomIds = k; recom = null
        if (ids.isEmpty()) return
        Thread({
            try {
                val songs = ids.mapNotNull { id -> try { hear(id) { } } catch (e: Throwable) { null } }
                if (songs.isEmpty() || recomIds != k) return@Thread
                val etiquetas = ids.mapNotNull { Lib.byId(it)?.genre?.takeIf { x -> x.isNotBlank() } }.joinToString(" · ")
                val pista = NovaQC.pistaGenero(etiquetas)
                val g = NovaQC.eligeGenero(songs, -1, emptyList(), pista)
                if (g < 0 || g >= NovaRemix.PNAME.size) return@Thread
                val st = NovaRemix.SNAME[estiloDe(g)]
                val bpm = songs.map { it.bpm }.filter { it > 0 }.let { if (it.isEmpty()) 0.0 else it.sorted()[it.size / 2] }
                val porque = (if (pista != -1 && NovaRemix.latino(g) || g == NovaRemix.DEMBOW && pista != -1) "por su género (${etiquetas.take(40)})" else "")
                    .let { x -> if (bpm > 0) (if (x.isEmpty()) "" else "$x y ") + "porque van a unos ${Math.round(bpm)} BPM" else x }
                main.post { if (recomIds == k) recom = Recom(NovaRemix.PNAME[g], st, porque) }
            } catch (e: Throwable) { }
        }, "nova-recomienda").apply { isDaemon = true; start() }
    }
    fun usaRecom() { val r = recom ?: return; pickStyle(r.style); pickPerso(r.perso); pickBanda(true); Nativo.haptic(longArrayOf(0, 6)) }
    private fun estiloDe(g: Int): Int = when (g) { NovaRemix.TECHNO, NovaRemix.MELODIC, NovaRemix.INDUSTRIAL -> NovaRemix.ELECTRO; NovaRemix.DEEP, NovaRemix.AMBIENT -> NovaRemix.CHILL; NovaRemix.DEMBOW -> NovaRemix.REGUETON; else -> NovaRemix.FIESTA }
    // (los géneros de tus últimos remix hechos por ella sola: para no repetir)
    private fun generosAuto(): List<Int> = Prefs.str("rxGenAuto", "").split(',').mapNotNull { it.toIntOrNull() }.takeLast(3)
    private fun guardaGeneroAuto(g: Int) { Prefs.set("rxGenAuto", (generosAuto() + g).takeLast(3).joinToString(",")) }
    // (8.2 beta 5 · las entradas de tus últimos remix: para no empezar siempre igual)
    private fun entradasRecientes(): IntArray = Prefs.str("rxEntradas", "").split(',').mapNotNull { it.toIntOrNull() }.takeLast(2).toIntArray()
    private fun guardaEntrada(e: Int) { if (e >= 0) Prefs.set("rxEntradas", (entradasRecientes().toList() + e).takeLast(2).joinToString(",")) }

    /** Las que te propone Nova (por tu gusto: lo que escuchas, tus favoritas y los estilos que le dijiste), en su hilo. */
    private fun proponer() {
        Thread({
            val ids = try {
                val pool = synchronized(Lib) { Lib.tracks.toList() }.filter { usable(it) }
                val gu = Cerebro.gusto(pool)
                if (gu.n < 1) emptyList() else pool.filter { !Biblio.liked(it) }.sortedByDescending { gu.of(it) }.take(6).map { it.id }
            } catch (e: Throwable) { emptyList() }
            main.post { propone.clear(); propone.addAll(ids) }
        }, "orbita-propone").start()
    }

    /**
     * 8.2 beta 4 · «Que lo haga Nova»: con las elegidas (basta una) y lo que le digas (o nada), Nova lo hace todo sola:
     * entiende lo que pides, escucha, elige el género si no se lo dices (siempre con su banda), diseña tres versiones, las
     * prueba y se queda con la mejor. Mientras, te enseña lo que entiende de cada canción y la línea del remix.
     */
    fun autonomo(f: String) {
        if (busy) return
        // (8.2 beta 5 · del todo sola: sin canciones elegidas, las elige ella —las que te propone por tu gusto, tus favoritas o, si
        // no, unas de tu biblioteca—, tres si hay; las ves elegidas arriba)
        if (picked.isEmpty()) {
            val pool = Biblio.visible().filter { usable(it) }
            val rnd = kotlin.random.Random(System.currentTimeMillis())
            val pref = (propone.mapNotNull { id -> pool.firstOrNull { it.id == id } } + pool.filter { Biblio.liked(it) }.shuffled(rnd)).distinctBy { it.id }
            // (solo las que tienen su archivo ya: una pista demo que aún se está preparando, no)
            val elegidas = (pref.take(6).shuffled(rnd) + pool.shuffled(rnd)).distinctBy { it.id }.asSequence().filter { Lib.src(it) != null }.take(MIN).toList().let { if (it.size < MIN) it.take(1) else it }
            if (elegidas.isEmpty()) { Nativo.toast("Aún no tienes canciones para un remix"); return }
            picked.addAll(elegidas.map { it.id })
            Nativo.note("remix: el productor elige las canciones: ${elegidas.joinToString(" · ") { it.title }}")
        }
        frase = f.trim().take(200)
        val q = NovaRemix.Pide.de(frase)
        ponPide(frase)
        start(0L, cab = false, otra = false, usar = null, elige = q.perso < 0, nova = true)
    }

    /**
     * 8.2 beta 4 · El proyecto de un remix: con qué canciones, cómo (sus opciones), su semilla, cómo se hizo («qc»: la versión
     * elegida, con sus pruebas en corto; «solo»: sin ellas) y lo que has retocado por secciones, en orden. Con eso se rehace
     * igual y se le cambia una sección sin tocar lo demás. Se guarda junto al remix: nova-proyectos/<id del remix>.json.
     */
    class Proyecto(val ids: List<String>, val op: NovaRemix.Opts, val seed: Long, val modo: String, val retoques: List<Retoque>, val qc: String, val rev: String,
                   val titulo: String, val habla: String, val names: Boolean, val voz: String, val auto: Boolean)
    class Retoque(val j0: Int, val j1: Int, val que: String, val dicho: String)
    /** El proyecto del remix que tienes delante (null si no tiene: los de antes de la 8.2 beta 4 o los del Estudio). */
    @Volatile var proyecto: Proyecto? = null
    private fun proyDir(): File = File(Store.root.parentFile, "nova-proyectos").also { it.mkdirs() }
    private fun proyFile(id: String): File = File(proyDir(), id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")
    /** (8.4 beta 8 · para la copia de seguridad) el archivo del proyecto de un remix */
    internal fun proyArchivo(id: String): File = proyFile(id)
    fun tieneProyecto(id: String): Boolean = try { proyFile(id).exists() } catch (e: Throwable) { false }
    private fun opJson(o: NovaRemix.Opts): org.json.JSONObject = org.json.JSONObject().put("perSong", o.perSong).put("style", o.style).put("keyShift", o.keyShift).put("stems", o.stems)
        .put("novaFx", o.novaFx).put("novaSynth", o.novaSynth).put("perso", o.perso).put("melodico", o.melodico).put("voz", o.voz).put("arreglos", o.arreglos)
        .put("pistas", o.pistas).put("master", o.master).put("masterLufs", o.masterLufs).put("minutos", o.minutos).put("banda", o.banda).put("convierte", o.convierte)
        .put("entrada", o.entrada).put("fxv", o.fxv).put("mv", o.mv)
    private fun opDe(j: org.json.JSONObject): NovaRemix.Opts = NovaRemix.Opts().also { o ->
        o.perSong = j.optDouble("perSong", 60.0); o.style = j.optInt("style", NovaRemix.FIESTA); o.keyShift = j.optBoolean("keyShift", true); o.stems = j.optBoolean("stems")
        o.novaFx = j.optBoolean("novaFx", true); o.novaSynth = j.optBoolean("novaSynth", true); o.perso = j.optInt("perso", -1); o.melodico = j.optBoolean("melodico"); o.voz = j.optInt("voz", -1)
        o.arreglos = j.optBoolean("arreglos", true); o.pistas = j.optBoolean("pistas"); o.master = j.optBoolean("master", true); o.masterLufs = j.optDouble("masterLufs", -14.0)
        o.minutos = j.optDouble("minutos", 0.0); o.banda = j.optBoolean("banda", true); o.convierte = j.optBoolean("convierte")
        // (8.2 beta 5 · su entrada; los de antes de la 8.2 beta 5 entraban con el bombo: así, al retocarlos, empiezan igual)
        o.entrada = j.optInt("entrada", NovaBanda.E_BOMBO)
        // (8.2 beta 7 · su repertorio de efectos; los de antes, con el suyo: así, al retocarlos, suenan igual)
        o.fxv = j.optInt("fxv", 0)
        o.mv = j.optInt("mv", 0)
    }
    private fun guardaProyecto(id: String, p: Proyecto) {
        try {
            val rt = org.json.JSONArray(); for (r in p.retoques) rt.put(org.json.JSONObject().put("j0", r.j0).put("j1", r.j1).put("que", r.que).put("dicho", r.dicho))
            val j = org.json.JSONObject().put("v", 1).put("id", id).put("ids", org.json.JSONArray(p.ids)).put("op", opJson(p.op)).put("seed", p.seed).put("modo", p.modo)
                .put("retoques", rt).put("qc", p.qc).put("rev", p.rev).put("titulo", p.titulo).put("habla", p.habla).put("names", p.names).put("voz", p.voz).put("auto", p.auto)
            val f = proyFile(id); val tmp = File(f.path + ".tmp"); tmp.writeText(j.toString()); if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            // (los 60 últimos)
            val fs = proyDir().listFiles()?.filter { it.name.endsWith(".json") } ?: return
            if (fs.size > 60) fs.sortedBy { it.lastModified() }.take(fs.size - 60).forEach { it.delete() }
        } catch (e: Throwable) { Nativo.note("remix: el proyecto no se guarda: ${e.message}") }
    }
    private fun leeProyecto(id: String): Proyecto? = try {
        val j = org.json.JSONObject(proyFile(id).readText())
        val ids = j.getJSONArray("ids").let { a -> (0 until a.length()).map { a.getString(it) } }
        val rt = j.optJSONArray("retoques")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Retoque(it.optInt("j0"), it.optInt("j1"), it.optString("que"), it.optString("dicho")) } } ?: emptyList()
        Proyecto(ids, opDe(j.getJSONObject("op")), j.optLong("seed"), j.optString("modo", "qc"), rt, j.optString("qc"), j.optString("rev"), j.optString("titulo"),
            j.optString("habla", "mucho"), j.optBoolean("names", true), j.optString("voz", "auto"), j.optBoolean("auto"))
    } catch (e: Throwable) { null }

    /** Abre el proyecto de un remix (desde su menú ⋮): su línea, su ficha y lo que puedes retocar. */
    fun abreProyecto(id: String) {
        if (busy) { open(); return }
        val pj = leeProyecto(id)
        if (pj == null || Lib.byId(id) == null) { Nativo.toast("Este remix no tiene proyecto: es de antes de la 8.2 beta 4", 3200); return }
        loadOpts()
        err = ""; warn = emptyList(); picked.clear(); picked.addAll(pj.ids.filter { Lib.byId(it) != null }.take(MAX))
        result = id; qc = pj.qc; rev = pj.rev; proyecto = pj; linea = pj.qc; lastPlan = null; lastMash = null; segunda = null; lastIds = pj.ids
        conv = if (pj.op.convierte || (pj.ids.size == 1 && pj.op.perso >= 0)) NovaRemix.PTITULO.getOrNull(pj.op.perso) ?: "" else ""
        paso = 3; retoque = -1; retocado = ""; antesId = ""; auto = pj.auto; entiende.clear()
        // (los botones, como se hizo: para «Otra versión»; no se guardan: al volver a abrir la ventana, vuelven los tuyos)
        perso = (NovaRemix.PNAME.getOrNull(pj.op.perso) ?: "").takeIf { d -> PERSOS.any { it.first == d } } ?: ""
        style = (NovaRemix.SNAME.getOrNull(pj.op.style) ?: "").takeIf { d -> STYLES.any { it.first == d } } ?: style
        banda = pj.op.banda; durDe(pj.op.minutos.roundToInt().toString())?.let { dur = it }; names = pj.names; habla = pj.habla; vozRx = pj.voz; pide = ""
        Toque.tick(); Ventanas.open("remix")
    }

    /** 8.2 beta 4 · Retocar la sección k del remix que tienes delante (que: otro · subida · respiro · calla): Nova lo rehace con ese cambio, sin tocar lo demás. */
    fun retoca(k: Int, que: String) {
        if (busy) return
        val pj = proyecto ?: run { Nativo.toast("Este remix no se puede retocar por secciones", 3000); return }
        val s = secciones().getOrNull(k) ?: return
        if (opcionesDe(s.k).none { it.first == que }) return
        start(pj.seed, cab = false, otra = false, usar = null, rt = pj, nuevo = Retoque(s.j0, s.j1, que, ""))
    }

    /** Lo que durará, más o menos (minutos), con n canciones. */
    // lo ya escuchado (para «otra versión» y para no volver a escuchar las mismas): el análisis tal cual salió
    private val heard = LinkedHashMap<String, NovaRemix.Song>()
    var lastIds: List<String> = emptyList(); private set
    var lastSeed = 0L; private set
    /** (7.0 beta 2) el plan del último remix: para retocarlo en la Cabina */
    var lastPlan: NovaRemix.Plan? = null; private set
    /**
     * (8.2 beta 3) Nova QC: de las tres versiones del último remix, la segunda (ya mirada, corregida y probada en corto),
     * con lo que hace falta para hacerla: «Otra versión» la da sin rehacer nada (si siguen las mismas canciones y opciones).
     */
    private class Segunda(val ids: List<String>, val firma: String, val plan: NovaRemix.Plan, val base: List<NovaRemix.Song>, val op: NovaRemix.Opts, val prod: NovaQC.Produccion)
    @Volatile private var segunda: Segunda? = null
    /** Lo que cambia el plan (si cambia, la segunda ya no vale). */
    private fun firmaOpts(): String = "${minutos()}|${styleIdx()}|${persoIdx()}|$banda|$pide|${Voces.usable()}|${Pistas.usable()}"
    /** Si «Otra versión» dará la segunda de las tres que probó. */
    fun haySegunda(): Boolean = segunda?.let { it.ids == lastIds && it.firma == firmaOpts() } == true
    val picked = mutableStateListOf<String>()
    var query by mutableStateOf("")
    var busy by mutableStateOf(false)
    /** (8.2 beta 2) el género al que se está convirtiendo una canción entera («» si es un remix de varias) */
    var conv by mutableStateOf("")
    var step by mutableStateOf("")
    var prog by mutableFloatStateOf(0f)
    var result by mutableStateOf("")
    var warn by mutableStateOf<List<String>>(emptyList())
    var err by mutableStateOf("")
    /** (8.0) la revisión de Nova del último remix (JSON de NovaRemix.Renderer.revision) y su partitura */
    var rev by mutableStateOf("")
    /** (8.2) Nova QC: lo técnico del último remix, medido (JSON de NovaRemix.Renderer.qc) */
    var qc by mutableStateOf("")
    @Volatile var partitura = ""
    // (para las pruebas y el diagnóstico)
    @Volatile var info = ""; @Volatile var ms = 0L; @Volatile var voices = ""; @Volatile var coverErr = ""
    /** 8.2 · los estilos de voz que ha usado Nova en el último remix (para la información y las pruebas) */
    @Volatile var vozEstilos = ""
    @Volatile private var stop = false
    @Volatile private var sep: AutoCloseable? = null
    private val main = Handler(Looper.getMainLooper())
    // (8.0 fase 7) el último remix en crudo (sin mastering) y lo que decidió Nova: para guardarlo en WAV o FLAC
    private class Ultimo(val crudo: File, val aj: NovaMaster.Ajuste, val title: String, val id: String, val frames: Long)
    @Volatile private var ultimo: Ultimo? = null
    var expState by mutableStateOf("")          // "" · "haciendo" · "listo" · "error"
    var expFmt by mutableStateOf("")
    var expProg by mutableFloatStateOf(0f)
    var expDonde by mutableStateOf("")
    @Volatile private var expFile: File? = null
    @Volatile private var expStop = false
    @Volatile var masterMs = 0L

    /** Las que pueden ir en un remix: las tuyas de 15 s a 12 min (no las de internet ni los remix ya hechos). */
    fun usable(t: Track): Boolean = !t.net && t.kind != "yt" && !t.srcKey.startsWith("remix|") && (t.duration <= 0 || t.duration in 15.0..720.0)

    /** Abrir la ventana (con una canción ya elegida, si se dice). */
    fun open(withId: String? = null, nova: Boolean = false) {
        if (!busy) loadOpts()
        if (!busy && result.isNotEmpty()) { result = ""; picked.clear(); warn = emptyList(); antesId = "" }
        err = ""
        // (8.2 beta 4 · empieza por el paso 1; desde «Que lo haga Nova» del menú ⋮, con su panel delante)
        if (!busy) { paso = 1; retoque = -1; retocado = ""; novaFoco = nova; if (nova) { frase = ""; picked.clear() }; proponer() }
        if (!busy && withId != null && withId !in picked && picked.size < (if (mashup) 2 else MAX)) Lib.byId(withId)?.let { if (usable(it)) picked.add(withId) }
        // (8.0 fase 7) el crudo de un remix de antes de cerrar la app ya no sirve: fuera (puede ocupar cientos de MB)
        if (!busy && ultimo == null && expState != "haciendo") try { Nativo.act?.cacheDir?.listFiles()?.forEach { if (it.name.startsWith("remix-crudo")) it.delete() } } catch (ignored: Throwable) { }
        Toque.tick(); Ventanas.open("remix")
    }
    fun toggle(id: String) {
        if (busy) return
        if (id in picked) picked.remove(id)
        else if (mashup && picked.size >= 2) { Nativo.toast("Un mashup es de dos: la voz de una y la música de otra. Quita una para cambiarla"); return }
        else if (mezcla && picked.size >= MEZ_MAX) { Nativo.toast("Como mucho $MEZ_MAX canciones en una mezcla de DJ: pocas, pero bien unidas"); return }
        else if (picked.size >= MAX) { Nativo.toast("Como mucho $MAX canciones en un remix"); return }
        else picked.add(id)
        Nativo.haptic(longArrayOf(0, 6))
    }
    // ---------------------------------------------------------------- 8.4 · la mezcla de DJ
    /** 8.4 · Qué se crea: un remix («remix») o una mezcla de DJ («mezcla»: de 2 a 5 canciones casi enteras, unidas como un DJ). */
    var modo by mutableStateOf("remix")
    val mezcla: Boolean get() = modo == "mezcla"
    const val MEZ_MIN = 2
    val MEZ_MAX = NovaRemix.MEZ_MAX
    val MODOS = listOf("remix" to "Remix", "mezcla" to "Mezcla de DJ", "mashup" to "Mashup")
    /** 8.4 beta 6 · el mashup: la voz de una (la 1.ª elegida) sobre la música de otra (la 2.ª). */
    val mashup: Boolean get() = modo == "mashup"
    fun pickModo(m: String) {
        if (busy) return
        modo = if (m == "mezcla" || m == "mashup") m else "remix"; Prefs.set("rxModo", modo)
        if (mezcla) { while (picked.size > MEZ_MAX) picked.removeAt(picked.size - 1); paso = 1 }
        if (mashup) { while (picked.size > 2) picked.removeAt(picked.size - 1); paso = 1 }
        err = ""; Toque.tick()
    }
    /** 8.4 · Cómo encaja b después de a: 2 muy bien · 1 encaja · 0 paso difícil · -1 sin medir; y por qué, en palabras. */
    class Encaje(val nivel: Int, val porque: String, val dificil: String = "Paso difícil") {
        val nombre: String get() = when (nivel) { 2 -> "Encaja muy bien"; 1 -> "Encaja"; 0 -> dificil; else -> "Sin medir" }
    }
    fun encaje(a: Track, b: Track): Encaje {
        val x = Analizador.get(a); val y = Analizador.get(b)
        if (x == null || y == null) return Encaje(-1, if (Analizador.busy(b.id) || Analizador.busy(a.id)) "midiéndola…" else "aún no la he medido")
        if (x.bpm <= 0 || y.bpm <= 0 || x.conf < 1.5 || y.conf < 1.5) return Encaje(0, "su ritmo no está claro: ${Nova.name()} hará un cambio en el drop")
        var r = y.bpm / x.bpm
        while (r > 1.45) r /= 2
        while (r < 0.69) r *= 2
        val dev = abs(ln(r))
        val ka = Mezcla.anaKey(x); val kb = Mezcla.anaKey(y)
        val kc = Mezcla.keyCompat(ka, kb)
        // (8.4 beta 2 · Nova puede subir o bajar la nueva medio tono, y cambiar el ritmo poco a poco hasta un 20 %)
        fun sh(k: Int, d: Int): Int = if (k < 0) k else if (k < 12) (k + d + 12) % 12 else 12 + ((k % 12) + d + 12) % 12
        val kcT = if (kc >= 0.85 || ka < 0 || kb < 0) kc else maxOf(kc, 0.95 * maxOf(Mezcla.keyCompat(ka, sh(kb, 1)), Mezcla.keyCompat(ka, sh(kb, -1))))
        val rampa = ln(1.20)
        val ritmo = when { dev <= 0.03 -> "mismo ritmo"; dev <= 0.08 -> "ritmo parecido"; dev <= rampa -> "${Nova.name()} irá cambiando el ritmo poco a poco"; r > 1 -> "mucho más rápida"; else -> "mucho más lenta" }
        val tono = when { kc >= 1.0 -> "mismo tono"; kc >= 0.85 -> "tono vecino"; kcT >= 0.8 -> "ajustada medio tono"; kc >= 0.5 -> ""; else -> "tonos que chocan" }
        val y2 = listOf(ritmo, tono).filter { it.isNotEmpty() }.joinToString(" y ")
        return when {
            dev <= 0.04 && kc >= 0.85 -> Encaje(2, y2)
            dev <= rampa && kcT >= 0.5 -> Encaje(1, y2)
            dev > rampa -> Encaje(0, "$ritmo: entrará tras un eco, con su intro")
            else -> Encaje(0, "$tono: ${Nova.name()} usará un cambio en el drop")
        }
    }
    /** 8.4 · (para que se vuelva a dibujar al acabar de medir una) */
    var medidas by mutableStateOf(0)
    /** 8.4 · Mide en segundo plano las que aún no tienen su análisis (pocas cada vez). */
    fun mide(ts: List<Track>) { for (t in ts.take(24)) if (Analizador.get(t) == null && !Analizador.busy(t.id)) Analizador.schedule(t) { medidas++ } }
    /** 8.4 · Las que mejor encajan después de la última elegida (de 2 a 4; ninguna si aún no hay ninguna elegida). */
    fun recomiendaMez(cands: List<Track>): List<Pair<Track, Encaje>> {
        val ref = picked.lastOrNull()?.let { Lib.byId(it) } ?: return emptyList()
        if (picked.size >= MEZ_MAX) return emptyList()
        return cands.asSequence().filter { it.id !in picked }.map { it to encaje(ref, it) }.filter { it.second.nivel >= 1 }
            .sortedByDescending { it.second.nivel }.take(4).toList()
    }
    /** 8.4 · El truco del paso i de una mezcla, en palabras. */
    fun trucoMez(pl: NovaRemix.Plan, i: Int): String {
        val tr = pl.trans.getOrNull(i) ?: return ""
        val x = pl.xBars.getOrNull(i) ?: 0
        val rampa = tr == 0 && i + 1 < pl.order.size && pl.order[i].tc > 0 && pl.order[i + 1].tc > 0 && abs(ln(pl.order[i + 1].tc / pl.order[i].tc)) > 0.004
        val nom = when (tr) {
            NovaRemix.CORTES -> "cortes alternos"
            NovaRemix.DROP -> if (x >= 2) "salida con eco y la nueva entra con su intro (cambian mucho de ritmo)" else "cambio en el drop"
            0 -> if (rampa) "fundido cambiando el ritmo poco a poco" else "fundido con los graves cambiados"
            else -> NovaRemix.TNAME.getOrNull(tr) ?: ""
        }
        val cmp = if (tr == NovaRemix.DROP || x <= 0) "" else " de $x compases"
        val voz = if (pl.vz.getOrNull(i) == 1) ", sin la voz de la que se va" else ""
        val sube = pl.order.getOrNull(i + 1)?.shift ?: 0
        val tono = if (sube > 0) ", con la nueva medio tono más aguda" else if (sube < 0) ", con la nueva medio tono más grave" else ""
        return nom + cmp + voz + tono
    }
    /** 8.4 · Hacer la mezcla de DJ (en su hilo): escuchar cada una, planear (NovaRemix.mezcla), mezclar, masterizar y guardar. */
    fun startMezcla(seed: Long = 0L) {
        if (busy) return
        if (expState == "haciendo") { Nativo.toast("Espera a que acabe de guardarse lo de antes", 3200); return }
        val ids = picked.toList()
        if (ids.size < MEZ_MIN) { Nativo.toast("Elige al menos $MEZ_MIN canciones"); return }
        val act = Nativo.act ?: return
        busy = true; stop = false; err = ""; result = ""; warn = emptyList(); step = "Empezando…"; prog = 0f; rev = ""; qc = ""
        conv = ""; linea = ""; rprog = 0f; entiende.clear(); retoque = -1; retocado = ""; paso = 3; auto = false; proyecto = null
        Previa.para()
        olvidaCrudo(act)
        Toque.tick()
        val op = NovaRemix.Opts().also { it.seed = seed; it.stems = Voces.usable(); it.pistas = Pistas.usable(); it.style = NovaRemix.FIESTA }
        val th = Thread({
            val t0 = System.currentTimeMillis()
            var tmp: File? = null
            var crudoTmp: File? = null
            try {
                val songs = ArrayList<NovaRemix.Song>()
                for ((i, id) in ids.withIndex()) {
                    if (stop) throw InterruptedException()
                    val an = hear(id) { title -> set("Escuchando «$title» (${i + 1} de ${ids.size})", 0.02f + 0.33f * i / ids.size) } ?: continue
                    songs.add(an)
                    val dice = "«" + an.title.trim().let { x -> if (x.length > 34) x.take(33).trimEnd() + "…" else x } + "»: " + try { an.entiende() } catch (e: Throwable) { "" }
                    main.post { if (entiende.size < 15) entiende.add(dice) }
                }
                if (songs.size < MEZ_MIN) throw IllegalStateException("Hacen falta al menos $MEZ_MIN canciones que se puedan leer")
                set("Buscando el orden y el mejor momento de cada paso", 0.37f)
                var plan = NovaRemix.mezcla(songs.map { it.copy() }, op)
                // (8.4 beta 2 · si algún paso va por pistas y el separador de pistas no se abre: sin pistas)
                var sp4: NovaStems? = null
                if (NovaRemix.sepNeed(plan) and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0) {
                    set("Preparando el separador de pistas", 0.41f)
                    sp4 = Pistas.separator()
                    if (sp4 == null) { op.pistas = false; plan = NovaRemix.mezcla(songs.map { it.copy() }, op) }
                }
                // (si algún paso quita la voz de la que se va y el separador no se abre: sin quitarla)
                var spv: NovaVoces? = null
                if (sp4 == null && NovaRemix.sepNeed(plan) and NovaRemix.P_VOZ != 0) {
                    set("Preparando el separador de voces", 0.42f)
                    spv = Voces.separator()
                    if (spv == null) { op.stems = false; plan = NovaRemix.mezcla(songs.map { it.copy() }, op) }
                }
                val spx: NovaRemix.Separator? = sp4 ?: spv
                sep = sp4 ?: spv
                val pasos = plan.trans.joinToString(", ") { NovaRemix.TNAME.getOrNull(it) ?: "?" }
                main.post { entiende.add("Pasos: $pasos") }
                val r = NovaRemix.Renderer(plan, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, NovaRemix.Voices()).sep(spx)
                info = plan.info(); partitura = plan.partitura()
                val out = File(act.cacheDir, "mezcla-${System.currentTimeMillis()}.m4a"); tmp = out
                val crudo = File(act.cacheDir, "remix-crudo-${System.currentTimeMillis()}.pcm")
                val needBytes = (r.total + NovaRemix.SR * 4L) * 4L
                val master = plan.master && act.cacheDir.usableSpace > needBytes + 300L * 1024 * 1024
                var rv: String
                var aj: NovaMaster.Ajuste? = null
                val what = if (sp4 != null) "Mezclando y separando pistas" else if (spv != null) "Mezclando y separando voces" else "Mezclando como una DJ"
                if (master) {
                    crudoTmp = crudo
                    r.crudo = true
                    val antes = NovaMaster.Mide(false)
                    // (8.4 beta 4 · y suena mientras se hace, en cuanto va lo bastante por delante)
                    Previa.prepara(crudo, r.total, true)
                    try {
                        NovaMaster.Escritor(crudo).use { w ->
                            val buf = FloatArray(4096 * 2); var lastP = -1
                            while (true) {
                                if (stop) throw InterruptedException()
                                val k = r.read(buf, 4096); if (k < 0) break
                                antes.push(buf, k); w.write(buf, k)
                                Previa.avance(w.frames, antes, plan.masterLufs)
                                val pr = (r.progress() * 100).toInt(); if (pr != lastP) { lastP = pr; set("$what · $pr %", 0.45f + 0.4f * r.progress().toFloat(), r.progress().toFloat()) }
                            }
                        }
                    } finally { r.close() }
                    Previa.fin()
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    set("${Nova.djName()} la escucha entera", 0.86f)
                    val tm = System.currentTimeMillis()
                    val a = try { NovaMaster.decide(antes, r.tramos(), plan.masterLufs, -1.0) } catch (e: Throwable) { Nativo.note("mezcla: mastering, decidir: $e"); NovaMaster.simple(antes, plan.masterLufs, -1.0) }
                    NovaMaster.ajusta(crudo, a, NovaMaster.Para { stop }, NovaMaster.Avance { f -> set("Revisándola entera · ${(f * 100).roundToInt()} %", 0.86f + 0.05f * f.toFloat()) })
                    val despues = NovaMaster.Mide(true)
                    NovaMaster.Toca(crudo, a, despues).use { src -> encode(src, { src.progress() }, out) { f -> set("Masterizándola · ${(f * 100).roundToInt()} %", 0.91f + 0.06f * f) } }
                    masterMs = System.currentTimeMillis() - tm
                    rv = try { NovaMaster.informe(a, despues, NovaRemix.revisaPartitura(plan)) } catch (e: Throwable) { "" }
                    aj = a
                } else {
                    try { encode(NovaMaster.Fuente { b, m -> r.read(b, m) }, { r.progress() }, out) { f -> set("$what · ${(f * 100).roundToInt()} %", 0.45f + 0.5f * f, f) } } finally { r.close() }
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    rv = try { r.revision() } catch (e: Throwable) { "" }
                }
                set("Guardándola en tu biblioteca", 0.97f)
                val title = ("Mezcla de ${Nova.djName()} · " + plan.order.joinToString(" × ") { s -> s.title.trim().let { x -> if (x.length > 22) x.take(21).trimEnd() + "…" else x } }).take(if (seed != 0L) 104 else 120) + (if (seed != 0L) " (otra versión)" else "")
                val id = addTrack(act, out, title, plan, r.total / NovaRemix.SR.toDouble())
                tmp = null
                if (aj != null) { ultimo = Ultimo(crudo, aj, title, id, r.total); crudoTmp = null }
                ms = System.currentTimeMillis() - t0
                Nativo.note("mezcla: ${plan.order.size} canciones · pasos $pasos · ${ms / 1000} s · $info · revisión $rv")
                main.post {
                    // (8.4 beta 4 · si la estabas escuchando mientras se hacía, sigue la buena —ya masterizada— desde ahí)
                    if (Previa.activa()) { val en = Previa.segundos(); val sonaba = Previa.estado != "pausa"; Previa.para(); if (sonaba) Player.playQueue(listOf(id), at = en) }
                    else Previa.para()
                    rev = rv; qc = ""
                    busy = false; result = id; warn = plan.warn.toList(); step = ""; prog = 1f; lastIds = ids; lastSeed = plan.seed; lastPlan = plan; lastMash = null; segunda = null
                    rprog = 1f
                    Nativo.libraryChanged()
                    Nativo.toast("Tu mezcla está lista: ya está en tu biblioteca", 4200)
                    try { Nova.bubble("¡Mezcla lista! ${plan.order.size} canciones, cada paso con su truco. Dale al play.") } catch (ignored: Throwable) { }
                    Ver.bump()
                }
            } catch (e: InterruptedException) {
                main.post { Previa.para(); busy = false; step = ""; prog = 0f; paso = 1; Nativo.toast("Mezcla parada") }
            } catch (e: Throwable) {
                Nativo.note("mezcla: ${e.javaClass.simpleName}: ${e.message}")
                main.post { Previa.para(); busy = false; step = ""; prog = 0f; paso = 1; err = e.message ?: "No he podido hacer la mezcla" }
            } finally {
                tmp?.delete()
                crudoTmp?.delete(); crudoTmp = null
                sep?.let { try { it.close() } catch (ignored: Throwable) { } }; sep = null
            }
        }, "orbita-mezcla")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    // ---------------------------------------------------------------- 8.4 beta 6 · el mashup
    /** 8.4 beta 6 · el plan del último mashup (null si lo último no fue un mashup). */
    var lastMash: NovaMashup.Plan? = null; private set
    @Volatile var mashSepMs = 0L; @Volatile var mashCache = 0
    /** 8.4 beta 6 · Cómo encaja la voz de [voz] sobre la música de [mus]: con su ritmo y su tono (los dos, medidos). */
    fun encajeMash(voz: Track, mus: Track): Encaje {
        val x = Analizador.get(voz); val y = Analizador.get(mus)
        if (x == null || y == null) return Encaje(-1, if (Analizador.busy(voz.id) || Analizador.busy(mus.id)) "midiéndola…" else "aún no la he medido")
        if (x.bpm <= 0 || y.bpm <= 0 || x.conf < 1.5 || y.conf < 1.5) return Encaje(0, "su ritmo no está claro", "Difícil")
        val r = NovaMashup.ratio(x.bpm, y.bpm)
        val ka = Mezcla.anaKey(x); val kb = Mezcla.anaKey(y)
        val sm = NovaMashup.mejorTono(ka, kb, r)
        val kc = if (ka < 0 || kb < 0) 0.5 else NovaRemix.keyCompat(NovaRemix.shiftKey(ka, sm), kb)
        val nv = NovaMashup.nivel(r, kc)
        val pc = ((r - 1) * 100).roundToInt()
        val ritmo = if (abs(ln(r)) > ln(1 + NovaMashup.RITMO_MAX)) "ritmos muy distintos" else if (abs(pc) <= 2) "mismo ritmo" else "la voz, un ${abs(pc)} % más ${if (pc > 0) "rápida" else "lenta"}"
        val tono = if (ka < 0 || kb < 0) "" else if (sm == 0) (if (kc >= 1.0) "mismo tono" else if (kc >= 0.85) "tonos vecinos" else if (kc >= 0.5) "" else "tonos que chocan")
            else if (kc >= 0.85) "${abs(sm)} ${if (abs(sm) == 1) "semitono" else "semitonos"} más ${if (sm > 0) "aguda" else "grave"}" else "tonos que chocan"
        return Encaje(nv, listOf(ritmo, tono).filter { it.isNotEmpty() }.joinToString(" y "), "Difícil")
    }
    /** 8.4 beta 6 · Las que mejor llevan la voz de la primera elegida (de 2 a 4; ninguna si no hay una elegida o ya hay dos). */
    fun recomiendaMash(cands: List<Track>): List<Pair<Track, Encaje>> {
        if (picked.size != 1) return emptyList()
        val ref = Lib.byId(picked[0]) ?: return emptyList()
        return cands.asSequence().filter { it.id !in picked }.map { it to encajeMash(ref, it) }.filter { it.second.nivel >= 1 }
            .sortedByDescending { it.second.nivel }.take(4).toList()
    }
    /** 8.4 beta 6 · Cambiar los papeles: la voz de la otra sobre la música de la una. */
    fun swapMash() { if (busy || picked.size != 2) return; val a = picked[0]; picked[0] = picked[1]; picked[1] = a; Toque.tick() }

    /**
     * 8.4 beta 6 · Hacer el mashup (en su hilo): separar las dos (las que ya cantaste en karaoke, al momento), escucharlas,
     * planear (NovaMashup.planea: ritmo, tono y el compás de entrada), mezclar, masterizar y guardar. Suena mientras se hace.
     */
    fun startMashup() {
        if (busy) return
        if (expState == "haciendo") { Nativo.toast("Espera a que acabe de guardarse lo de antes", 3200); return }
        val ids = picked.toList()
        if (ids.size != 2) { Nativo.toast("Elige dos: la de la voz y la de la música"); return }
        if (!Voces.ready()) { err = "Para el mashup, ${Nova.name()} necesita su separador de voces (el mismo del karaoke). Descárgalo arriba."; return }
        val act = Nativo.act ?: return
        busy = true; stop = false; err = ""; result = ""; warn = emptyList(); step = "Empezando…"; prog = 0f; rev = ""; qc = ""
        conv = ""; linea = ""; rprog = 0f; entiende.clear(); retoque = -1; retocado = ""; paso = 3; auto = false; proyecto = null
        Previa.para()
        olvidaCrudo(act)
        Toque.tick()
        val th = Thread({
            val t0 = System.currentTimeMillis()
            var tmp: File? = null
            var crudoTmp: File? = null
            try {
                val ts = ids.map { Lib.byId(it) ?: throw IllegalStateException("Esa canción ya no está en tu biblioteca") }
                val srcs = ts.map { Lib.src(it) ?: throw IllegalStateException("No encuentro el archivo de «${it.title}»") }
                // 1 · separar la voz y la música de cada una
                val sep = ArrayList<Karaoke.Separada>()
                var cache = 0
                val ts0 = System.currentTimeMillis()
                for (i in 0..1) {
                    if (stop) throw InterruptedException()
                    val tt = ts[i]
                    val nom = tt.title.trim().let { x -> if (x.length > 30) x.take(29).trimEnd() + "…" else x }
                    set("Separando la voz y la música de «$nom»", 0.02f + 0.3f * i)
                    val t1 = System.currentTimeMillis()
                    val s = Karaoke.separada(tt, srcs[i]) { f -> set("Separando la voz y la música de «$nom» · ${(f * 100).roundToInt()} %", 0.02f + 0.3f * i + 0.3f * f); !stop }
                        ?: if (stop) throw InterruptedException() else throw IllegalStateException("No he podido separar la voz de «$nom»")
                    if (System.currentTimeMillis() - t1 < 1500) cache++
                    sep.add(s)
                }
                mashSepMs = System.currentTimeMillis() - ts0; mashCache = cache
                // 2 · escucharlas (ritmo, compases, tono) y dónde canta cada una, por su voz separada
                val songs = ArrayList<NovaRemix.Song>()
                for (i in 0..1) {
                    if (stop) throw InterruptedException()
                    val an = hear(ids[i]) { title -> set("Escuchando «$title»", 0.62f + 0.04f * i) } ?: throw IllegalStateException("Esa canción ya no está en tu biblioteca")
                    try { Karaoke.vozMapa(ts[i], srcs[i])?.let { an.vt = it } } catch (e: Throwable) { }
                    songs.add(an)
                    val dice = "«" + an.title.trim().let { x -> if (x.length > 34) x.take(33).trimEnd() + "…" else x } + "»: " + try { an.entiende() } catch (e: Throwable) { "" }
                    main.post { entiende.add(dice) }
                }
                // 3 · el plan: el compás de verdad de cada una (con su música separada) y cómo encajan
                set("Buscando su ritmo, su tono y el compás de entrada", 0.7f)
                val onA = NovaMashup.golpes(sep[0].inst); val onB = NovaMashup.golpes(sep[1].inst)
                val perA = NovaMashup.periodo(onA, NovaMashup.barLen(songs[0], 0, songs[0].bars()))
                val perB = NovaMashup.periodo(onB, NovaMashup.barLen(songs[1], 0, songs[1].bars()))
                val plan = NovaMashup.planea(songs[0], songs[1], sep[0].vozRms, sep[0].musRms, sep[1].musRms, perA, perB, onA, onB)
                main.post { entiende.add(plan.texto()); if (plan.nivel == 0) entiende.add("Ojo: ${plan.porque}. Puede que no suene del todo bien.") }
                // 4 · mezclar (suena mientras se hace), masterizar y guardar
                val out = File(act.cacheDir, "mashup-${System.currentTimeMillis()}.m4a"); tmp = out
                val crudo = File(act.cacheDir, "remix-crudo-${System.currentTimeMillis()}.pcm")
                var aj: NovaMaster.Ajuste? = null
                var rv = ""
                var frames = 0L
                NovaMashup.Mezclador(plan, sep[1].inst, sep[0].voz, sep[1].voz, sep[0].vozRms).use { mz ->
                    frames = mz.total()
                    val master = act.cacheDir.usableSpace > mz.total() * 8L + 300L * 1024 * 1024
                    if (master) {
                        crudoTmp = crudo
                        val antes = NovaMaster.Mide(false)
                        Previa.prepara(crudo, mz.total(), true)
                        NovaMaster.Escritor(crudo).use { w ->
                            val buf = FloatArray(4096 * 2); var lastP = -1
                            while (true) {
                                if (stop) throw InterruptedException()
                                val k = mz.read(buf, 4096); if (k < 0) break
                                antes.push(buf, k); w.write(buf, k)
                                Previa.avance(w.frames, antes, -14.0)
                                val pr = (mz.progress() * 100).toInt(); if (pr != lastP) { lastP = pr; set("Mezclando · $pr %", 0.72f + 0.16f * mz.progress().toFloat()) }
                            }
                        }
                        Previa.fin()
                        if (stop) throw InterruptedException()
                        val a = NovaMaster.simple(antes, -14.0, -1.0)
                        NovaMaster.ajusta(crudo, a, NovaMaster.Para { stop }, NovaMaster.Avance { f -> set("Revisándolo entero · ${(f * 100).roundToInt()} %", 0.88f + 0.03f * f.toFloat()) })
                        val despues = NovaMaster.Mide(true)
                        NovaMaster.Toca(crudo, a, despues).use { src -> encode(src, { src.progress() }, out) { f -> set("Masterizándolo · ${(f * 100).roundToInt()} %", 0.91f + 0.06f * f) } }
                        rv = try { NovaMaster.informe(a, despues, null) } catch (e: Throwable) { "" }
                        aj = a
                    } else {
                        encode(NovaMaster.Fuente { b, m -> mz.read(b, m) }, { mz.progress() }, out) { f -> set("Mezclando · ${(f * 100).roundToInt()} %", 0.72f + 0.25f * f) }
                    }
                }
                if (stop) throw InterruptedException()
                set("Guardándolo en tu biblioteca", 0.97f)
                fun corto(x: String) = x.trim().let { if (it.length > 26) it.take(25).trimEnd() + "…" else it }
                val title = "Mashup · ${corto(ts[0].title)} × ${corto(ts[1].title)}"
                val id = addTrack(act, out, title, ids, frames / NovaRemix.SR.toDouble(), "mashup")
                tmp = null
                val a2 = aj
                if (a2 != null) { ultimo = Ultimo(crudo, a2, title, id, frames); crudoTmp = null }
                ms = System.currentTimeMillis() - t0
                info = plan.json()
                Nativo.note("mashup: ${plan.json()} · ${ms / 1000} s (separar ${mashSepMs / 1000} s, $cache ya separadas) · revisión $rv")
                main.post {
                    if (Previa.activa()) { val en = Previa.segundos(); val sonaba = Previa.estado != "pausa"; Previa.para(); if (sonaba) Player.playQueue(listOf(id), at = en) }
                    else Previa.para()
                    rev = rv; qc = ""
                    busy = false; result = id; warn = emptyList(); step = ""; prog = 1f; lastIds = ids; lastSeed = 0L; lastPlan = null; lastMash = plan; segunda = null
                    rprog = 1f
                    Nativo.libraryChanged()
                    Nativo.toast("Tu mashup está listo: ya está en tu biblioteca", 4200)
                    try { Nova.bubble("¡Mashup listo! La voz de «${corto(ts[0].title)}» sobre «${corto(ts[1].title)}». Dale al play.") } catch (ignored: Throwable) { }
                    Ver.bump()
                }
            } catch (e: InterruptedException) {
                main.post { Previa.para(); busy = false; step = ""; prog = 0f; paso = 1; Nativo.toast("Mashup parado") }
            } catch (e: Throwable) {
                Nativo.note("mashup: ${e.javaClass.simpleName}: ${e.message}")
                main.post { Previa.para(); busy = false; step = ""; prog = 0f; paso = 1; err = e.message ?: "No he podido hacer el mashup" }
            } finally {
                tmp?.delete()
                crudoTmp?.delete()
            }
        }, "orbita-mashup")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }
    fun again() { result = ""; picked.clear(); warn = emptyList(); err = ""; query = ""; conv = ""; paso = 1; retoque = -1; retocado = ""; antesId = ""; linea = ""; entiende.clear(); proyecto = null; auto = false; novaFoco = false; frase = "" }
    fun cancel() { if (busy) { stop = true; step = "Parando…" } }

    private fun set(s: String, p: Float, rp: Float = -1f) { main.post { step = s; prog = p; if (rp >= 0) rprog = rp } }

    /**
     * «Otra versión»: las mismas canciones, otro orden y otros pasos. (8.2 beta 3) Primero, la segunda de las tres versiones
     * que Nova probó (sin rehacer nada); después, tres nuevas.
     */
    fun other() {
        if (busy || lastIds.isEmpty()) return
        picked.clear(); picked.addAll(lastIds)
        // (8.4 beta 6 · el mashup: al revés, la voz de la otra sobre la música de la una)
        if (lastMash != null && lastIds.size == 2) { picked.clear(); picked.addAll(lastIds.reversed()); startMashup(); return }
        if (lastPlan?.mezcla == true) { var sd = System.nanoTime() and 0x7FFFFFFFL; if (sd == 0L || sd == lastSeed) sd += 7; startMezcla(sd); return }
        val sg = segunda?.takeIf { it.ids == lastIds && it.firma == firmaOpts() }
        if (sg != null) { start(sg.plan.seed, cab = false, otra = true, usar = sg); return }
        var sd = System.nanoTime() and 0x7FFFFFFFL; if (sd == 0L || sd == lastSeed) sd += 7
        start(sd)
    }
    /** (8.2 beta 3) Las semillas de las tres versiones: la pedida (0: la de siempre) y dos al azar, distintas. */
    private fun semillas(seed: Long): LongArray {
        val r = java.util.Random(System.nanoTime() xor seed)
        val o = longArrayOf(seed, 0L, 0L)
        for (k in 1..2) { var x: Long; do { x = r.nextLong() and 0x7FFFFFFFL } while (x == 0L || x == lastSeed || o.take(k).contains(x)); o[k] = x }
        return o
    }
    // (8.2 beta 3) las huellas de tus últimos remixes (las 20 últimas): para que el siguiente no se parezca demasiado
    private fun huellasFile(): File = File(Store.root.parentFile, "nova-huellas.txt")
    private fun huellas(): List<String> = try { huellasFile().takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.takeLast(20) ?: emptyList() } catch (e: Throwable) { emptyList() }
    private fun guardaHuella(h: String) {
        if (h.isBlank()) return
        try { val l = (huellas() + h).takeLast(20); huellasFile().writeText(l.joinToString("\n") + "\n") } catch (e: Throwable) { Nativo.note("remix: la huella no se guarda: ${e.message}") }
    }

    /**
     * Escucha una canción (en el hilo de quien llama: tarda) o da la ya escuchada: su análisis tal cual salió, para
     * planear con él. Antes de escucharla dice su título a [onListen]. null si ya no está en la biblioteca.
     */
    internal fun hear(id: String, onListen: (String) -> Unit): NovaRemix.Song? {
        val t = Lib.byId(id) ?: return null
        val src = Lib.src(t) ?: throw IllegalStateException("No encuentro el archivo de «${t.title}»")
        // (ya escuchada: su análisis, tal cual)
        val known = synchronized(heard) { heard[id]?.takeIf { it.src == src } }
        if (known != null) return known.copy()
        val a = Analizador.get(t)
        // (8.0 fase 3) ya escuchada otro día: su análisis guardado (ritmo, compases, partes y frases), sin escucharla otra vez
        val f = try { anaFile(id, src) } catch (e: Throwable) { null }
        val saved = if (f != null) NovaRemix.Song.read(f, t.id, src, t.title, Mezcla.anaKey(a), a?.energy ?: 0.5) else null
        if (saved != null) {
            try { f?.setLastModified(System.currentTimeMillis()) } catch (e: Throwable) {}
            // (8.4 beta 3 · si la has cantado en karaoke, dónde canta lo sabe de verdad, por su voz separada)
            try { Karaoke.vozMapa(t, src)?.let { saved.vt = it } } catch (e: Throwable) {}
            anaHits++
            synchronized(heard) { heard.remove(id); heard[id] = saved.copy(); while (heard.size > 40) heard.remove(heard.keys.first()) }
            return saved
        }
        onListen(t.title)
        val pcm = Analizador.decode(src, 8.0) ?: throw IllegalStateException("No he podido leer «${t.title}»")
        val l = pcm.first; val r = pcm.second
        val mono = if (r == null) l else FloatArray(l.size) { (l[it] + r[it]) * 0.5f }
        val hint = if (a != null && a.bpm > 0 && a.conf >= 1.2) a.bpm else 0.0
        val down = if (a != null && a.barSure >= 0.25 && a.downIn.isFinite()) a.downIn else Double.NaN
        val an = NovaRemix.analyze(t.id, src, t.title, mono, Analizador.SR, hint, down, Mezcla.anaKey(a), a?.energy ?: 0.5)
        // (8.2 beta 1 · y dónde canta: con sus dos lados; en mono no se sabe)
        an.vt = try { NovaEscucha.voz(l, r, Analizador.SR) } catch (e: Throwable) { null }
        // (8.4 beta 3 · y si la has cantado en karaoke, por su voz separada, que es lo seguro: en el reguetón —casi en mono,
        // con autotune— lo otro casi nunca lo sabe)
        try { Karaoke.vozMapa(t, src)?.let { an.vt = it } } catch (e: Throwable) {}
        Nativo.note("remix: «${t.title}»: ${an.entiende()} · voz: ${NovaEscucha.ultima}")
        if (f != null) try { an.write(f); anaPrune() } catch (e: Throwable) { Nativo.note("remix: el análisis no se guarda: ${e.message}") }
        synchronized(heard) { heard.remove(id); heard[id] = an.copy(); while (heard.size > 40) heard.remove(heard.keys.first()) }
        return an
    }

    // (8.0 fase 3) los análisis guardados: uno por canción, los 300 últimos usados (unos 80 KB cada uno)
    @Volatile var anaHits = 0
    private fun anaDir(): File = File(Store.root.parentFile, "nova-analisis").also { it.mkdirs() }
    private fun anaFile(id: String, src: String): File {
        val h = java.security.MessageDigest.getInstance("SHA-1").digest("$id|$src".toByteArray()).joinToString("") { "%02x".format(it) }
        return File(anaDir(), h.take(24) + ".ana")
    }
    private fun anaPrune() {
        val fs = anaDir().listFiles()?.filter { it.name.endsWith(".ana") } ?: return
        if (fs.size > 300) fs.sortedBy { it.lastModified() }.take(fs.size - 300).forEach { it.delete() }
    }
    fun anaCount(): Int = try { anaDir().listFiles()?.count { it.name.endsWith(".ana") } ?: 0 } catch (e: Throwable) { 0 }

    /**
     * Hacer el remix (en su hilo: tarda un rato). seed ≠ 0: otra versión. cab: con lo elegido en la Cabina. (8.2 beta 3)
     * Sin la Cabina, Nova hace tres versiones, las mira, las corrige, prueba en corto las dos mejores y se queda con la
     * mejor; usar: la segunda que ya probó (la de «Otra versión»). otra: si el título dice «otra versión».
     */
    fun start(seed: Long = 0L, cab: Boolean = false) = start(seed, cab, seed != 0L, null)
    /**
     * (8.2 beta 4) elige: Nova elige el género después de escucharlas (el productor); nova: lo hace ella sola («Que lo haga
     * Nova»: basta una canción); rt + nuevo: rehace el proyecto rt tal cual, con sus retoques y uno nuevo (retocar una sección).
     */
    private fun start(seed: Long, cab: Boolean, otra: Boolean, usar: Segunda?, elige: Boolean = false, nova: Boolean = false, rt: Proyecto? = null, nuevo: Retoque? = null) {
        if (busy) return
        if (expState == "haciendo") { Nativo.toast("Espera a que acabe de guardarse el remix de antes", 3200); return }
        val ids = if (rt != null) rt.ids else if (usar != null) usar.ids else if (cab) Cabina.ids.toList() else picked.toList()
        // (8.2 beta 2 · con un género y su banda basta una: la convierte entera; 8.2 beta 4: y si lo hace Nova sola, también)
        val need = if (cab) Cabina.MIN else if (nova || rt != null) 1 else minNeed()
        if (ids.size < need) { Nativo.toast(if (need == 1) "Elige una canción" else "Elige al menos $MIN canciones"); return }
        val act = Nativo.act ?: return
        // (8.2 beta 4 · retocando: si no sale, vuelve a lo de antes)
        val antes = if (rt != null) arrayOf(result, qc, rev, linea) else null
        busy = true; stop = false; err = ""; result = ""; warn = emptyList(); step = "Empezando…"; prog = 0f; rev = ""; qc = ""
        conv = if (rt != null) (if (rt.op.convierte || (rt.ids.size == 1 && rt.op.perso >= 0)) NovaRemix.PTITULO.getOrNull(rt.op.perso) ?: "" else "") else if (!cab && convierte(ids.size)) persoTitulo() else ""
        // (8.2 beta 4 · el paso 3: lo que entiende, la línea que se dibuja y, al acabar, lo que puedes retocar)
        linea = ""; rprog = 0f; entiende.clear(); retoque = -1; if (rt == null) retocado = ""
        if (!cab) paso = 3
        auto = !cab && (nova || rt?.auto == true); if (rt == null) proyecto = null
        olvidaCrudo(act)
        Toque.tick()
        // (8.2 · el remix dura los minutos elegidos: Nova reparte sus partes y, si hace falta, vuelve a alguna canción)
        val op = if (rt != null) rt.op.copia().also { it.seed = rt.seed } else if (usar != null) usar.op.copia() else if (cab) Cabina.opts() else NovaRemix.Opts().also { it.minutos = minutos(); it.perSong = (minutos() * 60 / max(ids.size, MIN)).coerceIn(30.0, 120.0); it.style = styleIdx(); it.perso = persoIdx(); it.seed = seed; it.stems = Voces.usable(); it.pistas = Pistas.usable(); pideOpts(it); if (nova && (ids.size < MIN || !NovaRemix.Pide.de(pide).sinBanda)) it.banda = true }
        if (rt == null && op.entrada < 0) op.evitaEntradas = entradasRecientes()
        val sayNames = rt?.names ?: names
        val hb = rt?.habla ?: habla
        vozProd = rt?.voz ?: vozRx
        val again = otra
        var firma = firmaOpts()
        val minAt = minutos(); val pideAt = pide; val vu = Voces.usable(); val pu = Pistas.usable()
        val th = Thread({
            val t0 = System.currentTimeMillis()
            var tmp: File? = null
            var crudoTmp: File? = null
            try {
                // 1 · escuchar cada canción (con la segunda ya hecha, ya están escuchadas: va en su plan)
                val songs = ArrayList<NovaRemix.Song>()
                if (usar == null) for ((i, id) in ids.withIndex()) {
                    if (stop) throw InterruptedException()
                    val an = hear(id) { title -> set("Escuchando «$title» (${i + 1} de ${ids.size})", 0.02f + 0.33f * i / ids.size) }
                    if (an == null) { if (cab) throw IllegalStateException("Una canción del Estudio ya no está en tu biblioteca"); if (rt != null) throw IllegalStateException("Una canción de este remix ya no está en tu biblioteca"); continue }
                    songs.add(an)
                    // (8.2 beta 4 · lo que entiende de cada una, para enseñarlo mientras trabaja)
                    val dice = "«" + an.title.trim().let { x -> if (x.length > 34) x.take(33).trimEnd() + "…" else x } + "»: " + try { an.entiende() } catch (e: Throwable) { "" }
                    main.post { if (entiende.size < 15) entiende.add(dice) }
                }
                if (usar == null && songs.size < need) throw IllegalStateException(if (need == 1) "No he podido leer la canción" else "Hacen falta al menos $MIN canciones que se puedan leer")
                // (8.2 beta 4 · el productor: si no le dices el género, lo elige ella al oírlas —siempre con su banda—)
                if (elige && usar == null && rt == null && !cab && !(NovaRemix.Pide.de(pideAt).sinBanda && songs.size >= MIN)) {
                    val q = NovaRemix.Pide.de(pideAt)
                    // (8.2 beta 6 · y lo que dicen las etiquetas de género de tus canciones: si son latinas, los latinos)
                    val etiquetas = ids.mapNotNull { Lib.byId(it)?.genre?.takeIf { x -> x.isNotBlank() } }.joinToString(" · ")
                    val g = NovaQC.eligeGenero(songs, q.style, generosAuto(), NovaQC.pistaGenero(etiquetas))
                    op.perso = g; op.banda = true
                    if (q.style < 0) op.style = estiloDe(g)
                    guardaGeneroAuto(g)
                    firma = "$minAt|${op.style}|${op.perso}|true|$pideAt|$vu|$pu"
                    val pn = NovaRemix.PNAME[g]; val sn = NovaRemix.SNAME[op.style]; val uno = songs.size < MIN
                    main.post { perso = pn; style = sn; banda = true; if (uno) conv = NovaRemix.PTITULO[g] }
                    set("Lo haré ${NovaRemix.PTITULO[g]}, con mi banda", 0.36f)
                    Nativo.note("remix: el productor elige ${NovaRemix.PTITULO[g]} (estilo ${NovaRemix.SNAME[op.style]})")
                }
                // 2 · el plan. (8.2 beta 3 · Nova QC) Sin la Cabina, tres versiones: las mira, las corrige, prueba en corto
                // las dos mejores (unos compases de verdad: la entrada, un drop y un paso) y se queda con la mejor
                var hist = huellas()
                val base = usar?.base ?: songs.map { it.copy() }
                var prod: NovaQC.Produccion? = null
                var plan: NovaRemix.Plan
                var dichoNuevo = ""
                var rehecha = false
                // (8.2 beta 4 · retocando sin sus pruebas: su versión, para puntuarla como la de antes)
                var vsola: NovaQC.Version? = null
                // (retocada: su nota, como la de antes —con lo que corrigió y lo que sonó al probarla—)
                fun remira(v: NovaQC.Version?, q: NovaRemix.Plan) { if (v != null) { v.f = NovaQC.mira(q, hist); v.puntua() } }
                if (rt != null) {
                    // (8.2 beta 4 · rehacerlo tal cual —la misma versión, con sus pruebas— y sus retoques en orden; luego el nuevo)
                    set("Rehaciendo tu remix tal cual", 0.37f)
                    if (rt.modo == "qc") {
                        val fac = NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }
                        val pr = NovaQC.produce(base, op, longArrayOf(rt.seed), hist, fac, NovaMaster.Para { stop },
                            NovaMaster.Avance { f -> set("Rehaciendo tu remix tal cual · ${(f * 100).roundToInt()} %", 0.37f + 0.04f * f.toFloat()) })
                        prod = pr; plan = pr.plan()
                    } else { val v = NovaQC.version(base, op, rt.seed, hist); vsola = v; plan = v.plan }
                    // (su propia huella no cuenta: si no, «se parecería» a sí mismo y bajaría su nota)
                    val h0 = try { NovaQC.mira(plan, null).huella } catch (e: Throwable) { "" }
                    if (!h0.isNullOrEmpty()) hist = hist.filter { it != h0 }
                    for (r0 in rt.retoques) NovaQC.retoca(plan, r0.j0, r0.j1, r0.que)
                    if (nuevo != null) dichoNuevo = NovaQC.retoca(plan, nuevo.j0, nuevo.j1, nuevo.que) ?: throw IllegalStateException("Ahí no puedo hacer ese cambio: prueba con otro")
                    remira(prod?.elegida ?: vsola, plan)
                    set("Retocado: $dichoNuevo", 0.42f)
                    Nativo.note("remix: retocado (${rt.retoques.size + 1}.º retoque): $dichoNuevo")
                }
                else if (usar != null) { set("Preparando la segunda versión que probé", 0.37f); prod = usar.prod.otra(); plan = usar.plan }
                else if (cab) { set("Buscando lo mejor de cada una", 0.37f); plan = NovaRemix.plan(songs, op) }
                else {
                    set("Diseñando tres versiones", 0.37f)
                    val fac = NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }
                    val pr = NovaQC.produce(base, op, semillas(seed), hist, fac, NovaMaster.Para { stop },
                        NovaMaster.Avance { f -> set("Probando en corto sus momentos clave · ${(f * 100).roundToInt()} %", 0.37f + 0.05f * f.toFloat()) })
                    prod = pr; plan = pr.plan()
                    Nativo.note("remix: Nova QC: ${pr.versiones.size} versiones en ${pr.ms} ms (pruebas ${pr.msPruebas} ms) · elegida la ${pr.elegida.num}.ª (semilla ${pr.elegida.semilla}) · ${pr.por}")
                }
                // (si un separador no se puede abrir: la misma versión, sin lo que lo necesita)
                val rehaz = {
                    rehecha = true
                    if (cab) NovaRemix.plan(base.map { it.copy() }, op)
                    else NovaQC.version(base, op, plan.seed, hist).also { v -> prod?.cambia(v); if (prod == null) vsola = v }.plan.also { q ->
                        // (8.2 beta 4 · retocando: con sus retoques otra vez, en orden)
                        if (rt != null) { for (r0 in rt.retoques) NovaQC.retoca(q, r0.j0, r0.j1, r0.que); if (nuevo != null) NovaQC.retoca(q, nuevo.j0, nuevo.j1, nuevo.que); remira(prod?.elegida ?: vsola, q) }
                    }
                }
                // (7.0 beta 3 · si hay que separar voces, el separador; si no se puede abrir, el remix sin separar)
                // ((8.0 fase 6) y si hay pasos por pistas, roturas o volúmenes de pistas, el de las 4 pistas, que también
                // saca la voz; si no se puede abrir, sin pistas)
                var sp4: NovaStems? = null
                if (NovaRemix.sepNeed(plan) and (NovaRemix.P_BAT or NovaRemix.P_BAJ) != 0) {
                    set("Preparando el separador de pistas", 0.43f)
                    sp4 = Pistas.separator()
                    if (sp4 == null) { op.pistas = false; plan = rehaz() }
                }
                var spv: NovaVoces? = null
                if (sp4 == null && NovaRemix.sepNeed(plan) and NovaRemix.P_VOZ != 0) {
                    set("Preparando el separador de voces", 0.43f)
                    spv = Voces.separator()
                    if (spv == null) { op.stems = false; plan = rehaz() }
                }
                val sp: NovaRemix.Separator? = sp4 ?: spv
                sep = sp4 ?: spv
                // (8.2 beta 4 · la línea del remix por secciones: se dibuja mientras lo mezcla)
                val fNow = try { prod?.elegida?.f ?: vsola?.f ?: NovaQC.mira(plan, hist) } catch (e: Throwable) { null }
                if (fNow != null) { val lj = try { "{" + NovaQC.lineaJson(fNow, plan) + "}" } catch (e: Throwable) { "" }; main.post { linea = lj } }
                // 3 · la voz de DJ
                set("Preparando la voz de ${Nova.djName()}", 0.44f)
                val vz = makeVoices(act, 60 / plan.T, plan, sayNames, hb)
                // 4 · la mezcla, a un archivo
                val r = NovaRemix.Renderer(plan, NovaAudioEngine.DecoderFactory { s -> NovaAudioIO.AndroidDecoder(act, s) }, vz).sep(sp)
                info = plan.info(); partitura = plan.partitura()
                val out = File(act.cacheDir, "remix-${System.currentTimeMillis()}.m4a"); tmp = out
                val what = if (plan.convierte) "Tocando encima con su banda" + (if (sp4 != null) " y separando pistas" else "")
                    else if (sp4 != null) "Mezclando y separando pistas" else if (sp != null) "Mezclando y separando voces" else "Mezclando como una DJ"
                // (8.0 fase 7 · con mastering: primero «en crudo» a un archivo, midiéndolo todo; luego Nova decide, lo corrige
                // y lo masteriza desde ese archivo. Si no hay sitio para el crudo, como antes: sin mastering)
                val crudo = File(act.cacheDir, "remix-crudo-${System.currentTimeMillis()}.pcm")
                val needBytes = (r.total + NovaRemix.SR * 4L) * 4L
                val master = plan.master && act.cacheDir.usableSpace > needBytes + 300L * 1024 * 1024
                var rv: String
                var aj: NovaMaster.Ajuste? = null
                if (master) {
                    crudoTmp = crudo
                    r.crudo = true
                    val antes = NovaMaster.Mide(false)
                    try {
                        NovaMaster.Escritor(crudo).use { w ->
                            val buf = FloatArray(4096 * 2); var lastP = -1
                            while (true) {
                                if (stop) throw InterruptedException()
                                val k = r.read(buf, 4096); if (k < 0) break
                                antes.push(buf, k); w.write(buf, k)
                                val pr = (r.progress() * 100).toInt(); if (pr != lastP) { lastP = pr; set("$what · $pr %", 0.45f + 0.4f * r.progress().toFloat(), r.progress().toFloat()) }
                            }
                        }
                    } finally { r.close() }
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    // 5 · Nova lo escucha entero: decide qué corregir, lo ajusta y lo masteriza
                    set("${Nova.djName()} lo escucha entero", 0.86f)
                    val tm = System.currentTimeMillis()
                    val tr = r.tramos()
                    val a = try { NovaMaster.decide(antes, tr, plan.masterLufs, -1.0) } catch (e: Throwable) { Nativo.note("remix: mastering, decidir: $e"); NovaMaster.simple(antes, plan.masterLufs, -1.0) }
                    NovaMaster.ajusta(crudo, a, NovaMaster.Para { stop }, NovaMaster.Avance { f -> set("Revisándolo entero · ${(f * 100).roundToInt()} %", 0.86f + 0.05f * f.toFloat()) })
                    val despues = NovaMaster.Mide(true)
                    NovaMaster.Toca(crudo, a, despues).use { src ->
                        encode(src, { src.progress() }, out) { f -> set("Masterizándolo · ${(f * 100).roundToInt()} %", 0.91f + 0.06f * f) }
                    }
                    masterMs = System.currentTimeMillis() - tm
                    rv = try { NovaMaster.informe(a, despues, NovaRemix.revisaPartitura(plan)) } catch (e: Throwable) { "" }
                    aj = a
                } else {
                    try { encode(NovaMaster.Fuente { b, m -> r.read(b, m) }, { r.progress() }, out) { f -> set("$what · ${(f * 100).roundToInt()} %", 0.45f + 0.5f * f, f) } } finally { r.close() }
                    if (sp4 != null) Pistas.done(r, sp4) else Voces.done(r, spv); sep = null
                    if (stop) throw InterruptedException()
                    // (8.0 · la revisión: volumen, picos y saltos de lo que ha salido)
                    rv = try { r.revision() } catch (e: Throwable) { "" }
                }
                // (8.2 · Nova QC: lo que ha medido de lo que ha salido; 8.2 beta 3: y lo creativo, con sus tres versiones o,
                // en la Cabina, su ficha)
                val ficha = if (prod == null) fNow else null
                var qj = try { NovaQC.junta(r.qc(), prod, ficha) } catch (e: Throwable) { "" }
                // (8.2 beta 4 · retocado: lo que has cambiado, en orden)
                val rts = (rt?.retoques ?: emptyList()) + listOfNotNull(nuevo?.let { Retoque(it.j0, it.j1, it.que, dichoNuevo) })
                if (rt != null && qj.trim().endsWith("}")) qj = qj.trim().dropLast(1) + ",\"retoques\":" + org.json.JSONArray(rts.map { it.dicho }).toString() + "}"
                // 5 · a la biblioteca, con su portada
                set("Guardándolo en tu biblioteca", 0.97f)
                // (8.2 beta 2 · una canción convertida: «Let's Go Fishin' (Deep House · DJ Nova Remix)»)
                val gen = NovaRemix.PTITULO.getOrNull(plan.perso) ?: ""
                val title = if (rt != null) rt.titulo.replace(Regex(" \\(retocado( \\d+)?\\)$"), "").take(112) + (if (rts.size <= 1) " (retocado)" else " (retocado ${rts.size})")
                    else if (plan.convierte && plan.order.size == 1 && gen.isNotEmpty())
                    plan.order[0].title.trim().let { x -> if (x.length > 60) x.take(59).trimEnd() + "…" else x } + " ($gen · ${Nova.djName()} Remix" + (if (again) ", otra versión)" else ")")
                    // (cada canción una vez, aunque vuelva en otra de sus partes)
                    else (Nova.djName() + " Remix · " + plan.order.distinctBy { s -> s.id }.joinToString(" × ") { s -> s.title.trim().let { x -> if (x.length > 22) x.take(21).trimEnd() + "…" else x } }).take(if (again) 104 else 120) + (if (again) " (otra versión)" else "")
                val id = addTrack(act, out, title, plan, r.total / NovaRemix.SR.toDouble())
                tmp = null
                if (aj != null) { ultimo = Ultimo(crudo, aj, title, id, r.total); crudoTmp = null }
                ms = System.currentTimeMillis() - t0
                if (rt == null) { guardaHuella(prod?.elegida?.f?.huella ?: ficha?.huella ?: ""); guardaEntrada(plan.entrada) }
                // (8.2 beta 4 · su proyecto, junto al remix: para retocarlo por secciones cuando quieras)
                val pj = if (cab) null else Proyecto(ids, op.copia().also { it.seed = plan.seed; it.entrada = plan.entrada }, plan.seed, if (rehecha || prod == null) "solo" else (rt?.modo ?: "qc"), rts, qj, rv, title, hb, sayNames, vozProd, nova || rt?.auto == true)
                if (pj != null) guardaProyecto(id, pj)
                Nativo.note("remix: ${plan.order.size} canciones · ${plan.T} BPM · ${ms / 1000} s (mastering ${masterMs / 1000} s) · $info · revisión $rv · QC $qj")
                main.post {
                    rev = rv; qc = qj
                    busy = false; result = id; warn = plan.warn.toList(); step = ""; prog = 1f; lastIds = ids; lastSeed = plan.seed; lastPlan = plan; lastMash = null
                    // (8.2 beta 3 · la segunda, para «Otra versión»: solo la de unas tres recién hechas)
                    val sg = prod?.segunda
                    segunda = if (usar == null && rt == null && prod != null && sg != null) Segunda(ids, firma, sg.plan, base, op.copia(), prod) else null
                    // (8.2 beta 4 · su proyecto y su línea, para retocarla; y lo que acaba de retocar)
                    proyecto = pj; linea = qj; rprog = 1f; if (rt != null) { retocado = dichoNuevo; antesId = antes?.getOrNull(0) ?: "" }
                    conv = if (plan.convierte) gen else ""
                    Nativo.libraryChanged()
                    Nativo.toast("Tu remix está listo: ya está en tu biblioteca", 4200)
                    try { Nova.bubble(if (rt != null) "¡Retocado! $dichoNuevo. Lo demás, igual que estaba." else if (plan.convierte && gen.isNotEmpty()) "¡Listo! «${spokenTitle(plan.order[0].title)}» ya suena a $gen, con mi banda. Dale al play." else plan.order.distinctBy { it.id }.size.let { k -> if (k <= 1) "¡Remix listo! Dale al play y que empiece la fiesta." else "¡Remix listo! $k canciones al mismo ritmo. Dale al play y que empiece la fiesta." }) } catch (ignored: Throwable) { }
                    Ver.bump()
                }
            } catch (e: InterruptedException) {
                main.post { busy = false; step = ""; prog = 0f; Nativo.toast("Remix parado"); vuelve(antes, nova) }
            } catch (e: Throwable) {
                Nativo.note("remix: ${e.javaClass.simpleName}: ${e.message}")
                main.post { busy = false; step = ""; prog = 0f; err = e.message ?: "No he podido hacer el remix"; vuelve(antes, nova) }
            } finally {
                tmp?.delete()
                crudoTmp?.delete(); crudoTmp = null
                sep?.let { try { it.close() } catch (ignored: Throwable) { } }; sep = null
            }
        }, "orbita-remix")
        th.priority = Thread.NORM_PRIORITY - 1
        th.start()
    }

    /** (8.2 beta 4) Si no sale: retocando, al remix de antes (con su línea); si no, al paso de donde vino. */
    private fun vuelve(antes: Array<String>?, nova: Boolean) {
        if (antes != null) { result = antes[0]; qc = antes[1]; rev = antes[2]; linea = antes[3]; if (err.isNotEmpty()) { retocado = err; err = "" }; return }
        if (paso == 3) paso = if (nova) 1 else 2
    }

    // ---------------------------------------------------------------- la voz de DJ
    /** Cómo se dice «DJ» de fiesta (si no, la voz lo lee «de jota»). */
    private fun dj(): String = "Diyéi " + Nova.name()

    /** El nombre de una canción para decirlo (sin «(feat. …)», «[Remaster]» ni «- Remastered 2011»). */
    fun spokenTitle(s: String): String {
        var t = s.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "")
        t = t.replace(Regex("\\s+[-–—]\\s+.*$"), "").replace(Regex("(?i)\\s+(feat|ft)\\.?\\s.*$"), "").trim()
        if (t.isEmpty()) t = s.trim()
        return if (t.length > 40) t.take(40).substringBeforeLast(' ').ifEmpty { t.take(40) } else t
    }

    /**
     * 8.2 · El estilo de la voz de Nova para lo que dice en el remix: el que hayas elegido en Ajustes › Tu DJ; en
     * «Automático», DJ para lo que grita y Radio para los nombres de las canciones y la despedida.
     */
    fun estiloRemix(papel: String): NovaVozStudio.Estilo {
        // (8.2 beta 4 · o la que elijas para el remix en «Cómo lo quieres»)
        val rx = vozProd
        if (rx != "auto") return NovaVozStudio.estilo(rx)
        val e = VozEstudio.elegido()
        return if (e != "auto") NovaVozStudio.estilo(e) else if (papel == "radio") NovaVozStudio.RADIO else NovaVozStudio.DJ
    }

    /**
     * 8.2 beta 5 · Las frases de entrada de Nova (la de antes del estribillo y la del principio): un repertorio según el estilo y el
     * género del remix, elegidas con sus dados. La primera suele ser «Diyéi Nova Remix», pero no siempre.
     */
    fun frasesEntrada(plan: NovaRemix.Plan, rf: kotlin.random.Random): Pair<String, String> {
        val d = dj()
        val g = if (plan.perso in NovaRemix.PNAME.indices) NovaRemix.PNAME[plan.perso] else ""
        val lat = NovaRemix.latino(plan.perso)
        val tags = when {
            lat -> listOf("$d Remix", "$d Remix", "¡Esto es $d!", "¡Con sabor, $d!", "$d, ¡a bailar!")
            plan.style == NovaRemix.CHILL || g == "ambient" || g == "deep" -> listOf("$d Remix", "$d Remix", "Esto es $d", "Suena $d")
            plan.style == NovaRemix.REGUETON || g == "hiphop" -> listOf("$d Remix", "$d Remix", "¡Esto es $d!", "¡Dímelo, $d!", "$d en la casa")
            else -> listOf("$d Remix", "$d Remix", "¡Esto es $d!", "$d en la cabina", "¡Suena $d!")
        }
        val pres = when {
            g == "salsa" -> listOf("$d presenta", "Que suene la orquesta: $d", "Con mucho sabor, $d", "A bailar salsa con $d", "Pista llena: $d")
            g == "bachata" -> listOf("$d presenta", "Para bailar pegaditos: $d", "Con mucho sentimiento, $d", "Bienvenidos a la sesión de $d")
            g == "cumbia" -> listOf("$d presenta", "Que no pare la cumbia: $d", "Pa' la pista, con $d", "Con todo el sabor de $d", "Bienvenidos a la sesión de $d")
            g == "vallenato" -> listOf("$d presenta", "Que suene el acordeón: $d", "Pa' la pista, con $d", "Con todo el sabor de $d", "Bienvenidos a la sesión de $d")
            lat -> listOf("$d presenta", "Que no pare el merengue: $d", "Pa' la pista, con $d", "Con todo el sabor de $d", "Arriba esas manos: $d")
            plan.style == NovaRemix.CHILL || g == "ambient" || g == "deep" -> listOf("$d presenta", "Relájate, que esto es $d", "Ponte cómodo: $d", "Sin prisa. $d presenta", "Bienvenidos a la sesión de $d")
            plan.style == NovaRemix.REGUETON || g == "hiphop" -> listOf("$d presenta", "Prende la fiesta con $d", "Esto es pa' bailar: $d", "Atentos, que llega $d", "Subid el volumen: $d")
            plan.style == NovaRemix.ELECTRO || g == "techno" || g == "industrial" || g == "melodic" -> listOf("$d presenta", "Que empiece el viaje: $d", "Desde la cabina, $d", "Preparados… $d", "Bienvenidos a la sesión de $d")
            else -> listOf("$d presenta", "Desde la cabina, $d", "Arriba esas manos: $d", "Bienvenidos a la sesión de $d", "Atentos, que empieza $d")
        }
        return tags[rf.nextInt(tags.size)] to pres[rf.nextInt(pres.size)]
    }

    private fun makeVoices(act: android.app.Activity, beat: Double, plan: NovaRemix.Plan, sayNames: Boolean, hb: String = "mucho"): NovaRemix.Voices {
        val v = NovaRemix.Voices()
        // (8.2 beta 4 · «Nada»: en este remix Nova no habla; «Poco»: solo el nombre del remix, su firma y su despedida)
        if (hb == "nada") { voices = "sin voz (nada)"; vozEstilos = ""; return v }
        val poco = hb == "poco"
        val said = ArrayList<String>()
        val estilos = LinkedHashSet<String>()
        fun clip(text: String, echo: Boolean = true, head: Double = 0.0, papel: String = "dj"): NovaRemix.Clip? {
            if (stop) return null
            val e = estiloRemix(papel)
            val w = speak(act, text, e) ?: return null
            var x = NovaRemix.trim(w.first, w.second)
            if (head > 0) x = NovaRemix.head(x, head, w.second)
            said.add(text.replace("«", "").replace("»", ""))
            estilos.add(e.nombre)
            return NovaRemix.voiceFx(x, w.second, beat, e, echo)
        }
        // (8.2 beta 5 · sus frases de entrada: un repertorio según el estilo y el género, siempre las mismas para el mismo remix;
        // los de antes de la 8.2 beta 5 —entrada «bombo»—, con las de siempre, para que al retocarlos suenen igual)
        val nuevo = plan.entrada != NovaBanda.E_BOMBO
        val rf = kotlin.random.Random(plan.seed * 131 + 17 + plan.order.sumOf { it.title.hashCode().toLong() })
        val (tagTxt, preTxt) = if (!nuevo) "${dj()} Remix" to "${dj()} presenta" else frasesEntrada(plan, rf)
        v.tag = clip(tagTxt)
        if (v.tag == null) { voices = "sin voz"; return v }
        if (!poco) v.presenta = clip(preTxt)
        // (el «Diyéi… Diyéi…» de antes del nombre, solo si la frase empieza por él)
        if (tagTxt.startsWith("Diyéi")) { v.dj = clip("Diyéi", false); v.di = clip("Diyéi", false, 0.45) }
        val shouts = if (NovaRemix.latino(plan.perso)) listOf("¡Wepa!", "¡Con sabor!", "¡A bailar!", "¡Eso es!", "¡Esto es ${dj()}!") else when (plan.style) {
            NovaRemix.CHILL -> emptyList()
            NovaRemix.REGUETON -> listOf("¡Dale, dale!", "¡Que no pare el perreo!", "¡Prende eso!", "¡Esto es ${dj()}!")
            NovaRemix.ELECTRO -> listOf("¡Siente el bajo!", "¡Aquí viene!", "¡Más fuerte!", "¡Esto es ${dj()}!")
            else -> listOf("¡Arriba esas manos!", "¡Que suba eso!", "¡Esto es ${dj()}!", "¡No pares!", "¡Vamos, vamos!")
        }
        val nDrops = plan.phrase.count { it }.coerceIn(1, 3)
        // (8.2 beta 4 · siempre los mismos para el mismo remix: al retocarlo, lo demás suena igual)
        val rv = kotlin.random.Random(plan.seed * 31 + plan.order.sumOf { it.title.hashCode().toLong() })
        if (!poco) shouts.shuffled(rv).take(nDrops).forEach { t -> clip(t)?.let { v.drops.add(it) } }
        // NOVA Voice Studio · fase B: «NOVA» (sobre su sintonía, al empezar) y «Remixed by NOVA» (sobre su cierre, al acabar),
        // con el estilo Signature; el cierre va en lugar del «Esto ha sido…»
        if (VozEstudio.firmaOn() && !stop) {
            v.firma = VozEstudio.firmaClip(Nova.name())?.also { said.add("[firma] " + Nova.name()) }
            v.cierre = VozEstudio.firmaClip("Remixed by " + Nova.name())?.also { said.add("[cierre] Remixed by " + Nova.name()) }
        }
        if (v.cierre == null) v.end = clip(if (plan.style == NovaRemix.CHILL) "Esto ha sido ${dj()} Remix. Sigue disfrutando." else "Esto ha sido ${dj()} Remix. ¡Gracias por bailar!", papel = "radio")
        // el nombre de cada canción que entra (menos la primera: esa la presenta el «${dj()} Remix»)
        if (sayNames && !poco && plan.order.size > 1) {
            val intro = if (!nuevo) listOf("Ahora suena", "Y ahora", "Con ustedes", "Sigue la fiesta con")
                else if (plan.style == NovaRemix.CHILL) listOf("Ahora suena", "Y ahora, tranquilos", "Sigue sonando", "Os dejo con", "Para seguir").shuffled(rf)
                else listOf("Ahora suena", "Y ahora", "Con ustedes", "Sigue la fiesta con", "Llega", "Que suene", "Subid el volumen", "Seguimos con").shuffled(rf)
            val arr = arrayOfNulls<NovaRemix.Clip>(plan.order.size)
            for (i in 1 until plan.order.size) {
                if (stop) break
                // (8.2 · por secciones: la que vuelve en otra de sus partes ya se ha presentado; su nombre, solo la primera vez)
                if (plan.order[i].vez > 0) continue
                set("Preparando la voz de ${Nova.djName()} (${i} de ${plan.order.size - 1})", 0.4f + 0.05f * i / plan.order.size)
                arr[i] = clip(intro[(i - 1) % intro.size] + ": «" + spokenTitle(plan.order[i].title) + "»", papel = "radio")
            }
            v.names = arr
        }
        voices = said.joinToString(" | ")
        vozEstilos = estilos.joinToString(", ")
        return v
    }

    /** Una frase dicha (con su voz propia o con la del sistema): las muestras (un canal) y su frecuencia. */
    private fun speak(act: android.app.Activity, text: String, e: NovaVozStudio.Estilo): Pair<FloatArray, Int>? {
        // NOVA Voice Studio: a trozos, con su pausa antes del nombre y el nombre dicho con énfasis (y el inglés mejor dicho)
        if (!e.natural()) try { VozEstudio.dirigida(text, 40000, e)?.let { return it } } catch (ignored: Throwable) { }
        val plain = NovaVozStudio.pronuncia(text.replace("«", "").replace("»", ""))
        try { VozPropia.wavFor(plain, 30000)?.let { f -> readWav(f)?.let { return it } } } catch (ignored: Throwable) { }
        val f = File(act.cacheDir, "remix-voz.wav")
        return try { if (Voz.toFile(plain, f, 15000)) readWav(f) else null } catch (e: Throwable) { null } finally { f.delete() }
    }

    /** Un WAV (16 bits o coma flotante, uno o dos canales) → un canal. */
    fun readWav(f: File, minFrames: Int = -1): Pair<FloatArray, Int>? {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        if (b.limit() < 44 || b.getInt(0) != 0x46464952) return null
        var pos = 12; var ch = 1; var rate = 22050; var bits = 16; var fmt = 1
        while (pos + 8 <= b.limit()) {
            val id = b.getInt(pos); val sz = b.getInt(pos + 4)
            if (id == 0x20746d66) { fmt = b.getShort(pos + 8).toInt(); ch = b.getShort(pos + 10).toInt(); rate = b.getInt(pos + 12); bits = b.getShort(pos + 22).toInt() }
            else if (id == 0x61746164) {
                val start = pos + 8; val len = min(sz.toLong() and 0xFFFFFFFFL, (b.limit() - start).toLong()).toInt()
                val bps = bits / 8; val n = len / (bps * max(1, ch))
                val out = FloatArray(n)
                for (i in 0 until n) {
                    var s = 0f
                    for (c in 0 until ch) { val at = start + (i * ch + c) * bps; s += if (fmt == 3 && bits == 32) b.getFloat(at) else if (bits == 16) b.getShort(at) / 32768f else 0f }
                    out[i] = s / ch
                }
                return if (n > (if (minFrames >= 0) minFrames else rate / 10)) out to rate else null
            }
            pos += 8 + sz + (sz and 1)
        }
        return null
    }

    // ---------------------------------------------------------------- a un archivo (AAC, como las canciones del móvil)
    private fun encode(r: NovaMaster.Fuente, progress: () -> Double, out: File, onProg: (Float) -> Unit) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, NovaRemix.SR, 2)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 192000)
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1; var started = false
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
            val info = MediaCodec.BufferInfo()
            val buf = FloatArray(2048 * 2)
            var frames = 0L; var inDone = false; var outDone = false; var lastP = -1
            var pend = 0; var pendAt = 0
            val q16 = NovaMaster.Q16()
            while (!outDone) {
                if (stop) throw InterruptedException()
                if (!inDone) {
                    val ii = enc.dequeueInputBuffer(5000)
                    if (ii >= 0) {
                        val ib = enc.getInputBuffer(ii)!!; ib.clear()
                        val cap = ib.capacity() / 4
                        var put = 0
                        val sb = ib.order(ByteOrder.nativeOrder()).asShortBuffer()
                        while (put < cap) {
                            if (pend == 0) { val k = r.read(buf, min(2048, cap - put)); if (k < 0) { inDone = true; break }; pend = k; pendAt = 0; if (k == 0) continue }
                            val k = min(pend, cap - put)
                            for (i in 0 until k * 2) sb.put(q16.q(buf[pendAt * 2 + i].toDouble()))
                            pend -= k; pendAt += k; put += k
                        }
                        val us = frames * 1_000_000L / NovaRemix.SR
                        frames += put
                        enc.queueInputBuffer(ii, 0, put * 4, us, if (inDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        val pg = progress(); val pr = (pg * 100).toInt(); if (pr != lastP) { lastP = pr; onProg(pg.toFloat()) }
                    }
                }
                val oi = enc.dequeueOutputBuffer(info, 5000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.outputFormat); mux.start(); started = true }
                else if (oi >= 0) {
                    val ob = enc.getOutputBuffer(oi)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) { ob.position(info.offset); ob.limit(info.offset + info.size); mux.writeSampleData(track, ob, info) }
                    enc.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally {
            try { enc.stop() } catch (ignored: Throwable) { }
            try { enc.release() } catch (ignored: Throwable) { }
            try { if (started) mux.stop() } catch (ignored: Throwable) { }
            try { mux.release() } catch (ignored: Throwable) { }
        }
    }

    // ---------------------------------------------------------------- a la biblioteca
    private fun addTrack(act: android.app.Activity, f: File, title: String, plan: NovaRemix.Plan, dur: Double): String =
        addTrack(act, f, title, plan.order.map { it.id }, dur, if (plan.mezcla) "mezcla" else "remix")
    /** (8.4 beta 6 · ids: las canciones, para la portada; tipo: «remix», «mezcla» o «mashup») */
    private fun addTrack(act: android.app.Activity, f: File, title: String, ids: List<String>, dur: Double, tipo: String): String {
        val id = "t" + java.lang.Long.toString(System.currentTimeMillis(), 36) + "rx"
        val rel = Store.blobPath("audio", id, "")
        val dst = Store.file(rel); dst.parentFile?.mkdirs()
        if (!f.renameTo(dst)) { f.copyTo(dst, overwrite = true); f.delete() }
        val t = Track(id)
        t.title = title; t.artist = Nova.djName(); t.album = "Remixes de ${Nova.djName()}"; t.genre = "Remix"
        t.duration = dur; t.addedAt = System.currentTimeMillis().toDouble()
        t.size = dst.length(); t.codec = "M4A"; t.srcKey = "remix|$id"
        coverErr = ""
        try { Biblio.setCover(t, cover(ids, tipo)) } catch (e: Throwable) { coverErr = e.toString() + " @ " + e.stackTrace.take(3).joinToString(" < "); Nativo.note("remix: portada $coverErr") }
        Store.putRec("audio", id, Json.str(mapOf("\$blob" to rel, "type" to "audio/mp4", "size" to t.size, "name" to "$title.m4a", "lastModified" to System.currentTimeMillis())))
        Lib.save(t)
        synchronized(Lib) { Lib.add(t) }
        return id
    }

    /** La portada: las de las canciones en mosaico, con los colores de DJ Nova y «DJ NOVA REMIX» encima. */
    private fun cover(ids: List<String>, tipo: String): ByteArray {
        val S = 720
        val bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val tracks = ids.mapNotNull { Lib.byId(it) }
        val hues = tracks.map { (it.coverHue ?: Momento.hashHue(it.title).toDouble()).toFloat() }.ifEmpty { listOf(290f) }
        // el fondo, con los colores de las canciones
        p.shader = LinearGradient(0f, 0f, S.toFloat(), S.toFloat(), intArrayOf(hslInt(hues[0], .85f, .45f), hslInt(hues.getOrElse(1) { hues[0] + 60 }, .85f, .35f), hslInt(hues.last() + 30, .8f, .2f)), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, S.toFloat(), S.toFloat(), p); p.shader = null
        // las portadas, en mosaico (hasta 4)
        val n = min(4, tracks.size); val cell = S / 2f
        for (i in 0 until n) {
            val f = Lib.coverFile(tracks[i]) ?: continue
            val b = try { BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = 2 }) } catch (e: Throwable) { null } ?: continue
            val x = (i % 2) * cell; val y = (i / 2) * cell
            val side = min(b.width, b.height)
            val srcR = android.graphics.Rect((b.width - side) / 2, (b.height - side) / 2, (b.width + side) / 2, (b.height + side) / 2)
            p.alpha = 210
            c.drawBitmap(b, srcR, RectF(x, y, x + cell, y + cell), p)
            p.alpha = 255
            b.recycle()
        }
        // un velo oscuro abajo y un vinilo
        p.shader = LinearGradient(0f, S * 0.35f, 0f, S.toFloat(), intArrayOf(0x00000000, 0xE0050310.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, S.toFloat(), S.toFloat(), p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = 0x55FFFFFF
        for (k in 0 until 5) c.drawCircle(S * 0.78f, S * 0.24f, S * (0.09f + k * 0.025f), p)
        p.style = Paint.Style.FILL; p.color = hslInt(hues[0], .9f, .62f); c.drawCircle(S * 0.78f, S * 0.24f, S * 0.05f, p)
        // el nombre
        p.color = 0xFFFFFFFF.toInt(); p.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        p.textSize = S * 0.12f; p.letterSpacing = -0.02f
        c.drawText(Nova.djName().uppercase(), S * 0.07f, S * 0.80f, p)
        p.shader = LinearGradient(S * 0.07f, 0f, S * 0.8f, 0f, hslInt(hues[0], .95f, .65f), hslInt(hues[0] - 45, .95f, .7f), Shader.TileMode.CLAMP)
        p.textSize = S * 0.15f
        c.drawText(when (tipo) { "mezcla" -> "MIX"; "mashup" -> "MASHUP"; else -> "REMIX" }, S * 0.07f, S * 0.94f, p); p.shader = null
        val o = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, o); bmp.recycle()
        return o.toByteArray()
    }
    private fun hslInt(h: Float, s: Float, l: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val cc = (1 - kotlin.math.abs(2 * l - 1)) * s; val x = cc * (1 - kotlin.math.abs((hh / 60f) % 2 - 1)); val m = l - cc / 2
        val (r, g, b) = when ((hh / 60).toInt()) { 0 -> Triple(cc, x, 0f); 1 -> Triple(x, cc, 0f); 2 -> Triple(0f, cc, x); 3 -> Triple(0f, x, cc); 4 -> Triple(x, 0f, cc); else -> Triple(cc, 0f, x) }
        return android.graphics.Color.rgb(((r + m) * 255).roundToInt(), ((g + m) * 255).roundToInt(), ((b + m) * 255).roundToInt())
    }

    fun play() { val id = result; if (id.isNotEmpty() && Lib.byId(id) != null) { Ventanas.gone("remix"); Player.playQueue(listOf(id)) } }

    // ---------------------------------------------------------------- 8.0 fase 7 · guardarlo en WAV o FLAC
    /** Si el remix de ahora se puede guardar en WAV o FLAC (su crudo sigue en el móvil hasta el siguiente remix). */
    fun puedeExportar(): Boolean = ultimo?.let { it.id == result && it.crudo.exists() } == true
    /** Borra el crudo del remix anterior (y los que se quedaran de otras veces). */
    private fun olvidaCrudo(act: android.app.Activity) {
        expStop = true
        ultimo = null; expState = ""; expDonde = ""; expFmt = ""; expProg = 0f; expFile = null
        try { act.cacheDir.listFiles()?.forEach { if (it.name.startsWith("remix-crudo")) it.delete() } } catch (ignored: Throwable) { }
    }
    /** Lo vuelve a masterizar desde su crudo (igual que el de la biblioteca, sin pérdida) a WAV o FLAC, en Descargas › Orbita. */
    fun exporta(fmt: String) {
        if (expState == "haciendo" || busy) return
        val u = ultimo
        if (u == null || !u.crudo.exists()) { ultimo = null; Nativo.toast("Para guardarlo así, haz el remix otra vez", 3800); return }
        val act = Nativo.act ?: return
        val f = if (fmt == "flac") "flac" else "wav"
        expState = "haciendo"; expFmt = f; expProg = 0f; expDonde = ""; expStop = false; expFile = null
        Toque.tick()
        Thread({
            var tmpF: File? = null
            try {
                val dir = File(act.cacheDir, "compartir"); dir.mkdirs()
                dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                val name = u.title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().take(90).ifEmpty { "Remix" } + "." + f
                val file = File(dir, name); tmpF = file
                NovaMaster.Toca(u.crudo, u.aj, null).use { src ->
                    val o: NovaMaster.Salida = if (f == "flac") NovaMaster.Flac(file, u.title, Nova.djName()) else NovaMaster.Wav(file)
                    o.use { NovaMaster.vuelca(src, it, NovaMaster.Para { expStop }, NovaMaster.Avance { x -> main.post { if (expState == "haciendo") expProg = x.toFloat() } }, u.frames.toDouble()) }
                }
                if (expStop) throw InterruptedException()
                val where = guardaEnDescargas(act, file, name, if (f == "flac") "audio/flac" else "audio/wav")
                expFile = file; tmpF = null
                Nativo.note("remix: guardado en ${f.uppercase()} (${file.length() / 1024} KB) · $where")
                main.post { expState = "listo"; expDonde = where; expProg = 1f; Nativo.toast("Guardado en $where", 5200) }
            } catch (e: InterruptedException) {
                main.post { if (expState == "haciendo") { expState = ""; expProg = 0f } }
            } catch (e: Throwable) {
                Nativo.note("remix: guardar en $f: $e")
                main.post { expState = "error"; expProg = 0f }
            } finally { tmpF?.delete() }
        }, "orbita-exporta").start()
    }
    private fun guardaEnDescargas(a: android.app.Activity, f: File, name: String, mime: String): String {
        return if (android.os.Build.VERSION.SDK_INT >= 29) {
            val v = android.content.ContentValues()
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Orbita")
            val uri = a.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw IllegalStateException("insert")
            a.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o, 1 shl 16) } } ?: throw IllegalStateException("open")
            // (en tu biblioteca no sale repetido: al leer la música del móvil, Órbita se salta Descargas › Orbita)
            "Descargas › Orbita › $name"
        } else {
            val dir = a.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC) ?: a.filesDir
            dir.mkdirs(); val d = File(dir, name); f.copyTo(d, overwrite = true); d.absolutePath
        }
    }
    /** Compartir el WAV o el FLAC que se acaba de guardar. */
    fun compartirExport() {
        val a = Nativo.act ?: return
        val f = expFile?.takeIf { it.exists() } ?: run { Nativo.toast("Vuelve a guardarlo para compartirlo"); return }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".fileprovider", f)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(if (f.extension == "flac") "audio/flac" else "audio/wav").putExtra(android.content.Intent.EXTRA_STREAM, uri)
            send.clipData = android.content.ClipData.newRawUri(f.name, uri); send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val ch = android.content.Intent.createChooser(send, "Compartir «${f.nameWithoutExtension}»"); ch.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            a.startActivity(ch)
        } catch (e: Throwable) { Nativo.toast("No he podido compartirlo", 3800) }
    }

    // ---------------------------------------------------------------- (pruebas) lo que se puede tocar y ver
    fun onUi(type: String, o: org.json.JSONObject): Boolean {
        when (type) {
            "remixOpen" -> open(o.optString("id").ifEmpty { null })
            "remixPick" -> {
                val a = o.optJSONArray("ids")
                // (8.0 fase 3) titles: primero las de esos títulos y luego otras, hasta n
                val tt = o.optJSONArray("titles")?.let { j -> (0 until j.length()).map { j.getString(it) } } ?: emptyList()
                val first = tt.mapNotNull { ti -> Lib.tracks.firstOrNull { usable(it) && it.title == ti }?.id }
                val ids = if (a != null && a.length() > 0) (0 until a.length()).map { a.getString(it) }.filter { Lib.byId(it) != null }
                    else (first + Lib.tracks.filter { usable(it) && it.id !in first }.map { it.id }).take(o.optInt("n", MIN))
                picked.clear(); picked.addAll(ids.take(if (mashup) 2 else MAX))
            }
            "remixStart" -> start()
            "remixModo" -> pickModo(o.optString("m"))
            "mezclaCrear" -> startMezcla(o.optLong("seed", 0L))
            "mashupCrear" -> startMashup()
            "mashupCambiar" -> swapMash()
            "remixOther" -> other()
            "remixOpts" -> {
                if (!busy) loadOpts()
                o.optString("dur").takeIf { it.isNotEmpty() }?.let { d -> pickDur(d); if (DURS_CAB.any { it.first == d }) pickDurCab(d) }
                o.optString("durCab").takeIf { it.isNotEmpty() }?.let { pickDurCab(it) }
                if (o.has("minPrueba")) minPrueba = o.optDouble("minPrueba", 0.0)
                o.optString("style").takeIf { d -> STYLES.any { it.first == d } }?.let { pickStyle(it) }
                if (o.has("names")) pickNames(o.optBoolean("names"))
                if (o.has("perso")) pickPerso(o.optString("perso"))
                if (o.has("banda")) pickBanda(o.optBoolean("banda", true))
                if (o.has("pide")) ponPide(o.optString("pide"))
            }
            "remixPlay" -> play()
            "remixClose" -> Ventanas.gone("remix")
            "previaPlay" -> Previa.play()
            "remixAgain" -> again()
            "remixCancel" -> cancel()
            "remixOlvida" -> synchronized(heard) { heard.clear() }   // (pruebas) olvidar lo escuchado en memoria: queda lo guardado
            "remixExport" -> exporta(o.optString("fmt", "wav"))
            "remixExportStop" -> expStop = true
            "remixExportShare" -> compartirExport()
            // (8.2 beta 4) los tres pasos, «Que lo haga Nova», las tarjetas, la voz y el retoque por secciones
            "remixPaso" -> { if (o.has("mas")) masOpc = o.optBoolean("mas"); if (!busy && result.isEmpty()) paso = o.optInt("n", paso).coerceIn(1, 2) }
            "remixOpenNova" -> open(o.optString("id").ifEmpty { null }, nova = true)
            "remixNova" -> { if (o.has("frase")) frase = o.optString("frase"); autonomo(frase) }
            "remixTarjeta" -> pickTarjeta(o.optString("id"))
            "remixHabla" -> pickHabla(o.optString("v"))
            "remixVozRx" -> pickVozRx(o.optString("v"))
            "remixSel" -> retoque = o.optInt("k", -1)
            "remixRetoca" -> {
                val que = o.optString("que"); val ss = secciones()
                val k = if (o.has("k")) o.optInt("k") else ss.indexOfFirst { x -> x.k == o.optString("kind") && opcionesDe(x.k).any { it.first == que } }
                if (k >= 0) { retoque = k; retoca(k, que) }
            }
            "remixProyecto" -> abreProyecto(o.optString("id").ifEmpty { result })
            "remixQuitaAntes" -> quitaAntes()
            "remixMenu" -> MenuCancion.open(o.optString("id"))
            else -> return false
        }
        return true
    }
    fun natInfo(): org.json.JSONObject = org.json.JSONObject().put("busy", busy).put("step", step).put("prog", prog.toDouble()).put("result", result)
        .put("picked", org.json.JSONArray(picked.toList())).put("err", err).put("warn", warn.size).put("info", info).put("ms", ms).put("voices", voices)
        .put("rev", rev).put("revText", revText()).put("partitura", partitura)
        .put("dur", Lib.byId(result)?.duration ?: 0.0).put("title", Lib.byId(result)?.title ?: "").put("open", "remix" in Ventanas.stack)
        .put("cover", Lib.byId(result)?.let { t -> Lib.coverFile(t)?.length() } ?: -1L).put("coverErr", coverErr).put("coverUi", coverUi())
        .put("qc", qc).put("qcText", qcText()).put("qcCrea", qcCreaText()).put("haySegunda", haySegunda()).put("segunda", segunda?.plan?.seed ?: -1L).put("vozEstilos", vozEstilos)
        .put("opts", org.json.JSONObject().put("dur", dur).put("durCab", durCab).put("min", minutos()).put("style", style).put("names", names).put("max", MAX).put("perso", perso).put("pide", pide).put("entiende", pideTexto())
            .put("banda", banda).put("minNeed", minNeed()).put("persoNote", persoNote())).put("seed", lastSeed).put("conv", conv)
        .put("accion", if (convierte(picked.size)) "Convertir a ${persoTitulo()}" else "Crear remix").put("heard", synchronized(heard) { heard.size })
        .put("anaHits", anaHits).put("anaSaved", anaCount())
        .put("previa", org.json.JSONObject().put("estado", Previa.estado).put("listaEn", Previa.listaEn).put("esperas", Previa.esperas).put("seg", Previa.segundos()).put("dur", Previa.duracion()))
        .put("exp", org.json.JSONObject().put("puede", puedeExportar()).put("state", expState).put("fmt", expFmt).put("prog", expProg.toDouble()).put("donde", expDonde)
            .put("size", expFile?.length() ?: -1L).put("head", expFile?.let { f -> try { f.inputStream().use { i -> val b = ByteArray(4); i.read(b); String(b, Charsets.US_ASCII) } } catch (e: Throwable) { "" } } ?: "")
            .put("masterMs", masterMs).put("enBiblio", synchronized(Lib) { Lib.tracks.count { it.dev && it.folder == "Orbita" } }).put("scans", Biblio.scans))
        // (8.2 beta 4) los tres pasos, el productor, la línea, la ficha y el proyecto
        .put("paso", paso).put("masOpc", masOpc).put("habla", habla).put("vozRx", vozRx).put("auto", auto).put("frase", frase).put("novaFoco", novaFoco)
        .put("entiendo", org.json.JSONArray(entiende.toList())).put("tarjeta", tarjeta()).put("propone", propone.size).put("linea", lineaInfo()).put("rprog", rprog.toDouble())
        .put("ficha", fichaUi()?.let { f -> org.json.JSONObject().put("genero", f.genero).put("forma", f.forma).put("puntos", f.puntos).put("por", f.por).put("entrada", f.entrada) } ?: org.json.JSONObject())
        .put("proyecto", proyecto?.let { pj -> org.json.JSONObject().put("modo", pj.modo).put("retoques", pj.retoques.size).put("seed", pj.seed).put("auto", pj.auto).put("habla", pj.habla).put("voz", pj.voz).put("n", pj.ids.size) } ?: org.json.JSONObject())
        .put("tieneProyecto", result.isNotEmpty() && tieneProyecto(result)).put("retocado", retocado).put("retoque", retoque).put("antes", antesId)
        // (8.4) la mezcla de DJ: el modo, sus pasos y cómo encaja cada elegida con la anterior
        .put("modo", modo).put("mezcla", lastPlan?.takeIf { it.mezcla }?.let { pl -> org.json.JSONObject().put("pasos", org.json.JSONArray(pl.trans.map { NovaRemix.TNAME.getOrNull(it) ?: "?" })).put("n", pl.order.size) } ?: org.json.JSONObject())
        .put("mashup", org.json.JSONObject().put("plan", lastMash?.let { org.json.JSONObject(it.json()) } ?: org.json.JSONObject()).put("texto", lastMash?.texto() ?: "")
            .put("encaje", if (picked.size == 2) { val a = Lib.byId(picked[0]); val b = Lib.byId(picked[1]); if (a != null && b != null) encajeMash(a, b).nivel else -1 } else -1)
            .put("sepMs", mashSepMs).put("deCache", mashCache).put("voces", Voces.ready()))
        .put("encajes", org.json.JSONArray(picked.toList().zipWithNext().map { (a, b) -> val ta = Lib.byId(a); val tb = Lib.byId(b); if (ta != null && tb != null) encaje(ta, tb).nivel else -1 }))
    /**
     * 8.2 · Nova QC en una frase: lo que dura, si su voz ha pisado a quien canta, si algún efecto cae sobre una voz, si
     * cantan dos a la vez y lo que ha estirado como mucho una canción (vacío si no hay).
     */
    fun qcText(): String {
        val o = try { org.json.JSONObject(qc) } catch (e: Throwable) { return "" }
        fun n1(v: Double) = String.format(java.util.Locale.forLanguageTag("es-ES"), "%.1f", v)
        val dura = o.optDouble("dura", 0.0); val mm = (dura * 60).roundToInt()
        val sb = StringBuilder("${Nova.djName()} QC: dura ${mm / 60}:${Momento.pad(mm % 60)}")
        if (o.optDouble("pide", 0.0) > 0) sb.append(" (pediste ${o.optDouble("pide").roundToInt()} min)")
        sb.append(". ")
        if (o.optInt("sabe") == 0) sb.append(if (o.optInt("de") <= 1) "No he podido saber dónde canta, así que mi voz va donde siempre. " else "No he podido saber dónde canta cada canción, así que mi voz va donde siempre. ")
        else {
            val pisa = o.optDouble("sobreVoz", 0.0); val q = o.optInt("quitadas")
            sb.append(if (pisa < 0.5) "Mi voz no pisa a nadie que cante" else "Mi voz pisa ${n1(pisa)} s a quien canta")
            sb.append(if (q > 0) " ($q ${if (q == 1) "frase me la he callado" else "frases me las he callado"}: no había hueco). " else ". ")
            val fx = o.optInt("efectosSobreVoz"); val dos = o.optDouble("dosVoces", 0.0)
            sb.append(if (fx == 0) "Ningún redoble ni bucle sobre una voz. " else "$fx ${if (fx == 1) "efecto cae" else "efectos caen"} sobre una voz. ")
            sb.append(if (dos < 1) "Nunca cantan dos a la vez. " else "Cantan dos a la vez ${n1(dos)} s. ")
        }
        sb.append("Estiro como mucho un ${n1(o.optDouble("estira", 0.0))} %.")
        if (o.optDouble("silencios", 0.0) > 0) sb.append(" Ojo: ${n1(o.optDouble("silencios"))} s de silencio.")
        return sb.toString()
    }
    /**
     * 8.2 beta 3 · Nova QC, lo creativo (como lo oiría un productor): cuántas versiones hizo y con cuál se queda (y por qué),
     * lo más flojo, lo que ha corregido ella sola y cómo sonó al probarla en corto. Vacío si no hay.
     */
    fun qcCreaText(): String {
        val o = try { org.json.JSONObject(qc) } catch (e: Throwable) { return "" }
        val c = o.optJSONObject("creativa") ?: return ""
        val pts = c.optDouble("puntos", 0.0).roundToInt().coerceIn(0, 100)
        val nv = o.optInt("versiones", 1)
        // (8.2 beta 4 · retocado por secciones: lo que has cambiado, en orden)
        val rts = o.optJSONArray("retoques")
        if (rts != null && rts.length() > 0) {
            val sr = StringBuilder("Lo he retocado como me pediste, sin tocar lo demás (${if (rts.length() == 1) "1 cambio" else "${rts.length()} cambios"}): $pts de 100.")
            for (k in 0 until min(4, rts.length())) sr.append("\n• ").append(rts.optString(k))
            if (rts.length() > 4) sr.append("\n• y ${rts.length() - 4} más")
            return sr.toString()
        }
        val sb = StringBuilder()
        if (nv <= 1) sb.append("Lo creativo, como lo oiría un productor: $pts de 100. Es tu versión: no he cambiado nada.")
        else if (o.optBoolean("otra")) sb.append("Es la segunda de las $nv versiones que probé: $pts de 100.")
        else {
            sb.append("He hecho $nv versiones y me quedo con la ${o.optInt("elegida", 1)}.ª: $pts de 100")
            val por = o.optString("por")
            sb.append(if (por.isNotBlank()) ", porque $por." else ".")
        }
        // (lo más flojo, si algo lo es)
        val flojo = listOf("progresion" to "algún drop podría llegar con más fuerza", "variedad" to "se repite un poco",
            "momentos" to "hay un rato largo sin un momento fuerte", "identidad" to "se parece bastante a uno de tus últimos remixes")
            .filter { c.optDouble(it.first, 1.0) < 0.7 }.minByOrNull { c.optDouble(it.first, 1.0) }
        if (flojo != null) sb.append(if (nv <= 1) " Una idea: ${flojo.second}." else " Lo más flojo: ${flojo.second}.")
        // (lo que ha corregido ella sola: hasta 3)
        val co = o.optJSONArray("correcciones")
        if (co != null && co.length() > 0) {
            sb.append(if (co.length() == 1) "\nLo que he corregido yo sola:" else "\nLo que he corregido yo sola (${co.length()} cosas):")
            for (k in 0 until min(3, co.length())) sb.append("\n• ").append(co.optString(k))
            if (co.length() > 3) sb.append("\n• y ${co.length() - 3} más")
        }
        // (lo que ha probado en corto)
        val pr = o.optJSONArray("pruebas")
        if (pr != null && pr.length() > 0) {
            fun mm(s: Double): String { val x = s.roundToInt(); return "${x / 60}:${Momento.pad(x % 60)}" }
            fun que(j: org.json.JSONObject): String = when (j.optString("que")) {
                "entrada" -> "la entrada"; "vuelta" -> "la vuelta de ${mm(j.optDouble("s"))}"; "drop" -> "el drop de ${mm(j.optDouble("s"))}"; else -> "el paso de ${mm(j.optDouble("s"))}"
            }
            val js = (0 until pr.length()).mapNotNull { pr.optJSONObject(it) }
            val lista = js.map { que(it) }
            val dicho = if (lista.size == 1) lista[0] else lista.dropLast(1).joinToString(", ") + " y " + lista.last()
            val flojas = js.filter { it.optDouble("nota", 1.0) < 0.5 }.map { que(it) }
            sb.append("\nLa he probado en corto ($dicho): ")
            sb.append(if (flojas.isEmpty()) "suena como quería." else (if (flojas.size == 1) flojas[0] else flojas.joinToString(" y ")) + " aún podría pegar más.")
        }
        return sb.toString()
    }
    /** (8.0) La revisión de Nova en una frase (vacío si no hay). */
    fun revText(): String {
        val o = try { org.json.JSONObject(rev) } catch (e: Throwable) { return "" }
        fun n1(v: Double) = String.format(java.util.Locale.forLanguageTag("es-ES"), "%.1f", v)
        if (o.has("obj")) return masterText(o)
        val sb = StringBuilder("Revisado por ${Nova.djName()}: volumen ${n1(o.optDouble("lufs", 0.0))} LUFS, picos ${n1(o.optDouble("pico", 0.0))} dB. ")
        when (o.optString("nota")) {
            "saltos" -> {
                val j = o.optJSONArray("saltos")?.optJSONObject(0)
                if (j != null) { val d = j.optDouble("db"); sb.append("Ojo: la ${j.optInt("a") + 1}.ª suena ${n1(kotlin.math.abs(d))} dB más ${if (d > 0) "fuerte" else "flojo"} que la anterior. ") }
                sb.append("De momento solo lo aviso; más adelante lo corregiré yo sola.")
            }
            "fuerte" -> {
                val a = o.optJSONArray("aplastadas")
                val which = if (a != null && a.length() > 0) " (sobre todo la " + (0 until a.length()).joinToString(", ") { "${a.optInt(it) + 1}.ª" } + ")" else ""
                sb.append("Suena muy apretado$which: el limitador ha tenido que aplastar bastante. De momento solo lo aviso; más adelante lo corregiré yo sola.")
            }
            "flojo" -> sb.append("Suena algo flojo.")
            else -> sb.append("Todo bien: sin picos que saturen ni saltos de volumen entre canciones.")
        }
        return sb.toString()
    }
    /** (8.0 fase 7) La revisión completa y el mastering, en dos o tres frases. */
    private fun masterText(o: org.json.JSONObject): String {
        fun n1(v: Double) = String.format(java.util.Locale.forLanguageTag("es-ES"), "%.1f", v)
        fun ord(i: Int) = "${i + 1}.ª"
        val dj = Nova.djName()
        val obj = o.optDouble("obj", -14.0)
        val sb = StringBuilder("Revisado y masterizado por $dj: ${n1(o.optDouble("lufs"))} LUFS, picos de ${n1(o.optDouble("tp"))} dB")
        sb.append(if (obj > -11) " (fuerte, de club). " else " (como piden las plataformas). ")
        val hecho = ArrayList<String>()
        val cs = o.optJSONArray("correcciones")
        var mono = false
        if (cs != null) for (k in 0 until cs.length()) {
            val c = cs.optJSONObject(k) ?: continue
            val db = c.optDouble("db", 0.0); val i = c.optInt("i", -1)
            when (c.optString("t")) {
                "igualar" -> { val d = c.optDouble("antes", 0.0); hecho.add("he igualado la ${ord(i)}, que sonaba ${n1(kotlin.math.abs(d))} dB más ${if (d > 0) "fuerte" else "floja"}") }
                "paso" -> hecho.add("he bajado el paso a la ${ord(i)}, que se amontonaba (${n1(db)} dB)")
                "graves" -> hecho.add(if (i < 0) "le he quitado graves de sobra (${n1(db)} dB)" else "he quitado los graves de sobra en el paso a la ${ord(i)}, donde se juntaban dos bajos")
                "ancho" -> hecho.add("he cerrado un poco el estéreo, que se anulaba al oírlo en mono")
                "continua" -> hecho.add("he quitado la continua")
                "menos" -> hecho.add("lo he dejado ${n1(db)} dB más bajo para que no distorsione")
                "mono" -> mono = true
            }
        }
        if (mono) hecho.add("he juntado en el centro unos graves que iban en contra")
        if (hecho.isEmpty()) sb.append("Lo he escuchado entero y estaba bien: sin saltos de volumen, sin graves de sobra y sin nada que se anule en mono. Solo le he puesto el volumen y el techo.")
        else sb.append("Lo he escuchado entero y ").append(hecho.joinToString("; ")).append('.')
        val sl = o.optJSONArray("saltos")?.optJSONObject(0)
        if (sl != null) sb.append(" Ojo: la ${ord(sl.optInt("a"))} sigue sonando ${n1(kotlin.math.abs(sl.optDouble("db")))} dB más ${if (sl.optDouble("db") > 0) "fuerte" else "floja"} que la anterior.")
        val pt = o.optJSONObject("partitura")
        if (pt != null && (pt.optInt("semitonos") > 0 || pt.optInt("fuera") > 0)) {
            val l = ArrayList<String>()
            if (pt.optInt("semitonos") > 0) l.add("${pt.optInt("semitonos")} ${if (pt.optInt("semitonos") == 1) "canción sube o baja" else "canciones suben o bajan"} medio tono para casar")
            if (pt.optInt("fuera") > 0) l.add("${pt.optInt("fuera")} con un ritmo muy distinto ${if (pt.optInt("fuera") == 1) "entra" else "entran"} con un corte limpio")
            sb.append(" En la partitura: ").append(l.joinToString(", y ")).append('.')
        }
        return sb.toString()
    }
    /** (pruebas) cómo ve la pantalla la portada del remix: si la tiene, si la ha pedido y si la tiene ya cargada. */
    private fun coverUi(): org.json.JSONObject {
        val t = Lib.byId(result) ?: return org.json.JSONObject()
        fun w(f: File?): Int { if (f == null) return -1; val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.absolutePath, o); return o.outWidth }
        return org.json.JSONObject().put("ui", Player.uiTrack(t).cover).put("bar", Bar.track?.let { it.id == t.id && it.cover }).put("cached", UiState.covers.containsKey(t.id)).put("cachedL", UiState.covers.containsKey(t.id + "|L"))
            .put("asked", UiState.asked.contains(t.id)).put("askedL", UiState.asked.contains(t.id + "|L")).put("w", w(Lib.coverFile(t))).put("wL", w(Lib.bigCoverFile(t)))
            .put("thumb", t.thumb?.toString() ?: "").put("big", t.cover?.toString() ?: "")
    }
}

// ---------------------------------------------------------------- la ventana
internal const val I_REMIX = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M16 4.5l3.5-2"
/** 8.2 beta 4 · «Que lo haga Nova» (el productor): unos destellos. */
internal const val I_PRODUCTOR = "M11 3l1.8 5.2L18 10l-5.2 1.8L11 17l-1.8-5.2L4 10l5.2-1.8zM18.5 14.5l.9 2.1 2.1.9-2.1.9-.9 2.1-.9-2.1-2.1-.9 2.1-.9z"
/** 8.2 beta 4 · «Retocar por secciones»: la línea del remix. */
internal const val I_LINEA = "M3 18h3v-6H3zM8.5 18h3V8h-3zM14 18h3V5h-3zM19.5 18H21v-8h-1.5zM3 21h18"
private const val I_RX_OK = "M5 12.5l4.5 4.5L19 7.5"
private const val I_RX_ABAJO = "M6 9l6 6 6-6"
private const val I_RX_ARRIBA = "M6 15l6-6 6 6"
private const val I_RX_PLAY = "M7 4.5v15l13-7.5z"

/** (8.2 beta 4) 3:25 */
private fun mmRx(s: Double): String { val x = s.roundToInt().coerceAtLeast(0); return "${x / 60}:${Momento.pad(x % 60)}" }

/**
 * 8.2 beta 4 · «Crear un remix» en tres pasos cortos, con los botones abajo: 1 tus canciones (y «Que lo haga Nova»),
 * 2 cómo lo quieres (tarjetas con su dibujo, lo que dura y su voz; lo demás, en «Más opciones») y 3 crear (la línea del
 * remix se dibuja mientras lo hace; al acabar, su ficha, su línea para retocarla por secciones, «Escuchar» y «Otra versión»).
 */
@Composable
internal fun RemixWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
    val fase = if (Remix.busy) 3 else if (Remix.result.isNotEmpty()) 4 else Remix.paso.coerceIn(1, 2)
    val sc = rememberScrollState()
    // (al cambiar de paso, arriba del todo)
    LaunchedEffect(fase) { sc.scrollTo(0) }
    val mez = Remix.mezcla
    val mash = Remix.mashup
    Modal(sk, if (mash) "Crear un mashup" else if (mez) "Crear una mezcla" else "Crear un remix", { if (!Remix.busy) Ventanas.gone("remix") }, scroll = sc, footer = { RemixPie(sk, fase) }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(p.grad), contentAlignment = Alignment.Center) { Ico(I_REMIX, 22f, p.onAccent, sw = 2.2f) }
            Column(Modifier.weight(1f)) {
                T(if (mash) "CREAR UN MASHUP" else if (mez) "CREAR UNA MEZCLA" else "CREAR UN REMIX", 11.2f * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
                T(if (mash) "${Nova.djName()} Mashup" else if (mez) "${Nova.djName()} Mix" else "${Nova.djName()} Remix", 20f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, maxLines = 1)
            }
            BetaTag("Nuevo", sk)
        }
        // (8.4 · remix o mezcla de DJ: mientras eliges, se puede cambiar)
        if (fase <= 2) Box(Modifier.fillMaxWidth().spot("remix-modo")) { Seg(Remix.MODOS, Remix.modo, sk, Modifier.fillMaxWidth(), stretch = true) { Remix.pickModo(it) } }
        // (los pasos: en la Cabina no, allí mandas tú; en la mezcla tampoco, es un solo paso)
        if (!mez && !mash && (fase <= 2 || Remix.paso == 3)) RemixPasos(sk, fase)
        when (fase) {
            3 -> RemixBusy(sk)
            4 -> RemixDone(sk)
            2 -> if (mash) MashupPick(sk) else if (mez) MezclaPick(sk) else RemixComo(sk)
            else -> if (mash) MashupPick(sk) else if (mez) MezclaPick(sk) else RemixPick(sk)
        }
    }
}

/** Los tres pasos, arriba: el de ahora, marcado; los hechos, con su ✓ (se puede volver a ellos). */
@Composable
private fun RemixPasos(sk: Skin, fase: Int) {
    val p = sk.pal
    val n = Remix.picked.size
    Row(Modifier.fillMaxWidth().spot("remix-pasos"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val nombres = listOf("Canciones", if (Remix.auto && fase >= 3) Nova.name() else "Cómo", "Crear")
        for (k in 1..3) {
            val on = if (k == 3) fase >= 3 else fase == k
            val hecho = fase > k && k < 3
            val puede = fase <= 2 && k <= 2 && k != fase && (k == 1 || n >= 1)
            val shape = CircleShape
            Row(Modifier.weight(1f).press(0.96f, enabled = puede) { Remix.irPaso(k) }.clip(shape)
                .then(if (on) Modifier.background(p.grad) else Modifier.background(hole(.2f)).border(sk.b, if (hecho) p.accent.copy(alpha = .55f) else p.line, shape))
                .spot("remix-paso-$k").semantics { contentDescription = "Paso $k: ${nombres[k - 1]}" }.padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                if (hecho) Ico(I_RX_OK, 13f, p.accent, sw = 2.6f)
                else T("$k", Tipo.DETALLE * sk.tk, if (on) p.onAccent else p.faint, family = Mono, weight = FontWeight.Bold, maxLines = 1)
                T(nombres[k - 1], Tipo.DATO * sk.tk, if (on) p.onAccent else if (hecho) p.fg else p.muted, weight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** Lo de abajo de la ventana, que siempre se ve: los botones de cada paso. */
@Composable
private fun RemixPie(sk: Skin, fase: Int) {
    val p = sk.pal
    val n = Remix.picked.size
    when (if ((Remix.mezcla || Remix.mashup) && fase == 2) 1 else fase) {
        1 -> if (Remix.mashup) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(if (n == 0) "Elige la de la voz" else if (n == 1) "Falta la de la música" else "Voz y música elegidas", Tipo.DATO * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                SmallBtn(sk, "Cerrar") { Ventanas.gone("remix") }
            }
            Box(Modifier.fillMaxWidth().spot("mashup-crear")) { Btn("Crear mashup", sk, Modifier.fillMaxWidth(), primary = true, enabled = n == 2, icon = I_REMIX) { Remix.startMashup() } }
        } else if (Remix.mezcla) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(if (n == 0) "Ninguna elegida" else if (n == 1) "1 elegida · falta otra" else "$n de ${Remix.MEZ_MAX}", Tipo.DATO * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                SmallBtn(sk, "Cerrar") { Ventanas.gone("remix") }
            }
            Box(Modifier.fillMaxWidth().spot("mezcla-crear")) { Btn("Crear mezcla", sk, Modifier.fillMaxWidth(), primary = true, enabled = n >= Remix.MEZ_MIN && n <= Remix.MEZ_MAX, icon = I_REMIX) { Remix.startMezcla() } }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(if (n == 0) "Ninguna elegida" else if (n == 1) "1 elegida" else "$n elegidas", Tipo.DATO * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, maxLines = 1)
                SmallBtn(sk, "Cerrar") { Ventanas.gone("remix") }
                // 7.0 beta 2 · o hacerlo tú, en el Estudio
                Box(Modifier.spot("remix-cabina")) { SmallBtn(sk, "Abrir el Estudio", enabled = n >= Cabina.MIN) { Cabina.open(Remix.picked.toList()) } }
            }
            Box(Modifier.fillMaxWidth().spot("remix-siguiente")) { Btn("Siguiente: cómo lo quieres", sk, Modifier.fillMaxWidth(), primary = true, enabled = n >= 1) { Remix.irPaso(2) } }
        }
        2 -> {
            val cv = Remix.convierte(n)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.spot("remix-atras")) { SmallBtn(sk, "Atrás") { Remix.irPaso(1) } }
                Box(Modifier.weight(1f).spot("remix-crear")) {
                    Btn(if (cv) "Convertir a ${Remix.persoTitulo()}" else "Crear remix", sk, Modifier.fillMaxWidth(), primary = true, enabled = n >= Remix.minNeed(), icon = I_REMIX) { Remix.start() }
                }
            }
        }
        3 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Parar") { Remix.cancel() }
            SmallBtn(sk, "Seguir con la música", primary = true) { Ventanas.gone("remix") }
        }
        else -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.spot("remix-otra")) { SmallBtn(sk, "Otra versión", enabled = Remix.lastIds.isNotEmpty()) { Remix.other() } }
            Box(Modifier.weight(1f).spot("remix-escuchar")) {
                Btn("Escuchar", sk, Modifier.fillMaxWidth(), primary = true, enabled = Lib.byId(Remix.result) != null, icon = I_RX_PLAY) { Remix.play() }
            }
        }
    }
}

/** Un título pequeño de sección (en mayúsculas y letra de máquina), con un dato a la derecha. */
@Composable
private fun RxSec(sk: Skin, t: String, dato: String = "") {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        T(t.uppercase(), 11.2f * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
        if (dato.isNotEmpty()) T(dato, Tipo.DETALLE * sk.tk, p.faint, family = Mono, maxLines = 1)
    }
}

// ---------------------------------------------------------------- paso 1 · tus canciones
/** Lo que se le puede decir con un toque (el primero, nada: que te sorprenda). */
private val FRASES_NOVA = listOf("Sorpréndeme" to "", "Para correr" to "para correr", "Para relajarme" to "para relajarme",
    "Melodic techno" to "melodic techno", "Festival" to "festival", "Deep house" to "deep house")

/** «Que lo haga Nova»: una canción (o varias) y una frase, o nada; ella hace todo lo demás. */
@Composable
private fun RemixNova(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    val foco = Remix.novaFoco
    val shape = sk.r(18f)
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(p.accent.copy(alpha = if (foco) .22f else .13f), p.accent2.copy(alpha = if (foco) .15f else .07f))))
        .border(if (foco) sk.b * 2 else sk.b, if (foco) p.accent else p.accent.copy(alpha = .4f), shape).padding(14.dp).spot("remix-nova-panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(p.grad), contentAlignment = Alignment.Center) { Ico(I_PRODUCTOR, 21f, p.onAccent, sw = 1.9f) }
            Column(Modifier.weight(1f)) {
                T("Que lo haga ${Nova.name()}", Tipo.SUB * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                T("Elige una canción (o ninguna: las elige ella), dile qué quieres (o nada) y ella hace todo lo demás.", Tipo.DATO * sk.tk, p.muted, lh = 1.3f)
            }
        }
        Field(Remix.frase, { Remix.frase = it.take(200) }, sk, Modifier.fillMaxWidth().spot("remix-nova-frase"), placeholder = "Ej.: para correr, algo melódico…", mono = false)
        Chips { for ((nm, f) in FRASES_NOVA) Chip(nm, Remix.frase.trim().equals(f, ignoreCase = true), sk, padV = 6.dp, padH = 11.dp) { Remix.frase = f; Toque.tick() } }
        Box(Modifier.fillMaxWidth().spot("remix-nova")) {
            // (8.2 beta 5 · sin elegir nada, también: elige ella las canciones)
            Btn(if (n == 0) "Que lo haga ${Nova.name()}, con todo" else "Que lo haga ${Nova.name()}", sk, Modifier.fillMaxWidth(), primary = true, enabled = !Remix.busy, icon = I_PRODUCTOR) { Remix.autonomo(Remix.frase) }
        }
    }
}

/** Una canción para elegir (tocarla la elige o la quita; el número es su orden). */
@Composable
private fun RemixFila(sk: Skin, t: Track, enc: Remix.Encaje? = null) {
    val p = sk.pal
    val on = t.id in Remix.picked
    val shape = sk.r(12f)
    Row(Modifier.cascadeNext().fillMaxWidth().clip(shape).background(if (on) p.wash else hole(.22f)).border(sk.b, if (on) p.accent.copy(alpha = .6f) else p.line, shape)
        .press(0.98f) { Remix.toggle(t.id) }.spot("remix-c-${t.id}").semantics { contentDescription = (if (on) "Quitar " else "Elegir ") + t.title }
        .padding(horizontal = 8.dp + sk.b, vertical = 6.dp + sk.b), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Cover(Player.uiTrack(t), sk, 38f, 8f)
        Column(Modifier.weight(1f)) {
            T(t.title, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
            T(t.artist, Tipo.DATO * sk.tk, p.muted, maxLines = 1)
            // (8.4 · en la mezcla: cómo encaja después de la última elegida)
            if (enc != null && !on) T(enc.nombre + (if (enc.porque.isNotEmpty()) " · ${enc.porque}" else ""), Tipo.DETALLE * sk.tk,
                when (enc.nivel) { 2 -> p.accent; 1 -> p.fg; 0 -> p.bad.copy(alpha = .85f); else -> p.faint }, weight = if (enc.nivel >= 1) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        }
        Box(Modifier.size(22.dp).clip(CircleShape).then(if (on) Modifier.background(p.grad) else Modifier.border(sk.b * 1.5f, p.line2, CircleShape)), contentAlignment = Alignment.Center) {
            if (on) T("${Remix.picked.indexOf(t.id) + 1}", Tipo.DETALLE * sk.tk, p.onAccent, family = Mono, weight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RemixPick(sk: Skin) {
    val p = sk.pal
    RemixNova(sk)
    if (Remix.err.isNotEmpty()) T(Remix.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    RxSec(sk, "Tus canciones", "de 1 a ${Remix.MAX}")
    RemixElegidas(sk)
    Field(Remix.query, { Remix.query = it }, sk, Modifier.fillMaxWidth(), placeholder = "Buscar en tu biblioteca", mono = false)
    RemixPickLista(sk)
    CabProjects(sk)
}

/** Las elegidas, en orden (tocar una la quita). */
@Composable
private fun RemixElegidas(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    if (n > 0) HFlow(6.dp, 6.dp, Modifier.fillMaxWidth()) {
        for ((i, id) in Remix.picked.withIndex()) {
            val t = Lib.byId(id) ?: continue
            val shape = CircleShape
            Row(Modifier.clip(shape).background(p.wash).border(sk.b, p.accent.copy(alpha = .5f), shape).press { Remix.toggle(id) }
                .semantics { contentDescription = "Quitar ${t.title}" }.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                T("${i + 1}", Tipo.DETALLE * sk.tk, p.accent, family = Mono, weight = FontWeight.Bold)
                T(t.title, Tipo.DATO * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.width(110.dp))
                T("×", Tipo.TEXTO * sk.tk, p.muted, weight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RemixPickLista(sk: Skin) {
    val q = Biblio.norm(Remix.query)
    val all = Biblio.visible().filter { Remix.usable(it) && (q.isEmpty() || Biblio.norm(it.title + " " + it.artist).contains(q)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (all.isEmpty()) Note(if (q.isEmpty()) "Aún no tienes canciones en tu biblioteca para hacer un remix." else "No encuentro ninguna con «${Remix.query}».", sk)
        if (q.isEmpty()) {
            // (8.2 beta 4 · tus favoritas arriba, luego las que te propone Nova por tu gusto y después todas)
            val fav = all.filter { Biblio.liked(it) }.take(8)
            val prop = Remix.propone.mapNotNull { id -> all.firstOrNull { it.id == id } }.filter { it !in fav }.take(6)
            val shown = (fav + prop).map { it.id }.toSet()
            val rest = all.filter { it.id !in shown }
            if (fav.isNotEmpty()) { RxSec(sk, "Tus favoritas"); for (t in fav) RemixFila(sk, t) }
            if (prop.isNotEmpty()) { Box(Modifier.padding(top = 6.dp)) { RxSec(sk, "${Nova.name()} te propone", "por tu gusto") }; for (t in prop) RemixFila(sk, t) }
            if (rest.isNotEmpty()) { if (shown.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { RxSec(sk, "Todas") }; for (t in rest.take(60)) RemixFila(sk, t) }
            if (rest.size > 60) Note("Y ${rest.size - 60} más: busca por el nombre para encontrarlas.", sk)
        } else {
            for (t in all.take(60)) RemixFila(sk, t)
            if (all.size > 60) Note("Y ${all.size - 60} más: busca por el nombre para encontrarlas.", sk)
        }
    }
}

/** 8.4 · Elegir las canciones de la mezcla de DJ (de 2 a 5): con lo bien que encaja cada una después de la última elegida
 *  y una fila «Nova te recomienda» con las que mejor encajan. Las que aún no tienen su análisis se miden en segundo plano. */
@Composable
private fun MezclaPick(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    @Suppress("UNUSED_VARIABLE") val med = Remix.medidas
    Note("Elige de ${Remix.MEZ_MIN} a ${Remix.MEZ_MAX} canciones. ${Nova.djName()} busca el mejor orden y une cada paso como una DJ: en su frase, con el ritmo cuadrado y sin dos voces a la vez.", sk)
    if (Remix.err.isNotEmpty()) T(Remix.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    RxSec(sk, "Tus canciones", "de ${Remix.MEZ_MIN} a ${Remix.MEZ_MAX}")
    RemixElegidas(sk)
    Field(Remix.query, { Remix.query = it }, sk, Modifier.fillMaxWidth(), placeholder = "Buscar en tu biblioteca", mono = false)
    val q = Biblio.norm(Remix.query)
    val all = Biblio.visible().filter { Remix.usable(it) && (q.isEmpty() || Biblio.norm(it.title + " " + it.artist).contains(q)) }
    val fav = all.filter { Biblio.liked(it) }
    val orden = (Remix.picked.mapNotNull { id -> all.firstOrNull { it.id == id } } + fav + all).distinct()
    // (las que se ven arriba, medidas primero)
    LaunchedEffect(orden.take(24).joinToString(",") { it.id }) { Remix.mide(orden) }
    val ref = Remix.picked.lastOrNull()?.let { Lib.byId(it) }
    val lleno = n >= Remix.MEZ_MAX
    fun enc(t: Track): Remix.Encaje? = if (ref == null || lleno || t.id in Remix.picked) null else Remix.encaje(ref, t)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (all.isEmpty()) Note(if (q.isEmpty()) "Aún no tienes canciones en tu biblioteca para hacer una mezcla." else "No encuentro ninguna con «${Remix.query}».", sk)
        val rec = if (q.isEmpty()) Remix.recomiendaMez(all.take(300)) else emptyList()
        if (rec.isNotEmpty() && ref != null) {
            Box(Modifier.fillMaxWidth().spot("mezcla-recom")) { RxSec(sk, "${Nova.name()} te recomienda", "después de «${ref.title.take(18)}»") }
            for ((t, e) in rec) RemixFila(sk, t, e)
        }
        if (lleno) Note("Ya tienes ${Remix.MEZ_MAX}: pocas, pero bien unidas. Quita una para cambiarla.", sk)
        val shown = rec.map { it.first.id }.toSet()
        val lista = (if (q.isEmpty()) (fav + all) else all).distinct().filter { it.id !in shown }
        if (lista.isNotEmpty()) {
            if (shown.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { RxSec(sk, "Todas") }
            for (t in lista.take(60)) RemixFila(sk, t, enc(t))
        }
        if (lista.size > 60) Note("Y ${lista.size - 60} más: busca por el nombre para encontrarlas.", sk)
    }
}

/** 8.4 beta 6 · Elegir el mashup: la canción de la voz y la de la música (dos huecos), cómo encajan, «Cambiar» los papeles
 *  y las que mejor llevan la voz de la primera. */
@Composable
private fun MashupPick(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    @Suppress("UNUSED_VARIABLE") val med = Remix.medidas
    @Suppress("UNUSED_VARIABLE") val vs = Voces.state
    Note("Elige dos canciones: ${Nova.djName()} pone la voz de la primera encima de la música de la segunda, a su ritmo y en su tono, entrando en su compás.", sk)
    if (!Voces.ready()) MashupModelo(sk)
    if (Remix.err.isNotEmpty()) T(Remix.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    val tv = Remix.picked.getOrNull(0)?.let { Lib.byId(it) }
    val tm = Remix.picked.getOrNull(1)?.let { Lib.byId(it) }
    Column(Modifier.fillMaxWidth().spot("mashup-papeles"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MashupHueco(sk, "LA VOZ DE", tv, "Elige la canción que canta")
        MashupHueco(sk, "LA MÚSICA DE", tm, if (tv == null) "Y luego la de la música" else "Ahora, la de la música")
        if (tv != null && tm != null) {
            val e = Remix.encajeMash(tv, tm)
            Row(Modifier.fillMaxWidth().spot("mashup-encaje"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(e.nombre + (if (e.porque.isNotEmpty()) " · ${e.porque}" else ""), Tipo.DATO * sk.tk,
                    when (e.nivel) { 2 -> p.accent; 1 -> p.fg; 0 -> p.bad.copy(alpha = .85f); else -> p.faint }, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.3f)
                Box(Modifier.spot("mashup-cambiar")) { SmallBtn(sk, "Cambiar") { Remix.swapMash() } }
            }
        }
    }
    RxSec(sk, "Tus canciones", "dos")
    Field(Remix.query, { Remix.query = it }, sk, Modifier.fillMaxWidth(), placeholder = "Buscar en tu biblioteca", mono = false)
    val q = Biblio.norm(Remix.query)
    val all = Biblio.visible().filter { Remix.usable(it) && (q.isEmpty() || Biblio.norm(it.title + " " + it.artist).contains(q)) }
    val fav = all.filter { Biblio.liked(it) }
    val orden = (Remix.picked.mapNotNull { id -> all.firstOrNull { it.id == id } } + fav + all).distinct()
    LaunchedEffect(orden.take(24).joinToString(",") { it.id }) { Remix.mide(orden) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (all.isEmpty()) Note(if (q.isEmpty()) "Aún no tienes canciones en tu biblioteca para hacer un mashup." else "No encuentro ninguna con «${Remix.query}».", sk)
        val rec = if (q.isEmpty()) Remix.recomiendaMash(all.take(300)) else emptyList()
        if (rec.isNotEmpty() && tv != null) {
            Box(Modifier.fillMaxWidth().spot("mashup-recom")) { RxSec(sk, "${Nova.name()} te recomienda", "para la voz de «${tv.title.take(18)}»") }
            for ((t, e) in rec) RemixFila(sk, t, e)
        }
        if (n >= 2) Note("Ya tienes las dos. Toca una arriba para quitarla y cambiarla.", sk)
        val shown = rec.map { it.first.id }.toSet()
        val lista = (if (q.isEmpty()) (fav + all) else all).distinct().filter { it.id !in shown }
        if (lista.isNotEmpty()) {
            if (shown.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { RxSec(sk, "Todas") }
            for (t in lista.take(60)) RemixFila(sk, t, if (tv != null && n == 1 && t.id !in Remix.picked) Remix.encajeMash(tv, t) else null)
        }
        if (lista.size > 60) Note("Y ${lista.size - 60} más: busca por el nombre para encontrarlas.", sk)
    }
}

/** 8.4 beta 6 · Un papel del mashup (la voz o la música): su canción (tocarla la quita) o lo que falta por elegir. */
@Composable
private fun MashupHueco(sk: Skin, rol: String, t: Track?, vacio: String) {
    val p = sk.pal
    val shape = sk.r(12f)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (t != null) p.wash else hole(.18f)).border(sk.b, if (t != null) p.accent.copy(alpha = .6f) else p.line, shape)
        .press(0.98f, enabled = t != null) { t?.let { Remix.toggle(it.id) } }.semantics { contentDescription = rol.lowercase() + " " + (t?.title ?: vacio) }
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (t != null) Cover(Player.uiTrack(t), sk, 38f, 8f)
        else Box(Modifier.size(38.dp).clip(sk.r(8f)).border(sk.b * 1.5f, p.line2, sk.r(8f)), contentAlignment = Alignment.Center) { Ico(I_REMIX, 18f, p.faint, sw = 2f) }
        Column(Modifier.weight(1f)) {
            T(rol, 11.2f * sk.tk, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
            T(t?.title ?: vacio, Tipo.SUB * sk.tk, if (t != null) p.fg else p.faint, weight = if (t != null) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        }
        if (t != null) T("×", Tipo.TEXTO * sk.tk, p.muted, weight = FontWeight.Bold)
    }
}

/** 8.4 beta 6 · Sin el separador de voces no hay mashup: se descarga aquí (el mismo del karaoke y de los remix). */
@Composable
private fun MashupModelo(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.accent.copy(alpha = .5f), shape).padding(12.dp).spot("mashup-modelo"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Para separar la voz de la música", Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.Bold)
        T("${Nova.name()} necesita su separador de voces: se descarga una vez (${Voces.MB} MB, mejor con wifi) y funciona sin internet. Es el mismo del karaoke y de los remix.", Tipo.DATO * sk.tk, p.muted, lh = 1.3f)
        when (Voces.state) {
            "bajando", "comprobando" -> T(if (Voces.state == "comprobando") "Comprobando que está entero…" else "Descargando: ${(Voces.prog * 100).roundToInt()} %", Tipo.DATO * sk.tk, p.accent, family = Mono)
            else -> {
                if (Voces.err.isNotEmpty()) T(Voces.err, Tipo.DATO * sk.tk, p.bad)
                Box(Modifier.spot("mashup-bajar")) { SmallBtn(sk, "Descargar (${Voces.MB} MB)", primary = true) { Voces.download() } }
            }
        }
    }
}

// ---------------------------------------------------------------- paso 2 · cómo lo quieres
@Composable
private fun RemixComo(sk: Skin) {
    val p = sk.pal
    val n = Remix.picked.size
    if (Remix.err.isNotEmpty()) T(Remix.err, Tipo.TEXTO * sk.tk, p.bad, weight = FontWeight.SemiBold)
    // pídeselo con tus palabras (arriba del todo)
    RxSec(sk, "Pídeselo con tus palabras")
    Field(Remix.pide, { Remix.ponPide(it) }, sk, Modifier.fillMaxWidth().spot("remix-pide"), placeholder = "Ej.: conviértela en deep house y mantén la voz", mono = false)
    val ent = Remix.pideTexto()
    if (Remix.pide.isNotBlank()) Note(if (ent.isNotEmpty()) "Entiendo: $ent." else "No lo entiendo del todo. Prueba con un género (techno, deep house, festival…), «conviértela en…», «con la voz» o «largo».", sk, color = if (ent.isNotEmpty()) p.accent else null)
    // (8.3 · lo que te recomienda Nova para estas canciones)
    LaunchedEffect(Remix.picked.joinToString(",")) { Remix.recomienda() }
    Remix.recom?.let { r ->
        val usado = Remix.perso == r.perso && Remix.style == r.style
        Row(Modifier.fillMaxWidth().spot("remix-recom"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T("${Nova.name()} te recomienda: ${Remix.persoTitulo(r.perso)}, estilo ${Remix.STYLES.firstOrNull { it.first == r.style }?.second ?: r.style}" + (if (r.porque.isNotEmpty()) ", ${r.porque}." else "."),
              Tipo.DETALLE * sk.tk, p.accent, Modifier.weight(1f))
            if (!usado) SmallBtn(sk, "Usar") { Remix.usaRecom() }
        }
    }
    // o una tarjeta, con su dibujo
    RxSec(sk, "O elige cómo")
    val cur = Remix.tarjeta()
    Column(Modifier.fillMaxWidth().spot("remix-tarjetas"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (fila in Remix.TARJETAS.chunked(2)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in fila) RemixTarjeta(sk, t, cur == t.id, Modifier.weight(1f).fillMaxHeight())
            if (fila.size == 1) Box(Modifier.weight(1f))
        }
    }
    // lo que dura (con una sola canción y un género, lo que dura ella)
    if (Remix.convierte(n)) Note("Con una canción, ${Nova.name()} la convierte entera a ${Remix.persoTitulo()}, con su banda: dura lo que dura ella.", sk, color = p.accent)
    else {
        RxSec(sk, "Duración")
        Seg(Remix.DURS, Remix.dur, sk, stretch = true) { Remix.pickDur(it) }
    }
    // la voz de Nova: cuánto habla y con qué voz
    RxSec(sk, "La voz de ${Nova.name()}")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Lbl("Cuánto habla", sk, Modifier.weight(1f))
        Box(Modifier.spot("remix-habla")) { Seg(Remix.HABLA, Remix.habla, sk, padH = 12.dp) { Remix.pickHabla(it) } }
    }
    if (Remix.habla != "nada") {
        Lbl("Con qué voz", sk)
        Chips(Modifier.spot("remix-vozrx")) { for ((id, nm) in Remix.VOCES_RX) Chip(nm, Remix.vozRx == id, sk, padV = 7.dp, padH = 12.dp) { Remix.pickVozRx(id) } }
        // (8.2 beta 8 · si aún habla con la voz del móvil, su voz natural a un toque: la HD, que se descarga una vez)
        @Suppress("UNUSED_VARIABLE") val vv = VozPropia.ver
        if (!VozPropia.tieneHd()) {
            val dl = VozPropia.dl
            Row(Modifier.fillMaxWidth().spot("remix-voz-hd"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                T(if (dl != null) "Descargando su voz natural: ${if (dl.total > 0) minOf(100, Math.round(dl.done * 100.0 / dl.total).toInt()) else 0} %. Puedes seguir mientras."
                  else "¿Suena robótica? Descarga su voz natural (HD, unos ${VozPropia.mbHd()} MB, mejor con wifi). Funciona sin internet.",
                  Tipo.DETALLE * sk.tk, p.muted, Modifier.weight(1f))
                if (dl == null) SmallBtn(sk, "Descargar") { VozPropia.instalaHd() }
            }
        }
    }
    // lo demás, plegado
    val shape = sk.r(14f)
    Row(Modifier.fillMaxWidth().press(0.98f) { Remix.masOpc = !Remix.masOpc; Toque.tick() }.clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).spot("remix-mas")
        .semantics { contentDescription = "Más opciones" }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        T("Más opciones", Tipo.BOTON * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.ExtraBold, maxLines = 1)
        T("estilo, género, voces…", Tipo.DETALLE * sk.tk, p.faint, family = Mono, maxLines = 1)
        Ico(if (Remix.masOpc) I_RX_ARRIBA else I_RX_ABAJO, 16f, p.muted, sw = 2.2f)
    }
    if (Remix.masOpc) RemixOpts(sk)
    // (lo que falta)
    if (n < Remix.minNeed()) Note(if (n == 1) "Con una sola canción, elige un género con su banda (Festival, Club, House…) y la convierte entera; para un remix, vuelve y elige al menos ${Remix.MIN}."
        else "Para un remix hacen falta al menos ${Remix.MIN} canciones: vuelve al paso 1 o elige un género con su banda.", sk, color = p.bad)
}

/** Una tarjeta de «Cómo lo quieres»: su dibujo, su nombre y su frase. */
@Composable
private fun RemixTarjeta(sk: Skin, t: Remix.Tarjeta, on: Boolean, modifier: Modifier) {
    val p = sk.pal
    val shape = sk.r(16f)
    Column(modifier.press(0.97f) { Remix.pickTarjeta(t.id) }.clip(shape).background(if (on) p.wash else hole(.2f)).border(if (on) sk.b * 2 else sk.b, if (on) p.accent else p.line, shape)
        .spot("remix-tarjeta-${t.id}").semantics { contentDescription = t.nombre + ". " + t.frase }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val a = if (on) p.accent else p.accent.copy(alpha = .7f); val b = if (on) p.accent2 else p.accent2.copy(alpha = .55f)
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(34.dp)) { dibujo(t.id, a, b) }
        T(t.nombre, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
        T(t.frase, Tipo.DETALLE * sk.tk, p.muted, maxLines = 2, lh = 1.3f)
    }
}

/** El dibujo de cada tarjeta (con los colores del tema): lo que suena, en pequeño. */
private fun DrawScope.dibujo(id: String, a: Color, b: Color) {
    val w = size.width; val h = size.height
    val sw = (h * 0.08f).coerceAtLeast(2f)
    fun onda(amp: Float, ciclos: Float, fase: Float, y: Float, c: Color, grosor: Float) {
        val path = Path(); val n = 48
        for (i in 0..n) { val x = w * i / n; val yy = y + amp * kotlin.math.sin((i / n.toFloat()) * ciclos * 2 * Math.PI.toFloat() + fase); if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy) }
        drawPath(path, c, style = Stroke(grosor, cap = StrokeCap.Round))
    }
    when (id) {
        // fiesta: barras que suben y confeti
        "fiesta" -> {
            val hs = floatArrayOf(.35f, .6f, .45f, .85f, .55f, .95f, .7f); val bw = w / 13f
            for (i in hs.indices) { val bh = h * hs[i]; drawRoundRect(if (i % 2 == 0) a else b, Offset(bw * (0.5f + i * 1.8f), h - bh), Size(bw, bh), CornerRadius(bw / 2, bw / 2)) }
            drawCircle(b, h * .06f, Offset(w * .82f, h * .2f)); drawCircle(a, h * .05f, Offset(w * .93f, h * .45f)); drawCircle(b, h * .04f, Offset(w * .88f, h * .75f))
        }
        // festival: haces de luz desde el escenario y el público
        "festival" -> {
            for (i in 0..4) drawLine(if (i % 2 == 0) a.copy(alpha = a.alpha * .6f) else b.copy(alpha = b.alpha * .6f), Offset(w * .5f, h * .05f), Offset(w * (.08f + .21f * i), h * .82f), sw, StrokeCap.Round)
            for (i in 0..9) drawCircle(if (i % 2 == 0) a else b, h * .07f, Offset(w * (.06f + .098f * i), h * .9f))
        }
        // club: el bombo que late (como un altavoz)
        "club" -> {
            val c = Offset(w * .5f, h * .5f)
            for (k in 3 downTo 1) drawCircle(if (k % 2 == 0) b.copy(alpha = b.alpha * .5f) else a.copy(alpha = a.alpha * (.35f + .2f * (3 - k))), h * (.16f * k), c, style = Stroke(sw))
            drawCircle(a, h * .12f, c)
            drawLine(b, Offset(w * .08f, h * .5f), Offset(w * .26f, h * .5f), sw, StrokeCap.Round); drawLine(b, Offset(w * .74f, h * .5f), Offset(w * .92f, h * .5f), sw, StrokeCap.Round)
        }
        // melodic: una onda que respira y un arpegio que sube
        "melodic" -> {
            onda(h * .22f, 1.5f, 0f, h * .55f, a, sw)
            for (i in 0..4) drawCircle(b, h * .07f, Offset(w * (.18f + .16f * i), h * (.78f - .13f * i)))
        }
        // house: el bombo a negras (cuatro iguales) y el charles entre medias
        "house" -> {
            val bw = w / 12f
            for (i in 0..3) { val x = w * (.08f + .24f * i); drawRoundRect(a, Offset(x, h * .3f), Size(bw * 1.3f, h * .62f), CornerRadius(bw / 2, bw / 2)); drawRoundRect(b, Offset(x + bw * 2.2f, h * .62f), Size(bw * .6f, h * .3f), CornerRadius(bw / 3, bw / 3)) }
        }
        // deep house: dos ondas suaves, cálidas
        "deep" -> { onda(h * .14f, 1f, 0f, h * .45f, a, sw); onda(h * .12f, 1.3f, 1.4f, h * .62f, b, sw * .8f) }
        // reguetón: el dembow (tres, tres y dos)
        "regueton" -> {
            for (i in 0..7) { val fuerte = i == 0 || i == 3 || i == 6; drawCircle(if (fuerte) a else b.copy(alpha = b.alpha * .6f), h * (if (fuerte) .2f else .08f), Offset(w * (.07f + .123f * i), h * .55f)) }
        }
        // hip-hop: un vinilo con su brazo
        "hiphop" -> {
            val c = Offset(w * .42f, h * .5f); val r = h * .46f
            drawCircle(a.copy(alpha = a.alpha * .3f), r, c); drawCircle(a, r, c, style = Stroke(sw * .7f)); drawCircle(a.copy(alpha = a.alpha * .55f), r * .62f, c, style = Stroke(sw * .5f))
            drawCircle(b, r * .26f, c)
            drawLine(b, Offset(w * .8f, h * .08f), Offset(w * .58f, h * .62f), sw, StrokeCap.Round)
        }
        // (8.2 beta 6) salsa: dos congas y la clave
        "salsa" -> {
            for (i in 0..1) { val x = w * (.18f + .26f * i); val bw = w * .17f
                drawRoundRect(if (i == 0) a else b, Offset(x, h * .3f), Size(bw, h * .66f), CornerRadius(bw / 3, bw / 3))
                drawOval(if (i == 0) b else a, Offset(x - bw * .05f, h * .2f), Size(bw * 1.1f, h * .2f)) }
            drawLine(a, Offset(w * .7f, h * .2f), Offset(w * .92f, h * .7f), sw, StrokeCap.Round); drawLine(b, Offset(w * .92f, h * .2f), Offset(w * .7f, h * .7f), sw, StrokeCap.Round)
        }
        // cumbia: la guacharaca con sus rayas y su raspador
        "cumbia" -> {
            drawRoundRect(a.copy(alpha = a.alpha * .4f), Offset(w * .08f, h * .38f), Size(w * .7f, h * .3f), CornerRadius(h * .15f, h * .15f))
            for (i in 0..9) drawLine(a, Offset(w * (.14f + .062f * i), h * .4f), Offset(w * (.14f + .062f * i), h * .66f), sw * .6f, StrokeCap.Round)
            drawLine(b, Offset(w * .72f, h * .12f), Offset(w * .92f, h * .86f), sw, StrokeCap.Round)
        }
        // bachata: una guitarra
        "bachata" -> {
            drawCircle(a, h * .26f, Offset(w * .26f, h * .6f)); drawCircle(a, h * .2f, Offset(w * .4f, h * .52f))
            drawCircle(b, h * .08f, Offset(w * .3f, h * .58f))
            drawLine(b, Offset(w * .42f, h * .5f), Offset(w * .9f, h * .22f), sw, StrokeCap.Round)
        }
        // dembow: el bombo a negras y su golpe (en el 4 y el 7)
        "dembow" -> {
            for (i in 0..7) { val x = w * (.07f + .123f * i); val k = i % 2 == 0; val g = i == 1 || i == 3 || i == 5 || i == 7
                if (k) drawRoundRect(a, Offset(x - w * .03f, h * .35f), Size(w * .06f, h * .55f), CornerRadius(w * .03f, w * .03f))
                if (g) drawCircle(b, h * .1f, Offset(x, h * .28f)) }
        }
        // chill: un sol que se pone sobre el mar
        "chill" -> {
            drawArc(b, 180f, 180f, true, Offset(w * .5f - h * .36f, h * .3f), Size(h * .72f, h * .72f))
            drawLine(a, Offset(w * .08f, h * .66f), Offset(w * .92f, h * .66f), sw, StrokeCap.Round)
            drawLine(a.copy(alpha = a.alpha * .6f), Offset(w * .22f, h * .84f), Offset(w * .78f, h * .84f), sw, StrokeCap.Round)
        }
        // ambient: luces suaves que se mezclan
        else -> {
            drawCircle(a.copy(alpha = a.alpha * .35f), h * .42f, Offset(w * .36f, h * .52f)); drawCircle(b.copy(alpha = b.alpha * .35f), h * .36f, Offset(w * .56f, h * .44f))
            drawCircle(a.copy(alpha = a.alpha * .25f), h * .28f, Offset(w * .72f, h * .6f)); drawCircle(b.copy(alpha = b.alpha * .5f), h * .1f, Offset(w * .22f, h * .28f))
        }
    }
}

/** «Más opciones»: el estilo, el género (y su banda), si dice los nombres, las voces separadas y las 4 pistas. */
@Composable
private fun RemixOpts(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-opciones"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl("Estilo", sk)
        Seg(Remix.STYLES, Remix.style, sk, padH = 12.dp) { Remix.pickStyle(it); Remix.pickPerso("") }
        // 8.0 fase 5 · o su personalidad (si eliges una, pincha a su manera). 8.2 beta 2: «Género», con su banda
        Lbl("Género", sk)
        Chips { for ((id, nm) in Remix.PERSOS) Chip(nm, Remix.perso == id, sk, Modifier.spot("remix-perso-" + id.ifEmpty { "ninguna" }), padV = 7.dp, padH = 12.dp) { Remix.pickPerso(id) } }
        Note(if (Remix.perso.isNotEmpty()) Remix.persoNote() else when (Remix.style) {
            "chill" -> "Pasos largos y suaves, sin golpes ni gritos: para relajarse."
            "regueton" -> "Cortes a golpe con frenazo de disco, pasos cortos y más voz de ${Nova.djName()}."
            "electro" -> "Fundidos largos cambiando los graves y subidones antes de lo más fuerte."
            else -> "De todo un poco: fundidos, bucles que suben, filtros y algún corte. La energía sube hasta casi el final."
        }, sk)
        if (Remix.perso.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Con su banda", sk, Modifier.weight(1f))
            Box(Modifier.spot("remix-banda")) { Seg(listOf("si" to "Sí", "no" to "No"), if (Remix.banda) "si" else "no", sk, padH = 12.dp) { Remix.pickBanda(it == "si") } }
        }
        if (Remix.habla == "mucho") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Lbl("Dice el nombre de cada canción", sk, Modifier.weight(1f))
            Seg(listOf("si" to "Sí", "no" to "No"), if (Remix.names) "si" else "no", sk, padH = 12.dp) { Remix.pickNames(it == "si") }
        }
        VocesRow(sk)
        PistasRow(sk)
    }
}

// ---------------------------------------------------------------- paso 3 · crear (mientras lo hace y al acabar)
@Composable
private fun RemixBusy(sk: Skin) {
    val p = sk.pal
    val ss = remember(Remix.linea) { Remix.secciones(Remix.linea) }
    Column(Modifier.fillMaxWidth().spot("remix-busy"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Note(when {
            Remix.proyecto != null -> "${Nova.name()} rehace tu remix con ese cambio, sin tocar lo demás. Puedes cerrar esto y seguir con la música."
            Remix.auto -> "${Nova.name()} lo hace ella sola: escucha, elige, diseña tres versiones y se queda con la mejor. Puedes cerrar esto y seguir con la música."
            Remix.mashup -> "${Nova.djName()} separa la voz y la música de las dos y pone una voz encima de la otra música, a su ritmo, en su tono y entrando en su compás. Puedes cerrar esto y seguir con la música."
            Remix.conv.isNotEmpty() -> "${Nova.djName()} está escuchando tu canción y tocando encima con su banda de ${Remix.conv}, siguiendo sus acordes. Puedes cerrar esto y seguir con la música."
            else -> "${Nova.djName()} está escuchando tus canciones, buscando lo mejor de cada una y mezclándolas. Puedes cerrar esto y seguir con la música."
        }, sk)
        // 7.0 · mientras trabaja, se mueve: unas barras como de ecualizador y la barra de lo que lleva, que avanza suave
        // y con un brillo que la recorre (según «Tu forma de usarla»)
        // (8.4 beta 11) la mascota Nova, pensando mientras lo hace
        if (Mascota.on()) Box(Modifier.fillMaxWidth().spot("remix-mascota"), contentAlignment = Alignment.Center) { NovaMascota(150.dp, toque = true) }
        Trabajando(p.accent, p.accent2, Modifier.fillMaxWidth().height(44.dp).spot("remix-trabajando"))
        T(Remix.step, Tipo.SUB * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 2, num = true)
        val lv = remember { Mov.nivel() }
        val pr by androidx.compose.animation.core.animateFloatAsState(Remix.prog.coerceIn(0.02f, 1f), tween(if (lv == 0) 0 else 600, easing = CURVA), label = "pr")
        val sh = if (lv == 0) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "brillo")
            .animateFloat(-0.3f, 1.3f, androidx.compose.animation.core.infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "sh")
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(ink(.08f))) {
            Box(Modifier.fillMaxWidth(pr).height(10.dp).clip(CircleShape).background(p.grad).drawWithContent {
                drawContent()
                if (sh != null) { val x = sh.value * size.width; drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent), x - 40.dp.toPx(), x + 40.dp.toPx())) }
            })
        }
        // (8.4 beta 4) la mezcla, sonando mientras se hace
        PreviaBox(sk)
        // (8.2 beta 4) lo que entiende de cada canción
        if (Remix.entiende.isNotEmpty()) {
            val shape = sk.r(14f)
            Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-entiende"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RxSec(sk, "Lo que entiendo")
                for (e in Remix.entiende) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(p.accent))
                    T(e, Tipo.DATO * sk.tk, p.fg, Modifier.weight(1f), lh = 1.35f, num = true)
                }
            }
        }
        // (8.2 beta 4) la línea del remix, que se enciende mientras lo mezcla
        if (ss.isNotEmpty()) {
            RxSec(sk, "La línea del remix", Remix.fichaLinea())
            LineaRemix(sk, ss, Remix.rprog, -1, false)
        }
    }
}

/** 8.4 beta 4 · La mezcla de DJ, sonando mientras se hace: «Escuchar ya», pausa y por dónde va (o que espera al paso siguiente). */
@Composable
private fun PreviaBox(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val v = Previa.ver
    val e = Previa.estado
    if (e != "lista" && e != "sonando" && e != "esperando" && e != "pausa") return
    var seg by remember { mutableStateOf(0.0) }
    LaunchedEffect(e) { while (e == "sonando" || e == "esperando") { seg = Previa.segundos(); kotlinx.coroutines.delay(250) }; seg = Previa.segundos() }
    val shape = sk.r(14f)
    Row(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("mezcla-previa"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            T(when (e) {
                "sonando" -> "Sonando mientras la termino"
                "esperando" -> "Un momento: preparando el paso siguiente"
                "pausa" -> "En pausa"
                else -> "Ya la puedes escuchar"
            }, Tipo.TEXTO * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 2)
            T(if (e == "lista") "Sigo mezclando mientras suena; al acabar, la guardo." else "${(seg / 60).toInt()}:${Momento.pad((seg % 60).toInt())} de ${(Previa.duracion() / 60).toInt()}:${Momento.pad((Previa.duracion() % 60).toInt())}",
                Tipo.DATO * sk.tk, p.muted, family = Mono, maxLines = 2)
        }
        Btn(if (e == "sonando" || e == "esperando") "Pausa" else "Escuchar ya", sk, primary = e == "lista" || e == "pausa", icon = if (e == "sonando" || e == "esperando") I_RX_PAUSA else I_RX_PLAY) { Previa.alterna() }
    }
}
private const val I_RX_PAUSA = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"

@Composable
private fun RemixDone(sk: Skin) {
    val p = sk.pal
    val t = Lib.byId(Remix.result)
    if (t == null) { Note("Este remix ya no está en tu biblioteca.", sk); return }
    val ss = remember(Remix.linea) { Remix.secciones(Remix.linea) }
    val pj = Remix.proyecto
    // (lo último que has retocado: si salió, «¡Retocado!»)
    val ok = pj != null && Remix.retocado.isNotEmpty() && pj.retoques.lastOrNull()?.dicho == Remix.retocado
    Column(Modifier.fillMaxWidth().spot("remix-listo"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(Player.uiTrack(t), sk, 64f, 12f)
            Column(Modifier.weight(1f)) {
                T(if (Remix.lastMash != null) "¡Tu mashup está listo!" else if (Remix.lastPlan?.mezcla == true) "¡Tu mezcla está lista!" else if (ok) "¡Retocado!" else if (Remix.conv.isNotEmpty()) "¡Ya suena a ${Remix.conv}!" else "¡Tu remix está listo!", 16.8f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                T(t.title, Tipo.TEXTO * sk.tk, p.muted, maxLines = 3, lh = 1.3f)
                T("${(t.duration / 60).toInt()}:${Momento.pad((t.duration % 60).toInt())} · en tu biblioteca", Tipo.DATO * sk.tk, p.faint, family = Mono, maxLines = 1)
            }
        }
        // (8.2 beta 4) su ficha: género, forma, nota de Nova QC y por qué esta versión
        Remix.fichaUi()?.let { RemixFicha(sk, it) }
        val mz = Remix.lastPlan?.takeIf { it.mezcla }
        val mh = Remix.lastMash
        // (8.4 beta 6 · el mashup: lo que ha hecho, en palabras)
        if (mh != null) Column(Modifier.fillMaxWidth().spot("mashup-texto"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RxSec(sk, "Cómo lo he hecho", when (mh.nivel) { 2 -> "encajan muy bien"; 1 -> "encajan"; else -> "pareja difícil" })
            T(mh.texto(), Tipo.DATO * sk.tk, p.muted, lh = 1.35f)
            if (mh.porque.isNotEmpty()) T("${mh.porque.replaceFirstChar { it.uppercase() }}.", Tipo.DATO * sk.tk, p.faint, lh = 1.35f)
        }
        if (mz != null) {
            // (8.4 · los pasos de la mezcla, en palabras)
            RxSec(sk, "Los pasos", "${mz.order.size} canciones")
            Column(Modifier.fillMaxWidth().spot("mezcla-pasos"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until mz.order.size - 1) {
                    val a = mz.order[i].title.trim().take(24); val b = mz.order[i + 1].title.trim().take(24)
                    T("${i + 1}. «$a» → «$b»: ${Remix.trucoMez(mz, i)}", Tipo.DATO * sk.tk, p.muted, lh = 1.35f)
                }
            }
        }
        // (8.2 beta 4) su línea: toca una parte y Nova la rehace sin tocar lo demás
        if (ss.isNotEmpty()) {
            RxSec(sk, "La línea del remix", if (pj != null) "toca una parte" else "")
            LineaRemix(sk, ss, 1f, Remix.retoque, pj != null)
            if (pj != null) RemixRetoque(sk, ss, ok)
        }
        for (w in Remix.warn) Note("• $w", sk)
        // (8.0) la revisión de Nova
        val rt = Remix.revText()
        if (rt.isNotEmpty()) Box(Modifier.spot("remix-revision")) { Note(rt, sk) }
        // (8.2) Nova QC con detalle: lo que ha medido, lo que ha corregido sola y lo que ha probado en corto (plegado)
        RemixDetalle(sk)
        // (8.0 fase 7) guardarlo en WAV o FLAC, sin pérdida
        if (Remix.puedeExportar()) RemixExport(sk)
        // (8.2 beta 2 · una canción convertida: otra versión es otra banda; el Estudio es para remixes de varias)
        val uno = (Remix.lastPlan?.order?.size ?: 0) < Remix.MIN
        val seg = Remix.haySegunda()
        if (mh != null) Note("¿Y al revés? «Otra versión» pone la voz de «${mh.mus.title.trim().take(30)}» sobre la música de «${mh.voz.title.trim().take(30)}».", sk)
        else if (mz != null) Note("¿No te convence? «Otra versión» la rehace con otro orden u otros trucos en los pasos, sin volver a escuchar nada.", sk)
        else Note("¿No te convence? «Otra versión» " + (if (seg) "te da la segunda de las tres que probé" else if (uno) "la convierte con otra batería, otro bajo y otros acordes de mi banda" else "lo rehace en otro orden y con otros pasos") + ", sin volver a escuchar nada.", sk)
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
            SmallBtn(sk, "Hacer otro") { Remix.again() }
            if (!uno && mz == null && mh == null && Remix.lastPlan != null) Box(Modifier.spot("remix-retocar")) { SmallBtn(sk, "Retocar en el Estudio") { Remix.lastPlan?.let { Cabina.fromPlan(it) } } }
            SmallBtn(sk, "Compartir") { MenuCancion.share(t) }
            if (Remix.antesId.isNotEmpty() && Lib.byId(Remix.antesId) != null) Box(Modifier.spot("remix-quitar-antes")) { SmallBtn(sk, "Quitar el de antes") { Remix.quitaAntes() } }
        }
    }
}

/** La ficha del remix. */
@Composable
private fun RemixFicha(sk: Skin, f: Remix.FichaUi) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-ficha"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("FICHA", 11.2f * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
            if (f.puntos >= 0) Box(Modifier.clip(CircleShape).background(p.grad).padding(horizontal = 9.dp, vertical = 3.dp)) {
                T("${Nova.name()} QC · ${f.puntos}/100", Tipo.DETALLE * sk.tk, p.onAccent, family = Mono, weight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (f.genero.isNotEmpty()) T(f.genero, 18f * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, maxLines = 1)
        T(f.forma, Tipo.DATO * sk.tk, p.muted, family = Mono, lh = 1.4f)
        if (f.entrada.isNotEmpty()) T("Empieza ${f.entrada}.", Tipo.TEXTO * sk.tk, p.muted, lh = 1.4f)
        T(f.por, Tipo.TEXTO * sk.tk, p.fg, lh = 1.4f)
    }
}

/** El retoque: la parte elegida de la línea y lo que se le puede cambiar (o lo que acaba de cambiar). */
@Composable
private fun RemixRetoque(sk: Skin, ss: List<Remix.Sec>, ok: Boolean) {
    val p = sk.pal
    val k = Remix.retoque
    val s = ss.getOrNull(k)
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(if (s != null) p.wash else hole(.14f)).border(sk.b, if (s != null) p.accent.copy(alpha = .5f) else p.line, shape).padding(12.dp).spot("remix-retoque"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Remix.retocado.isNotEmpty()) T(Remix.retocado + ".", Tipo.TEXTO * sk.tk, if (ok) p.accent else p.bad, weight = FontWeight.SemiBold, lh = 1.35f)
        if (s == null) Note("Toca una parte de la línea para cambiarla: ${Nova.name()} la rehace sin tocar lo demás.", sk)
        else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(s.n, Tipo.SUB * sk.tk, p.fg, Modifier.weight(1f, fill = false), weight = FontWeight.ExtraBold, maxLines = 1)
                T("${mmRx(s.t0)} – ${mmRx(s.t1)}", Tipo.DATO * sk.tk, p.muted, family = Mono, maxLines = 1)
            }
            if (s.c.isNotEmpty()) T("Con «${s.c}»", Tipo.DATO * sk.tk, p.muted, maxLines = 1)
            HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
                for ((i, o) in Remix.opcionesDe(s.k).withIndex()) Box(Modifier.spot("remix-retoca-${o.first}")) { SmallBtn(sk, o.second, primary = i == 0) { Remix.retoca(k, o.first) } }
            }
        }
    }
}

/** Nova QC con detalle (plegado): lo que ha medido, sus tres versiones, lo que ha corregido sola y lo que ha probado en corto. */
@Composable
private fun RemixDetalle(sk: Skin) {
    val p = sk.pal
    val qt = Remix.qcText(); val qcr = Remix.qcCreaText()
    if (qt.isEmpty() && qcr.isEmpty()) return
    var abierto by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().press(0.98f) { abierto = !abierto }.spot("remix-detalle").semantics { contentDescription = "Lo que he hecho" }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("Lo que he hecho, con detalle", Tipo.TEXTO * sk.tk, p.accent, Modifier.weight(1f), weight = FontWeight.Bold, maxLines = 1)
            Ico(if (abierto) I_RX_ARRIBA else I_RX_ABAJO, 15f, p.accent, sw = 2.2f)
        }
        if (abierto) {
            if (qcr.isNotEmpty()) Box(Modifier.spot("remix-qc-crea")) { Note(qcr, sk) }
            if (qt.isNotEmpty()) Box(Modifier.spot("remix-qc")) { Note(qt, sk) }
        }
    }
}

/**
 * 8.2 beta 4 · La línea del remix: sus partes en bloques (más altos los drops; la subida, en rampa; el respiro, bajo),
 * encendidas hasta donde va la mezcla. Con [toca], tocar una parte la elige para retocarla.
 */
@Composable
private fun LineaRemix(sk: Skin, ss: List<Remix.Sec>, prog: Float, sel: Int, toca: Boolean) {
    val p = sk.pal
    val total = (ss.lastOrNull()?.t1 ?: 0.0).coerceAtLeast(1.0)
    val cs = sk.r(12f)
    val tap = if (!toca) Modifier else Modifier.pointerInput(ss) {
        detectTapGestures { o ->
            val t = o.x / size.width * total
            val k = ss.indexOfFirst { t >= it.t0 && t < it.t1 }
            Remix.selecciona(if (k < 0) ss.lastIndex else k)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(72.dp).clip(cs).background(hole(.22f)).border(sk.b, p.line, cs).then(tap).spot("remix-linea")
            .semantics { contentDescription = "La línea del remix: " + ss.joinToString(", ") { it.n } }) {
            val pad = 7.dp.toPx(); val gap = 2.dp.toPx()
            val w = size.width; val h = size.height - 2 * pad
            val hecho = prog.coerceIn(0f, 1f) * w
            for ((k, s) in ss.withIndex()) {
                val x0 = (s.t0 / total * w).toFloat() + gap / 2; val x1 = (s.t1 / total * w).toFloat() - gap / 2
                if (x1 - x0 < 1f) continue
                // (lo alto que es al empezar y al acabar)
                val (ya, yb) = when (s.k) {
                    "drop", "estribillo" -> 1f to 1f
                    "subida" -> .42f to .92f
                    "intro" -> .3f to .45f
                    "final" -> .5f to .24f
                    "respiro", "puente" -> .28f to .28f
                    else -> .56f to .56f
                }
                val col = when (s.k) {
                    "drop", "estribillo" -> p.accent
                    "subida" -> p.accent2
                    "respiro", "puente" -> p.muted.copy(alpha = .55f)
                    "intro", "final" -> p.accent2.copy(alpha = .5f)
                    else -> p.accent.copy(alpha = .55f)
                }
                val a = if (x0 < hecho) 1f else .26f
                val path = Path().apply { moveTo(x0, pad + h); lineTo(x0, pad + h * (1f - ya)); lineTo(x1, pad + h * (1f - yb)); lineTo(x1, pad + h); close() }
                drawPath(path, col.copy(alpha = col.alpha * a))
                if (k == sel) drawPath(path, p.fg, style = Stroke(2.dp.toPx()))
            }
            if (prog > 0f && prog < 1f) drawLine(p.fg, Offset(hecho, 0f), Offset(hecho, size.height), 2.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth()) {
            T("0:00", Tipo.DETALLE * sk.tk, p.faint, family = Mono, maxLines = 1)
            Box(Modifier.weight(1f))
            T(mmRx(total), Tipo.DETALLE * sk.tk, p.faint, family = Mono, maxLines = 1)
        }
    }
}

/** 8.0 fase 7 · Guardar el remix en WAV o FLAC (sin pérdida, ya masterizado) en Descargas › Orbita, y compartirlo. */
@Composable
private fun RemixExport(sk: Skin) {
    val p = sk.pal
    val shape = sk.r(14f)
    Column(Modifier.fillMaxWidth().clip(shape).background(hole(.18f)).border(sk.b, p.line, shape).padding(12.dp).spot("remix-exportar"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Lbl("Guárdalo sin pérdida", sk)
        when (Remix.expState) {
            "haciendo" -> {
                Note("Guardándolo en ${Remix.expFmt.uppercase()}… ${(Remix.expProg * 100).roundToInt()} %", sk)
                Box(Modifier.spot("remix-exp-parar")) { SmallBtn(sk, "Parar") { Remix.onUi("remixExportStop", org.json.JSONObject()) } }
            }
            else -> {
                Note(when (Remix.expState) {
                    "listo" -> "Guardado en ${Remix.expDonde}."
                    "error" -> "No he podido guardarlo. Prueba otra vez o mira si te queda sitio en el móvil."
                    else -> "El de tu biblioteca va en AAC, como tus canciones. Aquí lo guardas tal cual sale del mastering, en WAV (el de siempre, ocupa más) o en FLAC (igual de bueno y ocupa la mitad), en Descargas › Orbita."
                }, sk)
                HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
                    Box(Modifier.spot("remix-wav")) { SmallBtn(sk, "Guardar en WAV") { Remix.exporta("wav") } }
                    Box(Modifier.spot("remix-flac")) { SmallBtn(sk, "Guardar en FLAC") { Remix.exporta("flac") } }
                    if (Remix.expState == "listo") Box(Modifier.spot("remix-exp-compartir")) { SmallBtn(sk, "Compartir el ${Remix.expFmt.uppercase()}") { Remix.compartirExport() } }
                }
            }
        }
    }
}
