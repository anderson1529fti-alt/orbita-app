package __PACKAGE__

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 9.0 beta 4 · «¿Cómo lo quieres?»: una tarjeta con su dibujo (la elegida, en marcha), o con tus palabras; lo que dura y cuánto habla
 * Nova. Arriba, lo que ella recomienda para esas canciones; abajo del todo, plegado, lo demás. Es la segunda pantalla de [RemixHoja].
 */
@Composable
internal fun RemixComo(sk: Skin, lv: Int) {
    val p = sk.pal; val ids = Remix.picked.toList(); val n = ids.size; val va = Remix.tarjeta(); val una = Remix.convierte(n)
    LaunchedEffect(ids) { Remix.recomienda() }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().sangra(12.dp).padding(end = 12.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Redondo(Dib.ATRAS, "Volver a las canciones", p.fg, "remix-atras") { Remix.irPaso(1) }
            TitularCabe("¿Cómo lo quieres?", sk, Modifier.weight(1f).padding(start = 4.dp, end = 10.dp)); Lomos(sk, ids)
        }
        if (Remix.err.isNotEmpty()) T(Remix.err, 14.5f * sk.tk, p.bad, Modifier.padding(top = 6.dp).brota(), weight = FontWeight.SemiBold, lh = 1.35f)
        Recomienda(sk, n)
        // las tarjetas (con una sola canción, solo los géneros con su banda: la paso entera)
        val filas = Remix.TARJETAS.chunked(if (sk.tk > 1.1f) 3 else 4)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp).spot("remix-tarjetas")) {
            // (los nombres, todos del tamaño con el que cabe el más largo)
            val cabe = (maxWidth.value - 8f * (filas[0].size - 1)) / filas[0].size - 8f; val tam = tamQueCabe(remember { Remix.TARJETAS.maxBy { it.nombre.length }.nombre }, style(40f, p.fg, weight = FontWeight.Bold, ls = -.01f), cabe, 13.2f * min(sk.tk, 1.25f))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { filas.forEachIndexed { f, fila -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEachIndexed { i, t -> Estilo(sk, t, t.id == va && (n >= Remix.MIN || t.perso.isNotEmpty()), n >= Remix.MIN || t.perso.isNotEmpty(), tam, Modifier.weight(1f).brota(f * 2 + i)) }
                repeat(filas[0].size - fila.size) { Spacer(Modifier.weight(1f)) }
            } } }
        }
        val t = Remix.TARJETAS.firstOrNull { it.id == va }
        LineaViva(sk, when {
            n < Remix.minNeed() -> "Con una sola canción, elige un género y la paso entera, con mi banda."
            t != null -> "${t.nombre}: ${t.frase.replaceFirstChar { it.lowercase() }}."
            Remix.perso.isNotEmpty() -> "${Remix.persoTitulo()}, a tu manera."
            else -> "A tu manera."
        }, lv)
        // con tus palabras
        Box(Modifier.padding(top = 12.dp)) { Pidelo(sk, Remix.pide, { Remix.ponPide(it) }, "O dímelo con tus palabras", "Dile a ${Nova.name()} cómo lo quieres", "remix-pide", "remix-pide-bien", "Listo", null) { } }
        val dicho = Remix.pideTexto()
        Abre(Remix.pide.isNotBlank()) { T(if (dicho.isNotEmpty()) "Entiendo: $dicho." else "No lo entiendo del todo. Prueba con un género, «con la voz», «sin efectos» o «largo».", 14.5f * sk.tk, if (dicho.isNotEmpty()) p.accent else p.muted, Modifier.padding(start = 22.dp, end = 10.dp, top = 8.dp), weight = FontWeight.SemiBold, lh = 1.35f) }
        // lo que dura y lo que habla
        Mando(sk, "Dura", if (una) "Lo que dura la canción" else "", 258f) { Tira(Remix.DURS, Remix.dur, sk, "Cuánto dura") { Remix.pickDur(it) } }
        Mando(sk, "${Nova.name()} habla", "", 214f, "remix-habla") { Tira(Remix.HABLA, Remix.habla, sk, "Cuánto habla ${Nova.name()}") { Remix.pickHabla(it) } }
        Abre(Remix.habla != "nada") { SuVoz(sk) }
        RenglonAbre(Dib.AJUSTES, "Más opciones", "Estilo, género, su banda y las voces por separado", sk, Remix.masOpc, { Remix.masOpc = !Remix.masOpc }, Modifier.padding(top = 14.dp).spot("remix-mas")) { Demas(sk) }
    }
}

