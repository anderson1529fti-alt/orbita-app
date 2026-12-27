package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/*
 * 9.0 beta 3 · «Lo que sé de ti», en una hoja: arriba, Nova dice cuánto lleváis juntos; debajo, lo que le has contado y, en renglones que
 * se abren, tus gustos, cómo escuchas, lo que le pides, lo que hacéis juntos y de qué habláis. Lo que se recuerda se puede volver a
 * poner, cambiar o borrar.
 */

/** Lo que sale de todo lo escuchado. Se cuenta aparte: con años de música lleva su tiempo. */
internal class Sabido(val dias: Int, val oidas: Int, val gustos: String, val aprendido: List<String>, val recuerdos: List<Recuerdos.Mem>, val con: List<Pair<String, Int>>)

/** Cómo está la hoja: lo contado, los renglones abiertos y lo último que Nova ha dicho en ella. */
internal object LoQueSe {
    private val main = Handler(Looper.getMainLooper())
    var sabido by mutableStateOf<Sabido?>(null); private set
    var abiertos by mutableStateOf(setOf<String>()); private set
    var dice by mutableStateOf(""); private set
    fun abre(id: String) { abiertos = if (id in abiertos) abiertos - id else abiertos + id }
    fun entra() { dice = ""; abiertos = emptySet() }
    /** Lo cuenta (al abrirla, y otra vez si cambia algo). */
    fun cuenta() = Libreta.aparte {
        Memoria.abre(); val ahora = System.currentTimeMillis(); val todo = Memoria.stats(0)
        val s = Sabido(if (todo.first == 0L) 0 else ((ahora - todo.first) / DIA).toInt(), todo.plays, Cerebro.gustosEnCorto(), Cerebro.memFacts(), Recuerdos.memories(), Retrato.reparte(Memoria.historial.conQue(ahora - 90 * DIA)))
        main.post { sabido = s }
    }
    /** Algo que se le cuenta desde aquí: lo apunta y contesta en su bocadillo. */
    fun apunta(texto: String) { val t = Saber.cuenta(texto); if (t.isNotEmpty()) dice = t; Mascota.pide { it.haz(Gesto.ASIENTE); it.pon(Cara.FELIZ, 3f) } }
    private const val DIA = 86_400_000L
}

/** Cuántos se ven de cada lista antes de «Ver más», y cuántos salen cada vez. */
private const val DE_ENTRADA = 6
private const val DE_MAS = 20

@Composable
internal fun SaberHoja(sk: Skin) {
    remember { LoQueSe.entra(); 0 }
    LaunchedEffect(Libreta.ver, Saber.ver) { LoQueSe.cuenta() }
    val sc = rememberScrollState()
    BoxWithConstraints {
        CompositionLocalProvider(LocalPildora provides true, LocalEstrecho provides (maxWidth < 375.dp)) {
            Hoja("saber", sk, "Lo que sé de ti", sc = sc) {
                Titular("Lo que sé de ti", sk, Modifier.spot("saber"))
                NovaCuenta(sk, sc)
                Box(Modifier.cascade(1)) { SobreTi(sk) }
                Box(Modifier.cascade(2).padding(top = 12.dp)) { LoDemas(sk) }
                Column(Modifier.cascade(3).padding(top = 14.dp)) { AlFinal(sk) }
            }
        }
    }
}

