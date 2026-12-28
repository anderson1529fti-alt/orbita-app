package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 9.0 beta 4 · Las dos últimas pantallas de la hoja del Remix ([RemixHoja]): mientras lo hace, las portadas dan vueltas alrededor de Nova,
 * se ve lo que entiende de cada canción y la línea del remix se va llenando (y ya se puede escuchar); y el remix terminado: su línea, cada
 * parte del color de su canción, que se toca para oírla o cambiarla, y cómo lo ha hecho. Vale también para el mashup, para una canción
 * pasada a otro género y para la mezcla de DJ («Detalles»).
 */

// ================================================================ mientras lo hace
/** Lo que se enseña: mientras se va la pantalla, lo último que había. */
private class Obra9(val ids: List<String>, val linea: String, val dice: String, val titulo: String)

@Composable
internal fun RemixHaciendo(sk: Skin, lv: Int) {
    val p = sk.pal; val queda = remember { arrayOfNulls<Obra9>(1) }
    if (Remix.busy || queda[0] == null) queda[0] = Obra9(Remix.conEstas, Remix.linea, Remix.step.substringBefore(" · ").ifEmpty { "Empezando…" }, when {
        Remix.mezcla -> "Mezclando tu sesión"; Remix.mashup -> "Haciendo tu mashup"; Remix.proyecto != null -> "Cambiando esa parte"; Remix.conv.isNotEmpty() -> "Pasándola a ${Remix.conv}"; else -> "Haciendo tu remix" })
    val o = queda[0]!!; val l = remember(o.linea) { Trozos.lee(o.linea) }; val ts = remember(o.ids) { o.ids.map { Lib.byId(it) } }; val tin = tintes(sk, ts); val va = o.ids.firstOrNull { it !in Remix.oido }
    // (por dónde va lo que ya suena)
    @Suppress("UNUSED_VARIABLE") val v = Previa.ver; val seg = remember { mutableDoubleStateOf(-1.0) }; val activa = Previa.activa()
    LaunchedEffect(activa) { if (!activa) seg.doubleValue = -1.0; while (Previa.activa()) { seg.doubleValue = Previa.segundos(); reposa(250) } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp).spot("remix-busy")) {
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { Titular(o.titulo, sk) }
        LineaViva(sk, if (activa) "Ya suena, y sigo con lo que falta." else o.dice, lv)
        Girando(sk, ts, o.ids, "remix-trabajando") { it in Remix.oido }
        for ((i, id) in o.ids.withIndex()) key(id) { Entendida(sk, lv, ts[i], tin[i], Remix.oido[id], id == va) }
        val mas = Remix.entiende.filter { !it.startsWith("«") }; Abre(mas.isNotEmpty()) { Parrafo(mas.joinToString("\n"), sk, Modifier.padding(top = 8.dp), p.fg) }
        val lin = remember { arrayOf(l) }; if (l.isNotEmpty()) lin[0] = l
        Abre(l.isNotEmpty()) {
            val q = lin[0]; val total = q.lastOrNull()?.t1 ?: 1.0; val hecho = animateFloatAsState(Remix.rprog.coerceIn(0f, 1f), tween(if (lv == 0) 0 else 700, easing = LinearEasing), label = "hecho"); val de = remember(q, o.ids) { colores(q, o.ids, ts).toIntArray() }
            Box(Modifier.padding(top = 14.dp)) { LaLinea(sk, lv, q, de, tin, null, { hecho.value }, { val s = seg.doubleValue; if (s < 0) -1f else (s / total).toFloat() }) }
        }
        T("Puedes cerrar esto y seguir con tu música: te\u00A0aviso.", 14.5f * sk.tk, p.muted, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), lh = 1.35f, align = TextAlign.Center)
    }
}

