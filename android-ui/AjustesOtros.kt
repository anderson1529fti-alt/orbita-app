package __PACKAGE__

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

// ================================================================ Ajustes › Inicio
/** 9.0 · Ajustes › Inicio: su diseño, lo que hay debajo de Nova, las pestañas, lo que se ve y los gestos. */
internal val PANES_INICIO = listOf(PanAj("dis") { PanDis(it) }, PanAj("plato") { PanPlato(it) }, PanAj("tabs") { PanTabs(it) }, PanAj("ve") { PanVe(it) }, PanAj("gestos") { PanGestos(it) })

@Composable
private fun PanDis(sk: Skin) = Recuadro("dis", "Diseño", sk) { _ -> Ver.mira()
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
private fun PanVe(sk: Skin) = Recuadro("ve", "Qué se ve en Inicio", sk) { _ -> Ver.mira()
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
private fun PanGestos(sk: Skin) = Recuadro("gestos", "Gestos y tamaño", sk) { _ -> Ver.mira()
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

// ================================================================ Ajustes › Copia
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

// ================================================================ Ajustes › Permisos
/** 9.0 · Ajustes › Permisos: lo que Órbita puede hacer, lo que tiene fuera de la app, la clave de la IA y la versión. */
internal val PANES_PERMISOS = listOf(PanAj("perm") { PanPerm(it) }, PanAj("fuera") { PanFuera(it) }, PanAj("clave") { PanClave(it) }, PanAj("ver") { PanVer(it) })

internal object PermisosAj {
    /** Lo que falta por permitir para que funcione lo que ya usa. */
    fun falta(): Int { val s = Alarma.st(); return (if (Biblio.devState() == "granted") 0 else 1) + (if (Alarma.cfg().on && s != null && !(s.notif && s.exact && s.fullScreen)) 1 else 0) }
    private var pedidos = false
    /** Android solo deja preguntar por los avisos una o dos veces: si ya se ha pedido, se abre su sitio en los ajustes del móvil. */
    fun pideAvisos() { if (Build.VERSION.SDK_INT >= 33 && !pedidos) { pedidos = true; Alarma.checkPerms(true) } else Alarma.openSettings("notif") }
    /** Android 8 o más: la pantalla de inicio pregunta dónde lo pones. Devuelve si ha podido. */
    fun ponWidget(): Boolean {
        val a = Nativo.act ?: return false; if (Build.VERSION.SDK_INT < 26) return false
        return try { val m = AppWidgetManager.getInstance(a); m != null && m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(a, a.packageName + ".OrbitaWidget"), null, null) } catch (t: Throwable) { false }
    }
    fun ajustesDeVoz() { val a = Nativo.act ?: return; try { a.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (t: Throwable) { Nativo.toast("Busca «texto a voz» en los ajustes del móvil.", 3600) } }
}

// ================================================================ los permisos
@Composable
private fun Vale(sk: Skin) = Pastillita("Sí", sk)
@Composable
private fun PanPerm(sk: Skin) = Recuadro("perm", "Permisos", sk) { n ->
    val v = Alarma.ver; val musica = Biblio.devState(); val micro = Ajustes.micState(); val av = remember(n, v) { Alarma.st() }; var abierto by remember { mutableStateOf("") }
    fun abre(k: String) { abierto = if (abierto == k) "" else k }
    RenglonAj(Dib.MUSICA, "Tu música", if (musica == "denied") "Bloqueado: se permite en los ajustes del móvil" else "Solo lee tus canciones", sk, ancla = "perm.musica", primero = true) {
        when (musica) { "granted" -> Vale(sk); "denied" -> BotonAj("Abrir", sk) { Alarma.openSettings("app") }; else -> BotonAj("Permitir", sk, principal = true, justo = true) { Biblio.connect() } }
    }
    RenglonAj(Dib.MIC, "Micrófono", if (micro == "denied") "Bloqueado: se permite en los ajustes del móvil" else "Para hablarle a ${Nova.name()} y el karaoke", sk, ancla = "perm.micro") {
        when (micro) { "granted" -> Vale(sk); "denied" -> BotonAj("Abrir", sk) { Alarma.openSettings("app") }; else -> BotonAj("Permitir", sk, justo = true) { Ajustes.askMic() } }
    }
    val sinAviso = av != null && !av.notif; val sinHora = av != null && !av.exact; val sinPantalla = av != null && !av.fullScreen
    RenglonAj(Dib.RELOJ, "Avisos y alarmas", when { sinAviso -> "Sin ellos, el despertador no se ve con el móvil bloqueado"; sinHora -> "Falta dejar que suene a su hora exacta"; sinPantalla -> "Falta que se vea entero con el móvil bloqueado"; else -> "Para el despertador y los controles" }, sk, ancla = "perm.avisos") {
        if (sinAviso || sinHora || sinPantalla) BotonAj("Permitir", sk, justo = true) { if (sinAviso) PermisosAj.pideAvisos() else Alarma.openSettings(if (sinHora) "exact" else "fullscreen") } else Vale(sk)
    }
    RenglonAbre(Dib.APP, "Pantalla de bloqueo", "La canción, con sus botones", sk, abierto == "bloqueo", { abre("bloqueo") }, ancla = "perm.bloqueo", derecha = { if (sinAviso) BotonAj("Permitir", sk, justo = true) { PermisosAj.pideAvisos() } else Vale(sk) }) {
        Parrafo("Si la música se corta al bloquear el móvil, quita el ahorro de batería a Órbita: en los ajustes del móvil, en Aplicaciones, Órbita, Batería, elige «Sin restricciones».", sk)
        BotonAj("Abrir los ajustes de Órbita en el móvil", sk, Modifier.fillMaxWidth().padding(top = 12.dp), justo = true) { Alarma.openSettings("app") }
    }
}

// ================================================================ fuera de la app
@Composable
private fun PanFuera(sk: Skin) = Recuadro("fuera", "Fuera de Órbita", sk) { _ -> Ver.mira()
    var abierto by remember { mutableStateOf("") }; var sinWidget by remember { mutableStateOf(false) }
    fun abre(k: String) { abierto = if (abierto == k) "" else k }
    RenglonAbre(Dib.CASA, "Widget", "Lo que suena, en la pantalla de inicio del móvil", sk, abierto == "widget", { abre("widget") }, ancla = "fuera.widget", primero = true, derecha = { BotonAj("Poner", sk) { if (!PermisosAj.ponWidget()) { sinWidget = true; abierto = "widget" } } }) {
        Parrafo((if (sinWidget) "Tu pantalla de inicio no deja ponerlo desde aquí. " else "También puedes ponerlo a mano. ") + "Mantén pulsado un hueco libre de la pantalla de inicio, toca Widgets y busca Órbita.", sk)
    }
    RenglonAbre(Dib.COPIA, "Compartir con Órbita", "Canciones y enlaces, desde otras apps", sk, abierto == "comparte", { abre("comparte") }, ancla = "fuera.comparte") {
        Parrafo("En YouTube, en WhatsApp o en tus archivos, toca Compartir y elige Órbita: la canción se guarda aquí, y el enlace se abre aquí.", sk)
    }
    RenglonAbre(Dib.CHARLA, "Voz del móvil", if (Voz.loaded()) "La usa ${Nova.name()} si no tiene una voz propia" else "Tu móvil no tiene ninguna lista", sk, abierto == "voz", { abre("voz") }, ancla = "fuera.voz", derecha = { if (Voz.loaded()) Vale(sk) else BotonAj("Abrir", sk) { PermisosAj.ajustesDeVoz() } }) {
        Parrafo("Es la que lee en voz alta en todo el móvil. En sus ajustes puedes elegir otro motor o bajar más voces en español.", sk)
        BotonAj("Abrir los ajustes de voz del móvil", sk, Modifier.fillMaxWidth().padding(top = 12.dp), justo = true) { PermisosAj.ajustesDeVoz() }
    }
}

// ================================================================ la clave de la IA y la versión
@Composable
private fun PanClave(sk: Skin) = Recuadro("clave", "Clave de la IA", sk) { _ -> Ver.mira()
    val hay = Ia.key().isNotEmpty(); var vez by remember { mutableIntStateOf(0) }
    Parrafo("Es opcional. Sin ella todo funciona, pero ${Nova.name()} conversa con frases más sencillas.", sk)
    // (al guardarla, el campo se queda vacío: la clave no se vuelve a enseñar)
    key(vez) { CampoAj("", if (hay) "Guardada. Pega otra para cambiarla" else "Pega aquí tu clave", sk, Modifier.padding(top = 14.dp), ancla = "clave.campo", max = 400, clave = true, vacioVale = false) { if (Ajustes.setKey(it)) vez++ } }
    Parrafo("Se crea en console.anthropic.com y cada respuesta gasta saldo de tu cuenta. Se queda en este móvil y no va en las copias.", sk, Modifier.padding(top = 12.dp))
    Pliega(hay) { BotonSeguro("Quitar la clave", sk, Modifier.fillMaxWidth().padding(top = 12.dp)) { Prefs.set("apiKey", ""); Ver.bump(); Inicio.mark(); Nativo.toast("Clave quitada") } }
}

@Composable
private fun PanVer(sk: Skin) {
    val u = Ajustes.update
    Recuadro("ver", "Órbita ${Ajustes.version()}", sk, derecha = { if (u == null) Pastillita("Al día", sk) }) { _ -> Ver.mira()
        if (u != null) Column {
            Parrafo("Ya puedes instalar la ${u.version}. " + u.notes.ifEmpty { "Se instala encima: tus canciones y tus ajustes se quedan como están." }, sk, Modifier.padding(bottom = 14.dp))
            BotonAj("Descargar la ${u.version}", sk, Modifier.fillMaxWidth().padding(bottom = 9.dp), principal = true) { Nativo.openExternal(u.url) }
        }
        BotonAj("Buscar actualización", sk, Modifier.fillMaxWidth(), ancla = "ver.busca") { Ajustes.checkUpdate(true) }
        ParDeBotones(Modifier.padding(top = 9.dp)) { m ->
            BotonAj("Qué hay de nuevo", sk, m, ancla = "ver.nuevo", justo = true) { Novedades.otraVez() }
            BotonAj("Ver la bienvenida", sk, m, ancla = "ver.bienvenida", justo = true) { Bienvenida.open(true) }
        }
        BotonAj("Copiar diagnóstico", sk, Modifier.fillMaxWidth().padding(top = 9.dp), ancla = "ver.diagnostico") { Ajustes.copyDiag() }
        Parrafo(Ajustes.versionLine(), sk, Modifier.padding(top = 14.dp), centro = true)
    }
}
