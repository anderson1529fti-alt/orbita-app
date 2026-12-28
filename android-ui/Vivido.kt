package __PACKAGE__

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 9.0 beta 5 · Lo que se ve en «Tú»: el mes que se mira (o todo junto, «Siempre») y el día que se toca en su calendario. Se cuenta aparte,
 * con todo lo escuchado, sin parar la pantalla; mientras llega lo nuevo se sigue viendo lo de antes.
 */
internal object Vivido {
    val lista = LazyListState()
    private val main = Handler(Looper.getMainLooper())
    /** Cambia cuando cambia lo escuchado: si se está viendo, se vuelve a contar. */
    var n by mutableIntStateOf(0); private set
    fun mark() { main.post { n++ } }

    /** El mes elegido («2026-12»), "" (siempre) o null (ninguno: el de ahora, o el último que tenga música). */
    var elegido by mutableStateOf<String?>(null); private set
    /** El día tocado de su calendario (0: ninguno). */
    var dia by mutableIntStateOf(0); private set
    fun mira(clave: String?) { if (clave != elegido) dia = 0; elegido = clave }
    fun toca(n: Int) { dia = if (dia == n) 0 else n }

    /** Alguien a quien has escuchado: sus canciones, cuánto, y hasta dónde llega su órbita. */
    class Persona(val m: Monton, val sec: Double, val peso: Float)
    /** Un año entero, para su tarjeta; [antes]: del anterior también hay resumen. */
    class Anuario(val y: Int, val sec: Double, val meses: DoubleArray, val antes: Boolean)
    /** Un día suelto: cómo se llama, qué pasó y lo que sonó (null: nada tuyo). */
    class Suelto(val dia: Int, val titulo: String, val sub: String, val m: Monton?)
    class Visto(val clave: String, val hoy: String, val tira: List<Diario.Palo>, val nombre: String, val sec: Double, val compara: String, val frase: String, val casillas: List<Diario.Casilla?>, val anios: List<Diario.Anio>, val m: Monton?, val veces: Map<String, Int>,
                val gente: List<Persona>, val horas: DoubleArray, val dows: DoubleArray, val vuelta: Suelto?, val saltas: List<Pair<String, Int>>, val anual: Anuario?, val suenan: String, val vacio: Boolean) {
        val siempre: Boolean get() = clave.isEmpty()
    }
    var visto by mutableStateOf<Visto?>(null); private set

    private const val TODAS = 100
    /** Las que siguen en tu música, juntas y con su nombre. */
    private fun junta(tipo: String, clave: String, nombre: String, sub: String, ids: List<String>): Monton? = Montones.de(tipo, clave, nombre, sub, ids).takeIf { it.ids.isNotEmpty() }
    /** «Faros, Pulso y 6 más». */
    private fun titulos(m: Monton): String { val t = m.ids.take(2).map { Lib.byId(it)?.title ?: "" }; return if (m.ids.size > 2) t.joinToString(", ") + " y ${m.ids.size - 2} más" else t.joinToString(" y ") }
    /** Lo que sonó de [a] a [b], en su orden y sin repetir. */
    private fun sonaron(a: Long, b: Long): List<String> = Memoria.en(Rato(a, b, "")).filter { it.vale && !it.net }.map { it.id }.distinct()

