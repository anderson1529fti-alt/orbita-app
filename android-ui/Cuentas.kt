package __PACKAGE__

import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.random.Random

/*
 * 9.0 · Las cuentas de lo que se ve, sin nada de Android (se prueban en el ordenador: pruebas/muda, pruebas/inicio y pruebas/entrada):
 * los números y las barras que se mueven, el compás de lo que no para, qué se va y cómo, la ruleta del tocadiscos, la baraja de las
 * animaciones de abrir y cuánta música se pide con palabras.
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
    val HOJAS = setOf("mezcladj", "mas", "parati", "mezcla")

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

// ================================================================ cuánta música se pide
/**
 * 9.0 · Cuánta música se pide al pedírsela a Nova con palabras: «una hora de fiesta», «20 canciones tranquilas», «veinte
 * temas», «hora y media», «un par de canciones»… (con números o con letras, que es como lo escribe el micrófono).
 */
internal object Pedido {
    class Cuanto(val canciones: Int?, val minutos: Int?)

    private val N: Map<String, Int> = HashMap<String, Int>().apply {
        ("un una:1 dos:2 tres:3 cuatro:4 cinco:5 seis:6 siete:7 ocho:8 nueve:9 diez:10 once:11 doce:12 trece:13 catorce:14 quince:15 dieciseis:16 diecisiete:17 dieciocho:18 diecinueve:19 " +
            "veinte:20 veintiuna veintiun:21 veintidos:22 veintitres:23 veinticuatro:24 veinticinco:25 veintiseis:26 veintisiete:27 veintiocho:28 veintinueve:29 treinta:30 cuarenta:40 cincuenta:50 " +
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

    fun cuanto(texto: String): Cuanto {
        val q = " " + Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim() + " "
        // (cada vez, la primera que de verdad lleva un número delante: «una canción» no es una mezcla de una)
        val canciones = CANCIONES.findAll(q).firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }?.takeIf { it > 1 }
        var min: Int? = null
        for (h in HORAS.findAll(q)) {
            val y = when { h.groupValues[3].isEmpty() -> 0; h.groupValues[3] == "media" -> 30; h.groupValues[3] == "cuarto" -> 15; else -> h.groupValues[4].toIntOrNull() ?: N[h.groupValues[4]] ?: 0 }
            min = if (h.groupValues[2] == "media") 30 else (num(h.groupValues[1], h.groupValues[2]) ?: if (y > 0) 1 else continue) * 60 + y; break
        }
        if (" hora y media " in q && min == null) min = 90
        if (" hora y cuarto " in q && min == null) min = 75
        if (" cuartos de hora " in q) min = 45 else if (" cuarto de hora " in q) min = 15
        if (min == null) min = MINUTOS.findAll(q).firstNotNullOfOrNull { num(it.groupValues[1], it.groupValues[2]) }
        return Cuanto(canciones?.let { min(60, it) }, min?.takeIf { it > 0 }?.let { min(300, it) })
    }
}
