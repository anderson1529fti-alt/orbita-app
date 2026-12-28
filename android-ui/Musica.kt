package __PACKAGE__

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 9.0 beta 5 · «Música»: tus canciones, a la vista nada más entrar. Arriba se elige qué se ve (canciones, artistas, discos, favoritas…),
 * debajo se ponen en su orden o barajadas, y ya las canciones. Traer más va en el «+», y lo que haya que avisar, en un solo renglón.
 */
internal object Musica {
    val lupa = Lupa()
    /** Lo que se ve: qué, en qué orden y con qué buscado; sus canciones o sus montones. */
    class Visto(val ver: String, val orden: String, val q: String, val filas: List<UiTrack>, val montones: List<Monton>) {
        val seg = filas.sumOf { it.dur }; val ids by lazy { filas.map { it.id } }; private val tope = montones.maxOfOrNull { it.seg } ?: 0.0
        /** Hasta dónde llega la órbita de un artista: entera, la del que más has escuchado. */
        fun peso(m: Monton): Float = if (tope <= 0.0) 0f else sqrt(m.seg / tope).toFloat()
    }
    val ORDEN = listOf("recent" to "Recientes", "title" to "Título", "artist" to "Artista", "plays" to "Más escuchadas")
    val ORDEN_M = listOf("plays" to "Más escuchados", "az" to "De la A a la Z", "n" to "Con más canciones")
    /** Los discos de una sola canción también se ven (si no, van detrás de un botón). */
    var sueltos by mutableStateOf(false)

    fun ver(): String = UiState.filter.ifEmpty { "all" }
    fun junta(ver: String): Boolean = ver == "artists" || ver == "albums"
    fun mira(k: String) { UiState.filter = k; sueltos = false; UiState.send("pref") { it.put("filter", k) } }
    fun orden(ver: String): String = when (ver) { "artists" -> Prefs.str("sortArt", "plays"); "albums" -> Prefs.str("sortDis", "plays"); else -> UiState.sort.ifEmpty { "recent" } }
    fun ordena(ver: String, k: String) {
        if (junta(ver)) { Prefs.set(if (ver == "artists") "sortArt" else "sortDis", k); Ver.bump() } else { UiState.sort = k; UiState.send("pref") { it.put("sort", k) } }
    }
    fun fichas(l: List<UiTrack>): List<Pair<String, String>> {
        val o = arrayListOf("all" to "Canciones", "artists" to "Artistas", "albums" to "Discos", "liked" to "Favoritas")
        if (l.any { it.mine }) o.add("mine" to "Tu voz"); if (l.any { it.dev } && l.any { !it.dev && !it.demo }) o.add("dev" to "Del móvil")
        return o
    }

    private val llaves = ConcurrentHashMap<String, String>()
    private fun llave(s: String): String = llaves.getOrPut(s) { Discoteca.llave(s) }
    fun tema(t: UiTrack): Tema { val x = Lib.byId(t.id); return Tema(t.id, t.title, t.artist, t.album, t.folder, x?.pista ?: 0, t.dur, t.added.toLong(), t.plays, x?.listenSec ?: 0.0, t.cover) }
    // (repartir las canciones entre sus artistas y sus discos se hace una vez; cambiar el orden o buscar no lo repite)
    private class Reparte(val de: List<UiTrack>) { val temas by lazy { de.map { tema(it) } }; val artistas by lazy { Discoteca.artistas(temas) }; val discos by lazy { Discoteca.discos(temas) } }
    @Volatile private var reparto: Reparte? = null
    private fun reparto(l: List<UiTrack>): Reparte = reparto?.takeIf { it.de === l } ?: Reparte(l).also { reparto = it }
    fun artistas(l: List<UiTrack> = UiState.tracks): List<Monton> = reparto(l).artistas
    fun discos(l: List<UiTrack> = UiState.tracks): List<Monton> = reparto(l).discos

