package __PACKAGE__;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 8.0 fase 7 · La revisión completa y el mastering de Nova.
 *
 * Cómo: el remix se toca una vez «en crudo» (sin el limitador del final) a un archivo temporal mientras se mide todo
 * (Mide): el volumen de cada canción y de cada paso (en LUFS, como las plataformas), los graves frente a los medios, la
 * fase entre los dos canales, los picos que saturarían y la continua. Con eso Nova decide (decide → Ajuste): iguala las
 * canciones que suenan mucho más fuertes o más flojas que las demás, baja los pasos que se amontonan, quita los graves de
 * sobra donde se juntan dos bajos, cierra el estéreo si se anula en mono y calcula el volumen final. Luego lo vuelve a
 * tocar desde el archivo con la cadena de mastering (Cadena): limpieza de subgraves, tres bandas (los graves, en el
 * centro), compresión suave por bandas y un limitador de picos reales (true peak) con el techo a -1 dBTP. Mide lo que
 * sale y, si no ha llegado al volumen o el limitador ha tenido que apretar de más, lo corrige y lo vuelve a tocar
 * (ajusta). Lo último va a AAC (la biblioteca), a WAV o a FLAC (Wav, Flac: el FLAC lo escribe Órbita, sin librerías).
 *
 * Java sin Android: se prueba en el ordenador (pruebas/mezcla/master.sh).
 */
final class NovaMaster {
    static final int SR = 44100;
    static final int SUB = SR / 10;                   // trozos de 100 ms
    static final double F_BAJ = 120, F_AGU = 5000;    // las tres bandas: graves · medios · agudos
    static final float CRUDO = 0.25f;                 // (el crudo se guarda a 16 bits con 12 dB de margen)
    static final double Q = Math.sqrt(0.5);

    interface Fuente { int read(float[] out, int max) throws Exception; }
    interface Para { boolean para(); }
    interface Avance { void va(double f); }

    // ======================================================================================== filtros
    /** {b0, b1, b2, a1, a2} ya divididos por a0 (las del «cookbook» de Robert Bristow-Johnson). */
    static double[] lp(double f, double q) {
        double w = 2 * Math.PI * f / SR, c = Math.cos(w), al = Math.sin(w) / (2 * q), a0 = 1 + al;
        return new double[] { (1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - al) / a0 };
    }
    static double[] hp(double f, double q) {
        double w = 2 * Math.PI * f / SR, c = Math.cos(w), al = Math.sin(w) / (2 * q), a0 = 1 + al;
        return new double[] { (1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - al) / a0 };
    }
    static double[] ap(double f, double q) {
        double w = 2 * Math.PI * f / SR, c = Math.cos(w), al = Math.sin(w) / (2 * q), a0 = 1 + al;
        return new double[] { (1 - al) / a0, -2 * c / a0, 1, -2 * c / a0, (1 - al) / a0 };
    }
    static final class Bq {
        final double b0, b1, b2, a1, a2; double x1, x2, y1, y2;
        Bq(double[] c) { b0 = c[0]; b1 = c[1]; b2 = c[2]; a1 = c[3]; a2 = c[4]; }
        double run(double x) { double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = y; return y; }
    }
    /**
     * Tres bandas de Linkwitz-Riley de 4.º orden (120 Hz y 5 kHz): sumadas, suenan igual que antes (solo cambia la fase,
     * igual en todas las frecuencias de cada banda): los graves pasan también por el «todo pasa» de 5 kHz.
     */
    static final class Split {
        final Bq l1 = new Bq(lp(F_BAJ, Q)), l2 = new Bq(lp(F_BAJ, Q)), h1 = new Bq(hp(F_BAJ, Q)), h2 = new Bq(hp(F_BAJ, Q));
        final Bq m1 = new Bq(lp(F_AGU, Q)), m2 = new Bq(lp(F_AGU, Q)), u1 = new Bq(hp(F_AGU, Q)), u2 = new Bq(hp(F_AGU, Q));
        final Bq a = new Bq(ap(F_AGU, Q));
        double lo, mi, hi;
        void run(double x) {
            lo = a.run(l2.run(l1.run(x)));
            double r = h2.run(h1.run(x));
            mi = m2.run(m1.run(r)); hi = u2.run(u1.run(r));
        }
    }

    /**
     * El pico real (true peak): cuatro veces más muestras para ver los picos que caen entre muestra y muestra (con 32
     * muestras por punto: con las 12 de la norma BS.1770 se queda corto en los golpes secos, y otros medidores, como el de
     * ffmpeg, ven más). push(x[n]) da el más alto entre x[n-16] y los tres puntos que hay hasta x[n-15].
     */
    static final class Tp {
        static final int N = 32, D = 16;
        static final double[][] H = new double[4][N];
        static {
            for (int p = 1; p < 4; p++) {
                double s = 0;
                for (int k = 0; k < N; k++) {
                    double tau = D - k - p / 4.0;   // la distancia (en muestras) del punto a x[n-k]
                    double sinc = Math.sin(Math.PI * tau) / (Math.PI * tau);
                    double u = tau / (D + 0.5), w = 0.42 + 0.5 * Math.cos(Math.PI * u) + 0.08 * Math.cos(2 * Math.PI * u);
                    H[p][k] = sinc * w; s += H[p][k];
                }
                for (int k = 0; k < N; k++) H[p][k] /= s;
            }
        }
        final double[] x = new double[N]; int w;
        /** (umbral: si las dos muestras de alrededor están por debajo, no mira entre ellas: no pueden pasar del techo) */
        double push(double v, double umbral) {
            x[w] = v; w = (w + 1) % N;
            double a = Math.abs(x[(w + N - 1 - D) % N]), b = Math.abs(x[(w + N - D) % N]);
            double m = a;
            if (Math.max(a, b) < umbral) return m;
            for (int p = 1; p < 4; p++) {
                double y = 0;
                double[] h = H[p];
                for (int k = 0, j = (w + N - 1) % N; k < N; k++, j = (j + N - 1) % N) y += h[k] * x[j];
                y = Math.abs(y);
                if (y > m) m = y;
            }
            return m;
        }
    }

    // ======================================================================================== 1 · medir
    /** Todo lo que se mide de un remix, en trozos de 100 ms (con el pico real si tp). */
    static final class Mide {
        final double[] s1, s2;
        final double[] zl = new double[4], zr = new double[4], ql = new double[4], qr = new double[4];
        final Split sl = new Split(), sr = new Split();
        final boolean tp;
        final Tp tl = new Tp(), tr = new Tp();
        int cnt; double acc, b0, b1, b2, pkb, lr, ll, rr, glr, gll, grr;
        float[] e = new float[4096], eb0 = new float[4096], eb1 = new float[4096], eb2 = new float[4096], pk = new float[4096];
        float[] clr = new float[4096], cll = new float[4096], crr = new float[4096], cglr = new float[4096], cgll = new float[4096], cgrr = new float[4096];
        int ne;
        double pico, tpMax, dcL, dcR; long n, overs;
        double dn = 1e-15;

