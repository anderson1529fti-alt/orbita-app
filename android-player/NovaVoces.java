package __PACKAGE__;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.nio.FloatBuffer;
import java.util.Collections;

/**
 * 7.0 beta 3 · Voces separadas: saca la voz de un trozo de canción, en el móvil, con un modelo de separación de
 * Ultimate Vocal Remover («UVR_MDXNET_1_9703», una red MDX-Net de 30 MB; licencia MIT). Lo que no es voz es la música:
 * la canción menos su voz. Así el remix puede quitar la voz de la que se va o poner la voz de una sobre la música de
 * otra.
 *
 * Cómo: el sonido (estéreo a 44,1 kHz) se pasa a frecuencias en ventanas de 6144 muestras cada 1024 (como hace el
 * modelo al entrenarse: ventana de Hann, centrada), se le dan al modelo 256 ventanas de cada vez (las 2048 frecuencias
 * más graves, parte real e imaginaria de cada canal) y lo que devuelve (las frecuencias de la voz) se vuelve a pasar a
 * sonido. De cada tanda (5,9 s) se usa el centro: block() tramas, con ctx() de contexto a cada lado.
 *
 * Usa ONNX Runtime (el mismo que ya lleva la app para la voz de Nova); lo demás es Java sin Android (se prueba en el
 * ordenador: pruebas/mezcla/voces.sh).
 */
public final class NovaVoces implements NovaRemix.Separator, AutoCloseable {
    static final int NFFT = 6144, HOP = 1024, DIM_F = 2048, DIM_T = 256;
    static final int CHUNK = HOP * (DIM_T - 1);   // 261 120 tramas: lo que entra en cada tanda
    static final int TRIM = NFFT / 2;             // lo de cada lado que solo sirve de contexto
    static final int GEN = CHUNK - 2 * TRIM;      // 254 976 tramas (5,8 s): lo que sale de cada tanda
    static final float GAIN = 1.02f;              // (el modelo da la voz un pelo baja)

    private final OrtEnvironment env;
    private final OrtSession ses;
    private final String inName;
    private final float[] win = new float[NFFT];
    private final Fft fft = new Fft(NFFT);
    private final float[] re = new float[NFFT], im = new float[NFFT];
    private final float[] spec = new float[4 * DIM_F * DIM_T];
    private float norm = 1;
    /** Lo que ha tardado el modelo (ms) en total, y en cuántas tandas (para el diagnóstico y las pruebas). */
    long modelMs, fftMs; int runs;