// ================================================================ ella, y lo que dice
private const val ALTO_NOVA = 116
@Composable
private fun NovaCuenta(sk: Skin, sc: ScrollState) {
    val p = sk.pal; val s = LoQueSe.sabido; @Suppress("UNUSED_VARIABLE") val v = Saber.ver + Ver.n; val alto = ALTO_NOVA * LocalDensity.current.density
    var tarda by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(500); tarda = true }
    val cosas = Saber.facts().size + (if (Saber.name().isEmpty()) 0 else 1)
    val t = LoQueSe.dice.ifEmpty { if (s != null) Retrato.saluda(s.dias, s.oidas, cosas, Memoria.on()) else if (tarda) "Déjame hacer memoria…" else "" }
    LaunchedEffect(Unit) { Mascota.pide { it.haz(Gesto.SALUDA); it.pon(Cara.FELIZ, 3.4f) } }
    LaunchedEffect(t) { if (t.isNotEmpty()) Mascota.hablaHasta = SystemClock.uptimeMillis() + t.split(' ').size * 250L + 300L }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(90.dp, ALTO_NOVA.dp), contentAlignment = Alignment.Center) {
            if (Mascota.on()) NovaMascota(204.dp, Modifier.sobresale(204f, 204f, (ALTO_NOVA - 204) / 2f + 3f), toque = true, claro = p.light, activa = { sc.value < alto && Ventanas.stack.lastOrNull() == "saber" })
            else BigAvatar(sk, 78f)
        }
        BoxWithConstraints(Modifier.weight(1f).bocadillo(ink(.085f)).padding(start = 27.dp, end = 16.dp, top = 13.dp, bottom = 14.dp).heightIn(min = 70.dp), contentAlignment = Alignment.CenterStart) {
            if (t.isNotEmpty()) Palabras(t, { Int.MAX_VALUE }, sk, maxWidth.value, entra = true)
        }
    }
}
/** El fondo de lo que dice alguien que está a la izquierda, con su pico. */
private fun Modifier.bocadillo(c: Color) = drawWithCache {
    val x = 11.dp.toPx(); val y = size.height / 2; val h = 8.dp.toPx()
    val q = Path().apply { addRoundRect(RoundRect(x, 0f, size.width, size.height, CornerRadius(22.dp.toPx()))); moveTo(x + 1f, y - h); quadraticTo(x - 2.dp.toPx(), y - h * .1f, 0f, y + h * .5f); quadraticTo(x * .7f, y + h * .6f, x + 1f, y + h); close() }
    onDrawBehind { drawPath(q, c) }
}

// ================================================================ los renglones de dentro
/** Algo de lo que se acuerda: lo que es, cuándo ([luce]: aún está por llegar) y, a la derecha, lo que se puede hacer con ello. */
@Composable
private fun Apuntado(texto: String, nota: String, sk: Skin, primero: Boolean, dib: Dibujo? = null, luce: Boolean = false, botones: @Composable RowScope.() -> Unit = {}) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().drawBehind { if (!primero) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }.heightIn(min = 52.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dib != null) Dibuja(dib, 21f, p.accent, Modifier.padding(end = 11.dp))
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            T(texto, 15.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.3f)
            if (nota.isNotEmpty()) T(nota, 13.5f * sk.tk, if (luce) p.accent else p.muted, weight = if (luce) FontWeight.Bold else FontWeight.Medium, lh = 1.3f)
        }
        Row(Modifier.alBorde(), verticalAlignment = Alignment.CenterVertically, content = botones)
    }
}
/** Los botones de un renglón van en cajas de 44: así lo que acaba donde acaba el renglón es el dibujo, y no el aire que lleva alrededor. */
private fun Modifier.alBorde() = layout { m, c -> val q = m.measure(c); val s = min(q.width, 12.dp.roundToPx()); layout(q.width - s, q.height) { q.place(0, 0) } }
/** Algo que ha aprendido ella sola: no se cambia, se lee. */
@Composable
private fun Aprendido(texto: String, sk: Skin, pon: (() -> Unit)? = null) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().padding(vertical = if (pon == null) 5.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) {
            Spacer(Modifier.padding(top = (7.4f * sk.tk).dp, end = 11.dp).size(6.dp).background(p.accent, CircleShape))
            T(texto, 15f * sk.tk, p.fg, weight = FontWeight.Medium, lh = 1.38f)
        }
        if (pon != null) Box(Modifier.alBorde()) { Pon("Ponerla", sk, pon) }
    }
}
@Composable
private fun Pon(dice: String, sk: Skin, toca: () -> Unit) = Redondo(Dib.PLAY, dice, sk.pal.accent, "saber-pon", 21f, toca)
/** La ✕ de un renglón: al tocarla pregunta, y con el segundo toque se borra (a los tres segundos se queda como estaba). */
@Composable
private fun Quitar(que: String, sk: Skin, borra: () -> Unit) {
    val p = sk.pal; var seguro by remember { mutableStateOf(false) }; LaunchedEffect(seguro) { if (seguro) { delay(3000); seguro = false } }
    if (!seguro) Redondo(Dib.QUITA, "Borrar $que", p.muted, "saber-quita", 18f) { seguro = true }
    else Box(Modifier.asoma(1f, .5f).padding(end = 12.dp).height(44.dp).semantics { contentDescription = "Borrar $que: toca otra vez"; role = Role.Button }.press(.94f, feel = true) { seguro = false; borra() }, contentAlignment = Alignment.Center) {
        Box(Modifier.height(36.dp).background(p.bad.copy(alpha = .18f), CircleShape).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) { T("¿Borrar?", 14f * sk.tk, p.bad, weight = FontWeight.Bold, maxLines = 1) }
    }
}
/** Una lista de la que se ven los primeros; los demás, de veinte en veinte. */
@Composable
private fun <T> Lista(l: List<T>, nombre: (T) -> String, sk: Skin, fila: @Composable (Int, T) -> Unit) {
    var hasta by remember { mutableIntStateOf(DE_ENTRADA) }
    Filas(l.take(hasta), nombre, 0.dp, Modifier.fillMaxWidth(), fila)
    if (l.size > hasta) BotonAj("Ver más (${Retrato.miles(l.size - hasta)})", sk, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) { hasta += DE_MAS }
}

