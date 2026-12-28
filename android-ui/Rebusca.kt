package __PACKAGE__

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Lo que sale de tu música para lo escrito: artistas, discos y listas; canciones; y versos de sus letras, cada cosa con lo que más casa delante. */
internal class Tuyo(val montones: List<Monton>, val canciones: List<String>, val versos: List<Hallar.EnLetra>) {
    val vacio: Boolean get() = montones.isEmpty() && canciones.isEmpty() && versos.isEmpty()
    /** Los [n] primeros, con al menos uno de cada clase si los hay. */
    fun asoman(n: Int): List<Monton> {
        if (montones.size <= n) return montones
        val van = montones.distinctBy { it.tipo }.take(n).toHashSet(); for (m in montones) { if (van.size >= n) break; van.add(m) }
        return montones.filter { it in van }
    }
    /** Los versos de las canciones que no están ya a la vista. */
    fun versosSin(ids: List<String>): List<Hallar.EnLetra> { val s = ids.toSet(); return versos.filter { it.id !in s } }
}
/** Una canción de internet, lo justo para no repetirla. */
internal class DeFuera(val id: String, val titulo: String, val artista: String)
/** Un género de radio: su etiqueta en el directorio, su nombre y su color. */
internal class Genero9(val id: String, val nombre: String, val tono: Float)

/**
 * 9.0 beta 5 · Qué enseña «Buscar» según se escribe: lo tuyo (artistas, discos, listas, canciones y versos), lo de fuera sin repetir y sin lo
 * que ya tienes, y las emisoras con su nombre limpio, su país y su género en español. Sin nada de Android: se prueba en el ordenador
 * (pruebas/buscar).
 */
internal object Rebusca {
    // ================================================================ lo escrito
    enum class Que { NADA, ENLACE, BUSCA }
    private val LINK = Regex("(?:https?://|\\bwww\\.|\\b(?:m\\.|music\\.)?youtube\\.com/|\\byoutu\\.be/)\\S{4,}", RegexOption.IGNORE_CASE)
    fun que(q: String): Que = if (q.isBlank()) Que.NADA else if (LINK.containsMatchIn(q)) Que.ENLACE else Que.BUSCA
    /** ¿Da para preguntar en internet? */
    fun pide(q: String): Boolean = que(q) == Que.BUSCA && Hallar.llana(q).length >= 2

    // ================================================================ lo tuyo
    /** Tu música, lista para buscar en ella cada vez que se escribe una letra. */
    class Fondo(private val canciones: List<Buscada>, artistas: List<Monton>, discos: List<Monton>, listas: List<Monton>) {
        private class Clase(l: List<Monton>, private val deQuien: Boolean) {
            private val por = l.associateBy { it.clave }; private val b = l.map { Buscada(it.clave, it.nombre, if (deQuien) it.sub else "", "", it.seg.toFloat()) }
            /** Los que casan y si lo llevan tal cual. (Un disco, solo si algo de lo escrito está en su nombre: para lo demás ya está su artista.) */
            fun busca(q: String): Pair<List<Monton>, Boolean> {
                val r = Hallar.canciones(q, b); if (r.isEmpty()) return emptyList<Monton>() to false
                val tal = b.first { it.id == r[0] }.let { Hallar.casa(q, it) }
                return r.mapNotNull { por[it] }.let { l -> if (!deQuien) l else l.filter { Hallar.marca(it.nombre, q).isNotEmpty() || Hallar.canciones(q, listOf(Buscada("", it.nombre, ""))).isNotEmpty() } } to tal
            }
        }
        // (un disco de una sola canción no aporta nada: ya sale la canción)
        private val clases = listOf(Clase(artistas.filter { it.clave.isNotEmpty() }, false), Clase(discos.filter { it.ids.size > 1 }, true), Clase(listas, false))
        /** Si algo tuyo se llama como lo escrito, lo que solo se le parece no sale. */
        fun busca(q: String, letras: List<Hallar.Letra>): Tuyo {
            if (Hallar.llana(q).isEmpty()) return Tuyo(emptyList(), emptyList(), emptyList())
            val c = Hallar.canciones(q, canciones); val m = clases.map { it.busca(q) }; val v = Hallar.letras(q, letras)
            val tal = c.isNotEmpty() && Hallar.casa(q, canciones.first { it.id == c[0] }); val igual = tal || m.any { it.second && it.first.isNotEmpty() }
            return Tuyo(m.filter { it.second || !igual }.flatMap { it.first }, if (tal || !igual) c else emptyList(), if (igual) v.filter { it.igual } else v)
        }
    }

