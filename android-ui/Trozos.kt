package __PACKAGE__

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 9.0 beta 4 · La línea de un remix, trozo a trozo: qué parte es cada uno, de qué canción, cómo entra, lo alta que se dibuja y cómo se
 * cuenta con palabras. La escribe el motor (NovaQC.lineaJson) y se guarda con el proyecto del remix; los de antes de esta versión no
 * dicen qué canción es ni cómo entra. Solo cuentas, sin nada de Android: se prueba en el ordenador (pruebas/mezcla/trozos.sh).
 */
internal object Trozos {
    /**
     * [k]: qué es («estribillo», «subida»…) y [n], cómo se llama; de [t0] a [t1] (segundos) y de [j0] a [j1] (compases); [c], el título de su
     * canción, e [i], su id; [u]: cómo entra, si es otro trozo que el de antes («salto», «eco»…); [p]: su puesto en el remix.
     */
    data class Trozo(val k: String, val n: String, val t0: Double, val t1: Double, val j0: Int, val j1: Int, val c: String, val i: String = "", val u: String = "", val p: Int = -1) {
        /** Su canción (los de antes, por su título; «», si no es de ninguna). */
        val de: String get() = i.ifEmpty { c }
    }

    fun lee(js: String): List<Trozo> {
        val l = Json.list(Json.obj(Json.parseOr(js, null))?.get("secciones")) ?: return emptyList()
        return l.mapNotNull { Json.obj(it) }.map { o -> Trozo(Json.s(o["k"]), Json.s(o["n"]), Json.d(o["t0"]), Json.d(o["t1"]), Json.d(o["j0"]).toInt(), Json.d(o["j1"]).toInt(), Json.s(o["c"]), Json.s(o["i"]), Json.s(o["u"]), if (o["p"] == null) -1 else Json.d(o["p"]).toInt()) }
    }

    /** El trozo que suena en el segundo [s] (−1: ninguno todavía). */
    fun en(l: List<Trozo>, s: Double): Int = l.indexOfLast { s >= it.t0 }

    /** 9.0 beta 4 · De qué pieza del remix es el trozo [k]: lo que toca la banda sola va con la que entra después (y al final, con la última). −1: no se sabe. */
    fun pieza(l: List<Trozo>, k: Int): Int { val t = l.getOrNull(k) ?: return -1; if (t.p >= 0) return t.p; for (j in k + 1 until l.size) if (l[j].p >= 0) return l[j].p; for (j in k - 1 downTo 0) if (l[j].p >= 0) return l[j].p; return -1 }
    /** Los trozos de la pieza [i], de cuál a cuál. */
    fun dePieza(l: List<Trozo>, i: Int): IntRange { val q = l.indices.filter { pieza(l, it) == i }; return if (q.isEmpty()) IntRange.EMPTY else q.first()..q.last() }

    /** Las canciones, por orden: a cada una, su color. */
    fun canciones(l: List<Trozo>): List<String> = l.map { it.de }.filter { it.isNotEmpty() }.distinct()
    /** Cuál de ellas es un trozo (−1: es de la banda). */
    fun de(l: List<Trozo>, t: Trozo): Int = canciones(l).indexOf(t.de)

    /** «Estribillo de «Faro»». */
    fun que(l: List<Trozo>, k: Int): String { val t = l.getOrNull(k) ?: return ""; return if (t.k == "cancion") "«${t.c}»" else if (t.de.isEmpty()) "${t.n} de mi banda" else if (canciones(l).size < 2) t.n else "${t.n} de «${t.c}»" }
    /** Cómo entra el trozo [k], si es otro que el de antes («»: sigue el mismo, o no se sabe). */
    fun como(l: List<Trozo>, k: Int): String {
        val t = l.getOrNull(k) ?: return ""; val a = l.getOrNull(k - 1) ?: return ""; val otra = a.de.isNotEmpty() && a.de != t.de; val x = "«${a.c}»"
        return when (t.u) {
            "salto" -> if (otra) "Le contesta a $x" else "Salta aquí sin perder el compás"
            "eco" -> if (otra) "Entra con el eco de $x" else "Entra tras un eco"
            "fundido" -> if (otra) "Se funde con $x" else "Entra fundida"
            "bucle" -> if (otra) "Entra tras un bucle de $x" else "Entra tras un bucle"
            "filtro" -> if (otra) "Entra mientras $x se va con un filtro" else "Entra con un filtro"
            "mashup" -> if (otra) "Su voz entra sobre la música de $x" else "Su voz entra sola"
            "corte" -> "Entra con un corte limpio"
            "cortes" -> "Entra a golpes"
            "drop" -> "Entra con el drop"
            "personal" -> "Entra como tú la pusiste"
            "voz" -> "Entra sobre la música de $x"
            "vuelve" -> "Vuelve su propia voz"
            else -> ""
        }
    }
    /** Cuántas veces salta de una parte a otra, o se contestan dos canciones. */
    fun saltos(l: List<Trozo>): Int = l.count { it.u == "salto" }

