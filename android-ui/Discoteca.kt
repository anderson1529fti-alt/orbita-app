package __PACKAGE__

import java.text.Normalizer
import java.util.Calendar
import kotlin.math.roundToInt

/** Una canción tuya, con lo justo para ordenarla. [alta]: cuándo llegó (ms); [seg]: lo que la has escuchado, en segundos. */
internal class Tema(val id: String, val titulo: String, val artista: String, val disco: String = "", val carpeta: String = "", val pista: Int = 0,
                    val dur: Double = 0.0, val alta: Long = 0L, val veces: Int = 0, val seg: Double = 0.0, val portada: Boolean = false)

/**
 * Unas cuantas canciones que van juntas: las de un artista («artista»), un disco («disco») o una lista («lista», «nova»). [sub]: lo que
 * se lee debajo del nombre; [caras]: las canciones que prestan su portada, la mejor primero; [dur] y [seg]: lo que duran y lo que las
 * has escuchado, en segundos.
 */
internal class Monton(val tipo: String, val clave: String, val nombre: String, val sub: String, val ids: List<String>, val dur: Double = 0.0, val seg: Double = 0.0, val caras: List<String> = emptyList())

/** El renglón de arriba de «Música», cuando hay algo que decir. */
internal class Aviso9(val clave: String, val dice: String, val boton: String)

/**
 * 9.0 beta 5 · Tu música por artistas y por discos, en su orden, y lo que se lee al correr la lista con el dedo. Sin nada de Android: se
 * prueba en el ordenador (pruebas/musica).
 */
internal object Discoteca {
    // ================================================================ de quién es
    private val NADIE = setOf("", "artista desconocido", "unknown artist", "unknown", "desconocido", "varios artistas", "various artists", "varios", "various")
    /** Dos (o más) que son uno: no se parten aunque uno de ellos también tenga canciones suyas. */
    private val JUNTOS = ("wisin yandel,zion lennox,alexis fido,chino nacho,mau ricky,jowell randy,rkm ken y,angel khriz,baby rasta gringo,hector tito,magnate valentino,lito polaco,yaga mackie,andy lucas,jesse joy,sergio estibaliz,rodrigo gabriela," +
        "victor manuel ana belen,ana belen victor manuel,simon garfunkel,hall oates,daryl hall john oates,earth wind fire,emerson lake palmer,crosby stills nash,crosby stills nash young,blood sweat tears,peter paul mary,mumford sons,iron wine,she him,matt kim," +
        "chase status,above beyond,axwell ingrosso,macklemore ryan lewis,eric b rakim,sonny cher,ike tina turner,brooks dunn,dan shay,big rich,sam dave,ashford simpson,seals crofts,loggins messina,belle sebastian,angus julia stone,medeski martin wood," +
        "dimitri vegas like mike,sunnery james ryan marciano,w w,tegan sara").split(',').toSet()
    private val CONJUNCION = setOf("y", "and", "e", "n", "x")
    private val SEGURO = Regex("\\s*[;\\u0000]\\s*|\\s+/\\s+|\\s+[xX×]\\s+|\\s*[(\\[]?\\s*\\b(?:feat|ft|featuring|vs)\\b\\.?\\s*", RegexOption.IGNORE_CASE)
    private val COMA = Regex("\\s*,\\s*"); private val QUIZA = Regex("\\s*[&+]\\s*|\\s+(?:y|e|and)\\s+", RegexOption.IGNORE_CASE); private val ARTICULO = Regex("(?:the|los|las|el|la|his|her|su|sus)\\s.*", RegexOption.IGNORE_CASE)
    private val HUECOS = Regex("\\s+")
    private fun junto(s: String): Boolean = Hallar.llana(s).split(' ').filter { it !in CONJUNCION }.joinToString(" ") in JUNTOS || Hallar.llana(s) in JUNTOS
    private fun nombre(s: String): String = HUECOS.replace(s, " ").trim().trimEnd(')', ']', ',').trimStart(',').trim()
    /**
     * Quiénes cantan, uno a uno: «ROSALÍA feat. Travis Scott», «Quevedo, Bizarrap». Lo que puede ser el nombre de un grupo («Fulano y
     * Mengano») solo se parte si alguno de los dos tiene canciones suyas ([solo], con el nombre sin adornos), y nunca un dúo conocido.
     */
    fun quienes(s: String, solo: (String) -> Boolean): List<String> {
        val o = LinkedHashMap<String, String>()
        fun pon(x: String) { val n = nombre(x); val k = Hallar.llana(n); if (k !in NADIE) o.putIfAbsent(k, n) }
        fun pone(x: String, lista: Boolean) {
            if (junto(x)) return pon(x)
            val p = x.split(QUIZA).filter { it.isNotBlank() }
            if (p.size < 2) return pon(x)
            // («Fulano y Los Mengano» es uno, salvo que Los Mengano también vayan por su cuenta)
            if (p.drop(1).any { ARTICULO.matches(it) && !solo(Hallar.llana(it)) }) return pon(x)
            if (lista || p.any { solo(Hallar.llana(it)) }) p.forEach { pon(it) } else pon(x)
        }
        for (a in s.split(SEGURO)) {
            if (a.isBlank()) continue
            if (junto(a)) { pon(a); continue }
            // («Tyler, The Creator»: lo de después de la coma es su apellido)
            val c = ArrayList<String>(); for (x in a.split(COMA)) if (c.isNotEmpty() && x.startsWith("the ", true)) c[c.size - 1] = c.last() + ", " + x else if (x.isNotBlank()) c.add(x)
            if (c.size == 1 && '/' in a) { val b = a.split('/'); if (b.all { it.trim().length > 2 }) { b.forEach { pone(it, false) }; continue } }
            c.forEachIndexed { i, x -> pone(x, c.size > 1 && i == c.size - 1) }
        }
        return o.values.toList()
    }
    /** El reparto de una biblioteca entera: quiénes tienen canciones suyas y, de cada artista escrito, quiénes son. */
    private class Quien(l: List<Tema>) {
        private val solos = HashSet<String>(); private val ya = HashMap<String, List<Pair<String, String>>>()
        init { for (a in l.mapTo(HashSet()) { it.artista }) { solos.add(Hallar.llana(a)); for (x in a.split(SEGURO)) for (y in x.split(COMA)) solos.add(Hallar.llana(y)) } }
        fun de(a: String): List<Pair<String, String>> = ya.getOrPut(a) { quienes(a) { it in solos }.map { Hallar.llana(it) to it } }
    }