/** Un mando con su nombre a la izquierda; con la letra grande, uno encima de otro. [fijo]: si no se puede elegir, lo que hay. */
@Composable
private fun Mando(sk: Skin, nombre: String, fijo: String, ancho: Float, sitio: String = "", mando: @Composable () -> Unit) {
    val p = sk.pal; val m = Modifier.fillMaxWidth().padding(top = 12.dp).then(if (sitio.isEmpty()) Modifier else Modifier.spot(sitio))
    if (sk.tk > 1.12f && fijo.isEmpty()) Column(m) { T(nombre, 15.5f * sk.tk, p.fg, Modifier.padding(bottom = 6.dp), weight = FontWeight.Bold, lh = 1.25f); mando() }
    else Row(m.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(nombre, 15.5f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.Bold, lh = 1.25f)
        if (fijo.isEmpty()) Box(Modifier.width(ancho.dp)) { mando() } else T(fijo, 14.5f * sk.tk, p.muted, lh = 1.3f)
    }
}

/** Las portadas de las canciones, como lomos de discos: con cuáles se hace. */
@Composable
private fun Lomos(sk: Skin, ids: List<String>) {
    val p = sk.pal; val ve = ids.take(if (ids.size > 2) 1 else 2)
    Row(Modifier.spot("remix-lomos").semantics(mergeDescendants = true) { contentDescription = "Con " + ids.joinToString { Lib.byId(it)?.title ?: "" } }, horizontalArrangement = Arrangement.spacedBy((-11).dp), verticalAlignment = Alignment.CenterVertically) {
        for (id in ve) Box(Modifier.size(36.dp).background(p.panelSolid, sk.r(10f)).padding(1.5.dp)) { HCover(remember(id) { Inicio.cover(Lib.byId(id)) }, sk, Modifier.size(33.dp).clip(sk.r(8.5f)), 13f) }
        if (ids.size > ve.size) Box(Modifier.size(36.dp).background(p.panelSolid, sk.r(10f)).padding(1.5.dp).background(ink(.12f), sk.r(8.5f)), contentAlignment = Alignment.Center) { T("+${ids.size - ve.size}", 13.5f, p.fg, weight = FontWeight.Bold, lh = 1.2f, maxLines = 1) }
    }
}

/** Lo que Nova recomienda para esas canciones, en cuanto las ha escuchado. */
@Composable
private fun Recomienda(sk: Skin, n: Int) {
    val p = sk.pal; val r = Remix.recom; val queda = remember { arrayOf(r) }; if (r != null) queda[0] = r
    Abre(r != null) {
        val x = queda[0] ?: return@Abre; val ya = Remix.perso == x.perso && Remix.style == x.style && Remix.banda
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).spot("remix-recom"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Dibuja(Dib.CHISPA, 23f, p.accent)
            T((if (n > 1) "A estas les va " else "A esta le va ") + Remix.persoTitulo(x.perso) + (if (x.porque.isEmpty()) "." else ", ${x.porque}."), 14.5f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.35f)
            if (ya) Dibuja(Dib.BIEN, 22f, p.accent, Modifier.padding(end = 8.dp).asoma(), sw = 2.6f) else Box(Modifier.spot("remix-recom-usar")) { BotonAj("Usar", sk) { Remix.usaRecom() } }
        }
    }
}

