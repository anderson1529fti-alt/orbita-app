package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 9.0 beta 4 · El Estudio, segunda parte: los efectos (de un trozo o de todo el remix) y lo que es de todo el remix: su estilo, las voces, los sonidos de
 * Nova, el volumen final y la órbita de los tonos. Todo plegado: en su renglón se lee cómo está, y se abre lo que se quiera cambiar.
 */

private fun abierto(que: String): Boolean = Cabina.abierto[que] == true
private fun abre(que: String) { Cabina.abierto[que] = !abierto(que) }

// ================================================================ los efectos
/** Los efectos de [donde] («s:<pieza>» o «total»): los que pone Nova ([nova]), los tuyos, con sus mandos, y añadir otro. */
@Composable
internal fun Efectos(sk: Skin, lv: Int, donde: String, nova: List<NovaFx.Spec>) = Column(Modifier.fillMaxWidth().spot("cab-fx")) {
    val mios = Cabina.fxOf(donde); val total = donde == "total"; val quien = Nova.name()
    val suyos = nova.mapNotNull { NovaFx.tipo(it.t)?.nombre?.lowercase() }.distinct()
    if (suyos.isNotEmpty()) Parrafo("$quien pone " + Recordar.junta(suyos) + if (!total) ". Los tuyos van detrás." else if (suyos.size == 1) ". Si añades otro, este pasa a ser tuyo y lo puedes cambiar." else ". Si añades otro, estos pasan a ser tuyos y los puedes cambiar.", sk, Modifier.padding(bottom = 6.dp))
    else if (mios.isEmpty() && !total) Parrafo("Suena tal cual. Ponle uno suelto, o una combinación ya montada.", sk, Modifier.padding(bottom = 6.dp))
    for ((k, s) in mios.withIndex()) key("$donde/$k/${s.t}") { Efecto(sk, lv, donde, k, s, mios.size) }
    val on = Cabina.fxAdd == donde
    Abre(on) { PonEfecto(sk, lv, donde) }
    HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 10.dp)) {
        BotonAj(if (on) "Cerrar la lista" else "Añadir un efecto", sk, Modifier.spot("cab-fx-anadir"), principal = !on, dib = if (on) null else Dib.SUMA) { Cabina.fxAdd = if (on) "" else donde }
        if (total && Cabina.fxTotal != null) BotonAj("Los de $quien", sk, Modifier.spot("cab-fx-nova")) { Cabina.fxTotalNova() }
    }
}

