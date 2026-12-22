package __PACKAGE__

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lo justo de OpenGL ES 3.0 para dibujar la mascota. En la app lo hace [GlAndroid] (GLES30) y en la vista previa,
 * WebGL2: así lo que se ve en una y en otra es lo mismo.
 */
internal interface Gl {
    /** Si se puede pintar con más luz que el blanco (medio decimal): el resplandor sale mejor. */
    val flota: Boolean
    fun programa(vs: String, fs: String): Int
    fun usa(p: Int)
    fun loc(p: Int, n: String): Int
    fun u4v(l: Int, v: FloatArray, n: Int)
    fun u4(l: Int, a: Float, b: Float, c: Float, d: Float)
    fun u1i(l: Int, v: Int)
    fun vao(): Int
    fun usaVao(v: Int)
    fun buffer(): Int
    fun datos(b: Int, d: FloatArray, n: Int, cambia: Boolean)
    fun indices(b: Int, d: ShortArray)
    fun atributo(b: Int, loc: Int, tam: Int, paso: Int, desde: Int, cada: Int)
    /** Triángulos con índices ([veces] copias). */
    fun dibuja(n: Int, veces: Int)
    /** Tiras de triángulos sin índices. */
    fun tira(n: Int, veces: Int)
    fun textura(w: Int, h: Int, media: Boolean, repite: Boolean): Int
    fun lienzo(t: Int): Int
    /** Un lienzo de [muestras] por punto (bordes finos), con fondo. */
    fun lienzoFino(w: Int, h: Int, media: Boolean, muestras: Int): Int
    /** Junta las muestras de [de] en [a] (y lo de [de] ya no hace falta: el móvil no lo guarda). */
    fun resuelve(de: Int, a: Int, w: Int, h: Int)
    /** Dibuja ahí (0: la pantalla); [nuevo]: lo que hubiera no importa, se tapa entero (el móvil no tiene que leerlo). */
    fun en(l: Int, w: Int, h: Int, nuevo: Boolean = false)
    fun limpia()
    /** Cómo se mezcla con lo de debajo (0 nada, 1 normal, 2 sumando luz sin quemar, 3 sumando), si mira el fondo (con el 2, para pintar solo lo que queda detrás de lo ya dibujado), si lo escribe y si solo dibuja las caras de delante. */
    fun modo(mezcla: Int, prueba: Boolean, escribe: Boolean, caras: Boolean = false)
    fun usaTextura(u: Int, t: Int)
    fun miniaturas(t: Int)
    /** Una textura de números (dos por punto, con decimales), y cambiar lo que lleva. */
    fun numeros(w: Int, h: Int): Int
    fun ponNumeros(t: Int, w: Int, h: Int, d: FloatArray)
    fun borraTextura(t: Int)
    fun borraLienzo(l: Int)
}

/** Dónde va cada número en `P` (los mismos sitios que en [MascotaShaders]). */
internal object Pn {
    const val N = 64
    const val VISTA = 0; const val MUSICA = 4; const val BANDAS = 8; const val SITIO = 12; const val GIRO = 16
    const val CURVA = 28; const val LAG = 32; const val CAPAS = 36
    const val ARO = 52; const val ARO1 = 56; const val ARO2 = 60; const val PLANO = 88
    const val CARA = 96; const val OJOI = 100; const val OJOD = 104; const val OJOS = 108; const val CEJAI = 112; const val CEJAD = 116
    const val BOCA = 120; const val BOCA2 = 124; const val EXTRA = 128; const val LUZ = 132; const val ACENTO = 136; const val PARPADO = 140
    const val GIROARO = 144; const val ESTELA = 156; const val ESTELA2 = 160; const val GIROEST = 164; const val PANT = 176
    const val SUELO = 180; const val SUELO2 = 184; const val FIN = 188; const val BRAZOS = 192; const val HOMBROS = 240
}

/**
 * A qué paso y con cuánto detalle se dibuja, para que vaya siempre fluida: si la tarjeta gráfica no llega a tiempo un rato
 * seguido, un nivel menos de detalle; si vuelve a llegar bien, a los pocos segundos otra vez uno más. Si al subir no aguanta,
 * cada vez tarda el doble en volver a probar.
 */