/** Una tarjeta: su dibujo y su nombre. La elegida se ilumina y su dibujo toca. */
@Composable
private fun Estilo(sk: Skin, t: Remix.Tarjeta, on: Boolean, puede: Boolean, tam: Float, modifier: Modifier) {
    val p = sk.pal; val x = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(Mov.nivel(), 240), easing = CURVA), label = t.id); val s = pulso(on, 1); val hay = animateFloatAsState(if (puede) 1f else .34f, tween(200), label = "puede")
    Column(modifier.spot("remix-tarjeta-${t.id}").semantics(mergeDescendants = true) { contentDescription = "${t.nombre}. ${t.frase}"; role = Role.RadioButton; selected = on; if (!puede) disabled() }.press(.94f, puede, feel = true) { Remix.pickTarjeta(t.id) }
        .height((76f * max(1f, sk.tk * .95f)).dp).drawBehind {
            val v = x.value; val r = CornerRadius(17 * sk.round * density); drawRoundRect(ink(.055f), cornerRadius = r, alpha = hay.value)
            if (v > 0f) { val g = 2 * density; drawRoundRect(cssLinear(125f, size, 0f to p.accent.copy(alpha = .26f), 1f to p.accent2.copy(alpha = .2f)), cornerRadius = r, alpha = v); drawRoundRect(cssLinear(125f, size, 0f to p.accent, 1f to p.accent2), Offset(g / 2, g / 2), Size(size.width - g, size.height - g), CornerRadius(max(0f, r.x - g / 2)), alpha = v, style = Stroke(g)) }
        }.padding(top = 12.dp, bottom = 9.dp, start = 4.dp, end = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        Canvas(Modifier.size(58.dp, 30.dp)) { val v = hay.value * (.72f + .28f * x.value); dibujo(t.id, p.accent.copy(alpha = v), p.accent2.copy(alpha = v), s()) }
        T(t.nombre, tam, p.fg.copy(alpha = max(.5f, hay.value)), weight = FontWeight.Bold, lh = 1.2f, ls = -.01f, maxLines = 1, align = TextAlign.Center)
    }
}

/** Con qué voz habla y, si aún usa la del móvil, la suya natural (se descarga una vez). */
@Composable
private fun SuVoz(sk: Skin) = Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
    Fichas(Remix.VOCES_RX, Remix.vozRx, sk, "Con qué voz habla", Modifier.spot("remix-vozrx"), lado = true) { Remix.pickVozRx(it) }
    @Suppress("UNUSED_VARIABLE") val v = VozPropia.ver
    if (!VozPropia.tieneHd()) Box(Modifier.fillMaxWidth().padding(top = 6.dp).spot("remix-voz-hd")) {
        val dl = VozPropia.dl
        if (dl != null) Bajando("Descargando su voz natural", dl.done, dl.total, sk, Modifier.padding(top = 10.dp))
        else RenglonAj(null, "¿Suena robótica?", "Descarga su voz natural, unos ${VozPropia.mbHd()}\u00A0MB. Va sin internet.", sk, primero = true) { BotonAj("Descargar", sk) { VozPropia.instalaHd() } }
    }
}

/** «Más opciones»: el estilo, todos los géneros (y su banda), si dice los nombres y lo que separa de cada canción. */
@Composable
private fun ColumnScope.Demas(sk: Skin) = Column(Modifier.fillMaxWidth().spot("remix-opciones")) {
    Rotulo("Estilo", sk, true); Tira(Remix.STYLES, Remix.style, sk, "El estilo") { Remix.pickStyle(it); Remix.pickPerso("") }
    Rotulo("Género", sk); Fichas(Remix.PERSOS, Remix.perso, sk, "El género", Modifier.spot("remix-generos"), lado = true) { Remix.pickPerso(it) }
    Parrafo(if (Remix.perso.isNotEmpty()) Remix.persoNote() else when (Remix.style) {
        "chill" -> "Pasos largos y suaves, sin golpes ni gritos: para relajarse."
        "regueton" -> "Cortes a golpe con frenazo de disco, pasos cortos y más voz de ${Nova.djName()}."
        "electro" -> "Fundidos largos cambiando los graves y subidones antes de lo más fuerte."
        else -> "De todo un poco: fundidos, bucles que suben, filtros y algún corte. La energía sube hasta casi el final."
    }, sk, Modifier.padding(top = 10.dp))
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Remix.perso.isNotEmpty()) Tecla("Con su banda", Remix.banda, sk, Modifier.spot("remix-banda"), "Toca encima, siguiendo los acordes") { Remix.pickBanda(!Remix.banda) }
        if (Remix.habla == "mucho") Tecla("Dice cada canción", Remix.names, sk, Modifier.spot("remix-nombres"), "Su nombre, cuando entra") { Remix.pickNames(!Remix.names) }
        SeparaVoz(sk); SeparaPistas(sk)
    }
}

