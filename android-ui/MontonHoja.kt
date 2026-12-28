package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/** 9.0 beta 5 · Unas canciones que van juntas (un artista, un disco, una lista), abiertas en su hoja; y lo que se les hace. */
internal object Montones {
    /** Lo que está abierto y, debajo, de dónde se ha venido (de un artista a su disco, y vuelta con «atrás»). */
    var pila by mutableStateOf<List<Monton>>(emptyList()); private set
    val va: Monton? get() = pila.lastOrNull()
    /** Una lista tuya, cambiándola: moviendo y quitando canciones, y escribiendo su nombre. */
    var edita by mutableStateOf(false); private set
    var nombre by mutableStateOf("")

    fun abre(m: Monton) { listo(); if ("monton" in Ventanas.stack && "monton" !in Hojas.seVan) pila = pila.filter { it.tipo != m.tipo || it.clave != m.clave } + m else { pila = listOf(m); Ventanas.open("monton") } }
    fun atras(): Boolean { if (edita) { listo(); return true }; if (pila.size < 2) return false; pila = pila.dropLast(1); return true }
    fun cambiala(m: Monton) { nombre = m.nombre; edita = true }
    /** Ya está: se guarda el nombre que hayas escrito (lo de mover y quitar se guarda sobre la marcha). */
    fun listo() { if (!edita) return; edita = false; val m = va ?: return; val n = nombre.trim(); val p = lista(m.clave) ?: return; if (n.isNotEmpty() && n != Json.s(p["name"])) Listas.put(LinkedHashMap(p).also { it["name"] = n }) }

    // ================================================================ las listas
    private fun lista(id: String): Map<String, Any?>? = Lib.playlists.firstOrNull { Json.s(it["id"]) == id }
    private fun idsDe(p: Map<String, Any?>): List<String> = (Json.list(p["trackIds"]) ?: emptyList()).map { Json.s(it) }
    /** Las portadas de una lista: las de sus primeras canciones, sin repetir disco. */
    private fun caras(l: List<Track>): List<String> { val c = l.filter { Lib.coverFile(it) != null }; val d = c.distinctBy { if (it.album.isBlank()) it.id else Hallar.llana(it.album) + "|" + Hallar.llana(it.artist) }; return (if (d.size >= 4) d else c.distinctBy { it.id }).take(4).map { it.id } }
    fun de(tipo: String, clave: String, nombre: String, sub: String, ids: List<String>): Monton { val l = ids.mapNotNull { Lib.byId(it) }; return Monton(tipo, clave, nombre, sub, l.map { it.id }, l.sumOf { it.duration }, l.sumOf { it.listenSec }, caras(l)) }
    fun de(p: Map<String, Any?>): Monton = de("lista", Json.s(p["id"]), Json.s(p["name"]).ifBlank { "Sin nombre" }, Json.s(p["description"]), idsDe(p))
    fun de(l: Solas.Hecha): Monton = de("nova", l.clave, l.nombre, l.dice, l.ids)
    /** Las canciones a las que les has dado al corazón, las últimas en llegar delante (null si no hay ninguna). */
    fun favoritas(): Monton? { val l = Lib.tracks.filter { Biblio.liked(it) }; return if (l.isEmpty()) null else de("fav", "fav", "Tus favoritas", "", l.sortedByDescending { it.addedAt }.map { it.id }) }
    fun suyas(): List<Monton> = Lib.playlists.sortedByDescending { maxOf(Json.d(it["createdAt"]), Json.d(it["updatedAt"])) }.map { de(it) }
    /** El mismo montón, como está ahora (null si ya no existe). */
    fun fresco(m: Monton): Monton? = when (m.tipo) {
        "lista" -> lista(m.clave)?.let { de(it) }
        "artista" -> Musica.artistas().firstOrNull { it.clave == m.clave }
        "disco" -> Musica.discos().firstOrNull { it.clave == m.clave }
        "fav" -> favoritas()
        else -> m.ids.filter { Lib.byId(it) != null }.let { l -> if (l.size == m.ids.size) m else if (l.isEmpty()) null else Monton(m.tipo, m.clave, m.nombre, m.sub, l, l.sumOf { Lib.byId(it)!!.duration }, m.seg, m.caras.filter { it in l }) }
    }
    /** Cuándo nació una lista: «Un viernes por la noche». */
    fun nacio(id: String): String = lista(id)?.let { Json.s(it["moment"]) }?.takeIf { it.isNotBlank() }?.let { "Guardada un $it" } ?: ""

