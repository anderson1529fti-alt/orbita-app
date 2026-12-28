package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Fase 4, parte 2 · Las ventanas de la Órbita nativa: cuáles están abiertas, cómo llegan y cómo se van. 9.0 beta 5 · El reproductor está en
 * AhoraSuena.kt; su cola, en ColaHoja.kt, y el menú de una canción y lo que abre, en MenuHoja.kt.
 */
object Ventanas {
    /** Las que están abiertas, de la de abajo a la de arriba. */
    var stack by mutableStateOf(listOf<String>()); private set
    /** 9.0 · Las que se dibujan: las abiertas y, un momento más, las que se acaban de cerrar, que se van con su animación ([Pila]). */
    internal var puestas by mutableStateOf(listOf<Puesta>()); private set
    private var vez = 0
    /** Lo que cambia y hay que volver a pintar (cada ventana mira su número). */
    var gen by mutableIntStateOf(0)
    /** La canción que se edita (y lo que se ha escrito). */
    var editId by mutableStateOf("")
    /** Qué se edita: una canción («track») o el nombre de una grabación de «Tu voz» («clip»). */
    var editKind by mutableStateOf("track")
    var editTitle by mutableStateOf(""); var editArtist by mutableStateOf(""); var editAlbum by mutableStateOf("")
    /** La portada nueva elegida (bytes) o «quitar» (null con [editCoverSet]). */
    var editCover: ByteArray? = null; var editCoverSet by mutableStateOf(false)
    var editCoverGen by mutableIntStateOf(0)
    /** El reproductor: cuánto está abierto (0 cerrado, 1 abierto) mientras se arrastra o se anima. */
    val npP = Animatable(0f)
    var npOpen by mutableStateOf(false)
    /** En el reproductor: la letra o el visualizador en lugar de la portada. */
    var lyOn by mutableStateOf(false)
    var vizOn by mutableStateOf(false)

    fun open(id: String) {
        if (id == "np" && Previa.manda()) { open("mezcladj"); return }   // (9.0 · la sesión que se está haciendo, en su hoja)
        if (id == "np" && !Player.has()) { Player.toggle(); return }
        // (6.2 beta 7 · con dos columnas el reproductor ya está a la vista, a la derecha)
        if (id == "np" && Dos.on) return
        Hojas.olvida(id); if (id == "parati") Inicio.prepara()
        puestas = Pila.abre(puestas, id, ++vez); stack = Pila.abiertas(puestas)
        if (id == "np") npOpen = true
        gen++
        Nativo.ui?.nativoWin(true); Nativo.barras()
        if (id == "np") Tubo.place() else Tubo.capa()
    }

    fun close(id: String) {
        if (id == "np") { Tapa.fuera(); npOpen = false; Tubo.place(); return }   // (se va con su animación; al acabar, [gone])
        if (id in Hojas.IDS) { Hojas.fuera(id); return }
        gone(id)
    }

    /** 6.2 beta 7 · Se ve el reproductor: abierto encima o, con dos columnas, a la derecha. */
    fun npShown(): Boolean = Dos.on || ("np" in stack && npOpen)
    /** Abierto del todo (o a la derecha, con dos columnas). */
    fun npFull(): Boolean = Dos.on || npP.value >= 0.999f

    fun gone(id: String) {
        // (8.4 beta 15 · lo de debajo, a la vista antes de quitarla, si sin ella ya no queda tapado del todo)
        if (!Tapa.tapada(stack - id)) Tapa.fuera()
        // (9.0 · se queda un momento, yéndose; el karaoke de su apartado no es una ventana, y tumbado se va con el giro de la pantalla)
        val anda = id in stack && Pila.tarda(id) > 0 && Mov.nivel() > 0 && Nativo.awake && !Intro.up && !(id == "karaoke" && (Canta.enTab || Karaoke.girada))
        puestas = Pila.cierra(puestas, id, anda); stack = Pila.abiertas(puestas); Hojas.olvida(id)
        if (id == "karaoke") { Karaoke.parar(); Canta.enTab = false; Canta.pedida = false }
        if (stack.isEmpty()) Nativo.ui?.nativoWin(false)
        Nativo.barras()
        if (id == "np") Tubo.place() else Tubo.capa()
    }
    /** La que se estaba yendo ya no se ve (sin [n], ninguna de ellas: la capa se hace de nuevo). */
    fun quita(n: Int = -1) {
        puestas = if (n < 0) puestas.filter { !it.va } else Pila.fuera(puestas, n)
        if (puestas.isEmpty()) Nativo.ui?.nativoWin(false, teclado = false)
        Tubo.capa()
    }

