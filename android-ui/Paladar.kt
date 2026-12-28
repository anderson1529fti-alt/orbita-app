package __PACKAGE__

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 9.0 beta 6 · «¿Qué tal este cambio?»: lo que has dicho de un cambio de una canción ([a]) a otra ([b]). [clase]: cómo fue (como Mezcla.Fade.style; 9, en
 * seco); [dur]: los segundos que se oyeron las dos; [aire]: qué música era (Mezcla.Aire); [rasgos]: lo que casaban en ritmo, tono, sonido y género (de 0 a 1;
 * NaN, no se sabe); [porque]: qué falló. (Sin nada de Android: se prueba en pruebas/mezcla/paladar.sh.)
 */
internal class Voto(val ts: Long, val a: String, val b: String, val clase: Int, val dur: Double, val aire: Int, val rasgos: FloatArray, val gusta: Boolean, val porque: Int = 0) {
    val clave: String get() = ts.toString().padStart(13, '0')
    fun guarda(): String = Json.str(linkedMapOf("a" to a, "b" to b, "c" to clase, "d" to Json.fixed(dur, 1), "m" to aire, "r" to rasgos.map { if (it.isNaN()) -1 else Math.round(it * 100) }, "g" to gusta, "p" to porque))
    companion object {
        const val BRUSCO = 1; const val PEGAN = 2; const val VOCES = 3; const val LARGO = 4
        fun lee(k: String, v: String): Voto? {
            val ts = k.toLongOrNull() ?: return null; val m = Json.obj(Json.parseOr(v, null)) ?: return null; val a = Json.s(m["a"]); val b = Json.s(m["b"]); val c = Json.l(m["c"]).toInt(); val r = Json.list(m["r"])
            if (a.isEmpty() || b.isEmpty() || c !in 0..9) return null
            return Voto(ts, a, b, c, Json.d(m["d"]), Json.l(m["m"]).toInt().coerceIn(0, 5), FloatArray(4) { i -> Json.d(r?.getOrNull(i) ?: -1).let { if (it < 0) Float.NaN else (it / 100).toFloat() } }, Json.b(m["g"]), Json.l(m["p"]).toInt().coerceIn(0, LARGO))
        }

        // ---- con palabras: «ese cambio ha sonado fatal», «esas dos no pegan»
        private const val UNO = "(?:cambio|transicion|empalme)"
        private val DE_ESTO = Regex("\\b(?:que|buen|buena|mal|mala|gran|ese|esa|este|esta|el|la|ultimo|ultima) $UNO\\b(?! de\\b)|\\bhas (?:juntado|unido|mezclado|pegado|empalmado|pasado de)\\b")
        private val DOS = Regex("\\b(?:esas|estas|esos|estos) dos\\b"); private val NO_PEGAN = Regex("\\bno (?:me )?(?:pega|casa|combina)(?:n|ban|ba)?\\b|\\bno (?:las |los )?(?:vuelvas a )?junt(?:es|ar|arlas)\\b")
        private val NO_MAL = Regex("\\bno (?:esta|estuvo|ha estado|ha sonado|ha quedado|suena) (?:nada )?mal\\b")
        private val MAL = Regex("\\bno (?:me|nos) (?:ha |han )?(?:gust|convenc|mol)|\\b(?:mal|fatal|fe[oa]|rar[oa]|horrible|horroros[oa]|mal[oa]|asco|chung[oa]|cutre|desastre)\\b|brusc|de golpe|cortad[oa]|\\bse (?:pisan|pisaban|han pisado)\\b|\\blarg(?:o|a|uisim[oa])\\b|\\betern[oa]\\b")
        private val BIEN = Regex("\\b(?:me|nos) (?:ha |han )?(?:gust|encant|mol|flip)|\\b(?:buen|buena|buenisim[oa]|bien|genial|guap[oa]|brutal|perfect[oa]|precios[oa]|increible|chul[oa]|gran)\\b")
        /** Lo que se ha dicho en [q] (en minúsculas y sin acentos) del último cambio: si gusta y, si no, por qué. Null: no va de esto. */
        fun deFrase(q: String): Pair<Boolean, Int>? {
            if (DOS.containsMatchIn(q) && NO_PEGAN.containsMatchIn(q)) return false to PEGAN
            if (!DE_ESTO.containsMatchIn(q)) return null
            if (NO_MAL.containsMatchIn(q)) return true to 0
            if (NO_PEGAN.containsMatchIn(q)) return false to PEGAN
            if (MAL.containsMatchIn(q)) return false to (if (Regex("brusc|de golpe|cortad").containsMatchIn(q)) BRUSCO else if (Regex("\\bvo(?:z|ces)\\b|\\bpisa").containsMatchIn(q)) VOCES else if (Regex("\\blarg|\\betern").containsMatchIn(q)) LARGO else 0)
            return if (BIEN.containsMatchIn(q)) true to 0 else null
        }
    }
}