    /** threads: los núcleos que usa (2 a 4 en un móvil). */
    NovaVoces(String modelPath, int threads) throws Exception {
        for (int i = 0; i < NFFT; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / NFFT));   // Hann «periódica»
        // (al rehacer el sonido, en cada muestra se pisan 6 ventanas: se divide por lo que suman sus cuadrados, 2,25)
        double s = 0; for (int i = 0; i < NFFT; i += HOP) s += win[i] * win[i];
        norm = (float) (1 / s);
        env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(Math.max(1, threads));
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        // (sin esto, guarda memoria para todo a la vez: más de 1 GB; así, unos 500 MB mientras separa y nada después)
        o.setMemoryPatternOptimization(false);
        o.setCPUArenaAllocator(false);
        ses = env.createSession(modelPath, o);
        inName = ses.getInputNames().iterator().next();
    }

    @Override public int ctx() { return TRIM; }
    @Override public int block() { return GEN; }

    /** in: CHUNK tramas estéreo intercaladas (ctx + block + ctx) → la voz de las block() del centro (estéreo). */
    @Override public float[] vocals(float[] in) throws Exception {
        final int half = NFFT / 2;
        long t0 = System.nanoTime();
        // 1 · a frecuencias: cada ventana, los dos canales a la vez (izquierdo como parte real, derecho como imaginaria)
        for (int f = 0; f < DIM_T; f++) {
            int c = f * HOP - half;
            for (int i = 0; i < NFFT; i++) {
                int j = c + i;
                if (j < 0) j = -j; else if (j >= CHUNK) j = 2 * (CHUNK - 1) - j;   // (los bordes, en espejo)
                re[i] = in[2 * j] * win[i]; im[i] = in[2 * j + 1] * win[i];
            }
            fft.run(re, im, false);
            for (int k = 0; k < DIM_F; k++) {
                int nk = k == 0 ? 0 : NFFT - k;
                float lr = 0.5f * (re[k] + re[nk]), li = 0.5f * (im[k] - im[nk]);
                float rr = 0.5f * (im[k] + im[nk]), ri = 0.5f * (re[nk] - re[k]);
                int b = k * DIM_T + f;
                spec[b] = lr; spec[DIM_F * DIM_T + b] = li; spec[2 * DIM_F * DIM_T + b] = rr; spec[3 * DIM_F * DIM_T + b] = ri;
            }
        }
        long t1 = System.nanoTime();
        // 2 · el modelo
        float[] out = new float[spec.length];
        try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), new long[] { 1, 4, DIM_F, DIM_T });
             OrtSession.Result r = ses.run(Collections.singletonMap(inName, x))) {
            FloatBuffer fb = ((OnnxTensor) r.get(0)).getFloatBuffer();
            fb.get(out);
        }
        long t2 = System.nanoTime();
        // 3 · a sonido: solo las ventanas que tocan el centro, sumándolas (cada una con su ventana)
        float[] voc = new float[GEN * 2];
        int fA = Math.max(0, (TRIM - half) / HOP), fB = Math.min(DIM_T - 1, (TRIM + GEN + half) / HOP + 1);
        for (int f = fA; f <= fB; f++) {
            int c = f * HOP - half;
            if (c + NFFT <= TRIM || c >= TRIM + GEN) continue;
            java.util.Arrays.fill(re, 0f); java.util.Arrays.fill(im, 0f);
            for (int k = 0; k < DIM_F; k++) {
                int b = k * DIM_T + f;
                float lr = out[b], li = out[DIM_F * DIM_T + b], rr = out[2 * DIM_F * DIM_T + b], ri = out[3 * DIM_F * DIM_T + b];
                // Z = L + i·R (y, por simetría, sus conjugadas arriba)
                re[k] = lr - ri; im[k] = li + rr;
                if (k > 0) { re[NFFT - k] = lr + ri; im[NFFT - k] = rr - li; }
            }
            fft.run(re, im, true);
            for (int i = 0; i < NFFT; i++) {
                int j = c + i - TRIM;
                if (j < 0 || j >= GEN) continue;
                float w = win[i] * norm * GAIN / NFFT;
                voc[2 * j] += re[i] * w; voc[2 * j + 1] += im[i] * w;
            }
        }
        long t3 = System.nanoTime();
        modelMs += (t2 - t1) / 1_000_000; fftMs += (t1 - t0 + t3 - t2) / 1_000_000; runs++;
        return voc;
    }

    @Override public void close() { try { ses.close(); } catch (Throwable ignored) { } }

    /** Transformada de Fourier de 3·2^m puntos (6144 = 3 × 2048): tres de 2048 (radix 2) y se juntan de tres en tres. */
    static final class Fft {
        final int n, m, bits;
        final int[] rev;
        final float[] cs, sn;          // giros de la de m puntos
        final float[] c1, s1, c2, s2;  // giros para juntar las tres (k y 2k)
        final float[][] ar = new float[3][], ai = new float[3][];
        Fft(int n) {
            if (n % 3 != 0 || Integer.bitCount(n / 3) != 1) throw new IllegalArgumentException("n = 3·2^m");
            this.n = n; m = n / 3; bits = Integer.numberOfTrailingZeros(m);
            rev = new int[m];
            for (int i = 0; i < m; i++) rev[i] = Integer.reverse(i) >>> (32 - bits);
            cs = new float[m / 2]; sn = new float[m / 2];
            for (int i = 0; i < m / 2; i++) { cs[i] = (float) Math.cos(-2 * Math.PI * i / m); sn[i] = (float) Math.sin(-2 * Math.PI * i / m); }
            c1 = new float[m]; s1 = new float[m]; c2 = new float[m]; s2 = new float[m];
            for (int k = 0; k < m; k++) {
                c1[k] = (float) Math.cos(-2 * Math.PI * k / n); s1[k] = (float) Math.sin(-2 * Math.PI * k / n);
                c2[k] = (float) Math.cos(-4 * Math.PI * k / n); s2[k] = (float) Math.sin(-4 * Math.PI * k / n);
            }
            for (int r = 0; r < 3; r++) { ar[r] = new float[m]; ai[r] = new float[m]; }
        }
        /** En su sitio. inv: la inversa sin dividir por n. */
        void run(float[] xr, float[] xi, boolean inv) {
            final float sg = inv ? -1f : 1f;
            for (int r = 0; r < 3; r++) {
                float[] a = ar[r], b = ai[r];
                for (int i = 0; i < m; i++) { int j = rev[i]; a[j] = xr[3 * i + r]; b[j] = sg * xi[3 * i + r]; }
                for (int len = 2; len <= m; len <<= 1) {
                    int h = len >> 1, step = m / len;
                    for (int s = 0; s < m; s += len) {
                        for (int k = 0, t = 0; k < h; k++, t += step) {
                            int p = s + k, q = p + h;
                            float wr = cs[t], wi = sn[t];
                            float tr = a[q] * wr - b[q] * wi, ti = a[q] * wi + b[q] * wr;
                            a[q] = a[p] - tr; b[q] = b[p] - ti; a[p] += tr; b[p] += ti;
                        }
                    }
                }
            }
            // X[k + q·m] = F0[k] + W^k·F1[k]·w3^q + W^2k·F2[k]·w3^2q
            final float h3 = (float) (Math.sqrt(3) / 2);
            for (int k = 0; k < m; k++) {
                float f0r = ar[0][k], f0i = ai[0][k];
                float f1r = ar[1][k] * c1[k] - ai[1][k] * s1[k], f1i = ar[1][k] * s1[k] + ai[1][k] * c1[k];
                float f2r = ar[2][k] * c2[k] - ai[2][k] * s2[k], f2i = ar[2][k] * s2[k] + ai[2][k] * c2[k];
                float sr = f1r + f2r, si = f1i + f2i, dr = f1r - f2r, di = f1i - f2i;
                xr[k] = f0r + sr; xi[k] = f0i + si;
                // w3 = -1/2 - i·√3/2 ; w3² = -1/2 + i·√3/2
                float br = f0r - 0.5f * sr, bi = f0i - 0.5f * si;
                xr[k + m] = br + h3 * di; xi[k + m] = bi - h3 * dr;
                xr[k + 2 * m] = br - h3 * di; xi[k + 2 * m] = bi + h3 * dr;
            }
            if (inv) for (int i = 0; i < n; i++) xi[i] = -xi[i];
        }
    }
}
