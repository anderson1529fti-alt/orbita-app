import java.io.File;
import java.util.*;

/**
 * 9.0 beta 4 · Las partes de una canción (NovaPartes): qué es estrofa y qué estribillo, mirando por separado lo que golpea, lo que suena grave,
 * el resto y la voz. Las canciones son inventadas y todas suenan igual de fuerte de principio a fin, como el reguetón y el pop de ahora: mirando
 * solo lo fuerte que suenan no se distingue nada. Y con las partes sabidas, que ningún trozo del remix corte un estribillo por la mitad.
 * Uso: pruebas/mezcla/partes.sh
 */
public class PruebaPartes {
    static final int SR = 11025; static final double BPM = 96, COMPAS = 240 / BPM;
    static int bien, mal;
    static void mira(String que, boolean ok, String como) { if (ok) bien++; else mal++; System.out.println((ok ? "BIEN  " : "MAL   ") + que + (como.isEmpty() ? "" : "  " + como)); }

    // ---------------------------------------------------------------- canciones inventadas
    /**
     * Cada letra, una parte: i, f = solo el colchón, sin nadie cantando; a, b, c = estrofa (golpes, bajo, colchón y voz); E = estribillo, que suena
     * exactamente igual que una estrofa; G = estribillo que empieza sin golpes ni bajo y le entran a la mitad; k = con golpes y sin bajo, cantando;
     * x, p = cantando sin golpes ni bajo; d = golpes y bajo, sin nadie. El número, sus compases.
     */
    static final class Hecha { NovaRemix.Song s; String esperado; int nb; long ms; }
    static float[] audio(String partes, double[][] ac) {
        int nb = 0; for (String p : partes.split(" ")) nb += Integer.parseInt(p.substring(1));
        int len = (int) Math.round(COMPAS * SR); float[] x = new float[nb * len + SR]; Random az = new Random(4); int k0 = 0; double fase = 0, nota = 230;
        for (String p : partes.split(" ")) {
            char q = p.charAt(0); int n = Integer.parseInt(p.substring(1));
            for (int b = 0; b < n; b++, k0++) {
                boolean medio = q == 'G' && b < n / 2, golpes = "abcEkdG".indexOf(q) >= 0 && !medio, bajo = "abcEdG".indexOf(q) >= 0 && !medio, voz = "abcEGkxp".indexOf(q) >= 0; double[] c = ac[k0 % ac.length]; float[] y = new float[len]; double e = 0, g = COMPAS / 4;
                for (int i = 0; i < len; i++) {
                    double t = i / (double) SR, u = t % g, v = 0; for (double f : c) v += .05 * Math.sin(4 * Math.PI * f * t) + .025 * Math.sin(8 * Math.PI * f * t);
                    if (golpes) { v += .9 * Math.exp(-u * 16) * Math.sin(2 * Math.PI * (50 + 70 * Math.exp(-u * 35)) * u); double h = (t + g / 2) % g; if (h < .05) v += .5 * (az.nextDouble() - .5) * Math.exp(-h * 70); if (((int) (t / g)) % 2 == 1 && u < .12) v += .8 * (az.nextDouble() - .5) * Math.exp(-u * 30); }
                    if (bajo) v += .22 * Math.sin(2 * Math.PI * c[0] / 2 * t) * Math.min(1, u * 60);
                    if (voz) { double f0 = 230 * Math.pow(2, ((int) (t / .31) * 5 + k0 * 3) % 8 / 12.0); nota += (f0 - nota) * .004; fase += nota / SR; for (int z = 1; z < 7; z++) v += .07 / z * Math.sin(2 * Math.PI * fase * z); }
                    y[i] = (float) v; e += v * v;
                }
                // (todos los compases, igual de fuertes)
                double a = .16 / Math.sqrt(e / len + 1e-12); for (int i = 0; i < len; i++) x[k0 * len + i] = (float) (y[i] * a);
            }
        }
        return x;
    }
    static final double[][] AC = { { 110, 131, 165 }, { 87.3, 110, 131 }, { 131, 165, 196 }, { 98, 123.5, 147 } };
    /** La canción, oída por Nova; tarde: cuánto después (o antes) del «uno» entra la voz de cada estribillo, en compases. */
    static Hecha hecha(String id, String partes, double tarde) { return hecha(id, partes, tarde, 9); }
    static Hecha hecha(String id, String partes, double tarde, int tono) {
        Hecha h = new Hecha(); float[] x = audio(partes, AC); long t0 = System.nanoTime(); NovaRemix.Song s = NovaRemix.analyze(id, id, id, x, SR, BPM, 0, tono, .6); h.ms = (System.nanoTime() - t0) / 1000000;
        List<Integer> voz = new ArrayList<>(), coro = new ArrayList<>(); int k = 0;
        for (String p : partes.split(" ")) { char q = p.charAt(0); int n = Integer.parseInt(p.substring(1)); if ("abcEGkxp".indexOf(q) >= 0) { voz.add((int) (10 * k * COMPAS)); voz.add((int) (10 * (k + n) * COMPAS)); } if (q == 'E' || q == 'G') { coro.add((int) Math.max(0, 10 * ((k + tarde) * COMPAS - .5))); coro.add((int) (10 * (k + n - .15) * COMPAS)); } k += n; }
        s.vt = NovaEscucha.deTramos(voz.stream().mapToInt(i -> i).toArray(), s.dur); s.coro = coro.stream().mapToInt(i -> i).toArray(); h.s = s; h.nb = k;
        // (y dónde respira: canta versos de dos compases, y al acabar cada uno coge aire; en los estribillos, corridos lo que entre tarde)
        s.vp = new float[(int) (s.dur / NovaEscucha.Red.CADA) + 1]; k = 0;
        for (String p : partes.split(" ")) { char q = p.charAt(0); int n = Integer.parseInt(p.substring(1)); if ("abcEGkxp".indexOf(q) >= 0) for (int v = 0; v < n; v += 2) { double d = q == 'E' || q == 'G' ? tarde : 0, va = (k + v + d + .02) * COMPAS, vz = (k + Math.min(n, v + 2) + d - .2) * COMPAS; for (int i = 0; i < s.vp.length; i++) { double t = i * NovaEscucha.Red.CADA; if (t >= va && t < vz) s.vp[i] = 1; } } k += n; }
        return h;
    }
    /** Sus partes, para leer (en compases de la canción de verdad). */
    static String dice(NovaRemix.Song s) { int d = (int) Math.round(s.barT[0] / COMPAS); StringBuilder b = new StringBuilder(); int[] sb = s.secBars(); for (int j = 0; j < sb.length; j++) b.append(j > 0 ? " · " : "").append(NovaRemix.Frases.KIND[s.secK[j]]).append(' ').append(j == 0 ? 0 : sb[j] + d); return b.toString(); }