/** El separador de voces: si se usa o, si aún no está en el móvil, descargarlo. */
@Composable
internal fun SeparaVoz(sk: Skin, sitio: String = "remix") {
    @Suppress("UNUSED_VARIABLE") val v = Voces.ver; LaunchedEffect(Unit) { Voces.ensure() }
    Box(Modifier.fillMaxWidth().spot("$sitio-voces")) { when (Voces.state) {
        "lista" -> Tecla("Voces por separado", Voces.on, sk, Modifier.spot("$sitio-voces-onoff"), "La voz de una sobre la base de otra") { Voces.pickOn(!Voces.on) }
        "bajando", "comprobando" -> BajaSeparador(sk, if (Voces.state == "comprobando") "Comprobando que está entero" else "Descargando el separador de voces", Voces.prog) { Voces.cancel() }
        else -> RenglonAj(Dib.MIC, "Voces por separado", Voces.err.ifEmpty { "La voz de una sobre la base de otra. Se descarga una vez, ${Voces.MB}\u00A0MB." }, sk) { Box(Modifier.spot("$sitio-voces-bajar")) { BotonAj("Descargar", sk) { Voces.download() } } }
    } }
}
/** Y el de las cuatro pistas (voz, batería, bajo y lo demás), cuando ya está el de voces. */
@Composable
internal fun SeparaPistas(sk: Skin, sitio: String = "remix") {
    @Suppress("UNUSED_VARIABLE") val v = Pistas.ver; LaunchedEffect(Unit) { Pistas.ensure() }
    if (Voces.state != "lista") return
    Box(Modifier.fillMaxWidth().spot("$sitio-pistas")) { when (Pistas.state) {
        "lista" -> Tecla("Las cuatro pistas", Pistas.on && Voces.on, sk, Modifier.spot("$sitio-pistas-onoff"), "Voz, batería, bajo y lo demás. Tarda más", activo = Voces.on) { Pistas.pickOn(!Pistas.on) }
        "bajando", "comprobando" -> BajaSeparador(sk, if (Pistas.state == "comprobando") "Comprobando que están enteros" else "Descargando el separador de pistas", Pistas.prog) { Pistas.cancel() }
        else -> RenglonAj(Dib.NIVEL, "Las cuatro pistas", Pistas.err.ifEmpty { "Voz, batería, bajo y lo demás. Se descarga una vez, $PISTAS_MB." }, sk) { Box(Modifier.spot("$sitio-pistas-bajar")) { BotonAj("Descargar", sk) { Pistas.download() } } }
    } }
}
@Composable
private fun BajaSeparador(sk: Skin, dice: String, va: Float, para: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Bajando(dice, (va * 1000).toLong(), 1000L, sk, Modifier.weight(1f)); BotonAj("Parar", sk) { para() }
}

