package __PACKAGE__

import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/*
 * 9.0 · Las cuentas de lo que se ve, sin nada de Android (se prueban en el ordenador: pruebas/muda, pruebas/inicio, pruebas/entrada y
 * pruebas/ajustes): los números y las barras que se mueven, el compás de lo que no para, qué se va y cómo, la ruleta del tocadiscos,
 * la baraja de las animaciones de abrir, cuánta música se pide con palabras, el cambio de colores, las líneas y rellenos hechos de
 * triángulos y el buscador de los Ajustes.
 */

// ================================================================ los números y las barras
/**
 * 9.0 · Los números y las barras que se mueven (sin nada de Android, con su prueba en pruebas/muda): un número que cuenta hasta su
 * valor, una barra que crece hasta su altura, los puntos de «está pensando» y los nombres sin repetir de los mensajes. [t] va de 0 a 1:
 * al empezar, justo lo que había; al acabar, justo lo que toca. Quien los dibuja: Brotes.kt.
 */
internal object Cuentas {
    /** Un número que pasa de [a] a [b]: corre al principio y llega despacio. */
    fun entre(a: Double, b: Double, t: Float): Double = if (t <= 0f) a else if (t >= 1f) b else a + (b - a) * (1.0 - (1.0 - t).pow(4))
    /** La altura de la barra [i] de [n]: salen de izquierda a derecha; con [rebote], se pasan una pizca antes de quedarse. */
    fun barra(a: Float, b: Float, i: Int, n: Int, t: Float, rebote: Boolean): Float {
        if (t <= 0f) return a; if (t >= 1f) return b
        val u = ((t - (if (n > 1) .45f * i / (n - 1) else 0f)) / .55f).coerceIn(0f, 1f) - 1f
        val k = if (rebote) 1f + 2.1f * u * u * u + 1.1f * u * u else 1f + u * u * u
        return maxOf(0f, a + (b - a) * k)
    }
    /** Una fila que se va o que llega, cuando está puesta en [k] (de 0, fuera, a 1): cuánto de su hueco ocupa… */
    fun hueco(k: Float): Float { val x = (k / .72f).coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
    /** …y cuánto se ve: la que se va se apaga antes de que suban las de debajo, y la que llega se enciende cuando ya tiene sitio. */
    fun luz(k: Float): Float = ((k - .55f) / .45f).coerceIn(0f, 1f)
    /** Los tres puntos de «está pensando», en el segundo [s]: cuánto sube (0 a 1) el [i]. Suben uno detrás de otro y descansan juntos. */
    fun punto(i: Int, s: Float): Float { val u = (s % 1.3f - .14f * i) / .5f; return if (u <= 0f || u >= 1f) 0f else .5f - .5f * cos(2 * PI.toFloat() * u) }
    /** Cada cosa con un nombre distinto, aunque se repitan: «7», «7#1», «7#2»… */
    fun sinRepetir(l: List<String>): List<String> {
        val hay = HashSet(l); val van = HashSet<String>()
        return l.map { x -> if (van.add(x)) x else { var k = 1; while ("$x#$k" in hay || !van.add("$x#$k")) k++; "$x#$k" } }
    }
}

// ================================================================ el compás de lo que no para
/**
 * 9.0 · El compás de todo lo que se mueve sin parar (sin nada de Android, con su prueba en pruebas/muda).
 *
 * En un móvil de 144 imágenes por segundo, si cada cosa va a su aire (el disco, las luces, el fondo, un punto que late), cada una
 * hace pintar la pantalla en fotogramas distintos y al final se pinta en casi todos, aunque ninguna lo necesite. Aquí todas
 * preguntan lo mismo en cada fotograma y reciben la misma respuesta:
 * - [toca]: lo que gira, baila o sigue la música. En las pantallas de 120 y 144, un fotograma sí y otro no; en las demás, todos.
 * - [medio]: lo pequeño que late o parpadea, a la mitad o la tercera parte (de 30 a 36 por segundo).
 * - [lento]: lo que casi no se ve moverse (la aurora del fondo), de 10 a 12 por segundo.
 * Y van unos dentro de otros: lo lento cae siempre en un fotograma en el que ya se iba a pintar.
 */
internal class Metronomo {
    private var visto = Long.MIN_VALUE; private var si = false; private var siM = false; private var siL = false; private var ultM = 0L; private var ultL = 0L
    /** El último fotograma que tocaba, y si va seguido del anterior (lo mira también Nova, desde su hilo). */
    @Volatile private var ult = 0L; @Volatile private var seguido = false

    private fun mira(ns: Long) {
        if (ns == visto) return; visto = ns
        // (10,4 y no 11: a 90 por segundo hay 11,1 ms entre fotogramas, y con un poco de temblor se perdería uno de cada tantos)
        si = ult == 0L || ns < ult || ns - ult >= 10_400_000L; if (si) { seguido = ns - ult in 1L..30_000_000L; ult = ns }
        // (los límites caen lejos de los múltiplos de 60, 90, 120 y 144: nada se queda a medias por medio milisegundo)
        siM = si && (ultM == 0L || ns < ultM || ns - ultM >= 23_600_000L); if (siM) ultM = ns
        siL = siM && (ultL == 0L || ns < ultL || ns - ultL >= 72_500_000L); if (siL) ultL = ns
    }
    /** Si en el fotograma [ns] toca moverse. */
    fun toca(ns: Long): Boolean { mira(ns); return si }
    fun medio(ns: Long): Boolean { mira(ns); return siM }
    fun lento(ns: Long): Boolean { mira(ns); return siL }

