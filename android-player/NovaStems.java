package __PACKAGE__;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.Collections;

/**
 * 8.0 fase 6 · Las 4 pistas: de un trozo de canción saca la voz (con NovaVoces, el separador de voces), la batería y el
 * bajo (con dos redes MDX-Net del reto de separación de música de Sony de 2021, de KUIELab, que reparte Ultimate Vocal
 * Remover: «kuielab_a_drums» y «kuielab_a_bass», 30 MB cada una; licencia MIT). El resto (acordes, sintes, guitarras…)
 * es lo que queda: la canción menos las otras tres. Así, si las cuatro suenan enteras, sale la canción tal cual, sin
 * nada raro aunque la separación no sea perfecta.
 *
 * Cómo: como NovaVoces, pero las de batería y bajo miran 512 ventanas de cada vez (11,9 s) y cada una con su tamaño de
 * ventana (la batería, 4096 muestras: golpes cortos; el bajo, 16 384: notas graves y largas). Cada tanda entra con
 * CTX tramas de contexto a cada lado (lo que pide el bajo) y salen GEN tramas (11,5 s): la voz, en dos tandas de las
 * suyas. Solo se separa lo que se pide (la voz, la batería, el bajo o varias): cada red tarda lo suyo.
 *
 * Usa ONNX Runtime; lo demás es Java sin Android (se prueba en el ordenador: pruebas/mezcla/pistas.sh).
 */
public final class NovaStems implements NovaRemix.Stems, AutoCloseable {
    static final int HOP = 1024, DIM_F = 2048, DIM_T = 512;
    static final int CHUNK = HOP * (DIM_T - 1);   // 523 264 tramas: lo que entra en cada tanda
    static final int CTX = 8192;                  // el contexto de cada lado (media ventana del bajo)
    static final int GEN = CHUNK - 2 * CTX;       // 506 880 tramas (11,5 s): lo que sale
    static final int NFFT_BAT = 4096, NFFT_BAJ = 16384;

    private final NovaVoces voz;                  // (null: sin voz)
    private final Mdx bat, baj;                   // (null: sin esa pista)
    private final float[] vin = new float[NovaVoces.CHUNK * 2];
    /** Lo que ha tardado cada red (ms) y cuántas veces (para el diagnóstico y las pruebas). */
    long msVoz, msBat, msBaj; int runsVoz, runsBat, runsBaj;

    /** Con las redes que haya (null las que no): la voz es NovaVoces (ya abierto: se cierra con esto). */
    NovaStems(NovaVoces voz, String batPath, String bajPath, int threads) throws Exception {
        Mdx b = null, s = null;
        try {
            // (las dos dan su pista un poco baja: ×1,1 se parece más a la de verdad y deja el resto más limpio)
            if (batPath != null) b = new Mdx(batPath, NFFT_BAT, threads, 1.1f);
            if (bajPath != null) s = new Mdx(bajPath, NFFT_BAJ, threads, 1.1f);
        } catch (Exception e) { if (b != null) b.close(); throw e; }
        this.voz = voz; bat = b; baj = s;
    }

    /** Las pistas que sabe sacar (NovaRemix.P_VOZ, P_BAT, P_BAJ). */
    @Override public int puede() { return (voz != null ? NovaRemix.P_VOZ : 0) | (bat != null ? NovaRemix.P_BAT : 0) | (baj != null ? NovaRemix.P_BAJ : 0); }
    @Override public int ctx() { return CTX; }
    @Override public int block() { return GEN; }
    @Override public float[] vocals(float[] in) throws Exception { return stems(in, NovaRemix.P_VOZ)[0]; }

    /** in: CHUNK tramas estéreo intercaladas (ctx + block + ctx) → {voz, batería, bajo} de las GEN del centro (null las que no se piden o no sabe). */
    @Override public float[][] stems(float[] in, int need) throws Exception {
        float[][] o = new float[3][];
        if ((need & NovaRemix.P_VOZ) != 0 && voz != null) {
            long t0 = System.nanoTime();
            float[] v = new float[GEN * 2];
            // (dos tandas de las de la voz: cada una con sus 3072 tramas de contexto, que caben en las de aquí)
            for (int j = 0, at = 0; at < GEN; j++) {
                int from = CTX + at - NovaVoces.TRIM;
                Arrays.fill(vin, 0f);
                int m = Math.min(NovaVoces.CHUNK, CHUNK - from);
                System.arraycopy(in, from * 2, vin, 0, m * 2);
                float[] r = voz.vocals(vin);
                int k = Math.min(NovaVoces.GEN, GEN - at);
                System.arraycopy(r, 0, v, at * 2, k * 2);
                at += k;
            }
            o[0] = v; msVoz += (System.nanoTime() - t0) / 1_000_000; runsVoz++;
        }
        if ((need & NovaRemix.P_BAT) != 0 && bat != null) { long t0 = System.nanoTime(); o[1] = bat.run(in); msBat += (System.nanoTime() - t0) / 1_000_000; runsBat++; }
        if ((need & NovaRemix.P_BAJ) != 0 && baj != null) { long t0 = System.nanoTime(); o[2] = baj.run(in); msBaj += (System.nanoTime() - t0) / 1_000_000; runsBaj++; }
        return o;
    }

    @Override public void close() {
        if (voz != null) voz.close();
        if (bat != null) bat.close();
        if (baj != null) baj.close();
    }

    /** Una red MDX-Net de 512 ventanas con su tamaño de ventana (potencia de 2): de CHUNK tramas da lo suyo de las GEN del centro. */
    static final class Mdx implements AutoCloseable {
        final int nfft; final float gain;
        private final OrtEnvironment env;
        private final OrtSession ses;
        private final String inName;
        private final float[] win;
        private final Fft2 fft;
        private final float[] re, im;
        private final float[] spec = new float[4 * DIM_F * DIM_T];
        private final float norm;