    fun refresh(id: String) {
        gen++
        if (id == "imp") { if (Biblio.job != null) { if ("imp" !in stack) open("imp") } else if ("imp" in stack) gone("imp") }
    }

    fun openEdit(id: String) {
        val t = Lib.byId(id) ?: return
        editKind = "track"; editId = id; editTitle = t.title; editArtist = t.artist; editAlbum = t.album; editCover = null; editCoverSet = false
        open("edit")
    }
    /** «ly-edit»: pegar o cambiar la letra de una canción. */
    var lyEditId = ""; var lyEditTitle = ""
    var lyText by mutableStateOf("")
    fun openLyEdit(t: Track) {
        lyEditId = t.id; lyEditTitle = t.title
        // (8.4 beta 10 · desde el karaoke puede no ser la que suena: entonces, la guardada)
        val r = Letras.rec?.takeIf { Letras.forId == t.id } ?: Json.obj(Json.parseOr(Store.rec("lyrics", t.id), null))
        lyText = if (r != null && !Json.b(r["none"])) Json.s(r["synced"]).ifEmpty { Json.s(r["plain"]) } else ""
        open("lyedit")
    }
    /** «clip-rename»: el nombre de una grabación (la misma ventana, solo con el título). */
    fun openClipEdit(id: String) {
        val c = Json.obj(Json.parseOr(Store.rec("voice", id), null)) ?: return
        editKind = "clip"; editId = id; editTitle = Json.s(c["label"]); editCover = null; editCoverSet = false
        open("edit")
    }

    fun saveEdit() {
        if (editKind == "clip") {
            val m = LinkedHashMap(Json.obj(Json.parseOr(Store.rec("voice", editId), null)) ?: run { close("edit"); return })
            m["label"] = editTitle.trim().take(60).ifEmpty { Json.s(m["label"]) }
            Store.putRec("voice", editId, Json.str(m)); Ver.bump(); close("edit"); return
        }
        val t = Lib.byId(editId) ?: run { close("edit"); return }
        t.title = editTitle.trim().ifEmpty { t.title }; t.artist = editArtist.trim().ifEmpty { "Artista desconocido" }; t.album = editAlbum.trim()
        t.edited = true
        val nc = editCover; val set = editCoverSet
        Biblio.io.execute {
            if (set) Biblio.setCover(t, nc)
            Biblio.save(t)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                olvidaPortada(t.id)
                Nativo.libraryChanged(); if (Player.current() === t) { Player.barSync(); Nativo.look(true); Nativo.bgSync() }
                Nativo.toast("Guardado")
            }
        }
        close("edit")
    }

    fun pickCover() {
        val a = Nativo.act as? androidx.activity.ComponentActivity ?: return
        val i = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("image/*")
        Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), i) { r ->
            val u = r.data?.data ?: return@launch
            Biblio.io.execute {
                val b = try { a.contentResolver.openInputStream(u)?.use { it.readBytes() } } catch (t: Throwable) { null }
                android.os.Handler(android.os.Looper.getMainLooper()).post { if (b != null) { editCover = b; editCoverSet = true; editCoverGen++ } }
            }
        }
    }

    /** Lo que se toca en las ventanas (devuelve si era suyo). */
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "np-close" -> close("np")
            "q-jump" -> Player.jumpTo(o.optInt("i"))
            "q-up" -> Player.queueUp(o.optInt("i"))
            "q-del" -> Player.queueDel(o.optInt("i"))
            "sleep" -> { Player.setSleep(o.optString("v")); if (o.optString("v") != "off") close("sleep") }
            "sleep-close" -> close("sleep")
            "imp-stop" -> Biblio.stopImport()
            // 6.2 · (para las pruebas) cerrar una ventana y la velocidad
            "win-close" -> close(o.optString("id"))
            "speed" -> MenuCancion.changeSpeed(o.optDouble("v", 1.0).toFloat())
            else -> return false
        }
        return true
    }

    /** «Atrás» del móvil: cierra la de arriba (devuelve si había alguna). */
    fun back(): Boolean {
        val top = stack.lastOrNull { it != "imp" } ?: return false
        if (top == "alarm") return true
        if (top == "recap") { RcWin.close(); return true }
        if (top == "onb") { Bienvenida.back(); return true }
        // (8.4 beta 14 · en el karaoke, primero se cierran sus opciones o se deja la práctica)
        if (top == "karaoke") { if (!Karaoke.atras()) Canta.cierra(); return true }
        if (top == "viz" && VizCtl.panel) { VizCtl.panel = false; return true }   // (9.0 · primero, sus ajustes)
        if (top == "mezcladj" && MezclaDj.atras()) return true   // (9.0 · eligiendo canciones: a lo que proponía Nova)
        if (top == "remix" && RemixDuo.atras()) return true      // (9.0 beta 4 · lo mismo en el remix, y de «¿Cómo lo quieres?» a las cartas)
        if (top == "monton" && Montones.atras()) return true    // (9.0 beta 5 · de un disco a su artista, o a dejar de cambiar la lista)
        if (top == "cabina" && Cabina.vuelve()) return true      // (9.0 beta 4 · en el Estudio, primero lo que esté abierto)
        close(top); return true
    }
}

