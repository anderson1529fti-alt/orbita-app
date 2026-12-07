package __PACKAGE__

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Fase 4, parte 2 · Las tarjetas de «Ajustes» de la voz propia de Nova (Piper), su cerebro de comprensión y su cerebro
 * grande, con lo que hay instalado en el móvil.
 * (EN OBRAS: la descarga y el uso de los tres se pasan a Android en el paso de los cerebros; hasta entonces, la tarjeta
 * dice lo que hay y sus botones avisan.)
 */

@Composable
internal fun VozPropiaCard(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val v = VozPropia.ver + Ver.n
    val st = VozPropia.st()
    val p = sk.pal
    NvCard(sk) {
        val dl = VozPropia.dl
        if (dl != null) {
            CardText("Descargando la voz «${dl.opt?.label ?: ""}»", pct(dl.done, dl.total), sk)
            DlBar(dl.done, dl.total, sk)
            RowWrap { HBtn("Cancelar", sk, kind = 1) { VozPropia.cancel() } }
            Note("Se descarga una sola vez. Después funciona sin internet.", sk)
            return@NvCard
        }
        val list = VozPropia.list
        if (st != null) {
            val sp = VozPropia.speedLabel()
            CardText("Voz propia: ${Json.s(st["label"])}", "${Json.s(st["accent"])} · ${Json.s(st["mb"])} MB · motor nativo" + (if (Json.b(st["hd"])) " (Kokoro)" else "") + (if (sp.isNotEmpty()) " · $sp" else "") + " · funciona sin internet" + (if (VozPropia.fails >= 3) " · **no ha podido arrancar en este móvil**" else ""), sk)
            RowWrap {
                Toggle("Usar mi voz propia", VozPropia.on(), sk) { VozPropia.setOn(!VozPropia.on()) }
                HBtn("Probar", sk, kind = 1) { VozPropia.test() }
                HBtn("Cambiar de voz", sk, kind = 1) { VozPropia.showList() }
                SureBtn(sk) { VozPropia.remove() }
            }
        } else {
            CardText("Voz propia para ${Nova.name()}", "Una voz neuronal en español que suena igual en todos los móviles y no necesita internet. Se descarga una vez (unos 100 MB con el motor).", sk)
            if (list == null) RowWrap { HBtn("Elegir voz", sk, primary = true, kind = 1) { VozPropia.showList() } }
        }
        if (list != null) {
            HFlow(10.dp, 10.dp, Modifier.fillMaxWidth(), grow = 1, basis = 260.dp) {
                list.forEachIndexed { i, o ->
                    val on = st != null && Json.s(st["key"]) == o.key && Json.d(st["speaker"]).toInt() == o.speaker
                    val shape = sk.r(14f)
                    Row(Modifier.then(if (on) Modifier.glow(p.glow, (14f * sk.round).dp, 26.dp, 0.dp, (-10).dp) else Modifier).clip(shape).background(hole(0.3f))
                        .border(if (on) sk.b * 2 else sk.b, if (on) p.accent else p.line2, shape).padding(start = 14.dp + sk.b, end = 12.dp + sk.b, top = 12.dp + sk.b, bottom = 12.dp + sk.b),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            T(o.label + (if (i == 0) " · recomendada" else ""), 15f * sk.tk, p.fg, weight = FontWeight.Bold, maxLines = 1)
                            T(if (o.hd) "${o.accent} · más natural y se entiende mejor · más pesada y algo más lenta: mejor en móviles potentes · ${o.mb} MB la primera"
                              else "${o.accent} · calidad ${o.quality}" + (if (o.heavy) " (más pesada: mejor en móviles potentes)" else "") + " · ${o.mb} MB", 11.4f * sk.tk, p.muted)
                        }
                        HBtn("Descargar", sk, kind = 1) { VozPropia.install(o) }
                    }
                }
            }
            Note("Si cambias de voz, se borra la anterior. Para oír una antes de descargarla no hay muestras: elige, prueba y cambia si no te convence.", sk)
        }
        T("Motor: Piper (MIT) y ONNX Runtime (MIT); los fonemas, con reglas propias al estilo de espeak-ng. Las voces son de los conjuntos de datos que indica su ficha en el catálogo de Piper. Las voces HD son de Kokoro-82M (Apache 2.0), con los archivos de kokoro-onnx (MIT).", 11.84f * sk.tk, sk.pal.muted)
    }
}

/** Un texto con trozos en **negrita** (los «<b>» de la web). */
internal fun boldAnno(s: String) = buildAnnotatedString { s.split("**").forEachIndexed { i, x -> if (i % 2 == 1) { pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(x); pop() } else append(x) } }