/** La parte elegida (o, si no has tocado ninguna, la que suena): qué es, cómo entra y, elegida, lo que se le puede cambiar. */
@Composable
private fun LaParte(sk: Skin, lv: Int, l: List<Trozos.Trozo>, suena: Int, cambia: Boolean) {
    val p = sk.pal; val elegida = Remix.retoque in l.indices; val k = if (elegida) Remix.retoque else suena; val t = l.getOrNull(k)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).spot("remix-retoque")) {
        Row(Modifier.fillMaxWidth().sangra(10.dp).heightIn(min = (60f * max(1f, sk.tk)).dp), verticalAlignment = Alignment.CenterVertically) {
            val antes = k > 0; val sigue = k < l.lastIndex
            Redondo(Dib.ATRAS, "La parte de antes", if (antes) p.fg else p.fg.copy(alpha = .25f), "remix-parte-antes", 20f) { if (antes) Remix.toca(k - 1) }
            AnimatedContent(k, Modifier.weight(1f), transitionSpec = {
                val d = if (targetState > initialState) 1 else -1
                if (lv == 0) EnterTransition.None togetherWith ExitTransition.None else (fadeIn(tween(220, 50)) + slideInHorizontally(tween(280, easing = CURVA)) { it / 8 * d } togetherWith fadeOut(tween(110)) + slideOutHorizontally(tween(200)) { -it / 10 * d }) using null
            }, contentAlignment = Alignment.Center, label = "parte") { j ->
                val x = l.getOrNull(j)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (x == null) T(if (cambia) "Toca una parte para oírla o cambiarla" else "Toca una parte para oírla", 15f * sk.tk, p.muted, lh = 1.35f, align = TextAlign.Center)
                    else {
                        T(Trozos.que(l, j), 16.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1, align = TextAlign.Center)
                        T("De ${reloj(x.t0)} a ${reloj(x.t1)}" + Trozos.como(l, j).let { if (it.isEmpty()) "" else ". $it" }, 14f * sk.tk, p.muted, lh = 1.3f, maxLines = 2, align = TextAlign.Center)
                    }
                }
            }
            Redondo(Dib.SIGUE, "La parte siguiente", if (sigue) p.fg else p.fg.copy(alpha = .25f), "remix-parte-sigue", 20f) { if (sigue) Remix.toca(k + 1) }
        }
        val ops = remember(t?.k) { if (t == null) emptyList() else Remix.opcionesDe(t.k) }; val ult = remember { arrayOf(ops) }; if (ops.isNotEmpty()) ult[0] = ops
        if (cambia) Abre(elegida && t != null) { HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 8.dp)) { for ((que, dice) in ult[0]) BotonAj(dice, sk, Modifier.spot("remix-retoca-$que")) { Remix.retoca(Remix.retoque, que) } } }
    }
}

// ================================================================ el remix terminado
private class Hecho9(val id: String, val linea: String, val ids: List<String>, val mash: NovaMashup.Plan?, val mez: NovaRemix.Plan?, val conv: String, val nuevo: Boolean, val proy: Remix.Proyecto?, val retocado: String)

