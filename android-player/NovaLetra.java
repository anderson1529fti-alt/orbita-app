package __PACKAGE__;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 8.4 beta 9 · La letra del karaoke, cuadrada con la canción que suena y palabra a palabra.
 *
 * La letra con tiempos (LRC) a veces es de otra versión de la canción (con más intro, o la del vídeo): empieza la música y
 * la letra va por delante o por detrás. Aquí se mira cuándo canta de verdad (en su voz separada) y se busca cuánto hay
 * que mover la letra entera para que sus versos caigan donde canta. Y dentro de cada verso, cuándo empieza cada palabra:
 * las palabras avanzan solo mientras canta (no en los silencios), cada una según sus sílabas.
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/letra.sh).
 */
public final class NovaLetra {
    /** Una medida cada 100 ms. */
    public static final double PASO = 0.1;
    private NovaLetra() { }

    /**
     * Lo fuerte que canta (dB), de su voz separada (mono, 16 bits, a sr): una medida por PASO. Solo hasta hasta muestras
     * (lo que ya está escrito, si aún se separa).
     */
    public static double[] fuerza(File voz, int sr, long hasta) throws IOException {
        int paso = (int) Math.round(sr * PASO);
        long tot = Math.min(hasta, voz.length() / 2);
        int n = (int) Math.max(0, tot / paso);
        double[] db = new double[n];
        byte[] b = new byte[paso * 2];
        try (InputStream in = new BufferedInputStream(new FileInputStream(voz), 1 << 16)) {
            for (int k = 0; k < n; k++) {
                int got = 0;
                while (got < b.length) { int r = in.read(b, got, b.length - got); if (r <= 0) break; got += r; }
                double e = 0; int m = got / 2;
                for (int i = 0; i < m; i++) { double v = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768.0; e += v * v; }
                db[k] = 10 * Math.log10(e / Math.max(1, m) + 1e-12);
            }
        }
        return db;
    }

    /** Cuándo canta (una medida por PASO), de lo fuerte que canta: lo que queda por encima del corte entre «canta» y «calla». */
    public static boolean[] canta(double[] db) {
        int n = db.length; boolean[] a = new boolean[n];
        if (n == 0) return a;
        double[] s = db.clone(); java.util.Arrays.sort(s);
        double lo = s[(int) (n * 0.02)], hi = s[(int) Math.min(n - 1, n * 0.98)];
        // (el corte que mejor separa los dos grupos, el de cantar y el de callar)
        double corte = hi - 20, mejor = -1;
        for (double th = lo; th < hi; th += 0.5) {
            double w0 = 0, m0 = 0, w1 = 0, m1 = 0;
            for (double v : db) { if (v < th) { w0++; m0 += v; } else { w1++; m1 += v; } }
            if (w0 == 0 || w1 == 0) continue;
            m0 /= w0; m1 /= w1;
            double var = w0 * w1 * (m0 - m1) * (m0 - m1);
            if (var > mejor) { mejor = var; corte = th; }
        }
        corte = Math.max(corte, Math.max(-50, hi - 30));
        for (int k = 0; k < n; k++) a[k] = db[k] > corte;
        for (int k = 1; k + 1 < n; k++) if (!a[k] && a[k - 1] && a[k + 1]) a[k] = true;
        return a;
    }