    // ================================================================ los montones
    private class Suma { val l = ArrayList<Tema>(); val nombres = LinkedHashMap<String, Int>() }
    /** El nombre que más se repite y, a igualdad, el que no va todo en mayúsculas. */
    private fun comun(m: Map<String, Int>): String = m.entries.maxWithOrNull(compareBy({ it.value }, { if (it.key.any { c -> c.isLowerCase() }) 1 else 0 }))?.key ?: ""
    private fun caras(l: List<Tema>): List<String> = l.filter { it.portada }.sortedWith(compareByDescending<Tema> { it.seg }.thenByDescending { it.veces }).take(4).map { it.id }
    private fun monton(tipo: String, clave: String, nombre: String, sub: String, l: List<Tema>) = Monton(tipo, clave, nombre, sub, l.map { it.id }, l.sumOf { it.dur }, l.sumOf { it.seg }, caras(l))
    private val SUENAN = compareByDescending<Tema> { it.veces }.thenBy { llave(it.titulo) }
    /** Tus artistas, delante a quien más has escuchado; al final, las que no dicen de quién son. */
    fun artistas(l: List<Tema>): List<Monton> {
        val q = Quien(l); val m = LinkedHashMap<String, Suma>(); val nadie = ArrayList<Tema>()
        for (t in l) { val d = q.de(t.artista); if (d.isEmpty()) nadie.add(t) else for ((k, n) in d) { val s = m.getOrPut(k) { Suma() }; s.l.add(t); s.nombres[n] = (s.nombres[n] ?: 0) + 1 } }
        val o = m.map { (k, s) -> monton("artista", k, comun(s.nombres), canciones(s.l.size), s.l.sortedWith(SUENAN)) }
        return ordena(if (nadie.isEmpty()) o else o + monton("artista", "", "Sin artista", canciones(nadie.size), nadie.sortedWith(SUENAN)), "plays")
    }
    /** «Sin artista» va siempre al final. [orden]: «plays» (lo que los has escuchado), «n» (las que tienes) o por orden de letra. */
    fun ordena(l: List<Monton>, orden: String): List<Monton> {
        val letra = l.associate { it to llave(it.nombre) }; val fin = compareBy<Monton> { it.clave.isEmpty() || it.tipo == "disco" && it.ids.size < 2 }
        return l.sortedWith(when (orden) { "n" -> fin.thenByDescending { it.ids.size }; "plays" -> fin.thenByDescending { it.seg }.thenByDescending { it.ids.size }; else -> fin }.thenBy { letra[it] ?: "" })
    }

