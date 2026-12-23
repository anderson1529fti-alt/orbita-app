package __PACKAGE__

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 9.0 · La franja de la afinación, con nota: lo que canta el cantante llega por la derecha y, al pasar por donde vas, tu voz lo
 * va encendiendo (lo que no das se queda en rojo). Detrás de tu punto, el rastro de lo último que has cantado, en la octava que
 * sea. Arriba, las que llevas seguidas y si te toca subir o bajar un poco.
 *
 * Se dibuja en el lienzo del escenario ([Escena]), en dp, debajo de la cabecera. Sus notas las agrupa [CintaNotas].
 */
internal class Franja(private val tf: Typeface?, tb: Typeface?) {
    private val cinta = CintaNotas(); private var lectura = -1
    private var ve = 0f
    /** El tono que va en medio y los dp de cada semitono (se acomodan a lo que viene). */
    private var medio = Float.NaN; private var paso = 5.1f; private val o = FloatArray(2)
    /** Dónde va tu punto (en semitonos, desde el de en medio), cuánto se le ve y el aro de cuando clavas una. */
    private var punto = 0f; private var puntoVe = 0f; private var aro = 9f; private var aroOro = false; private var vezAnt = 0
    private var rachaT = 9f; private var rachaAnt = 0
    // «Sube un poco» / «Baja un poco»: solo si lo dice tres veces seguidas
    private var dice = 0; private var diceVe = 0f; private var pensado = 0; private var veces = 0; private var mira = 0f; private var p = 0.0

