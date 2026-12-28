package __PACKAGE__

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.json.JSONObject

// ================================================================ una funda, en pequeño
/** La funda de algo que se puede poner, con su disco asomando: con el dedo encima sale un poco más ([dedo], de 0 a 1) y, mientras suena, sale del todo y gira. */
@Composable
internal fun FundaChica(caras: List<JSONObject>, tono: Float, suena: Boolean, sk: Skin, lado: Float, dedo: () -> Float = { 0f }) {
    val d = LocalDensity.current.density; val disco = lado * .94f; val vinilo = remember(d, lado) { ViniloChico.de((disco * d).roundToInt(), d) }; val et = hsl(tono, .75f, .55f)
    val sale = enciende(suena, 520); val gira = pulso(suena, 2)
    Box(Modifier.size((lado * 1.31f).dp, lado.dp)) {
        Box(Modifier.offset((lado * .25f).dp, (lado * .03f).dp).size(disco.dp).graphicsLayer { translationX = (lado * .07f * sale.value + 5 * dedo()) * density; rotationZ = 30f * dedo() + gira() * 80f % 360f }.drawBehind { drawImage(vinilo); drawCircle(et, size.width * .135f) })
        Box(Modifier.size(lado.dp).glow(Color(0x66000000), 5.dp, 9.dp, 1.dp, 0.dp).clip(RoundedCornerShape((6f * sk.round).dp))) {
            // (otra mezcla: sus portadas llegan por encima de las de antes)
            EnCapas(remember(caras.joinToString()) { caras }, { Mov.ms(Mov.nivel(), 420) }) { c, a -> Box(Modifier.graphicsLayer { alpha = a() }) {
                if (c.size >= 4) Column { for (i in 0..1) Row { for (j in 0..1) HCover(c[i * 2 + j], sk, Modifier.size((lado / 2).dp), lado * .17f, (lado / 2).roundToInt()) } }
                else HCover(c.firstOrNull(), sk, Modifier.fillMaxSize(), lado * .36f, lado.roundToInt())
            } }
        }
    }
}

/** El botón redondo de lo que se puede poner: en color, el primero y lo que suena. Lo que no suena al tocarlo ([abre]) lleva a otro sitio. */
@Composable
private fun Redonda(sk: Skin, suena: Boolean, fuerte: Boolean, abre: Boolean = false) {
    val p = sk.pal; val luz = suena || fuerte; val k = enciende(luz, 260)
    Box(Modifier.size(46.dp).clip(CircleShape).background(ink(.08f)).aColor(p, 120f) { k.value }, contentAlignment = Alignment.Center) { if (abre) Dibuja(Dib.SIGUE, 22f, p.fg) else PlayPausa(suena, 22f, if (luz) p.onAccent else p.fg) }
}

@Composable
private fun LosDemas(f: Funda, sk: Skin, modifier: Modifier) = HFlow(8.dp, 8.dp, modifier) {
    for ((i, m) in f.mas.withIndex()) { val sitio = "hoy-${f.id}-mas-$i"; if (m.seguro) BotonSeguro(m.texto, sk, Modifier.spot(sitio)) { m.hace() } else BotonAj(m.texto, sk, Modifier.spot(sitio), activo = m.activo, dib = m.dib) { m.hace() } }
}

// ================================================================ «Para ti hoy», entero
/**
 * 9.0 · Todo lo que Nova tiene preparado: las mismas fundas de Inicio ([Fundas.lista]), con lo que cuenta de cada una y lo demás que se puede
 * hacer con ellas. Las que son canciones sueltas (las que no tienes, las que hace tiempo que no suenan, las recién llegadas) se ven una a una.
 */