    fun suena(m: Monton, azar: Boolean, desde: Int = -1) { if (m.ids.isEmpty()) return; toca(m, azar, desde); cola = UiState.cola; puesta = m.tipo + ":" + m.clave
        dice = when (m.tipo) { "lista" -> "Lista, ${m.nombre}"; "nova" -> "${m.nombre}, de ${Nova.name()}"; "artista" -> "Todo lo de ${m.nombre}"; "disco" -> "Disco, ${m.nombre}"; "fav" -> "Tus favoritas"; "malas" -> "Las que suenan peor"; else -> m.nombre }
    }
    private fun toca(m: Monton, azar: Boolean, desde: Int) {
        val p = if (m.tipo == "lista") lista(m.clave) else null
        // (una mezcla guardada: Nova la presenta con las frases que tenía)
        if (p != null && !azar && desde < 0) { if (Prefs.bool("shuffle", false)) { Prefs.set("shuffle", false); Player.barSync() }; val g = Json.s(p["greeting"]); Player.playQueue(m.ids, 0, "mix", if (g.isNotEmpty()) g to "saludo" else null, (Json.obj(p["intros"]) ?: emptyMap()).mapValues { Json.s(it.value) }); return }
        suenan(m.ids, azar, desde, when (m.tipo) { "lista" -> "mix"; "nova" -> "nova"; else -> "library" })
        if (m.tipo == "nova" && desde < 0) Player.current()?.let { Ordenes.say("${m.nombre}. Empezamos con ${it.title}.") }
    }
    /** Lo último que se ha puesto desde aquí («lista:p3»), y en qué cola: con otra puesta después, ya no es lo que suena. */
    var puesta by mutableStateOf(""); private set
    private var cola = 0; private var dice = ""
    /** De dónde ha salido lo que suena, si se ha puesto desde aquí («Disco, Kora»). */
    fun deDonde(): String = if (puesta.isNotEmpty() && cola == UiState.cola) dice else ""
    fun esta(m: Monton): Boolean = puesta == m.tipo + ":" + m.clave && cola == UiState.cola && UiState.nowId.isNotEmpty()
    /** Su triángulo: la pone o, si ya es la que suena, la para y la sigue. */
    fun pon(m: Monton) { if (esta(m)) Player.toggle() else suena(m, false) }
    /** Una de ellas y, detrás, lo que más se le parece de tu música. */
    fun parecidas(m: Monton) { val id = m.ids.take(12).randomOrNull() ?: return; Player.playQueue(listOf(id) + Cerebro.radioBatch(listOf(id)), 0, "radio", suya = true) }