/** «d-text» de una tarjeta de cerebro o de voz: su explicación a .86rem, con sus negritas y renglones aparte. */
@Composable
private fun CardText(b: String, s: String, sk: Skin) {
    Column {
        T(b, 15f * sk.tk, sk.pal.fg, weight = FontWeight.ExtraBold)
        for (line in s.split("\n")) if (line.isNotEmpty()) BasicText(boldAnno(line), Modifier.lines(13.76f * sk.tk * 1.45f), style = style(13.76f * sk.tk, sk.pal.muted, num = true))   // (7.0 · cifras de ancho fijo: lo descargado no baila)
    }
}

/** La barra de lo descargado («nv-bar», 7 px). */
@Composable
private fun DlBar(done: Long, total: Long, sk: Skin) {
    val frac = if (total > 0) (done.toDouble() / total).coerceIn(0.0, 1.0).toFloat() else 0f
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(7.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(99.dp)).background(ink(0.12f))) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(frac).height(7.dp).background(sk.pal.grad))
    }
}

private fun pct(done: Long, total: Long): String { val p = if (total > 0) minOf(100, Math.round(done * 100.0 / total).toInt()) else 0; return "$p % · ${Math.round(done / 1048576.0)} de ${Math.round(total / 1048576.0)} MB" }

/** «Borrar» que pide un segundo toque («¿Seguro? Toca otra vez», 3 s). */
@Composable
private fun SureBtn(sk: Skin, onSure: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { kotlinx.coroutines.delay(3000); sure = false } }
    HBtn(if (sure) "¿Seguro? Toca otra vez" else "Borrar", sk, kind = 1) { if (sure) { sure = false; onSure() } else sure = true }
}

/** La caja de escribir de «Probar y enseñar» y «Charlar para probar» («nb-form»): la frase y su botón. */
@Composable
private fun TryForm(value: String, onValue: (String) -> Unit, placeholder: String, btn: String, max: Int, sk: Skin, onGo: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(value, { onValue(it.take(max)) }, sk, Modifier.weight(1f), placeholder = placeholder, mono = false, size = 15f, padH = 12.dp, padV = 9.dp, radius = 12f,
            bg = hole(0.25f), onDone = { if (value.isNotBlank()) onGo() })
        HBtn(btn, sk, primary = true, kind = 1) { if (value.isNotBlank()) onGo() }
    }
}

@Composable
internal fun ComprensionCard(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val v = Comprension.ver + Ver.n
    val st = Comprension.st()
    val n = Nova.name()
    val credits = if (st != null) "Modelo: ${Json.s(st["label"])} (${Json.s(st["by"])}, licencia ${Json.s(st["lic"])}), en formato ONNX de Xenova. Motor: ONNX Runtime (MIT)." else "Modelo: multilingual-e5-small (Microsoft, licencia MIT). Motor: ONNX Runtime (MIT)."
    NvCard(sk) {
        val dl = Comprension.dl
        if (dl != null) {
            CardText(dl.label, pct(dl.done, dl.total), sk)
            DlBar(dl.done, dl.total, sk)
            RowWrap { HBtn("Cancelar", sk, kind = 1) { Comprension.cancel() } }
            Note("Se descarga una sola vez. Después funciona sin internet.", sk)
            return@NvCard
        }
        val lowMem = CerebroGrande.ramMb().let { it in 1 until 4096 }
        if (st == null) {
            CardText("Cerebro de $n", "Un modelo de lenguaje que entiende lo que le dices con tus palabras («esta es una pasada», «baja las revoluciones», «estoy reventado») y lo convierte en acciones o en respuestas. Funciona en tu móvil, sin internet, y nunca se inventa datos. Se descarga una vez: unos 145 MB.", sk)
            RowWrap { HBtn("Descargar el cerebro", sk, primary = true, kind = 1) { Comprension.install() } }
            Note("Mejor con wifi." + (if (lowMem) " Tu móvil tiene poca memoria: puede ir algo lento." else "") + (if (Ia.ready()) " Con tu clave de Claude, además, charla libremente cuando la conversación lo pide." else ""), sk)
            T(credits, 11.84f * sk.tk, sk.pal.muted)
            return@NvCard
        }
        val taught = Comprension.taught()
        val prep = Comprension.prep
        val status = when {
            Comprension.fails >= 3 -> "**no ha podido arrancar en este móvil**"
            prep != null -> "Preparando el cerebro la primera vez… ${Math.round(prep * 100)} %"
            Comprension.cal != null -> "entiende ${Comprension.intents.size} tipos de frase" + (if (Comprension.ms > 0) " · responde en unos ${maxOf(10, Comprension.ms)} ms" else "")
            else -> "listo para arrancar"
        }
        val chk = Comprension.checkLine()
        CardText("Cerebro de $n", "$status · ${Json.s(st["mb"])} MB · sin internet" + (if (taught.isNotEmpty()) " · ${taught.size} ${if (taught.size == 1) "frase aprendida" else "frases aprendidas"} de ti" else "") + (if (chk.isNotEmpty()) "\n$chk" else ""), sk)
        var open by remember { mutableStateOf(false) }
        RowWrap {
            Toggle("Usar el cerebro", Comprension.on(), sk) { Comprension.setOn(!Comprension.on()) }
            HBtn("Probar y enseñar", sk, kind = 1) { open = !open; if (open) { Comprension.fails = 0; Comprension.init() } }
            HBtn(if (Comprension.checking) "Comprobando…" else "Comprobar", sk, kind = 1) {
                if (!Comprension.checking) { Comprension.fails = 0; Comprension.runCheck(false) { c -> Nativo.toast(if (c != null) "Entiende ${Json.d(c["ok"]).toInt()} de ${Json.d(c["n"]).toInt()} frases de prueba" else "El cerebro no ha podido arrancar", 3600) } }
            }
            SureBtn(sk) { Comprension.remove() }
        }
        if (open) NbTry(taught, sk)
        if (Ia.ready()) Note("Con tu clave de Claude, además, charla libremente cuando la conversación lo pide.", sk)
        T(credits, 11.84f * sk.tk, sk.pal.muted)
    }
}