    @Volatile private var ultimo: Visto? = null; @Volatile private var de: List<UiTrack>? = null
    fun calcula(l: List<UiTrack>, ver: String, orden: String, q: String): Visto {
        val v = if (junta(ver)) {
            val m = if (ver == "artists") artistas(l) else discos(l); val por = m.associateBy { it.clave }
            Visto(ver, orden, q, emptyList(), if (q.isBlank()) Discoteca.ordena(m, orden) else Hallar.canciones(q, m.map { Buscada(it.clave, it.nombre, if (it.tipo == "disco") it.sub else "", "", it.seg.toFloat()) }).mapNotNull { por[it] })
        } else {
            val f = when (ver) { "liked" -> l.filter { it.liked }; "mine" -> l.filter { it.mine }; "dev" -> l.filter { it.dev }; else -> l }
            Visto(ver, orden, q, if (q.isBlank()) ordenadas(f, orden) else { val por = f.associateBy { it.id }; Hallar.canciones(q, f.map { Buscada(it.id, it.title, it.artist, it.album, it.plays.toFloat()) }).mapNotNull { por[it] } }, emptyList())
        }
        ultimo = v; de = l; return v
    }
    private fun ordenadas(l: List<UiTrack>, orden: String): List<UiTrack> = l.sortedWith(when (orden) {
        "title" -> compareBy<UiTrack> { llave(it.title) }.thenBy { llave(it.artist) }
        "artist" -> compareBy<UiTrack> { it.artist.isBlank() }.thenBy { llave(it.artist) }.thenBy { llave(it.title) }
        "plays" -> compareByDescending<UiTrack> { it.plays }.thenByDescending { it.last }.thenBy { llave(it.title) }
        else -> compareBy<UiTrack> { it.demo }.thenByDescending { it.added }   // (las de prueba, al final)
    })
    /** Toda tu música para elegir de ella: la más nueva delante o, con algo escrito, lo que más se parece. */
    fun calculaSuelto(l: List<UiTrack>, q: String): List<UiTrack> = if (q.isBlank()) ordenadas(l, "recent") else { val por = l.associateBy { it.id }; Hallar.canciones(q, l.map { Buscada(it.id, it.title, it.artist, it.album, it.plays.toFloat()) }).mapNotNull { por[it] } }
    /** Lo último que se vio (o, la primera vez, lo de ahora): para no enseñar la pantalla vacía ni un momento. */
    fun ya(l: List<UiTrack>, ver: String, orden: String, q: String): Visto = ultimo?.takeIf { de === l && it.ver == ver && it.orden == orden && it.q == q } ?: calcula(l, ver, orden, q)
    suspend fun prepara(l: List<UiTrack>, ver: String, orden: String, q: String): Visto = ultimo?.takeIf { de === l && it.ver == ver && it.orden == orden && it.q == q } ?: if (l.size < 200) calcula(l, ver, orden, q) else withContext(Dispatchers.Default) { calcula(l, ver, orden, q) }

    /** El renglón de aviso de ahora, si hay algo que decir. */
    fun aviso(): Aviso9? = UiState.musica.let { m -> Discoteca.aviso(m.permiso, m.buscando, m.malas, Prefs.num("malasVistas", 0.0).toInt(), Lib.tracks.count { !it.demo }, m.delMovil) }
    fun malas(): List<Track> = Lib.tracks.filter { Biblio.mala(it) }
    /** Las de poca calidad, juntas y con lo que les pasa (y ya no se vuelve a avisar de ellas). */
    fun abreMalas() {
        val l = malas(); Prefs.set("malasVistas", l.size); Ver.bump(); if (l.isEmpty()) return
        Montones.abre(Monton("malas", "malas", "Con poca calidad", "La pérdida viene del propio archivo (suele pasar con conversores de YouTube) y Órbita no puede recuperarla. Para que suenen bien, consíguelas en MP3 de 256 a 320 kbps, M4A de 256 o FLAC.", l.map { it.id }, l.sumOf { it.duration }))
    }
    fun atiende(a: Aviso9) { when (a.clave) { "malas" -> abreMalas(); "conecta" -> Biblio.connect(); "ajustes" -> Ventanas.open("traer") } }

