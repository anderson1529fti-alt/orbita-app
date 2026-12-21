package __PACKAGE__

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** La postura: cada número, con su nombre. Los pasos de baile, los gestos y las caras escriben aquí; el núcleo los mezcla. */
internal object Q {
    // el cuerpo: sitio, giros (guiñada, cabeceo, ladeo), estirar (+) o aplastar (-), curvas, caderas y torsión
    const val X = 0; const val Y = 1; const val Z = 2; const val GUI = 3; const val CAB = 4; const val LAD = 5; const val EST = 6
    const val CX = 7; const val CAD = 8; const val CZ = 9; const val TOR = 10
    // los bracitos (izquierdo y derecho): cuánto suben (0 colgando, 1.57 en cruz, 3.1 arriba), adelante, doblados y largo
    const val IE = 11; const val IF = 12; const val IC = 13; const val IL = 14; const val DE = 15; const val DF = 16; const val DC = 17; const val DL = 18
    // la cara: sitio, ladeo y tamaño
    const val FX = 19; const val FY = 20; const val FR = 21; const val FS = 22
    // los ojos: abiertos, risa, adónde miran, pupila, párpado, su inclinación y la mejilla
    const val OI = 23; const val OD = 24; const val RI = 25; const val RD = 26; const val MX = 27; const val MY = 28; const val PU = 29
    const val PA = 30; const val IN = 31; const val ME = 32
    // las cejas: altura, inclinación, se ven, curva
    const val CI = 33; const val CD = 34; const val TI = 35; const val TD = 36; const val CA = 37; const val CC = 38
    // la boca: ancho, abierta, sonrisa, redonda, de lado, gatuna, dientes, lengua
    const val BW = 39; const val BH = 40; const val BS = 41; const val BO = 42; const val BX = 43; const val BG = 44; const val BT = 45; const val BL = 46
    // colorete, gafas, ojos de dibujo (corazón, estrella…) y brillo de los ojos
    const val RU = 47; const val GA = 48; const val GL = 49; const val BR = 50
    // el aro: luz, inclinación (dos) y tamaño
    const val AB = 51; const val AT = 52; const val AL = 53; const val AR = 54
    // las manos en un sitio de su cuerpo (izquierda y derecha: x, y, z) y cuánto manda eso sobre los ángulos del brazo
    const val IHX = 55; const val IHY = 56; const val IHZ = 57; const val IHW = 58; const val DHX = 59; const val DHY = 60; const val DHZ = 61; const val DHW = 62
    // el cabeceo que pide la cara, y los codos (con las manos en su sitio): cuánto se abren hacia fuera y hacia arriba
    const val CAC = 63; const val CDX = 64; const val CDY = 65
    const val N = 66
    /** Donde empieza la cara (lo de antes es cuerpo). */
    const val CARA = FX
}

/** Los géneros que baila de forma distinta (los nombres, los de Cerebro.GENRES). */
internal enum class Genero(val nombre: String) {
    REGUETON("reguetón"), TRAP("trap"), RAP("rap"), POP("pop"), ROCK("rock"), INDIE("indie"), ELECTRONICA("electrónica"), FLAMENCO("flamenco"),
    SALSA("salsa"), BACHATA("bachata"), CUMBIA("cumbia"), CORRIDOS("corridos"), RNB("r&b"), METAL("metal"), JAZZ("jazz"), CLASICA("clásica"),
    KPOP("k-pop"), LOFI("lo-fi"), PUNK("punk"), FOLK("folk"), BALADA("balada");
    companion object {
        fun de(n: String): Genero? = entries.firstOrNull { it.nombre == n }
        /** Si no se sabe el género, por cómo suena: su ritmo, su fuerza (0 a 1) y su brillo (0 a 1). */
        fun porSonido(bpm: Float, fuerza: Float, brillo: Float): Genero = when {
            bpm <= 0f -> POP
            fuerza < .30f && bpm < 100f -> BALADA
            fuerza < .34f -> INDIE
            bpm in 84f..102f && fuerza > .5f -> REGUETON
            bpm in 118f..132f && fuerza > .55f -> ELECTRONICA
            bpm > 150f && brillo > .55f && fuerza > .6f -> ROCK
            bpm in 60f..84f -> RNB
            else -> POP
        }
    }
}

/** Lo que le pasa en la app (y cómo reacciona). */
internal enum class Suceso { TOQUE, CARICIA, ME_GUSTA, YA_NO_GUSTA, SALTA, CANCION, EMPIEZA, PAUSA, LISTO, ERROR, BUSCA, SUBE, BAJA, SALUDA, BUENAS_NOCHES, DESPIERTA, MEZCLA, GOLPE_FUERTE, AGITA }

/**
 * 8.4 beta 16 · Mascota Nova v9: lo que hace en cada momento. Sin nada de Android (la vista previa usa este mismo
 * archivo): recibe la música, los toques y lo que pasa en la app, y deja en [P] los números para [MascotaMotor]
 * y en [parts] las partículas.
 *
 * Tres ideas:
 *  - La POSTURA que quiere ([Q]) sale de mezclar: estar tranquila, el paso de baile, el gesto y la cara.
 *  - El cuerpo no salta a esa postura: va con muelles, así que arranca, se pasa un poco y vuelve.
 *  - La gelatina tiembla sola: la cabeza llega tarde, los bracitos arrastran y la piel vibra como una gota
 *    (sus modos l = 2 y 3), por lo que se mueve el cuerpo. Nadie anima eso a mano.
 */
internal class MascotaNucleo {
    val P = FloatArray(Pn.N * 4); val parts = FloatArray(MascotaMotor.MAXP * 12); var nParts = 0; private set

    // ---------------------------------------------------------------------------------------------- lo que recibe
    /** Qué está haciendo Nova: 0 tranquila, 1 baila, 2 habla, 3 piensa (o trabaja), 4 duerme, 5 escucha. */
    var modo = 0
    /** La canción: su género, y el pulso en que va (los golpes desde el principio, con decimales); -1 si no se sabe. */
    var genero = Genero.POP
    var bpm = 0f; var pulso = -1.0
    /** Lo que suena ahora, de 0 a 1: bombo, bajo, caja, voz, platillos y todo. */
    var bBombo = 0f; var bBajo = 0f; var bCaja = 0f; var bVoz = 0f; var bAgudo = 0f; var bNivel = 0f
    /** La boca cuando habla (0 a 1). */
    var habla = 0f
    /** Movimientos suaves (ajustes de Órbita o del móvil): menos saltos y ninguna sacudida. */
    var suave = false
    /** El color de la portada: cuánto se gira el tono y cuánto color lleva. */
    var tono = 0f; var satur = 1f
    var claro = false
    /** De noche se le cierran los ojos; de 0 (de día) a 1. */
    var noche = 0f
    /** Lo que ocupa: medio ancho y medio alto del dibujo, en radios del cuerpo. */
    var campo = 2.35f

    // ---------------------------------------------------------------------------------------------- por dentro
    private var t = 0f; private val rnd = Azar(20261221)
    private val base = FloatArray(Q.N); private val pa = FloatArray(Q.N); private val pb = FloatArray(Q.N); private val ges = FloatArray(Q.N); private val car = FloatArray(Q.N)
    private val meta = FloatArray(Q.N); private val v = FloatArray(Q.N); private val dv = FloatArray(Q.N)
    private var hecho = false