@Composable
internal fun RemixHecho(sk: Skin, lv: Int) {
    val p = sk.pal; val queda = remember { arrayOfNulls<Hecho9>(1) }; val r = Remix.result
    // (mientras se va la pantalla, sigue lo que había; [nuevo]: es la primera vez que se ve)
    if (r.isNotEmpty() && (queda[0].let { it == null || it.id != r || it.linea != Remix.linea || it.proy !== Remix.proyecto || it.retocado != Remix.retocado }))
        queda[0] = Hecho9(r, Remix.linea, Remix.conEstas, Remix.lastMash, Remix.lastPlan?.takeIf { it.mezcla }, Remix.conv, Remix.sinVer == r || queda[0]?.let { it.id == r && it.nuevo } == true, Remix.proyecto, Remix.retocado)
    val h = queda[0] ?: return; LaunchedEffect(h.id) { if (Remix.sinVer == h.id) Remix.sinVer = "" }
    @Suppress("UNUSED_VARIABLE") val vb = Ver.mira(); val t = Lib.byId(h.id)
    if (t == null) { Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) { Titular("Ya no está en tu música", sk); Parrafo("Lo has borrado. Puedes hacer otro cuando quieras.", sk, Modifier.padding(top = 6.dp)); BotonAj("Hacer otro", sk, Modifier.padding(top = 14.dp)) { Remix.again() } }; return }
    val l = remember(h.linea) { Trozos.lee(h.linea) }; val ids = remember(h) { h.ids.filter { Lib.byId(it) != null } }; val ts = remember(ids) { ids.map { Lib.byId(it) } }; val cols = tintes(sk, ts); val de = remember(l, ids) { colores(l, ids, ts).toIntArray() }
    // (lo último que has cambiado: si salió, «¡Retocado!»; si no, por qué)
    val ok = h.proy != null && h.retocado.isNotEmpty() && h.proy.retoques.lastOrNull()?.dicho == h.retocado; val suya = Bar.track?.id == h.id
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp).spot("remix-listo")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TitularCabe(if (h.mash != null) "¡Mashup listo!" else if (h.mez != null) "Tu mezcla de DJ" else if (ok) "¡Retocado!" else if (h.conv.isNotEmpty()) "¡Convertida!" else "¡Remix listo!", sk, Modifier.weight(1f))
            Box(Modifier.spot("remix-otro")) { BotonAj(if (h.mez != null) "Hacer otra" else "Hacer otro", sk, dib = Dib.SUMA) { Remix.again() } }
        }
        LineaViva(sk, if (ok) "${h.retocado}. Lo demás, igual que estaba." else (if (h.conv.isNotEmpty() && h.proy != null) "Ya suena a ${h.conv}. " else "") + "Dura ${reloj(t.duration)} y ya está en tu música.", lv)
        if (h.retocado.isNotEmpty() && !ok) T("${h.retocado.trimEnd('.')}.", 14.5f * sk.tk, p.bad, Modifier.padding(top = 6.dp).brota(), weight = FontWeight.SemiBold, lh = 1.35f)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            key(h.id) { Estrena(sk, lv, t, cols, h.nuevo) }
            T(t.title, 17f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.Bold, lh = 1.3f, maxLines = 4)
        }
        // su línea: cada parte se toca
        if (l.isNotEmpty()) {
            val total = max(.1, l.last().t1); val va by remember(l, suya) { derivedStateOf { if (suya && Bar.pos > 0) Trozos.en(l, Bar.pos) else -1 } }
            Box(Modifier.padding(top = 16.dp)) { key(h.id) { LaLinea(sk, lv, l, de, cols, Marcado.trozo(l, Remix.retoque, de, cols, p.fg), { 1f }, { if (suya && Bar.pos > 0) (Bar.pos / total).toFloat().coerceIn(0f, 1f) else -1f }) { Remix.toca(it) } } }
            // (por el orden en que salen)
            val orden = remember(l, ids) { de.filter { it >= 0 }.distinct() }; if (orden.size > 1) Leyenda(sk, orden.map { ts[it] }, orden.map { cols[it] })
            LaParte(sk, lv, l, va, h.proy != null)
        }
        // el mashup: lo que ha hecho con la voz y si encajan
        if (h.mash != null) Column(Modifier.fillMaxWidth().padding(top = 12.dp).spot("mashup-texto")) {
            T(h.mash.texto(), 15f * sk.tk, p.fg, lh = 1.4f)
            T((when (h.mash.nivel) { 2 -> "Encajan muy bien"; 1 -> "Encajan"; else -> "Es una pareja difícil" }) + (if (h.mash.porque.isNotEmpty()) ": ${h.mash.porque}." else "."), 14.5f * sk.tk, p.muted, Modifier.padding(top = 4.dp), lh = 1.4f)
        }
        // la mezcla de DJ: cómo pasa de una a otra
        val mez = h.mez; if (mez != null) Column(Modifier.fillMaxWidth().padding(top = 12.dp).spot("mezcla-pasos")) {
            for (i in 0 until mez.order.size - 1) key(i) {
                val a = Lib.byId(mez.order[i].id); val b = Lib.byId(mez.order[i + 1].id)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(56.dp, 38.dp)) { HCover(remember(a?.id) { Inicio.cover(a) }, sk, Modifier.size(38.dp).clip(sk.r(10f)), 14f); HCover(remember(b?.id) { Inicio.cover(b) }, sk, Modifier.offset(x = 18.dp).size(38.dp).clip(sk.r(10f)), 14f) }
                    Column(Modifier.weight(1f)) { T("Entra «${mez.order[i + 1].title.trim()}»", 15.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f, maxLines = 1); T(Remix.trucoMez(mez, i).replaceFirstChar { it.uppercase() }, 14f * sk.tk, p.muted, lh = 1.3f, maxLines = 2) }
                }
            }
        }
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp)) {
            // (el Estudio es para lo de varias canciones)
            if (h.mez == null && h.mash == null && Remix.lastPlan != null && ids.size >= Cabina.MIN) BotonAj("Retocar en el Estudio", sk, Modifier.spot("remix-retocar"), dib = Dib.ESTUDIO) { Remix.lastPlan?.let { Cabina.fromPlan(it) } }
            BotonAj("Compartir", sk, Modifier.spot("remix-compartir"), dib = Dib.MANDA) { MenuCancion.share(t) }
            if (Remix.antesId.isNotEmpty() && Lib.byId(Remix.antesId) != null) BotonAj("Quitar el de antes", sk, Modifier.spot("remix-quitar-antes"), dib = Dib.QUITA) { Remix.quitaAntes() }
        }
        ComoLoHe(sk); if (Remix.puedeExportar()) SinPerdida(sk)
    }
}