internal class Escalera(private val niveles: Int) {
    /** 0: con todo el detalle. */
    var nivel = 0; private set
    /** Lo que tarda un dibujo, de media, y cada cuánto dibuja la pantalla (en milésimas). */
    var carga = 0f; private set
    var periodo = 16.7f; private set
    /** Si no hay tarjeta gráfica que ayude (el emulador de las pruebas): entonces, lo mínimo desde el principio, y casi quieta. */
    var blanda = false; set(x) { field = x; if (x) nivel = niveles }
    private var ant = 0L; private var van = 0; private var n = 0; private var suma = 0f; private var desde = 0L; private var buenas = 0; private var flojas = 0; private var malas = 0
    private var bajo = -1_000_000L; private var subio = -1_000_000L; private var castigo = 5_000L

    /**
     * La pantalla va a dibujar otra vez ([ns]). Falso si venía de estar parada ([para]): entonces, lo que diga el reloj del
     * último dibujo no es lo que tardó. (Que un fotograma llegue tarde no es estar parada: es que el móvil no puede, y eso sí cuenta.)
     */
    fun pulso(ns: Long): Boolean {
        val sigue = ant != 0L
        if (sigue) { val p = (ns - ant) / 1e6f; if (p in 3f..40f) periodo += (p - periodo) * (if (p < periodo) .30f else .02f) }   // (se mide: hay móviles que cambian solos de 60 a 144)
        ant = ns; van++; return sigue
    }
    /** Deja de dibujar (no se la ve). */
    fun para() { ant = 0L }
    /** Si ya toca otro dibujo, para ir a unos [quiere] por segundo: siempre uno de cada tantos de la pantalla, contando desde el anterior. */
    fun toca(quiere: Float): Boolean { if (van < max(1, (1000f / periodo / quiere).roundToInt())) return false; van = 0; return true }
    /** Ni con el mínimo detalle llega: se espera a que acabe cada dibujo (y así se sabe lo que tarda de verdad) y luego se descansa. */
    val apurada: Boolean get() = nivel == niveles && (blanda || carga > 60f)
    fun descanso(): Long = if (!apurada) 0L else if (blanda) 3000L else if (carga > 300f) 1000L else if (carga > 120f) 250L else 60L

    /** Un dibujo ha tardado [ms] (desde que se empezó hasta que la tarjeta gráfica acabó). */
    fun mide(ms: Float, ahora: Long) {
        carga += (ms - carga) * (if (carga == 0f) 1f else .15f)
        if (ms > 130f) { if (++malas >= 3 && nivel < niveles) { baja(niveles, ahora); return } } else malas = 0   // (muy lento: directo al último)
        // (un tirón suelto del móvil, por largo que sea, cuenta poco: quitarle detalle a ella no lo arregla)
        val meta = max(periodo, 12f); if (n == 0) desde = ahora
        n++; suma += min(ms, meta * 4f); if (n < 24 && (n < 6 || ahora - desde < 2_000)) return
        val media = suma / n; n = 0; suma = 0f
        if (media > meta * 1.55f) { buenas = 0; if (++flojas >= 2 && nivel < niveles) baja(min(niveles, nivel + (if (media > meta * 3.2f) 2 else 1)), ahora) }
        else { flojas = 0; if (media > meta * 1.05f) buenas = 0 else if (nivel > 0 && ++buenas >= 6 && ahora - bajo > castigo) { nivel--; buenas = 0; subio = ahora } }
    }
    private fun baja(a: Int, ahora: Long) {
        // (recién subido y ya no llega: ese detalle es demasiado para este móvil; si llevaba un rato bien, es solo un bache)
        castigo = if (ahora - subio < 6_000) min(castigo * 2, 240_000L) else if (ahora - bajo > 6_000) 5_000L else castigo
        nivel = a; bajo = ahora; buenas = 0; flojas = 0; n = 0; suma = 0f
    }
}