    static void partes() {
        System.out.println("== 1 · qué es cada parte, en canciones que suenan igual de fuertes todo el rato");
        Object[][] l = {
            { "la estrofa y el estribillo, iguales salvo en lo que se canta", "i4 a16 E8 b16 E8 p8 E8 f4", 0.0, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 44 · puente 52 · estribillo 60 · final 68" },
            { "la voz del estribillo entra casi medio compás después del «uno»", "i4 a16 E8 b16 E8 c8 E8 f4", .42, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 44 · estrofa 52 · estribillo 60 · final 68" },
            { "o un poco antes, con la palabra de antes del «uno»", "i4 a16 E8 b16 E8 c8 E8 f4", -.3, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 44 · estrofa 52 · estribillo 60 · final 68" },
            { "el compás de parón de antes del estribillo es de la estrofa", "i4 a15 x1 E8 b15 x1 E8 c7 x1 E8 f4", 0.0, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 44 · estrofa 52 · estribillo 60 · final 68" },
            { "un estribillo al que le entran los golpes a la mitad es uno solo", "i4 a16 G8 b16 G8 f4", 0.0, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 44 · final 52" },
            { "lo que se queda sin bajo justo antes del estribillo es la subida", "i4 a12 k4 E8 b12 k4 E8 d8 E8 f4", 0.0, "intro 0 · estrofa 4 · subida 16 · estribillo 20 · estrofa 28 · subida 40 · estribillo 44 · drop 52 · estribillo 60 · final 68" },
            { "si entre dos estribillos solo hay una parte, es la estrofa aunque no lleve bajo", "i4 k16 E8 k8 E8 k8 E8 f4", 0.0, "intro 0 · estrofa 4 · estribillo 20 · estrofa 28 · estribillo 36 · estrofa 44 · estribillo 52 · final 60" },
        };
        for (Object[] q : l) { Hecha h = hecha("p", (String) q[1], (Double) q[2]); String antes = dice(h.s); NovaPartes.pon(h.s); mira((String) q[0], dice(h.s).equals(q[3]), dice(h.s).equals(q[3]) ? "" : "\n        sale:     " + dice(h.s) + "\n        y es:     " + q[3] + "\n        (antes:   " + antes + ")"); }
        Hecha h = hecha("p", "i4 a16 E8 b16 E8 p8 E8 f4", 0); NovaPartes.pon(h.s); int d = (int) Math.round(h.s.barT[0] / COMPAS); mira("sus frases se cuentan desde el estribillo", ((h.s.phase8 + d) % 8 + 8) % 8 == 4 && ((h.s.phase16 + d) % 16 + 16) % 16 == 4, h.s.phase8 + " y " + h.s.phase16 + " (empieza en el " + d + ")");
        NovaRemix.Song r = h.s.copy(); NovaRemix.retime(r, 2); int[] a = h.s.secBars(), b = r.secBars(); boolean ok = a.length == b.length; for (int j = 0; ok && j < a.length; j++) ok = Math.abs(b[j] - 2 * a[j]) <= 1; mira("con la rejilla al doble, siguen en su sitio", ok, Arrays.toString(a) + " → " + Arrays.toString(b));
    }

    static void bordes(File dir) throws Exception {
        System.out.println("== 2 · lo que no se sabe, lo guardado y lo raro");
        Hecha h = hecha("q", "i4 a16 E8 b16 E8 c8 E8 f4", 0); String antes = dice(h.s);
        NovaRemix.Song s = h.s.copy(); s.coro = null; NovaPartes.pon(s); boolean ig = dice(s).equals(antes); s = h.s.copy(); s.coro = new int[0]; NovaPartes.pon(s); mira("si no se sabe dónde está el estribillo, las partes de siempre", ig && dice(s).equals(antes), dice(s));
        s = h.s.copy(); s.niv = null; NovaPartes.pon(s); mira("y sin sus niveles, también", dice(s).equals(antes), "");
        File f = new File(dir, "q.ana"); h.s.write(f); NovaRemix.Song r = NovaRemix.Song.read(f, "q", "q", "q", 9, .6); boolean g = r != null && r.niv != null && Arrays.equals(r.niv, h.s.niv); if (r != null) { r.coro = h.s.coro; NovaPartes.pon(r); } NovaPartes.pon(h.s); mira("lo guardado da las mismas partes, sin volver a escucharla", g && dice(r).equals(dice(h.s)), r == null ? "no se lee" : "");
        String una = dice(h.s); NovaPartes.pon(h.s); mira("y pedirlo dos veces no cambia nada", dice(h.s).equals(una), "");
        String como = ""; boolean ok = true;
        try {
            for (int[] c : new int[][] { { 0, 1 }, { 5, 3 }, { 1700, 1900, 9000, 9900 }, { 0, 100000 }, { 100, 180, 170, 260 }, { 10, 12, 20, 22 } }) { s = h.s.copy(); s.coro = c; NovaPartes.pon(s); int[] sb = s.secBars(); ok &= sb.length > 0 && sb[0] == 0; for (int j = 1; j < sb.length; j++) ok &= sb[j] > sb[j - 1] && sb[j] < s.bars(); }
            Hecha m = hecha("m", "a2 E2", 0); NovaPartes.pon(m.s); NovaRemix.Song z = NovaRemix.analyze("z", "z", "z", new float[SR * 90], SR, 0, Double.NaN, -1, .5); z.coro = new int[] { 100, 200, 400, 500 }; z.vt = new float[10]; NovaPartes.pon(z); s = h.s.copy(); s.vt = null; NovaPartes.pon(s); ok &= s.secBars().length > 0;
        } catch (RuntimeException e) { ok = false; como = e.toString(); }
        mira("un estribillo fuera de sitio, una canción de cuatro compases o el silencio no lo rompen", ok, como);
        float[] x = audio("i8 a16 E8 b16 E8 c16 E8 b16 E8", AC); NovaPartes.niveles(x, SR, h.s.barT); long t0 = System.nanoTime(); NovaPartes.niveles(x, SR, h.s.barT); double ms = (System.nanoTime() - t0) / 1e6; mira("medir una canción de cuatro minutos no tarda", ms < 1500, String.format(Locale.US, "%.0f ms", ms));
    }

    /** ¿Corta un estribillo por la mitad en el compás k de su rejilla de ahora? No, si ya solo queda el parón de después, el último compás de la canción o su segunda mitad entera (ocho compases). */
    static boolean corta(NovaRemix.Song s, int k) {
        int[] sb = s.secBars(); int j = s.secAt(k); if (j < 0 || !NovaRemix.Frases.fuerte(s.secK[j]) || k <= sb[j]) return false; int m = s.m == 2 ? 2 : 1, z = j + 1 < sb.length ? sb[j + 1] : s.bars(); if (k >= z || j + 1 == sb.length && k >= z - 2 * m) return false;
        if (s.cortes != null) for (double t : s.cortes) if (Math.abs(s.barAt(t) - k) == 0) return false; return !((k - sb[j]) % (8 * m) == 0 && z - k >= 8 * m);
    }
    static void trozos() {
        System.out.println("== 3 · los trozos del remix, por partes enteras");
        String[] l = { "i4 a16 E8 b16 E8 p8 E8 f4", "a14 E12 b13 E12 d6 E12 f3", "i2 k8 a7 x1 E10 b15 x1 E10 k5 E10 f6", "E9 a16 E9 b8 k4 E9 c8 E9 f8", "i8 a8 E16 b8 E16 p4 E16 f8" }; List<NovaRemix.Song> base = new ArrayList<>(); for (int i = 0; i < l.length; i++) { Hecha h = hecha("t" + i, l[i], i % 2 == 0 ? 0 : -.2, new int[] { 0, 7, 21, 0, 16 }[i]); base.add(h.s); }
        int malos = 0, cojos = 0, nada = 0, n = 0; StringBuilder w = new StringBuilder();
        for (NovaRemix.Song b : base) for (int t : new int[] { 8, 12, 16, 24, 32 }) { NovaRemix.Song s = b.copy(); NovaPartes.pon(s); NovaRemix.pick(s, t, false, 8, null); n++; if (corta(s, s.body) || corta(s, s.body + s.len)) { malos++; w.append(" ").append(s.id).append('@').append(t).append(":").append(s.body).append('+').append(s.len); } if (s.len < t * .45 || s.len > t * 1.7) cojos++; boolean e = false; for (int k = s.body; k < s.body + s.len; k++) { int j = s.secAt(k); e |= NovaRemix.Frases.fuerte(s.secK[j]); } if (!e) nada++; }
        mira("ninguno empieza ni acaba a mitad de un estribillo", malos == 0, malos + " de " + n + w);
        mira("… duran más o menos lo que se les pide", cojos == 0, cojos + ""); mira("… y el primero que se elige de cada una lleva su estribillo", nada == 0, nada + "");
        // un remix entero, y otro, y otro
        int planes = 0, vis = 0; malos = 0; int fin = 0, sin = 0; w = new StringBuilder();
        for (int sd = 1; sd <= 24; sd++) for (int m : new int[] { 0, 5, 12 }) { NovaRemix.Opts o = new NovaRemix.Opts(); o.seed = sd * 97; o.style = sd % 4; o.minutos = m; o.stems = sd % 3 == 0; List<NovaRemix.Song> q = new ArrayList<>(); for (int i = 0; i < 2 + sd % 4; i++) q.add(base.get((i + sd) % base.size()).copy()); NovaRemix.Plan p = NovaRemix.plan(q, o); planes++;
            // (cuando dos se contestan, un estribillo se reparte: eso se mira en «el orden de las partes»)
            for (int i = 0; i < p.order.size(); i++) { NovaRemix.Song s = p.order.get(i); vis++; boolean i0 = !(i > 0 && contesta(p, i - 1)) && corta(s, s.body), i1 = !(i < p.trans.length && contesta(p, i)) && corta(s, s.body + s.len); if (i0 || i1) { malos++; if (malos < 6) w.append(" ").append(s.id).append(":").append(s.body).append('+').append(s.len).append(" (").append(NovaRemix.Frases.text(s)).append(")"); } }
            boolean hay = false; for (NovaRemix.Song s : p.order) for (int k = s.body; k < s.body + s.len; k++) hay |= NovaRemix.Frases.fuerte(s.secK[Math.max(0, s.secAt(k))]); if (!hay) sin++; }
        mira("en remixes enteros, tampoco", malos == 0, malos + " de " + vis + " trozos en " + planes + " remixes" + w); mira("… y en todos suena algún estribillo", sin == 0, sin + "");
        // los guardados antes, con las partes que tenían
        NovaRemix.Opts o = new NovaRemix.Opts(); o.fxv = 1; NovaRemix.Song s = base.get(0).copy(); String antes = dice(s); NovaRemix.plan(new ArrayList<>(List.of(s, base.get(1).copy(), base.get(2).copy())), o); mira("un remix guardado antes se rehace con las partes de entonces", dice(s).equals(antes), dice(s));
    }

    // ---------------------------------------------------------------- el orden de las partes
    static boolean fuerte(NovaRemix.Song s, int k) { int j = s.secAt(k); return j >= 0 && NovaRemix.Frases.fuerte(s.secK[j]); }
    /** Si en el compás k empieza una de sus partes, o una frase de ocho compases de ella. */
    static boolean empieza(NovaRemix.Song s, int k) { int[] sb = s.secBars(); int j = s.secAt(k); if (j < 0) return false; for (double t : s.cortes) if (s.barAt(t) == k) return true; return (k - sb[j]) % 8 == 0; }
    static boolean llevaEstribillo(NovaRemix.Song s) { for (int k = s.body; k < s.body + s.len; k++) if (fuerte(s, k)) return true; return false; }
    /** El paso i es un salto a otra parte de la misma canción. */
    static boolean dentro(NovaRemix.Plan p, int i) { return p.trans[i] == NovaRemix.SALTO && p.order.get(i).idx == p.order.get(i + 1).idx; }
    /** El paso i es de dos que se contestan. */
    static boolean contesta(NovaRemix.Plan p, int i) { return p.trans[i] == NovaRemix.SALTO && p.order.get(i).idx != p.order.get(i + 1).idx; }
    static String lee(NovaRemix.Plan p) { StringBuilder b = new StringBuilder(); for (int i = 0; i < p.order.size(); i++) { NovaRemix.Song s = p.order.get(i); b.append(s.id).append('[').append(s.body).append('+').append(s.len).append(']'); if (i < p.trans.length) b.append(p.trans[i] == NovaRemix.SALTO ? " » " : " | "); } return b.toString(); }
    static NovaRemix.Plan remix(List<NovaRemix.Song> base, int[] cuales, double min, int estilo, int perso, long sd, int fxv) {
        NovaRemix.Opts o = new NovaRemix.Opts(); o.seed = sd; o.style = estilo; o.perso = perso; o.minutos = min; o.fxv = fxv; List<NovaRemix.Song> q = new ArrayList<>(); for (int c : cuales) q.add(base.get(c).copy()); return NovaRemix.plan(q, o);
    }
    static void orden() {
        System.out.println("== 4 · el orden de las partes");
        String[] l = { "i4 a16 E8 b16 E8 p8 E8 f4", "a14 E12 b13 E12 d6 E12 f3", "i2 k8 a7 x1 E10 b15 x1 E10 k5 E10 f6", "E9 a16 E9 b8 k4 E9 c8 E9 f8", "i8 a8 E16 b8 E16 p4 E16 f8" }; List<NovaRemix.Song> base = new ArrayList<>(); for (int i = 0; i < l.length; i++) base.add(hecha("t" + i, l[i], i % 2 == 0 ? 0 : -.2, new int[] { 0, 7, 21, 0, 16 }[i]).s);
        int[][] juegos = { { 0, 1 }, { 1, 2, 3 }, { 0, 2, 4 }, { 3, 0, 1, 2 }, { 0, 1, 2, 3, 4 } };
        int planes = 0, con = 0, turnos = 0, saltos = 0, sale = 0, cae = 0, mismo = 0, sin = 0, vez = 0, dura = 0; String w = "", w2 = "", w3 = "";
        int due = 0, dos = 0, muchos = 0, pierde = 0, largo = 0, flojo = 0;
        for (int sd = 0; sd < 12; sd++) for (double m : new double[] { 5, 8, 12 }) for (int st : new int[] { 0, 2, 3 }) for (int[] j : juegos) {
            NovaRemix.Plan p = remix(base, j, m, st, -1, sd * 97, NovaRemix.FXV); planes++; int n = 0;
            for (int i = 0; i < p.order.size(); i++) if (i == 0 || !p.order.get(i).salta) turnos++;
            for (int i = 0; i < p.trans.length; i++) {
                NovaRemix.Song a = p.order.get(i), b = p.order.get(i + 1); if (!dentro(p, i)) continue; n++; saltos++; int e = a.body + a.len;
                if (corta(a, e) || !empieza(a, e)) { sale++; w = lee(p); } if (!empieza(b, b.body)) { cae++; w = lee(p); } if (b.body == e) mismo++; if (!llevaEstribillo(b) || !fuerte(a, e - 1) && !fuerte(b, b.body)) { sin++; w2 = lee(p); } if (b.vez == 0) vez++;
            }
            if (n > 0) con++; double d = NovaRemix.duraPlan(p) / 60; if (Math.abs(d - m) > m * .17) { dura++; w3 = String.format(Locale.US, "%.1f en vez de %.0f con %d canciones", d, m, j.length); }
            // (y cuando dos se contestan)
            int du = 0;
            for (int i = 0; i < p.trans.length; i++) {
                if (p.trans[i] != NovaRemix.SALTO || p.order.get(i).idx == p.order.get(i + 1).idx) continue; int z = i; while (z + 1 < p.trans.length && p.trans[z + 1] == NovaRemix.SALTO && p.order.get(z + 1).idx != p.order.get(z + 2).idx) z++;
                du++; int t = p.order.get(i + 1).len; boolean ok = (z - i + 1) % 2 == 1 && (t == 2 || t == 4) && (z - i + 2) * t == 16; for (int k = i + 1; k <= z; k++) ok &= p.order.get(k).len == t; if (!ok) largo++;
                for (int k = i; k + 2 <= z + 1; k++) { NovaRemix.Song a = p.order.get(k), b = p.order.get(k + 2); if (a.idx != b.idx || b.body != a.body + a.len) pierde++; }
                NovaRemix.Song a = p.order.get(z), b = p.order.get(i + 1); for (int k = 0; k < 8; k++) if (!fuerte(a, a.body + a.len - 8 + k) || !fuerte(b, b.body + k)) { flojo++; break; }
                i = z;
            }
            if (du > 0) due++; if (du == 2) dos++; if (du > (m > 8 ? 2 : 1)) muchos++;
        }
        mira("en casi todos, alguna abre con su estribillo y vuelve atrás, o acaba volviendo a él", con >= planes * .7, con + " de " + planes + " remixes"); mira("… pero no todas las veces: menos de la mitad de los turnos", saltos <= turnos * .5, saltos + " de " + turnos);
        mira("se salta donde acaba una parte y se cae donde empieza otra, o una frase suya", sale == 0 && cae == 0, sale + " y " + cae + " de " + saltos + " " + w); mira("… nunca al sitio en que ya estaba", mismo == 0, mismo + ""); mira("… siempre se sale de un estribillo o se va a uno, y después siempre suena uno", sin == 0, sin + " " + w2);
        mira("la que salta no se vuelve a presentar", vez == 0, vez + ""); mira("y el remix dura lo que se ha pedido", dura <= planes * .02, dura + " de " + planes + " " + w3);
        mira("dos que casan se contestan, estribillo contra estribillo", due >= planes * .5 && flojo == 0, due + " de " + planes + " remixes; fuera del estribillo, " + flojo); mira("… una vez por remix, y dos como mucho en los largos", muchos == 0 && dos > 0, muchos + " con más; " + dos + " con dos"); mira("… por turnos de dos o de cuatro compases, dieciséis en total", largo == 0, largo + ""); mira("… y cada una sigue por donde iba: no se pierde ni un verso", pierde == 0, pierde + "");
        int mal = 0; for (int sd = 0; sd < 6; sd++) for (int[] j : juegos) for (NovaRemix.Plan p : List.of(remix(base, j, 5, NovaRemix.CHILL, -1, sd * 97, NovaRemix.FXV), remix(base, j, 5, 0, NovaRemix.AMBIENT, sd * 97, NovaRemix.FXV), remix(base, j, 5, 0, -1, sd * 97, 1))) for (int t : p.trans) if (t == NovaRemix.SALTO) mal++;
        mira("en los tranquilos no se salta, y en los guardados antes tampoco", mal == 0, mal + "");
        NovaRemix.Opts o = new NovaRemix.Opts(); o.minutos = 5; o.order = new int[] { 2, 0, 1 }; NovaRemix.Plan p = NovaRemix.plan(new ArrayList<>(List.of(base.get(0).copy(), base.get(1).copy(), base.get(2).copy())), o); mal = 0; for (int t : p.trans) if (t == NovaRemix.SALTO) mal++; mira("ni en el orden que pones tú en el Estudio", mal == 0 && p.order.size() == 3, mal + "");
        // (cuándo no se contestan)
        mal = 0; for (int sd = 0; sd < 12; sd++) { NovaRemix.Song a = base.get(0).copy(), b = base.get(1).copy(); a.key = a.keyOut = 0; b.key = b.keyOut = 6; o = new NovaRemix.Opts(); o.minutos = 5; o.seed = sd * 97; o.keyShift = false; p = NovaRemix.plan(new ArrayList<>(List.of(a, b)), o); for (int i = 0; i < p.trans.length; i++) if (p.trans[i] == NovaRemix.SALTO && !dentro(p, i)) mal++; }
        int mudas = 0; for (int sd = 0; sd < 12; sd++) { o = new NovaRemix.Opts(); o.minutos = 5; o.seed = sd * 97; o.stems = true; o.voz = 0; p = NovaRemix.plan(new ArrayList<>(List.of(base.get(0).copy(), base.get(3).copy())), o); for (int i = 0; i < p.trans.length; i++) if (p.trans[i] == NovaRemix.SALTO && !dentro(p, i)) mudas++; }
        mira("si sus tonos chocan, o van sin su voz, no se contestan", mal == 0 && mudas == 0, mal + " y " + mudas);
    }

    // ---------------------------------------------------------------- los huecos entre palabras
    /** Alguien que dice palabras en el centro (de desde a hasta, en segundos, de dos en dos) y una música que no para, a los dos lados y con golpes. */
    static float[][] palabras(double dur, double[] pal, double voz) {
        int n = (int) (dur * SR); float[] l = new float[n], r = new float[n]; Random az = new Random(9); double fase = 0; double[] c = { 220, 261.6, 329.6, 440, 523.3 };
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, a = 0, b = 0, m = 0, v = 0, g = 60 / BPM, u = t % g, h = (t + g / 2) % g; for (int k = 0; k < c.length; k++) { a += .03 * Math.sin(2 * Math.PI * c[k] * t + k); b += .03 * Math.sin(2 * Math.PI * c[k] * 1.004 * t + 2 * k); }
            m += .5 * Math.exp(-u * 16) * Math.sin(2 * Math.PI * (50 + 70 * Math.exp(-u * 35)) * u); if (h < .04) m += .15 * (az.nextDouble() - .5) * Math.exp(-h * 80);
            for (int k = 0; k + 1 < pal.length; k += 2) if (t >= pal[k] && t < pal[k + 1]) v = Math.min(1, Math.min(t - pal[k], pal[k + 1] - t) / .012);
            fase += (190 + 25 * Math.sin(2 * Math.PI * 1.7 * t)) / SR; double q = 0; for (int z = 1; z < 12; z++) q += Math.sin(2 * Math.PI * fase * z) * (z == 3 || z == 4 ? 1.4 : z > 7 ? .4 : .8); m += voz * v * q; l[i] = (float) (a + m); r[i] = (float) (b + m);
        }
        return new float[][] { l, r };
    }
    static double nivel(byte[] b, double t0, double t1) { double m = 0; int n = 0; for (int i = (int) Math.ceil(t0 / NovaEscucha.BOCA); (i + 1) * NovaEscucha.BOCA <= t1; i++) { m += (b[i] & 255) / 2.0 - 120; n++; } return m / Math.max(1, n); }
    /** Una canción en la que no para de cantar, con esos huecos (el centro de cada uno, en segundos). */
    static NovaRemix.Song sinParar(String id, double... huecos) {
        NovaRemix.Song s = hecha(id, "a8 E8 b8 E8 f4", 0).s; s.vp = new float[s.vp.length]; Arrays.fill(s.vp, .97f); s.boca = new byte[(int) (s.dur / NovaEscucha.BOCA)]; Arrays.fill(s.boca, (byte) (2 * (120 - 18)));
        for (double h : huecos) for (int i = 0; i < s.boca.length; i++) if (Math.abs((i + .5) * NovaEscucha.BOCA - h) < .06) s.boca[i] = (byte) (2 * (120 - 40)); return s;
    }
    static void huecos(File dir) throws Exception {
        System.out.println("== 5 · los huecos entre palabras");
        List<Double> p = new ArrayList<>(); Random az = new Random(3); for (double t = .5; t < 19; ) { double d = .18 + .3 * az.nextDouble(); p.add(t); p.add(t + d); t += d + .09 + .12 * az.nextDouble(); } double[] pal = new double[p.size()]; for (int i = 0; i < pal.length; i++) pal[i] = p.get(i);
        for (int q = 0; q < 2; q++) {
            float[][] x = palabras(20, pal, q == 0 ? .05 : .08); byte[] b = NovaEscucha.boca(x[0], q == 0 ? x[1] : null, SR); int ve = 0, n = 0; double peor = 99; for (int i = 0; i + 3 < pal.length; i += 2) { double h = nivel(b, pal[i + 1] + .012, pal[i + 2] - .012), w = Math.min(nivel(b, pal[i] + .03, pal[i + 1] - .03), nivel(b, pal[i + 2] + .03, pal[i + 3] - .03)); n++; if (w - h > (q == 0 ? 8 : 5)) ve++; peor = Math.min(peor, w - h); }
            mira(q == 0 ? "se ven, aunque la música no pare" : "… y en las que suenan igual por los dos lados", ve >= n * .95, ve + " de " + n + String.format(Locale.US, "; el que menos, %.1f dB", peor));
        }
        NovaRemix.Song a = sinParar("a", 1), s; File f = new File(dir, "h.ana"); a.write(f); NovaRemix.Song r = NovaRemix.Song.read(f, "a", "a", "a", 9, .6); mira("se guardan con lo demás", r != null && Arrays.equals(r.boca, a.boca) && a.copy().boca == a.boca && a.planned().boca == a.boca, "");
        // un salto del compás 16 al 8, en una que no para de cantar
        final double c = COMPAS, q = c / 16; Object[][] l = {
            { "se corta en el hueco de antes del «uno», si está en las dos", new double[] { 16 * c - 2.5 * q, 8 * c - 2.5 * q }, -3.0, -2.0, true },
            { "… en el de justo después, si ahí acaba la palabra", new double[] { 16 * c + q, 8 * c + q }, .5, 1.5, true },
            { "… en el «uno», si caben los dos", new double[] { 16 * c, 8 * c, 16 * c - 4 * q, 8 * c - 4 * q }, -.4, .4, true },
            { "… en el más cercano que esté en las dos", new double[] { 16 * c - 2 * q, 8 * c - 5 * q, 16 * c - 5 * q }, -5.5, -4.5, true },
            { "y si no hay ninguno, se sabe", new double[] { }, -16.0, 4.0, false },
        };
        Object[][] an = { { "si el estribillo empieza con una palabra de antes del «uno», se sabe dónde empieza ella", new double[] { 8 * c - 3 * q }, -3.5, -2.5 }, { "… si en el «uno» no hay nadie a media palabra, nada", new double[] { 8 * c, 8 * c - 3 * q }, 0.0, 0.0 }, { "… y si empieza mucho antes, tampoco", new double[] { 8 * c - 11 * q }, 0.0, 0.0 } };
        for (Object[] o : an) { s = sinParar("n", (double[]) o[1]); double g = NovaDj.antes(new NovaDj.Mapa(s), 8); mira((String) o[0], g >= (Double) o[2] && g <= (Double) o[3], String.format(Locale.US, "%.2f cuartos", g)); }
        for (Object[] o : l) { s = sinParar("s", (double[]) o[1]); NovaDj.Mapa m = new NovaDj.Mapa(s); double k0 = s.barAt(0); double[] g = NovaDj.salto(m, 16, m, 8, true); boolean ok = g[0] >= (Double) o[2] && g[0] <= (Double) o[3] && (Boolean) o[4] == g[1] < 1.3; mira((String) o[0], ok, String.format(Locale.US, "%.2f cuartos, cuesta %.2f", g[0], g[1])); }
    }

    public static void main(String[] a) throws Exception {
        String q = a.length > 1 ? a[1] : ""; if (q.isEmpty() || q.equals("partes")) partes(); if (q.isEmpty() || q.equals("bordes")) bordes(new File(a[0])); if (q.isEmpty() || q.equals("trozos")) trozos(); if (q.isEmpty() || q.equals("orden")) orden(); if (q.isEmpty() || q.equals("huecos")) huecos(new File(a[0]));
        System.out.println(mal == 0 ? "\nTODO BIEN: " + bien : "\nMAL: " + mal + " de " + (bien + mal)); System.exit(mal == 0 ? 0 : 1);
    }
}
