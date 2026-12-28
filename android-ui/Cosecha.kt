package __PACKAGE__

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/**
 * 9.0 beta 5 · Las letras que faltan, de una en una y sin prisa (LRCLIB es gratis y de todos): cuando se piden en «Buscar» o por la noche,
 * con el móvil cargando y con wifi ([OrbitaNoche]). Así cualquier canción se encuentra por un trozo de su letra, y al ponerla ya está.
 */
object Cosecha {
    private val main = Handler(Looper.getMainLooper()); private val uno = Executors.newSingleThreadExecutor()
    /** Cuántas canciones lleva miradas, de cuántas, y cuántas letras ha encontrado. */
    class Va(val hechas: Int, val total: Int, val halladas: Int)
    /** (null: parada) */
    var va by mutableStateOf<Va?>(null); private set
    @Volatile private var turno = 0

    /** Tus canciones de las que aún no se ha buscado la letra, delante las que más escuchas (no en el hilo de la pantalla). */
    fun faltan(): List<Track> {
        val ya = Store.claves("lyrics")
        return Biblio.visible().filter { !it.net && !it.demo && !it.mine && it.title.isNotBlank() && it.duration in 40.0..900.0 && !it.srcKey.startsWith("remix|") && it.id !in ya }.sortedByDescending { it.listenSec }
    }
    fun deNoche(): Boolean = Prefs.bool("letrasNoche", true)

    fun empieza() {
        if (va != null) return
        val mio = ++turno; va = Va(0, 0, 0)
        uno.execute {
            val l = faltan(); var h = 0; var n = 0; val mal = trae(l, { mio == turno }) { t, si -> n++; if (si) { h++; Buscar.letraNueva(t.id) }; val x = Va(n, l.size, h); main.post { if (mio == turno) va = x } }
            main.post { if (mio == turno) { va = null; Nativo.toast(if (mal) "No puedo conectar con LRCLIB para traer más letras. Prueba en un rato." else if (h == 0) "No he encontrado letras nuevas" else if (h == 1) "He traído una letra" else "He traído $h letras") } }
        }
    }
    fun para() { turno++; va = null }
    /** De noche: unas cuantas cada vez, y solo con una red que no se paga. */
    internal fun noche(ctx: Context, sigue: () -> Boolean) { if (deNoche() && sinCoste(ctx)) trae(faltan().take(80), sigue) { _, _ -> } }
    /** true si se ha dejado porque no hay manera de preguntar. */
    private fun trae(l: List<Track>, sigue: () -> Boolean, cada: (Track, Boolean) -> Unit): Boolean {
        var mal = 0
        for (t in l) {
            if (!sigue()) return false
            val r = Letras.trae(t); if (r < 0) { if (++mal >= 3) return true } else { mal = 0; cada(t, r > 0) }
            Thread.sleep(900)
        }
        return false
    }
    private fun sinCoste(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java); val c = cm?.getNetworkCapabilities(cm.activeNetwork)
        c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    } catch (e: Throwable) { false }
}