/**
 * 8.4 beta 15 · Lo que queda tapado del todo. Con una ventana que tapa toda la pantalla (el karaoke, el Estudio de DJ, el
 * resumen, el visualizador grande, la bienvenida, el despertador, o el reproductor abierto del todo y quieto), lo de debajo
 * (el fondo, la barra y la pantalla) no se ve: deja de dibujarse y de moverse, y la ventana de encima va más suelta. Vuelve
 * a verse justo antes de que la ventana se aparte (al cerrarla o al empezar a bajar el reproductor con el dedo), así que
 * por fuera no cambia nada.
 */
internal object Tapa {
    /** Lo de debajo, escondido: el fondo, la barra y la pantalla no se dibujan ni se mueven. */
    var on by mutableStateOf(false); private set
    /** (para las pruebas) cuántas veces se ha escondido, y si se ha apagado para medir cuánto ahorra */
    @Volatile var veces = 0; private set
    @Volatile var apagada = false
    /** Si ahora mismo hay una ventana que lo tapa todo (el reproductor, abierto del todo y sin moverse). */
    fun tapada(st: List<String> = Ventanas.stack): Boolean {
        if (apagada) return false
        // (9.0 · cantando en su apartado, la función va en la propia pantalla: no hay ninguna ventana encima)
        if (st.any { it in Pila.GRANDES && !(it == "karaoke" && Canta.aqui()) }) return true
        return !Dos.on && "np" in st && Ventanas.npOpen && !NpMove.dragging && !Ventanas.npP.isRunning && Ventanas.npP.value >= 0.9995f
    }
    /** Hay encima una de las que tapan todo con sus propios colores, siempre a oscuras. */
    fun opaca(): Boolean = Ventanas.stack.any { it in Pila.GRANDES }
    /** Que se esconda (lo pide la capa de las ventanas cuando ya lleva un rato tapada del todo). */
    fun esconde() { if (!on) { on = true; veces++ }; Nativo.ui?.tapar(true) }
    /** Que se vea otra vez: antes de que la ventana de encima se aparte (al cerrarla o al empezar a moverla). */
    fun fuera() { if (on) on = false; Nativo.ui?.tapar(false) }
}

