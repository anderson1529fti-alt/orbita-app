package __PACKAGE__;

import java.util.Arrays;

/**
 * 8.2 beta 1 · Lo que Nova entiende de una canción, además de su ritmo y sus partes (NovaRemix.analyze):
 *
 *  · Dónde canta ([voz]): cuatro medidas por segundo, 1 donde canta y 0 donde no (null si no se puede saber). La voz de
 *    una canción suele ir en el centro (igual por los dos lados) y sostenida; lo demás (colchones, guitarras, reverb)
 *    va más abierto, y los golpes de batería son cortos. Así que se mide, en la banda de la voz (250–3500 Hz), lo que
 *    suena igual por los dos lados, quitando lo que dura poco (el suelo de cada cuarto de segundo, no sus picos), y se
 *    compara con lo que hace la propia canción en el resto (cada canción con su vara de medir). En una canción en mono
 *    no hay lados que comparar: null, y Nova no da nada por sabido. Y como en el centro también van instrumentos (un
 *    piano, un vibráfono, un sintetizador), se comprueba que lo que ha encontrado se mueve de tono como una voz (vibrato,
 *    ligados, temblor: una voz nunca está quieta; un piano o un sintetizador, dentro de cada nota, sí). Si no se mueve más
 *    que el resto de la canción, no es una voz (o no se distingue): null.
 *  · Sus acordes ([acordes]): el de cada golpe, por las notas que suenan (las del análisis de siempre), sin cambiar a
 *    cada golpe por una nota de paso.
 *
 * No usa nada de Android: se prueba en el ordenador (pruebas/mezcla/remix.sh).
 */
final class NovaEscucha {
    /** Cada cuánto se mide la voz (s). */
    static final double PASO = 0.25;

    // (para las pruebas y el diagnóstico: lo que salió en la última canción)
    static volatile String ultima = "";
    /** Lo que se tiene que mover de tono lo que «canta» frente a lo que no (cociente de sus medianas) para creer que es una voz. */
    static final double MUEVE = 1.1;