/** Un sitio donde se la ve (Inicio, el reproductor…): sus lienzos, a su medida. El motor es uno para todos. */
internal class Lienzo(private val gl: Gl) {
    var w = 0; private set; var h = 0; private set; var lw = 0; private set; var lh = 0; private set
    var fino = 0; private set; var tEsc = 0; private set; var lEsc = 0; private set; private var mu = 0
    val tB = IntArray(NB); val lB = IntArray(NB); val bw = IntArray(NB); val bh = IntArray(NB)
    /** A la medida de la pantalla ([ss]: cuántos puntos se dibujan por cada uno de la pantalla; [muestras]: por punto, para los bordes). */
    fun tamano(an: Int, al: Int, ss: Float, muestras: Int = 4) {
        val x = max(8, (an * ss).toInt()); val y = max(8, (al * ss).toInt())
        w = an; h = al; if (x == lw && y == lh && muestras == mu) return
        suelta()
        lw = x; lh = y; mu = muestras; fino = gl.lienzoFino(x, y, gl.flota, muestras); tEsc = gl.textura(x, y, gl.flota, false); lEsc = gl.lienzo(tEsc)
        var a = x; var b = y
        for (i in 0 until NB) { a = max(2, a / 2); b = max(2, b / 2); bw[i] = a; bh[i] = b; tB[i] = gl.textura(a, b, gl.flota, false); lB[i] = gl.lienzo(tB[i]) }
    }
    fun suelta() {
        if (lw == 0) return; lw = 0; lh = 0
        gl.borraLienzo(fino); gl.borraLienzo(lEsc); gl.borraTextura(tEsc); for (i in 0 until NB) { gl.borraLienzo(lB[i]); gl.borraTextura(tB[i]) }
    }
    companion object { const val NB = 6 }
}

/** El que dibuja: mallas, programas y pasadas. No sabe de la app: recibe los números de [MascotaNucleo]. ([fina]: a qué tamaño se guardan los pliegues.) */
internal class MascotaMotor(private val gl: Gl, private val malla: Esfera, private val fina: Int = 1024) {
    private class Prog(val id: Int, val p: Int, val capa: Int, val a: Int, val b: Int)
    private lateinit var cuerpo: Prog; private lateinit var rostro: Prog; private lateinit var brazo: Prog; private lateinit var aro: Prog
    private lateinit var estela: Prog; private lateinit var part: Prog; private lateinit var suelo: Prog; private lateinit var halo: Prog
    private lateinit var baja: Prog; private lateinit var sube: Prog; private lateinit var fin: Prog; private lateinit var seda: Prog; private lateinit var horno: Prog; private lateinit var capa: Prog
    private val vCuerpo = IntArray(2); private val vCapa = IntArray(4); private val caras = IntArray(2); private var bAgua = 0; private var texAgua = 0; private var vuelta = -1; private var vBrazo = 0; private var nBrazo = 0; private var vAro = 0; private var nAro = 0
    private var vEst = 0; private var nEst = 0; private var vPart = 0; private var bPart = 0; private var vQuad = 0; private var vNada = 0
    private var texSeda = 0; var texFondo = 0; private set; var texPli = 0; private set

    private fun prog(vs: String, fs: String): Prog {
        val id = gl.programa(MascotaShaders.CAB + vs, MascotaShaders.CAB + fs)
        gl.usa(id); gl.u1i(gl.loc(id, "uAgua"), 3)
        return Prog(id, gl.loc(id, "P"), gl.loc(id, "uCapa"), gl.loc(id, "uA"), gl.loc(id, "uB"))
    }