        Mide(boolean tp) {
            this.tp = tp;
            double K = Math.tan(Math.PI * 1681.974450955533 / SR), Qk = 0.7071752369554196, Vh = Math.pow(10, 3.999843853973347 / 20), Vb = Math.pow(Vh, 0.4996667741545416);
            double a0 = 1 + K / Qk + K * K;
            s1 = new double[] { (Vh + Vb * K / Qk + K * K) / a0, 2 * (K * K - Vh) / a0, (Vh - Vb * K / Qk + K * K) / a0, 2 * (K * K - 1) / a0, (1 - K / Qk + K * K) / a0 };
            K = Math.tan(Math.PI * 38.13547087602444 / SR); Qk = 0.5003270373238773;
            a0 = 1 + K / Qk + K * K;
            s2 = new double[] { 1, -2, 1, 2 * (K * K - 1) / a0, (1 - K / Qk + K * K) / a0 };
        }
        private static double bq(double[] c, double[] z, double x) {
            double y = c[0] * x + c[1] * z[0] + c[2] * z[1] - c[3] * z[2] - c[4] * z[3];
            z[1] = z[0]; z[0] = x; z[3] = z[2]; z[2] = y;
            return y;
        }
        void push(float[] buf, int frames) { for (int i = 0; i < frames; i++) push(buf[2 * i], buf[2 * i + 1]); }
        void push(double l, double r) {
            dn = -dn; l += dn; r += dn;
            double kl = bq(s2, ql, bq(s1, zl, l)), kr = bq(s2, qr, bq(s1, zr, r));
            acc += kl * kl + kr * kr;
            sl.run(l); sr.run(r);
            b0 += (sl.lo * sl.lo + sr.lo * sr.lo) * 0.5; b1 += (sl.mi * sl.mi + sr.mi * sr.mi) * 0.5; b2 += (sl.hi * sl.hi + sr.hi * sr.hi) * 0.5;
            lr += l * r; ll += l * l; rr += r * r;
            glr += sl.lo * sr.lo; gll += sl.lo * sl.lo; grr += sr.lo * sr.lo;
            double a = Math.max(Math.abs(l), Math.abs(r));
            if (a > 1.0) overs++;
            if (a > pkb) pkb = a;
            if (a > pico) pico = a;
            if (tp) { double t = Math.max(tl.push(l, 0.25), tr.push(r, 0.25)); if (t > tpMax) tpMax = t; }
            dcL += l; dcR += r; n++;
            if (++cnt == SUB) {
                if (ne == e.length) grow();
                e[ne] = (float) (acc / SUB); eb0[ne] = (float) (b0 / SUB); eb1[ne] = (float) (b1 / SUB); eb2[ne] = (float) (b2 / SUB); pk[ne] = (float) pkb;
                clr[ne] = (float) lr; cll[ne] = (float) ll; crr[ne] = (float) rr; cglr[ne] = (float) glr; cgll[ne] = (float) gll; cgrr[ne] = (float) grr;
                ne++;
                acc = b0 = b1 = b2 = pkb = lr = ll = rr = glr = gll = grr = 0; cnt = 0;
            }
        }
        private void grow() {
            int m = e.length * 2;
            e = Arrays.copyOf(e, m); eb0 = Arrays.copyOf(eb0, m); eb1 = Arrays.copyOf(eb1, m); eb2 = Arrays.copyOf(eb2, m); pk = Arrays.copyOf(pk, m);
            clr = Arrays.copyOf(clr, m); cll = Arrays.copyOf(cll, m); crr = Arrays.copyOf(crr, m); cglr = Arrays.copyOf(cglr, m); cgll = Arrays.copyOf(cgll, m); cgrr = Arrays.copyOf(cgrr, m);
        }
        int at(double s) { return (int) Math.floor(s * 10); }
        /** El volumen integrado (LUFS, con las dos puertas de la norma) de los trozos [a, b); -70 si es silencio. */
        double lufs(int a, int b) {
            a = Math.max(0, a); b = Math.min(ne, b);
            int nb = b - a - 3;
            if (nb <= 0) return -70;
            double s = 0; int k = 0;
            for (int j = 0; j < nb; j++) { double v = (e[a + j] + e[a + j + 1] + e[a + j + 2] + e[a + j + 3]) / 4.0; if (-0.691 + 10 * Math.log10(v + 1e-20) > -70) { s += v; k++; } }
            if (k == 0) return -70;
            double rel = -0.691 + 10 * Math.log10(s / k) - 10;
            s = 0; k = 0;
            for (int j = 0; j < nb; j++) { double v = (e[a + j] + e[a + j + 1] + e[a + j + 2] + e[a + j + 3]) / 4.0; double lj = -0.691 + 10 * Math.log10(v + 1e-20); if (lj > -70 && lj > rel) { s += v; k++; } }
            return k == 0 ? -70 : -0.691 + 10 * Math.log10(s / k);
        }
        double lufs() { return lufs(0, ne); }
        /** Los trozos que cuentan (los que suenan: hasta 20 dB por debajo del volumen de [a, b)). */
        boolean fuerte(int j, double ref) { return -0.691 + 10 * Math.log10(e[j] + 1e-20) > Math.max(-70, ref - 20); }
        /** Los graves (o los agudos, b = 2) frente a los medios en [a, b), en dB, solo con los trozos que suenan. */
        double banda(int band, int a, int b) {
            a = Math.max(0, a); b = Math.min(ne, b);
            double ref = lufs(a, b), x = 0, m = 0;
            float[] eb = band == 0 ? eb0 : eb2;
            for (int j = a; j < b; j++) if (fuerte(j, ref)) { x += eb[j]; m += eb1[j]; }
            return m <= 1e-20 ? 0 : 10 * Math.log10((x + 1e-20) / m);
        }
        /** La correlación entre los dos canales (1: igual en los dos · 0: nada que ver · -1: en contra), toda o solo los graves. */
        double corr(boolean graves, int a, int b) {
            a = Math.max(0, a); b = Math.min(ne, b);
            double ref = lufs(a, b), x = 0, p = 0, q = 0;
            for (int j = a; j < b; j++) if (fuerte(j, ref)) {
                if (graves) { x += cglr[j]; p += cgll[j]; q += cgrr[j]; } else { x += clr[j]; p += cll[j]; q += crr[j]; }
            }
            return p * q <= 1e-30 ? 1 : x / Math.sqrt(p * q);
        }
        /** El nivel de una banda (dB de su potencia) que solo pasan los trozos más fuertes (pct: 0,9 → el 10 % más fuerte). */
        double pct(int band, double pct) {
            double ref = lufs();
            float[] eb = band == 0 ? eb0 : band == 1 ? eb1 : eb2;
            int k = 0; double[] v = new double[ne];
            for (int j = 0; j < ne; j++) if (fuerte(j, ref)) v[k++] = 10 * Math.log10(eb[j] + 1e-20);
            if (k == 0) return -60;
            Arrays.sort(v, 0, k);
            return v[Math.min(k - 1, (int) Math.floor(pct * k))];
        }
        double picoDb() { return 20 * Math.log10(pico + 1e-12); }
        double tpDb() { return 20 * Math.log10(Math.max(tpMax, pico) + 1e-12); }
        double dc() { return n == 0 ? 0 : Math.max(Math.abs(dcL), Math.abs(dcR)) / n; }
        double secs() { return n / (double) SR; }
    }

    /** Dónde manda cada canción y dónde está cada paso (segundos del remix; paso i: el que lleva a la canción i). */
    static final class Tramos {
        final int n; final double[] manda, acaba, pasoA, pasoZ; final double total;
        /**
         * 9.0 beta 4 · De qué canción es cada trozo, y lo que ese trozo suena más fuerte o más flojo ya en ella (dB sobre sus partes
         * fuertes; null: no se sabe). Sin [de], cada trozo se iguala por su cuenta y se comprime como hasta ahora.
         */
        int[] de; double[] suyo;
        Tramos(double[] manda, double[] acaba, double[] pasoA, double[] pasoZ, double total) {
            n = manda.length; this.manda = manda; this.acaba = acaba; this.pasoA = pasoA; this.pasoZ = pasoZ; this.total = total;
        }
    }

