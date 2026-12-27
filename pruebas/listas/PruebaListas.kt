// 9.0 beta 5 · Prueba en el ordenador de las listas que Nova hace sola (Solas.kt): qué canciones entran en cada una, cuándo sale una
// lista y cuál va delante según el momento.
// Uso: pruebas/listas/listas.sh
import java.util.Calendar
import java.util.TimeZone
import kotlin.system.exitProcess
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

private val TZ: TimeZone = TimeZone.getTimeZone("Europe/Madrid")
private fun ts(y: Int, m: Int, d: Int, h: Int, mi: Int = 0): Long = Calendar.getInstance(TZ).also { it.clear(); it.set(y, m - 1, d, h, mi) }.timeInMillis
/** Una escucha: el [d] de diciembre de 2026 (el 1 es martes) a las [h]. */
private fun oida(id: String, d: Int, h: Int, pct: Double = 1.0, sec: Double = 200.0, salta: Boolean = false, con: String = ""): Escucha {
    val t = ts(2026, 12, d, h, 5); val c = Calendar.getInstance(TZ).also { it.timeInMillis = t }
    return Escucha(t, id, sec, pct, salta, h, c.get(Calendar.DAY_OF_WEEK) - 1, "library", id, "A", false, con)
}
private val AHORA = ts(2026, 12, 27, 17)   // (domingo por la tarde)
private fun son(vararg ids: String) = ids.map { Solas.Suya(it) }
private val DIEZ = (1..10).map { "c$it" }
private fun hechas(oidas: List<Escucha>, l: List<Solas.Suya> = DIEZ.map { Solas.Suya(it) }, hora: Int = 17, dia: Int = 0, con: String = "") = Solas.listas(oidas, l, AHORA, hora, dia, con)
private fun List<Solas.Hecha>.de(clave: String) = firstOrNull { it.clave == clave }
/** Cinco canciones ([ids]) una vez cada una el [d] a las [h]. */
private fun cinco(d: Int, h: Int, con: String = "", ids: List<String> = DIEZ.take(5)) = ids.map { oida(it, d, h, con = con) }

fun ratos() {
    // el 4 de diciembre de 2026 es viernes; el 5, sábado; el 6, domingo
    mira("el viernes a las 22 es noche de fin de semana", hechas(cinco(4, 22)).de("n-finde") != null, hechas(cinco(4, 22)).map { it.clave })
    mira("el domingo a las 2, también: es la noche del sábado", hechas(cinco(6, 2)).de("n-finde") != null)
    mira("el viernes a las 2 no: es la noche del jueves", hechas(cinco(4, 2)).de("n-finde") == null)
    mira("el domingo a las 22, tampoco", hechas(cinco(6, 22)).de("n-finde") == null)
    mira("las mañanas, de 6 a 11", hechas(cinco(1, 6)).de("n-mananas") != null && hechas(cinco(1, 11)).de("n-mananas") != null && hechas(cinco(1, 12)).de("n-mananas") == null && hechas(cinco(1, 5)).de("n-mananas") == null)
    mira("las noches, desde las 22 y hasta las 5", hechas(cinco(1, 22)).de("n-noches") != null && hechas(cinco(1, 4)).de("n-noches") != null && hechas(cinco(1, 21)).de("n-noches") == null)
    mira("en el coche, lo que sonó en el coche", hechas(cinco(1, 18, Con.COCHE)).de("n-coche") != null && hechas(cinco(1, 18, Con.AURICULARES)).de("n-coche") == null)
}

fun quienes() {
    val o = listOf(oida("c1", 1, 8), oida("c2", 2, 8), oida("c4", 3, 8), oida("c5", 4, 8), oida("c5", 5, 8), oida("c3", 1, 9), oida("c3", 2, 9), oida("c3", 3, 9))
    mira("la que más suena, delante, y a igualdad la última que sonó", hechas(o).de("n-mananas")?.ids == listOf("c3", "c5", "c4", "c2", "c1"), hechas(o).de("n-mananas")?.ids)
    mira("una que saltaste no cuenta", hechas(cinco(1, 8).drop(1) + oida("c1", 1, 8, salta = true)).de("n-mananas") == null)
    mira("ni la que dejaste a poco de empezar", hechas(cinco(1, 8).drop(1) + oida("c1", 1, 8, pct = .1, sec = 25.0)).de("n-mananas") == null)
    mira("un minuto de una canción larga, sí", hechas(cinco(1, 8).drop(1) + oida("c1", 1, 8, pct = .2, sec = 70.0)).de("n-mananas") != null)
    mira("lo que ya no está en tu música no sale", hechas(cinco(1, 8, ids = DIEZ.take(4) + "se-fue")).de("n-mananas") == null)
    mira("con cuatro canciones todavía no hay lista", hechas(cinco(1, 8).take(4)).de("n-mananas") == null)
    val muchas = (1..50).map { "m$it" }; mira("y nunca más de treinta", hechas(cinco(1, 8, ids = muchas), muchas.map { Solas.Suya(it) }).de("n-mananas")?.ids?.size == 30)
    mira("lo de hace más de cuatro meses ya no cuenta", Solas.listas(cinco(1, 8), DIEZ.map { Solas.Suya(it) }, ts(2027, 5, 1, 12), 12, 6, "").none { it.clave == "n-mananas" })
    mira("lo de internet no entra", hechas(cinco(1, 8).map { Escucha(it.ts, it.id, it.sec, it.pct, it.skip, it.hour, it.dow, it.src, it.title, it.artist, true) }).isEmpty())
}