        Mdx(String path, int nfft, int threads, float gain) throws Exception {
            this.nfft = nfft; this.gain = gain;
            win = new float[nfft]; re = new float[nfft]; im = new float[nfft]; fft = new Fft2(nfft);
            for (int i = 0; i < nfft; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / nfft));   // Hann «periódica»
            double s = 0; for (int i = 0; i < nfft; i += HOP) s += win[i] * win[i];
            norm = (float) (1 / s);
            env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions o = new OrtSession.SessionOptions();
            o.setIntraOpNumThreads(Math.max(1, threads));
            o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            // (como en NovaVoces: sin guardar memoria de más; aun así, cerca de 1 GB mientras separa y nada después)
            o.setMemoryPatternOptimization(false);
            o.setCPUArenaAllocator(false);
            ses = env.createSession(path, o);
            inName = ses.getInputNames().iterator().next();
        }

        float[] run(float[] in) throws Exception {
            final int half = nfft / 2;
            // 1 · a frecuencias (los dos canales a la vez: izquierdo como parte real, derecho como imaginaria)
            for (int f = 0; f < DIM_T; f++) {
                int c = f * HOP - half;
                for (int i = 0; i < nfft; i++) {
                    int j = c + i;
                    if (j < 0) j = -j; else if (j >= CHUNK) j = 2 * (CHUNK - 1) - j;   // (los bordes, en espejo)
                    re[i] = in[2 * j] * win[i]; im[i] = in[2 * j + 1] * win[i];
                }
                fft.run(re, im, false);
                for (int k = 0; k < DIM_F; k++) {
                    int nk = k == 0 ? 0 : nfft - k;
                    float lr = 0.5f * (re[k] + re[nk]), li = 0.5f * (im[k] - im[nk]);
                    float rr = 0.5f * (im[k] + im[nk]), ri = 0.5f * (re[nk] - re[k]);
                    int b = k * DIM_T + f;
                    spec[b] = lr; spec[DIM_F * DIM_T + b] = li; spec[2 * DIM_F * DIM_T + b] = rr; spec[3 * DIM_F * DIM_T + b] = ri;
                }
            }
            // 2 · la red
            float[] out = new float[spec.length];
            try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), new long[] { 1, 4, DIM_F, DIM_T });
                 OrtSession.Result r = ses.run(Collections.singletonMap(inName, x))) {
                ((OnnxTensor) r.get(0)).getFloatBuffer().get(out);
            }
            // 3 · a sonido: solo las ventanas que tocan el centro
            float[] y = new float[GEN * 2];
            for (int f = 0; f < DIM_T; f++) {
                int c = f * HOP - half;
                if (c + nfft <= CTX || c >= CTX + GEN) continue;
                Arrays.fill(re, 0f); Arrays.fill(im, 0f);
                for (int k = 0; k < DIM_F; k++) {
                    int b = k * DIM_T + f;
                    float lr = out[b], li = out[DIM_F * DIM_T + b], rr = out[2 * DIM_F * DIM_T + b], ri = out[3 * DIM_F * DIM_T + b];
                    re[k] = lr - ri; im[k] = li + rr;
                    if (k > 0) { re[nfft - k] = lr + ri; im[nfft - k] = rr - li; }
                }
                fft.run(re, im, true);
                for (int i = 0; i < nfft; i++) {
                    int j = c + i - CTX;
                    if (j < 0 || j >= GEN) continue;
                    float w = win[i] * norm * gain / nfft;
                    y[2 * j] += re[i] * w; y[2 * j + 1] += im[i] * w;
                }
            }
            return y;
        }

        @Override public void close() { try { ses.close(); } catch (Throwable ignored) { } }
    }

    /** Transformada de Fourier de 2^m puntos (en su sitio; inv: la inversa sin dividir por n). */
    static final class Fft2 {
        final int n; final int[] rev; final float[] cs, sn;
        Fft2(int n) {
            if (Integer.bitCount(n) != 1) throw new IllegalArgumentException("n = 2^m");
            this.n = n; int bits = Integer.numberOfTrailingZeros(n);
            rev = new int[n]; for (int i = 0; i < n; i++) rev[i] = Integer.reverse(i) >>> (32 - bits);
            cs = new float[n / 2]; sn = new float[n / 2];
            for (int i = 0; i < n / 2; i++) { cs[i] = (float) Math.cos(-2 * Math.PI * i / n); sn[i] = (float) Math.sin(-2 * Math.PI * i / n); }
        }
        void run(float[] a, float[] b, boolean inv) {
            for (int i = 0; i < n; i++) { int j = rev[i]; if (i < j) { float t = a[i]; a[i] = a[j]; a[j] = t; t = b[i]; b[i] = b[j]; b[j] = t; } }
            if (inv) for (int i = 0; i < n; i++) b[i] = -b[i];
            for (int len = 2; len <= n; len <<= 1) {
                int h = len >> 1, step = n / len;
                for (int s = 0; s < n; s += len) {
                    for (int k = 0, t = 0; k < h; k++, t += step) {
                        int p = s + k, q = p + h;
                        float wr = cs[t], wi = sn[t];
                        float tr = a[q] * wr - b[q] * wi, ti = a[q] * wi + b[q] * wr;
                        a[q] = a[p] - tr; b[q] = b[p] - ti; a[p] += tr; b[p] += ti;
                    }
                }
            }
            if (inv) for (int i = 0; i < n; i++) b[i] = -b[i];
        }
    }
}