    // el baile
    private var compas = 0.0; private var ultPulso = -1.0; private var pasoA = Paso.REBOTE; private var pasoB = Paso.REBOTE; private var cambio = 1f; private var tramo = -1L; private var desdeA = 0.0; private var desdeB = 0.0
    private val vistos = IntArray(4) { -1 }; private var baila = 0f; private var fuerza = .5f; private var golpe = 0f; private var antFase = 0f
    private var lento = 0f; private var rapido = 0f; private var ultDrop = -20f; private var espejoA = 1f; private var espejoB = 1f; private var genAnt = Genero.POP
    /** El paso que está bailando y cuántos lleva distintos (para las pruebas y la vista previa). */
    val paso: Paso get() = pasoB
    var pasoFijo: Paso? = null
    // los gestos y las caras
    private var gesto = Gesto.NADA; private var gestoT = 0f; private var gestoE = 1f; private val cola = ArrayDeque<Gesto>()
    var cara = Cara.NEUTRA; private set; private var caraHasta = 0f; private var caraSig = 0f; private var glifo = 0f; var caraFija: Cara? = null
    val haciendo: Gesto get() = gesto
    private var pes = 0f; private var pesCara = 0f
    // la mirada y el parpadeo
    private var mirX = 0f; private var mirY = 0f; private var mirHasta = 0f; private var mirSig = 0f; private var dedoHasta = -1f; private var dedoX = 0f; private var dedoY = 0f
    private var parp = 1f; private var parpT = -1f; private var parpSig = 1.5f; private var parpDob = false
    // la gelatina
    private var vx = 0f; private var vy = 0f; private var ax = 0f; private var ay = 0f; private var antX = 0f; private var antY = 0f; private var antV = 0f; private var antLad = 0f; private var vLad = 0f; private var aLad = 0f; private var antGui = 0f; private var vGui = 0f; private var aGui = 0f
    private val gel = FloatArray(12); private val dgel = FloatArray(12)
    private val mano = FloatArray(6); private val dmano = FloatArray(6); private var manoOk = false
    private val ondaD = floatArrayOf(0f, 1f, 0f); private var ondaA = 0f; private var ondaF = 0f
    private var incX = 0f; private var incY = 0f; private var toques = 0; private var ultToque = -9f; private var mareo = 0f; private var dormida = 0f
    // el aro, la estela, el suelo y el color
    private var aroG = 0f; private var aroX = 0f; private var aroZ = 0f; private var daroX = 0f; private var daroZ = 0f; private var aroR = 1f; private var daroR = 0f; private var aroOnda = 0f; private var daroOnda = 0f; private var aroGolpe = 0f; private var aroGolpeA = 0f; private var aroVuelta = 0f; private var aroPx = 0f; private var aroPy = 0f
    private var estA = 0f; private var estV = 0f; private var estI = 0f; private var estHasta = 0f; private var estSig = 6f; private var estInc = .3f; private var estLad = 0f; private var estN = 5f
    private var sueloR = 9f; private var sueloI = 0f; private val ace = floatArrayOf(.2f, .6f, 1f); private var aceI = 0f; private var destello = 0f; private val aceD = floatArrayOf(1f, .3f, .6f)
    private val R = FloatArray(9)

    // ---------------------------------------------------------------------------------------------- lo que pasa
    /** Le ha pasado algo ([x], [y]: dónde, en radios de su cuerpo; para los toques). */
    fun suceso(s: Suceso, x: Float = 0f, y: Float = 0f) {
        when (s) {
            Suceso.TOQUE -> toca(x, y)
            Suceso.CARICIA -> { mira(x, y, 1.2f); if (gesto != Gesto.MIMOS) haz(Gesto.MIMOS); empuja(x, y, .05f) }
            Suceso.ME_GUSTA -> { haz(if (rnd.f() < .6f) Gesto.CORAZON else Gesto.BESO); pon(Cara.AMOR, 3.2f); brota(3, 14, 1f, .34f, .62f); cometa(1.3f); luz(1f, .28f, .62f); golpeAro(1f) }
            Suceso.YA_NO_GUSTA -> { haz(Gesto.HOMBROS); pon(Cara.TRISTE, 1.8f) }
            Suceso.SALTA -> { pon(Cara.SORPRESA, .7f); haz(Gesto.SACUDE); golpeAro(.7f) }
            Suceso.CANCION -> { cambiaPaso(true); if (gesto == Gesto.NADA) haz(Gesto.ESCUCHA); pon(Cara.CURIOSA, 1.3f); cometa(1f); golpeAro(1f) }
            Suceso.EMPIEZA -> { haz(Gesto.VAMOS); pon(Cara.RISA, 1.6f); cometa(1.1f); golpeAro(1f) }
            Suceso.PAUSA -> { haz(Gesto.FRENA); pon(Cara.CURIOSA, 2.4f) }
            Suceso.LISTO -> { haz(Gesto.CELEBRA); pon(Cara.ESTRELLAS, 3.4f); brota(5, 60, 0f, 0f, 0f); cometa(1.6f); golpeAro(1.3f) }
            Suceso.ERROR -> { haz(Gesto.NIEGA); pon(Cara.MAREO, 2.2f); luz(1f, .45f, .15f) }
            Suceso.BUSCA -> { haz(Gesto.BUSCA); pon(Cara.CURIOSA, 2.2f) }
            Suceso.SUBE -> { pon(Cara.ASOMBRO, 1.1f); dv[Q.EST] += 1.1f; golpeAro(.9f); if (gesto == Gesto.NADA && modo != 1) haz(Gesto.ALUCINA) }
            Suceso.BAJA -> { pon(Cara.TIMIDA, 1.1f); dv[Q.EST] -= .8f }
            Suceso.SALUDA -> { haz(Gesto.SALUDA); pon(Cara.FELIZ, 2.6f) }
            Suceso.BUENAS_NOCHES -> { haz(Gesto.BOSTEZA); pon(Cara.SUENO, 3f) }
            Suceso.DESPIERTA -> { haz(Gesto.ESTIRA); pon(Cara.FELIZ, 2.6f) }
            Suceso.MEZCLA -> { haz(Gesto.GIRA); pon(Cara.COOL, 4f); cometa(1.3f) }
            Suceso.GOLPE_FUERTE -> drop()
            Suceso.AGITA -> { mareo = min(1f, mareo + .5f); if (mareo > .8f) { haz(Gesto.MAREA); pon(Cara.MAREO, 3f) } else pon(Cara.SORPRESA, .8f); for (i in 0 until 9) dgel[i] += (rnd.f() - .5f) * 1.4f }
        }
    }
    /** Hace un gesto ahora (si está con otro, después). */
    fun haz(g: Gesto) {
        if (suave && g.brusco) return
        if (gesto != Gesto.NADA && gestoT < gesto.dura * .72f) { if (cola.size < 2 && cola.lastOrNull() != g) cola.addLast(g); return }
        gesto = g; gestoT = 0f; gestoE = if (rnd.f() < .5f) -1f else 1f
    }
    /** Pone una cara un rato. */
    fun pon(c: Cara, dura: Float) { cara = c; caraHasta = t + dura }
    /** Mira hacia ahí (en radios de su cuerpo desde su centro) un rato. */
    fun mira(x: Float, y: Float, dura: Float) { dedoX = x; dedoY = y; dedoHasta = t + dura }
    /** La inclinación del móvil (en g): la gelatina se va hacia donde cae. */
    fun inclina(x: Float, y: Float) { incX = x.coerceIn(-1f, 1f); incY = y.coerceIn(-1f, 1f) }
    /** Una estela que le da un par de vueltas. */
    fun cometa(f: Float) {
        if (estI < .02f) { estA = rnd.f() * 6.28f; estInc = .22f + rnd.f() * .30f; estLad = (rnd.f() - .5f) * .9f; estN = (3f + 3f * min(f, 1.6f)).coerceAtMost(8f) }   // (si aún se ve, sigue la misma)
        estHasta = t + 1.5f + .5f * f; estV = 4.6f + f; estSig = t + 13f + rnd.f() * 9f
    }
    private fun luz(r: Float, g: Float, b: Float) { aceD[0] = r; aceD[1] = g; aceD[2] = b; destello = 1f }
    private fun golpeAro(f: Float) { daroR += .9f * f; daroOnda += 1.6f * f; aroGolpe = min(1.4f, aroGolpe + f); aroGolpeA = 0f }

    private fun empuja(x: Float, y: Float, f: Float) {
        val r = min(sqrt(x * x + y * y), .98f); val z = sqrt(1f - r * r); val k = if (r > 1e-3f) r / sqrt(x * x + y * y) else 1f
        ondaD[0] = x * k; ondaD[1] = y * k; ondaD[2] = z; ondaA = f; ondaF = 0f
        dgel[0] += -y * f * 9f; dgel[1] += (x * x - z * z) * f * 6f; dgel[2] += x * y * f * 14f; dgel[3] += y * z * f * 8f; dgel[4] += x * z * f * 8f; dgel[7] += f * 7f * x; dgel[8] += f * 6f
        dv[Q.X] -= x * f * 7f; dv[Q.LAD] += x * f * 5f; dv[Q.EST] -= f * 7f; dv[Q.Y] += f * 6f
    }
    private fun toca(x: Float, y: Float) {
        toques = if (t - ultToque < 1.6f) toques + 1 else 1; ultToque = t
        empuja(x, y, if (suave) .06f else .13f); mira(x, y, 1.6f); golpeAro(.8f); brota(1, 9, .55f, .92f, 1f); brota(2, 3, 1f, 1f, 1f)
        if (toques >= 6) { mareo = 1f; haz(Gesto.MAREA); pon(Cara.MAREO, 3.2f); toques = 0; return }
        if (toques >= 3) { haz(Gesto.COSQUILLAS); pon(Cara.APRIETA, 1.8f); return }
        when (rnd.n(9)) {
            0 -> { haz(Gesto.SALTA); pon(Cara.RISA, 1.6f) }
            1 -> { haz(Gesto.GIRA); pon(Cara.RISA, 1.9f) }
            2 -> { haz(Gesto.SALUDA); pon(Cara.FELIZ, 2.4f) }
            3 -> { haz(Gesto.COSQUILLAS); pon(Cara.APRIETA, 1.7f) }
            4 -> { pon(Cara.BESO, 1.1f); haz(Gesto.BESO); brota(3, 3, 1f, .4f, .7f) }
            5 -> { haz(Gesto.ASIENTE); pon(Cara.GATUNA, 2.2f) }
            6 -> { haz(Gesto.PALMAS); pon(Cara.FELIZ, 2.2f) }
            7 -> { haz(Gesto.TIMIDA); pon(Cara.TIMIDA, 2.2f) }
            else -> { pon(Cara.ASOMBRO, 1.6f); haz(Gesto.SALTA) }
        }
    }
    /** Cuando la canción rompe: salto, destello y estela. */
    private fun drop() {
        if (t - ultDrop < 9f) return; ultDrop = t
        haz(Gesto.VAMOS); pon(Cara.EXTASIS, 2.2f); cometa(1.8f); golpeAro(1.4f); brota(1, 26, .6f, .95f, 1f); brota(7, 10, .5f, .9f, 1f)
    }

