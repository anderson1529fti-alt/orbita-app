package __PACKAGE__;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * 8.4 beta 7 · El karaoke con nota: tu voz (por el micrófono) frente a la del cantante (la voz separada del karaoke).
 *
 * Cada 20 ms se mide la nota que suena (con YIN: el retardo en que la onda más se parece a sí misma es su periodo) en
 * las dos voces. Al acabar, el juez compara: la afinación (si cantas la misma nota que el cantante, en cualquier octava:
 * un hombre puede cantar a una mujer una octava más grave) y el ritmo (si cantas cuando él canta, y callas cuando calla).
 * El micrófono llega un poco tarde (lo que tarda el sonido en salir y en volver): el juez busca ese retraso solo.
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/nota.sh).
 */
public final class NovaNota {
    /** Una medida cada 20 ms. */
    public static final double PASO = 0.02;
    static final double VENTANA = 0.04;
    static final double F_MIN = 70, F_MAX = 1050;
    /** El retraso del micrófono que se busca, como mucho (en medidas: 500 ms). */
    static final int RETRASO_MAX = 25;

    private NovaNota() { }

    static double log2(double x) { return Math.log(x) / Math.log(2); }

    /**
     * La nota de x[o…o+n) a sr (en semitonos MIDI, con decimales: 69 = la de 440 Hz), o NaN si no suena una nota clara.
     * d: espacio de trabajo, de al menos n/2+2.
     */
    static float altura(float[] x, int o, int n, int sr, double[] d) {
        int minLag = Math.max(2, (int) Math.floor(sr / F_MAX)), maxLag = Math.min(n / 2, (int) Math.ceil(sr / F_MIN));
        int w = n - maxLag;
        if (w < 32 || maxLag <= minLag + 2) return Float.NaN;
        d[0] = 1; double run = 0;
        for (int tau = 1; tau <= maxLag; tau++) {
            double s = 0;
            for (int i = 0; i < w; i++) { double v = x[o + i] - x[o + i + tau]; s += v * v; }
            run += s; d[tau] = run > 0 ? s * tau / run : 1;
        }
        int tau = -1;
        for (int t = minLag; t < maxLag; t++) {
            if (d[t] < 0.2) { while (t + 1 < maxLag && d[t + 1] < d[t]) t++; tau = t; break; }
        }
        if (tau < 0) return Float.NaN;
        double a = d[tau - 1], b = d[tau], c = d[tau + 1], den = a - 2 * b + c;
        double off = den > 0 ? 0.5 * (a - c) / den : 0;
        double f = sr / (tau + off);
        if (f < F_MIN || f > F_MAX) return Float.NaN;
        return (float) (69 + 12 * log2(f / 440));
    }

    static double rms(float[] x, int o, int n) { double e = 0; for (int i = 0; i < n; i++) e += x[o + i] * x[o + i]; return Math.sqrt(e / Math.max(1, n)); }

    // ---------------------------------------------------------------- la voz del cantante
    /**
     * Las notas del cantante, de su voz separada (voz.pcm: mono, 16 bits, 44,1 kHz), medidas poco a poco (avanza()) a
     * medida que hacen falta y que el separador la va escribiendo. Se lee a 11 kHz (para la nota de una voz sobra).
     */
    public static final class Referencia implements AutoCloseable {
        static final int DEC = 4, SR = 44100 / DEC;
        final RandomAccessFile f;
        float[] x = new float[SR * 30]; int nx;       // la voz a 11 kHz
        float[] notas = new float[3000]; int n;      // una cada PASO (NaN: no canta)
        final double[] d = new double[400];
        final byte[] b = new byte[4096 * DEC * 2];
        double pico = 0;                             // lo más fuerte que ha cantado (para saber cuándo calla)
        long leidas;                                 // muestras de 44,1 kHz ya leídas
        public Referencia(File voz) throws IOException { f = new RandomAccessFile(voz, "r"); }

