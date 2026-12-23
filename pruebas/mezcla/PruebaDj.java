import java.util.*;

/**
 * 9.0 beta 2 · La Mezcla de DJ: por dónde se va cada canción, por dónde entra la siguiente y con qué truco. Las canciones son inventadas
 * (se sabe pulso a pulso si cantan y lo fuerte que están) y lo que se mide son los volúmenes de verdad del motor (NovaRemix.Renderer),
 * sin abrir ningún sonido. Uso: pruebas/mezcla/dj.sh
 */
public class PruebaDj {
    static int bien, mal;
    static void mira(String que, boolean ok, String como) { if (ok) bien++; else mal++; System.out.println((ok ? "BIEN  " : "MAL   ") + que + (como.isEmpty() ? "" : "  " + como)); }
    static String n(double v) { return String.format(Locale.US, "%.1f", v); }

    // ---------------------------------------------------------------- canciones inventadas
    /** e: la fuerza de cada compás (dB, 0 = lo fuerte). voz: empieza, acaba, empieza, acaba… en compases (con decimales). */
    static NovaRemix.Song hace(String id, double bpm, int tono, float[] e, double... voz) {
        NovaRemix.Song s = new NovaRemix.Song(id, id, id); double bar = 240 / bpm; int k = e.length;
        s.dur = k * bar; s.bpm = bpm; s.key = tono; s.keyOut = tono; s.grid = true; s.conf = 4; s.energy = 0.6; s.loud = -10;
        s.barT = new double[k + 1]; for (int i = 0; i <= k; i++) s.barT[i] = i * bar;
        s.barE = new float[k]; for (int i = 0; i < k; i++) s.barE[i] = -10 + e[i];
        s.beats = new double[4 * k]; for (int i = 0; i < 4 * k; i++) s.beats[i] = i * bar / 4;
        s.fps = 20; s.ms = new float[(int) (s.dur * 20)]; for (int i = 0; i < s.ms.length; i++) s.ms[i] = (float) Math.pow(10, (-10 + e[Math.min(k - 1, (int) (i / 20.0 / bar))]) / 10);
        int[] t = new int[voz.length]; for (int i = 0; i < voz.length; i++) t[i] = (int) Math.round(voz[i] * bar * 10);
        s.vt = NovaEscucha.deTramos(t, s.dur);
        return s;
    }
    /** La misma, pero sigue sonando (y cantando) después de su último compás. */
    static NovaRemix.Song cola(NovaRemix.Song s, double seg) {
        double antes = s.dur; s.dur += seg; int n = s.ms.length; s.ms = Arrays.copyOf(s.ms, (int) (s.dur * 20)); Arrays.fill(s.ms, n, s.ms.length, s.ms[n - 1]);
        float[] v = s.vt; s.vt = NovaEscucha.deTramos(new int[] { 0, (int) (s.dur * 10) }, s.dur); for (int i = 0; i < v.length && (i + 1) * NovaEscucha.PASO <= antes; i++) s.vt[i] = v[i]; return s;
    }
    /** La misma, pero desde el compás k se va apagando poco a poco hasta casi nada (al final, 30 dB más floja). */
    static NovaRemix.Song apaga(NovaRemix.Song s, double k) {
        double t0 = k * 240 / s.bpm; for (int i = 0; i < s.ms.length; i++) { double t = i / 20.0; if (t > t0) s.ms[i] *= (float) Math.pow(10, -3 * (t - t0) / (s.dur - t0)); }
        for (int b = 0; b < s.barE.length; b++) { double e = 0; int n = 0; for (int i = (int) (s.barT[b] * 20); i < Math.min(s.ms.length, s.barT[b + 1] * 20); i++) { e += s.ms[i]; n++; } s.barE[b] = (float) (10 * Math.log10(e / Math.max(1, n) + 1e-12)); } return s;
    }
    static float[] junta(float[]... l) { int n = 0; for (float[] x : l) n += x.length; float[] o = new float[n]; int k = 0; for (float[] x : l) for (float v : x) o[k++] = v; return o; }
    static float[] igual(int n, double v) { float[] o = new float[n]; Arrays.fill(o, (float) v); return o; }