    private fun cambia(id: String, ids: List<String>) { val p = lista(id) ?: return; Listas.put(LinkedHashMap(p).also { it["trackIds"] = ids; it["updatedAt"] = System.currentTimeMillis() }) }
    // (en la hoja solo se ven las que siguen en tu música: las demás se quedan donde estaban, por si vuelven)
    fun mueve(m: Monton, a: Int, b: Int) { val p = lista(m.clave) ?: return; val o = m.ids.toMutableList().also { it.add(b, it.removeAt(a)) }.iterator(); cambia(m.clave, idsDe(p).map { if (Lib.byId(it) != null && o.hasNext()) o.next() else it }) }
    fun quita(m: Monton, i: Int) {
        val p = lista(m.clave) ?: return; val l = idsDe(p); var n = -1; val k = l.indexOfFirst { if (Lib.byId(it) != null) n++; n == i && Lib.byId(it) != null }; if (k < 0) return
        cambia(m.clave, l.filterIndexed { j, _ -> j != k })
    }
    fun suma(id: String, nuevas: List<String>) { val p = lista(id) ?: return; val l = idsDe(p); val n = nuevas.filter { it !in l }; if (n.isEmpty()) return; cambia(id, l + n); Nativo.toast(if (n.size == 1) "Añadida a «${Json.s(p["name"])}»" else "${n.size} añadidas a «${Json.s(p["name"])}»") }
    fun borra(m: Monton) { edita = false; Lib.playlists.removeAll { Json.s(it["id"]) == m.clave }; Store.delRec("playlists", m.clave); Nativo.onLists(); Nativo.toast("Lista borrada"); if (pila.size > 1) atras() else Hojas.fuera("monton") }
    /** Una lista nueva (vacía, o con unas canciones), y se abre. */
    /** [n], o «n 2», «n 3»… si ya tienes una que se llama así. */
    fun libre(n: String): String { val hay = Lib.playlists.mapTo(HashSet()) { Hallar.llana(Json.s(it["name"])) }; return if (Hallar.llana(n) !in hay) n else (2..999).map { "$n $it" }.first { Hallar.llana(it) !in hay } }
    fun crea(nombre: String, ids: List<String> = emptyList()): String {
        val n = nombre.trim().take(60).ifEmpty { "Lista nueva" }; val id = Listas.uid("p")
        Listas.put(linkedMapOf("id" to id, "name" to n, "description" to "", "trackIds" to ids, "createdAt" to System.currentTimeMillis(), "moment" to Momento.moment().label)); return id
    }
    fun guardaComoTuya(m: Monton) { val id = crea(m.nombre, m.ids); Nativo.toast("Guardada en tus listas"); lista(id)?.let { abre(de(it)) } }
}

@Composable
internal fun MontonHoja(sk: Skin) {
    val queda = remember { arrayOfNulls<Monton>(1) }; val v = Montones.va; Ver.mira(); val n = Ver.n
    val f = remember(v, UiState.tracks, n) { v?.let { Montones.fresco(it) } }; if (f != null) queda[0] = f; val m = f ?: queda[0] ?: return
    LaunchedEffect(f == null) { if (f == null) Hojas.fuera("monton") }
    val lv = Mov.nivel(); val hondo = Montones.pila.size; val antes = remember { intArrayOf(hondo) }; val entra = hondo >= antes[0]; LaunchedEffect(hondo) { antes[0] = hondo }
    Hoja("monton", sk, m.nombre, sc = null) {
        // (de un artista a su disco, y vuelta: uno se va por un lado y el otro llega por el otro)
        AnimatedContent(m, Modifier.fillMaxWidth(), transitionSpec = { val ms = Mov.ms(lv, 300); val s = if (entra) 1 else -1
            if (lv < 2) fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) else ((slideInHorizontally(tween(ms, easing = CURVA)) { it / 3 * s } + fadeIn(tween(ms))) togetherWith (slideOutHorizontally(tween(ms, easing = CURVA)) { -it / 3 * s } + fadeOut(tween(ms / 2)))).using(SizeTransform(false)) }, contentKey = { it.tipo + it.clave }, label = "monton") { Dentro(it, sk, lv) }
    }
}

