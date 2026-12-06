import java.io.File;
import java.util.*;

/**
 * 8.0 fase 3 · Prueba en el ordenador de las partes y las frases (NovaRemix.Frases): canciones de prueba hechas aquí, con
 * sus partes conocidas (pop: intro, estrofa, estribillo, puente y final; electrónica: intro, estrofa, subida, drop, parón y
 * final; reguetón: empieza por el coro), y se mira que Nova encuentre dónde empieza cada parte, cómo se llama, dónde
 * empiezan sus frases, que elija su trozo empezando en el estribillo (o el drop) y acabando donde acaba una parte, y que
 * el análisis se guarde y se lea igual.
 */
public class PruebaFrases {
    static final int SR = 11025;
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }

    // ---------------------------------------------------------------- una canción de prueba (a 11 025 Hz, un canal)
    static final class Song {
        final String id; final double bpm, off; final float[] x; final int[] starts; final String[] kinds; final int bars;
        final Random rnd;
        Song(String id, double bpm, double off, String[] kinds, int[] lens, long seed, Part part) {
            this.id = id; this.bpm = bpm; this.off = off; this.kinds = kinds; rnd = new Random(seed);
            int nb = 0; starts = new int[lens.length]; for (int i = 0; i < lens.length; i++) { starts[i] = nb; nb += lens[i]; }
            bars = nb;
            double beat = 60 / bpm;
            x = new float[(int) ((off + nb * 4 * beat + 2) * SR)];
            for (int i = 0; i < lens.length; i++) for (int b = 0; b < lens[i]; b++) part.bar(this, kinds[i], b, lens[i], off + (starts[i] + b) * 4 * beat, beat);
            float pk = 0; for (float v : x) pk = Math.max(pk, Math.abs(v));
            if (pk > 0.95f) for (int i = 0; i < x.length; i++) x[i] *= 0.95f / pk;
        }
        double barSec() { return 4 * 60 / bpm; }
        // instrumentos
        void tone(double t, double d, double f, double a) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < x.length; i++) { double tt = i / (double) SR, env = Math.min(1, tt / 0.02) * Math.min(1, (d - tt) / 0.08); x[s + i] += (float) (a * env * Math.sin(2 * Math.PI * f * tt)); }
        }
        void saw(double t, double d, double f, double a) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < x.length; i++) { double tt = i / (double) SR, env = Math.min(1, tt / 0.01) * Math.min(1, (d - tt) / 0.05), ph = (f * tt) % 1; x[s + i] += (float) (a * env * (2 * ph - 1)); }
        }
        void kick(double t, double a) {
            int s = (int) Math.round(t * SR), n = (int) (0.3 * SR);
            for (int i = 0; i < n && s + i < x.length; i++) { double tt = i / (double) SR, ph = 2 * Math.PI * (48 * tt + 90 * 0.04 * (1 - Math.exp(-tt / 0.04))); x[s + i] += (float) (a * Math.sin(ph) * Math.exp(-tt / 0.12) * Math.min(1, tt / 0.001)); }
        }
        void noise(double t, double d, double a, double decay, double hpk) {
            int s = (int) (t * SR), n = (int) (d * SR); double hp = 0, prev = 0;
            for (int i = 0; i < n && s + i < x.length; i++) { double tt = i / (double) SR, v = rnd.nextGaussian() * 0.5; hp = hpk * (hp + v - prev); prev = v; x[s + i] += (float) (a * hp * Math.exp(-tt / decay)); }
        }
        void snare(double t, double a) { noise(t, 0.18, a, 0.06, 0.85); tone(t, 0.1, 190, a * 0.3); }
        void hat(double t, double a) { noise(t, 0.05, a, 0.015, 0.5); }
        static double mtof(int m) { return 440 * Math.pow(2, (m - 69) / 12.0); }
    }
    interface Part { void bar(Song s, String kind, int b, int len, double t0, double beat); }

    // progresiones (grados de la escala menor natural de La: La, Fa, Do, Sol · Fa, Sol, La, La · Re, Mi, Fa, Sol)
    static final int[][] P1 = { { 57, 60, 64 }, { 53, 57, 60 }, { 48, 52, 55 }, { 55, 59, 62 } };
    static final int[][] P2 = { { 53, 57, 60 }, { 55, 59, 62 }, { 57, 60, 64 }, { 52, 56, 59 } };
    static final int[][] P3 = { { 50, 53, 57 }, { 52, 55, 59 }, { 53, 57, 60 }, { 55, 59, 62 } };

    static void pad(Song s, int[] ch, double t0, double d, double a) { for (int n : ch) s.tone(t0, d, Song.mtof(n), a); }

    /** Pop: intro 8 · estrofa 16 · estribillo 16 · estrofa 16 · estribillo 16 · puente 8 · estribillo 16 · final 8. */
    static Song pop() {
        String[] k = { "intro", "estrofa", "estribillo", "estrofa", "estribillo", "puente", "estribillo", "final" };
        int[] l = { 8, 16, 16, 16, 16, 8, 16, 8 };
        return new Song("pop", 118, 0.42, k, l, 11, (s, kind, b, len, t0, beat) -> {
            int[] ch = (kind.equals("estribillo") ? P2 : kind.equals("puente") ? P3 : P1)[b % 4];
            switch (kind) {
                case "intro": case "final":
                    pad(s, ch, t0, 4 * beat, kind.equals("final") ? 0.05 * (1 - b / (double) len) + 0.01 : 0.05);
                    for (int q = 0; q < 4; q++) s.hat(t0 + q * beat + beat / 2, 0.04);
                    break;
                case "estrofa":
                    pad(s, ch, t0, 4 * beat, 0.04);
                    for (int q = 0; q < 4; q++) { s.kick(t0 + q * beat, 0.5); s.tone(t0 + q * beat, beat * 0.45, Song.mtof(ch[0] - 24), 0.14); if (q % 2 == 1) s.hat(t0 + q * beat, 0.05); }
                    break;
                case "estribillo":
                    pad(s, ch, t0, 4 * beat, 0.06);
                    for (int q = 0; q < 4; q++) {
                        s.kick(t0 + q * beat, 0.85); s.tone(t0 + q * beat, beat * 0.45, Song.mtof(ch[0] - 24), 0.22); s.tone(t0 + q * beat + beat / 2, beat * 0.45, Song.mtof(ch[0] - 24), 0.16);
                        if (q % 2 == 1) s.snare(t0 + q * beat, 0.35);
                        s.hat(t0 + q * beat + beat / 2, 0.1); s.saw(t0 + q * beat, beat * 0.9, Song.mtof(ch[(q) % 3] + 12), 0.06);
                    }
                    break;
                case "puente":
                    pad(s, ch, t0, 4 * beat, 0.05);
                    s.kick(t0, 0.3); s.kick(t0 + 2 * beat, 0.3);
                    break;
            }
        });
    }

    /** Electrónica: intro 16 · estrofa 16 · subida 8 · drop 16 · parón 16 · subida 8 · drop 16 · final 16. */
    static Song edm() {
        String[] k = { "intro", "estrofa", "subida", "drop", "puente", "subida", "drop", "final" };
        int[] l = { 16, 16, 8, 16, 16, 8, 16, 16 };
        return new Song("edm", 126, 0.17, k, l, 22, (s, kind, b, len, t0, beat) -> {
            int[] ch = P1[(b / 2) % 4];
            switch (kind) {
                case "intro": case "final":
                    for (int q = 0; q < 4; q++) { s.kick(t0 + q * beat, 0.6); s.hat(t0 + q * beat + beat / 2, 0.08); }
                    break;
                case "estrofa":
                    pad(s, ch, t0, 4 * beat, 0.035);
                    for (int q = 0; q < 4; q++) { s.kick(t0 + q * beat, 0.6); s.hat(t0 + q * beat + beat / 2, 0.08); }
                    break;
                case "subida": {
                    pad(s, ch, t0, 4 * beat, 0.04);
                    // caja que se acelera y ruido que sube (sin bombo)
                    double u = (b + 0.5) / len; int per = u < 0.5 ? 1 : u < 0.75 ? 2 : 4;
                    for (int q = 0; q < 4 * per; q++) s.snare(t0 + q * beat / per, 0.12 + 0.25 * u);
                    s.noise(t0, 4 * beat, 0.05 + 0.25 * u, 99, 0.6);
                    break;
                }
                case "drop":
                    pad(s, ch, t0, 4 * beat, 0.04);
                    for (int q = 0; q < 4; q++) {
                        s.kick(t0 + q * beat, 0.95); s.hat(t0 + q * beat + beat / 2, 0.1);
                        s.saw(t0 + q * beat + beat / 2, beat * 0.45, Song.mtof(ch[0] - 24), 0.3);
                        s.tone(t0 + q * beat + beat / 2, beat * 0.45, Song.mtof(ch[0] - 24), 0.3);
                        s.saw(t0 + q * beat, beat * 0.4, Song.mtof(ch[q % 3] + 12), 0.07);
                    }
                    break;
                case "puente":
                    pad(s, ch, t0, 4 * beat, 0.045);
                    break;
            }
        });
    }

    /** Reguetón: empieza por el coro. Intro 4 · coro 16 · estrofa 16 · coro 16 · estrofa 16 · coro 16 · final 4. */
    static Song reggaeton() {
        String[] k = { "intro", "estribillo", "estrofa", "estribillo", "estrofa", "estribillo", "final" };
        int[] l = { 4, 16, 16, 16, 16, 16, 4 };
        return new Song("reg", 94, 0.6, k, l, 33, (s, kind, b, len, t0, beat) -> {
            int[] ch = (kind.equals("estribillo") ? P2 : P1)[b % 4];
            boolean big = kind.equals("estribillo");
            if (kind.equals("intro") || kind.equals("final")) { pad(s, ch, t0, 4 * beat, 0.05); return; }
            pad(s, ch, t0, 4 * beat, big ? 0.05 : 0.035);
            for (int q = 0; q < 4; q++) {
                double tb = t0 + q * beat;
                s.kick(tb, big ? 0.8 : 0.55);
                s.snare(tb + beat * 0.75, big ? 0.3 : 0.18); if (q % 2 == 1) s.snare(tb + beat * 0.5, big ? 0.3 : 0.18);
                s.tone(tb, beat * 0.6, Song.mtof(ch[0] - 24), big ? 0.22 : 0.14);
                if (big) s.saw(tb + beat / 2, beat * 0.4, Song.mtof(ch[q % 3] + 12), 0.06);
            }
        });
    }

    public static void main(String[] args) throws Exception {
        Song[] songs = { pop(), edm(), reggaeton() };
        File dir = new File(args.length > 0 ? args[0] : System.getProperty("java.io.tmpdir"));
        for (Song t : songs) {
            System.out.println("\n== " + t.id + " (" + t.bars + " compases a " + t.bpm + ")");
            long t0 = System.nanoTime();
            NovaRemix.Song a = NovaRemix.analyze(t.id, "src-" + t.id, t.id, t.x, SR, 0, Double.NaN, 21, 0.6);
            long ms = (System.nanoTime() - t0) / 1000000;
            int[] sb = a.secBars();
            // de compás encontrado a compás de verdad
            double bs = t.barSec();
            int shift = (int) Math.round((a.barT[0] - t.off) / bs);
            StringBuilder got = new StringBuilder(), want = new StringBuilder();
            for (int j = 0; j < sb.length; j++) got.append(NovaRemix.Frases.KIND[a.secK[j]]).append(' ').append(sb[j] + shift).append(j + 1 < sb.length ? " · " : "");
            for (int j = 0; j < t.starts.length; j++) want.append(t.kinds[j]).append(' ').append(t.starts[j]).append(j + 1 < t.starts.length ? " · " : "");
            System.out.println("  encontrado: " + got + "\n  de verdad:  " + want + "\n  frases de 8 desde el compás " + ((a.phase8 + shift) % 8 + 8) % 8 + ", de 16 desde el " + ((a.phase16 + shift) % 16 + 16) % 16 + " · análisis " + ms + " ms");
            // 1 · dónde empieza cada parte (a ±1 compás), y sin partes de más
            int hit = 0, extra = 0;
            for (int j = 1; j < t.starts.length; j++) { boolean f = false; for (int q = 1; q < sb.length; q++) if (Math.abs(sb[q] + shift - t.starts[j]) <= 1) f = true; if (f) hit++; }
            for (int q = 1; q < sb.length; q++) { boolean f = false; for (int j = 1; j < t.starts.length; j++) if (Math.abs(sb[q] + shift - t.starts[j]) <= 1) f = true; if (!f) extra++; }
            int need = t.starts.length - 1;
            check(t.id + ": encuentra dónde empieza cada parte", hit >= need - (need >= 6 ? 1 : 0) && extra <= 1, hit + " de " + need + " (" + extra + " de más)");
            // 2 · cómo se llama cada parte (en el medio de cada parte de verdad)
            int named = 0; StringBuilder bad = new StringBuilder();
            for (int j = 0; j < t.starts.length; j++) {
                int mid = t.starts[j] + (j + 1 < t.starts.length ? t.starts[j + 1] - t.starts[j] : t.bars - t.starts[j]) / 2 - shift;
                int q = a.secAt(mid); String k = q >= 0 ? NovaRemix.Frases.KIND[a.secK[q]] : "?";
                if (k.equals(t.kinds[j])) named++; else bad.append(' ').append(t.kinds[j]).append("→").append(k);
            }
            check(t.id + ": cada parte con su nombre", named >= t.starts.length - 1, named + " de " + t.starts.length + bad);
            // 3 · sus frases empiezan donde empiezan las partes (en el 0, cada 8)
            check(t.id + ": sus frases de 8 empiezan donde de verdad", ((a.phase8 + shift) % 8 + 8) % 8 == t.starts[1] % 8, "");
            // 4 · su trozo: empieza en el estribillo (o el drop) y acaba donde acaba una parte
            NovaRemix.Song c = a.copy();
            NovaRemix.pick(c, 16, false, 8);
            int[] csb = c.secBars();
            int kb = c.secAt(c.body); boolean atStart = false, atEnd = false;
            for (int v : csb) { if (v == c.body) atStart = true; if (v == c.body + c.len) atEnd = true; }
            String kn = kb >= 0 ? NovaRemix.Frases.KIND[c.secK[kb]] : "?";
            check(t.id + ": su trozo empieza donde empieza su " + (t.id.equals("edm") ? "drop" : "estribillo") + " y acaba donde acaba una parte",
                atStart && atEnd && NovaRemix.Frases.fuerte(c.secK[kb]), "desde el compás " + (c.body + shift) + " (" + kn + "), " + c.len + " compases");
            // 5 · guardado y leído, igual (y sin volver a escucharla)
            File f = new File(dir, "ana-" + t.id + ".bin");
            a.write(f);
            NovaRemix.Song r = NovaRemix.Song.read(f, t.id, "src-" + t.id, t.id, 21, 0.6);
            boolean eq = r != null && Arrays.equals(r.beats, a.beats) && Arrays.equals(r.barT, a.barT) && Arrays.equals(r.barE, a.barE) && Arrays.equals(r.secT, a.secT)
                && Arrays.equals(r.secK, a.secK) && r.phase8 == a.phase8 && r.phase16 == a.phase16 && r.down == a.down && r.bpm == a.bpm && r.grid == a.grid;
            NovaRemix.Song other = NovaRemix.Song.read(f, t.id, "otro-archivo", t.id, 21, 0.6);
            check(t.id + ": el análisis se guarda y se lee igual (y no vale para otro archivo)", eq && other == null, (f.length() / 1024) + " KB");
            f.delete();
        }
        // 6 · con la rejilla al doble (como cuando una va a la mitad del ritmo común), las partes siguen en su sitio
        Song t = edm();
        NovaRemix.Song a = NovaRemix.analyze(t.id, t.id, t.id, t.x, SR, 0, Double.NaN, 21, 0.6);
        int[] s1 = a.secBars(); NovaRemix.Song b = a.copy(); NovaRemix.retime(b, 2); int[] s2 = b.secBars();
        boolean dbl = s1.length == s2.length; for (int j = 0; j < s1.length && dbl; j++) if (Math.abs(s2[j] - 2 * s1[j]) > 1) dbl = false;
        check("con la rejilla al doble, las partes siguen en su sitio", dbl, Arrays.toString(s1) + " → " + Arrays.toString(s2));
        // 7 · la partitura dice las partes de lo que suena
        List<NovaRemix.Song> list = new ArrayList<>();
        for (Song q : songs) list.add(NovaRemix.analyze(q.id, q.id, q.id, q.x, SR, 0, Double.NaN, 21, 0.6));
        NovaRemix.Plan p = NovaRemix.plan(list);
        String pt = p.partitura();
        boolean named = pt.contains("\"parte\":\"trozo\"") && (pt.contains("\"n\":\"estribillo\"") || pt.contains("\"n\":\"drop\""));
        check("la partitura lleva las partes de verdad (intro, estrofa, estribillo…)", named, pt.substring(pt.indexOf("\"secciones\""), Math.min(pt.length(), pt.indexOf("\"secciones\"") + 160)));
        // 8 · en el plan, cada una acaba donde acaba una de sus partes (Nova pasa a la siguiente justo ahí)
        int ok = 0; StringBuilder w = new StringBuilder();
        for (int i = 0; i + 1 < p.order.size(); i++) {
            NovaRemix.Song s = p.order.get(i); boolean e = false;
            for (int v : s.secBars()) if (v == s.body + s.len) e = true;
            if (e || ((s.body + s.len - s.phase8) % 8 + 8) % 8 == 0) ok++; else w.append(' ').append(s.id).append(':').append(s.body + s.len);
            System.out.println("  " + s.id + ": trozo " + s.body + "+" + s.len + " · " + NovaRemix.Frases.text(s));
        }
        check("en el remix, cada paso llega justo donde acaba una frase", ok == p.order.size() - 1, ok + " de " + (p.order.size() - 1) + w);
        System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