    // ---------------------------------------------------------------------------------------------- un fotograma
    fun paso(dtR: Float) {
        val dt = dtR.coerceIn(0f, .1f); t += dt
        musica(dt)
        // 1 · la postura que quiere: tranquila…
        tranquila(base)
        for (i in 0 until Q.N) meta[i] = base[i]
        // …bailando (mezclando el paso que se va con el que llega)…
        if (baila > .002f) {
            val c = max(compas, 0.0) + ADELANTO * ritmo / 60.0; val i = (.55f + .45f * fuerza) * (if (suave) .6f else 1f)
            limpia(pa); limpia(pb)
            if (cambio < 1f) baile(pasoA, (c - desdeA).toFloat(), i, espejoA, pa)
            baile(pasoB, (c - desdeB).toFloat(), i, espejoB, pb)
            val k = suave5(cambio)
            for (j in 0 until Q.CARA) { val d = (pa[j] * (1 - k) + pb[j] * k) * amplio(j); meta[j] = meta[j] * (1 - baila * peso(j)) + d * baila }
            for (j in Q.AB..Q.AR) meta[j] += (pa[j] * (1 - k) + pb[j] * k) * baila
            for (j in Q.IHX..Q.CDY) if (j != Q.CAC) { val d = pa[j] * (1 - k) + pb[j] * k; meta[j] += (d - meta[j]) * baila }
            // la cara acompaña al paso: ladeos y hacia dónde va
            for (j in Q.FX..Q.FR) meta[j] += (pa[j] * (1 - k) + pb[j] * k) * baila
        }
        // …con su cara…
        ponCara(dt)
        // …y el gesto, si está haciendo uno
        gestos(dt)
        mirada(dt)
        // 2 · los muelles: de ahí a la postura de verdad
        if (!hecho) { for (i in 0 until Q.N) v[i] = meta[i]; hecho = true }
        muelles(dt); gelatina(dt); aro(dt); chispea(dt); escribe()
    }
    private fun limpia(a: FloatArray) { for (i in a.indices) a[i] = 0f }
    /** Lo que el baile sustituye de estar tranquila (los brazos y el cuerpo enteros; el ladeo de siempre se queda un poco). */
    private fun peso(j: Int): Float = when (j) { Q.LAD -> .75f; Q.EST, Q.Y -> .8f; else -> 1f }
    /** Los bailes, un poco exagerados: se la ve pequeña en la pantalla y se tiene que entender de lejos. */
    private fun amplio(j: Int): Float = when (j) { Q.X -> 1.18f; Q.Y -> 1.22f; Q.EST -> 1.45f; Q.LAD, Q.CAD, Q.CX -> 1.28f; Q.TOR -> 1.10f; Q.CAB -> 1.15f; else -> 1f }

    // ---------------------------------------------------------------------------------------------- la música
    private fun musica(dt: Float) {
        val quiere = if (modo == 1) 1f else 0f; baila += (quiere - baila) * (1 - exp(-dt / (if (quiere > baila) .35f else .55f)))
        val f = if (modo == 1) (.25f + .85f * max(bNivel, .55f * bBombo + .35f * bBajo)).coerceIn(.2f, 1f) else .3f; fuerza += (f - fuerza) * (1 - exp(-dt / 1.2f))
        lento += (bNivel - lento) * (1 - exp(-dt / 4f)); rapido += (bNivel - rapido) * (1 - exp(-dt / .25f))
        if (modo == 1 && rapido > .55f && rapido > lento * 1.45f + .08f && bBombo > .5f && t - ultDrop > 12f && t > 4f) drop()
        // el reloj del baile: el pulso de la canción, si se sabe; si no, uno propio que se acerca a los golpes
        val b = if (bpm > 20f) bpm else 104f; val k = if (b > 152f) .5 else if (b < 62f) 2.0 else 1.0; ritmo = b * k.toFloat()
        if (pulso >= 0) { val p = pulso * k; val salto = p - compas; if (abs(salto) > 1.2 || ultPulso < 0) { compas = p; desdeA = floor(p / 8) * 8; desdeB = desdeA; tramo = -1 } else compas += salto * .5 + 0.0; ultPulso = pulso; compas = max(compas, p - .5) }
        else { compas += dt * b / 60.0 * k; ultPulso = -1.0 }
        val fase = (compas - floor(compas)).toFloat()
        if (modo == 1) { if (fase < antFase - .5f || golpeN) { golpe = 1f; golpeN = false; golpes++; if (golpes % 4 == 0) aroGolpe = min(1.2f, aroGolpe + .55f).also { aroGolpeA = 0f } } }
        antFase = fase; golpe *= exp(-dt * 6.2f)
        if (modo == 1) cambiaPaso(false)
        if (genero != genAnt) { genAnt = genero; if (modo == 1) cambiaPaso(true) }
        cambio = min(1f, cambio + dt * (b / 60f * k.toFloat()) / .9f)
    }
    private var golpeN = false; private var ritmo = 104f; var golpes = 0; private set

    /** Cada ocho golpes, otro paso de los de su género (sin repetir los últimos). */
    private fun cambiaPaso(ya: Boolean) {
        val n = floor(compas / 8 + 1e-6).toLong()
        val fijo = pasoFijo; if (fijo != null) { if (pasoB != fijo) { pasoA = pasoB; desdeA = desdeB; espejoA = espejoB; pasoB = fijo; desdeB = floor(compas / 8) * 8; cambio = 0f; tramo = n }; if (n != tramo) { tramo = n; espejoB = -espejoB; desdeB = n * 8.0; pasoA = pasoB; cambio = 1f }; return }
        if (n == tramo && !ya) return
        val primero = tramo == -1L && !ya; tramo = n
        val l = Estilo.de(genero).pasos; var p = l[rnd.n(l.size)]; var i = 0
        // que no repita y que vaya con lo fuerte que suena: tranquila en lo suave, a tope en el estribillo
        while (i < 18 && ((p.ordinal in vistos) || (i < 9 && ((fuerza < .42f && p.brio == 2) || (fuerza > .78f && p.brio == 0))))) { p = l[rnd.n(l.size)]; i++ }
        for (j in vistos.size - 1 downTo 1) vistos[j] = vistos[j - 1]; vistos[0] = p.ordinal
        pasoA = pasoB; desdeA = desdeB; espejoA = espejoB; pasoB = p; desdeB = n * 8.0; espejoB = if (rnd.f() < .5f) -1f else 1f; cambio = if (primero) 1f else 0f
    }

