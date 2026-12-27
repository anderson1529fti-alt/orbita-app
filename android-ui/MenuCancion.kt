package __PACKAGE__

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * 6.2 · El menú «⋮» de la canción (en «Ahora suena»): añadirla a una lista, compartirla, el visualizador pequeño, la
 * velocidad, ponerla de tono de llamada, el temporizador, ocultarla o borrarla. Con el aspecto de las ventanas de Órbita.
 */
internal object MenuCancion {
    /** La canción del menú. */
    var id by mutableStateOf("")
    /** «del» mientras se pide que toques otra vez para borrar. */
    var armed by mutableStateOf("")
    /** La velocidad de lo que suena (1 = la normal): no se guarda, al cerrar Órbita vuelve a 1. */
    var speed by mutableFloatStateOf(1f); private set
    var newName by mutableStateOf("")
    val SPEEDS = listOf(0.5f, 0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 2f)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun open(id: String) { this.id = id; armed = ""; newName = ""; Toque.tick(); Ventanas.open("more") }
    fun track(): Track? = Lib.byId(id) ?: Player.current()?.takeIf { it.id == id }
    /** Cierra el menú y abre otra ventana. */
    fun go(next: String) { Ventanas.gone("more"); Ventanas.open(next) }
    fun x(v: Float): String = (if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString().replace('.', ',')) + "×"

    fun changeSpeed(v: Float) {
        speed = v
        NovaCore.setSpeed(v)
        Ventanas.gen++
    }

    // ---------------------------------------------------------------- añadir a una lista
    fun addTo(pl: Map<String, Any?>) {
        val t = track() ?: return
        val name = Json.s(pl["name"])
        val ids = (Json.list(pl["trackIds"]) ?: emptyList()).map { Json.s(it) }
        if (t.id in ids) { Nativo.toast("Ya está en «$name»"); Ventanas.gone("addlist"); return }
        val m = LinkedHashMap(pl); m["trackIds"] = ids + t.id; m["updatedAt"] = System.currentTimeMillis()
        Listas.put(m)
        Nativo.toast("Añadida a «$name»")
        Ventanas.gone("addlist")
    }
    fun newList() {
        val t = track() ?: return
        val n = newName.trim().take(60); if (n.isEmpty()) return
        Listas.saveIds(n, listOf(t.id))
        newName = ""
        Ventanas.gone("addlist")
    }

    private fun safeName(t: Track): String = (t.title.ifEmpty { "cancion" } + if (t.artist.isNotEmpty() && t.artist != "Artista desconocido") " - " + t.artist else "")
        .replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().take(80).ifEmpty { "cancion" }
    private fun ext(t: Track, src: String): String {
        val e = if (src.startsWith("content://")) "" else File(src).extension
        if (e.isNotEmpty() && e.length <= 5) return e.lowercase()
        return when {
            t.mime.contains("mpeg") -> "mp3"; t.mime.contains("mp4") || t.mime.contains("aac") || t.mime.contains("m4a") -> "m4a"
            t.mime.contains("flac") -> "flac"; t.mime.contains("ogg") -> "ogg"; t.mime.contains("opus") -> "opus"; t.mime.contains("wav") -> "wav"
            else -> "mp3"
        }
    }
    private fun mime(t: Track, e: String): String = t.mime.ifEmpty {
        when (e) { "mp3" -> "audio/mpeg"; "m4a", "aac" -> "audio/mp4"; "flac" -> "audio/flac"; "ogg", "oga" -> "audio/ogg"; "opus" -> "audio/opus"; "wav" -> "audio/wav"; else -> "audio/*" }
    }
    private fun input(src: String): java.io.InputStream? {
        val a = Nativo.act ?: return null
        return if (src.startsWith("content://")) a.contentResolver.openInputStream(Uri.parse(src)) else File(src).inputStream()
    }

