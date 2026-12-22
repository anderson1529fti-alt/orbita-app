package __PACKAGE__

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

/** 9.0 · Ajustes › Copia: la copia de seguridad y lo que ocupa cada cosa. */
internal val PANES_COPIA = listOf(PanAj("hacer") { PanHacer(it) }, PanAj("pesa") { PanPesa(it) })

internal object CopiaAj {
    private fun dias(): Int? { val t = Prefs.num("lastBackup", 0.0).toLong(); return if (t <= 0) null else (Recap.dayIdx(System.currentTimeMillis()) - Recap.dayIdx(t)).toInt().coerceAtLeast(0) }
    private fun hace(d: Int): String = when { d < 45 -> "hace $d días"; d < 365 -> "hace ${Math.round(d / 30.4)} meses"; d < 548 -> "hace un año"; else -> "hace ${Math.round(d / 365.0)} años" }
    /** Para la tarjeta: «Copia hecha hoy», «Copia hace 3 días». */
    fun hace(): String = when (val d = dias()) { null -> "Sin copia todavía"; 0 -> "Copia hecha hoy"; 1 -> "Copia hecha ayer"; else -> "Copia ${hace(d)}" }
    /** Para el apartado. */
    fun ultima(): String = when (val d = dias()) { null -> "Aún no has hecho ninguna."; 0 -> "La última, hoy."; 1 -> "La última, ayer."; else -> "La última, ${hace(d)}." }
}

@Composable
private fun PanHacer(sk: Skin) = Recuadro("hacer", "Copia de seguridad", sk) { n ->
    // (mientras se hace, el botón lo dice; al acabar, «Hecha» un momento)
    val haciendo = Copia.busy; var mia by remember { mutableStateOf(false) }; var hecha by remember { mutableStateOf(false) }
    LaunchedEffect(haciendo) { if (!haciendo && mia) { mia = false; if (Copia.info.optBoolean("hecha")) { hecha = true; delay(1600); hecha = false } } }
    val (cuantos, bytes) = remember(n) { Copia.remixesInfo() }
    Parrafo(CopiaAj.ultima(), sk, color = sk.pal.fg)
    Parrafo("Guarda tus listas, tus me gusta, tus remixes y lo que ${Nova.name()} sabe de ti." + (if (cuantos > 0) " Con ${if (cuantos == 1) "tu remix" else "tus $cuantos remixes"}, ocupa unos ${Peso.texto(bytes)}." else ""), sk, Modifier.padding(top = 6.dp, bottom = 14.dp))
    ParDeBotones { m ->
        BotonAj(if (hecha) "Hecha" else if (haciendo && mia) "Guardando…" else "Hacer copia", sk, m, principal = true, activo = !haciendo, ancla = "hacer.copia", dib = if (hecha) Dib.BIEN else null, justo = true) { mia = true; Copia.export() }
        BotonAj("Restaurar", sk, m, activo = !haciendo, ancla = "hacer.restaura", justo = true) { Copia.pickAndRestore() }
    }
    Parrafo("La copia se queda en Descargas, en la carpeta Orbita. Las canciones del móvil no van dentro: en otro móvil se reconocen por su título y su artista.", sk, Modifier.padding(top = 14.dp))
}

@Composable
private fun PanPesa(sk: Skin) = Recuadro("pesa", "Lo que ocupa Órbita", sk) { n ->
    val l = Peso.partes; val libre = remember(n, l) { Ajustes.storage().second }; LaunchedEffect(Unit) { Peso.mide() }
    if (l.isEmpty()) Parrafo("Contando…", sk) else Column(Modifier.ancla("pesa.lista")) {
        RayaPeso(l, sk)
        AjustesMapa.PESO.forEachIndexed { i, nombre ->
            val b = l.getOrElse(i) { 0L }
            Pliega(b > 0) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                    val c = Peso.tinte(i, sk.pal); Spacer(Modifier.size(12.dp).drawBehind { drawRoundRect(c, cornerRadius = CornerRadius(4 * density)) })
                    T(nombre, 15f * sk.tk, sk.pal.fg, Modifier.weight(1f), weight = FontWeight.SemiBold, lh = 1.25f)
                    T(Peso.texto(b), 13.5f * sk.tk, sk.pal.muted, family = Mono, weight = FontWeight.SemiBold, ls = -.02f, maxLines = 1)
                    // (solo se vacía lo que vuelve solo; lo tuyo no se toca)
                    if (i == Peso.PORTADAS && Peso.sobra.first >= Peso.POCO) BotonAj("Vaciar", sk, ancla = "pesa.vacia") { vacia(false) }
                    if (i == Peso.KARAOKE && Peso.sobra.second >= Peso.POCO) BotonAj("Vaciar", sk) { vacia(true) }
                }
            }
        }
        if (libre > 0) Parrafo("Quedan ${Peso.texto(libre)} libres en el móvil.", sk, Modifier.padding(top = 8.dp))
        if ((l.getOrNull(Peso.TRAIDAS) ?: 0L) > 0) Parrafo("Las canciones traídas a Órbita solo se pierden si desinstalas la app o borras sus datos.", sk, Modifier.padding(top = 8.dp))
    }
}
private fun vacia(karaoke: Boolean) {
    val b = if (karaoke) Peso.sobra.second else Peso.sobra.first; Peso.vacia(karaoke)
    Nativo.toast("${Peso.texto(b)} libres. " + (if (karaoke) "La voz se vuelve a separar cuando cantes." else "Se vuelven a bajar cuando hagan falta."), 3600)
}
/** Cada parte, un trozo de la raya: al vaciar algo, el suyo encoge y los demás se reparten el sitio. */
@Composable
private fun RayaPeso(l: List<Long>, sk: Skin) {
    val p = sk.pal; val ro = LocalEsquina.current; val t = max(1L, l.sum()).toFloat(); val ms = Mov.ms(Mov.nivel(), 600); val x = l.map { animateFloatAsState(it / t, tween(ms, easing = CURVA), label = "peso") }
    Spacer(Modifier.padding(top = 2.dp, bottom = 6.dp).fillMaxWidth().height(16.dp).drawBehind {
        val hueco = 3 * density; val minimo = 5 * density; val suma = x.sumOf { it.value.toDouble() }.toFloat(); if (suma <= 0f) return@drawBehind
        // (lo que casi no ocupa se ve, pero no quita sitio: entra y sale poco a poco)
        val hay = FloatArray(x.size) { min(1f, x[it].value / .004f) }; val sitio = size.width - hay.sum() * (minimo + hueco) + hueco; var a = 0f; val r = CornerRadius(5 * ro() * density)
        for (i in x.indices) { if (hay[i] <= 0f) continue; val w = hay[i] * minimo + sitio * x[i].value / suma; drawRoundRect(Peso.tinte(i, p), Offset(a, 0f), Size(w, size.height), r); a += w + hay[i] * hueco }
    })
}