    /**
     * Para lo que se dibuja por su cuenta, en otro hilo (Nova): si, empezando en el fotograma [ns] y tardando [tarda] ms, acabaría
     * justo antes de que la pantalla vuelva a pintar lo demás. Si acabara en el hueco de en medio, la pantalla pintaría también ahí
     * solo por ella, y no descansaría nunca. [periodo]: cada cuántos ms hay un fotograma.
     */
    fun encaja(ns: Long, periodo: Float, tarda: Float): Boolean {
        val u = ult; val d = (ns - u) / 1e6f
        if (u == 0L || !seguido || periodo <= 1f || periodo >= 10.4f || d < 0f || d > 60f) return true   // (no hay nada más moviéndose sin parar, o se pinta en todos)
        val n = ceil(10.4f / periodo).toInt(); return ((d / periodo).roundToInt() + floor((tarda + .4f) / periodo).toInt()) % n == n - 1
    }
}

/** El de la pantalla: uno para todos. */
internal val Cuadros = Metronomo()

// ================================================================ lo que se va
/** Una pantalla o una ventana puesta: [n] distingue dos veces que se abre la misma; [va]: ya se ha dejado o cerrado, y se está yendo. */
internal data class Puesta(val id: String, val n: Int, val va: Boolean = false)

/** Hacia dónde se va: [x], a una pestaña de la derecha (1) o de la izquierda (−1); [y], hacia dentro (1: Ajustes, la conversación…) o de vuelta (−1). */
internal data class Rumbo(val x: Float, val y: Float)

/**
 * 9.0 · Lo que se va, se va con su animación, igual que llegó (sin nada de Android, con su prueba en pruebas/muda): qué ventanas y
 * qué pantallas se ven todavía aunque ya no cuenten como abiertas, hacia qué lado se apartan y cuánto se ven en cada momento.
 * Las listas van de la de abajo a la de arriba. Quien lo dibuja: [NatWindows], [OrbitaScreens] y, las filas quitadas, [Filas].
 */
internal object Pila {
    /** Las que tapan toda la pantalla, con su fondo sin transparencia. */
    val GRANDES = setOf("karaoke", "cabina", "recap", "viz", "onb", "alarm")
    /** Las hojas que suben desde abajo: se van como vinieron, con lo suyo (y el reproductor, a la barra). */
    val HOJAS = setOf("mezcladj", "remix", "mas", "parati", "mezcla", "saber", "monton", "sumar", "nuevalista", "traer", "genero", "conseguir", "claveyt",
        "cola", "more", "addlist", "speed", "sleep", "miniviz", "edit", "lyedit", "news")

    // ---- las ventanas
    /** Se abre [id], encima de todas. Si ya estaba, se queda como estaba y donde estaba; si se estaba yendo, llega una nueva. */
    fun abre(p: List<Puesta>, id: String, n: Int): List<Puesta> = if (p.any { it.id == id && !it.va }) p else p.filter { it.id != id } + Puesta(id, n)
    /** Se cierra [id]: con [anda], se queda en su sitio mientras se va; si no, fuera ya. */
    fun cierra(p: List<Puesta>, id: String, anda: Boolean): List<Puesta> = if (anda) p.map { if (it.id == id && !it.va) it.copy(va = true) else it } else p.filter { it.id != id || it.va }
    /** La que se iba ya no se ve. */
    fun fuera(p: List<Puesta>, n: Int): List<Puesta> = p.filter { it.n != n }
    fun abiertas(p: List<Puesta>): List<String> = p.filter { !it.va }.map { it.id }
    /** Lo que tarda en irse, en ms (0: tiene su propia manera de irse). */
    fun tarda(id: String): Int = if (id == "np" || id in HOJAS) 0 else if (id in GRANDES) 240 else 170
    /** Cuánto se ve la que se va, cuando ha pasado [t] (de 0 a 1) de su tiempo: empieza a irse en cuanto se toca. */
    fun queda(t: Float): Float = (1f - t.coerceIn(0f, 1f)).pow(1.4f)

    // ---- las pantallas
    /** Se pasa a [id]: con [anda], la que estaba se queda debajo mientras se va (solo ella: con prisa, la anterior ya sobra). */
    fun pasa(p: List<Puesta>, id: String, n: Int, anda: Boolean): List<Puesta> {
        val hoy = p.lastOrNull { !it.va }; if (hoy?.id == id) return p
        return if (anda && hoy != null) listOf(hoy.copy(va = true), Puesta(id, n)) else listOf(Puesta(id, n))
    }
    fun quedan(p: List<Puesta>): List<Puesta> = p.filter { !it.va }
    fun rumbo(pestanas: List<String>, de: String, a: String): Rumbo {
        val i = pestanas.indexOf(de); val j = pestanas.indexOf(a)
        return if (a == "karaoke" || j < 0 || de.isEmpty()) Rumbo(0f, 1f) else if (i < 0) Rumbo(0f, -1f) else Rumbo(if (j > i) 1f else -1f, 0f)
    }
    /** Si las dos se ven un momento a la vez: sin animaciones, abriéndose Órbita o con el Karaoke (que ocupa la pantalla entera), no. */
    fun juntas(de: String, a: String, nivel: Int, abriendo: Boolean): Boolean = nivel > 0 && !abriendo && de.isNotEmpty() && de != a && de != "karaoke" && a != "karaoke"
    /** Cuánto se ve la que se va y cuánto la que llega: nunca se leen las dos a la vez, ni se queda vacía. */
    fun apaga(t: Float): Float { val x = (t / .42f).coerceIn(0f, 1f); return 1f - x * x * (3f - 2f * x) }
    fun enciende(t: Float): Float { val x = 1f - ((t - .16f) / .52f).coerceIn(0f, 1f); return 1f - x * x }

    // ---- las filas de una lista
    /**
     * La lista pasa a ser [ids] (sin repetir): las que siguen son las mismas, las nuevas llevan un número nuevo y las quitadas se quedan
     * yéndose donde estaban (detrás de la que tenían delante) hasta que se avisa de que han acabado ([fuera]).
     */
    fun mezcla(antes: List<Puesta>, ids: List<String>, nuevo: () -> Int): List<Puesta> {
        val eran = antes.filter { !it.va }.associateBy { it.id }; val son = ids.toHashSet()
        val l = ArrayList(ids.map { eran[it] ?: Puesta(it, nuevo()) }); var delante = -1
        for (a in antes) {
            if (a.va || a.id !in son) l.add(l.indexOfFirst { it.n == delante } + 1, if (a.va) a else a.copy(va = true))
            delante = a.n
        }
        return l
    }
    /** ¿Han cambiado de orden las que siguen? */
    fun cruza(antes: List<Puesta>, ahora: List<Puesta>): Boolean {
        val a = antes.filter { !it.va }.map { it.n }; val b = ahora.filter { !it.va }.map { it.n }
        return a.filter { it in b } != b.filter { it in a }
    }
}

// ================================================================ la ruleta del tocadiscos
/**
 * 9.0 · La ruleta del tocadiscos, en cuentas (sin Android: la prueba pruebas/inicio en el ordenador). El disco sale a [grados
 * por segundo], se va frenando solo y, cuando ya casi no gira, cae: cada [PASO] grados pasa una canción por la etiqueta.
 */
internal object Giro {
    /** A lo que gira al tocar «Ruleta». */
    const val BOTON = -1300f
    /** Por debajo de esto, cae. */
    const val CAE = 95f
    /** Lo que gira solo mientras suena la música. */
    const val SUENA = 115f
    private const val FRENO = 1.15f
    private const val PASO = 50f