@Composable
internal fun ParaTiHoja(sk: Skin) = Hoja("parati", sk, "Para ti hoy", sc = null) {
    val p = sk.pal; val l = UiState.fundas; val lv = Mov.nivel(); val hay = l.any { it.id == "descubre" }; val busca = !hay && Recos.busy; val nada = if (hay || busca || l.isEmpty()) "" else Recos.err
    LazyColumn(Modifier.fillMaxWidth(), rememberLazyListState(), PaddingValues(bottom = ((if (UiState.teclado) 12f else Bar.inset.toFloat() + 20f)).dp)) {
        item("#arriba") { Column(Modifier.padding(horizontal = 20.dp)) {
            Titular("Para ti hoy", sk)
            T("Lo que ${Nova.name()} tiene preparado este ${Momento.moment().day}", 15f * sk.tk, p.muted, Modifier.padding(top = 4.dp), lh = 1.4f)
        } }
        if (l.isEmpty()) item("#nada") { Vacio9("Todavía no hay nada", "En cuanto tengas unas cuantas canciones, aquí estarán la mezcla del día, la canción del día y las que hace tiempo que no pones.", sk, dib = Dib.VINILO) { BotonAj("Traer música", sk, Modifier.padding(top = 16.dp).spot("hoy-trae"), principal = true, dib = Dib.SUMA) { Ventanas.open("traer") } } }
        for ((i, f) in l.withIndex()) {
            if (f.son.isEmpty()) item("f:" + f.id, "funda") { Preparada(f, sk, i == 0, i, mueve(lv)) }
            else {
                item("f:" + f.id, "sueltas") { Sueltas(f, sk, i == 0, i, mueve(lv)) }
                items(f.son.size, { "s:${f.id}:${f.son[it].t.id}" }, { "fila" }) { k -> Box(mueve(lv)) { if (f.id == "descubre") Nueva9(f, k, sk) else f.son[k].let { x -> FilaMusica(sk, x.t, x.t.id == UiState.nowId, "hoy-${f.id}-$k") { f.pone(k) } } } }
                if (f.mas.isNotEmpty()) item("m:" + f.id, "mas") { LosDemas(f, sk, mueve(lv).padding(start = 20.dp, end = 20.dp, top = 8.dp)) }
            }
        }
        if (busca || nada.isNotEmpty()) item("#descubre") { Column(mueve(lv).padding(start = 20.dp, end = 20.dp, top = 30.dp)) {
            Titular("Descubre", sk, tam = 20f)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (busca) Trabajando(p.accent, p.accent2, Modifier.size(24.dp, 16.dp), 6); T(if (busca) "Buscando canciones nuevas para ti…" else nada, 14.5f * sk.tk, p.muted, lh = 1.4f) }
        } }
    }
}
/** Lo que se mueve en la lista: lo nuevo aparece, lo que se quita se va y lo demás le hace sitio. */
@Composable
private fun LazyItemScope.mueve(lv: Int): Modifier = if (lv == 0) Modifier else Modifier.animateItem(tween(Mov.ms(lv, 220)), if (lv == 1) null else tween(Mov.ms(lv, 320), easing = CURVA), tween(Mov.ms(lv, 160)))

/** Una de las de hoy, con su funda: tocarla la pone (o abre lo suyo). */
@Composable
private fun Preparada(f: Funda, sk: Skin, primera: Boolean, i: Int, modifier: Modifier) {
    val p = sk.pal; val dedo = remember { Animatable(0f) }; val cs = rememberCoroutineScope(); val lv = Mov.nivel(); val va by rememberUpdatedState(f)
    Column(modifier.fillMaxWidth().cascade(i, 45).padding(start = 20.dp, end = 20.dp, top = if (primera) 20.dp else 26.dp)) {
        Row(Modifier.fillMaxWidth().spot("hoy-${f.id}").semantics(mergeDescendants = true) { role = Role.Button; onClick(if (!f.vuela) "Abrir" else if (f.suena) "Pausa" else "Escuchar") { va.toca(); true } }.pointerInput(Unit) {
            detectTapGestures(onPress = { if (lv > 0) cs.launch { dedo.animateTo(1f, tween(420, easing = CURVA)) }; tryAwaitRelease(); cs.launch { dedo.animateTo(0f, tween(420, easing = CURVA)) } }, onTap = { Toque.tick(); va.toca() })
        }, verticalAlignment = Alignment.CenterVertically) {
            FundaChica(f.caras, f.tono, f.suena, sk, 86f) { dedo.value }
            Column(Modifier.weight(1f).padding(start = 5.dp, end = 10.dp)) {
                T(f.titulo, 18f * sk.tk, if (f.suena) p.accent else p.fg, family = sk.display, weight = sk.displayBold, lh = 1.2f, ls = -.03f, maxLines = 2)
                T(f.linea, 14.5f * sk.tk, p.muted, Modifier.padding(top = 3.dp), lh = 1.35f, maxLines = 2)
                if (f.van >= 0f) { val v by animateFloatAsState(f.van, tween(600, easing = CURVA), label = "van"); Spacer(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(ink(.14f)).drawBehind { drawRoundRect(p.accent, size = Size(size.width * v, size.height), cornerRadius = CornerRadius(size.height / 2)) }) }
            }
            Redonda(sk, f.suena, primera, !f.vuela)
        }
        if (f.cuenta.isNotEmpty()) T(f.cuenta, 14.5f * sk.tk, p.muted, Modifier.padding(top = 12.dp), lh = 1.45f)
        if (f.mas.isNotEmpty()) LosDemas(f, sk, Modifier.padding(top = 11.dp))
    }
}

