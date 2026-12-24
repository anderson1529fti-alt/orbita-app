package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** 9.0 · Ajustes › Sonido: cómo se pasa de una canción a otra (dibujado), el ecualizador (se arrastra) y el volumen. */
internal val PANES_SONIDO = listOf(PanAj("entre") { PanEntre(it) }, PanAj("eq") { PanEq(it) }, PanAj("vol") { PanVol(it) })

/** Con el sonido directo no hay ni mezclas ni ecualizador: apagado, y al tocarlo dice por qué. */
@Composable
private fun SinDirecto(directo: Boolean, contenido: @Composable () -> Unit) = Box {
    val x = animateFloatAsState(if (directo) .4f else 1f, tween(Mov.ms(Mov.nivel(), 300)), label = "directo")
    Box(Modifier.graphicsLayer { alpha = x.value }) { contenido() }
    if (directo) Box(Modifier.matchParentSize().press(1f) { Nativo.toast("Con el sonido directo no hay mezclas ni ecualizador") })
}

// ================================================================ entre canciones
private const val HERTZ_CRUCE = 5200f
/** Cuánto suena cada una en el punto k del cruce (0 a 1): graves y agudos de la que se va, graves y agudos de la que entra. */
private fun cruce(estilo: String, k: Float, q: FloatArray) {
    fun l(x: Float) = x.coerceIn(0f, 1f)
    fun p(a: Float, b: Float, c: Float, d: Float) { q[0] = a; q[1] = b; q[2] = c; q[3] = d }
    if (k <= 0f) return p(1f, 1f, 0f, 0f); if (k >= 1f) return p(0f, 0f, 1f, 1f)
    when (estilo) {
        "suave" -> { val a = cos(l((k - .3f) / .7f) * 1.571f); val b = sin(l(k / .55f) * 1.571f); val g = l((k - .45f) / .15f); p(a * (1 - g), a, b * g, b) }
        "filtro" -> p(1 - l((k - .45f) * 1.9f), 1 - l(k * 1.7f), l((k - .5f) * 2.1f), l(k * 1.8f))
        "subida" -> p(1 - l(k * 1.5f), 1 - k * .3f, 0f, 0f)
        "golpes" -> { val e = floor(k * 16).toInt(); if (if (e < 8) e / 2 % 2 == 0 else e < 12 && e % 2 == 0) p(1f, 1f, 0f, 0f) else p(0f, 0f, 1f, 1f) }
        "eco" -> { val g = k * 4 % 1f; val a = if (g < .5f) .75f * .62f.pow(k * 4) else .03f; p(a * .6f, a, 1f, 1f) }
        "rodillo" -> { val r = (if (k < .5f) k * 8 else k * 16) % 1f; val a = if (r < .62f) 1f else 0f; p(a * (1 - k * .8f), a, 0f, 0f) }
        "freno" -> { val a = 1 - k * k; p(a, a * (1 - k * .7f), 0f, 0f) }
        "rebobina" -> { val a = sin(k * 3.1416f).pow(.6f) * (.35f + .65f * abs(sin(k * 30f))); p(0f, a, 0f, 0f) }
        "corte" -> if (k < .5f) p(1f, 1f, 0f, 0f) else p(0f, 0f, 1f, 1f)
        else -> p(if (k < .5f) 1f else 0f, 1 - l((k - .5f) * 2).let { it * it }, if (k < .5f) 0f else 1f, l(k * 2.4f))
    }
}
private fun duraFija(estilo: String): Float? = when (estilo) { "corte" -> 0f; "eco" -> 3f; "golpes", "subida" -> 5f; "rodillo", "freno", "rebobina" -> 2f; else -> null }

