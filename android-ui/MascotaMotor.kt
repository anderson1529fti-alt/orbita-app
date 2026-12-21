package __PACKAGE__

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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
    /** Cómo se mezcla con lo de debajo (0 nada, 1 normal, 2 sumando luz sin quemar), si mira el fondo, si lo escribe y si solo dibuja las caras de delante. */
    fun modo(mezcla: Int, prueba: Boolean, escribe: Boolean, caras: Boolean = false)
    fun usaTextura(u: Int, t: Int)
    fun miniaturas(t: Int)
    fun borraTextura(t: Int)
    fun borraLienzo(l: Int)
}

/** Dónde va cada número en `P` (los mismos sitios que en [MascotaShaders]). */
internal object Pn {
    const val N = 48
    const val VISTA = 0; const val MUSICA = 4; const val BANDAS = 8; const val SITIO = 12; const val GIRO = 16
    const val CURVA = 28; const val LAG = 32; const val MA = 36; const val MB = 40; const val TOQUE = 44; const val TOQUE2 = 48
    const val ARO = 52; const val ARO1 = 56; const val ARO2 = 60; const val BRAZOS = 64; const val PLANO = 88
    const val CARA = 96; const val OJOI = 100; const val OJOD = 104; const val OJOS = 108; const val CEJAI = 112; const val CEJAD = 116
    const val BOCA = 120; const val BOCA2 = 124; const val EXTRA = 128; const val LUZ = 132; const val ACENTO = 136; const val PARPADO = 140
    const val GIROARO = 144; const val ESTELA = 156; const val ESTELA2 = 160; const val GIROEST = 164; const val PANT = 176
    const val SUELO = 180; const val SUELO2 = 184; const val FIN = 188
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
    companion object { const val NB = 5 }
}

/** El que dibuja: mallas, programas y pasadas. No sabe de la app: recibe los números de [MascotaNucleo]. */
internal class MascotaMotor(private val gl: Gl) {
    private class Prog(val id: Int, val p: Int, val capa: Int, val a: Int, val b: Int)
    private lateinit var cuerpo: Prog; private lateinit var rostro: Prog; private lateinit var brazo: Prog; private lateinit var aro: Prog
    private lateinit var estela: Prog; private lateinit var part: Prog; private lateinit var suelo: Prog; private lateinit var halo: Prog
    private lateinit var baja: Prog; private lateinit var sube: Prog; private lateinit var fin: Prog; private lateinit var seda: Prog; private lateinit var horno: Prog
    private val vCuerpo = IntArray(2); private val nCuerpo = IntArray(2); private var vBrazo = 0; private var nBrazo = 0; private var vAro = 0; private var nAro = 0
    private var vEst = 0; private var nEst = 0; private var vPart = 0; private var bPart = 0; private var vQuad = 0; private var vNada = 0
    private var texSeda = 0; var texFondo = 0; private set; var texPli = 0; private set

    private fun prog(vs: String, fs: String): Prog {
        val id = gl.programa(MascotaShaders.CAB + vs, MascotaShaders.CAB + fs)
        return Prog(id, gl.loc(id, "P"), gl.loc(id, "uCapa"), gl.loc(id, "uA"), gl.loc(id, "uB"))
    }

