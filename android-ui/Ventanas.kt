package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fase 4, parte 2 · Las ventanas de la Órbita nativa, de Android de verdad: el reproductor a pantalla completa
 * («Ahora suena»), el temporizador para dormir, editar una canción y el aviso de la importación. Con las medidas de la
 * web (las de su CSS en el móvil).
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
        Hojas.olvida(id); if (id == "parati") Inicio.prepara("fy") else if (id == "mezcla") Inicio.prepara("out")
        puestas = Pila.abre(puestas, id, ++vez); stack = Pila.abiertas(puestas)
        if (id == "np") npOpen = true
        gen++
        Nativo.ui?.nativoWin(true); Nativo.barras()
        if (id == "np") Tubo.place()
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
        if (id == "np") Tubo.place()
    }
    /** La que se estaba yendo ya no se ve (sin [n], ninguna de ellas: la capa se hace de nuevo). */
    fun quita(n: Int = -1) {
        puestas = if (n < 0) puestas.filter { !it.va } else Pila.fuera(puestas, n)
        if (puestas.isEmpty()) Nativo.ui?.nativoWin(false, teclado = false)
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
            val m = LinkedHashMap(Json.obj(Json.parseOr(Store.rec("voice", editId), null)) ?: run { gone("edit"); return })
            m["label"] = editTitle.trim().take(60).ifEmpty { Json.s(m["label"]) }
            Store.putRec("voice", editId, Json.str(m)); Ver.bump(); gone("edit"); return
        }
        val t = Lib.byId(editId) ?: run { gone("edit"); return }
        t.title = editTitle.trim().ifEmpty { t.title }; t.artist = editArtist.trim().ifEmpty { "Artista desconocido" }; t.album = editAlbum.trim()
        t.edited = true
        val nc = editCover; val set = editCoverSet
        Biblio.io.execute {
            if (set) Biblio.setCover(t, nc)
            Biblio.save(t)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                UiState.covers.remove(t.id); UiState.asked.remove(t.id); UiState.covers.remove(t.id + "|L"); UiState.asked.remove(t.id + "|L")
                Nativo.libraryChanged(); if (Player.current() === t) { Player.barSync(); Nativo.look(true); Nativo.bgSync() }
                Nativo.toast("Guardado")
            }
        }
        gone("edit")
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
            "sleep" -> { Player.setSleep(o.optString("v")); if (o.optString("v") != "off") gone("sleep") }
            "sleep-close" -> gone("sleep")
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

// ---------------------------------------------------------------- iconos
private const val I_DOWN = "M6 9l6 6 6-6"
private const val I_PREV = "M6 5h2v14H6zM20 5v14L9 12z"
private const val I_NEXT = "M16 5h2v14h-2zM4 5v14l11-7z"
private const val I_PLAY = "M7 4.5v15l13-7.5z"
private const val I_PAUSE = "M6 4h4.5v16H6zM13.5 4H18v16h-4.5z"
private const val I_HEART = "M12 20s-7.5-4.6-9.2-9.3C1.7 7.5 3.8 4.5 7 4.5c2 0 3.4 1.1 5 3 1.6-1.9 3-3 5-3 3.2 0 5.3 3 4.2 6.2C19.5 15.4 12 20 12 20z"
private const val I_MOON = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"
private const val I_UP = "M12 19V5M5 12l7-7 7 7"
private const val I_X = "M6 6l12 12M18 6L6 18"

private val EASE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

private fun fmtT(s: Double): String {
    if (s.isNaN() || s.isInfinite() || s <= 0) return "0:00"
    val r = Math.round(s); return (r / 60).toString() + ":" + (r % 60).toString().padStart(2, '0')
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
        for (w in Ventanas.puestas) key(w.n) {
            // 9.0 · cada una llega y se va con su animación: las que tapan todo, aquí; las pequeñas, en [Modal] (que mira [LocalSale])
            val lv = remember { Mov.nivel() }; val grande = w.id in Pila.GRANDES
            val sale = remember { Animatable(0f) }; val llega = remember { Animatable(if (lv == 0 || !grande || w.id == "karaoke" || Intro.up) 1f else 0f) }
            if (llega.value < 1f) LaunchedEffect(Unit) { llega.animateTo(1f, tween(Mov.ms(lv, 340), easing = CURVA)) }
            if (w.va) LaunchedEffect(Unit) { sale.animateTo(1f, tween(Mov.ms(lv, Pila.tarda(w.id)), easing = LinearEasing)); Ventanas.quita(w.n) }
            CompositionLocalProvider(LocalSale provides sale.asState(), LocalEncima provides grande) {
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
/** 9.0 beta 4 · Dentro de una ventana que lo tapa todo: aunque lo de debajo esté quieto ([Tapa]), lo suyo se ve y se mueve. */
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
        "sleep" -> SleepWindow(sk)
        "edit" -> EditWindow(sk)
        "imp" -> ImportPill(sk)
        // (6.2 beta 8 · estas, siempre oscuras: también con el modo claro)
        "alarm" -> AlarmWindow(remember(sk) { sk.dark() })
        "viz" -> VizFullWindow(remember(sk) { sk.dark() })
        "recap" -> RecapWindow(remember(sk) { sk.dark() })
        "news" -> NewsWindow(sk)
        "lyedit" -> LyEditWindow(sk)
        "onb" -> OnbWindow(remember(sk) { sk.dark() })
        // 6.2 · el menú «⋮» de la canción y lo que abre
        "more" -> MoreWindow(sk)
        "addlist" -> AddListWindow(sk)
        "speed" -> SpeedWindow(sk)
        "miniviz" -> MiniVizWindow(sk)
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

/** El sitio del vídeo de YouTube en «Ahora suena» (16:9, con sus esquinas): el vídeo se pone ahí encima. */
@Composable
private fun NpVideoSlot(sk: Skin) {
    val shape = sk.r(14f)
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Tubo.slotAt(null) } }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Color.Black).androidx_onPlaced { r -> Tubo.slotAt(r) })
}
private fun Modifier.androidx_onPlaced(f: (android.graphics.RectF) -> Unit): Modifier = this.onGloballyPositioned { lc: androidx.compose.ui.layout.LayoutCoordinates ->
    val p = lc.localToWindow(Offset.Zero); val s = lc.size
    f(android.graphics.RectF(p.x, p.y, p.x + s.width, p.y + s.height))
}

// ---------------------------------------------------------------- «Ahora suena»
/**
 * 6.2 · Cómo se mueve el reproductor (como en la web hasta la 5.3): sale de la barra de abajo y vuelve a ella, con la
 * portada volando entre la pequeña de la barra y la grande, y lo de dentro apareciendo detrás; se sube desde la barra y
 * se baja con el dedo, y al soltarlo termina más deprisa cuanto más rápido iba el dedo.
 */