    // ---------------------------------------------------------------------------------------------- tranquila
    private fun tranquila(o: FloatArray) {
        val s = sin(t * 1.55f); val d = if (modo == 4) .55f else 1f
        o[Q.X] = .030f * sin(t * .53f); o[Q.Y] = .045f * s * d; o[Q.Z] = 0f
        o[Q.GUI] = .10f * sin(t * .41f + 1f) + .05f * sin(t * .97f); o[Q.CAB] = .02f * sin(t * .8f); o[Q.LAD] = .13f + .045f * sin(t * .62f)
        o[Q.EST] = .022f * sin(t * 1.55f + .8f) * d; o[Q.CX] = .03f * sin(t * .71f); o[Q.CAD] = .03f * sin(t * .9f + 2f); o[Q.CZ] = 0f; o[Q.TOR] = .05f * sin(t * .5f)
        o[Q.IE] = .92f + .10f * sin(t * 1.55f + .6f) + .06f * sin(t * .83f); o[Q.IF] = .10f; o[Q.IC] = -.42f + .12f * sin(t * 1.1f); o[Q.IL] = 1f
        o[Q.DE] = .92f + .10f * sin(t * 1.55f + .2f) + .06f * sin(t * .77f + 2f); o[Q.DF] = .10f; o[Q.DC] = -.42f + .12f * sin(t * 1.04f + 1f); o[Q.DL] = 1f
        for (i in Q.FX until Q.N) o[i] = 0f
        manosEnSuSitio(o); o[Q.AT] = .03f * sin(t * .6f); o[Q.AL] = .02f * sin(t * .47f + 1f); o[Q.FS] = 1.10f; o[Q.FY] = .05f
        when (modo) {
            2 -> { // hablando: gesticula con una mano y otra, asiente
                val a = sin(t * 2.3f); val b = sin(t * 1.7f + 1f); o[Q.IE] += .30f + .35f * a; o[Q.IF] = .5f + .25f * b; o[Q.IC] = .35f + .3f * a; o[Q.DE] += .35f - .30f * a; o[Q.DF] = .5f - .25f * b; o[Q.DC] = .35f - .3f * b
                o[Q.CAB] += .05f * sin(t * 3.1f) + .05f * habla; o[Q.LAD] += .05f * sin(t * 1.3f); o[Q.EST] += .03f * habla; o[Q.GUI] += .10f * b
            }
            3 -> { // pensando: una mano en la barbilla, ladeada, mirando arriba
                o[Q.DHX] = .20f + .02f * sin(t * 2.6f); o[Q.DHY] = -.52f + .015f * sin(t * 2.6f); o[Q.DHZ] = 1.18f; o[Q.DHW] = 1f; o[Q.IE] = .95f; o[Q.IF] = .45f; o[Q.IC] = .7f; o[Q.LAD] += -.16f + .05f * sin(t * .9f); o[Q.GUI] += .16f; o[Q.CAB] -= .08f; o[Q.AB] = .5f
            }
            4 -> { // dormida: baja, blandita, respira hondo
                val r = sin(t * 1.05f); o[Q.Y] = -.10f + .03f * r; o[Q.EST] = -.075f + .045f * r; o[Q.LAD] = .24f + .02f * r; o[Q.CAB] = .16f; o[Q.IE] = .50f; o[Q.DE] = .50f; o[Q.IC] = -.6f; o[Q.DC] = -.6f; o[Q.GUI] = .05f * r; o[Q.AB] = -.35f
            }
            5 -> { o[Q.DHX] = .94f; o[Q.DHY] = .26f; o[Q.DHZ] = .50f; o[Q.DHW] = 1f; o[Q.LAD] -= .20f; o[Q.GUI] += .12f; o[Q.CAB] += .04f; o[Q.EST] += .02f }
        }
    }

    // ---------------------------------------------------------------------------------------------- la cara
    private fun ponCara(dt: Float) {
        val est = Estilo.de(genero)
        if (t > caraHasta) {
            // sin nada especial: la del momento, y de vez en cuando otra (que no parezca una foto)
            if (t > caraSig) {
                caraSig = t + 2.6f + rnd.f() * 3.6f
                cara = when (modo) {
                    1 -> est.caras[rnd.n(est.caras.size)]
                    2 -> if (rnd.f() < .30f) Cara.FELIZ else if (rnd.f() < .3f) Cara.CURIOSA else Cara.NEUTRA
                    3 -> if (rnd.f() < .75f) Cara.PIENSA else Cara.CONCENTRADA
                    4 -> Cara.DORMIDA
                    5 -> if (rnd.f() < .6f) Cara.CURIOSA else Cara.ORGULLO
                    else -> { val r = rnd.f(); if (noche > .5f && r < .45f) Cara.SUENO else if (r < .50f) Cara.NEUTRA else if (r < .72f) Cara.FELIZ else if (r < .82f) Cara.CURIOSA else if (r < .90f) Cara.GATUNA else if (r < .96f) Cara.PICARA else Cara.ORGULLO }
                }
            }
            if (modo == 4) cara = Cara.DORMIDA else if (modo == 3 && cara != Cara.PIENSA && cara != Cara.CONCENTRADA) cara = Cara.PIENSA else if (modo != 4 && cara == Cara.DORMIDA) { cara = Cara.NEUTRA; caraSig = 0f }
        } else caraSig = t + .3f
        val c = caraFija ?: cara; expresion(c, car, t)
        // los ojos de dibujo: si toca otro distinto, primero se va el que hay
        if (c.glifo > 0 && c.glifo.toFloat() != glifo) { if (v[Q.GL] < .10f) glifo = c.glifo.toFloat() else car[Q.GL] = 0f }
        // canta con la voz de la canción; habla con la suya
        if (modo == 1 && c.canta) { val a = (bVoz * 1.5f - .25f).coerceIn(0f, 1f) * (.65f + .35f * sin(t * 9f)); car[Q.BH] = max(car[Q.BH], .02f + .15f * a); car[Q.BO] = max(car[Q.BO], .55f * a) }
        if (modo == 2) { car[Q.BH] = .015f + .15f * habla; car[Q.BO] = max(car[Q.BO], .30f + .35f * sin(t * 7f) * habla); car[Q.BW] = .125f + .025f * sin(t * 5f) }
        for (j in Q.FX until Q.AB) meta[j] = if (j <= Q.FR) meta[j] + car[j] else car[j]
        meta[Q.FS] = 1.10f + car[Q.FS]; meta[Q.FY] = meta[Q.FY]
        meta[Q.CAB] += car[Q.CAC]
    }

    // ---------------------------------------------------------------------------------------------- los gestos
    private fun gestos(dt: Float) {
        if (gesto == Gesto.NADA) { if (cola.isNotEmpty()) { gesto = cola.removeFirst(); gestoT = 0f }; if (gesto == Gesto.NADA) { pes = max(0f, pes - dt * 6f); ocio(); return } }
        val antes = gestoT / gesto.dura; gestoT += dt; val d = gesto.dura; val p = (gestoT / d).coerceIn(0f, 1f)
        if (gesto == Gesto.BURBUJA && antes < .5f && p >= .5f) pompa()
        for (i in 0 until Q.N) ges[i] = meta[i]
        val w = suave5((gestoT / .16f).coerceIn(0f, 1f)) * suave5(((d - gestoT) / .26f).coerceIn(0f, 1f))
        haceGesto(gesto, p, gestoT, gestoE, ges)
        for (i in 0 until Q.N) meta[i] += (ges[i] - meta[i]) * w
        if (gestoT >= d) { gesto = Gesto.NADA; gestoT = 0f }
    }
    private var ocioSig = 7f
    /** Si no pasa nada, cada tanto hace algo por su cuenta. */
    private fun ocio() {
        if (t < ocioSig || modo == 4 || modo == 1 || modo == 2) { if (modo != 0 && modo != 3) ocioSig = max(ocioSig, t + 4f); return }
        ocioSig = t + 6f + rnd.f() * 7f; if (suave) return
        if (modo == 3) { haz(if (rnd.f() < .5f) Gesto.RASCA else Gesto.ASIENTE); return }
        when (rnd.n(if (noche > .5f) 11 else 9)) {
            0 -> { haz(Gesto.SALUDA); pon(Cara.FELIZ, 2.4f) }; 1 -> { haz(Gesto.SALTA); pon(Cara.RISA, 1.5f) }; 2 -> haz(Gesto.LADOS); 3 -> { haz(Gesto.GIRA); pon(Cara.FELIZ, 1.8f) }
            4 -> { haz(Gesto.ESTIRA); pon(Cara.ORGULLO, 1.8f) }; 5 -> { haz(Gesto.PASITO); pon(Cara.GATUNA, 2.4f) }; 6 -> { haz(Gesto.BURBUJA); pon(Cara.CONCENTRADA, 1.4f) }; 7 -> cometa(1f); 8 -> { haz(Gesto.PERSIGUE); pon(Cara.CURIOSA, 2.4f) }
            else -> { haz(Gesto.BOSTEZA); pon(Cara.SUENO, 2.6f) }
        }
    }

    // ---------------------------------------------------------------------------------------------- mirada y parpadeo
    private fun mirada(dt: Float) {
        if (t < dedoHasta) { mirX = (dedoX * .75f).coerceIn(-1f, 1f); mirY = (dedoY * .75f).coerceIn(-1f, 1f); mirSig = t + .5f }
        else if (t > mirSig) {
            mirSig = t + .7f + rnd.f() * 2.4f; val r = rnd.f()
            if (r < .45f) { mirX = 0f; mirY = 0f } else { mirX = (rnd.f() - .5f) * 1.5f; mirY = (rnd.f() - .4f) * .9f }
            if (abs(mirX) > .55f && rnd.f() < .5f && parpT < 0) parpT = 0f
        }
        val mano = car[Q.MX] != 0f || car[Q.MY] != 0f; val k = if (mano) .25f else 1f
        meta[Q.MX] += mirX * k; meta[Q.MY] += mirY * k
        // la cabeza va detrás de los ojos
        val d = if (t < dedoHasta) 1.7f else 1f
        meta[Q.FX] += mirX * .07f * d * k; meta[Q.FY] += mirY * .05f * d * k; meta[Q.GUI] += mirX * .10f * d * k; meta[Q.CAB] -= mirY * .06f * d * k
        if (parpT < 0) { if (t > parpSig) { parpT = 0f; parpDob = rnd.f() < .18f } } else {
            parpT += dt; parp = if (parpT < .06f) 1f - parpT / .06f else if (parpT < .085f) 0f else min(1f, (parpT - .085f) / .12f)
            if (parpT > .205f) { parp = 1f; parpT = -1f; if (parpDob) { parpDob = false; parpSig = t + .06f } else parpSig = t + 1.8f + rnd.f() * 3.8f }
        }
    }