/** Las que son canciones sueltas: su nombre y el botón para ponerlas todas. */
@Composable
private fun Sueltas(f: Funda, sk: Skin, primera: Boolean, i: Int, modifier: Modifier) {
    val p = sk.pal
    Row(modifier.fillMaxWidth().cascade(i, 45).spot("hoy-${f.id}").semantics(mergeDescendants = true) { role = Role.Button }.press(.985f, feel = true) { f.toca() }.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Titular(f.titulo, sk, tam = 20f)
            T(f.linea + if (f.id == "descubre") ", en muestras de 30 segundos" else "", 14.5f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.38f)
        }
        Redonda(sk, f.suena, primera)
    }
}

/** Una que no tienes: por qué cree Nova que te va a gustar, y qué te parece. Oyendo su muestra, se puede oír entera. */
@Composable
private fun Nueva9(f: Funda, i: Int, sk: Skin) {
    val p = sk.pal; val x = f.son[i]; val t = x.t; val suena = t.id == UiState.nowId; val sitio = "hoy-descubre-$i"
    Column {
        FilaMusica(sk, t, suena, sitio, detras = "", nota = x.porque, fin = {
            Row {
                Box(Modifier.size(44.dp).spot("$sitio-like").semantics { contentDescription = if (x.gusta) "${t.title} ya está en Por conseguir" else "Me gusta: guardar ${t.title} en Por conseguir"; role = Role.Button }.press(.85f, !x.gusta, feel = true) { Recos.like(i) }, contentAlignment = Alignment.Center) { HeartIco(Dib.CORAZON, x.gusta, t.id, 23f, p.accent, p.muted, 44f) }
                Redondo(Dib.QUITA, "No es para mí: no me enseñes más de ${t.artist}", p.muted, "$sitio-no", 18f) { Recos.no(i) }
            }
        }) { f.pone(i) }
        Pliega(suena) { BotonAj("Oírla entera en YouTube", sk, Modifier.padding(start = 83.dp, bottom = 8.dp).spot("$sitio-yt"), dib = Dib.VIDEO) { Recos.yt(i) } }
    }
}

// ================================================================ la mezcla que se le pide a Nova
/**
 * 9.0 · Pedirle música a Nova: se le dice cómo se quiere, la piensa y queda aquí, para oírla o para guardarla con las tuyas. La barra de abajo está
 * siempre: con una ya hecha, sirve para pedirle otra.
 */
@Composable
internal fun MezclaHoja(sk: Skin) {
    val fm = LocalFocusManager.current; val lv = Mov.nivel(); val nova = Nova.name()
    val mx = Mezclas.mix; val fase = if (Mezclas.busy) 1 else if (mx == null || Mezclas.nueva) 0 else 2; val pocas = remember(UiState.tracks) { Cerebro.pool().size < 2 }
    fun manda(t: String) { fm.clearFocus(); UiState.mezclaDraft = ""; Ordenes.encarga(t) }
    Hoja("mezcla", sk, if (fase == 2) "La mezcla de $nova" else "Pedirle música a $nova", sc = null, pie = if (pocas) null else ({
        BarraPide(sk, UiState.mezclaDraft, if (fase == 2) "Pídele otra" else "Pídele algo a $nova", "mezcla", mic = if (remember { Oido.available() }) ({ fm.clearFocus(); Oido.listen(::manda) }) else null, para = if (Mezclas.busy) ({ Mezclas.cancel() }) else null, cambia = { UiState.mezclaDraft = it }, manda = ::manda)
    })) {
        AnimatedContent(fase to mx, Modifier.fillMaxWidth(), transitionSpec = {
            val ms = Mov.ms(lv, 320); (if (lv < 2) fadeIn(tween(ms)) else fadeIn(tween(ms, ms / 4)) + slideInVertically(tween(ms, ms / 4, CURVA)) { it / 12 }).togetherWith(fadeOut(tween(ms / 2))).using(SizeTransform(false) { _, _ -> tween(ms, easing = CURVA) })
        }, label = "mezcla") { (f, m) -> if (f == 1) Pensando9(sk) else if (f == 2 && m != null) Hecha9(m, sk) else Pregunta9(sk, m, pocas, ::manda) }
    }
}