/** «Probar y enseñar»: lo que entiende de una frase y, si no es eso, enseñárselo; y lo que ya le has enseñado. */
@Composable
private fun NbTry(taught: List<Map<String, Any?>>, sk: Skin) {
    val p = sk.pal
    var text by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var res by remember { mutableStateOf<Comprension.R?>(null) }
    var failed by remember { mutableStateOf(false) }
    var learnt by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf("") }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    Column {
        TryForm(text, { text = it }, "Escribe una frase, p. ej. «esta me flipa»", "¿Qué entiendes?", 120, sk) {
            val q = text.trim(); asked = q; busy = true; res = null; failed = false; learnt = false
            Thread { val r = try { Comprension.classify(q) } catch (t: Throwable) { null }; main.post { busy = false; res = r; failed = r == null; pick = r?.intent ?: NbDatos.INTENTS.keys.first() } }.start()
        }
        Column(Modifier.padding(top = 8.dp)) {
            val r = res
            when {
                busy -> Note("Pensando…", sk)
                learnt -> T("Aprendido. Prueba otra frase.", 15f * sk.tk, p.fg, Modifier.padding(bottom = 8.dp))
                failed -> Note("El cerebro no ha podido arrancar.", sk)
                r != null -> {
                    val label = { k: String? -> NbDatos.INTENTS[k]?.label ?: "?" }
                    val sure = if (r.taught) "me lo enseñaste tú" else "seguridad ${Math.round(r.conf * 100)} %"
                    val head = if (r.ok) "Entiendo: **${label(r.intent)}** (" + sure + ")" else "No lo tengo claro" + (if (r.intent != null) ": quizá **${label(r.intent)}**" else "") + ". Haría una mezcla con tus palabras o te preguntaría."
                    BasicText(boldAnno(head), Modifier.padding(bottom = 8.dp), style = style(15f * sk.tk, p.fg))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val shape = sk.r(12f)
                        Row(Modifier.weight(1f).press(0.98f) {
                            val a = Nativo.act ?: return@press
                            val keys = NbDatos.INTENTS.keys.toList()
                            android.app.AlertDialog.Builder(a).setSingleChoiceItems(keys.map { label(it) }.toTypedArray(), keys.indexOf(pick).coerceAtLeast(0)) { d, w -> d.dismiss(); pick = keys[w] }.show()
                        }.clip(shape).background(hole(0.35f)).border(sk.b, p.line, shape).padding(horizontal = 10.dp + sk.b, vertical = 8.dp + sk.b), verticalAlignment = Alignment.CenterVertically) {
                            T(label(pick), 15f * sk.tk, p.fg, Modifier.weight(1f), maxLines = 1)
                            Ico("M6 9l6 6 6-6", 12f, p.fg, sw = 2f)
                        }
                        HBtn(if (r.ok) "Corregir" else "Enseñar", sk, kind = 1) { Comprension.teach(asked, pick, false); learnt = true; res = null; text = "" }
                    }
                }
            }
        }
        if (taught.isNotEmpty()) {
            Eyebrow("Frases que te he aprendido", sk, Modifier.padding(top = 14.dp))
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val from = taught.size - minOf(12, taught.size)
                taught.takeLast(12).forEachIndexed { k, x ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("«${Json.s(x["t"])}» → ${NbDatos.INTENTS[Json.s(x["i"])]?.label ?: "?"}", 12.9f * sk.tk, p.fg, Modifier.weight(1f))
                        HBtn("Olvidar", sk, kind = 1) { Comprension.forget(from + k) }
                    }
                }
            }
        }
    }
}