/** Las barras de una canción en el dibujo: junto al centro, sus graves; por fuera, sus agudos. */
private class Ondas9(val graves: Path, val agudos: Path)
private fun ondas(s: Size, d: Float, estilo: String, dura: Float, arriba: Boolean): Ondas9 {
    val n = (s.width / (5 * d)).toInt(); val m = s.height / 2; val t = max(if (duraFija(estilo) == null) 20f else if (dura == 2f) 8f else 14f, dura * 1.7f); val u0 = .5f - dura / t / 2; val q = FloatArray(4); val g = Path(); val a = Path(); val c = CornerRadius(1.5f * d)
    for (i in 0 until n) {
        val u = (i + .5f) / n; cruce(estilo, if (dura > 0) (u - u0) / (dura / t) else if (u < .5f) 0f else 1f, q)
        val f = .55f + .45f * (if (arriba) abs(sin(i * 1.37f) * cos(i * .41f)) else abs(sin(i * 1.11f + 1) * cos(i * .53f))); val x = (i * 5 + 1) * d; val b = (if (arriba) q[0] else q[2]) * f * 15 * d; val h = (if (arriba) q[1] else q[3]) * f * (m - 21 * d)
        if (b > .8f * d) g.addRoundRect(if (arriba) RoundRect(x, m - 2 * d - b, x + 3 * d, m - 2 * d, c) else RoundRect(x, m + 2 * d, x + 3 * d, m + 2 * d + b, c))
        if (h > .8f * d) a.addRoundRect(if (arriba) RoundRect(x, m - 19 * d - h, x + 3 * d, m - 19 * d, c) else RoundRect(x, m + 19 * d, x + 3 * d, m + 19 * d + h, c))
    }
    return Ondas9(g, a)
}