@Composable
private fun Dentro(m: Monton, sk: Skin, lv: Int) {
    val p = sk.pal; val ls = rememberLazyListState(); val cs = rememberCoroutineScope(); val d = LocalDensity.current.density; val suya = m.tipo == "lista"; val edita = suya && Montones.edita
    val va = remember { arrayOf(m) }; va[0] = m
    // (la misma canción puede estar dos veces en una lista: la segunda lleva su número)
    val claves = remember(m.ids) { val n = HashMap<String, Int>(); m.ids.map { val k = (n[it] ?: 0) + 1; n[it] = k; if (k == 1) it else "$it~$k" } }; val vaClaves = remember { arrayOf(claves) }; vaClaves[0] = claves
    val mu = remember { Mudanza(ls, cs, lv, d, "q:", FILA, { vaClaves[0] }) { a, b -> Montones.mueve(va[0], a, b) } }
    val discos = remember(m) { if (m.tipo != "artista") emptyList() else { val s = m.ids.toHashSet(); Musica.discos().filter { x -> x.ids.size > 1 && x.ids.any { it in s } }.take(20) } }
    // (un artista con discos: las que más escuchas y, enseguida, sus discos)
    var todas by remember { mutableStateOf(false) }; val pocas = if (discos.isEmpty()) 8 else 5; val corta = m.tipo == "artista" && !todas && m.ids.size > pocas + 1; val orden = mu.orden ?: claves; val ve = if (corta) orden.take(pocas) else orden
    val pistas = remember(m) { if (m.tipo != "disco") emptyList() else m.ids.map { Lib.byId(it)?.pista ?: 0 }.let { l -> if (l.all { it > 0 } && l.toSet().size == l.size) l.map { "$it" } else l.indices.map { "${it + 1}" } } }
    val ts = remember(m.ids, UiState.tracks) { val por = UiState.tracks.associateBy { it.id }; m.ids.associateWith { por[it] ?: Lib.byId(it)?.let { t -> Player.uiTrack(t) } } }
    val abajo = (if (UiState.teclado) 12f else Bar.inset.toFloat() + 20f).dp
    Box {
        LazyColumn(Modifier.fillMaxWidth(), ls, PaddingValues(bottom = abajo)) {
            item("#cara") { Cara(m, sk) }
            item("#suena") { if (m.ids.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
                DosBotones(sk, "monton", Modifier.weight(1f)) { Montones.suena(m, it) }
                if (m.tipo == "artista" && !edita) Box(Modifier.size(50.dp).spot("monton-radio").semantics { contentDescription = "Suena ${m.nombre} y lo que se le parece"; role = Role.Button }.press(.9f, feel = true) { Montones.parecidas(m) }.background(ink(.09f), CircleShape), contentAlignment = Alignment.Center) { Dibuja(Dib.RADIO, 22f, p.fg) }
            } }
            if (suya) item("#mandos") { Mandos(m, sk) }
            if (m.tipo == "nova" || m.tipo == "mes" || m.tipo == "dia") item("#mandos") { Row(Modifier.padding(horizontal = 20.dp).padding(top = 10.dp)) { BotonAj("Guardar en tus listas", sk, Modifier.spot("monton-guarda"), dib = Dib.SUMA) { Montones.guardaComoTuya(m) } } }
            item("#aire") { Spacer(Modifier.height(10.dp)) }
            if (m.ids.isEmpty()) item("#nada") { Vacio9("Aún no tiene canciones", "", sk, dib = Dib.MUSICA) { BotonAj("Añadir canciones", sk, Modifier.padding(top = 14.dp).spot("monton-suma"), principal = true, dib = Dib.SUMA) { Sumar.abre(m.clave) } } }
            items(ve.size, { "q:" + ve[it] }, { "fila" }) { k ->
                val q = ve[k]; val i = claves.indexOf(q); val t = ts[m.ids.getOrNull(i) ?: ""]; val hueco = mu.lleva == q
                val mueve = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 180)), if (lv == 1) null else tween(Mov.ms(lv, 260), easing = CURVA), tween(Mov.ms(lv, 140)))
                if (t != null) Box(mueve.graphicsLayer { alpha = if (hueco) 0f else 1f }) { Una(m, t, i, k, pistas.getOrElse(i) { "" }, sk, edita, mu, q) } else Spacer(Modifier.height(1.dp))
            }
            if (corta) item("#todas") { Ancho("Ver las ${m.ids.size}", sk, Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().spot("monton-todas"), alto = 48f, fondo = ink(.08f)) { todas = true } }
            if (discos.isNotEmpty()) item("#discos") {
                Titular(if (discos.size == 1) "Su disco" else "Sus discos", sk, Modifier.padding(start = 20.dp, top = 22.dp, bottom = 10.dp), 20f)
                LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { items(discos, { it.clave }) { x -> Disco9(x, sk, 146f, "monton-disco", suena = UiState.nowId.isNotEmpty() && UiState.nowId in x.ids) { Montones.abre(x) } } }
            }
        }
        // la que llevas con el dedo
        if (mu.lleva.isNotEmpty()) { val q = mu.lleva; val i = claves.indexOf(q); val t = ts[m.ids.getOrNull(i) ?: ""]; if (t != null) Box(Modifier.graphicsLayer { val a = mu.alza.value; translationY = mu.y.floatValue; scaleX = 1f + .02f * a; scaleY = scaleX; shadowElevation = 16 * a * density; shape = RoundedCornerShape((14 * sk.round).dp); clip = false }.background(p.panelSolid, RoundedCornerShape((14 * sk.round).dp)).border(1.5.dp, p.accent.copy(alpha = .6f), RoundedCornerShape((14 * sk.round).dp))) { Una(m, t, i, -1, "", sk, true, mu, q) } }
    }
}