/**
 * Lo que sale de todos tus votos: cuánto te gusta cada manera de cambiar, lo que quieres que duren, qué te importa de que dos canciones casen y qué parejas
 * te han gustado (o no). Un voto solo mueve un poco; varios iguales, mucho; y los de hace medio año pesan la mitad. Lo usan los cambios del reproductor y las
 * mezclas de DJ. Sin votos, todo queda exactamente como de serie.
 */
internal class Paladar(votos: List<Voto>, ahora: Long) : Mezcla.Tuyo {
    val cuantos = votos.size
    private val v = votos.sortedBy { it.ts }; private val peso = DoubleArray(v.size) { .5.pow(max(0L, ahora - v[it].ts) / (180 * 86_400_000.0)) }
    private inline fun suma(de: (Voto) -> Double): Double { var s = 0.0; for (i in v.indices) s += peso[i] * de(v[i]); return s }

    // ---- las maneras de cambiar
    private val trucos = Array(7) { m -> DoubleArray(10) { c -> cuanto(c, m - 1) } }
    private fun cuanto(clase: Int, aire: Int): Double {
        fun cerca(x: Voto) = if (aire < 0 || x.aire == aire) 1.0 else .3
        val si = suma { if (it.clase == clase && it.gusta) cerca(it) else 0.0 }; val no = suma { if (it.gusta) 0.0 else if (it.clase == clase) cerca(it) * culpa(it) else if (it.porque == Voto.BRUSCO && clase in DUROS && it.clase in DUROS) .3 * cerca(it) else 0.0 }
        val g = (si - no) / (si + no + 2); return if (g <= NUNCA) 0.0 else exp(g * (if (g < 0) 3.0 else 1.3))
    }
    /** (con la música que sea: −1) */
    override fun truco(clase: Int, aire: Int): Double = trucos.getOrNull(aire + 1)?.getOrNull(clase) ?: 1.0

    // ---- cómo son
    override val largo = 2.0.pow((.35 * suma { if (it.porque == Voto.BRUSCO && it.clase <= 2) 1.0 else 0.0 } - .5 * suma { if (it.porque == Voto.LARGO) 1.0 else 0.0 }).coerceIn(-1.2, .8))
    override val pisa = max(.08, .5 * .5.pow(suma { if (it.porque == Voto.VOCES) 1.0 else 0.0 }))
    override val tono = min(.85, .35 + .17 * suma { if (it.porque == Voto.PEGAN && it.clase == 2 && it.rasgos[1] < .84f) 1.0 else 0.0 })

