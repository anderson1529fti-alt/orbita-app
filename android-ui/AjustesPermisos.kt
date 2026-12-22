package __PACKAGE__

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
private fun PanFuera(sk: Skin) = Recuadro("fuera", "Fuera de Órbita", sk) { _ ->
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
private fun PanClave(sk: Skin) = Recuadro("clave", "Clave de la IA", sk) { _ ->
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
    Recuadro("ver", "Órbita ${Ajustes.version()}", sk, derecha = { if (u == null) Pastillita("Al día", sk) }) { _ ->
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