internal object NpMove {
    /** Lo que baja cuando está cerrado (hasta el borde de arriba de la barra), en px. */
    var travel = 0f
    /** Abierto con el dedo desde la barra: no se anima solo hasta soltarlo. */
    var dragging = false
    /** Lo que dura el cierre que viene (tras un tirón), en ms. */
    var flingMs: Int? = null
    /** Dónde está la ventana del reproductor (px de la ventana) y la portada grande dentro de él (px, sin moverse). */
    var rootX = 0f; var rootY = 0f
    var art: android.graphics.RectF? = null
    var artOk by mutableStateOf(false)
    fun travelOr(h: Float = 0f): Float = if (travel > 1f) travel else if (Bar.topWin > 1f) Bar.topWin else if (h > 1f) h else 1600f
    /** Lo que tarda en ir de [from] a [to]: con un tirón (v en px/ms), entre 120 y 300 ms; si no, según lo que falta. */
    fun ms(to: Float, from: Float, v: Float?): Int =
        if (v != null && v != 0f) (abs(to - from) * travelOr() / max(0.9f, abs(v))).roundToInt().coerceIn(120, 300)
        else max(140, (320 * abs(to - from)).roundToInt())
    /** El dedo empieza a subir la barra: el reproductor se pone justo encima de ella, cerrado. */
    fun startDrag(): Boolean {
        if (!Player.has() || Nativo.lite()) return false
        if (Previa.manda()) { Ventanas.open("mezcladj"); return false }
        dragging = true
        Toque.tick()
        Ventanas.open("np")
        return true
    }
    fun dragBy(scope: kotlinx.coroutines.CoroutineScope, dy: Float) {
        scope.launch { Ventanas.npP.snapTo((Ventanas.npP.value - dy / travelOr()).coerceIn(0f, 1f)) }
    }
    /** Al soltar la barra (v: lo rápido que iba el dedo, en dp/ms; hacia arriba es negativo): se abre o se vuelve. */
    fun release(scope: kotlinx.coroutines.CoroutineScope, v: Float, dens: Float) {
        val p = Ventanas.npP.value
        if ((p > 0.3f && v < 0.3f) || v < -0.45f) scope.launch {
            try { Ventanas.npP.animateTo(1f, tween(ms(1f, p, v * dens), easing = SALIDA)) } finally { dragging = false }
        } else { dragging = false; flingMs = ms(0f, p, v * dens); Ventanas.close("np") }
    }
}

/** 6.2 beta 7 · El reproductor a la derecha, con dos columnas: el mismo, siempre abierto, sin «Cerrar» ni moverse. */
@Composable
internal fun NpDock(sk: Skin) = NpWindow(sk, docked = true)

