package __PACKAGE__

import android.graphics.Typeface
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

/**
 * 9.0 · La función: el escenario ([Escena]) con la letra en su pared ([Muro]) y lo que hace Nova en cada momento. Es la misma
 * al elegir canción (la pared enseña un trozo de su letra, y Nova la baila) y al cantarla (la pared va con [Karaoke]), en el
 * apartado de Karaoke y en su ventana.
 */
internal class Funcion(d: Float, tf: Typeface?, tb: Typeface? = null) {
    val e = Escena(d); val muro = Muro(tf).also { it.alCantar = { letras, dura -> Mascota.canta(letras, dura) } }; private val franja = Franja(tf, tb)
    private val pizarra = Pizarra()
    /** Lo grande que se quiere el texto (Ajustes › Aspecto). */
    var tk = 1f
    /** La última vez que se tocó algo: si no suena nada y nadie toca, el escenario se queda quieto y Nova se duerme. */
    @Volatile var tocado = SystemClock.uptimeMillis()
    private var actuaba = false; private var bpm = 0f

    // ---------------------------------------------------------------- lo que hay en la pared
    private var modo = NADA; private var clave: Any? = null; private var velo = 0f
    // (eligiendo: el trozo de letra, que da vueltas)
    private var pared: Pared? = null; private var tp = 0.0; private var tm: Array<Muro.Tiempos> = emptyArray()
    // (cantando: cuándo empieza cada verso, si dice algo y cuándo acaba el último)
    private var t0 = DoubleArray(0); private var con = BooleanArray(0); private var fin = 0.0; private val tv = HashMap<Int, Muro.Tiempos>()
    private var y0 = Float.NaN; private var y1 = 0f; private var libre = 90f

    /** Si hay que seguir dibujando: siempre al cantar o si suena algo; eligiendo, mientras se toca o acaba de tocarse. */
    fun viva(): Boolean = actuaba || Bar.playing || e.tE < 4f || e.conConfeti || SystemClock.uptimeMillis() - tocado < CALMA

    /** La canción del escenario; [lado]: por dónde llega (1: la siguiente; -1: la de antes). */
    fun cancion(t: Track?, tono: Float, segundo: Float, lado: Int) {
        val otra = t != null && e.id.isNotEmpty() && t.id != e.id; e.pon(t?.id ?: "", tono, segundo)
        if (!otra) return
        tocado = SystemClock.uptimeMillis(); bpm = 0f
        if (lado != 0) Mascota.pide { it.haz(if (lado > 0) Gesto.GIRA else Gesto.LADOS) }
        if (Bar.playing) Mascota.pasa(Suceso.CANCION)
    }

    // ---------------------------------------------------------------- un fotograma
    private var tEant = 0f; private var ritmoAt = 0L; private var pAnt = 0.0; private var dicho = -1; private var finDe = -1; private var finEs = 0.0
    private var cuentaAnt = 0; private var vaAnt = -1; private var contaba = 0L; private var vezAnt = 0; private var vueltaAnt = 0; private var festejo = 0

    /** [actua]: se está cantando (o a punto); si no, se elige. */
    fun cuadro(dt: Float, actua: Boolean) {
        val k = Karaoke; val ahora = SystemClock.uptimeMillis(); val canta = actua && k.id.isNotEmpty(); val pl = e.pl
        if (canta != actuaba) { actuaba = canta; tocado = ahora; dicho = -1; pAnt = 0.0; vaAnt = -1; vezAnt = k.vez; vueltaAnt = k.vueltas }
        if (ahora - ritmoAt > 1000) { ritmoAt = ahora; bpm = Lib.byId(e.id)?.let { Analizador.get(it)?.bpm?.toFloat() } ?: 0f }
        // el golpe: el de lo que se canta; eligiendo, el de lo que suena (o, sin música, a su aire)
        val real = if (canta) k.golpe() else if (Bar.playing && Player.mode == 0 && Luces.on()) { Luces.step(ahora, true); Luces.k } else -1f
        val corre = if (canta) (k.sonando && !k.esperando) || e.fin else true
        val quieta = ahora - tocado
        // (los focos se atenúan mientras Nova calcula la nota y cuando ya no hay nadie)
        val luz = if (canta && k.calificando) .3f else if (!canta && !Bar.playing && quieta > CALMA - 3500) max(.4f, 1 - (quieta - CALMA + 3500) / 3500f * .6f) else 1f
        oscura += (luz - oscura) * min(1f, dt * 4)
        val emo = if (e.fin) 1f else if (canta && k.nota && k.vivo >= 0f) .25f * k.vivo + .75f * min(1f, k.racha / 14f) else .5f
        e.avanza(dt, canta, corre, real, if (bpm > 0f) bpm else 105f, oscura, emo)
        if (!canta) { Mascota.escenaDe = e.id; if (e.tE > .5f && Mov.nivel() > 0) Mascota.escenaHasta = ahora + 700 }
        // Nova cae en la tarima, y saluda
        if (tEant < .9f && e.tE >= .9f) { Mascota.pasa(Suceso.GOLPE_FUERTE); Mascota.pide { it.pon(Cara.FELIZ, 1.6f) } }
        if (tEant < 1.32f && e.tE >= 1.32f && !canta) Mascota.pide { it.haz(Gesto.SALUDA) }
        tEant = e.tE
        letra(dt, canta, ahora)
        // con nota: la franja, y el micrófono, que se enciende con tu voz
        franja.avanza(dt, canta && k.nota && !e.fin && !k.acabado && Canta.falta().isEmpty(), pl.alto1(true))
        e.voz += ((if (canta && k.sonando && k.teOye) max(.25f, k.micNivel) else 0f) - e.voz) * min(1f, dt * 10)
        acto(canta, ahora)
    }
    private var oscura = 1f