// ================================================================ lo que le has contado
private const val NOMBRE = "nombre"
@Composable
private fun SobreTi(sk: Skin) = Recuadro("saber.ti", "Sobre ti", sk) { _ ->
    val v = Saber.ver + Ver.n; val quien = Saber.name(); val ahora = remember(v) { System.currentTimeMillis() }; val l = remember(v) { Retrato.ordena(Saber.facts(), ahora, Memoria.tz) }
    var cambia by remember { mutableStateOf("") }
    if (quien.isEmpty()) CampoAj("", "¿Cómo te llamas?", sk, Modifier.spot("saber-nombre").padding(bottom = 8.dp), vacioVale = false) { Saber.pickName(it) }
    else if (cambia == NOMBRE) Cambiando(quien, "Tu nombre", 30, sk, { Saber.pickName(it) }, { Saber.pickName(null) }) { cambia = "" }
    else Apuntado("Te llamas $quien", "", sk, true) { Redondo(Dib.LAPIZ, "Cambiar tu nombre", sk.pal.muted, "saber-nombre", 19f) { cambia = NOMBRE } }
    if (l.isEmpty()) Parrafo("Cuéntame cosas y me acordaré: «vivo en Madrid», «mi hermana se llama Ana», «mañana tengo un examen».", sk, Modifier.padding(top = 6.dp))
    Lista(l, { Json.s(it["id"]) }, sk) { i, f ->
        val id = Json.s(f["id"]); val t = Saber.second(f)
        if (cambia == id) Cambiando(t, "Lo que debo recordar", 300, sk, { Saber.editFact(id, it) }, { Saber.delFact(id) }) { cambia = "" }
        else Apuntado(t, Retrato.cuando(f, ahora, Memoria.tz), sk, i == 0 && quien.isEmpty(), luce = Json.l(f["dia"]) > ahora - 86_400_000L) { Redondo(Dib.LAPIZ, "Cambiar o borrar", sk.pal.muted, "saber-cambia", 19f) { cambia = id } }
    }
    // (al guardarlo se queda en blanco, para lo siguiente)
    var veces by remember { mutableIntStateOf(0) }
    key(veces) { CampoAj("", "Cuéntame algo más", sk, Modifier.padding(top = 12.dp).spot("saber-anadir"), max = 300, vacioVale = false) { LoQueSe.apunta(it); veces++ } }
}
/** Lo que se está cambiando: su campo, y debajo borrarlo o dejarlo. */
@Composable
private fun Cambiando(texto: String, pista: String, largo: Int, sk: Skin, guarda: (String) -> Unit, borra: () -> Unit, deja: () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)) {
    CampoAj(texto, pista, sk, max = largo, vacioVale = false, escribe = true) { guarda(it); deja() }
    ParDeBotones(Modifier.padding(top = 9.dp)) { m -> BotonAj("Borrar", sk, m, ancla = "saber.borra") { deja(); borra() }; BotonAj("Dejarlo así", sk, m) { deja() } }
}