    // ---- cuáles pegan
    /** Cuánto más cuenta que la siguiente case con la que suena. */
    override val exige = min(1.6, 1 + .12 * suma { if (it.porque == Voto.PEGAN) 1.0 else 0.0 })
    private val parejas = HashMap<String, HashMap<String, Double>>().also { m ->
        fun pon(a: String, b: String, x: Double) { m.getOrPut(a) { HashMap() }[b] = x }
        for (x in v) { val q = if (x.gusta) 1.0 else if (x.porque == Voto.PEGAN) -1.0 else -.3; if (q == -1.0 && (m[x.b]?.get(x.a) ?: 0.0) <= 0) pon(x.b, x.a, -.5); pon(x.a, x.b, q) }
    }
    override fun pareja(a: String, b: String): Double = parejas[a]?.get(b) ?: 0.0
    /**
     * Lo que cuenta cada cosa para que dos casen: si las que no pegan son las que no casan en algo, eso pesa más; si justo esas te gustan, menos. (Lo que
     * falla en una cualquiera, [NORMAL], es de lo que se parte.)
     */
    override val pesos: DoubleArray = DoubleArray(4) { f ->
        var no = 0.0; var ns = 0.0; var si = 1.5 * NORMAL; var ss = 1.5
        for (i in v.indices) { val r = v[i].rasgos[f]; if (r.isNaN()) continue; val falla = 1.0 - r; if (v[i].gusta) { si += peso[i] * falla; ss += peso[i] } else { val w = peso[i] * (if (v[i].porque == Voto.PEGAN) 1.0 else if (v[i].porque == 0) .3 else 0.0); no += w * falla; ns += w } }
        val nos = (no + 1.5 * NORMAL) / (ns + 1.5); (1 + 1.5 * (nos - si / ss)).coerceIn(.5, 2.0)
    }.let { p -> val z = BASE.sum() / BASE.indices.sumOf { BASE[it] * p[it] }; DoubleArray(4) { p[it] * z } }

    /** Lo aprendido, para contarlo en Ajustes: «Más: DJ y Eco», «Nunca: Rebobinar», «Más cortos»… */
    fun dice(): List<String> {
        fun son(q: (Double) -> Boolean) = Mezcla.MIX_ORDER.filter { id -> val c = ESTILOS.indexOf(id); c >= 0 && q(truco(c, -1)) }.map { Mezcla.MIX_STYLES[it]!!.first }
        fun une(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()
        val o = ArrayList<String>(); son { it > 1.25 }.let { if (it.isNotEmpty()) o.add("Más: " + une(it)) }; son { it > 0 && it < .6 }.let { if (it.isNotEmpty()) o.add("Menos: " + une(it)) }; son { it == 0.0 }.let { if (it.isNotEmpty()) o.add("Nunca: " + une(it)) }
        if (largo < .8) o.add("Más cortos") else if (largo > 1.2) o.add("Más largos"); if (pisa < .3) o.add("Sin que se pisen las voces"); if (exige > 1.1) o.add("Que las dos peguen más"); return o
    }

    companion object {
        /** Cómo se llama en Ajustes cada manera de cambiar (Mezcla.Fade.style; 9, en seco). */
        val ESTILOS = listOf("suave", "filtro", "dj", "eco", "golpes", "subida", "rodillo", "freno", "rebobina", "corte")
        /** Las que se hacen de golpe. */
        private val DUROS = 4..9
        /** Lo que tiene de culpa la manera de cambiar, según lo que falló: si no pegaban, se pisaban las voces o fue muy largo, ninguna; y uno de los que van poco a poco, si fue brusco, es que fue corto. */
        private fun culpa(v: Voto) = when (v.porque) { 0 -> 1.0; Voto.BRUSCO -> if (v.clase in DUROS) 1.5 else .2; else -> 0.0 }
        private const val NUNCA = -.72; private const val NORMAL = .4
        val BASE: DoubleArray get() = Mezcla.PESOS
        /**
         * ¿Toca preguntar por este cambio? [votos]: los que hay; [desde]: los cambios oídos desde la última vez que preguntó (con este); [calladas]: las veces
         * seguidas que se ha quedado sin respuesta; [nuevo]: de esta manera de cambiar aún no has dicho nada.
         */
        fun pregunta(votos: Int, desde: Int, calladas: Int, nuevo: Boolean): Boolean = desde >= ((if (votos < 6) 2 else if (votos < 20) 4 else 8) - (if (nuevo) 1 else 0)) * (1 + min(calladas, 6))
    }
}
