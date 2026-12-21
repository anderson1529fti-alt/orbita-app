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
    /** 8.4 beta 9 · Los niveles: en fácil hay mucho margen (de nota y de tiempo); en difícil, ninguno. */
    public static final int FACIL = 0, NORMAL = 1, DIFICIL = 2;
    /** Hasta cuántos semitonos de su nota cuenta entera y desde cuántos ya no cuenta nada, por nivel. */
    static final double[] LLENO = { 0.5, 0.25, 0.1 }, CERO = { 2.0, 1.25, 0.6 };
    /** El margen de tiempo, por nivel (en medidas, a cada lado: 240, 100 y 20 ms). */
    static final int[] HOLGURA = { 12, 5, 1 };
    /** Lo que vale una nota del cantante cantada por ti: «¡Perfecto!», «Bien», «Casi» o fallada. */
    public static final int FALLO = 0, CASI = 1, BIEN = 2, PERFECTO = 3;
    static int nv(int nivel) { return Math.max(FACIL, Math.min(DIFICIL, nivel)); }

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
        /**
         * 8.4 beta 14 · Cuándo canta de verdad (una medida cada 100 ms, de lo fuerte que canta en su voz separada): donde no
         * canta, lo que mide no son notas suyas (lo que se cuela de los instrumentos, un respiro). null: no se sabe.
         */
        public void setCanta(boolean[] c) { canta = c; }
        private volatile boolean[] canta;
        /** La nota de la medida i (NaN: no canta o aún no se sabe), ya limpia (ver [limpia]). */
        public synchronized float nota(int i) { return i >= 0 && i < n ? limpia(notas, i, n, canta) : Float.NaN; }
        public synchronized float[] todas() {
            float[] o = new float[n]; boolean[] c = canta;
            for (int i = 0; i < n; i++) o[i] = limpia(notas, i, n, c);
            return o;
        }
        /** Las notas tal cual se midieron (para las pruebas). */
        public synchronized float[] crudas() { return java.util.Arrays.copyOf(notas, n); }
        @Override public void close() { try { f.close(); } catch (IOException ignored) { } }
    }

    /**
     * 8.4 beta 14 · La nota de la medida i del cantante, limpia: una medida suelta (menos de tres de las cinco de alrededor
     * con nota) es ruido o una consonante; un salto de octava del medidor frente a las de al lado se devuelve a su octava;
     * y se queda la mediana de las cinco (sin los picos de una medida). Un hueco de una medida entre dos parecidas se
     * rellena. Donde canta (si se sabe) dice que no canta, no hay nota.
     */
    static float limpia(float[] r, int i, int n, boolean[] canta) {
        if (canta != null && canta.length > 0) {
            int k = (int) (i * PASO / 0.1);
            if (k < canta.length && !canta[k] && !(k > 0 && canta[k - 1]) && !(k + 1 < canta.length && canta[k + 1])) return Float.NaN;
        }
        float v = r[i];
        if (Float.isNaN(v)) {
            if (i > 0 && i + 1 < n && !Float.isNaN(r[i - 1]) && !Float.isNaN(r[i + 1]) && Math.abs(r[i - 1] - r[i + 1]) < 1f) return (r[i - 1] + r[i + 1]) / 2;
            return Float.NaN;
        }
        int m = 0;
        float[] w = new float[5];
        for (int k = i - 2; k <= i + 2; k++) if (k >= 0 && k < n && !Float.isNaN(r[k])) w[m++] = r[k];
        if (m < 3) return Float.NaN;
        // (la octava de las de alrededor, sin plegar: la mediana de todas)
        float[] u = java.util.Arrays.copyOf(w, m); java.util.Arrays.sort(u);
        float med0 = u[m / 2];
        if (Math.abs(v - med0) > 6f) v += 12f * Math.round((med0 - v) / 12f);
        // la mediana, con cada una plegada a la octava de esta
        for (int k = 0; k < m; k++) w[k] += 12f * Math.round((v - w[k]) / 12f);
        java.util.Arrays.sort(w, 0, m);
        return w[m / 2];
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
        // 8.4 beta 9 · lo que se cuela de la música por el altavoz: cuánto de lo que suena llega al micrófono (aprendido
        // de los ratos en que no cantas: lo más bajo de los últimos 10 s) y, con eso, la música que hay en lo que oye
        final double[] qs = new double[500]; int nq; long nqTot; double acople = 0;
        /** Lo fuerte que llega (rms, para el medidor) y si la última medida contó como voz tuya. */
        public volatile double nivel; public volatile boolean teOye;
        /** Lo más fuerte que ha llegado (para saber si el micrófono llega muy flojo). */
        public volatile double maxNivel;
        static final double ABS = 0.0015;
        public Oido(int sr, Juez juez) {
            this.sr = sr; this.juez = juez;
            win = (int) Math.round(VENTANA * sr); hop = (int) Math.round(PASO * sr);
            buf = new float[win + 8192]; d = new double[win / 2 + 4];
        }
        /** n muestras de x; tFin: el momento de la canción (s) en que acaba la última. */
        public void oye(float[] x, int n, double tFin) { oye(x, n, tFin, 0); }
        /**
         * Lo mismo, sabiendo lo que suena ahora (eco: el rms de la música que sale, lo más fuerte de los últimos 400 ms):
         * así lo que se cuela de la música por el altavoz no te tapa ni cuenta como tu voz.
         */
        public void oye(float[] x, int n, double tFin, double eco) {
            int o = 0;
            while (o < n) {
                int k = Math.min(n - o, buf.length - nb);
                System.arraycopy(x, o, buf, nb, k); nb += k; o += k;
                while (nb >= win) {
                    double r = rms(buf, 0, win);
                    nivel = r; if (r > maxNivel) maxNivel = r;
                    if (eco > 1e-5) {
                        qs[(int) (nq++ % qs.length)] = r / eco; nqTot++;
                        if (nqTot % 25 == 0 && nqTot >= 50) {
                            int m = (int) Math.min(nqTot, qs.length); double[] c = java.util.Arrays.copyOf(qs, m); java.util.Arrays.sort(c);
                            acople = c[(int) (m * 0.2)];
                        }
                    }
                    double musica = 1.5 * acople * eco;
                    // (lo que queda al quitar la música: eso eres tú, o el ruido)
                    double rr = musica > 0 ? Math.sqrt(Math.max(0, r * r - musica * musica)) : r;
                    suelo = rr < suelo ? rr : suelo + (rr - suelo) * 0.002;
                    boolean voz = rr > Math.max(ABS, 2.5 * suelo);
                    float v = voz ? altura(buf, 0, win, sr, d) : Float.NaN;
                    teOye = !Float.isNaN(v);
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
        // 8.4 beta 9 · el nivel, sus notas una a una (¡perfecto!, bien, casi, falladas), la mejor racha, las notas largas
        // que aguantaste, los vibratos y lo que suma todo eso (extra) a la nota de la afinación y el ritmo (base)
        public int nivel = NORMAL, perfectas, buenas, casi, falladas, racha, largas, sostenidas, vibratos, extra, base = -1;
        public String json() {
            return String.format(java.util.Locale.US, "{\"nota\":%d,\"afinacion\":%.3f,\"ritmo\":%.3f,\"retrasoMs\":%d,\"segundos\":%.1f,\"nivel\":%d,\"perfectas\":%d,\"buenas\":%d,\"casi\":%d,\"falladas\":%d,\"racha\":%d,\"largas\":%d,\"sostenidas\":%d,\"vibratos\":%d,\"extra\":%d,\"base\":%d}",
                nota, afinacion, ritmo, retrasoMs, segundos, nivel, perfectas, buenas, casi, falladas, racha, largas, sostenidas, vibratos, extra, base);
        }
    }

    /** 8.4 beta 9 · Una nota del cantante: de la medida i0 a la i1 (sin incluir), en la nota m. */
    public static final class Nota {
        public final int i0, i1; public final float m;
        Nota(int i0, int i1, float m) { this.i0 = i0; this.i1 = i1; this.m = m; }
        public double segundos() { return (i1 - i0) * PASO; }
    }

    /**
     * Las notas del cantante entre las medidas from y to: tramos en que canta seguido (con huecos de una medida como
     * mucho) sin moverse más de dos tercios de semitono; de 160 ms o más.
     */
    public static java.util.List<Nota> trocea(float[] ref, int from, int to) {
        java.util.List<Nota> out = new java.util.ArrayList<>();
        to = Math.min(to, ref.length);
        int i = Math.max(0, from);
        while (i < to) {
            if (Float.isNaN(ref[i])) { i++; continue; }
            int a = i; double sum = ref[i]; int m = 1; int last = i; int k = i + 1;
            while (k < to) {
                float v = ref[k];
                if (Float.isNaN(v)) { if (k - last > 1) break; k++; continue; }
                if (Math.abs(v - sum / m) > 0.67) break;
                sum += v; m++; last = k; k++;
            }
            if (last + 1 - a >= 8) out.add(new Nota(a, last + 1, (float) (sum / m)));
            i = last + 1;
        }
        return out;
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
        /** 8.4 beta 14 · Borra lo oído entre las medidas i0 e i1 (el modo práctica: cada vuelta, de cero). */
        public synchronized void borra(int i0, int i1) { for (int i = Math.max(0, i0); i < Math.min(oida.length, i1); i++) oida[i] = false; }
        /**
         * 8.4 beta 14 · La nota (0…100) de un trozo, de sus notas una a una (cada una cuenta lo que dura; las que callaste,
         * cero): para cada vuelta del modo práctica y para tu mejor momento. -1 si en el trozo hay menos de minNotas notas
         * suyas o no cantaste ninguna.
         */
        public synchronized int tramo(float[] ref, int i0, int i1, int tono, int nivel, int L, int minNotas) {
            double sum = 0, peso = 0; int notas = 0, oidas = 0;
            for (Nota q : trocea(ref, i0, i1)) {
                double f = notaDe(q, ref, tono, nivel, L), w = q.i1 - q.i0;
                notas++; peso += w;
                if (!Double.isNaN(f)) { oidas++; sum += f * w; }
            }
            if (notas < Math.max(1, minNotas) || oidas == 0 || peso <= 0) return -1;
            return (int) Math.round(100 * Math.pow(Math.max(0, Math.min(1, sum / peso)), 0.8));
        }
        public synchronized float tu(int i) { return i >= 0 && i < u.length && oida[i] ? u[i] : Float.NaN; }
        public synchronized boolean oida(int i) { return i >= 0 && i < oida.length && oida[i]; }

        /** Lo bien que va una nota tuya frente a la suya (en cualquier octava): 1 en su nota (un cuarto de semitono arriba o abajo), 0 a semitono y cuarto o más. */
        static double acierto(float tu, float suya) { return acierto(tu, suya, NORMAL); }
        static double acierto(float tu, float suya, int nivel) {
            double dd = tu - suya; dd -= 12 * Math.rint(dd / 12); dd = Math.abs(dd);
            double a = LLENO[nv(nivel)], b = CERO[nv(nivel)];
            return dd <= a ? 1 : dd >= b ? 0 : 1 - (dd - a) / (b - a);
        }
        /** Lo mejor que diste su nota s (en la medida i, con el retraso L), con el margen de tiempo del nivel (-1: callabas). */
        synchronized double mejor(float s, int i, int L, int nivel) {
            int h = HOLGURA[nv(nivel)]; double b = -1;
            for (int k = i + L - h; k <= i + L + h; k++) { float t = tu(k); if (!Float.isNaN(t)) b = Math.max(b, acierto(t, s, nivel)); }
            return b;
        }
        /** Lo bien que cantaste una nota suya (0…1; NaN si callabas en toda ella). */
        public synchronized double notaDe(Nota q, float[] ref, int tono, int nivel, int L) {
            double sum = 0; int m = 0, oidas = 0;
            for (int i = q.i0; i < q.i1 && i < ref.length; i++) {
                if (Float.isNaN(ref[i])) continue;
                double b = mejor(ref[i] + tono, i, L, nivel); m++;
                if (b >= 0) { oidas++; sum += b; }
            }
            return oidas == 0 || m == 0 ? Double.NaN : sum / m;
        }
        public static int vale(double f) { return Double.isNaN(f) ? FALLO : f >= 0.75 ? PERFECTO : f >= 0.5 ? BIEN : f >= 0.25 ? CASI : FALLO; }
        /** Si en una nota larga tuya hay vibrato: tu nota sube y baja de 3,5 a 8 veces por segundo, de 0,3 a 2 semitonos de arriba abajo. */
        synchronized boolean vibrato(Nota q, int L) {
            int n = q.i1 - q.i0; if (n < 30) return false;
            double[] y = new double[n]; int ok = 0;
            for (int k = 0; k < n; k++) { float t = tu(q.i0 + k + L); y[k] = Float.isNaN(t) ? Double.NaN : t; if (!Float.isNaN(t)) ok++; }
            if (ok < n * 0.8) return false;
            for (int k = 1; k < n; k++) if (Double.isNaN(y[k])) y[k] = y[k - 1];
            if (Double.isNaN(y[0])) return false;
            int cambios = 0; double e = 0; int prev = 0; int m = 0;
            for (int k = 5; k < n - 5; k++) {
                double avg = 0; for (int j = k - 5; j <= k + 5; j++) avg += y[j]; avg /= 11;
                double dv = y[k] - avg; e += dv * dv; m++;
                int sg = dv > 0.04 ? 1 : dv < -0.04 ? -1 : 0;
                if (sg != 0 && prev != 0 && sg != prev) cambios++;
                if (sg != 0) prev = sg;
            }
            if (m == 0) return false;
            double hz = cambios / 2.0 / (m * PASO), amp = Math.sqrt(e / m) * Math.sqrt(2) * 2;
            return hz >= 3.5 && hz <= 8 && amp >= 0.3 && amp <= 2.0;
        }

        /**
         * 8.4 beta 9 · Lo que llega tarde el micrófono (en medidas), entre las medidas i0 e i1 de ref: el retraso con el que
         * más coincide cuándo cantas con cuándo canta él (sin mirar la nota: así desafinar no lo cambia). -1 si en ese rato
         * no cantáis a la vez al menos minAmbas medidas.
         */
        public synchronized int retraso(float[] ref, int i0, int i1, int minAmbas) {
            i0 = Math.max(0, i0); i1 = Math.min(ref.length, i1);
            int mejor = 0, ambas = 0; double mv = -1e18;
            for (int L = 0; L <= RETRASO_MAX; L++) {
                double s = 0; int a = 0;
                for (int i = i0; i < i1; i++) {
                    if (!oida(i + L)) continue;
                    boolean canta = !Float.isNaN(ref[i]), cantas = !Float.isNaN(tu(i + L));
                    if (canta && cantas) { s += 1; a++; } else if (canta != cantas) s -= 1;
                }
                if (s > mv + 1e-9) { mv = s; mejor = L; ambas = a; }
            }
            return ambas >= minAmbas ? mejor : -1;
        }

        /** Tu nota, frente a ref (las notas del cantante), entre las medidas i0 e i1; tono: los semitonos que subiste la canción. */
        public synchronized Resultado puntua(float[] ref, int i0, int i1, int tono) { return puntua(ref, i0, i1, tono, NORMAL); }
        public synchronized Resultado puntua(float[] ref, int i0, int i1, int tono, int nivel) {
            Resultado r = new Resultado(); r.nivel = nv(nivel);
            i0 = Math.max(0, i0); i1 = Math.min(ref.length, i1);
            if (i1 - i0 < 50) return r;
            // el retraso del micrófono: con el que más coincide cuándo cantas con cuándo canta él (sin mirar la nota: así
            // desafinar no cambia el retraso)
            int mejor = retraso(ref, i0, i1, 0);
            int refV = 0, ambas = 0, tuV = 0, sobra = 0; double sum = 0;
            for (int i = i0; i < i1; i++) {
                if (!oida(i + mejor)) continue;
                float t = tu(i + mejor); boolean canta = !Float.isNaN(ref[i]), cantas = !Float.isNaN(t);
                if (canta) refV++;
                if (cantas) tuV++;
                if (canta) { double b = mejor(ref[i] + tono, i, mejor, nivel); if (b >= 0) { ambas++; sum += b; } }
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
            r.base = (int) Math.round(100 * Math.pow(Math.max(0, Math.min(1, r.afinacion)), 0.7) * (0.5 + 0.5 * r.ritmo));
            // 8.4 beta 9 · nota a nota: cuántas perfectas, bien, casi y falladas, la mejor racha (seguidas, bien o mejor), las
            // largas (0,8 s o más) que aguantaste y sus vibratos; si ya ibas bien (40 o más), te acercan al 100 (hasta 6 de cada
            // 10 puntos que te faltaban)
            int seguidas = 0;
            for (Nota q : trocea(ref, i0, i1)) {
                double f = notaDe(q, ref, tono, nivel, mejor); int v = vale(f);
                if (v == PERFECTO) r.perfectas++; else if (v == BIEN) r.buenas++; else if (v == CASI) r.casi++; else r.falladas++;
                seguidas = v >= BIEN ? seguidas + 1 : 0; r.racha = Math.max(r.racha, seguidas);
                if (q.segundos() >= 0.8) { r.largas++; if (!Double.isNaN(f) && f >= 0.7) { r.sostenidas++; if (vibrato(q, mejor)) r.vibratos++; } }
            }
            if (r.base >= 40) {
                double x = (r.largas > 0 ? 4.0 * r.sostenidas / r.largas : 0) + 3.0 * Math.min(1, r.vibratos / 2.0) + 3.0 * Math.min(1, r.racha / 10.0);
                r.extra = (int) Math.round((100 - r.base) * 0.6 * Math.min(1, x / 10));
            }
            r.nota = Math.min(100, r.base + r.extra);
            return r;
        }

        /** Cómo vas ahora: la afinación de los últimos s segundos hasta la medida i (0…1; -1 si aún no hay bastante). */
        public synchronized double vivo(Referencia ref, int i, double s, int tono, int retraso) { return vivo(ref, i, s, tono, retraso, NORMAL); }
        public synchronized double vivo(Referencia ref, int i, double s, int tono, int retraso, int nivel) {
            int n = (int) Math.round(s / PASO); double sum = 0; int m = 0;
            for (int k = Math.max(0, i - n); k <= i; k++) {
                float a = ref.nota(k); if (Float.isNaN(a)) continue;
                double b = mejor(a + tono, k, retraso, nivel); if (b < 0) continue;
                sum += b; m++;
            }
            return m >= 15 ? sum / m : -1;
        }
    }
}
