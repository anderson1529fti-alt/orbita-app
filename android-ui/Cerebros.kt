package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 9.0 · Lo que Nova lleva dentro del móvil, para sus Ajustes: su voz (las suyas y las del móvil, en una sola lista), lo que
 * la ayuda a entenderte sin internet y el cerebro grande para charlar. Cada cosa es un renglón que dice cómo está y se
 * enciende o se baja ahí mismo; al tocarlo salen los detalles: probarlo, enseñarle, comprobarlo, borrarlo.
 */

private fun llano(s: String) = s.replace(" · ", ", ").replace("**", "")
private fun coma(x: Double, n: Int = 1) = Json.fixed(x, n).toString().replace('.', ',')
/** De quién es lo que se usa, en pequeño. */
@Composable
private fun Creditos(t: String, sk: Skin) = T(t, 12.5f * sk.tk, sk.pal.muted, Modifier.padding(top = 14.dp), lh = 1.4f)
/** Lo que se está bajando, con su botón de pararlo. */
@Composable
private fun BajaYPara(dice: String, hecho: Long, total: Long, para: String, sk: Skin, corta: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Bajando(if (total > 0) "$dice, ${Peso.texto(hecho)} de ${Peso.texto(total)}" else dice, hecho, total, sk, Modifier.weight(1f))
    Box(Modifier.padding(bottom = 8.dp)) { Redondo(if (para == "Pausar") Dib.PAUSA else Dib.QUITA, para, sk.pal.fg, "baja-para", 20f, corta) }
}

// ================================================================ su voz
/** La voz que lleva ahora y, al tocar «Cambiar», todas las que puede tener. */
@Composable
internal fun SuVoz(sk: Skin, ancla: String) {
    val n = VozPropia.ver + Ver.n; var abre by remember { mutableStateOf(false) }
    val st = VozPropia.st(); val suya = VozPropia.usable(); val movil = if (suya) null else remember(n) { Voz.current() }?.let { Voz.labelOf(it) }
    val nombre = if (suya) llano(Json.s(st?.get("label"))) else movil?.first ?: "La voz del móvil"
    val nota = if (suya) "${Json.s(st?.get("accent"))}, sin internet" else if (st != null && VozPropia.on() && VozPropia.fails >= 3) "La de ${Nova.name()} no ha podido arrancar en este móvil" else (movil?.let { llano(it.second) + ", " } ?: "") + "del móvil"
    RenglonAj(Dib.MIC, nombre, nota, sk, ancla = ancla, primero = true) {
        BotonAj(if (abre) "Listo" else "Cambiar", sk) { abre = !abre; if (abre) { VozPropia.fails = 0; VozPropia.showList() } }
    }
    val dl = VozPropia.dl; val baja = remember { mutableStateOf(dl) }; if (dl != null) baja.value = dl
    Column { Pliega(dl != null) { baja.value?.let { BajaYPara("Bajando ${llano(it.opt?.label ?: "la voz")}", it.done, it.total, "Dejar de bajarla", sk) { VozPropia.cancel() } } } }
    Column { Pliega(abre) { Column(Modifier.fillMaxWidth()) { LasSuyas(sk); LasDelMovil(sk, n, suya) } } }
}