    // ---------------------------------------------------------------- lo que se oye de verdad
    static class Paso { double corta, medias, dos, hueco, muda; int t, x; double sale, entra, suenaA; NovaRemix.Deck a, b; }
    static double vol(NovaRemix.Deck d, double t) { return t < d.tIni || t > d.outEnd ? 0 : d.gain.at(t) * d.vox.at(t) * Math.min(1, d.lp.at(t) / 1800.0) * Math.min(1, 700.0 / Math.max(700, d.hp.at(t))); }
    static boolean canta(NovaRemix.Song s, double t) { return s.canta(t - 0.01, t + 0.01) > 0.5; }
    /** Lo que le queda (o lo que lleva) a la frase que se está cantando en t; 0 si no canta nadie ahí. */
    static double resto(NovaRemix.Song s, double t, int d) { if (!canta(s, t - 0.13) || !canta(s, t + 0.13)) return 0; double q = 0; while (q < 60 && canta(s, t + d * (q + 0.1))) q += 0.1; return q; }
    static Paso mide(NovaRemix.Plan p, NovaRemix.Renderer r, int i) {
        Paso o = new Paso(); NovaRemix.Deck a = o.a = r.decks.get(i), b = o.b = r.decks.get(i + 1); o.t = p.trans[i]; o.x = p.xBars[i];
        double ta = a.outEnd, tb = b.tIni; for (double t = a.outEnd; t > a.outEnd - 60; t -= 0.05) if (vol(a, t) >= 0.5) { ta = t; break; }
        for (double t = b.tIni; t < b.tIni + 60; t += 0.05) if (vol(b, t) >= 0.5) { tb = t; break; }
        o.corta = resto(a.s, a.inAt(ta), 1); o.medias = resto(b.s, b.inAt(tb), -1);
        double t0 = Math.min(b.tIni, a.outEnd) - 1, t1 = Math.max(a.outEnd, b.outBar(b.s.body)) + 1;
        for (double t = t0; t < t1; t += 0.05) if (vol(a, t) >= 0.35 && canta(a.s, a.inAt(t)) && vol(b, t) >= 0.35 && canta(b.s, b.inAt(t))) o.dos += 0.05;
        // (lo que canta la nueva y no se oye, con ella ya sonando)
        for (double t = b.tIni; t < b.tIni + 60; t += 0.05) if (b.vox.at(t) < 0.5 && canta(b.s, b.inAt(t))) o.muda += 0.05;
        // (el hueco: el medio compás más flojo alrededor de la unión, frente a lo fuerte)
        double w = 2 * a.beatSec; double[] g = new double[1];
        for (double t = t0 - w; t < t1; t += w / 4) { double pot = 0; for (int k = 0; k < 8; k++) for (int q = i; q <= i + 1; q++) { double v = NovaQC.nivel(p, r.decks.get(q), q, t + w * (k + .5) / 8, g); if (v > -90) pot += Math.pow(10, v / 10) / 8; } o.hueco = Math.max(o.hueco, -13 - 10 * Math.log10(pot + 1e-9)); }
        o.sale = a.inAt(a.outEnd); o.entra = b.inAt(b.tIni); o.suenaA = (o.sale - a.inAt(a.tIni)) / a.s.dur;
        return o;
    }
    /** Los segundos que lo que suena se queda flojo (12 dB por debajo de lo fuerte) alrededor de la unión, mirando dentro de cada compás. */
    static double apagado(NovaRemix.Plan p) {
        NovaRemix.Renderer r = NovaQC.mide(p); NovaRemix.Deck a = r.decks.get(0), b = r.decks.get(1); double q = 0;
        for (double t = Math.min(b.tIni, a.outEnd) - 5; t < Math.max(a.outEnd, b.outBar(b.s.body)) + 2; t += 0.05) { double e = 1e-9; for (NovaRemix.Deck d : new NovaRemix.Deck[] { a, b }) if (t >= d.tIni && t <= d.outEnd) { double v = d.gain.at(t); int i = (int) (d.inAt(t) * 20); if (i >= 0 && i < d.s.ms.length) e += v * v * d.s.ms[i] / Math.pow(10, d.s.loud / 10); } if (10 * Math.log10(e) < -12) q += 0.05; }
        return q;
    }
    static NovaRemix.Plan plan(long semilla, boolean stems, NovaRemix.Song... l) {
        NovaRemix.Opts op = new NovaRemix.Opts(); op.order = new int[l.length]; for (int i = 0; i < l.length; i++) op.order[i] = i; op.seed = semilla; op.stems = stems; op.pistas = stems;
        List<NovaRemix.Song> c = new ArrayList<>(); for (NovaRemix.Song s : l) { NovaRemix.Song x = s.copy(); x.aire = s.aire; c.add(x); }
        return NovaRemix.mezcla(c, op);
    }
    static Paso une(NovaRemix.Song a, NovaRemix.Song b) { NovaRemix.Plan p = plan(0, false, a, b); return mide(p, NovaQC.mide(p), 0); }
    static String di(Paso q) { return NovaRemix.TNAME[q.t] + " de " + q.x + " · sale en " + n(q.sale) + (q.corta > .3 ? " CORTA " + n(q.corta) : "") + " · entra en " + n(q.entra) + (q.medias > .3 ? " A MEDIAS " + n(q.medias) : "") + " · dos voces " + n(q.dos) + " · hueco " + n(q.hueco); }

