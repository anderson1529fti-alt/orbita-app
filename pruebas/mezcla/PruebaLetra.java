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

    /**
     * 8.4 beta 14 · Verso a verso: una letra con un verso por frase (y más versos dentro de las largas), cada verso movido
     * al azar hasta 1,2 s; los que empiezan donde arranca a cantar tienen que volver a su sitio (a 0,2 s como mucho), los
     * de en medio de una frase no pueden ir a peor, y una letra que ya cuadra no se toca.
     */
    static void versos(String nombre, double[] db, long semilla) {
        Random rnd = new Random(semilla);
        List<int[]> fr = frases(NovaLetra.canta(db));
        List<Double> t = new ArrayList<>(); List<Boolean> arranca = new ArrayList<>();
        for (int[] f : fr) {
            t.add(f[0] * NovaLetra.PASO); arranca.add(true);
            for (int s = f[0] + 40 + rnd.nextInt(20); s < f[1] - 15; s += 40 + rnd.nextInt(20)) { t.add(s * NovaLetra.PASO); arranca.add(false); }
        }
        int L = t.size(); if (L < 4) return;
        double[] bien = new double[L], mal = new double[L]; boolean[] tx = new boolean[L];
        for (int i = 0; i < L; i++) { bien[i] = t.get(i); tx[i] = true; }
        for (int i = 0; i < L; i++) {
            double lo = i > 0 ? mal[i - 1] + 0.3 : 0;
            mal[i] = Math.max(lo, bien[i] + (rnd.nextDouble() * 2 - 1) * 1.2);
        }
        double[] r = NovaLetra.versos(mal, tx, db, 1.5);
        int ar = 0, arBien = 0, med = 0; double errAntes = 0, errAhora = 0; boolean crece = true;
        for (int i = 0; i < L; i++) {
            if (i > 0 && r[i] <= r[i - 1]) crece = false;
            if (arranca.get(i)) { ar++; if (Math.abs(r[i] - bien[i]) <= 0.2) arBien++; }
            else { med++; errAntes += Math.abs(mal[i] - bien[i]); errAhora += Math.abs(r[i] - bien[i]); }
        }
        ok(crece && arBien >= ar * 0.85 && (med == 0 || errAhora <= errAntes + 0.2 * med),
            String.format("%s: verso a verso, %d de %d versos que arrancan, otra vez en su sitio; los de en medio de una frase, %.2f s de error (antes %.2f)",
                nombre, arBien, ar, med == 0 ? 0 : errAhora / med, med == 0 ? 0 : errAntes / med));
        double[] q = NovaLetra.versos(bien, tx, db, 1.5);
        int quietos = 0; for (int i = 0; i < L; i++) if (Math.abs(q[i] - bien[i]) <= 0.15) quietos++;
        ok(quietos >= L * 0.85, String.format("%s: la letra que ya cuadra se queda (%d de %d versos en su sitio)", nombre, quietos, L));
    }

    /**
     * Con una voz de verdad: los versos empiezan donde arranca a cantar tras un respiro (como los pondría quien hace la
     * letra), uno cada 2 s o más. Movidos al azar hasta 1 s, vuelven a su sitio; y si ya cuadran, no se tocan.
     */
    static void versosReal(String nombre, double[] db, long semilla) {
        Random rnd = new Random(semilla);
        boolean[] c = NovaLetra.canta(db);
        List<Double> t = new ArrayList<>();
        int calla = 99; double last = -10;
        for (int k = 0; k < c.length; k++) {
            if (c[k]) { if (calla >= 3 && k * NovaLetra.PASO - last >= 2.0) { t.add(k * NovaLetra.PASO); last = k * NovaLetra.PASO; } calla = 0; } else calla++;
        }
        int L = t.size();
        if (L < 4) { System.out.printf("        %s: casi sin respiros (%d): canta seguido%n", nombre, L); }
        double[] bien = new double[L], mal = new double[L]; boolean[] tx = new boolean[L];
        for (int i = 0; i < L; i++) { bien[i] = t.get(i); tx[i] = true; }
        for (int i = 0; i < L; i++) { double lo = i > 0 ? mal[i - 1] + 0.3 : 0; mal[i] = Math.max(lo, bien[i] + (rnd.nextDouble() * 2 - 1) * 1.0); }
        if (L >= 4) {
            double[] r = NovaLetra.versos(mal, tx, db, 1.5);
            int vuelven = 0; for (int i = 0; i < L; i++) if (Math.abs(r[i] - bien[i]) <= 0.25) vuelven++;
            int antes = 0; for (int i = 0; i < L; i++) if (Math.abs(mal[i] - bien[i]) <= 0.25) antes++;
            ok(vuelven >= L * 0.8, String.format("%s (voz de verdad): verso a verso, %d de %d versos movidos hasta 1 s vuelven a su sitio (antes %d)", nombre, vuelven, L, antes));
            double[] q = NovaLetra.versos(bien, tx, db, 1.5);
            int quietos = 0; for (int i = 0; i < L; i++) if (Math.abs(q[i] - bien[i]) <= 0.15) quietos++;
            ok(quietos >= L * 0.9, String.format("%s (voz de verdad): la letra que ya cuadra se queda (%d de %d)", nombre, quietos, L));
        }
        // (y donde canta seguido, una letra cualquiera casi no se mueve: allí no hay nada claro)
        double[] tt = new double[40]; boolean[] xx = new boolean[40];
        for (int i = 0; i < 40; i++) { tt[i] = 5 + i * (db.length * NovaLetra.PASO - 10) / 40; xx[i] = true; }
        double[] qq = NovaLetra.versos(tt, xx, db, 1.5);
        double mov = 0; for (int i = 0; i < 40; i++) mov += Math.abs(qq[i] - tt[i]);
        System.out.printf("        %s: una letra cualquiera se movería %.2f s de media por verso%n", nombre, mov / 40);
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

        // 8.4 beta 14 · verso a verso: cada verso movido a lo loco (hasta 1,2 s) vuelve a donde arranca a cantar
        versos("de mentira", db, 11);
        if (dir != null) {
            File[] fs = new File(dir).listFiles((x, nm) -> nm.endsWith("-voz.pcm"));
            if (fs != null) { java.util.Arrays.sort(fs); for (File f : fs) versosReal(f.getName().replace("-voz.pcm", ""), NovaLetra.fuerza(f, 44100, Long.MAX_VALUE), f.getName().hashCode()); }
        }
        {
            boolean[] cc = new boolean[80];
            for (int j = 5; j < 20; j++) cc[j] = true;
            double f1 = NovaLetra.finVerso(1.6, 5, cc), f2 = NovaLetra.finVerso(1.6, 1.7, cc), f3 = NovaLetra.finVerso(3.0, 6, null);
            ok(Math.abs(f1 - 2.0) < 0.06 && f2 <= 1.7 && f2 > 1.6 && Math.abs(f3 - 3.9) < 0.01,
                String.format("el final del verso: deja de cantar a los 2,0 s (%.2f), con el siguiente pegado (%.2f), sin saber (%.2f)", f1, f2, f3));
        }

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
