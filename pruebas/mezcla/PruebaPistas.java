import java.io.*;
import java.util.*;

/**
 * 8.0 fase 6 · Prueba de las 4 pistas en el ordenador (pruebas/mezcla/pistas.sh), con los modelos de verdad:
 *  1) una canción de mentira hecha por partes: acordes desde el principio, batería desde los 3 s, bajo desde los 6 s y
 *     la voz de prueba desde los 9 s (así se sabe qué es cada cosa);
 *  2) NovaStems la separa a tandas (como el remix: block() tramas con ctx() de contexto a cada lado);
 *  3) se mide lo que se parece cada pista a la de verdad (SDR, en dB: 0 sería no separar nada), lo que se cuela donde
 *     esa pista aún no suena, que las cuatro juntas son la canción, que no hay saltos entre tandas y lo que tarda.
 * Uso: java PruebaPistas <voces.onnx> <bateria.onnx> <bajo.onnx> <voz-prueba.wav> [carpeta de salida]
 */
public class PruebaPistas {
    static final int SR = 44100;
    static int fails = 0;
    static void check(String what, boolean ok, String detail) { System.out.println((ok ? "BIEN " : "MAL  ") + what + (detail.isEmpty() ? "" : " · " + detail)); if (!ok) fails++; }
    static String f2(double x) { return String.format(Locale.US, "%.2f", x); }

