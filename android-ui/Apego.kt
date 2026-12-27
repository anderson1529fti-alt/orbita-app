package __PACKAGE__

import kotlin.math.exp
import kotlin.math.ln

/*
 * 9.0 beta 3 · Lo que apetece, con todo lo que Nova recuerda: con qué se está oyendo, a qué hora y qué día, lo que eliges tú, lo que
 * repites, lo que dejas a medias, las partes a las que vuelves y lo que cantas. Lo que aún no has oído hereda lo de su artista y lo de
 * su estilo. Sin nada de Android: pruebas/memoria. Quien ordena canciones ([Cerebro]) suma [de] a lo suyo.
 */
class Apego(escuchas: List<Escucha>, todas: List<DeCancion>, ahora: Long, clave: (String) -> String, generos: (String) -> List<String>,
            private val partes: Set<String> = emptySet(), private val cantadas: Map<String, Int> = emptyMap()) {
    /** Una canción: quién la canta ([artista], sin tildes) y sus estilos. */
    class Cual(val id: String, val artista: String, val generos: List<String>)

    /** Cuántas veces, en cada sitio: de cada canción, de cada artista y de cada estilo. Con menos escuchas que [pocas] en un sitio, no se saca nada en claro. */
    private class Tabla(private val n: Int, private val pocas: Double) {
        private val todo = DoubleArray(n); private var total = 0.0; private val de = HashMap<String, DoubleArray>()
        fun mete(c: Cual, i: Int, w: Double) {
            todo[i] += w; total += w; suma("t:" + c.id, i, w); if (c.artista.isNotEmpty()) suma("a:" + c.artista, i, w); for (g in c.generos) suma("g:$g", i, w)
        }
        private fun suma(k: String, i: Int, w: Double) { de.getOrPut(k) { DoubleArray(n + 1) }.let { it[i] += w; it[n] += w } }
        /**
         * De −1 (casi nunca suena ahí) a 1 (tres veces más que las demás). Se empieza por el estilo, y el artista y la canción lo corrigen con lo suyo:
         * se compara lo que ha sonado ahí con lo que tocaría, y [K] veces de más en los dos lados para que una sola escucha no diga mucho.
         */
        fun va(c: Cual, i: Int): Double {
            if (todo[i] < pocas) return 0.0
            val g = todo[i] / total; var r = 0.0
            fun paso(k: String, dudas: Double): Double { val x = de[k] ?: return 0.0; return ln((x[i] + dudas) / (x[n] * g * exp(r) + dudas)) }
            if (c.generos.isNotEmpty()) r = c.generos.sumOf { paso("g:$it", K[0]) } / c.generos.size
            if (c.artista.isNotEmpty()) r += paso("a:" + c.artista, K[1])
            r += paso("t:" + c.id, K[2]); return (r / TRES).coerceIn(-1.0, 1.0)
        }
    }
    /** De una canción, últimamente (lo de hace [MITAD] días pesa la mitad): cuánto ha sonado, cuánto se ha quedado a medias, cuánto la elegiste y cuántos días la repetiste. */
    private class Una { var w = 0.0; var medias = 0.0; var tuya = 0.0; var bucle = 0.0; var dia = Long.MIN_VALUE; var hoy = 0 }

    private val conQue = Tabla(Con.TODOS.size, 8.0); private val ratos = Tabla(2 * FRANJAS, 4.0); private val unas = HashMap<String, Una>(); private val media: Double

    init {
        // con qué suena cada una: de siempre
        for (t in todas) { val k = t.con ?: continue; val c = Cual(t.id, clave(t.artist), generos(t.id)); for (i in k.indices) if (k[i] > 0) conQue.mete(c, i, k[i].toDouble()) }
        // lo demás, de los últimos meses y con lo reciente por delante
        val cuales = HashMap<String, Cual>(); var w0 = 0.0; var m0 = 0.0
        for (e in escuchas) {
            if (e.net || e.skip) continue
            val w = exp(-(ahora - e.ts).coerceAtLeast(0) / 864e5 * LN2 / MITAD); val u = unas.getOrPut(e.id) { Una() }
            u.w += w; w0 += w; if (e.pct < .75) { u.medias += w; m0 += w }; if (e.el) u.tuya += w
            if (!e.vale) continue
            val d = Math.floorDiv(e.ts, 86_400_000L); if (d != u.dia) { u.dia = d; u.hoy = 0 }; if (++u.hoy == 2) u.bucle += w
            ratos.mete(cuales.getOrPut(e.id) { Cual(e.id, clave(e.artist), generos(e.id)) }, rato(e.hour, e.dow), w)
        }
        media = if (w0 > 0) m0 / w0 else 0.0
    }

    /** Cuánto pega oírla con [con] (de −1 a 1). */
    fun con(c: Cual, con: String): Double { val i = Con.TODOS.indexOf(con); return if (i < 0) 0.0 else conQue.va(c, i) }
    /** Cuánto pega a esa hora de ese día (0, domingo): entre semana y el finde son cosas distintas. */
    fun rato(c: Cual, hora: Int, dow: Int): Double = ratos.va(c, rato(hora, dow))
    /** Cuánto tira de ti: la eliges, la repites, vuelves a su mejor parte, la cantas… o la dejas a medias (más de lo que sueles). */
    fun tira(id: String): Double {
        var s = (if (id in partes) .35 else 0.0) + .3 * tope(cantadas[id]?.toDouble() ?: 0.0); val u = unas[id] ?: return s
        val x = ((u.medias + 4 * media) / (u.w + 4) - media) / maxOf(.2, 1 - media)   // (cuatro de las normales por delante: una sola vez a medias no dice mucho)
        s += .5 * tope(u.tuya) + .35 * tope(u.bucle) - (if (x > 0) 1.4 else .4) * x
        return s.coerceIn(-1.0, 1.0)
    }
    /** Todo junto, para sumarlo a lo que ya se sabe de ella. Que no haya sonado en un sitio dice menos que haber sonado allí; dejarla a medias, más que haberla elegido. */
    fun de(c: Cual, con: String, hora: Int, dow: Int): Double {
        fun poco(x: Double) = if (x < 0) x / 2 else x
        val t = tira(c.id); return (if (t < 0) 1.2 else .8) * t + .9 * poco(con(c, con)) + .6 * poco(rato(c, hora, dow))
    }

    private companion object {
        const val MITAD = 45.0; val LN2 = ln(2.0); val TRES = ln(3.0)
        /** Las dudas: con el estilo, con el artista y con la canción. */
        val K = doubleArrayOf(6.0, 3.0, 1.5)
        /** Madrugada, mañana, mediodía, tarde y noche; y otra vez en fin de semana (desde el viernes por la tarde hasta el domingo por la tarde). */
        const val FRANJAS = 5
        fun rato(h: Int, dow: Int): Int {
            val f = when (h) { in 0..5 -> 0; in 6..11 -> 1; in 12..15 -> 2; in 16..19 -> 3; else -> 4 }
            val finde = dow == 6 || dow == 5 && h >= 18 || dow == 0 && h < 20; return f + (if (finde) FRANJAS else 0)
        }
        /** Una vez, algo; tres, casi todo. */
        fun tope(n: Double) = 1 - exp(-n / 2)
    }
}