/** Un renglón de una voz: cómo se llama, cómo es y, a la derecha, oírla y elegirla. */
@Composable
private fun UnaVoz(nombre: String, nota: String, primero: Boolean, sk: Skin, oye: (() -> Unit)? = null, derecha: @Composable () -> Unit) {
    val p = sk.pal
    Row(Modifier.fillMaxWidth().drawBehind { if (!primero) drawRect(ink(.09f), size = Size(size.width, max(1f, density))) }.heightIn(min = 58.dp).padding(vertical = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(nombre, 15.5f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.25f)
            T(nota, 13.5f * sk.tk, p.muted, weight = FontWeight.Medium, lh = 1.3f)
        }
        if (oye != null) Redondo(Dib.PLAY, "Oír $nombre", p.fg, "", 20f, oye)
        derecha()
    }
}
@Composable
private fun LasSuyas(sk: Skin) {
    VozPropia.ver; Ver.mira(); var todas by remember { mutableStateOf(false) }; val l = VozPropia.list; val st = VozPropia.st(); val baja = VozPropia.dl != null; val usa = VozPropia.usable()
    fun es(o: VozPropia.Opt) = st != null && Json.s(st["key"]) == o.key && Json.d(st["speaker"]).toInt() == o.speaker
    Rotulo("Voces de ${Nova.name()}", sk)
    Parrafo("Se bajan una vez y suenan sin internet. Al bajar otra, se borra la de ahora.", sk, Modifier.padding(bottom = 4.dp))
    if (l == null) { Parrafo("Buscando las voces…", sk, Modifier.padding(vertical = 14.dp)); return }
    // (delante, la que tiene; después, la que recomiendo y las demás)
    val suya = l.firstOrNull { es(it) }; val orden = remember(l, suya) { if (suya == null) l else listOf(suya) + (l - suya) }; val ve = if (todas) orden else orden.take(4)
    if (st != null && suya == null) Instalada(sk, llano(Json.s(st["label"])), st, usa)
    ve.forEachIndexed { i, o ->
        key(o.key, o.speaker) {
            if (o === suya && st != null) Instalada(sk, llano(o.label), st, usa) else {
                val como = if (o.hd) "La más natural, y algo más lenta. ${o.mb} MB" else "${if (o === l[0]) "La que te recomiendo. " else ""}${o.accent}, ${o.mb} MB"
                UnaVoz(llano(o.label), como, i == 0 && st == null, sk) { BotonAj("Bajar", sk, activo = !baja) { VozPropia.install(o) } }
            }
        }
    }
    if (ve.size < orden.size) BotonAj("Ver las ${orden.size}", sk, Modifier.fillMaxWidth().padding(top = 8.dp)) { todas = true }
}
/** La que está bajada: oírla, usarla o borrarla. */
@Composable
private fun Instalada(sk: Skin, nombre: String, st: Map<String, Any?>, usa: Boolean) {
    val va = llano(VozPropia.speedLabel())
    UnaVoz(nombre, "${Json.s(st["accent"])}, ${Json.s(st["mb"])} MB" + (if (va.isNotEmpty()) ", $va" else ""), true, sk, { VozPropia.test() }) { if (usa) Pastillita("En uso", sk) else BotonAj("Usar", sk) { VozPropia.fails = 0; VozPropia.setOn(true); VozPropia.test() } }
    BotonSeguro("Borrar", sk, Modifier.padding(bottom = 10.dp)) { VozPropia.remove() }
}
@Composable
private fun LasDelMovil(sk: Skin, n: Int, suya: Boolean) {
    val mas = Prefs.bool("allVoices", false); var todas by remember { mutableStateOf(false) }; val l = remember(n, mas) { Voz.voices(mas).take(60) }; val cur = remember(n) { Voz.current() }; val name = Nova.name()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Rotulo("Voces del móvil", sk) }
        Tecla("Más idiomas", mas, sk, arriba = true) { Ajustes.set("allVoices", !mas) }
    }
    if (l.isEmpty()) Parrafo(if (n >= 0 && Voz.voices(true).isNotEmpty()) "No hay ninguna en español. Enciende «Más idiomas» o instala una: Ajustes del móvil, Texto a voz, motor de Google." else "Cargando las voces del móvil…", sk, Modifier.padding(bottom = 8.dp))
    else {
        val orden = remember(l, cur) { val c = l.firstOrNull { it.name == cur?.name }; if (c == null) l else listOf(c) + (l - c) }; val ve = if (todas) orden else orden.take(4)
        ve.forEachIndexed { i, v ->
            key(v.name) {
                val (lb, de) = Voz.labelOf(v)
                UnaVoz(lb, llano(de) + (if (Voz.isNatural(v)) ", natural" else "") + (if (v.local) "" else ", con internet"), i == 0, sk, { Voz.test("Hola, soy $name. Así sonaría presentando tus canciones.", v.name) }) {
                    if (!suya && cur?.name == v.name) Pastillita("En uso", sk)
                    else BotonAj("Usar", sk) { Voz.use(v.name); if (VozPropia.st() != null && VozPropia.on()) VozPropia.setOn(false); Ver.bump(); Inicio.mark(); Voz.speak("Perfecto. A partir de ahora sonaré así.") }
                }
            }
        }
        if (ve.size < orden.size) BotonAj("Ver las ${orden.size}", sk, Modifier.fillMaxWidth().padding(top = 8.dp)) { todas = true }
    }
    Creditos("Las voces de $name usan Piper (MIT) y ONNX Runtime (MIT); las HD, Kokoro-82M (Apache 2.0) con los archivos de kokoro-onnx (MIT).", sk)
}

