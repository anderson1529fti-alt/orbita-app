package __PACKAGE__

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Una canción tuya, lo justo para encontrarla. [peso]: lo que la escuchas (entre dos que casan igual, delante la que más). */
internal class Buscada(val id: String, titulo: String, artista: String, album: String = "", val peso: Float = 0f) {
    internal val campos = arrayOf(Hallar.llana(titulo), Hallar.llana(artista), Hallar.llana(album))
    /** Las palabras de cada campo, como suenan (para las que se escriben mal). Solo se hacen si hacen falta. */
    internal val suenan by lazy(LazyThreadSafetyMode.NONE) { Array(3) { i -> campos[i].split(' ').filter { it.isNotEmpty() }.map { Hallar.suena(it) } } }
}

/**
 * 9.0 beta 5 · Encontrar entre lo tuyo mientras escribes: canciones (por su título, su artista o su álbum, en cualquier orden, aunque
 * falten acentos, letras o espacios) y versos de sus letras, aunque no se recuerden palabra por palabra. Sin nada de Android: se
 * prueba en el ordenador (pruebas/buscar).
 */
internal object Hallar {
    // ---------------------------------------------------------------- las palabras, sin adornos
    private const val APOSTROFES = "'’‘`´"
    /** Lo que queda de un texto sin mayúsculas, acentos ni signos (en cualquier alfabeto), y de qué letra sale cada una. */
    private class Pelado(s: String) {
        val t = StringBuilder(s.length); val de = IntArray(s.length * 4 + 4)
        init {
            var hueco = false; var i = 0
            fun pon(c: Char, k: Int) { if (hueco) { if (t.isNotEmpty()) { de[t.length] = k; t.append(' ') }; hueco = false }; if (t.length < de.size - 1) { de[t.length] = k; t.append(c) } }
            while (i < s.length) {
                val c = s[i]
                if (c < '\u0080') { if (c in 'a'..'z' || c in '0'..'9') pon(c, i) else if (c in 'A'..'Z') pon(c + 32, i) else if (c != '\'' && c != '`') hueco = true }
                else if (c !in APOSTROFES) {
                    val n = if (Character.isHighSurrogate(c) && i + 1 < s.length) 2 else 1
                    var algo = false
                    if (Character.isLetterOrDigit(s.codePointAt(i))) for (x in Normalizer.normalize(s.substring(i, i + n).lowercase(), Normalizer.Form.NFD)) if (Character.getType(x) != Character.NON_SPACING_MARK.toInt()) { pon(x, i); algo = true }
                    if (!algo && Character.getType(c) != Character.NON_SPACING_MARK.toInt()) hueco = true
                    i += n - 1
                }
                i++
            }
        }
    }
    /** «¡DESPECHÁ!» → «despecha»; «Don't stop» → «dont stop». */
    fun llana(s: String): String = Pelado(s).t.toString()
    /** Cómo suena una palabra: así «vizarrap» es «Bizarrap» y «kiero», «quiero». */
    fun suena(s: String): String {
        val o = StringBuilder(s.length); var i = 0
        while (i < s.length) {
            val c = s[i]; val z = if (i + 1 < s.length) s[i + 1] else ' '
            when {
                c == 'h' && !(i > 0 && s[i - 1] == 'c') -> {}
                c == 'v' -> o.append('b'); c == 'z' -> o.append('s'); c == 'x' -> o.append('s')
                c == 'q' && z == 'u' && i + 2 < s.length && s[i + 2] in "ei" -> { o.append('k'); i++ }
                c == 'q' -> o.append('k'); c == 'c' && z in "ei" -> o.append('s'); c == 'c' && z != 'h' -> o.append('k')
                c == 'l' && z == 'l' -> { o.append('y'); i++ }
                c == 'g' && z in "ei" -> o.append('j')
                o.isNotEmpty() && o.last() == c && c in "rnmtpsfd" -> {}   // (las dobles, una)
                else -> o.append(c)
            }
            i++
        }
        return o.toString()
    }