// ================================================================ lo demás, en renglones que se abren
@Composable
private fun LoDemas(sk: Skin) = Recuadro("saber.mas", "", sk) { _ ->
    Ver.mira(); @Suppress("UNUSED_VARIABLE") val v = Libreta.ver + Saber.ver; val s = LoQueSe.sabido; val dias = Saber.diary(); val ahora = System.currentTimeMillis()
    val pide = Retrato.pide(Libreta.pide).replace(" veces)", "\u00A0veces)"); val busca = Libreta.busca.ultimas(1).firstOrNull()
    SeAbre("gustos", Dib.ESTRELLA, "Tus gustos", s?.gustos.orEmpty().ifEmpty { "Los iré conociendo con lo que escuches" }, sk, true) { Gustos(sk, s) }
    SeAbre("escuchas", Dib.CASCOS, "Cómo escuchas", Retrato.conQue(s?.con.orEmpty()).ifEmpty { "En casa, con auriculares, en el coche…" }, sk) { Escuchas(sk, s, ahora) }
    SeAbre("pides", Dib.BUSCAR, "Lo que me pides", pide.ifEmpty { if (busca != null) "Lo último que buscaste, «${busca.t}»" else "Todavía nada" }, sk) { Pides(sk, ahora) }
    SeAbre("juntos", Dib.CANTA, "Lo que hacemos juntos", Retrato.obras(Libreta.hechas()).ifEmpty { "Karaokes, remixes y mezclas" }, sk) { Juntos(sk, ahora) }
    SeAbre("charlas", Dib.CHARLA, "Nuestras charlas", if (!Saber.diaryOn()) "Apagado: no las apunto" else if (dias.isEmpty()) "De qué hablamos cada día" else (if (dias.size == 1) "Un día" else "${Retrato.miles(dias.size)} días") + ", el último ${Saber.dayLabel(Json.s(dias.last()["d"])).replaceFirstChar { it.lowercase() }}", sk) { Charlas(sk, dias) }
}
@Composable
private fun SeAbre(id: String, dib: Dibujo, n: String, nota: String, sk: Skin, primero: Boolean = false, dentro: @Composable ColumnScope.() -> Unit) =
    RenglonAbre(dib, n, nota, sk, id in LoQueSe.abiertos, { LoQueSe.abre(id) }, Modifier.spot("saber-$id"), ancla = "saber.$id", primero = primero, dentro = dentro)

@Composable
private fun Gustos(sk: Skin, s: Sabido?) {
    Ver.mira(); @Suppress("UNUSED_VARIABLE") val v = Saber.ver; val ps = Cerebro.prefList(); val rs = Recuerdos.routines(); val tg = Saber.taught(); val no = Cerebro.ban.toList().mapNotNull { Lib.byId(it) }
    if (s == null || s.aprendido.isEmpty() && s.recuerdos.isEmpty()) Parrafo("Todavía nada: escucha unas cuantas canciones y empezaré a conocerte.", sk)
    if (s != null) { for (x in s.aprendido) Aprendido(x, sk); for (x in s.recuerdos) Aprendido(x.text, sk, x.id?.takeIf { Lib.byId(it) != null }?.let { id -> { suena(id) } }) }
    Rotulo("Lo que me has dicho que te gusta", sk)
    if (ps.isEmpty()) Parrafo("Dime «me encanta el rap» o «no me pongas reguetón por la mañana».", sk)
    Lista(ps, { Json.s(it["id"]) }, sk) { i, x -> val id = Json.s(x["id"]); val dicho = Json.s(x["said"])
        Apuntado(Recuerdos.describePref(x), if (dicho.isEmpty()) "" else "«$dicho»", sk, i == 0) { Quitar("esto", sk) { Cerebro.savePrefs(Cerebro.prefList().filter { Json.s(it["id"]) != id }); Ver.bump(); Paginas.mark("tu") } }
    }
    if (rs.isNotEmpty()) { Rotulo("Al abrir Órbita", sk); Lista(rs, { Json.s(it["id"]) }, sk) { i, r -> val id = Json.s(r["id"])
        Apuntado(Json.s(r["request"]).replaceFirstChar { it.uppercase() }, Cerebro.cap(Recuerdos.whenText(Json.obj(r["when"]))), sk, i == 0) { Quitar("la rutina", sk) { Recuerdos.saveRoutines(Recuerdos.routines().filter { Json.s(it["id"]) != id }); Ver.bump() } } } }
    if (tg.isNotEmpty()) { Rotulo("Estilos que me enseñaste", sk); Lista(tg, { it.first }, sk) { i, (k, t) -> Apuntado(t, "", sk, i == 0) { Quitar("el estilo", sk) { Saber.forgetTaught(k) } } } }
    if (no.isNotEmpty()) { Rotulo("No me las pongas más", sk); Lista(no, { it.id }, sk) { i, t -> Apuntado(t.title, t.artist, sk, i == 0) { BotonAj("Que vuelva", sk, justo = true) { Cerebro.unban(t.id); Ver.bump(); Paginas.mark("tu") } } } }
}
private fun suena(id: String) { if (Player.current()?.id == id) { if (!Player.playing) Player.resume() } else Buscar.playLib(id) }

