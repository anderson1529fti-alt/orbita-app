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
}