    /** Una curva de dB a lo largo del tiempo (puntos unidos por rectas; antes del primero y después del último, igual). */
    static final class Curva {
        double[] t = new double[0], v = new double[0]; int k; private int cur;
        void add(double tt, double vv) {
            if (k > 0 && tt < t[k - 1]) tt = t[k - 1];
            if (k == t.length) { t = Arrays.copyOf(t, Math.max(8, k * 2)); v = Arrays.copyOf(v, Math.max(8, k * 2)); }
            t[k] = tt; v[k] = vv; k++;
        }
        double at(double s) {
            if (k == 0) return 0;
            if (s <= t[0]) return v[0];
            if (s >= t[k - 1]) return v[k - 1];
            if (cur >= k - 1 || t[cur] > s) cur = 0;
            while (cur < k - 2 && t[cur + 1] <= s) cur++;
            double a = t[cur], b = t[cur + 1];
            return b - a < 1e-9 ? v[cur + 1] : v[cur] + (v[cur + 1] - v[cur]) * (s - a) / (b - a);
        }
        boolean vacia() { for (int i = 0; i < k; i++) if (Math.abs(v[i]) > 1e-6) return false; return true; }
    }

    // ======================================================================================== 2 · decidir
    /** Lo que Nova decide tras escucharlo entero (y lo que ha visto, para contarlo). */
    static final class Ajuste {
        double obj = -14, techo = -1, gain, menos;     // dB (menos: lo que ha bajado el objetivo para no distorsionar)
        final Curva ride = new Curva(), paso = new Curva(), bajo = new Curva();
        double bajoFijo, agudos, ancho = 1;
        final double[] thr = new double[3];            // el umbral de cada banda (dB de potencia, sin gain)
        double[] lv = new double[0], s0 = new double[0], s1 = new double[0], rb = new double[0], suyo;
        double graves, corr = 1, corrGraves = 1, dc, picoAntes, lufsAntes; long satura;
        final List<String> corr0 = new ArrayList<>();  // las correcciones, en JSON
        // (lo que hizo el limitador en la última vuelta)
        double grMax, gr3; int vueltas;
        void nota(String json) { corr0.add(json); }
    }

    static double mediana(double[] v) {
        double[] w = new double[v.length]; int k = 0;
        for (double x : v) if (!Double.isNaN(x)) w[k++] = x;
        if (k == 0) return Double.NaN;
        Arrays.sort(w, 0, k);
        return k % 2 == 1 ? w[k / 2] : (w[k / 2 - 1] + w[k / 2]) / 2;
    }
    static double clamp(double v, double a, double b) { return v < a ? a : v > b ? b : v; }
    static String r2(double v) { return String.format(Locale.US, "%.2f", v); }

    /** Lo que hay que corregir y con cuánto volumen sale, a partir de lo que se midió del crudo. */
    static Ajuste decide(Mide m, Tramos t, double obj, double techo) {
        Ajuste a = new Ajuste();
        a.obj = obj; a.techo = techo;
        int n = t.n;
        a.lufsAntes = m.lufs(); a.picoAntes = m.picoDb(); a.satura = m.overs; a.dc = m.dc();
        // 1 · el volumen de cada canción cuando suena sola (si casi no suena sola, mientras manda)
        double[] lv = new double[n], s0 = new double[n], s1 = new double[n], rb = new double[n];
        for (int i = 0; i < n; i++) {
            double x0 = i == 0 ? Math.max(0, t.manda[0]) : Math.max(t.manda[i], t.pasoZ[i]);
            double x1 = i == n - 1 ? t.acaba[i] : Math.min(t.acaba[i], t.pasoA[i + 1]);
            if (x1 - x0 < 4) { x0 = t.manda[i] + 1; x1 = t.acaba[i] - 1; }
            s0[i] = x0; s1[i] = x1;
            double v = x1 - x0 >= 4 ? m.lufs(m.at(x0), m.at(x1)) : Double.NaN;
            lv[i] = v < -60 ? Double.NaN : v;
            rb[i] = x1 - x0 >= 4 ? m.banda(0, m.at(x0), m.at(x1)) : Double.NaN;
        }
        // (los tramos en orden y sin pisarse)
        for (int i = 1; i < n; i++) if (s0[i] < s1[i - 1]) { double c = (s0[i] + s1[i - 1]) / 2; s0[i] = c; s1[i - 1] = c; }
        a.lv = lv; a.s0 = s0; a.s1 = s1; a.rb = rb; a.suyo = t.suyo;
        // (9.0 beta 4 · con varios trozos de una canción se iguala canción a canción, y sin contar lo que cada trozo sube o baja ya en
        // ella: trozo a trozo, al estribillo se le quitaba justo lo que hace que suba)
        double[] nv = t.de == null ? lv : porCancion(lv, s0, s1, t);
        double[] una = nv.clone();
        if (t.de != null) for (int i = 0; i < n; i++) if (t.de[i] != i) una[i] = Double.NaN;
        double ref = mediana(una);
        double[] cr = new double[n];
        for (int i = 0; i < n; i++) {
            if (Double.isNaN(nv[i]) || Double.isNaN(ref)) continue;
            double d = nv[i] - ref;
            if (Math.abs(d) > 1.5) {
                cr[i] = clamp(-0.75 * d, -6, 6);
                a.nota("{\"t\":\"igualar\",\"i\":" + i + ",\"db\":" + r2(cr[i]) + ",\"antes\":" + r2(d) + "}");
            }
        }
        // (la curva: cada una a su volumen mientras suena sola; en los pasos, de una a otra; en un corte, en 20 ms)
        for (int i = 0; i < n; i++) {
            double x0 = s0[i], x1 = s1[i];
            if (i > 0 && x0 - s1[i - 1] < 0.02) x0 = Math.min(x1, s1[i - 1] + 0.02);
            a.ride.add(x0, cr[i]); a.ride.add(x1, cr[i]);
        }
        // 2 · los pasos que se amontonan (las dos a la vez suenan bastante más fuerte que cada una)
        for (int i = 1; i < n; i++) {
            double wa = t.pasoA[i], wz = t.pasoZ[i];
            if (wz - wa < 3) continue;
            double lw = m.lufs(m.at(wa), m.at(wz));
            if (lw < -60) continue;
            lw += a.ride.at((wa + wz) / 2);
            double ex = Double.NEGATIVE_INFINITY;
            if (!Double.isNaN(lv[i - 1])) ex = lv[i - 1] + cr[i - 1];
            if (!Double.isNaN(lv[i])) ex = Math.max(ex, lv[i] + cr[i]);
            if (Double.isInfinite(ex)) continue;
            if (lw > ex + 2.5) {
                double fix = -Math.min(4, lw - ex - 1), q = (wz - wa) * 0.25;
                a.paso.add(wa, 0); a.paso.add(wa + q, fix); a.paso.add(wz - q, fix); a.paso.add(wz, 0);
                a.nota("{\"t\":\"paso\",\"i\":" + i + ",\"db\":" + r2(fix) + "}");
            }
        }
        // 3 · los graves: los de sobra donde se juntan dos bajos (en los pasos, frente a lo que tiene cada canción), y si
        // todo el remix va muy cargado de graves
        a.graves = m.banda(0, 0, m.ne);
        if (a.graves > 9) { a.bajoFijo = -Math.min(3, (a.graves - 9) / 2); a.nota("{\"t\":\"graves\",\"i\":-1,\"db\":" + r2(a.bajoFijo) + "}"); }
        for (int i = 1; i < n; i++) {
            double wa = t.pasoA[i], wz = t.pasoZ[i];
            if (wz - wa < 2) continue;
            double base = Double.NEGATIVE_INFINITY;
            if (!Double.isNaN(rb[i - 1])) base = rb[i - 1];
            if (!Double.isNaN(rb[i])) base = Math.max(base, rb[i]);
            if (Double.isInfinite(base)) continue;
            // (ventanas de 1 s cada 0,5 s: las que tienen 3 dB más de graves que la más grave de las dos; si son al menos 3
            // seguidas, 2 s, ahí se bajan los graves)
            int nw = (int) Math.floor((wz - wa - 1) / 0.5) + 1;
            double[] ex = new double[Math.max(0, nw)];
            for (int k = 0; k < nw; k++) {
                double s = wa + 0.5 * k;
                ex[k] = m.lufs(m.at(s), m.at(s + 1)) > -50 ? m.banda(0, m.at(s), m.at(s + 1)) - base : 0;
            }
            double cut = 0;
            for (int k = 0; k < nw; ) {
                if (ex[k] <= 3) { k++; continue; }
                int k1 = k; double peor = 0;
                while (k1 < nw && ex[k1] > 3) { peor = Math.max(peor, ex[k1]); k1++; }
                if (k1 - k >= 3) {
                    double x0 = wa + 0.5 * k, x1 = wa + 0.5 * (k1 - 1) + 1, c = -Math.min(6, peor - 1.5);
                    a.bajo.add(Math.max(0, x0 - 0.5), 0); a.bajo.add(x0, c); a.bajo.add(x1, c); a.bajo.add(x1 + 0.5, 0);
                    cut = Math.min(cut, c);
                }
                k = k1;
            }
            if (cut < 0) a.nota("{\"t\":\"graves\",\"i\":" + i + ",\"db\":" + r2(cut) + "}");
        }
        // 4 · la fase: los graves siempre van al centro (en mono); si el estéreo se anula en mono, se cierra
        a.corr = m.corr(false, 0, m.ne); a.corrGraves = m.corr(true, 0, m.ne);
        if (a.corrGraves < 0.8) a.nota("{\"t\":\"mono\",\"corr\":" + r2(a.corrGraves) + "}");
        if (a.corr < 0) a.ancho = 0.5; else if (a.corr < 0.15) a.ancho = 0.75;
        if (a.ancho < 1) a.nota("{\"t\":\"ancho\",\"v\":" + r2(a.ancho) + ",\"corr\":" + r2(a.corr) + "}");
        // 5 · la continua (la limpieza de subgraves la quita siempre)
        if (a.dc > 0.003) a.nota("{\"t\":\"continua\",\"v\":" + r2(a.dc * 100) + "}");
        // 6 · los umbrales de la compresión por bandas: solo el 10 % más fuerte de cada banda se comprime (un poco)
        // (9.0 beta 4 · y desde 4 dB más arriba: las canciones ya vienen comprimidas, y otra vez encima no subía ni el estribillo)
        final double h = t.de != null ? 4 : 0;
        a.thr[0] = m.pct(0, 0.9) + a.bajoFijo + 2 + h;
        a.thr[1] = m.pct(1, 0.9) + 2 + h;
        a.thr[2] = m.pct(2, 0.9) + a.agudos + 3 + h;
        // 7 · el volumen final: lo que falta para el objetivo, contando lo que cambia la curva de volumen
        double se = 0, sw = 0, ref2 = m.lufs();
        for (int j = 0; j < m.ne; j++) if (m.fuerte(j, ref2)) {
            double s = (j + 0.5) / 10.0, g = a.ride.at(s) + a.paso.at(s);
            se += m.e[j]; sw += m.e[j] * Math.pow(10, g / 10);
        }
        double dRide = se > 0 ? 10 * Math.log10(sw / se) : 0;
        a.gain = obj - (a.lufsAntes + dRide);
        return a;
    }

