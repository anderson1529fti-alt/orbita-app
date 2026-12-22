package __PACKAGE__

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * 8.4 beta 16 · Lo que sabe hacer Nova: 33 pasos de baile, 27 gestos y 25 caras. Aquí solo se dice la postura de cada
 * momento; los muelles de [MascotaNucleo] la vuelven carne (o gelatina). Los ángulos van en radianes y las medidas, en
 * radios de su cuerpo; el suelo queda a -1.6.
 */

/** Los pasos de baile. [brio]: 0 tranquilo, 1 normal, 2 a tope (se eligen según lo fuerte que va la canción). */
internal enum class Paso(val brio: Int) {
    REBOTE(1), LADO(1), MANOS(2), PUNO(2), PERREO(1), BAJO(2), VUELTA(1), SALTOS(2), CABEZAZOS(2), GUITARRA(2), OLA(1), ROBOT(1), DISCO(1), TWIST(1), PALMAS(1),
    VAIVEN(0), ABRAZO(0), MECHERO(0), SALSA(1), CUMBIA(1), CABECEO(0), HOMBROS(1), DJ(1), FLOTA(0), MOLINO(2), CORRE(2), FLAMENCO(1), BACHATA(0), DIRECTOR(0),
    CORAZON(1), ZAPATEO(1), CHASQUIDO(0), CONGA(1)
}

/** Los gestos: lo que duran (segundos) y si son bruscos (con «movimientos suaves» no se hacen). */
internal enum class Gesto(val dura: Float, val brusco: Boolean = false) {
    NADA(0f), MIMOS(1.9f), CORAZON(2.6f), BESO(1.7f), HOMBROS(1.5f), SACUDE(.75f, true), ESCUCHA(1.9f), VAMOS(1.35f, true), FRENA(1.0f), CELEBRA(3.1f, true), NIEGA(1.5f),
    BUSCA(2.4f), SALUDA(2.4f), BOSTEZA(2.8f), ESTIRA(2.5f), GIRA(1.35f, true), MAREA(3f), COSQUILLAS(1.6f, true), SALTA(1.05f, true), ASIENTE(1.2f), PALMAS(1.7f), TIMIDA(2.2f),
    RASCA(1.9f), LADOS(2.6f), PASITO(2.5f), BURBUJA(2.0f), PERSIGUE(2.8f), ALUCINA(1.8f)
}

/** Las caras: los ojos de dibujo que llevan (1 corazón, 2 estrella, 3 > <, 4 espiral, 5 equis) y si cantan con la voz de la canción. */
internal enum class Cara(val glifo: Int = 0, val canta: Boolean = false) {
    NEUTRA, FELIZ(canta = true), RISA(canta = true), CURIOSA, SORPRESA, AMOR(1), ESTRELLAS(2), GUINO, PICARA, COOL, SUENO, DORMIDA, TRISTE, MAREO(4), APRIETA(3), ORGULLO(canta = true),
    PIENSA, CONCENTRADA, GATUNA, TIMIDA, EXTASIS(canta = true), ASOMBRO, CANTA(canta = true), METAL(canta = true), BESO
}

/** Cómo baila cada género: sus pasos (repetidos los que más salen), sus caras, su color, lo que suelta y cuánto (por segundo). */
internal class Estilo(val pasos: Array<Paso>, val caras: Array<Cara>, val color: FloatArray, val parte: Int, val suelta: Float) {
    companion object {
        private fun c(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b)
        private val TODOS: Map<Genero, Estilo> = mapOf(
            Genero.REGUETON to Estilo(arrayOf(Paso.PERREO, Paso.PERREO, Paso.PERREO, Paso.BAJO, Paso.BAJO, Paso.LADO, Paso.VUELTA, Paso.PUNO, Paso.HOMBROS, Paso.OLA, Paso.PALMAS), arrayOf(Cara.PICARA, Cara.PICARA, Cara.FELIZ, Cara.CANTA, Cara.GUINO, Cara.COOL, Cara.RISA), c(1f, .32f, .56f), 4, .9f),
            Genero.TRAP to Estilo(arrayOf(Paso.CABECEO, Paso.CABECEO, Paso.CABECEO, Paso.HOMBROS, Paso.HOMBROS, Paso.LADO, Paso.OLA, Paso.ROBOT, Paso.PUNO), arrayOf(Cara.COOL, Cara.COOL, Cara.PICARA, Cara.CANTA, Cara.CONCENTRADA, Cara.ORGULLO), c(.62f, .30f, 1f), 1, 1.2f),
            Genero.RAP to Estilo(arrayOf(Paso.CABECEO, Paso.CABECEO, Paso.CABECEO, Paso.OLA, Paso.LADO, Paso.DJ, Paso.HOMBROS, Paso.PUNO, Paso.ROBOT), arrayOf(Cara.COOL, Cara.COOL, Cara.PICARA, Cara.CANTA, Cara.CANTA, Cara.ORGULLO), c(1f, .72f, .24f), 4, .8f),
            Genero.POP to Estilo(arrayOf(Paso.REBOTE, Paso.REBOTE, Paso.LADO, Paso.LADO, Paso.PALMAS, Paso.VUELTA, Paso.MANOS, Paso.DISCO, Paso.OLA, Paso.SALTOS, Paso.TWIST), arrayOf(Cara.FELIZ, Cara.FELIZ, Cara.RISA, Cara.CANTA, Cara.GUINO, Cara.ASOMBRO, Cara.GATUNA), c(.95f, .48f, 1f), 4, 1f),
            Genero.ROCK to Estilo(arrayOf(Paso.CABEZAZOS, Paso.CABEZAZOS, Paso.GUITARRA, Paso.GUITARRA, Paso.GUITARRA, Paso.SALTOS, Paso.PUNO, Paso.MANOS), arrayOf(Cara.METAL, Cara.EXTASIS, Cara.CANTA, Cara.CONCENTRADA, Cara.RISA, Cara.COOL), c(1f, .38f, .18f), 1, 1.8f),
            Genero.INDIE to Estilo(arrayOf(Paso.LADO, Paso.VAIVEN, Paso.GUITARRA, Paso.REBOTE, Paso.MANOS, Paso.TWIST, Paso.CHASQUIDO), arrayOf(Cara.FELIZ, Cara.NEUTRA, Cara.CANTA, Cara.ORGULLO, Cara.CURIOSA), c(.28f, .92f, .78f), 4, .7f),
            Genero.ELECTRONICA to Estilo(arrayOf(Paso.SALTOS, Paso.SALTOS, Paso.PUNO, Paso.PUNO, Paso.MANOS, Paso.ROBOT, Paso.MOLINO, Paso.CORRE, Paso.OLA, Paso.DJ), arrayOf(Cara.EXTASIS, Cara.COOL, Cara.RISA, Cara.ASOMBRO, Cara.CONCENTRADA, Cara.FELIZ), c(.15f, 1f, .88f), 1, 2.4f),
            Genero.FLAMENCO to Estilo(arrayOf(Paso.FLAMENCO, Paso.FLAMENCO, Paso.FLAMENCO, Paso.PALMAS, Paso.PALMAS, Paso.VUELTA, Paso.ZAPATEO), arrayOf(Cara.ORGULLO, Cara.CANTA, Cara.CONCENTRADA, Cara.PICARA, Cara.EXTASIS), c(1f, .20f, .26f), 1, 1f),
            Genero.SALSA to Estilo(arrayOf(Paso.SALSA, Paso.SALSA, Paso.SALSA, Paso.SALSA, Paso.VUELTA, Paso.HOMBROS, Paso.PALMAS, Paso.CONGA), arrayOf(Cara.FELIZ, Cara.RISA, Cara.GUINO, Cara.CANTA, Cara.PICARA), c(1f, .55f, .10f), 4, 1.1f),
            Genero.BACHATA to Estilo(arrayOf(Paso.BACHATA, Paso.BACHATA, Paso.BACHATA, Paso.BACHATA, Paso.ABRAZO, Paso.VUELTA, Paso.VAIVEN), arrayOf(Cara.ORGULLO, Cara.CANTA, Cara.PICARA, Cara.GUINO, Cara.FELIZ), c(1f, .40f, .62f), 3, .6f),
            Genero.CUMBIA to Estilo(arrayOf(Paso.CUMBIA, Paso.CUMBIA, Paso.CUMBIA, Paso.CUMBIA, Paso.VUELTA, Paso.LADO, Paso.PALMAS, Paso.CONGA), arrayOf(Cara.FELIZ, Cara.RISA, Cara.CANTA, Cara.GUINO, Cara.GATUNA), c(1f, .82f, .20f), 4, 1f),
            Genero.CORRIDOS to Estilo(arrayOf(Paso.GUITARRA, Paso.GUITARRA, Paso.LADO, Paso.LADO, Paso.ZAPATEO, Paso.ZAPATEO, Paso.CABECEO), arrayOf(Cara.COOL, Cara.CANTA, Cara.CANTA, Cara.ORGULLO, Cara.PICARA), c(1f, .74f, .34f), 4, .8f),
            Genero.RNB to Estilo(arrayOf(Paso.VAIVEN, Paso.VAIVEN, Paso.OLA, Paso.OLA, Paso.CABECEO, Paso.BACHATA, Paso.HOMBROS, Paso.CHASQUIDO), arrayOf(Cara.ORGULLO, Cara.CANTA, Cara.PICARA, Cara.COOL, Cara.GUINO), c(.74f, .36f, 1f), 3, .5f),
            Genero.METAL to Estilo(arrayOf(Paso.CABEZAZOS, Paso.CABEZAZOS, Paso.CABEZAZOS, Paso.CABEZAZOS, Paso.GUITARRA, Paso.GUITARRA, Paso.SALTOS, Paso.PUNO), arrayOf(Cara.METAL, Cara.METAL, Cara.METAL, Cara.EXTASIS, Cara.CONCENTRADA), c(1f, .16f, .14f), 1, 2.6f),
            Genero.JAZZ to Estilo(arrayOf(Paso.CHASQUIDO, Paso.CHASQUIDO, Paso.TWIST, Paso.VAIVEN, Paso.LADO, Paso.HOMBROS), arrayOf(Cara.ORGULLO, Cara.COOL, Cara.FELIZ, Cara.GUINO, Cara.NEUTRA), c(1f, .80f, .42f), 4, .7f),
            Genero.CLASICA to Estilo(arrayOf(Paso.DIRECTOR, Paso.DIRECTOR, Paso.DIRECTOR, Paso.FLOTA, Paso.FLOTA, Paso.VAIVEN), arrayOf(Cara.ORGULLO, Cara.CONCENTRADA, Cara.ASOMBRO, Cara.FELIZ), c(1f, .94f, .78f), 1, .9f),
            Genero.KPOP to Estilo(arrayOf(Paso.DISCO, Paso.OLA, Paso.LADO, Paso.CORAZON, Paso.CORAZON, Paso.PALMAS, Paso.SALTOS, Paso.VUELTA, Paso.ROBOT), arrayOf(Cara.GUINO, Cara.FELIZ, Cara.CANTA, Cara.ASOMBRO, Cara.GATUNA, Cara.RISA), c(1f, .50f, .86f), 3, .9f),
            Genero.LOFI to Estilo(arrayOf(Paso.CABECEO, Paso.CABECEO, Paso.CABECEO, Paso.VAIVEN, Paso.VAIVEN, Paso.FLOTA), arrayOf(Cara.SUENO, Cara.ORGULLO, Cara.NEUTRA, Cara.FELIZ), c(.66f, .60f, 1f), 2, .5f),
            Genero.PUNK to Estilo(arrayOf(Paso.SALTOS, Paso.SALTOS, Paso.SALTOS, Paso.CABEZAZOS, Paso.CABEZAZOS, Paso.PUNO, Paso.CORRE), arrayOf(Cara.EXTASIS, Cara.METAL, Cara.RISA, Cara.CANTA), c(.70f, 1f, .20f), 1, 2f),
            Genero.FOLK to Estilo(arrayOf(Paso.LADO, Paso.PALMAS, Paso.VAIVEN, Paso.GUITARRA, Paso.CONGA), arrayOf(Cara.FELIZ, Cara.CANTA, Cara.NEUTRA, Cara.RISA), c(.52f, .92f, .40f), 4, .6f),
            Genero.BALADA to Estilo(arrayOf(Paso.VAIVEN, Paso.VAIVEN, Paso.ABRAZO, Paso.MECHERO, Paso.MECHERO, Paso.FLOTA), arrayOf(Cara.ORGULLO, Cara.CANTA, Cara.CANTA, Cara.TRISTE, Cara.NEUTRA), c(.60f, .70f, 1f), 3, .4f))
        fun de(g: Genero): Estilo = TODOS.getValue(g)
    }
}

