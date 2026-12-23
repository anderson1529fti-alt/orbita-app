package __PACKAGE__

import java.util.Calendar

/**
 * Fase 4, parte 2 · «Tu año en Órbita»: las cuentas del año (lo que en la web hacía «recapStats»), la tarjeta de «Tú» y
 * el aviso de «Ahora» en diciembre.
 */
object Recap {
    val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    /** Lo de un año ([Memoria.anio]). */
    class Stats(val y: Int, a: Anual) {
        val sec = a.sec; val plays = a.plays; val radioSec = a.radioSec; val novaSec = a.novaSec; val tracks = a.tracks; val artists = a.artists
        val months = a.months; val hours = a.hours; val dows = a.dows; val nDays = a.nDays; val streak = a.racha; val bigDay = a.bigDay; val obs = a.obs; val first = a.first
        val nSongs get() = tracks.size
        val nArtists get() = artists.size
        val ok get() = plays >= 10 && sec >= 1800
    }

    /** El día (como número) de una hora: la medianoche de ese día, en días. */
    fun dayIdx(ts: Long): Long {
        val c = Calendar.getInstance(); c.timeInMillis = ts
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return Math.round(c.timeInMillis / 864e5)
    }
    fun fmtDia(ts: Long): String { val c = Calendar.getInstance(); c.timeInMillis = ts; return "${c.get(Calendar.DAY_OF_MONTH)} de ${MESES[c.get(Calendar.MONTH)]}" }

    /** Un número como lo escribe el móvil en español: con punto de los miles a partir de 10.000. */
    fun nES(n: Double): String {
        val v = Math.round(n)
        if (Math.abs(v) < 10000) return v.toString()
        val s = Math.abs(v).toString(); val sb = StringBuilder()
        for (i in s.indices) { if (i > 0 && (s.length - i) % 3 == 0) sb.append('.'); sb.append(s[i]) }
        return (if (v < 0) "-" else "") + sb
    }

    fun hours(s: Double): Pair<String, String> {
        if (s >= 36000) return nES(s / 3600) to "horas"
        if (s >= 3600) { val h = Math.round(s / 360) / 10.0; val t = if (h == Math.floor(h)) h.toLong().toString() else h.toString().replace('.', ','); return t to (if (h == 1.0) "hora" else "horas") }
        val m = Math.max(1L, Math.round(s / 60)); return m.toString() to (if (m == 1L) "minuto" else "minutos")
    }
    fun hoursTxt(s: Double): String { val (a, b) = hours(s); return "$a $b" }

    fun stats(y: Int): Stats = Stats(y, Memoria.anio(y))

    /** Qué año se enseña: este, o el anterior durante las primeras semanas de enero. */
    fun year(): Int {
        val c = Calendar.getInstance(); val y = c.get(Calendar.YEAR)
        return if (c.get(Calendar.MONTH) == 0 && c.get(Calendar.DAY_OF_MONTH) <= 20 && stats(y - 1).ok) y - 1 else y
    }

    /** El aviso de «Ahora» («Tu año en Órbita ya está listo»): en diciembre y a primeros de enero, una vez por año. */
    fun hint(): Pair<String, String>? {
        val c = Calendar.getInstance(); val y = year(); val s = stats(y)
        val season = c.get(Calendar.MONTH) == 11 || (c.get(Calendar.MONTH) == 0 && c.get(Calendar.DAY_OF_MONTH) <= 20)
        if (!(season && s.ok && Prefs.num("recapSeen", 0.0).toInt() != y && Prefs.num("recapHintOff", 0.0).toInt() != y)) return null
        return "Tu $y en Órbita ya está listo" to "${hoursTxt(s.sec)} de música, tu canción del año y mucho más. ${Nova.name()} te lo cuenta."
    }

    /** «openRecap»: el resumen del año, en su ventana. */
    fun open(y0: Int) {
        val y = if (y0 > 0) y0 else year()
        val s = stats(y)
        if (!s.ok) { Ordenes.say("Todavía no tengo bastante para tu resumen de $y. Escucha un poco más y te lo preparo."); return }
        Prefs.set("recapSeen", y)
        showY = y
        RcWin.start(s)
        Nativo.onHome()
    }
    /** El año que está abierto en la ventana. */
    var showY = 0
}
