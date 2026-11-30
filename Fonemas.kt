package __PACKAGE__

import java.text.Normalizer

/**
 * Fase 4, parte 2 · De texto en español a fonemas, para la voz propia de Nova (Piper) sin la parte web.
 *
 * La parte web usaba espeak-ng (en WebAssembly) para esto, y las voces de Piper aprendieron a hablar con lo que saca
 * espeak. Aquí se hace lo mismo con las reglas del español tal como las aplica espeak (comparado frase a frase con lo
 * que sacaba la parte web, con acento de España y de Latinoamérica): cómo suena cada letra según las de al lado, dónde
 * va el acento y los acentos secundarios de las palabras largas, las palabras que no llevan acento (o lo llevan flojo),
 * los diptongos (con sus «ɪ» y «ʊ») y cuándo dos vocales van en sílabas distintas, la «ɛ» abierta, cómo cambian b, d y
 * g entre vocales y la n delante de b, p o g (también de una palabra a otra), los números, las siglas deletreadas, los
 * adverbios en -mente… y se escribe con los mismos símbolos, la marca del acento delante de su vocal y sus pausas.
 */
internal object Fonemas {
    /** Una frase (lo que espeak llama «oración»): sus fonemas, uno por símbolo, con los espacios entre palabras. */
    fun sentences(text: String, latam: Boolean): List<List<String>> {
        val out = ArrayList<List<String>>()
        var cur = ArrayList<String>()
        fun close(p: String?) {
            while (cur.isNotEmpty() && (cur.last() == " " || cur.last() in PAUSES)) cur.removeAt(cur.size - 1)
            if (cur.isEmpty()) return
            if (p != null) cur.add(p)
            out.add(cur); cur = ArrayList()
        }
        for (cl in clauses(normalize(text))) {
            val ph = clausePhonemes(cl.toks, latam, cl.punct !in PAUSES)
            if (ph.isNotEmpty()) cur.addAll(ph)
            if (cur.isEmpty()) continue   // (los signos del principio no se dicen)
            when (cl.punct) {
                ",", ":", ";" -> if (ph.isNotEmpty()) { cur.add(cl.punct); cur.add(" ") }
                ".", "?", "!" -> close(cl.punct)
                else -> { }
            }
        }
        // (al final del texto, la pausa que quede se queda, con su espacio, como en espeak: «Me has pedido: »)
        while (cur.isNotEmpty() && cur.last() == " " && (cur.size < 2 || cur[cur.size - 2] !in PAUSES)) cur.removeAt(cur.size - 1)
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
    private val PAUSES = setOf(",", ":", ";")
    private val VOWEL_PH = setOf("a", "e", "i", "o", "u", "ɛ", "ə", "ɪ", "ʊ")
    private const val W = 0        // una palabra
    private const val SPELL = 1    // una sigla: letra a letra
    private const val JOIN = 2     // varias palabras dichas como una («cuarenta y cinco», «por ciento»)
    private const val GLUE = 3     // palabras pegadas, cada una con su acento («lo-fi», «gin-tonic», «sido… Nova»)
    private const val CUT = 4      // comillas y paréntesis: no se dicen, pero cortan como una pausa (b, d, g fuertes después)
    private const val GLUE_CH = '\u2060'
    private class Tok(val w: String, val kind: Int = W, val parts: List<String> = emptyList(), val noSec: Boolean = false, val weak: Boolean = false, val num: Boolean = false)
    private class Clause(val toks: List<Tok>, val punct: String)

    private fun normalize(t: String): String {
        var s = t.replace(' ', ' ').replace('’', '\'').replace('‘', '\'')
        // (los puntos suspensivos: espeak pega las palabras de los lados en una sola, cada una con su acento)
        s = s.replace(ELLIPSIS_RE, GLUE_CH.toString()).replace(TWO_DOTS_RE, " ")
        return s
    }

    private val PUNCT = setOf(',', ':', ';', '.', '?', '!')
    private const val QUIET = "¿¡()[]{}«»\"“”—–<>|"
    private fun clauses(t: String): List<Clause> {
        val out = ArrayList<Clause>()
        val toks = ArrayList<Tok>()
        val sb = StringBuilder()
        fun flush() { if (sb.isNotEmpty()) { toks.addAll(expandToken(sb.toString())); sb.setLength(0) } }
        var i = 0
        while (i < t.length) {
            val c = t[i]
            val next = t.getOrNull(i + 1)
            if (c in PUNCT) {
                // dentro de un número: «1.500», «3,5», «3:45»
                if ((c == '.' || c == ',' || c == ':') && sb.isNotEmpty() && sb.last().isDigit() && next != null && next.isDigit()) { sb.append(c); i++; continue }
                // pegado a lo que sigue («Nova:00», «v.list», «www.algo.com»): no es pausa; el punto entre letras se dice
                if (next != null && !next.isWhitespace() && next !in PUNCT && next !in QUIET) {
                    val letters = sb.isNotEmpty() && sb.last().isLetter() && next.isLetter()
                    flush()
                    if (c == '.' && letters) toks.add(Tok("punto"))
                    i++; continue
                }
                flush()
                // (los signos seguidos cuentan como uno: «?!», «!!»)
                var p = c
                while (i + 1 < t.length && (t[i + 1] in PUNCT || t[i + 1] in QUIET)) { i++; if (t[i] == '?' || t[i] == '!') p = t[i] else if (t[i] == '.' && p !in "?!") p = '.' }
                out.add(Clause(ArrayList(toks), p.toString())); toks.clear()
            } else if (c.isWhitespace()) flush()
            else if (c in QUIET) { flush(); if (toks.isNotEmpty() && toks.last().kind != CUT) toks.add(Tok("", CUT)) }
            else if (c == '·') { flush(); toks.add(Tok("punto")); toks.add(Tok("medio")) }
            else sb.append(c)
            i++
        }
        flush()
        if (toks.isNotEmpty()) out.add(Clause(ArrayList(toks), ""))
        return out
    }

    private val NUM_RE = Regex("^(\\d+(?:[.:,]\\d+)*)(%|º|ª|°c|°C|ºc|ºC|°)?$")
    private val PARTS_RE = Regex("\\d+|[^\\d]+")
    private val CAMEL_RE = Regex("(?<=\\p{Ll})(?=\\p{Lu}\\p{Ll})")
    private val ELLIPSIS_RE = Regex("(…|\\.{3,})\\s*")
    private val TWO_DOTS_RE = Regex("\\.{2}")
    private const val VOWELS = "aeiouáéíóúü"
    private val ABBR = mapOf("etc" to "etcétera", "dr" to "doctor", "dra" to "doctora", "sr" to "señor", "sra" to "señora", "srta" to "señorita", "ej" to "ejemplo")
    /** (en mayúsculas, pero espeak las lee como palabras) */
    private val CAPS_WORDS = setOf("ok")
    /** Un trozo de texto entre espacios → lo que se dice (palabras, números en letra, siglas, símbolos…). */
    private fun expandToken(tok0: String): List<Tok> {
        val tok = tok0.trim('\'', '-', '*', '_', '/', '#', '~', '^', '`')
        if (tok.isEmpty()) return emptyList()
        when (tok) {
            "&" -> return listOf(Tok("y"))
            "%" -> return listOf(Tok("por ciento", JOIN, listOf("por", "ciento")))
            "+" -> return listOf(Tok("más"))
            "@" -> return listOf(Tok("arroba"))
            "=" -> return listOf(Tok("igual"))
            "€" -> return listOf(Tok("euros"))
            "°c", "°C", "ºc", "ºC" -> return listOf(Tok("grados"), Tok("c", SPELL))
            "°", "º" -> return listOf(Tok("grados"))
        }
        // números: «25%», «3:45», «1.500», «3,5», «2º», «7ª», «25°C»
        NUM_RE.find(tok)?.let { m ->
            val num = m.groupValues[1]; val suf = m.groupValues[2]
            if (suf == "º" || suf == "ª") ordinal(num, suf == "ª")?.let { return listOf(it) }
            val out = ArrayList(numberToks(num))
            when (suf) { "%" -> out.add(Tok("por ciento", JOIN, listOf("por", "ciento"))); "°c", "°C", "ºc", "ºC" -> { out.add(Tok("grados")); out.add(Tok("c", SPELL)) }; "°" -> out.add(Tok("grados")) }
            return out
        }
        ABBR[tok.lowercase()]?.let { return listOf(Tok(it)) }
        if (DICT.containsKey(tok.lowercase()) && tok.all { it.isLetter() }) return listOf(Tok(tok.lowercase()))
        // pegadas (puntos suspensivos, guiones: «lo-fi», «K-pop», «gin-tonic»): una palabra, cada parte con su acento
        if (tok.contains(GLUE_CH) || (tok.contains('-') && tok.split('-').all { p -> p.isNotEmpty() && p.all { it.isLetter() } })) {
            val ps = tok.split(GLUE_CH, '-').filter { it.isNotEmpty() }
            if (ps.size == 1) return expandToken(ps[0])
            val sub = ps.map { expandToken(it) }
            if (sub.all { it.size == 1 && (it[0].kind == W || it[0].kind == SPELL) }) return listOf(Tok(tok, GLUE, sub.map { if (it[0].kind == SPELL) "#spell:" + it[0].w else it[0].w }))
            return sub.flatten()
        }
        // la barra se dice («barra»)
        if (tok.contains('/')) return tok.split('/').filter { it.isNotEmpty() }.flatMapIndexed { i, x -> (if (i > 0) listOf(Tok("barra")) else emptyList()) + expandToken(x) }
        if (tok.contains('-') || tok.contains('_')) return tok.split('-', '_').filter { it.isNotEmpty() }.flatMap { expandToken(it) }
        // letras y números pegados («mp3», «M4A», «v3»)
        val parts = PARTS_RE.findAll(tok).map { it.value }.toList()
        if (parts.size > 1) return parts.flatMap { expandToken(it) }
        val clean = tok.filter { it.isLetter() || it == '\'' }
        if (clean.isEmpty()) return emptyList()
        // palabras pegadas con mayúscula en medio («YouTube»)
        val camel = CAMEL_RE.split(clean)
        if (camel.size > 1) return camel.flatMap { expandToken(it) }
        val low = clean.lowercase()
        val vowels = low.count { it in VOWELS || it == 'y' }
        // siglas («DJ», «API», «MB»): en mayúsculas y cortas, o sin vocales: letra a letra
        if (clean.length >= 2 && clean.all { it.isUpperCase() } && (clean.length <= 3 || vowels == 0) && low !in CAPS_WORDS) return listOf(Tok(low, SPELL))
        if (clean.length >= 2 && vowels == 0) return listOf(Tok(low, SPELL))
        // una letra suelta: las vocales (y la «y») son palabras; las otras, su nombre
        if (clean.length == 1 && low[0] !in "aeiouyáéíóú") return listOf(Tok(low, SPELL))
        return listOf(Tok(low.filter { it.isLetter() }))
    }

    // ---------------------------------------------------------------- los números, en palabras (como los dice espeak)
    private val UNITS = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince")
    private val TENS = listOf("", "", "veinte", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
    private val HUNDREDS = listOf("", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos")
    private fun numberToks(s: String): List<Tok> {
        if (s.contains(':')) return s.split(':').filter { it.isNotEmpty() }.flatMap { numberToks(it) }
        if (s.contains(',')) { val (a, b) = s.split(',', limit = 2); return numberToks(a) + Tok("coma") + numberToks(b) }
        if (s.contains('.')) {
            val p = s.split('.')
            // «1.500»: los miles; «2.3»: «dos punto tres»
            if (p.size > 1 && p.drop(1).all { it.length == 3 } && p[0].length in 1..3) return numberToks(p.joinToString(""))
            return p.filter { it.isNotEmpty() }.flatMapIndexed { i, x -> (if (i > 0) listOf(Tok("punto", weak = true)) else emptyList()) + numberToks(x) }
        }
        if (s.isEmpty()) return emptyList()
        // los ceros de delante se dicen («05» → cero cinco)
        if (s.length > 1 && s[0] == '0') return listOf(Tok("cero")) + numberToks(s.substring(1))
        val n = s.toLongOrNull() ?: return s.map { Tok(UNITS[it - '0'], num = true) }
        return cardinal(n, false).map { if (it.kind == W) Tok(it.w, W, it.parts, it.noSec, it.weak, num = true) else it }
    }
    private fun cardinal(n: Long, afterThousand: Boolean): List<Tok> {
        if (n < 0) return listOf(Tok("menos")) + cardinal(-n, false)
        if (n < 16) return listOf(Tok(UNITS[n.toInt()]))
        if (n < 20) return listOf(Tok(when (n.toInt()) { 16 -> "dieciséis"; 17 -> "diecisiete"; 18 -> "dieciocho"; else -> "diecinueve" }))
        if (n == 20L) return listOf(Tok("veinte"))
        if (n < 30) {
            val w = when (n.toInt() - 20) { 1 -> "veintiuno"; 2 -> "veintidós"; 3 -> "veintitrés"; 6 -> "veintiséis"; else -> "veinti" + UNITS[n.toInt() - 20] }
            return listOf(Tok(w, noSec = afterThousand))
        }
        if (n < 100) {
            val t = TENS[(n / 10).toInt()]; val u = n % 10
            return if (u == 0L) listOf(Tok(t)) else listOf(Tok("$t y ${UNITS[u.toInt()]}", JOIN, listOf(t, "#i", UNITS[u.toInt()])))
        }
        if (n == 100L) return listOf(Tok("cien", num = true))
        if (n < 1000) { val r = n % 100; return listOf(Tok(HUNDREDS[(n / 100).toInt()])) + (if (r == 0L) emptyList() else cardinal(r, afterThousand)) }
        if (n < 1_000_000) {
            val th = n / 1000; val r = n % 1000
            val a = if (th == 1L) listOf(Tok("mil")) else apocope(cardinal(th, false)) + Tok("mil")
            return a + (if (r == 0L) emptyList() else cardinal(r, true))
        }
        if (n < 1_000_000_000_000) {
            val mi = n / 1_000_000; val r = n % 1_000_000
            val a = if (mi == 1L) listOf(Tok("un"), Tok("millón")) else apocope(cardinal(mi, false)) + Tok("millones")
            return a + (if (r == 0L) emptyList() else cardinal(r, false))
        }
        return n.toString().map { Tok(UNITS[it - '0']) }
    }
    /** «uno» → «un» delante de «mil» y «millones» (y «veintiuno» → «veintiún»). */
    private fun apocope(l: List<Tok>): List<Tok> {
        if (l.isEmpty()) return l
        val last = l.last()
        val fixed = when {
            last.kind == W && last.w == "uno" -> Tok("un")
            last.kind == W && last.w == "veintiuno" -> Tok("veintiún", noSec = last.noSec)
            last.kind == JOIN && last.parts.lastOrNull() == "uno" -> Tok(last.w.removeSuffix("uno") + "un", JOIN, last.parts.dropLast(1) + "un")
            else -> last
        }
        return l.dropLast(1) + fixed
    }
    private val ORD = listOf("", "primer", "segund", "tercer", "cuart", "quint", "sext", "séptim", "octav", "noven", "décim")
    private fun ordinal(num: String, fem: Boolean): Tok? {
        val n = num.toIntOrNull() ?: return null
        if (n !in 1..10) return null
        // (los de «1º», «7ª» los dice espeak a su manera: «pɾimˈɛɾo», «sˈɛtima»)
        val w = ORD[n] + (if (fem) "a" else "o")
        return Tok(if (DICT.containsKey("#$w")) "#$w" else w)
    }

    // ---------------------------------------------------------------- una pausa entera: sus palabras, en fonemas
    /** Sin acento: los artículos, los pronombres de delante del verbo, las preposiciones cortas, «que», «y»… */
    private val UNSTRESSED = setOf("el", "la", "los", "las", "lo", "le", "les", "me", "te", "se", "nos", "os", "de", "del", "a", "al", "en", "con", "por", "sin",
        "y", "e", "o", "u", "que", "si", "mi", "tu", "su", "mis", "tus", "sus", "quien", "quienes")
    /** Con el acento flojo (secundario), salvo al final de la frase: «para», «como», «cuando», «hasta»… */
    private val WEAK = setOf("para", "pero", "porque", "como", "cuando", "donde", "desde", "entre", "hacia", "hasta", "sobre", "mientras", "bajo",
        "cuanto", "coma")

    private fun clausePhonemes(toks: List<Tok>, latam: Boolean, sentenceEnd: Boolean = true): List<String> {
        val out = ArrayList<String>()
        for ((ti, t) in toks.withIndex()) {
            val lastInClause = ti == toks.size - 1
            if (t.kind == CUT) { if (out.isNotEmpty() && out.last() != "|") out.add("|"); continue }
            val ph: List<String> = when (t.kind) {
                SPELL -> spelled(t.w, latam)
                GLUE -> t.parts.map { p -> if (p.startsWith("#spell:")) spelled(p.removePrefix("#spell:"), latam) else word(p, latam, lastWord = false) ?: emptyList() }.filter { it.isNotEmpty() }
                    .flatMapIndexed { k, x -> if (k > 0) listOf("~") + x else x }
                JOIN -> {
                    val r = ArrayList<String>()
                    for ((pi, p) in t.parts.withIndex()) {
                        if (p == "#i") { r.add("i"); continue }
                        val wp = word(p, latam, lastWord = false) ?: continue
                        r.addAll(if (pi < t.parts.size - 1) demote(wp) else wp)
                    }
                    r
                }
                else -> word(t.w, latam, lastInClause, t.noSec, t.weak, lastInSentence = lastInClause && sentenceEnd) ?: emptyList()
            }
            if (ph.isEmpty()) continue
            if (out.isNotEmpty() && out.last() == "|") { out.removeAt(out.size - 1); out.add(" "); out.add("|") } else if (out.isNotEmpty()) out.add(" ")
            // (los números no juntan su n con la palabra de después: «cien búsquedas» → θjˈen bˈuskeðas)
            out.addAll(if (t.num && ph.last() == "n") ph.dropLast(1) + "N" else ph)
        }
        return finish(out)
    }
    /** El acento de una palabra que va dentro de otra («cuarenta» en «cuarenta y cinco»): secundario. */
    private fun demote(l: List<String>): List<String> = l.map { if (it == "ˈ") "ˌ" else it }

    /**
     * Lo que pasa de un sonido a otro, también de una palabra a la siguiente: la n delante de b, p (m) o de g, j (ŋ);
     * b, d y g, oclusivas tras pausa o nasal (la d también tras l) y suaves (β, ð, ɣ) en lo demás; y la «ll» de
     * Latinoamérica al principio de palabra (ʝ, o dʒ tras nasal).
     */
    private fun finish(l: ArrayList<String>): List<String> {
        fun nextPh(i: Int): String? { var k = i + 1; while (k < l.size) { val s = l[k]; if (s != " " && s != "ˈ" && s != "ˌ" && s != "~") return if (s == "|") null else s; k++ }; return null }
        fun vowelAhead(i: Int): Boolean { var k = i + 1; while (k < l.size) { val s = l[k]; if (s == " " || s == "|" || s == "~") return false; if (s in VOWEL_PH) return true; k++ }; return false }
        fun nextRaw(i: Int): String? { var k = i + 1; while (k < l.size) { val s = l[k]; if (s != "ˈ" && s != "ˌ" && s != "~") return s; k++ }; return null }
        for (i in l.indices) if (l[i] == "n") {
            when (nextPh(i)) { "p", "b", "B" -> l[i] = "m"; "ɡ", "x", "G" -> l[i] = "ŋ" }
        }
        var prev: String? = null
        val out = ArrayList<String>(l.size + 4)
        for ((i, s) in l.withIndex()) {
            if (s == "|") { prev = null; continue }   // (comillas, paréntesis: como una pausa)
            if (s == "~") continue                     // (la juntura de dos palabras pegadas)
            var p = s
            when (s) {
                "b", "d", "ɡ" -> {
                    val nx = nextRaw(i)
                    // fuertes: tras pausa o nasal, al final de la palabra, y la d delante de w («me duermo» → dwˈeɾmo)
                    val stop = prev == null || prev == "m" || prev == "n" || prev == "ŋ" || prev == "ɲ" || !vowelAhead(i) || (s == "d" && nx == "w")
                    if (!stop) p = when (s) { "b" -> "β"; "d" -> "ð"; else -> "ɣ" }
                }
                "D" -> p = "d"
                "B" -> p = "b"
                "G" -> p = "ɡ"
                "N" -> p = "n"
                "L" -> p = if (prev == "m" || prev == "n" || prev == "ŋ") "dʒ" else "ʝ"
                "ʝ" -> if (prev == "m" || prev == "n" || prev == "ŋ") p = "dʒ"
            }
            if (p == "dʒ") { out.add("d"); out.add("ʒ") } else if (p == "tʃ") { out.add("t"); out.add("ʃ") } else out.add(p)
            if (s != " " && s != "ˈ" && s != "ˌ") prev = if (p == "dʒ") "ʒ" else p
        }
        return out
    }

    // ---------------------------------------------------------------- las palabras que espeak dice a su manera
    private val DICT: Map<String, List<String>> = mapOf(
        "ser" to "s ˈe r", "diez" to "d j ˈɛ θ", "méxico" to "m ˈɛ x i k o", "#primero" to "p ɾ i m ˈɛ ɾ o", "#primera" to "p ɾ i m ˈɛ ɾ a",
        "#séptimo" to "s ˈɛ t i m o", "#séptima" to "s ˈɛ t i m a", "sesenta" to "s ɛ s ˈɛ n t a",
        "veintiuno" to "b ˌe ɪ n t i ˈu n o", "veintiún" to "b ˌe ɪ n t i ˈu n", "veintiséis" to "b ˌe ɪ n t i s ˈe ɪ s",
        "dieciséis" to "d j ˌe θ i s ˈe ɪ s",
        "facebook" to "f ˈe ɪ s b u k", "iphone" to "ˈa ɪ f o n", "apple" to "ˈa p ə l",
        "you" to "ʝ ˈo w", "google" to "ɡ ˈu ɡ ə l", "app" to "ˈa p p", "jazz" to "D ʒ ˈa s", "android" to "ˈa n D ɾ o ɪ D", "cloud" to "k l ˈo w D",
        "mente" to "m ˈe n t e", "punto" to "p ˈu n t o"
    ).mapValues { e -> e.value.split(' ').flatMap { if (it.length > 1 && (it[0] == 'ˈ' || it[0] == 'ˌ')) listOf(it.substring(0, 1), it.substring(1)) else listOf(it) } }

    /** Una palabra → sus fonemas (con la marca del acento delante de su vocal, como espeak). */
    private fun word(w: String, latam: Boolean, lastWord: Boolean, noSec: Boolean = false, weak: Boolean = false, lastInSentence: Boolean = false): List<String>? {
        if (w.isEmpty()) return null
        if (weak && w == "punto") return listOf("p", "u", "n", "t", "o")
        DICT[w]?.let { d0 -> val d = if (noSec) d0.filter { it != "ˌ" } else d0; return if (latam) d.map { if (it == "θ") "s" else if (it == "ʎ") "ʝ" else it } else d }
        // los adverbios en -mente: dos palabras en una, cada una con su acento («últimamente» → ˈultimamˈente)
        if (w.length >= 8 && w.endsWith("mente")) {
            val base = word(w.dropLast(5), latam, false, noSec = true) ?: return null
            return base + DICT["mente"]!!
        }
        val sym = letterSounds(w, latam)
        if (sym.isEmpty()) return null
        val nuclei = sym.indices.filter { sym[it].vowel }
        if (nuclei.isEmpty()) return sym.flatMap { splitPh(it.ph) }
        // el acento: el de la tilde; si no, en la penúltima si acaba en vocal, n o s, y si no, en la última
        val acc = nuclei.indexOfFirst { sym[it].accent }
        val p = if (acc >= 0) acc else if (nuclei.size == 1) 0 else {
            val lastLetter = w.last()
            val yVowel = lastLetter == 'y' && sym.last().vowel   // («bunny», «whisky»: la y del final, de vocal)
            if (lastLetter in "aeiouns" || yVowel) nuclei.size - 2 else nuclei.size - 1
        }
        val stressMark = HashMap<Int, String>()   // posición en «sym» → marca
        val unstressed = w in UNSTRESSED && !lastInSentence
        val isWeak = w in WEAK && !lastWord
        if (!unstressed) {
            stressMark[nuclei[p]] = if (isWeak) "ˌ" else "ˈ"
            // las palabras largas: acento secundario en la primera sílaba (y en las alternas) si hay al menos una sílaba
            // en medio antes del acento
            if (!isWeak && !noSec) {
                var k = 0; while (k <= p - 2) { stressMark[nuclei[k]] = "ˌ"; k += 2 }
                // (y después, si quedan al menos tres sílabas: «pégamelo» → pˈeɣamˌelo)
                k = p + 2; while (k < nuclei.size - 1) { stressMark[nuclei[k]] = "ˌ"; k += 2 }
            }
        }
        val res = ArrayList<String>()
        for ((i, s) in sym.withIndex()) {
            var ph = s.ph
            val mark = stressMark[i]
            // la «e» con el acento, delante de n y otra consonante, es abierta (ɛ): «siento», «venga», «momento»
            if (mark == "ˈ" && ph == "e" && !s.accent && !noOpenE(w)) {
                val n1 = sym.getOrNull(i + 1); val n2 = sym.getOrNull(i + 2)
                if (n1 != null && n1.ph == "n" && n2 != null && !n2.vowel && n2.ph != "j" && n2.ph != "w") ph = "ɛ"
            }
            if (mark != null) res.add(mark)
            res.addAll(splitPh(ph))
        }
        return res
    }
    /** (los cientos compuestos los dice con «e»: «doscientos», «seiscientos»…) */
    private fun noOpenE(w: String) = w.endsWith("cientos") || w.endsWith("cientas")
    private fun splitPh(p: String): List<String> = when (p) { "tʃ", "dʒ" -> listOf(p); "jj" -> listOf("j", "j"); else -> p.map { it.toString() } }

    // ---------------------------------------------------------------- las siglas, letra a letra («DJ» → ðˌexˈota)
    private val LETTER = mapOf('a' to "a", 'b' to "b e", 'c' to "θ e", 'd' to "d e", 'e' to "e", 'f' to "e f e", 'g' to "x e", 'h' to "a tʃ e", 'i' to "i",
        'j' to "x o t a", 'k' to "k a", 'l' to "e l e", 'm' to "e m e", 'n' to "e n e", 'ñ' to "e ɲ e", 'o' to "o", 'p' to "p e", 'q' to "k u", 'r' to "e r e",
        's' to "e s e", 't' to "t e", 'u' to "u", 'v' to "u b e", 'w' to "u b e d o b l e", 'x' to "e k i s", 'y' to "i ɡ ɾ j e ɡ a", 'z' to "θ e t a",
        'á' to "a", 'é' to "e", 'í' to "i", 'ó' to "o", 'ú' to "u")
    private fun spelled(w: String, latam: Boolean): List<String> {
        val out = ArrayList<String>()
        val letters = w.filter { LETTER.containsKey(it) }
        for ((i, c) in letters.withIndex()) {
            val last = i == letters.length - 1
            val name = if (latam && c == 'v') "b e" else if (latam && c == 'w') "d o b l e b e" else LETTER[c]!!
            val sy = name.split(' ').map { if (latam && it == "θ") "s" else it }
            val v = sy.indexOfFirst { it in listOf("a", "e", "i", "o", "u") }
            for ((k, s) in sy.withIndex()) {
                if (k == v) out.add(if (last) "ˈ" else "ˌ")
                // (el nombre de la letra que se dice con más fuerza, si empieza por «e», con la e abierta: «ˈɛse», «ˈɛme»)
                out.add(if (k == v && last && k == 0 && s == "e" && sy.size > 1) "ɛ" else s)
            }
        }
        return out.flatMap { splitPh(it) }
    }

    // ---------------------------------------------------------------- las letras → sonidos
    private class Snd(val ph: String, val vowel: Boolean, val letterIdx: Int, val accent: Boolean = false, val hiatus: Boolean = false)
    private fun isV(c: Char?) = c != null && c in VOWELS

    /** Las letras → sonidos (cada vocal, marcada como vocal; las i/u que van con otra vocal → j/w o ɪ/ʊ). */
    private fun letterSounds(w: String, latam: Boolean): List<Snd> {
        val out = ArrayList<Snd>()
        val th = if (latam) "s" else "θ"
        var i = 0
        fun at(k: Int): Char? = w.getOrNull(k)
        while (i < w.length) {
            val c = w[i]; val n1 = at(i + 1); val n2 = at(i + 2)
            when (c) {
                'a', 'e', 'i', 'o', 'u', 'á', 'é', 'í', 'ó', 'ú', 'ü' -> {
                    val base = when (c) { 'á' -> 'a'; 'é' -> 'e'; 'í' -> 'i'; 'ó' -> 'o'; 'ú', 'ü' -> 'u'; else -> c }
                    out.add(Snd(base.toString(), true, i, c in "áéíóú", hiatus = c == 'ü' || (at(i - 1) == 'h' && isV(at(i - 2)))))   // («pingüino», «prohibido»)
                }
                'b', 'v' -> out.add(Snd("b", false, i))
                'c' -> when {
                    n1 == 'h' -> { out.add(Snd("tʃ", false, i)); i++ }
                    n1 == 'k' -> { }   // «rock»
                    n1 != null && n1 in "eiéí" -> if (!(latam && at(i - 1) == 's')) out.add(Snd(th, false, i))   // (Latinoamérica: «escena» → esˈena)
                    else -> out.add(Snd("k", false, i))
                }
                'd' -> out.add(Snd("d", false, i))
                'f' -> out.add(Snd("f", false, i))
                'g' -> when {
                    n1 == 'u' && n2 != null && n2 in "eiéí" -> { out.add(Snd("ɡ", false, i)); i++ }
                    n1 == 'n' -> out.add(Snd("G", false, i))   // («diagnóstico»: g fuerte delante de n)
                    n1 != null && n1 in "eiéí" -> out.add(Snd("x", false, i))
                    else -> out.add(Snd("ɡ", false, i))
                }
                'h' -> {
                    // «hie» → ʝe, «hue» → we; si no, muda
                    if (n1 == 'i' && isV(n2) && i == 0) { out.add(Snd("j", false, i)); i++ }
                    else if (n1 == 'u' && isV(n2) && i == 0) { out.add(Snd("w", false, i)); i++ }
                }
                'j' -> out.add(Snd("x", false, i))
                'k' -> out.add(Snd("k", false, i))
                'l' -> if (n1 == 'l') {
                    if (!latam) out.add(Snd("ʎ", false, i))
                    else out.add(Snd(if (i == 0) "L" else if (i + 2 >= w.length) "ʎ" else "jj", false, i))   // (Latinoamérica: «ʝ» al empezar, «jj» entre vocales)
                    i++
                } else out.add(Snd("l", false, i))
                'm' -> out.add(Snd("m", false, i))
                'n' -> out.add(Snd("n", false, i))
                'ñ' -> out.add(Snd("ɲ", false, i))
                'p' -> { out.add(Snd("p", false, i)); if (n1 == 't') out.add(Snd("ː", false, i)) }   // («acepto» → aθˈepːto)
                'q' -> { out.add(Snd("k", false, i)); if (n1 == 'u') i++ }
                'r' -> {
                    val prevC = at(i - 1)
                    if (n1 == 'r') { out.add(Snd("r", false, i)); i++ }
                    else if (i == 0 || prevC == 'n' || prevC == 'l' || prevC == 's') out.add(Snd("r", false, i))
                    else out.add(Snd("ɾ", false, i))
                }
                's' -> if (n1 == 'h' && i == 0) { out.add(Snd("ʃ", false, i)); i++ } else out.add(Snd("s", false, i))
                't' -> out.add(Snd("t", false, i))
                'w' -> out.add(Snd("w", false, i))
                'x' -> { if (i > 0) out.add(Snd("k", false, i)); out.add(Snd("s", false, i)) }   // («xilófono» → s)
                'y' -> {
                    val pv = at(i - 1)
                    when {
                        w.length == 1 -> out.add(Snd("i", true, i))
                        isV(n1) -> out.add(Snd("ʝ", false, i))
                        pv != null && pv in "aeoáéó" -> out.add(Snd("ɪ", false, i))   // «hoy», «hay», «rey»
                        pv != null && isV(pv) -> out.add(Snd("j", false, i))           // «muy»
                        else -> out.add(Snd("i", true, i))
                    }
                }
                'z' -> out.add(Snd(th, false, i))
                'ç' -> out.add(Snd("s", false, i))
                else -> { /* otras letras: nada */ }
            }
            i++
        }
        // las i/u sin tilde junto a otra vocal: delante de vocal, j/w (salvo tras l o r, o al principio: ahí, otra
        // sílaba: «luego» → lu-e-go, «prueba», «biblioteca»); detrás de a, e, o (y sin vocal después), ɪ/ʊ («aire»,
        // «auto», «neurona»)
        val res = ArrayList<Snd>()
        for ((k, s) in out.withIndex()) {
            if (s.vowel && (s.ph == "i" || s.ph == "u") && !s.accent && !s.hiatus) {
                val nx = out.getOrNull(k + 1); val pv = res.lastOrNull()
                val before = w.getOrNull(s.letterIdx - 1)
                // (otra sílaba: la i tras l —«biblioteca»—; la u tras l o r —«luego», «prueba», «ruido»—)
                val apart = before == 'l' || (s.ph == "u" && before == 'r')
                if (nx != null && nx.vowel && nx.ph != s.ph && s.letterIdx > 0 && !apart) {
                    res.add(Snd(if (s.ph == "i") "j" else "w", false, s.letterIdx)); continue
                }
                if (pv != null && pv.vowel && !pv.accent && pv.ph in listOf("a", "e", "o") && (nx == null || !nx.vowel) && pv.letterIdx == s.letterIdx - 1) {
                    res.add(Snd(if (s.ph == "i") "ɪ" else "ʊ", false, s.letterIdx)); continue
                }
            }
            res.add(s)
        }
        return res
    }
}