    /** Compila, hace las mallas y dibuja la textura de sedas (una vez: vale para todos los tamaños). */
    fun inicia() {
        val s = MascotaShaders
        cuerpo = prog(s.FORMA + s.CUERPO_VS, s.LUCES + s.PIEL + s.CUERPO_FS); rostro = prog(s.FORMA + s.CUERPO_VS, s.LUCES + s.CARA + s.ROSTRO_FS)
        capa = prog(s.FORMA + s.CAPA_VS, s.CAPA_FS)
        brazo = prog(s.FORMA + s.BRAZO_VS, s.LUCES + s.PIEL + s.BRAZO_FS)
        aro = prog(s.ARO_VS, s.LUCES + s.ARO_FS)
        estela = prog(s.ESTELA_VS, s.LUCES + s.ESTELA_FS)
        part = prog(s.PART_VS, s.PART_FS)
        suelo = prog(s.SUELO_VS, s.SUELO_FS); halo = prog(s.HALO_VS, s.LUCES + s.HALO_FS)
        baja = prog(s.PANT_VS, s.BAJA_FS); sube = prog(s.PANT_VS, s.SUBE_FS); fin = prog(s.PANT_VS, s.LUCES + s.FIN_FS); seda = prog(s.PANT_VS, s.SEDA_FS); horno = prog(s.HORNO_VS, s.HORNO_FS)
        cuerpo(); tubo(); anillo(); hebras(); chispas()
        vNada = gl.vao()
        texSeda = gl.textura(256, 256, false, true); val l = gl.lienzo(texSeda)
        gl.en(l, 256, 256); gl.modo(0, false, false); gl.usa(seda.id); gl.usaVao(vNada); gl.tira(3, 1); gl.miniaturas(texSeda); gl.borraLienzo(l)
        texFondo = hornea(128, false, MascotaSeda.fondo()); texPli = hornea(fina, true, MascotaSeda.pliegues()); texAgua = gl.numeros(Corriente.N, Corriente.N)
        for (p in arrayOf(cuerpo, brazo)) { gl.usa(p.id); gl.u1i(p.a, 1); gl.u1i(p.b, 2) }
    }
    /** Dibuja una vez una malla con su color en una textura (los pliegues se suman unos a otros sin quemar). */
    private fun hornea(n: Int, suma: Boolean, malla: Pair<FloatArray, ShortArray>): Int {
        val (d, f) = malla; val v = gl.vao(); gl.usaVao(v); val b = gl.buffer(); val q = MascotaSeda.PASO * 4; gl.datos(b, d, d.size, false)
        gl.atributo(b, 0, 4, q, 0, 0); gl.atributo(b, 1, 4, q, 16, 0); gl.indices(gl.buffer(), f)
        val t = gl.textura(n, n, false, true); val l = gl.lienzo(t); gl.en(l, n, n); gl.limpia(); gl.modo(if (suma) 2 else 0, false, false); gl.usa(horno.id); gl.dibuja(f.size, 1); gl.miniaturas(t); gl.borraLienzo(l); return t
    }

    /** El cuerpo y sus dos capas de agua: la misma malla; lo que cambia en cada fotograma ([Agua.sale]) va aparte. */
    private fun cuerpo() {
        val bd = gl.buffer(); gl.datos(bd, malla.v, malla.n * 3, false); bAgua = gl.buffer(); gl.datos(bAgua, FloatArray(malla.n * Agua.PASO), malla.n * Agua.PASO, true); val q = Agua.PASO * 4
        val bf = gl.buffer(); gl.datos(bf, malla.forma(), malla.n * 4, false); val bc = IntArray(2) { k -> gl.buffer().also { gl.datos(it, MascotaSeda.capa(k, malla), malla.n * 8, false) } }
        // (con pocos puntos para los tamaños pequeños, y con todos para los grandes: los de pocos son los primeros)
        for (g in 0..1) {
            val f = malla.caras[malla.caras.size - 2 + g]; caras[g] = f.size; val bi = gl.buffer()
            vCuerpo[g] = gl.vao(); gl.usaVao(vCuerpo[g]); gl.atributo(bd, 0, 3, 12, 0, 0); gl.atributo(bf, 1, 4, 16, 0, 0); gl.atributo(bAgua, 2, 4, q, 0, 0); gl.atributo(bAgua, 3, 1, q, 16, 0); gl.indices(bi, f)
            for (k in 0..1) { val v = gl.vao(); vCapa[g * 2 + k] = v; gl.usaVao(v); gl.atributo(bd, 0, 3, 12, 0, 0); gl.atributo(bc[k], 1, 4, 32, 0, 0); gl.atributo(bAgua, 2, 4, q, 20, 0); gl.atributo(bc[k], 3, 4, 32, 16, 0); gl.atributo(bAgua, 4, 1, q, 0, 0); gl.indices(bi, f) }
        }
    }