@Composable
private fun NpWindow(sk: Skin, docked: Boolean = false) {
    val p = sk.pal
    val dens = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val open = Ventanas.npOpen
    val prog = Ventanas.npP
    val lite = Nativo.lite()
    // abrir (desde la barra) y cerrar (hacia la barra): con su curva, o lo que diga el tirón del dedo
    LaunchedEffect(open) {
        if (docked) return@LaunchedEffect
        if (open) { if (!NpMove.dragging) { if (lite) prog.snapTo(1f) else prog.animateTo(1f, tween(NpMove.ms(1f, prog.value, null), easing = SALIDA)) } }
        else {
            val ms = NpMove.flingMs ?: NpMove.ms(0f, prog.value, null); NpMove.flingMs = null
            if (lite) prog.snapTo(0f) else prog.animateTo(0f, tween(ms, easing = SALIDA))
            Ventanas.gone("np")
        }
    }
    val t = Bar.track
    val cur = Player.current()
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    val scroll = rememberScrollState()
    val mode = when { cur?.kind == "yt" -> 1; Ventanas.lyOn -> 2; Ventanas.vizOn -> 3; else -> 0 }
    // la portada vuela si se ve la portada (no la letra, el visualizador ni un vídeo) y la lista está arriba del todo
    val atTop by remember { androidx.compose.runtime.derivedStateOf { scroll.value <= 2 } }
    // 6.2 beta 5 · el diseño del reproductor que se haya elegido (solo cuando se ve la portada; el disco no vuela)
    val dsn0 = if (mode == 0) Diseno.np else "clasico"
    val paso = Diseno.paso
    // 6.2 · cerrarlo bajándolo con el dedo: lo que sube y baja dentro (la lista) se queda con el dedo antes que nadie, así
    // que el reproductor baja con lo que a la lista le sobra (ya arriba del todo, el dedo sigue bajando); mientras baja,
    // todo el movimiento es suyo, y al soltar se cierra o vuelve arriba según dónde y lo rápido que iba
    val pull = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var on = false; var at = 1f
            fun move(dy: Float) {
                if (!on) { on = true; at = prog.value; Tapa.fuera() }
                at = (at - dy / NpMove.travelOr()).coerceIn(0f, 1f)
                val to = at; scope.launch { prog.snapTo(to) }
            }
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (!on || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return Offset.Zero
                move(available.y); return Offset(0f, available.y)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (docked || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y <= 0.5f || lite || Uso.abajo != "cerrar") return Offset.Zero
                move(available.y); return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (!on) return androidx.compose.ui.unit.Velocity.Zero
                on = false
                val pv = at; val v = available.y / dens / 1000f
                if ((pv < 0.7f && v > -0.3f) || v > 0.5f) { NpMove.flingMs = NpMove.ms(0f, pv, v * dens); Ventanas.npOpen = false }
                else scope.launch { prog.animateTo(1f, tween(NpMove.ms(1f, pv, v * dens), easing = SALIDA)) }
                return available
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { c ->
        if (docked) return@onGloballyPositioned
        val o = c.positionInWindow(); NpMove.rootX = o.x; NpMove.rootY = o.y
        val h = c.size.height.toFloat()
        NpMove.travel = if (Bar.topWin > 1f) (Bar.topWin - o.y).coerceIn(60f * dens, max(60f * dens, h - 40f * dens)) else h
    }) {
        val wDp = maxWidth.value; val hDp = maxHeight.value
        val wPx = constraints.maxWidth.toFloat()
        // (6.2 beta 7 · a la derecha y con poco alto, como el móvil en horizontal: «Compacto», para que quepan los botones)
        val dsn = if (docked && mode == 0 && hDp < 560f) "compacto" else dsn0
        val ghost = !docked && mode == 0 && dsn != "vinilo" && !lite && atTop && Bar.coverWin != null && NpMove.artOk
        Box(Modifier.fillMaxSize().graphicsLayer {
            if (docked) return@graphicsLayer
            val q = 1f - prog.value
            if (q > 0.0005f && Tapa.on) Tapa.fuera()
            translationY = q * NpMove.travelOr(size.height)
            if (q > 0.001f) { shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp); clip = true }
            // (al llegar abajo del todo se deja ver la barra: la portada que vuela es la que se queda)
            alpha = min(1f, prog.value / 0.08f)
        }) {
            NpBackdrop(sk, t, wDp, hDp, mode == 0)
            // 6.2 beta 6 · con «Animaciones: intensas», partículas y ondas también aquí
            Ambiente(p.accent, p.accent2)
            // lo de dentro: una columna de 460 como mucho, con 20 de margen, que se desliza
            Box(Modifier.fillMaxSize().nestedScroll(pull).pointerInput(Unit) {
                // (hacia abajo, con la lista arriba del todo: se cierra siguiendo al dedo)
                var dragging = false; var v = 0f; var lastT = 0L
                detectVerticalDragGestures(
                    onDragStart = { dragging = !docked && scroll.value <= 2 && Uso.abajo == "cerrar"; v = 0f; lastT = System.currentTimeMillis(); if (dragging) Tapa.fuera() },
                    onDragEnd = {
                        if (!dragging) return@detectVerticalDragGestures
                        dragging = false
                        val pv = prog.value
                        val close = (pv < 0.7f && v > -0.3f) || v > 0.5f
                        if (close) { NpMove.flingMs = NpMove.ms(0f, pv, v * dens); Ventanas.npOpen = false }
                        else scope.launch { prog.animateTo(1f, tween(NpMove.ms(1f, pv, v * dens), easing = SALIDA)) }
                    },
                    onDragCancel = { if (dragging) { dragging = false; scope.launch { prog.animateTo(1f, tween(240, easing = SALIDA)) } } }
                ) { ch, dy ->
                    if (!dragging) return@detectVerticalDragGestures
                    val now = System.currentTimeMillis(); val dt = max(1L, now - lastT)
                    val vv = dy / dens / dt; v = if (v != 0f) v * .35f + vv * .65f else vv; lastT = now
                    ch.consume()
                    scope.launch { prog.snapTo((prog.value - dy / NpMove.travelOr(size.height.toFloat())).coerceIn(0f, 1f)) }
                }
            }, contentAlignment = Alignment.TopCenter) {
                val colRef = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(2) }
                var closeH by remember { mutableIntStateOf(0) }
                fun measure() {
                    if (docked) return
                    val col = colRef[0]; val art = colRef[1]
                    if (col == null || art == null || !col.isAttached || !art.isAttached) return
                    val rel = col.localPositionOf(art, Offset.Zero)
                    val x = (wPx - col.size.width) / 2f + rel.x; val y = rel.y + scroll.value
                    NpMove.art = android.graphics.RectF(x, y, x + art.size.width, y + art.size.height)
                    if (!NpMove.artOk) NpMove.artOk = true
                }
                Column(Modifier.widthIn(max = 460.dp).fillMaxWidth()
                    .graphicsLayer { if (docked) return@graphicsLayer; val f = ((prog.value - 0.15f) / 0.85f).coerceIn(0f, 1f); if (f < 1f) { alpha = f; translationY = 26.dp.toPx() * (1f - f) } }
                    .onGloballyPositioned { colRef[0] = it; measure() }
                    .verticalScroll(scroll)
                    .padding(start = 20.dp, end = 20.dp, top = maxOf(20f, Nativo.topInset()).dp, bottom = maxOf(20f, Bar.inset.toFloat()).dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    // «Cerrar» y, a la derecha (6.2), el menú «⋮» de la canción
                    Row(Modifier.fillMaxWidth().onGloballyPositioned { closeH = it.size.height }, verticalAlignment = Alignment.CenterVertically) {
                        // (6.2 beta 7 · a la derecha no se cierra: solo dice qué es)
                        if (docked) T("AHORA SUENA", 11.2f * Nativo.sysFont, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .16f, maxLines = 1)
                        else Row(Modifier.clip(CircleShape).background(hole(.4f)).border(sk.b, p.line2, CircleShape)
                            .press { Ventanas.close("np") }.spot("np-close").semantics { contentDescription = "Cerrar" }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Ico(I_DOWN, 18f, p.fg, sw = 2.4f)
                            T("Cerrar", 15f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        // (8.4 beta 11) la mascota Nova, pequeña en medio, bailando con la canción
                        if (Mascota.on()) { Box(Modifier.size(38.dp).spot("np-mascota"), contentAlignment = Alignment.Center) { NovaMascota(98.dp, Modifier.requiredSize(98.dp), toque = true) { Ventanas.npShown() } }; Spacer(Modifier.weight(1f)) }
                        if (t != null) Box(Modifier.size(38.dp).clip(CircleShape).background(hole(.4f)).border(sk.b, p.line2, CircleShape)
                            .press(feel = true) { MenuCancion.open(t.id) }.spot("np-more").semantics { contentDescription = "Más opciones" }, contentAlignment = Alignment.Center) {
                            Ico(M_MORE, 20f, p.fg, sw = 3.2f)
                        }
                    }
                    // título, artista y me gusta (al cambiar de canción entran deslizándose, detrás de la portada; o como diga
                    // «Al cambiar de canción»)
                    val entraT = entrante(t); val fuente = if (Uso.info("src")) npSource(cur).uppercase() else ""
                    @Composable fun Titulos(x: UiTrack?, small: Boolean, m: Modifier) = Column(m) {
                        if (fuente.isNotEmpty()) T(fuente, 11.2f * Nativo.sysFont, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .16f, maxLines = if (small) 2 else 1, modifier = Modifier.padding(bottom = 5.dp))
                        val ts = if (small) min(max(20f, wDp * .052f), 26f) else (min(max(24f, wDp * .06f), 35.2f))
                        T(x?.title ?: "Nada sonando", ts * sk.tk, p.fg, family = sk.display, weight = sk.displayWeight, lh = 1.05f, ls = -.035f, maxLines = if (small) 3 else Int.MAX_VALUE)
                        Spacer(Modifier.height(4.dp))
                        T(x?.artist ?: "Gira la ruleta o pídele algo a la DJ", (if (small) 14.4f else 16.8f) * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = if (small) 2 else Int.MAX_VALUE)
                    }
                    @Composable fun Titles(m: Modifier, small: Boolean) {
                        Row(m, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            // (9.0 · los de antes salen por el otro lado mientras entran los nuevos)
                            Box(Modifier.weight(1f)) {
                                if (entraT.anda) entraT.antes?.let { a -> Titulos(a, small, Modifier.matchParentSize().wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer { pasoFuera(entraT.k, 24.dp.toPx(), paso) }) }
                                Titulos(t, small, Modifier.fillMaxWidth().graphicsLayer { pasoIn(entraT.k, 18.dp.toPx(), paso) })
                            }
                            if (t != null && cur?.net != true) Box(Modifier.size(34.dp).press(.85f, feel = true) { Biblio.like(t.id) }
                                .semantics { contentDescription = if (t.liked) "Quitar de favoritas" else "Favorita" }, contentAlignment = Alignment.Center) {
                                HeartIco(I_HEART, t.liked, t.id, 18f, p.accent, p.muted)
                            }
                        }
                    }
                    when (mode) {
                        1 -> NpVideoSlot(sk)
                        2 -> NpLyrics(sk, cur)
                        3 -> NpViz(sk)
                        else -> when (dsn) {
                            // de lado a lado y hasta arriba del todo, por detrás de «Cerrar»; el título se pone encima de lo
                            // que se funde
                            "sangre" -> Box(Modifier.fillMaxWidth().zIndex(-1f)
                                .bleed(20f, { ((maxOf(20f, Nativo.topInset()) + 18f) * dens).roundToInt() + closeH }, 1.08f, under = 0.1f)
                                .onGloballyPositioned { colRef[1] = it; measure() }) { NpArt(sk, t, hide = ghost, ds = "sangre") }
                            // la portada pequeña, con el título al lado
                            "compacto" -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Box(Modifier.width(min(170f, (min(wDp, 460f) - 40f) * 0.4f).dp).onGloballyPositioned { colRef[1] = it; measure() }) { NpArt(sk, t, hide = ghost, ds = "compacto") }
                                Titles(Modifier.weight(1f), true)
                            }
                            else -> Box(Modifier.fillMaxWidth().onGloballyPositioned { colRef[1] = it; measure() }) { NpArt(sk, t, hide = ghost, ds = dsn) }
                        }
                    }
                    if (!(mode == 0 && dsn == "compacto")) Titles(Modifier.fillMaxWidth(), false)
                    // 6.2 beta 6 · la siguiente canción (si se ha pedido verla); tocarla pasa a ella
                    val nx = if (t != null && Uso.info("next")) Uso.nextTrack() else null
                    if (nx != null) Row(Modifier.fillMaxWidth().clip(sk.r(12f)).background(hole(.22f)).press { Player.next(false) }.spot("np-next")
                        .semantics { contentDescription = "Siguiente: ${nx.title}" }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        T("DESPUÉS", 10.4f * Nativo.sysFont, p.accent, family = Mono, weight = FontWeight.SemiBold, ls = .14f, maxLines = 1)
                        T(nx.title + (if (nx.artist.isNotEmpty()) " · " + nx.artist else ""), 13.6f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, maxLines = 1)
                        Ico(I_NEXT, 14f, p.muted, fill = true)
                    }
                    // 6.2 · el visualizador pequeño (se elige en «⋮» › «Visualizador»; tocarlo abre esa ventana)
                    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
                    NpSeek(sk, MiniVisual.on() && !lite && mode != 1 && mode != 3)
                    // los botones grandes
                    // (6.2 beta 6 · con «Tamaño de los controles: grande», más grandes)
                    // (9.0 · y a los lados, aleatorio y repetir)
                    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    NpOpcion(sk, Dib.ALEATORIO, Bar.shuffle, if (Bar.shuffle) "Aleatorio, puesto" else "Aleatorio", "np-aleatorio", 180f) { Player.setShuffle(!Bar.shuffle) }
                    Row(horizontalArrangement = Arrangement.spacedBy((if (wDp < 385f) min(12f, Uso.sz(16f, 1.4f)) else Uso.sz(16f, 1.4f)).dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(Uso.sz(40f, 1.4f).dp).clip(CircleShape).press(feel = true) { Player.prev() }.semantics { contentDescription = "Anterior" }, contentAlignment = Alignment.Center) { Ico(I_PREV, Uso.sz(26f, 1.3f), p.muted, fill = true) }
                        val pl = Bar.playing
                        // (el icono gira al cambiar, como el de la barra)
                        val turn = remember { Animatable(0f) }
                        var wasPl by remember { mutableStateOf(pl) }
                        LaunchedEffect(pl) { if (wasPl != pl && !lite) { turn.snapTo(1f); turn.animateTo(0f, tween(240)) }; wasPl = pl }
                        val tb = Uso.sz(68f, 1.24f)
                        Box(Modifier.size(tb.dp).spot("np-toggle").glow(p.glow, (tb / 2f).dp, 26.dp, 0.dp, (-4).dp).clip(CircleShape).background(p.grad).press(.9f, feel = true) { Player.toggle() }
                            .semantics { contentDescription = if (pl) "Pausar" else "Reproducir" }, contentAlignment = Alignment.Center) {
                            Box(Modifier.graphicsLayer { rotationZ = turn.value * (if (pl) -90f else 90f); val s = 1f - 0.6f * turn.value; scaleX = s; scaleY = s; alpha = 1f - turn.value }) {
                                Ico(if (pl) I_PAUSE else I_PLAY, Uso.sz(22f, 1.3f), p.onAccent, fill = true)
                            }
                        }
                        Box(Modifier.size(Uso.sz(40f, 1.4f).dp).clip(CircleShape).press(feel = true) { Player.next(false) }.semantics { contentDescription = "Siguiente" }, contentAlignment = Alignment.Center) { Ico(I_NEXT, Uso.sz(26f, 1.3f), p.muted, fill = true) }
                    }
                    NpOpcion(sk, Dib.REPITE, Bar.repeat != "off", when (Bar.repeat) { "all" -> "Repetir, toda la lista"; "one" -> "Repetir, esta canción"; else -> "Repetir" }, "np-repetir", 360f, Bar.repeat == "one") { Player.cycleRepeat() }
                    }
                    NpChips(sk, cur)
                    NpBrain(sk, cur)
                    NpQueue(sk)
                }
            }
        }
        // la portada que vuela (por encima de todo, fuera de lo que se mueve)
        if (ghost) NpGhost(sk, t, dsn)
    }
}