    /** El volumen de la canción de cada trozo: el de todos sus trozos juntos, sin lo que cada uno sube o baja ya en ella. */
    private static double[] porCancion(double[] lv, double[] s0, double[] s1, Tramos t) {
        double[] o = new double[lv.length];
        for (int i = 0; i < o.length; i++) {
            double s = 0, w = 0;
            for (int j = 0; j < o.length; j++) {
                if (t.de[j] != t.de[i] || Double.isNaN(lv[j])) continue;
                double q = Math.max(1, s1[j] - s0[j]);
                s += q * Math.pow(10, (lv[j] - (t.suyo == null ? 0 : t.suyo[j])) / 10); w += q;
            }
            o[i] = w > 0 ? 10 * Math.log10(s / w) : Double.NaN;
        }
        return o;
    }

    /** Un ajuste sencillo (si algo falla al decidir): solo el volumen final y el techo. */
    static Ajuste simple(Mide m, double obj, double techo) {
        Ajuste a = new Ajuste();
        a.obj = obj; a.techo = techo; a.lufsAntes = m.lufs(); a.picoAntes = m.picoDb(); a.satura = m.overs;
        a.gain = obj - a.lufsAntes;
        a.thr[0] = a.thr[1] = a.thr[2] = 99;
        return a;
    }

    // ======================================================================================== 3 · la cadena
    /** Un compresor suave (2:1, rodilla de 6 dB) para una banda, con los dos canales a la vez. */
    static final class Comp {
        final double at, re; double env, gDb, gPrev = 1, gNext = 1, grMax;
        Comp(double atk, double rel) { at = 1 - Math.exp(-1 / (atk * SR)); re = 1 - Math.exp(-1 / (rel * SR)); }
        void det(double p) { env += (p > env ? at : re) * (p - env); }
        /** El nuevo objetivo de ganancia (cada 16 muestras). */
        void gana(double thrDb) {
            double lv = 10 * Math.log10(env + 1e-20), over = lv - thrDb, gr;
            final double W = 6, R = 2;
            if (over <= -W / 2) gr = 0;
            else if (over < W / 2) gr = (1 / R - 1) * (over + W / 2) * (over + W / 2) / (2 * W);
            else gr = (1 / R - 1) * over;
            gPrev = gNext; gNext = Math.pow(10, gr / 20);
            if (-gr > grMax) grMax = -gr;
        }
    }

    /**
     * El limitador del final: mira el pico real (Tp) 3 ms por delante, y la ganancia baja poco a poco antes del pico (sin
     * pasarse nunca del techo) y vuelve en 100 ms. Así nada pasa de -1 dBTP.
     */
    static final class Techo {
        final int L, W, D;
        final double c, rel;
        final Tp tl = new Tp(), tr = new Tp();
        final double[] dl, dr; int wp;
        final double[] qv; final long[] qi; int qh, qt;
        final double[] box; double boxSum; int bi;
        long k; double g = 1, outL, outR;
        long n3, n6, nOn; double grMax;
        Techo(double ceilDb, double lookSec, double relSec) {
            c = Math.pow(10, ceilDb / 20);
            L = Math.max(4, (int) Math.round(lookSec * SR)); W = L + 2; D = Tp.D;
            rel = 1 - Math.exp(-1 / (relSec * SR));
            dl = new double[L + D + 1]; dr = new double[L + D + 1];
            qv = new double[W + 1]; qi = new long[W + 1];
            box = new double[L + 1]; Arrays.fill(box, 1); boxSum = L + 1;
        }
        int delay() { return L + D; }
        void push(double l, double r) {
            // la muestra que acaba de entrar, al retraso; y lo que pide la que ya se ve entera (n - D)
            dl[wp] = l; dr[wp] = r;
            double p = Math.max(tl.push(l, c * 0.35), tr.push(r, c * 0.35));
            double need = p > c ? c / p : 1;
            // el mínimo de lo que piden las últimas W
            while (qt > qh && qv[(qt - 1) % qv.length] >= need) qt--;
            qv[qt % qv.length] = need; qi[qt % qv.length] = k; qt++;
            while (qi[qh % qv.length] <= k - W) qh++;
            double mn = qv[qh % qv.length];
            // la media de los últimos L + 1 mínimos (así baja poco a poco y llega a tiempo)
            boxSum += mn - box[bi]; box[bi] = mn; bi = (bi + 1) % box.length;
            double av = Math.min(1, boxSum / box.length);
            if (av < g) g = av; else g += (av - g) * rel;
            int rp = (wp + 1) % dl.length;   // (la más antigua: entró hace L + D)
            outL = dl[rp] * g; outR = dr[rp] * g;
            wp = rp; k++;
            if (k > L + D) {
                nOn++;
                if (g < 0.7079) n3++;
                if (g < 0.5012) n6++;
                double gr = -20 * Math.log10(g);
                if (gr > grMax) grMax = gr;
            }
            if (k % 65536 == 0) { double s = 0; for (double v : box) s += v; boxSum = s; }
        }
    }