        /** Mide hasta t (s), con lo que ya esté escrito (hasta disponibles muestras de 44,1 kHz). */
        public synchronized void avanza(double t, long disponibles) throws IOException {
            long hasta = Math.min(disponibles, Math.min(f.length() / 2, (long) Math.ceil((t + VENTANA) * 44100)));
            while (leidas + DEC <= hasta) {
                int k = (int) Math.min(b.length / 2, (hasta - leidas) / DEC * DEC);
                f.seek(leidas * 2); f.readFully(b, 0, k * 2);
                if (nx + k / DEC > x.length) x = java.util.Arrays.copyOf(x, Math.max(nx + k / DEC, x.length * 2));
                for (int i = 0; i + DEC <= k; i += DEC) {
                    double s = 0;
                    for (int j = 0; j < DEC; j++) { int o = 2 * (i + j); s += (short) ((b[o] & 0xff) | (b[o + 1] << 8)); }
                    x[nx++] = (float) (s / DEC / 32768.0);
                }
                leidas += k;
            }
            int win = (int) Math.round(VENTANA * SR), half = win / 2;
            while (true) {
                int c = (int) Math.round(n * PASO * SR);           // el centro de la medida n
                if (c + half > nx) break;
                float v = Float.NaN;
                if (c - half >= 0) {
                    double r = rms(x, c - half, win);
                    pico = Math.max(r, pico * 0.9999);
                    if (r > 0.006 && r > 0.08 * pico) v = altura(x, c - half, win, SR, d);
                }
                if (n >= notas.length) notas = java.util.Arrays.copyOf(notas, notas.length * 2);
                notas[n++] = v;
            }
        }
        /** Las medidas hechas. */
        public synchronized int hechas() { return n; }
        /** La nota de la medida i (NaN: no canta o aún no se sabe). */
        public synchronized float nota(int i) { return i >= 0 && i < n ? notas[i] : Float.NaN; }
        public synchronized float[] todas() { return java.util.Arrays.copyOf(notas, n); }
        @Override public void close() { try { f.close(); } catch (IOException ignored) { } }
    }

    // ---------------------------------------------------------------- tu voz
    /**
     * Lo que oye el micrófono (mono, a sr), a trozos, con el momento de la canción en que acaba cada trozo: cada 20 ms,
     * la nota que cantas, al juez. Lo que suena muy flojo (sin cantar, solo lo que se cuela de la música) no cuenta.
     */
    public static final class Oido {
        final int sr, win, hop; final float[] buf; int nb;
        final double[] d; final Juez juez;
        double suelo = 0.002;                         // el ruido de fondo (lo más flojo de los últimos segundos)
        public Oido(int sr, Juez juez) {
            this.sr = sr; this.juez = juez;
            win = (int) Math.round(VENTANA * sr); hop = (int) Math.round(PASO * sr);
            buf = new float[win + 8192]; d = new double[win / 2 + 4];
        }
        /** n muestras de x; tFin: el momento de la canción (s) en que acaba la última. */
        public void oye(float[] x, int n, double tFin) {
            int o = 0;
            while (o < n) {
                int k = Math.min(n - o, buf.length - nb);
                System.arraycopy(x, o, buf, nb, k); nb += k; o += k;
                while (nb >= win) {
                    double r = rms(buf, 0, win);
                    suelo = r < suelo ? r : suelo + (r - suelo) * 0.002;
                    float v = r > Math.max(0.004, 2.5 * suelo) ? altura(buf, 0, win, sr, d) : Float.NaN;
                    // (el centro de esta medida: lo que queda por detrás de él, hasta tFin)
                    double tc = tFin - (n - o + nb - win / 2.0) / sr;
                    juez.pon(tc, v);
                    System.arraycopy(buf, hop, buf, 0, nb - hop); nb -= hop;
                }
            }
        }
        public void olvida() { nb = 0; }
    }

    // ---------------------------------------------------------------- el juez
    /** La nota de una canción cantada. */
    public static final class Resultado {
        public int nota = -1;          // de 0 a 100 (-1: no has cantado bastante para dar nota)
        public double afinacion;       // 0…1: lo bien que das la nota cuando cantas con él
        public double ritmo;           // 0…1: si cantas cuando él canta (y callas cuando calla)
        public int retrasoMs;          // lo que llegaba tarde el micrófono
        public double segundos;        // lo que has cantado con él (s)
        public String json() {
            return String.format(java.util.Locale.US, "{\"nota\":%d,\"afinacion\":%.3f,\"ritmo\":%.3f,\"retrasoMs\":%d,\"segundos\":%.1f}", nota, afinacion, ritmo, retrasoMs, segundos);
        }
    }