    // (lo que pone el móvil, o un conversor, cuando el archivo no dice de qué disco es)
    private val SIN_DISCO = ("unknown,unknown album,desconocido,album desconocido,sin album,music,musica,mis canciones,download,downloads,descargas,descargados,audio,audios,whatsapp audio,telegram,telegram audio,snaptube,snaptube audio,vidmate,tubemate,seal,newpipe," +
        "ringtones,notifications,alarms,podcasts,recordings,grabaciones,documents,documentos,bluetooth,sdcard,0,single,singles,varios,various,youtube,mp3,songs,canciones").split(',').toSet()
    /** Tus discos: primero los que tienen más de una canción (los más escuchados) y luego los demás. */
    fun discos(l: List<Tema>): List<Monton> {
        val q = Quien(l); val o = ArrayList<Monton>()
        for ((k, g) in l.groupBy { Hallar.llana(it.disco) }) {
            if (k.isEmpty() || k in SIN_DISCO) continue
            val nombre = comun(g.groupingBy { it.disco.trim() }.eachCount())
            // los que comparten a alguien van juntos: «Kora», «Zoé» y «Kora, Zoé»
            val de = g.map { t -> q.de(t.artista).map { it.first }.ifEmpty { listOf("") } }; val une = HashMap<String, String>()
            fun raiz(a: String): String { var x = a; while (true) { val y = une[x] ?: return x; x = y } }
            for (a in de) for (b in a.drop(1)) { val x = raiz(a[0]); val y = raiz(b); if (x != y) une[y] = x }
            val partes = LinkedHashMap<String, ArrayList<Int>>(); for (i in g.indices) partes.getOrPut(raiz(de[i][0])) { ArrayList() }.add(i)
            // sin número y de tres o más: es una carpeta con canciones sueltas, no un disco
            if (partes.size > 2 && g.none { it.pista > 0 } && g.any { Hallar.llana(it.carpeta.substringAfterLast('/')) == k }) continue
            if (partes.size > 2 && g.size < partes.size * 2) { o.add(monton("disco", "$k|", nombre, "Varios artistas", enOrden(g))); continue }
            for ((r, v) in partes) { val s = v.map { g[it] }; o.add(monton("disco", "$k|$r", nombre, firma(s, q), enOrden(s))) }
        }
        return ordena(o, "plays")
    }
    /** De quién es el disco: quien sale en todas sus canciones; si no, los dos que lo hacen a medias. */
    private fun firma(s: List<Tema>, q: Quien): String {
        val n = LinkedHashMap<String, Suma>(); for (t in s) for ((k, x) in q.de(t.artista)) n.getOrPut(k) { Suma() }.let { it.l.add(t); it.nombres[x] = (it.nombres[x] ?: 0) + 1 }
        if (n.isEmpty()) return "Sin artista"
        val m = n.values.sortedByDescending { it.l.size }; val solos = s.mapNotNullTo(LinkedHashSet()) { q.de(it.artista).firstOrNull()?.first }
        return if (m[0].l.size == s.size || m[0].l.size * 10 >= s.size * 7) comun(m[0].nombres) else if (solos.size <= 2 && m.size > 1) comun(m[0].nombres) + " y " + comun(m[1].nombres) else "Varios artistas"
    }
    private fun enOrden(s: List<Tema>): List<Tema> {
        val n = s.filter { it.pista > 0 }.map { it.pista }; val letra = s.associate { it to llave(it.titulo) }
        return if (n.size * 10 >= s.size * 6 && n.toSet().size == n.size) s.sortedWith(compareBy<Tema> { if (it.pista > 0) it.pista else Int.MAX_VALUE }.thenBy { letra[it] ?: "" }) else s.sortedBy { letra[it] ?: "" }
    }
    /** Cuántos de [l] (ya en su orden) tienen más de una canción. */
    fun llenos(l: List<Monton>): Int = l.count { it.ids.size > 1 }