@Composable
private fun PanEntre(sk: Skin) = Recuadro("entre", "Entre canciones", sk) { _ -> Ver.mira()
    val p = sk.pal; val directo = Mezcla.Aud.direct; val mix = Mezcla.Aud.mix; val fija = duraFija(mix); val dura = fija ?: Mezcla.Aud.mixLen.toFloat(); val estilo = if (mix == "auto") "dj" else mix
    // las dos canciones de verdad: la que suena y la que va detrás (o dos cualesquiera)
    val a = Player.oye(); val b = Uso.nextTrack(); val par = remember(a?.id, b?.id) { val l = if (a == null || b == null) Biblio.visible().take(3) else emptyList(); val x = a ?: l.firstOrNull(); x to (b ?: l.firstOrNull { it.id != x?.id }) }
    val ha = par.first?.let { Momento.phHue(it) }?.toFloat() ?: p.h; val hb = (par.second?.let { Momento.phHue(it) }?.toFloat() ?: (p.h + p.d2)).let { h -> if (abs(((h - ha + 540f) % 360f) - 180f) < 28f) h + 70f else h }
    val ca = hsl(ha, .85f, if (p.light) .5f else .66f); val cb = hsl(hb, .85f, if (p.light) .5f else .66f); val cab = remember { mutableFloatStateOf(if (Mov.nivel() == 0) 2f else 0f) }; val lv = Mov.nivel()
    LaunchedEffect(estilo, dura, par.first?.id, lv) { if (lv == 0) { cab.floatValue = 2f; return@LaunchedEffect }; var t0 = 0L; sinParar { n -> val ms = n / 1_000_000L; if (t0 == 0L) t0 = ms; if ((Aj.dentro?.value ?: 0) < 900) cab.floatValue = ((ms - t0) / HERTZ_CRUCE) % 1.12f } }
    SinDirecto(directo) {
        Column {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { LaCancion(par.first, "La que suena", sk, false, Modifier.weight(1f)) { cab.floatValue.let { it > .52f && it < 1.05f } }; LaCancion(par.second, "La siguiente", sk, true, Modifier.weight(1f)) { cab.floatValue < .48f || cab.floatValue >= 1.05f && cab.floatValue < 1.5f } }
            Spacer(Modifier.padding(top = 10.dp, bottom = 12.dp).fillMaxWidth().height(96.dp).semantics { contentDescription = "Cómo se cruzan las dos canciones" }.graphicsLayer { }.drawWithCache {
                val x = ondas(size, density, estilo, dura, true); val y = ondas(size, density, estilo, dura, false)
                fun DrawScope.todo(k: Float) { drawPath(x.graves, ca, alpha = k); drawPath(x.agudos, ca, alpha = .66f * k); drawPath(y.graves, cb, alpha = k); drawPath(y.agudos, cb, alpha = .66f * k) }
                onDrawBehind {
                    val c = cab.floatValue; val hasta = min(1f, c) * size.width
                    if (c < 1f) clipRect(left = hasta) { todo(.4f) }; clipRect(right = hasta) { todo(1f) }
                    if (c < 1f) drawRoundRect(ink(1f), Offset(hasta - density, 2 * density), Size(2 * density, size.height - 4 * density), CornerRadius(density))
                }
            })
            Fichas(AjustesMapa.MEZCLA, mix, sk, "Entre canciones", ancla = "entre.estilo") { Ajustes.set("mixStyle", it) }
            Parrafo(Mezcla.MIX_STYLES[mix]?.second ?: "", sk, Modifier.padding(top = 13.dp))
            Pliega(fija == null) { Barra("Duración del cruce", "${dura.roundToInt()} s", dura, 2f, 16f, 1f, sk, ancla = "entre.dura", suelta = { Player.resync() }) { Prefs.set("mixLen", it.roundToInt()); Ver.bump() } }
            Pliega(mix == "auto" || mix == "dj") { val on = Mezcla.Aud.long; Tecla("Mezclas largas", on, sk, Modifier.padding(top = 12.dp), "Si el ritmo encaja, de 16 a 32 compases.", ancla = "entre.largas") { Ajustes.set("mixLong", !on) } }
        }
    }
}
@Composable
private fun LaCancion(t: Track?, si: String, sk: Skin, derecha: Boolean, modifier: Modifier, apagada: () -> Boolean) {
    val x = animateFloatAsState(if (apagada()) .42f else 1f, tween(300), label = "suena"); val ro = LocalEsquina.current
    @Composable fun Caratula() { if (t != null) HCover(Inicio.cover(t), sk, Modifier.size(36.dp).clip(RoundedCornerShape((9 * ro()).dp)), 15f, 48) else Spacer(Modifier.size(36.dp).drawBehind { drawRoundRect(cssLinear(135f, size, 0f to sk.pal.accent, 1f to sk.pal.accent2), cornerRadius = CornerRadius(9 * ro() * density)) }) }
    Row(modifier.graphicsLayer { alpha = x.value }, Arrangement.spacedBy(9.dp, if (derecha) Alignment.End else Alignment.Start), Alignment.CenterVertically) {
        if (!derecha) Caratula()
        T(t?.title ?: si, 13.5f * sk.tk, sk.pal.fg, Modifier.weight(1f, fill = false), weight = FontWeight.SemiBold, lh = 1.2f, maxLines = 1, align = if (derecha) TextAlign.End else TextAlign.Start)
        if (derecha) Caratula()
    }
}

