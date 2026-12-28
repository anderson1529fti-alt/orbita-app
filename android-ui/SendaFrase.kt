package __PACKAGE__

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max

/**
 * 9.0 beta 6 · La curva, dicha con palabras: «tres horas de menos a más», «que empiece tranquila y acabe a tope», «de fiesta a relax hasta las
 * dos»… (sin nada de Android; se prueba con Senda.kt). [curva]: la que se ha entendido (null: solo se quiere dibujar). [seg]: cuánto tiene que
 * durar, si se ha dicho. [abre]: se quiere dibujar a mano.
 */
internal class Trazado(val curva: FloatArray?, val seg: Double?, val abre: Boolean)

private val ABRE = Regex("^(?:quiero |vamos a |me gustaria |dejame |puedo |abre )?(?:dibuja(?:r|me|mos)?|traza(?:r|me)?|pinta(?:r|me)?) (?:una |la |mi |tu |el |un )?(?:noche|tarde|manana|fiesta|curva|sesion)(?: |$)")
// Lo movido que es cada palabra…
private val COMO = listOf(Regex("dormir|sueno|nana") to .08f, Regex("relax|relajad[oa]s?|chill|calma|calmad[oa]s?") to .14f, Regex("tranquil[oa]s?|tranquilit[oa]s?|suaves?|suavecit[oa]s?|floj[oa]s?|flojit[oa]s?|lent[oa]s?|bajit[oa]s?|abajo") to .2f,
    Regex("animad[oa]s?|movid[oa]s?|alegres?|rapid[oa]s?") to .8f, Regex("fiesta|marcha|bailar|bailables?") to .9f, Regex("(?:a )?tope|caner[oa]s?|cana|fuertes?|intens[oa]s?|arriba|al maximo") to .95f)
private val NIVEL = COMO.joinToString("|") { it.first.pattern }
// …y hacia dónde va
private val PIEZA = Regex("\\b(?:($NIVEL)|(sub(?:a|an|e|en|iendo|ir)|a mas)|(baj(?:e|en|a|an|ando|ar)|a menos))\\b( un poc[oa]| un poquit[oa]| algo)?")
private val HASTA = Regex("^(?: poco a poco)? (?:a|al|hasta)(?: lo mas| el| estar| ponerse)? ?$")
/** Cuándo se está hablando de una curva, y no del volumen ni de una canción. */
private val DESDE = Regex("cada vez mas |\\b(?:vaya|vayan|va|fuera|fuese) (?:subiendo|bajando|a mas|a menos|de )|\\bque (?:empiece|empieza|comience|comienza|arranque|suban?|bajen?|vaya)\\b|^(?:empieza|empezando|empezar|comienza|arranca)\\b|\\bde (?:lo mas |algo |muy )?(?:$NIVEL) a (?:lo mas |algo |muy )?(?:$NIVEL)\\b")
private val OLAS = Regex("(?:en|con|haciendo|como) olas\\b|subidas y bajadas|\\bsub[ae] y baj[ea]\\b(?! (?:un|el|la|al)\\b)")
private val DOS = Regex("\\b(?:dos|2) (?:picos|subidas|subidones|momentos fuertes)\\b")

/** [q]: lo que se ha pedido, en minúsculas y sin acentos. [ahora]: la hora que es (21,5: las nueve y media). Null: no va de esto. */
internal fun Senda.deFrase(q: String, ahora: Double): Trazado? {
    if ("volumen" in q) return null
    val seg = cuanto(q, ahora); if (ABRE.containsMatchIn(q)) return Trazado(curvaDe(q, seg != null), seg, true)
    return curvaDe(q, seg != null)?.let { Trazado(it, seg, false) }
}