/** La capa de las ventanas (encima de todo). */
@Composable
fun NatWindows() {
    val sk = rememberSkin()
    val list = Ventanas.stack
    // 8.4 beta 15 · con una ventana que lo tapa todo desde hace medio segundo (y la entrada de Órbita ya fuera), lo de
    // debajo deja de dibujarse; si deja de taparlo sin pasar por cerrarla (no debería), vuelve a verse
    if (list.isNotEmpty()) LaunchedEffect(Unit) {
        var desde = 0L
        while (true) {
            reposa(250)
            val now = android.os.SystemClock.uptimeMillis()
            if (Tapa.tapada() && !Intro.up && Intro.drawn != 0L) {
                if (desde == 0L) desde = now
                if (now - desde >= 500L && (!Tapa.on || Nativo.ui?.tapado == false)) Tapa.esconde()
            } else { desde = 0L; if (Tapa.on || Nativo.ui?.tapado == true) Tapa.fuera() }
        }
    }
    Box(Modifier.fillMaxSize()) {
        val puestas = Ventanas.puestas
        for ((i, w) in puestas.withIndex()) key(w.n) {
            // 9.0 · cada una llega y se va con su animación: las que tapan todo, aquí; las hojas y el reproductor, por su cuenta
            val lv = remember { Mov.nivel() }; val grande = w.id in Pila.GRANDES
            val sale = remember { Animatable(0f) }; val llega = remember { Animatable(if (lv == 0 || !grande || w.id == "karaoke" || Intro.up) 1f else 0f) }
            if (llega.value < 1f) LaunchedEffect(Unit) { llega.animateTo(1f, tween(Mov.ms(lv, 340), easing = CURVA)) }
            if (w.va) LaunchedEffect(Unit) { sale.animateTo(1f, tween(Mov.ms(lv, Pila.tarda(w.id)), easing = LinearEasing)); Ventanas.quita(w.n) }
            CompositionLocalProvider(LocalSale provides sale.asState(), LocalEncima provides puestas.drop(i + 1).none { it.id in Pila.GRANDES && !it.va }) {
                Box(Modifier.fillMaxSize().then(if (grande) Modifier.telaGrande({ llega.value }, { sale.value }, lv) else Modifier).then(if (w.va) Modifier.yaNo() else Modifier), contentAlignment = Alignment.BottomCenter) { Ventana(w.id, sk) }
            }
        }
        // (9.0 · con el reproductor o la bienvenida, los avisos bajan de arriba: donde salían tapaban los botones)
        if (list.any { it == "np" || it == "onb" }) ToastHost(sk, Modifier.align(Alignment.TopCenter).padding(top = (Nativo.topInset() + 54f).dp), arriba = true)
        else if (list.any { it != "imp" }) ToastHost(sk, Modifier.align(Alignment.BottomCenter).padding(bottom = (190f + Bar.inset.toFloat() - 10f).dp))
    }
}

/** 9.0 · Cuánto se ha ido ya la ventana en la que se está (de 0, puesta, a 1, ya no se ve). La lee quien dibuja, así que nada se rehace. */
internal val LocalSale = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }
/** 9.0 beta 4 · Dentro de una ventana a la que nada tapa: aunque lo de debajo esté quieto ([Tapa]), lo suyo se ve y se mueve. */
internal val LocalEncima = staticCompositionLocalOf { false }

/** 9.0 · Una ventana que ocupa toda la pantalla: llega creciendo un poco desde abajo y, al cerrarla, se encoge y se apaga dejando ver lo de detrás. */
private fun Modifier.telaGrande(llega: () -> Float, sale: () -> Float, lv: Int): Modifier = this.graphicsLayer {
    val a = llega(); val s = sale(); if (a >= 1f && s <= 0f) return@graphicsLayer
    alpha = min(1f, a * 1.7f) * Pila.queda(s)
    if (lv < 2) return@graphicsLayer
    val f = if (lv == 3) 1.5f else 1f; val e = CURVA.transform(s); val k = 1f - f * (.05f * (1f - a) + .08f * e)
    scaleX = k; scaleY = k; translationY = f * ((1f - a) * 26f + e * 20f).dp.toPx()
    shape = RoundedCornerShape(28.dp); clip = true
}