    // ---------------------------------------------------------------- tus canciones
    private val CAMPO = doubleArrayOf(1.0, .8, .5)
    private const val DENTRO = .55
    /** Cómo está [w] en [f]: 1, una palabra entera; 0,9, el principio de una; 0,55, por dentro; 0, no está. */
    private fun como(f: String, w: String): Double {
        var mejor = 0.0; var i = f.indexOf(w)
        while (i >= 0) {
            val v = if (i == 0 || f[i - 1] == ' ') (if (i + w.length == f.length || f[i + w.length] == ' ') 1.0 else .9) else if (w.length >= 3) DENTRO else 0.0
            if (v == 1.0) return v; if (v > mejor) mejor = v; i = f.indexOf(w, i + 1)
        }
        return mejor
    }
    /** El sitio de [f] donde una palabra empieza con [j], sin contar los espacios («badbunny» en «bad bunny»): el principio y el final, o null. */
    private fun junto(f: CharSequence, j: String): IntArray? {
        for (a in f.indices) if (a == 0 || f[a - 1] == ' ') { var i = a; var k = 0; while (i < f.length && k < j.length) { if (f[i] == ' ') { i++; continue }; if (f[i] != j[k]) break; i++; k++ }; if (k == j.length) return intArrayOf(a, i) }
        return null
    }
    private fun nota(b: Buscada, q: String, ws: List<String>): Double {
        var s = 0.0
        for (w in ws) { var m = 0.0; for (i in 0..2) { val v = como(b.campos[i], w) * CAMPO[i]; if (v > m) m = v }; if (m == 0.0) return 0.0; s += m }
        val t = b.campos[0]
        return s / ws.size + (if (t == q) 1.0 else if (t.startsWith(q)) .5 else if (t.contains(" $q")) .25 else if (b.campos[1] == q) .2 else 0.0)
    }
    /** Cuántas letras hay que cambiar, quitar, poner o cruzar para ir de [a] a [b] (más de [tope], da igual cuántas). */
    private fun lejos(a: String, b: String, tope: Int): Int {
        if (abs(a.length - b.length) > tope) return tope + 1
        var p2 = IntArray(b.length + 1); var p1 = IntArray(b.length + 1) { it }; var va = IntArray(b.length + 1)
        for (i in 1..a.length) {
            va[0] = i; var menos = i
            for (k in 1..b.length) {
                var v = min(min(p1[k], va[k - 1]) + 1, p1[k - 1] + (if (a[i - 1] == b[k - 1]) 0 else 1))
                if (i > 1 && k > 1 && a[i - 1] == b[k - 2] && a[i - 2] == b[k - 1]) v = min(v, p2[k - 2] + 1)
                va[k] = v; if (v < menos) menos = v
            }
            if (menos > tope) return tope + 1
            val x = p2; p2 = p1; p1 = va; va = x
        }
        return p1[b.length]
    }
    /** ¿Se parecen [w] (quizá a medio escribir) y el principio de [t]? Cuántas letras fallan, o -1. */
    private fun parecida(w: String, t: String): Int {
        if (w.length < 4) return if (t.startsWith(w)) 0 else -1
        if (t.length < w.length - 1 || !(t[0] == w[0] || (t.length > 1 && t[0] == w[1] && t[1] == w[0]))) return -1
        val tope = if (w.length < 8) 1 else 2; var m = tope + 1
        for (n in max(1, w.length - 1)..min(t.length, w.length + 1)) m = min(m, lejos(w, t.substring(0, n), min(tope, m)))
        return if (m <= tope) m else -1
    }
    private fun masOMenos(b: Buscada, ws: List<String>): Double {
        var s = 0.0
        for (w in ws) { var m = 0.0; for (i in 0..2) for (t in b.suenan[i]) { val e = parecida(w, t); if (e >= 0) m = max(m, CAMPO[i] * (.5 - .15 * e)) }; if (m == 0.0) return 0.0; s += m }
        return s / ws.size
    }
    /** Las canciones que casan con lo escrito, de más a menos. Si ninguna lo lleva tal cual, las que se le parecen. */
    fun canciones(q: String, l: List<Buscada>): List<String> {
        val nq = llana(q); if (nq.isEmpty()) return emptyList()
        val ws = nq.split(' ').distinct(); val j = nq.replace(" ", "")
        fun con(f: (Buscada) -> Double) = l.mapNotNull { b -> f(b).let { if (it > 0) b to it else null } }.sortedWith(compareByDescending<Pair<Buscada, Double>> { it.second }.thenByDescending { it.first.peso }).map { it.first.id }
        return con { nota(it, nq, ws) }
            .ifEmpty { if (j.length < 4) emptyList() else con { b -> if (junto(b.campos[0], j) != null) .5 else if (junto(b.campos[1], j) != null) .4 else 0.0 } }
            .ifEmpty { val s = ws.map { suena(it) }.filter { it.isNotEmpty() }; if (j.length < 4 || s.isEmpty()) emptyList() else con { masOMenos(it, s) } }
    }

    /** ¿La canción lleva lo escrito tal cual (no solo se le parece)? */
    fun casa(q: String, b: Buscada): Boolean {
        val nq = llana(q); if (nq.isEmpty()) return false
        val j = nq.replace(" ", ""); return nota(b, nq, nq.split(' ').distinct()) > 0 || j.length >= 4 && (junto(b.campos[0], j) != null || junto(b.campos[1], j) != null)
    }