/** Un efecto tuyo: encendido o apagado y, al abrirlo, sus mandos. */
@Composable
private fun Efecto(sk: Skin, lv: Int, donde: String, k: Int, s: NovaFx.Spec, n: Int) {
    val t = NovaFx.tipo(s.t) ?: return; val id = "fx|$donde|$k"; val ab = Cabina.abierto[id] ?: (n == 1); val voz = donde != "total" && Voces.canUi()
    // (si un mando va con una curva, manda la curva; con un vaivén, se mueve alrededor de donde lo pongas)
    fun como(par: String, txt: String) = if (s.c.containsKey(par)) "con curva" else if (s.v.containsKey(par)) "$txt ±" else txt
    RenglonAbre(null, t.nombre, (if (voz && s.en == "voz") "Solo en su voz. " else if (voz && s.en == "base") "Solo en su música. " else "") + t.ayuda, sk, ab, { Cabina.abierto[id] = !ab }, Modifier.spot("cab-fx-$k"), primero = k == 0,
        derecha = { Palanca(s.on, sk, t.nombre, Modifier.spot("cab-fx-on-$k")) { Cabina.fxOn(donde, k, !s.on) } }) {
        if (s.on) {
            Barra("Cuánto", como("m", NovaFx.fmt("%.0f %%", s.m * 100.0)), s.m, 0f, 1f, .01f, sk, suelta = { Cabina.fxSet(donde, k, "m", it) }) { Cabina.fxSet(donde, k, "m", it, done = false) }
            for (par in t.p) if (!par.oculto) { val v = s.p[par.id] ?: par.def; Barra(par.nombre, como(par.id, par.texto(v)), par.pos(v), 0f, 1f, .01f, sk, suelta = { Cabina.fxSet(donde, k, par.id, par.valor(it)) }) { Cabina.fxSet(donde, k, par.id, par.valor(it), done = false) } }
            if (voz) { Rotulo("Dónde suena", sk); Tira(listOf("" to "En todo", "voz" to "En su voz", "base" to "En su música"), s.en, sk, "Dónde suena", Modifier.spot("cab-fx-en-$k")) { Cabina.fxEn(donde, k, it) } }
            else if (donde != "total" && s.en.isNotEmpty()) Parrafo("Suena en toda la canción. Para ponerlo solo en su " + (if (s.en == "voz") "voz" else "música") + ", hacen falta las voces por separado.", sk, Modifier.padding(top = 10.dp))
            if (NovaFx.unaVez(t.id)) Parrafo(if (donde == "total") "Suena al final del remix." else "Suena al final de su trozo.", sk, Modifier.padding(top = 10.dp))
            Moverlo(sk, lv, donde, k, s, t)
        }
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 14.dp)) {
            if (k > 0) BotonAj("Antes", sk, dib = Dib.SUBE) { Cabina.fxMove(donde, k, -1) }
            if (k < n - 1) BotonAj("Después", sk, dib = Dib.BAJAR) { Cabina.fxMove(donde, k, 1) }
            BotonAj("Quitar", sk, Modifier.spot("cab-fx-quitar-$k"), dib = Dib.QUITA) { for (q in Cabina.abierto.keys.filter { it.startsWith("fx|$donde|") }) Cabina.abierto.remove(q); Cabina.fxDel(donde, k) }
        }
    }
}