    /** Lo que tarda en caer (segundos). */
    fun dura(v0: Float): Float = max(0f, ln(abs(v0) / CAE) / FRENO)
    /** Lo que gira a los [t] segundos. */
    fun velocidad(v0: Float, t: Float): Float = v0 * exp(-FRENO * t)
    /** Lo que ha girado a los [t] segundos (grados). */
    fun angulo(v0: Float, t: Float): Float = v0 * (1f - exp(-FRENO * t)) / FRENO
    /** Las canciones que pasan hasta caer (la última es la que toca). */
    fun cuantas(v0: Float): Int = 1 + floor(abs(angulo(v0, dura(v0))) / PASO).toInt()
    /** Cuál se ve a los [t] segundos: de la 0 a la última. */
    fun cual(v0: Float, t: Float): Int = floor(abs(angulo(v0, t)) / PASO).toInt().coerceIn(0, cuantas(v0) - 1)
    /** Al soltar el dedo a [v]: un empujoncito no cuenta; si no, algo más rápido que el dedo, ni flojo ni una barbaridad. */
    fun lanza(v: Float): Float = if (abs(v) <= 120f) 0f else sign(v) * (abs(v) * 1.3f).coerceIn(800f, 1500f)

    /** Las [n] que pasan por la etiqueta: de [todas], barajadas y sin repetir dos seguidas, y al final [toca]. */
    fun pasan(todas: List<String>, toca: String, n: Int, azar: Random): List<String> {
        val otras = todas.filter { it != toca }.distinct(); val k = max(1, n)
        if (otras.isEmpty()) return List(k) { toca }
        if (otras.size == 1) return List(k) { i -> if ((k - 1 - i) % 2 == 0) toca else otras[0] }
        val l = ArrayList<String>(k)
        while (l.size < k - 1) { val b = otras.shuffled(azar).toMutableList(); if (l.isNotEmpty() && b[0] == l.last()) b.add(b.removeAt(0)); l.addAll(b.take(k - 1 - l.size)) }
        l.add(toca); return l
    }

    /** Por dónde va el dedo, para saber con qué fuerza lo suelta (solo lo de justo antes; si ya estaba parado, ninguna). */
    class Dedo {
        private val t = LongArray(64); private val x = FloatArray(64); private var i = 0
        var puntos = 0; private set
        fun apunta(cuando: Long, donde: Float) { t[i] = cuando; x[i] = donde; i = (i + 1) and 63; if (puntos < 64) puntos++ }
        fun borra() { puntos = 0; i = 0 }
        /** En puntos por segundo. */
        fun impulso(ahora: Long): Float {
            if (puntos < 2) return 0f
            val u = (i + 63) and 63; if (ahora - t[u] > 140) return 0f
            var p = u; for (k in 1 until puntos) { val j = (u + 64 - k) and 63; if (t[u] - t[j] > 130) break; p = j }
            return (x[u] - x[p]) / max(16L, t[u] - t[p]) * 1000f
        }
    }
}

// ================================================================ al azar, sin repetir
/**
 * 9.0 · Al azar, pero como una baraja: salen todas antes de repetir ninguna, y nunca la misma dos veces seguidas (la
 * animación con la que se abre Órbita). Lo que queda por salir se guarda en un texto («luz,onda,barras»).
 */
internal object Baraja {
    class Saca(val sale: String, val bolsa: String)
    fun saca(bolsa: String, ultima: String, todas: List<String>, azar: Random): Saca {
        if (todas.isEmpty()) return Saca("", "")
        val quedan = bolsa.split(',').filter { it in todas }.distinct().toMutableList()
        if (quedan.isEmpty()) {
            quedan.addAll(todas.shuffled(azar))
            if (quedan.size > 1 && quedan[0] == ultima) { val k = 1 + azar.nextInt(quedan.size - 1); quedan[0] = quedan[k]; quedan[k] = ultima }
        }
        return Saca(quedan[0], quedan.drop(1).joinToString(","))
    }
}

// ================================================================ cuánta música se pide, y a qué hora
/**
 * 9.0 · Cuánta música se pide al pedírsela a Nova con palabras: «una hora de fiesta», «20 canciones tranquilas», «veinte
 * temas», «hora y media», «un par de canciones»… (con números o con letras, que es como lo escribe el micrófono).
 */
internal object Pedido {
    class Cuanto(val canciones: Int?, val minutos: Int?)

    private val N: Map<String, Int> = HashMap<String, Int>().apply {
        ("un una uno:1 dos:2 tres:3 cuatro:4 cinco:5 seis:6 siete:7 ocho:8 nueve:9 diez:10 once:11 doce:12 trece:13 catorce:14 quince:15 dieciseis:16 diecisiete:17 dieciocho:18 diecinueve:19 " +
            "veinte:20 veintiuna veintiun veintiuno:21 veintidos:22 veintitres:23 veinticuatro:24 veinticinco:25 veintiseis:26 veintisiete:27 veintiocho:28 veintinueve:29 treinta:30 cuarenta:40 cincuenta:50 " +
            "sesenta:60 setenta:70 ochenta:80 noventa:90 cien:100").split(' ').fold(ArrayList<String>()) { l, p -> val k = p.substringBefore(':'); l.add(k); if (':' in p) { l.forEach { put(it, p.substringAfter(':').toInt()) }; l.clear() }; l }
    }
    private const val ANTES = " (?:([a-z]+) y )?(\\d{1,4}|un par de|[a-z]+) "
    private val CANCIONES = Regex(ANTES + "(?:canciones|temas) ")
    private val HORAS = Regex(ANTES + "(?:horas?|h)(?: y (media|cuarto|(\\d{1,2}|[a-z]+) min(?:utos)?))? ")
    private val MINUTOS = Regex(ANTES + "min(?:utos)? ")

