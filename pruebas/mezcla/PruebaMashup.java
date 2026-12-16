import java.io.*;
import java.util.*;

/**
 * 8.4 beta 6 · Prueba del mashup (NovaMashup), en el ordenador.
 * Dos canciones hechas aquí, con lo que se sabe de verdad: la de la voz (86 BPM, en Do; canta un pitido en cada golpe
 * desde su compás 4) y la de la música (90 BPM, en Re; su «voz» canta desde su compás 8). Sus compases se le dan a
 * NovaMashup un poco mal medidos (como los da el oído de Nova: un 0,3 % largos o cortos y bailando unos ms), para ver que
 * periodo() los afina, que el plan pone la voz a su ritmo y en su tono, que entra en el compás 8 de la música y que, al
 * mezclar, cada pitido cae sobre un golpe de la música de principio a fin (sin irse desviando).
 */
public class PruebaMashup {
    static final int SR = 44100;
    static int ok = 0, bad = 0;
    static void check(String what, boolean good, String info) {
        if (good) ok++; else bad++;
        System.out.println((good ? "BIEN  " : "MAL   ") + what + "  " + info);
    }
    static String f(double v) { return String.format(Locale.ROOT, "%.4f", v); }

    // la de la voz y la de la música, de verdad
    static final double BPM_A = 86, T0A = 0.8, DUR_A = 100; static final int VA0 = 4, VA1 = 28;
    static final double BPM_B = 90, T0B = 0.5, DUR_B = 150; static final int VB0 = 8, VB1 = 50;