    /** (pruebas) lo que hay y lo que se está viendo */
    fun natInfo(): JSONObject {
        val v = Biblio.visible(); val m = UiState.musica; val u = ultimo
        return JSONObject().put("n", v.size).put("seg", v.sumOf { it.duration }).put("delMovil", m.delMovil).put("permiso", m.permiso).put("buscando", m.buscando).put("malas", m.malas).put("aviso", aviso()?.clave ?: "")
            .put("ver", ver()).put("orden", orden(ver())).put("lupa", lupa.on).put("q", lupa.q).put("filas", JSONArray(u?.filas?.take(30)?.map { it.title } ?: emptyList<String>())).put("montones", JSONArray(u?.montones?.take(30)?.map { it.nombre } ?: emptyList<String>()))
            .put("abierto", JSONArray(Montones.pila.map { it.tipo + ":" + it.nombre })).put("dentro", JSONArray(Montones.va?.let { Montones.fresco(it) }?.ids?.take(30)?.map { Lib.byId(it)?.title ?: "" } ?: emptyList<String>()))
    }
}

@Composable
internal fun MusicaScreen() {
    val sk = rememberSkin(); val l = UiState.list; val d = LocalDensity.current.density; val fm = LocalFocusManager.current; val lv = Mov.nivel()
    val tracks = UiState.tracks; val ver = Musica.ver(); Ver.mira(); val orden = Musica.orden(ver); val q = Musica.lupa.q.trim()
    val v by produceState(remember { Musica.ya(tracks, ver, orden, q) }, tracks, ver, orden, q) { value = Musica.prepara(tracks, ver, orden, q) }
    // (al elegir otra cosa, desde arriba y con lo nuevo entrando uno detrás de otro)
    val antes = remember { arrayOf(v.ver, v.orden, v.q) }; val cambia = antes[0] != v.ver || antes[1] != v.orden || antes[2] != v.q
    if (cambia) { if (antes[0] != v.ver) Cascada.enter(); antes[0] = v.ver; antes[1] = v.orden; antes[2] = v.q; if (l.firstVisibleItemIndex > 0 || l.firstVisibleItemScrollOffset > 0) l.requestScrollToItem(0) }
    val fichas = remember(tracks) { Musica.fichas(tracks) }; val suyas = remember(tracks) { tracks.any { !it.demo } }
    val n = Ver.n; val hayAviso = remember(tracks, n, UiState.musica) { if (suyas) Musica.aviso() else null }; val aviso = hayAviso?.takeIf { !Musica.lupa.on }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = maxWidth.value; val junta = Musica.junta(v.ver); val fijas = 1 + (if (!suyas) 1 else 0) + (if (aviso != null) 1 else 0) + (if (!junta && v.filas.isNotEmpty() && v.q.isEmpty()) 1 else 0) + 1
        LazyColumn(Modifier.fillMaxSize(), l, PaddingValues(top = DINTEL.dp, bottom = Tubo.viewBottom() + 8.dp)) {
            item("#fichas") { Fichitas(fichas, ver, sk, "mus", Modifier.padding(top = 2.dp, bottom = 12.dp)) { fm.clearFocus(); Musica.mira(it) } }
            if (!suyas) item("#trae") { Invita(sk, Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) }
            if (aviso != null) item("#aviso") { Aviso(aviso, sk, if (lv == 0) Modifier else Modifier.animateItem()) }
            if (!junta && v.filas.isNotEmpty() && v.q.isEmpty()) item("#suena") { DosBotones(sk, "mus", Modifier.padding(horizontal = 20.dp)) { suenan(v.ids, it) } }
            if (v.q.isEmpty() || v.filas.isNotEmpty() || v.montones.isNotEmpty()) item("#orden") { Cuantas(v, sk) }
            if (junta) montones(v, sk, ancho, lv) else {
                if (v.filas.isEmpty()) item("#nada") { Nada(v, sk) }
                items(v.filas.size, { "t:" + v.filas[it].id }, { "fila" }) { i ->
                    val t = v.filas[i]; val mueve = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 200)), if (lv == 1) null else tween(Mov.ms(lv, 320), easing = CURVA), tween(Mov.ms(lv, 140)))
                    FilaMusica(sk, t, t.id == UiState.nowId, "mus-$i", mueve.cascade(i), if (v.orden == "plays" && t.plays > 0) (if (t.plays == 1) "1 vez" else "${t.plays} veces") else reloj(t.dur), q = v.q, corazon = v.ver != "liked") { fm.clearFocus(); suenan(v.ids, false, i) }
                }
            }
        }
        if (!junta) Corredera(sk, l, fijas, v.filas.size, DINTEL + 6f, Tubo.viewBottom().value + 6f, "mus-corre") { i -> v.filas.getOrNull(i)?.let { Discoteca.tramo(Tema(it.id, it.title, it.artist, alta = it.added.toLong(), veces = it.plays), v.orden) } ?: "" }
        Dintel(sk, "Música", { l.subida(d) }, Musica.lupa, "Buscar en tu música", "mus") { Redondo(Dib.SUMA, "Traer más música", sk.pal.fg, "mus-mas", 23f) { Ventanas.open("traer") } }
        ToastHost(sk, Modifier.align(Alignment.BottomCenter))
    }
}