    /**
     * Cuánto hay que mover la letra (s; + es más tarde) para que cuadre con cuándo canta. t: cuándo empieza cada verso;
     * texto: si el verso tiene letra (los vacíos son ratos sin cantar); db: lo fuerte que canta (fuerza()). Busca hasta
     * max segundos a cada lado; 0 si no está claro (o ya cuadra).
     */
    public static double desfase(double[] t, boolean[] texto, double[] db, double max) {
        int n = db.length;
        if (n < 200 || t.length < 3) return 0;
        // lo que dice la letra: canta del principio de cada verso al siguiente (8 s como mucho)
        int L = n + (int) Math.ceil(max / PASO) * 2 + 2;
        float[] dice = new float[L];
        int versos = 0;
        for (int i = 0; i < t.length; i++) {
            if (!texto[i]) continue;
            double a = t[i], b = Math.min(i + 1 < t.length ? t[i + 1] : a + 4, a + 8);
            int ka = (int) Math.round(a / PASO), kb = (int) Math.round(b / PASO);
            for (int k = Math.max(0, ka); k < Math.min(L, kb); k++) dice[k] = 1;
            versos++;
        }
        if (versos < 3) return 0;
        // lo fuerte, de -1 (calla) a 1 (canta fuerte), alrededor de lo normal en esta canción
        double[] s = db.clone(); java.util.Arrays.sort(s);
        double p10 = s[(int) (n * 0.1)], p50 = s[n / 2], p90 = s[(int) (n * 0.9)];
        double esc = Math.max(3, (p90 - p10) / 2);
        float[] z = new float[n];
        for (int k = 0; k < n; k++) z[k] = (float) Math.max(-1, Math.min(1, (db[k] - p50) / esc));
        // dónde arranca a cantar (sube de golpe): ahí suele empezar un verso
        float[] sube = new float[n];
        for (int k = 3; k < n; k++) {
            double m = Math.min(db[k - 1], Math.min(db[k - 2], db[k - 3]));
            sube[k] = (float) Math.max(0, Math.min(1, (db[k] - m - 3) / 12));
        }
        float[] cerca = new float[n];
        for (int k = 0; k < n; k++) for (int e = -2; e <= 2; e++) if (k + e >= 0 && k + e < n) cerca[k] = Math.max(cerca[k], sube[k + e] * (1f - Math.abs(e) / 3f));
        double porVerso = 0; for (float v : dice) porVerso += v; porVerso = Math.max(10, porVerso / versos);
        int M = (int) Math.round(max / PASO);
        double mejor = -1e18, cero = 0; int dm = 0;
        double[] todos = new double[2 * M + 1];
        for (int d = -M; d <= M; d++) {
            // la letra movida d medidas: el verso que empezaba en j empieza en j + d
            double c = 0;
            for (int k = 0; k < n; k++) { int j = k - d; if (j >= 0 && j < L && dice[j] > 0) c += z[k]; }
            double en = 0;
            for (int i = 0; i < t.length; i++) { if (!texto[i]) continue; int k = (int) Math.round(t[i] / PASO) + d; if (k >= 0 && k < n) en += cerca[k]; }
            double total = c / porVerso + en;
            todos[d + M] = total;
            if (d == 0) cero = total;
            if (total > mejor + 1e-9 || (Math.abs(total - mejor) <= 1e-9 && Math.abs(d) < Math.abs(dm))) { mejor = total; dm = d; }
        }
        // (solo si se nota: medio segundo o más, bastante mejor que como venía y algo mejor que lo de más lejos: las canciones
        // se repiten, así que a un compás o dos suele haber otro casi igual de bueno)
        double[] lejos = new double[todos.length]; int nl = 0;
        for (int d = -M; d <= M; d++) if (Math.abs(d - dm) > 10) lejos[nl++] = todos[d + M];
        java.util.Arrays.sort(lejos, 0, nl);
        double segundo = nl > 0 ? lejos[nl - 1] : cero;
        if (Math.abs(dm) < 5 || mejor - cero < Math.max(1.5, 0.05 * versos) || mejor - segundo < 0.3) return 0;
        return dm * PASO;
    }

    /** Cuántas sílabas tiene (más o menos: los grupos de vocales); 1 como poco. */
    public static int silabas(String w) {
        int n = 0; boolean v = false;
        for (int i = 0; i < w.length(); i++) {
            char c = Character.toLowerCase(w.charAt(i));
            boolean es = "aeiouyáéíóúàèìòùâêîôûäëïöüãõåæøœы".indexOf(c) >= 0 || "аеёиоуыэюя".indexOf(c) >= 0;
            if (es && !v) n++;
            v = es;
        }
        return Math.max(1, n);
    }

    /**
     * Cuándo empieza cada palabra de un verso que va de t0 a t1 (s): avanzan mientras canta, cada una según sus sílabas.
     * canta: null si aún no se sabe (entonces, a sílaba por cada 0,28 s).
     */
    public static double[] palabras(String[] w, double t0, double t1, boolean[] canta) {
        int m = w.length; double[] out = new double[m];
        if (m == 0) return out;
        int[] sil = new int[m]; int tot = 0;
        for (int i = 0; i < m; i++) { sil[i] = silabas(w[i]); tot += sil[i]; }
        t1 = Math.max(t0 + 0.3, Math.min(t1, t0 + 12));
        int ka = (int) Math.round(t0 / PASO), kb = (int) Math.round(t1 / PASO);
        int voz = 0;
        if (canta != null) for (int k = Math.max(0, ka); k < Math.min(canta.length, kb); k++) if (canta[k]) voz++;
        if (canta == null || voz < Math.max(3, tot / 3)) {
            double d = Math.min(t1 - t0, 0.28 * tot) / tot; double acc = 0;
            for (int i = 0; i < m; i++) { out[i] = t0 + acc * d; acc += sil[i]; }
            return out;
        }
        // la palabra i empieza cuando lleva cantado lo que suman las sílabas de las de antes
        int acc = 0, hecho = 0, k = Math.max(0, ka);
        for (int i = 0; i < m; i++) {
            double objetivo = (double) acc / tot * voz;
            while (k < kb && k < canta.length && (hecho < objetivo || !canta[k])) { if (canta[k]) hecho++; k++; }
            out[i] = Math.min(t1, k * PASO);
            acc += sil[i];
        }
        out[0] = Math.max(t0, Math.min(out[0], t0 + 1.5));
        return out;
    }
}