@Composable
private fun Ventana(id: String, sk: Skin) {
    when (id) {
        "np" -> NpWindow(sk)
        "sleep" -> DormirHoja(sk)
        "edit" -> EditaHoja(sk)
        "imp" -> ImportPill(sk)
        // (6.2 beta 8 · estas, siempre oscuras: también con el modo claro)
        "alarm" -> AlarmWindow(remember(sk) { sk.dark() })
        "viz" -> VizFullWindow(remember(sk) { sk.dark() })
        "recap" -> RecapWindow(remember(sk) { sk.dark() })
        "news" -> NovedadesHoja(sk)
        "lyedit" -> LetraHoja(sk)
        "onb" -> OnbWindow(remember(sk) { sk.dark() })
        // 6.2 · el menú «⋮» de la canción y lo que abre; 9.0 beta 5 · y la cola
        "more" -> MenuHoja(sk)
        "addlist" -> ListaHoja(sk)
        "speed" -> VelHoja(sk)
        "miniviz" -> VisualHoja(sk)
        "cola" -> ColaHoja(sk)
        // 7.0 b2 · la Cabina de DJ
        "cabina" -> EstudioVentana(sk)
        // 7.0 b4 · lo que Nova sabe de ti
        "saber" -> SaberHoja(sk)
        // el karaoke (9.0 · en su apartado va en la propia pantalla)
        "karaoke" -> if (!Canta.aqui()) CantaVentana(sk)
        // 9.0 · las hojas de «Ahora»
        "mezcladj" -> MezclaDjHoja(sk)
        "remix" -> RemixHoja(sk)
        "mas" -> MasHoja(sk)
        "parati" -> ParaTiHoja(sk)
        "mezcla" -> MezclaHoja(sk)
        // 9.0 beta 5 · las de Música y Listas
        "monton" -> MontonHoja(sk)
        "sumar" -> SumarHoja(sk)
        "nuevalista" -> NuevaListaHoja(sk)
        "traer" -> TraerHoja(sk)
        "genero" -> GeneroHoja(sk)
        "conseguir" -> DeseosHoja(sk)
        "claveyt" -> ClaveHoja(sk)
    }
}

// ---------------------------------------------------------------- el aviso de la importación (encima de la barra)
@Composable
private fun ImportPill(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    // (9.0 · sube desde la barra y, al acabar, vuelve a ella con lo último que contaba)
    val fin = remember { arrayOfNulls<Biblio.Job>(1) }; val j = Biblio.job?.also { fin[0] = it } ?: fin[0] ?: return
    val lv = remember { Mov.nivel() }; val sale = LocalSale.current; val a = remember { Animatable(if (lv == 0) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) a.animateTo(1f, tween(Mov.ms(lv, 320), easing = CURVA)) }
    val forma = RoundedCornerShape(24.dp)
    Row(Modifier.graphicsLayer { val f = (1f - a.value) + sale.value; if (f > 0f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1f - f).coerceIn(0f, 1f); translationY = f * Mov.dist(lv, 30f).dp.toPx() } }.padding(bottom = (186f + Bar.inset.toFloat()).dp).widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 16.dp)
        .glow(shadow(.5f), 24.dp, 26.dp, 8.dp, 0.dp).clip(forma).background(p.panelSolid).border(1.dp, p.line2, forma).padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            T(if (j.cancel) "Parando…" else "Guardando ${j.done} de ${j.total}" + if (j.skipped > 0) ", ${j.skipped} ya ${if (j.skipped == 1) "estaba" else "estaban"}" else "", 15f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1, num = true)
            Spacer(Modifier.fillMaxWidth().height(6.dp).drawBehind {
                val r = CornerRadius(size.height / 2); drawRoundRect(ink(.12f), cornerRadius = r); val f = if (j.total > 0) j.done.toFloat() / j.total else 0f
                if (f > 0f) drawRoundRect(Brush.horizontalGradient(listOf(p.accent, p.accent2), 0f, size.width), size = Size(max(size.height, size.width * f), size.height), cornerRadius = r)
            })
        }
        Box(Modifier.spot("imp-para").semantics { contentDescription = "Parar de guardar"; role = Role.Button }.press(.94f, !j.cancel, feel = true) { Biblio.stopImport() }.height(44.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { T("Parar", 15f * min(sk.tk, 1.15f), if (j.cancel) p.faint else p.accent, weight = FontWeight.Bold, maxLines = 1) }
    }
}