/** «214 canciones, 12 h 24 min» y, a la derecha, su orden. */
@Composable
private fun Cuantas(v: Musica.Visto, sk: Skin) {
    val p = sk.pal; val n = if (Musica.junta(v.ver)) v.montones.size else v.filas.size
    val dice = when (v.ver) { "artists" -> if (n == 1) "1 artista" else "$n artistas"; "albums" -> if (n == 1) "1 disco" else "$n discos"; else -> if (v.q.isEmpty()) Discoteca.dice(n, v.seg) else Discoteca.canciones(n) }
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(start = 20.dp, end = 14.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        T(dice, 14.5f * sk.tk, p.muted, Modifier.weight(1f).spot("mus-cuantas"), weight = FontWeight.Medium, lh = 1.3f, maxLines = 1)
        if (n > 1 && v.q.isEmpty()) Ordenar(if (Musica.junta(v.ver)) Musica.ORDEN_M else Musica.ORDEN, v.orden, sk, "mus-orden") { Musica.ordena(v.ver, it) }
    }
}

/** Los artistas en redondo o los discos en sus fundas, en filas de las que quepan. */
private fun LazyListScope.montones(v: Musica.Visto, sk: Skin, ancho: Float, lv: Int) {
    val discos = v.ver == "albums"; val llenos = Discoteca.llenos(v.montones); val parte = discos && v.q.isEmpty() && llenos > 0 && llenos < v.montones.size
    val ve = if (parte && !Musica.sueltos) v.montones.take(llenos) else v.montones; val hueco = if (discos) 14f else 12f; val lados = 20f
    val n = if (discos) max(2, ((ancho - 2 * lados + hueco) / (168 + hueco)).toInt()) else max(3, ((ancho - 2 * lados + hueco) / (112 + hueco)).toInt()); val lado = (ancho - 2 * lados - hueco * (n - 1)) / n
    if (ve.isEmpty()) item("#nada") { Nada(v, sk) }
    val filas = ve.chunked(n)
    items(filas.size, { v.ver + ":" + filas[it][0].clave }, { v.ver }) { i ->
        Row(Modifier.then(if (lv == 0) Modifier else Modifier.animateItem()).fillMaxWidth().padding(horizontal = lados.dp).padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(hueco.dp)) {
            filas[i].forEachIndexed { j, m ->
                val suena = UiState.nowId.isNotEmpty() && UiState.nowId in m.ids
                if (discos) Disco9(m, sk, lado, "mus-d-${i * n + j}", Modifier.cascade(i * n + j), suena) { Montones.abre(m) } else Artista9(m, v.peso(m), sk, lado, "mus-a-${i * n + j}", Modifier.cascade(i * n + j), suena) { Montones.abre(m) }
            }
        }
    }
    if (parte && !Musica.sueltos) item("#sueltos") { val k = v.montones.size - llenos; Ancho(if (k == 1) "Ver otro con una sola canción" else "Ver $k más, de una sola canción", sk, Modifier.padding(horizontal = 20.dp).padding(top = 6.dp).fillMaxWidth().spot("mus-sueltos"), alto = 50f, fondo = ink(.08f)) { Musica.sueltos = true } }
}