    // ---------------------------------------------------------------- compartir
    fun share(t: Track) {
        val a = Nativo.act ?: return
        if (t.net) {
            // (de internet: el nombre, y el enlace si es un vídeo)
            val txt = t.title + (if (t.artist.isNotEmpty()) " — " + t.artist else "") + (if (t.kind == "yt" && t.url.isNotEmpty()) "\n" + t.url else "")
            try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt), "Compartir")) } catch (e: Throwable) { Nativo.toast("No he podido compartirla") }
            return
        }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de esta canción."); return }
        Biblio.io.execute {
            try {
                val e = ext(t, src); val mt = mime(t, e)
                val uri: Uri = if (src.startsWith("content://")) Uri.parse(src) else {
                    // (las importadas viven dentro de la app: se comparte una copia que se borra sola en una hora)
                    val dir = File(a.cacheDir, "compartir"); dir.mkdirs()
                    dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete() }
                    val f = File(dir, safeName(t) + "." + e); File(src).copyTo(f, overwrite = true)
                    androidx.core.content.FileProvider.getUriForFile(a, a.packageName + ".fileprovider", f)
                }
                main.post {
                    try {
                        val send = Intent(Intent.ACTION_SEND).setType(mt).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TITLE, t.title)
                        send.clipData = android.content.ClipData.newRawUri(t.title, uri); send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        val ch = Intent.createChooser(send, "Compartir «${t.title}»"); ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        a.startActivity(ch)
                    } catch (x: Throwable) { Nativo.toast("No he podido compartirla", 3800) }
                }
            } catch (x: Throwable) { Nativo.toast("No he podido compartirla", 3800) }
        }
    }

    // ---------------------------------------------------------------- tono de llamada
    /**
     * Se guarda una copia en la carpeta de tonos del móvil (Tonos › Orbita) y se abren los ajustes de sonido para
     * elegirla: así no hace falta darle a Órbita permiso para cambiar los ajustes del sistema.
     */
    @android.annotation.SuppressLint("NewApi", "InlinedApi")
    fun ringtone(t: Track) {
        val a = Nativo.act ?: return
        if (Build.VERSION.SDK_INT < 29) { Nativo.toast("Para ponerla de tono hace falta Android 10 o más nuevo.", 4200); return }
        val src = Lib.src(t) ?: run { Nativo.toast("No encuentro el archivo de esta canción."); return }
        Nativo.toast("Preparando el tono…", 1600)
        Biblio.io.execute {
            try {
                val e = ext(t, src); val mt = mime(t, e)
                val file = safeName(t) + "." + e
                val dir = Environment.DIRECTORY_RINGTONES + "/Orbita/"
                val cr = a.contentResolver
                val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                // (si ya se puso antes, la misma)
                var uri: Uri? = null
                cr.query(base, arrayOf(MediaStore.Audio.Media._ID), MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?", arrayOf(file, dir), null)?.use { c ->
                    if (c.moveToFirst()) uri = android.content.ContentUris.withAppendedId(base, c.getLong(0))
                }
                if (uri == null) {
                    val v = ContentValues()
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, file); v.put(MediaStore.MediaColumns.MIME_TYPE, mt); v.put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
                    v.put(MediaStore.MediaColumns.TITLE, t.title); v.put(MediaStore.Audio.Media.IS_RINGTONE, 1); v.put(MediaStore.Audio.Media.IS_MUSIC, 0)
                    v.put(MediaStore.Audio.Media.IS_NOTIFICATION, 0); v.put(MediaStore.Audio.Media.IS_ALARM, 0); v.put(MediaStore.MediaColumns.IS_PENDING, 1)
                    val u = cr.insert(base, v) ?: throw IllegalStateException("insert")
                    try {
                        val ok = cr.openOutputStream(u)?.use { out -> input(src)?.use { it.copyTo(out); true } ?: false } ?: false
                        if (!ok) throw IllegalStateException("copia")
                        val d = ContentValues(); d.put(MediaStore.MediaColumns.IS_PENDING, 0); cr.update(u, d, null, null)
                    } catch (x: Throwable) { try { cr.delete(u, null, null) } catch (ignored: Throwable) { }; throw x }
                    uri = u
                }
                val done = uri!!
                main.post {
                    if (android.provider.Settings.System.canWrite(a)) {
                        try { android.media.RingtoneManager.setActualDefaultRingtoneUri(a, android.media.RingtoneManager.TYPE_RINGTONE, done); Nativo.toast("«${t.title}» es tu tono de llamada", 4200); return@post } catch (ignored: Throwable) { }
                    }
                    Nativo.toast("Lista. Elige «${t.title}» en Tono de llamada (está en Tonos › Orbita)", 7000)
                    try { a.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) } catch (ignored: Throwable) { }
                }
            } catch (x: Throwable) { Nativo.toast("No he podido ponerla de tono", 3800) }
        }
    }

    // ---------------------------------------------------------------- ocultar y borrar
    fun hide(t: Track) { Ventanas.gone("more"); Biblio.delete(t.id) }

    /** Del móvil: Android pregunta antes de borrar el archivo; si dices que sí, también sale de Órbita. */
    @android.annotation.SuppressLint("NewApi")
    fun deleteFromPhone(t: Track) {
        val a = Nativo.act as? androidx.activity.ComponentActivity ?: return
        Ventanas.gone("more")
        if (Build.VERSION.SDK_INT < 30 || t.uri.isEmpty()) { Nativo.toast("En este móvil solo se puede quitar de Órbita (el archivo sigue ahí).", 4200); return }
        try {
            val pi = MediaStore.createDeleteRequest(a.contentResolver, listOf(Uri.parse(t.uri)))
            Actos.launch(a, androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
                androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build()) { r ->
                if (r.resultCode == android.app.Activity.RESULT_OK) { Biblio.delete(t.id); Nativo.toast("Canción borrada del móvil") }
            }
        } catch (x: Throwable) { Nativo.toast("No he podido borrarla", 3800) }
    }

    fun deleteMine(t: Track) {
        if (armed != "del") { armed = "del"; Toque.tick(); return }
        armed = ""; Ventanas.gone("more"); Biblio.delete(t.id)
    }
}