/** Todavía no se le ha pedido: qué se le puede decir, y unas ideas. */
@Composable
private fun Pregunta9(sk: Skin, ultima: Cerebro.Mix?, pocas: Boolean, manda: (String) -> Unit) {
    val p = sk.pal; val n = remember(UiState.tracks) { Lib.tracks.count { !it.demo } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Titular(if (pocas) "Primero, tus canciones" else "¿Qué quieres oír?", sk)
                T(if (pocas) "Con dos ya te puedo hacer una mezcla. Trae tu música y dime qué te apetece." else "Un ánimo, un rato, un plan, alguien que te guste… Dímelo como quieras y lo busco " + (if (n > 1) "entre tus ${Retrato.miles(n)} canciones." else "entre tus canciones."), 15f * sk.tk, p.muted, Modifier.padding(top = 6.dp), lh = 1.42f)
            }
            BigAvatar(sk, 84f)
        }
        if (pocas) { BotonAj("Traer música", sk, Modifier.padding(top = 18.dp, bottom = (Bar.inset + 10).dp).spot("mezcla-trae"), principal = true, dib = Dib.SUMA) { Ventanas.open("traer") }; return@Column }
        val ideas = remember(Libreta.ver) { Libreta.ideas(6, PARA_PEDIR) }
        HFlow(8.dp, 8.dp, Modifier.padding(top = 18.dp)) {
            for ((i, x) in ideas.withIndex()) Box(Modifier.brota(i, true)) { BotonAj(x, sk, Modifier.spot("mezcla-idea-$i")) { manda(x) } }
            Box(Modifier.brota(ideas.size, true)) { BotonAj("Sorpréndeme", sk, Modifier.spot("mezcla-sorpresa"), dib = Dib.RULETA) { Mezclas.create(surprise = true) } }
        }
        // la última que hizo, por si era esa
        if (ultima != null) Row(Modifier.padding(top = 20.dp).fillMaxWidth().spot("mezcla-ultima").semantics(mergeDescendants = true) { role = Role.Button }.press(.98f, feel = true) { Mezclas.nueva = false }, Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
            Caras(ultima.ids, ultima.name, 280f, sk, Modifier.size(50.dp).clip(sk.r(10f)), 50f)
            Column(Modifier.weight(1f)) { T("La última que te hice", 14f * sk.tk, p.muted, lh = 1.35f); T(ultima.name, 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1) }
            Dibuja(Dib.SIGUE, 20f, p.muted)
        }
    }
}

/** Pensándola: Nova, y qué está buscando. */
@Composable
private fun Pensando9(sk: Skin) {
    val p = sk.pal; val nota = Mezclas.thinkingNote
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 14.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BigAvatar(sk, 104f)
        T("Buscando en tu música…", 20f * sk.tk, p.fg, Modifier.padding(top = 20.dp), family = sk.display, weight = sk.displayBold, lh = 1.25f, ls = -.03f, align = TextAlign.Center)
        if (nota.isNotEmpty()) T(nota, 15f * sk.tk, p.muted, Modifier.padding(top = 6.dp).widthIn(max = 420.dp), lh = 1.42f, maxLines = 4, align = TextAlign.Center)
        Trabajando(p.accent, p.accent2, Modifier.padding(top = 20.dp).size(150.dp, 26.dp))
        BotonAj("Parar", sk, Modifier.padding(top = 20.dp).spot("mezcla-para"), dib = Dib.PARA) { Mezclas.cancel() }
    }
}

