package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.TreeSet;

/**
 * 9.0 beta 4 · Las partes de una canción, mirando por separado lo que golpea, lo que suena grave, el resto y la voz.
 *
 * NovaRemix.Frases las distingue por lo fuerte que suenan y por sus acordes. En el reguetón y en el pop de ahora todo suena igual de fuerte y los
 * acordes son los mismos cuatro de principio a fin: casi toda la canción le parecía una sola parte, y el remix cortaba los estribillos por la
 * mitad. Lo que sí cambia es quién suena: en la estrofa se va el bajo, antes del estribillo callan los golpes, después no canta nadie. Y el
 * estribillo ya se sabe dónde está, por lo que se canta igual varias veces (NovaEscucha.coro).
 *
 *  - niveles: lo que golpea, lo grave y lo demás, por separado, en cada compás. Se mide una vez, al escucharla, y se guarda con su análisis.
 *  - pon: con eso, dónde canta y su estribillo, parte la canción donde de verdad cambia y le pone nombre a cada parte. Es instantáneo.
 *
 * Si no se sabe dónde está el estribillo, la canción se queda con las partes de siempre. Nada de Android: pruebas/mezcla/partes.sh.
 */
final class NovaPartes {
    private NovaPartes() { }

    // ---------------------------------------------------------------------------------------- lo que suena en cada compás
    /** Las ventanas (muestras a 11 025 Hz): lo que dura cada una y lo que avanza; y de cuántas en cuántas se mira qué es golpe y qué es nota. */
    private static final int N = 1024, SALTO = 512, F = N / 2 + 1, LADO = 8, W = 2 * LADO + 1;
    /**
     * Lo que golpea, lo grave y lo demás en cada compás (tres por compás, de medio en medio dB desde −120). Un golpe suena a la vez en todas las
     * frecuencias y dura poco; una nota, al revés: si en cada punto manda lo que hay a su alrededor en el tiempo o en frecuencia, es de una o del otro.
     */
    static byte[] niveles(float[] x, int sr, double[] barT) {
        final int nb = Math.max(0, barT.length - 1), T = x.length < N ? 0 : (x.length - N) / SALTO + 1; double[][] e = new double[3][nb]; int[] n = new int[nb];
        if (T > 0 && nb > 0) {
            final double hz = sr / (double) N; final int g0 = Math.max(1, (int) Math.round(35 / hz)), g1 = (int) Math.round(160 / hz);
            double[] win = new double[N], re = new double[N], im = new double[N]; double pw = 0; for (int i = 0; i < N; i++) { win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / N); pw += win[i] * win[i]; }
            final double norma = 2 / (N * pw); float[][] fila = new float[32][F]; float[] orden = new float[F * W], fr = new float[W]; int hechas = 0, b = 0;
            for (int t = 0; t < T; t++) {
                // (las que hacen falta por delante)
                for (; hechas < Math.min(T, t + LADO + 1); hechas++) {
                    for (int i = 0; i < N; i++) { re[i] = x[hechas * SALTO + i] * win[i]; im[i] = 0; } NovaRemix.fft(re, im);
                    float[] m = fila[hechas & 31]; for (int k = 0; k < F; k++) m[k] = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                }
                if (t == 0) { float[] v = new float[W]; for (int k = 0; k < F; k++) { for (int i = -LADO; i <= LADO; i++) v[i + LADO] = fila[Math.max(0, Math.min(T - 1, i))][k]; Arrays.sort(v); System.arraycopy(v, 0, orden, k * W, W); } }
                else { float[] sale = fila[Math.max(0, t - 1 - LADO) & 31], entra = fila[Math.min(T - 1, t + LADO) & 31]; for (int k = 0; k < F; k++) cambia(orden, k * W, sale[k], entra[k]); }
                double c = (t * SALTO + N / 2.0) / sr; while (b < nb && barT[b + 1] <= c) b++; if (b >= nb) break; if (c < barT[b]) continue;
                float[] m = fila[t & 31]; double p = 0, g = 0, r = 0; for (int i = -LADO; i <= LADO; i++) fr[i + LADO] = m[Math.max(0, i)]; Arrays.sort(fr);
                for (int k = 0; k < F; k++) {
                    if (k > 0) cambia(fr, 0, m[Math.max(0, k - 1 - LADO)], m[Math.min(F - 1, k + LADO)]); if (k == 0) continue;
                    double q = m[k] * (double) m[k], golpe = fr[LADO] * (double) fr[LADO], nota = orden[k * W + LADO] * (double) orden[k * W + LADO], u = golpe / (golpe + nota + 1e-12);
                    p += q * u; if (k >= g0 && k <= g1) g += q * (1 - u); else if (k > g1) r += q * (1 - u);
                }
                e[0][b] += p * norma; e[1][b] += g * norma; e[2][b] += r * norma; n[b]++;
            }
        }
        byte[] o = new byte[3 * nb]; for (int k = 0; k < nb; k++) for (int z = 0; z < 3; z++) o[3 * k + z] = (byte) Math.max(0, Math.min(255, Math.round(2 * (10 * Math.log10(e[z][k] / Math.max(1, n[k]) + 1e-12) + 120)))); return o;
    }
    /** En la ventana ordenada que empieza en a, sale un valor y entra otro. */
    private static void cambia(float[] v, int a, float sale, float entra) {
        int i = a, z = a + W - 1; while (i < z && v[i] != sale) i++;
        while (i < z && v[i + 1] < entra) { v[i] = v[i + 1]; i++; } while (i > a && v[i - 1] > entra) { v[i] = v[i - 1]; i--; } v[i] = entra;
    }
    static double db(byte[] niv, int k, int cual) { return (niv[3 * k + cual] & 255) / 2.0 - 120; }

    // ---------------------------------------------------------------------------------------- las partes
    /** Lo que cuesta cada parte más; lo que vale empezar una donde empieza el estribillo (y el 60 %, donde acaba), y donde de un compás a otro entra algo. */
    private static final double COSTE = 3, CORO = 5, ENTRA = 1.2;

    /** Le pone a la canción sus partes de verdad (secT, secK), por dónde se puede cortar (cortes) y desde dónde se cuentan sus frases. En su rejilla de siempre. */
    static void pon(NovaRemix.Song s) {
        final int nb = s.bars(); if (nb < 16 || s.niv == null || s.niv.length != 3 * nb || s.coro == null) return;
        // sus estribillos: {cuándo se empieza a cantar, cuándo se acaba}, en compases (al empezar, NovaEscucha.coro deja medio segundo de más)
        ArrayList<double[]> coro = new ArrayList<>();
        for (int i = 0; i + 1 < s.coro.length; i += 2) { double a = compas(s, s.coro[i] / 10.0 + (s.coro[i] > 5 ? 0.5 : 0)), z = Math.min(nb, compas(s, s.coro[i + 1] / 10.0)); if (z - a >= 1.5) coro.add(new double[] { Math.max(0, a), z }); }
        if (coro.isEmpty()) return;
        // cada compás: lo que golpea, lo grave y lo demás (frente a lo que suena cuando suena todo) y lo que se canta
        double[][] f = new double[4][nb];
        for (int z = 0; z < 3; z++) { double[] y = new double[nb]; for (int k = 0; k < nb; k++) y[k] = db(s.niv, k, z); double[] o = y.clone(); Arrays.sort(o); double todo = o[(int) (nb * 0.85)]; for (int k = 0; k < nb; k++) f[z][k] = Math.max(z == 2 ? -14 : -16, Math.min(2, y[k] - todo)) / 4; }
        for (int k = 0; k < nb; k++) f[3][k] = 1.6 * Math.max(0, s.cantaBars(k, k + 1));
        // lo que vale partirla en cada compás
        double[] vale = new double[nb + 1];
        for (int b = 1; b < nb; b++) { double u = 0; for (int z = 0; z < 3; z++) u += Math.max(0, f[z][b] - f[z][b - 1]); vale[b] = ENTRA * Math.min(1, u); }
        for (double[] c : coro) for (int b = 1; b < nb; b++) vale[b] += CORO * (empieza(b - c[0]) + 0.6 * acaba(b - c[1]));
        int[] cut = parte(f, nb, vale); nombra(s, f, cut, coro);
    }
    /** El segundo t, en compases. */
    private static double compas(NovaRemix.Song s, double t) { int n = s.barT.length, k = 0; while (k + 2 < n && s.barT[k + 1] <= t) k++; return k + (t - s.barT[k]) / Math.max(1e-6, s.barT[k + 1] - s.barT[k]); }
    /** Si el «uno» cae d compases después de la primera palabra: puede ser que la palabra vaya delante (hasta tres golpes) o que la voz entre más tarde. */
    private static double empieza(double d) { return d > 0.95 || d < -1.6 ? 0 : d > 0 ? 1 - 0.6 * d : 1 + 0.25 * d - Math.max(0, -1 - d) * 1.2; }
    /** Y si cae d compases después de la última: no puede dejarla a medias; un poco de más, sí. */
    private static double acaba(double d) { return d > 2 || d < -1.1 ? 0 : d > 0.3 ? 1 - 0.45 * (d - 0.3) : d < -0.4 ? Math.max(0, 1 - 1.4 * (-0.4 - d)) : 1; }
    /** Las partes duran 8 o 16 compases; muchas, 4 o 12; pocas, un número impar. */
    private static double largo(int n) { return n % 8 == 0 ? 1.6 : n % 4 == 0 ? 1.2 : n % 2 == 0 ? 0.3 : 0; }

    /** Dónde partirla: que cada parte suene igual de principio a fin, que haya pocas y que empiecen donde vale más (programación dinámica). */
    private static int[] parte(double[][] f, int nb, double[] vale) {
        final int m = f.length; double[][] a = new double[m][nb + 1], c = new double[m][nb + 1]; for (int z = 0; z < m; z++) for (int k = 0; k < nb; k++) { a[z][k + 1] = a[z][k] + f[z][k]; c[z][k + 1] = c[z][k] + f[z][k] * f[z][k]; }
        double[] d = new double[nb + 1]; int[] de = new int[nb + 1]; Arrays.fill(d, 1, nb + 1, -1e18);
        for (int e = 1; e <= nb; e++) for (int b = 0; b < e; b++) {
            int n = e - b; double v = d[b] - COSTE; for (int z = 0; z < m; z++) { double x = a[z][e] - a[z][b]; v -= c[z][e] - c[z][b] - x * x / n; }
            boolean orilla = b == 0 || e == nb; v += (orilla ? 0.8 : largo(n)) - (n < 4 && !orilla ? 2.5 : 0) - (n < 2 ? 2 : 0) - Math.max(0, n - 16) * 0.08 + (e < nb ? vale[e] : 0); if (v > d[e]) { d[e] = v; de[e] = b; }
        }
        int q = 0; for (int e = nb; e > 0; e = de[e]) q++; int[] o = new int[q + 1]; o[q] = nb; for (int e = nb; e > 0; e = de[e]) o[--q] = de[e]; return o;
    }

    private static final int INTRO = NovaRemix.Frases.INTRO, ESTROFA = NovaRemix.Frases.ESTROFA, ESTRIBILLO = NovaRemix.Frases.ESTRIBILLO, SUBIDA = NovaRemix.Frases.SUBIDA, DROP = NovaRemix.Frases.DROP, PUENTE = NovaRemix.Frases.PUENTE, FINAL = NovaRemix.Frases.FINAL;
    private static double media(double[] v, int[] x) { double m = 0; for (int k = x[0]; k < x[1]; k++) m += v[k]; return m / Math.max(1, x[1] - x[0]); }

    /** El nombre de cada parte. */
    private static void nombra(NovaRemix.Song s, double[][] f, int[] cut, ArrayList<double[]> coro) {
        final int nb = s.bars(); ArrayList<int[]> l = new ArrayList<>(); for (int j = 0; j + 1 < cut.length; j++) l.add(new int[] { cut[j], cut[j + 1], -1, 0 });
        // el estribillo: lo que cae dentro de una de sus veces (la 4.ª cifra, cuál)
        for (int[] x : l) for (int v = 0; v < coro.size(); v++) { int d = 0; for (int k = x[0]; k < x[1]; k++) if (k + 0.5 >= coro.get(v)[0] && k + 0.5 < coro.get(v)[1]) d++; if (d >= 0.6 * (x[1] - x[0])) { x[2] = ESTRIBILLO; x[3] = v; } }
        // lo que dura menos de cuatro compases es el final de lo de antes: un parón, un redoble (al principio de la canción, el principio de lo que sigue)
        // (por donde empieza ese final también se puede cortar: ahí ha dejado de sonar algo)
        TreeSet<Integer> cortes = new TreeSet<>(); for (int[] x : l) cortes.add(x[0]);
        for (int j = l.size() - 1; j > 0; j--) { int[] x = l.get(j); if (x[1] - x[0] < 4 && x[2] != ESTRIBILLO) { l.get(j - 1)[1] = x[1]; l.remove(j); } }
        if (l.size() > 1 && l.get(0)[1] < 4 && l.get(0)[2] < 0 && l.get(1)[2] < 0) { cortes.remove(l.get(1)[0]); l.get(1)[0] = 0; l.remove(0); }
        // los trozos de una misma vez, juntos: el estribillo es uno
        for (int j = l.size() - 1; j > 0; j--) { int[] x = l.get(j), y = l.get(j - 1); if (x[2] == ESTRIBILLO && y[2] == ESTRIBILLO && x[3] == y[3]) { y[1] = x[1]; l.remove(j); cortes.remove(x[0]); } }
        // cómo suena cada una frente a sus estribillos (dB): el ritmo (golpes y graves), lo que más le falta de los dos, y todo; y cuánto se canta
        final int n = l.size(); int pri = -1, ult = -1, veces = 0; double g0 = 0, b0 = 0, r0 = 0; double[] rit = new double[n], falta = new double[n], canta = new double[n], todo = new double[n];
        for (int j = 0; j < n; j++) if (l.get(j)[2] == ESTRIBILLO) { if (pri < 0) pri = j; ult = j; veces++; g0 += media(f[0], l.get(j)); b0 += media(f[1], l.get(j)); r0 += media(f[2], l.get(j)); }
        if (veces == 0) return; g0 /= veces; b0 /= veces; r0 /= veces;
        for (int j = 0; j < n; j++) { int[] x = l.get(j); double g = 4 * (media(f[0], x) - g0), b = 4 * (media(f[1], x) - b0); rit[j] = (g + b) / 2; falta[j] = Math.min(g, b); todo[j] = rit[j] + 2 * (media(f[2], x) - r0); canta[j] = media(f[3], x) / 1.6; }
        // el final: lo que queda tras el último estribillo, si es poco, o lo que se queda sin ritmo o sin voz al acabar
        int fin = n; while (fin - 1 > ult && (rit[fin - 1] < -6 || canta[fin - 1] < 0.25 || nb - l.get(fin - 1)[0] <= 8)) fin--; if (ult + 1 < n && nb - l.get(ult + 1)[0] <= 16) fin = ult + 1;
        for (int j = 0; j < n; j++) {
            int[] x = l.get(j); if (x[2] >= 0) continue; int c = x[1] - x[0]; boolean antes = j + 1 < n && l.get(j + 1)[2] == ESTRIBILLO, sola = j > 0 && l.get(j - 1)[2] == ESTRIBILLO;
            if (j >= fin) x[2] = FINAL;
            else if (j < pri && (canta[j] < 0.35 && (j == 0 || l.get(j - 1)[2] == INTRO) || j == 0 && c <= 8 && rit[j] < -8)) x[2] = INTRO;
            else if (canta[j] < 0.25 && todo[j] >= -3) x[2] = DROP;
            else if (antes && !sola && j > 0 && c <= 8 && (falta[j] < -4 || rit[j] < rit[j - 1] - 3)) x[2] = SUBIDA;
            else if (j > pri && j < ult && (canta[j] < 0.35 || rit[j] < -6 && rit[j] < estrofa(l, rit, canta, pri) - 3)) x[2] = PUENTE;
            else x[2] = ESTROFA;
        }
        // (dos seguidas con el mismo nombre son la misma parte; por donde se juntan, se puede cortar)
        for (int j = l.size() - 1; j > 0; j--) if (l.get(j)[2] == l.get(j - 1)[2] && l.get(j)[2] != ESTRIBILLO) { l.get(j - 1)[1] = l.get(j)[1]; l.remove(j); }
        s.secT = new double[l.size()]; s.secK = new byte[l.size()]; for (int j = 0; j < l.size(); j++) { s.secT[j] = s.barT[l.get(j)[0]]; s.secK[j] = (byte) l.get(j)[2]; }
        s.cortes = new double[cortes.size()]; int i = 0; for (int k : cortes) s.cortes[i++] = s.barT[k];
        // sus frases, contadas desde su primer estribillo
        for (int[] x : l) if (x[2] == ESTRIBILLO) { int k = x[0] % 16; s.phT = s.barT[k]; s.phase8 = k % 8; s.phase16 = k; break; }
    }

    /** El ritmo que lleva una estrofa suya: la primera que se canta antes del estribillo. */
    private static double estrofa(ArrayList<int[]> l, double[] rit, double[] canta, int pri) { double m = 0; int n = 0; for (int j = 0; j < pri; j++) if (canta[j] >= 0.5 && l.get(j)[2] != INTRO) { m += rit[j]; n++; } return n == 0 ? 0 : m / n; }
}