// ---------------------------------------------------------------- iconos (trazos de 24 × 24, como los de la app)
internal const val M_MORE = "M12 5h.01M12 12h.01M12 19h.01"
private const val M_LIST = "M4 6h11M4 12h11M4 18h7M18 13v7M14.5 16.5h7"
private const val M_SHARE = "M4 13v6a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-6M12 3v12M7 8l5-5 5 5"
private const val M_VIZ = "M4 10v4M8 6v12M12 9v6M16 4v16M20 10v4"
private const val M_SPEED = "M12 14l4.5-4.5M4.6 18.5a9 9 0 1 1 14.8 0"
private const val M_BELL = "M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 20.5a2 2 0 0 0 4 0"
private const val M_MOON = "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"
private const val M_HIDE = "M3 3l18 18M10.6 6.1A9.8 9.8 0 0 1 12 6c5 0 9 6 9 6a16 16 0 0 1-2.6 3.2M6.6 7.6A16 16 0 0 0 3 12s4 6 9 6c1.5 0 2.9-.4 4.1-1"
private const val M_TRASH = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"

/** (para las pruebas) el nombre de cada renglón del menú, por su icono. */
private fun spotName(icon: String): String = when (icon) {
    M_LIST -> "list"; I_REMIX -> "remix"; I_PRODUCTOR -> "nova"; I_LINEA -> "retocar"; I_CABINA -> "estudio"; I_KARAOKE -> "karaoke"; M_SHARE -> "share"; M_VIZ -> "viz"; M_SPEED -> "speed"; M_BELL -> "ring"; M_MOON -> "sleep"; M_HIDE -> "hide"; M_TRASH -> "del"; else -> "x"
}

/** Un renglón del menú: su icono, lo que hace y, a la derecha, cómo está (si hace falta). */
@Composable
private fun MenuItem(sk: Skin, icon: String, text: String, tag: String = "", danger: Boolean = false, onClick: () -> Unit) {
    val p = sk.pal
    val c = if (danger) p.bad else p.fg
    Row(Modifier.cascadeNext(15).fillMaxWidth().clip(sk.r(12f)).press(0.97f, feel = true, onClick = onClick).spot("menu-" + spotName(icon)).semantics { contentDescription = text }.padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Ico(icon, 20f, if (danger) p.bad else p.muted, sw = 2f)
        // (9.0 beta 4 · lo que hace el botón se lee siempre entero: si no caben los dos, se corta lo de la derecha)
        T(text, 15.5f * sk.tk, c, weight = FontWeight.Bold, maxLines = 1)
        if (tag.isNotEmpty()) T(tag, 12.5f * sk.tk, p.muted, Modifier.weight(1f), family = Mono, weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.End)
    }
}

/** La canción del menú. (9.0 · si se acaba de borrar, la última que hubo: su ventana se está yendo y aún se ve) */
@Composable
private fun laDelMenu(ventana: String): Track? {
    val ult = remember { arrayOfNulls<Track>(1) }; val t = MenuCancion.track(); if (t != null) ult[0] = t else LaunchedEffect(Unit) { Ventanas.gone(ventana) }
    return ult[0]
}