    /** Los trozos de [texto] que casan con lo escrito, para pintarlos. */
    fun marca(texto: String, q: String): List<IntRange> {
        val nq = llana(q); if (nq.isEmpty()) return emptyList()
        val p = Pelado(texto); val t = p.t.toString(); val r = ArrayList<IntArray>()
        fun todas(w: String, dentro: Boolean) { var i = t.indexOf(w); while (i >= 0) { if (dentro || i == 0 || t[i - 1] == ' ') r.add(intArrayOf(i, i + w.length)); i = t.indexOf(w, i + w.length) } }
        todas(nq, false)
        if (r.isEmpty()) for (w in nq.split(' ').distinct()) { val n = r.size; todas(w, false); if (r.size == n && w.length >= 3) todas(w, true) }
        if (r.isEmpty() && nq.length >= 4) junto(t, nq.replace(" ", ""))?.let { r.add(it) }
        r.sortBy { it[0] }; val o = ArrayList<IntRange>()
        for (x in r) {
            var b = p.de[x[1] - 1]; while (b + 1 < texto.length && (Character.getType(texto[b + 1]) == Character.NON_SPACING_MARK.toInt() || (Character.isHighSurrogate(texto[b]) && Character.isLowSurrogate(texto[b + 1])))) b++
            val a = p.de[x[0]]; if (o.isNotEmpty() && a <= o.last().last) { if (b > o.last().last) o[o.size - 1] = o.last().first..b } else o.add(a..b)
        }
        return o
    }

    // ---------------------------------------------------------------- un trozo de la letra
    /** La letra de una canción: sus versos con su segundo (menos de 0: no se sabe). Se guarda junta para que mil no pesen. */
    class Letra(val id: String, versos: List<Pair<Double, String>>, val peso: Float = 0f) {
        private val texto: String; private val t: DoubleArray; private val en: IntArray; private val ini: IntArray
        /** Todo seguido y sin adornos, con un espacio delante de cada palabra. */
        internal val todo: String
        init {
            val vs = versos.mapNotNull { (s, v) -> val x = v.trim(); val n = llana(x); if (n.isEmpty()) null else Triple(s, x, n) }
            t = DoubleArray(vs.size) { vs[it].first }; en = IntArray(vs.size + 1); ini = IntArray(vs.size + 1)
            val a = StringBuilder(); val b = StringBuilder()
            vs.forEachIndexed { i, v -> en[i] = a.length; ini[i] = b.length; a.append(v.second).append('\n'); b.append(' ').append(v.third) }
            en[vs.size] = a.length; ini[vs.size] = b.length; texto = a.toString(); todo = b.toString()
        }
        val versos: Int get() = t.size
        fun verso(i: Int): String = texto.substring(en[i], en[i + 1] - 1)
        fun cuando(i: Int): Double = t[i]
        /** El verso donde cae el sitio [p] de [todo]. */
        internal fun donde(p: Int): Int { val i = java.util.Arrays.binarySearch(ini, 0, t.size, p); return if (i >= 0) i else max(0, -i - 2) }
        internal fun seguidos(i: Int, n: Int): String = todo.substring(ini[i], ini[min(t.size, i + n)])
    }
    /** Un verso encontrado: de qué canción es, cuándo suena y si lo dice [igual] o solo se le parece. */
    class EnLetra(val id: String, val t: Double, val verso: String, val igual: Boolean)

    /** Las canciones que dicen eso en su letra, cada una por donde lo dice primero. Si ninguna lo dice igual, las que más se parecen. */
    fun letras(q: String, l: List<Letra>): List<EnLetra> {
        val nq = llana(q); val ws = nq.split(' '); if (nq.isEmpty() || (if (ws.size == 1) nq.length < 4 else nq.length < 6)) return emptyList()
        val con = " $nq"
        val igual = l.mapNotNull { x -> val p = x.todo.indexOf(con); if (p < 0) null else { val i = x.donde(p); x to EnLetra(x.id, x.cuando(i), x.verso(i), true) } }
        if (igual.isNotEmpty()) return igual.sortedByDescending { it.first.peso }.map { it.second }
        val d = ws.filter { it.length > 1 }.distinct().map { " $it" }; if (d.size < 3) return emptyList()
        val faltan = d.size - max(3, Math.ceil(d.size * .75).toInt())
        class Casi(val x: Letra, val i: Int, val n: Int)
        return l.mapNotNull { x ->
            var no = 0; for (w in d) if (!x.todo.contains(w)) { if (++no > faltan) return@mapNotNull null }
            var mejor = -1; var cuantas = 0
            for (i in 0 until x.versos) { val s = x.seguidos(i, 2); val n = d.count { s.contains(it) }; if (n > cuantas && d.any { it.length > 4 && s.contains(it) }) { cuantas = n; mejor = i } }
            // (si todo cae ya en el segundo de los dos versos, ese es el bueno)
            if (mejor >= 0 && mejor + 1 < x.versos && x.seguidos(mejor + 1, 1).let { s -> d.count { s.contains(it) } } == cuantas) mejor++
            if (mejor < 0 || d.size - cuantas > faltan) null else Casi(x, mejor, cuantas)
        }.sortedWith(compareByDescending<Casi> { it.n }.thenByDescending { it.x.peso }).map { EnLetra(it.x.id, it.x.cuando(it.i), it.x.verso(it.i), false) }
    }
}