    /** Un respiro y, detrás, su último estribillo: ese respiro invita a irse, pero sin el estribillo la canción se queda a medias. */
    static void estribillo() {
        for (boolean aparte : new boolean[] { false, true }) for (double bpm : new double[] { 100, 124 }) {
            double bar = 240 / bpm; NovaRemix.Song a = hace("a", bpm, 9, junta(igual(48, 0), igual(4, -14), igual(8, 0)), 8, 24, 24.5, 47, 52, 59.9); a.coro = new int[] { (int) (160 * bar), (int) (240 * bar), (int) (520 * bar), (int) (600 * bar) };
            NovaRemix.Plan p = plan(0, aparte, a, hace("b", bpm, 9, junta(igual(8, -6), igual(56, 0)), 12, 28, 32, 60)); Paso q = mide(p, NovaQC.mide(p), 0);
            mira("no se va antes de su último estribillo" + (aparte ? ", tampoco con las voces aparte" : "") + ", a " + n(bpm), q.sale / bar > 59, di(q) + " · compás " + n(q.sale / bar) + " de 60");
        }
    }

    // ---------------------------------------------------------------- una a una
    static void sueltas() {
        // (120 pulsaciones: un compás, 2 segundos)
        // la que se va canta sin parar menos en dos sitios: al acabar el compás 40 y al acabar el 56
        NovaRemix.Song a = hace("a", 120, 0, junta(igual(8, -8), igual(56, 0), igual(8, -4)), 8, 39.9, 41, 55.9, 57, 71.5);
        // la nueva, 8 compases de música y después canta
        NovaRemix.Song b = hace("b", 120, 0, junta(igual(8, -5), igual(56, 0)), 8, 30, 31, 60);
        Paso q = une(a, b);
        mira("se va cuando acaba de cantar, no a media frase", q.corta < .3, di(q));
        mira("y la nueva entra con su música debajo, y no canta hasta que la otra ha acabado", q.t == NovaRemix.BLEND && q.x >= 4 && q.dos < .3 && q.medias < .3, di(q));
        // un final que se va apagando dentro del último compás: la nueva no espera a que no se oiga nada (con ritmos distintos, que no pueden ir juntas)
        NovaRemix.Song f1 = apaga(hace("f1", 92, 0, igual(64, 0), 8, 20, 21, 50), 62.8), f2 = hace("f2", 131, 0, igual(64, 0), 8, 30, 31, 60); f1.aire = f2.aire = NovaDj.URBANO;
        NovaRemix.Plan fp = plan(0, false, f1, f2); mira("si el final se apaga poco a poco, la siguiente no espera a que no se oiga nada", apagado(fp) < 0.7, n(apagado(fp)) + " s flojos · " + NovaDj.nombre(fp, 0) + ", " + di(une(f1, f2)));
        // la nueva canta desde el primer compás: no puede ir debajo de nadie que cante
        NovaRemix.Song c = hace("c", 120, 0, igual(64, 0), 0, 7.5, 8, 30, 31, 60);
        q = une(a, c); mira("si la nueva canta desde el principio, no se pisan", q.dos < .3 && q.corta < .3 && q.medias < .3, di(q));
        // su primera frase empieza un poco antes del compás (el «y…» de antes del estribillo): se tiene que oír
        NovaRemix.Song d = hace("d", 120, 0, junta(igual(4, -9), igual(60, 0)), 3.7, 11.5, 12, 30, 31, 60);
        q = une(a, d); mira("la palabra que va antes del compás también se oye", q.medias < .3 && q.entra <= 3.75 * 2 && q.dos < .3, di(q));
        // canta sin parar ni un momento: se va al acabar una parte y poco a poco, no de un tajo
        NovaRemix.Song e = hace("e", 120, 0, junta(igual(8, -8), igual(56, 0)), 8, 64);
        q = une(e, b); mira("si no para nunca de cantar, se va fundiéndose o al final, sin que canten las dos", q.dos < .5 && (q.t == NovaRemix.BLEND || q.corta < .3), di(q));
        // ritmos que no se pueden juntar
        NovaRemix.Song f = hace("f", 88, 0, junta(igual(4, -8), igual(60, 0)), 4, 20, 21, 40);
        q = une(a, f); mira("con ritmos muy distintos, un eco y la nueva desde su principio", q.t != NovaRemix.BLEND && q.t != NovaRemix.CORTES && q.corta < .3 && q.medias < .3 && q.entra < 9, di(q));
        // el final se apaga: no se espera a que no suene nada
        NovaRemix.Song g = hace("g", 120, 0, junta(igual(48, 0), new float[] { -3, -6, -9, -12, -16, -20, -26, -32 }), 0, 47.5);
        q = une(g, c); mira("no deja un hueco sin fuerza aunque la canción se apague", q.hueco < 9 && q.corta < .3, di(q));
        // con la voz separada, se puede quitar la de la que se va
        NovaRemix.Plan p = plan(0, true, e, c); q = mide(p, NovaQC.mide(p), 0); mira("con la voz separada tampoco cantan las dos", q.dos < .3, di(q));
        // sin saber dónde cantan: sale algo razonable
        NovaRemix.Song h = a.copy(), i = b.copy(); h.vt = null; i.vt = null; p = plan(0, false, h, i); q = mide(p, NovaQC.mide(p), 0);
        mira("sin saber dónde canta ninguna, también se unen", q.sale > a.dur * .5 && q.hueco < 9, di(q));
        // …y a la nueva no se le quita su primera estrofa para que quepa
        mira("ni a la nueva se la deja muda un buen rato", q.muda < 3, "muda " + n(q.muda) + " · " + di(q));
        // canta después de su último compás: no se la corta ni se la pisa, la nueva la espera
        NovaRemix.Song j = cola(hace("j", 120, 0, igual(64, 0), 0, 30, 31, 64), 1.5), l = hace("l", 96, 0, igual(64, 0), .1, 20, 21, 60);
        q = une(j, l); mira("si canta hasta el final del todo, la nueva espera a que acabe", q.corta < .3 && q.dos < .3 && q.sale > 129 && q.entra < 1 && q.hueco < 12, di(q));
        // donde solo coge aire a lo mejor ni ha acabado la frase: irse ahí cuesta más que donde se calla un buen rato, y menos que a media palabra
        NovaDj.Mapa w = new NovaDj.Mapa(hace("w", 120, 0, igual(64, 0), 0, 24, 24.75, 39.9, 40.05, 64)); double largo = w.corta(NovaDj.G * 24 + 4), corto = w.corta(NovaDj.G * 40), nada = w.corta(NovaDj.G * 50);
        mira("mejor donde acaba una frase que donde solo coge aire", largo < corto - .1 && corto < nada - .5, n(largo * 10) + " < " + n(corto * 10) + " < " + n(nada * 10));
        // canciones muy cortas
        NovaRemix.Song m = hace("m", 120, 0, igual(6, 0), 0, 5), o = hace("o", 120, 0, igual(3, 0)); p = plan(0, false, m, o, m); NovaRemix.Renderer r = NovaQC.mide(p);
        boolean ok = true; for (NovaRemix.Song s : p.order) ok &= s.len >= 2 && s.body >= 0 && s.body + s.len <= s.bars() + 1; mira("con canciones de cuatro segundos no se rompe", ok && r.total > 0, "");
    }