    /** La cadena de mastering, en su sitio (estéreo intercalado). Lo que sale va delay() tramas por detrás. */
    static final class Cadena {
        final Ajuste a;
        final Bq subL = new Bq(hp(20, Q)), subR = new Bq(hp(20, Q));
        final Split spL = new Split(), spR = new Split();
        final Comp[] cb = { new Comp(0.030, 0.25), new Comp(0.020, 0.20), new Comp(0.015, 0.15) };
        final Techo lim;
        long t; double dn = 1e-15;
        final boolean bajoCurva;
        Cadena(Ajuste a) {
            this.a = a;
            lim = new Techo(a.techo - 0.3, 0.003, 0.10);
            bajoCurva = !a.bajo.vacia();
        }
        int delay() { return lim.delay(); }
        void run(float[] buf, int n) {
            final double gIn = Math.pow(10, a.gain / 20), gHi = Math.pow(10, a.agudos / 20), w = a.ancho;
            final double th0 = a.thr[0] + a.gain, th1 = a.thr[1] + a.gain, th2 = a.thr[2] + a.gain;
            for (int i0 = 0; i0 < n; i0 += 16) {
                int i1 = Math.min(n, i0 + 16), len = i1 - i0;
                double s0 = t / (double) SR, s1 = (t + len) / (double) SR;
                double r0 = Math.pow(10, (a.ride.at(s0) + a.paso.at(s0)) / 20), r1 = Math.pow(10, (a.ride.at(s1) + a.paso.at(s1)) / 20);
                double b0 = Math.pow(10, (a.bajoFijo + (bajoCurva ? a.bajo.at(s0) : 0)) / 20), b1 = Math.pow(10, (a.bajoFijo + (bajoCurva ? a.bajo.at(s1) : 0)) / 20);
                cb[0].gana(th0); cb[1].gana(th1); cb[2].gana(th2);
                for (int i = i0; i < i1; i++) {
                    double u = (i - i0 + 1) / (double) len;
                    double rg = r0 + (r1 - r0) * u, bg = b0 + (b1 - b0) * u;
                    dn = -dn;
                    double l = subL.run(buf[2 * i] * rg + dn), r = subR.run(buf[2 * i + 1] * rg + dn);
                    spL.run(l); spR.run(r);
                    // graves al centro (y su volumen) · el ancho de lo demás · los agudos
                    double lo = (spL.lo + spR.lo) * 0.5 * bg * gIn;
                    double mm = (spL.mi + spR.mi) * 0.5, ms = (spL.mi - spR.mi) * 0.5 * w;
                    double hm = (spL.hi + spR.hi) * 0.5, hs = (spL.hi - spR.hi) * 0.5 * w;
                    double miL = (mm + ms) * gIn, miR = (mm - ms) * gIn, hiL = (hm + hs) * gHi * gIn, hiR = (hm - hs) * gHi * gIn;
                    // compresión por bandas
                    cb[0].det(lo * lo); cb[1].det(Math.max(miL * miL, miR * miR)); cb[2].det(Math.max(hiL * hiL, hiR * hiR));
                    double c0 = cb[0].gPrev + (cb[0].gNext - cb[0].gPrev) * u, c1 = cb[1].gPrev + (cb[1].gNext - cb[1].gPrev) * u, c2 = cb[2].gPrev + (cb[2].gNext - cb[2].gPrev) * u;
                    double oL = lo * c0 + miL * c1 + hiL * c2, oR = lo * c0 + miR * c1 + hiR * c2;
                    lim.push(oL, oR);
                    buf[2 * i] = (float) lim.outL; buf[2 * i + 1] = (float) lim.outR;
                }
                t += len;
            }
        }
    }

    // ======================================================================================== el crudo (archivo temporal)
    /** Cuantiza a 16 bits con un ruido triangular de ±1 bit (dither), siempre el mismo. */
    static final class Q16 {
        long s = 0x9E3779B97F4A7C15L; long clip;
        private double rnd() { s ^= s << 13; s ^= s >>> 7; s ^= s << 17; return (s >>> 11) * (1.0 / (1L << 53)); }
        short q(double v) {
            double x = v * 32767.0 + (rnd() - rnd());
            long r = Math.round(x);
            if (r > 32767) { r = 32767; clip++; } else if (r < -32768) { r = -32768; clip++; }
            return (short) r;
        }
    }

    static final class Escritor implements Closeable {
        final FileChannel ch; final RandomAccessFile raf; final ByteBuffer bb = ByteBuffer.allocateDirect(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
        final Q16 q = new Q16(); long frames;
        Escritor(File f) throws IOException { raf = new RandomAccessFile(f, "rw"); raf.setLength(0); ch = raf.getChannel(); }
        void write(float[] buf, int n) throws IOException {
            for (int i = 0; i < 2 * n; i++) {
                if (bb.remaining() < 2) { bb.flip(); while (bb.hasRemaining()) ch.write(bb); bb.clear(); }
                bb.putShort(q.q(buf[i] * CRUDO));
            }
            frames += n;
        }
        long clip() { return q.clip; }
        @Override public void close() throws IOException { bb.flip(); while (bb.hasRemaining()) ch.write(bb); bb.clear(); ch.close(); raf.close(); }
    }

    static final class Lector implements Closeable {
        final FileChannel ch; final RandomAccessFile raf; final ByteBuffer bb = ByteBuffer.allocateDirect(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
        final long total; long done;
        Lector(File f) throws IOException { raf = new RandomAccessFile(f, "r"); ch = raf.getChannel(); total = raf.length() / 4; bb.flip(); }
        int read(float[] out, int max) throws IOException {
            if (done >= total) return -1;
            int n = (int) Math.min(max, total - done);
            final float k = 1f / (32767f * CRUDO);
            for (int i = 0; i < 2 * n; i++) {
                if (bb.remaining() < 2) { bb.compact(); while (bb.position() < 2 && ch.read(bb) > 0) { } bb.flip(); if (bb.remaining() < 2) { n = i / 2; break; } }
                out[i] = bb.getShort() * k;
            }
            done += n;
            return n;
        }
        @Override public void close() throws IOException { ch.close(); raf.close(); }
    }

