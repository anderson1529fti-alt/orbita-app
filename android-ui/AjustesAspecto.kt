package __PACKAGE__

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

/** 9.0 · Ajustes › Aspecto: el tema, el color, la forma y la letra, cuánto se mueve todo y el reproductor. */
internal val PANES_ASPECTO = listOf(PanAj("tema") { PanTema(it) }, PanAj("color") { PanColor(it) }, PanAj("forma") { PanForma(it) }, PanAj("mueve") { PanMueve(it) }, PanAj("repro") { PanRepro(it) })

// ================================================================ el tema
@Composable
private fun PanTema(sk: Skin) = Recuadro("tema", "Tema", sk) { n ->
    val margen = if (LocalEstrecho.current) 14f else 18f; val cur = Estilos.cur(); val mio = Estilos.mine().firstOrNull { Json.s(it["id"]) == cur }?.let { Json.s(it["name"]) }
    Temas(sk, n, 2, margen, Modifier.sangra(margen.dp).ancla("tema.lista"))
    // (al cambiar algo a mano ya no es ninguno de la lista: se le pone nombre y se guarda con los demás)
    Pliega(cur.isEmpty()) {
        Column(Modifier.padding(top = 14.dp)) { Parrafo("Este aspecto es tuyo. Ponle un nombre y lo tendrás aquí con los demás.", sk, Modifier.padding(bottom = 10.dp)); CampoAj("", "Nombre de tu tema", sk, ancla = "tema.guarda", max = 30, vacioVale = false) { Estilos.save(it) } }
    }
    Pliega(mio != null) { BotonAj(if (Estilos.armed == cur) "Toca otra vez para borrarlo" else "Borrar «${mio ?: ""}»", sk, Modifier.padding(top = 14.dp).fillMaxWidth(), dib = Dib.QUITA) { Estilos.delMine(cur) } }
}

// ================================================================ el color
/** «El tuyo»: el color que se hace a mano. Se recuerda aunque luego se elija otro. */
private object ElTuyo {
    fun es(): Boolean = when (Prefs.str("theme", "auto")) { "custom" -> true; "tema" -> Estilos.LIST.none { it.id == Estilos.cur() }; else -> false }
    fun pon() {
        if (es()) return
        Prefs.set("tmHue", Prefs.num("customHue", 200.0)); Prefs.set("tmSat", Prefs.num("customSat", .9)); Prefs.set("tmD2", Prefs.num("customD2", -45.0)); Prefs.set("tmTint", Prefs.num("customTint", -1.0))
        Prefs.set("theme", "tema"); Estilos.touched(); Nativo.look(); Nativo.bgSync(); Ver.bump(); Inicio.mark()
    }
    fun guarda() { if (Prefs.str("theme", "auto") != "tema") return; for ((a, b) in listOf("tmHue" to "customHue", "tmSat" to "customSat", "tmD2" to "customD2", "tmTint" to "customTint")) Prefs.set(b, Prefs.num(a, 0.0)) }
}
@Composable
private fun PanColor(sk: Skin) = Recuadro("color", "Color", sk) { _ -> Ver.mira()
    val th = Prefs.str("theme", "auto"); val tuyo = ElTuyo.es(); val oye = Player.oye()
    val l = AjustesMapa.COLOR.map { (id, n) -> Redondel(id, n) { m -> UnColor(id, oye, sk, m) } }
    Redondeles(l, if (tuyo) "custom" else th, sk, "Color", ancla = "color.lista") { if (it == "custom") ElTuyo.pon() else Ajustes.setTheme(it) }
    Pliega(tuyo) {
        val h = Estilos.hue(); val s = Estilos.sat(); val h2 = Estilos.hue2(); fun fin() { Estilos.setColor(done = true); ElTuyo.guarda() }
        Column(Modifier.padding(horizontal = 1.dp)) {
            Barra("Color", "", h, 0f, 360f, 1f, sk, ancla = "color.tuyo", arco = true, suelta = { fin() }) { Estilos.setColor(h = it) }
            Barra("Segundo color", "", h2, 0f, 360f, 1f, sk, arco = true, suelta = { fin() }) { Estilos.setColor(h2 = it) }
            Barra("Intensidad", "${(s * 100).roundToInt()} %", s, 0f, 1f, .01f, sk, suelta = { fin() }) { Estilos.setColor(s = it) }
            Rotulo("Fondos y textos", sk); Tira(AjustesMapa.TINTE, Estilos.tint(), sk, "Fondos y textos") { Estilos.setTint(it); ElTuyo.guarda() }
        }
    }
    Rotulo("Modo", sk); Tira(AjustesMapa.MODO, Prefs.str("lkMode", "oscuro"), sk, "Modo", ancla = "color.modo") { Estilos.mode(it) }
}
@Composable
private fun UnColor(id: String, oye: Track?, sk: Skin, m: Modifier) {
    if (id == "cover" && oye != null) { HCover(Inicio.cover(oye), sk, m.clip(CircleShape), 18f, 48); return }
    val t = Momento.THEMES.firstOrNull { it.id == id }
    Spacer(m.redondel { s ->
        when (id) {
            "auto" -> cssLinear(90f, s, 0f to Color(0xFF5B6CFF), .28f to Color(0xFFFF9A3D), .46f to Color(0xFFFFC53D), .66f to Color(0xFFFF5A45), 1f to Color(0xFFB03DFF))
            // (el giro empieza a la derecha; así el rojo queda arriba)
            "custom" -> Brush.sweepGradient(0f to Color(0xFFA6EC4C), .0833f to Color(0xFF4DFF5A), .25f to Color(0xFF3FE0FF), .4167f to Color(0xFF4A5DFF), .5833f to Color(0xFFFF4DEA), .75f to Color(0xFFFF4040), .9167f to Color(0xFFFFD83D), 1f to Color(0xFFA6EC4C), center = Offset(s.width / 2, s.height / 2))
            "cover" -> cssLinear(135f, s, 0f to sk.pal.accent, 1f to sk.pal.accent2)
            else -> { val h = (t?.hue ?: 0.0).toFloat(); val q = (t?.sat ?: 1.0).toFloat(); cssLinear(135f, s, 0f to hsl(h, q * .96f, .64f), 1f to hsl(h - 45f, q * .92f, .6f)) }
        }
    })
}