    public static void main(String[] a) throws Exception {
        String out = a.length > 4 ? a[4] : null;
        int n = 30 * SR;
        float[] drums = drums(n, 3.0), bass = bass(n, 6.0), pad = pad(n), voz = PruebaVoces.voice(a[3], n, 9.0);
        PruebaVoces.scale(voz, 0.42f / PruebaVoces.peak(voz));
        float[] mix = new float[n * 2];
        for (int i = 0; i < n * 2; i++) mix[i] = drums[i] + bass[i] + pad[i] + voz[i];
        int th = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
        float[][] est;
        long t0 = System.currentTimeMillis();
        try (NovaStems s = new NovaStems(new NovaVoces(a[0], th), a[1], a[2], th)) {
            long tl = System.currentTimeMillis() - t0;
            check("sabe sacar las tres pistas (voz, batería y bajo)", s.puede() == 7, "puede " + s.puede());
            t0 = System.currentTimeMillis();
            est = separate(s, mix, n, 7);
            long ts = System.currentTimeMillis() - t0;
            System.out.printf(Locale.US, "  modelos cargados en %d ms · %d tandas de %.1f s en %d ms: voz %d ms (%d), batería %d ms (%d), bajo %d ms (%d) · %d hilos%n",
                tl, s.runsBat, NovaStems.GEN / (double) SR, ts, s.msVoz, s.runsVoz, s.msBat, s.runsBat, s.msBaj, s.runsBaj, th);
            check("cada red separa una tanda de 11,5 s en menos de 6 s en el ordenador", s.msBat / (double) s.runsBat < 6000 && s.msBaj / (double) s.runsBaj < 6000, "");
            // (pedir solo una: solo trabaja esa)
            int rb = s.runsBat, rv = s.runsVoz;
            float[] in = new float[NovaStems.CHUNK * 2];
            float[][] solo = s.stems(in, 4);
            check("si solo se pide el bajo, solo se separa el bajo", solo[0] == null && solo[1] == null && solo[2] != null && s.runsBat == rb && s.runsVoz == rv, "");
        }
        float[] D = est[1], B = est[2], V = est[0], R = new float[n * 2];
        for (int i = 0; i < n * 2; i++) R[i] = mix[i] - V[i] - D[i] - B[i];
        int z0 = 12 * SR;   // (donde ya suena todo)
        double sd = PruebaVoces.sdr(drums, D, z0, n), sb = PruebaVoces.sdr(bass, B, z0, n), sv = PruebaVoces.sdr(voz, V, z0, n), sr = PruebaVoces.sdr(pad, R, z0, n);
        double sd0 = PruebaVoces.sdr(drums, mix, z0, n), sb0 = PruebaVoces.sdr(bass, mix, z0, n);
        check("la batería separada se parece a la batería (SDR ≥ 6 dB; sin separar sería " + f2(sd0) + ")", sd >= 6, f2(sd) + " dB");
        check("el bajo separado se parece al bajo (SDR ≥ 6 dB; sin separar sería " + f2(sb0) + ")", sb >= 6, f2(sb) + " dB");
        check("la voz sigue saliendo bien (SDR ≥ 6 dB)", sv >= 6, f2(sv) + " dB");
        // (el resto solo, con los fallos de las otras tres, queda flojo; lo que se oye en el remix es la canción sin
        // batería ni bajo —acordes y voz— o solo la batería)
        float[] sinBB = new float[n * 2], pv = new float[n * 2];
        for (int i = 0; i < n * 2; i++) { sinBB[i] = mix[i] - D[i] - B[i]; pv[i] = pad[i] + voz[i]; }
        double sbb = PruebaVoces.sdr(pv, sinBB, z0, n), sbb0 = PruebaVoces.sdr(pv, mix, z0, n);
        check("la canción sin batería ni bajo se acerca a los acordes con la voz (al menos 10 dB mejor que sin separar, " + f2(sbb0) + ")", sbb - sbb0 >= 10, f2(sbb) + " dB");
        System.out.println("  (el resto solo: " + f2(sr) + " dB)");
        System.out.println("  cuánto se parece a la de verdad con su mejor volumen: batería ×" + f2(bestGain(drums, D, z0, n)) + ", bajo ×" + f2(bestGain(bass, B, z0, n)) + ", voz ×" + f2(bestGain(voz, V, z0, n)));
        // lo que se cuela donde esa pista aún no suena
        double ld = leak(D, mix, 0, (int) (2.8 * SR)), lb = leak(B, mix, 0, (int) (5.8 * SR));
        check("antes de que entre la batería, casi no sale batería (≤ -15 dB de la canción)", ld <= -15, f2(ld) + " dB");
        check("antes de que entre el bajo, casi no sale bajo (≤ -15 dB de la canción)", lb <= -15, f2(lb) + " dB");
        // las cuatro juntas son la canción (el resto es lo que queda)
        double rec = 0; for (int i = 0; i < n * 2; i++) rec = Math.max(rec, Math.abs(V[i] + D[i] + B[i] + R[i] - mix[i]));
        check("las cuatro pistas juntas son la canción tal cual", rec < 1e-5, String.format(Locale.US, "%.1e", rec));
        // y en las uniones de las tandas no hay saltos
        double jump = 0;
        for (int b = NovaStems.GEN; b < n - 1; b += NovaStems.GEN) for (int c = 0; c < 2; c++) {
            jump = Math.max(jump, Math.abs((D[2 * b + c] - D[2 * b - 2 + c]) - (drums[2 * b + c] - drums[2 * b - 2 + c])));
            jump = Math.max(jump, Math.abs((B[2 * b + c] - B[2 * b - 2 + c]) - (bass[2 * b + c] - bass[2 * b - 2 + c])));
        }
        check("sin saltos donde se juntan las tandas", jump < 0.08, String.format(Locale.US, "%.4f", jump));
        if (out != null) {
            new File(out).mkdirs();
            PruebaVoces.wav(new File(out, "pistas-mezcla.wav"), mix, n); PruebaVoces.wav(new File(out, "pistas-bateria.wav"), D, n);
            PruebaVoces.wav(new File(out, "pistas-bajo.wav"), B, n); PruebaVoces.wav(new File(out, "pistas-voz.wav"), V, n); PruebaVoces.wav(new File(out, "pistas-resto.wav"), R, n);
        }
        System.out.println(fails == 0 ? "TODO BIEN" : fails + " MAL");
        if (fails > 0) System.exit(1);
    }

    /** Como el remix: a tandas de block() con ctx() de contexto (ceros fuera de la canción) → {voz, batería, bajo}. */
    static float[][] separate(NovaStems s, float[] mix, int n, int need) throws Exception {
        int C = s.ctx(), G = s.block();
        float[][] out = new float[3][n * 2];
        float[] in = new float[(G + 2 * C) * 2];
        for (int st = 0; st < n; st += G) {
            Arrays.fill(in, 0f);
            for (int k = 0; k < G + 2 * C; k++) { int j = st - C + k; if (j >= 0 && j < n) { in[2 * k] = mix[2 * j]; in[2 * k + 1] = mix[2 * j + 1]; } }
            float[][] o = s.stems(in, need);
            int m = Math.min(G, n - st);
            for (int p = 0; p < 3; p++) if (o[p] != null) System.arraycopy(o[p], 0, out[p], st * 2, m * 2);
        }
        return out;
    }