/** El menú «⋮». */
@Composable
internal fun MoreWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
    val t = laDelMenu("more") ?: return
    Modal(sk, "Opciones de la canción", { Ventanas.gone("more") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cover(Player.uiTrack(t), sk, 52f, 10f)
            Column(Modifier.weight(1f)) {
                T(t.title, 16.8f * sk.tk, p.fg, weight = FontWeight.ExtraBold, maxLines = 2, lh = 1.2f)
                if (t.artist.isNotEmpty()) T(t.artist, 13.6f * sk.tk, p.muted, maxLines = 1)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            val cur = Player.current()
            val local = !t.net && !t.demo
            if (!t.net) MenuItem(sk, M_LIST, "Añadir a una lista") { MenuCancion.go("addlist") }
            if (!t.demo) MenuItem(sk, M_SHARE, "Compartir") { Ventanas.gone("more"); MenuCancion.share(t) }
            if (Remix.usable(t)) MenuItem(sk, I_REMIX, "Crear un remix", "con otra tuya") { Ventanas.gone("more"); Remix.open(t.id) }
            // (8.2 beta 4 · el productor: con esta canción, Nova lo hace todo sola; y un remix suyo se retoca por secciones)
            if (Remix.usable(t)) MenuItem(sk, I_PRODUCTOR, "Que lo haga ${Nova.name()}") { Ventanas.gone("more"); Remix.open(t.id, nova = true) }
            // (8.2 beta 5 · el Estudio, con cualquier canción: dentro se añaden más)
            if (Remix.usable(t)) MenuItem(sk, I_CABINA, "Abrir en el Estudio") { Ventanas.gone("more"); Cabina.open(listOf(t.id)) }
            // (8.3 beta 3 · el karaoke: la canción sin su voz y la letra en grande)
            if (Karaoke.usable(t)) MenuItem(sk, I_KARAOKE, "Cantar en karaoke") { Ventanas.gone("more"); Karaoke.open(t) }
            if (t.srcKey.startsWith("remix|") && Remix.tieneProyecto(t.id)) MenuItem(sk, I_LINEA, "Retocar por secciones") { Ventanas.gone("more"); Remix.abreProyecto(t.id) }
            if (t.kind != "yt") MenuItem(sk, M_VIZ, "Visualizador", if (MiniVisual.on()) (MiniVisual.STYLES.firstOrNull { it.first == MiniVisual.style() }?.second ?: "") else "Apagado") { MenuCancion.go("miniviz") }
            if (cur != null && !cur.net) MenuItem(sk, M_SPEED, "Velocidad", MenuCancion.x(MenuCancion.speed)) { MenuCancion.go("speed") }
            if (local) MenuItem(sk, M_BELL, "Poner de tono de llamada") { Ventanas.gone("more"); MenuCancion.ringtone(t) }
            val left = Player.sleepLeft(); val mins = if (left != null && left > 0) ((left + 59999) / 60000).toInt() else 0
            MenuItem(sk, M_MOON, "Temporizador", if (mins > 0) "$mins min" else "") { MenuCancion.go("sleep") }
            if (t.dev) {
                MenuItem(sk, M_HIDE, "Ocultar en Órbita", "sigue en el móvil") { MenuCancion.hide(t) }
                MenuItem(sk, M_TRASH, "Borrar del móvil", danger = true) { MenuCancion.deleteFromPhone(t) }
            } else if (local) {
                MenuItem(sk, M_TRASH, if (MenuCancion.armed == "del") "¿Seguro? Toca otra vez para borrarla" else "Borrar", danger = true) { MenuCancion.deleteMine(t) }
            }
        }
    }
}