    private fun letra(dt: Float, canta: Boolean, ahora: Long) {
        val k = Karaoke; val pl = e.pl; val nota = canta && k.nota; muro.tinta(e.a(), e.b())
        // qué toca en la pared (lo que hay se va, y entra lo nuevo; si solo cambian los tiempos, sigue donde estaba)
        val qm: Int; val qc: Any?
        if (canta) { val si = k.letra == "sync" && k.lines.isNotEmpty() && Canta.enPared().isEmpty(); qm = if (si) LETRA else NADA; qc = if (si) k.lines else null }
        else { val m = Canta.muestra?.takeIf { it.id == e.id }; qm = if (m != null) MUESTRA else NADA; qc = m }
        if (qc !== clave || qm != modo) {
            if (modo == LETRA && qm == LETRA && k.lines.size == t0.size) pon(qm, qc)
            else { velo = if (Mov.nivel() == 0 || modo == NADA) 0f else max(0f, velo - dt / .16f); if (velo <= 0f) pon(qm, qc) }
        } else if (velo < 1f) velo = if (Mov.nivel() == 0) 1f else min(1f, velo + dt / .22f)
        val an = pl.an - 40; val a1 = pl.alto1(nota); val a2 = pl.suelo(canta && k.practica)
        if (modo == LETRA) {
            muro.cabe(an, (a2 - a1 - 24) * .645f, min(if (pl.ancha) 64f else 46f, an * .118f) * tk, 15f); libre = min(150f, (a2 - a1) * .5f)
            val p = k.pos(); pizarra.mira(t0, con, p, k.hueco(p), fin); muro.avanza(dt, pizarra.va, pizarra.des, libre)
            if (canta) sigue(p, ahora)
        } else {
            muro.cabe(an, pl.cabeza0 - 12, 35f * tk, 15f); val x = pared
            if (x != null) { if (e.tE > 1.2f) tp += dt; if (tp > x.dura) tp = 0.0; muro.avanza(dt, x.toca(tp), -1, 0f) } else muro.avanza(dt, -1, -1, 0f)
            if (cuentaAnt != 0) { cuentaAnt = 0; muro.cuenta(0); k.cuentaVista = 0 }
        }
        // a qué altura: en medio de lo que deja libre la cabeza de Nova (cantando, un poco más arriba: debajo espera el que viene)
        val hv = if (muro.altoVivo > 0f) muro.altoVivo else if (modo == LETRA) libre else 70f
        val q0 = max(14f, (pl.cabeza0 - hv) / 2 - 2); val q1 = a1 + max(0f, (a2 - a1 - 14 - hv * 1.62f) * .34f)
        if (y0.isNaN()) { y0 = q0; y1 = q1 } else { y0 += (q0 - y0) * min(1f, dt * 9); y1 += (q1 - y1) * min(1f, dt * 7) }
    }
    private fun pon(m: Int, c: Any?) {
        modo = m; clave = c; tv.clear(); muro.canta = m == LETRA
        when (m) {
            MUESTRA -> { val x = (c as Canta.Muestra).pared; pared = x; tp = 0.0; tm = Array(x.versos.size) { Muro.Tiempos(x.versos[it].cuando, x.versos[it].fin) }; muro.pon(x.versos.map { it.texto }) }
            LETRA -> { val l = Karaoke.lines; pared = null; t0 = DoubleArray(l.size) { l[it].t }; con = BooleanArray(l.size) { l[it].text.isNotBlank() }; fin = con.indexOfLast { it }.let { if (it < 0) 0.0 else Karaoke.finVerso(it) }; finDe = -1; muro.pon(l.map { it.text }) }
            else -> { pared = null; t0 = DoubleArray(0); muro.pon(emptyList()) }
        }
    }
    private fun tiempos(i: Int): Muro.Tiempos? {
        if (modo != LETRA) return tm.getOrNull(i)
        val q = Karaoke.cuando(i) ?: return null; val y = tv[i]; return if (y != null && y.ini === q) y else Muro.Tiempos(q, Karaoke.finVerso(i)).also { tv[i] = it }
    }