    private fun num(decena: String, x: String): Int? {
        val n = if (x == "un par de") 2 else x.toIntOrNull() ?: N[x] ?: return null
        val d = N[decena] ?: 0; return if (d in 30..90 && n in 1..9) d + n else n
    }

    /** El número que empieza en la palabra [i] de [p] («30», «treinta y cinco», «un»), y cuántas palabras ocupa. */
    fun numero(p: List<String>, i: Int): Pair<Int, Int>? {
        val x = p.getOrNull(i) ?: return null; val n = x.toIntOrNull() ?: N[x] ?: return null
        val u = if (n in 30..90 && n % 10 == 0 && p.getOrNull(i + 1) == "y") p.getOrNull(i + 2)?.let { it.toIntOrNull() ?: N[it] } ?: 0 else 0
        return if (u in 1..9) n + u to 3 else n to 1
    }
    /** [x], entero, si es un número. */
    fun numero(x: String): Int? { val p = x.split(' '); return numero(p, 0)?.takeIf { it.second == p.size }?.first }

    fun cuanto(texto: String): Cuanto {
        val q = Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
        // (cada vez, la primera que de verdad lleva un número delante: «una canción» no es una mezcla de una)
        val canciones = CANCIONES.findAll(" $q ").firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }?.takeIf { it > 1 }
        return Cuanto(canciones?.let { min(60, it) }, minutos(q)?.let { min(300, it) })
    }
    /** El rato que se dice («media hora», «hora y media», «dos horas y veinte minutos», «tres cuartos de hora»), en minutos. [frase], como en [hora]. */
    fun minutos(frase: String): Int? {
        val q = " $frase "; var min: Int? = null
        for (h in HORAS.findAll(q)) {
            val y = when { h.groupValues[3].isEmpty() -> 0; h.groupValues[3] == "media" -> 30; h.groupValues[3] == "cuarto" -> 15; else -> h.groupValues[4].toIntOrNull() ?: N[h.groupValues[4]] ?: 0 }
            min = if (h.groupValues[2] == "media") 30 else (num(h.groupValues[1], h.groupValues[2]) ?: if (y > 0) 1 else continue) * 60 + y; break
        }
        if (" hora y media " in q && min == null) min = 90
        if (" hora y cuarto " in q && min == null) min = 75
        if (" cuartos de hora " in q) min = 45 else if (" cuarto de hora " in q) min = 15
        if (min == null) min = MINUTOS.findAll(q).firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }
        return min?.takeIf { it > 0 }
    }

    private const val DIA = "(domingo|lunes|martes|miercoles|jueves|viernes|sabado)s?"; private val SEMANA = DIA.substringBefore(')').drop(1).split('|')
    private val DEL_AL = Regex(" (?:del?|desde)(?: el)? $DIA (?:al?|hasta)(?: el)? $DIA(?= )"); private val UN_DIA = Regex(" $DIA(?= )"); private val QUITA_DIAS = Regex(" (?:menos|excepto|salvo) ")
    /** Qué días se dicen («entre semana», «de lunes a jueves», «los sábados y domingos», «todos menos el lunes»): 0, domingo… 6, sábado. [q], como en [hora]. */
    fun dias(q: String): List<Int> {
        fun de(s: String): LinkedHashSet<Int> {
            val o = LinkedHashSet<Int>(); val x = " $s "
            if (Regex(" (?:todos los dias|cada dia|siempre|a diario|diariamente) ").containsMatchIn(x)) o.addAll(0..6)
            if (Regex(" (?:entre semana|(?:los )?dias de diario|(?:los )?(?:dias )?laborables) ").containsMatchIn(x)) o.addAll(1..5)
            if (Regex(" (?:fin(?:es)? de semana|findes?) ").containsMatchIn(x)) { o.add(6); o.add(0) }
            for (m in DEL_AL.findAll(x)) { var d = SEMANA.indexOf(m.groupValues[1]); val z = SEMANA.indexOf(m.groupValues[2]); while (true) { o.add(d); if (d == z) break; d = (d + 1) % 7 } }
            for (m in UN_DIA.findAll(x)) o.add(SEMANA.indexOf(m.groupValues[1])); return o
        }
        val p = q.split(QUITA_DIAS, 2); val no = if (p.size > 1) de(p[1]) else emptySet<Int>(); return de(p[0]).filter { it !in no }
    }

    private val CERCA = setOf("a", "para", "sobre", "hacia")
    /**
     * A qué hora: «a las siete y media», «a las 8 menos cuarto de la tarde», «a las doce de la noche». En minutos desde la medianoche; null si no dice
     * ninguna y -1 si la que dice no existe. [q], ya sin mayúsculas, acentos ni signos (Biblio.norm).
     */
    fun hora(q: String): Int? {
        val p = q.split(' ')
        fun p(i: Int) = p.getOrNull(i) ?: ""
        fun n(i: Int): Int? = p(i).toIntOrNull() ?: N[p(i)]
        val a = p.indices.firstOrNull { (p[it] == "las" || p[it] == "la") && n(it + 1) != null && (p(it - 1) in CERCA || p[it] == "las" && p(it + 1)[0].isDigit()) } ?: return null
        var h = n(a + 1)!!; var m = 0; var i = a + 2
        // (los minutos y cuántas palabras ocupan: «treinta y cinco», tres)
        fun minutos(j: Int): Pair<Int, Int>? = if (p(j) == "un" || p(j) == "una") null else numero(p, j)
        if (p(i) == "menos") { if (p(i + 1) == "cuarto") { m = -15; i += 2 } else minutos(i + 1)?.let { m = -it.first; i += 1 + it.second } }
        else if (p(i) == "y" && p(i + 1) == "media") { m = 30; i += 2 } else if (p(i) == "y" && p(i + 1) == "cuarto") { m = 15; i += 2 }
        else { val y = if (p(i) == "y") 1 else 0; minutos(i + y)?.let { m = it.first; i += y + it.second } }
        if (h !in 0..24 || m !in -59..59) return -1
        if (p(i) == "en" && p(i + 1) == "punto" || p(i) == "y" && p(i + 1) == "pico") i += 2
        val parte = if (p(i) in listOf("p", "pm") && (p(i) == "pm" || p(i + 1) == "m")) "tarde" else if (p(i) == "am" || p(i) == "a" && p(i + 1) == "m") "madrugada" else if (p(i) in listOf("de", "por", "en")) (if (p(i + 1) == "la") p(i + 2) else p(i + 1)) else if (p(i) == "del") p(i + 1) else ""
        when (parte) { "tarde" -> if (h < 12) h += 12; "mediodia" -> if (h in 1..4) h += 12; "noche" -> if (h == 12) h = 0 else if (h in 5..11) h += 12; "madrugada" -> if (h == 12) h = 0 }
        return Math.floorMod(h * 60 + m, 1440)
    }
}