// ================================================================ entenderte sin internet
@Composable
internal fun Entender(sk: Skin, ancla: String) {
    val n = Comprension.ver + Ver.n; var abre by remember { mutableStateOf(false) }; val st = Comprension.st(); val dl = Comprension.dl; val prep = Comprension.prep; val baja = remember { mutableStateOf(dl) }; if (dl != null) baja.value = dl
    val nota = when {
        dl != null -> "Bajando…"; st == null -> "Se baja una vez, 145 MB"; Comprension.fails >= 3 -> "No ha podido arrancar en este móvil"
        prep != null -> "Preparándose la primera vez, ${(prep * 100).roundToInt()} %"; else -> "Descargado, ${Json.s(st["mb"])} MB"
    }
    RenglonAbre(Dib.CHARLA, "Entenderte sin internet", nota, sk, abre, { abre = !abre; if (abre && st != null) { Comprension.fails = 0; Comprension.init() } }, ancla = ancla, derecha = {
        if (st != null) Palanca(Comprension.on(), sk, "Entenderte sin internet") { Comprension.setOn(!Comprension.on()) } else if (dl == null) BotonAj("Bajar", sk) { Comprension.install() }
    }) { EntenderDentro(sk, n, st) }
    Column { Pliega(dl != null) { baja.value?.let { BajaYPara("Bajando", it.done, it.total, "Dejar de bajarlo", sk) { Comprension.cancel() } } } }
}
@Composable
private fun ColumnScope.EntenderDentro(sk: Skin, n: Int, st: Map<String, Any?>?) {
    val name = Nova.name()
    Parrafo("$name entiende lo que le dices con tus palabras, como «baja las revoluciones» o «estoy reventado». Todo pasa en tu móvil y nunca se inventa datos.", sk)
    if (st == null) {
        if (CerebroGrande.ramMb().let { it in 1 until 4096 }) Parrafo("Tu móvil tiene poca memoria: puede ir algo lento.", sk, Modifier.padding(top = 8.dp))
        Creditos("Modelo multilingual-e5-small, de Microsoft (MIT), con ONNX Runtime (MIT).", sk); return
    }
    val sabe = remember(n) { Comprension.taught() }; val prueba = Comprension.checkLine()
    val va = (if (Comprension.cal != null) "Entiende ${Comprension.intents.size} tipos de frase" + (if (Comprension.ms > 0) " y responde en unos ${max(10L, Comprension.ms)} ms." else ".") else "") + (if (prueba.isNotEmpty()) " ${llano(prueba)}." else "")
    if (va.isNotBlank()) Parrafo(va.trim(), sk, Modifier.padding(top = 8.dp))
    Ensenale(sk)
    if (sabe.isNotEmpty()) {
        Rotulo("Lo que le has enseñado", sk); val de = max(0, sabe.size - 12)
        sabe.drop(de).forEachIndexed { k, x ->
            val dice = Json.s(x["t"])
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                T("«$dice» es «${NbDatos.INTENTS[Json.s(x["i"])]?.label ?: "?"}»", 14f * sk.tk, sk.pal.fg, Modifier.weight(1f), lh = 1.35f)
                Redondo(Dib.QUITA, "Olvidar «$dice»", sk.pal.muted, "", 18f) { Comprension.forget(de + k) }
            }
        }
    }
    ParDeBotones(Modifier.padding(top = 16.dp)) { _ ->
        BotonAj(if (Comprension.checking) "Comprobando…" else "Comprobar", sk, activo = !Comprension.checking, justo = true) {
            Comprension.fails = 0; Comprension.runCheck(false) { c -> Nativo.toast(if (c != null) "Entiende ${Json.d(c["ok"]).toInt()} de ${Json.d(c["n"]).toInt()} frases de prueba" else "No ha podido arrancar", 3600) }
        }
        BotonSeguro("Borrar", sk) { Comprension.remove() }
    }
    Creditos("Modelo: ${Json.s(st["label"])} (${Json.s(st["by"])}, ${Json.s(st["lic"])}), con ONNX Runtime (MIT).", sk)
}
/** Probar una frase y, si no es eso lo que querías, decirle qué era. */
@Composable
private fun Ensenale(sk: Skin) {
    val p = sk.pal; val main = remember { Handler(Looper.getMainLooper()) }; var dicho by remember { mutableStateOf("") }; var piensa by remember { mutableStateOf(false) }; var falla by remember { mutableStateOf(false) }; var r by remember { mutableStateOf<Comprension.R?>(null) }; var otra by remember { mutableStateOf(false) }; var vez by remember { mutableStateOf(0) }
    fun label(k: String?) = NbDatos.INTENTS[k]?.label ?: "?"
    Rotulo("Pruébalo y enséñale", sk)
    key(vez) {
        CampoAj("", "Escribe, por ejemplo, «esta me flipa»", sk, max = 120, vacioVale = false) { q ->
            dicho = q; piensa = true; r = null; falla = false; otra = false
            Thread { val x = try { Comprension.classify(q) } catch (t: Throwable) { null }; main.post { piensa = false; r = x; falla = x == null } }.start()
        }
    }
    val x = r
    if (piensa) Parrafo("Pensando…", sk, Modifier.padding(top = 10.dp)) else if (falla) Parrafo("No ha podido arrancar en este móvil.", sk, Modifier.padding(top = 10.dp)) else if (x != null) {
        T(if (x.ok) "Entiendo «${label(x.intent)}»" + (if (x.taught) ", como me enseñaste." else ". Seguro al ${(x.conf * 100).roundToInt()} %.") else if (x.intent != null) "No lo tengo claro. ¿«${label(x.intent)}»?" else "No lo tengo claro.", 15.5f * sk.tk, p.fg, Modifier.padding(top = 12.dp, bottom = 10.dp), weight = FontWeight.SemiBold, lh = 1.35f)
        fun aprende(i: String) { Comprension.teach(dicho, i, false); r = null; vez++ }
        if (!otra) ParDeBotones { _ ->
            val duda = x.intent; if (!x.ok && duda != null) BotonAj("Sí, eso es", sk, principal = true) { aprende(duda) }
            BotonAj(if (x.ok) "Quería otra cosa" else "Era otra cosa", sk) { otra = true }
        } else {
            T("¿Qué querías?", 14.5f * sk.tk, p.muted, Modifier.padding(bottom = 9.dp), weight = FontWeight.SemiBold); val sc = rememberScrollState()
            Box(Modifier.fillMaxWidth().heightIn(max = 214.dp).seDesvanece(sc, 18f).verticalScroll(sc)) { Fichas(NbDatos.INTENTS.map { it.key to it.value.label }, x.intent ?: "", sk, "Qué querías") { aprende(it) } }
        }
    }
}