    // ================================================================ el orden y lo que se lee
    private val NUMEROS = Regex("\\d+")
    /** Para ordenar por letra: sin acentos ni signos («¿Qué más?» va con la Q), la Ñ después de la N y el 2 antes que el 10. */
    fun llave(s: String): String {
        val a = if ('ñ' in s || 'Ñ' in s) s.split('ñ', 'Ñ').joinToString("n~") { Hallar.llana(it) } else Hallar.llana(s)
        return if (a.any { it.isDigit() }) NUMEROS.replace(a) { it.value.trimStart('0').padStart(9, '0') } else a
    }
    private val MES = arrayOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    fun letra(s: String): String {
        val c = s.firstOrNull { it.isLetterOrDigit() } ?: return "#"
        return if (c.isDigit()) "#" else if (c == 'ñ' || c == 'Ñ') "Ñ" else Normalizer.normalize(c.toString(), Normalizer.Form.NFD).take(1).uppercase()
    }
    /** Por dónde va la lista al correrla con el dedo: la letra, el mes en que llegó (con su año, si no es este) o las veces que ha sonado. */
    fun tramo(t: Tema, orden: String, ahora: Long = System.currentTimeMillis()): String = when (orden) {
        "title" -> letra(t.titulo); "artist" -> letra(t.artista)
        "plays" -> if (t.veces <= 0) "Sin escuchar" else if (t.veces == 1) "1 vez" else "${t.veces} veces"
        else -> if (t.alta <= 0L) "" else { val c = Calendar.getInstance(); c.timeInMillis = ahora; val este = c.get(Calendar.YEAR); c.timeInMillis = t.alta; val y = c.get(Calendar.YEAR); MES[c.get(Calendar.MONTH)] + if (y == este) "" else " $y" }
    }
    fun canciones(n: Int): String = if (n == 1) "1 canción" else "$n canciones"
    /** Lo que has escuchado algo: «31 min», «6 horas». */
    fun horas(seg: Double): String { val m = (seg / 60).roundToInt(); val h = (seg / 3600).roundToInt(); return if (m < 60) "$m\u00A0min" else if (h <= 1) "1\u00A0hora" else "$h\u00A0horas" }
    /** Lo que dura: «12 h 24 min». */
    fun dura(seg: Double): String { val m = (seg / 60).roundToInt(); return if (m < 60) "$m\u00A0min" else "${m / 60}\u00A0h" + if (m % 60 == 0) "" else "\u00A0${m % 60}\u00A0min" }
    /** «214 canciones, 12 h 24 min» */
    fun dice(n: Int, seg: Double): String = canciones(n) + if (seg < 30) "" else ", " + dura(seg)

    // ================================================================ el aviso
    /** Solo uno, el que más importa. [vistas]: cuántas canciones con poca calidad había la última vez que dijo que ya lo sabía. [delMovil]: cuántas de las [suyas] están en el móvil; sin permiso, no suenan. */
    fun aviso(permiso: String, buscando: Boolean, malas: Int, vistas: Int, suyas: Int, delMovil: Int = 0): Aviso9? = when {
        buscando -> Aviso9("busca", "Buscando música en tu móvil…", "")
        permiso != "granted" && delMovil > 0 -> Aviso9(if (permiso == "denied") "ajustes" else "conecta", PERDIDA, "Permitir")
        permiso == "denied" && suyas > 0 -> Aviso9("ajustes", "Órbita no puede ver la música del móvil", "Permitir")
        permiso != "granted" && suyas > 0 -> Aviso9("conecta", "Falta la música de tu móvil", "Conectar")
        malas > vistas -> Aviso9("malas", if (malas == 1) "Una canción tiene poca calidad" else "$malas canciones tienen poca calidad", "Ver")
        else -> null
    }
    const val PERDIDA = "Órbita ya no puede abrir tu música"
    /**
     * El de Inicio, sobre la música del móvil: «estrena» (nunca la ha conectado), «perdida» (tenía canciones y Android ha quitado el permiso, como
     * hace con las apps que llevan meses sin abrirse) o "". [visto]: ya se le ofreció conectarla, y no se insiste. [luego]: hoy ya ha dicho que después.
     */
    fun avisoInicio(permiso: String, delMovil: Int, visto: Boolean, luego: Boolean): String =
        if (permiso == "granted") "" else if (delMovil > 0) (if (luego) "" else "perdida") else if (visto) "" else "estrena"
}