fun gustos() {
    fun s(id: String, veces: Int = 0, saltos: Int = 0, energia: Double? = null, gusta: Boolean = false, hace: Int = -1, alta: Int = -1) =
        Solas.Suya(id, veces, saltos, energia, gusta, if (alta < 0) 0.0 else (AHORA - alta * 86_400_000L).toDouble(), if (hace < 0) 0.0 else (AHORA - hace * 86_400_000L).toDouble())
    fun h(l: List<Solas.Suya>) = hechas(emptyList(), l)
    val fieles = (1..6).map { s("f$it", veces = it + 2, hace = 3) }
    mira("las que nunca saltas: tres veces o más y ningún salto, la que más suena delante", h(fieles + s("no", 9, 1, hace = 3)).de("n-nunca")?.ids == listOf("f6", "f5", "f4", "f3", "f2", "f1"), h(fieles).de("n-nunca")?.ids)
    val fuertes = listOf(s("a", energia = .9), s("b", energia = .7, gusta = true), s("c", energia = .75), s("d", energia = .63), s("e", energia = .8), s("f", energia = .61), s("g"))
    mira("para entrenar: con energía, y las que te gustan suben", h(fuertes).de("n-energia")?.ids == listOf("a", "b", "e", "c", "d"), h(fuertes).de("n-energia")?.ids)
    val suaves = listOf(s("a", energia = .3), s("b", energia = .1), s("c", energia = .38), s("d", energia = .2), s("e", energia = .25), s("f", energia = .4))
    mira("para bajar revoluciones: la más tranquila delante", h(suaves).de("n-calma")?.ids == listOf("b", "d", "e", "a", "c"), h(suaves).de("n-calma")?.ids)
    val viejas = (1..6).map { s("v$it", veces = it + 3, hace = 90) }
    mira("hace tiempo que no suenan: las que ponías y llevan dos meses sin sonar", h(viejas + s("ayer", 30, hace = 1) + s("poca", 2, hace = 200) + s("nunca", 0)).de("n-vuelve")?.ids == listOf("v6", "v5", "v4", "v3", "v2", "v1"), h(viejas).de("n-vuelve")?.ids)
    mira("las que solías saltar no vuelven", h(viejas.drop(1).take(4) + s("x", 6, 4, hace = 90)).de("n-vuelve") == null)
    val nuevas = (1..6).map { s("n$it", alta = it) } + (1..20).map { s("antes$it", alta = 200 + it) }
    mira("recién llegadas: las de este mes, la última delante", h(nuevas).de("n-nuevas")?.ids == listOf("n1", "n2", "n3", "n4", "n5", "n6"), h(nuevas).de("n-nuevas")?.ids)
    mira("si acaba de llegar casi toda tu música, eso no es una lista", h((1..12).map { s("n$it", alta = 2) } + (1..3).map { s("a$it", alta = 300) }).de("n-nuevas") == null)
}

fun delante() {
    val o = cinco(1, 8) + cinco(2, 23) + cinco(4, 22) + cinco(1, 18, Con.COCHE)
    fun primera(hora: Int, dia: Int, con: String = "") = hechas(o, hora = hora, dia = dia, con = con).firstOrNull()?.clave
    mira("por la mañana, tus mañanas delante", primera(8, 2) == "n-mananas", primera(8, 2))
    mira("de noche, tus noches", primera(23, 2) == "n-noches", primera(23, 2))
    mira("el sábado por la noche, las del fin de semana", primera(22, 6) == "n-finde" && primera(1, 0) == "n-finde", primera(22, 6) to primera(1, 0))
    mira("en el coche, la del coche, sea la hora que sea", primera(8, 2, Con.COCHE) == "n-coche", primera(8, 2, Con.COCHE))
    val t = hechas(o); mira("a media tarde, en su orden de siempre", t.map { it.clave } == listOf("n-finde", "n-mananas", "n-noches", "n-coche"), t.map { it.clave })
    mira("cada una lleva su nombre y dice qué es", t.all { it.nombre.isNotBlank() && it.dice.endsWith(".") } && t.map { it.nombre }.toSet().size == t.size)
    mira("sin nada escuchado ni música, ninguna", Solas.listas(emptyList(), emptyList(), AHORA, 12, 1, "").isEmpty() && hechas(emptyList()).isEmpty())
}

fun main() {
    ratos(); quienes(); gustos(); delante()
    println(if (fallos == 0) "TODO BIEN · $van de $van" else "$fallos MAL de $van"); exitProcess(if (fallos == 0) 0 else 1)
}
