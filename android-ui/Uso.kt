package __PACKAGE__

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * 6.2 beta 6 · «Tu forma de usarla» (la tanda C de la fase 6): el orden de las pestañas y cuáles se ven, qué hacen los
 * gestos, el tamaño de los controles, qué información se ve y cuánto se mueve todo (ninguna, suaves, normales o
 * intensas, con partículas y ondas en el fondo). Lo que viene puesto es lo de siempre.
 */
internal object Uso {
    // (se leen una vez de los ajustes: lo de la barra se vuelve a dibujar muchas veces por segundo; «ver» hace que se
    //  vuelva a dibujar lo que los usa al cambiarlos)
    private var ver by mutableIntStateOf(0)
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun s(k: String, d: String): String { ver; return cache[k] ?: Prefs.str(k, d).also { if (Store.ready) cache[k] = it } }
    private fun put(k: String, v: String) { Prefs.set(k, v); cache[k] = v; ver++; Ver.bump() }

    // ---------------------------------------------------------------- las pestañas
    fun tabOrder(): List<String> {
        val ids = TABS.map { it.id }
        val o = s("tabOrder", "").split(',').filter { it in ids }.distinct()
        return o + ids.filter { it !in o }
    }
    /** Las que no se ven («Ahora» se ve siempre: es la de entrada, y la de la rueda de Ajustes). */
    fun tabHidden(): Set<String> = s("tabHide", "").split(',').filter { it.isNotEmpty() && it != "inicio" }.toSet()
    fun tabs(): List<Pestana> { val h = tabHidden(); return tabOrder().filter { it !in h }.mapNotNull { id -> TABS.find { it.id == id } } }
    fun moveTab(id: String, d: Int) {
        val o = tabOrder().toMutableList(); val i = o.indexOf(id); val j = i + d
        if (i < 0 || j !in o.indices) return
        o[i] = o[j]; o[j] = id; put("tabOrder", o.joinToString(",")); Toque.tick()
    }
    fun showTab(id: String, on: Boolean) {
        if (id == "inicio") return
        val h = tabHidden().toMutableSet(); if (on) h.remove(id) else h.add(id)
        put("tabHide", tabOrder().filter { it in h }.joinToString(","))
    }

    // ---------------------------------------------------------------- los gestos
    /** Deslizar la canción a los lados (en la barra y en la portada grande): «cambiar» de canción o «nada». */
    val lados: String get() = s("gLados", "cambiar")
    /** Dos toques en la portada grande: «megusta», «pausa» o «nada». */
    val doble: String get() = s("gDoble", "megusta")
    /** Subir la barra con el dedo: «abrir» el reproductor o «nada». */
    val arriba: String get() = s("gArriba", "abrir")
    /** Bajar el reproductor con el dedo: «cerrar» o «nada» (se cierra con «Cerrar»). */
    val abajo: String get() = s("gAbajo", "cerrar")
    val GESTOS = mapOf(
        "gLados" to listOf("cambiar" to "Cambiar de canción", "nada" to "Nada"),
        "gDoble" to listOf("megusta" to "Me gusta", "pausa" to "Pausa", "nada" to "Nada"),
        "gArriba" to listOf("abrir" to "Abre el reproductor", "nada" to "Nada"),
        "gAbajo" to listOf("cerrar" to "Lo cierra", "nada" to "Nada"))
    fun setGesto(k: String, v: String) { val ok = GESTOS[k] ?: return; if (ok.none { it.first == v }) return; put(k, v) }

    // ---------------------------------------------------------------- el tamaño de los controles
    val big: Boolean get() = s("ctrlSize", "normal") == "grande"
    fun setBig(on: Boolean) { put("ctrlSize", if (on) "grande" else "normal"); Nativo.haptic(longArrayOf(0, 6)) }
    /** Lo de [n] si los controles son los normales, y algo más si son grandes. */
    fun sz(n: Float, k: Float = 1.25f): Float = if (big) n * k else n

    // ---------------------------------------------------------------- en horizontal y en tablet
    /** 6.2 beta 7 · Dos columnas (lo que viene puesto: la pantalla a la izquierda y el reproductor a la derecha) o una,
     *  como en vertical. */
    val dosCol: Boolean get() = s("columnas", "dos") != "una"
    fun setDosCol(on: Boolean) { put("columnas", if (on) "dos" else "una"); Nativo.ui?.relayout() }

    // ---------------------------------------------------------------- lo que se ve
    /** «time» (los tiempos de la barra), «qual» (la calidad), «src» (de dónde viene) y «next» (la siguiente canción). */
    val INFO = listOf("time" to "El tiempo", "qual" to "La calidad", "src" to "De dónde viene", "next" to "La siguiente, en la barra")
    fun info(k: String): Boolean = s("info_$k", if (k == "next") "0" else "1") == "1"
    fun setInfo(k: String, on: Boolean) { if (INFO.none { it.first == k }) return; put("info_$k", if (on) "1" else "0") }
    /** La que va después de la que suena (la de la cola), si hay. */
    fun nextTrack(): Track? = Player.queue.getOrNull(Player.qi + 1)?.let { Lib.byId(it) }

    // ---------------------------------------------------------------- cuánto se mueve
    /** «lite» (ninguna: lo de «ligeras» de antes), «soft» (suaves), «full» (normales, lo de siempre) o «intense». */
    val ANIM = listOf("lite" to "Ninguna", "soft" to "Suaves", "full" to "Normales", "intense" to "Intensas")
    fun anim(): String = Prefs.str("anim", "full").let { v -> if (ANIM.any { it.first == v }) v else "full" }
    /** Suaves: lo que tocas y la canción al cambiar se mueven, pero nada late con la música y el fondo está quieto. */
    fun soft(): Boolean = anim() == "soft"
    /** Intensas: además, partículas y ondas en el fondo que se mueven con la música, y las luces laten más. */
    val intense: Boolean get() = s("anim", "full") == "intense" && !Nativo.reduceMotion()
    fun setAnim(v: String) {
        if (ANIM.none { it.first == v }) return
        cache["anim"] = v; Ajustes.set("anim", v); ver++; Nativo.bgSync()
    }

    // ---------------------------------------------------------------- para las pruebas y el diagnóstico
    fun info(): JSONObject = JSONObject().put("tabs", JSONArray(tabs().map { it.id })).put("order", JSONArray(tabOrder())).put("lados", lados).put("doble", doble)
        .put("arriba", arriba).put("abajo", abajo).put("big", big).put("anim", anim()).put("intense", intense).put("columnas", dosCol)
        .put("quitadas", Escala.quitadas()).put("animSys", Escala.siempre).put("escala", Escala.scaleFactor.toDouble()).put("escalaPropia", Escala.visto ?: JSONObject.NULL)
        .put("info", JSONObject().apply { for ((k, _) in INFO) put(k, info(k)) })
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "usoTabs" -> {
                val a = o.optJSONArray("order"); if (a != null) { cache.remove("tabOrder"); put("tabOrder", (0 until a.length()).map { a.optString(it) }.joinToString(",")) }
                val h = o.optJSONArray("hide"); if (h != null) put("tabHide", (0 until h.length()).map { h.optString(it) }.filter { it != "inicio" }.joinToString(","))
            }
            "usoGesto" -> setGesto(o.optString("k"), o.optString("v"))
            "usoTamano" -> setBig(o.optString("v") == "grande")
            "usoInfo" -> setInfo(o.optString("k"), o.optBoolean("on"))
            "usoAnim" -> setAnim(o.optString("v"))
            "usoColumnas" -> setDosCol(o.optString("v") != "una")
            else -> return false
        }
        return true
    }
}