// ---------------------------------------------------------------------------------------------------- ayudas
private const val TAU = 6.2831855f
private fun s(x: Float) = sin(x * TAU)
private fun c(x: Float) = cos(x * TAU)
/** La parte de después de la coma. */
private fun fr(x: Float) = x - floor(x)
/** Un golpe: sube de repente en 0 y se apaga ([k]: cuánto de rápido). */
private fun gol(f: Float, k: Float) = (1f - exp(-f * 26f)) * exp(-f * k)
private fun ss(a: Float, b: Float, x: Float): Float { val u = ((x - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }
private fun mez(a: Float, b: Float, k: Float) = a + (b - a) * k
/** Ir y venir quedándose un poco en cada lado (como un paso de lado de verdad): de -1 a 1, una vuelta por cada 1. */
private fun lado(x: Float): Float { val v = s(x); return (v * 1.35f).coerceIn(-1f, 1f) * (1f - .12f * abs(v)) }
/** De una postura a otra: [t] cuenta posturas (con decimales) y cambia deprisa al empezar cada una. */
private inline fun pose(t: Float, rapidez: Float, v: (Int) -> Float): Float { val i = floor(t).toInt(); val k = ss(0f, rapidez, t - i); return mez(v(i - 1), v(i), k) }
/** El sitio de una mano en su cuerpo (x hacia fuera de su lado), y cuánto manda sobre los ángulos del brazo. */
private fun codos(o: FloatArray, x: Float, y: Float) { o[Q.CDX] = x; o[Q.CDY] = y }
private fun manoI(o: FloatArray, x: Float, y: Float, z: Float, w: Float = 1f) { o[Q.IHX] = -x; o[Q.IHY] = y; o[Q.IHZ] = z; o[Q.IHW] = w }
private fun manoD(o: FloatArray, x: Float, y: Float, z: Float, w: Float = 1f) { o[Q.DHX] = x; o[Q.DHY] = y; o[Q.DHZ] = z; o[Q.DHW] = w }
/** Una mano en la cintura, con el codo fuera. */
private const val JX = .80f; private const val JY = -.66f; private const val JZ = .62f
private fun jarraI(o: FloatArray) = manoI(o, JX, JY, JZ)
private fun jarraD(o: FloatArray) = manoD(o, JX, JY, JZ)
private fun brazoI(o: FloatArray, e: Float, f: Float, c: Float, l: Float = 1f) { o[Q.IE] = e; o[Q.IF] = f; o[Q.IC] = c; o[Q.IL] = l }
private fun brazoD(o: FloatArray, e: Float, f: Float, c: Float, l: Float = 1f) { o[Q.DE] = e; o[Q.DF] = f; o[Q.DC] = c; o[Q.DL] = l }

/** La postura vacía: de pie, con las manos (por si alguien las usa) delante. */
internal fun manosEnSuSitio(o: FloatArray) { codos(o, 0f, 0f); o[Q.IHX] = -.62f; o[Q.IHY] = -.30f; o[Q.IHZ] = 1.05f; o[Q.IHW] = 0f; o[Q.DHX] = .62f; o[Q.DHY] = -.30f; o[Q.DHZ] = 1.05f; o[Q.DHW] = 0f }

// ---------------------------------------------------------------------------------------------------- los bailes
/**
 * La postura del paso [p] en el golpe [b] (de 0 a 8, con decimales; el 0 es el «uno»), con fuerza [i] (0 a 1) y hacia
 * el lado [e] (1 o -1). Escribe en [o] el cuerpo, los brazos y el ladeo de la cara y del aro.
 */
internal fun baile(p: Paso, b: Float, i: Float, e: Float, o: FloatArray) {
    manosEnSuSitio(o); brazoI(o, 1f, .15f, .2f); brazoD(o, 1f, .15f, .2f)
    val f = fr(b); val g = gol(f, 4.2f)                       // el golpe de este tiempo
    val arriba = abs(sin(PI.toFloat() * b))                    // 0 en el golpe, 1 a medio camino
    val dos = s(b / 2); val cuatro = s(b / 4)                  // ir y venir cada 2 y cada 4
    when (p) {
        Paso.REBOTE -> {
            o[Q.Y] = .17f * i * arriba; o[Q.EST] = i * (.10f * arriba - .13f * g); o[Q.LAD] = .13f * i * dos; o[Q.CAD] = -.12f * i * dos; o[Q.GUI] = .22f * i * cuatro; o[Q.CAB] = .08f * i * g
            brazoI(o, 1.05f + i * (.55f * arriba + .35f * dos), .25f, .45f); brazoD(o, 1.05f + i * (.55f * arriba - .35f * dos), .25f, .45f)
        }
        Paso.LADO -> {   // un paso, junta; otro paso, junta
            val l = lado(b / 4); val v = c(b / 4)
            o[Q.X] = .30f * i * l; o[Q.Y] = .10f * i * arriba; o[Q.EST] = i * (.07f * arriba - .10f * g); o[Q.LAD] = -.20f * i * v + .05f * l; o[Q.CAD] = .16f * i * v; o[Q.GUI] = .30f * i * v; o[Q.CX] = -.06f * i * l
            brazoI(o, 1.0f + .55f * i * v, .30f + .25f * i * v, .55f); brazoD(o, 1.0f - .55f * i * v, .30f - .25f * i * v, .55f)
        }
        Paso.MANOS -> {   // las manos arriba, de un lado a otro
            val w = dos; o[Q.X] = .13f * i * w; o[Q.Y] = .12f * i * arriba; o[Q.EST] = i * (.12f * arriba - .08f * g); o[Q.CX] = .20f * i * w; o[Q.LAD] = -.12f * i * w; o[Q.CAB] = -.10f
            brazoI(o, 2.62f - .42f * i * w, .12f, .10f - .25f * w, 1.12f); brazoD(o, 2.62f + .42f * i * w, .12f, .10f + .25f * w, 1.12f)
        }
        Paso.PUNO -> {   // el puño al aire a cada golpe; a la mitad, el otro
            val m = b >= 4f; val h = gol(f, 3.2f); val sube = 2.15f + .85f * i * h
            o[Q.Y] = .10f * i * arriba; o[Q.EST] = i * (.16f * h - .05f); o[Q.LAD] = (if (m) 1f else -1f) * .13f * i * (.5f + h); o[Q.CAB] = -.06f + .12f * i * (1 - h); o[Q.TOR] = (if (m) .22f else -.22f) * i * h; o[Q.CAD] = (if (m) -.10f else .10f) * i
            if (m) { brazoI(o, sube, .22f, .35f - .4f * h, 1f + .22f * h); jarraD(o) } else { brazoD(o, sube, .22f, .35f - .4f * h, 1f + .22f * h); jarraI(o) }
        }
        Paso.PERREO -> {   // el dembow: cadera en 0, ¾, 1½ · 2, 2¾, 3½
            val h = b * .5f; val t = fr(h) * 2f; val k = if (t < .75f) 0 else if (t < 1.5f) 1 else 2; val n = floor(h).toInt() * 3 + k; val u = t - (if (k == 0) 0f else if (k == 1) .75f else 1.5f)
            val de = if (n % 2 == 0) 1f else -1f; val a = de * (1f - 2f * exp(-u * 9f)); val ba = ss(0f, 3.5f, b) * (1f - ss(6.6f, 7.8f, b)); val ch = gol(u, 5f)
            o[Q.Y] = -.05f - .16f * i * ba + .03f * ch; o[Q.EST] = -.05f - .10f * i * ba + .07f * i * (1 - ch) - .05f * i * ch; o[Q.CAD] = .30f * i * a; o[Q.LAD] = -.13f * i * a; o[Q.TOR] = .30f * i * a; o[Q.X] = .07f * i * a; o[Q.CZ] = .10f; o[Q.CAB] = .06f; o[Q.GUI] = .18f * cuatro
            brazoI(o, .95f + .22f * i * a, .75f, 1.0f); brazoD(o, .95f - .22f * i * a, .75f, 1.0f)
        }
        Paso.BAJO -> {   // hasta abajo… y arriba
            val ba = .5f - .5f * cos(PI.toFloat() * min(b, 8f) / 4f); val a = s(b); val q = ss(3.4f, 4f, b) * (1f - ss(4.2f, 4.8f, b))
            o[Q.Y] = -.34f * i * ba + .03f * abs(a); o[Q.EST] = -.24f * i * ba + .05f * abs(a); o[Q.CAD] = .26f * i * a; o[Q.LAD] = -.12f * i * a; o[Q.TOR] = .22f * i * a; o[Q.GUI] = .35f * i * cuatro; o[Q.CZ] = .12f * ba
            brazoI(o, 1.0f + 1.0f * ba * i + .2f * a, .45f, .75f - .5f * ba); brazoD(o, 1.0f + 1.0f * ba * i - .2f * a, .45f, .75f - .5f * ba); o[Q.CAB] = -.10f * q
        }
        Paso.VUELTA -> {   // se mece, coge impulso, gira y remata con los brazos abiertos
            val m = if (b < 4f) b else b - 4f; val se = if (b < 4f) 1f else -1f; val im = ss(1.35f, 1.9f, m) * (1f - ss(1.95f, 2.2f, m)); val gi = ss(1.95f, 3.05f, m); val gira = ss(1.95f, 2.2f, m) * (1f - ss(2.8f, 3.1f, m)); val re = ss(2.95f, 3.2f, m) * (1f - ss(3.75f, 4f, m))
            o[Q.GUI] = se * (TAU * gi - .55f * im) + (1 - ss(1.6f, 2f, m)) * .22f * s(m / 2); if (gi >= 1f) o[Q.GUI] = 0f
            o[Q.Y] = .10f * i * arriba * (1 - gira) + .16f * i * gira; o[Q.EST] = .16f * i * gira - .16f * i * im - .06f * i * g + .05f * re; o[Q.LAD] = -.10f * se * re + .10f * i * dos * (1 - gira) * (1 - re); o[Q.TOR] = -se * .35f * im + se * .25f * gira; o[Q.CAB] = -.10f * re
            val ab = 1.0f + .9f * re + .45f * gira; brazoI(o, ab + .3f * dos * (1 - gira) * (1 - re), .15f, .3f - .3f * re, 1f + .18f * re); brazoD(o, ab - .3f * dos * (1 - gira) * (1 - re), .15f, .3f - .3f * re, 1f + .18f * re)
        }
        Paso.SALTOS -> {
            val aire = 4 * f * (1 - f); val pr = exp(-f * 11f) + ss(.88f, 1f, f) * .8f
            o[Q.Y] = .46f * i * aire - .05f * pr * i; o[Q.EST] = i * (.17f * aire - .22f * pr); o[Q.GUI] = .35f * i * cuatro; o[Q.LAD] = .10f * i * dos; o[Q.CAB] = -.08f * aire
            brazoI(o, 1.05f + 1.55f * i * aire, .18f, .30f - .2f * aire); brazoD(o, 1.05f + 1.55f * i * aire, .18f, .30f - .2f * aire)
        }
        Paso.CABEZAZOS -> {
            val h = gol(f, 3.4f); o[Q.CAB] = -.20f + .62f * i * h; o[Q.CZ] = -.06f + .24f * i * h; o[Q.Y] = .04f - .11f * i * h; o[Q.EST] = .05f - .12f * i * h; o[Q.LAD] = .12f * i * cuatro; o[Q.X] = .05f * dos; o[Q.GUI] = .16f * i * cuatro
            if (b < 4f) { brazoI(o, .80f + .3f * h, .75f, 1.1f); brazoD(o, .80f + .3f * h, .75f, 1.1f) } else { brazoD(o, 2.70f + .18f * h, .30f, .15f, 1.15f); brazoI(o, .85f + .3f * h, .75f, 1.1f) }
        }
        Paso.GUITARRA -> {   // una guitarra que no se ve
            val r = s(b * 2f); val h = gol(f, 4f); val fi = ss(6.6f, 7f, b) * (1 - ss(7.7f, 8f, b))
            o[Q.CAB] = -.14f + .20f * i * h; o[Q.CZ] = -.08f; o[Q.LAD] = .20f * i + .06f * dos; o[Q.Y] = .06f * i * arriba; o[Q.EST] = .03f - .07f * i * h; o[Q.TOR] = .12f * dos; o[Q.CAD] = .10f * i * dos; o[Q.GUI] = -.24f + .10f * cuatro
            manoI(o, 1.02f, .08f + .10f * s(b / 4) + .06f * r, .82f, 1f); manoD(o, .30f, -.50f + .13f * i * r * (1 - fi) + 1.7f * fi, 1.16f - .4f * fi, 1f); if (fi > 0f) o[Q.DHX] = .30f + .62f * fi
        }
        Paso.OLA -> {   // la ola: entra por una mano, cruza el cuerpo y sale por la otra
            val w = b / 2; o[Q.LAD] = .16f * i * s(w - .25f); o[Q.CX] = .20f * i * s(w - .20f); o[Q.CAD] = .16f * i * s(w - .38f); o[Q.X] = .07f * i * s(w - .25f); o[Q.Y] = .05f * i * abs(s(w)); o[Q.GUI] = .12f * cuatro
            brazoI(o, 1.62f + .60f * i * s(w), .10f, .75f * s(w - .12f), 1.12f); brazoD(o, 1.62f + .60f * i * s(w - .52f), .10f, .75f * s(w - .64f), 1.12f)
        }
        Paso.ROBOT -> {
            val t = b * 1f; val z = .13f; val gu = floatArrayOf(.45f, .45f, 0f, -.45f, -.45f, 0f, .30f, 0f); val la = floatArrayOf(0f, .18f, 0f, 0f, -.18f, 0f, .10f, 0f)
            val ie = floatArrayOf(1.57f, 1.57f, .7f, 1.57f, 2.6f, 1.57f, .7f, 1.57f); val ic = floatArrayOf(1.5f, -1.4f, 1.3f, 0f, 0f, 1.5f, 1.3f, -1.4f); val de = floatArrayOf(1.57f, 2.6f, 1.57f, 1.57f, 1.57f, .7f, 1.57f, 1.57f); val dc = floatArrayOf(-1.4f, 0f, 0f, 1.5f, -1.4f, 1.3f, 0f, 1.5f)
            fun q(a: FloatArray) = pose(t, z) { a[(it + 8) % 8] }
            o[Q.GUI] = q(gu) * i; o[Q.LAD] = q(la) * i; o[Q.Y] = .025f * i * gol(f, 9f); o[Q.EST] = .05f * i * gol(f, 8f); o[Q.CAB] = pose(t * .5f, .08f) { if (it % 2 == 0) .07f else -.05f }
            brazoI(o, q(ie), .28f, q(ic) * .8f); brazoD(o, q(de), .28f, q(dc) * .8f)
        }
        Paso.DISCO -> {   // el dedo al cielo y a la cadera
            val m = b >= 4f; val se = if (m) -1f else 1f; val u = floor(b).toInt() % 2 == 0; val k = ss(0f, .30f, f); val al = if (u) k else 1 - k
            o[Q.CAD] = -.22f * i * se * (2 * al - 1); o[Q.LAD] = .14f * i * se * (2 * al - 1); o[Q.X] = .08f * i * se * (2 * al - 1); o[Q.Y] = .07f * i * arriba; o[Q.EST] = .08f * al * i - .06f * g; o[Q.GUI] = se * mez(-.25f, .22f, al); o[Q.CAB] = mez(.08f, -.10f, al)
            if (m) { manoI(o, mez(-.35f, 1.12f, al), mez(-.62f, 1.05f, al), mez(1.12f, .55f, al)); jarraD(o) } else { manoD(o, mez(-.35f, 1.12f, al), mez(-.62f, 1.05f, al), mez(1.12f, .55f, al)); jarraI(o) }
        }
        Paso.TWIST -> {
            val a = s(b); val ba = .5f - .5f * cos(PI.toFloat() * b / 4f); o[Q.TOR] = .50f * i * a; o[Q.GUI] = -.24f * i * a; o[Q.CAD] = .14f * i * a; o[Q.Y] = -.16f * i * ba + .03f * abs(a); o[Q.EST] = -.10f * i * ba; o[Q.LAD] = .10f * i * dos
            brazoI(o, 1.05f + .15f * a, .70f + .45f * i * a, .95f); brazoD(o, 1.05f - .15f * a, .70f - .45f * i * a, .95f)
        }
        Paso.PALMAS -> {   // palmada en el dos y en el cuatro, y un doble al final
            val n = floor(b).toInt(); val da = n % 2 == 1 || n == 6; val an = fr(b); val ce = if (da) exp(-an * 5f) else ss(.55f, 1f, an) * (if (n % 2 == 0 || n == 5) 1f else 0f)
            val x = mez(.62f, .10f, ce); o[Q.Y] = .09f * i * arriba; o[Q.EST] = i * (.05f * arriba - .08f * g); o[Q.LAD] = .16f * i * dos; o[Q.CAD] = -.10f * i * dos; o[Q.CAB] = .05f * ce; o[Q.GUI] = .15f * cuatro
            manoI(o, x, -.18f + .10f * i * (1 - ce), 1.22f); manoD(o, x, -.18f + .10f * i * (1 - ce), 1.22f)
        }
        Paso.VAIVEN -> {
            val v = s(b / 4); val w = s(b / 4 - .12f); o[Q.LAD] = -.22f * i * v; o[Q.X] = .16f * i * v; o[Q.CX] = .14f * i * w; o[Q.CAD] = .10f * i * w; o[Q.Y] = .05f * abs(v); o[Q.EST] = .03f * c(b / 2); o[Q.GUI] = .14f * w; o[Q.CAB] = -.03f
            brazoI(o, 1.05f + .28f * i * w, .30f, .25f + .2f * w); brazoD(o, 1.05f - .28f * i * w, .30f, .25f - .2f * w)
        }
        Paso.ABRAZO -> {
            val v = s(b / 4); o[Q.LAD] = -.20f * i * v; o[Q.X] = .12f * i * v; o[Q.CX] = .10f * v; o[Q.EST] = -.03f + .03f * c(b / 2); o[Q.CAB] = .06f; o[Q.GUI] = .10f * v
            manoI(o, -.20f, -.34f, 1.14f); manoD(o, -.24f, -.22f, 1.20f)
        }
        Paso.MECHERO -> {   // el brazo en alto, despacio, como en un concierto
            val v = s(b / 4); val w = s(b / 4 - .08f); o[Q.LAD] = -.15f * i * v; o[Q.X] = .10f * i * v; o[Q.CX] = .16f * i * w; o[Q.Y] = .03f; o[Q.CAB] = -.10f; o[Q.EST] = .04f
            brazoD(o, 2.72f + .30f * w, .16f, .10f + .20f * w, 1.18f); brazoI(o, 2.60f - .30f * w, .16f, .10f - .20f * w, 1.05f)
        }
        Paso.SALSA -> {   // uno, dos, tres… cinco, seis, siete
            val x = pose(b, .55f) { when ((it + 8) % 8) { 0 -> .22f; 4 -> -.22f; else -> 0f } }; val pa = (floor(b).toInt() % 4) == 3; val a = if (pa) 0f else pose(b, .45f) { if ((it + 8) % 2 == 0) 1f else -1f }
            o[Q.X] = x * i; o[Q.CAD] = .24f * i * a; o[Q.LAD] = -.12f * i * a; o[Q.TOR] = .24f * i * a; o[Q.GUI] = .30f * i * cuatro; o[Q.Y] = .07f * i * arriba * (if (pa) .2f else 1f); o[Q.EST] = i * (.05f * arriba - .07f * g * (if (pa) 0f else 1f))
            brazoI(o, 1.05f + .25f * i * a, .65f + .35f * i * a, 1.05f); brazoD(o, 1.05f - .25f * i * a, .65f - .35f * i * a, 1.05f)
        }
        Paso.CUMBIA -> {   // la rueda: media vuelta para cada lado, y la mano que ondea
            val v = s(b / 4); val a = s(b / 2 + .12f); o[Q.X] = .22f * i * s(b / 4); o[Q.Z] = .16f * i * c(b / 4); o[Q.GUI] = .50f * i * c(b / 4); o[Q.CAD] = .20f * i * a; o[Q.LAD] = -.13f * i * v + .05f * a; o[Q.Y] = .08f * i * arriba; o[Q.EST] = i * (.05f * arriba - .07f * g)
            brazoD(o, 2.35f + .20f * s(b), .25f, .35f + .45f * s(b + .15f), 1.1f); jarraI(o)
        }
        Paso.CABECEO -> {
            val h = gol(f, 3.6f); val cu = floor(b).toInt() % 4 == 3; o[Q.CAB] = -.07f + .26f * i * h; o[Q.Y] = .03f - .07f * i * h; o[Q.EST] = .02f - .06f * i * h; o[Q.TOR] = .12f * i * dos; o[Q.LAD] = .09f * i * cuatro; o[Q.GUI] = .18f * i * cuatro; o[Q.CAD] = .06f * dos
            brazoI(o, .80f + .10f * h, .45f, .70f); if (cu) brazoD(o, 1.25f + .25f * h, .95f, .55f, 1.15f) else brazoD(o, .85f + .15f * h, .60f, .85f)
        }
        Paso.HOMBROS -> {
            val a = lado(b); o[Q.LAD] = .15f * i * a; o[Q.TOR] = .14f * i * a; o[Q.Y] = .03f * abs(a) + .05f * i * arriba; o[Q.EST] = .04f * i * abs(a) - .03f; o[Q.CAB] = .04f; o[Q.GUI] = .22f * i * cuatro; o[Q.X] = .05f * dos
            brazoI(o, 1.05f + .38f * i * a, .40f, .55f - .2f * a); brazoD(o, 1.05f - .38f * i * a, .40f, .55f + .2f * a)
        }
        Paso.DJ -> {   // una mano en el casco, la otra raya el disco; y al final, arriba
            val h = gol(f, 4f); val fi = ss(5.8f, 6.2f, b) * (1 - ss(7.6f, 8f, b)); val r = s(b * 2f) * (if (floor(b).toInt() % 4 == 2) 1.6f else .8f)
            o[Q.CAB] = .10f + .14f * i * h - .22f * fi; o[Q.Y] = -.03f * h + .10f * fi * arriba; o[Q.LAD] = -.10f + .06f * dos; o[Q.GUI] = -.10f + .12f * cuatro; o[Q.EST] = -.03f * h + .10f * fi; o[Q.CAD] = .08f * dos
            manoI(o, .92f, .30f, .42f, 1f); manoD(o, mez(.40f + .17f * r, .92f, fi), mez(-.36f - .03f * r, 1.12f + .12f * h, fi), mez(1.24f, .42f, fi), 1f)
        }
        Paso.FLOTA -> {
            o[Q.Y] = .14f * s(b / 8) + .05f; o[Q.X] = .10f * s(b / 8 + .25f); o[Q.LAD] = .12f * s(b / 8 + .1f); o[Q.GUI] = .28f * s(b / 8 + .3f); o[Q.CX] = .08f * s(b / 4); o[Q.EST] = .03f * s(b / 4); o[Q.CAB] = -.05f
            brazoI(o, 1.45f + .22f * s(b / 4), .10f, .30f * s(b / 4 - .15f), 1.08f); brazoD(o, 1.45f + .22f * s(b / 4 + .1f), .10f, .30f * s(b / 4 - .05f), 1.08f)
        }
        Paso.MOLINO -> {
            o[Q.LAD] = .14f * i * dos; o[Q.CX] = .12f * i * dos; o[Q.Y] = .14f * i * arriba; o[Q.EST] = i * (.10f * arriba - .10f * g); o[Q.TOR] = .20f * i * dos; o[Q.GUI] = .25f * i * cuatro
            brazoI(o, 1.70f + 1.15f * i * dos, .25f, .25f, 1.18f); brazoD(o, 1.70f - 1.15f * i * dos, .25f, .25f, 1.18f)
        }
        Paso.CORRE -> {
            val a = s(b); val u = abs(sin(TAU * b)); o[Q.Y] = .13f * i * u; o[Q.EST] = i * (.06f * u - .05f); o[Q.CZ] = .12f; o[Q.CAB] = .08f; o[Q.LAD] = .07f * a; o[Q.TOR] = .22f * i * a; o[Q.X] = .10f * cuatro; o[Q.GUI] = .35f * i * cuatro
            brazoI(o, .95f, .15f + .95f * i * a, 1.1f); brazoD(o, .95f, .15f - .95f * i * a, 1.1f)
        }
        Paso.FLAMENCO -> {   // los brazos en alto, las manos que giran y el taconeo
            val n = floor(b * 2).toInt() % 8; val t = fr(b * 2); val ta = if (n == 0 || n == 2 || n == 3 || n == 4 || n == 6) gol(t, 5f) else 0f; val v = s(b / 8); val q = ss(3.4f, 3.9f, b) * (1 - ss(4.6f, 5f, b)) + ss(7.3f, 7.8f, b)
            o[Q.Y] = .06f - .07f * i * ta; o[Q.EST] = .09f - .10f * i * ta; o[Q.CAB] = -.13f - .05f * q; o[Q.GUI] = .42f * i * v; o[Q.LAD] = .12f * v; o[Q.CX] = .12f * v; o[Q.TOR] = -.18f * v; o[Q.CAD] = .10f * dos
            brazoI(o, 2.62f + .22f * s(b / 4), .30f, -.45f + .55f * s(b / 2), 1.15f); brazoD(o, 2.35f - .30f * s(b / 4), .30f, -.45f + .55f * s(b / 2 + .5f), 1.15f)
        }
        Paso.BACHATA -> {   // tres pasos y el golpe de cadera en el cuatro
            val m = b >= 4f; val d = if (m) -1f else 1f; val u = if (m) b - 4f else b; val av = pose(u, .6f) { min(max(it, -1), 2) / 2f }; val x = -.20f + .40f * av.coerceIn(0f, 1f); val a = pose(u, .5f) { if ((it + 8) % 2 == 0) 1f else -1f }; val pop = if (u >= 3f) gol(u - 3f, 2.4f) else 0f
            o[Q.X] = d * x * i; o[Q.CAD] = i * (.14f * a * d * (1 - ss(2.8f, 3f, u)) + .38f * d * pop); o[Q.LAD] = -i * (.06f * a * d + .17f * d * pop); o[Q.Y] = .05f * i * arriba + .05f * pop; o[Q.EST] = .06f * pop - .03f * g; o[Q.TOR] = .10f * a * d; o[Q.GUI] = .18f * d * i
            manoI(o, .16f, -.40f, 1.16f, .95f); brazoD(o, 1.55f + .10f * a, .55f, .95f, 1.05f)
        }
        Paso.DIRECTOR -> {   // cuatro por cuatro: abajo, dentro, fuera, arriba
            val hx = pose(b, .75f) { when ((it + 8) % 4) { 0 -> .70f; 1 -> .30f; 2 -> 1.10f; else -> .80f } }; val hy = pose(b, .75f) { when ((it + 8) % 4) { 0 -> -.42f; 1 -> .05f; 2 -> .10f; else -> .92f } }; val am = .75f + .25f * i
            o[Q.LAD] = -.10f * i * s(b / 4); o[Q.CX] = .10f * i * s(b / 4); o[Q.Y] = .06f * i * s(b / 4 - .25f); o[Q.EST] = .05f * s(b / 4 - .25f); o[Q.GUI] = .16f * s(b / 8); o[Q.CAB] = -.05f + .08f * gol(f, 4f)
            manoD(o, hx, hy * am, .92f); manoI(o, .95f + .10f * s(b / 4), -.05f + .35f * am * s(b / 4 - .25f), .78f)
        }
        Paso.CORAZON -> {   // un corazón con los brazos por encima de la cabeza; luego, dos besos al público
            val a = b < 4.5f; val k = if (a) ss(0f, .5f, b) else 1 - ss(4.5f, 5f, b); val v = dos; o[Q.LAD] = .16f * i * v; o[Q.X] = .10f * i * v; o[Q.Y] = .08f * i * arriba; o[Q.EST] = i * (.07f * arriba - .07f * g) + .05f * k; o[Q.CAB] = -.06f * k; o[Q.CAD] = -.10f * i * v
            if (k > .01f) { manoI(o, .16f, 1.10f, .40f, k); manoD(o, .16f, 1.10f, .40f, k); codos(o, .72f, 1.02f) }; if (!a) { val h = gol(f, 3f); brazoI(o, 1.35f + .3f * h, .75f, .6f, 1.1f); brazoD(o, 1.35f + .3f * h, .75f, .6f, 1.1f) }
        }
        Paso.ZAPATEO -> {
            val u = abs(sin(TAU * b)); val n = b >= 6f; o[Q.Y] = .085f * i * u; o[Q.EST] = i * (.05f * u - .06f); o[Q.LAD] = .09f * i * dos; o[Q.CAD] = .13f * i * s(b); o[Q.GUI] = .24f * i * cuatro; o[Q.CAB] = if (n) .10f * ss(6f, 6.4f, b) else -.05f; o[Q.TOR] = .10f * dos
            jarraI(o); if (n) { val k = ss(6f, 6.4f, b) * (1 - ss(7.6f, 8f, b)); manoD(o, mez(JX, .52f, k), mez(JY, .66f, k), mez(JZ, .88f, k)) } else jarraD(o)
        }
        Paso.CHASQUIDO -> {   // en el dos y en el cuatro, un chasquido, cada vez con una mano
            val n = floor(b).toInt(); val da = n % 2 == 1; val h = if (da) gol(f, 4.5f) else 0f; val de = (n / 2) % 2 == 0; val v = s(b / 4 - .1f); o[Q.LAD] = .15f * i * v; o[Q.X] = .10f * i * v; o[Q.CAB] = .04f + .09f * i * h; o[Q.Y] = .04f * arriba - .03f * h; o[Q.EST] = -.04f * h; o[Q.TOR] = .14f * v; o[Q.GUI] = .16f * v; o[Q.CAD] = -.08f * v
            brazoI(o, if (!de) 1.55f + .30f * h else .90f, if (!de) .70f else .35f, if (!de) .80f - .5f * h else .55f, 1.08f); brazoD(o, if (de) 1.55f + .30f * h else .90f, if (de) .70f else .35f, if (de) .80f - .5f * h else .55f, 1.08f)
        }
        Paso.CONGA -> {   // tres pasitos y patada al aire
            val u = b % 4f; val m = b >= 4f; val d = if (m) -1f else 1f; val k = if (u >= 3f) gol(u - 3f, 2.6f) else 0f; val a = s(b / 2 + .25f)
            o[Q.X] = .16f * i * d * (ss(0f, 2.8f, u) * 2 - 1); o[Q.LAD] = -.10f * i * a - .22f * i * d * k; o[Q.CAD] = .14f * i * a + .26f * i * d * k; o[Q.Y] = .09f * i * arriba + .06f * k; o[Q.EST] = i * (.05f * arriba - .07f * g) + .08f * k; o[Q.GUI] = .30f * d * i
            brazoI(o, 1.30f + .55f * k + .2f * a, .60f, .55f); brazoD(o, 1.30f + .55f * k - .2f * a, .60f, .55f)
        }
    }
    if (e < 0) espejo(o)
}
/** El mismo paso, hacia el otro lado. */
private fun espejo(o: FloatArray) {
    for (j in intArrayOf(Q.X, Q.GUI, Q.LAD, Q.CX, Q.CAD, Q.TOR, Q.FX, Q.FR)) o[j] = -o[j]
    for (j in 0..3) { val a = o[Q.IE + j]; o[Q.IE + j] = o[Q.DE + j]; o[Q.DE + j] = a; val b = o[Q.IHX + j]; o[Q.IHX + j] = o[Q.DHX + j]; o[Q.DHX + j] = b }
    o[Q.IHX] = -o[Q.IHX]; o[Q.DHX] = -o[Q.DHX]
}

// ---------------------------------------------------------------------------------------------------- los gestos
/** El gesto [g] cuando va por [p] (0 a 1) y lleva [t] segundos, con el brazo o hacia el lado [e]. [o] ya trae lo que estaba haciendo. */
internal fun haceGesto(g: Gesto, p: Float, t: Float, e: Float, o: FloatArray) {
    val en = ss(0f, .16f, p) * (1 - ss(.80f, 1f, p))     // entra y sale
    // la mano con la que lo hace (la derecha si e > 0)
    fun mano(x: Float, y: Float, z: Float, w: Float = 1f) { if (e > 0) manoD(o, x, y, z, w) else manoI(o, x, y, z, w) }
    fun brazo(a: Float, f: Float, c: Float, l: Float = 1f) { if (e > 0) { brazoD(o, a, f, c, l); o[Q.DHW] = 0f } else { brazoI(o, a, f, c, l); o[Q.IHW] = 0f } }
    fun otro(a: Float, f: Float, c: Float, l: Float = 1f) { if (e > 0) { brazoI(o, a, f, c, l); o[Q.IHW] = 0f } else { brazoD(o, a, f, c, l); o[Q.DHW] = 0f } }
    fun dos(a: Float, f: Float, c: Float, l: Float = 1f) { brazoI(o, a, f, c, l); brazoD(o, a, f, c, l); o[Q.IHW] = 0f; o[Q.DHW] = 0f }
    when (g) {
        Gesto.NADA -> {}
        Gesto.SALUDA -> { val w = sin(t * 10.5f); brazo(2.42f + .30f * w, .32f, .10f + .42f * sin(t * 10.5f - .7f), 1.14f); o[Q.LAD] = -e * (.13f + .03f * w); o[Q.GUI] = e * .10f; o[Q.Y] += .05f * abs(sin(t * 5.2f)); o[Q.CX] = e * .08f; o[Q.EST] += .04f }
        Gesto.SALTA -> salto(o, p, .52f)
        Gesto.GIRA -> {
            val im = ss(0f, .20f, p) * (1 - ss(.20f, .30f, p)); val gi = ss(.20f, .80f, p); val vu = ss(.20f, .34f, p) * (1 - ss(.68f, .84f, p)); o[Q.GUI] = e * (TAU * gi - .60f * im); if (gi >= 1f) o[Q.GUI] = 0f
            o[Q.Y] += .20f * vu - .06f * im; o[Q.EST] += .15f * vu - .17f * im; o[Q.TOR] = e * (.30f * vu - .40f * im); dos(1.05f + .85f * vu, .1f, .1f, 1f + .16f * vu)
        }
        Gesto.COSQUILLAS -> { val w = sin(t * 25f); val d = 1 - p * .5f; o[Q.LAD] += .13f * w * d; o[Q.CAD] = .20f * sin(t * 25f + 1.4f) * d; o[Q.X] += .05f * w * d; o[Q.EST] += .05f * sin(t * 31f) - .05f; o[Q.CAB] = .10f; o[Q.Y] += .04f * abs(w); manoI(o, .46f, -.42f + .05f * w, 1.08f); manoD(o, .46f, -.42f - .05f * w, 1.08f) }
        Gesto.MIMOS -> { o[Q.LAD] = e * (.26f + .04f * sin(t * 5f)); o[Q.CX] = -e * .10f; o[Q.EST] -= .04f; o[Q.CAB] = .03f; o[Q.GUI] = e * .10f; manoI(o, .60f, -.16f, 1.00f); manoD(o, .60f, -.16f, 1.00f) }
        Gesto.CORAZON -> { val u = ss(.10f, .30f, p); val la = abs(sin(t * 6f)); o[Q.EST] += .05f * la - .02f; o[Q.Y] += .06f * la; o[Q.LAD] = .10f * sin(t * 3f); o[Q.CAB] = -.03f; val y = mez(-.55f, -.46f, u); manoI(o, .15f + .03f * la, y, 1.24f); manoD(o, .15f + .03f * la, y, 1.24f) }
        Gesto.BESO -> { val a = 1 - ss(.38f, .55f, p); val s2 = ss(.38f, .55f, p); o[Q.LAD] = -e * .10f + e * .16f * s2; o[Q.CAB] = .05f * a - .07f * s2; o[Q.EST] += -.05f * a + .06f * s2; mano(mez(.86f, .13f, a), mez(.12f, -.20f, a), mez(1.18f, 1.24f, a)) }
        Gesto.HOMBROS -> { val k = ss(0f, .25f, p) * (1 - ss(.65f, .95f, p)); dos(1.0f + .42f * k, .45f, .95f, 1.05f); o[Q.EST] -= .06f * k; o[Q.LAD] = e * .15f * k; o[Q.Y] += .03f * k; o[Q.CAB] = .04f * k; o[Q.FY] -= .03f * k }
        Gesto.SACUDE -> { val d = exp(-p * 3.2f); o[Q.X] += .13f * sin(t * 40f) * d; o[Q.LAD] += .14f * sin(t * 40f + .8f) * d; o[Q.EST] += .08f * d; dos(1.35f, .2f, .2f) }
        Gesto.ESCUCHA -> { mano(.94f, .26f, .50f); o[Q.LAD] = -e * .20f; o[Q.GUI] = e * .20f; o[Q.CAB] = .05f + .05f * sin(t * 8f); o[Q.X] += e * .05f; o[Q.CX] = e * .08f }
        Gesto.VAMOS -> { val c2 = ss(0f, .20f, p) * (1 - ss(.20f, .30f, p)); val a = ((p - .22f) / .48f).coerceIn(0f, 1f); val aire = 4 * a * (1 - a); val la = exp(-max(p - .70f, 0f) * 16f) * ss(.68f, .71f, p); o[Q.Y] += .42f * aire - .12f * c2 - .05f * la; o[Q.EST] += -.26f * c2 + .17f * aire - .22f * la; brazo(mez(.9f, 3.0f, ss(.18f, .32f, p)), .22f, .1f, 1f + .25f * aire); otro(1.1f + .3f * aire, .4f, .8f); o[Q.LAD] = -e * .12f * aire; o[Q.CAB] = -.10f * aire }
        Gesto.FRENA -> { val k = exp(-p * 4.5f) * sin(min(p * 9f, 3.1f)); o[Q.CAB] = .30f * k; o[Q.CZ] = .20f * k; o[Q.X] *= 1 - en; o[Q.LAD] *= 1 - en; o[Q.EST] += -.10f * k; dos(1.0f + .65f * k, .25f, .2f) }
        Gesto.CELEBRA -> { val n = min((p * 3.6f), 3.59f); if (n < 2.7f) salto(o, fr(n / .9f), .40f) else { val q = (n - 2.7f) / .9f; o[Q.GUI] = e * TAU * ss(.05f, .85f, q); if (q > .85f) o[Q.GUI] = 0f; o[Q.Y] += .16f * sin(PI.toFloat() * min(q, 1f)); o[Q.EST] += .10f * sin(PI.toFloat() * min(q, 1f)) }; dos(2.55f + .25f * sin(t * 13f), .18f, .15f * sin(t * 13f + 1f), 1.12f) }
        Gesto.NIEGA -> { val w = sin(t * 11f); o[Q.GUI] = .36f * w * (1 - p * .5f); o[Q.LAD] = .05f * w; o[Q.CAB] = .06f; o[Q.EST] -= .03f; val k = abs(w); manoI(o, mez(.05f, .55f, k), -.44f, 1.20f); manoD(o, mez(.05f, .55f, k), -.36f, 1.24f) }
        Gesto.BUSCA -> { val w = s(p * 1.25f); o[Q.GUI] = .46f * w; o[Q.X] += .10f * w; o[Q.LAD] = -.08f * w; o[Q.CZ] = .10f; o[Q.CAB] = .02f; mano(.50f, .62f, .90f); o[Q.FX] += .10f * w }
        Gesto.BOSTEZA -> { val a = ss(.05f, .40f, p) * (1 - ss(.58f, .74f, p)); val f2 = ss(.62f, .78f, p); o[Q.EST] += .17f * a - .09f * f2 * (1 - ss(.85f, 1f, p)); o[Q.CAB] = -.20f * a + .08f * f2; o[Q.Y] += .05f * a - .05f * f2; mano(.16f, -.20f, 1.24f, 1 - f2 * .6f); otro(mez(1f, 2.55f, a), .10f, .2f, 1f + .12f * a); o[Q.LAD] = e * .10f * a }
        Gesto.ESTIRA -> { val a = ss(.05f, .35f, p) * (1 - ss(.60f, .72f, p)); val f2 = ss(.62f, .76f, p) * (1 - ss(.86f, 1f, p)); o[Q.EST] += .26f * a - .15f * f2 + .012f * a * sin(t * 40f); o[Q.CAB] = -.12f * a; o[Q.CX] = e * .16f * a; o[Q.Y] += .05f * a - .05f * f2; dos(mez(1.0f, 2.95f, a), .10f, .1f, 1f + .28f * a) }
        Gesto.MAREA -> { val d = 1 - p * .75f; o[Q.LAD] = .25f * cos(t * 5.2f) * d; o[Q.CAB] = .16f * sin(t * 5.2f) * d; o[Q.X] += .13f * sin(t * 5.2f) * d; o[Q.CX] = .16f * cos(t * 5.2f + .8f) * d; o[Q.EST] += .04f * sin(t * 9f) * d; dos(1.30f + .30f * sin(t * 6f), .2f, .2f) }
        Gesto.ASIENTE -> { val h = abs(sin(p * TAU)); o[Q.CAB] = -.05f + .30f * h * en; o[Q.EST] -= .05f * h; o[Q.Y] -= .03f * h }
        Gesto.PALMAS -> { val k = fr(t * 3.4f); val ce = exp(-k * 4.5f) + ss(.7f, 1f, k); val x = mez(.50f, .09f, min(ce, 1f)); manoI(o, x, -.22f, 1.23f); manoD(o, x, -.22f, 1.23f); o[Q.Y] += .06f * abs(sin(t * 10.7f)); o[Q.LAD] = .08f * sin(t * 5.3f); o[Q.CAB] = .03f }
        Gesto.TIMIDA -> { val w = sin(t * 3.4f); o[Q.GUI] = e * .30f; o[Q.LAD] = -e * .16f + .03f * w; o[Q.CAB] = .10f; o[Q.X] += .05f * w; o[Q.TOR] = .10f * w; o[Q.EST] -= .04f; manoI(o, .12f, -.56f + .03f * w, 1.16f); manoD(o, .12f, -.56f - .03f * w, 1.18f) }
        Gesto.RASCA -> { mano(.52f + .05f * sin(t * 17f), .86f, .62f); o[Q.LAD] = -e * .15f; o[Q.GUI] = -e * .08f; o[Q.CX] = e * .06f }
        Gesto.LADOS -> { val w = s(p); o[Q.LAD] = -.20f * w; o[Q.X] += .20f * w; o[Q.GUI] = .35f * w; o[Q.CX] = .12f * w; o[Q.FX] += .08f * w; brazoI(o, 1.1f + .35f * w, .2f, .2f); brazoD(o, 1.1f - .35f * w, .2f, .2f) }
        Gesto.PASITO -> { val u = p * 4f; val a = s(u / 2); o[Q.X] += .13f * a; o[Q.LAD] = -.13f * a; o[Q.CAD] = .20f * a; o[Q.Y] += .10f * abs(sin(PI.toFloat() * u)); o[Q.EST] += .05f * abs(sin(PI.toFloat() * u)) - .04f; brazoI(o, 1.25f + .55f * a, .3f, .6f); brazoD(o, 1.25f - .55f * a, .3f, .6f) }
        Gesto.BURBUJA -> { val a = ss(.03f, .30f, p) * (1 - ss(.36f, .46f, p)); val s2 = ss(.36f, .46f, p) * (1 - ss(.68f, .78f, p)); val f2 = ss(.70f, .78f, p) * (1 - ss(.86f, 1f, p)); val b = ss(.30f, .38f, p) * (1 - ss(.70f, .78f, p)); o[Q.EST] += .07f * a - .05f * s2 + .05f * f2; o[Q.CAB] = -.12f * a + .09f * s2 - .05f * f2; o[Q.CZ] = -.05f * a + .09f * s2; o[Q.Y] += .03f * a; dos(1.0f + .35f * a, .3f, .5f)
            o[Q.BW] = mez(o[Q.BW], .046f, b); o[Q.BH] = mez(o[Q.BH], .062f, b); o[Q.BS] = mez(o[Q.BS], 0f, b); o[Q.BO] = mez(o[Q.BO], 1f, b); o[Q.PA] = mez(o[Q.PA], .16f, b) }
        Gesto.PERSIGUE -> { val a = p * 2.1f * TAU; val k = 1 - ss(.78f, .9f, p); o[Q.GUI] = .34f * cos(a) * k; o[Q.CAB] = -.16f * sin(a) * k; o[Q.LAD] = .08f * sin(a); o[Q.FX] += .12f * cos(a) * k; o[Q.FY] += .08f * sin(a) * k; val z = ss(.74f, .84f, p) * (1 - ss(.93f, 1f, p)); if (z > 0f) { manoI(o, .14f, .30f, 1.24f, z); manoD(o, .14f, .30f, 1.24f, z); o[Q.Y] += .14f * z } }
        Gesto.ALUCINA -> { val k = ss(0f, .2f, p) * (1 - ss(.75f, 1f, p)); manoI(o, .52f, -.20f, 1.02f, k); manoD(o, .52f, -.20f, 1.02f, k); o[Q.EST] += .09f * k; o[Q.Y] += .04f * k; o[Q.CAB] = -.05f * k; o[Q.LAD] = .04f * sin(t * 12f) * k }
    }
}
/** Un salto entero: se agacha, sale estirada, vuela y cae aplastándose. */
private fun salto(o: FloatArray, p: Float, alto: Float) {
    val ag = ss(0f, .20f, p) * (1 - ss(.20f, .28f, p)); val a = ((p - .22f) / .50f).coerceIn(0f, 1f); val aire = 4 * a * (1 - a); val cae = ss(.70f, .73f, p) * exp(-max(p - .73f, 0f) * 15f)
    o[Q.Y] += alto * aire - .09f * ag - .06f * cae; o[Q.EST] += -.24f * ag + .18f * aire * (1 - .5f * a) - .26f * cae
    val b = 1.0f + 1.35f * aire - .25f * ag; o[Q.IE] = b; o[Q.DE] = b; o[Q.IC] = .2f; o[Q.DC] = .2f; o[Q.IHW] = 0f; o[Q.DHW] = 0f
}

// ---------------------------------------------------------------------------------------------------- las caras
/** La cara [c] en [o] (del sitio de la cara al brillo de los ojos: todo, siempre). [t]: segundos, para lo que late o tiembla. */
internal fun expresion(c: Cara, o: FloatArray, t: Float) {
    for (j in Q.FX until Q.AB) o[j] = 0f; o[Q.CAC] = 0f
    o[Q.OI] = 1f; o[Q.OD] = 1f; o[Q.PU] = 1f; o[Q.TI] = .10f; o[Q.TD] = .10f; o[Q.CA] = 1f; o[Q.BL] = 1f
    fun boca(w: Float, h: Float, s: Float, redonda: Float = 0f, x: Float = 0f) { o[Q.BW] = w; o[Q.BH] = h; o[Q.BS] = s; o[Q.BO] = redonda; o[Q.BX] = x }
    fun cejas(i: Float, d: Float, ti: Float, td: Float = ti, curva: Float = 0f) { o[Q.CI] = i; o[Q.CD] = d; o[Q.TI] = ti; o[Q.TD] = td; o[Q.CC] = curva }
    fun rie(a: Float, b: Float = a) { o[Q.RI] = a; o[Q.RD] = b }
    fun parpado(a: Float, inc: Float = 0f, mejilla: Float = 0f) { o[Q.PA] = a; o[Q.IN] = inc; o[Q.ME] = mejilla }
    when (c) {
        Cara.NEUTRA -> { boca(.105f, .040f, .85f) ; o[Q.ME] = .08f; cejas(.0f, .0f, .08f) }
        Cara.FELIZ -> { boca(.145f, .115f, .95f); parpado(0f, 0f, .26f); cejas(.022f, .022f, .10f, curva = .3f); o[Q.RU] = .22f }
        Cara.RISA -> { boca(.150f, .130f, .90f); rie(1f); cejas(.030f, .030f, .12f, curva = .4f); o[Q.RU] = .40f }
        Cara.CURIOSA -> { boca(.062f, .030f, .50f, x = .022f); cejas(.055f, -.012f, .22f, -.04f); o[Q.FR] = .12f; o[Q.PU] = 1.14f; o[Q.OI] = 1.06f }
        Cara.SORPRESA -> { boca(.070f, .135f, 0f, 1f); o[Q.OI] = 1.12f; o[Q.OD] = 1.12f; o[Q.PU] = .70f; cejas(.085f, .085f, .06f, curva = 1.2f); o[Q.FY] = .02f }
        Cara.AMOR -> { boca(.140f, .115f, .95f); o[Q.GL] = 1f + .0f * t; o[Q.RU] = .85f; cejas(.040f, .040f, .20f, curva = .6f); o[Q.FS] = .02f * sin(t * 9f) }
        Cara.ESTRELLAS -> { boca(.155f, .150f, .95f); o[Q.GL] = 1f; o[Q.RU] = .45f; cejas(.055f, .055f, .10f, curva = .6f) }
        Cara.GUINO -> { boca(.125f, .060f, .95f, x = .018f); rie(0f, 1f); parpado(0f, 0f, .15f); cejas(.045f, -.018f, .14f, .02f); o[Q.RU] = .35f; o[Q.FR] = -.07f }
        Cara.PICARA -> { boca(.120f, .028f, .85f, x = .032f); parpado(.34f, .16f, .12f); cejas(-.022f, .035f, -.18f, .06f); o[Q.RU] = .15f; o[Q.MX] = .12f }
        Cara.COOL -> { boca(.105f, .012f, .75f, x = .032f); o[Q.GA] = 1f; o[Q.OI] = .86f; o[Q.OD] = .86f; cejas(.030f, .060f, .02f); o[Q.FY] = .015f }
        Cara.SUENO -> { boca(.050f, .026f, .35f, .5f); parpado(.60f + .06f * sin(t * .9f), -.10f); cejas(-.010f, -.010f, .20f); o[Q.FY] = -.03f; o[Q.MY] = -.25f }
        Cara.DORMIDA -> { o[Q.OI] = 0f; o[Q.OD] = 0f; boca(.044f + .008f * sin(t * 1.05f), .054f + .018f * sin(t * 1.05f), 0f, 1f); cejas(-.030f, -.030f, .16f); o[Q.FY] = -.05f; o[Q.RU] = .18f }
        Cara.TRISTE -> { boca(.085f, .008f, -.85f); parpado(.10f, -.34f); cejas(.030f, .030f, .52f, curva = -.6f); o[Q.PU] = 1.16f; o[Q.BR] = .9f; o[Q.MY] = -.30f; o[Q.FY] = -.02f }
        Cara.MAREO -> { boca(.085f, .060f, -.25f, .35f, .01f * sin(t * 7f)); o[Q.GL] = 1f; cejas(.030f, .010f, .34f, .20f); o[Q.FR] = .08f * sin(t * 5f) }
        Cara.APRIETA -> { boca(.155f, .135f, .85f); o[Q.GL] = 1f; o[Q.RU] = .55f; cejas(.0f, .0f, -.05f); o[Q.FY] = .01f * sin(t * 30f) }
        Cara.ORGULLO -> { boca(.105f, .012f, .95f); rie(1f); cejas(.040f, .040f, .08f, curva = .3f); o[Q.FY] = .035f; o[Q.RU] = .20f; o[Q.CAC] = -.06f }
        Cara.PIENSA -> { boca(.050f, .006f, -.25f, 0f, .034f); o[Q.MX] = .55f + .10f * sin(t * .8f); o[Q.MY] = .55f; cejas(.055f, -.010f, .20f, -.12f); o[Q.FR] = .06f }
        Cara.CONCENTRADA -> { boca(.058f, .014f, .30f, .3f); parpado(.30f, .12f); cejas(-.028f, -.028f, -.14f) }
        Cara.GATUNA -> { boca(.10f, .02f, .8f); o[Q.BG] = 1f; parpado(0f, 0f, .16f); o[Q.PU] = 1.12f; cejas(.018f, .018f, .10f); o[Q.RU] = .45f }
        Cara.TIMIDA -> { boca(.060f, .016f, .75f, x = -.01f); o[Q.MX] = .42f; o[Q.MY] = -.42f; parpado(.16f, -.12f); cejas(.030f, .030f, .34f); o[Q.RU] = 1f; o[Q.FY] = -.02f }
        Cara.EXTASIS -> { boca(.170f, .195f, .90f); rie(1f); cejas(.060f, .060f, .14f, curva = .5f); o[Q.RU] = .35f; o[Q.FY] = .02f }
        Cara.ASOMBRO -> { boca(.100f, .105f, .55f, .35f); o[Q.OI] = 1.14f; o[Q.OD] = 1.14f; o[Q.PU] = 1.22f; o[Q.BR] = 1f; cejas(.072f, .072f, .10f, curva = .8f); o[Q.RU] = .20f }
        Cara.CANTA -> { val k = ss(.2f, .8f, sin(t * .7f)); boca(.115f, .055f, .55f, .30f); rie(k); cejas(.045f, .045f, .30f, curva = .5f); o[Q.RU] = .15f; o[Q.FR] = .06f * sin(t * 1.3f); o[Q.CAC] = -.05f }
        Cara.METAL -> { boca(.150f, .070f, .25f); o[Q.BT] = 1f; parpado(.26f, .42f, .10f); cejas(-.050f, -.050f, -.44f, curva = -.6f); o[Q.PU] = .86f }
        Cara.BESO -> { boca(.056f, .078f, 0f, 1f); rie(0f, 1f); cejas(.045f, .0f, .16f); o[Q.RU] = .7f }
    }
}