/** Una de sus canciones; cambiando la lista, con la cruz para quitarla y el asa para moverla. */
@Composable
private fun Una(m: Monton, t: UiTrack, i: Int, k: Int, numero: String, sk: Skin, edita: Boolean, mu: Mudanza, q: String) {
    // (de quién es, si no se sabe ya: en un disco solo se dice si no es de quien lo hace, y en un artista se dice de qué disco)
    val p = sk.pal; val otro = remember(t.artist, m) { Hallar.llana(t.artist) != Hallar.llana(if (m.tipo == "disco") m.sub else m.nombre) }
    val quien = if (m.tipo == "disco" && !otro) "" else if (m.tipo == "artista" && !otro) t.album else t.artist.ifBlank { "Sin artista" }
    FilaMusica(sk, t, t.id == UiState.nowId, "monton-$k", detras = if (m.tipo == "artista" && t.plays > 1) "${t.plays} veces" else reloj(t.dur), numero = numero, quien = quien, fin = if (!edita) null else ({
        Row(verticalAlignment = Alignment.CenterVertically) {
            Redondo(Dib.QUITA, "Quitar ${t.title} de la lista", p.muted, "monton-quita-$k", 18f) { Montones.quita(m, i) }
            Box(Modifier.size(44.dp, FILA.dp).spot("monton-asa-$k").semantics { contentDescription = "Mover ${t.title}" }.asaDe(mu, q), contentAlignment = Alignment.Center) { Dibuja(Dib.ASIDERO, 22f, p.muted) }
        }
    })) { if (!edita) Montones.suena(m, false, i) }
}