/** Mover un mando con el tiempo: cuál y cómo (quieto, con una curva que dibujas o con un vaivén a su ritmo). */
@Composable
private fun Moverlo(sk: Skin, lv: Int, donde: String, k: Int, s: NovaFx.Spec, t: NovaFx.Tipo) = Column(Modifier.fillMaxWidth().spot("cab-fxa-$k")) {
    val pares = listOf("m" to "Cuánto") + t.p.filter { !it.oculto }.map { it.id to it.nombre }; val pre = "$donde|$k|"; val cual = Cabina.fxAuto.takeIf { it.startsWith(pre) }?.removePrefix(pre)?.takeIf { x -> pares.any { it.first == x } } ?: ""
    Rotulo("Que se mueva solo", sk)
    Fichas(pares.map { (id, nm) -> id to nm + if (s.c.containsKey(id)) ", curva" else if (s.v.containsKey(id)) ", vaivén" else "" }, cual, sk, "Qué mando se mueve solo", lado = true) { Cabina.fxAuto = if (it == cual) "" else pre + it }
    // (al cerrarse, se va con lo que tenía)
    val queda = remember { arrayOf("") }; if (cual.isNotEmpty()) queda[0] = cual
    Abre(cual.isNotEmpty()) { if (queda[0].isNotEmpty()) ComoSeMueve(sk, lv, donde, k, s, t, queda[0]) }
}
@Composable
private fun ComoSeMueve(sk: Skin, lv: Int, donde: String, k: Int, s: NovaFx.Spec, t: NovaFx.Tipo, par: String) = Column(Modifier.fillMaxWidth().padding(top = 12.dp).spot("cab-fxa-panel")) {
    val pp = t.idx(par).let { if (it >= 0) t.p[it] else null }; val modo = Cabina.fxModeOf(donde, k, par); val largo = Cabina.fxRange(donde); fun dice(u: Float) = if (pp != null) pp.texto(pp.valor(u)) else "${(u * 100).roundToInt()} %"
    Tira(listOf("fijo" to "Quieto", "curva" to "Curva", "vaiven" to "Vaivén"), modo, sk, "Cómo se mueve", Modifier.spot("cab-fxa-modo")) { Cabina.fxMode(donde, k, par, it) }
    when (modo) {
        "curva" -> {
            DibujaCurva(sk, donde, k, par, largo)
            Parrafo("Dibújala con el dedo. De izquierda a derecha, " + (if (donde == "total") "todo el remix" else "su trozo") + ", ${Cabina.bars(-1, largo.roundToInt())}. Arriba, ${dice(1f)}; abajo, ${dice(0f)}.", sk, Modifier.padding(top = 10.dp))
            HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 10.dp).spot("cab-fxa-rampas")) { for ((id, nm) in listOf("sube" to "Sube", "baja" to "Baja", "subebaja" to "Sube y baja", "final" to "Sube al final")) BotonAj(nm, sk) { Cabina.fxRamp(donde, k, par, id) } }
        }
        "vaiven" -> {
            val w = s.v[par] ?: floatArrayOf(0f, 4f, .5f, 0f); val forma = w[0].roundToInt().coerceIn(0, NovaFx.FORMAS.size - 1); val ci = NovaFx.CADA.indices.minByOrNull { abs(NovaFx.CADA[it] - w[1]) } ?: 4; fun cada(x: Float) = NovaFx.CADA[x.roundToInt().coerceIn(0, NovaFx.CADA.size - 1)]
            Vaiven9(sk, lv, forma, w[1], w[2])
            Fichas(NovaFx.FORMAS.mapIndexed { i, nm -> "$i" to nm }, "$forma", sk, "Qué forma tiene", Modifier.padding(top = 12.dp).spot("cab-fxa-formas"), lado = true) { Cabina.fxVaiven(donde, k, par, it.toInt(), w[1], w[2]) }
            Barra("Cada", NovaFx.CADA_NOMBRE[ci], ci.toFloat(), 0f, (NovaFx.CADA.size - 1).toFloat(), 1f, sk, suelta = { Cabina.fxVaiven(donde, k, par, forma, cada(it), w[2]) }) { Cabina.fxVaiven(donde, k, par, forma, cada(it), w[2], done = false) }
            Barra("Cuánto se mueve", "${(w[2] * 100).roundToInt()} %", w[2], 0f, 1f, .01f, sk, suelta = { Cabina.fxVaiven(donde, k, par, forma, w[1], it) }) { Cabina.fxVaiven(donde, k, par, forma, w[1], it, done = false) }
            Parrafo("Sube y baja a su ritmo, alrededor de donde lo has puesto.", sk, Modifier.padding(top = 8.dp))
        }
        else -> Parrafo("Se queda donde lo has puesto. Con una curva o un vaivén, se mueve mientras suena.", sk, Modifier.padding(top = 10.dp))
    }
}

