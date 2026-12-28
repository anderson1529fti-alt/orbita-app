package __PACKAGE__

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// 9.0 beta 5 · Las fotos de la app (las portadas, los logos de las radios, las imágenes de los vídeos): de dónde se leen, a qué tamaño y quién las enseña.
// Antes había tres maneras de pedirlas, y las de internet bajaban de una en una por el mismo hilo que lo demás. Cuáles se quedan en la memoria: Portadas.kt.

private val artMain = Handler(Looper.getMainLooper())
/** Las que están en el móvil y, aparte, las de internet: que una que tarda en bajar no deje esperando a las otras. */
private val deAqui = Executors.newFixedThreadPool(2)
private val deFuera = Executors.newFixedThreadPool(3)

/** Con qué nombre se guarda la de [u] para verla a [lado] dp: las grandes salen de otro archivo y van aparte. */
private fun llavePortada(u: String, lado: Int) = if (lado > 76) "$u|L" else u
/** De las que se estaban enseñando, cuántas veces ha cambiado cada una: así su sitio pide la nueva, también si la de antes aún venía de camino. */
private val cambiadas = mutableStateMapOf<String, Int>()

/**
 * La foto de [u] (una canción o una dirección de internet) para enseñarla a [lado] dp. Si falta, o la que hay es más pequeña, la pide; y mientras llega,
 * da la que haya de la misma (con [justa], no). Lo que se está enseñando no se suelta de la memoria. Sin [u], nada.
 */
@Composable
internal fun portadaDe(u: String, lado: Int, justa: Boolean = false): ImageBitmap? {
    if (u.isEmpty()) return null
    val k = llavePortada(u, lado); val otra = if (k == u) "$u|L" else u; val d = LocalDensity.current.density
    // (así solo se repinta el sitio de la que llega, y no todos los que tienen portada)
    val foto by remember(k) { derivedStateOf { UiState.covers[k] ?: if (justa) null else UiState.covers[otra] } }; val vez by remember(k) { derivedStateOf { cambiadas[k] ?: 0 } }
    DisposableEffect(k, lado, foto == null, vez) {
        UiState.portadas.ve(k); needArt(u, lado, d, siSeVe = true)
        onDispose { UiState.portadas.deja(k) }
    }
    return foto
}

/** Pide la foto de [u] para verla a [lado] dp. Con [siSeVe], si al ir a leerla ya no está en la pantalla (una lista que pasa deprisa) se deja. */
internal fun needArt(u: String, lado: Int, density: Float, siSeVe: Boolean = false) {
    if (u.isEmpty()) return
    val k = llavePortada(u, lado); val web = u.startsWith("http")
    val px = max(32, ((if (web || k != u) lado else max(lado, 66)) * density).roundToInt())
    val n = UiState.portadas.pide(k, px); if (n > 0) trae(Pedida(u, k, n, px, lado, density, siSeVe, if (web) null else Lib.byId(u)))
}
private class Pedida(val u: String, val k: String, val n: Int, val px: Int, val lado: Int, val d: Float, val siSeVe: Boolean, val t: Track?) {
    val deFuera = t?.net ?: u.startsWith("http")
    fun archivo(): File? = when {
        t == null -> Online.cachedImage(u)
        t.net -> Online.cachedImage(if (k != u) t.artBig.ifEmpty { t.art } else t.art.ifEmpty { t.artBig })
        k != u -> Lib.bigCoverFile(t)
        else -> Lib.coverFile(t)
    }
}
private fun trae(q: Pedida) {
    (if (q.deFuera) deFuera else deAqui).execute {
        val p = UiState.portadas
        if (q.siSeVe && !p.seVe(q.k)) { artMain.post { if (p.seVe(q.k)) trae(q) else p.falla(q.k, q.n) }; return@execute }
        val f = try { q.archivo()?.let { lee(it, q.px) } } catch (t: Throwable) { null }
        f?.first?.prepareToDraw()   // (a la tarjeta gráfica ya, y no en el primer fotograma en que se vea)
        if (f != null) artMain.post { llega(q, f.first, f.second) }
        // (sin conexión, o no se lee: al minuto se prueba otra vez)
        else artMain.postDelayed({ p.falla(q.k, q.n); if (p.seVe(q.k)) needArt(q.u, q.lado, q.d, true) }, 60000)
    }
}
private fun llega(q: Pedida, b: Bitmap, lado: Int) {
    val fuera = UiState.portadas.entra(q.k, q.n, lado, b.allocationByteCount.toLong(), fijas()) ?: return
    UiState.covers[q.k] = b.asImageBitmap(); for (x in fuera) UiState.covers.remove(x)
}
/** Las de lo que suena no se sueltan nunca: las usan también el disco, el fondo y los visualizadores. */
private fun fijas(): Set<String> { val a = Bar.track?.id ?: ""; val b = Viz.art; return setOf(a, "$a|L", b, "$b|L") }

/** La foto de un archivo, reducida al tamaño al que se va a ver (sin deformarla), y para qué tamaño vale: si está entera, para cualquiera. */
private fun lee(f: File, lado: Int): Pair<Bitmap, Int>? {
    val o = BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.path, o); if (o.outWidth <= 0 || o.outHeight <= 0) return null
    var s = 1; while (min(o.outWidth, o.outHeight) / (s * 2) >= lado) s *= 2
    val q = BitmapFactory.Options(); q.inSampleSize = s; val b = BitmapFactory.decodeFile(f.path, q) ?: return null
    val m = min(b.width, b.height); if (m <= lado * 1.15f) return b to (if (s == 1) Portadas.ENTERA else lado)
    val e = lado.toFloat() / m; val c = Bitmap.createScaledBitmap(b, max(1, (b.width * e).roundToInt()), max(1, (b.height * e).roundToInt()), true)
    if (c !== b) b.recycle(); return c to lado
}

/** Ha cambiado la portada de una canción: fuera la de antes (también la desenfocada del fondo). Lo que la esté enseñando pide la nueva. */
internal fun olvidaPortada(id: String) { for (k in listOf(id, "$id|L")) { UiState.portadas.olvida(k); UiState.covers.remove(k); if (UiState.portadas.seVe(k)) cambiadas[k] = (cambiadas[k] ?: 0) + 1 }; olvidaBorrosa(id); VizCtl.olvidaColores(id) }
/** Android va justo de memoria, o la app ya no se ve: fuera todas las que no están en la pantalla. */
internal fun sueltaPortadas() { for (k in UiState.portadas.suelta(fijas())) UiState.covers.remove(k) }
/** De cero. */
internal fun vaciaPortadas() { UiState.portadas.vacia(); UiState.covers.clear() }
