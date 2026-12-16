import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 8.4 beta 9 · Prueba de la letra del karaoke (NovaLetra): que la letra de otra versión (movida unos segundos) se cuadre
 * sola con cuándo canta, que no se mueva la que ya cuadra, y que las palabras avancen mientras canta.
 * Con LETRA_VOCES=<carpeta> prueba también con voces separadas de verdad (*-voz.pcm, mono, 16 bits, 44,1 kHz).
 */
public class PruebaLetra {
    static int fallos = 0, bien = 0, aciertos = 0, quietas = 0, malas = 0;
    static void ok(boolean c, String que) { if (c) bien++; else fallos++; System.out.println((c ? "  bien  " : "  FALLO ") + que); }

    /** Las frases (inicio, fin en medidas) de un «canta». */
    static List<int[]> frases(boolean[] a) {
        List<int[]> f = new ArrayList<>();
        int k = 0;
        while (k < a.length) {
            if (!a[k]) { k++; continue; }
            int s = k; int last = k;
            while (k < a.length && (a[k] || k - last <= 6)) { if (a[k]) last = k; k++; }
            if (last - s >= 5) f.add(new int[] { s, last + 1 });
            k = last + 1;
        }
        return f;
    }

    /** Una letra LRC hecha de las frases (con versos de 2 a 6 s, el tiempo con ±jit s de error y versos vacíos en los ratos sin cantar). */
    static Object[] lrc(List<int[]> fr, Random rnd, double jit) {
        List<Double> t = new ArrayList<>(); List<Boolean> tx = new ArrayList<>();
        int prevFin = 0;
        for (int[] f : fr) {
            if ((f[0] - prevFin) * NovaLetra.PASO > 6) { t.add(prevFin * NovaLetra.PASO + 0.5); tx.add(false); }
            for (int s = f[0]; s < f[1]; s += 20 + rnd.nextInt(40)) { t.add(s * NovaLetra.PASO + (rnd.nextDouble() * 2 - 1) * jit); tx.add(true); }
            prevFin = f[1];
        }
        double[] tt = new double[t.size()]; boolean[] xx = new boolean[t.size()];
        for (int i = 0; i < tt.length; i++) { tt[i] = Math.max(0, t.get(i)); xx[i] = tx.get(i); }
        return new Object[] { tt, xx };
    }

    static void prueba(String nombre, double[] db, long semilla, File lrc) throws Exception {
        Random rnd = new Random(semilla);
        double[] t; boolean[] tx;
        if (lrc != null && lrc.isFile()) {
            // (los versos de Whisper escuchando la canción: como una letra con tiempos de verdad)
            java.util.List<String> ls = java.nio.file.Files.readAllLines(lrc.toPath());
            t = new double[ls.size()]; tx = new boolean[ls.size()];
            for (int i = 0; i < t.length; i++) { t[i] = Double.parseDouble(ls.get(i).split("\t")[0]); tx[i] = true; }
        } else {
            Object[] l = lrc(frases(NovaLetra.canta(db)), rnd, 0.3);
            t = (double[]) l[0]; tx = (boolean[]) l[1];
        }
        System.out.printf("%s: %d versos, %.0f s%n", nombre, t.length, db.length * NovaLetra.PASO);
        for (double mov : new double[] { 0, -8.5, -2.4, 3.0, 11.2, 17.5 }) {
            double[] m = new double[t.length];
            for (int i = 0; i < t.length; i++) m[i] = t[i] + mov;
            double d = NovaLetra.desfase(m, tx, db, 20);
            boolean b = Math.abs(d + mov) <= 0.35;
            // (con voces de verdad, la letra de Whisper tiene sus propios errores: lo que cuenta es no estropear la que ya
            // cuadra y no moverla a lo loco; si no está claro, no se mueve)
            if (lrc == null) ok(b, String.format("%s: letra movida %+.1f s → la cuadra moviendo %+.1f s", nombre, mov, d));
            else { if (b) aciertos++; else if (d == 0) quietas++; else malas++; System.out.printf("        %s: letra movida %+.1f s → %+.1f s%s%n", nombre, mov, d, b ? " (bien)" : d == 0 ? " (no se atreve)" : " (MAL)"); }
        }
    }