/** 9.0 · Aleatorio o repetir: encendido, con el color de Órbita y un punto debajo ([uno]: solo esta canción). Al tocarlo da una vuelta. */
@Composable
private fun NpOpcion(sk: Skin, dib: Dibujo, on: Boolean, dice: String, sitio: String, vuelta: Float, uno: Boolean = false, toca: () -> Unit) {
    val p = sk.pal; val lv = Mov.nivel(); val x = animateFloatAsState(if (on) 1f else 0f, tween(if (lv == 0) 0 else 260), label = "opcion"); val gira = remember { Animatable(0f) }; var veces by remember { mutableStateOf(0) }
    LaunchedEffect(veces) { if (veces > 0 && lv > 0) { gira.snapTo(0f); gira.animateTo(vuelta, tween(460, easing = CURVA)); gira.snapTo(0f) } }
    Box(Modifier.size(44.dp).spot(sitio).press(.88f, feel = true) { veces++; toca() }.semantics { contentDescription = dice; role = Role.Button; selected = on }, contentAlignment = Alignment.Center) {
        // (aleatorio se da la vuelta como una carta; repetir, como una rueda)
        Box(Modifier.graphicsLayer { if (vuelta < 360f) { rotationX = gira.value; cameraDistance = 12f * density } else rotationZ = gira.value }, contentAlignment = Alignment.Center) {
            Dibuja(dib, 23f, androidx.compose.ui.graphics.lerp(p.muted, p.accent, x.value))
            if (uno) T("1", 9.5f, p.accent, weight = FontWeight.Black, lh = 1f, maxLines = 1)
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp).size(4.dp).graphicsLayer { alpha = x.value; scaleX = x.value; scaleY = x.value }.background(p.accent, CircleShape))
    }
}

/**
 * La portada que vuela entre la de la barra (cerrado) y la grande (abierto), siguiendo a [Ventanas.npP]. 6.2 beta 5 · con
 * «Portada a sangre» acaba sin esquinas y fundiéndose abajo, como la de dentro; con «Compacto», con sus esquinas.
 */
@Composable
private fun NpGhost(sk: Skin, t: UiTrack?, ds: String = "clasico") {
    val a = NpMove.art ?: return
    val c = Bar.coverWin ?: return
    val dens = LocalDensity.current.density
    val prog = Ventanas.npP
    val x1 = a.left; val y1 = a.top; val w1 = max(1f, a.width()); val h1 = max(1f, a.height())
    val x0 = c[0] - NpMove.rootX; val y0 = c[1] - NpMove.rootY; val sx = c[2] / w1; val sy = c[2] / h1
    val big = when (ds) { "sangre" -> 0f; "compacto" -> 16f * sk.round; else -> 22f * sk.round }; val small = (12f * sk.round)
    val fade = ds == "sangre"
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x1.roundToInt(), y1.roundToInt()) }.size((w1 / dens).dp, (h1 / dens).dp)
        .graphicsLayer {
            val pv = prog.value; val q = 1f - pv
            alpha = if (pv >= 0.999f) 0f else 1f
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            translationX = (x0 - x1) * q; translationY = (y0 - y1) * q
            val scx = sx + (1f - sx) * pv; val scy = sy + (1f - sy) * pv; scaleX = scx; scaleY = scy
            // (las esquinas, de las de la barra a las de la grande, a su tamaño de verdad)
            shape = RoundedCornerShape(((small + (big - small) * pv) / max(0.05f, scx)).dp); clip = true
            if (fade) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        }
        .then(if (fade) Modifier.drawWithContent {
            drawContent()
            val f = 1f - prog.value
            drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Black.copy(alpha = f)), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        } else Modifier)) { NpArtFace(sk, t) }
}

/** Lo que se ve de la portada grande: la imagen o, sin ella, el degradado con la inicial. */
@Composable
private fun NpArtFace(sk: Skin, t: UiTrack?) {
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    if (big != null) Image(big, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else {
        val h = t?.hue ?: 280f
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(hsl(h, .75f, .5f), hsl(h + 60f, .7f, .22f)))).drawBehind {
            drawRect(Brush.radialGradient(0f to hsl(h + 40f, .9f, .7f, .9f), .55f to Color.Transparent, center = Offset(size.width * .3f, size.height * .25f), radius = size.width * 1.03f))
        }, contentAlignment = Alignment.Center) {
            T(t?.title?.trim()?.take(1)?.uppercase()?.ifEmpty { "♪" } ?: "♪", 112f * sk.tk, Color.White, family = sk.display, weight = sk.displayWeight, lh = 1f, maxLines = 1)
        }
    }
}

/**
 * El fondo del reproductor: la portada muy desenfocada, con más color y menos luz (o la luz del color de la app, sin
 * portada). 6.2 · al cambiar de canción, la de antes se va fundiéndose (0,7 s, como en la web) y, con «Luces con la
 * música», respira un poco con lo que suena.
 */
