package __PACKAGE__;

import java.util.Arrays;

/**
 * 9.0 · Los efectos nuevos de Nova DJ Studio, los que hoy se oyen en todas partes y Órbita no tenía:
 *
 *  - Bombeo: lo de arriba se aparta con cada bombo y vuelve. Busca el bombo de verdad, y los graves no se tocan.
 *  - Alrededor: el sonido da vueltas alrededor de la cabeza (con cascos): a un oído le llega antes y más claro que al otro.
 *  - Congelar: la última nota o el último acorde se queda sonando, liso, y se apaga sobre lo que viene.
 *  - Medio tiempo: cada compás, su primera mitad al doble de largo; más grave, como una cinta, o en su tono.
 *  - Robot: la voz canta en la nota que se le dice (un vocoder de 20 bandas), y se sigue entendiendo.
 *  - Voz troceada: coge trozos de lo que se acaba de cantar y los toca con ritmo, y con melodía si se quiere.
 *  - Subida afinada: crece hasta el compás en que acaba su trozo y llega a él en la nota de la canción.
 *
 * Tres de ellos necesitan saber qué sonó antes: escuchan también mientras están apagados (Efecto.oye). Todos salen igual cada
 * vez. Nada de Android: se prueban en el ordenador (pruebas/mezcla/efectos.sh).
 */
final class NovaTrucos {
    static final int SR = NovaFx.SR;
    private NovaTrucos() { }
    /** El acorde de la canción en el segundo s del remix (0–11 mayor, 12–23 menor; −1, no se sabe): lo cantan el robot y la subida. */
    interface Acordes { int en(double s); }