// ================================================================ los dibujos de las tarjetas
/** El dibujo de cada tarjeta, con los dos colores del tema: lo que suena, en pequeño. [t]: los segundos que lleva tocando (0, quieto). */
private fun DrawScope.dibujo(id: String, a: Color, b: Color, t: Float) {
    val w = size.width; val h = size.height; val sw = (h * .085f).coerceAtLeast(2f); val pi = PI.toFloat()
    fun suave(c: Color, k: Float) = c.copy(alpha = c.alpha * k)
    /** Lo que se aparta de su sitio algo que se mece ([v] radianes por segundo): 0 al empezar. */
    fun mece(v: Float, f: Float = 0f) = sin(t * v + f) - sin(f)
    /** Un golpe por pulso ([v] por segundo): 1 al dar y se va; quieto, 0. */
    fun golpe(v: Float, desde: Float = 0f): Float { if (t <= 0f) return 0f; val x = t * v - desde; return if (x < 0f) 0f else exp(-5f * (x - floor(x))) }
    /** Lo mismo en una rueda de [n] pasos: solo suena el paso [k]. */
    fun paso(v: Float, n: Int, k: Int): Float { if (t <= 0f) return 0f; val x = t * v; val i = floor(x).toInt(); return if (i % n == k) exp(-3.5f * (x - i)) else 0f }
    fun palo(c: Color, x0: Float, y0: Float, x1: Float, y1: Float, g: Float = sw) = drawLine(c, Offset(w * x0, h * y0), Offset(w * x1, h * y1), g, StrokeCap.Round)
    fun onda(amp: Float, ciclos: Float, fase: Float, y: Float, c: Color, grosor: Float) {
        val q = Path(); val n = 40; for (i in 0..n) { val x = w * i / n; val yy = y + amp * sin(i / n.toFloat() * ciclos * 2 * pi + fase); if (i == 0) q.moveTo(x, yy) else q.lineTo(x, yy) }
        drawPath(q, c, style = Stroke(grosor, cap = StrokeCap.Round))
    }
    when (id) {
        // barras que suben y confeti
        "fiesta" -> {
            val hs = floatArrayOf(.35f, .6f, .45f, .85f, .55f, .95f, .7f); val bw = w / 13f
            for (i in hs.indices) { val bh = h * (hs[i] + .2f * mece(5.2f + i % 3, i * 1.7f)).coerceIn(.2f, 1f); drawRoundRect(if (i % 2 == 0) a else b, Offset(bw * (.2f + i * 1.7f), h - bh), Size(bw, bh), CornerRadius(bw / 2)) }
            for (i in 0..2) drawCircle(if (i == 1) a else b, h * (.07f - .01f * i), Offset(w * (.97f - .035f * abs(i - 1)), h * (((.2f + .27f * i) + t * (.22f + .05f * i)) % 1f)))
        }
        // haces de luz y el público, que salta
        "festival" -> {
            for (i in 0..4) drawLine(suave(if (i % 2 == 0) a else b, .65f), Offset(w * .5f, h * .02f), Offset(w * (.08f + .21f * i + .07f * mece(1.7f + .3f * i, i * 1.3f)), h * .72f), sw, StrokeCap.Round)
            for (i in 0..7) drawCircle(if (i % 2 == 0) a else b, h * .085f, Offset(w * (.05f + .128f * i), h * (.9f - .1f * (if (t > 0f) abs(sin(t * 6.6f + i * .9f)) else 0f))))
        }
        // un altavoz que late
        "club" -> {
            val c = Offset(w * .5f, h * .5f); val g = golpe(2.13f)
            for (k in 3 downTo 1) drawCircle(suave(if (k % 2 == 0) b else a, .4f + .18f * (3 - k) + .2f * g), h * (.155f * k) * (1f + .06f * g), c, style = Stroke(sw)); drawCircle(a, h * (.11f + .04f * g), c)
            palo(b, .04f, .5f, .04f + .15f + .05f * g, .5f); palo(b, .96f, .5f, .96f - .15f - .05f * g, .5f)
        }
        // una onda que respira y un arpegio que sube
        "melodic" -> { onda(h * .2f, 1.5f, -t * 2.2f, h * .62f, a, sw); for (i in 0..4) drawCircle(b, h * (.075f + .05f * paso(4.1f, 5, i)), Offset(w * (.1f + .2f * i), h * (.68f - .14f * i))) }
        // el bombo a negras y, entre medias, el charles
        "house" -> for (i in 0..3) {
            val x = w * (.04f + .25f * i); val bw = w * .11f; val g = paso(4.13f, 8, i * 2); val c = paso(4.13f, 8, i * 2 + 1); val y = h * (.14f + .12f * (1 - g)); val y2 = h * (.56f - .16f * c)
            drawRoundRect(a, Offset(x, y), Size(bw, h * .96f - y), CornerRadius(bw / 2)); drawRoundRect(b, Offset(x + bw * 1.35f, y2), Size(bw * .55f, h * .96f - y2), CornerRadius(bw * .27f))
        }
        // dos ondas cálidas, sin prisa
        "deep" -> { onda(h * .17f, 1f, -t * 1.1f, h * .38f, a, sw); onda(h * .14f, 1.3f, 1.4f - t * .8f, h * .66f, b, sw) }
        // el golpe del reguetón: tres, tres y dos
        "regueton" -> for (i in 0..7) { val f = i == 0 || i == 3 || i == 6; val g = paso(6.2f, 8, i); drawCircle(if (f) a else suave(b, .65f + .35f * g), h * ((if (f) .2f else .085f) + (if (f) .07f else .03f) * g), Offset(w * (.07f + .123f * i), h * .52f)) }
        // un vinilo y su brazo
        "hiphop" -> {
            val c = Offset(w * .4f, h * .5f); val r = h * .47f; val g = t * 2.6f + .5f
            drawCircle(suave(a, .28f), r, c); drawCircle(a, r - sw * .35f, c, style = Stroke(sw * .7f)); drawCircle(suave(a, .5f), r * .64f, c, style = Stroke(sw * .5f)); drawCircle(b, r * .3f, c)
            for (k in 0..1) drawArc(a, (g * 180 / pi + 180 * k) % 360f, 34f, false, Offset(c.x - r * .82f, c.y - r * .82f), Size(r * 1.64f, r * 1.64f), style = Stroke(sw * .7f, cap = StrokeCap.Round))
            drawLine(b, Offset(w * .82f, h * .06f), Offset(w * (.6f + .012f * mece(1.4f)), h * .62f), sw, StrokeCap.Round); drawCircle(b, h * .07f, Offset(w * .82f, h * .08f))
        }
        // dos congas y la clave
        "salsa" -> {
            for (i in 0..1) { val g = paso(6.3f, 8, if (i == 0) 3 else 6); val x = w * (.04f + .27f * i); val bw = w * .2f; val y = h * (.26f + .06f * g)
                val q = Path().apply { moveTo(x, y); lineTo(x + bw, y); lineTo(x + bw * .8f, h * .97f); lineTo(x + bw * .2f, h * .97f); close() }; drawPath(q, suave(if (i == 0) a else b, .85f)); drawOval(if (i == 0) b else a, Offset(x - bw * .04f, y - h * .11f), Size(bw * 1.08f, h * .22f)) }
            val g = max(paso(6.3f, 16, 0), max(paso(6.3f, 16, 3), max(paso(6.3f, 16, 6), max(paso(6.3f, 16, 10), paso(6.3f, 16, 12))))); palo(a, .68f, .2f + .12f * g, .97f, .66f); palo(b, .95f, .16f, .7f, .8f - .1f * g)
        }
        // la tambora, tumbada, y la güira
        "merengue" -> {
            val g = golpe(4.3f); val y0 = h * .34f; val al = h * .5f; drawRoundRect(suave(a, .34f), Offset(w * .08f, y0), Size(w * .5f, al), CornerRadius(h * .06f))
            val q = Path(); for (i in 0..6) { val x = w * (.1f + .076f * i); val y = if (i % 2 == 0) y0 else y0 + al; if (i == 0) q.moveTo(x, y) else q.lineTo(x, y) }; drawPath(q, a, style = Stroke(sw * .6f, join = StrokeJoin.Round, cap = StrokeCap.Round))
            for (x in floatArrayOf(.08f, .58f)) drawLine(a, Offset(w * x, y0 - h * .05f), Offset(w * x, y0 + al + h * .05f), sw * 1.3f, StrokeCap.Round); palo(b, .3f, .02f, .55f - .02f * g, .2f + .1f * g)
            drawRoundRect(suave(b, .4f), Offset(w * .74f, h * .08f), Size(w * .15f, h * .86f), CornerRadius(w * .07f)); for (i in 0..4) palo(b, .755f, .2f + .15f * i, .875f, .2f + .15f * i, sw * .55f)
            val r = .5f + .28f * cos(t * 13f); drawLine(a, Offset(w * .97f, h * (r - .16f)), Offset(w * .91f, h * (r + .1f)), sw, StrokeCap.Round)
        }
        // el acordeón, que se abre y se cierra
        "vallenato" -> {
            val ab = .13f + .035f * mece(3.1f); val x0 = w * (.5f - ab) - w * .17f; val x1 = w * (.5f + ab); val an = w * .17f; val r = CornerRadius(h * .1f)
            drawRoundRect(a, Offset(x0, h * .1f), Size(an, h * .8f), r); drawRoundRect(a, Offset(x1, h * .1f), Size(an, h * .8f), r)
            val n = 6; val q = Path(); val z = Path(); for (i in 0..n) { val x = x0 + an + (x1 - x0 - an) * i / n; val d = if (i % 2 == 0) h * .16f else h * .04f; if (i == 0) { q.moveTo(x, d); z.moveTo(x, h - d) } else { q.lineTo(x, d); z.lineTo(x, h - d) }; drawLine(suave(b, .75f), Offset(x, d), Offset(x, h - d), sw * .6f) }
            for (o in listOf(q, z)) drawPath(o, b, style = Stroke(sw * .7f, join = StrokeJoin.Round)); val fondo = Color.Black.copy(alpha = .4f * a.alpha)
            for (i in 0..2) { drawCircle(fondo, h * .055f, Offset(x1 + an * .5f, h * (.28f + .22f * i))); drawLine(fondo, Offset(x0 + an * .3f, h * (.28f + .22f * i)), Offset(x0 + an * .7f, h * (.28f + .22f * i)), sw * .7f, StrokeCap.Round) }
        }
        // la guacharaca y su raspador
        "cumbia" -> {
            drawRoundRect(suave(a, .36f), Offset(w * .03f, h * .4f), Size(w * .74f, h * .34f), CornerRadius(h * .17f)); for (i in 0..8) palo(a, .11f + .072f * i, .42f, .11f + .072f * i, .72f, sw * .6f)
            val d = .1f * mece(6.4f); palo(b, .68f + d, .04f, .84f + d, .5f); palo(b, .84f + d, .5f, .8f + d, .92f)
        }
        // una guitarra y su cuerda, que vibra
        "bachata" -> {
            drawCircle(a, h * .3f, Offset(w * .2f, h * .62f)); drawCircle(a, h * .23f, Offset(w * .36f, h * .54f)); drawCircle(Color.Black.copy(alpha = .4f * a.alpha), h * .1f, Offset(w * .29f, h * .57f))
            palo(b, .4f, .5f, .93f, .2f, sw * 1.3f); palo(b, .9f, .08f, .96f, .32f, sw * 1.3f); val g = max(golpe(2.1f), .7f * golpe(4.2f, .5f)); val q = Path(); val n = 24
            for (i in 0..n) { val u = i / n.toFloat(); val x = w * (.16f + .74f * u); val y = h * (.66f - .45f * u) + h * .09f * g * sin(u * pi) * sin(t * 46f); if (i == 0) q.moveTo(x, y) else q.lineTo(x, y) }; drawPath(q, Color.White.copy(alpha = .85f * a.alpha), style = Stroke(sw * .4f, cap = StrokeCap.Round))
        }
        // el bombo a negras y el golpe del dembow
        "dembow" -> for (i in 0..7) { val x = w * (.07f + .123f * i); val g = paso(6.4f, 8, i)
            if (i % 4 == 0) drawRoundRect(a, Offset(x - w * .035f, h * (.28f - .12f * g)), Size(w * .07f, h * (.66f + .12f * g)), CornerRadius(w * .035f)) else drawRoundRect(suave(a, .4f), Offset(x - w * .02f, h * .62f), Size(w * .04f, h * .32f), CornerRadius(w * .02f))
            if (i == 3 || i == 6) drawCircle(b, h * (.13f + .06f * g), Offset(x, h * .34f)) }
        // el sol, que se pone en el mar
        "chill" -> {
            val y = h * (.6f + .05f * mece(.9f)); drawArc(b, 180f, 180f, true, Offset(w * .5f - h * .4f, y - h * .4f), Size(h * .8f, h * .8f)); val d = .05f * mece(1.3f)
            palo(a, .08f, .64f, .92f, .64f); palo(suave(a, .75f), .2f + d, .8f, .8f + d, .8f); palo(suave(a, .5f), .34f - d, .96f, .66f - d, .96f)
        }
        // luces que se mezclan
        else -> {
            fun luz(c: Color, k: Float, r: Float, x: Float, y: Float, f: Float) = drawCircle(suave(c, k), h * r * (1f + .16f * mece(.9f, f)), Offset(w * (x + .03f * mece(.6f, f * 2)), h * y))
            luz(a, .4f, .46f, .3f, .52f, 0f); luz(b, .4f, .4f, .54f, .46f, 2f); luz(a, .3f, .32f, .76f, .58f, 4f); luz(b, .75f, .09f, .1f, .24f, 1f); luz(a, .75f, .06f, .92f, .2f, 3f)
        }
    }
}