    /** Toca el crudo con la cadena (y lo mide en m, si no es null): read() da el remix ya masterizado; -1 al acabar. */
    static final class Toca implements Fuente, Closeable {
        final Lector in; final Cadena c; final Mide m;
        int skip; long left;
        Toca(File crudo, Ajuste a, Mide m) throws IOException { in = new Lector(crudo); c = new Cadena(a); this.m = m; skip = c.delay(); left = in.total; }
        @Override public int read(float[] out, int max) throws IOException {
            if (left <= 0) return -1;
            int n = in.read(out, max);
            if (n < 0) { n = Math.min(max, c.delay()); Arrays.fill(out, 0, 2 * n, 0f); }   // (la cola del limitador)
            c.run(out, n);
            int s = Math.min(skip, n);
            if (s > 0) { System.arraycopy(out, 2 * s, out, 0, 2 * (n - s)); skip -= s; }
            int k = (int) Math.min(n - s, left);
            left -= k;
            if (m != null) m.push(out, k);
            return k;
        }
        double progress() { return in.total == 0 ? 1 : 1 - left / (double) in.total; }
        Techo lim() { return c.lim; }
        @Override public void close() throws IOException { in.close(); }
    }

    /**
     * Mide cómo sale con el ajuste y, si no llega al volumen (±0,4 LU) o el limitador aprieta de más, lo corrige (y si el
     * arreglo es grande, vuelve a medir: como mucho tres vueltas). Devuelve la última medida.
     */
    static Mide ajusta(File crudo, Ajuste a, Para stop, Avance av) throws Exception {
        Mide m = null;
        float[] buf = new float[4096 * 2];
        for (int it = 0; it < 3; it++) {
            m = new Mide(false);
            Techo lim;
            try (Toca tc = new Toca(crudo, a, m)) {
                long k = 0;
                while (tc.read(buf, 4096) >= 0) { if (stop != null && stop.para()) throw new InterruptedException(); if (av != null && (++k & 63) == 0) av.va((it + tc.progress()) / 3); }
                lim = tc.lim();
            }
            a.vueltas = it + 1;
            a.grMax = lim.grMax; a.gr3 = lim.nOn == 0 ? 0 : lim.n3 / (double) lim.nOn;
            double L = m.lufs();
            double d = (a.obj - a.menos) - L;
            // (si el limitador aprieta más de 3 dB más del 10 % del rato, o más de 9 dB alguna vez, sale más bajo: así no distorsiona)
            if ((a.gr3 > 0.10 || a.grMax > 9) && a.menos < 3 && it < 2) {
                double dd = a.gr3 > 0.25 || a.grMax > 12 ? 2 : 1;
                a.menos += dd; a.gain += clamp(d - dd, -12, 12);
                continue;
            }
            if (Math.abs(d) <= 0.4 || it == 2) break;
            a.gain += clamp(d, -12, 12);
            // (hasta el limitador todo sube y baja con la ganancia: si el arreglo es pequeño, ya no hace falta otra vuelta)
            if (Math.abs(d) <= 1.5) break;
        }
        if (a.menos > 0) a.nota("{\"t\":\"menos\",\"db\":" + r2(a.menos) + "}");
        if (av != null) av.va(1);
        return m;
    }

    // ======================================================================================== 4 · la revisión, en JSON
    /**
     * Lo que ha visto y lo que ha hecho: el volumen y los picos de lo que sale, cómo estaba antes, el volumen de cada
     * canción antes y después, los saltos que quedan, los graves, la fase, lo que ha trabajado el limitador y cada
     * corrección. partitura: lo que se revisó del ritmo y del tono antes de tocarlo (JSON de NovaRemix, o null).
     */
    static String informe(Ajuste a, Mide d, String partitura) {
        StringBuilder b = new StringBuilder();
        double L = d.lufs();
        int n = a.lv.length;
        double[] lv2 = new double[n];
        for (int i = 0; i < n; i++) {
            double v = a.s1[i] - a.s0[i] >= 4 ? d.lufs(d.at(a.s0[i]), d.at(a.s1[i])) : Double.NaN;
            lv2[i] = v < -60 ? Double.NaN : v;
        }
        b.append("{\"lufs\":").append(r2(L)).append(",\"pico\":").append(r2(d.picoDb())).append(",\"tp\":").append(r2(d.tpDb()))
            .append(",\"obj\":").append(r2(a.obj)).append(",\"techo\":").append(r2(a.techo)).append(",\"menos\":").append(r2(a.menos))
            .append(",\"satura\":").append(d.overs).append(",\"aplasta\":").append(r2(a.gr3 * d.secs()))
            .append(",\"antes\":{\"lufs\":").append(r2(a.lufsAntes)).append(",\"pico\":").append(r2(a.picoAntes)).append(",\"satura\":").append(a.satura).append(",\"pistas\":").append(arr(a.lv)).append('}')
            .append(",\"pistas\":").append(arr(lv2));
        b.append(",\"saltosAntes\":").append(saltos(a.lv, a.suyo)).append(",\"saltos\":").append(saltos(lv2, a.suyo));
        b.append(",\"graves\":{\"antes\":").append(r2(a.graves)).append(",\"despues\":").append(r2(d.banda(0, 0, d.ne))).append(",\"fijo\":").append(r2(a.bajoFijo)).append('}');
        b.append(",\"fase\":{\"corr\":").append(r2(a.corr)).append(",\"corrGraves\":").append(r2(a.corrGraves)).append(",\"despues\":").append(r2(d.corr(false, 0, d.ne)))
            .append(",\"graves\":").append(r2(d.corr(true, 0, d.ne))).append(",\"ancho\":").append(r2(a.ancho)).append('}');
        b.append(",\"limitador\":{\"max\":").append(r2(a.grMax)).append(",\"parte3\":").append(r2(a.gr3)).append('}');
        b.append(",\"gain\":").append(r2(a.gain)).append(",\"vueltas\":").append(a.vueltas);
        b.append(",\"correcciones\":[");
        for (int i = 0; i < a.corr0.size(); i++) { if (i > 0) b.append(','); b.append(a.corr0.get(i)); }
        b.append(']');
        if (partitura != null && !partitura.isEmpty()) b.append(",\"partitura\":").append(partitura);
        boolean quedan = !"[]".equals(saltos(lv2, a.suyo));
        int nc = 0;
        for (String c : a.corr0) if (!c.contains("\"mono\"")) nc++;
        b.append(",\"nota\":\"").append(quedan ? "saltos" : nc > 0 ? "corregido" : "bien").append("\"}");
        return b.toString();
    }
    private static String arr(double[] v) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) { if (i > 0) b.append(','); b.append(Double.isNaN(v[i]) ? "null" : r2(v[i])); }
        return b.append(']').toString();
    }
    /** Los saltos de más de 3,5 dB de una canción a la siguiente (sin contar los suyos: lo que sube del trozo de una estrofa al de un estribillo). */
    static String saltos(double[] lv, double[] suyo) {
        StringBuilder b = new StringBuilder("[");
        int k = 0;
        for (int i = 1; i < lv.length; i++) {
            if (Double.isNaN(lv[i]) || Double.isNaN(lv[i - 1])) continue;
            double d = lv[i] - lv[i - 1] - (suyo == null ? 0 : suyo[i] - suyo[i - 1]);
            if (Math.abs(d) <= 3.5) continue;
            if (k++ > 0) b.append(',');
            b.append("{\"a\":").append(i).append(",\"db\":").append(r2(d)).append('}');
        }
        return b.append(']').toString();
    }

    // ======================================================================================== 5 · WAV y FLAC
    interface Salida extends Closeable { void write(float[] buf, int n) throws IOException; }

