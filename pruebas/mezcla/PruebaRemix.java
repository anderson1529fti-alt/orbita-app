import java.io.File;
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

    /**
     * Dónde suenan los golpes graves en un trozo (subidas fuertes de la energía de graves, cada 2 ms). Cuenta lo que sube por encima de lo
     * que sonaba en los 30 ms de antes: las ondas de la cola de un golpe largo, cada vez más bajas, no son otro golpe.
     */
    static List<Double> kicks(float[] st, double a, double b) {
        int hop = 88; List<Double> out = new ArrayList<>();
        int fa = (int) (a * SR / hop), fb = (int) (b * SR / hop);
        double lp = 0, prevE = 0; double[] e = new double[fb - fa];
        for (int f = fa; f < fb; f++) { double s = 0; for (int k = 0; k < hop; k++) { int i = f * hop + k; double v = (st[2 * i] + st[2 * i + 1]) / 2; lp += 0.02 * (v - lp); s += lp * lp; } e[f - fa] = s; }
        int last = -1000, W = (int) (1.0 * SR / hop);
        for (int k = 3; k < e.length; k++) {
            double mx = 0; for (int q = Math.max(0, k - W); q < Math.min(e.length, k + W); q++) mx = Math.max(mx, e[q]);
            double antes = 0; for (int q = Math.max(0, k - 15); q <= k - 3; q++) antes = Math.max(antes, e[q]);
            if (e[k] - antes > mx * 0.35 && e[k] > e[k - 1] && k - last > 40) { out.add((fa + k - 2) * hop / (double) SR); last = k; }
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
        List<NovaRemix.Song> ss = new ArrayList<>(), pristine = new ArrayList<>();
        int si = 0;
        long t0 = System.currentTimeMillis();
        for (Song s : SONGS.values()) {
            NovaRemix.Song a = NovaRemix.analyze(s.id, s.id, "Canción " + s.id.toUpperCase(), s.mono11(), 11025, 0, Double.NaN, keys[si], energy[si]);
            si++;
            pristine.add(a.copy());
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
        // (para probar deprisa solo la banda de la 8.2 beta 2: SOLO=banda)
        if ("banda".equals(System.getenv("SOLO"))) { banda82(pristine, dir); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        // (y solo Nova QC de la 8.2 beta 3: SOLO=qc)
        if ("qc".equals(System.getenv("SOLO"))) { qc82(pristine, dir); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        // (y solo las entradas de la 8.2 beta 5: SOLO=entradas)
        if ("entradas".equals(System.getenv("SOLO"))) { entradas83(pristine.subList(0, 3)); estudio83(pristine); recetas83(pristine); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        // (y solo los latinos de la 8.2 beta 6: SOLO=latinos)
        if ("mesa".equals(System.getenv("SOLO"))) { mesa87(pristine); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        if ("menos".equals(System.getenv("SOLO"))) { menosMas83(pristine); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        if ("latinos".equals(System.getenv("SOLO"))) { latinos86(pristine, dir); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }
        // (y solo el productor de la 8.2 beta 4: SOLO=prod)
        if ("prod".equals(System.getenv("SOLO"))) { prod82(pristine, dir); System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails); System.exit(fails == 0 ? 0 : 1); }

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
        all = null;
        remix2(pristine, dir);
        cabina(pristine, dir);
        voces(pristine, dir);
        efectos(pristine, dir);
        fase5(pristine, dir);
        fase6(pristine, dir);
        fase7(pristine, dir);
        nova82(pristine, dir);
        banda82(pristine, dir);
        qc82(pristine, dir);
        System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLOS: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static float peak(float[] x) { float m = 0; for (float v : x) m = Math.max(m, Math.abs(v)); return m; }

    // ---------------------------------------------------------------- 7.0 beta 1 · Remix 2.0
    static List<NovaRemix.Song> copies(List<NovaRemix.Song> src) { List<NovaRemix.Song> o = new ArrayList<>(); for (NovaRemix.Song s : src) o.add(s.copy()); return o; }
    static NovaRemix.Voices voices(double T, int n) {
        double b = 60 / T; NovaRemix.Voices vz = new NovaRemix.Voices();
        vz.tag = NovaRemix.voiceFx(fakeVoice(1.3, 180, 7), 22050, b, true);
        vz.presenta = NovaRemix.voiceFx(fakeVoice(1.1, 175, 8), 22050, b, true);
        float[] dj = fakeVoice(0.45, 185, 9);
        vz.dj = NovaRemix.voiceFx(dj, 22050, b, false);
        vz.di = NovaRemix.voiceFx(NovaRemix.head(NovaRemix.trim(dj, 22050), 0.45, 22050), 22050, b, false);
        vz.drops.add(NovaRemix.voiceFx(fakeVoice(0.9, 190, 10), 22050, b, true));
        vz.end = NovaRemix.voiceFx(fakeVoice(2.0, 170, 11), 22050, b, true);
        vz.names = new NovaRemix.Clip[n];
        for (int i = 0; i < n; i++) vz.names[i] = NovaRemix.voiceFx(fakeVoice(1.0, 200, 20 + i), 22050, b, true);
        return vz;
    }
    /** Hace el remix entero (sin guardarlo): lo que dura, el pico y si hay algo roto. */
    static float[] render(NovaRemix.Plan p, NovaRemix.Voices vz, boolean keep, double[] stats) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONGS.get(src)), vz);
        float[] all = keep ? new float[(int) (r.total + SR) * 2] : null; float[] buf = new float[4096 * 2];
        int n = 0; float pk = 0; boolean nan = false;
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; for (int i = 0; i < k * 2; i++) { float v = buf[i]; if (Float.isNaN(v)) nan = true; pk = Math.max(pk, Math.abs(v)); } if (keep) System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        stats[0] = n / (double) SR; stats[1] = pk; stats[2] = nan ? 1 : 0; stats[3] = n == r.total ? 1 : 0; stats[4] = r.voices.size(); stats[5] = r.son.size(); stats[7] = 0; for (NovaRemix.Son e : r.son) if (!e.s.t.equals("colchon")) stats[7]++;
        // (las voces no se pisan)
        int clash = 0; for (NovaRemix.Voice a : r.voices) for (NovaRemix.Voice b : r.voices) if (a != b && a.at < b.at && b.at < a.at + a.c.dryEnd - SR / 50) clash++;
        stats[6] = clash;
        if (clash > 0) for (NovaRemix.Voice a : r.voices) System.out.println(String.format(Locale.US, "    voz en %.2f s (%.2f s seca)", a.at / (double) SR, a.c.dryEnd / (double) SR));
        return all;
    }

    static void remix2(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== Remix 2.0");
        // --- lo que dura: corta, normal y larga (unos 35, 60 y 90 s de cada una)
        double[] tot = new double[3]; double[] per = { 35, 60, 90 }; StringBuilder db = new StringBuilder(); boolean perOk = true;
        for (int k = 0; k < 3; k++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.perSong = per[k];
            NovaRemix.Plan p = NovaRemix.plan(copies(base), o);
            double sum = 0; for (NovaRemix.Song s : p.order) { double sec = s.len * 4 * 60 / (s.fit ? p.T : s.bpm); sum += sec; if (k == 1 && (sec < 33 || sec > 95)) perOk = false; }
            tot[k] = sum; db.append(String.format(Locale.US, "%.0f s: %.0f s en total · ", per[k], sum));
        }
        check("remix 2.0: lo que dura sube con «corta», «normal» y «larga»", tot[0] < tot[1] && tot[1] < tot[2] && tot[1] > 4 * 45, db.toString());
        check("remix 2.0: con «normal», cada canción dura más o menos un minuto", perOk, "");
        // --- tonos que chocan: una canción sube o baja medio tono (y el ritmo sigue cuadrando)
        List<NovaRemix.Song> ks = copies(base.subList(0, 3));
        ks.get(0).key = 21; ks.get(1).key = 0; ks.get(2).key = 1;   // La menor, Do mayor y Do# mayor (choca con las dos)
        NovaRemix.Plan pk = NovaRemix.plan(ks, new NovaRemix.Opts());
        boolean kOk = true; int shifted = 0; StringBuilder kb = new StringBuilder();
        for (int i = 0; i < pk.order.size(); i++) { NovaRemix.Song s = pk.order.get(i); if (s.shift != 0) shifted++; kb.append(s.id).append(':').append(NovaRemix.keyCode(s.key)).append("→").append(NovaRemix.keyCode(s.keyOut)).append(' '); if (Math.abs(s.shift) > 1) kOk = false; }
        for (int i = 0; i + 1 < pk.order.size(); i++) if (NovaRemix.keyCompat(pk.order.get(i).keyOut, pk.order.get(i + 1).keyOut) < 0.85) kOk = false;
        check("remix 2.0: si dos tonos chocan, una sube o baja medio tono (como mucho) y ya casan", kOk && shifted >= 1, kb.toString());
        double[] st = new double[8];
        float[] all = render(pk, voices(pk.T, pk.order.size()), true, st);
        StringBuilder gb = new StringBuilder(); boolean gridOk = true;
        NovaRemix.Renderer rr = new NovaRemix.Renderer(pk, src -> new Dec(SONGS.get(src)), new NovaRemix.Voices());
        for (NovaRemix.Deck d : rr.decks) {
            double a = d.outBar(d.s.body), b = d.outBar(d.s.body + d.s.len - 2);
            List<Double> kk = kicks(all, a, b); double beat = d.beatSec; int off = 0;
            for (double k : kk) { double rel = (k - a) / beat; if (Math.abs(rel - Math.round(rel)) * beat > 0.03) off++; }
            gb.append(String.format(Locale.US, "%s(%+d): %d golpes, %d fuera · ", d.s.id, d.s.shift, kk.size(), off));
            if (kk.size() < 8 || off > kk.size() / 10) gridOk = false;
        }
        check("remix 2.0: con medio tono cambiado, los golpes siguen cayendo a su ritmo", gridOk && st[3] == 1 && st[2] == 0 && st[1] <= 0.892, gb.toString() + String.format(Locale.US, " pico %.3f", st[1]));
        all = null;
        // --- los estilos: cada uno con sus pasos (y todos suenan bien)
        String[] sn = NovaRemix.SNAME; boolean stOk = true; StringBuilder sb = new StringBuilder();
        java.util.Map<Integer, NovaRemix.Plan> byStyle = new java.util.HashMap<>();
        for (int sty = 0; sty < 4; sty++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.style = sty;
            NovaRemix.Plan p = NovaRemix.plan(copies(base), o); byStyle.put(sty, p);
            float[] wav = render(p, voices(p.T, p.order.size()), true, st);
            writeWav(dir + "/remix-" + sn[sty] + ".wav", wav, (int) Math.round(st[0] * SR)); wav = null;
            System.out.println("  " + sn[sty] + ": " + p.info());
            StringBuilder tb = new StringBuilder(); for (int i = 0; i < p.trans.length; i++) tb.append(NovaRemix.TNAME[p.trans[i]]).append(p.xBars[i]).append(' ');
            sb.append(String.format(Locale.US, "%s: %s(%.0f s, pico %.3f, %d voces, %d sonidos, %d choques) · ", sn[sty], tb, st[0], st[1], (int) st[4], (int) st[5], (int) st[6]));
            if (st[2] != 0 || st[3] != 1 || st[1] > 0.892 || st[6] > 0) stOk = false;
            if (sty == NovaRemix.CHILL ? st[7] > 0 : st[5] < 2) stOk = false;   // (8.0 fase 4: en chill, solo colchones; en lo demás, sus sonidos)
        }
        check("remix 2.0: los cuatro estilos suenan sin pasarse, sin romperse y sin voces pisadas", stOk, sb.toString());
        boolean chillOk = true; for (int t : byStyle.get(NovaRemix.CHILL).trans) if (t == NovaRemix.ROLL || t == NovaRemix.CORTE) chillOk = false;
        boolean regOk = false; for (int t : byStyle.get(NovaRemix.REGUETON).trans) if (t == NovaRemix.CORTE) regOk = true;
        check("remix 2.0: chill sin bucles ni cortes, y reguetón con frenazo", chillOk && regOk, "");
        // --- con 12 canciones: el orden se busca (no se prueban todas), rápido, y sigue el viaje de energía
        List<NovaRemix.Song> many = new ArrayList<>();
        int[] keys12 = { 21, 0, 16, 7, 2, 23, 9, 19, 4, 14, 11, 18 };
        for (int i = 0; i < 12; i++) { NovaRemix.Song s = base.get(i % 3).copy(); NovaRemix.Song c = new NovaRemix.Song(s.id, s.src, "Canción " + (i + 1)); many.add(s); s.energy = (i * 7 % 12) / 11.0; s.key = keys12[i]; }
        long t0 = System.currentTimeMillis();
        NovaRemix.Plan pm = NovaRemix.plan(many, new NovaRemix.Opts());
        long msPlan = System.currentTimeMillis() - t0;
        java.util.Set<NovaRemix.Song> seen = new java.util.HashSet<>(pm.order);
        double sum12 = 0; for (NovaRemix.Song s : pm.order) sum12 += s.len * 4 * 60 / pm.T;
        double eA = 0, eZ = 0; for (int i = 0; i < 4; i++) { eA += pm.order.get(i).energy; eZ += pm.order.get(8 + i).energy; }
        // (lo que cuesta el orden encontrado frente al mejor de 20 000 órdenes al azar)
        NovaRemix.Cost cf = new NovaRemix.Cost(many, new NovaRemix.Opts());
        int[] found = new int[12]; for (int i = 0; i < 12; i++) found[i] = many.indexOf(pm.order.get(i));
        double cFound = cf.of(found), cRand = Double.POSITIVE_INFINITY; Random rr2 = new Random(3);
        int[] o = new int[12]; for (int i = 0; i < 12; i++) o[i] = i;
        for (int k = 0; k < 20000; k++) { for (int i = 11; i > 0; i--) { int j = rr2.nextInt(i + 1); int t = o[i]; o[i] = o[j]; o[j] = t; } cRand = Math.min(cRand, cf.of(o)); }
        StringBuilder eb = new StringBuilder(); for (NovaRemix.Song s : pm.order) eb.append(String.format(Locale.US, "%.2f/%s ", s.energy, NovaRemix.keyCode(s.keyOut)));
        check("remix 2.0: 12 canciones: todas, en menos de 3 s, mejor orden que al azar y la energía sube", seen.size() == 12 && msPlan < 3000 && cFound <= cRand + 1e-9 && eZ > eA,
            String.format(Locale.US, "%d ms · coste %.2f (al azar, el mejor: %.2f) · %.1f min · %s", msPlan, cFound, cRand, sum12 / 60, eb));
        // --- «otra versión»: otro plan con las mismas canciones
        List<NovaRemix.Song> many2 = new ArrayList<>(); for (NovaRemix.Song s : many) { NovaRemix.Song c = s.copy(); many2.add(c); }
        NovaRemix.Opts o2 = new NovaRemix.Opts(); o2.seed = 12345;
        NovaRemix.Plan p0 = NovaRemix.plan(copies(base), new NovaRemix.Opts()), p1 = NovaRemix.plan(copies(base), o2);
        StringBuilder a0 = new StringBuilder(), a1 = new StringBuilder();
        for (NovaRemix.Song s : p0.order) a0.append(s.id); for (int t : p0.trans) a0.append(t);
        for (NovaRemix.Song s : p1.order) a1.append(s.id); for (int t : p1.trans) a1.append(t);
        check("remix 2.0: «otra versión» cambia el orden o los pasos", !a0.toString().equals(a1.toString()), a0 + " → " + a1);
        // --- y las voces con el nombre de cada canción (en el remix de fiesta)
        NovaRemix.Plan pf = byStyle.get(NovaRemix.FIESTA);
        NovaRemix.Voices vn = voices(pf.T, pf.order.size()); NovaRemix.Voices v0 = voices(pf.T, pf.order.size()); v0.names = null;
        double[] s1 = new double[8], s0 = new double[8];
        render(pf, vn, false, s1); render(NovaRemix.plan(copies(base), new NovaRemix.Opts()), v0, false, s0);
        check("remix 2.0: Nova dice el nombre de alguna canción antes de que entre", s1[4] > s0[4] && s1[6] == 0, String.format(Locale.US, "%d voces con nombres, %d sin ellos", (int) s1[4], (int) s0[4]));
        // --- NOVA Voice Studio · fase B: su sintonía con «NOVA» al empezar y «Remixed by NOVA» sobre su cierre al acabar
        NovaRemix.Plan pz = NovaRemix.plan(copies(base), new NovaRemix.Opts());
        double bz = 60 / pz.T;
        NovaRemix.Voices vf = voices(pz.T, pz.order.size()), vs = voices(pz.T, pz.order.size()); vf.names = null; vs.names = null;
        float[] fv = NovaVozStudio.cadena(fakeVoice(0.6, 210, 31), 22050, NovaVozStudio.FIRMA, bz, 0.5);
        float[] cv = NovaVozStudio.cadena(fakeVoice(1.3, 200, 32), 22050, NovaVozStudio.FIRMA, bz, 0.5);
        vf.firma = new NovaRemix.Clip(fv, fv.length / 2, NovaFirma.cuerpo(fv));
        vf.cierre = new NovaRemix.Clip(cv, cv.length / 2, NovaFirma.cuerpo(cv));
        NovaRemix.Renderer rf = new NovaRemix.Renderer(pz, src -> new Dec(SONGS.get(src)), vf), rs = new NovaRemix.Renderer(pz, src -> new Dec(SONGS.get(src)), vs);
        java.util.Set<NovaRemix.Clip> suyas = new java.util.HashSet<>(java.util.Arrays.asList(vf.tag, vf.presenta, vf.dj, vf.di, vf.end)); suyas.addAll(vf.drops);
        NovaRemix.Voice ini = null, cie = null; boolean presenta = false, end = false;
        for (NovaRemix.Voice v : rf.voices) {
            if (v.c == vf.presenta) presenta = true;
            if (v.c == vf.end) end = true;
            if (suyas.contains(v.c)) continue;
            if (v.at > SR * 5) cie = v; else ini = v;   // (las dos de la firma: la de la entrada y la del final)
        }
        long tagAt = -1; for (NovaRemix.Voice v : rf.voices) if (v.c == vf.tag) tagAt = v.at;
        check("firma: el remix empieza con su sintonía y «NOVA» (a los 0,25 s, antes del «DJ… DJ…»), en lugar de «… presenta»",
            ini != null && Math.abs(ini.at - SR / 4) < 2 && ini.c.frames > 2 * SR && !presenta && tagAt > ini.at + ini.c.dryEnd,
            ini == null ? "no está" : String.format(Locale.US, "en %.2f s, suena %.2f s (con su cola %.2f s) · el «DJ Nova Remix» en %.2f s", ini.at / (double) SR, ini.c.dryEnd / (double) SR, ini.c.frames / (double) SR, tagAt / (double) SR));
        check("firma: y acaba con «Remixed by NOVA» sobre su cierre (sin el «Esto ha sido…»), entero antes de los 2 s que se apagan",
            cie != null && !end && cie.at + cie.c.dryEnd <= rf.total - 2 * SR + 1 && rf.total > rs.total,
            cie == null ? "no está" : String.format(Locale.US, "en %.2f s, suena hasta %.2f s · el remix dura %.2f s (sin la firma, %.2f s)", cie.at / (double) SR, (cie.at + cie.c.dryEnd) / (double) SR, rf.total / (double) SR, rs.total / (double) SR));
        double[] sf = new double[8]; render(pz, vf, false, sf);
        check("firma: el remix con ella dura lo que dice y no pasa del techo", sf[3] == 1 && sf[2] == 0 && sf[1] <= 0.892, String.format(Locale.US, "%.1f s · pico %.3f", sf[0], sf[1]));
    }

    // ---------------------------------------------------------------- 7.0 beta 2 · la Cabina de DJ
    static String ids(NovaRemix.Plan p) { StringBuilder b = new StringBuilder(); for (NovaRemix.Song s : p.order) b.append(s.id); b.append(" ·"); for (int i = 0; i < p.trans.length; i++) b.append(' ').append(NovaRemix.TNAME[p.trans[i]]).append(p.xBars[i]); return b.toString(); }
    static double rms(float[] st, double a, double b) { int i0 = Math.max(0, (int) (a * SR)), i1 = Math.min(st.length / 2, (int) (b * SR)); double e = 0; for (int i = i0; i < i1; i++) e += st[2 * i] * st[2 * i] + st[2 * i + 1] * st[2 * i + 1]; return Math.sqrt(e / Math.max(1, 2 * (i1 - i0))); }

    static void cabina(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== Cabina de DJ");
        double[] st = new double[8];
        // --- el orden que pones tú
        List<NovaRemix.Song> b3 = copies(base.subList(0, 3));
        NovaRemix.Opts o = new NovaRemix.Opts(); o.order = new int[] { 2, 0, 1 };
        NovaRemix.Plan p = NovaRemix.plan(b3, o);
        check("cabina: el remix va en el orden que pones tú", p.order.get(0) == b3.get(2) && p.order.get(1) == b3.get(0) && p.order.get(2) == b3.get(1), ids(p));
        // --- el trozo que eliges (en segundos de la canción): justo esos compases
        NovaRemix.Song sa = p.order.get(1);
        int k0 = 6; double t0 = sa.barT[k0] + 0.05, t1 = sa.barT[k0 + 12] - 0.05;
        NovaRemix.Opts o2 = new NovaRemix.Opts(); o2.order = o.order; o2.segT = new double[3][]; o2.segT[0] = new double[] { t0, t1 };
        List<NovaRemix.Song> c2 = copies(base.subList(0, 3));
        NovaRemix.Plan p2 = NovaRemix.plan(c2, o2);
        NovaRemix.Song s2 = c2.get(0);
        check("cabina: el trozo que eliges es el que suena (12 compases desde el 6)", s2.body == k0 && s2.len == 12, String.format(Locale.US, "desde %.1f s hasta %.1f s → compás %d, %d compases", t0, t1, s2.body, s2.len));
        // --- los pasos que eliges (y lo que no se puede, se arregla: a ritmos distintos, eco)
        List<NovaRemix.Song> c3 = copies(base);
        NovaRemix.Opts o3 = new NovaRemix.Opts(); o3.order = new int[] { 0, 1, 2, 3 };
        o3.tType = new int[] { NovaRemix.FILTRO, NovaRemix.CORTE, NovaRemix.BLEND }; o3.tBars = new int[] { 16, 4, 8 };
        NovaRemix.Plan p3 = NovaRemix.plan(c3, o3);
        NovaRemix.Song a3 = p3.order.get(0), b3b = p3.order.get(1);
        int want = Math.min(16, Math.min(b3b.body, a3.len));
        check("cabina: los pasos que eliges (filtro de 16 compases o lo que quepa, corte) y a un ritmo muy distinto, eco",
            p3.trans[0] == NovaRemix.FILTRO && p3.xBars[0] == want && p3.trans[1] == NovaRemix.CORTE && p3.xBars[1] == 1 && p3.trans[2] == NovaRemix.ECO, ids(p3) + " (cabían " + want + ")");
        float[] w3 = render(p3, new NovaRemix.Voices(), false, st);
        check("cabina: con tus pasos suena sin pasarse y sin romperse", st[2] == 0 && st[3] == 1 && st[1] <= 0.892, String.format(Locale.US, "%.0f s, pico %.3f", st[0], st[1]));
        // --- un paso «personal»: las dos bajan a nada en medio del paso → ahí hay un hueco
        List<NovaRemix.Song> c4 = copies(base.subList(0, 3));
        NovaRemix.Opts o4 = new NovaRemix.Opts(); o4.order = new int[] { 0, 1, 2 };
        float[] cv = NovaRemix.shape(NovaRemix.BLEND);
        float[] va = { 1, 1, 0, 0, 0 }, vb = { 0, 0, 0, 1, 1 };
        System.arraycopy(va, 0, cv, 0, 5); System.arraycopy(vb, 0, cv, 15, 5);
        o4.tType = new int[] { NovaRemix.PERSONAL, -1 }; o4.tBars = new int[] { 8, 0 }; o4.curves = new float[][] { cv, null };
        NovaRemix.Plan p4 = NovaRemix.plan(c4, o4);
        float[] w4 = render(p4, new NovaRemix.Voices(), true, st);
        NovaRemix.Renderer r4 = new NovaRemix.Renderer(p4, src -> new Dec(SONGS.get(src)), new NovaRemix.Voices());
        double xs = r4.decks.get(1).outStart, xe = r4.decks.get(0).outBar(p4.order.get(0).body + p4.order.get(0).len);
        double u = xe - xs;
        double before = rms(w4, xs + 0.05 * u, xs + 0.2 * u), mid = rms(w4, xs + 0.5 * u - 0.12, xs + 0.5 * u + 0.12), after = rms(w4, xe + 0.5, xe + 0.5 + 0.15 * u);
        check("cabina: un paso «personal» sigue tus curvas (las dos a cero en medio: ahí no suena casi nada)",
            p4.trans[0] == NovaRemix.PERSONAL && p4.xBars[0] >= 4 && mid < before * 0.2 && mid < after * 0.2 && st[2] == 0 && st[1] <= 0.892,
            String.format(Locale.US, "%s · paso de %.1f a %.1f s · antes %.4f, en medio %.4f, después %.4f", ids(p4), xs, xe, before, mid, after));
        writeWav(dir + "/cabina-personal.wav", w4, (int) Math.round(st[0] * SR)); w4 = null;
        // --- escuchar un paso suelto: corto, con el mismo paso, sin voces
        NovaRemix.Plan full = NovaRemix.plan(copies(base), new NovaRemix.Opts());
        boolean pvOk = true; StringBuilder pb = new StringBuilder();
        for (int i = 0; i < full.trans.length; i++) {
            NovaRemix.Plan pv = NovaRemix.preview(full, i);
            render(pv, new NovaRemix.Voices(), false, st);
            pb.append(String.format(Locale.US, "%s%d: %.0f s (pico %.2f) · ", NovaRemix.TNAME[pv.trans[0]], pv.xBars[0], st[0], st[1]));
            if (pv.trans[0] != full.trans[i] || st[0] < 8 || st[0] > 75 || st[2] != 0 || st[3] != 1 || st[1] > 0.892) pvOk = false;
        }
        check("cabina: «escuchar el paso» hace solo ese trozo (de 8 a 75 s) con el mismo paso", pvOk, pb.toString());
        // --- si casan: verde, amarillo o rojo
        NovaRemix.Song x = new NovaRemix.Song("x", "x", "x"), y = new NovaRemix.Song("y", "y", "y");
        x.fit = true; y.fit = true; x.keyOut = 21; y.keyOut = 0;                 // 8A y 8B
        int m0 = NovaRemix.match(x, y);
        y.keyOut = 1; int m2 = NovaRemix.match(x, y);                           // 8A y 3B: chocan
        y.key = 1; y.shift = -1; y.keyOut = 0; int m1 = NovaRemix.match(x, y);   // con medio tono abajo, casan
        y.shift = 0; y.fit = false; int m3 = NovaRemix.match(x, y);              // ritmo muy distinto
        check("cabina: la marca de si casan (verde, amarillo con un ajuste, rojo si chocan o el ritmo es muy distinto)", m0 == 0 && m1 == 1 && m2 == 2 && m3 == 2, m0 + " " + m1 + " " + m2 + " " + m3);
    }

    // ---------------------------------------------------------------- 8.0 fase 1 · los efectos, la partitura y la revisión
    static NovaRemix.Renderer lastR;
    static float[] renderR(NovaRemix.Plan p, double[] st) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONGS.get(src)), new NovaRemix.Voices());
        float[] all = new float[(int) (r.total + SR) * 2], buf = new float[4096 * 2];
        int n = 0; float pk = 0; boolean nan = false; long t0 = System.nanoTime();
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; for (int i = 0; i < k * 2; i++) { float v = buf[i]; if (Float.isNaN(v) || Float.isInfinite(v)) nan = true; pk = Math.max(pk, Math.abs(v)); } System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        st[0] = n / (double) SR; st[1] = pk; st[2] = nan ? 1 : 0; st[3] = n == r.total ? 1 : 0; st[4] = (System.nanoTime() - t0) / 1e6;
        lastR = r;
        return all;
    }
    @SuppressWarnings("unchecked")
    static void efectos(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("== 8.0 · efectos, partitura y revisión");
        List<NovaRemix.Song> b3 = base.subList(0, 3);
        double[] st = new double[6];
        // 1 · Nova pone los suyos: en los pasos y en el total
        boolean nfOk = true; StringBuilder sb = new StringBuilder();
        for (int sty = 0; sty < 4; sty++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.style = sty;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), o);
            int nova = 0; for (List<NovaFx.Spec> l : p.fx) for (NovaFx.Spec x : l) if (x.quien.equals("nova")) nova++;
            sb.append(NovaRemix.SNAME[sty]).append(": ").append(nova).append(" en las canciones, ").append(p.fxTotal.size()).append(" en el total · ");
            if (nova < 1 || p.fxTotal.isEmpty() || p.fx.size() != p.order.size()) nfOk = false;
        }
        check("efectos: Nova pone los suyos en los pasos y en el total, en cada estilo", nfOk, sb.toString());
        // 1b · (8.0 fase 2) lo que Nova mueve con el tiempo: forzando cada paso en cada estilo
        {
            StringBuilder ab = new StringBuilder(); boolean open = true, sub = false, eco = false, resp = false, acel = false, subChill = false;
            int[] tts = { NovaRemix.CORTE, NovaRemix.ECO, NovaRemix.BLEND, NovaRemix.ROLL };
            for (int sty = 0; sty < 4; sty++) for (int tt : tts) {
                NovaRemix.Opts o = new NovaRemix.Opts(); o.style = sty; o.order = new int[] { 0, 1, 2 }; o.tType = new int[] { tt, tt }; o.tBars = new int[] { 4, 4 };
                o.entrada = NovaBanda.E_BOMBO;   // (8.2 beta 5 · los efectos de siempre, los de los remix de antes; los nuevos, en recetas83)
                NovaRemix.Plan q = NovaRemix.plan(copies(b3), o);
                NovaFx.Spec f0 = null; for (NovaFx.Spec x : q.fx.get(0)) if (x.t.equals("paso_bajo") && x.quien.equals("nova") && x.c.containsKey("frec")) f0 = x;
                if (q.order.get(0).pre > 0 && (f0 == null || f0.c.get("frec")[1] > 400 || f0.c.get("frec")[3] < 19000)) open = false;
                for (int i = 0; i + 1 < q.order.size(); i++) {
                    if (q.trans[i] != tt) continue;
                    for (NovaFx.Spec x : q.fx.get(i)) {
                        if (tt == NovaRemix.CORTE && x.t.equals("paso_alto") && x.c.containsKey("frec")) { if (sty == NovaRemix.CHILL) subChill = true; else sub = true; }
                        if (tt == NovaRemix.ECO && x.t.equals("ping_pong") && x.c.containsKey("realim") && x.c.containsKey("tono")) eco = true;
                        if (tt == NovaRemix.BLEND && sty == NovaRemix.CHILL && x.t.equals("paso_bajo") && x.v.containsKey("frec")) resp = true;
                        if (tt == NovaRemix.ROLL && x.t.equals("puerta") && x.c.containsKey("cada")) acel = true;
                    }
                }
            }
            ab.append("filtro que se abre al empezar: ").append(open).append(" · subida antes del corte: ").append(sub).append(" (en chill no: ").append(!subChill)
              .append(") · eco que se va: ").append(eco).append(" · filtro que respira en chill: ").append(resp).append(" · puerta que acelera en el bucle: ").append(acel);
            check("automatización: Nova abre el filtro al empezar, hace subidas, ecos que se van y vaivenes", open && sub && !subChill && eco && resp && acel, ab.toString());
            // y todo eso suena sin pasarse: un remix con cortes y ecos
            NovaRemix.Opts o = new NovaRemix.Opts(); o.order = new int[] { 0, 1, 2 }; o.tType = new int[] { NovaRemix.CORTE, NovaRemix.ECO }; o.tBars = new int[] { 4, 4 };
            renderR(NovaRemix.plan(copies(b3), o), st);
            Map<String, Object> ra = (Map<String, Object>) NovaFx.leer(lastR.revision());
            check("automatización: el remix con subida y eco que se va suena sin pasarse ni romperse", st[2] == 0 && st[3] == 1 && st[1] <= 0.892 && !"fuerte".equals(ra.get("nota")),
                String.format(Locale.US, "%.0f s, pico %.3f · ", st[0], st[1]) + lastR.revision());
        }
        NovaRemix.Opts off = new NovaRemix.Opts(); off.novaFx = false;
        NovaRemix.Plan pOff = NovaRemix.plan(copies(b3), off);
        int cnt = pOff.fxTotal.size(); for (List<NovaFx.Spec> l : pOff.fx) cnt += l.size();
        check("efectos: con «Efectos de Nova» apagado, ninguno", cnt == 0, cnt + "");
        // 2 · la partitura: se puede leer y lo dice todo
        NovaRemix.Plan p = NovaRemix.plan(copies(b3), new NovaRemix.Opts());
        Map<String, Object> pt = (Map<String, Object>) NovaFx.leer(p.partitura());
        List<Object> pistas = (List<Object>) pt.get("pistas"), pasos = (List<Object>) pt.get("pasos");
        Map<String, Object> m0 = (Map<String, Object>) pistas.get(0), maestro = (Map<String, Object>) pt.get("maestro");
        check("partitura: versión 1, con pistas, secciones, efectos, pasos y maestro",
            ((Double) pt.get("partitura")) == 1 && pistas.size() == 3 && pasos.size() == 2 && m0.get("secciones") instanceof List && m0.get("efectos") instanceof List && !((List<Object>) maestro.get("efectos")).isEmpty(),
            p.partitura().length() + " letras");
        // 3 · con y sin efectos: suena, sin pasarse y sin romperse; y la revisión mide
        float[] wOn = renderR(p, st); double msOn = st[4]; double[] s1 = st.clone(); String rev = lastR.revision();
        for (int sty = 0; sty < 4; sty++) { NovaRemix.Opts o = new NovaRemix.Opts(); o.style = sty; renderR(NovaRemix.plan(copies(base), o), st); System.out.println("  revisión " + NovaRemix.SNAME[sty] + " (4 canciones): " + lastR.revision()); }
        float[] wOff = renderR(pOff, st); double msOff = st[4];
        check("efectos: el remix con los efectos de Nova suena sin pasarse ni romperse", s1[2] == 0 && s1[3] == 1 && s1[1] <= 0.892, String.format(Locale.US, "%.0f s, pico %.3f", s1[0], s1[1]));
        double dif = 0; int nn = Math.min(wOn.length, wOff.length); for (int i = 0; i < nn; i++) dif += Math.abs(wOn[i] - wOff[i]); dif /= nn;
        check("efectos: con y sin los de Nova suena distinto", dif > 0.002, String.format(Locale.US, "diferencia media %.4f", dif));
        check("efectos: lo que tardan (en el ordenador)", msOn < msOff * 2.5 + 2000, String.format(Locale.US, "con %.0f ms · sin %.0f ms (×%.2f)", msOn, msOff, msOn / Math.max(1, msOff)));
        Map<String, Object> rv = (Map<String, Object>) NovaFx.leer(rev);
        double lu = (Double) rv.get("lufs");
        check("revisión: mide el volumen, el pico, cada canción y los saltos (y el remix de prueba sale «bien»)", lu > -18 && lu < -5 && ((List<Object>) rv.get("pistas")).size() == 3 && rv.get("saltos") instanceof List && "bien".equals(rv.get("nota")), rev);
        writeWav(dir + "/efectos-nova.wav", wOn, (int) Math.round(s1[0] * SR)); wOn = null; wOff = null;
        // 4 · una canción demasiado fuerte: la revisión lo ve
        NovaRemix.Plan pLoud = NovaRemix.plan(copies(b3), off);
        pLoud.order.get(1).gain *= 3.2;
        renderR(pLoud, st);
        Map<String, Object> rl = (Map<String, Object>) NovaFx.leer(lastR.revision());
        // (el compresor y el limitador del final la igualan casi del todo: el salto apenas se oye, pero suena aplastada)
        check("revisión: si una suena 10 dB más fuerte, la marca (salto o aplastada)", (!((List<Object>) rl.get("saltos")).isEmpty() || ((List<Object>) rl.get("aplastadas")).contains(1.0)) && !"bien".equals(rl.get("nota")), lastR.revision());
        // 5 · los tuyos: en una canción (paso bajo: más oscura) y en el total (sustituyen a los de Nova)
        NovaRemix.Opts mine = new NovaRemix.Opts(); mine.novaFx = false; mine.novaSynth = false; mine.order = new int[] { 0, 1, 2 };
        mine.fx = new String[] { "[{\"t\":\"paso_bajo\",\"p\":{\"frec\":350}}]", null, null };
        mine.fxTotal = "[{\"t\":\"eq\",\"p\":{\"graves\":-3}}]";
        NovaRemix.Plan pm = NovaRemix.plan(copies(b3), mine);
        check("tus efectos: en su canción y en el total", pm.fx.get(0).size() == 1 && pm.fx.get(0).get(0).t.equals("paso_bajo") && pm.fx.get(1).isEmpty() && pm.fxTotal.size() == 1, NovaFx.Spec.json(pm.fx.get(0)) + " · " + NovaFx.Spec.json(pm.fxTotal));
        NovaRemix.Opts plain = new NovaRemix.Opts(); plain.novaFx = false; plain.novaSynth = false; plain.order = new int[] { 0, 1, 2 };
        NovaRemix.Plan pp = NovaRemix.plan(copies(b3), plain);
        float[] wm = renderR(pm, st); NovaRemix.Renderer rm = lastR; float[] wp = renderR(pp, st);
        double a0 = rm.decks.get(0).outBar(pm.order.get(0).body) + 2, a1 = rm.manda.length > 1 ? rm.manda[1] - 4 : a0 + 6;
        double hiM = hiShare(wm, a0, a1), hiP = hiShare(wp, a0, a1);
        check("tus efectos: el paso bajo deja la primera canción sin agudos", hiM < hiP * 0.2, String.format(Locale.US, "agudos (más de 2 kHz) %.4f frente a %.4f", hiM, hiP));
        // 6 · «escuchar el paso» lleva los efectos, con sus curvas en su sitio
        NovaRemix.Plan full = NovaRemix.plan(copies(b3), new NovaRemix.Opts());
        NovaRemix.Plan pv = NovaRemix.preview(full, 0);
        boolean pvOk = pv.fx.size() == 2 && pv.fx.get(0).size() == full.fxDe(0).size() && !pv.fxTotal.isEmpty();
        if (pvOk && !full.fxDe(0).isEmpty() && full.fxDe(0).get(0).c.containsKey("m")) {
            float[] cf = full.fxDe(0).get(0).c.get("m"), cp = pv.fx.get(0).get(0).c.get("m");
            pvOk = Math.abs((cf[0] - full.order.get(0).len) - (cp[0] - pv.order.get(0).len)) < 1e-4;
        }
        renderR(pv, st);
        List<NovaFx.Spec> fr = NovaRemix.Renderer.frenos(NovaFx.Spec.lista("[{\"t\":\"frenazo_vinilo\",\"p\":{\"dura\":2}}]"), 16, 0.5);
        float[] fc = fr.get(0).c.get("activo");
        check("tus efectos: un frenazo sin curva frena al final de su trozo", fc != null && Math.abs(fc[2] - 15.5) < 1e-4 && fc[3] == 1, fc == null ? "sin curva" : Arrays.toString(fc));
        check("efectos: «escuchar el paso» los lleva, con las curvas en su sitio", pvOk && st[2] == 0 && st[1] <= 0.892, String.format(Locale.US, "%.0f s, pico %.3f", st[0], st[1]));
    }
    // ---------------------------------------------------------------- 8.0 fase 5 · personalidades, arreglos y tus palabras
    static int cuenta(NovaRemix.Plan p, String t) { int k = 0; for (NovaSynth.Sonido s : p.sonidos) if (s.t.equals(t)) k++; return k; }
    static String totalDe(NovaRemix.Plan p) { StringBuilder b = new StringBuilder(); for (NovaFx.Spec x : p.fxTotal) b.append(b.length() > 0 ? " " : "").append(x.t); return b.toString(); }
    static int cuentaA(NovaRemix.Plan p, String t) { int k = 0; for (NovaRemix.Arreglo a : p.arreglos) if (a.t.equals(t)) k++; return k; }
    /** La energía por debajo de 150 Hz, de a a b s (canal izquierdo). */
    static double loRms(float[] w, double a, double b) {
        NovaAudioEngine.Biquad h = new NovaAudioEngine.Biquad(); h.set(NovaAudioEngine.Biquad.LOWPASS, 150, 0.707, 0, SR);
        double e = 0; int n = 0;
        for (int i = Math.max(0, (int) (a * SR) - SR / 4); i < Math.min(w.length / 2, (int) (b * SR)); i++) { float y = h.l(w[2 * i]); if (i >= (int) (a * SR)) { e += y * y; n++; } }
        return Math.sqrt(e / Math.max(1, n));
    }
    @SuppressWarnings("unchecked")
    static void fase5(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.0 fase 5 · personalidades, arreglos y tus palabras");
        List<NovaRemix.Song> b3 = base.subList(0, 3);
        double[] st = new double[5];
        // 1 · cada personalidad: su estilo de base, sus pasos, sus sonidos y su ritmo; suena sin pasarse ni romperse
        StringBuilder pi = new StringBuilder(); boolean pOk = true, rendOk = true;
        NovaRemix.Plan[] byP = new NovaRemix.Plan[5];
        for (int pz = 0; pz < 5; pz++) {
            NovaRemix.Opts op = new NovaRemix.Opts(); op.perso = pz; op.banda = false;   // (8.2 beta 2 · sin su banda: la banda tiene sus pruebas)
            op.entrada = NovaBanda.E_BOMBO;   // (8.2 beta 5 · con sus efectos de siempre: los variados tienen su prueba, recetas83)
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op); byP[pz] = p;
            renderR(p, st);
            if (st[2] != 0 || st[3] != 1 || st[1] > 0.892) rendOk = false;
            if (p.style != NovaRemix.PBASE[pz] || !p.info().contains("\"perso\":\"" + NovaRemix.PNAME[pz] + "\"")) pOk = false;
            pi.append(NovaRemix.PNAME[pz]).append(String.format(Locale.US, " %.1f: ", p.T)).append(ids(p)).append(" · ").append(p.sonidos.size()).append(" sonidos, ").append(p.arreglos.size()).append(" arreglos · ");
        }
        check("personalidades: cada una con su estilo de base y suena sin pasarse ni romperse", pOk && rendOk, pi.toString());
        NovaRemix.Plan amb = byP[NovaRemix.AMBIENT], hh = byP[NovaRemix.HIPHOP], edm = byP[NovaRemix.EDM], tec = byP[NovaRemix.TECHNO], hou = byP[NovaRemix.HOUSE];
        boolean ambOk = true; for (int t : amb.trans) if (t == NovaRemix.ROLL || t == NovaRemix.CORTE) ambOk = false;
        for (NovaSynth.Sonido so : amb.sonidos) if (!so.t.equals("colchon")) ambOk = false;
        for (NovaRemix.Arreglo a : amb.arreglos) if (!a.t.equals("intro") && !a.t.equals("final")) ambOk = false;
        check("ambient: solo fundidos, filtros y ecos, y de sus sonidos solo colchones (ni golpes ni ritmos)", ambOk, ids(amb) + " · " + NovaSynth.Sonido.json(amb.sonidos));
        boolean hhCut = false; for (int t : hh.trans) if (t == NovaRemix.CORTE || t == NovaRemix.ECO) hhCut = true;
        check("hip-hop: cortes o ecos, sin subidas ni caídas, y su ritmo es el boom bap", hhCut && cuenta(hh, "subida") == 0 && cuenta(hh, "caida") == 0 && "hiphop".equals(NovaRemix.patron(hh)), ids(hh) + " · " + cuenta(hh, "golpe") + " golpes");
        boolean edmOk = cuenta(edm, "golpe") >= 2; for (int i = 0; i < edm.trans.length; i++) if (edm.trans[i] == NovaRemix.CORTE && !edm.paron[i]) edmOk = false;
        check("EDM: golpes y cada corte con su parón", edmOk, ids(edm) + " · parones " + edm.nParon());
        // (techno: le gustan 124–132; estas van a 120, 124 y 127 y se puede sin que ninguna deje de encajar)
        check("techno: lleva el ritmo común a lo suyo (124–132) si las canciones llegan, y el dub en sus fundidos", tec.T >= 123.9 && tec.T <= 132.1 && byP[NovaRemix.HOUSE].T >= 119.9 && byP[NovaRemix.HOUSE].T <= 126.1,
            String.format(Locale.US, "techno %.1f · house %.1f · hip-hop %.1f (no llega a 84–100: como siempre)", tec.T, hou.T, hh.T));
        boolean dub = false; for (int i = 0; i < tec.trans.length; i++) if (tec.trans[i] == NovaRemix.BLEND) for (NovaFx.Spec x : tec.fxDe(i)) if (x.t.equals("dub")) dub = true;
        boolean blendT = false; for (int t : tec.trans) if (t == NovaRemix.BLEND) blendT = true;
        // (9.0 beta 4 · el compresor del total solo lo llevan los remixes guardados antes: la canción sube y baja como ella es)
        NovaRemix.Opts oA = new NovaRemix.Opts(); oA.perso = NovaRemix.TECHNO; oA.banda = false; oA.entrada = NovaBanda.E_BOMBO; oA.mv = 1; NovaRemix.Plan teA = NovaRemix.plan(copies(b3), oA);
        check("techno: el dub en sus fundidos y su cadena del total (la de antes, además con su compresor)", (!blendT || dub) && totalDe(tec).equals("eq") && totalDe(teA).equals("eq compresor"), ids(tec) + " · " + totalDe(tec) + " · antes " + totalDe(teA));
        // 2 · el parón: el último golpe antes del corte, en silencio (sin sus efectos ni sus sonidos, para medirlo)
        NovaRemix.Opts po = new NovaRemix.Opts(); po.perso = NovaRemix.EDM; po.novaFx = false; po.novaSynth = false; po.order = new int[] { 0, 1, 2 }; po.banda = false;
        po.tType = new int[] { NovaRemix.CORTE, NovaRemix.CORTE }; po.tBars = new int[] { 1, 1 };
        NovaRemix.Plan pp = NovaRemix.plan(copies(b3), po);
        float[] wp = renderR(pp, st); NovaRemix.Renderer rp = lastR;
        double aEnd = rp.decks.get(1).outStart, bt = rp.decks.get(0).beatSec;
        double sil = rms(wp, aEnd - bt + 0.02, aEnd - 0.01), antes = rms(wp, aEnd - 2 * bt + 0.02, aEnd - bt - 0.01), luego = rms(wp, aEnd + 0.02, aEnd + bt);
        NovaRemix.Opts bo = new NovaRemix.Opts(); bo.novaFx = false; bo.novaSynth = false; bo.order = new int[] { 0, 1, 2 }; bo.tType = po.tType; bo.tBars = po.tBars; bo.arreglos = false;
        NovaRemix.Plan pb = NovaRemix.plan(copies(b3), bo);
        float[] wb = renderR(pb, st);
        double frena = rms(wb, aEnd - bt + 0.02, aEnd - bt * 0.5);
        check("parón: el último golpe antes del corte se queda en silencio y la nueva entra de golpe (sin parón, el frenazo suena)", pp.paron[0] && pp.paron[1] && !pb.paron[0] && sil < antes * 0.03 && luego > antes * 0.3 && frena > antes * 0.2 && st[2] == 0,
            String.format(Locale.US, "%s · último golpe %.5f · antes %.4f · después %.4f · con frenazo %.4f", ids(pp), sil, antes, luego, frena));
        // 3 · la intro y el final de DJ: su caja de ritmos, y el remix dura hasta que acaba el golpe del final
        NovaRemix.Opts of = new NovaRemix.Opts(); of.entrada = NovaBanda.E_BOMBO;   // (8.2 beta 5 · la entrada de antes; las nuevas, en entradas83)
        NovaRemix.Plan pf = NovaRemix.plan(copies(b3), of);
        float[] wf = renderR(pf, st); NovaRemix.Renderer rf = lastR;
        NovaRemix.Arreglo in = NovaRemix.arreglo(pf, "intro", 0), fin = NovaRemix.arreglo(pf, "final", 2);
        boolean intro = false, finR = false; NovaRemix.Son golpeFin = null;
        for (NovaSynth.Sonido so : pf.sonidos) {
            if (so.t.equals("ritmo") && so.pista == 0 && so.compas < 0 && so.forma.equals("fiesta")) intro = true;
            if (so.t.equals("ritmo") && so.pista == 2 && fin != null && so.compas == fin.compas) finR = true;
        }
        for (NovaRemix.Son so : rf.son) if (so.s.t.equals("golpe") && so.s.pista == 2 && fin != null && Math.abs(so.s.compas - (fin.compas + fin.compases)) < 1e-4) golpeFin = so;
        NovaRemix.Opts nsf = new NovaRemix.Opts(); nsf.novaSynth = false; nsf.entrada = NovaBanda.E_BOMBO;
        float[] wn = renderR(NovaRemix.plan(copies(b3), nsf), new double[5]);
        double drop0 = rf.decks.get(0).outBar(pf.order.get(0).body), iEnd = drop0 - 9 * rf.decks.get(0).beatSec;   // (hasta el redoble: 2 compases antes)
        // (la primera entra sorda: lo agudo de la entrada es casi todo de su caja de ritmos)
        double iOn = hiShare(wf, 0.3, iEnd), iOff = hiShare(wn, 0.3, iEnd);
        check("intro y final de DJ: su caja de ritmos mientras la primera entra sorda y mientras la última se va, y un golpe al acabar", in != null && fin != null && intro && finR && golpeFin != null && rf.total >= golpeFin.at + (long) (3.4 * SR) && iOn > iOff * 3 && st[2] == 0,
            String.format(Locale.US, "intro %s · final %s · golpe del final a %.1f s (el remix dura %.1f s) · agudos de la entrada con su ritmo %.4f, sin él %.4f", in == null ? "no" : in.json(), fin == null ? "no" : fin.json(), golpeFin == null ? 0 : golpeFin.at / (double) SR, rf.total / (double) SR, iOn, iOff));
        // 4 · la rotura (en un trozo largo sin drop): se queda sin graves y vuelve de golpe
        NovaRemix.Opts ro = new NovaRemix.Opts(); ro.perso = NovaRemix.TECHNO; ro.perSong = 90; ro.banda = false;
        NovaRemix.Plan pr = NovaRemix.plan(copies(b3), ro);
        NovaRemix.Arreglo rot = null; for (NovaRemix.Arreglo a : pr.arreglos) if (a.t.equals("rotura")) { rot = a; break; }
        String rInfo = "sin rotura · " + NovaRemix.Arreglo.json(pr.arreglos); boolean rOk = false;
        if (rot != null) {
            boolean fxOk = false; for (NovaFx.Spec x : pr.fxDe(rot.pista)) if (x.t.equals("paso_alto") && x.c.containsKey("frec") && Math.abs(x.c.get("frec")[0] - rot.compas) < 1e-4) fxOk = true;
            boolean snOk = false; for (NovaSynth.Sonido so : pr.sonidos) if (so.pista == rot.pista && so.t.equals("golpe") && Math.abs(so.compas - (rot.compas + rot.compases)) < 1e-4) snOk = true;
            NovaRemix.Opts ro2 = new NovaRemix.Opts(); ro2.perso = NovaRemix.TECHNO; ro2.perSong = 90; ro2.novaSynth = false; ro2.banda = false;
            NovaRemix.Plan pr2 = NovaRemix.plan(copies(b3), ro2);
            float[] wr = renderR(pr2, st); NovaRemix.Renderer rr = lastR;
            NovaRemix.Deck d = rr.decks.get(rot.pista);
            double t0 = d.outBarF(d.s.body + rot.compas), t1 = d.outBarF(d.s.body + rot.compas + rot.compases), bar = (t1 - t0) / rot.compases;
            double loAntes = loRms(wr, t0 - bar, t0), loFin = loRms(wr, t1 - bar * 0.5, t1 - 0.02), loLuego = loRms(wr, t1 + 0.05, t1 + bar);
            rOk = fxOk && snOk && loFin < loAntes * 0.35 && loLuego > loAntes * 0.5 && st[2] == 0 && st[1] <= 0.892;
            rInfo = String.format(Locale.US, "%s · graves antes %.4f · al final de la rotura %.4f · al volver %.4f · efecto %s · golpe %s", rot.json(), loAntes, loFin, loLuego, fxOk, snOk);
        }
        check("rotura: en un trozo largo sin drop, se queda sin graves, sube y vuelve con un golpe", rOk, rInfo);
        // 5 · las variaciones: un redoble de la propia canción justo antes de que cambie de parte (techno)
        // (8.2 beta 1 · solo donde se sabe que no canta: con su mapa de voz en silencio, sí; sin saber dónde canta, ninguna)
        List<NovaRemix.Song> b3v = copies(b3);
        for (NovaRemix.Song s : b3v) s.vt = new float[(int) (s.dur / NovaEscucha.PASO) + 2];
        NovaRemix.Plan pva = NovaRemix.plan(b3v, ro);
        int nv = cuentaA(pva, "variacion"), nv0 = cuentaA(pr, "variacion"); boolean stu = false;
        for (int i = 0; i < pva.order.size(); i++) for (NovaFx.Spec x : pva.fxDe(i)) if (x.t.equals("stutter") && x.c.containsKey("m")) stu = true;
        check("variaciones: antes de que cambie de parte, un redoble de la propia canción (en un solo efecto por canción), y sin saber dónde canta, ninguno", nv >= 1 && stu && nv0 == 0, nv + " variaciones (sin saber dónde canta: " + nv0 + ") · " + NovaRemix.Arreglo.json(pva.arreglos));
        // 6 · «melódico»: más melodía (arpegios en las subidas y colchones en los fundidos que casan)
        NovaRemix.Opts m0 = new NovaRemix.Opts(), m1 = new NovaRemix.Opts(); m1.melodico = true;
        NovaRemix.Plan pm0 = NovaRemix.plan(copies(b3), m0), pm1 = NovaRemix.plan(copies(b3), m1);
        int mel0 = cuenta(pm0, "arpegio") + cuenta(pm0, "colchon"), mel1 = cuenta(pm1, "arpegio") + cuenta(pm1, "colchon");
        check("melódico: más arpegios y colchones que sin pedirlo", mel1 > mel0 && pm1.melodico && pm1.partitura().contains("\"melodico\":true"), mel0 + " → " + mel1);
        // 7 · la voz: sin voz (todas, si se puede separar) o mantenerla (no se quita en los pasos)
        NovaRemix.Opts v0 = new NovaRemix.Opts(); v0.stems = true; v0.voz = 0;
        NovaRemix.Opts v1 = new NovaRemix.Opts(); v1.stems = true; v1.voz = 1; v1.style = NovaRemix.CHILL;
        NovaRemix.Opts vn = new NovaRemix.Opts(); vn.stems = true; vn.style = NovaRemix.CHILL;
        NovaRemix.Opts vx = new NovaRemix.Opts(); vx.stems = false; vx.voz = 0;
        NovaRemix.Plan pv0 = NovaRemix.plan(copies(b3), v0), pv1 = NovaRemix.plan(copies(b3), v1), pvn = NovaRemix.plan(copies(b3), vn), pvx = NovaRemix.plan(copies(b3), vx);
        boolean allInst = true; for (NovaRemix.Song s2 : pv0.order) if (!s2.inst) allInst = false;
        boolean anyInstX = false; for (NovaRemix.Song s2 : pvx.order) if (s2.inst) anyInstX = true;
        int vzN = 0, vz1 = 0; for (int v : pvn.vz) vzN += v; for (int v : pv1.vz) vz1 += v;
        check("voz: «sin voz» quita la de todas (si se puede separar) y «mantén la voz» no la quita en los pasos", allInst && !anyInstX && vz1 == 0 && vzN > 0, "sin voz " + allInst + " · sin separador " + !anyInstX + " · quitadas en los pasos: " + vzN + " → " + vz1);
        // 8 · la partitura lleva la personalidad, los arreglos y los parones; «escuchar el paso» del corte con parón
        Map<String, Object> pt = (Map<String, Object>) NovaFx.leer(edm.partitura());
        List<Object> pasos = (List<Object>) pt.get("pasos"), arr = (List<Object>) pt.get("arreglos");
        boolean parP = false; for (Object o : pasos) if (Boolean.TRUE.equals(((Map<String, Object>) o).get("paron"))) parP = true;
        int ci = -1; for (int i = 0; i < edm.trans.length; i++) if (edm.paron[i]) { ci = i; break; }
        boolean pvOk = ci < 0;
        if (ci >= 0) { NovaRemix.Plan pv = NovaRemix.preview(edm, ci); renderR(pv, st); pvOk = pv.paron[0] && pv.perso == NovaRemix.EDM && st[2] == 0 && st[1] <= 0.892; }
        check("partitura: con su personalidad, sus arreglos y sus parones; «escuchar el paso» lleva el parón", "edm".equals(pt.get("personalidad")) && arr != null && arr.size() == edm.arreglos.size() && (parP || edm.nParon() == 0) && pvOk,
            "personalidad " + pt.get("personalidad") + " · " + (arr == null ? 0 : arr.size()) + " arreglos · parón en los pasos " + parP);
        // 9 · lo que pides con tus palabras
        String[][] fr = {
            { "Convierte esta pop en techno melódico y mantén la voz", "melodic", "-1", "1", "1", "-1", "Convertir en Melodic Techno y con la voz de cada canción" },
            { "hazme un remix de hip hop sin voz, cortito", "hiphop", "-1", "0", "0", "35", "Hip-Hop, sin voz, solo la música y corto" },
            { "un remix tranquilo y largo, sin efectos", "", "1", "-1", "0", "90", "" },
            { "remix de reguetón pero no le quites la voz", "", "2", "1", "0", "-1", "" },
            { "algo festivalero con mucha energía", "festival", "-1", "-1", "0", "-1", "" },
            { "un edm con mucha energía", "edm", "-1", "-1", "0", "-1", "" },
            { "hazla deep house", "deep", "-1", "-1", "0", "-1", "Convertir en Deep House" },
            { "conviértela en techno industrial, sin voz", "industrial", "-1", "0", "0", "-1", "Convertir en Industrial Techno y sin voz, solo la música" },
            { "pásala a big room", "festival", "-1", "-1", "0", "-1", "Convertir en Festival EDM" },
            { "melodic techno largo", "melodic", "-1", "-1", "1", "90", "Melodic Techno y largo" },
            { "un ambient para dormir", "ambient", "-1", "-1", "0", "-1", "" },
            { "house instrumental", "house", "-1", "0", "0", "-1", "" },
            { "hola nova", "", "-1", "-1", "0", "-1", "" },
        };
        boolean pdOk = true; StringBuilder pd = new StringBuilder();
        for (String[] c : fr) {
            NovaRemix.Pide q = NovaRemix.Pide.de(c[0]);
            boolean ok = q.perso == NovaRemix.persoDe(c[1]) && q.style == Integer.parseInt(c[2]) && q.voz == Integer.parseInt(c[3]) && q.melodico == c[4].equals("1") && (int) q.perSong == Integer.parseInt(c[5]) && (c[6].isEmpty() || q.texto().equals(c[6]));
            if (c[0].equals("hola nova") && q.algo()) ok = false;
            if (c[0].contains("sin efectos") && !q.sinEfectos) ok = false;
            if (!ok) pdOk = false;
            pd.append(ok ? "" : "✗ ").append('«').append(c[0]).append("» → «").append(q.texto()).append("» · ");
        }
        NovaRemix.Opts ap = new NovaRemix.Opts(); NovaRemix.Pide.de("techno melódico sin voz y largo, sin tus sonidos").aplica(ap);
        boolean apOk = ap.perso == NovaRemix.MELODIC && ap.melodico && ap.voz == 0 && ap.perSong == 90 && !ap.novaSynth && ap.novaFx && ap.banda && !ap.convierte;
        // (8.2 beta 2 · «convierte…» y «sin tu banda»)
        NovaRemix.Opts ap2 = new NovaRemix.Opts(); NovaRemix.Pide.de("convierte esta canción en deep house sin tu banda").aplica(ap2);
        if (!(ap2.perso == NovaRemix.DEEP && ap2.convierte && !ap2.banda)) apOk = false;
        check("tus palabras: Nova entiende la personalidad o el estilo, «melódico», la voz, lo largo y «sin efectos»", pdOk && apOk, pd.toString() + (apOk ? "" : " · aplica mal"));
    }

    /** La parte de la energía por encima de 2 kHz, de a a b s (canal izquierdo). */
    static double hiShare(float[] w, double a, double b) {
        NovaAudioEngine.Biquad h = new NovaAudioEngine.Biquad(); h.set(NovaAudioEngine.Biquad.HIGHPASS, 2000, 0.707, 0, SR);
        double eh = 0, ea = 0;
        for (int i = (int) (a * SR); i < Math.min(w.length / 2, (int) (b * SR)); i++) { float x = w[2 * i]; float y = h.l(x); eh += y * y; ea += x * x; }
        return eh / Math.max(1e-12, ea);
    }

    // ---------------------------------------------------------------- 7.0 beta 3 · voces separadas
    /** Un separador de mentira: todo es voz (devuelve el centro tal cual), o nada es voz. Para ver que todo va alineado. */
    static final class FakeSep implements NovaRemix.Separator {
        final boolean all; int runs;
        FakeSep(boolean all) { this.all = all; }
        public int ctx() { return 3072; }
        public int block() { return 254976; }
        public float[] vocals(float[] in) { runs++; float[] o = new float[block() * 2]; if (all) System.arraycopy(in, ctx() * 2, o, 0, block() * 2); return o; }
    }
    static float[] renderSep(NovaRemix.Plan p, NovaRemix.Separator sp, double[] stats, NovaRemix.Renderer[] keepR) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONGS.get(src)), new NovaRemix.Voices()).sep(sp);
        if (keepR != null) keepR[0] = r;
        float[] all = new float[(int) (r.total + SR) * 2], buf = new float[4096 * 2];
        int n = 0; float pk = 0; boolean nan = false;
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; for (int i = 0; i < k * 2; i++) { if (Float.isNaN(buf[i])) nan = true; pk = Math.max(pk, Math.abs(buf[i])); } System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        stats[0] = n / (double) SR; stats[1] = pk; stats[2] = nan ? 1 : 0; stats[3] = n == r.total ? 1 : 0;
        return all;
    }

    static void voces(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== Voces separadas");
        double[] st = new double[8];
        NovaRemix.Renderer[] rr = new NovaRemix.Renderer[1];
        // --- sin el separador, nada cambia: ni mashups ni voces quitadas
        NovaRemix.Plan p0 = NovaRemix.plan(copies(base.subList(0, 3)), new NovaRemix.Opts());
        boolean none = !p0.stems; for (int i = 0; i < p0.trans.length; i++) none &= p0.trans[i] != NovaRemix.MASHUP && p0.vz[i] == 0 && !NovaRemix.sepStep(p0, i);
        check("voces: sin el separador en el móvil, el remix es como siempre", none, ids(p0));
        // --- con él, Nova lo usa sola: algún mashup (entre dos que casan) y sin la voz de la que se va en los fundidos; como mucho en 4 pasos
        StringBuilder sb = new StringBuilder(); boolean autoOk = true; int mash = 0, quita = 0;
        for (int style : new int[] { NovaRemix.FIESTA, NovaRemix.CHILL, NovaRemix.ELECTRO }) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.stems = true; o.style = style; o.perSong = 90;
            NovaRemix.Plan p = NovaRemix.plan(copies(base.subList(0, 3)), o);
            int k = 0;
            for (int i = 0; i < p.trans.length; i++) {
                if (NovaRemix.sepStep(p, i)) k++;
                if (p.trans[i] == NovaRemix.MASHUP) { mash++; if (style == NovaRemix.CHILL || NovaRemix.keyCompat(p.order.get(i).keyOut, p.order.get(i + 1).keyOut) < 0.85 || p.xBars[i] < 4) autoOk = false; }
                if (p.vz[i] == 1) { quita++; if (p.trans[i] != NovaRemix.BLEND && p.trans[i] != NovaRemix.FILTRO) autoOk = false; }
            }
            if (k > 4) autoOk = false;
            sb.append(NovaRemix.SNAME[style]).append(": ").append(ids(p));
            for (int i = 0; i < p.vz.length; i++) if (p.vz[i] == 1) sb.append(" (sin voz en ").append(i).append(')');
            sb.append(" · ");
        }
        check("voces: Nova las usa sola (mashup entre dos que casan, sin la voz de la que se va en fundidos y filtros; como mucho 4 pasos)", autoOk && mash >= 1 && quita >= 1, sb.toString());
        // --- alineado a la muestra: con un separador «todo es voz», un paso personal que deja la música de la que se va
        //     y quita su voz (y la nueva callada) suena a silencio; sin separador, suena la canción
        float[] cv = NovaRemix.shape(NovaRemix.BLEND);
        for (int k = 0; k < 5; k++) { cv[k] = 1; cv[3 * 5 + k] = 0; cv[6 * 5 + k] = 0; cv[7 * 5 + k] = 0; }
        NovaRemix.Opts o1 = new NovaRemix.Opts(); o1.stems = true; o1.order = new int[] { 0, 1, 2 };
        o1.tType = new int[] { NovaRemix.PERSONAL, NovaRemix.ECO }; o1.tBars = new int[] { 8, 1 }; o1.curves = new float[][] { cv, null };
        NovaRemix.Plan p1 = NovaRemix.plan(copies(base.subList(0, 3)), o1);
        FakeSep all = new FakeSep(true);
        float[] w1 = renderSep(p1, all, st, rr);
        double xs = rr[0].decks.get(1).outStart, xe = rr[0].decks.get(0).outBar(p1.order.get(0).body + p1.order.get(0).len);
        double sil = rms(w1, xs + 0.3, xe - 0.3);
        float[] w1b = renderSep(p1, null, st, null);
        double ref = rms(w1b, xs + 0.3, xe - 0.3);
        check("voces: la voz separada va alineada a la muestra (quitar «toda» la voz deja silencio; sin separar, suena)", p1.trans[0] == NovaRemix.PERSONAL && NovaRemix.sepStep(p1, 0) && sil < ref * 0.01 && ref > 0.05 && all.runs >= 2,
            String.format(Locale.US, "%s · paso de %.1f a %.1f s · con «todo es voz» %.5f, sin separar %.4f · %d tandas", ids(p1), xs, xe, sil, ref, all.runs));
        // --- el mashup: la que se va se queda sin voz (con «todo es voz», callada) y de la nueva suena su voz (toda); al
        //     acabar, la nueva entera. Con «nada es voz», al revés: la que se va entera y la nueva callada hasta el final
        NovaRemix.Opts o2 = new NovaRemix.Opts(); o2.stems = true; o2.order = new int[] { 0, 1, 2 };
        o2.tType = new int[] { NovaRemix.MASHUP, NovaRemix.ECO }; o2.tBars = new int[] { 8, 1 };
        NovaRemix.Plan p2 = NovaRemix.plan(copies(base.subList(0, 3)), o2);
        float[] wAll = renderSep(p2, new FakeSep(true), st, rr);
        NovaRemix.Deck dA = rr[0].decks.get(0), dB = rr[0].decks.get(1);
        double ms = dB.outStart, me = dA.outBar(p2.order.get(0).body + p2.order.get(0).len), bt = dA.beatSec;
        double okPk = st[1]; boolean okNan = st[2] == 0 && st[3] == 1;
        float[] wNone = renderSep(p2, new FakeSep(false), st, null);
        // (solo la nueva, para comparar: el mismo plan con la que se va callada en ese tramo no se puede pedir; se compara
        //  con la parte de la nueva que suena justo después, ya entera)
        double allMid = rms(wAll, ms + bt + 0.2, me - 0.2), noneMid = rms(wNone, ms + bt + 0.2, me - 0.2), after = rms(wAll, me + 0.2, me + 4 * bt);
        double aBefore = rms(wNone, ms - 4 * bt, ms - 0.1);
        check("voces: el mashup (con «todo es voz» suena la nueva; con «nada es voz», la que se va) y su música entra al final",
            p2.trans[0] == NovaRemix.MASHUP && p2.xBars[0] >= 4 && okNan && okPk <= 0.892 && allMid > 0.02 && Math.abs(noneMid - aBefore) < aBefore * 0.35 && after > 0.03,
            String.format(Locale.US, "%s · mashup de %.1f a %.1f s · nueva (todo voz) %.4f · la que se va (nada voz) %.4f (antes %.4f) · después %.4f · pico %.3f", ids(p2), ms, me, allMid, noneMid, aBefore, after, okPk));
        writeWav(dir + "/voces-mashup-todovoz.wav", wAll, (int) Math.round(st[0] * SR));
        // --- una canción sin su voz: con «todo es voz», en su parte sola no suena nada
        NovaRemix.Opts o3 = new NovaRemix.Opts(); o3.stems = true; o3.novaSynth = false; o3.order = new int[] { 0, 1, 2 }; o3.noVoz = new boolean[] { false, true, false };
        o3.tType = new int[] { NovaRemix.ECO, NovaRemix.ECO }; o3.tBars = new int[] { 1, 1 };
        NovaRemix.Plan p3 = NovaRemix.plan(copies(base.subList(0, 3)), o3);
        float[] w3 = renderSep(p3, new FakeSep(true), st, rr);
        NovaRemix.Deck d3 = rr[0].decks.get(1);
        double solo = rms(w3, d3.outStart + 3.5, d3.outEnd - 2.5), soloRef = rms(renderSep(p3, null, st, null), d3.outStart + 3.5, d3.outEnd - 2.5);   // (desde 3,5 s: antes suena el eco de la anterior)
        check("voces: una canción «sin voz» (con «todo es voz», callada en su parte; sin separar, suena)", p3.order.get(1).inst && solo < soloRef * 0.02 && soloRef > 0.05,
            String.format(Locale.US, "%.5f / %.4f · %.0f s separados", solo, soloRef, rr[0].sepSecs()));
        // --- «sin la voz de la que se va» en un fundido elegido en la Cabina, y las curvas de la beta 2 (sin voz) siguen valiendo
        NovaRemix.Opts o4 = new NovaRemix.Opts(); o4.stems = true; o4.order = new int[] { 0, 1, 2 };
        o4.tType = new int[] { NovaRemix.BLEND, NovaRemix.PERSONAL }; o4.tBars = new int[] { 8, 8 }; o4.tVoz = new int[] { 1, -1 };
        o4.curves = new float[][] { null, java.util.Arrays.copyOf(NovaRemix.shape(NovaRemix.FILTRO), 30) };
        NovaRemix.Plan p4 = NovaRemix.plan(copies(base.subList(0, 3)), o4);
        float[] w4 = renderSep(p4, new FakeSep(true), st, rr);
        check("voces: «sin la voz de la que se va» en un fundido elegido, y unas curvas de la beta 2 (sin voz) siguen valiendo",
            p4.trans[0] == NovaRemix.BLEND && p4.vz[0] == 1 && NovaRemix.sepStep(p4, 0) && p4.trans[1] == NovaRemix.PERSONAL && !NovaRemix.sepStep(p4, 1) && st[2] == 0 && st[3] == 1 && st[1] <= 0.892,
            ids(p4) + String.format(Locale.US, " · pico %.3f · %.0f s separados", st[1], rr[0].sepSecs()));
        // --- escuchar un paso con voces: lleva lo mismo
        NovaRemix.Plan pv = NovaRemix.preview(p2, 0);
        renderSep(pv, new FakeSep(true), st, rr);
        check("voces: «escuchar el paso» de un mashup lo hace con las voces separadas", pv.trans[0] == NovaRemix.MASHUP && pv.stems && rr[0].sepRuns() > 0 && st[0] < 75,
            String.format(Locale.US, "%.0f s · %d tandas", st[0], rr[0].sepRuns()));
    }

    // ---------------------------------------------------------------- 8.0 fase 6 · las 4 pistas
    /** Un separador de 4 pistas de mentira: todo es una pista (0 voz, 1 batería, 2 bajo) o nada (-1: todo es «resto»). */
    static final class FakeStems implements NovaRemix.Stems {
        final int all; int runs, asked;
        FakeStems(int all) { this.all = all; }
        public int ctx() { return 8192; }
        public int block() { return 506880; }
        public int puede() { return 7; }
        public float[] vocals(float[] in) { return stems(in, NovaRemix.P_VOZ)[0]; }
        public float[][] stems(float[] in, int need) {
            runs++; asked |= need;
            float[][] o = new float[3][];
            for (int k = 0; k < 3; k++) if ((need & (1 << k)) != 0) { o[k] = new float[block() * 2]; if (all == k) System.arraycopy(in, ctx() * 2, o[k], 0, block() * 2); }
            return o;
        }
    }
    /** Una canción callada (con su duración: lee ceros). */
    static final class Mute implements NovaAudioEngine.Decoder {
        final Dec d; Mute(Dec d) { this.d = d; }
        public int sampleRate() { return d.sampleRate(); }
        public int channels() { return d.channels(); }
        public long durationUs() { return d.durationUs(); }
        public int read(float[] dst, int max) { int k = d.read(dst, max); if (k > 0) java.util.Arrays.fill(dst, 0, k * 2, 0f); return k; }
        public void seekUs(long us) { d.seekUs(us); }
        public void close() { }
    }
    /** Como renderSep, con algunas canciones calladas (para oír cada una sola en el mismo plan). */
    static float[] renderM(NovaRemix.Plan p, NovaRemix.Separator sp, Set<String> mute, double[] stats, NovaRemix.Renderer[] keepR) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> mute.contains(src) ? new Mute(new Dec(SONGS.get(src))) : new Dec(SONGS.get(src)), new NovaRemix.Voices()).sep(sp);
        if (keepR != null) keepR[0] = r;
        float[] all = new float[(int) (r.total + SR) * 2], buf = new float[4096 * 2];
        int n = 0; float pk = 0; boolean nan = false;
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; for (int i = 0; i < k * 2; i++) { if (Float.isNaN(buf[i])) nan = true; pk = Math.max(pk, Math.abs(buf[i])); } System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        stats[0] = n / (double) SR; stats[1] = pk; stats[2] = nan ? 1 : 0; stats[3] = n == r.total ? 1 : 0;
        return all;
    }
    static double rmsDiff(float[] x, float[] y, double a, double b) {
        int i0 = Math.max(0, (int) (a * SR)), i1 = Math.min(Math.min(x.length, y.length) / 2, (int) (b * SR)); double e = 0;
        for (int i = i0; i < i1; i++) { double l = x[2 * i] - y[2 * i], r = x[2 * i + 1] - y[2 * i + 1]; e += l * l + r * r; }
        return Math.sqrt(e / Math.max(1, 2 * (i1 - i0)));
    }

    static void fase6(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.0 fase 6 · las 4 pistas");
        double[] st = new double[5];
        NovaRemix.Renderer[] rr = new NovaRemix.Renderer[1];
        // 1 · sin los modelos de batería y bajo, nada cambia
        NovaRemix.Opts o0 = new NovaRemix.Opts(); o0.perSong = 90;
        NovaRemix.Plan p0 = NovaRemix.plan(copies(base.subList(0, 4)), o0);
        check("pistas: sin los modelos, ni pasos por pistas ni nada que separar", !p0.pistas && p0.nPistas() == 0 && (NovaRemix.sepNeed(p0) & (NovaRemix.P_BAT | NovaRemix.P_BAJ)) == 0, ids(p0));
        // 2 · con ellos, Nova los usa sola: en fundidos de 8 compases o más, como mucho 3; no en chill, ambient ni hip-hop
        StringBuilder sb = new StringBuilder(); boolean autoOk = true; int tot = 0;
        for (int[] c : new int[][] { { NovaRemix.FIESTA, -1 }, { NovaRemix.ELECTRO, -1 }, { NovaRemix.FIESTA, NovaRemix.TECHNO }, { NovaRemix.CHILL, -1 }, { NovaRemix.FIESTA, NovaRemix.AMBIENT }, { NovaRemix.FIESTA, NovaRemix.HIPHOP } }) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.pistas = true; o.style = c[0]; o.perso = c[1]; o.perSong = 90; o.banda = false;
            NovaRemix.Plan p = NovaRemix.plan(copies(base), o);
            int k = p.nPistas();
            for (int i = 0; i < p.pt.length; i++) if (p.pt[i] == 1 && (p.trans[i] != NovaRemix.BLEND || p.xBars[i] < 8)) autoOk = false;
            boolean none = c[0] == NovaRemix.CHILL || c[1] == NovaRemix.AMBIENT || c[1] == NovaRemix.HIPHOP;
            if (k > 3 || (none && k > 0)) autoOk = false;
            if (!none) tot += k;
            sb.append(c[1] >= 0 ? NovaRemix.PNAME[c[1]] : NovaRemix.SNAME[c[0]]).append(": ").append(ids(p)).append(" · ").append(k).append(" por pistas · ");
        }
        check("pistas: Nova mezcla por pistas sola (fundidos de 8 compases o más, como mucho 3; no en chill, ambient ni hip-hop)", autoOk && tot >= 1, sb.toString());
        // 3 · el paso por pistas, alineado a la muestra (con separadores de mentira y cada canción sola en el mismo plan)
        NovaRemix.Opts o1 = new NovaRemix.Opts(); o1.pistas = true; o1.novaSynth = false; o1.novaFx = false; o1.arreglos = false; o1.order = new int[] { 0, 1, 2 };
        o1.tType = new int[] { NovaRemix.BLEND, NovaRemix.ECO }; o1.tBars = new int[] { 8, 1 };
        NovaRemix.Plan p1 = NovaRemix.plan(copies(base.subList(0, 3)), o1);
        String idA = p1.order.get(0).src, idB = p1.order.get(1).src;
        Set<String> none = new HashSet<>(), onlyA = new HashSet<>(Collections.singletonList(idB)), onlyB = new HashSet<>(Collections.singletonList(idA));
        FakeStems fb = new FakeStems(2);
        float[] wBaj = renderM(p1, fb, none, st, rr);
        boolean clean = st[2] == 0 && st[3] == 1 && st[1] <= 0.892;
        NovaRemix.Deck dA = rr[0].decks.get(0), dB = rr[0].decks.get(1);
        NovaRemix.Song a = p1.order.get(0);
        double t0 = dB.outStart, sw = dA.outBar(a.body + a.len - p1.xBars[0] / 2), aEnd = dA.outBar(a.body + a.len), r1 = sw + (aEnd - sw) * 0.5;
        float[] wA = renderM(p1, new FakeStems(2), onlyA, st, null), wB = renderM(p1, new FakeStems(2), onlyB, st, null);
        double e1 = rmsDiff(wBaj, wA, t0 + 0.3, sw - 0.3), e1r = rms(wA, t0 + 0.3, sw - 0.3);
        double e2 = rmsDiff(wBaj, wB, sw + 0.3, aEnd - 0.3), e2r = rms(wB, sw + 0.3, aEnd - 0.3);
        check("pistas: con «todo es bajo», antes de la mitad suena solo la que se va y después solo la que entra (los bajos se cambian de verdad)",
            p1.pt[0] == 1 && p1.trans[0] == NovaRemix.BLEND && clean && e1 < e1r * 0.02 && e2 < e2r * 0.02 && e1r > 0.03 && e2r > 0.03 && (fb.asked & NovaRemix.P_VOZ) == 0,
            String.format(Locale.US, "%s · paso de %.1f a %.1f s (mitad %.1f) · diferencia %.5f/%.4f y %.5f/%.4f · %d tandas, pide %d", ids(p1), t0, aEnd, sw, e1, e1r, e2, e2r, fb.runs, fb.asked));
        float[] wBat = renderM(p1, new FakeStems(1), none, st, null), wBatA = renderM(p1, new FakeStems(1), onlyA, st, null), wBatB = renderM(p1, new FakeStems(1), onlyB, st, null);
        double e3 = rms(wBatB, t0 + 1.0, sw - 0.3), e3d = rmsDiff(wBat, wBatA, t0 + 1.0, sw - 0.3);
        check("pistas: con «todo es batería», la que entra ya suena desde el principio del paso (entra por su batería)", e3 > 0.02 && e3d > 0.02,
            String.format(Locale.US, "la nueva sola %.4f · lo que añade %.4f", e3, e3d));
        float[] wNada = renderM(p1, new FakeStems(-1), none, st, null), wNadaB = renderM(p1, new FakeStems(-1), onlyB, st, null);
        double e4 = rms(wNadaB, t0 + 0.3, sw - 0.3), e5 = rmsDiff(wNada, wNadaB, r1 + 0.3, aEnd - 0.3), e5r = rms(wNadaB, r1 + 0.3, aEnd - 0.3);
        check("pistas: con «todo es resto», la que entra calla hasta la mitad y de la que se va no queda nada al final (su resto se va antes)",
            e4 < 0.002 && e5 < e5r * 0.02 && e5r > 0.03, String.format(Locale.US, "nueva antes de la mitad %.5f · al final %.5f/%.4f", e4, e5, e5r));
        writeWav(dir + "/pistas-paso-todobajo.wav", wBaj, (int) Math.round(st[0] * SR));
        // sin separador (si no se pudo abrir), el paso suena como un fundido: la nueva no se queda callada
        float[] wNull = renderM(p1, null, none, st, null), wNullA = renderM(p1, null, onlyA, st, null);
        double e6 = rmsDiff(wNull, wNullA, t0 + 1.0, sw - 0.3);
        check("pistas: si no se puede separar, el paso suena igual (la nueva entra entera, sin silencios)", e6 > 0.02 && st[2] == 0, String.format(Locale.US, "%.4f", e6));
        // 4 · la rotura por pistas: con «todo es batería», en la rotura no queda nada; con «todo es resto», suena entera
        NovaRemix.Opts o2 = new NovaRemix.Opts(); o2.pistas = true; o2.novaSynth = false; o2.novaFx = false; o2.style = NovaRemix.FIESTA; o2.perSong = 90;
        NovaRemix.Plan p2 = NovaRemix.plan(copies(base.subList(0, 3)), o2);
        NovaRemix.Arreglo rot = null; for (NovaRemix.Arreglo ar : p2.arreglos) if (ar.t.equals("rotura")) { rot = ar; break; }
        boolean rotOk = rot != null && (NovaRemix.sepNeed(p2) & NovaRemix.P_BAT) != 0;
        String rotInfo = rot == null ? "sin rotura: " + ids(p2) : "";
        if (rot != null) {
            float[] wr = renderM(p2, new FakeStems(1), none, st, rr);
            NovaRemix.Deck d = rr[0].decks.get(rot.pista);
            double ra = d.outBarF(d.s.body + rot.compas), rb = d.outBarF(d.s.body + rot.compas + rot.compases);
            float[] wrN = renderM(p2, new FakeStems(-1), none, st, null), wr0 = renderM(p2, null, none, st, null);
            double in = rms(wr, ra + 0.5 * d.beatSec + 0.2, rb - 0.2), ref = rms(wr0, ra + 0.5 * d.beatSec + 0.2, rb - 0.2), back = rms(wr, rb + 0.1, rb + 2 * d.beatSec);
            double nada = rmsDiff(wrN, wr0, ra + 0.2, rb - 0.2);
            rotOk &= in < ref * 0.05 && ref > 0.03 && back > 0.03 && nada < ref * 0.02;
            rotInfo = String.format(Locale.US, "rotura en la %d, de %.1f a %.1f s · con «todo es batería» %.5f (entera %.4f), vuelve %.4f · «todo es resto» difiere %.5f · sin filtro: %b",
                rot.pista, ra, rb, in, ref, back, nada, !p2.partitura().contains("paso_alto\",\"p\":{\"frec\":20,\"reso\":0.35"));
        }
        check("pistas: la rotura por pistas se queda sin batería ni bajo (sin filtro) y vuelven al acabar", rotOk, rotInfo);
        // 5 · el volumen de las pistas de una canción: solo su batería (con «todo es bajo», callada; con «todo es batería», entera)
        NovaRemix.Opts o3 = new NovaRemix.Opts(); o3.pistas = true; o3.novaSynth = false; o3.novaFx = false; o3.arreglos = false; o3.order = new int[] { 0, 1, 2 };
        o3.tType = new int[] { NovaRemix.ECO, NovaRemix.ECO }; o3.tBars = new int[] { 1, 1 }; o3.niveles = new float[][] { null, { 0, 1, 0, 0 }, { 1, 1, 1, 1 } };
        NovaRemix.Plan p3 = NovaRemix.plan(copies(base.subList(0, 3)), o3);
        float[] w3 = renderM(p3, new FakeStems(2), none, st, rr);
        NovaRemix.Deck d3 = rr[0].decks.get(1);
        double sa = d3.outStart + 3.5, sb2 = d3.outEnd - 2.5;
        float[] w3b = renderM(p3, new FakeStems(1), none, st, null), w3n = renderM(p3, null, none, st, null);
        double q1 = rms(w3, sa, sb2), q2 = rmsDiff(w3b, w3n, sa, sb2), q0 = rms(w3n, sa, sb2);
        check("pistas: el volumen de las pistas de una canción (solo su batería —solo hay que separar la batería—: con «todo es bajo» callada, con «todo es batería» entera)",
            p3.order.get(1).lv != null && p3.order.get(2).lv == null && NovaRemix.lvNeed(p3.order.get(1).lv) == NovaRemix.P_BAT && q1 < q0 * 0.02 && q2 < q0 * 0.02 && q0 > 0.05,
            String.format(Locale.US, "%.5f · %.5f / %.4f · %.0f s separados", q1, q2, q0, rr[0].sepSecs()));
        // 6 · escuchar una pista sola: 8 compases de su trozo con solo esa pista (con «todo es batería»: la batería es
        //     la canción entera y el bajo, nada)
        NovaRemix.Plan so1 = NovaRemix.solo(p1, 1, 1), so2 = NovaRemix.solo(p1, 1, 2);
        float[] ws1 = renderM(so1, new FakeStems(1), none, st, rr);
        double sd1 = st[0];
        NovaRemix.Deck ds = rr[0].decks.get(0);
        float[] ws2 = renderM(so2, new FakeStems(1), none, st, null), ws0 = renderM(so1, null, none, st, null);
        double u1 = rms(ws1, 0.5, ds.outEnd - 0.5), u2 = rms(ws2, 0.5, ds.outEnd - 0.5), u0 = rms(ws0, 0.5, ds.outEnd - 0.5);
        check("pistas: escuchar una pista sola (8 compases: con «todo es batería», la batería suena y el bajo calla)",
            so1.order.size() == 1 && so1.order.get(0).len <= 8 && NovaRemix.sepNeed(so1) == NovaRemix.P_BAT && NovaRemix.sepNeed(so2) == NovaRemix.P_BAJ && u1 > 0.05 && u2 < u1 * 0.02 && sd1 < 30 && st[2] == 0,
            String.format(Locale.US, "%.1f s · batería %.4f · bajo %.5f · sin separar %.4f", sd1, u1, u2, u0));
        // 7 · escuchar el paso por pistas lo hace por pistas; la partitura y la información lo dicen
        NovaRemix.Plan pv = NovaRemix.preview(p1, 0);
        FakeStems fv = new FakeStems(2);
        renderM(pv, fv, none, st, null);
        String pt = p1.partitura(), inf = p1.info();
        check("pistas: «escuchar el paso» lo hace por pistas, y la partitura y la información lo dicen",
            pv.pt[0] == 1 && pv.pistas && fv.runs > 0 && pt.contains("\"porPistas\":true") && pt.contains("\"cuatroPistas\":true") && inf.contains("\"pasosPistas\":1") && p3.partitura().contains("\"niveles\":[0,1,0,0]"),
            String.format(Locale.US, "%d tandas · %s", fv.runs, inf.substring(Math.max(0, inf.indexOf("\"pistas\":true")))));
    }
    // ---------------------------------------------------------------- 8.0 fase 7 · el mastering
    static void fase7(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.0 fase 7 · revisión completa y mastering");
        NovaRemix.Opts o = new NovaRemix.Opts(); o.perSong = 60;
        NovaRemix.Plan p = NovaRemix.plan(copies(base.subList(0, 4)), o);
        check("mastering: viene puesto (a -14 LUFS) y va en la partitura", p.master && Math.abs(p.masterLufs + 14) < 1e-9 && p.partitura().contains("\"mastering\":{\"on\":true,\"lufs\":-14.00,\"techo\":-1}") && p.info().contains("\"master\":true"), "");
        // 1 · en crudo sale lo mismo que antes del limitador: igual de largo y sin el realce
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONGS.get(src)), voices(p.T, p.order.size()));
        r.crudo = true;
        File c = new File(dir, "remix-crudo.pcm");
        NovaMaster.Mide antes = new NovaMaster.Mide(false);
        long n = 0; float pk = 0; float[] buf = new float[4096 * 2];
        try (NovaMaster.Escritor w = new NovaMaster.Escritor(c)) {
            int k; while ((k = r.read(buf, 4096)) >= 0) { antes.push(buf, k); w.write(buf, k); n += k; for (int i = 0; i < 2 * k; i++) pk = Math.max(pk, Math.abs(buf[i])); }
        }
        r.close();
        NovaMaster.Tramos t = r.tramos();
        boolean orden = true; for (int i = 0; i < t.n; i++) { if (t.acaba[i] < t.manda[i]) orden = false; if (i > 0 && (t.pasoZ[i] < t.pasoA[i] - 1e-6 || t.manda[i] < t.manda[i - 1])) orden = false; }
        check("mastering: en crudo sale entero (sin el retraso del limitador) y con sus tramos en orden", n == r.total && orden && t.n == p.order.size(),
            n + " de " + r.total + " tramas · pico crudo " + String.format(Locale.US, "%.2f", 20 * Math.log10(pk)) + " dB · manda " + Arrays.toString(t.manda));
        // 2 · Nova decide, lo ajusta y lo toca: -14 LUFS (±0,6) y nada por encima de -1 dBTP
        NovaMaster.Ajuste a = NovaMaster.decide(antes, t, p.masterLufs, -1);
        NovaMaster.ajusta(c, a, null, null);
        NovaMaster.Mide d = new NovaMaster.Mide(true);
        File wf = new File(dir, "remix-master.wav"), ff = new File(dir, "remix-master.flac");
        try (NovaMaster.Toca tc = new NovaMaster.Toca(c, a, d); NovaMaster.Wav w = new NovaMaster.Wav(wf)) { NovaMaster.vuelca(tc, w, null, null, 0); }
        String inf = NovaMaster.informe(a, d, NovaRemix.revisaPartitura(p));
        System.out.println("  revisión: " + inf);
        check("mastering: el remix sale a -14 LUFS (±0,6) y con los picos reales por debajo de -1 dBTP", Math.abs(d.lufs() + 14) <= 0.6 && d.tpDb() <= -0.98 && d.overs == 0,
            String.format(Locale.US, "%.2f LUFS · %.2f dBTP · antes %.2f LUFS y pico %.2f dB · %d vueltas", d.lufs(), d.tpDb(), a.lufsAntes, a.picoAntes, a.vueltas));
        check("mastering: la revisión lleva lo de la partitura (ritmo y tono) y una nota", inf.contains("\"partitura\":{\"T\":") && inf.matches(".*\"nota\":\"(bien|corregido|saltos)\".*"), "");
        // 3 · y en FLAC sale lo mismo que en WAV (las mismas tramas)
        try (NovaMaster.Toca tc = new NovaMaster.Toca(c, a, null); NovaMaster.Flac w = new NovaMaster.Flac(ff, "Nova Remix", "Nova")) { NovaMaster.vuelca(tc, w, null, null, 0); }
        check("mastering: en FLAC ocupa menos que en WAV", ff.length() > 1000 && ff.length() < wf.length() * 0.9, (ff.length() / 1024) + " KB frente a " + (wf.length() / 1024) + " KB");
        // 4 · lo que pides con palabras: «sin mastering» y «con volumen de club»
        NovaRemix.Pide q0 = NovaRemix.Pide.de("hazlo sin mastering"), q2 = NovaRemix.Pide.de("techno para el club, que suene más alto");
        NovaRemix.Opts o2 = new NovaRemix.Opts(); q2.aplica(o2); NovaRemix.Opts o0 = new NovaRemix.Opts(); q0.aplica(o0);
        check("mastering: «sin mastering» lo quita y «para el club» lo sube a -9 LUFS", !o0.master && o2.master && o2.masterLufs == -9 && q2.texto().toLowerCase().contains("volumen de club") && q0.texto().toLowerCase().contains("sin mastering"), q0.texto() + " · " + q2.texto());
        c.delete();
    }


    // ---------------------------------------------------------------- 8.2 beta 1 · Nova entiende la canción
    /**
     * Una canción de prueba «de estudio»: la música abierta a los lados (cada nota del acorde a un lado, los platillos y la
     * caja distintos en cada lado, la melodía a la derecha; el bombo y el bajo, graves, en el centro) y una voz en el
     * centro (un zumbido con formantes de vocal, una sílaba por golpe) en sus estrofas y estribillos, 6 compases de cada
     * 8. Se sabe dónde canta (canta[] por compás) y sus acordes (acorde[] por compás: 0–11 mayor, 12–23 menor).
     */
    static final class Wide {
        final String id; final double bpm, off; final int root; final boolean minor; final float[] st; final int frames;
        final boolean[] canta; final int[] acorde; final int bars;
        Wide(String id, double bpm, int root, boolean minor, double off, long seed) {
            this.id = id; this.bpm = bpm; this.root = root; this.minor = minor; this.off = off;
            int nb = 0; for (int q : PARTS) nb += q; bars = nb;
            double beat = 60 / bpm;
            frames = (int) ((off + nb * 4 * beat + 1.5) * SR);
            st = new float[frames * 2]; canta = new boolean[nb]; acorde = new int[nb];
            Random rnd = new Random(seed);
            int[] scale = minor ? new int[] { 0, 2, 3, 5, 7, 8, 10 } : new int[] { 0, 2, 4, 5, 7, 9, 11 };
            int bar = 0;
            for (int pi = 0; pi < PARTS.length; pi++) {
                String k = KIND[pi];
                for (int b = 0; b < PARTS[pi]; b++, bar++) {
                    double t0 = off + bar * 4 * beat;
                    int chord = (bar % 4 == 0) ? 0 : (bar % 4 == 1) ? 5 : (bar % 4 == 2) ? 3 : 4;
                    int r0 = root + scale[chord % 7], r1 = root + scale[(chord + 2) % 7] + ((chord + 2) >= 7 ? 12 : 0), r2 = root + scale[(chord + 4) % 7] + ((chord + 4) >= 7 ? 12 : 0);
                    int third = ((r1 - r0) % 12 + 12) % 12;
                    acorde[bar] = (third == 4 ? 0 : 12) + (r0 % 12);
                    // el acorde: la raíz y la quinta a la izquierda, la tercera a la derecha
                    tone(t0, 4 * beat, mtof(r0 + 12), 0.05, 0, 0.3, 0.3); tone(t0, 4 * beat, mtof(r2 + 12), 0.035, 0, 0.3, 0.3);
                    tone(t0, 4 * beat, mtof(r1 + 12), 0.05, 1, 0.3, 0.3);
                    boolean drums = !k.equals("intro") && !k.equals("final"), big = k.equals("estribillo");
                    for (int q = 0; q < 4; q++) {
                        double tb = t0 + q * beat;
                        if (drums) kick(tb, big ? 0.9 : 0.6);
                        if (big && (q == 1 || q == 3)) { noise(tb, 0.16, 0.3, 0.06, 0.85, rnd, 0); noise(tb, 0.16, 0.3, 0.06, 0.85, rnd, 1); tone(tb, 0.15, 190, 0.12, 2, 0.002, 0.1); }
                        if (big || !drums) { noise(tb + beat / 2, 0.05, big ? 0.12 : 0.05, 0.015, 0.5, rnd, 0); noise(tb + beat / 2, 0.05, big ? 0.12 : 0.05, 0.015, 0.5, rnd, 1); }
                        if (drums) { tone(tb, beat * 0.45, mtof(r0 - 24), big ? 0.22 : 0.16, 2, 0.005, 0.05); tone(tb + beat / 2, beat * 0.45, mtof(r0 - 24), big ? 0.18 : 0.12, 2, 0.005, 0.05); }
                        if (big) saw(tb, beat * 0.9, mtof(root + 12 + scale[(chord + q * 2) % 7]), 0.05, 1);
                    }
                    // la voz, en el centro (6 compases de cada 8 de sus estrofas y estribillos)
                    if ((k.equals("estrofa") || k.equals("estribillo")) && bar % 8 < 6) {
                        canta[bar] = true;
                        // (canta notas del acorde, como casi siempre: la raíz, la tercera y la quinta)
                        for (int q = 0; q < 4; q++) { int dg = chord + 2 * (q % 3); voice(t0 + q * beat, beat * 0.92, mtof(root + scale[dg % 7] + (dg >= 7 ? 12 : 0) - 12 + (big ? 12 : 0)), big ? 0.30 : 0.25, seed * 31 + bar * 4 + q); }
                    }
                }
            }
        }
        static double mtof(int m) { return 440 * Math.pow(2, (m - 69) / 12.0); }
        /** ch: 0 izquierda, 1 derecha, 2 los dos (el centro). */
        void tone(double t, double d, double f, double a, int ch, double atk, double rel) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, env = Math.min(1, tt / Math.max(1e-4, atk)) * Math.min(1, (d - tt) / rel);
                float v = (float) (a * env * Math.sin(2 * Math.PI * f * tt));
                if (ch != 1) st[2 * (s + i)] += v; if (ch != 0) st[2 * (s + i) + 1] += v;
            }
        }
        void saw(double t, double d, double f, double a, int ch) {
            int s = (int) (t * SR), n = (int) (d * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, env = Math.min(1, tt / 0.01) * Math.min(1, (d - tt) / 0.05), ph = (f * tt) % 1;
                float v = (float) (a * env * (2 * ph - 1));
                if (ch != 1) st[2 * (s + i)] += v; if (ch != 0) st[2 * (s + i) + 1] += v;
            }
        }
        void kick(double t, double a) {
            int s = (int) Math.round(t * SR), n = (int) (0.3 * SR);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, ph = 2 * Math.PI * (48 * tt + 90 * 0.04 * (1 - Math.exp(-tt / 0.04)));
                float v = (float) (a * Math.sin(ph) * Math.exp(-tt / 0.12) * Math.min(1, tt / 0.003));
                st[2 * (s + i)] += v; st[2 * (s + i) + 1] += v;
            }
        }
        /** Un ruido (caja o platillo) en un solo lado: cada lado con el suyo. */
        void noise(double t, double d, double a, double dec, double hpk, Random r, int ch) {
            int s = (int) (t * SR), n = (int) (d * SR); double hp = 0, prev = 0;
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, x = r.nextGaussian() * 0.5; hp = hpk * (hp + x - prev); prev = x;
                st[2 * (s + i) + ch] += (float) (a * hp * Math.exp(-tt / dec));
            }
        }
        /** Una sílaba cantada (igual en los dos lados): un zumbido a f, con vibrato y dos formantes que se mueven. */
        void voice(double t, double d, double f0, double a, long seed) {
            int s = (int) (t * SR), n = (int) (d * SR); Random rnd = new Random(seed);
            double ph = 0, b1 = 0, b2 = 0, c1 = 0, c2 = 0, vw = rnd.nextDouble();
            double fA0 = 600 + 300 * vw, fB0 = 1100 + 900 * (1 - vw);
            for (int i = 0; i < n && s + i < frames; i++) {
                double tt = i / (double) SR, f = f0 * (1 + 0.015 * Math.sin(2 * Math.PI * 5.5 * tt));
                ph += f / SR; double sw = 2 * (ph % 1) - 1 + rnd.nextGaussian() * 0.04;
                double u = tt / d, fA = fA0 + 150 * u, fB = fB0 - 250 * u, rA = 0.985, rB = 0.98;
                double yA = sw + 2 * rA * Math.cos(2 * Math.PI * fA / SR) * b1 - rA * rA * b2; b2 = b1; b1 = yA;
                double yB = sw + 2 * rB * Math.cos(2 * Math.PI * fB / SR) * c1 - rB * rB * c2; c2 = c1; c1 = yB;
                double env = Math.min(1, tt / 0.03) * Math.min(1, (d - tt) / 0.05);
                float v = (float) (a * env * (yA * 0.012 + yB * 0.008));
                st[2 * (s + i)] += v; st[2 * (s + i) + 1] += v;
            }
        }
        double barSec() { return 4 * 60 / bpm; }
        /** Si canta en el instante t de la canción (s). */
        boolean cantaEn(double t) { int b = (int) Math.floor((t - off) / barSec()); return b >= 0 && b < bars && canta[b]; }
        /** Los dos lados a 11 025 Hz (como los saca el análisis de la app: la media de cada 4). */
        float[][] lr11() { int n = frames / 4; float[] l = new float[n], r = new float[n]; for (int i = 0; i < n; i++) { double a = 0, b = 0; for (int k = 0; k < 4; k++) { a += st[2 * (4 * i + k)]; b += st[2 * (4 * i + k) + 1]; } l[i] = (float) (a / 4); r[i] = (float) (b / 4); } return new float[][] { l, r }; }
    }
    static final Map<String, Wide> WIDE = new LinkedHashMap<>();
    static final class DecW implements NovaAudioEngine.Decoder {
        final Wide s; int frame;
        DecW(Wide s) { this.s = s; }
        public int sampleRate() { return SR; }
        public int channels() { return 2; }
        public long durationUs() { return (long) (s.frames * 1e6 / SR); }
        public int read(float[] dst, int max) { if (frame >= s.frames) return -1; int n = Math.min(max, s.frames - frame); System.arraycopy(s.st, frame * 2, dst, 0, n * 2); frame += n; return n; }
        public void seekUs(long us) { frame = (int) Math.min(s.frames, Math.round(us / 1e6 * SR)); }
        public void close() { }
    }
    /** Hace el remix de las canciones «de estudio» (sin guardarlo): el Renderer, ya leído entero, y lo que dura (s). */
    static NovaRemix.Renderer renderW(NovaRemix.Plan p, NovaRemix.Voices vz, double[] st) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new DecW(WIDE.get(src)), vz == null ? new NovaRemix.Voices() : vz);
        float[] buf = new float[4096 * 2]; long n = 0; float pk = 0; boolean nan = false;
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; for (int i = 0; i < k * 2; i++) { float v = buf[i]; if (v != v) nan = true; pk = Math.max(pk, Math.abs(v)); } n += k; }
        st[0] = n / (double) SR; st[1] = pk; st[2] = nan ? 1 : 0; st[3] = n == r.total ? 1 : 0;
        return r;
    }
    /** Lo que se oye cantar de verdad en el remix en t (s): alguna que suena (con su volumen, su voz y su filtro) canta ahí. */
    static boolean cantaDeVerdad(NovaRemix.Renderer r, double t) {
        for (NovaRemix.Deck d : r.decks) {
            if (d.ib == null || t < d.outStart || t > d.outEnd || d.noVox) continue;
            if (d.gain.at(t) * d.vox.at(t) < 0.2 || d.lp.at(t) < 1500) continue;
            Wide w = WIDE.get(d.s.id); if (w != null && w.cantaEn(d.inAt(t))) return true;
        }
        return false;
    }
    /** Si canta en el compás k (con decimales) del análisis de s. */
    static boolean cantaBar(NovaRemix.Song s, double k) { Wide w = WIDE.get(s.id); return w != null && w.cantaEn(s.tBar(k)); }
    /** La frecuencia de la voz (Hz) por autocorrelación, en 0,1 s de x (un canal o el izquierdo de un estéreo) desde a (s). */
    static double f0(float[] x, int sr, boolean stereo, double a) {
        int n = (int) (0.1 * sr), s0 = (int) (a * sr), lo = sr / 500, hi = sr / 70; double best = -1;
        double[] rr = new double[hi + 1];
        for (int lag = lo; lag <= hi; lag++) {
            double c = 0, e1 = 0, e2 = 0;
            for (int i = 0; i < n; i++) { int p = s0 + i, q = p + lag; float u = stereo ? x[2 * p] : x[p], v = stereo ? x[2 * q] : x[q]; c += u * v; e1 += u * u; e2 += v * v; }
            rr[lag] = c / Math.sqrt(e1 * e2 + 1e-12); best = Math.max(best, rr[lag]);
        }
        // (el primer pico que llega casi al mejor: así no se va a la octava de abajo)
        for (int lag = lo + 1; lag < hi; lag++) if (rr[lag] >= 0.9 * best && rr[lag] >= rr[lag - 1] && rr[lag] >= rr[lag + 1]) return sr / (double) lag;
        return 0;
    }
    /** Una voz de prueba sin vibrato (para medir su tono). */
    static float[] steadyVoice(double sec, double f0) {
        int r = 22050, n = (int) ((sec + 0.4) * r); float[] o = new float[n]; double ph = 0, b1 = 0, b2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) r - 0.2; if (t < 0 || t > sec) continue;
            ph += f0 / r; double sw = 2 * (ph % 1) - 1, rA = 0.97;
            double y = sw + 2 * rA * Math.cos(2 * Math.PI * 800 / r) * b1 - rA * rA * b2; b2 = b1; b1 = y;
            o[i] = (float) (y * 0.02 * Math.min(1, t / 0.03) * Math.min(1, (sec - t) / 0.05));
        }
        return o;
    }

    static void nova82(List<NovaRemix.Song> pristine, String dir) throws Exception {
        System.out.println("\n== 8.2 beta 1 · Nova entiende la canción (dónde canta, sus acordes), el remix por partes y su voz en los huecos");
        WIDE.put("wa", new Wide("wa", 120, 57, true, 0.4, 101));    // La menor
        WIDE.put("wb", new Wide("wb", 124, 60, false, 0.7, 102));   // Do mayor
        WIDE.put("wc", new Wide("wc", 127, 64, true, 0.2, 103));    // Mi menor
        int[] keys = { 21, 0, 16 }; double[] energy = { 0.6, 0.7, 0.8 };
        List<NovaRemix.Song> ws = new ArrayList<>();
        StringBuilder mi = new StringBuilder(), ai = new StringBuilder(), ei = new StringBuilder(); boolean mapOk = true, acOk = true, entOk = true;
        int wi = 0;
        for (Wide w : WIDE.values()) {
            float[] mono = new float[w.frames / 4];
            float[][] lr = w.lr11();
            for (int i = 0; i < mono.length; i++) mono[i] = (lr[0][i] + lr[1][i]) / 2;
            NovaRemix.Song a = NovaRemix.analyze(w.id, w.id, "Canción " + w.id.toUpperCase(), mono, 11025, 0, Double.NaN, keys[wi], energy[wi]);
            wi++;
            long t0 = System.nanoTime();
            a.vt = NovaEscucha.voz(lr[0], lr[1], 11025);
            long ms = (System.nanoTime() - t0) / 1000000;
            // el mapa frente a lo de verdad (cada cuarto de segundo, sin el final mudo)
            int ok = 0, tot = 0;
            if (a.vt != null) for (int k = 0; k < a.vt.length; k++) {
                double tm = (k + 0.5) * NovaEscucha.PASO; if (tm > w.off + w.bars * w.barSec()) break;
                boolean t = w.cantaEn(tm), v = a.vt[k] > 0.5; if (t == v) ok++; tot++;
            }
            double acc = tot > 0 ? ok / (double) tot : 0;
            if (acc < 0.85) mapOk = false;
            mi.append(String.format(Locale.US, "%s %.0f %% (%d ms) · ", w.id, acc * 100, ms));
            // los acordes de cada compás (desde la primera estrofa hasta el final del último estribillo)
            int aok = 0, an = 0;
            for (int b = 8; b < 64; b++) { int c = a.acordeEn(w.off + (b + 0.5) * w.barSec()); if (c == w.acorde[b]) aok++; an++; }
            double ac = aok / (double) an;
            if (ac < 0.7) acOk = false;
            ai.append(String.format(Locale.US, "%s %.0f %% · ", w.id, ac * 100));
            String en = a.entiende();
            if (!en.contains("BPM") || !en.contains("canta el")) entOk = false;
            ei.append(w.id).append(": ").append(en).append(" · ");
            ws.add(a);
        }
        check("escucha: sabe dónde canta cada una (85 % o más, cada cuarto de segundo)", mapOk, mi.toString());
        check("escucha: sus acordes, compás a compás (70 % o más)", acOk, ai.toString());
        check("escucha: Nova dice lo que ha entendido (ritmo, tono, cuánto canta y dónde está su estribillo)", entOk, ei.toString());
        // en una canción casi mono (la de antes: todo en el centro) no se inventa dónde canta
        float[] m0 = SONGS.get("a").mono11();
        float[] vm = NovaEscucha.voz(m0, m0.clone(), 11025);
        check("escucha: en una canción casi mono no se inventa dónde canta (no lo sabe y lo dice)", vm == null, NovaEscucha.ultima);
        List<NovaRemix.Song> base = new ArrayList<>(); for (NovaRemix.Song s : ws) base.add(s.copy());
        // --- el remix por partes: 5 y 8 minutos
        double[] st = new double[5];
        NovaRemix.Opts o5 = new NovaRemix.Opts(); o5.minutos = 5;
        NovaRemix.Plan p5 = NovaRemix.plan(copies(base), o5);
        NovaRemix.Renderer r5 = renderW(p5, null, st);
        double d5 = st[0];
        check("por partes: el de 5 minutos dura 5 minutos (±10 %) y suena entero", p5.secciones && Math.abs(d5 - 300) <= 30 && st[2] == 0 && st[3] == 1 && st[1] <= 0.892,
            String.format(Locale.US, "%.0f s · %d trozos · %s", d5, p5.order.size(), ids(p5)));
        NovaRemix.Opts o8 = new NovaRemix.Opts(); o8.minutos = 8;
        NovaRemix.Plan p8 = NovaRemix.plan(copies(base), o8);
        NovaRemix.Renderer r8 = renderW(p8, null, st);
        double d8 = st[0];
        // (vuelve a las canciones por otras partes: dos visitas de la misma no empiezan en el mismo compás)
        boolean otras = true; int rep = 0; StringBuilder vb = new StringBuilder();
        for (int i = 0; i < p8.order.size(); i++) for (int j = i + 1; j < p8.order.size(); j++) {
            NovaRemix.Song a = p8.order.get(i), b = p8.order.get(j);
            if (a.idx != b.idx) continue;
            rep++; vb.append(a.id).append(' ').append(a.body).append('/').append(b.body).append(' ');
            if (a.body == b.body) otras = false;
        }
        check("por partes: el de 8 minutos dura 8 minutos (±10 %) y vuelve a cada canción por otra parte", p8.secciones && Math.abs(d8 - 480) <= 48 && rep >= 1 && otras && st[2] == 0 && st[3] == 1,
            String.format(Locale.US, "%.0f s · %d trozos · %s· %s", d8, p8.order.size(), vb, ids(p8)));
        // --- los efectos solo en su sitio (techno: con redobles; y fiesta)
        StringBuilder fi = new StringBuilder(); boolean fxOk = true, dosOk = true; int nVar = 0, nRoll = 0;
        for (int pz : new int[] { NovaRemix.TECHNO, NovaRemix.EDM, -1 }) {
            NovaRemix.Opts op = new NovaRemix.Opts(); op.minutos = 5; op.perso = pz;
            NovaRemix.Plan p = NovaRemix.plan(copies(base), op);
            for (NovaRemix.Arreglo ar : p.arreglos) {
                if (!ar.t.equals("variacion")) continue;
                NovaRemix.Song s = p.order.get(ar.pista); nVar++;
                if (cantaBar(s, s.body + ar.compas + 0.1)) { fxOk = false; fi.append("redoble sobre la voz en ").append(s.id).append(' ').append(ar.compas).append(" · "); }
            }
            for (int i = 0; i < p.trans.length; i++) {
                NovaRemix.Song a = p.order.get(i), b = p.order.get(i + 1); int x = p.xBars[i];
                if (p.trans[i] == NovaRemix.ROLL) {
                    nRoll++;
                    if (!(p.stems && p.vz[i] == 1) && cantaBar(a, a.body + a.len - x + 0.1)) { fxOk = false; fi.append("bucle sobre la voz en ").append(a.id).append(" · "); }
                }
                if ((p.trans[i] == NovaRemix.BLEND || p.trans[i] == NovaRemix.FILTRO) && !(p.stems && p.vz[i] == 1)) {
                    int both = 0; for (int j = 0; j < x; j++) if (cantaBar(a, a.body + a.len - x + j + 0.5) && cantaBar(b, b.body - x + j + 0.5)) both++;
                    if (both > 1) { dosOk = false; fi.append("fundido con dos voces ").append(both).append(" compases · "); }
                }
            }
            fi.append(pz < 0 ? "fiesta" : NovaRemix.PNAME[pz]).append(": ").append(ids(p)).append(" · ").append(p.porVoz).append(" cambiados por la voz · ");
        }
        check("efectos: ningún redoble ni bucle encima de quien canta", fxOk && nVar + nRoll > 0, nVar + " redobles, " + nRoll + " bucles · " + fi);
        check("pasos: en los fundidos nunca cantan las dos más de un compás", dosOk, fi.toString());
        // --- la voz de Nova: limpia (con su tono) y solo en los huecos
        double bt = 60 / p5.T;
        float[] sv = steadyVoice(1.2, 200);
        NovaRemix.Clip cv = NovaRemix.voiceFx(sv, 22050, bt, NovaVozStudio.DJ, true);
        NovaRemix.Clip cr = NovaRemix.voiceFx(sv, 22050, bt, NovaVozStudio.RADIO, true);
        double fIn = f0(sv, 22050, false, 0.6), fDj = f0(cv.st, SR, true, 0.4), fRa = f0(cr.st, SR, true, 0.4);
        check("voz de Nova: limpia, con su tono de siempre (ni 3 semitonos más grave ni doblada), con los estilos DJ y Radio y sin pasarse",
            Math.abs(fDj / fIn - 1) < 0.03 && Math.abs(fRa / fIn - 1) < 0.03 && peak(cv.st) <= 0.892 && peak(cr.st) <= 0.892 && cv.frames > cv.dryEnd,
            String.format(Locale.US, "antes %.1f Hz · DJ %.1f Hz · Radio %.1f Hz · pico %.3f/%.3f", fIn, fDj, fRa, peak(cv.st), peak(cr.st)));
        NovaRemix.Voices vz = voices(p5.T, p5.order.size());
        NovaRemix.Opts ov = new NovaRemix.Opts(); ov.minutos = 5;
        NovaRemix.Plan pv = NovaRemix.plan(copies(base), ov);
        NovaRemix.Renderer rv = renderW(pv, vz, st);
        double pisa = 0; int nv = 0;
        for (NovaRemix.Voice v : rv.voices) { nv++; for (long t = v.at; t < v.at + v.c.dryEnd; t += SR / 20) if (cantaDeVerdad(rv, t / (double) SR)) pisa += 0.05; }
        String qc = rv.qc();
        check("voz de Nova: nunca encima de quien canta (la mueve a un hueco o se la calla)", pisa <= 0.5 && nv >= 3 && st[2] == 0 && st[3] == 1,
            String.format(Locale.US, "pisa %.2f s de verdad (ella cree %.2f s) · %d frases · movidas %d · calladas %d · %s", pisa, rv.vPisa, nv, rv.vMovidas, rv.vQuitadas, String.join("; ", rv.vLog)));
        // (y sin saber dónde cantan, todo donde siempre)
        NovaRemix.Plan pn = NovaRemix.plan(copies(pristine.subList(0, 3)), new NovaRemix.Opts());
        NovaRemix.Renderer rn = new NovaRemix.Renderer(pn, src -> new Dec(SONGS.get(src)), voices(pn.T, pn.order.size()));
        check("voz de Nova: si no sabe dónde cantan, todo donde siempre", rn.vMovidas == 0 && rn.vQuitadas == 0 && !rn.sabeVoz(), rn.voices.size() + " frases");
        // --- Nova QC
        boolean qcOk = qc.startsWith("{") && qc.contains("\"dura\"") && qc.contains("\"sobreVoz\"") && qc.contains("\"efectosSobreVoz\"") && qc.contains("\"dosVoces\"")
            && qc.contains("\"estira\"") && qc.contains("\"margen\"") && qc.contains("\"silencios\"") && qc.contains("\"nota\"") && !qc.contains("\"sabe\":0");
        check("Nova QC: lo mide todo y lo deja en JSON", qcOk, qc);
        String q5 = r5.qc();
        check("Nova QC: el de 5 minutos, «bien» (sin silencios, sin efectos sobre la voz, dura lo pedido)", q5.contains("\"nota\":\"bien\"") || (q5.contains("\"silencios\":0.00") && q5.contains("\"efectosSobreVoz\":0")), q5);
        // --- tus palabras: los minutos
        String[][] fr = { { "un remix de 20 minutos", "20" }, { "hazme uno de 10 minutos", "12" }, { "algo de media hora", "20" }, { "un remix largo", "12" }, { "uno cortito", "5" }, { "de 6 min", "5" } };
        boolean wOk = true; StringBuilder wb = new StringBuilder();
        for (String[] f : fr) { NovaRemix.Pide q = NovaRemix.Pide.de(f[0]); boolean g = Math.abs(q.minutos - Double.parseDouble(f[1])) < 1e-9; if (!g) wOk = false; wb.append('«').append(f[0]).append("» → ").append(q.minutos).append(" (").append(q.texto()).append(") · "); }
        check("tus palabras: «de 20 minutos», «media hora», «largo» o «corto» eligen lo que dura", wOk && NovaRemix.Pide.de("un remix de 20 minutos").texto().toLowerCase(Locale.ROOT).contains("de 20 minutos"), wb.toString());
        System.out.println("  (8.2: el de 5 min " + ids(p5) + " · el de 8 min " + ids(p8) + ")");
    }

    // ---------------------------------------------------------------- 8.2 beta 2 · la banda de Nova
    /** Cuántos sonidos de la banda hay de esa capa. */
    static int capa(NovaRemix.Plan p, String t) { int k = 0; for (NovaSynth.Sonido s : p.sonidos) if (s.banda() && s.t.equals(t)) k++; return k; }
    /** La energía por debajo de 100 Hz de la diferencia entre x e y, de a a b s (lo que pone en los graves lo que falta en y). */
    static double loDiff(float[] x, float[] y, double a, double b) {
        float[] d = new float[Math.min(x.length, y.length)];
        for (int i = 0; i < d.length; i++) d[i] = x[i] - y[i];
        return subRms(d, a, b);
    }
    /**
     * (8.2 beta 2) Los graves de verdad, donde van el bombo y el bajo: lo que hay por debajo de 100 Hz (paso bajo de 24 dB
     * por octava). Las canciones de la prueba llevan su bajo muy arriba (de 110 a 250 Hz), y eso no lo quita la banda (ni
     * debe: es más voz que bajo en una canción de verdad); con el paso bajo de 150 Hz de loRms se colaba.
     */
    static double subRms(float[] w, double a, double b) {
        NovaAudioEngine.Biquad h = new NovaAudioEngine.Biquad(), h2 = new NovaAudioEngine.Biquad();
        h.set(NovaAudioEngine.Biquad.LOWPASS, 100, 0.707, 0, SR); h2.set(NovaAudioEngine.Biquad.LOWPASS, 100, 0.707, 0, SR);
        double e = 0; int n = 0;
        for (int i = Math.max(0, (int) (a * SR) - SR / 4); i < Math.min(w.length / 2, (int) (b * SR)); i++) { float y = h2.l(h.l(w[2 * i])); if (i >= (int) (a * SR)) { e += y * y; n++; } }
        return Math.sqrt(e / Math.max(1, n));
    }
    /**
     * 8.2 beta 5 · Las entradas: ya no siempre el bombo solo («tum tum tum tum»). Cada una suena como dice: «aire» sin batería y con
     * su colchón; «percusion» con charles y palmas pero sin bombo; «filtro» con todo tras un paso bajo que se abre; «golpe»
     * con un golpe y el ritmo entero; «cancion» sin la banda en la intro. Y Nova varía: en cada género, varias distintas,
     * nunca la de antes, y sin repetir las de tus últimos remix.
     */
    static void entradas83(List<NovaRemix.Song> b3) throws Exception {
        StringBuilder d = new StringBuilder(); boolean ok = true;
        for (int pz : new int[] { NovaRemix.TECHNO, NovaRemix.MELODIC, NovaRemix.HIPHOP }) {
            for (int e = 1; e < NovaBanda.ENTRADAS.length; e++) {
                NovaRemix.Opts op = new NovaRemix.Opts(); op.perso = pz; op.entrada = e;
                NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
                NovaRemix.Song s0 = p.order.get(0);
                double beat = 60.0 / s0.bpm;
                if (e == NovaBanda.E_CANCION && s0.pre < 4) { if (p.entrada != NovaBanda.E_AIRE) ok = false; continue; }
                int kicks = 0, nIntro = 0; double batE = 0, armE = 0, hi0 = -1, hi1 = -1, golpe0 = 0, golpeResto = 0; float lpMin = 1e9f, lpMax = 0;
                List<NovaSynth.Sonido> intro = new ArrayList<>();
                for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.pista == 0 && so.compas < 0 && so.parte.equals("intro")) intro.add(so);
                intro.sort((x, y) -> Float.compare(x.compas, y.compas));
                if (System.getenv("DBG") != null) { System.out.println(NovaRemix.PNAME[pz] + "/" + NovaBanda.ENTRADAS[e] + " pre " + s0.pre + " introBanda " + p.introBanda); for (NovaSynth.Sonido so : intro) System.out.println("   " + so.t + " " + so.compas + "+" + so.compases + " ent " + so.entrada + " lp " + so.lp0 + "→" + so.lp1 + " rms " + rms(NovaBanda.toca(so, beat, 7))); }
                for (NovaSynth.Sonido so : intro) {
                    nIntro++;
                    if (so.entrada != e) ok = false;
                    float[] w = NovaBanda.toca(so, beat, 7);
                    double rm = rms(w);
                    if (so.t.equals("bateria")) {
                        kicks += NovaBanda.bombos(so, beat).length; batE = Math.max(batE, rm);
                        if (so == firstOf(intro, "bateria")) { int c = (int) (0.25 * SR); golpe0 = rms(Arrays.copyOfRange(w, 0, Math.min(w.length, 2 * c))); golpeResto = rms(Arrays.copyOfRange(w, Math.min(w.length, 2 * c), w.length)); }
                    } else if (so.t.equals("acordes") || so.t.equals("textura")) armE = Math.max(armE, rm);
                    if (so.lp0 > 0) { lpMin = Math.min(lpMin, so.lp0); lpMax = Math.max(lpMax, so.lp1); }
                }
                // (lo brillante del principio y del final de la intro: toda la banda de la intro sumada, con su filtro)
                if (e == NovaBanda.E_FILTRO && !intro.isEmpty()) {
                    float k0 = intro.get(0).compas, kEnd = intro.get(intro.size() - 1).compas + intro.get(intro.size() - 1).compases;
                    int n = (int) Math.ceil((kEnd - k0) * 4 * beat * SR) + SR; float[] mix = new float[2 * n];
                    for (NovaSynth.Sonido so : intro) { float[] w = NovaBanda.toca(so, beat, 7); int at = (int) Math.round((so.compas - k0) * 4 * beat * SR); for (int i = 0; i < w.length && 2 * at + i < mix.length; i++) mix[2 * at + i] += w[i]; }
                    double bar = 4 * beat, tot = (kEnd - k0) * bar;
                    hi0 = brillo(mix, 0, bar); hi1 = brillo(mix, tot - bar, tot);
                }
                boolean bien;
                switch (e) {
                    case NovaBanda.E_AIRE: bien = kicks == 0 && batE < 1e-6 && armE > 0.005 && nIntro > 0; break;
                    case NovaBanda.E_PERCU: bien = kicks == 0 && batE > 0.012; break;
                    case NovaBanda.E_FILTRO: bien = kicks > 0 && lpMin < 400 && lpMax > 15000 && hi1 > hi0 * 3 && hi1 > 0; break;
                    case NovaBanda.E_GOLPE: bien = kicks > 0 && golpe0 > golpeResto * 1.2 && p.introBanda == 4; break;
                    case NovaBanda.E_CANCION: bien = nIntro == 0 && p.introBanda == 0; break;
                    default: bien = false;
                }
                if (!bien) ok = false;
                d.append(bien ? "" : "✗ ").append(NovaRemix.PNAME[pz]).append('/').append(NovaBanda.ENTRADAS[e])
                    .append(String.format(Locale.US, " (%d sonidos, %d bombos, batería %.3f, colchón %.3f%s) · ", nIntro, kicks, batE, armE,
                        e == NovaBanda.E_FILTRO ? String.format(Locale.US, ", filtro %.0f→%.0f Hz, brillo %.3f→%.3f", lpMin, lpMax, hi0, hi1) : e == NovaBanda.E_GOLPE ? String.format(Locale.US, ", golpe %.3f / resto %.3f", golpe0, golpeResto) : ""));
            }
        }
        check("entradas (8.2 beta 5): cada una suena como dice (aire sin batería y con colchón, percusión sin bombo, filtro que se abre, golpe, la intro de la canción sola)", ok, d.toString());
        // (Nova elige: varias distintas en cada género, nunca «bombo», y evita las de tus últimos)
        StringBuilder v = new StringBuilder(); boolean vOk = true;
        for (int g = 0; g < NovaBanda.ENTRADAS_DE.length; g++) {
            Set<Integer> vistas = new TreeSet<>(); boolean evitaOk = true;
            for (long sd = 0; sd < 24; sd++) {
                int a = NovaBanda.eligeEntrada(g, true, sd * 7919 + 12345, null);
                vistas.add(a);
                int b = NovaBanda.eligeEntrada(g, true, sd * 7919 + 12345, new int[] { a });
                if (b == a) evitaOk = false;
                if (NovaBanda.eligeEntrada(g, false, sd * 7919 + 12345, null) == NovaBanda.E_CANCION) evitaOk = false;
            }
            boolean gOk = vistas.size() >= Math.min(3, NovaBanda.ENTRADAS_DE[g].length) && !vistas.contains(NovaBanda.E_BOMBO) && evitaOk;
            if (!gOk) vOk = false;
            v.append(gOk ? "" : "✗ ").append(NovaBanda.GENEROS[g]).append(':');
            for (int x : vistas) v.append(' ').append(NovaBanda.ENTRADAS[x]);
            v.append(" · ");
        }
        check("entradas (8.2 beta 5): Nova varía (en cada género, varias distintas; nunca la de antes; sin repetir la de tu último remix; «cancion» solo si tiene intro)", vOk, v.toString());
    }
    static NovaSynth.Sonido firstOf(List<NovaSynth.Sonido> l, String t) { for (NovaSynth.Sonido s : l) if (s.t.equals(t)) return s; return null; }
    static double rms(float[] w) { double e = 0; for (float x : w) e += x * x; return Math.sqrt(e / Math.max(1, w.length)); }
    /** Lo brillante de un trozo (de a a b s): lo que hay por encima de 3 kHz frente a todo. */
    static double brillo(float[] w, double a, double b) {
        NovaAudioEngine.Biquad h = new NovaAudioEngine.Biquad(), h2 = new NovaAudioEngine.Biquad();
        h.set(NovaAudioEngine.Biquad.HIGHPASS, 3000, 0.707, 0, SR); h2.set(NovaAudioEngine.Biquad.HIGHPASS, 3000, 0.707, 0, SR);
        double eh = 0, et = 0;
        for (int i = Math.max(0, (int) (a * SR)); i < Math.min(w.length / 2, (int) (b * SR)); i++) { float y = h2.l(h.l(w[2 * i])); eh += y * y; et += w[2 * i] * w[2 * i]; }
        return et <= 0 ? 0 : Math.sqrt(eh / et);
    }
    /**
     * 8.2 beta 5 · El Estudio con cualquier canción: con una sola (sin género, con género y sin banda, y con su banda) o dos, como
     * lo pide el Estudio (su orden y su trozo), el plan sale y suena bien, sin pasarse ni romperse.
     */
    /**
     * 8.2 beta 5 · Los efectos de Nova ya no son siempre los mismos: en cada clase de paso elige de un repertorio (lo que casa con
     * el género pesa más) sin repetir en el mismo remix, y cada receta suena limpia (sin pasarse ni romperse).
     */
    static void recetas83(List<NovaRemix.Song> base) throws Exception {
        int nb = Math.min(4, base.size());
        StringBuilder d = new StringBuilder(); boolean ok = true; double[] st = new double[5];
        int[] tts = { NovaRemix.BLEND, NovaRemix.FILTRO, NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE };
        String[] tn = { "fundido", "filtro", "bucle", "eco", "corte" };
        Set<String> todas = new TreeSet<>(); int planes = 0, repes = 0, dobles = 0; boolean limpio = true; double pico = 0;
        for (int q = 0; q < tts.length; q++) {
            Set<String> vistas = new TreeSet<>();
            for (long sd = 1; sd <= 8; sd++) {
                NovaRemix.Opts o = new NovaRemix.Opts(); o.style = q == 4 ? NovaRemix.FIESTA : (int) (sd % 4 == 1 ? NovaRemix.CHILL : sd % 4); o.seed = sd * 101;
                if (q == 4 && o.style == NovaRemix.CHILL) o.style = NovaRemix.FIESTA;
                o.order = new int[nb]; for (int i = 0; i < nb; i++) o.order[i] = i;
                o.tType = new int[nb - 1]; o.tBars = new int[nb - 1]; Arrays.fill(o.tType, tts[q]); Arrays.fill(o.tBars, 4);
                NovaRemix.Plan p = NovaRemix.plan(copies(base.subList(0, nb)), o);
                List<String> mias = new ArrayList<>(); for (String r : p.recetas) if (r.startsWith(tn[q] + ":")) mias.add(r);
                vistas.addAll(mias); todas.addAll(p.recetas); planes++;
                if (mias.size() >= 2 && new HashSet<>(mias).size() == 1) repes++;
                // (8.2 beta 7 · y ya no repite ninguno mientras queden otros sin usar: aquí hay como mucho 3 pasos de la clase)
                if (new HashSet<>(mias).size() < mias.size()) dobles++;
                // (cada receta, sonando: una vez por semilla en las dos primeras)
                if (sd <= 2) { renderR(p, st); pico = Math.max(pico, st[1]); if (st[2] != 0 || st[3] != 1 || st[1] > 0.892) limpio = false; }
            }
            boolean bien = vistas.size() >= 3;
            if (!bien) ok = false;
            d.append(bien ? "" : "✗ ").append(tn[q]).append(": ").append(vistas.size()).append(" distintos ").append(vistas).append(" · ");
        }
        check("efectos variados (8.2 beta 5): en cada clase de paso, Nova elige entre varios y casi nunca repite el mismo en un remix", ok && repes <= planes / 8,
            d + String.format(Locale.US, "remixes con el mismo efecto en todos sus pasos: %d de %d", repes, planes));
        check("efectos variados (8.2 beta 7): en un mismo remix no repite ningún efecto mientras le quedan otros", dobles == 0,
            String.format(Locale.US, "remixes con un efecto repetido: %d de %d", dobles, planes));
        check("efectos variados (8.2 beta 5): cada receta suena limpia (sin pasarse ni romperse)", limpio, String.format(Locale.US, "pico %.3f · %d recetas probadas", pico, todas.size()));
        // (los remix de antes de la 8.2 beta 5 —entrada «bombo»— siguen con sus efectos de siempre: así, al retocarlos, suenan igual)
        NovaRemix.Opts ol = new NovaRemix.Opts(); ol.entrada = NovaBanda.E_BOMBO;
        NovaRemix.Plan pl = NovaRemix.plan(copies(base.subList(0, 3)), ol);
        check("efectos variados (8.2 beta 5): los remix de antes siguen con los de siempre", pl.recetas.isEmpty() && pl.entrada == NovaBanda.E_BOMBO, String.join(" ", pl.recetas));
    }
    /**
     * 8.2 beta 7 · Los efectos de mesa de DJ en los remix de Nova: con el repertorio nuevo salen (filtro de mesa, flanger, phaser,
     * espiral, hélice, ruido, tono, rebobinado y scratch) y cada uno suena limpio; con el de antes (los remix guardados antes de
     * la beta 7) no sale ninguno, y elige lo mismo que entonces.
     */
    static final String[] DJ87 = { "filtro_mesa", "flanger", "phaser", "espiral", "helice", "ruido", "tono", "rebobinado", "scratch" };
    static boolean esDj87(String r) { String k = r.substring(r.indexOf(':') + 1); for (String d : DJ87) if (k.equals(d)) return true; return false; }
    static void mesa87(List<NovaRemix.Song> base) throws Exception {
        int nb = Math.min(4, base.size()); double[] st = new double[5];
        int[] tts = { NovaRemix.BLEND, NovaRemix.FILTRO, NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE };
        Set<String> nuevas = new TreeSet<>(), probadas = new TreeSet<>(); boolean limpio = true, viejoBien = true; double pico = 0; String malo = "";
        for (int fv = 0; fv <= 1; fv++) for (int q = 0; q < tts.length; q++) for (long sd = 1; sd <= 12; sd++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.fxv = fv; o.seed = sd * 131 + q;
            o.style = q == 4 ? (sd % 3 == 0 ? NovaRemix.REGUETON : NovaRemix.FIESTA) : (int) (sd % 4);
            if (q == 4 && o.style == NovaRemix.CHILL) o.style = NovaRemix.FIESTA;
            if (sd % 5 == 0) o.perso = NovaRemix.TECHNO; else if (sd % 5 == 1) o.perso = NovaRemix.HOUSE;
            o.order = new int[nb]; for (int i = 0; i < nb; i++) o.order[i] = i;
            o.tType = new int[nb - 1]; o.tBars = new int[nb - 1]; Arrays.fill(o.tType, tts[q]); Arrays.fill(o.tBars, 4);
            NovaRemix.Plan p = NovaRemix.plan(copies(base.subList(0, nb)), o);
            boolean hay = false;
            for (String r : p.recetas) if (esDj87(r)) { hay = true; if (fv == 1) nuevas.add(r); else { viejoBien = false; malo = r; } }
            // (cada receta nueva, sonando, la primera vez que sale)
            if (fv == 1 && hay) {
                boolean falta = false; for (String r : p.recetas) if (esDj87(r) && !probadas.contains(r)) falta = true;
                if (falta) { renderR(p, st); pico = Math.max(pico, st[1]); if (st[2] != 0 || st[3] != 1 || st[1] > 0.892) { limpio = false; malo = String.join(" ", p.recetas); } for (String r : p.recetas) if (esDj87(r)) probadas.add(r); }
            }
        }
        Set<String> tipos = new TreeSet<>(); for (String r : nuevas) tipos.add(r.substring(r.indexOf(':') + 1));
        check("mesa de DJ (8.2 beta 7): Nova usa los efectos nuevos en sus pasos", tipos.size() >= 8, tipos.size() + " de " + DJ87.length + ": " + nuevas);
        check("mesa de DJ (8.2 beta 7): cada uno suena limpio (sin pasarse ni romperse)", limpio, String.format(Locale.US, "pico %.3f · %d recetas probadas %s", pico, probadas.size(), limpio ? "" : malo));
        check("mesa de DJ (8.2 beta 7): los remix guardados antes no los usan (suenan igual que entonces)", viejoBien, malo);
        // (en el Estudio: los que suenan una vez, sin curva, se activan al final de su trozo)
        List<NovaFx.Spec> l = new ArrayList<>(); l.add(new NovaFx.Spec("scratch").p("dura", 2)); l.add(new NovaFx.Spec("rebobinado")); l.add(new NovaFx.Spec("flanger"));
        List<NovaFx.Spec> f = NovaRemix.Renderer.frenos(l, 16, 0.5);
        check("mesa de DJ (8.2 beta 7): en el Estudio, el scratch y el rebobinado suenan al final de su trozo", f.get(0).c.containsKey("activo") && Math.abs(f.get(0).c.get("activo")[2] - 15.5f) < 1e-4
            && f.get(1).c.containsKey("activo") && Math.abs(f.get(1).c.get("activo")[2] - 15.75f) < 1e-4 && !f.get(2).c.containsKey("activo"), "");
    }
    static void estudio83(List<NovaRemix.Song> base) throws Exception {
        StringBuilder d = new StringBuilder(); boolean ok = true; double[] st = new double[5];
        Object[][] casos = { { 1, -1, false }, { 1, NovaRemix.HOUSE, false }, { 1, NovaRemix.TECHNO, true }, { 2, -1, false }, { 2, NovaRemix.EDM, true } };
        for (Object[] c : casos) {
            int n = (Integer) c[0], pz = (Integer) c[1]; boolean banda = (Boolean) c[2];
            NovaRemix.Opts op = new NovaRemix.Opts(); op.perso = pz; op.banda = banda; op.perSong = 60;
            op.order = new int[n]; for (int i = 0; i < n; i++) op.order[i] = i;
            op.segT = new double[n][]; op.segT[0] = new double[] { 20, 70 };
            NovaRemix.Plan p = NovaRemix.plan(copies(base.subList(0, n)), op);
            renderR(p, st);
            boolean bien = p.order.size() == n && st[2] == 0 && st[3] == 1 && st[1] <= 0.892 && st[0] > 30;
            if (!bien) ok = false;
            d.append(bien ? "" : "✗ ").append(n).append(n == 1 ? " canción" : " canciones").append(pz >= 0 ? " " + NovaRemix.PNAME[pz] : " sin género").append(banda ? " con banda" : "")
                .append(String.format(Locale.US, ": %.1f s, pico %.2f, entrada %s · ", st[0], st[1], NovaBanda.ENTRADAS[p.entrada]));
        }
        check("Estudio con cualquier canción (8.2 beta 5): con una o dos, con o sin género y banda, sale y suena bien", ok, d.toString());
    }

    /**
     * 8.3 · «Menos es más»: tu canción manda. La banda de Nova no le quita su batería ni su bajo: encima de la canción solo
     * acompaña (su batería y su textura, fuera de grooves y drops) y solo si va a su ritmo; suena más baja (BANDA_MV), y los
     * efectos de Nova que se suman (ecos, reverbs, distorsión, mesa) con menos mezcla. Los remix de antes (mv 0), como antes.
     */
    static void menosMas83(List<NovaRemix.Song> base) throws Exception {
        System.out.println("\n== 8.3 · menos es más");
        List<NovaRemix.Song> b3 = base.subList(0, 3);
        double[] st = new double[5];
        // 1 · con la canción, la banda solo acompaña: batería y textura, nunca en grooves ni drops; sola, en su entrada
        StringBuilder d = new StringBuilder(); boolean ok1 = true;
        for (int pz : new int[] { NovaRemix.MELODIC, NovaRemix.HOUSE, NovaRemix.FESTIVAL, NovaRemix.SALSA, NovaRemix.DEMBOW, NovaRemix.HIPHOP }) {
            NovaRemix.Opts op = new NovaRemix.Opts(); op.perso = pz;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
            int sola = 0, apoyo = 0, mal = 0;
            int pre0 = p.order.get(0).pre;
            for (NovaSynth.Sonido so : p.sonidos) if (so.banda()) {
                boolean con = so.compas + so.compases > (so.pista == 0 ? -pre0 : 0);
                if (!con) { sola++; if (so.apoyo) mal++; continue; }
                apoyo++;
                if (!so.apoyo || so.palmas || !(so.t.equals("bateria") || so.t.equals("textura")) || so.parte.equals("groove") || so.parte.equals("drop")) mal++;
            }
            float[] w = renderR(p, st);
            boolean ok = p.mv == NovaRemix.MV && p.banda && mal == 0 && sola + apoyo > 0 && st[2] == 0 && st[3] == 1 && st[1] <= 0.892;
            if (!ok) ok1 = false;
            d.append(ok ? "" : "✗ ").append(NovaRemix.PNAME[pz]).append(": ").append(sola).append(" sola, ").append(apoyo).append(" acompañando")
                .append(mal > 0 ? ", " + mal + " mal" : "").append(String.format(Locale.US, ", pico %.2f · ", st[1]));
        }
        check("8.3 menos es más: con la canción, la banda solo acompaña (su batería y su textura, sin palmas, nunca en grooves ni drops)", ok1, d.toString());
        // 2 · a la canción no se le quitan los graves (su bombo y su bajo siguen siendo suyos)
        NovaRemix.Opts o0 = new NovaRemix.Opts(); o0.perso = NovaRemix.MELODIC; o0.novaSynth = false; o0.novaFx = false;
        NovaRemix.Plan p0 = NovaRemix.plan(copies(b3), o0);
        float[] wCon = renderM(p0, null, new HashSet<>(), st, null);
        Set<String> todas = new HashSet<>(); for (NovaRemix.Song sg : p0.order) todas.add(sg.src);
        float[] wSin = renderM(p0, null, todas, st, null);
        NovaRemix.Plan pnb = NovaRemix.plan(copies(b3), o0); pnb.sonidos.clear(); pnb.banda = false;
        float[] wNb = renderR(pnb, st);
        double a0 = wCon.length / 2.0 / SR * 0.3, a1 = wCon.length / 2.0 / SR * 0.6;
        double loCancion = loDiff(wCon, wSin, a0, a1), loSinBanda = subRms(wNb, a0, a1);
        check("8.3 menos es más: con la banda, las canciones conservan sus graves (su bombo y su bajo)", loCancion > loSinBanda * 0.8 && loSinBanda > 0.01,
            String.format(Locale.US, "graves de las canciones con la banda %.4f · sin ella %.4f", loCancion, loSinBanda));
        // 3 · encima de una canción que no va al ritmo del remix, la banda no toca
        List<NovaRemix.Song> nf = copies(b3); nf.get(1).bpm *= 1.31;
        NovaRemix.Opts onf = new NovaRemix.Opts(); onf.perso = NovaRemix.HOUSE;
        NovaRemix.Plan pnf = NovaRemix.plan(nf, onf);
        int nofit = -1, encima = 0;
        for (int i = 0; i < pnf.order.size(); i++) if (!pnf.order.get(i).fit) nofit = i;
        for (NovaSynth.Sonido so : pnf.sonidos) if (so.banda() && so.pista == nofit) encima++;
        check("8.3 menos es más: encima de una canción que no va a su ritmo, la banda no toca (se descuadraría)", nofit >= 0 && encima == 0,
            "la que no encaja: " + nofit + " · sonidos de la banda encima: " + encima);
        // 4 · la banda, más baja: su entrada sola suena a BANDA_MV de lo de antes
        NovaRemix.Opts oi = new NovaRemix.Opts(); oi.perso = NovaRemix.HOUSE; oi.novaSynth = false; oi.novaFx = false; oi.entrada = NovaBanda.E_PERCU;
        NovaRemix.Plan pi = NovaRemix.plan(copies(b3), oi);
        pi.mv = 1; float[] w1 = renderR(pi, st); double off = lastR.decks.get(0).outStart;   // (con mv 2 cambia además el volumen de todo: eso, en remix9)
        pi.mv = 0; float[] w0 = renderR(pi, st);
        double e1 = rms(w1, 0.3, off - 0.3), e0 = rms(w0, 0.3, off - 0.3), ra = e0 > 0 ? e1 / e0 : 0;
        check("8.3 menos es más: la banda suena más baja (su entrada sola, a " + NovaRemix.BANDA_MV + " de antes)", off > 2 && Math.abs(ra - NovaRemix.BANDA_MV) < 0.08,
            String.format(Locale.US, "entrada %.1f s · ahora %.4f · antes %.4f (×%.2f)", off, e1, e0, ra));
        // 5 · los efectos de Nova que se suman, con menos mezcla; los filtros, los que suenan una vez y los tuyos, igual
        List<NovaFx.Spec> l = new ArrayList<>();
        l.add(new NovaFx.Spec("reverb_sala").m(0.8f).c("m", 0, 0, 4, 0.5f).nova());
        l.add(new NovaFx.Spec("flanger").m(0.7f).nova());
        l.add(new NovaFx.Spec("filtro_dj").m(1).nova());
        l.add(new NovaFx.Spec("scratch").m(1).nova());
        l.add(new NovaFx.Spec("reverb_sala").m(0.8f));
        List<NovaFx.Spec> s1 = NovaRemix.Renderer.suaves(l, 1), s0 = NovaRemix.Renderer.suaves(l, 0);
        double fm = NovaRemix.FX_MV;
        boolean fxOk = s0 == l && s1.size() == 5 && Math.abs(s1.get(0).m - 0.8 * fm) < 1e-4 && Math.abs(s1.get(0).c.get("m")[3] - 0.5 * fm) < 1e-4
            && Math.abs(s1.get(1).m - 0.7 * fm) < 1e-4 && s1.get(2).m == 1 && s1.get(3).m == 1 && s1.get(4).m == 0.8f && l.get(0).m == 0.8f && l.get(0).c.get("m")[3] == 0.5f;
        check("8.3 menos es más: los ecos, reverbs y efectos de mesa de Nova, con menos mezcla (los filtros, el scratch y los tuyos, igual)", fxOk,
            String.format(Locale.US, "reverb %.2f · flanger %.2f · filtro %.2f · scratch %.2f · tuya %.2f", s1.get(0).m, s1.get(1).m, s1.get(2).m, s1.get(3).m, s1.get(4).m));
        // 5b · Nova QC sigue sabiendo dónde están los drops (los de cada canción) y retocar una parte de la canción
        NovaRemix.Opts oq = new NovaRemix.Opts(); oq.perso = NovaRemix.HOUSE;
        NovaRemix.Plan pq = NovaRemix.plan(copies(b3), oq);
        NovaQC.Linea lq = NovaQC.linea(pq);
        int drq = 0; for (NovaQC.Momento m : NovaQC.momentos(pq, lq)) if (m.tipo.equals("drop")) drq++;
        String rtq = null, kq = ""; for (NovaQC.Seccion sc : NovaQC.secciones(lq)) if (!sc.banda && !sc.k.equals("final") && !sc.k.equals("intro")) { kq = sc.k; rtq = NovaQC.retoca(pq, sc.j0, sc.j1, "otro"); break; }
        check("8.3 menos es más: Nova QC encuentra los drops de las canciones y retoca sus partes («Otra variante»)", drq > 0 && rtq != null,
            drq + " drops · retoque de «" + kq + "»: " + rtq);
        // 6 · los remix guardados antes (sin «mv») se rehacen como entonces
        NovaRemix.Opts ov = mv0(new NovaRemix.Opts()); ov.perso = NovaRemix.MELODIC;
        NovaRemix.Plan pv = NovaRemix.plan(copies(b3), ov);
        boolean grueso = false; for (NovaSynth.Sonido so : pv.sonidos) if (so.banda() && so.parte.equals("drop") && so.t.equals("bajo")) grueso = true;
        int apo = 0; for (NovaSynth.Sonido so : pv.sonidos) if (so.apoyo) apo++;
        check("8.3 menos es más: los remix de antes (sin «mv») suenan como entonces: su banda con bajo en los drops", pv.mv == 0 && grueso && apo == 0, "mv " + pv.mv + " · apoyo " + apo);
    }

    /** 8.3: las pruebas de la banda de antes (la banda sustituye la batería y el bajo) van con la mezcla de antes. */
    static NovaRemix.Opts mv0(NovaRemix.Opts o) { o.mv = 0; return o; }

    /**
     * 8.2 beta 6 · Los géneros latinos con su banda: cada uno, como los demás géneros (sus capas por partes, con los acordes de la
     * canción, sin pasarse, con su bombeo) y a su ritmo; su cierre antes del drop; pedirlos con palabras; y que Nova los elija
     * sola solo si tus canciones son latinas por su etiqueta.
     */
    static void latinos86(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.2 beta 6 · los géneros latinos con su banda");
        List<NovaRemix.Song> b3 = base.subList(0, 3);
        double[] st = new double[5];
        StringBuilder gi = new StringBuilder(); boolean gOk = true; double msMax = 0;
        for (int pz = NovaRemix.CUMBIA; pz <= NovaRemix.DEMBOW; pz++) {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.perso = pz;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
            float[] w = renderR(p, st); NovaRemix.Renderer r = lastR;
            int g = NovaBanda.genero(NovaRemix.PNAME[pz]);
            Set<String> partes = new TreeSet<>(); boolean forma = true, acOk = true;
            for (NovaSynth.Sonido so : p.sonidos) if (so.banda()) {
                partes.add(so.parte);
                if (!so.forma.equals(NovaBanda.GENEROS[g]) || so.compases > 8 || (so.palmas && !(so.entrada != 0 && so.compas < 0))) forma = false;
                NovaRemix.Song sg = p.order.get(so.pista);
                if (so.ac == null || so.ac.length != Math.round(so.compases) * 4) { acOk = false; continue; }
                if (so.compas >= 0) for (int j = 0; j < so.ac.length; j += 3) {
                    int want = NovaRemix.shiftChord(sg.acordeEn(sg.tBar(sg.body + so.compas + j / 4.0) + 0.05), sg.fit ? sg.shift : 0);
                    if (so.ac[j] != want) acOk = false;
                }
            }
            // (a su ritmo: dentro de lo suyo, o lo más cerca que dejan tus canciones —hasta un 6 % de cambio—, contando el doble y la mitad)
            // (o, si tus canciones no llegan, no más lejos que sin género)
            NovaRemix.Opts o0 = mv0(new NovaRemix.Opts()); NovaRemix.Plan p0 = NovaRemix.plan(copies(b3), o0);
            double dr = Math.min(lejos(pz, p.T), lejos(pz, p.T) <= lejos(pz, p0.T) + 1e-9 ? 0 : 9);
            boolean ok = p.banda && p.genero == g && NovaBanda.genero(NovaRemix.PNAME[pz]) == g && st[2] == 0 && st[3] == 1 && st[1] <= 0.892 && forma && acOk
                && capa(p, "bateria") > 0 && capa(p, "bajo") > 0 && partes.contains("drop") && (partes.contains("intro") || p.entrada == NovaBanda.E_CANCION)
                && r.kAt.length > 20 && Math.abs(r.bombeo - NovaBanda.BOMBEO[g]) < 1e-9 && NovaRemix.fam(pz) == (pz == NovaRemix.DEMBOW ? NovaRemix.HIPHOP : NovaRemix.HOUSE)
                && p.partitura().contains("\"banda\":{\"genero\":\"" + NovaBanda.GENEROS[g] + "\"") && dr <= 0.07;
            if (!ok) gOk = false;
            msMax = Math.max(msMax, st[4] / st[0]);
            gi.append(ok ? "" : "✗ ").append(NovaRemix.PTITULO[pz]).append(String.format(Locale.US, " %.1f BPM: ", p.T)).append(NovaRemix.nBanda(p)).append(" de la banda ")
                .append(partes).append(" · entrada ").append(NovaBanda.ENTRADAS[p.entrada]).append(String.format(Locale.US, " · %d bombos · pico %.2f · ", r.kAt.length, st[1]));
            if (dir != null) writeWav(dir + "/latino-" + NovaRemix.PNAME[pz] + ".wav", w, w.length / 2);
        }
        check("latinos: cada uno con su banda (sus capas por partes, con los acordes de la canción), a su ritmo, sin pasarse ni romperse y con su bombeo", gOk,
            gi + String.format(Locale.US, "(lo más lento: %.0f ms por segundo de remix)", msMax));
        check("latinos: hacerlos no tarda mucho (en el ordenador, menos de 120 ms por segundo de remix)", msMax < 120, String.format(Locale.US, "%.0f ms/s", msMax));

        // 2 · el cierre: en el último compás de una subida, la percusión y el bajo solo en sus tres golpes (1, 1 y medio... del cierre)
        StringBuilder ci = new StringBuilder(); boolean ciOk = true;
        byte[] ac = new byte[16]; for (int j = 0; j < 16; j++) ac[j] = (byte) new int[] { 21, 16, 5, 0 }[j / 4];
        for (String gn : new String[] { "salsa", "cumbia", "merengue", "dembow" }) {
            double beat = 60 / 100.0, paso = beat / 4;
            double dentro = 0, fuera = 0;
            for (String t : new String[] { "bateria", "bajo" }) {
                NovaSynth.Sonido so = new NovaSynth.Sonido(t, 0, 0, 4, 1, 21).forma(gn);
                so.parte = "subida"; so.energia = 0.7f; so.energia2 = 1f; so.var = 3; so.ac = ac; so.palmas = false;
                float[] x = NovaBanda.toca(so, beat, 5);
                // (en el último compás: lo que suena en los 60 ms de cada golpe del cierre, y lo que suena entre el 9.º y el 15.º paso)
                double b3s = 12 * beat;
                for (int stp : new int[] { 0, 3, 6 }) dentro = Math.max(dentro, rms(x, b3s + stp * paso, b3s + stp * paso + 0.06));
                fuera = Math.max(fuera, rms(x, b3s + 9 * paso + 0.05, b3s + 15.5 * paso));
            }
            boolean ok = dentro > 0.02 && fuera < dentro * 0.25;
            if (!ok) ciOk = false;
            ci.append(ok ? "" : "✗ ").append(gn).append(String.format(Locale.US, " %.3f / %.4f · ", dentro, fuera));
        }
        check("latinos: antes del drop, el cierre de la orquesta (la percusión y el bajo, todos a la vez en sus tres golpes, y luego silencio)", ciOk, ci.toString());

        // 2b · la salsa con canciones rápidas: la salsa lenta (116–136, cada paso de sus patrones, dos semicorcheas), no al doble
        {
            NovaRemix.Opts os = mv0(new NovaRemix.Opts()); os.perso = NovaRemix.SALSA; os.minutos = 5;
            NovaRemix.Plan ps = NovaRemix.plan(copies(base.subList(1, 2)), os);   // (la de 124)
            NovaRemix.Plan pr = NovaRemix.plan(copies(base.subList(3, 4)), os.copia());   // (la de 96)
            double bl = 60 / ps.T, br = 60 / pr.T;
            boolean ok = ps.T >= 116 && ps.T <= 136 && NovaBanda.div(NovaBanda.SALSA, bl) == 2 && pr.T >= 88 && pr.T <= 100 && NovaBanda.div(NovaBanda.SALSA, br) == 1;
            // (en la lenta, la clave entera dura dos compases: sus golpes caen solo en pasos pares)
            NovaSynth.Sonido so = new NovaSynth.Sonido("bateria", 0, 0, 2, 1, 21).forma("salsa");
            so.parte = "drop"; so.energia = 0.95f; so.energia2 = 0.95f; so.var = 3; so.ac = new byte[8]; so.palmas = false;
            float[] cl = NovaBanda.bateria(so, bl, 5, NovaBanda.K_ARO);
            int golpes = 0, impares = 0; double paso = bl / 4;
            for (int k = 0; k < 32; k++) { double e = rms(cl, k * paso, k * paso + 0.03); if (e > 0.01) { golpes++; if (k % 2 == 1) impares++; } }
            ok &= golpes == 5 && impares == 0;
            check("latinos: la salsa con canciones rápidas va a salsa lenta (sus patrones, a la mitad: la clave entera en dos compases); con canciones de 96, a la de siempre", ok,
                String.format(Locale.US, "con la de 124: %.1f BPM, %d golpes de clave en 2 compases (%d fuera de sitio) · con la de 96: %.1f BPM", ps.T, golpes, impares, pr.T));
        }
        // 3 · con palabras
        String[][] pide = { { "hazla salsa", "salsa" }, { "conviértela en bachata", "bachata" }, { "algo de cumbia para bailar", "cumbia" }, { "un merengue", "merengue" },
            { "vallenato", "vallenato" }, { "dembow", "dembow" }, { "conviértela en reguetón", "dembow" }, { "un remix de reguetón", "" }, { "deep house", "deep" } };
        StringBuilder pw = new StringBuilder(); boolean pwOk = true;
        for (String[] q : pide) {
            NovaRemix.Pide d = NovaRemix.Pide.de(q[0]);
            String got = d.perso >= 0 ? NovaRemix.PNAME[d.perso] : "";
            NovaRemix.Opts o = mv0(new NovaRemix.Opts()); d.aplica(o);
            boolean ok = got.equals(q[1]) && (q[1].isEmpty() ? d.style == NovaRemix.REGUETON : o.perso == d.perso);
            if (!ok) pwOk = false;
            pw.append(ok ? "" : "✗ ").append('«').append(q[0]).append("» → ").append(got.isEmpty() ? "estilo " + d.style : got).append(" · ");
        }
        check("latinos: se piden con palabras («hazla salsa», «conviértela en bachata»…; «conviértela en reguetón» es el dembow, con su banda)", pwOk, pw.toString());

        // 4 · Nova los elige sola solo si tus canciones son latinas (por su etiqueta de género)
        StringBuilder el = new StringBuilder(); boolean elOk = true;
        int[] pistas = { NovaQC.pistaGenero("Salsa"), NovaQC.pistaGenero("Bachata · Latin"), NovaQC.pistaGenero("Reggaeton"), NovaQC.pistaGenero("Latin Pop"), NovaQC.pistaGenero("Rock · Pop"), NovaQC.pistaGenero("") };
        elOk &= pistas[0] == NovaRemix.SALSA && pistas[1] == NovaRemix.BACHATA && pistas[2] == NovaRemix.DEMBOW && pistas[3] == NovaQC.LATINA && pistas[4] == -1 && pistas[5] == -1;
        el.append("etiquetas → ").append(Arrays.toString(pistas)).append(" · ");
        boolean nunca = true;
        for (int sty : new int[] { -1, NovaRemix.FIESTA, NovaRemix.CHILL, NovaRemix.REGUETON, NovaRemix.ELECTRO }) {
            int g = NovaQC.eligeGenero(copies(b3), sty, null, -1);
            if (NovaRemix.latino(g)) nunca = false;
            el.append(sty).append(':').append(NovaRemix.PNAME[g]).append(' ');
        }
        int gs = NovaQC.eligeGenero(copies(b3), -1, null, NovaRemix.SALSA), gl = NovaQC.eligeGenero(copies(b3), -1, null, NovaQC.LATINA);
        elOk &= nunca && gs == NovaRemix.SALSA && (NovaRemix.latino(gl) || gl == NovaRemix.DEMBOW);
        el.append("· con «Salsa»: ").append(NovaRemix.PNAME[gs]).append(" · con «Latin»: ").append(NovaRemix.PNAME[gl]);
        check("latinos: Nova los elige sola solo si tus canciones son latinas por su etiqueta (y la que dice, primero)", elOk, el.toString());
    }

    /** Lo lejos que está T del ritmo que le gusta a pz (0: dentro; contando el doble y la mitad). */
    static double lejos(int pz, double T) {
        double d = 9;
        for (double x : new double[] { T, T * 2, T / 2 }) { double[] rg = NovaRemix.rango(pz, x); d = Math.min(d, x < rg[0] ? rg[0] / x - 1 : x > rg[1] ? x / rg[1] - 1 : 0); }
        return d;
    }

    static void banda82(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.2 beta 2 · la banda de Nova: los géneros, «convierte esta canción en…» y la mezcla por capas");
        List<NovaRemix.Song> b3 = base.subList(0, 3);
        double[] st = new double[5];
        // 1 · cada género con su banda: sus capas (las que lleva su receta), por partes, siguiendo los acordes; suena sin
        // pasarse ni romperse y bombea con sus bombos
        StringBuilder gi = new StringBuilder(); boolean gOk = true; double msMax = 0, segs = 0;
        for (int pz : new int[] { NovaRemix.MELODIC, NovaRemix.FESTIVAL, NovaRemix.DEEP, NovaRemix.INDUSTRIAL, NovaRemix.TECHNO, NovaRemix.HOUSE, NovaRemix.EDM, NovaRemix.HIPHOP, NovaRemix.AMBIENT }) {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.perso = pz;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
            float[] w = renderR(p, st); NovaRemix.Renderer r = lastR;
            int g = NovaBanda.genero(NovaRemix.PNAME[pz]);
            Set<String> partes = new TreeSet<>(); boolean forma = true, acOk = true;
            for (NovaSynth.Sonido so : p.sonidos) if (so.banda()) {
                partes.add(so.parte);
                // (8.2 beta 5 · con palmas solo en la entrada nueva, antes de que suene la canción)
                if (!so.forma.equals(NovaBanda.GENEROS[g]) || so.compases > 8 || (so.palmas && !(so.entrada != 0 && so.compas < 0))) forma = false;
                // (los acordes de cada golpe: los de la canción en ese golpe, ya en su tono)
                NovaRemix.Song sg = p.order.get(so.pista);
                if (so.ac == null || so.ac.length != Math.round(so.compases) * 4) { acOk = false; continue; }
                if (so.compas >= 0) for (int j = 0; j < so.ac.length; j += 3) {
                    int want = NovaRemix.shiftChord(sg.acordeEn(sg.tBar(sg.body + so.compas + j / 4.0) + 0.05), sg.fit ? sg.shift : 0);
                    if (so.ac[j] != want) acOk = false;
                }
            }
            boolean bat = NovaBanda.NIVEL[g][0] > 0;
            boolean ok = p.banda && p.genero == g && st[2] == 0 && st[3] == 1 && st[1] <= 0.892 && forma && acOk
                && (capa(p, "bateria") > 0) == bat && capa(p, "bajo") > 0 && partes.contains("drop") && (partes.contains("intro") || p.entrada == NovaBanda.E_CANCION)
                && (!bat || (r.kAt.length > 50 && Math.abs(r.bombeo - NovaBanda.BOMBEO[g]) < 1e-9))
                && p.partitura().contains("\"banda\":{\"genero\":\"" + NovaBanda.GENEROS[g] + "\"") && p.info().contains("\"banda\":true");
            if (!ok) gOk = false;
            msMax = Math.max(msMax, st[4] / st[0]); segs += st[0];
            gi.append(ok ? "" : "✗ ").append(NovaBanda.GENEROS[g]).append(String.format(Locale.US, " %.1f: ", p.T)).append(NovaRemix.nBanda(p)).append(" de la banda ")
                .append(partes).append(" · entrada ").append(NovaBanda.ENTRADAS[p.entrada]).append(String.format(Locale.US, " · %d bombos · pico %.2f · ", r.kAt.length, st[1]));
        }
        check("géneros: cada uno con su banda (sus capas, por partes, en piezas de hasta 8 compases y con los acordes de la canción), sin pasarse ni romperse y con su bombeo", gOk,
            gi + String.format(Locale.US, "(lo más lento: %.0f ms por segundo de remix)", msMax));
        check("géneros: hacer el remix con la banda no tarda mucho más (en el ordenador, menos de 120 ms por segundo de remix)", msMax < 120, String.format(Locale.US, "%.0f ms/s", msMax));
        entradas83(b3);
        estudio83(base);
        recetas83(base);
        mesa87(base);
        latinos86(base, dir);
        menosMas83(base);
        // 2 · sin las 4 pistas: ni palmas ni caja, ni acordes ni melodía en grooves y drops, y de las canciones se quitan los graves
        NovaRemix.Opts o0 = mv0(new NovaRemix.Opts()); o0.perso = NovaRemix.MELODIC; o0.novaSynth = false; o0.novaFx = false;
        NovaRemix.Plan p0 = NovaRemix.plan(copies(b3), o0);
        boolean armOk = true; for (NovaSynth.Sonido so : p0.sonidos) if (so.banda() && (so.t.equals("acordes") || so.t.equals("melodia")) && (so.parte.equals("groove") || so.parte.equals("drop"))) armOk = false;
        float[] wCon = renderM(p0, null, new HashSet<>(), st, null);
        Set<String> todas = new HashSet<>(); for (NovaRemix.Song sg : p0.order) todas.add(sg.src);
        float[] wSin = renderM(p0, null, todas, st, null);
        NovaRemix.Plan pnb = NovaRemix.plan(copies(b3), o0); pnb.sonidos.clear(); pnb.banda = false;
        float[] wNb = renderR(pnb, st);
        double a0 = wCon.length / 2.0 / SR * 0.3, a1 = wCon.length / 2.0 / SR * 0.6;
        double loCancion = loDiff(wCon, wSin, a0, a1), loSinBanda = subRms(wNb, a0, a1);
        check("sin las 4 pistas: la banda no toca palmas, caja, acordes ni melodía encima de la canción, y a las canciones se les quitan los graves (la batería y el bajo los pone la banda)",
            armOk && loCancion < loSinBanda * 0.25 && loSinBanda > 0.01, String.format(Locale.US, "graves de las canciones con la banda %.4f · sin ella %.4f", loCancion, loSinBanda));
        // 3 · con las 4 pistas: palmas y armonía, se separan la batería y el bajo de las canciones donde toca la banda y se
        // quitan de verdad («todo es batería»: de la canción no queda nada; «todo es resto»: suena entera)
        NovaRemix.Opts o1 = mv0(new NovaRemix.Opts()); o1.perso = NovaRemix.MELODIC; o1.pistas = true; o1.stems = true; o1.novaSynth = false; o1.novaFx = false;
        NovaRemix.Plan p1 = NovaRemix.plan(copies(b3), o1);
        boolean pal = false, arm = false, pt0 = true;
        for (NovaSynth.Sonido so : p1.sonidos) if (so.banda()) { if (so.palmas) pal = true; if (so.t.equals("acordes") && so.parte.equals("drop")) arm = true; }
        for (int v : p1.pt) if (v != 0) pt0 = false;
        FakeStems fbat = new FakeStems(1);
        NovaRemix.Renderer[] rk = new NovaRemix.Renderer[1];
        float[] wBat = renderM(p1, fbat, new HashSet<>(), st, rk);
        boolean clean = st[2] == 0 && st[3] == 1 && st[1] <= 0.892;
        float[] wBatSin = renderM(p1, new FakeStems(1), todas, st, null);
        float[] wResto = renderM(p1, new FakeStems(-1), new HashSet<>(), st, null), wRestoSin = renderM(p1, new FakeStems(-1), todas, st, null);
        double b0 = wBat.length / 2.0 / SR * 0.3, b1 = wBat.length / 2.0 / SR * 0.6;
        double queda = rmsDiff(wBat, wBatSin, b0, b1), entera = rmsDiff(wResto, wRestoSin, b0, b1);
        boolean pide = (fbat.asked & (NovaRemix.P_BAT | NovaRemix.P_BAJ)) == (NovaRemix.P_BAT | NovaRemix.P_BAJ) && !rk[0].decks.get(0).graves;
        check("con las 4 pistas: la banda toca palmas y armonía, sin pasos por pistas, y de las canciones se quitan de verdad su batería y su bajo",
            pal && arm && pt0 && pide && clean && queda < entera * 0.05 && entera > 0.02, String.format(Locale.US, "con «todo es batería» queda %.5f · con «todo es resto» %.4f · pide %d", queda, entera, fbat.asked));
        // 4 · «convierte esta canción en…»: con una sola, entera, con la intro de la banda sola antes de que entre y más cerca
        // del ritmo de su género (hasta un 25 %)
        NovaRemix.Opts oc = mv0(new NovaRemix.Opts()); oc.minutos = 5; NovaRemix.Pide.de("convierte esta canción en techno industrial").aplica(oc);   // (en la app se elige siempre un tiempo: 5 min)
        NovaRemix.Plan pc = NovaRemix.plan(copies(base.subList(0, 1)), oc);
        NovaRemix.Song sc = pc.order.get(0);
        float[] wc = renderR(pc, st); NovaRemix.Renderer rc = lastR;
        double off = rc.decks.get(0).outStart, introE = rms(wc, 0.2, Math.max(0.3, off - 0.2));
        String qcc = rc.qc();
        boolean cOk = pc.convierte && pc.banda && pc.perso == NovaRemix.INDUSTRIAL && pc.order.size() == 1 && sc.body + sc.len >= sc.bars() - 6 && sc.pre == sc.body
            && pc.minutos == 0 && !pc.secciones && qcc.contains("\"pide\":0.00")
            && pc.introBanda >= 4 && Math.abs(off - pc.introBanda * 4 * 60 / pc.T) < 0.01 && introE > 0.01 && pc.T >= 129.9 && st[2] == 0 && st[3] == 1 && st[1] <= 0.892;
        check("convierte: una canción entera en el género, con la intro de la banda sola antes y a su ritmo (aquí de 120 a 130)", cOk,
            String.format(Locale.US, "%s · desde el compás %d, %d compases de %d · intro de la banda %d compases (%.1f s, se oye %.3f) · ritmo %.1f · dura %.1f s (lo que ella; QC %s)", ids(pc), sc.body, sc.len, sc.bars(), pc.introBanda, off, introE, pc.T, st[0], qcc.replaceAll(".*\"nota\":\"(\\w+)\".*", "$1")));
        // 4b · una canción sin un ritmo de fiar: la banda no toca encima, y se avisa (no se hace como si la hubiera convertido)
        List<NovaRemix.Song> sr = copies(base.subList(0, 1)); sr.get(0).grid = false;
        NovaRemix.Opts osr = mv0(new NovaRemix.Opts()); osr.perso = NovaRemix.DEEP; osr.minutos = 5;
        NovaRemix.Plan psr = NovaRemix.plan(sr, osr);
        boolean avisa = false, pasos = false;
        for (String w : psr.warn) { if (w.contains("No he encontrado bien el ritmo") && w.contains("no puede tocar encima")) avisa = true; if (w.contains("entra y sale")) pasos = true; }
        check("convierte, sin ritmo de fiar: la banda no toca y lo avisa (sin hablar de pasos de entrada o de salida, que no hay)", psr.convierte && !psr.banda && NovaRemix.nBanda(psr) == 0 && avisa && !pasos, String.join(" | ", psr.warn));
        // 5 · el respiro en los drops largos (una canción de un solo estribillo largo): 8 de «paron» y 8 de subida
        List<NovaRemix.Song> uno = copies(base.subList(0, 1));
        NovaRemix.Song su = uno.get(0); su.secT = new double[] { su.barT[0] }; su.secK = new byte[] { (byte) NovaRemix.Frases.ESTRIBILLO };
        NovaRemix.Opts ou = mv0(new NovaRemix.Opts()); ou.perso = NovaRemix.FESTIVAL;
        NovaRemix.Plan pu = NovaRemix.plan(uno, ou);
        int paron = 0, sube = 0; for (NovaSynth.Sonido so : pu.sonidos) if (so.banda() && so.t.equals("bajo")) { if (so.parte.equals("paron")) paron += Math.round(so.compases); if (so.parte.equals("subida")) sube += Math.round(so.compases); }
        float[] wu = renderR(pu, st); NovaRemix.Renderer ru = lastR;
        NovaSynth.Sonido pa = null; for (NovaSynth.Sonido so : pu.sonidos) if (so.banda() && so.t.equals("bateria") && so.parte.equals("paron")) { pa = so; break; }
        double loPa = -1, loDr = -1;
        if (pa != null) { NovaRemix.Deck d = ru.decks.get(0); double t0 = d.outBarF(d.s.body + pa.compas), t1 = d.outBarF(d.s.body + pa.compas + pa.compases); loPa = subRms(wu, t0 + 0.3, t1 - 0.3); loDr = subRms(wu, t0 - 4 * 4 * d.beatSec, t0 - 0.3); }
        check("respiro: en un drop largo, tras 16 compases, 8 sin bombo ni bajo y 8 de subida, y vuelve el drop", paron >= 8 && sube >= 8 && pa != null && loPa < loDr * 0.3 && st[2] == 0,
            String.format(Locale.US, "%d compases de respiro y %d de subida · graves en el respiro %.4f, en el drop %.4f", paron, sube, loPa, loDr));
        // 6 · el último golpe antes de un corte, la banda calla (con el parón o el frenazo de la que se va)
        NovaRemix.Opts ok2 = mv0(new NovaRemix.Opts()); ok2.perso = NovaRemix.FESTIVAL; ok2.novaFx = false; ok2.novaSynth = false; ok2.order = new int[] { 0, 1, 2 };
        ok2.tType = new int[] { NovaRemix.CORTE, NovaRemix.CORTE }; ok2.tBars = new int[] { 1, 1 };
        NovaRemix.Plan pk = NovaRemix.plan(copies(b3), ok2);
        float[] wk = renderR(pk, st); NovaRemix.Renderer rk2 = lastR;
        double aEnd = rk2.decks.get(1).outStart, bt = rk2.decks.get(0).beatSec;
        double sil = rms(wk, aEnd - bt + 0.03, aEnd - 0.01), antes = rms(wk, aEnd - 3 * bt, aEnd - 2 * bt), luego = rms(wk, aEnd + 0.02, aEnd + bt);
        check("corte: en el último golpe antes de un corte la banda también calla, y vuelve de golpe con la nueva", sil < antes * 0.1 && luego > antes * 0.3 && st[2] == 0,
            String.format(Locale.US, "último golpe %.5f · antes %.4f · después %.4f", sil, antes, luego));
        // 7 · «escuchar el paso» con la banda: lo que ya sonaba al empezar sigue sonando desde ahí
        NovaRemix.Opts ob = mv0(new NovaRemix.Opts()); ob.perso = NovaRemix.DEEP;
        NovaRemix.Plan pb = NovaRemix.plan(copies(b3), ob);
        NovaRemix.Plan pv = NovaRemix.preview(pb, 0);
        boolean desde0 = false, bajo = true;
        for (NovaSynth.Sonido so : pv.sonidos) if (so.banda()) { if (so.pista == 0 && so.compas == 0 && so.t.equals("bateria")) desde0 = true; if (so.compas < 0 || so.ac == null || so.ac.length != Math.round(so.compases) * 4) bajo = false; }
        renderR(pv, st);
        check("escuchar el paso: con la banda desde el principio del trozo (lo que ya sonaba, cortado ahí)", pv.banda && desde0 && bajo && st[2] == 0 && st[3] == 1, ids(pv) + " · " + NovaRemix.nBanda(pv) + " de la banda");
        // 8 · sin la banda («sin tu banda»), como antes: sus ritmos, sus colchones y sus arpegios; con ella, ni ritmos ni colchones
        NovaRemix.Opts os = mv0(new NovaRemix.Opts()); os.perso = NovaRemix.MELODIC; os.banda = false;
        NovaRemix.Plan ps = NovaRemix.plan(copies(b3), os);
        NovaRemix.Opts ot = mv0(new NovaRemix.Opts()); ot.perso = NovaRemix.MELODIC;
        NovaRemix.Plan ptb = NovaRemix.plan(copies(b3), ot);
        check("sin tu banda: como antes (su caja de ritmos, colchones y arpegios, y el melódico de Melodic Techno); con ella, eso lo toca la banda",
            !ps.banda && NovaRemix.nBanda(ps) == 0 && cuenta(ps, "ritmo") > 0 && ps.melodico && cuenta(ptb, "ritmo") == 0 && cuenta(ptb, "colchon") == 0 && cuenta(ptb, "arpegio") == 0 && ptb.banda,
            "sin banda: " + cuenta(ps, "ritmo") + " ritmos, " + (cuenta(ps, "arpegio") + cuenta(ps, "colchon")) + " arpegios y colchones · con banda: " + NovaRemix.nBanda(ptb) + " de la banda");
        writeWav(dir + "/banda-convierte-industrial.wav", wc, (int) Math.round(wc.length / 2.0));
    }

    // ---------------------------------------------------------------- 8.2 beta 3 · Nova QC completo
    /** Si s es un JSON válido (lo lee la app con org.json: sin NaN ni comas de más). */
    static boolean jsonOk(String s) { int[] at = { 0 }; try { jv(s, at); jws(s, at); return at[0] == s.length(); } catch (RuntimeException e) { return false; } }
    static void jws(String s, int[] at) { while (at[0] < s.length() && Character.isWhitespace(s.charAt(at[0]))) at[0]++; }
    static void jv(String s, int[] at) {
        jws(s, at); char c = s.charAt(at[0]);
        if (c == '{' || c == '[') {
            char fin = c == '{' ? '}' : ']'; at[0]++; jws(s, at);
            if (s.charAt(at[0]) == fin) { at[0]++; return; }
            while (true) {
                if (c == '{') { jws(s, at); jstr(s, at); jws(s, at); if (s.charAt(at[0]++) != ':') throw new RuntimeException(); }
                jv(s, at); jws(s, at);
                char d = s.charAt(at[0]++); if (d == fin) return; if (d != ',') throw new RuntimeException();
            }
        }
        if (c == '"') { jstr(s, at); return; }
        for (String w : new String[] { "true", "false", "null" }) if (s.startsWith(w, at[0])) { at[0] += w.length(); return; }
        int a = at[0]; while (at[0] < s.length() && "+-0123456789.eE".indexOf(s.charAt(at[0])) >= 0) at[0]++;
        if (a == at[0]) throw new RuntimeException();
        Double.parseDouble(s.substring(a, at[0]));
    }
    static void jstr(String s, int[] at) { if (s.charAt(at[0]++) != '"') throw new RuntimeException(); while (true) { char c = s.charAt(at[0]++); if (c == '\\') at[0]++; else if (c == '"') return; else if (c < 0x20) throw new RuntimeException(); } }

    /** Quita las subidas de un plan (las de Nova y las de su banda, que pasan a «groove»): para ver que el QC las pone. */
    static void sinSubidas(NovaRemix.Plan p) {
        p.sonidos.removeIf(so -> !so.banda() && (so.t.equals("subida") || so.t.equals("redoble") || so.t.equals("arpegio")));
        for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.parte.equals("subida")) so.parte = "groove";
    }

    // ============================================================ 8.2 beta 4 · el productor: la línea por secciones, el género que elige y los retoques
    static void prod82(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.2 beta 4 · el productor: la línea por secciones, el género que elige Nova y los retoques por secciones");
        List<NovaRemix.Song> b3 = base.subList(0, 3), b1 = base.subList(0, 1);
        NovaAudioEngine.DecoderFactory fac = src -> new Dec(SONGS.get(src));
        // 1 · la línea por secciones (con su banda): seguidas, de principio a fin, con su intro, sus subidas y sus drops
        {
            NovaRemix.Opts op = new NovaRemix.Opts(); op.perso = NovaRemix.FESTIVAL;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
            NovaQC.Ficha f = NovaQC.mira(p, null);
            List<NovaQC.Seccion> l = f.secs;
            boolean seguidas = !l.isEmpty() && l.get(0).j0 == 0 && l.get(l.size() - 1).j1 == f.linea.n && Math.abs(l.get(l.size() - 1).t1 - f.dura) < 0.01;
            for (int q = 1; q < l.size(); q++) if (l.get(q).j0 != l.get(q - 1).j1) seguidas = false;
            Set<String> ks = new HashSet<>(); for (NovaQC.Seccion s : l) ks.add(s.k);
            String js = "{" + NovaQC.lineaJson(f, p) + "}";
            String forma = NovaQC.forma(l);
            check("la línea por secciones (con su banda): seguidas de principio a fin, con su intro, sus subidas y sus drops, su forma y su JSON válido",
                seguidas && ks.contains("intro") && ks.contains("subida") && ks.contains("drop") && jsonOk(js) && forma.startsWith("Intro") && js.contains("\"genero\":\"Festival EDM\""),
                l.size() + " secciones · " + forma);
            NovaRemix.Plan ps = NovaRemix.plan(copies(b3), new NovaRemix.Opts());
            NovaQC.Ficha fs = NovaQC.mira(ps, null);
            boolean sinB = !fs.secs.isEmpty(); for (NovaQC.Seccion s : fs.secs) if (s.banda) sinB = false;
            check("sin su banda, la línea va por las partes de cada canción", sinB && jsonOk("{" + NovaQC.lineaJson(fs, ps) + "}"), fs.secs.size() + " secciones · " + NovaQC.forma(fs.secs));
        }
        // 2 · el género que elige Nova (con su banda, sin pasar del 25 % de ritmo) y lo que pides «para qué»
        {
            List<Integer> none = new ArrayList<>();
            int g1 = NovaQC.eligeGenero(copies(b1), -1, none), g3 = NovaQC.eligeGenero(copies(b3), -1, none);
            int gd = NovaQC.eligeGenero(copies(base.subList(3, 4)), -1, none);
            int gf = NovaQC.eligeGenero(copies(b1), NovaRemix.FIESTA, none), gc = NovaQC.eligeGenero(copies(b1), NovaRemix.CHILL, none);
            List<Integer> ev = new ArrayList<>(); ev.add(g1);
            int g1b = NovaQC.eligeGenero(copies(b1), -1, ev);
            boolean ritmo = true;
            for (int[] x : new int[][] { { 0, g1 }, { 3, gd } }) {
                double[] rg = NovaRemix.PRITMO[x[1]]; double bp = base.get(x[0]).bpm;
                if (rg != null) { double d = 9; for (double y : new double[] { bp, bp * 2, bp / 2 }) d = Math.min(d, y < rg[0] ? rg[0] / y - 1 : y > rg[1] ? y / rg[1] - 1 : 0); if (d > 0.25) ritmo = false; }
            }
            NovaRemix.Pide q1 = NovaRemix.Pide.de("algo para correr"), q2 = NovaRemix.Pide.de("para estudiar tranquilo"), q3 = NovaRemix.Pide.de("para conducir de noche");
            check("el productor elige un género con su banda que casa con el ritmo (como mucho un 25 %), y otro si el último fue ese; «para correr», «para estudiar» y «para conducir de noche» se entienden",
                ritmo && g1b != g1 && (gf == NovaRemix.FESTIVAL || gf == NovaRemix.EDM || gf == NovaRemix.HOUSE) && (gc == NovaRemix.DEEP || gc == NovaRemix.AMBIENT || gc == NovaRemix.MELODIC)
                    && q1.style == NovaRemix.FIESTA && q2.style == NovaRemix.CHILL && q3.style == NovaRemix.ELECTRO,
                "1: " + NovaRemix.PNAME[g1] + " · 3: " + NovaRemix.PNAME[g3] + " · 96 BPM: " + NovaRemix.PNAME[gd] + " · fiesta: " + NovaRemix.PNAME[gf] + " · chill: " + NovaRemix.PNAME[gc] + " · sin repetir: " + NovaRemix.PNAME[g1b]);
        }
        // 3 · rehacer un proyecto: la elegida de tres versiones, hecha otra vez solo con su semilla, sale igual
        long seed;
        NovaRemix.Opts op3 = new NovaRemix.Opts(); op3.perso = NovaRemix.MELODIC;
        {
            NovaQC.Produccion pr = NovaQC.produce(copies(b3), op3, new long[] { 0, 1234567, 7654321 }, null, fac, null, null);
            seed = pr.elegida.semilla; String part = firma(pr.plan());
            NovaQC.Produccion p1 = NovaQC.produce(copies(b3), op3, new long[] { seed }, null, fac, null, null);
            String part1 = firma(p1.plan());
            // (y la segunda, la de «Otra versión», igual)
            long s2 = pr.segunda.semilla;
            String sg1 = firma(NovaQC.produce(copies(b3), op3, new long[] { s2 }, null, fac, null, null).plan());
            check("rehacer un proyecto: la elegida de las tres versiones (y la segunda), hecha otra vez solo con su semilla (y sus pruebas en corto), sale igual", part1.equals(part) && sg1.equals(firma(pr.segunda.plan)),
                "semillas " + seed + " y " + s2 + " · " + (part1.equals(part) ? "igual" : "DISTINTA") + " · " + (sg1.equals(firma(pr.segunda.plan)) ? "igual" : "DISTINTA"));
        }
        // 4 · los retoques: solo cambia esa sección
        {
            NovaRemix.Plan p = NovaQC.produce(copies(b3), op3, new long[] { seed }, null, fac, null, null).plan();
            NovaQC.Ficha f = NovaQC.mira(p, null);
            NovaQC.Seccion drop = null; for (NovaQC.Seccion s : f.secs) if (s.k.equals("drop") && s.j0 > 8) { drop = s; break; }
            if (drop == null) { check("hay un drop para retocar", false, NovaQC.forma(f.secs)); return; }
            String antes = fuera(f.linea, drop.j0, drop.j1);
            String m1 = NovaQC.retoca(p, drop.j0, drop.j1, "otro");
            NovaQC.Ficha f2 = NovaQC.mira(p, null);
            int alt = 0; for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.alt > 0) alt++;
            check("«otro drop»: su banda toca otra variante en ese drop y lo demás no cambia", m1 != null && antes.equals(fuera(f2.linea, drop.j0, drop.j1)) && alt > 0, m1 + " · " + alt + " sonidos con otra variante");
            int sub0 = subidaAntes(f2.linea, drop.j0);
            String m2 = NovaQC.retoca(p, drop.j0, drop.j1, "subida");
            NovaQC.Ficha f3 = NovaQC.mira(p, null);
            int sub1 = subidaAntes(f3.linea, drop.j0);
            check("«subida más larga»: la subida antes de ese drop dura más (hasta 8 compases)", m2 != null && sub1 > sub0 && sub1 <= 8, m2 + " · " + sub0 + " → " + sub1 + " compases");
            NovaQC.Seccion sd = null; for (NovaQC.Seccion s : f3.secs) if (s.k.equals("drop")) { sd = s; break; }
            NovaRemix.Renderer r0 = new NovaRemix.Renderer(p, fac, voices(p.T, p.order.size()));
            double ca = Math.max(0, sd.j0 - 2) * f3.linea.bar;
            int en0 = voicesEn(r0, ca, sd.t1); r0.close();
            String m3 = NovaQC.retoca(p, Math.max(0, sd.j0 - 2), sd.j1, "calla");
            NovaRemix.Renderer r1 = new NovaRemix.Renderer(p, fac, voices(p.T, p.order.size()));
            int en1 = voicesEn(r1, ca, sd.t1), tot1 = r1.voices.size(); r1.close();
            check("«sin mi voz aquí»: Nova no dice nada en esa sección (y sí en lo demás)", m3 != null && en0 > 0 && en1 == 0 && tot1 > 0, m3 + " · antes " + en0 + " frases ahí, después " + en1 + " (en todo el remix " + tot1 + ")");
            NovaRemix.Plan q = NovaQC.produce(copies(b3), op3, new long[] { seed }, null, fac, null, null).plan();
            NovaQC.retoca(q, drop.j0, drop.j1, "otro"); NovaQC.retoca(q, drop.j0, drop.j1, "subida"); NovaQC.retoca(q, Math.max(0, sd.j0 - 2), sd.j1, "calla");
            check("un proyecto con sus retoques, rehecho (su semilla y sus retoques en orden), sale igual", firma(q).equals(firma(p)), "");
            // (que respire más: en uno de 8 minutos, con sus respiros)
            NovaRemix.Opts o8 = new NovaRemix.Opts(); o8.perso = NovaRemix.FESTIVAL; o8.minutos = 8;
            NovaRemix.Plan p8 = NovaRemix.plan(copies(b3), o8);
            NovaQC.Ficha f8 = NovaQC.mira(p8, null);
            NovaQC.Seccion rs = null; for (NovaQC.Seccion s : f8.secs) if ((s.k.equals("respiro") || s.k.equals("ritmo")) && s.pista >= 0) { rs = s; break; }
            int fx0 = 0; for (List<NovaFx.Spec> l : p8.fx) fx0 += l.size();
            String m4 = rs == null ? null : NovaQC.retoca(p8, rs.j0, rs.j1, "respiro");
            int fx1 = 0; for (List<NovaFx.Spec> l : p8.fx) fx1 += l.size();
            StringBuilder ks8 = new StringBuilder(); for (NovaQC.Seccion s : f8.secs) ks8.append(s.k).append(s.pista).append(' ');
            check("«que respire más» (o «un respiro aquí», en un ritmo): la canción se aparta ahí", m4 != null && fx1 == fx0 + 1, m4 + " · " + ks8);
            // (sin su banda, de varias canciones: en cada estribillo, «otra variante», «subida antes» —también donde empieza o
            //  entra la canción: su subida acaba justo donde empieza— y «sin mi voz aquí» hacen su cambio)
            NovaRemix.Opts os = new NovaRemix.Opts(); os.seed = 11;
            NovaQC.Ficha fs = NovaQC.mira(NovaRemix.plan(copies(b3), os), null);
            int hechos = 0, total = 0, justas = 0, subs = 0; StringBuilder no = new StringBuilder();
            for (NovaQC.Seccion s : fs.secs) {
                if (!s.k.equals("estribillo") || s.j0 < 4) continue;
                for (String que : new String[] { "otro", "subida", "calla" }) {
                    NovaRemix.Plan q2 = NovaRemix.plan(copies(b3), os);
                    String m = NovaQC.retoca(q2, s.j0, s.j1, que);
                    total++;
                    if (m != null) hechos++; else no.append(s.j0).append('/').append(que).append(' ');
                    if (m != null && que.equals("subida")) {
                        subs++;
                        NovaSynth.Sonido su = null; for (NovaSynth.Sonido so : q2.sonidos) if (so.t.equals("subida") && !so.banda()) su = so;
                        NovaQC.Linea L2 = NovaQC.linea(q2); NovaRemix.Deck d = L2.r.decks.get(su.pista);
                        double fin = d.outBarF(d.s.body + su.compas + su.compases);
                        if (Math.abs(fin - s.j0 * L2.bar) < 0.3 * L2.bar) justas++;
                        L2.r.close();
                    }
                }
            }
            check("sin su banda (de varias canciones): «otra variante», «subida antes» (también donde entra la canción, y acaba justo ahí) y «sin mi voz aquí», en cada estribillo",
                total >= 9 && hechos == total && subs > 0 && justas == subs, hechos + " de " + total + " · subidas que acaban en su sitio: " + justas + " de " + subs + (no.length() > 0 ? " · no: " + no : ""));
        }
    }
    /** Lo que suena en un plan, en una firma: su partitura, su resumen, sus sonidos (con su variante), sus efectos y donde calla. */
    static String firma(NovaRemix.Plan p) {
        StringBuilder b = new StringBuilder(p.partitura()).append('|').append(p.info());
        for (NovaSynth.Sonido so : p.sonidos) b.append('|').append(so.t).append(so.pista).append('@').append(so.compas).append('+').append(so.compases).append(so.parte).append(so.alt);
        for (List<NovaFx.Spec> l : p.fx) b.append('|').append(l.size());
        for (double[] x : p.calla) b.append('|').append(x[0]).append('-').append(x[1]);
        return b.toString();
    }
    /** La banda de la línea fuera de los compases [j0, j1): su parte y su variante, compás a compás. */
    static String fuera(NovaQC.Linea L, int j0, int j1) {
        StringBuilder b = new StringBuilder();
        for (int j = 0; j < L.n; j++) { if (j >= j0 && j < j1) continue; b.append(L.banda[j]).append(L.bq[j] >= 0 ? L.bs.get(L.bq[j]).alt : -1).append(','); }
        return b.toString();
    }
    static int subidaAntes(NovaQC.Linea L, int jd) { int n = 0; for (int j = jd - 1; j >= 0 && "subida".equals(L.banda[j]); j--) n++; return n; }
    static int voicesEn(NovaRemix.Renderer r, double a, double b) { int n = 0; for (NovaRemix.Voice v : r.voices) { double va = v.at / (double) SR, vb = (v.at + v.c.dryEnd) / (double) SR; if (va < b && vb > a) n++; } return n; }

    static void qc82(List<NovaRemix.Song> base, String dir) throws Exception {
        System.out.println("\n== 8.2 beta 3 · Nova QC completo: lo creativo, tres versiones y correcciones solas");
        List<NovaRemix.Song> b3 = base.subList(0, 3), b1 = base.subList(0, 1);
        NovaAudioEngine.DecoderFactory fac = src -> new Dec(SONGS.get(src));
        double[] st = new double[5];
        // 1 · la ficha: mira el plan sin tocarlo, con sus momentos, sus bloques y su huella
        {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.perso = NovaRemix.FESTIVAL;
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), op);
            String antes = p.info(); int ns = p.sonidos.size();
            long t0 = System.nanoTime();
            NovaQC.Ficha f = NovaQC.mira(p, null);
            double ms = (System.nanoTime() - t0) / 1e6;
            NovaRemix.Renderer r = new NovaRemix.Renderer(p, fac, new NovaRemix.Voices());
            boolean ok = f.mom.size() >= 3 && f.mom.get(0).tipo.equals("entrada") && f.drops >= 2 && f.bloques >= 10 && f.huella.matches("1\\|6\\|\\d+\\|3\\|[IGSDPF]+\\|[fbelcpm]*\\|[0-9-]*\\|[0-9a-f]+")
                && f.puntos >= 0 && f.puntos <= 100 && Math.abs(f.dura - r.total / (double) SR) < 0.01 && p.info().equals(antes) && p.sonidos.size() == ns && jsonOk(f.json()) && ms < 2000;
            r.close();
            check("la ficha: Nova mira el plan sin tocarlo (momentos, drops, bloques de 8 compases y su huella) y su JSON es válido", ok,
                String.format(Locale.US, "%d momentos (%d drops, %d con subida, %d que se notan), %d bloques, %d repetidos · huella %s · %.0f puntos · %.0f ms", f.mom.size(), f.drops, f.conSubida, f.fuertes, f.bloques, f.repetidos, f.huella, f.puntos, ms));
        }
        // 2 · un drop sin subida: Nova se la pone (con su banda: a subir, y su hueco antes del drop) y ya se nota
        {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.perso = NovaRemix.MELODIC;
            NovaQC.Version v = new NovaQC.Version(0, NovaRemix.plan(copies(b3), op));
            sinSubidas(v.plan);
            v.f = NovaQC.mira(v.plan, null);
            int sin = 0; for (NovaQC.Momento m : v.f.mom) if (m.drop && !m.sube) sin++;
            int k = NovaQC.corrige(v);
            v.f = NovaQC.mira(v.plan, null);
            int sin2 = 0, flojos = 0; for (NovaQC.Momento m : v.f.mom) if (m.drop) { if (!m.sube) sin2++; if (!m.fuerte()) flojos++; }
            boolean dice = false; for (String c : v.corr) if (c.contains("entraba sin avisar")) dice = true;
            check("sin subidas: Nova pone a su banda a subir antes de cada drop (y dice dónde), y después todos llegan avisados", sin >= 1 && k >= 1 && sin2 == 0 && dice && flojos <= 1,
                sin + " drops sin subida → " + sin2 + " · " + flojos + " flojos · " + v.corr);
            // (y sin banda: la subida y el redoble de Nova; el redoble, nunca encima de una voz)
            NovaRemix.Opts os = mv0(new NovaRemix.Opts());
            NovaQC.Version w = new NovaQC.Version(0, NovaRemix.plan(copies(b3), os));
            sinSubidas(w.plan);
            w.f = NovaQC.mira(w.plan, null);
            int n0 = w.plan.sonidos.size(), sinW = 0; for (NovaQC.Momento m : w.f.mom) if (m.drop && !m.sube) sinW++;
            NovaQC.corrige(w);
            boolean voz = false; int subidas = 0;
            for (NovaSynth.Sonido so : w.plan.sonidos) {
                if (so.t.equals("subida")) subidas++;
                if (so.t.equals("redoble")) { NovaRemix.Song s = w.plan.order.get(so.pista); if (s.cantaEn(s.body + so.compas, s.body + so.compas + so.compases, true)) voz = true; }
            }
            w.f = NovaQC.mira(w.plan, null);
            int sinW2 = 0; for (NovaQC.Momento m : w.f.mom) if (m.drop && !m.sube) sinW2++;
            check("sin banda: la subida de Nova (y su redoble, nunca sobre una voz)", sinW == 0 || (subidas > 0 && sinW2 < sinW && !voz && w.plan.sonidos.size() > n0),
                sinW + " sin subida → " + sinW2 + " · " + subidas + " subidas · " + w.corr);
        }
        // 3 · los bloques que ya han sonado igual dos veces: otra variante de la banda (otro charles, otro bajo…), que suena distinta y limpia
        {
            NovaQC.Version v = null; NovaRemix.Opts oc = null;
            for (long seed : new long[] { 0, 11, 22, 33, 44 }) {
                NovaRemix.Opts o = mv0(new NovaRemix.Opts()); o.minutos = 5; NovaRemix.Pide.de("convierte esta canción en melodic techno").aplica(o); o.seed = seed;
                NovaQC.Version x = new NovaQC.Version(seed, NovaRemix.plan(copies(b1), o));
                x.f = NovaQC.mira(x.plan, null);
                if (!x.f.rep.isEmpty()) { v = x; oc = o; break; }
            }
            if (v == null) check("variar: una conversión con bloques repetidos", false, "ninguna de 5 semillas repite un bloque");
            else {
                int rep0 = v.f.repetidos;
                NovaQC.corrige(v);
                int alt = 0; for (NovaSynth.Sonido so : v.plan.sonidos) if (so.banda() && so.alt != 0) alt++;
                NovaQC.Ficha f2 = NovaQC.mira(v.plan, null);
                NovaRemix.Plan igual = NovaRemix.plan(copies(b1), oc);
                float[] w0 = renderR(igual, st); double[] st0 = st.clone();
                float[] w1 = renderR(v.plan, st);
                int[] b = v.f.rep.get(0); NovaRemix.Deck d = lastR.decks.get(b[0]);
                double a = d.outBarF(d.s.body + b[1]), z = d.outBarF(d.s.body + b[2]);
                double dif = rmsDiff(w0, w1, a, z), lv = rms(w1, a, z);
                check("variar: los bloques repetidos llevan otra variante de la banda, que suena distinta y limpia, y ya no se repiten",
                    rep0 > 0 && alt > 0 && f2.repetidos < rep0 && dif > 0.1 * lv && st[2] == 0 && st[3] == 1 && st0[2] == 0 && st[1] < 1.01,
                    String.format(Locale.US, "%d repetidos → %d · %d sonidos con otra variante · en %.1f–%.1f s cambia %.4f (suena %.4f) · %s", rep0, f2.repetidos, alt, a, z, dif, lv, v.corr));
            }
        }
        // 4 · la huella: la misma semilla da la misma versión; si se parece a uno de tus últimos remixes, se nota en su identidad
        {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.perso = NovaRemix.HOUSE;
            NovaQC.Version a = NovaQC.version(b3, op, 11, null), a2 = NovaQC.version(b3, op, 11, null), b = NovaQC.version(b3, op, 22, null);
            NovaQC.Version c = NovaQC.version(b3, op, 11, Arrays.asList(a.f.huella)), c2 = NovaQC.version(b3, op, 11, Arrays.asList(b.f.huella.replaceAll("\\|[0-9a-f]+$", "|00000000")));
            boolean ok = a.f.huella.equals(a2.f.huella) && a.puntosPlan == a2.puntosPlan && a.corr.equals(a2.corr) && c.f.parecido >= NovaQC.PARECIDO && c.f.identidad < 0.5
                && c2.f.parecido < c.f.parecido && c2.f.identidad > c.f.identidad;
            check("la huella: la misma semilla, la misma versión; parecida a uno de tus últimos remixes, baja su identidad", ok,
                String.format(Locale.US, "%s · consigo misma %.2f (identidad %.2f) · con otra %.2f (identidad %.2f)", a.f.huella, c.f.parecido, c.f.identidad, c2.f.parecido, c2.f.identidad));
        }
        // 5 · en chill no se fuerzan subidas ni drops
        {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.style = NovaRemix.CHILL;
            NovaQC.Version v = NovaQC.version(b3, op, 0, null);
            boolean fuerza = false; for (String c : v.corr) if (c.contains("sin avisar") || c.contains("no se notaba")) fuerza = true;
            check("chill: tranquilo a propósito (sin subidas ni vaciados forzados)", v.f.calma && !fuerza && v.f.progresion >= 0.5, v.f.json().replaceAll(",\"lista\".*", "") + " · " + v.corr);
        }
        // 6 · las tres versiones: las prueba en corto, elige la mejor (y guarda la segunda para «Otra versión») y lo dice en el QC
        for (int caso = 0; caso < 2; caso++) {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts());
            List<NovaRemix.Song> ss = b3;
            if (caso == 0) op.perso = NovaRemix.FESTIVAL;
            else { ss = b1; op.minutos = 5; NovaRemix.Pide.de("convierte esta canción en deep house").aplica(op); }
            long t0 = System.currentTimeMillis();
            double[] av = { -1 }; boolean[] sube = { true };
            NovaQC.Produccion pr = NovaQC.produce(ss, op, new long[] { 0, 11, 22 }, null, fac, null, x -> { if (x < av[0] - 1e-9) sube[0] = false; av[0] = x; });
            long ms = System.currentTimeMillis() - t0;
            NovaQC.Version e = pr.elegida, s2 = pr.segunda;
            boolean pruebasOk = !e.pruebas.isEmpty() && s2 != null && !s2.pruebas.isEmpty();
            for (NovaQC.Prueba x : e.pruebas) if (!(x.antes > -70 && x.antes < 0 && x.despues > -70 && x.despues < 0 && x.pico < 6 && x.nota >= 0 && x.nota <= 1 && !Double.isNaN(x.golpe))) pruebasOk = false;
            int claves = NovaQC.claves(e.plan, NovaQC.mira(e.plan, null)).size();
            String qc = NovaQC.junta("{\"dura\":1.0,\"nota\":\"bien\"}", pr, null);
            boolean jOk = jsonOk(qc) && qc.contains("\"versiones\":3") && qc.contains("\"creativa\":{") && qc.contains("\"segunda\":" + s2.semilla) && qc.contains("\"nota\":\"bien\"");
            // (la elegida y la segunda, enteras: limpias y de su duración)
            renderR(e.plan, st); double[] stE = st.clone();
            renderR(s2.plan, st);
            boolean limpias = stE[2] == 0 && stE[3] == 1 && st[2] == 0 && st[3] == 1;
            check("tres versiones" + (caso == 0 ? " (3 canciones, festival)" : " (convierte en deep house)") + ": prueba en corto las dos mejores, elige una (la segunda, para «Otra versión»), dice por qué y su QC es JSON válido",
                pr.versiones.size() == 3 && e != s2 && e.semilla != s2.semilla && pruebasOk && claves >= 1 && !pr.por.isEmpty() && jOk && limpias && av[0] == 1 && sube[0] && ms < 60000,
                String.format(Locale.US, "elegida v%d (semilla %d, %.0f puntos), segunda semilla %d · %d pruebas %s · %d ms (pruebas %d) · por: %s · %s", e.num, e.semilla, e.f.puntos, s2.semilla, e.pruebas.size(),
                    e.pruebas.isEmpty() ? "" : e.pruebas.get(0).json(), ms, pr.msPruebas, pr.por, e.corr));
        }
        // 8 · con las 4 pistas: Nova sabe que, donde toca su banda, a la canción se le quitan su batería y su bajo (como al
        // tocarlo), así que sus respiros bajan de verdad y sus drops se notan: no los «corrige» sin hacer falta
        {
            NovaRemix.Opts op = mv0(new NovaRemix.Opts()); op.minutos = 5; NovaRemix.Pide.de("convierte esta canción en melodic techno").aplica(op);
            NovaRemix.Opts o4 = op.copia(); o4.stems = true; o4.pistas = true;
            // (una canción de un solo estribillo largo, como la del respiro: su banda hace un respiro y vuelve el drop)
            List<NovaRemix.Song> uno = copies(base.subList(0, 1));
            NovaRemix.Song su = uno.get(0); su.secT = new double[] { su.barT[0] }; su.secK = new byte[] { (byte) NovaRemix.Frases.ESTRIBILLO };
            NovaQC.Version v4 = NovaQC.version(uno, o4, 0, null), v0 = NovaQC.version(uno, op, 0, null);
            boolean corr = false; for (String c : v4.corr) if (c.contains("respiro") || c.contains("no se notaba")) corr = true;
            check("con las 4 pistas: sabe que su banda quita la batería y el bajo de la canción (sus respiros bajan de verdad y sus drops se notan), así que no corrige de más",
                v4.plan.pistas && v4.plan.banda && v4.f.respiros >= 1 && v4.f.respirosOk == v4.f.respiros && v4.f.drops >= 1 && v4.f.fuertes == v4.f.drops && !corr && v4.corr.size() <= v0.corr.size(),
                String.format(Locale.US, "%s · %d respiros (%d se notan) · %d drops (%d se notan) · %s · sin las 4 pistas: %s", v4.plan.order.get(0).id, v4.f.respiros, v4.f.respirosOk, v4.f.drops, v4.f.fuertes, v4.corr, v0.corr));
        }
        // 7 · la Cabina: una sola ficha, junta con lo técnico
        {
            NovaRemix.Plan p = NovaRemix.plan(copies(b3), mv0(new NovaRemix.Opts()));
            String qc = NovaQC.junta("{\"dura\":1.0,\"nota\":\"bien\"}", null, NovaQC.mira(p, null));
            check("la Cabina: su QC lleva la ficha creativa (una versión) y es JSON válido", jsonOk(qc) && qc.contains("\"versiones\":1") && qc.contains("\"creativa\":{") && qc.contains("\"notaCreativa\""), qc.length() + " caracteres");
        }
    }
}
