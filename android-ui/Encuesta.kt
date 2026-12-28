package __PACKAGE__

import kotlin.math.max

/**
 * 9.0 beta 6 · Un cambio que ha hecho Nova de una canción ([a]) a otra ([b]): cómo fue (como en [Voto]) y [acaba]: el segundo de la nueva en que ya se ha
 * oído entero. (Sin nada de Android: se prueba en pruebas/mezcla/paladar.sh.)
 */
internal class CambioOido(val a: String, val b: String, val clase: Int, val dur: Double, val aire: Int, val rasgos: FloatArray, val acaba: Double) {
    fun voto(ts: Long, gusta: Boolean, porque: Int = 0) = Voto(ts, a, b, clase, dur, aire, rasgos, gusta, porque)
    companion object {
        /** Lo que se espera después, para oír cómo ha quedado (s). */
        const val RESPIRO = 1.2
        /** La nueva pasa a ser la que suena en su segundo [en], cuando de los [xf] que dura el cambio van [marca] (−1: la mitad); hasta que acaba va a [vel]. */
        fun acaba(en: Double, xf: Double, marca: Double, vel: Double): Double = en + max(0.0, xf - (if (marca >= 0) marca else xf / 2)) * vel + RESPIRO
    }
}

/**
 * Cuándo se pregunta «¿Qué tal este cambio?»: de vez en cuando ([Paladar.pregunta]), justo cuando el cambio se ha oído entero, y si no hay nada encima; si lo
 * hay, espera un poco. Si no contestas, cada vez pregunta menos. [desde]: los cambios que van desde la última; [calladas]: las seguidas sin respuesta.
 */
internal class Encuesta(desde: Int = 0, calladas: Int = 0) {
    var desde = desde; private set
    var calladas = calladas; private set
    private var espera: CambioOido? = null
    /** Nova ha pasado de una canción a otra. [votos]: los que hay; [nuevo]: de esta manera de cambiar aún no has dicho nada. */
    fun pasa(c: CambioOido, votos: Int, nuevo: Boolean) { desde++; espera = if (Paladar.pregunta(votos, desde, calladas, nuevo)) c else null }
    /** Suena [id], por el segundo [pos] ([libre]: se ve Órbita y no hay nada encima). Si es el momento, el cambio por el que se pregunta: una sola vez. */
    fun toca(id: String, pos: Double, libre: Boolean): CambioOido? {
        val c = espera ?: return null; if (id != c.b || pos > c.acaba + TARDE) { espera = null; return null }
        if (pos < c.acaba || !libre) return null
        espera = null; return c
    }
    fun responde() { desde = 0; calladas = 0 }
    /** Se ha quedado sin respuesta. */
    fun calla() { desde = 0; calladas++ }
    /** Has cambiado tú de canción, o se ha parado: ese ya no. */
    fun deja() { espera = null }

    companion object {
        /** Pasado este rato (s), ya nadie se acuerda de cómo fue. */
        private const val TARDE = 15.0
        /** Lo que puede haber fallado ([Voto.BRUSCO], [Voto.PEGAN], [Voto.VOCES] y [Voto.LARGO]). */
        val PORQUE = listOf("Muy brusco", "No pegaban", "Se pisaban las voces", "Muy largo")
        /** Lo que contesta Nova: lo que va a hacer desde ahora. */
        fun dice(gusta: Boolean, porque: Int): String = if (gusta) "Apuntado: así, más veces" else when (porque) {
            Voto.BRUSCO -> "Vale, los haré más suaves"; Voto.PEGAN -> "Vale, yo no las vuelvo a juntar"; Voto.VOCES -> "Vale, esperaré a que callen"; Voto.LARGO -> "Vale, los haré más cortos"
            else -> "Apuntado: así, menos veces"
        }
    }
}