/** (8.0 beta 2) Lo que se dice de un tamaño: para qué es, y si a tu móvil le va bien, justo o es el que te recomiendo. */
private fun cgNote(sel: CerebroGrande.Mdl, fits: Int): String {
    val gb = CerebroGrande.boxGb()
    val mem = "Tu móvil tiene unos $gb GB de memoria"
    return sel.desc + when {
        gb <= 0 -> ""
        !CerebroGrande.goesWell(sel) -> " $mem: puede ir lento o no arrancar. Puedes probarlo; si no va bien, vuelve al ligero."
        sel == CerebroGrande.recommended() && fits > 1 -> " Es el que te recomiendo: $mem."
        else -> " $mem."
    }
}

/** Los tamaños del cerebro grande que caben en este móvil. */
@Composable
private fun CgSizes(fits: List<CerebroGrande.Mdl>, sel: CerebroGrande.Mdl, sk: Skin, onPick: (String) -> Unit) {
    Chips(Modifier.spot("cg-tamano")) { for (m in fits) Chip("${m.label} · ${m.gb}", m.id == sel.id, sk) { onPick(m.id) } }
}

@Composable
internal fun CerebroGrandeCard(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val v = CerebroGrande.ver + Ver.n
    val n = Nova.name()
    // 7.0 beta 4 · tres tamaños, según la memoria del móvil
    val cur = CerebroGrande.current()
    var pick by remember { mutableStateOf<String?>(null) }
    val sel = CerebroGrande.byId(pick ?: (if (cur != null && cur.id != CerebroGrande.recommended().id && CerebroGrande.recommended() != CerebroGrande.MODELS[0]) CerebroGrande.recommended().id else cur?.id))
    val credits = "Modelo: ${(cur ?: sel).name} (Alibaba, licencia Apache 2.0). Motor: llama.cpp (MIT)."
    NvCard(sk) {
        val dl = CerebroGrande.dl
        if (dl != null) {
            CardText(dl.label, pct(dl.done, dl.total), sk)
            DlBar(dl.done, dl.total, sk)
            RowWrap { HBtn("Pausar la descarga", sk, kind = 1) { CerebroGrande.pause() } }
            Note("Son unos ${CerebroGrande.getting?.gb ?: "1,1 GB"}: mejor con wifi. Si se corta o cierras la app, sigue donde se quedó.", sk)
            return@NvCard
        }
        if (!CerebroGrande.hasClass()) {
            val ver = Ajustes.version()
            CardText("Cerebro grande", "Un modelo de lenguaje de verdad dentro del móvil, para charlar con Nova. Esta compilación de la app" + (if (ver.isNotEmpty()) " ($ver)" else "") + " no trae su motor.", sk)
            T(credits, 11.84f * sk.tk, sk.pal.muted); return@NvCard
        }
        if (!CerebroGrande.included() || !CerebroGrande.cpuOk()) {
            CardText("Cerebro grande", if (!CerebroGrande.included()) "Esta versión de la app no trae el motor del cerebro grande." else "El procesador de este móvil no es compatible con el cerebro grande (hace falta uno ARM de 64 bits de los últimos años).", sk)
            T(credits, 11.84f * sk.tk, sk.pal.muted); return@NvCard
        }
        val st = CerebroGrande.st()
        val ram = CerebroGrande.boxGb()
        val fits = CerebroGrande.fits()
        if (st == null) {
            val part = CerebroGrande.partMb(sel.id)
            CardText("Cerebro grande de $n", "Un modelo de lenguaje de verdad dentro de tu móvil: charla contigo con sus propias palabras, entiende peticiones raras, recuerda lo que le cuentas y puede ponerte una canción de tu música, hacerte un remix o apuntarse algo. No se inventa canciones ni datos: eso lo siguen haciendo tu biblioteca y Wikipedia. Funciona sin internet una vez descargado.", sk)
            if (fits.size > 1) CgSizes(fits, sel, sk) { pick = it }
            Note(cgNote(sel, fits.size), sk)
            RowWrap { HBtn(if (part > 0) "Seguir la descarga ($part MB ya bajados)" else "Descargar (${sel.gb})", sk, Modifier.spot("cg-bajar"), primary = true, kind = 1) { CerebroGrande.install(sel.id) } }
            Note("Mejor con wifi." + (if (ram in 1..5) " Tu móvil tiene $ram GB de memoria: puede ir lento, y conviene cerrar otras apps." else "") + " Va mejor junto con el cerebro de comprensión.", sk)
            T(credits, 11.84f * sk.tk, sk.pal.muted); return@NvCard
        }
        val chk = CerebroGrande.checkLine()
        CardText("Cerebro ${(cur ?: CerebroGrande.MODELS[0]).label.lowercase()} de $n", (if (CerebroGrande.fails >= 3) "**no ha podido arrancar en este móvil**" else if (CerebroGrande.ready()) "listo" else "se carga en cuanto le hablas") + CerebroGrande.wordsLabel() +
            " · ${Math.round(Json.d(st["size"], 1.1e9) / 1048576)} MB · sin internet" + (if (chk.isNotEmpty()) "\n$chk" else ""), sk)
        // (cambiar de tamaño: se descarga el otro y, al acabar, sustituye al de ahora)
        if (fits.size > 1) {
            CgSizes(fits, sel, sk) { pick = it }
            if (sel != cur) {
                Note(cgNote(sel, fits.size), sk)
                RowWrap { HBtn("Cambiar al ${sel.label.lowercase()} (${sel.gb})", sk, Modifier.spot("cg-cambiar"), primary = true, kind = 1) { CerebroGrande.install(sel.id) } }
            }
            val ms = Json.d(CerebroGrande.check()?.get("ms"))
            if (cur?.id == "enorme" && ms > 15000) Note("En tu móvil el muy grande va lento: te conviene el grande (2,5 GB).", sk)
        }
        var open by remember { mutableStateOf(false) }
        RowWrap {
            Toggle("Usar el cerebro grande", CerebroGrande.on(), sk) { CerebroGrande.setOn(!CerebroGrande.on()) }
            HBtn("Charlar para probar", sk, kind = 1) { open = !open; if (open) { CerebroGrande.fails = 0; CerebroGrande.init() } }
            HBtn(if (CerebroGrande.checking) "Comprobando…" else "Comprobar", sk, kind = 1) {
                if (!CerebroGrande.checking) {
                    CerebroGrande.fails = 0; Nativo.toast("Le hago tres preguntas: puede tardar un poco", 3000)
                    CerebroGrande.runCheck(false) { c -> Nativo.toast(if (c != null) "Contesta en ${Json.fixed(Json.d(c["ms"]) / 1000, 1).toString().replace('.', ',')} s de media" else "El cerebro grande no ha podido arrancar", 3600) }
                }
            }
            SureBtn(sk) { CerebroGrande.remove() }
        }
        if (open) {
            var text by remember { mutableStateOf("") }
            Column {
                TryForm(text, { text = it }, "Dile algo a $n", "Enviar", 200, sk) { CerebroGrande.tryIt(text.trim()) }
                Column(Modifier.padding(top = 8.dp)) {
                    val o = CerebroGrande.tryOut
                    when {
                        CerebroGrande.trying -> Note("Pensando…", sk)
                        o != null && o.o == null -> Note("No ha podido responder: ${o.err ?: ""}", sk)
                        o != null -> {
                            val m = o.o!!
                            T(CerebroGrande.safe(m["respuesta"], o.text).ifEmpty { "…" }, 15f * sk.tk, sk.pal.fg, Modifier.padding(bottom = 8.dp), weight = FontWeight.Bold)
                            Note("Acción: ${m["accion"]?.ifEmpty { null } ?: "?"}" + (m["detalle"]?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "") + (m["oferta"]?.takeIf { it.isNotEmpty() }?.let { " · ofrece: $it" } ?: "") + " · ${Json.fixed(o.ms / 1000.0, 1)} s", sk)
                        }
                    }
                }
            }
        }
        if (Ia.ready()) Note("Tienes clave de Claude: en la conversación normal Nova usa Claude, que es más listo. Aquí puedes probar el cerebro grande.", sk)
        T(credits, 11.84f * sk.tk, sk.pal.muted)
    }
}