    /** Una rejilla de [a]×[b] puntos (con [cierra], la última columna es la primera). */
    private fun rejilla(a: Int, b: Int, u: (Int) -> Float, v: (Int) -> Float): Pair<Int, Int> {
        val d = FloatArray((a + 1) * (b + 1) * 2); var k = 0
        for (i in 0..a) for (j in 0..b) { d[k++] = u(i); d[k++] = v(j) }
        val f = ShortArray(a * b * 6); k = 0
        for (i in 0 until a) for (j in 0 until b) { val p = i * (b + 1) + j; for (q in intArrayOf(p, p + 1, p + b + 1, p + 1, p + b + 2, p + b + 1)) f[k++] = q.toShort() }
        val vao = gl.vao(); gl.usaVao(vao); val bu = gl.buffer(); gl.datos(bu, d, d.size, false); gl.atributo(bu, 0, 2, 8, 0, 0); gl.indices(gl.buffer(), f)
        return vao to f.size
    }
    private fun tubo() { val (v, n) = rejilla(36, 36, { i -> if (i <= 24) i / 24f else 1f + (i - 24) / 12f }, { j -> (j * 2 * PI / 36).toFloat() }); vBrazo = v; nBrazo = n }
    private fun anillo() { val (v, n) = rejilla(180, 16, { i -> (i * 2 * PI / 180).toFloat() }, { j -> (j * 2 * PI / 16).toFloat() }); vAro = v; nAro = n }
    private fun hebras() { val (v, n) = rejilla(72, 4, { i -> i / 72f }, { j -> j / 2f - 1f }); vEst = v; nEst = n }
    private fun chispas() {
        val q = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        vQuad = gl.vao(); gl.usaVao(vQuad); val b = gl.buffer(); gl.datos(b, q, 8, false); gl.atributo(b, 0, 2, 8, 0, 0)
        vPart = gl.vao(); gl.usaVao(vPart); gl.atributo(b, 0, 2, 8, 0, 0); bPart = gl.buffer(); gl.datos(bPart, FloatArray(MAXP * 12), MAXP * 12, true)
        gl.atributo(bPart, 1, 4, 48, 0, 1); gl.atributo(bPart, 2, 4, 48, 16, 1); gl.atributo(bPart, 3, 4, 48, 32, 1)
    }

    private val pe = FloatArray(Lienzo.NB)
    private fun con(p: Prog, d: FloatArray) { gl.usa(p.id); gl.u4v(p.p, d, Pn.N) }

    /** Con cuántos puntos se dibuja la piel en ese sitio (si la malla es de las grandes, en pequeño basta con los primeros). */
    fun puntos(z: Lienzo): Int = if (malla.n > Agua.N4 && max(z.w, z.h) <= 760) Agua.N4 else malla.n
    /**
     * El agua de este fotograma, igual para todos los tamaños: [piel] son sus olas ([Agua.sale]) y [dentro], lo que se ha
     * movido el agua de dentro ([Corriente.D]), que solo se manda cuando cambia de [vez].
     */
    fun moja(piel: FloatArray, puntos: Int, dentro: FloatArray, vez: Int) {
        gl.datos(bAgua, piel, puntos * Agua.PASO, true); if (vez != vuelta) { vuelta = vez; gl.ponNumeros(texAgua, Corriente.N, Corriente.N, dentro) }
    }