// ================================================================ el cerebro grande
/** Qué tal le va un tamaño a este móvil. */
private fun leVa(m: CerebroGrande.Mdl, cuantos: Int): String {
    val gb = CerebroGrande.boxGb(); val tiene = "tu móvil tiene unos $gb GB de memoria"
    return m.desc + when { gb <= 0 -> ""; !CerebroGrande.goesWell(m) -> " Aquí puede ir lento o no arrancar: $tiene."; m == CerebroGrande.recommended() && cuantos > 1 -> " Es el que te recomiendo: $tiene."; else -> "" }
}
@Composable
internal fun Grande(sk: Skin, ancla: String) {
    val n = CerebroGrande.ver + Ver.n; var abre by remember { mutableStateOf(false) }; var elige by remember { mutableStateOf<String?>(null) }; val st = CerebroGrande.st(); val dl = CerebroGrande.dl; val baja = remember { mutableStateOf(dl) }; if (dl != null) baja.value = dl
    val motor = remember { CerebroGrande.hasClass() && CerebroGrande.included() }; val puede = remember { motor && CerebroGrande.cpuOk() }; val cur = CerebroGrande.current(); val rec = CerebroGrande.recommended()
    // (al abrirlo, el que le va mejor a este móvil; si ya lo tiene, ese)
    val sel = CerebroGrande.byId(elige ?: (if (cur != null && cur.id != rec.id && rec != CerebroGrande.MODELS[0]) rec.id else cur?.id)); val medio = if (st == null && dl == null) CerebroGrande.partMb(sel.id) else 0L
    val nota = when {
        !motor -> "Esta versión de Órbita no trae su motor"; !puede -> "El procesador de este móvil no puede con él"; dl != null -> "Bajando…"
        st == null -> if (medio > 0) "A medias: ${Peso.texto(medio * 1048576)} de ${sel.gb}" else "Para conversar sin internet, ${sel.gb}"
        CerebroGrande.fails >= 3 -> "No ha podido arrancar en este móvil"; else -> "${cur?.label ?: "Ligero"}, ${Peso.texto(Json.d(st["size"], 1.1e9).toLong())}"
    }
    RenglonAbre(Dib.CEREBRO, "Cerebro grande", nota, sk, abre, { abre = !abre }, ancla = ancla, derecha = {
        if (puede) { if (st != null) Palanca(CerebroGrande.on(), sk, "Cerebro grande") { CerebroGrande.setOn(!CerebroGrande.on()) } else if (dl == null) BotonAj(if (medio > 0) "Seguir" else "Bajar", sk) { CerebroGrande.install(sel.id) } }
    }) { GrandeDentro(sk, n, st, cur, sel, puede) { elige = it } }
    Column { Pliega(dl != null) { baja.value?.let { BajaYPara("Bajando el ${(CerebroGrande.getting ?: sel).label.lowercase()}", it.done, it.total, "Pausar", sk) { CerebroGrande.pause() } } } }
}
@Composable
private fun ColumnScope.GrandeDentro(sk: Skin, n: Int, st: Map<String, Any?>?, cur: CerebroGrande.Mdl?, sel: CerebroGrande.Mdl, puede: Boolean, elige: (String) -> Unit) {
    val name = Nova.name(); val fits = remember(n) { CerebroGrande.fits() }; val dl = CerebroGrande.dl != null; val top = Modifier.padding(top = 10.dp)
    Parrafo("$name charla con sus propias palabras, entiende peticiones raras y recuerda lo que le cuentas. Las canciones y los datos los sigue sacando de tu música y de Wikipedia: no se los inventa.", sk)
    if (puede) {
        if (fits.size > 1) { Rotulo("Tamaño", sk); Fichas(fits.map { it.id to "${it.label}, ${it.gb}" }, sel.id, sk, "Tamaño del cerebro") { elige(it) } }
        Parrafo(leVa(sel, fits.size), sk, top)
        val lento = cur?.id == "enorme" && Json.d(CerebroGrande.check()?.get("ms")) > 15000; if (lento) Parrafo("En tu móvil el muy grande va lento: te conviene el grande.", sk, top)
        if (st != null && sel != cur) BotonAj("Cambiar al ${sel.label.lowercase()}, ${sel.gb}", sk, Modifier.fillMaxWidth().padding(top = 12.dp), principal = true, activo = !dl) { CerebroGrande.install(sel.id) }
        if (st == null) Parrafo("Mejor con wifi. Si se corta o cierras Órbita, sigue donde se quedó.", sk, top)
        else {
            val prueba = CerebroGrande.checkLine(); val va = llano(CerebroGrande.wordsLabel()).trim(' ', ',').replaceFirstChar { it.uppercase() }; val como = (if (va.isEmpty()) "" else "$va.") + (if (prueba.isEmpty()) "" else " ${llano(prueba)}.")
            if (como.isNotBlank()) Parrafo(como.trim(), sk, top)
            Charlale(sk, name)
            ParDeBotones(Modifier.padding(top = 16.dp)) { _ ->
                BotonAj(if (CerebroGrande.checking) "Comprobando…" else "Comprobar", sk, activo = !CerebroGrande.checking, justo = true) {
                    CerebroGrande.fails = 0; Nativo.toast("Le hago tres preguntas: puede tardar un poco", 3000)
                    CerebroGrande.runCheck(false) { c -> Nativo.toast(if (c != null) "Contesta en ${coma(Json.d(c["ms"]) / 1000)} s de media" else "No ha podido arrancar", 3600) }
                }
                BotonSeguro("Borrar", sk) { CerebroGrande.remove() }
            }
            if (Ia.ready()) Parrafo("Con tu clave de la IA, en la conversación contesta Claude, que es más listo.", sk, Modifier.padding(top = 12.dp))
        }
    }
    Creditos("Modelo: ${(cur ?: sel).name}, de Alibaba (Apache 2.0), con llama.cpp (MIT).", sk)
}
/** Decirle algo para ver cómo contesta. */
@Composable
private fun Charlale(sk: Skin, name: String) {
    val p = sk.pal; val o = CerebroGrande.tryOut; val e = remember(o) { Animatable(if (Mov.nivel() == 0) 1f else 0f) }; LaunchedEffect(e) { e.animateTo(1f, tween(280, easing = CURVA)) }
    Rotulo("Dile algo a $name", sk)
    CampoAj("", "Lo que quieras", sk, max = 200, vacioVale = false) { CerebroGrande.fails = 0; CerebroGrande.init(); CerebroGrande.tryIt(it) }
    if (CerebroGrande.trying) { Parrafo("Pensando…", sk, Modifier.padding(top = 10.dp)); return }
    if (o == null) return
    val m = o.o; Column(Modifier.graphicsLayer { alpha = e.value; translationY = 6 * (1f - e.value) * density }.padding(top = 12.dp)) {
        if (m == null) Parrafo("No ha podido responder. ${o.err ?: ""}".trim(), sk) else {
            T(CerebroGrande.safe(m["respuesta"], o.text).ifEmpty { "…" }, 16f * sk.tk, p.fg, weight = FontWeight.SemiBold, lh = 1.35f)
            val hace = listOfNotNull(m["accion"]?.takeIf { it.isNotEmpty() && it != "nada" }?.let { "Haría: $it" + (m["detalle"]?.takeIf { d -> d.isNotEmpty() }?.let { d -> " ($d)" } ?: "") }, m["oferta"]?.takeIf { it.isNotEmpty() }?.let { "Te ofrecería: $it" }, "Ha tardado ${coma(o.ms / 1000.0)} s")
            Parrafo(hace.joinToString(". ") + ".", sk, Modifier.padding(top = 6.dp))
        }
    }
}