// ================================================================ el estribillo
/**
 * 9.0 beta 2 · «Salta al estribillo», «otra vez el coro», «ponme el estribillo de Bailando»: si es eso lo que se pide y a qué momento de la
 * canción hay que ir. Sus veces (NovaEscucha.coro) vienen en décimas de segundo: empieza, acaba, empieza, acaba…
 */
internal object Estribillo {
    /** [otra]: el que suena, o el último que ha sonado, otra vez; [de]: el de qué canción (vacío, la que suena). */
    class Pide(val otra: Boolean, val de: String)

    private const val VERBO = "(?:puedes |quiero |quisiera )?(?:salta|saltate|saltar|ve|vete|ir|vamos|vayamos|vamonos|llevame|pasa|pasame|pasar|adelanta|adelantala|adelantame|pon|ponme|ponnos|poner|dale|oir|escuchar|reproduce|avanza|directo|vuelve|vuelve a poner|repite|repiteme|repetir)"
    private const val OTRA = "(?:otra vez|de nuevo|una vez mas)"
    private val PIDE = Regex("^(?:$VERBO )?(?:directo )?(?:$OTRA )?(?:a |hasta |en )?(?:la parte )?(?:el |al |del )?(?:proximo |siguiente )?(?:estribillo|coro)(?: de (?!nuevo$)(.+?))?(?: $OTRA)?$")
    private val REPITE = Regex("(^| )(otra vez|de nuevo|una vez mas|repite|repiteme|repetir|vuelve)( |$)")
    private val ESTA = Regex("^(esta|esa|la|este|ese)?( (cancion|tema|musica|que suena|que esta sonando))?$")

    /** [q], ya sin mayúsculas, acentos ni signos (Biblio.norm). null: no es eso. */
    fun pide(q: String): Pide? {
        val m = PIDE.find(q) ?: return null
        val de = m.groupValues[1].trim(); return Pide(REPITE.containsMatchIn(q.removeSuffix(de)), if (ESTA.matches(de)) "" else de)
    }

    /** A qué segundo hay que ir si va por el segundo [t]: al siguiente que venga y, si ya no queda ninguno (o se pide [otra] vez), al último que ha empezado. null: no tiene. */
    fun momento(coro: IntArray, t: Double, otra: Boolean): Double? {
        val e = coro.indices.step(2).map { coro[it] / 10.0 }; if (e.isEmpty()) return null
        return (if (otra) null else e.firstOrNull { it > t + 1 }) ?: e.lastOrNull { it <= t } ?: e.first()
    }
}

// ================================================================ el cambio de colores
/**
 * El aspecto elegido: el color principal ([h] y [s]); 6.2 · «Tu Órbita»: [d2] es lo que se aparta de él el segundo (−45 de
 * siempre); [nh] y [ns], el tono y la fuerza con que se tiñen los fondos y los textos grises (−1: los violetas de siempre);
 * [glass], los recuadros de cristal; [amoled], el modo «Negro puro». (9.0 · dos iguales son el mismo: así no se vuelve a
 * pintar nada cuando se pregunta por él y no ha cambiado.)
 */
data class UiLook(val h: Float = 276f, val s: Float = 1f, val glowK: Float = 1f, val round: Float = 1f, val tk: Float = 1f, val titles: String = "", val black: Boolean = false,
             val d2: Float = -45f, val nh: Float = -1f, val ns: Float = 1f, val glass: Boolean = false, val amoled: Boolean = false,
             /** 6.2 beta 8 · el modo claro: fondo claro y letras oscuras. */
             val light: Boolean = false)

/** Cómo se pasa de un aspecto a otro: no hay nada que cambiar, de golpe, fundido, o con la ola de luz. */
internal enum class Cambio { NADA, YA, SUAVE, OLA }

/**
 * 9.0 · Las cuentas del cambio de colores (sin nada de Android, con su prueba en pruebas/muda): qué ha cambiado de un aspecto a
 * otro, cómo se pasa y cómo crece la ola de luz que va dejando los colores nuevos. Quien la pone en la pantalla es [Muda].
 */
internal object Ola {
    /** Lo que separa dos tonos, en grados (de 0 a 180). */
    fun aparte(a: Float, b: Float): Float { val x = abs(a - b) % 360f; return if (x > 180f) 360f - x else x }

    /** Qué cambia de [a] a [b]: nada, algo que no se nota, la forma o la letra ([Cambio.SUAVE]) o los colores ([Cambio.OLA]). */
    fun clase(a: UiLook, b: UiLook): Cambio {
        if (a == b) return Cambio.NADA
        val s = max(a.s, b.s)   // (sin color, el tono da igual)
        if (a.light != b.light || a.black != b.black || a.amoled != b.amoled || (a.nh >= 0f) != (b.nh >= 0f) || (a.nh >= 0f && abs(a.ns - b.ns) > .1f)
            || abs(a.s - b.s) > .06f || aparte(a.h, b.h) * s > 5f || aparte(a.d2, b.d2) * s > 9f) return Cambio.OLA
        return if (a.round != b.round || a.tk != b.tk || a.titles != b.titles || a.glass != b.glass || abs(a.glowK - b.glowK) > .3f) Cambio.SUAVE else Cambio.YA
    }

    /** Cómo se hace, según lo que se anima Órbita ([nivel], de [Mov]): con el dedo puesto ([dedo]: una barra de color) va con él, y lo que no se ve no gasta. */
    fun como(c: Cambio, nivel: Int, dedo: Boolean, seVe: Boolean): Cambio =
        if (c == Cambio.NADA) c else if (c == Cambio.YA || nivel == 0 || dedo || !seVe) Cambio.YA else if (nivel == 1) Cambio.SUAVE else c

    /** Lo que dura, en ms: tocando un color, deprisa; al cambiar de canción ([cancion]), más tranquila. */
    fun dura(c: Cambio, nivel: Int, cancion: Boolean): Int = if (c == Cambio.SUAVE) (if (nivel == 1) 220 else 280) else ((if (cancion) 820 else 640) * (if (nivel == 3) 1.15f else 1f)).roundToInt()