// ================================================================ cómo escuchas
private fun clase(c: String) = when (c) { Con.AURICULARES -> "Auriculares"; Con.COCHE -> "Coche"; Con.ALTAVOZ -> "Altavoz"; else -> "Móvil" }
@Composable
private fun Escuchas(sk: Skin, s: Sabido?, ahora: Long) {
    @Suppress("UNUSED_VARIABLE") val v = Libreta.ver; val con = s?.con.orEmpty(); val bt = Libreta.aparatos(); val partes = Libreta.favoritas()
    if (con.isEmpty()) Parrafo("Me fijo en si suena por el móvil, con auriculares, en el coche o en un altavoz. Luego puedes pedirme «pon lo del coche».", sk) else ConQueSuena(con, sk)
    if (bt.isNotEmpty()) { Rotulo("Por Bluetooth", sk); Lista(bt, { it.nombre }, sk) { i, a ->
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Apuntado(a.nombre, Recordar.rato(a.sec).replaceFirstChar { it.uppercase() } + (if (a.ult > 0) ", la última vez ${Recordar.hace(a.ult, ahora, Memoria.tz)}" else ""), sk, i == 0) { Quitar(a.nombre, sk) { Libreta.olvidaAparato(a.nombre) } }
            Tira(listOf(Con.AURICULARES, Con.COCHE, Con.ALTAVOZ).map { it to clase(it) }, a.clase, sk, "Qué es ${a.nombre}") { Libreta.esEl(a.nombre, it) }
        } } }
    if (partes.isNotEmpty()) { Rotulo("Las partes que repites", sk); Lista(partes, { it.first }, sk) { i, (id, de, a) -> val t = Lib.byId(id)
        Apuntado(t?.title ?: "", "De ${Cerebro.fmt(de)} a ${Cerebro.fmt(a)}", sk, i == 0) { Pon("Poner esa parte", sk) { Libreta.ponParte(id, de) }; Quitar("la parte", sk) { Libreta.olvidaParte(id) } } } }
}
/** De cada cien canciones, cuántas con cada cosa: una barra partida, y debajo qué es cada trozo. */
@Composable
private fun ConQueSuena(l: List<Pair<String, Int>>, sk: Skin) {
    val p = sk.pal; val lv = remember { Mov.nivel() }; val x = remember { Animatable(if (lv == 0) 1f else 0f) }; LaunchedEffect(Unit) { x.animateTo(1f, tween(Mov.ms(lv, 700), easing = CURVA)) }
    fun color(c: String) = when (c) { Con.AURICULARES -> p.accent; Con.COCHE -> p.accent2; Con.ALTAVOZ -> lerp(lerp(p.accent, p.accent2, .5f), p.fg, .45f); else -> ink(.36f) }
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "De cada cien canciones: " + l.joinToString { "${clase(it.first)}, ${it.second}" } }) {
        Spacer(Modifier.padding(top = 4.dp).fillMaxWidth().height(14.dp).drawBehind {
            val g = 3.dp.toPx(); val an = size.width - g * (l.size - 1); val r = CornerRadius(size.height / 2); var y = 0f
            for ((c, n) in l) { val w = max(size.height * .5f, an * n / 100f) * x.value; drawRoundRect(color(c), Offset(y, 0f), Size(min(w, size.width - y), size.height), r); y += w + g }
        })
        HFlow(16.dp, 6.dp, Modifier.fillMaxWidth().padding(top = 11.dp)) { for ((c, n) in l) Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.padding(end = 7.dp).size(9.dp).drawBehind { drawCircle(color(c)) }); T(clase(c), 14f * sk.tk, p.fg, weight = FontWeight.SemiBold, maxLines = 1); T(" $n %", 14f * sk.tk, p.muted, weight = FontWeight.Medium, maxLines = 1)
        } }
    }
}