// ================================================================ el ecualizador
/** Se mueven unas bandas a mano: lo que había pasa a ser «Personalizado», y se enciende si estaba apagado. */
private fun bandas(cambia: (IntArray) -> Unit) {
    val antes = Mezcla.eqGains(); val g = antes.copyOf(); cambia(g); for (i in g.indices) g[i] = g[i].coerceIn(-12, 12)
    if (Prefs.str("eq", "plano") == "custom" && Prefs.bool("eqOn", true) && g.contentEquals(antes)) return
    Prefs.set("eqCustom", g.toList()); Prefs.set("eq", "custom"); if (!Prefs.bool("eqOn", true)) Prefs.set("eqOn", true); Player.applyEq(); Ver.bump()
}
@Composable
private fun PanEq(sk: Skin) {
    Ver.mira(); val on = Prefs.bool("eqOn", true); val directo = Mezcla.Aud.direct
    Recuadro("eq", "Ecualizador", sk, derecha = { Tecla("Activado", on, sk, ancla = "eq.on", arriba = true, activo = !directo) { Prefs.set("eqOn", !on); Player.applyEq(); Ver.bump() } }) { n ->
        val cur = Prefs.str("eq", "plano"); val mio = Mezcla.eqMine().firstOrNull { "mine-" + Json.s(it["id"]) == cur }
        SinDirecto(directo) {
            Column {
                Fichas(AjustesMapa.ecualizadores(), cur, sk, "Ecualizador", ancla = "eq.ajuste", lado = true) { Ajustes.setEq(it) }
                Diez(Mezcla.eqGains(), on, sk, n, Modifier.padding(top = 14.dp).ancla("eq.bandas"))
                Pliega(on && cur == "custom" && Mezcla.eqGains().any { it != 0 }) { CampoAj("", "Nombre para guardarlo", sk, Modifier.padding(top = 14.dp), ancla = "eq.guarda", max = 24, vacioVale = false) { Ajustes.saveEq(it) } }
                Pliega(mio != null) { BotonAj("Borrar «${Json.s(mio?.get("name"))}»", sk, Modifier.padding(top = 14.dp).fillMaxWidth(), dib = Dib.QUITA) { mio?.let { Ajustes.delEq(Json.s(it["id"])) } } }
            }
        }
    }
}
/** Lo que se ve de las diez bandas: van a su sitio poco a poco al elegir un ajuste, y con el dedo al arrastrarlas. */
private class MemDiez(g: IntArray) {
    val de = FloatArray(10) { g[it].toFloat() }; val a = de.copyOf(); val k = Animatable(1f); val tic = mutableIntStateOf(0)
    fun v(i: Int): Float { tic.intValue; return de[i] + (a[i] - de[i]) * k.value }
    fun pon(g: IntArray) { for (i in 0 until 10) { a[i] = g[i].toFloat(); de[i] = a[i] }; tic.intValue++ }
}
@Composable
private fun Diez(g: IntArray, on: Boolean, sk: Skin, n: Int, modifier: Modifier) {
    val p = sk.pal; val gl = UiState.look.glowK; val m = remember { MemDiez(g) }; val coge = remember { booleanArrayOf(false) }; val ahora = rememberUpdatedState(g); val x = animateFloatAsState(if (on) 1f else .4f, tween(300), label = "eq")
    LaunchedEffect(g.toList()) { if (coge[0] || Mov.nivel() == 0) m.pon(g) else if (g.indices.any { m.a[it] != g[it].toFloat() }) { for (i in 0 until 10) { m.de[i] = m.v(i); m.a[i] = g[i].toFloat() }; m.k.snapTo(0f); m.k.animateTo(1f, tween(Mov.ms(Mov.nivel(), 350), easing = SALIDA)) } }
    MueveNivel(n)
    Column(modifier.sangra(6.dp).graphicsLayer { alpha = x.value }) {
        Row(Modifier.fillMaxWidth()) { for (i in 0 until 10) T((if (g[i] > 0) "+" else "") + g[i], 11.5f * min(sk.tk, 1.12f), p.fg, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, lh = 1f, ls = -.05f, maxLines = 1, align = TextAlign.Center) }
        Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(132.dp)) {
            Spacer(Modifier.fillMaxSize().pointerInput(Unit) {
                var antes = 0L; var banda = -1
                awaitEachGesture {
                    val d = awaitFirstDown(); d.consume(); var va = -1; var se = false; var vv = 0f
                    fun pone(o: Offset) {
                        val i = (o.x / size.width * 10).toInt().coerceIn(0, 9); val v = (1 - (o.y - 5 * density) / (size.height - 16 * density)) * 24 - 12; val w = va; val v0 = vv
                        // (de lado se dibuja la curva: las que se saltan quedan entre una y otra)
                        bandas { q -> if (w >= 0) for (j in min(i, w) + 1 until max(i, w)) q[j] = (v0 + (v - v0) * abs(j - w) / abs(i - w)).roundToInt(); q[i] = v.roundToInt() }
                        if (i != va) Toque.tick(); va = i; vv = v
                    }
                    coge[0] = true; pone(d.position); val i0 = va
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) { c.consume(); break }; if (c.positionChanged()) { if ((c.position - d.position).getDistance() > 6 * density) se = true; if (se) { c.consume(); pone(c.position) } } }
                    coge[0] = false
                    // (dos toques en la misma: a cero)
                    if (!se) { if (i0 == banda && d.uptimeMillis - antes < 330) bandas { it[i0] = 0 }; antes = d.uptimeMillis; banda = i0 } else banda = -1
                }
            }.drawBehind {
                val an = size.width / 10; val u = density; val h = size.height; Nivel10.tic.intValue
                for (i in 0 until 10) {
                    val cx = an * (i + .5f); val nv = h * (Nivel10.v[i] * .9f).coerceIn(0f, 1f)
                    if (nv > 1f) drawRoundRect(Brush.verticalGradient(0f to p.accent.copy(alpha = 0f), 1f to p.accent.copy(alpha = .34f), startY = h - nv, endY = h), Offset(cx - 10.5f * u, h - nv), Size(21 * u, nv), CornerRadius(8 * u))
                    drawRoundRect(ink(.13f), Offset(cx - 1.5f * u, 0f), Size(3 * u, h), CornerRadius(2 * u))
                    val al = 8 * u + (h - 16 * u) * ((m.v(i) + 12) / 24f); val y = h - al; drawRoundRect(Brush.verticalGradient(0f to p.accent2, 1f to p.accent, startY = y, endY = y + 130 * u), Offset(cx - 5.5f * u, y), Size(11 * u, al), CornerRadius(6 * u))
                    val b = Offset(cx, y + 4 * u); if (gl > 0f) drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = .55f), p.accent.copy(alpha = 0f)), b, (10 + 9 * gl) * u), (10 + 9 * gl) * u, b); drawCircle(Color(0x1F000000), 11 * u, b); drawCircle(Color.White, 10 * u, b)
                }
            })
            // (cada banda, también para quien usa la app con el lector de pantalla)
            Row(Modifier.fillMaxSize()) { for (i in 0 until 10) Spacer(Modifier.weight(1f).height(132.dp).semantics { contentDescription = Mezcla.EQ_LABELS[i].replace("K", " mil") + " hercios"; stateDescription = "${g[i]}"; progressBarRangeInfo = ProgressBarRangeInfo(g[i].toFloat(), -12f..12f, 23); setProgress { v -> bandas { q -> q[i] = v.roundToInt() }; true } }) }
        }
        Row(Modifier.fillMaxWidth()) { for (i in 0 until 10) T(Mezcla.EQ_LABELS[i], 11.5f * min(sk.tk, 1.12f), p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, lh = 1f, ls = -.05f, maxLines = 1, align = TextAlign.Center) }
    }
}

// ================================================================ el volumen
@Composable
private fun PanVol(sk: Skin) = Recuadro("vol", "Volumen", sk) { _ -> Ver.mira()
    val igual = Mezcla.Aud.level; val directo = Mezcla.Aud.direct
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Tecla("Volumen igualado", igual, sk, nota = "Sube las canciones que suenan bajito y baja las muy fuertes.", ancla = "vol.igual", activo = !directo) { Ajustes.set("aLevel", !igual); Player.current()?.let { Player.applyNorm(Player.slot, it) } }
        Tecla("Sonido directo", directo, sk, nota = "La música tal cual sale del archivo, sin ecualizador ni mezclas.", ancla = "vol.directo") { Ajustes.set("aDirect", !directo) }
    }
}