    // ---------------------------------------------------------------------------------------------- los muelles
    /** Cada parte con su muelle: frecuencia (Hz) y freno. El cuerpo pesa, los ojos no. */
    private fun muelles(dt: Float) {
        val n = max(1, (dt / .009f + .5f).toInt()); val h = dt / n
        // una vuelta entera es la misma postura: siempre por el camino corto (al acabar un giro no se desenrolla)
        val vu = round((meta[Q.GUI] - v[Q.GUI]) / TAU) * TAU; if (vu != 0f) { v[Q.GUI] += vu; antGui += vu }
        for (i in 0 until Q.N) {
            val f: Float; val z: Float
            when {
                i <= Q.Z -> { f = 4.6f; z = .62f }
                i <= Q.LAD -> { f = 4.0f; z = .60f }
                i == Q.EST -> { f = 5.6f; z = .42f }
                i <= Q.TOR -> { f = 3.8f; z = .50f }
                i <= Q.DL -> { f = 3.7f; z = .66f }
                i <= Q.FS -> { f = 4.2f; z = .74f }
                i == Q.MX || i == Q.MY -> { f = 7.5f; z = .95f }
                i <= Q.ME -> { f = 6.2f; z = .82f }
                i <= Q.CC -> { f = 5f; z = .64f }
                i == Q.BH || i == Q.BO -> { f = 8.5f; z = .74f }
                i <= Q.BL -> { f = 5.8f; z = .74f }
                i == Q.GA -> { f = 2.6f; z = .60f }
                i == Q.GL -> { f = 4.6f; z = .50f }
                i >= Q.IHX -> { f = 3.8f; z = .74f }
                else -> { f = 3.2f; z = .8f }
            }
            val w = 6.2832f * f; val a = w * w; val c = 2 * z * w; var x = v[i]; var y = dv[i]; val m = meta[i]
            for (j in 0 until n) { y += (a * (m - x) - c * y) * h; x += y * h }
            if (y.isNaN() || abs(x) > 60f) { x = m; y = 0f }
            v[i] = x; dv[i] = y
        }
    }

    /** La gelatina: lo de arriba llega tarde, la piel vibra como una gota y las manos arrastran. */
    private fun gelatina(dt: Float) {
        if (dt < 1e-5f) return; val k = 1 - exp(-dt / .022f)
        val nx = (v[Q.X] - antX) / dt; val ny = (v[Q.Y] - antY) / dt; antX = v[Q.X]; antY = v[Q.Y]
        val x2 = vx + (nx - vx) * k; val y2 = vy + (ny - vy) * k; ax += ((x2 - vx) / dt - ax) * k; ay += ((y2 - vy) / dt - ay) * k; vx = x2; vy = y2
        val nl = (v[Q.LAD] - antLad) / dt; antLad = v[Q.LAD]; val l2 = vLad + (nl - vLad) * k; aLad += ((l2 - vLad) / dt - aLad) * k; vLad = l2
        val ng = (v[Q.GUI] - antGui) / dt; antGui = v[Q.GUI]; val g2 = vGui + (ng - vGui) * k; aGui += ((g2 - vGui) / dt - aGui) * k; vGui = g2
        val fx = (-ax).coerceIn(-30f, 30f); val fy = (-ay).coerceIn(-40f, 40f); val fl = (-aLad).coerceIn(-60f, 60f); val fg = (-aGui).coerceIn(-90f, 90f)
        // 0 y², 1 x²-z², 2 xy, 3 yz, 4 xz · 5 y³, 6 x³, 7 xyz · 8 cabeza x, 9 cabeza z, 10 caderas, 11 (libre)
        muelle(0, 2.7f, .16f, fy * .16f + golpe * 1.2f * fuerza, dt); muelle(1, 2.6f, .17f, fx * .05f + abs(vGui) * .12f, dt); muelle(2, 2.5f, .15f, fx * .30f + fl * .05f, dt)
        muelle(3, 2.7f, .17f, -fy * .03f, dt); muelle(4, 2.4f, .16f, fg * .035f, dt); muelle(5, 4.7f, .13f, fy * .20f, dt); muelle(6, 4.9f, .13f, fx * .16f, dt); muelle(7, 4.6f, .13f, fg * .03f + fl * .03f, dt)
        muelle(8, 2.05f, .20f, fx * 1.05f - fl * .32f + incX * 26f, dt); muelle(9, 2.0f, .22f, -v[Q.CAB] * 2f + incY * 10f, dt); muelle(10, 2.6f, .26f, fx * .35f, dt)
        for (i in 0..7) gel[i] = gel[i].coerceIn(-.16f, .16f); gel[8] = gel[8].coerceIn(-.42f, .42f); gel[9] = gel[9].coerceIn(-.35f, .35f); gel[10] = gel[10].coerceIn(-.3f, .3f)
        ondaF += dt * 3.4f; ondaA *= exp(-dt * 1.9f); if (ondaF > 4.2f) ondaA = 0f
        mareo = max(0f, mareo - dt * .12f); dormida = (dormida + dt / (if (modo == 4) 1.6f else -.5f)).coerceIn(0f, 1f)
    }
    private fun muelle(i: Int, f: Float, z: Float, empuje: Float, dt: Float) {
        val w = 6.2832f * f; val n = max(1, (dt / .010f + .5f).toInt()); val h = dt / n; var x = gel[i]; var y = dgel[i]
        for (j in 0 until n) { y += (-w * w * x - 2 * z * w * y + empuje) * h; x += y * h }
        if (y.isNaN()) { x = 0f; y = 0f }; gel[i] = x; dgel[i] = y
    }

    // ---------------------------------------------------------------------------------------------- el aro, la estela y el suelo
    private fun aro(dt: Float) {
        val k = 6.2832f * 1.5f; val c = 2 * .32f * k
        // el aro flota: sigue al cuerpo tarde y se bambolea, como un aro de verdad en el agua
        val mx = v[Q.LAD] * .95f + v[Q.AL] + .02f * sin(t * .8f); val mz = .20f + v[Q.AT] + .025f * sin(t * .66f + 1f) - vy * .035f
        daroZ += (k * k * (mx - aroZ) - c * daroZ) * dt; aroZ += daroZ * dt; daroX += (k * k * (mz - aroX) - c * daroX) * dt; aroX += daroX * dt
        val s = 1 - exp(-dt / .11f); aroPx += (v[Q.X] - aroPx) * s; aroPy += (v[Q.Y] - aroPy) * s
        val w = 6.2832f * 2.6f; daroR += (w * w * (1f + v[Q.AR] + .012f * golpe - aroR) - 2 * .28f * w * daroR) * dt; aroR += daroR * dt
        val u = 6.2832f * 2.2f; daroOnda += (-u * u * aroOnda - 2 * .16f * u * daroOnda + golpe * fuerza * 1.6f) * dt; aroOnda += daroOnda * dt; aroOnda = aroOnda.coerceIn(-.16f, .16f)
        aroG += dt * (.55f + 1.9f * baila * (.4f + fuerza)); aroGolpe *= exp(-dt * 1.9f); aroGolpeA += dt * 3.6f; aroVuelta += dt
        // la estela
        if (estHasta > t) estI += (1f - estI) * (1 - exp(-dt / .18f)) else estI *= exp(-dt / .32f); if (estI < .003f) estI = 0f; estA += estV * dt
        if (t > estSig) { if (modo != 4 && !suave) cometa(if (modo == 1) .7f + .6f * fuerza else .6f); estSig = t + (if (modo == 1) 9f else 16f) + rnd.f() * 8f }
        // al caer, un aro en el suelo
        sueloR += dt * 2.3f; sueloI *= exp(-dt * 2.4f); if (antV < -1.1f && vy > antV + .25f && vy > -1f && sueloI < .15f && v[Q.Y] < .06f) { sueloR = .25f; sueloI = min(1f, -antV * .42f) }; if (vy < antV || vy > -.2f) antV = vy
        // el color de cada género, muy poco, en el aro y las chispas; y el destello de lo que pasa
        val e = Estilo.de(genero); destello = max(0f, destello - dt * .55f); val q = 1 - exp(-dt / .9f); val d = suave5(min(1f, destello * 1.6f))
        for (i in 0..2) { val m = if (d > .02f) aceD[i] else e.color[i]; ace[i] += (m - ace[i]) * (if (d > .02f) 1 - exp(-dt / .08f) else q) }
        val ai = if (d > .02f) .95f * d else .42f * baila; aceI += (ai - aceI) * (1 - exp(-dt / .22f))
    }

