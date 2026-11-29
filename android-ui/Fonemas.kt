package __PACKAGE__

import java.text.Normalizer

/**
 * Fase 4, parte 2 · De texto en español a fonemas, para la voz propia de Nova (Piper) sin la parte web.
 *
 * La parte web usaba espeak-ng (en WebAssembly) para esto. Aquí se hace lo mismo con las reglas del español: cómo suena
 * cada letra según las de al lado (c, g, qu, gu, ll, rr, y, x, h…), dónde va el acento, las sílabas que se juntan
 * (diptongos), cómo cambian b, d y g entre vocales, los números en palabras… y se escribe igual que lo escribía espeak
 * (sus mismos símbolos, la marca del acento delante de la vocal, sus pausas), porque así es como aprendieron a hablar
 * las voces de Piper. Se comprueba en las pruebas contra lo que sacaba la parte web, frase a frase.
 */
internal object Fonemas {
    /** Una frase (lo que espeak llama «oración»): sus fonemas, uno por símbolo, con los espacios entre palabras. */
    fun sentences(text: String, latam: Boolean): List<List<String>> {
        val out = ArrayList<List<String>>()
        var cur = ArrayList<String>()
        for (cl in clauses(normalize(text))) {
            val ph = clausePhonemes(cl.words, latam)
            if (ph.isEmpty() && cl.punct == "") continue
            cur.addAll(ph)
            when (cl.punct) {
                "," , ":", ";" -> { cur.add(cl.punct); cur.add(" ") }
                "." , "?", "!" -> { cur.add(cl.punct); out.add(cur); cur = ArrayList() }
                else -> { }
            }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    /** Los números de Piper: «^», y por cada fonema su número y un «_», y «$»; frase a frase, una detrás de otra. */
    fun ids(text: String, latam: Boolean, map: Map<String, IntArray>): IntArray {
        val out = ArrayList<Int>()
        val pad = map["_"]?.firstOrNull() ?: 0
        for (s in sentences(text, latam)) {
            map["^"]?.let { for (x in it) out.add(x) }; out.add(pad)
            for (p in s) {
                val nfd = Normalizer.normalize(p, Normalizer.Form.NFD)
                var i = 0
                while (i < nfd.length) {
                    val cp = nfd.codePointAt(i); val ch = String(Character.toChars(cp)); i += Character.charCount(cp)
                    val m = map[ch] ?: continue
                    for (x in m) out.add(x); out.add(pad)
                }
            }
            map["$"]?.let { for (x in it) out.add(x) }
        }
        return out.toIntArray()
    }

    // ---------------------------------------------------------------- el texto: palabras y pausas
    private class Clause(val words: List<String>, val punct: String)

    private fun normalize(t: String): String {
        var s = t.replace(' ', ' ').replace('’', '\'').replace('‘', '\'')
        s = s.replace(Regex("[«»\"“”]"), " ")
        s = s.replace("…", ".").replace(Regex("\\.{2,}"), ".")
        return s
    }

    private val PUNCT = setOf(',', ':', ';', '.', '?', '!')
    private fun clauses(t: String): List<Clause> {
        val out = ArrayList<Clause>()
        val words = ArrayList<String>()
        val sb = StringBuilder()
        fun flushWord() { if (sb.isNotEmpty()) { words.addAll(expandToken(sb.toString())); sb.setLength(0) } }
        var i = 0
        while (i < t.length) {
            val c = t[i]
            if (c in PUNCT) {
                // (un número con punto o coma dentro: «1.500», «3,5»)
                if ((c == '.' || c == ',' || c == ':') && sb.isNotEmpty() && sb.last().isDigit() && i + 1 < t.length && t[i + 1].isDigit()) { sb.append(c); i++; continue }
                flushWord()
                // (los signos seguidos cuentan como uno: «?!»)
                var p = c
                while (i + 1 < t.length && t[i + 1] in PUNCT) { i++; if (t[i] == '?' || t[i] == '!') p = t[i] }
                val next = if (i + 1 < t.length) t[i + 1] else ' '
                if (c == '.' && !next.isWhitespace() && i + 1 < t.length) { /* «3.45», «www.x»: no es pausa */ sb.append(' '); i++; continue }
                out.add(Clause(ArrayList(words), p.toString())); words.clear()
            } else if (c.isWhitespace() || c == '¿' || c == '¡' || c == '(' || c == ')' || c == '[' || c == ']' || c == '—' || c == '–') {
                flushWord()
                if ((c == '—' || c == '–' || c == '(' || c == ')') && words.isNotEmpty()) { out.add(Clause(ArrayList(words), ",")); words.clear() }
            } else sb.append(c)
            i++
        }
        flushWord()
        if (words.isNotEmpty()) out.add(Clause(ArrayList(words), ""))
        return out
    }

    /** Un trozo de texto entre espacios → palabras que se pueden decir (números en letra, símbolos…). */
    private fun expandToken(tok0: String): List<String> {
        var tok = tok0.trim('\'', '-', '*', '_', '/', '#')
        if (tok.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        // símbolos sueltos
        when (tok) {
            "&" -> return listOf("y")
            "%" -> return listOf("por", "ciento")
            "+" -> return listOf("más")
            "@" -> return listOf("arroba")
            "·" -> return emptyList()
            "°c", "°C", "ºc", "ºC" -> return listOf("grados")
        }
        // «25%», «3:45», «1.500», «2º», «7ª»
        val m = Regex("^(\\d+(?:[.:,]\\d+)*)(%|º|ª|°c|°C|°)?$").find(tok)
        if (m != null) {
            out.addAll(numberWords(m.groupValues[1]))
            when (m.groupValues[2]) { "%" -> { out.add("por"); out.add("ciento") }; "°c", "°C", "°" -> out.add("grados") }
            return out
        }
        // palabras con guion: cada parte
        if (tok.contains('-') || tok.contains('/')) return tok.split('-', '/').filter { it.isNotEmpty() }.flatMap { expandToken(it) }
        // letras y números pegados («mp3», «k-pop»)
        val parts = Regex("\\d+|[^\\d]+").findAll(tok).map { it.value }.toList()
        if (parts.size > 1) return parts.flatMap { expandToken(it) }
        val w = tok.lowercase().filter { it.isLetter() || it == '\'' }
        return if (w.isEmpty()) emptyList() else listOf(w)
    }

    // ---------------------------------------------------------------- los números, en palabras
    private val UNITS = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince")
    private fun numberWords(s: String): List<String> {
        // «3:45» → tres cuarenta y cinco; «3,5» → tres coma cinco; «1.500» → mil quinientos
        if (s.contains(':')) return s.split(':').flatMap { numberWords(it) }
        if (s.contains(',')) { val (a, b) = s.split(',', limit = 2); return numberWords(a) + listOf("coma") + numberWords(b) }
        val digits = s.replace(".", "")
        val n = digits.toLongOrNull() ?: return digits.map { UNITS[it - '0'] }
        return spell(n).split(' ').filter { it.isNotEmpty() }
    }
    /** El número en letras, como se escribe. */
    fun spell(n: Long): String {
        if (n < 0) return "menos " + spell(-n)
        if (n < 16) return UNITS[n.toInt()]
        if (n < 20) return when (n.toInt()) { 16 -> "dieciséis"; 17 -> "diecisiete"; 18 -> "dieciocho"; else -> "diecinueve" }
        if (n == 20L) return "veinte"
        if (n < 30) return when (n.toInt() - 20) { 1 -> "veintiuno"; 2 -> "veintidós"; 3 -> "veintitrés"; 6 -> "veintiséis"; else -> "veinti" + UNITS[n.toInt() - 20] }
        val tens = listOf("", "", "veinte", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
        if (n < 100) { val t = tens[(n / 10).toInt()]; val u = n % 10; return if (u == 0L) t else "$t y ${UNITS[u.toInt()]}" }
        if (n == 100L) return "cien"
        val hund = listOf("", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos")
        if (n < 1000) { val h = hund[(n / 100).toInt()]; val r = n % 100; return if (r == 0L) h else "$h ${spell(r)}" }
        if (n < 1_000_000) {
            val th = n / 1000; val r = n % 1000
            val a = if (th == 1L) "mil" else spell(th).replace(Regex("uno$"), "un").replace(Regex("veintiun$"), "veintiún") + " mil"
            return if (r == 0L) a else "$a ${spell(r)}"
        }
        if (n < 1_000_000_000_000) {
            val mi = n / 1_000_000; val r = n % 1_000_000
            val a = if (mi == 1L) "un millón" else spell(mi).replace(Regex("uno$"), "un").replace(Regex("veintiun$"), "veintiún") + " millones"
            return if (r == 0L) a else "$a ${spell(r)}"
        }
        return n.toString().map { UNITS[it - '0'] }.joinToString(" ")
    }

    // ---------------------------------------------------------------- una pausa entera: sus palabras, en fonemas
    private val UNSTRESSED = setOf("el", "la", "los", "las", "lo", "le", "les", "me", "te", "se", "nos", "os", "de", "del", "a", "al", "en", "con", "por", "para", "sin",
        "y", "e", "o", "u", "ni", "que", "si", "mi", "tu", "su", "mis", "tus", "sus", "pero", "porque", "aunque", "como", "cuando", "donde", "mas", "tan", "ante", "bajo",
        "desde", "entre", "hacia", "hasta", "segun", "tras", "sobre", "contra", "durante", "mediante", "pues", "sino", "cuyo", "cuya", "cuyos", "cuyas", "nuestro", "nuestra",
        "nuestros", "nuestras", "vuestro", "vuestra", "vuestros", "vuestras")

    private fun clausePhonemes(words: List<String>, latam: Boolean): List<String> {
        val out = ArrayList<String>()
        var prevLast: String? = null   // el último sonido de la palabra anterior (para b/d/g)
        for ((wi, w0) in words.withIndex()) {
            val w = w0.lowercase()
            val ph = word(w, latam, prevLast, wi == 0) ?: continue
            if (ph.isEmpty()) continue
            if (out.isNotEmpty()) out.add(" ")
            out.addAll(ph)
            prevLast = ph.lastOrNull { it != "ˈ" && it != "ˌ" }
        }
        return out
    }

    private const val V = "aeiouáéíóúü"
    private fun isV(c: Char?) = c != null && c in V
    private fun strong(c: Char) = c in "aeoáéóíú"

    /** Una palabra → sus fonemas (con la marca del acento delante de su vocal, como espeak). */
    private fun word(w: String, latam: Boolean, prev: String?, first: Boolean): List<String>? {
        // (si ya viene en fonemas: los números en palabras de arriba)
        val letters = w
        if (letters.isEmpty()) return null
        val sym = letterSounds(letters, latam)
        if (sym.isEmpty()) return null
        // dónde va el acento
        val stressAt = if (w in UNSTRESSED) -1 else stressVowel(letters, sym)
        // b/d/g: oclusivas tras pausa o nasal (y la d tras l); si no, fricativas
        val res = ArrayList<String>()
        var last = if (first) null else prev
        for ((i, s) in sym.withIndex()) {
            var p = s.ph
            if (p == "b" || p == "d" || p == "ɡ") {
                val stop = last == null || last == "m" || last == "n" || last == "ŋ" || last == "ɲ" || (p == "d" && (last == "l" || last == "ʎ"))
                if (!stop) p = when (p) { "b" -> "β"; "d" -> "ð"; else -> "ɣ" }
            }
            // n delante de k/g/x suena «ŋ»
            if (p == "n") {
                val nx = sym.getOrNull(i + 1)?.ph
                if (nx == "k" || nx == "ɡ" || nx == "x") p = "ŋ"
            }
            if (i == stressAt) res.add("ˈ")
            res.addAll(splitPh(p))
            last = p
        }
        return res
    }
    private fun splitPh(p: String): List<String> = if (p == "tʃ") listOf("t", "ʃ") else p.map { it.toString() }

    private class Snd(val ph: String, val vowel: Boolean, val letterIdx: Int, val accent: Boolean = false)

    /** Las letras → sonidos (cada vocal, marcada como vocal; i/u junto a otra vocal sin acento → j/w). */
    private fun letterSounds(w: String, latam: Boolean): List<Snd> {
        val out = ArrayList<Snd>()
        val th = if (latam) "s" else "θ"
        val ll = if (latam) "ʝ" else "ʎ"
        var i = 0
        fun at(k: Int): Char? = w.getOrNull(k)
        while (i < w.length) {
            val c = w[i]; val n1 = at(i + 1); val n2 = at(i + 2)
            when (c) {
                'a', 'e', 'i', 'o', 'u', 'á', 'é', 'í', 'ó', 'ú', 'ü' -> {
                    val base = when (c) { 'á' -> 'a'; 'é' -> 'e'; 'í' -> 'i'; 'ó' -> 'o'; 'ú', 'ü' -> 'u'; else -> c }
                    out.add(Snd(base.toString(), true, i, c in "áéíóú"))
                }
                'b', 'v' -> out.add(Snd("b", false, i))
                'c' -> when {
                    n1 == 'h' -> { out.add(Snd("tʃ", false, i)); i++ }
                    n1 != null && n1 in "eiéí" -> out.add(Snd(th, false, i))
                    else -> out.add(Snd("k", false, i))
                }
                'd' -> out.add(Snd("d", false, i))
                'f' -> out.add(Snd("f", false, i))
                'g' -> when {
                    n1 == 'u' && n2 != null && n2 in "eiéí" -> { out.add(Snd("ɡ", false, i)); i++ }
                    n1 == 'ü' -> { out.add(Snd("ɡ", false, i)); out.add(Snd("w", false, i + 1)); i++ }
                    n1 != null && n1 in "eiéí" -> out.add(Snd("x", false, i))
                    else -> out.add(Snd("ɡ", false, i))
                }
                'h' -> {
                    // «hie» → ʝe, «hue» → we; si no, muda
                    if (n1 == 'i' && isV(n2) && i == 0) { out.add(Snd("ʝ", false, i)); i++ }
                    else if (n1 == 'u' && isV(n2) && i == 0) { out.add(Snd("w", false, i)); i++ }
                }
                'j' -> out.add(Snd("x", false, i))
                'k' -> out.add(Snd("k", false, i))
                'l' -> if (n1 == 'l') { out.add(Snd(ll, false, i)); i++ } else out.add(Snd("l", false, i))
                'm' -> out.add(Snd("m", false, i))
                'n' -> out.add(Snd("n", false, i))
                'ñ' -> out.add(Snd("ɲ", false, i))
                'p' -> out.add(Snd("p", false, i))
                'q' -> { out.add(Snd("k", false, i)); if (n1 == 'u') i++ }
                'r' -> {
                    val prevC = at(i - 1)
                    if (n1 == 'r') { out.add(Snd("r", false, i)); i++ }
                    else if (i == 0 || prevC == 'n' || prevC == 'l' || prevC == 's') out.add(Snd("r", false, i))
                    else out.add(Snd("ɾ", false, i))
                }
                's' -> out.add(Snd("s", false, i))
                't' -> out.add(Snd("t", false, i))
                'w' -> out.add(Snd("w", false, i))
                'x' -> { out.add(Snd("k", false, i)); out.add(Snd("s", false, i)) }
                'y' -> {
                    val prevV = isV(at(i - 1)); val nextV = isV(n1)
                    if (w.length == 1) out.add(Snd("i", true, i))
                    else if (!nextV) out.add(Snd("i", true, i))   // «hoy», «muy», «rey»
                    else if (prevV || i == 0 || true) out.add(Snd("ʝ", false, i))
                }
                'z' -> out.add(Snd(th, false, i))
                'ç' -> out.add(Snd("s", false, i))
                else -> { /* otras letras: nada */ }
            }
            i++
        }
        // diptongos: i/u sin acento junto a otra vocal → j/w (delante) o i/u (detrás, sin cambiar)
        val res = ArrayList<Snd>()
        for ((k, s) in out.withIndex()) {
            if (s.vowel && (s.ph == "i" || s.ph == "u") && !s.accent) {
                val nx = out.getOrNull(k + 1); val pv = out.getOrNull(k - 1)
                if (nx != null && nx.vowel && nx.ph != s.ph) { res.add(Snd(if (s.ph == "i") "j" else "w", false, s.letterIdx)); continue }
                if (pv != null && pv.vowel && pv.ph != s.ph && (strong(w.getOrNull(pv.letterIdx) ?: 'x') || pv.ph == "a" || pv.ph == "e" || pv.ph == "o")) { res.add(Snd(s.ph, true, s.letterIdx, false)); continue }
            }
            res.add(s)
        }
        return res
    }

    /** Qué vocal lleva el acento (su posición en la lista de sonidos), según las reglas de la ortografía. */
    private fun stressVowel(w: String, sym: List<Snd>): Int {
        val acc = sym.indexOfFirst { it.vowel && it.accent }
        if (acc >= 0) return acc
        // sílabas: cada vocal (las j/w ya no cuentan; dos vocales seguidas que no son diptongo, dos sílabas)
        val nuclei = ArrayList<Int>()
        var k = 0
        while (k < sym.size) {
            if (sym[k].vowel) {
                // una vocal seguida de i/u débil sin acento (ya marcada como vocal): es la misma sílaba (diptongo decreciente)
                val nx = sym.getOrNull(k + 1)
                nuclei.add(k)
                if (nx != null && nx.vowel && (nx.ph == "i" || nx.ph == "u") && !nx.accent && sym[k].ph != nx.ph) k++
            }
            k++
        }
        if (nuclei.isEmpty()) return -1
        if (nuclei.size == 1) return nuclei[0]
        val lastLetter = w.last()
        val penult = lastLetter in "aeiouns" || (lastLetter == 'y' && false)
        return if (penult) nuclei[nuclei.size - 2] else nuclei.last()
    }
}