    /** Hasta dónde tiene que llegar desde [x], [y]: la esquina más lejana de una pantalla de [w] × [h]. */
    fun alcance(x: Float, y: Float, w: Float, h: Float): Float = hypot(max(x, w - x), max(y, h - y))

    /** Cuánto ha crecido (de 0 a 1) cuando ha pasado [t] de su tiempo: sale despacio de donde tocas, corre y se posa. */
    fun avance(t: Float): Float {
        if (t <= 0f) return 0f; if (t >= 1f) return 1f
        // (la curva .42, 0, .3, 1 de CSS: se busca su punto de tiempo y se lee su altura)
        var lo = 0f; var hi = 1f; var u = t
        repeat(22) { val v = 1f - u; val x = 3f * v * v * u * .42f + 3f * v * u * u * .3f + u * u * u; if (x < t) lo = u else hi = u; u = (lo + hi) / 2f }
        val v = 1f - u; return 3f * v * u * u + u * u * u
    }

    /** La luz del borde cuando la ola ha crecido [k]: entera al salir, y se apaga antes de llegar a las esquinas. */
    fun luz(k: Float): Float { val x = (1f - k / .96f).coerceIn(0f, 1f); return x.toDouble().pow(.55).toFloat() }

    // ---- el borde: por dentro, una estela y una onda pequeña que la sigue; en la orilla, una línea viva; por fuera, su resplandor
    const val PARADAS = 9
    /** Dónde va cada color, en dp desde la orilla (hacia dentro, negativos). */
    private val DONDE = floatArrayOf(-120f, -58f, -46f, -30f, -3f, -.6f, .6f, 9f, 34f)
    private val FUERZA = floatArrayOf(0f, .10f, .20f, .09f, .34f, .95f, .60f, .20f, 0f)
    /** Lo que ocupa el borde por fuera y por dentro (negativo), en dp. */
    val FUERA = DONDE.last(); val DENTRO = DONDE.first()
    /** Las paradas del degradado redondo de una ola de radio [r] (en [q], de 0 el centro a 1 la orilla de fuera) y ese radio de fuera; [d]: píxeles por dp. */
    fun borde(r: Float, d: Float, q: FloatArray): Float {
        val fuera = r + FUERA * d
        for (i in 0 until PARADAS) q[i] = ((r + DONDE[i] * d) / fuera).coerceIn(0f, 1f)
        q[PARADAS - 1] = 1f; return fuera
    }
    /** Sus colores: del principal ([c1]) por fuera al segundo ([c2]) por dentro; la línea de la orilla, casi blanca (con el modo claro, del color). */
    fun colores(c1: Int, c2: Int, luz: Float, claro: Boolean): IntArray = IntArray(PARADAS) { i ->
        val c = when (i) { 0, 1, 2, 3 -> c2; 5 -> if (claro) c1 else mezcla(c1, -1, .72f); else -> c1 }
        ((FUERZA[i] * luz * 255f).roundToInt().coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)
    }
    private fun mezcla(a: Int, b: Int, k: Float): Int { var o = 0; for (m in intArrayOf(16, 8, 0)) { val x = (a shr m) and 255; val y = (b shr m) and 255; o = o or ((x + (y - x) * k).roundToInt() shl m) }; return o }
}

// ================================================================ las líneas y los rellenos, de triángulos
/**
 * 9.0 · Líneas, curvas y rellenos hechos de triángulos (sin nada de Android, con su prueba en pruebas/muda).
 *
 * Un trazo que cambia en cada fotograma (una onda, un aro inclinado, una raya con las puntas redondas) lo dibuja el procesador punto a
 * punto, y hay que mandarle el dibujo a la tarjeta gráfica cada vez: con las 72 barras del disco y las ondas del fondo, eso era casi
 * todo lo que costaba Inicio con música. Hechos de triángulos los dibuja ella sola, todos de una vez, y se ven igual: el borde se apaga
 * en un punto de ancho, que es lo que hace el trazo.
 *
 * Se vacía, se le va poniendo todo en orden (lo último, encima) y se pinta de una vez con `Canvas.malla`.
 */
internal class Malla(v: Int = 512) {
    /** Las esquinas (x, y), el color de cada una y, de tres en tres, los triángulos. */
    var xy = FloatArray(v * 2); private set
    var col = IntArray(v * 2); private set
    var idx = ShortArray(v * 4); private set
    var nv = 0; private set
    var ni = 0; private set
    fun vacia() { nv = 0; ni = 0; n = 0 }

    private fun sitio(v: Int, i: Int) {
        if ((nv + v) * 2 > xy.size) { val q = max(xy.size * 2, (nv + v) * 2); xy = xy.copyOf(q); col = col.copyOf(q) }   // (Android pide tantos colores como números)
        if (ni + i > idx.size) idx = idx.copyOf(max(idx.size * 2, ni + i))
    }
    private fun v(x: Float, y: Float, c: Int) { xy[nv * 2] = x; xy[nv * 2 + 1] = y; col[nv++] = c }
    private fun t(a: Int, b: Int, c: Int) { idx[ni++] = a.toShort(); idx[ni++] = b.toShort(); idx[ni++] = c.toShort() }

    // ---------------------------------------------------------------- una raya
    /** Una raya recta con las puntas redondas (sin largo, un punto redondo). */
    fun raya(x0: Float, y0: Float, x1: Float, y1: Float, ancho: Float, color: Int) {
        val m = ancho / 2; val l = hypot(x1 - x0, y1 - y0); val ux = if (l > 1e-4f) (x1 - x0) / l else 1f; val uy = if (l > 1e-4f) (y1 - y0) / l else 0f
        // (más fina que un punto: del mismo ancho que uno, y más floja)
        val c = if (ancho < 1f) floja(color, ancho) else color; val fuera = max(m, .5f) + .5f; val dentro = max(m, .5f) - .5f; val nada = color and 0xFFFFFF
        val s = if (m < 3f) 6 else if (m < 9f) 8 else 12; val p = 2 * (s + 1); sitio(2 * p, (p - 2) * 3 + p * 6); val b = nv; val giro = SENOS[s]!!
        for (r in 0..1) { val q = if (r == 0) dentro else fuera; val k = if (r == 0) c else nada
            for (i in 0..s) { val co = giro[2 * i]; val se = giro[2 * i + 1]; v(x1 + q * (ux * co - uy * se), y1 + q * (uy * co + ux * se), k) }   // (la punta de delante, de un lado al otro)
            for (i in 0..s) { val co = -giro[2 * i]; val se = -giro[2 * i + 1]; v(x0 + q * (ux * co - uy * se), y0 + q * (uy * co + ux * se), k) } }
        for (i in 1 until p - 1) t(b, b + i, b + i + 1)
        for (i in 0 until p) { val j = (i + 1) % p; t(b + i, b + p + i, b + p + j); t(b + i, b + p + j, b + j) }
    }