    /** Cantando: la cuenta antes de entrar, lo que dice cada verso al acabar y los destellos de las notas clavadas. */
    private fun sigue(p: Double, ahora: Long) {
        val k = Karaoke; val n = if (k.sonando) pizarra.cuenta else 0
        if (n != cuentaAnt) { cuentaAnt = n; muro.cuenta(n); k.cuentaVista = n
            if (n > 0) { if (n == 3) k.cuentas++; contaba = ahora; Mascota.pasa(Suceso.GOLPE_FUERTE); Mascota.pide { it.haz(Gesto.PALMAS) } } }
        if (pizarra.va >= 0 && vaAnt < 0 && k.sonando && ahora - contaba < 1600) Mascota.pide { it.haz(Gesto.VAMOS); it.pon(Cara.FELIZ, .8f) }
        vaAnt = pizarra.va
        if (k.vez != vezAnt) { vezAnt = k.vez; if (k.nota && k.ultima == NovaNota.PERFECTO) muro.estalla() }
        if (k.practica) { if (k.vueltas != vueltaAnt) { if (k.vueltas > vueltaAnt && k.nota) muro.di(Cancionero.elogio(k.notaVuelta)); vueltaAnt = k.vueltas }; dicho = pizarra.va; pAnt = p; return }
        if (p < pAnt - .8 || p > pAnt + 3) { dicho = con.indices.lastOrNull { con[it] && t0[it] < p - .3 }?.minus(1) ?: -1; finDe = -1 }; pAnt = p
        if (!k.nota || !k.sonando) return
        var i = dicho + 1; while (i < con.size && !con[i]) i++
        if (i >= con.size) return
        if (finDe != i) { finDe = i; finEs = k.finVerso(i) }
        if (p > finEs + .4) { dicho = i; val v = k.notaVerso(i); if (v >= 0) { muro.di(Cancionero.elogio(v)); if (v > 80) Mascota.pasa(Suceso.ME_GUSTA) } }
    }

    /** El final: se encienden los focos, sale la nota y Nova la celebra. */
    private fun acto(canta: Boolean, ahora: Long) {
        val k = Karaoke; val acaba = canta && k.acabado && !k.practica && !k.calificando
        if (acaba && !e.fin) { e.fin = true; e.tF = 0f; festejo = 0 } else if (!acaba && e.fin) { e.fin = false; e.recoge() }
        if (!e.fin) return
        val r = k.resultado; val n = if (k.nota) r?.nota ?: -1 else 100; val bien = n >= 85
        if (festejo == 0 && e.tF >= 1.05f) {
            festejo = 1
            if (n >= 0) { e.lanza(if (n >= 50) 90 else 40); Mascota.pasa(Suceso.LISTO); Mascota.pide { it.haz(Gesto.CELEBRA); it.pon(if (bien) Cara.ESTRELLAS else Cara.FELIZ, 3.4f) } }
            else Mascota.pide { it.pon(Cara.CURIOSA, 2.4f) }
        } else if (festejo == 1 && e.tF >= 2.4f) { festejo = 2; if (bien) e.lanza(50) }
    }

    // ---------------------------------------------------------------- en el lienzo del escenario
    fun pinta(c: android.graphics.Canvas) {
        val pl = e.pl; val x = pl.x0 + pl.an / 2; val y = 52 + y0 + (y1 - y0) * e.m; val al = e.pared * velo * (if (e.fin) max(0f, 1 - e.tF * 4) else 1f)
        val t = if (modo == LETRA) Karaoke.pos() + ADELANTO else tp
        muro.pinta(c, x, y, t, al, true) { tiempos(it) }
        franja.pinta(c, e, min(1.2f, tk))
        if (modo != LETRA) return
        if (pizarra.llena >= 0f) { espera += (1 - espera) * .12f; llena = pizarra.llena } else espera *= .8f
        muro.pintaEspera(c, x, y + libre / 2, llena, e.golpe, al * espera)
        muro.pintaCuenta(c, x, y, libre, al); muro.pintaBravo(c, x, y + (if (muro.altoVivo > 0f) muro.altoVivo else libre) + 14, al)   // (siempre donde espera el que viene: en un rato sin voz, debajo de los puntos y de la cuenta)
    }
    private var espera = 0f; private var llena = 0f

    companion object {
        private const val NADA = 0; private const val MUESTRA = 1; private const val LETRA = 2
        /** La letra se enciende un pelo antes de sonar: así se lee a tiempo. */
        const val ADELANTO = .15
        private const val CALMA = 45_000L
    }
}