    private fun calcula(que: String?): Visto {
        val ahora = System.currentTimeMillis(); val tz = Memoria.tz; val hoy = Meses.clave(ahora, tz); val segs = Memoria.segs(); val clave = que ?: Diario.deEntrada(segs, hoy); val siempre = clave.isEmpty()
        val todo = Memoria.stats(0); val c = if (siempre) todo else Memoria.delMes(clave)
        val van = c?.tracks ?: emptyList(); val veces = van.associate { it.id to it.plays }; val sec = van.associate { it.id to it.sec }
        // de cada artista, lo que has escuchado de él ese mes (una canción de dos cuenta para los dos, como en Música)
        val gente = Musica.artistas().filter { it.clave.isNotEmpty() }.map { m -> m to m.ids.sumOf { sec[it] ?: 0.0 } }.filter { it.second >= 30 }.sortedByDescending { it.second }; val tope = gente.firstOrNull()?.second ?: 1.0
        val racha = if (siempre || clave == hoy) Memoria.streakDays() else 0; val nombre = if (siempre) "" else Diario.nombre(clave, hoy)
        var nuevas = 0; var compara = ""; var casillas = emptyList<Diario.Casilla?>()
        if (!siempre) {
            val (a, b) = Meses.limites(clave, tz); nuevas = todo.all.count { it.first in a until b }
            casillas = Diario.casillas(clave, delMes(clave), ahora, tz)
            val antes = Meses.mas(clave, -1); val deAntes = if (clave == hoy) Diario.hasta(delMes(antes), antes, Calendar.getInstance(tz).also { it.timeInMillis = ahora }.get(Calendar.DAY_OF_MONTH), tz) else segs[antes] ?: 0.0
            compara = Diario.compara(c?.sec ?: 0.0, deAntes, Diario.nombre(antes, clave), clave == hoy)
        } else if (todo.n > 0) compara = "Desde el " + Recap.fmtDia(todo.first) + " de " + Meses.clave(todo.first, tz).substringBefore('-')
        val m = junta("mes", clave, if (siempre) "Lo que más has escuchado" else Cerebro.cap(Diario.entero(clave)), if (siempre) "De siempre, de más a menos." else "Lo que más escuchaste, de más a menos.", van.map { it.id }.filter { Lib.byId(it) != null }.take(TODAS))
        val vuelta = if (clave != hoy) null else Diario.vuelta(ahora, tz) { Memoria.segDia(it) }?.let { v -> junta("dia", "v" + v.dia, Recap.fmtDia(v.a) + " de " + Meses.clave(v.a, tz).substringBefore('-'), "Lo que sonó ese día, en su orden.", sonaron(v.a, v.b))?.let { Suelto(0, v.dice, titulos(it), it) } }
        val y = Recap.year(); val s = Recap.stats(y); val (an, tot) = Cerebro.analysedShare()
        return Visto(clave, hoy, Diario.tira(segs, hoy), nombre, c?.sec ?: 0.0, compara, if (c == null || c.sec < 60) "" else Diario.frase(c.tracks.size, c.artists.size, nuevas, c.days, racha, c.radioSec, c.sec), casillas, if (siempre) Diario.anios(segs, hoy) else emptyList(), m, veces,
            gente.take(12).map { (g, x) -> Persona(g, x, sqrt(x / tope).toFloat()) }, c?.hours ?: DoubleArray(24), c?.dows ?: DoubleArray(7), vuelta,
            if (siempre) todo.all.filter { it.skips >= 2 && Lib.byId(it.id) != null }.sortedByDescending { it.skips }.take(4).map { it.id to it.skips } else emptyList(),
            if (s.ok) Anuario(y, s.sec, s.months, Recap.stats(y - 1).ok) else null,
            if (an == 0) "" else if (an >= tot) "Ya sabe cómo suenan tus $tot canciones" else "Ya sabe cómo suenan $an de tus $tot canciones", todo.n == 0)
    }
    /** Lo de cada día de un mes, por el número del día. */
    private fun delMes(clave: String): Map<Long, Double> { val c = Calendar.getInstance(Memoria.tz); val (a, b) = Meses.limites(clave, Memoria.tz); return (Meses.dia(a, c) until Meses.dia(b, c)).associateWith { Memoria.segDia(it) } }

    /** Cuenta el mes elegido (aparte) y lo enseña. */
    suspend fun cuenta() { val q = elegido; val v = withContext(Dispatchers.Default) { try { calcula(q) } catch (e: RuntimeException) { Nativo.note("tú: $e"); null } }; if (v != null && q == elegido) visto = v }
    /** Lo de un día del mes que se ve. */
    suspend fun suelto(v: Visto, n: Int): Suelto? {
        val x = v.casillas.firstOrNull { it?.n == n } ?: return null; val titulo = Diario.delDia(x, v.clave)
        val m = if (x.sec < 60) null else withContext(Dispatchers.Default) { try { val (a, b) = Diario.limitesDia(v.clave, n, Memoria.tz); junta("dia", "${v.clave}-$n", titulo + " de " + Diario.nombre(v.clave, v.hoy), "Lo que sonó ese día, en su orden.", sonaron(a, b)) } catch (e: RuntimeException) { null } }
        return Suelto(n, titulo, if (x.sec < 60) "Sin música" else Discoteca.dura(x.sec) + if (m == null) "" else ", " + Discoteca.canciones(m.ids.size), m)
    }

    /** «Recordar lo que escucho», sí o no. */
    fun recuerda() {
        val on = !Memoria.on(); Prefs.set("memOn", on); mark(); Ver.bump(); val n = Nova.name()
        Nativo.toast(if (on) "$n vuelve a recordar lo que escuchas" else "$n deja de apuntar lo que escuchas. Lo que ya sabe se queda hasta que lo borres.", 3800)
    }
    /** «Borrar mi historial»: las escuchas y lo que cada canción sabía de ellas; las favoritas y las listas, igual. */
    fun olvida() { Memoria.forget(); Prefs.set("daily", null); mira(null); mark(); Inicio.mark(); Nativo.toast("Historial borrado. Tus favoritas y tus listas siguen igual.", 3600) }

    /** (pruebas) contar lo de este mes, entero */
    fun prueba() { calcula(null) }
    /** (pruebas) lo que se ve */
    fun natInfo(): JSONObject {
        val v = visto ?: return JSONObject().put("clave", "?"); fun t(l: List<String>) = JSONArray(l.map { Lib.byId(it)?.title ?: "" })
        return JSONObject().put("clave", v.clave).put("tira", JSONArray(v.tira.map { it.clave })).put("nombre", v.nombre).put("sec", v.sec).put("compara", v.compara).put("frase", v.frase).put("dias", v.casillas.count { it != null && it.nivel > 0 }).put("temas", t((v.m?.ids ?: emptyList()).take(5)))
            .put("gente", JSONArray(v.gente.map { it.m.nombre })).put("vuelta", v.vuelta?.titulo ?: "").put("deVuelta", t(v.vuelta?.m?.ids ?: emptyList())).put("dia", dia).put("anual", v.anual?.y ?: 0).put("saltas", t(v.saltas.map { it.first })).put("vacio", v.vacio)
    }
}