@Composable
private fun NpBackdrop(sk: Skin, t: UiTrack?, wDp: Float, hDp: Float, art: Boolean) {
    val p = sk.pal
    val dens = LocalDensity.current.density
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] else null
    if (t != null && t.cover && big == null) LaunchedEffect(t.id) { needArt(t.id, 400, dens) }
    val soft = if (big != null) remember(big, wDp, hDp) { blurredCover(t!!.id, big, (wDp + 120) * dens, (hDp + 120) * dens, 50f * dens) } else null
    // (9.0 · mientras llega la imagen de la canción nueva se queda el fondo de antes: va de una portada a la otra, sin un hueco en medio)
    val llega = t != null && t.cover && big == null; var harto by remember(t?.id) { mutableStateOf(false) }; val antes = remember { arrayOf(soft) }
    if (!llega || harto) antes[0] = soft; val shown = antes[0]
    LaunchedEffect(t?.id, llega) { if (llega) { kotlinx.coroutines.delay(1500); harto = true } }
    // (6.2 beta 8 · con el modo claro, la portada de fondo aclarada en vez de oscurecida; 6.2 · en «Negro puro», más tenue: el negro
    // de verdad se ve más)
    val dim = if (UiState.look.amoled) .55f else 1f
    val cm = remember(p.light, dim) {
        val m = ColorMatrix(); m.setToSaturation(if (p.light) 1.25f else 1.4f); val b = if (p.light) .4f else .45f * dim; val o = if (p.light) 255f * .58f else 0f
        m.timesAssign(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, o, 0f, b, 0f, 0f, o, 0f, 0f, b, 0f, o, 0f, 0f, 0f, 1f, 0f))); m
    }
    val breathe = art && Luces.on()
    EnCapas(shown, { if (Nativo.lite() || !Ventanas.npFull()) 0 else 700 }) { img, a -> NpBgLayer(sk, img, cm, dim, breathe, wDp, hDp, a) }
}

@Composable
private fun NpBgLayer(sk: Skin, img: androidx.compose.ui.graphics.ImageBitmap?, cm: ColorMatrix, dim: Float, breathe: Boolean, wDp: Float, hDp: Float, a: () -> Float) {
    val p = sk.pal
    if (img != null) Image(img, null, Modifier.fillMaxSize().graphicsLayer {
        alpha = a()
        val k = if (breathe) 1f + 0.04f * Luces.slow + 0.012f * Luces.k else 1f
        scaleX = 1.1f * k * (wDp + 120) / wDp; scaleY = 1.1f * k * (hDp + 120) / hDp
    }, contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.colorMatrix(cm))
    else Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = a() }) {
        val w = size.width; val h = size.height
        drawRect(p.bg)
        drawRect(Brush.radialGradient(0f to p.glow, 0.7f to Color.Transparent, center = Offset(w * .3f, h * .2f), radius = maxOf(w, h) * .6f), alpha = dim)
        // (la segunda luz, del segundo color del tema: el de siempre es el principal menos 45)
        drawRect(Brush.radialGradient(0f to hsl(UiState.look.h + UiState.look.d2, .9f * UiState.look.s, .5f, .3f), 0.7f to Color.Transparent, center = Offset(w * .8f, h * .9f), radius = maxOf(w, h) * .6f), alpha = dim)
    }
}

/** De dónde viene lo que suena («npSrc»). */
private fun npSource(t: Track?): String = when {
    t == null -> "Ahora suena"
    t.kind == "radio" -> "Radio por internet · en directo"
    t.kind == "yt" -> "Vídeo de YouTube"
    t.net -> "Avance de 30 s por internet"
    Player.source == "radio" -> "Órbita FM · modo radio"
    Player.source == "daily" -> "Tu mezcla del día"
    Player.source == "mix" -> "Mezcla · " + (Nova.mixName ?: "")
    Player.source == "recuerdo" -> "De tu memoria" + (if (Libreta.nombre.isNotEmpty()) " · " + Libreta.nombre else "")
    else -> "Desde tu biblioteca"
}

/**
 * La portada grande: se arrastra a los lados para cambiar de canción (y vuelve a su sitio con un rebote si no llegas),
 * entra deslizándose al cambiar, aparece con un pequeño zoom cuando llega su imagen, se encoge un poco en pausa, late con
 * su halo («Luces con la música») y con dos toques la marcas como favorita.
 * 6.2 beta 5 · [ds] es el diseño del reproductor: «sangre» (de lado a lado, sin marco, fundiéndose abajo), «vinilo» (el
 * disco que gira) o «compacto» (pequeña); y la canción nueva entra como diga «Al cambiar de canción» ([Diseno.paso]):
 * deslizándose (lo de siempre), fundiéndose con la de antes o con un zoom.
 */