    /**
     * Dónde canta: una medida cada PASO segundos (1 canta, 0 no), o null si no se puede saber (en mono o casi, muy
     * corta, sin contraste o casi en silencio). L y R: sus dos lados, a sr (11 025 en la app).
     *
     * Cada 10 ms, por frecuencias (512 muestras): lo que suena igual por los dos lados (cada frecuencia cuenta más cuanto
     * más se parecen sus dos lados), en la banda de la voz. De cada cuarto de segundo, su suelo (lo que se sostiene) de
     * cuatro medidas: cuánto suena lo del centro, frente a lo de los lados, qué parte de todo es del centro y cuánto
     * cambia (la voz no se está quieta). Cada medida se compara con lo que hace la misma canción en el resto, y el corte
     * entre «canta» y «no canta» es el que mejor separa sus notas en dos grupos.
     */
    static float[] voz(float[] L, float[] R, int sr) {
        if (L == null || R == null || R.length < L.length / 2) { ultima = "sin dos lados"; return null; }
        int n = Math.min(L.length, R.length);
        final int N = 512, HOP = Math.max(1, Math.round(sr * 0.01f));
        int nf = (n - N) / HOP;
        int nw = (int) ((n / (double) sr) / PASO);
        if (nf < 100 || nw < 24) { ultima = "muy corta"; return null; }
        int k0 = (int) Math.ceil(250.0 * N / sr), k1 = Math.min(N / 2 - 1, (int) Math.floor(3500.0 * N / sr));
        double[] win = new double[N]; for (int i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
        double[] lr = new double[N], li = new double[N], rr = new double[N], ri = new double[N], prev = new double[k1 + 1];
        float[] cE = new float[nf], sE = new float[nf], tE = new float[nf], fl = new float[nf];
        // (cuánto se mueve de tono: los 3 picos más fuertes del centro de 200 a 2000 Hz, con su frecuencia exacta por cómo
        // gira su fase de un paso al siguiente, y cuánto ha cambiado cada uno frente al suyo del paso de antes)
        int m0 = (int) Math.ceil(200.0 * N / sr), m1 = Math.min(N / 2 - 2, (int) Math.floor(2000.0 * N / sr));
        double[] cr = new double[m1 + 2], ci = new double[m1 + 2], pcr = new double[m1 + 2], pci = new double[m1 + 2], cmag = new double[m1 + 2];
        double[] pf = new double[3], cf = new double[3]; int[] prun = new int[3], cru = new int[3]; int pn = 0;
        float[] mv = new float[nf * 3]; Arrays.fill(mv, -1);
        for (int f = 0; f < nf; f++) {
            int a = f * HOP;
            for (int i = 0; i < N; i++) { lr[i] = L[a + i] * win[i]; li[i] = 0; rr[i] = R[a + i] * win[i]; ri[i] = 0; }
            NovaRemix.fft(lr, li); NovaRemix.fft(rr, ri);
            double ce = 0, se = 0, te = 0, flux = 0, mx = 0;
            for (int k = Math.min(k0, m0 - 1); k <= Math.max(k1, m1 + 1); k++) {
                double pl = lr[k] * lr[k] + li[k] * li[k], pr = rr[k] * rr[k] + ri[k] * ri[k], x = lr[k] * rr[k] + li[k] * ri[k];
                double psi = pl + pr > 1e-18 ? Math.max(0, 2 * x / (pl + pr)) : 0, m = psi * psi * psi; m *= m;
                double mr = (lr[k] + rr[k]) / 2, mi = (li[k] + ri[k]) / 2, sr2 = (lr[k] - rr[k]) / 2, si = (li[k] - ri[k]) / 2;
                double cm = m * Math.sqrt(mr * mr + mi * mi);
                if (k >= m0 - 1 && k <= m1 + 1) { cr[k] = mr; ci[k] = mi; cmag[k] = cm; if (k >= m0 && k <= m1) mx = Math.max(mx, cm); }
                if (k < k0 || k > k1) continue;
                ce += cm * cm; se += sr2 * sr2 + si * si; te += (pl + pr) / 2;
                double lv = Math.log(cm + 1e-6);
                flux += Math.abs(lv - prev[k]) * Math.min(1, cm / 1e-3);
                prev[k] = lv;
            }
            cE[f] = (float) ce; sE[f] = (float) se; tE[f] = (float) te; fl[f] = (float) flux;
            // los picos y su frecuencia exacta
            int p0 = -1, p1 = -1, p2 = -1;
            for (int k = m0; k <= m1; k++) {
                double c = cmag[k];
                if (c < mx * 0.1 || c <= cmag[k - 1] || c < cmag[k + 1]) continue;
                if (p0 < 0 || c > cmag[p0]) { p2 = p1; p1 = p0; p0 = k; } else if (p1 < 0 || c > cmag[p1]) { p2 = p1; p1 = k; } else if (p2 < 0 || c > cmag[p2]) p2 = k;
            }
            int cn = 0, cnt = 0;
            if (f > 0) for (int k : new int[] { p0, p1, p2 }) {
                if (k < 0) continue;
                // (el giro de su fase de un paso al siguiente, menos el que le toca a su frecuencia de rejilla)
                double re = cr[k] * pcr[k] + ci[k] * pci[k], im = ci[k] * pcr[k] - cr[k] * pci[k];
                double d = Math.atan2(im, re) - 2 * Math.PI * k * HOP / N;
                d -= 2 * Math.PI * Math.floor((d + Math.PI) / (2 * Math.PI));
                double fr = (k + d * N / (2 * Math.PI * HOP)) * sr / N;
                if (fr <= 0) continue;
                // (el mismo pico, si en el paso de antes había uno a menos de un 3 %; y solo cuenta si ya lleva tres pasos
                // seguidos: así el ruido, que no hace picos que duren, no cuenta)
                double best = 1; int bq = -1; for (int q = 0; q < pn; q++) { double dd = Math.abs(fr - pf[q]) / fr; if (dd < best) { best = dd; bq = q; } }
                int run = best < 0.03 ? prun[bq] + 1 : 0;
                if (run >= 2) mv[f * 3 + cnt++] = (float) best;
                cf[cn] = fr; cru[cn] = run; cn++;
            }
            System.arraycopy(cf, 0, pf, 0, cn); System.arraycopy(cru, 0, prun, 0, cn); pn = cn;
            System.arraycopy(cr, 0, pcr, 0, cr.length); System.arraycopy(ci, 0, pci, 0, ci.length);
        }
        // cada cuarto de segundo, su suelo (el 35 % de abajo: los golpes cortos no cuentan)
        double[][] F = new double[nw][4]; double[] tdb = new double[nw], mw = new double[nw];
        float[] b0 = new float[64], b1 = new float[64], b2 = new float[64], b3 = new float[64], b4 = new float[192];
        int f = 0;
        for (int w = 0; w < nw; w++) {
            int c = 0, cm = 0;
            while (f < nf && (f * HOP + N / 2) / (double) sr < (w + 1) * PASO) {
                if (c < 64) { b0[c] = cE[f]; b1[c] = sE[f]; b2[c] = tE[f]; b3[c] = fl[f]; c++; for (int j = 0; j < 3; j++) if (mv[f * 3 + j] >= 0) b4[cm++] = mv[f * 3 + j]; }
                f++;
            }
            if (cm >= 8) { Arrays.sort(b4, 0, cm); mw[w] = b4[cm / 2]; } else mw[w] = -1;
            if (c == 0) { F[w] = null; tdb[w] = -200; continue; }
            Arrays.sort(b0, 0, c); Arrays.sort(b1, 0, c); Arrays.sort(b2, 0, c); Arrays.sort(b3, 0, c);
            int q = (int) ((c - 1) * 0.35);
            double ce = b0[q], se = b1[q], te = b2[q];
            F[w][0] = 10 * Math.log10(ce + 1e-12);                 // lo del centro
            F[w][1] = 10 * Math.log10((ce + 1e-12) / (se + 1e-12)); // frente a lo de los lados
            F[w][2] = 10 * Math.log10((ce + 1e-12) / (te + 1e-12)); // qué parte de todo es del centro
            F[w][3] = b3[q];                                         // cuánto cambia lo del centro
            tdb[w] = 10 * Math.log10(te + 1e-12);
        }
        // lo que suena (sin los silencios)
        double tmax = -200; for (double v : tdb) tmax = Math.max(tmax, v);
        int live = 0; for (int w = 0; w < nw; w++) if (F[w] != null && tdb[w] > tmax - 45) live++;
        if (live < 24 || tmax < -90) { ultima = "casi en silencio"; return null; }
        double[] med = new double[4], sp = new double[4];
        double[] col = new double[live];
        double bajo = 0;
        for (int k = 0; k < 4; k++) {
            int c = 0; for (int w = 0; w < nw; w++) if (F[w] != null && tdb[w] > tmax - 45) col[c++] = F[w][k];
            Arrays.sort(col);
            med[k] = col[live / 2]; sp[k] = Math.max(k == 3 ? 1e-6 : 1.5, col[(int) (live * 0.9)] - col[(int) (live * 0.1)]);
            if (k == 2) bajo = col[(int) (live * 0.15)];
        }
        // (en mono, o casi: en la banda de la voz casi todo es del centro, y también donde menos —se mira el 15 % de abajo:
        // en una canción en estéreo que canta casi todo el rato, lo normal puede ser casi todo voz, pero donde no canta no—,
        // y no hay con qué comparar; y sin contraste, tampoco)
        if (med[2] > -2.5 && bajo > -6) { ultima = String.format(java.util.Locale.US, "casi mono (centro %.1f dB, %.1f dB donde menos)", med[2], bajo); return null; }
        if (sp[0] < 4 && sp[2] < 3) { ultima = String.format(java.util.Locale.US, "sin contraste (%.1f dB, %.1f dB)", sp[0], sp[2]); return null; }
        // la nota de cada cuarto: cada medida frente a lo normal en la canción
        double[] sc = new double[nw];
        for (int w = 0; w < nw; w++) {
            if (F[w] == null || tdb[w] <= tmax - 45) { sc[w] = -1; continue; }
            double s = 0; for (int k = 0; k < 4; k++) s += Math.max(-1.5, Math.min(1.5, (F[w][k] - med[k]) / sp[k]));
            sc[w] = s / 4;
        }
        double thr = otsu(sc);
        float[] v = new float[nw];
        boolean on = false;
        for (int w = 0; w < nw; w++) {
            if (!on && sc[w] >= thr) on = true; else if (on && sc[w] < thr - 0.08) on = false;
            v[w] = on ? 1 : 0;
        }
        // (huecos de menos de medio segundo dentro de una frase: sigue cantando; islas de menos de medio segundo: no)
        rellena(v, 0, 2); rellena(v, 1, 2);
        int nv = 0; for (float x : v) if (x > 0) nv++;
        // (¿se mueve de tono como una voz? lo que «canta» frente a lo que no, si hay de los dos para comparar)
        double[] mOn = new double[nw], mOff = new double[nw]; int non = 0, noff = 0;
        for (int w = 0; w < nw; w++) { if (mw[w] < 0 || sc[w] == -1) continue; if (v[w] > 0) mOn[non++] = mw[w]; else mOff[noff++] = mw[w]; }
        double mon = -1, moff = -1, coc = Double.NaN;
        if (non >= 12 && noff >= 12) {
            Arrays.sort(mOn, 0, non); Arrays.sort(mOff, 0, noff); mon = mOn[non / 2]; moff = mOff[noff / 2];
            coc = mon / Math.max(1e-9, moff);
        }
        String mueve = Double.isNaN(coc) ? "" : String.format(java.util.Locale.US, " · se mueve %.1f ‰ frente a %.1f ‰ (×%.2f)", mon * 1000, moff * 1000, coc);
        if (!Double.isNaN(coc) && coc < MUEVE) {
            ultima = String.format(java.util.Locale.US, "no parece una voz (lo del centro no se mueve de tono como una voz%s; marcaba %.0f %%)", mueve, 100.0 * nv / nw);
            return null;
        }
        ultima = String.format(java.util.Locale.US, "canta %.0f %% · corte %.2f · centro %.1f dB (±%.1f, %.1f dB donde menos) · nivel ±%.1f dB%s", 100.0 * nv / nw, thr, med[2], sp[2] / 2, bajo, sp[0] / 2, mueve);
        return v;
    }

    /**
     * 8.4 beta 3 · Dónde canta, sabiéndolo de verdad: con la voz ya separada (la del karaoke), su nivel cada PASO segundos
     * (dB). Canta donde la voz suena a menos de 20 dB de lo fuerte que canta en la canción (lo que deja el separador cuando no
     * canta va mucho más bajo). todo a 0 si no canta (una instrumental: lo fuerte de su «voz», por debajo de -38 dB).
     */
    static float[] vozSeparada(double[] db) {
        int n = db == null ? 0 : db.length;
        if (n < 24) { ultima = "voz separada: muy corta"; return null; }
        double[] y = db.clone(); Arrays.sort(y);
        double alto = y[(int) (n * 0.95)];
        if (alto < -38) { ultima = String.format(java.util.Locale.US, "voz separada: no canta (%.0f dB)", alto); return new float[n]; }
        double corte = Math.max(alto - 20, -48);
        float[] v = new float[n];
        boolean on = false;
        for (int w = 0; w < n; w++) {
            if (!on && db[w] >= corte) on = true; else if (on && db[w] < corte - 3) on = false;
            v[w] = on ? 1 : 0;
        }
        rellena(v, 0, 3); rellena(v, 1, 2);
        int nv = 0; for (float x : v) if (x > 0) nv++;
        ultima = String.format(java.util.Locale.US, "voz separada: canta %.0f %% (corte %.0f dB)", 100.0 * nv / n, corte);
        return v;
    }

    /** Quita los tramos de valor val más cortos que min pasos que quedan entre dos del otro valor. */
    static void rellena(float[] v, float val, int min) {
        int n = v.length, a = 0;
        while (a < n) {
            if (v[a] != val) { a++; continue; }
            int b = a; while (b < n && v[b] == val) b++;
            if (b - a < min && a > 0 && b < n) for (int k = a; k < b; k++) v[k] = 1 - val;
            a = b;
        }
    }

    /** El corte que mejor separa las notas x (de -1,5 a 1,5; las de -1 exacto no cuentan) en dos grupos (Otsu). */
    static double otsu(double[] x) {
        final int NB = 60; int[] h = new int[NB]; int tot = 0;
        for (double v : x) { if (v == -1) continue; int b = (int) Math.max(0, Math.min(NB - 1, (v + 1.5) / 3 * NB)); h[b]++; tot++; }
        if (tot == 0) return 0.25;
        double sum = 0; for (int b = 0; b < NB; b++) sum += (b + 0.5) * h[b];
        double sB = 0, wB = 0, best = -1; int bt = NB / 2;
        for (int b = 0; b < NB; b++) {
            wB += h[b]; if (wB == 0) continue;
            double wF = tot - wB; if (wF == 0) break;
            sB += (b + 0.5) * h[b];
            double mB = sB / wB, mF = (sum - sB) / wF, v = wB * wF * (mB - mF) * (mB - mF);
            if (v > best) { best = v; bt = b; }
        }
        return (bt + 1) * 3.0 / NB - 1.5;
    }

    /** Cuánto canta de t0 a t1 (s de la canción) según el mapa v: de 0 a 1; -1 si no se sabe. */
    static double canta(float[] v, double t0, double t1) {
        if (v == null) return -1;
        int a = (int) Math.floor(t0 / PASO), b = (int) Math.ceil(t1 / PASO);
        a = Math.max(0, a); b = Math.min(v.length, b);
        if (b <= a) return 0;
        double m = 0; for (int k = a; k < b; k++) m += v[k];
        return m / (b - a);
    }

    // ------------------------------------------------------------------ los acordes
    static final String[] NOTA = { "Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si" };
    /** El nombre de un acorde (0–11 mayor de Do a Si, 12–23 menor): «La m», «Do»… («?» si no se sabe). */
    static String nombre(int k) { return k < 0 || k > 23 ? "?" : NOTA[k % 12] + (k >= 12 ? " m" : ""); }

    /**
     * El acorde de cada golpe (0–11 mayor, 12–23 menor; -1 donde no hay notas), por las notas de cada golpe (chroma,
     * 12 valores normalizados o null): el que más se parece a sus notas, con un precio por cambiar (así una nota de paso
     * no cambia el acorde).
     */
    static byte[] acordes(double[][] chroma) {
        int n = chroma.length;
        byte[] out = new byte[n];
        if (n == 0) return out;
        double[][] T = new double[24][12];
        for (int r = 0; r < 12; r++) {
            T[r][r] = 1; T[r][(r + 4) % 12] = 0.75; T[r][(r + 7) % 12] = 0.8;
            T[12 + r][r] = 1; T[12 + r][(r + 3) % 12] = 0.75; T[12 + r][(r + 7) % 12] = 0.8;
        }
        for (double[] t : T) { double nn = 0; for (double v : t) nn += v * v; nn = Math.sqrt(nn); for (int k = 0; k < 12; k++) t[k] /= nn; }
        final double SW = 0.2;
        double[] D = new double[24], E = new double[24];
        int[][] from = new int[n][24];
        for (int j = 0; j < n; j++) {
            double[] ch = chroma[j];
            double bestPrev = -1e18; int bp = 0;
            if (j > 0) for (int c = 0; c < 24; c++) if (D[c] > bestPrev) { bestPrev = D[c]; bp = c; }
            for (int c = 0; c < 24; c++) {
                double s = 0;
                if (ch != null) for (int k = 0; k < 12; k++) s += ch[k] * T[c][k];
                if (j == 0) { E[c] = s; continue; }
                double stay = D[c], move = bestPrev - SW;
                if (stay >= move) { E[c] = s + stay; from[j][c] = c; } else { E[c] = s + move; from[j][c] = bp; }
            }
            System.arraycopy(E, 0, D, 0, 24);
        }
        int c = 0; for (int k = 1; k < 24; k++) if (D[k] > D[c]) c = k;
        for (int j = n - 1; j >= 0; j--) { out[j] = (byte) (chroma[j] == null ? -1 : c); c = from[j][c]; }
        return out;
    }

    // ------------------------------------------------------------------ 9.0 · la red que oye si canta
    /**
     * 9.0 · Dónde canta, también en las canciones en mono o casi (mucho reguetón, trap o grabaciones de antes), donde [voz]
     * no tiene dos lados que comparar: una red pequeña que ha aprendido a oír voces con trozos de música de licencia libre
     * (dónde cantaba cada uno se lo dijo su voz separada, con el mismo modelo del karaoke) y con voces de unos puestas sobre
     * la música de otros. Oye la canción en un solo canal a 11 025 Hz, en unas bandas como las del oído, cada 46 ms, y dice
     * cada [CADA] segundos cuánto cree que canta (más de 0, que sí). Lo que sabe va aparte (res/raw/nova_canta.bin): cada
     * tabla, su tamaño de paso y sus números de 16 bits.
     */
    static final class Red {
        static final int SR = 11025, N = 1024, HOP = 512;
        static final double CADA = 4.0 * HOP / SR;
        private static final int TROZO = 1280, ORILLA = 128;   // (se oye por trozos de un minuto, con lo de al lado: lo mismo que de una vez y sin gastar memoria)
        final int B; private final int D, K, F3; private final int[] c = new int[3], dil;
        private final float[] ban, w1, b1, w2, b2, w3, b3, wd, bd, sal; private final float[][] ta, tb, to;
        private final int[] de; private final float[][] mel; private final double[] win = new double[N];

        Red(java.io.InputStream en) throws java.io.IOException {
            java.io.DataInputStream d = new java.io.DataInputStream(new java.io.BufferedInputStream(en));
            if (d.readInt() != 0x4E434131) throw new java.io.IOException("no es la red");
            B = d.readInt(); for (int i = 0; i < 3; i++) c[i] = d.readInt(); D = d.readInt(); K = d.readInt(); dil = new int[d.readInt()]; for (int i = 0; i < dil.length; i++) dil[i] = d.readInt();
            double lo = d.readInt(), hi = d.readInt(); int f = B; for (int i = 0; i < 3; i++) f = (f + 1) / 2; F3 = f;
            ban = tabla(d, B); w1 = tabla(d, 15 * c[0]); b1 = tabla(d, c[0]); w2 = tabla(d, 9 * c[0] * c[1]); b2 = tabla(d, c[1]); w3 = tabla(d, 9 * c[1] * c[2]); b3 = tabla(d, c[2]);
            wd = tabla(d, F3 * c[2] * D); bd = tabla(d, D); ta = new float[dil.length][]; tb = new float[dil.length][]; to = new float[dil.length][];
            for (int i = 0; i < dil.length; i++) { ta[i] = tabla(d, K * D); tb[i] = tabla(d, D * D); to[i] = tabla(d, D); }
            sal = tabla(d, D + 1);
            // (las bandas: triángulos repartidos como oye el oído, cada uno suma 1)
            for (int i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / N);
            double a = 2595 * Math.log10(1 + lo / 700), z = 2595 * Math.log10(1 + hi / 700); double[] e = new double[B + 2];
            for (int i = 0; i < B + 2; i++) e[i] = 700 * (Math.pow(10, (a + (z - a) * i / (B + 1)) / 2595) - 1);
            de = new int[B]; mel = new float[B][];
            for (int b = 0; b < B; b++) {
                double[] w = new double[N / 2 + 1]; double s = 0; int p = -1, u = -1;
                for (int k = 0; k <= N / 2; k++) { double fr = (double) k * SR / N, v = Math.max(0, Math.min((fr - e[b]) / (e[b + 1] - e[b]), (e[b + 2] - fr) / (e[b + 2] - e[b + 1]))); w[k] = v; s += v; }
                if (s < 1e-6) { w[(int) Math.rint(e[b + 1] * N / SR)] = 1; s = 1; for (int k = 0; k <= N / 2; k++) if (w[k] < 1) w[k] = 0; }
                for (int k = 0; k <= N / 2; k++) if (w[k] > 0) { if (p < 0) p = k; u = k; }
                de[b] = p; mel[b] = new float[u - p + 1]; for (int k = p; k <= u; k++) mel[b][k - p] = (float) (w[k] / s);
            }
        }

        private static float[] tabla(java.io.DataInputStream d, int n) throws java.io.IOException {
            if (d.readInt() != n) throw new java.io.IOException("la red no encaja"); float paso = d.readFloat(); float[] x = new float[n]; for (int i = 0; i < n; i++) x[i] = d.readShort() * paso; return x;
        }

        /** Las bandas de una canción (un canal, a 11 025 Hz): lo que suena cada [B] cada 46 ms, en logaritmo; una detrás de otra. Con ellas se oye si canta ([oye]) y se busca su estribillo ([coro]). */
        float[] bandas(float[] x) { int T = (x.length - N) / HOP + 1; return x.length < N || T < 8 ? new float[0] : bandas(x, T); }
        private float[] bandas(float[] x, int T) {
            float[] o = new float[T * B]; double[] re = new double[N], im = new double[N], p = new double[N / 2 + 1];
            // (dos trozos en cada transformada: uno por la parte real y otro por la imaginaria)
            for (int t = 0; t < T; t += 2) {
                int a = t * HOP, b = a + HOP; boolean dos = t + 1 < T;
                for (int i = 0; i < N; i++) { re[i] = x[a + i] * win[i]; im[i] = dos ? x[b + i] * win[i] : 0; }
                NovaRemix.fft(re, im);
                for (int q = 0; q < (dos ? 2 : 1); q++) {
                    for (int k = 0; k <= N / 2; k++) {
                        int j = (N - k) % N; double r, s;
                        if (q == 0) { r = (re[k] + re[j]) / 2; s = (im[k] - im[j]) / 2; } else { r = (im[k] + im[j]) / 2; s = (re[j] - re[k]) / 2; }
                        p[k] = r * r + s * s;
                    }
                    for (int y = 0; y < B; y++) { double s = 1e-5; float[] m = mel[y]; for (int k = 0; k < m.length; k++) s += m[k] * p[de[y] + k]; o[(t + q) * B + y] = (float) Math.log(s); }
                }
            }
            return o;
        }

        private static float[] conv(float[] x, int T, int F, int C, float[] w, int kt, int kf, int O, float[] b, int st, int sf) {
            int To = (T + st - 1) / st, Fo = (F + sf - 1) / sf, pt = Math.max(0, (To - 1) * st + kt - T) / 2, pf = Math.max(0, (Fo - 1) * sf + kf - F) / 2;
            float[] y = new float[To * Fo * O], a = new float[O];
            for (int t = 0, q = 0; t < To; t++) for (int f = 0; f < Fo; f++, q += O) {
                System.arraycopy(b, 0, a, 0, O);
                for (int i = 0; i < kt; i++) {
                    int u = t * st - pt + i; if (u < 0 || u >= T) continue;
                    for (int j = 0; j < kf; j++) {
                        int v = f * sf - pf + j; if (v < 0 || v >= F) continue;
                        int p = (u * F + v) * C, r = (i * kf + j) * C * O;
                        for (int k = 0; k < C; k++, r += O) { float z = x[p + k]; if (z == 0) continue; for (int m = 0; m < O; m++) a[m] += z * w[r + m]; }
                    }
                }
                for (int m = 0; m < O; m++) y[q + m] = a[m] > 0 ? a[m] : 0;
            }
            return y;
        }

        /** y = x · w + b, y nada por debajo de 0 (x: T × I, w: I × O). */
        private static float[] junta(float[] x, int T, int I, float[] w, int O, float[] b) { return conv(x, T, 1, I, w, 1, 1, O, b, 1, 1); }

        /** Cuánto cree que canta (más de 0, que sí), cada [CADA] segundos. x: un canal, a 11 025 Hz. */
        float[] oye(float[] x) { return deBandas(bandas(x)); }
        /** Lo mismo, con sus bandas ya hechas. */
        float[] deBandas(float[] o) {
            int T = o.length / B; if (T == 0) return new float[0]; int S = (T + 3) / 4; double med = 0; for (float v : o) med += v; float m = (float) (med / o.length); float[] y = new float[S];
            for (int a = 0; a < 4 * S; a += TROZO) {
                int i0 = Math.max(0, a - ORILLA), i1 = Math.min(4 * S, a + TROZO + ORILLA), t = i1 - i0; float[] z = new float[t * B];
                // (al final, si faltan trocitos para un paso entero, se repite el último)
                for (int i = 0; i < t; i++) { int f = Math.min(T - 1, i0 + i) * B; for (int b = 0; b < B; b++) z[i * B + b] = (o[f + b] - m) * 0.5f + ban[b]; }
                z = conv(z, t, B, 1, w1, 3, 5, c[0], b1, 1, 2); int f = (B + 1) / 2;
                z = conv(z, t, f, c[0], w2, 3, 3, c[1], b2, 2, 2); t = (t + 1) / 2; f = (f + 1) / 2;
                z = conv(z, t, f, c[1], w3, 3, 3, c[2], b3, 2, 2); t = (t + 1) / 2;
                z = junta(z, t, F3 * c[2], wd, D, bd); float[] h = new float[t * D];
                for (int q = 0; q < dil.length; q++) {
                    float[] w = ta[q]; Arrays.fill(h, 0);
                    for (int k = 0; k < K; k++) { int s = (k - K / 2) * dil[q]; for (int i = Math.max(0, -s); i < Math.min(t, t - s); i++) for (int j = 0; j < D; j++) h[i * D + j] += z[(i + s) * D + j] * w[k * D + j]; }
                    float[] g = junta(h, t, D, tb[q], D, to[q]); for (int i = 0; i < g.length; i++) z[i] += g[i];
                }
                for (int i = a / 4; i < Math.min(S, (a + TROZO) / 4); i++) { float s = sal[D]; for (int j = 0; j < D; j++) s += z[(i - i0 / 4) * D + j] * sal[j]; y[i] = s; }
            }
            return y;
        }
    }

    /** Dónde canta una canción, en tramos (ver [tramos]). */
    static int[] canta(Red red, float[] l, float[] r, int sr) { return tramos(oido(red, l, r, sr)); }
    /** Cada cuánto se mira [boca] (s). */
    static final double BOCA = 256 / 11025.0;
    /**
     * 9.0 beta 4 · Lo fuerte que suena, cada [BOCA] segundos, donde va la voz: en el centro y de 300 a 3400 Hz (de medio en medio dB desde −120). La red
     * sabe si alguien canta, pero no ve lo corto: a quien no para, le ve cantando todo el rato. Aquí se ven los huecos entre una palabra y la siguiente.
     */
    static byte[] boca(float[] l, float[] r, int sr) {
        final int h = Math.max(1, (int) Math.round(BOCA * sr)), n = r == null ? l.length : Math.min(l.length, r.length); byte[] o = new byte[n / h];
        // (dos filtros seguidos, para el centro y para lo que solo está a los lados)
        double[] g = filtro(300, sr, true), a = filtro(3400, sr, false); double[][] z = new double[2][4]; double[] e = new double[2];
        for (int i = 0, k = 0; k < o.length; k++) {
            e[0] = e[1] = 0;
            for (int j = 0; j < h; j++, i++) for (int c = 0; c < (r == null ? 1 : 2); c++) {
                double x = r == null ? l[i] : c == 0 ? (l[i] + r[i]) / 2.0 : (l[i] - r[i]) / 2.0; double[] w = z[c];
                double y = g[0] * x + w[0]; w[0] = g[1] * x - g[3] * y + w[1]; w[1] = g[2] * x - g[4] * y; x = y; y = a[0] * x + w[2]; w[2] = a[1] * x - a[3] * y + w[3]; w[3] = a[2] * x - a[4] * y; e[c] += y * y;
            }
            double v = 10 * Math.log10(Math.max(e[0] - e[1], 0.03 * e[0]) / h + 1e-12); o[k] = (byte) Math.max(0, Math.min(255, Math.round(2 * (v + 120))));
        }
        return o;
    }
    /** Un filtro suave (12 dB por octava) que deja pasar lo de encima o lo de debajo de f. */
    private static double[] filtro(double f, int sr, boolean encima) {
        double w = 2 * Math.PI * Math.min(f, sr * 0.45) / sr, c = Math.cos(w), al = Math.sin(w) / Math.sqrt(2), a0 = 1 + al, b = encima ? (1 + c) / 2 : (1 - c) / 2;
        return new double[] { b / a0, (encima ? -2 : 2) * b / a0, b / a0, -2 * c / a0, (1 - al) / a0 };
    }

    /** Los dos lados, en uno. */
    static float[] mono(float[] l, float[] r) { int n = r == null ? l.length : Math.min(l.length, r.length); float[] m = new float[n]; for (int i = 0; i < n; i++) m[i] = r == null ? l[i] : (l[i] + r[i]) / 2; return m; }
    /** Cuánto cree que canta (más de 0, que sí), cada [Red.CADA] segundos: lo que oye la red y, si las dos voces de los lados dejan sacar la del centro, lo que dice esa también cuenta. */
    static float[] oido(Red red, float[] l, float[] r, int sr) { return oido(red, red.bandas(mono(l, r)), l, r, sr); }
    /** Lo mismo, con sus bandas ya hechas. */
    static float[] oido(Red red, float[] bandas, float[] l, float[] r, int sr) {
        float[] s = red.deBandas(bandas), v = voz(l, r, sr);
        if (v != null) for (int i = 0; i < s.length; i++) s[i] += v[Math.min(v.length - 1, (int) ((i + 0.5) * Red.CADA / PASO))] > 0 ? CENTRO : -CENTRO;
        return s;
    }
    static final float CENTRO = 1.5f;
    /** Lo seguro que es que canta (de 0 a 1), de lo que ha oído: medido con canciones de verdad, por debajo de -3 casi siempre es un respiro y por encima de 2 casi nunca. */
    static float[] seguro(float[] oido) { float[] p = new float[oido.length]; for (int i = 0; i < p.length; i++) p[i] = (float) (1 / (1 + Math.exp(-(oido[i] + 0.6) / 0.9))); return p; }
    /** Lo mismo, para guardarlo con su análisis: una letra por medida, de la A (seguro que no) a la P (seguro que sí). */
    static String letras(float[] p) { StringBuilder b = new StringBuilder(p.length); for (float v : p) b.append((char) ('A' + Math.max(0, Math.min(15, Math.round(v * 15))))); return b.toString(); }
    /** (null: no se sabe) */
    static float[] deLetras(String s) { if (s == null || s.isEmpty()) return null; float[] p = new float[s.length()]; for (int i = 0; i < p.length; i++) p[i] = Math.max(0, Math.min(15, s.charAt(i) - 'A')) / 15f; return p; }
    /** Un mapa de medidas cada PASO segundos (como el de [voz]), en tramos. */
    static int[] deMapa(float[] v) {
        int[] t = new int[v.length + 1]; int k = 0;
        for (int i = 0; i < v.length; ) { if (v[i] <= 0) { i++; continue; } int j = i; while (j < v.length && v[j] > 0) j++; t[k++] = (int) Math.round(i * PASO * 10); t[k++] = (int) Math.round(j * PASO * 10); i = j; }
        return Arrays.copyOf(t, k);
    }
    /** Lo que ha oído la red, en tramos: empieza, acaba, empieza, acaba… en décimas de segundo (vacío: no canta en ningún sitio). */
    static int[] tramos(float[] oye) {
        int n = oye.length; if (n == 0) return new int[0];
        // (para empezar a cantar hace falta estar seguro; para seguir, no tanto. Y un respiro dentro de una frase no es callarse, ni un golpe suelto cantar)
        float[] v = new float[n]; boolean on = false;
        int o = (int) (ORILLA / Red.CADA);
        for (int i = 0; i < n; i++) { if (!on && oye[i] > EMPIEZA) on = true; else if (on && oye[i] < (i < o || i >= n - o ? SIGUE_ORILLA : SIGUE)) on = false; v[i] = on ? 1 : 0; }
        rellena(v, 0, 3); rellena(v, 1, 3);
        int[] t = new int[n + 1]; int k = 0;
        for (int i = 0; i < n; ) { if (v[i] == 0) { i++; continue; } int j = i; while (j < n && v[j] > 0) j++; t[k++] = (int) Math.round(i * Red.CADA * 10); t[k++] = (int) Math.round(j * Red.CADA * 10); i = j; }
        return Arrays.copyOf(t, k);
    }
    static final float EMPIEZA = 0.3f, SIGUE = -1.1f;
    /** En los primeros y en los últimos segundos, que es donde se juntan dos canciones, la duda cuenta como voz: es peor que canten dos a la vez que juntarlas un poco menos. */
    static final float ORILLA = 25, SIGUE_ORILLA = -2.5f;
    /** Los tramos, como los quiere el remix: una medida cada PASO segundos, 1 donde canta y 0 donde no. */
    static float[] deTramos(int[] t, double dur) {
        float[] v = new float[Math.max(1, (int) (dur / PASO))];
        for (int i = 0; i + 1 < t.length; i += 2) for (int w = Math.max(0, (int) Math.round(t[i] / 10.0 / PASO)); w < Math.min(v.length, (int) Math.round(t[i + 1] / 10.0 / PASO)); w++) v[w] = 1;
        int nv = 0; for (float x : v) if (x > 0) nv++;
        ultima = String.format(java.util.Locale.US, "canta %.0f %% (oído)", 100.0 * nv / v.length); return v;
    }

    // ------------------------------------------------------------------ 9.0 beta 2 · el estribillo
    /**
     * 9.0 beta 2 · Dónde está el estribillo: lo que se canta igual varias veces. De cada momento se mira cómo se mueve el sonido (sus bandas, sin
     * lo alto que suena ni lo que no cambia: quedan las sílabas) y en qué otros momentos se mueve igual. Una estrofa nueva sobre la misma música no
     * se parece a la de antes; el estribillo, cada vez que vuelve, mucho. Es el trozo cantado que más se repite; sus veces, los sitios donde vuelve
     * a sonar entero; y empieza donde empieza a repetirse o, si lo de delante también se repite, donde más sube lo fuerte.
     *
     * b: sus bandas ([Red.bandas]); p: lo seguro que es que canta ([seguro]). Devuelve sus veces en décimas de segundo (empieza, acaba, empieza,
     * acaba…); vacío: no tiene, o no está claro.
     */
    static int[] coro(float[] b, float[] p) { int T = b.length / Coro.B / 2; return T * Coro.DT < 40 || T * Coro.DT > 600 || p == null || p.length == 0 ? new int[0] : new Coro(b, p, T).busca(); }

    private static final class Coro {
        /** Las bandas que hay y las que se miran (las de la voz), cada cuánto (s) y cada cuántos pasos se busca (luego, los bordes se miran paso a paso). */
        static final int B = 48, DE = 6, K = 40, G = 4; static final double DT = 2.0 * Red.HOP / Red.SR;
        /** Se comparan trozos de [VENTANA] s que estén a más de [LEJOS] s; se parecen desde [IGUAL] (lo que no tiene que ver, por debajo de 0,3; el mismo estribillo, de 0,6 a 0,95); lo que dura uno normal. */
        static final double VENTANA = 6, LEJOS = 8, IGUAL = 0.45, LARGO = 14;
        final int T, M; final float[] f, p; final double[] pot, alto, canta;

        Coro(float[] b, float[] p, int T) {
            this.T = T; this.p = p; M = T / G; float[] x = new float[T * K]; alto = new double[T + 1];
            for (int t = 0; t < T; t++) {
                double m = 0, e = 0; for (int k = 0; k < K; k++) { float v = (b[2 * t * B + DE + k] + b[(2 * t + 1) * B + DE + k]) / 2; x[t * K + k] = v; m += v; } m /= K; for (int k = 0; k < K; k++) x[t * K + k] -= m;
                for (int k = 0; k < 2 * B; k++) e += Math.exp(b[2 * t * B + k]); alto[t + 1] = alto[t] + e / (2 * B);
            }
            // (y sin lo que no cambia: lo de tres segundos alrededor)
            f = new float[T * K]; int n = (int) Math.round(3 / DT); double[] s = new double[K]; int a = 0, z = 0;
            for (int t = 0; t < T; t++) { int i0 = Math.max(0, t - n / 2), i1 = Math.min(T, t - n / 2 + n); for (; z < i1; z++) for (int k = 0; k < K; k++) s[k] += x[z * K + k]; for (; a < i0; a++) for (int k = 0; k < K; k++) s[k] -= x[a * K + k]; for (int k = 0; k < K; k++) f[t * K + k] = (float) (x[t * K + k] - s[k] / (z - a)); }
            pot = new double[T + 1]; for (int t = 0; t < T; t++) { double e = 0; for (int k = 0; k < K; k++) e += f[t * K + k] * f[t * K + k]; pot[t + 1] = pot[t] + e; }
            // (cuánto se canta alrededor: unos metales se parecen a una voz a ratos; una voz, todo el rato)
            canta = new double[M]; int w = 2 * G * 2; for (int i = 0; i < M; i++) { int i0 = Math.max(0, 2 * i - w), i1 = Math.min(p.length, 2 * i + w + 2); double v = 0; for (int k = i0; k < i1; k++) v += p[k]; canta[i] = i1 <= i0 ? 0 : Math.max(0, Math.min(1, (v / (i1 - i0) - 0.55) / 0.3)); }
        }

        /** Lo que se parecen (hasta 1) los n pasos que empiezan en p y los que empiezan en q. */
        double igual(int p, int q, int n) {
            int a = Math.max(0, -Math.min(p, q)), z = Math.min(n, T - Math.max(p, q)); if (z - a < n * 0.6) return 0;
            double s = 0; for (int i = (p + a) * K, j = (q + a) * K, u = (p + z) * K; i < u; i++, j++) s += f[i] * f[j];
            return s / (Math.sqrt((pot[p + z] - pot[p + a]) * (pot[q + z] - pot[q + a])) + 1e-9);
        }

        /** Lo que sube lo fuerte en el paso t (dB): los cuatro segundos de después frente a los de antes. */
        double salto(int t) {
            int k = (int) (4 / DT), a = Math.max(0, t - k), z = Math.min(T, t + k); if (t - a < k / 2 || z - t < k / 2) return 0;
            return Math.max(-6, Math.min(6, 10 * Math.log10((alto[z] - alto[t]) / (z - t) + 1e-9) - 10 * Math.log10((alto[t] - alto[a]) / (t - a) + 1e-9)));
        }

        /** Lo que se canta en el segundo que empieza en el paso t (de 0 a 1). */
        double voz(int t) { double v = 0; int n = 0; for (int i = t / 2; i < Math.min(p.length, t / 2 + 6); i++) if (i >= 0) { v += p[i]; n++; } return n == 0 ? 0 : v / n; }

        int[] busca() {
            // cada momento frente a todos los demás
            final int w = (int) Math.round(VENTANA / DT), h = w / 2, lejos = (int) (LEJOS / DT); float[][] s = new float[M][M]; double[] c = new double[T + 1];
            for (int l = lejos; l < T - w; l++) {
                for (int t = l, i = l * K, j = 0; t < T; t++) { float e = 0; for (int u = i + K; i < u; i++, j++) e += f[i] * f[j]; c[t - l + 1] = c[t - l] + e; }
                for (int i = (l + h + G - 1) / G; i < M; i++) {
                    int k = i * G - l - h; if (k + l + w > T) break; float v = (float) ((c[k + w] - c[k]) / (Math.sqrt((pot[l + k + w] - pot[l + k]) * (pot[k + w] - pot[k])) + 1e-9));
                    int j = Math.min(M - 1, (int) Math.rint((i * G - l) / (double) G)); if (v > s[i][j]) s[i][j] = s[j][i] = v;
                }
            }
            // cuántas otras veces suena lo de cada momento (si se canta)
            double[] n = new double[M], cn = new double[M + 1]; int sep = (int) Math.round(6 / DT / G);
            for (int i = 0; i < M; i++) {
                if (canta[i] > 0) { float[] r = s[i].clone(); while (true) { int j = 0; for (int k = 1; k < M; k++) if (r[k] > r[j]) j = k; if (r[j] < IGUAL) break; n[i] += Math.min(1, (r[j] - IGUAL) / 0.2 + 0.5); for (int k = Math.max(0, j - sep + 1); k < Math.min(M, j + sep); k++) r[k] = 0; } n[i] *= canta[i]; }
                cn[i + 1] = cn[i] + n[i];
            }
            // el trozo que más se repite
            double mejor = 0; int a = 0, d = 0;
            for (int g = 8; g < 46; g += 2) { int e = (int) Math.round(g / DT / G); for (int i = 0; i + e < M; i++) { double v = (cn[i + e] - cn[i]) / e * Math.min(1, g / LARGO) * (1 + 0.12 * Math.max(0, Math.log(g / LARGO) / Math.log(2))); if (v > mejor + 1e-9) { mejor = v; a = i; d = e; } } }
            if (mejor < 0.35) return new int[0];
            // sus otras veces: el trozo entero, en otro sitio
            final int A = a * G, D = d * G, lado = (int) (D * 0.9), of = D / 3; double[] r = new double[T - D * 2 / 3 + of]; for (int u = 0; u < r.length; u++) if (Math.abs(u - of - A) >= lado) r[u] = igual(u - of, A, D);
            int[] v = { A }; while (v.length < 12) { int j = 0; for (int k = 1; k < r.length; k++) if (r[k] > r[j]) j = k; if (r[j] < 0.36) break; v = Arrays.copyOf(v, v.length + 1); v[v.length - 1] = j - of; for (int k = Math.max(0, j - lado); k < Math.min(r.length, j + lado); k++) r[k] = 0; }
            final int m = v.length; if (m < 2) return new int[0]; Arrays.sort(v);
            // hasta dónde llega cada una por delante y por detrás: mientras se siga pareciendo a alguna otra, y al menos la mitad sigan
            int q = (int) Math.round(2 / DT), hq = q / 2, veinte = (int) (20 / DT); int[] ini = new int[m], fin = new int[m]; Arrays.fill(ini, hq); Arrays.fill(fin, D - hq);
            for (int lado2 = 0; lado2 < 2; lado2++) {
                boolean[] viva = new boolean[m]; Arrays.fill(viva, true);
                for (int k = 1; k < veinte; k++) { int u = lado2 == 0 ? hq - k : D - hq + k, quedan = 0; boolean[] si = new boolean[m]; for (int x = 0; x < m; x++) for (int y = x + 1; y < m; y++) if (!(si[x] && si[y]) && igual(v[x] + u - hq, v[y] + u - hq, q) >= 0.4) si[x] = si[y] = true; for (int x = 0; x < m; x++) if (viva[x] &= si[x]) { quedan++; if (lado2 == 0) ini[x] = u; else fin[x] = u; } if (quedan < Math.max(2, (m + 1) / 2)) break; }
            }
            // por dónde empieza: de los sitios donde alguna deja de parecerse, o donde empieza a repetirse más, donde más sube lo fuerte
            double dentro = (cn[a + d] - cn[a]) / d; int g = a + 1; while (g > 0 && (a - g) * G < veinte && n[g - 1] >= 0.5 * dentro) g--;
            int[] sitio = Arrays.copyOf(ini, m + 1); sitio[m] = g * G - A; Arrays.sort(sitio); int e = Integer.MAX_VALUE, antes = Integer.MIN_VALUE / 2; double nota = -1e9; final int cerca = (int) (1.5 / DT), poco = (int) (1.2 / DT);
            for (int u : sitio) {
                if (u > hq || u - antes <= cerca) continue; antes = u; int de = 0; for (int x = 0; x < m; x++) if (ini[x] <= u + (int) (1 / DT)) de++;
                double sube = -1e9; for (int k = -poco; k <= poco; k += 2) { double y = 0; for (int x = 0; x < m; x++) if (de == 0 || ini[x] <= u + (int) (1 / DT)) y += salto(Math.max(0, Math.min(T, v[x] + u + k))); sube = Math.max(sube, y / (de == 0 ? m : de)); }
                sube -= 0.04 * (hq - u) * DT; if (sube > nota) { nota = sube; e = u; }
            }
            int[] o = new int[2 * m]; final int seg = (int) Math.round(1 / DT), hueco = (int) (1.5 / DT);
            for (int x = 0; x < m; x++) {
                int de = Math.max(0, v[x] + (e == Integer.MAX_VALUE ? ini[x] : Math.max(ini[x], e))), a2 = Math.min(T, v[x] + fin[x]);
                // (la música que lleve pegada delante o detrás, y que también se repite, no es del estribillo si no la canta nadie)
                int c0 = de, c1 = a2; while (c0 < c1 - seg && voz(c0) < 0.4) c0++; while (c1 > c0 + seg && voz(c1 - seg) < 0.4) c1--; if (c0 - de >= hueco) de = c0; if (a2 - c1 >= hueco) a2 = c1;
                // (y medio segundo antes, que la primera palabra no se quede fuera)
                o[2 * x] = (int) Math.round(10 * Math.max(0, de * DT - 0.5)); o[2 * x + 1] = (int) Math.round(10 * a2 * DT); if (x > 0) o[2 * x - 1] = Math.min(o[2 * x - 1], o[2 * x]);
            }
            return o;
        }
    }
}