/** «Añadir a una lista»: las tuyas (toca una) o una nueva con esta canción. */
@Composable
internal fun AddListWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    val t = laDelMenu("addlist") ?: return
    val lists = Listas.all().toList()
    Modal(sk, "Añadir a una lista", { Ventanas.gone("addlist") }) {
        H2("Añadir a una lista", sk)
        if (lists.isEmpty()) Note("Aún no tienes listas. Crea una con esta canción:", sk)
        for (pl in lists.takeLast(40).reversed()) {
            val name = Json.s(pl["name"]).ifEmpty { "Sin nombre" }
            val ids = (Json.list(pl["trackIds"]) ?: emptyList()).map { Json.s(it) }
            val has = t.id in ids
            val shape = sk.r(12f)
            Row(Modifier.cascadeNext().fillMaxWidth().clip(shape).background(hole(.28f)).border(sk.b, if (has) p.accent else p.line, shape)
                .press(0.97f, feel = true) { MenuCancion.addTo(pl) }.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                T(name, 15f * sk.tk, p.fg, Modifier.weight(1f), weight = FontWeight.Bold, maxLines = 1)
                T(if (has) "ya está" else "${ids.size} ${if (ids.size == 1) "canción" else "canciones"}", 12.5f * sk.tk, if (has) p.accent else p.muted, maxLines = 1)
            }
        }
        var foco by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth().caja(foco, sk, 11f, hole(.4f)).padding(horizontal = 13.dp, vertical = 11.dp)) {
            if (MenuCancion.newName.isEmpty()) T("Nombre de una lista nueva", 15f * sk.tk, p.faint, maxLines = 1)
            BasicTextField(MenuCancion.newName, { MenuCancion.newName = it.take(60) }, Modifier.fillMaxWidth().onFocusChanged { foco = it.isFocused }.semantics { contentDescription = "Nombre de la lista nueva" },
                textStyle = style(15f * sk.tk, p.fg), singleLine = true, cursorBrush = SolidColor(p.accent))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Cancelar") { Ventanas.gone("addlist") }
            SmallBtn(sk, "Crear lista", primary = true, enabled = MenuCancion.newName.isNotBlank()) { MenuCancion.newList() }
        }
    }
}

/** «Velocidad»: más deprisa o más despacio, sin cambiar el tono. */
@Composable
internal fun SpeedWindow(sk: Skin) {
    @Suppress("UNUSED_VARIABLE") val g = Ventanas.gen
    Modal(sk, "Velocidad", { Ventanas.gone("speed") }) {
        H2("Velocidad", sk)
        Note("Cambia la velocidad sin cambiar el tono. Al cerrar Órbita vuelve a la normal.", sk)
        Chips { for (v in MenuCancion.SPEEDS) Chip(MenuCancion.x(v), MenuCancion.speed == v, sk) { MenuCancion.changeSpeed(v) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (MenuCancion.speed != 1f) Box(Modifier.asoma(1f)) { SmallBtn(sk, "Normal") { MenuCancion.changeSpeed(1f) } }
            SmallBtn(sk, "Listo", primary = true) { Ventanas.gone("speed") }
        }
    }
}

/** «Visualizador»: el de la barra de reproducción (encendido o no, y con qué estilo, viéndolos moverse). */
@Composable
internal fun MiniVizWindow(sk: Skin) {
    val p = sk.pal
    @Suppress("UNUSED_VARIABLE") val vn = Ver.n
    val on = MiniVisual.on(); val cur = MiniVisual.style()
    Modal(sk, "Visualizador", { Ventanas.gone("miniviz") }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            H2("Visualizador", sk, Modifier.weight(1f))
            Toggle(if (on) "Encendido" else "Apagado", on, sk) { MiniVisual.set(!on) }
        }
        Note("La barra de reproducción se mueve con lo que suena, y lo que ya ha sonado va con tus colores. Toca el estilo que más te guste (apagado, vuelve la línea de siempre):", sk)
        for (row in MiniVisual.STYLES.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((id, label) in row) {
                val sel = on && id == cur; val k by animateFloatAsState(if (sel) 1f else 0f, tween(Mov.ms(Mov.nivel(), 200), easing = CURVA), label = "estilo")
                val shape = sk.r(14f)
                Column(Modifier.cascadeNext().weight(1f).clip(shape).background(hole(.3f)).border(sk.b * (1f + k), lerp(p.line2, p.accent, k), shape)
                    .press(0.96f, feel = true) { MiniVisual.pick(id) }.spot("miniviz-$id").semantics { contentDescription = "Estilo $label" }.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VisualSeek(sk, id, 0.42f, false, Modifier.fillMaxWidth().height(38.dp), demo = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sel) Box(Modifier.asoma(de = .2f).size(7.dp).clip(CircleShape).background(p.accent))
                        T(label, 13.6f * sk.tk, if (sel) p.fg else p.muted, weight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            SmallBtn(sk, "Listo", primary = true) { Ventanas.gone("miniviz") }
        }
    }
}