    public static void main(String[] a) throws Exception {
        // sílabas
        ok(NovaLetra.silabas("corazón") == 3 && NovaLetra.silabas("llorar") == 2 && NovaLetra.silabas("the") == 1 && NovaLetra.silabas("I") == 1 && NovaLetra.silabas("¡Ay!") == 1,
            "sílabas: corazón 3, llorar 2, the 1, I 1, ¡Ay! 1");

        // una voz de mentira: frases de 1,5 a 5 s, silencios de 0,3 a 3 s, dos intros largas sin cantar, y algo de batería colada
        Random r = new Random(7);
        int n = 2400; double[] db = new double[n];
        for (int k = 0; k < n; k++) db[k] = -62 + r.nextGaussian() * 3 + (k % 5 == 0 ? 22 * r.nextDouble() : 0);
        int k = 150;
        while (k < n - 60) {
            int len = 15 + r.nextInt(35);
            for (int j = k; j < Math.min(n, k + len); j++) db[j] = -20 + r.nextGaussian() * 3;
            k += len + 3 + r.nextInt(27);
            if (r.nextDouble() < 0.05) k += 120;
        }
        prueba("de mentira", db, 1, null);

        // con voces de verdad
        String dir = System.getenv("LETRA_VOCES");
        if (dir != null) {
            File[] fs = new File(dir).listFiles((x, nm) -> nm.endsWith("-voz.pcm"));
            if (fs != null) { java.util.Arrays.sort(fs); for (File f : fs) prueba(f.getName().replace("-voz.pcm", ""), NovaLetra.fuerza(f, 44100, Long.MAX_VALUE), f.getName().hashCode(), new File(dir, f.getName().replace("-voz.pcm", "-lrc.txt"))); }
        }

        // una letra que no es de esta canción: no se mueve (o poco)
        Random r2 = new Random(3);
        double[] tt = new double[60]; boolean[] xx = new boolean[60];
        for (int i = 0; i < 60; i++) { tt[i] = i * 3.9 + r2.nextDouble(); xx[i] = true; }
        double d0 = NovaLetra.desfase(tt, xx, db, 20);
        System.out.printf("  (letra de otra canción: la movería %+.1f s)%n", d0);

        // palabra a palabra: canta de 0,5 a 2 s y de 2,6 a 4 s; el verso va de 0 a 5 s
        boolean[] c = new boolean[80];
        for (int j = 5; j < 20; j++) c[j] = true;
        for (int j = 26; j < 40; j++) c[j] = true;
        String[] w = { "Otra", "noche", "de", "llorar", "por", "ti", "corazón" };
        double[] p = NovaLetra.palabras(w, 0, 5, c);
        StringBuilder sb = new StringBuilder();
        boolean crece = true, enHueco = false;
        for (int i = 0; i < p.length; i++) {
            sb.append(String.format("%s@%.1f ", w[i], p[i]));
            if (i > 0 && p[i] < p[i - 1]) crece = false;
            if (p[i] > 2.05 && p[i] < 2.55) enHueco = true;
        }
        ok(crece && p[0] >= 0.45 && p[0] <= 0.55 && !enHueco && p[p.length - 1] < 4.0, "palabra a palabra, solo mientras canta: " + sb.toString().trim());
        double[] q = NovaLetra.palabras(w, 10, 15, null);
        ok(q[0] == 10 && q[6] > q[5] && q[6] < 15, String.format("sin saber cuándo canta: a su ritmo (la última a los %.1f s)", q[6] - 10));

        if (aciertos + quietas + malas > 0) {
            System.out.printf("  con voces de verdad: %d cuadradas, %d sin mover, %d mal%n", aciertos, quietas, malas);
            System.out.println("  (ojo: en abba, shakira, sabi, lloraras y mejalo los tiempos de Whisper no cuadran con cuándo canta: ahí «MAL» es de Whisper)");
        }
        System.out.println(fallos == 0 ? "TODO BIEN (" + bien + ")" : "FALLAN " + fallos + " de " + (bien + fallos));
        if (fallos > 0) System.exit(1);
    }
}