    private val pf = Paint(Paint.ANTI_ALIAS_FLAG); private val pl = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val pn = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = tf; letterSpacing = -.03f; textAlign = Paint.Align.RIGHT }
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = tb }
    private val rf = RectF(); private val linea = Path(); private val flecha = Path().apply { moveTo(0f, 5f); lineTo(0f, -5f); moveTo(-4f, -1f); lineTo(0f, -5f); lineTo(4f, -1f) }
    private var luz: LinearGradient? = null; private var luzDe = 0; private var cola: LinearGradient? = null; private var colaDe = 0f

    /** Un fotograma: [on], si va (cantando con nota); [alto]: lo que tiene para las notas. */
    fun avanza(dt: Float, on: Boolean, alto: Float) {
        val k = Karaoke; ve = if (Mov.nivel() == 0) (if (on) 1f else 0f) else (ve + (if (on) dt else -dt) / .4f).coerceIn(0f, 1f)
        if (k.lectura != lectura) { lectura = k.lectura; cinta.vacia(); medio = Float.NaN }
        if (!on) { if (ve <= 0f) { puntoVe = 0f; diceVe = 0f; dice = 0; vezAnt = k.vez; rachaAnt = 0 }; return }
        // lo suyo, según se va sabiendo (de golpe, si ya se cantó otra vez: a trozos, para no parar ningún fotograma)
        cinta.lee(min(k.sabidas() - 2, cinta.leidas + 1500)) { k.notaSuya(it) }
        p = k.pos(); val ya = (p / PASO).toInt(); val oido = ya - k.tarda
        if (cinta.campo(ya - 60, ya + 130, o)) {
            val q = min(5.1f, alto * .74f / max(9f, o[1] + 3)); val a = min(1f, dt * 3)
            if (medio.isNaN()) { medio = o[0]; paso = q } else { medio += (o[0] - medio) * a; paso += (q - paso) * a }
        }
        // cada nota: encendida si la das, en rojo si no; mientras no se sabe, como llegó
        val tol = when (k.nivel) { NovaNota.FACIL -> .9f; NovaNota.DIFICIL -> .45f; else -> .65f }; val tn = k.tono; var j = cinta.desde(ya - 70)
        while (j < cinta.notas.size) { val n = cinta.notas[j++]; if (n.a > ya) break
            val v = CintaNotas.va(n, oido, tol, tn) { k.tuya(it) }; n.luz += ((if (v == 1) 1f else 0f) - n.luz) * min(1f, dt * 12); n.mal += ((if (v == 0) 1f else 0f) - n.mal) * min(1f, dt * 8) }
        // tu punto: en lo último que se te ha oído (si acabas de callar, aguanta un momento)
        var u = Float.NaN; var i = oido; while (i > oido - 14 && u.isNaN()) { u = k.tuya(i); if (u.isNaN()) i-- }
        if (!u.isNaN() && !medio.isNaN()) { val y = CintaNotas.enSuOctava(u, suyaCerca(i) + tn) - medio - tn; punto = if (puntoVe < .05f) y else punto + (y - punto) * min(1f, dt * 22) }
        puntoVe += ((if (u.isNaN()) 0f else 1f) - puntoVe) * min(1f, dt * 11)
        if (k.vez != vezAnt) { vezAnt = k.vez; if (k.ultima >= NovaNota.BIEN) { aro = 0f; aroOro = k.ultima == NovaNota.PERFECTO } }
        if (aro < 1f) aro += dt; if (k.racha != rachaAnt) { rachaAnt = k.racha; rachaT = 0f }; if (rachaT < 2f) rachaT += dt
        // lo que se dice arriba
        mira += dt
        if (mira > .12f) { mira = 0f
            val q = if (!k.sonando || k.esperando) 0 else k.afina(p).let { if (it >= 2) it else 0 }.let { if (it == 0 && !k.auriculares && p < 9 && k.racha < 4) CASCOS else it }
            if (q == pensado) veces++ else { pensado = q; veces = 1 } }
        if (pensado != dice || pensado == 0) { if (veces >= 3 || diceVe <= 0f) { diceVe = max(0f, diceVe - dt / .16f); if (diceVe <= 0f && veces >= 3) dice = pensado } } else diceVe = min(1f, diceVe + dt / .2f)
    }
    /** En qué nota canta él alrededor de la medida [i] (sin el tono puesto). */
    private fun suyaCerca(i: Int): Float { val l = cinta.notas; if (l.isEmpty()) return medio; val j = cinta.desde(i); val b = l.getOrNull(j); val a = l.getOrNull(j - 1); return if (b == null) a!!.m else if (a == null || b.a <= i || b.a - i < i - a.b) b.m else a.m }

    fun pinta(c: android.graphics.Canvas, e: Escena, tk: Float) {
        if (ve <= 0f) return
        val q = e.pl; val an = q.an; val alto = q.alto1(true); val x0 = an * .3f; val vp = an * .29f; val base = if (q.ancha) 11f else 12f; val aba = alto - 2
        // (las notas, siempre por debajo de lo que se dice arriba)
        val cen = alto * (if (q.ancha) .63f else .655f); val arr = if (q.ancha) alto * .24f else base + 13.5f
        val a1 = e.a().toArgb(); val a2 = e.b().toArgb(); fun y(s: Float) = (cen - s * paso).coerceIn(arr, aba)
        c.save(); c.translate(q.x0, 52f); if (q.ancha) c.clipRect(0f, -12f, an + 400, alto + 12)
        // las notas
        if (luz == null || luzDe != a1) { luzDe = a1; luz = LinearGradient(0f, 0f, x0, 0f, a1, a2, Shader.TileMode.CLAMP) }
        var j = cinta.desde(((p - (x0 + 12) / vp) / PASO).toInt())
        if (!medio.isNaN()) while (j < cinta.notas.size) {
            val n = cinta.notas[j++]; val x = x0 + ((n.a * PASO - p) * vp).toFloat(); if (x > an + 40) break
            val w = (n.b + 1 - n.a) * PASO.toFloat() * vp; val al = ve * (.32f + .68f * ((x + w + 10) / 50).coerceIn(0f, 1f)) * (if (q.ancha) ((x + w) / 40).coerceIn(0f, 1f) else 1f); val yy = y(n.m - medio)
            rf.set(x, yy - 4.5f, x + max(9f, w - 3), yy + 4.5f); pf.color = blanco(.24f * al); c.drawRoundRect(rf, 4.5f, 4.5f, pf)
            val hecho = (x0 - x).coerceIn(0f, w); if (hecho <= 0f || (n.luz < .02f && n.mal < .02f)) continue
            c.save(); c.clipRect(x, yy - 6, x + hecho, yy + 6)
            if (n.mal > .02f) { pf.color = ((.5f * al * n.mal * 255).roundToInt() shl 24) or 0xFF786E; c.drawRoundRect(rf, 4.5f, 4.5f, pf) }
            if (n.luz > .02f) { pf.color = -1; pf.alpha = (al * n.luz * 255).roundToInt(); pf.shader = luz; c.drawRoundRect(rf, 4.5f, 4.5f, pf); pf.shader = null }
            c.restore()
        }
        // tu voz: el rastro y, en la línea de ahora, el punto
        if (!medio.isNaN()) voz(c, e, x0, vp, ::y)
        // arriba: las seguidas, a la derecha; a la izquierda, qué te toca hacer
        if (rachaAnt > 3) { val s = 1 + .32f * exp(-9 * rachaT); pn.textSize = 15f * tk; pn.color = e.a(.74f).toArgb(); pn.alpha = (ve * 255).roundToInt(); c.save(); c.scale(s, s, an - 60, base - 5); c.drawText("$rachaAnt seguidas", an - 20, base, pn); c.restore() }
        if (dice != 0 && diceVe > 0f) {
            pt.textSize = 14.5f * tk; pt.color = blanco(.86f * ve * diceVe); var x = 20f; val b1 = if (q.ancha) base - 7 else base
            if (dice != CASCOS) { pl.color = pt.color; pl.strokeWidth = 2.2f; c.save(); c.translate(25f, b1 - 5); if (dice == 2) c.rotate(180f); c.drawPath(flecha, pl); c.restore(); x = 36f }
            c.drawText(if (dice == 3) "Sube un poco" else if (dice == 2) "Baja un poco" else "Con auriculares te oigo mejor", x, b1, pt)
        }
        c.restore()
    }
    private inline fun voz(c: android.graphics.Canvas, e: Escena, x0: Float, vp: Float, y: (Float) -> Float) {
        val k = Karaoke; val tn = k.tono; val i1 = (p / PASO).toInt() - k.tarda; val i0 = ((p - 1.3) / PASO).toInt(); linea.rewind()
        var a = Float.NaN; var b = Float.NaN; var va = false; var ux = 0f; var hay = false
        // (cada medida, suavizada con las de al lado; donde callas, se corta)
        for (i in i0..i1 + 1) {
            val s = if (i > i1) Float.NaN else k.tuya(i).let { if (it.isNaN()) it else CintaNotas.enSuOctava(it, suyaCerca(i) + tn) - medio - tn }
            if (!b.isNaN()) { val m = ((if (a.isNaN()) b else a) + 2 * b + (if (s.isNaN()) b else s)) / 4; ux = x0 + (((i - 1) * PASO - p) * vp).toFloat(); if (va) linea.lineTo(ux, y(m)) else linea.moveTo(ux, y(m)); va = true; hay = true } else va = false
            a = b; b = s
        }
        val py = y(punto)
        if (hay) {
            if (x0 - ux < .5f * vp && puntoVe > .3f) linea.lineTo(x0, py)
            if (cola == null || colaDe != x0) { colaDe = x0; cola = LinearGradient(x0 - 1.3f * vp, 0f, x0 - .6f * vp, 0f, 0xFFFFFF, -1, Shader.TileMode.CLAMP) }
            pl.shader = cola; pl.color = -1; pl.strokeWidth = 8f; pl.alpha = (.22f * ve * 255).roundToInt(); c.drawPath(linea, pl); pl.strokeWidth = 3f; pl.alpha = (ve * 255).roundToInt(); c.drawPath(linea, pl); pl.shader = null
        }
        val v = ve * puntoVe; if (v < .01f) return
        if (aro < .5f) { val u = aro / .5f; pl.color = if (aroOro) 0xFFFFE08A.toInt() else e.a(.78f).toArgb(); pl.alpha = ((1 - u) * v * 255).roundToInt(); pl.strokeWidth = 3 - 2 * u; c.drawCircle(x0, py, 6 + 22 * (1 - (1 - u) * (1 - u)), pl) }
        e.destello(c, x0, py, 20f, .9f * v); pf.color = -1; pf.alpha = (v * 255).roundToInt(); c.drawCircle(x0, py, 5f, pf)
    }
    private fun blanco(a: Float): Int = ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or 0xFFFFFF

    private companion object { const val PASO = NovaNota.PASO; const val CASCOS = 9 }
}