    /** WAV de 16 bits (estéreo, 44,1 kHz). */
    static final class Wav implements Salida {
        final RandomAccessFile raf; final FileChannel ch; final ByteBuffer bb = ByteBuffer.allocateDirect(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
        final Q16 q = new Q16(); long frames;
        Wav(File f) throws IOException {
            raf = new RandomAccessFile(f, "rw"); raf.setLength(0); ch = raf.getChannel();
            ByteBuffer h = cabecera(0); while (h.hasRemaining()) ch.write(h);
        }
        static ByteBuffer cabecera(long frames) {
            ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
            long data = frames * 4;
            h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt((int) Math.min(0xFFFFFFFFL, 36 + data)).put("WAVE".getBytes(StandardCharsets.US_ASCII));
            h.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 2).putInt(SR).putInt(SR * 4).putShort((short) 4).putShort((short) 16);
            h.put("data".getBytes(StandardCharsets.US_ASCII)).putInt((int) Math.min(0xFFFFFFFFL, data));
            h.flip();
            return h;
        }
        @Override public void write(float[] buf, int n) throws IOException {
            for (int i = 0; i < 2 * n; i++) {
                if (bb.remaining() < 2) { bb.flip(); while (bb.hasRemaining()) ch.write(bb); bb.clear(); }
                bb.putShort(q.q(buf[i]));
            }
            frames += n;
        }
        @Override public void close() throws IOException {
            bb.flip(); while (bb.hasRemaining()) ch.write(bb);
            ByteBuffer h = cabecera(frames); ch.position(0); while (h.hasRemaining()) ch.write(h);
            ch.close(); raf.close();
        }
    }

    /**
     * FLAC de 16 bits (estéreo, 44,1 kHz), sin pérdida: bloques de 4096, cada canal con el mejor predictor fijo (de orden
     * 0 a 4) y su resto en código de Rice por particiones; de los dos canales, la mejor pareja (izquierdo y derecho,
     * centro y lados…). Lleva título y artista, y la huella MD5 del sonido.
     */
    static final class Flac implements Salida {
        static final int BS = 4096;
        final RandomAccessFile raf; final Q16 q = new Q16();
        final int[] L = new int[BS], R = new int[BS]; int nb;
        final MessageDigest md5;
        long frames, frameNo; int minF = Integer.MAX_VALUE, maxF;
        final long infoAt;
        final Bits bw = new Bits();
        final byte[] le = new byte[BS * 4];

        Flac(File f, String title, String artist) throws IOException {
            raf = new RandomAccessFile(f, "rw"); raf.setLength(0);
            try { md5 = MessageDigest.getInstance("MD5"); } catch (Exception e) { throw new IOException(e); }
            raf.write("fLaC".getBytes(StandardCharsets.US_ASCII));
            // STREAMINFO (se completa al cerrar)
            raf.write(new byte[] { 0, 0, 0, 34 });
            infoAt = raf.getFilePointer();
            raf.write(streamInfo(0, 0, 0, new byte[16]));
            // VORBIS_COMMENT (el último)
            byte[] vc = vorbis(title, artist);
            raf.write(new byte[] { (byte) 0x84, (byte) (vc.length >> 16), (byte) (vc.length >> 8), (byte) vc.length });
            raf.write(vc);
        }
        static byte[] streamInfo(int minF, int maxF, long total, byte[] md5) {
            Bits b = new Bits();
            b.put(BS, 16); b.put(BS, 16); b.put(minF, 24); b.put(maxF, 24);
            b.put(SR, 20); b.put(1, 3); b.put(15, 5);
            b.put((int) (total >>> 32) & 0xF, 4); b.put((int) total, 32);
            for (byte x : md5) b.put(x & 0xFF, 8);
            return b.bytes();
        }
        static byte[] vorbis(String title, String artist) {
            List<byte[]> l = new ArrayList<>();
            if (title != null && !title.isEmpty()) l.add(("TITLE=" + title).getBytes(StandardCharsets.UTF_8));
            if (artist != null && !artist.isEmpty()) l.add(("ARTIST=" + artist).getBytes(StandardCharsets.UTF_8));
            l.add("ENCODER=Orbita".getBytes(StandardCharsets.UTF_8));
            byte[] ven = "Orbita".getBytes(StandardCharsets.UTF_8);
            int len = 4 + ven.length + 4; for (byte[] x : l) len += 4 + x.length;
            ByteBuffer bb = ByteBuffer.allocate(len).order(ByteOrder.LITTLE_ENDIAN);
            bb.putInt(ven.length).put(ven).putInt(l.size());
            for (byte[] x : l) bb.putInt(x.length).put(x);
            return bb.array();
        }
        @Override public void write(float[] buf, int n) throws IOException {
            for (int i = 0; i < n; i++) {
                L[nb] = q.q(buf[2 * i]); R[nb] = q.q(buf[2 * i + 1]);
                if (++nb == BS) frame();
            }
        }
        private void frame() throws IOException {
            int n = nb;
            if (n == 0) return;
            for (int i = 0, j = 0; i < n; i++) { le[j++] = (byte) L[i]; le[j++] = (byte) (L[i] >> 8); le[j++] = (byte) R[i]; le[j++] = (byte) (R[i] >> 8); }
            md5.update(le, 0, n * 4);
            // la mejor pareja de canales
            int[] M = new int[n], S = new int[n];
            for (int i = 0; i < n; i++) { M[i] = (L[i] + R[i]) >> 1; S[i] = L[i] - R[i]; }
            long cl = cost(L, n, 16), cr = cost(R, n, 16), cm = cost(M, n, 16), cs = cost(S, n, 17);
            int mode; long best = cl + cr; mode = 1;
            if (cl + cs < best) { best = cl + cs; mode = 8; }
            if (cr + cs < best) { best = cr + cs; mode = 9; }
            if (cm + cs < best) { mode = 10; }
            bw.reset();
            // cabecera
            bw.put(0xFFF8, 16);
            int bsCode = n == BS ? 12 : 7;
            bw.put(bsCode, 4); bw.put(9, 4);          // 4096 (o «al final», 16 bits) · 44,1 kHz
            bw.put(mode, 4); bw.put(4, 3); bw.put(0, 1);
            utf8(bw, frameNo);
            if (bsCode == 7) bw.put(n - 1, 16);
            bw.put(crc8(bw.buf, bw.len()), 8);
            switch (mode) {
                case 1: sub(L, n, 16); sub(R, n, 16); break;
                case 8: sub(L, n, 16); sub(S, n, 17); break;
                case 9: sub(S, n, 17); sub(R, n, 16); break;
                default: sub(M, n, 16); sub(S, n, 17); break;
            }
            bw.align();
            bw.put(crc16(bw.buf, bw.len()), 16);
            int len = bw.len();
            raf.write(bw.buf, 0, len);
            minF = Math.min(minF, len); maxF = Math.max(maxF, len);
            frames += n; frameNo++; nb = 0;
        }
        static void utf8(Bits b, long v) {
            if (v < 0x80) { b.put((int) v, 8); return; }
            int nbytes = v < 0x800 ? 2 : v < 0x10000 ? 3 : v < 0x200000 ? 4 : v < 0x4000000 ? 5 : 6;
            int first = (0xFF00 >> nbytes) & 0xFF;
            b.put(first | (int) (v >>> (6 * (nbytes - 1))), 8);
            for (int i = nbytes - 2; i >= 0; i--) b.put(0x80 | (int) ((v >>> (6 * i)) & 0x3F), 8);
        }
        // --- un canal: constante, el mejor predictor fijo o tal cual
        private final int[] res = new int[BS];
        private void sub(int[] x, int n, int bps) {
            boolean cons = true;
            for (int i = 1; i < n && cons; i++) if (x[i] != x[0]) cons = false;
            if (cons) { bw.put(0, 1); bw.put(0, 6); bw.put(0, 1); bw.put(x[0], bps); return; }
            int ord = bestOrder(x, n);
            int[] rice = new int[1 << 8];
            residual(x, n, ord, res);
            int po = bestPart(res, n, ord, rice);
            long bits = 8 + (long) ord * bps + 6 + partBits(res, n, ord, po, rice);
            if (bits >= 8 + (long) n * bps) {   // tal cual
                bw.put(0, 1); bw.put(1, 6); bw.put(0, 1);
                for (int i = 0; i < n; i++) bw.put(x[i], bps);
                return;
            }
            bw.put(0, 1); bw.put(8 | ord, 6); bw.put(0, 1);
            for (int i = 0; i < ord; i++) bw.put(x[i], bps);
            bw.put(0, 2); bw.put(po, 4);
            int parts = 1 << po, ps = n >> po;
            for (int p = 0, at = 0; p < parts; p++) {
                int a = p == 0 ? ord : 0, cnt = ps - a;
                int k = rice[p];
                bw.put(k, 4);
                for (int i = 0; i < cnt; i++) {
                    int r = res[at + i]; long u = r >= 0 ? 2L * r : -2L * r - 1;
                    long qq = u >>> k;
                    bw.unary((int) qq);
                    if (k > 0) bw.put((int) (u & ((1L << k) - 1)), k);
                }
                at += cnt;
            }
        }
        static void residual(int[] x, int n, int ord, int[] out) {
            int j = 0;
            for (int i = ord; i < n; i++) {
                int r;
                switch (ord) {
                    case 0: r = x[i]; break;
                    case 1: r = x[i] - x[i - 1]; break;
                    case 2: r = x[i] - 2 * x[i - 1] + x[i - 2]; break;
                    case 3: r = x[i] - 3 * x[i - 1] + 3 * x[i - 2] - x[i - 3]; break;
                    default: r = x[i] - 4 * x[i - 1] + 6 * x[i - 2] - 4 * x[i - 3] + x[i - 4]; break;
                }
                out[j++] = r;
            }
        }
        static int bestOrder(int[] x, int n) {
            long[] s = new long[5];
            for (int i = 4; i < n; i++) {
                long e0 = x[i], e1 = x[i] - x[i - 1], e2 = e1 - (x[i - 1] - x[i - 2]);
                long e3 = e2 - ((x[i - 1] - x[i - 2]) - (x[i - 2] - x[i - 3]));
                long e4 = e3 - (((x[i - 1] - x[i - 2]) - (x[i - 2] - x[i - 3])) - ((x[i - 2] - x[i - 3]) - (x[i - 3] - x[i - 4])));
                s[0] += Math.abs(e0); s[1] += Math.abs(e1); s[2] += Math.abs(e2); s[3] += Math.abs(e3); s[4] += Math.abs(e4);
            }
            int b = 0; for (int k = 1; k < 5; k++) if (s[k] < s[b]) b = k;
            return n <= 4 ? 0 : b;
        }
        /** Lo que ocuparía un canal (bits, aproximado) con su mejor predictor: para elegir la pareja de canales. */
        long cost(int[] x, int n, int bps) {
            int ord = bestOrder(x, n);
            int[] r = new int[n];
            residual(x, n, ord, r);
            int[] rice = new int[256];
            int po = bestPart(r, n, ord, rice);
            return (long) ord * bps + partBits(r, n, ord, po, rice);
        }
        static int riceK(long sum, int cnt) {
            if (cnt <= 0) return 0;
            long mean = sum / cnt;
            int k = 0; while (k < 14 && (1L << (k + 1)) <= mean) k++;
            return k;
        }
        static long riceBits(int[] r, int from, int cnt, int k) {
            long b = 0;
            for (int i = 0; i < cnt; i++) { int v = r[from + i]; long u = v >= 0 ? 2L * v : -2L * v - 1; b += (u >>> k) + 1 + k; }
            return b;
        }
        static int bestPart(int[] r, int n, int ord, int[] riceOut) {
            int bestPo = 0; long best = Long.MAX_VALUE; int[] k = new int[256];
            for (int po = 0; po <= 8; po++) {
                if ((n & ((1 << po) - 1)) != 0 || (n >> po) <= ord) break;
                int parts = 1 << po, ps = n >> po;
                long tot = 0;
                for (int p = 0, at = 0; p < parts; p++) {
                    int cnt = ps - (p == 0 ? ord : 0);
                    long sum = 0; for (int i = 0; i < cnt; i++) { int v = r[at + i]; sum += v >= 0 ? 2L * v : -2L * v - 1; }
                    int kk = riceK(sum, cnt);
                    long bb = riceBits(r, at, cnt, kk);
                    if (kk > 0) { long b2 = riceBits(r, at, cnt, kk - 1); if (b2 < bb) { bb = b2; kk--; } }
                    if (kk < 14) { long b3 = riceBits(r, at, cnt, kk + 1); if (b3 < bb) { bb = b3; kk++; } }
                    k[p] = kk; tot += 4 + bb;
                    at += cnt;
                }
                if (tot < best) { best = tot; bestPo = po; System.arraycopy(k, 0, riceOut, 0, parts); }
            }
            return bestPo;
        }
        static long partBits(int[] r, int n, int ord, int po, int[] rice) {
            int parts = 1 << po, ps = n >> po; long tot = 0;
            for (int p = 0, at = 0; p < parts; p++) { int cnt = ps - (p == 0 ? ord : 0); tot += 4 + riceBits(r, at, cnt, rice[p]); at += cnt; }
            return tot;
        }
        @Override public void close() throws IOException {
            frame();
            byte[] dig = md5.digest();
            raf.seek(infoAt);
            raf.write(streamInfo(frameNo == 0 ? 0 : minF, maxF, frames, dig));
            raf.close();
        }