    // ---------------------------------------------------------------- muchas
    /** Una canción cualquiera: su intro, estrofas y estribillos, su final, y quien canta, por frases que respiran (o casi sin parar). */
    static NovaRemix.Song una(Random r, int num, double bpm, int tono) {
        int intro = new int[] { 0, 2, 4, 8, 8, 16 }[r.nextInt(6)], fin = new int[] { 0, 2, 4, 8 }[r.nextInt(4)]; List<float[]> e = new ArrayList<>(); e.add(igual(intro, -5 - r.nextInt(9))); int k = intro, partes = 3 + r.nextInt(3);
        for (int q = 0; q < partes; q++) { int l = r.nextInt(3) == 0 ? 16 : 8; e.add(igual(l, q % 2 == 0 ? -3 - r.nextInt(3) : 0)); k += l; }
        int voz = k; float[] f = new float[fin]; boolean apaga = r.nextBoolean(); for (int q = 0; q < fin; q++) f[q] = apaga ? -4 * (q + 1) : -5; e.add(f);
        List<Double> v = new ArrayList<>(); boolean seguido = r.nextInt(4) == 0; double t = intro + (r.nextInt(3) == 0 ? -.25 * Math.min(1, intro) : r.nextInt(2) * .25);
        while (t < voz - 1) { double hasta = Math.min(voz - (r.nextInt(3) == 0 ? .5 : 0), (seguido ? Math.floor(t) + 12 + r.nextInt(12) : Math.floor(t + .3) + 2 * (1 + r.nextInt(3))) - .2 * r.nextInt(3)); if (hasta <= t) break; v.add(t); v.add(hasta); t = hasta + (seguido ? .2 : .25 + .25 * r.nextInt(5)); if (r.nextInt(7) == 0) t += 4; }
        double[] w = new double[v.size()]; for (int q = 0; q < w.length; q++) w[q] = Math.max(0, v.get(q));
        NovaRemix.Song s = hace("s" + num, bpm, tono, junta(e.toArray(new float[0][])), w); s.aire = r.nextInt(6); return s;
    }
    static void muchas(boolean stems, int semilla) {
        Random r = new Random(41 + semilla); int pasos = 0, corta = 0, medias = 0, dos = 0, hueco = 0, mudas = 0; double peorDos = 0, suena = 0, menos = 1; Map<String, Integer> tipos = new TreeMap<>(); int raros = 0, seguidos = 0; String ej = "";
        for (int v = 0; v < 400; v++) {
            int n = 2 + r.nextInt(4); double base = 80 + r.nextDouble() * 50; NovaRemix.Song[] l = new NovaRemix.Song[n]; for (int i = 0; i < n; i++) l[i] = una(r, i, base * (1 + (r.nextDouble() - .5) * (v % 3 == 0 ? .6 : .12)), r.nextInt(3) == 0 ? r.nextInt(24) : 0);
            NovaRemix.Plan p = plan(v % 4 == 0 ? 0 : v, stems, l); NovaRemix.Renderer x = NovaQC.mide(p); String antes = "";
            for (int i = 0; i + 1 < n; i++) {
                Paso q = mide(p, x, i); pasos++; String t = NovaDj.nombre(p, i); tipos.merge(t, 1, Integer::sum);
                if (q.corta > .5) corta++; if (q.medias > .5) medias++; if (q.dos > .6) { dos++; if (ej.isEmpty()) ej = "canciones " + v + ", paso " + i + ": " + di(q); } peorDos = Math.max(peorDos, q.dos); if (q.hueco > 10) hueco++; if (q.muda > 4) mudas++;
                suena += q.suenaA; menos = Math.min(menos, q.suenaA);
                if (!t.equals("fundido") && !t.equals("eco") && !t.equals("golpe") && t.equals(antes)) seguidos++; antes = t;
            }
        }
        String con = stems ? " (con las voces separadas)" : "";
        mira("muchas" + con + ": casi nunca se corta a quien canta", corta < pasos * .06, corta + " de " + pasos);
        mira("muchas" + con + ": casi nunca entra a media frase", medias < pasos * .06, medias + " de " + pasos);
        mira("muchas" + con + ": nunca cantan las dos a la vez", dos == 0, dos + " de " + pasos + ", como mucho " + n(peorDos) + " s " + ej);
        if (stems) mira("muchas" + con + ": a la nueva casi nunca se le quita un trozo cantado", mudas < pasos * .03, mudas + " de " + pasos);
        mira("muchas" + con + ": sin huecos", hueco < pasos * .05, hueco + " de " + pasos);
        mira("muchas" + con + ": suenan casi enteras", suena / pasos > .72 && menos > .3, "de media el " + Math.round(100 * suena / pasos) + " %, la que menos el " + Math.round(100 * menos) + " %");
        mira("muchas" + con + ": hay de todo, y ningún truco dos veces seguidas", tipos.size() >= 6 && seguidos == 0, tipos.toString());
    }