/** Una biblioteca sin nada suyo: cómo traer la música. */
@Composable
private fun Invita(sk: Skin, modifier: Modifier) {
    val p = sk.pal; val como = UiState.musica; val negado = como.permiso == "denied"
    Column(modifier.fillMaxWidth().recuadro(sk, true).padding(20.dp)) {
        T("Trae tu música", 21f * sk.tk, p.fg, Modifier.semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f)
        T(if (negado) "Órbita no tiene permiso para ver la música del móvil. Actívalo en Ajustes del móvil › Apps › Órbita › Permisos › Música y audio." else "Órbita puede reproducir todas las canciones que ya tienes en el móvil, sin copiarlas ni ocupar más.", 15f * sk.tk, p.muted, Modifier.padding(top = 6.dp, bottom = 16.dp), lh = 1.4f)
        BotonDib(if (como.buscando) "Buscando…" else "Conectar la del móvil", Dib.MUSICA, sk, "mus-conecta", Modifier.fillMaxWidth(), true) { Biblio.connect() }
        Spacer(Modifier.height(10.dp)); BotonDib("Elegir archivos", Dib.COPIA, sk, "mus-elige", Modifier.fillMaxWidth()) { Biblio.pick() }
    }
}

/** Lo que hay que saber, en un renglón, y su botón. */
@Composable
private fun Aviso(a: Aviso9, sk: Skin, modifier: Modifier) {
    val p = sk.pal; val malas = a.clave == "malas"
    Row(modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth().heightIn(min = 46.dp).background(ink(.06f), CircleShape).padding(start = 16.dp, end = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (a.clave == "busca") Trabajando(p.accent, p.accent2, Modifier.size(16.dp)) else Spacer(Modifier.size(8.dp).background(if (malas) p.bad else p.accent, CircleShape))
        T(a.dice, 14.5f * sk.tk, p.fg, Modifier.weight(1f).padding(vertical = 9.dp), weight = FontWeight.Medium, lh = 1.3f, maxLines = 2)
        if (malas) Redondo(Dib.QUITA, "Ya lo sé", p.muted, "mus-aviso-no", 16f) { Prefs.set("malasVistas", Musica.malas().size); Ver.bump() }
        if (a.boton.isNotEmpty()) Box(Modifier.height(36.dp).spot("mus-aviso").semantics { role = Role.Button }.press(feel = true) { Musica.atiende(a) }.clip(CircleShape).background(p.accent.copy(alpha = .18f)).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) { T(a.boton, 14.5f * sk.tk, p.accent, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1) }
    }
}

@Composable
private fun Nada(v: Musica.Visto, sk: Skin) {
    if (v.q.isNotEmpty()) { Vacio9("No lo encuentro en tu música", "Prueba con menos letras o búscalo fuera.", sk, dib = Dib.BUSCAR) { BotonAj("Buscar «${v.q.take(22)}» fuera", sk, Modifier.padding(top = 16.dp).spot("mus-fuera")) { val q = v.q; Musica.lupa.cierra(); Buscar.otraVez(q) } }; return }
    when (v.ver) {
        "liked" -> Vacio9("Aún no tienes favoritas", "Toca el corazón de una canción, en el reproductor o en sus tres puntos, y aparecerá aquí.", sk, dib = Dibujo(Dib.CORAZON))
        "mine" -> Vacio9("Nada cantado por ti, todavía", "Lo que grabes en «Tu voz» o en el Karaoke vendrá aquí.", sk, dib = Dib.MIC)
        "artists" -> Vacio9("Sin artistas", "Cuando traigas música, aquí estará quién la canta.", sk, dib = Dib.TU)
        "albums" -> Vacio9("Sin discos", "Tus canciones no dicen de qué disco son. Se puede escribir en «Cambiar sus datos», en los tres puntos de cada una.", sk, dib = Dib.TONOS)
        else -> Vacio9("Aquí no hay música", "Tráela con el «+» de arriba.", sk, dib = Dib.MUSICA)
    }
}
