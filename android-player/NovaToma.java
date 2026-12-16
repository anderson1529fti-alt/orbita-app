package __PACKAGE__;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;

/**
 * 8.4 beta 10 · Grabar tu actuación en el karaoke: tu voz (lo que oye el micrófono, tal cual: sin eco, sin reverb, sin
 * efectos) con la música que sonaba (en el tono que elegiste, sin la voz guía), cuadradas.
 *
 * Mientras cantas, lo del micrófono se escribe en su momento de la canción (a 16 kHz, mono): si paras o saltas a otro
 * punto, se sigue escribiendo donde toca. Al acabar, se mezcla con la música: tu voz se adelanta lo que tarda el
 * micrófono (el retraso que mide el karaoke) y se sube o se baja para que se oiga como la del cantante. Lo único que se
 * le hace es eso (el volumen) y quitarle lo que no se oye (por debajo de 40 Hz); y si al sumar algo pasa del máximo,
 * se redondea suave en vez de romperse.
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/toma.sh).
 */
public final class NovaToma implements AutoCloseable {
    /** Lo del micrófono, a 16 kHz. */
    public static final int SR_MIC = 16000;
    private final RandomAccessFile raf;
    private long wi = -1, escritas;
    private byte[] b = new byte[1 << 14];

    /** La toma, en f (se empieza de cero). */
    public NovaToma(File f) throws IOException {
        if (f.exists() && !f.delete()) throw new IOException("no se puede borrar la toma de antes");
        raf = new RandomAccessFile(f, "rw");
    }