    /** Lo alto que se dibuja (de 0 a 1), al empezar y al acabar. */
    fun alto(k: String): Pair<Float, Float> = when (k) {
        "drop", "estribillo", "voz" -> 1f to 1f
        "subida" -> .42f to .92f
        "intro" -> .3f to .46f
        "final" -> .5f to .24f
        "respiro", "puente" -> .3f to .3f
        "base" -> .42f to .42f
        "suya", "cancion" -> .8f to .8f
        else -> .58f to .58f
    }

    private fun una(k: String, n: String, a: Double, b: Double, c: String, i: String, u: String = ""): Map<String, Any?> = linkedMapOf("k" to k, "n" to n, "t0" to a, "t1" to b, "j0" to 0, "j1" to 0, "c" to c, "i" to i, "u" to u)
    private fun escrita(l: List<Map<String, Any?>>): String = Json.str(mapOf("secciones" to l))
    /**
     * La de un mashup: la música de una ([mus]) sola hasta que entra la voz de la otra ([voz], de [entra] a [acaba], en segundos), y desde
     * [vuelve] (−1: nunca), con su propia voz otra vez. Lo que dura menos de segundo y medio no se cuenta aparte.
     */
    fun delMashup(voz: String, tVoz: String, mus: String, tMus: String, entra: Double, acaba: Double, vuelve: Double, dura: Double): String {
        val l = ArrayList<Map<String, Any?>>(); val poco = 1.5; val v = if (vuelve >= 0 && vuelve < dura - poco) vuelve else dura; val a = if (entra > poco) entra else 0.0; val b = min(acaba, v).let { if (v - it > poco) it else v }
        if (a > 0) l.add(una("base", "La música", 0.0, a, tMus, mus))
        l.add(una("voz", "La voz", a, b, tVoz, voz, "voz")); if (b < v) l.add(una("base", "La música", b, v, tMus, mus))
        if (v < dura) l.add(una("suya", "La voz", v, dura, tMus, mus, "vuelve"))
        return escrita(l)
    }
    /** La de una mezcla de DJ: sus canciones, una detrás de otra; [entra], desde cuándo manda cada una (s). */
    fun deMezcla(ids: List<String>, titulos: List<String>, entra: DoubleArray, dura: Double): String {
        if (ids.isEmpty() || titulos.size != ids.size || entra.size != ids.size) return ""
        return escrita(ids.indices.map { k -> una("cancion", titulos[k], if (k == 0) 0.0 else entra[k], if (k == ids.lastIndex) dura else entra[k + 1], titulos[k], ids[k]) })
    }

    /** Las rayas con las que se dibuja la línea: dónde va cada una, de qué trozo es y lo alta que es (de 0 a 1). */
    class Rayas(val x: FloatArray, val k: IntArray, val h: FloatArray)
    /** En [ancho], una raya cada [paso]; entre trozo y trozo, un [hueco]. Cada trozo lleva al menos una. */
    fun rayas(l: List<Trozo>, ancho: Float, paso: Float, hueco: Float): Rayas {
        val total = l.lastOrNull()?.t1 ?: 0.0; if (total <= 0 || ancho <= 0) return Rayas(FloatArray(0), IntArray(0), FloatArray(0))
        val x = ArrayList<Float>(); val k = ArrayList<Int>(); val h = ArrayList<Float>()
        for ((j, t) in l.withIndex()) {
            val a = (t.t0 / total * ancho).toFloat(); val b = (t.t1 / total * ancho).toFloat() - hueco; val n = max(1, ((b - a) / paso).toInt() + 1); val (ha, hb) = alto(t.k)
            for (i in 0 until n) {
                val u = if (n == 1) .5f else i / (n - 1f); val m = x.size * 1.37f; val q = abs(sin(m) * sin(m * .31f + j * 2.1f))   // (de 0 a 1: que no sean todas iguales)
                x.add(min(a + i * paso, max(a, b))); k.add(j); h.add(((ha + (hb - ha) * u) * (.62f + .38f * q)).coerceIn(.08f, 1f))
            }
        }
        return Rayas(x.toFloatArray(), k.toIntArray(), h.toFloatArray())
    }

    /** Lo que hay entre dos tonos (0 a 180). */
    private fun hay(a: Float, b: Float): Float { val d = abs(a - b) % 360f; return min(d, 360f - d) }
    /** Los tonos (de 0 a 360) de las canciones, apartados lo justo para distinguirlas: cada una se queda lo más cerca que puede del suyo. */
    fun separa(tonos: List<Float>): List<Float> {
        val d = min(42f, 180f / max(1, tonos.size)); val r = ArrayList<Float>()
        for (t in tonos) { var va = t; for (i in 0..180) { val q = t + (if (i % 2 == 0) 1 else -1) * ((i + 1) / 2) * 2f; if (r.all { hay(it, q) >= d }) { va = q; break } }; r.add((va % 360f + 360f) % 360f) }
        return r
    }
}