/** Quién es: su portada, su nombre y lo que hay que saber. */
@Composable
private fun Cara(m: Monton, sk: Skin) {
    val p = sk.pal; val lado = 112f; val tono = remember(m.clave) { tonoDe(m) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(17.dp), Alignment.CenterVertically) {
        if (m.tipo == "disco") Box(Modifier.size((lado * 1.12f).dp, lado.dp)) {
            val d = LocalDensity.current.density; val vinilo = remember(d) { ViniloChico.de((lado * .94f * d).toInt(), d) }; val et = hsl(tono, .75f, .55f); val suena = UiState.nowId.isNotEmpty() && UiState.nowId in m.ids && Bar.playing; val g = pulso(suena)
            Box(Modifier.padding(start = (lado * .18f).dp, top = (lado * .03f).dp).size((lado * .94f).dp).graphicsLayer { rotationZ = if (suena) g() * 60f % 360f else 0f }.drawBehind { drawImage(vinilo); drawCircle(et, size.width * .135f) })
            Caras(m.caras.take(1), m.nombre, tono, sk, Modifier.size(lado.dp).glow(Color(0x66000000), 5.dp, 10.dp, 1.dp, 0.dp).clip(RoundedCornerShape((6f * sk.round).dp)), lado)
        } else CaraDe(m, sk, Modifier.size(lado.dp).clip(if (m.tipo == "artista") CircleShape else sk.r(16f)), lado)
        Column(Modifier.weight(1f).heightIn(min = lado.dp), Arrangement.Center) {
            if (Montones.edita && m.tipo == "lista") NombreDe(sk) else T(m.nombre, 23f * sk.tk, p.fg, Modifier.spot("monton-titulo"), family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.035f, maxLines = 3)
            // (el nombre de quien lo hace lleva a él)
            val quien = if (m.tipo == "disco") remember(m) { Musica.artistas().firstOrNull { it.nombre == m.sub } } else null
            if (m.tipo == "disco") T(m.sub, 15f * sk.tk, if (quien != null) p.accent else p.muted, (if (quien != null) Modifier.semantics { role = Role.Button }.press { Montones.abre(quien) } else Modifier).padding(top = 4.dp), weight = FontWeight.SemiBold, lh = 1.3f, maxLines = 1)
            T(Discoteca.dice(m.ids.size, m.dur), 14.5f * sk.tk, p.muted, Modifier.padding(top = 4.dp), lh = 1.35f)
            if (m.seg >= 600 && (m.tipo == "artista" || m.tipo == "disco")) T(Discoteca.horas(m.seg) + " contigo", 14.5f * sk.tk, p.muted, lh = 1.35f)
            if (m.tipo == "lista") Montones.nacio(m.clave).let { if (it.isNotEmpty()) T(it, 14.5f * sk.tk, p.muted, lh = 1.35f, maxLines = 2) }
        }
    }
    if (m.sub.isNotBlank() && m.tipo != "artista" && m.tipo != "disco") T(m.sub, 15f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp), lh = 1.42f)
}

/** El nombre de una lista tuya, para escribirlo ahí mismo. */
@Composable
private fun NombreDe(sk: Skin) {
    val p = sk.pal; val fm = LocalFocusManager.current; var dentro by remember { mutableStateOf(false) }; val luz = enciende(dentro)
    DisposableEffect(Unit) { onDispose { Montones.listo() } }
    BasicTextField(Montones.nombre, { Montones.nombre = it.replace('\n', ' ').take(60) }, Modifier.fillMaxWidth().spot("monton-nombre").onFocusChanged { dentro = it.isFocused }.semantics { contentDescription = "Nombre de la lista" }
        .drawBehind { val g = 2 * density; drawLine(lerp(ink(.24f), p.accent, luz.value), Offset(0f, size.height - g / 2), Offset(size.width, size.height - g / 2), g, StrokeCap.Round) }.padding(bottom = 5.dp),
        textStyle = style(23f * sk.tk, p.fg, sk.display, sk.displayBold, 1.15f, -.035f), maxLines = 3, cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { fm.clearFocus() }))
}

/** Lo que se le puede hacer a una lista tuya. */
@Composable
private fun Mandos(m: Monton, sk: Skin) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
    if (Montones.edita) {
        val fm = LocalFocusManager.current; BotonAj("Listo", sk, Modifier.spot("monton-listo"), principal = true, dib = Dib.BIEN) { fm.clearFocus(); Montones.listo() }
        BotonSeguro("Borrar la lista", sk, Modifier.spot("monton-borra")) { Montones.borra(m) }
    } else {
        if (m.ids.isNotEmpty()) BotonAj("Añadir canciones", sk, Modifier.spot("monton-suma"), dib = Dib.SUMA) { Sumar.abre(m.clave) }
        BotonAj("Editar", sk, Modifier.spot("monton-edita"), dib = Dib.LAPIZ) { Montones.cambiala(m) }
    }
}

