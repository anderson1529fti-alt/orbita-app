import java.io.*;
import java.util.*;

/**
 * 8.4 beta 7 · Prueba del karaoke con nota (NovaNota), en el ordenador.
 * Un «cantante» hecho aquí (una melodía con sus armónicos y un poco de vibrato, con silencios entre frases) en su voz
 * separada (voz.pcm), y varias formas de cantarla por el micrófono (a 16 kHz y llegando 180 ms tarde): bien, una octava
 * más grave, desafinando, notas al azar, sin cantar y con la canción subida de tono. La nota tiene que ordenarlas.
 */
public class PruebaNota {
    static int ok = 0, bad = 0;
    static void check(String what, boolean good, String info) {
        if (good) ok++; else bad++;
        System.out.println((good ? "BIEN  " : "MAL   ") + what + "  " + info);
    }
    static String f(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    // la melodía: (nota MIDI, segundos); 0 = silencio
    static final double[][] MEL = {
        { 0, 1.0 }, { 60, 0.5 }, { 62, 0.5 }, { 64, 1.0 }, { 65, 0.5 }, { 67, 1.0 }, { 0, 0.8 },
        { 67, 0.5 }, { 69, 0.5 }, { 67, 0.5 }, { 65, 0.5 }, { 64, 1.0 }, { 0, 1.2 },
        { 64, 0.5 }, { 62, 0.5 }, { 60, 1.0 }, { 62, 0.5 }, { 64, 1.5 }, { 0, 1.0 },
        { 57, 0.75 }, { 59, 0.75 }, { 60, 1.5 }, { 0, 1.0 }
    };
    static double total() { double s = 0; for (double[] m : MEL) s += m[1]; return s; }
    /** La nota de la melodía en t (0: calla). */
    static double notaEn(double t) { double s = 0; for (double[] m : MEL) { if (t < s + m[1]) return m[0]; s += m[1]; } return 0; }

    /** La voz cantando la melodía a sr, con sube semitonos (y desde t0 s); al azar: otra nota cada medio segundo. */
    static float[] canta(int sr, double sube, double t0, boolean azar, double amp, long seed) { return canta(sr, sube, t0, azar, amp, seed, 0); }
    /** humano: lo que desafina cada nota (semitonos, al azar alrededor de 0). */
    /** El vibrato de la voz de prueba (lo que sube y baja su frecuencia, 5,5 veces por segundo). */
    static double VIB = 0.006;
    static float[] canta(int sr, double sube, double t0, boolean azar, double amp, long seed, double humano) {
        Random rnd = new Random(seed); double s0prev = -1, det = 0;
        int n = (int) (total() * sr); float[] x = new float[n];
        double ph = 0; double cur = -1, curT = -9;
        for (int i = 0; i < n; i++) {
            double t = i / (double) sr - t0, m = t < 0 ? 0 : notaEn(t);
            if (m > 0 && azar) { if (t - curT > 0.5) { cur = 55 + rnd.nextInt(18); curT = t; } m = cur; }
            if (m <= 0) { continue; }
            double s0b = 0; for (double[] mm : MEL) { if (t < s0b + mm[1]) break; s0b += mm[1]; }
            if (s0b != s0prev) { s0prev = s0b; det = humano * rnd.nextGaussian(); }
            double hz = 440 * Math.pow(2, (m + sube + det - 69) / 12) * (1 + VIB * Math.sin(2 * Math.PI * 5.5 * t));
            ph += 2 * Math.PI * hz / sr;
            double v = 0; for (int h = 1; h <= 6; h++) v += Math.sin(h * ph) / h;
            // (entra y sale suave en cada nota)
            double s0 = 0; for (double[] mm : MEL) { if (t < s0 + mm[1]) break; s0 += mm[1]; }
            double e = Math.min(1, Math.min((t - s0) / 0.02, 1));
            x[i] = (float) (amp * 0.5 * v * e);
        }
        return x;
    }
    static void wav16(File f, float[] x) throws IOException {
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f)))) {
            for (float v : x) { short s = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767))); o.writeByte(s & 0xff); o.writeByte((s >> 8) & 0xff); }
        }
    }
    /** El micrófono: x (a 16 kHz) con ruido de fondo, a trozos de 20 ms, llegando retraso s tarde. */
    static NovaNota.Resultado micro(float[] x, NovaNota.Referencia ref, double retraso, int tono, double ruido, long seed) {
        NovaNota.Juez j = new NovaNota.Juez(); NovaNota.Oido o = new NovaNota.Oido(16000, j);
        Random r = new Random(seed); int hop = 320; float[] c = new float[hop];
        for (int i = 0; i + hop <= x.length; i += hop) {
            for (int k = 0; k < hop; k++) c[k] = (float) (x[i + k] + ruido * r.nextGaussian());
            // (lo que oye ahora es lo que sonó hace «retraso»: el momento de la canción, cuando llega, es más tarde)
            o.oye(c, hop, (i + hop) / 16000.0 + retraso);
        }
        float[] all = ref.todas();
        return j.puntua(all, 0, all.length, tono);
    }

    static NovaNota.Resultado microN(float[] x, NovaNota.Referencia ref, double retraso, int nivel) {
        NovaNota.Juez j = new NovaNota.Juez(); NovaNota.Oido o = new NovaNota.Oido(16000, j);
        Random r = new Random(5); int hop = 320; float[] c = new float[hop];
        for (int i = 0; i + hop <= x.length; i += hop) { for (int k = 0; k < hop; k++) c[k] = (float) (x[i + k] + 0.003 * r.nextGaussian()); o.oye(c, hop, (i + hop) / 16000.0 + retraso); }
        float[] all = ref.todas(); return j.puntua(all, 0, all.length, 0, nivel);
    }
    /** La música que suena por el altavoz (acordes graves que cambian cada 2 s, con su ritmo), a sr. */
    static float[] musica(int sr, double amp) {
        int n = (int) (total() * sr); float[] x = new float[n]; int[][] ac = { { 45, 49, 52 }, { 43, 47, 50 }, { 41, 45, 48 }, { 40, 44, 47 } };
        for (int i = 0; i < n; i++) {
            double t = i / (double) sr; int[] c = ac[(int) (t / 2) % ac.length]; double v = 0;
            for (int m : c) v += Math.sin(2 * Math.PI * 440 * Math.pow(2, (m - 69) / 12.0) * t);
            double golpe = Math.exp(-((t * 2) % 1) * 6);   // (un golpe cada medio segundo)
            x[i] = (float) (amp * v / 3 * (0.6 + 0.4 * golpe));
        }
        return x;
    }
    /** El micrófono con la música del altavoz: tu voz más la música (fuerte, llegando 150 ms tarde); conEco: Nova sabe lo que suena. */
    static NovaNota.Resultado microEco(float[] voz, float[] mus, NovaNota.Referencia ref, double retraso, boolean conEco, int nivel, long seed) {
        NovaNota.Juez j = new NovaNota.Juez(); NovaNota.Oido o = new NovaNota.Oido(16000, j);
        Random r = new Random(seed); int hop = 320; float[] c = new float[hop]; int lag = (int) (0.15 * 16000);
        int nh = mus.length / hop; double[] env = new double[nh];
        for (int h = 0; h < nh; h++) { double e = 0; for (int k = 0; k < hop; k++) e += mus[h * hop + k] * mus[h * hop + k]; env[h] = Math.sqrt(e / hop); }
        for (int i = 0; i + hop <= voz.length; i += hop) {
            for (int k = 0; k < hop; k++) { int q = i + k - lag; c[k] = (float) (voz[i + k] + 0.9 * (q >= 0 && q < mus.length ? mus[q] : 0) + 0.002 * r.nextGaussian()); }
            double eco = 0; int h = i / hop; for (int b = Math.max(0, h - 20); b <= h && b < nh; b++) eco = Math.max(eco, env[b]);
            o.oye(c, hop, (i + hop) / 16000.0 + retraso, conEco ? eco : 0);
        }
        float[] all = ref.todas();
        return j.puntua(all, 0, all.length, 0, nivel);
    }

    public static void main(String[] a) throws Exception {
        // 1 · la altura de un tono
        double[] d = new double[700];
        float[] s1 = new float[441]; for (int i = 0; i < s1.length; i++) s1[i] = (float) Math.sin(2 * Math.PI * 220 * i / 11025.0);
        float[] s2 = new float[640]; for (int i = 0; i < s2.length; i++) s2[i] = (float) (Math.sin(2 * Math.PI * 440 * i / 16000.0) + 0.5 * Math.sin(2 * Math.PI * 880 * i / 16000.0));
        float[] s3 = new float[640]; Random rn = new Random(3); for (int i = 0; i < s3.length; i++) s3[i] = (float) rn.nextGaussian();
        float h1 = NovaNota.altura(s1, 0, 441, 11025, d), h2 = NovaNota.altura(s2, 0, 640, 16000, d), h3 = NovaNota.altura(s3, 0, 640, 16000, d);
        check("la nota de un tono: 220 Hz es el La 57 y 440 Hz (con su armónico) el La 69; el ruido no tiene nota",
            Math.abs(h1 - 57) < 0.05 && Math.abs(h2 - 69) < 0.05 && Float.isNaN(h3), f(h1) + " " + f(h2) + " " + h3);

        // 2 · el cantante (su voz separada, a 44,1 kHz)
        File dir = java.nio.file.Files.createTempDirectory("nota").toFile();
        File voz = new File(dir, "voz.pcm");
        wav16(voz, canta(44100, 0, 0, false, 0.4, 1));
        NovaNota.Referencia ref = new NovaNota.Referencia(voz);
        // (poco a poco, como mientras suena: hasta 5 s, luego hasta 12 y luego todo)
        ref.avanza(5, Long.MAX_VALUE); int n5 = ref.hechas();
        ref.avanza(12, Long.MAX_VALUE); ref.avanza(99, Long.MAX_VALUE);
        float[] R = ref.todas();
        int dentro = 0, bienN = 0, fuera = 0, calla = 0;
        for (int i = 0; i < R.length; i++) {
            double t = i * NovaNota.PASO, m = notaEn(t);
            // (lejos de los cambios de nota)
            if (notaEn(t - 0.04) != m || notaEn(t + 0.04) != m) continue;
            if (m > 0) { dentro++; if (!Float.isNaN(R[i]) && Math.abs(R[i] - m) < 0.3) bienN++; }
            else { fuera++; if (Float.isNaN(R[i])) calla++; }
        }
        check("las notas del cantante, medidas poco a poco: casi todas en su sitio, y en los silencios no canta",
            n5 >= 240 && n5 <= 252 && bienN >= 0.95 * dentro && calla >= 0.98 * fuera, "a los 5 s: " + n5 + " medidas · bien " + bienN + "/" + dentro + " · silencios " + calla + "/" + fuera);

        // 3 · cantando por el micrófono (16 kHz, llega 180 ms tarde, con ruido de fondo)
        NovaNota.Resultado rBien = micro(canta(16000, 0, 0, false, 0.3, 2), ref, 0.18, 0, 0.003, 5);
        NovaNota.Resultado rOct = micro(canta(16000, -12, 0, false, 0.3, 2), ref, 0.18, 0, 0.003, 6);
        NovaNota.Resultado rMal = micro(canta(16000, 1.4, 0, false, 0.3, 2), ref, 0.18, 0, 0.003, 7);
        NovaNota.Resultado rAzar = micro(canta(16000, 0, 0, true, 0.3, 9), ref, 0.18, 0, 0.003, 8);
        NovaNota.Resultado rNada = micro(new float[(int) (total() * 16000)], ref, 0.18, 0, 0.003, 9);
        NovaNota.Resultado rTarde = micro(canta(16000, 0, 0.9, false, 0.3, 2), ref, 0.18, 0, 0.003, 10);
        NovaNota.Resultado rTono = micro(canta(16000, 2, 0, false, 0.3, 2), ref, 0.18, 2, 0.003, 11);
        NovaNota.Resultado rHumano = micro(canta(16000, 0, 0.08, false, 0.3, 2, 0.4), ref, 0.18, 0, 0.003, 13);
        NovaNota.Resultado rSinTono = micro(canta(16000, 0, 0, false, 0.3, 2), ref, 0.18, 2, 0.003, 12);
        for (Object[] x : new Object[][] { { "bien", rBien }, { "octava", rOct }, { "desafina", rMal }, { "azar", rAzar }, { "nada", rNada }, { "tarde", rTarde }, { "tono+2", rTono }, { "sin subir", rSinTono }, { "humano", rHumano } })
            System.out.println("  " + x[0] + ": " + ((NovaNota.Resultado) x[1]).json());
        check("cantándola bien: nota alta (90 o más) y encuentra el retraso del micrófono (180 ms)", rBien.nota >= 90 && Math.abs(rBien.retrasoMs - 180) <= 20, rBien.json());
        check("una octava más grave (como un hombre cantando a una mujer): también nota alta", rOct.nota >= 88, rOct.json());
        check("cantando bien pero como una persona (cada nota un poco arriba o abajo, casi medio semitono, y entrando 80 ms tarde): buena nota, sin ser perfecta",
            rHumano.nota >= 70 && rHumano.nota <= 97, rHumano.json());
        check("desafinando (casi un semitono y medio): mucho menos, aunque el ritmo esté bien", rMal.nota <= 70 && rMal.afinacion < 0.4 && rMal.ritmo > 0.8, rMal.json());
        check("notas al azar: nota baja", rAzar.nota <= 60 && rAzar.afinacion < 0.4, rAzar.json());
        check("sin cantar: casi cero", rNada.nota >= 0 && rNada.nota <= 10, rNada.json());
        check("entrando tarde (casi un segundo detrás de él): baja la nota", rTarde.nota < rBien.nota - 10, rTarde.json());
        check("con la canción subida 2 semitonos: cantarla subida es lo bueno, y cantarla como el original, no",
            rTono.nota >= 90 && rSinTono.nota < 75, rTono.json() + " · " + rSinTono.json());

        // 4 · cómo vas (mientras cantas)
        NovaNota.Juez j = new NovaNota.Juez(); NovaNota.Oido o = new NovaNota.Oido(16000, j);
        float[] x = canta(16000, 0, 0, false, 0.3, 2); float[] c = new float[320];
        for (int i = 0; i + 320 <= 16000 * 6; i += 320) { System.arraycopy(x, i, c, 0, 320); o.oye(c, 320, (i + 320) / 16000.0); }
        double vv = j.vivo(ref, (int) Math.round(5.5 / NovaNota.PASO), 3, 0, 0);
        check("mientras cantas: cómo vas en los últimos 3 s", vv > 0.9, f(vv));

        // 5 · 8.4 beta 9 · los niveles: la misma persona, más nota en fácil y menos en difícil
        
        float[] hum = canta(16000, 0, 0.08, false, 0.3, 2, 0.4);
        NovaNota.Resultado hF = microN(hum, ref, 0.18, NovaNota.FACIL), hN = microN(hum, ref, 0.18, NovaNota.NORMAL), hD = microN(hum, ref, 0.18, NovaNota.DIFICIL);
        System.out.println("  humano fácil/normal/difícil: " + hF.nota + " / " + hN.nota + " / " + hD.nota);
        check("niveles: la misma voz saca más en fácil que en normal, y en difícil bastante menos", hF.nota >= hN.nota && hN.nota > hD.nota + 8, hF.json() + " · " + hD.json());
        check("nota a nota: cantándola bien, todas «¡Perfecto!» y una racha de todas; desafinando, casi todas falladas",
            rBien.perfectas >= rBien.perfectas + rBien.buenas + rBien.casi + rBien.falladas - 1 && rBien.racha >= rBien.perfectas && rMal.falladas >= 0.8 * (rMal.perfectas + rMal.buenas + rMal.casi + rMal.falladas),
            rBien.json() + " · " + rMal.json());
        // 6 · el vibrato (la voz sube y baja medio semitono, 5,5 veces por segundo) en las notas largas
        VIB = 0.029; NovaNota.Resultado rVib = micro(canta(16000, 0, 0, false, 0.3, 2), ref, 0.18, 0, 0.003, 5); VIB = 0.006;
        check("el vibrato: se nota en las notas largas cuando lo hay, y no cuando la voz va recta", rVib.vibratos >= 2 && rBien.vibratos == 0, rVib.json() + " · " + rBien.vibratos);
        // 7 · la música por el altavoz (más fuerte que tu voz): sin saber lo que suena no te oye; sabiéndolo, sí (y si callas, nada)
        float[] mus = musica(16000, 0.35), vz = canta(16000, 0, 0, false, 0.3, 2);
        NovaNota.Resultado eSin = microEco(vz, mus, ref, 0.18, false, NovaNota.NORMAL, 21), eCon = microEco(vz, mus, ref, 0.18, true, NovaNota.NORMAL, 21);
        NovaNota.Resultado eCalla = microEco(new float[vz.length], mus, ref, 0.18, true, NovaNota.NORMAL, 22);
        System.out.println("  altavoz: sin eco " + eSin.json() + "\n  con eco " + eCon.json() + "\n  callando " + eCalla.json());
        check("con la música por el altavoz, más fuerte que tu voz: sabiendo lo que suena te oye y te da buena nota, y callando no te la da",
            eCon.nota >= 80 && eCalla.nota <= 15, "sin saberlo " + eSin.nota + " · sabiéndolo " + eCon.nota + " · callando " + eCalla.nota);

        ref.close();
        for (File ff : dir.listFiles()) ff.delete(); dir.delete();
        System.out.println();
        System.out.println(bad == 0 ? "TODO BIEN (" + ok + ")" : bad + " MAL de " + (ok + bad));
        if (bad > 0) System.exit(1);
    }
}
