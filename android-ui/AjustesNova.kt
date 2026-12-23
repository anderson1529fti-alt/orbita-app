package __PACKAGE__

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 9.0 · Ajustes › Nova: arriba, ella, viva; debajo, cómo es, cuándo presenta, su voz y lo que sabe. Lo que se le cambia lo
 * cuenta ella misma, con su gesto y, si habla en voz alta, con su voz.
 */
internal val PANES_NOVA = listOf(PanAj("viva") { LaEscena(it) }, PanAj("como") { PanComo(it) }, PanAj("habla") { PanHabla(it) }, PanAj("voz") { PanVoz(it) }, PanAj("sabe") { PanSabe(it) })

/** Lo que dice en sus Ajustes: sale debajo de ella (lo que decía en Inicio se queda como estaba). */
private object EnEscena {
    var frase by mutableStateOf(""); private set
    private fun letras(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()
    fun di(t: String, alto: Boolean = false, gesto: Gesto = Gesto.NADA, cara: Cara? = null) {
        frase = t
        if (gesto != Gesto.NADA || cara != null) Mascota.pide { n -> if (gesto != Gesto.NADA) n.haz(gesto); if (cara != null) n.pon(cara, 3.4f) }
        if (alto) Voz.speak(t) else Mascota.hablaHasta = SystemClock.uptimeMillis() + t.split(' ').size * 250L + 300L
    }
    /** Lo que dice en voz alta mientras se la ve (una prueba de voz, una canción que presenta) también sale aquí. */
    fun oye(t: String) { if (t.isNotEmpty() && letras(t) != letras(frase)) frase = t }
    fun calla() { frase = "" }
}
/** Cómo habla con cada carácter: una frase suya, con su gesto y su cara. */
private fun presentate(id: String, alto: Boolean) = when (id) {
    "energica" -> EnEscena.di("¡Arriba esos brazos, que empieza lo bueno!", alto, Gesto.CELEBRA, Cara.EXTASIS)
    "tranquila" -> EnEscena.di("Baja la luz, respira. Yo me encargo de la música.", alto, Gesto.MAREA, Cara.SUENO)
    "graciosa" -> EnEscena.di("Esta canción es tan buena que hasta tu vecino la va a pedir.", alto, Gesto.COSQUILLAS, Cara.RISA)
    "breve" -> EnEscena.di((Player.oye() ?: Biblio.visible().firstOrNull())?.let { Cerebro.nameOf(it).trimEnd('.') + "." } ?: "Pide y pongo.", alto, Gesto.ASIENTE, Cara.COOL)
    else -> EnEscena.di("¡Hola! Te he guardado una que te va a gustar.", alto, Gesto.SALUDA, Cara.FELIZ)
}

// ================================================================ ella
private const val ESCENA = 186
@Composable
private fun LaEscena(sk: Skin) {
    val n = Ver.n; val mascota = remember(n) { Mascota.on() }; val alto = ESCENA * LocalDensity.current.density
    DisposableEffect(Unit) { onDispose { EnEscena.calla() } }
    LaunchedEffect(Unit) { snapshotFlow { Aj.crece }.first { it > .4f }; if (EnEscena.frase.isEmpty()) presentate(Nova.persona(), false) }
    val dicho = Nova.bubText; val antes = remember { dicho }; LaunchedEffect(dicho) { if (dicho != antes) EnEscena.oye(dicho) }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(ESCENA.dp)) {
            // (al cambiar de cuerpo, el nuevo llega creciendo)
            val primero = remember { booleanArrayOf(true) }
            key(mascota) {
                val x = remember { Animatable(if (primero[0] || Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(Unit) { primero[0] = false; x.animateTo(1f, tween(Mov.ms(Mov.nivel(), 420), easing = REBOTE)) }
                val llega = Modifier.graphicsLayer { alpha = x.value.coerceIn(0f, 1f); scaleX = .7f + .3f * x.value; scaleY = scaleX }
                if (mascota) NovaMascota(272.dp, Modifier.sobresale(272f, 272f, (ESCENA - 272) / 2f + 5f).then(llega), toque = true, claro = sk.pal.light, activa = { (Aj.dentro?.value ?: 0) < alto })
                else Box(Modifier.align(Alignment.Center).then(llega)) { BigAvatar(sk, 112f) }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 13.dp, bottom = 14.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            val t = EnEscena.frase; if (t.isNotEmpty()) Palabras(t, { Int.MAX_VALUE }, sk, maxWidth.value, entra = true)
        }
    }
}

// ================================================================ cómo es
@Composable
private fun PanComo(sk: Skin) = Recuadro("como", "Cómo es", sk) { _ -> Ver.mira()
    val mascota = Mascota.on()
    Fichas(Nova.PERSONAS.map { it.key to it.value.name }, Nova.persona(), sk, "Personalidad", ancla = "como.caracter") { Ajustes.setPersona(it); presentate(it, Nova.voiceOn()) }
    Rotulo("Cuerpo", sk)
    Tira(AjustesMapa.CUERPO, if (mascota) "mascota" else "circulo", sk, "Cuerpo", ancla = "como.cuerpo") {
        Ajustes.set("mascota", it == "mascota"); if (it == "mascota") EnEscena.di("¡Ya estoy aquí otra vez!", gesto = Gesto.SALUDA, cara = Cara.FELIZ) else EnEscena.di("Vale, me pongo de círculo. Sigo siendo yo.")
    }
    Pliega(mascota) {
        Tecla("Del color de la portada", Mascota.colorOn(), sk, Modifier.padding(top = 9.dp), ancla = "como.color") {
            val on = !Mascota.colorOn(); Ajustes.set("mascotaColor", on); EnEscena.di(if (on) "Me pinto con los colores de lo que suena." else "De vuelta a mi azul.", gesto = Gesto.GIRA)
        }
    }
    Rotulo("Su nombre", sk)
    CampoAj(Nova.name(), "Nova", sk, ancla = "como.nombre", max = 20) { val q = Ajustes.setDjName(it); EnEscena.di("A partir de ahora me llamo $q.", Nova.voiceOn(), Gesto.SALUDA, Cara.FELIZ) }
}

// ================================================================ cuándo presenta
@Composable
private fun PanHabla(sk: Skin) = Recuadro("habla", "Cuándo presenta", sk) { n ->
    val quien = Nova.who()
    Tira(AjustesMapa.CUANDO, if (Nova.intros()) Nova.freq() else "nunca", sk, "Cuándo presenta", ancla = "habla.cuando") {
        Bienvenida.setFreq(it); EnEscena.di(when (it) { "nunca" -> "Vale, entre canciones no digo nada."; "inicio" -> "Te saludo al empezar, y a escuchar."; "aveces" -> "Una de cada tres. Ni mucho ni poco."; else -> "Te las presento todas." }, gesto = if (it == "nunca") Gesto.TIMIDA else Gesto.ASIENTE)
    }
    Rotulo("Quién presenta", sk)
    Tira(AjustesMapa.QUIEN, quien, sk, "Quién presenta", ancla = "habla.quien") { TuVoz.setWho(it) }
    Pliega(quien != "nova") {
        val hay = remember(n) { TuVoz.takes().size }
        RenglonAj(Dib.MIC, "Tus frases", if (hay == 0) "Aún no has grabado ninguna" else if (hay == 1) "Una grabada" else "$hay grabadas", sk, Modifier.padding(top = 8.dp), primero = true) { BotonAj(if (hay == 0) "Grabar" else "Verlas", sk) { Nativo.go("voz") } }
    }
}

// ================================================================ su voz
private fun por(x: Float) = "×" + String.format(java.util.Locale.US, "%.2f", x).replace('.', ',')
@Composable
private fun PanVoz(sk: Skin) {
    val on = Ver.n.let { Nova.voiceOn() }
    Recuadro("voz", "Su voz", sk, derecha = {
        Palanca(on, sk, "Que ${Nova.name()} hable en voz alta", ancla = "voz.on") { Ajustes.set("voiceOn", !on); if (on) { Voz.stop(); EnEscena.di("Lo que diga saldrá escrito, sin voz.", gesto = Gesto.TIMIDA) } else EnEscena.di("Ya me oyes otra vez.", true, Gesto.SALUDA, Cara.FELIZ) }
    }) { _ -> Ver.mira()
        val estilo = VozEstudio.elegido(); val vel = Prefs.num("vRate", 1.0).toFloat(); val tono = Prefs.num("vPitch", 1.0).toFloat(); val firma = VozEstudio.firmaOn(); val cs = rememberCoroutineScope()
        fun ajusta(k: String, x: Float) { Prefs.set(k, (x * 100).roundToInt() / 100.0); Prefs.set("vStyle", "custom"); Ver.bump() }
        SuVoz(sk, ancla = "voz.cual")
        Rotulo("Estilo", sk)
        Fichas(VozEstudio.IDS.map { it to VozEstudio.nombre(it) }, estilo, sk, "Estilo de voz", ancla = "voz.estilo") { VozEstudio.elige(it); Ver.bump(); VozEstudio.prueba(it) }
        Parrafo(VozEstudio.explica(estilo), sk, Modifier.padding(top = 11.dp))
        Barra("Velocidad", por(vel), vel, .75f, 1.3f, .05f, sk, ancla = "voz.vel", suelta = { EnEscena.di("Así de rápido hablo ahora.", true) }) { ajusta("vRate", it) }
        Barra("Tono", por(tono), tono, .7f, 1.3f, .05f, sk, ancla = "voz.tono", suelta = { EnEscena.di("Este es mi tono ahora.", true) }) { ajusta("vPitch", it) }
        Tecla("Sintonía de ${Nova.name()}", firma, sk, Modifier.padding(top = 16.dp), "Al empezar la radio y los remixes.", ancla = "voz.firma") { VozEstudio.pon(!firma); Ver.bump() }
        BotonAj("Escuchar cómo queda", sk, Modifier.fillMaxWidth().padding(top = 14.dp), principal = true, ancla = "voz.prueba") {
            EnEscena.di("Así sueno ahora. ¿Te gusto así?", true, Gesto.SALUDA, Cara.FELIZ); cs.launch { Aj.dentro?.animateScrollTo(0, tween(Mov.ms(Mov.nivel(), 480), easing = CURVA)) }
        }
    }
}

// ================================================================ lo que sabe
@Composable
private fun PanSabe(sk: Skin) = Recuadro("sabe", "Lo que sabe", sk) { n ->
    val ciudad = remember(n) { Json.obj(Prefs.get("city")) }; val donde = Json.s(ciudad?.get("name")); val pais = Json.s(ciudad?.get("country")); val oye = Prefs.bool("sttOffline", false)
    Rotulo("Cómo te llama", sk, primero = true)
    CampoAj(Saber.name(), "¿Cómo quieres que te llame?", sk, ancla = "sabe.nombre") { Saber.pickName(it); val q = Saber.name(); EnEscena.di(if (q.isEmpty()) "Vale, sin nombre." else "Encantada, $q.", Nova.voiceOn(), Gesto.SALUDA, Cara.FELIZ) }
    RenglonAj(Dib.TU, "Lo que sé de ti", "Tus gustos, tus horas y tus artistas", sk, Modifier.padding(top = 6.dp), ancla = "sabe.ver", primero = true) { BotonAj("Ver", sk) { Saber.open() } }
    var pone by remember(donde) { mutableStateOf(false) }
    RenglonAj(Dib.CASA, "Tu ciudad", if (donde.isEmpty()) "Para decirte el tiempo" else donde + (if (pais.isNotEmpty()) ", $pais" else ""), sk, ancla = "sabe.ciudad") { BotonAj(if (pone) "Cerrar" else if (donde.isEmpty()) "Poner" else "Cambiar", sk) { pone = !pone } }
    Pliega(pone) {
        Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            CampoAj(donde, "Escribe tu ciudad", sk, max = 60, vacioVale = false) { Ajustes.setCity(it) }
            Parrafo("${Nova.name()} la usa para el tiempo que hace y para elegir la música. No miro tu ubicación.", sk, Modifier.padding(top = 9.dp))
            if (donde.isNotEmpty()) BotonAj("Quitar la ciudad", sk, Modifier.padding(top = 10.dp)) { Prefs.set("city", null); Prefs.set("wx", null); Ver.bump(); Nativo.toast("Ciudad borrada") }
        }
    }
    Entender(sk, ancla = "sabe.entiende")
    RenglonAj(Dib.MIC, "Escucharte sin internet", "Con el micrófono del móvil, sin conexión", sk, ancla = "sabe.escucha") { Palanca(oye, sk, "Escucharte sin internet") { Ajustes.set("sttOffline", !oye) } }
    Pliega(oye) { Parrafo("Si no te entiende, baja el español en la app de Google: Ajustes, Voz, Reconocimiento de voz sin conexión.", sk, Modifier.padding(bottom = 14.dp)) }
    Grande(sk, ancla = "sabe.grande")
}
