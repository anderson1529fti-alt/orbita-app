import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;

/**
 * 7.0 beta 3 · Prueba de las voces separadas en el ordenador (pruebas/mezcla/voces.sh), con el modelo de verdad:
 *  1) una canción de mentira: batería, bajo y acordes, y encima una voz (voz-prueba.wav: una frase larga dicha con
 *     espeak-ng, que el modelo reconoce como voz) de 3 s en adelante;
 *  2) NovaVoces separa la voz a tandas (como lo hará el remix: block() tramas con ctx() de contexto a cada lado);
 *  3) se mide lo que se parece la voz separada a la voz de verdad, y la música (la canción menos la voz) a la música de
 *     verdad (SDR, en dB: 0 sería no separar nada; más de 8, bien), lo que se cuela de voz donde no la hay y lo que
 *     tarda cada tanda.
 * Uso: java PruebaVoces <modelo.onnx> <voz-prueba.wav> [carpeta de salida] · o: java PruebaVoces <modelo> --raw <mezcla.f32> <voz.f32>
 */
public class PruebaVoces {
    static final int SR = 44100;
    static int fails = 0;
    static void check(String what, boolean ok, String detail) { System.out.println((ok ? "BIEN " : "MAL  ") + what + (detail.isEmpty() ? "" : " · " + detail)); if (!ok) fails++; }

    public static void main(String[] a) throws Exception {
        String model = a[0];
        if (a.length >= 4 && a[1].equals("--raw")) { raw(model, a[2], a[3]); return; }
        String out = a.length > 2 ? a[2] : null;
        double sec = 20;
        int n = (int) (sec * SR);
        float[] inst = instrumental(n), voz = voice(a[1], n, 3.0);
        // la voz, a un nivel como el de una canción (un poco por debajo de la música en sus picos)
        scale(inst, 0.5f / peak(inst)); scale(voz, 0.42f / peak(voz));
        float[] mix = new float[n * 2];
        for (int i = 0; i < n * 2; i++) mix[i] = inst[i] + voz[i];
        int th = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
        long t0 = System.currentTimeMillis();
        float[] est;
        try (NovaVoces v = new NovaVoces(model, th)) {
            long tl = System.currentTimeMillis() - t0;
            t0 = System.currentTimeMillis();
            est = separate(v, mix, n);
            long ts = System.currentTimeMillis() - t0;
            System.out.printf(Locale.US, "  modelo cargado en %d ms · %d tandas: modelo %d ms, frecuencias %d ms (por tanda: %.0f ms) · %d hilos%n", tl, v.runs, v.modelMs, v.fftMs, ts / (double) v.runs, th);
            check("separa a tandas sin quedarse atrás (menos de 4 s por tanda de 5,8 s en el ordenador)", ts / (double) v.runs < 4000, "");
        }
        float[] musica = new float[n * 2];
        for (int i = 0; i < n * 2; i++) musica[i] = mix[i] - est[i];
        double sv = sdr(voz, est, 0, n), sm = sdr(inst, musica, 0, n), s0 = sdr(voz, mix, 0, n);
        check("la voz separada se parece a la voz (SDR ≥ 8 dB; sin separar sería " + String.format(Locale.US, "%.1f", s0) + ")", sv >= 8, String.format(Locale.US, "%.2f dB", sv));
        check("la música sin la voz se parece a la música (SDR ≥ 14 dB)", sm >= 14, String.format(Locale.US, "%.2f dB", sm));
        // donde no hay voz (los 3 primeros segundos), lo que se cuela como «voz»
        double leak = 10 * Math.log10(energy(est, 0, (int) (2.8 * SR)) / Math.max(1e-12, energy(mix, 0, (int) (2.8 * SR))));
        check("donde no canta nadie, casi no sale voz (≤ -25 dB de la canción)", leak <= -25, String.format(Locale.US, "%.1f dB", leak));
        // y en las uniones de las tandas (cada 5,8 s) no hay saltos: la música sin voz sigue igual de suave
        double jump = 0;
        for (int b = NovaVoces.GEN; b < n - 1; b += NovaVoces.GEN) for (int c = 0; c < 2; c++) jump = Math.max(jump, Math.abs((musica[2 * b + c] - musica[2 * b - 2 + c]) - (inst[2 * b + c] - inst[2 * b - 2 + c])));
        check("sin saltos donde se juntan las tandas", jump < 0.05, String.format(Locale.US, "%.4f", jump));
        if (out != null) {
            new File(out).mkdirs();
            wav(new File(out, "voces-mezcla.wav"), mix, n); wav(new File(out, "voces-voz.wav"), est, n); wav(new File(out, "voces-musica.wav"), musica, n);
        }
        System.out.println(fails == 0 ? "TODO BIEN" : fails + " MAL");
        if (fails > 0) System.exit(1);
    }

    /** Como el remix: a tandas de block() con ctx() de contexto (ceros fuera de la canción). */
    static float[] separate(NovaVoces v, float[] mix, int n) throws Exception {
        int C = v.ctx(), G = v.block();
        float[] out = new float[n * 2], in = new float[(G + 2 * C) * 2];
        for (int s = 0; s < n; s += G) {
            Arrays.fill(in, 0f);
            for (int k = 0; k < G + 2 * C; k++) { int j = s - C + k; if (j >= 0 && j < n) { in[2 * k] = mix[2 * j]; in[2 * k + 1] = mix[2 * j + 1]; } }
            float[] o = v.vocals(in);
            int m = Math.min(G, n - s);
            System.arraycopy(o, 0, out, s * 2, m * 2);
        }
        return out;
    }