@Composable
private fun NpArt(sk: Skin, t: UiTrack?, hide: Boolean, ds: String = "clasico") {
    val p = sk.pal
    val dens = LocalDensity.current.density
    val rad = if (ds == "compacto") 16f else 22f
    val shape = sk.r(rad)
    val scope = rememberCoroutineScope()
    val lite = Nativo.lite()
    val dx = remember { Animatable(0f) }
    // al cambiar de canción: la portada nueva entra (y, al fundirse o con zoom, la de antes se queda debajo mientras tanto)
    val paso = Diseno.paso
    // (9.0 · y al deslizarse, la de antes sale por el otro lado desde donde la dejó el dedo)
    val cambio = entrante(t); val kNow: () -> Float = { cambio.k }; val deja = remember { floatArrayOf(0f, 0f) }
    if (deja[0] != cambio.n.toFloat()) { deja[0] = cambio.n.toFloat(); deja[1] = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { dx.value } }
    LaunchedEffect(cambio.n) { if (cambio.n > 0) dx.snapTo(0f) }
    // cuando llega la imagen (con el reproductor ya abierto): aparece con un pequeño zoom («artIn» de la web)
    val big = if (t != null && t.cover) UiState.covers[t.id + "|L"] != null else false
    val appear = remember { Animatable(1f) }
    var hadBig by remember { mutableStateOf(big to t?.id) }
    LaunchedEffect(big, t?.id) {
        if (big && !hadBig.first && hadBig.second == t?.id && !lite && !cambio.anda && Ventanas.npFull()) { appear.snapTo(0f); appear.animateTo(1f, tween(450, easing = EASE)) }
        hadBig = big to t?.id
    }
    // en pausa, un poco más pequeña; al sonar, a su tamaño (con un pequeño rebote). (Ni la de lado a lado ni el disco.)
    val still = ds == "sangre" || ds == "vinilo"
    val pl = Bar.playing
    val shrink = remember { Animatable(if (pl || lite || still) 1f else 0.93f) }
    LaunchedEffect(pl, still) { if (lite || still) shrink.snapTo(1f) else shrink.animateTo(if (pl) 1f else 0.93f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 300f)) }
    // dos toques: favorita, con un corazón grande que late en el centro
    val burst = remember { Animatable(1f) }
    // el halo con los colores de la portada (si «Luces con la música»)
    val lights = Luces.on() && t != null && !still
    @Suppress("UNUSED_VARIABLE") val pv = VizCtl.ver
    val pal = if (lights && t != null) VizCtl.coverPal(t.id) else null
    val halo = if (lights) remember(pal, UiState.look.h) {
        val c1 = pal?.getOrNull(0)?.let { Color(it[0], it[1], it[2]) } ?: p.accent
        val c2 = pal?.getOrNull(1)?.let { Color(it[0], it[1], it[2]) } ?: p.accent2
        Halo.of(c1, c2)
    } else null
    if (lights) LaunchedEffect(Unit) {
        while (true) { val go = androidx.compose.runtime.withFrameNanos { n -> !Cuadros.toca(n) || Luces.step(n / 1_000_000L, Bar.playing && Player.mode == 0) }; if (!go) kotlinx.coroutines.delay(250) }
    }
    // 6.2 beta 6 · lo que hacen los gestos («Tu forma de usarla»)
    val swipeOn = Uso.lados == "cambiar"; val dbl = Uso.doble
    val boost = if (Uso.intense) 1.45f else 1f
    val frame = when (ds) {
        "sangre" -> Modifier.fadeBottom(0.55f)
        "vinilo" -> Modifier
        "compacto" -> Modifier.glow(shadow(.9f), (rad * sk.round).dp, 40.dp, 18.dp, (-14).dp).clip(shape).border(sk.b, p.line2, shape)
        else -> Modifier.glow(shadow(.9f), (22f * sk.round).dp, 80.dp, 40.dp, (-30).dp).clip(shape).border(sk.b, p.line2, shape)
    }
    @Composable fun Face(x: UiTrack?) { if (ds == "vinilo") VinylDisc(sk, x, Modifier.fillMaxSize()) else NpArtFace(sk, x) }
    Box((if (ds == "sangre") Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(1f))
        .graphicsLayer { alpha = if (hide && Ventanas.npP.value < 0.999f) 0f else 1f }) {
        if (halo != null) androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer {
            val l = Luces.l; val k = Luces.k
            alpha = min(.95f, .22f + (.45f * l + .35f * k) * boost)
            val sc = (1f + (.03f * l + .07f * k) * boost) * shrink.value
            scaleX = sc; scaleY = sc
        }) {
            // (como «inset: -4%» con «blur(30px)»: la imagen pequeñita, agrandada, ya sale difuminada)
            val grow = this.size.width * 0.04f + 30.dp.toPx() * 1.6f
            drawImage(halo, dstOffset = androidx.compose.ui.unit.IntOffset((-grow).roundToInt(), (-grow).roundToInt()),
                dstSize = androidx.compose.ui.unit.IntSize((this.size.width + 2 * grow).roundToInt(), (this.size.height + 2 * grow).roundToInt()),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        }
        val va = if (cambio.anda) cambio.antes else null
        if (paso == "deslizar" && va != null) Box(Modifier.fillMaxSize().graphicsLayer {
            val s = kNow(); val a = 1f - abs(s); val sc = shrink.value * (1f - .05f * a)
            translationX = deja[1] * .35f - kotlin.math.sign(s) * a * 96f * dens; rotationZ = deja[1] / dens * .02f * (1f - a); alpha = (1f - 1.6f * a).coerceIn(0f, 1f); scaleX = sc; scaleY = sc
        }.then(frame)) { Face(va) }
        Box(Modifier.fillMaxSize()
            .graphicsLayer {
                val s = if (paso == "deslizar") kNow() else 0f
                translationX = dx.value * .35f + s * 72f * dens; rotationZ = dx.value / dens * .02f
                alpha = (1f - abs(s)) * (if (appear.value < 1f) appear.value else 1f)
                val sc = (if (appear.value < 1f) .96f + .04f * appear.value else 1f) * shrink.value
                scaleX = sc; scaleY = sc
            }
            .pointerInput(t?.id, swipeOn) {
                if (!swipeOn) return@pointerInput
                detectHorizontalDragGestures(onDragEnd = {
                    val d = dx.value / dens
                    // (si no hay otra canción, vuelve a su sitio; si la hay, al cambiar sale desde aquí)
                    if (abs(d) > 70) { Toque.tick(); if (d < 0) Player.next(false) else Player.prev() }
                    scope.launch { dx.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f)) }
                }, onDragCancel = { scope.launch { dx.animateTo(0f, tween(200)) } }) { ch, a -> ch.consume(); scope.launch { dx.snapTo(dx.value + a) } }
            }
            .pointerInput(t?.id, dbl) {
                if (dbl == "nada") return@pointerInput
                detectTapGestures(onDoubleTap = {
                    if (t == null) return@detectTapGestures
                    if (dbl == "pausa") { Toque.tick(); Player.toggle(); return@detectTapGestures }
                    if (Player.current()?.net == true) return@detectTapGestures
                    Toque.tick()
                    if (!t.liked) Biblio.like(t.id)
                    if (!lite) scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(900)) }
                })
            }
            .then(frame)) {
            // «Fundido» y «Zoom»: la de antes, debajo (con zoom, además, crece un poco mientras se va)
            if (paso != "deslizar" && va != null) Box(Modifier.fillMaxSize().graphicsLayer {
                val a = abs(kNow()).coerceIn(0f, 1f)
                if (paso == "zoom") { alpha = a; val s = 1f + 0.08f * (1f - a); scaleX = s; scaleY = s }
                else alpha = if (a > 0.001f) 1f else 0f
            }) { Face(va) }
            Box(Modifier.fillMaxSize().graphicsLayer { if (paso != "deslizar") pasoIn(kNow(), 0f, paso) }.then(if (paso == "zoom" && cambio.anda && !still) Modifier.clip(shape) else Modifier)) { Face(t) }
            // el corazón grande de los dos toques: crece con un rebote y se va
            if (burst.value < 1f) Box(Modifier.align(Alignment.Center).graphicsLayer {
                val x = burst.value
                val sc = if (x < .25f) .4f + .85f * (x / .25f) else if (x < .4f) 1.25f - .25f * ((x - .25f) / .15f) else 1f
                scaleX = sc; scaleY = sc
                alpha = if (x < .7f) 1f else 1f - (x - .7f) / .3f
            }) { Ico(I_HEART, 96f, Color.White, fill = true, round = false) }
        }
    }
}

@Composable
private fun NpSeek(sk: Skin, viz: Boolean) {
    val p = sk.pal
    var drag by remember { mutableStateOf<Double?>(null) }
    val dur = Bar.dur
    val pos = drag ?: Bar.pos
    // 6.2 · con el visualizador encendido, la barra es el visualizador (más alta; los tiempos, debajo a los lados)
    if (viz) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val k = if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f
            VisualSeek(sk, MiniVisual.style(), k, drag != null, Modifier.fillMaxWidth().height(46.dp).spot("np-seek").semantics { contentDescription = "Posición" }
                .pointerInput(dur) { detectTapGestures { o -> if (dur > 0) Player.seek((o.x / maxOf(1f, size.width.toFloat())).coerceIn(0f, 1f) * dur) } }
                .pointerInput(dur) {
                    fun at(x: Float): Double = (x / maxOf(1f, size.width.toFloat())).coerceIn(0f, 1f) * dur
                    detectHorizontalDragGestures(onDragStart = { o -> if (dur > 0) drag = at(o.x) }, onDragEnd = { drag?.let { Player.seek(it) }; drag = null }, onDragCancel = { drag = null }) { ch, _ -> if (dur > 0) { drag = at(ch.position.x); ch.consume() } }
                })
            if (Uso.info("time")) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T(fmtT(pos), 12f * Nativo.sysFont, p.muted, family = Mono, maxLines = 1)
                Spacer(Modifier.weight(1f))
                T(if (Bar.live) "EN VIVO" else fmtT(dur), 12f * Nativo.sysFont, p.muted, family = Mono, maxLines = 1)
            }
        }
        return
    }
    val times = Uso.info("time")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (times) T(fmtT(pos), 12f * Nativo.sysFont, p.muted, family = Mono, maxLines = 1)
        Box(Modifier.weight(1f).height(20.dp).semantics { contentDescription = "Posición" }
            .pointerInput(dur) {
                fun at(x: Float): Double { val th = 8.dp.toPx(); return ((x - th) / maxOf(1f, size.width - 2 * th)).coerceIn(0f, 1f) * dur }
                detectTapGestures { o -> if (dur > 0) Player.seek(at(o.x)) }
            }
            .pointerInput(dur) {
                fun at(x: Float): Double { val th = 8.dp.toPx(); return ((x - th) / maxOf(1f, size.width - 2 * th)).coerceIn(0f, 1f) * dur }
                detectHorizontalDragGestures(onDragStart = { o -> if (dur > 0) drag = at(o.x) }, onDragEnd = { drag?.let { Player.seek(it) }; drag = null }, onDragCancel = { drag = null }) { ch, _ -> if (dur > 0) { drag = at(ch.position.x); ch.consume() } }
            }) { Range(sk, if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f, drag != null) }
        if (times) T(if (Bar.live) "EN VIVO" else fmtT(dur), 12f * Nativo.sysFont, p.muted, family = Mono, maxLines = 1)
    }
}