    /** Compila, hace las mallas y dibuja la textura de sedas (una vez: vale para todos los tamaños). */
    fun inicia() {
        val s = MascotaShaders
        cuerpo = prog(s.FORMA + s.CUERPO_VS, s.LUCES + s.CUERPO_FS); rostro = prog(s.FORMA + s.CUERPO_VS, s.LUCES + s.CARA + s.ROSTRO_FS)
        brazo = prog(s.FORMA + s.BRAZO_VS, s.FORMA + s.LUCES + s.BRAZO_FS)
        aro = prog(s.ARO_VS, s.LUCES + s.ARO_FS)
        estela = prog(s.ESTELA_VS, s.LUCES + s.ESTELA_FS)
        part = prog(s.PART_VS, s.PART_FS)
        suelo = prog(s.SUELO_VS, s.SUELO_FS); halo = prog(s.HALO_VS, s.LUCES + s.HALO_FS)
        baja = prog(s.PANT_VS, s.BAJA_FS); sube = prog(s.PANT_VS, s.SUBE_FS); fin = prog(s.PANT_VS, s.FIN_FS); seda = prog(s.PANT_VS, s.SEDA_FS); horno = prog(s.HORNO_VS, s.HORNO_FS)
        esfera(0, 4); esfera(1, 5); tubo(); anillo(); hebras(); chispas()
        vNada = gl.vao()
        texSeda = gl.textura(256, 256, false, true); val l = gl.lienzo(texSeda)
        gl.en(l, 256, 256); gl.modo(0, false, false); gl.usa(seda.id); gl.usaVao(vNada); gl.tira(3, 1); gl.miniaturas(texSeda); gl.borraLienzo(l)
        texFondo = hornea(128, false, MascotaSeda.fondo()); texPli = hornea(512, true, MascotaSeda.pliegues())
        gl.usa(cuerpo.id); gl.u1i(cuerpo.a, 1); gl.u1i(cuerpo.b, 2)
    }
    /** Dibuja una vez una malla con su color en una textura (los pliegues se suman unos a otros sin quemar). */
    private fun hornea(n: Int, suma: Boolean, malla: Pair<FloatArray, ShortArray>): Int {
        val (d, f) = malla; val v = gl.vao(); gl.usaVao(v); val b = gl.buffer(); val q = MascotaSeda.PASO * 4; gl.datos(b, d, d.size, false)
        gl.atributo(b, 0, 4, q, 0, 0); gl.atributo(b, 1, 4, q, 16, 0); gl.indices(gl.buffer(), f)
        val t = gl.textura(n, n, false, true); val l = gl.lienzo(t); gl.en(l, n, n); gl.limpia(); gl.modo(if (suma) 2 else 0, false, false); gl.usa(horno.id); gl.dibuja(f.size, 1); gl.miniaturas(t); gl.borraLienzo(l); return t
    }