        static int crc8(byte[] b, int n) {
            int c = 0;
            for (int i = 0; i < n; i++) { c ^= b[i] & 0xFF; for (int k = 0; k < 8; k++) c = (c & 0x80) != 0 ? ((c << 1) ^ 0x07) & 0xFF : (c << 1) & 0xFF; }
            return c;
        }
        static int crc16(byte[] b, int n) {
            int c = 0;
            for (int i = 0; i < n; i++) { c ^= (b[i] & 0xFF) << 8; for (int k = 0; k < 8; k++) c = (c & 0x8000) != 0 ? ((c << 1) ^ 0x8005) & 0xFFFF : (c << 1) & 0xFFFF; }
            return c;
        }
    }

    /** Escribe bits (del más alto al más bajo) en un byte[] que crece. */
    static final class Bits {
        byte[] buf = new byte[1 << 16]; int pos; long acc; int nacc;
        void reset() { pos = 0; acc = 0; nacc = 0; }
        void put(int v, int n) {
            if (n == 0) return;
            if (n > 32) throw new IllegalArgumentException();
            acc = (acc << n) | (v & ((1L << n) - 1)); nacc += n;
            while (nacc >= 8) { nacc -= 8; push((byte) (acc >>> nacc)); }
            acc &= (1L << nacc) - 1;
        }
        void unary(int q) { while (q >= 32) { put(0, 32); q -= 32; } put(1, q + 1); }
        private void push(byte b) { if (pos == buf.length) buf = Arrays.copyOf(buf, pos * 2); buf[pos++] = b; }
        void align() { if (nacc > 0) put(0, 8 - nacc); }
        int len() { return pos; }
        byte[] bytes() { align(); return Arrays.copyOf(buf, pos); }
    }

    /** Pasa una fuente entera a una salida (WAV o FLAC). */
    static void vuelca(Fuente f, Salida s, Para stop, Avance av, double total) throws Exception {
        float[] buf = new float[4096 * 2];
        long k = 0, done = 0; int n;
        while ((n = f.read(buf, 4096)) >= 0) {
            if (stop != null && stop.para()) throw new InterruptedException();
            s.write(buf, n); done += n;
            if (av != null && (++k & 31) == 0 && total > 0) av.va(Math.min(1, done / total));
        }
    }
}