// ================================================================ añadir canciones a una lista
internal object Sumar {
    var lista by mutableStateOf(""); var q by mutableStateOf(""); var son by mutableStateOf<List<String>>(emptyList())
    fun abre(id: String) { lista = id; q = ""; son = emptyList(); Ventanas.open("sumar") }
    fun toca(id: String) { son = if (id in son) son - id else son + id }
    fun listo() { Montones.suma(lista, son); Hojas.fuera("sumar") }
}
@Composable
internal fun SumarHoja(sk: Skin) {
    val p = sk.pal; val ls = rememberLazyListState(); val foco = remember { FocusRequester() }; val q = Sumar.q.trim(); val l = UiState.tracks
    val ya = remember(Sumar.lista, Ver.n) { (Json.list(Lib.playlists.firstOrNull { Json.s(it["id"]) == Sumar.lista }?.get("trackIds")) ?: emptyList()).mapTo(HashSet()) { Json.s(it) } }
    val ve = remember(l, q, ya) { Musica.calculaSuelto(l, q).filter { it.id !in ya } }; LaunchedEffect(q) { ls.scrollToItem(0) }
    Hoja("sumar", sk, "Añadir canciones", if (Sumar.son.isEmpty()) null else ({ BotonPie(sk, if (Sumar.son.size == 1) "Añadir 1 canción" else "Añadir ${Sumar.son.size} canciones", "sumar-listo", Modifier.fillMaxWidth(), principal = true) { Sumar.listo() } }), sc = null) {
        Column(Modifier.padding(horizontal = 20.dp)) { Titular("Añadir canciones", sk, Modifier.padding(bottom = 12.dp)); Buscador(sk, foco, Sumar.q, { Sumar.q = it }, "Título, artista o disco", "Buscar en tu música", "sumar-busca", ink(.08f)) }
        LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp), ls, PaddingValues(bottom = if (Sumar.son.isEmpty()) (Bar.inset.toFloat() + 20f).dp else 6.dp)) {
            if (ve.isEmpty()) item("#nada") { Vacio9(if (q.isEmpty()) "Ya están todas" else "No la encuentro en tu música", "", sk) }
            items(ve.size, { ve[it].id }, { "fila" }) { i -> val t = ve[i]; val on = t.id in Sumar.son
                FilaMusica(sk, t, false, "sumar-$i", q = q, fin = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Marca9(on, sk) } }) { Sumar.toca(t.id) }
            }
        }
    }
}
/** Elegida (con su palomita) o no. */
@Composable
internal fun Marca9(on: Boolean, sk: Skin) {
    val p = sk.pal; val x = androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, tween(if (Mov.nivel() == 0) 0 else 260, easing = REBOTE), label = "marca")
    Box(Modifier.size(26.dp).drawBehind { val g = 2 * density; drawCircle(ink(.28f), size.width / 2 - g / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(g)); val v = x.value; if (v > 0f) drawCircle(cssLinear(120f, size, 0f to p.accent, 1f to p.accent2), size.width / 2 * v.coerceAtMost(1.1f)) }, contentAlignment = Alignment.Center) {
        Dibuja(Dib.BIEN, 16f, p.onAccent, Modifier.graphicsLayer { val v = x.value; alpha = v.coerceIn(0f, 1f); scaleX = v; scaleY = v }, sw = 3f)
    }
}