/** Una etiqueta «hifi» (letra pequeña de máquina, con borde redondo). */
@Composable
private fun Hifi(sk: Skin, text: String, on: Boolean = false, icon: String? = null, onClick: (() -> Unit)? = null) {
    val p = sk.pal
    var m = Modifier.clip(CircleShape).border(sk.b, if (on) p.accent else p.line2, CircleShape)
    if (onClick != null) m = m.press(onClick = onClick)
    Row(m.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (icon != null) Ico(icon, 12f, if (on) p.accent else p.muted)
        T(text, 10.56f * Nativo.sysFont, if (on) p.accent else p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .08f, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NpChips(sk: Skin, t: Track?) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (t?.kind != "yt") {
            Hifi(sk, "Letra", Ventanas.lyOn) { Letras.setOpen(!Ventanas.lyOn) }
            Hifi(sk, "Visual", Ventanas.vizOn) { VizCtl.setNP(!Ventanas.vizOn) }
        }
        if (t != null && !t.net) Hifi(sk, if (Tubo.clipBusy) "Buscando…" else "Videoclip") { if (!Tubo.clipBusy) Tubo.clip(Player.current()) }
        // 8.3 b3 · cantarla, sin su voz
        if (Karaoke.usable(t)) Box(Modifier.spot("np-karaoke")) { Hifi(sk, "Karaoke") { Player.current()?.let { Karaoke.open(it) } } }
        val q = t?.let { Biblio.quality(it) }
        if (Uso.info("qual")) Hifi(sk, if (t != null && t.net) (if (t.kind == "radio") "RADIO EN DIRECTO" else if (t.kind == "yt") "YOUTUBE" else "AVANCE 30 S") else (q?.short ?: "DIRECTO"))
        if (t != null && t.album.isNotEmpty()) Hifi(sk, t.album)
        // 6.2 · si va más deprisa o más despacio, se ve (y tocándolo se cambia)
        if (MenuCancion.speed != 1f && t != null && !t.net) Hifi(sk, "VELOCIDAD " + MenuCancion.x(MenuCancion.speed), true) { Ventanas.open("speed") }
        val left = Player.sleepLeft()
        val mins = if (left != null && left > 0) ((left + 59999) / 60000).toInt() else 0
        Box(Modifier.spot("np-dormir")) { Hifi(sk, if (mins > 0) "Para en $mins min" else "Dormir", mins > 0, I_MOON) { Ventanas.open("sleep") } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NpBrain(sk: Skin, t: Track?) {
    if (t == null || t.kind == "yt") return
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SmallBtn(sk, "Más como esta", 12.8f) { Nova.moreLike(t) }
        SmallBtn(sk, "No me la pongas más", 12.8f) { Nova.ban(t) }
    }
}

/** Un botón pequeño («btn small»), con el tamaño de letra que se le diga. */
@Composable
internal fun SmallBtn(sk: Skin, text: String, size: Float = 13.6f, primary: Boolean = false, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = sk.pal
    val shape = sk.r(11f)
    var m = Modifier.press(enabled = enabled, onClick = onClick).clip(shape)
    m = if (primary) m.background(p.grad) else m.background(ink(.04f)).border(sk.b, if (on) p.accent else p.line2, shape)
    Box(m.graphicsLayer { alpha = if (enabled) 1f else .5f }.padding(horizontal = 13.dp + sk.b, vertical = 8.dp + sk.b), contentAlignment = Alignment.Center) {
        T(text, size * sk.tk, if (primary) p.onAccent else if (on) p.accent else p.fg, weight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun NpQueue(sk: Skin) {
    val p = sk.pal
    val q = Player.queue; val qi = Player.qi
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    val up = (qi + 1 until min(q.size, qi + 9)).mapNotNull { i -> Lib.byId(q[i])?.let { it to i } }
    if (up.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T("A CONTINUACIÓN", 11.2f * Nativo.sysFont, p.muted, family = Mono, weight = FontWeight.SemiBold, ls = .16f, maxLines = 1)
        up.forEachIndexed { k, (t, i) ->
            key(t.id + "|" + i) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shape = sk.r(12f)
                    Row(Modifier.weight(1f).clip(shape).background(hole(.28f)).border(sk.b, p.line, shape).press { Player.jumpTo(i) }
                        .padding(horizontal = 8.dp + sk.b, vertical = 6.dp + sk.b), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(Player.uiTrack(t), sk, 38f, 8f)
                        Column(Modifier.weight(1f)) {
                            T(t.title, 15f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                            T(t.artist, 12.8f * sk.tk, p.muted, maxLines = 1)
                        }
                    }
                    if (k > 0) Box(Modifier.size(34.dp).press { Player.queueUp(i) }.semantics { contentDescription = "Subir ${t.title}" }, contentAlignment = Alignment.Center) { Ico(I_UP, 16f, p.muted, sw = 2.2f) }
                    Box(Modifier.size(34.dp).press { Player.queueDel(i) }.semantics { contentDescription = "Quitar ${t.title} de la cola" }, contentAlignment = Alignment.Center) { Ico(I_X, 16f, p.muted, sw = 2.2f) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- las ventanas pequeñas (con fondo oscuro)
/**
 * (8.2 beta 4) scroll: para volver arriba al cambiar de paso; footer: lo de abajo que siempre se ve (los botones de los
 * pasos de «Crear un remix»), fuera de lo que se desliza.
 */
@Composable
internal fun Modal(sk: Skin, label: String, onOutside: () -> Unit, scroll: ScrollState? = null, footer: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val p = sk.pal
    // 7.0 · el fondo aparece y la ventana llega desde un poco más abajo y algo más pequeña (según «Tu forma de usarla»:
    // con «suaves» solo aparece; sin animaciones, ya está); lo de dentro entra en cascada
    // (9.0 · y al cerrarla se va como vino, más deprisa: baja un poco, encoge y se apaga)
    val lv = remember { Mov.nivel() }; val sale = LocalSale.current
    val a = remember { Animatable(if (lv == 0) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) a.animateTo(1f, tween(Mov.ms(lv, 260), easing = CURVA)) }
    remember { Cascada.enter(); 0 }
    val own = rememberScrollState()
    val sc = scroll ?: own
    // (8.2 beta 4 · aunque sea larga, sin meterse bajo la barra de arriba —la hora, la batería— ni bajo la raya de gestos)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = (a.value * 1.6f).coerceAtMost(1f) * Pila.queda(sale.value) }.background(Color(0xB3040308)).pointerInput(Unit) { detectTapGestures { onOutside() } }
        .padding(start = 16.dp, end = 16.dp, top = maxOf(16f, Nativo.topInset() + 8f).dp, bottom = maxOf(16f, Bar.inset.toFloat() + 8f).dp),
        contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape((20f * sk.round).dp)
        val panel = Modifier.widthIn(max = 440.dp).fillMaxWidth().spot("ventana").semantics { contentDescription = label }
            .graphicsLayer {
                val v = a.value; val s = sale.value
                if ((v < 1f || s > 0f) && lv >= 2) { translationY = ((1f - v) * Mov.dist(lv, 18f) + s * Mov.dist(lv, 14f)).dp.toPx(); val k = 1f - (if (lv == 3) 0.1f else 0.05f) * (1f - v + s); scaleX = k; scaleY = k }
            }
            .glow(p.glow, (20f * sk.round).dp, 50.dp, 0.dp, (-18).dp)
            .clip(shape).background(p.panelSolid)
            .border(sk.b, Brush.linearGradient(0f to p.accent, .4f to Color.Transparent, .6f to Color.Transparent, 1f to p.accent2), shape)
            .pointerInput(Unit) { detectTapGestures { } }
        if (footer == null) Column(panel.verticalScroll(sc).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        else Column(panel) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(sc).padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            Box(Modifier.fillMaxWidth().height(sk.b).background(p.line))
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { footer() }
        }
    }
}

@Composable
private fun H2(sk: Skin, text: String) = T(text, 20f * sk.tk, sk.pal.fg, family = sk.display, weight = if (sk.titles == "retro") FontWeight.SemiBold else FontWeight.ExtraBold, ls = -.02f)

@Composable
private fun SleepWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    val left = Player.sleepLeft(); val on = left != null && left > 0
    val mins = if (on) ((left!! + 59999) / 60000).toInt() else 0
    Modal(sk, "Temporizador para dormir", { Ventanas.gone("sleep") }) {
        H2(sk, "Temporizador para dormir")
        T(if (on) "La música se parará en $mins ${if (mins == 1) "minuto" else "minutos"}. Puedes cambiarlo o desactivarlo." else "La música bajará poco a poco y se parará sola. Nova te dará las buenas noches.", 13.44f * sk.tk, p.muted)
        val opts = listOf("15" to "15 min", "30" to "30 min", "45" to "45 min", "60" to "1 hora", "90" to "1 h 30", "track" to "Esta canción")
        for (row in opts.chunked(3)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((v, label) in row) Box(Modifier.weight(1f).spot("sleep-$v").clip(CircleShape).background(hole(.3f)).border(sk.b, p.line2, CircleShape)
                .press { Ventanas.onUi("sleep", JSONObject().put("v", v)) }.padding(horizontal = 8.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                T(label, 14.08f * sk.tk, p.muted, weight = FontWeight.ExtraBold, maxLines = 1, align = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (on) SmallBtn(sk, "Desactivar") { Ventanas.onUi("sleep", JSONObject().put("v", "off")) }
            SmallBtn(sk, "Cerrar") { Ventanas.gone("sleep") }
        }
    }
}

@Composable
private fun Field(sk: Skin, label: String, value: String, onChange: (String) -> Unit) {
    val p = sk.pal
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        T(label, 13.12f * sk.tk, p.muted, weight = FontWeight.Bold)
        val shape = sk.r(11f)
        BasicTextField(value, onChange, Modifier.fillMaxWidth().clip(shape).background(hole(.4f)).border(sk.b, p.line2, shape).padding(horizontal = 13.dp, vertical = 11.dp),
            textStyle = style(15f * sk.tk, p.fg), singleLine = true, cursorBrush = SolidColor(p.accent))
    }
}

@Composable
private fun EditWindow(sk: Skin) {
    val p = sk.pal
    if (Ventanas.editKind == "clip") {
        Modal(sk, "Nombre de la grabación", { Ventanas.gone("edit") }) {
            H2(sk, "Nombre de la grabación")
            Field(sk, "Título", Ventanas.editTitle) { Ventanas.editTitle = it.take(160) }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SmallBtn(sk, "Cancelar") { Ventanas.gone("edit") }
                SmallBtn(sk, "Guardar", primary = true) { Ventanas.saveEdit() }
            }
        }
        return
    }
    val t = Lib.byId(Ventanas.editId) ?: return
    Modal(sk, "Editar canción", { Ventanas.gone("edit") }) {
        H2(sk, "Editar canción")
        Field(sk, "Título", Ventanas.editTitle) { Ventanas.editTitle = it }
        Field(sk, "Artista", Ventanas.editArtist) { Ventanas.editArtist = it }
        Field(sk, "Álbum", Ventanas.editAlbum) { Ventanas.editAlbum = it }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            @Suppress("UNUSED_VARIABLE") val cg = Ventanas.editCoverGen
            val nb = Ventanas.editCover
            Box(Modifier.size(72.dp).clip(sk.r(12f))) {
                if (Ventanas.editCoverSet && nb != null) {
                    val img = remember(cg) { android.graphics.BitmapFactory.decodeByteArray(nb, 0, nb.size)?.asImageBitmap() }
                    if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else if (Ventanas.editCoverSet) Cover(Player.uiTrack(t).let { UiTrack("none", it.title, it.artist, it.album, it.folder, it.dur, it.added, it.plays, it.last, it.liked, it.demo, it.mine, it.dev, false, it.hue) }, sk, 72f, 12f)
                else Cover(Player.uiTrack(t), sk, 72f, 12f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallBtn(sk, "Cambiar portada") { Ventanas.pickCover() }
                SmallBtn(sk, "Quitar portada") { Ventanas.editCover = null; Ventanas.editCoverSet = true; Ventanas.editCoverGen++ }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Cancelar") { Ventanas.gone("edit") }
            SmallBtn(sk, "Guardar", primary = true) { Ventanas.saveEdit() }
        }
    }
}

/** «Órbita se ha actualizado»: lo nuevo de esta versión. */
@Composable
private fun NewsWindow(sk: Skin) {
    val p = sk.pal
    // (9.0 beta 3 · los botones, siempre a la vista: con la lista larga quedaban abajo del todo. Y el grande lleva a lo nuevo)
    Modal(sk, Novedades.titulo, { Ventanas.gone("news") }, footer = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Vale") { Ventanas.gone("news") }
            SmallBtn(sk, "Ver lo que sé de ti", primary = true) { Ventanas.gone("news"); Saber.open() }
        }
    }) {
        Eyebrow(Novedades.ver, sk)
        H2(sk, Novedades.titulo)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (x in Novedades.items) Row {
                T("•", 15f * sk.tk, p.muted, Modifier.width((15f * 1.1f * sk.tk).dp))
                val parts = x.split("**")
                val txt = androidx.compose.ui.text.buildAnnotatedString { parts.forEachIndexed { i, s -> if (i % 2 == 1) { pushStyle(androidx.compose.ui.text.SpanStyle(color = p.fg, fontWeight = FontWeight.Bold)); append(s); pop() } else append(s) } }
                androidx.compose.foundation.text.BasicText(txt, Modifier.weight(1f).lines(15f * sk.tk * 1.45f), style = style(15f * sk.tk, p.muted))
            }
        }
    }
}

/** La letra de una canción: pegarla (con tiempos irá sincronizada) o dejarla vacía para borrarla. */
@Composable
private fun LyEditWindow(sk: Skin) {
    val p = sk.pal
    Modal(sk, "Letra de «${Ventanas.lyEditTitle}»", { Ventanas.gone("lyedit") }) {
        H2(sk, "Letra de «${Ventanas.lyEditTitle}»")
        T("Pega la letra. Si cada línea lleva su tiempo, como [01:23.45], irá sincronizada con la música. Déjala vacía para borrarla.", 13.44f * sk.tk, p.muted)
        val shape = RoundedCornerShape(11.dp)
        BasicTextField(Ventanas.lyText, { Ventanas.lyText = it.take(20000) }, Modifier.fillMaxWidth().heightIn(min = 220.dp).clip(shape).background(hole(.4f)).border(sk.b, p.line2, shape).padding(horizontal = 13.dp, vertical = 11.dp),
            textStyle = style(14.4f * sk.tk, p.fg), cursorBrush = SolidColor(p.accent))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Cancelar") { Ventanas.gone("lyedit") }
            SmallBtn(sk, "Guardar", primary = true) { Letras.save(Ventanas.lyEditId, Ventanas.lyText); Ventanas.gone("lyedit") }
        }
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
    val shape = sk.r(14f)
    Row(Modifier.graphicsLayer { val f = (1f - a.value) + sale.value; if (f > 0f) { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (1f - f).coerceIn(0f, 1f); translationY = f * Mov.dist(lv, 30f).dp.toPx() } }.padding(bottom = (186f + Bar.inset.toFloat()).dp).widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 16.dp)
        .glow(p.glow, (14f * sk.round).dp, 30.dp, 0.dp, (-12).dp).clip(shape).background(p.panelSolid).border(sk.b, p.line2, shape)
        .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(if (j.cancel) "Parando…" else "Importando ${j.done} de ${j.total}" + if (j.skipped > 0) " · ${j.skipped} ya estaban" else "", 13.44f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1, num = true)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(ink(.12f))) {
                Box(Modifier.fillMaxWidth(if (j.total > 0) j.done.toFloat() / j.total else 0f).height(6.dp).background(p.grad))
            }
        }
        SmallBtn(sk, "Parar") { Biblio.stopImport() }
    }
}