/** Hecha: cómo se llama, qué lleva y sus canciones. */
@Composable
private fun Hecha9(mx: Cerebro.Mix, sk: Skin) {
    Ver.mira(); val n = Ver.n; val p = sk.pal; val ts = remember(mx, UiState.tracks) { val por = UiState.tracks.associateBy { it.id }; mx.ids.mapNotNull { id -> por[id] ?: Lib.byId(id)?.let { Player.uiTrack(it) } } }
    val caras = remember(mx, UiState.tracks) { mx.ids.take(4).map { Inicio.cover(Lib.byId(it)) } }; val tono = remember(mx) { Lib.byId(mx.ids.firstOrNull() ?: "")?.let { Momento.phHue(it).toFloat() } ?: 280f }; val ya = remember(mx, n) { Listas.ya(mx.ids) }
    val aqui = UiState.nowId.isNotEmpty() && UiState.nowId in mx.ids && Player.source == "mix"; val suena = aqui && Bar.playing
    LazyColumn(Modifier.fillMaxWidth(), rememberLazyListState(), PaddingValues(bottom = 16.dp)) {
        item("#cara") { Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FundaChica(caras, tono, suena, sk, 104f)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    T(mx.name, 22f * sk.tk, p.fg, family = sk.display, weight = sk.displayBold, lh = 1.15f, ls = -.035f, maxLines = 3)
                    T(Discoteca.dice(ts.size, ts.sumOf { it.dur }), 14.5f * sk.tk, p.muted, Modifier.padding(top = 5.dp), lh = 1.35f)
                }
            }
            mx.request?.let { T("Pediste: «$it»", 15f * sk.tk, p.fg, Modifier.padding(top = 16.dp), weight = FontWeight.SemiBold, lh = 1.4f) }
            if (mx.desc.isNotEmpty()) T(mx.desc, 15f * sk.tk, p.muted, Modifier.padding(top = if (mx.request != null) 4.dp else 16.dp), lh = 1.42f)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
                BotonDib(if (suena) "Pausa" else if (aqui) "Seguir" else "Reproducir", if (suena) Dib.PAUSA else Dib.PLAY, sk, "mezcla-toca", Modifier.weight(1f), true) { if (aqui) Nativo.onUi("toggle", JSONObject()) else Mezclas.play(0) }
                BotonDib("Otra distinta", Dib.VUELVE, sk, "mezcla-otra", Modifier.weight(1f)) { Mezclas.again() }
            }
            BotonAj(if (ya) "En tus listas" else "Guardar en tus listas", sk, Modifier.padding(top = 10.dp, bottom = 10.dp).spot("mezcla-guarda"), activo = !ya, dib = if (ya) Dib.BIEN else Dib.SUMA) { Listas.saveIds(mx.name, mx.ids) }
        } }
        items(ts.size, { "$it:${ts[it].id}" }, { "fila" }) { i -> val t = ts[i]; FilaMusica(sk, t, t.id == UiState.nowId, "mezcla-$i", nota = mx.why[t.id] ?: "") { Mezclas.play(mx.ids.indexOf(t.id)) } }
        if (mx.discover.isNotEmpty()) item("#fuera") { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp)) {
            Titular("Y estas, que aún no tienes", sk, tam = 20f)
            for ((i, d) in mx.discover.withIndex()) { val titulo = d["title"] ?: ""; val quien = d["artist"] ?: ""
                T(titulo, 16f * sk.tk, p.fg, Modifier.padding(top = 16.dp), weight = FontWeight.Bold, lh = 1.3f, maxLines = 2)
                if (quien.isNotEmpty()) T(quien, 14f * sk.tk, p.muted, lh = 1.35f, maxLines = 1)
                (d["why"] ?: "").let { if (it.isNotEmpty()) T(it, 14f * sk.tk, p.faint, Modifier.padding(top = 2.dp), lh = 1.4f) }
                HFlow(8.dp, 8.dp, Modifier.padding(top = 9.dp)) { for (s in listOf("YouTube", "Spotify", "SoundCloud")) BotonAj(s, sk, Modifier.spot("mezcla-fuera-$i-$s")) { Nativo.openExternal(Mezclas.link(s, titulo, quien)) } }
            }
        } }
        (mx.note ?: "").let { if (it.isNotEmpty()) item("#nota") { T(it, 14f * sk.tk, p.faint, Modifier.padding(horizontal = 20.dp).padding(top = 16.dp), lh = 1.42f) } }
    }
}