    /** Un fotograma en [z]: [d] son los números, [ps] las partículas (12 por cada una) y [np] cuántas. */
    fun dibuja(z: Lienzo, d: FloatArray, ps: FloatArray, np: Int) {
        val lw = z.lw; val lh = z.lh; val nb = Lienzo.NB; val g = if (puntos(z) == malla.n) 1 else 0; val nc = caras[g]
        d[Pn.PANT] = 1f / lw; d[Pn.PANT + 1] = 1f / lh; d[Pn.VISTA + 2] = 2f / (d[Pn.VISTA] * min(z.w, lw))   // (lo que mide un punto de la pantalla, en radios: ningún filo más fino)
        gl.en(z.fino, lw, lh); gl.limpia(); gl.usaTextura(3, texAgua); gl.usaTextura(1, texFondo); gl.usaTextura(2, texPli); gl.usaTextura(0, texSeda)
        // lo que está detrás: el resplandor de lejos, el suelo y la parte de atrás del aro
        gl.modo(1, false, false); gl.usaVao(vQuad)
        con(halo, d); gl.tira(4, 1); con(suelo, d); gl.tira(4, 1)
        gl.modo(1, false, false, true); con(aro, d); gl.u4(aro.capa, 0f, 0f, 0f, 0f); gl.usaVao(vAro); gl.dibuja(nAro, 2)
        // donde nacen los bracitos: por fuera de ella se ven enteros, y lo que queda debajo lo tapa el cuerpo
        con(brazo, d); gl.u4(brazo.capa, 0f, 0f, 0f, 0f); gl.usaVao(vBrazo); gl.dibuja(nBrazo * 2 / 3, 2)
        // el cuerpo, sus capas de agua (se ven a través de la piel) y su cara
        gl.modo(1, true, true, true); con(cuerpo, d); gl.u4(cuerpo.capa, 0f, 0f, 0f, 0f); gl.usaVao(vCuerpo[g]); gl.dibuja(nc, 1)
        gl.modo(2, true, false, true); con(capa, d); for (k in 1 downTo 0) { gl.u4(capa.capa, k.toFloat(), 0f, 0f, 0f); gl.usaVao(vCapa[g * 2 + k]); gl.dibuja(nc, 1) }
        gl.modo(1, true, false, true); con(rostro, d); gl.u4(rostro.capa, -1f, 0f, 0f, 0f); gl.usaVao(vCuerpo[g]); gl.dibuja(nc, 1)
        // los bracitos, el aro por delante, la estela y las partículas
        gl.modo(1, true, true, true); con(brazo, d); gl.u4(brazo.capa, 1f, 0f, 0f, 0f); gl.usaVao(vBrazo); gl.dibuja(nBrazo, 2)
        gl.modo(1, true, false, true)
        con(aro, d); gl.u4(aro.capa, 1f, 0f, 0f, 0f); gl.usaVao(vAro); gl.dibuja(nAro, 2)
        gl.modo(1, true, false)
        if (d[Pn.ESTELA + 2] > .004f) { con(estela, d); gl.usaVao(vEst); gl.dibuja(nEst, d[Pn.ESTELA2 + 1].toInt().coerceIn(1, 9)) }
        if (np > 0) { gl.datos(bPart, ps, np * 12, true); con(part, d); gl.usaVao(vPart); gl.tira(4, np) }
        gl.resuelve(z.fino, z.lEsc, lw, lh)
        // el resplandor: encoger…
        gl.modo(0, false, false); gl.usaVao(vNada); gl.usa(baja.id); gl.u1i(baja.a, 0)
        for (i in 0 until nb) { gl.en(z.lB[i], z.bw[i], z.bh[i], true); gl.usaTextura(0, if (i == 0) z.tEsc else z.tB[i - 1]); gl.u4(baja.capa, .5f / z.bw[i], .5f / z.bh[i], if (i == 0) 1f else 0f, 0f); gl.tira(3, 1) }
        // …y volver a crecer, sumando. (La silueta, con el peso de cada nivel que hace que se apague igual de lejos a cualquier tamaño.)
        val ra = d[Pn.VISTA] * lw * .5f; var su = 0f; for (i in 0 until nb) { val u = (2 shl i) / ra; pe[i] = max(u * exp(-(u / .17f) * (u / .17f)), 1e-7f); su += pe[i] }
        gl.modo(3, false, false); gl.usa(sube.id); gl.u1i(sube.a, 0)
        for (i in nb - 1 downTo 1) { gl.en(z.lB[i - 1], z.bw[i - 1], z.bh[i - 1]); gl.usaTextura(0, z.tB[i]); gl.u4(sube.capa, .5f / z.bw[i], .5f / z.bh[i], .85f, pe[i] / pe[i - 1]); gl.tira(3, 1) }
        gl.en(0, z.w, z.h, true); gl.modo(0, false, false); con(fin, d); gl.u4(fin.capa, 1f / z.w, 1f / z.h, .08f, pe[0] / su); gl.u1i(fin.a, 0); gl.u1i(fin.b, 1); gl.usaTextura(1, z.tB[0]); gl.usaTextura(0, z.tEsc); gl.tira(3, 1)
    }

    companion object {
        const val MAXP = 260
    }
}