    /** Lo que has cantado (una medida cada PASO, por el momento de la canción) y, al acabar, tu nota. */
    public static final class Juez {
        float[] u = new float[3000];   // tu nota en cada medida (NaN: callas)
        boolean[] oida = new boolean[3000];
        public synchronized void pon(double t, float midi) {
            int i = (int) Math.round(t / PASO);
            if (i < 0) return;
            if (i >= u.length) { int m = Math.max(i + 1, u.length * 2); u = java.util.Arrays.copyOf(u, m); oida = java.util.Arrays.copyOf(oida, m); }
            u[i] = midi; oida[i] = true;
        }
        public synchronized void borra() { java.util.Arrays.fill(oida, false); }
        public synchronized float tu(int i) { return i >= 0 && i < u.length && oida[i] ? u[i] : Float.NaN; }
        public synchronized boolean oida(int i) { return i >= 0 && i < oida.length && oida[i]; }

        /** Lo bien que va una nota tuya frente a la suya (en cualquier octava): 1 en su nota (un cuarto de semitono arriba o abajo), 0 a semitono y cuarto o más. */
        static double acierto(float tu, float suya) {
            double dd = tu - suya; dd -= 12 * Math.rint(dd / 12); dd = Math.abs(dd);
            return dd <= 0.25 ? 1 : dd >= 1.25 ? 0 : 1 - (dd - 0.25);
        }

        /** Tu nota, frente a ref (las notas del cantante), entre las medidas i0 e i1; tono: los semitonos que subiste la canción. */
        public synchronized Resultado puntua(float[] ref, int i0, int i1, int tono) {
            Resultado r = new Resultado();
            i0 = Math.max(0, i0); i1 = Math.min(ref.length, i1);
            if (i1 - i0 < 50) return r;
            // el retraso del micrófono: con el que más coincide cuándo cantas con cuándo canta él (sin mirar la nota: así
            // desafinar no cambia el retraso)
            int mejor = 0; double mv = -1e18;
            for (int L = 0; L <= RETRASO_MAX; L++) {
                double s = 0;
                for (int i = i0; i < i1; i++) {
                    if (!oida(i + L)) continue;
                    boolean canta = !Float.isNaN(ref[i]), cantas = !Float.isNaN(tu(i + L));
                    if (canta && cantas) s += 1; else if (canta != cantas) s -= 1;
                }
                if (s > mv + 1e-9) { mv = s; mejor = L; }
            }
            int refV = 0, ambas = 0, tuV = 0, sobra = 0; double sum = 0;
            for (int i = i0; i < i1; i++) {
                if (!oida(i + mejor)) continue;
                float t = tu(i + mejor); boolean canta = !Float.isNaN(ref[i]), cantas = !Float.isNaN(t);
                if (canta) refV++;
                if (cantas) tuV++;
                if (canta && cantas) { ambas++; sum += acierto(t, ref[i] + tono); }
                if (cantas && !canta) {
                    // (cantar justo antes o después de él no es «de sobra»: un cuarto de segundo a cada lado)
                    boolean cerca = false;
                    for (int j = Math.max(i0, i - 12); j <= Math.min(i1 - 1, i + 12) && !cerca; j++) cerca = !Float.isNaN(ref[j]);
                    if (!cerca) sobra++;
                }
            }
            r.retrasoMs = (int) Math.round(mejor * PASO * 1000);
            r.segundos = ambas * PASO;
            if (refV < 150) return r;   // (menos de 3 s cantando él mientras te oía: sin nota)
            r.afinacion = ambas > 0 ? sum / ambas : 0;
            double presencia = ambas / (double) refV;
            double deSobra = tuV > 0 ? sobra / (double) tuV : 0;
            r.ritmo = Math.max(0, Math.min(1, presencia * 1.15)) * (1 - 0.6 * deSobra);
            // (la afinación manda; el ritmo quita como mucho la mitad)
            r.nota = (int) Math.round(100 * Math.pow(Math.max(0, Math.min(1, r.afinacion)), 0.7) * (0.5 + 0.5 * r.ritmo));
            return r;
        }

        /** Cómo vas ahora: la afinación de los últimos s segundos hasta la medida i (0…1; -1 si aún no hay bastante). */
        public synchronized double vivo(Referencia ref, int i, double s, int tono, int retraso) {
            int n = (int) Math.round(s / PASO); double sum = 0; int m = 0;
            for (int k = Math.max(0, i - n); k <= i; k++) {
                float a = ref.nota(k); if (Float.isNaN(a)) continue;
                float t = tu(k + retraso); if (Float.isNaN(t)) continue;
                sum += acierto(t, a + tono); m++;
            }
            return m >= 15 ? sum / m : -1;
        }
    }
}