    static double leak(float[] est, float[] mix, int a, int b) { return 10 * Math.log10(PruebaVoces.energy(est, a, b) / Math.max(1e-12, PruebaVoces.energy(mix, a, b))); }
    static double bestGain(float[] ref, float[] est, int a, int b) { double num = 0, den = 1e-12; for (int i = 2 * a; i < 2 * b; i++) { num += ref[i] * (double) est[i]; den += est[i] * (double) est[i]; } return num / den; }

    // ------------------------------------------------------------------ la canción de mentira, por partes
    static long seed = 0x2545F4914F6CDD1DL;
    static double rnd() { seed ^= seed << 13; seed ^= seed >>> 7; seed ^= seed << 17; return ((seed >>> 11) * (1.0 / (1L << 53))) * 2 - 1; }

    static float[] drums(int n, double from) {
        float[] o = new float[n * 2];
        double beat = 0.5;
        for (int b = (int) Math.round(from / beat); b * beat * SR < n; b++) {
            int s = (int) (b * beat * SR);
            for (int k = 0; k < 0.35 * SR && s + k < n; k++) { double t = k / (double) SR; float v = (float) (0.8 * Math.sin(2 * Math.PI * (48 * t + 2.6 * (1 - Math.exp(-t / 0.035)))) * Math.exp(-t / 0.14)); o[2 * (s + k)] += v; o[2 * (s + k) + 1] += v; }
            if (b % 2 == 1) for (int k = 0; k < 0.2 * SR && s + k < n; k++) { double t = k / (double) SR; float v = (float) ((0.32 * rnd() + 0.2 * Math.sin(2 * Math.PI * 190 * t)) * Math.exp(-t / 0.07)); o[2 * (s + k)] += v; o[2 * (s + k) + 1] += v; }
            for (int h = 0; h < 2; h++) {
                int s2 = (int) ((b + h * 0.5) * beat * SR); double prev = 0;
                for (int k = 0; k < 0.05 * SR && s2 + k < n; k++) { double r = rnd(); float v = (float) ((h == 1 ? 0.13 : 0.07) * (r - prev) * Math.exp(-k / (double) SR / 0.018)); prev = r; o[2 * (s2 + k)] += v; o[2 * (s2 + k) + 1] += v * 0.8f; }
            }
        }
        return o;
    }

    static final int[] ROOTS = { 45, 41, 43, 38 };
    static double fr(int bar) { return 440 * Math.pow(2, (ROOTS[bar % 4] - 69) / 12.0); }

    /** Un bajo con su ataque: dos notas por compás (la raíz, a corcheas con silencios cortos). */
    static float[] bass(int n, double from) {
        float[] o = new float[n * 2];
        for (int bar = 0; bar * 2.0 * SR < n; bar++) {
            if (bar * 2.0 < from - 1e-9) continue;
            double f = fr(bar) / 2;
            for (int q = 0; q < 8; q++) {
                int a0 = (int) ((bar * 2.0 + q * 0.25) * SR), len = (int) (0.22 * SR);
                double ph = 0;
                for (int k = 0; k < len && a0 + k < n; k++) {
                    double t = k / (double) SR, env = Math.min(1, t / 0.004) * Math.exp(-t / 0.35) * Math.min(1, (len - k) / (0.01 * SR));
                    ph += f / SR;
                    double v = 0.3 * Math.sin(2 * Math.PI * ph) + 0.12 * Math.sin(4 * Math.PI * ph) + 0.06 * Math.sin(6 * Math.PI * ph);
                    o[2 * (a0 + k)] += (float) (v * env); o[2 * (a0 + k) + 1] += (float) (v * env);
                }
            }
        }
        return o;
    }

    /** Los acordes: sierras suaves, un poco abiertas en estéreo. */
    static float[] pad(int n) {
        float[] o = new float[n * 2];
        for (int bar = 0; bar * 2.0 * SR < n; bar++) {
            double f = fr(bar);
            int a0 = (int) (bar * 2.0 * SR), b0 = Math.min(n, (int) ((bar + 1) * 2.0 * SR));
            for (int i = a0; i < b0; i++) {
                double t = (i - a0) / (double) SR, l = 0, r = 0;
                for (double m : new double[] { 2, 2.52, 3, 4 }) { l += 0.05 * (2 * ((f * m * t) % 1) - 1); r += 0.05 * (2 * ((f * m * 1.003 * t) % 1) - 1); }
                double env = Math.min(1, t / 0.08) * Math.min(1, (b0 - i) / (0.02 * SR));
                o[2 * i] += (float) (l * env); o[2 * i + 1] += (float) (r * env);
            }
        }
        return o;
    }
}