/** Una curva que se dibuja con el dedo, con sus compases detrás. */
@Composable
private fun DibujaCurva(sk: Skin, donde: String, k: Int, par: String, largo: Float) {
    @Suppress("UNUSED_VARIABLE") val v = Cabina.ver
    val p = sk.pal; val n = Cabina.NPTS; var viva by remember(donde, k, par) { mutableStateOf<FloatArray?>(null) }
    fun esta() = viva ?: Cabina.fxCurvePts(donde, k, par) ?: FloatArray(n) { .5f }
    val pts = esta()
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(124.dp).spot("cab-fxa-lienzo").semantics { contentDescription = "La curva: empieza en ${(pts[0] * 100).roundToInt()} % y acaba en ${(pts[n - 1] * 100).roundToInt()} %" }.pointerInput(donde, k, par) {
        val m = 12.dp.toPx(); var ult = -1
        fun pinta(o: Offset) {
            val b = esta().copyOf(); val j = ((o.x - m) / max(1f, size.width - 2 * m) * (n - 1)).roundToInt().coerceIn(0, n - 1); val a = (1f - (o.y - m) / max(1f, size.height - 2 * m)).coerceIn(0f, 1f)
            // (el dedo va a saltos: lo de en medio, en línea recta)
            if (ult < 0 || ult == j) b[j] = a else { val de = b[ult]; val paso = if (j > ult) 1 else -1; var q = ult; while (q != j) { q += paso; b[q] = de + (a - de) * (q - ult) / (j - ult).toFloat() } }
            ult = j; viva = b; Cabina.fxCurve(donde, k, par, b, done = false)
        }
        fun suelta() { val b = viva; ult = -1; if (b != null) Cabina.fxCurve(donde, k, par, b); viva = null }
        detectDragGestures(onDragStart = { ult = -1; pinta(it) }, onDragEnd = { suelta() }, onDragCancel = { suelta() }) { c, _ -> c.consume(); pinta(c.position) }
    }) {
        val d = density; val m = 12 * d; val w = size.width - 2 * m; val h = size.height - 2 * m; drawRoundRect(p.bg.copy(alpha = .5f), cornerRadius = CornerRadius(15 * sk.round * d))
        val cada = if (largo > 48) 16 else if (largo > 12) 4 else 1; var b = 0; while (b <= largo + .01f) { val x = m + w * b / largo; drawLine(ink(.1f), Offset(x, m * .6f), Offset(x, size.height - m * .6f), d); b += cada }
        val q = Path(); for (j in 0 until n) { val x = m + w * j / (n - 1); val y = m + h * (1f - pts[j]); if (j == 0) q.moveTo(x, y) else q.lineTo(x, y) }
        val bajo = Path().apply { addPath(q); lineTo(m + w, m + h); lineTo(m, m + h); close() }; drawPath(bajo, Brush.verticalGradient(listOf(p.accent.copy(alpha = .3f), p.accent.copy(alpha = 0f)))); drawPath(q, p.accent, style = Stroke(3 * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Cómo sube y baja un vaivén (dos compases), con una luz que lo recorre. */
@Composable
private fun Vaiven9(sk: Skin, lv: Int, forma: Int, cada: Float, cuanto: Float) {
    val p = sk.pal; val s = pulso(lv > 0, 1); val on = remember(forma, cada, cuanto) { val v = NovaFx.Vaiven(floatArrayOf(forma.toFloat(), cada, cuanto, 0f)); FloatArray(161) { (.5 + .5 * cuanto * v.onda(8.0 * it / 160)).toFloat() } }
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(64.dp).spot("cab-fxa-ola")) {
        val d = density; val m = 12 * d; val w = size.width - 2 * m; val h = size.height - 2 * m; drawRoundRect(p.bg.copy(alpha = .5f), cornerRadius = CornerRadius(15 * sk.round * d))
        for (g in 0..8) { val x = m + w * g / 8f; drawLine(ink(if (g % 4 == 0) .16f else .07f), Offset(x, m * .6f), Offset(x, size.height - m * .6f), d) }
        fun y(j: Int) = m + h * (1f - on[j])
        val q = Path(); for (j in on.indices) { val x = m + w * j / 160; if (j == 0) q.moveTo(x, y(j)) else q.lineTo(x, y(j)) }
        drawPath(q, p.accent, style = Stroke(2.6f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)); if (lv > 0) { val u = (s() / 4f) % 1f; val j = (u * 160).toInt().coerceIn(0, 160); drawCircle(p.accent, 8 * d, Offset(m + w * u, y(j)), alpha = .35f); drawCircle(p.fg, 4 * d, Offset(m + w * u, y(j))) }
    }
}

/** La lista para añadir: lo primero, las combinaciones ya montadas; después, los efectos por familias. */
@Composable
private fun PonEfecto(sk: Skin, lv: Int, donde: String) = Column(Modifier.fillMaxWidth().padding(top = 8.dp).spot("cab-fx-lista")) {
    val p = sk.pal
    Fichas(listOf("montadas" to "Ya montadas") + NovaFx.FAMILIAS.indices.map { NovaFx.FAMILIAS[it] to NovaFx.FAMILIA_NOMBRE[it] }, Cabina.fxFam, sk, "Qué tipo de efecto", Modifier.spot("cab-fx-fams"), lado = true) { Cabina.fxFam = it }
    @Composable fun fila(nombre: String, ayuda: String, lleva: String, sitio: String, primera: Boolean, toca: () -> Unit) = Row(Modifier.fillMaxWidth().spot(sitio).semantics(mergeDescendants = true) { role = Role.Button }.drawBehind { if (!primera) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }
        .press(.98f, feel = true, onClick = toca).heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(nombre, 15.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f); T(ayuda, 14f * sk.tk, p.muted, lh = 1.3f)
            if (lleva.isNotEmpty()) T(lleva, 13.5f * sk.tk, p.accent, weight = FontWeight.Medium, lh = 1.3f)
        }
        Dibuja(Dib.SUMA, 22f, p.fg)
    }
    AnimatedContent(Cabina.fxFam, Modifier.fillMaxWidth().padding(top = 6.dp), transitionSpec = { (fadeIn(tween(Mov.ms(lv, 220), 60)) togetherWith fadeOut(tween(Mov.ms(lv, 110)))) using SizeTransform(false) { _, _ -> tween(Mov.ms(lv, 280), easing = CURVA) } }, label = "familia") { fam ->
        Column(Modifier.fillMaxWidth()) {
            // (en el total no hay una voz aparte: las que van en ella no salen)
            if (fam == "montadas") { val ya = remember(donde) { NovaFx.COMBOS.map { it to it.monta() }.filter { (_, l) -> donde != "total" || l.none { it.en == "voz" } } }; ya.forEachIndexed { j, (c, l) -> fila(c.nombre, c.desc, l.mapNotNull { NovaFx.tipo(it.t)?.nombre }.joinToString(", "), "cab-fx-combo-${c.id}", j == 0) { Cabina.fxComboTo(donde, c.id) } } }
            else NovaFx.TIPOS.filter { it.familia == fam }.forEachIndexed { j, t -> fila(t.nombre, t.ayuda, "", "cab-fx-tipo-${t.id}", j == 0) { val n = Cabina.fxOf(donde).size; Cabina.fxAddTo(donde, t.id); Cabina.abierto["fx|$donde|$n"] = true } }
        }
    }
}

// ================================================================ lo que es de todo el remix
@Composable
internal fun DelRemix(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, color: (String) -> Color) = Column(Modifier.fillMaxWidth()) {
    val p = sk.pal; val nova = Nova.name()
    @Composable fun parte(id: String, dib: Dibujo, n: String, nota: String, primera: Boolean = false, derecha: @Composable () -> Unit = {}, dentro: @Composable ColumnScope.() -> Unit) = RenglonAbre(dib, n, nota, sk, abierto(id), { abre(id) }, Modifier.spot("cab-s-$id"), primero = primera, derecha = derecha, dentro = dentro)
    T("Todo el remix", 19f * sk.tk, p.fg, Modifier.padding(bottom = 4.dp).semantics { heading() }, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.035f)

    val estilo = Remix.STYLES.firstOrNull { it.first == Remix.style }?.second ?: ""; val genero = Remix.persoTitulo()
    parte("estilo", Dib.CASCOS, "Estilo y género", if (genero.isEmpty()) estilo else genero + if (Remix.banda) ", con su banda" else "", true) {
        Fichas(Remix.STYLES, if (genero.isEmpty()) Remix.style else "", sk, "Estilo", Modifier.spot("cab-estilos"), lado = true) { Cabina.ponEstilo(it) }
        Rotulo("O llévalo a un género", sk); Fichas(Remix.PERSOS.filter { it.first.isNotEmpty() }, Remix.perso, sk, "Género", Modifier.spot("cab-generos"), lado = true) { Cabina.ponPerso(if (it == Remix.perso) "" else it) }
        val nota = (if (genero.isNotEmpty()) Remix.persoNote() + " " else "") + if (pl.arreglos.isNotEmpty()) "En este remix lleva ${Cabina.arreglosText(pl)}." else ""
        if (nota.isNotBlank()) Parrafo(nota.trim(), sk, Modifier.padding(top = 12.dp))
        if (genero.isNotEmpty()) Tecla("Con su banda", Remix.banda, sk, Modifier.padding(top = 12.dp).spot("cab-banda"), "$nova toca encima batería, bajo y acordes") { Cabina.ponBanda(!Remix.banda) }
        Rotulo("Cuánto suena cada canción, si no lo eliges tú", sk); Tira(Remix.DURS_CAB, Remix.durCab, sk, "Cuánto suena cada canción", Modifier.spot("cab-largo")) { Cabina.ponDur(it) }
    }

    parte("voces", Dib.MIC, "Voces y pistas", if (Pistas.canUi()) "Las cuatro, por separado" else if (Voces.canUi()) "La voz, por separado" else "Juntas, como en la canción") {
        SeparaVoz(sk, "cab"); if (Voces.state == "lista" && Pistas.state != "") { Spacer(Modifier.height(8.dp)); SeparaPistas(sk, "cab") }
        val seg = Cabina.sepSecs; if (seg > .5 && Voces.canUi()) Parrafo("En este remix hay que separar ${reloj(seg)}: tardará unos ${Cabina.sepEst} s más en hacerse.", sk, Modifier.padding(top = 12.dp))
    }

    val tot = Cabina.fxTotal; val hay = (tot ?: pl.fxTotal).filter { it.on }.mapNotNull { NovaFx.tipo(it.t)?.nombre }
    parte("efectos", Dib.CHISPA, "Efectos", if (tot != null) "En todo el remix: " + hay.joinToString(", ").ifEmpty { "ninguno" } else if (Cabina.novaFx) "Los que pone $nova" else "Solo los que pongas tú", derecha = { Palanca(Cabina.novaFx, sk, "Efectos de $nova", Modifier.spot("cab-novafx")) { Cabina.ponNovaFx(!Cabina.novaFx) } }) {
        Parrafo(if (Cabina.novaFx) "$nova pone los suyos en cada paso y los mueve: filtros que se abren, ecos que se van, subidas antes de un corte, bombeo con el bombo." else "Con el interruptor, $nova pone los suyos en cada paso.", sk)
        Rotulo("En todo el remix a la vez", sk); Box(Modifier.fillMaxWidth().spot("cab-total")) { Efectos(sk, lv, "total", if (tot == null) pl.fxTotal.filter { it.quien == "nova" } else emptyList()) }
    }

    val suenan = Cabina.sonidosText(pl); val toca = Cabina.bandaText(pl)
    parte("sonidos", Dib.MUSICA, "Sonidos de $nova", if (!Cabina.novaSynth) "Ninguno, solo tus canciones" else suenan.replaceFirstChar { it.uppercaseChar() }.ifEmpty { "Ninguno en este remix" }, derecha = { Palanca(Cabina.novaSynth, sk, "Sonidos de $nova", Modifier.spot("cab-synth")) { Cabina.ponNovaSynth(!Cabina.novaSynth) } }) {
        Parrafo("Los toca $nova en los momentos fuertes, en el tono de cada canción. Tócalos para oírlos.", sk)
        if (toca.isNotEmpty()) Parrafo("Su banda pone $toca.", sk, Modifier.padding(top = 6.dp).spot("cab-banda-texto"), color = p.fg)
        HFlow(8.dp, 8.dp, Modifier.fillMaxWidth().padding(top = 12.dp)) { for (t in NovaSynth.TIPOS.filter { pl.banda || !NovaBanda.esCapa(it) }) key(t) { Suena9(sk, lv, t) } }
    }

    parte("volumen", Dib.SONIDO, "Volumen final", if (!Cabina.master) "Sin repasar" else if (Cabina.masterLufs > -11) "Fuerte, como en un club" else "Como en Spotify o YouTube", derecha = { Palanca(Cabina.master, sk, "Repaso final de $nova", Modifier.spot("cab-master-onoff")) { Cabina.ponMaster(!Cabina.master) } }) {
        if (Cabina.master) Tira(listOf("plat" to "Plataformas", "club" to "Fuerte"), if (Cabina.masterLufs > -11) "club" else "plat", sk, "Volumen final", Modifier.spot("cab-master-vol")) { Cabina.ponMasterLufs(if (it == "club") -9.0 else -14.0) }
        Parrafo(if (!Cabina.master) "Sale tal cual, con un limitador sencillo para que no sature." else (if (Cabina.masterLufs > -11) "Suena más alto, con menos aire entre golpe y golpe. " else "Suena igual de alto que las demás canciones, y respira. ") + "$nova lo escucha entero antes de dártelo: iguala las canciones, limpia los graves y cuida los picos.", sk, Modifier.padding(top = if (Cabina.master) 12.dp else 0.dp))
    }

    val ms = (0 until pl.order.size - 1).map { Cabina.marca(pl.order[it], pl.order[it + 1]) }; val chocan = ms.count { it == 2 }; val justos = ms.count { it == 1 }
    parte("tonos", Dib.TONOS, "La órbita de los tonos", if (ms.isEmpty()) NovaRemix.keyCode(pl.order[0].keyOut) else if (chocan > 0) (if (chocan == 1) "Una unión choca" else "$chocan uniones chocan") else if (justos > 0) (if (justos == 1) "Casan, una con ajuste" else "Casan, $justos con ajuste") else "Todas casan") { Tonos(sk, lv, pl, ids, color) }
}

/** Un sonido de Nova, para oírlo. */
@Composable
private fun Suena9(sk: Skin, lv: Int, t: String) {
    val p = sk.pal; val on = Cabina.sonPv == t; val v = animateFloatAsState(if (on) 1f else 0f, tween(Mov.ms(lv, 200)), label = "on")
    Row(Modifier.spot("cab-son-$t").semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Escuchar: " + NovaSynth.nombre(t) }.press(.94f, feel = true) { Cabina.listenSon(t) }.height(44.dp).drawBehind { val r = CornerRadius(22 * sk.round * density); drawRoundRect(ink(.08f), cornerRadius = r); if (v.value > 0f) drawRoundRect(p.accent, cornerRadius = r, alpha = .34f * v.value) }.padding(start = 11.dp, end = 16.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Dibuja(if (on) Dib.PARA else Dib.PLAY, 18f, p.fg); T(NovaSynth.nombre(t), 14.5f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1)
    }
}

/**
 * La órbita de los tonos: la rueda en la que casan los que son vecinos. Cada canción, un planeta en su tono (por fuera, los mayores; por dentro, los
 * menores), y el camino del remix, del color de lo bien que casan. Con algo elegido, se enciende lo que casaría con ello.
 */
@Composable
private fun Tonos(sk: Skin, lv: Int, pl: NovaRemix.Plan, ids: List<String>, color: (String) -> Color) = Column(Modifier.fillMaxWidth().spot("cab-rueda"), horizontalAlignment = Alignment.CenterHorizontally) {
    val p = sk.pal; Parrafo("Casan las que están en el mismo número o en el de al lado. Por fuera van los tonos mayores; por dentro, los menores.", sk)
    val sel = Cabina.sel; val i = if (sel.startsWith("s:")) ids.indexOf(sel.drop(2)) else if (sel.startsWith("t:")) sel.drop(2).toIntOrNull() ?: -1 else -1; val suyo = pl.order.getOrNull(i)?.keyOut ?: -1
    class Planeta(val q: String, val tono: Int, val puesto: Int)
    val pls = remember(pl) { val o = ArrayList<Planeta>(); for ((k, s) in pl.order.withIndex()) if (o.none { Piezas.de(it.q) == s.id && it.tono == s.keyOut }) o.add(Planeta(ids[k], s.keyOut, o.count { it.tono == s.keyOut })); o }
    fun num(k: Int): Int = NovaRemix.keyCode(k).dropLast(1).toIntOrNull() ?: 12
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
        val lado = min(maxWidth.value, 320f); val r = lado / 2; val fuera = r * .74f; val dentro = r * .43f; val tam = if (pls.size > 6) 30f else 36f
        // (las que están en el mismo tono, una al lado de otra, repartidas alrededor de su número)
        fun donde(x: Planeta): Offset { if (x.tono < 0) return Offset.Zero; val n = pls.count { it.tono == x.tono }; val an = Math.toRadians(num(x.tono) * 30.0 - 90) + (x.puesto - (n - 1) / 2.0) * min(if (x.tono < 12) .3 else .52, .52 / max(1, n - 1)); val d = if (x.tono < 12) fuera else dentro; return Offset((cos(an) * d).toFloat(), (sin(an) * d).toFloat()) }
        val sitios = pls.map { donde(it) }; fun de(k: Int): Offset { val s = pl.order[k]; return sitios[pls.indexOfFirst { Piezas.de(it.q) == s.id && it.tono == s.keyOut }.coerceAtLeast(0)] }
        val ve = animateFloatAsState(if (suyo >= 0) 1f else 0f, tween(Mov.ms(lv, 260)), label = "casa"); val era = remember { intArrayOf(-1) }; val luz = remember { arrayOf(p.accent) }; if (suyo >= 0) { era[0] = suyo; luz[0] = color(ids[i]) }
        Box(Modifier.size(lado.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val d = density; val c = center; drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = .3f), Color.Transparent), c, dentro * d * .9f), dentro * d * .9f, c)
                for (x in listOf(fuera, dentro)) drawCircle(ink(.15f), x * d, c, style = Stroke(1.5f * d))
                // (lo que casa con la elegida: su número, los dos de al lado y su pareja en la otra órbita)
                val k0 = era[0]; if (ve.value > 0f && k0 >= 0) for ((q, m) in listOf(k0 to -1, k0 to 0, k0 to 1, (if (k0 < 12) 12 else 0) to 0)) { val x = (if (q < 12) fuera else dentro) * d; val an = (num(k0) + m) * 30f - 90f; val ab = if (q < 12) 24f else 26f; drawArc(luz[0], an - ab / 2, ab, false, Offset(c.x - x, c.y - x), Size(2 * x, 2 * x), alpha = .3f * ve.value, style = Stroke(tam * .8f * d, cap = StrokeCap.Butt)) }
                for (k in 0 until pl.order.size - 1) { val a = de(k); val b = de(k + 1); if (a != b) drawLine(markColor(p, Cabina.marca(pl.order[k], pl.order[k + 1])), Offset(c.x + a.x * d, c.y + a.y * d), Offset(c.x + b.x * d, c.y + b.y * d), 2.4f * d, StrokeCap.Round, alpha = .8f) }
            }
            for (n in 1..12) { val an = n * PI / 6 - PI / 2; T("$n", 13f * min(sk.tk, 1.15f), if (suyo >= 0 && num(suyo) == n) p.fg else p.muted, Modifier.offset((cos(an) * r * .94f).toFloat().dp, (sin(an) * r * .94f).toFloat().dp), weight = FontWeight.SemiBold, lh = 1f, maxLines = 1) }
            for ((k, x) in pls.withIndex()) key(x.q) {
                val on = i >= 0 && pl.order[i].id == Piezas.de(x.q) && x.tono == suyo; val e = animateFloatAsState(if (on) 1.18f else 1f, tween(Mov.ms(lv, 260), easing = CURVA), label = "grande"); val o = sitios[k]
                Box(Modifier.offset(o.x.dp, o.y.dp).graphicsLayer { scaleX = e.value; scaleY = e.value }.size(tam.dp).background(color(x.q), CircleShape).padding(2.dp).clip(CircleShape).semantics { contentDescription = "${Lib.byId(Piezas.de(x.q))?.title ?: ""}, en ${NovaRemix.keyCode(x.tono)}" }) { HCover(remember(x.q) { Inicio.cover(Lib.byId(Piezas.de(x.q))) }, sk, Modifier.fillMaxSize(), 14f) }
            }
        }
    }
    HFlow(18.dp, 6.dp, Modifier.padding(top = 12.dp)) { for ((m, n) in listOf("Casan", "Con ajuste", "Chocan").withIndex()) Row(Modifier, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Spacer(Modifier.size(9.dp).background(markColor(p, m), CircleShape)); T(n, 14f * sk.tk, p.muted, weight = FontWeight.SemiBold, lh = 1.25f, maxLines = 1) } }
}