    /** Golpes suaves (60 Hz, sin chasquido) en cada golpe, más fuertes en el «uno», y uno corto a mitad del cuarto: la
     *  música (estéreo, 16 bits), con su compás que se repite (como la música de verdad). */
    static void musica(File f, double bpm, double t0, double dur) throws IOException {
        int n = (int) (dur * SR); double beat = 60 / bpm;
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f), 1 << 16))) {
            for (int i = 0; i < n; i++) {
                double t = i / (double) SR, v = 0;
                if (t >= t0) {
                    double u = (t - t0) % beat; int g = (int) (((t - t0) / beat) % 4);
                    double amp = g == 0 ? 0.6 : g == 2 ? 0.4 : 0.22;
                    if (u < 0.15) v = amp * Math.sin(2 * Math.PI * 60 * u) * Math.min(1, u / 0.006) * Math.exp(-u / 0.05);
                    double u2 = u - beat / 2;
                    if (g == 3 && u2 >= 0 && u2 < 0.08) v += 0.2 * Math.sin(2 * Math.PI * 90 * u2) * Math.min(1, u2 / 0.006) * Math.exp(-u2 / 0.03);
                }
                short s = (short) Math.round(v * 32767);
                o.writeByte(s & 0xff); o.writeByte((s >> 8) & 0xff); o.writeByte(s & 0xff); o.writeByte((s >> 8) & 0xff);
            }
        }
    }
    /** Un pitido de hz en cada golpe entre los compases k0 y k1: la voz (mono, 16 bits). */
    static void voz(File f, double bpm, double t0, double dur, int k0, int k1, double hz) throws IOException {
        int n = (int) (dur * SR); double beat = 60 / bpm;
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f), 1 << 16))) {
            for (int i = 0; i < n; i++) {
                double t = i / (double) SR, v = 0;
                if (t >= t0 + k0 * 4 * beat && t < t0 + k1 * 4 * beat) {
                    double u = (t - t0) % beat;
                    if (u < 0.12) v = 0.3 * Math.sin(2 * Math.PI * hz * u) * Math.min(1, u / 0.004) * Math.min(1, (0.12 - u) / 0.01);
                }
                short s = (short) Math.round(v * 32767);
                o.writeByte(s & 0xff); o.writeByte((s >> 8) & 0xff);
            }
        }
    }
    /** La canción como la entiende Nova: sus compases un poco mal medidos (err: lo largos que salen; y bailando ±12 ms). */
    static NovaRemix.Song song(String id, double bpm, double t0, double dur, double err, int k0, int k1, int key, long seed) {
        NovaRemix.Song s = new NovaRemix.Song(id, id, id);
        Random r = new Random(seed);
        double bar = 240 / bpm, barMal = bar * err;
        int n = (int) ((dur - t0) / bar);
        s.barT = new double[n + 1];
        // (mal medidos alrededor del compás 0, como sale del oído: bien en un sitio y desviándose hacia los lados)
        for (int k = 0; k <= n; k++) s.barT[k] = t0 + k * barMal + (r.nextDouble() - 0.5) * 0.024;
        s.barT[0] = Math.max(0, s.barT[0]);
        s.dur = dur; s.bpm = 240 / barMal; s.key = key; s.keyOut = key; s.grid = true; s.conf = 3;
        s.beats = new double[n * 4]; for (int i = 0; i < n * 4; i++) s.beats[i] = s.barT[i / 4] + (i % 4) * barMal / 4;
        int m = (int) Math.ceil(dur / NovaEscucha.PASO); s.vt = new float[m];
        for (int i = 0; i < m; i++) { double t = i * NovaEscucha.PASO; s.vt[i] = t >= t0 + k0 * bar && t < t0 + k1 * bar ? 1f : 0f; }
        return s;
    }
    static double rms(File f, int ch) throws IOException {
        byte[] b = java.nio.file.Files.readAllBytes(f.toPath()); double e = 0; int n = b.length / 2;
        for (int i = 0; i < n; i++) { double v = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768.0; e += v * v; }
        return Math.sqrt(e / Math.max(1, n / ch));
    }

    public static void main(String[] a) throws Exception {
        File d = java.nio.file.Files.createTempDirectory("mashup").toFile();
        File instA = new File(d, "a-inst.pcm"), vozA = new File(d, "a-voz.pcm"), instB = new File(d, "b-inst.pcm"), vozB = new File(d, "b-voz.pcm");
        musica(instA, BPM_A, T0A, DUR_A); voz(vozA, BPM_A, T0A, DUR_A, VA0, VA1, 1000);
        musica(instB, BPM_B, T0B, DUR_B); voz(vozB, BPM_B, T0B, DUR_B, VB0, VB1, 500);

        // 1 · encajar
        double r0 = NovaMashup.ratio(120, 60), r1 = NovaMashup.ratio(86, 90);
        int sm = NovaMashup.mejorTono(0, 2, r1);
        check("ritmos en su octava (120 frente a 60 es el mismo) y 86→90 es un 4,7 % más rápida", Math.abs(r0 - 1) < 1e-9 && Math.abs(r1 - 90 / 86.0) < 1e-9, f(r0) + " " + f(r1));
        check("la voz en Do sobre música en Re: sube 2 semitonos (o lo que case igual de bien)", NovaRemix.keyCompat(NovaRemix.shiftKey(0, sm), 2) >= 0.85 && Math.abs(sm) <= 3, "semis " + sm);
        check("si encajan: mismo ritmo y tono = 2; un 10 % y tono que casa = 1; un 30 % = 0",
            NovaMashup.nivel(1.0, 1.0) == 2 && NovaMashup.nivel(1.10, 0.9) == 1 && NovaMashup.nivel(1.30, 1.0) == 0, NovaMashup.nivel(1.0, 1.0) + " " + NovaMashup.nivel(1.10, 0.9) + " " + NovaMashup.nivel(1.30, 1.0));

        // 2 · el compás de verdad
        NovaRemix.Song A = song("Voz", BPM_A, T0A, DUR_A, 1.003, VA0, VA1, 0, 1);
        NovaRemix.Song B = song("Música", BPM_B, T0B, DUR_B, 0.997, VB0, VB1, 2, 2);
        double gA = NovaMashup.barLen(A, 0, A.bars()), gB = NovaMashup.barLen(B, 0, B.bars());
        NovaMashup.Golpes onA = NovaMashup.golpes(instA), onB = NovaMashup.golpes(instB);
        double perA = NovaMashup.periodo(onA, gA), perB = NovaMashup.periodo(onB, gB);
        double eA = Math.abs(perA / (240 / BPM_A) - 1), eB = Math.abs(perB / (240 / BPM_B) - 1);
        check("periodo() afina el compás con la música entera (de un 0,3 % mal a menos de un 0,05 %)", eA < 5e-4 && eB < 5e-4,
            "A " + f(gA) + "→" + f(perA) + " (de verdad " + f(240 / BPM_A) + ") · B " + f(gB) + "→" + f(perB) + " (de verdad " + f(240 / BPM_B) + ")");

        // 3 · el plan
        double vrA = rms(vozA, 1), mrA = rms(instA, 2), mrB = rms(instB, 2);
        NovaMashup.Plan p = NovaMashup.planea(A, B, vrA, mrA, mrB, perA, perB, onA, onB);
        System.out.println("plan: " + p.json());
        System.out.println("dice: " + p.texto());
        check("el plan: la voz a su ritmo (un 4,7 % más rápida), entra en el compás 8 de la música y empieza en su compás 4",
            Math.abs(p.rate / (BPM_B / BPM_A) - 1) < 1e-3 && p.kb == VB0 && p.ka == VA0, "rate " + f(p.rate) + " ka " + p.ka + " kb " + p.kb);
        check("el plan: en su tono (casa con la música) y lo cuenta en palabras", p.kc >= 0.85 && p.nivel >= 1 && p.texto().startsWith("La voz de «Voz»") && p.porque.length() > 0,
            "semis " + p.semis + " kc " + f(p.kc) + " nivel " + p.nivel + " · " + p.porque);
        double barB = 240 / BPM_B;
        int kv = (int) Math.round((p.vuelve - T0B) / barB);
        check("la voz acaba mucho antes que la música: vuelve la suya en una frase (de 4 compases), después de acabar la otra",
            p.vuelve > p.vozFin && p.vuelve < p.dur && (kv - VB0) % 4 == 0, "vozFin " + f(p.vozFin) + " vuelve " + f(p.vuelve) + " (compás " + kv + ")");

        // 4 · mezclar
        float[] out; long total;
        try (NovaMashup.Mezclador mz = new NovaMashup.Mezclador(p, instB, vozA, vozB, vrA)) {
            total = mz.total(); out = new float[(int) total * 2]; int at = 0; float[] buf = new float[4096 * 2];
            while (true) { int k = mz.read(buf, 4096); if (k < 0) break; System.arraycopy(buf, 0, out, at * 2, k * 2); at += k; }
            check("mezcla la canción entera de la música (lo que dura)", at == total && Math.abs(total - DUR_B * SR) < SR, at + " de " + total);
        }
        double peak = 0; for (float v : out) peak = Math.max(peak, Math.abs(v));
        check("sin pasarse de volumen", peak < 1.0, "pico " + f(peak));
        // los pitidos de la voz (solo agudos: por encima de 700 Hz), dónde empiezan
        NovaAudioEngine.Biquad hp = new NovaAudioEngine.Biquad(); hp.set(NovaAudioEngine.Biquad.HIGHPASS, 800, 0.7, 0, SR);
        NovaAudioEngine.Biquad hp2 = new NovaAudioEngine.Biquad(); hp2.set(NovaAudioEngine.Biquad.HIGHPASS, 800, 0.7, 0, SR);
        int hop = 110; int nh = (int) (total / hop); double[] env = new double[nh];
        for (int h = 0; h < nh; h++) { double e = 0; for (int i = 0; i < hop; i++) { int j = h * hop + i; float l = hp.l(out[2 * j]); hp2.r(out[2 * j + 1]); e += l * l; } env[h] = Math.sqrt(e / hop); }
        double mx = 0; for (double v : env) mx = Math.max(mx, v);
        List<Double> on = new ArrayList<>(); boolean up = false;
        for (int h = 0; h < nh; h++) { if (!up && env[h] > 0.3 * mx) { up = true; on.add(h * hop / (double) SR); } else if (up && env[h] < 0.1 * mx) up = false; }
        double beatB = 60 / BPM_B; List<Double> dv = new ArrayList<>(); double maxLate = 0;
        for (double t : on) {
            if (t < p.b0 - 0.3 || t > p.vozFin - 0.5) continue;
            double k = Math.round((t - T0B) / beatB), dd = (t - (T0B + k * beatB)) * 1000;
            dv.add(dd); if (t > p.b0 + 0.75 * (p.vozFin - p.b0)) maxLate = Math.max(maxLate, Math.abs(dd));
        }
        Collections.sort(dv);
        double med = dv.isEmpty() ? 999 : dv.get(dv.size() / 2);
        double first = on.stream().filter(t -> t > p.b0 - 1).findFirst().orElse(-1.0);
        check("la voz entra en el compás 8 de la música (su primer pitido, en ese «uno»)", Math.abs(first - (T0B + VB0 * barB)) < 0.03, "primer pitido " + f(first) + " · compás 8 en " + f(T0B + VB0 * barB));
        check("cada pitido cae sobre un golpe de la música (de media, a menos de 20 ms) y al final no se ha desviado (menos de 35 ms)",
            dv.size() > 60 && Math.abs(med) < 20 && maxLate < 35, dv.size() + " pitidos · mediana " + f(med) + " ms · máximo en el último cuarto " + f(maxLate) + " ms");
        // y la voz de la música, donde vuelve (500 Hz: por debajo del filtro; se mira la diferencia con la música sola)
        double eAntes = 0, eDesp = 0; int na = 0, nd = 0;
        byte[] ib = java.nio.file.Files.readAllBytes(instB.toPath());
        for (int i = 0; i < total; i += 7) {
            double t = i / (double) SR; double m = (short) ((ib[4 * i] & 0xff) | (ib[4 * i + 1] << 8)) / 32768.0, x = out[2 * i] - m;
            if (t > p.vozFin + 1 && t < p.vuelve - 0.2) { eAntes += x * x; na++; }
            if (t > p.vuelve + barB && t < Math.min(p.dur - 3, T0B + VB1 * barB)) { eDesp += x * x; nd++; }
        }
        eAntes = Math.sqrt(eAntes / Math.max(1, na)); eDesp = Math.sqrt(eDesp / Math.max(1, nd));
        check("cuando vuelve la voz de la música, se oye (y antes, nada)", eDesp > 0.03 && eAntes < 0.01, "antes " + f(eAntes) + " · después " + f(eDesp));

        for (File x : d.listFiles()) x.delete(); d.delete();
        System.out.println();
        System.out.println(bad == 0 ? "TODO BIEN (" + ok + ")" : bad + " MAL de " + (ok + bad));
        if (bad > 0) System.exit(1);
    }
}