// ================================================================ la forma y la letra
@Composable
private fun PanForma(sk: Skin) = Recuadro("forma", "Forma y letra", sk) { _ -> Ver.mira()
    val p = sk.pal; val gl = Prefs.num("lkGlow", 1.0).toFloat(); val glass = Prefs.bool("lkGlass", false)
    Rotulo("Esquinas", sk, primero = true)
    Dibujitos(AjustesMapa.ESQUINAS.map { (id, n) -> Opcion9(id, n) { Esquina(when (id) { "suave" -> 9f; "recto" -> 1f; else -> 18f }, p.accent) } }, Prefs.str("lkRound", "redondo"), sk, "Esquinas", ancla = "forma.esquinas") { Ajustes.setLook("lkRound", it) }
    Rotulo("Letra de los títulos", sk)
    Dibujitos(AjustesMapa.LETRA.map { (id, n) -> Opcion9(id, n) { val (f, w) = when (id) { "limpia" -> Body to FontWeight.ExtraBold; "retro" -> Mono to FontWeight.SemiBold; else -> Display to FontWeight.Black }; T("Aa", 25f, p.fg, family = f, weight = w, lh = 1.12f, ls = -.04f, maxLines = 1) } },
        Prefs.str("lkTitles", "orbita"), sk, "Letra de los títulos", ancla = "forma.titulos") { Ajustes.setLook("lkTitles", it) }
    Rotulo("Tamaño del texto", sk); Tira(AjustesMapa.TEXTO, Prefs.str("lkText", "m"), sk, "Tamaño del texto", ancla = "forma.texto") { Ajustes.setLook("lkText", it) }
    Rotulo("Fondo", sk); Tira(AjustesMapa.FONDO, Prefs.str("lkBg", "aurora"), sk, "Fondo", ancla = "forma.fondo") { Ajustes.setLook("lkBg", it) }
    Barra("Brillo de los efectos", "${(gl * 100).roundToInt()} %", gl, 0f, 1.6f, .05f, sk, Modifier.padding(top = 4.dp), ancla = "forma.brillo", suelta = { Inicio.mark() }) { Prefs.set("lkGlow", (it * 100).roundToInt() / 100.0); Estilos.touched(); Nativo.look(); Ver.bump() }
    Tecla("Recuadros de cristal", glass, sk, Modifier.padding(top = 12.dp), "Dejan ver el fondo a través de ellos.", ancla = "forma.cristal") { Estilos.setGlass(!glass) }
}
/** Una esquina dibujada, con lo redonda que queda. */
@Composable
private fun Esquina(radio: Float, c: Color) = Canvas(Modifier.size(32.dp, 28.dp)) {
    val g = 3 * density; val r = radio * density; val m = g / 2; val a = Path().apply { moveTo(m, size.height); lineTo(m, r + m); arcTo(Rect(Offset(m, m), Size(2 * r, 2 * r)), 180f, 90f, false); lineTo(size.width, m) }; drawPath(a, c, style = Stroke(g))
}