    static void raw(String model, String mixF, String vozF) throws Exception {
        float[] mix = readF32(mixF), voz = readF32(vozF);
        int n = mix.length / 2;
        try (NovaVoces v = new NovaVoces(model, 4)) {
            float[] est = separate(v, mix, n);
            System.out.printf(Locale.US, "SDR voz %.2f dB · %d tandas, %.0f ms por tanda%n", sdr(voz, est, 0, n), v.runs, (v.modelMs + v.fftMs) / (double) v.runs);
        }
    }

    // ------------------------------------------------------------------ la canción de mentira
    static long seed = 0x2545F4914F6CDD1DL;
    static double rnd() { seed ^= seed << 13; seed ^= seed >>> 7; seed ^= seed << 17; return ((seed >>> 11) * (1.0 / (1L << 53))) * 2 - 1; }

    static float[] instrumental(int n) {
        float[] o = new float[n * 2];
        double beat = 0.5;
        for (int b = 0; b * beat * SR < n; b++) {
            int s = (int) (b * beat * SR);
            for (int k = 0; k < 0.35 * SR && s + k < n; k++) { double t = k / (double) SR; float v = (float) (0.9 * Math.sin(2 * Math.PI * (45 * t + 2.4 * (1 - Math.exp(-t / 0.04)))) * Math.exp(-t / 0.15)); o[2 * (s + k)] += v; o[2 * (s + k) + 1] += v; }
            if (b % 2 == 1) for (int k = 0; k < 0.2 * SR && s + k < n; k++) { float v = (float) (0.35 * rnd() * Math.exp(-k / (double) SR / 0.06)); o[2 * (s + k)] += v; o[2 * (s + k) + 1] += v; }
            int s2 = (int) ((b + 0.5) * beat * SR); double prev = 0;
            for (int k = 0; k < 0.05 * SR && s2 + k < n; k++) { double r = rnd(); float v = (float) (0.12 * (r - prev) * Math.exp(-k / (double) SR / 0.015)); prev = r; o[2 * (s2 + k)] += v; o[2 * (s2 + k) + 1] += v * 0.8f; }
        }
        int[] roots = { 45, 41, 43, 38 };
        for (int bar = 0; bar * 2.0 * SR < n; bar++) {
            double f = 440 * Math.pow(2, (roots[bar % 4] - 69) / 12.0);
            int a0 = (int) (bar * 2.0 * SR), b0 = Math.min(n, (int) ((bar + 1) * 2.0 * SR));
            for (int i = a0; i < b0; i++) {
                double t = (i - a0) / (double) SR;
                double bass = 0.2 * Math.signum(Math.sin(2 * Math.PI * f * t)) + 0.3 * Math.sin(2 * Math.PI * f * t);
                double pad = 0; for (double r : new double[] { 2, 2.52, 3, 4 }) pad += 0.06 * (2 * ((f * r * t) % 1) - 1);
                o[2 * i] += (float) (bass + pad); o[2 * i + 1] += (float) (bass + pad * 0.9);
            }
        }
        return o;
    }

    /** La voz de prueba (WAV de 16 bits, un canal) a 44,1 kHz, desde t0 s, en el centro. */
    static float[] voice(String wav, int n, double t0) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(Paths.get(wav))).order(ByteOrder.LITTLE_ENDIAN);
        int rate = b.getInt(24), m = b.getInt(40) / 2;
        float[] o = new float[n * 2];
        int i0 = (int) (t0 * SR);
        for (int i = i0; i < n; i++) {
            double p = (i - i0) * (double) rate / SR; int k = (int) p; double fr = p - k;
            if (k + 1 >= m) break;
            float v = (float) ((b.getShort(44 + 2 * k) * (1 - fr) + b.getShort(44 + 2 * k + 2) * fr) / 32768.0);
            o[2 * i] = v; o[2 * i + 1] = v;
        }
        return o;
    }

    // ------------------------------------------------------------------ medidas y archivos
    static double sdr(float[] ref, float[] est, int a, int b) { double num = 0, den = 1e-12; for (int i = 2 * a; i < 2 * b; i++) { num += ref[i] * (double) ref[i]; double e = ref[i] - est[i]; den += e * e; } return 10 * Math.log10(num / den); }
    static double energy(float[] x, int a, int b) { double s = 0; for (int i = 2 * a; i < 2 * b; i++) s += x[i] * (double) x[i]; return s; }
    static float peak(float[] x) { float p = 1e-9f; for (float v : x) p = Math.max(p, Math.abs(v)); return p; }
    static void scale(float[] x, float k) { for (int i = 0; i < x.length; i++) x[i] *= k; }
    static float[] readF32(String f) throws IOException { ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(Paths.get(f))).order(ByteOrder.LITTLE_ENDIAN); float[] o = new float[b.limit() / 4]; b.asFloatBuffer().get(o); return o; }
    static void wav(File f, float[] st, int n) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + n * 4).putInt(0x45564157).putInt(0x20746d66).putInt(16).putShort((short) 1).putShort((short) 2).putInt(SR).putInt(SR * 4).putShort((short) 4).putShort((short) 16).putInt(0x61746164).putInt(n * 4);
        for (int i = 0; i < n * 2; i++) b.putShort((short) Math.round(Math.max(-1, Math.min(1, st[i])) * 32767));
        Files.write(f.toPath(), b.array());
    }
}
