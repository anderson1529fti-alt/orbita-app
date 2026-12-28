package __PACKAGE__

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 9.0 beta 6 · El cielo que hay a cada hora, para dibujar la noche encima: a qué hora sale y se pone el sol ese día, y de qué color está. Sin
 * preguntar dónde estás: se sabe, más o menos, por la hora que lleva el móvil. Sin nada de Android (pruebas/noche).
 */
internal object Cielo {
    /** El color de arriba y el de abajo, y cuánto se ven las estrellas (de 0 a 1). */
    class Luz(val arriba: Int, val abajo: Int, val estrellas: Float)

    /** La hora del día de un momento: 21,5 son las nueve y media de la noche. */
    fun hora(ms: Long, tz: TimeZone): Double { val c = Calendar.getInstance(tz); c.timeInMillis = ms; return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0 + c.get(Calendar.SECOND) / 3600.0 }

    // (la ciudad de cada huso, en grados: cuánto al norte y cuánto al este)
    private val DONDE = mapOf("Europe/Madrid" to (40.4 to -3.7), "Atlantic/Canary" to (28.1 to -15.4), "America/Caracas" to (10.5 to -66.9), "America/Bogota" to (4.7 to -74.1), "America/Lima" to (-12.0 to -77.0), "America/Guayaquil" to (-2.2 to -79.9),
        "America/La_Paz" to (-16.5 to -68.1), "America/Santiago" to (-33.4 to -70.7), "America/Argentina/Buenos_Aires" to (-34.6 to -58.4), "America/Buenos_Aires" to (-34.6 to -58.4), "America/Montevideo" to (-34.9 to -56.2), "America/Asuncion" to (-25.3 to -57.6),
        "America/Mexico_City" to (19.4 to -99.1), "America/Monterrey" to (25.7 to -100.3), "America/Guatemala" to (14.6 to -90.5), "America/El_Salvador" to (13.7 to -89.2), "America/Tegucigalpa" to (14.1 to -87.2), "America/Managua" to (12.1 to -86.3),
        "America/Costa_Rica" to (9.9 to -84.1), "America/Panama" to (9.0 to -79.5), "America/Havana" to (23.1 to -82.4), "America/Santo_Domingo" to (18.5 to -69.9), "America/Puerto_Rico" to (18.5 to -66.1), "America/Sao_Paulo" to (-23.5 to -46.6),
        "America/New_York" to (40.7 to -74.0), "America/Chicago" to (41.9 to -87.6), "America/Denver" to (39.7 to -105.0), "America/Los_Angeles" to (34.0 to -118.2), "Europe/London" to (51.5 to -.1), "Europe/Lisbon" to (38.7 to -9.1), "Europe/Paris" to (48.9 to 2.3),
        "Europe/Rome" to (41.9 to 12.5), "Europe/Berlin" to (52.5 to 13.4), "Europe/Brussels" to (50.8 to 4.4), "Europe/Amsterdam" to (52.4 to 4.9), "Europe/Zurich" to (47.4 to 8.5))
    /** A qué hora sale el sol ese día y a qué hora se pone. */
    fun sol(ms: Long, tz: TimeZone): Pair<Double, Double> {
        val c = Calendar.getInstance(tz); c.timeInMillis = ms; val n = c.get(Calendar.DAY_OF_YEAR); val g = PI / 180; val d = -23.44 * cos(2 * PI * (n + 10) / 365) * g; val b = 2 * PI * (n - 81) / 365
        val verano = tz.useDaylightTime(); val luz = tz.getOffset(ms) / 3.6e6; val fijo = tz.rawOffset / 3.6e6; val sitio = DONDE[tz.id]
        // (donde se cambia la hora es que el sol cambia mucho: a media altura; en julio, si es en el norte. Si no, cerca del ecuador)
        val norte = sitio?.first ?: if (!verano) 12.0 else { val j = Calendar.getInstance(tz); j.set(c.get(Calendar.YEAR), Calendar.JULY, 1); if (tz.getOffset(j.timeInMillis) > tz.rawOffset) 42.0 else -36.0 }
        val medio = (if (sitio != null) 12 - sitio.second / 15 + luz else 12.6 + luz - fijo) - (9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)) / 60
        val media = acos(((sin(-.833 * g) - sin(norte * g) * sin(d)) / (cos(norte * g) * cos(d))).coerceIn(-1.0, 1.0)) / g / 15
        return medio - media to medio + media
    }

    // Lo que falta para que salga el sol o lo que hace que se ha puesto (por debajo de cero, de noche; por encima, de día), en horas, y cómo está
    // entonces el cielo. Oscuros también de día: encima van la curva, que da luz, y las portadas
    private class Rato(val u: Double, val arriba: Int, val abajo: Int, val estrellas: Float)
    private val RATOS = listOf(Rato(-1.7, 0x05040E, 0x130F30, 1f), Rato(-1.05, 0x0A0A24, 0x2B1D50, .72f), Rato(-.5, 0x14143A, 0x6A3068, .34f), Rato(0.0, 0x1F2050, 0xC4603C, .06f), Rato(.7, 0x1C3A6B, 0x9C7470, 0f), Rato(1.7, 0x17386B, 0x3E7DBB, 0f))
    /** El cielo a la hora [h], si el sol [sale] y se [pone] a esas. */
    fun de(h: Double, sale: Double, pone: Double): Luz {
        fun lejos(a: Double, b: Double): Double { val x = abs(a - b) % 24; return min(x, 24 - x) }
        val x = ((h - sale) % 24 + 24) % 24; val dia = x < pone - sale; val u = min(lejos(h, sale), lejos(h, pone)) * if (dia) 1 else -1
        val b = RATOS.indexOfFirst { it.u >= u }; if (b == 0 || b < 0) { val r = if (b == 0) RATOS[0] else RATOS.last(); return Luz(r.arriba, r.abajo, r.estrellas) }
        val p = RATOS[b - 1]; val q = RATOS[b]; val k = ((u - p.u) / (q.u - p.u)).toFloat(); return Luz(entre(p.arriba, q.arriba, k), entre(p.abajo, q.abajo, k), p.estrellas + (q.estrellas - p.estrellas) * k)
    }
    private fun entre(a: Int, b: Int, k: Float): Int { var r = 0; for (s in intArrayOf(16, 8, 0)) { val x = (a shr s) and 255; val y = (b shr s) and 255; r = r or ((x + (y - x) * k).roundToInt() shl s) }; return r }
}