    /** La malla del cuerpo: una esfera hecha de triángulos casi iguales (icosaedro partido [n] veces). La [cual] 0, para los tamaños pequeños. */
    private fun esfera(cual: Int, n: Int) {
        val t = (1f + sqrt(5f)) / 2f; val v = ArrayList<FloatArray>()
        fun pon(x: Float, y: Float, z: Float): Int { val l = sqrt(x * x + y * y + z * z); v.add(floatArrayOf(x / l, y / l, z / l)); return v.size - 1 }
        for ((x, y) in listOf(-1f to t, 1f to t, -1f to -t, 1f to -t)) pon(x, y, 0f)
        for ((y, z) in listOf(-1f to t, 1f to t, -1f to -t, 1f to -t)) pon(0f, y, z)
        for ((z, x) in listOf(-1f to t, 1f to t, -1f to -t, 1f to -t)) pon(x, 0f, z)
        var f = intArrayOf(0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1)
        repeat(n) {
            val mitad = HashMap<Int, Int>(); val g = IntArray(f.size * 4); var k = 0
            fun m(a: Int, b: Int): Int { val c = min(a, b) * 20000 + max(a, b); return mitad.getOrPut(c) { val p = v[a]; val q = v[b]; pon(p[0] + q[0], p[1] + q[1], p[2] + q[2]) } }
            for (i in f.indices step 3) {
                val a = f[i]; val b = f[i + 1]; val c = f[i + 2]; val x = m(a, b); val y = m(b, c); val z = m(c, a)
                for (j in intArrayOf(a, x, z, b, y, x, c, z, y, x, y, z)) g[k++] = j
            }
            f = g
        }
        val d = FloatArray(v.size * 3); for (i in v.indices) for (j in 0..2) d[i * 3 + j] = v[i][j]
        vCuerpo[cual] = gl.vao(); gl.usaVao(vCuerpo[cual]); val b = gl.buffer(); gl.datos(b, d, d.size, false); gl.atributo(b, 0, 3, 12, 0, 0)
        gl.indices(gl.buffer(), ShortArray(f.size) { f[it].toShort() }); nCuerpo[cual] = f.size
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
    private fun anillo() { val (v, n) = rejilla(180, 12, { i -> (i * 2 * PI / 180).toFloat() }, { j -> (j * 2 * PI / 12).toFloat() }); vAro = v; nAro = n }
    private fun hebras() { val (v, n) = rejilla(72, 4, { i -> i / 72f }, { j -> j / 2f - 1f }); vEst = v; nEst = n }
    private fun chispas() {
        val q = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        vQuad = gl.vao(); gl.usaVao(vQuad); val b = gl.buffer(); gl.datos(b, q, 8, false); gl.atributo(b, 0, 2, 8, 0, 0)
        vPart = gl.vao(); gl.usaVao(vPart); gl.atributo(b, 0, 2, 8, 0, 0); bPart = gl.buffer(); gl.datos(bPart, FloatArray(MAXP * 12), MAXP * 12, true)
        gl.atributo(bPart, 1, 4, 48, 0, 1); gl.atributo(bPart, 2, 4, 48, 16, 1); gl.atributo(bPart, 3, 4, 48, 32, 1)
    }

    private fun con(p: Prog, d: FloatArray) { gl.usa(p.id); gl.u4v(p.p, d, Pn.N) }

    /** Un fotograma en [z]: [d] son los números, [ps] las partículas (12 por cada una) y [np] cuántas. */
    fun dibuja(z: Lienzo, d: FloatArray, ps: FloatArray, np: Int) {
        val lw = z.lw; val lh = z.lh; val q = if (max(lw, lh) > 460) 1 else 0; val nb = Lienzo.NB
        d[Pn.PANT] = 1f / lw; d[Pn.PANT + 1] = 1f / lh
        gl.en(z.fino, lw, lh); gl.limpia(); gl.usaTextura(1, texFondo); gl.usaTextura(2, texPli); gl.usaTextura(0, texSeda)
        // lo que está detrás: el resplandor, el suelo y la parte de atrás del aro
        gl.modo(1, false, false); gl.usaVao(vQuad)
        con(halo, d); gl.tira(4, 1); con(suelo, d); gl.tira(4, 1)
        gl.modo(1, false, false, true); con(aro, d); gl.u4(aro.capa, 0f, 0f, 0f, 0f); gl.usaVao(vAro); gl.dibuja(nAro, 1)
        // el cuerpo, con su cara
        gl.modo(1, true, true, true); con(cuerpo, d); gl.u4(cuerpo.capa, 0f, 0f, 0f, 0f); gl.usaVao(vCuerpo[q]); gl.dibuja(nCuerpo[q], 1)
        gl.modo(1, true, false, true); con(rostro, d); gl.u4(rostro.capa, -1f, 0f, 0f, 0f); gl.dibuja(nCuerpo[q], 1)
        // los bracitos, el aro por delante, la estela y las partículas
        gl.modo(1, true, true, true); con(brazo, d); gl.usaVao(vBrazo); gl.dibuja(nBrazo, 2)
        gl.modo(1, true, false, true)
        con(aro, d); gl.u4(aro.capa, 1f, 0f, 0f, 0f); gl.usaVao(vAro); gl.dibuja(nAro, 1)
        gl.modo(1, true, false)
        if (d[Pn.ESTELA + 2] > .004f) { con(estela, d); gl.usaVao(vEst); gl.dibuja(nEst, d[Pn.ESTELA2 + 1].toInt().coerceIn(1, 9)) }
        if (np > 0) { gl.datos(bPart, ps, np * 12, true); con(part, d); gl.usaVao(vPart); gl.tira(4, np) }
        gl.resuelve(z.fino, z.lEsc, lw, lh)
        // el resplandor: encoger…
        gl.modo(0, false, false); gl.usaVao(vNada); gl.usa(baja.id); gl.u1i(baja.a, 0)
        for (i in 0 until nb) { gl.en(z.lB[i], z.bw[i], z.bh[i], true); gl.usaTextura(0, if (i == 0) z.tEsc else z.tB[i - 1]); gl.u4(baja.capa, .5f / z.bw[i], .5f / z.bh[i], if (i == 0) 1f else 0f, 0f); gl.tira(3, 1) }
        // …y volver a crecer, sumando
        gl.modo(1, false, false); gl.usa(sube.id); gl.u1i(sube.a, 0)
        for (i in nb - 1 downTo 1) { gl.en(z.lB[i - 1], z.bw[i - 1], z.bh[i - 1]); gl.usaTextura(0, z.tB[i]); gl.u4(sube.capa, .5f / z.bw[i], .5f / z.bh[i], .85f, 0f); gl.tira(3, 1) }
        gl.en(0, z.w, z.h, true); gl.modo(0, false, false); con(fin, d); gl.u1i(fin.a, 0); gl.u1i(fin.b, 1); gl.usaTextura(1, z.tB[0]); gl.usaTextura(0, z.tEsc); gl.tira(3, 1)
    }

    companion object {
        const val MAXP = 260
    }
}