    // ---------------------------------------------------------------- lo que suena
    /** Una nota que no para, a 44 100, para oír lo que hace el motor con ella. */
    static class Nota implements NovaAudioEngine.Decoder {
        final double hz, dur; long p; Nota(double hz, double dur) { this.hz = hz; this.dur = dur; }
        public int sampleRate() { return 44100; } public int channels() { return 2; } public long durationUs() { return (long) (dur * 1e6); }
        public int read(float[] d, int m) { long n = (long) (dur * 44100); if (p >= n) return -1; int k = (int) Math.min(m, n - p); for (int i = 0; i < k; i++) d[2 * i] = d[2 * i + 1] = (float) (0.3 * Math.sin(2 * Math.PI * hz * (p + i) / 44100)); p += k; return k; }
        public void seekUs(long us) { p = us * 44100 / 1000000; } public void close() { }
    }
    /** Lo fuerte (dB) que suena de t0 a t1 en x (estéreo). */
    static double suena(float[] x, double t0, double t1) { double e = 0; int a = (int) (t0 * NovaRemix.SR) * 2, b = Math.min(x.length, (int) (t1 * NovaRemix.SR) * 2); for (int i = a; i < b; i++) e += x[i] * x[i]; return 10 * Math.log10(e / Math.max(1, b - a) + 1e-12); }
    /** La unión u de dos canciones de 16 compases (a 600 y a 900 Hz), con su sonido de verdad; en m[0], cuándo manda la segunda. */
    static float[] sonido(NovaDj.Union u, double[] m) throws Exception {
        NovaRemix.Song a = hace("600", 120, 0, igual(16, 0)), b = hace("900", 120, 0, igual(16, 0)); NovaRemix.Plan p = plan(0, false, a, b); p.union[0] = u; p.order.get(0).len = u.sale; p.order.get(1).body = u.entra; p.order.get(1).len = 16 - u.entra;
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, id -> new Nota(Double.parseDouble(id), 32), new NovaRemix.Voices()); r.crudo = true; m[0] = r.tramos().manda[1]; float[] x = new float[(int) (r.total + NovaRemix.SR) * 2], q = new float[8192]; int n = 0;
        while (true) { int k = r.read(q, 4096); if (k < 0) break; System.arraycopy(q, 0, x, n * 2, k * 2); n += k; } r.close(); return Arrays.copyOf(x, n * 2);
    }
    static NovaDj.Union pon(int truco, int calla, int dura) { NovaDj.Union u = new NovaDj.Union(); u.truco = truco; u.sale = 12; u.calla = calla; u.dura = dura; return u; }
    static void suenan() throws Exception {
        // (120 pulsaciones: un golpe, medio segundo; la que se va acaba su palabra dos golpes antes de que entre la otra)
        double[] m = new double[1]; float[] x = sonido(pon(NovaDj.ECO, 8, 0), m); double antes = suena(x, 15, 20), hueco = 9e9; for (double t = m[0] - 0.95; t < m[0] - 0.1; t += 0.1) hueco = Math.min(hueco, suena(x, t, t + 0.25));
        mira("si la nueva tarda en entrar, el eco llena la espera", hueco > antes - 13, n(hueco - antes) + " dB frente a la canción"); mira("y la nueva entra en su sitio, entera", Math.abs(suena(x, m[0] + 0.5, m[0] + 2) - antes) < 2.5, n(suena(x, m[0] + 0.5, m[0] + 2) - antes));
        x = sonido(pon(NovaDj.ECO, 0, 0), m); mira("si entra enseguida, el eco no la tapa", Math.abs(suena(x, m[0] + 0.3, m[0] + 2) - antes) < 2.5, n(suena(x, m[0] + 0.3, m[0] + 2) - antes));
        String mal = ""; for (int[] c : new int[][] { { NovaDj.GOLPE, 0, 0 }, { NovaDj.FRENO, 0, 4 }, { NovaDj.REBOBINA, 0, 8 }, { NovaDj.RODILLO, 0, 16 }, { NovaDj.ECO, 4, 0 } }) { x = sonido(pon(c[0], c[1], c[2]), m); double d = suena(x, m[0] + 0.5, m[0] + 2) - antes, pico = 0; for (float v : x) pico = Math.max(pico, Math.abs(v)); if (Math.abs(d) > 2.5 || pico > 0.95) mal += NovaDj.NOMBRE[c[0]] + " " + n(d) + " dB, pico " + n(pico) + " · "; }
        // (parar el disco o echarlo atrás y quedarse callados un rato no es un truco: es un hueco)
        String lar = ""; for (int t : new int[] { NovaDj.GOLPE, NovaDj.FRENO, NovaDj.REBOBINA }) for (int k = 0; k < 40; k++) { NovaRemix.Song a = hace("a" + k, 92, 0, igual(40, 0), 8, 39.0 + k * 0.025), b = hace("b", 131, 0, junta(igual(1, -25), igual(39, 0)), 0.6, 30); NovaDj.Caso c = new NovaDj.Caso(); c.lejos = 0.35; NovaDj.Union u = NovaDj.todas(new NovaDj.Mapa(a), new NovaDj.Mapa(b), c, NovaDj.URBANO, null)[t]; if (u.coste < 1e8 && u.calla > 4) { lar = NovaDj.NOMBRE[t] + " espera " + u.calla + " cuartos de golpe"; break; } }
        mira("los trucos de golpe no dejan más de un golpe en silencio", lar.isEmpty(), lar);
        mira("con cada truco, la nueva entra igual de fuerte y sin pasarse", mal.isEmpty(), mal);
    }

    /** Cada música, lo suyo. */
    static void aires() {
        String[] nom = { "nada", "urbano", "electrónico", "latino", "pop", "calma" }; List<Map<String, Integer>> l = new ArrayList<>();
        for (int a = 0; a < 6; a++) {
            Random r = new Random(5); Map<String, Integer> t = new TreeMap<>();
            for (int v = 0; v < 150; v++) { double b = 90 + r.nextInt(30); NovaRemix.Song x = una(r, 0, b, 0), y = una(r, 1, b * (1 + r.nextDouble() * .4), r.nextInt(24)); x.aire = a; y.aire = a; NovaRemix.Plan p = plan(v + 1, false, x, y); t.merge(NovaDj.nombre(p, 0), 1, Integer::sum); }
            l.add(t); System.out.println("      " + nom[a] + " " + t);
        }
        mira("en lo tranquilo, ni frenazos ni discos hacia atrás", !l.get(5).containsKey("freno") && !l.get(5).containsKey("rebobina") && !l.get(5).containsKey("rodillo") && !l.get(5).containsKey("cortes"), "" + l.get(5));
        mira("en lo urbano, el disco hacia atrás y el freno; en lo electrónico, el filtro y el rodillo", l.get(1).getOrDefault("rebobina", 0) + l.get(1).getOrDefault("freno", 0) > 1.5 * (l.get(2).getOrDefault("rebobina", 0) + l.get(2).getOrDefault("freno", 0))
            && l.get(2).getOrDefault("filtro", 0) + l.get(2).getOrDefault("rodillo", 0) > 1.5 * (l.get(1).getOrDefault("filtro", 0) + l.get(1).getOrDefault("rodillo", 0)), "");
    }

    public static void main(String[] a) throws Exception {
        sueltas(); estribillo(); suenan(); muchas(false, 0); muchas(true, 1); aires();
        // la misma semilla, la misma mezcla; otra, otra
        Random r = new Random(9); NovaRemix.Song[] l = new NovaRemix.Song[5]; for (int i = 0; i < 5; i++) l[i] = una(r, i, 100 + i, 0); Set<String> vistas = new HashSet<>();
        for (int v = 0; v < 8; v++) { String x = firma(plan(v, false, l)); if (!x.equals(firma(plan(v, false, l)))) mal++; vistas.add(x); }
        mira("la misma semilla da la misma mezcla, y otra da otra", vistas.size() >= 5, vistas.size() + " de 8");
        long t0 = System.nanoTime(); for (int v = 0; v < 20; v++) plan(v, false, l); mira("se piensa en nada", (System.nanoTime() - t0) / 20e6 < 60, n((System.nanoTime() - t0) / 20e6) + " ms");
        System.out.println(mal == 0 ? "TODO BIEN (" + bien + ")" : mal + " MAL de " + (bien + mal)); if (mal > 0) System.exit(1);
    }
    static String firma(NovaRemix.Plan p) { StringBuilder b = new StringBuilder(); for (int i = 0; i + 1 < p.order.size(); i++) b.append(NovaDj.nombre(p, i)).append(p.xBars[i]).append('@').append(p.order.get(i).body + p.order.get(i).len).append('>').append(p.order.get(i + 1).body).append(' '); return b.toString(); }
}