// ================================================================ el movimiento
@Composable
private fun PanMueve(sk: Skin) = Recuadro("mueve", "Movimiento", sk) { _ -> Ver.mira()
    val luces = Prefs.bool("lights", true); val vibra = Prefs.bool("haptics", true)
    Rotulo("Animaciones", sk, primero = true); Tira(Uso.ANIM, Uso.anim(), sk, "Animaciones", ancla = "mueve.anim") { Uso.setAnim(it); EntranOtraVez.intValue++ }
    Parrafo(when (Uso.anim()) { "lite" -> "Todo quieto y sin luces. Va mejor en móviles lentos y gasta menos batería."; "soft" -> "Se mueve lo que tocas, pero nada late con la música."; "intense" -> "Todo se mueve más, con partículas y ondas en el fondo."; else -> "Lo que tocas se mueve y las luces laten con la música." }, sk, Modifier.padding(top = 10.dp))
    // (solo si el móvil tiene quitadas sus animaciones: Órbita las respeta, menos si se le pide que no)
    if (Escala.sistema() == 0f) Tecla("Animar aunque el móvil no anime", Escala.siempre, sk, Modifier.padding(top = 12.dp), "Tu móvil tiene quitadas sus animaciones, y sin esto Órbita tampoco se mueve.", ancla = "mueve.sistema") {
        val on = !Escala.siempre; Ajustes.set("animSys", on); Nativo.toast(if (on) "Órbita se anima aunque el móvil no anime" else "Órbita no se mueve, como el resto del móvil")
    }
    Pares(Modifier.padding(top = 12.dp)) {
        Tecla("Luces con la música", luces, sk, ancla = "mueve.luces") { Ajustes.set("lights", !luces) }
        Tecla("Vibración al tocar", vibra, sk, ancla = "mueve.vibra") { Ajustes.set("haptics", !vibra); if (!vibra) Nativo.haptic(longArrayOf(0, 12)) }
    }
    Rotulo("Animación al abrir", sk); Fichas(Entradas.OPCIONES, Entradas.elegida(), sk, "Animación al abrir", ancla = "mueve.abrir", lado = true) { Entradas.elige(it) }
}

// ================================================================ el reproductor
@Composable
private fun PanRepro(sk: Skin) = Recuadro("repro", "Reproductor", sk, derecha = { if (Player.oye() != null) BotonAj("Verlo", sk) { Ventanas.open("np") } }) { _ -> Ver.mira()
    Dibujitos(AjustesMapa.REPRO.map { (id, n) -> Opcion9(id, n) { Box(Modifier.fillMaxWidth(min(1f, .82f))) { Movilito(id, sk, Modifier.fillMaxWidth().aspectRatio(56f / 104f)) } } }, Diseno.np, sk, "Diseño del reproductor", ancla = "repro.diseno") { Diseno.setNp(it) }
    Rotulo("Al cambiar de canción", sk); Tira(Diseno.PASO, Diseno.paso, sk, "Al cambiar de canción", ancla = "repro.paso") { Diseno.setPaso(it) }
    Rotulo("Qué se ve", sk); Pares(Modifier.ancla("repro.ve")) { for ((k, t) in Uso.INFO) { val on = Uso.info(k); Tecla(t, on, sk) { Uso.setInfo(k, !on) } } }
}
