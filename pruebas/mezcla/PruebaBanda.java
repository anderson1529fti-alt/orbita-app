import java.io.*;
import java.util.*;

/**
 * 8.2 beta 2 · Prueba de la banda de Nova (NovaBanda), en el ordenador: cada género y cada capa suenan sin romperse ni
 * pasarse; el bajo toca la raíz de cada acorde y los acordes sus notas; el bombo cae en su golpe (y bombos() dice dónde);
 * los dados cambian la receta y con la misma semilla sale lo mismo; y lo que tarda. Deja un WAV de cada género (8
 * compases de la banda entera) en la carpeta que se le diga.
 */
public class PruebaBanda {
    static final int SR = NovaSynth.SR;
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }

    static NovaSynth.Sonido son(String t, String g, String parte, int bars, byte[] ac, int key, long var) {
        NovaSynth.Sonido s = new NovaSynth.Sonido(t, 0, 0, bars, 1, key).forma(g);
        s.parte = parte; s.energia = 0.9f; s.energia2 = 0.9f; s.var = var; s.ac = ac; s.palmas = true;
        return s;
    }
    /** La/Mi/Fa/Do (La menor), un acorde por compás, n compases. */
    static byte[] prog(int bars) { int[] p = { 21, 16, 5, 0 }; byte[] a = new byte[bars * 4]; for (int j = 0; j < a.length; j++) a[j] = (byte) p[(j / 4) % 4]; return a; }

    /**
     * El tono del bajo (Hz) en [a, b) s: autocorrelación de lo que suena (sin los silencios entre notas), entre lo y hi.
     * (Con notas cortas repetidas, la DFT de todo el trozo da líneas cada tanto del ritmo de las notas y engaña.)
     */
    static double tono(float[] x, double a, double b, double lo, double hi) {
        int i0 = (int) (a * SR), i1 = Math.min(x.length / 2, (int) (b * SR));
        int n = i1 - i0; double[] m = new double[n];
        for (int i = 0; i < n; i++) m[i] = x[2 * (i0 + i)] + x[2 * (i0 + i) + 1];
        int l0 = (int) (SR / hi), l1 = (int) (SR / lo);
        double best = -1e18; int bl = l0;
        double[] r = new double[l1 + 2];
        for (int L = l0; L <= l1 + 1; L++) { double sAB = 0, sAA = 0, sBB = 0; for (int i = 0; i + L < n; i += 2) { sAB += m[i] * m[i + L]; sAA += m[i] * m[i]; sBB += m[i + L] * m[i + L]; } r[L] = sAB / Math.sqrt(sAA * sBB + 1e-18); }
        // (el primer pico alto: el periodo de la nota, no el de su octava de abajo)
        double rmax = 0; for (int L = l0; L <= l1; L++) rmax = Math.max(rmax, r[L]);
        for (int L = l0 + 1; L <= l1; L++) if (r[L] >= r[L - 1] && r[L] >= r[L + 1] && r[L] > 0.85 * rmax) { bl = L; break; }
        return SR / (double) bl;
    }
    static int pc(double hz) { return (int) ((Math.round(12 * Math.log(hz / 440) / Math.log(2)) + 69) % 12 + 12) % 12; }
    /** Las notas que suenan (12 valores) en [a, b) s, de 150 a 2000 Hz. */
    static double[] chroma(float[] x, double a, double b) {
        double[] c = new double[12];
        int i0 = (int) (a * SR), i1 = Math.min(x.length / 2, (int) (b * SR));
        for (int m = 48; m <= 95; m++) {
            double f = 440 * Math.pow(2, (m - 69) / 12.0), re = 0, im = 0;
            for (int i = i0; i < i1; i += 3) { double v = x[2 * i] + x[2 * i + 1], w = 2 * Math.PI * f * i / SR; re += v * Math.cos(w); im += v * Math.sin(w); }
            c[m % 12] += Math.sqrt(re * re + im * im);
        }
        return c;
    }
    static double pk(float[] x) { double p = 0; for (float v : x) p = Math.max(p, Math.abs(v)); return p; }
    static boolean nan(float[] x) { for (float v : x) if (Float.isNaN(v) || Float.isInfinite(v)) return true; return false; }
    static double rmsDb(float[] x, double a, double b) { int i0 = (int) (a * SR), i1 = Math.min(x.length / 2, (int) (b * SR)); double s = 0; for (int i = i0; i < i1; i++) s += x[2 * i] * x[2 * i] + x[2 * i + 1] * x[2 * i + 1]; return 10 * Math.log10(s / Math.max(1, 2 * (i1 - i0)) + 1e-12); }

    static void writeWav(String path, float[] st) throws IOException {
        int n = st.length / 2;
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(path)))) {
            o.writeBytes("RIFF"); o.writeInt(Integer.reverseBytes(36 + n * 4)); o.writeBytes("WAVEfmt ");
            o.writeInt(Integer.reverseBytes(16)); o.writeShort(Short.reverseBytes((short) 1)); o.writeShort(Short.reverseBytes((short) 2));
            o.writeInt(Integer.reverseBytes(SR)); o.writeInt(Integer.reverseBytes(SR * 4)); o.writeShort(Short.reverseBytes((short) 4)); o.writeShort(Short.reverseBytes((short) 16));
            o.writeBytes("data"); o.writeInt(Integer.reverseBytes(n * 4));
            for (float v : st) o.writeShort(Short.reverseBytes((short) Math.max(-32768, Math.min(32767, Math.round(v * 32767)))));
        }
    }

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : null;
        double[] BPM = { 122, 128, 122, 138, 128, 124, 128, 90, 100, 96, 94, 132, 104, 126, 94 };
        // 1 · cada género y cada capa: sin romperse, sin pasarse, y lo que tarda
        StringBuilder bad = new StringBuilder(), lv = new StringBuilder();
        long msMax = 0; String msQue = "";
        for (int g = 0; g < NovaBanda.GENEROS.length; g++) {
            String gn = NovaBanda.GENEROS[g]; double beat = 60 / BPM[g];
            float[] mix = null;
            for (String t : NovaBanda.CAPAS) {
                for (String parte : new String[] { "intro", "groove", "subida", "drop", "paron", "final" }) {
                    NovaSynth.Sonido s = son(t, gn, parte, 8, prog(8), 21, 5);
                    if (parte.equals("intro")) { s.energia = 0.1f; s.energia2 = 0.8f; }
                    if (parte.equals("subida")) { s.energia = 0.6f; s.energia2 = 1f; }
                    if (parte.equals("final")) { s.energia = 0.8f; s.energia2 = 0.1f; }
                    long t0 = System.nanoTime();
                    float[] x = NovaSynth.toca(s, beat, 11);
                    long ms = (System.nanoTime() - t0) / 1_000_000;
                    if (ms > msMax) { msMax = ms; msQue = gn + "/" + t + "/" + parte; }
                    double p = pk(x);
                    if (nan(x) || p > 0.98) bad.append(gn).append('/').append(t).append('/').append(parte).append(String.format(Locale.US, " pico %.2f%s; ", p, nan(x) ? " NaN" : ""));
                    if (parte.equals("drop")) { if (mix == null) mix = new float[x.length + SR * 8]; NovaSynth.suma(mix, x, 0, 1); }
                }
            }
            double dur = 8 * 4 * beat;
            lv.append(String.format(Locale.US, "%s %.1f dB · ", gn, rmsDb(mix, 0, dur)));
            if (dir != null) writeWav(dir + "/banda-" + gn + ".wav", NovaSynth.pico(Arrays.copyOf(mix, (int) ((dur + 2) * SR) * 2), 0.9));
        }
        check("cada género y cada capa, en cada papel: sin romperse y sin pasarse (pico < 0,98)", bad.length() == 0, bad.toString());
        System.out.println("      la banda entera en un drop: " + lv);
        check("cada trozo de 8 compases se hace deprisa (menos de 1 s en el ordenador)", msMax < 1000, msMax + " ms (" + msQue + ")");

        // 2 · el bajo toca la raíz de cada acorde (La, Mi, Fa, Do)
        StringBuilder bb = new StringBuilder(); boolean bajoOk = true;
        int[] raices = { 9, 4, 5, 0 };
        for (int g = 0; g < NovaBanda.GENEROS.length; g++) {
            double beat = 60 / BPM[g];
            NovaSynth.Sonido s = son("bajo", NovaBanda.GENEROS[g], "drop", 4, prog(4), 21, 5);
            float[] x = NovaSynth.toca(s, beat, 3);
            int ok = 0; StringBuilder q = new StringBuilder();
            // (8.2 beta 6 · el tumbao de la salsa se adelanta al acorde que viene en el último medio golpe: se escucha hasta ahí)
            double fin = g == NovaBanda.SALSA ? 3.45 : 3.9;
            for (int b = 0; b < 4; b++) { double f = tono(x, (b * 4 + 0.3) * beat, (b * 4 + fin) * beat, 27, 200); int c = pc(f); if (c == raices[b]) ok++; q.append(NovaEscucha.NOTA[c]).append(' '); }
            if (ok < 4) bajoOk = false;
            bb.append(NovaBanda.GENEROS[g]).append(": ").append(q.toString().trim()).append(" · ");
        }
        check("el bajo toca la raíz de cada acorde de la canción (La, Mi, Fa, Do), en todos los géneros", bajoOk, bb.toString());

        // 3 · los acordes suenan con sus notas
        StringBuilder cb = new StringBuilder(); boolean acOk = true;
        int[][] tonos = { { 9, 0, 4 }, { 4, 7, 11 }, { 5, 9, 0 }, { 0, 4, 7 } };
        for (int g = 0; g < NovaBanda.GENEROS.length; g++) {
            double beat = 60 / BPM[g];
            NovaSynth.Sonido s = son("acordes", NovaBanda.GENEROS[g], g == NovaBanda.INDUSTRIAL ? "paron" : "drop", 4, prog(4), 21, 5);
            float[] x = NovaSynth.toca(s, beat, 4);
            int ok = 0;
            for (int b = 0; b < 4; b++) {
                // (el acorde que se oye: el de las 24 plantillas —raíz, tercera y quinta— que más se parece a lo que suena,
                // en la segunda mitad del compás)
                double[] c = chroma(x, (b * 4 + 2.6) * beat, (b * 4 + 3.95) * beat);
                int best = -1; double bv = -1;
                for (int k = 0; k < 24; k++) {
                    int r = k % 12; double v = c[r] + 0.75 * c[(r + (k >= 12 ? 3 : 4)) % 12] + 0.8 * c[(r + 7) % 12];
                    if (v > bv) { bv = v; best = k; }
                }
                // (con séptima, lo que se oye puede ser el acorde de al lado —La m7 tiene dentro Do—: vale si sus tres notas
                // son del acorde de la canción o de su séptima)
                int want = new int[] { 21, 16, 5, 0 }[b], wr = want % 12;
                Set<Integer> del = new HashSet<>(Arrays.asList(wr, (wr + (want >= 12 ? 3 : 4)) % 12, (wr + 7) % 12, (wr + (want >= 12 ? 10 : 11)) % 12));
                int br = best % 12;
                if (del.contains(br) && del.contains((br + (best >= 12 ? 3 : 4)) % 12) && del.contains((br + 7) % 12)) ok++;
            }
            if (ok < 4) { acOk = false; cb.append(NovaBanda.GENEROS[g]).append(' ').append(ok).append("/4 · "); }
        }
        check("los acordes de Nova suenan con las notas de cada acorde de la canción", acOk, cb.toString());

        // 4 · el bombo cae en su golpe, y bombos() dice dónde
        boolean kOk = true; StringBuilder kb = new StringBuilder();
        for (int g : new int[] { 0, 1, 2, 3 }) {
            double beat = 60 / BPM[g];
            NovaSynth.Sonido s = son("bateria", NovaBanda.GENEROS[g], "drop", 4, prog(4), 21, 5);
            double[][] bo = NovaBanda.bombos(s, beat);
            float[] x = NovaBanda.bateria(s, beat, 9, NovaBanda.K_BOMBO);
            // (cada golpe de bombo, solo: justo antes de su golpe —de 4 a 1 ms antes— suena menos que lo que suena en sus
            // primeros 15 ms, y lo que suena ahí pasa de la mitad de su pico en sus primeros 5 ms)
            int ok = 0;
            for (double[] h : bo) {
                int a = (int) (h[0] * SR); double pre = 0, post = 0;
                for (int i = Math.max(0, a - SR / 250); i < a - SR / 1000; i++) pre = Math.max(pre, Math.abs(x[2 * i]));
                for (int i = a; i < Math.min(x.length / 2, a + (int) (SR * 0.015)); i++) post = Math.max(post, Math.abs(x[2 * i]));
                int m = -1; for (int i = a; i < Math.min(x.length / 2, a + (int) (SR * 0.015)); i++) if (Math.abs(x[2 * i]) >= post * 0.5) { m = i; break; }
                if (post > 0.2 && post > pre * 1.1 && m >= 0 && m - a < SR * 0.005) ok++;
            }
            boolean on = bo.length >= 16 && ok >= bo.length * 0.9;
            if (!on) kOk = false;
            kb.append(NovaBanda.GENEROS[g]).append(' ').append(ok).append('/').append(bo.length).append(" · ");
        }
        check("el bombo de Nova cae justo en su golpe (y bombos() dice dónde, para el bombeo)", kOk, kb.toString());

        // 5 · los dados: con otra semilla, otra receta; con la misma, lo mismo
        Set<String> recetas = new HashSet<>();
        for (long v = 1; v <= 8; v++) { NovaBanda.Dados d = new NovaBanda.Dados(NovaBanda.MELODIC, v); recetas.add(d.kit + "/" + d.bajo + "/" + d.acorde + "/" + d.melodia); }
        float[] a1 = NovaSynth.toca(son("bajo", "deep", "drop", 4, prog(4), 21, 3), 60 / 122.0, 5), a2 = NovaSynth.toca(son("bajo", "deep", "drop", 4, prog(4), 21, 3), 60 / 122.0, 5);
        check("los dados: 8 semillas dan al menos 5 recetas distintas, y la misma semilla suena igual", recetas.size() >= 5 && Arrays.equals(a1, a2), recetas.size() + " recetas");

        // 6 · la subida de festival: el redoble de bombo (más golpes al final) y el bajo fuera en su último compás
        {
            double beat = 60 / 128.0;
            NovaSynth.Sonido s = son("bateria", "festival", "subida", 4, prog(4), 21, 5); s.energia = 0.6f; s.energia2 = 1f;
            double[][] bo = NovaBanda.bombos(s, beat);
            int c1 = 0, c4 = 0; for (double[] h : bo) { if (h[0] < 4 * beat) c1++; if (h[0] >= 12 * beat) c4++; }
            NovaSynth.Sonido b = son("bajo", "festival", "subida", 4, prog(4), 21, 5); b.energia = 0.6f; b.energia2 = 1f;
            float[] x = NovaSynth.toca(b, beat, 6);
            double last = rmsDb(x, 12.2 * beat, 15.9 * beat), first = rmsDb(x, 0.2 * beat, 3.9 * beat);
            check("festival, la subida: el bombo se acelera (4 golpes en el primer compás, 15 en el último) y el bajo calla en el último", c1 == 4 && c4 >= 14 && last < first - 30,
                String.format(Locale.US, "%d y %d golpes · bajo %.0f dB → %.0f dB", c1, c4, first, last));
        }
        // 7 · en la pausa no hay batería ni bajo (salvo el shaker del deep y el ride del melodic)
        {
            double beat = 60 / 122.0;
            float[] x = NovaSynth.toca(son("bateria", "festival", "paron", 4, prog(4), 21, 5), beat, 7);
            float[] y = NovaSynth.toca(son("bajo", "melodic", "paron", 4, prog(4), 21, 5), beat, 7);
            check("en la pausa, sin batería ni bajo", pk(x) < 1e-4 && pk(y) < 1e-4, String.format(Locale.US, "%.5f %.5f", pk(x), pk(y)));
        }
        System.out.println(fails == 0 ? "TODO BIEN" : "FALLAN " + fails);
        if (fails > 0) System.exit(1);
    }
}