    // ---------------------------------------------------------------------------------------------- las partículas
    // cada una: x y z tamaño · qué giro luz desenfoque · r g b suyo | y su velocidad, giro, vida y edad aparte
    private val M = MascotaMotor.MAXP; private val pv = FloatArray(M * 8); private var viva = BooleanArray(M); private val pd = FloatArray(M * 12); private var hechas = false; private var emite = 0f; private var emN = 0f
    private fun nace(tipo: Int, x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, vida: Float, r: Float, g: Float, b: Float, u: Float = rnd.f()) {
        for (i in FIJAS until M) if (!viva[i]) {
            viva[i] = true; val a = i * 12; val c = i * 8
            pd[a] = x; pd[a + 1] = y; pd[a + 2] = z; pd[a + 3] = s; pd[a + 4] = tipo.toFloat(); pd[a + 5] = if (tipo == 3 || tipo == 4 || tipo == 6) (rnd.f() - .5f) * .5f else if (tipo == 5) rnd.f() * 6.28f else 0f; pd[a + 6] = 0f; pd[a + 7] = 0f
            pd[a + 8] = r; pd[a + 9] = g; pd[a + 10] = b; pd[a + 11] = u
            pv[c] = vx; pv[c + 1] = vy; pv[c + 2] = vz; pv[c + 3] = vida; pv[c + 4] = 0f; pv[c + 5] = s; pv[c + 6] = if (tipo == 5) (rnd.f() - .5f) * 6f else (rnd.f() - .5f) * .8f; pv[c + 7] = rnd.f() * 6.28f
            return
        }
    }
    /** Le salen [n] de esas (1 destellos, 2 burbujas, 3 corazones, 4 notas, 5 confeti, 6 zzz, 7 rayas) desde el cuerpo. */
    fun brota(tipo: Int, n: Int, r: Float, g: Float, b: Float) {
        for (i in 0 until n) {
            val a = rnd.f() * 6.2832f; val f = .85f + .35f * rnd.f(); val c = cos(a); val s = sin(a); val px = v[Q.X]; val py = v[Q.Y]
            when (tipo) {
                1 -> { val w = 1.2f + 2.2f * rnd.f(); nace(1, px + c * f, py + s * f, .3f, .05f + .09f * rnd.f(), c * w, s * w + .4f, (rnd.f() - .3f) * .8f, .7f + .8f * rnd.f(), r, g, b) }
                2 -> nace(2, px + c * f, py + s * f * .8f, .5f, .04f + .06f * rnd.f(), c * .5f, .5f + .5f * rnd.f(), .1f, 2f + 1.6f * rnd.f(), 1f, 1f, 1f)
                3 -> nace(3, px + c * f * .9f, py + abs(s) * .7f, .6f, .07f + .08f * rnd.f(), c * (.5f + .7f * rnd.f()), .9f + .8f * rnd.f(), .2f, 1.4f + 1.1f * rnd.f(), r, g, b)
                4 -> nace(4, px + (if (c > 0) 1f else -1f) * f, py + .35f + .5f * abs(s), .5f, .11f + .05f * rnd.f(), c * .35f, .55f + .35f * rnd.f(), .1f, 1.8f + .9f * rnd.f(), r, g, b, if (rnd.f() < .5f) 0f else 1f)
                5 -> { val h = rnd.n(6); nace(5, px + c * .6f, py + .5f, .5f + .4f * rnd.f(), .035f + .035f * rnd.f(), c * (.6f + 1.4f * rnd.f()), 1.6f + 2.2f * rnd.f(), (rnd.f() - .2f) * 1.2f, 2.2f + 1.3f * rnd.f(), CONFETI[h * 3], CONFETI[h * 3 + 1], CONFETI[h * 3 + 2]) }
                6 -> nace(6, px + .55f, py + .95f, .4f, .07f + .05f * rnd.f(), .16f, .30f, 0f, 2.8f, .55f, .85f, 1f)
                7 -> { val w = 3.4f + 1.5f * rnd.f(); nace(7, px + c * 1.1f, py + s * 1.1f, .2f, .16f + .1f * rnd.f(), c * w, s * w, 0f, .38f, r, g, b); }
            }
        }
    }
    /** Una pompa que sale de su boca y sube. */
    private fun pompa() {
        val z = 1.08f; val y = -.26f + v[Q.FY]; val x = v[Q.FX]
        nace(2, R[0] * x + R[1] * y + R[2] * z + v[Q.X], R[3] * x + R[4] * y + R[5] * z + v[Q.Y], .9f, .17f, (rnd.f() - .3f) * .35f, .42f, .25f, 3.6f, 1f, 1f, 1f)
    }
    private fun chispea(dt: Float) {
        if (!hechas) { hechas = true; ambiente() }
        val g = golpe * fuerza * baila; val px = v[Q.X]; val py = v[Q.Y]
        // las de siempre: flotan alrededor en órbitas lentas; con el golpe se abren y con el baile giran más deprisa
        for (i in 0 until FIJAS) {
            val a = i * 12; val c = i * 8; val w = pv[c + 1] * (1f + 1.6f * baila * fuerza) * (if (modo == 4) .45f else 1f); if (i >= BURB) pv[c] += w * dt; pv[c + 4] += ((if (i < BURB) .10f else .17f) * g - pv[c + 4]) * (1 - exp(-dt / (if (g > pv[c + 4]) .05f else .35f)))
            val r = pv[c + 2] * (1f + pv[c + 4]); val an = if (i < BURB) pv[c] + .30f * sin(t * pv[c + 1] * 3f + pv[c + 7]) + .10f * sin(t * .53f + i) else pv[c]; val ca = cos(an); val sa = sin(an); val inc = pv[c + 3]; val y = sa * r; val ff = pv[c + 7]
            pd[a] = ca * r + px * .35f + .04f * sin(t * .9f + ff); pd[a + 1] = y * sin(inc) * .92f + pv[c + 5] + py * .25f + .05f * sin(t * .7f + ff * 2f) - incY * .05f; pd[a + 2] = y * cos(inc)
            val z = pd[a + 2]; val tw = .5f + .5f * sin(t * (1.2f + pv[c + 6]) + ff * 3f)
            if (i < BURB) { // (x, y: su sitio alrededor; z: unas delante y otras detrás)
                pd[a] = ca * r + px * .45f; pd[a + 1] = sa * r * .93f + py * .30f + .07f * sin(t * .8f + ff * 2f) - incY * .05f; pd[a + 2] = pv[c + 5] + .12f * sin(t * .4f + ff) }
            if (i < BURB) { pd[a + 3] = pv[c + 6] * (1f + .05f * sin(t * 1.3f + ff) + .12f * g); pd[a + 6] = 1f - .45f * smooth(-.3f, -1.6f, z); pd[a + 7] = 0f }
            else { val lejos = smooth(.1f, 1.7f, abs(z)); pd[a + 3] = (.016f + .030f * pv[c + 6] * pv[c + 6]) * (1f + .9f * lejos + .35f * g); pd[a + 6] = (.45f + .65f * tw) * (1f - .35f * lejos) * (1f + .6f * g + .5f * bAgudo * baila); pd[a + 7] = lejos }
        }
        // las que nacen y se van
        for (i in FIJAS until M) if (viva[i]) {
            val a = i * 12; val c = i * 8; pv[c + 4] += dt; val u = pv[c + 4] / pv[c + 3]; if (u >= 1f) { viva[i] = false; continue }
            val tipo = pd[a + 4].toInt(); var x = pv[c]; var y = pv[c + 1]
            when (tipo) {
                5 -> { y -= 3.4f * dt; val f = exp(-dt * 1.1f); x *= f; y = max(y * f, -.75f); x += sin(t * 5f + pv[c + 7]) * dt * 1.6f }
                3, 4, 6 -> { x += sin(t * 2.6f + pv[c + 7]) * dt * .8f; val f = exp(-dt * .9f); x *= f; y = y * f + .30f * dt }
                2 -> { x += sin(t * 2f + pv[c + 7]) * dt * .3f; y += .10f * dt }
                1 -> { val f = exp(-dt * 2.6f); x *= f; y = y * f - .35f * dt }
                else -> { val f = exp(-dt * 3f); x *= f; y *= f }
            }
            pv[c] = x; pv[c + 1] = y; pd[a] += x * dt; pd[a + 1] += y * dt; pd[a + 2] += pv[c + 2] * dt; pd[a + 5] += pv[c + 6] * dt * (if (tipo == 5) 1f else sin(t * 3f + pv[c + 7]))
            if (tipo == 7) { pd[a + 5] = atan(y, x) }
            val sale = smooth(0f, .12f, u); val va = 1f - smooth(.62f, 1f, u); pd[a + 6] = sale * va * (if (tipo == 1) .6f + .4f * sin(t * 17f + pv[c + 7]) else 1f)
            pd[a + 3] = pv[c + 5] * (if (tipo == 2 || tipo == 3 || tipo == 4) .5f + .5f * rebote(min(1f, u * 5f)) else if (tipo == 1) 1f - .4f * u else 1f)
        }
        // lo que va soltando según lo que hace
        if (estI > .25f) { emite += dt * 34f * estI; while (emite > 1f) { emite -= 1f; val q = estela(estA - rnd.f() * .5f); val bu = rnd.f() < .16f; val oro = rnd.f() < .34f
            if (bu) nace(2, q[0], q[1], q[2], .025f + .05f * rnd.f(), (rnd.f() - .5f) * .3f, (rnd.f() - .3f) * .35f, 0f, 1.4f + rnd.f(), 1f, 1f, 1f)
            else nace(1, q[0] + (rnd.f() - .5f) * .12f, q[1] + (rnd.f() - .5f) * .12f, q[2], .028f + .055f * rnd.f(), (rnd.f() - .5f) * .55f, (rnd.f() - .5f) * .5f - .1f, 0f, .8f + 1.3f * rnd.f(), if (oro) 1f else .55f + .3f * rnd.f(), if (oro) .86f else .92f, if (oro) .52f else 1f) } }
        if (modo == 4) { emN += dt * .55f; if (emN > 1f) { emN = 0f; brota(6, 1, 0f, 0f, 0f) } }
        else if (modo == 1 && !suave) {
            val e = Estilo.de(genero); emN += dt * e.suelta * (.5f + fuerza)
            if (emN > 1f) { emN = 0f; val k = e.color; brota(e.parte, 1, .35f + .65f * k[0], .35f + .65f * k[1], .35f + .65f * k[2]) }
        }
        if (hechas) copia()
    }
    /** Las de siempre: las cuatro burbujas de su imagen y los puntos de luz. */
    private fun ambiente() {
        // (ángulo, tamaño, a qué distancia, —, delante o detrás): los sitios de su imagen
        val bu = floatArrayOf(.98f, .112f, 1.46f, 0f, .10f, 3.05f, .125f, 1.42f, 0f, .45f, 5.62f, .168f, 1.36f, 0f, .55f, 2.45f, .055f, 1.62f, 0f, -.60f)
        for (i in 0 until BURB) { val a = i * 12; val c = i * 8; val j = i * 5
            pv[c] = bu[j]; pv[c + 1] = .055f + .02f * i; pv[c + 2] = bu[j + 2]; pv[c + 3] = bu[j + 3]; pv[c + 5] = bu[j + 4]; pv[c + 6] = bu[j + 1]; pv[c + 7] = i * 1.7f
            pd[a + 4] = 2f; pd[a + 8] = 1f; pd[a + 9] = 1f; pd[a + 10] = 1f; pd[a + 11] = i * .23f }
        for (i in BURB until FIJAS) { val a = i * 12; val c = i * 8; val r = rnd.f()
            pv[c] = rnd.f() * 6.28f; pv[c + 1] = (.05f + .10f * rnd.f()) * (if (rnd.f() < .8f) 1f else -1f); pv[c + 2] = 1.25f + .95f * rnd.f(); pv[c + 3] = .35f + 1.1f * rnd.f(); pv[c + 5] = (rnd.f() - .5f) * .7f; pv[c + 6] = rnd.f(); pv[c + 7] = rnd.f() * 6.28f
            pd[a + 4] = 0f; val m = r < .28f; pd[a + 8] = if (m) .60f else if (r < .5f) .08f else .12f; pd[a + 9] = if (m) .26f else if (r < .5f) .45f else .80f; pd[a + 10] = 1f; pd[a + 11] = rnd.f() }
    }
    private fun copia() { var n = 0; for (i in 0 until M) if (i < FIJAS || viva[i]) { val a = i * 12; val b = n * 12; for (j in 0 until 12) parts[b + j] = pd[a + j]; n++ }; nParts = n }
    private val qe = FloatArray(3)
    /** Un punto de la estela (la misma curva que dibuja el shader, su hebra del centro). */
    private fun estela(a: Float): FloatArray {
        val r = 2.02f; val x = cos(a) * r; val z = sin(a) * r; val g = GE
        qe[0] = g[0] * x + g[2] * z + v[Q.X] * .6f; qe[1] = g[3] * x + g[5] * z + v[Q.Y] * .6f; qe[2] = g[6] * x + g[8] * z; return qe
    }
    private val GE = FloatArray(9); private val GA = FloatArray(9)