private fun curvaDe(q: String, conHoras: Boolean): FloatArray? {
    fun hecha(id: String) = Senda.FORMAS.first { it.id == id }.curva
    if (DOS.containsMatchIn(q)) return hecha("dos"); if (OLAS.containsMatchIn(q)) return hecha("ola")
    if ("de menos a mas" in q) return une(listOf(.14f, .94f)); if ("de mas a menos" in q) return une(listOf(.92f, .1f))
    val de = DESDE.find(q) ?: return null; val t = q.substring(de.range.first); val l = PIEZA.findAll(t).toList(); val p = ArrayList<Float>(); var pasos = 0
    for ((k, x) in l.withIndex()) {
        val n = x.groupValues[1]; if (n.isNotEmpty()) { p.add(COMO.first { it.first.matches(n) }.second); continue }
        // («sube a tope»: lo que cuenta es dónde acaba)
        val z = l.getOrNull(k + 1); if (z != null && z.groupValues[1].isNotEmpty() && HASTA.matches(t.substring(x.range.last + 1, z.range.first).let { if (z.value.startsWith("a ")) "$it a " .replace("  ", " ") else it })) { if (p.isEmpty()) p.add(if (x.groupValues[2].isNotEmpty()) .14f else .9f); continue }
        val sube = x.groupValues[2].isNotEmpty(); val poco = x.groupValues[4].isNotEmpty(); if (p.isEmpty()) p.add(if (sube) .14f else if ("dormir" in q) .5f else .9f); val u = p.last(); pasos++
        p.add(if (sube) (if (poco) u + .35f else max(.92f, u + .04f)).coerceAtMost(.98f) else (if (poco) u - .4f else if (u < .25f) .05f else .12f).coerceAtLeast(.05f))
    }
    if (p.size == 1 && "cada vez mas" in t) p.add(0, if (p[0] > .5f) .14f else .88f)
    // («que suba» a secas puede ser cualquier cosa: hace falta que se note que es poco a poco)
    if (Regex("que (?:sub|baj).*").matches(de.value) && pasos == 1 && l.size == 1 && !conHoras && "poco a poco" !in q) return null
    return if (p.size < 2 || p.max() - p.min() < .3f) null else une(p)
}
/** Una curva que pasa por esas alturas, repartidas de principio a fin. */
private fun une(p: List<Float>): FloatArray = FloatArray(Senda.PUNTOS) { i -> val x = i / (Senda.PUNTOS - 1f) * (p.size - 1); val k = x.toInt().coerceAtMost(p.size - 2); p[k] + (p[k + 1] - p[k]) * (.5f - .5f * cos((x - k) * PI.toFloat())) }

private val NUMEROS = "una dos tres cuatro cinco seis siete ocho nueve diez once doce".split(' ')
private val LAS = Regex("\\bhasta las? (\\d{1,2}|${NUMEROS.joinToString("|")})(?: y (media|cuarto|\\d{1,2})| menos (cuarto)| (\\d{2}))?(?: (?:de|por) la (manana|madrugada|tarde|noche))?\\b")
/** Los segundos que se piden: «tres horas», «hora y media», «toda la noche» o «hasta las dos». */
private fun cuanto(q: String, ahora: Double): Double? {
    LAS.find(q)?.let { m ->
        val g = m.groupValues; val h = g[1].toIntOrNull() ?: (NUMEROS.indexOf(g[1]) + 1); val y = if (g[2] == "media") 30 else if (g[2] == "cuarto") 15 else if (g[3].isNotEmpty()) -15 else (g[2] + g[4]).toIntOrNull() ?: 0; if (h > 24 || y > 59) return null
        val rato = g[5]; val x = h % 24 + y / 60.0
        val son = when { h > 12 || h == 0 -> listOf(x); rato == "manana" || rato == "madrugada" -> listOf(h % 12 + y / 60.0); rato == "tarde" || rato == "noche" && h in 7..11 -> listOf(h % 12 + 12 + y / 60.0); rato == "noche" -> listOf(h % 12 + y / 60.0); else -> listOf(h % 12 + y / 60.0, h % 12 + 12 + y / 60.0) }
        return son.map { ((it - ahora) % 24 + 24) % 24 }.filter { it in .33..10.0 }.minOrNull()?.let { it * 3600 }
    }
    if (Regex("\\btoda la noche\\b").containsMatchIn(q)) return 6 * 3600.0
    return Pedido.cuanto(q, 600).minutos?.let { it * 60.0 }
}