/** La portada del remix: la primera vez que se ve cae en su sitio y salpica puntos de los colores de sus canciones. */
@Composable
private fun Estrena(sk: Skin, lv: Int, t: Track, cols: List<Color>, nuevo: Boolean) {
    val cae = remember { Animatable(if (nuevo && lv > 0) 0f else 1f) }; val salta = remember { Animatable(if (nuevo && lv > 1) 0f else 1f) }
    LaunchedEffect(Unit) { if (cae.value < 1f) { if (lv < 2) cae.animateTo(1f, tween(220)) else { delay(140); coroutineScope { launch { cae.animateTo(1f, spring(.52f, 260f)) }; launch { delay(150); Nativo.haptic(longArrayOf(0, 14)); salta.animateTo(1f, tween(900, easing = CURVA)) } } } } }
    Box(Modifier.size(100.dp).drawBehind {
        val x = salta.value; if (x <= 0f || x >= 1f || cols.isEmpty()) return@drawBehind
        for (i in 0 until 24) { val a = i * 2.399f; val lejos = (46f + (34f + 42f * ((i * 37 % 11) / 10f)) * x) * density; drawCircle(cols[i % cols.size], (3f + (i % 3) * 1.5f) * density * (1f - .6f * x), Offset(center.x + cos(a) * lejos * 1.12f, center.y + sin(a) * lejos + 22 * density * x * x), alpha = ((1f - x) * 2.2f).coerceAtMost(1f)) }
    }.graphicsLayer { val x = cae.value; alpha = (x * 2.4f).coerceIn(0f, 1f); val e = .55f + .45f * x; scaleX = e; scaleY = e; rotationZ = -10f * (1f - x); translationY = -26f * (1f - x) * density }.clip(sk.r(20f))) { HCover(remember(t.id, Ver.n) { Inicio.cover(t) }, sk, Modifier.size(100.dp), 34f, 300) }
}

/** «Cómo lo he hecho»: su género y su orden, con qué empieza, por qué esta versión, lo que ha corregido sola y lo que ha medido. */
@Composable
private fun ComoLoHe(sk: Skin) {
    val f = Remix.fichaUi(); val qcr = Remix.qcCreaText(); val qt = Remix.qcText(); val rv = Remix.revText(); val av = Remix.warn; if (f == null && qcr.isEmpty() && qt.isEmpty() && rv.isEmpty() && av.isEmpty()) return
    val p = sk.pal; var abierto by remember { mutableStateOf(false) }
    RenglonAbre(Dib.CHISPA, "Cómo lo he hecho", listOf(f?.genero ?: "", if (f != null && f.puntos >= 0) "le doy ${f.puntos} de 100" else "").filter { it.isNotEmpty() }.joinToString(", "), sk, abierto, { abierto = !abierto }, Modifier.spot("remix-detalle")) {
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (f != null) Column(Modifier.fillMaxWidth().spot("remix-ficha"), verticalArrangement = Arrangement.spacedBy(4.dp)) { Parrafo(f.forma.replace(" → ", ", ") + ".", sk, color = p.fg); if (f.entrada.isNotEmpty()) Parrafo("Empieza ${f.entrada}.", sk); Parrafo(f.por, sk) }
            for (x in av) Parrafo("$x".trimEnd('.') + ".", sk, color = p.fg)
            if (qcr.isNotEmpty()) Parrafo(qcr, sk, Modifier.spot("remix-qc-crea")); if (qt.isNotEmpty()) Parrafo(qt, sk, Modifier.spot("remix-qc")); if (rv.isNotEmpty()) Parrafo(rv, sk, Modifier.spot("remix-revision"))
        }
    }
}

/** Guardarlo en WAV o FLAC, sin pérdida, en Descargas › Orbita. */
@Composable
private fun SinPerdida(sk: Skin) {
    var abierto by remember { mutableStateOf(false) }; val e = Remix.expState; val ve = abierto || e == "haciendo"
    RenglonAbre(Dib.BAJAR, "Guardarlo sin pérdida", if (e == "listo") "Guardado en ${Remix.expDonde}" else "En WAV o FLAC, para llevártelo a otro sitio", sk, ve, { abierto = !abierto }, Modifier.spot("remix-exportar")) {
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (e == "haciendo") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Bajando("Guardándolo en ${Remix.expFmt.uppercase()}", (Remix.expProg * 1000).toLong(), 1000L, sk, Modifier.weight(1f).padding(top = 8.dp)); BotonAj("Parar", sk, Modifier.spot("remix-exp-parar")) { Remix.onUi("remixExportStop", org.json.JSONObject()) } }
            else {
                Parrafo(if (e == "error") "No he podido guardarlo. Mira si te queda sitio en el móvil y prueba otra vez." else "El de tu música ocupa poco, como tus canciones. Aquí lo guardas entero en Descargas › Orbita: WAV es el de siempre; FLAC suena igual y ocupa la mitad.", sk, color = if (e == "error") sk.pal.bad else sk.pal.muted)
                HFlow(8.dp, 8.dp, Modifier.fillMaxWidth()) {
                    BotonAj("Guardar en WAV", sk, Modifier.spot("remix-wav")) { abierto = true; Remix.exporta("wav") }; BotonAj("Guardar en FLAC", sk, Modifier.spot("remix-flac")) { abierto = true; Remix.exporta("flac") }
                    if (e == "listo") BotonAj("Compartir el ${Remix.expFmt.uppercase()}", sk, Modifier.spot("remix-exp-compartir"), dib = Dib.MANDA) { Remix.compartirExport() }
                }
            }
        }
    }
}