    /**
     * k muestras del micrófono (−1…1) que acaban de llegar cuando la canción iba por el segundo fin. Si cuadra con lo
     * anterior (menos de 0,1 s de diferencia), van seguidas (así no se cuelan huecos ni cortes por lo que bailan los
     * tiempos); si no (has parado, has saltado), se empieza a escribir donde toca.
     */
    public synchronized void escribe(float[] x, int k, double fin) throws IOException {
        if (k <= 0) return;
        long ini = Math.round(fin * SR_MIC) - k;
        if (wi < 0 || Math.abs(ini - wi) > SR_MIC / 10) wi = ini;
        int o = 0;
        if (wi < 0) { o = (int) Math.min(k, -wi); wi += o; }
        int n = k - o;
        if (n <= 0) return;
        if (b.length < n * 2) b = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            int v = Math.round(Math.max(-1f, Math.min(1f, x[o + i])) * 32767f);
            b[2 * i] = (byte) v; b[2 * i + 1] = (byte) (v >> 8);
        }
        raf.seek(wi * 2); raf.write(b, 0, n * 2);
        wi += n; escritas += n;
    }
    /** Cuánto se ha grabado (s). */
    public synchronized double segundos() { return escritas / (double) SR_MIC; }
    @Override public synchronized void close() { try { raf.close(); } catch (IOException ignored) { } }

    /** La toma entera (16 kHz, mono). */
    public static float[] lee(File f) throws IOException {
        int n = (int) Math.min(Integer.MAX_VALUE / 2, f.length() / 2);
        float[] x = new float[n];
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16)) {
            byte[] bb = new byte[1 << 15]; int i = 0;
            while (i < n) {
                int r = in.read(bb, 0, Math.min(bb.length, (n - i) * 2));
                if (r <= 0) break;
                for (int k = 0; k + 1 < r; k += 2) x[i++] = (short) ((bb[k] & 0xff) | (bb[k + 1] << 8)) / 32768f;
            }
        }
        return x;
    }

    /** Lo fuerte que suena la música (su RMS, mirando un trozo de cada 8 de la canción: inst, estéreo, 16 bits). */
    public static double rmsMusica(File inst, long tramas) throws IOException {
        double s = 0; long c = 0;
        try (RandomAccessFile f = new RandomAccessFile(inst, "r")) {
            byte[] bb = new byte[1024 * 4];
            for (long p = 0; p + 1024 <= tramas; p += 1024 * 8) {
                f.seek(p * 4); f.readFully(bb);
                for (int i = 0; i < 2048; i++) { double v = (short) ((bb[2 * i] & 0xff) | (bb[2 * i + 1] << 8)) / 32768.0; s += v * v; }
                c += 2048;
            }
        }
        return c > 0 ? Math.sqrt(s / c) : 0;
    }

    /**
     * Cuánto subir (o bajar) tu voz para que se oiga como la del cantante: lo fuerte que suena cuando cantas (lo más
     * fuerte de lo grabado, el 30 % de las medidas de 20 ms con algo) frente a la música; con la voz separada del
     * cantante, igual que él (vozRms: la suya cuando canta; 0 si no se sabe: entonces, un poco por encima de la música).
     */
    public static float ganancia(float[] voz, double musicaRms, double vozRms) {
        int B = SR_MIC / 50, nb = voz.length / B;
        double[] r = new double[nb]; int m = 0;
        for (int i = 0; i < nb; i++) {
            double s = 0;
            for (int k = i * B; k < (i + 1) * B; k++) s += voz[k] * voz[k];
            double v = Math.sqrt(s / B);
            if (v > 3e-4) r[m++] = v;
        }
        if (m < 25) return 1f;    // (medio segundo con algo, por lo menos)
        java.util.Arrays.sort(r, 0, m);
        double s = 0; int c = 0;
        for (int i = (int) (m * 0.7); i < m; i++) { s += r[i] * r[i]; c++; }
        double tuya = Math.sqrt(s / Math.max(1, c));
        double quiero = vozRms > 1e-4 ? vozRms : musicaRms * 1.4;
        if (quiero <= 1e-5 || tuya <= 1e-6) return 1f;
        return (float) Math.max(0.3, Math.min(40, quiero / tuya));
    }

    /** La voz del cantante cuando canta (como en ganancia(), de su voz separada: 44,1 kHz, mono, 16 bits). */
    public static double rmsVoz(File voz, long tramas) throws IOException {
        int B = NovaKaraoke.SR / 50;
        double[] r = new double[(int) Math.min(200000, tramas / B / 2 + 1)]; int m = 0;
        try (RandomAccessFile f = new RandomAccessFile(voz, "r")) {
            byte[] bb = new byte[B * 2];
            for (long p = 0; p + B <= tramas && m < r.length; p += B * 2L) {
                f.seek(p * 2); f.readFully(bb);
                double s = 0;
                for (int i = 0; i < B; i++) { double v = (short) ((bb[2 * i] & 0xff) | (bb[2 * i + 1] << 8)) / 32768.0; s += v * v; }
                double v = Math.sqrt(s / B);
                if (v > 3e-3) r[m++] = v;
            }
        }
        if (m < 25) return 0;
        java.util.Arrays.sort(r, 0, m);
        double s = 0; int c = 0;
        for (int i = (int) (m * 0.7); i < m; i++) { s += r[i] * r[i]; c++; }
        return Math.sqrt(s / Math.max(1, c));
    }

    /**
     * La mezcla: la música (m: la del karaoke, ya con su tono y sin voz guía) y tu voz (voz a 16 kHz, por g, adelantada
     * retraso s). Se lee como cualquier otra fuente (estéreo, 44,1 kHz) hasta que acaba la música.
     */
    public static final class Mezcla implements NovaMaster.Fuente {
        private final NovaKaraoke.Fuente m; private final float[] v; private final float g; private final double ret;
        private final long total;
        private long n;
        private double hx, hy;            // (el filtro de 40 Hz)
        private final double ha;
        public long recortes;             // (pruebas: las veces que se ha tenido que redondear)
        public Mezcla(NovaKaraoke.Fuente musica, float[] voz, float g, double retraso, long tramas) {
            m = musica; v = voz; this.g = g; ret = retraso; total = Math.max(1, tramas);
            ha = Math.exp(-2 * Math.PI * 40.0 / NovaKaraoke.SR);
        }
        public double avance() { return Math.min(1.0, n / (double) total); }
        @Override public int read(float[] out, int max) throws Exception {
            int k = m.read(out, max);
            if (k <= 0) return k < 0 ? -1 : 0;
            for (int i = 0; i < k; i++) {
                double q = ((n + i) / (double) NovaKaraoke.SR + ret) * SR_MIC;
                double x = 0;
                if (q >= 0) {
                    int q0 = (int) q;
                    if (q0 + 1 < v.length) { double f = q - q0; x = v[q0] + (v[q0 + 1] - v[q0]) * f; }
                }
                // (sin lo que no se oye: por debajo de 40 Hz, el golpe del micro y el desvío)
                double y = ha * (hy + x - hx); hx = x; hy = y;
                float s = (float) (y * g);
                out[2 * i] = suave(out[2 * i] + s); out[2 * i + 1] = suave(out[2 * i + 1] + s);
            }
            n += k;
            return k;
        }
        /** Hasta 0,9 tal cual; de ahí, se va acercando a 1 sin pasarlo. */
        private float suave(float x) {
            float a = Math.abs(x);
            if (a <= 0.9f) return x;
            recortes++;
            float y = 0.9f + 0.1f * (float) Math.tanh((a - 0.9f) / 0.1f);
            return x < 0 ? -y : y;
        }
    }
}