// ================================================================ lo que le pides, lo que hacéis juntos y de qué habláis
@Composable
private fun Pides(sk: Skin, ahora: Long) {
    @Suppress("UNUSED_VARIABLE") val v = Libreta.ver; val pide = Libreta.pide; val busca = Libreta.busca.ultimas(60); val l = pide.masVeces(60).let { m -> m + pide.ultimas(60).filter { it !in m } }
    if (l.isEmpty() && busca.isEmpty()) Parrafo("Aquí saldrán las cosas que más me pidas y lo que busques, para repetirlas con un toque.", sk)
    Lista(l, { it.k }, sk) { i, a -> Apuntado("«${a.t}»", (if (a.n > 1) "${a.n} veces, la última " else "Me lo pediste ") + Recordar.hace(a.ult, ahora, Memoria.tz), sk, i == 0) { Pon("Pedirlo otra vez", sk) { Hojas.fuera("saber"); Ordenes.repite(a.t) }; Quitar("esto", sk) { Libreta.olvidaPedido(a.k) } } }
    if (busca.isNotEmpty()) { if (l.isNotEmpty()) Rotulo("Lo que has buscado", sk); Lista(busca, { it.k }, sk) { i, a ->
        Apuntado(a.t, Recordar.hace(a.ult, ahora, Memoria.tz).replaceFirstChar { it.uppercase() }, sk, i == 0) { Redondo(Dib.BUSCAR, "Buscarlo otra vez", sk.pal.accent, "saber-busca", 20f) { Hojas.fuera("saber"); Buscar.otraVez(a.t) }; Quitar("esto", sk) { Libreta.olvidaBusqueda(a.k) } } } }
}
@Composable
private fun Juntos(sk: Skin, ahora: Long) {
    @Suppress("UNUSED_VARIABLE") val v = Libreta.ver; val l = Libreta.hechas().asReversed()
    if (l.isEmpty()) Parrafo("Aquí quedarán tus karaokes con su nota, tus remixes y tus mezclas de DJ.", sk)
    Lista(l, { it.clave }, sk) { i, o ->
        val dib = when (o.que) { "karaoke" -> Dib.CANTA; "mezcla" -> Dib.MEZCLA; else -> Dib.REMIX }; val cual = remember(o) { Libreta.cancionDe(o) }
        Apuntado(o.titulo, (if (o.nota >= 0) "Nota ${o.nota.roundToInt()}" else Obra.nombre(o.que).replaceFirstChar { it.uppercase() }) + ", " + Recordar.hace(o.ts, ahora, Memoria.tz), sk, i == 0, dib) {
            if (cual != null) Pon(if (o.que == "karaoke") "Cantarla otra vez" else "Escucharlo", sk) { if (o.que == "karaoke") { Hojas.fuera("saber"); Karaoke.open(cual) } else suena(cual.id) }
            Quitar("esto", sk) { Libreta.olvidaObra(o) }
        }
    }
}
@Composable
private fun Charlas(sk: Skin, dias: List<Map<String, Any?>>) {
    Ver.mira(); val on = Saber.diaryOn()
    Tecla("Recordar de qué hablamos", on, sk, Modifier.spot("saber-diario"), "Los temas de cada día, no lo que dices.", ancla = "saber.diario") { Saber.pickDiaryOn(!on); if (on) Nativo.toast("Ya no apunto nuestras charlas, y he borrado las que tenía") }
    Spacer(Modifier.height(6.dp))
    Lista(dias.asReversed(), { Json.s(it["d"]) }, sk) { i, e -> val d = Json.s(e["d"]); Apuntado(Saber.dayLabel(d), Saber.dayText(e), sk, i == 0) { Quitar("ese día", sk) { Saber.delDay(d) } } }
    if (dias.size > 1) BotonSeguro("Borrar todas las charlas", sk, Modifier.fillMaxWidth().padding(top = 8.dp)) { Saber.clearDiary() }
}

// ================================================================ al final
@Composable
private fun AlFinal(sk: Skin) {
    Ver.mira(); val on = Memoria.on()
    Tecla("Recordar lo que escucho", on, sk, Modifier.spot("saber-recuerda"), "Con eso hago «Para ti hoy», la radio y tus mezclas.", ancla = "saber.recuerda") { Paginas.toggleMem() }
    Parrafo("Todo esto se queda en tu móvil y va en la copia de seguridad que tú guardes." + (if (Ia.ready()) " Si contesta Claude, le llega solo lo que haga falta para responderte." else "") + " Al borrarlo, tus canciones, tus favoritas y tus listas no se tocan.", sk, Modifier.padding(start = 4.dp, end = 4.dp, top = 13.dp, bottom = 14.dp))
    BotonSeguro("Borrar todo lo que sé de ti", sk, Modifier.fillMaxWidth().spot("saber-borrar"), ancla = "saber.borrar") { Saber.clearAll() }
}