    // ---------------------------------------------------------------- una curva
    private var n = 0; private var a = FloatArray(128 * 4); private var k = IntArray(128); private var sueltos = false
    private fun otro(x: Float, y: Float, z: Float, w: Float, c: Int) { if (n == k.size) { a = a.copyOf(n * 8); k = k.copyOf(n * 2) }; a[n * 4] = x; a[n * 4 + 1] = y; a[n * 4 + 2] = z; a[n * 4 + 3] = w; k[n++] = c }
    /** Empieza una curva: después, sus puntos ([sigue] o [entre], no los dos) y [acaba] (o [falda]). */
    fun empieza() { n = 0 }
    /** Pasa por ([x], [y]) con ese ancho. */
    fun sigue(x: Float, y: Float, ancho: Float, color: Int) { sueltos = false; otro(x, y, ancho, 0f, color) }
    /** Va de un borde al otro (para lo que está inclinado: cada borde, donde se ve). */
    fun entre(xa: Float, ya: Float, xb: Float, yb: Float, color: Int) { sueltos = true; otro(xa, ya, xb, yb, color) }

    /** La curva, entera ([cierra]: el último punto se une con el primero). */
    fun acaba(cierra: Boolean = false) {
        val q = n; n = 0; if (q < 2) return
        sitio(q * 4, (if (cierra) q else q - 1) * 18); val b = nv
        for (i in 0 until q) {
            var xa: Float; var ya: Float; var xb: Float; var yb: Float; var c = k[i]
            if (sueltos) { xa = a[i * 4]; ya = a[i * 4 + 1]; xb = a[i * 4 + 2]; yb = a[i * 4 + 3] }
            else {
                // (hacia dónde va en ese punto: del de antes al de después)
                var u = i; var w = i; while (true) { val x = if (u > 0) u - 1 else if (cierra) q - 1 else u; if (x == u || x == i) break; u = x; if (a[u * 4] != a[i * 4] || a[u * 4 + 1] != a[i * 4 + 1]) break }
                while (true) { val x = if (w < q - 1) w + 1 else if (cierra) 0 else w; if (x == w || x == i) break; w = x; if (a[w * 4] != a[i * 4] || a[w * 4 + 1] != a[i * 4 + 1]) break }
                val dx = a[w * 4] - a[u * 4]; val dy = a[w * 4 + 1] - a[u * 4 + 1]; val l = hypot(dx, dy); val an = a[i * 4 + 2]; val m = max(an, 1f) / 2; if (an < 1f) c = floja(c, an)
                val nx = if (l > 1e-4f) -dy / l * m else 0f; val ny = if (l > 1e-4f) dx / l * m else m
                xa = a[i * 4] + nx; ya = a[i * 4 + 1] + ny; xb = a[i * 4] - nx; yb = a[i * 4 + 1] - ny
            }
            // de fuera a dentro: nada, el color, el color, nada (el borde se apaga en un punto)
            val dx = xb - xa; val dy = yb - ya; val l = hypot(dx, dy); if (sueltos && l < 1f) c = floja(c, 2 * l / (l + 1)); val f = if (l > 1e-4f) min(.5f, l / 2) / l else 0f; val g = if (l > 1e-4f) .5f / l else 0f; val nada = c and 0xFFFFFF
            v(xa - dx * g, ya - dy * g, nada); v(xa + dx * f, ya + dy * f, c); v(xb - dx * f, yb - dy * f, c); v(xb + dx * g, yb + dy * g, nada)
        }
        for (i in 0 until (if (cierra) q else q - 1)) { val p = b + i * 4; val s = b + (i + 1) % q * 4; for (j in 0..2) { t(p + j, p + j + 1, s + j + 1); t(p + j, s + j + 1, s + j) } }
    }

    /** Lo de debajo de la curva, hasta el [suelo]: con [alfa] a [alto] del suelo (y más arriba), y apagándose hasta nada en él. */
    fun falda(suelo: Float, alto: Float, rgb: Int, alfa: Int) {
        val q = n; n = 0; if (q < 2) return
        sitio(q * 4, (q - 1) * 18); val b = nv; val c = rgb and 0xFFFFFF; val techo = suelo - alto
        fun tinta(y: Float) = ((alfa * ((suelo - y) / alto).coerceIn(0f, 1f)).roundToInt() shl 24) or c
        for (i in 0 until q) { val x = a[i * 4]; val y = a[i * 4 + 1]; val z = min(suelo, max(y + .5f, techo)); v(x, y - .5f, c); v(x, y + .5f, tinta(y + .5f)); v(x, z, tinta(z)); v(x, suelo, c) }
        for (i in 0 until q - 1) { val p = b + i * 4; val s = p + 4; for (j in 0..2) { t(p + j, p + j + 1, s + j + 1); t(p + j, s + j + 1, s + j) } }
    }

    private fun floja(c: Int, x: Float): Int = (((c ushr 24) * x.coerceIn(0f, 1f)).roundToInt() shl 24) or (c and 0xFFFFFF)
    companion object {
        /** Del color [a] (con [u] a 0) al [b] (con 1). */
        fun entre(a: Int, b: Int, u: Float): Int { var c = 0; for (s in 0..24 step 8) { val x = a ushr s and 255; val y = b ushr s and 255; c = c or ((x + ((y - x) * u).roundToInt()) shl s) }; return c }
        /** Media vuelta en 6, 8 o 12 trozos, de -90° a 90° (coseno y seno). */
        private val SENOS = arrayOfNulls<FloatArray>(13).also { t -> for (s in intArrayOf(6, 8, 12)) t[s] = FloatArray(2 * s + 2) { i -> val g = -PI / 2 + PI * (i / 2) / s; (if (i % 2 == 0) cos(g) else sin(g)).toFloat() } }
    }
}