    // ---------------------------------------------------------------------------------------------- los números para el dibujo
    private fun pon4(i: Int, a: Float, b: Float, c: Float, d: Float) { P[i] = a; P[i + 1] = b; P[i + 2] = c; P[i + 3] = d }
    /** Giro: primero guiñada, luego cabeceo, luego ladeo. */
    private fun giro(y: Float, x: Float, z: Float, m: FloatArray) {
        val cy = cos(y); val sy = sin(y); val cx = cos(x); val sx = sin(x); val cz = cos(z); val sz = sin(z)
        m[0] = cz * cy - sz * sx * sy; m[1] = -sz * cx; m[2] = cz * sy + sz * sx * cy; m[3] = sz * cy + cz * sx * sy; m[4] = cz * cx; m[5] = sz * sy - cz * sx * cy; m[6] = -cx * sy; m[7] = sx; m[8] = cx * cy
    }
    /** El tamaño del dibujo (puntos). Va aparte: puede cambiar sin que ella cambie. */
    fun vista(w: Int, h: Int) {
        val a = w.toFloat() / h; val ex = campo * max(a, 1f); val ey = campo / min(a, 1f)
        pon4(Pn.VISTA, 1f / ex, 1f / ey, 2 * ex / w, if (claro) 1f else 0f)
    }
    private fun escribe() {
        pon4(Pn.MUSICA, t % 3600f, golpe * fuerza * baila, fuerza * baila, bBajo * baila); pon4(Pn.BANDAS, 0f, bAgudo * baila, bCaja * baila, bVoz * baila)
        val dor = suave5(dormida)
        pon4(Pn.SITIO, v[Q.X], v[Q.Y] + .06f, v[Q.Z], 1f)
        giro(v[Q.GUI], v[Q.CAB], v[Q.LAD], R); for (i in 0..2) pon4(Pn.GIRO + 4 * i, R[i * 3], R[i * 3 + 1], R[i * 3 + 2], 0f)
        val sq = exp(v[Q.EST].coerceIn(-.62f, .55f)); pon4(Pn.CURVA, sq, v[Q.CX], v[Q.CZ], v[Q.TOR] + gel[4] * .8f)
        pon4(Pn.LAG, gel[8], v[Q.CAD] + gel[10], gel[9], .010f + .008f * bBajo * baila)
        pon4(Pn.MA, gel[0], gel[1], gel[2], gel[3]); pon4(Pn.MB, gel[4], gel[5], gel[6], gel[7])
        pon4(Pn.TOQUE, ondaD[0], ondaD[1], ondaD[2], ondaA); pon4(Pn.TOQUE2, ondaF, 5.5f, 0f, 0f)
        brazo(0, -1f, v[Q.IE], v[Q.IF], v[Q.IC], v[Q.IL]); brazo(1, 1f, v[Q.DE], v[Q.DF], v[Q.DC], v[Q.DL]); manoOk = true
        pon4(Pn.CARA, v[Q.FX], v[Q.FY], v[Q.FR], v[Q.FS])
        val rie = smooth(.45f, .95f, min(v[Q.RI], v[Q.RD])); val cierra = parp + (1f - parp) * rie
        pon4(Pn.OJOI, (v[Q.OI] * cierra).coerceIn(0f, 1.15f), v[Q.RI].coerceIn(0f, 1f), v[Q.MX].coerceIn(-1.1f, 1.1f), v[Q.MY].coerceIn(-1.1f, 1.1f))
        pon4(Pn.OJOD, (v[Q.OD] * cierra).coerceIn(0f, 1.15f), v[Q.RD].coerceIn(0f, 1f), v[Q.MX].coerceIn(-1.1f, 1.1f), v[Q.MY].coerceIn(-1.1f, 1.1f))
        pon4(Pn.OJOS, v[Q.PU].coerceIn(.4f, 1.5f), glifo, v[Q.GL].coerceIn(0f, 1.25f), v[Q.BR] + .5f * golpe * baila)
        pon4(Pn.CEJAI, v[Q.CI], v[Q.TI], v[Q.CA].coerceIn(0f, 1f), 1.5f + v[Q.CC]); pon4(Pn.CEJAD, v[Q.CD], v[Q.TD], v[Q.CA].coerceIn(0f, 1f), 1.5f + v[Q.CC])
        pon4(Pn.BOCA, v[Q.BW].coerceIn(.03f, .3f), v[Q.BH].coerceIn(0f, .3f), v[Q.BS].coerceIn(-1f, 1.2f), v[Q.BO].coerceIn(0f, 1f)); pon4(Pn.BOCA2, v[Q.BX], v[Q.BG].coerceIn(0f, 1f), v[Q.BT].coerceIn(0f, 1f), v[Q.BL].coerceIn(0f, 1f))
        pon4(Pn.EXTRA, v[Q.RU].coerceIn(0f, 1f), v[Q.LAD], v[Q.GA].coerceIn(0f, 1f), dor); pon4(Pn.PARPADO, v[Q.PA].coerceIn(0f, 1f), v[Q.IN], v[Q.ME].coerceIn(0f, 1f), 0f)
        val br = 1f - .32f * dor
        pon4(Pn.LUZ, br, br, br * (1f + .10f * fuerza * baila), 1.15f * br); pon4(Pn.ACENTO, ace[0], ace[1], ace[2], aceI)
        // el aro: girado con el cuerpo, pero a su aire
        giro(0f, aroX, aroZ, GA); val ay = aroPy + .04f
        pon4(Pn.GIROARO, GA[0], GA[1], GA[2], aroPx); pon4(Pn.GIROARO + 4, GA[3], GA[4], GA[5], ay); pon4(Pn.GIROARO + 8, GA[6], GA[7], GA[8], v[Q.Z])
        pon4(Pn.ARO, 1.68f * aroR, .066f, .014f, 0f); pon4(Pn.ARO1, aroOnda * .7f, aroG * 1.3f, aroG * .9f, aroOnda * .5f)
        pon4(Pn.ARO2, (.35f + .75f * baila + v[Q.AB]).coerceIn(0f, 1.6f), aroG, 1.57f + aroGolpeA, min(1.2f, aroGolpe))
        giro(0f, estInc, estLad, GE); for (i in 0..2) pon4(Pn.GIROEST + 4 * i, GE[i * 3], GE[i * 3 + 1], GE[i * 3 + 2], 0f)
        pon4(Pn.ESTELA, estA, 3.9f, estI, 2.02f); pon4(Pn.ESTELA2, 1f, estN, gel[8] * .22f - (v[Q.GUI] - round(v[Q.GUI] / TAU) * TAU).coerceIn(-1f, 1f) * .10f, gel[0] * .5f + v[Q.CAB] * .10f)
        val alto = (v[Q.Y] + .1f).coerceIn(-.4f, 1f); pon4(Pn.SUELO, -1.60f, (1.02f - .55f * alto + .35f * golpe * baila) * br, 1.02f - .28f * alto, 0f); pon4(Pn.SUELO2, sueloR, sueloI, 0f, 0f)
        // el color de la portada: girar el tono alrededor del gris y quitar color (la misma cuenta para los tres colores)
        val ct = cos(tono); val st = sin(tono) * .57735f; val gr = (1f - ct) / 3f; val sg = (1f - satur) / 3f
        pon4(Pn.FIN, .30f + .14f * golpe * baila, satur * (ct + gr) + sg, satur * (gr - st) + sg, satur * (gr + st) + sg)
    }
    private val qa = FloatArray(12)
    /** Un bracito: de sus ángulos a su curva; la mano va con muelle por el mundo (por eso arrastra y rebota). */
    private fun brazo(n: Int, s: Float, e: Float, f: Float, c: Float, l: Float) {
        val i = Pn.BRAZOS + n * 12; val largo = (.66f + .32f * smooth(1.5f, 2.7f, e)) * l   // al levantarlos se alargan (si no, no asoman por encima de la cabeza)
        val x0 = s * .69f; val y0 = -.24f; val z0 = .26f
        val a1 = e - c * .35f; val a2 = e + c * .85f; val cf = cos(f); val sf = sin(f)
        val bx = x0 + s * sin(a1) * cf * largo * .55f; val by = y0 - cos(a1) * largo * .55f; val bz = z0 + sf * largo * .55f
        var tx = bx + s * sin(a2) * cf * largo * .5f; var ty = by - cos(a2) * largo * .5f; var tz = bz + sf * largo * .45f
        val q0 = if (n == 0) Q.IHX else Q.DHX; val hw = v[q0 + 3].coerceIn(0f, 1f); var mx = bx; var my = by; var mz = bz
        if (hw > .002f) { // el codo pasa por fuera del cuerpo
            val hx = v[q0]; val hy = v[q0 + 1]; val hz = v[q0 + 2]; val cx = (x0 + hx) * .5f + s * (.10f + v[Q.CDX]); val cy = (y0 + hy) * .5f - .04f + v[Q.CDY]; val cz = (z0 + hz) * .5f; val r = sqrt(cx * cx + cy * cy + cz * cz); val u = max(r, 1.16f) / max(r, .05f)
            tx += (hx - tx) * hw; ty += (hy - ty) * hw; tz += (hz - tz) * hw; mx += (cx * u - mx) * hw; my += (cy * u - my) * hw; mz += (cz * u - mz) * hw
        }
        // al mundo, con su muelle, y de vuelta
        val wx = R[0] * tx + R[1] * ty + R[2] * tz + v[Q.X]; val wy = R[3] * tx + R[4] * ty + R[5] * tz + v[Q.Y]; val wz = R[6] * tx + R[7] * ty + R[8] * tz + v[Q.Z]
        val j = n * 3; if (!manoOk || abs(mano[j] - wx) + abs(mano[j + 1] - wy) > 1.6f) { mano[j] = wx; mano[j + 1] = wy; mano[j + 2] = wz; dmano[j] = 0f; dmano[j + 1] = 0f; dmano[j + 2] = 0f }
        val k = ultDt; val w = 6.2832f * 4.3f; val q = 2 * .36f * w; val m = max(1, (k / .010f + .5f).toInt()); val h = k / m
        for (u in 0 until m) { dmano[j] += (w * w * (wx - mano[j]) - q * dmano[j]) * h; mano[j] += dmano[j] * h; dmano[j + 1] += (w * w * (wy - mano[j + 1]) - q * dmano[j + 1] - 1.5f) * h; mano[j + 1] += dmano[j + 1] * h; dmano[j + 2] += (w * w * (wz - mano[j + 2]) - q * dmano[j + 2]) * h; mano[j + 2] += dmano[j + 2] * h }
        var dx = mano[j] - wx; var dy = mano[j + 1] - wy; var dz = mano[j + 2] - wz; val g = sqrt(dx * dx + dy * dy + dz * dz); if (g > .34f) { val r = .34f / g; dx *= r; dy *= r; dz *= r }
        val ox = R[0] * dx + R[3] * dy + R[6] * dz; val oy = R[1] * dx + R[4] * dy + R[7] * dz; val oz = R[2] * dx + R[5] * dy + R[8] * dz
        pon4(i, x0, y0, z0, .235f); pon4(i + 4, mx + ox * .38f, my + oy * .38f, mz + oz * .38f, .188f); pon4(i + 8, tx + ox, ty + oy, tz + oz, .148f)
        // el «hacia delante» del brazo, siempre de lado a él (si no, se retuerce)
        val am = e + c * .25f; val px = -s * sin(am) * sf; val py = cos(am) * sf
        // (con la mano delante, el plano mira hacia fuera del cuerpo)
        val fx = mx * hw * .9f; val fy = my * hw * .9f; val fz = mz * hw * .9f; val zx = px * (1 - hw) + fx; val zy = py * (1 - hw) + fy; val zz = cf * (1 - hw) + fz; val zl = max(sqrt(zx * zx + zy * zy + zz * zz), 1e-3f); pon4(Pn.PLANO + n * 4, zx / zl, zy / zl, zz / zl, 0f)
    }
    private var ultDt = .016f
    /** Avanza y deja listos los números para un dibujo de ese tamaño. */
    fun fotograma(dt: Float, w: Int, h: Int) { ultDt = dt.coerceIn(0f, .1f); vista(w, h); paso(dt) }

    companion object {
        /** Los muelles tardan esto en llegar (segundos): se baila con ese adelanto para caer justo en el golpe. */
        private const val ADELANTO = .055f
        private const val BURB = 4; private const val FIJAS = 34
        private val CONFETI = floatArrayOf(.25f, .9f, 1f, 1f, .35f, .65f, 1f, .82f, .25f, .55f, .4f, 1f, .35f, 1f, .6f, 1f, .55f, .25f)
        fun smooth(a: Float, b: Float, x: Float): Float { val u = ((x - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }
        private const val TAU = 6.2831855f
        fun suave5(x: Float): Float { val u = x.coerceIn(0f, 1f); return u * u * u * (u * (u * 6 - 15) + 10) }
        fun rebote(x: Float): Float { val u = x - 1f; return 1f + 2.70158f * u * u * u + 1.70158f * u * u }
        fun atan(y: Float, x: Float): Float = kotlin.math.atan2(y, x)
    }
}

/** Un azar propio (igual en la app y en la vista previa). */
internal class Azar(private var s: Int) {
    fun f(): Float { s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5); return (s and 0xFFFFFF) / 16777216f }
    fun n(k: Int): Int = (f() * k).toInt().coerceIn(0, k - 1)
}