// ================================================================ una lista nueva
@Composable
internal fun NuevaListaHoja(sk: Skin) {
    fun crea(n: String) { val id = Montones.crea(n); Hojas.fuera("nuevalista"); Lib.playlists.firstOrNull { Json.s(it["id"]) == id }?.let { Montones.abre(Montones.de(it)) }; Sumar.abre(id) }
    Hoja("nuevalista", sk, "Lista nueva") {
        Titular("Lista nueva", sk, Modifier.padding(bottom = 14.dp))
        CampoAj("", "Cómo se llama", sk, Modifier.spot("nueva-nombre"), max = 60, vacioVale = false, escribe = true) { crea(it) }
        val ideas = remember { val ya = Lib.playlists.mapTo(HashSet()) { Hallar.llana(Json.s(it["name"])) }; listOf("Para el coche", "Fiesta", "Para entrenar", "En la ducha", "Dormir").filter { Hallar.llana(it) !in ya } }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).sangra(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) { for ((i, n) in ideas.withIndex()) BotonAj(n, sk, Modifier.spot("nueva-idea-$i")) { crea(n) } }
        RenglonAj(Dib.CHISPA, "Que la haga ${Nova.name()}", "Dile cómo la quieres y elige las canciones por ti", sk, Modifier.padding(top = 16.dp).spot("nueva-nova").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Ventanas.gone("nuevalista"); Ventanas.open("mezcla") }) { Dibuja(Dib.SIGUE, 20f, sk.pal.muted) }
        RenglonAj(Dib.OLA, "Dibuja tu noche", "Traza con el dedo cómo sube y baja, y se rellena con tus canciones", sk, Modifier.spot("nueva-noche").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Ventanas.gone("nuevalista"); Ventanas.open(Velada.VENTANA) }) { Dibuja(Dib.SIGUE, 20f, sk.pal.muted) }
    }
}

// ================================================================ traer música
/** De dónde puede venir tu música: la del móvil, unos archivos, lo que cantes tú y las de prueba. */
@Composable
internal fun TraerHoja(sk: Skin) {
    val p = sk.pal; val como = UiState.musica; val st = como.permiso; val n = como.delMovil; val malas = como.malas; Ver.mira()
    Hoja("traer", sk, "Traer música") {
        Titular("Traer música", sk, Modifier.padding(bottom = 6.dp))
        RenglonAj(Dib.MUSICA, "La de tu móvil", if (como.buscando) "Buscando canciones…" else if (st == "granted") Discoteca.canciones(n) + (if (n == 1) " conectada" else " conectadas") + ". Las nuevas aparecen solas" else if (st == "denied") "No hay permiso. Actívalo en Ajustes del móvil › Apps › Órbita › Permisos › Música y audio" else "Órbita la reproduce sin copiarla ni ocupar más", sk, primero = true) {
            BotonAj(if (st == "granted") "Actualizar" else "Conectar", sk, Modifier.spot("traer-movil"), principal = st != "granted", activo = !como.buscando) { Biblio.connect() }
        }
        RenglonAj(Dib.COPIA, "Elegir archivos", "Se guardan dentro de Órbita, tal cual, con su título y su portada", sk) { BotonAj("Elegir", sk, Modifier.spot("traer-archivos")) { Biblio.pick() } }
        RenglonAj(Dib.MIC, "Cantada por ti", "Trae una grabación o grábate", sk) { BotonAj("Tu voz", sk, Modifier.spot("traer-voz")) { Ventanas.gone("traer"); Nativo.go("voz") } }
        val hay = como.prueba
        RenglonAj(Dib.CHISPA, "Canciones de prueba", "Para probar Órbita sin música tuya", sk, Modifier.spot("traer-prueba").semantics(mergeDescendants = true) { role = Role.Switch }.press(.98f, feel = true) { Biblio.toggleDemos() }) { Interruptor(sk, hay, ink(.18f)) }
        if (malas > 0) RenglonAj(Dib.SONIDO, if (malas == 1) "Una canción con poca calidad" else "$malas canciones con poca calidad", "Qué les pasa y cómo conseguirlas mejor", sk, Modifier.spot("traer-malas").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Ventanas.gone("traer"); Musica.abreMalas() }) { Dibuja(Dib.SIGUE, 20f, p.muted) }
    }
}
