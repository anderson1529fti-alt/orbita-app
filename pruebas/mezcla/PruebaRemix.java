// 6.2 beta 4 · Prueba en el ordenador del remix de Nova (sin Android): análisis, plan, mezcla de DJ y voz.
// Uso: pruebas/mezcla/remix.sh [carpeta]   (compila NovaAudioEngine.java y NovaRemix.java sin su paquete y esta prueba;
// deja en la carpeta el remix en WAV para escucharlo)
import java.io.*;
import java.nio.*;
import java.util.*;

public class PruebaRemix {
    static final int SR = 44100;
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }

    // ---------------------------------------------------------------- canciones de prueba (con su forma de canción)
    /** Intro 8 · estrofa 16 · estribillo 16 · estrofa 8 · estribillo 16 · final 8 (compases). */
    static final int[] PARTS = { 8, 16, 16, 8, 16, 8 };
    static final String[] KIND = { "intro", "estrofa", "estribillo", "estrofa", "estribillo", "final" };
    static final class Song {
        final String id; final double bpm, off; final int root; final boolean minor; final float[] st; final int frames;
        Song(String id, double bpm, int root, boolean minor, double off, long seed) {
            this.id = id; this.bpm = bpm; this.root = root; this.minor = minor; this.off = off;
            int bars = 0; for (int p : PARTS) bars += p;
            double beat = 60 / bpm;
            frames = (int) ((off + bars * 4 * beat + 1.5) * SR);
            st = new float[frames * 2];
            Random rnd = new Random(seed);
            int[] scale = minor ? new int[] { 0, 2, 3, 5, 7, 8, 10 } : new int[] { 0, 2, 4, 5, 7, 9, 11 };
            int bar = 0;
            for (int pi = 0; pi < PARTS.length; pi++) {
                String k = KIND[pi];
                for (int b = 0; b < PARTS[pi]; b++, bar++) {
                    double t0 = off + bar * 4 * beat;
                    int chord = (bar % 4 == 0) ? 0 : (bar % 4 == 1) ? 5 : (bar % 4 == 2) ? 3 : 4;
                    int rootN = root + scale[chord % 7] - 12;
                    // un colchón de acordes, siempre
                    addTone(t0, 4 * beat, mtof(root + scale[chord % 7] + 12), 0.035, 0.3, 0.3);
                    addTone(t0, 4 * beat, mtof(root + scale[(chord + 2) % 7] + 12), 0.03, 0.3, 0.3);
                    boolean drums = !k.equals("intro") && !k.equals("final");
                    boolean big = k.equals("estribillo");
                    for (int q = 0; q < 4; q++) {
                        double tb = t0 + q * beat;
                        if (drums) kick(tb, big ? 0.9 : 0.6);
                        if (big && (q == 1 || q == 3)) snare(tb, 0.35, rnd);
                        if (big || k.equals("intro") || k.equals("final")) { hat(tb + beat / 2, big ? 0.12 : 0.05, rnd); if (big) hat(tb, 0.06, rnd); }
                        if (drums) { addTone(tb, beat * 0.45, mtof(rootN), big ? 0.22 : 0.16, 0.005, 0.05); addTone(tb + beat / 2, beat * 0.45, mtof(rootN), big ? 0.18 : 0.12, 0.005, 0.05); }
                        if (big) { int nn = root + 12 + scale[(chord + q * 2) % 7]; addSaw(tb, beat * 0.9, mtof(nn), 0.07); }
                    }
                }
            }
        }
        static double mtof(int m) { return 440 * Math.pow(2, (m - 69) / 12.0); }
        void addTone(double t, double d, double f, double a, double atk, double rel) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, env = Math.min(1, tt / atk) * Math.min(1, (d - tt) / rel);
                float v = (float) (a * env * Math.sin(2 * Math.PI * f * tt));
                st[2 * (s + i)] += v; st[2 * (s + i) + 1] += v;
            }
        }
        void addSaw(double t, double d, double f, double a) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, env = Math.min(1, tt / 0.01) * Math.min(1, (d - tt) / 0.05), ph = (f * tt) % 1;
                float v = (float) (a * env * (2 * ph - 1));
                st[2 * (s + i)] += v * 0.8f; st[2 * (s + i) + 1] += v;
            }
        }
        void kick(double t, double a) {
            int s = (int) Math.round(t * SR), n = (int) (0.3 * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, ph = 2 * Math.PI * (48 * tt + 90 * 0.04 * (1 - Math.exp(-tt / 0.04)));
                float v = (float) (a * Math.sin(ph) * Math.exp(-tt / 0.12) * Math.min(1, tt / 0.001));
                st[2 * (s + i)] += v; st[2 * (s + i) + 1] += v;
            }
        }
        void snare(double t, double a, Random r) {
            int s = (int) (t * SR), n = (int) (0.18 * SR); double hp = 0, prev = 0;
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, x = r.nextGaussian() * 0.5; hp = 0.85 * (hp + x - prev); prev = x;
                float v = (float) (a * (hp + 0.4 * Math.sin(2 * Math.PI * 190 * tt)) * Math.exp(-tt / 0.06));
                st[2 * (s + i)] += v; st[2 * (s + i) + 1] += v;
            }
        }
        void hat(double t, double a, Random r) {
            int s = (int) (t * SR), n = (int) (0.05 * SR); double hp = 0, prev = 0;
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, x = r.nextGaussian() * 0.5; hp = 0.5 * (hp + x - prev); prev = x;
                float v = (float) (a * hp * Math.exp(-tt / 0.015));
                st[2 * (s + i)] += v * 0.9f; st[2 * (s + i) + 1] += v;
            }
        }
        double barAt(int k) { return off + k * 4 * 60 / bpm; }
        /** La canción a 11 025 Hz y un canal (como la descodifica el análisis de la app). */
        float[] mono11() { int n = frames / 4; float[] o = new float[n]; for (int i = 0; i < n; i++) { double a = 0; for (int k = 0; k < 4; k++) a += st[2 * (4 * i + k)] + st[2 * (4 * i + k) + 1]; o[i] = (float) (a / 8); } return o; }
    }
    static final Map<String, Song> SONGS = new LinkedHashMap<>();

    static final class Dec implements NovaAudioEngine.Decoder {
        final Song s; int frame;
        Dec(Song s) { this.s = s; }
        public int sampleRate() { return SR; }
        public int channels() { return 2; }
        public long durationUs() { return (long) (s.frames * 1e6 / SR); }
        public int read(float[] dst, int max) { if (frame >= s.frames) return -1; int n = Math.min(max, s.frames - frame); System.arraycopy(s.st, frame * 2, dst, 0, n * 2); frame += n; return n; }
        public void seekUs(long us) { frame = (int) Math.min(s.frames, Math.round(us / 1e6 * SR)); }
        public void close() { }
    }

    /** Una voz de prueba: un zumbido con formantes de vocal (a 22 050 Hz, como Piper), con silencio a los lados. */
    static float[] fakeVoice(double sec, double f0, long seed) {
        int r = 22050, n = (int) ((sec + 0.4) * r); float[] o = new float[n]; Random rnd = new Random(seed);
        double ph = 0, b1 = 0, b2 = 0, c1 = 0, c2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) r - 0.2;
            if (t < 0 || t > sec) continue;
            double f = f0 * (1 + 0.08 * Math.sin(2 * Math.PI * 3 * t));
            ph += f / r; double saw = 2 * (ph % 1) - 1 + rnd.nextGaussian() * 0.05;
            // dos formantes (resonadores) que se mueven como sílabas
            double syl = 0.5 + 0.5 * Math.sin(2 * Math.PI * 4 * t);
            double fA = 700 + 300 * syl, fB = 1200 + 900 * (1 - syl);
            double rA = 0.97, rB = 0.96;
            double yA = saw + 2 * rA * Math.cos(2 * Math.PI * fA / r) * b1 - rA * rA * b2; b2 = b1; b1 = yA;
            double yB = saw + 2 * rB * Math.cos(2 * Math.PI * fB / r) * c1 - rB * rB * c2; c2 = c1; c1 = yB;
            double env = Math.min(1, t / 0.03) * Math.min(1, (sec - t) / 0.05) * (0.6 + 0.4 * syl);
            o[i] = (float) ((yA * 0.02 + yB * 0.012) * env);
        }
        return o;
    }

    static void writeWav(String path, float[] st, int frames) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + frames * 4).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2)
            .putInt(SR).putInt(SR * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(frames * 4);
        for (int i = 0; i < frames * 2; i++) b.putShort((short) Math.max(-32768, Math.min(32767, Math.round(st[i] * 32767))));
        try (FileOutputStream f = new FileOutputStream(path)) { f.write(b.array()); }
    }

    /** Dónde suenan los golpes graves en un trozo (subidas fuertes de la energía de graves, cada 2 ms). */
    static List<Double> kicks(float[] st, double a, double b) {
        int hop = 88; List<Double> out = new ArrayList<>();
        int fa = (int) (a * SR / hop), fb = (int) (b * SR / hop);
        double lp = 0, prevE = 0; double[] e = new double[fb - fa];
        for (int f = fa; f < fb; f++) { double s = 0; for (int k = 0; k < hop; k++) { int i = f * hop + k; double v = (st[2 * i] + st[2 * i + 1]) / 2; lp += 0.02 * (v - lp); s += lp * lp; } e[f - fa] = s; }
        int last = -1000, W = (int) (1.0 * SR / hop);
        for (int k = 3; k < e.length; k++) {
            double mx = 0; for (int q = Math.max(0, k - W); q < Math.min(e.length, k + W); q++) mx = Math.max(mx, e[q]);
            double rise = e[k] - e[k - 3];
            if (rise > mx * 0.35 && e[k] > e[k - 1] && k - last > 40) { out.add((fa + k - 2) * hop / (double) SR); last = k; }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : ".";
        // cuatro canciones: tres de ritmos que encajan (120, 124, 127) y tonalidades amigas, y una de ritmo muy distinto (96)
        SONGS.put("a", new Song("a", 120, 57, true, 0.37, 1));     // La menor
        SONGS.put("b", new Song("b", 124, 60, false, 0.81, 2));    // Do mayor (relativa de La menor)
        SONGS.put("c", new Song("c", 127, 64, true, 0.15, 3));     // Mi menor (vecina)
        SONGS.put("d", new Song("d", 96, 62, false, 0.5, 4));      // Re mayor, ritmo muy distinto
        double[] energy = { 0.55, 0.7, 0.85, 0.5 };
        int[] keys = { 21, 0, 16, 2 };

        // --- 1 · análisis
        List<NovaRemix.Song> ss = new ArrayList<>();
        int si = 0;
        long t0 = System.currentTimeMillis();
        for (Song s : SONGS.values()) {
            NovaRemix.Song a = NovaRemix.analyze(s.id, s.id, "Canción " + s.id.toUpperCase(), s.mono11(), 11025, 0, Double.NaN, keys[si], energy[si]);
            si++;
            ss.add(a);
            // los golpes frente a los de verdad (desde el primer golpe con batería: compás 8)
            double beat = 60 / s.bpm, err = 0; int n = 0;
            for (double bt : a.beats) {
                double tt = bt - s.off; if (tt < 8 * 4 * beat || tt > 64 * 4 * beat) continue;
                double k = Math.round(tt / beat); err += Math.abs(tt - k * beat); n++;
            }
            err = n > 0 ? err / n * 1000 : 999;
            // el «uno»: cada compás encontrado empieza en un compás de verdad
            double dErr = 0; int dn = 0;
            for (int k = 0; k < a.barT.length; k++) { double tt = a.barT[k] - s.off; if (tt < 8 * 4 * beat || tt > 64 * 4 * beat) continue; double bar = 4 * beat; dErr += Math.abs(tt - Math.round(tt / bar) * bar); dn++; }
            dErr = dn > 0 ? dErr / dn * 1000 : 999;
            check("análisis " + s.id + ": el ritmo", Math.abs(a.bpm - s.bpm) < 0.4, String.format(Locale.US, "%.2f (es %.0f) · de fiar %s (%.1f)", a.bpm, s.bpm, a.grid, a.conf));
            check("análisis " + s.id + ": los golpes caen donde suenan", err < 8, String.format(Locale.US, "error medio %.1f ms en %d golpes", err, n));
            check("análisis " + s.id + ": los compases empiezan en el «uno»", dErr < 15, String.format(Locale.US, "error medio %.1f ms", dErr));
        }
        System.out.println("  (análisis: " + (System.currentTimeMillis() - t0) + " ms)");

        // --- 2 · el plan
        NovaRemix.Plan p = NovaRemix.plan(ss);
        System.out.println("  plan: " + p.info());
        for (String w : p.warn) System.out.println("  aviso: " + w);
        check("plan: el ritmo común es el de las que encajan", p.T > 119 && p.T < 128, String.format(Locale.US, "%.1f", p.T));
        NovaRemix.Song dd = null; for (NovaRemix.Song s : p.order) if (s.id.equals("d")) dd = s;
        check("plan: la de ritmo muy distinto va a su ritmo y con aviso", dd != null && !dd.fit && p.warn.size() == 1, "");
        boolean ecoOk = true;
        for (int i = 0; i < p.trans.length; i++) { boolean touchesD = p.order.get(i).id.equals("d") || p.order.get(i + 1).id.equals("d"); if (touchesD != (p.trans[i] == NovaRemix.ECO)) ecoOk = false; }
        check("plan: eco y corte solo donde entra o sale la de ritmo distinto", ecoOk, "");
        boolean anyRoll = false; for (int t : p.trans) if (t == NovaRemix.ROLL) anyRoll = true;
        check("plan: hay al menos un bucle con subidón", anyRoll, "");
        boolean chorus = true; StringBuilder cb = new StringBuilder();
        for (NovaRemix.Song s : p.order) {
            Song g = SONGS.get(s.id);
            double at = s.barT[s.body], beat = 60 / g.bpm;
            // los estribillos empiezan en los compases 24 y 48
            boolean ok = Math.abs(at - g.barAt(24)) < 0.05 || Math.abs(at - g.barAt(48)) < 0.05;
            cb.append(s.id).append(String.format(Locale.US, "@%.2fs(compás %.1f) ", at, (at - g.off) / (4 * beat)));
            if (!ok) chorus = false;
        }
        check("plan: el trozo de cada una empieza en su estribillo", chorus, cb.toString());

        // --- 3 · la voz de DJ
        double beatT = 60 / p.T;
        NovaRemix.Voices vz = new NovaRemix.Voices();
        long tv = System.currentTimeMillis();
        vz.tag = NovaRemix.voiceFx(fakeVoice(1.3, 180, 7), 22050, beatT, true);
        vz.presenta = NovaRemix.voiceFx(fakeVoice(1.1, 175, 8), 22050, beatT, true);
        float[] dj = fakeVoice(0.45, 185, 9);
        vz.dj = NovaRemix.voiceFx(dj, 22050, beatT, false);
        vz.di = NovaRemix.voiceFx(NovaRemix.head(NovaRemix.trim(dj, 22050), 0.45, 22050), 22050, beatT, false);
        vz.drops.add(NovaRemix.voiceFx(fakeVoice(0.9, 190, 10), 22050, beatT, true));
        vz.end = NovaRemix.voiceFx(fakeVoice(2.0, 170, 11), 22050, beatT, true);
        System.out.println("  (voces: " + (System.currentTimeMillis() - tv) + " ms)");
        // más grave: el tono baja unos 3 semitonos (cruces por cero del principio de la voz con efecto frente a la de antes)
        check("voz: con su eco y sin pasarse", vz.tag.frames > vz.tag.dryEnd + SR && peak(vz.tag.st) < 0.9, String.format(Locale.US, "seca %.2f s, con eco %.2f s", vz.tag.dryEnd / (double) SR, vz.tag.frames / (double) SR));

        // --- 4 · la mezcla
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONGS.get(src)), vz);
        long tr = System.currentTimeMillis();
        float[] all = new float[(int) (r.total + SR) * 2]; int n = 0;
        float[] buf = new float[4096 * 2];
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        long ms = System.currentTimeMillis() - tr;
        for (NovaRemix.Deck d : r.decks) System.out.println(String.format(Locale.US, "  plato %s: %.2f→%.2f s (vivo hasta %.2f) · entra en la canción en %.2f s · leídas %d · usadas %.0f · fin %s", d.s.id, d.outStart, d.outEnd, d.aliveEnd, d.inStart, d.produced, d.used, d.eof));
        System.out.println(String.format(Locale.US, "  (mezcla: %.1f s de remix en %d ms, %.0f× más rápido que sonando)", n / (double) SR, ms, n / (double) SR / (ms / 1000.0)));
        check("mezcla: dura lo que dice el plan", n == r.total, n + " de " + r.total);
        float pk = peak(Arrays.copyOf(all, n * 2));
        boolean nan = false; for (int i = 0; i < n * 2; i++) if (Float.isNaN(all[i])) nan = true;
        check("mezcla: sin pasarse de volumen (-1 dB)", !nan && pk <= 0.892f, String.format(Locale.US, "pico %.3f", pk));
        // los golpes de las que van al ritmo común caen en su rejilla (también donde suenan dos a la vez)
        NovaRemix.Deck d0 = null;
        StringBuilder gb = new StringBuilder(); boolean gridOk = true;
        for (NovaRemix.Deck d : r.decks) {
            if (!d.s.fit) continue;
            // (donde suena esta y, en los fundidos, también la otra: los golpes de las dos tienen que caer juntos)
            double a = d.outBar(d.s.body), b = d.outBar(d.s.body + d.s.len - 2);
            List<Double> ks = kicks(all, a, b);
            double beat = d.beatSec, e = 0; int c = 0, off = 0; StringBuilder ob = new StringBuilder();
            for (double k : ks) { double rel = (k - a) / beat, dv = Math.abs(rel - Math.round(rel)) * beat; if (dv > 0.03) { off++; if (off <= 4) ob.append(String.format(Locale.US, "%.2f(%+.0fms) ", k, (rel - Math.round(rel)) * beat * 1000)); } else { e += dv; c++; } }
            if (off > 0) gb.append("[").append(ob).append("] ");
            gb.append(String.format(Locale.US, "%s: %d golpes, %.1f ms, %d fuera · ", d.s.id, ks.size(), c > 0 ? e / c * 1000 : 0, off));
            if (ks.size() < 8 || off > ks.size() / 10 || (c > 0 && e / c > 0.012)) gridOk = false;
        }
        check("mezcla: los golpes caen a su ritmo, sin descuadrarse", gridOk, gb.toString());
        // la voz suena al principio (antes de que entre el estribillo) y la música baja mientras
        NovaRemix.Voice tag = null; for (NovaRemix.Voice v : r.voices) if (v.c == vz.tag) tag = v;
        double vAt = tag != null ? tag.at / (double) SR : -1;
        check("voz: «DJ Nova Remix» acaba justo antes de que entre el primer estribillo", tag != null && Math.abs((tag.at + tag.c.dryEnd) / (double) SR - r.decks.get(0).outBar(p.order.get(0).body)) < 0.3,
            String.format(Locale.US, "empieza en %.2f s, entra el estribillo en %.2f s · %d voces", vAt, r.decks.get(0).outBar(p.order.get(0).body), r.voices.size()));
        System.out.println("  " + r.log);
        writeWav(dir + "/remix-prueba.wav", all, n);
        for (Song s : SONGS.values()) writeWav(dir + "/cancion-" + s.id + ".wav", s.st, s.frames);
        System.out.println("  guardado: " + dir + "/remix-prueba.wav");
        System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static float peak(float[] x) { float m = 0; for (float v : x) m = Math.max(m, Math.abs(v)); return m; }
}
