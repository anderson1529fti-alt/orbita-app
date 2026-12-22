package __PACKAGE__

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.max

/** 9.0 · Ajustes › Inicio: su diseño, lo que hay debajo de Nova, las pestañas, lo que se ve y los gestos. */
internal val PANES_INICIO = listOf(PanAj("dis") { PanDis(it) }, PanAj("plato") { PanPlato(it) }, PanAj("tabs") { PanTabs(it) }, PanAj("ve") { PanVe(it) }, PanAj("gestos") { PanGestos(it) })

@Composable
private fun PanDis(sk: Skin) = Recuadro("dis", "Diseño", sk) { _ ->
    Dibujitos(AjustesMapa.INICIO.map { (id, n) -> Opcion9(id, n) { Movilito(id, sk, Modifier.size(52.dp, 97.dp)) } }, Diseno.home, sk, "Diseño de Inicio", ancla = "dis.diseno") { Diseno.setHome(it) }
}

@Composable
private fun PanPlato(sk: Skin) = Recuadro("plato", "Debajo de Nova", sk) { n ->
    // (la portada: la de lo que suena, o la de una de tus canciones)
    val oye = Player.oye(); val t = remember(oye?.id, n) { oye ?: Biblio.visible().let { l -> l.firstOrNull { Lib.coverFile(it) != null } ?: l.firstOrNull() } }
    Redondeles(Plato.MODOS.map { (id, nombre) -> Redondel(id, nombre) { m -> if (id == "portada") HCover(Inicio.cover(t), sk, m.clip(CircleShape), 18f, 48) else Box(m) { MuestraPlato(id, sk.pal, 48f) } } }, Plato.modo(), sk, "Debajo de Nova", ancla = "plato.cual") { Plato.pon(it) }
}

// ================================================================ las pestañas: se ordenan y se esconden
private const val ALTO_TAB = 58
@Composable
private fun PanTabs(sk: Skin) = Recuadro("tabs", "Pestañas", sk) { n ->
    val orden = remember(n) { Uso.tabOrder() }; val fuera = remember(n) { Uso.tabHidden() }; var mueve by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().ancla("tabs.lista")) {
        orden.forEachIndexed { i, id ->
            val tab = TABS.find { it.id == id } ?: return@forEachIndexed
            key(id) { FilaTab(tab, i, orden.size, id !in fuera, mueve == id, sk) { d -> mueve = id; Uso.moveTab(id, d) } }
        }
    }
}
/** Una pestaña: se ve o no, y sube o baja (se desliza a su sitio nuevo; la que se mueve pasa por encima). */
@Composable
private fun FilaTab(tab: Pestana, i: Int, cuantas: Int, ve: Boolean, encima: Boolean, sk: Skin, mueve: (Int) -> Unit) {
    val p = sk.pal; val pos = remember { Animatable(i.toFloat()) }; LaunchedEffect(i) { if (Mov.nivel() == 0) pos.snapTo(i.toFloat()) else pos.animateTo(i.toFloat(), tween(Mov.ms(Mov.nivel(), 280), easing = CURVA)) }
    val x = animateFloatAsState(if (ve) 1f else 0f, tween(Mov.ms(Mov.nivel(), 220)), label = "ve")
    Row(Modifier.zIndex(if (encima) 1f else 0f).fillMaxWidth().height(ALTO_TAB.dp).graphicsLayer { translationY = (pos.value - i) * size.height }.drawBehind { if (i > 0) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).graphicsLayer { alpha = .5f + .5f * x.value }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Dibuja(tab.dib, 23f, p.accent); T(tab.nombre, 15.5f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.Bold, maxLines = 1)
        }
        if (tab.id == "inicio") T("Siempre", 13.5f * sk.tk, p.muted, weight = FontWeight.SemiBold, maxLines = 1) else Palanca(ve, sk, "Ver ${tab.nombre}") { Uso.showTab(tab.id, !ve) }
        Row { Flecha(true, "Subir ${tab.nombre}", i > 0, p) { mueve(-1) }; Flecha(false, "Bajar ${tab.nombre}", i < cuantas - 1, p) { mueve(1) } }
    }
}
@Composable
private fun Flecha(sube: Boolean, dice: String, activa: Boolean, p: Pal, toca: () -> Unit) =
    Box(Modifier.size(38.dp, 44.dp).semantics { contentDescription = dice; role = Role.Button }.press(.82f, activa, onClick = toca).graphicsLayer { alpha = if (activa) 1f else .25f }, contentAlignment = Alignment.Center) { Dibuja(if (sube) Dib.SUBE else Dib.BAJAR, 21f, p.fg) }

// ================================================================ lo que se ve
@Composable
private fun PanVe(sk: Skin) = Recuadro("ve", "Qué se ve en Inicio", sk) { _ ->
    val descubre = Prefs.bool("recOn", true)
    fun cambia(k: String, de: Boolean) { Ajustes.set(k, !Prefs.bool(k, de)); Inicio.mark() }
    Pares(Modifier.ancla("ve.que")) {
        Tecla("Para ti hoy", Prefs.bool("lkForYou", true), sk) { cambia("lkForYou", true) }
        Tecla("Propuestas de ${Nova.name()}", Prefs.bool("recNova", true), sk) { cambia("recNova", true) }
        Tecla("Descubre canciones", descubre, sk) { cambia("recOn", true); if (!descubre) Recos.refresh(false) }
        Tecla("Cinta de titulares", Prefs.bool("lkTicker", false), sk) { cambia("lkTicker", false) }
    }
    Pliega(descubre) { Parrafo("Descubre busca en Deezer artistas parecidos a los tuyos y te pone 30 segundos de cada canción. Del móvil solo salen los nombres de los artistas.", sk, Modifier.padding(top = 12.dp)) }
    Rotulo("Órbita se abre en", sk)
    Tira(AjustesMapa.SE_ABRE, Prefs.str("startView", "inicio"), sk, "Órbita se abre en", ancla = "ve.abre") { Ajustes.setLook("startView", it) }
}

@Composable
private fun PanGestos(sk: Skin) = Recuadro("gestos", "Gestos y tamaño", sk) { _ ->
    val lados = Uso.lados == "cambiar"; val arriba = Uso.arriba == "abrir"; val abajo = Uso.abajo == "cerrar"
    Pares(una = true) {
        Tecla("Deslizar para cambiar de canción", lados, sk, ancla = "gestos.lados") { Uso.setGesto("gLados", if (lados) "nada" else "cambiar") }
        Tecla("Subir la barra para abrir el reproductor", arriba, sk, ancla = "gestos.arriba") { Uso.setGesto("gArriba", if (arriba) "nada" else "abrir") }
        Tecla("Bajar el reproductor para cerrarlo", abajo, sk, ancla = "gestos.abajo") { Uso.setGesto("gAbajo", if (abajo) "nada" else "cerrar") }
    }
    Rotulo("Dos toques en la portada", sk)
    Tira(Uso.GESTOS.getValue("gDoble"), Uso.doble, sk, "Dos toques en la portada", ancla = "gestos.doble") { Uso.setGesto("gDoble", it) }
    Rotulo("Botones", sk)
    Tira(AjustesMapa.BOTONES, if (Uso.big) "grande" else "normal", sk, "Tamaño de los botones", ancla = "gestos.tam") { Uso.setBig(it == "grande") }
    Rotulo("Con el móvil tumbado", sk)
    Tira(AjustesMapa.TUMBADO, if (Uso.dosCol) "dos" else "una", sk, "Con el móvil tumbado", ancla = "gestos.ancho") { Uso.setDosCol(it == "dos") }
}