// ================================================================ el buscador de los Ajustes
/**
 * 9.0 · El buscador de los Ajustes: se escribe lo que se quiere cambiar («volumen», «letra grande», «voz más lenta») y sale
 * dónde está; al tocarlo se abre su apartado justo ahí. Aquí solo se busca (se prueba en el ordenador: pruebas/ajustes);
 * lo que hay en cada apartado lo dice [AjustesMapa].
 */
internal object AjustesBusca {
    /** Un mando: su [ancla] en la pantalla, cómo se llama (vacío: solo sus opciones), otras palabras con las que se busca, y sus opciones. */
    class Mando(val ancla: String, val nombre: String, val pal: String = "", val opciones: () -> List<String> = { emptyList() })
    class Pan(val id: String, val nombre: String, val pal: String, val mandos: List<Mando>)
    class Seccion(val id: String, val nombre: String, val pal: String, val panes: List<Pan>)
    /** Algo que se encuentra: en qué apartado, recuadro y mando está. [peso]: 0 el apartado, 1 el recuadro, 2 lo de dentro. */
    class Sitio(val sec: String, val pan: String, val ancla: String, val nombre: String, val donde: String, val pal: String, val peso: Int) {
        internal val n = norma(nombre); internal val p = norma(pal); internal val d = norma(donde)
        /** Su nombre sin lo de delante que no dice nada: «su voz» = voz. */
        internal val corto = n.split(' ').dropWhile { it in SOBRAN }.joinToString(" ")
    }

    private val TILDE = Regex("\\p{M}+")
    private val RARO = Regex("[^\\p{L}\\p{N}]+")
    /** Las palabras que no ayudan a buscar («la velocidad de su voz» = velocidad, voz). */
    private val SOBRAN = "a al con de del el en la las lo los mas me mi mis muy para por que se su sus tan tanto tu tus un una y no quiero quitar cambiar poner activar desactivar apagar encender".split(' ').toSet()
    private val SE_SUAVE = Regex("c(?=[ei])"); private val JOTA = Regex("g(?=[ei])")

    /** En minúsculas, sin tildes y sin signos. */
    fun norma(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(TILDE, "").replace(RARO, " ").trim()
    /** Como suena: «bolumen» y «volumen», «ecualisador» y «ecualizador» son lo mismo. */
    private fun oido(s: String): String = s.replace("h", "").replace("ll", "y").replace("qu", "k").replace(SE_SUAVE, "s").replace(JOTA, "j").replace('z', 's').replace('v', 'b').replace('c', 'k')

    /** La palabra sin su final, para que den igual el género, el plural y el verbo: «lenta» y «lentos» = lent; «hable» y «hablar» = habl. */
    private val FINALES = listOf("ar", "er", "ir", "as", "es", "os", "a", "e", "o", "s")
    private fun raiz(x: String): String = FINALES.firstOrNull { x.endsWith(it) && x.length - it.length >= 4 }?.let { x.dropLast(it.length) } ?: x

    /** Todo lo que se puede encontrar, en el orden en que está en la pantalla. */
    fun sitios(mapa: List<Seccion>): List<Sitio> {
        val l = ArrayList<Sitio>(); val ya = HashSet<String>()
        for (s in mapa) {
            l.add(Sitio(s.id, "", "", s.nombre, "Ajustes", s.pal, 0))
            for (p in s.panes) {
                if (ya.add(p.id + "|" + p.nombre)) l.add(Sitio(s.id, p.id, "", p.nombre, s.nombre, p.pal, 1))
                for (m in p.mandos) {
                    val donde = "${s.nombre}, ${p.nombre}"
                    if (m.nombre.isNotBlank() && ya.add(p.id + "|" + m.nombre)) l.add(Sitio(s.id, p.id, m.ancla, m.nombre, donde, m.pal, 2))
                    for (o in m.opciones()) if (o.isNotBlank() && ya.add(p.id + "|" + o)) l.add(Sitio(s.id, p.id, m.ancla, o, donde, "${m.nombre} ${m.pal}", 2))
                }
            }
        }
        return l
    }

    /** Lo que mejor encaja con [q0], lo primero lo que se llama igual; detrás, si queda sitio, lo que se le parece; y si no hay nada, lo que suena igual. */
    fun busca(q0: String, sitios: List<Sitio>, max: Int = 8): List<Sitio> {
        val q = norma(q0); if (q.length < 2) return emptyList()
        val pals = q.split(' ').let { l -> l.filter { it !in SOBRAN }.ifEmpty { l } }
        val clavado = ordena(q, pals, sitios, max) { it }; if (clavado.size >= max) return clavado
        val raices = pals.map(::raiz); val casi = if (raices == pals) emptyList() else ordena(raices.joinToString(" "), raices, sitios, max) { it }.filter { it !in clavado }
        return (clavado + casi).take(max).ifEmpty { ordena(oido(q), pals.map(::oido), sitios, max, ::oido) }
    }

    private fun ordena(q: String, pals: List<String>, sitios: List<Sitio>, max: Int, como: (String) -> String): List<Sitio> {
        return sitios.map { it to puntos(q, pals, it, como) }.filter { it.second < NADA }.sortedBy { it.second }.take(max).map { it.first }
    }

    private const val NADA = 9f
    /** 0 se llama igual (y antes, si además se busca por esa palabra), 1 empieza así, 2 una de sus palabras, 3 lo lleva dentro, 4 se busca también así, 5 todas las palabras están en su nombre o en su sitio. */
    private fun puntos(q: String, pals: List<String>, s: Sitio, como: (String) -> String): Float {
        val n = como(s.n); val p = como(s.p); val peso = s.peso * .1f
        fun empieza(t: String, x: String) = t.startsWith(x) || t.contains(" $x")
        if (n == q) return if (empieza(p, q)) peso - .05f else peso
        if (como(s.corto) == q) return .5f + peso
        if (n.startsWith(q)) return 1f + peso
        if (n.contains(" $q")) return 2f + peso
        if (n.contains(q)) return 3f + peso
        if (empieza(p, q)) return 4f + peso
        val d = como(s.d); var suyas = 0
        for (x in pals) if (empieza(n, x)) suyas++ else if (!empieza(p, x) && !empieza(d, x)) return NADA
        return 5f + peso - .5f * suyas / pals.size
    }
}
