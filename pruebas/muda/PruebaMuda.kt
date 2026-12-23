// 9.0 · Prueba en el ordenador del cambio de colores (Ola, en Cuentas.kt): qué cambia de un aspecto a otro, cómo se pasa según tus
// animaciones, y que la ola de luz empiece donde tocas, llegue a todas las esquinas y acabe sin dejar rastro.
// Uso: pruebas/muda/muda.sh
package prueba

import kotlin.math.abs
import kotlin.math.hypot

private var fallos = 0; private var van = 0
private fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
private fun es(que: String, sale: Any?, esperado: Any?) = mira(que, sale == esperado, "sale $sale, tocaba $esperado")

fun main() {
    val a = UiLook(h = 276f, s = .9f, titles = "orbita")

    // ---- qué cambia
    es("el mismo aspecto, hecho otra vez, es igual", a, UiLook(h = 276f, s = .9f, titles = "orbita"))
    es("nada nuevo", Ola.clase(a, a.copy()), Cambio.NADA)
    es("tres grados de color no se notan", Ola.clase(a, a.copy(h = 279f)), Cambio.YA)
    es("otro color", Ola.clase(a, a.copy(h = 200f)), Cambio.OLA)
    es("de 350 a 10 grados son 20, no 340", Ola.aparte(350f, 10f), 20f)
    es("de 358 a 1 grado no se nota", Ola.clase(a.copy(h = 358f), a.copy(h = 1f)), Cambio.YA)
    es("en gris da igual el tono", Ola.clase(a.copy(s = 0f), a.copy(s = .02f, h = 90f)), Cambio.YA)
    es("más o menos color", Ola.clase(a, a.copy(s = .4f)), Cambio.OLA)
    es("otro segundo color", Ola.clase(a, a.copy(d2 = 90f)), Cambio.OLA)
    es("los fondos teñidos", Ola.clase(a, a.copy(nh = 276f)), Cambio.OLA)
    es("más o menos teñidos", Ola.clase(a.copy(nh = 276f, ns = 0f), a.copy(nh = 276f, ns = 1f)), Cambio.OLA)
    es("de noche a día", Ola.clase(a, a.copy(light = true)), Cambio.OLA)
    es("negro puro", Ola.clase(a, a.copy(black = true, amoled = true)), Cambio.OLA)
    es("solo el fondo negro", Ola.clase(a, a.copy(black = true)), Cambio.OLA)
    es("las esquinas", Ola.clase(a, a.copy(round = .18f)), Cambio.SUAVE)
    es("el tamaño de la letra", Ola.clase(a, a.copy(tk = 1.1f)), Cambio.SUAVE)
    es("la letra de los títulos", Ola.clase(a, a.copy(titles = "retro")), Cambio.SUAVE)
    es("los recuadros de cristal", Ola.clase(a, a.copy(glass = true)), Cambio.SUAVE)
    es("un punto más de brillo", Ola.clase(a, a.copy(glowK = 1.05f)), Cambio.YA)
    es("el brillo de golpe", Ola.clase(a, a.copy(glowK = 0f)), Cambio.SUAVE)
    es("un tema entero manda el color", Ola.clase(a, a.copy(h = 30f, round = .55f, titles = "limpia")), Cambio.OLA)

    // ---- cómo se pasa
    fun como(c: Cambio, nivel: Int = 2, dedo: Boolean = false, seVe: Boolean = true) = Ola.como(c, nivel, dedo, seVe)
    es("normales: con la ola", como(Cambio.OLA), Cambio.OLA); es("intensas: con la ola", como(Cambio.OLA, 3), Cambio.OLA)
    es("suaves: se funde, sin moverse", como(Cambio.OLA, 1), Cambio.SUAVE); es("sin animaciones: ya está", como(Cambio.OLA, 0), Cambio.YA)
    es("la forma, fundida", como(Cambio.SUAVE), Cambio.SUAVE); es("la forma, sin animaciones", como(Cambio.SUAVE, 0), Cambio.YA)
    es("con el dedo puesto va con él", como(Cambio.OLA, dedo = true), Cambio.YA); es("si no se ve, sin gastar", como(Cambio.OLA, seVe = false), Cambio.YA)
    es("sin nada nuevo no se hace nada", como(Cambio.NADA, dedo = true, seVe = false), Cambio.NADA)

    // ---- la ola
    val W = 1080f; val H = 2340f; val d = 2.75f
    mira("desde una esquina llega a la contraria", abs(Ola.alcance(0f, 0f, W, H) - hypot(W, H)) < .01f, Ola.alcance(0f, 0f, W, H))
    mira("desde el centro, la mitad", abs(Ola.alcance(W / 2, H / 2, W, H) - hypot(W, H) / 2) < .01f)
    mira("desde abajo a la derecha, hasta arriba a la izquierda", abs(Ola.alcance(1000f, 2300f, W, H) - hypot(1000f, 2300f)) < .01f)
    var antes = -1f; var salto = 0f; var sube = true; var tMedio = 0f; val n = 80
    for (i in 0..n) { val k = Ola.avance(i / n.toFloat()); if (k < antes) sube = false; if (i > 0) salto = maxOf(salto, k - antes); antes = k; if (k < .5f) tMedio = i / n.toFloat() }
    mira("empieza cerrada", Ola.avance(0f) == 0f, Ola.avance(0f)); mira("acaba abierta del todo", Ola.avance(1f) == 1f, Ola.avance(1f)); mira("nunca vuelve atrás", sube)
    mira("ni un tirón: menos del 4 % de la pantalla en cada fotograma", salto < .04f, salto); mira("se la ve crecer: a la mitad, entre un cuarto y la mitad del tiempo", tMedio in .25f..(.5f), tMedio)
    mira("fuera de tiempo se queda en su sitio", Ola.avance(-1f) == 0f && Ola.avance(9f) == 1f)
    mira("la luz empieza viva", Ola.luz(0f) > .8f, Ola.luz(0f)); mira("y se apaga al llegar", Ola.luz(1f) == 0f, Ola.luz(1f))
    mira("la luz siempre entre nada y todo, y solo baja", (0..100).all { val x = Ola.luz(it / 100f); x in 0f..1f && x >= Ola.luz((it + 1) / 100f) })
    val q = FloatArray(Ola.PARADAS)
    var orden = true; var dentro = true; var fuera = true; var mal = ""
    for (i in 0..300) { val r = i * 10f; val R = Ola.borde(r, d, q); if (R <= r) { fuera = false; mal = "r $r → $R" }; for (j in q.indices) { if (q[j] !in 0f..1f || q[j].isNaN()) { dentro = false; mal = "r $r: ${q.toList()}" }; if (j > 0 && q[j] < q[j - 1]) { orden = false; mal = "r $r: ${q.toList()}" } } }
    mira("el borde siempre un poco más grande que la ola", fuera, mal); mira("sus colores siempre en orden", orden, mal); mira("y dentro del degradado", dentro, mal)
    mira("de colores, tantos como paradas", Ola.colores(0xFF8040FF.toInt(), 0xFF40C0FF.toInt(), 1f, false).size == Ola.PARADAS)
    mira("sin luz, el borde no se ve", Ola.colores(0xFF8040FF.toInt(), 0xFF40C0FF.toInt(), 0f, false).all { it ushr 24 == 0 })
    val vivos = Ola.colores(0xFF8040FF.toInt(), 0xFF40C0FF.toInt(), 1f, false); mira("sus dos orillas, sin corte", vivos.first() ushr 24 == 0 && vivos.last() ushr 24 == 0, vivos.map { it ushr 24 })
    mira("tocando dura menos que al cambiar de canción", Ola.dura(Cambio.OLA, 2, false) < Ola.dura(Cambio.OLA, 2, true)); mira("ninguna pasa de un segundo", listOf(1, 2, 3).all { l -> listOf(true, false).all { c -> Ola.dura(Cambio.OLA, l, c) <= 1000 && Ola.dura(Cambio.SUAVE, l, c) in 1..400 } })

    println("$van pruebas, $fallos mal"); if (fallos > 0) kotlin.system.exitProcess(1)
}