    // ================================================================ lo de fuera
    private const val VERSION = "remaster\\w*|remasteriz\\w*|live|en vivo|en directo|directo|ac[uú]stic[oa]?|unplugged|official|oficial|video|v[ií]deo|audio|lyrics?|letra|visuali[sz]er|hd|hq|4k|radio edit|(?:single|album|original) version|versi[oó]n (?:original|del? \\S+)|mono|stereo"
    private val PARENTESIS = Regex("\\s+[(\\[](?![^)\\]]*\\bremix\\b)(?:\\s*(?:feat|ft|featuring|with|con)\\b|(?:[^)\\]]*\\b)?(?:$VERSION)\\b)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
    private val GUION = Regex("\\s+[-–—]\\s+(?![^-–—]*\\bremix\\b)(?:[^-–—]*\\b)?(?:$VERSION)\\b.*$", RegexOption.IGNORE_CASE); private val PIDE_VERSION = Regex("\\b(?:$VERSION)\\b", RegexOption.IGNORE_CASE)
    /** El nombre de una canción sin lo que dice qué versión es ni quién más canta: «Luna - Remastered 2011» es «Luna». */
    fun limpia(s: String): String = GUION.replace(PARENTESIS.replace(s, ""), "").trim()
    private fun llavesDe(titulo: String, artista: String): List<String> { val t = Hallar.llana(titulo); return if (t.isEmpty()) emptyList() else Discoteca.quienes(artista) { true }.map { t + "|" + Hallar.llana(it) } }
    /** Por dónde se reconoce una canción (una llave por cada uno que la canta), aunque el archivo se llame «Zoé - Luna (Video Oficial)». */
    fun llaves(titulo: String, artista: String): List<String> {
        val p = titulo.split(" - ", limit = 2); val o = llavesDe(limpia(titulo), artista)
        return if (p.size == 2) o + llavesDe(limpia(p[1]), p[0]) else o
    }
    /** Las de fuera, cada canción una vez y sin las que ya tienes ([mias], sus [llaves]). Si lo que se busca es una versión («en vivo»), las versiones cuentan. */
    fun sueltas(q: String, l: List<DeFuera>, mias: Set<String>): List<String> {
        val versiones = PIDE_VERSION.containsMatchIn(q); val vistas = HashSet<String>()
        return l.filter { x -> val k = if (versiones) llavesDe(x.titulo, x.artista) else llaves(x.titulo, x.artista); if (k.any { it in mias || it in vistas }) false else { vistas.addAll(k); true } }.map { it.id }
    }

    // ================================================================ las radios
    private const val FORMATO = "(?:mp3|he-?aac|aac\\+?|aacp|ogg|opus|flac|m3u8?|pls|hls|stereo|est[eé]reo|mono|hq|hd|hi-?fi|high quality|\\d{2,3}\\s?(?:kbit/s|kbits?|kbps|kb/s|kbs|kb|k))"
    private const val FORMATOS = "$FORMATO(?:[\\s,/|-]+$FORMATO)*"
    private val EN_PAREN = Regex("\\s*[(\\[{]\\s*$FORMATOS\\s*[)\\]}]", RegexOption.IGNORE_CASE); private val AL_FINAL = Regex("(?:\\s*[-–—|,·/]+\\s*|\\s+(?=\\d{2,3}\\s?k))$FORMATOS\\s*$", RegexOption.IGNORE_CASE)
    private val HUECOS = Regex("[\\s_]+"); private const val ADORNOS = " -–—|·,:;*~=/\\"
    /** El nombre de una emisora sin lo técnico ni los adornos: «- KISS FM (MP3 128k) |» es «KISS FM». */
    fun emisora(s: String): String = AL_FINAL.replace(EN_PAREN.replace(HUECOS.replace(s, " ").trim(), ""), "").trim { it in ADORNOS }.take(80).ifEmpty { "Radio" }
    private val ES = Locale("es", "ES")
    /** El país en español (el directorio lo da en inglés). */
    fun pais(cc: String, nombre: String): String {
        val c = cc.trim().uppercase(); if (c.length != 2) return nombre.trim()
        val n = Locale("", c).getDisplayCountry(ES); return if (n.isEmpty() || n.equals(c, true) || n.startsWith("Región desconocida")) nombre.trim() else n
    }
    /** Los géneros que se ofrecen (los ocho primeros, siempre a la vista). */
    val GENEROS = listOf(Genero9("", "Populares", 278f), Genero9("pop", "Pop", 328f), Genero9("reggaeton", "Reguetón", 14f), Genero9("latin", "Latina", 38f), Genero9("rock", "Rock", 355f), Genero9("dance", "Dance", 196f), Genero9("electronic", "Electrónica", 226f), Genero9("hip hop", "Hip hop", 262f),
        Genero9("salsa", "Salsa", 6f), Genero9("bachata", "Bachata", 340f), Genero9("cumbia", "Cumbia", 48f), Genero9("merengue", "Merengue", 24f), Genero9("flamenco", "Flamenco", 0f), Genero9("70s", "Años 70", 30f), Genero9("80s", "Años 80", 306f), Genero9("90s", "Años 90", 176f), Genero9("00s", "Años 2000", 208f),
        Genero9("house", "House", 246f), Genero9("techno", "Techno", 236f), Genero9("trance", "Trance", 188f), Genero9("disco", "Disco", 316f), Genero9("indie", "Indie", 88f), Genero9("metal", "Metal", 350f), Genero9("reggae", "Reggae", 128f), Genero9("soul", "Soul", 20f), Genero9("blues", "Blues", 216f), Genero9("country", "Country", 34f),
        Genero9("jazz", "Jazz", 42f), Genero9("classical", "Clásica", 52f), Genero9("lofi", "Lo-fi", 156f), Genero9("chillout", "Chill", 168f), Genero9("ambient", "Ambiente", 200f), Genero9("news", "Noticias", 220f), Genero9("sports", "Deportes", 142f), Genero9("talk", "Charla", 290f))
    private val OTROS = ("latin pop:Latina,latin music:Latina,latino:Latina,latina:Latina,musica latina:Latina,regueton:Reguetón,urbano:Urbana,urban:Urbana,trap:Trap,edm:Electrónica,electronica:Electrónica,electro:Electrónica,rap:Hip hop,hiphop:Hip hop,1970s:Años 70,1980s:Años 80,1990s:Años 90,2000s:Años 2000," +
        "60s:Años 60,classical music:Clásica,klassik:Clásica,clasica:Clásica,musica clasica:Clásica,lo fi:Lo-fi,chill:Chill,lounge:Chill,noticias:Noticias,information:Noticias,news talk:Noticias,deportes:Deportes,sport:Deportes,futbol:Deportes,rnb:R&B,r b:R&B,k pop:K-pop,kpop:K-pop,classic rock:Rock,rock en espanol:Rock,pop rock:Pop," +
        "ranchera:Ranchera,banda:Banda,grupera:Grupera,nortena:Norteña,regional mexicana:Regional mexicana,regional mexican:Regional mexicana,vallenato:Vallenato,tango:Tango,folk:Folk,funk:Funk,christian:Cristiana,cristiana:Cristiana,catholic:Católica,catolica:Católica,christmas:Navidad,soundtrack:Cine,kids:Infantil,infantil:Infantil,oldies:Clásicos,clasicos:Clásicos").split(',').associate { it.substringBefore(':') to it.substringAfter(':') }
    private val EXITOS = setOf("hits", "top 40", "top40", "exitos", "charts", "top hits")
    private val NOMBRES = GENEROS.filter { it.id.isNotEmpty() }.associate { Hallar.llana(it.id) to it.nombre } + OTROS
    /** Los géneros de una emisora, en español (como mucho dos): de sus etiquetas, solo las que dicen qué se oye. */
    fun generos(tags: String): List<String> { val l = tags.split(',').map { Hallar.llana(it) }; return (l.mapNotNull { NOMBRES[it] } + (if (l.any { it in EXITOS }) listOf("Éxitos") else emptyList())).distinct().take(2) }
    /** Lo que se lee debajo de una emisora: «España, pop, 128 kbps». */
    fun dice(cc: String, pais: String, tags: String, kbps: Int): String {
        val g = generos(tags).firstOrNull() ?: ""; val p = pais(cc, pais)
        return listOf(p, if (p.isEmpty() || g.length > 1 && !g[1].isLetter()) g else g.replaceFirstChar { it.lowercase() }, if (kbps > 0) "$kbps kbps" else "").filter { it.isNotEmpty() }.joinToString(", ")
    }
    /** Las del país [cc] delante, sin perder el orden que traen. */
    fun <T> cerca(l: List<T>, cc: String, de: (T) -> String): List<T> = if (cc.isEmpty()) l else l.partition { de(it).equals(cc, true) }.let { it.first + it.second }
    private val SOBRA = Regex("^(?:(?:radios?|emisoras?|musica|canciones|estaciones) (?:de (?:musica )?)?)+")
    private val POR_NOMBRE = GENEROS.filter { it.id.isNotEmpty() }.flatMap { listOf(Hallar.llana(it.nombre) to it.id, Hallar.llana(it.id) to it.id) }.toMap()
    /** Cómo se pone un logo en su círculo: sobre qué [fondo] (0: el color de la emisora) y qué parte del círculo ocupa (1: entero). */
    data class Sello(val fondo: Int, val parte: Float)
    /** [px] es el color (ARGB) de un punto. Si las esquinas son de un mismo color, ese color sigue en el círculo y el logo se ve entero dentro. */
    fun sello(w: Int, h: Int, px: (Int, Int) -> Int): Sello {
        fun en(a: Float, b: Float) = px((a * (w - 1)).toInt(), (b * (h - 1)).toInt())
        fun opaco(c: Int) = c ushr 24 >= 200
        val blanco = -1; val cabe = if (max(w, h) > 1.4f * min(w, h)) .86f else .74f
        val picos = listOf(en(.02f, .02f), en(.98f, .02f), en(.02f, .98f), en(.98f, .98f))
        if (picos.all { opaco(it) }) {
            val t = IntArray(3); for (c in picos) for (k in 0..2) t[k] += c shr (16 - 8 * k) and 255
            val liso = picos.all { c -> (0..2).all { k -> abs((c shr (16 - 8 * k) and 255) - t[k] / 4) <= 24 } }
            return if (liso) Sello(255 shl 24 or (t[0] / 4 shl 16) or (t[1] / 4 shl 8) or t[2] / 4, cabe) else Sello(blanco, 1f)
        }
        if (listOf(en(.5f, .03f), en(.5f, .97f), en(.03f, .5f), en(.97f, .5f)).all { opaco(it) }) return Sello(blanco, 1f)
        // recortado: sobre blanco, si no es él mismo blanco
        var luz = 0f; var n = 0; for (i in 0..8) for (j in 0..8) { val c = en(i / 8f, j / 8f); if (opaco(c)) { n++; luz += (.3f * (c shr 16 and 255) + .59f * (c shr 8 and 255) + .11f * (c and 255)) / 255 } }
        return Sello(if (n == 0 || luz / n > .78f) 0 else blanco, cabe)
    }
    /** Si lo escrito es un género («reguetón», «radios de jazz»), su etiqueta. */
    fun genero(q: String): String? = POR_NOMBRE[SOBRA.replace(Hallar.llana(q), "")]
}