    // ---------------------------------------------------------------------------------------- piezas
    /** Lo último que ha sonado, cada trama en su sitio del remix: así se lee «lo que sonó en el segundo tal». */
    static final class Cinta {
        final float[] l, r; final int mask; long desde, sig = Long.MIN_VALUE;   // lo guardado: [desde, sig)
        Cinta(int frames) { int n = Integer.highestOneBit(Math.max(256, frames)) << 1; l = new float[n]; r = new float[n]; mask = n - 1; }
        void pon(float[] b, int off, int n, long t0) {
            if (t0 != sig) desde = t0;   // (un salto en el tiempo: lo de antes no vale)
            for (int i = 0; i < n; i++) { int k = (int) (t0 + i) & mask, j = 2 * (off + i); l[k] = b[j]; r[k] = b[j + 1]; }
            sig = t0 + n; desde = Math.max(desde, sig - l.length);
        }
        boolean hay(long a) { return sig != Long.MIN_VALUE && a >= desde && a < sig; }
        double L(double x) { return cub(l, mask, x); }
        double R(double x) { return cub(r, mask, x); }
        double M(long k) { return 0.5 * (l[(int) k & mask] + r[(int) k & mask]); }
    }
    /** Entre muestras, con las cuatro de al lado (Hermite): sin apagar los agudos como la línea recta. */
    static double cub(float[] x, int mask, double pos) {
        double fl = Math.floor(pos), f = pos - fl; int k = (int) (long) fl;
        double a = x[(k - 1) & mask], b = x[k & mask], c = x[(k + 1) & mask], d = x[(k + 2) & mask];
        return b + 0.5 * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a)));
    }
    /** Transformada rápida (n, potencia de dos), en su sitio. */
    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double an = -2 * Math.PI / len, wr = Math.cos(an), wi = Math.sin(an);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = i, h = len / 2; k < i + h; k++) {
                    double ur = re[k], ui = im[k], vr = re[k + h] * cr - im[k + h] * ci, vi = re[k + h] * ci + im[k + h] * cr;
                    re[k] = ur + vr; im[k] = ui + vi; re[k + h] = ur - vr; im[k + h] = ui - vi;
                    double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }
    private static double suave(double u) { u = u < 0 ? 0 : u > 1 ? 1 : u; return u * u * (3 - 2 * u); }

    // ---------------------------------------------------------------------------------------- bombeo
    /**
     * Lo de arriba de 150 Hz baja con cada golpe y vuelve en curva. El golpe es el bombo de verdad: se busca en los graves y se
     * aprende cuánto cae antes o después del compás (la mediana de los 7 últimos); si no hay bombo, va con el compás.
     */
    static final class Bombeo extends NovaFx.Efecto {
        final NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf(); final double[] des = new double[7]; int nd;
        double rap, len, gs = 1, fase, faseNueva; long ultimo = Long.MIN_VALUE / 4;
        static final double SUBE = 1 - Math.exp(-1 / (0.0015 * SR)), BAJA = 1 - Math.exp(-1 / (0.045 * SR)), LARGO = 1 - Math.exp(-1 / (0.16 * SR)), LISO = 1 - Math.exp(-1 / (0.0015 * SR));
        Bombeo(NovaFx.Tipo t, double b, double g) { super(t, b, g); l.set(150, 0.707); r.set(150, 0.707); }
        @Override void limpia() { gs = 1; }
        /** Los graves de esta trama, a los filtros, y si ahí cae un bombo, se apunta. */
        private void graves(double xL, double xR, long t) {
            l.run(xL); r.run(xR);
            double e = Math.abs(l.lp + r.lp) * 0.5;
            rap += (e > rap ? SUBE : BAJA) * (e - rap); len += LARGO * (rap - len);
            if (rap > 1.7 * len + 0.004 && t - ultimo > 0.18 * SR) {
                ultimo = t; double g = golpe(t) - 0.004 / beat, d = (g - Math.rint(g)) * beat;
                if (Math.abs(d) <= 0.09) { des[nd++ % des.length] = d; if (nd >= 3) { double[] o = Arrays.copyOf(des, Math.min(nd, des.length)); Arrays.sort(o); faseNueva = o[o.length / 2]; } }
            }
        }
        @Override void oye(float[] b, int off, int n, long t0) { for (int i = 0; i < n; i++) { int j = 2 * (off + i); graves(b[j], b[j + 1], t0 + i); } fase = faseNueva; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double cada = p[0], fondo = p[1], abre = Math.max(0.05, p[2]) * cada * beat;
            if (gs > 0.985) fase = faseNueva;   // (solo se mueve cuando no se nota)
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); double xL = b[j], xR = b[j + 1]; graves(xL, xR, t0 + i);
                double u = golpe(t0 + i) - fase / beat; u = (u / cada - Math.floor(u / cada)) * cada * beat;
                double s = u >= abre ? 1 : Math.sin(Math.PI / 2 * u / abre);
                gs += (1 - fondo * (1 - s * s) - gs) * LISO;
                b[j] = (float) (l.lp + (xL - l.lp) * gs); b[j + 1] = (float) (r.lp + (xR - r.lp) * gs);
            }
        }
    }

    // ---------------------------------------------------------------------------------------- alrededor
    /**
     * El sonido gira alrededor de la cabeza: al oído de lejos le llega hasta 0,66 ms después (Woodworth) y sin brillo, por la
     * sombra de la cabeza (Brown y Duda); por detrás, más apagado. Los graves se quedan en el centro y el volumen no cambia.
     */
    static final class Alrededor extends NovaFx.Efecto {
        final NovaFx.Svf hp = new NovaFx.Svf(); final float[] m = new float[4096]; int w;
        final double[] v = new double[6], z = new double[6]; double xl, yl, xr, yr, osc, s1, s2; boolean hay;
        static final double B = 7840, K = 2.0 * SR, OSC = 1 - Math.exp(-2 * Math.PI * 4000 / SR), SALA = 1 - Math.exp(-2 * Math.PI * 2500 / SR);
        Alrededor(NovaFx.Tipo t, double b, double g) { super(t, b, g); hp.set(160, 0.707); }
        @Override void limpia() { hp.limpia(); Arrays.fill(m, 0f); xl = yl = xr = yr = osc = s1 = s2 = 0; hay = false; }
        /** En esa trama: retraso del oído izquierdo y del derecho (tramas), brillo de cada uno, cuánto se apaga y cuánto queda del estéreo. */
        private void sitio(long t, double[] o) {
            double an = 2 * Math.PI * golpe(t) / p[0], fo = p[1], sn = Math.sin(an), cs = Math.cos(an), lat = Math.asin(Math.min(1, Math.abs(sn)));
            double itd = 0.0875 / 343 * (lat + Math.sin(lat)) * SR * fo;
            double al = 1.05 + 0.95 * Math.cos(1.2 * Math.acos(Math.max(-1, Math.min(1, -sn)))), ar = 1.05 + 0.95 * Math.cos(1.2 * Math.acos(Math.max(-1, Math.min(1, sn)))), k = Math.sqrt(2 / (al * al + ar * ar));
            o[0] = sn > 0 ? itd : 0; o[1] = sn < 0 ? itd : 0; o[2] = 1 + (al * k - 1) * fo; o[3] = 1 + (ar * k - 1) * fo; o[4] = 0.42 * fo * (1 - cs) / 2; o[5] = 1 + (cs - 1) * fo;
        }
        /** Lo que entró hace d tramas (d ≥ 0, con decimales), por las cuatro de al lado (Lagrange). */
        private double de(double d) {
            int d0 = Math.max(0, (int) d - 1); double x = d - d0;
            double a = m[(w - d0) & 4095], b = m[(w - d0 - 1) & 4095], c = m[(w - d0 - 2) & 4095], e = m[(w - d0 - 3) & 4095];
            return -a * (x - 1) * (x - 2) * (x - 3) / 6 + b * x * (x - 2) * (x - 3) / 2 - c * x * (x - 1) * (x - 3) / 2 + e * x * (x - 1) * (x - 2) / 6;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            if (!hay) { sitio(t0, v); hay = true; }
            sitio(t0 + n, z); final double sala = 0.16 * p[1];
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); double q = (i + 1.0) / n, mid = 0.5 * (b[j] + b[j + 1]), side = 0.5 * (b[j] - b[j + 1]);
                hp.run(mid); double alto = hp.hp, bajo = mid - alto, ap = v[4] + (z[4] - v[4]) * q;
                osc += OSC * (alto - osc); w = (w + 1) & 4095; m[w] = (float) ((alto + ap * (osc - alto)) * (1 + 0.35 * ap));
                double dl = de(v[0] + (z[0] - v[0]) * q), dr = de(v[1] + (z[1] - v[1]) * q), al = v[2] + (z[2] - v[2]) * q, ar = v[3] + (z[3] - v[3]) * q;
                double ol = ((al * K + B) * dl + (B - al * K) * xl - (B - K) * yl) / (K + B); xl = dl; yl = ol;
                double or = ((ar * K + B) * dr + (B - ar * K) * xr - (B - K) * yr) / (K + B); xr = dr; yr = or;
                // (dos rebotes flojos de la sala: sin ellos, el sonido parece dentro de la cabeza)
                s1 += SALA * (m[(w - 926) & 4095] - s1); s2 += SALA * (m[(w - 1191) & 4095] - s2);
                double sd = side * (v[5] + (z[5] - v[5]) * q);
                b[j] = (float) (bajo + ol + sd + sala * s1); b[j + 1] = (float) (bajo + or - sd + sala * s2);
            }
            System.arraycopy(z, 0, v, 0, 6);
        }
    }

    // ---------------------------------------------------------------------------------------- congelar
    /**
     * Al activarse, mira qué notas sonaban en el último cuarto de segundo (la mediana de 9 miradas: un golpe de batería no
     * cuenta) y las deja sonando con un oscilador por cada una. A los «dura» golpes se apaga poco a poco; si se suelta, vuelve la canción.
     */
    static final class Congela extends NovaFx.Efecto {
        static final int N = 4096, SALTO = 1024, MIRA = 9, MAX = 64;
        Cinta ci; boolean suena, hecho; int np; double g, sal, ley; long ini;
        final double[] cr = new double[MAX], cs = new double[MAX], rr = new double[MAX], ri = new double[MAX], aL = new double[MAX], aR = new double[MAX], f = new double[MAX], fl = new double[MAX];
        Congela(NovaFx.Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { suena = hecho = false; g = 0; }
        @Override double cola() { return Math.min(4, 4 * beat); }
        private void apunta(float[] b, int off, int n, long t0) { if (ci == null) ci = new Cinta(N + SALTO * MIRA); ci.pon(b, off, n, t0); }
        @Override void oye(float[] b, int off, int n, long t0) { apunta(b, off, n, t0); }
        /** Las notas de lo último que ha sonado. Devuelve si las hay. */
        private boolean mira() {
            int k = (int) Math.min(MIRA, (ci.sig - ci.desde - N) / SALTO + 1); if (k < 1) return false;
            final int M = N / 2; double[] re = new double[N], im = new double[N]; float[][] L = new float[k][M], R = new float[k][M]; double pot = 0;
            for (int q = 0; q < k; q++) {
                long a = ci.sig - N - (long) q * SALTO;
                for (int i = 0; i < N; i++) { double h = 0.5 - 0.5 * Math.cos(2 * Math.PI * (i + 0.5) / N); re[i] = ci.l[(int) (a + i) & ci.mask] * h; im[i] = ci.r[(int) (a + i) & ci.mask] * h; }
                fft(re, im);
                for (int i = 1; i < M; i++) {
                    double lr = 0.5 * (re[i] + re[N - i]), li = 0.5 * (im[i] - im[N - i]), r1 = 0.5 * (im[i] + im[N - i]), r2 = 0.5 * (re[N - i] - re[i]);
                    L[q][i] = (float) Math.sqrt(lr * lr + li * li); R[q][i] = (float) Math.sqrt(r1 * r1 + r2 * r2);
                }
            }
            double[] ml = new double[M], mr = new double[M], mm = new double[M]; float[] o = new float[k]; double mx = 0;
            for (int i = 1; i < M; i++) {
                for (int q = 0; q < k; q++) o[q] = L[q][i]; Arrays.sort(o); ml[i] = o[k / 2];
                for (int q = 0; q < k; q++) o[q] = R[q][i]; Arrays.sort(o); mr[i] = o[k / 2];
                mm[i] = Math.sqrt((ml[i] * ml[i] + mr[i] * mr[i]) / 2); mx = Math.max(mx, mm[i]); pot += ml[i] * ml[i] + mr[i] * mr[i];
            }
            if (mx * 4 / N < 1e-4) return false;
            // los picos que sobresalen de lo que tienen al lado, los 64 más fuertes
            np = 0; double[] ve = new double[33]; final int i0 = Math.max(3, (int) (50.0 * N / SR)), i1 = Math.min(M - 3, (int) (9500.0 * N / SR)); double s = 0;
            for (int i = i0; i < i1; i++) {
                if (!(mm[i] > mm[i - 1] && mm[i] >= mm[i + 1] && mm[i] > mm[i - 2] && mm[i] >= mm[i + 2]) || mm[i] < mx * 0.0016) continue;
                int c = 0; for (int q = -16; q <= 16; q++) { int x = i + q; ve[c++] = x < 1 || x >= M ? 0 : mm[x]; } Arrays.sort(ve);
                if (mm[i] < ve[13] * 2.3) continue;
                double a = Math.log(mm[i - 1] + 1e-12), b = Math.log(mm[i] + 1e-12), d = Math.log(mm[i + 1] + 1e-12), x = 0.5 * (a - d) / Math.min(-1e-9, a - 2 * b + d), alto = Math.exp(b - 0.25 * (a - d) * x) / mm[i];
                double fr = (i + Math.max(-0.5, Math.min(0.5, x))) * SR / N, inc = Math.pow(fr / 900, (p[2] - 0.5) * 1.8), va = 4.0 / N * alto * inc; int en = np;
                if (np == MAX) { en = 0; for (int q = 1; q < MAX; q++) if (fl[q] < fl[en]) en = q; if (fl[en] >= mm[i] * inc) continue; } else np++;
                fl[en] = mm[i] * inc; f[en] = fr; aL[en] = ml[i] * va; aR[en] = mr[i] * va;
            }
            if (np == 0) return false;
            for (int q = 0; q < np; q++) s += (aL[q] * aL[q] + aR[q] * aR[q]) / 2;
            // (igual de fuerte que lo que sonaba: la energía de la mirada, con la de su ventana)
            double k1 = Math.min(1.8, Math.sqrt(2 * pot / (0.375 * (double) N * N) / Math.max(1e-12, s)));
            for (int q = 0; q < np; q++) {
                aL[q] *= k1; aR[q] *= k1; double w = 2 * Math.PI * f[q] / SR, ph = 2 * Math.PI * ((q * 0.6180339887498949) % 1);
                rr[q] = Math.cos(w); ri[q] = Math.sin(w); cr[q] = Math.cos(ph); cs[q] = Math.sin(ph);
            }
            return true;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            apunta(b, off, n, t0); boolean act = p[0] >= 0.5f; if (!act) hecho = false;
            if (act && !hecho && mira()) { hecho = suena = true; ini = t0; g = 0; sal = 1; ley = Math.exp(Math.log(0.001) / (4 * beat * SR)); }
            if (!suena) return;
            final double dura = p[1] * beat * SR, sube = 1 / (0.02 * SR), baja = 1 / (0.06 * SR), bo = golpe(t0) * Math.PI / 4;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); double yl = 0, yr = 0;
                for (int q = 0; q < np; q++) {
                    double c = cr[q] * rr[q] - cs[q] * ri[q], s = cr[q] * ri[q] + cs[q] * rr[q]; cr[q] = c; cs[q] = s;
                    // (respira muy poco, cada nota a su aire: liso del todo suena a máquina)
                    yl += aL[q] * s; yr += aR[q] * s;
                }
                if (act) g = Math.min(1, g + sube); else g -= baja;
                if (t0 + i - ini > dura) sal *= ley;
                double a = Math.sin(Math.PI / 2 * Math.max(0, g)), z = Math.cos(Math.PI / 2 * Math.max(0, g)), v = sal * (1 + 0.05 * Math.sin(bo + i * Math.PI / 4 / (beat * SR)));
                b[j] = (float) (b[j] * z + yl * a * v); b[j + 1] = (float) (b[j + 1] * z + yr * a * v);
                if (g <= 0) { suena = false; return; }
            }
            // (cada poco, los osciladores a su tamaño: con millones de vueltas crecerían)
            for (int q = 0; q < np; q++) { double k = 1.5 - 0.5 * (cr[q] * cr[q] + cs[q] * cs[q]); cr[q] *= k; cs[q] *= k; }
        }
    }

    // ---------------------------------------------------------------------------------------- medio tiempo
    /**
     * Cada «cada» golpes, su primera mitad al doble de largo. A −12, como una cinta a media velocidad (una octava abajo); si no, por
     * trocitos de 40 ms que se unen donde más se parecen: así el tono es el que se le diga.
     */
    static final class Medio extends NovaFx.Efecto {
        Cinta ci; long bl = Long.MIN_VALUE, an = Long.MIN_VALUE; double gp, ga; long tg = Long.MIN_VALUE, ta; boolean seco, deSeco;   // (el trocito que suena, desde dónde y desde cuándo, y el de antes; y si iba tal cual)
        static final int CRUCE = (int) (0.008 * SR), SALTO = (int) (0.040 * SR), JUNTA = (int) (0.012 * SR), BUSCA = (int) (0.008 * SR);
        Medio(NovaFx.Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { bl = an = tg = ta = Long.MIN_VALUE; seco = true; }
        private void apunta(float[] b, int off, int n, long t0) { if (ci == null) ci = new Cinta(frames(tipo.p[0].max) + 4096); ci.pon(b, off, n, t0); }
        @Override void oye(float[] b, int off, int n, long t0) { apunta(b, off, n, t0); }
        /** Dónde empieza el trozo de la trama t. */
        private long inicio(long t) { double c = p[0]; return Math.round((grid0 + Math.floor((golpe(t) + 1e-6) / c) * c * beat) * SR); }
        /** Dónde coger el trocito siguiente, cerca de s, para que siga la onda del que suena (que va por q). */
        private double casa(double s, double q, double vel, long t) {
            double lim = t - 3 - JUNTA * vel, best = -1e18, bs = s; int paso = 4;
            for (int d = -BUSCA; d <= BUSCA; d += paso) {
                double c = s + d; if (c > lim || !ci.hay((long) c - 2)) continue;
                double xy = 0, yy = 1e-9; for (int i = 0; i < JUNTA; i += 8) { double x = ci.M((long) (q + i * vel)), y = ci.M((long) (c + i * vel)); xy += x * y; yy += y * y; }
                double v = xy / Math.sqrt(yy) - Math.abs(d) * 1e-6; if (v > best) { best = v; bs = c; }
            }
            return bs;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            apunta(b, off, n, t0); final boolean cinta = p[1] < -11.95; final double vel = cinta ? 0.5 : Math.pow(2, p[1] / 12);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); long t = t0 + i, s = inicio(t);
                if (s != bl) { an = bl; bl = s; deSeco = seco; if (!cinta) { ta = tg; ga = gp; tg = t; gp = s - 3; } }
                if (!ci.hay(bl - 4)) { tg = Long.MIN_VALUE; seco = true; continue; }   // (el principio del trozo no lo ha oído: hasta el siguiente, tal cual)
                long x = t - bl; double yl, yr; seco = false;
                if (cinta) {
                    double q = bl + x * 0.5 - 3; yl = ci.L(q); yr = ci.R(q);
                    if (x < CRUCE && !deSeco && an != Long.MIN_VALUE && ci.hay(an + (t - an) / 2 - 4)) { double o = an + (t - an) * 0.5 - 3, k = suave(x / (double) CRUCE); yl = yl * k + ci.L(o) * (1 - k); yr = yr * k + ci.R(o) * (1 - k); }
                } else {
                    if (tg == Long.MIN_VALUE) { tg = t; gp = bl + x * 0.5 - 3; ta = Long.MIN_VALUE; }
                    if (t - tg >= SALTO) { double q = gp + (t - tg) * vel; ta = tg; ga = gp; gp = casa(bl + x * 0.5 - 3, q, vel, t); tg = t; }
                    double q = gp + (t - tg) * vel; yl = ci.L(q); yr = ci.R(q);
                    if (t - tg < JUNTA && ta != Long.MIN_VALUE) { double o = ga + (t - ta) * vel, k = suave((t - tg) / (double) JUNTA); if (o < t - 2) { yl = yl * k + ci.L(o) * (1 - k); yr = yr * k + ci.R(o) * (1 - k); } }
                }
                if (x < CRUCE && deSeco) { double k = suave(x / (double) CRUCE); yl = yl * k + b[j] * (1 - k); yr = yr * k + b[j + 1] * (1 - k); }
                b[j] = (float) yl; b[j + 1] = (float) yr;
            }
        }
    }

    // ---------------------------------------------------------------------------------------- robot
    static final String[] NOTAS = { "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si" }, ACORDES = { "Una nota", "Acorde mayor", "Acorde menor", "Quintas", "El de la canción" };
    private static final int[][] SEMIS = { { 0 }, { 0, 4, 7 }, { 0, 3, 7 }, { 0, 7, 12 } };
    /**
     * La voz de robot (un vocoder): 20 bandas miran cómo se mueve la voz y la misma forma se le da a un sintetizador que toca la
     * nota o el acorde elegido. Las eses, con ruido; y algo de la voz de verdad por arriba, para que se entienda.
     */
    static final class Robot extends NovaFx.Efecto {
        static final int B = 20; static final double Q = 3.4;
        final NovaFx.Svf[] an = new NovaFx.Svf[2 * B], sl = new NovaFx.Svf[2 * B], sr = new NovaFx.Svf[2 * B]; final NovaFx.Svf hl = new NovaFx.Svf(), hr = new NovaFx.Svf();
        final double[] env = new double[B], sube = new double[B], baja = new double[B], nor = new double[B], w0 = new double[B], fc = new double[B], enbw = new double[B];
        final double[] fr = new double[4], am = new double[4]; final double[][] ph = new double[3][4]; int nn, nota = -99, aco = -99; double pe, ps, nivel = 1; long z = 0x2545F4914F6CDD1DL;
        /** Los acordes de la canción (null: no se saben), el último que se supo y su tono (0–23; −1, tampoco). */
        Acordes canta; int suena = -1, propia = -1; final double[] nt = new double[B];
        Robot(NovaFx.Tipo t, double b, double g) {
            super(t, b, g);
            for (int k = 0; k < B; k++) {
                double f = 140 * Math.pow(7500 / 140.0, k / (B - 1.0)); fc[k] = f; w0[k] = Math.tan(Math.PI * f / SR);
                an[2 * k] = pasa(f); an[2 * k + 1] = pasa(f); sl[2 * k] = pasa(f); sl[2 * k + 1] = pasa(f); sr[2 * k] = pasa(f); sr[2 * k + 1] = pasa(f);
                sube[k] = 1 - Math.exp(-1 / (Math.max(0.0025, 0.5 / f) * SR)); baja[k] = 1 - Math.exp(-1 / (Math.max(0.022, 3.2 / f) * SR));
                double s = 0; for (double x = f / 4; x < Math.min(f * 4, SR / 2.0 - 50); x += f / 100) { double h = pasa(k, x); s += h * h * f / 100; } enbw[k] = s;
            }
            hl.set(5000, 0.707); hr.set(5000, 0.707);
        }
        private static NovaFx.Svf pasa(double f) { NovaFx.Svf s = new NovaFx.Svf(); s.set(f, Q); return s; }
        /** Cuánto deja pasar la banda k (sus dos filtros seguidos) a la frecuencia f. */
        private double pasa(int k, double f) { double w = Math.tan(Math.PI * f / SR) / w0[k], d = w / Q, a = 1 - w * w; return d * d / (a * a + d * d); }
        @Override void listo() {
            int no = Math.round(p[0]), ac = Math.max(0, Math.min(4, Math.round(p[1]))), c = suena >= 0 ? suena : propia;
            if (ac == 4) ac = no >= 0 || c < 0 ? 3 : c < 12 ? 1 : 2;   // (el de la canción; con una nota elegida o sin saberlo, quintas: casan con todo)
            if (no < 0) no = c < 0 ? 9 : c % 12;
            if (no == nota && ac == aco) return;
            nota = no; aco = ac; int[] s = SEMIS[ac]; nn = 0; double f0 = 440 * Math.pow(2, (no - 9) / 12.0 - 1);
            for (int q : s) { fr[nn] = f0 * Math.pow(2, q / 12.0); am[nn++] = q == 0 ? 1 : 0.8; }
            if (ac == 0) { fr[nn] = f0 / 2; am[nn++] = 0.4; }   // (con una sola nota, un poco de su octava de abajo: da cuerpo)
            // cuánto da el sintetizador en cada banda: así todas salen igual de fuertes, y la forma la pone la voz
            double mx = 0; for (int k = 0; k < B; k++) { double pw = fc[k] > 3500 ? RUIDO * RUIDO / 3 * enbw[k] / (SR / 2.0) : 0;
                for (int q = 0; q < nn; q++) for (int h = 1; h * fr[q] < 11000; h++) { double g = pasa(k, h * fr[q]) * am[q] * 2 / Math.PI / h; pw += g * g / 2 * (1 + 0.49); }
                nt[k] = pw; mx = Math.max(mx, pw); }
            for (int k = 0; k < B; k++) { nt[k] = 1 / Math.sqrt(nt[k] + mx * 0.0004); if (nor[k] == 0) nor[k] = nt[k]; }
        }
        static final double RUIDO = 0.35;
        @Override void limpia() { for (int k = 0; k < 2 * B; k++) { an[k].limpia(); sl[k].limpia(); sr[k].limpia(); } hl.limpia(); hr.limpia(); Arrays.fill(env, 0); for (double[] a : ph) for (int q = 0; q < 4; q++) a[q] = q * 0.27; pe = ps = 0; nivel = 1; z = 0x2545F4914F6CDD1DL; }
        /** Un diente de sierra sin los agudos que se doblarían (PolyBLEP). */
        private static double sierra(double[] ph, int q, double d) {
            double x = ph[q] += d; if (x >= 1) x = ph[q] -= 1; double y = 2 * x - 1;
            if (x < d) { double u = x / d; y -= u + u - u * u - 1; } else if (x > 1 - d) { double u = (x - 1) / d; y -= u * u + u + u + 1; }
            return y;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            if (canta != null && Math.round(p[0]) < 0) { int c = canta.en(t0 / (double) SR); if (c >= 0 && c != suena) { suena = c; listo(); } }
            final double claro = p[2] * 0.9, det = 0.0032, lento = 1 - Math.exp(-1 / (0.25 * SR)), mueve = 1 - Math.exp(-1 / (0.03 * SR));
            for (int k = 0; k < B; k++) nor[k] += (nt[k] - nor[k]) * Math.min(1, n * mueve);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); double xL = b[j], xR = b[j + 1], x = 0.5 * (xL + xR), cL = 0, cR = 0, oL = 0, oR = 0;
                for (int q = 0; q < nn; q++) { double d = fr[q] / SR, c = sierra(ph[0], q, d); cL += am[q] * (c + 0.7 * sierra(ph[1], q, d * (1 + det))); cR += am[q] * (c + 0.7 * sierra(ph[2], q, d * (1 - det))); }
                z ^= z << 13; z ^= z >>> 7; z ^= z << 17; double nz = (((z >>> 11) * 0x1.0p-53) * 2 - 1) * RUIDO;
                for (int k = 0; k < B; k++) {
                    NovaFx.Svf a = an[2 * k], c = an[2 * k + 1]; a.run(x); c.run(a.bp * a.k); double e = Math.abs(c.bp * c.k); env[k] += (e > env[k] ? sube[k] : baja[k]) * (e - env[k]);
                    double g = env[k] * nor[k], u = fc[k] > 3500 ? nz : 0; NovaFx.Svf s = sl[2 * k], t = sl[2 * k + 1]; s.run(cL + u); t.run(s.bp * s.k); oL += t.bp * t.k * g;
                    s = sr[2 * k]; t = sr[2 * k + 1]; s.run(cR + u); t.run(s.bp * s.k); oR += t.bp * t.k * g;
                }
                hl.run(xL); hr.run(xR);
                // (igual de fuerte que la voz, sea floja o fuerte: se comparan las dos en el último cuarto de segundo)
                pe += lento * (xL * xL + xR * xR - pe); ps += lento * (oL * oL + oR * oR - ps);
                if (ps > 1e-7) nivel += mueve * (Math.max(0.6, Math.min(3, Math.sqrt(pe / ps))) - nivel);
                b[j] = (float) (oL * nivel + hl.hp * claro); b[j + 1] = (float) (oR * nivel + hr.hp * claro);
            }
        }
    }

    // ---------------------------------------------------------------------------------------- subida afinada
    static final String[] SUBIDAS = { "Sierra", "Voces", "Arpegio" };
    /**
     * Crece durante [dura] golpes hasta el compás en que acaba su trozo, y ahí se calla: lo que entra cae de golpe. Llega en la nota de la
     * canción: la sierra y las voces suben una octava hasta ella; el arpegio trepa por las notas de su acorde, cada vez más deprisa.
     * Va tan fuerte como la canción (lo que ha sonado en el último segundo y medio).
     */
    static final class Subida extends NovaFx.Efecto {
        int propia = -1; boolean suena, hecho; long ini; double pot; long z = 0x5851F42D4C957F2DL;
        final double[] ph = new double[8], gi = new double[8]; final NovaFx.Svf fl = new NovaFx.Svf(), fr = new NovaFx.Svf(), nl = new NovaFx.Svf(), nr = new NovaFx.Svf();
        final NovaFx.Svf[] vl = { new NovaFx.Svf(), new NovaFx.Svf() }, vr = { new NovaFx.Svf(), new NovaFx.Svf() }; int nota = -1, menor; double vib, late;
        static final double LENTO = 1 - Math.exp(-1 / (1.5 * SR));
        Subida(NovaFx.Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { suena = hecho = false; }
        private void mide(float[] b, int off, int n) { for (int i = 2 * off, e = 2 * (off + n); i < e; i += 2) pot += LENTO * (0.5 * (b[i] * b[i] + b[i + 1] * b[i + 1]) - pot); }
        @Override void oye(float[] b, int off, int n, long t0) { mide(b, off, n); }
        private double azar() { z ^= z << 13; z ^= z >>> 7; z ^= z << 17; return ((z >>> 11) * 0x1.0p-53) * 2 - 1; }
        private static double sierra(double x, double d) { double y = 2 * x - 1; if (x < d) { double u = x / d; y -= u + u - u * u - 1; } else if (x > 1 - d) { double u = (x - 1) / d; y -= u * u + u + u + 1; } return y; }
        private double nivel, raiz;
        private void empieza(long t0) {
            suena = true; ini = t0; int k = Math.round(p[2]); if (k < 0) { k = propia < 0 ? 9 : propia % 12; menor = propia < 0 ? -1 : propia < 12 ? 0 : 1; } else menor = -1;
            raiz = 220 * Math.pow(2, ((k + 3) % 12) / 12.0);   // (de La3 a Sol#4)
            nivel = Math.max(0.005, Math.sqrt(pot)) * Math.pow(10, p[4] / 20); late = 0; vib = 0;
            for (int q = 0; q < 8; q++) { ph[q] = q * 0.137 % 1; gi[q] = 0; } fl.limpia(); fr.limpia(); nl.limpia(); nr.limpia(); for (int q = 0; q < 2; q++) { vl[q].limpia(); vr[q].limpia(); }
        }
        /** Lo que se separa cada una de las siete sierras (en partes de su nota). */
        private static final double[] DES = { 0, 0.0031, -0.0027, 0.0058, -0.0054, 0.0086, -0.0081 };
        @Override void proc(float[] b, int off, int n, long t0) {
            if (p[0] < 0.5f) { suena = hecho = false; mide(b, off, n); return; }
            if (hecho) return; if (!suena) empieza(t0);
            final int como = Math.max(0, Math.min(2, Math.round(p[3]))); final double L = Math.max(1, p[1] * beat * SR);
            double u0 = (t0 - ini) / L;
            // los filtros, que se van abriendo
            fl.set(500 * Math.pow(20, u0), 0.9 + 0.9 * u0); fr.set(510 * Math.pow(20, u0), 0.9 + 0.9 * u0); nl.set(400 * Math.pow(24, u0), 1 + 1.6 * u0); nr.set(420 * Math.pow(24, u0), 1 + 1.6 * u0);
            if (como == 1) for (int q = 0; q < 2; q++) { double f = q == 0 ? 330 * Math.pow(780 / 330.0, u0) : 800 * Math.pow(1250 / 800.0, u0); vl[q].set(f, 7); vr[q].set(f * 1.03, 7); }
            for (int i = 0; i < n; i++) {
                double u = (t0 + i - ini) / L; if (u >= 1) { hecho = true; return; }
                double oL = 0, oR = 0, sube = Math.pow(Math.min(1, u / 0.96), 1.3);
                if (como == 2) {
                    // el arpegio: siete escalones por las notas del acorde, y cada golpe se parte en dos, en cuatro y en ocho
                    int e = Math.min(6, (int) (u * 7.35)); int[] tri = { 0, menor < 0 ? 7 : 4 - menor, menor < 0 ? 12 : 7 }; int st = e == 6 ? 0 : tri[e % 3] - (e < 3 ? 24 : 12); if (menor < 0 && e < 6) st = new int[] { -24, -17, -12, -12, -5, -5 }[e];
                    double v = golpe(t0 + i) * (u < 0.5 ? 2 : u < 0.75 ? 4 : 8), en = v - Math.floor(v), d = raiz * Math.pow(2, st / 12.0) / SR, seg = 60.0; en *= beat / (u < 0.5 ? 2 : u < 0.75 ? 4 : 8);
                    double g = Math.min(1, en / 0.003) * Math.exp(-en * seg / 6); late += (g - late) * 0.02;
                    for (int q = 0; q < 4; q++) { double x = ph[q] += d * (1 + DES[q]) * (q == 3 ? 2 : 1); if (x >= 1) x = ph[q] -= 1; double y = sierra(x, d * 2) * (q == 3 ? 0.4 : 0.8); if (q % 2 == 0) { oL += y; oR += 0.45 * y; } else { oR += y; oL += 0.45 * y; } }
                    fl.run(oL); fr.run(oR); oL = fl.lp * late * 1.5; oR = fr.lp * late * 1.5;
                } else {
                    vib += 5.2 / SR; double f = raiz * Math.pow(2, sube - 1) * (como == 1 ? 1 + 0.004 * (1 - u) * Math.sin(2 * Math.PI * vib) : 1), d = f / SR;
                    for (int q = 0; q < 7; q++) {
                        double m = q == 5 ? 1.5 : q == 6 ? 2 : 1, w = q == 5 ? 0.42 : q == 6 ? 0.5 : 0.62, x = ph[q] += d * m * (1 + DES[q]); if (x >= 1) x = ph[q] -= 1;
                        double y = w * sierra(x, d * m), pan = 0.5 + 0.45 * ((q & 1) == 0 ? 1 : -1) * (q == 0 ? 0 : 1); oL += y * pan; oR += y * (1 - pan);
                    }
                    if (como == 0) { fl.run(oL); fr.run(oR); oL = fl.lp * 1.1; oR = fr.lp * 1.1; }
                    else {
                        // las voces: las mismas sierras por la garganta, de la «u» a la «a», con algo de aire
                        double a = azar() * 0.25, aL = oL + a, aR = oR + a; oL = oR = 0; for (int q = 0; q < 2; q++) { vl[q].run(aL); vr[q].run(aR); oL += vl[q].bp * vl[q].k * (q == 0 ? 1.6 : 1.3); oR += vr[q].bp * vr[q].k * (q == 0 ? 1.6 : 1.3); }
                    }
                }
                nl.run(azar()); nr.run(azar()); double so = 0.30 * u; oL += nl.bp * so; oR += nr.bp * so;
                double e = Math.pow(u, 1.4) * Math.min(1, (t0 + i - ini) / 400.0) * Math.min(1, (1 - u) * L / 260) * nivel * GANA[como]; int j = 2 * (off + i); b[j] += (float) (oL * e); b[j + 1] += (float) (oR * e);
            }
        }
        /** Para que las tres suenen igual de fuertes que la canción al llegar. */
        private static final double[] GANA = { 1.6, 3.4, 1.6 };
    }

    // ---------------------------------------------------------------------------------------- voz troceada
    /** Dónde suena cada trozo en el compás (16 sitios): −1, nada; 0, el mejor; 1 y 2, los otros. */
    private static final int[][] TOCA = {
        { 0, -1, -1, 0, -1, -1, 0, -1, 1, -1, -1, 1, -1, 0, -1, 0 }, { 0, -1, 0, -1, 0, -1, 0, -1, 1, -1, 1, -1, 1, -1, 0, 0 }, { 0, -1, -1, 0, 0, -1, -1, 1, -1, -1, 1, -1, 1, -1, 0, -1 },
        { 0, 0, -1, 0, -1, 0, 0, -1, 1, 1, -1, 1, -1, 2, -1, 2 }, { 0, -1, -1, -1, 0, -1, 1, -1, -1, -1, 0, -1, 2, -1, 1, -1 }, { 0, 0, 0, 0, -1, -1, 1, 1, 1, 1, -1, -1, 2, -1, 2, 2 } };
    static final int PATRONES = TOCA.length;
    /** A qué nota va cada golpe, en semitonos desde la suya: solo octavas, quintas y cuartas, que casan con cualquier acorde. */
    private static final int[][] CANTA = { { 0 }, { 0, 7, 12, 7, 0, -5, 0, 12 }, { 0, 0, 12, 0, 7, 0, 12, 7 }, { 0, -5, 0, 5, 7, 5, 0, 12 }, { 12, 7, 5, 0, -5, 0, 5, 7 }, { 0, -12, 0, 7, 0, -12, 5, 7 } };
    static final int MELODIAS = CANTA.length - 1;
    static final class Trocea extends NovaFx.Efecto {
        Cinta ci; final float[][] tl = new float[3][], tr = new float[3][]; final int[] tn = new int[3]; int nt; double fuerza;
        long bar = Long.MIN_VALUE, paso = Long.MIN_VALUE; int cual = -1, antes = -1, toca; double pos, vel = 1, posA, velA = 1, tal = 1; int va, dur, sale;
        Trocea(NovaFx.Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { bar = paso = Long.MIN_VALUE; cual = antes = -1; nt = 0; fuerza = 0; tal = 1; }
        private void apunta(float[] b, int off, int n, long t0) { if (ci == null) ci = new Cinta(frames(4) + 8192); ci.pon(b, off, n, t0); }
        @Override void oye(float[] b, int off, int n, long t0) { apunta(b, off, n, t0); }
        /** Los mejores trozos del último compás: donde se empieza a cantar más fuerte, sin pisarse, hasta tres. Si casi no se ha cantado, siguen los de antes. */
        private void elige(long t) {
            long a = Math.max(ci.desde, t - frames(4)); final int H = 221, m = (int) ((t - a) / H), L = Math.max(H * 4, frames(p[0])), k = Math.max(3, L / H); if (m < k + 2) return;
            double[] e = new double[m + 1]; for (int i = 0; i < m; i++) { double s = 0; for (int q = 0; q < H; q += 2) { double v = ci.M(a + (long) i * H + q); s += v * v; } e[i + 1] = e[i] + s / (H / 2.0); }
            double[] no = new double[m]; double mx = 0;
            for (int i = 0; i + k <= m; i++) {
                double en = Math.sqrt((e[i + k] - e[i]) / k), an = Math.sqrt((e[i] - e[Math.max(0, i - 6)]) / 6), ar = Math.sqrt((e[Math.min(m, i + 4)] - e[i]) / 4);
                no[i] = en * (0.35 + Math.max(0, Math.min(1, (ar - an) / (en + 1e-9)))); mx = Math.max(mx, no[i]);
            }
            if (mx < 0.003 || (nt > 0 && mx < fuerza * 0.12)) return;
            fuerza = mx; int c = 0; final int largo = 2 * L + 64;
            while (c < 3) {
                int bi = -1; for (int i = 0; i + k <= m; i++) if (no[i] > 0 && (bi < 0 || no[i] > no[bi])) bi = i;
                if (bi < 0 || no[bi] < mx * 0.1) break;
                long s = Math.max(a, a + (long) bi * H - 60); int n = (int) Math.min(largo, t - s); float[] l = new float[n + 4], r = new float[n + 4];
                for (int i = 0; i < n; i++) { int q = (int) (s + i) & ci.mask; l[i] = ci.l[q]; r[i] = ci.r[q]; }
                tl[c] = l; tr[c] = r; tn[c++] = n; for (int i = Math.max(0, bi - k); i < Math.min(m, bi + k); i++) no[i] = 0;
            }
            nt = c;
        }
        private static double lee(float[] x, double q) { int k = (int) q; double f = q - k; if (k < 0 || k + 1 >= x.length) return 0; return k > 0 && k + 2 < x.length ? cub4(x, k, f) : x[k] + (x[k + 1] - x[k]) * f; }
        private static double cub4(float[] x, int k, double f) { double a = x[k - 1], b = x[k], c = x[k + 1], d = x[k + 2]; return b + 0.5 * f * (c - a + f * (2 * a - 5 * b + 4 * c - d + f * (3 * (b - c) + d - a))); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final int[] pat = TOCA[Math.max(0, Math.min(TOCA.length - 1, Math.round(p[1])))], mel = CANTA[Math.max(0, Math.min(CANTA.length - 1, Math.round(p[2])))]; final int en = (int) (0.0025 * SR), fin = (int) (0.012 * SR);
            apunta(b, off, n, t0);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i); long t = t0 + i; double g = golpe(t) + 1e-6; long c = (long) Math.floor(g / 4), s = (long) Math.floor(g * 4);
                if (c != bar) { elige(t); toca = 0; bar = c; }
                if (s != paso) {
                    paso = s; int q = pat[(int) (((s % 16) + 16) % 16)];
                    if (q >= 0 && nt > 0) { antes = cual; posA = pos; velA = vel; sale = fin / 4; cual = q % nt; pos = 0; va = 0; vel = Math.pow(2, mel[toca++ % mel.length] / 12.0); dur = (int) Math.min(frames(p[0]) * 0.92, (tn[cual] - 4) / vel); }
                }
                if (nt == 0) continue;
                double yl = 0, yr = 0;
                if (cual >= 0) {
                    double k = suave(va / (double) en) * suave((dur - va) / (double) fin); if (k > 0 || va < dur) { yl += lee(tl[cual], pos) * k; yr += lee(tr[cual], pos) * k; pos += vel; va++; } else cual = -1;
                }
                if (antes >= 0) { if (sale <= 0) antes = -1; else { double k = suave(sale / (fin / 4.0)); yl += lee(tl[antes], posA) * k; yr += lee(tr[antes], posA) * k; posA += velA; sale--; } }
                if (tal > 0) { double k = suave(tal); yl += b[j] * k; yr += b[j + 1] * k; tal -= 1 / (0.008 * SR); }
                b[j] = (float) yl; b[j + 1] = (float) yr;
            }
        }
    }
}
